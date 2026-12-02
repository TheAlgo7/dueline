package com.thealgothrim.dueline.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thealgothrim.dueline.R
import com.thealgothrim.dueline.core.Dates
import com.thealgothrim.dueline.core.IsoDate
import com.thealgothrim.dueline.core.Item
import com.thealgothrim.dueline.core.ItemState
import com.thealgothrim.dueline.core.Money
import com.thealgothrim.dueline.core.Timeline
import com.thealgothrim.dueline.data.AppState

private data class Ym(val y: Int, val m: Int) {
  fun shift(d: Int): Ym {
    val idx = y * 12 + (m - 1) + d
    return Ym(Math.floorDiv(idx, 12), Math.floorMod(idx, 12) + 1)
  }

  val first get() = Dates.ymd(y, m, 1)
  val last get() = Dates.ymd(y, m, Dates.daysInMonth(y, m))
  /** Monday-first, six weeks, so the layout never jumps between months. */
  val start get() = Dates.addDays(first, -((Dates.weekday(first) + 6) % 7))
  val end get() = Dates.addDays(start, 41)
}

@Composable
fun CalendarScreen(s: AppState) {
  val book = s.book
  val today = rememberToday(book.tz)
  var cursor by remember { mutableStateOf(Ym(Dates.y(today), Dates.m(today))) }
  var selected by remember { mutableStateOf(today) }
  var dir by remember { mutableStateOf(1) }
  val view = LocalView.current

  // A widget or link asked for a particular day.
  LaunchedEffect(Nav.calendarDate) {
    val d = Nav.calendarDate ?: return@LaunchedEffect
    cursor = Ym(Dates.y(d), Dates.m(d))
    selected = d
    Nav.calendarDate = null
  }

  fun shift(d: Int) {
    dir = d
    val next = cursor.shift(d)
    cursor = next
    selected = if (Dates.y(today) == next.y && Dates.m(today) == next.m) today else next.first
    Haptic.tick(view)
  }

  val items = rememberItems(book, today, cursor.start, cursor.end, orphans = true)
  val byDay = remember(items) { items.groupBy { it.due } }
  val month =
      remember(items, cursor) {
        val inMonth = items.filter { it.due >= cursor.first && it.due <= cursor.last }
        Triple(
            inMonth.sumOf { if (it.state == ItemState.SKIPPED) 0L else it.amount ?: 0L },
            inMonth.filter { Timeline.confirmedPaid(it) }.sumOf { it.amount ?: 0L },
            inMonth.filter { Timeline.needsYou(it.state) }.sumOf { it.amount ?: 0L },
        )
      }
  val dayItems = byDay[selected].orEmpty()

  LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 128.dp)) {
    item("top") { TopBar(title = "Calendar") }
    item("head") {
      Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(cursor, transitionSpec = { (slideInHorizontally { it * dir / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it * dir / 3 } + fadeOut()) }, label = "month", modifier = Modifier.weight(1f)) { c ->
          Text(Dates.monthName(c.m, long = true) + if (c.y != Dates.y(today)) " ${c.y}" else "", style = ts(22.sp, 640, tracking = (-0.02).sp))
        }
        IconBtn(R.drawable.lu_chevron_left, "Previous month", { shift(-1) })
        IconBtn(R.drawable.lu_chevron_right, "Next month", { shift(1) })
      }
    }
    item("grid") {
      AnimatedContent(
          cursor,
          transitionSpec = { (slideInHorizontally(spring(0.9f, 420f)) { it * dir / 4 } + fadeIn(tween(220))) togetherWith (slideOutHorizontally(tween(180)) { -it * dir / 4 } + fadeOut(tween(140))) },
          label = "grid",
      ) { c ->
        Column(
            Modifier.fillMaxWidth().pointerInput(Unit) {
              var total = 0f
              detectHorizontalDragGestures(onDragStart = { total = 0f }, onDragEnd = { if (total < -80) shift(1) else if (total > 80) shift(-1) }) { _, d -> total += d }
            }
        ) {
          Row(Modifier.fillMaxWidth()) {
            listOf(1, 2, 3, 4, 5, 6, 0).forEach { wd ->
              Text(Dates.dayName(wd).take(2), style = ts(12.sp, 560, P.ink4), modifier = Modifier.weight(1f).padding(vertical = 6.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
          }
          for (week in 0 until 6) {
            Row(Modifier.fillMaxWidth()) {
              for (dw in 0 until 7) {
                val d = Dates.addDays(c.start, week * 7 + dw)
                DayCell(d, byDay[d].orEmpty(), out = d < c.first || d > c.last, today = today, selected = d == selected, modifier = Modifier.weight(1f)) {
                  selected = d
                  Haptic.tick(view)
                }
              }
            }
          }
        }
      }
    }
    item("legend") {
      Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        listOf(P.accent to "Needs you", P.auto to "AutoPay", P.late to "Overdue", P.paid to "Paid").forEach { (c, l) ->
          Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(c, 7.dp)
            Spacer(Modifier.width(6.dp))
            Text(l, style = ts(12.5.sp, 500, P.ink3))
          }
        }
      }
    }
    item("summary") {
      Row(Modifier.fillMaxWidth().padding(top = 18.dp).clip(RoundedCornerShape(20.dp)).background(P.bg1).border(1.dp, P.line, RoundedCornerShape(20.dp)).padding(vertical = 14.dp)) {
        SumCell(Money.inr(month.first), "Due in ${Dates.monthName(cursor.m)}", P.ink, Modifier.weight(1f))
        SumCell(Money.inr(month.second), "Paid", P.paid, Modifier.weight(1f))
        SumCell(Money.inr(month.third), "Needs you", P.accent, Modifier.weight(1f))
      }
    }
    item("day-head") {
      SectionHead(if (selected == today) "Today" else Dates.mediumDate(selected, today)) {
        Row(Modifier.clip(RoundedCornerShape(10.dp)).press { Nav.open(Sheet.Add(due = if (selected < today) today else selected)) }.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
          Icon(painterResource(R.drawable.lu_plus), null, Modifier.size(15.dp), tint = P.accent)
          Spacer(Modifier.width(4.dp))
          Text("Add", style = ts(14.5.sp, 620, P.accent))
        }
      }
    }
    if (dayItems.isEmpty()) {
      item("day-empty") { Text("Nothing due ${if (selected == today) "today" else "this day"}.", style = Type.body.copy(color = P.ink3), modifier = Modifier.padding(vertical = 10.dp)) }
    } else {
      items(dayItems.size, key = { "d-$selected-${dayItems[it].key}" }) { i -> ItemRow(dayItems[i], today, Modifier.animateItem(), index = i) }
    }
  }
}

