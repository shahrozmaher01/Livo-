package com.example.ui.screens.room

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.*
import com.example.ui.components.CpLevelBadge
import com.example.ui.components.VipBadgePill
import com.example.ui.components.VipFrameAvatar
import com.example.ui.components.vipNameColor
import com.example.ui.theme.*

@Composable
fun RoomSeatsSection(
  room: RoomEntity?,
  seats: List<RoomSeatEntity>,
  roomPermissionsByUser: Map<String, RoomMemberPermissionEntity>,
  usersById: Map<String, UserEntity> = emptyMap(),
  userLevelsById: Map<String, Int>,
  vipLevelsById: Map<String, Int> = emptyMap(),
  cpLevelsById: Map<String, Int> = emptyMap(),
  soundWavesByUser: Map<String, SoundWaveEntity> = emptyMap(),
  customFramesById: Map<String, CustomFrameEntity> = emptyMap(),
  badgesByUser: Map<String, List<CustomBadgeEntity>> = emptyMap(),
  currentUserId: String?,
  speakingLevel: Float,
  isCurrentUserMuted: Boolean,
  onSeatClick: (RoomSeatEntity) -> Unit
) {
  val seatStyle = runCatching {
    RoomSeatStyle.valueOf(room?.seatStyle ?: "CIRCLE_NEON")
  }.getOrDefault(RoomSeatStyle.CIRCLE_NEON)

  val gridHeight = when {
    seats.size <= 8 -> 228.dp
    seats.size <= 12 -> 284.dp
    else -> 320.dp
  }

  LazyVerticalGrid(
    columns = GridCells.Fixed(4),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier
      .fillMaxWidth()
      .height(gridHeight)
      .padding(horizontal = 12.dp, vertical = 4.dp)
      .testTag("room_seats_grid")
  ) {
    items(seats, key = { "${it.roomId}_${it.seatIndex}" }) { seat ->
      val occupantId = seat.userId
      val liveUser = occupantId?.let { usersById[it] }
      val isMeOnSeat = occupantId != null && occupantId == currentUserId
      val effectiveMuted = if (isMeOnSeat) isCurrentUserMuted else seat.isMuted
      val activeSpeaking = if (isMeOnSeat) (!isCurrentUserMuted && speakingLevel > 0.08f) else (!seat.isMuted && seat.isSpeaking)
      val staffRole = occupantId?.let { uid ->
        if (room?.ownerId == uid) RoomRoleType.ROOM_OWNER
        else roomPermissionsByUser[uid]?.let {
          runCatching { RoomRoleType.valueOf(it.roomRole) }.getOrNull()
        }
      }
      val resolvedName = if (occupantId != null) {
        liveUser?.nickname?.takeIf { it.isNotBlank() }
          ?: seat.userName?.takeIf { it.isNotBlank() }
          ?: ""
      } else ""
      val resolvedAvatar = if (occupantId != null) {
        liveUser?.avatarUrl?.takeIf { it.isNotBlank() }
          ?: seat.userAvatar.orEmpty()
      } else ""
      val resolvedFrameId = if (occupantId != null) {
        liveUser?.equippedFrameId ?: seat.equippedFrameId
      } else null
      val userLevel = occupantId?.let { liveUser?.level ?: userLevelsById[it] } ?: 1
      val vipLevel = occupantId?.let { vipLevelsById[it] } ?: 0
      val cpLevel = occupantId?.let { cpLevelsById[it] } ?: 1
      val customFrame = resolvedFrameId?.let { customFramesById[it] }
      val soundWave = occupantId?.let { soundWavesByUser[it] }
      val userBadges = occupantId?.let { badgesByUser[it] }.orEmpty()

      VoiceSeatCard(
        seat = seat,
        resolvedName = resolvedName,
        resolvedAvatar = resolvedAvatar,
        resolvedFrameId = resolvedFrameId,
        seatStyle = seatStyle,
        isOwner = occupantId != null && occupantId == room?.ownerId,
        staffRole = staffRole,
        userLevel = userLevel,
        vipLevel = vipLevel,
        cpLevel = cpLevel,
        customFrame = customFrame,
        soundWave = soundWave,
        userBadges = userBadges,
        isMuted = effectiveMuted,
        isSpeaking = activeSpeaking,
        speakingLevel = if (isMeOnSeat) speakingLevel else if (activeSpeaking) 0.55f else 0f,
        onClick = { onSeatClick(seat) }
      )
    }
  }
}

