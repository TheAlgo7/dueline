package com.thealgothrim.dueline.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thealgothrim.dueline.R
import com.thealgothrim.dueline.core.ItemState
import com.thealgothrim.dueline.core.Timeline
import com.thealgothrim.dueline.data.AppState
import com.thealgothrim.dueline.data.Store
import com.thealgothrim.dueline.ui.sheets.AccountSheet
import com.thealgothrim.dueline.ui.sheets.DeleteSheet
import com.thealgothrim.dueline.ui.sheets.HistorySheet
import com.thealgothrim.dueline.ui.sheets.ImportSheet
import com.thealgothrim.dueline.ui.sheets.ItemSheet
import com.thealgothrim.dueline.ui.sheets.ObligationSheet
import com.thealgothrim.dueline.ui.sheets.PaidSheet
import com.thealgothrim.dueline.ui.sheets.PayeeSheet
import com.thealgothrim.dueline.ui.sheets.PaySheet
import com.thealgothrim.dueline.ui.sheets.SearchSheet

@Composable
fun DuelineRoot() {
  val s by Store.state.collectAsState()
  DuelineTheme {
    Box(Modifier.fillMaxSize().background(P.bg)) {
      when {
        !s.authReady -> {}
        s.account == null -> WelcomeScreen()
        else -> Main(s)
      }
      if (s.authReady) {
        SheetHost { entry ->
          androidx.compose.runtime.CompositionLocalProvider(LocalSheet provides entry) { SheetFor(s, entry.spec) }
        }
      }
      ToastHost(lift = s.account != null && Nav.sheets.none { it.open })
    }
  }
}

@Composable
private fun SheetFor(s: AppState, spec: Sheet) {
  when (spec) {
    is Sheet.Item -> ItemSheet(s, spec)
    is Sheet.Pay -> PaySheet(s, spec)
    is Sheet.Paid -> PaidSheet(s, spec)
    is Sheet.Add -> ObligationSheet(s, spec, null)
    is Sheet.Edit -> ObligationSheet(s, null, spec)
    is Sheet.Payee -> PayeeSheet(s, spec)
    Sheet.Search -> SearchSheet(s)
    Sheet.History -> HistorySheet(s)
    is Sheet.Import -> ImportSheet(spec)
    is Sheet.Account -> AccountSheet(s, spec)
    Sheet.Delete -> DeleteSheet(s)
  }
}

@Composable
private fun Main(s: AppState) {
  val backdrop = rememberBackdrop()
  val today = rememberToday(s.book.tz)
  val w = remember(today) { Timeline.dueWindow(today, 3) }
  val near = rememberItems(s.book, today, w.from, w.to)
  val urgent = near.count { (it.state == ItemState.OVERDUE || it.state == ItemState.TODAY) && it.ob.active }

  BackHandler(enabled = Nav.tab != Tab.DUE && Nav.sheets.none { it.open }) { Nav.go(Tab.DUE) }

  Box(Modifier.fillMaxSize()) {
    Box(Modifier.fillMaxSize().background(P.bg).backdropSource(backdrop)) {
      AnimatedContent(
          Nav.tab,
          transitionSpec = {
            val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
            (fadeIn(tween(220, 60)) + androidx.compose.animation.slideInHorizontally(tween(320, easing = EaseOut)) { it * dir / 14 }) togetherWith
                (fadeOut(tween(120)) + androidx.compose.animation.slideOutHorizontally(tween(200, easing = EaseIn)) { -it * dir / 18 })
          },
          label = "tab",
      ) { tab ->
        when (tab) {
          Tab.DUE -> DueScreen(s)
          Tab.CALENDAR -> CalendarScreen(s)
          Tab.PAYEES -> PayeesScreen(s)
          Tab.YOU -> YouScreen(s)
        }
      }
    }
    // Content scrolls under the status bar; this keeps the clock and icons readable over it.
    Box(
        Modifier.align(Alignment.TopCenter).fillMaxWidth()
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(0f to P.bg, 0.65f to P.bg.copy(alpha = 0.82f), 1f to P.bg.copy(alpha = 0f)))
            .windowInsetsPadding(WindowInsets.statusBars)
            .height(18.dp)
    )
    Row(
        Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Dock(backdrop, urgent)
      Spacer(Modifier.width(10.dp))
      AddButton()
    }
  }
}

/**
 * The dock from WearWise, Go, Vandana and the web Dueline: a glass pill of icon tabs, sized to
 * its contents, where the current tab opens into a marigold pill with its name.
 */
@Composable
private fun Dock(backdrop: Backdrop, badge: Int) {
  Glass(backdrop, corner = 999.dp) {
    Row(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
      for (tab in Tab.entries) DockItem(tab, Nav.tab == tab, if (tab == Tab.DUE) badge else 0) { Nav.go(tab) }
    }
  }
}

@Composable
private fun DockItem(tab: Tab, selected: Boolean, badge: Int, onClick: () -> Unit) {
  val fill by animateColorAsState(if (selected) P.accent else Color.Transparent, tween(220, easing = EaseOut), label = "dock fill")
  val tint by animateColorAsState(if (selected) P.accentInk else P.ink2, tween(200), label = "dock tint")
  Row(
      Modifier.height(48.dp).defaultMinSize(minWidth = 48.dp).clip(CircleShape).background(fill)
          .press(scaleTo = 0.92f, role = Role.Tab, onClick = onClick)
          .semantics {
            this.selected = selected
            contentDescription = tab.label + if (badge > 0) ", $badge need you" else ""
          }
          .padding(horizontal = 13.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
  ) {
    Box {
      Icon(painterResource(tab.icon), null, Modifier.size(21.dp), tint = tint)
      androidx.compose.animation.AnimatedVisibility(badge > 0 && !selected, Modifier.align(Alignment.TopEnd).offset(5.dp, (-3).dp), enter = scaleIn(), exit = scaleOut()) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(P.bg1).padding(1.5.dp).clip(CircleShape).background(P.late))
      }
    }
    AnimatedVisibility(
        selected,
        enter = expandHorizontally(tween(240, 40, EaseOut), expandFrom = Alignment.Start) + fadeIn(tween(160, 60)),
        exit = shrinkHorizontally(tween(200, easing = EaseOut), shrinkTowards = Alignment.Start) + fadeOut(tween(120)),
    ) {
      Text(tab.label, style = ts(14.sp, 640, P.accentInk), maxLines = 1, modifier = Modifier.padding(start = 8.dp))
    }
  }
}

/** The one marigold thing on screen: add a payment. */
@Composable
private fun AddButton() {
  Box(
      Modifier.size(60.dp)
          .dropShadow(CircleShape, Shadow(radius = 24.dp, color = P.accent.copy(alpha = 0.28f), spread = (-6).dp, offset = DpOffset(0.dp, 8.dp)))
          .clip(CircleShape)
          .background(P.accent)
          .press(scaleTo = 0.9f) { Nav.open(Sheet.Add()) }
          .semantics { contentDescription = "Add a payment" },
      contentAlignment = Alignment.Center,
  ) {
    Icon(painterResource(R.drawable.lu_plus), null, Modifier.size(26.dp).graphicsLayer { }, tint = P.accentInk)
  }
}
