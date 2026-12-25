package com.example.ui.screens.room

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.ui.components.LivoBrandLogo
import com.example.ui.components.LivoMediaImage
import com.example.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun RoomTopHeader(
  room: RoomEntity?,
  isFollowing: Boolean = false,
  onToggleFollowClick: () -> Unit = {},
  onOpenMusicPlayer: () -> Unit = {},
  onClickRoomAvatar: () -> Unit,
  onExitRoomClick: () -> Unit,
  onOpenMoreOptions: () -> Unit,
  onOpenTopRoom: () -> Unit = {}
) {
  val themeAccent = Color(RoomThemePreset.fromId(room?.themeId).accentArgb)
  val avatarSrc = room?.dpBase64?.ifBlank { room.coverUrl }?.ifBlank { room.ownerAvatar }.orEmpty()

  Row(
    verticalAlignment = Alignment.Top,
    horizontalArrangement = Arrangement.SpaceBetween,
    modifier = Modifier
      .fillMaxWidth()
      .statusBarsPadding()
      .padding(horizontal = 12.dp, vertical = 8.dp)
  ) {
    // Top-Left: Room DP + compact Top Room chip directly below + Title/ID + Follow/Following Pill
    Row(
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.weight(1f)
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = Color(0x880B0E1D),
          border = BorderStroke(1.5.dp, themeAccent.copy(alpha = 0.75f)),
          modifier = Modifier
            .size(48.dp)
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClickRoomAvatar)
            .testTag("room_dp_button")
        ) {
          if (avatarSrc.isNotBlank()) {
            LivoMediaImage(
              model = avatarSrc,
              contentDescription = "Room Picture",
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize()
            )
          } else {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
              LivoBrandLogo(size = 38.dp, showGlow = false)
            }
          }
        }

        // Compact Top Room pill directly below the Room DP
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = Color(0xCC3A2204),
          border = BorderStroke(0.9.dp, LivoGold.copy(alpha = 0.8f)),
          modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onOpenTopRoom)
            .testTag("room_top_room_button")
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
          ) {
            Icon(
              imageVector = Icons.Default.EmojiEvents,
              contentDescription = "Top Room Leaderboard",
              tint = LivoGold,
              modifier = Modifier.size(10.dp)
            )
            Text(
              text = "Top Room",
              color = Color(0xFFFFE082),
              fontSize = 7.5.sp,
              fontWeight = FontWeight.ExtraBold,
              lineHeight = 9.sp,
              maxLines = 1,
              softWrap = false
            )
          }
        }
      }

      Column(
        modifier = Modifier
          .weight(1f, fill = false)
          .padding(top = 6.dp)
      ) {
        Text(
          text = room?.title.orEmpty().ifBlank { "Voice Room" },
          color = Color.White,
          fontWeight = FontWeight.Bold,
          fontSize = 13.5.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = "ID: ${room?.roomNumber ?: 0}",
          color = LivoCyanLight,
          fontSize = 10.5.sp,
          maxLines = 1
        )
      }

      Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isFollowing) Color(0xAA1E293B) else LivoViolet,
        border = BorderStroke(1.dp, if (isFollowing) LivoCyan.copy(alpha = 0.6f) else Color.Transparent),
        modifier = Modifier
          .padding(top = 6.dp)
          .heightIn(min = 36.dp)
          .clip(RoundedCornerShape(16.dp))
          .clickable(onClick = onToggleFollowClick)
          .testTag("room_follow_button")
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
          Icon(
            imageVector = if (isFollowing) Icons.Default.Check else Icons.Default.Add,
            contentDescription = if (isFollowing) "Following Room" else "Follow Room",
            tint = Color.White,
            modifier = Modifier.size(13.dp)
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = if (isFollowing) "Following" else "Follow",
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }
    }

    Spacer(modifier = Modifier.width(6.dp))

    // Top-Right: Music Player + Three-Dot Menu + Exit
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {

      IconButton(
        onClick = onOpenMusicPlayer,
        modifier = Modifier
          .size(48.dp)
          .clip(CircleShape)
          .background(Color(0x660B0E1D))
          .testTag("room_music_button")
      ) {
        Icon(
          imageVector = Icons.Default.MusicNote,
          contentDescription = "Room Music Player",
          tint = LivoCyanLight,
          modifier = Modifier.size(20.dp)
        )
      }

      IconButton(
        onClick = onOpenMoreOptions,
        modifier = Modifier
          .size(48.dp)
          .clip(CircleShape)
          .background(Color(0x660B0E1D))
          .testTag("room_more_options_button")
      ) {
        Icon(
          imageVector = Icons.Default.MoreVert,
          contentDescription = "Room Menu",
          tint = Color.White,
          modifier = Modifier.size(21.dp)
        )
      }

      IconButton(
        onClick = onExitRoomClick,
        modifier = Modifier
          .size(48.dp)
          .clip(CircleShape)
          .background(Color(0x660B0E1D))
          .testTag("room_leave_permanently_button")
      ) {
        Icon(
          imageVector = Icons.Default.PowerSettingsNew,
          contentDescription = "Exit Room",
          tint = LivoRose,
          modifier = Modifier.size(21.dp)
        )
      }
    }
  }
}

