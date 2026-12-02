package com.thealgothrim.dueline.widget

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import com.thealgothrim.dueline.R
import com.thealgothrim.dueline.core.Dates
import com.thealgothrim.dueline.core.Item
import com.thealgothrim.dueline.core.ItemState
import com.thealgothrim.dueline.core.Marks
import com.thealgothrim.dueline.core.Money
import com.thealgothrim.dueline.core.Timeline
import com.thealgothrim.dueline.ui.Glyphs
import com.thealgothrim.dueline.ui.P
import com.thealgothrim.dueline.ui.toneFor
import kotlinx.coroutines.flow.MutableStateFlow

object Widgets {
  /** Bumped on every data change; running widget sessions reload the mirror when it moves. */
  internal val version = MutableStateFlow(0)

  private fun all() = listOf(NeedsWidget(), NextWidget(), ListWidget(), WeekWidget(), AutoWidget(), PeopleWidget())

  suspend fun updateAll(context: Context) {
    version.value += 1
    for (w in all()) runCatching { w.updateAll(context) }
  }

  val RECEIVERS = listOf(NeedsReceiver::class, NextReceiver::class, ListReceiver::class, WeekReceiver::class, AutoReceiver::class, PeopleReceiver::class)

  /** The widget picker's previews (Android 15+). Rate-limited by the system, so once per version. */
  suspend fun publishPreviews(context: Context) {
    if (Build.VERSION.SDK_INT < 35) return
    val prefs = context.getSharedPreferences("widgets", Context.MODE_PRIVATE)
    val stamp = "previews-${com.thealgothrim.dueline.BuildConfig.VERSION_CODE}"
    if (prefs.getBoolean(stamp, false)) return
    val m = GlanceAppWidgetManager(context)
    val ok = RECEIVERS.all { runCatching { m.setWidgetPreviews(it) == GlanceAppWidgetManager.SET_WIDGET_PREVIEWS_RESULT_SUCCESS }.getOrDefault(false) }
    if (ok) prefs.edit().putBoolean(stamp, true).apply()
  }
}

abstract class DuelineWidget : GlanceAppWidget() {
  override val sizeMode: SizeMode = SizeMode.Exact

  override suspend fun provideGlance(context: Context, id: GlanceId) {
    provideContent {
      val v by Widgets.version.collectAsState()
      val m = remember(v) { Model.load(context) }
      if (m.signedIn) Body(m) else SignedOut()
    }
  }

  override suspend fun providePreview(context: Context, widgetCategory: Int) {
    provideContent { Body(Demo.model()) }
  }

  @Composable abstract fun Body(m: Model)
}

@Composable
private fun SignedOut() {
  val context = LocalContext.current
  Frame(GlanceModifier.clickable(openApp(context))) {
    Column(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
      Logo(28.dp)
      Spacer(GlanceModifier.height(10.dp))
      T("Open Dueline", 14.sp, P.ink, FontWeight.Medium)
      T("Your payments show here", 12.sp, P.ink3)
    }
  }
}

