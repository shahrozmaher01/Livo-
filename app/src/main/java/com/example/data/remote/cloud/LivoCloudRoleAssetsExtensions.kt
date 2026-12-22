package com.example.data.remote.cloud

import com.example.data.model.*
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

// ============================================================================
// Firestore Writers & Real-Time Listeners for the 9 Role-Based Asset Collections
//   - role_permissions
//   - role_assignments
//   - role_assets
//   - assistant_official_accounts
//   - asset_inventory
//   - asset_delivery_history
//   - asset_drafts
//   - asset_categories
//   - role_activity_logs
// ============================================================================

private suspend fun LivoCloudWriters.writeRoleDoc(
  collection: String,
  docId: String,
  payload: Map<String, Any?>
): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  authUidPublic() ?: return Result.success(Unit)
  val id = cleanIdPublic(docId)
  val ref = firestore.collection(collection).document(id)
  return try {
    @Suppress("UNCHECKED_CAST")
    ref.set(payload.filterValues { it != null } as Map<String, Any>).await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.WRITE, ref.path)
    Result.failure(e)
  }
}

private suspend fun LivoCloudWriters.deleteRoleDoc(
  collection: String,
  docId: String
): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  authUidPublic() ?: return Result.success(Unit)
  val ref = firestore.collection(collection).document(cleanIdPublic(docId))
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

