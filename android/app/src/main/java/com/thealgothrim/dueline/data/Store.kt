package com.thealgothrim.dueline.data

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.thealgothrim.dueline.BuildConfig
import com.thealgothrim.dueline.core.AutopayCheck
import com.thealgothrim.dueline.core.Dates
import com.thealgothrim.dueline.core.Obligation
import com.thealgothrim.dueline.core.Occurrence
import com.thealgothrim.dueline.core.Payee
import com.thealgothrim.dueline.core.Profile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Everything one person has in Dueline. */
data class Book(
    val profile: Profile = Profile(),
    val obligations: List<Obligation> = emptyList(),
    val occs: Map<String, Occurrence> = emptyMap(),
    val payees: List<Payee> = emptyList(),
) {
  val tz get() = profile.tz
  val check: AutopayCheck get() = profile.autopayCheck

  fun today(at: Long = System.currentTimeMillis()) = Dates.todayIn(tz, at)
}

data class Account(
    val uid: String,
    val guest: Boolean,
    val name: String?,
    val email: String?,
    /** "Google", "email", or null for a guest. */
    val provider: String?,
)

data class AppState(
    val authReady: Boolean = false,
    val account: Account? = null,
    val book: Book = Book(),
    /** First snapshot of obligations has arrived (from cache or server). */
    val loaded: Boolean = false,
    /** Last snapshot came from the local cache only. */
    val offline: Boolean = false,
)

/**
 * The app's single source of state: the signed-in person and live snapshots of their documents.
 * Firestore's on-phone cache answers first (instant, offline), the server catches up behind it.
 * Every change is also written to the [Mirror], which widgets and reminders read.
 */
object Store {
  private val _state = MutableStateFlow(AppState())
  val state: StateFlow<AppState> = _state.asStateFlow()

  val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  lateinit var auth: FirebaseAuth
    private set

  lateinit var db: FirebaseFirestore
    private set

  private var listeners = emptyList<ListenerRegistration>()
  private var started = false
  private lateinit var app: Context

  @OptIn(FlowPreview::class)
  fun start(context: Context) {
    if (started) return
    started = true
    app = context.applicationContext
    val options =
        FirebaseOptions.Builder()
            .setApiKey(BuildConfig.FIREBASE_API_KEY)
            .setApplicationId(BuildConfig.FIREBASE_APP_ID)
            .setProjectId(BuildConfig.FIREBASE_PROJECT)
            .setGcmSenderId(BuildConfig.FIREBASE_SENDER)
            .setStorageBucket("${BuildConfig.FIREBASE_PROJECT}.firebasestorage.app")
            .build()
    val firebase = FirebaseApp.getApps(app).firstOrNull() ?: FirebaseApp.initializeApp(app, options)
    auth = FirebaseAuth.getInstance(firebase)
    db = FirebaseFirestore.getInstance(firebase)

    // Until Firebase reports, the mirror shows the last known state, so widgets and the first
    // frame never flash empty.
    Mirror.read(app)?.let { m -> _state.update { it.copy(book = m.book, loaded = true) } }

    auth.addAuthStateListener { a -> onUser(a.currentUser) }

    state
        .filter { it.authReady }
        .distinctUntilChanged { a, b -> a.book == b.book && a.account?.uid == b.account?.uid }
        .debounce(250)
        .onEach { s -> Sync.onChange(app, s) }
        .launchIn(scope)
  }

  private fun accountOf(u: FirebaseUser): Account {
    val providers = u.providerData.map { it.providerId }
    val provider =
        when {
          u.isAnonymous -> null
          "google.com" in providers -> "Google"
          "password" in providers -> "email"
          else -> "your account"
        }
    return Account(u.uid, u.isAnonymous, u.displayName?.takeIf { it.isNotBlank() }, u.email?.takeIf { it.isNotBlank() }, provider)
  }

  private fun onUser(u: FirebaseUser?) {
    if (u == null) {
      stopListening()
      _state.value = AppState(authReady = true)
      return
    }
    val same = _state.value.account?.uid == u.uid && listeners.isNotEmpty()
    if (same) {
      _state.update { it.copy(authReady = true, account = accountOf(u)) }
      return
    }
    val mirror = Mirror.read(app)?.takeIf { it.uid == u.uid }
    _state.value = AppState(authReady = true, account = accountOf(u), book = mirror?.book ?: Book(), loaded = mirror != null)
    listen(u)
  }

  /** Re-publish after an in-place change to the user (linked an account). */
  fun refreshUser() {
    auth.currentUser?.let { u -> _state.update { it.copy(account = accountOf(u)) } }
  }

  fun stopListening() {
    listeners.forEach { it.remove() }
    listeners = emptyList()
  }

  private fun listen(u: FirebaseUser) {
    stopListening()
    val base = db.collection("users").document(u.uid)
    var createdProfile = false
    listeners =
        listOf(
            base.addSnapshotListener { snap, _ ->
              if (snap == null) return@addSnapshotListener
              if (!snap.exists()) {
                // Usable at once; written only once the server confirms there is no profile yet.
                if (!snap.metadata.isFromCache && !createdProfile) {
                  createdProfile = true
                  val now = System.currentTimeMillis()
                  val p = Profile(tz = Dates.deviceTimeZone(), createdAt = now, updatedAt = now)
                  base.set(Codec.profileMap(p)).addOnFailureListener { createdProfile = false }
                }
                return@addSnapshotListener
              }
              val p = Codec.profile(snap.data ?: emptyMap())
              _state.update { it.copy(book = it.book.copy(profile = p)) }
            },
            base.collection("obligations").addSnapshotListener(MetadataChanges.EXCLUDE) { snap, err ->
              if (snap == null) {
                if (err != null) _state.update { it.copy(loaded = true) }
                return@addSnapshotListener
              }
              val list = snap.documents.mapNotNull { d -> Codec.obligation(d.id, d.data ?: return@mapNotNull null) }
              _state.update { it.copy(book = it.book.copy(obligations = list), loaded = true, offline = snap.metadata.isFromCache) }
            },
            base.collection("occurrences").addSnapshotListener { snap, _ ->
              if (snap == null) return@addSnapshotListener
              val map = snap.documents.mapNotNull { d -> Codec.occurrence(d.id, d.data ?: return@mapNotNull null) }.associateBy { it.id }
              _state.update { it.copy(book = it.book.copy(occs = map)) }
            },
            base.collection("payees").addSnapshotListener { snap, _ ->
              if (snap == null) return@addSnapshotListener
              val list = snap.documents.map { d -> Codec.payee(d.id, d.data ?: emptyMap()) }.sortedBy { it.name.lowercase() }
              _state.update { it.copy(book = it.book.copy(payees = list)) }
            },
        )
    scope.launch { Devices.retireWebPush(app, u.uid) }
  }

  fun uid(): String = auth.currentUser?.uid ?: error("Not signed in")

  fun book() = _state.value.book
}