/** The big one: how much needs you this week. Wide sizes list what it's made of. */
class NeedsWidget : DuelineWidget() {
  @Composable
  override fun Body(m: Model) {
    val context = LocalContext.current
    val size = LocalSize.current
    val week = m.summary.week
    val wide = size.width >= 250.dp
    val short = size.height < 130.dp
    // Narrow but tall: what it's made of goes under the total instead of beside it.
    val under = if (!wide && size.height >= 230.dp) ((size.height.value - 200) / 40).toInt().coerceIn(1, 5) else 0
    Frame(GlanceModifier.clickable(openApp(context))) {
      Row(GlanceModifier.fillMaxSize()) {
        Column(GlanceModifier.defaultWeight().fillMaxSize()) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Logo(16.dp)
            Spacer(GlanceModifier.width(7.dp))
            T("Next 7 days", 12.sp, P.ink3)
          }
          if (under == 0) Spacer(GlanceModifier.defaultWeight()) else Spacer(GlanceModifier.height(14.dp))
          if (week.count == 0) {
            T("All clear", if (short) 22.sp else 26.sp, P.ink2, FontWeight.Bold)
            T("Nothing needs you this week", 12.sp, P.ink3, maxLines = 2)
          } else {
            val digits = Money.digits(week.amount)
            // Sized to the column it sits in, so a big total never clips at 2x2.
            val column = if (wide && m.weekNeeds.isNotEmpty()) (size.width.value - 46) / 2 else size.width.value - 32
            val fit = ((column - 16) / (digits.length * 0.62f)).coerceIn(18f, if (short) 26f else 34f)
            val big = fit.sp
            Row(verticalAlignment = Alignment.Top) {
              T("₹", 17.sp, P.ink3, FontWeight.Medium, GlanceModifier.padding(top = 4.dp))
              Spacer(GlanceModifier.width(2.dp))
              T(digits, big, P.ink, FontWeight.Bold)
            }
            T(if (size.width < 170.dp) "${week.count} need${if (week.count == 1) "s" else ""} you" else plural(week.count, "payment needs you", "payments need you"), 12.sp, P.ink2)
            if (m.summary.overdue.count > 0 && !short) T("${m.summary.overdue.count} overdue", 12.sp, P.late, FontWeight.Medium)
          }
          if (under > 0 && m.weekNeeds.isNotEmpty()) {
            Spacer(GlanceModifier.defaultWeight())
            Column(GlanceModifier.fillMaxWidth()) { m.weekNeeds.take(under).forEach { item -> NeedsLine(item, m) } }
          }
        }
        if (wide && m.weekNeeds.isNotEmpty()) {
          Spacer(GlanceModifier.width(14.dp))
          Column(GlanceModifier.defaultWeight().fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            val rows = ((size.height.value - 32) / 40).toInt().coerceIn(2, 9)
            m.weekNeeds.take(rows).forEach { item -> NeedsLine(item, m) }
          }
        }
      }
    }
  }
}

@Composable
private fun NeedsLine(item: Item, m: Model) {
  val context = LocalContext.current
  Row(GlanceModifier.fillMaxWidth().padding(vertical = 4.dp).clickable(openApp(context, item = item.key)), verticalAlignment = Alignment.CenterVertically) {
    Column(GlanceModifier.defaultWeight()) {
      T(item.ob.title, 13.sp, P.ink, FontWeight.Medium)
      val (text, color) = meta(item, m.today, withRoute = false)
      T(text, 11.sp, color)
    }
    T(amountText(item), 13.sp, P.ink2, FontWeight.Medium)
  }
}

