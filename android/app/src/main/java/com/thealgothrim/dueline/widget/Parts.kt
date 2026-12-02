package com.thealgothrim.dueline.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.thealgothrim.dueline.MainActivity
import com.thealgothrim.dueline.R
import com.thealgothrim.dueline.core.Dates
import com.thealgothrim.dueline.core.IsoDate
import com.thealgothrim.dueline.core.Item
import com.thealgothrim.dueline.core.ItemState
import com.thealgothrim.dueline.core.Mark
import com.thealgothrim.dueline.core.Marks
import com.thealgothrim.dueline.core.Money
import com.thealgothrim.dueline.core.Obligation
import com.thealgothrim.dueline.core.Presets
import com.thealgothrim.dueline.core.Timeline
import com.thealgothrim.dueline.data.Quick
import com.thealgothrim.dueline.remind.NoticeActionReceiver
import com.thealgothrim.dueline.ui.Glyphs
import com.thealgothrim.dueline.ui.P
import com.thealgothrim.dueline.ui.Tone
import com.thealgothrim.dueline.ui.toneFor

internal fun cp(c: Color) = ColorProvider(c)

/** Opens the app at a place: an item, the pay sheet, the calendar on a day, a payee. */
internal fun openApp(context: Context, op: String? = null, item: String? = null, payee: String? = null, date: IsoDate? = null): Action {
  val i =
      Intent(context, MainActivity::class.java)
          .setAction(Intent.ACTION_VIEW)
          // A distinct data URI per target keeps Android from merging the PendingIntents.
          .setData(Uri.parse("dueline://w/${op ?: "open"}/${item ?: payee ?: date ?: ""}"))
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
  op?.let { i.putExtra(MainActivity.EXTRA_DO, it) }
  item?.let { i.putExtra(MainActivity.EXTRA_ITEM, it) }
  payee?.let { i.putExtra(MainActivity.EXTRA_PAYEE, it) }
  date?.let { i.putExtra(MainActivity.EXTRA_DATE, it) }
  return actionStartActivity(i)
}

@Composable
internal fun T(
    text: String,
    size: TextUnit = 13.sp,
    color: Color = P.ink,
    weight: FontWeight = FontWeight.Normal,
    modifier: GlanceModifier = GlanceModifier,
    maxLines: Int = 1,
    align: TextAlign? = null,
) = Text(text, modifier, TextStyle(color = cp(color), fontSize = size, fontWeight = weight, textAlign = align), maxLines)

@Composable
internal fun Frame(modifier: GlanceModifier = GlanceModifier, pad: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
  Column(
      modifier = GlanceModifier.fillMaxSize().cornerRadius(26.dp).background(ImageProvider(R.drawable.widget_bg)).padding(pad).then(modifier),
      content = content,
  )
}

@Composable
internal fun Glyph(ob: Obligation, tone: Tone, size: Dp = 34.dp, done: Boolean = false) {
  val mark = Marks.of(ob)
  Box(GlanceModifier.size(size).cornerRadius(size * 0.33f).background(cp(tone.soft)), contentAlignment = Alignment.Center) {
    val res = if (done) R.drawable.lu_check else Glyphs.of(mark, ob.category)
    if (res != null) {
      Image(ImageProvider(res), null, GlanceModifier.size(size * 0.5f), colorFilter = ColorFilter.tint(cp(tone.color)))
    } else {
      val letter = (mark as Mark.Letter).letter
      T(letter, (size.value * if (letter.length > 1) 0.34f else 0.42f).sp, tone.color, FontWeight.Bold)
    }
  }
}

@Composable
internal fun ItemGlyph(item: Item, size: Dp = 34.dp) = Glyph(item.ob, toneFor(item), size, Timeline.confirmedPaid(item))

@Composable
internal fun Logo(size: Dp = 18.dp) = Image(ImageProvider(R.drawable.ic_mark), "Dueline", GlanceModifier.size(size))

@Composable
internal fun Pill(text: String, action: Action, bg: Color, fg: Color, modifier: GlanceModifier = GlanceModifier, h: Dp = 36.dp) {
  Box(
      GlanceModifier.height(h).cornerRadius(h / 2).background(cp(bg)).padding(horizontal = 16.dp).clickable(action).then(modifier),
      contentAlignment = Alignment.Center,
  ) {
    T(text, 13.sp, fg, FontWeight.Medium)
  }
}

@Composable
internal fun RoundButton(icon: Int, label: String, action: Action, bg: Color = P.bg2, fg: Color = P.ink2, size: Dp = 32.dp) {
  Box(GlanceModifier.size(size).cornerRadius(size / 2).background(cp(bg)).clickable(action), contentAlignment = Alignment.Center) {
    Image(ImageProvider(icon), label, GlanceModifier.size(size * 0.5f), colorFilter = ColorFilter.tint(cp(fg)))
  }
}

@Composable
internal fun PaidButton(item: Item, size: Dp = 32.dp) =
    RoundButton(R.drawable.lu_check, "Mark ${item.ob.title} paid", actionRunCallback<PaidAction>(actionParametersOf(KEY to item.key)), size = size)

/** "Due today · UPI to Rahul", "3 days late", "Thu 5 Dec". */
internal fun meta(item: Item, today: IsoDate, withRoute: Boolean = true): Pair<String, Color> {
  val route = if (withRoute) " · ${Presets.routeText(item.ob)}" else ""
  return when (item.state) {
    ItemState.OVERDUE -> Dates.relative(item.daysLeft) to P.late
    ItemState.TODAY -> "Due today$route" to P.accent
    ItemState.SOON, ItemState.UPCOMING -> (if (item.daysLeft == 1) "Tomorrow" else when2(item.due, today)) + route to P.ink3
    ItemState.AUTO -> (if (item.daysLeft == 0) "Today" else if (item.daysLeft == 1) "Tomorrow" else when2(item.due, today)) + " · AutoPay" to P.auto
    ItemState.CONFIRM -> "Did it go through?" to P.auto
    ItemState.PAID -> "Paid" to P.paid
    ItemState.AUTOPAID -> (if (item.assumed) "AutoPay, not confirmed" else "AutoPay went through") to P.paid
    ItemState.SKIPPED -> "Skipped" to P.ink3
  }
}

private fun when2(date: IsoDate, today: IsoDate) =
    if (Dates.diffDays(today, date) < 7) "${Dates.dayName(Dates.weekday(date))} ${Dates.d(date)}" else Dates.mediumDate(date, today)

internal fun amountText(item: Item) =
    when {
      item.amount == null -> "Amount?"
      item.estimate -> "~" + Money.inr(item.amount)
      else -> Money.inr(item.amount)
    }

internal fun plural(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"

val KEY = ActionParameters.Key<String>("key")

private suspend fun quick(context: Context, parameters: ActionParameters, op: Quick.Op) {
  val key = parameters[KEY] ?: return
  Quick.run(context, key, op)?.let { NoticeActionReceiver.confirm(context, it) }
  Widgets.updateAll(context)
}

class PaidAction : ActionCallback {
  override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) = quick(context, parameters, Quick.Op.PAID)
}

class AutoYesAction : ActionCallback {
  override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) = quick(context, parameters, Quick.Op.AUTOPAID)
}

class AutoNoAction : ActionCallback {
  override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) = quick(context, parameters, Quick.Op.FAILED)
}
