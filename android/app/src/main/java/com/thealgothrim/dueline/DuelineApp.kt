package com.thealgothrim.dueline

import android.app.Application
import com.thealgothrim.dueline.data.Store
import com.thealgothrim.dueline.remind.Reminders
import com.thealgothrim.dueline.widget.Widgets
import kotlinx.coroutines.launch

class DuelineApp : Application() {
  override fun onCreate() {
    super.onCreate()
    Store.start(this)
    Reminders.channels(this)
    Store.scope.launch { runCatching { Widgets.publishPreviews(this@DuelineApp) } }
  }
}