suspend fun LivoCloudWriters.syncRolePermission(p: RolePermissionConfigEntity): Result<Unit> =
  writeRoleDoc("role_permissions", p.roleKey, mapOf(
    "roleKey" to p.roleKey,
    "canCreateAssets" to p.canCreateAssets,
    "canPublishAssets" to p.canPublishAssets,
    "canSendAssets" to p.canSendAssets,
    "canSendGifts" to p.canSendGifts,
    "canSendVip" to p.canSendVip,
    "canManageUsers" to p.canManageUsers,
    "canViewReports" to p.canViewReports,
    "canAccessStore" to p.canAccessStore,
    "maxVipGiftLevel" to p.maxVipGiftLevel.coerceIn(0, 7),
    "maxDailyAssetSends" to p.maxDailyAssetSends.coerceIn(0, 5000),
    "updatedBy" to p.updatedBy,
    "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.syncRoleAssignment(a: RoleAssignmentRecordEntity): Result<Unit> =
  writeRoleDoc("role_assignments", a.id, mapOf(
    "id" to a.id,
    "userId" to a.userId,
    "userLivoId" to a.userLivoId,
    "userName" to a.userName,
    "roleKey" to a.roleKey,
    "status" to a.status,
    "assignedBy" to a.assignedBy,
    "assignedByUid" to a.assignedByUid,
    "assignedAt" to a.assignedAt,
    "expiresAt" to a.expiresAt,
    "notes" to a.notes,
    "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.syncRoleAsset(a: RoleAssetEntity): Result<Unit> =
  writeRoleDoc("role_assets", a.assetId, mapOf(
    "assetId" to a.assetId,
    "assetName" to a.assetName,
    "assetType" to a.assetType,
    "targetRole" to RoleAssetTarget.encodeTargetRoleKeys(RoleAssetTarget.parseTargetRoleKeys(a.targetRole)),
    "targetRoles" to RoleAssetTarget.parseTargetRoleKeys(a.targetRole),
    "imageUrl" to a.imageUrl,
    "animationUrl" to a.animationUrl,
    "description" to a.description,
    "coinPrice" to a.coinPrice.coerceAtLeast(0L),
    "durationDays" to a.durationDays,
    "category" to a.category,
    "createdBy" to a.createdBy,
    "createdByUid" to a.createdByUid,
    "createdAt" to a.createdAt,
    "status" to a.status,
    "isEnabled" to a.isEnabled,
    "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.deleteRoleAssetDoc(assetId: String): Result<Unit> =
  deleteRoleDoc("role_assets", assetId)

suspend fun LivoCloudWriters.syncAssistantOfficialAccount(acc: AssistantOfficialAccountEntity): Result<Unit> =
  writeRoleDoc("assistant_official_accounts", acc.userId, mapOf(
    "userId" to acc.userId,
    "userLivoId" to acc.userLivoId,
    "userName" to acc.userName,
    "userAvatar" to acc.userAvatar,
    "status" to acc.status,
    "assignedUsersCount" to acc.assignedUsersCount,
    "dailySendLimit" to acc.dailySendLimit.coerceIn(0, 5000),
    "maxVipLevel" to acc.maxVipLevel.coerceIn(0, 7),
    "assignedBy" to acc.assignedBy,
    "assignedAt" to acc.assignedAt,
    "expiresAt" to acc.expiresAt,
    "notes" to acc.notes,
    "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.syncRoleAssetInventory(item: RoleAssetInventoryEntity): Result<Unit> =
  writeRoleDoc("asset_inventory", item.inventoryId, mapOf(
    "inventoryId" to item.inventoryId,
    "userId" to item.userId,
    "userLivoId" to item.userLivoId,
    "userName" to item.userName,
    "assetId" to item.assetId,
    "assetName" to item.assetName,
    "assetType" to item.assetType,
    "targetRole" to RoleAssetTarget.encodeTargetRoleKeys(RoleAssetTarget.parseTargetRoleKeys(item.targetRole)),
    "targetRoles" to RoleAssetTarget.parseTargetRoleKeys(item.targetRole),
    "imageUrl" to item.imageUrl,
    "animationUrl" to item.animationUrl,
    "isEquipped" to item.isEquipped,
    "assignedBy" to item.assignedBy,
    "assignedByUid" to item.assignedByUid,
    "acquiredAt" to item.acquiredAt,
    "expiresAt" to item.expiresAt,
    "status" to item.status,
    "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.deleteRoleAssetInventory(inventoryId: String): Result<Unit> =
  deleteRoleDoc("asset_inventory", inventoryId)

suspend fun LivoCloudWriters.syncAssetDeliveryRecord(rec: AssetDeliveryRecordEntity): Result<Unit> =
  writeRoleDoc("asset_delivery_history", rec.deliveryId, mapOf(
    "deliveryId" to rec.deliveryId,
    "assetId" to rec.assetId,
    "assetName" to rec.assetName,
    "assetType" to rec.assetType,
    "targetRole" to RoleAssetTarget.encodeTargetRoleKeys(RoleAssetTarget.parseTargetRoleKeys(rec.targetRole)),
    "targetRoles" to RoleAssetTarget.parseTargetRoleKeys(rec.targetRole),
    "recipientUserId" to rec.recipientUserId,
    "recipientLivoId" to rec.recipientLivoId,
    "recipientName" to rec.recipientName,
    "senderUserId" to rec.senderUserId,
    "senderName" to rec.senderName,
    "senderRole" to rec.senderRole,
    "durationDays" to rec.durationDays,
    "coinPrice" to rec.coinPrice,
    "expiresAt" to rec.expiresAt,
    "deliveryType" to rec.deliveryType,
    "notes" to rec.notes,
    "status" to rec.status,
    "deliveredAt" to rec.deliveredAt
  ))

suspend fun LivoCloudWriters.syncAssetDraft(d: AssetDraftEntity): Result<Unit> =
  writeRoleDoc("asset_drafts", d.draftId, mapOf(
    "draftId" to d.draftId,
    "linkedAssetId" to d.linkedAssetId,
    "assetName" to d.assetName,
    "assetType" to d.assetType,
    "targetRole" to RoleAssetTarget.encodeTargetRoleKeys(RoleAssetTarget.parseTargetRoleKeys(d.targetRole)),
    "targetRoles" to RoleAssetTarget.parseTargetRoleKeys(d.targetRole),
    "imageUrl" to d.imageUrl,
    "animationUrl" to d.animationUrl,
    "description" to d.description,
    "coinPrice" to d.coinPrice,
    "durationDays" to d.durationDays,
    "category" to d.category,
    "createdBy" to d.createdBy,
    "createdByUid" to d.createdByUid,
    "createdAt" to d.createdAt,
    "status" to d.status,
    "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.deleteAssetDraftDoc(draftId: String): Result<Unit> =
  deleteRoleDoc("asset_drafts", draftId)

suspend fun LivoCloudWriters.syncRoleAssetCategory(c: RoleAssetCategoryEntity): Result<Unit> =
  writeRoleDoc("asset_categories", c.categoryId, mapOf(
    "categoryId" to c.categoryId,
    "name" to c.name,
    "assetType" to c.assetType,
    "description" to c.description,
    "sortOrder" to c.sortOrder,
    "isEnabled" to c.isEnabled,
    "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.syncRoleActivityLog(log: RoleActivityLogEntity): Result<Unit> =
  writeRoleDoc("role_activity_logs", log.logId, mapOf(
    "logId" to log.logId,
    "actorUid" to log.actorUid,
    "actorName" to log.actorName,
    "actorRole" to log.actorRole,
    "targetRole" to log.targetRole,
    "targetUserId" to log.targetUserId,
    "action" to log.action,
    "summary" to log.summary,
    "assetId" to log.assetId,
    "timestamp" to log.timestamp
  ))

// Real-time listeners attached from attachPlatformUpgradeListeners(uid)
fun LivoCloudSyncEngine.attachRoleAssetListeners(uid: String) {
  val firestore = firestoreOrNull() ?: return
  val dao = upgradeDatabase.roleBasedAssetDao()

  fun DocumentSnapshot.str(k: String, d: String = ""): String = getString(k) ?: d
  fun DocumentSnapshot.lng(k: String, d: Long = 0L): Long = (get(k) as? Number)?.toLong() ?: d
  fun DocumentSnapshot.intVal(k: String, d: Int = 0): Int = (get(k) as? Number)?.toInt() ?: d
  fun DocumentSnapshot.boolVal(k: String, d: Boolean = false): Boolean = getBoolean(k) ?: d
  fun DocumentSnapshot.targetRolesCsv(default: String = RoleAssetTarget.STORE.key): String {
    val arr = (get("targetRoles") as? List<*>)?.mapNotNull { it as? String }?.filter { it.isNotBlank() }.orEmpty()
    if (arr.isNotEmpty()) {
      val encoded = RoleAssetTarget.encodeTargetRoleKeys(arr)
      if (encoded.isNotBlank()) return encoded
    }
    val raw = getString("targetRole")
    val encoded = RoleAssetTarget.encodeTargetRoleKeys(RoleAssetTarget.parseTargetRoleKeys(raw))
    return encoded.ifBlank { default }
  }

  addUpgradeRegistration(firestore.collection("role_permissions").addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documents.forEach { d ->
        dao.upsertRolePermission(
          RolePermissionConfigEntity(
            roleKey = d.str("roleKey", d.id),
            canCreateAssets = d.boolVal("canCreateAssets"),
            canPublishAssets = d.boolVal("canPublishAssets"),
            canSendAssets = d.boolVal("canSendAssets"),
            canSendGifts = d.boolVal("canSendGifts"),
            canSendVip = d.boolVal("canSendVip"),
            canManageUsers = d.boolVal("canManageUsers"),
            canViewReports = d.boolVal("canViewReports"),
            canAccessStore = d.boolVal("canAccessStore"),
            maxVipGiftLevel = d.intVal("maxVipGiftLevel", 3),
            maxDailyAssetSends = d.intVal("maxDailyAssetSends", 25),
            updatedBy = d.str("updatedBy", "OFFICIAL"),
            updatedAt = d.getTimestamp("updatedAt")?.toDate()?.time ?: System.currentTimeMillis()
          )
        )
      }
    }
  })

  addUpgradeRegistration(firestore.collection("role_assets").addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documents.forEach { d ->
        val name = d.str("assetName")
        if (name.isNotBlank()) {
          dao.upsertRoleAsset(
            RoleAssetEntity(
              assetId = d.str("assetId", d.id),
              assetName = name,
              assetType = d.str("assetType", RoleAssetType.FRAME),
              targetRole = d.targetRolesCsv(RoleAssetTarget.STORE.key),
              imageUrl = d.str("imageUrl"),
              animationUrl = d.str("animationUrl"),
              description = d.str("description"),
              coinPrice = d.lng("coinPrice"),
              durationDays = d.intVal("durationDays", -1),
              category = d.str("category", "GENERAL"),
              createdBy = d.str("createdBy", "OFFICIAL"),
              createdByUid = d.str("createdByUid"),
              createdAt = d.lng("createdAt", System.currentTimeMillis()),
              updatedAt = d.getTimestamp("updatedAt")?.toDate()?.time ?: System.currentTimeMillis(),
              status = d.str("status", "DRAFT"),
              isEnabled = d.boolVal("isEnabled", true)
            )
          )
        }
      }
    }
  })

  addUpgradeRegistration(firestore.collection("assistant_official_accounts").addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documents.forEach { d ->
        dao.upsertAssistantOfficialAccount(
          AssistantOfficialAccountEntity(
            userId = d.str("userId", d.id),
            userLivoId = d.lng("userLivoId"),
            userName = d.str("userName"),
            userAvatar = d.str("userAvatar"),
            status = d.str("status", "ACTIVE"),
            assignedUsersCount = d.intVal("assignedUsersCount"),
            dailySendLimit = d.intVal("dailySendLimit", 25),
            maxVipLevel = d.intVal("maxVipLevel", 3),
            assignedBy = d.str("assignedBy", "OFFICIAL"),
            assignedAt = d.lng("assignedAt", System.currentTimeMillis()),
            expiresAt = d.lng("expiresAt", -1L),
            notes = d.str("notes"),
            updatedAt = d.getTimestamp("updatedAt")?.toDate()?.time ?: System.currentTimeMillis()
          )
        )
      }
    }
  })

  addUpgradeRegistration(firestore.collection("asset_inventory").whereEqualTo("userId", uid).addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documents.forEach { d ->
        dao.upsertInventoryItem(
          RoleAssetInventoryEntity(
            inventoryId = d.str("inventoryId", d.id),
            userId = d.str("userId"),
            userLivoId = d.lng("userLivoId"),
            userName = d.str("userName"),
            assetId = d.str("assetId"),
            assetName = d.str("assetName"),
            assetType = d.str("assetType"),
            targetRole = d.targetRolesCsv(RoleAssetTarget.STORE.key),
            imageUrl = d.str("imageUrl"),
            animationUrl = d.str("animationUrl"),
            isEquipped = d.boolVal("isEquipped"),
            assignedBy = d.str("assignedBy", "OFFICIAL"),
            assignedByUid = d.str("assignedByUid"),
            acquiredAt = d.lng("acquiredAt", System.currentTimeMillis()),
            expiresAt = d.lng("expiresAt", -1L),
            status = d.str("status", "ACTIVE")
          )
        )
      }
    }
  })

  addUpgradeRegistration(firestore.collection("asset_categories").addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documents.forEach { d ->
        dao.upsertCategory(
          RoleAssetCategoryEntity(
            categoryId = d.str("categoryId", d.id),
            name = d.str("name"),
            assetType = d.str("assetType"),
            description = d.str("description"),
            sortOrder = d.intVal("sortOrder", 1),
            isEnabled = d.boolVal("isEnabled", true),
            updatedAt = d.getTimestamp("updatedAt")?.toDate()?.time ?: System.currentTimeMillis()
          )
        )
      }
    }
  })

  addUpgradeRegistration(firestore.collection("asset_delivery_history").limit(100).addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documents.forEach { d ->
        dao.upsertDeliveryRecord(
          AssetDeliveryRecordEntity(
            deliveryId = d.str("deliveryId", d.id),
            assetId = d.str("assetId"),
            assetName = d.str("assetName"),
            assetType = d.str("assetType"),
            targetRole = d.targetRolesCsv(RoleAssetTarget.STORE.key),
            recipientUserId = d.str("recipientUserId"),
            recipientLivoId = d.lng("recipientLivoId"),
            recipientName = d.str("recipientName"),
            senderUserId = d.str("senderUserId"),
            senderName = d.str("senderName"),
            senderRole = d.str("senderRole"),
            durationDays = d.intVal("durationDays", -1),
            coinPrice = d.lng("coinPrice"),
            expiresAt = d.lng("expiresAt", -1L),
            deliveryType = d.str("deliveryType", "ADMIN_SEND"),
            notes = d.str("notes"),
            status = d.str("status", "DELIVERED"),
            deliveredAt = d.lng("deliveredAt", System.currentTimeMillis())
          )
        )
      }
    }
  })

  addUpgradeRegistration(firestore.collection("role_activity_logs").limit(100).addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documents.forEach { d ->
        dao.insertRoleActivityLog(
          RoleActivityLogEntity(
            logId = d.str("logId", d.id),
            actorUid = d.str("actorUid"),
            actorName = d.str("actorName"),
            actorRole = d.str("actorRole"),
            targetRole = d.str("targetRole"),
            targetUserId = d.str("targetUserId"),
            action = d.str("action"),
            summary = d.str("summary"),
            assetId = d.str("assetId"),
            timestamp = d.lng("timestamp", System.currentTimeMillis())
          )
        )
      }
    }
  })
}
