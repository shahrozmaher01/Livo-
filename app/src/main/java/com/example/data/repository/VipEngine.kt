package com.example.data.repository

import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.remote.cloud.LivoCloudWriters
import com.example.data.remote.cloud.syncVipLevelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

class VipEngine(
  private val database: LivoDatabase,
  private val getCurrentUser: () -> UserEntity?,
  private val onUserMutated: suspend (String) -> Unit,
  private val cloudWriters: () -> LivoCloudWriters? = { null },
  val entitlements: VipEntitlementRepository = VipEntitlementRepository(),
  private val coinEconomyProvider: () -> CoinEconomyEngine? = { null }
) {
  private val dao = database.growthAndBannerDao()
  private val transactionMutex = Mutex()

  suspend fun ensureDefaultsSeeded() = withContext(Dispatchers.IO) {
    if (dao.getVipLevels().isEmpty()) {
      val levels = VipCatalog.tiers.map { style ->
        VipLevelConfigEntity(
          level = style.level,
          name = style.name,
          tagLabel = style.tag,
          subtitle = style.entranceTitle,
          base30DayCoins = style.base30dCoins,
          primaryColorHex = style.primaryHex,
          secondaryColorHex = style.secondaryHex,
          glowColorHex = style.glowHex,
          nameColorHex = style.nameColorHex,
          badgeIcon = style.badgeEmoji,
          frameName = "VIP ${style.level} Frame",
          entranceStyle = style.entranceTitle,
          benefitsSummary = style.perks.joinToString(" • ")
        )
      }
      dao.insertVipLevels(levels)

      val benefits = mutableListOf<VipBenefitEntity>()
      VipCatalog.tiers.forEach { style ->
        style.perks.forEachIndexed { idx, perk ->
          benefits.add(
            VipBenefitEntity(
              id = "vip_${style.level}_perk_$idx",
              vipLevel = style.level,
              title = perk,
              description = "Unlocked automatically with VIP ${style.level}",
              iconEmoji = style.badgeEmoji,
              sortOrder = idx
            )
          )
        }
      }
      dao.insertVipBenefits(benefits)
    }

    val existingPackages = dao.getAllVipPackages()
    val vip1SevenDay = existingPackages.firstOrNull { it.vipLevel == 1 && it.durationDays == 7 }?.coinPrice
    val expectedVip1SevenDay = CoinEconomyRules.VIP_BASE_7_DAY_PRICES[1] ?: 500_000L
    if (existingPackages.isEmpty() || vip1SevenDay != expectedVip1SevenDay) {
      val levels = dao.getVipLevels()
      val refreshedLevels = levels.map { lv ->
        lv.copy(base30DayCoins = CoinEconomyRules.vipPriceFor(lv.level, 30))
      }
      if (refreshedLevels.isNotEmpty()) {
        dao.insertVipLevels(refreshedLevels)
      }
      val packages = (if (refreshedLevels.isNotEmpty()) refreshedLevels else dao.getVipLevels())
        .flatMap { buildPackagesForLevel(it.level, it.base30DayCoins) }
      dao.insertVipPackages(packages)
    }
  }

  private fun buildPackagesForLevel(level: Int, base30DayCoins: Long): List<VipPackageEntity> {
    val defaultBase30 = CoinEconomyRules.vipPriceFor(level, 30)
    val base7Day = if (base30DayCoins <= 0L || base30DayCoins == defaultBase30) {
      CoinEconomyRules.VIP_BASE_7_DAY_PRICES[level.coerceIn(1, 7)] ?: 500_000L
    } else {
      ((base30DayCoins.toDouble() * 7.0) / 30.0).toLong().coerceAtLeast(1_000L)
    }
    return CoinEconomyRules.VIP_DURATIONS_DAYS.map { days ->
      VipPackageEntity(
        id = "vip_${level}_${days}d",
        vipLevel = level,
        durationDays = days,
        label = "$days Days",
        coinPrice = CoinEconomyRules.proportionalVipPrice(base7Day, days).coerceAtLeast(1_000L),
        discountPercent = 0,
        isPopular = days == 30,
        isEnabled = true
      )
    }
  }

  fun observeVipLevels(): Flow<List<VipLevelConfigEntity>> = dao.observeVipLevels()
  fun observeVipPackages(): Flow<List<VipPackageEntity>> = dao.observeVipPackages()
  fun observeAllVipPackagesAdmin(): Flow<List<VipPackageEntity>> = dao.observeAllVipPackagesAdmin()
  fun observeVipBenefits(): Flow<List<VipBenefitEntity>> = dao.observeVipBenefits()
  fun observeAllUserVips(): Flow<List<UserVipMembershipEntity>> = dao.observeAllUserVips()
  fun observeVipInventory(userId: String): Flow<List<VipInventoryEntity>> = dao.observeVipInventory(userId)
  fun observeVipTransactions(userId: String): Flow<List<VipTransactionEntity>> = dao.observeVipTransactionsForUser(userId)
  fun observeAllVipTransactionsAdmin(): Flow<List<VipTransactionEntity>> = dao.observeAllVipTransactions()
  fun observeVipNotifications(userId: String): Flow<List<VipNotificationEntity>> = dao.observeVipNotifications(userId)
  fun observeAdminLogs(): Flow<List<VipAdminLogEntity>> = dao.observeVipAdminLogs()

  fun observeActiveVipLevel(userId: String): Flow<Int> =
    dao.observeUserVip(userId).map { vip ->
      val now = System.currentTimeMillis()
      if (vip != null && vip.status == "ACTIVE" && vip.expiresAt > now) vip.vipLevel else 0
    }

  fun observeUserVip(userId: String): Flow<UserVipMembershipEntity?> =
    dao.observeUserVip(userId).map { vip ->
      val now = System.currentTimeMillis()
      if (vip != null && vip.status == "ACTIVE" && vip.expiresAt <= now) {
        vip.copy(status = "EXPIRED", vipLevel = 0)
      } else {
        vip
      }
    }

  suspend fun getActiveVipLevel(userId: String, now: Long = System.currentTimeMillis()): Int = withContext(Dispatchers.IO) {
    val vip = dao.getUserVip(userId) ?: return@withContext 0
    if (vip.status == "ACTIVE" && vip.expiresAt > now) vip.vipLevel else 0
  }

  fun calculateProratedCredit(current: UserVipMembershipEntity?, targetLevel: Int, now: Long = System.currentTimeMillis()): Long {
    if (current == null || current.status != "ACTIVE" || current.expiresAt <= now) return 0L
    if (targetLevel <= current.vipLevel) return 0L
    if (current.lastPaidCoins <= 0L) return 0L
    val totalWindow = (current.expiresAt - current.startedAt).coerceAtLeast(1L)
    val remaining = (current.expiresAt - now).coerceAtLeast(0L)
    val ratio = remaining.toDouble() / totalWindow.toDouble()
    return (current.lastPaidCoins * ratio).toLong().coerceAtLeast(0L)
  }

  fun calculateRenewalPrice(targetLevel: Int, grossCoins: Long): Long {
    if (grossCoins <= 0L) return 0L
    // Exact reference renewal pricing ratios (VIP6: 3,450,000 / 4,025,000 = 6/7; VIP7 & others: 10% off).
    return if (targetLevel == 6) {
      (grossCoins * 6L) / 7L
    } else {
      (grossCoins * 9L) / 10L
    }.coerceAtLeast(0L)
  }

  suspend fun purchaseOrUpgradeVip(
    targetLevel: Int,
    durationDays: Int
  ): Result<UserVipMembershipEntity> = withContext(Dispatchers.IO) {
    if (!transactionMutex.tryLock()) {
      return@withContext Result.failure(IllegalStateException("A VIP transaction is already processing. Please wait."))
    }
    try {
      ensureDefaultsSeeded()
      val user = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Please sign in first"))
      if (targetLevel !in 1..7) return@withContext Result.failure(IllegalArgumentException("Invalid VIP tier"))
      if (durationDays <= 0) return@withContext Result.failure(IllegalArgumentException("Invalid package duration"))

    val pkg = dao.getAllVipPackages().firstOrNull { it.vipLevel == targetLevel && it.durationDays == durationDays }
      ?: return@withContext Result.failure(IllegalArgumentException("Selected VIP package unavailable"))

    val now = System.currentTimeMillis()
    val existing = dao.getUserVip(user.id)
    val isCurrentlyActive = existing != null && existing.status == "ACTIVE" && existing.expiresAt > now

    if (isCurrentlyActive && existing != null && targetLevel < existing.vipLevel) {
      return@withContext Result.failure(
        IllegalStateException("Active VIP ${existing.vipLevel} cannot downgrade to VIP $targetLevel until expiry")
      )
    }

    val actionType = when {
      !isCurrentlyActive -> "PURCHASE"
      existing!!.vipLevel == targetLevel -> "RENEW"
      else -> "UPGRADE"
    }

    val proratedCredit = if (actionType == "UPGRADE") calculateProratedCredit(existing, targetLevel, now) else 0L
    val netCoins = when (actionType) {
      "RENEW" -> calculateRenewalPrice(targetLevel, pkg.coinPrice)
      else -> (pkg.coinPrice - proratedCredit).coerceAtLeast(0L)
    }

    val wallet = database.walletDao().getWallet(user.id) ?: CoinWalletEntity(userId = user.id)
    if (wallet.balance < netCoins) {
      return@withContext Result.failure(
        IllegalStateException("Insufficient Coins. Needed: ${String.format("%,d", netCoins)}, Available: ${String.format("%,d", wallet.balance)}")
      )
    }

    val newBalance = wallet.balance - netCoins
    val coinTxId = "TX-VIP-${UUID.randomUUID().toString().take(12).uppercase()}"
    if (netCoins > 0L) {
      val updatedWallet = wallet.copy(
        balance = newBalance,
        totalSpent = wallet.totalSpent + netCoins,
        updatedAt = now
      )
      database.walletDao().insertOrUpdateWallet(updatedWallet)
      val coinTx = CoinTransactionEntity(
        transactionId = coinTxId,
        userId = user.id,
        amount = -netCoins,
        balanceBefore = wallet.balance,
        balanceAfter = newBalance,
        type = "VIP_PURCHASE",
        referenceId = pkg.id,
        description = "VIP $targetLevel ($actionType • $durationDays Days)",
        timestamp = now
      )
      database.walletDao().insertTransaction(coinTx)
      cloudWriters()?.syncWallet(updatedWallet)
      cloudWriters()?.syncCoinTransaction(coinTx)
    }

    val durationMillis = durationDays.toLong() * 86_400_000L
    val newExpiresAt = if (actionType == "RENEW" && existing != null) {
      existing.expiresAt + durationMillis
    } else {
      now + durationMillis
    }

    val membership = UserVipMembershipEntity(
      userId = user.id,
      userLivoId = user.livoId,
      vipLevel = targetLevel,
      status = "ACTIVE",
      startedAt = if (actionType == "RENEW" && existing != null) existing.startedAt else now,
      expiresAt = newExpiresAt,
      lastPackageDurationDays = durationDays,
      lastPaidCoins = netCoins,
      showEntryAnimation = existing?.showEntryAnimation ?: true,
      showBadgeInRooms = existing?.showBadgeInRooms ?: true,
      grantedByAdminId = null,
      expiryWarningSent = false,
      updatedAt = now
    )
    dao.upsertUserVip(membership)

    val vipTx = VipTransactionEntity(
      userId = user.id,
      userLivoId = user.livoId,
      vipLevel = targetLevel,
      actionType = actionType,
      durationDays = durationDays,
      grossCoins = pkg.coinPrice,
      proratedCreditCoins = proratedCredit,
      netCoinsCharged = netCoins,
      notes = if (proratedCredit > 0L) "Prorated credit ${String.format("%,d", proratedCredit)} Coins applied" else "Direct VIP activation"
    )
    dao.insertVipTransaction(vipTx)

    unlockVipBackpackItems(user.id, targetLevel, newExpiresAt, autoEquip = false)

    val notifType = when (actionType) {
      "RENEW" -> "RENEWED"
      "UPGRADE" -> "UPGRADED"
      else -> "ACTIVATED"
    }
    dao.insertVipNotification(
      VipNotificationEntity(
        userId = user.id,
        vipLevel = targetLevel,
        title = "VIP $targetLevel $notifType!",
        message = "Your VIP $targetLevel membership is active for $durationDays days with full badge, frame, and entrance privileges.",
        notificationType = notifType
      )
    )
    val sysNotif = NotificationEntity(
      userId = user.id,
      title = "VIP $targetLevel Activated",
      content = "You are now VIP $targetLevel ($actionType). Exclusive VIP frame and room entrance unlocked in Backpack.",
      type = "SYSTEM"
    )
    database.socialDao().insertNotification(sysNotif)

    cloudWriters()?.syncVipMembership(membership)
    cloudWriters()?.syncVipTransaction(vipTx)
    cloudWriters()?.syncNotification(sysNotif)

    coinEconomyProvider()?.recordVipPurchaseAndProfit(
      sourceTxId = coinTxId,
      buyer = user,
      recipient = user,
      isGift = false,
      vipLevel = targetLevel,
      durationDays = durationDays,
      configuredPriceCoins = pkg.coinPrice,
      netCoinsCharged = netCoins,
      isPaidPurchase = netCoins > 0L,
      startsAt = membership.startedAt,
      expiresAt = membership.expiresAt,
      timestamp = now
    )

      onUserMutated(user.id)
      Result.success(membership)
    } finally {
      transactionMutex.unlock()
    }
  }

  suspend fun lookupUserByMiloId(miloId: Long): UserEntity? = withContext(Dispatchers.IO) {
    if (miloId <= 0L) return@withContext null
    database.userDao().getUserByLivoId(miloId)
  }

  suspend fun giftVipToUser(
    recipientLivoId: Long,
    targetLevel: Int,
    durationDays: Int
  ): Result<UserVipMembershipEntity> = withContext(Dispatchers.IO) {
    if (!transactionMutex.tryLock()) {
      return@withContext Result.failure(IllegalStateException("A VIP transaction is already processing. Please wait."))
    }
    try {
      ensureDefaultsSeeded()
      val sender = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Please sign in first"))
    if (targetLevel !in 1..7) return@withContext Result.failure(IllegalArgumentException("Invalid VIP tier"))
    if (durationDays <= 0) return@withContext Result.failure(IllegalArgumentException("Invalid package duration"))

    val recipient = database.userDao().getUserByLivoId(recipientLivoId)
      ?: return@withContext Result.failure(IllegalArgumentException("No registered user found with MILO ID $recipientLivoId"))
    if (recipient.id == sender.id) {
      return@withContext Result.failure(IllegalStateException("Use Purchase to activate VIP on your own account"))
    }

    val pkg = dao.getAllVipPackages().firstOrNull { it.vipLevel == targetLevel && it.durationDays == durationDays }
      ?: return@withContext Result.failure(IllegalArgumentException("Selected VIP package unavailable"))

    val now = System.currentTimeMillis()
    val existing = dao.getUserVip(recipient.id)
    val recipientActive = existing != null && existing.status == "ACTIVE" && existing.expiresAt > now
    if (recipientActive && existing != null && targetLevel < existing.vipLevel) {
      return@withContext Result.failure(
        IllegalStateException("${recipient.nickname} already has active VIP ${existing.vipLevel} (cannot gift lower tier)")
      )
    }

    // Gifts are never eligible for renewal discount — charge full package coin price from sender once.
    val chargeCoins = pkg.coinPrice
    val senderWallet = database.walletDao().getWallet(sender.id) ?: CoinWalletEntity(userId = sender.id)
    if (senderWallet.balance < chargeCoins) {
      return@withContext Result.failure(
        IllegalStateException("Insufficient Coins. Needed: ${String.format("%,d", chargeCoins)}, Available: ${String.format("%,d", senderWallet.balance)}")
      )
    }

    val newBalance = senderWallet.balance - chargeCoins
    val giftCoinTxId = "TX-VIPGIFT-${UUID.randomUUID().toString().take(10).uppercase()}"
    if (chargeCoins > 0L) {
      val updatedWallet = senderWallet.copy(
        balance = newBalance,
        totalSpent = senderWallet.totalSpent + chargeCoins,
        updatedAt = now
      )
      database.walletDao().insertOrUpdateWallet(updatedWallet)
      val coinTx = CoinTransactionEntity(
        transactionId = giftCoinTxId,
        userId = sender.id,
        amount = -chargeCoins,
        balanceBefore = senderWallet.balance,
        balanceAfter = newBalance,
        type = "VIP_GIFT_SEND",
        referenceId = "${pkg.id}_to_${recipient.livoId}",
        description = "Gifted VIP $targetLevel ($durationDays Days) to ${recipient.nickname} (ID ${recipient.livoId})",
        timestamp = now
      )
      database.walletDao().insertTransaction(coinTx)
      cloudWriters()?.syncWallet(updatedWallet)
      cloudWriters()?.syncCoinTransaction(coinTx)
    }

    val durationMillis = durationDays.toLong() * 86_400_000L
    val isExtendingSame = recipientActive && existing != null && existing.vipLevel == targetLevel
    val newExpiresAt = if (isExtendingSame && existing != null) {
      existing.expiresAt + durationMillis
    } else {
      now + durationMillis
    }

    val membership = UserVipMembershipEntity(
      userId = recipient.id,
      userLivoId = recipient.livoId,
      vipLevel = targetLevel,
      status = "ACTIVE",
      startedAt = if (isExtendingSame && existing != null) existing.startedAt else now,
      expiresAt = newExpiresAt,
      lastPackageDurationDays = durationDays,
      lastPaidCoins = 0L,
      showEntryAnimation = existing?.showEntryAnimation ?: true,
      showBadgeInRooms = existing?.showBadgeInRooms ?: true,
      grantedByAdminId = null,
      expiryWarningSent = false,
      updatedAt = now
    )
    dao.upsertUserVip(membership)

    val senderVipTx = VipTransactionEntity(
      userId = sender.id,
      userLivoId = sender.livoId,
      vipLevel = targetLevel,
      actionType = "GIFT_SEND",
      durationDays = durationDays,
      grossCoins = chargeCoins,
      proratedCreditCoins = 0L,
      netCoinsCharged = chargeCoins,
      notes = "Gifted VIP $targetLevel to ${recipient.nickname} (ID ${recipient.livoId})",
      timestamp = now
    )
    val recipientVipTx = VipTransactionEntity(
      userId = recipient.id,
      userLivoId = recipient.livoId,
      vipLevel = targetLevel,
      actionType = "GIFT_RECEIVE",
      durationDays = durationDays,
      grossCoins = chargeCoins,
      proratedCreditCoins = 0L,
      netCoinsCharged = 0L,
      notes = "Received VIP $targetLevel gift from ${sender.nickname} (ID ${sender.livoId})",
      timestamp = now
    )
    dao.insertVipTransaction(senderVipTx)
    dao.insertVipTransaction(recipientVipTx)

    // Unlock ALL 9 VIP outfit categories in recipient's Backpack (never sender's!).
    unlockVipBackpackItems(recipient.id, targetLevel, newExpiresAt, autoEquip = false)

    dao.insertVipNotification(
      VipNotificationEntity(
        userId = recipient.id,
        vipLevel = targetLevel,
        title = "VIP $targetLevel Gift Received!",
        message = "${sender.nickname} gifted you VIP $targetLevel for $durationDays days. All 9 exclusive items are now in your Backpack!",
        notificationType = "GIFT_RECEIVED"
      )
    )
    dao.insertVipNotification(
      VipNotificationEntity(
        userId = sender.id,
        vipLevel = targetLevel,
        title = "VIP $targetLevel Gift Sent",
        message = "You gifted VIP $targetLevel ($durationDays days) to ${recipient.nickname} (ID ${recipient.livoId}).",
        notificationType = "GIFT_SENT"
      )
    )
    val recipientSysNotif = NotificationEntity(
      userId = recipient.id,
      title = "VIP $targetLevel Gift from ${sender.nickname}",
      content = "${sender.nickname} gifted you VIP $targetLevel for $durationDays days. Open VIP Center or Backpack to equip your 9 items!",
      type = "SYSTEM"
    )
    database.socialDao().insertNotification(recipientSysNotif)

    cloudWriters()?.syncVipMembership(membership)
    cloudWriters()?.syncVipTransaction(senderVipTx)
    cloudWriters()?.syncVipTransaction(recipientVipTx)
    cloudWriters()?.syncNotification(recipientSysNotif)

    coinEconomyProvider()?.recordVipPurchaseAndProfit(
      sourceTxId = giftCoinTxId,
      buyer = sender,
      recipient = recipient,
      isGift = true,
      vipLevel = targetLevel,
      durationDays = durationDays,
      configuredPriceCoins = pkg.coinPrice,
      netCoinsCharged = chargeCoins,
      isPaidPurchase = chargeCoins > 0L,
      startsAt = membership.startedAt,
      expiresAt = membership.expiresAt,
      timestamp = now
    )

      onUserMutated(sender.id)
      onUserMutated(recipient.id)
      Result.success(membership)
    } finally {
      transactionMutex.unlock()
    }
  }

  suspend fun claimDailyVipCoins(now: Long = System.currentTimeMillis()): Result<Long> = withContext(Dispatchers.IO) {
    val user = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Please sign in first"))
    val activeLevel = getActiveVipLevel(user.id, now)
    entitlements.claimDailyVipCoins(
      database = database,
      userId = user.id,
      activeVipLevel = activeLevel,
      cloudWriters = cloudWriters(),
      now = now
    ).onSuccess {
      onUserMutated(user.id)
    }
  }

  private suspend fun unlockVipBackpackItems(userId: String, level: Int, expiresAt: Long, autoEquip: Boolean) {
    val style = VipCatalog.styleFor(level)
    val levelCfg = dao.getVipLevel(level)

    if (autoEquip) {
      VipOutfitCategory.ordered.forEach { cat ->
        dao.unequipVipCategory(userId, cat.itemCategory)
      }
    }

    val items = VipOutfitCategory.ordered.map { cat ->
      val itemName = when (cat) {
        VipOutfitCategory.HIGHLIGHT_NAME -> "VIP $level Highlight Name"
        VipOutfitCategory.BADGE -> "VIP $level Dragon Crest Badge"
        VipOutfitCategory.AVATAR_FRAME -> levelCfg?.frameName?.ifBlank { "VIP $level Crown Frame" } ?: "VIP $level Crown Frame"
        VipOutfitCategory.PROFILE_CARD -> "VIP $level Profile Card"
        VipOutfitCategory.CHAT_BUBBLE -> "VIP $level Chat Bubble"
        VipOutfitCategory.TAG -> "VIP $level Noble Tag"
        VipOutfitCategory.ENTRANCE -> levelCfg?.entranceStyle?.ifBlank { style.entranceTitle } ?: style.entranceTitle
        VipOutfitCategory.VOICE_WAVE -> "VIP $level Voice Wave"
        VipOutfitCategory.RIDE -> "VIP $level Golden Dragon Ride"
      }
      VipInventoryEntity(
        userId = userId,
        itemId = cat.itemIdForLevel(level),
        vipLevel = level,
        itemName = itemName,
        itemCategory = cat.itemCategory,
        previewEmoji = if (cat == VipOutfitCategory.BADGE) style.badgeEmoji else cat.previewEmoji,
        isEquipped = autoEquip,
        expiresAt = expiresAt
      )
    }
    items.forEach {
      dao.upsertVipInventoryItem(it)
      entitlements.syncVipInventoryItemToCloud(it)
    }

    if (autoEquip) {
      val user = database.userDao().getUserById(userId)
      if (user != null) {
        val frameId = VipOutfitCategory.AVATAR_FRAME.itemIdForLevel(level)
        val entranceId = VipOutfitCategory.ENTRANCE.itemIdForLevel(level)
        val bubbleId = VipOutfitCategory.CHAT_BUBBLE.itemIdForLevel(level)
        val profileCardId = VipOutfitCategory.PROFILE_CARD.itemIdForLevel(level)
        database.userDao().updateUser(
          user.copy(
            equippedFrameId = frameId,
            equippedEntryEffectId = entranceId,
            chatBubbleId = bubbleId,
            equippedProfileCardId = profileCardId
          )
        )
      }
      entitlements.setEquippedExtraSlot(userId, VipOutfitCategory.BADGE, VipOutfitCategory.BADGE.itemIdForLevel(level))
      entitlements.setEquippedExtraSlot(userId, VipOutfitCategory.HIGHLIGHT_NAME, VipOutfitCategory.HIGHLIGHT_NAME.itemIdForLevel(level))
      entitlements.setEquippedExtraSlot(userId, VipOutfitCategory.TAG, VipOutfitCategory.TAG.itemIdForLevel(level))
      entitlements.setEquippedExtraSlot(userId, VipOutfitCategory.VOICE_WAVE, VipOutfitCategory.VOICE_WAVE.itemIdForLevel(level))
      entitlements.setEquippedExtraSlot(userId, VipOutfitCategory.RIDE, VipOutfitCategory.RIDE.itemIdForLevel(level))
    }
  }

  suspend fun equipVipInventoryItem(itemId: String): Result<Unit> = withContext(Dispatchers.IO) {
    val user = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val now = System.currentTimeMillis()
    val items = dao.getVipInventory(user.id)
    val target = items.firstOrNull { it.itemId == itemId }
      ?: return@withContext Result.failure(IllegalArgumentException("VIP item not found"))
    val isPermanent = target.expiresAt == VipEntitlementRepository.PERMANENT_EXPIRES_AT || target.expiresAt <= 0L
    if (!isPermanent && target.expiresAt <= now) {
      return@withContext Result.failure(IllegalStateException("This VIP item expired. Renew VIP ${target.vipLevel} to reactivate."))
    }

    dao.unequipVipCategory(user.id, target.itemCategory)
    dao.equipVipItem(user.id, target.itemId)
    entitlements.syncVipInventoryItemToCloud(target.copy(isEquipped = true))

    val decorTypesToClear = when (target.itemCategory) {
      "VIP_FRAME" -> listOf("FRAME", "AVATAR_DECORATION")
      "VIP_ENTRANCE" -> listOf("ENTRY_EFFECT")
      "VIP_CHAT_BUBBLE" -> listOf("BUBBLE")
      "VIP_PROFILE_CARD" -> listOf("PROFILE_CARD")
      "VIP_VOICE_WAVE" -> listOf("SOUND_WAVE")
      "VIP_BADGE" -> listOf("BADGE")
      else -> emptyList()
    }
    val roleTypesToClear = when (target.itemCategory) {
      "VIP_FRAME" -> listOf(RoleAssetType.FRAME, RoleAssetType.DECORATION)
      "VIP_ENTRANCE" -> listOf(RoleAssetType.ENTRY_EFFECT)
      "VIP_CHAT_BUBBLE" -> listOf(RoleAssetType.CHAT_BUBBLE)
      "VIP_PROFILE_CARD" -> listOf(RoleAssetType.PROFILE_CARD)
      else -> emptyList()
    }
    if (decorTypesToClear.isNotEmpty()) {
      decorTypesToClear.forEach { dt ->
        database.platformUpgradeDao().unequipDecorationType(user.id, dt)
      }
    }
    if (roleTypesToClear.isNotEmpty()) {
      roleTypesToClear.forEach { rt ->
        database.roleBasedAssetDao().unequipInventoryType(user.id, rt)
      }
    }

    when (target.itemCategory) {
      "VIP_FRAME" -> {
        val updatedUser = user.copy(equippedFrameId = target.itemId, activeFrameUrl = "")
        database.userDao().updateUser(updatedUser)
        database.roomDao().updateSeatProfileForUser(user.id, user.nickname, user.avatarUrl, target.itemId)
        onUserMutated(user.id)
        cloudWriters()?.updateUserProfiles(updatedUser)
      }
      "VIP_ENTRANCE" -> {
        val updatedUser = user.copy(equippedEntryEffectId = target.itemId)
        database.userDao().updateUser(updatedUser)
        onUserMutated(user.id)
        cloudWriters()?.updateUserProfiles(updatedUser)
      }
      "VIP_CHAT_BUBBLE" -> {
        val updatedUser = user.copy(chatBubbleId = target.itemId)
        database.userDao().updateUser(updatedUser)
        onUserMutated(user.id)
        cloudWriters()?.updateUserProfiles(updatedUser)
      }
      "VIP_PROFILE_CARD" -> {
        val updatedUser = user.copy(equippedProfileCardId = target.itemId)
        database.userDao().updateUser(updatedUser)
        onUserMutated(user.id)
        cloudWriters()?.updateUserProfiles(updatedUser)
      }
      else -> {
        val outfitCat = VipOutfitCategory.fromInventoryCategory(target.itemCategory)
        if (outfitCat != null) {
          entitlements.setEquippedExtraSlot(user.id, outfitCat, target.itemId)
          onUserMutated(user.id)
        }
      }
    }
    Result.success(Unit)
  }

  suspend fun unequipVipInventoryItem(itemId: String): Result<Unit> = withContext(Dispatchers.IO) {
    val user = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val items = dao.getVipInventory(user.id)
    val target = items.firstOrNull { it.itemId == itemId }
      ?: return@withContext Result.failure(IllegalArgumentException("VIP item not found"))

    val unequipped = target.copy(isEquipped = false)
    dao.upsertVipInventoryItem(unequipped)
    entitlements.syncVipInventoryItemToCloud(unequipped)

    when (target.itemCategory) {
      "VIP_FRAME" -> if (user.equippedFrameId == target.itemId) {
        val updatedUser = user.copy(equippedFrameId = null, activeFrameUrl = "")
        database.userDao().updateUser(updatedUser)
        database.roomDao().updateSeatProfileForUser(user.id, user.nickname, user.avatarUrl, null)
        onUserMutated(user.id)
        cloudWriters()?.updateUserProfiles(updatedUser)
      }
      "VIP_ENTRANCE" -> if (user.equippedEntryEffectId == target.itemId) {
        val updatedUser = user.copy(equippedEntryEffectId = null)
        database.userDao().updateUser(updatedUser)
        onUserMutated(user.id)
        cloudWriters()?.updateUserProfiles(updatedUser)
      }
      "VIP_CHAT_BUBBLE" -> if (user.chatBubbleId == target.itemId) {
        val updatedUser = user.copy(chatBubbleId = "")
        database.userDao().updateUser(updatedUser)
        onUserMutated(user.id)
        cloudWriters()?.updateUserProfiles(updatedUser)
      }
      "VIP_PROFILE_CARD" -> if (user.equippedProfileCardId == target.itemId) {
        val updatedUser = user.copy(equippedProfileCardId = "")
        database.userDao().updateUser(updatedUser)
        onUserMutated(user.id)
        cloudWriters()?.updateUserProfiles(updatedUser)
      }
      else -> {
        val outfitCat = VipOutfitCategory.fromInventoryCategory(target.itemCategory)
        if (outfitCat != null) {
          val extras = entitlements.getExtras(user.id)
          if (extras.equippedIdFor(outfitCat) == target.itemId) {
            entitlements.setEquippedExtraSlot(user.id, outfitCat, "")
            onUserMutated(user.id)
          }
        }
      }
    }
    Result.success(Unit)
  }

  suspend fun toggleEntryAnimation(enabled: Boolean) = withContext(Dispatchers.IO) {
    val user = getCurrentUser() ?: return@withContext
    val vip = dao.getUserVip(user.id) ?: return@withContext
    val updated = vip.copy(showEntryAnimation = enabled, updatedAt = System.currentTimeMillis())
    dao.upsertUserVip(updated)
    cloudWriters()?.syncVipMembership(updated)
  }

  suspend fun toggleRoomBadge(enabled: Boolean) = withContext(Dispatchers.IO) {
    val user = getCurrentUser() ?: return@withContext
    val vip = dao.getUserVip(user.id) ?: return@withContext
    val updated = vip.copy(showBadgeInRooms = enabled, updatedAt = System.currentTimeMillis())
    dao.upsertUserVip(updated)
    cloudWriters()?.syncVipMembership(updated)
  }

  suspend fun evaluateExpirations(now: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
    val activeList = dao.getActiveUserVips()
    val threeDaysMillis = 3L * 86_400_000L
    activeList.forEach { vip ->
      if (vip.expiresAt <= now) {
        val expiredVip = vip.copy(status = "EXPIRED", updatedAt = now)
        dao.upsertUserVip(expiredVip)
        cloudWriters()?.syncVipMembership(expiredVip)
        val items = dao.getVipInventory(vip.userId)
        items.filter { it.isEquipped && it.expiresAt != VipEntitlementRepository.PERMANENT_EXPIRES_AT && it.expiresAt > 0L }.forEach { item ->
          val updated = item.copy(isEquipped = false)
          dao.upsertVipInventoryItem(updated)
          entitlements.syncVipInventoryItemToCloud(updated)
        }
        val user = database.userDao().getUserById(vip.userId)
        if (user != null) {
          val resetFrame = user.equippedFrameId?.startsWith("vip_frame_") == true
          val resetEntry = user.equippedEntryEffectId?.startsWith("vip_entrance_") == true
          val resetBubble = user.chatBubbleId.startsWith("vip_bubble_")
          val resetCard = user.equippedProfileCardId.startsWith("vip_profile_card_")
          if (resetFrame || resetEntry || resetBubble || resetCard) {
            database.userDao().updateUser(
              user.copy(
                equippedFrameId = if (resetFrame) "frame_none" else user.equippedFrameId,
                equippedEntryEffectId = if (resetEntry) null else user.equippedEntryEffectId,
                chatBubbleId = if (resetBubble) "" else user.chatBubbleId,
                equippedProfileCardId = if (resetCard) "" else user.equippedProfileCardId
              )
            )
            onUserMutated(user.id)
          }
        }
        entitlements.clearVipEquippedSlots(vip.userId)
        dao.insertVipNotification(
          VipNotificationEntity(
            userId = vip.userId,
            vipLevel = vip.vipLevel,
            title = "VIP ${vip.vipLevel} Expired",
            message = "Your VIP ${vip.vipLevel} membership has expired. Renew anytime in VIP Center to restore privileges.",
            notificationType = "EXPIRED"
          )
        )
      } else if (!vip.expiryWarningSent && (vip.expiresAt - now) <= threeDaysMillis) {
        dao.upsertUserVip(vip.copy(expiryWarningSent = true, updatedAt = now))
        dao.insertVipNotification(
          VipNotificationEntity(
            userId = vip.userId,
            vipLevel = vip.vipLevel,
            title = "VIP ${vip.vipLevel} Expiring Soon",
            message = "Your VIP ${vip.vipLevel} expires within 72 hours. Renew to keep your VIP frame and entrance effects!",
            notificationType = "EXPIRING_SOON"
          )
        )
      }
    }
  }

  // ============================================================================
  // Official Admin VIP Controls & Hierarchical VIP Ceilings (Official=7, SuperAdmin=4, BD=3)
  // ============================================================================
  private fun requireOfficialAdmin(): Result<UserEntity> {
    val actor = getCurrentUser() ?: return Result.failure(IllegalStateException("Not logged in"))
    if (actor.role != UserRole.OFFICIAL && !actor.isSuperOfficialAdmin()) {
      return Result.failure(IllegalStateException("Only Official Admin can perform VIP system operations"))
    }
    return Result.success(actor)
  }

  suspend fun getMaxVipLevelAllowedForActor(actor: UserEntity): Int = withContext(Dispatchers.IO) {
    if (actor.role == UserRole.OFFICIAL || actor.isSuperOfficialAdmin()) return@withContext 7
    val now = System.currentTimeMillis()
    val panels = database.enterpriseDao().getPanelsForUser(actor.id).filter {
      it.status == "ACTIVE" && (it.expiresAt <= 0L || it.expiresAt > now)
    }
    val hasManager = actor.role == UserRole.MANAGER || panels.any { it.panelType == PanelType.MANAGER.name }
    val hasSuperAdmin = actor.role == UserRole.SUPER_ADMIN || panels.any { it.panelType == PanelType.SUPER_ADMIN.name }
    val hasBd = actor.role == UserRole.BD || actor.role == UserRole.BD_LEADER ||
      panels.any { it.panelType == PanelType.BD.name || it.panelType == PanelType.BD_LEADER.name }
    val hasAssistantOfficial = actor.role == UserRole.ASSISTANT_OFFICIAL ||
      panels.any { it.panelType == PanelType.ASSISTANT_OFFICIAL.name }

    val override = database.enterpriseUpgradeDao().getVipOverride(actor.id)
    if (override != null && override.maxVipLevel in 1..7) {
      return@withContext override.maxVipLevel
    }
    if (hasAssistantOfficial && !hasManager && !hasSuperAdmin && !hasBd) {
      val aoPerm = database.roleBasedAssetDao().getRolePermission(RoleAssetTarget.ASSISTANT_OFFICIAL.key)
      if (aoPerm != null && !aoPerm.canSendVip) return@withContext 0
      val aoAcc = database.roleBasedAssetDao().getAssistantOfficialAccount(actor.id)
      if (aoAcc != null && (aoAcc.status != "ACTIVE" || (aoAcc.expiresAt in 1..now))) return@withContext 0
      return@withContext (aoAcc?.maxVipLevel ?: aoPerm?.maxVipGiftLevel ?: 3).coerceIn(0, 7)
    }
    when {
      hasManager -> 5
      hasSuperAdmin -> 4
      hasBd -> 3
      else -> 0
    }
  }

  fun observeAllVipOverrides(): Flow<List<VipCeilingOverrideEntity>> =
    database.enterpriseUpgradeDao().observeAllVipOverrides()

  suspend fun adminAssignOrExtendVip(
    targetLivoId: Long,
    vipLevel: Int,
    durationDays: Int,
    reason: String
  ): Result<UserVipMembershipEntity> = withContext(Dispatchers.IO) {
    ensureDefaultsSeeded()
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val maxAllowed = getMaxVipLevelAllowedForActor(actor)
    if (maxAllowed <= 0) {
      return@withContext Result.failure(IllegalStateException("Only Official, Manager, Super Admin, or BD can assign VIP."))
    }
    if (vipLevel !in 1..7) return@withContext Result.failure(IllegalArgumentException("VIP level must be 1..7"))
    if (vipLevel > maxAllowed) {
      return@withContext Result.failure(
        IllegalStateException("VIP ceiling limit: Your role may assign up to VIP $maxAllowed (requested VIP $vipLevel). Request a VIP 1–7 override from Official.")
      )
    }
    if (durationDays <= 0) return@withContext Result.failure(IllegalArgumentException("Duration must be positive"))

    val target = database.userDao().getUserByLivoId(targetLivoId)
      ?: return@withContext Result.failure(IllegalArgumentException("No registered user found with MILO ID $targetLivoId"))

    val now = System.currentTimeMillis()
    val existing = dao.getUserVip(target.id)
    val isExtendingSame = existing != null && existing.status == "ACTIVE" && existing.expiresAt > now && existing.vipLevel == vipLevel
    val durationMillis = durationDays.toLong() * 86_400_000L
    val newExpiresAt = if (isExtendingSame && existing != null) existing.expiresAt + durationMillis else now + durationMillis

    val membership = UserVipMembershipEntity(
      userId = target.id,
      userLivoId = target.livoId,
      vipLevel = vipLevel,
      status = "ACTIVE",
      startedAt = if (isExtendingSame && existing != null) existing.startedAt else now,
      expiresAt = newExpiresAt,
      lastPackageDurationDays = durationDays,
      lastPaidCoins = 0L,
      showEntryAnimation = existing?.showEntryAnimation ?: true,
      showBadgeInRooms = existing?.showBadgeInRooms ?: true,
      grantedByAdminId = actor.id,
      expiryWarningSent = false,
      updatedAt = now
    )
    dao.upsertUserVip(membership)

    val actionType = if (isExtendingSame) "ADMIN_EXTEND" else "ADMIN_ASSIGN"
    val vipTx = VipTransactionEntity(
      userId = target.id,
      userLivoId = target.livoId,
      vipLevel = vipLevel,
      actionType = actionType,
      durationDays = durationDays,
      grossCoins = 0L,
      proratedCreditCoins = 0L,
      netCoinsCharged = 0L,
      notes = "Assigned by ${actor.nickname}: ${reason.ifBlank { "Official Grant" }}"
    )
    dao.insertVipTransaction(vipTx)
    unlockVipBackpackItems(target.id, vipLevel, newExpiresAt, autoEquip = false)
    cloudWriters()?.syncVipMembership(membership)
    cloudWriters()?.syncVipTransaction(vipTx, asAdminAction = true)

    dao.insertVipNotification(
      VipNotificationEntity(
        userId = target.id,
        vipLevel = vipLevel,
        title = "VIP $vipLevel Granted by Official",
        message = "Official granted you VIP $vipLevel for $durationDays days (${reason.ifBlank { "Official Gift" }}).",
        notificationType = "ADMIN_GRANTED"
      )
    )

    dao.insertVipAdminLog(
      VipAdminLogEntity(
        adminUserId = actor.id,
        adminName = actor.nickname,
        targetUserId = target.id,
        targetLivoId = target.livoId,
        action = if (isExtendingSame) "EXTEND_VIP" else "ASSIGN_VIP",
        previousValue = existing?.let { "VIP ${it.vipLevel} (${it.status})" } ?: "NONE",
        newValue = "VIP $vipLevel ($durationDays days)",
        reason = reason.ifBlank { "Official VIP allocation" }
      )
    )
    onUserMutated(target.id)
    Result.success(membership)
  }

  suspend fun adminRevokeVip(targetLivoId: Long, reason: String): Result<Unit> = withContext(Dispatchers.IO) {
    val actor = requireOfficialAdmin().getOrElse { return@withContext Result.failure(it) }
    val target = database.userDao().getUserByLivoId(targetLivoId)
      ?: return@withContext Result.failure(IllegalArgumentException("User not found for MILO ID $targetLivoId"))

    val existing = dao.getUserVip(target.id)
      ?: return@withContext Result.failure(IllegalStateException("User has no VIP record"))
    val now = System.currentTimeMillis()
    val revoked = existing.copy(status = "REVOKED", expiresAt = now, updatedAt = now)
    dao.upsertUserVip(revoked)
    cloudWriters()?.syncVipMembership(revoked)
    dao.getVipInventory(target.id).forEach {
      dao.upsertVipInventoryItem(it.copy(isEquipped = false, expiresAt = now))
    }
    val resetFrame = target.equippedFrameId?.startsWith("vip_frame_") == true
    val resetEntry = target.equippedEntryEffectId?.startsWith("vip_entrance_") == true
    val resetBubble = target.chatBubbleId.startsWith("vip_bubble_")
    val resetCard = target.equippedProfileCardId.startsWith("vip_profile_card_")
    if (resetFrame || resetEntry || resetBubble || resetCard) {
      database.userDao().updateUser(
        target.copy(
          equippedFrameId = if (resetFrame) "frame_none" else target.equippedFrameId,
          equippedEntryEffectId = if (resetEntry) null else target.equippedEntryEffectId,
          chatBubbleId = if (resetBubble) "" else target.chatBubbleId,
          equippedProfileCardId = if (resetCard) "" else target.equippedProfileCardId
        )
      )
      onUserMutated(target.id)
    }
    entitlements.clearVipEquippedSlots(target.id)

    val revokeTx = VipTransactionEntity(
      userId = target.id,
      userLivoId = target.livoId,
      vipLevel = existing.vipLevel,
      actionType = "ADMIN_REVOKE",
      durationDays = 0,
      grossCoins = 0L,
      netCoinsCharged = 0L,
      notes = "Revoked by ${actor.nickname}: ${reason.ifBlank { "Policy action" }}"
    )
    dao.insertVipTransaction(revokeTx)
    cloudWriters()?.syncVipTransaction(revokeTx, asAdminAction = true)
    dao.insertVipAdminLog(
      VipAdminLogEntity(
        adminUserId = actor.id,
        adminName = actor.nickname,
        targetUserId = target.id,
        targetLivoId = target.livoId,
        action = "REVOKE_VIP",
        previousValue = "VIP ${existing.vipLevel}",
        newValue = "REVOKED",
        reason = reason.ifBlank { "Revoked by Official" }
      )
    )
    Result.success(Unit)
  }

  suspend fun adminUpdateVipConfig(
    level: Int,
    name: String,
    tagLabel: String,
    base30DayCoins: Long,
    benefitsSummary: String
  ): Result<VipLevelConfigEntity> = withContext(Dispatchers.IO) {
    ensureDefaultsSeeded()
    val actor = requireOfficialAdmin().getOrElse { return@withContext Result.failure(it) }
    val existing = dao.getVipLevel(level) ?: return@withContext Result.failure(IllegalArgumentException("Invalid VIP level $level"))
    if (base30DayCoins < 1000L) return@withContext Result.failure(IllegalArgumentException("Base 30-day Coins must be >= 1,000"))

    val updated = existing.copy(
      name = name.trim().ifBlank { existing.name },
      tagLabel = tagLabel.trim().ifBlank { existing.tagLabel },
      base30DayCoins = base30DayCoins,
      benefitsSummary = benefitsSummary.trim().ifBlank { existing.benefitsSummary },
      updatedAt = System.currentTimeMillis()
    )
    dao.upsertVipLevel(updated)
    dao.insertVipPackages(buildPackagesForLevel(level, base30DayCoins))

    dao.insertVipAdminLog(
      VipAdminLogEntity(
        adminUserId = actor.id,
        adminName = actor.nickname,
        targetUserId = null,
        targetLivoId = null,
        action = "EDIT_PRICE_PERKS",
        previousValue = "${existing.name} (${existing.base30DayCoins} Coins/30d)",
        newValue = "${updated.name} (${updated.base30DayCoins} Coins/30d)",
        reason = "Updated VIP $level configuration"
      )
    )
    Result.success(updated)
  }

  suspend fun adminSaveVipLevelDesign(config: VipLevelConfigEntity): Result<VipLevelConfigEntity> = withContext(Dispatchers.IO) {
    ensureDefaultsSeeded()
    val actor = requireOfficialAdmin().getOrElse { return@withContext Result.failure(it) }
    if (config.level !in 1..7) return@withContext Result.failure(IllegalArgumentException("VIP level must be 1..7"))
    if (config.base30DayCoins < 1000L) return@withContext Result.failure(IllegalArgumentException("Base 30-day Coins must be >= 1,000"))

    val existing = dao.getVipLevel(config.level)
    val sanitized = config.copy(
      name = config.name.trim().ifBlank { existing?.name ?: VipCatalog.styleFor(config.level).name },
      tagLabel = config.tagLabel.trim().ifBlank { "VIP ${config.level}" },
      sampleBubbleText = config.sampleBubbleText.trim().ifBlank { "Welcome to MILO VIP!" },
      durationDaysDefault = config.durationDaysDefault.coerceIn(1, 3650),
      minSpendCoins = config.minSpendCoins.coerceAtLeast(0L),
      updatedAt = System.currentTimeMillis()
    )
    dao.upsertVipLevel(sanitized)
    if (existing == null || existing.base30DayCoins != sanitized.base30DayCoins) {
      dao.insertVipPackages(buildPackagesForLevel(sanitized.level, sanitized.base30DayCoins))
    }
    runCatching {
      cloudWriters()?.syncVipLevelConfig(sanitized)
    }
    dao.insertVipAdminLog(
      VipAdminLogEntity(
        adminUserId = actor.id,
        adminName = actor.nickname,
        targetUserId = null,
        targetLivoId = null,
        action = "VIP_CARD_STUDIO_SAVE",
        previousValue = existing?.let { "${it.name} (${it.base30DayCoins}/30d)" } ?: "NONE",
        newValue = "${sanitized.name} (${sanitized.base30DayCoins}/30d)",
        reason = "Saved VIP ${sanitized.level} Card Studio configuration"
      )
    )
    Result.success(sanitized)
  }

  suspend fun adminResetVipLevelDesign(level: Int): Result<VipLevelConfigEntity> = withContext(Dispatchers.IO) {
    ensureDefaultsSeeded()
    val actor = requireOfficialAdmin().getOrElse { return@withContext Result.failure(it) }
    if (level !in 1..7) return@withContext Result.failure(IllegalArgumentException("VIP level must be 1..7"))
    val style = VipCatalog.styleFor(level)
    val resetEntity = VipLevelConfigEntity(
      level = style.level,
      name = style.name,
      tagLabel = style.tag,
      subtitle = style.entranceTitle,
      base30DayCoins = style.base30dCoins,
      primaryColorHex = style.primaryHex,
      secondaryColorHex = style.secondaryHex,
      glowColorHex = style.glowHex,
      nameColorHex = style.nameColorHex,
      badgeIcon = style.badgeEmoji,
      frameName = "VIP ${style.level} Frame",
      entranceStyle = style.entranceTitle,
      benefitsSummary = style.perks.joinToString(" • "),
      isEnabled = true,
      updatedAt = System.currentTimeMillis()
    )
    dao.upsertVipLevel(resetEntity)
    dao.insertVipPackages(buildPackagesForLevel(level, resetEntity.base30DayCoins))
    runCatching {
      cloudWriters()?.syncVipLevelConfig(resetEntity)
    }
    dao.insertVipAdminLog(
      VipAdminLogEntity(
        adminUserId = actor.id,
        adminName = actor.nickname,
        targetUserId = null,
        targetLivoId = null,
        action = "VIP_CARD_STUDIO_RESET",
        previousValue = "Custom VIP $level",
        newValue = "Default VIP $level",
        reason = "Reset VIP $level to catalog defaults"
      )
    )
    Result.success(resetEntity)
  }

  suspend fun adminToggleVipPackageEnabled(pkgId: String, enabled: Boolean): Result<VipPackageEntity> = withContext(Dispatchers.IO) {
    ensureDefaultsSeeded()
    val actor = requireOfficialAdmin().getOrElse { return@withContext Result.failure(it) }
    val pkg = dao.getAllVipPackages().firstOrNull { it.id == pkgId }
      ?: return@withContext Result.failure(IllegalArgumentException("VIP package $pkgId not found"))
    val updated = pkg.copy(isEnabled = enabled)
    dao.upsertVipPackage(updated)
    dao.insertVipAdminLog(
      VipAdminLogEntity(
        adminUserId = actor.id,
        adminName = actor.nickname,
        targetUserId = null,
        targetLivoId = null,
        action = if (enabled) "ENABLE_VIP_PACKAGE" else "DISABLE_VIP_PACKAGE",
        previousValue = "isEnabled=${pkg.isEnabled}",
        newValue = "isEnabled=$enabled",
        reason = "VIP ${pkg.vipLevel} ${pkg.label}"
      )
    )
    Result.success(updated)
  }

  suspend fun adminToggleVipTierEnabled(level: Int, enabled: Boolean): Result<List<VipPackageEntity>> = withContext(Dispatchers.IO) {
    ensureDefaultsSeeded()
    val actor = requireOfficialAdmin().getOrElse { return@withContext Result.failure(it) }
    val tierPkgs = dao.getAllVipPackages().filter { it.vipLevel == level }
    if (tierPkgs.isEmpty()) return@withContext Result.failure(IllegalArgumentException("VIP tier $level not found"))
    val updatedList = tierPkgs.map { it.copy(isEnabled = enabled) }
    dao.insertVipPackages(updatedList)
    dao.insertVipAdminLog(
      VipAdminLogEntity(
        adminUserId = actor.id,
        adminName = actor.nickname,
        targetUserId = null,
        targetLivoId = null,
        action = if (enabled) "ENABLE_VIP_TIER" else "DISABLE_VIP_TIER",
        previousValue = "VIP $level",
        newValue = if (enabled) "ENABLED" else "DISABLED",
        reason = "Super Official tier visibility update"
      )
    )
    Result.success(updatedList)
  }

  suspend fun adminGrantCustomItemToUser(
    targetLivoId: Long,
    itemConfig: VipCustomItemConfig
  ): Result<VipInventoryEntity> = withContext(Dispatchers.IO) {
    val actor = requireOfficialAdmin().getOrElse { return@withContext Result.failure(it) }
    val target = database.userDao().getUserByLivoId(targetLivoId)
      ?: return@withContext Result.failure(IllegalArgumentException("User not found for MILO ID $targetLivoId"))
    val now = System.currentTimeMillis()
    val expiresAt = if (itemConfig.isPermanent) {
      VipEntitlementRepository.PERMANENT_EXPIRES_AT
    } else {
      now + itemConfig.durationDays.coerceAtLeast(1).toLong() * 86_400_000L
    }
    val outfitCat = VipOutfitCategory.fromInventoryCategory(itemConfig.category)
    val entity = VipInventoryEntity(
      userId = target.id,
      itemId = itemConfig.itemId,
      vipLevel = itemConfig.vipLevel.coerceIn(1, 7),
      itemName = itemConfig.name,
      itemCategory = itemConfig.category,
      previewEmoji = outfitCat?.previewEmoji ?: "👑",
      isEquipped = false,
      unlockedAt = now,
      expiresAt = expiresAt
    )
    dao.upsertVipInventoryItem(entity)
    entitlements.syncVipInventoryItemToCloud(entity)
    dao.insertVipAdminLog(
      VipAdminLogEntity(
        adminUserId = actor.id,
        adminName = actor.nickname,
        targetUserId = target.id,
        targetLivoId = target.livoId,
        action = "GRANT_CUSTOM_ITEM",
        previousValue = "NONE",
        newValue = "${itemConfig.name} (${if (itemConfig.isPermanent) "Permanent" else "${itemConfig.durationDays}d"})",
        reason = "Official VIP Item Grant"
      )
    )
    onUserMutated(target.id)
    Result.success(entity)
  }

  suspend fun adminRevokeVipItem(targetLivoId: Long, itemId: String, reason: String): Result<Unit> = withContext(Dispatchers.IO) {
    val actor = requireOfficialAdmin().getOrElse { return@withContext Result.failure(it) }
    val target = database.userDao().getUserByLivoId(targetLivoId)
      ?: return@withContext Result.failure(IllegalArgumentException("User not found for MILO ID $targetLivoId"))
    val existing = dao.getVipInventory(target.id).firstOrNull { it.itemId == itemId }
      ?: return@withContext Result.failure(IllegalArgumentException("Item $itemId not found in user's Backpack"))
    val now = System.currentTimeMillis()
    val revoked = existing.copy(isEquipped = false, expiresAt = now - 1000L)
    dao.upsertVipInventoryItem(revoked)
    entitlements.syncVipInventoryItemToCloud(revoked)
    dao.insertVipAdminLog(
      VipAdminLogEntity(
        adminUserId = actor.id,
        adminName = actor.nickname,
        targetUserId = target.id,
        targetLivoId = target.livoId,
        action = "REVOKE_VIP_ITEM",
        previousValue = existing.itemName,
        newValue = "REVOKED",
        reason = reason.ifBlank { "Revoked by Official" }
      )
    )
    onUserMutated(target.id)
    Result.success(Unit)
  }

  suspend fun adminSetVipLevelOverride(
    targetLivoId: Long,
    vipLevel: Int,
    durationDays: Int,
    reason: String
  ): Result<UserVipMembershipEntity> = withContext(Dispatchers.IO) {
    if (vipLevel == 0) {
      adminRevokeVip(targetLivoId, reason.ifBlank { "Set to VIP 0 by Super Official" }).getOrElse {
        return@withContext Result.failure(it)
      }
      val user = database.userDao().getUserByLivoId(targetLivoId)
        ?: return@withContext Result.failure(IllegalStateException("User not found"))
      val revoked = dao.getUserVip(user.id)
        ?: return@withContext Result.failure(IllegalStateException("VIP membership revoked"))
      return@withContext Result.success(revoked)
    }
    adminAssignOrExtendVip(targetLivoId, vipLevel, durationDays.coerceAtLeast(1), reason)
  }
}
