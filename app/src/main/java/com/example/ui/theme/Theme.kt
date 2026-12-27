package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.example.R
import com.example.data.media.LivoImageProcessor
import com.example.data.model.AppThemePresetEntity
import com.example.data.model.UserThemePreferencesEntity
import com.example.ui.components.LivoMediaImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LivoThemeRuntimeState(
  val themeMode: String = "BLACK", // WHITE, BLACK, CUSTOM
  val isLightMode: Boolean = false,
  val backgroundStart: Color = DarkBackground,
  val backgroundEnd: Color = Color(0xFF14102C),
  val cardSurface: Color = DarkSurfaceCard,
  val textPrimary: Color = TextPrimary,
  val textSecondary: Color = TextSecondary,
  val customBackgroundUrl: String = "",
  val customBgType: String = "SOLID",
  val brightness: Float = 0.72f,
  val overlayAlpha: Float = 0.85f,
  val blurDp: Float = 0f,
  val imageFitMode: String = "CROP",
  val userId: String = "",
  val bgHash: String = ""
) {
  val hasCustomWallpaper: Boolean
    get() = customBackgroundUrl.isNotBlank() || bgHash.isNotBlank()

  val screenContainerColor: Color
    get() = when {
      hasCustomWallpaper -> Color.Transparent
      isLightMode -> Color(0xFFF8FAFC)
      else -> Color.Transparent
    }

  val topBarContainerColor: Color
    get() = when {
      hasCustomWallpaper && isLightMode -> Color.White.copy(alpha = 0.82f)
      hasCustomWallpaper -> Color(0xFF0A0D1C).copy(alpha = 0.72f)
      isLightMode -> Color.White
      else -> Color(0x990A0318)
    }

  val cardColor: Color
    get() = when {
      hasCustomWallpaper && isLightMode -> Color.White.copy(alpha = 0.88f)
      hasCustomWallpaper -> cardSurface.copy(alpha = 0.84f)
      isLightMode -> Color.White
      else -> cardSurface.copy(alpha = 0.80f)
    }

  val elevatedCardColor: Color
    get() = when {
      hasCustomWallpaper && isLightMode -> Color(0xFFF1F5F9).copy(alpha = 0.90f)
      hasCustomWallpaper -> DarkSurfaceElevated.copy(alpha = 0.86f)
      isLightMode -> Color(0xFFF1F5F9)
      else -> DarkSurfaceElevated.copy(alpha = 0.84f)
    }

  val borderColor: Color
    get() = if (isLightMode) Color(0xFFCBD5E1) else DarkSurfaceBorder

  val bottomBarColor: Color
    get() = when {
      hasCustomWallpaper && isLightMode -> Color.White.copy(alpha = 0.92f)
      hasCustomWallpaper -> Color(0xE6070A14)
      isLightMode -> Color.White
      else -> Color.Transparent
    }
}

val LocalLivoThemeState = staticCompositionLocalOf { LivoThemeRuntimeState() }

private fun buildDarkLivoColorScheme(
  primary: Color = LivoViolet,
  secondary: Color = LivoCyan,
  bg: Color = DarkBackground,
  surface: Color = DarkSurfaceCard
) = darkColorScheme(
  primary = primary,
  onPrimary = TextPrimary,
  primaryContainer = DarkSurfaceElevated,
  onPrimaryContainer = LivoVioletLight,
  secondary = secondary,
  onSecondary = DarkBackground,
  secondaryContainer = surface,
  onSecondaryContainer = LivoCyanLight,
  tertiary = LivoGold,
  onTertiary = DarkBackground,
  tertiaryContainer = surface,
  onTertiaryContainer = LivoGoldLight,
  background = bg,
  onBackground = TextPrimary,
  surface = surface,
  onSurface = TextPrimary,
  surfaceVariant = DarkSurfaceElevated,
  onSurfaceVariant = TextSecondary,
  outline = DarkSurfaceBorder,
  error = LivoRose,
  onError = TextPrimary
)

