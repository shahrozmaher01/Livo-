package com.example.ui.screens.room

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.RoomEntity
import com.example.data.model.RoomMusicStateEntity
import com.example.data.model.RoomMusicTrackEntity
import com.example.data.model.RoomParticipantEntity
import com.example.data.model.UserEntity
import com.example.data.repository.LivoRepository
import com.example.ui.components.LivoMediaImage
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomMusicPlayerSheet(
  room: RoomEntity,
  participants: List<RoomParticipantEntity>,
  usersById: Map<String, UserEntity>,
  currentUser: UserEntity?,
  repository: LivoRepository,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val musicEngine = repository.roomMusic

  val catalog by musicEngine.observeCatalog().collectAsState(initial = emptyList())
  val musicState by musicEngine.observeRoomMusicState(room.id).collectAsState(initial = null)
  val localVolume by musicEngine.localVolume.collectAsState()
  val currentPosMs by musicEngine.currentPositionMs.collectAsState()
  val isBuffering by musicEngine.isBuffering.collectAsState()
  val playbackError by musicEngine.playbackError.collectAsState()

  val canControl = remember(room, musicState, currentUser) {
    musicEngine.canControlMusic(room, musicState, currentUser)
  }
  val canManageControllers = remember(room, currentUser) {
    musicEngine.canManageControllers(room, currentUser)
  }
  val authorizedUids = remember(musicState) {
    musicEngine.parseAuthorizedControllers(musicState)
  }
  val queueIds = remember(musicState) {
    musicEngine.parseQueueSongIds(musicState)
  }
  val tracksById = remember(catalog) { catalog.associateBy { it.songId } }
  val activeTrack = remember(musicState, tracksById, catalog) {
    musicState?.songId?.takeIf { it.isNotBlank() }?.let { tracksById[it] }
      ?: musicState?.takeIf { it.songTitle.isNotBlank() }?.let {
        RoomMusicTrackEntity(
          songId = it.songId,
          title = it.songTitle,
          artistName = it.artistName,
          coverImage = it.coverImage,
          audioUrl = it.audioUrl,
          durationMs = it.durationMs
        )
      }
      ?: catalog.firstOrNull()
  }

  var activeTab by remember { mutableIntStateOf(0) } // 0 = Catalog, 1 = Queue, 2 = Controllers
  var isUploadingAudio by remember { mutableStateOf(false) }

  val audioPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) {
      isUploadingAudio = true
      scope.launch {
        val res = musicEngine.addLocalAudioTrack(uri, room)
        isUploadingAudio = false
        res.onSuccess { track ->
          Toast.makeText(context, "Added & playing: ${track.title}", Toast.LENGTH_SHORT).show()
        }.onFailure { err ->
          Toast.makeText(context, err.message ?: "Unable to add audio track", Toast.LENGTH_SHORT).show()
        }
      }
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = Color(0xFF0C1022),
    dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0xFF334155)) }
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 16.dp)
        .padding(bottom = 16.dp)
        .testTag("room_music_player_sheet")
    ) {
      // Header
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.MusicNote, contentDescription = null, tint = LivoCyanLight)
          Spacer(modifier = Modifier.width(8.dp))
          Column {
            Text("Room Music Player", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(
              text = if (canControl) "Live Sync • Controller Active" else "Live Sync • Listener Mode",
              color = if (canControl) SpeakingGreen else LivoGoldLight,
              fontSize = 11.sp
            )
          }
        }
        if (canControl) {
          OutlinedButton(
            onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
            enabled = !isUploadingAudio,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier.heightIn(min = 48.dp).testTag("room_music_upload_audio_btn")
          ) {
            Icon(Icons.Default.LibraryMusic, contentDescription = "Add Audio", tint = LivoCyanLight, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(if (isUploadingAudio) "Adding..." else "Add Audio", color = LivoCyanLight, fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      // Now Playing Card
      Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF131936)),
        border = BorderStroke(1.dp, LivoViolet.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Brush.linearGradient(listOf(LivoViolet, LivoCyan)))
            ) {
              if (!activeTrack?.coverImage.isNullOrBlank()) {
                LivoMediaImage(
                  model = activeTrack?.coverImage,
                  contentDescription = activeTrack?.title,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize()
                )
              } else {
                Icon(Icons.Default.Album, contentDescription = "Track Art", tint = Color.White, modifier = Modifier.size(28.dp))
              }
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = activeTrack?.title ?: "No track selected",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              Text(
                text = activeTrack?.artistName ?: "Select a track below",
                color = LivoCyanLight,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              if (isBuffering) {
                Text("Buffering stream...", color = LivoGold, fontSize = 10.5.sp)
              } else if (!playbackError.isNullOrBlank()) {
                Text(playbackError!!, color = LivoRose, fontSize = 10.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
              }
            }
            if (canControl && activeTrack != null && musicState?.songId?.isNotBlank() == true) {
              IconButton(
                onClick = {
                  scope.launch {
                    musicEngine.removeTrack(room, activeTrack.songId).onSuccess {
                      Toast.makeText(context, "Removed ${activeTrack.title}", Toast.LENGTH_SHORT).show()
                    }
                  }
                },
                modifier = Modifier.size(48.dp).testTag("remove_music_track_button")
              ) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Remove Track", tint = LivoRose)
              }
            }
          }

          // Seek Slider
          val duration = (activeTrack?.durationMs ?: musicState?.durationMs ?: 1L).coerceAtLeast(1L)
          val pos = currentPosMs.coerceIn(0L, duration)
          var dragPosition by remember(pos) { mutableStateOf<Float?>(null) }
          Slider(
            value = dragPosition ?: (pos.toFloat() / duration.toFloat()),
            onValueChange = { fraction -> if (canControl) dragPosition = fraction },
            onValueChangeFinished = {
              val targetFraction = dragPosition
              dragPosition = null
              if (canControl && targetFraction != null) {
                val targetMs = (targetFraction * duration).toLong()
                scope.launch { musicEngine.seekTo(room, targetMs) }
              }
            },
            enabled = canControl && activeTrack != null,
            colors = SliderDefaults.colors(
              thumbColor = LivoCyan,
              activeTrackColor = LivoCyan,
              inactiveTrackColor = Color(0xFF283256)
            )
          )
          Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(formatDurationMs(pos), color = TextSecondary, fontSize = 10.5.sp)
            Text(formatDurationMs(duration), color = TextSecondary, fontSize = 10.5.sp)
          }

          // Playback Transport Controls
          Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
          ) {
            val isShuffled = musicState?.isShuffle == true
            val isRepeat = musicState?.isRepeat == true
            val isPlaying = musicState?.playbackStatus == "PLAYING"

            IconButton(
              onClick = { scope.launch { musicEngine.toggleShuffle(room) } },
              enabled = canControl,
              modifier = Modifier.size(48.dp)
            ) {
              Icon(
                imageVector = Icons.Default.Shuffle,
                contentDescription = "Shuffle",
                tint = if (isShuffled) LivoCyanLight else Color(0xFF94A3B8)
              )
            }
            IconButton(
              onClick = { scope.launch { musicEngine.prevTrack(room) } },
              enabled = canControl,
              modifier = Modifier.size(48.dp)
            ) {
              Icon(Icons.Default.SkipPrevious, contentDescription = "Previous Track", tint = Color.White, modifier = Modifier.size(28.dp))
            }
            Surface(
              shape = CircleShape,
              color = if (canControl) LivoCyan else Color(0xFF334155),
              modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .clickable(enabled = canControl) {
                  scope.launch {
                    if (musicState?.songId.isNullOrBlank() && activeTrack != null) {
                      musicEngine.playTrack(room, activeTrack)
                    } else {
                      musicEngine.togglePlayPause(room)
                    }
                  }
                }
                .testTag("room_music_play_pause_btn")
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                  contentDescription = if (isPlaying) "Pause" else "Play",
                  tint = if (canControl) Color.Black else Color.White,
                  modifier = Modifier.size(28.dp)
                )
              }
            }
            IconButton(
              onClick = { scope.launch { musicEngine.nextTrack(room) } },
              enabled = canControl,
              modifier = Modifier.size(48.dp)
            ) {
              Icon(Icons.Default.SkipNext, contentDescription = "Next Track", tint = Color.White, modifier = Modifier.size(28.dp))
            }
            IconButton(
              onClick = { scope.launch { musicEngine.toggleRepeat(room) } },
              enabled = canControl,
              modifier = Modifier.size(48.dp)
            ) {
              Icon(
                imageVector = Icons.Default.RepeatOne,
                contentDescription = "Repeat Track",
                tint = if (isRepeat) LivoGold else Color(0xFF94A3B8)
              )
            }
          }

          // Local Volume Control (Always adjustable by every room member individually)
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.VolumeUp,
              contentDescription = "My Music Volume",
              tint = LivoCyanLight,
              modifier = Modifier.size(18.dp)
            )
            Slider(
              value = localVolume,
              onValueChange = { musicEngine.setLocalVolume(it) },
              colors = SliderDefaults.colors(thumbColor = LivoVioletLight, activeTrackColor = LivoVioletLight),
              modifier = Modifier.weight(1f).testTag("room_music_local_volume")
            )
            Text("${(localVolume * 100).toInt()}%", color = TextSecondary, fontSize = 11.sp)
          }
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      // Section Tabs: Catalog / Queue / Controllers
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
          selected = activeTab == 0,
          onClick = { activeTab = 0 },
          label = { Text("Catalog (${catalog.size})", fontSize = 11.5.sp) }
        )
        FilterChip(
          selected = activeTab == 1,
          onClick = { activeTab = 1 },
          label = { Text("Queue (${queueIds.size})", fontSize = 11.5.sp) }
        )
        if (canManageControllers) {
          FilterChip(
            selected = activeTab == 2,
            onClick = { activeTab = 2 },
            label = { Text("Controllers", fontSize = 11.5.sp) }
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 260.dp)
      ) {
        when (activeTab) {
          0 -> {
            items(catalog, key = { it.songId }) { track ->
              val isCurrent = activeTrack?.songId == track.songId
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isCurrent) LivoViolet.copy(alpha = 0.25f) else Color(0xFF131936),
                border = BorderStroke(0.8.dp, if (isCurrent) LivoCyan else DarkSurfaceBorder),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable(enabled = canControl) {
                    scope.launch {
                      musicEngine.playTrack(room, track).onFailure { err ->
                        Toast.makeText(context, err.message ?: "Cannot play track", Toast.LENGTH_SHORT).show()
                      }
                    }
                  }
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  modifier = Modifier.padding(10.dp)
                ) {
                  LivoMediaImage(
                    model = track.coverImage,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    placeholderIcon = Icons.Default.MusicNote,
                    modifier = Modifier.size(42.dp).clip(RoundedCornerShape(8.dp))
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(track.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${track.artistName} • ${formatDurationMs(track.durationMs)}", color = TextSecondary, fontSize = 11.sp, maxLines = 1)
                  }
                  if (canControl) {
                    IconButton(
                      onClick = {
                        scope.launch {
                          musicEngine.addTrackToQueue(room, track)
                          Toast.makeText(context, "Added to queue", Toast.LENGTH_SHORT).show()
                        }
                      },
                      modifier = Modifier.size(48.dp)
                    ) {
                      Icon(Icons.Default.QueueMusic, contentDescription = "Add to Queue", tint = LivoCyanLight)
                    }
                    IconButton(
                      onClick = {
                        scope.launch {
                          musicEngine.removeTrack(room, track.songId).onSuccess {
                            Toast.makeText(context, "Removed ${track.title}", Toast.LENGTH_SHORT).show()
                          }
                        }
                      },
                      modifier = Modifier.size(48.dp).testTag("remove_catalog_track_${track.songId}")
                    ) {
                      Icon(Icons.Default.DeleteOutline, contentDescription = "Remove Track", tint = LivoRose)
                    }
                  }
                }
              }
            }
          }

          1 -> {
            if (queueIds.isEmpty()) {
              item {
                Text("Queue is empty. Tap the queue icon on any track to line it up.", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
              }
            } else {
              items(queueIds.indices.toList(), key = { idx -> "${idx}_${queueIds[idx]}" }) { idx ->
                val track = tracksById[queueIds[idx]]
                if (track != null) {
                  Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF131936),
                    modifier = Modifier
                      .fillMaxWidth()
                      .clickable(enabled = canControl) { scope.launch { musicEngine.playTrack(room, track) } }
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                      Text("#${idx + 1}", color = LivoGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                      Spacer(modifier = Modifier.width(10.dp))
                      Column(modifier = Modifier.weight(1f)) {
                        Text(track.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
                        Text(track.artistName, color = TextSecondary, fontSize = 11.sp, maxLines = 1)
                      }
                      if (canControl) {
                        IconButton(
                          onClick = {
                            scope.launch {
                              musicEngine.removeTrack(room, track.songId).onSuccess {
                                Toast.makeText(context, "Removed from queue", Toast.LENGTH_SHORT).show()
                              }
                            }
                          },
                          modifier = Modifier.size(48.dp).testTag("remove_queue_track_${track.songId}")
                        ) {
                          Icon(Icons.Default.DeleteOutline, contentDescription = "Remove Track", tint = LivoRose)
                        }
                      }
                    }
                  }
                }
              }
            }
          }

          else -> {
            val nonOwnerParticipants = participants.filter { it.userId != room.ownerId }
            if (nonOwnerParticipants.isEmpty()) {
              item {
                Text("No other members currently inside this room to grant music controls.", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
              }
            } else {
              items(nonOwnerParticipants, key = { it.userId }) { member ->
                val isAuthorized = member.userId in authorizedUids
                val uName = usersById[member.userId]?.nickname?.ifBlank { member.userName } ?: member.userName
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = Color(0xFF131936),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(uName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                      Text("ID: ${member.userLivoId}", color = LivoCyanLight, fontSize = 11.sp)
                    }
                    Switch(
                      checked = isAuthorized,
                      onCheckedChange = { grant ->
                        scope.launch {
                          if (grant) musicEngine.grantMusicControl(room, member.userId)
                          else musicEngine.revokeMusicControl(room, member.userId)
                        }
                      }
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

private fun formatDurationMs(ms: Long): String {
  val totalSec = (ms / 1000L).coerceAtLeast(0L)
  val min = totalSec / 60L
  val sec = totalSec % 60L
  return String.format("%d:%02d", min, sec)
}
