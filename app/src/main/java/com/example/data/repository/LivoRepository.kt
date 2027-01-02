package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.room.withTransaction
import com.example.data.audio.RoomMusicEngine
import com.example.data.audio.VoiceConnectionState
import com.example.data.audio.VoiceEngine
import com.example.data.audio.VoiceRoomForegroundService
import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.remote.LivoApiService
import com.example.data.remote.LivoWebSocketClient
import com.example.data.remote.NetworkStatus
import com.example.data.remote.SendGiftResponse
import com.example.data.remote.cloud.*
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

class LivoRepository(
  private val context: Context,
  internal val database: LivoDatabase,
  val voiceEngine: VoiceEngine
) {
  private val repoScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
  private val cloudSyncScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
  private val firebaseBindMutex = Mutex()
  private val roomJoinMutex = Mutex()
  val webSocketClient = LivoWebSocketClient()

  private val _currentUser = MutableStateFlow<UserEntity?>(null)
  val currentUser: StateFlow<UserEntity?> = _currentUser.asStateFlow()

  private val _accountSyncState = MutableStateFlow<AccountSyncState>(AccountSyncState.Idle)
  val accountSyncState: StateFlow<AccountSyncState> = _accountSyncState.asStateFlow()

  private val _roomEntryEvents = MutableSharedFlow<RoomEntryEvent>(extraBufferCapacity = 16)
  val roomEntryEvents: SharedFlow<RoomEntryEvent> = _roomEntryEvents.asSharedFlow()

  private val entryCooldownMap = java.util.concurrent.ConcurrentHashMap<String, Long>()

  val cloudSyncEngine: LivoCloudSyncEngine by lazy {
    LivoCloudSyncEngine(
      context = context,
      database = database,
      syncScope = cloudSyncScope,
      onCurrentUserSynced = { synced ->
        if (_currentUser.value?.id == synced.id) {
          _currentUser.value = synced
        }
      },
      onReelsSynced = { _ ->
        // Cloud reels are persisted directly into database.mediaStoriesDao()
      },
      onIncomingGiftClaimed = { tx ->
        val receiver = database.userDao().getUserById(tx.receiverId)
        if (receiver != null) {
          val dyn = database.giftSystemDao().getGiftById(tx.giftId)
          val isLucky = tx.giftId.startsWith("lucky_") || dyn?.giftType == "LUCKY"
          cp.recordVerifiedGiftCp(
            receiver = receiver,
            senderId = tx.senderId,
            senderName = tx.senderName,
            giftTransactionId = tx.transactionId,
            giftId = tx.giftId,
            giftName = tx.giftName,
            giftCoinValue = tx.totalCoins,
            isLuckyGift = isLucky
          )
          val updatedReceiver = receiver.copy(charmScore = receiver.charmScore + tx.totalCoins)
          database.userDao().updateUser(updatedReceiver)
          if (_currentUser.value?.id == updatedReceiver.id) {
            _currentUser.value = updatedReceiver
          }
          cloudSyncEngine.writers.updateUserProfiles(updatedReceiver)
        }
      },
      onActiveRoomSynced = { room ->
        if (_currentRoom.value?.id == room.id) {
          _currentRoom.value = room
        }
      },
      onRoomGiftEventReceived = { event ->
        giftEngine.emitRoomGiftAnimation(event)
      },
      onRoomEmojiEventReceived = { event ->
        emojiEngine.onIncomingCloudEmojiEvent(event)
      },
      onRoomEntryEventReceived = { event ->
        _roomEntryEvents.tryEmit(event)
      },
      onParticipantLeftRoom = { roomId, leftUserId ->
        emojiEngine.clearUserReactions(roomId, leftUserId)
      },
      onOutgoingCoupleRequestAccepted = { req ->
        coupleAndMentions.settleAcceptedOutgoingCoupleRequest(req)
      }
    )
  }

  val mediaManager: LivoCloudMediaManager by lazy {
    LivoCloudMediaManager(
      context = context,
      firestoreProvider = { cloudSyncEngine.firestoreOrNull() },
      authUidProvider = { cloudSyncEngine.authenticatedUidOrNull() }
    )
  }

  val presenceManager: PresenceManager by lazy {
    PresenceManager(
      context = context,
      firestoreProvider = { cloudSyncEngine.firestoreOrNull() },
      authUidProvider = { cloudSyncEngine.authenticatedUidOrNull() ?: _currentUser.value?.id },
      getCurrentRoomInfo = { _currentRoom.value?.let { it.title to it.roomNumber } },
      getCurrentRoomId = { _currentRoom.value?.id }
    )
  }

  val gameWalletEngine: com.example.data.arcade.LivoGameWalletEngine by lazy {
    com.example.data.arcade.LivoGameWalletEngine(
      context = context,
      database = database,
      repositoryProvider = { this }
    )
  }

  val luckyBagEngine: LuckyBagEngine by lazy {
    LuckyBagEngine(
      context = context,
      database = database
    )
  }

  val giftEngine: GiftSystemEngine by lazy {
    GiftSystemEngine(
      database = database,
      getCurrentUser = { _currentUser.value },
      getActivePanelTypesForUser = { uid ->
        val active = database.panelDao().observeActiveAssignmentsForUser(uid).firstOrNull().orEmpty()
        active.mapNotNull { runCatching { PanelType.valueOf(it.panelType) }.getOrNull() }.toSet()
      },
      cloudWriters = { cloudSyncEngine.writers }
    )
  }

  val gamesEngine: RoomGamesEngine by lazy {
    RoomGamesEngine(
      database = database,
      getCurrentUser = { _currentUser.value },
      onUserMutated = { mutatedId ->
        if (_currentUser.value?.id == mutatedId) {
          _currentUser.value = database.userDao().getUserById(mutatedId)
        }
      },
      cloudWriters = { cloudSyncEngine.writers },
      onGreedyCatStarted = { roomId, sessionId ->
        greedyCat.markStartNotified(roomId, sessionId)
      }
    )
  }

  val greedyCat: GreedyCatEngine by lazy {
    GreedyCatEngine(
      database = database,
      getCurrentUser = { _currentUser.value },
      onUserMutated = { mutatedId ->
        if (_currentUser.value?.id == mutatedId) {
          _currentUser.value = database.userDao().getUserById(mutatedId)
        }
      },
      cloudWriters = { cloudSyncEngine.writers }
    )
  }

  val enterprise: EnterpriseManagementEngine by lazy {
    EnterpriseManagementEngine(
      context = context,
      database = database,
      getCurrentUser = { _currentUser.value },
      onUserMutated = { mutatedId ->
        if (_currentUser.value?.id == mutatedId) {
          _currentUser.value = database.userDao().getUserById(mutatedId)
        }
      },
      cloudWriters = { cloudSyncEngine.writers }
    )
  }

  val roomAgencyPayouts: RoomAndAgencyPayoutEngine by lazy {
    RoomAndAgencyPayoutEngine(
      database = database,
      coinEconomy = coinEconomy,
      cloudWriters = { cloudSyncEngine.writers }
    )
  }

  val roomEngine: RoomRepositoryEngine by lazy {
    RoomRepositoryEngine(
      context = context,
      database = database,
      voiceEngine = voiceEngine,
      getCurrentUser = { _currentUser.value },
      getCurrentRoom = { _currentRoom.value },
      setCurrentRoom = { _currentRoom.value = it },
      getPeriodStartMillis = { period, now -> getPeriodStartMillis(period, now) },
      cloudWriters = { cloudSyncEngine.writers }
    )
  }

  val vipEntitlements: VipEntitlementRepository by lazy {
    VipEntitlementRepository(context)
  }

  val regionEngine: RegionRepository by lazy {
    RegionRepository(
      context = context,
      database = database,
      getCurrentUser = { _currentUser.value },
      onUserMutated = { mutatedId ->
        if (_currentUser.value?.id == mutatedId) {
          _currentUser.value = database.userDao().getUserById(mutatedId)
        }
      },
      cloudWriters = { cloudSyncEngine.writers },
      onLookupRemoteUserByLivoId = { livoId ->
        cloudSyncEngine.queryUserByLivoIdFromCloud(livoId)
      }
    )
  }

  val coinEconomy: CoinEconomyEngine by lazy {
    CoinEconomyEngine(
      context = context,
      database = database,
      getCurrentUser = { _currentUser.value },
      onUserMutated = { mutatedId ->
        if (_currentUser.value?.id == mutatedId) {
          _currentUser.value = database.userDao().getUserById(mutatedId)
        }
      },
      vipEngineProvider = { vip },
      assetsEngineProvider = { managerAssets },
      cloudWriters = { cloudSyncEngine.writers }
    )
  }

  val vip: VipEngine by lazy {
    VipEngine(
      database = database,
      getCurrentUser = { _currentUser.value },
      onUserMutated = { mutatedId ->
        if (_currentUser.value?.id == mutatedId) {
          _currentUser.value = database.userDao().getUserById(mutatedId)
        }
      },
      cloudWriters = { cloudSyncEngine.writers },
      entitlements = vipEntitlements,
      coinEconomyProvider = { coinEconomy }
    )
  }

  val cp: CpEngine by lazy {
    CpEngine(
      database = database,
      getCurrentUser = { _currentUser.value },
      getPeriodStartMillis = { period, now -> getPeriodStartMillis(period, now) },
      cloudWriters = { cloudSyncEngine.writers }
    )
  }

  val banners: BannerEngine by lazy {
    BannerEngine(
      database = database,
      getCurrentUser = { _currentUser.value },
      cloudWriters = { cloudSyncEngine.writers }
    )
  }

  val roomMusic: RoomMusicEngine by lazy {
    RoomMusicEngine(
      context = context,
      database = database,
      getCurrentUser = { _currentUser.value },
      cloudWriters = { cloudSyncEngine.writers },
      voiceEngine = voiceEngine
    )
  }

  val emojiEngine: EmojiReactionEngine by lazy {
    EmojiReactionEngine(
      database = database,
      getCurrentUser = { _currentUser.value },
      roomEngineProvider = { roomEngine },
      cloudWriters = { cloudSyncEngine.writers }
    )
  }

  val aiStudioService: com.example.data.ai.OfficialAiAssetStudioService by lazy {
    com.example.data.ai.OfficialAiAssetStudioService()
  }

  val managerAssets: ManagerAssetsEngine by lazy {
    ManagerAssetsEngine(
      database = database,
      mediaManager = mediaManager,
      getCurrentUser = { _currentUser.value },
      onUserMutated = { mutatedId ->
        if (_currentUser.value?.id == mutatedId) {
          _currentUser.value = database.userDao().getUserById(mutatedId)
        }
      },
      cloudWriters = { cloudSyncEngine.writers },
      appContext = context,
      aiService = aiStudioService,
      coinEconomyProvider = { coinEconomy }
    )
  }

  val roleAssets: RoleBasedAssetEngine by lazy {
    RoleBasedAssetEngine(
      database = database,
      getCurrentUser = { _currentUser.value },
      onUserMutated = { mutatedId ->
        if (_currentUser.value?.id == mutatedId) {
          _currentUser.value = database.userDao().getUserById(mutatedId)
        }
      },
      cloudWriters = { cloudSyncEngine.writers },
      coinEconomyProvider = { coinEconomy }
    )
  }

  val charmWealthLevels: CharmWealthLevelEngine by lazy {
    CharmWealthLevelEngine(
      database = database,
      assetsEngine = managerAssets,
      getCurrentUser = { _currentUser.value },
      cloudWriters = { cloudSyncEngine.writers }
    )
  }

  val agencyLevels: AgencyLevelRepository by lazy {
    AgencyLevelRepository.get(context)
  }

  val rocketLaunch: RocketLaunchRepository by lazy {
    RocketLaunchRepository.get(context)
  }

  val topRoomLeaderboard: TopRoomLeaderboardRepository by lazy {
    TopRoomLeaderboardRepository.get(context)
  }

  val luckyGiftConfig: LuckyGiftConfigRepository by lazy {
    LuckyGiftConfigRepository.get(context)
  }

  val rankingConfig: RankingConfigRepository by lazy {
    RankingConfigRepository.get(context)
  }

  val cpRanking: CpRankingRepository by lazy {
    CpRankingRepository.get(context)
  }

  fun observeActiveRoomsForRanking(): Flow<List<RoomEntity>> =
    database.roomDao().observeActiveRooms()

  suspend fun distributeYesterdayCpRewards(
    rankedYesterdayPairs: List<CpRankedPair>,
    periodKey: String
  ): Result<Int> = cpRanking.distributeDailyCpRewards(
    database = database,
    rankedYesterdayPairs = rankedYesterdayPairs,
    actor = _currentUser.value,
    periodKey = periodKey
  )

  val coupleAndMentions: CoupleAndMentionEngine by lazy {
    CoupleAndMentionEngine(
      database = database,
      getCurrentUser = { _currentUser.value },
      cloudWriters = { cloudSyncEngine.writers }
    )
  }

  val themeAndLanguage: ThemeAndLanguageEngine by lazy {
    ThemeAndLanguageEngine(
      context = context,
      database = database,
      getCurrentUser = { _currentUser.value },
      cloudWriters = { cloudSyncEngine.writers }
    )
  }

  val multiAuth: MultiAuthEngine by lazy {
    MultiAuthEngine(
      context = context,
      database = database,
      getCurrentUser = { _currentUser.value },
      onLocalUserAuthenticated = { user ->
        _currentUser.value = user
        syncWalletForUser(user.id)
        roomEngine.syncAudioSettingsOnLogin(user.id)
      },
      cloudWriters = { cloudSyncEngine.writers }
    )
  }

  val superAdmin: SuperAdminControlEngine by lazy {
    SuperAdminControlEngine(
      context = context,
      database = database,
      getCurrentUser = { _currentUser.value },
      onUserMutated = { mutatedId ->
        if (_currentUser.value?.id == mutatedId) {
          _currentUser.value = database.userDao().getUserById(mutatedId)
        }
      },
      onRoomMutated = { mutatedRoomId ->
        if (_currentRoom.value?.id == mutatedRoomId) {
          _currentRoom.value = database.roomDao().getRoomById(mutatedRoomId)
        }
      },
      cloudWriters = { cloudSyncEngine.writers }
    )
  }

  private val _currentRoom = MutableStateFlow<RoomEntity?>(null)
  val currentRoom: StateFlow<RoomEntity?> = _currentRoom.asStateFlow()

  private val _currentRoomJoinedAtMillis = MutableStateFlow(0L)
  val currentRoomJoinedAtMillis: StateFlow<Long> = _currentRoomJoinedAtMillis.asStateFlow()

  private val _roomsInitialized = MutableStateFlow(false)
  val roomsInitialized: StateFlow<Boolean> = _roomsInitialized.asStateFlow()

  private var heartbeatJob: Job? = null
  private var activeHostSessionId: String? = null
  @Volatile private var currentRoomSessionUserId: String? = null
  @Volatile private var hasExplicitlyLoggedOut: Boolean = false

  fun isExplicitlyLoggedOut(): Boolean = hasExplicitlyLoggedOut

  fun isUserAlreadyInActiveRoomSession(roomId: String): Boolean {
    val uid = _currentUser.value?.id ?: return false
    return _currentRoom.value?.id == roomId && currentRoomSessionUserId == uid
  }

  val activeRooms: Flow<List<RoomEntity>> = database.roomDao().observeActiveRooms()
  val totalUnreadMessages: Flow<Int> = database.messageDao().observeTotalUnreadCount().map { it ?: 0 }

  fun observeActiveRoomsPaged(limit: Int): Flow<List<RoomEntity>> =
    database.roomDao().observeActiveRoomsPaged(limit)

  fun observeRoomById(roomId: String): Flow<RoomEntity?> =
    database.roomDao().observeRoomById(roomId)

  fun observeConnectedParticipants(roomId: String): Flow<List<RoomParticipantEntity>> =
    database.roomDao().observeConnectedParticipants(roomId)

  suspend fun getRoomById(roomId: String): RoomEntity? = withContext(Dispatchers.IO) {
    database.roomDao().getRoomById(roomId)
  }

  suspend fun getRoomByNumber(roomNumber: Long): RoomEntity? = withContext(Dispatchers.IO) {
    database.roomDao().getAllRooms().firstOrNull {
      (it.roomNumber == roomNumber || it.ownerLivoId == roomNumber) && it.isActive && it.status == "ACTIVE"
    }
  }

  suspend fun getRoomForUser(user: UserEntity): RoomEntity? = withContext(Dispatchers.IO) {
    user.ownedRoomId?.let { database.roomDao().getRoomById(it) }
      ?: database.roomDao().getRoomByOwnerAnyStatus(user.id)
      ?: database.roomDao().getRoomByNumberOrOwnerLivoId(user.livoId)
  }

  /**
   * Migrates existing rooms so every room's roomNumber strictly equals its owner's livoId
   * without deleting any rooms, seats, or messages.
   */
  suspend fun syncRoomNumbersWithOwnerLivoIds(): Int = withContext(Dispatchers.IO) {
    val rooms = database.roomDao().getAllRooms()
    var migratedCount = 0
    for (room in rooms) {
      val owner = database.userDao().getUserById(room.ownerId)
      val targetLivoId = owner?.livoId?.takeIf { it > 0L } ?: room.ownerLivoId.takeIf { it > 0L } ?: continue
      val needsRoomUpdate = room.roomNumber != targetLivoId || room.ownerLivoId != targetLivoId
      if (needsRoomUpdate) {
        val updated = room.copy(
          roomNumber = targetLivoId,
          ownerLivoId = targetLivoId,
          ownerCountryFlag = room.ownerCountryFlag.ifBlank { owner?.countryFlag.orEmpty() }
        )
        database.roomDao().updateRoom(updated)
        runCatching {
          cloudSyncEngine.writers.updateRoomFields(
            roomId = room.id,
            updates = mapOf(
              "roomNumber" to targetLivoId,
              "ownerLivoId" to targetLivoId
            )
          )
        }
        migratedCount++
      }
    }
    migratedCount
  }

  suspend fun refreshHomeRooms(): Boolean = withContext(Dispatchers.IO) {
    val synced = cloudSyncEngine.refreshActiveRoomsFromCloud()
    runCatching { syncRoomNumbersWithOwnerLivoIds() }
    detectAndCleanupInactiveRooms()
    banners.pruneExpiredBanners()
    synced
  }

  val giftCategories = listOf("Luxury", "Special", "Event", "Exclusive")

  // Virtual Gifts Catalog (4 active categories, preserving all existing gift IDs)
  val giftCatalog = listOf(
    GiftItem("gift_rose", "Rose", 10, "🌹", "Special", "SPARKLE"),
    GiftItem("gift_coffee", "Warm Coffee", 50, "☕", "Special", "SPARKLE"),
    GiftItem("gift_lollipop", "Sweet Pop", 80, "🍭", "Special", "SPARKLE"),
    GiftItem("gift_heart", "Crystal Heart", 150, "💖", "Event", "HEART_BURST"),
    GiftItem("gift_kiss", "Sweet Kiss", 300, "💋", "Event", "HEART_BURST"),
    GiftItem("gift_bouquet", "Love Bouquet", 999, "💐", "Event", "PETALS"),
    GiftItem("gift_headphones", "Gold Headset", 800, "🎧", "Luxury", "WAVE"),
    GiftItem("gift_diamond_star", "Starlight Gem", 1500, "💎", "Luxury", "SHINE"),
    // Luxury
    GiftItem("gift_ring", "Diamond Ring", 500, "💍", "Luxury", "SHINE"),
    GiftItem("gift_car", "Sports Car", 2000, "🏎️", "Luxury", "SPEED"),
    GiftItem("gift_crown", "Royal Crown", 10000, "👑", "Luxury", "CORONATION"),
    // Special
    GiftItem("gift_mic", "Magic Mic", 100, "🎙️", "Special", "WAVE"),
    GiftItem("gift_fireworks", "Sky Fireworks", 3500, "🎆", "Special", "BURST"),
    // Event
    GiftItem("gift_trophy", "Party Trophy", 2500, "🏆", "Event", "CORONATION"),
    GiftItem("gift_party_cake", "Celebration Cake", 1200, "🎂", "Event", "BURST"),
    // Exclusive
    GiftItem("gift_yacht", "Super Yacht", 15000, "🛥️", "Exclusive", "OCEAN"),
    GiftItem("gift_rocket", "Space Rocket", 28000, "🚀", "Exclusive", "LAUNCH"),
    GiftItem("gift_galaxy_castle", "Galaxy Castle", 50000, "🏰", "Exclusive", "CORONATION")
  )

  // Recharge packages: Official rate 1 USD = 400,000 Coins
  val rechargePackages = listOf(
    RechargePackage("pkg_1", 1.00, 400000, 0, isPopular = true),
    RechargePackage("pkg_2", 2.00, 800000, 0),
    RechargePackage("pkg_3", 5.00, 2000000, 0),
    RechargePackage("pkg_4", 10.00, 4000000, 0),
    RechargePackage("pkg_5", 25.00, 10000000, 0),
    RechargePackage("pkg_6", 50.00, 20000000, 0),
    RechargePackage("pkg_7", 100.00, 40000000, 0)
  )

  // Verified Payment Providers for In-App Checkout
  val paymentProviders = listOf(
    PaymentProvider(
      id = "google_play",
      name = "Google Play In-App Billing",
      iconEmoji = "🟢",
      badgeText = "Official & Instant",
      description = "Verified Google Play Store in-app purchase with 1-tap security token"
    ),
    PaymentProvider(
      id = "card",
      name = "Credit / Debit Card",
      iconEmoji = "💳",
      badgeText = "Visa / Mastercard",
      description = "Secure 256-bit encrypted card checkout with fraud protection"
    ),
    PaymentProvider(
      id = "paypal",
      name = "PayPal Express",
      iconEmoji = "🅿️",
      badgeText = "Buyer Protected",
      description = "Fast one-click checkout via verified PayPal balance or linked bank"
    ),
    PaymentProvider(
      id = "crypto_usdt",
      name = "USDT / Crypto Pay (TRC-20)",
      iconEmoji = "🌐",
      badgeText = "Zero Gas / Instant",
      description = "Instant decentralized blockchain settlement on TRON or BSC"
    ),
    PaymentProvider(
      id = "upi_fast",
      name = "Fast Bank / UPI Transfer",
      iconEmoji = "⚡",
      badgeText = "Instant Bank",
      description = "Direct instant clearing bank gateway"
    )
  )

  // Lucky Gifts Catalog (500 Coins: 100 Diamonds receiver, 100 Coins commission, 300 Coins promo pool)
  val luckyGiftCatalog = listOf(
    LuckyGiftItem(
      id = "lucky_clover",
      name = "Lucky Clover",
      coinPrice = 500L,
      iconEmoji = "🍀",
      receiverDiamondReward = 100L,
      platformCommissionCoins = 100L,
      promotionalPoolAllocationCoins = 300L,
      senderXpReward = 50L,
      charmPoints = 500L,
      wealthPoints = 500L,
      animationKey = "LUCKY_BURST"
    ),
    LuckyGiftItem(
      id = "lucky_star",
      name = "Lucky Star",
      coinPrice = 1000L,
      iconEmoji = "⭐",
      receiverDiamondReward = 200L,
      platformCommissionCoins = 200L,
      promotionalPoolAllocationCoins = 600L,
      senderXpReward = 100L,
      charmPoints = 1000L,
      wealthPoints = 1000L,
      animationKey = "LUCKY_BURST"
    ),
    LuckyGiftItem(
      id = "lucky_dragon",
      name = "Golden Lucky Dragon",
      coinPrice = 5000L,
      iconEmoji = "🐉",
      receiverDiamondReward = 1000L,
      platformCommissionCoins = 1000L,
      promotionalPoolAllocationCoins = 3000L,
      senderXpReward = 500L,
      charmPoints = 5000L,
      wealthPoints = 5000L,
      animationKey = "LUCKY_DRAGON"
    )
  )


  // Avatar frames catalog
  val availableFrames = listOf(
    FrameItem("frame_none", "Default", null, 0x00000000, 0x00000000, "No decoration"),
    FrameItem("frame_vip_gold", "VIP Gold", UserRole.USER, 0xFFF59E0BL, 0xFFFCD34DL, "Sparkling golden crest"),
    FrameItem("frame_neon_cyber", "Cyber Neon", UserRole.HOST, 0xFF06B6D4L, 0xFF3B82F6L, "Futuristic cyber soundwave"),
    FrameItem("frame_royal_crystal", "Royal Crown", UserRole.MANAGER, 0xFF8B5CF6L, 0xFFEC4899L, "Imperial crystal aura"),
    FrameItem("frame_super_admin", "Super Admin Elite", UserRole.SUPER_ADMIN, 0xFFEF4444L, 0xFFF59E0BL, "Supreme executive badge")
  )

  init {
    repoScope.launch {
      try {
        seedInitialDataIfNeeded()
        vip.ensureDefaultsSeeded()
        cp.ensureDefaultsSeeded()
        giftEngine.ensureDefaultsSeeded(giftCatalog, luckyGiftCatalog)
        gamesEngine.ensureDefaultsSeeded()
        greedyCat.ensureDefaultsSeeded()
        banners.ensureInitialBannerSeeded()
        managerAssets.ensureSeeded()
        roleAssets.ensureDefaultsSeeded()
        charmWealthLevels.ensureSeeded()
        themeAndLanguage.ensureSeeded()
        multiAuth.ensureSeeded()
        cleanUpLegacyDemoData()
        detectAndCleanupInactiveRooms()
        enterprise.evaluatePanelExpirations()
        vip.evaluateExpirations()
        runCatching { roomAgencyPayouts.evaluateDuePayouts() }
        restoreLatestSession()
        // Lightweight midnight scheduler for Daily 2% Agency Owner & Saturday 12:00 AM 1% Room Owner payouts
        repoScope.launch {
          while (true) {
            val nowMs = System.currentTimeMillis()
            val nextMidnightMs = RoomAndAgencyPayoutEngine.nextDailyMidnightMillis(nowMs)
            val waitMs = (nextMidnightMs - nowMs + 2_500L).coerceAtLeast(30_000L)
            kotlinx.coroutines.delay(waitMs)
            runCatching { roomAgencyPayouts.evaluateDuePayouts() }
          }
        }
      } finally {
        _roomsInitialized.value = true
      }
    }
  }

  // ==========================================================================
  // Session & Authentication
  // ==========================================================================
  suspend fun restoreLatestSession() {
    if (FirestoreAuthManager.isFirebaseInitialized(context)) {
      val activeFbUser = FirestoreAuthManager.currentFirebaseUserOrNull(context)
      if (activeFbUser != null) {
        bindAuthenticatedFirebaseUser(activeFbUser)
        return
      }
      val localMultiAuthId = multiAuth.activeLocalSessionUserId.value
      if (!localMultiAuthId.isNullOrBlank()) {
        val localUser = database.userDao().getUserById(localMultiAuthId)
        if (localUser != null && !localUser.isBanned) {
          _currentUser.value = localUser
          syncWalletForUser(localUser.id)
          roomEngine.syncAudioSettingsOnLogin(localUser.id)
          return
        }
      }
      _currentUser.value = null
      return
    }
    // Strict login gate: never auto-login into any account (including Official Owner) without signing in
    val localMultiAuthId = multiAuth.activeLocalSessionUserId.value
    if (!hasExplicitlyLoggedOut && !localMultiAuthId.isNullOrBlank()) {
      val localUser = database.userDao().getUserById(localMultiAuthId)
      if (localUser != null && !localUser.isBanned) {
        _currentUser.value = localUser
        syncWalletForUser(localUser.id)
        roomEngine.syncAudioSettingsOnLogin(localUser.id)
        return
      }
    }
    _currentUser.value = null
  }

  suspend fun bindAuthenticatedFirebaseUser(
    firebaseUser: FirebaseUser,
    forceRetry: Boolean = false
  ): UserEntity? = withContext(Dispatchers.IO) {
    firebaseBindMutex.withLock {
      if (!forceRetry &&
        _currentUser.value?.id == firebaseUser.uid &&
        _accountSyncState.value is AccountSyncState.Success
      ) {
        return@withLock _currentUser.value
      }

      _accountSyncState.value = AccountSyncState.Syncing("Connecting to Firestore...")
      try {
        val user = cloudSyncEngine.fetchOrCreateCloudUser(firebaseUser) { stage ->
          _accountSyncState.value = AccountSyncState.Syncing(stage)
        }
        if (user == null) {
          _accountSyncState.value = AccountSyncState.Error(
            stage = "fetchOrCreateCloudUser",
            errorCode = "NULL_PROFILE",
            message = "MILO user profile could not be initialized."
          )
          return@withLock null
        }

        _accountSyncState.value = AccountSyncState.Syncing("Finalizing local session...")
        syncWalletForUser(user.id)
        roomEngine.syncAudioSettingsOnLogin(user.id)

        // Secondary enterprise/audit writes are bounded by a timeout so they never hang the sync screen
        runCatching {
          withTimeout(8_000L) {
            if (user.role == UserRole.OFFICIAL) {
              enterprise.ensureOwnerPanelBootstrapped(user)
              database.socialDao().insertAuditLog(
                AuditLogEntity(
                  actorId = user.id,
                  actorName = user.nickname,
                  actorRole = user.role.displayName,
                  action = "OFFICIAL_PANEL_BOOTSTRAPPED",
                  targetType = "ENTERPRISE_PANEL",
                  targetId = "PNL-L1-OWNER",
                  details = "Verified Official session activated for MILO ID ${user.livoId}"
                )
              )
            }
            enterprise.recordLoginSession(user, isSuccess = true)
            multiAuth.bindGoogleSessionRecord(user)
          }
        }.onFailure { secondaryErr ->
          if (secondaryErr is CancellationException && secondaryErr !is TimeoutCancellationException) {
            throw secondaryErr
          }
          Log.w("LivoRepository", "Non-fatal secondary session sync warning: ${secondaryErr.message}")
        }

        _currentUser.value = user
        _accountSyncState.value = AccountSyncState.Success
        cloudSyncEngine.startCloudSync(user.id, user.email)
        EffectManagementRepository.get(context).bindAndStartSync(user.id)
        if (user.role == UserRole.OFFICIAL) {
          repoScope.launch {
            runCatching { withTimeout(10_000L) { banners.syncAllBannersToCloud() } }
          }
        }
        user
      } catch (e: TimeoutCancellationException) {
        val err = buildSyncError("Firestore sync timeout", e)
        _accountSyncState.value = err
        Log.e("LivoRepository", "Account sync timed out [${err.errorCode}] at ${err.stage}: ${err.message}", e)
        null
      } catch (e: CancellationException) {
        throw e
      } catch (t: Throwable) {
        val err = buildSyncError("Account sync", t)
        _accountSyncState.value = err
        Log.e("LivoRepository", "Account sync failed [${err.errorCode}] at ${err.stage}: ${err.message}", t)
        null
      }
    }
  }

  suspend fun logoutWithFirebaseAuth(callerContext: Context) {
    hasExplicitlyLoggedOut = true
    val credentialManager = CredentialManager.create(callerContext)
    multiAuth.clearLocalAuthSession()
    _accountSyncState.value = AccountSyncState.Idle
    FirestoreAuthManager.signOut(
      context = callerContext,
      credentialManager = credentialManager,
      onBeforeSignOut = {
        val current = _currentUser.value
        leaveCurrentRoomSuspending()
        if (current != null) {
          val offline = current.copy(isOnline = false)
          database.roomDao().removeParticipantsForUser(current.id)
          database.userDao().updateUser(offline)
          runCatching {
            withTimeout(4_000L) {
              cloudSyncEngine.writers.updateUserProfiles(offline)
            }
          }
        }
        cloudSyncEngine.stopCloudSync()
        _currentUser.value = null
      }
    )
  }

  suspend fun loginWithGoogle(
    email: String,
    displayName: String,
    avatarUrl: String?,
    googleSubId: String? = null
  ): UserEntity = withContext(Dispatchers.IO) {
    // 1. Check permanent Google Subject Identifier link first
    val linkedUser = if (!googleSubId.isNullOrBlank()) {
      database.userDao().getUserByGoogleSubId(googleSubId)
    } else null

    // 2. Fallback to existing email link
    val existing = linkedUser ?: database.userDao().getUserByEmail(email)

    val user = if (existing != null) {
      existing.copy(
        nickname = displayName.ifBlank { existing.nickname },
        avatarUrl = avatarUrl ?: existing.avatarUrl,
        googleSubId = googleSubId ?: existing.googleSubId,
        isOnline = true
      )
    } else {
      val generatedLivoId = 10000000L + Random.nextInt(90000000)
      val isOfficialUser = email.equals("shahrozmaher01@gmail.com", ignoreCase = true)
      UserEntity(
        id = UUID.randomUUID().toString(),
        livoId = generatedLivoId,
        email = email,
        nickname = displayName.trim().ifBlank { email.substringBefore("@").ifBlank { "User" } },
        avatarUrl = avatarUrl ?: "",
        countryCode = "",
        countryName = "",
        countryFlag = "",
        profileCompleted = isOfficialUser,
        googleSubId = googleSubId,
        role = if (isOfficialUser) {
          UserRole.OFFICIAL
        } else {
          UserRole.USER
        },
        level = 1,
        experiencePoints = 0
      )
    }
    val prevUserId = _currentUser.value?.id
    if (prevUserId != null && prevUserId != user.id && _currentRoom.value != null) {
      heartbeatJob?.cancel()
      heartbeatJob = null
      voiceEngine.leaveRoomVoice()
      webSocketClient.disconnect()
      _currentRoom.value = null
      _currentRoomJoinedAtMillis.value = 0L
      currentRoomSessionUserId = null
    }
    database.userDao().insertUser(user)
    if (user.role == UserRole.OFFICIAL) {
      enterprise.ensureOwnerPanelBootstrapped(user)
    }
    enterprise.recordLoginSession(user, isSuccess = true)
    _currentUser.value = user
    syncWalletForUser(user.id)
    roomEngine.syncAudioSettingsOnLogin(user.id)
    user
  }


  suspend fun switchAccount(targetUserId: String) = withContext(Dispatchers.IO) {
    val user = database.userDao().getUserById(targetUserId)
    if (user != null) {
      _currentUser.value = user
      syncWalletForUser(user.id)
      roomEngine.syncAudioSettingsOnLogin(user.id)
    }
  }

  suspend fun getAvailableAccounts(): List<UserEntity> = withContext(Dispatchers.IO) {
    database.userDao().observeAllUsers().firstOrNull() ?: emptyList()
  }

  fun observeAllUsers(): kotlinx.coroutines.flow.Flow<List<UserEntity>> =
    database.userDao().observeAllUsers()

  fun observeUserById(userId: String): kotlinx.coroutines.flow.Flow<UserEntity?> =
    database.userDao().observeUserById(userId)

  fun logout() {
    hasExplicitlyLoggedOut = true
    leaveCurrentRoom()
    val current = _currentUser.value
    if (current != null) {
      repoScope.launch {
        database.roomDao().removeParticipantsForUser(current.id)
        database.userDao().updateUser(current.copy(isOnline = false))
      }
    }
    _currentUser.value = null
  }

  // ==========================================================================
  // User Management
  // ==========================================================================
  suspend fun encodeImageWithPreset(
    uri: Uri,
    preset: com.example.data.media.LivoImagePreset
  ): Result<com.example.data.media.EncodedImageResult> = mediaManager.encodeImageWithPreset(uri, preset)

  suspend fun uploadImageToCloudStorage(
    uri: Uri,
    folder: String,
    prefix: String = "img"
  ): Result<String> = mediaManager.uploadImageToCloudStorage(uri, folder, prefix)

  private fun isValidImageSource(url: String): Boolean {
    val clean = url.trim()
    return clean.startsWith("https://", ignoreCase = true) ||
      clean.startsWith("data:image/", ignoreCase = true) ||
      clean.startsWith("livo-media://", ignoreCase = true) ||
      com.example.data.media.LivoImageProcessor.isBase64ImageSource(clean)
  }

  suspend fun uploadAndSaveProfileAvatar(croppedUri: Uri): Result<String> = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val encoded = mediaManager.encodeImageWithPreset(croppedUri, com.example.data.media.LivoImagePreset.PROFILE_PHOTO)
      .getOrElse { return@withContext Result.failure(it) }
    val uploadedUrl = encoded.dataUri
    updateUserProfile(
      nickname = user.nickname,
      bio = user.bio,
      avatarUrl = uploadedUrl,
      countryCode = user.countryCode,
      countryName = user.countryName,
      countryFlag = user.countryFlag
    )
    Result.success(uploadedUrl)
  }

  suspend fun completeInitialProfileSetup(
    fullName: String,
    country: LivoCountry,
    avatarUri: Uri?,
    phoneCountry: LivoCountry? = null,
    verifiedPhoneE164: String? = null,
    initialPassword: String? = null,
    gender: String = "unspecified",
    dateOfBirth: String = "",
    inviteCode: String = "",
    allowEmptyAvatar: Boolean = false
  ): Result<UserEntity> = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Authentication required."))
    val cleanName = fullName.trim()
    if (cleanName.length < 2) {
      return@withContext Result.failure(IllegalArgumentException("Please enter your full name (at least 2 characters)."))
    }
    if (country.code.isBlank() || country.name.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("Please select your country."))
    }

    val finalAvatarUrl = if (avatarUri != null) {
      mediaManager.encodeImageWithPreset(avatarUri, com.example.data.media.LivoImagePreset.PROFILE_PHOTO)
        .getOrElse { return@withContext Result.failure(it) }
        .dataUri
    } else if (isValidImageSource(user.avatarUrl) || isValidImageSource(user.photoBase64)) {
      user.avatarUrl.ifBlank { user.photoBase64 }
    } else if (allowEmptyAvatar) {
      user.avatarUrl
    } else {
      return@withContext Result.failure(IllegalArgumentException("Please select and crop a profile picture."))
    }

    val effectivePhone = verifiedPhoneE164?.trim()?.takeIf { LivoCountries.isValidE164(it) }
      ?: user.phoneNumber.trim().takeIf { LivoCountries.isValidE164(it) }
      ?: ""
    if (effectivePhone.isNotBlank() && multiAuth.isPhoneAlreadyRegistered(effectivePhone, excludeUserId = user.id)) {
      return@withContext Result.failure(IllegalStateException("This phone number is already registered to another account."))
    }
    val effectivePhoneCountryCode = phoneCountry?.code?.takeIf { it.isNotBlank() }
      ?: user.phoneCountryCode.takeIf { it.isNotBlank() }
      ?: if (effectivePhone.isNotBlank()) country.code else ""

    val cleanGender = when (gender.trim().lowercase()) {
      "male" -> "male"
      "female" -> "female"
      else -> user.gender.ifBlank { "unspecified" }
    }
    val cleanDob = dateOfBirth.trim().ifBlank { user.dateOfBirth }
    val cleanInvite = inviteCode.trim().take(24)
    if (cleanInvite.isNotBlank()) {
      context.getSharedPreferences("livo_onboarding_prefs", Context.MODE_PRIVATE)
        .edit()
        .putString("invite_code_${user.id}", cleanInvite)
        .apply()
    }

    val lockedCountryCode = if (user.regionLocked) user.countryCode else country.code
    val lockedCountryName = if (user.regionLocked) user.countryName else country.name
    val lockedCountryFlag = if (user.regionLocked) user.countryFlag else country.flag
    val resolvedRegion = if (!user.regionLocked) RegionCountryCatalog.regionForCountry(country.code) else null

    val updated = user.copy(
      nickname = cleanName,
      avatarUrl = finalAvatarUrl,
      photoBase64 = if (finalAvatarUrl.startsWith("data:image/", ignoreCase = true)) finalAvatarUrl else user.photoBase64,
      gender = cleanGender,
      dateOfBirth = cleanDob,
      countryCode = lockedCountryCode,
      countryName = lockedCountryName,
      countryFlag = lockedCountryFlag,
      regionCode = if (user.regionLocked) user.regionCode else resolvedRegion?.code ?: user.regionCode,
      regionName = if (user.regionLocked) user.regionName else resolvedRegion?.displayName ?: user.regionName,
      regionLocked = true,
      regionLockedAt = if (user.regionLockedAt > 0L) user.regionLockedAt else System.currentTimeMillis(),
      phoneNumber = effectivePhone,
      phoneCountryCode = effectivePhoneCountryCode,
      profileCompleted = true
    )
    database.userDao().updateUser(updated)
    _currentUser.value = updated
    database.roomDao().updateSeatProfileForUser(updated.id, updated.nickname, updated.avatarUrl, updated.equippedFrameId)
    database.roomDao().updateParticipantProfileForUser(updated.id, updated.nickname, updated.avatarUrl)
    database.roomDao().updateOwnerProfileForRooms(updated.id, updated.nickname, updated.avatarUrl)

    val cloudRes = cloudSyncEngine.writers.updateUserProfiles(updated)
    if (cloudRes.isFailure) {
      return@withContext Result.failure(cloudRes.exceptionOrNull() ?: IllegalStateException("Failed to save profile to cloud."))
    }
    if (effectivePhone.isNotBlank()) {
      val fbUser = com.example.data.remote.cloud.FirestoreAuthManager.currentFirebaseUserOrNull(context)
      val authEmail = fbUser?.email?.trim()?.lowercase()?.takeIf { it.isNotBlank() && !it.endsWith("@livo.user") }
        ?: updated.email.trim().lowercase().takeIf { it.isNotBlank() && !it.endsWith("@livo.user") }
        ?: "phone.${effectivePhone.filter { it.isDigit() }}@auth.livo.internal"
      cloudSyncEngine.writers.syncPhoneAuthLookup(effectivePhone, updated.id, updated.livoId, authEmail)
    }

    val cleanPw = initialPassword.orEmpty()
    if (cleanPw.isNotEmpty()) {
      val pwRes = multiAuth.changeOrSetFirebasePassword(
        currentPassword = null,
        newPassword = cleanPw,
        confirmPassword = cleanPw
      )
      if (pwRes.isFailure) {
        return@withContext Result.failure(pwRes.exceptionOrNull() ?: IllegalStateException("Failed to set account password."))
      }
    }
    Result.success(_currentUser.value ?: updated)
  }

  suspend fun updateUserProfile(
    nickname: String,
    bio: String,
    avatarUrl: String,
    countryCode: String,
    countryName: String = "",
    countryFlag: String = "",
    profileCompleted: Boolean? = null
  ) = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext
    val cleanNickname = nickname.trim().ifBlank { user.nickname }
    val resolvedCountry = LivoCountries.findByCodeOrName(countryCode)
      ?: LivoCountries.findByCodeOrName(countryName)
    // Permanently locked region/country cannot be changed via profile edit by the user.
    val finalCode = if (user.regionLocked) user.countryCode else (resolvedCountry?.code ?: countryCode.ifBlank { user.countryCode })
    val finalName = if (user.regionLocked) user.countryName else countryName.ifBlank { resolvedCountry?.name ?: user.countryName }
    val finalFlag = if (user.regionLocked) user.countryFlag else countryFlag.ifBlank { resolvedCountry?.flag ?: user.countryFlag }
    val updated = user.copy(
      nickname = cleanNickname,
      bio = bio.trim(),
      avatarUrl = avatarUrl,
      photoBase64 = if (avatarUrl.startsWith("data:image/", ignoreCase = true)) avatarUrl else user.photoBase64,
      countryCode = finalCode,
      countryName = finalName,
      countryFlag = finalFlag,
      profileCompleted = profileCompleted ?: user.profileCompleted
    )
    database.userDao().updateUser(updated)
    _currentUser.value = updated
    database.roomDao().updateSeatProfileForUser(
      userId = updated.id,
      userName = updated.nickname,
      userAvatar = updated.avatarUrl,
      equippedFrameId = updated.equippedFrameId
    )
    database.roomDao().updateParticipantProfileForUser(
      userId = updated.id,
      userName = updated.nickname,
      userAvatar = updated.avatarUrl
    )
    database.roomDao().updateOwnerProfileForRooms(
      ownerId = updated.id,
      ownerName = updated.nickname,
      ownerAvatar = updated.avatarUrl
    )
    cloudSyncEngine.writers.updateUserProfiles(updated)

    // Propagate updated display name & DP to any active voice seats & room metadata in Firestore
    val occupiedSeats = database.roomDao().getOccupiedSeatsForUser(updated.id)
    occupiedSeats.forEach { seat ->
      val room = database.roomDao().getRoomById(seat.roomId)
      val isOwnerOrAdmin = room?.ownerId == updated.id ||
        updated.role == UserRole.OFFICIAL ||
        updated.role == UserRole.SUPER_ADMIN
      cloudSyncEngine.writers.upsertRoomSeat(seat, isOwnerOrAdmin = isOwnerOrAdmin)
    }
    _currentRoom.value?.let { activeRoom ->
      if (activeRoom.ownerId == updated.id) {
        val refreshedRoom = activeRoom.copy(ownerName = updated.nickname, ownerAvatar = updated.avatarUrl)
        _currentRoom.value = refreshedRoom
        cloudSyncEngine.writers.updateRoomFields(
          activeRoom.id,
          mapOf("ownerName" to updated.nickname, "ownerAvatar" to updated.avatarUrl)
        )
      }
      cloudSyncEngine.writers.upsertRoomParticipant(
        RoomParticipantEntity(
          roomId = activeRoom.id,
          userId = updated.id,
          userLivoId = updated.livoId,
          userName = updated.nickname,
          userAvatar = updated.avatarUrl,
          lastHeartbeatAt = System.currentTimeMillis(),
          isConnected = true
        )
      )
    }
  }

  suspend fun updateUserGenderAndDob(
    gender: String,
    dateOfBirth: String,
    showDobPublicly: Boolean
  ): Result<UserEntity> = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val cleanGender = gender.trim().ifBlank { user.gender }
    val cleanDob = dateOfBirth.trim()
    val updated = user.copy(
      gender = cleanGender,
      dateOfBirth = cleanDob,
      showDobPublicly = showDobPublicly
    )
    database.userDao().updateUser(updated)
    _currentUser.value = updated
    cloudSyncEngine.writers.updateUserProfiles(updated)
    Result.success(updated)
  }

  suspend fun searchUsers(query: String): List<UserEntity> = withContext(Dispatchers.IO) {
    val clean = query.trim()
    if (clean.isBlank()) return@withContext emptyList()
    val numeric = clean.toLongOrNull() ?: -1L
    val localMatches = database.userDao().searchUsers(numeric, clean).toMutableList()
    val seenIds = localMatches.mapTo(mutableSetOf()) { it.id }

    // Match Cute / Custom IDs (current, permanent, or temporary) from cache
    val cuteMatchedUids = LivoCustomIdDisplayCache.entries.value.entries
      .filter { (_, entry) ->
        entry.currentId.contains(clean, ignoreCase = true) ||
          entry.permanentId.contains(clean, ignoreCase = true) ||
          entry.tempId.contains(clean, ignoreCase = true)
      }
      .map { it.key }
      .filter { it !in seenIds }
    for (uid in cuteMatchedUids) {
      database.userDao().getUserById(uid)?.let { u ->
        if (seenIds.add(u.id)) localMatches.add(0, u)
      }
    }

    if (numeric > 0L) {
      val cloudMatch = withTimeoutOrNull(2_500L) {
        runCatching { cloudSyncEngine.queryUserByLivoIdFromCloud(numeric) }.getOrNull()
      }
      if (cloudMatch != null && seenIds.add(cloudMatch.id)) {
        localMatches.add(0, cloudMatch)
      }
    }
    localMatches
  }

  suspend fun searchUserByLivoIdOnline(livoId: Long): UserEntity? = withContext(Dispatchers.IO) {
    database.userDao().getUserByLivoId(livoId)?.let { return@withContext it }
    cloudSyncEngine.queryUserByLivoIdFromCloud(livoId)
  }

  suspend fun getUserById(userId: String): UserEntity? = withContext(Dispatchers.IO) {
    database.userDao().getUserById(userId)
  }

  suspend fun getUserByLivoId(livoId: Long): UserEntity? = withContext(Dispatchers.IO) {
    database.userDao().getUserByLivoId(livoId)
  }

  suspend fun isFollowing(followingId: String): Boolean = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext false
    database.userDao().isFollowing(user.id, followingId) > 0
  }

  suspend fun toggleFollow(targetUserId: String) = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext
    if (user.id == targetUserId || targetUserId.isBlank()) return@withContext

    val targetUser = database.userDao().getUserById(targetUserId) ?: return@withContext
    val isFollowing = database.userDao().isFollowing(user.id, targetUserId) > 0

    if (isFollowing) {
      database.userDao().deleteFollow(user.id, targetUserId)
      val exactFollowing = database.userDao().getFollowingCount(user.id)
      val exactTargetFollowers = database.userDao().getFollowersCount(targetUserId)
      val updatedSelf = user.copy(followingCount = exactFollowing)
      val updatedTarget = targetUser.copy(followersCount = exactTargetFollowers)
      database.userDao().updateUser(updatedSelf)
      database.userDao().updateUser(updatedTarget)
      cloudSyncEngine.writers.syncFollow(user.id, targetUserId, isFollowing = false)
      cloudSyncEngine.writers.updateUserProfiles(updatedSelf)
      cloudSyncEngine.writers.updateUserProfiles(updatedTarget)
    } else {
      database.userDao().insertFollow(FollowEntity(user.id, targetUserId))
      val exactFollowing = database.userDao().getFollowingCount(user.id)
      val exactTargetFollowers = database.userDao().getFollowersCount(targetUserId)
      val updatedSelf = user.copy(followingCount = exactFollowing)
      val updatedTarget = targetUser.copy(followersCount = exactTargetFollowers)
      database.userDao().updateUser(updatedSelf)
      database.userDao().updateUser(updatedTarget)

      val notif = NotificationEntity(
        userId = targetUserId,
        title = "New Follower",
        content = "${user.nickname} started following you",
        type = "FOLLOW"
      )
      database.socialDao().insertNotification(notif)
      cloudSyncEngine.writers.syncFollow(user.id, targetUserId, isFollowing = true)
      cloudSyncEngine.writers.updateUserProfiles(updatedSelf)
      cloudSyncEngine.writers.updateUserProfiles(updatedTarget)
      cloudSyncEngine.writers.syncNotification(notif)
    }
    _currentUser.value = database.userDao().getUserById(user.id)
  }

  // ==========================================================================
  // Voice Rooms, Real-Time Online Presence & Heartbeat Detection
  // ==========================================================================
  suspend fun createRoomWithImageUpload(
    title: String,
    category: RoomCategory,
    coverImageUri: Uri,
    announcement: String,
    seatCount: Int = 8
  ): Result<RoomEntity> = withContext(Dispatchers.IO) {
    val cleanTitle = title.trim()
    if (cleanTitle.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("Room name cannot be empty."))
    }
    val uploadedDp = mediaManager.encodeImageWithPreset(coverImageUri, com.example.data.media.LivoImagePreset.ROOM_DP)
      .getOrElse { return@withContext Result.failure(it) }
      .dataUri
    runCatching {
      createRoom(
        title = cleanTitle,
        category = category,
        coverUrl = uploadedDp,
        backgroundUrl = "",
        announcement = announcement,
        seatCount = seatCount
      )
    }
  }

  suspend fun createRoom(
    title: String,
    category: RoomCategory,
    coverUrl: String,
    backgroundUrl: String,
    announcement: String,
    seatCount: Int = 8
  ): RoomEntity = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: throw IllegalStateException("Must be logged in to create a room")
    val sysSettings = database.panelDao().getSystemSettings()
    if (sysSettings != null && !user.isSuperOfficialAdmin()) {
      if (sysSettings.maintenanceMode) {
        throw IllegalStateException(sysSettings.maintenanceMessage)
      }
      if (!sysSettings.roomCreationEnabled) {
        throw IllegalStateException("Room creation is currently disabled by Super Official Admin.")
      }
      if (user.level < sysSettings.minLevelForRoomCreation) {
        throw IllegalStateException("Minimum Level ${sysSettings.minLevelForRoomCreation} required to create a room.")
      }
    }
    val trimmedTitle = title.trim()
    require(trimmedTitle.isNotBlank()) { "Room name cannot be empty" }

    // Enforce permanent single My Room per user: if owner already has a room, reopen & update it cleanly instead of duplicating
    val existingOwnRoom = user.ownedRoomId?.let { database.roomDao().getRoomById(it) }
      ?: database.roomDao().getRoomByOwnerAnyStatus(user.id)
    if (existingOwnRoom != null) {
      val nowReopen = System.currentTimeMillis()
      val resolvedDpExisting = if (coverUrl.isNotBlank()) coverUrl else existingOwnRoom.coverUrl
      val resolvedBgExisting = if (backgroundUrl.isNotBlank()) backgroundUrl else existingOwnRoom.backgroundUrl
      val reopened = existingOwnRoom.copy(
        roomNumber = if (user.livoId > 0L) user.livoId else existingOwnRoom.roomNumber,
        ownerLivoId = if (user.livoId > 0L) user.livoId else existingOwnRoom.ownerLivoId,
        title = trimmedTitle,
        category = category,
        announcement = announcement.ifBlank { existingOwnRoom.announcement },
        coverUrl = resolvedDpExisting,
        dpBase64 = if (resolvedDpExisting.startsWith("data:image/", ignoreCase = true)) resolvedDpExisting else existingOwnRoom.dpBase64,
        backgroundUrl = resolvedBgExisting,
        coverBase64 = if (resolvedBgExisting.startsWith("data:image/", ignoreCase = true)) resolvedBgExisting else existingOwnRoom.coverBase64,
        ownerCountryFlag = existingOwnRoom.ownerCountryFlag.ifBlank { user.countryFlag },
        isActive = true,
        status = "ACTIVE",
        reopenedAt = nowReopen,
        lastHeartbeatAt = nowReopen
      )
      database.roomDao().insertRoom(reopened)
      if (user.ownedRoomId != reopened.id) {
        val updatedUser = user.copy(ownedRoomId = reopened.id)
        database.userDao().updateUser(updatedUser)
        _currentUser.value = updatedUser
        repoScope.launch { runCatching { cloudSyncEngine.writers.updateUserProfiles(updatedUser) } }
      }
      val seats = database.roomDao().getSeatsForRoom(reopened.id).ifEmpty {
        (0 until reopened.seatCount.coerceAtLeast(8)).map { idx ->
          RoomSeatEntity(roomId = reopened.id, seatIndex = idx)
        }.also { database.roomDao().insertSeats(it) }
      }
      repoScope.launch { runCatching { cloudSyncEngine.writers.publishRoom(reopened, seats) } }
      joinRoom(reopened.id)
      return@withContext database.roomDao().getRoomById(reopened.id) ?: reopened
    }

    val roomNumber = if (user.livoId > 0L) user.livoId else (100000L + Random.nextInt(900000))
    val now = System.currentTimeMillis()
    val resolvedDp = coverUrl.ifBlank { user.avatarUrl.ifBlank { user.photoBase64 } }
    val resolvedDpB64 = if (resolvedDp.startsWith("data:image/", ignoreCase = true)) resolvedDp else ""
    val resolvedCoverB64 = if (backgroundUrl.startsWith("data:image/", ignoreCase = true)) backgroundUrl else ""

    val room = RoomEntity(
      id = UUID.randomUUID().toString(),
      roomNumber = roomNumber,
      title = trimmedTitle,
      ownerId = user.id,
      ownerLivoId = user.livoId,
      ownerName = user.nickname,
      ownerAvatar = user.avatarUrl,
      coverUrl = resolvedDp,
      backgroundUrl = backgroundUrl,
      announcement = announcement.ifBlank { "Welcome to $trimmedTitle! Enjoy voice chats and parties." },
      category = category,
      seatCount = seatCount,
      isActive = true,
      status = "ACTIVE",
      listenersCount = 0,
      occupiedSeatsCount = 1,
      lastHeartbeatAt = now,
      createdAt = now,
      dpBase64 = resolvedDpB64,
      coverBase64 = resolvedCoverB64,
      ownerCountryFlag = user.countryFlag,
      regionCode = user.regionCode.ifBlank { RegionCountryCatalog.regionForCountry(user.countryCode)?.code.orEmpty() },
      countryCode = user.countryCode
    )
    database.roomDao().insertRoom(room)
    val updatedUserWithRoom = user.copy(ownedRoomId = room.id)
    database.userDao().updateUser(updatedUserWithRoom)
    _currentUser.value = updatedUserWithRoom
    repoScope.launch { runCatching { cloudSyncEngine.writers.updateUserProfiles(updatedUserWithRoom) } }

    // Initialize seats (Seat 0 occupied by room creator)
    val seats = (0 until seatCount).map { index ->
      if (index == 0) {
        RoomSeatEntity(
          roomId = room.id,
          seatIndex = 0,
          userId = user.id,
          userLivoId = user.livoId,
          userName = user.nickname,
          userAvatar = user.avatarUrl,
          userRole = user.role,
          equippedFrameId = user.equippedFrameId
        )
      } else {
        RoomSeatEntity(roomId = room.id, seatIndex = index)
      }
    }
    database.roomDao().insertSeats(seats)
    repoScope.launch { runCatching { cloudSyncEngine.writers.publishRoom(room, seats) } }
    joinRoom(room.id)
    database.roomDao().getRoomById(room.id) ?: room
  }

  suspend fun ensureRoomLoaded(roomId: String, forceRefresh: Boolean = false): Result<RoomEntity> = withContext(Dispatchers.IO) {
    val cleanRoomId = roomId.trim()
    if (cleanRoomId.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("Invalid room ID."))
    }
    val localRoom = database.roomDao().getRoomById(cleanRoomId)
    if (!forceRefresh && localRoom != null && localRoom.isActive && localRoom.status == "ACTIVE") {
      return@withContext Result.success(localRoom)
    }
    val cloudRes = cloudSyncEngine.fetchRoomSnapshotFromCloud(cleanRoomId)
    if (cloudRes.isSuccess) {
      return@withContext cloudRes
    }
    if (localRoom != null && (!localRoom.isActive || localRoom.status != "ACTIVE")) {
      return@withContext Result.failure(IllegalStateException("This room has been closed."))
    }
    cloudRes
  }

  suspend fun joinRoom(roomId: String): Boolean = joinRoomWithResult(roomId).isSuccess

  suspend fun joinRoomWithResult(roomId: String): Result<RoomEntity> = withContext(Dispatchers.IO) {
    val cleanRoomId = roomId.trim()
    if (cleanRoomId.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("Invalid room ID."))
    }
    val user = _currentUser.value
      ?: return@withContext Result.failure(IllegalStateException("Please sign in to join this room."))

    roomJoinMutex.withLock {
      // Prevent duplicate concurrent/repeated joins for the exact same active room session
      val existingActiveRoom = _currentRoom.value
      if (existingActiveRoom != null &&
        existingActiveRoom.id == cleanRoomId &&
        currentRoomSessionUserId == user.id &&
        existingActiveRoom.isActive &&
        existingActiveRoom.status == "ACTIVE"
      ) {
        return@withLock Result.success(existingActiveRoom)
      }

      val loadedRes = ensureRoomLoaded(cleanRoomId)
      val room = loadedRes.getOrElse { err ->
        return@withLock Result.failure(err)
      }
      if (!room.isActive || room.status != "ACTIVE") {
        return@withLock Result.failure(IllegalStateException("This room has been closed."))
      }

      val accessCheck = roomEngine.checkRoomEntryAccess(cleanRoomId)
      if (!accessCheck.allowed) {
        return@withLock Result.failure(IllegalStateException(accessCheck.reason.ifBlank { "Unable to join this room." }))
      }

      // Leave any previously joined room cleanly before joining the new one
      val prevRoom = _currentRoom.value
      if (prevRoom != null && prevRoom.id != cleanRoomId) {
        leaveRoomInternal(prevRoom.id, user.id)
      }

    val now = System.currentTimeMillis()
    val existingParticipant = database.roomDao().getConnectedParticipantCount(cleanRoomId)
    // Composite key (roomId, userId) guarantees the same user is never counted twice
    val participantEntity = RoomParticipantEntity(
      roomId = cleanRoomId,
      userId = user.id,
      userLivoId = user.livoId,
      userName = user.nickname,
      userAvatar = user.avatarUrl,
      joinedAt = now,
      lastHeartbeatAt = now,
      isConnected = true
    )
    database.roomDao().upsertParticipant(participantEntity)

    val exactCount = database.roomDao().getConnectedParticipantCount(cleanRoomId)
    val occupiedSeats = database.roomDao().getSeatsForRoom(cleanRoomId).count { it.userId != null }
    val updatedRoom = room.copy(
      listenersCount = exactCount,
      occupiedSeatsCount = occupiedSeats,
      lastHeartbeatAt = now,
      status = "ACTIVE",
      isActive = true
    )
    database.roomDao().updateRoom(updatedRoom)
    currentRoomSessionUserId = user.id
    _currentRoomJoinedAtMillis.value = now
    _currentRoom.value = updatedRoom

    cloudSyncEngine.startRoomDetailSync(cleanRoomId)

    // Connect audio, synced music & websocket + keep room alive in foreground service immediately
    voiceEngine.joinRoomVoice(cleanRoomId)
    roomMusic.attachToRoom(cleanRoomId)
    VoiceRoomForegroundService.startOrUpdate(context, updatedRoom.title, updatedRoom.roomNumber)
    presenceManager.onRoomStateChanged(cleanRoomId)
    webSocketClient.connectToRoom(cleanRoomId)
    startHeartbeat(cleanRoomId, user.id)

    // Offload non-blocking cloud writes, activity logs, count sync, recent visit & entry event for instant room entry
    repoScope.launch {
      runCatching { cloudSyncEngine.writers.upsertRoomParticipant(participantEntity) }
      runCatching {
        cloudSyncEngine.writers.updateRoomFields(
          cleanRoomId,
          mapOf(
            "listenersCount" to exactCount,
            "occupiedSeatsCount" to occupiedSeats,
            "lastHeartbeatAt" to now
          )
        )
      }
      // Anti-inflation: record at most one verified join log per user per room every 60 minutes
      runCatching {
        val lastJoin = database.roomDao().getLastJoinLog(cleanRoomId, user.id)
        val oneHourAgo = now - 3_600_000L
        if (lastJoin == null || lastJoin.startedAt < oneHourAgo) {
          val joinLog = RoomActivityLogEntity(
            roomId = cleanRoomId,
            roomNumber = room.roomNumber,
            roomTitle = room.title,
            hostUserId = room.ownerId,
            participantUserId = user.id,
            activityType = "PARTICIPANT_JOIN",
            durationSeconds = 0L,
            points = 10L,
            startedAt = now,
            endedAt = now,
            isVerified = true
          )
          database.roomDao().insertActivityLog(joinLog)
          cloudSyncEngine.writers.upsertActivityLog(joinLog)
        }
      }
      // Start host session log if this user is the room owner
      if (user.id == room.ownerId) {
        runCatching {
          val hostSession = RoomActivityLogEntity(
            roomId = cleanRoomId,
            roomNumber = room.roomNumber,
            roomTitle = room.title,
            hostUserId = user.id,
            participantUserId = user.id,
            activityType = "HOST_SESSION",
            durationSeconds = 0L,
            points = 0L,
            startedAt = now,
            endedAt = now,
            isVerified = true
          )
          activeHostSessionId = hostSession.id
          database.roomDao().insertActivityLog(hostSession)
          cloudSyncEngine.writers.upsertActivityLog(hostSession)
        }
      }
      runCatching { roomEngine.syncRoomCounts(cleanRoomId) }
      runCatching { recordRecentRoomVisit(updatedRoom) }
      runCatching { publishRoomEntryEventIfEligible(cleanRoomId) }
      if (existingParticipant != exactCount) {
        runCatching { roomEngine.recordNonSpamJoinMessage(cleanRoomId, user) }
      }
    }
    Result.success(updatedRoom)
    }
  }

  suspend fun publishRoomEntryEventIfEligible(roomId: String): Boolean = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext false
    val now = System.currentTimeMillis()
    val key = "${user.id}_$roomId"
    val last = entryCooldownMap[key] ?: 0L
    if (now - last < 30_000L) return@withContext false

    val vipLevel = user.vipLevelCompat()
    val effectRepo = EffectManagementRepository.get(context)
    val enabledEffects = runCatching {
      database.platformUpgradeDao().observeEnabledEntryEffects().first()
    }.getOrDefault(emptyList())

    val targetedEffect = enabledEffects
      .filter { it.matchesUserTarget(user.id, user.livoId, user.level, vipLevel, user.role.name) }
      .sortedWith(
        compareBy<EntryEffectEntity> {
          when (EntryEffectTargetType.normalize(it.targetType)) {
            EntryEffectTargetType.USER_ID -> 0
            EntryEffectTargetType.ROLE -> 1
            EntryEffectTargetType.VIP -> 2
            EntryEffectTargetType.LEVEL -> 3
            else -> 4
          }
        }.thenByDescending { effectRepo.resolveEntryMetaFor(it.effectId)?.priority ?: 5 }
          .thenByDescending { it.resolvedVideoUrl().isNotBlank() }
          .thenBy { it.sortOrder }
          .thenByDescending { it.updatedAt }
      )
      .firstOrNull()

    // Explicit Official Panel VIP 0 (Normal) / VIP 1-7 assignment
    val vipAssignedId = effectRepo.resolveVipAssignedEntryEffectId(vipLevel)
    val vipAssignedEffect = vipAssignedId?.let { id ->
      enabledEffects.firstOrNull { it.effectId == id }
        ?: database.platformUpgradeDao().getEntryEffectById(id)?.takeIf { it.isEnabled }
    }

    val effectId = user.equippedEntryEffectId.orEmpty()
    val equippedEffect = if (effectId.isNotBlank()) database.platformUpgradeDao().getEntryEffectById(effectId) else null

    // Priority: Explicit USER_ID / ROLE target -> Backpack-equipped effect -> VIP 0-7 assignment -> VIP/LEVEL target
    val targetedType = targetedEffect?.let { EntryEffectTargetType.normalize(it.targetType) }
    val effect = when {
      targetedType == EntryEffectTargetType.USER_ID || targetedType == EntryEffectTargetType.ROLE -> targetedEffect
      equippedEffect != null -> equippedEffect
      vipAssignedEffect != null -> vipAssignedEffect
      else -> targetedEffect
    }
    if (effect == null && user.equippedFloatingScreenId.isBlank() && vipLevel <= 0) {
      return@withContext false
    }
    entryCooldownMap[key] = now
    val floatingScreen = if (user.equippedFloatingScreenId.isNotBlank()) {
      database.platformUpgradeDao().getFloatingScreenById(user.equippedFloatingScreenId)
    } else null

    val entryMeta = effect?.let { effectRepo.resolveEntryMetaFor(it.effectId) }
    val resolvedSoundUrl = entryMeta?.audioUrl?.ifBlank { effect.soundUrl }
      ?: effect?.soundUrl.orEmpty()

    val equippedVipRideLevel = Regex("vip_(?:entrance|ride)_([1-7])", RegexOption.IGNORE_CASE)
      .find(effectId)?.groupValues?.getOrNull(1)?.toIntOrNull()
    val effectiveVipRideLevel = (equippedVipRideLevel ?: vipLevel).takeIf { it in 1..7 }
    val resolvedEffectVideoUrl = effect?.resolvedVideoUrl()?.ifBlank { floatingScreen?.videoUrl.orEmpty() }
      ?: floatingScreen?.videoUrl.orEmpty()
    val finalVideoUrl = resolvedEffectVideoUrl.ifBlank {
      if (effectiveVipRideLevel != null) {
        "android.resource://${context.packageName}/raw/vip${effectiveVipRideLevel}_ride"
      } else {
        ""
      }
    }

    val ev = RoomEntryEvent(
      roomId = roomId,
      userId = user.id,
      userLivoId = user.livoId,
      userName = user.nickname,
      userAvatar = user.avatarUrl,
      frameUrl = user.activeFrameUrl,
      effectId = effect?.effectId ?: floatingScreen?.screenId.orEmpty().ifBlank {
        effectiveVipRideLevel?.let { "vip_ride_$it" }.orEmpty()
      },
      effectName = effect?.name ?: floatingScreen?.name.orEmpty().ifBlank {
        effectiveVipRideLevel?.let { "VIP $it Entry" }.orEmpty()
      },
      bannerImageUrl = effect?.entryBannerImageUrl?.ifBlank { effect.mediaUrl }
        ?: floatingScreen?.mediaUrl.orEmpty(),
      videoUrl = finalVideoUrl,
      animationStyle = effect?.animationStyle ?: floatingScreen?.animationStyle ?: "ROYAL_ARRIVAL",
      primaryColorHex = effect?.primaryColorHex ?: floatingScreen?.primaryColorHex ?: 0xFF8B5CF6L,
      secondaryColorHex = effect?.secondaryColorHex ?: floatingScreen?.secondaryColorHex ?: 0xFF22D3EEL,
      durationSec = (effect?.durationSec ?: floatingScreen?.durationSec ?: if (finalVideoUrl.isNotBlank()) 6 else 4).coerceIn(2, 15),
      timestamp = now,
      soundUrl = resolvedSoundUrl,
      soundVolume = (entryMeta?.volume ?: 0.85f).coerceIn(0f, 1f),
      soundEnabled = entryMeta?.audioEnabled ?: resolvedSoundUrl.isNotBlank(),
      animationEnabled = entryMeta?.animationEnabled ?: true,
      priority = (entryMeta?.priority ?: 5).coerceIn(1, 10)
    )
    _roomEntryEvents.tryEmit(ev)
    cloudSyncEngine.writers.sendRoomEntryEvent(ev)
    true
  }

  private suspend fun UserEntity.vipLevelCompat(): Int =
    database.growthAndBannerDao().getUserVip(id)?.takeIf {
      it.status == "ACTIVE" && (it.expiresAt <= 0L || it.expiresAt > System.currentTimeMillis())
    }?.vipLevel ?: 0

  private fun startHeartbeat(roomId: String, userId: String) {
    heartbeatJob?.cancel()
    heartbeatJob = repoScope.launch {
      while (isActive) {
        delay(15_000L)
        val now = System.currentTimeMillis()
        val room = database.roomDao().getRoomById(roomId) ?: break
        if (!room.isActive || room.status != "ACTIVE") break
        database.roomDao().updateParticipantHeartbeat(roomId, userId, now)
        val exactCount = database.roomDao().getConnectedParticipantCount(roomId)
        val occupied = database.roomDao().getSeatsForRoom(roomId).count { it.userId != null }
        val updated = room.copy(
          listenersCount = exactCount,
          occupiedSeatsCount = occupied,
          lastHeartbeatAt = now
        )
        database.roomDao().updateRoom(updated)
        if (_currentRoom.value?.id == roomId) {
          _currentRoom.value = updated
        }
        cloudSyncEngine.writers.updateRoomFields(
          roomId,
          mapOf(
            "listenersCount" to exactCount,
            "occupiedSeatsCount" to occupied,
            "lastHeartbeatAt" to now
          )
        )

        // Update host session duration if owner is active in room
        if (userId == room.ownerId) {
          val latestHostLog = database.roomDao().getLatestHostSession(roomId, userId)
          if (latestHostLog != null) {
            val durSec = ((now - latestHostLog.startedAt) / 1000L).coerceAtLeast(1L)
            val updatedHostLog = latestHostLog.copy(
              durationSeconds = durSec,
              endedAt = now
            )
            database.roomDao().updateActivityLog(updatedHostLog)
            cloudSyncEngine.writers.upsertActivityLog(updatedHostLog)
          }
        }
      }
    }
  }

  private suspend fun leaveRoomInternal(roomId: String, userId: String?) {
    heartbeatJob?.cancel()
    heartbeatJob = null
    cloudSyncEngine.stopRoomDetailSync()
    if (!database.isOpen) return

    val room = database.roomDao().getRoomById(roomId)
    if (userId != null) {
      // Finalize open host session if leaving as owner
      if (room != null && userId == room.ownerId) {
        val latestHostLog = database.roomDao().getLatestHostSession(roomId, userId)
        if (latestHostLog != null) {
          val now = System.currentTimeMillis()
          val durSec = ((now - latestHostLog.startedAt) / 1000L).coerceAtLeast(1L)
          val updatedHostLog = latestHostLog.copy(durationSeconds = durSec, endedAt = now)
          database.roomDao().updateActivityLog(updatedHostLog)
          cloudSyncEngine.writers.upsertActivityLog(updatedHostLog)
        }
      }
      activeHostSessionId = null

      // Free any occupied seat held by this user
      val seats = database.roomDao().getSeatsForRoom(roomId)
      seats.find { it.userId == userId }?.let { occupied ->
        val clearedSeat = occupied.copy(
          userId = null,
          userLivoId = null,
          userName = null,
          userAvatar = null,
          userRole = null,
          equippedFrameId = null
        )
        database.roomDao().insertOrUpdateSeat(clearedSeat)
        cloudSyncEngine.writers.upsertRoomSeat(clearedSeat, isOwnerOrAdmin = (userId == room?.ownerId))
      }

      // Remove participant entry so online counter decrements accurately
      database.roomDao().removeParticipant(roomId, userId)
      cloudSyncEngine.writers.removeRoomParticipant(roomId, userId)
      val leavingUser = database.userDao().getUserById(userId)
      if (leavingUser != null && room != null && room.isActive) {
        roomEngine.recordLeaveMessage(roomId, leavingUser)
      }
    }

    if (room != null) {
      roomEngine.syncRoomCounts(roomId)
    }
  }

  fun leaveCurrentRoom() {
    heartbeatJob?.cancel()
    heartbeatJob = null
    cloudSyncEngine.stopRoomDetailSync()
    VoiceRoomForegroundService.stop(context)
    val room = _currentRoom.value ?: return
    val user = _currentUser.value
    roomMusic.stopOnRoomExit()
    emojiEngine.clearRoomState(room.id)
    voiceEngine.leaveRoomVoice()
    webSocketClient.disconnect()
    currentRoomSessionUserId = null
    _currentRoomJoinedAtMillis.value = 0L
    _currentRoom.value = null
    presenceManager.onRoomStateChanged(null)
    repoScope.launch(Dispatchers.IO) {
      runCatching {
        if (database.isOpen) {
          leaveRoomInternal(room.id, user?.id)
        }
      }
    }
  }

  suspend fun leaveCurrentRoomSuspending() = withContext(Dispatchers.IO) {
    heartbeatJob?.cancel()
    heartbeatJob = null
    cloudSyncEngine.stopRoomDetailSync()
    VoiceRoomForegroundService.stop(context)
    val room = _currentRoom.value ?: return@withContext
    val user = _currentUser.value
    roomMusic.stopOnRoomExit()
    emojiEngine.clearRoomState(room.id)
    voiceEngine.leaveRoomVoice()
    webSocketClient.disconnect()
    currentRoomSessionUserId = null
    _currentRoomJoinedAtMillis.value = 0L
    _currentRoom.value = null
    presenceManager.onRoomStateChanged(null)
    leaveRoomInternal(room.id, user?.id)
  }

  /**
   * Called when the user swipes the app away from Recents or closes the app completely.
   * Immediately frees the user's seat and removes them from the room participant list in both
   * Room DB and Firestore so their ID disappears from the room.
   */
  fun leaveCurrentRoomOnTaskRemoved() {
    heartbeatJob?.cancel()
    heartbeatJob = null
    cloudSyncEngine.stopRoomDetailSync()
    VoiceRoomForegroundService.stop(context)
    val room = _currentRoom.value
    val user = _currentUser.value
    val userId = user?.id ?: currentRoomSessionUserId
    roomMusic.stopOnRoomExit()
    if (room != null) {
      emojiEngine.clearRoomState(room.id)
    }
    voiceEngine.leaveRoomVoice()
    webSocketClient.disconnect()
    currentRoomSessionUserId = null
    _currentRoomJoinedAtMillis.value = 0L
    _currentRoom.value = null
    presenceManager.onRoomStateChanged(null)
    runCatching {
      kotlinx.coroutines.runBlocking(Dispatchers.IO) {
        kotlinx.coroutines.withTimeoutOrNull(2_500L) {
          if (database.isOpen) {
            if (room != null && !userId.isNullOrBlank()) {
              leaveRoomInternal(room.id, userId)
            }
            if (!userId.isNullOrBlank()) {
              database.roomDao().removeParticipantsForUser(userId)
              database.userDao().getUserById(userId)?.let { u ->
                database.userDao().updateUser(u.copy(isOnline = false))
              }
            }
          }
        }
      }
    }
  }

  suspend fun detectAndCleanupInactiveRooms(staleCutoffMs: Long = 15 * 60_000L) = withContext(Dispatchers.IO) {
    val now = System.currentTimeMillis()
    // 1. Remove stale participant sessions whose heartbeats timed out (e.g., crash / abrupt kill)
    val participantCutoff = now - 120_000L
    database.roomDao().removeStaleParticipants(participantCutoff)

    // 2. Reconcile online count and detect stale/inactive rooms
    val active = database.roomDao().getActiveRoomsSnapshot()
    active.forEach { r ->
      val exactParticipants = database.roomDao().getConnectedParticipantCount(r.id)
      val occupiedSeats = database.roomDao().getSeatsForRoom(r.id).count { it.userId != null }
      val heartbeatAge = if (r.lastHeartbeatAt > 0L) now - r.lastHeartbeatAt else (now - r.createdAt)
      if (exactParticipants == 0 && heartbeatAge > staleCutoffMs) {
        database.roomDao().markRoomInactive(r.id)
      } else if (r.listenersCount != exactParticipants || r.occupiedSeatsCount != occupiedSeats) {
        database.roomDao().updateRoom(
          r.copy(listenersCount = exactParticipants, occupiedSeatsCount = occupiedSeats)
        )
      }
    }
  }

  suspend fun deleteRoom(roomId: String) = withContext(Dispatchers.IO) {
    heartbeatJob?.cancel()
    heartbeatJob = null
    cloudSyncEngine.stopRoomDetailSync()
    val room = database.roomDao().getRoomById(roomId)
    if (room != null) {
      val hostLog = database.roomDao().getLatestHostSession(roomId, room.ownerId)
      if (hostLog != null) {
        val now = System.currentTimeMillis()
        val updatedLog = hostLog.copy(
          durationSeconds = ((now - hostLog.startedAt) / 1000L).coerceAtLeast(1L),
          endedAt = now
        )
        database.roomDao().updateActivityLog(updatedLog)
        cloudSyncEngine.writers.upsertActivityLog(updatedLog)
      }
    }
    roomMusic.stopAndClearForRoomClose(roomId)
    cloudSyncEngine.writers.closeOrDeleteRoom(roomId, delete = true)
    database.roomDao().removeParticipantsForRoom(roomId)
    database.roomDao().deleteSeatsForRoom(roomId)
    database.roomDao().deleteRoom(roomId)
    database.followedRecentRoomDao().deleteFollowedRoomAllUsers(roomId)
    database.followedRecentRoomDao().deleteRecentRoomAllUsers(roomId)
    if (_currentRoom.value?.id == roomId) {
      roomMusic.stopOnRoomExit()
      voiceEngine.leaveRoomVoice()
      webSocketClient.disconnect()
      _currentRoomJoinedAtMillis.value = 0L
      currentRoomSessionUserId = null
      _currentRoom.value = null
    }
  }

  suspend fun closeRoom(roomId: String) = withContext(Dispatchers.IO) {
    heartbeatJob?.cancel()
    heartbeatJob = null
    cloudSyncEngine.stopRoomDetailSync()
    val room = database.roomDao().getRoomById(roomId)
    if (room != null) {
      val hostLog = database.roomDao().getLatestHostSession(roomId, room.ownerId)
      if (hostLog != null) {
        val now = System.currentTimeMillis()
        val updatedLog = hostLog.copy(
          durationSeconds = ((now - hostLog.startedAt) / 1000L).coerceAtLeast(1L),
          endedAt = now
        )
        database.roomDao().updateActivityLog(updatedLog)
        cloudSyncEngine.writers.upsertActivityLog(updatedLog)
      }
    }
    roomMusic.stopAndClearForRoomClose(roomId)
    emojiEngine.clearRoomState(roomId)
    cloudSyncEngine.writers.closeOrDeleteRoom(roomId, delete = false)
    database.roomDao().removeParticipantsForRoom(roomId)
    database.roomDao().closeRoom(roomId)
    if (_currentRoom.value?.id == roomId) {
      roomMusic.stopOnRoomExit()
      voiceEngine.leaveRoomVoice()
      webSocketClient.disconnect()
      _currentRoomJoinedAtMillis.value = 0L
      currentRoomSessionUserId = null
      _currentRoom.value = null
    }
  }

  suspend fun searchRooms(query: String): List<RoomEntity> = withContext(Dispatchers.IO) {
    val clean = query.trim()
    val number = clean.toLongOrNull() ?: -1L
    val results = if (clean.isBlank()) {
      database.roomDao().getActiveRoomsSnapshot()
    } else {
      database.roomDao().searchRooms(number, clean)
    }
    results.sortedWith(
      compareByDescending<RoomEntity> { it.isActive && it.status == "ACTIVE" && it.listenersCount >= 1 }
        .thenByDescending { it.listenersCount }
        .thenByDescending { it.lastHeartbeatAt }
    )
  }

  // ==========================================================================
  // Permanent My Room, Recently Visited Rooms & Followed Rooms Hub
  // ==========================================================================
  data class RoomSummaryCardItem(
    val roomId: String,
    val roomName: String,
    val roomDp: String,
    val ownerUid: String,
    val isLive: Boolean,
    val listenersCount: Int,
    val roomNumber: Long,
    val timestamp: Long,
    val description: String = "",
    val countryFlag: String = ""
  )

  fun observeMyRoom(userId: String): Flow<RoomEntity?> =
    database.roomDao().observeRoomByOwnerAnyStatus(userId)

  suspend fun openOrCreateMyRoom(
    fallbackTitle: String = "",
    category: RoomCategory = RoomCategory.CHAT
  ): Result<RoomEntity> = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Authentication required."))
    var existing = user.ownedRoomId?.let { database.roomDao().getRoomById(it) }
      ?: database.roomDao().getRoomByOwnerAnyStatus(user.id)
    if (existing == null) {
      // Refresh from Firestore in case the user's room exists on another device or wasn't cached yet
      runCatching { refreshHomeRooms() }
      existing = user.ownedRoomId?.let { database.roomDao().getRoomById(it) }
        ?: database.roomDao().getRoomByOwnerAnyStatus(user.id)
    }
    if (existing != null) {
      val now = System.currentTimeMillis()
      val syncedNumber = if (user.livoId > 0L) user.livoId else existing.roomNumber
      val reopened = if (!existing.isActive || existing.status != "ACTIVE") {
        existing.copy(
          roomNumber = syncedNumber,
          ownerLivoId = syncedNumber,
          isActive = true,
          status = "ACTIVE",
          reopenedAt = now,
          lastHeartbeatAt = now
        )
      } else {
        existing.copy(
          roomNumber = syncedNumber,
          ownerLivoId = syncedNumber,
          lastHeartbeatAt = now
        )
      }
      database.roomDao().insertRoom(reopened)
      if (user.ownedRoomId != reopened.id) {
        val updatedUser = user.copy(ownedRoomId = reopened.id)
        database.userDao().updateUser(updatedUser)
        _currentUser.value = updatedUser
        cloudSyncEngine.writers.updateUserProfiles(updatedUser)
      }
      val seats = database.roomDao().getSeatsForRoom(reopened.id).ifEmpty {
        (0 until reopened.seatCount.coerceAtLeast(8)).map { idx ->
          RoomSeatEntity(roomId = reopened.id, seatIndex = idx)
        }.also { database.roomDao().insertSeats(it) }
      }
      cloudSyncEngine.writers.publishRoom(reopened, seats)
      val joined = joinRoom(reopened.id)
      return@withContext if (joined) {
        Result.success(database.roomDao().getRoomById(reopened.id) ?: reopened)
      } else {
        Result.failure(IllegalStateException("Could not enter My Room."))
      }
    }
    if (fallbackTitle.isBlank()) {
      return@withContext Result.failure(IllegalStateException("CREATE_MY_ROOM_REQUIRED"))
    }
    runCatching {
      createRoom(
        title = fallbackTitle,
        category = category,
        coverUrl = user.avatarUrl,
        backgroundUrl = "",
        announcement = "Welcome to ${user.nickname}'s Room!",
        seatCount = 8
      )
    }
  }

  fun observeIsFollowingRoom(roomId: String): Flow<Boolean> {
    val uid = _currentUser.value?.id ?: return flowOf(false)
    return database.followedRecentRoomDao().observeIsFollowingRoom(uid, roomId).map { it > 0 }
  }

  suspend fun followRoom(room: RoomEntity): Result<Unit> = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Authentication required."))
    val entity = FollowedRoomEntity(
      userId = user.id,
      roomId = room.id,
      roomName = room.title,
      roomImage = room.dpBase64.ifBlank { room.coverUrl },
      ownerUid = room.ownerId,
      followedAt = System.currentTimeMillis()
    )
    database.followedRecentRoomDao().upsertFollowedRoom(entity)
    cloudSyncEngine.writers.syncFollowedRoom(entity)
  }

  suspend fun unfollowRoom(roomId: String): Result<Unit> = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Authentication required."))
    database.followedRecentRoomDao().deleteFollowedRoom(user.id, roomId)
    cloudSyncEngine.writers.deleteFollowedRoom(user.id, roomId)
  }

  suspend fun openFollowedOrRecentRoom(roomId: String): Result<Unit> = withContext(Dispatchers.IO) {
    val room = database.roomDao().getRoomById(roomId)
      ?: return@withContext Result.failure(IllegalStateException("This room has been permanently deleted."))
    if (!room.isActive || room.status != "ACTIVE") {
      return@withContext Result.failure(IllegalStateException("${room.title} is currently OFFLINE."))
    }
    val ok = joinRoom(roomId)
    if (ok) Result.success(Unit) else Result.failure(IllegalStateException("Unable to enter room."))
  }

  fun observeFollowedRoomsWithDetails(userId: String): Flow<List<RoomSummaryCardItem>> =
    combine(
      database.userDao().observeFollowingIds(userId),
      database.roomDao().observeAllRooms(),
      database.userDao().observeAllUsers()
    ) { followedUserIds, rooms, users ->
      val followedSet = followedUserIds.toSet()
      val usersById = users.associateBy { it.id }
      rooms.filter { room ->
        room.ownerId in followedSet && room.status != "DELETED"
      }.map { r ->
        val owner = usersById[r.ownerId]
        val isLive = r.isActive && r.status == "ACTIVE" && r.listenersCount >= 1
        val syncedNumber = owner?.livoId?.takeIf { it > 0L } ?: r.ownerLivoId.takeIf { it > 0L } ?: r.roomNumber
        val flag = r.ownerCountryFlag.ifBlank { owner?.countryFlag.orEmpty() }
        RoomSummaryCardItem(
          roomId = r.id,
          roomName = r.title,
          roomDp = r.dpBase64.ifBlank { r.coverUrl }.ifBlank { owner?.avatarUrl.orEmpty() },
          ownerUid = r.ownerId,
          isLive = isLive,
          listenersCount = if (isLive) r.listenersCount else 0,
          roomNumber = syncedNumber,
          timestamp = r.lastHeartbeatAt.coerceAtLeast(r.createdAt),
          description = r.announcement,
          countryFlag = flag
        )
      }.sortedWith(
        compareByDescending<RoomSummaryCardItem> { it.isLive }
          .thenByDescending { it.listenersCount }
          .thenByDescending { it.timestamp }
      )
    }

  suspend fun recordRecentRoomVisit(room: RoomEntity) = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext
    val recent = RecentRoomEntity(
      userId = user.id,
      roomId = room.id,
      roomName = room.title,
      roomImage = room.dpBase64.ifBlank { room.coverUrl },
      ownerUid = room.ownerId,
      lastVisitedAt = System.currentTimeMillis()
    )
    val dao = database.followedRecentRoomDao()
    dao.upsertRecentRoom(recent)
    dao.pruneOldRecentRooms(user.id, 20)
    cloudSyncEngine.writers.syncRecentRoom(recent)
  }

  fun observeRecentRoomsWithDetails(userId: String): Flow<List<RoomSummaryCardItem>> =
    combine(
      database.followedRecentRoomDao().observeRecentRooms(userId),
      database.roomDao().observeAllRooms(),
      database.userDao().observeAllUsers()
    ) { recents, rooms, users ->
      val roomMap = rooms.associateBy { it.id }
      val usersById = users.associateBy { it.id }
      recents.mapNotNull { rec ->
        val r = roomMap[rec.roomId]
        if (r != null && (r.status == "CLOSED" || r.status == "DELETED")) {
          null
        } else {
          val owner = usersById[r?.ownerId ?: rec.ownerUid]
          val isLive = r != null && r.isActive && r.status == "ACTIVE" && r.listenersCount >= 1
          val syncedNumber = owner?.livoId?.takeIf { it > 0L } ?: r?.ownerLivoId?.takeIf { it > 0L } ?: r?.roomNumber ?: 0L
          val flag = r?.ownerCountryFlag.orEmpty().ifBlank { owner?.countryFlag.orEmpty() }
          RoomSummaryCardItem(
            roomId = rec.roomId,
            roomName = r?.title?.ifBlank { rec.roomName } ?: rec.roomName,
            roomDp = r?.let { it.dpBase64.ifBlank { it.coverUrl } }.orEmpty().ifBlank { rec.roomImage },
            ownerUid = r?.ownerId ?: rec.ownerUid,
            isLive = isLive,
            listenersCount = if (isLive) (r?.listenersCount ?: 0) else 0,
            roomNumber = syncedNumber,
            timestamp = rec.lastVisitedAt,
            description = r?.announcement.orEmpty(),
            countryFlag = flag
          )
        }
      }.take(20)
    }

  suspend fun clearRecentRooms(): Result<Unit> = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    database.followedRecentRoomDao().clearRecentRooms(user.id)
    cloudSyncEngine.writers.clearRecentRoomsInCloud(user.id)
  }

  fun observeSeatsForRoom(roomId: String): Flow<List<RoomSeatEntity>> =
    database.roomDao().observeSeatsForRoom(roomId)

  fun observeMessagesForRoom(roomId: String): Flow<List<RoomMessageEntity>> =
    roomEngine.observeVisibleMessages(roomId)

  suspend fun sendRoomTextMessage(content: String) = withContext(Dispatchers.IO) {
    val room = _currentRoom.value ?: return@withContext
    roomEngine.sendRoomChatMessage(roomId = room.id, content = content, messageType = "TEXT")
  }

  private suspend fun syncRoomOccupiedSeatsCount(roomId: String) {
    roomEngine.syncRoomCounts(roomId)
  }

  suspend fun takeSeat(seatIndex: Int): Boolean = withContext(Dispatchers.IO) {
    val room = _currentRoom.value ?: return@withContext false
    roomEngine.takeSeat(room.id, seatIndex).getOrDefault(false)
  }

  suspend fun leaveSeat(seatIndex: Int) = withContext(Dispatchers.IO) {
    val room = _currentRoom.value ?: return@withContext
    roomEngine.leaveSeat(room.id, seatIndex)
  }

  suspend fun moderateSeat(seatIndex: Int, lock: Boolean? = null, mute: Boolean? = null, kick: Boolean = false) =
    withContext(Dispatchers.IO) {
      val room = _currentRoom.value ?: return@withContext
      if (lock != null) {
        roomEngine.setSeatLocked(room.id, seatIndex, lock)
      }
      if (mute != null) {
        roomEngine.setSeatMuted(room.id, seatIndex, mute)
      }
      if (kick) {
        roomEngine.removeUserFromSeat(room.id, seatIndex)
      }
    }

  suspend fun updateRoomSettings(title: String, announcement: String, coverUrl: String, backgroundUrl: String) =
    withContext(Dispatchers.IO) {
      val room = _currentRoom.value ?: return@withContext
      val user = _currentUser.value ?: return@withContext
      if (room.ownerId != user.id && user.role.levelPriority < UserRole.ADMIN.levelPriority) {
        return@withContext
      }

      val nextDpB64 = if (coverUrl.startsWith("data:image/", ignoreCase = true)) coverUrl else room.dpBase64
      val nextCoverB64 = if (backgroundUrl.startsWith("data:image/", ignoreCase = true)) backgroundUrl else room.coverBase64
      val updated = room.copy(
        title = title.trim(),
        announcement = announcement.trim(),
        coverUrl = coverUrl,
        backgroundUrl = backgroundUrl,
        dpBase64 = nextDpB64,
        coverBase64 = nextCoverB64
      )
      database.roomDao().updateRoom(updated)
      _currentRoom.value = updated
      cloudSyncEngine.writers.updateRoomFields(
        room.id,
        mapOf(
          "title" to updated.title.take(100).ifBlank { "Voice Room" },
          "announcement" to updated.announcement.take(500),
          "coverUrl" to updated.coverUrl.take(580_000),
          "backgroundUrl" to updated.backgroundUrl.take(580_000),
          "dpBase64" to updated.dpBase64.take(580_000),
          "coverBase64" to updated.coverBase64.take(580_000)
        )
      )
    }

  suspend fun updateRoomDpImage(roomId: String, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
    val room = database.roomDao().getRoomById(roomId)
      ?: return@withContext Result.failure(IllegalArgumentException("Room not found"))
    val user = _currentUser.value
      ?: return@withContext Result.failure(IllegalStateException("Authentication required"))
    if (room.ownerId != user.id && user.role != UserRole.OFFICIAL && user.role != UserRole.SUPER_ADMIN) {
      return@withContext Result.failure(IllegalStateException("Only the room owner can edit the Room DP."))
    }
    val encoded = mediaManager.encodeImageWithPreset(uri, com.example.data.media.LivoImagePreset.ROOM_DP)
      .getOrElse { return@withContext Result.failure(it) }
    val res = roomEngine.updateRoomCustomization(
      roomId = roomId,
      coverUrl = encoded.dataUri,
      dpBase64 = encoded.dataUri
    )
    res.map { encoded.dataUri }
  }

  suspend fun updateRoomCoverImage(roomId: String, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
    val room = database.roomDao().getRoomById(roomId)
      ?: return@withContext Result.failure(IllegalArgumentException("Room not found"))
    val user = _currentUser.value
      ?: return@withContext Result.failure(IllegalStateException("Authentication required"))
    if (room.ownerId != user.id && user.role != UserRole.OFFICIAL && user.role != UserRole.SUPER_ADMIN) {
      return@withContext Result.failure(IllegalStateException("Only the room owner can edit the Room Wallpaper."))
    }
    val encoded = mediaManager.encodeImageWithPreset(uri, com.example.data.media.LivoImagePreset.ROOM_WALLPAPER)
      .getOrElse { return@withContext Result.failure(it) }
    val res = roomEngine.updateRoomCustomization(
      roomId = roomId,
      backgroundUrl = encoded.dataUri,
      coverBase64 = encoded.dataUri
    )
    res.map { encoded.dataUri }
  }

  suspend fun removeRoomWallpaper(roomId: String): Result<RoomEntity> = withContext(Dispatchers.IO) {
    roomEngine.updateRoomCustomization(
      roomId = roomId,
      backgroundUrl = "",
      coverBase64 = ""
    )
  }

  // ==========================================================================
  // Coins, Wallet & Atomic Virtual Gift Transactions
  // ==========================================================================
  fun observeWallet(userId: String): Flow<CoinWalletEntity?> =
    database.walletDao().observeWallet(userId)

  fun observeTransactions(userId: String): Flow<List<CoinTransactionEntity>> =
    database.walletDao().observeTransactions(userId)

  fun observeDiamondTransactions(userId: String): Flow<List<DiamondTransactionEntity>> =
    database.walletDao().observeDiamondTransactions(userId)

  fun observeExchangeTransactions(userId: String): Flow<List<ExchangeTransactionEntity>> =
    database.walletDao().observeExchangeTransactions(userId)

  fun observePayoutRequests(userId: String): Flow<List<PayoutRequestEntity>> =
    database.walletDao().observePayoutRequests(userId)

  fun observePayoutRequestsForReseller(resellerUserId: String): Flow<List<PayoutRequestEntity>> =
    database.walletDao().observePayoutRequestsForReseller(resellerUserId)

  fun observeAllPayoutRequests(): Flow<List<PayoutRequestEntity>> =
    database.walletDao().observeAllPayoutRequests()

  fun observeActiveResellers(): Flow<List<ResellerProfileEntity>> =
    combine(
      database.enterpriseDao().observeResellerProfiles(),
      database.enterpriseDao().observeAllPanels(),
      database.userDao().observeAllUsersFull()
    ) { profiles, panels, users ->
      val userById = users.associateBy { it.id }
      val merged = linkedMapOf<String, ResellerProfileEntity>()
      profiles
        .filter { it.status.isBlank() || it.status.equals("ACTIVE", true) || it.status.equals("ONLINE", true) }
        .forEach { profile ->
          val u = userById[profile.userId]
          merged[profile.userId] = if (u != null && profile.avatarUrl.isBlank()) {
            profile.copy(
              name = profile.name.ifBlank { u.nickname },
              avatarUrl = u.avatarUrl,
              userLivoId = if (profile.userLivoId > 0L) profile.userLivoId else u.livoId
            )
          } else {
            profile
          }
        }
      panels
        .filter {
          (it.panelType == PanelType.COIN_RESELLER.name || it.panelType == PanelType.SUPER_COIN_RESELLER.name) &&
            (it.status.isBlank() || it.status.equals("ACTIVE", true))
        }
        .forEach { panel ->
          if (panel.userId !in merged) {
            val u = userById[panel.userId]
            merged[panel.userId] = ResellerProfileEntity(
              resellerId = "RSL-${panel.userLivoId}",
              userId = panel.userId,
              userLivoId = panel.userLivoId,
              name = u?.nickname?.ifBlank { panel.userName } ?: panel.userName.ifBlank { "Reseller ${panel.userLivoId}" },
              panelId = panel.panelId,
              isSuperReseller = panel.panelType == PanelType.SUPER_COIN_RESELLER.name,
              status = "ACTIVE",
              assignedCoinLimit = panel.coinInventoryLimit,
              availableCoinInventory = panel.coinInventoryLimit,
              avatarUrl = u?.avatarUrl?.ifBlank { panel.userAvatar } ?: panel.userAvatar,
              contactInfo = u?.livoId?.toString() ?: panel.userLivoId.toString(),
              isOnline = u?.isOnline ?: true
            )
          }
        }
      users
        .filter {
          it.role == UserRole.COIN_RESELLER || it.role == UserRole.SUPER_COIN_RESELLER
        }
        .forEach { u ->
          if (u.id !in merged) {
            merged[u.id] = ResellerProfileEntity(
              resellerId = "RSL-${u.livoId}",
              userId = u.id,
              userLivoId = u.livoId,
              name = u.nickname.ifBlank { "Reseller ${u.livoId}" },
              panelId = "ROLE-${u.role.name}",
              isSuperReseller = u.role == UserRole.SUPER_COIN_RESELLER,
              status = "ACTIVE",
              avatarUrl = u.avatarUrl,
              contactInfo = u.livoId.toString(),
              isOnline = u.isOnline
            )
          }
        }
      merged.values
        .sortedWith(compareByDescending<ResellerProfileEntity> { it.isOnline }.thenByDescending { it.successfulOrders }.thenBy { it.name.lowercase() })
    }

  fun observeRechargePackagesFlow(): Flow<List<RechargePackageEntity>> =
    database.walletDao().observeRechargePackages()

  private suspend fun syncWalletForUser(userId: String) {
    val existing = database.walletDao().getWallet(userId)
    if (existing == null) {
      val initialWallet = CoinWalletEntity(
        userId = userId,
        balance = 0L,
        diamondBalance = 0L,
        totalRecharged = 0L,
        totalSpent = 0L
      )
      database.walletDao().insertOrUpdateWallet(initialWallet)
    }
  }

  suspend fun rechargeCoins(
    pkg: RechargePackage,
    paymentProvider: String = "Google Play In-App Billing",
    paymentReference: String = "TX-PAY-${UUID.randomUUID().toString().take(16)}"
  ): Result<Long> = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    
    // 1. Prevent duplicate payment processing
    val existingTx = database.walletDao().getTransactionById(paymentReference)
    if (existingTx != null) {
      return@withContext Result.failure(IllegalStateException("Duplicate payment reference $paymentReference detected. Transaction already processed."))
    }

    val wallet = database.walletDao().getWallet(user.id)
      ?: return@withContext Result.failure(IllegalStateException("Wallet not found"))

    val totalToAdd = pkg.coinAmount + pkg.bonusCoins
    val newBalance = wallet.balance + totalToAdd

    // 2. Record verified transaction ledger entry
    val coinTx = CoinTransactionEntity(
      transactionId = paymentReference,
      userId = user.id,
      amount = totalToAdd,
      balanceBefore = wallet.balance,
      balanceAfter = newBalance,
      type = "RECHARGE",
      referenceId = pkg.id,
      paymentProvider = paymentProvider,
      purchaseAmountUsd = pkg.usdPrice,
      status = "COMPLETED",
      description = "Recharge ${String.format("%,d", pkg.coinAmount)} Coins + ${pkg.bonusCoins} Bonus ($${pkg.usdPrice} via $paymentProvider)"
    )
    database.walletDao().insertTransaction(coinTx)

    // 3. Update wallet immediately
    val updatedWallet = wallet.copy(
      balance = newBalance,
      totalRecharged = wallet.totalRecharged + totalToAdd,
      updatedAt = System.currentTimeMillis()
    )
    database.walletDao().insertOrUpdateWallet(updatedWallet)

    // 4. Notify user
    val notif = NotificationEntity(
      userId = user.id,
      title = "Recharge Successful",
      content = "Added ${String.format("%,d", totalToAdd)} coins via $paymentProvider. Ref: $paymentReference",
      type = "COIN"
    )
    database.socialDao().insertNotification(notif)

    // 5. Audit Log
    database.socialDao().insertAuditLog(
      AuditLogEntity(
        actorId = user.id,
        actorName = user.nickname,
        action = "COIN_PURCHASE_VERIFIED",
        targetType = "WALLET",
        targetId = user.id,
        details = "Purchased ${String.format("%,d", pkg.coinAmount)} coins ($${pkg.usdPrice} USD) via $paymentProvider. Ref: $paymentReference"
      )
    )

    cloudSyncEngine.writers.syncWallet(updatedWallet)
    cloudSyncEngine.writers.syncCoinTransaction(coinTx)
    cloudSyncEngine.writers.syncNotification(notif)

    Result.success(newBalance)
  }

  suspend fun requestPayout(
    diamondsAmount: Long,
    paymentMethod: String,
    accountDetails: String
  ): Result<PayoutRequestEntity> = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val currencyConfig = getCurrencySettings()

    if (!currencyConfig.isWithdrawalEnabled) {
      return@withContext Result.failure(IllegalStateException("Diamond withdrawals are currently disabled by administrator."))
    }

    if (diamondsAmount < currencyConfig.minWithdrawalDiamonds) {
      return@withContext Result.failure(IllegalArgumentException("Minimum withdrawal is ${String.format("%,d", currencyConfig.minWithdrawalDiamonds)} Diamonds."))
    }

    val wallet = database.walletDao().getWallet(user.id)
      ?: return@withContext Result.failure(IllegalStateException("Wallet not found"))

    if (wallet.diamondBalance < diamondsAmount) {
      return@withContext Result.failure(IllegalStateException("Insufficient diamonds. Available: ${String.format("%,d", wallet.diamondBalance)}, Requested: ${String.format("%,d", diamondsAmount)}"))
    }

    val rate = currencyConfig.diamondsPerUsdWithdrawal.coerceAtLeast(1L)
    val usdAmount = diamondsAmount.toDouble() / rate

    val reqId = "WD-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(6).uppercase()}"
    val newDiamondBalance = wallet.diamondBalance - diamondsAmount

    // Deduct diamonds atomically
    val updatedWallet = wallet.copy(
      diamondBalance = newDiamondBalance,
      updatedAt = System.currentTimeMillis()
    )
    database.walletDao().insertOrUpdateWallet(updatedWallet)

    // Record diamond debit ledger
    val diaTx = DiamondTransactionEntity(
      transactionId = reqId,
      userId = user.id,
      amount = -diamondsAmount,
      balanceBefore = wallet.diamondBalance,
      balanceAfter = newDiamondBalance,
      type = "WITHDRAW_DEBIT",
      referenceId = reqId,
      description = "Withdrawal request for ${String.format("%,d", diamondsAmount)} Diamonds ($${String.format("%.2f", usdAmount)} USD via $paymentMethod)"
    )
    database.walletDao().insertDiamondTransaction(diaTx)

    val request = PayoutRequestEntity(
      requestId = reqId,
      userId = user.id,
      userLivoId = user.livoId,
      userName = user.nickname,
      userAvatar = user.avatarUrl,
      diamondsAmount = diamondsAmount,
      payoutUsdAmount = usdAmount,
      paymentMethod = paymentMethod,
      accountDetails = accountDetails,
      status = "PENDING"
    )
    database.walletDao().insertPayoutRequest(request)

    database.socialDao().insertAuditLog(
      AuditLogEntity(
        actorId = user.id,
        actorName = user.nickname,
        action = "PAYOUT_REQUESTED",
        targetType = "WITHDRAWAL",
        targetId = reqId,
        details = "Requested payout of ${String.format("%,d", diamondsAmount)} Diamonds ($${String.format("%.2f", usdAmount)} USD) via $paymentMethod"
      )
    )

    val notif = NotificationEntity(
      userId = user.id,
      title = "Payout Request Submitted",
      content = "Your request for $${String.format("%.2f", usdAmount)} USD has been submitted for review. Ref: $reqId",
      type = "COIN"
    )
    database.socialDao().insertNotification(notif)

    cloudSyncEngine.writers.syncWallet(updatedWallet)
    cloudSyncEngine.writers.syncDiamondTransaction(diaTx)
    cloudSyncEngine.writers.syncPayoutRequest(request)
    cloudSyncEngine.writers.syncNotification(notif)

    Result.success(request)
  }

  suspend fun adminProcessPayout(
    requestId: String,
    approve: Boolean,
    adminNote: String
  ): Result<String> = withContext(Dispatchers.IO) {
    val actor = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val req = database.walletDao().getPayoutRequestById(requestId)
      ?: return@withContext Result.failure(IllegalArgumentException("Request not found"))

    if (req.status != "PENDING") {
      return@withContext Result.failure(IllegalStateException("Request is already ${req.status}"))
    }

    if (approve) {
      val updated = req.copy(
        status = "APPROVED",
        adminNote = adminNote,
        processedAt = System.currentTimeMillis()
      )
      database.walletDao().updatePayoutRequest(updated)

      val notif = NotificationEntity(
        userId = req.userId,
        title = "Payout Approved & Dispatched!",
        content = "Your payout of $${String.format("%.2f", req.payoutUsdAmount)} USD has been approved and sent to your ${req.paymentMethod} account.",
        type = "COIN"
      )
      database.socialDao().insertNotification(notif)

      database.socialDao().insertAuditLog(
        AuditLogEntity(
          actorId = actor.id,
          actorName = actor.nickname,
          action = "PAYOUT_APPROVED",
          targetType = "WITHDRAWAL",
          targetId = req.requestId,
          details = "Approved payout of $${String.format("%.2f", req.payoutUsdAmount)} to ${req.userName}. Note: $adminNote"
        )
      )
      cloudSyncEngine.writers.syncPayoutRequest(updated)
      cloudSyncEngine.writers.syncNotification(notif)
      Result.success("Payout request approved successfully")
    } else {
      // Reject and refund diamonds
      val userWallet = database.walletDao().getWallet(req.userId)
      if (userWallet != null) {
        val refundedBalance = userWallet.diamondBalance + req.diamondsAmount
        val updatedWallet = userWallet.copy(
          diamondBalance = refundedBalance,
          updatedAt = System.currentTimeMillis()
        )
        database.walletDao().insertOrUpdateWallet(updatedWallet)
        val refundTx = DiamondTransactionEntity(
          transactionId = "TX-REFUND-${UUID.randomUUID().toString().take(10)}",
          userId = req.userId,
          amount = req.diamondsAmount,
          balanceBefore = userWallet.diamondBalance,
          balanceAfter = refundedBalance,
          type = "ADMIN_ADJUST",
          referenceId = req.requestId,
          description = "Refunded ${req.diamondsAmount} Diamonds (Rejected payout: $adminNote)"
        )
        database.walletDao().insertDiamondTransaction(refundTx)
        cloudSyncEngine.writers.syncWallet(updatedWallet, asAdminAction = true)
        cloudSyncEngine.writers.syncDiamondTransaction(refundTx, asAdminAction = true)
      }

      val updated = req.copy(
        status = "REJECTED",
        adminNote = adminNote,
        processedAt = System.currentTimeMillis()
      )
      database.walletDao().updatePayoutRequest(updated)

      val notif = NotificationEntity(
        userId = req.userId,
        title = "Payout Request Rejected",
        content = "Your payout request was rejected: $adminNote. Your ${String.format("%,d", req.diamondsAmount)} Diamonds have been refunded.",
        type = "COIN"
      )
      database.socialDao().insertNotification(notif)

      database.socialDao().insertAuditLog(
        AuditLogEntity(
          actorId = actor.id,
          actorName = actor.nickname,
          action = "PAYOUT_REJECTED",
          targetType = "WITHDRAWAL",
          targetId = req.requestId,
          details = "Rejected payout of $${String.format("%.2f", req.payoutUsdAmount)} to ${req.userName}. Reason: $adminNote. Diamonds refunded."
        )
      )
      cloudSyncEngine.writers.syncPayoutRequest(updated)
      cloudSyncEngine.writers.syncNotification(notif)
      Result.success("Payout request rejected and diamonds refunded")
    }
  }

  private fun maskAccountNumber(raw: String): String {
    val cleaned = raw.trim()
    if (cleaned.length <= 4) return "****$cleaned"
    return "****${cleaned.takeLast(4)}"
  }

  suspend fun uploadPaymentProofImage(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
    mediaManager.encodeImageWithPreset(uri, com.example.data.media.LivoImagePreset.CHAT_IMAGE)
      .map { it.dataUri }
  }

  suspend fun submitResellerDiamondWithdrawal(
    resellerId: String,
    diamondsAmount: Long,
    paymentMethod: String,
    accountDetails: String,
    accountHolderName: String = ""
  ): Result<PayoutRequestEntity> = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val currencyConfig = getCurrencySettings()
    if (!currencyConfig.isWithdrawalEnabled) {
      return@withContext Result.failure(IllegalStateException("Diamond withdrawals are currently disabled by administrator."))
    }
    val reseller = database.enterpriseDao().getResellerById(resellerId)
      ?: return@withContext Result.failure(IllegalArgumentException("Selected coin reseller was not found."))
    if (reseller.status != "ACTIVE") {
      return@withContext Result.failure(IllegalStateException("This reseller is currently suspended or inactive."))
    }
    if (reseller.userId == user.id) {
      return@withContext Result.failure(IllegalStateException("You cannot submit a withdrawal to your own reseller account."))
    }
    val minAllowed = 5_000_000L
    val maxAllowed = 100_000_000L
    if (diamondsAmount < minAllowed) {
      return@withContext Result.failure(IllegalArgumentException("Your diamonds are not complete. Minimum withdrawal is 5,000,000 (5M) Diamonds."))
    }
    if (diamondsAmount > maxAllowed) {
      return@withContext Result.failure(IllegalArgumentException("Maximum withdrawal limit is 100,000,000 (100M) Diamonds."))
    }
    val cleanMethod = paymentMethod.trim().take(80)
    val cleanHolder = accountHolderName.trim().take(80)
    val cleanDetails = accountDetails.trim().take(240)
    if (cleanDetails.length < 4) {
      return@withContext Result.failure(IllegalArgumentException("Please enter your Receiving account number."))
    }
    if (cleanHolder.length < 2) {
      return@withContext Result.failure(IllegalArgumentException("Please enter the Recipient's Name."))
    }
    if (cleanMethod.length < 2) {
      return@withContext Result.failure(IllegalArgumentException("Please enter the Bank Name."))
    }
    val maskedDetails = maskAccountNumber(cleanDetails)

    val ratePer10k = reseller.exchangeRatePer10kDiamonds.coerceAtLeast(0.0001)
    val usdEquivalent = if (reseller.currencyCode.equals("USD", ignoreCase = true)) {
      (diamondsAmount.toDouble() / 10_000.0) * ratePer10k
    } else {
      diamondsAmount.toDouble() / currencyConfig.diamondsPerUsdWithdrawal.coerceAtLeast(1L).toDouble()
    }
    val estimatedCash = usdEquivalent
    val coinsAfterFee = (diamondsAmount * ((100 - currencyConfig.diamondExchangeFeePercent.coerceIn(0, 99)) / 100.0)).toLong()
    val reqId = "WD-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(6).uppercase()}"

    val txResult = runCatching {
      database.withTransaction {
        val recentExisting = database.walletDao().observePayoutRequests(user.id).firstOrNull().orEmpty()
        val now = System.currentTimeMillis()
        if (recentExisting.any { it.status == "PENDING" && it.resellerId == reseller.resellerId && (now - it.createdAt) < 10_000L }) {
          throw IllegalStateException("Duplicate withdrawal prevented. Please wait before submitting another request to this reseller.")
        }
        val wallet = database.walletDao().getWallet(user.id)
          ?: throw IllegalStateException("Wallet not found")
        if (wallet.diamondBalance < minAllowed) {
          throw IllegalStateException("Your diamonds are not complete. Minimum 5,000,000 (5M) Diamonds required.")
        }
        if (wallet.diamondBalance < diamondsAmount) {
          throw IllegalStateException("Insufficient diamonds. Available: ${String.format("%,d", wallet.diamondBalance)}")
        }
        val newDiamondBalance = wallet.diamondBalance - diamondsAmount
        val updatedWallet = wallet.copy(
          diamondBalance = newDiamondBalance,
          updatedAt = now
        )
        database.walletDao().insertOrUpdateWallet(updatedWallet)

        val diaTx = DiamondTransactionEntity(
          transactionId = "HOLD-$reqId",
          userId = user.id,
          amount = -diamondsAmount,
          balanceBefore = wallet.diamondBalance,
          balanceAfter = newDiamondBalance,
          type = "WITHDRAWAL_HOLD",
          referenceId = reqId,
          description = "Withdrawal hold for ${String.format("%,d", diamondsAmount)} Diamonds (${String.format("%,d", coinsAfterFee)} Reseller Coins after ${currencyConfig.diamondExchangeFeePercent}% cut) via ${reseller.name}"
        )
        database.walletDao().insertDiamondTransaction(diaTx)

        val request = PayoutRequestEntity(
          id = reqId,
          requestId = reqId,
          userId = user.id,
          userLivoId = user.livoId,
          userName = user.nickname,
          userAvatar = user.photoBase64.ifBlank { user.avatarUrl },
          diamondsAmount = diamondsAmount,
          payoutUsdAmount = usdEquivalent,
          paymentMethod = cleanMethod,
          accountDetails = cleanDetails,
          accountHolderName = cleanHolder,
          maskedAccountDetails = maskedDetails,
          status = "PENDING",
          createdAt = now,
          settlementUpdatedAt = now,
          diamondRefunded = false,
          resellerId = reseller.resellerId,
          resellerUserId = reseller.userId,
          resellerLivoId = reseller.userLivoId,
          resellerName = reseller.name,
          exchangeRate = ratePer10k,
          estimatedCashAmount = estimatedCash,
          currencyCode = "USD"
        )
        database.walletDao().insertPayoutRequest(request)

        val updatedReseller = reseller.copy(pendingOrders = reseller.pendingOrders + 1)
        database.enterpriseDao().upsertResellerProfile(updatedReseller)

        val userNotif = NotificationEntity(
          userId = user.id,
          title = "Withdrawal Request Submitted",
          content = "Held ${String.format("%,d", diamondsAmount)} Diamonds via ${reseller.name} ($cleanMethod $maskedDetails). Ref: $reqId",
          type = "WITHDRAWAL",
          targetType = "WITHDRAWAL",
          targetId = reqId
        )
        val resellerNotif = NotificationEntity(
          userId = reseller.userId,
          title = "New Diamond Withdrawal Order",
          content = "${user.nickname} (ID ${user.livoId}) requested ${String.format("%,d", diamondsAmount)} Diamonds ($${String.format(Locale.US, "%.2f", usdEquivalent)} USD) via $cleanMethod.",
          type = "WITHDRAWAL",
          targetType = "WITHDRAWAL",
          targetId = reqId
        )
        database.socialDao().insertNotification(userNotif)
        database.socialDao().insertNotification(resellerNotif)
        database.socialDao().insertAuditLog(
          AuditLogEntity(
            actorId = user.id,
            actorName = user.nickname,
            action = "RESELLER_WITHDRAWAL_SUBMITTED",
            targetType = "WITHDRAWAL",
            targetId = reqId,
            details = "Held $diamondsAmount Diamonds -> Reseller ${reseller.name} (${reseller.resellerId}), Method $cleanMethod ($maskedDetails)"
          )
        )
        Triple(Triple(updatedWallet, diaTx, request), Pair(userNotif, resellerNotif), updatedReseller)
      }
    }

    txResult.fold(
      onSuccess = { (triple, notifs, updatedReseller) ->
        val (updatedWallet, diaTx, request) = triple
        val (userNotif, resellerNotif) = notifs
        cloudSyncEngine.writers.syncWallet(updatedWallet)
        cloudSyncEngine.writers.syncDiamondTransaction(diaTx)
        cloudSyncEngine.writers.syncPayoutRequest(request)
        cloudSyncEngine.writers.syncResellerProfile(updatedReseller)
        cloudSyncEngine.writers.syncNotification(userNotif)
        cloudSyncEngine.writers.syncNotification(resellerNotif)
        Result.success(request)
      },
      onFailure = { Result.failure(it) }
    )
  }

  suspend fun updateResellerWithdrawalStatus(
    requestId: String,
    newStatus: String,
    note: String? = null,
    paymentProofUrl: String? = null,
    paymentTransactionId: String? = null
  ): Result<String> = withContext(Dispatchers.IO) {
    val actor = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val rawTarget = newStatus.trim().uppercase()
    val normalizedTarget = if (rawTarget == "PAID") "COMPLETED" else rawTarget
    val cleanNote = note?.trim()?.take(300)
    val cleanProofUrl = paymentProofUrl?.trim().orEmpty()
    val cleanTxId = paymentTransactionId?.trim()?.take(120).orEmpty()

    val txResult = runCatching {
      database.withTransaction {
        val req = database.walletDao().getPayoutRequestById(requestId)
          ?: throw IllegalArgumentException("Withdrawal request not found.")
        val current = req.status.uppercase()
        if (current in listOf("COMPLETED", "PAID", "REJECTED", "CANCELLED", "APPROVED")) {
          throw IllegalStateException("Request is already finalized ($current).")
        }

        val isRequester = actor.id == req.userId
        val isAssignedReseller = req.resellerUserId.isNotBlank() && actor.id == req.resellerUserId
        val isOfficial = actor.isSuperOfficialAdmin()

        val allowed = when (normalizedTarget) {
          "CANCELLED" -> (isRequester || isOfficial) && current == "PENDING"
          "ACCEPTED" -> (isAssignedReseller || isOfficial) && current == "PENDING"
          "PROCESSING" -> (isAssignedReseller || isOfficial) && current in listOf("PENDING", "ACCEPTED")
          "COMPLETED" -> (isAssignedReseller || isOfficial) && current in listOf("PENDING", "ACCEPTED", "PROCESSING")
          "REJECTED" -> (isAssignedReseller || isOfficial) && current in listOf("PENDING", "ACCEPTED", "PROCESSING")
          else -> false
        }
        if (!allowed) {
          throw IllegalStateException("Not permitted to transition $current -> $normalizedTarget.")
        }

        val resolvedProof = cleanProofUrl.ifBlank { req.paymentProofUrl }
        if (normalizedTarget == "COMPLETED" && resolvedProof.isBlank()) {
          throw IllegalArgumentException("Payment proof screenshot is required before marking this withdrawal as Paid.")
        }

        val now = System.currentTimeMillis()
        var refundedWallet: CoinWalletEntity? = null
        var refundTx: DiamondTransactionEntity? = null
        var didRefund = req.diamondRefunded
        if ((normalizedTarget == "REJECTED" || normalizedTarget == "CANCELLED") && !req.diamondRefunded) {
          val w = database.walletDao().getWallet(req.userId)
            ?: CoinWalletEntity(userId = req.userId)
          val refundedBal = w.diamondBalance + req.diamondsAmount
          val wUpdated = w.copy(diamondBalance = refundedBal, updatedAt = now)
          database.walletDao().insertOrUpdateWallet(wUpdated)
          val rTx = DiamondTransactionEntity(
            transactionId = "REFUND-${req.requestId}",
            userId = req.userId,
            amount = req.diamondsAmount,
            balanceBefore = w.diamondBalance,
            balanceAfter = refundedBal,
            type = "WITHDRAWAL_REFUND",
            referenceId = req.requestId,
            description = "Auto-refunded ${String.format("%,d", req.diamondsAmount)} Diamonds ($normalizedTarget: ${cleanNote ?: "No note"})"
          )
          database.walletDao().insertDiamondTransaction(rTx)
          refundedWallet = wUpdated
          refundTx = rTx
          didRefund = true
        }

        val updatedReq = req.copy(
          status = normalizedTarget,
          adminNote = cleanNote ?: req.adminNote,
          paymentProofUrl = resolvedProof,
          paymentTransactionId = cleanTxId.ifBlank { req.paymentTransactionId },
          settlementUpdatedAt = now,
          diamondRefunded = didRefund,
          processedAt = now
        )
        database.walletDao().updatePayoutRequest(updatedReq)

        var updatedReseller: ResellerProfileEntity? = null
        if (req.resellerId.isNotBlank() && normalizedTarget in listOf("COMPLETED", "REJECTED", "CANCELLED")) {
          database.enterpriseDao().getResellerById(req.resellerId)?.let { rsl ->
            val rUpdated = rsl.copy(
              pendingOrders = (rsl.pendingOrders - 1).coerceAtLeast(0),
              successfulOrders = if (normalizedTarget == "COMPLETED") rsl.successfulOrders + 1 else rsl.successfulOrders,
              failedOrders = if (normalizedTarget == "REJECTED" || normalizedTarget == "CANCELLED") rsl.failedOrders + 1 else rsl.failedOrders
            )
            database.enterpriseDao().upsertResellerProfile(rUpdated)
            updatedReseller = rUpdated
          }
        }

        val userNotif = NotificationEntity(
          userId = req.userId,
          title = if (normalizedTarget == "COMPLETED") "Withdrawal Paid" else "Withdrawal $normalizedTarget",
          content = when (normalizedTarget) {
            "ACCEPTED" -> "${req.resellerName.ifBlank { "Reseller" }} accepted your ${String.format("%,d", req.diamondsAmount)} Diamonds withdrawal (${req.requestId}). Offline settlement will follow."
            "PROCESSING" -> "Your withdrawal ${req.requestId} is being processed by ${req.resellerName.ifBlank { "Reseller" }}."
            "COMPLETED" -> "Withdrawal ${req.requestId} marked PAID! Payment proof is now available in your Wallet history."
            "REJECTED", "CANCELLED" -> "Withdrawal ${req.requestId} was $normalizedTarget. ${String.format("%,d", req.diamondsAmount)} Diamonds refunded automatically."
            else -> "Withdrawal ${req.requestId} updated to $normalizedTarget."
          },
          type = "WITHDRAWAL",
          targetType = "WITHDRAWAL",
          targetId = req.requestId
        )
        database.socialDao().insertNotification(userNotif)
        database.socialDao().insertAuditLog(
          AuditLogEntity(
            actorId = actor.id,
            actorName = actor.nickname,
            action = "RESELLER_WITHDRAWAL_$normalizedTarget",
            targetType = "WITHDRAWAL",
            targetId = req.requestId,
            details = "Status $current -> $normalizedTarget (${req.diamondsAmount} Diamonds). TxId: ${cleanTxId.ifBlank { "none" }}, Note: ${cleanNote.orEmpty()}"
          )
        )
        Quad(updatedReq, refundedWallet, refundTx, Pair(userNotif, updatedReseller))
      }
    }

    txResult.fold(
      onSuccess = { (updatedReq, refundedWallet, refundTx, pair) ->
        val (userNotif, updatedReseller) = pair
        cloudSyncEngine.writers.syncPayoutRequest(updatedReq)
        cloudSyncEngine.writers.syncNotification(userNotif)
        if (refundedWallet != null) {
          cloudSyncEngine.writers.syncWallet(refundedWallet, asAdminAction = (actor.id != refundedWallet.userId))
        }
        if (refundTx != null) {
          cloudSyncEngine.writers.syncDiamondTransaction(refundTx, asAdminAction = (actor.id != refundTx.userId))
        }
        if (updatedReseller != null) {
          cloudSyncEngine.writers.syncResellerProfile(updatedReseller)
        }
        Result.success(if (normalizedTarget == "COMPLETED") "Withdrawal marked Paid with proof." else "Withdrawal updated to $normalizedTarget.")
      },
      onFailure = { Result.failure(it) }
    )
  }

  private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

  suspend fun adminSaveRechargePackage(pkg: RechargePackageEntity): Result<String> = withContext(Dispatchers.IO) {
    database.walletDao().insertRechargePackage(pkg)
    Result.success("Package saved successfully")
  }

  suspend fun adminDeleteRechargePackage(id: String): Result<String> = withContext(Dispatchers.IO) {
    database.walletDao().deleteRechargePackage(id)
    Result.success("Package deleted successfully")
  }

  suspend fun sendGift(
    receiverId: String,
    giftId: String,
    count: Int,
    idempotencyKey: String = "TX-GIFT-${UUID.randomUUID().toString().take(16)}"
  ): Result<SendGiftResponse> = sendDynamicGift(
    receiverId = receiverId,
    giftId = giftId,
    count = count,
    location = if (_currentRoom.value != null) GiftLocation.ROOM else GiftLocation.PROFILE,
    idempotencyKey = idempotencyKey
  )

  suspend fun sendLuckyGift(
    receiverId: String,
    luckyGiftId: String,
    count: Int = 1,
    idempotencyKey: String = "TX-LUCKY-${UUID.randomUUID().toString().take(16)}"
  ): Result<SendGiftResponse> = sendDynamicGift(
    receiverId = receiverId,
    giftId = luckyGiftId,
    count = count,
    location = if (_currentRoom.value != null) GiftLocation.ROOM else GiftLocation.PROFILE,
    idempotencyKey = idempotencyKey
  )

  private val activeGiftSendKeys = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

  suspend fun sendDynamicGift(
    receiverId: String,
    giftId: String,
    count: Int,
    location: GiftLocation = GiftLocation.ROOM,
    idempotencyKey: String = "TX-GIFT-${UUID.randomUUID().toString().take(16)}"
  ): Result<SendGiftResponse> = sendDynamicGiftToRecipients(
    receiverIds = listOf(receiverId),
    giftId = giftId,
    count = count,
    location = location,
    idempotencyKey = idempotencyKey
  )

  suspend fun sendDynamicGiftToRecipients(
    receiverIds: List<String>,
    giftId: String,
    count: Int,
    location: GiftLocation = GiftLocation.ROOM,
    idempotencyKey: String = "TX-GIFT-${UUID.randomUUID().toString().take(16)}",
    comboCount: Int = 1
  ): Result<SendGiftResponse> = withContext(Dispatchers.IO) {
    val sender = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (count <= 0) return@withContext Result.failure(IllegalArgumentException("Gift quantity must be positive"))
    val uniqueReceiverIds = receiverIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    if (uniqueReceiverIds.isEmpty()) {
      return@withContext Result.failure(IllegalArgumentException("Select at least one recipient"))
    }
    if (!activeGiftSendKeys.add(idempotencyKey)) {
      return@withContext Result.failure(IllegalStateException("Gift send already in progress"))
    }
    try {
      val sysSettings = database.panelDao().getSystemSettings()
      if (sysSettings != null && !sysSettings.giftSendingEnabled && !sender.isSuperOfficialAdmin()) {
        return@withContext Result.failure(IllegalStateException("Gift sending is currently disabled by management."))
      }

      val existingGiftTx = database.walletDao().getGiftTransactionByTxId(idempotencyKey)
      if (existingGiftTx != null) {
        return@withContext Result.failure(IllegalStateException("Duplicate gift transaction detected: $idempotencyKey"))
      }

      giftEngine.ensureDefaultsSeeded(giftCatalog, luckyGiftCatalog)
      val gift = database.giftSystemDao().getGiftById(giftId) ?: run {
        val legacy = giftCatalog.find { it.id == giftId }
        val legacyLucky = luckyGiftCatalog.find { it.id == giftId }
        when {
          legacy != null -> DynamicGiftEntity(
            id = legacy.id,
            name = legacy.name,
            categoryId = "cat_${legacy.category.lowercase()}",
            categoryName = legacy.category,
            coinPrice = legacy.coinPrice,
            iconEmoji = legacy.iconEmoji,
            animationType = legacy.animationKey,
            charmPoints = legacy.coinPrice,
            wealthPoints = legacy.coinPrice,
            senderXpReward = (legacy.coinPrice / 10L).coerceAtLeast(1L)
          )
          legacyLucky != null -> DynamicGiftEntity(
            id = legacyLucky.id,
            name = legacyLucky.name,
            categoryId = "cat_lucky",
            categoryName = "Lucky",
            giftType = "LUCKY",
            coinPrice = legacyLucky.coinPrice,
            receiverDiamondReward = legacyLucky.receiverDiamondReward,
            platformCommissionCoins = legacyLucky.platformCommissionCoins,
            promotionalPoolAllocationCoins = legacyLucky.promotionalPoolAllocationCoins,
            senderXpReward = legacyLucky.senderXpReward,
            charmPoints = legacyLucky.charmPoints,
            wealthPoints = legacyLucky.wealthPoints,
            iconEmoji = legacyLucky.iconEmoji,
            animationType = legacyLucky.animationKey,
            animationDurationSec = legacyLucky.animationDurationSec
          )
          else -> null
        }
      } ?: return@withContext Result.failure(IllegalArgumentException("Gift not found or removed"))

      val settings = database.giftSystemDao().getGiftSettings() ?: GiftSystemSettingsEntity()
      if (!giftEngine.isLocationAllowed(gift, location, settings)) {
        return@withContext Result.failure(IllegalStateException("${gift.name} is currently unavailable in this location."))
      }

      val receivers = uniqueReceiverIds.mapNotNull { database.userDao().getUserById(it) }
      if (receivers.isEmpty()) {
        return@withContext Result.failure(IllegalArgumentException("Recipient not found"))
      }

      val perRecipientCost = gift.coinPrice * count
      val totalCost = perRecipientCost * receivers.size
      val now = System.currentTimeMillis()
      val isLucky = gift.giftType == "LUCKY" || gift.id.startsWith("lucky_")
      // Lucky Gift Economy Split: 10% Official Profit, 30% Receiver Diamonds, 60% Adaptive Payback Pool
      val profit10 = if (isLucky) {
        CoinEconomyRules.calculateOfficialProfit(CoinEconomyRules.SOURCE_LUCKY_GIFT, totalCost).second
      } else 0L
      val recipientDiamondsEach = when {
        isLucky -> ((perRecipientCost * CoinEconomyRules.LUCKY_GIFT_DIAMOND_SHARE_PERCENT) / 100L).coerceAtLeast(1L)
        gift.receiverDiamondReward < 0L -> perRecipientCost
        else -> gift.receiverDiamondReward * count
      }
      val totalReceiverDiamonds = recipientDiamondsEach * receivers.size
      val previousPoolCoins = if (isLucky) {
        database.coinEconomyDao().getAllLuckyGiftTransactions().firstOrNull()?.prizePoolAfterCoins ?: 0L
      } else 0L
      val poolContribution = if (isLucky) {
        (totalCost - profit10 - totalReceiverDiamonds).coerceAtLeast(0L)
      } else 0L
      val availablePrizePool = (previousPoolCoins + poolContribution).coerceAtLeast(0L)
      val luckyWinMultiplier = if (isLucky) {
        // Adaptive odds: scale high-tier multiplier frequency with live pool health so pool stays balanced and sustainable
        val unitPrice = gift.coinPrice.coerceAtLeast(1L)
        val healthRatio = availablePrizePool.toDouble() / (unitPrice * 25.0).coerceAtLeast(1.0)
        val roll = kotlin.random.Random.nextInt(1000)
        val rawMult = when {
          healthRatio >= 40.0 && roll < 1 -> 1000
          healthRatio >= 20.0 && roll < 3 -> 500
          healthRatio >= 4.0 && roll < 9 -> 100
          healthRatio >= 2.0 && roll < 22 -> 50
          healthRatio >= 0.8 && roll < 52 -> 20
          roll < 105 -> 10
          roll < 200 -> 5
          roll < 360 -> 2
          else -> 0
        }
        // Strict prize-pool guard: step down to the highest affordable configured multiplier so pool never goes negative
        when {
          rawMult > 0 && (unitPrice * rawMult) <= availablePrizePool -> rawMult
          rawMult > 0 -> CoinEconomyRules.LUCKY_GIFT_MULTIPLIERS.sortedDescending()
            .firstOrNull { it <= rawMult && (unitPrice * it) <= availablePrizePool } ?: 0
          else -> 0
        }
      } else 0
      val luckyWinCoins = if (luckyWinMultiplier > 0) (gift.coinPrice * luckyWinMultiplier).coerceAtLeast(1L) else 0L
      val prizePoolAfterCoins = (availablePrizePool - luckyWinCoins).coerceAtLeast(0L)
      val room = _currentRoom.value

      data class AgencyDiamondCommissionBundle(
        val ownerWallet: CoinWalletEntity,
        val ownerDiaTx: DiamondTransactionEntity,
        val ownerNotif: NotificationEntity,
        val updatedAgency: AgencyEntity
      )

      data class ReceiverUpdateBundle(
        val receiver: UserEntity,
        val wallet: CoinWalletEntity,
        val diaTx: DiamondTransactionEntity,
        val giftTx: GiftTransactionEntity,
        val agencyCommission: AgencyDiamondCommissionBundle? = null
      )

      val txResult = runCatching {
        database.withTransaction {
          val senderWallet = database.walletDao().getWallet(sender.id)
            ?: throw IllegalStateException("Sender wallet not found")
          if (senderWallet.balance < totalCost) {
            throw IllegalStateException("Insufficient coin balance. Required: $totalCost, Available: ${senderWallet.balance}")
          }
          val afterDebitBalance = senderWallet.balance - totalCost
          val receiverNamesLabel = if (receivers.size == 1) receivers.first().nickname else "All Seated (${receivers.size})"
          val senderCoinTx = CoinTransactionEntity(
            transactionId = idempotencyKey,
            userId = sender.id,
            amount = -totalCost,
            balanceBefore = senderWallet.balance,
            balanceAfter = afterDebitBalance,
            type = "GIFT_SEND",
            referenceId = gift.id,
            description = "Sent ${count}x ${gift.name} (${gift.iconEmoji}) to $receiverNamesLabel",
            timestamp = now
          )
          database.walletDao().insertTransaction(senderCoinTx)
          var newSenderBalance = afterDebitBalance
          if (luckyWinCoins > 0L) {
            val winTxId = "TX-LUCKWIN-${idempotencyKey}"
            val winTx = CoinTransactionEntity(
              transactionId = winTxId,
              userId = sender.id,
              amount = luckyWinCoins,
              balanceBefore = afterDebitBalance,
              balanceAfter = afterDebitBalance + luckyWinCoins,
              type = "LUCKY_GIFT_WIN",
              referenceId = gift.id,
              description = "Won ${luckyWinCoins} coins (x${luckyWinMultiplier}) sending ${gift.name}",
              timestamp = now
            )
            database.walletDao().insertTransaction(winTx)
            newSenderBalance = afterDebitBalance + luckyWinCoins
          }
          val updatedSenderWallet = senderWallet.copy(
            balance = newSenderBalance,
            totalSpent = senderWallet.totalSpent + totalCost,
            updatedAt = now
          )
          database.walletDao().insertOrUpdateWallet(updatedSenderWallet)

          val updatedExp = sender.experiencePoints + (gift.senderXpReward * count * receivers.size)
          val newLevel = calculateLevel(updatedExp)
          val updatedSender = sender.copy(
            wealthScore = sender.wealthScore + (gift.wealthPoints * count * receivers.size),
            experiencePoints = updatedExp,
            level = newLevel
          )
          database.userDao().updateUser(updatedSender)

          val bundles = receivers.mapIndexed { idx, receiver ->
            val subTxId = if (receivers.size == 1) idempotencyKey else "${idempotencyKey}_R$idx"
            val membership = database.socialDao().getUserAgencyMembership(receiver.id)
            val receiverAgency = membership?.let { database.socialDao().getAgencyById(it.agencyId) }
              ?.takeIf { it.status == "ACTIVE" && it.ownerId.isNotBlank() && it.ownerId != receiver.id }
            val (agencyOwnerCut, receiverNetDiamonds) = if (receiverAgency != null) {
              RoomAndAgencyPayoutEngine.calculateAgencyMemberGiftSplit(recipientDiamondsEach)
            } else {
              0L to recipientDiamondsEach
            }

            val receiverWallet = database.walletDao().getWallet(receiver.id) ?: CoinWalletEntity(userId = receiver.id)
            val newReceiverDiamondBalance = receiverWallet.diamondBalance + receiverNetDiamonds
            val updatedReceiverWallet = receiverWallet.copy(
              diamondBalance = newReceiverDiamondBalance,
              updatedAt = now
            )
            database.walletDao().insertOrUpdateWallet(updatedReceiverWallet)

            val receiverDiaTx = DiamondTransactionEntity(
              transactionId = "TX-DIA-${UUID.randomUUID().toString().take(16)}",
              userId = receiver.id,
              amount = receiverNetDiamonds,
              balanceBefore = receiverWallet.diamondBalance,
              balanceAfter = newReceiverDiamondBalance,
              type = "GIFT_REWARD",
              referenceId = gift.id,
              description = if (agencyOwnerCut > 0L) {
                "Received ${count}x ${gift.name} from ${sender.nickname} (90% after 10% agency share)"
              } else {
                "Received ${count}x ${gift.name} from ${sender.nickname}"
              },
              timestamp = now
            )
            database.walletDao().insertDiamondTransaction(receiverDiaTx)

            val agencyCommissionBundle = if (receiverAgency != null && agencyOwnerCut > 0L) {
              val ownerWallet = database.walletDao().getWallet(receiverAgency.ownerId)
                ?: CoinWalletEntity(userId = receiverAgency.ownerId)
              val newOwnerDia = ownerWallet.diamondBalance + agencyOwnerCut
              val updatedOwnerWallet = ownerWallet.copy(
                diamondBalance = newOwnerDia,
                updatedAt = now
              )
              database.walletDao().insertOrUpdateWallet(updatedOwnerWallet)

              val ownerDiaTx = DiamondTransactionEntity(
                transactionId = "TX-AG10-${subTxId.take(18)}",
                userId = receiverAgency.ownerId,
                amount = agencyOwnerCut,
                balanceBefore = ownerWallet.diamondBalance,
                balanceAfter = newOwnerDia,
                type = "AGENCY_GIFT_COMMISSION",
                referenceId = gift.id,
                description = "10% agency diamond commission from ${receiver.nickname}'s received ${gift.name}",
                timestamp = now
              )
              database.walletDao().insertDiamondTransaction(ownerDiaTx)

              val updatedAgency = receiverAgency.copy(
                totalMonthlyDiamonds = receiverAgency.totalMonthlyDiamonds + agencyOwnerCut
              )
              database.socialDao().updateAgency(updatedAgency)

              val ownerNotif = NotificationEntity(
                id = "NOTIF-AG10-${subTxId.take(18)}",
                userId = receiverAgency.ownerId,
                title = "Agency Commission (10%)",
                content = "You earned ${String.format(java.util.Locale.US, "%,d", agencyOwnerCut)} Diamonds (10%) from ${receiver.nickname} receiving ${count}x ${gift.name}.",
                type = "AGENCY_COMMISSION_10",
                timestamp = now,
                targetType = "AGENCY",
                targetId = receiverAgency.id,
                secondaryId = receiver.id
              )
              database.socialDao().insertNotification(ownerNotif)

              AgencyDiamondCommissionBundle(updatedOwnerWallet, ownerDiaTx, ownerNotif, updatedAgency)
            } else null

            val giftTx = GiftTransactionEntity(
              transactionId = subTxId,
              senderId = sender.id,
              senderName = sender.nickname,
              receiverId = receiver.id,
              receiverName = receiver.nickname,
              roomId = room?.id,
              giftId = gift.id,
              giftName = gift.name,
              count = count,
              totalCoins = perRecipientCost,
              diamondReward = recipientDiamondsEach,
              status = "COMPLETED",
              timestamp = now
            )
            database.walletDao().insertGiftTransaction(giftTx)

            val updatedReceiver = receiver.copy(
              charmScore = receiver.charmScore + (gift.charmPoints * count)
            )
            database.userDao().updateUser(updatedReceiver)
            ReceiverUpdateBundle(updatedReceiver, updatedReceiverWallet, receiverDiaTx, giftTx, agencyCommissionBundle)
          }

          Quad(updatedSender, updatedSenderWallet, senderCoinTx, Pair(bundles, receiverNamesLabel))
        }
      }

      txResult.fold(
        onFailure = { return@withContext Result.failure(it) },
        onSuccess = { (updatedSender, updatedSenderWallet, senderCoinTx, pair) ->
          val (bundles, receiverNamesLabel) = pair
          _currentUser.value = updatedSender

          if (room != null && location == GiftLocation.ROOM) {
            val giftMsg = RoomMessageEntity(
              roomId = room.id,
              senderId = sender.id,
              senderName = sender.nickname,
              senderAvatar = sender.avatarUrl,
              senderLivoId = sender.livoId,
              messageType = if (isLucky && luckyWinMultiplier > 0) "LUCKY_WIN" else "GIFT",
              content = if (isLucky && luckyWinMultiplier > 0) {
                "Won ${com.example.data.arcade.LivoGameBettingChips.formatFull(luckyWinCoins)} coins (x$luckyWinMultiplier) from ${gift.name}"
              } else {
                "sent ${count}x ${gift.name} to $receiverNamesLabel"
              },
              giftIcon = if (isLucky && luckyWinMultiplier > 0) "x$luckyWinMultiplier" else gift.iconEmoji,
              giftQuantity = count
            )
            database.roomDao().insertRoomMessage(giftMsg)
            cloudSyncEngine.writers.sendRoomMessage(giftMsg)
            val giftCfg = EffectManagementRepository.get(context).resolveGiftEffectFor(gift.id)
            val resolvedSoundUrl = giftCfg?.audioUrl.orEmpty()
            val resolvedSoundEnabled = giftCfg?.audioEnabled ?: gift.hasSoundEffect
            val resolvedAnimEnabled = giftCfg?.animationEnabled ?: true
            val resolvedAnimUrl = giftCfg?.animationUrl?.takeIf { it.isNotBlank() }
            val resolvedMime = giftCfg?.animationMimeType?.takeIf { it.isNotBlank() } ?: gift.animationMimeType
            val resolvedIsVideo = resolvedAnimUrl != null && (
              resolvedMime.startsWith("video/", true) ||
                resolvedAnimUrl.lowercase().let { it.endsWith(".mp4") || it.endsWith(".webm") }
              )
            val resolvedDuration = (giftCfg?.durationSec ?: gift.animationDurationSec).coerceIn(1, 35)
            val resolvedVideoUrl = if (resolvedIsVideo && resolvedAnimUrl != null) resolvedAnimUrl else gift.videoUrl

            // Only play legacy chime for non-video gifts with no custom audio file assigned so MP4 audio plays cleanly
            if (resolvedSoundEnabled && resolvedSoundUrl.isBlank() && resolvedVideoUrl.isBlank()) {
              val audioPrefs = EffectManagementRepository.get(context).userAudioSettings.value
              if (audioPrefs.masterSoundEnabled && audioPrefs.giftSoundEnabled) {
                voiceEngine.playGiftSound()
              }
            }
            roomEngine.syncRoomCounts(room.id)

            if (settings.isGiftAnimationsEnabled || (resolvedSoundEnabled && resolvedSoundUrl.isNotBlank())) {
              val animEvent = RoomGiftAnimationEvent(
                eventId = "anim_${idempotencyKey}",
                roomId = room.id,
                senderId = sender.id,
                senderName = sender.nickname,
                receiverName = receiverNamesLabel,
                giftId = gift.id,
                giftName = gift.name,
                iconEmoji = gift.iconEmoji,
                iconUrl = if (!resolvedIsVideo && resolvedAnimUrl != null) resolvedAnimUrl else gift.iconUrl,
                videoUrl = resolvedVideoUrl,
                animationBase64 = if (resolvedAnimUrl == null) gift.animationBase64 else "",
                animationMimeType = resolvedMime,
                count = count,
                totalCoins = totalCost,
                animationType = gift.animationType,
                durationSec = resolvedDuration,
                isLucky = isLucky,
                timestamp = now,
                soundUrl = resolvedSoundUrl,
                soundVolume = (giftCfg?.volume ?: 0.85f).coerceIn(0f, 1f),
                soundEnabled = resolvedSoundEnabled,
                animationEnabled = resolvedAnimEnabled && settings.isGiftAnimationsEnabled,
                senderAvatar = sender.avatarUrl,
                senderVipLevel = sender.vipLevelCompat(),
                senderLevel = sender.level,
                recipientCount = receivers.size,
                luckyWinMultiplier = luckyWinMultiplier,
                luckyWinCoins = luckyWinCoins,
                comboCount = comboCount
              )
              giftEngine.emitRoomGiftAnimation(animEvent)
              cloudSyncEngine.writers.publishRoomGiftEvent(animEvent)
              if (isLucky && luckyWinMultiplier >= com.example.ui.components.GlobalAnnouncementBus.MIN_LUCKY_GIFT_BANNER_MULTIPLIER && luckyWinCoins > 0L) {
                com.example.ui.components.GlobalAnnouncementBus.emitLuckyGiftWinIfEligible(
                  senderId = sender.id,
                  senderName = sender.nickname,
                  senderAvatar = sender.photoBase64.ifBlank { sender.avatarUrl },
                  giftName = gift.name,
                  multiplier = luckyWinMultiplier,
                  backCoins = luckyWinCoins,
                  roomId = room.id
                )
              }
              if (totalCost >= com.example.ui.components.GlobalAnnouncementBus.MIN_BIG_GIFT_BANNER_COINS) {
                com.example.ui.components.GlobalAnnouncementBus.emitBigGiftIfEligible(
                  senderId = sender.id,
                  senderName = sender.nickname,
                  senderAvatar = sender.photoBase64.ifBlank { sender.avatarUrl },
                  receiverName = receiverNamesLabel,
                  giftName = gift.name,
                  count = count * receivers.size,
                  totalCoins = totalCost,
                  roomId = room.id
                )
              }
            }
          }

          val commissionCoins = gift.platformCommissionCoins * count
          bundles.forEach { b ->
            enterprise.recordVerifiedGiftLedgerAndCommissions(
              txId = b.giftTx.transactionId,
              senderId = sender.id,
              receiverId = b.receiver.id,
              coinCost = perRecipientCost,
              diamondReward = recipientDiamondsEach,
              roomId = room?.id,
              platformRevenueCoins = commissionCoins
            )
            if (isLucky) {
              val isFirstBundle = b === bundles.first()
              coinEconomy.recordLuckyGiftTransactionAndProfit(
                sourceTxId = b.giftTx.transactionId,
                rewardTxId = if (isFirstBundle && luckyWinCoins > 0L) "TX-LUCKWIN-${idempotencyKey}" else "",
                sender = updatedSender,
                receiver = b.receiver,
                roomId = room?.id.orEmpty(),
                giftId = gift.id,
                giftName = gift.name,
                quantity = count,
                totalCoinsSpent = perRecipientCost,
                multiplier = if (isFirstBundle) luckyWinMultiplier else 0,
                rewardCoins = if (isFirstBundle) luckyWinCoins else 0L,
                prizePoolAfterCoins = prizePoolAfterCoins,
                status = CoinEconomyRules.STATUS_CONFIRMED,
                timestamp = now
              )
            }
            cp.recordVerifiedGiftCp(
              receiver = b.receiver,
              senderId = sender.id,
              senderName = sender.nickname,
              giftTransactionId = b.giftTx.transactionId,
              giftId = gift.id,
              giftName = gift.name,
              giftCoinValue = perRecipientCost,
              isLuckyGift = isLucky
            )
            charmWealthLevels.recordValidGiftProgression(
              sender = updatedSender,
              receiver = b.receiver,
              coinsSpent = perRecipientCost,
              giftTransactionId = b.giftTx.transactionId,
              giftStatus = b.giftTx.status
            )
            agencyLevels.recordVerifiedGiftExp(
              repository = this@LivoRepository,
              receiverId = b.receiver.id,
              giftCoins = perRecipientCost,
              giftTxId = b.giftTx.transactionId,
              giftStatus = b.giftTx.status,
              senderName = sender.nickname
            )
            if (room != null && location == GiftLocation.ROOM) {
              rocketLaunch.recordVerifiedGift(
                repository = this@LivoRepository,
                room = room,
                sender = updatedSender,
                giftCoins = perRecipientCost,
                giftTxId = b.giftTx.transactionId,
                giftStatus = b.giftTx.status
              )
              topRoomLeaderboard.recordVerifiedGift(
                roomId = room.id,
                senderId = updatedSender.id,
                senderName = updatedSender.nickname,
                receiverId = b.receiver.id,
                receiverName = b.receiver.nickname,
                coins = perRecipientCost,
                txStatus = b.giftTx.status
              )
            }
            coupleAndMentions.recordPartnerGiftPoints(
              senderId = sender.id,
              receiverId = b.receiver.id,
              coins = perRecipientCost,
              giftName = gift.name
            )
            cloudSyncEngine.writers.publishGiftTransaction(b.giftTx)
            cloudSyncEngine.writers.syncWallet(b.wallet)
            cloudSyncEngine.writers.syncDiamondTransaction(b.diaTx)
            cloudSyncEngine.writers.updateUserProfiles(b.receiver)
            b.agencyCommission?.let { agCom ->
              runCatching { cloudSyncEngine.writers.syncWallet(agCom.ownerWallet, asAdminAction = true) }
              runCatching { cloudSyncEngine.writers.syncDiamondTransaction(agCom.ownerDiaTx, asAdminAction = true) }
              runCatching { cloudSyncEngine.writers.syncNotification(agCom.ownerNotif) }
            }
          }

          cloudSyncEngine.writers.syncWallet(updatedSenderWallet)
          cloudSyncEngine.writers.syncCoinTransaction(senderCoinTx)
          cloudSyncEngine.writers.updateUserProfiles(updatedSender)

          return@withContext Result.success(
            SendGiftResponse(
              success = true,
              newBalance = updatedSenderWallet.balance,
              transactionId = idempotencyKey,
              message = if (luckyWinMultiplier > 0) "Won $luckyWinCoins (x$luckyWinMultiplier)!" else "Successfully sent ${gift.name}",
              luckyWinMultiplier = luckyWinMultiplier,
              luckyWinCoins = luckyWinCoins
            )
          )
        }
      )
    } finally {
      activeGiftSendKeys.remove(idempotencyKey)
    }
  }

  fun observeAllGiftTransactions(): Flow<List<GiftTransactionEntity>> =
    database.walletDao().observeAllGiftTransactions()

  suspend fun refundGiftTransaction(transactionId: String, reason: String): Result<String> =
    withContext(Dispatchers.IO) {
      val actor = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      if (actor.role != UserRole.OFFICIAL && actor.role != UserRole.SUPER_ADMIN) {
        return@withContext Result.failure(IllegalStateException("Only Official / Super Admin can process gift refunds."))
      }
      val giftTx = database.walletDao().getGiftTransactionByTxId(transactionId)
        ?: return@withContext Result.failure(IllegalArgumentException("Gift transaction not found"))
      if (giftTx.status == "REFUNDED") {
        return@withContext Result.failure(IllegalStateException("Gift transaction already refunded"))
      }

      val now = System.currentTimeMillis()
      // Refund coins to sender
      val senderWallet = database.walletDao().getWallet(giftTx.senderId)
      if (senderWallet != null) {
        val refundedBal = senderWallet.balance + giftTx.totalCoins
        val updatedSenderWallet = senderWallet.copy(balance = refundedBal, updatedAt = now)
        database.walletDao().insertOrUpdateWallet(updatedSenderWallet)
        val refundCoinTx = CoinTransactionEntity(
          transactionId = "TX-REF-${giftTx.transactionId.take(24)}",
          userId = giftTx.senderId,
          amount = giftTx.totalCoins,
          balanceBefore = senderWallet.balance,
          balanceAfter = refundedBal,
          type = "REFUND",
          referenceId = giftTx.transactionId,
          description = "Refund for ${giftTx.giftName}: $reason",
          timestamp = now
        )
        database.walletDao().insertTransaction(refundCoinTx)
        cloudSyncEngine.writers.syncWallet(updatedSenderWallet, asAdminAction = true)
        cloudSyncEngine.writers.syncCoinTransaction(refundCoinTx, asAdminAction = true)
      }

      // Mark transaction refunded & reverse CP automatically if configured
      database.walletDao().insertGiftTransaction(giftTx.copy(status = "REFUNDED"))
      cp.reverseGiftCp(giftTx.transactionId, reason)
      Result.success("Gift refunded and CP reversed (if enabled)")
    }

  // ==========================================================================
  // Official Diamond-to-Coin Exchange System (30% Fee, 70% Coins output)
  // Conversion Formula: Coins Received = Diamonds Exchanged × 0.70
  // ==========================================================================
  suspend fun exchangeDiamondsToCoins(
    diamondsToExchange: Long,
    idempotencyKey: String = UUID.randomUUID().toString()
  ): Result<ExchangeTransactionEntity> = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Not logged in"))

    if (diamondsToExchange <= 0) {
      return@withContext Result.failure(IllegalArgumentException("Exchange amount must be greater than zero."))
    }

    val currencyConfig = getCurrencySettings()
    if (!currencyConfig.isExchangeEnabled) {
      return@withContext Result.failure(IllegalStateException("Diamond exchanges are currently suspended by administrator."))
    }

    if (diamondsToExchange < 1L) {
      return@withContext Result.failure(IllegalArgumentException("Minimum exchange amount is 1 Diamond."))
    }

    if (diamondsToExchange > currencyConfig.maxDailyExchangeDiamonds) {
      return@withContext Result.failure(IllegalArgumentException("Maximum daily limit is ${currencyConfig.maxDailyExchangeDiamonds} Diamonds."))
    }

    // Check duplicate request
    val existingTx = database.walletDao().getExchangeTransactionById(idempotencyKey)
    if (existingTx != null) {
      return@withContext Result.success(existingTx)
    }

    val wallet = database.walletDao().getWallet(user.id)
      ?: return@withContext Result.failure(IllegalStateException("Wallet not found"))

    if (wallet.diamondBalance < diamondsToExchange) {
      return@withContext Result.failure(IllegalStateException("Insufficient diamonds. Available: ${wallet.diamondBalance}, Requested: $diamondsToExchange"))
    }

    // Official server-side calculation:
    // 30% platform fee, 70% user received
    val feePercent = currencyConfig.diamondExchangeFeePercent // 30
    val exchangeRate = currencyConfig.exchangeOutputCoinsPer100Diamonds / 100.0 // 0.70
    val feeEquivalentDiamonds = (diamondsToExchange * (feePercent / 100.0)).toLong() // 300
    val coinsToCredit = (diamondsToExchange * exchangeRate).toLong() // 700

    val newDiamondBalance = wallet.diamondBalance - diamondsToExchange
    val newCoinBalance = wallet.balance + coinsToCredit

    // Atomic update of both balances
    val updatedWallet = wallet.copy(
      diamondBalance = newDiamondBalance,
      balance = newCoinBalance,
      updatedAt = System.currentTimeMillis()
    )
    database.walletDao().insertOrUpdateWallet(updatedWallet)

    // Debit Diamonds ledger entry
    val diaTx = DiamondTransactionEntity(
      transactionId = "TX-DIA-EX-$idempotencyKey",
      userId = user.id,
      amount = -diamondsToExchange,
      balanceBefore = wallet.diamondBalance,
      balanceAfter = newDiamondBalance,
      type = "EXCHANGE_DEBIT",
      referenceId = idempotencyKey,
      description = "Exchanged $diamondsToExchange Diamonds for $coinsToCredit Coins ($feePercent% fee: $feeEquivalentDiamonds 💎)"
    )
    database.walletDao().insertDiamondTransaction(diaTx)

    // Credit Coins ledger entry
    val coinTx = CoinTransactionEntity(
      transactionId = "TX-COIN-EX-$idempotencyKey",
      userId = user.id,
      amount = coinsToCredit,
      balanceBefore = wallet.balance,
      balanceAfter = newCoinBalance,
      type = "REWARD",
      referenceId = idempotencyKey,
      description = "Credited $coinsToCredit Coins from $diamondsToExchange Diamonds exchange"
    )
    database.walletDao().insertTransaction(coinTx)

    // Record permanent Exchange Transaction Receipt
    val exchangeReceipt = ExchangeTransactionEntity(
      transactionId = idempotencyKey,
      userId = user.id,
      diamondsExchanged = diamondsToExchange,
      feePercentage = feePercent,
      feeDiamondsEquivalent = feeEquivalentDiamonds,
      coinsCredited = coinsToCredit,
      exchangeRateUsed = exchangeRate,
      status = "COMPLETED"
    )
    database.walletDao().insertExchangeTransaction(exchangeReceipt)

    // Audit log
    database.socialDao().insertAuditLog(
      AuditLogEntity(
        actorId = user.id,
        actorName = user.nickname,
        action = "DIAMOND_EXCHANGE",
        targetType = "WALLET",
        targetId = user.id,
        details = "Exchanged $diamondsToExchange 💎 -> $coinsToCredit 🪙 ($feePercent% platform fee: $feeEquivalentDiamonds 💎)"
      )
    )

    // Dispatch notification
    val notif = NotificationEntity(
      userId = user.id,
      title = "Exchange Completed",
      content = "Successfully exchanged $diamondsToExchange Diamonds for $coinsToCredit Coins.",
      type = "COIN"
    )
    database.socialDao().insertNotification(notif)

    cloudSyncEngine.writers.syncWallet(updatedWallet)
    cloudSyncEngine.writers.syncDiamondTransaction(diaTx)
    cloudSyncEngine.writers.syncCoinTransaction(coinTx)
    cloudSyncEngine.writers.syncNotification(notif)

    coinEconomy.recordExchangeProfit(
      exchangeTxId = idempotencyKey,
      user = user,
      diamondsExchanged = diamondsToExchange,
      configuredFeeAmount = feeEquivalentDiamonds,
      coinsUserReceived = coinsToCredit,
      status = CoinEconomyRules.STATUS_CONFIRMED
    )

    Result.success(exchangeReceipt)
  }

  fun observeAllExchangeTransactions(): Flow<List<ExchangeTransactionEntity>> =
    database.walletDao().observeAllExchangeTransactions()

  private fun calculateLevel(exp: Long): Int {
    // Level formula: level = sqrt(exp / 500) + 1
    val calculated = (Math.sqrt((exp / 500.0)).toInt() + 1).coerceIn(1, 100)
    return calculated
  }


  // ==========================================================================
  // Rankings (Real-Time Database Aggregation Across Time Boundaries)
  // ==========================================================================
  fun getPeriodStartMillis(period: RankingPeriod, nowMillis: Long = System.currentTimeMillis()): Long {
    if (period == RankingPeriod.ALL_TIME) return 0L
    val cal = Calendar.getInstance().apply {
      timeInMillis = nowMillis
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
    when (period) {
      RankingPeriod.DAILY -> Unit
      RankingPeriod.WEEKLY -> cal.set(Calendar.DAY_OF_WEEK, cal.firstDayOfWeek)
      RankingPeriod.MONTHLY -> cal.set(Calendar.DAY_OF_MONTH, 1)
      RankingPeriod.ALL_TIME -> return 0L
    }
    return cal.timeInMillis
  }

  private fun formatHostingDuration(totalSeconds: Long): String {
    val hours = totalSeconds / 3600L
    val mins = (totalSeconds % 3600L) / 60L
    val secs = totalSeconds % 60L
    return when {
      hours > 0 -> "${hours}h ${mins}m hosted"
      mins > 0 -> "${mins}m ${secs}s hosted"
      else -> "${secs}s hosted"
    }
  }

  private fun computeRankingsFromSnapshot(
    type: RankingType,
    period: RankingPeriod,
    users: List<UserEntity>,
    activeRooms: List<RoomEntity>,
    allRooms: List<RoomEntity>,
    giftTransactions: List<GiftTransactionEntity>,
    activityLogs: List<RoomActivityLogEntity>,
    nowMillis: Long = System.currentTimeMillis()
  ): List<RankingItem> {
    val periodStart = getPeriodStartMillis(period, nowMillis)
    val userMap = users.filter { !it.isBanned }.associateBy { it.id }
    val completedGiftsInPeriod = giftTransactions.filter {
      it.status == "COMPLETED" && it.timestamp >= periodStart && it.totalCoins > 0L
    }
    val logsInPeriod = activityLogs.filter { it.isVerified && it.endedAt >= periodStart }

    return when (type) {
      RankingType.WEALTH -> {
        val wealthBySender = completedGiftsInPeriod
          .groupBy { it.senderId }
          .mapValues { (_, txs) -> txs.sumOf { it.totalCoins } }

        wealthBySender.entries
          .mapNotNull { (senderId, score) ->
            val u = userMap[senderId] ?: return@mapNotNull null
            if (score <= 0L) return@mapNotNull null
            u to score
          }
          .sortedByDescending { it.second }
          .take(30)
          .mapIndexed { idx, (u, score) ->
            RankingItem(
              rank = idx + 1,
              entityId = u.id,
              numericId = u.livoId,
              name = u.nickname,
              avatarUrl = u.avatarUrl,
              score = score,
              level = u.level,
              role = u.role,
              frameId = u.equippedFrameId,
              subtitle = "Coins spent on gifts"
            )
          }
      }

      RankingType.CHARM -> {
        val charmByReceiver = completedGiftsInPeriod
          .groupBy { it.receiverId }
          .mapValues { (_, txs) -> txs.sumOf { it.totalCoins } }

        charmByReceiver.entries
          .mapNotNull { (receiverId, score) ->
            val u = userMap[receiverId] ?: return@mapNotNull null
            if (score <= 0L) return@mapNotNull null
            u to score
          }
          .sortedByDescending { it.second }
          .take(30)
          .mapIndexed { idx, (u, score) ->
            RankingItem(
              rank = idx + 1,
              entityId = u.id,
              numericId = u.livoId,
              name = u.nickname,
              avatarUrl = u.avatarUrl,
              score = score,
              level = u.level,
              role = u.role,
              frameId = u.equippedFrameId,
              subtitle = "Gift value received"
            )
          }
      }

      RankingType.ROOM -> {
        val giftsByRoom = completedGiftsInPeriod
          .filter { !it.roomId.isNullOrBlank() }
          .groupBy { it.roomId!! }
          .mapValues { (_, txs) -> txs.sumOf { it.totalCoins } }

        val logsByRoom = logsInPeriod.groupBy { it.roomId }

        activeRooms.mapNotNull { room ->
          val roomGifts = giftsByRoom[room.id] ?: 0L
          val roomLogs = logsByRoom[room.id].orEmpty()
          // Anti-inflation: cap join log points per participant to max 50 pts in the period
          val engagementPts = roomLogs
            .filter { it.activityType == "PARTICIPANT_JOIN" }
            .groupBy { it.participantUserId }
            .values
            .sumOf { list -> list.sumOf { it.points }.coerceAtMost(50L) }
          val hostSessionPts = roomLogs
            .filter { it.activityType == "HOST_SESSION" }
            .sumOf { (it.durationSeconds / 10L).coerceAtMost(3600L) }
          val liveParticipantPts = room.listenersCount.toLong() * 10L

          val totalScore = roomGifts + engagementPts + hostSessionPts + liveParticipantPts
          if (totalScore <= 0L) return@mapNotNull null

          Triple(room, totalScore, roomGifts)
        }
          .sortedByDescending { it.second }
          .take(30)
          .mapIndexed { idx, (r, score, roomGifts) ->
            RankingItem(
              rank = idx + 1,
              entityId = r.id,
              numericId = r.roomNumber,
              name = r.title,
              avatarUrl = r.coverUrl.ifBlank { r.ownerAvatar },
              score = score,
              level = 1,
              role = UserRole.USER,
              subtitle = "${r.listenersCount} online • ${String.format("%,d", roomGifts)} gift pts",
              secondaryMetric = roomGifts
            )
          }
      }

      RankingType.HOST -> {
        val roomOwnerMap = allRooms.associate { it.id to it.ownerId }
        val hostStats = mutableMapOf<String, Triple<Long, Long, Long>>() // hostId -> (durationSec, giftPts, joinPts)

        logsInPeriod.forEach { log ->
          val hId = log.hostUserId
          val prev = hostStats[hId] ?: Triple(0L, 0L, 0L)
          when (log.activityType) {
            "HOST_SESSION" -> {
              hostStats[hId] = prev.copy(first = prev.first + log.durationSeconds.coerceAtLeast(1L))
            }
            "PARTICIPANT_JOIN" -> {
              hostStats[hId] = prev.copy(third = prev.third + log.points.coerceAtMost(20L))
            }
          }
        }

        completedGiftsInPeriod.forEach { tx ->
          val ownerId = tx.roomId?.let { roomOwnerMap[it] } ?: tx.receiverId
          val prev = hostStats[ownerId] ?: Triple(0L, 0L, 0L)
          hostStats[ownerId] = prev.copy(second = prev.second + tx.totalCoins)
        }

        hostStats.entries.mapNotNull { (hostId, metrics) ->
          val u = userMap[hostId] ?: return@mapNotNull null
          val (durationSec, giftActivity, joinEngagement) = metrics
          val totalScore = (durationSec * 2L) + giftActivity + joinEngagement
          if (totalScore <= 0L) return@mapNotNull null
          Triple(u, totalScore, durationSec)
        }
          .sortedByDescending { it.second }
          .take(30)
          .mapIndexed { idx, (u, score, durationSec) ->
            RankingItem(
              rank = idx + 1,
              entityId = u.id,
              numericId = u.livoId,
              name = u.nickname,
              avatarUrl = u.avatarUrl,
              score = score,
              level = u.level,
              role = u.role,
              frameId = u.equippedFrameId,
              subtitle = formatHostingDuration(durationSec),
              secondaryMetric = durationSec
            )
          }
      }

      RankingType.CP -> emptyList()
    }
  }

  fun observeRankings(type: RankingType, period: RankingPeriod): Flow<List<RankingItem>> {
    if (type == RankingType.CP) {
      return cp.observeCpRankings(period)
    }
    val periodStart = getPeriodStartMillis(period)
    return combine(
      database.userDao().observeAllUsers(),
      database.roomDao().observeActiveRooms(),
      database.walletDao().observeAllGiftTransactions(),
      database.roomDao().observeActivityLogsSince(periodStart)
    ) { users, activeRooms, gifts, logs ->
      computeRankingsFromSnapshot(
        type = type,
        period = period,
        users = users,
        activeRooms = activeRooms,
        allRooms = activeRooms,
        giftTransactions = gifts,
        activityLogs = logs
      )
    }.flowOn(Dispatchers.IO)
  }

  fun observeHomeTopRankings(): Flow<List<RankingItem>> {
    return combine(
      database.userDao().observeAllUsers(),
      database.walletDao().observeAllGiftTransactions()
    ) { users, gifts ->
      val userMap = users.filter { !it.isBanned }.associateBy { it.id }
      val completedGifts = gifts.filter { it.status == "COMPLETED" && it.totalCoins > 0L }
      if (completedGifts.isEmpty()) return@combine emptyList()

      val scoreByUser = mutableMapOf<String, Long>()
      completedGifts.forEach { tx ->
        scoreByUser[tx.senderId] = (scoreByUser[tx.senderId] ?: 0L) + tx.totalCoins
        scoreByUser[tx.receiverId] = (scoreByUser[tx.receiverId] ?: 0L) + tx.totalCoins
      }

      scoreByUser.entries
        .mapNotNull { (userId, totalScore) ->
          val u = userMap[userId] ?: return@mapNotNull null
          if (totalScore <= 0L) return@mapNotNull null
          u to totalScore
        }
        .sortedByDescending { it.second }
        .take(3)
        .mapIndexed { idx, (u, score) ->
          RankingItem(
            rank = idx + 1,
            entityId = u.id,
            numericId = u.livoId,
            name = u.nickname,
            avatarUrl = u.avatarUrl,
            score = score,
            level = u.level,
            role = u.role,
            frameId = u.equippedFrameId
          )
        }
    }.flowOn(Dispatchers.IO)
  }

  suspend fun getRankings(
    type: RankingType,
    period: RankingPeriod,
    nowMillis: Long = System.currentTimeMillis()
  ): List<RankingItem> = withContext(Dispatchers.IO) {
    val periodStart = getPeriodStartMillis(period, nowMillis)
    val users = database.userDao().observeAllUsers().firstOrNull() ?: emptyList()
    val activeRooms = database.roomDao().getActiveRoomsSnapshot()
    val allRooms = database.roomDao().getAllRooms()
    val gifts = database.walletDao().getCompletedGiftTransactionsSince(periodStart)
    val logs = database.roomDao().getActivityLogsSince(periodStart)

    if (type == RankingType.CP) {
      return@withContext cp.observeCpRankings(period).first()
    }
    computeRankingsFromSnapshot(
      type = type,
      period = period,
      users = users,
      activeRooms = activeRooms,
      allRooms = allRooms,
      giftTransactions = gifts,
      activityLogs = logs,
      nowMillis = nowMillis
    )
  }

  suspend fun recordProfileVisit(userId: String) = withContext(Dispatchers.IO) {
    val visitor = _currentUser.value ?: return@withContext
    if (userId.isBlank() || visitor.id == userId) return@withContext
    val target = database.userDao().getUserById(userId) ?: return@withContext
    val visitId = "${userId}__${visitor.id}"
    val existing = database.userDao().getProfileVisitById(visitId)
    val isNewUniqueVisitor = existing == null
    val now = System.currentTimeMillis()
    val visit = ProfileVisitEntity(
      id = visitId,
      profileUserId = userId,
      visitorUserId = visitor.id,
      visitorLivoId = visitor.livoId,
      visitorName = visitor.nickname,
      visitorAvatar = visitor.avatarUrl,
      visitedAt = now,
      visitCount = (existing?.visitCount ?: 0) + 1
    )
    database.userDao().upsertProfileVisit(visit)
    if (isNewUniqueVisitor) {
      val updated = target.copy(visitorsCount = target.visitorsCount + 1)
      database.userDao().updateUser(updated)
      cloudSyncEngine.writers.updatePublicSocialCounters(updated)
    }
    cloudSyncEngine.writers.syncProfileVisit(visit, isNewUniqueVisitor = isNewUniqueVisitor)
  }

  // ==========================================================================
  // Direct Messages
  // ==========================================================================
  fun observeConversations(): Flow<List<ConversationEntity>> =
    database.messageDao().observeConversations()

  fun observeMutualFriends(): Flow<List<UserEntity>> =
    currentUser.flatMapLatest { user ->
      if (user == null) flowOf(emptyList())
      else database.userDao().observeMutualFriends(user.id)
    }

  suspend fun isMutualFriend(peerUserId: String): Boolean = withContext(Dispatchers.IO) {
    val me = _currentUser.value ?: return@withContext false
    if (me.id == peerUserId) return@withContext false
    database.userDao().isMutualFriend(me.id, peerUserId) > 0
  }

  fun observePrivateMessages(convId: String): Flow<List<PrivateMessageEntity>> =
    database.messageDao().observePrivateMessages(convId)

  suspend fun sendPrivateMessage(
    peerUserId: String,
    text: String,
    mediaType: String = "TEXT",
    mediaData: String = "",
    durationSec: Int = 0
  ): Result<Unit> = withContext(Dispatchers.IO) {
    val sender = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Please log in first."))
    if (mediaType == "TEXT" && text.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("Message cannot be empty."))
    }
    if ((mediaType == "IMAGE" || mediaType == "VOICE") && mediaData.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("Media payload missing."))
    }

    val peer = database.userDao().getUserById(peerUserId)
      ?: return@withContext Result.failure(IllegalArgumentException("Recipient user not found."))
    val mutual = database.userDao().isMutualFriend(sender.id, peer.id) > 0
    if (!mutual) {
      return@withContext Result.failure(
        IllegalStateException("Only mutual friends (both users following each other) can send messages.")
      )
    }

    val convId = peer.id
    val cleanContent = text.trim()
    val preview = when (mediaType) {
      "IMAGE" -> cleanContent.ifBlank { "📷 Photo" }
      "VOICE" -> "🎤 Voice (${durationSec.coerceAtLeast(1)}s)"
      else -> cleanContent
    }
    val message = PrivateMessageEntity(
      conversationId = convId,
      senderId = sender.id,
      receiverId = peer.id,
      content = cleanContent.ifBlank { preview },
      mediaType = mediaType,
      mediaData = mediaData,
      durationSec = durationSec.coerceAtLeast(0)
    )
    database.messageDao().insertPrivateMessage(message)

    database.messageDao().insertConversation(
      ConversationEntity(
        id = convId,
        peerUserId = peer.id,
        peerLivoId = peer.livoId,
        peerName = peer.nickname,
        peerAvatar = peer.avatarUrl,
        peerRole = peer.role,
        lastMessage = preview,
        lastTimestamp = System.currentTimeMillis(),
        unreadCount = 0
      )
    )
    cloudSyncEngine.writers.sendDirectMessage(sender, peer, message)
  }

  suspend fun sendPrivateImageMessage(
    peerUserId: String,
    imageUri: Uri,
    caption: String = ""
  ): Result<Unit> = withContext(Dispatchers.IO) {
    val encoded = mediaManager.encodeImageWithPreset(imageUri, com.example.data.media.LivoImagePreset.CHAT_IMAGE)
      .getOrElse { return@withContext Result.failure(it) }
    sendPrivateMessage(
      peerUserId = peerUserId,
      text = caption.ifBlank { "📷 Photo" },
      mediaType = "IMAGE",
      mediaData = encoded.dataUri,
      durationSec = 0
    )
  }

  suspend fun sendPrivateVoiceMessage(
    peerUserId: String,
    audioFile: java.io.File,
    durationSec: Int
  ): Result<Unit> = withContext(Dispatchers.IO) {
    val encoded = com.example.data.media.LivoImageProcessor.encodeAudioFileToBase64(audioFile)
      .getOrElse { return@withContext Result.failure(it) }
    sendPrivateMessage(
      peerUserId = peerUserId,
      text = "🎤 Voice (${durationSec.coerceAtLeast(1)}s)",
      mediaType = "VOICE",
      mediaData = encoded,
      durationSec = durationSec.coerceAtLeast(1)
    )
  }

  suspend fun markConversationRead(convId: String) = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext
    database.messageDao().markMessagesAsRead(convId, user.id)
    database.messageDao().clearUnreadCount(convId)
  }

  // ==========================================================================
  // Notifications
  // ==========================================================================
  fun observeNotifications(userId: String): Flow<List<NotificationEntity>> =
    database.socialDao().observeNotifications(userId)

  fun observeUnreadNotificationsCount(userId: String): Flow<Int> =
    database.socialDao().observeUnreadNotificationsCount(userId)

  suspend fun markNotificationsRead(userId: String) = withContext(Dispatchers.IO) {
    database.socialDao().markAllNotificationsAsRead(userId)
    cloudSyncEngine.writers.markAllNotificationsRead(userId)
  }

  // ==========================================================================
  // Backpack & Frames
  // ==========================================================================
  fun observeUserInventory(userId: String): Flow<List<UserInventoryEntity>> =
    database.socialDao().observeInventory(userId)

  suspend fun equipFrame(frameId: String) = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext
    val isUnequip = frameId.isBlank() || frameId == "frame_none"
    val currentInv = database.socialDao().observeInventory(user.id).firstOrNull().orEmpty()
    database.socialDao().unequipAllFrames(user.id)
    database.growthAndBannerDao().unequipVipCategory(user.id, "VIP_FRAME")
    database.platformUpgradeDao().unequipDecorationType(user.id, "FRAME")
    database.platformUpgradeDao().unequipDecorationType(user.id, "AVATAR_DECORATION")
    if (!isUnequip) {
      if (frameId.startsWith("vip_frame_")) {
        database.growthAndBannerDao().equipVipItem(user.id, frameId)
      } else {
        database.socialDao().equipFrame(user.id, frameId)
        val dec = database.platformUpgradeDao().getUserDecoration(user.id, "FRAME", frameId)
          ?: database.platformUpgradeDao().getUserDecoration(user.id, "AVATAR_DECORATION", frameId)
        if (dec != null) {
          database.platformUpgradeDao().upsertUserDecoration(dec.copy(isEquipped = true))
        }
      }
    }
    val resolvedFrameUrl = if (isUnequip) {
      ""
    } else {
      database.platformUpgradeDao().getFrameById(frameId)?.mediaUrl.orEmpty()
    }
    val updated = user.copy(
      equippedFrameId = if (isUnequip) null else frameId,
      activeFrameUrl = resolvedFrameUrl
    )
    database.userDao().updateUser(updated)
    _currentUser.value = updated
    cloudSyncEngine.writers.updateUserProfiles(updated)
    currentInv.forEach { item ->
      cloudSyncEngine.writers.syncInventoryItem(item.copy(isEquipped = !isUnequip && item.itemId == frameId))
    }
  }

  // ==========================================================================
  // Agencies
  // ==========================================================================
  fun observeAgencies(): Flow<List<AgencyEntity>> = database.socialDao().observeAgencies()

  suspend fun joinAgency(agencyCode: String): Result<String> = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val agency = database.socialDao().getAgencyByCode(agencyCode.trim().uppercase())
      ?: return@withContext Result.failure(IllegalArgumentException("Agency code not found"))

    val existing = database.socialDao().getUserAgencyMembership(user.id)
    if (existing != null) {
      return@withContext Result.failure(IllegalStateException("Already in an agency (${existing.agencyId})"))
    }

    database.socialDao().insertAgencyMember(
      AgencyMemberEntity(
        agencyId = agency.id,
        userId = user.id,
        userLivoId = user.livoId,
        userName = user.nickname,
        userAvatar = user.avatarUrl,
        roleInAgency = "Host"
      )
    )

    // Increment agency totalMembers
    val updatedAgency = agency.copy(totalMembers = agency.totalMembers + 1)
    database.socialDao().updateAgency(updatedAgency)
    cloudSyncEngine.writers.syncAgency(updatedAgency)

    // Upgrade user role to HOST if normal user
    if (user.role == UserRole.USER) {
      val upgraded = user.copy(role = UserRole.HOST)
      database.userDao().updateUser(upgraded)
      _currentUser.value = upgraded
      cloudSyncEngine.writers.updateUserProfiles(upgraded)
    }

    Result.success("Successfully joined agency ${agency.name}")
  }

  // ==========================================================================
  // Reports & Moderation
  // ==========================================================================
  suspend fun report(targetType: String, targetId: String, targetName: String, reason: String, details: String) =
    withContext(Dispatchers.IO) {
      val user = _currentUser.value ?: return@withContext
      database.socialDao().insertReport(
        ReportEntity(
          reporterId = user.id,
          reporterName = user.nickname,
          targetType = targetType,
          targetId = targetId,
          targetName = targetName,
          reason = reason,
          details = details
        )
      )
    }

  suspend fun blockUser(targetUserId: String, targetName: String) = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext
    database.socialDao().insertBlock(
      BlockEntity(
        userId = user.id,
        blockedUserId = targetUserId,
        blockedUserName = targetName
      )
    )
  }

  // ==========================================================================
  // Admin & Operations
  // ==========================================================================
  fun observeReports(): Flow<List<ReportEntity>> = database.socialDao().observeReports()
  fun observeAuditLogs(): Flow<List<AuditLogEntity>> = database.socialDao().observeAuditLogs()

  suspend fun adminAssignRole(targetUserId: String, newRole: UserRole): Result<String> = withContext(Dispatchers.IO) {
    val actor = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (actor.role.levelPriority < UserRole.SUPER_ADMIN.levelPriority) {
      return@withContext Result.failure(IllegalStateException("Unauthorized. Requires Super Admin privilege."))
    }

    val target = database.userDao().getUserById(targetUserId)
      ?: return@withContext Result.failure(IllegalArgumentException("User not found"))

    val updatedTarget = target.copy(role = newRole)
    database.userDao().updateUser(updatedTarget)
    cloudSyncEngine.writers.updateUserProfiles(updatedTarget)

    database.socialDao().insertAuditLog(
      AuditLogEntity(
        actorId = actor.id,
        actorName = actor.nickname,
        action = "ASSIGN_ROLE",
        targetType = "USER",
        targetId = target.id,
        details = "Assigned role ${newRole.displayName} to ${target.nickname} (ID: ${target.livoId})"
      )
    )
    Result.success("Role updated to ${newRole.displayName}")
  }

  suspend fun adminGrantCoins(targetUserId: String, coinsToAdd: Long, reason: String): Result<String> = withContext(Dispatchers.IO) {
    val actor = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (actor.role.levelPriority < UserRole.SUPER_ADMIN.levelPriority) {
      return@withContext Result.failure(IllegalStateException("Unauthorized. Requires Super Admin privilege."))
    }

    val targetWallet = database.walletDao().getWallet(targetUserId)
      ?: return@withContext Result.failure(IllegalArgumentException("Wallet not found"))

    val newBalance = targetWallet.balance + coinsToAdd
    val txId = "TX-ADM-${UUID.randomUUID().toString().take(12)}"

    val coinTx = CoinTransactionEntity(
      transactionId = txId,
      userId = targetUserId,
      amount = coinsToAdd,
      balanceBefore = targetWallet.balance,
      balanceAfter = newBalance,
      type = "ADMIN_ADJUST",
      description = "Admin Grant by ${actor.nickname}: $reason"
    )
    database.walletDao().insertTransaction(coinTx)
    val updatedWallet = targetWallet.copy(balance = newBalance, updatedAt = System.currentTimeMillis())
    database.walletDao().insertOrUpdateWallet(updatedWallet)

    database.socialDao().insertAuditLog(
      AuditLogEntity(
        actorId = actor.id,
        actorName = actor.nickname,
        action = "GRANT_COINS",
        targetType = "USER",
        targetId = targetUserId,
        details = "Granted $coinsToAdd coins. Reason: $reason"
      )
    )
    cloudSyncEngine.writers.syncWallet(updatedWallet, asAdminAction = true)
    cloudSyncEngine.writers.syncCoinTransaction(coinTx, asAdminAction = true)
    Result.success("Granted $coinsToAdd coins successfully")
  }

  // ==========================================================================
  // Real Statistics, User Room & Real Follows
  // ==========================================================================
  fun observeFollowingCount(userId: String): Flow<Int> =
    database.userDao().observeFollowingCount(userId)

  fun observeFollowersCount(userId: String): Flow<Int> =
    database.userDao().observeFollowersCount(userId)

  fun observeProfileVisits(profileUserId: String): Flow<List<ProfileVisitEntity>> =
    database.userDao().observeProfileVisits(profileUserId)

  fun observeUniqueVisitorsCount(profileUserId: String): Flow<Int> =
    database.userDao().observeUniqueVisitorsCount(profileUserId)

  suspend fun getFollowersPaged(userId: String, limit: Int = 25, offset: Int = 0): List<UserEntity> =
    withContext(Dispatchers.IO) {
      database.userDao().getFollowersPaged(userId, limit, offset)
    }

  suspend fun getFollowingPaged(userId: String, limit: Int = 25, offset: Int = 0): List<UserEntity> =
    withContext(Dispatchers.IO) {
      database.userDao().getFollowingPaged(userId, limit, offset)
    }

  suspend fun getProfileVisitsPaged(profileUserId: String, limit: Int = 25, offset: Int = 0): List<ProfileVisitEntity> =
    withContext(Dispatchers.IO) {
      database.userDao().getProfileVisitsPaged(profileUserId, limit, offset)
    }

  fun observeUserRoom(userId: String): Flow<RoomEntity?> =
    database.roomDao().observeRoomByOwnerId(userId)

  suspend fun getUserRoom(userId: String): RoomEntity? = withContext(Dispatchers.IO) {
    database.roomDao().getRoomByOwnerId(userId)
  }

  suspend fun getUserAgencyMembership(userId: String): AgencyMemberEntity? = withContext(Dispatchers.IO) {
    database.socialDao().getUserAgencyMembership(userId)
  }

  // ==========================================================================
  // Store Purchases & Inventory
  // ==========================================================================
  suspend fun purchaseStoreItem(itemId: String, itemName: String, price: Long): Result<String> = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val wallet = database.walletDao().getWallet(user.id) ?: return@withContext Result.failure(IllegalStateException("Wallet not initialized"))

    if (wallet.balance < price) {
      return@withContext Result.failure(IllegalStateException("Insufficient coins. Balance: ${wallet.balance}, required: $price"))
    }

    val newBalance = wallet.balance - price
    val updatedWallet = wallet.copy(balance = newBalance, totalSpent = wallet.totalSpent + price, updatedAt = System.currentTimeMillis())
    database.walletDao().insertOrUpdateWallet(updatedWallet)

    val buyTx = CoinTransactionEntity(
      transactionId = "TX-BUY-${UUID.randomUUID().toString().take(10)}",
      userId = user.id,
      amount = -price,
      balanceBefore = wallet.balance,
      balanceAfter = newBalance,
      type = "PURCHASE",
      description = "Purchased $itemName"
    )
    database.walletDao().insertTransaction(buyTx)

    val invItem = UserInventoryEntity(
      userId = user.id,
      itemId = itemId,
      itemName = itemName,
      itemType = "AVATAR_FRAME",
      isEquipped = true
    )
    database.socialDao().insertInventoryItem(invItem)

    // Equip frame immediately
    database.socialDao().unequipAllFrames(user.id)
    database.socialDao().equipFrame(user.id, itemId)
    val updatedUser = user.copy(equippedFrameId = itemId)
    database.userDao().updateUser(updatedUser)
    _currentUser.value = updatedUser

    cloudSyncEngine.writers.syncWallet(updatedWallet)
    cloudSyncEngine.writers.syncCoinTransaction(buyTx)
    cloudSyncEngine.writers.syncInventoryItem(invItem)
    cloudSyncEngine.writers.updateUserProfiles(updatedUser)

    coinEconomy.recordStorePurchaseAndProfit(
      sourceTxId = buyTx.transactionId,
      user = updatedUser,
      itemId = itemId,
      itemName = itemName,
      rawItemType = "FRAME",
      durationDays = -1,
      configuredPriceCoins = price,
      isPaidPurchase = price > 0L,
      timestamp = updatedWallet.updatedAt
    )

    Result.success("Purchased and equipped $itemName!")
  }

  // ==========================================================================
  // User Feedback
  // ==========================================================================
  suspend fun submitFeedback(category: String, message: String): Result<String> = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    database.socialDao().insertReport(
      ReportEntity(
        reporterId = user.id,
        reporterName = user.nickname,
        targetType = "FEEDBACK",
        targetId = "PLATFORM",
        targetName = "MILO Platform",
        reason = category,
        details = message.trim()
      )
    )
    Result.success("Feedback submitted successfully. Thank you!")
  }

  // ==========================================================================
  // CP Partner Relationship Management
  // ==========================================================================
  private val cpPrefs = context.getSharedPreferences("livo_cp_prefs", Context.MODE_PRIVATE)

  fun getCpPartner(userId: String): CpPartnerInfo? {
    val partnerId = cpPrefs.getString("cp_${userId}_id", null) ?: return null
    val partnerName = cpPrefs.getString("cp_${userId}_name", "") ?: ""
    val partnerAvatar = cpPrefs.getString("cp_${userId}_avatar", "") ?: ""
    val partnerLivoId = cpPrefs.getLong("cp_${userId}_livoid", 0L)
    val relationType = cpPrefs.getString("cp_${userId}_type", "Sweet CP 💕") ?: "Sweet CP 💕"
    val affinity = cpPrefs.getLong("cp_${userId}_affinity", 520L)
    return CpPartnerInfo(
      partnerId = partnerId,
      partnerName = partnerName,
      partnerAvatar = partnerAvatar,
      partnerLivoId = partnerLivoId,
      relationshipType = relationType,
      affinityScore = affinity
    )
  }

  fun bindCpPartner(partner: UserEntity, relationType: String): Result<String> {
    val user = _currentUser.value ?: return Result.failure(IllegalStateException("Not logged in"))
    cpPrefs.edit()
      .putString("cp_${user.id}_id", partner.id)
      .putString("cp_${user.id}_name", partner.nickname)
      .putString("cp_${user.id}_avatar", partner.avatarUrl)
      .putLong("cp_${user.id}_livoid", partner.livoId)
      .putString("cp_${user.id}_type", relationType)
      .putLong("cp_${user.id}_affinity", 520L)
      .apply()
    return Result.success("Bound $relationType with ${partner.nickname}!")
  }

  fun unbindCpPartner(): Result<String> {
    val user = _currentUser.value ?: return Result.failure(IllegalStateException("Not logged in"))
    cpPrefs.edit()
      .remove("cp_${user.id}_id")
      .remove("cp_${user.id}_name")
      .remove("cp_${user.id}_avatar")
      .remove("cp_${user.id}_livoid")
      .remove("cp_${user.id}_type")
      .remove("cp_${user.id}_affinity")
      .apply()
    return Result.success("CP relationship disbanded.")
  }

  // ==========================================================================
  // 14. Owner Control Panel, Official Distribution & Dynamic Panel Builder
  // ==========================================================================

  fun observeAllPanelConfigs(): Flow<List<PanelConfigEntity>> =
    database.panelDao().observePanelConfigs()

  fun observeAllPanelTemplates(): Flow<List<PanelTemplateEntity>> =
    database.panelDao().observeTemplates()

  fun observeAllPanelAssignments(): Flow<List<UserPanelAssignmentEntity>> =
    database.panelDao().observeAllAssignments()

  fun observeUserActiveAssignments(userId: String): Flow<List<UserPanelAssignmentEntity>> =
    database.panelDao().observeActiveAssignmentsForUser(userId)

  fun observeCurrencySettings(): Flow<SystemCurrencySettingsEntity?> =
    database.panelDao().observeCurrencySettings()

  suspend fun getCurrencySettings(): SystemCurrencySettingsEntity = withContext(Dispatchers.IO) {
    database.panelDao().getCurrencySettings() ?: SystemCurrencySettingsEntity()
  }

  suspend fun updateCurrencySettings(
    referenceRate: Long,
    exchangeFeePercent: Int,
    outputCoins: Int,
    minExchange: Long,
    resellerDiscount: Int,
    minWithdrawalDiamonds: Long = 500000L,
    diamondsPerUsdWithdrawal: Long = 500000L,
    isWithdrawalEnabled: Boolean = true
  ): Result<String> = withContext(Dispatchers.IO) {
    val actor = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (actor.role != UserRole.OFFICIAL && actor.role != UserRole.SUPER_ADMIN) {
      return@withContext Result.failure(IllegalStateException("Unauthorized. Owner privilege required."))
    }

    val updated = SystemCurrencySettingsEntity(
      referenceRateCoinsPerUsd = referenceRate,
      diamondExchangeFeePercent = exchangeFeePercent,
      exchangeOutputCoinsPer100Diamonds = outputCoins,
      minExchangeDiamonds = minExchange,
      resellerDiscountPercent = resellerDiscount,
      minWithdrawalDiamonds = minWithdrawalDiamonds,
      diamondsPerUsdWithdrawal = diamondsPerUsdWithdrawal,
      isWithdrawalEnabled = isWithdrawalEnabled,
      updatedAt = System.currentTimeMillis()
    )
    database.panelDao().insertCurrencySettings(updated)

    database.socialDao().insertAuditLog(
      AuditLogEntity(
        actorId = actor.id,
        actorName = actor.nickname,
        action = "UPDATE_CURRENCY_SETTINGS",
        targetType = "SYSTEM",
        targetId = "global_currency_settings",
        details = "Rate: 1 USD = $referenceRate Coins, Diamond fee: $exchangeFeePercent%, Output: $outputCoins Coins/100 Diamonds"
      )
    )
    Result.success("Virtual currency parameters updated successfully")
  }

  suspend fun savePanelConfig(
    panelType: String,
    displayName: String,
    modules: List<PanelModuleConfig>,
    isPublished: Boolean
  ): Result<String> = withContext(Dispatchers.IO) {
    val actor = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (actor.role != UserRole.OFFICIAL && actor.role != UserRole.SUPER_ADMIN) {
      return@withContext Result.failure(IllegalStateException("Unauthorized. Owner privilege required."))
    }

    val current = database.panelDao().getPanelConfigByType(panelType)
    val nextVersion = (current?.version ?: 0) + 1
    val modulesJson = org.json.JSONArray().apply {
      modules.forEach { mod ->
        val obj = org.json.JSONObject().apply {
          put("moduleId", mod.moduleId)
          put("moduleName", mod.moduleName)
          put("isEnabled", mod.isEnabled)
          put("accessScope", mod.accessScope)
          put("maxLimit", mod.maxLimit)
          val actArray = org.json.JSONArray()
          mod.allowedActions.forEach { actArray.put(it) }
          put("allowedActions", actArray)
        }
        put(obj)
      }
    }.toString()

    val entity = PanelConfigEntity(
      id = panelType,
      panelType = panelType,
      displayName = displayName,
      isEnabled = true,
      modulesJson = modulesJson,
      isPublished = isPublished,
      version = nextVersion,
      lastUpdatedBy = actor.nickname,
      lastUpdatedAt = System.currentTimeMillis()
    )
    database.panelDao().insertPanelConfig(entity)
    val syncResult = cloudSyncEngine.writers.syncPanelConfig(entity)
    if (syncResult.isFailure) {
      val errMsg = syncResult.exceptionOrNull()?.message ?: "Firestore sync failed"
      return@withContext Result.failure(IllegalStateException("Saved locally but failed to sync to cloud: $errMsg"))
    }

    database.socialDao().insertAuditLog(
      AuditLogEntity(
        actorId = actor.id,
        actorName = actor.nickname,
        action = if (isPublished) "PUBLISH_PANEL_CONFIG" else "SAVE_DRAFT_PANEL_CONFIG",
        targetType = "PANEL_CONFIG",
        targetId = panelType,
        details = "${if (isPublished) "Published" else "Saved Draft"} config for $displayName (v$nextVersion) with ${modules.size} modules"
      )
    )

    Result.success(if (isPublished) "Published configuration for $displayName" else "Draft saved for $displayName")
  }

  suspend fun savePanelTemplate(
    templateName: String,
    panelType: String,
    description: String,
    modules: List<PanelModuleConfig>
  ): Result<String> = withContext(Dispatchers.IO) {
    val actor = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val modulesJson = org.json.JSONArray().apply {
      modules.forEach { mod ->
        val obj = org.json.JSONObject().apply {
          put("moduleId", mod.moduleId)
          put("moduleName", mod.moduleName)
          put("isEnabled", mod.isEnabled)
          put("accessScope", mod.accessScope)
          put("maxLimit", mod.maxLimit)
          val actArray = org.json.JSONArray()
          mod.allowedActions.forEach { actArray.put(it) }
          put("allowedActions", actArray)
        }
        put(obj)
      }
    }.toString()

    val template = PanelTemplateEntity(
      id = "tmpl_${UUID.randomUUID().toString().take(8)}",
      templateName = templateName.trim(),
      panelType = panelType,
      description = description.trim(),
      modulesJson = modulesJson
    )
    database.panelDao().insertTemplate(template)
    Result.success("Template '$templateName' created successfully")
  }

  suspend fun deletePanelTemplate(templateId: String): Result<String> = withContext(Dispatchers.IO) {
    database.panelDao().deleteTemplate(templateId)
    Result.success("Template removed")
  }

  suspend fun assignOfficialPanel(
    targetUserId: String,
    panelType: String,
    roleToAssign: UserRole,
    durationDays: Int, // -1 for permanent, 1, 7, 15, 30, 90
    permittedFeaturesJson: String,
    coinLimit: Long = 0L,
    internalNotes: String = ""
  ): Result<String> = withContext(Dispatchers.IO) {
    val actor = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (actor.role != UserRole.OFFICIAL && actor.role != UserRole.SUPER_ADMIN) {
      return@withContext Result.failure(IllegalStateException("Unauthorized. Only Owner/Official can distribute panels."))
    }

    val targetUser = database.userDao().getUserById(targetUserId)
      ?: return@withContext Result.failure(IllegalArgumentException("Target user not found."))

    // Protect Owner from privilege downgrade
    if (targetUser.role == UserRole.OFFICIAL && actor.id != targetUser.id) {
      return@withContext Result.failure(IllegalStateException("Cannot modify or override Owner account permissions."))
    }

    // Enforce strict 30-day maximum duration for non-Official actors
    val validatedDays = PanelDurationPolicy.validateDuration(actor, durationDays = durationDays)
      .getOrElse { return@withContext Result.failure(it) }

    val now = System.currentTimeMillis()
    val expiresAt = PanelDurationPolicy.computeExpiryMillis(now, validatedDays)

    // Existing assignment check
    val existing = database.panelDao().getAssignment(targetUserId, panelType)
    if (existing != null && PanelDurationPolicy.isRestrictedSender(actor)) {
      if (existing.status == "ACTIVE" && (existing.expiresAt <= 0L || expiresAt > existing.expiresAt)) {
        return@withContext Result.failure(
          SecurityException("Restricted role policy: Cannot extend an active panel assignment to a longer duration.")
        )
      }
    }
    val assignmentId = existing?.id ?: UUID.randomUUID().toString()

    val assignment = UserPanelAssignmentEntity(
      id = assignmentId,
      userId = targetUser.id,
      userLivoId = targetUser.livoId,
      userName = targetUser.nickname,
      userAvatar = targetUser.avatarUrl,
      panelType = panelType,
      roleName = roleToAssign.displayName,
      durationDays = durationDays,
      expiresAt = expiresAt,
      customPermissionsJson = permittedFeaturesJson,
      coinInventoryLimit = coinLimit,
      notes = internalNotes.trim(),
      status = "ACTIVE",
      assignedBy = actor.nickname,
      assignedAt = now
    )
    database.panelDao().insertAssignment(assignment)

    // Update target user's role if new role has higher or appropriate priority
    if (roleToAssign.levelPriority > targetUser.role.levelPriority || targetUser.role == UserRole.USER) {
      database.userDao().updateUser(targetUser.copy(role = roleToAssign))
    }

    // Send notification
    database.socialDao().insertNotification(
      NotificationEntity(
        userId = targetUser.id,
        title = "Official Panel Granted",
        content = "You have been assigned the $panelType (${roleToAssign.displayName}). Duration: ${if (durationDays > 0) "$durationDays days" else "Permanent"}.",
        type = "ADMIN"
      )
    )

    // Audit log
    database.socialDao().insertAuditLog(
      AuditLogEntity(
        actorId = actor.id,
        actorName = actor.nickname,
        action = "ASSIGN_OFFICIAL_PANEL",
        targetType = "USER",
        targetId = targetUser.id,
        details = "Assigned $panelType to ${targetUser.nickname} (MILO ID: ${targetUser.livoId}). Duration: ${if (durationDays > 0) "$durationDays days" else "Permanent"}. Notes: $internalNotes"
      )
    )

    Result.success("Assigned $panelType to ${targetUser.nickname} successfully!")
  }

  suspend fun updateAssignmentStatus(
    assignmentId: String,
    newStatus: String // ACTIVE, SUSPENDED, REVOKED
  ): Result<String> = withContext(Dispatchers.IO) {
    val actor = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (actor.role != UserRole.OFFICIAL && actor.role != UserRole.SUPER_ADMIN) {
      return@withContext Result.failure(IllegalStateException("Unauthorized."))
    }

    val assignment = database.panelDao().getAssignmentById(assignmentId)
      ?: return@withContext Result.failure(IllegalArgumentException("Assignment record not found"))

    database.panelDao().updateAssignmentStatus(assignmentId, newStatus)

    // If revoked, adjust user role if needed
    if (newStatus == "REVOKED") {
      val user = database.userDao().getUserById(assignment.userId)
      if (user != null && user.role.displayName == assignment.roleName && user.role != UserRole.OFFICIAL) {
        database.userDao().updateUser(user.copy(role = UserRole.USER))
      }
    }

    database.socialDao().insertAuditLog(
      AuditLogEntity(
        actorId = actor.id,
        actorName = actor.nickname,
        action = "UPDATE_ASSIGNMENT_STATUS",
        targetType = "PANEL_ASSIGNMENT",
        targetId = assignmentId,
        details = "Changed status of ${assignment.panelType} for ${assignment.userName} to $newStatus"
      )
    )
    Result.success("Assignment status updated to $newStatus")
  }

  suspend fun extendAssignmentDuration(
    assignmentId: String,
    additionalDays: Int
  ): Result<String> = withContext(Dispatchers.IO) {
    val actor = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val assignment = database.panelDao().getAssignmentById(assignmentId)
      ?: return@withContext Result.failure(IllegalArgumentException("Assignment not found"))

    val baseTime = if (assignment.expiresAt > System.currentTimeMillis()) assignment.expiresAt else System.currentTimeMillis()
    val newExpiry = baseTime + (additionalDays.toLong() * 86400000L)
    val newTotalDays = if (assignment.durationDays > 0) assignment.durationDays + additionalDays else additionalDays

    val updated = assignment.copy(
      durationDays = newTotalDays,
      expiresAt = newExpiry,
      status = "ACTIVE"
    )
    database.panelDao().insertAssignment(updated)

    database.socialDao().insertAuditLog(
      AuditLogEntity(
        actorId = actor.id,
        actorName = actor.nickname,
        action = "EXTEND_PANEL_DURATION",
        targetType = "PANEL_ASSIGNMENT",
        targetId = assignmentId,
        details = "Extended ${assignment.panelType} for ${assignment.userName} by $additionalDays days"
      )
    )
    Result.success("Extended access by $additionalDays days")
  }

  suspend fun removeAssignment(assignmentId: String): Result<String> = withContext(Dispatchers.IO) {
    val actor = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val assignment = database.panelDao().getAssignmentById(assignmentId)
      ?: return@withContext Result.failure(IllegalArgumentException("Assignment not found"))

    database.panelDao().deleteAssignment(assignmentId)

    val user = database.userDao().getUserById(assignment.userId)
    if (user != null && user.role.displayName == assignment.roleName && user.role != UserRole.OFFICIAL) {
      database.userDao().updateUser(user.copy(role = UserRole.USER))
    }

    database.socialDao().insertAuditLog(
      AuditLogEntity(
        actorId = actor.id,
        actorName = actor.nickname,
        action = "REMOVE_PANEL_ASSIGNMENT",
        targetType = "PANEL_ASSIGNMENT",
        targetId = assignmentId,
        details = "Revoked and removed ${assignment.panelType} from ${assignment.userName}"
      )
    )
    Result.success("Panel revoked and removed")
  }

  // ==========================================================================
  // Initial Catalog Seeding (Production-quality bootstrap)
  // ==========================================================================
  private suspend fun seedInitialDataIfNeeded() {
    // 1. Seed Official Owner Account (Shahroz / Livo Official Owner) if not already registered
    val existingAdmin = database.userDao().getUserByEmail("shahrozmaher01@gmail.com")
    val adminId = existingAdmin?.id ?: UUID.randomUUID().toString()
    val ownerUser = if (existingAdmin == null) {
      val created = UserEntity(
        id = adminId,
        livoId = 10001001L,
        email = "shahrozmaher01@gmail.com",
        nickname = "Shahroz Maher",
        avatarUrl = "https://images.unsplash.com/photo-1535713875002-d1d0cf377fde?w=200",
        bio = "Founder & Official Owner of MILO Enterprise Voice Platform.",
        role = UserRole.OFFICIAL,
        level = 1,
        experiencePoints = 0L,
        wealthScore = 0L,
        charmScore = 0L,
        followersCount = 0,
        followingCount = 0,
        visitorsCount = 0,
        equippedFrameId = "frame_super_admin",
        isVerified = true
      )
      database.userDao().insertUser(created)
      syncWalletForUser(adminId)

      database.socialDao().insertInventoryItem(
        UserInventoryEntity(
          userId = adminId,
          itemId = "frame_super_admin",
          itemName = "Super Admin Elite",
          itemType = "AVATAR_FRAME",
          isEquipped = true
        )
      )

      database.socialDao().insertNotification(
        NotificationEntity(
          userId = adminId,
          title = "Welcome to MILO Enterprise",
          content = "Your 12-level management system is configured with RBAC security and real SQL ledger.",
          type = "SYSTEM"
        )
      )
      created
    } else if (existingAdmin.role != UserRole.OFFICIAL || !existingAdmin.isVerified) {
      val upgraded = existingAdmin.copy(role = UserRole.OFFICIAL, isVerified = true)
      database.userDao().updateUser(upgraded)
      upgraded
    } else {
      existingAdmin
    }
    enterprise.ensureOwnerPanelBootstrapped(ownerUser)
    if (database.panelDao().getSystemSettings() == null) {
      database.panelDao().upsertSystemSettings(SystemSettingsEntity())
    }

    // 2. Seed System Currency Settings (1 USD = 400,000 Coins, 30% diamond fee, 70 Coins/100 Diamonds)
    if (database.panelDao().getCurrencySettings() == null) {
      database.panelDao().insertCurrencySettings(
        SystemCurrencySettingsEntity(
          id = "global_currency_settings",
          referenceRateCoinsPerUsd = 400000L,
          diamondExchangeFeePercent = 30,
          exchangeOutputCoinsPer100Diamonds = 70,
          minExchangeDiamonds = 1L,
          maxDailyExchangeDiamonds = 10000000L,
          resellerDiscountPercent = 5,
          updatedAt = System.currentTimeMillis()
        )
      )
    }

    // 3. Seed Default Panel Configurations for All 12 Hierarchy Panels
    val defaultModules = listOf(
      "dashboard" to "Dashboard",
      "users" to "User Management",
      "rooms" to "Room Management",
      "agencies" to "Agency Management",
      "hosting" to "Hosting Management",
      "gifts" to "Gift Management",
      "coin_reports" to "Coin & Diamond Reports",
      "frames" to "Frame Management",
      "rankings" to "Ranking Management",
      "notifications" to "Notifications",
      "support" to "Support & Reports",
      "audit_logs" to "Audit Logs"
    )

    PanelType.values().forEach { pType ->
      val modules = defaultModules.map { (id, name) ->
        val isFin = id.contains("coin")
        val scope = when (pType) {
          PanelType.OFFICIAL, PanelType.SUPER_ADMIN, PanelType.ADMIN_LEADER -> "GLOBAL"
          PanelType.ASSISTANT_OFFICIAL, PanelType.MANAGER, PanelType.ADMIN, PanelType.BD, PanelType.BD_LEADER -> "ASSIGNED_ONLY"
          PanelType.AGENCY, PanelType.AGENCY_LEADER, PanelType.HOSTING -> "SELF_ONLY"
          PanelType.COIN_RESELLER, PanelType.SUPER_COIN_RESELLER -> "ASSIGNED_ONLY"
        }
        val actions = if (pType == PanelType.OFFICIAL) {
          listOf("VIEW", "CREATE", "EDIT", "DELETE", "APPROVE", "ASSIGN", "EXPORT", "MANAGE_PERMISSIONS")
        } else if (pType == PanelType.MANAGER || pType == PanelType.SUPER_ADMIN) {
          listOf("VIEW", "CREATE", "EDIT", "APPROVE", "ASSIGN", "EXPORT")
        } else {
          listOf("VIEW", "CREATE", "EDIT")
        }
        PanelModuleConfig(
          moduleId = id,
          moduleName = name,
          isEnabled = if (isFin && (pType == PanelType.HOSTING || pType == PanelType.AGENCY)) false else true,
          allowedActions = actions,
          accessScope = scope
        )
      }

      val json = org.json.JSONArray().apply {
        modules.forEach { mod ->
          val obj = org.json.JSONObject().apply {
            put("moduleId", mod.moduleId)
            put("moduleName", mod.moduleName)
            put("isEnabled", mod.isEnabled)
            put("accessScope", mod.accessScope)
            put("maxLimit", mod.maxLimit)
            val actArray = org.json.JSONArray()
            mod.allowedActions.forEach { actArray.put(it) }
            put("allowedActions", actArray)
          }
          put(obj)
        }
      }.toString()

      database.panelDao().insertPanelConfig(
        PanelConfigEntity(
          id = pType.name,
          panelType = pType.name,
          displayName = pType.displayName,
          isEnabled = true,
          modulesJson = json,
          isPublished = true,
          version = 1,
          lastUpdatedBy = "System",
          lastUpdatedAt = System.currentTimeMillis()
        )
      )
    }

    // 8. Seed Predefined Templates
    val templates = listOf(
      Triple("Official Basic", PanelType.OFFICIAL.name, "Standard official administration suite"),
      Triple("Official Full", PanelType.OFFICIAL.name, "Unrestricted official panel with all permissions"),
      Triple("Manager Standard", PanelType.MANAGER.name, "Standard manager controls for assigned users & rooms"),
      Triple("Manager Custom", PanelType.MANAGER.name, "Flexible team manager profile with custom limits"),
      Triple("Super Admin Restricted", PanelType.SUPER_ADMIN.name, "Super admin with protected owner controls enabled"),
      Triple("BD Standard", PanelType.BD.name, "Business developer panel with agency assignment oversight"),
      Triple("Agency Standard", PanelType.AGENCY.name, "Agency leader controls for hosts and diamond activity"),
      Triple("Hosting Standard", PanelType.HOSTING.name, "Host performance, room scheduling and achievements"),
      Triple("Coin Reseller Standard", PanelType.COIN_RESELLER.name, "Coin reseller inventory and customer receipt delivery"),
      Triple("Super Coin Reseller Standard", PanelType.SUPER_COIN_RESELLER.name, "High-capacity reseller with downstream inventory allocation")
    )

    templates.forEach { (name, type, desc) ->
      database.panelDao().insertTemplate(
        PanelTemplateEntity(
          id = "tmpl_${name.lowercase().replace(" ", "_")}",
          templateName = name,
          panelType = type,
          description = desc,
          modulesJson = "[]"
        )
      )
    }

    // 8. Seed Default Recharge Packages ($1 = 400,000 Coins)
    database.walletDao().insertRechargePackages(
      listOf(
        RechargePackageEntity("pkg_1", 1.00, 400000, 0, isPopular = true, sortOrder = 1),
        RechargePackageEntity("pkg_2", 2.00, 800000, 0, sortOrder = 2),
        RechargePackageEntity("pkg_3", 5.00, 2000000, 0, sortOrder = 3),
        RechargePackageEntity("pkg_4", 10.00, 4000000, 0, sortOrder = 4),
        RechargePackageEntity("pkg_5", 25.00, 10000000, 0, sortOrder = 5),
        RechargePackageEntity("pkg_6", 50.00, 20000000, 0, sortOrder = 6),
        RechargePackageEntity("pkg_7", 100.00, 40000000, 0, sortOrder = 7)
      )
    )
  }


  // ==========================================================================
  // 13. Reels, Stories, Likes, Comments & Cloud Media Upload System
  // ==========================================================================
  private val _savedReelIds = MutableStateFlow<Set<String>>(emptySet())
  private val _viewedStoryIds = MutableStateFlow<Set<String>>(emptySet())

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  fun observeLikedReelIds(): Flow<Set<String>> = _currentUser.flatMapLatest { user ->
    if (user == null) flowOf(emptySet())
    else database.mediaStoriesDao().observeUserReelLikes(user.id).map { list -> list.map { it.reelId }.toSet() }
  }

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  fun observeLikedStoryIds(): Flow<Set<String>> = _currentUser.flatMapLatest { user ->
    if (user == null) flowOf(emptySet())
    else database.mediaStoriesDao().observeUserStoryLikes(user.id).map { list -> list.map { it.storyId }.toSet() }
  }

  val reels: StateFlow<List<ReelEntity>> = combine(
    database.mediaStoriesDao().observeReels(),
    _currentUser,
    observeLikedReelIds(),
    _savedReelIds
  ) { dbReels, user, liked, saved ->
    dbReels
      .filter { it.privacy == "PUBLIC" || it.creatorId == user?.id }
      .map { r -> r.copy(isLiked = r.id in liked, isSaved = r.id in saved) }
  }.stateIn(repoScope, SharingStarted.Eagerly, emptyList())

  val stories: StateFlow<List<StoryEntity>> = combine(
    database.mediaStoriesDao().observeActiveStories(0L),
    _currentUser,
    _viewedStoryIds
  ) { dbStories, user, viewed ->
    val now = System.currentTimeMillis()
    dbStories
      .filter { !it.isDeleted && (it.expiresAt <= 0L || it.expiresAt > now) }
      .filter { it.privacy != "PRIVATE" || it.userId == user?.id }
      .map { s ->
        s.copy(
          isMine = s.userId == user?.id,
          isViewed = s.isViewed || (s.id in viewed)
        )
      }
  }.stateIn(repoScope, SharingStarted.Eagerly, emptyList())

  fun observeStoryConfig(): Flow<StorySystemConfigEntity> =
    database.mediaStoriesDao().observeStoryConfig().map { it ?: StorySystemConfigEntity() }

  fun observeUserStories(userId: String): Flow<List<StoryEntity>> =
    database.mediaStoriesDao().observeUserStories(userId).map { list ->
      val now = System.currentTimeMillis()
      val currentUid = _currentUser.value?.id
      list.filter { !it.isDeleted && (it.expiresAt <= 0L || it.expiresAt > now) && (it.privacy != "PRIVATE" || it.userId == currentUid) }
    }

  fun observeStoryInteractions(storyId: String): Flow<List<StoryInteractionEntity>> {
    repoScope.launch { cloudSyncEngine.fetchStoryInteractionsFromCloud(storyId) }
    return database.mediaStoriesDao().observeStoryInteractions(storyId)
  }

  suspend fun officialUpdateStoryConfig(config: StorySystemConfigEntity): Result<StorySystemConfigEntity> =
    withContext(Dispatchers.IO) {
      val actor = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      if (actor.role != UserRole.OFFICIAL && actor.role != UserRole.SUPER_ADMIN) {
        return@withContext Result.failure(IllegalStateException("Official permission required"))
      }
      val updated = config.copy(updatedBy = actor.nickname, updatedAt = System.currentTimeMillis())
      database.mediaStoriesDao().upsertStoryConfig(updated)
      cloudSyncEngine.writers.syncStoryConfig(updated)
      Result.success(updated)
    }

  // ==========================================================================
  // Clean Up Legacy Demo & Placeholder Data From Database
  // ==========================================================================
  suspend fun cleanUpLegacyDemoData() = withContext(Dispatchers.IO) {
    val users = database.userDao().observeAllUsers().firstOrNull() ?: emptyList()
    users.forEach { u ->
      val isFakeDemoUser = u.email == "livo.vip.host@livo.live" ||
                           u.nickname.contains("Elena Voice Star", ignoreCase = true) ||
                           u.livoId == 10842918L ||
                           u.email.contains("demo.user", ignoreCase = true) ||
                           u.email.contains("fake.user", ignoreCase = true)

      if (isFakeDemoUser) {
        database.roomDao().removeParticipantsForUser(u.id)
        database.userDao().deleteUser(u.id)
        if (_currentUser.value?.id == u.id) {
          _currentUser.value = null
        }
      } else {
        val realFollowers = database.userDao().getFollowersCount(u.id)
        val realFollowing = database.userDao().getFollowingCount(u.id)
        val hasFakeFollowers = u.followersCount != realFollowers || u.followingCount != realFollowing
        val hasFakeWealthOrCharm = (u.wealthScore >= 2400000L && (u.email.contains("shahroz") || u.email.contains("host"))) ||
                                  (u.charmScore >= 8500000L && (u.email.contains("shahroz") || u.email.contains("host"))) ||
                                  (u.experiencePoints >= 98000L && (u.email.contains("shahroz") || u.email.contains("host")))
        if (hasFakeFollowers || hasFakeWealthOrCharm) {
          val exp = if (hasFakeWealthOrCharm) 0L else u.experiencePoints
          val level = calculateLevel(exp)
          val sanitized = u.copy(
            followersCount = realFollowers,
            followingCount = realFollowing,
            wealthScore = if (hasFakeWealthOrCharm) 0L else u.wealthScore,
            charmScore = if (hasFakeWealthOrCharm) 0L else u.charmScore,
            experiencePoints = exp,
            level = level,
            visitorsCount = 0
          )
          database.userDao().updateUser(sanitized)
          if (_currentUser.value?.id == u.id) {
            _currentUser.value = sanitized
          }
        }
      }
    }

    val allRooms = database.roomDao().getAllRooms()
    allRooms.forEach { r ->
      val isDemoRoom = r.roomNumber in listOf(889210L, 554320L) ||
                       r.title.contains("Global Acoustic Lounge", ignoreCase = true) ||
                       r.title.contains("MILO Official Community", ignoreCase = true) ||
                       r.ownerName.contains("Elena", ignoreCase = true) ||
                       r.listenersCount in listOf(142, 389)

      if (isDemoRoom) {
        database.roomDao().removeParticipantsForRoom(r.id)
        database.roomDao().deleteSeatsForRoom(r.id)
        database.roomDao().deleteRoom(r.id)
        if (_currentRoom.value?.id == r.id) {
          voiceEngine.leaveRoomVoice()
          webSocketClient.disconnect()
          _currentRoom.value = null
        }
      }
    }

    val agencies = database.socialDao().observeAgencies().firstOrNull() ?: emptyList()
    agencies.forEach { a ->
      if (a.totalMembers == 86 || a.totalMonthlyDiamonds == 24500000L) {
        database.socialDao().updateAgency(a.copy(totalMembers = 1, totalMonthlyDiamonds = 0L))
      }
    }
  }

  fun observeComments(reelId: String): Flow<List<ReelCommentEntity>> {
    repoScope.launch { cloudSyncEngine.fetchReelCommentsFromCloud(reelId) }
    return database.mediaStoriesDao().observeReelComments(reelId)
  }

  suspend fun toggleLikeReel(reelId: String) = withContext(Dispatchers.IO) {
    val actor = _currentUser.value ?: return@withContext
    val existingLike = database.mediaStoriesDao().getReelLike(reelId, actor.id)
    val alreadyLiked = existingLike != null
    val delta = if (alreadyLiked) -1L else 1L
    if (alreadyLiked) {
      database.mediaStoriesDao().deleteReelLike(reelId, actor.id)
    } else {
      database.mediaStoriesDao().insertReelLike(ReelLikeEntity(reelId = reelId, userId = actor.id))
    }
    val reel = database.mediaStoriesDao().getReelById(reelId)
    if (reel != null) {
      database.mediaStoriesDao().upsertReel(reel.copy(likesCount = (reel.likesCount + delta).coerceAtLeast(0L)))
      if (!alreadyLiked && reel.creatorId != actor.id) {
        val notif = NotificationEntity(
          userId = reel.creatorId,
          title = "New Video Like",
          content = "${actor.nickname} liked your video.",
          type = "LIKE",
          targetType = "REEL",
          targetId = reelId
        )
        database.socialDao().insertNotification(notif)
        cloudSyncEngine.writers.syncNotification(notif)
      }
    }
    cloudSyncEngine.writers.syncReelLike(reelId, actor.id, liked = !alreadyLiked)
    cloudSyncEngine.writers.updateReelCounters(reelId, likesDelta = delta)
  }

  suspend fun toggleBookmarkReel(reelId: String) = withContext(Dispatchers.IO) {
    val saved = reelId in _savedReelIds.value
    _savedReelIds.update { if (saved) it - reelId else it + reelId }
  }

  suspend fun toggleFollowCreator(creatorName: String) = withContext(Dispatchers.IO) {
    val reel = database.mediaStoriesDao().getAllReels().firstOrNull { it.creatorName == creatorName } ?: return@withContext
    toggleFollow(reel.creatorId)
  }

  suspend fun addComment(
    reelId: String,
    content: String,
    parentCommentId: String = "",
    replyToUserId: String = "",
    replyToUserName: String = ""
  ): ReelCommentEntity = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: throw IllegalStateException("Authentication required.")
    val cleanContent = content.trim()
    val newComment = ReelCommentEntity(
      reelId = reelId,
      userId = user.id,
      userName = user.nickname,
      userAvatar = user.avatarUrl,
      content = cleanContent,
      parentCommentId = parentCommentId,
      replyToUserId = replyToUserId,
      replyToUserName = replyToUserName
    )
    database.mediaStoriesDao().insertReelComment(newComment)
    if (parentCommentId.isNotBlank()) {
      database.mediaStoriesDao().getReelCommentById(parentCommentId)?.let { parent ->
        database.mediaStoriesDao().insertReelComment(parent.copy(replyCount = parent.replyCount + 1))
      }
    }
    val reel = database.mediaStoriesDao().getReelById(reelId)
    if (reel != null) {
      database.mediaStoriesDao().upsertReel(reel.copy(commentsCount = reel.commentsCount + 1))
      if (reel.creatorId != user.id) {
        val notif = NotificationEntity(
          userId = reel.creatorId,
          title = "New Video Comment",
          content = "${user.nickname} commented: ${cleanContent.take(70)}",
          type = "COMMENT",
          targetType = "REEL_COMMENT",
          targetId = reelId,
          secondaryId = newComment.id
        )
        database.socialDao().insertNotification(notif)
        cloudSyncEngine.writers.syncNotification(notif)
      }
      if (replyToUserId.isNotBlank() && replyToUserId != user.id && replyToUserId != reel.creatorId) {
        val replyNotif = NotificationEntity(
          userId = replyToUserId,
          title = "New Comment Reply",
          content = "${user.nickname} replied to your comment: ${cleanContent.take(70)}",
          type = "REPLY",
          targetType = "REEL_COMMENT",
          targetId = reelId,
          secondaryId = newComment.id
        )
        database.socialDao().insertNotification(replyNotif)
        cloudSyncEngine.writers.syncNotification(replyNotif)
      }
    }
    cloudSyncEngine.writers.publishReelComment(newComment)
    cloudSyncEngine.writers.updateReelCounters(reelId, commentsDelta = 1L)
    newComment
  }

  suspend fun deleteOwnReel(reelId: String): Result<Unit> = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Authentication required."))
    val reel = database.mediaStoriesDao().getReelById(reelId)
      ?: return@withContext Result.failure(IllegalArgumentException("MILO post not found."))
    if (reel.creatorId != user.id) {
      return@withContext Result.failure(IllegalStateException("Only the original uploader can delete their video."))
    }
    cloudSyncEngine.writers.deleteReelFromCloud(
      reelId = reelId,
      videoUri = reel.videoUri,
      mediaAssetId = reel.mediaAssetId
    ).getOrElse { return@withContext Result.failure(it) }
    database.mediaStoriesDao().deleteAllCommentsForReel(reelId)
    database.mediaStoriesDao().deleteAllLikesForReel(reelId)
    database.mediaStoriesDao().deleteReel(reelId)
    Result.success(Unit)
  }

  suspend fun shareReelToMutualFriends(reel: ReelEntity, friendUserIds: List<String>): Result<Int> =
    withContext(Dispatchers.IO) {
      var sentCount = 0
      friendUserIds.distinct().forEach { peerId ->
        val res = sendPrivateMessage(
          peerUserId = peerId,
          text = "Shared a MILO post by ${reel.creatorName}: ${reel.caption.take(80)} #MILO",
          mediaType = "TEXT"
        )
        if (res.isSuccess) {
          sentCount++
          incrementShareCount(reel.id)
        }
      }
      if (sentCount == 0 && friendUserIds.isNotEmpty()) {
        return@withContext Result.failure(IllegalStateException("Could not share to selected mutual friends."))
      }
      Result.success(sentCount)
    }

  suspend fun deleteComment(reelId: String, commentId: String): Result<Unit> = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Authentication required."))
    val comment = database.mediaStoriesDao().getReelCommentById(commentId)
      ?: return@withContext Result.failure(IllegalArgumentException("Comment not found."))
    val reel = database.mediaStoriesDao().getReelById(reelId)
    val isCommentAuthor = comment.userId == user.id
    val isVideoOwner = reel?.creatorId == user.id
    if (!isCommentAuthor && !isVideoOwner) {
      return@withContext Result.failure(IllegalStateException("Only the comment author or video owner can delete this comment."))
    }

    val allComments = database.mediaStoriesDao().getReelComments(reelId)
    val removedCount = 1L + allComments.count { it.parentCommentId == commentId }.toLong()

    cloudSyncEngine.writers.deleteReelCommentFromCloud(
      reelId = reelId,
      commentId = commentId,
      parentCommentId = comment.parentCommentId
    )
    database.mediaStoriesDao().deleteReelCommentAndReplies(commentId)
    if (comment.parentCommentId.isNotBlank()) {
      database.mediaStoriesDao().getReelCommentById(comment.parentCommentId)?.let { parent ->
        database.mediaStoriesDao().insertReelComment(
          parent.copy(replyCount = (parent.replyCount - 1).coerceAtLeast(0))
        )
      }
    }
    reel?.let { r ->
      database.mediaStoriesDao().upsertReel(r.copy(commentsCount = (r.commentsCount - removedCount).coerceAtLeast(0L)))
    }
    cloudSyncEngine.writers.updateReelCounters(reelId, commentsDelta = -removedCount)
    Result.success(Unit)
  }

  suspend fun toggleLikeComment(reelId: String, commentId: String) = withContext(Dispatchers.IO) {
    val existing = database.mediaStoriesDao().getReelCommentById(commentId) ?: return@withContext
    val newLiked = !existing.isLiked
    val newLikes = if (newLiked) existing.likesCount + 1 else (existing.likesCount - 1).coerceAtLeast(0)
    database.mediaStoriesDao().insertReelComment(existing.copy(isLiked = newLiked, likesCount = newLikes))
  }

  suspend fun uploadReelFromUri(
    uri: Uri,
    caption: String,
    hashtags: String,
    privacy: String = "PUBLIC",
    uploadId: String = "reel_upload_${System.currentTimeMillis()}"
  ): Result<ReelEntity> = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Must be signed in to upload a Moment."))
    val cfg = database.mediaStoriesDao().getStoryConfig() ?: StorySystemConfigEntity()
    val uploaded = mediaManager.uploadMedia(uploadId, uri, cfg).getOrElse { return@withContext Result.failure(it) }

    val now = System.currentTimeMillis()
    val newReel = ReelEntity(
      id = "reel_${UUID.randomUUID().toString().replace("-", "").take(14)}",
      creatorId = user.id,
      creatorName = user.nickname,
      creatorAvatar = user.avatarUrl,
      coverDrawableName = "",
      videoUri = uploaded.mediaUrl,
      mediaAssetId = uploaded.assetId,
      thumbnailUrl = uploaded.thumbnailUrl,
      mediaType = uploaded.mediaType,
      caption = caption.trim().ifBlank { "MILO Moment" },
      hashtags = hashtags.trim().ifBlank { "#livo #moments" },
      musicTitle = "Original Audio - ${user.nickname}",
      durationSec = uploaded.durationSec.coerceAtLeast(1),
      viewsCount = 0L,
      likesCount = 0L,
      commentsCount = 0L,
      sharesCount = 0L,
      privacy = privacy,
      createdAt = now
    )
    cloudSyncEngine.writers.publishReel(newReel).getOrElse { return@withContext Result.failure(it) }
    database.mediaStoriesDao().upsertReel(newReel)
    Result.success(newReel)
  }

  suspend fun uploadReel(
    caption: String,
    videoUri: String,
    hashtags: String,
    privacy: String = "PUBLIC"
  ): ReelEntity = withContext(Dispatchers.IO) {
    val parsedUri = runCatching { Uri.parse(videoUri) }.getOrNull()
    if (parsedUri != null && (parsedUri.scheme == "content" || parsedUri.scheme == "file")) {
      uploadReelFromUri(parsedUri, caption, hashtags, privacy).getOrThrow()
    } else {
      val user = _currentUser.value ?: throw IllegalStateException("Must be signed in")
      val newReel = ReelEntity(
        id = "reel_${UUID.randomUUID().toString().replace("-", "").take(14)}",
        creatorId = user.id,
        creatorName = user.nickname,
        creatorAvatar = user.avatarUrl,
        coverDrawableName = "",
        videoUri = videoUri,
        caption = caption.trim(),
        hashtags = hashtags.trim().ifBlank { "#livo #moments" },
        musicTitle = "Original Audio - ${user.nickname}",
        durationSec = 15,
        privacy = privacy
      )
      database.mediaStoriesDao().upsertReel(newReel)
      cloudSyncEngine.writers.publishReel(newReel)
      newReel
    }
  }

  suspend fun uploadStoryFromUri(
    uri: Uri,
    caption: String,
    privacy: String = "PUBLIC",
    extraUris: List<Uri> = emptyList(),
    uploadId: String = "story_upload_${System.currentTimeMillis()}"
  ): Result<StoryEntity> = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Must be signed in to post a story."))
    val cfg = database.mediaStoriesDao().getStoryConfig() ?: StorySystemConfigEntity()
    if (!cfg.isStoriesEnabled) {
      return@withContext Result.failure(IllegalStateException("Stories are currently disabled by Official Administrator."))
    }

    val primaryUpload = mediaManager.uploadMedia(uploadId, uri, cfg).getOrElse { return@withContext Result.failure(it) }

    val extraArr = JSONArray()
    extraUris.take(4).forEachIndexed { idx, extraUri ->
      if (extraUri != uri) {
        val extraRes = mediaManager.uploadMedia("${uploadId}_extra_$idx", extraUri, cfg).getOrNull()
        if (extraRes != null) {
          extraArr.put(
            JSONObject().apply {
              put("mediaUrl", extraRes.mediaUrl)
              put("thumbnailUrl", extraRes.thumbnailUrl)
              put("mediaType", extraRes.mediaType)
              put("durationSec", extraRes.durationSec)
            }
          )
        }
      }
    }

    val now = System.currentTimeMillis()
    val expiryMillis = now + (cfg.defaultExpiryHours.coerceIn(1, 168) * 3_600_000L)
    val newStory = StoryEntity(
      id = "story_${UUID.randomUUID().toString().replace("-", "").take(14)}",
      userId = user.id,
      userName = user.nickname,
      userAvatar = user.avatarUrl,
      mediaDrawableName = "",
      mediaUrl = primaryUpload.mediaUrl,
      mediaAssetId = primaryUpload.assetId,
      thumbnailUrl = primaryUpload.thumbnailUrl,
      mediaType = primaryUpload.mediaType,
      extraMediaJson = extraArr.toString(),
      durationSec = primaryUpload.durationSec.coerceAtLeast(5),
      caption = caption.trim(),
      privacy = if (privacy in listOf("PUBLIC", "FRIENDS", "PRIVATE")) privacy else "PUBLIC",
      viewsCount = 0,
      reactionsCount = 0,
      isViewed = false,
      isMine = true,
      isDeleted = false,
      expiresAt = expiryMillis,
      createdAt = now
    )

    cloudSyncEngine.writers.publishStory(newStory).getOrElse { return@withContext Result.failure(it) }
    database.mediaStoriesDao().upsertStory(newStory)
    Result.success(newStory)
  }

  suspend fun addStory(mediaUri: String, caption: String): StoryEntity = withContext(Dispatchers.IO) {
    val parsed = Uri.parse(mediaUri)
    uploadStoryFromUri(parsed, caption).getOrThrow()
  }

  suspend fun deleteStory(storyId: String): Result<Unit> = withContext(Dispatchers.IO) {
    val user = _currentUser.value ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val existing = database.mediaStoriesDao().getStoryById(storyId)
      ?: return@withContext Result.failure(IllegalArgumentException("Story not found"))
    if (existing.userId != user.id && user.role != UserRole.OFFICIAL && user.role != UserRole.SUPER_ADMIN) {
      return@withContext Result.failure(IllegalStateException("Only the story owner can delete this story"))
    }
    cloudSyncEngine.writers.deleteStory(storyId).getOrElse { return@withContext Result.failure(it) }
    database.mediaStoriesDao().softDeleteStory(storyId)
    Result.success(Unit)
  }

  suspend fun toggleLikeStory(storyId: String) = withContext(Dispatchers.IO) {
    val actor = _currentUser.value ?: return@withContext
    val story = database.mediaStoriesDao().getStoryById(storyId) ?: return@withContext
    val existingLike = database.mediaStoriesDao().getStoryLike(storyId, actor.id)
    val alreadyLiked = existingLike != null
    val delta = if (alreadyLiked) -1 else 1
    if (alreadyLiked) {
      database.mediaStoriesDao().deleteStoryLike(storyId, actor.id)
    } else {
      database.mediaStoriesDao().insertStoryLike(StoryLikeEntity(storyId = storyId, userId = actor.id))
      val likeInteraction = StoryInteractionEntity(
        id = "like_${storyId}_${actor.id}",
        storyId = storyId,
        storyOwnerId = story.userId,
        actorId = actor.id,
        actorName = actor.nickname,
        actorAvatar = actor.avatarUrl,
        interactionType = "LIKE",
        payload = "❤️"
      )
      database.mediaStoriesDao().insertStoryInteraction(likeInteraction)
      if (story.userId != actor.id) {
        val notif = NotificationEntity(
          userId = story.userId,
          title = "Story Liked",
          content = "${actor.nickname} liked your story.",
          type = "STORY_LIKE",
          targetType = "STORY",
          targetId = storyId
        )
        database.socialDao().insertNotification(notif)
        cloudSyncEngine.writers.syncNotification(notif)
      }
    }
    database.mediaStoriesDao().upsertStory(
      story.copy(reactionsCount = (story.reactionsCount + delta).coerceAtLeast(0))
    )
    cloudSyncEngine.writers.syncStoryLike(storyId, actor.id, liked = !alreadyLiked)
  }

  suspend fun recordStoryInteraction(storyId: String, type: String, payload: String = "") =
    withContext(Dispatchers.IO) {
      val actor = _currentUser.value ?: return@withContext
      val story = database.mediaStoriesDao().getStoryById(storyId) ?: return@withContext
      val docId = if (type == "VIEW") "view_${storyId}_${actor.id}" else UUID.randomUUID().toString()
      val interaction = StoryInteractionEntity(
        id = docId,
        storyId = storyId,
        storyOwnerId = story.userId,
        actorId = actor.id,
        actorName = actor.nickname,
        actorAvatar = actor.avatarUrl,
        interactionType = type,
        payload = payload
      )
      database.mediaStoriesDao().insertStoryInteraction(interaction)
      val updatedStory = when (type) {
        "VIEW" -> story.copy(viewsCount = story.viewsCount + 1, isViewed = true)
        "REACTION", "LIKE" -> story.copy(reactionsCount = story.reactionsCount + 1)
        "COMMENT", "REPLY" -> story.copy(commentsCount = story.commentsCount + 1)
        else -> story
      }
      database.mediaStoriesDao().upsertStory(updatedStory)
      cloudSyncEngine.writers.recordStoryInteraction(interaction)

      if (type in listOf("REACTION", "COMMENT", "REPLY") && story.userId != actor.id) {
        val title = when (type) {
          "COMMENT" -> "New Story Comment"
          "REPLY" -> "New Story Reply"
          else -> "Story Reaction"
        }
        val body = when (type) {
          "COMMENT", "REPLY" -> "${actor.nickname} commented on your story: ${payload.take(70)}"
          else -> "${actor.nickname} reacted $payload to your story."
        }
        val notif = NotificationEntity(
          userId = story.userId,
          title = title,
          content = body,
          type = "STORY_$type",
          targetType = "STORY",
          targetId = storyId,
          secondaryId = interaction.id
        )
        database.socialDao().insertNotification(notif)
        cloudSyncEngine.writers.syncNotification(notif)
      }
    }

  suspend fun markStoryViewed(storyId: String) = withContext(Dispatchers.IO) {
    val wasViewed = storyId in _viewedStoryIds.value
    _viewedStoryIds.update { it + storyId }
    if (!wasViewed) {
      recordStoryInteraction(storyId, "VIEW")
    }
  }

  suspend fun incrementShareCount(reelId: String) = withContext(Dispatchers.IO) {
    database.mediaStoriesDao().getReelById(reelId)?.let { r ->
      database.mediaStoriesDao().upsertReel(r.copy(sharesCount = r.sharesCount + 1))
    }
    cloudSyncEngine.writers.updateReelCounters(reelId, sharesDelta = 1L)
  }

  fun shutdown() {
    runCatching { heartbeatJob?.cancel() }
    runCatching { leaveCurrentRoom() }
    runCatching { cloudSyncEngine.stopCloudSync() }
    runCatching { presenceManager.unregister() }
    runCatching { roomMusic.release() }
    runCatching { voiceEngine.release() }
    runCatching { cloudSyncScope.cancel() }
    runCatching { repoScope.cancel() }
  }
}

