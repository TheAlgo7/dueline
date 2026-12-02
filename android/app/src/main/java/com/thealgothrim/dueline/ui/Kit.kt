package com.thealgothrim.dueline.ui

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thealgothrim.dueline.R
import com.thealgothrim.dueline.core.Category
import com.thealgothrim.dueline.core.Dates
import com.thealgothrim.dueline.core.Item
import com.thealgothrim.dueline.core.Mark
import com.thealgothrim.dueline.core.Marks
import com.thealgothrim.dueline.core.Money
import com.thealgothrim.dueline.core.Obligation
import com.thealgothrim.dueline.core.Paise
import com.thealgothrim.dueline.core.Timeline
import kotlinx.coroutines.delay

// Haptics

object Haptic {
  fun tick(v: View) = v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

  fun tap(v: View) = v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)

  fun confirm(v: View) = v.performHapticFeedback(if (android.os.Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS)

  fun reject(v: View) = v.performHapticFeedback(if (android.os.Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS)
}

/** A press that sinks a little on a spring and ticks, without Material's ripple. */
@Composable
fun Modifier.press(enabled: Boolean = true, scaleTo: Float = 0.96f, haptic: Boolean = true, role: Role = Role.Button, onClick: () -> Unit): Modifier {
  val source = remember { MutableInteractionSource() }
  val pressed by source.collectIsPressedAsState()
  val s by animateFloatAsState(if (pressed && enabled) scaleTo else 1f, spring(dampingRatio = 0.55f, stiffness = if (pressed) 1400f else 500f), label = "press")
  val view = LocalView.current
  return this.graphicsLayer {
        scaleX = s
        scaleY = s
      }
      .clickable(source, indication = null, enabled = enabled, role = role) {
        if (haptic) Haptic.tap(view)
        onClick()
      }
}

// Glyphs

@Composable
fun GlyphBox(ob: Obligation?, category: Category, tone: Tone, size: Dp = 42.dp, done: Boolean = false, mark: Mark? = ob?.let { Marks.of(it) }) {
  val bg by animateColorAsState(tone.soft, tween(320), label = "glyph-bg")
  val fg by animateColorAsState(tone.color, tween(320), label = "glyph-fg")
  Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.333f)).background(bg), contentAlignment = Alignment.Center) {
    AnimatedContent(
        targetState = done,
        transitionSpec = { (fadeIn(tween(160)) + androidx.compose.animation.scaleIn(spring(0.45f, 600f), 0.4f)) togetherWith fadeOut(tween(120)) },
        label = "glyph-done",
    ) { isDone ->
      if (isDone) {
        Icon(painterResource(R.drawable.lu_check), null, Modifier.size(size * 0.5f), tint = fg)
      } else {
        val res = Glyphs.of(mark, category)
        if (res != null) Icon(painterResource(res), null, Modifier.size(size * (if (mark is Mark.Brand) 0.44f else 0.46f)), tint = fg)
        else {
          val letter = (mark as Mark.Letter).letter
          Text(letter, style = ts((size.value * if (letter.length > 1) 0.33f else 0.40f).sp, 720, fg, tracking = (-0.02).sp))
        }
      }
    }
  }
}

@Composable
fun ItemGlyph(item: Item, size: Dp = 42.dp) = GlyphBox(item.ob, item.ob.category, toneFor(item), size, Timeline.confirmedPaid(item))

/** The Dueline mark: a "d" drawn as a coin (what's due) and a line. */
@Composable
fun MarkLogo(size: Dp = 28.dp, modifier: Modifier = Modifier) = Icon(painterResource(R.drawable.ic_mark), "Dueline", modifier.size(size), tint = Color.Unspecified)

// Numbers

/**
 * An amount whose digits roll like an odometer when it changes: up when it grows, down when a
 * payment leaves it. Digits are matched from the right so the units stay put.
 */
@Composable
fun RollingText(text: String, style: TextStyle, modifier: Modifier = Modifier, up: Boolean = true) {
  Row(modifier) {
    val chars = text.toList()
    chars.forEachIndexed { i, ch ->
      val fromRight = chars.size - i
      androidx.compose.runtime.key(fromRight) {
        AnimatedContent(
            targetState = ch,
            transitionSpec = {
              val dir = if (up) 1 else -1
              (slideInVertically(spring(0.8f, 380f)) { h -> h * dir } + fadeIn(tween(220))) togetherWith
                  (slideOutVertically(spring(0.8f, 380f)) { h -> -h * dir } + fadeOut(tween(160)))
            },
            label = "digit",
        ) { c ->
          Text(c.toString(), style = style)
        }
      }
    }
  }
}

