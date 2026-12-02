package com.thealgothrim.dueline.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.thealgothrim.dueline.R
import com.thealgothrim.dueline.core.Dates
import com.thealgothrim.dueline.core.IsoDate
import com.thealgothrim.dueline.core.Item
import com.thealgothrim.dueline.core.Money
import com.thealgothrim.dueline.core.Presets
import com.thealgothrim.dueline.core.Timeline
import com.thealgothrim.dueline.data.AppState
import com.thealgothrim.dueline.data.Book
import com.thealgothrim.dueline.data.Toasts
import com.thealgothrim.dueline.remind.Reminders
import kotlinx.coroutines.delay
import com.thealgothrim.dueline.data.Tone as ToastTone

/** Today in the person's timezone; flips at midnight and when the app comes back. */
@Composable
fun rememberToday(tz: String): IsoDate {
  var bump by remember { mutableIntStateOf(0) }
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { bump++ }
  val today by produceState(Dates.todayIn(tz), tz, bump) {
    while (true) {
      value = Dates.todayIn(tz)
      delay(30_000)
    }
  }
  return today
}

@Composable
fun rememberItems(book: Book, today: IsoDate, from: IsoDate, to: IsoDate, orphans: Boolean = false): List<Item> =
    remember(book.obligations, book.occs, book.check, today, from, to, orphans) {
      Timeline.build(book.obligations, book.occs, Timeline.Options(today, from, to, book.check, orphans)).sortedWith(Timeline.ITEM_ORDER)
    }

fun plural(n: Int, one: String, many: String) = "$n ${if (n == 1) one else many}"

/** Remembers "Not now" on a banner for a week. */
private fun hidden(context: Context, key: String) = context.getSharedPreferences("ui", Context.MODE_PRIVATE).getLong(key, 0) > System.currentTimeMillis()

private fun hide(context: Context, key: String) = context.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putLong(key, System.currentTimeMillis() + 7 * 86_400_000L).apply()

@Composable
fun TopBar(title: String? = null, date: String? = null, offline: Boolean = false, actions: @Composable () -> Unit = {}) {
  Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(top = 8.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
      if (title != null) Text(title, style = Type.title)
      if (date != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(date, style = ts(15.sp, 560, P.ink2))
          if (offline) {
            Spacer(Modifier.width(10.dp))
            Icon(painterResource(R.drawable.lu_cloud_off), null, Modifier.size(13.dp), tint = P.ink3)
            Spacer(Modifier.width(4.dp))
            Text("Offline", style = ts(13.sp, 520, P.ink3))
          }
        }
      }
    }
    actions()
  }
}

@Composable
fun DueScreen(s: AppState) {
  val book = s.book
  val today = rememberToday(book.tz)
  val w = Timeline.dueWindow(today, 45)
  val items = rememberItems(book, today, w.from, w.to)
  val active = book.obligations.count { it.active }
  val summary = remember(items, today, book.profile.payday) { Timeline.summarize(items, today, book.profile.payday) }
  val secs =
      remember(items, today) {
        Timeline.sections(items, today).map { if (it.id == Timeline.SectionId.LATER) Timeline.Section(it.id, it.items.filter { i -> i.daysLeft <= 30 }) else it }.filter { it.items.isNotEmpty() }
      }
  val list = rememberLazyListState()
  LaunchedEffect(Nav.scrollTopTick) { if (Nav.scrollTopTick > 0) list.animateScrollToItem(0) }

  LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 128.dp)) {
    item("top") {
      TopBar(date = Dates.longDate(today), offline = s.offline) { IconBtn(R.drawable.lu_search, "Search", { Nav.open(Sheet.Search) }) }
    }
    if (!s.loaded) {
      item("loading") { Loading() }
      return@LazyColumn
    }
    if (active == 0) {
      item("onboarding") { Onboarding() }
      return@LazyColumn
    }
    item("hero") { Hero(summary) }
    item("stats") { Stats(summary) }
    item("banner") { Banners(s, active) }
    if (secs.isEmpty()) {
      item("calm") { Empty("All clear for a month.", "Nothing is due in the next 30 days. The calendar has everything after that.") }
    }
    secs.forEach { sec ->
      item("h-${sec.id}") {
        val open = sec.items.filter { !Timeline.isDone(it.state) }
        val sub = open.sumOf { it.amount ?: 0L }
        SectionHead(sec.id.title, if (sub > 0 && sec.id != Timeline.SectionId.CONFIRM) Money.inr(sub) else null, late = sec.id == Timeline.SectionId.OVERDUE)
      }
      items(sec.items.size, key = { "${sec.id}-${sec.items[it].key}" }) { i ->
        ItemRow(sec.items[i], today, Modifier.animateItem(), index = i, confirmInline = sec.id == Timeline.SectionId.CONFIRM)
      }
    }
    if (secs.isNotEmpty()) {
      item("foot") {
        Row(Modifier.fillMaxWidth().padding(top = 28.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
          Text("Showing the next 30 days. ", style = Type.small)
          LinkText("Open the calendar", { Nav.go(Tab.CALENDAR) }, P.ink2)
        }
      }
    }
  }
}

