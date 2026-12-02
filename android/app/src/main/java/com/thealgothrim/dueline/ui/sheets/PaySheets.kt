package com.thealgothrim.dueline.ui.sheets

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.thealgothrim.dueline.R
import com.thealgothrim.dueline.core.Dates
import com.thealgothrim.dueline.core.Handling
import com.thealgothrim.dueline.core.Method
import com.thealgothrim.dueline.core.Money
import com.thealgothrim.dueline.core.Upi
import com.thealgothrim.dueline.data.Actions
import com.thealgothrim.dueline.data.AppState
import com.thealgothrim.dueline.data.Toasts
import com.thealgothrim.dueline.ui.Btn
import com.thealgothrim.dueline.ui.BtnKind
import com.thealgothrim.dueline.ui.BtnRow
import com.thealgothrim.dueline.ui.Chip
import com.thealgothrim.dueline.ui.Chips
import com.thealgothrim.dueline.ui.DateInput
import com.thealgothrim.dueline.ui.Field
import com.thealgothrim.dueline.ui.Haptic
import com.thealgothrim.dueline.ui.Input
import com.thealgothrim.dueline.ui.MoneyInput
import com.thealgothrim.dueline.ui.Nav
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

private fun copy(context: Context, text: String, what: String) {
  val cm = context.getSystemService(ClipboardManager::class.java)
  cm.setPrimaryClip(ClipData.newPlainText(what, text))
  Toasts.show("$what copied")
}

private fun qr(text: String): ImageBitmap {
  val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 1))
  val w = m.width
  val h = m.height
  val px = IntArray(w * h) { i -> if (m.get(i % w, i / w)) 0xFF141210.toInt() else 0xFFF6F3EC.toInt() }
  return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/**
 * The handoff. Dueline opens the right place to pay (a UPI app with the amount filled in, the
 * biller's site) and asks, when you come back, whether it went through. It never assumes it did.
 */
