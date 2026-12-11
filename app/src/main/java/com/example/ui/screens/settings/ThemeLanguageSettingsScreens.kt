package com.example.ui.screens.settings

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.border
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextOverflow
import com.example.data.media.LivoImagePreset
import com.example.data.model.UserThemePreferencesEntity
import com.example.data.repository.LivoRepository
import com.example.ui.components.ImageCropDialog
import com.example.ui.components.LivoMediaImage
import com.example.ui.localization.LivoLanguageRegistry
import com.example.ui.localization.livoStr
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeCustomizationScreen(
  repository: LivoRepository,
  onBackClick: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val themeState = LocalLivoThemeState.current
  val currentUser by repository.currentUser.collectAsState()
  val userId = currentUser?.id ?: "__guest__"
  val prefs by repository.themeAndLanguage
    .observeUserThemePreferences(userId)
    .collectAsState(initial = UserThemePreferencesEntity(userId = userId))
  val presets by repository.themeAndLanguage.observeEnabledThemes().collectAsState(initial = emptyList())

  var pendingBgUri by remember { mutableStateOf<Uri?>(null) }
  var isCompressingBg by remember { mutableStateOf(false) }
  var isApplyingBg by remember { mutableStateOf(false) }
  var stagedBgBase64 by remember { mutableStateOf<String?>(null) }
  var stagedBgHash by remember { mutableStateOf("") }
  var stagedSizeKb by remember { mutableIntStateOf(0) }

  val bgPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      pendingBgUri = uri
    }
  }

  Scaffold(
    containerColor = themeState.screenContainerColor,
    topBar = {
      TopAppBar(
        title = { Text(livoStr("profile_themes", "Themes & Appearance"), fontWeight = FontWeight.Bold) },
        navigationIcon = {
          IconButton(onClick = onBackClick, modifier = Modifier.size(48.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = themeState.topBarContainerColor)
      )
    }
  ) { padding ->
    LazyColumn(
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
    ) {
      item {
        Text("Base Appearance Mode", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.onBackground)
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          listOf(
            Triple("WHITE", "Light Mode", Icons.Default.LightMode),
            Triple("BLACK", "Dark Mode", Icons.Default.DarkMode),
            Triple("CUSTOM", "Custom BG", Icons.Default.Wallpaper)
          ).forEach { (mode, label, icon) ->
            val selected = prefs.themeMode == mode
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else themeState.cardColor,
              border = BorderStroke(if (selected) 1.5.dp else 0.8.dp, if (selected) MaterialTheme.colorScheme.primary else themeState.borderColor),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 68.dp)
                .clickable {
                  scope.launch {
                    repository.themeAndLanguage.saveUserThemePrefs(
                      prefs.copy(userId = userId, themeMode = mode)
                    )
                  }
                }
                .testTag("theme_mode_$mode")
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(10.dp)
              ) {
                Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(4.dp))
                Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
              }
            }
          }
        }
      }

      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
          border = BorderStroke(0.8.dp, themeState.borderColor)
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
            Text("Custom App Background & Live Preview", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            val previewBgSource = stagedBgBase64?.takeIf { it.isNotBlank() }
              ?: prefs.bgBase64.ifBlank { prefs.customBackgroundUrl }
            val hasStaged = !stagedBgBase64.isNullOrBlank()
            val scrimAlpha = prefs.overlayAlpha.coerceIn(0.40f, 0.80f)

            // Live miniature phone preview BEFORE applying
            Row(
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.fillMaxWidth()
            ) {
              Box(
                modifier = Modifier
                  .width(126.dp)
                  .height(216.dp)
                  .clip(RoundedCornerShape(18.dp))
                  .border(2.dp, if (hasStaged) LivoCyan else themeState.borderColor, RoundedCornerShape(18.dp))
                  .background(Brush.verticalGradient(listOf(Color(prefs.customBgPrimaryHex), Color(prefs.customBgSecondaryHex))))
              ) {
                if (previewBgSource.isNotBlank()) {
                  LivoMediaImage(
                    model = previewBgSource,
                    contentDescription = "Wallpaper Live Preview",
                    contentScale = ContentScale.Crop,
                    alpha = prefs.backgroundBrightness.coerceIn(0.25f, 1f),
                    modifier = Modifier.fillMaxSize()
                  )
                  Box(
                    modifier = Modifier
                      .fillMaxSize()
                      .background(Color.Black.copy(alpha = scrimAlpha))
                  )
                }
                // Simulated UI inside phone preview
                Column(
                  verticalArrangement = Arrangement.SpaceBetween,
                  modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp)
                ) {
                  Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xBB0A0D1C),
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Text(
                      text = if (hasStaged) "Preview ($stagedSizeKb KB)" else if (previewBgSource.isNotBlank()) "Active Theme" else "Default Dark",
                      color = Color.White,
                      fontSize = 9.sp,
                      fontWeight = FontWeight.Bold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                  }
                  Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xCC13152A),
                    border = BorderStroke(0.8.dp, LivoViolet.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                      Text("Live Voice Room", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                      Text("40% dark scrim protects readability", color = LivoCyanLight, fontSize = 8.sp)
                    }
                  }
                }
              }

              Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
              ) {
                Button(
                  onClick = {
                    bgPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                  },
                  enabled = !isCompressingBg && !isApplyingBg,
                  modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp).testTag("choose_gallery_bg_button")
                ) {
                  if (isCompressingBg) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Preparing...", fontSize = 12.sp)
                  } else {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Choose from gallery", fontSize = 12.sp)
                  }
                }

                Button(
                  onClick = {
                    val b64 = stagedBgBase64 ?: return@Button
                    isApplyingBg = true
                    scope.launch {
                      val res = repository.themeAndLanguage.applyCustomWallpaperBase64(
                        bgBase64DataUri = b64,
                        bgHash = stagedBgHash,
                        brightness = prefs.backgroundBrightness,
                        overlayAlpha = 0.40f,
                        blurIntensity = prefs.blurIntensity,
                        imageFitMode = prefs.imageFitMode,
                        applyScope = "WHOLE_APP"
                      )
                      isApplyingBg = false
                      res.onSuccess {
                        stagedBgBase64 = null
                        stagedBgHash = ""
                        stagedSizeKb = 0
                        Toast.makeText(context, "Custom background applied across Livo!", Toast.LENGTH_SHORT).show()
                      }.onFailure { err ->
                        Toast.makeText(context, err.message ?: "Failed to save custom background", Toast.LENGTH_LONG).show()
                      }
                    }
                  },
                  enabled = hasStaged && !isApplyingBg && !isCompressingBg,
                  colors = ButtonDefaults.buttonColors(containerColor = SpeakingGreen, contentColor = Color.White),
                  modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp).testTag("apply_custom_bg_button")
                ) {
                  if (isApplyingBg) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Applying...", fontSize = 12.sp)
                  } else {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Apply", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                  }
                }

                OutlinedButton(
                  onClick = {
                    stagedBgBase64 = null
                    stagedBgHash = ""
                    stagedSizeKb = 0
                    isApplyingBg = true
                    scope.launch {
                      val res = repository.themeAndLanguage.resetThemeToDefault()
                      isApplyingBg = false
                      res.onSuccess {
                        Toast.makeText(context, "Reset to default Livo theme", Toast.LENGTH_SHORT).show()
                      }.onFailure { err ->
                        Toast.makeText(context, err.message ?: "Reset failed", Toast.LENGTH_SHORT).show()
                      }
                    }
                  },
                  enabled = !isApplyingBg && !isCompressingBg,
                  modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp).testTag("reset_default_bg_button")
                ) {
                  Text("Reset to default", fontSize = 12.sp)
                }
              }
            }

            Text("Quick Solid / Gradient Palettes", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val palettes = remember {
              listOf(
                Triple("Midnight Violet", 0xFF060714L, 0xFF1E1046L),
                Triple("Ocean Deep", 0xFF021627L, 0xFF093A5BL),
                Triple("Emerald Dusk", 0xFF041C16L, 0xFF0F3D2EL),
                Triple("Crimson Velvet", 0xFF230714L, 0xFF470D28L),
                Triple("Royal Amber", 0xFF1F1304L, 0xFF3E2608L)
              )
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(palettes) { (name, c1, c2) ->
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.verticalGradient(listOf(Color(c1), Color(c2))))
                    .clickable {
                      scope.launch {
                        repository.themeAndLanguage.saveUserThemePrefs(
                          prefs.copy(
                            userId = userId,
                            themeMode = "CUSTOM",
                            customBgType = "GRADIENT",
                            customBgPrimaryHex = c1,
                            customBgSecondaryHex = c2
                          )
                        )
                      }
                    }
                ) {
                  Text(name.take(3), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
              }
            }

            Text("Brightness: ${(prefs.backgroundBrightness * 100).toInt()}%", fontSize = 12.sp)
            Slider(
              value = prefs.backgroundBrightness,
              onValueChange = { v ->
                scope.launch {
                  repository.themeAndLanguage.saveUserThemePrefs(prefs.copy(userId = userId, backgroundBrightness = v))
                }
              },
              valueRange = 0.25f..1f
            )

            Text("Dark Scrim Overlay: ${(prefs.overlayAlpha.coerceIn(0.40f, 0.80f) * 100).toInt()}%", fontSize = 12.sp)
            Slider(
              value = prefs.overlayAlpha.coerceIn(0.40f, 0.80f),
              onValueChange = { v ->
                scope.launch {
                  repository.themeAndLanguage.saveUserThemePrefs(prefs.copy(userId = userId, overlayAlpha = v))
                }
              },
              valueRange = 0.40f..0.80f
            )

            Text("Blur: ${prefs.blurIntensity.toInt()} dp", fontSize = 12.sp)
            Slider(
              value = prefs.blurIntensity,
              onValueChange = { v ->
                scope.launch {
                  repository.themeAndLanguage.saveUserThemePrefs(prefs.copy(userId = userId, blurIntensity = v))
                }
              },
              valueRange = 0f..20f
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              listOf("CROP", "FIT", "CENTER").forEach { fit ->
                FilterChip(
                  selected = prefs.imageFitMode == fit,
                  onClick = {
                    scope.launch {
                      repository.themeAndLanguage.saveUserThemePrefs(prefs.copy(userId = userId, imageFitMode = fit))
                    }
                  },
                  label = { Text(fit, fontSize = 11.sp) }
                )
              }
            }

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth()
            ) {
              Text("Apply to Whole App", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
              Switch(
                checked = prefs.applyScope == "WHOLE_APP",
                onCheckedChange = { checked ->
                  scope.launch {
                    repository.themeAndLanguage.saveUserThemePrefs(
                      prefs.copy(userId = userId, applyScope = if (checked) "WHOLE_APP" else "PER_SCREEN")
                    )
                  }
                }
              )
            }
          }
        }
      }

      item {
        Text("Livo Theme Store", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.onBackground)
      }

      items(presets, key = { it.themeId }) { preset ->
        val isActive = prefs.activePresetId == preset.themeId
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
          border = BorderStroke(if (isActive) 1.5.dp else 0.8.dp, if (isActive) LivoGold else themeState.borderColor),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(12.dp)
          ) {
            Box(
              modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.linearGradient(listOf(Color(preset.backgroundStartHex), Color(preset.primaryColorHex))))
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(preset.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
              Text(
                text = "${preset.baseMode} • ${if (preset.isFree || preset.coinPrice <= 0L) "Free" else "${preset.coinPrice} Coins"}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp
              )
            }
            Button(
              onClick = {
                scope.launch {
                  repository.themeAndLanguage.applyPreset(preset.themeId)
                  Toast.makeText(context, "Applied ${preset.name}", Toast.LENGTH_SHORT).show()
                }
              },
              modifier = Modifier.heightIn(min = 44.dp)
            ) {
              Text(if (isActive) "Active" else "Apply", fontSize = 12.sp)
            }
          }
        }
      }
    }
  }

  if (pendingBgUri != null) {
    ImageCropDialog(
      sourceUri = pendingBgUri!!,
      title = "Crop App Background (9:16)",
      isCircularPreview = false,
      aspectRatio = 9f / 16f,
      onCropped = { croppedUri ->
        pendingBgUri = null
        isCompressingBg = true
        scope.launch {
          val encoded = repository.encodeImageWithPreset(croppedUri, LivoImagePreset.APP_BACKGROUND)
          isCompressingBg = false
          encoded.onSuccess { res ->
            stagedBgBase64 = res.dataUri
            stagedBgHash = res.hash
            stagedSizeKb = (res.base64ByteSize / 1024).coerceAtLeast(1)
            Toast.makeText(context, "Preview ready (${stagedSizeKb} KB). Tap Apply to save!", Toast.LENGTH_SHORT).show()
          }.onFailure { err ->
            Toast.makeText(context, err.message ?: "Failed to process background image", Toast.LENGTH_LONG).show()
          }
        }
      },
      onDismiss = { pendingBgUri = null }
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguageSettingsScreen(
  repository: LivoRepository,
  onBackClick: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val themeState = LocalLivoThemeState.current
  val languages by repository.themeAndLanguage.observeEnabledLanguages().collectAsState(initial = emptyList())
  val activeCode by repository.themeAndLanguage.activeLanguageCode.collectAsState()

  Scaffold(
    containerColor = themeState.screenContainerColor,
    topBar = {
      TopAppBar(
        title = { Text(livoStr("profile_language", "App Language"), fontWeight = FontWeight.Bold) },
        navigationIcon = {
          IconButton(onClick = onBackClick, modifier = Modifier.size(48.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
        actions = {
          TextButton(onClick = {
            scope.launch {
              val res = repository.themeAndLanguage.useDeviceDefaultLanguage()
              Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
            }
          }) {
            Text("Auto", fontWeight = FontWeight.Bold)
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
      )
    }
  ) { padding ->
    LazyColumn(
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
    ) {
      items(languages, key = { it.languageCode }) { lang ->
        val spec = LivoLanguageRegistry.supportedLanguages.firstOrNull { it.code == lang.languageCode }
        val isSelected = activeCode == lang.languageCode
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
          border = BorderStroke(if (isSelected) 1.5.dp else 0.7.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
          modifier = Modifier
            .fillMaxWidth()
            .clickable {
              scope.launch {
                val res = repository.themeAndLanguage.switchLanguage(lang.languageCode)
                Toast.makeText(context, res.fold({ it }, { it.message ?: "Failed" }), Toast.LENGTH_SHORT).show()
              }
            }
            .testTag("lang_option_${lang.languageCode}")
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(spec?.flagEmoji ?: "🌐", fontSize = 24.sp)
              Spacer(modifier = Modifier.width(12.dp))
              Column {
                Text("${lang.nativeName} (${lang.englishName})", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(
                  text = "${lang.languageCode.uppercase()} • ${if (lang.isRtl) "RTL Layout" else "LTR Layout"} • ${lang.completionPercent}%",
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  fontSize = 11.sp
                )
              }
            }
            if (isSelected) {
              Icon(Icons.Default.CheckCircle, contentDescription = "Selected", tint = SpeakingGreen)
            }
          }
        }
      }
    }
  }
}
