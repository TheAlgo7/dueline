package com.thealgothrim.dueline.data

import com.thealgothrim.dueline.core.AmountType
import com.thealgothrim.dueline.core.AutoVia
import com.thealgothrim.dueline.core.AutopayCheck
import com.thealgothrim.dueline.core.Category
import com.thealgothrim.dueline.core.Freq
import com.thealgothrim.dueline.core.Handling
import com.thealgothrim.dueline.core.Method
import com.thealgothrim.dueline.core.Obligation
import com.thealgothrim.dueline.core.OccStatus
import com.thealgothrim.dueline.core.Occurrence
import com.thealgothrim.dueline.core.Payee
import com.thealgothrim.dueline.core.Profile
import com.thealgothrim.dueline.core.Recurrence
import com.thealgothrim.dueline.core.fromWire
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Documents to models and back. The maps written here are exactly what firestore.rules accepts
 * (hasOnly key lists, integer paise, nulls only where the rules allow them), the same shape the
 * web app writes, so either app can edit what the other saved.
 */
object Codec {
  private fun Map<String, Any?>.s(k: String): String = this[k] as? String ?: ""

  private fun Map<String, Any?>.sn(k: String): String? = (this[k] as? String)?.takeIf { it.isNotEmpty() }

  private fun Map<String, Any?>.l(k: String): Long? = (this[k] as? Number)?.toLong()

  private fun Map<String, Any?>.i(k: String): Int? = (this[k] as? Number)?.toInt()

  @Suppress("UNCHECKED_CAST")
  fun obligation(id: String, d: Map<String, Any?>): Obligation? {
    val r = d["recurrence"] as? Map<String, Any?> ?: return null
    val start = r.sn("start") ?: return null
    return Obligation(
        id = id,
        title = d.s("title"),
        category = fromWire<Category>(d["category"]) ?: Category.OTHER,
        amountType = fromWire<AmountType>(d["amountType"]) ?: AmountType.FIXED,
        amount = d.l("amount"),
        handling = fromWire<Handling>(d["handling"]) ?: Handling.MANUAL,
        method = fromWire<Method>(d["method"]) ?: Method.WEB,
        autoVia = fromWire<AutoVia>(d["autoVia"]),
        account = d.s("account"),
        payeeId = d.sn("payeeId"),
        upi = d.s("upi"),
        payTo = d.s("payTo"),
        url = d.s("url"),
        recurrence =
            Recurrence(
                freq = fromWire<Freq>(r["freq"]) ?: Freq.MONTHS,
                interval = r.i("interval") ?: 1,
                start = start,
                eom = r["eom"] == true,
                until = r.sn("until"),
                count = r.i("count"),
            ),
        remind = (d["remind"] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() } ?: emptyList(),
        note = d.s("note"),
        active = d["active"] != false,
        createdAt = d.l("createdAt") ?: 0,
        updatedAt = d.l("updatedAt") ?: 0,
    )
  }

  fun obligationMap(o: Obligation): Map<String, Any?> {
    val rec = linkedMapOf<String, Any?>("freq" to o.recurrence.freq.wire, "interval" to o.recurrence.interval.toLong(), "start" to o.recurrence.start)
    if (o.recurrence.eom) rec["eom"] = true
    o.recurrence.until?.let { rec["until"] = it }
    o.recurrence.count?.let { rec["count"] = it.toLong() }
    return linkedMapOf(
        "title" to o.title,
        "category" to o.category.wire,
        "amountType" to o.amountType.wire,
        "amount" to o.amount,
        "handling" to o.handling.wire,
        "method" to o.method.wire,
        "autoVia" to o.autoVia?.wire,
        "account" to o.account,
        "payeeId" to o.payeeId,
        "upi" to o.upi,
        "payTo" to o.payTo,
        "url" to o.url,
        "recurrence" to rec,
        "remind" to o.remind.map { it.toLong() },
        "note" to o.note,
        "active" to o.active,
        "createdAt" to o.createdAt,
        "updatedAt" to o.updatedAt,
    )
  }