@Composable
fun Amount(paise: Paise?, style: TextStyle = Type.amount, pending: String = "Amount?", estimate: Boolean = false, color: Color = style.color) {
  if (paise == null) Text(pending, style = style.copy(color = P.ink3, fontWeight = androidx.compose.ui.text.font.FontWeight(500)))
  else Text((if (estimate) "~" else "") + Money.inr(paise), style = style.copy(color = color), maxLines = 1)
}

// Buttons

enum class BtnKind { PRIMARY, SECONDARY, PAID, DANGER, GHOST }

@Composable
fun Btn(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: BtnKind = BtnKind.PRIMARY,
    icon: Int? = null,
    enabled: Boolean = true,
    busy: Boolean = false,
    height: Dp = 52.dp,
) {
  val (bg, fg) =
      when (kind) {
        BtnKind.PRIMARY -> P.accent to P.accentInk
        BtnKind.SECONDARY -> P.bg2 to P.ink
        BtnKind.PAID -> P.paid to Color(0xFF06210F)
        BtnKind.DANGER -> P.soft(P.late) to P.late
        BtnKind.GHOST -> Color.Transparent to P.ink2
      }
  val alpha = if (enabled) 1f else 0.42f
  Box(
      modifier
          .heightIn(min = height)
          .graphicsLayer { this.alpha = alpha }
          .clip(RoundedCornerShape(16.dp))
          .background(bg)
          .then(if (kind == BtnKind.SECONDARY) Modifier.border(1.dp, P.line, RoundedCornerShape(16.dp)) else Modifier)
          .press(enabled = enabled && !busy, onClick = onClick)
          .padding(horizontal = 18.dp),
      contentAlignment = Alignment.Center,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
      if (busy) {
        CircularProgressIndicator(Modifier.size(18.dp), color = fg, strokeWidth = 2.dp)
        Spacer(Modifier.width(10.dp))
      } else if (icon != null) {
        Icon(painterResource(icon), null, Modifier.size(18.dp), tint = fg)
        Spacer(Modifier.width(8.dp))
      }
      Text(text, style = Type.button.copy(color = fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}

@Composable
fun BtnRow(content: @Composable RowScope.() -> Unit) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), content = content)

@Composable
fun IconBtn(icon: Int, label: String, onClick: () -> Unit, tint: Color = P.ink2, size: Dp = 44.dp, bg: Color = Color.Transparent) {
  Box(Modifier.size(size).clip(CircleShape).background(bg).press(scaleTo = 0.9f, onClick = onClick), contentAlignment = Alignment.Center) {
    Icon(painterResource(icon), label, Modifier.size(22.dp), tint = tint)
  }
}

@Composable
fun LinkText(text: String, onClick: () -> Unit, color: Color = P.accent, modifier: Modifier = Modifier) {
  Text(text, style = ts(14.5.sp, 600, color), modifier = modifier.clip(RoundedCornerShape(8.dp)).press(scaleTo = 0.97f, onClick = onClick).padding(vertical = 6.dp, horizontal = 2.dp))
}

// Chips and segments

@Composable
fun Chip(label: String, pressed: Boolean, onClick: () -> Unit, icon: Int? = null, accent: Boolean = false) {
  val bg by animateColorAsState(if (pressed) P.soft(P.accent) else P.bg2, tween(200), label = "chip-bg")
  val fg by animateColorAsState(if (pressed) P.accent else P.ink2, tween(200), label = "chip-fg")
  val line by animateColorAsState(if (pressed) P.accent.copy(alpha = 0.42f) else P.line, tween(200), label = "chip-line")
  Row(
      Modifier.height(40.dp).clip(CircleShape).background(bg).border(1.dp, line, CircleShape).press(scaleTo = 0.94f, onClick = onClick).padding(horizontal = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    if (icon != null) {
      Icon(painterResource(icon), null, Modifier.size(16.dp), tint = fg)
      Spacer(Modifier.width(7.dp))
    }
    Text(label, style = ts(14.sp, if (pressed || accent) 600 else 520, fg), maxLines = 1)
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Chips(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
  FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
fun ChipScroller(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
  Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

/** Two or three choices in one track; the chosen one slides under the label. */
@Composable
fun <T> Seg(value: T, options: List<Pair<T, String>>, onChange: (T) -> Unit, modifier: Modifier = Modifier) {
  val index = options.indexOfFirst { it.first == value }.coerceAtLeast(0)
  BoxWithConstraints(modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(14.dp)).background(P.bg2).padding(4.dp)) {
    val w = maxWidth / options.size
    val x by animateDpAsState(w * index, spring(0.78f, 520f), label = "seg")
    Box(Modifier.offset(x = x).width(w).height(38.dp).clip(RoundedCornerShape(11.dp)).background(P.bg3))
    Row(Modifier.fillMaxWidth()) {
      options.forEach { (v, label) ->
        val on = v == value
        val c by animateColorAsState(if (on) P.ink else P.ink3, tween(200), label = "seg-c")
        Box(Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(11.dp)).press(scaleTo = 0.97f) { onChange(v) }, contentAlignment = Alignment.Center) {
          Text(label, style = ts(14.sp, if (on) 620 else 520, c), maxLines = 1)
        }
      }
    }
  }
}

@Composable
fun Switch(checked: Boolean, onChange: (Boolean) -> Unit) {
  val x by animateDpAsState(if (checked) 22.dp else 0.dp, spring(0.62f, 600f), label = "switch")
  val track by animateColorAsState(if (checked) P.accent else P.bg3, tween(200), label = "track")
  val knob by animateColorAsState(if (checked) P.accentInk else P.ink3, tween(200), label = "knob")
  val view = LocalView.current
  Box(
      Modifier.width(52.dp).height(30.dp).clip(CircleShape).background(track).clickable(remember { MutableInteractionSource() }, null, role = Role.Switch) {
        Haptic.tick(view)
        onChange(!checked)
      }.padding(4.dp)
  ) {
    Box(Modifier.offset(x = x).size(22.dp).clip(CircleShape).background(knob))
  }
}

@Composable
fun ToggleRow(title: String, sub: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
  Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
      Text(title, style = ts(15.5.sp, 560))
      if (sub != null) Text(sub, style = Type.small, modifier = Modifier.padding(top = 3.dp))
    }
    Spacer(Modifier.width(14.dp))
    Switch(checked, onChange)
  }
}

// Fields

@Composable
fun Field(label: String? = null, help: String? = null, error: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
  Column(modifier.fillMaxWidth().padding(top = 18.dp)) {
    if (label != null) Text(label, style = Type.label, modifier = Modifier.padding(bottom = 8.dp))
    content()
    AnimatedContent(error ?: help, label = "help") { t ->
      if (t != null) Text(t, style = Type.small.copy(color = if (error != null) P.late else P.ink3), modifier = Modifier.padding(top = 7.dp))
    }
  }
}

@Composable
fun Input(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    keyboard: KeyboardType = KeyboardType.Text,
    caps: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    single: Boolean = true,
    minLines: Int = 1,
    invalid: Boolean = false,
    password: Boolean = false,
    autoFocus: Boolean = false,
    style: TextStyle = ts(16.sp, 480),
    leading: (@Composable () -> Unit)? = null,
    ime: ImeAction = ImeAction.Done,
    onDone: (() -> Unit)? = null,
) {
  val source = remember { MutableInteractionSource() }
  val focused by source.collectIsFocusedAsState()
  val line by animateColorAsState(if (invalid) P.late else if (focused) P.accent.copy(alpha = 0.7f) else P.line2, tween(180), label = "input-line")
  val focus = remember { FocusRequester() }
  if (autoFocus) LaunchedEffect(Unit) {
    delay(260)
    runCatching { focus.requestFocus() }
  }
  BasicTextField(
      value = value,
      onValueChange = onChange,
      modifier = modifier.fillMaxWidth().focusRequester(focus),
      textStyle = style,
      singleLine = single,
      minLines = minLines,
      cursorBrush = SolidColor(P.accent),
      interactionSource = source,
      visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
      keyboardOptions = KeyboardOptions(capitalization = caps, keyboardType = if (password) KeyboardType.Password else keyboard, imeAction = ime, autoCorrectEnabled = keyboard == KeyboardType.Text && !password),
      keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }, onSearch = { onDone?.invoke() }),
      decorationBox = { inner ->
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp)).background(P.bg2).border(1.dp, line, RoundedCornerShape(14.dp)).padding(horizontal = 15.dp, vertical = 14.dp),
            verticalAlignment = if (single) Alignment.CenterVertically else Alignment.Top,
        ) {
          if (leading != null) {
            leading()
            Spacer(Modifier.width(10.dp))
          }
          Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, style = style.copy(color = P.ink4), maxLines = if (single) 1 else 4)
            inner()
          }
        }
      },
  )
}

