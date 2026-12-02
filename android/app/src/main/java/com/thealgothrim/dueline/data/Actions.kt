package com.thealgothrim.dueline.data

import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.DocumentReference
import com.thealgothrim.dueline.core.Category
import com.thealgothrim.dueline.core.Dates
import com.thealgothrim.dueline.core.Freq
import com.thealgothrim.dueline.core.Handling
import com.thealgothrim.dueline.core.Importer
import com.thealgothrim.dueline.core.Item
import com.thealgothrim.dueline.core.Method
import com.thealgothrim.dueline.core.AmountType
import com.thealgothrim.dueline.core.Obligation
import com.thealgothrim.dueline.core.OccStatus
import com.thealgothrim.dueline.core.Occurrence
import com.thealgothrim.dueline.core.Paise
import com.thealgothrim.dueline.core.Payee
import com.thealgothrim.dueline.core.Profile
import com.thealgothrim.dueline.core.Recurrence
import com.thealgothrim.dueline.core.Timeline
import java.security.SecureRandom
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.tasks.await

enum class Tone { DEFAULT, PAID, LATE }

data class Toast(val text: String, val tone: Tone = Tone.DEFAULT, val undo: (() -> Unit)? = null, val ms: Long = 4200)

object Toasts {
  private val _flow = MutableSharedFlow<Toast>(extraBufferCapacity = 8)
  val flow = _flow.asSharedFlow()

  fun show(text: String, tone: Tone = Tone.DEFAULT, ms: Long = 4200, undo: (() -> Unit)? = null) {
    _flow.tryEmit(Toast(text, tone, undo, ms))
  }
}

/**
 * Every write the app makes, as src/lib/actions.ts. Writes are not awaited by the UI: Firestore
 * applies them to the on-phone cache at once (the listeners redraw immediately) and syncs when it
 * can, so marking something paid with no signal still works. Failures surface as toasts.
 */
object Actions {
  private val rng = SecureRandom()
  private const val ALPHABET = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"

  /** 20 random characters, like Firestore's own ids. */
  fun newId(): String = buildString { repeat(20) { append(ALPHABET[rng.nextInt(ALPHABET.length)]) } }

  private fun userDoc(): DocumentReference = Store.db.collection("users").document(Store.uid())

  private fun background(task: Task<*>, what: String) {
    task.addOnFailureListener {
      Log.e("Dueline", "write failed: $what", it)
      Toasts.show("Couldn't save: $what. Try again.", Tone.LATE)
    }
  }

  private fun event(action: String, data: Map<String, Any?> = emptyMap()) {
    background(userDoc().collection("events").add(mapOf("at" to System.currentTimeMillis(), "action" to action) + data), "history")
  }

  fun today(): String = Store.book().today()

  // Obligations

  fun saveObligation(input: Obligation, prev: Obligation?): String {
    val id = prev?.id ?: newId()
    val now = System.currentTimeMillis()
    val data = input.copy(id = id, createdAt = prev?.createdAt ?: now, updatedAt = now)
    background(userDoc().collection("obligations").document(id).set(Codec.obligationMap(data)), "payment")
    event(if (prev != null) "edited" else "created", mapOf("ob" to id, "title" to input.title))
    return id
  }

  fun setActive(ob: Obligation, active: Boolean) {
    background(
        userDoc().collection("obligations").document(ob.id).set(Codec.obligationMap(ob.copy(active = active, updatedAt = System.currentTimeMillis()))),
        "payment",
    )
    event(if (active) "resumed" else "stopped", mapOf("ob" to ob.id, "title" to ob.title))
  }

  /** Removes the obligation and every cycle record under it. */
  fun deleteObligation(ob: Obligation) {
    val batch = Store.db.batch()
    batch.delete(userDoc().collection("obligations").document(ob.id))
    for (occ in Store.book().occs.values) if (occ.obligationId == ob.id) batch.delete(userDoc().collection("occurrences").document(occ.id))
    background(batch.commit(), "delete")
    event("deleted", mapOf("ob" to ob.id, "title" to ob.title))
  }

  // Cycles

