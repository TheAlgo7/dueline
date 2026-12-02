package com.thealgothrim.dueline.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thealgothrim.dueline.R
import com.thealgothrim.dueline.core.Dates
import com.thealgothrim.dueline.core.IsoDate
import com.thealgothrim.dueline.core.Item
import com.thealgothrim.dueline.core.ItemState
import com.thealgothrim.dueline.core.Money
import com.thealgothrim.dueline.core.OccStatus
import com.thealgothrim.dueline.core.Presets
import com.thealgothrim.dueline.core.Timeline
import com.thealgothrim.dueline.data.Actions
import com.thealgothrim.dueline.data.Toasts
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import com.thealgothrim.dueline.data.Tone as ToastTone

fun meta(item: Item, today: IsoDate, showDate: Boolean = false): AnnotatedString = buildAnnotatedString {
  val route = Presets.routeText(item.ob)
  val d = item.daysLeft
  val done = Timeline.isDone(item.state)
  if (showDate && !done) append("${Dates.shortDate(item.due)} · ")
  fun c(color: androidx.compose.ui.graphics.Color, s: String) = withStyle(SpanStyle(color = color)) { append(s) }
  when (item.state) {
    ItemState.OVERDUE -> {
      c(P.late, Dates.relative(d))
      append(" · ")
      if (item.occ?.status == OccStatus.FAILED) c(P.late, "AutoPay failed") else append(route)
    }
    ItemState.TODAY -> {
      c(P.accent, "Due today")
      append(" · $route")
    }
    ItemState.SOON, ItemState.UPCOMING -> append((if (d == 1) "Tomorrow" else Dates.mediumDate(item.due, today)) + " · $route")
    ItemState.AUTO -> {
      append((if (d == 0) "Today" else if (d == 1) "Tomorrow" else Dates.mediumDate(item.due, today)) + " · ")
      c(P.auto, route)
    }
    ItemState.CONFIRM -> {
      append("Was due ${Dates.shortDate(item.due)} · ")
      c(P.auto, "AutoPay")
    }
    ItemState.PAID -> {
      val on = item.occ?.paidOn
      append("Paid" + if (on != null) (if (on == today) " today" else " " + Dates.shortDate(on)) else "")
      if (on != null && on != item.due) append(" · due ${Dates.shortDate(item.due)}")
      if (!item.occ?.ref.isNullOrBlank()) append(" · ${item.occ?.ref}")
    }
    ItemState.AUTOPAID -> append((if (item.assumed) "AutoPay, not confirmed" else "AutoPay went through") + " · " + Dates.shortDate(item.due))
    ItemState.SKIPPED -> append("Skipped · ${Dates.shortDate(item.due)}")
  }
}

/** Marks paid in one go (swipe, notification-like quick paths) with Undo on the toast. */
fun quickPaid(item: Item, today: IsoDate) {
  val prev = item.occ
  Actions.markPaid(item, item.amount, today, via = Presets.viaFor(item.ob.method))
  Toasts.show("Paid ${item.ob.title}" + (item.amount?.let { " · ${Money.inr(it)}" } ?: ""), ToastTone.PAID) { Actions.restoreOcc(item, prev) }
}

/**
 * One payment on a line. Swipe it right to mark it paid: the row slides over a green field that
 * fills in as it passes the point of no return, with a tick under the thumb.
 */
