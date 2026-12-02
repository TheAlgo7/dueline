package com.thealgothrim.dueline.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thealgothrim.dueline.R
import com.thealgothrim.dueline.core.Category
import com.thealgothrim.dueline.core.Freq
import com.thealgothrim.dueline.core.Marks
import com.thealgothrim.dueline.data.AppState

@Composable
fun PayeesScreen(s: AppState) {
  val payees = s.book.payees
  val obligations = s.book.obligations
  LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 128.dp)) {
    item("top") { TopBar(title = "Payees") { IconBtn(R.drawable.lu_user_plus, "Add a payee", { Nav.open(Sheet.Payee()) }) } }
    if (payees.isEmpty()) {
      item("empty") {
        Empty(
            "The people you pay, saved once.",
            "The parking attendant, the maid, your landlord. Save their UPI ID here and paying them is two taps: Pay, then your UPI app opens with the amount filled in.",
        ) { Btn("Add a payee", { Nav.open(Sheet.Payee()) }, icon = R.drawable.lu_user_plus) }
      }
    }
    items(payees.size, key = { payees[it].id }) { i ->
      val p = payees[i]
      val linked = obligations.count { it.payeeId == p.id && it.active && it.recurrence.freq != Freq.ONCE }
      val meta = listOf(p.upi.ifBlank { p.phone.ifBlank { "No UPI ID yet" } }, if (linked > 0) "$linked recurring" else "").filter { it.isNotEmpty() }.joinToString(" · ")
      Row(
          Modifier.fillMaxWidth().animateItem().rise(i).heightIn(min = 68.dp).press(scaleTo = 0.985f, haptic = false) { Nav.open(Sheet.Payee(p.id)) }.padding(vertical = 11.dp),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        GlyphBox(null, Category.PERSON, Tone.NEUTRAL, mark = Marks.payee(p, obligations))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
          Text(p.name, style = Type.rowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
          Text(meta, style = Type.rowMeta, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        if (p.upi.isNotBlank() || p.phone.isNotBlank()) {
          Text("Pay", style = ts(14.sp, 640, P.accent), modifier = Modifier.clip(RoundedCornerShape(10.dp)).press(scaleTo = 0.92f) { Nav.open(Sheet.Pay(payeeId = p.id)) }.padding(8.dp))
        }
      }
    }
  }
}
