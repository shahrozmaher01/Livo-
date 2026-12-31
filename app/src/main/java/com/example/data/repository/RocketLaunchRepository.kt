package com.example.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.room.withTransaction
import com.example.R
import com.example.data.model.CoinEconomyRules
import com.example.data.model.CoinTransactionEntity
import com.example.data.model.CoinWalletEntity
import com.example.data.model.NotificationEntity
import com.example.data.model.RocketLaunchTransactionEntity
import com.example.data.model.RoomEntity
import com.example.data.model.RoomMessageEntity
import com.example.data.model.UserEntity
import com.example.data.model.isSuperOfficialAdmin
import com.example.data.remote.cloud.FirestoreAuthManager
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class RocketLevelConfig(
  val level: Int,
  val name: String,
  val requiredCoins: Long,
  val ownerRewardCoins: Long,
  val memberRewardCoinsEach: Long,
  val maxRecipients: Int = 20,
  val iconEmoji: String = "🚀",
  val enabled: Boolean = true
)

data class RocketSettings(
  val systemEnabled: Boolean = true,
  val roomButtonEnabled: Boolean = true,
  val autoLaunchOnThreshold: Boolean = true,
  val launchCountdownSec: Int = 5,
  val launchCooldownSec: Int = 30,
  val minRoomParticipants: Int = 1,
  val minGiftContribution: Long = 100L,
  val ownerRewardEligible: Boolean = true,
  val excludeOwnerFromMemberPool: Boolean = true,
  val ownerRewardMaxLimit: Long = 500_000L,
  val minMemberRecipients: Int = 1,
  val maxMemberRecipients: Int = 20,
  val maxRewardPerUser: Long = 100_000L,
  val distributionMode: String = "EQUAL", // EQUAL, CONTRIBUTOR_PRIORITY
  val contributorPriority: Boolean = true,
  val resetProgressAfterLaunch: Boolean = true,
  val carryForwardOverflow: Boolean = true,
  val animationEnabled: Boolean = true,
  val soundEnabled: Boolean = true,
  val eligibleRoomTypes: String = "ALL" // ALL, PUBLIC, OFFICIAL
)

data class RocketRoomProgress(
  val roomId: String,
  val currentCoins: Long = 0L,
  val currentLevel: Int = 1,
  val lastLaunchAt: Long = 0L,
  val launchCount: Int = 0,
  val countdownEndsAt: Long = 0L,
  val updatedAt: Long = System.currentTimeMillis()
)

data class RocketContributor(
  val roomId: String,
  val userId: String,
  val userName: String,
  val userLivoId: Long,
  val userAvatar: String,
  val coinsContributed: Long,
  val updatedAt: Long = System.currentTimeMillis()
)

data class RocketRewardRecipient(
  val userId: String,
  val userName: String,
  val coinsAwarded: Long,
  val isOwner: Boolean
)

data class RocketLaunchRecord(
  val launchId: String,
  val roomId: String,
  val roomName: String,
  val roomNumber: Long,
  val ownerId: String,
  val ownerName: String,
  val rocketLevel: Int,
  val totalCoinsCollected: Long,
  val ownerReward: Long,
  val totalRewardedCoins: Long,
  val recipients: List<RocketRewardRecipient>,
  val status: String = "COMPLETED",
  val timestamp: Long = System.currentTimeMillis(),
  val topContributorId: String = "",
  val topContributorName: String = "",
  val topContributorAvatar: String = "",
  val topContributorCoins: Long = 0L
)

