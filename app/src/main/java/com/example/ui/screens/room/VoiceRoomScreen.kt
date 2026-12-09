package com.example.ui.screens.room

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.components.CpLevelUpOverlay
import com.example.ui.components.VipEntryBannerOverlay
import com.example.ui.theme.DarkBackground
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class RoomModalSheet {
  NONE,
  AUDIO_SETTINGS,
  AUDIENCE_MEMBERS,
  GIFT_BACKPACK,
  GIFT_HISTORY,
  BACKPACK_ONLY,
  OWNER_SETTINGS,
  ADMIN_ROLES,
  ANNOUNCEMENTS,
  THEMES,
  STATISTICS,
  EVENTS,
  RANKINGS,
  CHAT_HISTORY,
  SAFETY_APPEALS,
  MORE_OPTIONS,
  ROOM_INFO,
  GAMES_CENTER
}

@Composable
fun VoiceRoomScreen(
  roomId: String,
  repository: LivoRepository,
  onLeaveRoom: () -> Unit,
  onOpenWallet: () -> Unit,
  onOpenUserProfile: (UserEntity) -> Unit
) {
  val context = LocalContext.current
  val clipboardManager = LocalClipboardManager.current
  val scope = rememberCoroutineScope()

  val currentUser by repository.currentUser.collectAsState()
  val observedRoom by repository.observeRoomById(roomId).collectAsState(initial = null)
  val currentRoomFromState by repository.currentRoom.collectAsState()
  val currentRoom = observedRoom ?: currentRoomFromState

  val seats by repository.observeSeatsForRoom(roomId).collectAsState(initial = emptyList())
  val messages by repository.observeMessagesForRoom(roomId).collectAsState(initial = emptyList())
  val pinnedMessages by repository.roomEngine.observePinnedMessages(roomId).collectAsState(initial = emptyList())
  val participants by repository.observeConnectedParticipants(roomId).collectAsState(initial = emptyList())
  val staffList by repository.roomEngine.observeRoomMemberPermissions(roomId).collectAsState(initial = emptyList())
  val announcements by repository.roomEngine.observeAnnouncements(roomId).collectAsState(initial = emptyList())
  val roomEvents by repository.roomEngine.observeRoomEvents(roomId).collectAsState(initial = emptyList())
  val bans by repository.roomEngine.observeRoomBans(roomId).collectAsState(initial = emptyList())
  val joinRequests by repository.roomEngine.observeJoinRequests(roomId).collectAsState(initial = emptyList())
  val seatRequests by repository.roomEngine.observePendingSeatRequests(roomId).collectAsState(initial = emptyList())
  val auditLogs by repository.roomEngine.observeRoomAuditLogs(roomId).collectAsState(initial = emptyList())
  val appeals by repository.roomEngine.observeAppealsForRoom(roomId).collectAsState(initial = emptyList())
  val giftHistory by repository.roomEngine.observeRoomGiftHistory(roomId).collectAsState(initial = emptyList())
  val allUsers by repository.observeAllUsers().collectAsState(initial = emptyList())

  val userId = currentUser?.id.orEmpty()
  val wallet by repository.observeWallet(userId).collectAsState(initial = null)
  val inventory by repository.observeUserInventory(userId).collectAsState(initial = emptyList())
  val pendingInvite by repository.roomEngine.observePendingInvitationForUser(roomId, userId).collectAsState(initial = null)

  // Voice Engine states (Double Mute: Mic + Independent Speaker Mute)
  val isMuted by repository.voiceEngine.isMuted.collectAsState()
  val isSpeakerMuted by repository.voiceEngine.isSpeakerMuted.collectAsState()
  val speakingLevel by repository.voiceEngine.speakingLevel.collectAsState()
  val voiceState by repository.voiceEngine.connectionState.collectAsState()
  val audioConfig by repository.voiceEngine.audioConfig.collectAsState()

  // Manager Decor, Sound Waves, Badges & Custom Emojis
  val allFrames by repository.managerAssets.observeEnabledFrames().collectAsState(initial = emptyList())
  val allBubbles by repository.managerAssets.observeEnabledBubbles().collectAsState(initial = emptyList())
  val allSoundWaves by repository.managerAssets.observeEnabledSoundWaves().collectAsState(initial = emptyList())
  val allBadges by repository.managerAssets.observeEnabledBadges().collectAsState(initial = emptyList())
  val allEquippedDecor by repository.managerAssets.observeAllEquippedDecorations().collectAsState(initial = emptyList())
  val allBadgeAssigns by repository.managerAssets.observeAllBadgeAssignments().collectAsState(initial = emptyList())
  val customEmojis by repository.managerAssets.observeEnabledCustomEmojis().collectAsState(initial = emptyList())

  val framesById = remember(allFrames) { allFrames.associateBy { it.frameId } }
  val bubblesByUser = remember(allBubbles, allEquippedDecor) {
    val mapById = allBubbles.associateBy { it.bubbleId }
    allEquippedDecor.filter { it.assetType == "BUBBLE" && it.isEquipped }
      .mapNotNull { dec -> mapById[dec.assetId]?.let { dec.userId to it } }
      .toMap()
  }
  val wavesByUser = remember(allSoundWaves, allEquippedDecor) {
    val mapById = allSoundWaves.associateBy { it.waveId }
    allEquippedDecor.filter { it.assetType == "SOUND_WAVE" && it.isEquipped }
      .mapNotNull { dec -> mapById[dec.assetId]?.let { dec.userId to it } }
      .toMap()
  }
  val badgesByUser = remember(allBadges, allBadgeAssigns) {
    val mapById = allBadges.associateBy { it.badgeId }
    val now = System.currentTimeMillis()
    allBadgeAssigns.filter { it.isEquipped && (it.expiresAt <= 0L || it.expiresAt > now) }
      .groupBy { it.userId }
      .mapValues { (_, list) -> list.mapNotNull { mapById[it.badgeId] } }
  }

  // Security / Access Gate state
  var entryCheck by remember(roomId) { mutableStateOf<RoomEntryCheckResult?>(null) }
  var hasJoinedRoom by remember(roomId) { mutableStateOf(false) }

  // UI modal states
  var activeSheet by remember { mutableStateOf(RoomModalSheet.NONE) }
  var selectedSeat by remember { mutableStateOf<RoomSeatEntity?>(null) }
  var selectedMessageMenu by remember { mutableStateOf<RoomMessageEntity?>(null) }
  var giftRecipientId by remember { mutableStateOf<String?>(null) }
  var replyTarget by remember { mutableStateOf<RoomMessageEntity?>(null) }
  var messageInput by remember { mutableStateOf("") }
  var latestGiftBanner by remember { mutableStateOf<String?>(null) }
  val chatListState = rememberLazyListState()

  // Compute RBAC role & permissions cleanly
  val isOwner = currentRoom?.ownerId == userId
  val isPlatformAdmin = currentUser?.role == UserRole.OFFICIAL || currentUser?.role == UserRole.SUPER_ADMIN
  val staffRecord = staffList.find { it.userId == userId }
  val myPermissions: Set<RoomPermission> = remember(isOwner, isPlatformAdmin, staffRecord) {
    if (isOwner || isPlatformAdmin || staffRecord?.roomRole == RoomRoleType.SUPER_ADMIN.name) {
      RoomPermission.entries.toSet()
    } else if (staffRecord != null) {
      staffRecord.permissionsCsv.split(",").mapNotNull { token ->
        runCatching { RoomPermission.valueOf(token.trim()) }.getOrNull()
      }.toSet()
    } else {
      emptySet()
    }
  }
  val staffByUser = remember(staffList) { staffList.associateBy { it.userId } }
  val usersById = remember(allUsers) { allUsers.associateBy { it.id } }
  val userLevelsById = remember(allUsers) { allUsers.associate { it.id to it.level } }

  val allUserVips by repository.vip.observeAllUserVips().collectAsState(initial = emptyList())
  val allCpProfiles by repository.cp.observeAllCpProfiles().collectAsState(initial = emptyList())
  val myVip by repository.vip.observeUserVip(userId).collectAsState(initial = null)
  val vipLevelsById = remember(allUserVips) {
    val now = System.currentTimeMillis()
    allUserVips.filter { it.status == "ACTIVE" && it.expiresAt > now }.associate { it.userId to it.vipLevel }
  }
  val cpLevelsById = remember(allCpProfiles) {
    allCpProfiles.associate { it.userId to it.cpLevel }
  }
  var showEntryBanner by remember(roomId) { mutableStateOf(false) }
  val cpLevelUpEvent by repository.cp.levelUpEvents.collectAsState(initial = null)
  var dismissedLevelUp by remember { mutableStateOf<CpLevelUpEvent?>(null) }
  var activeGiftAnimation by remember(roomId) { mutableStateOf<RoomGiftAnimationEvent?>(null) }

  LaunchedEffect(roomId) {
    repository.giftEngine.roomGiftAnimations.collect { evt ->
      if (evt.roomId == roomId) {
        activeGiftAnimation = evt
      }
    }
  }

  LaunchedEffect(hasJoinedRoom, myVip) {
    if (hasJoinedRoom) {
      val vipLvl = myVip?.let { if (it.status == "ACTIVE" && it.expiresAt > System.currentTimeMillis()) it.vipLevel else 0 } ?: 0
      if (vipLvl > 0 && (myVip?.showEntryAnimation != false)) {
        showEntryBanner = true
      }
    }
  }

  // Evaluate access & join
  suspend fun attemptJoin() {
    val check = repository.roomEngine.checkRoomEntryAccess(roomId)
    entryCheck = check
    if (check.allowed) {
      val joined = repository.joinRoom(roomId)
      if (!joined) {
        Toast.makeText(context, "Room is closed or unavailable", Toast.LENGTH_SHORT).show()
        onLeaveRoom()
      } else {
        hasJoinedRoom = true
      }
    }
  }

  LaunchedEffect(roomId, userId) {
    if (userId.isNotBlank()) {
      if (repository.currentRoom.value?.id == roomId) {
        hasJoinedRoom = true
        entryCheck = RoomEntryCheckResult(true, "Already joined")
      } else {
        attemptJoin()
      }
    }
  }

  // Sync microphone status + RMS speaking wave to current user's seat
  LaunchedEffect(roomId, hasJoinedRoom, isMuted, speakingLevel) {
    if (hasJoinedRoom) {
      repository.roomEngine.syncCurrentUserMicState(roomId, isMuted, speakingLevel)
    }
  }

  // Auto-scroll chat & dismiss floating gift banner
  LaunchedEffect(messages.size) {
    if (messages.isNotEmpty()) {
      chatListState.animateScrollToItem(messages.size - 1)
    }
  }
  LaunchedEffect(latestGiftBanner) {
    if (latestGiftBanner != null) {
      delay(4200)
      latestGiftBanner = null
    }
  }

  // System Back minimizes the room so background voice + Floating Mini-Player remain active
  BackHandler {
    onLeaveRoom()
  }

  val micPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    if (granted) {
      repository.voiceEngine.setMuted(false)
    } else {
      Toast.makeText(context, "Microphone permission required to speak", Toast.LENGTH_SHORT).show()
    }
  }

  val avatarPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    val r = currentRoom ?: return@rememberLauncherForActivityResult
    if (uri != null) {
      scope.launch {
        repository.roomEngine.updateRoomCustomization(roomId = r.id, coverUrl = uri.toString())
        Toast.makeText(context, "Room avatar updated", Toast.LENGTH_SHORT).show()
      }
    }
  }

  val wallpaperPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    val r = currentRoom ?: return@rememberLauncherForActivityResult
    if (uri != null) {
      scope.launch {
        repository.roomEngine.updateRoomCustomization(
          roomId = r.id,
          backgroundUrl = uri.toString(),
          themeId = RoomThemePreset.CUSTOM.id
        )
        Toast.makeText(context, "Custom wallpaper updated", Toast.LENGTH_SHORT).show()
      }
    }
  }

  fun handleToggleMic() {
    val seat = seats.find { it.userId == userId }
    if (seat != null && seat.isHostOrModMuted && !isOwner && RoomPermission.MUTE_USERS !in myPermissions) {
      Toast.makeText(context, "Your microphone is muted by room staff", Toast.LENGTH_SHORT).show()
      return
    }
    val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    if (!hasPerm) {
      micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    } else {
      repository.voiceEngine.setMuted(!isMuted)
    }
  }

  // Private / Password / Restricted Gate before entering room
  val gate = entryCheck
  if (!hasJoinedRoom && gate != null && !gate.allowed) {
    RoomEntryGateScreen(
      roomTitle = currentRoom?.title.orEmpty(),
      roomNumber = currentRoom?.roomNumber ?: 0L,
      entryResult = gate,
      onVerifyPassword = { raw ->
        scope.launch {
          val res = repository.roomEngine.verifyRoomPassword(roomId, raw)
          if (res.isSuccess) {
            attemptJoin()
          } else {
            Toast.makeText(context, res.exceptionOrNull()?.message ?: "Wrong password", Toast.LENGTH_SHORT).show()
          }
        }
      },
      onRequestApproval = { msg ->
        scope.launch {
          repository.roomEngine.submitJoinRequest(roomId, msg)
          entryCheck = repository.roomEngine.checkRoomEntryAccess(roomId)
        }
      },
      onSubmitAppeal = { reason ->
        scope.launch {
          repository.roomEngine.submitRoomAppeal(roomId, "ROOM_ENTRY", reason)
          Toast.makeText(context, "Appeal sent to room owner", Toast.LENGTH_SHORT).show()
        }
      },
      onBack = onLeaveRoom
    )
    return
  }

  val canEditSettings = isOwner || isPlatformAdmin || (staffRecord?.roomRole in listOf(RoomRoleType.SUPER_ADMIN.name, RoomRoleType.ADMIN.name))
  val canManageNotices = isOwner || RoomPermission.MANAGE_ANNOUNCEMENTS in myPermissions
  val canManageChat = isOwner || RoomPermission.RESTRICT_CHAT in myPermissions
  val isChatBanned = bans.any { it.userId == userId && it.restrictionType == "CHAT_MUTED" }
  val canUserChat = when {
    canManageChat -> true
    isChatBanned -> false
    currentRoom?.isChatEnabled == false -> false
    currentRoom?.chatRestriction == "SEATED_ONLY" -> seats.any { it.userId == userId }
    else -> true
  }
  val chatHint = when {
    isChatBanned -> "You are muted in chat"
    currentRoom?.isChatEnabled == false -> "Chat disabled by host"
    currentRoom?.chatRestriction == "SEATED_ONLY" -> "Seated speakers only"
    else -> null
  }

  Box(modifier = Modifier.fillMaxSize().background(DarkBackground)) {
    RoomThemeBackground(room = currentRoom)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val maxContentWidth = if (maxWidth > 720.dp) 680.dp else maxWidth
      Column(
        modifier = Modifier
          .widthIn(max = maxContentWidth)
          .fillMaxHeight()
          .align(Alignment.Center)
      ) {
        RoomTopHeader(
          room = currentRoom,
          voiceState = voiceState,
          hasUnreadAnnouncement = announcements.isNotEmpty() || !currentRoom?.announcement.isNullOrBlank(),
          canEditSettings = canEditSettings,
          onBackClick = {
            // Minimize room: stays active in VoiceRoomForegroundService + Floating Mini-Player
            onLeaveRoom()
          },
          onLeaveRoomPermanently = {
            repository.leaveCurrentRoom()
            onLeaveRoom()
          },
          onOpenAudience = { activeSheet = RoomModalSheet.AUDIENCE_MEMBERS },
          onOpenAudioSettings = { activeSheet = RoomModalSheet.AUDIO_SETTINGS },
          onOpenRoomSettings = { activeSheet = RoomModalSheet.OWNER_SETTINGS },
          onOpenMoreOptions = { activeSheet = RoomModalSheet.MORE_OPTIONS },
          onReconnectVoice = { repository.voiceEngine.reconnectVoice(roomId) }
        )

        RoomAnnouncementAndInviteBanners(
          room = currentRoom,
          pinnedAnnouncement = announcements.firstOrNull { it.isPinned },
          pinnedChatMessage = pinnedMessages.firstOrNull(),
          pendingInvitation = pendingInvite,
          pendingRequestsCount = seatRequests.size + joinRequests.count { it.status == "PENDING" },
          canManageRequests = isOwner || RoomPermission.INVITE_USERS in myPermissions || RoomPermission.MANAGE_AUDIENCE in myPermissions,
          onClickAnnouncement = { activeSheet = RoomModalSheet.ANNOUNCEMENTS },
          onClickPinnedMessage = { activeSheet = RoomModalSheet.CHAT_HISTORY },
          onAcceptInvitation = { invId ->
            scope.launch {
              val res = repository.roomEngine.respondToSeatInvitation(invId, true)
              Toast.makeText(context, res.fold({ it }, { it.message ?: "Failed" }), Toast.LENGTH_SHORT).show()
            }
          },
          onRejectInvitation = { invId ->
            scope.launch { repository.roomEngine.respondToSeatInvitation(invId, false) }
          },
          onOpenRequestsSheet = { activeSheet = RoomModalSheet.AUDIENCE_MEMBERS }
        )

        RoomGiftAnimationBanner(bannerText = latestGiftBanner)

        val activeMyVipLevel = myVip?.let {
          if (it.status == "ACTIVE" && it.expiresAt > System.currentTimeMillis()) it.vipLevel else 0
        } ?: 0
        if (activeMyVipLevel > 0) {
          VipEntryBannerOverlay(
            nickname = currentUser?.nickname ?: "VIP Guest",
            vipLevel = activeMyVipLevel,
            avatarUrl = currentUser?.avatarUrl.orEmpty(),
            visible = showEntryBanner,
            onFinished = { showEntryBanner = false }
          )
        }

        RoomSeatsSection(
          room = currentRoom,
          seats = seats,
          roomPermissionsByUser = staffByUser,
          usersById = usersById,
          userLevelsById = userLevelsById,
          vipLevelsById = vipLevelsById,
          cpLevelsById = cpLevelsById,
          soundWavesByUser = wavesByUser,
          customFramesById = framesById,
          badgesByUser = badgesByUser,
          currentUserId = userId,
          speakingLevel = speakingLevel,
          isCurrentUserMuted = isMuted,
          onSeatClick = { selectedSeat = it }
        )

        RoomChatStream(
          messages = messages,
          listState = chatListState,
          vipLevelsById = vipLevelsById,
          cpLevelsById = cpLevelsById,
          usersById = usersById,
          bubblesByUser = bubblesByUser,
          badgesByUser = badgesByUser,
          modifier = Modifier.weight(1f),
          onMessageClick = { selectedMessageMenu = it },
          onSenderClick = { senderId ->
            scope.launch {
              repository.getUserById(senderId)?.let(onOpenUserProfile)
            }
          },
          onMentionClick = { handle ->
            val target = allUsers.firstOrNull {
              it.nickname.replace(" ", "").equals(handle, ignoreCase = true) ||
                it.nickname.equals(handle, ignoreCase = true)
            }
            if (target != null) onOpenUserProfile(target)
          }
        )

        RoomBottomControlBar(
          messageInput = messageInput,
          onMessageInputChange = { messageInput = it },
          replyTarget = replyTarget,
          onClearReply = { replyTarget = null },
          audienceForMention = participants.filter { it.userId != userId },
          isMuted = isMuted,
          isSpeakerMuted = isSpeakerMuted,
          canChat = canUserChat,
          chatDisabledHint = chatHint,
          customEmojis = customEmojis,
          userVipLevel = activeMyVipLevel,
          onToggleMic = { handleToggleMic() },
          onToggleSpeakerMute = { repository.voiceEngine.toggleSpeakerMute() },
          onSendMessage = {
            val text = messageInput
            val replyId = replyTarget?.id
            scope.launch {
              val mentionedTarget = Regex("@([A-Za-z0-9_ ]+)").find(text)?.groupValues?.getOrNull(1)?.trim()
                ?.let { mName ->
                  allUsers.firstOrNull { u -> mName.startsWith(u.nickname, ignoreCase = true) }
                }
              val res = repository.roomEngine.sendRoomChatMessage(
                roomId = roomId,
                content = text,
                replyToMessageId = replyId,
                mentionedUserId = mentionedTarget?.id
              )
              if (res.isSuccess) {
                if (mentionedTarget != null) {
                  repository.coupleAndMentions.recordMention(roomId, mentionedTarget, text)
                }
                messageInput = ""
                replyTarget = null
              } else {
                Toast.makeText(context, res.exceptionOrNull()?.message ?: "Cannot send message", Toast.LENGTH_SHORT).show()
              }
            }
          },
          onSendEmojiOrSticker = { emoji, isSticker, stickerCode ->
            scope.launch {
              val res = repository.roomEngine.sendRoomChatMessage(
                roomId = roomId,
                content = emoji,
                messageType = if (isSticker) "STICKER" else "EMOJI",
                stickerCode = stickerCode
              )
              if (res.isFailure) {
                Toast.makeText(context, res.exceptionOrNull()?.message ?: "Chat restricted", Toast.LENGTH_SHORT).show()
              }
            }
          },
          onSelectCustomEmoji = { ce ->
            scope.launch {
              if (ce.accessType == "VIP" && activeMyVipLevel < ce.minVipLevel.coerceAtLeast(1)) {
                Toast.makeText(context, "Requires VIP ${ce.minVipLevel.coerceAtLeast(1)}", Toast.LENGTH_SHORT).show()
                return@launch
              }
              val res = repository.roomEngine.sendRoomChatMessage(
                roomId = roomId,
                content = "${ce.fallbackUnicode} ${ce.name}",
                messageType = "EMOJI",
                stickerCode = ce.emojiId
              )
              if (res.isFailure) {
                Toast.makeText(context, res.exceptionOrNull()?.message ?: "Chat restricted", Toast.LENGTH_SHORT).show()
              }
            }
          },
          onOpenGiftSheet = {
            giftRecipientId = currentRoom?.ownerId
            activeSheet = RoomModalSheet.GIFT_BACKPACK
          },
          onOpenGamesSheet = { activeSheet = RoomModalSheet.GAMES_CENTER },
          onOpenMoreOptions = { activeSheet = RoomModalSheet.MORE_OPTIONS }
        )
      }
    }
  }

  // Seat Action & Moderation Sheet
  selectedSeat?.let { seat ->
    SeatActionAndModerationSheet(
      seat = seat,
      allSeats = seats,
      audienceMembers = participants,
      usersById = usersById,
      currentUserId = userId,
      isOwner = isOwner || isPlatformAdmin,
      permissions = myPermissions,
      onDismiss = { selectedSeat = null },
      onTakeSeat = { idx ->
        scope.launch {
          val res = repository.roomEngine.takeSeat(roomId, idx)
          if (res.isFailure) Toast.makeText(context, res.exceptionOrNull()?.message ?: "Seat unavailable", Toast.LENGTH_SHORT).show()
        }
      },
      onRequestSeat = { idx ->
        scope.launch {
          val res = repository.roomEngine.requestSeat(roomId, idx)
          Toast.makeText(context, res.fold({ "Seat request sent" }, { it.message ?: "Failed" }), Toast.LENGTH_SHORT).show()
        }
      },
      onLeaveSeat = { idx -> scope.launch { repository.roomEngine.leaveSeat(roomId, idx) } },
      onInviteUserToSeat = { targetUid, idx ->
        scope.launch {
          val res = repository.roomEngine.inviteUserToSeat(roomId, targetUid, idx)
          Toast.makeText(context, res.fold({ "Seat invitation sent" }, { it.message ?: "Failed" }), Toast.LENGTH_SHORT).show()
        }
      },
      onRemoveFromSeat = { idx -> scope.launch { repository.roomEngine.removeUserFromSeat(roomId, idx) } },
      onSetSeatLocked = { idx, locked -> scope.launch { repository.roomEngine.setSeatLocked(roomId, idx, locked) } },
      onSetSeatMuted = { idx, muted -> scope.launch { repository.roomEngine.setSeatMuted(roomId, idx, muted) } },
      onTransferSeat = { from, to ->
        scope.launch {
          val res = repository.roomEngine.transferSeat(roomId, from, to)
          Toast.makeText(context, res.fold({ it }, { it.message ?: "Transfer failed" }), Toast.LENGTH_SHORT).show()
        }
      },
      onReturnUserToSeat = { uid ->
        scope.launch {
          val res = repository.roomEngine.returnUserToSeat(roomId, uid)
          Toast.makeText(context, res.fold({ it }, { it.message ?: "Failed" }), Toast.LENGTH_SHORT).show()
        }
      },
      onViewProfile = { uid -> scope.launch { repository.getUserById(uid)?.let(onOpenUserProfile) } },
      onSendGiftToUser = { uid ->
        giftRecipientId = uid
        activeSheet = RoomModalSheet.GIFT_BACKPACK
      },
      onKickUser = { uid ->
        scope.launch {
          repository.roomEngine.restrictUserInRoom(roomId, uid, "KICKED", "Removed from voice seat")
        }
      }
    )
  }

  // Chat Message Options Sheet
  selectedMessageMenu?.let { msg ->
    ChatMessageOptionsSheet(
      message = msg,
      currentUserId = userId,
      canDeleteOthers = isOwner || RoomPermission.DELETE_MESSAGES in myPermissions,
      canPin = canManageChat || canManageNotices,
      onDismiss = { selectedMessageMenu = null },
      onReply = { replyTarget = it },
      onMention = { name -> messageInput = "$messageInput@$name " },
      onCopy = {
        clipboardManager.setText(AnnotatedString(it))
        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
      },
      onDelete = { id -> scope.launch { repository.roomEngine.deleteRoomMessage(roomId, id) } },
      onTogglePin = { id -> scope.launch { repository.roomEngine.togglePinRoomMessage(roomId, id) } },
      onReportMessage = { m ->
        scope.launch {
          repository.report("MESSAGE", m.id, m.senderName, "Inappropriate room message", m.content)
          Toast.makeText(context, "Message reported", Toast.LENGTH_SHORT).show()
        }
      }
    )
  }

  // Active Bottom Sheet / Dialog Dispatcher
  val room = currentRoom ?: return
  when (activeSheet) {
    RoomModalSheet.AUDIO_SETTINGS -> RoomAudioSettingsSheet(
      config = audioConfig,
      inputDevices = repository.voiceEngine.getAvailableInputDevices(),
      outputDevices = repository.voiceEngine.getAvailableOutputDevices(),
      onUpdateConfig = { cfg -> scope.launch { repository.roomEngine.saveAudioSettings(cfg) } },
      onReconnectAudio = { repository.voiceEngine.reconnectVoice(roomId) },
      onDismiss = { activeSheet = RoomModalSheet.NONE }
    )
    RoomModalSheet.AUDIENCE_MEMBERS -> RoomAudienceAndMembersSheet(
      room = room,
      participants = participants,
      seats = seats,
      bans = bans,
      joinRequests = joinRequests,
      seatRequests = seatRequests,
      auditLogs = auditLogs,
      allUsersById = usersById,
      currentUserId = userId,
      isOwner = isOwner || isPlatformAdmin,
      permissions = myPermissions,
      repository = repository,
      onOpenProfile = { u ->
        activeSheet = RoomModalSheet.NONE
        onOpenUserProfile(u)
      },
      onDismiss = { activeSheet = RoomModalSheet.NONE }
    )
    RoomModalSheet.GIFT_BACKPACK, RoomModalSheet.GIFT_HISTORY, RoomModalSheet.BACKPACK_ONLY -> RoomGiftAndBackpackSheet(
      room = room,
      seats = seats,
      initialRecipientId = giftRecipientId,
      initialTab = when (activeSheet) {
        RoomModalSheet.BACKPACK_ONLY -> 2
        RoomModalSheet.GIFT_HISTORY -> 3
        else -> 0
      },
      walletBalance = wallet?.balance ?: 0L,
      inventoryItems = inventory,
      giftHistory = giftHistory,
      repository = repository,
      onOpenWallet = {
        activeSheet = RoomModalSheet.NONE
        onOpenWallet()
      },
      onGiftSentSuccess = { banner -> latestGiftBanner = banner },
      onDismiss = { activeSheet = RoomModalSheet.NONE }
    )
    RoomModalSheet.OWNER_SETTINGS -> RoomOwnerControlPanelSheet(
      room = room,
      isOwner = isOwner || isPlatformAdmin,
      repository = repository,
      onPickRoomAvatar = {
        avatarPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
      },
      onPickRoomWallpaper = {
        wallpaperPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
      },
      onOpenAnnouncements = { activeSheet = RoomModalSheet.ANNOUNCEMENTS },
      onOpenThemes = { activeSheet = RoomModalSheet.THEMES },
      onOpenStaffRoles = { activeSheet = RoomModalSheet.ADMIN_ROLES },
      onOpenStatistics = { activeSheet = RoomModalSheet.STATISTICS },
      onRoomClosedOrDeleted = { onLeaveRoom() },
      onDismiss = { activeSheet = RoomModalSheet.NONE }
    )
    RoomModalSheet.ADMIN_ROLES -> RoomAdminRolesSheet(
      room = room,
      staffMembers = staffList,
      participants = participants,
      repository = repository,
      onDismiss = { activeSheet = RoomModalSheet.NONE }
    )
    RoomModalSheet.ANNOUNCEMENTS -> RoomAnnouncementsSheet(
      room = room,
      announcements = announcements,
      canManage = canManageNotices,
      repository = repository,
      onDismiss = { activeSheet = RoomModalSheet.NONE }
    )
    RoomModalSheet.THEMES -> RoomThemesSheet(
      room = room,
      repository = repository,
      onPickCustomWallpaper = {
        wallpaperPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
      },
      onDismiss = { activeSheet = RoomModalSheet.NONE }
    )
    RoomModalSheet.STATISTICS -> RoomStatisticsSheet(
      room = room,
      repository = repository,
      onDismiss = { activeSheet = RoomModalSheet.NONE }
    )
    RoomModalSheet.EVENTS -> RoomEventsSheet(
      room = room,
      events = roomEvents,
      canManage = canManageNotices,
      repository = repository,
      onDismiss = { activeSheet = RoomModalSheet.NONE }
    )
    RoomModalSheet.RANKINGS -> RoomRankingsSheet(
      repository = repository,
      onDismiss = { activeSheet = RoomModalSheet.NONE }
    )
    RoomModalSheet.CHAT_HISTORY -> RoomChatHistorySheet(
      room = room,
      messages = messages,
      pinnedMessages = pinnedMessages,
      canManageChat = canManageChat,
      onUpdateChatControls = { enabled, slowSec, mode ->
        scope.launch { repository.roomEngine.updateChatControls(roomId, enabled, slowSec, mode) }
      },
      onUnpin = { msgId -> scope.launch { repository.roomEngine.togglePinRoomMessage(roomId, msgId) } },
      onDismiss = { activeSheet = RoomModalSheet.NONE }
    )
    RoomModalSheet.SAFETY_APPEALS -> RoomSafetyAndAppealsSheet(
      room = room,
      appeals = appeals,
      canReviewAppeals = isOwner || RoomPermission.KICK_USER in myPermissions,
      repository = repository,
      onDismiss = { activeSheet = RoomModalSheet.NONE }
    )
    RoomModalSheet.MORE_OPTIONS -> RoomMoreOptionsSheet(
      room = room,
      isOwner = isOwner || isPlatformAdmin,
      canEditSettings = canEditSettings,
      canManageNotices = canManageNotices,
      repository = repository,
      onSelectOption = { opt ->
        activeSheet = when (opt) {
          "INFO" -> RoomModalSheet.ROOM_INFO
          "MEMBERS" -> RoomModalSheet.AUDIENCE_MEMBERS
          "RANKINGS" -> RoomModalSheet.RANKINGS
          "GIFT_HISTORY" -> RoomModalSheet.GIFT_HISTORY
          "AUDIO" -> RoomModalSheet.AUDIO_SETTINGS
          "CHAT_HISTORY" -> RoomModalSheet.CHAT_HISTORY
          "EVENTS" -> RoomModalSheet.EVENTS
          "BACKPACK" -> RoomModalSheet.BACKPACK_ONLY
          "ANNOUNCEMENTS" -> RoomModalSheet.ANNOUNCEMENTS
          "THEMES" -> RoomModalSheet.THEMES
          "SETTINGS" -> RoomModalSheet.OWNER_SETTINGS
          "ROLES" -> RoomModalSheet.ADMIN_ROLES
          "STATS" -> RoomModalSheet.STATISTICS
          "SAFETY" -> RoomModalSheet.SAFETY_APPEALS
          else -> RoomModalSheet.NONE
        }
      },
      onDismiss = { activeSheet = RoomModalSheet.NONE }
    )
    RoomModalSheet.ROOM_INFO -> RoomInfoDialog(
      room = room,
      onShareRoom = {
        val text = repository.roomEngine.buildShareRoomPayload(room)
        val intent = Intent(Intent.ACTION_SEND).apply {
          type = "text/plain"
          putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching { context.startActivity(Intent.createChooser(intent, "Share Voice Room")) }
        activeSheet = RoomModalSheet.NONE
      },
      onDismiss = { activeSheet = RoomModalSheet.NONE }
    )
    RoomModalSheet.GAMES_CENTER -> RoomGamesSheet(
      room = room,
      currentUserId = userId,
      repository = repository,
      onDismiss = { activeSheet = RoomModalSheet.NONE }
    )
    RoomModalSheet.NONE -> Unit
  }

  RoomFullScreenGiftAnimationOverlay(
    event = activeGiftAnimation,
    onFinished = { activeGiftAnimation = null }
  )

  val activeLevelUp = cpLevelUpEvent?.takeIf { it != dismissedLevelUp }
  if (activeLevelUp != null) {
    CpLevelUpOverlay(
      event = activeLevelUp,
      onDismiss = { dismissedLevelUp = activeLevelUp }
    )
  }
}
