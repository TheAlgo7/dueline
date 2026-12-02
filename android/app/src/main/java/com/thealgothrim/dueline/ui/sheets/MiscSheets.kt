package com.thealgothrim.dueline.ui.sheets

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thealgothrim.dueline.R
import com.thealgothrim.dueline.core.AmountType
import com.thealgothrim.dueline.core.Category
import com.thealgothrim.dueline.core.Dates
import com.thealgothrim.dueline.core.Handling
import com.thealgothrim.dueline.core.Marks
import com.thealgothrim.dueline.core.Money
import com.thealgothrim.dueline.core.Obligation
import com.thealgothrim.dueline.core.OccStatus
import com.thealgothrim.dueline.core.Payee
import com.thealgothrim.dueline.core.Presets
import com.thealgothrim.dueline.core.Schedule
import com.thealgothrim.dueline.core.Timeline
import com.thealgothrim.dueline.core.Upi
import com.thealgothrim.dueline.data.Actions
import com.thealgothrim.dueline.data.AppState
import com.thealgothrim.dueline.data.Auth
import com.thealgothrim.dueline.data.Toasts
import com.thealgothrim.dueline.ui.Btn
import com.thealgothrim.dueline.ui.BtnKind
import com.thealgothrim.dueline.ui.BtnRow
import com.thealgothrim.dueline.ui.Field
import com.thealgothrim.dueline.ui.GlyphBox
import com.thealgothrim.dueline.ui.GoogleButton
import com.thealgothrim.dueline.ui.GroupTitle
import com.thealgothrim.dueline.ui.Hairline
import com.thealgothrim.dueline.ui.Input
import com.thealgothrim.dueline.ui.ItemRow
import com.thealgothrim.dueline.ui.LinkText
import com.thealgothrim.dueline.ui.LocalSheet
import com.thealgothrim.dueline.ui.Nav
import com.thealgothrim.dueline.ui.NavRow
import com.thealgothrim.dueline.ui.P
import com.thealgothrim.dueline.ui.SectionHead
import com.thealgothrim.dueline.ui.Seg
import com.thealgothrim.dueline.ui.Sheet
import com.thealgothrim.dueline.ui.SheetBody
import com.thealgothrim.dueline.ui.Tone
import com.thealgothrim.dueline.ui.Type
import com.thealgothrim.dueline.ui.closeThis
import com.thealgothrim.dueline.ui.plural
import com.thealgothrim.dueline.ui.press
import com.thealgothrim.dueline.ui.rememberToday
import com.thealgothrim.dueline.ui.rise
import com.thealgothrim.dueline.ui.ts
import kotlinx.coroutines.launch
import com.thealgothrim.dueline.data.Tone as ToastTone

// Payee

