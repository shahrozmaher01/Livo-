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
import com.example.data.audio.EffectAudioPlayerManager
import com.example.data.model.*
import com.example.data.repository.EffectManagementRepository
import com.example.data.repository.LivoRepository
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun OfficialEffectManagementView(
  repository: LivoRepository
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val effectRepo = remember(context) { EffectManagementRepository.get(context) }
  val audioPlayer = remember(context) { EffectAudioPlayerManager.get(context) }

  // Never auto-play audio while navigating Official Panel; stop any preview when leaving.
  DisposableEffect(Unit) {
    onDispose { audioPlayer.stopPreview() }
  }

  // Strictly Official / Super Admin RBAC guard
  if (!EffectManagementRepository.isOfficialAuthorized(currentUser)) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .fillMaxSize()
        .background(EnterpriseColors.BgDark)
        .padding(24.dp)
        .testTag("effect_mgmt_access_denied")
    ) {
      Card(
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(1.dp, EnterpriseColors.Crimson.copy(alpha = 0.6f))
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.padding(24.dp)
        ) {
          Icon(Icons.Default.Lock, contentDescription = "Locked", tint = EnterpriseColors.Crimson, modifier = Modifier.size(36.dp))
          Text("Official Panel Access Only", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
          Text(
            "Gift Effects, Entry Effects, and the Audio Sound Library can only be managed by Official administrators.",
            color = EnterpriseColors.TextMuted,
            fontSize = 12.sp
          )
        }
      }
    }
    return
  }

  val allGifts by repository.giftEngine.observeAllGifts().collectAsState(initial = emptyList())
  val allEntryEffects by repository.managerAssets.observeAllEntryEffects().collectAsState(initial = emptyList())
  val giftConfigs by effectRepo.giftConfigs.collectAsState()
  val entryMetas by effectRepo.entryMetas.collectAsState()
  val vipAssignments by effectRepo.vipAssignments.collectAsState()
  val audioLibrary by effectRepo.audioLibrary.collectAsState()
  val previewPlayingId by audioPlayer.previewPlayingId.collectAsState()
  val previewError by audioPlayer.previewError.collectAsState()

  var selectedTab by remember { mutableIntStateOf(0) } // 0 = Gift Effects, 1 = Entry Effects, 2 = Audio Library
  val tabLabels = listOf("Gift Effects", "Entry Effects", "Audio Library")

  var editingGiftPair by remember { mutableStateOf<Pair<DynamicGiftEntity?, GiftEffectConfig?>?>(null) }
  var editingEntryPair by remember { mutableStateOf<Pair<EntryEffectEntity?, EntryEffectConfigMeta?>?>(null) }
  var previewGiftPair by remember { mutableStateOf<Pair<DynamicGiftEntity, GiftEffectConfig?>?>(null) }
  var previewEntryPair by remember { mutableStateOf<Pair<EntryEffectEntity, EntryEffectConfigMeta?>?>(null) }

  var pendingAudioUploadUri by remember { mutableStateOf<Uri?>(null) }
  var editingAudioItem by remember { mutableStateOf<AudioSoundLibraryItem?>(null) }
  var replacingSoundId by remember { mutableStateOf<String?>(null) }
  var deletingAudioItem by remember { mutableStateOf<AudioSoundLibraryItem?>(null) }

  var audioSearch by remember { mutableStateOf("") }
  var audioUsageFilter by remember { mutableStateOf("ALL") }

  val newAudioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) pendingAudioUploadUri = uri
  }
  val replaceAudioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    val targetId = replacingSoundId
    replacingSoundId = null
    if (uri != null && !targetId.isNullOrBlank()) {
      scope.launch {
        val res = effectRepo.replaceAudioFile(context, currentUser, targetId, uri)
        res.fold(
          onSuccess = { Toast.makeText(context, "Audio replaced across linked effects", Toast.LENGTH_SHORT).show() },
          onFailure = { Toast.makeText(context, it.message ?: "Replace failed", Toast.LENGTH_LONG).show() }
        )
      }
    }
  }

  LaunchedEffect(previewError) {
    if (!previewError.isNullOrBlank()) {
      Toast.makeText(context, previewError, Toast.LENGTH_SHORT).show()
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(EnterpriseColors.BgDark)
      .testTag("official_effect_management_view")
  ) {
    // Header
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text("Effect Management", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Text(
          "${giftConfigs.size} gift configs · ${allEntryEffects.size} entry effects · ${audioLibrary.size} audio files",
          color = EnterpriseColors.TextMuted,
          fontSize = 11.sp
        )
      }
      Button(
        onClick = {
          when (selectedTab) {
            0 -> editingGiftPair = null to null
            1 -> editingEntryPair = null to null
            else -> newAudioPicker.launch(arrayOf("audio/*"))
          }
        },
        colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary),
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("effect_mgmt_primary_add_btn")
      ) {
        Icon(Icons.Default.Add, contentDescription = "Add", tint = EnterpriseColors.BgDark, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(
          text = when (selectedTab) {
            0 -> "Gift FX"
            1 -> "Entry FX"
            else -> "Upload Audio"
          },
          color = EnterpriseColors.BgDark,
          fontWeight = FontWeight.Bold,
          fontSize = 12.sp
        )
      }
    }

    TabRow(
      selectedTabIndex = selectedTab,
      containerColor = EnterpriseColors.SurfaceSidebar,
      contentColor = EnterpriseColors.GoldBright
    ) {
      tabLabels.forEachIndexed { idx, label ->
        Tab(
          selected = selectedTab == idx,
          onClick = {
            audioPlayer.stopPreview()
            selectedTab = idx
          },
          text = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
          modifier = Modifier.testTag("effect_mgmt_tab_$idx")
        )
      }
    }

    when (selectedTab) {
      0 -> {
        LazyColumn(
          contentPadding = PaddingValues(14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxSize().testTag("effect_mgmt_gifts_list")
        ) {
          if (allGifts.isEmpty()) {
            item { EmptyEffectHint("No gifts found yet. Tap + Gift FX to create one.") }
          }
          items(allGifts, key = { it.id }) { gift ->
            val cfg = giftConfigs[gift.id]
            val hasCustomAudio = !cfg?.audioUrl.isNullOrBlank()
            val soundOn = cfg?.audioEnabled ?: gift.hasSoundEffect
            val animOn = cfg?.animationEnabled ?: true
            val volPct = ((cfg?.volume ?: 0.85f) * 100).toInt()
            val dur = cfg?.durationSec ?: gift.animationDurationSec
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
              border = BorderStroke(0.8.dp, if (cfg != null) EnterpriseColors.GoldBorder else EnterpriseColors.BorderSubtle)
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                  Text(gift.iconEmoji.ifBlank { "🎁" }, fontSize = 26.sp)
                  Column(modifier = Modifier.weight(1f)) {
                    Text(gift.name, color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                      text = "Dur ${dur}s · Vol $volPct% · Anim ${if (animOn) "ON" else "OFF"} · Audio ${if (soundOn) "ON" else "OFF"}",
                      color = EnterpriseColors.TextMuted,
                      fontSize = 10.5.sp
                    )
                    if (hasCustomAudio) {
                      Text("Sound: ${cfg?.audioName?.ifBlank { "Custom Audio" }}", color = EnterpriseColors.Sky, fontSize = 10.5.sp)
                    }
                  }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  OutlinedButton(
                    onClick = { previewGiftPair = gift to cfg },
                    modifier = Modifier.heightIn(min = 48.dp)
                  ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Preview", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Preview", fontSize = 11.sp)
                  }
                  Button(
                    onClick = { editingGiftPair = gift to cfg },
                    colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.SurfaceElevated),
                    modifier = Modifier.heightIn(min = 48.dp)
                  ) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = EnterpriseColors.GoldBright, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Configure", color = EnterpriseColors.GoldBright, fontSize = 11.sp)
                  }
                  if (cfg != null) {
                    IconButton(onClick = {
                      scope.launch {
                        effectRepo.deleteGiftEffectConfig(currentUser, gift.id)
                        Toast.makeText(context, "Custom config removed", Toast.LENGTH_SHORT).show()
                      }
                    }) {
                      Icon(Icons.Default.DeleteOutline, contentDescription = "Delete config", tint = EnterpriseColors.Crimson)
                    }
                  }
                }
              }
            }
          }
        }
      }

      1 -> {
        LazyColumn(
          contentPadding = PaddingValues(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxSize().testTag("effect_mgmt_entries_list")
        ) {
          // Normal (0) & VIP 1-7 Assignment Matrix
          item {
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
              border = BorderStroke(1.dp, EnterpriseColors.GoldBorder),
              modifier = Modifier.fillMaxWidth().testTag("vip_entry_assignment_matrix")
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Normal & VIP 1–7 Entry Assignments", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                Text("Uses the existing MILO VIP tier system. Select an entry effect per tier.", color = EnterpriseColors.TextMuted, fontSize = 10.5.sp)
                Spacer(modifier = Modifier.height(2.dp))
                (0..7).forEach { tier ->
                  VipEntryTierRow(
                    tier = tier,
                    assigned = vipAssignments[tier],
                    effects = allEntryEffects,
                    onSelectEffect = { eff ->
                      scope.launch {
                        val res = effectRepo.assignEntryEffectToVipTier(
                          actor = currentUser,
                          vipLevel = tier,
                          effectId = eff?.effectId.orEmpty(),
                          effectName = eff?.name.orEmpty(),
                          isEnabled = eff != null
                        )
                        res.fold(
                          onSuccess = {
                            Toast.makeText(
                              context,
                              "${if (tier == 0) "Normal Users" else "VIP $tier"} updated",
                              Toast.LENGTH_SHORT
                            ).show()
                          },
                          onFailure = { Toast.makeText(context, it.message ?: "Failed", Toast.LENGTH_LONG).show() }
                        )
                      }
                    }
                  )
                }
              }
            }
          }

          if (allEntryEffects.isEmpty()) {
            item { EmptyEffectHint("No entry effects created yet. Tap + Entry FX to add one.") }
          }
          items(allEntryEffects, key = { it.effectId }) { eff ->
            val meta = entryMetas[eff.effectId]
            val soundUrl = meta?.audioUrl?.ifBlank { eff.soundUrl } ?: eff.soundUrl
            val soundOn = meta?.audioEnabled ?: soundUrl.isNotBlank()
            val animOn = meta?.animationEnabled ?: true
            val priority = meta?.priority ?: 5
            val volPct = ((meta?.volume ?: 0.85f) * 100).toInt()
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
              border = BorderStroke(0.8.dp, if (eff.isEnabled) EnterpriseColors.BorderSubtle else EnterpriseColors.Crimson.copy(alpha = 0.4f))
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(eff.name, color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                      text = "Target: ${eff.targetType}${if (eff.targetValue.isNotBlank()) " (${eff.targetValue})" else ""} · Pri $priority · Dur ${eff.durationSec}s · Vol $volPct%",
                      color = EnterpriseColors.TextMuted,
                      fontSize = 10.5.sp
                    )
                    Text(
                      text = "Anim ${if (animOn) "ON" else "OFF"} · Audio ${if (soundOn) "ON" else "OFF"}${if (meta?.audioName?.isNotBlank() == true) " (${meta.audioName})" else ""}",
                      color = EnterpriseColors.Sky,
                      fontSize = 10.5.sp
                    )
                  }
                  Switch(
                    checked = eff.isEnabled,
                    onCheckedChange = { enabled ->
                      scope.launch {
                        repository.managerAssets.saveEntryEffect(
                          eff.copy(isEnabled = enabled, status = if (enabled) "PUBLISHED" else "DISABLED", updatedAt = System.currentTimeMillis())
                        )
                      }
                    }
                  )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  OutlinedButton(onClick = { previewEntryPair = eff to meta }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Preview", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Preview", fontSize = 11.sp)
                  }
                  Button(
                    onClick = { editingEntryPair = eff to meta },
                    colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.SurfaceElevated),
                    modifier = Modifier.heightIn(min = 48.dp)
                  ) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = EnterpriseColors.GoldBright, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Edit", color = EnterpriseColors.GoldBright, fontSize = 11.sp)
                  }
                  IconButton(onClick = {
                    scope.launch {
                      repository.managerAssets.deleteEntryEffect(eff.effectId)
                      Toast.makeText(context, "Entry effect deleted", Toast.LENGTH_SHORT).show()
                    }
                  }) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete entry effect", tint = EnterpriseColors.Crimson)
                  }
                }
              }
            }
          }
        }
      }

      else -> {
        val filteredSounds = remember(audioLibrary, audioSearch, audioUsageFilter) {
          audioLibrary.filter { item ->
            val matchesUsage = audioUsageFilter == "ALL" || item.usageType == audioUsageFilter
            val q = audioSearch.trim().lowercase()
            val matchesQuery = q.isBlank() || item.name.lowercase().contains(q) || item.fileExtension.lowercase().contains(q)
            matchesUsage && matchesQuery
          }
        }
        LazyColumn(
          contentPadding = PaddingValues(14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxSize().testTag("effect_mgmt_audio_list")
        ) {
          item {
            OutlinedTextField(
              value = audioSearch,
              onValueChange = { audioSearch = it },
              placeholder = { Text("Search audio files...", fontSize = 12.sp) },
              leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("effect_audio_search_input")
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              (listOf("ALL") + EffectAudioUsage.ALL).forEach { tag ->
                FilterChip(
                  selected = audioUsageFilter == tag,
                  onClick = { audioUsageFilter = tag },
                  label = { Text(if (tag == "ALL") "All" else EffectAudioUsage.label(tag), fontSize = 11.sp) }
                )
              }
            }
          }
          if (filteredSounds.isEmpty()) {
            item { EmptyEffectHint("No audio sounds found. Tap + Upload Audio to add MP3/WAV/AAC/M4A/OGG/FLAC files.") }
          }
          items(filteredSounds, key = { it.soundId }) { snd ->
            val isPlaying = previewPlayingId == snd.soundId
            val kb = String.format(Locale.US, "%.0f KB", snd.fileSizeBytes / 1024.0)
            val durLabel = if (snd.durationMs > 0L) String.format(Locale.US, "%.1fs", snd.durationMs / 1000.0) else "—"
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
              border = BorderStroke(0.8.dp, if (isPlaying) EnterpriseColors.Emerald else EnterpriseColors.BorderSubtle)
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(snd.name, color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                      text = "${snd.fileExtension.uppercase()} · $kb · $durLabel · ${EffectAudioUsage.label(snd.usageType)} · Vol ${(snd.defaultVolume * 100).toInt()}%",
                      color = EnterpriseColors.TextMuted,
                      fontSize = 10.5.sp
                    )
                  }
                  Switch(
                    checked = snd.isEnabled,
                    onCheckedChange = { enabled ->
                      scope.launch { effectRepo.saveAudioLibraryItem(currentUser, snd.copy(isEnabled = enabled)) }
                    }
                  )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                  Button(
                    onClick = {
                      if (isPlaying) audioPlayer.stopPreview()
                      else audioPlayer.playPreview(snd.soundId, snd.audioUrl, snd.defaultVolume)
                    },
                    colors = ButtonDefaults.buttonColors(
                      containerColor = if (isPlaying) EnterpriseColors.Crimson else EnterpriseColors.Emerald
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                  ) {
                    Icon(if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = "Play/Stop", tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isPlaying) "Stop" else "Play", color = Color.White, fontSize = 11.sp)
                  }
                  OutlinedButton(
                    onClick = { editingAudioItem = snd },
                    modifier = Modifier.heightIn(min = 48.dp)
                  ) {
                    Text("Edit", fontSize = 11.sp)
                  }
                  OutlinedButton(
                    onClick = {
                      replacingSoundId = snd.soundId
                      replaceAudioPicker.launch(arrayOf("audio/*"))
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                  ) {
                    Text("Replace", fontSize = 11.sp)
                  }
                  IconButton(onClick = { deletingAudioItem = snd }) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete audio", tint = EnterpriseColors.Crimson)
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  // Dialogs
  editingGiftPair?.let { (gift, cfg) ->
    GiftEffectEditorDialog(
      existingGift = gift,
      existingConfig = cfg,
      audioLibrary = audioLibrary,
      actor = currentUser,
      effectRepo = effectRepo,
      audioPlayer = audioPlayer,
      onSaveGiftAndConfig = { updatedGift, updatedCfg ->
        val giftRes = repository.managerAssets.saveStudioGift(updatedGift)
        if (giftRes.isFailure) Result.failure(giftRes.exceptionOrNull() ?: IllegalStateException("Gift save failed"))
        else effectRepo.saveGiftEffectConfig(currentUser, updatedCfg).map { Unit }
      },
      onDismiss = { editingGiftPair = null }
    )
  }

  editingEntryPair?.let { (eff, meta) ->
    EntryEffectEditorDialog(
      existingEffect = eff,
      existingMeta = meta,
      audioLibrary = audioLibrary,
      actor = currentUser,
      effectRepo = effectRepo,
      audioPlayer = audioPlayer,
      onSaveEntryAndMeta = { updatedEff, updatedMeta ->
        val effRes = repository.managerAssets.saveEntryEffect(updatedEff)
        if (effRes.isFailure) Result.failure(effRes.exceptionOrNull() ?: IllegalStateException("Entry save failed"))
        else effectRepo.saveEntryEffectMeta(currentUser, updatedMeta).map { Unit }
      },
      onDismiss = { editingEntryPair = null }
    )
  }

  previewGiftPair?.let { (gift, cfg) ->
    val animUrl = cfg?.animationUrl?.ifBlank { gift.videoUrl.ifBlank { gift.iconUrl } } ?: gift.videoUrl.ifBlank { gift.iconUrl }
    EffectLivePreviewDialog(
      title = gift.name,
      animationUrl = animUrl,
      animationMimeType = cfg?.animationMimeType?.ifBlank { gift.animationMimeType } ?: gift.animationMimeType,
      fallbackEmoji = gift.iconEmoji,
      audioUrl = cfg?.audioUrl.orEmpty(),
      audioName = cfg?.audioName.orEmpty(),
      audioEnabled = cfg?.audioEnabled ?: gift.hasSoundEffect,
      animationEnabled = cfg?.animationEnabled ?: true,
      volume = cfg?.volume ?: 0.85f,
      durationSec = cfg?.durationSec ?: gift.animationDurationSec,
      audioPlayer = audioPlayer,
      onDismiss = { previewGiftPair = null }
    )
  }

  previewEntryPair?.let { (eff, meta) ->
    EffectLivePreviewDialog(
      title = eff.name,
      animationUrl = eff.resolvedVideoUrl().ifBlank { eff.mediaUrl },
      animationMimeType = if (eff.resolvedVideoUrl().isNotBlank()) "video/mp4" else "",
      fallbackEmoji = "👑",
      audioUrl = meta?.audioUrl?.ifBlank { eff.soundUrl } ?: eff.soundUrl,
      audioName = meta?.audioName.orEmpty(),
      audioEnabled = meta?.audioEnabled ?: eff.soundUrl.isNotBlank(),
      animationEnabled = meta?.animationEnabled ?: true,
      volume = meta?.volume ?: 0.85f,
      durationSec = eff.durationSec,
      audioPlayer = audioPlayer,
      onDismiss = { previewEntryPair = null }
    )
  }

  pendingAudioUploadUri?.let { uri ->
    AudioUploadOrEditDialog(
      existing = null,
      pendingUri = uri,
      actor = currentUser,
      effectRepo = effectRepo,
      onDismiss = { pendingAudioUploadUri = null }
    )
  }

  editingAudioItem?.let { item ->
    AudioUploadOrEditDialog(
      existing = item,
      pendingUri = null,
      actor = currentUser,
      effectRepo = effectRepo,
      onDismiss = { editingAudioItem = null }
    )
  }

  deletingAudioItem?.let { item ->
    AlertDialog(
      onDismissRequest = { deletingAudioItem = null },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Delete Audio Sound?", color = EnterpriseColors.TextMain) },
      text = { Text("Remove \"${item.name}\" from the Audio Sound Library?", color = EnterpriseColors.TextMuted) },
      confirmButton = {
        Button(
          onClick = {
            audioPlayer.stopPreview()
            scope.launch {
              effectRepo.deleteAudioLibraryItem(currentUser, item.soundId)
              deletingAudioItem = null
              Toast.makeText(context, "Audio deleted", Toast.LENGTH_SHORT).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Crimson)
        ) {
          Text("Delete", color = Color.White)
        }
      },
      dismissButton = {
        TextButton(onClick = { deletingAudioItem = null }) { Text("Cancel", color = EnterpriseColors.TextMuted) }
      }
    )
  }
}

@Composable
private fun VipEntryTierRow(
  tier: Int,
  assigned: VipEntryEffectAssignment?,
  effects: List<EntryEffectEntity>,
  onSelectEffect: (EntryEffectEntity?) -> Unit
) {
  var expanded by remember { mutableStateOf(false) }
  val label = if (tier == 0) "Normal (0)" else "VIP $tier"
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
    modifier = Modifier.fillMaxWidth()
  ) {
    Text(
      text = label,
      color = if (tier == 0) EnterpriseColors.TextMain else EnterpriseColors.GoldBright,
      fontWeight = FontWeight.SemiBold,
      fontSize = 12.sp,
      modifier = Modifier.width(86.dp)
    )
    Box(modifier = Modifier.weight(1f)) {
      OutlinedButton(
        onClick = { expanded = true },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
      ) {
        Text(
          text = assigned?.takeIf { it.isEnabled && it.effectName.isNotBlank() }?.effectName ?: "None assigned",
          color = if (assigned?.isEnabled == true && !assigned.effectName.isNullOrBlank()) EnterpriseColors.Emerald else EnterpriseColors.TextMuted,
          fontSize = 11.5.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        DropdownMenuItem(
          text = { Text("None (Clear)") },
          onClick = {
            expanded = false
            onSelectEffect(null)
          }
        )
        effects.forEach { eff ->
          DropdownMenuItem(
            text = { Text(eff.name) },
            onClick = {
              expanded = false
              onSelectEffect(eff)
            }
          )
        }
      }
    }
  }
}

@Composable
private fun EmptyEffectHint(message: String) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = EnterpriseColors.SurfaceCard,
    border = BorderStroke(0.6.dp, EnterpriseColors.BorderSubtle),
    modifier = Modifier.fillMaxWidth()
  ) {
    Text(
      text = message,
      color = EnterpriseColors.TextMuted,
      fontSize = 12.sp,
      modifier = Modifier.padding(16.dp)
    )
  }
}