@Composable
private fun Hero(summary: Timeline.Summary) {
  val week = summary.week
  var last by remember { mutableStateOf(week.amount) }
  val up = week.amount >= last
  LaunchedEffect(week.amount) { last = week.amount }
  val digits = Money.digits(week.amount)
  val size = if (digits.length > 10) 48.sp else if (digits.length > 7) 56.sp else 64.sp
  Column(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 18.dp).rise(0)) {
    Row(verticalAlignment = Alignment.Top) {
      Text("₹", style = ts(size * 0.5f, 520, P.ink3), modifier = Modifier.padding(top = size.value.dp * 0.16f, end = 4.dp))
      RollingText(digits, Type.hero.copy(fontSize = size, lineHeight = size, color = if (week.amount == 0L) P.ink2 else P.ink), up = up)
    }
    val caption = buildAnnotatedString {
      if (week.count == 0) append("Nothing needs you this week.")
      else {
        withStyle(SpanStyle(color = P.ink, fontWeight = FontWeight(600))) { append(plural(week.count, "payment needs", "payments need") + " you") }
        append(" in the next 7 days")
        if (week.estimates > 0) append(", with ${plural(week.estimates, "estimate", "estimates")}")
        if (week.unknown > 0) append(". ${plural(week.unknown, "bill has", "bills have")} no amount yet")
        append(".")
      }
    }
    Text(caption, style = ts(16.sp, 450, P.ink2, line = 22.sp), modifier = Modifier.padding(top = 12.dp))
    if (summary.overdue.count > 0) Text("${Money.inr(summary.overdue.amount)} of it is overdue", style = ts(14.sp, 540, P.late), modifier = Modifier.padding(top = 6.dp))
  }
}

@Composable
private fun Stats(summary: Timeline.Summary) {
  Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).rise(1).clip(RoundedCornerShape(20.dp)).background(P.bg1).border(1.dp, P.line, RoundedCornerShape(20.dp))) {
    Stat(Money.inr(summary.auto.amount), if (summary.auto.count > 0) plural(summary.auto.count, "AutoPay", "AutoPays") + " this week" else "No AutoPays this week", P.auto, Modifier.weight(1f)) { Nav.go(Tab.CALENDAR) }
    Box(Modifier.width(1.dp).height(64.dp).align(Alignment.CenterVertically).background(P.line))
    val pd = summary.payday
    if (pd != null) Stat(Money.inr(pd.total.amount), "Before payday, ${Dates.shortDate(pd.date)}", P.ink, Modifier.weight(1f))
    else Stat(Money.inr(summary.month), "Due in the next 30 days", P.ink, Modifier.weight(1f))
  }
}

@Composable
private fun Stat(value: String, label: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier, onClick: (() -> Unit)? = null) {
  Column(modifier.then(if (onClick != null) Modifier.press(scaleTo = 0.97f, onClick = onClick) else Modifier).padding(horizontal = 16.dp, vertical = 14.dp)) {
    Text(value, style = ts(19.sp, 640, color, tracking = (-0.02).sp, num = true), maxLines = 1)
    Text(label, style = Type.small, modifier = Modifier.padding(top = 3.dp), maxLines = 2)
  }
}

@Composable
private fun Banners(s: AppState, count: Int) {
  val context = LocalContext.current
  var allowed by remember { mutableStateOf(Reminders.allowed(context)) }
  var tick by remember { mutableIntStateOf(0) }
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = Reminders.allowed(context) }
  val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
    allowed = Reminders.allowed(context)
    if (ok) {
      Reminders.reschedule(context)
      Toasts.show(nextReminderText(s.book), ToastTone.PAID, 6000)
    } else openNotificationSettings(context)
  }
  @Suppress("UNUSED_EXPRESSION") tick
  when {
    !allowed && !hidden(context, "hide.push") ->
        Banner(R.drawable.lu_bell_ring, "Get reminded before things are due.", "Dueline nudges you the morning a payment is due, and not a moment more.", "Turn on", {
          if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else openNotificationSettings(context)
        }, "Not now") {
          hide(context, "hide.push")
          tick++
        }
    s.account?.guest == true && count >= 3 && !hidden(context, "hide.guest") ->
        Banner(R.drawable.lu_shield_alert, "These payments only live on this phone.", "Save them to an account so a new phone doesn't mean starting over.", "Save them", { Nav.open(Sheet.Account(create = true)) }, "Later") {
          hide(context, "hide.guest")
          tick++
        }
  }
}

