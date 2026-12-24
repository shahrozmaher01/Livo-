package com.example.ui.screens.admin

import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.data.repository.observeAllProfileCards
import com.example.ui.components.AnimatedCosmeticImage
import com.example.ui.components.NinePatchChatBubble
import com.example.ui.components.EntryBannerOverlay
import com.example.ui.components.RoomFullScreenEntryVideoOverlay
import com.example.ui.components.UserAvatar
import com.example.ui.components.VipBadgePill
import com.example.ui.screens.enterprise.EnterpriseColors
import com.example.ui.screens.enterprise.enterpriseTextFieldColors
import com.example.ui.screens.enterprise.formatCompactNumber
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val VIP_STUDIO_SECTIONS = listOf(
  "1. Perks",
  "2. Assets",
  "3. Rules",
  "4. Save/Reset"
)

@Composable
fun OfficialVipStudioView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()

  val vipLevels by repository.vip.observeVipLevels().collectAsState(initial = emptyList())
  val allFrames by repository.managerAssets.observeAllFrames().collectAsState(initial = emptyList())
  val allBubbles by repository.managerAssets.observeAllBubbles().collectAsState(initial = emptyList())
  val allSoundWaves by repository.managerAssets.observeAllSoundWaves().collectAsState(initial = emptyList())
  val allProfileCards by repository.managerAssets.observeAllProfileCards().collectAsState(initial = emptyList())
  val allEntryEffects by repository.managerAssets.observeAllEntryEffects().collectAsState(initial = emptyList())

  var selectedLevel by remember { mutableIntStateOf(1) }
  var selectedSection by remember { mutableIntStateOf(0) }
  var showEntryPreview by remember { mutableStateOf(false) }
  var showResetConfirm by remember { mutableStateOf(false) }
  var isSaving by remember { mutableStateOf(false) }

  val levelCount = remember(vipLevels) {
    if (vipLevels.isNotEmpty()) vipLevels.map { it.level }.sorted() else (1..7).toList()
  }

  val persistedConfig = remember(vipLevels, selectedLevel) {
    vipLevels.firstOrNull { it.level == selectedLevel } ?: defaultVipConfigForLevel(selectedLevel)
  }
  var editor by remember(persistedConfig) { mutableStateOf(persistedConfig) }

  val linkedFrame = remember(allFrames, editor.avatarFrameId) {
    allFrames.firstOrNull { it.frameId == editor.avatarFrameId }
  }
  val linkedBubble = remember(allBubbles, editor.chatBubbleId) {
    allBubbles.firstOrNull { it.bubbleId == editor.chatBubbleId }
  }
  val linkedWave = remember(allSoundWaves, editor.soundWaveId) {
    allSoundWaves.firstOrNull { it.waveId == editor.soundWaveId }
  }
  val linkedCard = remember(allProfileCards, editor.profileCardId) {
    allProfileCards.firstOrNull { it.cardId == editor.profileCardId }
  }
  val linkedEntry = remember(allEntryEffects, editor.entryEffectId) {
    allEntryEffects.firstOrNull { it.effectId == editor.entryEffectId }
  }

  Column(
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("vip_card_studio_root")
  ) {
    Text(
      text = "Official VIP Card Studio (VIP ${levelCount.firstOrNull() ?: 1}–${levelCount.lastOrNull() ?: 7})",
      color = EnterpriseColors.GoldBright,
      fontWeight = FontWeight.ExtraBold,
      fontSize = 15.sp
    )

    // Top scrollable VIP level chips
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      items(levelCount) { lv ->
        FilterChip(
          selected = selectedLevel == lv,
          onClick = { selectedLevel = lv },
          label = { Text("VIP $lv", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
          modifier = Modifier.testTag("vip_studio_level_chip_$lv")
        )
      }
    }

    // LIVE PREVIEW Card directly under chips
    VipLivePreviewCard(
      config = editor,
      userName = currentUser?.nickname?.ifBlank { "VIP Member" } ?: "VIP Member",
      userAvatar = currentUser?.avatarUrl.orEmpty(),
      linkedFrame = linkedFrame,
      linkedBubble = linkedBubble,
      linkedWave = linkedWave,
      linkedCard = linkedCard,
      linkedEntry = linkedEntry,
      onPlayEntryPreview = { showEntryPreview = true }
    )

    // Numbered tabs below preview
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      items(VIP_STUDIO_SECTIONS.indices.toList()) { idx ->
        FilterChip(
          selected = selectedSection == idx,
          onClick = { selectedSection = idx },
          label = { Text(VIP_STUDIO_SECTIONS[idx], fontSize = 11.sp, fontWeight = FontWeight.Bold) },
          modifier = Modifier.testTag("vip_studio_section_tab_$idx")
        )
      }
    }

    Card(
      colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
      border = BorderStroke(0.9.dp, EnterpriseColors.GoldBorder),
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (selectedSection) {
          0 -> { // 1. Perks (ON/OFF toggles)
            Text(
              text = "VIP ${editor.level} Perks (OFF hides perk in Live Preview)",
              color = EnterpriseColors.GoldBright,
              fontWeight = FontWeight.Bold,
              fontSize = 12.5.sp
            )
            VipPerkSwitchRow("Avatar Frame", "Show frame overlay around DP", editor.hasAvatarFrame) {
              editor = editor.copy(hasAvatarFrame = it)
            }
            VipPerkSwitchRow("Entry Effect", "Full-screen entry video & audio", editor.hasEntryEffect) {
              editor = editor.copy(hasEntryEffect = it)
            }
            VipPerkSwitchRow("Chat Bubble", "Custom bubble in room chat", editor.hasChatBubble) {
              editor = editor.copy(hasChatBubble = it)
            }
            VipPerkSwitchRow("Sound Wave Ring", "Animated ring around DP when speaking", editor.hasSoundWaveRing) {
              editor = editor.copy(hasSoundWaveRing = it)
            }
            VipPerkSwitchRow("Profile Card", "Custom card styling on profile open", editor.hasProfileCard) {
              editor = editor.copy(hasProfileCard = it)
            }
            VipPerkSwitchRow("VIP Badge", "Small VIP icon beside user name", editor.hasVipBadge) {
              editor = editor.copy(hasVipBadge = it)
            }
            VipPerkSwitchRow("Name Color", "Solid or gradient name in chat/profile", editor.hasNameColor) {
              editor = editor.copy(hasNameColor = it)
            }
            VipPerkSwitchRow("Exclusive Emojis", "Unlock VIP-only room emoji pack", editor.hasExclusiveEmojis) {
              editor = editor.copy(hasExclusiveEmojis = it)
            }
            VipPerkSwitchRow("Exclusive Gifts", "Unlock VIP-only room gifts", editor.hasExclusiveGifts) {
              editor = editor.copy(hasExclusiveGifts = it)
            }
          }

          1 -> { // 2. Assets
            Text(
              text = "VIP ${editor.level} Linked Assets & Colors",
              color = EnterpriseColors.GoldBright,
              fontWeight = FontWeight.Bold,
              fontSize = 12.5.sp
            )

            VipAssetPickerRow(
              label = "Avatar Frame",
              selectedId = editor.avatarFrameId,
              items = allFrames.map { it.frameId to it.name },
              enabled = editor.hasAvatarFrame,
              onSelect = { editor = editor.copy(avatarFrameId = it) }
            )
            VipAssetPickerRow(
              label = "Entry Effect",
              selectedId = editor.entryEffectId,
              items = allEntryEffects.map { it.effectId to it.name },
              enabled = editor.hasEntryEffect,
              onSelect = { editor = editor.copy(entryEffectId = it) }
            )
            VipAssetPickerRow(
              label = "Chat Bubble",
              selectedId = editor.chatBubbleId,
              items = allBubbles.map { it.bubbleId to it.name },
              enabled = editor.hasChatBubble,
              onSelect = { editor = editor.copy(chatBubbleId = it) }
            )
            VipAssetPickerRow(
              label = "Sound Wave Ring",
              selectedId = editor.soundWaveId,
              items = allSoundWaves.map { it.waveId to it.name },
              enabled = editor.hasSoundWaveRing,
              onSelect = { editor = editor.copy(soundWaveId = it) }
            )
            VipAssetPickerRow(
              label = "Profile Card",
              selectedId = editor.profileCardId,
              items = allProfileCards.map { it.cardId to it.name },
              enabled = editor.hasProfileCard,
              onSelect = { editor = editor.copy(profileCardId = it) }
            )

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            VipHexColorField("Primary Color Hex", editor.primaryColorHex) {
              editor = editor.copy(primaryColorHex = it)
            }
            VipHexColorField("Secondary Color Hex", editor.secondaryColorHex) {
              editor = editor.copy(secondaryColorHex = it)
            }
            VipHexColorField("Name Color Hex", editor.nameColorHex) {
              editor = editor.copy(nameColorHex = it)
            }
            VipHexColorField("Name Gradient End (0x00000000 = solid)", editor.nameColorEndHex) {
              editor = editor.copy(nameColorEndHex = it)
            }
            OutlinedTextField(
              value = editor.badgeIcon,
              onValueChange = { editor = editor.copy(badgeIcon = it) },
              label = { Text("VIP Badge Emoji / Icon") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
              value = editor.badgeIconUrl,
              onValueChange = { editor = editor.copy(badgeIconUrl = it) },
              label = { Text("VIP Badge Image URL (optional)") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
              value = editor.sampleBubbleText,
              onValueChange = { editor = editor.copy(sampleBubbleText = it) },
              label = { Text("Preview Chat Bubble Message") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth()
            )
          }

          2 -> { // 3. Rules
            Text(
              text = "VIP ${editor.level} Rules & Pricing",
              color = EnterpriseColors.GoldBright,
              fontWeight = FontWeight.Bold,
              fontSize = 12.5.sp
            )
            AdminSwitchRow("VIP ${editor.level} Tier Enabled", editor.isEnabled) {
              editor = editor.copy(isEnabled = it)
            }
            OutlinedTextField(
              value = editor.name,
              onValueChange = { editor = editor.copy(name = it) },
              label = { Text("Tier Display Name") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = editor.tagLabel,
                onValueChange = { editor = editor.copy(tagLabel = it) },
                label = { Text("Tag Label") },
                colors = enterpriseTextFieldColors(),
                singleLine = true,
                modifier = Modifier.weight(0.45f)
              )
              OutlinedTextField(
                value = editor.base30DayCoins.toString(),
                onValueChange = { raw ->
                  val digits = raw.filter(Char::isDigit)
                  editor = editor.copy(base30DayCoins = digits.toLongOrNull() ?: 0L)
                },
                label = { Text("30-Day Coins Price") },
                colors = enterpriseTextFieldColors(),
                singleLine = true,
                modifier = Modifier.weight(0.55f)
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = editor.durationDaysDefault.toString(),
                onValueChange = { raw ->
                  val digits = raw.filter(Char::isDigit)
                  editor = editor.copy(durationDaysDefault = digits.toIntOrNull() ?: 30)
                },
                label = { Text("Default Days") },
                colors = enterpriseTextFieldColors(),
                singleLine = true,
                modifier = Modifier.weight(0.45f)
              )
              OutlinedTextField(
                value = editor.minSpendCoins.toString(),
                onValueChange = { raw ->
                  val digits = raw.filter(Char::isDigit)
                  editor = editor.copy(minSpendCoins = digits.toLongOrNull() ?: 0L)
                },
                label = { Text("Min Spend Coins") },
                colors = enterpriseTextFieldColors(),
                singleLine = true,
                modifier = Modifier.weight(0.55f)
              )
            }
            OutlinedTextField(
              value = editor.subtitle,
              onValueChange = { editor = editor.copy(subtitle = it) },
              label = { Text("Entrance Subtitle") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
              value = editor.benefitsSummary,
              onValueChange = { editor = editor.copy(benefitsSummary = it) },
              label = { Text("Benefits Summary") },
              colors = enterpriseTextFieldColors(),
              maxLines = 3,
              modifier = Modifier.fillMaxWidth()
            )
          }

          else -> { // 4. Save / Reset
            val activePerks = remember(editor) {
              buildList {
                if (editor.hasAvatarFrame) add("Avatar Frame")
                if (editor.hasEntryEffect) add("Entry Effect")
                if (editor.hasChatBubble) add("Chat Bubble")
                if (editor.hasSoundWaveRing) add("Sound Wave Ring")
                if (editor.hasProfileCard) add("Profile Card")
                if (editor.hasVipBadge) add("VIP Badge")
                if (editor.hasNameColor) add("Name Color")
                if (editor.hasExclusiveEmojis) add("Exclusive Emojis")
                if (editor.hasExclusiveGifts) add("Exclusive Gifts")
              }
            }
            Text(
              text = "VIP ${editor.level} Summary",
              color = EnterpriseColors.GoldBright,
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp
            )
            Text(
              text = "${editor.badgeIcon} ${editor.name} (${editor.tagLabel}) • ${formatCompactNumber(editor.base30DayCoins)} Coins / 30d • ${if (editor.isEnabled) "ENABLED" else "DISABLED"}",
              color = EnterpriseColors.TextMain,
              fontSize = 11.5.sp
            )
            Text(
              text = "Active perks (${activePerks.size}/9): ${activePerks.ifEmpty { listOf("None") }.joinToString(", ")}",
              color = EnterpriseColors.TextMuted,
              fontSize = 11.sp
            )
            Text(
              text = "Linked assets: Frame=${linkedFrame?.name ?: "Default"}, Entry=${linkedEntry?.name ?: "Default"}, Bubble=${linkedBubble?.name ?: "Default"}, Wave=${linkedWave?.name ?: "Default"}, Card=${linkedCard?.name ?: "Default"}",
              color = EnterpriseColors.TextMuted,
              fontSize = 10.5.sp
            )

            Spacer(modifier = Modifier.height(4.dp))
            Button(
              onClick = {
                scope.launch {
                  isSaving = true
                  val res = repository.vip.adminSaveVipLevelDesign(editor)
                  isSaving = false
                  Toast.makeText(
                    context,
                    res.fold({ "Saved VIP ${it.level} configuration" }, { it.message ?: "Save failed" }),
                    Toast.LENGTH_SHORT
                  ).show()
                }
              },
              enabled = !isSaving,
              colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("vip_studio_save_button")
            ) {
              Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Save VIP ${editor.level} Design", fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
              onClick = { showResetConfirm = true },
              enabled = !isSaving,
              border = BorderStroke(1.dp, EnterpriseColors.Crimson.copy(alpha = 0.7f)),
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("vip_studio_reset_button")
            ) {
              Icon(Icons.Default.RestartAlt, contentDescription = null, tint = EnterpriseColors.Crimson, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Reset VIP ${editor.level} to Default", color = EnterpriseColors.Crimson, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }
  }

  if (showResetConfirm) {
    AlertDialog(
      onDismissRequest = { showResetConfirm = false },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Reset VIP ${editor.level}?", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold) },
      text = {
        Text(
          "This restores VIP ${editor.level} perks, colors, pricing, and asset links to catalog defaults.",
          color = EnterpriseColors.TextMuted,
          fontSize = 12.5.sp
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showResetConfirm = false
            scope.launch {
              isSaving = true
              val res = repository.vip.adminResetVipLevelDesign(editor.level)
              isSaving = false
              res.onSuccess { editor = it }
              Toast.makeText(
                context,
                res.fold({ "Reset VIP ${it.level} to default" }, { it.message ?: "Reset failed" }),
                Toast.LENGTH_SHORT
              ).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Crimson)
        ) { Text("Reset") }
      },
      dismissButton = {
        TextButton(onClick = { showResetConfirm = false }) {
          Text("Cancel", color = EnterpriseColors.TextMuted)
        }
      }
    )
  }

  if (showEntryPreview) {
    val previewEvent = remember(editor, linkedEntry, linkedFrame, currentUser) {
      RoomEntryEvent(
        roomId = "vip_preview",
        userId = currentUser?.id ?: "vip_preview_user",
        userLivoId = currentUser?.livoId ?: 10000001L,
        userName = currentUser?.nickname?.ifBlank { "VIP Member" } ?: "VIP Member",
        userAvatar = currentUser?.avatarUrl.orEmpty(),
        frameUrl = if (editor.hasAvatarFrame) linkedFrame?.mediaUrl.orEmpty() else "",
        effectId = linkedEntry?.effectId.orEmpty(),
        effectName = linkedEntry?.name ?: editor.entranceStyle,
        bannerImageUrl = linkedEntry?.mediaUrl.orEmpty(),
        videoUrl = linkedEntry?.videoUrl.orEmpty(),
        animationStyle = linkedEntry?.animationStyle ?: "ROYAL_ARRIVAL",
        primaryColorHex = linkedEntry?.primaryColorHex ?: editor.primaryColorHex,
        secondaryColorHex = linkedEntry?.secondaryColorHex ?: editor.secondaryColorHex,
        durationSec = linkedEntry?.durationSec ?: 4
      )
    }

    Dialog(
      onDismissRequest = { showEntryPreview = false },
      properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color(0xBB050814))
      ) {
        if (previewEvent.videoUrl.isNotBlank()) {
          RoomFullScreenEntryVideoOverlay(
            event = previewEvent,
            isSpeakerMuted = false,
            onFinished = { showEntryPreview = false }
          )
        } else {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .fillMaxSize()
              .padding(20.dp)
          ) {
            EntryBannerOverlay(
              event = previewEvent,
              onFinished = { showEntryPreview = false }
            )
          }
        }
        Surface(
          shape = CircleShape,
          color = Color.Black.copy(alpha = 0.6f),
          modifier = Modifier
            .align(Alignment.TopEnd)
            .statusBarsPadding()
            .padding(14.dp)
        ) {
          IconButton(
            onClick = { showEntryPreview = false },
            modifier = Modifier.testTag("vip_studio_close_entry_preview")
          ) {
            Icon(Icons.Default.Close, contentDescription = "Close preview", tint = Color.White)
          }
        }
      }
    }
  }
}

@Composable
private fun VipLivePreviewCard(
  config: VipLevelConfigEntity,
  userName: String,
  userAvatar: String,
  linkedFrame: CustomFrameEntity?,
  linkedBubble: ChatBubbleEntity?,
  linkedWave: SoundWaveEntity?,
  linkedCard: ProfileCardEntity?,
  linkedEntry: EntryEffectEntity?,
  onPlayEntryPreview: () -> Unit
) {
  val primary = Color(config.primaryColorHex)
  val secondary = Color(config.secondaryColorHex)
  val glow = Color(config.glowColorHex)
  val hasNameGradient = config.hasNameColor && config.nameColorEndHex != 0L && config.nameColorEndHex != config.nameColorHex

  val pulseTransition = rememberInfiniteTransition(label = "vip_studio_wave")
  val waveScale by pulseTransition.animateFloat(
    initialValue = 1.0f,
    targetValue = 1.12f,
    animationSpec = infiniteRepeatable(
      animation = tween(900, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse
    ),
    label = "vip_wave_scale"
  )

  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
    border = BorderStroke(1.2.dp, primary.copy(alpha = 0.8f)),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("vip_studio_live_preview_card")
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(
          Brush.linearGradient(
            listOf(secondary.copy(alpha = 0.88f), Color(0xFF0F172A))
          )
        )
    ) {
      // Optional Profile Card preview background
      if (config.hasProfileCard && linkedCard?.mediaUrl?.isNotBlank() == true) {
        AnimatedCosmeticImage(
          mediaUrl = linkedCard.mediaUrl,
          contentDescription = linkedCard.name,
          contentScale = ContentScale.Crop,
          modifier = Modifier.matchParentSize()
        )
        Box(
          modifier = Modifier
            .matchParentSize()
            .background(Color.Black.copy(alpha = 0.42f))
        )
      }

      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(14.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = "LIVE PREVIEW • VIP ${config.level}",
            color = glow,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.ExtraBold
          )
          if (config.hasEntryEffect) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = primary.copy(alpha = 0.9f),
              modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .minimumInteractiveComponentSize()
                .clickable(onClick = onPlayEntryPreview)
                .testTag("vip_studio_play_entry_button")
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
              ) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Play entry preview", tint = Color.Black, modifier = Modifier.size(14.dp))
                Text("Play preview", color = Color.Black, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
              }
            }
          }
        }

        // DP + Sound Wave Ring + Avatar Frame + Name + VIP Badge
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(14.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(72.dp)
          ) {
            if (config.hasSoundWaveRing) {
              val waveColor = Color(linkedWave?.primaryColorHex ?: config.glowColorHex)
              Box(
                modifier = Modifier
                  .size(64.dp)
                  .scale(waveScale)
                  .clip(CircleShape)
                  .border(2.5.dp, waveColor.copy(alpha = 0.85f), CircleShape)
                  .testTag("vip_preview_sound_wave")
              )
            }
            UserAvatar(
              photoUrl = userAvatar,
              frameUrl = if (config.hasAvatarFrame) linkedFrame?.mediaUrl.orEmpty() else "",
              equippedFrameId = if (config.hasAvatarFrame) {
                linkedFrame?.frameId ?: "vip_frame_${config.level}"
              } else {
                "frame_none"
              },
              size = 48.dp,
              frameScale = 1.48f
            )
          }

          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = userName,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = when {
                  hasNameGradient -> TextStyle(
                    brush = Brush.horizontalGradient(
                      listOf(Color(config.nameColorHex), Color(config.nameColorEndHex))
                    )
                  )
                  config.hasNameColor -> TextStyle(color = Color(config.nameColorHex))
                  else -> TextStyle(color = Color.White)
                }
              )
              if (config.hasVipBadge) {
                if (config.badgeIconUrl.isNotBlank()) {
                  AnimatedCosmeticImage(
                    mediaUrl = config.badgeIconUrl,
                    contentDescription = "VIP Badge",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                      .size(20.dp)
                      .testTag("vip_preview_badge")
                  )
                } else {
                  VipBadgePill(
                    vipLevel = config.level,
                    compact = true,
                    modifier = Modifier.testTag("vip_preview_badge")
                  )
                }
              }
            }
            Text(
              text = "${config.name} • ${formatCompactNumber(config.base30DayCoins)} Coins/30d",
              color = Color.White.copy(alpha = 0.78f),
              fontSize = 10.5.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            if (config.hasEntryEffect) {
              Text(
                text = "Entry: ${linkedEntry?.name ?: config.entranceStyle}",
                color = glow,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }

        // Chat Bubble sample message
        if (config.hasChatBubble) {
          NinePatchChatBubble(
            bubble = linkedBubble,
            fallbackBgColor = secondary.copy(alpha = 0.8f),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
            modifier = Modifier
              .widthIn(min = 90.dp, max = 280.dp)
              .testTag("vip_preview_chat_bubble")
          ) { txtColor ->
            Text(
              text = config.sampleBubbleText.ifBlank { "Welcome to MILO VIP!" },
              color = txtColor,
              fontSize = 12.sp,
              fontWeight = FontWeight.Medium
            )
          }
        }

        // Profile Card & Exclusive Perk Pills (hidden when OFF)
        val extraPills = buildList {
          if (config.hasProfileCard) add("Profile Card: ${linkedCard?.name ?: "VIP ${config.level} Card"}")
          if (config.hasExclusiveEmojis) add("Exclusive Emojis")
          if (config.hasExclusiveGifts) add("Exclusive Gifts")
        }
        if (extraPills.isNotEmpty()) {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(extraPills) { label ->
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.White.copy(alpha = 0.14f),
                border = BorderStroke(0.8.dp, primary.copy(alpha = 0.55f))
              ) {
                Text(
                  text = label,
                  color = Color.White,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.SemiBold,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun VipPerkSwitchRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 2.dp)
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
      Text(title, color = EnterpriseColors.TextMain, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
      Text(subtitle, color = EnterpriseColors.TextMuted, fontSize = 10.sp)
    }
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}

@Composable
private fun VipAssetPickerRow(
  label: String,
  selectedId: String,
  items: List<Pair<String, String>>,
  enabled: Boolean,
  onSelect: (String) -> Unit
) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
    Text(
      text = if (enabled) "$label (${items.size} available)" else "$label (Perk OFF)",
      color = if (enabled) EnterpriseColors.TextMain else EnterpriseColors.TextMuted,
      fontSize = 11.5.sp,
      fontWeight = FontWeight.SemiBold
    )
    if (enabled) {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
          FilterChip(
            selected = selectedId.isBlank(),
            onClick = { onSelect("") },
            label = { Text("Default", fontSize = 10.sp) }
          )
        }
        items(items, key = { it.first }) { (id, name) ->
          FilterChip(
            selected = selectedId == id,
            onClick = { onSelect(id) },
            label = { Text(name, fontSize = 10.sp, maxLines = 1) }
          )
        }
      }
    }
  }
}

