package com.thealgothrim.dueline.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.tasks.await

/**
 * On Android the app schedules its own reminders. Browser push subscriptions this account made
 * on Android (the old Play app ran in the browser, labelled "Chrome on Android" and the like) would
 * make every reminder arrive twice, so they are removed once per account on this phone. iPhone and
 * desktop browsers keep theirs; the web reminder server still serves them.
 */
object Devices {
  suspend fun retireWebPush(context: Context, uid: String) {
    val prefs = context.getSharedPreferences("dueline", Context.MODE_PRIVATE)
    val key = "retired.$uid"
    if (prefs.getBoolean(key, false)) return
    runCatching {
          val devices = Store.db.collection("users").document(uid).collection("devices").get().await()
          var removed = 0
          for (d in devices.documents) {
            val label = d.getString("label") ?: continue
            if (label.endsWith(" on Android")) {
              d.reference.delete().await()
              removed++
            }
          }
          prefs.edit().putBoolean(key, true).apply()
          Log.i("Dueline", "retired $removed Android browser push devices")
        }
        .onFailure { Log.w("Dueline", "device cleanup failed; will retry", it) }
  }
}
