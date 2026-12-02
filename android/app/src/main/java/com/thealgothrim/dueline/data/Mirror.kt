package com.thealgothrim.dueline.data

import android.content.Context
import android.util.Log
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The last known state of the signed-in person's documents, kept as a file on the phone. Widgets
 * and reminders read it without waking Firebase, and recompute "today" themselves, so they stay
 * right offline and when the day changes.
 */
object Mirror {
  data class Snapshot(val uid: String, val book: Book, val savedAt: Long)

  private fun file(context: Context) = File(context.filesDir, "mirror.json")

  @Volatile private var cached: Snapshot? = null

  fun write(context: Context, uid: String, book: Book) {
    val json =
        JsonObject(
            mapOf(
                "uid" to JsonPrimitive(uid),
                "savedAt" to JsonPrimitive(System.currentTimeMillis()),
                "profile" to Codec.toJson(Codec.profileMap(book.profile)),
                "obligations" to JsonArray(book.obligations.map { Codec.toJson(Codec.obligationMap(it) + ("id" to it.id)) }),
                "occurrences" to JsonArray(book.occs.values.map { Codec.toJson(Codec.occurrenceMap(it) + ("id" to it.id)) }),
                "payees" to JsonArray(book.payees.map { Codec.toJson(Codec.payeeMap(it) + ("id" to it.id)) }),
            ))
    val f = file(context)
    val tmp = File(f.parentFile, "mirror.json.tmp")
    tmp.writeText(json.toString())
    tmp.renameTo(f)
    cached = Snapshot(uid, book, System.currentTimeMillis())
  }

  fun clear(context: Context) {
    file(context).delete()
    cached = null
  }

  @Suppress("UNCHECKED_CAST")
  fun read(context: Context): Snapshot? {
    cached?.let { return it }
    val f = file(context)
    if (!f.exists()) return null
    return runCatching {
          val root = Codec.fromJson(Json.parseToJsonElement(f.readText())) as Map<String, Any?>
          fun list(k: String) = (root[k] as? List<Map<String, Any?>>).orEmpty()
          val book =
              Book(
                  profile = Codec.profile(root["profile"] as? Map<String, Any?> ?: emptyMap()),
                  obligations = list("obligations").mapNotNull { Codec.obligation(it["id"] as String, it) },
                  occs = list("occurrences").mapNotNull { Codec.occurrence(it["id"] as String, it) }.associateBy { it.id },
                  payees = list("payees").map { Codec.payee(it["id"] as String, it) },
              )
          Snapshot(root["uid"] as String, book, (root["savedAt"] as? Number)?.toLong() ?: 0)
        }
        .onFailure { Log.w("Dueline", "mirror unreadable", it) }
        .getOrNull()
        ?.also { cached = it }
  }
}
