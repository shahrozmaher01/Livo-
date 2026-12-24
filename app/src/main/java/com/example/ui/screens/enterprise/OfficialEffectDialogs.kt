package com.example.ui.screens.enterprise

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.audio.EffectAudioPlayerManager
import com.example.data.model.*
import com.example.data.repository.EffectManagementRepository
import com.example.ui.components.AnimatedCosmeticImage
import com.example.ui.components.Media3VideoOverlay
import kotlinx.coroutines.launch

@Composable
internal fun EffectLivePreviewDialog(
  title: String,
  animationUrl: String,
  animationMimeType: String,
  fallbackEmoji: String = "✨",
  audioUrl: String,
  audioName: String,
  audioEnabled: Boolean,
  animationEnabled: Boolean,
  volume: Float,
  durationSec: Int,
  audioPlayer: EffectAudioPlayerManager,
  onDismiss: () -> Unit
) {
  val previewKey = remember(title, animationUrl, audioUrl) { "modal_preview_${title.hashCode()}" }
  val previewPlayingId by audioPlayer.previewPlayingId.collectAsState()
  val isAudioPlaying = previewPlayingId == previewKey
  var isRunning by remember { mutableStateOf(false) }

  val isVideo = remember(animationUrl, animationMimeType) {
    animationUrl.isNotBlank() && (
      animationMimeType.startsWith("video/", ignoreCase = true) ||
        animationUrl.lowercase().let { it.endsWith(".mp4") || it.endsWith(".webm") }
      )
  }

  DisposableEffect(previewKey) {
    onDispose { audioPlayer.stopPreview() }
  }

  Dialog(
    onDismissRequest = {
      audioPlayer.stopPreview()
      onDismiss()
    },
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = EnterpriseColors.SurfaceCard,
      border = BorderStroke(1.dp, EnterpriseColors.GoldBorder),
      modifier = Modifier
        .fillMaxWidth(0.92f)
        .widthIn(max = 460.dp)
        .testTag("effect_live_preview_dialog")
    ) {
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(16.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = "Preview: $title",
            color = EnterpriseColors.GoldBright,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
          )
          IconButton(onClick = {
            audioPlayer.stopPreview()
            onDismiss()
          }) {
            Icon(Icons.Default.Close, contentDescription = "Close preview", tint = EnterpriseColors.TextMuted)
          }
        }

        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .background(EnterpriseColors.BgDark, RoundedCornerShape(12.dp))
        ) {
          if (!animationEnabled) {
            Text(
              text = "Visual animation is disabled",
              color = EnterpriseColors.TextMuted,
              fontSize = 12.sp
            )
          } else if (isRunning && animationUrl.isNotBlank()) {
            if (isVideo) {
              Media3VideoOverlay(
                videoSourceUrl = animationUrl,
                cacheKey = "official_preview_${animationUrl.hashCode()}",
                mutedByDefault = true,
                showMuteToggle = false,
                showOverlayControls = false,
                useCoverResize = false,
                isMutedExternally = true,
                maxDurationMs = durationSec.coerceIn(1, 20) * 1000L,
                modifier = Modifier.fillMaxSize(),
                onFinished = {
                  isRunning = false
                  audioPlayer.stopPreview()
                }
              )
            } else {
              AnimatedCosmeticImage(
                mediaUrl = animationUrl,
                contentDescription = title,
                modifier = Modifier.fillMaxSize()
              )
            }
          } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(fallbackEmoji, fontSize = 44.sp)
              Text(
                text = if (animationUrl.isBlank()) "No animation file attached yet" else "Tap Play Preview to test animation + audio",
                color = EnterpriseColors.TextMuted,
                fontSize = 11.sp
              )
            }
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(Icons.Default.GraphicEq, contentDescription = null, tint = EnterpriseColors.Sky, modifier = Modifier.size(16.dp))
          Text(
            text = when {
              !audioEnabled -> "Audio: Disabled"
              audioUrl.isBlank() -> "Audio: None selected"
              else -> "Audio: ${audioName.ifBlank { "Custom sound" }} (${(volume * 100).toInt()}%)"
            },
            color = EnterpriseColors.TextMain,
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          Button(
            onClick = {
              if (isRunning || isAudioPlaying) {
                isRunning = false
                audioPlayer.stopPreview()
              } else {
                isRunning = animationEnabled
                if (audioEnabled && audioUrl.isNotBlank()) {
                  audioPlayer.playPreview(
                    previewKey = previewKey,
                    audioUrl = audioUrl,
                    volume = volume,
                    maxDurationSec = durationSec.coerceIn(1, 20),
                    onCompleted = { isRunning = false }
                  )
                }
              }
            },
            colors = ButtonDefaults.buttonColors(
              containerColor = if (isRunning || isAudioPlaying) EnterpriseColors.Crimson else EnterpriseColors.Emerald
            ),
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("effect_preview_play_stop_btn")
          ) {
            Icon(
              imageVector = if (isRunning || isAudioPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
              contentDescription = null,
              tint = Color.White,
              modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = if (isRunning || isAudioPlaying) "Stop" else "Play Preview",
              color = Color.White,
              fontWeight = FontWeight.Bold
            )
          }
          OutlinedButton(
            onClick = {
              audioPlayer.stopPreview()
              onDismiss()
            },
            modifier = Modifier.heightIn(min = 48.dp)
          ) {
            Text("Close", color = EnterpriseColors.TextMain)
          }
        }
      }
    }
  }
}

