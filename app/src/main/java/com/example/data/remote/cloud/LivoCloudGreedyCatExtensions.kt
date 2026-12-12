package com.example.data.remote.cloud

import com.example.data.model.*
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

// ============================================================================
// Cloud Writers & Real-Time Listeners for Greedy Cat Mini-Game Collections
// ============================================================================

suspend fun LivoCloudWriters.syncGreedyCatStats(stats: GreedyCatPlayerStatsEntity): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  val uid = authUidPublic() ?: return Result.success(Unit)
  val targetId = cleanIdPublic(stats.userId)
  if (uid != targetId && !isOfficialAuthEmail()) return Result.success(Unit)
  val ref = firestore.collection("greedy_cat_stats").document(targetId)
  return try {
    ref.set(
      mapOf(
        "userId" to targetId,
        "userLivoId" to stats.userLivoId,
        "userName" to stats.userName.take(80),
        "userAvatar" to stats.userAvatar.take(300_000),
        "gamesPlayed" to stats.gamesPlayed,
        "gamesWon" to stats.gamesWon,
        "bestScore" to stats.bestScore,
        "totalPoints" to stats.totalPoints,
        "roundsCompleted" to stats.roundsCompleted,
        "maxComboAchieved" to stats.maxComboAchieved,
        "unlockedAchievementsCsv" to stats.unlockedAchievementsCsv.take(2000),
        "freeRewardsClaimedCount" to stats.freeRewardsClaimedCount,
        "dailyPoints" to stats.dailyPoints,
        "weeklyPoints" to stats.weeklyPoints,
        "monthlyPoints" to stats.monthlyPoints,
        "dailyKey" to stats.dailyKey.take(24),
        "weeklyKey" to stats.weeklyKey.take(24),
        "monthlyKey" to stats.monthlyKey.take(24),
        "lastPlayedAt" to stats.lastPlayedAt,
        "updatedAt" to FieldValue.serverTimestamp()
      )
    ).await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.WRITE, ref.path)
    Result.failure(e)
  }
}

suspend fun LivoCloudWriters.syncGreedyCatScoreRecord(record: GreedyCatScoreRecordEntity): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  val uid = authUidPublic() ?: return Result.success(Unit)
  val cleanUserId = cleanIdPublic(record.userId)
  if (uid != cleanUserId && !isOfficialAuthEmail()) return Result.success(Unit)
  val cleanRecordId = cleanIdPublic(record.recordId)
  val ref = firestore.collection("greedy_cat_scores").document(cleanRecordId)
  return try {
    if (ref.get().await().exists()) return Result.success(Unit)
    ref.set(
      mapOf(
        "recordId" to cleanRecordId,
        "sessionId" to record.sessionId.take(128),
        "roomId" to record.roomId.take(128),
        "userId" to cleanUserId,
        "userLivoId" to record.userLivoId,
        "userName" to record.userName.take(80),
        "userAvatar" to record.userAvatar.take(300_000),
        "gameId" to record.gameId.take(64),
        "score" to record.score,
        "pointsEarned" to record.pointsEarned,
        "roundsCleared" to record.roundsCleared,
        "accuracyPercent" to record.accuracyPercent,
        "maxCombo" to record.maxCombo,
        "periodDayKey" to record.periodDayKey.take(24),
        "periodWeekKey" to record.periodWeekKey.take(24),
        "periodMonthKey" to record.periodMonthKey.take(24),
        "freeRewardGranted" to record.freeRewardGranted.take(160),
        "summaryText" to record.summaryText.take(240),
        "timestampMillis" to record.timestamp,
        "createdAt" to FieldValue.serverTimestamp()
      )
    ).await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.CREATE, ref.path)
    Result.failure(e)
  }
}

