package com.thealgothrim.dueline.ui

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.thealgothrim.dueline.R
import com.thealgothrim.dueline.core.AutopayCheck
import com.thealgothrim.dueline.core.Dates
import com.thealgothrim.dueline.core.Importer
import com.thealgothrim.dueline.core.Notify
import com.thealgothrim.dueline.data.Actions
import com.thealgothrim.dueline.data.AppState
import com.thealgothrim.dueline.data.Auth
import com.thealgothrim.dueline.data.Toasts
import com.thealgothrim.dueline.remind.Reminders
import com.thealgothrim.dueline.widget.Widgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.thealgothrim.dueline.data.Tone as ToastTone

private data class WidgetInfo(val receiver: Class<*>, val name: String, val what: String, val icon: Int)

private val WIDGETS =
    listOf(
        WidgetInfo(com.thealgothrim.dueline.widget.NeedsReceiver::class.java, "Needs you", "This week's total, and what it's made of", R.drawable.lu_indian_rupee),
        WidgetInfo(com.thealgothrim.dueline.widget.NextReceiver::class.java, "Next up", "The next payment, with Pay and Paid on it", R.drawable.lu_clock),
        WidgetInfo(com.thealgothrim.dueline.widget.ListReceiver::class.java, "Due list", "Everything due, a tick on every row", R.drawable.lu_list_checks),
        WidgetInfo(com.thealgothrim.dueline.widget.WeekReceiver::class.java, "This week", "Seven days, and what lands on each", R.drawable.lu_calendar_days),
        WidgetInfo(com.thealgothrim.dueline.widget.AutoReceiver::class.java, "AutoPay", "What charges next, and any to confirm", R.drawable.lu_zap),
        WidgetInfo(com.thealgothrim.dueline.widget.PeopleReceiver::class.java, "Pay someone", "Your payees, one tap from the home screen", R.drawable.lu_hand_coins),
    )

