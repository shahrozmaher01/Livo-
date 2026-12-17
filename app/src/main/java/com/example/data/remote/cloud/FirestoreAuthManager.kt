package com.example.data.remote.cloud

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

object FirestoreAuthManager {
  private const val TAG = "Auth"

  fun isFirebaseInitialized(context: Context): Boolean {
    return try {
      FirebaseApp.getApps(context).isNotEmpty()
    } catch (_: Exception) {
      false
    }
  }

  fun currentFirebaseUserOrNull(context: Context): FirebaseUser? {
    return try {
      if (isFirebaseInitialized(context)) Firebase.auth.currentUser else null
    } catch (_: Exception) {
      null
    }
  }

  fun authStateFlow(context: Context): Flow<FirebaseUser?> = callbackFlow {
    if (!isFirebaseInitialized(context)) {
      trySend(null)
      close()
      return@callbackFlow
    }
    val auth = Firebase.auth
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
      trySend(firebaseAuth.currentUser)
    }
    auth.addAuthStateListener(listener)
    trySend(auth.currentUser)
    awaitClose {
      auth.removeAuthStateListener(listener)
    }
  }

  private fun resolveDefaultWebClientId(context: Context): String {
    return try {
      context.getString(R.string.default_web_client_id).trim()
    } catch (e: Exception) {
      Log.e(TAG, "Failed to resolve default_web_client_id: ${e::class.java.name}: ${e.message}", e)
      ""
    }
  }

  fun findActivity(context: Context): Activity? = context.unwrapActivity()

  private tailrec fun Context.unwrapActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.unwrapActivity()
    else -> null
  }

  fun formatDiagnostic(stage: String, throwable: Throwable): String {
    val className = throwable::class.java.name
    val meta = buildString {
      if (throwable is FirebaseAuthException) {
        append(" [errorCode=${throwable.errorCode}]")
      }
      if (throwable is GetCredentialException) {
        append(" [type=${throwable.type}]")
      }
    }
    val msg = throwable.message?.takeIf { it.isNotBlank() }
      ?: throwable.localizedMessage?.takeIf { it.isNotBlank() }
      ?: "(no message)"
    val causeText = throwable.cause?.let { cause ->
      val cMsg = cause.message?.takeIf { it.isNotBlank() } ?: "(no cause message)"
      "\nCause: ${cause::class.java.name}: $cMsg"
    }.orEmpty()
    val hint = when {
      msg.contains("10:") || msg.contains("DEVELOPER_ERROR", ignoreCase = true) ->
        "\nHint: Verify app SHA-1 fingerprint matches Firebase Console OAuth Android client for com.aistudio.livo.app."
      msg.contains("No credentials available", ignoreCase = true) ||
        (throwable is GetCredentialException && throwable.type.contains("NO_CREDENTIAL")) ->
        "\nHint: Ensure a Google account is signed in on this device and Play Services is up to date."
      else -> ""
    }
    return "Stage: $stage\n$className$meta: $msg$causeText$hint"
  }

  fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: (FirebaseUser) -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope,
    onAuthError: (String) -> Unit = {}
  ) {
    val existing = currentFirebaseUserOrNull(context)
    if (existing != null) {
      onAuthSuccess(existing)
      return
    }
    val clientId = resolveDefaultWebClientId(context)
    if (clientId.isBlank()) {
      Log.w(TAG, "attemptAutoSignIn: default_web_client_id is blank.")
      onUnauthenticated()
      return
    }

    val googleIdOption = GetGoogleIdOption.Builder()
      .setFilterByAuthorizedAccounts(true)
      .setServerClientId(clientId)
      .setAutoSelectEnabled(true)
      .build()
    val request = GetCredentialRequest.Builder()
      .addCredentialOption(googleIdOption)
      .build()

    scope.launch {
      try {
        val activityContext: Context = context.unwrapActivity() ?: context
        val response = try {
          kotlinx.coroutines.withTimeout(5_000L) {
            credentialManager.getCredential(activityContext, request)
          }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
          Log.w(TAG, "AutoSignIn timed out after 5s; showing login options.")
          onUnauthenticated()
          return@launch
        } catch (e: GetCredentialCancellationException) {
          Log.w(TAG, formatDiagnostic("AutoSignIn.getCredential (Cancelled)", e), e)
          onUnauthenticated()
          return@launch
        } catch (e: GetCredentialException) {
          Log.w(TAG, formatDiagnostic("AutoSignIn.getCredential", e), e)
          onUnauthenticated()
          return@launch
        } catch (e: CancellationException) {
          throw e
        } catch (t: Throwable) {
          val diag = formatDiagnostic("AutoSignIn.getCredential", t)
          Log.e(TAG, diag, t)
          onAuthError(diag)
          onUnauthenticated()
          return@launch
        }

        val cred = response.credential
        if (cred !is CustomCredential || cred.type != TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
          Log.w(TAG, "Stage: AutoSignIn.CredentialType | Unexpected credential class=${cred::class.java.name}, type=${cred.type}")
          onUnauthenticated()
          return@launch
        }

        val idToken = try {
          GoogleIdTokenCredential.createFrom(cred.data).idToken
        } catch (e: GoogleIdTokenParsingException) {
          val diag = formatDiagnostic("AutoSignIn.GoogleIdTokenCredential.createFrom", e)
          Log.e(TAG, diag, e)
          onAuthError(diag)
          onUnauthenticated()
          return@launch
        } catch (e: CancellationException) {
          throw e
        } catch (t: Throwable) {
          val diag = formatDiagnostic("AutoSignIn.GoogleIdTokenCredential.createFrom", t)
          Log.e(TAG, diag, t)
          onAuthError(diag)
          onUnauthenticated()
          return@launch
        }

        if (idToken.isBlank()) {
          val diag = "Stage: AutoSignIn.GoogleIdTokenCredential | Received blank ID token."
          Log.e(TAG, diag)
          onAuthError(diag)
          onUnauthenticated()
          return@launch
        }

        val authResult = try {
          Firebase.auth
            .signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
            .await()
        } catch (e: CancellationException) {
          throw e
        } catch (e: FirebaseAuthException) {
          val diag = formatDiagnostic("AutoSignIn.FirebaseAuth.signInWithCredential", e)
          Log.e(TAG, diag, e)
          onAuthError(diag)
          onUnauthenticated()
          return@launch
        } catch (e: FirebaseException) {
          val diag = formatDiagnostic("AutoSignIn.FirebaseAuth.signInWithCredential", e)
          Log.e(TAG, diag, e)
          onAuthError(diag)
          onUnauthenticated()
          return@launch
        } catch (t: Throwable) {
          val diag = formatDiagnostic("AutoSignIn.FirebaseAuth.signInWithCredential", t)
          Log.e(TAG, diag, t)
          onAuthError(diag)
          onUnauthenticated()
          return@launch
        }

        val user = authResult.user
        if (user != null) {
          Log.i(TAG, "AutoSignIn succeeded for Firebase uid=${user.uid}")
          onAuthSuccess(user)
        } else {
          val diag = "Stage: AutoSignIn.FirebaseAuth.signInWithCredential | AuthResult.user is null."
          Log.e(TAG, diag)
          onAuthError(diag)
          onUnauthenticated()
        }
      } catch (e: CancellationException) {
        throw e
      } catch (t: Throwable) {
        val diag = formatDiagnostic("AutoSignIn.Unexpected", t)
        Log.e(TAG, diag, t)
        onAuthError(diag)
        onUnauthenticated()
      }
    }
  }

  fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: (FirebaseUser) -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: (String) -> Unit = {}
  ) {
    val clientId = resolveDefaultWebClientId(context)
    if (clientId.isBlank()) {
      val diag = "Stage: Config.default_web_client_id\nIllegalStateException: default_web_client_id is missing or blank in google-services.json."
      Log.e(TAG, diag)
      onAuthError(diag)
      return
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
      .addCredentialOption(signInOption)
      .build()

    scope.launch {
      try {
        val activityContext: Context = context.unwrapActivity() ?: context
        if (activityContext !is Activity) {
          Log.w(TAG, "Stage: CredentialManager.Context | Caller context is not an Activity (${activityContext::class.java.name}).")
        }

        // Stage 1: Credential Manager picker
        val response = try {
          credentialManager.getCredential(activityContext, request)
        } catch (e: GetCredentialCancellationException) {
          val diag = formatDiagnostic("CredentialManager.getCredential (Cancelled)", e)
          Log.w(TAG, diag, e)
          onAuthCancelled(diag)
          return@launch
        } catch (e: GetCredentialException) {
          val diag = formatDiagnostic("CredentialManager.getCredential", e)
          Log.e(TAG, diag, e)
          onAuthError(diag)
          return@launch
        } catch (e: CancellationException) {
          throw e
        } catch (t: Throwable) {
          val diag = formatDiagnostic("CredentialManager.getCredential", t)
          Log.e(TAG, diag, t)
          onAuthError(diag)
          return@launch
        }

        // Stage 2: Credential type & ID token parsing
        val cred = response.credential
        if (cred !is CustomCredential || cred.type != TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
          val diag = "Stage: CredentialManager.Response\nIllegalStateException: Unexpected credential class=${cred::class.java.name}, type=${cred.type}"
          Log.e(TAG, diag)
          onAuthError(diag)
          return@launch
        }

        val idToken = try {
          GoogleIdTokenCredential.createFrom(cred.data).idToken
        } catch (e: GoogleIdTokenParsingException) {
          val diag = formatDiagnostic("GoogleIdTokenCredential.createFrom", e)
          Log.e(TAG, diag, e)
          onAuthError(diag)
          return@launch
        } catch (e: CancellationException) {
          throw e
        } catch (t: Throwable) {
          val diag = formatDiagnostic("GoogleIdTokenCredential.createFrom", t)
          Log.e(TAG, diag, t)
          onAuthError(diag)
          return@launch
        }

        if (idToken.isBlank()) {
          val diag = "Stage: GoogleIdTokenCredential.createFrom\nIllegalStateException: Returned ID token was blank."
          Log.e(TAG, diag)
          onAuthError(diag)
          return@launch
        }

        // Stage 3: Firebase Auth signInWithCredential
        val authResult = try {
          Firebase.auth
            .signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
            .await()
        } catch (e: CancellationException) {
          throw e
        } catch (e: FirebaseAuthException) {
          val diag = formatDiagnostic("FirebaseAuth.signInWithCredential", e)
          Log.e(TAG, diag, e)
          onAuthError(diag)
          return@launch
        } catch (e: FirebaseException) {
          val diag = formatDiagnostic("FirebaseAuth.signInWithCredential", e)
          Log.e(TAG, diag, e)
          onAuthError(diag)
          return@launch
        } catch (t: Throwable) {
          val diag = formatDiagnostic("FirebaseAuth.signInWithCredential", t)
          Log.e(TAG, diag, t)
          onAuthError(diag)
          return@launch
        }

        val firebaseUser = authResult.user
        if (firebaseUser != null) {
          Log.i(TAG, "FirebaseAuth.signInWithCredential succeeded for uid=${firebaseUser.uid}")
          onAuthSuccess(firebaseUser)
        } else {
          val diag = "Stage: FirebaseAuth.signInWithCredential\nIllegalStateException: AuthResult returned null user."
          Log.e(TAG, diag)
          onAuthError(diag)
        }
      } catch (e: CancellationException) {
        throw e
      } catch (t: Throwable) {
        val diag = formatDiagnostic("GoogleSignIn.Unexpected", t)
        Log.e(TAG, diag, t)
        onAuthError(diag)
      }
    }
  }

  suspend fun signOut(
    context: Context,
    credentialManager: CredentialManager,
    onBeforeSignOut: suspend () -> Unit
  ) {
    withContext(NonCancellable) {
      try {
        onBeforeSignOut()
      } catch (e: Exception) {
        Log.w(TAG, "Error during pre-signout listener teardown: ${e::class.java.name}: ${e.message}")
      }
      try {
        credentialManager.clearCredentialState(ClearCredentialStateRequest())
      } catch (e: Exception) {
        Log.w(TAG, "Failed to clear credential state: ${e::class.java.name}: ${e.message}")
      } finally {
        if (isFirebaseInitialized(context)) {
          runCatching { Firebase.auth.signOut() }
        }
      }
    }
  }

  suspend fun getGoogleCredentialForLinking(
    context: Context,
    credentialManager: CredentialManager
  ): Result<com.google.firebase.auth.AuthCredential> {
    val clientId = resolveDefaultWebClientId(context)
    if (clientId.isBlank()) {
      return Result.failure(IllegalStateException("Google Sign-In client ID is not configured."))
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
      .addCredentialOption(signInOption)
      .build()
    return try {
      val activityContext: Context = context.unwrapActivity() ?: context
      val response = credentialManager.getCredential(activityContext, request)
      val cred = response.credential
      if (cred !is CustomCredential || cred.type != TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        return Result.failure(IllegalStateException("Unexpected credential returned from Google."))
      }
      val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
      if (idToken.isBlank()) {
        return Result.failure(IllegalStateException("Google ID token was blank."))
      }
      Result.success(GoogleAuthProvider.getCredential(idToken, null))
    } catch (e: CancellationException) {
      throw e
    } catch (e: GetCredentialCancellationException) {
      Result.failure(IllegalStateException("Google linking cancelled."))
    } catch (e: Exception) {
      Result.failure(e)
    }
  }
}