@Composable
fun ItemRow(item: Item, today: IsoDate, modifier: Modifier = Modifier, index: Int = 0, showDate: Boolean = false, confirmInline: Boolean = false) {
  val done = Timeline.isDone(item.state)
  val needs = Timeline.needsYou(item.state) && item.ob.active
  val view = LocalView.current
  val scope = rememberCoroutineScope()
  val density = LocalDensity.current
  val offset = remember { Animatable(0f) }
  var armed by remember { mutableStateOf(false) }

  BoxWithConstraints(modifier.fillMaxWidth().rise(index)) {
    val width = with(density) { maxWidth.toPx() }
    val trigger = with(density) { 104.dp.toPx() }
    val progress = (offset.value / trigger).coerceIn(0f, 1f)
    if (needs && offset.value > 0f) {
      Box(Modifier.matchParentSize().clip(RoundedCornerShape(18.dp)).background(P.paid.copy(alpha = 0.10f + 0.85f * progress * progress)), contentAlignment = Alignment.CenterStart) {
        Icon(
            painterResource(R.drawable.lu_check),
            null,
            Modifier.padding(start = 20.dp).size(24.dp).graphicsLayer {
              val s = 0.6f + 0.4f * progress + if (armed) 0.15f else 0f
              scaleX = s
              scaleY = s
              alpha = 0.4f + 0.6f * progress
            },
            tint = if (progress >= 1f) androidx.compose.ui.graphics.Color(0xFF06210F) else P.paid,
        )
      }
    }
    val dragState = rememberDraggableState { d ->
      scope.launch {
        val raw = offset.value + d
        // Resistance past the trigger so it feels like it locks in.
        val next = if (raw > trigger) trigger + (raw - trigger) * 0.35f else raw
        offset.snapTo(next.coerceAtLeast(0f))
        val nowArmed = offset.value >= trigger
        if (nowArmed != armed) {
          armed = nowArmed
          Haptic.tick(view)
        }
      }
    }
    Column(
        Modifier.fillMaxWidth()
            .graphicsLayer { translationX = offset.value }
            .background(P.bg)
            .then(
                if (needs)
                    Modifier.draggable(
                        dragState,
                        Orientation.Horizontal,
                        onDragStopped = {
                          if (armed) {
                            armed = false
                            if (item.amount == null) {
                              offset.animateTo(0f, spring(0.7f, 500f))
                              Nav.open(Sheet.Paid(item.key))
                            } else {
                              offset.animateTo(width, tween(220, easing = EaseIn))
                              Haptic.confirm(view)
                              quickPaid(item, today)
                              offset.snapTo(0f)
                            }
                          } else offset.animateTo(0f, spring(0.7f, 500f))
                        },
                    )
                else Modifier)
    ) {
      Row(
          Modifier.fillMaxWidth().heightIn(min = 68.dp).press(scaleTo = 0.985f, haptic = false) { Nav.open(Sheet.Item(item.key)) }.padding(vertical = 11.dp),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        ItemGlyph(item)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f).graphicsLayer { alpha = if (done) 0.62f else 1f }) {
          Text(item.ob.title, style = Type.rowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
          Text(meta(item, today, showDate), style = Type.rowMeta, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
          Amount(item.amount, Type.amount.copy(color = if (done) P.ink3 else P.ink), estimate = item.estimate)
          Side(item, needs, confirmInline)
        }
      }
      if (confirmInline && item.state == ItemState.CONFIRM) {
        Row(Modifier.fillMaxWidth().padding(start = 56.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Btn("It went through", {
            val prev = item.occ
            Actions.confirmAutopay(item, true)
            Toasts.show("${item.ob.title} marked as paid", ToastTone.PAID) { Actions.restoreOcc(item, prev) }
          }, kind = BtnKind.PAID, height = 40.dp, modifier = Modifier.weight(1f))
          Btn("It failed", {
            val prev = item.occ
            Actions.confirmAutopay(item, false)
            Toasts.show("${item.ob.title} now needs you", ToastTone.LATE) { Actions.restoreOcc(item, prev) }
          }, kind = BtnKind.SECONDARY, height = 40.dp, modifier = Modifier.weight(1f))
        }
      }
    }
  }
}

@Composable
private fun Side(item: Item, needs: Boolean, confirmInline: Boolean) {
  val style = ts(13.5.sp, 560)
  when {
    needs && item.amount == null -> SideAction("Add amount") { Nav.open(Sheet.Item(item.key)) }
    needs && item.daysLeft <= 7 -> SideAction("Pay") { Nav.open(Sheet.Pay(item.key)) }
    item.state == ItemState.AUTO -> Text("Auto", style = style.copy(color = P.auto), modifier = Modifier.padding(top = 3.dp))
    item.state == ItemState.CONFIRM && !confirmInline -> Text("Check", style = style.copy(color = P.auto), modifier = Modifier.padding(top = 3.dp))
    item.assumed -> Text("Assumed", style = style.copy(color = P.auto), modifier = Modifier.padding(top = 3.dp))
    item.state == ItemState.PAID || item.state == ItemState.AUTOPAID -> Text("Paid", style = style.copy(color = P.paid), modifier = Modifier.padding(top = 3.dp))
    item.state == ItemState.SKIPPED -> Text("Skipped", style = style.copy(color = P.ink3), modifier = Modifier.padding(top = 3.dp))
  }
}

@Composable
private fun SideAction(text: String, onClick: () -> Unit) {
  Text(
      text,
      style = ts(14.sp, 640, P.accent),
      modifier = Modifier.padding(top = 1.dp).clip(RoundedCornerShape(10.dp)).press(scaleTo = 0.92f, onClick = onClick).padding(horizontal = 2.dp, vertical = 2.dp),
  )
}

@Composable
fun SectionHead(title: String, sub: String? = null, late: Boolean = false, action: (@Composable () -> Unit)? = null) {
  Row(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(title, style = Type.section.copy(color = if (late) P.late else P.ink), modifier = Modifier.weight(1f))
    if (sub != null) Text(sub, style = ts(14.sp, 560, P.ink3, num = true))
    action?.invoke()
  }
}


@Composable
fun Visible(visible: Boolean, content: @Composable () -> Unit) = AnimatedVisibility(visible) { content() }