private fun buildLightLivoColorScheme(
  primary: Color = Color(0xFF6D28D9),
  secondary: Color = Color(0xFF0891B2),
  bg: Color = Color(0xFFF8FAFC),
  surface: Color = Color(0xFFFFFFFF)
) = lightColorScheme(
  primary = primary,
  onPrimary = Color.White,
  primaryContainer = Color(0xFFEDE9FE),
  onPrimaryContainer = Color(0xFF4C1D95),
  secondary = secondary,
  onSecondary = Color.White,
  secondaryContainer = Color(0xFFE0F2FE),
  onSecondaryContainer = Color(0xFF164E63),
  tertiary = Color(0xFFD97706),
  onTertiary = Color.White,
  tertiaryContainer = Color(0xFFFEF3C7),
  onTertiaryContainer = Color(0xFF78350F),
  background = bg,
  onBackground = Color(0xFF0F172A),
  surface = surface,
  onSurface = Color(0xFF0F172A),
  surfaceVariant = Color(0xFFF1F5F9),
  onSurfaceVariant = Color(0xFF475569),
  outline = Color(0xFFCBD5E1),
  error = Color(0xFFDC2626),
  onError = Color.White
)

fun resolveLivoThemeState(
  prefs: UserThemePreferencesEntity?,
  preset: AppThemePresetEntity?
): LivoThemeRuntimeState {
  val mode = prefs?.themeMode ?: preset?.baseMode ?: "BLACK"
  val isWhite = mode == "WHITE" || (mode == "CUSTOM" && prefs?.customBgType != "IMAGE" && prefs?.activePresetId == "theme_light_mode")
  val bgStart = when {
    mode == "WHITE" && preset?.baseMode == "WHITE" -> Color(preset.backgroundStartHex)
    mode == "WHITE" -> Color(0xFFF8FAFC)
    mode == "CUSTOM" && prefs != null -> Color(prefs.customBgPrimaryHex)
    preset != null -> Color(preset.backgroundStartHex)
    else -> DarkBackground
  }
  val bgEnd = when {
    mode == "WHITE" && preset?.baseMode == "WHITE" -> Color(preset.backgroundEndHex)
    mode == "WHITE" -> Color(0xFFE2E8F0)
    mode == "CUSTOM" && prefs != null -> Color(prefs.customBgSecondaryHex)
    preset != null -> Color(preset.backgroundEndHex)
    else -> Color(0xFF14102C)
  }
  val card = when {
    isWhite -> Color(0xFFFFFFFF)
    preset != null -> Color(preset.cardSurfaceHex)
    else -> DarkSurfaceCard
  }
  val resolvedBgSource = if (mode == "CUSTOM") {
    prefs?.bgBase64?.ifBlank { prefs.customBackgroundUrl }.orEmpty()
  } else {
    preset?.backgroundImageUrl.orEmpty()
  }
  return LivoThemeRuntimeState(
    themeMode = mode,
    isLightMode = isWhite,
    backgroundStart = bgStart,
    backgroundEnd = bgEnd,
    cardSurface = card,
    textPrimary = if (isWhite) Color(0xFF0F172A) else TextPrimary,
    textSecondary = if (isWhite) Color(0xFF475569) else TextSecondary,
    customBackgroundUrl = resolvedBgSource,
    customBgType = if (mode == "CUSTOM") prefs?.customBgType ?: "SOLID" else "GRADIENT",
    brightness = prefs?.backgroundBrightness ?: 0.72f,
    overlayAlpha = prefs?.overlayAlpha ?: 0.85f,
    blurDp = prefs?.blurIntensity ?: 0f,
    imageFitMode = prefs?.imageFitMode ?: "CROP",
    userId = prefs?.userId.orEmpty(),
    bgHash = if (mode == "CUSTOM") prefs?.bgHash.orEmpty() else ""
  )
}

