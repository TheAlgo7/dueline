package com.thealgothrim.dueline.ui.sheets

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thealgothrim.dueline.R
import com.thealgothrim.dueline.core.Dates
import com.thealgothrim.dueline.core.Freq
import com.thealgothrim.dueline.core.Handling
import com.thealgothrim.dueline.core.Item
import com.thealgothrim.dueline.core.ItemState
import com.thealgothrim.dueline.core.AmountType
import com.thealgothrim.dueline.core.Method
import com.thealgothrim.dueline.core.Money
import com.thealgothrim.dueline.core.OccStatus
import com.thealgothrim.dueline.core.Presets
import com.thealgothrim.dueline.core.Schedule
import com.thealgothrim.dueline.core.Timeline
import com.thealgothrim.dueline.core.Upi
import com.thealgothrim.dueline.data.Actions
import com.thealgothrim.dueline.data.AppState
import com.thealgothrim.dueline.data.Toasts
import com.thealgothrim.dueline.ui.Btn
import com.thealgothrim.dueline.ui.BtnKind
import com.thealgothrim.dueline.ui.BtnRow
import com.thealgothrim.dueline.ui.Chip
import com.thealgothrim.dueline.ui.Chips
import com.thealgothrim.dueline.ui.Hairline
import com.thealgothrim.dueline.ui.ItemGlyph
import com.thealgothrim.dueline.ui.MoneyInput
import com.thealgothrim.dueline.ui.Nav
import com.thealgothrim.dueline.ui.NavRow
import com.thealgothrim.dueline.ui.P
import com.thealgothrim.dueline.ui.RollingText
import com.thealgothrim.dueline.ui.Sheet
import com.thealgothrim.dueline.ui.SheetBody
import com.thealgothrim.dueline.ui.SheetGone
import com.thealgothrim.dueline.ui.Type
import com.thealgothrim.dueline.ui.moneyText
import com.thealgothrim.dueline.ui.rememberToday
import com.thealgothrim.dueline.ui.ts
import com.thealgothrim.dueline.data.Tone as ToastTone

fun itemNow(s: AppState, key: String, today: String): Item? = Timeline.itemFor(key, s.book.obligations, s.book.occs, today, s.book.check)

/** Runs a change to one cycle and offers Undo, which puts the cycle back exactly as it was. */
fun withUndo(item: Item, label: String, tone: ToastTone = ToastTone.DEFAULT, run: () -> Unit) {
  val prev = item.occ
  run()
  Toasts.show(label, tone) { Actions.restoreOcc(item, prev) }
}

private enum class Mode { NONE, AMOUNT, SNOOZE }

