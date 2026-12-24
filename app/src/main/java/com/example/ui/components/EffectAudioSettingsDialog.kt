package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.UserEffectAudioSettings
import com.example.data.repository.EffectManagementRepository
import com.example.ui.theme.LivoCyanLight
import com.example.ui.theme.LivoGoldLight
import kotlinx.coroutines.launch

@Composable
fun EffectAudioSettingsDialog(
  userId: String,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val repo = remember(context) { EffectManagementRepository.get(context) }
  val savedSettings by repo.userAudioSettings.collectAsState()
  var local by remember(savedSettings, userId) { mutableStateOf(repo.getUserAudioSettingsFor(userId)) }

  fun updateAndPersist(next: UserEffectAudioSettings) {
    local = next
    if (userId.isNotBlank()) {
      scope.launch { repo.saveUserAudioSettings(userId, next) }
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = Color(0xFF13162B),
      border = BorderStroke(1.dp, Color(0xFF334155)),
      modifier = Modifier
        .fillMaxWidth(0.92f)
        .widthIn(max = 460.dp)
        .testTag("effect_audio_settings_dialog")
    ) {
      Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(18.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(
              imageVector = if (local.masterSoundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
              contentDescription = "Effect Sound Settings",
              tint = LivoGoldLight,
              modifier = Modifier.size(22.dp)
            )
            Text(
              text = "Effect Sound Settings",
              color = Color.White,
              fontWeight = FontWeight.Bold,
              fontSize = 17.sp
            )
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("effect_audio_settings_close")
          ) {
            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF94A3B8))
          }
        }

        Surface(
          shape = RoundedCornerShape(10.dp),
          color = Color(0xFF1E293B),
          border = BorderStroke(0.6.dp, Color(0xFF3B82F6).copy(alpha = 0.4f))
        ) {
          Text(
            text = "Turning off any sound switch keeps all visual gift and entry animations active.",
            color = Color(0xFFCBD5E1),
            fontSize = 11.5.sp,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
          )
        }

        // Master Effect Sound
        EffectAudioChannelCard(
          title = "Master Effect Sound",
          subtitle = "All gift & entry audio effects",
          icon = { Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = LivoGoldLight, modifier = Modifier.size(18.dp)) },
          enabled = local.masterSoundEnabled,
          volume = local.masterVolume,
          controlsEnabled = true,
          toggleTag = "effect_audio_master_toggle",
          sliderTag = "effect_audio_master_slider",
          onToggle = { updateAndPersist(local.copy(masterSoundEnabled = it)) },
          onVolumeChange = { updateAndPersist(local.copy(masterVolume = it)) }
        )

        // Gift Effect Sound
        EffectAudioChannelCard(
          title = "Gift Sound Effects",
          subtitle = "Audio synced with voice room gifts",
          icon = { Icon(Icons.Default.CardGiftcard, contentDescription = null, tint = Color(0xFFF472B6), modifier = Modifier.size(18.dp)) },
          enabled = local.giftSoundEnabled,
          volume = local.giftVolume,
          controlsEnabled = local.masterSoundEnabled,
          toggleTag = "effect_audio_gift_toggle",
          sliderTag = "effect_audio_gift_slider",
          onToggle = { updateAndPersist(local.copy(giftSoundEnabled = it)) },
          onVolumeChange = { updateAndPersist(local.copy(giftVolume = it)) }
        )

        // Entry Effect Sound
        EffectAudioChannelCard(
          title = "Entry Effect Sound",
          subtitle = "Audio played when VIP or users enter",
          icon = { Icon(Icons.Default.MeetingRoom, contentDescription = null, tint = LivoCyanLight, modifier = Modifier.size(18.dp)) },
          enabled = local.entrySoundEnabled,
          volume = local.entryVolume,
          controlsEnabled = local.masterSoundEnabled,
          toggleTag = "effect_audio_entry_toggle",
          sliderTag = "effect_audio_entry_slider",
          onToggle = { updateAndPersist(local.copy(entrySoundEnabled = it)) },
          onVolumeChange = { updateAndPersist(local.copy(entryVolume = it)) }
        )

        Button(
          onClick = {
            updateAndPersist(local)
            onDismiss()
          },
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED)),
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("effect_audio_settings_done")
        ) {
          Text("Save & Close", color = Color.White, fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

@Composable
private fun EffectAudioChannelCard(
  title: String,
  subtitle: String,
  icon: @Composable () -> Unit,
  enabled: Boolean,
  volume: Float,
  controlsEnabled: Boolean,
  toggleTag: String,
  sliderTag: String,
  onToggle: (Boolean) -> Unit,
  onVolumeChange: (Float) -> Unit
) {
  val pct = (volume.coerceIn(0f, 1f) * 100).toInt()
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = Color(0xFF1A1F38),
    border = BorderStroke(0.6.dp, if (enabled && controlsEnabled) Color(0xFF475569) else Color(0xFF283048)),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f)
        ) {
          icon()
          Column {
            Text(title, color = if (controlsEnabled) Color.White else Color(0xFF64748B), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Text(subtitle, color = Color(0xFF94A3B8), fontSize = 10.5.sp)
          }
        }
        Switch(
          checked = enabled,
          enabled = controlsEnabled,
          onCheckedChange = onToggle,
          modifier = Modifier.testTag(toggleTag)
        )
      }
      Spacer(modifier = Modifier.height(4.dp))
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        Text(
          text = "Vol $pct%",
          color = if (enabled && controlsEnabled) LivoGoldLight else Color(0xFF64748B),
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.width(56.dp)
        )
        Slider(
          value = volume.coerceIn(0f, 1f),
          onValueChange = onVolumeChange,
          enabled = enabled && controlsEnabled,
          modifier = Modifier
            .weight(1f)
            .testTag(sliderTag)
        )
      }
    }
  }
}
