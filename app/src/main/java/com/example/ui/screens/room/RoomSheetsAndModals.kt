package com.example.ui.screens.room

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.audio.AudioDeviceOption
import com.example.data.audio.VoiceAudioConfig
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.components.AdminBadge
import com.example.ui.components.CharmLevelBadge
import com.example.ui.components.UserAvatar
import com.example.ui.components.WealthLevelBadge
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomAudioSettingsSheet(
  config: VoiceAudioConfig,
  inputDevices: List<AudioDeviceOption>,
  outputDevices: List<AudioDeviceOption>,
  onUpdateConfig: (VoiceAudioConfig) -> Unit,
  onReconnectAudio: () -> Unit,
  onOpenEffectAudioSettings: (() -> Unit)? = null,
  onDismiss: () -> Unit
) {
  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = themeState.elevatedCardColor
  ) {
    LazyColumn(
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 580.dp)
        .testTag("room_audio_settings_sheet")
    ) {
      item {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text("Room Audio & Sound", color = primaryText, fontWeight = FontWeight.Bold, fontSize = 18.sp)
          OutlinedButton(onClick = onReconnectAudio) {
            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Reconnect Audio", fontSize = 12.sp)
          }
        }
      }

      item {
        AudioSwitchRow(
          label = "Speaker Output",
          subtitle = "Route room voice through device speakerphone",
          checked = config.isSpeakerOn,
          onCheckedChange = { onUpdateConfig(config.copy(isSpeakerOn = it)) }
        )
      }

      item {
        AudioSliderRow("Master Volume", config.masterVolume) {
          onUpdateConfig(config.copy(masterVolume = it))
        }
      }
      item {
        AudioSliderRow("Voice Volume", config.voiceVolume) {
          onUpdateConfig(config.copy(voiceVolume = it))
        }
      }
      item {
        AudioSliderRow("Background Music / Effects Volume", config.bgmVolume) {
          onUpdateConfig(config.copy(bgmVolume = it))
        }
      }

      item {
        AudioSwitchRow(
          label = "Noise Suppression",
          subtitle = "Hardware background noise reduction",
          checked = config.noiseSuppressionEnabled,
          onCheckedChange = { onUpdateConfig(config.copy(noiseSuppressionEnabled = it)) }
        )
      }
      item {
        AudioSwitchRow(
          label = "Echo Cancellation",
          subtitle = "Acoustic echo canceller for clean voice chat",
          checked = config.echoCancellationEnabled,
          onCheckedChange = { onUpdateConfig(config.copy(echoCancellationEnabled = it)) }
        )
      }
      item {
        AudioSwitchRow(
          label = "Sound Effects",
          subtitle = "Enable interactive room audio cues",
          checked = config.soundEffectsEnabled,
          onCheckedChange = { onUpdateConfig(config.copy(soundEffectsEnabled = it)) }
        )
      }
      item {
        AudioSwitchRow(
          label = "Gift Sound Effects",
          subtitle = "Play chime when virtual gifts arrive",
          checked = config.giftSoundEnabled,
          onCheckedChange = { onUpdateConfig(config.copy(giftSoundEnabled = it)) }
        )
      }
      item {
        AudioSwitchRow(
          label = "Join Notification Sound",
          subtitle = "Subtle audio alert when listeners enter",
          checked = config.joinSoundEnabled,
          onCheckedChange = { onUpdateConfig(config.copy(joinSoundEnabled = it)) }
        )
      }
      if (onOpenEffectAudioSettings != null) {
        item {
          OutlinedButton(
            onClick = onOpenEffectAudioSettings,
            border = BorderStroke(1.dp, LivoGoldLight.copy(alpha = 0.6f)),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("room_open_effect_audio_settings_btn")
          ) {
            Icon(Icons.Default.Tune, contentDescription = null, tint = LivoGoldLight, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Gift & Entry Sound Controls", color = LivoGoldLight, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
          }
        }
      }

      item {
        Text("Microphone Input Device", color = LivoCyanLight, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(inputDevices, key = { "in_${it.id}" }) { dev ->
            FilterChip(
              selected = config.micInputDeviceId == dev.id,
              onClick = { onUpdateConfig(config.copy(micInputDeviceId = dev.id)) },
              label = { Text(dev.label, fontSize = 11.sp) }
            )
          }
        }
      }

      item {
        Text("Audio Output Device", color = LivoCyanLight, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(outputDevices, key = { "out_${it.id}" }) { dev ->
            FilterChip(
              selected = config.audioOutputDeviceId == dev.id,
              onClick = { onUpdateConfig(config.copy(audioOutputDeviceId = dev.id)) },
              label = { Text(dev.label, fontSize = 11.sp) }
            )
          }
        }
        Spacer(modifier = Modifier.height(14.dp))
      }
    }
  }
}

