package com.thealgothrim.dueline.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Reading a Dueline file back in, as src/core/importer.ts. Only the shape the security rules
 * accept survives; everything gets a fresh id; a payment already here (same name, account, UPI ID
 * and kind of schedule) is left alone, so importing twice adds nothing the second time.
 */
object Importer {
  data class Plan(
      val obligations: List<Triple<String, Obligation, Boolean>>, // id, data, duplicate
      val occurrences: List<Occurrence>,
      val payees: List<Payee>,
      val rejected: Int,
  ) {
    val fresh get() = obligations.count { !it.third }
  }

  class Invalid(message: String) : Exception(message)

  private val ISO = Regex("^\\d{4}-\\d{2}-\\d{2}$")

  private fun JsonObject.str(k: String, max: Int): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.length <= max }

  private fun JsonObject.int(k: String, lo: Long, hi: Long): Long? {
    val p = this[k] as? JsonPrimitive ?: return null
    if (p.isString) return null
    val v = p.longOrNull ?: return null
    return v.takeIf { it in lo..hi }
  }

  private fun JsonObject.date(k: String): String? = str(k, 10)?.takeIf { ISO.matches(it) }

  /** null = absent or null (allowed); Invalid marker = present but malformed. */
  private fun JsonObject.paise(k: String): Result<Long?> {
    val v = this[k]
    if (v == null || v is JsonNull) return Result.success(null)
    return int(k, 0, 100_000_000_000)?.let { Result.success(it) } ?: Result.failure(Invalid(k))
  }

  private fun cleanObligation(r: JsonObject, id: String, now: Long): Obligation? {
    val title = r.str("title", 80)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val rec = r["recurrence"] as? JsonObject ?: return null
    val freq = fromWire<Freq>(rec.str("freq", 10)) ?: return null
    val interval = rec.int("interval", 1, 400)?.toInt() ?: return null
    val start = rec.date("start") ?: return null
    val amount = r.paise("amount").getOrElse { return null }
    val amountType = fromWire<AmountType>(r.str("amountType", 10)) ?: return null
    val handling = fromWire<Handling>(r.str("handling", 10)) ?: return null
    val method = fromWire<Method>(r.str("method", 10)) ?: return null
    val remind =
        (r["remind"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> !p.isString }?.longOrNull?.toInt()?.takeIf { d -> d in 0..30 } }
            ?.distinct()
            ?.sortedDescending()
            ?.take(6) ?: emptyList()
    val recurrence =
        Recurrence(
            freq = freq,
            interval = interval,
            start = start,
            eom = (rec["eom"] as? JsonPrimitive)?.booleanOrNull == true,
            until = rec.date("until"),
            count = rec.int("count", 1, 10000)?.toInt(),
        )
    return Obligation(
        id = id,
        title = title,
        category = fromWire<Category>(r.str("category", 20)) ?: Category.OTHER,
        amountType = amountType,
        amount = amount,
        handling = handling,
        method = method,
        autoVia = if (handling == Handling.AUTO) fromWire<AutoVia>(r.str("autoVia", 10)) else null,
        account = r.str("account", 80) ?: "",
        payeeId = r.str("payeeId", 200),
        upi = r.str("upi", 120) ?: "",
        payTo = r.str("payTo", 80) ?: "",
        url = r.str("url", 600) ?: "",
        recurrence = recurrence,
        remind = remind,
        note = r.str("note", 600) ?: "",
        active = (r["active"] as? JsonPrimitive)?.booleanOrNull != false,
        createdAt = now,
        updatedAt = now,
    )
  }

  private fun cleanOccurrence(r: JsonObject, obligationId: String, now: Long): Occurrence? {
    val due = r.date("due") ?: return null
    return Occurrence(
        id = Timeline.occId(obligationId, due),
        obligationId = obligationId,
        due = due,
        status = fromWire<OccStatus>(r.str("status", 10)),
        moveTo = r.date("moveTo"),
        paidOn = r.date("paidOn"),
        snoozeUntil = r.date("snoozeUntil"),
        amount = r.paise("amount").getOrNull(),
        paidAmount = r.paise("paidAmount").getOrNull(),
        ref = r.str("ref", 80) ?: "",
        via = r.str("via", 40) ?: "",
        note = r.str("note", 600) ?: "",
        title = r.str("title", 80) ?: "",
        updatedAt = now,
    )
  }

  private fun norm(s: String) = s.trim().lowercase().replace(Regex("\\s+"), " ")

  private fun digits(s: String?) = (s ?: "").replace(Regex("\\D"), "").takeLast(10)

  fun plan(text: String, obligations: List<Obligation>, payees: List<Payee>, newId: () -> String, now: Long = System.currentTimeMillis()): Plan {
    val raw: JsonElement = runCatching { Json.parseToJsonElement(text) }.getOrElse { throw Invalid("That file isn't readable JSON.") }
    val root = raw as? JsonObject
    val obs = root?.get("obligations") as? JsonArray ?: throw Invalid("That isn't a Dueline file. It should be a .json export from Dueline.")
    var rejected = 0
    val outPayees = ArrayList<Payee>()
    val payeeIds = HashMap<String, String>()
    for (p in (root["payees"] as? JsonArray).orEmpty()) {
      val o = p as? JsonObject
      val name = o?.str("name", 80)?.trim()?.takeIf { it.isNotEmpty() }
      if (o == null || name == null) {
        rejected++
        continue
      }
      val data =
          Payee(
              id = "", name = name, upi = o.str("upi", 120) ?: "", phone = o.str("phone", 20) ?: "",
              url = o.str("url", 600) ?: "", note = o.str("note", 600) ?: "", createdAt = now, updatedAt = now,
          )
      // Reused only on the same UPI ID, or failing that the same phone: two Rahuls share a name, not an account.
      val same =
          (if (data.upi.isNotEmpty()) payees.firstOrNull { it.upi.isNotEmpty() && norm(it.upi) == norm(data.upi) } else null)
              ?: if (digits(data.phone).length == 10) payees.firstOrNull { digits(it.phone) == digits(data.phone) } else null
      val id = same?.id ?: newId()
      if (same == null) outPayees.add(data.copy(id = id))
      o.str("id", 200)?.let { payeeIds[it] = id }
    }

    fun fingerprint(o: Obligation) = listOf(norm(o.title), norm(o.account), norm(o.upi), o.recurrence.freq.wire, o.recurrence.interval).joinToString("|")
    val taken = obligations.filter { it.active }.map(::fingerprint).toMutableSet()
    val obIds = HashMap<String, String>()
    val skipped = HashSet<String>()
    val outObs = ArrayList<Triple<String, Obligation, Boolean>>()
    for (o in obs) {
      val obj = o as? JsonObject
      val id = newId()
      val cleaned = obj?.let { cleanObligation(it, id, now) }
      if (obj == null || cleaned == null) {
        rejected++
        continue
      }
      val data = cleaned.copy(payeeId = cleaned.payeeId?.let { payeeIds[it] })
      val fp = fingerprint(data)
      val duplicate = fp in taken
      taken.add(fp)
      outObs.add(Triple(id, data, duplicate))
      obj.str("id", 200)?.let { if (duplicate) skipped.add(it) else obIds[it] = id }
    }

    val outOccs = ArrayList<Occurrence>()
    for (c in (root["occurrences"] as? JsonArray).orEmpty()) {
      val obj = c as? JsonObject
      val oldId = obj?.str("obligationId", 200) ?: ""
      if (oldId in skipped) continue
      val obId = obIds[oldId]
      val data = if (obId != null && obj != null) cleanOccurrence(obj, obId, now) else null
      if (data == null) {
        rejected++
        continue
      }
      outOccs.add(data)
    }
    return Plan(outObs, outOccs, outPayees, rejected)
  }
}
