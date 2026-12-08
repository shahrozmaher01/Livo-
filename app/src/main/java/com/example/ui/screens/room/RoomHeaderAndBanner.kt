package com.example.ui.screens.room

import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.audio.VoiceConnectionState
import com.example.data.model.*
import com.example.ui.components.LivoBrandLogo
import com.example.ui.theme.*

@Composable
fun RoomTopHeader(
  room: RoomEntity?,
  voiceState: VoiceConnectionState,
  hasUnreadAnnouncement: Boolean,
  canEditSettings: Boolean,
  onBackClick: () -> Unit,
  onLeaveRoomPermanently: () -> Unit = onBackClick,
  onOpenAudience: () -> Unit,
  onOpenAudioSettings: () -> Unit,
  onOpenRoomSettings: () -> Unit,
  onOpenMoreOptions: () -> Unit,
  onReconnectVoice: () -> Unit
) {
  val themeAccent = Color(RoomThemePreset.fromId(room?.themeId).accentArgb)

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .statusBarsPadding()
      .padding(horizontal = 10.dp, vertical = 6.dp)
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.fillMaxWidth()
    ) {
      // Left: Minimize + Room Avatar + Name + ID + Online
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f)
      ) {
        IconButton(
          onClick = onBackClick,
          modifier = Modifier
            .size(48.dp)
            .testTag("room_minimize_button")
        ) {
          Icon(
            imageVector = Icons.Default.KeyboardArrowDown,
            contentDescription = "Minimize Voice Room",
            tint = Color.White
          )
        }

        Surface(
          shape = RoundedCornerShape(14.dp),
          color = DarkSurfaceCard.copy(alpha = 0.85f),
          border = BorderStroke(0.8.dp, themeAccent.copy(alpha = 0.45f)),
          modifier = Modifier.clickable { onOpenAudience() }
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
          ) {
            val avatarSrc = room?.coverUrl?.ifBlank { room.ownerAvatar }.orEmpty()
            if (avatarSrc.isNotBlank()) {
              AsyncImage(
                model = avatarSrc,
                contentDescription = "Room Avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                  .size(34.dp)
                  .clip(CircleShape)
              )
            } else {
              LivoBrandLogo(size = 34.dp, showGlow = false)
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(modifier = Modifier.widthIn(min = 84.dp, max = 190.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                  text = room?.title ?: "Livo Room",
                  color = Color.White,
                  fontWeight = FontWeight.Bold,
                  fontSize = 13.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f, fill = false)
                )
                if (hasUnreadAnnouncement) {
                  Spacer(modifier = Modifier.width(4.dp))
                  Icon(
                    imageVector = Icons.Default.Campaign,
                    contentDescription = "Room Announcement",
                    tint = LivoGold,
                    modifier = Modifier.size(13.dp)
                  )
                }
              }
              Text(
                text = "ID: ${room?.roomNumber ?: 0} • ${room?.listenersCount ?: 0} online",
                color = LivoCyanLight,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("room_online_count_text")
              )
            }
          }
        }
      }

      // Right: Sound + Settings + More + Leave Room
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
      ) {
        IconButton(
          onClick = onOpenAudioSettings,
          modifier = Modifier
            .size(40.dp)
            .testTag("room_sound_settings_button")
        ) {
          Icon(
            imageVector = Icons.Default.GraphicEq,
            contentDescription = "Sound Settings",
            tint = LivoCyanLight,
            modifier = Modifier.size(20.dp)
          )
        }

        if (canEditSettings) {
          IconButton(
            onClick = onOpenRoomSettings,
            modifier = Modifier
              .size(40.dp)
              .testTag("room_settings_button")
          ) {
            Icon(
              imageVector = Icons.Default.Tune,
              contentDescription = "Room Settings",
              tint = Color.White,
              modifier = Modifier.size(20.dp)
            )
          }
        }

        IconButton(
          onClick = onOpenMoreOptions,
          modifier = Modifier
            .size(40.dp)
            .testTag("room_more_options_button")
        ) {
          Icon(
            imageVector = Icons.Default.MoreVert,
            contentDescription = "More Options",
            tint = Color.White,
            modifier = Modifier.size(20.dp)
          )
        }

        IconButton(
          onClick = onLeaveRoomPermanently,
          modifier = Modifier
            .size(42.dp)
            .testTag("room_leave_permanently_button")
        ) {
          Icon(
            imageVector = Icons.Default.PowerSettingsNew,
            contentDescription = "Leave Room",
            tint = LivoRose,
            modifier = Modifier.size(20.dp)
          )
        }
      }
    }

    // Sub-header status chips: Voice Live, Category, Popularity, Room Level, Privacy
    Spacer(modifier = Modifier.height(6.dp))
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(start = 10.dp)
    ) {
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = when (voiceState) {
          VoiceConnectionState.CONNECTED -> SpeakingGreen.copy(alpha = 0.18f)
          VoiceConnectionState.CONNECTING, VoiceConnectionState.RECONNECTING -> LivoGold.copy(alpha = 0.18f)
          else -> LivoRose.copy(alpha = 0.22f)
        },
        modifier = Modifier
          .clickable {
            if (voiceState != VoiceConnectionState.CONNECTED) onReconnectVoice() else onOpenAudioSettings()
          }
          .testTag("room_voice_status_pill")
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        ) {
          Box(
            modifier = Modifier
              .size(6.dp)
              .clip(CircleShape)
              .background(
                when (voiceState) {
                  VoiceConnectionState.CONNECTED -> SpeakingGreen
                  VoiceConnectionState.CONNECTING, VoiceConnectionState.RECONNECTING -> LivoGold
                  else -> LivoRose
                }
              )
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = when (voiceState) {
              VoiceConnectionState.CONNECTED -> "Voice Live"
              VoiceConnectionState.CONNECTING -> "Syncing"
              VoiceConnectionState.RECONNECTING -> "Reconnecting"
              else -> "Reconnect"
            },
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }
      HeaderMetaChip(
        text = room?.category?.displayName ?: "Social Chat",
        bgColor = LivoViolet.copy(alpha = 0.25f),
        textColor = Color.White
      )
      HeaderMetaChip(
        text = "🔥 ${room?.popularityScore ?: 0}",
        bgColor = LivoRose.copy(alpha = 0.22f),
        textColor = Color(0xFFFDA4AF)
      )
      HeaderMetaChip(
        text = "Room Lv.${room?.roomLevel ?: 1}",
        bgColor = LivoGold.copy(alpha = 0.2f),
        textColor = LivoGoldLight
      )
      val accessType = runCatching {
        RoomAccessType.valueOf(room?.accessType ?: "PUBLIC")
      }.getOrDefault(RoomAccessType.PUBLIC)
      if (accessType != RoomAccessType.PUBLIC || room?.isLocked == true) {
        HeaderMetaChip(
          text = "🔒 ${if (room?.isLocked == true) "Locked" else accessType.badge}",
          bgColor = Color(0x33F59E0B),
          textColor = LivoGoldLight
        )
      }
    }
  }
}

