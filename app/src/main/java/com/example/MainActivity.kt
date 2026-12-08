package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.rememberNavController
import com.example.data.model.UserThemePreferencesEntity
import com.example.ui.components.LivoBrandLogo
import com.example.ui.localization.LivoLanguageRegistry
import com.example.ui.localization.LivoStrings
import com.example.ui.localization.LocalLivoStrings
import com.example.ui.navigation.LivoNavGraph
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.LivoThemedBackgroundContainer
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
  private var deepLinkRoomNumber by mutableStateOf<Long?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    deepLinkRoomNumber = extractDeepLinkRoomNumber(intent)
    val app = application as LivoApplication
    val repository = app.repository

    setContent {
      val currentUser by repository.currentUser.collectAsState()
      val themeUid = currentUser?.id ?: "__guest__"
      val themePrefs by repository.themeAndLanguage
        .observeUserThemePreferences(themeUid)
        .collectAsState(initial = UserThemePreferencesEntity(userId = themeUid))
      val presets by repository.themeAndLanguage
        .observeEnabledThemes()
        .collectAsState(initial = emptyList())
      val activeStrings by repository.themeAndLanguage
        .observeActiveStrings()
        .collectAsState(initial = LivoStrings("en", false, LivoLanguageRegistry.defaultEnglish))

      val activePreset = remember(presets, themePrefs) {
        presets.firstOrNull { it.themeId == themePrefs.activePresetId }
          ?: presets.firstOrNull { it.baseMode == themePrefs.themeMode }
      }

      MyApplicationTheme(
        themePrefs = themePrefs,
        activePreset = activePreset
      ) {
        CompositionLocalProvider(
          LocalLivoStrings provides activeStrings,
          LocalLayoutDirection provides activeStrings.layoutDirection
        ) {
          var isSplashDone by remember { mutableStateOf(false) }

          LaunchedEffect(Unit) {
            delay(850)
            isSplashDone = true
          }

          LivoThemedBackgroundContainer(modifier = Modifier.fillMaxSize()) {
            AnimatedContent(
              targetState = isSplashDone,
              transitionSpec = { fadeIn(tween(400)) togetherWith fadeOut(tween(300)) },
              label = "splash_transition"
            ) { showApp ->
              if (!showApp) {
                SplashScreenView()
              } else {
                val navController = rememberNavController()
                LivoNavGraph(
                  navController = navController,
                  repository = repository,
                  deepLinkRoomNumber = deepLinkRoomNumber,
                  onClearDeepLink = { deepLinkRoomNumber = null }
                )
              }
            }
          }
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    extractDeepLinkRoomNumber(intent)?.let { roomNum ->
      deepLinkRoomNumber = roomNum
    }
  }

  private fun extractDeepLinkRoomNumber(intent: Intent?): Long? {
    val uri = intent?.data ?: return null
    if (uri.scheme != "livo" || uri.host != "room") return null
    val segment = uri.lastPathSegment ?: return null
    return segment.toLongOrNull()
  }
}

@Composable
fun SplashScreenView() {
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .fillMaxSize()
      .background(DarkBackground)
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center
    ) {
      LivoBrandLogo(
        size = 130.dp,
        showGlow = true
      )
      Spacer(modifier = Modifier.height(24.dp))
      Text(
        text = "Livo",
        color = TextPrimary,
        fontSize = 32.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 1.sp
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "Live Social Audio & Voice Communities",
        color = TextSecondary,
        fontSize = 12.sp
      )
    }
  }
}