@Composable
fun PaySheet(s: AppState, spec: Sheet.Pay) {
  val context = LocalContext.current
  val today = rememberToday(s.book.tz)
  val item = spec.key?.let { itemNow(s, it, today) }
  if (spec.key != null && item == null) return SheetGone("Pay")
  val ob = item?.ob
  val payee = s.book.payees.firstOrNull { it.id == (spec.payeeId ?: ob?.payeeId) }
  val route = ob?.method ?: Method.UPI

  var vpaText by remember { mutableStateOf("") }
  val savedVpa = ob?.upi?.takeIf { it.isNotBlank() } ?: payee?.upi?.takeIf { it.isNotBlank() } ?: ""
  val vpa = savedVpa.ifEmpty { if (Upi.isVpa(vpaText)) Upi.normalize(vpaText) else "" }
  val name = ob?.payTo?.takeIf { it.isNotBlank() } ?: payee?.name ?: ob?.title ?: ""
  var amountText by remember { mutableStateOf(moneyText(item?.amount)) }
  val amount = Money.parse(amountText)
  var launched by remember { mutableStateOf(false) }
  var left by remember { mutableStateOf(false) }
  var back by remember { mutableStateOf(false) }
  var appSays by remember { mutableStateOf<String?>(null) }
  var showQr by remember { mutableStateOf(false) }

  // Leaving for another app and coming back is the moment to ask.
  LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (launched) left = true }
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (launched && left) back = true }

  val note = if (item != null) "${item.ob.title} ${Dates.monthName(Dates.m(item.due))}".take(50) else "Via Dueline"
  val link = if (vpa.isNotEmpty()) Upi.link(vpa, name, amount, note) else null
  val web = Upi.safeUrl(ob?.url)
  val upiApp = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
    val resp = (r.data?.getStringExtra("response") ?: r.data?.getStringExtra("Status") ?: "").lowercase()
    appSays =
        when {
          "status=success" in resp || resp == "success" -> "Your UPI app says it went through."
          "status=failure" in resp || "status=failed" in resp -> "Your UPI app says it didn't go through."
          else -> null
        }
    back = true
  }

  fun markPaid() {
    if (item != null) {
      Nav.replace(Sheet.Paid(item.key, amount, Presets2.via(route)))
    } else if (payee != null) {
      Actions.recordOneOff(payee.name, payee, amount)
      Nav.closeAll()
      Toasts.show("Recorded ${amount?.let { Money.inr(it) } ?: "a payment"} to ${payee.name}", ToastTone.PAID)
    }
  }

  fun saveVpa() {
    if (!Upi.isVpa(vpaText)) {
      Toasts.show("A UPI ID looks like name@bank")
      return
    }
    val v = Upi.normalize(vpaText)
    if (ob != null) {
      val pid = ob.payeeId ?: Actions.savePayee(com.thealgothrim.dueline.core.Payee("", ob.payTo.ifBlank { ob.title }, upi = v), null)
      Actions.saveObligation(ob.copy(upi = v, payeeId = pid), ob)
    } else if (payee != null) Actions.savePayee(payee.copy(upi = v), payee)
    Toasts.show("UPI ID saved", ToastTone.PAID)
  }

  val who =
      when {
        route == Method.UPI -> "To $name"
        ob?.handling == Handling.AUTO -> "Usually on AutoPay"
        route == Method.CASH -> "In cash"
        route == Method.CARD -> ob?.account?.ifBlank { null } ?: "By card"
        route == Method.BANK -> ob?.account?.ifBlank { null } ?: "By bank transfer"
        else -> Upi.hostOf(web).ifEmpty { "Online" }
      }

  SheetBody(if (item != null) "Pay ${item.ob.title}" else "Pay ${payee?.name ?: ""}") {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
      Text(who, style = ts(15.sp, 520, P.ink2))
      Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Top) {
        if (amount != null) {
          Text("₹", style = ts(24.sp, 520, P.ink3), modifier = Modifier.padding(top = 6.dp, end = 3.dp))
          RollingText(Money.digits(amount), Type.hero.copy(fontSize = 46.sp, lineHeight = 48.sp))
        } else Text("Any amount", style = ts(26.sp, 600, P.ink3))
      }
      if (route == Method.UPI && vpa.isNotEmpty()) Text(vpa, style = ts(14.sp, 500, P.ink3), modifier = Modifier.padding(top = 4.dp))
    }

    if (item?.estimate == true || item == null || item.amount == null) {
      Field(if (item?.estimate == true) "This bill (the usual amount is filled in)" else "Amount") { MoneyInput(amountText, { amountText = it }) }
    }

    Spacer(Modifier.height(18.dp))
    when {
      route == Method.UPI && link != null -> {
        AnimatedVisibility(showQr, enter = fadeIn() + expandVertically(spring(0.85f, 500f))) {
          Column(Modifier.fillMaxWidth().padding(bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val bmp = remember(link) { qr(link) }
            Image(bmp, "UPI QR code", Modifier.size(220.dp).clip(RoundedCornerShape(18.dp)), filterQuality = FilterQuality.None)
            Text("Scan with any UPI app${if (amount != null) ". The amount is filled in." else "."}", style = Type.small, modifier = Modifier.padding(top = 8.dp), textAlign = TextAlign.Center)
          }
        }
        Btn("Open UPI app", {
          val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link))
          try {
            launched = true
            upiApp.launch(Intent.createChooser(intent, "Pay with"))
          } catch (e: ActivityNotFoundException) {
            launched = false
            Toasts.show("No UPI app on this phone. Use the QR code on another phone.", ToastTone.LATE)
          }
        }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        BtnRow {
          Btn("UPI ID", { copy(context, vpa, "UPI ID") }, Modifier.weight(1f), BtnKind.SECONDARY, icon = R.drawable.lu_copy)
          Btn(if (showQr) "Hide QR" else "QR code", { showQr = !showQr }, Modifier.weight(1f), BtnKind.SECONDARY, icon = R.drawable.lu_qr_code)
        }
      }
      route == Method.UPI -> {
        if (payee?.phone?.isNotBlank() == true) {
          Text("No UPI ID saved yet. If ${payee.phone} is linked to UPI, your UPI app can find $name by that number.", style = Type.small, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
          Spacer(Modifier.height(10.dp))
          Btn("Copy number", {
            copy(context, payee.phone, "Number")
            launched = true
          }, Modifier.fillMaxWidth(), icon = R.drawable.lu_copy)
        }
        Field(
            "Their UPI ID",
            help = if (payee?.phone?.isNotBlank() == true) "After you pay, your UPI app shows it in that payment's details. Save it once and Pay fills everything in from then on."
            else "Save it once and Pay fills everything in from then on.",
        ) {
          Input(vpaText, { vpaText = it }, placeholder = "name@bank", keyboard = KeyboardType.Email, caps = KeyboardCapitalization.None)
        }
        Spacer(Modifier.height(12.dp))
        Btn("Save UPI ID", { saveVpa() }, Modifier.fillMaxWidth(), if (payee?.phone?.isNotBlank() == true) BtnKind.SECONDARY else BtnKind.PRIMARY, enabled = Upi.isVpa(vpaText))
      }
      route == Method.CASH -> Text("Hand it over, then mark it paid.", style = Type.body, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
      web != null ->
          Btn("Open ${Upi.hostOf(web)}", {
            launched = true
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(web))) }.onFailure { launched = false }
          }, Modifier.fillMaxWidth(), icon = R.drawable.lu_external_link)
      else ->
          Text(
              when (route) {
                Method.CARD -> "Pay it from your bank or card app, then mark it paid here."
                Method.BANK -> "Transfer it from your bank app, then mark it paid here."
                else -> "Add a payment link in Edit and Pay will open it next time."
              },
              style = Type.body,
              textAlign = TextAlign.Center,
              modifier = Modifier.fillMaxWidth(),
          )
    }

    if (back) {
      Column(Modifier.fillMaxWidth().padding(top = 18.dp).clip(RoundedCornerShape(18.dp)).background(P.bg2.copy(alpha = 0.6f)).border(1.dp, P.line2, RoundedCornerShape(18.dp)).padding(16.dp)) {
        Text("Did the payment go through?", style = ts(16.sp, 620))
        appSays?.let { Text(it, style = Type.small, modifier = Modifier.padding(top = 4.dp)) }
        Spacer(Modifier.height(12.dp))
        BtnRow {
          Btn("Not yet", {
            back = false
            launched = false
            left = false
          }, Modifier.weight(1f), BtnKind.SECONDARY)
          Btn("Yes, mark paid", { markPaid() }, Modifier.weight(1f), BtnKind.PAID)
        }
      }
    } else {
      Spacer(Modifier.height(10.dp))
      Btn(
          if (item != null) (if (route == Method.CASH) "Mark paid in cash" else "Already paid? Mark it paid") else "Record this payment",
          { markPaid() },
          Modifier.fillMaxWidth(),
          if (route == Method.CASH) BtnKind.PRIMARY else BtnKind.GHOST,
      )
    }
    Text("Dueline hands you to your own app to pay. It never sees your PIN or card.", style = Type.small, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 16.dp))
  }
}