  private fun writeOcc(item: Item, patch: (Occurrence) -> Occurrence): Task<Void> {
    val id = Timeline.occId(item.ob.id, item.originalDue)
    val prev = Store.book().occs[id] ?: Occurrence(id, item.ob.id, item.originalDue)
    val next = patch(prev).copy(id = id, obligationId = item.ob.id, due = item.originalDue, updatedAt = System.currentTimeMillis())
    return userDoc().collection("occurrences").document(id).set(Codec.occurrenceMap(next)).also { background(it, "payment") }
  }

  /** Puts a cycle back exactly as it was (Undo). */
  fun restoreOcc(item: Item, prev: Occurrence?) {
    val ref = userDoc().collection("occurrences").document(Timeline.occId(item.ob.id, item.originalDue))
    if (prev == null) background(ref.delete(), "undo") else background(ref.set(Codec.occurrenceMap(prev.copy(updatedAt = System.currentTimeMillis()))), "undo")
    event("undone", mapOf("occ" to item.key, "title" to item.ob.title))
  }

  fun markPaid(item: Item, amount: Paise?, on: String, ref: String = "", via: String = ""): Task<Void> {
    event("paid", mapOf("occ" to item.key, "title" to item.ob.title, "amount" to amount, "ref" to ref.trim()))
    return writeOcc(item) {
      it.copy(status = OccStatus.PAID, paidOn = on, paidAmount = amount, ref = ref.trim().take(80), via = via.take(40), title = item.ob.title, snoozeUntil = null)
    }
  }

  fun confirmAutopay(item: Item, ok: Boolean): Task<Void> {
    event(if (ok) "autopaid" else "autopay-failed", mapOf("occ" to item.key, "title" to item.ob.title))
    return writeOcc(item) {
      if (ok) it.copy(status = OccStatus.AUTOPAID, paidOn = item.due, paidAmount = item.amount, title = item.ob.title)
      else it.copy(status = OccStatus.FAILED, title = item.ob.title)
    }
  }

  /** Back to unpaid, keeping any amount or date change made to the cycle. */
  fun unsettle(item: Item) {
    writeOcc(item) { it.copy(status = null, paidOn = null, paidAmount = null, ref = "", via = "") }
    event("unsettled", mapOf("occ" to item.key, "title" to item.ob.title))
  }

  fun skipCycle(item: Item) {
    writeOcc(item) { it.copy(status = OccStatus.SKIPPED, title = item.ob.title) }
    event("skipped", mapOf("occ" to item.key, "title" to item.ob.title))
  }

  fun setCycleAmount(item: Item, amount: Paise?) {
    writeOcc(item) { it.copy(amount = amount) }
    event("amount", mapOf("occ" to item.key, "title" to item.ob.title, "amount" to amount))
  }

  fun moveCycle(item: Item, date: String) {
    writeOcc(item) { it.copy(moveTo = if (date == item.originalDue) null else date, snoozeUntil = null) }
    event("moved", mapOf("occ" to item.key, "title" to item.ob.title, "to" to date))
  }

  fun snoozeCycle(item: Item, until: String): Task<Void> {
    event("snoozed", mapOf("occ" to item.key, "title" to item.ob.title, "until" to until))
    return writeOcc(item) { it.copy(snoozeUntil = until) }
  }

  /** "Pay any amount" to a payee: recorded as one paid cycle so it shows in history. */
  fun recordOneOff(title: String, payee: Payee, amount: Paise?, ref: String = "") {
    val on = today()
    val id =
        saveObligation(
            Obligation(
                id = "", title = title, category = Category.PERSON, amountType = AmountType.FIXED, amount = amount,
                handling = Handling.MANUAL, method = Method.UPI, payeeId = payee.id, upi = payee.upi, payTo = title,
                recurrence = Recurrence(Freq.ONCE, 1, on), remind = emptyList(),
            ),
            null,
        )
    val occId = Timeline.occId(id, on)
    val occ = Occurrence(occId, id, on, status = OccStatus.PAID, paidOn = on, paidAmount = amount, ref = ref.trim(), via = "UPI", title = title, updatedAt = System.currentTimeMillis())
    background(userDoc().collection("occurrences").document(occId).set(Codec.occurrenceMap(occ)), "payment")
    event("paid", mapOf("occ" to occId, "title" to title, "amount" to amount))
  }

