package com.example.data.repository

import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.remote.cloud.LivoCloudWriters
import com.example.data.remote.cloud.*
import com.example.ui.components.WealthCharmBadgeCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class CharmWealthLevelEngine(
  private val database: LivoDatabase,
  private val assetsEngine: ManagerAssetsEngine,
  private val getCurrentUser: () -> UserEntity?,
  private val cloudWriters: () -> LivoCloudWriters
) {
  private val dao = database.platformUpgradeDao()

  private val _dualLevelUpEvents = MutableSharedFlow<DualLevelUpEvent>(extraBufferCapacity = 16)
  val dualLevelUpEvents: SharedFlow<DualLevelUpEvent> = _dualLevelUpEvents.asSharedFlow()

  fun observeTierConfigs(systemType: String): Flow<List<LevelTierConfigEntity>> = dao.observeLevelTierConfigs(systemType)
  fun observeSettings(): Flow<LevelSystemSettingsEntity> = dao.observeLevelSystemSettings().map { it ?: LevelSystemSettingsEntity() }
  fun observeUserProgress(userId: String): Flow<UserLevelProgressEntity> =
    dao.observeUserLevelProgress(userId).map { it ?: UserLevelProgressEntity(userId = userId) }
  fun observeAllProgressMap(): Flow<Map<String, UserLevelProgressEntity>> =
    dao.observeAllUserLevelProgress().map { list -> list.associateBy { it.userId } }
  fun observeTopCharmProgress(): Flow<List<UserLevelProgressEntity>> = dao.observeTopCharmProgress()
  fun observeTopWealthProgress(): Flow<List<UserLevelProgressEntity>> = dao.observeTopWealthProgress()
  fun observeUserLevelHistory(userId: String): Flow<List<LevelHistoryEntryEntity>> = dao.observeUserLevelHistory(userId)
  fun observeAllLevelHistory(): Flow<List<LevelHistoryEntryEntity>> = dao.observeAllLevelHistory()
  fun observeAllRewards(): Flow<List<LevelRewardEntity>> = dao.observeAllLevelRewards()
  fun observeUserRewardUnlocks(userId: String): Flow<List<UserLevelRewardUnlockEntity>> = dao.observeUserRewardUnlocks(userId)

  suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
    if (dao.getLevelSystemSettings() == null) {
      dao.upsertLevelSystemSettings(LevelSystemSettingsEntity())
    }
    val expectedLv100 = CoinEconomyRules.cumulativeCoinsForLevel(100)
    val charmConfigs = dao.observeLevelTierConfigs("CHARM").firstOrNull().orEmpty()
    if (charmConfigs.size < 100 || charmConfigs.firstOrNull { it.level == 100 }?.requiredPoints != expectedLv100) {
      dao.upsertLevelTierConfigs(generate100LevelConfigs("CHARM"))
    }
    val wealthConfigs = dao.observeLevelTierConfigs("WEALTH").firstOrNull().orEmpty()
    if (wealthConfigs.size < 100 || wealthConfigs.firstOrNull { it.level == 100 }?.requiredPoints != expectedLv100) {
      dao.upsertLevelTierConfigs(generate100LevelConfigs("WEALTH"))
    }
    if (dao.observeAllLevelRewards().firstOrNull().isNullOrEmpty()) {
      val starterRewards = listOf(
        LevelRewardEntity("rew_charm_10", "CHARM", 10, "FRAME", "frm_neon_cyber", "Charm Lv.10 Neon Halo", "Unlocked at Charm Level 10"),
        LevelRewardEntity("rew_charm_30", "CHARM", 30, "SOUND_WAVE", "wave_royal_gold", "Charm Lv.30 Golden Voice Wave", "Unlocked at Charm Level 30"),
        LevelRewardEntity("rew_charm_50", "CHARM", 50, "BUBBLE", "bbl_rose_silk", "Charm Lv.50 Rose Velvet Bubble", "Unlocked at Charm Level 50"),
        LevelRewardEntity("rew_wealth_10", "WEALTH", 10, "BUBBLE", "bbl_golden_star", "Wealth Lv.10 Golden Star Bubble", "Unlocked at Wealth Level 10"),
        LevelRewardEntity("rew_wealth_40", "WEALTH", 40, "FRAME", "frm_royal_gold", "Wealth Lv.40 Royal Sovereign Frame", "Unlocked at Wealth Level 40"),
        LevelRewardEntity("rew_wealth_80", "WEALTH", 80, "BADGE", "bdg_vip_diamond", "Wealth Lv.80 Diamond Patron Badge", "Unlocked at Wealth Level 80")
      )
      dao.upsertLevelRewards(starterRewards)
    }
  }

  private fun generate100LevelConfigs(systemType: String): List<LevelTierConfigEntity> {
    return (1..100).map { lvl ->
      val req = CoinEconomyRules.cumulativeCoinsForLevel(lvl)
      val (tierName, icon, primary, secondary) = tierPaletteForLevel(lvl, systemType)
      LevelTierConfigEntity(
        configId = "${systemType}_$lvl",
        systemType = systemType,
        level = lvl,
        requiredPoints = req,
        tierName = tierName,
        badgeIcon = icon,
        primaryColorHex = primary,
        secondaryColorHex = secondary
      )
    }
  }

  fun tierPaletteForLevel(level: Int, systemType: String): TierVisualSpec {
    val tier = WealthCharmBadgeCatalog.tierFor(level, systemType)
    return TierVisualSpec(
      tierName = tier.tierName,
      badgeIcon = tier.legacyEmoji,
      primaryColorHex = tier.primaryHex,
      secondaryColorHex = tier.secondaryHex
    )
  }

  fun calculateLevelFromExp(
    exp: Long,
    configs: List<LevelTierConfigEntity>,
    maxLevel: Int = 100
  ): Int {
    val safeExp = exp.coerceAtLeast(0L)
    val safeMax = maxLevel.coerceIn(1, 100)
    if (configs.isNotEmpty()) {
      return (configs.filter { it.level <= safeMax && it.requiredPoints <= safeExp }
        .maxOfOrNull { it.level } ?: 1).coerceIn(1, safeMax)
    }
    var resolved = 1
    for (lvl in 1..safeMax) {
      if (WealthCharmBadgeCatalog.requiredExpForLevel(lvl) <= safeExp) {
        resolved = lvl
      } else {
        break
      }
    }
    return resolved
  }

  data class TierVisualSpec(
    val tierName: String,
    val badgeIcon: String,
    val primaryColorHex: Long,
    val secondaryColorHex: Long
  )

  suspend fun recordValidGiftProgression(
    sender: UserEntity,
    receiver: UserEntity,
    coinsSpent: Long,
    giftTransactionId: String,
    giftStatus: String
  ) = withContext(Dispatchers.IO) {
    ensureSeeded()
    val settings = dao.getLevelSystemSettings() ?: LevelSystemSettingsEntity()
    if (settings.excludeRefundedGifts && giftStatus in setOf("CANCELLED", "REFUNDED", "FAILED")) {
      return@withContext
    }
    if (coinsSpent <= 0L) return@withContext

    val wealthDelta = (coinsSpent * settings.wealthPointsPerCoinSpent).toLong().coerceAtLeast(1L)
    applyPointsToUser(
      user = sender,
      systemType = "WEALTH",
      pointsDelta = wealthDelta,
      sourceType = "GIFT_SENT",
      referenceId = giftTransactionId,
      note = "Sent gift worth $coinsSpent coins",
      actorId = sender.id
    )

    val charmDelta = (coinsSpent * settings.charmPointsPerCoinReceived).toLong().coerceAtLeast(1L)
    applyPointsToUser(
      user = receiver,
      systemType = "CHARM",
      pointsDelta = charmDelta,
      sourceType = "GIFT_RECEIVED",
      referenceId = giftTransactionId,
      note = "Received gift worth $coinsSpent coins",
      actorId = sender.id
    )
  }

  suspend fun applyPointsToUser(
    user: UserEntity,
    systemType: String, // CHARM or WEALTH
    pointsDelta: Long,
    sourceType: String,
    referenceId: String,
    note: String,
    actorId: String
  ): Result<UserLevelProgressEntity> = withContext(Dispatchers.IO) {
    ensureSeeded()
    val settings = dao.getLevelSystemSettings() ?: LevelSystemSettingsEntity()
    val configs = dao.getLevelTierConfigs(systemType)
    val current = dao.getUserLevelProgress(user.id) ?: UserLevelProgressEntity(
      userId = user.id,
      userLivoId = user.livoId,
      userName = user.nickname,
      userAvatar = user.avatarUrl
    )

    if (sourceType != "ADMIN_ADJUST" && pointsDelta < 0L) {
      return@withContext Result.failure(SecurityException("Experience points cannot be reduced by client events."))
    }
    val oldPoints = if (systemType == "CHARM") current.charmPoints else current.wealthPoints
    val oldLevel = if (systemType == "CHARM") current.charmLevel else current.wealthLevel
    val newPoints = (oldPoints + pointsDelta).coerceAtLeast(0L)
    val maxLevel = settings.maxLevel.coerceIn(1, 100)
    val newLevel = calculateLevelFromExp(newPoints, configs, maxLevel)

    val now = System.currentTimeMillis()
    val updated = if (systemType == "CHARM") {
      current.copy(
        userLivoId = user.livoId,
        userName = user.nickname,
        userAvatar = user.avatarUrl,
        charmPoints = newPoints,
        charmLevel = newLevel,
        charmDailyPoints = (current.charmDailyPoints + pointsDelta).coerceAtLeast(0L),
        charmWeeklyPoints = (current.charmWeeklyPoints + pointsDelta).coerceAtLeast(0L),
        charmMonthlyPoints = (current.charmMonthlyPoints + pointsDelta).coerceAtLeast(0L),
        charmYearlyPoints = (current.charmYearlyPoints + pointsDelta).coerceAtLeast(0L),
        lastUpdatedMillis = now
      )
    } else {
      current.copy(
        userLivoId = user.livoId,
        userName = user.nickname,
        userAvatar = user.avatarUrl,
        wealthPoints = newPoints,
        wealthLevel = newLevel,
        wealthDailyPoints = (current.wealthDailyPoints + pointsDelta).coerceAtLeast(0L),
        wealthWeeklyPoints = (current.wealthWeeklyPoints + pointsDelta).coerceAtLeast(0L),
        wealthMonthlyPoints = (current.wealthMonthlyPoints + pointsDelta).coerceAtLeast(0L),
        wealthYearlyPoints = (current.wealthYearlyPoints + pointsDelta).coerceAtLeast(0L),
        lastUpdatedMillis = now
      )
    }

    dao.upsertUserLevelProgress(updated)
    dao.insertLevelHistoryEntry(
      LevelHistoryEntryEntity(
        userId = user.id,
        systemType = systemType,
        pointsDelta = pointsDelta,
        totalPointsAfter = newPoints,
        levelBefore = oldLevel,
        levelAfter = newLevel,
        sourceType = sourceType,
        referenceId = referenceId,
        note = note,
        actorId = actorId,
        timestamp = now
      )
    )
    cloudWriters().syncUserLevelProgress(updated)

    var unlockedRewardTitle = ""
    if (newLevel > oldLevel) {
      val rewards = dao.observeAllLevelRewards().firstOrNull().orEmpty()
        .filter { it.isEnabled && it.systemType == systemType && it.unlockLevel in (oldLevel + 1)..newLevel }
      for (rew in rewards) {
        dao.insertUserRewardUnlock(UserLevelRewardUnlockEntity(user.id, rew.rewardId, systemType, rew.unlockLevel, now))
        if (rew.rewardType in setOf("FRAME", "BUBBLE", "SOUND_WAVE", "BADGE")) {
          assetsEngine.assignDecorationToUser(user.id, rew.rewardType, rew.assetId, rew.rewardTitle, -1)
        }
        unlockedRewardTitle = rew.rewardTitle
      }
      if (settings.levelUpAnimationEnabled) {
        val spec = tierPaletteForLevel(newLevel, systemType)
        _dualLevelUpEvents.tryEmit(
          DualLevelUpEvent(
            userId = user.id,
            systemType = systemType,
            newLevel = newLevel,
            tierName = spec.tierName,
            badgeIcon = spec.badgeIcon,
            rewardUnlockedTitle = unlockedRewardTitle,
            timestamp = now
          )
        )
      }
      database.socialDao().insertNotification(
        NotificationEntity(
          userId = user.id,
          title = "$systemType Level $newLevel Reached!",
          content = if (unlockedRewardTitle.isNotBlank()) "You reached $systemType Lv.$newLevel and unlocked $unlockedRewardTitle!" else "Congratulations on reaching $systemType Level $newLevel!",
          type = "LEVEL"
        )
      )
    }

    Result.success(updated)
  }

  suspend fun adminAdjustPoints(
    targetUserId: String,
    systemType: String,
    delta: Long,
    reason: String
  ): Result<String> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (actor.role != UserRole.OFFICIAL && actor.role != UserRole.SUPER_ADMIN && actor.role != UserRole.MANAGER) {
      return@withContext Result.failure(IllegalStateException("Unauthorized"))
    }
    val target = database.userDao().getUserById(targetUserId)
      ?: return@withContext Result.failure(IllegalArgumentException("User not found"))
    applyPointsToUser(target, systemType, delta, "ADMIN_ADJUST", "ADM_${System.currentTimeMillis()}", reason.ifBlank { "Manual admin adjustment" }, actor.id)
    Result.success("Adjusted $systemType points by $delta for ${target.nickname}")
  }

  suspend fun resetPeriodLeaderboard(period: String, systemType: String): Result<String> = withContext(Dispatchers.IO) {
    val all = dao.getAllUserLevelProgress()
    all.forEach { p ->
      val updated = when (systemType to period) {
        "CHARM" to "DAILY" -> p.copy(charmDailyPoints = 0L)
        "CHARM" to "WEEKLY" -> p.copy(charmWeeklyPoints = 0L)
        "CHARM" to "MONTHLY" -> p.copy(charmMonthlyPoints = 0L)
        "CHARM" to "YEARLY" -> p.copy(charmYearlyPoints = 0L)
        "WEALTH" to "DAILY" -> p.copy(wealthDailyPoints = 0L)
        "WEALTH" to "WEEKLY" -> p.copy(wealthWeeklyPoints = 0L)
        "WEALTH" to "MONTHLY" -> p.copy(wealthMonthlyPoints = 0L)
        "WEALTH" to "YEARLY" -> p.copy(wealthYearlyPoints = 0L)
        else -> p
      }
      dao.upsertUserLevelProgress(updated)
    }
    Result.success("Reset $period $systemType rankings")
  }

  suspend fun updateTierThreshold(systemType: String, level: Int, newThreshold: Long, rewardSummary: String = ""): Result<String> =
    withContext(Dispatchers.IO) {
      val configs = dao.getLevelTierConfigs(systemType)
      val existing = configs.find { it.level == level }
        ?: return@withContext Result.failure(IllegalArgumentException("Level $level not found"))
      val updated = existing.copy(requiredPoints = newThreshold.coerceAtLeast(0L), rewardSummary = rewardSummary)
      dao.upsertLevelTierConfig(updated)
      Result.success("Updated $systemType Lv.$level requirement to $newThreshold")
    }

  suspend fun saveSettings(settings: LevelSystemSettingsEntity): Result<String> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser()
    val updated = settings.copy(updatedBy = actor?.nickname ?: "OFFICIAL", updatedAt = System.currentTimeMillis())
    dao.upsertLevelSystemSettings(updated)
    Result.success("Level rules saved")
  }

  suspend fun saveReward(reward: LevelRewardEntity): Result<String> = withContext(Dispatchers.IO) {
    dao.upsertLevelReward(reward)
    Result.success("Level reward saved")
  }

  suspend fun exportLevelReportJson(): String = withContext(Dispatchers.IO) {
    val all = dao.getAllUserLevelProgress()
    val root = JSONObject()
    root.put("generatedAt", System.currentTimeMillis())
    val arr = JSONArray()
    all.forEach { u ->
      arr.put(JSONObject().apply {
        put("userId", u.userId)
        put("livoId", u.userLivoId)
        put("userName", u.userName)
        put("charmLevel", u.charmLevel)
        put("charmPoints", u.charmPoints)
        put("wealthLevel", u.wealthLevel)
        put("wealthPoints", u.wealthPoints)
      })
    }
    root.put("records", arr)
    root.toString(2)
  }
}
