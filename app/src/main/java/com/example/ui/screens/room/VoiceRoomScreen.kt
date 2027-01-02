package com.example.ui.screens.room

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.audio.EffectAudioPlayerManager
import com.example.data.media.CloudinaryUploader
import com.example.data.model.*
import com.example.data.repository.EffectManagementRepository
import com.example.data.repository.LivoRepository
import com.example.data.repository.observeAdminBadgeConfig
import com.example.data.repository.observeAllFloatingScreens
import com.example.ui.components.CpLevelUpOverlay
import com.example.ui.components.EffectAudioSettingsDialog
import com.example.ui.components.EntryBannerOverlay
import com.example.ui.components.ImageCropDialog
import com.example.ui.components.RoomFullScreenEntryVideoOverlay
import com.example.ui.components.UserAvatar
import com.example.ui.components.VipEntryBannerOverlay
import com.example.ui.components.prewarmRoomEmojiAssets
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.LivoCyanLight
import com.example.ui.theme.LivoGold
import com.example.ui.theme.LivoRose
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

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
  GAMES_CENTER,
  MUSIC_PLAYER
}

private data class ActiveRoomEntryEffect(
  val userId: String,
  val userName: String,
  val avatarUrl: String,
  val effect: EntryEffectEntity
)

@Composable
fun VoiceRoomScreen(
  roomId: String,
  repository: LivoRepository,
  onLeaveRoom: () -> Unit,
  onOpenWallet: () -> Unit,
  onOpenUserProfile: (UserEntity) -> Unit,
  onOpenChat: (String) -> Unit = {}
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
  val sessionJoinedAtMillis by repository.currentRoomJoinedAtMillis.collectAsState()
  val sessionMessages = remember(messages, sessionJoinedAtMillis) {
    if (sessionJoinedAtMillis > 0L) messages.filter { it.timestamp >= sessionJoinedAtMillis } else messages
  }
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

  val seatPointsPrefs = remember(context, roomId) {
    context.getSharedPreferences("milo_seat_points_reset_$roomId", android.content.Context.MODE_PRIVATE)
  }
  var seatPointsResetVersion by remember(roomId) { mutableStateOf(0) }
  val seatPointsByUserId = remember(giftHistory, seatPointsPrefs, seatPointsResetVersion) {
    val totals = mutableMapOf<String, Long>()
    giftHistory.forEach { tx ->
      val uid = tx.receiverId
      if (uid.isNotBlank() && tx.totalCoins > 0L) {
        val resetAt = seatPointsPrefs.getLong(uid, 0L)
        if (tx.timestamp > resetAt) {
          totals[uid] = (totals[uid] ?: 0L) + tx.totalCoins
        }
      }
    }
    totals
  }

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

  // Manager Decor, Sound Waves, Badges, Custom Emojis & Entry Effects
  val allFrames by repository.managerAssets.observeEnabledFrames().collectAsState(initial = emptyList())
  val allBubbles by repository.managerAssets.observeEnabledBubbles().collectAsState(initial = emptyList())
  val allSoundWaves by repository.managerAssets.observeEnabledSoundWaves().collectAsState(initial = emptyList())
  val allBadges by repository.managerAssets.observeEnabledBadges().collectAsState(initial = emptyList())
  val allEntryEffects by repository.managerAssets.observeEnabledEntryEffects().collectAsState(initial = emptyList())
  val allEquippedDecor by repository.managerAssets.observeAllEquippedDecorations().collectAsState(initial = emptyList())
  val allBadgeAssigns by repository.managerAssets.observeAllBadgeAssignments().collectAsState(initial = emptyList())
  val customEmojis by repository.managerAssets.observeEnabledCustomEmojis().collectAsState(initial = emptyList())
  val allCustomEmojis by repository.managerAssets.observeAllCustomEmojis().collectAsState(initial = emptyList())
  val adminBadgeCfg by repository.managerAssets.observeAdminBadgeConfig().collectAsState(initial = AdminBadgeConfigEntity())
  val allFloatingScreens by repository.managerAssets.observeAllFloatingScreens().collectAsState(initial = emptyList())
  val allRoleAssets by repository.roleAssets.observeAllRoleAssets().collectAsState(initial = emptyList())
  val levelProgressByUserId by repository.charmWealthLevels.observeAllProgressMap().collectAsState(initial = emptyMap())
  val floatingScreensById = remember(allFloatingScreens) { allFloatingScreens.associateBy { it.screenId } }
  val customEmojisById = remember(allCustomEmojis) { allCustomEmojis.associateBy { it.emojiId } }
  val recentEmojiStats by remember(userId) {
    repository.emojiEngine.observeRecentEmojiStats(userId)
  }.collectAsState(initial = emptyList())
  val frequentEmojiStats by remember(userId) {
    repository.emojiEngine.observeFrequentEmojiStats(userId)
  }.collectAsState(initial = emptyList())
  val seatEmojiReactions by remember(roomId) {
    repository.emojiEngine.observeActiveSeatReactions(roomId)
  }.collectAsState(initial = emptyMap())
  val userEmojiReactions by remember(roomId) {
    repository.emojiEngine.observeActiveUserReactions(roomId)
  }.collectAsState(initial = emptyMap())
  val audienceEmojiReactions by remember(roomId) {
    repository.emojiEngine.observeActiveAudienceReactions(roomId)
  }.collectAsState(initial = emptyList())
  val seatedUserIds = remember(seats) { seats.mapNotNull { it.userId }.toSet() }
  val unseatedAudienceReactions = remember(audienceEmojiReactions, seatedUserIds) {
    audienceEmojiReactions.filter { it.userId !in seatedUserIds }
  }

  val framesById = remember(allFrames) { allFrames.associateBy { it.frameId } }
  val entryEffectsById = remember(allEntryEffects) { allEntryEffects.associateBy { it.effectId } }
  val bubblesByUser = remember(allBubbles, allRoleAssets, allEquippedDecor, allUsers) {
    val now = System.currentTimeMillis()
    val roleBubbleMap = allRoleAssets
      .filter { it.assetType == com.example.data.model.RoleAssetType.CHAT_BUBBLE && it.isEnabled }
      .associate { ra ->
        ra.assetId to ChatBubbleEntity(
          bubbleId = ra.assetId,
          name = ra.assetName,
          description = ra.description,
          mediaUrl = ra.imageUrl
        )
      }
    val mapById = roleBubbleMap + allBubbles.associateBy { it.bubbleId }
    val expiredByUser = allEquippedDecor
      .filter { it.assetType == "BUBBLE" && it.expiresAt in 1..now }
      .groupBy { it.userId }
      .mapValues { (_, list) -> list.map { it.assetId }.toSet() }
    val fromDecor = allEquippedDecor
      .filter { it.assetType == "BUBBLE" && it.isEquipped && (it.expiresAt <= 0L || it.expiresAt > now) }
      .mapNotNull { dec -> mapById[dec.assetId]?.let { dec.userId to it } }
      .toMap()
    val fromUserField = allUsers.mapNotNull { u ->
      val bid = u.chatBubbleId.takeIf { it.isNotBlank() } ?: return@mapNotNull null
      if (bid in expiredByUser[u.id].orEmpty()) return@mapNotNull null
      val resolved = mapById[bid] ?: com.example.ui.screens.vip.VipTierThemes.syntheticChatBubble(bid)
      resolved?.let { u.id to it }
    }.toMap()
    fromDecor + fromUserField
  }
  val myVipExtras by repository.vip.entitlements.observeExtras(userId)
    .collectAsState(initial = com.example.data.repository.UserVipExtras())
  val vipWavesByUser by produceState<Map<String, SoundWaveEntity>>(
    initialValue = remember(myVipExtras.equippedVoiceWaveId, userId) {
      val wId = myVipExtras.equippedVoiceWaveId
      if (wId.isNotBlank()) {
        com.example.ui.screens.vip.VipTierThemes.syntheticSoundWave(wId)?.let { mapOf(userId to it) }.orEmpty()
      } else emptyMap()
    },
    key1 = allUsers,
    key2 = myVipExtras.equippedVoiceWaveId
  ) {
    value = withContext(Dispatchers.IO) {
      allUsers.mapNotNull { u ->
        val wId = if (u.id == userId) {
          myVipExtras.equippedVoiceWaveId
        } else {
          repository.vip.entitlements.getExtras(u.id).equippedVoiceWaveId
        }
        if (wId.isBlank()) return@mapNotNull null
        com.example.ui.screens.vip.VipTierThemes.syntheticSoundWave(wId)?.let { u.id to it }
      }.toMap()
    }
  }
  val wavesByUser = remember(allSoundWaves, allEquippedDecor, vipWavesByUser) {
    val now = System.currentTimeMillis()
    val mapById = allSoundWaves.associateBy { it.waveId }
    val fromDecor = allEquippedDecor
      .filter { it.assetType == "SOUND_WAVE" && it.isEquipped && (it.expiresAt <= 0L || it.expiresAt > now) }
      .mapNotNull { dec -> mapById[dec.assetId]?.let { dec.userId to it } }
      .toMap()
    fromDecor + vipWavesByUser
  }
  val badgesByUser = remember(allBadges, allBadgeAssigns) {
    val mapById = allBadges.associateBy { it.badgeId }
    val now = System.currentTimeMillis()
    allBadgeAssigns.filter { it.isEquipped && (it.expiresAt <= 0L || it.expiresAt > now) }
      .groupBy { it.userId }
      .mapValues { (_, list) -> list.mapNotNull { mapById[it.badgeId] } }
  }

  // Security / Access Gate & Loading / Error states
  var entryCheck by remember(roomId) {
    mutableStateOf<RoomEntryCheckResult?>(
      if (repository.isUserAlreadyInActiveRoomSession(roomId)) RoomEntryCheckResult(true, "Already joined") else null
    )
  }
  var hasJoinedRoom by remember(roomId) {
    mutableStateOf(repository.isUserAlreadyInActiveRoomSession(roomId))
  }
  var isJoining by remember(roomId) { mutableStateOf(false) }
  var joinError by remember(roomId) { mutableStateOf<String?>(null) }
  var roomClosedByHostNotice by remember(roomId) { mutableStateOf(false) }
  var isClosingSelf by remember(roomId) { mutableStateOf(false) }

  // UI modal & dialog states
  var activeSheet by remember { mutableStateOf(RoomModalSheet.NONE) }
  var selectedSeat by remember { mutableStateOf<RoomSeatEntity?>(null) }
  var selectedMessageMenu by remember { mutableStateOf<RoomMessageEntity?>(null) }
  var giftRecipientId by remember { mutableStateOf<String?>(null) }
  var replyTarget by remember { mutableStateOf<RoomMessageEntity?>(null) }
  var messageInput by remember { mutableStateOf("") }
  var miniProfileUser by remember { mutableStateOf<UserEntity?>(null) }
  var latestGiftBanner by remember { mutableStateOf<String?>(null) }
  var showExitConfirmDialog by remember { mutableStateOf(false) }
  var showUnfollowConfirmDialog by remember { mutableStateOf(false) }
  var showGreedyCatOverlay by remember { mutableStateOf(false) }
  var activeGreedyCatSessionId by remember { mutableStateOf<String?>(null) }
  var activeArcadeGame by remember { mutableStateOf<com.example.data.arcade.ArcadeGameId?>(null) }
  var activeCentralGame by remember { mutableStateOf<com.example.data.arcade.LivoCentralGameId?>(null) }
  var showRocketDialog by remember { mutableStateOf(false) }
  var showTopRoomDialog by remember { mutableStateOf(false) }
  var showOnlineUsersDialog by remember { mutableStateOf(false) }
  var pendingGameCloseConfirm by remember { mutableStateOf<(() -> Unit)?>(null) }
  val rocketSettings by repository.rocketLaunch.settings.collectAsState()
  val rocketLevels by repository.rocketLaunch.levels.collectAsState()
  val rocketProgressMap by repository.rocketLaunch.roomProgressMap.collectAsState()
  val latestRocketLaunchEvent by repository.rocketLaunch.latestLaunchEvent.collectAsState()
  LaunchedEffect(userId) {
    if (userId.isNotBlank()) {
      repository.rocketLaunch.bindAndStartSync(userId)
    }
  }
  val roomRocketProgress = rocketProgressMap[roomId] ?: repository.rocketLaunch.progressForRoom(roomId)
  val currentRocketLvlCfg = remember(rocketLevels, roomRocketProgress.currentLevel) {
    rocketLevels.filter { it.enabled }.firstOrNull { it.level == roomRocketProgress.currentLevel }
      ?: rocketLevels.filter { it.enabled }.minByOrNull { it.level }
      ?: repository.rocketLaunch.levelConfig(roomRocketProgress.currentLevel)
  }
  val roomRocketRatio = if (currentRocketLvlCfg.requiredCoins > 0L) {
    (roomRocketProgress.currentCoins.toFloat() / currentRocketLvlCfg.requiredCoins.toFloat()).coerceIn(0f, 1f)
  } else 0f
  LaunchedEffect(roomId, roomRocketProgress.currentCoins, roomRocketProgress.currentLevel, roomRocketProgress.lastLaunchAt, rocketSettings.autoLaunchOnThreshold, rocketSettings.systemEnabled) {
    val activeRoom = currentRoom ?: return@LaunchedEffect
    if (rocketSettings.systemEnabled && rocketSettings.autoLaunchOnThreshold && roomRocketProgress.currentCoins >= currentRocketLvlCfg.requiredCoins) {
      val cooldownRemaining = (roomRocketProgress.lastLaunchAt + rocketSettings.launchCooldownSec * 1000L) - System.currentTimeMillis()
      if (cooldownRemaining > 0L) kotlinx.coroutines.delay(cooldownRemaining + 100L)
      repository.rocketLaunch.tryCompleteReadyRocket(repository, activeRoom, fallbackUser = currentUser)
    }
  }
  LaunchedEffect(latestRocketLaunchEvent?.launchId, rocketSettings.animationEnabled) {
    val evt = latestRocketLaunchEvent ?: return@LaunchedEffect
    if (evt.roomId == roomId && !rocketSettings.animationEnabled) {
      repository.rocketLaunch.dismissLaunchEvent(evt.launchId)
    }
  }
  var showLuckyBagCreateSheet by remember { mutableStateOf(false) }
  var isCreatingLuckyBag by remember { mutableStateOf(false) }
  var luckyBagCreateError by remember { mutableStateOf<String?>(null) }
  var activeLuckyBagPopup by remember { mutableStateOf<com.example.data.repository.LuckyBagEvent?>(null) }
  var isJoiningLuckyBag by remember { mutableStateOf(false) }
  var luckyBagStatusMsg by remember { mutableStateOf<String?>(null) }
  val allActiveLuckyBags by repository.luckyBagEngine.activeEvents.collectAsState()
  val pendingLuckyBagPopupId by repository.luckyBagEngine.pendingPopupEventId.collectAsState()
  var luckyBagNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
  val roomActiveLuckyBag = remember(allActiveLuckyBags, roomId, luckyBagNowMs) {
    allActiveLuckyBags.firstOrNull { it.roomId == roomId && it.isVisibleInRoom(luckyBagNowMs) }
  }
  LaunchedEffect(allActiveLuckyBags, roomId) {
    if (allActiveLuckyBags.isEmpty()) return@LaunchedEffect
    while (true) {
      val now = System.currentTimeMillis()
      luckyBagNowMs = now
      val hasExpired = allActiveLuckyBags.any {
        it.status == com.example.data.repository.LuckyBagStatus.ACTIVE && it.isExpiredAfterOpenWindow(now)
      }
      if (hasExpired) {
        repository.luckyBagEngine.expireAndSettleUnclaimedBags(repository.coinEconomy)
      }
      val openId = activeLuckyBagPopup?.eventId
      if (openId != null) {
        val latest = repository.luckyBagEngine.latestEventForId(openId)
        if (latest == null || !latest.isVisibleInRoom(now)) {
          activeLuckyBagPopup = null
        }
      }
      delay(500L)
    }
  }
  LaunchedEffect(pendingLuckyBagPopupId, allActiveLuckyBags, roomId) {
    val requested = repository.luckyBagEngine.consumePendingPopup(roomId)
    if (requested != null && requested.isVisibleInRoom()) {
      activeLuckyBagPopup = requested
      luckyBagStatusMsg = null
    }
  }
  LaunchedEffect(allActiveLuckyBags, activeLuckyBagPopup?.eventId) {
    val openId = activeLuckyBagPopup?.eventId ?: return@LaunchedEffect
    val latest = repository.luckyBagEngine.latestEventForId(openId)
    if (latest != null && latest.isVisibleInRoom()) {
      activeLuckyBagPopup = latest
    } else if (latest != null && !latest.isVisibleInRoom()) {
      activeLuckyBagPopup = null
    }
  }
  var showClearChatConfirmDialog by remember { mutableStateOf(false) }
  var pendingRoomAvatarCropUri by remember { mutableStateOf<Uri?>(null) }
  var pendingWallpaperCropUri by remember { mutableStateOf<Uri?>(null) }
  val chatListState = rememberLazyListState()
  val isFollowingRoom by remember(roomId, userId) {
    repository.observeIsFollowingRoom(roomId)
  }.collectAsState(initial = false)
  val roomGameSessions by repository.gamesEngine.observeRoomSessions(roomId).collectAsState(initial = emptyList())
  val liveGreedyCatSession = remember(roomGameSessions) {
    roomGameSessions.firstOrNull { it.gameId == com.example.data.repository.GreedyCatEngine.GAME_ID && (it.status == "ACTIVE" || it.status == "WAITING") }
  }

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

  val allUserVips by repository.vip.observeAllUserVips().collectAsState(initial = emptyList())
  val topActiveCouples by repository.coupleAndMentions.observeTopCouples().collectAsState(initial = emptyList())
  val myVip by repository.vip.observeUserVip(userId).collectAsState(initial = null)
  val vipLevelsById = remember(allUserVips) {
    val now = System.currentTimeMillis()
    allUserVips.filter { it.status == "ACTIVE" && it.expiresAt > now }.associate { it.userId to it.vipLevel }
  }
  val activeCpLevelsByUserId = remember(topActiveCouples) {
    buildMap {
      topActiveCouples.filter { it.status == "ACTIVE" }.forEach { rel ->
        put(rel.partnerOneId, rel.coupleLevel)
        put(rel.partnerTwoId, rel.coupleLevel)
      }
    }
  }

  var showEntryBanner by remember(roomId) { mutableStateOf(false) }
  var activeEntryEffect by remember(roomId) { mutableStateOf<ActiveRoomEntryEffect?>(null) }
  var activeRoomEntryBanner by remember(roomId) { mutableStateOf<RoomEntryEvent?>(null) }
  val entryVideoQueue = remember(roomId) { mutableStateListOf<RoomEntryEvent>() }
  val activeRoomEntryVideo = entryVideoQueue.firstOrNull()
  val announcedEntryUsers = remember(roomId) { mutableStateListOf<String>() }
  val cpLevelUpEvent by repository.cp.levelUpEvents.collectAsState(initial = null)
  var dismissedLevelUp by remember { mutableStateOf<CpLevelUpEvent?>(null) }
  val giftAnimationQueue = remember(roomId) { mutableStateListOf<RoomGiftAnimationEvent>() }
  val activeGiftAnimation = giftAnimationQueue.firstOrNull()
  var latestLuckyGiftFxEvent by remember(roomId) { mutableStateOf<RoomGiftAnimationEvent?>(null) }
  var activeLuckyCombo by remember(roomId) { mutableStateOf<LuckyComboSession?>(null) }
  var isSendingComboTap by remember(roomId) { mutableStateOf(false) }
  val allGiftsForIcons by repository.giftEngine.observeAllGifts().collectAsState(initial = emptyList())
  val giftIconUrlsByName = remember(allGiftsForIcons) {
    allGiftsForIcons
      .filter { it.iconUrl.isNotBlank() && it.name.isNotBlank() }
      .sortedByDescending { it.name.length }
      .associate { it.name to it.iconUrl }
  }

  // Preload entry effect MP4 videos into Media3VideoOverlay's cache so playback starts instantaneously on join.
  LaunchedEffect(roomId, allEntryEffects) {
    val urls = allEntryEffects
      .map { it.resolvedVideoUrl() }
      .filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
      .distinct()
      .take(12)
    urls.forEach { url ->
      launch(Dispatchers.IO) {
        CloudinaryUploader.downloadFileToCache(context, url, "video_overlay_cache")
      }
    }
  }

  // Prewarm custom emoji files, animation flags, and transparent caches so opening the emoji tray is instant.
  LaunchedEffect(roomId, customEmojis) {
    if (customEmojis.isNotEmpty()) {
      prewarmRoomEmojiAssets(context, customEmojis)
    }
  }

  val effectRepo = remember(context) { EffectManagementRepository.get(context) }
  val effectAudioPlayer = remember(context) { EffectAudioPlayerManager.get(context) }
  val effectAudioSettings by effectRepo.userAudioSettings.collectAsState()
  var showEffectAudioDialog by remember(roomId) { mutableStateOf(false) }

  DisposableEffect(roomId) {
    onDispose {
      effectAudioPlayer.releaseRoomAudio()
    }
  }

  LaunchedEffect(roomId) {
    repository.giftEngine.roomGiftAnimations.collect { evt ->
      if (evt.roomId == roomId) {
        effectAudioPlayer.playGiftEffectSound(
          eventId = evt.eventId,
          audioUrl = evt.soundUrl,
          effectVolume = evt.soundVolume,
          effectSoundEnabled = evt.soundEnabled,
          userSettings = effectAudioSettings,
          isRoomSpeakerMuted = isSpeakerMuted,
          eventTimestampMs = evt.timestamp,
          maxDurationSec = evt.durationSec
        )
        if (evt.isLucky) {
          latestLuckyGiftFxEvent = evt
          if (evt.videoUrl.isNotBlank() || evt.animationBase64.isNotBlank()) {
            if (evt.animationEnabled && giftAnimationQueue.none { it.eventId == evt.eventId }) {
              giftAnimationQueue.add(evt)
            }
          }
        } else if (evt.animationEnabled && giftAnimationQueue.none { it.eventId == evt.eventId }) {
          giftAnimationQueue.add(evt)
        }
      }
    }
  }

  LaunchedEffect(roomId) {
    repository.roomEntryEvents.collect { evt ->
      if (evt.roomId == roomId) {
        effectAudioPlayer.playEntryEffectSound(
          eventId = evt.eventId,
          audioUrl = evt.soundUrl,
          effectVolume = evt.soundVolume,
          effectSoundEnabled = evt.soundEnabled,
          userSettings = effectAudioSettings,
          isRoomSpeakerMuted = isSpeakerMuted,
          eventTimestampMs = evt.timestamp,
          maxDurationSec = evt.durationSec
        )
        if (evt.animationEnabled) {
          if (evt.videoUrl.isNotBlank()) {
            if (entryVideoQueue.none { it.eventId == evt.eventId }) {
              entryVideoQueue.add(evt)
              val url = evt.videoUrl
              if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
                launch(Dispatchers.IO) {
                  CloudinaryUploader.downloadFileToCache(context, url, "video_overlay_cache")
                }
              }
            }
          } else {
            // Fallback to compact banner when no entry video is attached.
            activeRoomEntryBanner = evt
          }
        }
      }
    }
  }

  // Trigger VIP & Equipped Entry Effect banner + audio once on join (respecting room sound settings)
  val vipStudioRepo = remember(context) { com.example.data.repository.VipStudioAssetsRepository.get(context) }
  var playedVipEntryAudioForJoin by remember(roomId) { mutableStateOf(false) }
  DisposableEffect(roomId) {
    onDispose {
      com.example.data.repository.VipAudioPreviewPlayer.stop()
    }
  }
  LaunchedEffect(hasJoinedRoom, myVip, currentUser?.equippedEntryEffectId, entryEffectsById) {
    if (hasJoinedRoom && currentUser != null) {
      val vipLvl = myVip?.let { if (it.status == "ACTIVE" && it.expiresAt > System.currentTimeMillis()) it.vipLevel else 0 } ?: 0
      if (vipLvl > 0 && (myVip?.showEntryAnimation != false)) {
        showEntryBanner = true
        if (!playedVipEntryAudioForJoin) {
          playedVipEntryAudioForJoin = true
          val entryCfg = vipStudioRepo.assetFor(vipLvl, com.example.data.repository.VipStudioAssetType.ENTRY_EFFECT)
          val canPlayAudio = !isSpeakerMuted &&
            effectAudioSettings.masterSoundEnabled &&
            effectAudioSettings.entrySoundEnabled &&
            entryCfg.enabled && entryCfg.hasAudio && entryCfg.audioAutoPlay
          if (canPlayAudio) {
            com.example.data.repository.VipAudioPreviewPlayer.play(
              context = context,
              url = entryCfg.audioUrl,
              key = "room_vip_entry_${roomId}_$vipLvl",
              volume = entryCfg.audioVolume,
              loop = false
            )
          }
        }
      }
      val effId = currentUser?.equippedEntryEffectId
      val effect = effId?.let { entryEffectsById[it] }
      val equippedVipRideLvl = Regex("vip_(?:entrance|ride)_([1-7])", RegexOption.IGNORE_CASE)
        .find(effId.orEmpty())?.groupValues?.getOrNull(1)?.toIntOrNull()
      val effectiveRideLvl = (equippedVipRideLvl ?: vipLvl).takeIf { it in 1..7 }
      val resolvedJoinVideo = effect?.resolvedVideoUrl().orEmpty().ifBlank {
        if (effectiveRideLvl != null && (myVip?.showEntryAnimation != false)) {
          "android.resource://${context.packageName}/raw/vip${effectiveRideLvl}_ride"
        } else {
          ""
        }
      }
      if (resolvedJoinVideo.isNotBlank() && userId !in announcedEntryUsers) {
        announcedEntryUsers.add(userId)
        val selfEntryEvent = RoomEntryEvent(
          roomId = roomId,
          userId = userId,
          userLivoId = currentUser?.livoId ?: 0L,
          userName = currentUser?.nickname.orEmpty().ifBlank { "Member" },
          userAvatar = currentUser?.avatarUrl.orEmpty(),
          frameUrl = currentUser?.activeFrameUrl.orEmpty(),
          effectId = effect?.effectId ?: effectiveRideLvl?.let { "vip_ride_$it" }.orEmpty(),
          effectName = effect?.name ?: effectiveRideLvl?.let { "VIP $it Entry" }.orEmpty(),
          videoUrl = resolvedJoinVideo,
          durationSec = (effect?.durationSec ?: 6).coerceIn(3, 15),
          timestamp = System.currentTimeMillis(),
          animationEnabled = true
        )
        if (entryVideoQueue.none { it.userId == userId && it.effectId == selfEntryEvent.effectId }) {
          entryVideoQueue.add(selfEntryEvent)
        }
      } else if (effect != null && effect.resolvedVideoUrl().isBlank() && userId !in announcedEntryUsers) {
        announcedEntryUsers.add(userId)
        activeEntryEffect = ActiveRoomEntryEffect(
          userId = userId,
          userName = currentUser?.nickname.orEmpty().ifBlank { "Member" },
          avatarUrl = currentUser?.avatarUrl.orEmpty(),
          effect = effect
        )
      }
    }
  }

  LaunchedEffect(hasJoinedRoom, participants, usersById, entryEffectsById) {
    if (!hasJoinedRoom) return@LaunchedEffect
    participants.forEach { p ->
      if (p.userId !in announcedEntryUsers) {
        announcedEntryUsers.add(p.userId)
        val u = usersById[p.userId]
        val eff = u?.equippedEntryEffectId?.let { entryEffectsById[it] }
        if (eff != null && eff.resolvedVideoUrl().isBlank() && p.userId != userId) {
          activeEntryEffect = ActiveRoomEntryEffect(
            userId = p.userId,
            userName = u.nickname.ifBlank { p.userName },
            avatarUrl = u.avatarUrl.ifBlank { p.userAvatar },
            effect = eff
          )
        }
      }
    }
  }

  // Evaluate access & join with cloud fallback, duplicate-join guard, and real error feedback
  suspend fun attemptJoin(forceRefresh: Boolean = false) {
    if (isJoining) return
    val cleanId = roomId.trim()
    if (cleanId.isBlank()) {
      joinError = "Invalid room ID."
      return
    }
    if (userId.isBlank()) {
      joinError = "Please sign in to join this room."
      return
    }
    isJoining = true
    joinError = null
    try {
      val loadRes = repository.ensureRoomLoaded(cleanId, forceRefresh = forceRefresh)
      if (loadRes.isFailure) {
        joinError = loadRes.exceptionOrNull()?.message ?: "This room is unavailable."
        return
      }
      val check = repository.roomEngine.checkRoomEntryAccess(cleanId)
      entryCheck = check
      if (check.allowed) {
        val joinRes = repository.joinRoomWithResult(cleanId)
        joinRes.onSuccess {
          hasJoinedRoom = true
          joinError = null
        }.onFailure { err ->
          joinError = err.message ?: "Unable to join room. Please try again."
        }
      }
    } finally {
      isJoining = false
    }
  }

  LaunchedEffect(roomId, userId) {
    if (roomId.isBlank()) {
      joinError = "Invalid room ID."
    } else if (userId.isNotBlank()) {
      if (repository.isUserAlreadyInActiveRoomSession(roomId)) {
        hasJoinedRoom = true
        joinError = null
        entryCheck = RoomEntryCheckResult(true, "Already joined")
      } else {
        attemptJoin()
      }
    }
  }

  // Notify participants immediately if the owner closes or deletes the room mid-session
  LaunchedEffect(observedRoom?.isActive, observedRoom?.status, hasJoinedRoom, isClosingSelf) {
    val r = observedRoom
    if (hasJoinedRoom && !isClosingSelf && r != null && (!r.isActive || r.status != "ACTIVE")) {
      roomClosedByHostNotice = true
    }
  }

  // Sync microphone status + RMS speaking wave to current user's seat
  LaunchedEffect(roomId, hasJoinedRoom, isMuted, speakingLevel) {
    if (hasJoinedRoom) {
      repository.roomEngine.syncCurrentUserMicState(roomId, isMuted, speakingLevel)
    }
  }

  // Auto-scroll chat on new messages AND when the soft keyboard opens so latest message stays visible
  val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
  LaunchedEffect(sessionMessages.size, isImeVisible) {
    if (sessionMessages.isNotEmpty()) {
      if (isImeVisible) delay(120)
      chatListState.animateScrollToItem(sessionMessages.size - 1)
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
    if (uri != null) {
      pendingRoomAvatarCropUri = uri
    }
  }

  val wallpaperPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      pendingWallpaperCropUri = uri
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

  // Loading / Error states while validating and joining room (never blank screen)
  val gate = entryCheck
  if (!hasJoinedRoom) {
    when {
      isJoining || (joinError == null && gate == null) -> {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("room_loading_state")
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(horizontal = 32.dp)
          ) {
            CircularProgressIndicator(color = Color(0xFF22D3EE), strokeWidth = 3.dp)
            Text(
              text = "Opening room...",
              color = Color.White,
              fontSize = 16.sp,
              fontWeight = FontWeight.Bold
            )
            currentRoom?.title?.takeIf { it.isNotBlank() }?.let { title ->
              Text(
                text = title,
                color = Color(0xFFCBD5E1),
                fontSize = 13.sp
              )
            }
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(
              onClick = onLeaveRoom,
              modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .testTag("room_loading_back_button")
            ) {
              Text("Cancel", color = Color(0xFF94A3B8), fontWeight = FontWeight.SemiBold)
            }
          }
        }
        return
      }
      joinError != null -> {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("room_join_error_state")
        ) {
          Surface(
            color = Color(0xFF12182D),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, Color(0xFF334155)),
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 24.dp)
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(12.dp),
              modifier = Modifier.padding(24.dp)
            ) {
              Text(
                text = "Couldn't Open Room",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
              )
              Text(
                text = joinError.orEmpty(),
                color = Color(0xFFCBD5E1),
                fontSize = 13.5.sp
              )
              Spacer(modifier = Modifier.height(6.dp))
              Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                OutlinedButton(
                  onClick = onLeaveRoom,
                  border = BorderStroke(1.dp, Color(0xFF475569)),
                  modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("room_error_back_button")
                ) {
                  Text("Back", color = Color(0xFFE2E8F0), fontWeight = FontWeight.SemiBold)
                }
                Button(
                  onClick = { scope.launch { attemptJoin(forceRefresh = true) } },
                  colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6)),
                  modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("room_error_retry_button")
                ) {
                  Text("Retry", color = Color.White, fontWeight = FontWeight.Bold)
                }
              }
            }
          }
        }
        return
      }
      gate != null && !gate.allowed -> {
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
    }
  }

  LaunchedEffect(roomId) {
    repository.roomMusic.attachToRoom(roomId)
  }

  val isRoomAdmin = staffRecord?.roomRole == RoomRoleType.ADMIN.name ||
    staffRecord?.roomRole == RoomRoleType.SUPER_ADMIN.name
  val canEditSettings = isOwner || isPlatformAdmin || isRoomAdmin
  val canManageNotices = isOwner || isRoomAdmin || RoomPermission.MANAGE_ANNOUNCEMENTS in myPermissions
  val canManageChat = isOwner || RoomPermission.RESTRICT_CHAT in myPermissions
  val canMuteAll = isOwner || RoomPermission.MUTE_USERS in myPermissions
  val canLockSeats = isOwner || RoomPermission.LOCK_SEATS in myPermissions || RoomPermission.UNLOCK_SEATS in myPermissions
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
  val activeMyVipLevel = myVip?.let {
    if (it.status == "ACTIVE" && it.expiresAt > System.currentTimeMillis()) it.vipLevel else 0
  } ?: 0

  Box(modifier = Modifier.fillMaxSize().background(DarkBackground)) {
    RoomThemeBackground(room = currentRoom)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val maxContentWidth = if (maxWidth > 720.dp) 680.dp else maxWidth

      // Exact Vertical Layout Order:
      // 1. Top Header (Room DP left; Three-dot + Exit right)
      // 2. Voice Seats Grid
      // 3. "Welcome to My Room" / Announcement + Invite Banner DIRECTLY below Voice Seats
      // 4. Paginated Chat Stream
      // 5. Bottom Control Bar
      Column(
        modifier = Modifier
          .widthIn(max = maxContentWidth)
          .fillMaxHeight()
          .align(Alignment.Center)
      ) {
        val roomMusicState by remember(roomId) {
          repository.roomMusic.observeRoomMusicState(roomId)
        }.collectAsState(initial = null)
        val isMusicSessionAllowed by repository.roomMusic.isSessionPlaybackAllowed.collectAsState()
        val isRoomMusicPlaying = roomMusicState?.playbackStatus == "PLAYING" && isMusicSessionAllowed
        val isCurrentUserSeated = userId in seatedUserIds
        RoomTopHeader(
          room = currentRoom,
          isFollowing = isFollowingRoom,
          isMusicPlaying = isRoomMusicPlaying,
          onlineCount = participants.size,
          onOpenOnlineUsers = { showOnlineUsersDialog = true },
          onToggleFollowClick = {
            val r = currentRoom ?: return@RoomTopHeader
            if (isFollowingRoom) {
              showUnfollowConfirmDialog = true
            } else {
              scope.launch {
                val res = repository.followRoom(r)
                Toast.makeText(
                  context,
                  res.fold({ "Followed ${r.title}" }, { it.message ?: "Unable to follow room" }),
                  Toast.LENGTH_SHORT
                ).show()
              }
            }
          },
          onOpenMusicPlayer = {
            if (isCurrentUserSeated) {
              activeSheet = RoomModalSheet.MUSIC_PLAYER
            } else {
              Toast.makeText(
                context,
                "Take a mic seat first to play or control room music",
                Toast.LENGTH_SHORT
              ).show()
            }
          },
          onClickRoomAvatar = { activeSheet = RoomModalSheet.ROOM_INFO },
          onExitRoomClick = { showExitConfirmDialog = true },
          onOpenMoreOptions = { activeSheet = RoomModalSheet.MORE_OPTIONS },
          onOpenTopRoom = { showTopRoomDialog = true }
        )

        RoomSeatsSection(
          room = currentRoom,
          seats = seats,
          roomPermissionsByUser = staffByUser,
          usersById = usersById,
          vipLevelsById = vipLevelsById,
          activeCpLevelsByUserId = activeCpLevelsByUserId,
          soundWavesByUser = wavesByUser,
          customFramesById = framesById,
          badgesByUser = badgesByUser,
          adminBadgeConfig = adminBadgeCfg,
          seatEmojiReactions = seatEmojiReactions,
          userEmojiReactions = userEmojiReactions,
          seatPointsByUserId = seatPointsByUserId,
          currentUserId = userId,
          speakingLevel = speakingLevel,
          isCurrentUserMuted = isMuted,
          onSeatClick = { selectedSeat = it }
        )

        activeEntryEffect?.let { entry ->
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 4.dp)
          ) {
            RoomEntryEffectOverlay(
              userName = entry.userName,
              avatarUrl = entry.avatarUrl,
              effect = entry.effect,
              visible = true,
              onFinished = { activeEntryEffect = null }
            )
          }
        }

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

        RoomChatStream(
          messages = sessionMessages,
          listState = chatListState,
          vipLevelsById = vipLevelsById,
          activeCpLevelsByUserId = activeCpLevelsByUserId,
          usersById = usersById,
          levelProgressByUserId = levelProgressByUserId,
          bubblesByUser = bubblesByUser,
          badgesByUser = badgesByUser,
          customEmojisById = customEmojisById,
          giftIconUrlsByName = giftIconUrlsByName,
          adminBadgeConfig = adminBadgeCfg,
          modifier = Modifier.weight(1f),
          onMessageClick = { selectedMessageMenu = it },
          onSenderClick = { senderId ->
            scope.launch {
              repository.getUserById(senderId)?.let { miniProfileUser = it }
            }
          },
          onMentionClick = { handle ->
            val target = allUsers.firstOrNull {
              it.nickname.replace(" ", "").equals(handle, ignoreCase = true) ||
                it.nickname.equals(handle, ignoreCase = true)
            }
            if (target != null) miniProfileUser = target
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
          recentEmojiStats = recentEmojiStats,
          frequentEmojiStats = frequentEmojiStats,
          userVipLevel = activeMyVipLevel,
          isMyReactionPlaying = userId in userEmojiReactions,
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
              if (!isSticker) {
                val matched = LivoEmojiCatalog.findByIdOrSymbol(stickerCode, emoji)
                if (matched != null) {
                  val res = repository.emojiEngine.sendBuiltInEmoji(roomId, matched)
                  if (res.isFailure) {
                    Toast.makeText(context, res.exceptionOrNull()?.message ?: "Chat restricted", Toast.LENGTH_SHORT).show()
                  }
                  return@launch
                }
              }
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
          onSelectBuiltInEmoji = { item ->
            scope.launch {
              val res = repository.emojiEngine.sendBuiltInEmoji(roomId, item)
              if (res.isFailure) {
                Toast.makeText(context, res.exceptionOrNull()?.message ?: "Chat restricted", Toast.LENGTH_SHORT).show()
              }
            }
          },
          onSelectCustomEmoji = { ce ->
            scope.launch {
              val res = repository.emojiEngine.sendCustomEmoji(roomId, ce, activeMyVipLevel)
              if (res.isFailure) {
                Toast.makeText(context, res.exceptionOrNull()?.message ?: "Unable to send emoji", Toast.LENGTH_SHORT).show()
              }
            }
          },
          onOpenGiftSheet = {
            giftRecipientId = currentRoom?.ownerId
            activeSheet = RoomModalSheet.GIFT_BACKPACK
          },
          onOpenGamesSheet = { activeSheet = RoomModalSheet.GAMES_CENTER },
          showLpBagButton = true,
          onOpenLpBag = {
            luckyBagCreateError = null
            showLuckyBagCreateSheet = true
          },
          showRocketButton = rocketSettings.systemEnabled && rocketSettings.roomButtonEnabled,
          rocketLevel = currentRocketLvlCfg.level,
          rocketProgress = roomRocketRatio,
          onOpenRocket = { showRocketDialog = true }
        )
      }

      // Floating Entry Effect, VIP Entry & Gift Banner Overlays
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
          .widthIn(max = maxContentWidth)
          .align(Alignment.TopCenter)
          .statusBarsPadding()
          .padding(top = 64.dp)
      ) {
        RoomGiftAnimationBanner(bannerText = latestGiftBanner)
        FloatingAudienceEmojiReactionsRow(reactions = unseatedAudienceReactions)

        // Active Lucky Bag event pill (only shown when a drop is live; static upper LP Bag button removed)
        roomActiveLuckyBag?.let { lp ->
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color(0xE6B31243),
            border = BorderStroke(1.3.dp, Color(0xFFFFD666)),
            modifier = Modifier
              .padding(top = 6.dp)
              .defaultMinSize(minHeight = 48.dp)
              .clickable {
                activeLuckyBagPopup = lp
                luckyBagStatusMsg = null
              }
              .testTag("room_active_lucky_bag_pill")
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
              Text("🧧", fontSize = 15.sp)
              val isOpenReady = lp.isOpenReady(luckyBagNowMs)
              val remSec = ((lp.remainingMillis(luckyBagNowMs) + 999L) / 1000L).toInt()
              val openLeft = lp.openWindowRemainingSec(luckyBagNowMs)
              Text(
                text = if (isOpenReady) {
                  "LP ${com.example.data.arcade.LivoGameBettingChips.formatShort(lp.totalAmount)} • OPEN (${openLeft}s)"
                } else {
                  "LP ${com.example.data.arcade.LivoGameBettingChips.formatShort(lp.totalAmount)} • ${remSec}s"
                },
                color = Color(0xFFFFF3B0),
                fontSize = 11.sp,
                fontWeight = FontWeight.Black
              )
            }
          }
        }

        if (activeMyVipLevel > 0) {
          VipEntryBannerOverlay(
            nickname = currentUser?.nickname ?: "VIP Guest",
            vipLevel = activeMyVipLevel,
            avatarUrl = currentUser?.avatarUrl.orEmpty(),
            visible = showEntryBanner,
            onFinished = { showEntryBanner = false }
          )
        }

        activeRoomEntryBanner?.let { bannerEvent ->
          EntryBannerOverlay(
            event = bannerEvent,
            onFinished = { activeRoomEntryBanner = null }
          )
        }
      }

      // Live Half-Screen Bottom Game Panels (upper voice room, seats, speaker & controls stay live & visible!)
      val gameRoom = currentRoom
      if (showGreedyCatOverlay && gameRoom != null) {
        VoiceRoomHalfScreenGamePanel(
          gameTitle = "Greedy cat",
          onCloseRequest = { pendingGameCloseConfirm = { showGreedyCatOverlay = false } }
        ) {
          com.example.ui.screens.games.GreedyCatPlayableView(
            repository = repository,
            room = gameRoom,
            roomSessionId = activeGreedyCatSessionId ?: liveGreedyCatSession?.sessionId,
            onClose = { pendingGameCloseConfirm = { showGreedyCatOverlay = false } }
          )
        }
      } else if (activeArcadeGame != null) {
        val arcadeId = activeArcadeGame!!
        VoiceRoomHalfScreenGamePanel(
          gameTitle = arcadeId.defaultTitle,
          onCloseRequest = { pendingGameCloseConfirm = { activeArcadeGame = null } }
        ) {
          com.example.ui.screens.arcade.LivoArcadeGameOverlay(
            gameId = arcadeId,
            currentUser = currentUser,
            repository = repository,
            roomId = gameRoom?.id ?: roomId,
            onBack = { pendingGameCloseConfirm = { activeArcadeGame = null } }
          )
        }
      } else if (activeCentralGame != null) {
        val centralId = activeCentralGame!!
        VoiceRoomHalfScreenGamePanel(
          gameTitle = centralId.displayName,
          onCloseRequest = { pendingGameCloseConfirm = { activeCentralGame = null } }
        ) {
          when (centralId) {
            com.example.data.arcade.LivoCentralGameId.FRUIT_JACKPOT -> {
              com.example.ui.screens.games.FruitJackpotGameScreen(
                currentUser = currentUser,
                repository = repository,
                onBack = { pendingGameCloseConfirm = { activeCentralGame = null } }
              )
            }
            com.example.data.arcade.LivoCentralGameId.BOUNTY_FOOTBALL -> {
              com.example.ui.screens.games.BountyFootballGameScreen(
                currentUser = currentUser,
                repository = repository,
                onBack = { pendingGameCloseConfirm = { activeCentralGame = null } }
              )
            }
            com.example.data.arcade.LivoCentralGameId.CLEOPATRA -> {
              com.example.ui.screens.games.CleopatraSlotGameScreen(
                currentUser = currentUser,
                repository = repository,
                onBack = { pendingGameCloseConfirm = { activeCentralGame = null } }
              )
            }
            com.example.data.arcade.LivoCentralGameId.MR_RICH -> {
              com.example.ui.screens.games.MrRichSlotGameScreen(
                currentUser = currentUser,
                repository = repository,
                onBack = { pendingGameCloseConfirm = { activeCentralGame = null } }
              )
            }
            com.example.data.arcade.LivoCentralGameId.BIG_EATER -> {
              com.example.ui.screens.games.BigEaterGameScreen(
                currentUser = currentUser,
                repository = repository,
                onBack = { pendingGameCloseConfirm = { activeCentralGame = null } }
              )
            }
            com.example.data.arcade.LivoCentralGameId.OLYMPUS -> {
              com.example.ui.screens.games.OlympusSlotGameScreen(
                currentUser = currentUser,
                repository = repository,
                onBack = { pendingGameCloseConfirm = { activeCentralGame = null } }
              )
            }
            com.example.data.arcade.LivoCentralGameId.FARRIS_WHEEL -> {
              com.example.ui.screens.games.FarrisWheelGameScreen(
                currentUser = currentUser,
                repository = repository,
                onBack = { pendingGameCloseConfirm = { activeCentralGame = null } }
              )
            }
            com.example.data.arcade.LivoCentralGameId.TIGER_DRAGON -> {
              com.example.ui.screens.gaming.DragonTigerScreen(
                userId = userId,
                repository = repository,
                onBackClick = { pendingGameCloseConfirm = { activeCentralGame = null } }
              )
            }
            com.example.data.arcade.LivoCentralGameId.TEEN_PATTI -> {
              com.example.ui.screens.gaming.TeenPattiScreen(
                userId = userId,
                repository = repository,
                onBackClick = { pendingGameCloseConfirm = { activeCentralGame = null } }
              )
            }
            else -> {
              val mapped = centralId.arcadeGameId ?: com.example.data.arcade.ArcadeGameId.ROULETTE
              com.example.ui.screens.arcade.LivoArcadeGameOverlay(
                gameId = mapped,
                currentUser = currentUser,
                repository = repository,
                roomId = gameRoom?.id ?: roomId,
                onBack = { pendingGameCloseConfirm = { activeCentralGame = null } }
              )
            }
          }
        }
      }

      // Live non-blocking Lucky Gift FX overlay (Video 2: fan spray, multiplier orb, top win banner, combo ribbon)
      LuckyGiftLiveFxOverlay(
        event = latestLuckyGiftFxEvent,
        comboSession = activeLuckyCombo
      )

      // Floating circular orange Combo button (Pic 1: rapid repeatable Lucky Gift resending)
      LuckyGiftComboButton(
        session = activeLuckyCombo,
        isSending = isSendingComboTap,
        currentCoinBalance = wallet?.balance ?: 0L,
        onComboTap = {
          val s = activeLuckyCombo ?: return@LuckyGiftComboButton
          val nextCount = s.comboCount + 1
          val nowMs = System.currentTimeMillis()
          activeLuckyCombo = s.copy(comboCount = nextCount, lastTapAtMs = nowMs)
          isSendingComboTap = true
          val txId = "TX-COMBO-${UUID.randomUUID().toString().replace("-", "").take(14)}"
          scope.launch {
            val res = repository.sendDynamicGiftToRecipients(
              receiverIds = s.recipientIds,
              giftId = s.gift.id,
              count = s.countPerTap,
              location = GiftLocation.ROOM,
              idempotencyKey = txId,
              comboCount = nextCount
            )
            isSendingComboTap = false
            res.onSuccess { resp ->
              latestGiftBanner = "${currentUser?.nickname ?: "You"} sent ${s.countPerTap}x ${s.gift.name} (x$nextCount)"
              val cur = activeLuckyCombo
              if (cur != null && cur.gift.id == s.gift.id) {
                activeLuckyCombo = cur.copy(
                  lastWinMultiplier = if (resp.luckyWinMultiplier > 0) resp.luckyWinMultiplier else cur.lastWinMultiplier,
                  lastWinCoins = if (resp.luckyWinCoins > 0L) resp.luckyWinCoins else cur.lastWinCoins
                )
              }
            }.onFailure { err ->
              val msg = err.message ?: "Unable to send Lucky Gift"
              Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
              if (msg.contains("Insufficient", ignoreCase = true) || msg.contains("balance", ignoreCase = true)) {
                activeLuckyCombo = null
              }
            }
          }
        },
        onExpired = { activeLuckyCombo = null },
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .navigationBarsPadding()
          .padding(end = 14.dp, bottom = 78.dp)
      )
    }
  }

  // Exit / Close Room Confirmation Dialog
  if (showExitConfirmDialog) {
    val r = currentRoom
    RoomExitConfirmDialog(
      roomTitle = r?.title ?: "MILO Room",
      isOwner = isOwner,
      onMinimizeRoom = {
        showExitConfirmDialog = false
        onLeaveRoom()
      },
      onLeaveRoom = {
        showExitConfirmDialog = false
        repository.leaveCurrentRoom()
        onLeaveRoom()
      },
      onCloseRoom = {
        isClosingSelf = true
        showExitConfirmDialog = false
        val idToClose = r?.id ?: roomId
        scope.launch {
          repository.closeRoom(idToClose)
          onLeaveRoom()
        }
      },
      onDismiss = { showExitConfirmDialog = false }
    )
  }

  if (roomClosedByHostNotice) {
    AlertDialog(
      onDismissRequest = {
        roomClosedByHostNotice = false
        repository.leaveCurrentRoom()
        onLeaveRoom()
      },
      containerColor = Color(0xFF12182D),
      title = { Text("Room Closed", color = Color.White, fontWeight = FontWeight.Bold) },
      text = {
        Text(
          "This voice room has been closed by the host.",
          color = Color(0xFFCBD5E1),
          fontSize = 13.5.sp
        )
      },
      confirmButton = {
        Button(
          onClick = {
            roomClosedByHostNotice = false
            repository.leaveCurrentRoom()
            onLeaveRoom()
          },
          colors = ButtonDefaults.buttonColors(containerColor = LivoRose),
          modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .testTag("room_closed_ok_button")
        ) {
          Text("Leave Room", color = Color.White, fontWeight = FontWeight.Bold)
        }
      }
    )
  }

  // Image Cropper for Room DP (1:1 -> Base64 < 150 KB, Owner/Admin only)
  pendingRoomAvatarCropUri?.let { srcUri ->
    ImageCropDialog(
      sourceUri = srcUri,
      title = "Crop Room DP (1:1)",
      isCircularPreview = true,
      aspectRatio = 1f,
      onCropped = { croppedUri ->
        pendingRoomAvatarCropUri = null
        val r = currentRoom ?: return@ImageCropDialog
        scope.launch {
          val uploadRes = repository.updateRoomDpImage(r.id, croppedUri)
          uploadRes.onSuccess {
            Toast.makeText(context, "Room DP updated", Toast.LENGTH_SHORT).show()
          }.onFailure { err ->
            Toast.makeText(context, err.message ?: "Room DP update failed", Toast.LENGTH_LONG).show()
          }
        }
      },
      onDismiss = { pendingRoomAvatarCropUri = null }
    )
  }

  // Image Cropper for Room Background Wallpaper (9:16 portrait wallpaper with live preview)
  pendingWallpaperCropUri?.let { srcUri ->
    ImageCropDialog(
      sourceUri = srcUri,
      title = "Full-Screen Wallpaper Preview",
      isCircularPreview = false,
      aspectRatio = 9f / 16f,
      outputMaxPx = 1280,
      fullScreenPreview = true,
      onCropped = { croppedUri ->
        pendingWallpaperCropUri = null
        val r = currentRoom ?: return@ImageCropDialog
        scope.launch {
          val uploadRes = repository.updateRoomCoverImage(r.id, croppedUri)
          uploadRes.onSuccess {
            Toast.makeText(context, "Room wallpaper updated", Toast.LENGTH_SHORT).show()
          }.onFailure { err ->
            Toast.makeText(context, err.message ?: "Room wallpaper update failed", Toast.LENGTH_LONG).show()
          }
        }
      },
      onDismiss = { pendingWallpaperCropUri = null }
    )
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
      onViewProfile = { uid -> scope.launch { repository.getUserById(uid)?.let { miniProfileUser = it } } },
      onSendGiftToUser = { uid ->
        giftRecipientId = uid
        activeSheet = RoomModalSheet.GIFT_BACKPACK
      },
      onKickUser = { uid ->
        scope.launch {
          repository.roomEngine.restrictUserInRoom(roomId, uid, "KICKED", "Removed from voice seat")
        }
      },
      onClearSeatPoints = if (isOwner || isPlatformAdmin || RoomPermission.REMOVE_FROM_SEAT in myPermissions || RoomPermission.LOCK_SEATS in myPermissions) {
        { targetUid ->
          seatPointsPrefs.edit().putLong(targetUid, System.currentTimeMillis()).apply()
          seatPointsResetVersion++
          Toast.makeText(context, "Seat points cleared", Toast.LENGTH_SHORT).show()
        }
      } else null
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
      onOpenEffectAudioSettings = {
        activeSheet = RoomModalSheet.NONE
        showEffectAudioDialog = true
      },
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
      levelProgressByUserId = levelProgressByUserId,
      currentUserId = userId,
      isOwner = isOwner || isPlatformAdmin,
      permissions = myPermissions,
      repository = repository,
      onOpenProfile = { u ->
        activeSheet = RoomModalSheet.NONE
        miniProfileUser = u
      },
      onDismiss = { activeSheet = RoomModalSheet.NONE }
    )
    RoomModalSheet.GIFT_BACKPACK, RoomModalSheet.GIFT_HISTORY, RoomModalSheet.BACKPACK_ONLY -> RoomGiftAndBackpackSheet(
      room = room,
      seats = seats,
      initialRecipientId = giftRecipientId,
      initialTab = when (activeSheet) {
        RoomModalSheet.BACKPACK_ONLY -> 5
        RoomModalSheet.GIFT_HISTORY -> 6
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
      onStartLuckyCombo = { gift, targetIds, label, qty ->
        val initialSession = LuckyComboSession(
          gift = gift,
          recipientIds = targetIds,
          recipientLabel = label,
          countPerTap = qty,
          comboCount = 1,
          lastTapAtMs = System.currentTimeMillis()
        )
        activeLuckyCombo = initialSession
        isSendingComboTap = true
        val txId = "TX-COMBO-${UUID.randomUUID().toString().replace("-", "").take(14)}"
        scope.launch {
          val res = repository.sendDynamicGiftToRecipients(
            receiverIds = targetIds,
            giftId = gift.id,
            count = qty,
            location = GiftLocation.ROOM,
            idempotencyKey = txId,
            comboCount = 1
          )
          isSendingComboTap = false
          res.onSuccess { resp ->
            latestGiftBanner = "${currentUser?.nickname ?: "You"} sent ${qty}x ${gift.name} (x1)"
            val cur = activeLuckyCombo
            if (cur != null && cur.gift.id == gift.id) {
              activeLuckyCombo = cur.copy(
                lastWinMultiplier = resp.luckyWinMultiplier,
                lastWinCoins = resp.luckyWinCoins
              )
            }
          }.onFailure { err ->
            val msg = err.message ?: "Unable to send Lucky Gift"
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            activeLuckyCombo = null
          }
        }
      },
      onSendGiftImmediate = { gift, targetIds, targetLabel, qty ->
        scope.launch {
          val res = repository.sendDynamicGiftToRecipients(
            receiverIds = targetIds,
            giftId = gift.id,
            count = qty,
            location = GiftLocation.ROOM
          )
          res.onSuccess {
            latestGiftBanner = "${currentUser?.nickname ?: "You"} sent ${qty}x ${gift.name} to $targetLabel!"
          }.onFailure { err ->
            Toast.makeText(context, err.message ?: "Gift failed", Toast.LENGTH_LONG).show()
          }
        }
      },
      preloadedGifts = allGiftsForIcons,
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
        if (isOwner || isPlatformAdmin) {
          wallpaperPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } else {
          Toast.makeText(context, "Only the room owner or an admin can change the Room Wallpaper.", Toast.LENGTH_SHORT).show()
        }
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
      canClearAllChat = isOwner || isPlatformAdmin || RoomPermission.DELETE_MESSAGES in myPermissions,
      onUpdateChatControls = { enabled, slowSec, mode ->
        scope.launch { repository.roomEngine.updateChatControls(roomId, enabled, slowSec, mode) }
      },
      onUnpin = { msgId -> scope.launch { repository.roomEngine.togglePinRoomMessage(roomId, msgId) } },
      onClearAllChat = {
        scope.launch {
          val res = repository.roomEngine.clearAllRoomChat(roomId)
          Toast.makeText(
            context,
            res.fold({ "All room chat messages deleted" }, { it.message ?: "Unable to clear chat" }),
            Toast.LENGTH_SHORT
          ).show()
        }
      },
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
      canMuteAll = canMuteAll,
      canLockSeats = canLockSeats,
      canDeleteMessages = isOwner || isPlatformAdmin || RoomPermission.DELETE_MESSAGES in myPermissions,
      isCurrentUserSeated = seats.any { it.userId == userId },
      repository = repository,
      onSelectOption = { opt ->
        activeSheet = when (opt) {
          "INFO" -> RoomModalSheet.ROOM_INFO
          "MEMBERS" -> RoomModalSheet.AUDIENCE_MEMBERS
          "GAMES" -> RoomModalSheet.GAMES_CENTER
          "RANKINGS" -> RoomModalSheet.RANKINGS
          "GIFT_HISTORY" -> RoomModalSheet.GIFT_HISTORY
          "AUDIO" -> RoomModalSheet.AUDIO_SETTINGS
          "CHAT_HISTORY" -> RoomModalSheet.CHAT_HISTORY
          "CLEAR_CHAT" -> {
            showClearChatConfirmDialog = true
            RoomModalSheet.NONE
          }
          "EVENTS" -> RoomModalSheet.EVENTS
          "BACKPACK" -> RoomModalSheet.BACKPACK_ONLY
          "ANNOUNCEMENTS" -> RoomModalSheet.ANNOUNCEMENTS
          "THEMES" -> RoomModalSheet.THEMES
          "SETTINGS" -> RoomModalSheet.OWNER_SETTINGS
          "ROLES" -> RoomModalSheet.ADMIN_ROLES
          "STATS" -> RoomModalSheet.STATISTICS
          "SAFETY" -> RoomModalSheet.SAFETY_APPEALS
          "MUTE_ALL" -> {
            scope.launch {
              repository.roomEngine.setAllSpeakersMuted(roomId, true)
              Toast.makeText(context, "All speakers muted", Toast.LENGTH_SHORT).show()
            }
            RoomModalSheet.NONE
          }
          "UNMUTE_ALL" -> {
            scope.launch {
              repository.roomEngine.setAllSpeakersMuted(roomId, false)
              Toast.makeText(context, "All speakers unmuted", Toast.LENGTH_SHORT).show()
            }
            RoomModalSheet.NONE
          }
          "LOCK_ALL" -> {
            scope.launch {
              seats.forEach { s ->
                if (!s.isLocked) repository.roomEngine.setSeatLocked(roomId, s.seatIndex, true)
              }
              Toast.makeText(context, "All seats locked", Toast.LENGTH_SHORT).show()
            }
            RoomModalSheet.NONE
          }
          "UNLOCK_ALL" -> {
            scope.launch {
              seats.forEach { s ->
                if (s.isLocked) repository.roomEngine.setSeatLocked(roomId, s.seatIndex, false)
              }
              Toast.makeText(context, "All seats unlocked", Toast.LENGTH_SHORT).show()
            }
            RoomModalSheet.NONE
          }
          "MINIMIZE" -> {
            onLeaveRoom()
            RoomModalSheet.NONE
          }
          "LEAVE_SEAT" -> {
            seats.find { it.userId == userId }?.let { mySeat ->
              scope.launch {
                repository.roomEngine.leaveSeat(roomId, mySeat.seatIndex)
                Toast.makeText(context, "Left seat #${mySeat.seatIndex + 1}", Toast.LENGTH_SHORT).show()
              }
            }
            RoomModalSheet.NONE
          }
          else -> RoomModalSheet.NONE
        }
      },
      onDismiss = { activeSheet = RoomModalSheet.NONE }
    )
    RoomModalSheet.ROOM_INFO -> RoomInfoDialog(
      room = room,
      voiceState = voiceState,
      onReconnectVoice = { repository.voiceEngine.reconnectVoice(roomId) },
      onMinimizeRoom = {
        activeSheet = RoomModalSheet.NONE
        onLeaveRoom()
      },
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
      onLaunchGreedyCatOverlay = { sid ->
        activeGreedyCatSessionId = sid
        showGreedyCatOverlay = true
      },
      onLaunchArcadeGameOverlay = { gameId ->
        activeArcadeGame = gameId
      },
      onLaunchCentralGameOverlay = { centralId ->
        activeCentralGame = centralId
      },
      onDismiss = { activeSheet = RoomModalSheet.NONE }
    )
    RoomModalSheet.MUSIC_PLAYER -> RoomMusicPlayerSheet(
      room = room,
      participants = participants,
      usersById = usersById,
      currentUser = currentUser,
      repository = repository,
      onDismiss = { activeSheet = RoomModalSheet.NONE }
    )
    RoomModalSheet.NONE -> Unit
  }

  if (showClearChatConfirmDialog) {
    AlertDialog(
      onDismissRequest = { showClearChatConfirmDialog = false },
      containerColor = Color(0xFF12182D),
      title = { Text("Delete All Room Chat?", color = Color.White, fontWeight = FontWeight.Bold) },
      text = {
        Text(
          "This will clear all chat messages in ${room.title} for every participant in the room.",
          color = Color(0xFFCBD5E1),
          fontSize = 13.sp
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showClearChatConfirmDialog = false
            scope.launch {
              val res = repository.roomEngine.clearAllRoomChat(roomId)
              Toast.makeText(
                context,
                res.fold({ "All room chat deleted" }, { it.message ?: "Unable to clear chat" }),
                Toast.LENGTH_SHORT
              ).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = LivoRose),
          modifier = Modifier.testTag("confirm_clear_room_chat_button")
        ) {
          Text("Delete All", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showClearChatConfirmDialog = false }) {
          Text("Cancel", color = Color(0xFF94A3B8))
        }
      }
    )
  }

  if (showUnfollowConfirmDialog) {
    AlertDialog(
      onDismissRequest = { showUnfollowConfirmDialog = false },
      containerColor = Color(0xFF12182D),
      title = { Text("Unfollow ${room.title}?", color = Color.White, fontWeight = FontWeight.Bold) },
      text = {
        Text(
          "Are you sure you want to remove ${room.title} from your Followed Rooms?",
          color = Color(0xFFCBD5E1),
          fontSize = 13.sp
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showUnfollowConfirmDialog = false
            scope.launch {
              repository.unfollowRoom(room.id)
              Toast.makeText(context, "Unfollowed ${room.title}", Toast.LENGTH_SHORT).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF43F5E)),
          modifier = Modifier.testTag("confirm_unfollow_room_button")
        ) {
          Text("Unfollow", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showUnfollowConfirmDialog = false }) {
          Text("Cancel", color = Color(0xFF94A3B8))
        }
      }
    )
  }

  // Half-screen in-room games now render directly inside the VoiceRoomScreen Box so the upper voice room stays live and visible.

  // Accidental-exit guard for full-screen in-room games (keeps voice room connected)
  pendingGameCloseConfirm?.let { confirmClose ->
    AlertDialog(
      onDismissRequest = { pendingGameCloseConfirm = null },
      containerColor = Color(0xFF1A0E33),
      title = { Text("Return to Voice Room?", color = Color.White, fontWeight = FontWeight.Bold) },
      text = {
        Text(
          "Your voice chat and seat in ${room.title} are still live. Leave this game screen and return to the room?",
          color = Color(0xFFD6C7F7),
          fontSize = 13.sp
        )
      },
      confirmButton = {
        Button(
          onClick = {
            pendingGameCloseConfirm = null
            confirmClose()
          },
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD54F)),
          modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_close_in_room_game_button")
        ) {
          Text("Return to Room", color = Color.Black, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(
          onClick = { pendingGameCloseConfirm = null },
          modifier = Modifier.heightIn(min = 48.dp)
        ) {
          Text("Keep Playing", color = Color(0xFFC4B5FD))
        }
      }
    )
  }

  // In-Room Rocket Launch Dialog (keeps voice room connected)
  if (showRocketDialog) {
    RocketLaunchDialog(
      room = room,
      repository = repository,
      onOpenUserProfile = { user ->
        showRocketDialog = false
        miniProfileUser = user
      },
      onDismiss = { showRocketDialog = false }
    )
  }

  // In-Room Top Room Leaderboard Dialog (keeps voice room connected)
  if (showTopRoomDialog) {
    TopRoomLeaderboardDialog(
      room = room,
      repository = repository,
      usersById = usersById,
      levelProgressByUserId = levelProgressByUserId,
      onOpenUserProfile = { user ->
        showTopRoomDialog = false
        miniProfileUser = user
      },
      onDismiss = { showTopRoomDialog = false }
    )
  }

  // Full-Screen Rocket Launch Celebration Overlay
  latestRocketLaunchEvent?.takeIf { it.roomId == room.id && rocketSettings.animationEnabled }?.let { evt ->
    FullScreenRocketLaunchOverlay(
      event = evt,
      onFinished = {
        repository.rocketLaunch.dismissLaunchEvent(evt.launchId)
      }
    )
  }

  // Room Lucky Bag (LP) Creation Sheet
  if (showLuckyBagCreateSheet) {
    val walletState by repository.observeWallet(userId).collectAsState(initial = null)
    LuckyBagCreateSheet(
      roomName = room.title,
      coinBalance = walletState?.balance ?: 0L,
      diamondBalance = walletState?.diamondBalance ?: 0L,
      isSubmitting = isCreatingLuckyBag,
      errorText = luckyBagCreateError,
      onSubmit = { title, amount, currency, participantLimit, durationSec ->
        val sender = currentUser ?: return@LuckyBagCreateSheet
        isCreatingLuckyBag = true
        luckyBagCreateError = null
        scope.launch {
          val res = repository.luckyBagEngine.createLuckyBag(
            sender = sender,
            roomId = room.id,
            roomName = room.title,
            eventTitle = title,
            totalAmount = amount,
            participantLimit = participantLimit,
            durationSec = durationSec,
            currencyType = currency
          )
          isCreatingLuckyBag = false
          res.onSuccess { created ->
            showLuckyBagCreateSheet = false
            activeLuckyBagPopup = created
            luckyBagStatusMsg = "Lucky Bag launched!"
          }.onFailure { err ->
            luckyBagCreateError = err.message ?: "Failed to send Lucky Bag."
          }
        }
      },
      onDismiss = { showLuckyBagCreateSheet = false }
    )
  }

  // Full-Screen Lucky Bag (LP) Event Popup
  activeLuckyBagPopup?.let { lpEvent ->
    LuckyBagRoomPopup(
      event = lpEvent,
      currentUserId = userId,
      isJoining = isJoiningLuckyBag,
      statusMessage = luckyBagStatusMsg,
      onParticipate = {
        val u = currentUser ?: return@LuckyBagRoomPopup
        isJoiningLuckyBag = true
        luckyBagStatusMsg = null
        scope.launch {
          val res = repository.luckyBagEngine.openAndClaimLuckyBag(lpEvent.eventId, u)
          isJoiningLuckyBag = false
          res.onSuccess { (updated, share) ->
            activeLuckyBagPopup = updated
            luckyBagStatusMsg = "Opened! +${com.example.data.arcade.LivoGameBettingChips.formatFull(share)} Coins"
          }.onFailure { err ->
            luckyBagStatusMsg = err.message ?: "Could not open Lucky Bag."
          }
        }
      },
      onDismiss = { activeLuckyBagPopup = null }
    )
  }

  val activeGiftFloatingScreen = activeGiftAnimation?.senderId?.let { senderId ->
    usersById[senderId]?.equippedFloatingScreenId?.takeIf { it.isNotBlank() }?.let { floatingScreensById[it] }
  }
  val muteGiftVideoTrack = isSpeakerMuted ||
    !effectAudioSettings.masterSoundEnabled ||
    !effectAudioSettings.giftSoundEnabled ||
    activeGiftAnimation?.soundEnabled == false ||
    !activeGiftAnimation?.soundUrl.isNullOrBlank()
  val luckyGiftConfigsMap by repository.luckyGiftConfig.configs.collectAsState()
  val activeLuckyGiftCfg = activeGiftAnimation?.let { evt ->
    if (evt.isLucky || luckyGiftConfigsMap.containsKey(evt.giftId)) {
      repository.luckyGiftConfig.getConfig(evt.giftId)
    } else null
  }
  RoomFullScreenGiftAnimationOverlay(
    event = activeGiftAnimation?.takeIf { !it.isLucky || it.videoUrl.isNotBlank() || it.animationBase64.isNotBlank() },
    floatingScreen = activeGiftFloatingScreen,
    isMutedExternally = muteGiftVideoTrack,
    luckyGiftConfig = activeLuckyGiftCfg,
    onFinished = {
      val currentId = activeGiftAnimation?.eventId
      if (currentId != null) {
        giftAnimationQueue.removeAll { it.eventId == currentId }
      } else if (giftAnimationQueue.isNotEmpty()) {
        giftAnimationQueue.removeAt(0)
      }
    }
  )

  val muteEntryVideoTrack = isSpeakerMuted ||
    !effectAudioSettings.masterSoundEnabled ||
    !effectAudioSettings.entrySoundEnabled ||
    activeRoomEntryVideo?.soundEnabled == false ||
    !activeRoomEntryVideo?.soundUrl.isNullOrBlank()
  RoomFullScreenEntryVideoOverlay(
    event = activeRoomEntryVideo,
    isSpeakerMuted = muteEntryVideoTrack,
    onFinished = {
      val currentId = activeRoomEntryVideo?.eventId
      if (currentId != null) {
        entryVideoQueue.removeAll { it.eventId == currentId }
      } else if (entryVideoQueue.isNotEmpty()) {
        entryVideoQueue.removeAt(0)
      }
    }
  )

  if (showEffectAudioDialog) {
    EffectAudioSettingsDialog(
      userId = userId,
      onDismiss = { showEffectAudioDialog = false }
    )
  }

  val activeLevelUp = cpLevelUpEvent?.takeIf { it != dismissedLevelUp }
  if (activeLevelUp != null) {
    CpLevelUpOverlay(
      event = activeLevelUp,
      onDismiss = { dismissedLevelUp = activeLevelUp }
    )
  }

  // Room Mini Profile Card (shows equipped Profile Card exclusively inside Voice Room; tap DP opens full-screen profile)
  miniProfileUser?.let { target ->
    RoomMiniProfileCard(
      user = target,
      repository = repository,
      onDismiss = { miniProfileUser = null },
      onOpenFullProfile = { fullTarget ->
        miniProfileUser = null
        onOpenUserProfile(fullTarget)
      },
      onMentionReminder = { nick ->
        val prefix = if (messageInput.isNotBlank() && !messageInput.endsWith(" ")) "$messageInput " else messageInput
        messageInput = "$prefix@$nick "
      },
      onOpenChat = { peerId ->
        miniProfileUser = null
        onOpenChat(peerId)
      },
      onSendGift = { uid ->
        miniProfileUser = null
        giftRecipientId = uid
        activeSheet = RoomModalSheet.GIFT_BACKPACK
      }
    )
  }

  // Online Users IDs Dialog (opened via compact count pill directly beneath Exit button)
  if (showOnlineUsersDialog) {
    val onlineUsers = remember(participants, usersById, seats) {
      val seen = mutableSetOf<String>()
      val list = mutableListOf<UserEntity>()
      participants.forEach { p ->
        val u = usersById[p.userId] ?: UserEntity(
          id = p.userId,
          livoId = p.userLivoId,
          email = "",
          nickname = p.userName.ifBlank { "Guest" },
          avatarUrl = p.userAvatar
        )
        if (seen.add(u.id)) list.add(u)
      }
      seats.filter { !it.userId.isNullOrBlank() }.forEach { s ->
        val uid = s.userId ?: return@forEach
        if (seen.add(uid)) {
          val u = usersById[uid] ?: UserEntity(
            id = uid,
            livoId = 0L,
            email = "",
            nickname = s.userName.orEmpty().ifBlank { "Guest" },
            avatarUrl = s.userAvatar.orEmpty()
          )
          list.add(u)
        }
      }
      list
    }
    AlertDialog(
      onDismissRequest = { showOnlineUsersDialog = false },
      containerColor = Color(0xFF141830),
      title = {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.Group, contentDescription = null, tint = LivoCyanLight)
            Text(
              text = "In Room (${onlineUsers.size})",
              color = Color.White,
              fontWeight = FontWeight.Bold,
              fontSize = 16.sp
            )
          }
          IconButton(
            onClick = { showOnlineUsersDialog = false },
            modifier = Modifier.size(48.dp)
          ) {
            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
          }
        }
      },
      text = {
        if (onlineUsers.isEmpty()) {
          Text(
            text = "No users currently listed in this room.",
            color = Color(0xFFCBD5E1),
            fontSize = 13.sp
          )
        } else {
          LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(max = 360.dp)
          ) {
            items(onlineUsers, key = { it.id }) { u ->
              val numericId = if (u.livoId > 0L) u.livoId.toString() else u.id.take(8)
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF1E2444),
                border = BorderStroke(0.7.dp, Color(0xFF334155)),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable {
                    showOnlineUsersDialog = false
                    miniProfileUser = u
                  }
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                  UserAvatar(
                    photoUrl = u.photoBase64.ifBlank { u.avatarUrl },
                    frameUrl = u.activeFrameUrl,
                    equippedFrameId = u.equippedFrameId,
                    size = 40.dp
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = u.nickname.ifBlank { "Guest" },
                      color = Color.White,
                      fontWeight = FontWeight.Bold,
                      fontSize = 13.5.sp,
                      maxLines = 1
                    )
                    Text(
                      text = "ID: $numericId",
                      color = LivoGold,
                      fontSize = 11.5.sp,
                      fontWeight = FontWeight.SemiBold,
                      maxLines = 1
                    )
                  }
                  IconButton(
                    onClick = {
                      clipboardManager.setText(AnnotatedString(numericId))
                      Toast.makeText(context, "Copied ID: $numericId", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier
                      .size(48.dp)
                      .testTag("copy_online_user_id_$numericId")
                  ) {
                    Icon(
                      imageVector = Icons.Default.ContentCopy,
                      contentDescription = "Copy ID $numericId",
                      tint = LivoCyanLight,
                      modifier = Modifier.size(18.dp)
                    )
                  }
                }
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(
          onClick = { showOnlineUsersDialog = false },
          modifier = Modifier.defaultMinSize(minHeight = 48.dp)
        ) {
          Text("Close", color = LivoCyanLight, fontWeight = FontWeight.Bold)
        }
      }
    )
  }
}