@Composable
internal fun GiftEffectEditorDialog(
  existingGift: DynamicGiftEntity?,
  existingConfig: GiftEffectConfig?,
  audioLibrary: List<AudioSoundLibraryItem>,
  actor: UserEntity?,
  effectRepo: EffectManagementRepository,
  audioPlayer: EffectAudioPlayerManager,
  onSaveGiftAndConfig: suspend (gift: DynamicGiftEntity, config: GiftEffectConfig) -> Result<Unit>,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var giftName by remember { mutableStateOf(existingGift?.name ?: existingConfig?.giftName.orEmpty()) }
  var giftEmoji by remember { mutableStateOf(existingGift?.iconEmoji ?: existingConfig?.iconEmoji ?: "🎁") }
  var coinPrice by remember { mutableStateOf((existingGift?.coinPrice ?: 100L).toString()) }
  var animationUrl by remember { mutableStateOf(existingConfig?.animationUrl ?: existingGift?.videoUrl.orEmpty()) }
  var animationMime by remember { mutableStateOf(existingConfig?.animationMimeType ?: existingGift?.animationMimeType.orEmpty()) }
  var animationEnabled by remember { mutableStateOf(existingConfig?.animationEnabled ?: true) }
  var durationSec by remember { mutableStateOf((existingConfig?.durationSec ?: existingGift?.animationDurationSec ?: 4).coerceIn(1, 20).toFloat()) }
  var selectedSoundId by remember { mutableStateOf(existingConfig?.audioSoundId.orEmpty()) }
  var audioUrl by remember { mutableStateOf(existingConfig?.audioUrl.orEmpty()) }
  var audioName by remember { mutableStateOf(existingConfig?.audioName.orEmpty()) }
  var audioEnabled by remember { mutableStateOf(existingConfig?.audioEnabled ?: (existingGift?.hasSoundEffect ?: true)) }
  var volume by remember { mutableStateOf((existingConfig?.volume ?: 0.85f).coerceIn(0f, 1f)) }
  var isUploading by remember { mutableStateOf(false) }
  var showAudioDropdown by remember { mutableStateOf(false) }
  var showPreview by remember { mutableStateOf(false) }

  val animPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
    if (uri == null) return@rememberLauncherForActivityResult
    isUploading = true
    scope.launch {
      val res = effectRepo.uploadEffectAnimationToCloud(context, actor, uri, "gift_effects")
      isUploading = false
      res.fold(
        onSuccess = { (url, mime) ->
          animationUrl = url
          animationMime = mime
          Toast.makeText(context, "Gift animation uploaded", Toast.LENGTH_SHORT).show()
        },
        onFailure = { Toast.makeText(context, it.message ?: "Upload failed", Toast.LENGTH_LONG).show() }
      )
    }
  }

  val directAudioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
    if (uri == null) return@rememberLauncherForActivityResult
    isUploading = true
    scope.launch {
      val res = effectRepo.uploadAudioToCloud(
        context = context,
        actor = actor,
        uri = uri,
        name = "${giftName.ifBlank { "Gift" }} Sound",
        usageType = EffectAudioUsage.GIFT,
        defaultVolume = volume
      )
      isUploading = false
      res.fold(
        onSuccess = { snd ->
          selectedSoundId = snd.soundId
          audioUrl = snd.audioUrl
          audioName = snd.name
          audioEnabled = true
          Toast.makeText(context, "Audio uploaded & linked", Toast.LENGTH_SHORT).show()
        },
        onFailure = { Toast.makeText(context, it.message ?: "Audio upload failed", Toast.LENGTH_LONG).show() }
      )
    }
  }

  val eligibleSounds = remember(audioLibrary) {
    audioLibrary.filter { it.isEnabled && (it.usageType == EffectAudioUsage.GIFT || it.usageType == EffectAudioUsage.BOTH) }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = EnterpriseColors.SurfaceCard,
      border = BorderStroke(1.dp, EnterpriseColors.GoldBorder),
      modifier = Modifier
        .fillMaxWidth(0.94f)
        .widthIn(max = 520.dp)
        .heightIn(max = 680.dp)
    ) {
      Column(modifier = Modifier.padding(16.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = if (existingGift == null) "Add Gift Effect" else "Edit Gift Effect",
            color = EnterpriseColors.GoldBright,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp
          )
          IconButton(onClick = onDismiss) {
            Icon(Icons.Default.Close, contentDescription = "Close", tint = EnterpriseColors.TextMuted)
          }
        }

        LazyColumn(
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f, fill = false)
        ) {
          item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              OutlinedTextField(
                value = giftName,
                onValueChange = { giftName = it },
                label = { Text("Gift Name") },
                singleLine = true,
                modifier = Modifier.weight(1f)
              )
              OutlinedTextField(
                value = giftEmoji,
                onValueChange = { giftEmoji = it.take(4) },
                label = { Text("Emoji") },
                singleLine = true,
                modifier = Modifier.width(84.dp)
              )
            }
          }
          if (existingGift == null) {
            item {
              OutlinedTextField(
                value = coinPrice,
                onValueChange = { coinPrice = it.filter(Char::isDigit) },
                label = { Text("Coin Price") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
              )
            }
          }
          item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              OutlinedButton(
                onClick = { animPicker.launch(arrayOf("video/*", "image/*")) },
                enabled = !isUploading,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
              ) {
                Icon(Icons.Default.Movie, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (animationUrl.isBlank()) "Upload Anim" else "Replace Anim", fontSize = 11.5.sp)
              }
              OutlinedButton(
                onClick = { directAudioPicker.launch(arrayOf("audio/*")) },
                enabled = !isUploading,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
              ) {
                Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Upload Audio", fontSize = 11.5.sp)
              }
            }
            if (isUploading) {
              LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
            }
            if (animationUrl.isNotBlank()) {
              Text("Anim: ${animationUrl.take(48)}", color = EnterpriseColors.Emerald, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
          item {
            Box {
              OutlinedButton(
                onClick = { showAudioDropdown = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
              ) {
                Icon(Icons.Default.LibraryMusic, contentDescription = null, tint = EnterpriseColors.Sky, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = if (audioName.isBlank()) "Select Audio from Library (Optional)" else "Linked: $audioName",
                  color = EnterpriseColors.TextMain,
                  fontSize = 12.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
              DropdownMenu(expanded = showAudioDropdown, onDismissRequest = { showAudioDropdown = false }) {
                DropdownMenuItem(
                  text = { Text("No audio") },
                  onClick = {
                    selectedSoundId = ""
                    audioUrl = ""
                    audioName = ""
                    showAudioDropdown = false
                  }
                )
                eligibleSounds.forEach { snd ->
                  DropdownMenuItem(
                    text = { Text("${snd.name} (${snd.fileExtension.uppercase()})") },
                    onClick = {
                      selectedSoundId = snd.soundId
                      audioUrl = snd.audioUrl
                      audioName = snd.name
                      volume = snd.defaultVolume
                      audioEnabled = true
                      showAudioDropdown = false
                    }
                  )
                }
              }
            }
          }
          item {
            Text("Duration: ${durationSec.toInt()}s", color = EnterpriseColors.TextMain, fontSize = 12.sp)
            Slider(value = durationSec, onValueChange = { durationSec = it }, valueRange = 1f..20f, steps = 18)
            Text("Audio Volume: ${(volume * 100).toInt()}%", color = EnterpriseColors.TextMain, fontSize = 12.sp)
            Slider(value = volume, onValueChange = { volume = it }, valueRange = 0f..1f)
          }
          item {
            Row(
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.fillMaxWidth()
            ) {
              Text("Enable Visual Animation", color = EnterpriseColors.TextMain, fontSize = 12.5.sp)
              Switch(checked = animationEnabled, onCheckedChange = { animationEnabled = it })
            }
            Row(
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.fillMaxWidth()
            ) {
              Text("Enable Gift Sound", color = EnterpriseColors.TextMain, fontSize = 12.5.sp)
              Switch(checked = audioEnabled, onCheckedChange = { audioEnabled = it })
            }
          }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedButton(
            onClick = { showPreview = true },
            modifier = Modifier.heightIn(min = 48.dp)
          ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Preview")
          }
          Button(
            onClick = {
              val cleanName = giftName.trim()
              if (cleanName.isBlank()) {
                Toast.makeText(context, "Enter a gift name.", Toast.LENGTH_SHORT).show()
                return@Button
              }
              val targetId = existingGift?.id ?: "gift_fx_${System.currentTimeMillis()}"
              val isVideo = animationMime.startsWith("video/", true) ||
                animationUrl.lowercase().let { it.endsWith(".mp4") || it.endsWith(".webm") }
              val updatedGift = (existingGift ?: DynamicGiftEntity(
                id = targetId,
                name = cleanName,
                categoryId = "cat_special",
                categoryName = "Special",
                coinPrice = coinPrice.toLongOrNull()?.coerceAtLeast(1L) ?: 100L,
                iconEmoji = giftEmoji.ifBlank { "🎁" }
              )).copy(
                name = cleanName,
                iconEmoji = giftEmoji.ifBlank { "🎁" },
                videoUrl = if (isVideo) animationUrl else existingGift?.videoUrl.orEmpty(),
                iconUrl = if (!isVideo && animationUrl.isNotBlank()) animationUrl else existingGift?.iconUrl.orEmpty(),
                animationMimeType = animationMime.ifBlank { existingGift?.animationMimeType.orEmpty() },
                animationDurationSec = durationSec.toInt().coerceIn(1, 20),
                hasSoundEffect = audioEnabled,
                updatedBy = actor?.nickname ?: "OFFICIAL",
                updatedAt = System.currentTimeMillis()
              )
              val cfg = GiftEffectConfig(
                giftId = targetId,
                giftName = cleanName,
                iconEmoji = updatedGift.iconEmoji,
                animationUrl = animationUrl,
                animationMimeType = animationMime,
                animationEnabled = animationEnabled,
                durationSec = durationSec.toInt().coerceIn(1, 20),
                audioSoundId = selectedSoundId,
                audioUrl = audioUrl,
                audioName = audioName,
                audioEnabled = audioEnabled,
                volume = volume,
                updatedBy = actor?.nickname ?: "OFFICIAL"
              )
              scope.launch {
                val res = onSaveGiftAndConfig(updatedGift, cfg)
                res.fold(
                  onSuccess = {
                    Toast.makeText(context, "Gift effect saved", Toast.LENGTH_SHORT).show()
                    onDismiss()
                  },
                  onFailure = { Toast.makeText(context, it.message ?: "Save failed", Toast.LENGTH_LONG).show() }
                )
              }
            },
            enabled = !isUploading,
            colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
          ) {
            Text("Save Effect", color = EnterpriseColors.BgDark, fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }

  if (showPreview) {
    EffectLivePreviewDialog(
      title = giftName.ifBlank { "Gift Effect" },
      animationUrl = animationUrl,
      animationMimeType = animationMime,
      fallbackEmoji = giftEmoji.ifBlank { "🎁" },
      audioUrl = audioUrl,
      audioName = audioName,
      audioEnabled = audioEnabled,
      animationEnabled = animationEnabled,
      volume = volume,
      durationSec = durationSec.toInt().coerceIn(1, 20),
      audioPlayer = audioPlayer,
      onDismiss = { showPreview = false }
    )
  }
}

@Composable
internal fun EntryEffectEditorDialog(
  existingEffect: EntryEffectEntity?,
  existingMeta: EntryEffectConfigMeta?,
  audioLibrary: List<AudioSoundLibraryItem>,
  actor: UserEntity?,
  effectRepo: EffectManagementRepository,
  audioPlayer: EffectAudioPlayerManager,
  onSaveEntryAndMeta: suspend (effect: EntryEffectEntity, meta: EntryEffectConfigMeta) -> Result<Unit>,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var effectName by remember { mutableStateOf(existingEffect?.name.orEmpty()) }
  var animationUrl by remember { mutableStateOf(existingEffect?.resolvedVideoUrl()?.ifBlank { existingEffect.mediaUrl }.orEmpty()) }
  var animationMime by remember { mutableStateOf(if (existingEffect?.resolvedVideoUrl()?.isNotBlank() == true) "video/mp4" else "") }
  var animationEnabled by remember { mutableStateOf(existingMeta?.animationEnabled ?: true) }
  var durationSec by remember { mutableStateOf((existingEffect?.durationSec ?: 4).coerceIn(2, 15).toFloat()) }
  var priority by remember { mutableStateOf((existingMeta?.priority ?: 5).coerceIn(1, 10).toFloat()) }
  var targetType by remember { mutableStateOf(EntryEffectTargetType.normalize(existingEffect?.targetType)) }
  var targetValue by remember { mutableStateOf(existingEffect?.targetValue.orEmpty()) }
  var selectedSoundId by remember { mutableStateOf(existingMeta?.audioSoundId.orEmpty()) }
  var audioUrl by remember { mutableStateOf(existingMeta?.audioUrl?.ifBlank { existingEffect?.soundUrl.orEmpty() } ?: existingEffect?.soundUrl.orEmpty()) }
  var audioName by remember { mutableStateOf(existingMeta?.audioName.orEmpty()) }
  var audioEnabled by remember { mutableStateOf(existingMeta?.audioEnabled ?: audioUrl.isNotBlank()) }
  var volume by remember { mutableStateOf((existingMeta?.volume ?: 0.85f).coerceIn(0f, 1f)) }
  var isEnabled by remember { mutableStateOf(existingEffect?.isEnabled ?: true) }
  var isUploading by remember { mutableStateOf(false) }
  var showAudioDropdown by remember { mutableStateOf(false) }
  var showPreview by remember { mutableStateOf(false) }

  val animPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
    if (uri == null) return@rememberLauncherForActivityResult
    isUploading = true
    scope.launch {
      val res = effectRepo.uploadEffectAnimationToCloud(context, actor, uri, "entry_effects")
      isUploading = false
      res.fold(
        onSuccess = { (url, mime) ->
          animationUrl = url
          animationMime = mime
          Toast.makeText(context, "Entry animation uploaded", Toast.LENGTH_SHORT).show()
        },
        onFailure = { Toast.makeText(context, it.message ?: "Upload failed", Toast.LENGTH_LONG).show() }
      )
    }
  }

  val directAudioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
    if (uri == null) return@rememberLauncherForActivityResult
    isUploading = true
    scope.launch {
      val res = effectRepo.uploadAudioToCloud(
        context = context,
        actor = actor,
        uri = uri,
        name = "${effectName.ifBlank { "Entry" }} Sound",
        usageType = EffectAudioUsage.ENTRY,
        defaultVolume = volume
      )
      isUploading = false
      res.fold(
        onSuccess = { snd ->
          selectedSoundId = snd.soundId
          audioUrl = snd.audioUrl
          audioName = snd.name
          audioEnabled = true
          Toast.makeText(context, "Entry audio uploaded & linked", Toast.LENGTH_SHORT).show()
        },
        onFailure = { Toast.makeText(context, it.message ?: "Audio upload failed", Toast.LENGTH_LONG).show() }
      )
    }
  }

  val eligibleSounds = remember(audioLibrary) {
    audioLibrary.filter { it.isEnabled && (it.usageType == EffectAudioUsage.ENTRY || it.usageType == EffectAudioUsage.BOTH) }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = EnterpriseColors.SurfaceCard,
      border = BorderStroke(1.dp, EnterpriseColors.GoldBorder),
      modifier = Modifier
        .fillMaxWidth(0.94f)
        .widthIn(max = 520.dp)
        .heightIn(max = 680.dp)
    ) {
      Column(modifier = Modifier.padding(16.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = if (existingEffect == null) "Create Entry Effect" else "Edit Entry Effect",
            color = EnterpriseColors.GoldBright,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp
          )
          IconButton(onClick = onDismiss) {
            Icon(Icons.Default.Close, contentDescription = "Close", tint = EnterpriseColors.TextMuted)
          }
        }

        LazyColumn(
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f, fill = false)
        ) {
          item {
            OutlinedTextField(
              value = effectName,
              onValueChange = { effectName = it },
              label = { Text("Entry Effect Name") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth()
            )
          }
          item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              OutlinedButton(
                onClick = { animPicker.launch(arrayOf("video/*", "image/*")) },
                enabled = !isUploading,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
              ) {
                Icon(Icons.Default.Movie, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (animationUrl.isBlank()) "Upload Anim" else "Replace Anim", fontSize = 11.5.sp)
              }
              OutlinedButton(
                onClick = { directAudioPicker.launch(arrayOf("audio/*")) },
                enabled = !isUploading,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
              ) {
                Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Upload Audio", fontSize = 11.5.sp)
              }
            }
            if (isUploading) {
              LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
            }
          }
          item {
            Box {
              OutlinedButton(
                onClick = { showAudioDropdown = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
              ) {
                Icon(Icons.Default.LibraryMusic, contentDescription = null, tint = EnterpriseColors.Sky, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = if (audioName.isBlank()) "Select Audio from Library (Optional)" else "Linked: $audioName",
                  color = EnterpriseColors.TextMain,
                  fontSize = 12.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
              DropdownMenu(expanded = showAudioDropdown, onDismissRequest = { showAudioDropdown = false }) {
                DropdownMenuItem(
                  text = { Text("No audio") },
                  onClick = {
                    selectedSoundId = ""
                    audioUrl = ""
                    audioName = ""
                    showAudioDropdown = false
                  }
                )
                eligibleSounds.forEach { snd ->
                  DropdownMenuItem(
                    text = { Text("${snd.name} (${snd.fileExtension.uppercase()})") },
                    onClick = {
                      selectedSoundId = snd.soundId
                      audioUrl = snd.audioUrl
                      audioName = snd.name
                      volume = snd.defaultVolume
                      audioEnabled = true
                      showAudioDropdown = false
                    }
                  )
                }
              }
            }
          }
          item {
            Text("Target Rule", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
              EntryEffectTargetType.options.forEach { (key, lbl) ->
                FilterChip(
                  selected = targetType == key,
                  onClick = { targetType = key },
                  label = { Text(lbl, fontSize = 10.sp, maxLines = 1) }
                )
              }
            }
            if (targetType != EntryEffectTargetType.EQUIPPED) {
              OutlinedTextField(
                value = targetValue,
                onValueChange = { targetValue = it },
                label = {
                  Text(
                    when (targetType) {
                      EntryEffectTargetType.USER_ID -> "User ID or Livo ID"
                      EntryEffectTargetType.VIP -> "Min VIP Level (1-7)"
                      EntryEffectTargetType.LEVEL -> "Min User Level"
                      else -> "Role (e.g. MANAGER, SUPER_ADMIN, BD)"
                    }
                  )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
              )
            }
          }
          item {
            Text("Duration: ${durationSec.toInt()}s", color = EnterpriseColors.TextMain, fontSize = 12.sp)
            Slider(value = durationSec, onValueChange = { durationSec = it }, valueRange = 2f..15f, steps = 12)
            Text("Priority: ${priority.toInt()} / 10", color = EnterpriseColors.TextMain, fontSize = 12.sp)
            Slider(value = priority, onValueChange = { priority = it }, valueRange = 1f..10f, steps = 8)
            Text("Audio Volume: ${(volume * 100).toInt()}%", color = EnterpriseColors.TextMain, fontSize = 12.sp)
            Slider(value = volume, onValueChange = { volume = it }, valueRange = 0f..1f)
          }
          item {
            Row(
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.fillMaxWidth()
            ) {
              Text("Effect Enabled", color = EnterpriseColors.TextMain, fontSize = 12.5.sp)
              Switch(checked = isEnabled, onCheckedChange = { isEnabled = it })
            }
            Row(
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.fillMaxWidth()
            ) {
              Text("Visual Animation Enabled", color = EnterpriseColors.TextMain, fontSize = 12.5.sp)
              Switch(checked = animationEnabled, onCheckedChange = { animationEnabled = it })
            }
            Row(
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.fillMaxWidth()
            ) {
              Text("Entry Sound Enabled", color = EnterpriseColors.TextMain, fontSize = 12.5.sp)
              Switch(checked = audioEnabled, onCheckedChange = { audioEnabled = it })
            }
          }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedButton(onClick = { showPreview = true }, modifier = Modifier.heightIn(min = 48.dp)) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Preview")
          }
          Button(
            onClick = {
              val cleanName = effectName.trim()
              if (cleanName.isBlank()) {
                Toast.makeText(context, "Enter an entry effect name.", Toast.LENGTH_SHORT).show()
                return@Button
              }
              val isVideo = animationMime.startsWith("video/", true) ||
                animationUrl.lowercase().let { it.endsWith(".mp4") || it.endsWith(".webm") }
              val targetId = existingEffect?.effectId ?: "eff_${System.currentTimeMillis()}"
              val updatedEffect = (existingEffect ?: EntryEffectEntity(effectId = targetId, name = cleanName)).copy(
                name = cleanName,
                videoUrl = if (isVideo) animationUrl else existingEffect?.videoUrl.orEmpty(),
                entryEffectVideoUrl = if (isVideo) animationUrl else existingEffect?.entryEffectVideoUrl.orEmpty(),
                mediaUrl = if (!isVideo && animationUrl.isNotBlank()) animationUrl else existingEffect?.mediaUrl.orEmpty(),
                soundUrl = audioUrl,
                durationSec = durationSec.toInt().coerceIn(2, 15),
                targetType = targetType,
                targetValue = targetValue.trim(),
                isEnabled = isEnabled,
                status = if (isEnabled) "PUBLISHED" else "DISABLED",
                updatedAt = System.currentTimeMillis()
              )
              val meta = EntryEffectConfigMeta(
                effectId = targetId,
                animationEnabled = animationEnabled,
                audioSoundId = selectedSoundId,
                audioUrl = audioUrl,
                audioName = audioName,
                audioEnabled = audioEnabled,
                volume = volume,
                priority = priority.toInt().coerceIn(1, 10),
                targetVipLevels = existingMeta?.targetVipLevels.orEmpty(),
                updatedBy = actor?.nickname ?: "OFFICIAL"
              )
              scope.launch {
                val res = onSaveEntryAndMeta(updatedEffect, meta)
                res.fold(
                  onSuccess = {
                    Toast.makeText(context, "Entry effect saved", Toast.LENGTH_SHORT).show()
                    onDismiss()
                  },
                  onFailure = { Toast.makeText(context, it.message ?: "Save failed", Toast.LENGTH_LONG).show() }
                )
              }
            },
            enabled = !isUploading,
            colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
          ) {
            Text("Save Entry", color = EnterpriseColors.BgDark, fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }

  if (showPreview) {
    EffectLivePreviewDialog(
      title = effectName.ifBlank { "Entry Effect" },
      animationUrl = animationUrl,
      animationMimeType = animationMime,
      fallbackEmoji = "👑",
      audioUrl = audioUrl,
      audioName = audioName,
      audioEnabled = audioEnabled,
      animationEnabled = animationEnabled,
      volume = volume,
      durationSec = durationSec.toInt().coerceIn(2, 15),
      audioPlayer = audioPlayer,
      onDismiss = { showPreview = false }
    )
  }
}

@Composable
internal fun AudioUploadOrEditDialog(
  existing: AudioSoundLibraryItem?,
  pendingUri: Uri?,
  actor: UserEntity?,
  effectRepo: EffectManagementRepository,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var name by remember { mutableStateOf(existing?.name.orEmpty()) }
  var description by remember { mutableStateOf(existing?.description.orEmpty()) }
  var usageType by remember { mutableStateOf(existing?.usageType ?: EffectAudioUsage.BOTH) }
  var volume by remember { mutableStateOf((existing?.defaultVolume ?: 0.85f).coerceIn(0f, 1f)) }
  var isSaving by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = EnterpriseColors.SurfaceCard,
    title = { Text(if (existing == null) "Upload Audio Sound" else "Edit Audio Sound", color = EnterpriseColors.GoldBright) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Sound Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text("Description (optional)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        Text("Usage Tag", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          EffectAudioUsage.ALL.forEach { tag ->
            FilterChip(
              selected = usageType == tag,
              onClick = { usageType = tag },
              label = { Text(EffectAudioUsage.label(tag), fontSize = 11.sp) }
            )
          }
        }
        Text("Default Volume: ${(volume * 100).toInt()}%", color = EnterpriseColors.TextMain, fontSize = 12.sp)
        Slider(value = volume, onValueChange = { volume = it }, valueRange = 0f..1f)
        if (isSaving) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
      }
    },
    confirmButton = {
      Button(
        onClick = {
          isSaving = true
          scope.launch {
            val res = if (existing == null && pendingUri != null) {
              effectRepo.uploadAudioToCloud(context, actor, pendingUri, name, description, usageType, volume)
            } else if (existing != null) {
              effectRepo.saveAudioLibraryItem(
                actor,
                existing.copy(name = name, description = description, usageType = usageType, defaultVolume = volume)
              )
            } else {
              Result.failure(IllegalArgumentException("No audio file selected."))
            }
            isSaving = false
            res.fold(
              onSuccess = {
                Toast.makeText(context, if (existing == null) "Audio uploaded" else "Audio updated", Toast.LENGTH_SHORT).show()
                onDismiss()
              },
              onFailure = { Toast.makeText(context, it.message ?: "Failed", Toast.LENGTH_LONG).show() }
            )
          }
        },
        enabled = !isSaving,
        colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary)
      ) {
        Text(if (existing == null) "Upload" else "Save", color = EnterpriseColors.BgDark, fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel", color = EnterpriseColors.TextMuted) }
    }
  )
}