@Composable
fun YouScreen(s: AppState) {
  val context = LocalContext.current
  val activity = LocalActivity.current
  val scope = rememberCoroutineScope()
  val account = s.account ?: return
  val profile = s.book.profile
  var allowed by remember { mutableStateOf(Reminders.allowed(context)) }
  var busy by remember { mutableStateOf(false) }
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = Reminders.allowed(context) }
  val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
    allowed = Reminders.allowed(context)
    if (allowed) {
      Reminders.reschedule(context)
      Toasts.show(nextReminderText(s.book), ToastTone.PAID, 6000)
    } else openNotificationSettings(context)
  }
  val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
    if (uri == null) return@rememberLauncherForActivityResult
    scope.launch {
      runCatching {
            val json = Actions.exportJson()
            withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) } }
          }
          .onSuccess { Toasts.show("Exported", ToastTone.PAID) }
          .onFailure { Toasts.show("Export needs a connection. Try again online.", ToastTone.LATE) }
    }
  }
  val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
    if (uri == null) return@rememberLauncherForActivityResult
    scope.launch {
      val text = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.getOrNull() }
      if (text == null) {
        Toasts.show("That file couldn't be read.", ToastTone.LATE)
        return@launch
      }
      try {
        Nav.open(Sheet.Import(Importer.plan(text, s.book.obligations, s.book.payees, Actions::newId)))
      } catch (e: Importer.Invalid) {
        Toasts.show(e.message ?: "That isn't a Dueline file.", ToastTone.LATE)
      }
    }
  }

  LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 128.dp)) {
    item("top") { TopBar(title = "You") }

    item("account") {
      Group(Modifier.padding(top = 10.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
          Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(P.bg2), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.lu_user_round), null, Modifier.size(20.dp), tint = P.ink2)
          }
          Spacer(Modifier.width(14.dp))
          Column(Modifier.weight(1f)) {
            Text(if (account.guest) "Guest on this phone" else account.name ?: account.email ?: "Your account", style = ts(16.sp, 600))
            Text(
                if (account.guest) "Your payments are saved on this phone only."
                else "Signed in with ${account.provider}${if (account.name != null && account.email != null) " · ${account.email}" else ""}. Synced across your devices.",
                style = Type.small,
                modifier = Modifier.padding(top = 2.dp),
            )
          }
        }
        if (account.guest) {
          Hairline()
          Column(Modifier.padding(vertical = 14.dp)) {
            GoogleButton("Save with Google", busy) {
              scope.launch {
                busy = true
                runCatching { Auth.signInWithGoogle(activity ?: context) }
                    .onSuccess { Toasts.show("Saved to your Google account", ToastTone.PAID) }
                    .onFailure { Toasts.show(Auth.friendly(it), ToastTone.LATE) }
                busy = false
              }
            }
            Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) { LinkText("Use email instead", { Nav.open(Sheet.Account(create = true, email = true)) }, P.ink2) }
          }
        }
      }
    }

    item("reminders") {
      GroupTitle("Reminders")
      Group {
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) {
            Text("Reminders on this phone", style = ts(15.5.sp, 560))
            Text(if (allowed) "On. They work offline, planned right here." else "Off. Allow notifications to be reminded.", style = Type.small, modifier = Modifier.padding(top = 3.dp))
          }
          Switch(allowed) {
            if (allowed) openNotificationSettings(context)
            else if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else openNotificationSettings(context)
          }
        }
        if (allowed) {
          Hairline()
          NavRow("Send a test reminder", R.drawable.lu_bell_ring) {
            Reminders.test(context)
            Toasts.show("Sent. Look at your notifications.", ToastTone.PAID)
          }
        }
        Hairline()
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) {
            Text("Morning reminder", style = ts(15.5.sp, 560))
            Text("When reminders go out each day.", style = Type.small, modifier = Modifier.padding(top = 3.dp))
          }
          Picker(Dates.hourLabel(profile.remindHour), (6..23).map { it to Dates.hourLabel(it) }) { h -> Actions.updateProfile { it.copy(remindHour = h) } }
        }
        Hairline()
        ToggleRow("Evening nudge", "At ${Dates.hourLabel(profile.eveningHour)}, only if something due today is still unpaid.", profile.evening) { v -> Actions.updateProfile { it.copy(evening = v) } }
        Hairline()
        Column(Modifier.padding(vertical = 14.dp)) {
          Text("After an AutoPay date", style = ts(15.5.sp, 560))
          Text("Dueline never marks an AutoPay as paid on its own unless you say so.", style = Type.small, modifier = Modifier.padding(top = 3.dp, bottom = 12.dp))
          Seg(profile.autopayCheck, listOf(AutopayCheck.ASK to "Ask me", AutopayCheck.ASSUME to "Assume paid"), { v -> Actions.updateProfile { it.copy(autopayCheck = v) } })
        }
        val coming = remember(s.book) {
          val now = System.currentTimeMillis()
          Notify.upcoming(Notify.plan(profile, s.book.obligations, s.book.occs, now, 30), now, 3)
        }
        if (coming.isNotEmpty()) {
          val today = Dates.todayIn(profile.tz)
          val text = coming.joinToString("; ") { n ->
            val z = Dates.zoned(profile.tz, n.fireAt)
            val time = Dates.timeLabel(z.hour, z.minute)
            "${n.label} (${if (z.date == today) "today $time" else "${Dates.mediumDate(z.date, today)}, $time"})"
          }
          Text("Coming up: $text.", style = Type.small, modifier = Modifier.padding(bottom = 14.dp))
        }
      }
    }

    item("widgets") {
      GroupTitle("Widgets")
      Group {
        Text("Put what needs you on the home screen. Tick a payment off right from it.", style = Type.small, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
        WIDGETS.forEachIndexed { i, w ->
          if (i > 0) Hairline()
          Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(P.bg2), contentAlignment = Alignment.Center) {
              Icon(painterResource(w.icon), null, Modifier.size(18.dp), tint = P.accent)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
              Text(w.name, style = ts(15.sp, 580))
              Text(w.what, style = Type.small)
            }
            Text("Add", style = ts(14.5.sp, 640, P.accent), modifier = Modifier.clip(RoundedCornerShape(10.dp)).press { pinWidget(context, w) }.padding(8.dp))
          }
        }
      }
    }

    item("money") {
      GroupTitle("Money")
      Group {
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) {
            Text("Payday", style = ts(15.5.sp, 560))
            Text("See what's due before salary lands. Short months use their last day.", style = Type.small, modifier = Modifier.padding(top = 3.dp))
          }
          Picker(profile.payday?.let { Dates.ordinal(it) } ?: "Not set", listOf<Pair<Int?, String>>(null to "Not set") + (1..31).map { it to Dates.ordinal(it) }) { d ->
            Actions.updateProfile { it.copy(payday = d) }
          }
        }
        Hairline()
        NavRow("Payment history", R.drawable.lu_history) { Nav.open(Sheet.History) }
      }
    }

    item("app") {
      GroupTitle("This app")
      Group {
        NavRow("Export my data", R.drawable.lu_download, value = "JSON", chevron = false) { export.launch("dueline-${Dates.todayIn(profile.tz)}.json") }
        Hairline()
        NavRow("Import payments", R.drawable.lu_upload, value = "JSON", chevron = false) { import.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
        if (!account.guest) {
          Hairline()
          NavRow("Sign out", R.drawable.lu_log_out, chevron = false) { scope.launch { Auth.signOut(context) } }
        }
        Hairline()
        NavRow("Delete everything", R.drawable.lu_trash_2, chevron = false, danger = true) { Nav.open(Sheet.Delete) }
      }
    }

    item("credit") {
      Column(Modifier.fillMaxWidth().padding(top = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        MarkLogo(22.dp)
        Text(
            "Dueline never moves money, never asks for a card number or UPI PIN, and has no ads or trackers.",
            style = Type.small,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp),
        )
        Text("Designed and built by Gaurav Kumar · The Algothrim", style = ts(13.sp, 520, P.ink3), modifier = Modifier.padding(top = 8.dp).press(haptic = false) {
          context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://thealgothrim.com")))
        })
        Text("Version ${com.thealgothrim.dueline.BuildConfig.VERSION_NAME}", style = ts(12.sp, 450, P.ink4), modifier = Modifier.padding(top = 6.dp))
      }
    }
  }
}

