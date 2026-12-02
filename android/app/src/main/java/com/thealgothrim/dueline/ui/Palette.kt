package com.thealgothrim.dueline.ui

import androidx.compose.ui.graphics.Color
import com.thealgothrim.dueline.core.Item
import com.thealgothrim.dueline.core.ItemState

/** The web app's OKLCH tokens, converted. Dark only: Dueline is an evening-and-morning app. */
object P {
  val bg = Color(0xFF090807)
  val bg1 = Color(0xFF11100E)
  val bg2 = Color(0xFF191715)
  val bg3 = Color(0xFF24211F)
  val line = Color(0x13FFFFFF)
  val line2 = Color(0x1FFFFFFF)

  val ink = Color(0xFFF5F3EF)
  val ink2 = Color(0xFFBAB7B1)
  val ink3 = Color(0xFF898580)
  val ink4 = Color(0xFF6C6863)

  val accent = Color(0xFFFFBD4A)
  val accent2 = Color(0xFFFFD887)
  val accentInk = Color(0xFF211204)
  val auto = Color(0xFF89C9DF)
  val late = Color(0xFFFB836D)
  val paid = Color(0xFF70D79A)

  fun soft(c: Color) = c.copy(alpha = if (c == accent || c == late) 0.13f else 0.12f)
}

enum class Tone(val color: Color) {
  ACCENT(P.accent), LATE(P.late), AUTO(P.auto), PAID(P.paid), NEUTRAL(P.ink2);

  val soft get() = if (this == NEUTRAL) P.bg2 else P.soft(color)
}

fun toneFor(item: Item): Tone =
    when (item.state) {
      ItemState.OVERDUE -> Tone.LATE
      ItemState.TODAY, ItemState.SOON -> Tone.ACCENT
      ItemState.AUTO, ItemState.CONFIRM -> Tone.AUTO
      ItemState.PAID -> Tone.PAID
      ItemState.AUTOPAID -> if (item.assumed) Tone.AUTO else Tone.PAID
      else -> Tone.NEUTRAL
    }
