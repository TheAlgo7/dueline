package com.thealgothrim.dueline.data

import android.content.Context
import com.google.firebase.firestore.Source
import com.thealgothrim.dueline.core.Dates
import com.thealgothrim.dueline.core.Item
import com.thealgothrim.dueline.core.Money
import com.thealgothrim.dueline.core.Occurrence
import com.thealgothrim.dueline.core.Presets
import com.thealgothrim.dueline.core.Timeline
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * One-tap answers from outside the app (a notification button, a widget): the same writes the app
 * makes, run from the mirror so they work in a cold process with no network.
 */
object Quick {
  enum class Op { PAID, AUTOPAID, FAILED, SNOOZE }

  data class Done(val item: Item, val prev: Occurrence?, val text: String)

  suspend fun run(context: Context, key: String, op: Op): Done? {
    Store.start(context)
    if (Store.auth.currentUser == null) return null
    val book = Mirror.read(context)?.book ?: Store.book()
    val today = Dates.todayIn(book.tz)
    val item = Timeline.itemFor(key, book.obligations, book.occs, today, book.check) ?: return null
    val task =
        when (op) {
          Op.PAID -> Actions.markPaid(item, item.amount, today, via = Presets.viaFor(item.ob.method))
          Op.AUTOPAID -> Actions.confirmAutopay(item, true)
          Op.FAILED -> Actions.confirmAutopay(item, false)
          Op.SNOOZE -> Actions.snoozeCycle(item, Dates.addDays(today, 1))
        }
    // The local cache takes the write at once; waiting briefly lets the listeners refresh the mirror
    // before the widgets redraw.
    withTimeoutOrNull(4000) { runCatching { task.await() } }
    refreshMirror(context, item)
    val text =
        when (op) {
          Op.PAID -> "${item.ob.title} marked paid" + (item.amount?.let { " · ${Money.inr(it)}" } ?: "")
          Op.AUTOPAID -> "${item.ob.title} went through"
          Op.FAILED -> "${item.ob.title} now needs you"
          Op.SNOOZE -> "${item.ob.title}: quiet until tomorrow"
        }
    return Done(item, item.occ, text)
  }

  suspend fun undo(context: Context, key: String, prev: Occurrence?) {
    Store.start(context)
    if (Store.auth.currentUser == null) return
    val book = Mirror.read(context)?.book ?: Store.book()
    val item = Timeline.itemFor(key, book.obligations, book.occs, Dates.todayIn(book.tz), book.check) ?: return
    Actions.restoreOcc(item, prev)
    refreshMirror(context, item)
  }

  /**
   * Puts the cycle's new state into the mirror straight from Firestore's local cache, so a widget
   * redrawn a moment later already shows it, even if the app's listeners are not running.
   */
  private suspend fun refreshMirror(context: Context, item: Item) {
    val snap = Mirror.read(context) ?: return
    val id = Timeline.occId(item.ob.id, item.originalDue)
    val doc =
        runCatching { Store.db.collection("users").document(snap.uid).collection("occurrences").document(id).get(Source.CACHE).await() }
            .getOrNull() ?: return
    val occs = snap.book.occs.toMutableMap()
    val occ = doc.data?.let { Codec.occurrence(id, it) }
    if (occ == null) occs.remove(id) else occs[id] = occ
    Mirror.write(context, snap.uid, snap.book.copy(occs = occs))
  }
}
