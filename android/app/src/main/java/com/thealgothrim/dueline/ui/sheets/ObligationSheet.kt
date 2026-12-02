package com.thealgothrim.dueline.ui.sheets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thealgothrim.dueline.R
import com.thealgothrim.dueline.core.AmountType
import com.thealgothrim.dueline.core.AutoVia
import com.thealgothrim.dueline.core.Category
import com.thealgothrim.dueline.core.Dates
import com.thealgothrim.dueline.core.Freq
import com.thealgothrim.dueline.core.Handling
import com.thealgothrim.dueline.core.Method
import com.thealgothrim.dueline.core.Money
import com.thealgothrim.dueline.core.Obligation
import com.thealgothrim.dueline.core.Payee
import com.thealgothrim.dueline.core.Presets
import com.thealgothrim.dueline.core.Recurrence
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
import com.thealgothrim.dueline.ui.ChipScroller
import com.thealgothrim.dueline.ui.Chips
import com.thealgothrim.dueline.ui.DateInput
import com.thealgothrim.dueline.ui.Field
import com.thealgothrim.dueline.ui.Glyphs
import com.thealgothrim.dueline.ui.Hairline
import com.thealgothrim.dueline.ui.Haptic
import com.thealgothrim.dueline.ui.Input
import com.thealgothrim.dueline.ui.LocalSheet
import com.thealgothrim.dueline.ui.MoneyInput
import com.thealgothrim.dueline.ui.Nav
import com.thealgothrim.dueline.ui.NavRow
import com.thealgothrim.dueline.ui.P
import com.thealgothrim.dueline.ui.Seg
import com.thealgothrim.dueline.ui.Sheet
import com.thealgothrim.dueline.ui.SheetBody
import com.thealgothrim.dueline.ui.ToggleRow
import com.thealgothrim.dueline.ui.Type
import com.thealgothrim.dueline.ui.closeThis
import com.thealgothrim.dueline.ui.moneyText
import com.thealgothrim.dueline.ui.rememberToday
import com.thealgothrim.dueline.ui.ts
import com.thealgothrim.dueline.data.Tone as ToastTone

private enum class Repeat(val label: String) { ONCE("Just once"), MONTHLY("Monthly"), WEEKLY("Weekly"), QUARTERLY("Quarterly"), YEARLY("Yearly"), CUSTOM("Custom") }

private enum class Ends { NEVER, COUNT, UNTIL }

private data class Rep(val choice: Repeat, val n: Int, val unit: Freq)

private fun repeatOf(freq: Freq, interval: Int): Rep =
    when {
      freq == Freq.ONCE -> Rep(Repeat.ONCE, 1, Freq.MONTHS)
      freq == Freq.WEEKS && interval == 1 -> Rep(Repeat.WEEKLY, 1, Freq.WEEKS)
      freq == Freq.MONTHS && interval == 1 -> Rep(Repeat.MONTHLY, 1, Freq.MONTHS)
      freq == Freq.MONTHS && interval == 3 -> Rep(Repeat.QUARTERLY, 3, Freq.MONTHS)
      freq == Freq.YEARS && interval == 1 -> Rep(Repeat.YEARLY, 1, Freq.YEARS)
      else -> Rep(Repeat.CUSTOM, interval, freq)
    }

private val REMIND = listOf(7, 3, 2, 1, 0)

private fun remindLabel(d: Int) = if (d == 0) "On the day" else if (d == 1) "1 day before" else "$d days before"

private val UNITS = listOf(Freq.DAYS to "days", Freq.WEEKS to "weeks", Freq.MONTHS to "months", Freq.YEARS to "years")