@Composable
fun RoomCoverBanner(
  room: RoomEntity?,
  modifier: Modifier = Modifier
) {
  val coverSrc = room?.coverBase64?.ifBlank { room.backgroundUrl }.orEmpty()
  if (room == null || coverSrc.isBlank()) return
  Box(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 14.dp, vertical = 4.dp)
      .heightIn(max = 122.dp)
      .aspectRatio(16f / 9f)
      .clip(RoundedCornerShape(16.dp))
      .border(BorderStroke(1.dp, LivoCyan.copy(alpha = 0.35f)), RoundedCornerShape(16.dp))
  ) {
    LivoMediaImage(
      model = coverSrc,
      contentDescription = "${room.title} Cover",
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize()
    )
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            listOf(Color.Transparent, Color(0xBB070A16))
          )
        )
    )
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier
        .align(Alignment.BottomStart)
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = room.title,
          color = Color.White,
          fontWeight = FontWeight.Bold,
          fontSize = 13.5.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = "ID: ${room.roomNumber} • Host: ${room.ownerName} ${room.ownerCountryFlag}",
          color = LivoCyanLight,
          fontSize = 10.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
  }
}

@Composable
fun RoomAnnouncementAndInviteBanners(
  room: RoomEntity?,
  pinnedAnnouncement: RoomAnnouncementEntity?,
  pinnedChatMessage: RoomMessageEntity?,
  pendingInvitation: RoomSeatInvitationEntity?,
  pendingRequestsCount: Int,
  canManageRequests: Boolean,
  onClickAnnouncement: () -> Unit,
  onClickPinnedMessage: () -> Unit,
  onAcceptInvitation: (String) -> Unit,
  onRejectInvitation: (String) -> Unit,
  onOpenRequestsSheet: () -> Unit
) {
  val rawNotice = when {
    pinnedAnnouncement != null && pinnedAnnouncement.isVisibleToAll && pinnedAnnouncement.content.isNotBlank() ->
      pinnedAnnouncement.content
    !room?.announcement.isNullOrBlank() -> room?.announcement.orEmpty()
    else -> "Welcome to My Room"
  }

  Column(modifier = Modifier.fillMaxWidth()) {
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = Color(0x8813162D),
      border = BorderStroke(0.6.dp, LivoGold.copy(alpha = 0.35f)),
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 4.dp)
        .clickable { onClickAnnouncement() }
        .testTag("room_announcement_banner")
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
      ) {
        Icon(
          imageVector = Icons.Default.Campaign,
          contentDescription = "Announcement",
          tint = LivoGold,
          modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = rawNotice,
          color = Color(0xFFF1F5F9),
          fontSize = 12.sp,
          fontWeight = FontWeight.Medium,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f)
        )
        if (pinnedAnnouncement != null) {
          Spacer(modifier = Modifier.width(4.dp))
          Icon(
            imageVector = Icons.Default.PushPin,
            contentDescription = "Pinned",
            tint = LivoGoldLight,
            modifier = Modifier.size(13.dp)
          )
        }
      }
    }

    if (pinnedChatMessage != null) {
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = LivoViolet.copy(alpha = 0.24f),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 2.dp)
          .clickable { onClickPinnedMessage() }
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
          Icon(Icons.Default.PushPin, contentDescription = null, tint = LivoVioletLight, modifier = Modifier.size(13.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "Pinned (${pinnedChatMessage.senderName}): ${pinnedChatMessage.content}",
            color = Color.White,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }

    // Incoming seat invitation banner for current user
    if (pendingInvitation != null) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xEE1A1336),
        border = BorderStroke(1.dp, LivoCyan.copy(alpha = 0.7f)),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 4.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
          Text(
            text = "${pendingInvitation.inviterName} invited you to Seat #${pendingInvitation.seatIndex + 1}",
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
          )
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(
              onClick = { onRejectInvitation(pendingInvitation.id) },
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
              modifier = Modifier.testTag("reject_seat_invite_button")
            ) {
              Text("Decline", color = LivoRose, fontSize = 11.sp)
            }
            Button(
              onClick = { onAcceptInvitation(pendingInvitation.id) },
              colors = ButtonDefaults.buttonColors(containerColor = SpeakingGreen),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
              modifier = Modifier.testTag("accept_seat_invite_button")
            ) {
              Text("Accept", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
          }
        }
      }
    }

    // Pending seat requests badge for owner/moderators
    if (canManageRequests && pendingRequestsCount > 0) {
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = LivoGold.copy(alpha = 0.2f),
        border = BorderStroke(0.8.dp, LivoGold.copy(alpha = 0.55f)),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 3.dp)
          .clickable { onOpenRequestsSheet() }
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
          Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = LivoGold, modifier = Modifier.size(14.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "$pendingRequestsCount pending seat/entry request(s) — Tap to review",
            color = LivoGoldLight,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }
    }
  }
}

