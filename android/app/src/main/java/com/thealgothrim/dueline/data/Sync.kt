package com.thealgothrim.dueline.data

import android.content.Context
import com.thealgothrim.dueline.remind.Reminders
import com.thealgothrim.dueline.widget.Widgets

/**
 * After every change to the signed-in person's data (or to who is signed in): refresh the mirror,
 * redraw the widgets and plan the next reminder.
 */
object Sync {
  suspend fun onChange(context: Context, s: AppState) {
    val account = s.account
    if (account == null) {
      Mirror.clear(context)
      Reminders.cancelAll(context)
    } else if (s.loaded) {
      Mirror.write(context, account.uid, s.book)
      Reminders.reschedule(context)
    }
    Widgets.updateAll(context)
  }
}
