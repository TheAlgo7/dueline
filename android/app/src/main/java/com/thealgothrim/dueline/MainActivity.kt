package com.thealgothrim.dueline

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.thealgothrim.dueline.data.Store
import com.thealgothrim.dueline.ui.DuelineRoot
import com.thealgothrim.dueline.ui.Nav
import com.thealgothrim.dueline.ui.Sheet
import com.thealgothrim.dueline.ui.Tab

class MainActivity : ComponentActivity() {
  companion object {
    const val EXTRA_ITEM = "item"
    const val EXTRA_DO = "do"
    const val EXTRA_PAYEE = "payee"
    const val EXTRA_DATE = "date"
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    installSplashScreen().setKeepOnScreenCondition { !Store.state.value.authReady }
    enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
    super.onCreate(savedInstanceState)
    Store.start(this)
    if (savedInstanceState == null) handle(intent)
    setContent { DuelineRoot() }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    handle(intent)
  }

  /** Widgets, notifications and launcher shortcuts all arrive here with an op and a target. */
  private fun handle(intent: Intent?) {
    intent ?: return
    val op = intent.getStringExtra(EXTRA_DO)
    val item = intent.getStringExtra(EXTRA_ITEM)
    val payee = intent.getStringExtra(EXTRA_PAYEE)
    val date = intent.getStringExtra(EXTRA_DATE)
    if (op == null && item == null) return
    Nav.closeAll()
    when (op) {
      "pay" -> if (item != null) Nav.open(Sheet.Pay(key = item))
      "paid" -> if (item != null) Nav.open(Sheet.Paid(item))
      "add" -> Nav.open(Sheet.Add(due = date))
      "search" -> Nav.open(Sheet.Search)
      "calendar" -> {
        Nav.tab = Tab.CALENDAR
        if (date != null) Nav.calendarDate = date
      }
      "payees" -> Nav.tab = Tab.PAYEES
      "payee-new" -> Nav.open(Sheet.Payee())
      "payee" -> if (payee != null) Nav.open(Sheet.Payee(payee))
      "pay-payee" -> if (payee != null) Nav.open(Sheet.Pay(payeeId = payee))
      else -> if (item != null) Nav.open(Sheet.Item(item))
    }
    // Consumed, so coming back from the UPI app or rotating never replays it.
    intent.removeExtra(EXTRA_DO)
    intent.removeExtra(EXTRA_ITEM)
  }
}
