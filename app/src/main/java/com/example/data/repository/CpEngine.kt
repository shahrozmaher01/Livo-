package com.example.data.repository

import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.remote.cloud.LivoCloudWriters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext

import com.example.data.remote.cloud.syncCpCardDesign
import com.example.data.remote.cloud.syncCpHeart
import com.example.data.remote.cloud.syncCpLevelDesign
import com.example.data.remote.cloud.deleteAssetDoc

class CpEngine(
  private val database: LivoDatabase,
  private val getCurrentUser: () -> UserEntity?,
  private val getPeriodStartMillis: (RankingPeriod, Long) -> Long,
  private val cloudWriters: () -> LivoCloudWriters? = { null }
) {
  private val dao = database.growthAndBannerDao()

  private val _levelUpEvents = MutableSharedFlow<CpLevelUpEvent>(extraBufferCapacity = 8)
  val levelUpEvents: SharedFlow<CpLevelUpEvent> = _levelUpEvents.asSharedFlow()

  suspend fun ensureDefaultsSeeded() = withContext(Dispatchers.IO) {
    val existingConfigs = dao.getCpLevelConfigs().associateBy { it.level }
    val needsResync = existingConfigs.isEmpty() ||
      existingConfigs[1]?.minCpThreshold != CpCatalog.defaultThresholds[0] ||
      existingConfigs[2]?.minCpThreshold != CpCatalog.defaultThresholds[1] ||
      existingConfigs[3]?.minCpThreshold != CpCatalog.defaultThresholds[2]
    if (needsResync) {
      val configs = CpCatalog.tiers.map { style ->
        CpLevelConfigEntity(
          level = style.level,
          title = style.title,
          minCpThreshold = style.minThreshold,
          badgeColorHex = style.primaryHex,
          accentColorHex = style.secondaryHex,
          badgeEmoji = style.badgeEmoji,
          perksDescription = style.perksSummary
        )
      }
      dao.insertCpLevelConfigs(configs)
    }
    if (dao.getCpSystemConfig() == null) {
      dao.upsertCpSystemConfig(CpSystemConfigEntity())
    }
    val existingDesigns = dao.getAllCpLevelDesigns()
    val existingByLevel = existingDesigns.associateBy { it.level }
    val missing = (1..10).filter { it !in existingByLevel }.map { lvl ->
      val style = CpCatalog.styleFor(lvl)
      CpLevelDesignEntity(
        level = lvl,
        levelTitle = "${style.title} Lv.$lvl",
        primaryColorHex = style.primaryHex,
        secondaryColorHex = style.secondaryHex,
        borderColorHex = if (lvl >= 7) 0xFFFACC15L else style.primaryHex,
        heartColorHex = 0xFFF43F5EL,
        glowColorHex = style.secondaryHex,
        textColorHex = 0xFFFFFFFFL,
        backgroundColorHex = 0xFF1F1638L,
        gradientStartHex = style.primaryHex,
        gradientEndHex = 0xFF130B24L,
        animationStyle = if (lvl >= 5) "GOLDEN_SHIMMER" else "SPARKLE_GLOW"
      )
    }
    if (missing.isNotEmpty()) {
      dao.insertCpLevelDesigns(missing)
    }
  }

  fun computeLevel(totalCp: Long, configs: List<CpLevelConfigEntity>, maxLevel: Int = CpCatalog.MAX_LEVEL): Int {
    val ceiling = maxLevel.coerceIn(1, CpCatalog.MAX_LEVEL)
    val validConfigs = configs.filter { it.level in 1..ceiling }.sortedBy { it.level }
    if (validConfigs.isEmpty()) {
      var lvl = 1
      CpCatalog.defaultThresholds.forEachIndexed { idx, threshold ->
        if (totalCp >= threshold) lvl = idx + 1
      }
      return lvl.coerceIn(1, ceiling)
    }
    var matched = 1
    validConfigs.forEach { cfg ->
      if (totalCp >= cfg.minCpThreshold) {
        matched = cfg.level
      }
    }
    return matched.coerceIn(1, ceiling)
  }

  fun observeCpProfile(userId: String): Flow<CpProfileEntity?> = dao.observeCpProfile(userId)
  fun observeAllCpProfiles(): Flow<List<CpProfileEntity>> = dao.observeAllCpProfiles()
  fun observeCpHistory(userId: String): Flow<List<CpHistoryEntity>> = dao.observeCpHistoryForUser(userId)
  fun observeCpLevelConfigs(): Flow<List<CpLevelConfigEntity>> = dao.observeCpLevelConfigs()
  fun observeCpAdminLogs(): Flow<List<CpAdminLogEntity>> = dao.observeCpAdminLogs()
  fun observeCpSystemConfig(): Flow<CpSystemConfigEntity> =
    dao.observeCpSystemConfig().map { it ?: CpSystemConfigEntity() }

  fun observeCpRankings(period: RankingPeriod): Flow<List<RankingItem>> {
    val periodStart = getPeriodStartMillis(period, System.currentTimeMillis())
    return combine(
      database.userDao().observeAllUsers(),
      dao.observeAllCpProfiles(),
      dao.observeCpHistorySince(periodStart),
      dao.observeCpLevelConfigs()
    ) { users, profiles, histories, configs ->
      val userMap = users.filter { !it.isBanned }.associateBy { it.id }
      val profileMap = profiles.associateBy { it.userId }

      val scoredList = if (period == RankingPeriod.ALL_TIME) {
        profiles.mapNotNull { cp ->
          val u = userMap[cp.userId] ?: return@mapNotNull null
          if (cp.totalCpPoints <= 0L) return@mapNotNull null
          Triple(u, cp.totalCpPoints, cp.cpLevel)
        }
      } else {
        histories.groupBy { it.receiverUserId }.mapNotNull { (receiverId, list) ->
          val u = userMap[receiverId] ?: return@mapNotNull null
          val periodCp = list.sumOf { it.cpEarned }
          if (periodCp <= 0L) return@mapNotNull null
          val profile = profileMap[receiverId]
          val lv = profile?.cpLevel ?: computeLevel(periodCp, configs)
          Triple(u, periodCp, lv)
        }
      }

      scoredList.sortedByDescending { it.second }.take(30).mapIndexed { idx, (u, score, cpLv) ->
        val style = CpCatalog.styleFor(cpLv)
        RankingItem(
          rank = idx + 1,
          entityId = u.id,
          numericId = u.livoId,
          name = u.nickname,
          avatarUrl = u.avatarUrl,
          score = score,
          level = cpLv,
          role = u.role,
          frameId = u.equippedFrameId,
          subtitle = "CP Lv.$cpLv • ${style.title}",
          secondaryMetric = cpLv.toLong()
        )
      }
    }.flowOn(Dispatchers.IO)
  }

  suspend fun recordVerifiedGiftCp(
    receiver: UserEntity,
    senderId: String,
    senderName: String,
    giftTransactionId: String,
    giftId: String,
    giftName: String,
    giftCoinValue: Long,
    isLuckyGift: Boolean
  ): CpProfileEntity? = withContext(Dispatchers.IO) {
    if (giftCoinValue <= 0L) return@withContext null
    ensureDefaultsSeeded()
    val sysCfg = dao.getCpSystemConfig() ?: CpSystemConfigEntity()
    if (!sysCfg.isCpEnabled) return@withContext dao.getCpProfile(receiver.id)
    if (!sysCfg.countSelfGifts && receiver.id == senderId) {
      return@withContext dao.getCpProfile(receiver.id)
    }

    // Idempotency guard so duplicate gift tx never inflates CP
    if (dao.getCpHistoryByGiftTx(giftTransactionId) != null) {
      return@withContext dao.getCpProfile(receiver.id)
    }

    val perCoin = sysCfg.coinsPerCpPoint.coerceAtLeast(1L)
    val baseCp = (giftCoinValue / perCoin).coerceAtLeast(1L)
    val multiplier = if (isLuckyGift) sysCfg.luckyGiftCpMultiplier.coerceAtLeast(0.1) else 1.0
    val earnedCp = (baseCp * multiplier).toLong().coerceAtLeast(1L)

    val configs = dao.getCpLevelConfigs()
    val existing = dao.getCpProfile(receiver.id) ?: CpProfileEntity(
      userId = receiver.id,
      userLivoId = receiver.livoId,
      userName = receiver.nickname,
      userAvatar = receiver.avatarUrl
    )

    val levelBefore = existing.cpLevel
    val newTotalCp = (existing.totalCpPoints + earnedCp).coerceAtLeast(0L)
    val levelAfter = computeLevel(newTotalCp, configs, sysCfg.maximumLevel)
    val now = System.currentTimeMillis()

    val updated = existing.copy(
      userLivoId = receiver.livoId,
      userName = receiver.nickname,
      userAvatar = receiver.avatarUrl,
      totalCpPoints = newTotalCp,
      cpLevel = levelAfter,
      giftCpPoints = existing.giftCpPoints + if (!isLuckyGift) earnedCp else 0L,
      luckyGiftCpPoints = existing.luckyGiftCpPoints + if (isLuckyGift) earnedCp else 0L,
      lastLevelUpAt = if (levelAfter > levelBefore) now else existing.lastLevelUpAt,
      updatedAt = now
    )
    dao.upsertCpProfile(updated)

    val historyEntry = CpHistoryEntity(
      receiverUserId = receiver.id,
      receiverLivoId = receiver.livoId,
      senderUserId = senderId,
      senderName = senderName,
      giftTransactionId = giftTransactionId,
      giftId = giftId,
      giftName = giftName,
      giftCoinValue = giftCoinValue,
      cpEarned = earnedCp,
      levelBefore = levelBefore,
      levelAfter = levelAfter,
      sourceType = if (isLuckyGift) "LUCKY_GIFT" else "GIFT",
      timestamp = now
    )
    dao.insertCpHistory(historyEntry)

    if (levelAfter > levelBefore) {
      val style = CpCatalog.styleFor(levelAfter)
      val notif = NotificationEntity(
        userId = receiver.id,
        title = if (levelAfter >= CpCatalog.MAX_LEVEL) "💖 Torrid Love CP (Lv.3) Reached!" else "CP Level Up: ${style.title} (Lv.$levelAfter)!",
        content = "You reached CP Level $levelAfter (${style.title}) with ${String.format("%,d", newTotalCp)} Intimacy!",
        type = "SYSTEM"
      )
      database.socialDao().insertNotification(notif)
      cloudWriters()?.syncNotification(notif)
      _levelUpEvents.tryEmit(
        CpLevelUpEvent(
          userId = receiver.id,
          userName = receiver.nickname,
          oldLevel = levelBefore,
          newLevel = levelAfter,
          totalCp = newTotalCp,
          isLevel10 = levelAfter >= CpCatalog.MAX_LEVEL,
          timestamp = now
        )
      )
    }
    cloudWriters()?.syncCpProfile(updated)
    cloudWriters()?.syncUserCpDetails(updated, historyEntry)
    updated
  }

  suspend fun reverseGiftCp(giftTransactionId: String, reason: String = "Gift refund reversal"): Result<CpProfileEntity?> =
    withContext(Dispatchers.IO) {
      ensureDefaultsSeeded()
      val sysCfg = dao.getCpSystemConfig() ?: CpSystemConfigEntity()
      if (!sysCfg.reverseCpOnRefund) return@withContext Result.success(null)
      val original = dao.getCpHistoryByGiftTx(giftTransactionId)
        ?: return@withContext Result.success(null)
      val reversalTxId = "REV-$giftTransactionId"
      if (dao.getCpHistoryByGiftTx(reversalTxId) != null) {
        return@withContext Result.success(dao.getCpProfile(original.receiverUserId))
      }

      val existing = dao.getCpProfile(original.receiverUserId) ?: return@withContext Result.success(null)
      val configs = dao.getCpLevelConfigs()
      val delta = original.cpEarned.coerceAtLeast(0L)
      val newTotal = (existing.totalCpPoints - delta).coerceAtLeast(0L)
      val newLevel = computeLevel(newTotal, configs, sysCfg.maximumLevel)
      val now = System.currentTimeMillis()
      val updated = existing.copy(
        totalCpPoints = newTotal,
        cpLevel = newLevel,
        giftCpPoints = if (original.sourceType != "LUCKY_GIFT") (existing.giftCpPoints - delta).coerceAtLeast(0L) else existing.giftCpPoints,
        luckyGiftCpPoints = if (original.sourceType == "LUCKY_GIFT") (existing.luckyGiftCpPoints - delta).coerceAtLeast(0L) else existing.luckyGiftCpPoints,
        updatedAt = now
      )
      dao.upsertCpProfile(updated)
      val revHistory = CpHistoryEntity(
        receiverUserId = existing.userId,
        receiverLivoId = existing.userLivoId,
        senderUserId = original.senderUserId,
        senderName = "Refund Reversal",
        giftTransactionId = reversalTxId,
        giftId = original.giftId,
        giftName = "${original.giftName} (Refunded)",
        giftCoinValue = original.giftCoinValue,
        cpEarned = -delta,
        levelBefore = existing.cpLevel,
        levelAfter = newLevel,
        sourceType = "REFUND_REVERSAL",
        timestamp = now
      )
      dao.insertCpHistory(revHistory)
      cloudWriters()?.syncCpProfile(updated)
      cloudWriters()?.syncUserCpDetails(updated, revHistory)
      Result.success(updated)
    }

  suspend fun officialUpdateCpSystemConfig(config: CpSystemConfigEntity): Result<CpSystemConfigEntity> =
    withContext(Dispatchers.IO) {
      ensureDefaultsSeeded()
      val actor = requireAuthorizedCpAdmin().getOrElse { return@withContext Result.failure(it) }
      val updated = config.copy(
        id = "current",
        maximumLevel = config.maximumLevel.coerceIn(1, CpCatalog.MAX_LEVEL),
        coinsPerCpPoint = config.coinsPerCpPoint.coerceAtLeast(1L),
        luckyGiftCpMultiplier = config.luckyGiftCpMultiplier.coerceIn(0.1, 10.0),
        updatedBy = actor.nickname,
        updatedAt = System.currentTimeMillis()
      )
      dao.upsertCpSystemConfig(updated)
      cloudWriters()?.syncCpSystemConfig(updated)
      dao.insertCpAdminLog(
        CpAdminLogEntity(
          adminUserId = actor.id,
          adminName = actor.nickname,
          adminRole = actor.role.name,
          action = "UPDATE_CP_SETTINGS",
          previousValue = "CP System Config",
          newValue = "enabled=${updated.isCpEnabled}, rate=${updated.coinsPerCpPoint}:1, selfGift=${updated.countSelfGifts}, refundReverse=${updated.reverseCpOnRefund}",
          reason = "Updated CP global settings"
        )
      )
      Result.success(updated)
    }

  // ============================================================================
  // Official / Authorized Management CP Controls
  // ============================================================================
  private fun requireAuthorizedCpAdmin(): Result<UserEntity> {
    val actor = getCurrentUser() ?: return Result.failure(IllegalStateException("Not logged in"))
    if (actor.role !in setOf(UserRole.OFFICIAL, UserRole.MANAGER, UserRole.SUPER_ADMIN)) {
      return Result.failure(IllegalStateException("Unauthorized for CP system configuration"))
    }
    return Result.success(actor)
  }

  suspend fun adminUpdateCpConfig(
    level: Int,
    title: String,
    minThreshold: Long,
    perksDescription: String
  ): Result<CpLevelConfigEntity> = withContext(Dispatchers.IO) {
    ensureDefaultsSeeded()
    val actor = requireAuthorizedCpAdmin().getOrElse { return@withContext Result.failure(it) }
    if (level !in 1..CpCatalog.MAX_LEVEL) return@withContext Result.failure(IllegalArgumentException("Level must be 1..${CpCatalog.MAX_LEVEL}"))
    if (minThreshold < 0L) return@withContext Result.failure(IllegalArgumentException("Threshold cannot be negative"))

    val existing = dao.getCpLevelConfigs().firstOrNull { it.level == level }
      ?: return@withContext Result.failure(IllegalArgumentException("Level $level config missing"))

    val updated = existing.copy(
      title = title.trim().ifBlank { existing.title },
      minCpThreshold = minThreshold,
      perksDescription = perksDescription.trim().ifBlank { existing.perksDescription },
      updatedAt = System.currentTimeMillis()
    )
    dao.upsertCpLevelConfig(updated)

    // Recompute existing CP levels based on updated thresholds
    val allConfigs = dao.getCpLevelConfigs()
    val allProfiles = dao.observeAllCpProfiles().first()
    allProfiles.forEach { cp ->
      val recomputedLevel = computeLevel(cp.totalCpPoints, allConfigs)
      if (recomputedLevel != cp.cpLevel) {
        val updatedCp = cp.copy(cpLevel = recomputedLevel, updatedAt = System.currentTimeMillis())
        dao.upsertCpProfile(updatedCp)
        cloudWriters()?.syncCpProfile(updatedCp)
      }
    }

    dao.insertCpAdminLog(
      CpAdminLogEntity(
        adminUserId = actor.id,
        adminName = actor.nickname,
        adminRole = actor.role.name,
        action = "EDIT_THRESHOLD",
        previousValue = "Lv.$level: ${existing.minCpThreshold} pts (${existing.title})",
        newValue = "Lv.$level: ${updated.minCpThreshold} pts (${updated.title})",
        reason = "Updated CP threshold & perks"
      )
    )
    Result.success(updated)
  }

  suspend fun adminAdjustUserCp(
    targetLivoId: Long,
    deltaCp: Long,
    reason: String
  ): Result<CpProfileEntity> = withContext(Dispatchers.IO) {
    ensureDefaultsSeeded()
    val actor = requireAuthorizedCpAdmin().getOrElse { return@withContext Result.failure(it) }
    if (deltaCp == 0L) return@withContext Result.failure(IllegalArgumentException("Adjustment cannot be 0"))
    val target = database.userDao().getUserByLivoId(targetLivoId)
      ?: return@withContext Result.failure(IllegalArgumentException("User not found for MILO ID $targetLivoId"))

    val configs = dao.getCpLevelConfigs()
    val existing = dao.getCpProfile(target.id) ?: CpProfileEntity(
      userId = target.id,
      userLivoId = target.livoId,
      userName = target.nickname,
      userAvatar = target.avatarUrl
    )
    val levelBefore = existing.cpLevel
    val newTotal = (existing.totalCpPoints + deltaCp).coerceAtLeast(0L)
    val levelAfter = computeLevel(newTotal, configs)
    val now = System.currentTimeMillis()

    val updated = existing.copy(
      totalCpPoints = newTotal,
      cpLevel = levelAfter,
      adminAdjustmentPoints = existing.adminAdjustmentPoints + deltaCp,
      lastLevelUpAt = if (levelAfter > levelBefore) now else existing.lastLevelUpAt,
      updatedAt = now
    )
    dao.upsertCpProfile(updated)

    dao.insertCpHistory(
      CpHistoryEntity(
        receiverUserId = target.id,
        receiverLivoId = target.livoId,
        senderUserId = actor.id,
        senderName = "${actor.nickname} (${actor.role.displayName})",
        giftTransactionId = "ADMIN-CP-${now}",
        giftId = "admin_adjustment",
        giftName = reason.ifBlank { "Official CP Adjustment" },
        giftCoinValue = kotlin.math.abs(deltaCp),
        cpEarned = deltaCp,
        levelBefore = levelBefore,
        levelAfter = levelAfter,
        sourceType = "ADMIN_ADJUST",
        timestamp = now
      )
    )

    dao.insertCpAdminLog(
      CpAdminLogEntity(
        adminUserId = actor.id,
        adminName = actor.nickname,
        adminRole = actor.role.name,
        action = "ADJUST_USER_CP",
        targetUserId = target.id,
        targetLivoId = target.livoId,
        previousValue = "${existing.totalCpPoints} pts (Lv.$levelBefore)",
        newValue = "$newTotal pts (Lv.$levelAfter)",
        reason = reason.ifBlank { "Manual adjustment" }
      )
    )
    cloudWriters()?.syncCpProfile(updated)
    Result.success(updated)
  }

  // ============================================================================
  // CP Relationship Card Studio (Per-Level Designs, Hearts, AI Drafts)
  // ============================================================================
  fun observeAllCpLevelDesigns(): Flow<List<CpLevelDesignEntity>> = dao.observeAllCpLevelDesigns()
  fun observeCpLevelDesign(level: Int): Flow<CpLevelDesignEntity?> = dao.observeCpLevelDesign(level.coerceIn(1, 10))
  fun observeAllCpHearts(): Flow<List<CpHeartEntity>> = dao.observeAllCpHearts()
  fun observeAllCpCardDesigns(): Flow<List<CpCardDesignEntity>> = dao.observeAllCpCardDesigns()

  suspend fun saveCpLevelDesign(design: CpLevelDesignEntity): Result<String> = withContext(Dispatchers.IO) {
    ensureDefaultsSeeded()
    val lvl = design.level.coerceIn(1, 10)
    val clean = design.copy(level = lvl, updatedAt = System.currentTimeMillis())
    dao.upsertCpLevelDesign(clean)
    cloudWriters()?.syncCpLevelDesign(clean)
    Result.success("Saved CP Lv.$lvl card design")
  }

  suspend fun saveCpHeart(heart: CpHeartEntity): Result<String> = withContext(Dispatchers.IO) {
    val clean = heart.copy(
      name = heart.name.trim().ifBlank { "CP Heart" },
      updatedAt = System.currentTimeMillis()
    )
    dao.upsertCpHeart(clean)
    cloudWriters()?.syncCpHeart(clean)
    Result.success("Saved CP heart '${clean.name}'")
  }

  suspend fun assignHeartToLevel(
    heartId: String,
    level: Int,
    scale: Float = 1.0f,
    offsetY: Float = 0f,
    glowEnabled: Boolean = true
  ): Result<String> = withContext(Dispatchers.IO) {
    ensureDefaultsSeeded()
    val lvl = level.coerceIn(1, 10)
    val existing = dao.getCpLevelDesign(lvl) ?: CpLevelDesignEntity(level = lvl)
    val updated = existing.copy(
      heartId = heartId,
      heartScale = scale.coerceIn(0.4f, 2.2f),
      heartOffsetY = offsetY.coerceIn(-80f, 80f),
      heartGlowEnabled = glowEnabled,
      updatedAt = System.currentTimeMillis()
    )
    dao.upsertCpLevelDesign(updated)
    cloudWriters()?.syncCpLevelDesign(updated)

    dao.getCpHeartById(heartId)?.let { heart ->
      val levels = heart.assignedLevelsCsv.split(",")
        .mapNotNull { it.trim().toIntOrNull() }
        .toMutableSet()
      levels += lvl
      val updatedHeart = heart.copy(
        assignedLevelsCsv = levels.sorted().joinToString(","),
        updatedAt = System.currentTimeMillis()
      )
      dao.upsertCpHeart(updatedHeart)
      cloudWriters()?.syncCpHeart(updatedHeart)
    }
    Result.success("Assigned heart to CP Lv.$lvl")
  }

  suspend fun removeHeartFromLevel(level: Int): Result<String> = withContext(Dispatchers.IO) {
    val lvl = level.coerceIn(1, 10)
    val existing = dao.getCpLevelDesign(lvl) ?: return@withContext Result.success("No design for Lv.$lvl")
    val oldHeartId = existing.heartId
    val updated = existing.copy(heartId = "", updatedAt = System.currentTimeMillis())
    dao.upsertCpLevelDesign(updated)
    cloudWriters()?.syncCpLevelDesign(updated)
    if (oldHeartId.isNotBlank()) {
      dao.getCpHeartById(oldHeartId)?.let { heart ->
        val levels = heart.assignedLevelsCsv.split(",")
          .mapNotNull { it.trim().toIntOrNull() }
          .filter { it != lvl }
        val updatedHeart = heart.copy(
          assignedLevelsCsv = levels.sorted().joinToString(","),
          updatedAt = System.currentTimeMillis()
        )
        dao.upsertCpHeart(updatedHeart)
        cloudWriters()?.syncCpHeart(updatedHeart)
      }
    }
    Result.success("Removed custom heart from CP Lv.$lvl")
  }

  suspend fun deleteCpHeart(heartId: String): Result<String> = withContext(Dispatchers.IO) {
    dao.getAllCpLevelDesigns().filter { it.heartId == heartId }.forEach { d ->
      val cleared = d.copy(heartId = "", updatedAt = System.currentTimeMillis())
      dao.upsertCpLevelDesign(cleared)
      cloudWriters()?.syncCpLevelDesign(cleared)
    }
    dao.deleteCpHeart(heartId)
    cloudWriters()?.deleteAssetDoc("cp_hearts", heartId)
    Result.success("CP Heart deleted")
  }

  /**
   * AI and studio drafts ALWAYS persist as DRAFT and never overwrite active cp_level_designs
   * until publishCpDesignToLevel() is explicitly called by an admin.
   */
  suspend fun saveCpCardDesignDraft(draft: CpCardDesignEntity): Result<String> = withContext(Dispatchers.IO) {
    val clean = draft.copy(
      targetLevel = draft.targetLevel.coerceIn(1, 10),
      status = "DRAFT",
      updatedAt = System.currentTimeMillis()
    )
    dao.upsertCpCardDesign(clean)
    cloudWriters()?.syncCpCardDesign(clean)
    Result.success("Saved draft '${clean.name}' for Lv.${clean.targetLevel}")
  }

  suspend fun publishCpDesignToLevel(designId: String, targetLevel: Int): Result<String> = withContext(Dispatchers.IO) {
    ensureDefaultsSeeded()
    val lvl = targetLevel.coerceIn(1, 10)
    val draft = dao.getCpCardDesign(designId)
      ?: return@withContext Result.failure(IllegalArgumentException("CP design draft not found"))
    val now = System.currentTimeMillis()
    val publishedDraft = draft.copy(targetLevel = lvl, status = "PUBLISHED", updatedAt = now)
    dao.upsertCpCardDesign(publishedDraft)
    cloudWriters()?.syncCpCardDesign(publishedDraft)

    val existingLevel = dao.getCpLevelDesign(lvl) ?: CpLevelDesignEntity(level = lvl)
    val updatedLevel = existingLevel.copy(
      level = lvl,
      levelTitle = draft.name.ifBlank { existingLevel.levelTitle },
      primaryColorHex = draft.primaryColorHex,
      secondaryColorHex = draft.secondaryColorHex,
      borderColorHex = draft.borderColorHex,
      heartColorHex = draft.heartColorHex,
      glowColorHex = draft.glowColorHex,
      textColorHex = draft.textColorHex,
      backgroundColorHex = draft.backgroundColorHex,
      gradientStartHex = draft.gradientStartHex,
      gradientEndHex = draft.gradientEndHex,
      backgroundImageUrl = draft.backgroundImageUrl.ifBlank { existingLevel.backgroundImageUrl },
      frameImageUrl = draft.frameImageUrl.ifBlank { existingLevel.frameImageUrl },
      heartId = draft.heartId.ifBlank { existingLevel.heartId },
      animationStyle = draft.animationStyle,
      updatedAt = now
    )
    dao.upsertCpLevelDesign(updatedLevel)
    cloudWriters()?.syncCpLevelDesign(updatedLevel)
    Result.success("Published '${draft.name}' to CP Lv.$lvl")
  }

  suspend fun deleteCpCardDesign(designId: String): Result<String> = withContext(Dispatchers.IO) {
    dao.deleteCpCardDesign(designId)
    cloudWriters()?.deleteAssetDoc("cp_card_designs", designId)
    Result.success("Draft deleted")
  }
}