  // Payees

  fun savePayee(input: Payee, prev: Payee?): String {
    val id = prev?.id ?: newId()
    val now = System.currentTimeMillis()
    background(userDoc().collection("payees").document(id).set(Codec.payeeMap(input.copy(id = id, createdAt = prev?.createdAt ?: now, updatedAt = now))), "payee")
    return id
  }

  fun deletePayee(p: Payee) = background(userDoc().collection("payees").document(p.id).delete(), "payee")

  // Profile

  fun updateProfile(patch: (Profile) -> Profile) {
    val next = patch(Store.book().profile).copy(updatedAt = System.currentTimeMillis())
    background(userDoc().set(Codec.profileMap(next)), "settings")
  }

  // Your data

  private val SUBCOLLECTIONS = listOf("obligations", "occurrences", "payees", "events", "devices", "sent")

  suspend fun exportJson(): String {
    val base = userDoc()
    val out = LinkedHashMap<String, Any?>()
    out["app"] = "Dueline"
    out["exportedAt"] = java.time.Instant.now().toString()
    out["note"] = "Amounts are in paise (1 rupee = 100 paise). Dates are YYYY-MM-DD in your timezone."
    out["profile"] = Codec.profileMap(Store.book().profile)
    for (name in listOf("obligations", "occurrences", "payees", "events")) {
      val snap = base.collection(name).get().await()
      out[name] = snap.documents.map { mapOf("id" to it.id) + (it.data ?: emptyMap()) }
    }
    return Codec.toJson(out).toString()
  }

  /** Deletes every document this person owns. The auth account is removed by the caller. */
  suspend fun eraseAllData() {
    val base = userDoc()
    Store.stopListening()
    for (name in SUBCOLLECTIONS) {
      val docs = base.collection(name).get().await().documents
      docs.chunked(400).forEach { chunk ->
        val b = Store.db.batch()
        chunk.forEach { b.delete(it.reference) }
        b.commit().await()
      }
    }
    base.delete().await()
  }

  /** Writes a checked import. Payments already here are skipped. Returns how many were added. */
  fun applyImport(plan: Importer.Plan): Int {
    val base = userDoc()
    val writes = ArrayList<Pair<DocumentReference, Map<String, Any?>>>()
    plan.payees.forEach { writes += base.collection("payees").document(it.id) to Codec.payeeMap(it) }
    plan.obligations.filter { !it.third }.forEach { (id, ob, _) -> writes += base.collection("obligations").document(id) to Codec.obligationMap(ob) }
    plan.occurrences.forEach { writes += base.collection("occurrences").document(it.id) to Codec.occurrenceMap(it) }
    writes.chunked(400).forEach { chunk ->
      val b = Store.db.batch()
      chunk.forEach { (ref, data) -> b.set(ref, data) }
      background(b.commit(), "import")
    }
    if (plan.fresh > 0) event("imported", mapOf("count" to plan.fresh))
    return plan.fresh
  }

  /** Copies a guest's data into another account (ids are random, so nothing collides). */
  suspend fun copyInto(targetUid: String, book: Book) {
    val base = Store.db.collection("users").document(targetUid)
    val writes = ArrayList<Pair<DocumentReference, Map<String, Any?>>>()
    book.obligations.forEach { writes += base.collection("obligations").document(it.id) to Codec.obligationMap(it) }
    book.occs.values.forEach { writes += base.collection("occurrences").document(it.id) to Codec.occurrenceMap(it) }
    book.payees.forEach { writes += base.collection("payees").document(it.id) to Codec.payeeMap(it) }
    writes.chunked(400).forEach { chunk ->
      val b = Store.db.batch()
      chunk.forEach { (ref, data) -> b.set(ref, data) }
      b.commit().await()
    }
  }

  fun isoToday(tz: String) = Dates.todayIn(tz)
}
