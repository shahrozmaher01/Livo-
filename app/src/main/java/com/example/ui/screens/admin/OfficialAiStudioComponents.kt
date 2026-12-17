package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.EntryEffectEntity
import com.example.data.repository.ManagerAssetsEngine
import com.example.ui.components.LivoMediaImage
import com.example.ui.screens.enterprise.EnterpriseColors
import com.example.ui.screens.enterprise.enterpriseTextFieldColors
import com.example.ui.screens.room.RoomEntryEffectOverlay

@Composable
fun OfficialAiPromptEditorCard(
  category: ManagerAssetsEngine.OfficialStudioCategory,
  prompt: String,
  onPromptChange: (String) -> Unit,
  currentImageUrl: String,
  isGenerating: Boolean,
  aiError: String?,
  aiDraft: ManagerAssetsEngine.AiStudioGeneratedDraft?,
  onGenerate: () -> Unit,
  onIterate: () -> Unit,
  onAccept: () -> Unit,
  onReject: () -> Unit
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = EnterpriseColors.SurfaceElevated.copy(alpha = 0.72f),
    border = BorderStroke(0.9.dp, EnterpriseColors.Violet.copy(alpha = 0.55f)),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("studio_ai_prompt_card")
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = EnterpriseColors.Sky, modifier = Modifier.size(18.dp))
        Text(
          text = "AI Prompt Studio (${category.label})",
          color = EnterpriseColors.Sky,
          fontWeight = FontWeight.Bold,
          fontSize = 12.5.sp
        )
      }

      OutlinedTextField(
        value = prompt,
        onValueChange = onPromptChange,
        label = { Text("Describe the asset visual, colors, and style") },
        placeholder = { Text("e.g. Celestial neon violet dragon halo with glowing cyan sparks") },
        colors = enterpriseTextFieldColors(),
        minLines = 2,
        maxLines = 3,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("studio_ai_prompt_input")
      )

      Button(
        onClick = onGenerate,
        enabled = !isGenerating && prompt.isNotBlank(),
        colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Violet, contentColor = Color.White),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .testTag("studio_ai_generate_button")
      ) {
        if (isGenerating) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Synthesizing with Gemini (30-60s)...", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        } else {
          Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Generate Asset with Gemini AI", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
      }

      if (!aiError.isNullOrBlank()) {
        Text(
          text = aiError,
          color = EnterpriseColors.Crimson,
          fontSize = 11.5.sp,
          modifier = Modifier.testTag("studio_ai_error_text")
        )
      }

      if (aiDraft != null) {
        HorizontalDivider(color = EnterpriseColors.BorderSubtle)
        Text("Side-by-Side AI Preview", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
            Text("Current", color = EnterpriseColors.TextMuted, fontSize = 10.5.sp)
            Spacer(modifier = Modifier.height(4.dp))
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(88.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(EnterpriseColors.SurfaceCard)
            ) {
              if (currentImageUrl.isNotBlank()) {
                LivoMediaImage(
                  model = currentImageUrl,
                  contentDescription = "Current Asset",
                  contentScale = ContentScale.Fit,
                  modifier = Modifier.fillMaxSize()
                )
              } else {
                Text("None", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
              }
            }
          }
          Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
            Text("AI Generated", color = EnterpriseColors.Emerald, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Image(
              bitmap = aiDraft.previewBitmap.asImageBitmap(),
              contentDescription = aiDraft.spec.name,
              contentScale = ContentScale.Fit,
              modifier = Modifier
                .size(88.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(EnterpriseColors.SurfaceCard)
            )
          }
        }
        Text(
          text = "${aiDraft.spec.name} • ${aiDraft.spec.animationStyle} • ${aiDraft.spec.recommendedCoins}c",
          color = EnterpriseColors.TextMain,
          fontWeight = FontWeight.SemiBold,
          fontSize = 11.5.sp
        )
        if (aiDraft.spec.description.isNotBlank()) {
          Text(aiDraft.spec.description, color = EnterpriseColors.TextMuted, fontSize = 10.5.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          Button(
            onClick = onAccept,
            colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Emerald, contentColor = Color.Black),
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("studio_ai_accept_button")
          ) {
            Text("Accept", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
          }
          OutlinedButton(
            onClick = onIterate,
            enabled = !isGenerating,
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("studio_ai_iterate_button")
          ) {
            Text("Iterate", fontSize = 11.5.sp, color = EnterpriseColors.Sky)
          }
          OutlinedButton(
            onClick = onReject,
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("studio_ai_reject_button")
          ) {
            Text("Reject", fontSize = 11.5.sp, color = EnterpriseColors.Crimson)
          }
        }
      }
    }
  }
}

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
  onClearBackground: () -> Unit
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
        Text(if (videoUrl.isNotBlank()) "Video OK" else "Pick Video", fontSize = 11.sp)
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
    if (videoUrl.isNotBlank() || soundUrl.isNotBlank() || backgroundUrl.isNotBlank()) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (videoUrl.isNotBlank()) {
          TextButton(onClick = onClearVideo, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Clear Video", color = EnterpriseColors.Crimson, fontSize = 11.sp)
          }
        }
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