@Composable
private fun HeaderMetaChip(
  text: String,
  bgColor: Color,
  textColor: Color
) {
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = bgColor
  ) {
    Text(
      text = text,
      color = textColor,
      fontSize = 10.sp,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
      modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
    )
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
  val announcementText = pinnedAnnouncement?.content ?: room?.announcement.orEmpty()
  if (announcementText.isNotBlank() && (pinnedAnnouncement == null || pinnedAnnouncement.isVisibleToAll)) {
    Surface(
      shape = RoundedCornerShape(10.dp),
      color = Color(0x8813162D),
      border = BorderStroke(0.6.dp, LivoGold.copy(alpha = 0.3f)),
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 3.dp)
        .clickable { onClickAnnouncement() }
        .testTag("room_announcement_banner")
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
      ) {
        Icon(
          imageVector = Icons.Default.Campaign,
          contentDescription = "Announcement",
          tint = LivoGold,
          modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = announcementText,
          color = Color(0xFFE2E8F0),
          fontSize = 11.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f)
        )
        if (pinnedAnnouncement != null) {
          Icon(
            imageVector = Icons.Default.PushPin,
            contentDescription = "Pinned",
            tint = LivoGoldLight,
            modifier = Modifier.size(12.dp)
          )
        }
      }
    }
  }

  if (pinnedChatMessage != null) {
    Surface(
      shape = RoundedCornerShape(10.dp),
      color = LivoViolet.copy(alpha = 0.22f),
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 2.dp)
        .clickable { onClickPinnedMessage() }
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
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
      border = BorderStroke(1.dp, LivoCyan.copy(alpha = 0.65f)),
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 4.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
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
      color = LivoGold.copy(alpha = 0.18f),
      border = BorderStroke(0.8.dp, LivoGold.copy(alpha = 0.5f)),
      modifier = Modifier
        .padding(horizontal = 14.dp, vertical = 2.dp)
        .clickable { onOpenRequestsSheet() }
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
      ) {
        Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = LivoGold, modifier = Modifier.size(14.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = "$pendingRequestsCount pending seat request(s) — Tap to review",
          color = LivoGoldLight,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold
        )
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