@Composable
fun ItemSheet(s: AppState, spec: Sheet.Item) {
  val today = rememberToday(s.book.tz)
  val item = itemNow(s, spec.key, today) ?: return SheetGone("Payment")
  val context = LocalContext.current
  val ob = item.ob
  var mode by remember { mutableStateOf(Mode.NONE) }
  var amountText by remember { mutableStateOf("") }
  var picking by remember { mutableStateOf(false) }
  val needs = ob.active && Timeline.needsYou(item.state)
  val link = Upi.safeUrl(ob.url)
  val end = Schedule.last(ob.recurrence)
  val history =
      remember(s.book.occs, item.key) {
        s.book.occs.values.filter { it.obligationId == ob.id && it.status != null && it.id != item.key }.sortedByDescending { it.due }.take(6)
      }

  if (picking) DatePick(item.due, onDismiss = { picking = false }) { d ->
    picking = false
    if (d != item.due) withUndo(item, "Moved to ${Dates.shortDate(d)}") { Actions.moveCycle(item, d) }
  }

  SheetBody(null) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
      ItemGlyph(item, 56.dp)
      Spacer(Modifier.width(14.dp))
      Column(Modifier.weight(1f)) {
        Text(ob.title, style = ts(22.sp, 660, tracking = (-0.02).sp, line = 27.sp), maxLines = 2)
        Text("${Presets.categoryLabel(ob.category)} · ${Schedule.describe(ob.recurrence)}", style = Type.small, modifier = Modifier.padding(top = 2.dp))
      }
    }

    Row(Modifier.padding(top = 22.dp), verticalAlignment = Alignment.Top) {
      if (item.amount == null) Text("Amount not in yet", style = ts(28.sp, 600, P.ink3, tracking = (-0.02).sp))
      else {
        Text("₹", style = ts(24.sp, 520, P.ink3), modifier = Modifier.padding(top = 6.dp, end = 3.dp))
        RollingText(Money.digits(item.amount!!), Type.hero.copy(fontSize = 46.sp, lineHeight = 48.sp))
      }
    }
    Text(status(item, today), style = ts(15.5.sp, 450, P.ink2, line = 22.sp), modifier = Modifier.padding(top = 8.dp))

    Spacer(Modifier.height(20.dp))
    when {
      !ob.active -> BtnRow { Btn("Start tracking again", { Actions.setActive(ob, true); Toasts.show("Tracking ${ob.title} again") }, Modifier.weight(1f), BtnKind.SECONDARY) }
      needs -> BtnRow {
        Btn("Pay" + (item.amount?.let { " ${Money.inr(it)}" } ?: ""), { Nav.open(Sheet.Pay(item.key)) }, Modifier.weight(1f))
        Btn("Mark paid", { Nav.open(Sheet.Paid(item.key)) }, Modifier.weight(1f), BtnKind.SECONDARY)
      }
      item.state == ItemState.CONFIRM || item.assumed -> BtnRow {
        Btn("It went through", { withUndo(item, "${ob.title} marked as paid", ToastTone.PAID) { Actions.confirmAutopay(item, true) } }, Modifier.weight(1f), BtnKind.PAID)
        Btn("It failed", { withUndo(item, "${ob.title} now needs you", ToastTone.LATE) { Actions.confirmAutopay(item, false) } }, Modifier.weight(1f), BtnKind.SECONDARY)
      }
      Timeline.isDone(item.state) -> BtnRow {
        Btn(if (item.state == ItemState.SKIPPED) "Unskip" else "Mark as not paid", { withUndo(item, "Back to unpaid") { Actions.unsettle(item) } }, Modifier.weight(1f), BtnKind.SECONDARY)
      }
      item.state == ItemState.AUTO && link != null -> BtnRow {
        Btn("Manage on ${Upi.hostOf(link)}", { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }, Modifier.weight(1f), BtnKind.SECONDARY, icon = R.drawable.lu_external_link)
      }
    }

    AnimatedContent(mode, transitionSpec = { (fadeIn() + expandVertically(spring(0.85f, 500f))) togetherWith (fadeOut() + shrinkVertically()) }, label = "mode") { m ->
      when (m) {
        Mode.AMOUNT -> Inline("This cycle's amount") {
          MoneyInput(amountText, { amountText = it }, autoFocus = true)
          Spacer(Modifier.height(12.dp))
          BtnRow {
            Btn("Cancel", { mode = Mode.NONE }, Modifier.weight(1f), BtnKind.SECONDARY)
            Btn("Save", {
              val p = Money.parse(amountText)
              if (p == null) Toasts.show("Enter an amount")
              else {
                Actions.setCycleAmount(item, p)
                mode = Mode.NONE
                Toasts.show("${ob.title}: ${Money.inr(p)} this time")
              }
            }, Modifier.weight(1f))
          }
        }
        Mode.SNOOZE -> Inline("No reminders until") {
          Chips {
            listOf(1, 2, 3, 7).forEach { n ->
              val d = Dates.addDays(today, n)
              Chip(if (n == 1) "Tomorrow" else "$n days", false, {
                withUndo(item, "Quiet until ${Dates.mediumDate(d, today)}") { Actions.snoozeCycle(item, d) }
                mode = Mode.NONE
              })
            }
          }
        }
        Mode.NONE -> Spacer(Modifier.height(0.dp))
      }
    }

    Facts(item, today, end)

    Column(Modifier.padding(top = 12.dp)) {
      if (needs && ob.amountType == AmountType.VARIABLE) {
        NavRow(if (item.occ?.amount != null) "Change this bill's amount" else "Enter this bill's amount", R.drawable.lu_receipt_indian_rupee) {
          amountText = moneyText(item.occ?.amount)
          mode = Mode.AMOUNT
        }
        Hairline()
      }
      if (needs || item.state == ItemState.AUTO) {
        NavRow("Move this one", R.drawable.lu_calendar_clock, sub = "Only this one moves. The schedule stays the same.") { picking = true }
        Hairline()
      }
      if (needs) {
        NavRow("Quiet the reminders", R.drawable.lu_bell_off) { mode = if (mode == Mode.SNOOZE) Mode.NONE else Mode.SNOOZE }
        Hairline()
      }
      if (item.state == ItemState.AUTO) {
        NavRow("It already went through", R.drawable.lu_circle_check, chevron = false) { withUndo(item, "${ob.title} marked as paid", ToastTone.PAID) { Actions.confirmAutopay(item, true) } }
        Hairline()
      }
      if (needs || item.state == ItemState.AUTO) {
        NavRow("Skip this one", R.drawable.lu_skip_forward, chevron = false) { withUndo(item, "Skipped ${ob.title} this time") { Actions.skipCycle(item) } }
        Hairline()
      }
      NavRow("Edit ${if (ob.recurrence.freq == Freq.ONCE) "payment" else "schedule and details"}", R.drawable.lu_pencil) { Nav.open(Sheet.Edit(ob.id)) }
    }

    if (history.isNotEmpty()) {
      Text("Earlier", style = ts(13.5.sp, 600, P.ink3), modifier = Modifier.padding(top = 24.dp, bottom = 6.dp))
      history.forEach { o ->
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
          Text(
              buildAnnotatedString {
                append(Dates.mediumDate(o.due, today))
                withStyle(SpanStyle(color = P.ink3)) {
                  append(" · " + when (o.status) {
                    OccStatus.PAID -> "Paid"
                    OccStatus.AUTOPAID -> "AutoPay"
                    OccStatus.FAILED -> "Failed"
                    else -> "Skipped"
                  })
                }
              },
              style = ts(14.5.sp, 500),
              modifier = Modifier.weight(1f),
          )
          if (o.status != OccStatus.SKIPPED) Text(Money.inr(o.paidAmount ?: o.amount ?: ob.amount), style = ts(14.5.sp, 560, P.ink2, num = true))
        }
        Hairline()
      }
    }
  }
}