private fun pinWidget(context: android.content.Context, w: WidgetInfo) {
  val m = AppWidgetManager.getInstance(context)
  if (Build.VERSION.SDK_INT >= 26 && m.isRequestPinAppWidgetSupported) {
    m.requestPinAppWidget(ComponentName(context, w.receiver), null, null)
    kotlinx.coroutines.CoroutineScope(Dispatchers.Default).launch { Widgets.updateAll(context) }
  } else {
    Toasts.show("Long-press your home screen, tap Widgets, then find Dueline.")
  }
}

/** A value that opens a short list. */
@Composable
fun <T> Picker(label: String, options: List<Pair<T, String>>, onPick: (T) -> Unit) {
  var open by remember { mutableStateOf(false) }
  Box {
    Row(Modifier.clip(RoundedCornerShape(12.dp)).background(P.bg2).press { open = true }.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(label, style = ts(14.5.sp, 580))
      Spacer(Modifier.width(4.dp))
      Icon(painterResource(R.drawable.lu_chevron_down), null, Modifier.size(16.dp), tint = P.ink3)
    }
    DropdownMenu(open, { open = false }, containerColor = P.bg2, shape = RoundedCornerShape(16.dp), modifier = Modifier.height(320.dp)) {
      options.forEach { (v, l) ->
        DropdownMenuItem({ Text(l, style = ts(15.sp, if (l == label) 640 else 480, if (l == label) P.accent else P.ink)) }, onClick = {
          open = false
          onPick(v)
        })
      }
    }
  }
}

/** Google's button: light, so it reads as Google's, with the G in ink. */
@Composable
fun GoogleButton(label: String = "Continue with Google", busy: Boolean = false, onClick: () -> Unit) {
  Row(
      Modifier.fillMaxWidth().height(54.dp).clip(CircleShape).background(P.ink).press(enabled = !busy, onClick = onClick),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
  ) {
    if (busy) androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), color = P.bg, strokeWidth = 2.dp)
    else Icon(painterResource(R.drawable.si_google), null, Modifier.size(18.dp), tint = P.bg)
    Spacer(Modifier.width(10.dp))
    Text(if (busy) "One moment" else label, style = Type.button.copy(color = P.bg))
  }
}