@Composable
private fun AudioSwitchRow(
  label: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(label, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
      Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
    }
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}

@Composable
private fun AudioSliderRow(label: String, value: Int, onValueChange: (Int) -> Unit) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
      Text(label, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
      Text("$value%", color = LivoCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
    Slider(
      value = value.toFloat(),
      onValueChange = { onValueChange(it.toInt()) },
      valueRange = 0f..100f
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomAudienceAndMembersSheet(
  room: RoomEntity,
  participants: List<RoomParticipantEntity>,
  seats: List<RoomSeatEntity>,
  bans: List<RoomBanRestrictionEntity>,
  joinRequests: List<RoomJoinRequestEntity>,
  seatRequests: List<RoomSeatRequestEntity>,
  auditLogs: List<AuditLogEntity>,
  allUsersById: Map<String, UserEntity>,
  levelProgressByUserId: Map<String, UserLevelProgressEntity> = emptyMap(),
  currentUserId: String?,
  isOwner: Boolean,
  permissions: Set<RoomPermission>,
  repository: LivoRepository,
  onOpenProfile: (UserEntity) -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var selectedTab by remember { mutableStateOf(0) }
  var searchQuery by remember { mutableStateOf("") }
  val canInvite = isOwner || RoomPermission.INVITE_USERS in permissions
  val canMute = isOwner || RoomPermission.MUTE_USERS in permissions
  val canRemove = isOwner || RoomPermission.REMOVE_FROM_SEAT in permissions
  val canKick = isOwner || RoomPermission.KICK_USER in permissions
  val canViewModLog = isOwner || RoomPermission.VIEW_MODERATION_HISTORY in permissions
  val canManageAudience = isOwner || RoomPermission.MANAGE_AUDIENCE in permissions

  val seatedUserIds = seats.mapNotNull { it.userId }.toSet()
  val filteredParticipants = participants.filter {
    searchQuery.isBlank() ||
      it.userName.contains(searchQuery, ignoreCase = true) ||
      it.userLivoId.toString().contains(searchQuery.trim())
  }

  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface
  val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = themeState.elevatedCardColor
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 420.dp, max = 600.dp)
        .padding(horizontal = 16.dp, vertical = 10.dp)
        .testTag("room_audience_members_sheet")
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Text(
          text = "Audience & Members (${participants.size})",
          color = primaryText,
          fontWeight = FontWeight.Bold,
          fontSize = 17.sp
        )
        if (canMute) {
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilledTonalButton(
              onClick = {
                scope.launch {
                  repository.roomEngine.setAllSpeakersMuted(room.id, true)
                  Toast.makeText(context, "All speakers muted", Toast.LENGTH_SHORT).show()
                }
              },
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
            ) {
              Text("Mute All", fontSize = 11.sp)
            }
            FilledTonalButton(
              onClick = {
                scope.launch {
                  repository.roomEngine.setAllSpeakersMuted(room.id, false)
                  Toast.makeText(context, "All speakers unmuted", Toast.LENGTH_SHORT).show()
                }
              },
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
            ) {
              Text("Unmute All", fontSize = 11.sp)
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        placeholder = { Text("Search by MILO ID or name...", fontSize = 12.sp) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
      )

      Spacer(modifier = Modifier.height(8.dp))
      val tabs = buildList {
        add("Online (${filteredParticipants.size})")
        add("Requests (${seatRequests.size + joinRequests.count { it.status == "PENDING" }})")
        if (canKick || canManageAudience) add("Restricted (${bans.size})")
        if (canViewModLog) add("Mod Log (${auditLogs.size})")
      }
      ScrollableTabRow(
        selectedTabIndex = selectedTab.coerceIn(0, tabs.lastIndex),
        containerColor = themeState.cardColor,
        edgePadding = 4.dp
      ) {
        tabs.forEachIndexed { idx, title ->
          Tab(
            selected = selectedTab == idx,
            onClick = { selectedTab = idx },
            text = { Text(title, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))
      LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.weight(1f)
      ) {
        when (selectedTab) {
          0 -> {
            if (filteredParticipants.isEmpty()) {
              item {
                Text("No connected participants matched.", color = secondaryText, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
              }
            } else {
              items(filteredParticipants, key = { it.userId }) { p ->
                val userObj = allUsersById[p.userId]
                val isSeated = p.userId in seatedUserIds
                val isTargetOwner = p.userId == room.ownerId
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = themeState.cardColor,
                  border = BorderStroke(0.6.dp, themeState.borderColor),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(10.dp)
                  ) {
                    UserAvatar(
                      photoUrl = p.userAvatar,
                      frameUrl = userObj?.activeFrameUrl,
                      equippedFrameId = userObj?.equippedFrameId,
                      size = 44.dp,
                      onClick = {
                        userObj?.let { onOpenProfile(it) }
                      }
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.userName, color = primaryText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        if (userObj != null) {
                          Spacer(modifier = Modifier.width(4.dp))
                          AdminBadge(role = userObj.role, size = 16.dp)
                        }
                        if (isSeated) {
                          Spacer(modifier = Modifier.width(6.dp))
                          Text("🎙️ Speaker", color = SpeakingGreen, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                      }
                      Spacer(modifier = Modifier.height(3.dp))
                      Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        val pProg = levelProgressByUserId[p.userId]
                        WealthLevelBadge(level = pProg?.wealthLevel ?: 1, compact = true)
                        CharmLevelBadge(level = pProg?.charmLevel ?: 1, compact = true)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ID: ${p.userLivoId}", color = secondaryText, fontSize = 10.sp, maxLines = 1)
                      }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                      if (canInvite && !isSeated && p.userId != currentUserId) {
                        TextButton(
                          onClick = {
                            scope.launch {
                              val res = repository.roomEngine.inviteUserToSeat(room.id, p.userId)
                              Toast.makeText(context, res.fold({ "Seat invitation sent" }, { it.message ?: "Failed" }), Toast.LENGTH_SHORT).show()
                            }
                          }
                        ) {
                          Text("Invite", color = LivoCyanLight, fontSize = 11.sp)
                        }
                      }
                      if (canRemove && isSeated && !isTargetOwner) {
                        TextButton(
                          onClick = {
                            val seatIdx = seats.find { it.userId == p.userId }?.seatIndex ?: return@TextButton
                            scope.launch {
                              repository.roomEngine.removeUserFromSeat(room.id, seatIdx)
                            }
                          }
                        ) {
                          Text("Unseat", color = LivoGold, fontSize = 11.sp)
                        }
                      }
                      if (canKick && !isTargetOwner && p.userId != currentUserId) {
                        IconButton(
                          onClick = {
                            scope.launch {
                              repository.roomEngine.restrictUserInRoom(room.id, p.userId, "KICKED", "Removed by room moderation")
                              Toast.makeText(context, "Removed ${p.userName}", Toast.LENGTH_SHORT).show()
                            }
                          },
                          modifier = Modifier.size(36.dp)
                        ) {
                          Icon(Icons.Default.Block, contentDescription = "Kick User", tint = LivoRose, modifier = Modifier.size(18.dp))
                        }
                      }
                    }
                  }
                }
              }
            }
          }
          1 -> {
            items(seatRequests, key = { "sr_${it.id}" }) { req ->
              Surface(shape = RoundedCornerShape(12.dp), color = DarkSurfaceCard, modifier = Modifier.fillMaxWidth()) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                  modifier = Modifier.padding(10.dp)
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text("${req.requesterName} • Seat #${req.seatIndex + 1}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text("ID: ${req.requesterLivoId}", color = TextTertiary, fontSize = 11.sp)
                  }
                  if (canInvite) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      TextButton(onClick = {
                        scope.launch { repository.roomEngine.processSeatRequest(req.id, false) }
                      }) { Text("Reject", color = LivoRose, fontSize = 11.sp) }
                      Button(onClick = {
                        scope.launch { repository.roomEngine.processSeatRequest(req.id, true) }
                      }) { Text("Approve", fontSize = 11.sp) }
                    }
                  }
                }
              }
            }
            items(joinRequests.filter { it.status == "PENDING" }, key = { "jr_${it.userId}" }) { jr ->
              Surface(shape = RoundedCornerShape(12.dp), color = DarkSurfaceCard, modifier = Modifier.fillMaxWidth()) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                  modifier = Modifier.padding(10.dp)
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text("Entry Request: ${jr.userName}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(jr.message, color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                  if (canManageAudience) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      TextButton(onClick = {
                        scope.launch { repository.roomEngine.processJoinRequest(room.id, jr.userId, false) }
                      }) { Text("Decline", color = LivoRose, fontSize = 11.sp) }
                      Button(onClick = {
                        scope.launch { repository.roomEngine.processJoinRequest(room.id, jr.userId, true) }
                      }) { Text("Allow", fontSize = 11.sp) }
                    }
                  }
                }
              }
            }
          }
          2 -> {
            if (canKick || canManageAudience) {
              items(bans, key = { "ban_${it.userId}" }) { b ->
                Surface(shape = RoundedCornerShape(12.dp), color = DarkSurfaceCard, modifier = Modifier.fillMaxWidth()) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(10.dp)
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text("${b.userName} (${b.restrictionType})", color = LivoRose, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                      Text("Reason: ${b.reason} • By ${b.restrictedByName}", color = TextTertiary, fontSize = 11.sp)
                    }
                    TextButton(onClick = {
                      scope.launch { repository.roomEngine.removeUserRestriction(room.id, b.userId) }
                    }) {
                      Text("Unrestrict", color = SpeakingGreen, fontSize = 11.sp)
                    }
                  }
                }
              }
            } else {
              items(auditLogs, key = { it.id }) { log ->
                ModLogCard(log)
              }
            }
          }
          else -> {
            items(auditLogs, key = { it.id }) { log ->
              ModLogCard(log)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ModLogCard(log: AuditLogEntity) {
  val themeState = LocalLivoThemeState.current
  Surface(shape = RoundedCornerShape(10.dp), color = themeState.cardColor, modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.padding(10.dp)) {
      Text("${log.action} • ${log.actorName}", color = LivoGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
      Text(log.details, color = MaterialTheme.colorScheme.onSurface, fontSize = 11.sp)
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomChatHistorySheet(
  room: RoomEntity,
  messages: List<RoomMessageEntity>,
  pinnedMessages: List<RoomMessageEntity>,
  canManageChat: Boolean,
  canClearAllChat: Boolean = false,
  onUpdateChatControls: (enabled: Boolean, slowSec: Int, mode: String) -> Unit,
  onUnpin: (String) -> Unit,
  onClearAllChat: () -> Unit = {},
  onDismiss: () -> Unit
) {
  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface
  val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant

  var searchQuery by remember { mutableStateOf("") }
  var chatEnabled by remember { mutableStateOf(room.isChatEnabled) }
  var slowModeSec by remember { mutableStateOf(room.slowModeSeconds) }
  var chatMode by remember { mutableStateOf(room.chatRestriction) }
  var showClearConfirm by remember { mutableStateOf(false) }

  val filtered = messages.filter {
    searchQuery.isBlank() ||
      it.content.contains(searchQuery, ignoreCase = true) ||
      it.senderName.contains(searchQuery, ignoreCase = true)
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = themeState.elevatedCardColor
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 580.dp)
        .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Text("Chat History & Moderation Controls", color = primaryText, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
        if (canClearAllChat) {
          OutlinedButton(
            onClick = { showClearConfirm = true },
            border = BorderStroke(1.dp, LivoRose.copy(alpha = 0.7f)),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            modifier = Modifier.heightIn(min = 48.dp).testTag("room_delete_all_chat_button")
          ) {
            Icon(Icons.Default.DeleteSweep, contentDescription = "Delete All Chat", tint = LivoRose, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Delete All Chat", color = LivoRose, fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
        }
      }

      if (canManageChat) {
        Surface(shape = RoundedCornerShape(12.dp), color = themeState.cardColor, modifier = Modifier.fillMaxWidth()) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(12.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth()
            ) {
              Text("Enable Room Chat", color = primaryText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
              Switch(
                checked = chatEnabled,
                onCheckedChange = {
                  chatEnabled = it
                  onUpdateChatControls(chatEnabled, slowModeSec, chatMode)
                }
              )
            }
            Text("Slow Mode Cooldown", color = secondaryText, fontSize = 11.sp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(listOf(0, 5, 10, 30)) { sec ->
                FilterChip(
                  selected = slowModeSec == sec,
                  onClick = {
                    slowModeSec = sec
                    onUpdateChatControls(chatEnabled, slowModeSec, chatMode)
                  },
                  label = { Text(if (sec == 0) "Off" else "${sec}s", fontSize = 11.sp) }
                )
              }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilterChip(
                selected = chatMode == "ALL",
                onClick = {
                  chatMode = "ALL"
                  onUpdateChatControls(chatEnabled, slowModeSec, chatMode)
                },
                label = { Text("All Participants", fontSize = 11.sp) }
              )
              FilterChip(
                selected = chatMode == "SEATED_ONLY",
                onClick = {
                  chatMode = "SEATED_ONLY"
                  onUpdateChatControls(chatEnabled, slowModeSec, chatMode)
                },
                label = { Text("Seated Speakers Only", fontSize = 11.sp) }
              )
            }
          }
        }
      }

      if (pinnedMessages.isNotEmpty()) {
        Text("Pinned Messages", color = LivoGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        pinnedMessages.forEach { pm ->
          Surface(shape = RoundedCornerShape(10.dp), color = LivoViolet.copy(alpha = 0.2f), modifier = Modifier.fillMaxWidth()) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
              Text("${pm.senderName}: ${pm.content}", color = primaryText, fontSize = 12.sp, modifier = Modifier.weight(1f))
              if (canManageChat) {
                TextButton(onClick = { onUnpin(pm.id) }) { Text("Unpin", fontSize = 11.sp) }
              }
            }
          }
        }
      }

      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        placeholder = { Text("Filter chat history...", fontSize = 12.sp) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
      )

      LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
        items(filtered, key = { "hist_${it.id}" }) { m ->
          Surface(shape = RoundedCornerShape(8.dp), color = themeState.cardColor, modifier = Modifier.fillMaxWidth()) {
            Text(
              text = "[${m.messageType}] ${m.senderName}: ${m.content}",
              color = primaryText,
              fontSize = 12.sp,
              modifier = Modifier.padding(8.dp)
            )
          }
        }
      }
    }
  }

  if (showClearConfirm) {
    AlertDialog(
      onDismissRequest = { showClearConfirm = false },
      containerColor = themeState.elevatedCardColor,
      title = { Text("Delete All Room Chat?", color = primaryText, fontWeight = FontWeight.Bold) },
      text = {
        Text(
          "This will permanently clear all chat messages in ${room.title} for every participant in the room.",
          color = secondaryText,
          fontSize = 13.sp
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showClearConfirm = false
            onClearAllChat()
          },
          colors = ButtonDefaults.buttonColors(containerColor = LivoRose),
          modifier = Modifier.testTag("confirm_delete_all_chat_button")
        ) {
          Text("Delete All", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showClearConfirm = false }) {
          Text("Cancel", color = secondaryText)
        }
      }
    )
  }
}
