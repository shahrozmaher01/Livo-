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

  Scaffold(
    containerColor = themeState.screenContainerColor,
    topBar = {
      TopAppBar(
        title = { Text(livoStr("profile_themes", "Themes & Colors"), fontWeight = FontWeight.Bold) },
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
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
          border = BorderStroke(0.8.dp, themeState.borderColor)
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
            Text(
              text = "Color Theme Palettes",
              fontWeight = FontWeight.Bold,
              fontSize = 15.sp,
              color = MaterialTheme.colorScheme.onSurface
            )
            Text(
              text = "Choose a color palette applied across Home, Chats, Profile, Rankings, and Reels. Room wallpapers can still be changed inside each voice room.",
              fontSize = 12.sp,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val palettes = remember {
              listOf(
                Triple("Midnight Violet", 0xFF060714L, 0xFF1E1046L),
                Triple("Ocean Deep", 0xFF021627L, 0xFF093A5BL),
                Triple("Emerald Dusk", 0xFF041C16L, 0xFF0F3D2EL),
                Triple("Crimson Velvet", 0xFF230714L, 0xFF470D28L),
                Triple("Royal Amber", 0xFF1F1304L, 0xFF3E2608L)
              )
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              items(palettes) { (name, c1, c2) ->
                val isSelected = prefs.customBgPrimaryHex == c1 && prefs.customBgSecondaryHex == c2
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  modifier = Modifier
                    .clickable {
                      scope.launch {
                        repository.themeAndLanguage.saveUserThemePrefs(
                          prefs.copy(
                            userId = userId,
                            themeMode = "CUSTOM",
                            customBgType = "GRADIENT",
                            customBgPrimaryHex = c1,
                            customBgSecondaryHex = c2,
                            bgBase64 = "",
                            customBackgroundUrl = "",
                            applyScope = "WHOLE_APP"
                          )
                        )
                        Toast.makeText(context, "Applied $name palette", Toast.LENGTH_SHORT).show()
                      }
                    }
                    .testTag("theme_palette_${name.lowercase().replace(' ', '_')}")
                ) {
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                      .size(58.dp)
                      .clip(RoundedCornerShape(14.dp))
                      .background(Brush.verticalGradient(listOf(Color(c1), Color(c2))))
                      .border(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) LivoGold else themeState.borderColor,
                        shape = RoundedCornerShape(14.dp)
                      )
                  ) {
                    if (isSelected) {
                      Icon(Icons.Default.Check, contentDescription = "Selected", tint = LivoGold, modifier = Modifier.size(20.dp))
                    }
                  }
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(name.split(" ").first(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
              }
            }

            OutlinedButton(
              onClick = {
                scope.launch {
                  val res = repository.themeAndLanguage.resetThemeToDefault()
                  res.onSuccess {
                    Toast.makeText(context, "Reset to default MILO theme", Toast.LENGTH_SHORT).show()
                  }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Reset failed", Toast.LENGTH_SHORT).show()
                  }
                }
              },
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("reset_default_theme_button")
            ) {
              Text("Reset to default colors", fontSize = 12.5.sp)
            }
          }
        }
      }

      item {
        Text("MILO Theme Store", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.onBackground)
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
                text = if (preset.isFree || preset.coinPrice <= 0L) "Free" else "${preset.coinPrice} Coins",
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
              modifier = Modifier.heightIn(min = 48.dp)
            ) {
              Text(if (isActive) "Active" else "Apply", fontSize = 12.sp)
            }
          }
        }
      }
    }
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