/** The very next thing that needs you, with Pay and Paid right on it. */
class NextWidget : DuelineWidget() {
  @Composable
  override fun Body(m: Model) {
    val context = LocalContext.current
    val size = LocalSize.current
    val item = m.next
    val confirm = m.confirm.firstOrNull()
    if (item == null && confirm != null) return ConfirmCard(m, confirm)
    if (item == null) {
      Frame(GlanceModifier.clickable(openApp(context))) {
        Column(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
          RoundButton(R.drawable.lu_circle_check, "Done", openApp(context), bg = P.soft(P.paid), fg = P.paid, size = 34.dp)
          Spacer(GlanceModifier.height(10.dp))
          T("Nothing needs you", 15.sp, P.ink, FontWeight.Medium)
          val auto = m.autos.firstOrNull()
          T(auto?.let { "Next: ${it.ob.title} on AutoPay" } ?: "Enjoy the quiet", 12.sp, P.ink3, maxLines = 2)
        }
      }
      return
    }
    val (metaText, metaColor) = meta(item, m.today)
    val open = openApp(context, item = item.key)
    val pay = if (item.amount == null) open else openApp(context, op = "pay", item = item.key)
    if (size.height < 130.dp) {
      Frame(GlanceModifier.clickable(open), pad = 12.dp) {
        Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
          ItemGlyph(item, 38.dp)
          Spacer(GlanceModifier.width(12.dp))
          Column(GlanceModifier.defaultWeight()) {
            T(item.ob.title, 14.sp, P.ink, FontWeight.Medium)
            T(metaText, 12.sp, metaColor)
          }
          Spacer(GlanceModifier.width(8.dp))
          T(amountText(item), 14.sp, P.ink, FontWeight.Medium)
          Spacer(GlanceModifier.width(10.dp))
          PaidButton(item)
        }
      }
      return
    }
    // Grows with the widget: a bigger hero, then everything after it with icons, and a footer
    // that holds the bottom so a large widget never ends in an empty block.
    val h = size.height.value
    val big = h >= 380
    val hero = if (big) 52.dp else 40.dp
    val pill = if (big) 46.dp else 36.dp
    val used = if (big) 330f else 240f
    val after =
        if (h >= 250) (m.needs + m.autos).filter { it.key != item.key && it.ob.active }.distinctBy { it.key }.sortedBy { it.due }.take(((h - used) / 46).toInt().coerceIn(1, 9))
        else emptyList()
    Frame(GlanceModifier.clickable(open), pad = if (big) 20.dp else 16.dp) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        ItemGlyph(item, hero)
        Spacer(GlanceModifier.width(if (big) 14.dp else 12.dp))
        Column(GlanceModifier.defaultWeight()) {
          T(item.ob.title, if (big) 18.sp else 15.sp, P.ink, FontWeight.Medium)
          T(metaText, if (big) 13.sp else 12.sp, metaColor)
        }
      }
      if (after.isEmpty()) Spacer(GlanceModifier.defaultWeight()) else Spacer(GlanceModifier.height(if (big) 22.dp else 16.dp))
      T(amountText(item), if (big) 42.sp else if (size.width < 180.dp) 24.sp else 28.sp, if (item.amount == null) P.ink3 else P.ink, FontWeight.Bold)
      Spacer(GlanceModifier.height(if (big) 14.dp else 10.dp))
      Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Pill(if (item.amount == null) "Add amount" else "Pay", pay, P.accent, P.accentInk, GlanceModifier.defaultWeight(), h = pill)
        Spacer(GlanceModifier.width(8.dp))
        Pill("Paid", actionRunCallback<PaidAction>(actionParametersOf(KEY to item.key)), P.bg2, P.ink, GlanceModifier.defaultWeight(), h = pill)
      }
      if (after.isNotEmpty()) {
        Spacer(GlanceModifier.height(if (big) 24.dp else 18.dp))
        // Glance drops a column's children past ten, so each block is its own column.
        Column(GlanceModifier.fillMaxWidth()) {
          T("Coming up", 12.sp, P.ink3, FontWeight.Medium, GlanceModifier.padding(bottom = 2.dp))
          after.forEach { NextLine(it, m) }
        }
        Spacer(GlanceModifier.defaultWeight())
        if (big) Column(GlanceModifier.fillMaxWidth()) {
          Box(GlanceModifier.fillMaxWidth().height(1.dp).background(cp(P.bg2))) {}
          Row(GlanceModifier.fillMaxWidth().padding(top = 12.dp).clickable(openApp(context)), verticalAlignment = Alignment.CenterVertically) {
            Logo(16.dp)
            Spacer(GlanceModifier.width(8.dp))
            val week = m.summary.week
            T(if (week.amount > 0) "${Money.inr(week.amount)} needs you this week" else "Nothing else this week", 12.sp, P.ink2, modifier = GlanceModifier.defaultWeight())
            T("Open", 12.sp, P.accent, FontWeight.Medium)
          }
        }
      }
    }
  }
}

@Composable
private fun NextLine(item: Item, m: Model) {
  val context = LocalContext.current
  val (text, color) = meta(item, m.today, withRoute = false)
  Row(GlanceModifier.fillMaxWidth().padding(vertical = 5.dp).clickable(openApp(context, item = item.key)), verticalAlignment = Alignment.CenterVertically) {
    ItemGlyph(item, 32.dp)
    Spacer(GlanceModifier.width(11.dp))
    Column(GlanceModifier.defaultWeight()) {
      T(item.ob.title, 13.sp, P.ink, FontWeight.Medium)
      T(text, 11.sp, color)
    }
    T(amountText(item), 13.sp, P.ink2, FontWeight.Medium)
  }
}

@Composable
private fun ConfirmCard(m: Model, item: Item) {
  val context = LocalContext.current
  Frame(GlanceModifier.clickable(openApp(context, item = item.key))) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      ItemGlyph(item, 40.dp)
      Spacer(GlanceModifier.width(12.dp))
      Column(GlanceModifier.defaultWeight()) {
        T(item.ob.title, 15.sp, P.ink, FontWeight.Medium)
        T("AutoPay was due ${Dates.shortDate(item.due)}", 12.sp, P.auto)
      }
    }
    Spacer(GlanceModifier.defaultWeight())
    T("Did it go through?", 16.sp, P.ink, FontWeight.Medium)
    Spacer(GlanceModifier.height(10.dp))
    Row(GlanceModifier.fillMaxWidth()) {
      Pill("It did", actionRunCallback<AutoYesAction>(actionParametersOf(KEY to item.key)), P.soft(P.paid), P.paid, GlanceModifier.defaultWeight())
      Spacer(GlanceModifier.width(8.dp))
      Pill("It failed", actionRunCallback<AutoNoAction>(actionParametersOf(KEY to item.key)), P.bg2, P.ink2, GlanceModifier.defaultWeight())
    }
  }
}

