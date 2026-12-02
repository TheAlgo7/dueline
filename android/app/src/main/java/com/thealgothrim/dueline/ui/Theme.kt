package com.thealgothrim.dueline.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.thealgothrim.dueline.R

/** Inter, variable, at the exact weights the web app uses (580, 640, 660...). */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun inter(w: Int) = Font(R.font.inter, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))

val Inter = FontFamily(listOf(400, 450, 500, 520, 560, 580, 600, 620, 640, 660, 680, 720).map { inter(it) })

/** The web app's --ease: a long, soft settle. */
val EaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
val EaseIn = CubicBezierEasing(0.55f, 0f, 1f, 0.45f)

fun ts(size: TextUnit, weight: Int = 450, color: Color = P.ink, tracking: TextUnit = 0.sp, num: Boolean = false, line: TextUnit = TextUnit.Unspecified) =
    TextStyle(
        fontFamily = Inter,
        fontSize = size,
        fontWeight = FontWeight(weight),
        color = color,
        letterSpacing = tracking,
        lineHeight = line,
        // Tabular figures so amounts don't shimmy as they change.
        fontFeatureSettings = if (num) "tnum, cv11" else "cv11",
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )

object Type {
  val hero = ts(64.sp, 660, tracking = (-0.045).em, num = true, line = 64.sp)
  val title = ts(28.sp, 660, tracking = (-0.03).em, line = 32.sp)
  val sheetTitle = ts(20.sp, 640, tracking = (-0.02).em, line = 26.sp)
  val rowTitle = ts(16.sp, 580, tracking = (-0.012).em, line = 21.sp)
  val rowMeta = ts(13.5.sp, 450, P.ink3, line = 18.sp)
  val amount = ts(15.5.sp, 600, tracking = (-0.01).em, num = true)
  val body = ts(15.sp, 450, P.ink2, line = 22.sp)
  val label = ts(13.5.sp, 560, P.ink3, line = 18.sp)
  val section = ts(15.sp, 620, P.ink, tracking = (-0.01).em)
  val small = ts(13.sp, 450, P.ink3, line = 18.sp)
  val button = ts(15.5.sp, 640, tracking = (-0.01).em)
}

@Composable
fun DuelineTheme(content: @Composable () -> Unit) {
  MaterialTheme(
      colorScheme =
          darkColorScheme(
              primary = P.accent,
              onPrimary = P.accentInk,
              secondary = P.auto,
              background = P.bg,
              surface = P.bg1,
              surfaceContainerHigh = P.bg2,
              surfaceContainerHighest = P.bg3,
              surfaceContainer = P.bg1,
              onSurface = P.ink,
              onSurfaceVariant = P.ink2,
              outline = P.line2,
              error = P.late,
          ),
      content = content,
  )
}
