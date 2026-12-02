package com.thealgothrim.dueline.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.thealgothrim.dueline.R
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

/** Lets a sheet's content close its own sheet. */
val LocalSheet = compositionLocalOf<SheetEntry?> { null }

fun closeThis(entry: SheetEntry?) {
  if (entry != null) Nav.close(entry) else Nav.closeTop()
}

/**
 * Sheets stack over the app inside the same window, so the toast host draws above them. Each rises
 * on a spring, can be dragged down from its handle or from the top of its content, and follows the
 * predictive back gesture before it goes.
 */
@Composable
fun SheetHost(content: @Composable (SheetEntry) -> Unit) {
  val stack = Nav.sheets.toList()
  val topOpen = stack.lastOrNull { it.open }
  stack.forEachIndexed { i, entry ->
    androidx.compose.runtime.key(entry.id) {
      val depth = stack.subList(i + 1, stack.size).count { it.open }
      SheetFrame(entry, depth, isTop = entry == topOpen) { content(entry) }
    }
  }
}

@Composable
private fun SheetFrame(entry: SheetEntry, depth: Int, isTop: Boolean, content: @Composable () -> Unit) {
  val scope = rememberCoroutineScope()
  val density = LocalDensity.current
  val view = LocalView.current
  val focus = LocalFocusManager.current
  val rise = remember { Animatable(0f) }
  val drag = remember { Animatable(0f) }
  val back = remember { Animatable(0f) }
  val stackDepth = remember { Animatable(0f) }

  LaunchedEffect(entry.open) {
    if (entry.open) {
      rise.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 420f))
    } else {
      focus.clearFocus()
      rise.animateTo(0f, tween(240, easing = EaseIn))
      Nav.remove(entry)
    }
  }
  LaunchedEffect(depth) { stackDepth.animateTo(minOf(depth, 2).toFloat(), spring(0.9f, 380f)) }

  fun dismiss() = Nav.close(entry)

  PredictiveBackHandler(enabled = isTop && entry.open) { progress ->
    try {
      progress.collect { e -> back.snapTo(e.progress) }
      dismiss()
    } catch (e: CancellationException) {
      scope.launch { back.animateTo(0f, spring(0.8f, 500f)) }
    }
  }

  BoxWithConstraints(Modifier.fillMaxSize()) {
    val maxH = maxHeight
    val heightPx = with(density) { maxH.toPx() }
    // Scrim: only the top sheet darkens what's under it.
    if (isTop || !entry.open) {
      Box(
          Modifier.fillMaxSize()
              .graphicsLayer { alpha = rise.value * (1f - back.value * 0.5f) * (1f - (drag.value / (heightPx * 0.6f)).coerceIn(0f, 1f)) }
              .background(Color.Black.copy(alpha = 0.62f))
              .clickable(remember { MutableInteractionSource() }, null) { if (isTop) dismiss() }
      )
    }

    val threshold = with(density) { 120.dp.toPx() }
    fun settle(velocity: Float) {
      scope.launch {
        if (drag.value > threshold || velocity > 1800f) {
          Haptic.tick(view)
          dismiss()
        } else drag.animateTo(0f, spring(0.75f, 600f))
      }
    }
    val dragState = rememberDraggableState { d -> scope.launch { drag.snapTo((drag.value + d).coerceAtLeast(0f)) } }
    val nested =
        remember {
          object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
              if (available.y < 0 && drag.value > 0f) {
                val used = maxOf(available.y, -drag.value)
                scope.launch { drag.snapTo(drag.value + used) }
                return Offset(0f, used)
              }
              return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
              if (available.y > 0 && source == NestedScrollSource.UserInput) {
                scope.launch { drag.snapTo(drag.value + available.y) }
                return Offset(0f, available.y)
              }
              return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
              if (drag.value > 0f) {
                settle(available.y)
                return available
              }
              return Velocity.Zero
            }
          }
        }

    Column(
        Modifier.align(Alignment.BottomCenter)
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .heightIn(max = maxH * 0.93f)
            .graphicsLayer {
              val d = stackDepth.value
              translationY = (1f - rise.value) * heightPx * 0.9f + drag.value + back.value * 40.dp.toPx() - d * 10.dp.toPx()
              val s = (1f - d * 0.045f) * (1f - back.value * 0.06f)
              scaleX = s
              scaleY = s
              transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
              alpha = if (d >= 1) 1f - d * 0.12f else 1f
            }
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(P.bg1)
            .imePadding()
    ) {
      Box(
          Modifier.fillMaxWidth().draggable(dragState, Orientation.Vertical, onDragStopped = { v -> settle(v) }).padding(top = 10.dp, bottom = 6.dp),
          contentAlignment = Alignment.Center,
      ) {
        Box(Modifier.width(38.dp).height(4.dp).clip(CircleShape).background(P.ink4.copy(alpha = 0.7f)))
      }
      Box(Modifier.nestedScroll(nested)) {
        androidx.compose.runtime.CompositionLocalProvider(LocalSheet provides entry, LocalSheetDrag provides dragState) { content() }
      }
    }
  }
}

internal val LocalSheetDrag = compositionLocalOf<androidx.compose.foundation.gestures.DraggableState?> { null }

/**
 * A sheet's layout: a title row (which also drags), scrolling content, and a footer pinned above
 * the keyboard and the navigation bar.
 */
@Composable
fun SheetBody(title: String?, footer: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
  val entry = LocalSheet.current
  val drag = LocalSheetDrag.current
  Column {
    if (title != null) {
      Row(
          Modifier.fillMaxWidth().then(if (drag != null) Modifier.draggable(drag, Orientation.Vertical) else Modifier).padding(start = 22.dp, end = 10.dp, bottom = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(title, style = Type.sheetTitle, modifier = Modifier.weight(1f), maxLines = 2)
        IconBtn(R.drawable.lu_x, "Close", { closeThis(entry) }, tint = P.ink3, size = 40.dp)
      }
    }
    Column(
        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(bottom = if (footer == null) 28.dp else 12.dp)
            .then(if (footer == null) Modifier.windowInsetsPadding(WindowInsets.navigationBars) else Modifier),
        content = content,
    )
    if (footer != null) {
      Box(
          Modifier.fillMaxWidth()
              .background(Brush.verticalGradient(listOf(P.bg1.copy(alpha = 0f), P.bg1), endY = 40f))
              .windowInsetsPadding(WindowInsets.navigationBars)
              .padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 16.dp)
      ) {
        footer()
      }
    }
  }
}

@Composable
fun SheetGone(title: String, text: String = "This payment isn't here anymore. It may have been deleted on another device.") =
    SheetBody(title) {
      Text(text, style = Type.body, modifier = Modifier.padding(top = 8.dp))
      Spacer(Modifier.size(12.dp))
    }
