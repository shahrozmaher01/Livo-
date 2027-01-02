package com.example.ui.screens.room

import android.util.Log
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.model.*
import com.example.ui.components.AdminBadge
import com.example.ui.components.AnimatedCosmeticImage
import com.example.ui.components.CpLevelBadge
import com.example.ui.components.LivoMediaImage
import com.example.ui.components.UserAvatar
import com.example.ui.components.VipBadgePill
import com.example.ui.components.isAdminBadgeEligible
import com.example.ui.components.vipNameColor
import com.example.ui.theme.*

@Composable
fun RoomSeatsSection(
  room: RoomEntity?,
  seats: List<RoomSeatEntity>,
  roomPermissionsByUser: Map<String, RoomMemberPermissionEntity>,
  usersById: Map<String, UserEntity> = emptyMap(),
  vipLevelsById: Map<String, Int> = emptyMap(),
  activeCpLevelsByUserId: Map<String, Int> = emptyMap(),
  soundWavesByUser: Map<String, SoundWaveEntity> = emptyMap(),
  customFramesById: Map<String, CustomFrameEntity> = emptyMap(),
  badgesByUser: Map<String, List<CustomBadgeEntity>> = emptyMap(),
  adminBadgeConfig: AdminBadgeConfigEntity? = null,
  seatEmojiReactions: Map<Int, RoomEmojiEventEntity> = emptyMap(),
  userEmojiReactions: Map<String, RoomEmojiEventEntity> = emptyMap(),
  currentUserId: String?,
  speakingLevel: Float,
  isCurrentUserMuted: Boolean,
  seatPointsByUserId: Map<String, Long> = emptyMap(),
  onSeatClick: (RoomSeatEntity) -> Unit
) {
  val seatStyle = runCatching {
    RoomSeatStyle.valueOf(room?.seatStyle ?: "CIRCLE_NEON")
  }.getOrDefault(RoomSeatStyle.CIRCLE_NEON)

  val rowCount = ((seats.size + 3) / 4).coerceAtLeast(1)
  BoxWithConstraints(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp, vertical = 2.dp)
  ) {
    val compactMode = rowCount >= 5 || maxWidth < 340.dp
    val rowHeight = when (rowCount) {
      1, 2 -> 108.dp
      3 -> 98.dp
      4 -> 84.dp
      else -> 70.dp
    }
    val rowSpacing = when {
      rowCount >= 5 -> 4.dp
      rowCount == 4 -> 5.dp
      else -> 8.dp
    }
    val topEmojiClearance = if (compactMode) 4.dp else 8.dp
    val gridHeight = (rowHeight * rowCount) + (rowSpacing * (rowCount - 1).coerceAtLeast(0)) + 4.dp + topEmojiClearance
    val avatarBoxSize = when {
      rowCount >= 5 -> 42.dp
      compactMode -> 46.dp
      else -> 60.dp
    }
    val seatAvatarDp = when {
      rowCount >= 5 -> 35.dp
      compactMode -> 40.dp
      else -> 48.dp
    }

    LazyVerticalGrid(
      columns = GridCells.Fixed(4),
      contentPadding = PaddingValues(top = topEmojiClearance, bottom = 6.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(rowSpacing),
      modifier = Modifier
        .fillMaxWidth()
        .height(gridHeight)
        .testTag("room_seats_grid")
    ) {
      items(seats, key = { "${it.roomId}_${it.seatIndex}" }) { seat ->
        val occupantId = seat.userId
        val liveUser = occupantId?.let { usersById[it] }
        val isMeOnSeat = occupantId != null && occupantId == currentUserId
        val effectiveMuted = if (isMeOnSeat) isCurrentUserMuted else seat.isMuted
        val activeSpeaking = if (isMeOnSeat) (!isCurrentUserMuted && speakingLevel > 0.035f) else (!seat.isMuted && seat.isSpeaking)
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
        val vipLevel = occupantId?.let { vipLevelsById[it] } ?: 0
        val activeCpLevel = occupantId?.let { activeCpLevelsByUserId[it] }
        val customFrame = resolvedFrameId?.let { customFramesById[it] }
        val resolvedFrameUrl = liveUser?.activeFrameUrl?.takeIf { it.isNotBlank() }
          ?: customFrame?.mediaUrl.orEmpty()
        val occupantRole = liveUser?.role ?: UserRole.USER
        val soundWave = occupantId?.let { soundWavesByUser[it] }
        val userBadges = occupantId?.let { badgesByUser[it] }.orEmpty()

        val activeReactionForOccupant = occupantId?.let { uid ->
          userEmojiReactions[uid] ?: seatEmojiReactions[seat.seatIndex]?.takeIf { it.userId == uid }
        }

        VoiceSeatCard(
          seat = seat,
          resolvedName = resolvedName,
          resolvedAvatar = resolvedAvatar,
          resolvedFrameId = resolvedFrameId,
          resolvedFrameUrl = resolvedFrameUrl,
          occupantRole = occupantRole,
          adminBadgeConfig = adminBadgeConfig,
          seatStyle = seatStyle,
          isOwner = occupantId != null && occupantId == room?.ownerId,
          staffRole = staffRole,
          vipLevel = vipLevel,
          activeCpLevel = activeCpLevel,
          customFrame = customFrame,
          soundWave = soundWave,
          userBadges = userBadges,
          activeReaction = activeReactionForOccupant,
          isMuted = effectiveMuted,
          isSpeaking = activeSpeaking,
          seatPoints = occupantId?.let { seatPointsByUserId[it] } ?: 0L,
          avatarContainerSize = avatarBoxSize,
          seatDpSize = seatAvatarDp,
          compactMode = compactMode,
          onClick = { onSeatClick(seat) }
        )
      }
    }
  }
}

