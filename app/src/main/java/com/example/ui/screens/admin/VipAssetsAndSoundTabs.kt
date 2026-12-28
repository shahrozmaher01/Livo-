package com.example.ui.screens.admin

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.repository.VipAudioPreviewPlayer
import com.example.data.repository.VipStudioAssetConfig
import com.example.data.repository.VipStudioAssetType
import com.example.data.repository.VipStudioAssetsRepository
import com.example.ui.components.AnimatedCosmeticImage
import com.example.ui.screens.enterprise.EnterpriseColors
import com.example.ui.screens.enterprise.enterpriseTextFieldColors
import kotlinx.coroutines.launch

private val VIP_POSITIONS = listOf("DEFAULT", "LEFT", "RIGHT", "TOP", "CENTER")
private val VIP_ANIMATIONS = listOf("NONE", "PULSE", "GLOW", "FLOAT", "ROYAL_ARRIVAL")

/**
 * Tab 2: Complete 8-Asset Customization Studio for the selected VIP Level (VIP 1–7).
 * Every upload, replace, delete, toggle, and save affects ONLY [vipLevel].
 */
@Composable
internal fun VipStudioAssetsTabContent(
  vipLevel: Int,
  assetsRepo: VipStudioAssetsRepository,
  onSyncBadgeUrlToTier: (String) -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val allAssetsMap by assetsRepo.allAssets.collectAsState()
  val levelAssets = allAssetsMap[vipLevel] ?: assetsRepo.assetsForLevel(vipLevel)
  val playingKey by VipAudioPreviewPlayer.playingKey.collectAsState()

  var activeUploadType by remember { mutableStateOf<VipStudioAssetType?>(null) }
  var uploadingType by remember { mutableStateOf<VipStudioAssetType?>(null) }
  var expandedType by remember(vipLevel) { mutableStateOf<VipStudioAssetType?>(VipStudioAssetType.VIP_BADGE) }
  var previewAsset by remember { mutableStateOf<VipStudioAssetConfig?>(null) }

  DisposableEffect(Unit) {
    onDispose { VipAudioPreviewPlayer.stop() }
  }

  val mediaPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri: Uri? ->
    val targetType = activeUploadType ?: return@rememberLauncherForActivityResult
    activeUploadType = null
    if (uri == null) return@rememberLauncherForActivityResult
    uploadingType = targetType
    scope.launch {
      val res = assetsRepo.uploadAssetMedia(uri, vipLevel, targetType)
      res.onSuccess { (url, mime) ->
        val current = assetsRepo.assetFor(vipLevel, targetType)
        val isGif = mime.contains("gif", ignoreCase = true) || url.lowercase().contains(".gif")
        val updated = current.copy(mediaUrl = url, mediaMimeType = mime, isAnimatedGif = isGif)
        val saveRes = assetsRepo.saveSingleAsset(updated)
        if (saveRes.isSuccess) {
          if (targetType == VipStudioAssetType.VIP_BADGE) {
            onSyncBadgeUrlToTier(url)
          }
          Toast.makeText(context, "VIP $vipLevel ${targetType.label} uploaded & verified", Toast.LENGTH_SHORT).show()
        } else {
          Toast.makeText(context, saveRes.exceptionOrNull()?.message ?: "Save failed", Toast.LENGTH_LONG).show()
        }
      }.onFailure { err ->
        Toast.makeText(context, err.message ?: "Upload failed", Toast.LENGTH_LONG).show()
      }
      uploadingType = null
    }
  }

  val configuredCount = remember(levelAssets) {
    VipStudioAssetType.ALL.count { levelAssets[it]?.isConfigured == true }
  }

  Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.fillMaxWidth()
    ) {
      Column {
        Text(
          text = "VIP $vipLevel Independent Assets",
          color = EnterpriseColors.GoldBright,
          fontWeight = FontWeight.Bold,
          fontSize = 13.sp
        )
        Text(
          text = "Changes stay isolated to VIP $vipLevel • PNG, WebP & GIF supported",
          color = EnterpriseColors.TextMuted,
          fontSize = 10.sp
        )
      }
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (configuredCount == 8) Color(0xFF14532D) else Color(0xFF451A03),
        border = BorderStroke(0.8.dp, if (configuredCount == 8) Color(0xFF4ADE80) else Color(0xFFF59E0B))
      ) {
        Text(
          text = "$configuredCount/8 Set",
          color = if (configuredCount == 8) Color(0xFFBBF7D0) else Color(0xFFFDE68A),
          fontSize = 10.sp,
          fontWeight = FontWeight.ExtraBold,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
      }
    }

    VipStudioAssetType.ALL.forEach { assetType ->
      val cfg = levelAssets[assetType] ?: VipStudioAssetConfig.defaultFor(vipLevel, assetType)
      val isExpanded = expandedType == assetType
      val isUploading = uploadingType == assetType
      val audioKey = "vip_${vipLevel}_${assetType.key}"
      val isPlayingAudio = playingKey == audioKey

      VipStudioAssetEditorCard(
        config = cfg,
        isExpanded = isExpanded,
        isUploading = isUploading,
        isPlayingAudio = isPlayingAudio,
        onToggleExpand = { expandedType = if (isExpanded) null else assetType },
        onUploadOrReplace = {
          activeUploadType = assetType
          val mimes = if (assetType.acceptsVideo) {
            arrayOf("image/png", "image/webp", "image/gif", "video/mp4")
          } else {
            arrayOf("image/png", "image/webp", "image/gif")
          }
          mediaPickerLauncher.launch(mimes)
        },
        onDeleteMedia = {
          scope.launch {
            val cleared = cfg.copy(mediaUrl = "", mediaMimeType = "", isAnimatedGif = false)
            assetsRepo.saveSingleAsset(cleared)
            if (assetType == VipStudioAssetType.VIP_BADGE) onSyncBadgeUrlToTier("")
            Toast.makeText(context, "Removed VIP $vipLevel ${assetType.label} media", Toast.LENGTH_SHORT).show()
          }
        },
        onPreview = { previewAsset = cfg },
        onToggleAudioPreview = {
          VipAudioPreviewPlayer.play(
            context = context,
            url = cfg.audioUrl,
            key = audioKey,
            volume = cfg.audioVolume,
            loop = cfg.audioLoop,
            onError = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
          )
        },
        onSaveConfig = { edited ->
          scope.launch {
            val res = assetsRepo.saveSingleAsset(edited)
            if (assetType == VipStudioAssetType.VIP_BADGE) {
              onSyncBadgeUrlToTier(edited.mediaUrl)
            }
            Toast.makeText(
              context,
              res.fold({ "Saved VIP $vipLevel ${assetType.label}" }, { it.message ?: "Saved" }),
              Toast.LENGTH_SHORT
            ).show()
          }
        },
        onResetAsset = {
          scope.launch {
            val def = VipStudioAssetConfig.defaultFor(vipLevel, assetType)
            assetsRepo.saveSingleAsset(def)
            if (assetType == VipStudioAssetType.VIP_BADGE) onSyncBadgeUrlToTier("")
            Toast.makeText(context, "Reset VIP $vipLevel ${assetType.label}", Toast.LENGTH_SHORT).show()
          }
        }
      )
    }
  }

  previewAsset?.let { asset ->
    VipSingleAssetPreviewDialog(
      config = asset,
      onDismiss = {
        VipAudioPreviewPlayer.stop()
        previewAsset = null
      }
    )
  }
}