private fun status(item: Item, today: String) = buildAnnotatedString {
  val whenText = Dates.mediumDate(item.due, today)
  fun c(col: androidx.compose.ui.graphics.Color, t: String) = withStyle(SpanStyle(color = col)) { append(t) }
  if (!item.ob.active) append("You stopped tracking this. History is kept. ")
  when (item.state) {
    ItemState.OVERDUE -> { c(P.late, Dates.relative(item.daysLeft)); append(". It was due $whenText.") }
    ItemState.TODAY -> c(P.accent, "Due today.")
    ItemState.SOON, ItemState.UPCOMING -> { append("Due $whenText, "); c(P.accent, Dates.relative(item.daysLeft).lowercase()); append(".") }
    ItemState.AUTO -> { c(P.auto, "AutoPay"); append(" expected ${if (item.daysLeft == 0) "today" else whenText}. Nothing to do.") }
    ItemState.CONFIRM -> { c(P.auto, "AutoPay"); append(" was due $whenText. Did it go through?") }
    ItemState.PAID -> { c(P.paid, "Paid"); append((item.occ?.paidOn?.let { " on ${Dates.mediumDate(it, today)}" } ?: "") + ".") }
    ItemState.AUTOPAID ->
        if (item.assumed) { c(P.auto, "AutoPay"); append(" was due $whenText. Assumed paid, but nobody confirmed it.") }
        else { c(P.paid, "AutoPay went through"); append(" on $whenText.") }
    ItemState.SKIPPED -> append("Skipped. It was due $whenText.")
  }
  if (item.estimate) append(" This is the usual amount; enter the real bill when it arrives.")
}

@Composable
private fun Facts(item: Item, today: String, end: String?) {
  val ob = item.ob
  val facts = ArrayList<Pair<String, String>>()
  facts += (if (item.state == ItemState.AUTO || item.state == ItemState.CONFIRM || item.state == ItemState.AUTOPAID) "Charges" else "Pay by") to Presets.routeText(ob)
  if (ob.method == Method.UPI && ob.upi.isNotBlank() && ob.handling == Handling.MANUAL) facts += "UPI ID" to ob.upi
  if (item.due != item.originalDue) facts += "Moved from" to Dates.mediumDate(item.originalDue, today)
  ob.recurrence.count?.let { facts += "Payment" to "${item.cycle} of $it" + (end?.let { e -> ", last on ${Dates.shortDate(e)}" } ?: "") }
  item.occ?.ref?.takeIf { it.isNotBlank() }?.let { facts += "Reference" to it }
  item.occ?.snoozeUntil?.takeIf { it > today }?.let { facts += "Reminders" to "Quiet until ${Dates.shortDate(it)}" }
  if (ob.note.isNotBlank()) facts += "Note" to ob.note
  Column(Modifier.fillMaxWidth().padding(top = 22.dp).clip(RoundedCornerShape(18.dp)).background(P.bg2.copy(alpha = 0.6f)).border(1.dp, P.line, RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 6.dp)) {
    facts.forEachIndexed { i, (k, v) ->
      if (i > 0) Hairline()
      Row(Modifier.fillMaxWidth().padding(vertical = 11.dp)) {
        Text(k, style = ts(14.sp, 500, P.ink3), modifier = Modifier.width(104.dp))
        Text(v, style = ts(14.5.sp, 560, line = 20.sp), modifier = Modifier.weight(1f))
      }
    }
  }
}

@Composable
fun Inline(title: String, content: @Composable () -> Unit) {
  Column(Modifier.fillMaxWidth().padding(top = 18.dp).clip(RoundedCornerShape(18.dp)).background(P.bg2.copy(alpha = 0.6f)).border(1.dp, P.line2, RoundedCornerShape(18.dp)).padding(16.dp)) {
    Text(title, style = ts(15.sp, 600), modifier = Modifier.padding(bottom = 12.dp))
    content()
  }
}
