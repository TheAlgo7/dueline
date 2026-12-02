package com.thealgothrim.dueline.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.thealgothrim.dueline.core.Category
import com.thealgothrim.dueline.core.Importer
import com.thealgothrim.dueline.core.IsoDate
import com.thealgothrim.dueline.core.Paise

enum class Tab(val label: String, val icon: Int) {
  DUE("Due", com.thealgothrim.dueline.R.drawable.lu_list_checks),
  CALENDAR("Calendar", com.thealgothrim.dueline.R.drawable.lu_calendar_days),
  PAYEES("Payees", com.thealgothrim.dueline.R.drawable.lu_users),
  YOU("You", com.thealgothrim.dueline.R.drawable.lu_circle_user_round),
}

/** Everything that opens over the app, as the web app's sheet specs. */
sealed interface Sheet {
  data class Item(val key: String) : Sheet

  data class Pay(val key: String? = null, val payeeId: String? = null) : Sheet

  data class Paid(val key: String, val amount: Paise? = null, val via: String? = null) : Sheet

  data class Add(val category: Category? = null, val payeeId: String? = null, val due: IsoDate? = null) : Sheet

  data class Edit(val obligationId: String) : Sheet

  data class Payee(val id: String? = null) : Sheet

  data object Search : Sheet

  data object History : Sheet

  data class Import(val plan: Importer.Plan) : Sheet

  data class Account(val create: Boolean = false, val email: Boolean = false) : Sheet

  data object Delete : Sheet
}

class SheetEntry(val id: Long, val spec: Sheet) {
  /** False once it starts leaving; the host removes it when the exit finishes. */
  var open by mutableStateOf(true)
}

/** The app's navigation: one tab, a stack of sheets. Plain state, so deep links can drive it. */
object Nav {
  var tab by mutableStateOf(Tab.DUE)
  /** A day the calendar should show (from a widget or a deep link). */
  var calendarDate by mutableStateOf<IsoDate?>(null)
  /** Asks the Due list to scroll back to the top (tapping the current tab). */
  var scrollTopTick by mutableStateOf(0)

  val sheets = mutableStateListOf<SheetEntry>()
  private var nextId = 1L

  fun open(spec: Sheet) {
    sheets.add(SheetEntry(nextId++, spec))
  }

  /** Swaps the top sheet for another, e.g. Pay becoming Mark paid. */
  fun replace(spec: Sheet) {
    val top = sheets.lastOrNull { it.open }
    if (top != null) sheets.remove(top)
    open(spec)
  }

  fun close(entry: SheetEntry) {
    entry.open = false
  }

  fun closeTop() {
    sheets.lastOrNull { it.open }?.let { close(it) }
  }

  fun closeAll() = sheets.forEach { it.open = false }

  internal fun remove(entry: SheetEntry) {
    sheets.remove(entry)
  }

  fun go(t: Tab) {
    if (tab == t) scrollTopTick++ else tab = t
  }
}