@Composable
private fun VoiceSeatCard(
  seat: RoomSeatEntity,
  resolvedName: String,
  resolvedAvatar: String,
  resolvedFrameId: String?,
  seatStyle: RoomSeatStyle,
  isOwner: Boolean,
  staffRole: RoomRoleType?,
  userLevel: Int,
  vipLevel: Int,
  cpLevel: Int,
  customFrame: CustomFrameEntity? = null,
  soundWave: SoundWaveEntity? = null,
  userBadges: List<CustomBadgeEntity> = emptyList(),
  isMuted: Boolean,
  isSpeaking: Boolean,
  speakingLevel: Float,
  onClick: () -> Unit
) {
  val glowTransition = rememberInfiniteTransition(label = "seat_glow_${seat.seatIndex}")
  val pulseScale by glowTransition.animateFloat(
    initialValue = 1f,
    targetValue = if (isSpeaking) 1.15f else 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(420, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse
    ),
    label = "glow_scale"
  )

  val ringShape = when (seatStyle) {
    RoomSeatStyle.HEX_CYBER -> RoundedCornerShape(16.dp)
    else -> CircleShape
  }
  val accentBorder = when (seatStyle) {
    RoomSeatStyle.ROYAL_GOLD -> LivoGold
    RoomSeatStyle.HEX_CYBER -> LivoCyan
    RoomSeatStyle.MINIMAL_GLASS -> Color(0x66FFFFFF)
    RoomSeatStyle.CIRCLE_NEON -> LivoVioletLight
  }
  val wavePrimary = soundWave?.let { Color(it.primaryColorHex) } ?: SpeakingGreen
  val waveSecondary = soundWave?.let { Color(it.secondaryColorHex) } ?: LivoCyan

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier
      .clickable(onClick = onClick)
      .padding(2.dp)
      .testTag("room_seat_${seat.seatIndex}")
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.size(60.dp)
    ) {
      if (seat.userId != null) {
        if (isSpeaking) {
          Box(
            modifier = Modifier
              .size(58.dp)
              .scale(pulseScale)
              .clip(ringShape)
              .border(2.4.dp, wavePrimary, ringShape)
          )
          Box(
            modifier = Modifier
              .size(54.dp)
              .clip(ringShape)
              .border(1.2.dp, waveSecondary.copy(alpha = 0.7f), ringShape)
          )
          if (soundWave != null && soundWave.mediaUrl.isNotBlank()) {
            AsyncImage(
              model = soundWave.mediaUrl,
              contentDescription = soundWave.name,
              modifier = Modifier.size(60.dp).scale(pulseScale)
            )
          }
        }
        VipFrameAvatar(
          avatarUrl = resolvedAvatar,
          vipLevel = vipLevel,
          fallbackFrameId = resolvedFrameId,
          size = 48.dp,
          isSpeaking = isSpeaking
        )
        if (customFrame != null && customFrame.mediaUrl.isNotBlank()) {
          AsyncImage(
            model = customFrame.mediaUrl,
            contentDescription = customFrame.name,
            modifier = Modifier.size(56.dp)
          )
        }

        // Mute / Unmute Mic Badge
        Surface(
          shape = CircleShape,
          color = if (isMuted) LivoRose else SpeakingGreen,
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .size(18.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
              contentDescription = if (isMuted) "Muted" else "Mic Active",
              tint = Color.White,
              modifier = Modifier.size(11.dp)
            )
          }
        }

        // Staff / Owner Badge
        val badgeText = when {
          isOwner -> "Owner"
          staffRole == RoomRoleType.SUPER_ADMIN -> "S.Admin"
          staffRole == RoomRoleType.ADMIN -> "Admin"
          staffRole == RoomRoleType.MODERATOR -> "Mod"
          else -> null
        }
        if (badgeText != null) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = if (isOwner) LivoGold else LivoViolet,
            modifier = Modifier.align(Alignment.TopCenter)
          ) {
            Text(
              text = badgeText,
              color = if (isOwner) Color.Black else Color.White,
              fontSize = 8.sp,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
            )
          }
        }
      } else {
        // Empty Seat
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(48.dp)
            .clip(ringShape)
            .background(Color(0x5512162E))
            .border(
              1.dp,
              if (seat.isLocked) LivoRose.copy(alpha = 0.65f) else accentBorder.copy(alpha = 0.45f),
              ringShape
            )
        ) {
          Icon(
            imageVector = if (seat.isLocked) Icons.Default.Lock else Icons.Default.Chair,
            contentDescription = if (seat.isLocked) "Locked Seat" else "Open Seat ${seat.seatIndex + 1}",
            tint = if (seat.isLocked) LivoRose else Color(0xFFB3BBD9),
            modifier = Modifier.size(19.dp)
          )
        }
      }

      // Seat Index Tag
      Surface(
        shape = CircleShape,
        color = Color(0xCC0A0D1D),
        modifier = Modifier
          .align(Alignment.TopStart)
          .size(16.dp)
      ) {
        Box(contentAlignment = Alignment.Center) {
          Text(
            text = "${seat.seatIndex + 1}",
            color = Color.White,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(4.dp))
    if (seat.userId != null) {
      if (resolvedName.isNotBlank()) {
        Text(
          text = resolvedName,
          color = vipNameColor(vipLevel, Color.White),
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold,
          textAlign = TextAlign.Center,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp)
            .testTag("room_seat_name_${seat.seatIndex}")
        )
      }
      Spacer(modifier = Modifier.height(2.dp))
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
        modifier = Modifier.fillMaxWidth()
      ) {
        if (vipLevel in 1..7) {
          VipBadgePill(
            vipLevel = vipLevel,
            compact = true,
            modifier = Modifier.testTag("room_seat_vip_${seat.seatIndex}")
          )
        }
        Text(
          text = "L$userLevel",
          color = LivoGoldLight,
          fontSize = 8.5.sp,
          fontWeight = FontWeight.Bold
        )
        if (cpLevel >= 2) {
          CpLevelBadge(cpLevel = cpLevel, compact = true)
        }
      }
      if (userBadges.isNotEmpty()) {
        Spacer(modifier = Modifier.height(1.5.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
          modifier = Modifier.fillMaxWidth()
        ) {
          userBadges.take(2).forEach { badge ->
            if (badge.imageUrl.isNotBlank()) {
              AsyncImage(
                model = badge.imageUrl,
                contentDescription = badge.name,
                modifier = Modifier.size(12.dp).clip(CircleShape)
              )
            } else {
              Text(badge.iconEmoji, fontSize = 9.sp)
            }
          }
        }
      }
    } else {
      Text(
        text = if (seat.isLocked) "Locked" else "Seat ${seat.seatIndex + 1}",
        color = if (seat.isLocked) LivoRose else Color(0xFFA0AEC0),
        fontSize = 10.sp,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = Modifier.fillMaxWidth()
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeatActionAndModerationSheet(
  seat: RoomSeatEntity,
  allSeats: List<RoomSeatEntity>,
  audienceMembers: List<RoomParticipantEntity>,
  usersById: Map<String, UserEntity> = emptyMap(),
  currentUserId: String?,
  isOwner: Boolean,
  permissions: Set<RoomPermission>,
  onDismiss: () -> Unit,
  onTakeSeat: (Int) -> Unit,
  onRequestSeat: (Int) -> Unit,
  onLeaveSeat: (Int) -> Unit,
  onInviteUserToSeat: (String, Int) -> Unit,
  onRemoveFromSeat: (Int) -> Unit,
  onSetSeatLocked: (Int, Boolean) -> Unit,
  onSetSeatMuted: (Int, Boolean) -> Unit,
  onTransferSeat: (Int, Int) -> Unit,
  onReturnUserToSeat: (String) -> Unit,
  onViewProfile: (String) -> Unit,
  onSendGiftToUser: (String) -> Unit,
  onKickUser: (String) -> Unit
) {
  val isOccupied = seat.userId != null
  val liveUser = seat.userId?.let { usersById[it] }
  val resolvedSeatName = liveUser?.nickname?.takeIf { it.isNotBlank() } ?: seat.userName.orEmpty()
  val isMe = seat.userId == currentUserId
  val myCurrentSeat = allSeats.find { it.userId == currentUserId }
  val openSeats = allSeats.filter { it.userId == null && !it.isLocked && it.seatIndex != seat.seatIndex }
  val canMute = isOwner || RoomPermission.MUTE_USERS in permissions
  val canRemove = isOwner || RoomPermission.REMOVE_FROM_SEAT in permissions
  val canLock = isOwner || RoomPermission.LOCK_SEATS in permissions
  val canUnlock = isOwner || RoomPermission.UNLOCK_SEATS in permissions
  val canInvite = isOwner || RoomPermission.INVITE_USERS in permissions
  val canKick = isOwner || RoomPermission.KICK_USER in permissions

  var showTransferPicker by remember { mutableStateOf(false) }
  var showInvitePicker by remember { mutableStateOf(false) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = DarkSurfaceElevated
  ) {
    LazyColumn(
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 520.dp)
    ) {
      item {
        Text(
          text = if (isOccupied) "${resolvedSeatName.ifBlank { "Participant" }} • Seat #${seat.seatIndex + 1}" else "Seat #${seat.seatIndex + 1} (${if (seat.isLocked) "Locked" else "Available"})",
          color = Color.White,
          fontWeight = FontWeight.Bold,
          fontSize = 17.sp
        )
        if (isOccupied) {
          Text("Livo ID: ${seat.userLivoId}", color = LivoCyanLight, fontSize = 12.sp)
        }
        Spacer(modifier = Modifier.height(6.dp))
      }

      if (isOccupied) {
        val targetId = seat.userId!!
        item {
          SheetActionButton("View Full Profile", Icons.Default.Person, LivoCyanLight) {
            onDismiss()
            onViewProfile(targetId)
          }
        }
        if (!isMe) {
          item {
            SheetActionButton("Send Gift to ${resolvedSeatName.ifBlank { "User" }}", Icons.Default.CardGiftcard, LivoRose) {
              onDismiss()
              onSendGiftToUser(targetId)
            }
          }
        }
        if (isMe || canMute) {
          item {
            SheetActionButton(
              label = if (seat.isMuted) "Unmute Microphone" else "Mute Microphone",
              icon = if (seat.isMuted) Icons.Default.Mic else Icons.Default.MicOff,
              tint = LivoGold
            ) {
              onSetSeatMuted(seat.seatIndex, !seat.isMuted)
              onDismiss()
            }
          }
        }
        if (isMe) {
          item {
            SheetActionButton("Leave Seat", Icons.Default.ExitToApp, LivoRose) {
              onLeaveSeat(seat.seatIndex)
              onDismiss()
            }
          }
        } else if (canRemove) {
          item {
            SheetActionButton("Remove from Seat (to Audience)", Icons.Default.PersonRemove, LivoGold) {
              onRemoveFromSeat(seat.seatIndex)
              onDismiss()
            }
          }
        }

        if ((isMe || canRemove) && openSeats.isNotEmpty()) {
          item {
            SheetActionButton("Transfer to Another Seat", Icons.Default.SwapHoriz, LivoVioletLight) {
              showTransferPicker = !showTransferPicker
            }
          }
          if (showTransferPicker) {
            item {
              LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(openSeats) { dest ->
                  FilterChip(
                    selected = false,
                    onClick = {
                      onTransferSeat(seat.seatIndex, dest.seatIndex)
                      onDismiss()
                    },
                    label = { Text("Seat #${dest.seatIndex + 1}") }
                  )
                }
              }
            }
          }
        }

        if (!isMe && canKick) {
          item {
            SheetActionButton("Kick User from Room", Icons.Default.Block, Color(0xFFEF4444)) {
              onKickUser(targetId)
              onDismiss()
            }
          }
        }
      } else {
        // Empty seat actions
        if (!seat.isLocked) {
          item {
            SheetActionButton("Take Seat #${seat.seatIndex + 1}", Icons.Default.Mic, SpeakingGreen) {
              onTakeSeat(seat.seatIndex)
              onDismiss()
            }
          }
        }
        if (!isOwner && !seat.isLocked) {
          item {
            SheetActionButton("Request Seat Permission", Icons.Default.RecordVoiceOver, LivoCyanLight) {
              onRequestSeat(seat.seatIndex)
              onDismiss()
            }
          }
        }
        if (myCurrentSeat != null && !seat.isLocked) {
          item {
            SheetActionButton("Move Here from Seat #${myCurrentSeat.seatIndex + 1}", Icons.Default.SwapHoriz, LivoVioletLight) {
              onTransferSeat(myCurrentSeat.seatIndex, seat.seatIndex)
              onDismiss()
            }
          }
        }
        if (canInvite) {
          item {
            SheetActionButton("Invite Audience User to Seat", Icons.Default.PersonAdd, LivoCyan) {
              showInvitePicker = !showInvitePicker
            }
          }
          if (showInvitePicker) {
            val seatedIds = allSeats.mapNotNull { it.userId }.toSet()
            val unseated = audienceMembers.filter { it.userId !in seatedIds }
            if (unseated.isEmpty()) {
              item {
                Text("No unseated audience members online right now.", color = TextTertiary, fontSize = 12.sp)
              }
            } else {
              items(unseated, key = { it.userId }) { member ->
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(DarkSurfaceCard)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    val memberName = usersById[member.userId]?.nickname?.takeIf { it.isNotBlank() } ?: member.userName
                    Text(memberName, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text("ID: ${member.userLivoId}", color = TextTertiary, fontSize = 11.sp)
                  }
                  Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                      onReturnUserToSeat(member.userId)
                      onDismiss()
                    }) {
                      Text("Return", fontSize = 11.sp, color = LivoGold)
                    }
                    Button(
                      onClick = {
                        onInviteUserToSeat(member.userId, seat.seatIndex)
                        onDismiss()
                      },
                      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                      colors = ButtonDefaults.buttonColors(containerColor = LivoViolet)
                    ) {
                      Text("Invite", fontSize = 11.sp)
                    }
                  }
                }
              }
            }
          }
        }
      }

      // Lock / Unlock seat
      if ((!seat.isLocked && canLock) || (seat.isLocked && canUnlock)) {
        item {
          SheetActionButton(
            label = if (seat.isLocked) "Unlock Seat #${seat.seatIndex + 1}" else "Lock Seat #${seat.seatIndex + 1}",
            icon = if (seat.isLocked) Icons.Default.LockOpen else Icons.Default.Lock,
            tint = LivoGoldLight
          ) {
            onSetSeatLocked(seat.seatIndex, !seat.isLocked)
            onDismiss()
          }
        }
      }
      item { Spacer(modifier = Modifier.height(12.dp)) }
    }
  }
}

@Composable
private fun SheetActionButton(
  label: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  tint: Color,
  onClick: () -> Unit
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = DarkSurfaceCard,
    border = BorderStroke(0.6.dp, DarkSurfaceBorder),
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .clickable(onClick = onClick)
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
      Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
      Spacer(modifier = Modifier.width(12.dp))
      Text(text = label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
  }
}