class RocketLaunchRepository private constructor(
  private val appContext: Context
) {
  companion object {
    private const val PREFS_NAME = "milo_rocket_launch_prefs"
    private const val KEY_SETTINGS = "rocket_settings_json"
    private const val KEY_LEVELS = "rocket_levels_json"
    private const val KEY_PROGRESS = "rocket_progress_json"
    private const val KEY_CONTRIBUTORS = "rocket_contributors_json"
    private const val KEY_HISTORY = "rocket_history_json"
    private const val KEY_PROCESSED_GIFTS = "rocket_processed_gifts_json"
    private const val KEY_LEVELS_VERSION = "rocket_levels_version"
    private const val CURRENT_LEVELS_VERSION = 2

    @Volatile private var instance: RocketLaunchRepository? = null

    fun get(context: Context): RocketLaunchRepository {
      return instance ?: synchronized(this) {
        instance ?: RocketLaunchRepository(context.applicationContext).also { instance = it }
      }
    }

    private const val ROCKET_CYCLE_MS = 24L * 60L * 60L * 1000L

    val DEFAULT_LEVELS: List<RocketLevelConfig> = listOf(
      RocketLevelConfig(1, "Gray Rocket", CoinEconomyRules.ROCKET_LEVEL_TARGETS[1] ?: 10_000_000L, 50_000L, 5_000L, 20, "🚀", true),
      RocketLevelConfig(2, "Blue Rocket", CoinEconomyRules.ROCKET_LEVEL_TARGETS[2] ?: 20_000_000L, 120_000L, 10_000L, 20, "✨", true),
      RocketLevelConfig(3, "Purple Rocket", CoinEconomyRules.ROCKET_LEVEL_TARGETS[3] ?: 50_000_000L, 300_000L, 20_000L, 20, "🔥", true),
      RocketLevelConfig(4, "Red Rocket", CoinEconomyRules.ROCKET_LEVEL_TARGETS[4] ?: 100_000_000L, 600_000L, 40_000L, 20, "💎", true),
      RocketLevelConfig(5, "Golden Rocket", CoinEconomyRules.ROCKET_LEVEL_TARGETS[5] ?: 200_000_000L, 1_200_000L, 75_000L, 20, "👑", true),
      RocketLevelConfig(6, "Diamond Rocket", CoinEconomyRules.ROCKET_LEVEL_TARGETS[6] ?: 500_000_000L, 3_000_000L, 150_000L, 30, "🌠", true),
      RocketLevelConfig(7, "Super Diamond Rocket", CoinEconomyRules.ROCKET_LEVEL_TARGETS[7] ?: 1_000_000_000L, 6_000_000L, 300_000L, 40, "🏆", true)
    )

    /**
     * Pure rollover calculator: given starting level, existing coins, incoming gift coins,
     * and ordered active levels, computes every rocket level launched plus final level & remainder.
     * Example: Lv.1 (10M target) + 20M sent -> launches Lv.1, carries 10M to Lv.2 (20M target).
     */
    fun computeRocketRollover(
      startLevel: Int,
      existingCoins: Long,
      incomingCoins: Long,
      activeLevels: List<RocketLevelConfig>,
      carryForwardOverflow: Boolean = true
    ): Triple<List<RocketLevelConfig>, Int, Long> {
      val ordered = activeLevels.filter { it.enabled && it.requiredCoins > 0L }.sortedBy { it.level }
      if (ordered.isEmpty()) return Triple(emptyList(), startLevel, (existingCoins + incomingCoins).coerceAtLeast(0L))
      var curIdx = ordered.indexOfFirst { it.level == startLevel }.let { if (it >= 0) it else 0 }
      var pool = (existingCoins + incomingCoins).coerceAtLeast(0L)
      val launched = mutableListOf<RocketLevelConfig>()
      var safety = 0
      while (safety < 12) {
        val lvl = ordered[curIdx]
        if (pool < lvl.requiredCoins) break
        launched += lvl
        if (!carryForwardOverflow) {
          pool = 0L
          curIdx = if (curIdx < ordered.lastIndex) curIdx + 1 else 0
          break
        }
        pool -= lvl.requiredCoins
        curIdx = if (curIdx < ordered.lastIndex) curIdx + 1 else 0
        safety++
      }
      return Triple(launched, ordered[curIdx].level, pool)
    }
  }

  private val prefs: SharedPreferences = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  private val lock = Any()
  private val listeners = mutableListOf<ListenerRegistration>()
  private var boundUid: String? = null

  private val _settings = MutableStateFlow(loadSettings())
  val settings: StateFlow<RocketSettings> = _settings.asStateFlow()

  private val _levels = MutableStateFlow(loadLevels())
  val levels: StateFlow<List<RocketLevelConfig>> = _levels.asStateFlow()

  private val _roomProgressMap = MutableStateFlow(loadProgressMap())
  val roomProgressMap: StateFlow<Map<String, RocketRoomProgress>> = _roomProgressMap.asStateFlow()

  private val _contributorsMap = MutableStateFlow(loadContributorsMap())
  val contributorsMap: StateFlow<Map<String, List<RocketContributor>>> = _contributorsMap.asStateFlow()

  private val _launchHistory = MutableStateFlow(loadHistory())
  val launchHistory: StateFlow<List<RocketLaunchRecord>> = _launchHistory.asStateFlow()

  private val _latestLaunchEvent = MutableStateFlow<RocketLaunchRecord?>(null)
  val latestLaunchEvent: StateFlow<RocketLaunchRecord?> = _latestLaunchEvent.asStateFlow()

  private val processedGiftTxIds: MutableSet<String> = loadProcessedGifts()
  private val launchingRooms: MutableSet<String> = mutableSetOf()

  private fun firestoreOrNull(): FirebaseFirestore? {
    if (!FirestoreAuthManager.isFirebaseInitialized(appContext)) return null
    val dbId = runCatching { appContext.getString(R.string.firestore_database_id).trim() }.getOrDefault("")
    val projId = runCatching { FirebaseApp.getInstance().options.projectId.orEmpty() }.getOrDefault("")
    val useDefault = dbId.isBlank() || dbId.equals("(default)", ignoreCase = true) ||
      (projId == "livo-d83b1" && dbId.startsWith("ai-studio-"))
    return runCatching {
      if (useDefault) FirebaseFirestore.getInstance() else FirebaseFirestore.getInstance(dbId)
    }.getOrNull()
  }

  fun bindAndStartSync(userId: String?) {
    val cleanUid = userId?.takeIf { it.isNotBlank() }
    if (boundUid == cleanUid && listeners.isNotEmpty()) return
    boundUid = cleanUid
    val fs = firestoreOrNull() ?: return
    if (runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull() == null) return

    synchronized(lock) {
      listeners.forEach { runCatching { it.remove() } }
      listeners.clear()

      listeners += fs.collection("rocketLevels").addSnapshotListener { snap, err ->
        if (err != null || snap == null || snap.isEmpty) return@addSnapshotListener
        val loaded = snap.documents.mapNotNull { d ->
          val lvl = d.getLong("level")?.toInt() ?: return@mapNotNull null
          RocketLevelConfig(
            level = lvl,
            name = d.getString("name").orEmpty().ifBlank { "Lv.$lvl Rocket" },
            requiredCoins = d.getLong("requiredCoins") ?: 10_000L,
            ownerRewardCoins = d.getLong("ownerRewardCoins") ?: 1_000L,
            memberRewardCoinsEach = d.getLong("memberRewardCoinsEach") ?: 150L,
            maxRecipients = (d.getLong("maxRecipients") ?: 20L).toInt().coerceIn(1, 200),
            iconEmoji = d.getString("iconEmoji").orEmpty().ifBlank { "🚀" },
            enabled = d.getBoolean("enabled") ?: true
          )
        }.sortedBy { it.level }
        if (loaded.isNotEmpty()) {
          _levels.value = loaded
          saveLevels(loaded)
        }
      }

      listeners += fs.collection("rocketSettings").document("global").addSnapshotListener { doc, err ->
        if (err != null || doc == null || !doc.exists()) return@addSnapshotListener
        val s = RocketSettings(
          systemEnabled = doc.getBoolean("systemEnabled") ?: true,
          roomButtonEnabled = doc.getBoolean("roomButtonEnabled") ?: true,
          autoLaunchOnThreshold = doc.getBoolean("autoLaunchOnThreshold") ?: true,
          launchCountdownSec = (doc.getLong("launchCountdownSec") ?: 5L).toInt().coerceIn(1, 60),
          launchCooldownSec = (doc.getLong("launchCooldownSec") ?: 30L).toInt().coerceIn(0, 3600),
          minRoomParticipants = (doc.getLong("minRoomParticipants") ?: 1L).toInt().coerceIn(1, 200),
          minGiftContribution = doc.getLong("minGiftContribution") ?: 100L,
          ownerRewardEligible = doc.getBoolean("ownerRewardEligible") ?: true,
          excludeOwnerFromMemberPool = doc.getBoolean("excludeOwnerFromMemberPool") ?: true,
          ownerRewardMaxLimit = doc.getLong("ownerRewardMaxLimit") ?: 500_000L,
          minMemberRecipients = (doc.getLong("minMemberRecipients") ?: 1L).toInt().coerceIn(1, 200),
          maxMemberRecipients = (doc.getLong("maxMemberRecipients") ?: 20L).toInt().coerceIn(1, 200),
          maxRewardPerUser = doc.getLong("maxRewardPerUser") ?: 100_000L,
          distributionMode = doc.getString("distributionMode").orEmpty().ifBlank { "EQUAL" },
          contributorPriority = doc.getBoolean("contributorPriority") ?: true,
          resetProgressAfterLaunch = doc.getBoolean("resetProgressAfterLaunch") ?: true,
          carryForwardOverflow = doc.getBoolean("carryForwardOverflow") ?: true,
          animationEnabled = doc.getBoolean("animationEnabled") ?: true,
          soundEnabled = doc.getBoolean("soundEnabled") ?: true,
          eligibleRoomTypes = doc.getString("eligibleRoomTypes").orEmpty().ifBlank { "ALL" }
        )
        _settings.value = s
        saveSettings(s)
      }
    }
  }

  fun dismissLaunchEvent(launchId: String) {
    if (_latestLaunchEvent.value?.launchId == launchId) {
      _latestLaunchEvent.value = null
    }
  }

  fun progressForRoom(roomId: String): RocketRoomProgress {
    val existing = _roomProgressMap.value[roomId] ?: return RocketRoomProgress(roomId = roomId)
    val now = System.currentTimeMillis()
    val cycleAnchor = if (existing.lastLaunchAt > 0L) existing.lastLaunchAt else existing.updatedAt
    return if (cycleAnchor > 0L && now - cycleAnchor >= ROCKET_CYCLE_MS) {
      val reset = existing.copy(
        currentCoins = 0L,
        currentLevel = 1,
        countdownEndsAt = 0L,
        updatedAt = now
      )
      saveRoomProgress(reset)
      reset
    } else {
      existing
    }
  }

  fun contributorsForRoom(roomId: String): List<RocketContributor> {
    return _contributorsMap.value[roomId].orEmpty().sortedByDescending { it.coinsContributed }
  }

  fun levelConfig(level: Int): RocketLevelConfig {
    val active = _levels.value.filter { it.enabled }.sortedBy { it.level }
    return active.firstOrNull { it.level == level } ?: active.firstOrNull() ?: DEFAULT_LEVELS.first()
  }

  /**
   * Hooks strictly into verified completed gifts sent inside a voice room.
   */
  suspend fun recordVerifiedGift(
    repository: LivoRepository,
    room: RoomEntity,
    sender: UserEntity,
    giftCoins: Long,
    giftTxId: String,
    giftStatus: String
  ) = withContext(Dispatchers.IO) {
    if (!giftStatus.equals("COMPLETED", true) || giftCoins <= 0L || giftTxId.isBlank()) return@withContext
    val cfg = _settings.value
    if (!cfg.systemEnabled || giftCoins < cfg.minGiftContribution) return@withContext
    if (_levels.value.none { it.enabled }) return@withContext

    synchronized(lock) {
      if (!processedGiftTxIds.add(giftTxId)) return@withContext
      saveProcessedGifts()
    }

    val now = System.currentTimeMillis()
    val prev = progressForRoom(room.id)
    val activeLvl = levelConfig(prev.currentLevel)
    val newTotal = prev.currentCoins + giftCoins

    // Update contributor record
    val existingContribs = _contributorsMap.value[room.id].orEmpty().toMutableList()
    val idx = existingContribs.indexOfFirst { it.userId == sender.id }
    if (idx >= 0) {
      val old = existingContribs[idx]
      existingContribs[idx] = old.copy(
        userName = sender.nickname,
        userLivoId = sender.livoId,
        userAvatar = sender.avatarUrl,
        coinsContributed = old.coinsContributed + giftCoins,
        updatedAt = now
      )
    } else {
      existingContribs += RocketContributor(
        roomId = room.id,
        userId = sender.id,
        userName = sender.nickname,
        userLivoId = sender.livoId,
        userAvatar = sender.avatarUrl,
        coinsContributed = giftCoins,
        updatedAt = now
      )
    }
    val sortedContribs = existingContribs.sortedByDescending { it.coinsContributed }.take(100)
    val nextContribMap = _contributorsMap.value.toMutableMap().apply { put(room.id, sortedContribs) }
    _contributorsMap.value = nextContribMap
    saveContributorsMap(nextContribMap)

    val updatedProgress = prev.copy(
      currentCoins = newTotal,
      currentLevel = activeLvl.level,
      updatedAt = now
    )
    saveRoomProgress(updatedProgress)

    // Persist contribution in Firestore
    firestoreOrNull()?.let { fs ->
      runCatching {
        fs.collection("rocketContributions").document("${room.id}_${sender.id}").set(
          mapOf(
            "roomId" to room.id,
            "userId" to sender.id,
            "userName" to sender.nickname,
            "userLivoId" to sender.livoId,
            "coinsContributed" to (sortedContribs.firstOrNull { it.userId == sender.id }?.coinsContributed ?: giftCoins),
            "updatedAt" to now
          ),
          SetOptions.merge()
        )
      }
    }

    val cooldownPassed = now - prev.lastLaunchAt >= cfg.launchCooldownSec * 1000L
    val willLaunch = cfg.autoLaunchOnThreshold && cooldownPassed && newTotal >= activeLvl.requiredCoins
    val nextLevelAfter = if (willLaunch) {
      val activeLevels = _levels.value.filter { it.enabled }.sortedBy { it.level }
      val curIdx = activeLevels.indexOfFirst { it.level == activeLvl.level }
      if (curIdx >= 0 && curIdx < activeLevels.lastIndex) activeLevels[curIdx + 1].level else activeLvl.level
    } else {
      activeLvl.level
    }
    runCatching {
      repository.database.coinEconomyDao().insertRocketTransaction(
        RocketLaunchTransactionEntity(
          roomId = room.id,
          roomName = room.title,
          senderUserId = sender.id,
          senderName = sender.nickname,
          giftTxId = giftTxId,
          coinsContributed = giftCoins,
          rocketLevelBefore = prev.currentLevel,
          rocketLevelAfter = nextLevelAfter,
          totalCoinsAfter = newTotal,
          launched = willLaunch,
          timestamp = now
        )
      )
    }

    if (willLaunch) {
      val orderedLevels = _levels.value.filter { it.enabled && it.requiredCoins > 0L }.sortedBy { it.level }
      var runningTotal = newTotal
      var runningLvl = activeLvl
      var launchesDone = 0
      while (runningTotal >= runningLvl.requiredCoins && launchesDone < 12) {
        val launched = executeRocketLaunch(
          repository = repository,
          room = room,
          levelCfg = runningLvl,
          coinsCollected = runningTotal,
          fallbackUser = sender,
          overrideCarryForward = cfg.carryForwardOverflow
        ) ?: break
        launchesDone++
        if (!cfg.carryForwardOverflow) break
        runningTotal = (runningTotal - runningLvl.requiredCoins).coerceAtLeast(0L)
        val curIdx = orderedLevels.indexOfFirst { it.level == runningLvl.level }
        runningLvl = if (curIdx >= 0 && curIdx < orderedLevels.lastIndex) orderedLevels[curIdx + 1] else orderedLevels.first()
        if (launched.status != "COMPLETED") break
      }
    } else if (cfg.autoLaunchOnThreshold && newTotal >= activeLvl.requiredCoins) {
      // Mark countdown end so UI accurately displays remaining cooldown before auto-completion
      val readyAt = prev.lastLaunchAt + cfg.launchCooldownSec * 1000L
      saveRoomProgress(updatedProgress.copy(countdownEndsAt = readyAt))
    }
  }

  /**
   * Automatically completes a rocket that already reached its sending target (e.g., after cooldown ends
   * or when a room reopens with a completed rocket stuck at 100%).
   */
  suspend fun tryCompleteReadyRocket(
    repository: LivoRepository,
    room: RoomEntity,
    fallbackUser: UserEntity? = null
  ): RocketLaunchRecord? = withContext(Dispatchers.IO) {
    val cfg = _settings.value
    if (!cfg.systemEnabled || !cfg.autoLaunchOnThreshold) return@withContext null
    val progress = progressForRoom(room.id)
    val lvl = levelConfig(progress.currentLevel)
    if (progress.currentCoins < lvl.requiredCoins) return@withContext null
    val now = System.currentTimeMillis()
    if (now - progress.lastLaunchAt < cfg.launchCooldownSec * 1000L) return@withContext null
    executeRocketLaunch(repository, room, lvl, progress.currentCoins, fallbackUser = fallbackUser)
  }

  /**
   * Executes launch reward distribution ONCE per launch ID using transactional Room wallet writes.
   */
  suspend fun triggerManualLaunch(
    repository: LivoRepository,
    room: RoomEntity,
    fallbackUser: UserEntity? = null
  ): Result<RocketLaunchRecord> = withContext(Dispatchers.IO) {
    val cfg = _settings.value
    if (!cfg.systemEnabled) return@withContext Result.failure(IllegalStateException("Rocket Launch is currently disabled."))
    val progress = progressForRoom(room.id)
    val lvl = levelConfig(progress.currentLevel)
    if (progress.currentCoins < lvl.requiredCoins) {
      val rem = lvl.requiredCoins - progress.currentCoins
      return@withContext Result.failure(IllegalStateException("Need $rem more gift coins to launch Lv.${lvl.level} Rocket."))
    }
    val now = System.currentTimeMillis()
    if (now - progress.lastLaunchAt < cfg.launchCooldownSec * 1000L) {
      val waitSec = ((cfg.launchCooldownSec * 1000L - (now - progress.lastLaunchAt)) / 1000L).coerceAtLeast(1L)
      return@withContext Result.failure(IllegalStateException("Launching in ${waitSec}s cooldown..."))
    }
    val rec = executeRocketLaunch(repository, room, lvl, progress.currentCoins, fallbackUser = fallbackUser)
      ?: return@withContext Result.failure(IllegalStateException("Rocket launch is already completing."))
    Result.success(rec)
  }

  private suspend fun executeRocketLaunch(
    repository: LivoRepository,
    room: RoomEntity,
    levelCfg: RocketLevelConfig,
    coinsCollected: Long,
    fallbackUser: UserEntity? = null,
    overrideCarryForward: Boolean? = null
  ): RocketLaunchRecord? {
    synchronized(lock) {
      if (!launchingRooms.add(room.id)) return null
    }
    try {
      val cfg = _settings.value
      val queriedParticipants = repository.database.roomDao().observeConnectedParticipants(room.id).first()
        .distinctBy { it.userId }
      // Never leave a completed rocket stuck at 100% if participant presence briefly lagged
      val liveParticipants = queriedParticipants.ifEmpty {
        listOfNotNull(
          fallbackUser?.let { u ->
            com.example.data.model.RoomParticipantEntity(
              roomId = room.id,
              userId = u.id,
              userLivoId = u.livoId,
              userName = u.nickname.ifBlank { "User" },
              userAvatar = u.avatarUrl,
              isConnected = true
            )
          }
        )
      }
      if (liveParticipants.isEmpty() && room.ownerId.isBlank()) return null

    val launchId = "rkt_${UUID.randomUUID().toString().replace("-", "").take(14)}"
    val now = System.currentTimeMillis()
    val contributorsByUser = contributorsForRoom(room.id).associateBy { it.userId }

    val ownerReward = if (cfg.ownerRewardEligible) {
      levelCfg.ownerRewardCoins.coerceIn(0L, cfg.ownerRewardMaxLimit)
    } else 0L

    val memberPoolCandidates = liveParticipants
      .filter { p -> !cfg.excludeOwnerFromMemberPool || p.userId != room.ownerId }
      .let { list ->
        if (cfg.contributorPriority) {
          list.sortedByDescending { contributorsByUser[it.userId]?.coinsContributed ?: 0L }
        } else {
          list
        }
      }
    val maxRecips = levelCfg.maxRecipients.coerceAtMost(cfg.maxMemberRecipients).coerceAtLeast(1)
    val selectedMembers = memberPoolCandidates.take(maxRecips)
    val perMemberCoin = levelCfg.memberRewardCoinsEach.coerceIn(0L, cfg.maxRewardPerUser)

    val recipients = mutableListOf<RocketRewardRecipient>()
    if (ownerReward > 0L) {
      recipients += RocketRewardRecipient(room.ownerId, room.ownerName.ifBlank { "Room Owner" }, ownerReward, true)
    }
    selectedMembers.forEach { p ->
      if (perMemberCoin > 0L) {
        recipients += RocketRewardRecipient(p.userId, p.userName.ifBlank { "Guest" }, perMemberCoin, false)
      }
    }

    val totalAwarded = recipients.sumOf { it.coinsAwarded }

    // Transactional credit to real CoinWalletEntity (idempotent via launchId + userId)
    repository.database.withTransaction {
      recipients.forEach { r ->
        val txId = "TX-RKT-${launchId}-${r.userId.take(8)}"
        val existingTx = repository.database.walletDao().getTransactionById(txId)
        if (existingTx != null) return@forEach
        val wallet = repository.database.walletDao().getWallet(r.userId) ?: CoinWalletEntity(userId = r.userId)
        val newBal = wallet.balance + r.coinsAwarded
        repository.database.walletDao().insertOrUpdateWallet(
          wallet.copy(balance = newBal, updatedAt = now)
        )
        repository.database.walletDao().insertTransaction(
          CoinTransactionEntity(
            transactionId = txId,
            userId = r.userId,
            amount = r.coinsAwarded,
            balanceBefore = wallet.balance,
            balanceAfter = newBal,
            type = "REWARD",
            referenceId = launchId,
            description = "Rocket Launch Lv.${levelCfg.level} reward in ${room.title}",
            timestamp = now
          )
        )
        repository.database.socialDao().insertNotification(
          NotificationEntity(
            userId = r.userId,
            title = "Rocket Launch Lv.${levelCfg.level} Reward!",
            content = "You received +$perMemberCoin coins from ${room.title} Rocket Launch!",
            type = "COIN",
            targetId = room.id,
            targetType = "ROOM",
            timestamp = now
          ).let { n -> if (r.isOwner) n.copy(content = "Owner reward: +$ownerReward coins from ${room.title} Lv.${levelCfg.level} Rocket Launch!") else n }
        )
      }

      val chatMsg = RoomMessageEntity(
        roomId = room.id,
        senderId = room.ownerId,
        senderName = "MILO Rocket",
        senderAvatar = "",
        messageType = "ANNOUNCEMENT",
        content = "🚀 Lv.${levelCfg.level} ${levelCfg.name} launched! Owner +$ownerReward 🪙 • ${selectedMembers.size} members rewarded (+$perMemberCoin 🪙 each)!"
      )
      repository.database.roomDao().insertRoomMessage(chatMsg)
    }

    val topContrib = contributorsForRoom(room.id).firstOrNull()
    val record = RocketLaunchRecord(
      launchId = launchId,
      roomId = room.id,
      roomName = room.title,
      roomNumber = room.roomNumber,
      ownerId = room.ownerId,
      ownerName = room.ownerName,
      rocketLevel = levelCfg.level,
      totalCoinsCollected = coinsCollected,
      ownerReward = ownerReward,
      totalRewardedCoins = totalAwarded,
      recipients = recipients,
      status = "COMPLETED",
      timestamp = now,
      topContributorId = topContrib?.userId ?: room.ownerId,
      topContributorName = topContrib?.userName ?: room.ownerName,
      topContributorAvatar = topContrib?.userAvatar ?: room.ownerAvatar,
      topContributorCoins = topContrib?.coinsContributed ?: coinsCollected
    )

      // Advance level & roll over excess coins directly into the next rocket target
      val activeLevels = _levels.value.filter { it.enabled }.sortedBy { it.level }
      val nextLvlObj = activeLevels.firstOrNull { it.level > levelCfg.level } ?: activeLevels.firstOrNull() ?: levelCfg
      val carryForward = overrideCarryForward ?: cfg.carryForwardOverflow
      val nextCoins = if (carryForward) {
        (coinsCollected - levelCfg.requiredCoins).coerceAtLeast(0L)
      } else {
        0L
      }
      val prevProg = progressForRoom(room.id)
      saveRoomProgress(
        prevProg.copy(
          currentCoins = nextCoins,
          currentLevel = nextLvlObj.level,
          lastLaunchAt = now,
          launchCount = prevProg.launchCount + 1,
          countdownEndsAt = 0L,
          updatedAt = now
        )
      )

      val newHistory = (listOf(record) + _launchHistory.value).take(200)
      _launchHistory.value = newHistory
      saveHistory(newHistory)
      _latestLaunchEvent.value = record

      firestoreOrNull()?.let { fs ->
        runCatching {
          fs.collection("rocketLaunchHistory").document(record.launchId).set(
            mapOf(
              "launchId" to record.launchId,
              "roomId" to record.roomId,
              "roomName" to record.roomName,
              "roomNumber" to record.roomNumber,
              "ownerId" to record.ownerId,
              "ownerName" to record.ownerName,
              "rocketLevel" to record.rocketLevel,
              "totalCoinsCollected" to record.totalCoinsCollected,
              "ownerReward" to record.ownerReward,
              "totalRewardedCoins" to record.totalRewardedCoins,
              "recipientCount" to record.recipients.size,
              "status" to record.status,
              "timestamp" to record.timestamp
            )
          )
        }
      }
      return record
    } finally {
      synchronized(lock) {
        launchingRooms.remove(room.id)
      }
    }
  }

  private fun saveRoomProgress(p: RocketRoomProgress) {
    val map = _roomProgressMap.value.toMutableMap().apply { put(p.roomId, p) }
    _roomProgressMap.value = map
    val obj = JSONObject()
    map.forEach { (k, v) ->
      obj.put(k, JSONObject().apply {
        put("currentCoins", v.currentCoins)
        put("currentLevel", v.currentLevel)
        put("lastLaunchAt", v.lastLaunchAt)
        put("launchCount", v.launchCount)
        put("countdownEndsAt", v.countdownEndsAt)
        put("updatedAt", v.updatedAt)
      })
    }
    prefs.edit().putString(KEY_PROGRESS, obj.toString()).apply()
    firestoreOrNull()?.collection("rocketRoomProgress")?.document(p.roomId)?.set(
      mapOf(
        "roomId" to p.roomId,
        "currentCoins" to p.currentCoins,
        "currentLevel" to p.currentLevel,
        "lastLaunchAt" to p.lastLaunchAt,
        "launchCount" to p.launchCount,
        "updatedAt" to p.updatedAt
      ),
      SetOptions.merge()
    )
  }

  suspend fun saveSettings(actor: UserEntity, newSettings: RocketSettings): Result<String> = withContext(Dispatchers.IO) {
    if (!actor.isSuperOfficialAdmin()) {
      return@withContext Result.failure(SecurityException("Only Official Panel administrators can configure Rocket Launch."))
    }
    _settings.value = newSettings
    saveSettings(newSettings)
    firestoreOrNull()?.collection("rocketSettings")?.document("global")?.set(
      mapOf(
        "systemEnabled" to newSettings.systemEnabled,
        "roomButtonEnabled" to newSettings.roomButtonEnabled,
        "autoLaunchOnThreshold" to newSettings.autoLaunchOnThreshold,
        "launchCountdownSec" to newSettings.launchCountdownSec,
        "launchCooldownSec" to newSettings.launchCooldownSec,
        "minRoomParticipants" to newSettings.minRoomParticipants,
        "minGiftContribution" to newSettings.minGiftContribution,
        "ownerRewardEligible" to newSettings.ownerRewardEligible,
        "excludeOwnerFromMemberPool" to newSettings.excludeOwnerFromMemberPool,
        "ownerRewardMaxLimit" to newSettings.ownerRewardMaxLimit,
        "minMemberRecipients" to newSettings.minMemberRecipients,
        "maxMemberRecipients" to newSettings.maxMemberRecipients,
        "maxRewardPerUser" to newSettings.maxRewardPerUser,
        "distributionMode" to newSettings.distributionMode,
        "contributorPriority" to newSettings.contributorPriority,
        "resetProgressAfterLaunch" to newSettings.resetProgressAfterLaunch,
        "carryForwardOverflow" to newSettings.carryForwardOverflow,
        "animationEnabled" to newSettings.animationEnabled,
        "soundEnabled" to newSettings.soundEnabled,
        "eligibleRoomTypes" to newSettings.eligibleRoomTypes
      )
    )
    Result.success("Rocket Launch settings saved.")
  }

  suspend fun saveLevel(actor: UserEntity, level: RocketLevelConfig): Result<String> = withContext(Dispatchers.IO) {
    if (!actor.isSuperOfficialAdmin()) {
      return@withContext Result.failure(SecurityException("Only Official Panel administrators can edit Rocket levels."))
    }
    if (level.level < 1 || level.requiredCoins <= 0L) {
      return@withContext Result.failure(IllegalArgumentException("Level must be >= 1 and required coins > 0."))
    }
    val updated = (_levels.value.filterNot { it.level == level.level } + level).sortedBy { it.level }
    _levels.value = updated
    saveLevels(updated)
    firestoreOrNull()?.collection("rocketLevels")?.document("lv_${level.level}")?.set(
      mapOf(
        "level" to level.level,
        "name" to level.name.trim(),
        "requiredCoins" to level.requiredCoins,
        "ownerRewardCoins" to level.ownerRewardCoins,
        "memberRewardCoinsEach" to level.memberRewardCoinsEach,
        "maxRecipients" to level.maxRecipients,
        "iconEmoji" to level.iconEmoji,
        "enabled" to level.enabled
      )
    )
    Result.success("Rocket Lv.${level.level} saved.")
  }

  suspend fun deleteLevel(actor: UserEntity, level: Int): Result<String> = withContext(Dispatchers.IO) {
    if (!actor.isSuperOfficialAdmin()) {
      return@withContext Result.failure(SecurityException("Only Official Panel administrators can delete Rocket levels."))
    }
    if (_levels.value.size <= 1) return@withContext Result.failure(IllegalArgumentException("At least one Rocket level must remain."))
    val updated = _levels.value.filterNot { it.level == level }.sortedBy { it.level }
    _levels.value = updated
    saveLevels(updated)
    runCatching { firestoreOrNull()?.collection("rocketLevels")?.document("lv_$level")?.delete() }
    Result.success("Rocket Lv.$level deleted.")
  }

  private fun loadSettings(): RocketSettings {
    val raw = prefs.getString(KEY_SETTINGS, null) ?: return RocketSettings()
    return runCatching {
      val o = JSONObject(raw)
      RocketSettings(
        systemEnabled = o.optBoolean("systemEnabled", true),
        roomButtonEnabled = o.optBoolean("roomButtonEnabled", true),
        autoLaunchOnThreshold = o.optBoolean("autoLaunchOnThreshold", true),
        launchCountdownSec = o.optInt("launchCountdownSec", 5),
        launchCooldownSec = o.optInt("launchCooldownSec", 30),
        minRoomParticipants = o.optInt("minRoomParticipants", 1),
        minGiftContribution = o.optLong("minGiftContribution", 100L),
        ownerRewardEligible = o.optBoolean("ownerRewardEligible", true),
        excludeOwnerFromMemberPool = o.optBoolean("excludeOwnerFromMemberPool", true),
        ownerRewardMaxLimit = o.optLong("ownerRewardMaxLimit", 500_000L),
        minMemberRecipients = o.optInt("minMemberRecipients", 1),
        maxMemberRecipients = o.optInt("maxMemberRecipients", 20),
        maxRewardPerUser = o.optLong("maxRewardPerUser", 100_000L),
        distributionMode = o.optString("distributionMode", "EQUAL"),
        contributorPriority = o.optBoolean("contributorPriority", true),
        resetProgressAfterLaunch = o.optBoolean("resetProgressAfterLaunch", true),
        carryForwardOverflow = o.optBoolean("carryForwardOverflow", true),
        animationEnabled = o.optBoolean("animationEnabled", true),
        soundEnabled = o.optBoolean("soundEnabled", true),
        eligibleRoomTypes = o.optString("eligibleRoomTypes", "ALL")
      )
    }.getOrDefault(RocketSettings())
  }

  private fun saveSettings(s: RocketSettings) {
    prefs.edit().putString(KEY_SETTINGS, JSONObject().apply {
      put("systemEnabled", s.systemEnabled)
      put("roomButtonEnabled", s.roomButtonEnabled)
      put("autoLaunchOnThreshold", s.autoLaunchOnThreshold)
      put("launchCountdownSec", s.launchCountdownSec)
      put("launchCooldownSec", s.launchCooldownSec)
      put("minRoomParticipants", s.minRoomParticipants)
      put("minGiftContribution", s.minGiftContribution)
      put("ownerRewardEligible", s.ownerRewardEligible)
      put("excludeOwnerFromMemberPool", s.excludeOwnerFromMemberPool)
      put("ownerRewardMaxLimit", s.ownerRewardMaxLimit)
      put("minMemberRecipients", s.minMemberRecipients)
      put("maxMemberRecipients", s.maxMemberRecipients)
      put("maxRewardPerUser", s.maxRewardPerUser)
      put("distributionMode", s.distributionMode)
      put("contributorPriority", s.contributorPriority)
      put("resetProgressAfterLaunch", s.resetProgressAfterLaunch)
      put("carryForwardOverflow", s.carryForwardOverflow)
      put("animationEnabled", s.animationEnabled)
      put("soundEnabled", s.soundEnabled)
      put("eligibleRoomTypes", s.eligibleRoomTypes)
    }.toString()).apply()
  }

  private fun loadLevels(): List<RocketLevelConfig> {
    val savedVer = prefs.getInt(KEY_LEVELS_VERSION, 1)
    if (savedVer < CURRENT_LEVELS_VERSION) {
      saveLevels(DEFAULT_LEVELS)
      prefs.edit().putInt(KEY_LEVELS_VERSION, CURRENT_LEVELS_VERSION).apply()
      return DEFAULT_LEVELS
    }
    val raw = prefs.getString(KEY_LEVELS, null) ?: return DEFAULT_LEVELS
    return runCatching {
      val arr = JSONArray(raw)
      (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        val lvl = o.getInt("level")
        RocketLevelConfig(
          level = lvl,
          name = o.optString("name", "Lv.$lvl"),
          requiredCoins = o.optLong("requiredCoins", CoinEconomyRules.ROCKET_LEVEL_TARGETS[lvl] ?: 10_000_000L),
          ownerRewardCoins = o.optLong("ownerRewardCoins", 50_000L),
          memberRewardCoinsEach = o.optLong("memberRewardCoinsEach", 5_000L),
          maxRecipients = o.optInt("maxRecipients", 20),
          iconEmoji = o.optString("iconEmoji", "🚀"),
          enabled = o.optBoolean("enabled", true)
        )
      }.sortedBy { it.level }.ifEmpty { DEFAULT_LEVELS }
    }.getOrDefault(DEFAULT_LEVELS)
  }

  private fun saveLevels(list: List<RocketLevelConfig>) {
    val arr = JSONArray()
    list.forEach {
      arr.put(JSONObject().apply {
        put("level", it.level)
        put("name", it.name)
        put("requiredCoins", it.requiredCoins)
        put("ownerRewardCoins", it.ownerRewardCoins)
        put("memberRewardCoinsEach", it.memberRewardCoinsEach)
        put("maxRecipients", it.maxRecipients)
        put("iconEmoji", it.iconEmoji)
        put("enabled", it.enabled)
      })
    }
    prefs.edit()
      .putString(KEY_LEVELS, arr.toString())
      .putInt(KEY_LEVELS_VERSION, CURRENT_LEVELS_VERSION)
      .apply()
  }

  private fun loadProgressMap(): Map<String, RocketRoomProgress> {
    val raw = prefs.getString(KEY_PROGRESS, null) ?: return emptyMap()
    return runCatching {
      val obj = JSONObject(raw)
      val out = mutableMapOf<String, RocketRoomProgress>()
      obj.keys().forEach { k ->
        val o = obj.getJSONObject(k)
        out[k] = RocketRoomProgress(
          roomId = k,
          currentCoins = o.optLong("currentCoins", 0L),
          currentLevel = o.optInt("currentLevel", 1),
          lastLaunchAt = o.optLong("lastLaunchAt", 0L),
          launchCount = o.optInt("launchCount", 0),
          countdownEndsAt = o.optLong("countdownEndsAt", 0L),
          updatedAt = o.optLong("updatedAt", 0L)
        )
      }
      out
    }.getOrDefault(emptyMap())
  }

  private fun loadContributorsMap(): Map<String, List<RocketContributor>> {
    val raw = prefs.getString(KEY_CONTRIBUTORS, null) ?: return emptyMap()
    return runCatching {
      val obj = JSONObject(raw)
      val out = mutableMapOf<String, List<RocketContributor>>()
      obj.keys().forEach { roomId ->
        val arr = obj.getJSONArray(roomId)
        out[roomId] = (0 until arr.length()).map { i ->
          val o = arr.getJSONObject(i)
          RocketContributor(
            roomId = roomId,
            userId = o.getString("userId"),
            userName = o.optString("userName", "User"),
            userLivoId = o.optLong("userLivoId", 0L),
            userAvatar = o.optString("userAvatar", ""),
            coinsContributed = o.optLong("coinsContributed", 0L),
            updatedAt = o.optLong("updatedAt", 0L)
          )
        }
      }
      out
    }.getOrDefault(emptyMap())
  }

  private fun saveContributorsMap(map: Map<String, List<RocketContributor>>) {
    val obj = JSONObject()
    map.forEach { (roomId, list) ->
      val arr = JSONArray()
      list.forEach {
        arr.put(JSONObject().apply {
          put("userId", it.userId)
          put("userName", it.userName)
          put("userLivoId", it.userLivoId)
          put("userAvatar", it.userAvatar)
          put("coinsContributed", it.coinsContributed)
          put("updatedAt", it.updatedAt)
        })
      }
      obj.put(roomId, arr)
    }
    prefs.edit().putString(KEY_CONTRIBUTORS, obj.toString()).apply()
  }

  private fun loadHistory(): List<RocketLaunchRecord> {
    val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        val rArr = o.optJSONArray("recipients") ?: JSONArray()
        val recips = (0 until rArr.length()).map { j ->
          val ro = rArr.getJSONObject(j)
          RocketRewardRecipient(
            userId = ro.getString("userId"),
            userName = ro.optString("userName", "User"),
            coinsAwarded = ro.optLong("coinsAwarded", 0L),
            isOwner = ro.optBoolean("isOwner", false)
          )
        }
        RocketLaunchRecord(
          launchId = o.getString("launchId"),
          roomId = o.getString("roomId"),
          roomName = o.optString("roomName", ""),
          roomNumber = o.optLong("roomNumber", 0L),
          ownerId = o.optString("ownerId", ""),
          ownerName = o.optString("ownerName", ""),
          rocketLevel = o.optInt("rocketLevel", 1),
          totalCoinsCollected = o.optLong("totalCoinsCollected", 0L),
          ownerReward = o.optLong("ownerReward", 0L),
          totalRewardedCoins = o.optLong("totalRewardedCoins", 0L),
          recipients = recips,
          status = o.optString("status", "COMPLETED"),
          timestamp = o.optLong("timestamp", 0L)
        )
      }
    }.getOrDefault(emptyList())
  }

  private fun saveHistory(list: List<RocketLaunchRecord>) {
    val arr = JSONArray()
    list.forEach { r ->
      arr.put(JSONObject().apply {
        put("launchId", r.launchId)
        put("roomId", r.roomId)
        put("roomName", r.roomName)
        put("roomNumber", r.roomNumber)
        put("ownerId", r.ownerId)
        put("ownerName", r.ownerName)
        put("rocketLevel", r.rocketLevel)
        put("totalCoinsCollected", r.totalCoinsCollected)
        put("ownerReward", r.ownerReward)
        put("totalRewardedCoins", r.totalRewardedCoins)
        put("status", r.status)
        put("timestamp", r.timestamp)
        val rArr = JSONArray()
        r.recipients.forEach { rec ->
          rArr.put(JSONObject().apply {
            put("userId", rec.userId)
            put("userName", rec.userName)
            put("coinsAwarded", rec.coinsAwarded)
            put("isOwner", rec.isOwner)
          })
        }
        put("recipients", rArr)
      })
    }
    prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
  }

  private fun loadProcessedGifts(): MutableSet<String> {
    val raw = prefs.getString(KEY_PROCESSED_GIFTS, null) ?: return mutableSetOf()
    return runCatching {
      val arr = JSONArray(raw)
      (0 until arr.length()).map { arr.getString(it) }.toMutableSet()
    }.getOrDefault(mutableSetOf())
  }

  private fun saveProcessedGifts() {
    val arr = JSONArray()
    processedGiftTxIds.toList().takeLast(800).forEach { arr.put(it) }
    prefs.edit().putString(KEY_PROCESSED_GIFTS, arr.toString()).apply()
  }
}
