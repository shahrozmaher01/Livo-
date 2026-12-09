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
import com.google.firebase.auth.FirebaseAuth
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
  private val httpClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(20, TimeUnit.SECONDS)
    .build()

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
  ): Result<String> = withContext(Dispatchers.IO) {
    val settings = dao.getAuthSettings() ?: AuthSystemSettingsEntity()
    if (channel == "WHATSAPP_OTP" && !settings.enableWhatsAppOtp) {
      return@withContext Result.failure(IllegalStateException("WhatsApp OTP is disabled by Official."))
    }
    if (channel == "GMAIL_CODE" && !settings.enableGmailCode) {
      return@withContext Result.failure(IllegalStateException("Gmail verification code login is disabled by Official."))
    }
    val webhook = settings.otpWebhookUrl.trim()
    if (webhook.isBlank() || !webhook.startsWith("https://")) {
      return@withContext Result.failure(
        IllegalStateException("External $channel gateway webhook is not configured. Configure an HTTPS OTP provider in Owner Auth Settings, or sign in with Google / Firebase Phone OTP.")
      )
    }
    val bodyJson = JSONObject().apply {
      put("action", "SEND_OTP")
      put("channel", channel)
      put("target", target.trim())
      put("expirySeconds", settings.otpExpirySeconds)
    }.toString()
    return@withContext runCatching {
      val req = Request.Builder()
        .url(webhook)
        .post(bodyJson.toRequestBody("application/json".toMediaType()))
        .build()
      httpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) throw IllegalStateException("OTP server returned HTTP ${resp.code}")
        lastOtpSentAtMillis = System.currentTimeMillis()
        "Verification code dispatched via $channel"
      }
    }
  }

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