suspend fun LivoCloudWriters.syncGreedyCatAchievement(achievement: GreedyCatAchievementEntity): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  authUidPublic() ?: return Result.success(Unit)
  val id = cleanIdPublic(achievement.achievementId)
  val ref = firestore.collection("greedy_cat_achievements").document(id)
  return try {
    ref.set(
      mapOf(
        "achievementId" to id,
        "title" to achievement.title.take(80),
        "description" to achievement.description.take(240),
        "iconEmoji" to achievement.iconEmoji.take(16),
        "targetType" to achievement.targetType.take(40),
        "targetValue" to achievement.targetValue,
        "freeRewardLabel" to achievement.freeRewardLabel.take(120),
        "freeRewardPoints" to achievement.freeRewardPoints,
        "isEnabled" to achievement.isEnabled,
        "sortOrder" to achievement.sortOrder,
        "updatedAt" to FieldValue.serverTimestamp()
      )
    ).await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.WRITE, ref.path)
    Result.failure(e)
  }
}

suspend fun LivoCloudWriters.deleteGreedyCatAchievement(achievementId: String): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  authUidPublic() ?: return Result.success(Unit)
  val ref = firestore.collection("greedy_cat_achievements").document(cleanIdPublic(achievementId))
  return try {
    ref.delete().await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.DELETE, ref.path)
    Result.failure(e)
  }
}

suspend fun LivoCloudWriters.syncGreedyCatUserProgress(
  userId: String,
  progress: GreedyCatUserAchievementEntity
): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  val uid = authUidPublic() ?: return Result.success(Unit)
  val targetUid = cleanIdPublic(userId)
  if (uid != targetUid && !isOfficialAuthEmail()) return Result.success(Unit)
  val achId = cleanIdPublic(progress.achievementId)
  val ref = firestore.collection("users").document(targetUid)
    .collection("greedy_cat_progress").document(achId)
  return try {
    ref.set(
      mapOf(
        "id" to progress.id,
        "userId" to targetUid,
        "achievementId" to achId,
        "progressValue" to progress.progressValue,
        "isUnlocked" to progress.isUnlocked,
        "isRewardClaimed" to progress.isRewardClaimed,
        "unlockedAt" to progress.unlockedAt,
        "updatedAt" to FieldValue.serverTimestamp()
      )
    ).await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.WRITE, ref.path)
    Result.failure(e)
  }
}

suspend fun LivoCloudWriters.syncGreedyCatActiveRun(run: GreedyCatActiveRunEntity): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  val uid = authUidPublic() ?: return Result.success(Unit)
  val targetUid = cleanIdPublic(run.userId)
  if (uid != targetUid) return Result.success(Unit)
  val ref = firestore.collection("users").document(targetUid)
    .collection("greedy_cat_sessions").document(cleanIdPublic(run.runId))
  return try {
    ref.set(
      mapOf(
        "runId" to run.runId,
        "userId" to targetUid,
        "roomId" to run.roomId,
        "currentRound" to run.currentRound,
        "totalRounds" to run.totalRounds,
        "totalScore" to run.totalScore,
        "comboStreak" to run.comboStreak,
        "maxCombo" to run.maxCombo,
        "hitsCount" to run.hitsCount,
        "attemptsCount" to run.attemptsCount,
        "targetFoodsCsv" to run.targetFoodsCsv,
        "selectedFoodsCsv" to run.selectedFoodsCsv,
        "roundSecondsRemaining" to run.roundSecondsRemaining,
        "status" to run.status,
        "updatedAtMillis" to run.updatedAt,
        "updatedAt" to FieldValue.serverTimestamp()
      )
    ).await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.WRITE, ref.path)
    Result.failure(e)
  }
}

suspend fun LivoCloudWriters.deleteGreedyCatActiveRun(userId: String, runId: String): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  val uid = authUidPublic() ?: return Result.success(Unit)
  val targetUid = cleanIdPublic(userId)
  if (uid != targetUid) return Result.success(Unit)
  val ref = firestore.collection("users").document(targetUid)
    .collection("greedy_cat_sessions").document(cleanIdPublic(runId))
  return try {
    ref.delete().await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.DELETE, ref.path)
    Result.failure(e)
  }
}

