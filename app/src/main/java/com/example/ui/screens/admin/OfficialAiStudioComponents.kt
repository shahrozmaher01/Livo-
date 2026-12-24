package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.EntryEffectEntity
import com.example.data.model.EntryEffectTargetType
import com.example.data.repository.ManagerAssetsEngine
import com.example.ui.components.LivoMediaImage
import com.example.ui.screens.enterprise.EnterpriseColors
import com.example.ui.screens.enterprise.enterpriseTextFieldColors
import com.example.ui.screens.room.RoomEntryEffectOverlay

@Composable
fun EntryEffectStudioControls(
  animationStyle: String,
  onStyleChange: (String) -> Unit,
  speedMultiplier: Float,
  onSpeedChange: (Float) -> Unit,
  displayPosition: String,
  onPositionChange: (String) -> Unit,
  videoUrl: String,
  soundUrl: String,
  backgroundUrl: String,
  isUploading: Boolean,
  onPickVideo: () -> Unit,
  onPickAudio: () -> Unit,
  onPickBackground: () -> Unit,
  onClearVideo: () -> Unit,
  onClearAudio: () -> Unit,
  onClearBackground: () -> Unit,
  videoPreviewLabel: String? = null,
  videoError: String? = null,
  showTargetSelector: Boolean = false,
  targetType: String = EntryEffectTargetType.EQUIPPED,
  targetValue: String = "",
  onTargetTypeChange: (String) -> Unit = {},
  onTargetValueChange: (String) -> Unit = {}
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("Entry Effect Animation Style", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      items(listOf("ROYAL_ARRIVAL", "NEON_STREAK", "PHOENIX_FLAME", "STAR_PORTAL")) { style ->
        FilterChip(
          selected = animationStyle == style,
          onClick = { onStyleChange(style) },
          label = { Text(style, fontSize = 10.sp) }
        )
      }
    }

    Text("Display Position", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      listOf("BELOW_SEATS", "CENTER", "FULL_SCREEN").forEach { pos ->
        FilterChip(
          selected = displayPosition == pos,
          onClick = { onPositionChange(pos) },
          label = { Text(pos, fontSize = 10.sp) }
        )
      }
    }

    Text(
      text = "Playback Speed: ${String.format("%.1fx", speedMultiplier)}",
      color = EnterpriseColors.TextMuted,
      fontSize = 11.sp
    )
    Slider(
      value = speedMultiplier.coerceIn(0.5f, 2.5f),
      onValueChange = onSpeedChange,
      valueRange = 0.5f..2.5f
    )

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      OutlinedButton(
        onClick = onPickVideo,
        enabled = !isUploading,
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 48.dp)
          .testTag("studio_entry_pick_video_button")
      ) {
        Icon(Icons.Default.VideoLibrary, contentDescription = "Pick Effect Video", modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(if (isUploading) "Uploading..." else "Pick Video", fontSize = 11.sp)
      }
      OutlinedButton(
        onClick = onPickAudio,
        enabled = !isUploading,
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 48.dp)
          .testTag("studio_entry_pick_audio_button")
      ) {
        Icon(Icons.Default.Audiotrack, contentDescription = "Pick Effect Sound", modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(if (soundUrl.isNotBlank()) "Sound OK" else "Pick Audio", fontSize = 11.sp)
      }
    }
    Text(
      text = "Entry video: MP4 only, up to 5 MB (uploaded to Firebase Storage on Save)",
      color = EnterpriseColors.TextMuted,
      fontSize = 10.sp
    )
    if (!videoPreviewLabel.isNullOrBlank() || videoUrl.isNotBlank()) {
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = EnterpriseColors.SurfaceElevated,
        border = BorderStroke(0.8.dp, EnterpriseColors.Sky.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = EnterpriseColors.Sky.copy(alpha = 0.18f),
            modifier = Modifier.size(40.dp)
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(Icons.Default.PlayArrow, contentDescription = "Entry Video Preview", tint = EnterpriseColors.Sky)
            }
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = videoPreviewLabel ?: "Saved MP4 Entry Video",
              color = EnterpriseColors.TextMain,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1
            )
            Text(
              text = if (!videoPreviewLabel.isNullOrBlank()) "Uploads to Firebase Storage on Save" else "Stored as URL in Firestore",
              color = EnterpriseColors.Sky,
              fontSize = 9.5.sp
            )
          }
          TextButton(
            onClick = onClearVideo,
            enabled = !isUploading,
            modifier = Modifier.heightIn(min = 48.dp).testTag("studio_entry_remove_video_button")
          ) {
            Text("Remove", color = EnterpriseColors.Crimson, fontSize = 11.sp)
          }
        }
      }
    }
    videoError?.let {
      Text(it, color = EnterpriseColors.Crimson, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
    }

    if (showTargetSelector) {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Apply Entry Video To", color = EnterpriseColors.GoldBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(EntryEffectTargetType.options, key = { it.first }) { (key, label) ->
            FilterChip(
              selected = targetType == key,
              onClick = { onTargetTypeChange(key) },
              label = { Text(label, fontSize = 10.sp) },
              modifier = Modifier.testTag("studio_entry_target_$key")
            )
          }
        }
        when (targetType) {
          EntryEffectTargetType.USER_ID -> {
            OutlinedTextField(
              value = targetValue,
              onValueChange = onTargetValueChange,
              label = { Text("User ID or 8-digit MILO ID") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("studio_entry_target_user_input")
            )
          }
          EntryEffectTargetType.LEVEL -> {
            OutlinedTextField(
              value = targetValue,
              onValueChange = { onTargetValueChange(it.filter(Char::isDigit)) },
              label = { Text("Minimum User Level (e.g. 10)") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("studio_entry_target_level_input")
            )
          }
          EntryEffectTargetType.VIP -> {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items((1..7).toList()) { lvl ->
                FilterChip(
                  selected = targetValue == lvl.toString(),
                  onClick = { onTargetValueChange(lvl.toString()) },
                  label = { Text("VIP $lvl+", fontSize = 10.sp) },
                  modifier = Modifier.testTag("studio_entry_target_vip_$lvl")
                )
              }
            }
          }
          EntryEffectTargetType.ROLE -> {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(EntryEffectTargetType.roleOptions, key = { it.first }) { (key, label) ->
                FilterChip(
                  selected = targetValue.equals(key, ignoreCase = true),
                  onClick = { onTargetValueChange(key) },
                  label = { Text(label, fontSize = 10.sp) },
                  modifier = Modifier.testTag("studio_entry_target_role_$key")
                )
              }
            }
          }
          else -> {
            Text(
              text = "Plays for users who equip or are assigned this entry effect.",
              color = EnterpriseColors.TextMuted,
              fontSize = 10.sp
            )
          }
        }
      }
    }

    OutlinedButton(
      onClick = onPickBackground,
      enabled = !isUploading,
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .testTag("studio_entry_pick_bg_button")
    ) {
      Icon(Icons.Default.Wallpaper, contentDescription = "Pick Entry Background", modifier = Modifier.size(16.dp))
      Spacer(modifier = Modifier.width(6.dp))
      Text(if (backgroundUrl.isNotBlank()) "Custom Background Attached" else "Pick Entry Background Visual", fontSize = 11.sp)
    }
    if (soundUrl.isNotBlank() || backgroundUrl.isNotBlank()) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (soundUrl.isNotBlank()) {
          TextButton(onClick = onClearAudio, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Clear Audio", color = EnterpriseColors.Crimson, fontSize = 11.sp)
          }
        }
        if (backgroundUrl.isNotBlank()) {
          TextButton(onClick = onClearBackground, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Clear BG", color = EnterpriseColors.Crimson, fontSize = 11.sp)
          }
        }
      }
    }
  }
}