@Composable
fun PayeeSheet(s: AppState, spec: Sheet.Payee) {
  val entry = LocalSheet.current
  val book = s.book
  val payee = book.payees.find { it.id == spec.id }
  val today = rememberToday(book.tz)
  var name by remember { mutableStateOf(payee?.name ?: "") }
  var upi by remember { mutableStateOf(payee?.upi ?: "") }
  var phone by remember { mutableStateOf(payee?.phone ?: "") }
  var url by remember { mutableStateOf(payee?.url ?: "") }
  var note by remember { mutableStateOf(payee?.note ?: "") }
  var errors by remember { mutableStateOf(mapOf<String, String>()) }
  var confirm by remember { mutableStateOf(false) }

  val linked = if (payee == null) emptyList() else book.obligations.filter { it.payeeId == payee.id && it.active }
  val upcoming = linked.mapNotNull { Timeline.nextItem(it, book.occs, today, book.check) }

  fun save() {
    val e = buildMap {
      if (name.isBlank()) put("name", "Give them a name.")
      if (upi.isNotBlank() && !Upi.isVpa(upi)) put("upi", "A UPI ID looks like name@bank.")
      if (url.isNotBlank() && Upi.safeUrl(url) == null) put("url", "That link doesn't look right.")
    }
    errors = e
    if (e.isNotEmpty()) return
    Actions.savePayee(
        Payee(
            id = payee?.id ?: "",
            name = name.trim(),
            upi = if (upi.isNotBlank()) Upi.normalize(upi) else "",
            phone = phone.replace(Regex("[^\\d+]"), "").take(20),
            url = if (url.isNotBlank()) Upi.safeUrl(url) ?: "" else "",
            note = note.trim(),
        ),
        payee,
    )
    closeThis(entry)
    Toasts.show(if (payee != null) "Saved" else "Added ${name.trim()}", ToastTone.PAID)
  }

  SheetBody(payee?.name ?: "New payee", footer = { Btn(if (payee != null) "Save" else "Add payee", ::save, Modifier.fillMaxWidth()) }) {
    if (payee != null && (payee.upi.isNotBlank() || payee.phone.isNotBlank())) {
      Spacer(Modifier.height(6.dp))
      BtnRow {
        Btn("Pay any amount", { Nav.open(Sheet.Pay(payeeId = payee.id)) }, Modifier.weight(1f), BtnKind.SECONDARY, icon = R.drawable.lu_wallet, height = 46.dp)
        Btn("Recurring", { Nav.open(Sheet.Add(category = Category.PERSON, payeeId = payee.id)) }, Modifier.weight(1f), BtnKind.SECONDARY, icon = R.drawable.lu_plus, height = 46.dp)
      }
    }
    Field("Name", error = errors["name"]) {
      Input(name, { name = it.take(80) }, placeholder = "Rahul, parking", invalid = errors["name"] != null, caps = KeyboardCapitalization.Words, autoFocus = payee == null, ime = ImeAction.Next)
    }
    Field("UPI ID", error = errors["upi"]) {
      Input(upi, { upi = it }, placeholder = "name@bank", keyboard = KeyboardType.Email, caps = KeyboardCapitalization.None, invalid = errors["upi"] != null, ime = ImeAction.Next)
    }
    Field("Phone", help = "Optional.") {
      Input(phone, { phone = it }, placeholder = "98xxxxxx12", keyboard = KeyboardType.Phone, ime = ImeAction.Next)
    }
    Field("Website or payment link", help = "For businesses: where you pay them.", error = errors["url"]) {
      Input(url, { url = it }, placeholder = "Optional", keyboard = KeyboardType.Uri, caps = KeyboardCapitalization.None, invalid = errors["url"] != null, ime = ImeAction.Next)
    }
    Field("Note") {
      Input(note, { note = it.take(600) }, placeholder = "Bank details, timings, anything", single = false, minLines = 2, ime = ImeAction.Default)
    }

    if (upcoming.isNotEmpty()) {
      GroupTitle("You pay them")
      upcoming.forEachIndexed { i, it -> ItemRow(it, today, index = i, showDate = true) }
    }

    if (payee != null) {
      Spacer(Modifier.height(20.dp))
      Hairline()
      if (confirm) {
        Column(Modifier.padding(vertical = 14.dp)) {
          Text("Remove ${payee.name}?" + if (linked.isNotEmpty()) " Their recurring payments stay, with the UPI ID kept on each." else "", style = Type.body)
          Spacer(Modifier.height(12.dp))
          BtnRow {
            Btn("Keep", { confirm = false }, Modifier.weight(1f), BtnKind.SECONDARY)
            Btn("Remove", {
              Actions.deletePayee(payee)
              closeThis(entry)
              Toasts.show("Removed ${payee.name}")
            }, Modifier.weight(1f), BtnKind.DANGER)
          }
        }
      } else NavRow("Remove payee", R.drawable.lu_trash_2, chevron = false, danger = true) { confirm = true }
    }
    Spacer(Modifier.height(8.dp))
  }
}

// Search

