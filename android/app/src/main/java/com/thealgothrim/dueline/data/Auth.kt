package com.thealgothrim.dueline.data

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.GoogleAuthProvider
import com.thealgothrim.dueline.BuildConfig
import kotlinx.coroutines.tasks.await

class AuthProblem(message: String) : Exception(message)

/**
 * Accounts, as src/lib/auth.ts. Google is the front door, through Android's own account sheet (no
 * browser). Email is there for people who want it. Anyone can start as a guest: fully usable, tied
 * to this phone. Signing in from a guest links the same uid when it can; when the login already has
 * Dueline data, the guest's payments are carried over and the guest is deleted.
 */
object Auth {
  fun friendly(e: Throwable): String {
    if (e is AuthProblem) return e.message ?: "Something went wrong. Try again."
    if (e is FirebaseNetworkException) return "No connection. Try again when you're online."
    val code = (e as? FirebaseAuthException)?.errorCode ?: ""
    return when (code) {
      "ERROR_INVALID_EMAIL" -> "That email address doesn't look right."
      "ERROR_WEAK_PASSWORD" -> "Use at least 6 characters for the password."
      "ERROR_EMAIL_ALREADY_IN_USE" -> "That email already has a Dueline account. Sign in instead."
      "ERROR_INVALID_CREDENTIAL", "ERROR_WRONG_PASSWORD", "ERROR_USER_NOT_FOUND" -> "Email or password is wrong."
      "ERROR_TOO_MANY_REQUESTS" -> "Too many tries. Wait a minute and try again."
      "ERROR_OPERATION_NOT_ALLOWED" -> "That sign-in method isn't switched on for Dueline yet."
      "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" -> "This account already signs in another way. Use that method."
      "ERROR_REQUIRES_RECENT_LOGIN" -> "Please sign in again first."
      else -> "Something went wrong. Try again."
    }
  }

  private val auth get() = Store.auth

  suspend fun startGuest() {
    auth.signInAnonymously().await()
  }

  /** Android's Google account sheet; returns a Firebase credential for the picked account. */
  private suspend fun googleCredential(activity: Context): AuthCredential {
    val option = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT).build()
    val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
    val result =
        try {
          CredentialManager.create(activity).getCredential(activity, request)
        } catch (e: GetCredentialCancellationException) {
          throw AuthProblem("Sign-in was closed before it finished.")
        } catch (e: NoCredentialException) {
          throw AuthProblem("No Google account on this phone. Add one in Settings, or use email.")
        } catch (e: GetCredentialException) {
          throw AuthProblem("Google sign-in didn't work. Try again, or use email.")
        }
    val c = result.credential
    if (c is CustomCredential && c.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
      val token = GoogleIdTokenCredential.createFrom(c.data).idToken
      return GoogleAuthProvider.getCredential(token, null)
    }
    throw AuthProblem("Google sign-in didn't work. Try again, or use email.")
  }

  suspend fun signInWithGoogle(activity: Context) {
    val credential = googleCredential(activity)
    val user = auth.currentUser
    if (user?.isAnonymous == true) {
      try {
        user.linkWithCredential(credential).await()
        user.reload().await()
        Store.refreshUser()
      } catch (e: FirebaseAuthUserCollisionException) {
        val existing = e.updatedCredential ?: credential
        switchFromGuest { auth.signInWithCredential(existing).await() }
      }
      return
    }
    auth.signInWithCredential(credential).await()
  }

  suspend fun signInWithEmail(email: String, password: String) {
    val signIn: suspend () -> Unit = { auth.signInWithEmailAndPassword(email.trim(), password).await() }
    if (auth.currentUser?.isAnonymous == true) switchFromGuest(signIn) else signIn()
  }

  /** New account. A guest is upgraded in place (same uid, same data). */
  suspend fun createAccount(email: String, password: String) {
    val user = auth.currentUser
    if (user?.isAnonymous == true) {
      user.linkWithCredential(EmailAuthProvider.getCredential(email.trim(), password)).await()
      user.reload().await()
      Store.refreshUser()
      return
    }
    auth.createUserWithEmailAndPassword(email.trim(), password).await()
  }

  suspend fun resetPassword(email: String) {
    auth.sendPasswordResetEmail(email.trim()).await()
  }

  /**
   * Leaves a guest session for an existing account, carrying the guest's data. The guest's
   * documents and user are removed first; if the sign-in then fails, the data goes back into a
   * fresh guest so nothing is lost.
   */
  private suspend fun switchFromGuest(signIn: suspend () -> Unit) {
    val guest = auth.currentUser
    val snap = Store.book()
    val hasData = snap.obligations.isNotEmpty() || snap.payees.isNotEmpty()
    if (guest?.isAnonymous == true) {
      if (hasData) runCatching { Actions.eraseAllData() }
      runCatching { guest.delete().await() }
    }
    try {
      signIn()
    } catch (e: Exception) {
      if (guest?.isAnonymous == true && hasData) {
        val g = auth.signInAnonymously().await()
        g.user?.let { Actions.copyInto(it.uid, snap) }
      }
      throw e
    }
    if (hasData) auth.currentUser?.let { Actions.copyInto(it.uid, snap) }
  }

  suspend fun signOut(context: Context) {
    auth.signOut()
    runCatching { CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest()) }
    Mirror.clear(context)
  }

  /**
   * Deletes every document and then the account. Firebase wants a recent sign-in for that, so
   * Google accounts are asked to pick their account again, and email accounts for the password.
   */
  suspend fun deleteAccount(activity: Context, password: String?) {
    val user = auth.currentUser ?: return
    val providers = user.providerData.map { it.providerId }
    when {
      user.isAnonymous -> {}
      "google.com" in providers -> user.reauthenticate(googleCredential(activity)).await()
      "password" in providers -> {
        if (password.isNullOrEmpty()) throw AuthProblem("Enter your password to confirm.")
        user.reauthenticate(EmailAuthProvider.getCredential(user.email ?: "", password)).await()
      }
    }
    Actions.eraseAllData()
    user.delete().await()
    Mirror.clear(activity)
    runCatching { CredentialManager.create(activity).clearCredentialState(ClearCredentialStateRequest()) }
  }

  fun usesPassword() = auth.currentUser?.providerData?.any { it.providerId == "password" } == true
}
