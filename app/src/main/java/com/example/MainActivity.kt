package com.example

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.example.ui.screens.gaming.CasinoColors
import com.example.ui.screens.gaming.CinzelDisplayFont
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.LivoThemedBackgroundContainer
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.delay

fun configureAppCheck(context: Context, intent: Intent? = null) {
  try {
    if (FirebaseApp.getApps(context).isEmpty()) {
      FirebaseApp.initializeApp(context) ?: return
    }
    val appCheck = Firebase.appCheck
    if (BuildConfig.DEBUG) {
      intent?.getStringExtra("FIREBASE_APPCHECK_DEBUG_TOKEN")?.let { token ->
        if (token.isNotBlank()) {
          val key = FirebaseApp.getInstance().persistenceKey
          context.getSharedPreferences(
            "com.google.firebase.appcheck.debug.store.$key",
            Context.MODE_PRIVATE
          )
            .edit()
            .putString("com.google.firebase.appcheck.debug.DEBUG_SECRET", token)
            .commit()
        }
      }
      appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
    } else {
      val siteKeyId = context.resources.getIdentifier(
        "recaptcha_site_key",
        "string",
        context.packageName
      )
      if (siteKeyId != 0) {
        appCheck.installAppCheckProviderFactory(
          RecaptchaAppCheckProviderFactory.getInstance(context.getString(siteKeyId))
        )
      } else {
        Log.e("AppCheck", "Missing recaptcha_site_key string resource for release App Check")
      }
    }
  } catch (e: Exception) {
    Log.w("AppCheck", "AppCheck configuration skipped: ${e.message}")
  }
}

class MainActivity : ComponentActivity() {
  private var deepLinkRoomNumber by mutableStateOf<Long?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    configureAppCheck(this, intent)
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
            delay(250)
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
      .background(
        Brush.verticalGradient(
          listOf(Color(0xFF210A3E), Color(0xFF10051F), Color(0xFF06030C))
        )
      )
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(126.dp)
          .clip(CircleShape)
          .background(
            Brush.radialGradient(
              listOf(Color(0xFF4B167F), Color(0xFF17072B))
            )
          )
          .border(2.2.dp, CasinoColors.GoldVerticalGradient, CircleShape)
      ) {
        Icon(
          painter = painterResource(id = R.drawable.ic_crown),
          contentDescription = "LIVO Royal Crown",
          tint = CasinoColors.GoldBright,
          modifier = Modifier.size(66.dp)
        )
      }
      Spacer(modifier = Modifier.height(22.dp))
      Text(
        text = "LIVO",
        fontFamily = CinzelDisplayFont,
        color = CasinoColors.GoldBright,
        fontSize = 38.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 5.sp
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "ROYAL GAMING & LIVE VOICE",
        color = CasinoColors.MutedText,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 2.sp
      )
    }
  }
}
