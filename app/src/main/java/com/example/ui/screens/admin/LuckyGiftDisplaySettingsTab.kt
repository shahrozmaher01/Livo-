package com.example.ui.screens.admin

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DynamicGiftEntity
import com.example.data.model.GiftSection
import com.example.data.repository.GiftAnimPosition
import com.example.data.repository.GiftDisplayMode
import com.example.data.repository.LivoRepository
import com.example.data.repository.LuckyGiftConfig
import com.example.ui.screens.enterprise.EnterpriseColors
import com.example.ui.screens.enterprise.enterpriseTextFieldColors
import kotlinx.coroutines.launch

@Composable
internal fun LuckyGiftDisplaySettingsTab(
  repository: LivoRepository,
  gifts: List<DynamicGiftEntity>
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentActor by repository.currentUser.collectAsState()
  val configsMap by repository.luckyGiftConfig.configs.collectAsState()

  val luckyFirstGifts = remember(gifts) {
    val lucky = gifts.filter { GiftSection.normalize(it.section) == GiftSection.LUCKY || it.giftType.equals("LUCKY", true) }
    val others = gifts.filter { it !in lucky }
    lucky + others
  }

  var selectedGiftId by remember(luckyFirstGifts) {
    mutableStateOf(LuckyGiftConfig.DEFAULT_KEY)
  }
  val activeSaved = remember(configsMap, selectedGiftId) {
    configsMap[selectedGiftId] ?: LuckyGiftConfig.defaultFor(selectedGiftId)
  }
  var draft by remember(activeSaved) { mutableStateOf(activeSaved) }
  var durationInput by remember(activeSaved) { mutableStateOf((activeSaved.animationDurationMs / 1000L).toString()) }
  var minQtyInput by remember(activeSaved) { mutableStateOf(activeSaved.minQty.toString()) }
  var maxQtyInput by remember(activeSaved) { mutableStateOf(activeSaved.maxQty.toString()) }

  LazyColumn(
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier
      .fillMaxSize()
      .testTag("lucky_display_settings_tab")
  ) {
    item {
      Text(
        "Gift Display Settings (Lucky Gift)",
        color = EnterpriseColors.GoldBright,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 15.sp
      )
      Text(
        "Configure Full Screen vs Half Screen mode, animation, repeat sending, and manual close behavior.",
        color = EnterpriseColors.TextMuted,
        fontSize = 11.5.sp
      )
    }

    // Target Gift Selector (Global Default or Specific Gift)
    item {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        item(key = LuckyGiftConfig.DEFAULT_KEY) {
          FilterChip(
            selected = selectedGiftId == LuckyGiftConfig.DEFAULT_KEY,
            onClick = { selectedGiftId = LuckyGiftConfig.DEFAULT_KEY },
            label = { Text("Global Lucky Default", fontSize = 10.5.sp) },
            modifier = Modifier.heightIn(min = 48.dp)
          )
        }
        items(luckyFirstGifts.take(30), key = { it.id }) { g ->
          val tag = if (GiftSection.normalize(g.section) == GiftSection.LUCKY) "🍀 " else ""
          FilterChip(
            selected = selectedGiftId == g.id,
            onClick = { selectedGiftId = g.id },
            label = { Text("$tag${g.name}", fontSize = 10.5.sp) },
            modifier = Modifier.heightIn(min = 48.dp)
          )
        }
      }
    }

    // Live Mode Preview Card
    item {
      val isFull = draft.displayMode == GiftDisplayMode.FULL_SCREEN
      Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(1.dp, if (isFull) EnterpriseColors.GoldPrimary else EnterpriseColors.Emerald),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
          ) {
            Text("Live Layout Preview", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
            Text(
              if (isFull) "FULL SCREEN" else "HALF SCREEN",
              color = if (isFull) EnterpriseColors.GoldBright else EnterpriseColors.Emerald,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 11.sp
            )
          }
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(100.dp)
              .background(Color(0xFF0A0516), RoundedCornerShape(10.dp))
              .border(1.dp, EnterpriseColors.BorderSubtle, RoundedCornerShape(10.dp))
          ) {
            val previewMod = if (isFull) {
              Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0x55F59E0B), Color(0x557C3AED))), RoundedCornerShape(10.dp))
            } else {
              Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.54f)
                .background(Brush.verticalGradient(listOf(Color(0x5510B981), Color(0x661F0C36))), RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp))
            }
            if (!isFull) {
              Text(
                "Voice Room UI Visible",
                color = EnterpriseColors.TextMuted,
                fontSize = 10.sp,
                modifier = Modifier
                  .align(Alignment.TopCenter)
                  .padding(top = 12.dp)
              )
            }
            Box(contentAlignment = Alignment.Center, modifier = previewMod) {
              Text(
                text = "🎁 ${draft.animationPosition.label} • ${"%.1f".format(draft.animationScale)}x • ${if (draft.manualCloseRequired) "Manual Close" else "Auto Close"}",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
              )
            }
          }
        }
      }
    }

    // 1. Display Mode
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(0.8.dp, EnterpriseColors.BorderSubtle),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("1. Display Mode", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            GiftDisplayMode.entries.forEach { mode ->
              val sel = draft.displayMode == mode
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (sel) EnterpriseColors.GoldPrimary else EnterpriseColors.SurfaceSidebar,
                border = BorderStroke(1.dp, if (sel) EnterpriseColors.GoldBright else EnterpriseColors.BorderSubtle),
                modifier = Modifier
                  .weight(1f)
                  .heightIn(min = 48.dp)
                  .clickable { draft = draft.copy(displayMode = mode) }
                  .testTag("lucky_display_mode_${mode.key}")
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Text(
                    mode.label,
                    color = if (sel) Color.Black else EnterpriseColors.TextMain,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp
                  )
                }
              }
            }
          }
          GiftDisplaySwitchRow("Mark as Lucky Gift", draft.isLuckyGift) { draft = draft.copy(isLuckyGift = it) }
        }
      }
    }

    // 2. Animation Settings
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(0.8.dp, EnterpriseColors.BorderSubtle),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("2. Animation Settings", color = EnterpriseColors.Sky, fontWeight = FontWeight.Bold, fontSize = 13.sp)
          OutlinedTextField(
            value = draft.animationUrl,
            onValueChange = { draft = draft.copy(animationUrl = it) },
            label = { Text("Custom Animation URL (GIF/WebP/MP4)") },
            colors = enterpriseTextFieldColors(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          OutlinedTextField(
            value = draft.soundUrl,
            onValueChange = { draft = draft.copy(soundUrl = it) },
            label = { Text("Custom Sound Effect URL (optional)") },
            colors = enterpriseTextFieldColors(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          OutlinedTextField(
            value = durationInput,
            onValueChange = {
              durationInput = it.filter(Char::isDigit)
              val sec = durationInput.toLongOrNull() ?: 4L
              draft = draft.copy(animationDurationMs = (sec * 1000L).coerceIn(1000L, 20_000L))
            },
            label = { Text("Duration (seconds, 1–20)") },
            colors = enterpriseTextFieldColors(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          Text("Animation Scale: ${"%.2f".format(draft.animationScale)}x", color = EnterpriseColors.TextMain, fontSize = 12.sp)
          Slider(
            value = draft.animationScale,
            onValueChange = { draft = draft.copy(animationScale = it) },
            valueRange = 0.6f..1.6f
          )
          Text("Position", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GiftAnimPosition.entries.forEach { pos ->
              FilterChip(
                selected = draft.animationPosition == pos,
                onClick = { draft = draft.copy(animationPosition = pos) },
                label = { Text(pos.label, fontSize = 11.sp) },
                modifier = Modifier.heightIn(min = 48.dp)
              )
            }
          }
          Text("Full-Screen Background Effect", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf("ROYAL_GLOW", "SPARKLE_BURST", "AURORA", "NONE")) { fx ->
              FilterChip(
                selected = draft.fullScreenBgEffect == fx,
                onClick = { draft = draft.copy(fullScreenBgEffect = fx) },
                label = { Text(fx.replace("_", " "), fontSize = 10.5.sp) },
                modifier = Modifier.heightIn(min = 48.dp)
              )
            }
          }
          GiftDisplaySwitchRow("Repeat Animation on Combo", draft.repeatAnimationEnabled) { draft = draft.copy(repeatAnimationEnabled = it) }
        }
      }
    }

    // 3. Sending Settings
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(0.8.dp, EnterpriseColors.BorderSubtle),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("3. Repeat & Quantity Sending Settings", color = EnterpriseColors.Emerald, fontWeight = FontWeight.Bold, fontSize = 13.sp)
          GiftDisplaySwitchRow("Enable Repeat Sending", draft.repeatSendEnabled) { draft = draft.copy(repeatSendEnabled = it) }
          GiftDisplaySwitchRow("Allow Multiple Quantities", draft.multiQtyEnabled) { draft = draft.copy(multiQtyEnabled = it) }
          GiftDisplaySwitchRow("Allow Repeated Taps on Send", draft.allowRepeatedTaps) { draft = draft.copy(allowRepeatedTaps = it) }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = minQtyInput,
              onValueChange = {
                minQtyInput = it.filter(Char::isDigit)
                draft = draft.copy(minQty = (minQtyInput.toIntOrNull() ?: 1).coerceAtLeast(1))
              },
              label = { Text("Min Qty") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = maxQtyInput,
              onValueChange = {
                maxQtyInput = it.filter(Char::isDigit)
                draft = draft.copy(maxQty = (maxQtyInput.toIntOrNull() ?: 520).coerceAtLeast(1))
              },
              label = { Text("Max Qty") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
          }
          OutlinedTextField(
            value = draft.sendRestrictionNote,
            onValueChange = { draft = draft.copy(sendRestrictionNote = it) },
            label = { Text("Restriction / Policy Notice (optional)") },
            colors = enterpriseTextFieldColors(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
        }
      }
    }

    // 4. Screen Behaviour
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(0.8.dp, EnterpriseColors.BorderSubtle),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text("4. Screen Behaviour", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
          GiftDisplaySwitchRow("Manual Close Required (Do Not Auto-Close)", draft.manualCloseRequired) {
            draft = draft.copy(manualCloseRequired = it, autoClose = if (it) false else draft.autoClose)
          }
          GiftDisplaySwitchRow("Auto Close After Animation", draft.autoClose) {
            draft = draft.copy(autoClose = it, manualCloseRequired = if (it) false else draft.manualCloseRequired)
          }
          GiftDisplaySwitchRow("Show Sender Available Coins", draft.showSenderBalance) { draft = draft.copy(showSenderBalance = it) }
          GiftDisplaySwitchRow("Show Sender Profile", draft.showSenderProfile) { draft = draft.copy(showSenderProfile = it) }
          GiftDisplaySwitchRow("Show Receiver Profile", draft.showReceiverProfile) { draft = draft.copy(showReceiverProfile = it) }
          GiftDisplaySwitchRow("Show Gift Name & Coin Value", draft.showGiftNameAndValue) { draft = draft.copy(showGiftNameAndValue = it) }

          Spacer(modifier = Modifier.height(6.dp))
          Button(
            onClick = {
              scope.launch {
                val res = repository.luckyGiftConfig.saveConfig(currentActor, draft.copy(giftId = selectedGiftId))
                Toast.makeText(
                  context,
                  res.fold({ "Saved Display Settings (${it.displayMode.label})" }, { it.message ?: "Error" }),
                  Toast.LENGTH_SHORT
                ).show()
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("lucky_display_save_button")
          ) {
            Text("Save Gift Display Settings", fontWeight = FontWeight.ExtraBold)
          }
        }
      }
    }
  }
}

@Composable
private fun GiftDisplaySwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp)
  ) {
    Text(label, color = EnterpriseColors.TextMain, fontSize = 12.sp, modifier = Modifier.weight(1f))
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
