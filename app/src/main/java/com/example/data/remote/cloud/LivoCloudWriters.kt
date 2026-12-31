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
  fun dbPublic(): FirebaseFirestore? = db()
  fun authUidPublic(): String? = authUid()
  internal fun cleanIdPublic(raw: String): String = sanitizeDocId(raw)

  @Volatile
  private var verifiedOfficialUids: Set<String> = emptySet()

  fun registerOfficialUid(uid: String) {
    if (uid.isNotBlank()) {
      verifiedOfficialUids = verifiedOfficialUids + uid
    }
  }

  fun isOfficialAuthEmail(): Boolean {
    val authUser = try {
      if (engine.authenticatedUidOrNull() != null) FirebaseAuth.getInstance().currentUser else null
    } catch (_: Exception) {
      null
    } ?: return false
    if (authUser.uid in verifiedOfficialUids) return true
    return authUser.email.equals(LivoCloudSyncEngine.OFFICIAL_OWNER_EMAIL, ignoreCase = true) &&
      authUser.isEmailVerified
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
        val effectivePhotoB64 = user.photoBase64.ifBlank {
          if (user.avatarUrl.startsWith("data:image/", ignoreCase = true)) user.avatarUrl else ""
        }
        val privUpdates = mutableMapOf<String, Any?>(
          "nickname" to user.nickname.take(80).ifBlank { "LivoUser" },
          "avatarUrl" to user.avatarUrl.take(580_000),
          "photoBase64" to effectivePhotoB64.take(580_000),
          "bio" to user.bio.take(300),
          "gender" to user.gender.take(32),
          "countryCode" to user.countryCode.take(16),
          "countryName" to user.countryName.take(80),
          "countryFlag" to user.countryFlag.take(16),
          "regionCode" to user.regionCode.take(32),
          "regionName" to user.regionName.take(80),
          "regionLocked" to user.regionLocked,
          "regionLockedAt" to user.regionLockedAt.coerceAtLeast(0L),
          "regionUpdatedBy" to user.regionUpdatedBy.take(128),
          "regionUpdatedAt" to user.regionUpdatedAt.coerceAtLeast(0L),
          "profileCompleted" to user.profileCompleted,
          "level" to user.level.coerceIn(1, 200),
          "experiencePoints" to user.experiencePoints.coerceAtLeast(0L),
          "wealthScore" to user.wealthScore.coerceAtLeast(0L),
          "charmScore" to user.charmScore.coerceAtLeast(0L),
          "followersCount" to user.followersCount.coerceAtLeast(0),
          "followingCount" to user.followingCount.coerceAtLeast(0),
          "visitorsCount" to user.visitorsCount.coerceAtLeast(0),
          "equippedFrameId" to user.equippedFrameId.orEmpty().take(80),
          "equippedEntryEffectId" to user.equippedEntryEffectId.orEmpty().take(80),
          "isOnline" to user.isOnline,
          "googleSubId" to user.googleSubId?.take(200),
          "ownedRoomId" to user.ownedRoomId?.take(128),
          "dateOfBirth" to user.dateOfBirth.take(32),
          "showDobPublicly" to user.showDobPublicly,
          "phoneNumber" to user.phoneNumber.take(32),
          "phoneCountryCode" to user.phoneCountryCode.take(16),
          "activeFrameUrl" to user.activeFrameUrl.take(450_000),
          "chatBubbleId" to user.chatBubbleId.take(128),
          "equippedProfileCardId" to user.equippedProfileCardId.take(128),
          "equippedFloatingScreenId" to user.equippedFloatingScreenId.take(128),
          "updatedAt" to FieldValue.serverTimestamp()
        )
        val remotePrivLocked = privSnap.getBoolean("regionLocked") == true
        if (remotePrivLocked && !isOfficialAuthEmail()) {
          privUpdates.remove("countryCode")
          privUpdates.remove("countryName")
          privUpdates.remove("countryFlag")
          privUpdates.remove("regionCode")
          privUpdates.remove("regionName")
          privUpdates.remove("regionLocked")
          privUpdates.remove("regionLockedAt")
          privUpdates.remove("regionUpdatedBy")
          privUpdates.remove("regionUpdatedAt")
        }
        if (isAdminActor) {
          privUpdates["role"] = user.role.name
          privUpdates["isBanned"] = user.isBanned
          privUpdates["isVerified"] = user.isVerified
          privUpdates["suspendedUntilMillis"] = user.suspendedUntilMillis.coerceAtLeast(0L)
          privUpdates["banReason"] = user.banReason?.take(300)
        }
        @Suppress("UNCHECKED_CAST")
        privateRef.update(privUpdates.filterValues { it != null } as Map<String, Any>).await()
      }

      val pubSnap = publicRef.get().await()
      if (!pubSnap.exists()) {
        publicRef.set(FirestoreMappers.userToPublicCreateMap(user)).await()
      } else {
        val effectivePhotoB64 = user.photoBase64.ifBlank {
          if (user.avatarUrl.startsWith("data:image/", ignoreCase = true)) user.avatarUrl else ""
        }
        val pubUpdates = mutableMapOf<String, Any?>(
          "nickname" to user.nickname.take(80).ifBlank { "LivoUser" },
          "avatarUrl" to user.avatarUrl.take(580_000),
          "photoBase64" to effectivePhotoB64.take(580_000),
          "bio" to user.bio.take(300),
          "gender" to user.gender.take(32),
          "countryCode" to user.countryCode.take(16),
          "countryName" to user.countryName.take(80),
          "countryFlag" to user.countryFlag.take(16),
          "regionCode" to user.regionCode.take(32),
          "regionName" to user.regionName.take(80),
          "regionLocked" to user.regionLocked,
          "regionLockedAt" to user.regionLockedAt.coerceAtLeast(0L),
          "regionUpdatedBy" to user.regionUpdatedBy.take(128),
          "regionUpdatedAt" to user.regionUpdatedAt.coerceAtLeast(0L),
          "profileCompleted" to user.profileCompleted,
          "level" to user.level.coerceIn(1, 200),
          "experiencePoints" to user.experiencePoints.coerceAtLeast(0L),
          "wealthScore" to user.wealthScore.coerceAtLeast(0L),
          "charmScore" to user.charmScore.coerceAtLeast(0L),
          "followersCount" to user.followersCount.coerceAtLeast(0),
          "followingCount" to user.followingCount.coerceAtLeast(0),
          "visitorsCount" to user.visitorsCount.coerceAtLeast(0),
          "equippedFrameId" to user.equippedFrameId.orEmpty().take(80),
          "equippedEntryEffectId" to user.equippedEntryEffectId.orEmpty().take(80),
          "isOnline" to user.isOnline,
          "ownedRoomId" to user.ownedRoomId?.take(128),
          "dateOfBirth" to if (user.showDobPublicly) user.dateOfBirth.take(32) else "",
          "showDobPublicly" to user.showDobPublicly,
          "activeFrameUrl" to user.activeFrameUrl.take(450_000),
          "chatBubbleId" to user.chatBubbleId.take(128),
          "equippedProfileCardId" to user.equippedProfileCardId.take(128),
          "equippedFloatingScreenId" to user.equippedFloatingScreenId.take(128),
          "updatedAt" to FieldValue.serverTimestamp()
        )
        val remotePubLocked = pubSnap.getBoolean("regionLocked") == true
        if (remotePubLocked && !isOfficialAuthEmail()) {
          pubUpdates.remove("countryCode")
          pubUpdates.remove("countryName")
          pubUpdates.remove("countryFlag")
          pubUpdates.remove("regionCode")
          pubUpdates.remove("regionName")
          pubUpdates.remove("regionLocked")
          pubUpdates.remove("regionLockedAt")
          pubUpdates.remove("regionUpdatedBy")
          pubUpdates.remove("regionUpdatedAt")
        }
        if (isAdminActor) {
          pubUpdates["role"] = user.role.name
          pubUpdates["isBanned"] = user.isBanned
          pubUpdates["isVerified"] = user.isVerified
          pubUpdates["suspendedUntilMillis"] = user.suspendedUntilMillis.coerceAtLeast(0L)
          pubUpdates["status"] = if (user.isBanned) "BANNED" else "ACTIVE"
        }
        @Suppress("UNCHECKED_CAST")
        publicRef.update(pubUpdates.filterValues { it != null } as Map<String, Any>).await()
      }

      if (isSelf && user.livoId >= 100000L && user.email.isNotBlank() && !user.email.endsWith("@livo.user", ignoreCase = true)) {
        syncLivoIdAuthLookup(user.livoId, targetId, user.email)
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, privateRef.path)
      Result.failure(e)
    }
  }

  suspend fun syncLivoIdAuthLookup(livoId: Long, userId: String, email: String): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    val uid = authUid() ?: return Result.success(Unit)
    if (uid != sanitizeDocId(userId) && !isOfficialAuthEmail()) return Result.success(Unit)
    val cleanEmail = email.trim().lowercase()
    if (livoId <= 0L || cleanEmail.isBlank() || cleanEmail.endsWith("@livo.user")) return Result.success(Unit)
    val ref = firestore.collection("livo_id_auth_lookup").document(livoId.toString())
    return try {
      ref.set(
        mapOf(
          "livoId" to livoId,
          "userId" to sanitizeDocId(userId),
          "email" to cleanEmail,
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

  fun phoneLookupDocId(phoneE164: String): String {
    val digits = phoneE164.filter { it.isDigit() }
    return if (digits.isBlank()) "phone_invalid" else "p_$digits"
  }

  suspend fun syncPhoneAuthLookup(
    phoneE164: String,
    userId: String,
    livoId: Long,
    authEmail: String
  ): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    val uid = authUid() ?: return Result.success(Unit)
    if (uid != sanitizeDocId(userId) && !isOfficialAuthEmail()) return Result.success(Unit)
    if (!LivoCountries.isValidE164(phoneE164)) {
      return Result.failure(IllegalArgumentException("Invalid phone format"))
    }
    val docId = phoneLookupDocId(phoneE164)
    val ref = firestore.collection("phone_auth_lookup").document(docId)
    return try {
      val existing = ref.get().await()
      val existingOwner = existing.getString("userId")
      if (existing.exists() && !existingOwner.isNullOrBlank() && existingOwner != sanitizeDocId(userId)) {
        return Result.failure(IllegalStateException("This phone number is already registered to another account."))
      }
      ref.set(
        mapOf(
          "phoneE164" to phoneE164.trim(),
          "userId" to sanitizeDocId(userId),
          "livoId" to livoId,
          "authEmail" to authEmail.trim().lowercase(),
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

  suspend fun lookupPhoneAuth(phoneE164: String): Pair<String, String>? {
    val firestore = db() ?: return null
    if (!LivoCountries.isValidE164(phoneE164)) return null
    val ref = firestore.collection("phone_auth_lookup").document(phoneLookupDocId(phoneE164))
    return try {
      val snap = ref.get().await()
      if (!snap.exists()) return null
      val userId = snap.getString("userId").orEmpty()
      val authEmail = snap.getString("authEmail").orEmpty()
      if (userId.isBlank()) null else (userId to authEmail)
    } catch (_: Exception) {
      null
    }
  }

  suspend fun syncBdProfile(bd: BdProfileEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val ref = firestore.collection("bd_profiles").document(sanitizeDocId(bd.bdId))
    return try {
      ref.set(
        mapOf(
          "bdId" to bd.bdId,
          "userId" to sanitizeDocId(bd.userId),
          "userLivoId" to bd.userLivoId,
          "name" to bd.name.take(80),
          "panelId" to bd.panelId,
          "isLeader" to bd.isLeader,
          "assignedAdminUserId" to bd.assignedAdminUserId,
          "departmentId" to bd.departmentId,
          "status" to bd.status,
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

  suspend fun syncResellerProfile(reseller: ResellerProfileEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val ref = firestore.collection("reseller_profiles").document(sanitizeDocId(reseller.resellerId))
    return try {
      ref.set(FirestoreMappers.resellerToMap(reseller)).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, ref.path)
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

  suspend fun syncProfileVisit(visit: ProfileVisitEntity, isNewUniqueVisitor: Boolean): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    val uid = authUid() ?: return Result.success(Unit)
    val targetId = sanitizeDocId(visit.profileUserId)
    val visitorId = sanitizeDocId(visit.visitorUserId)
    if (uid != visitorId || targetId == visitorId) return Result.success(Unit)
    val pubRef = firestore.collection("public_profiles").document(targetId)
    val visitRef = pubRef.collection("visitors").document(visitorId)
    return try {
      val alreadyVisitedRemotely = runCatching { visitRef.get().await().exists() }.getOrDefault(!isNewUniqueVisitor)
      visitRef.set(FirestoreMappers.profileVisitToMap(visit)).await()
      if (!alreadyVisitedRemotely && isNewUniqueVisitor) {
        runCatching {
          pubRef.update(
            mapOf(
              "visitorsCount" to FieldValue.increment(1L),
              "updatedAt" to FieldValue.serverTimestamp()
            )
          ).await()
        }
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, visitRef.path)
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
      "title" to notif.title.take(120).ifBlank { "MILO Notice" },
      "content" to notif.content.take(500).ifBlank { " " },
      "type" to notif.type.take(32).ifBlank { "SYSTEM" },
      "targetType" to notif.targetType.take(40),
      "targetId" to notif.targetId.take(128),
      "secondaryId" to notif.secondaryId.take(128),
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
    if (room.ownerId != uid && !isOfficialAuthEmail()) return Result.success(Unit)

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
            "userAvatar" to participant.userAvatar.take(580_000),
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
            "userAvatar" to seat.userAvatar?.take(580_000),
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

  suspend fun syncRoomMemberPermission(perm: RoomMemberPermissionEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val roomId = sanitizeDocId(perm.roomId)
    val targetUid = sanitizeDocId(perm.userId)
    val ref = firestore.collection("rooms").document(roomId)
      .collection("role_permissions").document(targetUid)
    return try {
      ref.set(
        mapOf(
          "roomId" to perm.roomId,
          "userId" to perm.userId,
          "userLivoId" to perm.userLivoId,
          "userName" to perm.userName.take(80),
          "userAvatar" to perm.userAvatar.take(240_000),
          "roomRole" to perm.roomRole,
          "permissionsCsv" to perm.permissionsCsv.take(600),
          "assignedById" to perm.assignedById,
          "assignedAt" to perm.assignedAt,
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

  suspend fun deleteRoomMemberPermission(roomId: String, targetUserId: String): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val ref = firestore.collection("rooms").document(sanitizeDocId(roomId))
      .collection("role_permissions").document(sanitizeDocId(targetUserId))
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

  suspend fun clearAllRoomMessages(roomId: String, clearedById: String, clearedAtMillis: Long): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    val uid = authUid() ?: return Result.success(Unit)
    val rId = sanitizeDocId(roomId)
    val roomRef = firestore.collection("rooms").document(rId)
    return try {
      roomRef.collection("messages_meta").document("clear_state")
        .set(
          mapOf(
            "roomId" to roomId,
            "clearedById" to clearedById.ifBlank { uid },
            "clearedAtMillis" to clearedAtMillis,
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
      val msgSnaps = roomRef.collection("messages").get().await()
      msgSnaps.documents.chunked(400).forEach { chunk ->
        val batch = firestore.batch()
        chunk.forEach { doc -> batch.delete(doc.reference) }
        batch.commit().await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, "${roomRef.path}/messages")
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
            "imageUrl" to banner.imageUrl.take(580_000),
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

  suspend fun deleteReelFromCloud(
    reelId: String,
    videoUri: String = "",
    mediaAssetId: String = ""
  ): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val safeReelId = sanitizeDocId(reelId)
    val ref = firestore.collection("reels").document(safeReelId)
    return try {
      // Best-effort cleanup of reel comments & likes subcollections
      runCatching {
        val comments = ref.collection("comments").get().await()
        comments.documents.chunked(200).forEach { chunk ->
          val batch = firestore.batch()
          chunk.forEach { batch.delete(it.reference) }
          batch.commit().await()
        }
      }
      runCatching {
        val likes = ref.collection("likes").get().await()
        likes.documents.chunked(200).forEach { chunk ->
          val batch = firestore.batch()
          chunk.forEach { batch.delete(it.reference) }
          batch.commit().await()
        }
      }
      ref.delete().await()

      // Best-effort cleanup of backing media_assets chunks and Firebase Storage object
      val resolvedAssetId = mediaAssetId.ifBlank {
        if (videoUri.startsWith("livo-media://")) videoUri.removePrefix("livo-media://").trim() else ""
      }
      if (resolvedAssetId.isNotBlank()) {
        runCatching {
          val assetRef = firestore.collection("media_assets").document(sanitizeDocId(resolvedAssetId))
          val chunks = assetRef.collection("chunks").get().await()
          chunks.documents.chunked(200).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { batch.delete(it.reference) }
            batch.commit().await()
          }
          assetRef.delete().await()
        }
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun syncReelLike(reelId: String, userId: String, liked: Boolean): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    val uid = authUid() ?: return Result.success(Unit)
    if (uid != userId) return Result.success(Unit)
    val likeRef = firestore.collection("reels").document(sanitizeDocId(reelId))
      .collection("likes").document(sanitizeDocId(userId))
    return try {
      if (liked) {
        likeRef.set(mapOf("userId" to userId, "reelId" to reelId, "createdAt" to FieldValue.serverTimestamp())).await()
      } else {
        likeRef.delete().await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, likeRef.path)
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

    val previewText = when (msg.mediaType) {
      "IMAGE" -> msg.content.take(120).ifBlank { "📷 Photo" }
      "VOICE" -> "🎤 Voice (${msg.durationSec.coerceAtLeast(1)}s)"
      else -> msg.content.take(1000)
    }

    return try {
      val convSnap = convRef.get().await()
      if (!convSnap.exists()) {
        convRef.set(
          mapOf(
            "participantIds" to participants,
            "senderId" to sanitizeDocId(sender.id),
            "senderName" to sender.nickname.take(80).ifBlank { "User" },
            "senderAvatar" to sender.avatarUrl.take(580_000),
            "receiverId" to sanitizeDocId(receiver.id),
            "receiverName" to receiver.nickname.take(80).ifBlank { "User" },
            "receiverAvatar" to receiver.avatarUrl.take(580_000),
            "lastMessage" to previewText,
            "lastTimestampMillis" to now,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
      } else {
        convRef.update(
          mapOf(
            "lastMessage" to previewText,
            "lastTimestampMillis" to now,
            "senderId" to sanitizeDocId(sender.id),
            "senderName" to sender.nickname.take(80).ifBlank { "User" },
            "senderAvatar" to sender.avatarUrl.take(580_000),
            "receiverId" to sanitizeDocId(receiver.id),
            "receiverName" to receiver.nickname.take(80).ifBlank { "User" },
            "receiverAvatar" to receiver.avatarUrl.take(580_000),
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
          "content" to msg.content.take(2000).ifBlank { previewText.ifBlank { " " } },
          "mediaType" to msg.mediaType.take(20),
          "mediaData" to msg.mediaData.take(580_000),
          "durationSec" to msg.durationSec.coerceAtLeast(0),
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
      val effectiveLogoB64 = agency.logoBase64.ifBlank {
        if (agency.logoUrl.startsWith("data:image/", ignoreCase = true)) agency.logoUrl else ""
      }
      if (!snap.exists()) {
        ref.set(
          mapOf(
            "agencyCode" to agency.agencyCode.take(40),
            "name" to agency.name.take(100).ifBlank { "Agency" },
            "ownerId" to sanitizeDocId(agency.ownerId),
            "ownerLivoId" to agency.ownerLivoId,
            "ownerName" to agency.ownerName.take(80).ifBlank { "Owner" },
            "bdId" to agency.bdId.orEmpty().take(60),
            "logoUrl" to agency.logoUrl.take(580_000),
            "logoBase64" to effectiveLogoB64.take(580_000),
            "countryCode" to agency.countryCode.take(16),
            "countryName" to agency.countryName.take(80),
            "countryFlag" to agency.countryFlag.take(16),
            "regionCode" to agency.regionCode.take(32),
            "regionName" to agency.regionName.take(80),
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
            "bdId" to agency.bdId.orEmpty().take(60),
            "logoUrl" to agency.logoUrl.take(580_000),
            "logoBase64" to effectiveLogoB64.take(580_000),
            "countryCode" to agency.countryCode.take(16),
            "countryName" to agency.countryName.take(80),
            "countryFlag" to agency.countryFlag.take(16),
            "regionCode" to agency.regionCode.take(32),
            "regionName" to agency.regionName.take(80),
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
    val canAccess = req.userId == uid || (req.resellerUserId.isNotBlank() && req.resellerUserId == uid) || isOfficialAuthEmail()
    if (!canAccess) return Result.success(Unit)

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
          "processedAt" to req.processedAt,
          "paymentProofUrl" to req.paymentProofUrl.take(450_000),
          "paymentTransactionId" to req.paymentTransactionId.take(128),
          "settlementUpdatedAt" to req.settlementUpdatedAt,
          "diamondRefunded" to req.diamondRefunded,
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

  // =========================================================================
  // Stories, Reel Comments, Dynamic Gifts, Room Games & CP System Config
  // =========================================================================
  suspend fun publishStory(story: StoryEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    val uid = authUid() ?: return Result.success(Unit)
    if (story.userId != uid && !isOfficialAuthEmail()) return Result.success(Unit)
    val ref = firestore.collection("stories").document(sanitizeDocId(story.id))
    return try {
      ref.set(FirestoreMappers.storyToCreateMap(story)).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun deleteStory(storyId: String): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val ref = firestore.collection("stories").document(sanitizeDocId(storyId))
    return try {
      ref.update(mapOf("isDeleted" to true, "updatedAt" to FieldValue.serverTimestamp())).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun recordStoryInteraction(interaction: StoryInteractionEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val storyRef = firestore.collection("stories").document(sanitizeDocId(interaction.storyId))
    val intRef = storyRef.collection("interactions").document(sanitizeDocId(interaction.id))
    return try {
      intRef.set(
        mapOf(
          "storyId" to interaction.storyId,
          "storyOwnerId" to interaction.storyOwnerId,
          "actorId" to interaction.actorId,
          "actorName" to interaction.actorName.take(80),
          "actorAvatar" to interaction.actorAvatar.take(1000),
          "interactionType" to interaction.interactionType,
          "payload" to interaction.payload.take(500),
          "createdAt" to FieldValue.serverTimestamp()
        )
      ).await()
      val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
      if (interaction.interactionType == "VIEW") updates["viewsCount"] = FieldValue.increment(1L)
      if (interaction.interactionType == "REACTION" || interaction.interactionType == "LIKE") {
        updates["reactionsCount"] = FieldValue.increment(1L)
      }
      if (interaction.interactionType == "COMMENT" || interaction.interactionType == "REPLY") {
        updates["commentsCount"] = FieldValue.increment(1L)
      }
      storyRef.update(updates).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, intRef.path)
      Result.failure(e)
    }
  }

  suspend fun syncStoryLike(storyId: String, userId: String, liked: Boolean): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    val uid = authUid() ?: return Result.success(Unit)
    if (uid != userId) return Result.success(Unit)
    val storyRef = firestore.collection("stories").document(sanitizeDocId(storyId))
    val likeRef = storyRef.collection("likes").document(sanitizeDocId(userId))
    return try {
      if (liked) {
        likeRef.set(mapOf("userId" to userId, "storyId" to storyId, "createdAt" to FieldValue.serverTimestamp())).await()
        runCatching { storyRef.update("reactionsCount", FieldValue.increment(1L)).await() }
      } else {
        likeRef.delete().await()
        runCatching { storyRef.update("reactionsCount", FieldValue.increment(-1L)).await() }
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, likeRef.path)
      Result.failure(e)
    }
  }

  suspend fun syncStoryConfig(config: StorySystemConfigEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val ref = firestore.collection("story_config").document("current")
    return try {
      ref.set(
        mapOf(
          "id" to "current",
          "isStoriesEnabled" to config.isStoriesEnabled,
          "defaultExpiryHours" to config.defaultExpiryHours,
          "maxVideoSeconds" to config.maxVideoSeconds,
          "maxImageSizeMb" to config.maxImageSizeMb,
          "maxVideoSizeMb" to config.maxVideoSizeMb,
          "updatedBy" to config.updatedBy,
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

  suspend fun publishReelComment(comment: ReelCommentEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val reelRef = firestore.collection("reels").document(sanitizeDocId(comment.reelId))
    val ref = reelRef.collection("comments").document(sanitizeDocId(comment.id))
    return try {
      ref.set(
        mapOf(
          "reelId" to comment.reelId,
          "userId" to comment.userId,
          "userName" to comment.userName.take(80),
          "userAvatar" to comment.userAvatar.take(1000),
          "content" to comment.content.take(500),
          "parentCommentId" to comment.parentCommentId.take(128),
          "replyToUserId" to comment.replyToUserId.take(128),
          "replyToUserName" to comment.replyToUserName.take(80),
          "replyCount" to comment.replyCount,
          "likesCount" to comment.likesCount,
          "createdAt" to FieldValue.serverTimestamp()
        )
      ).await()
      if (comment.parentCommentId.isNotBlank()) {
        runCatching {
          reelRef.collection("comments").document(sanitizeDocId(comment.parentCommentId))
            .update("replyCount", FieldValue.increment(1L)).await()
        }
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun deleteReelCommentFromCloud(
    reelId: String,
    commentId: String,
    parentCommentId: String = ""
  ): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val commentsRef = firestore.collection("reels").document(sanitizeDocId(reelId)).collection("comments")
    val ref = commentsRef.document(sanitizeDocId(commentId))
    return try {
      runCatching {
        val replies = commentsRef.whereEqualTo("parentCommentId", commentId).get().await()
        replies.documents.forEach { it.reference.delete().await() }
      }
      ref.delete().await()
      if (parentCommentId.isNotBlank()) {
        runCatching {
          commentsRef.document(sanitizeDocId(parentCommentId))
            .update("replyCount", FieldValue.increment(-1L)).await()
        }
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun syncDynamicGift(gift: DynamicGiftEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val ref = firestore.collection("gifts").document(sanitizeDocId(gift.id))
    return try {
      val snap = ref.get().await()
      if (!snap.exists()) {
        ref.set(FirestoreMappers.dynamicGiftToCreateMap(gift)).await()
      } else {
        val updateMap = FirestoreMappers.dynamicGiftToCreateMap(gift).toMutableMap()
        updateMap.remove("createdAt")
        ref.update(updateMap).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun deleteDynamicGift(giftId: String): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val ref = firestore.collection("gifts").document(sanitizeDocId(giftId))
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

  suspend fun syncGiftCategory(category: GiftCategoryEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val ref = firestore.collection("gift_categories").document(sanitizeDocId(category.id))
    return try {
      ref.set(
        mapOf(
          "id" to category.id,
          "name" to category.name.take(80),
          "iconEmoji" to category.iconEmoji.take(16),
          "sortOrder" to category.sortOrder,
          "isEnabled" to category.isEnabled,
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

  suspend fun deleteGiftCategory(categoryId: String): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val ref = firestore.collection("gift_categories").document(sanitizeDocId(categoryId))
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

  suspend fun syncGiftSettings(settings: GiftSystemSettingsEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val ref = firestore.collection("gift_settings").document("current")
    return try {
      ref.set(
        mapOf(
          "id" to "current",
          "isStoreEnabled" to settings.isStoreEnabled,
          "isGiftSendingEnabled" to settings.isGiftSendingEnabled,
          "isGiftAnimationsEnabled" to settings.isGiftAnimationsEnabled,
          "isFreeGiftDistributionEnabled" to settings.isFreeGiftDistributionEnabled,
          "globalRoomGiftEnabled" to settings.globalRoomGiftEnabled,
          "globalChatGiftEnabled" to settings.globalChatGiftEnabled,
          "globalProfileGiftEnabled" to settings.globalProfileGiftEnabled,
          "globalMomentsGiftEnabled" to settings.globalMomentsGiftEnabled,
          "globalLiveGiftEnabled" to settings.globalLiveGiftEnabled,
          "updatedBy" to settings.updatedBy,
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

  suspend fun syncGiftPanelPermission(perm: GiftPanelPermissionEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val ref = firestore.collection("gift_permissions").document(sanitizeDocId(perm.panelType))
    return try {
      ref.set(
        mapOf(
          "panelType" to perm.panelType,
          "canViewAnalytics" to perm.canViewAnalytics,
          "canCreateGift" to perm.canCreateGift,
          "canEditPrice" to perm.canEditPrice,
          "canPublishOrDisable" to perm.canPublishOrDisable,
          "canDeleteGift" to perm.canDeleteGift,
          "canManageCategories" to perm.canManageCategories,
          "canSendFreeGifts" to perm.canSendFreeGifts,
          "canSendEventGifts" to perm.canSendEventGifts,
          "canToggleLocations" to perm.canToggleLocations,
          "maxDailyFreeCoinsLimit" to perm.maxDailyFreeCoinsLimit,
          "updatedBy" to perm.updatedBy,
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

  suspend fun syncGiftPriceLog(log: GiftPriceLogEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val ref = firestore.collection("gift_price_logs").document(sanitizeDocId(log.id))
    return try {
      ref.set(
        mapOf(
          "giftId" to log.giftId,
          "giftName" to log.giftName,
          "adminUserId" to log.adminUserId,
          "adminName" to log.adminName,
          "oldPrice" to log.oldPrice,
          "newPrice" to log.newPrice,
          "reason" to log.reason,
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

  suspend fun syncGiftDistribution(dist: GiftDistributionEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val ref = firestore.collection("gift_distributions").document(sanitizeDocId(dist.id))
    return try {
      ref.set(
        mapOf(
          "adminUserId" to dist.adminUserId,
          "adminName" to dist.adminName,
          "adminPanelType" to dist.adminPanelType,
          "targetUserId" to dist.targetUserId,
          "targetLivoId" to dist.targetLivoId,
          "targetUserName" to dist.targetUserName,
          "giftId" to dist.giftId,
          "giftName" to dist.giftName,
          "quantity" to dist.quantity,
          "unitCoinValue" to dist.unitCoinValue,
          "distributionType" to dist.distributionType,
          "reason" to dist.reason,
          "status" to dist.status,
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

  suspend fun syncPendingAdminGiftGrant(dist: GiftDistributionEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val targetId = sanitizeDocId(dist.targetUserId)
    val ref = firestore.collection("users").document(targetId)
      .collection("pending_admin_gifts").document(sanitizeDocId(dist.id))
    return try {
      ref.set(
        mapOf(
          "targetUserId" to targetId,
          "giftId" to dist.giftId,
          "giftName" to dist.giftName,
          "quantity" to dist.quantity,
          "unitCoinValue" to dist.unitCoinValue,
          "distributionType" to dist.distributionType,
          "reason" to dist.reason,
          "adminName" to dist.adminName,
          "status" to "PENDING",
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

  suspend fun publishRoomGiftEvent(event: RoomGiftAnimationEvent): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val roomId = sanitizeDocId(event.roomId)
    val ref = firestore.collection("rooms").document(roomId)
      .collection("gift_events").document(sanitizeDocId(event.eventId))
    val safeIconUrl = event.iconUrl.take(920_000)
    val remainingAnimBudget = (920_000 - safeIconUrl.length).coerceAtLeast(0)
    return try {
      ref.set(
        mapOf(
          "roomId" to roomId,
          "senderId" to event.senderId,
          "senderName" to event.senderName.take(80),
          "receiverName" to event.receiverName.take(80),
          "giftId" to event.giftId,
          "giftName" to event.giftName.take(80),
          "iconEmoji" to event.iconEmoji.take(16),
          "iconUrl" to safeIconUrl,
          "videoUrl" to event.videoUrl.take(2048),
          "animationBase64" to event.animationBase64.take(remainingAnimBudget),
          "animationMimeType" to event.animationMimeType.take(64),
          "count" to event.count,
          "totalCoins" to event.totalCoins,
          "animationType" to event.animationType,
          "durationSec" to event.durationSec,
          "isLucky" to event.isLucky,
          "soundUrl" to event.soundUrl.take(2048),
          "soundVolume" to event.soundVolume.coerceIn(0f, 1f).toDouble(),
          "soundEnabled" to event.soundEnabled,
          "animationEnabled" to event.animationEnabled,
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

  suspend fun syncRoomGameConfig(game: RoomGameCatalogEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val ref = firestore.collection("games").document(sanitizeDocId(game.gameId))
    return try {
      ref.set(
        mapOf(
          "gameId" to game.gameId,
          "name" to game.name.take(80),
          "description" to game.description.take(400),
          "category" to game.category.take(40),
          "iconEmoji" to game.iconEmoji.take(16),
          "iconUrl" to game.iconUrl.take(350_000),
          "bannerUrl" to game.bannerUrl.take(450_000),
          "minPlayers" to game.minPlayers,
          "maxPlayers" to game.maxPlayers,
          "isEnabledByOfficial" to game.isEnabledByOfficial,
          "isFreePlay" to game.isFreePlay,
          "entryCostCoins" to game.entryCostCoins,
          "rewardEnabled" to game.rewardEnabled,
          "rewardCoinsPerWin" to game.rewardCoinsPerWin,
          "rewardXpPerPlay" to game.rewardXpPerPlay,
          "dailyPlayLimit" to game.dailyPlayLimit,
          "isAvailableInLobby" to game.isAvailableInLobby,
          "isAvailableInVoiceRoom" to game.isAvailableInVoiceRoom,
          "freeRewardLabel" to game.freeRewardLabel.take(120),
          "sortOrder" to game.sortOrder,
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

  suspend fun deleteRoomGameConfig(gameId: String): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val ref = firestore.collection("games").document(sanitizeDocId(gameId))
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

  suspend fun syncGameSettings(settings: GameSystemSettingsEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val ref = firestore.collection("game_settings").document("current")
    return try {
      ref.set(
        mapOf(
          "id" to "current",
          "isGamesMasterEnabled" to settings.isGamesMasterEnabled,
          "allowRoomOwnersEnableDisable" to settings.allowRoomOwnersEnableDisable,
          "isRewardsEnabled" to settings.isRewardsEnabled,
          "maxDailyRewardCoinsPerUser" to settings.maxDailyRewardCoinsPerUser,
          "maxDailyGamesPerRoom" to settings.maxDailyGamesPerRoom,
          "updatedBy" to settings.updatedBy,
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

  suspend fun syncGamePanelPermission(perm: GamePanelPermissionEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val ref = firestore.collection("game_permissions").document(sanitizeDocId(perm.panelType))
    return try {
      ref.set(
        mapOf(
          "panelType" to perm.panelType,
          "canViewGamesAdmin" to perm.canViewGamesAdmin,
          "canToggleGames" to perm.canToggleGames,
          "canEditGameConfig" to perm.canEditGameConfig,
          "canGrantGameRewards" to perm.canGrantGameRewards,
          "canModerateRoomGames" to perm.canModerateRoomGames,
          "updatedBy" to perm.updatedBy,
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

  suspend fun syncGameSession(session: RoomGameSessionEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val roomId = sanitizeDocId(session.roomId)
    val sessionId = sanitizeDocId(session.sessionId)
    val ref = firestore.collection("rooms").document(roomId)
      .collection("game_sessions").document(sessionId)
    return try {
      val snap = ref.get().await()
      if (!snap.exists()) {
        ref.set(FirestoreMappers.gameSessionToCreateMap(session)).await()
      } else {
        val updates = FirestoreMappers.gameSessionToCreateMap(session).toMutableMap()
        updates.remove("createdAt")
        ref.update(updates).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, ref.path)
      Result.failure(e)
    }
  }

  suspend fun syncGameHistory(history: GameHistoryEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val ref = firestore.collection("game_history").document(sanitizeDocId(history.id))
    return try {
      ref.set(
        mapOf(
          "sessionId" to history.sessionId,
          "roomId" to history.roomId,
          "roomTitle" to history.roomTitle,
          "gameId" to history.gameId,
          "gameName" to history.gameName,
          "participantIdsCsv" to history.participantIdsCsv,
          "winnerId" to history.winnerId,
          "winnerName" to history.winnerName,
          "rewardCoinsAwarded" to history.rewardCoinsAwarded,
          "summaryText" to history.summaryText,
          "timestampMillis" to history.timestamp,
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

  suspend fun syncCpSystemConfig(config: CpSystemConfigEntity): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    authUid() ?: return Result.success(Unit)
    val ref = firestore.collection("cpConfiguration").document("current")
    return try {
      ref.set(
        mapOf(
          "id" to "current",
          "isCpEnabled" to config.isCpEnabled,
          "maximumLevel" to config.maximumLevel,
          "coinsPerCpPoint" to config.coinsPerCpPoint,
          "luckyGiftCpMultiplier" to config.luckyGiftCpMultiplier,
          "countSelfGifts" to config.countSelfGifts,
          "reverseCpOnRefund" to config.reverseCpOnRefund,
          "level10FrameEnabled" to config.level10FrameEnabled,
          "level10EntranceEffectEnabled" to config.level10EntranceEffectEnabled,
          "level10BenefitsSummary" to config.level10BenefitsSummary,
          "updatedBy" to config.updatedBy,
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

  suspend fun syncUserCpDetails(cp: CpProfileEntity, historyEntry: CpHistoryEntity? = null): Result<Unit> {
    val firestore = db() ?: return Result.success(Unit)
    val uid = authUid() ?: return Result.success(Unit)
    val targetId = sanitizeDocId(cp.userId)
    if (uid != targetId && !isOfficialAuthEmail()) return Result.success(Unit)
    val userRef = firestore.collection("users").document(targetId)
    return try {
      val cpPayload = FirestoreMappers.cpToCreateMap(cp).toMutableMap()
      val cpRef = userRef.collection("cp").document("profile")
      if (cpRef.get().await().exists()) {
        cpPayload.remove("createdAt")
        cpRef.update(cpPayload).await()
      } else {
        cpRef.set(cpPayload).await()
      }
      if (historyEntry != null) {
        userRef.collection("cp_history").document(sanitizeDocId(historyEntry.id)).set(
          mapOf(
            "receiverUserId" to targetId,
            "receiverLivoId" to historyEntry.receiverLivoId,
            "senderUserId" to historyEntry.senderUserId,
            "senderName" to historyEntry.senderName.take(80),
            "giftTransactionId" to historyEntry.giftTransactionId,
            "giftId" to historyEntry.giftId,
            "giftName" to historyEntry.giftName.take(80),
            "giftCoinValue" to historyEntry.giftCoinValue,
            "cpEarned" to historyEntry.cpEarned,
            "levelBefore" to historyEntry.levelBefore,
            "levelAfter" to historyEntry.levelAfter,
            "sourceType" to historyEntry.sourceType,
            "createdAt" to FieldValue.serverTimestamp()
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, userRef.path)
      Result.failure(e)
    }
  }
}
