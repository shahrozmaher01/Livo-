package com.example.data.remote.cloud

import com.example.data.model.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

class LivoCloudWriters(
  private val engine: LivoCloudSyncEngine
) {
  private fun db(): FirebaseFirestore? = engine.firestoreOrNull()
  private fun authUid(): String? = engine.authenticatedUidOrNull()

  private fun isOfficialAuthEmail(): Boolean {
    val authUser = try {
      if (engine.authenticatedUidOrNull() != null) FirebaseAuth.getInstance().currentUser else null
    } catch (_: Exception) {
      null
    }
    return authUser?.email.equals(LivoCloudSyncEngine.OFFICIAL_OWNER_EMAIL, ignoreCase = true) &&
      authUser?.isEmailVerified == true
  }

  private fun sanitizeDocId(raw: String): String {
    val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
    return cleaned.take(128).ifBlank { "doc_unknown" }
  }

  // =========================================================================
  // Users & Public Profiles
  // =========================================================================
  suspend fun updateUserProfiles(user: UserEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    val uid = authUid() ?: return Result.success(Unit)
    val targetId = sanitizeDocId(user.id)
    val isSelf = uid == targetId
    val isAdminActor = isOfficialAuthEmail()

    if (!isSelf && !isAdminActor) {
      return updatePublicSocialCounters(user)
    }

    val privateRef = firestore.collection("users").document(targetId)
    val publicRef = firestore.collection("public_profiles").document(targetId)

    return try {
      val privSnap = privateRef.get().await()
      if (!privSnap.exists()) {
        privateRef.set(FirestoreMappers.userToPrivateCreateMap(user)).await()
      } else {
        val privUpdates = mutableMapOf<String, Any?>(
          "nickname" to user.nickname.take(80).ifBlank { "LivoUser" },
          "avatarUrl" to user.avatarUrl.take(1000),
          "bio" to user.bio.take(300),
          "gender" to user.gender.take(32),
          "countryCode" to user.countryCode.take(16),
          "level" to user.level.coerceIn(1, 200),
          "experiencePoints" to user.experiencePoints.coerceAtLeast(0L),
          "wealthScore" to user.wealthScore.coerceAtLeast(0L),
          "charmScore" to user.charmScore.coerceAtLeast(0L),
          "followersCount" to user.followersCount.coerceAtLeast(0),
          "followingCount" to user.followingCount.coerceAtLeast(0),
          "visitorsCount" to user.visitorsCount.coerceAtLeast(0),
          "equippedFrameId" to user.equippedFrameId?.take(80),
          "isOnline" to user.isOnline,
          "googleSubId" to user.googleSubId?.take(200),
          "updatedAt" to FieldValue.serverTimestamp()
        )
        if (isAdminActor) {
          privUpdates["role"] = user.role.name
          privUpdates["isBanned"] = user.isBanned
          privUpdates["banReason"] = user.banReason?.take(300)
        }
        @Suppress("UNCHECKED_CAST")
        privateRef.update(privUpdates.filterValues { it != null } as Map<String, Any>).await()
      }

      val pubSnap = publicRef.get().await()
      if (!pubSnap.exists()) {
        publicRef.set(FirestoreMappers.userToPublicCreateMap(user)).await()
      } else {
        val pubUpdates = mutableMapOf<String, Any?>(
          "nickname" to user.nickname.take(80).ifBlank { "LivoUser" },
          "avatarUrl" to user.avatarUrl.take(1000),
          "bio" to user.bio.take(300),
          "countryCode" to user.countryCode.take(16),
          "level" to user.level.coerceIn(1, 200),
          "experiencePoints" to user.experiencePoints.coerceAtLeast(0L),
          "wealthScore" to user.wealthScore.coerceAtLeast(0L),
          "charmScore" to user.charmScore.coerceAtLeast(0L),
          "followersCount" to user.followersCount.coerceAtLeast(0),
          "followingCount" to user.followingCount.coerceAtLeast(0),
          "visitorsCount" to user.visitorsCount.coerceAtLeast(0),
          "equippedFrameId" to user.equippedFrameId?.take(80),
          "isOnline" to user.isOnline,
          "updatedAt" to FieldValue.serverTimestamp()
        )
        if (isAdminActor) {
          pubUpdates["role"] = user.role.name
          pubUpdates["isBanned"] = user.isBanned
          pubUpdates["status"] = if (user.isBanned) "BANNED" else "ACTIVE"
        }
        @Suppress("UNCHECKED_CAST")
        publicRef.update(pubUpdates.filterValues { it != null } as Map<String, Any>).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, privateRef.path)
      Result.failure(e)
    }
  }

  suspend fun updatePublicSocialCounters(user: UserEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val pubRef = firestore.collection("public_profiles").document(sanitizeDocId(user.id))
    return try {
      val snap = pubRef.get().await()
      if (snap.exists()) {
        pubRef.update(
          mapOf(
            "followersCount" to user.followersCount.coerceAtLeast(0),
            "visitorsCount" to user.visitorsCount.coerceAtLeast(0),
            "charmScore" to user.charmScore.coerceAtLeast(0L),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, pubRef.path)
      Result.failure(e)
    }
  }

  // =========================================================================
  // Wallet, Ledger Transactions, Notifications & Inventory
  // =========================================================================
  suspend fun syncWallet(wallet: CoinWalletEntity, asAdminAction: Boolean = false): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    val uid = authUid() ?: return Result.success(Unit)
    val targetId = sanitizeDocId(wallet.userId)
    if (uid != targetId && !isOfficialAuthEmail() && !asAdminAction) {
      // Cross-device receiver wallets are settled atomically on receiver's device via claimed_gifts
      return Result.success(Unit)
    }
    val ref = firestore.collection("users").document(targetId)
      .collection("wallet").document("primary")
    return try {
      val snap = ref.get().await()
      if (!snap.exists()) {
        ref.set(FirestoreMappers.walletToCreateMap(wallet)).await()
      } else {
        ref.update(FirestoreMappers.walletToUpdateMap(wallet)).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun syncCoinTransaction(tx: CoinTransactionEntity, asAdminAction: Boolean = false): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    val uid = authUid() ?: return Result.success(Unit)
    val targetId = sanitizeDocId(tx.userId)
    if (uid != targetId && !isOfficialAuthEmail() && !asAdminAction) return Result.success(Unit)

    val txDocId = sanitizeDocId(tx.transactionId.ifBlank { tx.id })
    val ref = firestore.collection("users").document(targetId)
      .collection("coin_transactions").document(txDocId)
    val payload = mutableMapOf<String, Any?>(
      "userId" to targetId,
      "transactionId" to tx.transactionId.ifBlank { txDocId }.take(128),
      "amount" to tx.amount,
      "balanceBefore" to tx.balanceBefore,
      "balanceAfter" to tx.balanceAfter,
      "type" to tx.type.take(40).ifBlank { "RECHARGE" },
      "referenceId" to tx.referenceId?.take(128),
      "description" to tx.description.take(300),
      "status" to tx.status.take(32).ifBlank { "COMPLETED" },
      "createdAt" to FieldValue.serverTimestamp()
    )
    return try {
      @Suppress("UNCHECKED_CAST")
      ref.set(payload.filterValues { it != null } as Map<String, Any>).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun syncDiamondTransaction(tx: DiamondTransactionEntity, asAdminAction: Boolean = false): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    val uid = authUid() ?: return Result.success(Unit)
    val targetId = sanitizeDocId(tx.userId)
    if (uid != targetId && !isOfficialAuthEmail() && !asAdminAction) return Result.success(Unit)

    val txDocId = sanitizeDocId(tx.transactionId.ifBlank { tx.id })
    val ref = firestore.collection("users").document(targetId)
      .collection("diamond_transactions").document(txDocId)
    val payload = mutableMapOf<String, Any?>(
      "userId" to targetId,
      "transactionId" to tx.transactionId.ifBlank { txDocId }.take(128),
      "amount" to tx.amount,
      "balanceBefore" to tx.balanceBefore,
      "balanceAfter" to tx.balanceAfter,
      "type" to tx.type.take(40).ifBlank { "GIFT_REWARD" },
      "referenceId" to tx.referenceId?.take(128),
      "description" to tx.description.take(300),
      "status" to "COMPLETED",
      "createdAt" to FieldValue.serverTimestamp()
    )
    return try {
      @Suppress("UNCHECKED_CAST")
      ref.set(payload.filterValues { it != null } as Map<String, Any>).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun syncVipTransaction(tx: VipTransactionEntity, asAdminAction: Boolean = false): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    val uid = authUid() ?: return Result.success(Unit)
    val targetId = sanitizeDocId(tx.userId)
    if (uid != targetId && !isOfficialAuthEmail() && !asAdminAction) return Result.success(Unit)

    val txDocId = sanitizeDocId(tx.id)
    val ref = firestore.collection("users").document(targetId)
      .collection("vip_transactions").document(txDocId)
    val payload = mapOf(
      "userId" to targetId,
      "transactionId" to txDocId,
      "amount" to -tx.netCoinsCharged,
      "balanceBefore" to 0L,
      "balanceAfter" to 0L,
      "type" to "VIP_${tx.actionType}".take(40),
      "referenceId" to "vip_${tx.vipLevel}_${tx.durationDays}d",
      "description" to tx.notes.take(300),
      "status" to "COMPLETED",
      "createdAt" to FieldValue.serverTimestamp()
    )
    return try {
      ref.set(payload).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun syncNotification(notif: NotificationEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val targetId = sanitizeDocId(notif.userId)
    val docId = sanitizeDocId(notif.id)
    val ref = firestore.collection("users").document(targetId)
      .collection("notifications").document(docId)
    val payload = mapOf(
      "userId" to targetId,
      "title" to notif.title.take(120).ifBlank { "Livo Notice" },
      "content" to notif.content.take(500).ifBlank { " " },
      "type" to notif.type.take(32).ifBlank { "SYSTEM" },
      "isRead" to notif.isRead,
      "createdAt" to FieldValue.serverTimestamp()
    )
    return try {
      ref.set(payload).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun markAllNotificationsRead(userId: String): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    val uid = authUid() ?: return Result.success(Unit)
    val targetId = sanitizeDocId(userId)
    if (uid != targetId && !isOfficialAuthEmail()) return Result.success(Unit)

    val colRef = firestore.collection("users").document(targetId).collection("notifications")
    return try {
      val unread = colRef.whereEqualTo("isRead", false).get().await()
      if (!unread.isEmpty) {
        val batch = firestore.batch()
        unread.documents.forEach { d -> batch.update(d.reference, "isRead", true) }
        batch.commit().await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, colRef.path)
      Result.failure(e)
    }
  }

  suspend fun syncInventoryItem(item: UserInventoryEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    val uid = authUid() ?: return Result.success(Unit)
    val targetId = sanitizeDocId(item.userId)
    if (uid != targetId && !isOfficialAuthEmail()) return Result.success(Unit)

    val docId = sanitizeDocId(item.itemId)
    val ref = firestore.collection("users").document(targetId)
      .collection("inventory").document(docId)
    return try {
      val snap = ref.get().await()
      if (!snap.exists()) {
        ref.set(
          mapOf(
            "userId" to targetId,
            "itemId" to item.itemId.take(100),
            "itemName" to item.itemName.take(100).ifBlank { "Item" },
            "itemType" to item.itemType.take(40).ifBlank { "AVATAR_FRAME" },
            "isEquipped" to item.isEquipped,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
      } else {
        ref.update(
          mapOf(
            "isEquipped" to item.isEquipped,
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, ref.path)
      Result.failure(e)
    }
  }

  // =========================================================================
  // Voice Rooms, Seats, Participants & Messages
  // =========================================================================
  suspend fun publishRoom(room: RoomEntity, seats: List<RoomSeatEntity>): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    val uid = authUid() ?: return Result.success(Unit)
    if (room.ownerId != uid) return Result.success(Unit)

    val roomId = sanitizeDocId(room.id)
    val roomRef = firestore.collection("rooms").document(roomId)
    return try {
      // CRITICAL: Room document MUST be committed before seats/participants subcollections
      // because subcollection rules evaluate exists() / get() on /rooms/{roomId}.
      roomRef.set(FirestoreMappers.roomToCreateMap(room)).await()

      if (seats.isNotEmpty()) {
        val batch = firestore.batch()
        seats.forEach { seat ->
          val seatRef = roomRef.collection("seats").document("seat_${seat.seatIndex}")
          batch.set(seatRef, FirestoreMappers.seatToCreateMap(seat))
        }
        batch.commit().await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, roomRef.path)
      Result.failure(e)
    }
  }

  suspend fun updateRoomFields(roomId: String, updates: Map<String, Any?>): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val cleanId = sanitizeDocId(roomId)
    val ref = firestore.collection("rooms").document(cleanId)
    val filtered = updates.filterValues { it != null }.toMutableMap()
    filtered["updatedAt"] = FieldValue.serverTimestamp()
    return try {
      @Suppress("UNCHECKED_CAST")
      ref.update(filtered as Map<String, Any>).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun closeOrDeleteRoom(roomId: String, delete: Boolean): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val cleanId = sanitizeDocId(roomId)
    val ref = firestore.collection("rooms").document(cleanId)
    return try {
      if (delete) {
        ref.delete().await()
      } else {
        ref.update(
          mapOf(
            "isActive" to false,
            "status" to "CLOSED",
            "listenersCount" to 0,
            "occupiedSeatsCount" to 0,
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, if (delete) OperationType.DELETE else OperationType.UPDATE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun upsertRoomParticipant(participant: RoomParticipantEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val roomId = sanitizeDocId(participant.roomId)
    val userId = sanitizeDocId(participant.userId)
    val ref = firestore.collection("rooms").document(roomId)
      .collection("participants").document(userId)
    return try {
      val snap = ref.get().await()
      if (!snap.exists()) {
        ref.set(FirestoreMappers.participantToCreateMap(participant)).await()
      } else {
        ref.update(
          mapOf(
            "isConnected" to participant.isConnected,
            "lastHeartbeatAt" to participant.lastHeartbeatAt,
            "userName" to participant.userName.take(80).ifBlank { "Guest" },
            "userAvatar" to participant.userAvatar.take(1000),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun removeRoomParticipant(roomId: String, userId: String): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val ref = firestore.collection("rooms").document(sanitizeDocId(roomId))
      .collection("participants").document(sanitizeDocId(userId))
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

  suspend fun upsertRoomSeat(seat: RoomSeatEntity, isOwnerOrAdmin: Boolean = false): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val roomId = sanitizeDocId(seat.roomId)
    val ref = firestore.collection("rooms").document(roomId)
      .collection("seats").document("seat_${seat.seatIndex}")
    return try {
      val snap = ref.get().await()
      if (!snap.exists()) {
        ref.set(FirestoreMappers.seatToCreateMap(seat)).await()
      } else if (isOwnerOrAdmin || isOfficialAuthEmail()) {
        ref.update(FirestoreMappers.seatToUpdateMap(seat)).await()
      } else {
        // Non-owner participants can only update seat occupancy/mic/speaking fields
        ref.update(
          mapOf(
            "userId" to seat.userId,
            "userLivoId" to seat.userLivoId,
            "userName" to seat.userName?.take(80),
            "userAvatar" to seat.userAvatar?.take(1000),
            "userRole" to seat.userRole?.name,
            "equippedFrameId" to seat.equippedFrameId?.take(80),
            "isMuted" to seat.isMuted,
            "isSpeaking" to seat.isSpeaking,
            "lastSpokeAt" to seat.lastSpokeAt,
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun syncSeatLayout(roomId: String, newSeatCount: Int, allSeats: List<RoomSeatEntity>): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val cleanId = sanitizeDocId(roomId)
    val roomRef = firestore.collection("rooms").document(cleanId)
    return try {
      val batch = firestore.batch()
      allSeats.forEach { seat ->
        val seatRef = roomRef.collection("seats").document("seat_${seat.seatIndex}")
        batch.set(seatRef, FirestoreMappers.seatToCreateMap(seat))
      }
      for (idx in newSeatCount until 20) {
        val staleRef = roomRef.collection("seats").document("seat_$idx")
        batch.delete(staleRef)
      }
      batch.update(
        roomRef,
        mapOf(
          "seatCount" to newSeatCount,
          "occupiedSeatsCount" to allSeats.count { it.userId != null },
          "updatedAt" to FieldValue.serverTimestamp()
        )
      )
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, roomRef.path)
      Result.failure(e)
    }
  }

  suspend fun sendRoomMessage(msg: RoomMessageEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    val uid = authUid() ?: return Result.success(Unit)
    val roomId = sanitizeDocId(msg.roomId)
    val msgId = sanitizeDocId(msg.id)
    val ref = firestore.collection("rooms").document(roomId)
      .collection("messages").document(msgId)
    return try {
      ref.set(FirestoreMappers.roomMessageToCreateMap(msg, uid)).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun updateRoomMessageFlags(roomId: String, messageId: String, isPinned: Boolean? = null, isDeleted: Boolean? = null): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val ref = firestore.collection("rooms").document(sanitizeDocId(roomId))
      .collection("messages").document(sanitizeDocId(messageId))
    val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
    if (isPinned != null) updates["isPinned"] = isPinned
    if (isDeleted != null) updates["isDeleted"] = isDeleted
    return try {
      ref.update(updates).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, ref.path)
      Result.failure(e)
    }
  }

  // =========================================================================
  // Gift Ledger & Verified Room Activity Logs
  // =========================================================================
  suspend fun publishGiftTransaction(tx: GiftTransactionEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    val uid = authUid() ?: return Result.success(Unit)
    if (tx.senderId != uid) return Result.success(Unit)
    val docId = sanitizeDocId(tx.transactionId)
    val ref = firestore.collection("gift_transactions").document(docId)
    return try {
      ref.set(FirestoreMappers.giftTxToCreateMap(tx)).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun upsertActivityLog(log: RoomActivityLogEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val docId = sanitizeDocId(log.id)
    val ref = firestore.collection("room_activity_logs").document(docId)
    return try {
      val snap = ref.get().await()
      if (!snap.exists()) {
        ref.set(FirestoreMappers.activityLogToCreateMap(log)).await()
      } else {
        ref.update(
          mapOf(
            "durationSeconds" to log.durationSeconds.coerceAtLeast(0L),
            "endedAtMillis" to log.endedAt,
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, ref.path)
      Result.failure(e)
    }
  }

  // =========================================================================
  // VIP 1-7, CP Lv.1-10 & Home Banners
  // =========================================================================
  suspend fun syncVipMembership(vip: UserVipMembershipEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    val uid = authUid() ?: return Result.success(Unit)
    val targetId = sanitizeDocId(vip.userId)
    if (uid != targetId && !isOfficialAuthEmail()) return Result.success(Unit)

    val ref = firestore.collection("vip_memberships").document(targetId)
    return try {
      val snap = ref.get().await()
      if (!snap.exists()) {
        ref.set(FirestoreMappers.vipToCreateMap(vip)).await()
      } else {
        val updates = mutableMapOf<String, Any?>(
          "vipLevel" to vip.vipLevel.coerceIn(0, 7),
          "status" to vip.status,
          "startedAtMillis" to vip.startedAt,
          "expiresAtMillis" to vip.expiresAt,
          "lastPackageDurationDays" to vip.lastPackageDurationDays,
          "lastPaidCoins" to vip.lastPaidCoins.coerceAtLeast(0L),
          "showEntryAnimation" to vip.showEntryAnimation,
          "showBadgeInRooms" to vip.showBadgeInRooms,
          "grantedByAdminId" to vip.grantedByAdminId,
          "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        ref.update(updates.filterValues { it != null } as Map<String, Any>).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun syncCpProfile(cp: CpProfileEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    val uid = authUid() ?: return Result.success(Unit)
    val targetId = sanitizeDocId(cp.userId)
    if (uid != targetId && !isOfficialAuthEmail()) {
      // Non-admin sender cannot mutate receiver's cp_profiles doc directly; receiver syncs it upon gift receipt
      return Result.success(Unit)
    }

    val ref = firestore.collection("cp_profiles").document(targetId)
    return try {
      val snap = ref.get().await()
      if (!snap.exists()) {
        ref.set(FirestoreMappers.cpToCreateMap(cp)).await()
      } else {
        ref.update(
          mapOf(
            "userLivoId" to cp.userLivoId,
            "userName" to cp.userName.take(80).ifBlank { "User" },
            "userAvatar" to cp.userAvatar.take(1000),
            "totalCpPoints" to cp.totalCpPoints.coerceAtLeast(0L),
            "cpLevel" to cp.cpLevel.coerceIn(1, 10),
            "giftCpPoints" to cp.giftCpPoints.coerceAtLeast(0L),
            "luckyGiftCpPoints" to cp.luckyGiftCpPoints.coerceAtLeast(0L),
            "adminAdjustmentPoints" to cp.adminAdjustmentPoints,
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun saveBanner(banner: HomeBannerEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    val uid = authUid() ?: return Result.success(Unit)
    val docId = sanitizeDocId(banner.id)
    val ref = firestore.collection("home_banners").document(docId)
    return try {
      val snap = ref.get().await()
      if (!snap.exists()) {
        ref.set(FirestoreMappers.bannerToCreateMap(banner, uid)).await()
      } else {
        ref.update(
          mapOf(
            "title" to banner.title.take(120).ifBlank { "Featured" },
            "subtitle" to banner.subtitle.take(240),
            "badgeText" to banner.badgeText.take(40).ifBlank { "FEATURED" },
            "imageUrl" to banner.imageUrl.take(1000),
            "primaryColorHex" to banner.primaryColorHex,
            "secondaryColorHex" to banner.secondaryColorHex,
            "actionType" to banner.actionType.take(40).ifBlank { "DETAILS" },
            "targetValue" to banner.targetValue.take(400),
            "priorityOrder" to banner.priorityOrder.coerceAtLeast(1),
            "isEnabled" to banner.isEnabled,
            "startTimeMillis" to banner.startTime,
            "endTimeMillis" to banner.endTime,
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun deleteBanner(bannerId: String): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val ref = firestore.collection("home_banners").document(sanitizeDocId(bannerId))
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

  suspend fun incrementBannerStat(bannerId: String, clickDelta: Long = 0L, impressionDelta: Long = 0L): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val ref = firestore.collection("home_banners").document(sanitizeDocId(bannerId))
    val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
    if (clickDelta != 0L) updates["clickCount"] = FieldValue.increment(clickDelta)
    if (impressionDelta != 0L) updates["impressionCount"] = FieldValue.increment(impressionDelta)
    return try {
      val snap = ref.get().await()
      if (snap.exists()) {
        ref.update(updates).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun syncBannerPermission(perm: BannerPermissionEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val targetId = sanitizeDocId(perm.userId)
    val ref = firestore.collection("banner_permissions").document(targetId)
    return try {
      ref.set(
        mapOf(
          "userId" to targetId,
          "userLivoId" to perm.userLivoId,
          "userName" to perm.userName.take(80),
          "canManageBanners" to perm.canManageBanners,
          "grantedByUserId" to perm.grantedByUserId,
          "grantedByName" to perm.grantedByName.take(80),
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

  // =========================================================================
  // Reels, Direct Messages, Follows, Agencies, Enterprise Panels & Payouts
  // =========================================================================
  suspend fun publishReel(reel: ReelEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    val uid = authUid() ?: return Result.success(Unit)
    if (reel.creatorId != uid) return Result.success(Unit)
    val ref = firestore.collection("reels").document(sanitizeDocId(reel.id))
    return try {
      ref.set(FirestoreMappers.reelToCreateMap(reel)).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun updateReelCounters(
    reelId: String,
    likesDelta: Long = 0L,
    commentsDelta: Long = 0L,
    sharesDelta: Long = 0L,
    viewsDelta: Long = 0L
  ): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val ref = firestore.collection("reels").document(sanitizeDocId(reelId))
    val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
    if (likesDelta != 0L) updates["likesCount"] = FieldValue.increment(likesDelta)
    if (commentsDelta != 0L) updates["commentsCount"] = FieldValue.increment(commentsDelta)
    if (sharesDelta != 0L) updates["sharesCount"] = FieldValue.increment(sharesDelta)
    if (viewsDelta != 0L) updates["viewsCount"] = FieldValue.increment(viewsDelta)
    return try {
      val snap = ref.get().await()
      if (snap.exists()) {
        ref.update(updates).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun sendDirectMessage(
    sender: UserEntity,
    receiver: UserEntity,
    msg: PrivateMessageEntity
  ): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    val uid = authUid() ?: return Result.success(Unit)
    if (sender.id != uid) return Result.success(Unit)

    val participants = listOf(sanitizeDocId(sender.id), sanitizeDocId(receiver.id)).sorted()
    val convId = participants.joinToString("__")
    val convRef = firestore.collection("conversations").document(convId)
    val msgRef = convRef.collection("messages").document(sanitizeDocId(msg.id))
    val now = System.currentTimeMillis()

    return try {
      val convSnap = convRef.get().await()
      if (!convSnap.exists()) {
        convRef.set(
          mapOf(
            "participantIds" to participants,
            "senderId" to sanitizeDocId(sender.id),
            "senderName" to sender.nickname.take(80).ifBlank { "User" },
            "senderAvatar" to sender.avatarUrl.take(1000),
            "receiverId" to sanitizeDocId(receiver.id),
            "receiverName" to receiver.nickname.take(80).ifBlank { "User" },
            "receiverAvatar" to receiver.avatarUrl.take(1000),
            "lastMessage" to msg.content.take(1000),
            "lastTimestampMillis" to now,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
      } else {
        convRef.update(
          mapOf(
            "lastMessage" to msg.content.take(1000),
            "lastTimestampMillis" to now,
            "senderId" to sanitizeDocId(sender.id),
            "senderName" to sender.nickname.take(80).ifBlank { "User" },
            "senderAvatar" to sender.avatarUrl.take(1000),
            "receiverId" to sanitizeDocId(receiver.id),
            "receiverName" to receiver.nickname.take(80).ifBlank { "User" },
            "receiverAvatar" to receiver.avatarUrl.take(1000),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
      }

      msgRef.set(
        mapOf(
          "conversationId" to convId,
          "participantIds" to participants,
          "senderId" to sanitizeDocId(sender.id),
          "receiverId" to sanitizeDocId(receiver.id),
          "content" to msg.content.take(1000).ifBlank { " " },
          "isRead" to false,
          "createdAt" to FieldValue.serverTimestamp()
        )
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, convRef.path)
      Result.failure(e)
    }
  }

  suspend fun syncFollow(followerId: String, followingId: String, isFollowing: Boolean): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    val uid = authUid() ?: return Result.success(Unit)
    if (uid != followerId && !isOfficialAuthEmail()) return Result.success(Unit)

    val followId = "${sanitizeDocId(followerId)}__${sanitizeDocId(followingId)}"
    val ref = firestore.collection("follows").document(followId)
    return try {
      if (isFollowing) {
        ref.set(
          mapOf(
            "followerId" to sanitizeDocId(followerId),
            "followingId" to sanitizeDocId(followingId),
            "createdAt" to FieldValue.serverTimestamp()
          )
        ).await()
      } else {
        ref.delete().await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, if (isFollowing) OperationType.CREATE else OperationType.DELETE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun syncAgency(agency: AgencyEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val ref = firestore.collection("agencies").document(sanitizeDocId(agency.id))
    return try {
      val snap = ref.get().await()
      if (!snap.exists()) {
        ref.set(
          mapOf(
            "agencyCode" to agency.agencyCode.take(40),
            "name" to agency.name.take(100).ifBlank { "Agency" },
            "ownerId" to sanitizeDocId(agency.ownerId),
            "ownerLivoId" to agency.ownerLivoId,
            "ownerName" to agency.ownerName.take(80).ifBlank { "Owner" },
            "description" to agency.description.take(500),
            "commissionRate" to agency.commissionRate,
            "status" to agency.status,
            "totalMembers" to agency.totalMembers.coerceAtLeast(0),
            "totalMonthlyDiamonds" to agency.totalMonthlyDiamonds.coerceAtLeast(0L),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
      } else {
        ref.update(
          mapOf(
            "name" to agency.name.take(100).ifBlank { "Agency" },
            "description" to agency.description.take(500),
            "commissionRate" to agency.commissionRate,
            "status" to agency.status,
            "totalMembers" to agency.totalMembers.coerceAtLeast(0),
            "totalMonthlyDiamonds" to agency.totalMonthlyDiamonds.coerceAtLeast(0L),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun syncEnterprisePanel(panel: EnterprisePanelEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val docId = sanitizeDocId(panel.panelId)
    val ref = firestore.collection("enterprise_panels").document(docId)
    return try {
      val snap = ref.get().await()
      if (!snap.exists()) {
        ref.set(FirestoreMappers.panelToCreateMap(panel)).await()
      } else {
        val updates = mutableMapOf<String, Any?>(
          "permissionsCsv" to panel.permissionsCsv.take(1000),
          "status" to panel.status,
          "coinInventoryLimit" to panel.coinInventoryLimit.coerceAtLeast(0L),
          "expiresAtMillis" to panel.expiresAt,
          "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        ref.update(updates.filterValues { it != null } as Map<String, Any>).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun deleteEnterprisePanel(panelId: String): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val ref = firestore.collection("enterprise_panels").document(sanitizeDocId(panelId))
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

  suspend fun syncPayoutRequest(req: PayoutRequestEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    val uid = authUid() ?: return Result.success(Unit)
    if (req.userId != uid && !isOfficialAuthEmail()) return Result.success(Unit)

    val docId = sanitizeDocId(req.requestId.ifBlank { req.id })
    val ref = firestore.collection("payout_requests").document(docId)
    return try {
      val snap = ref.get().await()
      if (!snap.exists()) {
        ref.set(FirestoreMappers.payoutToCreateMap(req)).await()
      } else {
        val updates = mutableMapOf<String, Any?>(
          "status" to req.status,
          "adminNote" to req.adminNote?.take(300),
          "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        ref.update(updates.filterValues { it != null } as Map<String, Any>).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, ref.path)
      Result.failure(e)
    }
  }
}