/** Rupees: holds what's typed so "1500." can be mid-edit, and tidies it to "1,500" on Done. */
@Composable
fun MoneyInput(text: String, onText: (String) -> Unit, placeholder: String = "0", autoFocus: Boolean = false) {
  Input(
      value = text,
      onChange = { onText(it.replace(Regex("[^\\d.,kKlLcCrR]"), "").take(16)) },
      placeholder = placeholder,
      keyboard = KeyboardType.Decimal,
      autoFocus = autoFocus,
      style = ts(24.sp, 620, tracking = (-0.02).sp, num = true),
      leading = { Text("₹", style = ts(20.sp, 520, P.ink3)) },
      onDone = { Money.parse(text)?.let { onText(Money.digits(it)) } },
  )
}

fun moneyText(p: Paise?) = if (p == null) "" else Money.digits(p)

/** A date, shown the way people say it; tapping opens the calendar picker. */
@Composable
fun DateInput(value: String, onPick: () -> Unit, invalid: Boolean = false, today: String? = null) {
  Row(
      Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp)).background(P.bg2).border(1.dp, if (invalid) P.late else P.line2, RoundedCornerShape(14.dp))
          .press(scaleTo = 0.985f, onClick = onPick).padding(horizontal = 15.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(painterResource(R.drawable.lu_calendar_days), null, Modifier.size(18.dp), tint = P.ink3)
    Spacer(Modifier.width(10.dp))
    Text(if (Dates.isValid(value)) Dates.longDate(value) + (if (today != null && Dates.y(value) != Dates.y(today)) " ${Dates.y(value)}" else "") else "Pick a date", style = ts(16.sp, 500, if (Dates.isValid(value)) P.ink else P.ink4))
  }
}