@Composable
fun MyApplicationTheme(
  themePrefs: UserThemePreferencesEntity? = null,
  activePreset: AppThemePresetEntity? = null,
  darkTheme: Boolean = true,
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit,
) {
  val runtimeState = resolveLivoThemeState(themePrefs, activePreset)
  val primary = activePreset?.let { Color(it.primaryColorHex) } ?: LivoViolet
  val secondary = activePreset?.let { Color(it.secondaryColorHex) } ?: LivoCyan

  val colorScheme = if (runtimeState.isLightMode) {
    buildLightLivoColorScheme(
      primary = primary,
      secondary = secondary,
      bg = runtimeState.backgroundStart,
      surface = runtimeState.cardSurface
    )
  } else {
    buildDarkLivoColorScheme(
      primary = primary,
      secondary = secondary,
      bg = runtimeState.backgroundStart,
      surface = runtimeState.cardSurface
    )
  }

  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window
      if (window != null) {
        @Suppress("DEPRECATION")
        window.statusBarColor = runtimeState.backgroundStart.toArgb()
        @Suppress("DEPRECATION")
        window.navigationBarColor = runtimeState.backgroundStart.toArgb()
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = runtimeState.isLightMode
        WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = runtimeState.isLightMode
      }
    }
  }

  CompositionLocalProvider(LocalLivoThemeState provides runtimeState) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = Typography,
      content = content
    )
  }
}

@Composable
fun LivoThemedBackgroundContainer(
  modifier: Modifier = Modifier,
  content: @Composable BoxScope.() -> Unit
) {
  val context = LocalContext.current
  val state = LocalLivoThemeState.current
  val scale = when (state.imageFitMode) {
    "FIT" -> ContentScale.Fit
    "CENTER" -> ContentScale.Inside
    else -> ContentScale.Crop
  }

  val diskCachedBitmap by produceState<Bitmap?>(initialValue = null, key1 = state.userId, key2 = state.bgHash, key3 = state.customBackgroundUrl) {
    value = if (state.themeMode == "CUSTOM" && state.userId.isNotBlank() && state.bgHash.isNotBlank()) {
      withContext(Dispatchers.IO) {
        LivoImageProcessor.loadThemeWallpaperCache(context, state.userId, state.bgHash)
      }
    } else null
  }

  val scrimAlpha = remember(state.customBgType, state.overlayAlpha, state.isLightMode) {
    if (state.customBgType == "IMAGE") {
      // Ensure at least 40% dark scrim over custom photo backgrounds so UI stays readable
      state.overlayAlpha.coerceIn(0.40f, 0.80f)
    } else if (state.isLightMode) {
      (1f - state.overlayAlpha * 0.55f).coerceIn(0.15f, 0.75f)
    } else {
      (1f - state.overlayAlpha * 0.65f).coerceIn(0.40f, 0.85f)
    }
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(Brush.verticalGradient(listOf(state.backgroundStart, state.backgroundEnd)))
  ) {
    val activeBgModel = state.customBackgroundUrl
    if (activeBgModel.isNotBlank() || diskCachedBitmap != null) {
      val bgMod = Modifier
        .fillMaxSize()
        .alpha(state.brightness.coerceIn(0.2f, 1f))
        .then(if (state.blurDp > 0.5f) Modifier.blur(state.blurDp.dp) else Modifier)
      if (diskCachedBitmap != null) {
        Image(
          bitmap = diskCachedBitmap!!.asImageBitmap(),
          contentDescription = null,
          contentScale = scale,
          modifier = bgMod
        )
      } else {
        LivoMediaImage(
          model = activeBgModel,
          contentDescription = null,
          contentScale = scale,
          modifier = bgMod
        )
      }
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            if (state.isLightMode && state.customBgType != "IMAGE") Color.White.copy(alpha = scrimAlpha)
            else Color.Black.copy(alpha = scrimAlpha)
          )
      )
    } else if (!state.isLightMode) {
      Image(
        painter = painterResource(id = R.drawable.bg_milo_global_dark),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )
    }
    content()
  }
}