  fun occurrence(id: String, d: Map<String, Any?>): Occurrence? {
    val due = d.sn("due") ?: return null
    return Occurrence(
        id = id,
        obligationId = d.s("obligationId"),
        due = due,
        moveTo = d.sn("moveTo"),
        amount = d.l("amount"),
        status = fromWire<OccStatus>(d["status"]),
        paidOn = d.sn("paidOn"),
        paidAmount = d.l("paidAmount"),
        ref = d.s("ref"),
        via = d.s("via"),
        note = d.s("note"),
        snoozeUntil = d.sn("snoozeUntil"),
        title = d.s("title"),
        updatedAt = d.l("updatedAt") ?: 0,
    )
  }

  fun occurrenceMap(o: Occurrence): Map<String, Any?> =
      linkedMapOf(
          "obligationId" to o.obligationId,
          "due" to o.due,
          "moveTo" to o.moveTo,
          "amount" to o.amount,
          "status" to o.status?.wire,
          "paidOn" to o.paidOn,
          "paidAmount" to o.paidAmount,
          "ref" to o.ref,
          "via" to o.via,
          "note" to o.note,
          "snoozeUntil" to o.snoozeUntil,
          "title" to o.title,
          "updatedAt" to o.updatedAt,
      )

  fun payee(id: String, d: Map<String, Any?>) =
      Payee(id, d.s("name"), d.s("upi"), d.s("phone"), d.s("url"), d.s("note"), d.l("createdAt") ?: 0, d.l("updatedAt") ?: 0)

  fun payeeMap(p: Payee): Map<String, Any?> =
      linkedMapOf("name" to p.name, "upi" to p.upi, "phone" to p.phone, "url" to p.url, "note" to p.note, "createdAt" to p.createdAt, "updatedAt" to p.updatedAt)

  fun profile(d: Map<String, Any?>) =
      Profile(
          name = d.sn("name"),
          tz = d.sn("tz") ?: "Asia/Kolkata",
          remindHour = d.i("remindHour") ?: 9,
          evening = d["evening"] != false,
          eveningHour = d.i("eveningHour") ?: 20,
          autopayCheck = fromWire<AutopayCheck>(d["autopayCheck"]) ?: AutopayCheck.ASK,
          payday = d.i("payday"),
          createdAt = d.l("createdAt") ?: 0,
          updatedAt = d.l("updatedAt") ?: 0,
      )

  fun profileMap(p: Profile): Map<String, Any?> {
    val m =
        linkedMapOf<String, Any?>(
            "tz" to p.tz,
            "remindHour" to p.remindHour.toLong(),
            "evening" to p.evening,
            "eveningHour" to p.eveningHour.toLong(),
            "autopayCheck" to p.autopayCheck.wire,
            "payday" to p.payday?.toLong(),
            "createdAt" to p.createdAt,
            "updatedAt" to p.updatedAt,
        )
    p.name?.let { m["name"] = it }
    return m
  }

  // JSON, for the on-phone mirror and for export.

  fun toJson(v: Any?): JsonElement =
      when (v) {
        null -> JsonNull
        is String -> JsonPrimitive(v)
        is Boolean -> JsonPrimitive(v)
        is Int -> JsonPrimitive(v.toLong())
        is Long -> JsonPrimitive(v)
        is Double -> JsonPrimitive(v)
        is Number -> JsonPrimitive(v.toLong())
        is Map<*, *> -> JsonObject(v.entries.associate { (k, x) -> k.toString() to toJson(x) })
        is List<*> -> JsonArray(v.map(::toJson))
        else -> JsonPrimitive(v.toString())
      }

  fun fromJson(e: JsonElement): Any? =
      when (e) {
        is JsonNull -> null
        is JsonPrimitive -> if (e.isString) e.content else e.booleanOrNull ?: e.longOrNull ?: e.doubleOrNull
        is JsonObject -> e.mapValues { fromJson(it.value) }
        is JsonArray -> e.map(::fromJson)
      }
}
