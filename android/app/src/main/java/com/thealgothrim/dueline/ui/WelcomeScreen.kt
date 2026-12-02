package com.thealgothrim.dueline.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thealgothrim.dueline.R
import com.thealgothrim.dueline.data.Auth
import com.thealgothrim.dueline.data.Toasts
import kotlinx.coroutines.launch
import com.thealgothrim.dueline.data.Tone as ToastTone

/**
 * The front door. Deliberately no sample payments on it: a list of bills on a sign-in screen reads
 * as someone's real dues. Name, one sentence, Google, then the quiet rest.
 */
@Composable
fun WelcomeScreen() {
  val context = LocalContext.current
  val activity = LocalActivity.current
  val scope = rememberCoroutineScope()
  var busy by remember { mutableStateOf<String?>(null) }
  val coin = remember { Animatable(0f) }
  LaunchedEffect(Unit) { coin.animateTo(1f, spring(0.5f, 160f)) }

  fun run(which: String, block: suspend () -> Unit) {
    scope.launch {
      busy = which
      runCatching { block() }.onFailure { Toasts.show(Auth.friendly(it), ToastTone.LATE) }
      busy = null
    }
  }

  Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 24.dp)) {
    Row(Modifier.padding(top = 18.dp).rise(0), verticalAlignment = Alignment.CenterVertically) {
      Box(Modifier.size(30.dp).graphicsLayer {
        rotationZ = (1f - coin.value) * -90f
        scaleX = 0.6f + 0.4f * coin.value
        scaleY = 0.6f + 0.4f * coin.value
      }) { MarkLogo(30.dp) }
      Spacer(Modifier.width(10.dp))
      Text("Dueline", style = ts(21.sp, 680, tracking = (-0.03).sp))
    }
    Spacer(Modifier.weight(1f))
    Column(Modifier.widthIn(max = 520.dp)) {
      Text(
          buildAnnotatedString {
            append("Everything you need to pay, ")
            withStyle(SpanStyle(color = P.accent)) { append("on one line.") }
          },
          style = ts(40.sp, 680, tracking = (-0.04).sp, line = 44.sp),
          modifier = Modifier.rise(1),
      )
      Text(
          "Bills, cards, subscriptions and the people you pay by UPI. Dueline tells you what needs you, and when.",
          style = ts(17.sp, 450, P.ink2, line = 25.sp),
          modifier = Modifier.padding(top = 16.dp).rise(2),
      )
    }
    Spacer(Modifier.weight(1f))
    Column(Modifier.fillMaxWidth().rise(3)) {
      GoogleButton(busy = busy == "google") { run("google") { Auth.signInWithGoogle(activity ?: context) } }
      Spacer(Modifier.height(10.dp))
      Row(
          Modifier.fillMaxWidth().height(50.dp).clip(androidx.compose.foundation.shape.CircleShape).press { Nav.open(Sheet.Account(email = true)) },
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(painterResource(R.drawable.lu_mail), null, Modifier.size(17.dp), tint = P.ink2)
        Spacer(Modifier.width(8.dp))
        Text("Email", style = ts(15.5.sp, 600, P.ink2))
      }
      Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.Center) {
        LinkText(if (busy == "guest") "Opening" else "Try it without an account", { if (busy == null) run("guest") { Auth.startGuest() } }, P.ink3)
      }
    }
    Text(
        "No bank logins. No card numbers. Dueline never moves your money.",
        style = ts(13.sp, 450, P.ink4),
        modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 14.dp).rise(4),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
    )
  }
}
