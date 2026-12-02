package com.thealgothrim.dueline.remind

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.thealgothrim.dueline.MainActivity
import com.thealgothrim.dueline.R
import com.thealgothrim.dueline.core.Dates
import com.thealgothrim.dueline.core.Notify
import com.thealgothrim.dueline.data.Mirror
import com.thealgothrim.dueline.widget.Widgets
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.json.JSONObject

/**
 * Reminders, planned on the phone from the same rules as the web server (core/Notify): a morning
 * reminder, an evening nudge if something due today is unpaid, overdue steps, an AutoPay heads-up
 * and check, and one digest when three or more land at once. One alarm is set for the next moment
 * anything is due; a sent log keeps every notice to once. Works with no network.
 */
object Reminders {
  const val CH_DUE = "due"
  const val CH_AUTO = "autopay"
  const val CH_DONE = "done"

  /** How early a notice may go out when its alarm fires (alarms can land a little late or early). */
  private const val EARLY_MS = 3 * 60_000L

  private const val ACTION_FIRE = "com.thealgothrim.dueline.FIRE"
  private const val ACTION_MIDNIGHT = "com.thealgothrim.dueline.MIDNIGHT"

  fun channels(context: Context) {
    val nm = context.getSystemService(NotificationManager::class.java)
    nm.createNotificationChannels(
        listOf(
            NotificationChannel(CH_DUE, "Needs you", NotificationManager.IMPORTANCE_HIGH).apply {
              description = "Payments that need you: before they are due, on the day, and if they slip."
            },
            NotificationChannel(CH_AUTO, "AutoPay", NotificationManager.IMPORTANCE_DEFAULT).apply {
              description = "A heads-up before an AutoPay charges, and asking whether it went through."
            },
            NotificationChannel(CH_DONE, "Confirmations", NotificationManager.IMPORTANCE_LOW).apply {
              description = "A quiet note after you mark something paid from a notification, with Undo."
            },
        ))
  }

  fun allowed(context: Context): Boolean =
      NotificationManagerCompat.from(context).areNotificationsEnabled() &&
          (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

  private fun prefs(context: Context) = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)

  private fun sentLog(context: Context): JSONObject = runCatching { JSONObject(prefs(context).getString("sent", "{}")!!) }.getOrDefault(JSONObject())

  private fun saveSent(context: Context, log: JSONObject) {
    val cutoff = System.currentTimeMillis() - 30L * 86_400_000
    val keys = log.keys().asSequence().toList()
    for (k in keys) if (log.optLong(k) < cutoff) log.remove(k)
    prefs(context).edit().putString("sent", log.toString()).apply()
  }

  private fun plan(context: Context, now: Long): List<Notify.Notice> {
    val snap = Mirror.read(context) ?: return emptyList()
    val b = snap.book
    return Notify.plan(b.profile, b.obligations, b.occs, now, horizon = 3)
  }

  private fun pending(context: Context, action: String, code: Int): PendingIntent =
      PendingIntent.getBroadcast(
          context, code, Intent(context, ReminderReceiver::class.java).setAction(action), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

  /** Sends anything due now, then sets the alarm for the next notice and for midnight. */
  fun reschedule(context: Context) {
    val now = System.currentTimeMillis()
    deliver(context, now)
    val sent = sentLog(context)
    val next = plan(context, now).firstOrNull { it.fireAt > now + EARLY_MS && !sent.has(it.id) }
    val am = context.getSystemService(AlarmManager::class.java)
    val fire = pending(context, ACTION_FIRE, 1)
    val backup = pending(context, ACTION_FIRE, 3)
    if (next != null) {
      // Inexact alarms may land up to an hour late, so a ten-minute window carries the usual case
      // and the doze-proof one backs it up. deliver() logs what it sent, so two firings post once.
      am.setWindow(AlarmManager.RTC_WAKEUP, next.fireAt, 10 * 60_000L, fire)
      am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.fireAt, backup)
    } else {
      am.cancel(fire)
      am.cancel(backup)
    }
    // Widgets say "today" and "tomorrow": redraw them just after midnight in the person's zone.
    val tz = Mirror.read(context)?.book?.tz ?: Dates.deviceTimeZone()
    val tomorrow = Dates.addDays(Dates.todayIn(tz, now), 1)
    am.set(AlarmManager.RTC, Dates.zonedToUtc(tomorrow, 0, tz, 1), pending(context, ACTION_MIDNIGHT, 2))
    ensureDailyWork(context)
  }

  fun cancelAll(context: Context) {
    val am = context.getSystemService(AlarmManager::class.java)
    am.cancel(pending(context, ACTION_FIRE, 1))
    am.cancel(pending(context, ACTION_FIRE, 3))
    NotificationManagerCompat.from(context).cancelAll()
    prefs(context).edit().clear().apply()
  }