@Composable
private fun DayCell(d: IsoDate, list: List<Item>, out: Boolean, today: IsoDate, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
  val bg by animateColorAsState(if (selected) P.soft(P.accent) else androidx.compose.ui.graphics.Color.Transparent, tween(180), label = "day")
  Column(modifier.aspectRatio(0.92f).padding(2.dp).clip(RoundedCornerShape(14.dp)).background(bg).press(scaleTo = 0.9f, haptic = false, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
    val isToday = d == today
    Box(Modifier.size(30.dp).then(if (isToday) Modifier.border(1.5.dp, P.accent, CircleShape) else Modifier), contentAlignment = Alignment.Center) {
      Text(
          Dates.d(d).toString(),
          style = ts(15.sp, if (isToday || selected) 660 else 520, when {
            selected -> P.accent
            out -> P.ink4.copy(alpha = 0.6f)
            d < today -> P.ink3
            else -> P.ink
          }, num = true),
      )
    }
    Row(Modifier.height(8.dp).padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
      list.take(3).forEach { i ->
        val t = toneFor(i)
        Dot(if (i.state == ItemState.UPCOMING) P.accent else if (t == Tone.NEUTRAL) P.ink3 else t.color, 5.dp)
      }
    }
  }
}

@Composable
private fun SumCell(value: String, label: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
  Column(modifier.padding(horizontal = 14.dp)) {
    Text(value, style = ts(16.5.sp, 640, color, tracking = (-0.02).sp, num = true), maxLines = 1)
    Text(label, style = Type.small, modifier = Modifier.padding(top = 2.dp), maxLines = 1)
  }
}