@Composable
fun SearchSheet(s: AppState) {
  val book = s.book
  val today = rememberToday(book.tz)
  var q by remember { mutableStateOf("") }
  val t = q.trim().lowercase()
  fun match(vararg f: String?) = t.isEmpty() || f.any { it?.lowercase()?.contains(t) == true }

  val obs =
      remember(t, book.obligations, book.occs, today) {
        book.obligations
            .filter { match(it.title, it.note, it.payTo, it.upi, it.account, it.url) }
            .map { it to Timeline.nextItem(it, book.occs, today, book.check) }
            .sortedWith(compareByDescending<Pair<Obligation, *>> { it.first.active }.thenBy { it.first.title.lowercase() })
      }
  val ps = remember(t, book.payees) { if (t.isEmpty()) emptyList() else book.payees.filter { match(it.name, it.upi, it.phone, it.note) } }

  SheetBody("Everything you track") {
    Spacer(Modifier.height(6.dp))
    Input(
        q,
        { q = it },
        placeholder = "Search payments and payees",
        autoFocus = true,
        caps = KeyboardCapitalization.None,
        ime = ImeAction.Search,
        leading = { Icon(painterResource(R.drawable.lu_search), null, Modifier.size(18.dp), tint = P.ink3) },
    )
    Spacer(Modifier.height(10.dp))
    obs.forEachIndexed { i, (ob, next) ->
      ResultRow(
          index = i,
          dim = !ob.active,
          glyph = { GlyphBox(ob, ob.category, if (!ob.active) Tone.NEUTRAL else if (ob.handling == Handling.AUTO) Tone.AUTO else Tone.ACCENT) },
          title = ob.title,
          meta = (if (!ob.active) "Stopped" else if (next != null) "Next ${Dates.mediumDate(next.due, today)}" else "Finished") + " · " + Presets.routeText(ob),
          side = if (ob.amount == null) "Varies" else Money.inr(ob.amount),
          sideMuted = ob.amount == null,
      ) { if (next != null) Nav.open(Sheet.Item(next.key)) else Nav.open(Sheet.Edit(ob.id)) }
    }
    ps.forEachIndexed { i, p ->
      ResultRow(
          index = obs.size + i,
          glyph = { GlyphBox(null, Category.PERSON, Tone.NEUTRAL, mark = Marks.payee(p, book.obligations)) },
          title = p.name,
          meta = "Payee" + if (p.upi.isNotBlank()) " · ${p.upi}" else "",
      ) { Nav.open(Sheet.Payee(p.id)) }
    }
    if (q.isNotEmpty() && obs.isEmpty() && ps.isEmpty()) Text("Nothing matches “$q”.", style = Type.body.copy(color = P.ink3), modifier = Modifier.padding(vertical = 16.dp))
    if (q.isEmpty() && obs.isEmpty()) Text("Nothing tracked yet.", style = Type.body.copy(color = P.ink3), modifier = Modifier.padding(vertical = 16.dp))
  }
}

@Composable
private fun ResultRow(index: Int, glyph: @Composable () -> Unit, title: String, meta: String, dim: Boolean = false, side: String? = null, sideMuted: Boolean = false, onClick: () -> Unit) {
  Row(
      Modifier.fillMaxWidth().rise(index).heightIn(min = 64.dp).press(scaleTo = 0.985f, haptic = false, onClick = onClick).padding(vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    glyph()
    Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f).graphicsLayer { alpha = if (dim) 0.6f else 1f }) {
      Text(title, style = Type.rowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(meta, style = Type.rowMeta, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
    }
    if (side != null) {
      Spacer(Modifier.width(10.dp))
      Text(side, style = Type.amount.copy(color = if (sideMuted || dim) P.ink3 else P.ink))
    }
  }
}

// History

private data class Settled(val id: String, val key: String, val title: String, val on: String, val amount: Long?, val auto: Boolean, val ref: String, val exists: Boolean)

/** What you settled, month by month. Only confirmed payments: assumed AutoPays aren't history. */
@Composable
fun HistorySheet(s: AppState) {
  val book = s.book
  val months =
      remember(book.occs, book.obligations) {
        val byId = book.obligations.associateBy { it.id }
        book.occs.values
            .filter { it.status == OccStatus.PAID || it.status == OccStatus.AUTOPAID }
            .map { o ->
              val ob = byId[o.obligationId]
              Settled(
                  o.id,
                  Timeline.occId(o.obligationId, o.due),
                  o.title.ifBlank { ob?.title ?: "Deleted payment" },
                  o.paidOn ?: o.due,
                  o.paidAmount ?: o.amount ?: (if (ob?.amountType == AmountType.FIXED) ob.amount else null),
                  o.status == OccStatus.AUTOPAID,
                  o.ref,
                  ob != null,
              )
            }
            .sortedByDescending { it.on }
            .groupBy { "${Dates.monthName(Dates.m(it.on), long = true)} ${Dates.y(it.on)}" }
            .toList()
      }

  SheetBody("Payment history") {
    if (months.isEmpty()) {
      Text("Nothing paid yet. Everything you mark paid shows up here, month by month.", style = Type.body.copy(color = P.ink3), modifier = Modifier.padding(vertical = 8.dp))
    }
    months.forEach { (label, rows) ->
      SectionHead(label, Money.inr(rows.sumOf { it.amount ?: 0L }))
      rows.forEach { r ->
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).press(enabled = r.exists, scaleTo = 0.985f, haptic = false) { Nav.open(Sheet.Item(r.key)) }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(Modifier.weight(1f)) {
            Text(r.title, style = ts(15.5.sp, 540), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(Dates.shortDate(r.on), if (r.auto) "AutoPay" else null, r.ref.ifBlank { null }).joinToString(" · "),
                style = Type.rowMeta,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
          }
          if (r.amount != null) Text(Money.inr(r.amount), style = ts(15.5.sp, 560, P.ink2, num = true))
        }
      }
    }
  }
}

