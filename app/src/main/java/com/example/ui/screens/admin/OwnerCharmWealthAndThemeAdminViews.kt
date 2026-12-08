package com.example.ui.screens.admin

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppThemePresetEntity
import com.example.data.model.LevelSystemSettingsEntity
import com.example.data.repository.LivoRepository
import com.example.ui.screens.enterprise.*
import kotlinx.coroutines.launch

@Composable
fun OwnerCharmWealthAdminView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val settings by repository.charmWealthLevels.observeSettings().collectAsState(initial = LevelSystemSettingsEntity())
  val allUsers by repository.observeAllUsers().collectAsState(initial = emptyList())
  val topCharm by repository.charmWealthLevels.observeTopCharmProgress().collectAsState(initial = emptyList())
  val topWealth by repository.charmWealthLevels.observeTopWealthProgress().collectAsState(initial = emptyList())

  var charmRatio by remember(settings) { mutableStateOf(settings.charmPointsPerCoinReceived.toString()) }
  var wealthRatio by remember(settings) { mutableStateOf(settings.wealthPointsPerCoinSpent.toString()) }
  var excludeRefunded by remember(settings) { mutableStateOf(settings.excludeRefundedGifts) }
  var animEnabled by remember(settings) { mutableStateOf(settings.levelUpAnimationEnabled) }

  var targetLivoId by remember { mutableStateOf("") }
  var adjustSystem by remember { mutableStateOf("CHARM") }
  var adjustDelta by remember { mutableStateOf("1000") }
  var adjustReason by remember { mutableStateOf("Owner bonus adjustment") }

  var editLevelSystem by remember { mutableStateOf("CHARM") }
  var editLevelNumber by remember { mutableStateOf("10") }
  var editLevelThreshold by remember { mutableStateOf("5000") }
  var editLevelRewardSummary by remember { mutableStateOf("") }

  LazyColumn(
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    item {
      EnterpriseSectionBanner(
        title = "100-Level Charm & Wealth Admin",
        subtitle = "Configure Charm & Wealth scoring ratios, thresholds (Lv.1–100), manual adjustments, seasonal resets & export.",
        badgeText = "Lv.100",
        icon = Icons.Default.EmojiEvents
      )
    }

    item {
      Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
          Text("Scoring Rules & Safeguards", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = charmRatio, onValueChange = { charmRatio = it }, label = { Text("Charm / Coin") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
            OutlinedTextField(value = wealthRatio, onValueChange = { wealthRatio = it }, label = { Text("Wealth / Coin") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
          }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Exclude Refunded/Cancelled Gifts", color = EnterpriseColors.TextMain, fontSize = 12.5.sp)
            Switch(checked = excludeRefunded, onCheckedChange = { excludeRefunded = it })
          }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Level-Up Celebration Banner", color = EnterpriseColors.TextMain, fontSize = 12.5.sp)
            Switch(checked = animEnabled, onCheckedChange = { animEnabled = it })
          }
          Button(
            onClick = {
              scope.launch {
                val res = repository.charmWealthLevels.saveSettings(
                  settings.copy(
                    charmPointsPerCoinReceived = charmRatio.toDoubleOrNull() ?: 1.0,
                    wealthPointsPerCoinSpent = wealthRatio.toDoubleOrNull() ?: 1.0,
                    excludeRefundedGifts = excludeRefunded,
                    levelUpAnimationEnabled = animEnabled
                  )
                )
                Toast.makeText(context, res.getOrDefault("Saved"), Toast.LENGTH_SHORT).show()
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
          ) { Text("Save Scoring Rules", fontWeight = FontWeight.Bold) }
        }
      }
    }

    item {
      Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
          Text("Adjust User Charm / Wealth Points", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = adjustSystem == "CHARM", onClick = { adjustSystem = "CHARM" }, label = { Text("CHARM") })
            FilterChip(selected = adjustSystem == "WEALTH", onClick = { adjustSystem = "WEALTH" }, label = { Text("WEALTH") })
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = targetLivoId, onValueChange = { targetLivoId = it }, label = { Text("User Livo ID") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
            OutlinedTextField(value = adjustDelta, onValueChange = { adjustDelta = it }, label = { Text("+/- Points") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
          }
          OutlinedTextField(value = adjustReason, onValueChange = { adjustReason = it }, label = { Text("Reason") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
          Button(
            onClick = {
              val user = allUsers.firstOrNull { it.livoId.toString() == targetLivoId.trim() }
              if (user == null) {
                Toast.makeText(context, "User Livo ID not found", Toast.LENGTH_SHORT).show()
                return@Button
              }
              scope.launch {
                val res = repository.charmWealthLevels.adminAdjustPoints(
                  targetUserId = user.id,
                  systemType = adjustSystem,
                  delta = adjustDelta.toLongOrNull() ?: 0L,
                  reason = adjustReason
                )
                Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
          ) { Text("Apply Adjustment", fontWeight = FontWeight.Bold) }
        }
      }
    }

    item {
      Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
          Text("Edit Tier Threshold (Lv.1–100) & Export", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = editLevelSystem == "CHARM", onClick = { editLevelSystem = "CHARM" }, label = { Text("CHARM") })
            FilterChip(selected = editLevelSystem == "WEALTH", onClick = { editLevelSystem = "WEALTH" }, label = { Text("WEALTH") })
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = editLevelNumber, onValueChange = { editLevelNumber = it }, label = { Text("Level 1-100") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(0.7f))
            OutlinedTextField(value = editLevelThreshold, onValueChange = { editLevelThreshold = it }, label = { Text("Required Points") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
          }
          OutlinedTextField(value = editLevelRewardSummary, onValueChange = { editLevelRewardSummary = it }, label = { Text("Reward Note") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
              onClick = {
                scope.launch {
                  val res = repository.charmWealthLevels.updateTierThreshold(
                    systemType = editLevelSystem,
                    level = editLevelNumber.toIntOrNull()?.coerceIn(1, 100) ?: 10,
                    newThreshold = editLevelThreshold.toLongOrNull() ?: 5000L,
                    rewardSummary = editLevelRewardSummary
                  )
                  Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                }
              },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) { Text("Save Tier", fontSize = 12.sp) }

            OutlinedButton(
              onClick = {
                scope.launch {
                  val json = repository.charmWealthLevels.exportLevelReportJson()
                  val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Livo Charm & Wealth Level Report")
                    putExtra(Intent.EXTRA_TEXT, json)
                  }
                  context.startActivity(Intent.createChooser(send, "Export Level Report"))
                }
              },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) { Text("Export JSON", fontSize = 12.sp) }
          }
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf("DAILY", "WEEKLY", "MONTHLY", "YEARLY")) { period ->
              OutlinedButton(onClick = {
                scope.launch {
                  val res = repository.charmWealthLevels.resetPeriodLeaderboard(period, adjustSystem)
                  Toast.makeText(context, res.getOrDefault("Reset"), Toast.LENGTH_SHORT).show()
                }
              }) { Text("Reset $period $adjustSystem", fontSize = 10.sp) }
            }
          }
        }
      }
    }

    item {
      Text("Top Charm (${topCharm.size}) • Top Wealth (${topWealth.size})", color = EnterpriseColors.Sky, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
  }
}

@Composable
fun OwnerThemeStoreAdminView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val presets by repository.themeAndLanguage.observeAllThemes().collectAsState(initial = emptyList())

  var name by remember { mutableStateOf("") }
  var baseMode by remember { mutableStateOf("BLACK") }
  var price by remember { mutableStateOf("0") }
  var isFree by remember { mutableStateOf(true) }
  var bgUrl by remember { mutableStateOf("") }

  val bgPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) {
      scope.launch {
        val res = repository.managerAssets.uploadAssetFromUri(uri, "THEME_PRESET", name.ifBlank { "theme_bg" }, "IMAGE")
        res.onSuccess { (url, _) ->
          bgUrl = url
          Toast.makeText(context, "Theme wallpaper uploaded", Toast.LENGTH_SHORT).show()
        }
      }
    }
  }

  LazyColumn(
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    item {
      EnterpriseSectionBanner(
        title = "Theme Store Management",
        subtitle = "Publish & manage White Mode, Black Mode, Gradient & Custom Wallpaper Theme Presets.",
        badgeText = "${presets.size} THEMES",
        icon = Icons.Default.Palette
      )
    }

    item {
      Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
          OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Theme Preset Name") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("BLACK", "WHITE", "CUSTOM").forEach { m ->
              FilterChip(selected = baseMode == m, onClick = { baseMode = m }, label = { Text(m, fontSize = 11.sp) })
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = price, onValueChange = { price = it }, label = { Text("Coin Price") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
              Checkbox(checked = isFree, onCheckedChange = { isFree = it })
              Text("Free", color = EnterpriseColors.TextMain, fontSize = 12.sp)
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = { bgPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) { Text("Upload BG", fontSize = 12.sp) }
            Button(
              onClick = {
                if (name.isBlank()) return@Button
                scope.launch {
                  val res = repository.themeAndLanguage.saveThemePreset(
                    AppThemePresetEntity(
                      name = name.trim(),
                      category = baseMode,
                      baseMode = baseMode,
                      backgroundStartHex = if (baseMode == "WHITE") 0xFFF8FAFC else 0xFF060714,
                      backgroundEndHex = if (baseMode == "WHITE") 0xFFE2E8F0 else 0xFF1F1238,
                      cardSurfaceHex = if (baseMode == "WHITE") 0xFFFFFFFF else 0xFF13152A,
                      backgroundImageUrl = bgUrl,
                      coinPrice = if (isFree) 0L else price.toLongOrNull() ?: 500L,
                      isFree = isFree
                    )
                  )
                  Toast.makeText(context, res.getOrDefault("Saved"), Toast.LENGTH_SHORT).show()
                  name = ""; bgUrl = ""
                }
              },
              colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) { Text("Save Theme", fontWeight = FontWeight.Bold) }
          }
        }
      }
    }

    items(presets, key = { it.themeId }) { p ->
      Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
          Box(
            modifier = Modifier
              .size(38.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(Brush.linearGradient(listOf(Color(p.backgroundStartHex), Color(p.primaryColorHex))))
          )
          Spacer(modifier = Modifier.width(10.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(p.name, color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text("${p.baseMode} • ${if (p.isFree) "Free" else "${p.coinPrice}c"}", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
          }
          Switch(checked = p.isEnabled, onCheckedChange = { scope.launch { repository.themeAndLanguage.saveThemePreset(p.copy(isEnabled = it)) } })
          IconButton(onClick = { scope.launch { repository.themeAndLanguage.deleteThemePreset(p.themeId) } }) {
            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = EnterpriseColors.Crimson)
          }
        }
      }
    }
  }
}