@Composable
private fun VipHexColorField(
  label: String,
  colorHex: Long,
  onColorParsed: (Long) -> Unit
) {
  var text by remember(colorHex) { mutableStateOf(String.format("#%08X", colorHex)) }
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Box(
      modifier = Modifier
        .size(28.dp)
        .background(Color(colorHex), RoundedCornerShape(6.dp))
        .border(0.8.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
    )
    OutlinedTextField(
      value = text,
      onValueChange = { raw ->
        text = raw.uppercase()
        val clean = raw.trim().removePrefix("#").removePrefix("0X").removePrefix("0x")
        if (clean.length == 6 || clean.length == 8) {
          val parsed = clean.toLongOrNull(16)
          if (parsed != null) {
            onColorParsed(if (clean.length == 6) (0xFF000000L or parsed) else parsed)
          }
        }
      },
      label = { Text(label, fontSize = 11.sp) },
      colors = enterpriseTextFieldColors(),
      singleLine = true,
      modifier = Modifier.weight(1f)
    )
  }
}

private fun defaultVipConfigForLevel(level: Int): VipLevelConfigEntity {
  val style = VipCatalog.styleFor(level)
  return VipLevelConfigEntity(
    level = style.level,
    name = style.name,
    tagLabel = style.tag,
    subtitle = style.entranceTitle,
    base30DayCoins = style.base30dCoins,
    primaryColorHex = style.primaryHex,
    secondaryColorHex = style.secondaryHex,
    glowColorHex = style.glowHex,
    nameColorHex = style.nameColorHex,
    badgeIcon = style.badgeEmoji,
    frameName = "VIP ${style.level} Frame",
    entranceStyle = style.entranceTitle,
    benefitsSummary = style.perks.joinToString(" • ")
  )
}