/** The Due list itself, scrollable, with a tick on every row. */
class ListWidget : DuelineWidget() {
  private sealed interface Line {
    data class Head(val title: String, val late: Boolean) : Line

    data class Row(val item: Item) : Line
  }

  @Composable
  override fun Body(m: Model) {
    val context = LocalContext.current
    val narrow = LocalSize.current.width < 230.dp
    val lines = ArrayList<Line>()
    for (s in Timeline.sections(m.items, m.today)) {
      lines += Line.Head(s.id.title, s.id == Timeline.SectionId.OVERDUE)
      s.items.forEach { lines += Line.Row(it) }
    }
    Frame(pad = 14.dp) {
      Row(GlanceModifier.fillMaxWidth().padding(start = 2.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(GlanceModifier.defaultWeight().clickable(openApp(context)), verticalAlignment = Alignment.CenterVertically) {
          Logo(16.dp)
          Spacer(GlanceModifier.width(8.dp))
          T("Due", 15.sp, P.ink, FontWeight.Medium)
          if (m.summary.week.amount > 0 && !narrow) {
            Spacer(GlanceModifier.width(8.dp))
            T("${Money.inr(m.summary.week.amount)} this week", 12.sp, P.ink3)
          }
        }
        RoundButton(R.drawable.lu_plus, "Add a payment", openApp(context, op = "add"), bg = P.accent, fg = P.accentInk, size = 30.dp)
      }
      if (lines.isEmpty()) {
        Box(GlanceModifier.fillMaxSize().clickable(openApp(context)), contentAlignment = Alignment.Center) {
          T("Nothing due in the next 30 days", 13.sp, P.ink3)
        }
        return@Frame
      }
      LazyColumn(GlanceModifier.fillMaxSize()) {
        items(lines, itemId = { l -> if (l is Line.Row) l.item.key.hashCode().toLong() else ("h" + (l as Line.Head).title).hashCode().toLong() }) { l ->
          when (l) {
            is Line.Head -> T(l.title, 12.sp, if (l.late) P.late else P.ink3, FontWeight.Medium, GlanceModifier.padding(start = 2.dp, top = 8.dp, bottom = 4.dp))
            is Line.Row -> ListRow(m, l.item)
          }
        }
      }
    }
  }

  @Composable
  private fun ListRow(m: Model, item: Item) {
    val context = LocalContext.current
    val done = Timeline.isDone(item.state)
    val (metaText, metaColor) = meta(item, m.today)
    Row(GlanceModifier.fillMaxWidth().padding(vertical = 5.dp).clickable(openApp(context, item = item.key)), verticalAlignment = Alignment.CenterVertically) {
      ItemGlyph(item, 34.dp)
      Spacer(GlanceModifier.width(11.dp))
      Column(GlanceModifier.defaultWeight()) {
        T(item.ob.title, 14.sp, if (done) P.ink3 else P.ink, FontWeight.Medium)
        T(metaText, 11.sp, metaColor)
      }
      Spacer(GlanceModifier.width(8.dp))
      T(amountText(item), 13.sp, if (done) P.ink4 else P.ink2, FontWeight.Medium)
      if (Timeline.needsYou(item.state)) {
        Spacer(GlanceModifier.width(8.dp))
        PaidButton(item, 30.dp)
      }
    }
  }
}

/** Seven days at a glance: what lands on each day, coloured by what it needs. */
class WeekWidget : DuelineWidget() {
  @Composable
  override fun Body(m: Model) {
    val context = LocalContext.current
    val size = LocalSize.current
    val tall = size.height >= 150.dp
    Frame(pad = 14.dp) {
      Row(GlanceModifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp).clickable(openApp(context, op = "calendar")), verticalAlignment = Alignment.CenterVertically) {
        T("This week", 14.sp, P.ink, FontWeight.Medium, GlanceModifier.defaultWeight())
        val total = m.items.filter { (Timeline.needsYou(it.state) || it.state == ItemState.AUTO) && it.daysLeft in 0..6 }.sumOf { it.amount ?: 0L } +
            m.summary.overdue.amount
        T(if (total > 0) Money.inr(total) else "Nothing due", 13.sp, P.ink2, FontWeight.Medium)
      }
      val listed = if (size.height >= 220.dp) ((size.height.value - 170) / 40).toInt().coerceIn(1, 6) else 0
      if (listed > 0) {
        Spacer(GlanceModifier.height(6.dp))
        val week = m.items.filter { (Timeline.needsYou(it.state) || it.state == ItemState.AUTO) && it.daysLeft <= 6 }
        if (week.isEmpty()) T("Nothing lands this week", 12.sp, P.ink3, modifier = GlanceModifier.padding(start = 2.dp, top = 4.dp))
        Column(GlanceModifier.fillMaxWidth()) { week.take(listed).forEach { NeedsLine(it, m) } }
      }
      Spacer(GlanceModifier.defaultWeight())
      Row(GlanceModifier.fillMaxWidth()) {
        for (i in 0..6) {
          val date = Dates.addDays(m.today, i)
          val day = m.onDay(date) + if (i == 0) m.items.filter { it.state == ItemState.OVERDUE } else emptyList()
          val owed = day.filter { Timeline.needsYou(it.state) || it.state == ItemState.AUTO }
          Box(GlanceModifier.defaultWeight().padding(horizontal = 2.dp)) {
          Column(
              GlanceModifier.fillMaxWidth().cornerRadius(14.dp).background(cp(if (i == 0) P.bg2 else P.bg1)).padding(vertical = 8.dp)
                  .clickable(openApp(context, op = "calendar", date = date)),
              horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            T(Model.dayLabel(date, m.today), 10.sp, if (i == 0) P.accent else P.ink3, FontWeight.Medium)
            T(Dates.d(date).toString(), 17.sp, if (day.isEmpty()) P.ink4 else P.ink, FontWeight.Bold)
            Spacer(GlanceModifier.height(5.dp))
            Row(GlanceModifier.height(6.dp)) {
              day.take(3).forEachIndexed { n, it ->
                if (n > 0) Spacer(GlanceModifier.width(3.dp))
                Box(GlanceModifier.size(6.dp).cornerRadius(3.dp).background(cp(toneFor(it).color))) {}
              }
            }
            if (tall) {
              Spacer(GlanceModifier.height(5.dp))
              val sum = owed.sumOf { it.amount ?: 0L }
              T(if (sum > 0) Money.compact(sum) else " ", 10.sp, P.ink3)
            }
          }
          }
        }
      }
    }
  }
}

