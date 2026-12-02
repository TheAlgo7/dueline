package com.thealgothrim.dueline.widget

import android.content.Context
import com.thealgothrim.dueline.core.Dates
import com.thealgothrim.dueline.core.IsoDate
import com.thealgothrim.dueline.core.Item
import com.thealgothrim.dueline.core.ItemState
import com.thealgothrim.dueline.core.Payee
import com.thealgothrim.dueline.core.Timeline
import com.thealgothrim.dueline.data.Book
import com.thealgothrim.dueline.data.Mirror

/** What every widget draws from: the mirror, with "today" worked out fresh at draw time. */
data class Model(
    val signedIn: Boolean,
    val today: IsoDate,
    /** Overdue through the next 30 days, in the Due screen's order. */
    val items: List<Item>,
    val summary: Timeline.Summary,
    val payees: List<Payee>,
    val book: Book,
) {
  val needs get() = items.filter { Timeline.needsYou(it.state) }

  val weekNeeds get() = needs.filter { it.daysLeft <= 7 }

  val next get() = needs.firstOrNull()

  val confirm get() = items.filter { it.state == ItemState.CONFIRM }

  val autos get() = items.filter { it.state == ItemState.AUTO && it.daysLeft <= 14 }

  fun onDay(date: IsoDate) = items.filter { it.due == date && (Timeline.needsYou(it.state) || it.state == ItemState.AUTO || Timeline.isDone(it.state)) }

  companion object {
    fun load(context: Context): Model {
      val snap = Mirror.read(context) ?: return of(Book(), false)
      return of(snap.book, true)
    }

    fun of(book: Book, signedIn: Boolean): Model {
      val today = book.today()
      val w = Timeline.dueWindow(today, 30)
      val items = Timeline.build(book.obligations, book.occs, Timeline.Options(today, w.from, w.to, book.check)).sortedWith(Timeline.ITEM_ORDER)
      return Model(signedIn, today, items, Timeline.summarize(items, today, book.profile.payday), book.payees, book)
    }

    fun dayLabel(date: IsoDate, today: IsoDate): String =
        when (Dates.diffDays(today, date)) {
          0 -> "Today"
          1 -> "Tmrw"
          else -> Dates.dayName(Dates.weekday(date))
        }
  }
}