private object Presets2 {
  fun via(m: Method) = com.thealgothrim.dueline.core.Presets.viaFor(m)
}

private val VIA = listOf("UPI", "Card", "Cash", "Bank", "Online", "Other")

@Composable
fun PaidSheet(s: AppState, spec: Sheet.Paid) {
  val today = rememberToday(s.book.tz)
  val item = itemNow(s, spec.key, today) ?: return SheetGone("Mark paid")
  val view = LocalView.current
  var amountText by remember { mutableStateOf(moneyText(spec.amount ?: item.amount)) }
  var on by remember { mutableStateOf(today) }
  var ref by remember { mutableStateOf("") }
  var via by remember { mutableStateOf(spec.via ?: Presets2.via(item.ob.method)) }
  var picking by remember { mutableStateOf(false) }

  if (picking) DatePick(on, max = today, onDismiss = { picking = false }) {
    on = it
    picking = false
  }

  fun save() {
    val amount = Money.parse(amountText)
    if (amountText.isNotBlank() && amount == null) {
      Toasts.show("That amount doesn't look right")
      return
    }
    val prev = item.occ
    Actions.markPaid(item, amount, if (Dates.isValid(on)) on else today, ref, via)
    Nav.closeAll()
    Haptic.confirm(view)
    Toasts.show("Paid ${item.ob.title}" + (amount?.let { " · ${Money.inr(it)}" } ?: ""), ToastTone.PAID) { Actions.restoreOcc(item, prev) }
  }

  SheetBody("Mark ${item.ob.title} paid", footer = { Btn("Mark paid", { save() }, Modifier.fillMaxWidth()) }) {
    Field("Amount paid") { MoneyInput(amountText, { amountText = it }) }
    Field("Paid on") { DateInput(on, { picking = true }, today = today) }
    Field("Paid with") { Chips { VIA.forEach { v -> Chip(v, via == v, { via = v }) } } }
    Field("Reference", help = "Optional. The UTR from your UPI app, or any note to find it later.") {
      Input(ref, { ref = it.take(80) }, placeholder = "UTR or note", caps = KeyboardCapitalization.None)
    }
    Spacer(Modifier.height(8.dp))
  }
}