// Import

/** Shows what a file would add before anything is written. */
@Composable
fun ImportSheet(spec: Sheet.Import) {
  val entry = LocalSheet.current
  val plan = spec.plan
  val fresh = plan.fresh
  val dupes = plan.obligations.size - fresh
  val summary = buildString {
    append(if (fresh > 0) plural(fresh, "new payment", "new payments") else "Nothing new")
    if (dupes > 0) append(", $dupes already in Dueline and left as they are")
    if (plan.rejected > 0) append(". ${plan.rejected} ${if (plan.rejected == 1) "entry wasn't" else "entries weren't"} readable and will be skipped")
    append(".")
  }
  SheetBody(
      "Import payments",
      footer = {
        BtnRow {
          Btn("Cancel", { closeThis(entry) }, Modifier.weight(1f), BtnKind.SECONDARY)
          Btn(if (fresh > 0) "Add ${plural(fresh, "payment", "payments")}" else "Nothing to add", {
            val added = Actions.applyImport(plan)
            closeThis(entry)
            Toasts.show("Added ${plural(added, "payment", "payments")}", ToastTone.PAID)
          }, Modifier.weight(1.4f), enabled = fresh > 0)
        }
      },
  ) {
    Text(summary, style = Type.body.copy(color = P.ink2), modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
    plan.obligations.forEachIndexed { i, (_, ob, dup) ->
      ResultRow(
          index = i,
          dim = dup,
          glyph = { GlyphBox(ob, ob.category, if (dup) Tone.NEUTRAL else if (ob.handling == Handling.AUTO) Tone.AUTO else Tone.ACCENT) },
          title = ob.title,
          meta = if (dup) "Already in Dueline" else "${Schedule.describe(ob.recurrence)} · ${if (ob.handling == Handling.AUTO) "AutoPay" else "Needs you"}",
          side = if (ob.amount == null) "Varies" else Money.inr(ob.amount),
          sideMuted = ob.amount == null,
      ) {}
    }
  }
}

// Account

private enum class EmailMode { SIGNIN, CREATE }

@Composable
fun AccountSheet(s: AppState, spec: Sheet.Account) {
  val guest = s.account?.guest == true
  val context = LocalContext.current
  val activity = LocalActivity.current
  val scope = rememberCoroutineScope()
  var showEmail by remember { mutableStateOf(spec.email) }
  var mode by remember { mutableStateOf(if (spec.create || guest) EmailMode.CREATE else EmailMode.SIGNIN) }
  var email by remember { mutableStateOf("") }
  var password by remember { mutableStateOf("") }
  var busy by remember { mutableStateOf<String?>(null) }
  var error by remember { mutableStateOf<String?>(null) }

  fun run(which: String, done: String, block: suspend () -> Unit) {
    if (busy != null) return
    busy = which
    error = null
    scope.launch {
      runCatching { block() }
          .onSuccess {
            Nav.closeAll()
            Toasts.show(done, ToastTone.PAID)
          }
          .onFailure { error = Auth.friendly(it) }
      busy = null
    }
  }

  fun submit() {
    if (email.isBlank() || password.isEmpty()) {
      error = "Enter your email and a password."
      return
    }
    if (mode == EmailMode.CREATE) run("email", if (guest) "Saved. Your payments now sync to this account." else "Account created") { Auth.createAccount(email.trim(), password) }
    else run("email", "Signed in") { Auth.signInWithEmail(email.trim(), password) }
  }

  SheetBody(if (guest) "Save your payments" else "Sign in") {
    Text(
        if (guest) "Keep everything you added and use it on any phone. Nothing you added is lost." else "Use the same account on your phone and your laptop.",
        style = Type.body.copy(color = P.ink2),
        modifier = Modifier.padding(top = 4.dp, bottom = 18.dp),
    )
    GoogleButton(if (guest) "Save with Google" else "Continue with Google", busy = busy == "google") {
      run("google", if (guest) "Saved to your Google account" else "Signed in") { Auth.signInWithGoogle(activity ?: context) }
    }
    Spacer(Modifier.height(10.dp))
    Btn(
        "Use email instead",
        {
          showEmail = !showEmail
          error = null
        },
        Modifier.fillMaxWidth(),
        if (showEmail) BtnKind.GHOST else BtnKind.SECONDARY,
        icon = R.drawable.lu_mail,
    )
    AnimatedVisibility(showEmail) {
      Column {
        Spacer(Modifier.height(8.dp))
        Seg(mode, listOf(EmailMode.SIGNIN to "I have an account", EmailMode.CREATE to "New account"), {
          mode = it
          error = null
        })
        Field("Email") {
          Input(email, { email = it }, keyboard = KeyboardType.Email, caps = KeyboardCapitalization.None, ime = ImeAction.Next)
        }
        Field("Password", help = if (mode == EmailMode.CREATE) "At least 6 characters." else null) {
          Input(password, { password = it }, password = true, caps = KeyboardCapitalization.None, onDone = ::submit)
        }
        Spacer(Modifier.height(16.dp))
        Btn(
            if (mode == EmailMode.CREATE) (if (guest) "Save with email" else "Create account") else "Sign in",
            ::submit,
            Modifier.fillMaxWidth(),
            BtnKind.SECONDARY,
            busy = busy == "email",
        )
        if (mode == EmailMode.SIGNIN) {
          Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
            LinkText("Forgot password?", {
              if (email.isBlank()) error = "Enter your email first, then tap this again."
              else
                  scope.launch {
                    runCatching { Auth.resetPassword(email.trim()) }
                        .onSuccess { Toasts.show("Check your inbox for a reset link") }
                        .onFailure { error = Auth.friendly(it) }
                  }
            }, P.ink3)
          }
        }
      }
    }
    AnimatedVisibility(error != null) {
      Text(error ?: "", style = Type.small.copy(color = P.late), modifier = Modifier.padding(top = 14.dp))
    }
    Spacer(Modifier.height(8.dp))
  }
}

