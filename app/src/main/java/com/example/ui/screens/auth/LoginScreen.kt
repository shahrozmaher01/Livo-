package com.example.ui.screens.auth

import android.app.Activity
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PhoneAndroid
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

  var isLoading by remember { mutableStateOf(false) }
  var isCheckingAutoSignIn by remember { mutableStateOf(true) }
  var errorMessage by remember { mutableStateOf<String?>(null) }
  var infoMessage by remember { mutableStateOf<String?>(null) }
  var selectedTab by remember { mutableStateOf(0) } // 0=Google, 1=Password, 2=Mobile OTP, 3=WhatsApp/Gmail Code
  var showForgotDialog by remember { mutableStateOf(false) }

  // Password login state
  var pwMethod by remember { mutableStateOf("LIVO_ID_PASSWORD") }
  var pwIdentifier by remember { mutableStateOf("") }
  var pwSecret by remember { mutableStateOf("") }

  // Phone OTP state
  var phoneInput by remember { mutableStateOf("+92") }
  var otpCodeInput by remember { mutableStateOf("") }
  var otpSent by remember { mutableStateOf(false) }

  // Webhook OTP state
  var webhookChannel by remember { mutableStateOf("WHATSAPP_OTP") }
  var webhookTarget by remember { mutableStateOf("") }

  fun handleAuthenticatedFirebaseUser(firebaseUser: FirebaseUser) {
    coroutineScope.launch {
      isLoading = true
      errorMessage = null
      try {
        val user = repository.bindAuthenticatedFirebaseUser(firebaseUser)
        isLoading = false
        if (user != null) {
          Toast.makeText(context, "Welcome to Livo, ${user.nickname}!", Toast.LENGTH_SHORT).show()
          onLoginSuccess()
        } else {
          val syncErr = repository.accountSyncState.value as? AccountSyncState.Error
          val msg = if (syncErr != null) {
            "Stage: ${syncErr.stage}\nCode: ${syncErr.errorCode}\n${syncErr.message}"
          } else {
            "Stage: LivoProfileSync\nIllegalStateException: Firebase user authenticated (uid=${firebaseUser.uid}), but Livo profile sync returned null."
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
    if (!authSettings.enableGoogleSignIn) {
      errorMessage = "Google Sign-In is temporarily disabled by Official."
      return
    }
    if (!FirestoreAuthManager.isFirebaseInitialized(context)) {
      errorMessage = "Stage: FirebaseInit\nIllegalStateException: Cloud authentication service is unavailable. Verify google-services.json."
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

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          listOf(DarkBackground, Color(0xFF131535), DarkBackground)
        )
      )
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding()
        .verticalScroll(scrollState)
        .padding(horizontal = 24.dp, vertical = 24.dp)
    ) {
      Spacer(modifier = Modifier.height(16.dp))
      LivoBrandLogo(size = 96.dp, showGlow = true)
      Spacer(modifier = Modifier.height(14.dp))
      Text(
        text = "Livo",
        fontSize = 36.sp,
        fontWeight = FontWeight.ExtraBold,
        color = TextPrimary,
        letterSpacing = 1.sp
      )
      Text(
        text = "Live Social Audio & Voice Communities",
        fontSize = 13.sp,
        color = TextSecondary,
        textAlign = TextAlign.Center
      )

      Spacer(modifier = Modifier.height(20.dp))

      // Method Selector Tabs
      ScrollableTabRow(
        selectedTabIndex = selectedTab,
        containerColor = Color.Transparent,
        contentColor = LivoCyanLight,
        edgePadding = 0.dp,
        divider = {}
      ) {
        Tab(selected = selectedTab == 0, onClick = { selectedTab = 0; errorMessage = null }, text = { Text("Google", fontSize = 12.sp, fontWeight = FontWeight.Bold) })
        Tab(selected = selectedTab == 1, onClick = { selectedTab = 1; errorMessage = null }, text = { Text("ID / Password", fontSize = 12.sp, fontWeight = FontWeight.Bold) })
        Tab(selected = selectedTab == 2, onClick = { selectedTab = 2; errorMessage = null }, text = { Text("Mobile OTP", fontSize = 12.sp, fontWeight = FontWeight.Bold) })
        Tab(selected = selectedTab == 3, onClick = { selectedTab = 3; errorMessage = null }, text = { Text("WhatsApp / Mail", fontSize = 12.sp, fontWeight = FontWeight.Bold) })
      }

      Spacer(modifier = Modifier.height(14.dp))

      if (!errorMessage.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = Color(0xFFEF4444).copy(alpha = 0.16f),
          border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f)),
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .testTag("login_error_banner")
        ) {
          Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
              text = "Authentication Error",
              color = Color(0xFFFCA5A5),
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            androidx.compose.foundation.text.selection.SelectionContainer {
              Text(
                text = errorMessage.orEmpty(),
                color = Color(0xFFFEE2E2),
                fontSize = 11.sp,
                lineHeight = 16.sp,
                textAlign = TextAlign.Start
              )
            }
          }
        }
      }

      if (!infoMessage.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = SpeakingGreen.copy(alpha = 0.16f),
          modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
        ) {
          Text(
            text = infoMessage.orEmpty(),
            color = SpeakingGreen,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
          )
        }
      }

      Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated.copy(alpha = 0.9f)),
        border = BorderStroke(0.8.dp, DarkSurfaceBorder),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          verticalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.padding(18.dp)
        ) {
          when (selectedTab) {
            0 -> {
              Text("Global Cloud Account", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
              Text(
                text = "Sign in with Google to sync your permanent Livo ID, wallet, VIP status, voice rooms, and chats across devices in real time.",
                color = TextSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp
              )
              LivoButton(
                text = if (isCheckingAutoSignIn) "Continue with Google (Checking session...)" else "Continue with Google",
                onClick = { performGoogleSignIn() },
                isLoading = isLoading,
                containerColor = Color(0xFF4285F4),
                modifier = Modifier.testTag("google_sign_in_button")
              )
            }

            1 -> {
              Text("Sign In with Password", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                  "LIVO_ID_PASSWORD" to "Livo ID",
                  "GMAIL_PASSWORD" to "Gmail",
                  "MOBILE_PASSWORD" to "Mobile"
                ).forEach { (key, lbl) ->
                  FilterChip(
                    selected = pwMethod == key,
                    onClick = { pwMethod = key },
                    label = { Text(lbl, fontSize = 11.sp) }
                  )
                }
              }
              OutlinedTextField(
                value = pwIdentifier,
                onValueChange = { pwIdentifier = it },
                label = {
                  Text(
                    when (pwMethod) {
                      "LIVO_ID_PASSWORD" -> "Livo ID (e.g. 2556340)"
                      "GMAIL_PASSWORD" -> "Gmail Address"
                      else -> "Mobile Number (+92...)"
                    }
                  )
                },
                leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("login_pw_identifier")
              )
              OutlinedTextField(
                value = pwSecret,
                onValueChange = { pwSecret = it },
                label = { Text("Password") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("login_pw_secret")
              )
              Button(
                onClick = {
                  coroutineScope.launch {
                    isLoading = true
                    errorMessage = null
                    val res = repository.multiAuth.loginWithPasswordMethod(pwMethod, pwIdentifier, pwSecret)
                    isLoading = false
                    res.onSuccess { user ->
                      Toast.makeText(context, "Welcome back, ${user.nickname}!", Toast.LENGTH_SHORT).show()
                      onLoginSuccess()
                    }.onFailure { err ->
                      val diag = FirestoreAuthManager.formatDiagnostic("PasswordAuth.loginWithPasswordMethod", err)
                      android.util.Log.e("Auth", diag, err)
                      errorMessage = err.message ?: diag
                    }
                  }
                },
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("login_pw_submit")
              ) {
                Text("Sign In", fontWeight = FontWeight.Bold)
              }
            }

            2 -> {
              Text("Mobile Number + SMS OTP", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
              OutlinedTextField(
                value = phoneInput,
                onValueChange = { phoneInput = it },
                label = { Text("Phone Number (E.164, e.g. +923001234567)") },
                leadingIcon = { Icon(Icons.Default.PhoneAndroid, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("login_phone_input")
              )
              if (otpSent) {
                OutlinedTextField(
                  value = otpCodeInput,
                  onValueChange = { otpCodeInput = it },
                  label = { Text("6-Digit OTP Code") },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth().testTag("login_phone_otp_input")
                )
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                  onClick = {
                    val act = FirestoreAuthManager.findActivity(context)
                    if (act == null) {
                      errorMessage = "Stage: PhoneAuth.Context\nIllegalStateException: Activity context unavailable for SMS verification"
                      return@OutlinedButton
                    }
                    if (!authSettings.enableMobileOtp) {
                      errorMessage = "Mobile OTP is disabled by Official."
                      return@OutlinedButton
                    }
                    isLoading = true
                    errorMessage = null
                    repository.multiAuth.startFirebasePhoneOtp(
                      activity = act,
                      phoneNumberE164 = phoneInput,
                      onCodeSent = {
                        isLoading = false
                        otpSent = true
                        infoMessage = "SMS OTP sent to $phoneInput"
                      },
                      onAutoVerified = {
                        isLoading = false
                        FirestoreAuthManager.currentFirebaseUserOrNull(context)?.let { fb ->
                          handleAuthenticatedFirebaseUser(fb)
                        }
                      },
                      onError = { err ->
                        isLoading = false
                        errorMessage = err
                      }
                    )
                  },
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                  Text(if (otpSent) "Resend OTP" else "Send SMS OTP", fontSize = 12.sp)
                }

                if (otpSent) {
                  Button(
                    onClick = {
                      coroutineScope.launch {
                        isLoading = true
                        errorMessage = null
                        val res = repository.multiAuth.verifyFirebasePhoneOtp(otpCodeInput)
                        isLoading = false
                        res.onSuccess {
                          val fb = FirestoreAuthManager.currentFirebaseUserOrNull(context)
                          if (fb != null) {
                            handleAuthenticatedFirebaseUser(fb)
                          } else {
                            errorMessage = "Stage: PhoneAuth.verifyOtp\nIllegalStateException: OTP verified but FirebaseAuth.currentUser is null."
                          }
                        }.onFailure { err ->
                          val diag = FirestoreAuthManager.formatDiagnostic("PhoneAuth.verifyFirebasePhoneOtp", err)
                          android.util.Log.e("Auth", diag, err)
                          errorMessage = diag
                        }
                      }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                  ) {
                    Text("Verify OTP", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                  }
                }
              }
            }

            else -> {
              Text("WhatsApp OTP & Gmail Code", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                  selected = webhookChannel == "WHATSAPP_OTP",
                  onClick = { webhookChannel = "WHATSAPP_OTP" },
                  label = { Text("WhatsApp OTP", fontSize = 11.sp) }
                )
                FilterChip(
                  selected = webhookChannel == "GMAIL_CODE",
                  onClick = { webhookChannel = "GMAIL_CODE" },
                  label = { Text("Gmail Code", fontSize = 11.sp) }
                )
              }
              OutlinedTextField(
                value = webhookTarget,
                onValueChange = { webhookTarget = it },
                label = { Text(if (webhookChannel == "WHATSAPP_OTP") "WhatsApp Number (+92...)" else "Gmail Address") },
                leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
              )
              Button(
                onClick = {
                  coroutineScope.launch {
                    isLoading = true
                    errorMessage = null
                    infoMessage = null
                    val res = repository.multiAuth.requestWebhookOtp(webhookChannel, webhookTarget)
                    isLoading = false
                    res.onSuccess { msg -> infoMessage = msg }
                      .onFailure { err -> errorMessage = err.message }
                  }
                },
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
              ) {
                Text("Request Verification Code", fontWeight = FontWeight.Bold)
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
      ) {
        TextButton(onClick = { showForgotDialog = true }) {
          Icon(Icons.Default.HelpOutline, contentDescription = "Forgot Password", modifier = Modifier.size(16.dp), tint = LivoCyanLight)
          Spacer(modifier = Modifier.width(4.dp))
          Text("Forgot Password / Link Account", color = LivoCyanLight, fontSize = 12.sp)
        }
        if (selectedTab != 0) {
          TextButton(onClick = { performGoogleSignIn() }) {
            Text("Use Google Instead", color = Color(0xFF93C5FD), fontSize = 12.sp, fontWeight = FontWeight.Bold)
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))
      Text(
        text = "By signing in, you agree to Livo's Terms of Service and Privacy Policy.",
        fontSize = 11.sp,
        color = TextTertiary,
        textAlign = TextAlign.Center,
        lineHeight = 15.sp
      )
    }
  }

  if (showForgotDialog) {
    AlertDialog(
      onDismissRequest = { showForgotDialog = false },
      containerColor = DarkSurfaceElevated,
      title = { Text("Recover or Link Account", color = TextPrimary, fontWeight = FontWeight.Bold) },
      text = {
        Text(
          text = "To reset a Livo ID, Gmail, or Mobile password, sign in using your verified Google Account first and open Profile → Account Security to update your password or revoke device sessions.",
          color = TextSecondary,
          fontSize = 13.sp,
          lineHeight = 18.sp
        )
      },
      confirmButton = {
        Button(onClick = {
          showForgotDialog = false
          performGoogleSignIn()
        }) {
          Text("Sign In with Google")
        }
      },
      dismissButton = {
        TextButton(onClick = { showForgotDialog = false }) { Text("Close", color = TextSecondary) }
      }
    )
  }
}
