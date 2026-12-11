package com.example.data.repository

import android.app.Activity
import android.content.Context
import android.os.Build
import android.util.Base64
import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.remote.cloud.FirestoreAuthManager
import com.example.data.remote.cloud.LivoCloudWriters
import com.example.data.remote.cloud.*
import com.google.firebase.FirebaseException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class MultiAuthEngine(
  private val context: Context,
  private val database: LivoDatabase,
  private val getCurrentUser: () -> UserEntity?,
  private val onLocalUserAuthenticated: suspend (UserEntity) -> Unit,
  private val cloudWriters: () -> LivoCloudWriters
) {
  private val dao = database.platformUpgradeDao()
  private val prefs = context.getSharedPreferences("livo_multi_auth_prefs", Context.MODE_PRIVATE)
  private val httpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(20, TimeUnit.SECONDS)
      .build()
  }

  private val _activeLocalSessionUserId = MutableStateFlow<String?>(
    prefs.getString("active_local_user_id", null)
  )
  val activeLocalSessionUserId: StateFlow<String?> = _activeLocalSessionUserId.asStateFlow()

  private val _activeSessionId = MutableStateFlow<String?>(
    prefs.getString("active_session_id", null)
  )
  val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

  private var lastVerificationId: String? = null
  private var lastOtpSentAtMillis: Long = 0L

  fun observeAuthSettings(): Flow<AuthSystemSettingsEntity> =
    dao.observeAuthSettings().map { it ?: AuthSystemSettingsEntity() }

  fun observeUserAuthMethods(userId: String): Flow<List<UserAuthMethodEntity>> =
    dao.observeAuthMethodsForUser(userId)

  fun observeUserSessions(userId: String): Flow<List<UserAuthSessionEntity>> =
    dao.observeUserAuthSessions(userId)

  fun observeAllSessions(): Flow<List<UserAuthSessionEntity>> = dao.observeAllAuthSessions()
  fun observeLoginAuditLogs(): Flow<List<LoginAuditLogEntity>> = dao.observeLoginAuditLogs()

  suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
    if (dao.getAuthSettings() == null) {
      dao.upsertAuthSettings(AuthSystemSettingsEntity())
    }
  }

  private fun hashPassword(rawPassword: String, saltBase64: String? = null): Pair<String, String> {
    val saltBytes = if (saltBase64.isNullOrBlank()) {
      ByteArray(16).also { SecureRandom().nextBytes(it) }
    } else {
      Base64.decode(saltBase64, Base64.NO_WRAP)
    }
    val spec = PBEKeySpec(rawPassword.toCharArray(), saltBytes, 65536, 256)
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    val hash = factory.generateSecret(spec).encoded
    return Base64.encodeToString(saltBytes, Base64.NO_WRAP) to Base64.encodeToString(hash, Base64.NO_WRAP)
  }

  private fun constantTimeEquals(a: String, b: String): Boolean {
    if (a.length != b.length) return false
    var diff = 0
    for (i in a.indices) diff = diff or (a[i].code xor b[i].code)
    return diff == 0
  }

  suspend fun bindGoogleSessionRecord(user: UserEntity) = withContext(Dispatchers.IO) {
    val existing = dao.findAuthMethod("GOOGLE", user.email.lowercase())
    if (existing == null) {
      val method = UserAuthMethodEntity(
        userId = user.id,
        livoId = user.livoId,
        methodType = "GOOGLE",
        identifier = user.email.lowercase(),
        isVerified = true,
        isEnabled = true
      )
      dao.upsertAuthMethod(method)
      cloudWriters().syncUserAuthMethod(method)
    }
    recordActiveSession(user.id, "GOOGLE")
    logAttempt(user.id, user.email, "GOOGLE", "SUCCESS", "Google Sign-In verified")
  }

  suspend fun registerWithEmailPassword(email: String, password: String): Result<String> = withContext(Dispatchers.IO) {
    val sysSettings = database.panelDao().getSystemSettings()
    if (sysSettings != null && !sysSettings.registrationEnabled) {
      return@withContext Result.failure(IllegalStateException("New user registrations are currently paused by Super Official Admin."))
    }
    val cleanEmail = email.trim().lowercase()
    if (!android.util.Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
      return@withContext Result.failure(IllegalArgumentException("Enter a valid email address."))
    }
    if (password.length < 8) {
      return@withContext Result.failure(IllegalArgumentException("Password must be at least 8 characters."))
    }
    if (!FirestoreAuthManager.isFirebaseInitialized(context)) {
      return@withContext Result.failure(IllegalStateException("Firebase Auth is not initialized."))
    }
    return@withContext try {
      val auth = FirebaseAuth.getInstance()
      val result = auth.createUserWithEmailAndPassword(cleanEmail, password).await()
      val fbUser = result.user ?: throw IllegalStateException("Registration failed to return a Firebase user.")
      fbUser.sendEmailVerification().await()
      logAttempt(fbUser.uid, cleanEmail, "GMAIL_PASSWORD", "REGISTERED", "Verification email sent")
      auth.signOut()
      Result.success("Account registered. Verification email sent to $cleanEmail — please verify your email before logging in.")
    } catch (e: Exception) {
      logAttempt("", cleanEmail, "GMAIL_PASSWORD", "FAILED", e.message ?: "Registration failed")
      Result.failure(IllegalStateException(e.message ?: "Unable to register account.", e))
    }
  }

  suspend fun loginWithEmailPasswordFirebase(email: String, password: String): Result<FirebaseUser> =
    withContext(Dispatchers.IO) {
      val cleanEmail = email.trim().lowercase()
      if (!android.util.Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
        return@withContext Result.failure(IllegalArgumentException("Enter a valid email address."))
      }
      if (password.isBlank()) {
        return@withContext Result.failure(IllegalArgumentException("Enter your password."))
      }
      if (!FirestoreAuthManager.isFirebaseInitialized(context)) {
        return@withContext Result.failure(IllegalStateException("Firebase Auth is not initialized."))
      }
      return@withContext try {
        val auth = FirebaseAuth.getInstance()
        val res = auth.signInWithEmailAndPassword(cleanEmail, password).await()
        val fbUser = res.user ?: throw IllegalStateException("Sign-in succeeded without user record.")
        runCatching { fbUser.reload().await() }
        if (!fbUser.isEmailVerified && !cleanEmail.equals(LivoCloudSyncEngine.OFFICIAL_OWNER_EMAIL, ignoreCase = true)) {
          val now = System.currentTimeMillis()
          val lastSent = prefs.getLong("email_verif_sent_$cleanEmail", 0L)
          if (now - lastSent > 60_000L) {
            runCatching {
              fbUser.sendEmailVerification().await()
              prefs.edit().putLong("email_verif_sent_$cleanEmail", now).apply()
            }
          }
          auth.signOut()
          logAttempt(fbUser.uid, cleanEmail, "GMAIL_PASSWORD", "UNVERIFIED", "Email verification required")
          return@withContext Result.failure(
            IllegalStateException("Email not verified yet. A verification link was sent to $cleanEmail. Verify and try again.")
          )
        }
        logAttempt(fbUser.uid, cleanEmail, "GMAIL_PASSWORD", "SUCCESS", "Email+Password verified")
        Result.success(fbUser)
      } catch (e: Exception) {
        logAttempt("", cleanEmail, "GMAIL_PASSWORD", "FAILED", e.message ?: "Login failed")
        Result.failure(IllegalStateException(e.message ?: "Email/password sign-in failed.", e))
      }
    }

  suspend fun resendVerificationEmail(email: String, password: String): Result<String> = withContext(Dispatchers.IO) {
    val cleanEmail = email.trim().lowercase()
    if (!android.util.Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches() || password.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("Enter your email and password first."))
    }
    if (!FirestoreAuthManager.isFirebaseInitialized(context)) {
      return@withContext Result.failure(IllegalStateException("Firebase Auth is not initialized."))
    }
    return@withContext try {
      val auth = FirebaseAuth.getInstance()
      val res = auth.signInWithEmailAndPassword(cleanEmail, password).await()
      val fbUser = res.user ?: throw IllegalStateException("Account not found.")
      fbUser.sendEmailVerification().await()
      prefs.edit().putLong("email_verif_sent_$cleanEmail", System.currentTimeMillis()).apply()
      auth.signOut()
      Result.success("Verification email resent to $cleanEmail.")
    } catch (e: Exception) {
      Result.failure(IllegalStateException(e.message ?: "Could not resend verification email.", e))
    }
  }

  suspend fun sendPasswordResetEmail(email: String): Result<String> = withContext(Dispatchers.IO) {
    val cleanEmail = email.trim().lowercase()
    if (!android.util.Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
      return@withContext Result.failure(IllegalArgumentException("Enter a valid email address."))
    }
    if (!FirestoreAuthManager.isFirebaseInitialized(context)) {
      return@withContext Result.failure(IllegalStateException("Firebase Auth is not initialized."))
    }
    return@withContext try {
      FirebaseAuth.getInstance().sendPasswordResetEmail(cleanEmail).await()
      Result.success("Password reset link sent to $cleanEmail.")
    } catch (e: Exception) {
      Result.failure(IllegalStateException(e.message ?: "Unable to send password reset email.", e))
    }
  }

  suspend fun loginWithLivoIdAndPassword(livoIdInput: String, password: String): Result<FirebaseUser> =
    withContext(Dispatchers.IO) {
      val cleanId = livoIdInput.trim()
      val numericId = cleanId.toLongOrNull()
        ?: return@withContext Result.failure(IllegalArgumentException("Enter a valid numeric Livo ID."))
      if (password.isBlank()) {
        return@withContext Result.failure(IllegalArgumentException("Enter your password."))
      }
      if (!FirestoreAuthManager.isFirebaseInitialized(context)) {
        return@withContext Result.failure(IllegalStateException("Firebase Auth is not initialized."))
      }

      val now = System.currentTimeMillis()
      val lockUntil = prefs.getLong("livo_lock_$numericId", 0L)
      if (lockUntil > now) {
        val mins = ((lockUntil - now) / 60_000L).coerceAtLeast(1L)
        return@withContext Result.failure(IllegalStateException("Too many attempts. Try again in $mins minute(s)."))
      }

      var resolvedEmail: String? = null
      val firestore = cloudWriters().dbPublic()
      if (firestore != null) {
        val lookupDoc = runCatching {
          firestore.collection("livo_id_auth_lookup").document(numericId.toString()).get().await()
        }.getOrNull()
        resolvedEmail = lookupDoc?.getString("email")?.trim()?.takeIf { it.isNotBlank() && !it.endsWith("@livo.user") }

        if (resolvedEmail == null) {
          val pubSnap = runCatching {
            firestore.collection("public_profiles").whereEqualTo("livoId", numericId).limit(1).get().await()
          }.getOrNull()
          val uidFromPub = pubSnap?.documents?.firstOrNull()?.id
          if (!uidFromPub.isNullOrBlank()) {
            resolvedEmail = database.userDao().getUserById(uidFromPub)?.email?.takeIf { !it.endsWith("@livo.user") }
          }
        }
      }
      if (resolvedEmail == null) {
        resolvedEmail = database.userDao().getUserByLivoId(numericId)?.email?.takeIf { !it.endsWith("@livo.user") }
      }

      if (resolvedEmail.isNullOrBlank()) {
        logAttempt("", cleanId, "LIVO_ID_PASSWORD", "FAILED", "Livo ID lookup not found")
        return@withContext Result.failure(
          IllegalStateException("Livo ID $numericId was not found or has no email/password linked.")
        )
      }

      return@withContext try {
        val auth = FirebaseAuth.getInstance()
        val res = auth.signInWithEmailAndPassword(resolvedEmail, password).await()
        val fbUser = res.user ?: throw IllegalStateException("Firebase Auth returned no user.")
        prefs.edit().remove("livo_fails_$numericId").remove("livo_lock_$numericId").apply()
        logAttempt(fbUser.uid, cleanId, "LIVO_ID_PASSWORD", "SUCCESS", "Livo ID + Password verified")
        Result.success(fbUser)
      } catch (e: Exception) {
        val fails = prefs.getInt("livo_fails_$numericId", 0) + 1
        val editor = prefs.edit().putInt("livo_fails_$numericId", fails)
        if (fails >= 5) {
          editor.putLong("livo_lock_$numericId", now + 15 * 60_000L)
        }
        editor.apply()
        logAttempt("", cleanId, "LIVO_ID_PASSWORD", "FAILED", e.message ?: "Wrong password")
        Result.failure(
          IllegalStateException(
            "Livo ID sign-in failed: ${e.message ?: "Incorrect password or password not yet linked in Account Security."}",
            e
          )
        )
      }
    }

  suspend fun setOrUpdatePasswordCredential(
    methodType: String, // LIVO_ID_PASSWORD, GMAIL_PASSWORD, MOBILE_PASSWORD
    identifier: String,
    newPassword: String
  ): Result<String> = withContext(Dispatchers.IO) {
    val user = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (newPassword.length < 8) {
      return@withContext Result.failure(IllegalArgumentException("Password must be at least 8 characters"))
    }
    val cleanId = if (methodType == "LIVO_ID_PASSWORD") user.livoId.toString() else identifier.trim().lowercase()
    if (cleanId.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("Identifier is required"))
    }
    val (salt, hash) = hashPassword(newPassword)
    val existing = dao.findAuthMethod(methodType, cleanId)
    if (existing != null && existing.userId != user.id) {
      return@withContext Result.failure(IllegalStateException("This identifier is already linked to another account."))
    }

    // Also link or update Firebase EmailAuthProvider credential so Livo ID + Password works on all devices
    val fbUser = FirestoreAuthManager.currentFirebaseUserOrNull(context)
    val authEmail = fbUser?.email?.trim()?.takeIf { it.isNotBlank() } ?: user.email.takeIf { !it.endsWith("@livo.user") }
    if (fbUser != null && !authEmail.isNullOrBlank()) {
      val hasPasswordProvider = fbUser.providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID }
      runCatching {
        if (hasPasswordProvider) {
          fbUser.updatePassword(newPassword).await()
        } else {
          val cred = EmailAuthProvider.getCredential(authEmail, newPassword)
          fbUser.linkWithCredential(cred).await()
        }
      }
      cloudWriters().syncLivoIdAuthLookup(user.livoId, user.id, authEmail)
    }

    val updated = (existing ?: UserAuthMethodEntity(
      userId = user.id,
      livoId = user.livoId,
      methodType = methodType,
      identifier = cleanId,
      isVerified = true
    )).copy(
      passwordSalt = salt,
      passwordHash = hash,
      isVerified = true,
      isEnabled = true,
      failedAttempts = 0,
      lockedUntilMillis = 0L,
      updatedAt = System.currentTimeMillis()
    )
    dao.upsertAuthMethod(updated)
    cloudWriters().syncUserAuthMethod(updated)
    logAttempt(user.id, cleanId, methodType, "CREDENTIAL_UPDATED", "Password credential configured")
    Result.success("Credential updated successfully")
  }

  suspend fun loginWithPasswordMethod(
    methodType: String, // LIVO_ID_PASSWORD, GMAIL_PASSWORD, MOBILE_PASSWORD
    identifier: String,
    password: String
  ): Result<UserEntity> = withContext(Dispatchers.IO) {
    ensureSeeded()
    val settings = dao.getAuthSettings() ?: AuthSystemSettingsEntity()
    val enabled = when (methodType) {
      "GMAIL_PASSWORD" -> settings.enableGmailPassword
      "MOBILE_PASSWORD" -> settings.enableMobilePassword
      "LIVO_ID_PASSWORD" -> settings.enableLivoIdPassword
      else -> false
    }
    if (!enabled) {
      return@withContext Result.failure(IllegalStateException("This login method is currently disabled by Official."))
    }
    val cleanId = identifier.trim().lowercase()
    if (cleanId.isBlank() || password.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("Please enter credentials."))
    }

    val record = if (methodType == "LIVO_ID_PASSWORD") {
      val numericId = cleanId.toLongOrNull()
        ?: return@withContext Result.failure(IllegalArgumentException("Enter a valid numeric Livo ID"))
      dao.findAuthMethodByLivoId(numericId, methodType)
    } else {
      dao.findAuthMethod(methodType, cleanId)
    }

    if (record == null || record.passwordHash.isBlank()) {
      logAttempt("", cleanId, methodType, "FAILED", "No linked password credential")
      return@withContext Result.failure(
        IllegalStateException("No password linked for '$cleanId'. Sign in with Google first and set a password in Account Security.")
      )
    }
    if (!record.isEnabled) {
      return@withContext Result.failure(IllegalStateException("This login method is disabled."))
    }
    val now = System.currentTimeMillis()
    if (record.lockedUntilMillis > now) {
      val minsLeft = ((record.lockedUntilMillis - now) / 60_000L).coerceAtLeast(1L)
      logAttempt(record.userId, cleanId, methodType, "LOCKED", "Account temporarily locked")
      return@withContext Result.failure(IllegalStateException("Too many attempts. Try again in $minsLeft minute(s)."))
    }

    val (_, computedHash) = hashPassword(password, record.passwordSalt)
    if (!constantTimeEquals(computedHash, record.passwordHash)) {
      val attempts = record.failedAttempts + 1
      val lockUntil = if (attempts >= settings.maxLoginAttempts) {
        now + settings.lockoutMinutes * 60_000L
      } else 0L
      dao.upsertAuthMethod(record.copy(failedAttempts = attempts, lockedUntilMillis = lockUntil, updatedAt = now))
      logAttempt(record.userId, cleanId, methodType, "FAILED", "Wrong password ($attempts/${settings.maxLoginAttempts})")
      return@withContext Result.failure(IllegalArgumentException("Incorrect password."))
    }

    val user = database.userDao().getUserById(record.userId)
      ?: return@withContext Result.failure(IllegalStateException("User profile not found on this device. Use Google Sign-In to sync."))
    if (user.isBanned) {
      return@withContext Result.failure(IllegalStateException("Account suspended: ${user.banReason ?: "Policy violation"}"))
    }

    val currentFb = FirestoreAuthManager.currentFirebaseUserOrNull(context)
    if (currentFb != null && currentFb.uid != user.id) {
      runCatching { FirebaseAuth.getInstance().signOut() }
    }
    dao.upsertAuthMethod(record.copy(failedAttempts = 0, lockedUntilMillis = 0L, updatedAt = now))
    val sess = recordActiveSession(user.id, methodType)
    _activeLocalSessionUserId.value = user.id
    prefs.edit().putString("active_local_user_id", user.id).putString("active_session_id", sess.sessionId).apply()
    onLocalUserAuthenticated(user)
    logAttempt(user.id, cleanId, methodType, "SUCCESS", "Password login verified")
    Result.success(user)
  }

  suspend fun requestEmailOtp(email: String): Result<String> = withContext(Dispatchers.IO) {
    ensureSeeded()
    val cleanEmail = email.trim().lowercase()
    if (!android.util.Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
      return@withContext Result.failure(IllegalArgumentException("Enter a valid email address."))
    }
    val settings = dao.getAuthSettings() ?: AuthSystemSettingsEntity()
    if (!settings.enableGmailCode) {
      return@withContext Result.failure(IllegalStateException("Email verification code login is disabled by Official."))
    }
    val now = System.currentTimeMillis()
    val cooldownMs = settings.otpCooldownSeconds.coerceIn(15, 300) * 1000L
    val lastForEmail = prefs.getLong("otp_sent_at_$cleanEmail", 0L)
    if (now - lastForEmail < cooldownMs) {
      val secs = ((cooldownMs - (now - lastForEmail)) / 1000L).coerceAtLeast(1L)
      return@withContext Result.failure(IllegalStateException("Please wait ${secs}s before requesting another code."))
    }
    val lockUntil = prefs.getLong("otp_lock_$cleanEmail", 0L)
    if (lockUntil > now) {
      val mins = ((lockUntil - now) / 60_000L).coerceAtLeast(1L)
      return@withContext Result.failure(IllegalStateException("Too many failed attempts. Try again in $mins minute(s)."))
    }

    val webhook = settings.otpWebhookUrl.trim()
    if (webhook.isBlank() || !webhook.startsWith("https://")) {
      return@withContext Result.failure(
        IllegalStateException("Email OTP delivery backend is not configured yet (missing HTTPS OTP service URL). Please configure it in Auth Settings or use Google / Email & Password login.")
      )
    }
    val bodyJson = JSONObject().apply {
      put("action", "SEND_OTP")
      put("channel", "GMAIL_CODE")
      put("target", cleanEmail)
      put("expirySeconds", settings.otpExpirySeconds)
    }.toString()
    return@withContext runCatching {
      val req = Request.Builder()
        .url(webhook)
        .post(bodyJson.toRequestBody("application/json".toMediaType()))
        .build()
      httpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) throw IllegalStateException("Email OTP service returned HTTP ${resp.code}")
        lastOtpSentAtMillis = System.currentTimeMillis()
        prefs.edit()
          .putLong("otp_sent_at_$cleanEmail", lastOtpSentAtMillis)
          .putLong("otp_expires_at_$cleanEmail", lastOtpSentAtMillis + settings.otpExpirySeconds * 1000L)
          .apply()
        logAttempt("", cleanEmail, "EMAIL_OTP", "CODE_SENT", "Email OTP dispatched")
        "Verification code sent to $cleanEmail (valid ${settings.otpExpirySeconds / 60} min)."
      }
    }
  }

  suspend fun verifyEmailOtp(email: String, code: String): Result<FirebaseUser> = withContext(Dispatchers.IO) {
    ensureSeeded()
    val cleanEmail = email.trim().lowercase()
    val cleanCode = code.trim()
    if (!android.util.Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
      return@withContext Result.failure(IllegalArgumentException("Enter a valid email address."))
    }
    if (cleanCode.length < 4) {
      return@withContext Result.failure(IllegalArgumentException("Enter the verification code sent to your email."))
    }
    val settings = dao.getAuthSettings() ?: AuthSystemSettingsEntity()
    val now = System.currentTimeMillis()
    val lockUntil = prefs.getLong("otp_lock_$cleanEmail", 0L)
    if (lockUntil > now) {
      val mins = ((lockUntil - now) / 60_000L).coerceAtLeast(1L)
      return@withContext Result.failure(IllegalStateException("Too many attempts. Try again in $mins minute(s)."))
    }
    val expiresAt = prefs.getLong("otp_expires_at_$cleanEmail", 0L)
    if (expiresAt > 0L && now > expiresAt) {
      return@withContext Result.failure(IllegalStateException("Verification code expired. Please tap Resend."))
    }
    val webhook = settings.otpWebhookUrl.trim()
    if (webhook.isBlank() || !webhook.startsWith("https://")) {
      return@withContext Result.failure(IllegalStateException("Email OTP verification backend is not configured."))
    }

    val bodyJson = JSONObject().apply {
      put("action", "VERIFY_OTP")
      put("channel", "GMAIL_CODE")
      put("target", cleanEmail)
      put("code", cleanCode)
    }.toString()

    return@withContext try {
      val req = Request.Builder()
        .url(webhook)
        .post(bodyJson.toRequestBody("application/json".toMediaType()))
        .build()
      val customToken = httpClient.newCall(req).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) throw IllegalStateException("Invalid or expired code (HTTP ${resp.code}).")
        val json = runCatching { JSONObject(raw) }.getOrNull()
        val token = json?.optString("customToken").orEmpty()
        if (token.isBlank()) {
          throw IllegalStateException("OTP server did not return a Firebase sign-in token.")
        }
        token
      }
      val authRes = FirebaseAuth.getInstance().signInWithCustomToken(customToken).await()
      val fbUser = authRes.user ?: throw IllegalStateException("Firebase sign-in failed after OTP verification.")
      prefs.edit().remove("otp_fails_$cleanEmail").remove("otp_lock_$cleanEmail").apply()
      logAttempt(fbUser.uid, cleanEmail, "EMAIL_OTP", "SUCCESS", "Email OTP verified")
      Result.success(fbUser)
    } catch (e: Exception) {
      val fails = prefs.getInt("otp_fails_$cleanEmail", 0) + 1
      val ed = prefs.edit().putInt("otp_fails_$cleanEmail", fails)
      if (fails >= settings.maxLoginAttempts) {
        ed.putLong("otp_lock_$cleanEmail", now + settings.lockoutMinutes * 60_000L)
      }
      ed.apply()
      logAttempt("", cleanEmail, "EMAIL_OTP", "FAILED", e.message ?: "OTP verification failed")
      Result.failure(IllegalStateException(e.message ?: "Verification failed.", e))
    }
  }

  fun startFirebasePhoneOtp(
    activity: Activity,
    phoneNumberE164: String,
    onCodeSent: (String) -> Unit,
    onAutoVerified: (UserEntity?) -> Unit,
    onError: (String) -> Unit
  ) {
    val cleanPhone = phoneNumberE164.trim()
    if (!cleanPhone.startsWith("+") || cleanPhone.length < 8) {
      onError("Enter phone number in E.164 format (e.g. +923001234567)")
      return
    }
    val now = System.currentTimeMillis()
    if (now - lastOtpSentAtMillis < 45_000L) {
      onError("Please wait before requesting another OTP.")
      return
    }
    if (!FirestoreAuthManager.isFirebaseInitialized(context)) {
      onError("Firebase Auth is not initialized in this environment.")
      return
    }
    val auth = FirebaseAuth.getInstance()
    val options = PhoneAuthOptions.newBuilder(auth)
      .setPhoneNumber(cleanPhone)
      .setTimeout(60L, TimeUnit.SECONDS)
      .setActivity(activity)
      .setCallbacks(object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
        override fun onVerificationCompleted(credential: PhoneAuthCredential) {
          auth.signInWithCredential(credential)
            .addOnSuccessListener { onAutoVerified(null) }
            .addOnFailureListener { e ->
              val diag = FirestoreAuthManager.formatDiagnostic("PhoneAuth.onVerificationCompleted", e)
              android.util.Log.e("Auth", diag, e)
              onError(diag)
            }
        }

        override fun onVerificationFailed(e: FirebaseException) {
          val diag = FirestoreAuthManager.formatDiagnostic("PhoneAuth.onVerificationFailed", e)
          android.util.Log.e("Auth", diag, e)
          onError(diag)
        }

        override fun onCodeSent(verificationId: String, token: PhoneAuthProvider.ForceResendingToken) {
          lastVerificationId = verificationId
          lastOtpSentAtMillis = System.currentTimeMillis()
          onCodeSent(verificationId)
        }
      })
      .build()
    PhoneAuthProvider.verifyPhoneNumber(options)
  }

  suspend fun verifyFirebasePhoneOtp(code: String): Result<Unit> = withContext(Dispatchers.IO) {
    val vid = lastVerificationId
      ?: return@withContext Result.failure(IllegalStateException("Request an OTP code first."))
    if (code.length < 6) {
      return@withContext Result.failure(IllegalArgumentException("Enter the 6-digit OTP code."))
    }
    return@withContext try {
      val cred = PhoneAuthProvider.getCredential(vid, code.trim())
      FirebaseAuth.getInstance().signInWithCredential(cred).await()
      logAttempt(FirebaseAuth.getInstance().currentUser?.uid.orEmpty(), "PHONE", "MOBILE_OTP", "SUCCESS", "Phone OTP verified")
      Result.success(Unit)
    } catch (e: Exception) {
      logAttempt("", "PHONE", "MOBILE_OTP", "FAILED", e.message ?: "Invalid OTP")
      Result.failure(e)
    }
  }

  suspend fun requestWebhookOtp(
    channel: String, // WHATSAPP_OTP or GMAIL_CODE
    target: String
  ): Result<String> = requestEmailOtp(target)

  suspend fun recordActiveSession(userId: String, authMethod: String): UserAuthSessionEntity {
    val existingId = _activeSessionId.value
    val existing = existingId?.let { dao.getUserAuthSession(it) }?.takeIf { it.userId == userId && it.isActive }
    val session = existing?.copy(lastSeenAt = System.currentTimeMillis(), authMethod = authMethod)
      ?: UserAuthSessionEntity(
        sessionId = "sess_${UUID.randomUUID().toString().take(12)}",
        userId = userId,
        deviceLabel = "${Build.MANUFACTURER} ${Build.MODEL}",
        authMethod = authMethod,
        isActive = true,
        createdAt = System.currentTimeMillis(),
        lastSeenAt = System.currentTimeMillis()
      )
    dao.upsertUserAuthSession(session)
    _activeSessionId.value = session.sessionId
    prefs.edit().putString("active_session_id", session.sessionId).apply()
    cloudWriters().syncUserAuthSession(session)
    return session
  }

  suspend fun revokeSession(sessionId: String): Result<String> = withContext(Dispatchers.IO) {
    val now = System.currentTimeMillis()
    dao.revokeSessionById(sessionId, now)
    dao.getUserAuthSession(sessionId)?.let { cloudWriters().syncUserAuthSession(it.copy(isActive = false, revokedAt = now)) }
    if (_activeSessionId.value == sessionId) {
      clearLocalAuthSession()
    }
    Result.success("Device session revoked")
  }

  suspend fun logoutAllDevices(userId: String): Result<String> = withContext(Dispatchers.IO) {
    val now = System.currentTimeMillis()
    dao.revokeAllSessionsForUser(userId, now)
    logAttempt(userId, userId, "ALL_DEVICES", "LOGOUT_ALL", "User revoked all active sessions")
    clearLocalAuthSession()
    Result.success("Logged out from all devices")
  }

  fun clearLocalAuthSession() {
    _activeLocalSessionUserId.value = null
    _activeSessionId.value = null
    prefs.edit().remove("active_local_user_id").remove("active_session_id").apply()
  }

  suspend fun saveAuthSettings(settings: AuthSystemSettingsEntity): Result<String> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (actor.role != UserRole.OFFICIAL && actor.role != UserRole.SUPER_ADMIN) {
      return@withContext Result.failure(IllegalStateException("Only Official Owner can update auth policy."))
    }
    val updated = settings.copy(updatedBy = actor.nickname, updatedAt = System.currentTimeMillis())
    dao.upsertAuthSettings(updated)
    cloudWriters().syncAuthSettings(updated)
    Result.success("Authentication settings updated")
  }

  private suspend fun logAttempt(userId: String, identifier: String, method: String, status: String, detail: String) {
    val entry = LoginAuditLogEntity(
      userId = userId,
      identifier = identifier.take(120),
      authMethod = method,
      status = status,
      detail = detail.take(240),
      timestamp = System.currentTimeMillis()
    )
    dao.insertLoginAuditLog(entry)
    cloudWriters().publishLoginAuditLog(entry)
  }
}