/** What AutoPay will take in the next two weeks, and any it needs you to confirm. */
class AutoWidget : DuelineWidget() {
  @Composable
  override fun Body(m: Model) {
    val context = LocalContext.current
    val size = LocalSize.current
    val rows = ((size.height.value - 64) / 44).toInt().coerceIn(1, 9)
    Frame(GlanceModifier.clickable(openApp(context)), pad = 14.dp) {
      Row(GlanceModifier.fillMaxWidth().padding(start = 2.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.glance.Image(
            androidx.glance.ImageProvider(R.drawable.lu_zap), null, GlanceModifier.size(15.dp), colorFilter = androidx.glance.ColorFilter.tint(cp(P.auto)))
        Spacer(GlanceModifier.width(7.dp))
        T("AutoPay", 14.sp, P.ink, FontWeight.Medium, GlanceModifier.defaultWeight())
        val sum = m.autos.sumOf { it.amount ?: 0L }
        if (sum > 0) T("${Money.inr(sum)} in 14 days", 12.sp, P.auto)
      }
      val confirm = m.confirm.firstOrNull()
      var left = rows
      if (confirm != null) {
        Row(GlanceModifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
          ItemGlyph(confirm, 30.dp)
          Spacer(GlanceModifier.width(10.dp))
          Column(GlanceModifier.defaultWeight()) {
            T(confirm.ob.title, 13.sp, P.ink, FontWeight.Medium)
            T("Went through?", 11.sp, P.auto)
          }
          Pill("Yes", actionRunCallback<AutoYesAction>(actionParametersOf(KEY to confirm.key)), P.soft(P.paid), P.paid, h = 30.dp)
          Spacer(GlanceModifier.width(6.dp))
          Pill("No", actionRunCallback<AutoNoAction>(actionParametersOf(KEY to confirm.key)), P.bg2, P.ink2, h = 30.dp)
        }
        left -= 1
      }
      if (m.autos.isEmpty() && confirm == null) {
        Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) { T("No AutoPays in the next two weeks", 12.sp, P.ink3, maxLines = 2) }
        return@Frame
      }
      Column(GlanceModifier.fillMaxWidth()) {
      m.autos.take(left.coerceAtLeast(0)).forEach { item ->
        Row(GlanceModifier.fillMaxWidth().padding(vertical = 4.dp).clickable(openApp(context, item = item.key)), verticalAlignment = Alignment.CenterVertically) {
          ItemGlyph(item, 30.dp)
          Spacer(GlanceModifier.width(10.dp))
          Column(GlanceModifier.defaultWeight()) {
            T(item.ob.title, 13.sp, P.ink, FontWeight.Medium)
            T(meta(item, m.today, withRoute = false).first.removeSuffix(" · AutoPay"), 11.sp, P.ink3)
          }
          T(amountText(item), 13.sp, P.ink2, FontWeight.Medium)
        }
      }
      }
    }
  }
}

