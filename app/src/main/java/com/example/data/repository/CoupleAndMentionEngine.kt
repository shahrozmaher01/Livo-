package com.example.data.repository

import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.remote.cloud.LivoCloudWriters
import com.example.data.remote.cloud.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class CoupleAndMentionEngine(
  private val database: LivoDatabase,
  private val getCurrentUser: () -> UserEntity?,
  private val cloudWriters: () -> LivoCloudWriters
) {
  private val dao = database.platformUpgradeDao()

  fun observeRequestsForUser(userId: String): Flow<List<CoupleRequestEntity>> = dao.observeCoupleRequestsForUser(userId)
  fun observeActiveCoupleForUser(userId: String): Flow<CoupleRelationshipEntity?> = dao.observeActiveCoupleForUser(userId)
  fun observeTopCouples(): Flow<List<CoupleRelationshipEntity>> = dao.observeTopCoupleRelationships()
  fun observeCoupleHistory(relationshipId: String): Flow<List<CoupleHistoryEntity>> = dao.observeCoupleHistory(relationshipId)
  fun observePrivacy(userId: String): Flow<CouplePrivacyEntity> =
    dao.observeCouplePrivacy(userId).map { it ?: CouplePrivacyEntity(userId = userId) }
  fun observeMentionsForUser(userId: String): Flow<List<MentionEntity>> = dao.observeMentionsForUser(userId)

  companion object {
    const val CP_BIND_COST_COINS = 500_000L
  }

  suspend fun sendCoupleRequest(
    targetUserId: String,
    relationshipTitle: String,
    message: String = ""
  ): Result<String> = withContext(Dispatchers.IO) {
    val sender = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (sender.id == targetUserId) {
      return@withContext Result.failure(IllegalArgumentException("You cannot send a CP request to yourself."))
    }
    val receiver = database.userDao().getUserById(targetUserId)
      ?: return@withContext Result.failure(IllegalArgumentException("User not found"))

    val senderActive = dao.getActiveCoupleForUser(sender.id)
    if (senderActive != null) {
      return@withContext Result.failure(IllegalStateException("You already have an active CP partner. End that relationship first."))
    }
    val receiverActive = dao.getActiveCoupleForUser(targetUserId)
    if (receiverActive != null) {
      return@withContext Result.failure(IllegalStateException("${receiver.nickname} already has an active CP partner."))
    }

    val existingPending = dao.findPendingCoupleRequestBetween(sender.id, targetUserId)
    if (existingPending != null) {
      return@withContext Result.failure(IllegalStateException("A pending CP request already exists with ${receiver.nickname}."))
    }

    val privacy = dao.getCouplePrivacy(targetUserId)
    if (privacy != null && !privacy.allowCpRequests) {
      return@withContext Result.failure(IllegalStateException("${receiver.nickname} has disabled incoming CP requests."))
    }

    val wallet = database.walletDao().getWallet(sender.id)
      ?: return@withContext Result.failure(IllegalStateException("Wallet not initialized"))
    val pendingOutgoingCount = dao.countPendingOutgoingCoupleRequests(sender.id)
    val reservedCoins = pendingOutgoingCount * CP_BIND_COST_COINS
    if ((wallet.balance - reservedCoins) < CP_BIND_COST_COINS) {
      return@withContext Result.failure(
        IllegalStateException("Insufficient coins for CP Bind (500,000 Coins required; available after pending requests: ${(wallet.balance - reservedCoins).coerceAtLeast(0L)}).")
      )
    }

    val req = CoupleRequestEntity(
      senderId = sender.id,
      senderLivoId = sender.livoId,
      senderName = sender.nickname,
      senderAvatar = sender.avatarUrl,
      receiverId = receiver.id,
      receiverLivoId = receiver.livoId,
      receiverName = receiver.nickname,
      receiverAvatar = receiver.avatarUrl,
      relationshipTitle = relationshipTitle.ifBlank { "Soulmate" },
      message = message.trim().take(200),
      bindCostCoins = CP_BIND_COST_COINS,
      coinSettled = false,
      status = "PENDING"
    )
    dao.upsertCoupleRequest(req)
    cloudWriters().syncCoupleRequest(req)

    val notif = NotificationEntity(
      userId = receiver.id,
      title = "New CP Request (500,000 Coins)",
      content = "${sender.nickname} (ID: ${sender.livoId}) wants to bind ${req.relationshipTitle} CP with you!",
      type = "CP_REQUEST"
    )
    database.socialDao().insertNotification(notif)
    cloudWriters().syncNotification(notif)
    Result.success("CP request sent to ${receiver.nickname} (500,000 Coins charged upon acceptance)")
  }

  suspend fun respondToCoupleRequest(requestId: String, accept: Boolean): Result<String> = withContext(Dispatchers.IO) {
    val current = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val req = dao.getCoupleRequestById(requestId)
      ?: return@withContext Result.failure(IllegalArgumentException("CP request not found"))

    if (req.status != "PENDING") {
      return@withContext Result.failure(IllegalStateException("This request has already been ${req.status.lowercase()}."))
    }
    val now = System.currentTimeMillis()
    if (!accept) {
      val updatedStatus = if (current.id == req.senderId) "CANCELLED" else "REJECTED"
      val updated = req.copy(status = updatedStatus, respondedAt = now)
      dao.upsertCoupleRequest(updated)
      cloudWriters().syncCoupleRequest(updated)
      if (updatedStatus == "REJECTED") {
        val rejectNotif = NotificationEntity(
          userId = req.senderId,
          title = "CP Request Declined",
          content = "${current.nickname} declined your CP request. No coins were deducted.",
          type = "CP_REJECTED"
        )
        database.socialDao().insertNotification(rejectNotif)
        cloudWriters().syncNotification(rejectNotif)
      }
      return@withContext Result.success("CP request $updatedStatus (0 coins deducted)")
    }

    if (current.id != req.receiverId) {
      return@withContext Result.failure(IllegalStateException("Only the recipient can accept a CP request."))
    }

    if (dao.getActiveCoupleForUser(req.senderId) != null || dao.getActiveCoupleForUser(req.receiverId) != null) {
      val cancelled = req.copy(status = "CANCELLED", respondedAt = now)
      dao.upsertCoupleRequest(cancelled)
      cloudWriters().syncCoupleRequest(cancelled)
      return@withContext Result.failure(IllegalStateException("One of the users already has an active CP partner."))
    }

    val cost = req.bindCostCoins.takeIf { it > 0L } ?: CP_BIND_COST_COINS
    val canDirectSettleSenderWallet = current.id == req.senderId || current.role == UserRole.OFFICIAL
    val senderWallet = if (canDirectSettleSenderWallet) database.walletDao().getWallet(req.senderId) else null
    if (canDirectSettleSenderWallet && senderWallet != null && senderWallet.balance < cost) {
      return@withContext Result.failure(
        IllegalStateException("${req.senderName} no longer has enough coins ($cost required).")
      )
    }

    var settledNow = false
    if (canDirectSettleSenderWallet && senderWallet != null && senderWallet.balance >= cost) {
      deductCpBindCoinsFromSender(req, cost, now)
      settledNow = true
    }

    val accepted = req.copy(status = "ACCEPTED", coinSettled = settledNow, respondedAt = now)
    dao.upsertCoupleRequest(accepted)
    cloudWriters().syncCoupleRequest(accepted)

    val rel = CoupleRelationshipEntity(
      partnerOneId = req.senderId,
      partnerOneLivoId = req.senderLivoId,
      partnerOneName = req.senderName,
      partnerOneAvatar = req.senderAvatar,
      partnerTwoId = req.receiverId,
      partnerTwoLivoId = req.receiverLivoId,
      partnerTwoName = req.receiverName,
      partnerTwoAvatar = req.receiverAvatar,
      relationshipTitle = req.relationshipTitle,
      status = "ACTIVE",
      couplePoints = 100L,
      coupleLevel = 1,
      connectedAt = now,
      anniversaryAt = now
    )
    dao.upsertCoupleRelationship(rel)
    dao.insertCoupleHistory(
      CoupleHistoryEntity(
        relationshipId = rel.relationshipId,
        senderId = req.senderId,
        receiverId = req.receiverId,
        eventType = "FORMED",
        pointsAdded = 100L,
        details = "${req.senderName} & ${req.receiverName} became ${req.relationshipTitle} partners (${cost} Coins)!"
      )
    )
    cloudWriters().syncCoupleRelationship(rel)

    val senderNotif = NotificationEntity(
      userId = req.senderId,
      title = "CP Request Accepted",
      content = "${req.receiverName} accepted your ${req.relationshipTitle} CP request (${cost} Coins deducted).",
      type = "CP_ACCEPTED"
    )
    database.socialDao().insertNotification(senderNotif)
    cloudWriters().syncNotification(senderNotif)
    Result.success("You and ${req.senderName} are now ${req.relationshipTitle} partners!")
  }

  suspend fun settleAcceptedOutgoingCoupleRequest(req: CoupleRequestEntity) = withContext(Dispatchers.IO) {
    if (req.status != "ACCEPTED" || req.coinSettled) return@withContext
    val current = getCurrentUser() ?: return@withContext
    if (current.id != req.senderId) return@withContext
    val local = dao.getCoupleRequestById(req.requestId)
    if (local != null && local.coinSettled) return@withContext

    val cost = req.bindCostCoins.takeIf { it > 0L } ?: CP_BIND_COST_COINS
    val now = System.currentTimeMillis()
    deductCpBindCoinsFromSender(req, cost, now)
    val settled = req.copy(coinSettled = true)
    dao.upsertCoupleRequest(settled)
    cloudWriters().syncCoupleRequest(settled)
  }

  private suspend fun deductCpBindCoinsFromSender(req: CoupleRequestEntity, cost: Long, now: Long) {
    val txId = "TX-CP-${req.requestId.take(16)}"
    if (database.walletDao().getTransactionById(txId) != null) return
    val wallet = database.walletDao().getWallet(req.senderId) ?: return
    val newBalance = (wallet.balance - cost).coerceAtLeast(0L)
    val actualSpent = (wallet.balance - newBalance).coerceAtLeast(0L)
    val updatedWallet = wallet.copy(
      balance = newBalance,
      totalSpent = wallet.totalSpent + actualSpent,
      updatedAt = now
    )
    database.walletDao().insertOrUpdateWallet(updatedWallet)
    val tx = CoinTransactionEntity(
      transactionId = txId,
      userId = req.senderId,
      amount = -actualSpent,
      balanceBefore = wallet.balance,
      balanceAfter = newBalance,
      type = "CP_BIND",
      referenceId = req.requestId,
      description = "CP Bind with ${req.receiverName} (${req.relationshipTitle})"
    )
    database.walletDao().insertTransaction(tx)
    if (actualSpent > 0L) {
      val profitRecord = CoinProfitRecordEntity(
        profitId = "PRF-CPBIND-${req.requestId.take(16)}",
        sourceTxId = txId,
        userId = req.senderId,
        userLivoId = req.senderLivoId,
        username = req.senderName,
        profitSource = CoinEconomyRules.SOURCE_STORE,
        itemCategory = "CP_BIND_CARD",
        itemName = "CP Bind Card (${req.relationshipTitle})",
        originalTransactionAmount = actualSpent,
        eligibleFeeAmount = actualSpent,
        profitPercentage = 100,
        officialProfitAmount = actualSpent,
        status = CoinEconomyRules.STATUS_CONFIRMED,
        note = "CP Bind Card fee with ${req.receiverName} (100% to Official Profit)"
      )
      database.coinEconomyDao().insertProfitRecordIgnore(profitRecord)
    }
    cloudWriters().syncWallet(updatedWallet, asAdminAction = true)
    cloudWriters().syncCoinTransaction(tx, asAdminAction = true)
  }

  suspend fun endRelationship(relationshipId: String): Result<String> = withContext(Dispatchers.IO) {
    val current = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val rel = dao.getActiveCoupleForUser(current.id)
      ?: return@withContext Result.failure(IllegalStateException("No active CP relationship found"))
    if (rel.relationshipId != relationshipId) {
      return@withContext Result.failure(IllegalStateException("Relationship mismatch"))
    }
    val now = System.currentTimeMillis()
    val ended = rel.copy(status = "ENDED", endedAt = now)
    dao.upsertCoupleRelationship(ended)
    val partnerId = if (rel.partnerOneId == current.id) rel.partnerTwoId else rel.partnerOneId
    dao.insertCoupleHistory(
      CoupleHistoryEntity(
        relationshipId = rel.relationshipId,
        senderId = current.id,
        receiverId = partnerId,
        eventType = "ENDED",
        pointsAdded = 0L,
        details = "${current.nickname} unbound the CP relationship"
      )
    )
    val unbindNotif = NotificationEntity(
      userId = partnerId,
      title = "CP Relationship Unbound",
      content = "${current.nickname} ended your ${rel.relationshipTitle} CP relationship. Relationship history is preserved.",
      type = "CP_UNBOUND"
    )
    database.socialDao().insertNotification(unbindNotif)
    cloudWriters().syncNotification(unbindNotif)
    cloudWriters().syncCoupleRelationship(ended)
    Result.success("CP relationship unbound (history preserved)")
  }

  suspend fun recordPartnerGiftPoints(senderId: String, receiverId: String, coins: Long, giftName: String) =
    withContext(Dispatchers.IO) {
      val rel = dao.getActiveCoupleForUser(senderId) ?: return@withContext
      val isBetweenPartners =
        (rel.partnerOneId == senderId && rel.partnerTwoId == receiverId) ||
          (rel.partnerTwoId == senderId && rel.partnerOneId == receiverId)
      if (!isBetweenPartners || coins <= 0L) return@withContext

      val newPts = rel.couplePoints + coins
      var newLevel = 1
      CpCatalog.defaultThresholds.forEachIndexed { idx, threshold ->
        if (newPts >= threshold) newLevel = idx + 1
      }
      newLevel = newLevel.coerceIn(1, CpCatalog.MAX_LEVEL)
      val levelTitle = CpCatalog.styleFor(newLevel).title
      val updated = rel.copy(
        couplePoints = newPts,
        coupleLevel = newLevel,
        relationshipTitle = if (newLevel > rel.coupleLevel) "$levelTitle CP" else rel.relationshipTitle
      )
      dao.upsertCoupleRelationship(updated)
      dao.insertCoupleHistory(
        CoupleHistoryEntity(
          relationshipId = rel.relationshipId,
          senderId = senderId,
          receiverId = receiverId,
          eventType = "GIFT_SHARED",
          pointsAdded = coins,
          details = "Shared $giftName (+$coins CP)"
        )
      )
      cloudWriters().syncCoupleRelationship(updated)
    }

  suspend fun updatePrivacy(allowCpRequests: Boolean, showCpPublicly: Boolean, allowMentionsFrom: String): Result<String> =
    withContext(Dispatchers.IO) {
      val current = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      val priv = CouplePrivacyEntity(
        userId = current.id,
        allowCpRequests = allowCpRequests,
        showCpPublicly = showCpPublicly,
        allowMentionsFrom = allowMentionsFrom,
        updatedAt = System.currentTimeMillis()
      )
      dao.upsertCouplePrivacy(priv)
      Result.success("Privacy preferences updated")
    }

  suspend fun recordMention(roomId: String, targetUser: UserEntity, messagePreview: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      val sender = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      val privacy = dao.getCouplePrivacy(targetUser.id)
      when (privacy?.allowMentionsFrom) {
        "NONE" -> return@withContext Result.failure(IllegalStateException("${targetUser.nickname} disabled mentions."))
        "FOLLOWERS" -> {
          val follows = database.userDao().isFollowing(sender.id, targetUser.id) > 0
          if (!follows && sender.role != UserRole.OFFICIAL) {
            return@withContext Result.failure(IllegalStateException("Only followers can mention ${targetUser.nickname}."))
          }
        }
      }
      val mention = MentionEntity(
        roomId = roomId,
        senderId = sender.id,
        senderName = sender.nickname,
        mentionedUserId = targetUser.id,
        mentionedUserName = targetUser.nickname,
        messagePreview = messagePreview.take(180)
      )
      dao.insertMention(mention)
      database.socialDao().insertNotification(
        NotificationEntity(
          userId = targetUser.id,
          title = "${sender.nickname} mentioned you",
          content = messagePreview.take(140),
          type = "MENTION"
        )
      )
      Result.success(Unit)
    }
}