fun LivoCloudSyncEngine.attachGreedyCatListeners(uid: String) {
  val firestore = firestoreOrNull() ?: return
  val dao = upgradeDatabase.greedyCatDao()

  fun DocumentSnapshot.str(k: String, d: String = ""): String = getString(k) ?: d
  fun DocumentSnapshot.lng(k: String, d: Long = 0L): Long = (get(k) as? Number)?.toLong() ?: d
  fun DocumentSnapshot.intVal(k: String, d: Int = 0): Int = (get(k) as? Number)?.toInt() ?: d
  fun DocumentSnapshot.boolVal(k: String, d: Boolean = false): Boolean = getBoolean(k) ?: d

  addUpgradeRegistration(
    firestore.collection("greedy_cat_stats").addSnapshotListener { snaps, err ->
      if (err != null) {
        handleFirestoreError(err, OperationType.LIST, "greedy_cat_stats")
        return@addSnapshotListener
      }
      if (snaps == null) return@addSnapshotListener
      upgradeSyncScope.launch {
        snaps.documents.forEach { d ->
          val userId = d.str("userId", d.id)
          if (userId.isNotBlank()) {
            dao.upsertPlayerStats(
              GreedyCatPlayerStatsEntity(
                userId = userId,
                userLivoId = d.lng("userLivoId"),
                userName = d.str("userName", "Player"),
                userAvatar = d.str("userAvatar"),
                gamesPlayed = d.intVal("gamesPlayed"),
                gamesWon = d.intVal("gamesWon"),
                bestScore = d.intVal("bestScore"),
                totalPoints = d.lng("totalPoints"),
                roundsCompleted = d.intVal("roundsCompleted"),
                maxComboAchieved = d.intVal("maxComboAchieved"),
                unlockedAchievementsCsv = d.str("unlockedAchievementsCsv"),
                freeRewardsClaimedCount = d.intVal("freeRewardsClaimedCount"),
                dailyPoints = d.lng("dailyPoints"),
                weeklyPoints = d.lng("weeklyPoints"),
                monthlyPoints = d.lng("monthlyPoints"),
                dailyKey = d.str("dailyKey"),
                weeklyKey = d.str("weeklyKey"),
                monthlyKey = d.str("monthlyKey"),
                lastPlayedAt = d.lng("lastPlayedAt"),
                updatedAt = d.timestampMillis("updatedAt")
              )
            )
          }
        }
      }
    }
  )

  addUpgradeRegistration(
    firestore.collection("greedy_cat_scores").addSnapshotListener { snaps, err ->
      if (err != null) {
        handleFirestoreError(err, OperationType.LIST, "greedy_cat_scores")
        return@addSnapshotListener
      }
      if (snaps == null) return@addSnapshotListener
      upgradeSyncScope.launch {
        snaps.documents.forEach { d ->
          val recId = d.str("recordId", d.id)
          val userId = d.str("userId")
          if (recId.isNotBlank() && userId.isNotBlank()) {
            dao.insertScoreRecord(
              GreedyCatScoreRecordEntity(
                recordId = recId,
                sessionId = d.str("sessionId", recId),
                roomId = d.str("roomId"),
                userId = userId,
                userLivoId = d.lng("userLivoId"),
                userName = d.str("userName", "Player"),
                userAvatar = d.str("userAvatar"),
                gameId = d.str("gameId", "greedy_cat"),
                score = d.intVal("score"),
                pointsEarned = d.intVal("pointsEarned"),
                roundsCleared = d.intVal("roundsCleared"),
                accuracyPercent = d.intVal("accuracyPercent"),
                maxCombo = d.intVal("maxCombo"),
                periodDayKey = d.str("periodDayKey"),
                periodWeekKey = d.str("periodWeekKey"),
                periodMonthKey = d.str("periodMonthKey"),
                freeRewardGranted = d.str("freeRewardGranted"),
                summaryText = d.str("summaryText"),
                timestamp = d.lng("timestampMillis", d.timestampMillis("createdAt"))
              )
            )
          }
        }
      }
    }
  )

  addUpgradeRegistration(
    firestore.collection("greedy_cat_achievements").addSnapshotListener { snaps, err ->
      if (err != null) {
        handleFirestoreError(err, OperationType.LIST, "greedy_cat_achievements")
        return@addSnapshotListener
      }
      if (snaps == null) return@addSnapshotListener
      upgradeSyncScope.launch {
        snaps.documents.forEach { d ->
          val achId = d.str("achievementId", d.id)
          if (achId.isNotBlank()) {
            dao.upsertAchievement(
              GreedyCatAchievementEntity(
                achievementId = achId,
                title = d.str("title", "Achievement"),
                description = d.str("description"),
                iconEmoji = d.str("iconEmoji", "🏆"),
                targetType = d.str("targetType", GreedyCatAchievementTarget.GAMES_PLAYED.name),
                targetValue = d.intVal("targetValue", 1),
                freeRewardLabel = d.str("freeRewardLabel"),
                freeRewardPoints = d.intVal("freeRewardPoints", 50),
                isEnabled = d.boolVal("isEnabled", true),
                sortOrder = d.intVal("sortOrder", 1),
                updatedAt = d.timestampMillis("updatedAt")
              )
            )
          }
        }
      }
    }
  )

  addUpgradeRegistration(
    firestore.collection("users").document(uid).collection("greedy_cat_progress")
      .addSnapshotListener { snaps, err ->
        if (err != null) {
          handleFirestoreError(err, OperationType.LIST, "users/$uid/greedy_cat_progress")
          return@addSnapshotListener
        }
        if (snaps == null) return@addSnapshotListener
        upgradeSyncScope.launch {
          snaps.documents.forEach { d ->
            val achId = d.str("achievementId", d.id)
            if (achId.isNotBlank()) {
              dao.upsertUserAchievement(
                GreedyCatUserAchievementEntity(
                  id = d.str("id", "${uid}__${achId}"),
                  userId = uid,
                  achievementId = achId,
                  progressValue = d.intVal("progressValue"),
                  isUnlocked = d.boolVal("isUnlocked"),
                  isRewardClaimed = d.boolVal("isRewardClaimed"),
                  unlockedAt = d.lng("unlockedAt"),
                  updatedAt = d.timestampMillis("updatedAt")
                )
              )
            }
          }
        }
      }
  )

  addUpgradeRegistration(
    firestore.collection("users").document(uid).collection("greedy_cat_sessions")
      .addSnapshotListener { snaps, err ->
        if (err != null) {
          handleFirestoreError(err, OperationType.LIST, "users/$uid/greedy_cat_sessions")
          return@addSnapshotListener
        }
        if (snaps == null) return@addSnapshotListener
        upgradeSyncScope.launch {
          snaps.documents.forEach { d ->
            val runId = d.str("runId", d.id)
            if (runId.isNotBlank()) {
              dao.upsertActiveRun(
                GreedyCatActiveRunEntity(
                  runId = runId,
                  userId = uid,
                  roomId = d.str("roomId"),
                  currentRound = d.intVal("currentRound", 1),
                  totalRounds = d.intVal("totalRounds", 5),
                  totalScore = d.intVal("totalScore"),
                  comboStreak = d.intVal("comboStreak"),
                  maxCombo = d.intVal("maxCombo"),
                  hitsCount = d.intVal("hitsCount"),
                  attemptsCount = d.intVal("attemptsCount"),
                  targetFoodsCsv = d.str("targetFoodsCsv"),
                  selectedFoodsCsv = d.str("selectedFoodsCsv"),
                  roundSecondsRemaining = d.intVal("roundSecondsRemaining", 20),
                  status = d.str("status", "ACTIVE"),
                  updatedAt = d.lng("updatedAtMillis", d.timestampMillis("updatedAt"))
                )
              )
            }
          }
        }
      }
  )
}