@Composable
private fun VoiceSeatCard(
  seat: RoomSeatEntity,
  resolvedName: String,
  resolvedAvatar: String,
  resolvedFrameId: String?,
  resolvedFrameUrl: String = "",
  occupantRole: UserRole = UserRole.USER,
  adminBadgeConfig: AdminBadgeConfigEntity? = null,
  seatStyle: RoomSeatStyle,
  isOwner: Boolean,
  staffRole: RoomRoleType?,
  vipLevel: Int,
  activeCpLevel: Int?,
  customFrame: CustomFrameEntity? = null,
  soundWave: SoundWaveEntity? = null,
  userBadges: List<CustomBadgeEntity> = emptyList(),
  activeReaction: RoomEmojiEventEntity? = null,
  isMuted: Boolean,
  isSpeaking: Boolean,
  seatPoints: Long = 0L,
  avatarContainerSize: androidx.compose.ui.unit.Dp = 60.dp,
  seatDpSize: androidx.compose.ui.unit.Dp = 48.dp,
  compactMode: Boolean = false,
  onClick: () -> Unit
) {
  val glowTransition = rememberInfiniteTransition(label = "seat_glow_${seat.seatIndex}")
  val pulseScale by glowTransition.animateFloat(
    initialValue = 1f,
    targetValue = if (isSpeaking && !isMuted) 1.14f else 1.07f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = if (isSpeaking && !isMuted) 380 else 950, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse
    ),
    label = "glow_scale"
  )
  val idleBreathAlpha by glowTransition.animateFloat(
    initialValue = 0.52f,
    targetValue = 0.82f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1050, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse
    ),
    label = "idle_breath"
  )
  // Show sound wave strictly when the mic is OPEN (never while muted)
  val targetRingAlpha = when {
    isMuted -> 0f
    isSpeaking -> 1.0f
    else -> idleBreathAlpha
  }
  val ringAlpha by animateFloatAsState(
    targetValue = targetRingAlpha,
    animationSpec = tween(durationMillis = 200),
    label = "seat_ring_alpha_${seat.seatIndex}"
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
  val soundWaveRingSize = seatDpSize * 1.38f

  val context = LocalContext.current
  val localRingDrawableId = remember(context) {
    context.resources.getIdentifier("sound_wave_ring", "drawable", context.packageName)
  }
  LaunchedEffect(localRingDrawableId, soundWave?.mediaUrl) {
    if (localRingDrawableId == 0 && soundWave?.mediaUrl.isNullOrBlank()) {
      Log.w(
        "SoundWaveRing",
        "sound_wave_ring.webp not found in res/drawable; rendering animated vector glow ring fallback."
      )
    }
  }

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier
      .clickable(onClick = onClick)
      .padding(2.dp)
      .testTag("room_seat_${seat.seatIndex}")
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.size(avatarContainerSize)
    ) {
      if (seat.userId != null) {
        // Sound wave ring strictly behind the DP, visible only when mic is open.
        if (!isMuted && ringAlpha > 0.01f) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .requiredSize(soundWaveRingSize)
              .scale(pulseScale)
              .alpha(ringAlpha)
              .zIndex(0f)
              .testTag("seat_sound_wave_ring_${seat.seatIndex}")
          ) {
            val isVipVoiceWave = soundWave?.waveId?.startsWith("vip_voice_wave_") == true
            val vipWaveLvl = soundWave?.waveId
              ?.removePrefix("vip_voice_wave_")
              ?.substringBefore("_")
              ?.toIntOrNull()
              ?.coerceIn(1, 7)
            when {
              soundWave != null && soundWave.mediaUrl.isNotBlank() -> {
                AnimatedCosmeticImage(
                  mediaUrl = soundWave.mediaUrl,
                  contentDescription = soundWave.name,
                  contentScale = ContentScale.Fit,
                  modifier = Modifier.fillMaxSize()
                )
              }
              isVipVoiceWave && vipWaveLvl != null -> {
                androidx.compose.foundation.Image(
                  painter = painterResource(id = com.example.ui.screens.vip.vipTierMediaFor(vipWaveLvl).voiceWaveRes),
                  contentDescription = "VIP $vipWaveLvl Sound Wave",
                  contentScale = ContentScale.Fit,
                  modifier = Modifier.fillMaxSize()
                )
              }
              localRingDrawableId != 0 -> {
                androidx.compose.foundation.Image(
                  painter = painterResource(id = localRingDrawableId),
                  contentDescription = "Sound wave ring",
                  contentScale = ContentScale.Fit,
                  modifier = Modifier.fillMaxSize()
                )
              }
              else -> {
                Canvas(modifier = Modifier.fillMaxSize()) {
                  val strokeOuter = if (isSpeaking) 3.2.dp.toPx() else 2.2.dp.toPx()
                  val strokeInner = 1.6.dp.toPx()
                  val center = this.center
                  val outerRadius = (size.minDimension / 2f) - strokeOuter
                  val innerRadius = outerRadius - 3.5.dp.toPx()

                  drawCircle(
                    brush = Brush.radialGradient(
                      colors = listOf(
                        Color.Transparent,
                        wavePrimary.copy(alpha = 0.28f),
                        waveSecondary.copy(alpha = 0.08f),
                        Color.Transparent
                      ),
                      center = center,
                      radius = size.minDimension / 2f
                    ),
                    radius = size.minDimension / 2f,
                    center = center
                  )
                  drawCircle(
                    brush = Brush.sweepGradient(
                      colors = listOf(wavePrimary, waveSecondary, wavePrimary.copy(alpha = 0.65f), wavePrimary),
                      center = center
                    ),
                    radius = outerRadius,
                    center = center,
                    style = Stroke(width = strokeOuter, cap = StrokeCap.Round)
                  )
                  drawCircle(
                    color = waveSecondary.copy(alpha = 0.75f),
                    radius = innerRadius,
                    center = center,
                    style = Stroke(width = strokeInner, cap = StrokeCap.Round)
                  )
                }
              }
            }
          }
        }

        UserAvatar(
          photoUrl = resolvedAvatar,
          frameUrl = resolvedFrameUrl,
          equippedFrameId = resolvedFrameId,
          size = seatDpSize,
          isSpeaking = false,
          modifier = Modifier.zIndex(2f)
        )

        if (adminBadgeConfig?.showInRooms != false && isAdminBadgeEligible(occupantRole)) {
          AdminBadge(
            role = occupantRole,
            badgeConfig = adminBadgeConfig,
            size = 16.dp,
            modifier = Modifier
              .align(Alignment.TopEnd)
              .zIndex(5f)
          )
        }

        // Mute / Unmute Mic Badge
        val micBadgeSize = if (compactMode) 14.dp else 18.dp
        Surface(
          shape = CircleShape,
          color = if (isMuted) LivoRose else SpeakingGreen,
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .size(micBadgeSize)
            .zIndex(5f)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
              contentDescription = if (isMuted) "Muted" else "Mic Active",
              tint = Color.White,
              modifier = Modifier.size(if (compactMode) 9.dp else 11.dp)
            )
          }
        }

        if (activeReaction != null && activeReaction.userId == seat.userId) {
          LargeAnimatedEmojiReactionView(
            event = activeReaction,
            size = seatDpSize * 1.25f,
            modifier = Modifier
              .align(Alignment.Center)
              .zIndex(3f)
              .testTag("seat_emoji_reaction_${seat.seatIndex}")
          )
        }
      } else {
        // Empty Seat
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(seatDpSize)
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
            modifier = Modifier.size(if (compactMode) 15.dp else 19.dp)
          )
        }
      }

      // Seat Index Tag
      val idxBadgeSize = if (compactMode) 13.dp else 16.dp
      Surface(
        shape = CircleShape,
        color = Color(0xCC0A0D1D),
        modifier = Modifier
          .align(Alignment.TopStart)
          .size(idxBadgeSize)
          .zIndex(5f)
      ) {
        Box(contentAlignment = Alignment.Center) {
          Text(
            text = "${seat.seatIndex + 1}",
            color = Color.White,
            fontSize = if (compactMode) 7.sp else 8.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(if (compactMode) 2.dp else 4.dp))
    if (seat.userId != null) {
      if (resolvedName.isNotBlank()) {
        Text(
          text = resolvedName,
          color = vipNameColor(vipLevel, Color.White),
          fontSize = if (compactMode) 9.5.sp else 11.5.sp,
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
      Spacer(modifier = Modifier.height(1.dp))
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color(0x990A0D1D),
        border = BorderStroke(0.6.dp, if (seatPoints > 0L) LivoGold.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.22f)),
        modifier = Modifier.testTag("room_seat_points_${seat.seatIndex}")
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(2.dp),
          modifier = Modifier.padding(horizontal = if (compactMode) 4.dp else 6.dp, vertical = 1.dp)
        ) {
          Icon(
            imageVector = Icons.Default.WorkspacePremium,
            contentDescription = null,
            tint = if (seatPoints > 0L) LivoGold else Color(0xFF94A3B8),
            modifier = Modifier.size(if (compactMode) 8.dp else 9.5.dp)
          )
          Text(
            text = formatRoomSeatPoints(seatPoints),
            color = if (seatPoints > 0L) LivoGoldLight else Color(0xFFCBD5E1),
            fontSize = if (compactMode) 7.5.sp else 8.5.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
          )
        }
      }
    } else {
      Text(
        text = if (seat.isLocked) "Locked" else "${seat.seatIndex + 1}",
        color = if (seat.isLocked) LivoRose else Color(0xFFA0AEC0),
        fontSize = if (compactMode) 8.5.sp else 10.sp,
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
  onKickUser: (String) -> Unit,
  onClearSeatPoints: ((String) -> Unit)? = null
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

  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = themeState.elevatedCardColor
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
          color = primaryText,
          fontWeight = FontWeight.Bold,
          fontSize = 17.sp
        )
        if (isOccupied) {
          Spacer(modifier = Modifier.height(4.dp))
          com.example.ui.components.AnimatedUserIdBanner(
            userId = seat.userId,
            fallbackNumericId = seat.userLivoId,
            bannerWidth = 176.dp,
            minFontSizeSp = 6f,
            maxFontSizeSp = 18f,
            testTagValue = "seat_action_user_id_banner"
          )
        }
        Spacer(modifier = Modifier.height(6.dp))
      }

      if (isOccupied) {
        val targetId = seat.userId!!
        item {
          SheetActionButton("1. View Profile", Icons.Default.Person, LivoCyanLight) {
            onDismiss()
            onViewProfile(targetId)
          }
        }
        item {
          SheetActionButton("2. Send Gift", Icons.Default.CardGiftcard, LivoRose) {
            onDismiss()
            onSendGiftToUser(targetId)
          }
        }
        val canClearPoints = isOwner || RoomPermission.MUTE_USERS in permissions || RoomPermission.KICK_USER in permissions
        if (canClearPoints && onClearSeatPoints != null) {
          item {
            SheetActionButton("3. Clear Seat Points", Icons.Default.RestartAlt, LivoGold) {
              onClearSeatPoints(targetId)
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
        // Lock / Unlock empty seat only (occupied seat DP tap remains strictly 2 options)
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
  val themeState = LocalLivoThemeState.current
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = themeState.cardColor,
    border = BorderStroke(0.6.dp, themeState.borderColor),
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
      Text(text = label, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
  }
}

fun formatRoomSeatPoints(points: Long): String {
  val safe = points.coerceAtLeast(0L)
  return when {
    safe >= 1_000_000L -> {
      val m = safe / 1_000_000.0
      if (m % 1.0 == 0.0) "${m.toLong()}m" else String.format(java.util.Locale.US, "%.1fm", m).removeSuffix(".0m") + if (String.format(java.util.Locale.US, "%.1f", m).endsWith(".0")) "m" else ""
    }
    safe >= 10_000L -> {
      val k = safe / 1_000.0
      if (k % 1.0 == 0.0) "${k.toLong()}k" else String.format(java.util.Locale.US, "%.1fk", k).replace(".0k", "k")
    }
    else -> safe.toString()
  }
}