  /** Posts every unsent notice whose moment has come. */
  @Synchronized
  fun deliver(context: Context, now: Long = System.currentTimeMillis()) {
    if (Mirror.read(context) == null) return
    val sent = sentLog(context)
    val due = Notify.dueNow(plan(context, now), now, EARLY_MS).filter { !sent.has(it.id) }
    if (due.isEmpty()) return
    if (allowed(context)) {
      if (due.size >= 3) postDigest(context, due, now) else due.forEach { post(context, it) }
    }
    // Logged even when notifications are off, so turning them on later doesn't dump old ones.
    due.forEach { sent.put(it.id, now) }
    saveSent(context, sent)
  }

  private fun openIntent(context: Context, itemKey: String?, op: String?, code: Int): PendingIntent {
    val i =
        Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    if (itemKey != null) i.putExtra(MainActivity.EXTRA_ITEM, itemKey)
    if (op != null) i.putExtra(MainActivity.EXTRA_DO, op)
    return PendingIntent.getActivity(context, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
  }

  private fun actionIntent(context: Context, itemKey: String, action: String, code: Int): PendingIntent =
      PendingIntent.getBroadcast(
          context,
          code,
          Intent(context, NoticeActionReceiver::class.java).setAction(action).putExtra(NoticeActionReceiver.EXTRA_KEY, itemKey),
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

  fun notificationId(itemKey: String) = itemKey.hashCode()

  @android.annotation.SuppressLint("MissingPermission")
  private fun post(context: Context, n: Notify.Notice) {
    val id = notificationId(n.itemKey)
    val auto = n.kind == Notify.Kind.AUTO || n.kind == Notify.Kind.CHECK
    val b =
        NotificationCompat.Builder(context, if (auto) CH_AUTO else CH_DUE)
            .setSmallIcon(R.drawable.ic_stat_dueline)
            .setColor(0xFFFFBD4A.toInt())
            .setContentTitle(n.title)
            .setContentText(n.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(n.body))
            .setContentIntent(openIntent(context, n.itemKey, null, id))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setWhen(n.fireAt)
            .setShowWhen(true)
    var code = id * 8
    for (a in n.actions) {
      when (a) {
        Notify.Action.PAY -> b.addAction(0, "Pay", openIntent(context, n.itemKey, "pay", ++code))
        Notify.Action.PAID -> b.addAction(0, "Mark paid", actionIntent(context, n.itemKey, NoticeActionReceiver.PAID, ++code))
        Notify.Action.AUTOPAID -> b.addAction(0, "Yes, it did", actionIntent(context, n.itemKey, NoticeActionReceiver.AUTOPAID, ++code))
        Notify.Action.FAILED -> b.addAction(0, "It failed", actionIntent(context, n.itemKey, NoticeActionReceiver.FAILED, ++code))
      }
    }
    if (n.needsYou) b.addAction(0, "Tomorrow", actionIntent(context, n.itemKey, NoticeActionReceiver.SNOOZE, ++code))
    NotificationManagerCompat.from(context).notify(id, b.build())
  }

  @android.annotation.SuppressLint("MissingPermission")
  private fun postDigest(context: Context, notices: List<Notify.Notice>, now: Long) {
    val d = Notify.digest(notices)
    val need = notices.any { it.needsYou }
    val style = NotificationCompat.InboxStyle().setSummaryText(d.title)
    notices.take(6).forEach { style.addLine("${it.label}  ${it.amountText}") }
    val n =
        NotificationCompat.Builder(context, if (need) CH_DUE else CH_AUTO)
            .setSmallIcon(R.drawable.ic_stat_dueline)
            .setColor(0xFFFFBD4A.toInt())
            .setContentTitle(d.title)
            .setContentText(d.body)
            .setStyle(style)
            .setContentIntent(openIntent(context, null, null, 7))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setWhen(now)
            .build()
    NotificationManagerCompat.from(context).notify("digest", 7, n)
  }

  /** "Send a test reminder" from You: proves notifications reach this phone. */
  @android.annotation.SuppressLint("MissingPermission")
  fun test(context: Context) {
    val n =
        NotificationCompat.Builder(context, CH_DUE)
            .setSmallIcon(R.drawable.ic_stat_dueline)
            .setColor(0xFFFFBD4A.toInt())
            .setContentTitle("Reminders work on this phone")
            .setContentText("This is how Dueline will tell you something needs you.")
            .setContentIntent(openIntent(context, null, null, 9))
            .setAutoCancel(true)
            .build()
    NotificationManagerCompat.from(context).notify("test", 9, n)
  }

  private fun ensureDailyWork(context: Context) {
    WorkManager.getInstance(context)
        .enqueueUniquePeriodicWork("daily", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<DailyWorker>(12, TimeUnit.HOURS).build())
  }

  class DailyWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
      reschedule(applicationContext)
      runBlocking { Widgets.updateAll(applicationContext) }
      return Result.success()
    }
  }

  internal fun isFire(action: String?) = action == ACTION_FIRE

  internal fun isMidnight(action: String?) = action == ACTION_MIDNIGHT
}
