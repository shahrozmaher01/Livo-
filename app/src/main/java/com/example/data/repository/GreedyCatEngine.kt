package com.example.data.repository

import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.remote.cloud.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

class GreedyCatEngine(
  private val database: LivoDatabase,
  private val getCurrentUser: () -> UserEntity?,
  private val onUserMutated: suspend (String) -> Unit,
  private val cloudWriters: () -> LivoCloudWriters? = { null }
) {
  private val dao = database.greedyCatDao()
  private val gamesDao = database.roomGamesDao()
  private val startedNotificationKeys = java.util.Collections.synchronizedSet(linkedSetOf<String>())

  companion object {
    const val GAME_ID = "greedy_cat"
    const val TOTAL_ROUNDS = 5
    const val MAX_MATCH_SCORE = 25_000
    const val SOLO_ROOM_KEY = ""
  }

  fun markStartNotified(roomId: String, sessionOrRunId: String) {
    if (roomId.isBlank() || sessionOrRunId.isBlank()) return
    synchronized(startedNotificationKeys) {
      startedNotificationKeys.add("$roomId::$sessionOrRunId")
      if (startedNotificationKeys.size > 200) {
        val it = startedNotificationKeys.iterator()
        if (it.hasNext()) { it.next(); it.remove() }
      }
    }
  }

  suspend fun notifyGreedyCatStarted(roomId: String, sessionOrRunId: String): Boolean =
    withContext(Dispatchers.IO) {
      if (roomId.isBlank() || sessionOrRunId.isBlank()) return@withContext false
      val actor = getCurrentUser() ?: return@withContext false
      val room = database.roomDao().getRoomById(roomId) ?: return@withContext false
      val key = "${room.id}::$sessionOrRunId"
      val added = synchronized(startedNotificationKeys) {
        val ok = startedNotificationKeys.add(key)
        if (ok && startedNotificationKeys.size > 200) {
          val it = startedNotificationKeys.iterator()
          if (it.hasNext()) { it.next(); it.remove() }
        }
        ok
      }
      if (!added) return@withContext false
      val msg = RoomMessageEntity(
        roomId = room.id,
        senderId = actor.id,
        senderName = actor.nickname,
        senderAvatar = actor.avatarUrl,
        senderLivoId = actor.livoId,
        messageType = "SYSTEM",
        content = "🐱 ${actor.nickname} started Greedy Cat!"
      )
      database.roomDao().insertRoomMessage(msg)
      cloudWriters()?.sendRoomMessage(msg)
      true
    }

  fun observeCatalogConfig(): Flow<RoomGameCatalogEntity?> =
    gamesDao.observeGameCatalog().map { list -> list.firstOrNull { it.gameId == GAME_ID } }

  fun observeAllStats(): Flow<List<GreedyCatPlayerStatsEntity>> = dao.observeAllPlayerStats()

  fun observePlayerStats(userId: String): Flow<GreedyCatPlayerStatsEntity?> = dao.observePlayerStats(userId)

  fun observeRecentScores(): Flow<List<GreedyCatScoreRecordEntity>> = dao.observeRecentScores()

  fun observeAchievements(): Flow<List<GreedyCatAchievementEntity>> = dao.observeAchievements()

  fun observeUserAchievements(userId: String): Flow<List<GreedyCatUserAchievementEntity>> =
    dao.observeUserAchievements(userId)

  fun observeOnlinePlayersCount(): Flow<Int> =
    database.userDao().observeAllUsers().map { users ->
      users.count { it.isOnline && !it.isBanned }.coerceAtLeast(if (getCurrentUser() != null) 1 else 0)
    }

  fun observeLeaderboard(period: GreedyCatRankingPeriod): Flow<List<GreedyCatLeaderboardEntry>> {
    return combine(dao.observeAllPlayerStats(), dao.observeRecentScores()) { stats, scores ->
      val now = System.currentTimeMillis()
      val dayKey = currentDayKey(now)
      val weekKey = currentWeekKey(now)
      val monthKey = currentMonthKey(now)

      when (period) {
        GreedyCatRankingPeriod.ALL_TIME -> {
          stats.filter { it.totalPoints > 0L }
            .sortedWith(compareByDescending<GreedyCatPlayerStatsEntity> { it.totalPoints }.thenByDescending { it.bestScore })
            .mapIndexed { idx, s ->
              GreedyCatLeaderboardEntry(
                rank = idx + 1,
                userId = s.userId,
                livoId = s.userLivoId,
                name = s.userName.ifBlank { "Player" },
                avatar = s.userAvatar,
                score = s.totalPoints,
                bestMatchScore = s.bestScore,
                gamesPlayed = s.gamesPlayed
              )
            }
        }
        GreedyCatRankingPeriod.DAILY,
        GreedyCatRankingPeriod.WEEKLY,
        GreedyCatRankingPeriod.MONTHLY -> {
          // Aggregate verified score ledger by period key and fall back to period counters on stats
          val periodRecords = scores.filter { rec ->
            when (period) {
              GreedyCatRankingPeriod.DAILY -> rec.periodDayKey == dayKey
              GreedyCatRankingPeriod.WEEKLY -> rec.periodWeekKey == weekKey
              GreedyCatRankingPeriod.MONTHLY -> rec.periodMonthKey == monthKey
              GreedyCatRankingPeriod.ALL_TIME -> true
            }
          }
          val statsByUser = stats.associateBy { it.userId }
          val aggregatedByUser = periodRecords.groupBy { it.userId }.mapValues { (uid, list) ->
            val sumPts = list.sumOf { it.pointsEarned.toLong() }
            val best = list.maxOfOrNull { it.score } ?: 0
            Triple(sumPts, best, list.first())
          }

          val allCandidateIds = (aggregatedByUser.keys + stats.map { it.userId }).distinct()
          allCandidateIds.mapNotNull { uid ->
            val s = statsByUser[uid]
            val agg = aggregatedByUser[uid]
            val statPeriodScore = when (period) {
              GreedyCatRankingPeriod.DAILY -> if (s?.dailyKey == dayKey) s.dailyPoints else 0L
              GreedyCatRankingPeriod.WEEKLY -> if (s?.weeklyKey == weekKey) s.weeklyPoints else 0L
              GreedyCatRankingPeriod.MONTHLY -> if (s?.monthlyKey == monthKey) s.monthlyPoints else 0L
              GreedyCatRankingPeriod.ALL_TIME -> s?.totalPoints ?: 0L
            }
            val scoreVal = maxOf(agg?.first ?: 0L, statPeriodScore)
            if (scoreVal <= 0L) return@mapNotNull null
            val sample = agg?.third
            GreedyCatLeaderboardEntry(
              rank = 0,
              userId = uid,
              livoId = s?.userLivoId ?: sample?.userLivoId ?: 0L,
              name = (s?.userName ?: sample?.userName ?: "Player").ifBlank { "Player" },
              avatar = s?.userAvatar?.ifBlank { sample?.userAvatar.orEmpty() } ?: sample?.userAvatar.orEmpty(),
              score = scoreVal,
              bestMatchScore = maxOf(s?.bestScore ?: 0, agg?.second ?: 0),
              gamesPlayed = s?.gamesPlayed ?: 1
            )
          }.sortedWith(compareByDescending<GreedyCatLeaderboardEntry> { it.score }.thenByDescending { it.bestMatchScore })
            .mapIndexed { idx, entry -> entry.copy(rank = idx + 1) }
        }
      }
    }
  }

  suspend fun ensureDefaultsSeeded() = withContext(Dispatchers.IO) {
    if (dao.getAchievements().isEmpty()) {
      dao.insertAchievements(
        listOf(
          GreedyCatAchievementEntity(
            achievementId = "gc_first_feast",
            title = "First Feast",
            description = "Complete your very first Greedy Cat round set.",
            iconEmoji = "🐱",
            targetType = GreedyCatAchievementTarget.GAMES_PLAYED.name,
            targetValue = 1,
            freeRewardLabel = "Meow Starter Badge",
            freeRewardPoints = 100,
            isEnabled = true,
            sortOrder = 1
          ),
          GreedyCatAchievementEntity(
            achievementId = "gc_score_1500",
            title = "Purr-fect Chef",
            description = "Score 1,500+ points in a single Greedy Cat game.",
            iconEmoji = "🍽️",
            targetType = GreedyCatAchievementTarget.BEST_SCORE.name,
            targetValue = 1500,
            freeRewardLabel = "Golden Whiskers Title",
            freeRewardPoints = 250,
            isEnabled = true,
            sortOrder = 2
          ),
          GreedyCatAchievementEntity(
            achievementId = "gc_combo_4",
            title = "Speedy Paws",
            description = "Build a 4× consecutive craving combo streak.",
            iconEmoji = "⚡",
            targetType = GreedyCatAchievementTarget.COMBO_STREAK.name,
            targetValue = 4,
            freeRewardLabel = "Catnip Crown Crest",
            freeRewardPoints = 300,
            isEnabled = true,
            sortOrder = 3
          ),
          GreedyCatAchievementEntity(
            achievementId = "gc_rounds_25",
            title = "Feast Master",
            description = "Clear 25 total Greedy Cat craving rounds.",
            iconEmoji = "🍓",
            targetType = GreedyCatAchievementTarget.ROUNDS_CLEARED.name,
            targetValue = 25,
            freeRewardLabel = "Royal Tabby Frame",
            freeRewardPoints = 500,
            isEnabled = true,
            sortOrder = 4
          ),
          GreedyCatAchievementEntity(
            achievementId = "gc_total_8000",
            title = "Grand Cat Gourmand",
            description = "Accumulate 8,000 lifetime Greedy Cat points.",
            iconEmoji = "👑",
            targetType = GreedyCatAchievementTarget.TOTAL_POINTS.name,
            targetValue = 8000,
            freeRewardLabel = "Diamond Collar Emblem",
            freeRewardPoints = 800,
            isEnabled = true,
            sortOrder = 5
          )
        )
      )
    }
  }

  // =========================================================================
  // Skill-Based Round Generation & Scoring Engine (Zero Gambling / Wagering)
  // =========================================================================
  fun generateTargetFoodsForRound(
    roundNumber: Int,
    wheelFoods: List<GreedyCatFood> = GreedyCatFood.entries,
    random: Random = Random.Default
  ): List<GreedyCatFood> {
    val count = when {
      roundNumber <= 1 -> 1
      roundNumber <= 3 -> 2
      else -> 3
    }.coerceAtMost(wheelFoods.size)
    return wheelFoods.shuffled(random).take(count)
  }

  fun getRoundDurationSeconds(roundNumber: Int): Int = when {
    roundNumber <= 1 -> 18
    roundNumber <= 3 -> 20
    else -> 22
  }

  fun evaluateRound(
    roundNumber: Int,
    targetFoods: List<GreedyCatFood>,
    selectedFoods: List<GreedyCatFood>,
    secondsRemaining: Int,
    totalRoundSeconds: Int,
    previousCombo: Int,
    wheelBonusMultiplier: Int = 1
  ): GreedyCatRoundEvaluation {
    if (targetFoods.isEmpty()) {
      return GreedyCatRoundEvaluation(
        roundNumber = roundNumber,
        isSuccess = false,
        isExactOrder = false,
        isBonusDish = false,
        basePoints = 0,
        comboBonus = 0,
        speedBonus = 0,
        multiplierBonus = 0,
        totalRoundPoints = 0,
        feedbackTitle = "Round Skipped",
        feedbackDetail = "No craving items queued."
      )
    }

    val targetCounts = targetFoods.groupingBy { it }.eachCount()
    val selectedCounts = selectedFoods.groupingBy { it }.eachCount()
    val isCompleteMatch = selectedCounts == targetCounts

    if (isCompleteMatch) {
      val nextCombo = previousCombo + 1
      val basePoints = selectedFoods.sumOf { it.basePoints }
      val isExactOrder = selectedFoods == targetFoods && targetFoods.size > 1
      val exactBonus = if (isExactOrder) 80 * roundNumber else 0
      val comboBonus = nextCombo * 45
      val clampedSeconds = secondsRemaining.coerceIn(0, totalRoundSeconds.coerceAtLeast(1))
      val speedBonus = clampedSeconds * 12
      val isBonusDish = selectedFoods.contains(GreedyCatFood.GOLDEN_SALAD) || selectedFoods.contains(GreedyCatFood.SUSHI_FISH)
      val safeMultiplier = wheelBonusMultiplier.coerceIn(1, 3)
      val multiplierBonus = if (safeMultiplier > 1) ((basePoints * (safeMultiplier - 1)) / 2) else 0
      val total = (basePoints + exactBonus + comboBonus + speedBonus + multiplierBonus).coerceIn(50, 5000)

      val title = when {
        isExactOrder && safeMultiplier > 1 -> "Golden Feast x$safeMultiplier!"
        isExactOrder -> "Exact Order Purr-fect!"
        nextCombo >= 3 -> "Combo x$nextCombo Feast!"
        else -> "Yummy! Cat is Happy!"
      }
      val detail = "+$basePoints base" +
        (if (comboBonus > 0) " • +$comboBonus combo" else "") +
        (if (speedBonus > 0) " • +$speedBonus speed" else "") +
        (if (exactBonus > 0) " • +$exactBonus exact order" else "") +
        (if (multiplierBonus > 0) " • +$multiplierBonus spin boost" else "")

      return GreedyCatRoundEvaluation(
        roundNumber = roundNumber,
        isSuccess = true,
        isExactOrder = isExactOrder,
        isBonusDish = isBonusDish,
        basePoints = basePoints,
        comboBonus = comboBonus,
        speedBonus = speedBonus,
        multiplierBonus = multiplierBonus,
        totalRoundPoints = total,
        feedbackTitle = title,
        feedbackDetail = detail
      )
    }

    // Check partial match when player picked some right items without complete order
    val overlap = targetCounts.entries.sumOf { (food, needed) ->
      minOf(needed, selectedCounts[food] ?: 0)
    }
    val wrongPicks = (selectedFoods.size - overlap).coerceAtLeast(0)
    if (overlap > 0 && wrongPicks == 0) {
      val partialPts = overlap * 55
      return GreedyCatRoundEvaluation(
        roundNumber = roundNumber,
        isSuccess = false,
        isExactOrder = false,
        isBonusDish = false,
        basePoints = partialPts,
        comboBonus = 0,
        speedBonus = 0,
        multiplierBonus = 0,
        totalRoundPoints = partialPts,
        feedbackTitle = "Almost There!",
        feedbackDetail = "Matched $overlap/${targetFoods.size} cravings (+$partialPts pts)"
      )
    }

    return GreedyCatRoundEvaluation(
      roundNumber = roundNumber,
      isSuccess = false,
      isExactOrder = false,
      isBonusDish = false,
      basePoints = 0,
      comboBonus = 0,
      speedBonus = 0,
      multiplierBonus = 0,
      totalRoundPoints = 0,
      feedbackTitle = "Oops! Wrong Dish",
      feedbackDetail = "Greedy Cat wanted ${targetFoods.joinToString(" ") { it.emoji }}"
    )
  }

  // =========================================================================
  // Session Recovery (Resume interrupted match seamlessly)
  // =========================================================================
  suspend fun saveActiveRun(run: GreedyCatActiveRunEntity) = withContext(Dispatchers.IO) {
    val clean = run.copy(updatedAt = System.currentTimeMillis())
    dao.upsertActiveRun(clean)
    if (clean.roomId.isBlank()) {
      cloudWriters()?.syncGreedyCatActiveRun(clean)
    }
  }

  suspend fun getRecoverableRun(userId: String, roomId: String = SOLO_ROOM_KEY): GreedyCatActiveRunEntity? =
    withContext(Dispatchers.IO) {
      val run = dao.getActiveRun(userId, roomId) ?: return@withContext null
      // Expire stale recovery snapshots older than 2 hours
      if (System.currentTimeMillis() - run.updatedAt > 2 * 60 * 60 * 1000L) {
        dao.deleteActiveRun(run.runId)
        null
      } else {
        run
      }
    }

  suspend fun clearActiveRun(runId: String, userId: String) = withContext(Dispatchers.IO) {
    dao.deleteActiveRun(runId)
    cloudWriters()?.deleteGreedyCatActiveRun(userId, runId)
  }

  // =========================================================================
  // Match Completion, Idempotent Score Persistence & Free Achievement Rewards
  // =========================================================================
  suspend fun submitCompletedMatch(
    idempotencyKey: String,
    sessionId: String,
    roomId: String,
    totalScore: Int,
    roundsCleared: Int,
    hitsCount: Int,
    attemptsCount: Int,
    maxCombo: Int,
    roundSummaryText: String
  ): Result<GreedyCatMatchSummary> = withContext(Dispatchers.IO) {
    ensureDefaultsSeeded()
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val cleanKey = idempotencyKey.trim().ifBlank { "gc_${UUID.randomUUID().toString().replace("-", "").take(16)}" }

    // Idempotency check: prevent duplicate score submissions if retried
    val existingRecord = dao.getScoreRecordById(cleanKey)
    if (existingRecord != null) {
      val existingStats = dao.getPlayerStats(actor.id) ?: GreedyCatPlayerStatsEntity(
        userId = actor.id,
        userLivoId = actor.livoId,
        userName = actor.nickname,
        userAvatar = actor.avatarUrl
      )
      return@withContext Result.success(
        GreedyCatMatchSummary(
          record = existingRecord,
          updatedStats = existingStats,
          newlyUnlockedAchievements = emptyList(),
          xpAwarded = 0L,
          freeRewardSummary = existingRecord.freeRewardGranted
        )
      )
    }

    val safeScore = totalScore.coerceIn(0, MAX_MATCH_SCORE)
    val safeRounds = roundsCleared.coerceIn(0, TOTAL_ROUNDS)
    val safeMaxCombo = maxCombo.coerceIn(0, TOTAL_ROUNDS)
    val safeAccuracy = if (attemptsCount > 0) ((hitsCount * 100) / attemptsCount).coerceIn(0, 100) else 0

    val now = System.currentTimeMillis()
    val dayKey = currentDayKey(now)
    val weekKey = currentWeekKey(now)
    val monthKey = currentMonthKey(now)

    val prevStats = dao.getPlayerStats(actor.id) ?: GreedyCatPlayerStatsEntity(
      userId = actor.id,
      userLivoId = actor.livoId,
      userName = actor.nickname,
      userAvatar = actor.avatarUrl
    )

    val preBonusDaily = (if (prevStats.dailyKey == dayKey) prevStats.dailyPoints else 0L) + safeScore
    val preBonusWeekly = (if (prevStats.weeklyKey == weekKey) prevStats.weeklyPoints else 0L) + safeScore
    val preBonusMonthly = (if (prevStats.monthlyKey == monthKey) prevStats.monthlyPoints else 0L) + safeScore

    val tentativeStats = prevStats.copy(
      userLivoId = actor.livoId,
      userName = actor.nickname,
      userAvatar = actor.avatarUrl,
      gamesPlayed = prevStats.gamesPlayed + 1,
      gamesWon = prevStats.gamesWon + if (safeRounds >= 3) 1 else 0,
      bestScore = maxOf(prevStats.bestScore, safeScore),
      totalPoints = prevStats.totalPoints + safeScore,
      roundsCompleted = prevStats.roundsCompleted + safeRounds,
      maxComboAchieved = maxOf(prevStats.maxComboAchieved, safeMaxCombo),
      dailyPoints = preBonusDaily,
      weeklyPoints = preBonusWeekly,
      monthlyPoints = preBonusMonthly,
      dailyKey = dayKey,
      weeklyKey = weekKey,
      monthlyKey = monthKey,
      lastPlayedAt = now,
      updatedAt = now
    )

    // Evaluate achievements & non-monetary free rewards (badges/titles/bonus points only, NEVER coins/cash)
    val allAchievements = dao.getAchievements().filter { it.isEnabled }
    val existingProgressByAch = dao.getUserAchievements(actor.id).associateBy { it.achievementId }
    val newlyUnlocked = mutableListOf<GreedyCatAchievementEntity>()
    var achievementBonusPoints = 0
    val unlockedIds = prevStats.unlockedAchievementsCsv
      .split(",")
      .map { it.trim() }
      .filter { it.isNotBlank() }
      .toMutableSet()

    allAchievements.forEach { ach ->
      val currentProgress = when (runCatching { GreedyCatAchievementTarget.valueOf(ach.targetType) }.getOrNull()) {
        GreedyCatAchievementTarget.GAMES_PLAYED -> tentativeStats.gamesPlayed
        GreedyCatAchievementTarget.BEST_SCORE -> tentativeStats.bestScore
        GreedyCatAchievementTarget.TOTAL_POINTS -> tentativeStats.totalPoints.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        GreedyCatAchievementTarget.ROUNDS_CLEARED -> tentativeStats.roundsCompleted
        GreedyCatAchievementTarget.COMBO_STREAK -> tentativeStats.maxComboAchieved
        null -> 0
      }
      val wasUnlocked = existingProgressByAch[ach.achievementId]?.isUnlocked == true || unlockedIds.contains(ach.achievementId)
      val nowUnlocked = wasUnlocked || currentProgress >= ach.targetValue
      if (!wasUnlocked && nowUnlocked) {
        newlyUnlocked += ach
        unlockedIds += ach.achievementId
        achievementBonusPoints += ach.freeRewardPoints.coerceIn(0, 2000)
      }
      val progressRow = GreedyCatUserAchievementEntity(
        id = "${actor.id}__${ach.achievementId}",
        userId = actor.id,
        achievementId = ach.achievementId,
        progressValue = currentProgress,
        isUnlocked = nowUnlocked,
        isRewardClaimed = nowUnlocked,
        unlockedAt = if (nowUnlocked) (existingProgressByAch[ach.achievementId]?.unlockedAt?.takeIf { it > 0L } ?: now) else 0L,
        updatedAt = now
      )
      dao.upsertUserAchievement(progressRow)
      cloudWriters()?.syncGreedyCatUserProgress(actor.id, progressRow)
    }

    val freeRewardLabel = when {
      newlyUnlocked.isNotEmpty() -> newlyUnlocked.joinToString(" + ") { "${it.iconEmoji} ${it.freeRewardLabel}" }
      safeRounds >= 4 -> "🌟 Purr Master Star Bonus"
      safeRounds >= 2 -> "🐾 Cat Treat Appreciation"
      else -> "🎮 Casual Play XP"
    }

    val finalStats = tentativeStats.copy(
      totalPoints = tentativeStats.totalPoints + achievementBonusPoints,
      dailyPoints = tentativeStats.dailyPoints + achievementBonusPoints,
      weeklyPoints = tentativeStats.weeklyPoints + achievementBonusPoints,
      monthlyPoints = tentativeStats.monthlyPoints + achievementBonusPoints,
      unlockedAchievementsCsv = unlockedIds.joinToString(","),
      freeRewardsClaimedCount = prevStats.freeRewardsClaimedCount + newlyUnlocked.size + 1,
      updatedAt = now
    )
    dao.upsertPlayerStats(finalStats)

    val record = GreedyCatScoreRecordEntity(
      recordId = cleanKey,
      sessionId = sessionId.ifBlank { cleanKey },
      roomId = roomId,
      userId = actor.id,
      userLivoId = actor.livoId,
      userName = actor.nickname,
      userAvatar = actor.avatarUrl,
      gameId = GAME_ID,
      score = safeScore,
      pointsEarned = safeScore + achievementBonusPoints,
      roundsCleared = safeRounds,
      accuracyPercent = safeAccuracy,
      maxCombo = safeMaxCombo,
      periodDayKey = dayKey,
      periodWeekKey = weekKey,
      periodMonthKey = monthKey,
      freeRewardGranted = freeRewardLabel,
      summaryText = roundSummaryText.ifBlank { "Cleared $safeRounds/$TOTAL_ROUNDS rounds • Score $safeScore pts" },
      timestamp = now
    )
    dao.insertScoreRecord(record)

    // Non-monetary XP reward (strictly XP, zero coin wagering/gambling)
    val catalog = gamesDao.getGameById(GAME_ID)
    val xpReward = if (catalog?.rewardEnabled != false) {
      (catalog?.rewardXpPerPlay ?: 35L).coerceIn(0L, 250L) + (safeRounds * 5L)
    } else 0L

    if (xpReward > 0L) {
      val freshUser = database.userDao().getUserById(actor.id) ?: actor
      val newXp = freshUser.experiencePoints + xpReward
      val newLevel = (freshUser.level + (if (newXp / 500L > freshUser.experiencePoints / 500L) 1 else 0)).coerceIn(1, 200)
      val updatedUser = freshUser.copy(experiencePoints = newXp, level = newLevel)
      database.userDao().insertUser(updatedUser)
      cloudWriters()?.updateUserProfiles(updatedUser)
      onUserMutated(actor.id)
    }

    val roomEntity = if (roomId.isNotBlank()) database.roomDao().getRoomById(roomId) else null
    val historyEntry = GameHistoryEntity(
      id = "gh_$cleanKey",
      sessionId = record.sessionId,
      roomId = roomId.ifBlank { "lobby" },
      roomTitle = roomEntity?.title ?: "Game Lobby",
      gameId = GAME_ID,
      gameName = catalog?.name ?: "Greedy Cat",
      participantIdsCsv = actor.id,
      winnerId = actor.id,
      winnerName = actor.nickname,
      rewardCoinsAwarded = 0L, // Zero gambling coins
      summaryText = "Score $safeScore pts ($safeRounds/$TOTAL_ROUNDS rounds) • $freeRewardLabel",
      timestamp = now
    )
    gamesDao.insertHistory(historyEntry)
    cloudWriters()?.syncGameHistory(historyEntry)

    // RoomGamesEngine.finalizeAndDistributeRewards posts the room summary for active "game_*" room sessions.
    if (roomEntity != null && !sessionId.startsWith("game_")) {
      val roomMsg = RoomMessageEntity(
        roomId = roomEntity.id,
        senderId = actor.id,
        senderName = actor.nickname,
        senderAvatar = actor.avatarUrl,
        senderLivoId = actor.livoId,
        messageType = "SYSTEM",
        content = "🐱 ${actor.nickname} scored $safeScore pts in Greedy Cat ($safeRounds/$TOTAL_ROUNDS rounds)!"
      )
      database.roomDao().insertRoomMessage(roomMsg)
      cloudWriters()?.sendRoomMessage(roomMsg)
    }

    cloudWriters()?.syncGreedyCatStats(finalStats)
    cloudWriters()?.syncGreedyCatScoreRecord(record)

    Result.success(
      GreedyCatMatchSummary(
        record = record,
        updatedStats = finalStats,
        newlyUnlockedAchievements = newlyUnlocked,
        xpAwarded = xpReward,
        freeRewardSummary = freeRewardLabel
      )
    )
  }

  // =========================================================================
  // Official Admin Achievement & Reward Configuration
  // =========================================================================
  suspend fun officialUpsertAchievement(achievement: GreedyCatAchievementEntity): Result<GreedyCatAchievementEntity> =
    withContext(Dispatchers.IO) {
      val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      if (actor.role != UserRole.OFFICIAL && !actor.isSuperOfficialAdmin()) {
        return@withContext Result.failure(IllegalStateException("Only Official Admin can manage Greedy Cat achievements."))
      }
      val clean = achievement.copy(
        achievementId = achievement.achievementId.trim().ifBlank { "gc_ach_${UUID.randomUUID().toString().take(8)}" },
        targetValue = achievement.targetValue.coerceAtLeast(1),
        freeRewardPoints = achievement.freeRewardPoints.coerceIn(0, 2000),
        updatedAt = System.currentTimeMillis()
      )
      dao.upsertAchievement(clean)
      cloudWriters()?.syncGreedyCatAchievement(clean)
      Result.success(clean)
    }

  suspend fun officialDeleteAchievement(achievementId: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      if (actor.role != UserRole.OFFICIAL && !actor.isSuperOfficialAdmin()) {
        return@withContext Result.failure(IllegalStateException("Only Official Admin can remove achievements."))
      }
      dao.deleteAchievement(achievementId)
      cloudWriters()?.deleteGreedyCatAchievement(achievementId)
      Result.success(Unit)
    }

  // =========================================================================
  // Calendar Period Keys
  // =========================================================================
  fun currentDayKey(nowMillis: Long = System.currentTimeMillis()): String {
    val c = Calendar.getInstance().apply { timeInMillis = nowMillis }
    return String.format(Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
  }

  fun currentWeekKey(nowMillis: Long = System.currentTimeMillis()): String {
    val c = Calendar.getInstance().apply { timeInMillis = nowMillis }
    return String.format(Locale.US, "%04d-W%02d", c.get(Calendar.YEAR), c.get(Calendar.WEEK_OF_YEAR))
  }

  fun currentMonthKey(nowMillis: Long = System.currentTimeMillis()): String {
    val c = Calendar.getInstance().apply { timeInMillis = nowMillis }
    return String.format(Locale.US, "%04d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1)
  }
}
