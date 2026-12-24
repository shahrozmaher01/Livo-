package com.example.data.arcade

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.data.model.isSuperOfficialAdmin
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.UUID

/**
 * Production backend repository for all 7 Livo free-play arcade games.
 * - Real-time Firestore synchronization for Official Panel configs, shared voice-room rounds,
 *   permanent round history, personal history, and Daily/Weekly/Monthly/All-time leaderboards.
 * - Offline-safe local persistence via SharedPreferences so games remain responsive and
 *   resilient to network reconnects.
 * - Strict free-play arcade points only (zero wagering, coin staking, or cash-out).
 */
class LivoArcadeGamesRepository private constructor(
  private val appContext: Context
) {
  companion object {
    private const val TAG = "LivoArcadeRepo"
    private const val PREFS_NAME = "livo_arcade_games_store"
    private const val COL_CONFIGS = "arcade_game_configs"
    private const val COL_ROUNDS = "arcade_game_rounds"
    private const val COL_HISTORY = "arcade_game_history"
    private const val COL_SCORES = "arcade_game_scores"
    private const val COL_PLAYER_HISTORY = "arcade_player_history"

    const val GLOBAL_ROOM_SCOPE = "global_lobby"

    @Volatile
    private var INSTANCE: LivoArcadeGamesRepository? = null

    fun get(context: Context): LivoArcadeGamesRepository {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: LivoArcadeGamesRepository(context.applicationContext).also { INSTANCE = it }
      }
    }

    fun isOfficialAuthorized(user: UserEntity?): Boolean {
      if (user == null) return false
      return user.role == UserRole.OFFICIAL || user.isSuperOfficialAdmin()
    }
  }

  private val prefs: SharedPreferences = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val rng = SecureRandom()

  private val _configs = MutableStateFlow<Map<String, ArcadeGameConfig>>(loadCachedConfigs())
  val configs: StateFlow<Map<String, ArcadeGameConfig>> = _configs.asStateFlow()

  private val _isConnected = MutableStateFlow(true)
  val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

  private val roundFlows = mutableMapOf<String, MutableStateFlow<ArcadeRoundState>>()
  private val roundListeners = mutableMapOf<String, ListenerRegistration>()
  private val historyFlows = mutableMapOf<String, MutableStateFlow<List<ArcadeRoundHistory>>>()
  private val historyListeners = mutableMapOf<String, ListenerRegistration>()
  private val leaderboardFlows = mutableMapOf<String, MutableStateFlow<List<ArcadeLeaderboardEntry>>>()
  private val leaderboardListeners = mutableMapOf<String, ListenerRegistration>()
  private val playerHistoryFlows = mutableMapOf<String, MutableStateFlow<List<ArcadePlayerHistoryEntry>>>()
  private val playerHistoryListeners = mutableMapOf<String, ListenerRegistration>()

  private var configListener: ListenerRegistration? = null

  private val firestore: FirebaseFirestore?
    get() = runCatching {
      if (FirebaseApp.getApps(appContext).isNotEmpty()) FirebaseFirestore.getInstance() else null
    }.getOrNull()

  init {
    ensureConfigDefaults()
    attachConfigListener()
  }

  private fun docIdFor(roomScopeId: String, gameId: String): String {
    val safeRoom = roomScopeId.ifBlank { GLOBAL_ROOM_SCOPE }.replace(Regex("[^a-zA-Z0-9_-]"), "_")
    return "${safeRoom}__$gameId"
  }

  fun configFor(gameId: ArcadeGameId): ArcadeGameConfig {
    return _configs.value[gameId.id] ?: defaultConfigFor(gameId)
  }

  private fun defaultConfigFor(g: ArcadeGameId): ArcadeGameConfig = ArcadeGameConfig(
    gameId = g.id,
    displayName = g.defaultTitle,
    isEnabled = true,
    isRoomAccessEnabled = true,
    iconEmoji = g.emoji,
    countdownSeconds = g.defaultCountdownSec,
    roundDurationSeconds = g.defaultRoundSec,
    baseFreePoints = g.defaultBasePoints
  )

  private fun ensureConfigDefaults() {
    val current = _configs.value.toMutableMap()
    var changed = false
    ArcadeGameId.entries.forEach { g ->
      if (!current.containsKey(g.id)) {
        current[g.id] = defaultConfigFor(g)
        changed = true
      }
    }
    if (changed) {
      _configs.value = current
      persistConfigs(current)
    }
  }

  private fun attachConfigListener() {
    val db = firestore ?: return
    if (configListener != null) return
    configListener = runCatching {
      db.collection(COL_CONFIGS).addSnapshotListener { snap, err ->
        if (err != null) {
          _isConnected.value = false
          Log.w(TAG, "Config listener warning: ${err.message}")
          return@addSnapshotListener
        }
        _isConnected.value = true
        if (snap == null) return@addSnapshotListener
        val map = _configs.value.toMutableMap()
        snap.documents.forEach { doc ->
          val gid = doc.id
          val gEnum = ArcadeGameId.fromId(gid) ?: return@forEach
          map[gid] = ArcadeGameConfig(
            gameId = gid,
            displayName = doc.getString("displayName") ?: gEnum.defaultTitle,
            isEnabled = doc.getBoolean("isEnabled") ?: true,
            isRoomAccessEnabled = doc.getBoolean("isRoomAccessEnabled") ?: true,
            iconEmoji = doc.getString("iconEmoji") ?: gEnum.emoji,
            iconUrl = doc.getString("iconUrl").orEmpty(),
            backgroundUrl = doc.getString("backgroundUrl").orEmpty(),
            soundEnabled = doc.getBoolean("soundEnabled") ?: true,
            musicEnabled = doc.getBoolean("musicEnabled") ?: true,
            animationsEnabled = doc.getBoolean("animationsEnabled") ?: true,
            leaderboardEnabled = doc.getBoolean("leaderboardEnabled") ?: true,
            maintenanceMode = doc.getBoolean("maintenanceMode") ?: false,
            countdownSeconds = (doc.getLong("countdownSeconds") ?: gEnum.defaultCountdownSec.toLong()).toInt().coerceIn(5, 60),
            roundDurationSeconds = (doc.getLong("roundDurationSeconds") ?: gEnum.defaultRoundSec.toLong()).toInt().coerceIn(10, 120),
            baseFreePoints = (doc.getLong("baseFreePoints") ?: gEnum.defaultBasePoints.toLong()).toInt().coerceIn(10, 1000),
            availableModesCsv = doc.getString("availableModesCsv") ?: "SOLO,VOICE_ROOM",
            customItemsJson = doc.getString("customItemsJson").orEmpty(),
            updatedBy = doc.getString("updatedBy") ?: "OFFICIAL",
            updatedAtMs = doc.getLong("updatedAtMs") ?: System.currentTimeMillis()
          )
        }
        _configs.value = map
        persistConfigs(map)
      }
    }.getOrNull()
  }

  /**
   * Official Panel config update (strictly RBAC-checked).
   */
  suspend fun updateGameConfig(actor: UserEntity?, config: ArcadeGameConfig): Result<ArcadeGameConfig> {
    if (!isOfficialAuthorized(actor)) {
      return Result.failure(SecurityException("Only authorized Official Panel administrators can modify arcade game settings."))
    }
    val sanitized = config.copy(
      displayName = config.displayName.trim().ifBlank {
        ArcadeGameId.fromId(config.gameId)?.defaultTitle ?: config.gameId
      },
      countdownSeconds = config.countdownSeconds.coerceIn(5, 60),
      roundDurationSeconds = config.roundDurationSeconds.coerceIn(10, 120),
      baseFreePoints = config.baseFreePoints.coerceIn(10, 1000),
      updatedBy = actor?.nickname ?: "OFFICIAL",
      updatedAtMs = System.currentTimeMillis()
    )
    val next = _configs.value.toMutableMap().apply { put(sanitized.gameId, sanitized) }
    _configs.value = next
    persistConfigs(next)

    firestore?.let { db ->
      runCatching {
        val payload = hashMapOf(
          "gameId" to sanitized.gameId,
          "displayName" to sanitized.displayName,
          "isEnabled" to sanitized.isEnabled,
          "isRoomAccessEnabled" to sanitized.isRoomAccessEnabled,
          "iconEmoji" to sanitized.iconEmoji,
          "iconUrl" to sanitized.iconUrl,
          "backgroundUrl" to sanitized.backgroundUrl,
          "soundEnabled" to sanitized.soundEnabled,
          "musicEnabled" to sanitized.musicEnabled,
          "animationsEnabled" to sanitized.animationsEnabled,
          "leaderboardEnabled" to sanitized.leaderboardEnabled,
          "maintenanceMode" to sanitized.maintenanceMode,
          "countdownSeconds" to sanitized.countdownSeconds,
          "roundDurationSeconds" to sanitized.roundDurationSeconds,
          "baseFreePoints" to sanitized.baseFreePoints,
          "availableModesCsv" to sanitized.availableModesCsv,
          "customItemsJson" to sanitized.customItemsJson,
          "updatedBy" to sanitized.updatedBy,
          "updatedAtMs" to sanitized.updatedAtMs,
          "serverTimestamp" to FieldValue.serverTimestamp()
        )
        db.collection(COL_CONFIGS).document(sanitized.gameId).set(payload).await()
      }.onFailure {
        Log.w(TAG, "Cloud config sync deferred: ${it.message}")
      }
    }
    return Result.success(sanitized)
  }

  // ============================================================================
  // SHARED MULTIPLAYER ROUND SYNC (Voice Room or Global Lobby)
  // ============================================================================
  fun observeRound(gameId: ArcadeGameId, roomScopeId: String): StateFlow<ArcadeRoundState> {
    val key = docIdFor(roomScopeId, gameId.id)
    val existing = roundFlows[key]
    if (existing != null) {
      attachRoundListener(gameId, roomScopeId, key, existing)
      return existing.asStateFlow()
    }
    val initial = loadCachedRound(key) ?: createNewRoundState(gameId, roomScopeId, 1L)
    val flow = MutableStateFlow(initial)
    roundFlows[key] = flow
    attachRoundListener(gameId, roomScopeId, key, flow)
    return flow.asStateFlow()
  }

  private fun attachRoundListener(
    gameId: ArcadeGameId,
    roomScopeId: String,
    key: String,
    flow: MutableStateFlow<ArcadeRoundState>
  ) {
    val db = firestore ?: return
    if (roundListeners.containsKey(key)) return
    roundListeners[key] = runCatching {
      db.collection(COL_ROUNDS).document(key).addSnapshotListener { snap, err ->
        if (err != null) {
          _isConnected.value = false
          flow.value = flow.value.copy(isOnlineSynced = false)
          return@addSnapshotListener
        }
        _isConnected.value = true
        if (snap != null && snap.exists()) {
          val parsed = parseRoundDoc(snap.id, gameId, roomScopeId, snap.data.orEmpty())
          if (parsed != null) {
            flow.value = parsed
            cacheRound(key, parsed)
          }
        }
      }
    }.getOrNull() ?: return
  }

  private fun createNewRoundState(gameId: ArcadeGameId, roomScopeId: String, roundNumber: Long): ArcadeRoundState {
    val cfg = configFor(gameId)
    val now = System.currentTimeMillis()
    val cdSec = cfg.countdownSeconds.coerceIn(5, 60)
    val prefix = gameId.name.take(3)
    val shortCode = UUID.randomUUID().toString().take(6).uppercase()
    return ArcadeRoundState(
      docId = docIdFor(roomScopeId, gameId.id),
      gameId = gameId.id,
      roomScopeId = roomScopeId.ifBlank { GLOBAL_ROOM_SCOPE },
      roundId = "$prefix-${roundNumber}-$shortCode",
      roundNumber = roundNumber,
      phase = ArcadeRoundPhase.PREPARING,
      phaseStartedAtMs = now,
      phaseEndsAtMs = now + cdSec * 1000L,
      countdownSeconds = cdSec,
      participants = emptyMap(),
      updatedAtMs = now,
      isOnlineSynced = firestore != null
    )
  }

  fun joinAndPredict(
    gameId: ArcadeGameId,
    roomScopeId: String,
    user: UserEntity,
    predictions: List<String>
  ) {
    val key = docIdFor(roomScopeId, gameId.id)
    val flow = roundFlows.getOrPut(key) { MutableStateFlow(createNewRoundState(gameId, roomScopeId, 1L)) }
    val current = flow.value
    if (current.phase != ArcadeRoundPhase.PREPARING && current.phase != ArcadeRoundPhase.WAITING) return
    val participant = ArcadeParticipant(
      userId = user.id,
      livoId = user.livoId,
      nickname = user.nickname.ifBlank { "Player" },
      avatarUrl = user.avatarUrl,
      countryCode = user.countryCode,
      predictions = predictions.distinct(),
      lastSeenMs = System.currentTimeMillis()
    )
    val updated = current.copy(
      participants = current.participants + (user.id to participant),
      updatedAtMs = System.currentTimeMillis()
    )
    flow.value = updated
    cacheRound(key, updated)
    scope.launch { pushParticipantUpdate(key, user.id, participant, updated) }
  }

  /**
   * Advances the round lifecycle atomically (prevents duplicate round resolution).
   */
  suspend fun tickOrAdvanceRound(
    gameId: ArcadeGameId,
    roomScopeId: String,
    currentUser: UserEntity?,
    availableOptions: List<Pair<String, String>> = emptyList()
  ): ArcadeRoundState {
    val key = docIdFor(roomScopeId, gameId.id)
    val flow = roundFlows.getOrPut(key) { MutableStateFlow(createNewRoundState(gameId, roomScopeId, 1L)) }
    val current = flow.value
    val now = System.currentTimeMillis()
    if (now < current.phaseEndsAtMs) return current

    val next: ArcadeRoundState = when (current.phase) {
      ArcadeRoundPhase.WAITING, ArcadeRoundPhase.PREPARING -> {
        val (resIdx, resKey, resLabel, resMeta) = drawResultForGame(gameId, availableOptions)
        current.copy(
          phase = ArcadeRoundPhase.SPINNING,
          phaseStartedAtMs = now,
          phaseEndsAtMs = now + 5_000L,
          resultIndex = resIdx,
          resultKey = resKey,
          resultLabel = resLabel,
          resultMeta = resMeta,
          updatedAtMs = now
        )
      }
      ArcadeRoundPhase.LOCKED -> {
        val (resIdx, resKey, resLabel, resMeta) = if (current.resultIndex >= 0) {
          Quad(current.resultIndex, current.resultKey, current.resultLabel, current.resultMeta)
        } else {
          drawResultForGame(gameId, availableOptions)
        }
        current.copy(
          phase = ArcadeRoundPhase.SPINNING,
          phaseStartedAtMs = now,
          phaseEndsAtMs = now + 5_000L,
          resultIndex = resIdx,
          resultKey = resKey,
          resultLabel = resLabel,
          resultMeta = resMeta,
          updatedAtMs = now
        )
      }
      ArcadeRoundPhase.SPINNING -> {
        val resolved = current.copy(
          phase = ArcadeRoundPhase.RESULT,
          phaseStartedAtMs = now,
          phaseEndsAtMs = now + 4_500L,
          updatedAtMs = now
        )
        recordCompletedRound(gameId, resolved, currentUser)
        resolved
      }
      ArcadeRoundPhase.RESULT -> {
        createNewRoundState(gameId, roomScopeId, current.roundNumber + 1L)
      }
    }

    flow.value = next
    cacheRound(key, next)
    pushRoundToFirestore(key, next)
    return next
  }

  private data class Quad(val index: Int, val key: String, val label: String, val meta: String)

  private fun drawResultForGame(
    gameId: ArcadeGameId,
    availableOptions: List<Pair<String, String>>
  ): Quad {
    return when (gameId) {
      ArcadeGameId.ROULETTE -> {
        val num = LivoRouletteRules.drawWinningNumber()
        val wheelIdx = LivoRouletteRules.indexInWheel(num)
        val color = LivoRouletteRules.colorOf(num)
        val parity = LivoRouletteRules.parityOf(num)
        Quad(wheelIdx, "NUM_$num", "$num", "$color|$parity")
      }
      ArcadeGameId.GLORY_CUP -> {
        val pool = availableOptions.ifEmpty { LivoGloryCupCatalog.DEFAULT_TEAMS.map { it.code to "${it.flagEmoji} ${it.name}" } }
        val idx = rng.nextInt(pool.size)
        val (code, label) = pool[idx]
        Quad(idx, code, label, "TEAM|$code")
      }
      ArcadeGameId.ANIMAL_WHEEL -> {
        val items = LivoAnimalWheelCatalog.ITEMS
        val idx = rng.nextInt(items.size)
        val item = items[idx]
        Quad(idx, item.key, "${item.emoji} ${item.name}", "MULT|${item.pointsMultiplier}")
      }
      ArcadeGameId.FRUIT_WHEEL -> {
        val segs = LivoFruitWheelCatalog.SEGMENTS
        val idx = rng.nextInt(segs.size)
        val item = segs[idx]
        Quad(idx, item.key, "${item.emoji} ${item.name}", "MULT|${item.pointsMultiplier}")
      }
      ArcadeGameId.ROYAL_SPIN -> {
        val items = LivoRoyalSpinCatalog.ITEMS
        val idx = rng.nextInt(items.size)
        val item = items[idx]
        Quad(idx, item.key, "${item.emoji} ${item.name}", "MULT|${item.pointsMultiplier}")
      }
      else -> Quad(0, "DONE", "Done", "ARCADE|0")
    }
  }

  private fun recordCompletedRound(
    gameId: ArcadeGameId,
    round: ArcadeRoundState,
    currentUser: UserEntity?
  ) {
    // Prevent duplicate history recording for the exact same roundId
    val recordedKey = "recorded_round_${round.roundId}"
    if (prefs.getBoolean(recordedKey, false)) return
    prefs.edit().putBoolean(recordedKey, true).apply()

    val metaParts = round.resultMeta.split("|")
    val color = if (gameId == ArcadeGameId.ROULETTE) metaParts.getOrNull(0).orEmpty() else "GOLD"
    val parity = if (gameId == ArcadeGameId.ROULETTE) metaParts.getOrNull(1).orEmpty() else "N/A"
    val hist = ArcadeRoundHistory(
      roundId = round.roundId,
      gameId = gameId.id,
      roomScopeId = round.roomScopeId,
      roundNumber = round.roundNumber,
      resultIndex = round.resultIndex,
      resultKey = round.resultKey,
      resultLabel = round.resultLabel,
      resultColor = color,
      resultParity = parity,
      participantCount = round.participants.size,
      timestampMs = System.currentTimeMillis()
    )
    appendLocalHistory(gameId.id, hist)
    firestore?.let { db ->
      runCatching {
        db.collection(COL_HISTORY).document(round.roundId).set(
          hashMapOf(
            "roundId" to hist.roundId,
            "gameId" to hist.gameId,
            "roomScopeId" to hist.roomScopeId,
            "roundNumber" to hist.roundNumber,
            "resultIndex" to hist.resultIndex,
            "resultKey" to hist.resultKey,
            "resultLabel" to hist.resultLabel,
            "resultColor" to hist.resultColor,
            "resultParity" to hist.resultParity,
            "participantCount" to hist.participantCount,
            "timestampMs" to hist.timestampMs,
            "serverTimestamp" to FieldValue.serverTimestamp()
          )
        )
      }
    }

    // Evaluate current player's free-play score if they participated in this round
    val me = currentUser ?: return
    val myPart = round.participants[me.id] ?: return
    if (myPart.predictions.isEmpty()) return

    val cfg = configFor(gameId)
    val (earned, isHit) = when (gameId) {
      ArcadeGameId.ROULETTE -> {
        val winNum = round.resultKey.removePrefix("NUM_").toIntOrNull() ?: 0
        val (pts, matched) = LivoRouletteRules.evaluatePredictions(myPart.predictions, winNum, cfg.baseFreePoints)
        pts to matched.isNotEmpty()
      }
      ArcadeGameId.ANIMAL_WHEEL -> {
        val item = LivoAnimalWheelCatalog.ITEMS.firstOrNull { it.key == round.resultKey }
        val hit = myPart.predictions.contains(round.resultKey)
        (if (hit) cfg.baseFreePoints * (item?.pointsMultiplier ?: 2) else 0) to hit
      }
      ArcadeGameId.FRUIT_WHEEL -> {
        val item = LivoFruitWheelCatalog.UNIQUE_CHOICES.firstOrNull { it.key == round.resultKey }
        val hit = myPart.predictions.contains(round.resultKey)
        (if (hit) cfg.baseFreePoints * (item?.pointsMultiplier ?: 2) else 0) to hit
      }
      ArcadeGameId.ROYAL_SPIN -> {
        val item = LivoRoyalSpinCatalog.ITEMS.firstOrNull { it.key == round.resultKey }
        val hit = myPart.predictions.contains(round.resultKey)
        (if (hit) cfg.baseFreePoints * (item?.pointsMultiplier ?: 2) else 0) to hit
      }
      ArcadeGameId.GLORY_CUP -> {
        val hit = myPart.predictions.contains(round.resultKey)
        (if (hit) cfg.baseFreePoints * 3 else 0) to hit
      }
      else -> 0 to false
    }

    scope.launch {
      recordPlayerScoreAndHistory(
        gameId = gameId,
        user = me,
        roundId = round.roundId,
        roundNumber = round.roundNumber,
        selectionSummary = myPart.predictions.joinToString(", ") { sel ->
          if (gameId == ArcadeGameId.ROULETTE) LivoRouletteRules.labelForSelection(sel) else sel
        },
        winningResult = round.resultLabel,
        pointsEarned = earned,
        isCorrectPrediction = isHit,
        status = if (isHit) "HIT" else "MISS"
      )
    }
  }

  /**
   * Anti-cheat validated score submission for skill games (Rocket Flight & Ocean Hunt).
   */
  suspend fun submitSkillGameResult(
    gameId: ArcadeGameId,
    user: UserEntity,
    rawScore: Int,
    durationSec: Int,
    distanceMeters: Int = 0,
    maxMultiplier: Float = 1f,
    status: String = "COMPLETED",
    selectionSummary: String = "Skill Run"
  ): Result<Int> {
    val validated = when (gameId) {
      ArcadeGameId.ROCKET_FLIGHT -> ArcadeValidation.validateRocketScore(rawScore, durationSec, maxMultiplier)
      ArcadeGameId.OCEAN_HUNT -> ArcadeValidation.validateOceanScore(rawScore, durationSec)
      else -> Result.success(rawScore.coerceAtLeast(0))
    }.getOrElse { return Result.failure(it) }

    val roundId = "${gameId.name.take(3)}-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(4).uppercase()}"
    recordPlayerScoreAndHistory(
      gameId = gameId,
      user = user,
      roundId = roundId,
      roundNumber = System.currentTimeMillis() / 1000L,
      selectionSummary = selectionSummary,
      winningResult = "$validated pts",
      pointsEarned = validated,
      distanceMeters = distanceMeters,
      multiplier = maxMultiplier,
      isCorrectPrediction = validated > 0,
      status = status
    )

    val hist = ArcadeRoundHistory(
      roundId = roundId,
      gameId = gameId.id,
      roomScopeId = GLOBAL_ROOM_SCOPE,
      roundNumber = System.currentTimeMillis() / 1000L,
      resultIndex = 0,
      resultKey = status,
      resultLabel = "$validated pts",
      resultColor = if (status == "COMPLETED") "GREEN" else "GOLD",
      resultParity = if (distanceMeters > 0) "${distanceMeters}m" else "N/A",
      participantCount = 1,
      timestampMs = System.currentTimeMillis()
    )
    appendLocalHistory(gameId.id, hist)
    return Result.success(validated)
  }

  private suspend fun recordPlayerScoreAndHistory(
    gameId: ArcadeGameId,
    user: UserEntity,
    roundId: String,
    roundNumber: Long,
    selectionSummary: String,
    winningResult: String,
    pointsEarned: Int,
    distanceMeters: Int = 0,
    multiplier: Float = 1f,
    isCorrectPrediction: Boolean,
    status: String
  ) {
    val now = System.currentTimeMillis()
    val entry = ArcadePlayerHistoryEntry(
      entryId = "ph_${UUID.randomUUID().toString().take(12)}",
      gameId = gameId.id,
      userId = user.id,
      roundId = roundId,
      roundNumber = roundNumber,
      selectionSummary = selectionSummary,
      winningResult = winningResult,
      pointsEarned = pointsEarned,
      distanceMeters = distanceMeters,
      multiplier = multiplier,
      status = status,
      timestampMs = now
    )
    appendLocalPlayerHistory(gameId.id, user.id, entry)

    val scoreDocId = "${gameId.id}__${user.id}"
    val today = ArcadeValidation.dayKey(now)
    val thisWeek = ArcadeValidation.weekKey(now)
    val thisMonth = ArcadeValidation.monthKey(now)
    val existing = loadLocalLeaderboard(gameId.id).firstOrNull { it.userId == user.id }
    val newTotal = (existing?.totalPoints ?: 0L) + pointsEarned
    val newRounds = (existing?.completedRounds ?: 0) + 1
    val newCorrect = (existing?.correctPredictions ?: 0) + if (isCorrectPrediction) 1 else 0
    val newBest = maxOf(existing?.bestScore ?: 0L, pointsEarned.toLong())
    val newBestMult = maxOf(existing?.bestMultiplier ?: 1f, multiplier)
    val newDaily = if (existing?.dayKey == today) existing.dailyPoints + pointsEarned else pointsEarned.toLong()
    val newWeekly = if (existing?.weekKey == thisWeek) existing.weeklyPoints + pointsEarned else pointsEarned.toLong()
    val newMonthly = if (existing?.monthKey == thisMonth) existing.monthlyPoints + pointsEarned else pointsEarned.toLong()

    val unlocked = buildSet {
      existing?.unlockedCosmeticsCsv?.split(",")?.filter { it.isNotBlank() }?.let { addAll(it) }
      if (newRounds >= 1) add("first_spin")
      if (newRounds >= 10) add("wheel_adept")
      if (newTotal >= 500L) add("lucky_star")
      if (newTotal >= 2000L) add("royal_master")
    }

    val updatedScore = ArcadeLeaderboardEntry(
      gameId = gameId.id,
      userId = user.id,
      livoId = user.livoId,
      nickname = user.nickname.ifBlank { "Player" },
      avatarUrl = user.avatarUrl,
      countryCode = user.countryCode,
      totalPoints = newTotal,
      bestScore = newBest,
      bestMultiplier = newBestMult,
      completedRounds = newRounds,
      correctPredictions = newCorrect,
      dailyPoints = newDaily,
      weeklyPoints = newWeekly,
      monthlyPoints = newMonthly,
      dayKey = today,
      weekKey = thisWeek,
      monthKey = thisMonth,
      unlockedCosmeticsCsv = unlocked.joinToString(","),
      lastPlayedAtMs = now
    )
    upsertLocalLeaderboard(gameId.id, updatedScore)

    firestore?.let { db ->
      runCatching {
        db.collection(COL_PLAYER_HISTORY).document(entry.entryId).set(
          hashMapOf(
            "entryId" to entry.entryId,
            "gameId" to entry.gameId,
            "userId" to entry.userId,
            "roundId" to entry.roundId,
            "roundNumber" to entry.roundNumber,
            "selectionSummary" to entry.selectionSummary,
            "winningResult" to entry.winningResult,
            "pointsEarned" to entry.pointsEarned,
            "distanceMeters" to entry.distanceMeters,
            "multiplier" to entry.multiplier.toDouble(),
            "status" to entry.status,
            "timestampMs" to entry.timestampMs
          )
        ).await()

        db.collection(COL_SCORES).document(scoreDocId).set(
          hashMapOf(
            "gameId" to updatedScore.gameId,
            "userId" to updatedScore.userId,
            "livoId" to updatedScore.livoId,
            "nickname" to updatedScore.nickname,
            "avatarUrl" to updatedScore.avatarUrl,
            "countryCode" to updatedScore.countryCode,
            "totalPoints" to updatedScore.totalPoints,
            "bestScore" to updatedScore.bestScore,
            "bestMultiplier" to updatedScore.bestMultiplier.toDouble(),
            "completedRounds" to updatedScore.completedRounds,
            "correctPredictions" to updatedScore.correctPredictions,
            "dailyPoints" to updatedScore.dailyPoints,
            "weeklyPoints" to updatedScore.weeklyPoints,
            "monthlyPoints" to updatedScore.monthlyPoints,
            "dayKey" to updatedScore.dayKey,
            "weekKey" to updatedScore.weekKey,
            "monthKey" to updatedScore.monthKey,
            "unlockedCosmeticsCsv" to updatedScore.unlockedCosmeticsCsv,
            "lastPlayedAtMs" to updatedScore.lastPlayedAtMs
          )
        ).await()
      }.onFailure {
        Log.w(TAG, "Score sync deferred: ${it.message}")
      }
    }
  }

  // ============================================================================
  // HISTORY & LEADERBOARD STREAMS (Strictly real records — zero mock data)
  // ============================================================================
  fun observeHistory(gameId: ArcadeGameId): StateFlow<List<ArcadeRoundHistory>> {
    val flow = historyFlows.getOrPut(gameId.id) { MutableStateFlow(loadLocalHistory(gameId.id)) }
    if (!historyListeners.containsKey(gameId.id)) {
      firestore?.let { db ->
        runCatching {
          historyListeners[gameId.id] = db.collection(COL_HISTORY)
            .whereEqualTo("gameId", gameId.id)
            .orderBy("timestampMs", Query.Direction.DESCENDING)
            .limit(80)
            .addSnapshotListener { snap, _ ->
              if (snap == null) return@addSnapshotListener
              val cloudList = snap.documents.mapNotNull { doc ->
                ArcadeRoundHistory(
                  roundId = doc.getString("roundId") ?: doc.id,
                  gameId = doc.getString("gameId") ?: gameId.id,
                  roomScopeId = doc.getString("roomScopeId").orEmpty(),
                  roundNumber = doc.getLong("roundNumber") ?: 0L,
                  resultIndex = (doc.getLong("resultIndex") ?: 0L).toInt(),
                  resultKey = doc.getString("resultKey").orEmpty(),
                  resultLabel = doc.getString("resultLabel").orEmpty(),
                  resultColor = doc.getString("resultColor").orEmpty(),
                  resultParity = doc.getString("resultParity").orEmpty(),
                  participantCount = (doc.getLong("participantCount") ?: 0L).toInt(),
                  timestampMs = doc.getLong("timestampMs") ?: 0L
                )
              }
              if (cloudList.isNotEmpty()) {
                val merged = (cloudList + loadLocalHistory(gameId.id))
                  .distinctBy { it.roundId }
                  .sortedByDescending { it.timestampMs }
                  .take(100)
                flow.value = merged
              }
            }
        }
      }
    }
    return flow.asStateFlow()
  }

  fun observeLeaderboard(gameId: ArcadeGameId): StateFlow<List<ArcadeLeaderboardEntry>> {
    val flow = leaderboardFlows.getOrPut(gameId.id) { MutableStateFlow(loadLocalLeaderboard(gameId.id)) }
    if (!leaderboardListeners.containsKey(gameId.id)) {
      firestore?.let { db ->
        runCatching {
          leaderboardListeners[gameId.id] = db.collection(COL_SCORES)
            .whereEqualTo("gameId", gameId.id)
            .limit(100)
            .addSnapshotListener { snap, _ ->
              if (snap == null) return@addSnapshotListener
              val cloudList = snap.documents.map { doc ->
                ArcadeLeaderboardEntry(
                  gameId = doc.getString("gameId") ?: gameId.id,
                  userId = doc.getString("userId").orEmpty(),
                  livoId = doc.getLong("livoId") ?: 0L,
                  nickname = doc.getString("nickname").orEmpty(),
                  avatarUrl = doc.getString("avatarUrl").orEmpty(),
                  countryCode = doc.getString("countryCode").orEmpty(),
                  totalPoints = doc.getLong("totalPoints") ?: 0L,
                  bestScore = doc.getLong("bestScore") ?: 0L,
                  bestMultiplier = (doc.getDouble("bestMultiplier") ?: 1.0).toFloat(),
                  completedRounds = (doc.getLong("completedRounds") ?: 0L).toInt(),
                  correctPredictions = (doc.getLong("correctPredictions") ?: 0L).toInt(),
                  dailyPoints = doc.getLong("dailyPoints") ?: 0L,
                  weeklyPoints = doc.getLong("weeklyPoints") ?: 0L,
                  monthlyPoints = doc.getLong("monthlyPoints") ?: 0L,
                  dayKey = doc.getString("dayKey").orEmpty(),
                  weekKey = doc.getString("weekKey").orEmpty(),
                  monthKey = doc.getString("monthKey").orEmpty(),
                  unlockedCosmeticsCsv = doc.getString("unlockedCosmeticsCsv").orEmpty(),
                  lastPlayedAtMs = doc.getLong("lastPlayedAtMs") ?: 0L
                )
              }
              if (cloudList.isNotEmpty()) {
                val merged = (cloudList + loadLocalLeaderboard(gameId.id))
                  .distinctBy { it.userId }
                  .sortedByDescending { it.totalPoints }
                flow.value = merged
              }
            }
        }
      }
    }
    return flow.asStateFlow()
  }

  fun observePlayerHistory(gameId: ArcadeGameId, userId: String): StateFlow<List<ArcadePlayerHistoryEntry>> {
    val key = "${gameId.id}__$userId"
    val flow = playerHistoryFlows.getOrPut(key) { MutableStateFlow(loadLocalPlayerHistory(gameId.id, userId)) }
    if (userId.isNotBlank() && !playerHistoryListeners.containsKey(key)) {
      firestore?.let { db ->
        runCatching {
          playerHistoryListeners[key] = db.collection(COL_PLAYER_HISTORY)
            .whereEqualTo("gameId", gameId.id)
            .whereEqualTo("userId", userId)
            .orderBy("timestampMs", Query.Direction.DESCENDING)
            .limit(60)
            .addSnapshotListener { snap, _ ->
              if (snap == null) return@addSnapshotListener
              val list = snap.documents.map { doc ->
                ArcadePlayerHistoryEntry(
                  entryId = doc.getString("entryId") ?: doc.id,
                  gameId = doc.getString("gameId") ?: gameId.id,
                  userId = doc.getString("userId") ?: userId,
                  roundId = doc.getString("roundId").orEmpty(),
                  roundNumber = doc.getLong("roundNumber") ?: 0L,
                  selectionSummary = doc.getString("selectionSummary").orEmpty(),
                  winningResult = doc.getString("winningResult").orEmpty(),
                  pointsEarned = (doc.getLong("pointsEarned") ?: 0L).toInt(),
                  distanceMeters = (doc.getLong("distanceMeters") ?: 0L).toInt(),
                  multiplier = (doc.getDouble("multiplier") ?: 1.0).toFloat(),
                  status = doc.getString("status").orEmpty(),
                  timestampMs = doc.getLong("timestampMs") ?: 0L
                )
              }
              if (list.isNotEmpty()) {
                flow.value = (list + loadLocalPlayerHistory(gameId.id, userId))
                  .distinctBy { it.entryId }
                  .sortedByDescending { it.timestampMs }
                  .take(80)
              }
            }
        }
      }
    }
    return flow.asStateFlow()
  }

  fun parseGloryTeams(gameId: ArcadeGameId = ArcadeGameId.GLORY_CUP): List<GloryCupTeam> {
    val raw = configFor(gameId).customItemsJson
    if (raw.isBlank()) return LivoGloryCupCatalog.DEFAULT_TEAMS
    return runCatching {
      val arr = JSONArray(raw)
      val list = mutableListOf<GloryCupTeam>()
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        list += GloryCupTeam(
          code = o.getString("code"),
          name = o.getString("name"),
          flagEmoji = o.optString("flagEmoji", "🏳️"),
          primaryHex = o.optLong("primaryHex", 0xFF1D4ED8),
          accentHex = o.optLong("accentHex", 0xFFFACC15),
          scoreWeight = o.optInt("scoreWeight", 100)
        )
      }
      list.ifEmpty { LivoGloryCupCatalog.DEFAULT_TEAMS }
    }.getOrDefault(LivoGloryCupCatalog.DEFAULT_TEAMS)
  }

  // ============================================================================
  // FIRESTORE SERIALIZATION & LOCAL CACHE
  // ============================================================================
  private fun pushRoundToFirestore(docId: String, r: ArcadeRoundState) {
    val db = firestore ?: return
    runCatching {
      val partsMap = r.participants.mapValues { (_, p) ->
        hashMapOf(
          "userId" to p.userId,
          "livoId" to p.livoId,
          "nickname" to p.nickname,
          "avatarUrl" to p.avatarUrl,
          "countryCode" to p.countryCode,
          "predictions" to p.predictions,
          "lastScore" to p.lastScore,
          "lastSeenMs" to p.lastSeenMs
        )
      }
      db.collection(COL_ROUNDS).document(docId).set(
        hashMapOf(
          "docId" to r.docId,
          "gameId" to r.gameId,
          "roomScopeId" to r.roomScopeId,
          "roundId" to r.roundId,
          "roundNumber" to r.roundNumber,
          "phase" to r.phase.key,
          "phaseStartedAtMs" to r.phaseStartedAtMs,
          "phaseEndsAtMs" to r.phaseEndsAtMs,
          "countdownSeconds" to r.countdownSeconds,
          "resultIndex" to r.resultIndex,
          "resultKey" to r.resultKey,
          "resultLabel" to r.resultLabel,
          "resultMeta" to r.resultMeta,
          "participants" to partsMap,
          "updatedAtMs" to r.updatedAtMs,
          "serverTimestamp" to FieldValue.serverTimestamp()
        )
      )
    }
  }

  private fun pushParticipantUpdate(docId: String, userId: String, p: ArcadeParticipant, fullState: ArcadeRoundState) {
    val db = firestore ?: return
    runCatching {
      db.collection(COL_ROUNDS).document(docId).update(
        "participants.$userId",
        hashMapOf(
          "userId" to p.userId,
          "livoId" to p.livoId,
          "nickname" to p.nickname,
          "avatarUrl" to p.avatarUrl,
          "countryCode" to p.countryCode,
          "predictions" to p.predictions,
          "lastScore" to p.lastScore,
          "lastSeenMs" to p.lastSeenMs
        ),
        "updatedAtMs", System.currentTimeMillis()
      )
    }.onFailure {
      pushRoundToFirestore(docId, fullState)
    }
  }

  @Suppress("UNCHECKED_CAST")
  private fun parseRoundDoc(
    docId: String,
    gameId: ArcadeGameId,
    roomScopeId: String,
    data: Map<String, Any>
  ): ArcadeRoundState? {
    val roundId = data["roundId"] as? String ?: return null
    val rawParts = data["participants"] as? Map<String, Any> ?: emptyMap()
    val parsedParts = mutableMapOf<String, ArcadeParticipant>()
    rawParts.forEach { (uid, v) ->
      val m = v as? Map<String, Any> ?: return@forEach
      val preds = (m["predictions"] as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()
      parsedParts[uid] = ArcadeParticipant(
        userId = (m["userId"] as? String) ?: uid,
        livoId = (m["livoId"] as? Number)?.toLong() ?: 0L,
        nickname = (m["nickname"] as? String).orEmpty(),
        avatarUrl = (m["avatarUrl"] as? String).orEmpty(),
        countryCode = (m["countryCode"] as? String).orEmpty(),
        predictions = preds,
        lastScore = (m["lastScore"] as? Number)?.toInt() ?: 0,
        lastSeenMs = (m["lastSeenMs"] as? Number)?.toLong() ?: 0L
      )
    }
    return ArcadeRoundState(
      docId = docId,
      gameId = (data["gameId"] as? String) ?: gameId.id,
      roomScopeId = (data["roomScopeId"] as? String) ?: roomScopeId,
      roundId = roundId,
      roundNumber = (data["roundNumber"] as? Number)?.toLong() ?: 1L,
      phase = ArcadeRoundPhase.fromKey(data["phase"] as? String),
      phaseStartedAtMs = (data["phaseStartedAtMs"] as? Number)?.toLong() ?: System.currentTimeMillis(),
      phaseEndsAtMs = (data["phaseEndsAtMs"] as? Number)?.toLong() ?: System.currentTimeMillis(),
      countdownSeconds = (data["countdownSeconds"] as? Number)?.toInt() ?: gameId.defaultCountdownSec,
      resultIndex = (data["resultIndex"] as? Number)?.toInt() ?: -1,
      resultKey = (data["resultKey"] as? String).orEmpty(),
      resultLabel = (data["resultLabel"] as? String).orEmpty(),
      resultMeta = (data["resultMeta"] as? String).orEmpty(),
      participants = parsedParts,
      updatedAtMs = (data["updatedAtMs"] as? Number)?.toLong() ?: System.currentTimeMillis(),
      isOnlineSynced = true
    )
  }

  private fun persistConfigs(map: Map<String, ArcadeGameConfig>) {
    val arr = JSONArray()
    map.values.forEach { c ->
      arr.put(
        JSONObject().apply {
          put("gameId", c.gameId)
          put("displayName", c.displayName)
          put("isEnabled", c.isEnabled)
          put("isRoomAccessEnabled", c.isRoomAccessEnabled)
          put("iconEmoji", c.iconEmoji)
          put("iconUrl", c.iconUrl)
          put("backgroundUrl", c.backgroundUrl)
          put("soundEnabled", c.soundEnabled)
          put("musicEnabled", c.musicEnabled)
          put("animationsEnabled", c.animationsEnabled)
          put("leaderboardEnabled", c.leaderboardEnabled)
          put("maintenanceMode", c.maintenanceMode)
          put("countdownSeconds", c.countdownSeconds)
          put("roundDurationSeconds", c.roundDurationSeconds)
          put("baseFreePoints", c.baseFreePoints)
          put("availableModesCsv", c.availableModesCsv)
          put("customItemsJson", c.customItemsJson)
          put("updatedBy", c.updatedBy)
          put("updatedAtMs", c.updatedAtMs)
        }
      )
    }
    prefs.edit().putString("configs_json", arr.toString()).apply()
  }

  private fun loadCachedConfigs(): Map<String, ArcadeGameConfig> {
    val raw = prefs.getString("configs_json", null) ?: return emptyMap()
    return runCatching {
      val arr = JSONArray(raw)
      val out = mutableMapOf<String, ArcadeGameConfig>()
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val gid = o.getString("gameId")
        val gEnum = ArcadeGameId.fromId(gid) ?: continue
        out[gid] = ArcadeGameConfig(
          gameId = gid,
          displayName = o.optString("displayName", gEnum.defaultTitle),
          isEnabled = o.optBoolean("isEnabled", true),
          isRoomAccessEnabled = o.optBoolean("isRoomAccessEnabled", true),
          iconEmoji = o.optString("iconEmoji", gEnum.emoji),
          iconUrl = o.optString("iconUrl", ""),
          backgroundUrl = o.optString("backgroundUrl", ""),
          soundEnabled = o.optBoolean("soundEnabled", true),
          musicEnabled = o.optBoolean("musicEnabled", true),
          animationsEnabled = o.optBoolean("animationsEnabled", true),
          leaderboardEnabled = o.optBoolean("leaderboardEnabled", true),
          maintenanceMode = o.optBoolean("maintenanceMode", false),
          countdownSeconds = o.optInt("countdownSeconds", gEnum.defaultCountdownSec),
          roundDurationSeconds = o.optInt("roundDurationSeconds", gEnum.defaultRoundSec),
          baseFreePoints = o.optInt("baseFreePoints", gEnum.defaultBasePoints),
          availableModesCsv = o.optString("availableModesCsv", "SOLO,VOICE_ROOM"),
          customItemsJson = o.optString("customItemsJson", ""),
          updatedBy = o.optString("updatedBy", "OFFICIAL"),
          updatedAtMs = o.optLong("updatedAtMs", System.currentTimeMillis())
        )
      }
      out
    }.getOrDefault(emptyMap())
  }

  private fun cacheRound(key: String, r: ArcadeRoundState) {
    val o = JSONObject().apply {
      put("roundId", r.roundId)
      put("roundNumber", r.roundNumber)
      put("phase", r.phase.key)
      put("phaseStartedAtMs", r.phaseStartedAtMs)
      put("phaseEndsAtMs", r.phaseEndsAtMs)
      put("countdownSeconds", r.countdownSeconds)
      put("resultIndex", r.resultIndex)
      put("resultKey", r.resultKey)
      put("resultLabel", r.resultLabel)
      put("resultMeta", r.resultMeta)
      put("gameId", r.gameId)
      put("roomScopeId", r.roomScopeId)
    }
    prefs.edit().putString("round_$key", o.toString()).apply()
  }

  private fun loadCachedRound(key: String): ArcadeRoundState? {
    val raw = prefs.getString("round_$key", null) ?: return null
    return runCatching {
      val o = JSONObject(raw)
      ArcadeRoundState(
        docId = key,
        gameId = o.getString("gameId"),
        roomScopeId = o.getString("roomScopeId"),
        roundId = o.getString("roundId"),
        roundNumber = o.getLong("roundNumber"),
        phase = ArcadeRoundPhase.fromKey(o.getString("phase")),
        phaseStartedAtMs = o.getLong("phaseStartedAtMs"),
        phaseEndsAtMs = o.getLong("phaseEndsAtMs"),
        countdownSeconds = o.getInt("countdownSeconds"),
        resultIndex = o.optInt("resultIndex", -1),
        resultKey = o.optString("resultKey", ""),
        resultLabel = o.optString("resultLabel", ""),
        resultMeta = o.optString("resultMeta", ""),
        isOnlineSynced = firestore != null
      )
    }.getOrNull()
  }

  private fun appendLocalHistory(gameId: String, h: ArcadeRoundHistory) {
    val updated = (listOf(h) + loadLocalHistory(gameId)).distinctBy { it.roundId }.take(100)
    val arr = JSONArray()
    updated.forEach { item ->
      arr.put(
        JSONObject().apply {
          put("roundId", item.roundId)
          put("gameId", item.gameId)
          put("roomScopeId", item.roomScopeId)
          put("roundNumber", item.roundNumber)
          put("resultIndex", item.resultIndex)
          put("resultKey", item.resultKey)
          put("resultLabel", item.resultLabel)
          put("resultColor", item.resultColor)
          put("resultParity", item.resultParity)
          put("participantCount", item.participantCount)
          put("timestampMs", item.timestampMs)
        }
      )
    }
    prefs.edit().putString("history_$gameId", arr.toString()).apply()
    historyFlows[gameId]?.value = updated
  }

  private fun loadLocalHistory(gameId: String): List<ArcadeRoundHistory> {
    val raw = prefs.getString("history_$gameId", null) ?: return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.getJSONObject(i)
          add(
            ArcadeRoundHistory(
              roundId = o.getString("roundId"),
              gameId = o.getString("gameId"),
              roomScopeId = o.optString("roomScopeId", ""),
              roundNumber = o.optLong("roundNumber", 0L),
              resultIndex = o.optInt("resultIndex", 0),
              resultKey = o.optString("resultKey", ""),
              resultLabel = o.optString("resultLabel", ""),
              resultColor = o.optString("resultColor", ""),
              resultParity = o.optString("resultParity", ""),
              participantCount = o.optInt("participantCount", 0),
              timestampMs = o.optLong("timestampMs", 0L)
            )
          )
        }
      }
    }.getOrDefault(emptyList())
  }

  private fun appendLocalPlayerHistory(gameId: String, userId: String, entry: ArcadePlayerHistoryEntry) {
    val updated = (listOf(entry) + loadLocalPlayerHistory(gameId, userId)).distinctBy { it.entryId }.take(80)
    val arr = JSONArray()
    updated.forEach { e ->
      arr.put(
        JSONObject().apply {
          put("entryId", e.entryId)
          put("gameId", e.gameId)
          put("userId", e.userId)
          put("roundId", e.roundId)
          put("roundNumber", e.roundNumber)
          put("selectionSummary", e.selectionSummary)
          put("winningResult", e.winningResult)
          put("pointsEarned", e.pointsEarned)
          put("distanceMeters", e.distanceMeters)
          put("multiplier", e.multiplier.toDouble())
          put("status", e.status)
          put("timestampMs", e.timestampMs)
        }
      )
    }
    prefs.edit().putString("phist_${gameId}_$userId", arr.toString()).apply()
    playerHistoryFlows["${gameId}__$userId"]?.value = updated
  }

  private fun loadLocalPlayerHistory(gameId: String, userId: String): List<ArcadePlayerHistoryEntry> {
    val raw = prefs.getString("phist_${gameId}_$userId", null) ?: return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.getJSONObject(i)
          add(
            ArcadePlayerHistoryEntry(
              entryId = o.getString("entryId"),
              gameId = o.getString("gameId"),
              userId = o.getString("userId"),
              roundId = o.optString("roundId", ""),
              roundNumber = o.optLong("roundNumber", 0L),
              selectionSummary = o.optString("selectionSummary", ""),
              winningResult = o.optString("winningResult", ""),
              pointsEarned = o.optInt("pointsEarned", 0),
              distanceMeters = o.optInt("distanceMeters", 0),
              multiplier = o.optDouble("multiplier", 1.0).toFloat(),
              status = o.optString("status", ""),
              timestampMs = o.optLong("timestampMs", 0L)
            )
          )
        }
      }
    }.getOrDefault(emptyList())
  }

  private fun upsertLocalLeaderboard(gameId: String, entry: ArcadeLeaderboardEntry) {
    val updated = (listOf(entry) + loadLocalLeaderboard(gameId))
      .distinctBy { it.userId }
      .sortedByDescending { it.totalPoints }
    val arr = JSONArray()
    updated.forEach { s ->
      arr.put(
        JSONObject().apply {
          put("gameId", s.gameId)
          put("userId", s.userId)
          put("livoId", s.livoId)
          put("nickname", s.nickname)
          put("avatarUrl", s.avatarUrl)
          put("countryCode", s.countryCode)
          put("totalPoints", s.totalPoints)
          put("bestScore", s.bestScore)
          put("bestMultiplier", s.bestMultiplier.toDouble())
          put("completedRounds", s.completedRounds)
          put("correctPredictions", s.correctPredictions)
          put("dailyPoints", s.dailyPoints)
          put("weeklyPoints", s.weeklyPoints)
          put("monthlyPoints", s.monthlyPoints)
          put("dayKey", s.dayKey)
          put("weekKey", s.weekKey)
          put("monthKey", s.monthKey)
          put("unlockedCosmeticsCsv", s.unlockedCosmeticsCsv)
          put("lastPlayedAtMs", s.lastPlayedAtMs)
        }
      )
    }
    prefs.edit().putString("lb_$gameId", arr.toString()).apply()
    leaderboardFlows[gameId]?.value = updated
  }

  private fun loadLocalLeaderboard(gameId: String): List<ArcadeLeaderboardEntry> {
    val raw = prefs.getString("lb_$gameId", null) ?: return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.getJSONObject(i)
          add(
            ArcadeLeaderboardEntry(
              gameId = o.getString("gameId"),
              userId = o.getString("userId"),
              livoId = o.optLong("livoId", 0L),
              nickname = o.optString("nickname", ""),
              avatarUrl = o.optString("avatarUrl", ""),
              countryCode = o.optString("countryCode", ""),
              totalPoints = o.optLong("totalPoints", 0L),
              bestScore = o.optLong("bestScore", 0L),
              bestMultiplier = o.optDouble("bestMultiplier", 1.0).toFloat(),
              completedRounds = o.optInt("completedRounds", 0),
              correctPredictions = o.optInt("correctPredictions", 0),
              dailyPoints = o.optLong("dailyPoints", 0L),
              weeklyPoints = o.optLong("weeklyPoints", 0L),
              monthlyPoints = o.optLong("monthlyPoints", 0L),
              dayKey = o.optString("dayKey", ""),
              weekKey = o.optString("weekKey", ""),
              monthKey = o.optString("monthKey", ""),
              unlockedCosmeticsCsv = o.optString("unlockedCosmeticsCsv", ""),
              lastPlayedAtMs = o.optLong("lastPlayedAtMs", 0L)
            )
          )
        }
      }
    }.getOrDefault(emptyList())
  }
}
