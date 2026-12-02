package com.thealgothrim.dueline.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thealgothrim.dueline.R
import com.thealgothrim.dueline.data.Toast
import com.thealgothrim.dueline.data.Toasts
import com.thealgothrim.dueline.data.Tone as ToastTone
import kotlinx.coroutines.delay

/** Toasts float above everything, sheets included, a little over the dock. */
@Composable
fun ToastHost(lift: Boolean) {
  var current by remember { mutableStateOf<Pair<Long, Toast>?>(null) }
  var shown by remember { mutableStateOf(false) }
  val view = LocalView.current
  LaunchedEffect(Unit) {
    var n = 0L
    Toasts.flow.collect { t ->
      if (shown) {
        shown = false
        delay(160)
      }
      current = (++n) to t
      shown = true
      if (t.tone == ToastTone.PAID) Haptic.confirm(view)
    }
  }
  LaunchedEffect(current?.first) {
    val t = current?.second ?: return@LaunchedEffect
    delay(if (t.undo != null) maxOf(t.ms, 5200) else t.ms)
    shown = false
  }
  Box(Modifier.fillMaxSize().imePadding().windowInsetsPadding(WindowInsets.navigationBars), contentAlignment = Alignment.BottomCenter) {
    AnimatedVisibility(
        visible = shown,
        enter = slideInVertically(spring(0.7f, 500f)) { it } + fadeIn(tween(140)) + scaleIn(spring(0.7f, 500f), 0.92f),
        exit = slideOutVertically(tween(200, easing = EaseIn)) { it / 2 } + fadeOut(tween(180)),
        modifier = Modifier.padding(bottom = if (lift) 96.dp else 20.dp, start = 16.dp, end = 16.dp),
    ) {
      val t = current?.second ?: return@AnimatedVisibility
      val tone = when (t.tone) {
        ToastTone.PAID -> P.paid
        ToastTone.LATE -> P.late
        ToastTone.DEFAULT -> P.ink3
      }
      val shape = RoundedCornerShape(18.dp)
      Row(
          Modifier.widthIn(max = 520.dp).fillMaxWidth()
              .dropShadow(shape, Shadow(radius = 30.dp, color = Color.Black.copy(alpha = 0.7f), offset = DpOffset(0.dp, 10.dp)))
              .clip(shape).background(P.bg3).border(1.dp, P.line2, shape)
              .heightIn(min = 54.dp).padding(start = 16.dp, end = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        if (t.tone == ToastTone.PAID) {
          Box(Modifier.size(22.dp).clip(CircleShape).background(P.soft(P.paid)), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.lu_check), null, Modifier.size(14.dp), tint = P.paid)
          }
        } else Dot(tone, 8.dp)
        Spacer(Modifier.width(12.dp))
        Text(t.text, style = ts(14.5.sp, 540, P.ink, line = 19.sp), modifier = Modifier.weight(1f).padding(vertical = 14.dp), maxLines = 3)
        val undo = t.undo
        if (undo != null) {
          Text(
              "Undo",
              style = ts(14.5.sp, 660, P.accent),
              modifier = Modifier.clip(RoundedCornerShape(10.dp)).press {
                shown = false
                undo()
              }.padding(horizontal = 12.dp, vertical = 10.dp),
          )
        } else Spacer(Modifier.width(8.dp))
      }
    }
  }
}