@Composable
fun RoomGiftAnimationBanner(
  bannerText: String?
) {
  AnimatedVisibility(
    visible = bannerText != null,
    enter = slideInHorizontally() + fadeIn(),
    exit = slideOutHorizontally() + fadeOut()
  ) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = Color.Transparent,
      modifier = Modifier
        .padding(horizontal = 16.dp, vertical = 3.dp)
        .background(
          Brush.horizontalGradient(
            listOf(LivoViolet.copy(alpha = 0.92f), LivoRose.copy(alpha = 0.92f))
          ),
          RoundedCornerShape(16.dp)
        )
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
      ) {
        Text("🎁", fontSize = 17.sp)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = bannerText.orEmpty(),
          color = Color.White,
          fontWeight = FontWeight.Bold,
          fontSize = 12.sp
        )
      }
    }
  }
}

@Composable
fun RoomEntryEffectOverlay(
  userName: String,
  avatarUrl: String,
  effect: EntryEffectEntity?,
  visible: Boolean,
  onFinished: () -> Unit,
  modifier: Modifier = Modifier
) {
  if (effect == null) return
  val primary = Color(effect.primaryColorHex)
  val secondary = Color(effect.secondaryColorHex)
  val pulseTransition = rememberInfiniteTransition(label = "entry_effect_pulse")
  val pulse by pulseTransition.animateFloat(
    initialValue = 0.95f,
    targetValue = 1.07f,
    animationSpec = infiniteRepeatable(
      animation = tween(550, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse
    ),
    label = "entry_scale"
  )

  LaunchedEffect(visible, effect.effectId, userName) {
    if (visible) {
      delay((effect.durationSec.coerceIn(2, 6) * 1000L))
      onFinished()
    }
  }

  AnimatedVisibility(
    visible = visible,
    enter = slideInHorizontally(initialOffsetX = { -it }) + fadeIn(),
    exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
    modifier = modifier
  ) {
    Surface(
      shape = RoundedCornerShape(18.dp),
      border = BorderStroke(1.5.dp, secondary.copy(alpha = 0.85f)),
      shadowElevation = 10.dp,
      color = Color.Transparent,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 4.dp)
        .testTag("room_entry_effect_banner")
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .background(
            Brush.horizontalGradient(
              listOf(
                primary.copy(alpha = 0.95f),
                secondary.copy(alpha = 0.88f),
                Color(0xFF090D1F).copy(alpha = 0.94f)
              )
            )
          )
          .padding(horizontal = 12.dp, vertical = 9.dp)
      ) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(38.dp)
            .scale(pulse)
            .clip(CircleShape)
            .border(1.5.dp, Color.White, CircleShape)
            .background(Color(0x44000000))
        ) {
          if (avatarUrl.isNotBlank()) {
            LivoMediaImage(
              model = avatarUrl,
              contentDescription = userName,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize()
            )
          } else {
            Icon(Icons.Default.Person, contentDescription = userName, tint = Color.White, modifier = Modifier.size(22.dp))
          }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "$userName joined the room",
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = "✨ ${effect.name} (${effect.animationStyle.replace("_", " ")})",
            color = Color(0xFFFEF08A),
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }

        if (effect.mediaUrl.isNotBlank()) {
          LivoMediaImage(
            model = effect.mediaUrl,
            contentDescription = effect.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier
              .size(34.dp)
              .scale(pulse)
          )
        } else {
          Text("🎇", fontSize = 24.sp, modifier = Modifier.scale(pulse))
        }
      }
    }
  }
}

