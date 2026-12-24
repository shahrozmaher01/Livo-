package com.example.data.repository

import android.app.Activity
import android.content.Context
import android.os.Build
import androidx.credentials.CredentialManager
import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.remote.cloud.*
import com.google.firebase.FirebaseException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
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
import java.util.UUID
import java.util.concurrent.TimeUnit

class MultiAuthEngine(
  private val context: Context,
  private val database: LivoDatabase,
  private val getCurrentUser: () -> UserEntity?,
  private val onLocalUserAuthenticated: suspend (UserEntity) -> Unit,
  private val cloudWriters: () -> LivoCloudWriters
) {
  private val dao = database.platformUpgradeDao()
  private val prefs = context.getSharedPreferences("livo_multi_auth_prefs", Context.MODE_PRIVATE)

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
  private var pendingOtpPhoneE164: String = ""

  fun observeAuthSettings(): Flow<AuthSystemSettingsEntity> =
    dao.observeAuthSettings().map { it ?: AuthSystemSettingsEntity(enableGmailCode = false) }

  fun observeUserAuthMethods(userId: String): Flow<List<UserAuthMethodEntity>> =
    dao.observeAuthMethodsForUser(userId)

  fun observeUserSessions(userId: String): Flow<List<UserAuthSessionEntity>> =
    dao.observeUserAuthSessions(userId)

  fun observeAllSessions(): Flow<List<UserAuthSessionEntity>> = dao.observeAllAuthSessions()
  fun observeLoginAuditLogs(): Flow<List<LoginAuditLogEntity>> = dao.observeLoginAuditLogs()

  suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
    val current = dao.getAuthSettings()
    if (current == null) {
      dao.upsertAuthSettings(AuthSystemSettingsEntity(enableGmailCode = false))
    } else if (current.enableGmailCode) {
      dao.upsertAuthSettings(current.copy(enableGmailCode = false))
    }
  }

  fun validatePasswordStrength(password: String): String? {
    if (password.length < 8) return "Password must be at least 8 characters."
    if (!password.any { it.isLetter() }) return "Password must contain at least one letter."
    if (!password.any { it.isDigit() || !it.isLetterOrDigit() }) {
      return "Password must contain at least one number or symbol."
    }
    return null
  }

  private fun syntheticAuthEmailForPhone(phoneE164: String): String {
    val digits = phoneE164.filter { it.isDigit() }
    return "phone.$digits@auth.livo.internal"
  }

  private fun resolveFirebasePasswordEmail(fbUser: FirebaseUser, user: UserEntity): String? {
    val fromProvider = fbUser.providerData
      .firstOrNull { it.providerId == EmailAuthProvider.PROVIDER_ID && !it.email.isNullOrBlank() }
      ?.email?.trim()?.lowercase()
    if (!fromProvider.isNullOrBlank()) return fromProvider

    val fbEmail = fbUser.email?.trim()?.lowercase()?.takeIf { it.isNotBlank() && !it.endsWith("@livo.user") }
    if (!fbEmail.isNullOrBlank()) return fbEmail

    val userEmail = user.email.trim().lowercase().takeIf { it.isNotBlank() && !it.endsWith("@livo.user") }
    if (!userEmail.isNullOrBlank()) return userEmail

    val phoneE164 = (fbUser.phoneNumber ?: user.phoneNumber).trim()
    if (LivoCountries.isValidE164(phoneE164)) return syntheticAuthEmailForPhone(phoneE164)

    return null
  }

  fun hasFirebasePasswordProvider(): Boolean {
    val fbUser = FirestoreAuthManager.currentFirebaseUserOrNull(context) ?: return false
    return fbUser.providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID }
  }

  fun hasFirebaseGoogleProvider(): Boolean {
    val fbUser = FirestoreAuthManager.currentFirebaseUserOrNull(context) ?: return false
    return fbUser.providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID }
  }

  fun hasFirebasePhoneProvider(): Boolean {
    val fbUser = FirestoreAuthManager.currentFirebaseUserOrNull(context) ?: return false
    return fbUser.providerData.any { it.providerId == PhoneAuthProvider.PROVIDER_ID } ||
      !fbUser.phoneNumber.isNullOrBlank()
  }

  suspend fun bindGoogleSessionRecord(user: UserEntity) = withContext(Dispatchers.IO) {
    val fbUser = FirestoreAuthManager.currentFirebaseUserOrNull(context)
    if (fbUser != null && fbUser.providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID }) {
      val cleanEmail = (fbUser.email ?: user.email).trim().lowercase()
      if (cleanEmail.isNotBlank() && !cleanEmail.endsWith("@auth.livo.internal")) {
        val existing = dao.findAuthMethod("GOOGLE", cleanEmail)
        if (existing == null) {
          val method = UserAuthMethodEntity(
            userId = user.id,
            livoId = user.livoId,
            methodType = "GOOGLE",
            identifier = cleanEmail,
            isVerified = true,
            isEnabled = true
          )
          dao.upsertAuthMethod(method)
          cloudWriters().syncUserAuthMethod(method)
        }
      }
    }
    if (user.phoneNumber.isNotBlank() && LivoCountries.isValidE164(user.phoneNumber)) {
      val existingPhone = dao.findAuthMethod("MOBILE_OTP", user.phoneNumber)
      if (existingPhone == null) {
        val method = UserAuthMethodEntity(
          userId = user.id,
          livoId = user.livoId,
          methodType = "MOBILE_OTP",
          identifier = user.phoneNumber,
          isVerified = true,
          isEnabled = true
        )
        dao.upsertAuthMethod(method)
        cloudWriters().syncUserAuthMethod(method)
      }
    }
    recordActiveSession(user.id, if (hasFirebaseGoogleProvider()) "GOOGLE" else "PHONE")
    logAttempt(user.id, user.email.ifBlank { user.phoneNumber }, "AUTH", "SUCCESS", "Session verified")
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
    validatePasswordStrength(password)?.let {
      return@withContext Result.failure(IllegalArgumentException(it))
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

  suspend fun isPhoneAlreadyRegistered(phoneE164: String, excludeUserId: String? = null): Boolean =
    withContext(Dispatchers.IO) {
      if (!LivoCountries.isValidE164(phoneE164)) return@withContext false
      val local = database.userDao().getUserByPhoneNumber(phoneE164)
      if (local != null && local.id != excludeUserId) return@withContext true
      val cloudLookup = cloudWriters().lookupPhoneAuth(phoneE164)
      if (cloudLookup != null && cloudLookup.first.isNotBlank() && cloudLookup.first != excludeUserId) {
        return@withContext true
      }
      false
    }

  suspend fun loginWithPhoneAndPassword(
    country: LivoCountry,
    nationalPhone: String,
    password: String
  ): Result<FirebaseUser> = withContext(Dispatchers.IO) {
    val e164 = LivoCountries.normalizeE164(country.dialCode, nationalPhone)
    if (!LivoCountries.isValidE164(e164)) {
      return@withContext Result.failure(IllegalArgumentException("Enter a valid phone number."))
    }
    if (password.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("Enter your password."))
    }
    if (!FirestoreAuthManager.isFirebaseInitialized(context)) {
      return@withContext Result.failure(IllegalStateException("Firebase Auth is not initialized."))
    }

    val now = System.currentTimeMillis()
    val lockKey = "phone_lock_${e164.filter { it.isDigit() }}"
    val failsKey = "phone_fails_${e164.filter { it.isDigit() }}"
    val lockUntil = prefs.getLong(lockKey, 0L)
    if (lockUntil > now) {
      val mins = ((lockUntil - now) / 60_000L).coerceAtLeast(1L)
      return@withContext Result.failure(IllegalStateException("Too many attempts. Try again in $mins minute(s)."))
    }

    var resolvedEmail: String? = cloudWriters().lookupPhoneAuth(e164)?.second?.takeIf { it.isNotBlank() }
    if (resolvedEmail == null) {
      val local = database.userDao().getUserByPhoneNumber(e164)
      resolvedEmail = local?.email?.takeIf { it.isNotBlank() && !it.endsWith("@livo.user") }
        ?: if (local != null) syntheticAuthEmailForPhone(e164) else null
    }
    if (resolvedEmail == null) {
      resolvedEmail = syntheticAuthEmailForPhone(e164)
    }

    return@withContext try {
      val auth = FirebaseAuth.getInstance()
      val res = auth.signInWithEmailAndPassword(resolvedEmail, password).await()
      val fbUser = res.user ?: throw IllegalStateException("Firebase Auth returned no user.")
      prefs.edit().remove(failsKey).remove(lockKey).apply()
      logAttempt(fbUser.uid, e164, "MOBILE_PASSWORD", "SUCCESS", "Phone + Password verified")
      Result.success(fbUser)
    } catch (e: Exception) {
      val fails = prefs.getInt(failsKey, 0) + 1
      val editor = prefs.edit().putInt(failsKey, fails)
      if (fails >= 5) {
        editor.putLong(lockKey, now + 15 * 60_000L)
      }
      editor.apply()
      logAttempt("", e164, "MOBILE_PASSWORD", "FAILED", e.message ?: "Phone login failed")
      Result.failure(
        IllegalStateException(
          "Phone login failed: check your number and password, or reset via Forgot Password.",
          e
        )
      )
    }
  }

  suspend fun loginWithLivoIdAndPassword(livoIdInput: String, password: String): Result<FirebaseUser> =
    withContext(Dispatchers.IO) {
      val cleanId = livoIdInput.trim()
      val numericId = cleanId.toLongOrNull()
        ?: return@withContext Result.failure(IllegalArgumentException("Enter a valid numeric MILO ID."))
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
        logAttempt("", cleanId, "LIVO_ID_PASSWORD", "FAILED", "MILO ID lookup not found")
        return@withContext Result.failure(
          IllegalStateException("MILO ID $numericId was not found or has no password linked.")
        )
      }

      return@withContext try {
        val auth = FirebaseAuth.getInstance()
        val res = auth.signInWithEmailAndPassword(resolvedEmail, password).await()
        val fbUser = res.user ?: throw IllegalStateException("Firebase Auth returned no user.")
        prefs.edit().remove("livo_fails_$numericId").remove("livo_lock_$numericId").apply()
        logAttempt(fbUser.uid, cleanId, "LIVO_ID_PASSWORD", "SUCCESS", "MILO ID + Password verified")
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
            "MILO ID sign-in failed: incorrect password or password not yet set in Account Security.",
            e
          )
        )
      }
    }

  suspend fun changeOrSetFirebasePassword(
    currentPassword: String?,
    newPassword: String,
    confirmPassword: String
  ): Result<String> = withContext(Dispatchers.IO) {
    val user = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val fbUser = FirestoreAuthManager.currentFirebaseUserOrNull(context)
      ?: return@withContext Result.failure(IllegalStateException("Firebase session required."))
    if (newPassword != confirmPassword) {
      return@withContext Result.failure(IllegalArgumentException("New passwords do not match."))
    }
    validatePasswordStrength(newPassword)?.let {
      return@withContext Result.failure(IllegalArgumentException(it))
    }

    val authEmail = resolveFirebasePasswordEmail(fbUser, user)
      ?: return@withContext Result.failure(
        IllegalStateException("Link a Google account or Phone number before setting a password.")
      )

    val hasPw = fbUser.providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID }
    return@withContext try {
      if (hasPw) {
        val cur = currentPassword.orEmpty()
        if (cur.isBlank()) {
          return@withContext Result.failure(IllegalArgumentException("Enter your current password."))
        }
        val reauthCred = EmailAuthProvider.getCredential(authEmail, cur)
        fbUser.reauthenticate(reauthCred).await()
        fbUser.updatePassword(newPassword).await()
      } else {
        val linkCred = EmailAuthProvider.getCredential(authEmail, newPassword)
        fbUser.linkWithCredential(linkCred).await()
      }

      if (user.livoId >= 100000L) {
        cloudWriters().syncLivoIdAuthLookup(user.livoId, user.id, authEmail)
      }
      val phoneE164 = (fbUser.phoneNumber ?: user.phoneNumber).trim()
      if (LivoCountries.isValidE164(phoneE164)) {
        cloudWriters().syncPhoneAuthLookup(phoneE164, user.id, user.livoId, authEmail)
      }

      val method = UserAuthMethodEntity(
        userId = user.id,
        livoId = user.livoId,
        methodType = if (LivoCountries.isValidE164(phoneE164)) "MOBILE_PASSWORD" else "LIVO_ID_PASSWORD",
        identifier = if (LivoCountries.isValidE164(phoneE164)) phoneE164 else user.livoId.toString(),
        passwordSalt = "",
        passwordHash = "FIREBASE_AUTH_MANAGED",
        isVerified = true,
        isEnabled = true
      )
      dao.upsertAuthMethod(method)
      cloudWriters().syncUserAuthMethod(method)

      val notif = NotificationEntity(
        userId = user.id,
        title = "Password Updated",
        content = if (hasPw) "Your MILO account password was changed successfully." else "Your MILO account password has been set.",
        type = "SYSTEM",
        targetType = "SECURITY",
        targetId = user.id
      )
      database.socialDao().insertNotification(notif)
      cloudWriters().syncNotification(notif)
      logAttempt(user.id, authEmail, "PASSWORD_CHANGE", "SUCCESS", "Firebase Auth password updated")
      Result.success(if (hasPw) "Password changed successfully." else "Password set successfully.")
    } catch (e: FirebaseAuthUserCollisionException) {
      Result.failure(IllegalStateException("Email/credential collision detected. Cannot merge accounts.", e))
    } catch (e: Exception) {
      logAttempt(user.id, authEmail, "PASSWORD_CHANGE", "FAILED", e.message ?: "Update failed")
      Result.failure(IllegalStateException(e.message ?: "Unable to update password.", e))
    }
  }

  suspend fun linkGoogleToCurrentAccount(credentialManager: CredentialManager): Result<String> =
    withContext(Dispatchers.IO) {
      val user = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      val fbUser = FirestoreAuthManager.currentFirebaseUserOrNull(context)
        ?: return@withContext Result.failure(IllegalStateException("Firebase session required."))
      if (hasFirebaseGoogleProvider()) {
        return@withContext Result.success("Google account is already linked.")
      }
      val cred = FirestoreAuthManager.getGoogleCredentialForLinking(context, credentialManager)
        .getOrElse { return@withContext Result.failure(it) }
      return@withContext try {
        val res = fbUser.linkWithCredential(cred).await()
        val linkedUser = res.user ?: fbUser
        val linkedEmail = linkedUser.email?.trim()?.lowercase().orEmpty()
        val updated = user.copy(
          email = linkedEmail.ifBlank { user.email },
          googleSubId = linkedUser.uid
        )
        database.userDao().updateUser(updated)
        cloudWriters().updateUserProfiles(updated)
        if (linkedEmail.isNotBlank()) {
          cloudWriters().syncLivoIdAuthLookup(updated.livoId, updated.id, linkedEmail)
        }
        onLocalUserAuthenticated(updated)
        val method = UserAuthMethodEntity(
          userId = updated.id,
          livoId = updated.livoId,
          methodType = "GOOGLE",
          identifier = linkedEmail.ifBlank { updated.id },
          isVerified = true,
          isEnabled = true
        )
        dao.upsertAuthMethod(method)
        cloudWriters().syncUserAuthMethod(method)
        logAttempt(updated.id, linkedEmail, "LINK_GOOGLE", "SUCCESS", "Google account linked to same UID")
        Result.success("Google account linked safely to your MILO ID ${updated.livoId}.")
      } catch (e: FirebaseAuthUserCollisionException) {
        logAttempt(user.id, user.email, "LINK_GOOGLE", "COLLISION", "Blocked silent merge")
        Result.failure(
          IllegalStateException("This Google account is already linked to another MILO account. Silent merging is blocked.")
        )
      } catch (e: Exception) {
        Result.failure(IllegalStateException(e.message ?: "Could not link Google account.", e))
      }
    }

  suspend fun verifyAndLinkPhoneToCurrentAccount(
    code: String,
    country: LivoCountry,
    nationalPhone: String
  ): Result<String> = withContext(Dispatchers.IO) {
    val user = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val fbUser = FirestoreAuthManager.currentFirebaseUserOrNull(context)
      ?: return@withContext Result.failure(IllegalStateException("Firebase session required."))
    val vid = lastVerificationId
      ?: return@withContext Result.failure(IllegalStateException("Request an OTP code first."))
    if (code.trim().length < 6) {
      return@withContext Result.failure(IllegalArgumentException("Enter the 6-digit OTP code."))
    }
    val e164 = LivoCountries.normalizeE164(country.dialCode, nationalPhone)
    if (!LivoCountries.isValidE164(e164)) {
      return@withContext Result.failure(IllegalArgumentException("Invalid phone number format."))
    }
    if (isPhoneAlreadyRegistered(e164, excludeUserId = user.id)) {
      return@withContext Result.failure(IllegalStateException("This phone number is already registered to another account."))
    }
    return@withContext try {
      val cred = PhoneAuthProvider.getCredential(vid, code.trim())
      fbUser.linkWithCredential(cred).await()
      val updated = user.copy(phoneNumber = e164, phoneCountryCode = country.code)
      database.userDao().updateUser(updated)
      cloudWriters().updateUserProfiles(updated)
      val authEmail = resolveFirebasePasswordEmail(fbUser, updated) ?: syntheticAuthEmailForPhone(e164)
      cloudWriters().syncPhoneAuthLookup(e164, updated.id, updated.livoId, authEmail)
      onLocalUserAuthenticated(updated)
      val method = UserAuthMethodEntity(
        userId = updated.id,
        livoId = updated.livoId,
        methodType = "MOBILE_OTP",
        identifier = e164,
        isVerified = true,
        isEnabled = true
      )
      dao.upsertAuthMethod(method)
      cloudWriters().syncUserAuthMethod(method)
      logAttempt(updated.id, e164, "LINK_PHONE", "SUCCESS", "Phone linked to same UID")
      Result.success("Phone number $e164 linked to your MILO account.")
    } catch (e: FirebaseAuthUserCollisionException) {
      logAttempt(user.id, e164, "LINK_PHONE", "COLLISION", "Blocked silent merge")
      Result.failure(
        IllegalStateException("This phone number is already linked to another MILO account. Silent merging is blocked.")
      )
    } catch (e: Exception) {
      Result.failure(IllegalStateException(e.message ?: "Could not verify/link phone number.", e))
    }
  }

  fun startFirebasePhoneOtp(
    activity: Activity,
    phoneNumberE164: String,
    onCodeSent: (String) -> Unit,
    onAutoVerified: (FirebaseUser?) -> Unit,
    onError: (String) -> Unit,
    linkMode: Boolean = false
  ) {
    val cleanPhone = phoneNumberE164.trim()
    if (!LivoCountries.isValidE164(cleanPhone)) {
      onError("Enter a valid international phone number.")
      return
    }
    val now = System.currentTimeMillis()
    if (now - lastOtpSentAtMillis < 45_000L) {
      val remain = ((45_000L - (now - lastOtpSentAtMillis)) / 1000L).coerceAtLeast(1L)
      onError("Please wait ${remain}s before requesting another OTP.")
      return
    }
    if (!FirestoreAuthManager.isFirebaseInitialized(context)) {
      onError("Firebase Auth is not initialized in this environment.")
      return
    }
    pendingOtpPhoneE164 = cleanPhone
    val auth = FirebaseAuth.getInstance()
    val options = PhoneAuthOptions.newBuilder(auth)
      .setPhoneNumber(cleanPhone)
      .setTimeout(60L, TimeUnit.SECONDS)
      .setActivity(activity)
      .setCallbacks(object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
        override fun onVerificationCompleted(credential: PhoneAuthCredential) {
          val cur = auth.currentUser
          if (linkMode && cur != null) {
            cur.linkWithCredential(credential)
              .addOnSuccessListener { res -> onAutoVerified(res.user) }
              .addOnFailureListener { e -> onError(e.message ?: "Phone linking failed.") }
          } else {
            auth.signInWithCredential(credential)
              .addOnSuccessListener { res -> onAutoVerified(res.user) }
              .addOnFailureListener { e ->
                val diag = FirestoreAuthManager.formatDiagnostic("PhoneAuth.onVerificationCompleted", e)
                android.util.Log.e("Auth", diag, e)
                onError(diag)
              }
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

  suspend fun verifyFirebasePhoneOtp(code: String): Result<FirebaseUser> = withContext(Dispatchers.IO) {
    val vid = lastVerificationId
      ?: return@withContext Result.failure(IllegalStateException("Request an OTP code first."))
    if (code.trim().length < 6) {
      return@withContext Result.failure(IllegalArgumentException("Enter the 6-digit OTP code."))
    }
    return@withContext try {
      val cred = PhoneAuthProvider.getCredential(vid, code.trim())
      val res = FirebaseAuth.getInstance().signInWithCredential(cred).await()
      val fbUser = res.user ?: throw IllegalStateException("Phone sign-in returned no Firebase user.")
      logAttempt(fbUser.uid, pendingOtpPhoneE164.ifBlank { "PHONE" }, "MOBILE_OTP", "SUCCESS", "Phone OTP verified")
      Result.success(fbUser)
    } catch (e: Exception) {
      logAttempt("", pendingOtpPhoneE164.ifBlank { "PHONE" }, "MOBILE_OTP", "FAILED", e.message ?: "Invalid OTP")
      Result.failure(IllegalStateException(e.message ?: "Invalid or expired OTP code.", e))
    }
  }

  suspend fun completePhoneForgotPassword(
    country: LivoCountry,
    otpCode: String,
    newPassword: String,
    confirmPassword: String
  ): Result<String> = withContext(Dispatchers.IO) {
    if (newPassword != confirmPassword) {
      return@withContext Result.failure(IllegalArgumentException("Passwords do not match."))
    }
    validatePasswordStrength(newPassword)?.let {
      return@withContext Result.failure(IllegalArgumentException(it))
    }
    val fbUser = verifyFirebasePhoneOtp(otpCode).getOrElse {
      return@withContext Result.failure(it)
    }
    val phoneE164 = fbUser.phoneNumber?.takeIf { it.isNotBlank() } ?: pendingOtpPhoneE164
    val existingLocal = database.userDao().getUserById(fbUser.uid)
    val authEmail = fbUser.providerData
      .firstOrNull { it.providerId == EmailAuthProvider.PROVIDER_ID && !it.email.isNullOrBlank() }
      ?.email?.trim()?.lowercase()
      ?: fbUser.email?.trim()?.lowercase()?.takeIf { it.isNotBlank() && !it.endsWith("@livo.user") }
      ?: existingLocal?.email?.trim()?.lowercase()?.takeIf { it.isNotBlank() && !it.endsWith("@livo.user") }
      ?: syntheticAuthEmailForPhone(phoneE164)

    val hasPw = fbUser.providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID }
    return@withContext try {
      if (hasPw) {
        fbUser.updatePassword(newPassword).await()
      } else {
        fbUser.linkWithCredential(EmailAuthProvider.getCredential(authEmail, newPassword)).await()
      }
      if (LivoCountries.isValidE164(phoneE164)) {
        val digits = phoneE164.filter { it.isDigit() }
        prefs.edit().remove("phone_fails_$digits").remove("phone_lock_$digits").apply()
        cloudWriters().syncPhoneAuthLookup(phoneE164, fbUser.uid, existingLocal?.livoId ?: 0L, authEmail)
      }
      FirebaseAuth.getInstance().signOut()
      logAttempt(fbUser.uid, phoneE164, "FORGOT_PASSWORD_PHONE", "SUCCESS", "Password reset via phone OTP")
      Result.success("Password reset successfully! Sign in with your phone and new password.")
    } catch (e: Exception) {
      Result.failure(IllegalStateException(e.message ?: "Failed to reset password.", e))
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
    val updated = settings.copy(enableGmailCode = false, updatedBy = actor.nickname, updatedAt = System.currentTimeMillis())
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
