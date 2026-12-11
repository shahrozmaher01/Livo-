package com.example.ui.screens.auth

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.data.model.AuthSystemSettingsEntity
import com.example.data.remote.cloud.AccountSyncState
import com.example.data.remote.cloud.FirestoreAuthManager
import com.example.data.repository.LivoRepository
import com.example.ui.components.LivoBrandLogo
import com.example.ui.components.LivoButton
import com.example.ui.theme.*
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(
  repository: LivoRepository,
  onLoginSuccess: () -> Unit = {}
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }
  val authSettings by repository.multiAuth.observeAuthSettings().collectAsState(initial = AuthSystemSettingsEntity())
  val sysSettings by repository.superAdmin.observeSystemSettings()
    .collectAsState(initial = com.example.data.model.SystemSettingsEntity())
  val themeState = LocalLivoThemeState.current

  var isLoading by remember { mutableStateOf(false) }
  var isCheckingAutoSignIn by remember { mutableStateOf(true) }
  var errorMessage by remember { mutableStateOf<String?>(null) }
  var infoMessage by remember { mutableStateOf<String?>(null) }

  // ONLY 4 Login Methods:
  // 0 = Continue with Google
  // 1 = Email and Password
  // 2 = Livo ID and Password
  // 3 = Email Verification Code (OTP)
  var selectedMethod by remember { mutableIntStateOf(0) }

  // Email & Password state
  var emailInput by remember { mutableStateOf("") }
  var emailPassword by remember { mutableStateOf("") }
  var showEmailPassword by remember { mutableStateOf(false) }
  var isRegisterMode by remember { mutableStateOf(false) }
  var showUnverifiedActions by remember { mutableStateOf(false) }
  var showPasswordResetDialog by remember { mutableStateOf(false) }

  // Livo ID & Password state
  var livoIdInput by remember { mutableStateOf("") }
  var livoIdPassword by remember { mutableStateOf("") }
  var showLivoIdPassword by remember { mutableStateOf(false) }

  // Email Verification Code (OTP) state
  var otpEmail by remember { mutableStateOf("") }
  var otpCode by remember { mutableStateOf("") }
  var otpRequested by remember { mutableStateOf(false) }
  var otpResendCountdownSec by remember { mutableIntStateOf(0) }
  var otpExpiryCountdownSec by remember { mutableIntStateOf(0) }

  LaunchedEffect(otpResendCountdownSec, otpExpiryCountdownSec) {
    if (otpResendCountdownSec > 0 || otpExpiryCountdownSec > 0) {
      delay(1000L)
      if (otpResendCountdownSec > 0) otpResendCountdownSec--
      if (otpExpiryCountdownSec > 0) otpExpiryCountdownSec--
    }
  }

  fun handleAuthenticatedFirebaseUser(firebaseUser: FirebaseUser) {
    coroutineScope.launch {
      isLoading = true
      errorMessage = null
      try {
        val user = repository.bindAuthenticatedFirebaseUser(firebaseUser)
        isLoading = false
        if (user != null) {
          onLoginSuccess()
        } else {
          val syncErr = repository.accountSyncState.value as? AccountSyncState.Error
          val msg = if (syncErr != null) {
            "Code: ${syncErr.errorCode}\n${syncErr.message}"
          } else {
            "Unable to sync your Livo account. Please try again."
          }
          android.util.Log.e("Auth", msg)
          errorMessage = msg
        }
      } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
      } catch (t: Throwable) {
        isLoading = false
        val msg = FirestoreAuthManager.formatDiagnostic("LivoProfileSync", t)
        android.util.Log.e("Auth", msg, t)
        errorMessage = msg
      }
    }
  }

  LaunchedEffect(Unit) {
    if (!FirestoreAuthManager.isFirebaseInitialized(context)) {
      isCheckingAutoSignIn = false
      return@LaunchedEffect
    }
    FirestoreAuthManager.attemptAutoSignIn(
      context = context,
      credentialManager = credentialManager,
      onAuthSuccess = { firebaseUser ->
        isCheckingAutoSignIn = false
        handleAuthenticatedFirebaseUser(firebaseUser)
      },
      onUnauthenticated = {
        isCheckingAutoSignIn = false
      },
      onAuthError = { diagnostic ->
        isCheckingAutoSignIn = false
        errorMessage = diagnostic
      },
      scope = coroutineScope
    )
  }

  fun performGoogleSignIn() {
    if (isLoading) return
    isCheckingAutoSignIn = false
    errorMessage = null
    infoMessage = null
    if (!authSettings.enableGoogleSignIn) {
      errorMessage = "Google Sign-In is currently disabled."
      return
    }
    if (!FirestoreAuthManager.isFirebaseInitialized(context)) {
      errorMessage = "Cloud authentication service is unavailable. Verify google-services.json."
      return
    }
    isLoading = true
    FirestoreAuthManager.onGoogleSignInClicked(
      context = context,
      credentialManager = credentialManager,
      onAuthSuccess = { firebaseUser ->
        handleAuthenticatedFirebaseUser(firebaseUser)
      },
      onAuthCancelled = { diagnostic ->
        isLoading = false
        errorMessage = diagnostic
      },
      onAuthError = { diagnostic ->
        isLoading = false
        errorMessage = diagnostic
      },
      scope = coroutineScope
    )
  }

  val scrollState = rememberScrollState()
  LaunchedEffect(errorMessage) {
    if (!errorMessage.isNullOrBlank()) {
      scrollState.animateScrollTo(0)
    }
  }

  val onSurface = MaterialTheme.colorScheme.onSurface
  val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        if (themeState.hasCustomWallpaper) {
          Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
        } else if (themeState.isLightMode) {
          Brush.verticalGradient(listOf(Color(0xFFF8FAFC), Color(0xFFE2E8F0)))
        } else {
          Brush.verticalGradient(listOf(DarkBackground, Color(0xFF131535), DarkBackground))
        }
      )
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding()
        .verticalScroll(scrollState)
        .padding(horizontal = 24.dp, vertical = 28.dp)
        .widthIn(max = 480.dp)
    ) {
      Spacer(modifier = Modifier.height(12.dp))
      LivoBrandLogo(size = 88.dp, showGlow = true)
      Spacer(modifier = Modifier.height(12.dp))
      Text(
        text = "Livo",
        fontSize = 32.sp,
        fontWeight = FontWeight.ExtraBold,
        color = onSurface,
        letterSpacing = 1.sp
      )

      Spacer(modifier = Modifier.height(22.dp))

      if (!errorMessage.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = Color(0xFFEF4444).copy(alpha = 0.14f),
          border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.45f)),
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .testTag("login_error_banner")
        ) {
          androidx.compose.foundation.text.selection.SelectionContainer {
            Text(
              text = errorMessage.orEmpty(),
              color = if (themeState.isLightMode) Color(0xFF991B1B) else Color(0xFFFEE2E2),
              fontSize = 12.sp,
              lineHeight = 17.sp,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
          }
        }
      }

      if (!infoMessage.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = SpeakingGreen.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, SpeakingGreen.copy(alpha = 0.45f)),
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .testTag("login_info_banner")
        ) {
          Text(
            text = infoMessage.orEmpty(),
            color = if (themeState.isLightMode) Color(0xFF065F46) else SpeakingGreen,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
          )
        }
      }

      // Primary 1: Continue with Google
      LivoButton(
        text = if (isCheckingAutoSignIn && selectedMethod == 0) "Continue with Google" else "Continue with Google",
        onClick = {
          selectedMethod = 0
          performGoogleSignIn()
        },
        isLoading = isLoading && selectedMethod == 0,
        containerColor = Color(0xFF4285F4),
        modifier = Modifier.testTag("google_sign_in_button")
      )

      Spacer(modifier = Modifier.height(14.dp))

      // Clean 3-option switcher for the remaining 3 sign-in methods
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        MethodPillButton(
          label = "Email & Pass",
          selected = selectedMethod == 1,
          onClick = { selectedMethod = 1; errorMessage = null; infoMessage = null },
          modifier = Modifier.weight(1f).testTag("login_method_email_pw")
        )
        MethodPillButton(
          label = "Livo ID",
          selected = selectedMethod == 2,
          onClick = { selectedMethod = 2; errorMessage = null; infoMessage = null },
          modifier = Modifier.weight(1f).testTag("login_method_livo_id")
        )
        MethodPillButton(
          label = "Email Code",
          selected = selectedMethod == 3,
          onClick = { selectedMethod = 3; errorMessage = null; infoMessage = null },
          modifier = Modifier.weight(1f).testTag("login_method_email_otp")
        )
      }

      if (selectedMethod in 1..3) {
        Spacer(modifier = Modifier.height(14.dp))
        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
          border = BorderStroke(0.8.dp, themeState.borderColor),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(18.dp)
          ) {
            when (selectedMethod) {
              1 -> {
                // Email and Password Login & Registration
                Row(
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Text(
                    text = if (isRegisterMode) "Create Account" else "Login with Email & Password",
                    color = onSurface,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                  )
                  TextButton(
                    onClick = {
                      isRegisterMode = !isRegisterMode
                      errorMessage = null
                      infoMessage = null
                      showUnverifiedActions = false
                    }
                  ) {
                    Text(
                      text = if (isRegisterMode) "Login" else "Register",
                      color = LivoCyan,
                      fontWeight = FontWeight.Bold,
                      fontSize = 12.sp
                    )
                  }
                }

                if (isRegisterMode && !sysSettings.registrationEnabled) {
                  Text(
                    text = "New registrations are currently paused by administration.",
                    color = Color(0xFFFCA5A5),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                  )
                }

                OutlinedTextField(
                  value = emailInput,
                  onValueChange = { emailInput = it },
                  label = { Text("Email Address") },
                  leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth().testTag("login_email_input")
                )

                OutlinedTextField(
                  value = emailPassword,
                  onValueChange = { emailPassword = it },
                  label = { Text(if (isRegisterMode) "Password (min 8 chars)" else "Password") },
                  leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                  trailingIcon = {
                    IconButton(onClick = { showEmailPassword = !showEmailPassword }) {
                      Icon(
                        imageVector = if (showEmailPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = "Toggle password"
                      )
                    }
                  },
                  visualTransformation = if (showEmailPassword) VisualTransformation.None else PasswordVisualTransformation(),
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth().testTag("login_email_password_input")
                )

                Button(
                  onClick = {
                    coroutineScope.launch {
                      isLoading = true
                      errorMessage = null
                      infoMessage = null
                      showUnverifiedActions = false
                      if (isRegisterMode) {
                        val res = repository.multiAuth.registerWithEmailPassword(emailInput, emailPassword)
                        isLoading = false
                        res.onSuccess { msg ->
                          infoMessage = msg
                          isRegisterMode = false
                        }.onFailure { err ->
                          errorMessage = err.message ?: "Registration failed."
                        }
                      } else {
                        val res = repository.multiAuth.loginWithEmailPasswordFirebase(emailInput, emailPassword)
                        res.onSuccess { fbUser ->
                          handleAuthenticatedFirebaseUser(fbUser)
                        }.onFailure { err ->
                          isLoading = false
                          val msg = err.message ?: "Sign in failed."
                          errorMessage = msg
                          if (msg.contains("verify", ignoreCase = true)) {
                            showUnverifiedActions = true
                          }
                        }
                      }
                    }
                  },
                  enabled = !isLoading,
                  colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("login_email_submit")
                ) {
                  if (isLoading) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                  } else {
                    Text(if (isRegisterMode) "Register" else "Login", fontWeight = FontWeight.Bold)
                  }
                }

                Row(
                  horizontalArrangement = Arrangement.SpaceBetween,
                  modifier = Modifier.fillMaxWidth()
                ) {
                  TextButton(onClick = { showPasswordResetDialog = true }) {
                    Text("Forgot Password?", color = onSurfaceVariant, fontSize = 12.sp)
                  }
                  if (showUnverifiedActions) {
                    TextButton(
                      onClick = {
                        coroutineScope.launch {
                          isLoading = true
                          val res = repository.multiAuth.resendVerificationEmail(emailInput, emailPassword)
                          isLoading = false
                          res.onSuccess { infoMessage = it }
                            .onFailure { errorMessage = it.message }
                        }
                      }
                    ) {
                      Text("Resend Verification", color = LivoCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                  }
                }
              }

              2 -> {
                // Livo ID and Password Login
                Text(
                  text = "Login with Livo ID & Password",
                  color = onSurface,
                  fontWeight = FontWeight.Bold,
                  fontSize = 15.sp
                )
                OutlinedTextField(
                  value = livoIdInput,
                  onValueChange = { ch -> livoIdInput = ch.filter { it.isDigit() } },
                  label = { Text("Livo ID") },
                  leadingIcon = { Icon(Icons.Default.Badge, contentDescription = null) },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth().testTag("login_livo_id_input")
                )
                OutlinedTextField(
                  value = livoIdPassword,
                  onValueChange = { livoIdPassword = it },
                  label = { Text("Password") },
                  leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                  trailingIcon = {
                    IconButton(onClick = { showLivoIdPassword = !showLivoIdPassword }) {
                      Icon(
                        imageVector = if (showLivoIdPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = "Toggle password"
                      )
                    }
                  },
                  visualTransformation = if (showLivoIdPassword) VisualTransformation.None else PasswordVisualTransformation(),
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth().testTag("login_livo_id_password_input")
                )
                Button(
                  onClick = {
                    coroutineScope.launch {
                      isLoading = true
                      errorMessage = null
                      infoMessage = null
                      val res = repository.multiAuth.loginWithLivoIdAndPassword(livoIdInput, livoIdPassword)
                      res.onSuccess { fbUser ->
                        handleAuthenticatedFirebaseUser(fbUser)
                      }.onFailure { err ->
                        isLoading = false
                        errorMessage = err.message ?: "Invalid Livo ID or password."
                      }
                    }
                  },
                  enabled = !isLoading,
                  colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("login_livo_id_submit")
                ) {
                  if (isLoading) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                  } else {
                    Text("Login", fontWeight = FontWeight.Bold)
                  }
                }
              }

              else -> {
                // Email Verification Code (OTP)
                Text(
                  text = "Login with Email Code",
                  color = onSurface,
                  fontWeight = FontWeight.Bold,
                  fontSize = 15.sp
                )
                OutlinedTextField(
                  value = otpEmail,
                  onValueChange = { otpEmail = it },
                  label = { Text("Registered Email Address") },
                  leadingIcon = { Icon(Icons.Default.MarkEmailRead, contentDescription = null) },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth().testTag("login_otp_email_input")
                )

                if (otpRequested) {
                  OutlinedTextField(
                    value = otpCode,
                    onValueChange = { ch -> otpCode = ch.filter { it.isDigit() || it.isLetter() }.take(8) },
                    label = { Text("Verification Code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("login_otp_code_input")
                  )
                  if (otpExpiryCountdownSec > 0) {
                    Text(
                      text = "Code expires in ${otpExpiryCountdownSec / 60}:${(otpExpiryCountdownSec % 60).toString().padStart(2, '0')}",
                      color = onSurfaceVariant,
                      fontSize = 11.sp
                    )
                  }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                  OutlinedButton(
                    onClick = {
                      coroutineScope.launch {
                        isLoading = true
                        errorMessage = null
                        infoMessage = null
                        val res = repository.multiAuth.requestEmailOtp(otpEmail)
                        isLoading = false
                        res.onSuccess { msg ->
                          otpRequested = true
                          otpResendCountdownSec = authSettings.otpCooldownSeconds.coerceIn(15, 300)
                          otpExpiryCountdownSec = authSettings.otpExpirySeconds.coerceIn(30, 1800)
                          infoMessage = msg
                        }.onFailure { err ->
                          errorMessage = err.message ?: "Unable to send verification code."
                        }
                      }
                    },
                    enabled = !isLoading && otpResendCountdownSec == 0,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("login_otp_send_button")
                  ) {
                    val sendLabel = when {
                      otpResendCountdownSec > 0 -> "Resend (${otpResendCountdownSec}s)"
                      otpRequested -> "Resend Code"
                      else -> "Send Code"
                    }
                    Text(sendLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                  }

                  if (otpRequested) {
                    Button(
                      onClick = {
                        coroutineScope.launch {
                          isLoading = true
                          errorMessage = null
                          val res = repository.multiAuth.verifyEmailOtp(otpEmail, otpCode)
                          res.onSuccess { fbUser ->
                            handleAuthenticatedFirebaseUser(fbUser)
                          }.onFailure { err ->
                            isLoading = false
                            errorMessage = err.message ?: "Invalid or expired verification code."
                          }
                        }
                      },
                      enabled = !isLoading,
                      colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
                      shape = RoundedCornerShape(12.dp),
                      modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("login_otp_verify_button")
                    ) {
                      Text("Verify & Login", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  if (showPasswordResetDialog) {
    var resetEmail by remember(emailInput) { mutableStateOf(emailInput) }
    AlertDialog(
      onDismissRequest = { showPasswordResetDialog = false },
      containerColor = themeState.elevatedCardColor,
      title = { Text("Reset Password", color = onSurface, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Enter your registered email address to receive a password reset link.", color = onSurfaceVariant, fontSize = 12.sp)
          OutlinedTextField(
            value = resetEmail,
            onValueChange = { resetEmail = it },
            label = { Text("Email Address") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            coroutineScope.launch {
              val res = repository.multiAuth.sendPasswordResetEmail(resetEmail)
              showPasswordResetDialog = false
              res.onSuccess { msg ->
                infoMessage = msg
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
              }.onFailure { err ->
                errorMessage = err.message
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = LivoViolet)
        ) {
          Text("Send Reset Link", color = Color.White)
        }
      },
      dismissButton = {
        TextButton(onClick = { showPasswordResetDialog = false }) {
          Text("Cancel", color = onSurfaceVariant)
        }
      }
    )
  }
}

@Composable
private fun MethodPillButton(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val themeState = LocalLivoThemeState.current
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = if (selected) LivoViolet.copy(alpha = 0.22f) else themeState.cardColor,
    border = BorderStroke(1.dp, if (selected) LivoViolet else themeState.borderColor),
    modifier = modifier
      .heightIn(min = 48.dp)
      .clickable(onClick = onClick)
  ) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)) {
      Text(
        text = label,
        color = if (selected) LivoVioletLight else MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1
      )
    }
  }
}