@Composable
private fun VipStudioAssetEditorCard(
  config: VipStudioAssetConfig,
  isExpanded: Boolean,
  isUploading: Boolean,
  isPlayingAudio: Boolean,
  onToggleExpand: () -> Unit,
  onUploadOrReplace: () -> Unit,
  onDeleteMedia: () -> Unit,
  onPreview: () -> Unit,
  onToggleAudioPreview: () -> Unit,
  onSaveConfig: (VipStudioAssetConfig) -> Unit,
  onResetAsset: () -> Unit
) {
  var local by remember(config) { mutableStateOf(config) }

  Card(
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(containerColor = Color(0xFF15192B)),
    border = BorderStroke(
      width = if (isExpanded) 1.1.dp else 0.7.dp,
      color = if (config.isConfigured) Color(0xFF4ADE80).copy(alpha = 0.6f) else Color.White.copy(alpha = 0.14f)
    ),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("vip_asset_card_${config.vipLevel}_${config.type.key}")
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      // Compact Header Row
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .clickable(onClick = onToggleExpand)
      ) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0B1120))
            .border(0.8.dp, if (config.isConfigured) EnterpriseColors.GoldPrimary else Color.White.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
        ) {
          if (config.isConfigured) {
            AnimatedCosmeticImage(
              mediaUrl = config.mediaUrl,
              contentDescription = config.displayName,
              contentScale = ContentScale.Fit,
              modifier = Modifier.size(36.dp)
            )
          } else {
            Text(config.type.emoji, fontSize = 18.sp)
          }
        }

        Column(modifier = Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
              text = config.type.label,
              color = EnterpriseColors.TextMain,
              fontSize = 12.5.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            if (config.isAnimatedGif) {
              Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFF6D28D9)) {
                Text("GIF", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
              }
            }
          }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = if (config.isConfigured) "CONFIGURED" else "MISSING",
              color = if (config.isConfigured) Color(0xFF4ADE80) else Color(0xFFFBBF24),
              fontSize = 9.5.sp,
              fontWeight = FontWeight.ExtraBold
            )
            if (config.hasAudio) {
              Text("• 🔊 Audio", color = Color(0xFF38BDF8), fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
            }
          }
        }

        Switch(
          checked = local.enabled,
          onCheckedChange = {
            local = local.copy(enabled = it)
            onSaveConfig(local)
          },
          modifier = Modifier.testTag("vip_asset_toggle_${config.vipLevel}_${config.type.key}")
        )
      }

      if (isExpanded) {
        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        // Primary Action Buttons: Upload/Replace, Preview, Audio, Delete
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          item {
            Button(
              onClick = onUploadOrReplace,
              enabled = !isUploading,
              colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
              modifier = Modifier.height(36.dp).testTag("vip_asset_upload_${config.type.key}")
            ) {
              if (isUploading) {
                CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
              } else {
                Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (config.isConfigured) "Replace" else "Upload", fontSize = 11.sp, fontWeight = FontWeight.Bold)
              }
            }
          }
          item {
            OutlinedButton(
              onClick = onPreview,
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
              modifier = Modifier.height(36.dp)
            ) {
              Icon(Icons.Default.Visibility, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(14.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Live Preview", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
          }
          if (config.hasAudio) {
            item {
              OutlinedButton(
                onClick = onToggleAudioPreview,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(36.dp)
              ) {
                Icon(
                  imageVector = if (isPlayingAudio) Icons.Default.Stop else Icons.Default.PlayArrow,
                  contentDescription = "Audio preview",
                  tint = Color(0xFF4ADE80),
                  modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(if (isPlayingAudio) "Stop" else "Play Audio", color = Color(0xFF4ADE80), fontSize = 11.sp, fontWeight = FontWeight.Bold)
              }
            }
          }
          if (config.isConfigured) {
            item {
              OutlinedButton(
                onClick = onDeleteMedia,
                border = BorderStroke(0.8.dp, EnterpriseColors.Crimson),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(36.dp)
              ) {
                Icon(Icons.Default.Delete, contentDescription = "Delete asset", tint = EnterpriseColors.Crimson, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(3.dp))
                Text("Delete", color = EnterpriseColors.Crimson, fontSize = 11.sp, fontWeight = FontWeight.Bold)
              }
            }
          }
        }

        // Editable Display Name & Visibility
        OutlinedTextField(
          value = local.displayName,
          onValueChange = { local = local.copy(displayName = it) },
          label = { Text("Asset Name", fontSize = 10.5.sp) },
          colors = enterpriseTextFieldColors(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text("Visible to Users", color = EnterpriseColors.TextMain, fontSize = 11.5.sp)
          Switch(checked = local.visible, onCheckedChange = { local = local.copy(visible = it) })
        }

        // Size & Duration
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = local.sizeDp.toString(),
            onValueChange = { raw -> local = local.copy(sizeDp = raw.filter(Char::isDigit).toIntOrNull()?.coerceIn(16, 280) ?: local.sizeDp) },
            label = { Text("Size (dp)", fontSize = 10.sp) },
            colors = enterpriseTextFieldColors(),
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = local.durationSec.toString(),
            onValueChange = { raw -> local = local.copy(durationSec = raw.filter(Char::isDigit).toIntOrNull()?.coerceIn(1, 30) ?: local.durationSec) },
            label = { Text("Duration (sec)", fontSize = 10.sp) },
            colors = enterpriseTextFieldColors(),
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
        }

        // Animation & Position pickers
        Text("Animation Style", color = EnterpriseColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
          items(VIP_ANIMATIONS) { style ->
            FilterChip(
              selected = local.animationStyle == style,
              onClick = { local = local.copy(animationStyle = style) },
              label = { Text(style, fontSize = 9.5.sp) }
            )
          }
        }
        Text("Display Position", color = EnterpriseColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
          items(VIP_POSITIONS) { pos ->
            FilterChip(
              selected = local.position == pos,
              onClick = { local = local.copy(position = pos) },
              label = { Text(pos, fontSize = 9.5.sp) }
            )
          }
        }

        // Extra styling fields for Profile Card & Chat Bubble
        if (config.type == VipStudioAssetType.PROFILE_CARD || config.type == VipStudioAssetType.CHAT_BUBBLE) {
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
              value = local.bgColorHex,
              onValueChange = { local = local.copy(bgColorHex = it.take(9)) },
              label = { Text("Bg Hex", fontSize = 10.sp) },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = local.borderColorHex,
              onValueChange = { local = local.copy(borderColorHex = it.take(9)) },
              label = { Text("Border Hex", fontSize = 10.sp) },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = local.textColorHex,
              onValueChange = { local = local.copy(textColorHex = it.take(9)) },
              label = { Text("Text Hex", fontSize = 10.sp) },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
          }
          OutlinedTextField(
            value = local.sampleText,
            onValueChange = { local = local.copy(sampleText = it) },
            label = { Text("Preview Sample Text", fontSize = 10.sp) },
            colors = enterpriseTextFieldColors(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
        }

        // Per-Asset Save & Reset
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          Button(
            onClick = { onSaveConfig(local) },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A), contentColor = Color.White),
            modifier = Modifier.weight(1f).height(40.dp)
          ) {
            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Save Asset", fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
          OutlinedButton(
            onClick = onResetAsset,
            border = BorderStroke(0.8.dp, EnterpriseColors.GoldBorder),
            modifier = Modifier.weight(0.75f).height(40.dp)
          ) {
            Icon(Icons.Default.RestartAlt, contentDescription = null, tint = EnterpriseColors.GoldBright, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(3.dp))
            Text("Reset", color = EnterpriseColors.GoldBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}

/**
 * Tab 4: Dedicated Audio & Effects Management for every audio-capable VIP asset in [vipLevel].
 */
@Composable
internal fun VipStudioSoundAndEffectsTabContent(
  vipLevel: Int,
  assetsRepo: VipStudioAssetsRepository
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val allAssetsMap by assetsRepo.allAssets.collectAsState()
  val levelAssets = allAssetsMap[vipLevel] ?: assetsRepo.assetsForLevel(vipLevel)
  val playingKey by VipAudioPreviewPlayer.playingKey.collectAsState()

  var activeAudioType by remember { mutableStateOf<VipStudioAssetType?>(null) }
  var uploadingType by remember { mutableStateOf<VipStudioAssetType?>(null) }

  DisposableEffect(Unit) {
    onDispose { VipAudioPreviewPlayer.stop() }
  }

  val audioPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri: Uri? ->
    val target = activeAudioType ?: return@rememberLauncherForActivityResult
    activeAudioType = null
    if (uri == null) return@rememberLauncherForActivityResult
    uploadingType = target
    scope.launch {
      val res = assetsRepo.uploadAssetAudio(uri, vipLevel, target)
      res.onSuccess { uploaded ->
        val curr = assetsRepo.assetFor(vipLevel, target)
        val saveRes = assetsRepo.saveSingleAsset(
          curr.copy(
            audioUrl = uploaded.url,
            audioFileName = uploaded.fileName,
            audioDurationSec = uploaded.durationSec
          )
        )
        if (saveRes.isSuccess) {
          Toast.makeText(
            context,
            "Uploaded audio (${uploaded.durationSec}s) for VIP $vipLevel ${target.label}",
            Toast.LENGTH_SHORT
          ).show()
        } else {
          Toast.makeText(context, saveRes.exceptionOrNull()?.message ?: "Audio save failed", Toast.LENGTH_LONG).show()
        }
      }.onFailure { err ->
        Toast.makeText(context, err.message ?: "Audio upload failed", Toast.LENGTH_LONG).show()
      }
      uploadingType = null
    }
  }

  val audioCapableTypes = remember { VipStudioAssetType.ALL.filter { it.supportsAudio } }

  Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
    Text(
      text = "VIP $vipLevel Sound & Effects (Audio Studio)",
      color = EnterpriseColors.GoldBright,
      fontWeight = FontWeight.Bold,
      fontSize = 13.sp
    )
    Text(
      text = "Upload MP3, WAV, AAC, M4A, or OGG per asset. Single-track guard prevents overlapping audio.",
      color = EnterpriseColors.TextMuted,
      fontSize = 10.sp
    )

    audioCapableTypes.forEach { assetType ->
      val cfg = levelAssets[assetType] ?: VipStudioAssetConfig.defaultFor(vipLevel, assetType)
      var local by remember(cfg) { mutableStateOf(cfg) }
      val key = "vip_${vipLevel}_${assetType.key}"
      val isPlaying = playingKey == key
      val isUploading = uploadingType == assetType

      Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF15192B)),
        border = BorderStroke(0.8.dp, if (cfg.hasAudio) Color(0xFF38BDF8).copy(alpha = 0.65f) else Color.White.copy(alpha = 0.14f)),
        modifier = Modifier.fillMaxWidth().testTag("vip_audio_card_${vipLevel}_${assetType.key}")
      ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
              Icon(Icons.Default.Audiotrack, contentDescription = null, tint = if (cfg.hasAudio) Color(0xFF38BDF8) else EnterpriseColors.TextMuted, modifier = Modifier.size(20.dp))
              Column {
                Text("${assetType.emoji} ${assetType.label} Audio", color = EnterpriseColors.TextMain, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                val durLabel = "${cfg.audioDurationSec / 60}:${(cfg.audioDurationSec % 60).toString().padStart(2, '0')}"
                Text(
                  text = if (cfg.hasAudio) "${cfg.audioFileName.ifBlank { "Uploaded audio" }} • $durLabel" else "No audio attached",
                  color = if (cfg.hasAudio) Color(0xFF4ADE80) else Color(0xFFFBBF24),
                  fontSize = 9.5.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
            }
            if (cfg.hasAudio) {
              IconButton(
                onClick = {
                  VipAudioPreviewPlayer.play(
                    context = context,
                    url = cfg.audioUrl,
                    key = key,
                    volume = local.audioVolume,
                    loop = local.audioLoop,
                    onError = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                  )
                },
                modifier = Modifier.size(48.dp)
              ) {
                Icon(
                  imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                  contentDescription = if (isPlaying) "Stop audio" else "Play audio",
                  tint = Color(0xFF4ADE80)
                )
              }
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(
              onClick = {
                activeAudioType = assetType
                audioPickerLauncher.launch(
                  arrayOf("audio/mpeg", "audio/wav", "audio/x-wav", "audio/aac", "audio/x-aac", "audio/mp4", "audio/ogg", "audio/*")
                )
              },
              enabled = !isUploading,
              colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7), contentColor = Color.White),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
              modifier = Modifier.height(36.dp)
            ) {
              if (isUploading) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
              } else {
                Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (cfg.hasAudio) "Replace Audio" else "Upload Audio", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
              }
            }
            if (cfg.hasAudio) {
              OutlinedButton(
                onClick = {
                  VipAudioPreviewPlayer.stop()
                  scope.launch {
                    assetsRepo.saveSingleAsset(cfg.copy(audioUrl = "", audioFileName = ""))
                    Toast.makeText(context, "Audio removed", Toast.LENGTH_SHORT).show()
                  }
                },
                border = BorderStroke(0.8.dp, EnterpriseColors.Crimson),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(36.dp)
              ) {
                Text("Remove", color = EnterpriseColors.Crimson, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
              }
            }
          }

          // Volume, Duration, Auto-Play & Loop Controls
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Vol ${(local.audioVolume * 100).toInt()}%", color = EnterpriseColors.TextMuted, fontSize = 10.sp)
            Slider(
              value = local.audioVolume,
              onValueChange = { local = local.copy(audioVolume = it) },
              valueRange = 0f..1f,
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = local.audioDurationSec.toString(),
              onValueChange = { raw -> local = local.copy(audioDurationSec = raw.filter(Char::isDigit).toIntOrNull()?.coerceIn(1, 60) ?: local.audioDurationSec) },
              label = { Text("Sec", fontSize = 9.sp) },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.width(68.dp)
            )
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Switch(checked = local.audioAutoPlay, onCheckedChange = { local = local.copy(audioAutoPlay = it) })
              Spacer(modifier = Modifier.width(4.dp))
              Text("Auto-Play", color = EnterpriseColors.TextMain, fontSize = 10.5.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              Switch(checked = local.audioLoop, onCheckedChange = { local = local.copy(audioLoop = it) })
              Spacer(modifier = Modifier.width(4.dp))
              Text("Loop", color = EnterpriseColors.TextMain, fontSize = 10.5.sp)
            }
            Button(
              onClick = {
                scope.launch {
                  val res = assetsRepo.saveSingleAsset(local)
                  Toast.makeText(
                    context,
                    res.fold({ "Saved audio settings" }, { it.message ?: "Saved" }),
                    Toast.LENGTH_SHORT
                  ).show()
                }
              },
              colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
              modifier = Modifier.height(34.dp)
            ) {
              Text("Save", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun VipSingleAssetPreviewDialog(
  config: VipStudioAssetConfig,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val playingKey by VipAudioPreviewPlayer.playingKey.collectAsState()
  val key = "preview_dlg_${config.vipLevel}_${config.type.key}"
  val isPlaying = playingKey == key

  val bg = parseSafeHexColor(config.bgColorHex, Color(0xFF1F1135))
  val borderCol = parseSafeHexColor(config.borderColorHex, EnterpriseColors.GoldPrimary)
  val textCol = parseSafeHexColor(config.textColorHex, Color.White)

  val inf = rememberInfiniteTransition(label = "asset_live_preview")
  val scaleAnim by inf.animateFloat(
    initialValue = if (config.animationStyle == "PULSE") 0.94f else 1f,
    targetValue = if (config.animationStyle == "PULSE") 1.06f else 1f,
    animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "asset_scale"
  )

  Dialog(onDismissRequest = onDismiss) {
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = bg,
      border = BorderStroke(1.6.dp, borderCol),
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(18.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = "VIP ${config.vipLevel} • ${config.type.label}",
            color = borderCol,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 14.sp
          )
          IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Default.Close, contentDescription = "Close preview", tint = Color.White)
          }
        }

        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .fillMaxWidth()
            .height(170.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.6f))))
            .border(1.dp, borderCol.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
        ) {
          if (config.isConfigured) {
            AnimatedCosmeticImage(
              mediaUrl = config.mediaUrl,
              contentDescription = config.displayName,
              contentScale = if (config.type == VipStudioAssetType.PROFILE_CARD) ContentScale.Crop else ContentScale.Fit,
              modifier = Modifier
                .size(config.sizeDp.coerceIn(64, 150).dp)
                .scale(scaleAnim)
            )
          } else {
            Text(config.type.emoji, fontSize = 54.sp, modifier = Modifier.scale(scaleAnim))
          }
        }

        if (config.type == VipStudioAssetType.CHAT_BUBBLE || config.type == VipStudioAssetType.PROFILE_CARD) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = bg.copy(alpha = 0.9f),
            border = BorderStroke(1.dp, borderCol)
          ) {
            Text(
              text = config.sampleText.ifBlank { "Welcome to VIP ${config.vipLevel}!" },
              color = textCol,
              fontSize = 12.5.sp,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            )
          }
        }

        Text(
          text = "Animation: ${config.animationStyle} • Position: ${config.position} • ${config.sizeDp}dp • ${config.durationSec}s",
          color = Color.White.copy(alpha = 0.78f),
          fontSize = 10.5.sp
        )

        if (config.hasAudio) {
          Button(
            onClick = {
              VipAudioPreviewPlayer.play(
                context = context,
                url = config.audioUrl,
                key = key,
                volume = config.audioVolume,
                loop = config.audioLoop,
                onError = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
              )
            },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A), contentColor = Color.White),
            modifier = Modifier.fillMaxWidth().height(44.dp)
          ) {
            Icon(if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (isPlaying) "Stop Audio Preview" else "Play Audio Preview", fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}

private fun parseSafeHexColor(hex: String, fallback: Color): Color {
  val clean = hex.trim().removePrefix("#").removePrefix("0x").removePrefix("0X")
  val parsed = clean.toLongOrNull(16) ?: return fallback
  return if (clean.length == 6) Color(0xFF000000L or parsed) else Color(parsed)
}