fun openNotificationSettings(context: Context) {
  context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** "First reminder: Rent, tomorrow at 9 am." */
fun nextReminderText(book: Book): String {
  val now = System.currentTimeMillis()
  val next = com.thealgothrim.dueline.core.Notify.upcoming(com.thealgothrim.dueline.core.Notify.plan(book.profile, book.obligations, book.occs, now, 30), now, 1).firstOrNull()
      ?: return "Reminders are on. Dueline will nudge you when something is due."
  val z = Dates.zoned(book.tz, next.fireAt)
  val today = Dates.todayIn(book.tz)
  val day = when (Dates.diffDays(today, z.date)) {
    0 -> "today"
    1 -> "tomorrow"
    else -> Dates.mediumDate(z.date, today)
  }
  return "Reminders are on. First: ${next.label}, $day at ${Dates.timeLabel(z.hour, z.minute)}."
}

@Composable
private fun Banner(icon: Int, title: String, body: String, action: String, onAction: () -> Unit, dismiss: String, onDismiss: () -> Unit) {
  Row(Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(18.dp)).background(P.bg1).border(1.dp, P.line, RoundedCornerShape(18.dp)).padding(16.dp)) {
    Icon(painterResource(icon), null, Modifier.padding(top = 1.dp).size(19.dp), tint = P.accent)
    Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)) {
      Text(title, style = ts(15.sp, 600, line = 20.sp))
      Text(body, style = ts(14.sp, 450, P.ink2, line = 20.sp), modifier = Modifier.padding(top = 3.dp))
      Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        LinkText(action, onAction)
        LinkText(dismiss, onDismiss, P.ink3)
      }
    }
  }
}

@Composable
private fun Onboarding() {
  Column(Modifier.fillMaxWidth().padding(top = 28.dp)) {
    Text("What do you pay every month?", style = ts(26.sp, 660, tracking = (-0.03).sp, line = 31.sp), modifier = Modifier.rise(0))
    Text(
        "Pick one to start. Cards, rent, the people you pay by UPI, subscriptions that renew on their own. Add the rest whenever.",
        style = Type.body,
        modifier = Modifier.padding(top = 10.dp).rise(1),
    )
    Spacer(Modifier.height(22.dp))
    Presets.KINDS.chunked(2).forEachIndexed { r, pair ->
      Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        pair.forEachIndexed { c, k ->
          Row(
              Modifier.weight(1f).rise(2 + r * 2 + c).clip(RoundedCornerShape(18.dp)).background(P.bg1).border(1.dp, P.line, RoundedCornerShape(18.dp))
                  .press { Nav.open(Sheet.Add(category = k.category)) }.padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
          ) {
            GlyphBox(null, k.category, Tone.NEUTRAL, 36.dp, mark = null)
            Spacer(Modifier.width(10.dp))
            Text(k.label, style = ts(14.5.sp, 560), maxLines = 2)
          }
        }
        if (pair.size == 1) Spacer(Modifier.weight(1f))
      }
    }
  }
}

@Composable
fun Loading() {
  Column(Modifier.fillMaxWidth().padding(top = 24.dp)) {
    val pulse = androidx.compose.animation.core.rememberInfiniteTransition(label = "load")
    val a by pulse.animateFloat(0.35f, 0.7f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(900), androidx.compose.animation.core.RepeatMode.Reverse), label = "a")
    Box(Modifier.width(200.dp).height(56.dp).clip(RoundedCornerShape(14.dp)).background(P.bg2.copy(alpha = a)))
    Spacer(Modifier.height(18.dp))
    repeat(4) {
      Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(P.bg2.copy(alpha = a)))
        Spacer(Modifier.width(14.dp))
        Column {
          Box(Modifier.width(150.dp).height(14.dp).clip(RoundedCornerShape(6.dp)).background(P.bg2.copy(alpha = a)))
          Spacer(Modifier.height(8.dp))
          Box(Modifier.width(100.dp).height(11.dp).clip(RoundedCornerShape(6.dp)).background(P.bg2.copy(alpha = a * 0.8f)))
        }
      }
    }
  }
}
