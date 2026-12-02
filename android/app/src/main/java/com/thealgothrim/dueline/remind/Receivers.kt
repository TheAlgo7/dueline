package com.thealgothrim.dueline.remind

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.thealgothrim.dueline.R
import com.thealgothrim.dueline.core.Occurrence
import com.thealgothrim.dueline.data.Codec
import com.thealgothrim.dueline.data.Quick
import com.thealgothrim.dueline.widget.Widgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/** Runs a receiver's work off the main thread inside the broadcast's time budget. */
fun BroadcastReceiver.work(block: suspend () -> Unit) {
  val result = goAsync()
  CoroutineScope(Dispatchers.Default).launch {
    try {
      block()
    } finally {
      result.finish()
    }
  }
}

/** The reminder alarm, the midnight redraw, and anything that moves the clock or restarts the phone. */
class ReminderReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) = work {
    if (Reminders.isFire(intent.action)) Reminders.deliver(context)
    Reminders.reschedule(context)
    Widgets.updateAll(context)
  }
}

/**
 * Buttons on a reminder: Mark paid, Yes it did / It failed, and Tomorrow. They write straight to
 * the account (queued offline if needed) and leave a quiet confirmation with Undo.
 */
class NoticeActionReceiver : BroadcastReceiver() {
  companion object {
    const val EXTRA_KEY = "key"
    const val EXTRA_PREV = "prev"
    const val PAID = "com.thealgothrim.dueline.PAID"
    const val AUTOPAID = "com.thealgothrim.dueline.AUTOPAID"
    const val FAILED = "com.thealgothrim.dueline.FAILED"
    const val SNOOZE = "com.thealgothrim.dueline.SNOOZE"
    const val UNDO = "com.thealgothrim.dueline.UNDO"

    /** A quiet "done" note with Undo, after a one-tap answer from outside the app. */
    @SuppressLint("MissingPermission")
    fun confirm(context: Context, done: Quick.Done) {
      if (!Reminders.allowed(context)) return
      val key = done.item.key
      val undo =
          PendingIntent.getBroadcast(
              context,
              Reminders.notificationId(key) * 8 + 7,
              Intent(context, NoticeActionReceiver::class.java)
                  .setAction(UNDO)
                  .putExtra(EXTRA_KEY, key)
                  .putExtra(EXTRA_PREV, done.prev?.let { Codec.toJson(Codec.occurrenceMap(it) + ("id" to it.id)).toString() } ?: ""),
              PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
          )
      val n =
          NotificationCompat.Builder(context, Reminders.CH_DONE)
              .setSmallIcon(R.drawable.ic_stat_dueline)
              .setColor(0xFF70D79A.toInt())
              .setContentTitle(done.text)
              .addAction(0, "Undo", undo)
              .setTimeoutAfter(15_000)
              .setSilent(true)
              .build()
      NotificationManagerCompat.from(context).notify("done", Reminders.notificationId(key), n)
    }
  }

  override fun onReceive(context: Context, intent: Intent) = work {
    val key = intent.getStringExtra(EXTRA_KEY) ?: return@work
    val nm = NotificationManagerCompat.from(context)
    if (intent.action == UNDO) {
      nm.cancel("done", Reminders.notificationId(key))
      Quick.undo(context, key, prevFrom(intent.getStringExtra(EXTRA_PREV)))
      Widgets.updateAll(context)
      return@work
    }
    val op =
        when (intent.action) {
          PAID -> Quick.Op.PAID
          AUTOPAID -> Quick.Op.AUTOPAID
          FAILED -> Quick.Op.FAILED
          SNOOZE -> Quick.Op.SNOOZE
          else -> return@work
        }
    nm.cancel(Reminders.notificationId(key))
    Quick.run(context, key, op)?.let { confirm(context, it) }
    Widgets.updateAll(context)
  }

  @Suppress("UNCHECKED_CAST")
  private fun prevFrom(raw: String?): Occurrence? {
    if (raw.isNullOrEmpty()) return null
    return runCatching {
          val m = Codec.fromJson(Json.parseToJsonElement(raw)) as Map<String, Any?>
          Codec.occurrence(m["id"] as String, m)
        }
        .getOrNull()
  }
}
