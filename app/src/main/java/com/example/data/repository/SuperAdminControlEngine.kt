package com.example.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.remote.cloud.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.max
import kotlin.random.Random

data class FinancialAnalyticsSummary(
  val totalCoinsInWallets: Long,
  val totalDiamondsInWallets: Long,
  val totalRechargedCoins: Long,
  val totalSpentCoins: Long,
  val totalGiftVolumeCoins: Long,
  val totalCoinTransactions: Int,
  val pendingPayoutRequestsCount: Int,
  val pendingPayoutUsd: Double,
  val totalApprovedPayoutUsd: Double,
  val totalResellerAllocatedCoins: Long,
  val totalResellerSoldCoins: Long,
  val totalCommissionSettledCoins: Long
)

data class SystemMonitoringSnapshot(
  val totalUsers: Int,
  val onlineUsers: Int,
  val bannedUsers: Int,
  val activeRooms: Int,
  val totalRooms: Int,
  val pendingReports: Int,
  val activeAdminPanels: Int,
  val activeSessions: Int,
  val maintenanceMode: Boolean,
  val registrationEnabled: Boolean
)

class SuperAdminControlEngine(
  private val context: Context,
  private val database: LivoDatabase,
  private val getCurrentUser: () -> UserEntity?,
  private val onUserMutated: suspend (String) -> Unit,
  private val onRoomMutated: suspend (String) -> Unit,
  private val cloudWriters: () -> LivoCloudWriters? = { null }
) {
  private val userDao = database.userDao()
  private val roomDao = database.roomDao()
  private val advDao = database.roomAdvancedDao()
  private val walletDao = database.walletDao()
  private val socialDao = database.socialDao()
  private val panelDao = database.panelDao()
  private val enterpriseDao = database.enterpriseDao()
  private val platformDao = database.platformUpgradeDao()

  fun isAuthorizedSuperOfficial(user: UserEntity?): Boolean =
    user != null && user.isSuperOfficialAdmin() && !user.isBanned

  private fun requireSuperOfficial(): Result<UserEntity> {
    val actor = getCurrentUser()
      ?: return Result.failure(IllegalStateException("Authentication required."))
    if (!isAuthorizedSuperOfficial(actor)) {
      return Result.failure(
        IllegalStateException(
          "Access denied. Super Official Admin ID $SUPER_OFFICIAL_ADMIN_LIVO_ID authority required."
        )
      )
    }
    return Result.success(actor)
  }

  private fun isProtectedMasterTarget(target: UserEntity): Boolean =
    target.livoId == SUPER_OFFICIAL_ADMIN_LIVO_ID ||
      target.livoId == LEGACY_OFFICIAL_OWNER_LIVO_ID ||
      target.email.equals(SUPER_OFFICIAL_ADMIN_EMAIL, ignoreCase = true)

  private suspend fun writeAudit(
    actor: UserEntity,
    action: String,
    targetType: String,
    targetId: String,
    prev: String = "",
    next: String = "",
    reason: String = "",
    details: String
  ) {
    val log = AuditLogEntity(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = "Super Official (${actor.livoId})",
      action = action,
      targetType = targetType,
      targetId = targetId,
      previousValue = prev,
      newValue = next,
      reason = reason,
      details = details
    )
    socialDao.insertAuditLog(log)
    cloudWriters()?.syncAdminAuditLog(log)
  }

  // ==========================================================================
  // Observable Admin Streams
  // ==========================================================================
  fun observeAllUsers(): Flow<List<UserEntity>> = userDao.observeAllUsersFull()
  fun observeAllRooms(): Flow<List<RoomEntity>> = roomDao.observeAllRooms()
  fun observeAllWallets(): Flow<List<CoinWalletEntity>> = walletDao.observeAllWallets()
  fun observeAllCoinTransactions(): Flow<List<CoinTransactionEntity>> = walletDao.observeAllCoinTransactions()
  fun observeAllDiamondTransactions(): Flow<List<DiamondTransactionEntity>> = walletDao.observeAllDiamondTransactions()
  fun observeAllRechargePackages(): Flow<List<RechargePackageEntity>> = walletDao.observeAllRechargePackagesAdmin()
  fun observeAllReports(): Flow<List<ReportEntity>> = socialDao.observeReports()
  fun observeAuditLogs(): Flow<List<AuditLogEntity>> = socialDao.observeAuditLogs()
  fun observeRoomModerators(roomId: String): Flow<List<RoomMemberPermissionEntity>> = advDao.observeRoomMemberPermissions(roomId)
  fun observeSystemSettings(): Flow<SystemSettingsEntity> =
    panelDao.observeSystemSettings().map { it ?: SystemSettingsEntity() }

  suspend fun getSystemSettingsOrDefault(): SystemSettingsEntity = withContext(Dispatchers.IO) {
    panelDao.getSystemSettings() ?: SystemSettingsEntity()
  }

  // ==========================================================================
  // 1. User Management (Search, Edit, Verify, Ban, Suspend, Restore, Social)
  // ==========================================================================
  suspend fun searchUsers(query: String): List<UserEntity> = withContext(Dispatchers.IO) {
    val clean = query.trim()
    if (clean.isBlank()) {
      userDao.observeAllUsersFull().firstOrNull().orEmpty()
    } else {
      userDao.searchUsersComprehensive(clean)
    }
  }

  suspend fun updateUserByAdmin(
    targetUserId: String,
    nickname: String,
    avatarUrl: String,
    bio: String,
    countryCode: String,
    level: Int,
    role: UserRole,
    isVerified: Boolean,
    reason: String
  ): Result<UserEntity> = withContext(Dispatchers.IO) {
    val actor = requireSuperOfficial().getOrElse { return@withContext Result.failure(it) }
    val target = userDao.getUserById(targetUserId)
      ?: return@withContext Result.failure(IllegalArgumentException("User not found"))

    if (isProtectedMasterTarget(target) && role != UserRole.OFFICIAL) {
      return@withContext Result.failure(
        IllegalStateException("Super Official Admin ID $SUPER_OFFICIAL_ADMIN_LIVO_ID cannot be downgraded.")
      )
    }

    val country = LivoCountries.findByCodeOrName(countryCode)
    val keepLockedRegion = target.regionLocked
    val updated = target.copy(
      nickname = nickname.trim().ifBlank { target.nickname },
      avatarUrl = avatarUrl.trim().ifBlank { target.avatarUrl },
      bio = bio.trim().take(300),
      countryCode = if (keepLockedRegion) target.countryCode else (country?.code ?: target.countryCode),
      countryName = if (keepLockedRegion) target.countryName else (country?.name ?: target.countryName),
      countryFlag = if (keepLockedRegion) target.countryFlag else (country?.flag ?: target.countryFlag),
      level = level.coerceIn(1, 200),
      role = role,
      isVerified = isVerified
    )
    userDao.updateUser(updated)
    roomDao.updateSeatProfileForUser(updated.id, updated.nickname, updated.avatarUrl, updated.equippedFrameId)
    roomDao.updateParticipantProfileForUser(updated.id, updated.nickname, updated.avatarUrl)
    roomDao.updateOwnerProfileForRooms(updated.id, updated.nickname, updated.avatarUrl)
    cloudWriters()?.updateUserProfiles(updated)
    onUserMutated(updated.id)

    writeAudit(
      actor = actor,
      action = "ADMIN_EDIT_USER",
      targetType = "USER",
      targetId = updated.id,
      prev = "${target.nickname} (Lv.${target.level}, ${target.role.name}, verified=${target.isVerified})",
      next = "${updated.nickname} (Lv.${updated.level}, ${updated.role.name}, verified=${updated.isVerified})",
      reason = reason,
      details = "Updated user MILO ${updated.livoId} (${updated.nickname})"
    )
    Result.success(updated)
  }

  suspend fun setBanStatus(targetUserId: String, ban: Boolean, reason: String): Result<UserEntity> =
    withContext(Dispatchers.IO) {
      val actor = requireSuperOfficial().getOrElse { return@withContext Result.failure(it) }
      val target = userDao.getUserById(targetUserId)
        ?: return@withContext Result.failure(IllegalArgumentException("User not found"))
      if (ban && isProtectedMasterTarget(target)) {
        return@withContext Result.failure(
          IllegalStateException("Super Official Admin ID $SUPER_OFFICIAL_ADMIN_LIVO_ID cannot be banned.")
        )
      }
      val cleanReason = reason.trim().ifBlank { if (ban) "Policy violation" else "Restored by Super Official" }
      val updated = target.copy(
        isBanned = ban,
        banReason = if (ban) cleanReason else null,
        suspendedUntilMillis = if (!ban) 0L else target.suspendedUntilMillis,
        isOnline = if (ban) false else target.isOnline
      )
      userDao.updateUser(updated)
      cloudWriters()?.updateUserProfiles(updated)
      if (ban) {
        platformDao.revokeAllSessionsForUser(updated.id, System.currentTimeMillis())
      }
      onUserMutated(updated.id)

      writeAudit(
        actor = actor,
        action = if (ban) "BAN_USER" else "UNBAN_USER",
        targetType = "USER",
        targetId = updated.id,
        prev = "banned=${target.isBanned}",
        next = "banned=$ban",
        reason = cleanReason,
        details = "${if (ban) "Banned" else "Unbanned"} ${updated.nickname} (MILO ${updated.livoId})"
      )
      Result.success(updated)
    }

  suspend fun suspendUserTemporarily(
    targetUserId: String,
    durationHours: Int,
    reason: String
  ): Result<UserEntity> = withContext(Dispatchers.IO) {
    val actor = requireSuperOfficial().getOrElse { return@withContext Result.failure(it) }
    val target = userDao.getUserById(targetUserId)
      ?: return@withContext Result.failure(IllegalArgumentException("User not found"))
    if (isProtectedMasterTarget(target)) {
      return@withContext Result.failure(
        IllegalStateException("Super Official Admin ID $SUPER_OFFICIAL_ADMIN_LIVO_ID cannot be suspended.")
      )
    }
    val hours = durationHours.coerceIn(1, 24 * 365)
    val until = System.currentTimeMillis() + hours * 3_600_000L
    val cleanReason = reason.trim().ifBlank { "Suspended for $hours hours" }
    val updated = target.copy(
      suspendedUntilMillis = until,
      banReason = cleanReason,
      isOnline = false
    )
    userDao.updateUser(updated)
    cloudWriters()?.updateUserProfiles(updated)
    platformDao.revokeAllSessionsForUser(updated.id, System.currentTimeMillis())
    onUserMutated(updated.id)

    val notif = NotificationEntity(
      userId = updated.id,
      title = "Account Temporarily Suspended",
      content = "Suspended for $hours hours. Reason: $cleanReason",
      type = "ADMIN"
    )
    socialDao.insertNotification(notif)
    cloudWriters()?.syncNotification(notif)

    writeAudit(
      actor = actor,
      action = "SUSPEND_USER",
      targetType = "USER",
      targetId = updated.id,
      prev = "suspendedUntil=${target.suspendedUntilMillis}",
      next = "suspendedUntil=$until ($hours h)",
      reason = cleanReason,
      details = "Suspended ${updated.nickname} (MILO ${updated.livoId}) for ${hours}h"
    )
    Result.success(updated)
  }

  suspend fun restoreUser(targetUserId: String, reason: String): Result<UserEntity> =
    setBanStatus(targetUserId, ban = false, reason = reason.ifBlank { "Restored by Super Official" })

  suspend fun getFollowersAndFollowing(targetUserId: String): Pair<List<UserEntity>, List<UserEntity>> =
    withContext(Dispatchers.IO) {
      val followers = userDao.getFollowersList(targetUserId)
      val following = userDao.getFollowingList(targetUserId)
      followers to following
    }

  suspend fun adminRemoveFollow(followerId: String, followingId: String, reason: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      val actor = requireSuperOfficial().getOrElse { return@withContext Result.failure(it) }
      userDao.deleteFollow(followerId, followingId)
      userDao.updateSocialCounts(
        followerId,
        userDao.getFollowersCount(followerId),
        userDao.getFollowingCount(followerId)
      )
      userDao.updateSocialCounts(
        followingId,
        userDao.getFollowersCount(followingId),
        userDao.getFollowingCount(followingId)
      )
      cloudWriters()?.syncFollow(followerId, followingId, isFollowing = false)
      writeAudit(
        actor = actor,
        action = "REMOVE_FOLLOW",
        targetType = "SOCIAL_GRAPH",
        targetId = "$followerId->$followingId",
        reason = reason,
        details = "Removed follow relationship $followerId -> $followingId"
      )
      Result.success(Unit)
    }

  // ==========================================================================
  // 2. Wallets, Coins, Diamonds, Refunds & Financial Analytics
  // ==========================================================================
  suspend fun adjustUserWalletAtomically(
    targetUserId: String,
    coinDelta: Long,
    diamondDelta: Long,
    reason: String
  ): Result<CoinWalletEntity> = withContext(Dispatchers.IO) {
    val actor = requireSuperOfficial().getOrElse { return@withContext Result.failure(it) }
    val target = userDao.getUserById(targetUserId)
      ?: return@withContext Result.failure(IllegalArgumentException("Target user not found"))
    if (coinDelta == 0L && diamondDelta == 0L) {
      return@withContext Result.failure(IllegalArgumentException("Enter a non-zero coin or diamond delta."))
    }

    val cleanReason = reason.trim().ifBlank { "Super Official Wallet Adjustment" }
    val now = System.currentTimeMillis()
    val txId = "TX-SA-${UUID.randomUUID().toString().take(10).uppercase()}"

    val updatedWallet = database.withTransaction {
      val existing = walletDao.getWallet(target.id) ?: CoinWalletEntity(userId = target.id)
      val newCoins = max(0L, existing.balance + coinDelta)
      val newDiamonds = max(0L, existing.diamondBalance + diamondDelta)
      val updated = existing.copy(
        balance = newCoins,
        diamondBalance = newDiamonds,
        totalRecharged = if (coinDelta > 0L) existing.totalRecharged + coinDelta else existing.totalRecharged,
        totalSpent = if (coinDelta < 0L) existing.totalSpent + (-coinDelta) else existing.totalSpent,
        updatedAt = now
      )
      walletDao.insertOrUpdateWallet(updated)
      if (coinDelta != 0L) {
        val cTx = CoinTransactionEntity(
          transactionId = txId,
          userId = target.id,
          amount = coinDelta,
          balanceBefore = existing.balance,
          balanceAfter = newCoins,
          type = if (coinDelta > 0) "ADMIN_CREDIT" else "ADMIN_DEBIT",
          referenceId = actor.id,
          description = "Super Official: $cleanReason",
          status = "COMPLETED",
          timestamp = now
        )
        walletDao.insertTransaction(cTx)
      }
      if (diamondDelta != 0L) {
        val dTx = DiamondTransactionEntity(
          transactionId = "DIA-$txId",
          userId = target.id,
          amount = diamondDelta,
          balanceBefore = existing.diamondBalance,
          balanceAfter = newDiamonds,
          type = if (diamondDelta > 0) "ADMIN_CREDIT" else "ADMIN_DEBIT",
          referenceId = actor.id,
          description = "Super Official: $cleanReason",
          timestamp = now
        )
        walletDao.insertDiamondTransaction(dTx)
      }
      enterpriseDao.insertLedgerEntry(
        FinancialLedgerEntity(
          transactionId = "LED-$txId",
          senderId = if (coinDelta >= 0 && diamondDelta >= 0) actor.id else target.id,
          senderBucket = if (coinDelta >= 0) "TREASURY" else "USER_WALLET",
          receiverId = if (coinDelta >= 0 && diamondDelta >= 0) target.id else actor.id,
          receiverBucket = if (coinDelta >= 0) "USER_WALLET" else "TREASURY",
          amount = if (coinDelta != 0L) kotlin.math.abs(coinDelta) else kotlin.math.abs(diamondDelta),
          currencyType = if (diamondDelta != 0L && coinDelta == 0L) "DIAMONDS" else "COINS",
          transactionType = "ADMIN_ADJUSTMENT",
          status = "COMPLETED",
          approvedById = actor.id,
          approvalNote = cleanReason,
          timestamp = now
        )
      )
      updated
    }

    cloudWriters()?.let { writers ->
      val atomicCloud = writers.atomicAdminAdjustWallet(target.id, coinDelta, diamondDelta, txId, actor.id, cleanReason)
      if (atomicCloud.isFailure) {
        writers.syncWallet(updatedWallet, asAdminAction = true)
        writers.syncUserWalletMirror(updatedWallet)
        writers.syncFinancialTransaction(
          txId = txId,
          userId = target.id,
          currency = if (diamondDelta != 0L && coinDelta == 0L) "DIAMONDS" else "COINS",
          amount = if (coinDelta != 0L) coinDelta else diamondDelta,
          before = 0L,
          after = if (coinDelta != 0L) updatedWallet.balance else updatedWallet.diamondBalance,
          type = "ADMIN_ADJUSTMENT",
          actorId = actor.id,
          reason = cleanReason
        )
      }
    }

    writeAudit(
      actor = actor,
      action = "WALLET_ADJUST",
      targetType = "WALLET",
      targetId = target.id,
      prev = "",
      next = "coins=${updatedWallet.balance}, diamonds=${updatedWallet.diamondBalance}",
      reason = cleanReason,
      details = "Adjusted ${target.nickname} (MILO ${target.livoId}): coins $coinDelta, diamonds $diamondDelta"
    )
    Result.success(updatedWallet)
  }

  suspend fun refundCoinTransaction(txId: String, reason: String): Result<CoinWalletEntity> =
    withContext(Dispatchers.IO) {
      val actor = requireSuperOfficial().getOrElse { return@withContext Result.failure(it) }
      val tx = walletDao.getTransactionById(txId)
        ?: return@withContext Result.failure(IllegalArgumentException("Transaction $txId not found"))
      if (tx.status == "REFUNDED") {
        return@withContext Result.failure(IllegalStateException("Transaction $txId was already refunded."))
      }
      val refundDelta = if (tx.amount < 0L) -tx.amount else -tx.amount
      walletDao.insertTransaction(tx.copy(status = "REFUNDED"))
      adjustUserWalletAtomically(
        targetUserId = tx.userId,
        coinDelta = refundDelta,
        diamondDelta = 0L,
        reason = "Refund $txId: ${reason.ifBlank { "Super Official Refund" }}"
      ).also { res ->
        if (res.isSuccess) {
          writeAudit(
            actor = actor,
            action = "REFUND_TRANSACTION",
            targetType = "TRANSACTION",
            targetId = txId,
            prev = "amount=${tx.amount}",
            next = "REFUNDED ($refundDelta)",
            reason = reason,
            details = "Refunded transaction $txId for user ${tx.userId}"
          )
        }
      }
    }

  suspend fun saveRechargePackage(pkg: RechargePackageEntity): Result<RechargePackageEntity> =
    withContext(Dispatchers.IO) {
      val actor = requireSuperOfficial().getOrElse { return@withContext Result.failure(it) }
      walletDao.insertRechargePackage(pkg)
      writeAudit(
        actor = actor,
        action = "SAVE_RECHARGE_PACKAGE",
        targetType = "RECHARGE_PACKAGE",
        targetId = pkg.id,
        next = "${pkg.coinAmount}+${pkg.bonusCoins} coins @ $${pkg.usdPrice}",
        details = "Updated recharge package ${pkg.id}"
      )
      Result.success(pkg)
    }

  suspend fun getFinancialAnalyticsSummary(): FinancialAnalyticsSummary = withContext(Dispatchers.IO) {
    val wallets = walletDao.observeAllWallets().firstOrNull().orEmpty()
    val gifts = walletDao.observeAllGiftTransactions().firstOrNull().orEmpty()
    val coinTxs = walletDao.observeAllCoinTransactions().firstOrNull().orEmpty()
    val payouts = walletDao.observeAllPayoutRequests().firstOrNull().orEmpty()
    val resellers = enterpriseDao.observeResellerProfiles().firstOrNull().orEmpty()
    val commissions = enterpriseDao.observeCommissionRecords().firstOrNull().orEmpty()
    FinancialAnalyticsSummary(
      totalCoinsInWallets = wallets.sumOf { it.balance },
      totalDiamondsInWallets = wallets.sumOf { it.diamondBalance },
      totalRechargedCoins = wallets.sumOf { it.totalRecharged },
      totalSpentCoins = wallets.sumOf { it.totalSpent },
      totalGiftVolumeCoins = gifts.filter { it.status == "COMPLETED" }.sumOf { it.totalCoins },
      totalCoinTransactions = coinTxs.size,
      pendingPayoutRequestsCount = payouts.count { it.status == "PENDING" },
      pendingPayoutUsd = payouts.filter { it.status == "PENDING" }.sumOf { it.payoutUsdAmount },
      totalApprovedPayoutUsd = payouts.filter { it.status == "APPROVED" }.sumOf { it.payoutUsdAmount },
      totalResellerAllocatedCoins = resellers.sumOf { it.assignedCoinLimit },
      totalResellerSoldCoins = resellers.sumOf { it.totalDistributedCoins },
      totalCommissionSettledCoins = commissions.filter { it.status == "SETTLED" }.sumOf { it.commissionAmount }
    )
  }

  // ==========================================================================
  // 3. Complete Room, Seat, Moderator & Chat Control
  // ==========================================================================
  suspend fun adminCreateRoom(
    title: String,
    category: RoomCategory,
    seatCount: Int,
    announcement: String,
    ownerLivoId: Long? = null
  ): Result<RoomEntity> = withContext(Dispatchers.IO) {
    val actor = requireSuperOfficial().getOrElse { return@withContext Result.failure(it) }
    val owner = ownerLivoId?.let { userDao.getUserByLivoId(it) } ?: actor
    val cleanTitle = title.trim()
    if (cleanTitle.isBlank()) return@withContext Result.failure(IllegalArgumentException("Room title is required."))
    val safeSeats = if (seatCount in listOf(8, 9, 10, 12, 16, 20)) seatCount else 8
    val now = System.currentTimeMillis()
    val room = RoomEntity(
      id = UUID.randomUUID().toString(),
      roomNumber = owner.livoId,
      title = cleanTitle,
      ownerId = owner.id,
      ownerLivoId = owner.livoId,
      ownerName = owner.nickname,
      ownerAvatar = owner.avatarUrl,
      coverUrl = owner.avatarUrl,
      backgroundUrl = "",
      announcement = announcement.trim().ifBlank { "Welcome to $cleanTitle" },
      category = category,
      seatCount = safeSeats,
      isActive = true,
      status = "ACTIVE",
      lastHeartbeatAt = now,
      createdAt = now
    )
    val seats = (0 until safeSeats).map { idx -> RoomSeatEntity(roomId = room.id, seatIndex = idx) }
    roomDao.insertRoom(room)
    roomDao.insertSeats(seats)
    cloudWriters()?.publishRoom(room, seats)
    writeAudit(
      actor = actor,
      action = "ADMIN_CREATE_ROOM",
      targetType = "ROOM",
      targetId = room.id,
      next = "${room.title} (#${room.roomNumber})",
      details = "Created room '${room.title}' for owner MILO ${owner.livoId}"
    )
    Result.success(room)
  }

  suspend fun adminEditRoom(
    roomId: String,
    title: String,
    category: RoomCategory,
    announcement: String,
    accessType: String
  ): Result<RoomEntity> = withContext(Dispatchers.IO) {
    val actor = requireSuperOfficial().getOrElse { return@withContext Result.failure(it) }
    val room = roomDao.getRoomById(roomId)
      ?: return@withContext Result.failure(IllegalArgumentException("Room not found"))
    val updated = room.copy(
      title = title.trim().ifBlank { room.title },
      category = category,
      announcement = announcement.trim(),
      accessType = accessType.ifBlank { room.accessType }
    )
    roomDao.updateRoom(updated)
    cloudWriters()?.updateRoomFields(
      roomId,
      mapOf(
        "title" to updated.title,
        "category" to updated.category.name,
        "announcement" to updated.announcement,
        "accessType" to updated.accessType
      )
    )
    onRoomMutated(roomId)
    writeAudit(
      actor = actor,
      action = "ADMIN_EDIT_ROOM",
      targetType = "ROOM",
      targetId = roomId,
      prev = room.title,
      next = updated.title,
      details = "Edited room #${room.roomNumber}"
    )
    Result.success(updated)
  }

  suspend fun adminSetRoomLock(roomId: String, locked: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
    val actor = requireSuperOfficial().getOrElse { return@withContext Result.failure(it) }
    val room = roomDao.getRoomById(roomId) ?: return@withContext Result.failure(IllegalArgumentException("Room not found"))
    roomDao.updateRoom(room.copy(isLocked = locked))
    cloudWriters()?.updateRoomFields(roomId, mapOf("isLocked" to locked))
    onRoomMutated(roomId)
    writeAudit(actor, if (locked) "LOCK_ROOM" else "UNLOCK_ROOM", "ROOM", roomId, details = "Room #${room.roomNumber} locked=$locked")
    Result.success(Unit)
  }

  suspend fun adminCloseOrReopenRoom(roomId: String, close: Boolean, reason: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      val actor = requireSuperOfficial().getOrElse { return@withContext Result.failure(it) }
      val room = roomDao.getRoomById(roomId) ?: return@withContext Result.failure(IllegalArgumentException("Room not found"))
      if (close) {
        roomDao.closeRoom(roomId)
        roomDao.removeParticipantsForRoom(roomId)
        cloudWriters()?.closeOrDeleteRoom(roomId, delete = false)
      } else {
        val now = System.currentTimeMillis()
        roomDao.reopenRoom(roomId, now)
        cloudWriters()?.updateRoomFields(roomId, mapOf("isActive" to true, "status" to "ACTIVE", "lastHeartbeatAt" to now))
      }
      onRoomMutated(roomId)
      writeAudit(
        actor = actor,
        action = if (close) "ADMIN_CLOSE_ROOM" else "ADMIN_REOPEN_ROOM",
        targetType = "ROOM",
        targetId = roomId,
        reason = reason,
        details = "${if (close) "Closed" else "Reopened"} room '${room.title}' (#${room.roomNumber})"
      )
      Result.success(Unit)
    }

  suspend fun adminDeleteRoom(roomId: String, reason: String): Result<Unit> = withContext(Dispatchers.IO) {
    val actor = requireSuperOfficial().getOrElse { return@withContext Result.failure(it) }
    val room = roomDao.getRoomById(roomId) ?: return@withContext Result.failure(IllegalArgumentException("Room not found"))
    roomDao.removeParticipantsForRoom(roomId)
    roomDao.deleteSeatsForRoom(roomId)
    roomDao.deleteRoom(roomId)
    cloudWriters()?.closeOrDeleteRoom(roomId, delete = true)
    writeAudit(actor, "ADMIN_DELETE_ROOM", "ROOM", roomId, reason = reason, details = "Deleted room '${room.title}' (#${room.roomNumber})")
    Result.success(Unit)
  }

  suspend fun adminReassignRoomOwner(roomId: String, newOwnerLivoId: Long, reason: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      val actor = requireSuperOfficial().getOrElse { return@withContext Result.failure(it) }
      val newOwner = userDao.getUserByLivoId(newOwnerLivoId)
        ?: return@withContext Result.failure(IllegalArgumentException("New owner MILO $newOwnerLivoId not found"))
      val room = roomDao.getRoomById(roomId)
        ?: return@withContext Result.failure(IllegalArgumentException("Room not found"))
      roomDao.reassignRoomOwner(roomId, newOwner.id, newOwner.livoId, newOwner.nickname, newOwner.avatarUrl)
      cloudWriters()?.updateRoomFields(
        roomId,
        mapOf(
          "ownerId" to newOwner.id,
          "ownerLivoId" to newOwner.livoId,
          "ownerName" to newOwner.nickname,
          "ownerAvatar" to newOwner.avatarUrl
        )
      )
      onRoomMutated(roomId)
      writeAudit(
        actor = actor,
        action = "REASSIGN_ROOM_OWNER",
        targetType = "ROOM",
        targetId = roomId,
        prev = "${room.ownerName} (${room.ownerLivoId})",
        next = "${newOwner.nickname} (${newOwner.livoId})",
        reason = reason,
        details = "Reassigned room #${room.roomNumber} owner to ${newOwner.nickname}"
      )
      Result.success(Unit)
    }

  suspend fun adminSetRoomModerator(roomId: String, targetLivoId: Long, grant: Boolean, reason: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      val actor = requireSuperOfficial().getOrElse { return@withContext Result.failure(it) }
      val target = userDao.getUserByLivoId(targetLivoId)
        ?: return@withContext Result.failure(IllegalArgumentException("User MILO $targetLivoId not found"))
      if (grant) {
        val perm = RoomMemberPermissionEntity(
          roomId = roomId,
          userId = target.id,
          userLivoId = target.livoId,
          userName = target.nickname,
          userAvatar = target.avatarUrl,
          roomRole = RoomRoleType.MODERATOR.name,
          permissionsCsv = RoomPermission.moderatorDefaultsCsv,
          assignedById = actor.id
        )
        advDao.upsertMemberPermission(perm)
        cloudWriters()?.syncRoomMemberPermission(perm)
      } else {
        advDao.deleteMemberPermission(roomId, target.id)
        cloudWriters()?.deleteRoomMemberPermission(roomId, target.id)
      }
      writeAudit(
        actor = actor,
        action = if (grant) "ASSIGN_ROOM_MODERATOR" else "REMOVE_ROOM_MODERATOR",
        targetType = "ROOM",
        targetId = roomId,
        reason = reason,
        details = "${if (grant) "Granted" else "Revoked"} moderator for ${target.nickname} (MILO $targetLivoId) in $roomId"
      )
      Result.success(Unit)
    }

  suspend fun adminModerateSeat(
    roomId: String,
    seatIndex: Int,
    lock: Boolean? = null,
    mute: Boolean? = null,
    kick: Boolean = false
  ): Result<Unit> = withContext(Dispatchers.IO) {
    val actor = requireSuperOfficial().getOrElse { return@withContext Result.failure(it) }
    val seats = roomDao.getSeatsForRoom(roomId)
    val seat = seats.firstOrNull { it.seatIndex == seatIndex }
      ?: return@withContext Result.failure(IllegalArgumentException("Seat #$seatIndex not found"))
    val updated = if (kick) {
      seat.copy(
        userId = null, userLivoId = null, userName = null, userAvatar = null,
        userRole = null, equippedFrameId = null, isSpeaking = false, isMuted = false
      )
    } else {
      seat.copy(
        isLocked = lock ?: seat.isLocked,
        isHostOrModMuted = mute ?: seat.isHostOrModMuted,
        isMuted = mute ?: seat.isMuted
      )
    }
    roomDao.insertOrUpdateSeat(updated)
    cloudWriters()?.upsertRoomSeat(updated, isOwnerOrAdmin = true)
    writeAudit(actor, "MODERATE_SEAT", "ROOM", "$roomId#$seatIndex", details = "Seat $seatIndex kick=$kick lock=$lock mute=$mute")
    Result.success(Unit)
  }

  suspend fun adminDeleteRoomMessage(roomId: String, messageId: String, reason: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      val actor = requireSuperOfficial().getOrElse { return@withContext Result.failure(it) }
      roomDao.softDeleteRoomMessage(messageId)
      cloudWriters()?.updateRoomMessageFlags(roomId, messageId, isDeleted = true)
      writeAudit(actor, "ADMIN_DELETE_ROOM_MESSAGE", "ROOM_MESSAGE", messageId, reason = reason, details = "Deleted message $messageId in $roomId")
      Result.success(Unit)
    }

  suspend fun adminPinRoomMessage(roomId: String, messageId: String, pinned: Boolean): Result<Unit> =
    withContext(Dispatchers.IO) {
      val actor = requireSuperOfficial().getOrElse { return@withContext Result.failure(it) }
      roomDao.setRoomMessagePinned(messageId, pinned)
      cloudWriters()?.updateRoomMessageFlags(roomId, messageId, isPinned = pinned)
      writeAudit(actor, if (pinned) "PIN_ROOM_MESSAGE" else "UNPIN_ROOM_MESSAGE", "ROOM_MESSAGE", messageId, details = "Room $roomId message $messageId pinned=$pinned")
      Result.success(Unit)
    }

  // ==========================================================================
  // 4. Reports, Notifications, App Configuration, Security & Monitoring
  // ==========================================================================
  suspend fun resolveReport(
    reportId: String,
    status: String,
    resolutionNote: String,
    banTargetUser: Boolean = false,
    closeTargetRoom: Boolean = false
  ): Result<ReportEntity> = withContext(Dispatchers.IO) {
    val actor = requireSuperOfficial().getOrElse { return@withContext Result.failure(it) }
    val report = socialDao.getReportById(reportId)
      ?: return@withContext Result.failure(IllegalArgumentException("Report not found"))
    val finalStatus = if (status in listOf("RESOLVED", "DISMISSED")) status else "RESOLVED"
    val updated = report.copy(
      status = finalStatus,
      reviewedById = actor.id,
      resolutionNote = resolutionNote.trim().ifBlank { "Reviewed by Super Official Admin" },
      resolvedAt = System.currentTimeMillis()
    )
    socialDao.updateReport(updated)
    cloudWriters()?.syncReportResolution(updated)
    if (report.reporterId.isNotBlank() && (report.targetType.equals("FEEDBACK", ignoreCase = true) || resolutionNote.isNotBlank())) {
      val notif = NotificationEntity(
        userId = report.reporterId,
        title = if (report.targetType.equals("FEEDBACK", ignoreCase = true)) {
          "MILO Official replied to your Feedback"
        } else {
          "Report Update: $finalStatus"
        },
        content = updated.resolutionNote.orEmpty(),
        type = if (report.targetType.equals("FEEDBACK", ignoreCase = true)) "FEEDBACK_REPLY" else "REPORT_UPDATE"
      )
      socialDao.insertNotification(notif)
      cloudWriters()?.syncNotification(notif)
    }
    if (banTargetUser && report.targetType == "USER") {
      setBanStatus(report.targetId, ban = true, reason = "Report $reportId: ${report.reason}")
    }
    if (closeTargetRoom && report.targetType == "ROOM") {
      adminCloseOrReopenRoom(report.targetId, close = true, reason = "Report $reportId: ${report.reason}")
    }
    writeAudit(actor, "RESOLVE_REPORT", "REPORT", reportId, prev = report.status, next = finalStatus, reason = resolutionNote, details = "Resolved report $reportId ($finalStatus)")
    Result.success(updated)
  }

  suspend fun broadcastNotification(
    targetMode: String, // ALL, ROLE, USER
    roleFilter: UserRole? = null,
    targetLivoId: Long? = null,
    title: String,
    content: String
  ): Result<Int> = withContext(Dispatchers.IO) {
    val actor = requireSuperOfficial().getOrElse { return@withContext Result.failure(it) }
    val cleanTitle = title.trim()
    val cleanContent = content.trim()
    if (cleanTitle.isBlank() || cleanContent.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("Title and message are required."))
    }
    val recipients: List<UserEntity> = when (targetMode) {
      "USER" -> {
        val u = targetLivoId?.let { userDao.getUserByLivoId(it) }
          ?: return@withContext Result.failure(IllegalArgumentException("Target MILO ID not found"))
        listOf(u)
      }
      "ROLE" -> {
        val role = roleFilter ?: return@withContext Result.failure(IllegalArgumentException("Select a role"))
        userDao.observeAllUsersFull().firstOrNull().orEmpty().filter { it.role == role }
      }
      else -> userDao.observeAllUsersFull().firstOrNull().orEmpty()
    }
    recipients.forEach { recipient ->
      val notif = NotificationEntity(
        userId = recipient.id,
        title = cleanTitle,
        content = cleanContent,
        type = "ADMIN"
      )
      socialDao.insertNotification(notif)
      cloudWriters()?.syncNotification(notif)
    }
    writeAudit(
      actor = actor,
      action = "BROADCAST_NOTIFICATION",
      targetType = "NOTIFICATION",
      targetId = targetMode,
      next = "${recipients.size} recipients",
      details = "Sent '$cleanTitle' to ${recipients.size} users ($targetMode)"
    )
    Result.success(recipients.size)
  }

  suspend fun updateSystemSettings(settings: SystemSettingsEntity, reason: String): Result<SystemSettingsEntity> =
    withContext(Dispatchers.IO) {
      val actor = requireSuperOfficial().getOrElse { return@withContext Result.failure(it) }
      val updated = settings.copy(
        id = "current",
        appName = settings.appName.trim().ifBlank { "MILO" },
        updatedBy = "${actor.nickname} (${actor.livoId})",
        updatedAt = System.currentTimeMillis()
      )
      panelDao.upsertSystemSettings(updated)
      cloudWriters()?.syncSystemSettings(updated)
      writeAudit(
        actor = actor,
        action = "UPDATE_SYSTEM_SETTINGS",
        targetType = "SYSTEM_SETTINGS",
        targetId = "current",
        next = "maint=${updated.maintenanceMode}, reg=${updated.registrationEnabled}, rooms=${updated.roomCreationEnabled}, minVer=${updated.minSupportedVersionCode}",
        reason = reason.ifBlank { "App configuration updated" },
        details = "Updated global app settings (maintenance=${updated.maintenanceMode})"
      )
      Result.success(updated)
    }

  suspend fun adminRevokeSession(sessionId: String, reason: String): Result<Unit> = withContext(Dispatchers.IO) {
    val actor = requireSuperOfficial().getOrElse { return@withContext Result.failure(it) }
    val now = System.currentTimeMillis()
    platformDao.revokeSessionById(sessionId, now)
    platformDao.getUserAuthSession(sessionId)?.let { sess ->
      cloudWriters()?.syncAdminSession(sess.copy(isActive = false, revokedAt = now))
    }
    writeAudit(actor, "REVOKE_SESSION", "AUTH_SESSION", sessionId, reason = reason, details = "Revoked auth session $sessionId")
    Result.success(Unit)
  }

  suspend fun getSystemMonitoringSnapshot(): SystemMonitoringSnapshot = withContext(Dispatchers.IO) {
    val users = userDao.observeAllUsersFull().firstOrNull().orEmpty()
    val rooms = roomDao.getAllRooms()
    val reports = socialDao.observeReports().firstOrNull().orEmpty()
    val panels = enterpriseDao.getAllPanels()
    val sessions = platformDao.observeAllAuthSessions().firstOrNull().orEmpty()
    val settings = panelDao.getSystemSettings() ?: SystemSettingsEntity()
    SystemMonitoringSnapshot(
      totalUsers = users.size,
      onlineUsers = users.count { it.isOnline && !it.isBanned },
      bannedUsers = users.count { it.isBanned },
      activeRooms = rooms.count { it.isActive && it.status == "ACTIVE" },
      totalRooms = rooms.size,
      pendingReports = reports.count { it.status == "PENDING" },
      activeAdminPanels = panels.count { it.status == "ACTIVE" },
      activeSessions = sessions.count { it.isActive },
      maintenanceMode = settings.maintenanceMode,
      registrationEnabled = settings.registrationEnabled
    )
  }
}
