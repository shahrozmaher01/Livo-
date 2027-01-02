package com.example.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.example.R
import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.remote.cloud.LivoCloudWriters
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.UUID

/**
 * Centralized, idempotent Coin Profit & Official Free Rewards engine for Milo.
 * - Uses the single existing Room wallet (`CoinWalletEntity` / `CoinTransactionEntity`).
 * - Prevents double counting via unique `sourceTxId` index + IGNORE inserts.
 * - Automatically excludes Pending / Cancelled / Refunded transactions from profit totals.
 * - Supports atomic refund reversals with full audit trail.
 * - Free Official Rewards NEVER count as VIP or Store revenue in Coin Profit.
 */
class CoinEconomyEngine(
  private val context: Context,
  private val database: LivoDatabase,
  private val getCurrentUser: () -> UserEntity?,
  private val onUserMutated: suspend (String) -> Unit,
  private val vipEngineProvider: () -> VipEngine,
  private val assetsEngineProvider: () -> ManagerAssetsEngine,
  private val cloudWriters: () -> LivoCloudWriters? = { null }
) {
  private val dao = database.coinEconomyDao()

  fun observeAllProfitRecords(): Flow<List<CoinProfitRecordEntity>> = dao.observeAllProfitRecords()
  fun observeDashboardSummary(): Flow<CoinProfitDashboardSummary> =
    dao.observeAllProfitRecords().map { computeDashboardSummary(it) }
  fun observeAllLuckyGiftTransactions(): Flow<List<LuckyGiftTransactionEntity>> =
    dao.observeAllLuckyGiftTransactions()
  fun observeLuckyGiftAnalytics(): Flow<LuckyGiftAnalyticsSummary> =
    dao.observeAllLuckyGiftTransactions().map { computeLuckyGiftAnalytics(it) }
  fun observeAllGameProfitTransactions(): Flow<List<GameProfitTransactionEntity>> =
    dao.observeAllGameProfitTransactions()
  fun observeAllVipPurchases(): Flow<List<VipPurchaseEntity>> = dao.observeAllVipPurchases()
  fun observeAllStorePurchases(): Flow<List<StorePurchaseEntity>> = dao.observeAllStorePurchases()
  fun observeAllOfficialRewardHistory(): Flow<List<OfficialRewardHistoryEntity>> =
    dao.observeAllOfficialRewardHistory()
  fun observeAllRocketTransactions(): Flow<List<RocketLaunchTransactionEntity>> =
    dao.observeAllRocketTransactions()

  private fun isAuthorizedOfficial(actor: UserEntity?): Boolean =
    actor != null && (actor.role == UserRole.OFFICIAL || actor.isSuperOfficialAdmin())

  private fun firestoreOrNull(): FirebaseFirestore? {
    if (FirebaseApp.getApps(context).isEmpty()) return null
    val dbId = runCatching { context.getString(R.string.firestore_database_id).trim() }.getOrDefault("")
    if (dbId.isBlank() || dbId.equals("(default)", ignoreCase = true)) return null
    return runCatching { FirebaseFirestore.getInstance(dbId) }.getOrNull()
  }

  internal fun mirrorProfitRecordToFirestore(record: CoinProfitRecordEntity) {
    val fs = firestoreOrNull() ?: return
    if (runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull() == null) return
    runCatching {
      fs.collection("coin_profit_records").document(record.profitId).set(
        mapOf(
          "profitId" to record.profitId,
          "sourceTxId" to record.sourceTxId,
          "userId" to record.userId,
          "userLivoId" to record.userLivoId,
          "username" to record.username,
          "profitSource" to record.profitSource,
          "itemCategory" to record.itemCategory,
          "itemName" to record.itemName,
          "originalTransactionAmount" to record.originalTransactionAmount,
          "eligibleFeeAmount" to record.eligibleFeeAmount,
          "profitPercentage" to record.profitPercentage,
          "officialProfitAmount" to record.officialProfitAmount,
          "status" to record.status,
          "isReversal" to record.isReversal,
          "reversalOfProfitId" to record.reversalOfProfitId,
          "note" to record.note,
          "timestamp" to record.timestamp
        ),
        SetOptions.merge()
      )
    }
  }

  private fun mirrorOfficialRewardToFirestore(record: OfficialRewardHistoryEntity) {
    val fs = firestoreOrNull() ?: return
    if (runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull() == null) return
    runCatching {
      fs.collection("official_reward_history").document(record.rewardId).set(
        mapOf(
          "rewardId" to record.rewardId,
          "senderAdminId" to record.senderAdminId,
          "senderAdminLivoId" to record.senderAdminLivoId,
          "senderAdminName" to record.senderAdminName,
          "receiverUserId" to record.receiverUserId,
          "receiverLivoId" to record.receiverLivoId,
          "receiverName" to record.receiverName,
          "category" to record.category,
          "itemId" to record.itemId,
          "itemName" to record.itemName,
          "coinAmount" to record.coinAmount,
          "vipLevel" to record.vipLevel,
          "durationDays" to record.durationDays,
          "expiresAt" to record.expiresAt,
          "isPaidRevenue" to false,
          "note" to record.note,
          "status" to record.status,
          "timestamp" to record.timestamp
        ),
        SetOptions.merge()
      )
    }
  }

  // ==========================================================================
  // 1. Automatic Profit Recorders (Strictly Idempotent by sourceTxId)
  // ==========================================================================

  suspend fun recordGameSettlementProfit(
    betTxId: String,
    settleTxId: String,
    gameId: String,
    roundId: String,
    userId: String,
    stakeAmount: Long,
    payoutAmount: Long,
    isRefund: Boolean,
    timestamp: Long = System.currentTimeMillis()
  ) = withContext(Dispatchers.IO) {
    if (betTxId.isBlank() || stakeAmount <= 0L) return@withContext
    val user = database.userDao().getUserById(userId)

    if (isRefund) {
      dao.updateGameProfitSettlement(betTxId, settleTxId, payoutAmount, CoinEconomyRules.STATUS_REFUNDED)
      reverseProfitBySourceTxInternal(
        sourceTxId = betTxId,
        reason = "Auto-reversal: game round refunded ($gameId / $roundId)",
        timestamp = timestamp
      )
      return@withContext
    }

    val (pct, profit) = CoinEconomyRules.calculateOfficialProfit(CoinEconomyRules.SOURCE_GAME, stakeAmount)
    val gameRec = GameProfitTransactionEntity(
      betTxId = betTxId,
      settleTxId = settleTxId,
      gameId = gameId,
      roundId = roundId,
      userId = userId,
      userLivoId = user?.livoId ?: 0L,
      username = user?.nickname.orEmpty().ifBlank { "Player" },
      stakeAmount = stakeAmount,
      payoutAmount = payoutAmount,
      officialProfitCoins = profit,
      status = CoinEconomyRules.STATUS_CONFIRMED,
      timestamp = timestamp
    )
    dao.insertGameProfitTxIgnore(gameRec)

    if (profit > 0L) {
      val record = CoinProfitRecordEntity(
        sourceTxId = betTxId,
        userId = userId,
        userLivoId = user?.livoId ?: 0L,
        username = user?.nickname.orEmpty().ifBlank { "Player" },
        profitSource = CoinEconomyRules.SOURCE_GAME,
        itemCategory = "GAME",
        itemName = gameId.replace('_', ' '),
        originalTransactionAmount = stakeAmount,
        eligibleFeeAmount = stakeAmount,
        profitPercentage = pct,
        officialProfitAmount = profit,
        status = CoinEconomyRules.STATUS_CONFIRMED,
        note = "Game round $roundId (${if (payoutAmount > 0L) "payout $payoutAmount" else "settled"})",
        timestamp = timestamp
      )
      val inserted = dao.insertProfitRecordIgnore(record)
      if (inserted != -1L) {
        mirrorProfitRecordToFirestore(record)
      }
    }
  }

  suspend fun recordLuckyGiftTransactionAndProfit(
    sourceTxId: String,
    rewardTxId: String,
    sender: UserEntity,
    receiver: UserEntity,
    roomId: String,
    giftId: String,
    giftName: String,
    quantity: Int,
    totalCoinsSpent: Long,
    multiplier: Int,
    rewardCoins: Long,
    prizePoolAfterCoins: Long,
    status: String = CoinEconomyRules.STATUS_CONFIRMED,
    timestamp: Long = System.currentTimeMillis()
  ) = withContext(Dispatchers.IO) {
    if (sourceTxId.isBlank() || totalCoinsSpent <= 0L) return@withContext
    val (pct, profit) = CoinEconomyRules.calculateOfficialProfit(CoinEconomyRules.SOURCE_LUCKY_GIFT, totalCoinsSpent)
    val lgTx = LuckyGiftTransactionEntity(
      sourceTxId = sourceTxId,
      rewardTxId = rewardTxId,
      senderUserId = sender.id,
      senderLivoId = sender.livoId,
      senderName = sender.nickname,
      receiverUserId = receiver.id,
      receiverName = receiver.nickname,
      roomId = roomId,
      giftId = giftId,
      giftName = giftName,
      quantity = quantity,
      totalCoinsSpent = totalCoinsSpent,
      multiplier = multiplier,
      rewardCoins = rewardCoins,
      prizePoolAfterCoins = prizePoolAfterCoins.coerceAtLeast(0L),
      officialProfitCoins = if (status == CoinEconomyRules.STATUS_CONFIRMED) profit else 0L,
      status = status,
      timestamp = timestamp
    )
    dao.insertLuckyGiftTxIgnore(lgTx)

    if (status == CoinEconomyRules.STATUS_CONFIRMED && profit > 0L) {
      val record = CoinProfitRecordEntity(
        sourceTxId = sourceTxId,
        userId = sender.id,
        userLivoId = sender.livoId,
        username = sender.nickname,
        profitSource = CoinEconomyRules.SOURCE_LUCKY_GIFT,
        itemCategory = "LUCKY_GIFT",
        itemName = giftName,
        originalTransactionAmount = totalCoinsSpent,
        eligibleFeeAmount = totalCoinsSpent,
        profitPercentage = pct,
        officialProfitAmount = profit,
        status = CoinEconomyRules.STATUS_CONFIRMED,
        note = if (multiplier > 0) "Lucky x$multiplier reward ($rewardCoins coins)" else "No bonus multiplier",
        timestamp = timestamp
      )
      val inserted = dao.insertProfitRecordIgnore(record)
      if (inserted != -1L) {
        mirrorProfitRecordToFirestore(record)
      }
    }
  }

  /**
   * Exchange Profit: 30% official profit calculated from the CONFIGURED EXCHANGE FEE.
   * Records exchange amount, fee amount, official profit (30% of fee), and user received amount separately.
   */
  suspend fun recordExchangeProfit(
    exchangeTxId: String,
    user: UserEntity,
    diamondsExchanged: Long,
    configuredFeeAmount: Long,
    coinsUserReceived: Long,
    status: String = CoinEconomyRules.STATUS_CONFIRMED,
    timestamp: Long = System.currentTimeMillis()
  ) = withContext(Dispatchers.IO) {
    if (exchangeTxId.isBlank() || configuredFeeAmount <= 0L) return@withContext
    if (status != CoinEconomyRules.STATUS_CONFIRMED) return@withContext

    val (pct, officialProfit) = CoinEconomyRules.calculateOfficialProfit(
      CoinEconomyRules.SOURCE_EXCHANGE,
      configuredFeeAmount
    )
    if (officialProfit <= 0L) return@withContext

    val record = CoinProfitRecordEntity(
      sourceTxId = "EX-$exchangeTxId",
      userId = user.id,
      userLivoId = user.livoId,
      username = user.nickname,
      profitSource = CoinEconomyRules.SOURCE_EXCHANGE,
      itemCategory = "EXCHANGE",
      itemName = "Diamond → Coin Exchange",
      originalTransactionAmount = diamondsExchanged,
      eligibleFeeAmount = configuredFeeAmount,
      profitPercentage = pct,
      officialProfitAmount = officialProfit,
      status = CoinEconomyRules.STATUS_CONFIRMED,
      note = "Exchanged $diamondsExchanged • Fee $configuredFeeAmount • Profit $officialProfit (30% of fee) • User received $coinsUserReceived",
      timestamp = timestamp
    )
    val inserted = dao.insertProfitRecordIgnore(record)
    if (inserted != -1L) {
      mirrorProfitRecordToFirestore(record)
    }
  }

  suspend fun recordVipPurchaseAndProfit(
    sourceTxId: String,
    buyer: UserEntity,
    recipient: UserEntity,
    isGift: Boolean,
    vipLevel: Int,
    durationDays: Int,
    configuredPriceCoins: Long,
    netCoinsCharged: Long,
    isPaidPurchase: Boolean,
    startsAt: Long,
    expiresAt: Long,
    timestamp: Long = System.currentTimeMillis()
  ) = withContext(Dispatchers.IO) {
    if (sourceTxId.isBlank()) return@withContext
    val officialProfit = if (isPaidPurchase && netCoinsCharged > 0L) netCoinsCharged else 0L
    val purchase = VipPurchaseEntity(
      sourceTxId = sourceTxId,
      buyerUserId = buyer.id,
      buyerLivoId = buyer.livoId,
      buyerName = buyer.nickname,
      recipientUserId = recipient.id,
      recipientLivoId = recipient.livoId,
      recipientName = recipient.nickname,
      isGift = isGift,
      vipLevel = vipLevel,
      durationDays = durationDays,
      configuredPriceCoins = configuredPriceCoins,
      netCoinsCharged = netCoinsCharged,
      officialProfitCoins = officialProfit,
      isPaidPurchase = isPaidPurchase,
      startsAt = startsAt,
      expiresAt = expiresAt,
      status = CoinEconomyRules.STATUS_CONFIRMED,
      timestamp = timestamp
    )
    dao.insertVipPurchaseIgnore(purchase)

    // CRITICAL: Only paid purchases count as VIP revenue in Coin Profit (never free grants/rewards!)
    if (isPaidPurchase && officialProfit > 0L) {
      val (pct, _) = CoinEconomyRules.calculateOfficialProfit(CoinEconomyRules.SOURCE_VIP, officialProfit)
      val record = CoinProfitRecordEntity(
        sourceTxId = sourceTxId,
        userId = buyer.id,
        userLivoId = buyer.livoId,
        username = buyer.nickname,
        profitSource = CoinEconomyRules.SOURCE_VIP,
        itemCategory = CoinEconomyRules.CAT_VIP,
        itemName = "VIP $vipLevel (${durationDays}d)${if (isGift) " Gift → ${recipient.nickname}" else ""}",
        originalTransactionAmount = netCoinsCharged,
        eligibleFeeAmount = netCoinsCharged,
        profitPercentage = pct,
        officialProfitAmount = officialProfit,
        status = CoinEconomyRules.STATUS_CONFIRMED,
        note = if (isGift) "Gifted VIP $vipLevel to ${recipient.nickname} (ID ${recipient.livoId})" else "Self VIP $vipLevel purchase",
        timestamp = timestamp
      )
      val inserted = dao.insertProfitRecordIgnore(record)
      if (inserted != -1L) {
        mirrorProfitRecordToFirestore(record)
      }
    }
  }

  suspend fun recordStorePurchaseAndProfit(
    sourceTxId: String,
    user: UserEntity,
    itemId: String,
    itemName: String,
    rawItemType: String,
    durationDays: Int,
    configuredPriceCoins: Long,
    isPaidPurchase: Boolean = true,
    timestamp: Long = System.currentTimeMillis()
  ) = withContext(Dispatchers.IO) {
    if (sourceTxId.isBlank()) return@withContext
    val category = CoinEconomyRules.normalizeStoreCategory(rawItemType)
    val officialProfit = if (isPaidPurchase && configuredPriceCoins > 0L) configuredPriceCoins else 0L
    val storePurchase = StorePurchaseEntity(
      sourceTxId = sourceTxId,
      userId = user.id,
      userLivoId = user.livoId,
      username = user.nickname,
      itemId = itemId,
      itemName = itemName,
      itemCategory = category,
      durationDays = durationDays,
      configuredPriceCoins = configuredPriceCoins,
      officialProfitCoins = officialProfit,
      isPaidPurchase = isPaidPurchase,
      status = CoinEconomyRules.STATUS_CONFIRMED,
      timestamp = timestamp
    )
    dao.insertStorePurchaseIgnore(storePurchase)

    // CRITICAL: Free rewards / zero-price items NEVER count in Coin Profit
    if (isPaidPurchase && officialProfit > 0L) {
      val (pct, _) = CoinEconomyRules.calculateOfficialProfit(CoinEconomyRules.SOURCE_STORE, officialProfit)
      val record = CoinProfitRecordEntity(
        sourceTxId = sourceTxId,
        userId = user.id,
        userLivoId = user.livoId,
        username = user.nickname,
        profitSource = CoinEconomyRules.SOURCE_STORE,
        itemCategory = category,
        itemName = itemName,
        originalTransactionAmount = configuredPriceCoins,
        eligibleFeeAmount = configuredPriceCoins,
        profitPercentage = pct,
        officialProfitAmount = officialProfit,
        status = CoinEconomyRules.STATUS_CONFIRMED,
        note = "Store item category: $category",
        timestamp = timestamp
      )
      val inserted = dao.insertProfitRecordIgnore(record)
      if (inserted != -1L) {
        mirrorProfitRecordToFirestore(record)
      }
    }
  }

  /**
   * Unclaimed Lucky Bag (LP) coins after the 5-second post-countdown open window expires
   * are recorded idempotently as 100% Official Coin Profit.
   */
  suspend fun recordUnclaimedLuckyBagProfit(
    eventId: String,
    senderUserId: String,
    senderLivoId: Long,
    senderName: String,
    eventTitle: String,
    totalAmount: Long,
    claimedAmount: Long,
    unclaimedAmount: Long,
    timestamp: Long = System.currentTimeMillis()
  ) = withContext(Dispatchers.IO) {
    if (eventId.isBlank() || unclaimedAmount <= 0L) return@withContext
    val record = CoinProfitRecordEntity(
      sourceTxId = "LPEXP-$eventId",
      userId = senderUserId,
      userLivoId = senderLivoId,
      username = senderName.ifBlank { "MILO Host" },
      profitSource = CoinEconomyRules.SOURCE_LUCKY_BAG,
      itemCategory = "LUCKY_BAG_UNCLAIMED",
      itemName = "Unclaimed LP: $eventTitle",
      originalTransactionAmount = totalAmount,
      eligibleFeeAmount = unclaimedAmount,
      profitPercentage = CoinEconomyRules.PROFIT_PERCENT_LUCKY_BAG,
      officialProfitAmount = unclaimedAmount,
      status = CoinEconomyRules.STATUS_CONFIRMED,
      note = "Expired after 5s open window • Claimed $claimedAmount / $totalAmount • Leftover $unclaimedAmount added to Coin Profit",
      timestamp = timestamp
    )
    val inserted = dao.insertProfitRecordIgnore(record)
    if (inserted != -1L) {
      mirrorProfitRecordToFirestore(record)
    }
  }

  // ==========================================================================
  // 2. Refund Reversal (Authorized Admin Only + Idempotent)
  // ==========================================================================

  suspend fun adminReverseProfitTransaction(
    profitId: String,
    reason: String
  ): Result<CoinProfitRecordEntity> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser()
    if (!isAuthorizedOfficial(actor)) {
      return@withContext Result.failure(SecurityException("Only authorized Official Panel administrators can reverse profit records."))
    }
    val original = dao.getProfitById(profitId)
      ?: return@withContext Result.failure(NoSuchElementException("Profit record not found."))
    val rev = reverseProfitBySourceTxInternal(
      sourceTxId = original.sourceTxId,
      reason = "Admin reversal by ${actor!!.nickname}: ${reason.ifBlank { "Transaction refunded" }}"
    ) ?: return@withContext Result.failure(IllegalStateException("Transaction is already reversed or refunded."))

    database.socialDao().insertAuditLog(
      AuditLogEntity(
        actorId = actor.id,
        actorName = actor.nickname,
        actorRole = actor.role.name,
        action = "COIN_PROFIT_REFUND_REVERSAL",
        targetType = "COIN_PROFIT",
        targetId = original.profitId,
        previousValue = "${original.officialProfitAmount} (${original.status})",
        newValue = "${rev.officialProfitAmount} (REVERSED)",
        reason = reason.ifBlank { "Refund reversal" },
        details = "Reversed ${original.profitSource} profit for tx ${original.sourceTxId}"
      )
    )
    Result.success(rev)
  }

  internal suspend fun reverseProfitBySourceTxInternal(
    sourceTxId: String,
    reason: String,
    timestamp: Long = System.currentTimeMillis()
  ): CoinProfitRecordEntity? {
    val original = dao.getProfitBySourceTxId(sourceTxId) ?: return null
    if (original.isReversal || original.status == CoinEconomyRules.STATUS_REFUNDED) return null
    val reversalSourceId = "REV-$sourceTxId"
    if (dao.getProfitBySourceTxId(reversalSourceId) != null) return null

    dao.updateProfitStatus(original.profitId, CoinEconomyRules.STATUS_REFUNDED)
    when (original.profitSource) {
      CoinEconomyRules.SOURCE_LUCKY_GIFT -> dao.updateLuckyGiftTxStatus(sourceTxId, CoinEconomyRules.STATUS_REFUNDED)
      CoinEconomyRules.SOURCE_VIP -> dao.updateVipPurchaseStatus(sourceTxId, CoinEconomyRules.STATUS_REFUNDED)
      CoinEconomyRules.SOURCE_STORE -> dao.updateStorePurchaseStatus(sourceTxId, CoinEconomyRules.STATUS_REFUNDED)
    }

    val reversalRecord = CoinProfitRecordEntity(
      sourceTxId = reversalSourceId,
      userId = original.userId,
      userLivoId = original.userLivoId,
      username = original.username,
      profitSource = original.profitSource,
      itemCategory = original.itemCategory,
      itemName = "${original.itemName} (Refund Reversal)",
      originalTransactionAmount = -original.originalTransactionAmount,
      eligibleFeeAmount = -original.eligibleFeeAmount,
      profitPercentage = original.profitPercentage,
      officialProfitAmount = -original.officialProfitAmount,
      status = CoinEconomyRules.STATUS_REVERSED,
      isReversal = true,
      reversalOfProfitId = original.profitId,
      note = reason,
      timestamp = timestamp
    )
    val inserted = dao.insertProfitRecordIgnore(reversalRecord)
    if (inserted != -1L) {
      mirrorProfitRecordToFirestore(reversalRecord)
      return reversalRecord
    }
    return null
  }

  // ==========================================================================
  // 3. Official Free Rewards Sending System (NEVER counted in Coin Profit!)
  // ==========================================================================

  suspend fun lookupUserByIdOrMiloId(query: String): UserEntity? = withContext(Dispatchers.IO) {
    val clean = query.trim()
    if (clean.isBlank()) return@withContext null
    clean.toLongOrNull()?.let { num ->
      database.userDao().getUserByLivoId(num)?.let { return@withContext it }
    }
    database.userDao().getUserById(clean)
  }

  suspend fun sendOfficialFreeReward(
    receiverUserId: String,
    category: String,
    itemId: String,
    itemName: String,
    coinAmount: Long = 0L,
    vipLevel: Int = 0,
    durationDays: Int = 30, // -1 = permanent
    note: String = ""
  ): Result<OfficialRewardHistoryEntity> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser()
    if (!isAuthorizedOfficial(actor)) {
      return@withContext Result.failure(SecurityException("Only authorized Official Panel accounts can send Official Rewards."))
    }
    val receiver = database.userDao().getUserById(receiverUserId)
      ?: return@withContext Result.failure(NoSuchElementException("Recipient account not found."))

    val normCat = CoinEconomyRules.normalizeStoreCategory(category)
    val now = System.currentTimeMillis()
    val expiresAt = if (durationDays > 0) now + durationDays.toLong() * 86_400_000L else -1L
    val rewardId = "OREW-${UUID.randomUUID().toString().replace("-", "").take(12).uppercase()}"

    when (normCat) {
      CoinEconomyRules.CAT_COINS -> {
        if (coinAmount <= 0L) {
          return@withContext Result.failure(IllegalArgumentException("Coin amount must be greater than zero."))
        }
        database.withTransaction {
          val wallet = database.walletDao().getWallet(receiver.id) ?: CoinWalletEntity(userId = receiver.id)
          val updatedWallet = wallet.copy(balance = wallet.balance + coinAmount, updatedAt = now)
          database.walletDao().insertOrUpdateWallet(updatedWallet)
          val tx = CoinTransactionEntity(
            transactionId = "TX-OFFREW-$rewardId",
            userId = receiver.id,
            amount = coinAmount,
            balanceBefore = wallet.balance,
            balanceAfter = updatedWallet.balance,
            type = "OFFICIAL_FREE_REWARD",
            referenceId = rewardId,
            description = "Official Free Reward: +$coinAmount Coins${if (note.isNotBlank()) " ($note)" else ""}",
            timestamp = now
          )
          database.walletDao().insertTransaction(tx)
          cloudWriters()?.syncWallet(updatedWallet)
          cloudWriters()?.syncCoinTransaction(tx)
        }
      }

      CoinEconomyRules.CAT_VIP -> {
        if (vipLevel !in 1..7) {
          return@withContext Result.failure(IllegalArgumentException("Select a valid VIP level (1–7)."))
        }
        val safeDays = if (durationDays <= 0) 30 else durationDays
        val vipRes = vipEngineProvider().adminAssignOrExtendVip(
          targetLivoId = receiver.livoId,
          vipLevel = vipLevel,
          durationDays = safeDays,
          reason = note.ifBlank { "Official Free Reward" }
        )
        if (vipRes.isFailure) {
          return@withContext Result.failure(vipRes.exceptionOrNull() ?: IllegalStateException("VIP delivery failed."))
        }
      }

      else -> {
        // Cosmetic Backpack delivery: Frames, Badges, Profile Cards, Chat Bubbles, Entry Effects, Sound Waves, Rides
        val assetType = when (normCat) {
          CoinEconomyRules.CAT_FRAME -> "FRAME"
          CoinEconomyRules.CAT_BADGE -> "BADGE"
          CoinEconomyRules.CAT_PROFILE_CARD -> "PROFILE_CARD"
          CoinEconomyRules.CAT_CHAT_BUBBLE -> "BUBBLE"
          CoinEconomyRules.CAT_ENTRY_EFFECT -> "ENTRY_EFFECT"
          CoinEconomyRules.CAT_SOUND_WAVE -> "SOUND_WAVE"
          CoinEconomyRules.CAT_RIDE -> "RIDE"
          else -> "FRAME"
        }
        val resolvedAssetId = itemId.ifBlank { "official_rew_${normCat.lowercase()}_${now % 100000}" }
        val resolvedName = itemName.ifBlank { "Official $normCat Reward" }
        val assignRes = assetsEngineProvider().assignDecorationToUser(
          targetUserId = receiver.id,
          assetType = assetType,
          assetId = resolvedAssetId,
          assetName = resolvedName,
          durationDays = durationDays
        )
        if (assignRes.isFailure) {
          return@withContext Result.failure(assignRes.exceptionOrNull() ?: IllegalStateException("Backpack delivery failed."))
        }
      }
    }

    val history = OfficialRewardHistoryEntity(
      rewardId = rewardId,
      senderAdminId = actor!!.id,
      senderAdminLivoId = actor.livoId,
      senderAdminName = actor.nickname,
      receiverUserId = receiver.id,
      receiverLivoId = receiver.livoId,
      receiverName = receiver.nickname,
      receiverAvatar = receiver.avatarUrl,
      category = normCat,
      itemId = itemId,
      itemName = when (normCat) {
        CoinEconomyRules.CAT_COINS -> "+${CoinEconomyRules.formatShortCoins(coinAmount)} Coins"
        CoinEconomyRules.CAT_VIP -> "VIP $vipLevel (${if (durationDays > 0) "${durationDays}d" else "30d"})"
        else -> itemName.ifBlank { "Official $normCat Reward" }
      },
      coinAmount = if (normCat == CoinEconomyRules.CAT_COINS) coinAmount else 0L,
      vipLevel = if (normCat == CoinEconomyRules.CAT_VIP) vipLevel else 0,
      durationDays = if (normCat == CoinEconomyRules.CAT_COINS) 0 else durationDays,
      expiresAt = if (normCat == CoinEconomyRules.CAT_COINS) -1L else expiresAt,
      isPaidRevenue = false, // NEVER counted in Coin Profit!
      note = note.trim(),
      status = "DELIVERED",
      timestamp = now
    )
    dao.insertOfficialRewardHistory(history)

    val notif = NotificationEntity(
      userId = receiver.id,
      title = "Official Reward Received!",
      content = "You received ${history.itemName} from Official Panel${if (note.isNotBlank()) ": $note" else ". Check your Backpack or Wallet!"}",
      type = if (normCat == CoinEconomyRules.CAT_COINS) "COIN" else "SYSTEM",
      timestamp = now
    )
    database.socialDao().insertNotification(notif)
    cloudWriters()?.syncNotification(notif)

    database.socialDao().insertAuditLog(
      AuditLogEntity(
        actorId = actor.id,
        actorName = actor.nickname,
        actorRole = actor.role.name,
        action = "OFFICIAL_FREE_REWARD_SENT",
        targetType = "USER",
        targetId = receiver.id,
        newValue = "${history.category}: ${history.itemName} (FREE, excluded from Coin Profit)",
        reason = note.ifBlank { "Official reward" },
        details = "Sent free official reward to ${receiver.nickname} (ID ${receiver.livoId})"
      )
    )

    mirrorOfficialRewardToFirestore(history)
    onUserMutated(receiver.id)
    Result.success(history)
  }

  // ==========================================================================
  // 4. Pure Dashboard Aggregation Helpers (Tested via JVM Unit Tests)
  // ==========================================================================

  companion object {
    fun startOfDayMillis(timestamp: Long): Long {
      val cal = Calendar.getInstance()
      cal.timeInMillis = timestamp
      cal.set(Calendar.HOUR_OF_DAY, 0)
      cal.set(Calendar.MINUTE, 0)
      cal.set(Calendar.SECOND, 0)
      cal.set(Calendar.MILLISECOND, 0)
      return cal.timeInMillis
    }

    fun startOfWeekMillis(timestamp: Long): Long {
      val cal = Calendar.getInstance()
      cal.timeInMillis = startOfDayMillis(timestamp)
      cal.set(Calendar.DAY_OF_WEEK, cal.firstDayOfWeek)
      return cal.timeInMillis
    }

    fun startOfMonthMillis(timestamp: Long): Long {
      val cal = Calendar.getInstance()
      cal.timeInMillis = startOfDayMillis(timestamp)
      cal.set(Calendar.DAY_OF_MONTH, 1)
      return cal.timeInMillis
    }

    /**
     * Sums CONFIRMED and offsetting REVERSED entries only.
     * PENDING, CANCELLED, and refunded originals offset cleanly so net totals are 100% exact.
     */
    fun computeDashboardSummary(
      records: List<CoinProfitRecordEntity>,
      nowMillis: Long = System.currentTimeMillis()
    ): CoinProfitDashboardSummary {
      val todayStart = startOfDayMillis(nowMillis)
      val yesterdayStart = todayStart - 86_400_000L
      val weekStart = startOfWeekMillis(nowMillis)
      val monthStart = startOfMonthMillis(nowMillis)

      // Count confirmed rows + refunded originals paired with their negative reversal rows;
      // exclude PENDING and CANCELLED completely.
      val eligible = records.filter { r ->
        r.status == CoinEconomyRules.STATUS_CONFIRMED ||
          r.status == CoinEconomyRules.STATUS_REFUNDED ||
          r.status == CoinEconomyRules.STATUS_REVERSED
      }

      var today = 0L
      var yesterday = 0L
      var thisWeek = 0L
      var thisMonth = 0L
      var lifetime = 0L
      var game = 0L
      var luckyGift = 0L
      var exchange = 0L
      var vip = 0L
      var store = 0L
      var luckyBag = 0L
      var agencyPayoutDeductions = 0L
      var roomPayoutDeductions = 0L
      val storeByCat = mutableMapOf<String, Long>()

      eligible.forEach { r ->
        val amt = r.officialProfitAmount
        lifetime += amt
        if (r.timestamp >= todayStart) today += amt
        if (r.timestamp in yesterdayStart until todayStart) yesterday += amt
        if (r.timestamp >= weekStart) thisWeek += amt
        if (r.timestamp >= monthStart) thisMonth += amt

        when (r.profitSource.uppercase()) {
          CoinEconomyRules.SOURCE_GAME -> game += amt
          CoinEconomyRules.SOURCE_LUCKY_GIFT -> luckyGift += amt
          CoinEconomyRules.SOURCE_EXCHANGE -> exchange += amt
          CoinEconomyRules.SOURCE_VIP -> vip += amt
          CoinEconomyRules.SOURCE_LUCKY_BAG -> luckyBag += amt
          CoinEconomyRules.SOURCE_AGENCY_PAYOUT -> agencyPayoutDeductions += kotlin.math.abs(amt)
          CoinEconomyRules.SOURCE_ROOM_PAYOUT -> roomPayoutDeductions += kotlin.math.abs(amt)
          CoinEconomyRules.SOURCE_STORE -> {
            store += amt
            val cat = r.itemCategory.ifBlank { CoinEconomyRules.CAT_OTHER_STORE }
            storeByCat[cat] = (storeByCat[cat] ?: 0L) + amt
          }
        }
      }

      return CoinProfitDashboardSummary(
        todayProfit = today,
        yesterdayProfit = yesterday,
        thisWeekProfit = thisWeek,
        thisMonthProfit = thisMonth,
        lifetimeProfit = lifetime,
        gameProfit = game,
        luckyGiftProfit = luckyGift,
        exchangeProfit = exchange,
        vipProfit = vip,
        storeProfit = store,
        luckyBagProfit = luckyBag,
        agencyDailyPayoutDeductions = agencyPayoutDeductions,
        roomWeeklyPayoutDeductions = roomPayoutDeductions,
        storeByCategory = storeByCat
      )
    }

    fun computeLuckyGiftAnalytics(
      txs: List<LuckyGiftTransactionEntity>,
      nowMillis: Long = System.currentTimeMillis()
    ): LuckyGiftAnalyticsSummary {
      val todayStart = startOfDayMillis(nowMillis)
      val monthStart = startOfMonthMillis(nowMillis)
      val confirmed = txs.filter { it.status == CoinEconomyRules.STATUS_CONFIRMED }

      val multCounts = mutableMapOf<Int, Int>()
      CoinEconomyRules.LUCKY_GIFT_MULTIPLIERS.forEach { multCounts[it] = 0 }

      var totalRev = 0L
      var totalProfit = 0L
      var totalRewards = 0L
      var todayRev = 0L
      var todayProfit = 0L
      var monthRev = 0L
      var monthProfit = 0L

      confirmed.forEach { tx ->
        totalRev += tx.totalCoinsSpent
        totalProfit += tx.officialProfitCoins
        totalRewards += tx.rewardCoins
        if (tx.timestamp >= todayStart) {
          todayRev += tx.totalCoinsSpent
          todayProfit += tx.officialProfitCoins
        }
        if (tx.timestamp >= monthStart) {
          monthRev += tx.totalCoinsSpent
          monthProfit += tx.officialProfitCoins
        }
        if (tx.multiplier in CoinEconomyRules.LUCKY_GIFT_MULTIPLIERS) {
          multCounts[tx.multiplier] = (multCounts[tx.multiplier] ?: 0) + 1
        }
      }

      return LuckyGiftAnalyticsSummary(
        totalGiftRevenueCoins = totalRev,
        totalOfficialProfitCoins = totalProfit,
        totalRewardsPaidCoins = totalRewards,
        totalTransactions = confirmed.size,
        todayRevenueCoins = todayRev,
        todayProfitCoins = todayProfit,
        monthRevenueCoins = monthRev,
        monthProfitCoins = monthProfit,
        multiplierCounts = multCounts
      )
    }
  }
}