// Rows and groups

@Composable
fun NavRow(title: String, icon: Int? = null, value: String? = null, chevron: Boolean = true, danger: Boolean = false, sub: String? = null, onClick: () -> Unit) {
  Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).press(scaleTo = 0.985f, onClick = onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
    if (icon != null) {
      Icon(painterResource(icon), null, Modifier.size(20.dp), tint = if (danger) P.late else P.ink3)
      Spacer(Modifier.width(14.dp))
    }
    Column(Modifier.weight(1f)) {
      Text(title, style = ts(15.5.sp, 540, if (danger) P.late else P.ink))
      if (sub != null) Text(sub, style = Type.small, modifier = Modifier.padding(top = 2.dp))
    }
    if (value != null) Text(value, style = ts(14.sp, 500, P.ink3), modifier = Modifier.padding(start = 10.dp))
    if (chevron) Icon(painterResource(R.drawable.lu_chevron_right), null, Modifier.padding(start = 6.dp).size(18.dp), tint = P.ink4)
  }
}

@Composable
fun Hairline(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(P.line))

@Composable
fun GroupTitle(text: String, modifier: Modifier = Modifier) = Text(text, style = ts(13.5.sp, 600, P.ink3), modifier = modifier.padding(top = 28.dp, bottom = 6.dp))

/** A card-like block of rows, separated by hairlines. */
@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
  Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(P.bg1).border(1.dp, P.line, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp), content = content)
}

/** Shows children with a short rise and fade, staggered by index, the first time they appear. */
@Composable
fun Modifier.rise(index: Int, enabled: Boolean = true): Modifier {
  if (!enabled) return this
  val a = remember { Animatable(0f) }
  LaunchedEffect(Unit) {
    delay(minOf(index, 12) * 32L)
    a.animateTo(1f, tween(420, easing = EaseOut))
  }
  return graphicsLayer {
    alpha = a.value
    translationY = (1f - a.value) * 14.dp.toPx()
  }
}

val ScreenPad = PaddingValues(horizontal = 20.dp)

@Composable
fun Empty(title: String, body: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
  Column(modifier.fillMaxWidth().padding(top = 36.dp, bottom = 12.dp)) {
    Text(title, style = ts(22.sp, 640, tracking = (-0.02).sp, line = 28.sp))
    Text(body, style = Type.body, modifier = Modifier.padding(top = 10.dp).widthIn(max = 460.dp))
    if (action != null) {
      Spacer(Modifier.height(22.dp))
      action()
    }
  }
}

@Composable
fun Dot(color: Color, size: Dp = 6.dp) = Box(Modifier.size(size).clip(CircleShape).background(color))

@Composable
fun Pop(visible: Boolean, content: @Composable () -> Unit) {
  val s by animateFloatAsState(if (visible) 1f else 0f, spring(0.5f, Spring.StiffnessMedium), label = "pop")
  if (s > 0.01f) Box(Modifier.scale(s)) { content() }
}