@Composable
fun RoomExitConfirmDialog(
  roomTitle: String,
  isOwner: Boolean,
  onMinimizeRoom: () -> Unit,
  onLeaveRoom: () -> Unit,
  onCloseRoom: () -> Unit,
  onDismiss: () -> Unit
) {
  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface
  val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = themeState.elevatedCardColor,
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Text(
          text = if (isOwner) "Exit $roomTitle?" else "Leave Voice Room?",
          color = primaryText,
          fontWeight = FontWeight.Bold,
          fontSize = 17.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
          Icon(Icons.Default.Close, contentDescription = "Cancel", tint = secondaryText)
        }
      }
    },
    text = {
      Text(
        text = if (isOwner) {
          "You can minimize the room to keep voice running in the background, leave your seat/room, or close the room for everyone."
        } else {
          "Do you want to leave this voice room, or minimize it to keep listening in the background?"
        },
        color = secondaryText,
        fontSize = 13.sp
      )
    },
    confirmButton = {
      if (isOwner) {
        Button(
          onClick = onCloseRoom,
          colors = ButtonDefaults.buttonColors(containerColor = LivoRose),
          modifier = Modifier.testTag("room_confirm_close_button")
        ) {
          Text("Close Room", color = Color.White, fontWeight = FontWeight.Bold)
        }
      } else {
        Button(
          onClick = onLeaveRoom,
          colors = ButtonDefaults.buttonColors(containerColor = LivoRose),
          modifier = Modifier.testTag("room_confirm_leave_button")
        ) {
          Text("Leave Room", color = Color.White, fontWeight = FontWeight.Bold)
        }
      }
    },
    dismissButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TextButton(onClick = onMinimizeRoom) {
          Text("Minimize", color = LivoCyan)
        }
        if (isOwner) {
          OutlinedButton(onClick = onLeaveRoom) {
            Text("Leave Room", color = primaryText)
          }
        }
      }
    }
  )
}
