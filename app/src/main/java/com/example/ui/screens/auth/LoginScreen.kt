package com.example.ui.screens.auth

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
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

  var isLoading by remember { mutableStateOf(false) }
  var isCheckingAutoSignIn by remember { mutableStateOf(true) }
  var errorMessage by remember { mutableStateOf<String?>(null) }

  fun handleAuthenticatedFirebaseUser(firebaseUser: FirebaseUser) {
    coroutineScope.launch {
      isLoading = true
      errorMessage = null
      val user = repository.bindAuthenticatedFirebaseUser(firebaseUser)
      isLoading = false
      if (user != null) {
        Toast.makeText(context, "Welcome to Livo, ${user.nickname}!", Toast.LENGTH_SHORT).show()
        onLoginSuccess()
      } else {
        errorMessage = "Unable to synchronize your Livo profile. Please try again."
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
      scope = coroutineScope
    )
  }

  fun performGoogleSignIn() {
    if (isLoading) return
    errorMessage = null
    if (!FirestoreAuthManager.isFirebaseInitialized(context)) {
      errorMessage = "Cloud authentication service is unavailable. Please verify Firebase configuration."
      return
    }
    isLoading = true
    FirestoreAuthManager.onGoogleSignInClicked(
      context = context,
      credentialManager = credentialManager,
      onAuthSuccess = { firebaseUser ->
        handleAuthenticatedFirebaseUser(firebaseUser)
      },
      onAuthCancelled = {
        isLoading = false
      },
      onAuthError = { message ->
        isLoading = false
        errorMessage = message
      },
      scope = coroutineScope
    )
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          listOf(
            DarkBackground,
            Color(0xFF131535),
            DarkBackground
          )
        )
      )
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(horizontal = 28.dp, vertical = 32.dp)
    ) {
      // Top Branding Header
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(top = 36.dp)
      ) {
        LivoBrandLogo(
          size = 110.dp,
          showGlow = true
        )

        Spacer(modifier = Modifier.height(22.dp))

        Text(
          text = "Livo",
          fontSize = 40.sp,
          fontWeight = FontWeight.ExtraBold,
          color = TextPrimary,
          letterSpacing = 1.sp
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
          text = "Live Social Audio & Voice Communities",
          fontSize = 14.sp,
          color = TextSecondary,
          textAlign = TextAlign.Center
        )
      }

      // Middle status / security reassurance card
      Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated.copy(alpha = 0.85f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.padding(20.dp)
        ) {
          Text(
            text = "Global Cloud Account",
            color = TextPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "Sign in with Google to sync your permanent Livo ID, wallet, VIP status, voice rooms, and chats across devices in real time.",
            color = TextSecondary,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            lineHeight = 17.sp
          )
        }
      }

      // Authentication CTA Actions
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
      ) {
        if (!errorMessage.isNullOrBlank()) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFFEF4444).copy(alpha = 0.16f),
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = 12.dp)
          ) {
            Text(
              text = errorMessage ?: "",
              color = Color(0xFFFCA5A5),
              fontSize = 12.sp,
              textAlign = TextAlign.Center,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
          }
        }

        LivoButton(
          text = if (isCheckingAutoSignIn) "Checking Google Session..." else "Continue with Google",
          onClick = { performGoogleSignIn() },
          isLoading = isLoading || isCheckingAutoSignIn,
          containerColor = Color(0xFF4285F4),
          modifier = Modifier.testTag("google_sign_in_button")
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
          text = "By signing in, you agree to Livo's Terms of Service and Privacy Policy.",
          fontSize = 11.sp,
          color = TextTertiary,
          textAlign = TextAlign.Center,
          lineHeight = 15.sp
        )
      }
    }
  }
}