// Delete

@Composable
fun DeleteSheet(s: AppState) {
  val context = LocalContext.current
  val activity = LocalActivity.current
  val scope = rememberCoroutineScope()
  val needsPassword = s.account?.guest == false && Auth.usesPassword()
  var typed by remember { mutableStateOf("") }
  var password by remember { mutableStateOf("") }
  var busy by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf<String?>(null) }
  val ready = typed.trim().uppercase() == "DELETE" && (!needsPassword || password.isNotEmpty())

  SheetBody(
      "Delete everything",
      footer = {
        Btn(
            if (busy) "Deleting" else "Delete my account and data",
            {
              busy = true
              error = null
              scope.launch {
                runCatching { Auth.deleteAccount(activity ?: context, password.ifEmpty { null }) }
                    .onSuccess {
                      Nav.closeAll()
                      Toasts.show("Everything is deleted")
                    }
                    .onFailure {
                      error = if (s.offline) "Deleting needs a connection. Try again when you're online." else Auth.friendly(it)
                      busy = false
                    }
              }
            },
            Modifier.fillMaxWidth(),
            BtnKind.DANGER,
            enabled = ready && !busy,
            busy = busy,
        )
      },
  ) {
    Text(
        "This removes every payment, payee, reminder and record of paying, from this phone and from Dueline's servers, then deletes the account. It can't be undone.",
        style = Type.body.copy(color = P.ink2),
        modifier = Modifier.padding(top = 4.dp),
    )
    Text("Want a copy first? Use Export my data on the You screen.", style = Type.small, modifier = Modifier.padding(top = 10.dp))
    Field("Type DELETE to confirm") {
      Input(typed, { typed = it }, caps = KeyboardCapitalization.Characters, ime = if (needsPassword) ImeAction.Next else ImeAction.Done)
    }
    if (needsPassword) Field("Your password") { Input(password, { password = it }, password = true, caps = KeyboardCapitalization.None) }
    AnimatedVisibility(error != null) {
      Text(error ?: "", style = Type.small.copy(color = P.late), modifier = Modifier.padding(top = 14.dp))
    }
    Spacer(Modifier.height(8.dp))
  }
}