/** New payment or edit. Editing keeps the schedule's original anchor unless the date or rule changed. */
@Composable
fun ObligationSheet(s: AppState, add: Sheet.Add?, edit: Sheet.Edit?) {
  val view = LocalView.current
  val entry = LocalSheet.current
  val today = rememberToday(s.book.tz)
  val payees = s.book.payees
  val editing: Obligation? = edit?.let { e -> s.book.obligations.firstOrNull { it.id == e.obligationId } }
  val addPayee: Payee? = add?.payeeId?.let { id -> payees.firstOrNull { it.id == id } }

  // Shown as "Next due": the next unpaid cycle, not the schedule's first date.
  val anchor = remember {
    editing?.let { ob ->
      val next = Timeline.nextItem(ob, s.book.occs, today, s.book.check)
      (next?.originalDue ?: ob.recurrence.start) to (if (next != null) next.cycle - 1 else 0)
    }
  }
  val startKind = editing?.let { Presets.kindFor(it.category) } ?: add?.category?.let { Presets.kindFor(it) } ?: addPayee?.let { Presets.kindFor(Category.PERSON) }
  val base = startKind ?: Presets.kindFor(Category.PERSON).copy(category = Category.OTHER)
  val rep0 = editing?.let { repeatOf(it.recurrence.freq, it.recurrence.interval) } ?: repeatOf(base.freq, base.interval)

  val touched = remember { mutableStateListOf<String>() }
  var kind by remember { mutableStateOf(startKind?.category) }
  var title by remember { mutableStateOf(editing?.title ?: addPayee?.name ?: "") }
  var amountType by remember { mutableStateOf(editing?.amountType ?: base.amountType) }
  var amountText by remember { mutableStateOf(moneyText(editing?.amount)) }
  var handling by remember { mutableStateOf(editing?.handling ?: base.handling) }
  var method by remember { mutableStateOf(editing?.method ?: base.method) }
  var autoVia by remember { mutableStateOf(editing?.autoVia ?: base.autoVia ?: AutoVia.CARD) }
  var account by remember { mutableStateOf(editing?.account ?: "") }
  var payeeId by remember { mutableStateOf(editing?.payeeId ?: addPayee?.id) }
  var upi by remember { mutableStateOf(editing?.upi ?: addPayee?.upi ?: "") }
  var payTo by remember { mutableStateOf(editing?.payTo ?: addPayee?.name ?: "") }
  var savePayeeToo by remember { mutableStateOf(true) }
  var url by remember { mutableStateOf(editing?.url ?: "") }
  var start by remember { mutableStateOf(anchor?.first ?: add?.due ?: today) }
  var repeat by remember { mutableStateOf(rep0.choice) }
  var customN by remember { mutableStateOf(rep0.n.toString()) }
  var customUnit by remember { mutableStateOf(rep0.unit) }
  var eom by remember { mutableStateOf(editing?.recurrence?.eom == true) }
  var ends by remember { mutableStateOf(if (editing?.recurrence?.count != null) Ends.COUNT else if (editing?.recurrence?.until != null) Ends.UNTIL else Ends.NEVER) }
  var count by remember { mutableStateOf(editing?.recurrence?.count?.let { maxOf(1, it - (anchor?.second ?: 0)).toString() } ?: "12") }
  var until by remember { mutableStateOf(editing?.recurrence?.until ?: "") }
  var remind by remember { mutableStateOf(editing?.remind ?: base.remind) }
  var note by remember { mutableStateOf(editing?.note ?: "") }
  var errors by remember { mutableStateOf(mapOf<String, String>()) }
  var confirmDelete by remember { mutableStateOf(false) }
  var pickStart by remember { mutableStateOf(false) }
  var pickUntil by remember { mutableStateOf(false) }

  if (pickStart) DatePick(start, onDismiss = { pickStart = false }) {
    start = it
    pickStart = false
  }
  if (pickUntil) DatePick(until.ifEmpty { Dates.addDays(start, 365) }, onDismiss = { pickUntil = false }) {
    until = it
    pickUntil = false
  }

  val service = if (editing == null) Presets.matchService(title) else null
  val serviceApplied = service != null && url == service.url

  fun applyKind(k: Presets.Kind) {
    kind = k.category
    if ("amountType" !in touched) amountType = k.amountType
    if ("handling" !in touched) handling = k.handling
    if ("method" !in touched) method = k.method
    if (k.autoVia != null && "autoVia" !in touched) autoVia = k.autoVia
    if ("repeat" !in touched) {
      val r = repeatOf(k.freq, k.interval)
      repeat = r.choice
      customN = r.n.toString()
      customUnit = r.unit
    }
    if ("remind" !in touched) remind = k.remind
  }

  fun applyService() {
    val sv = service ?: return
    title = sv.name
    kind = sv.category
    handling = sv.handling
    method = sv.method
    sv.autoVia?.let { autoVia = it }
    url = sv.url
    if (sv.freq == Freq.YEARS) repeat = Repeat.YEARLY
    if (sv.handling == Handling.AUTO && "remind" !in touched) remind = listOf(1)
  }

  fun recurrence(): Recurrence {
    var freq = Freq.MONTHS
    var interval = 1
    when (repeat) {
      Repeat.ONCE -> freq = Freq.ONCE
      Repeat.WEEKLY -> freq = Freq.WEEKS
      Repeat.MONTHLY -> freq = Freq.MONTHS
      Repeat.QUARTERLY -> interval = 3
      Repeat.YEARLY -> freq = Freq.YEARS
      Repeat.CUSTOM -> {
        freq = customUnit
        interval = (customN.toIntOrNull() ?: 1).coerceIn(1, 400)
      }
    }
    var r =
        Recurrence(
            freq, interval, start,
            eom = freq == Freq.MONTHS && eom,
            count = if (freq != Freq.ONCE && ends == Ends.COUNT) maxOf(1, count.toIntOrNull() ?: 1) else null,
            until = if (freq != Freq.ONCE && ends == Ends.UNTIL && until.isNotEmpty()) until else null,
        )
    val was = editing?.recurrence
    if (was != null && anchor != null && freq != Freq.ONCE && was.freq == freq && was.interval == interval && was.eom == r.eom && start == anchor.first) {
      r = r.copy(start = was.start, count = r.count?.plus(anchor.second))
    }
    return r
  }

  val isLastDay = Dates.isValid(start) && Dates.d(start) == Dates.daysInMonth(Dates.y(start), Dates.m(start))
  val monthlyish = repeat == Repeat.MONTHLY || repeat == Repeat.QUARTERLY || (repeat == Repeat.CUSTOM && customUnit == Freq.MONTHS)
  val upiPayees = payees.filter { it.upi.isNotBlank() }

  fun submit() {
    val e = HashMap<String, String>()
    val amount = Money.parse(amountText)
    if (title.isBlank()) e["title"] = "Give it a name."
    if (amountType == AmountType.FIXED && amount == null) e["amount"] = "Enter the amount."
    if (amountText.isNotBlank() && amount == null) e["amount"] = "That amount doesn't look right."
    if (!Dates.isValid(start)) e["start"] = "Pick a date."
    if (handling == Handling.MANUAL && method == Method.UPI && upi.isNotBlank() && !Upi.isVpa(upi)) e["upi"] = "A UPI ID looks like name@bank."
    if (url.isNotBlank() && Upi.safeUrl(url) == null) e["url"] = "That link doesn't look right."
    if (repeat != Repeat.ONCE && ends == Ends.UNTIL && (!Dates.isValid(until) || until < start)) e["until"] = "Pick an end date after the first one."
    if (repeat == Repeat.CUSTOM && (customN.toIntOrNull() ?: 0) < 1) e["custom"] = "How often?"
    errors = e
    if (e.isNotEmpty()) {
      Haptic.reject(view)
      return
    }
    var linked = payeeId
    val vpa = if (upi.isNotBlank()) Upi.normalize(upi) else ""
    if (handling == Handling.MANUAL && method == Method.UPI && vpa.isNotEmpty() && linked == null && savePayeeToo) {
      linked = payees.firstOrNull { it.upi.isNotBlank() && Upi.normalize(it.upi) == vpa }?.id ?: Actions.savePayee(Payee("", payTo.trim().ifEmpty { title.trim() }, upi = vpa), null)
    }
    Actions.saveObligation(
        Obligation(
            id = editing?.id ?: "",
            title = title.trim(),
            category = kind ?: Category.OTHER,
            amountType = amountType,
            amount = amount,
            handling = handling,
            method = method,
            autoVia = if (handling == Handling.AUTO) autoVia else null,
            account = account.trim(),
            payeeId = if (handling == Handling.MANUAL && method == Method.UPI) linked else null,
            upi = vpa,
            payTo = payTo.trim(),
            url = if (url.isNotBlank()) Upi.safeUrl(url) ?: "" else "",
            recurrence = recurrence(),
            remind = remind.distinct().sortedDescending(),
            note = note.trim(),
            active = editing?.active ?: true,
        ),
        editing,
    )
    closeThis(entry)
    Toasts.show(if (editing != null) "Saved" else "Added ${title.trim()}", ToastTone.PAID)
  }

  SheetBody(if (editing != null) "Edit payment" else "New payment", footer = { Btn(if (editing != null) "Save changes" else "Add payment", { submit() }, Modifier.fillMaxWidth()) }) {
    if (editing == null) {
      ChipScroller(Modifier.padding(top = 6.dp)) {
        Presets.KINDS.forEach { k -> Chip(k.label, kind == k.category, { applyKind(k) }, icon = Glyphs.category(k.category)) }
      }
    }

    Field("Name", error = errors["title"]) {
      Input(title, { title = it.take(80) }, placeholder = kind?.let { Presets.kindFor(it).hint } ?: "What is it?", invalid = "title" in errors, ime = androidx.compose.ui.text.input.ImeAction.Next)
      AnimatedVisibility(service != null && !serviceApplied) {
        val sv = service
        if (sv != null) {
          Row(Modifier.padding(top = 10.dp)) {
            Chip("Use ${sv.name}: ${if (sv.handling == Handling.AUTO) "AutoPay" else Presets.METHOD_LABEL[sv.method]}, ${Upi.hostOf(sv.url)}", true, { applyService() }, accent = true)
          }
        }
      }
    }

    Field("Amount", help = if (amountType == AmountType.VARIABLE) "Optional. Used as an estimate until you enter each bill." else null, error = errors["amount"]) {
      Seg(amountType, listOf(AmountType.FIXED to "Same every time", AmountType.VARIABLE to "Changes"), {
        touched += "amountType"
        amountType = it
      })
      Spacer(Modifier.height(10.dp))
      MoneyInput(amountText, { amountText = it }, placeholder = if (amountType == AmountType.VARIABLE) "Usual amount" else "0")
    }

    Field("How does it get paid?") {
      Seg(handling, listOf(Handling.MANUAL to "I pay it", Handling.AUTO to "AutoPay"), {
        touched += "handling"
        handling = it
        if ("remind" !in touched) remind = if (it == Handling.AUTO) listOf(1) else kind?.let { k -> Presets.kindFor(k).remind } ?: listOf(1, 0)
      })
    }

    if (handling == Handling.MANUAL) {
      Chips(Modifier.padding(top = 12.dp)) {
        listOf(Method.UPI, Method.WEB, Method.CARD, Method.BANK, Method.CASH).forEach { m ->
          Chip(Presets.METHOD_LABEL.getValue(m), method == m, {
            touched += "method"
            method = m
          })
        }
      }
      if (method == Method.UPI) {
        if (upiPayees.isNotEmpty()) {
          Field("Pay to") {
            Chips {
              upiPayees.forEach { p ->
                Chip(p.name, payeeId == p.id, {
                  if (payeeId == p.id) payeeId = null
                  else {
                    payeeId = p.id
                    upi = p.upi
                    payTo = p.name
                  }
                })
              }
            }
          }
        }
        Field("UPI ID", help = "Their UPI ID, like rahul@okaxis. Pay opens your UPI app with it filled in.", error = errors["upi"]) {
          Input(upi, {
            upi = it
            if (payeeId != null) payeeId = null
          }, placeholder = "name@bank", keyboard = KeyboardType.Email, caps = KeyboardCapitalization.None, invalid = "upi" in errors)
        }
        Field("Their name") { Input(payTo, { payTo = it.take(80) }, placeholder = "Rahul", caps = KeyboardCapitalization.Words) }
        if (payeeId == null && upi.isNotBlank()) ToggleRow("Save to Payees", "Reuse them for anything else you pay them.", savePayeeToo) { savePayeeToo = it }
      }
      if (method == Method.CARD || method == Method.BANK || kind == Category.CARD) {
        val card = method == Method.CARD || kind == Category.CARD
        Field(if (card) "Which card" else "Which account", help = "A nickname and the last 4 digits is plenty. Never the full number.") {
          Input(account, { account = it.take(80) }, placeholder = if (card) "HDFC Regalia ••4821" else "Landlord, SBI ••0931", caps = KeyboardCapitalization.Words)
        }
      }
      if (method != Method.CASH && method != Method.UPI) {
        Field("Payment link", help = "Where you pay it. Pay opens this.", error = errors["url"]) {
          Input(url, { url = it }, placeholder = "jio.com", keyboard = KeyboardType.Uri, caps = KeyboardCapitalization.None, invalid = "url" in errors)
        }
      }
    } else {
      Chips(Modifier.padding(top = 12.dp)) {
        listOf(AutoVia.CARD, AutoVia.UPI, AutoVia.BANK, AutoVia.WALLET, AutoVia.OTHER).forEach { v ->
          Chip(Presets.AUTO_LABEL.getValue(v), autoVia == v, {
            touched += "autoVia"
            autoVia = v
          })
        }
      }
      Field("Charged to", help = "Nickname and last 4 digits only.") { Input(account, { account = it.take(80) }, placeholder = "HDFC ••4821", caps = KeyboardCapitalization.Words) }
      Field("Manage link", error = errors["url"]) {
        Input(url, { url = it }, placeholder = "netflix.com/account", keyboard = KeyboardType.Uri, caps = KeyboardCapitalization.None, invalid = "url" in errors)
      }
    }

    Field(if (repeat == Repeat.ONCE) "Due on" else "Next due", help = if (repeat == Repeat.ONCE) null else "The next one you haven't paid yet.", error = errors["start"]) {
      DateInput(start, { pickStart = true }, invalid = "start" in errors, today = today)
    }

    Field("Repeats", error = errors["custom"]) {
      Chips {
        Repeat.entries.forEach { r ->
          Chip(r.label, repeat == r, {
            touched += "repeat"
            repeat = r
          })
        }
      }
      if (repeat == Repeat.CUSTOM) {
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
          Text("Every", style = Type.body)
          Spacer(Modifier.width(10.dp))
          Input(customN, { customN = it.filter(Char::isDigit).take(3) }, Modifier.width(84.dp), keyboard = KeyboardType.Number)
          Spacer(Modifier.width(10.dp))
          Chips { UNITS.forEach { (u, l) -> Chip(l, customUnit == u, { customUnit = u }) } }
        }
      }
      if (repeat != Repeat.ONCE && Dates.isValid(start)) Text(Schedule.describe(recurrence().copy(count = null)) + ".", style = Type.small, modifier = Modifier.padding(top = 8.dp))
    }

    if (monthlyish && isLastDay) ToggleRow("Always the last day of the month", checked = eom, onChange = { eom = it })

    if (repeat != Repeat.ONCE) {
      Field("Ends", error = errors["until"]) {
        Seg(ends, listOf(Ends.NEVER to "Never", Ends.COUNT to "After", Ends.UNTIL to "On a date"), { ends = it })
        when (ends) {
          Ends.COUNT -> Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Input(count, { count = it.filter(Char::isDigit).take(3) }, Modifier.width(96.dp), keyboard = KeyboardType.Number)
            Spacer(Modifier.width(10.dp))
            Text("payments, including the next one", style = Type.body.copy(color = P.ink3))
          }
          Ends.UNTIL -> Column(Modifier.padding(top = 10.dp)) { DateInput(until, { pickUntil = true }, invalid = "until" in errors, today = today) }
          Ends.NEVER -> {}
        }
      }
    }

    Field("Remind me") {
      if (handling == Handling.AUTO) {
        ToggleRow("Heads-up the day before", "A quiet note that it will charge. Nothing to do.", remind.isNotEmpty()) { v ->
          touched += "remind"
          remind = if (v) listOf(1) else emptyList()
        }
      } else {
        Chips {
          REMIND.forEach { d ->
            Chip(remindLabel(d), d in remind, {
              touched += "remind"
              remind = if (d in remind) remind - d else remind + d
            })
          }
        }
      }
    }

    Field("Note") { Input(note, { note = it.take(600) }, placeholder = "Anything worth remembering", single = false, minLines = 3) }

    if (editing != null) {
      Column(Modifier.padding(top = 26.dp)) {
        Hairline()
        NavRow(if (editing.active) "Stop tracking" else "Start tracking again", value = if (editing.active) "Keeps history" else null, chevron = false) {
          Actions.setActive(editing, !editing.active)
          Nav.closeAll()
          Toasts.show(if (editing.active) "Stopped tracking ${editing.title}. History is kept." else "Tracking ${editing.title} again")
        }
        Hairline()
        if (confirmDelete) {
          Column(Modifier.padding(vertical = 14.dp)) {
            Text("Delete ${editing.title} and every record of paying it? This can't be undone.", style = Type.body)
            Spacer(Modifier.height(12.dp))
            BtnRow {
              Btn("Keep it", { confirmDelete = false }, Modifier.weight(1f), BtnKind.SECONDARY)
              Btn("Delete", {
                Actions.deleteObligation(editing)
                Nav.closeAll()
                Toasts.show("Deleted ${editing.title}")
              }, Modifier.weight(1f), BtnKind.DANGER)
            }
          }
        } else NavRow("Delete", R.drawable.lu_trash_2, chevron = false, danger = true) { confirmDelete = true }
      }
    }
    Spacer(Modifier.height(12.dp))
  }
}