/** The people you pay by UPI, one tap from the home screen. */
class PeopleWidget : DuelineWidget() {
  @Composable
  override fun Body(m: Model) {
    val context = LocalContext.current
    val size = LocalSize.current
    val showHead = size.height >= 120.dp
    val fit = ((size.width.value - 28) / 64).toInt().coerceIn(1, 6)
    Frame(pad = 14.dp) {
      if (showHead) {
        Row(GlanceModifier.fillMaxWidth().padding(start = 2.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
          T("Pay someone", 14.sp, P.ink, FontWeight.Medium, GlanceModifier.defaultWeight().clickable(openApp(context, op = "payees")))
          RoundButton(R.drawable.lu_user_plus, "Add someone", openApp(context, op = "payee-new"), size = 28.dp)
        }
      }
      if (m.payees.isEmpty()) {
        Box(GlanceModifier.fillMaxSize().clickable(openApp(context, op = "payee-new")), contentAlignment = Alignment.Center) {
          T("Add the people you pay by UPI", 12.sp, P.ink3, maxLines = 2)
        }
        return@Frame
      }
      val lines = if (size.height >= 210.dp) 2 else 1
      Column(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
      m.payees.take(fit * lines).chunked(fit).forEachIndexed { li, chunk ->
      if (li > 0) Spacer(GlanceModifier.height(14.dp))
      Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        chunk.forEach { p ->
          Column(
              GlanceModifier.defaultWeight().padding(horizontal = 2.dp).clickable(openApp(context, op = "pay-payee", payee = p.id)),
              horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            val mark = Marks.payee(p, m.book.obligations)
            Box(GlanceModifier.size(44.dp).cornerRadius(22.dp).background(cp(P.soft(P.accent))), contentAlignment = Alignment.Center) {
              val res = mark?.let { Glyphs.of(it, com.thealgothrim.dueline.core.Category.PERSON) }
              if (mark != null && res != null) {
                androidx.glance.Image(androidx.glance.ImageProvider(res), null, GlanceModifier.size(20.dp), colorFilter = androidx.glance.ColorFilter.tint(cp(P.accent)))
              } else {
                T(p.name.trim().take(1).uppercase(), 17.sp, P.accent, FontWeight.Bold)
              }
            }
            Spacer(GlanceModifier.height(5.dp))
            T(p.name.trim().substringBefore(' '), 11.sp, P.ink2)
          }
        }
        // Keeps a short last row aligned to the columns above it.
        repeat(fit - chunk.size) { Box(GlanceModifier.defaultWeight()) {} }
      }
      }
      }
    }
  }
}

class NeedsReceiver : GlanceAppWidgetReceiver() {
  override val glanceAppWidget: GlanceAppWidget = NeedsWidget()
}

class NextReceiver : GlanceAppWidgetReceiver() {
  override val glanceAppWidget: GlanceAppWidget = NextWidget()
}

class ListReceiver : GlanceAppWidgetReceiver() {
  override val glanceAppWidget: GlanceAppWidget = ListWidget()
}

class WeekReceiver : GlanceAppWidgetReceiver() {
  override val glanceAppWidget: GlanceAppWidget = WeekWidget()
}

class AutoReceiver : GlanceAppWidgetReceiver() {
  override val glanceAppWidget: GlanceAppWidget = AutoWidget()
}

class PeopleReceiver : GlanceAppWidgetReceiver() {
  override val glanceAppWidget: GlanceAppWidget = PeopleWidget()
}