@Composable
fun AssetLivePreviewDialog(
  category: ManagerAssetsEngine.OfficialStudioCategory,
  title: String,
  subtitle: String,
  mediaUrl: String,
  animationStyle: String,
  primaryColorHex: Long,
  secondaryColorHex: Long,
  durationSec: Int,
  videoUrl: String,
  soundUrl: String,
  backgroundUrl: String,
  onDismiss: () -> Unit
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = EnterpriseColors.SurfaceCard,
    title = {
      Text("Live Studio Preview • ${category.label}", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (category == ManagerAssetsEngine.OfficialStudioCategory.ENTRY_EFFECT) {
          RoomEntryEffectOverlay(
            userName = title.ifBlank { "VIP Guest" },
            avatarUrl = mediaUrl,
            effect = EntryEffectEntity(
              name = title.ifBlank { "Entry Effect" },
              mediaUrl = mediaUrl,
              animationStyle = animationStyle,
              primaryColorHex = primaryColorHex,
              secondaryColorHex = secondaryColorHex,
              durationSec = durationSec.coerceIn(2, 8),
              videoUrl = videoUrl,
              soundUrl = soundUrl,
              backgroundUrl = backgroundUrl
            ),
            visible = true,
            onFinished = {}
          )
        } else if (mediaUrl.isNotBlank()) {
          LivoMediaImage(
            model = mediaUrl,
            contentDescription = title,
            contentScale = ContentScale.Fit,
            modifier = Modifier
              .size(160.dp)
              .clip(RoundedCornerShape(16.dp))
              .background(EnterpriseColors.SurfaceElevated)
          )
        }
        Text(title.ifBlank { "Untitled Asset" }, color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        if (subtitle.isNotBlank()) {
          Text(subtitle, color = EnterpriseColors.TextMuted, fontSize = 11.5.sp)
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp)
      ) {
        Text("Close Preview")
      }
    }
  )
}
