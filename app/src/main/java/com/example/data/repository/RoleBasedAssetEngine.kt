package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.remote.cloud.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import java.util.UUID

// ============================================================================
// RoleBasedAssetEngine:
// Strict Role-Based Asset Studio, Store Separation, Role Delivery &
// Assistant Official Panel Backend (Room + Firestore Spark-Plan Sync)
// ============================================================================
class RoleBasedAssetEngine(
  private val database: LivoDatabase,
  private val getCurrentUser: () -> UserEntity?,
  private val onUserMutated: suspend (String) -> Unit,
  private val cloudWriters: () -> LivoCloudWriters,
  private val coinEconomyProvider: () -> CoinEconomyEngine? = { null }
) {
  private val dao = database.roleBasedAssetDao()

  // ---- Observe Streams ----
  fun observeAllRolePermissions(): Flow<List<RolePermissionConfigEntity>> = dao.observeAllRolePermissions()
  fun observeRolePermission(roleKey: String): Flow<RolePermissionConfigEntity?> = dao.observeRolePermission(roleKey)
  fun observeRoleAssets(targetRole: String): Flow<List<RoleAssetEntity>> = dao.observeRoleAssets(targetRole)
  fun observePublishedRoleAssets(targetRole: String): Flow<List<RoleAssetEntity>> = dao.observePublishedRoleAssets(targetRole)
  fun observePublishedStoreRoleAssets(): Flow<List<RoleAssetEntity>> = dao.observePublishedStoreRoleAssets()
  fun observeAllRoleAssets(): Flow<List<RoleAssetEntity>> = dao.observeAllRoleAssets()
  fun observeDraftsForRole(targetRole: String): Flow<List<AssetDraftEntity>> = dao.observeDraftsForRole(targetRole)
  fun observeAssetCategories(): Flow<List<RoleAssetCategoryEntity>> = dao.observeAssetCategories()
  fun observeAllAssistantOfficials(): Flow<List<AssistantOfficialAccountEntity>> = dao.observeAllAssistantOfficials()
  fun observeActiveAssistantOfficials(): Flow<List<AssistantOfficialAccountEntity>> = dao.observeActiveAssistantOfficials()
  fun observeAssistantOfficialAccount(userId: String): Flow<AssistantOfficialAccountEntity?> = dao.observeAssistantOfficialAccount(userId)
  fun observeInventoryForUser(userId: String): Flow<List<RoleAssetInventoryEntity>> = dao.observeInventoryForUser(userId)
  fun observeAllDeliveryHistory(): Flow<List<AssetDeliveryRecordEntity>> = dao.observeAllDeliveryHistory()
  fun observeDeliveryHistoryForRole(targetRole: String): Flow<List<AssetDeliveryRecordEntity>> = dao.observeDeliveryHistoryForRole(targetRole)
  fun observeDeliveryHistoryBySender(senderUid: String): Flow<List<AssetDeliveryRecordEntity>> = dao.observeDeliveryHistoryBySender(senderUid)
  fun observeRoleActivityLogsForRole(targetRole: String): Flow<List<RoleActivityLogEntity>> = dao.observeRoleActivityLogsForRole(targetRole)
  fun observeAllRoleActivityLogs(): Flow<List<RoleActivityLogEntity>> = dao.observeAllRoleActivityLogs()
  fun observeAllRoleAssignments(): Flow<List<RoleAssignmentRecordEntity>> = dao.observeAllRoleAssignments()

  // ---- Bootstrap Default Role Permissions & Categories (idempotent, NO dummy users/assets!) ----
  suspend fun ensureDefaultsSeeded() = withContext(Dispatchers.IO) {
    val existingPerms = dao.getAllRolePermissions().map { it.roleKey }.toSet()
    val defaults = listOf(
      RolePermissionConfigEntity(
        roleKey = RoleAssetTarget.ASSISTANT_OFFICIAL.key,
        canCreateAssets = true,
        canPublishAssets = false,
        canSendAssets = true,
        canSendGifts = true,
        canSendVip = false,
        canManageUsers = false,
        canViewReports = true,
        canAccessStore = false,
        maxVipGiftLevel = 3,
        maxDailyAssetSends = 25
      ),
      RolePermissionConfigEntity(
        roleKey = RoleAssetTarget.MANAGER.key,
        canCreateAssets = true,
        canPublishAssets = true,
        canSendAssets = true,
        canSendGifts = true,
        canSendVip = true,
        canManageUsers = true,
        canViewReports = true,
        canAccessStore = false,
        maxVipGiftLevel = 5,
        maxDailyAssetSends = 100
      ),
      RolePermissionConfigEntity(
        roleKey = RoleAssetTarget.SUPER_ADMIN.key,
        canCreateAssets = true,
        canPublishAssets = true,
        canSendAssets = true,
        canSendGifts = true,
        canSendVip = true,
        canManageUsers = true,
        canViewReports = true,
        canAccessStore = false,
        maxVipGiftLevel = 4,
        maxDailyAssetSends = 100
      ),
      RolePermissionConfigEntity(
        roleKey = RoleAssetTarget.BD.key,
        canCreateAssets = false,
        canPublishAssets = false,
        canSendAssets = false,
        canSendGifts = false,
        canSendVip = false,
        canManageUsers = false,
        canViewReports = true,
        canAccessStore = false,
        maxVipGiftLevel = 0,
        maxDailyAssetSends = 0
      ),
      RolePermissionConfigEntity(
        roleKey = RoleAssetTarget.STORE.key,
        canCreateAssets = false,
        canPublishAssets = false,
        canSendAssets = false,
        canSendGifts = false,
        canSendVip = false,
        canManageUsers = false,
        canViewReports = false,
        canAccessStore = true,
        maxVipGiftLevel = 0,
        maxDailyAssetSends = 0
      )
    )
    defaults.filter { it.roleKey !in existingPerms }.forEach {
      dao.upsertRolePermission(it)
    }

    if (dao.getAllAssetCategories().isEmpty()) {
      RoleAssetType.allOptions.forEachIndexed { idx, (key, label) ->
        dao.upsertCategory(
          RoleAssetCategoryEntity(
            categoryId = "cat_${key.lowercase()}",
            name = label,
            assetType = key,
            description = "$label assets for role-based studio",
            sortOrder = idx + 1,
            isEnabled = true
          )
        )
      }
    }
  }

  // ---- Permission Enforcement Helpers ----
  suspend fun getEffectivePermissionsForUser(user: UserEntity): RolePermissionConfigEntity {
    if (user.isSuperOfficialAdmin() || user.role == UserRole.OFFICIAL) {
      return RolePermissionConfigEntity(
        roleKey = "OFFICIAL",
        canCreateAssets = true,
        canPublishAssets = true,
        canSendAssets = true,
        canSendGifts = true,
        canSendVip = true,
        canManageUsers = true,
        canViewReports = true,
        canAccessStore = true,
        maxVipGiftLevel = 7,
        maxDailyAssetSends = 5000
      )
    }
    val roleKey = RoleAssetTarget.roleKeyForUserRole(user.role)
    return dao.getRolePermission(roleKey) ?: RolePermissionConfigEntity(roleKey = roleKey)
  }

  suspend fun isActiveAssistantOfficial(userId: String): Boolean = withContext(Dispatchers.IO) {
    val user = database.userDao().getUserById(userId) ?: return@withContext false
    if (user.role != UserRole.ASSISTANT_OFFICIAL) return@withContext false
    val acc = dao.getAssistantOfficialAccount(userId) ?: return@withContext true
    val now = System.currentTimeMillis()
    acc.status == "ACTIVE" && (acc.expiresAt <= 0L || acc.expiresAt > now)
  }

  private fun isSuperOfficial(user: UserEntity): Boolean =
    user.isSuperOfficialAdmin() || user.role == UserRole.OFFICIAL

  // ---- 1. Super Official Admin: Role Permission Control ----
  suspend fun updateRolePermissions(config: RolePermissionConfigEntity): Result<RolePermissionConfigEntity> =
    withContext(Dispatchers.IO) {
      val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      if (!isSuperOfficial(actor)) {
        return@withContext Result.failure(SecurityException("Only Super Official Admin can modify role permissions."))
      }
      val normalized = config.copy(
        maxVipGiftLevel = config.maxVipGiftLevel.coerceIn(0, 7),
        maxDailyAssetSends = config.maxDailyAssetSends.coerceIn(0, 5000),
        updatedBy = actor.nickname,
        updatedAt = System.currentTimeMillis()
      )
      dao.upsertRolePermission(normalized)
      cloudWriters().syncRolePermission(normalized)
      logActivity(
        actor = actor,
        targetRole = normalized.roleKey,
        action = "UPDATE_ROLE_PERMISSIONS",
        summary = "Updated permissions for ${RoleAssetTarget.fromKey(normalized.roleKey).displayName}"
      )
      Result.success(normalized)
    }

  // ---- 2. Super Official Admin: Assistant Official Account Lifecycle ----
  suspend fun assignAssistantOfficialByLivoId(
    livoId: Long,
    dailySendLimit: Int = 25,
    maxVipLevel: Int = 3,
    durationDays: Int = -1,
    notes: String = ""
  ): Result<AssistantOfficialAccountEntity> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val now = System.currentTimeMillis()
    val hasActiveManagerPanel = database.enterpriseDao().getPanelsForUser(actor.id).any {
      it.panelType == PanelType.MANAGER.name &&
        it.status == "ACTIVE" &&
        (it.expiresAt <= 0L || it.expiresAt > now)
    }
    val actorIsSuperOfficial = isSuperOfficial(actor)
    val actorIsManager = actor.role == UserRole.MANAGER || hasActiveManagerPanel
    if (!actorIsSuperOfficial && !actorIsManager) {
      return@withContext Result.failure(SecurityException("Only Official Owner or Manager can appoint Assistant Officials."))
    }
    val target = database.userDao().getUserByLivoId(livoId)
      ?: return@withContext Result.failure(NoSuchElementException("No user found with MILO ID $livoId"))
    if (target.isPrimarySuperOfficialId()) {
      return@withContext Result.failure(IllegalArgumentException("Cannot reassign the Super Official Admin account."))
    }
    val effectiveDurationDays = if (actorIsSuperOfficial) {
      durationDays
    } else {
      if (durationDays <= 0 || durationDays > PanelDurationPolicy.MAX_RESTRICTED_DAYS) {
        return@withContext Result.failure(
          IllegalArgumentException("Managers can assign Assistant Official for 1 to ${PanelDurationPolicy.MAX_RESTRICTED_DAYS} days only.")
        )
      }
      durationDays
    }
    val expiresAt = if (effectiveDurationDays > 0) now + effectiveDurationDays.toLong() * 86_400_000L else -1L
    val account = AssistantOfficialAccountEntity(
      userId = target.id,
      userLivoId = target.livoId,
      userName = target.nickname,
      userAvatar = target.avatarUrl,
      status = "ACTIVE",
      assignedUsersCount = 0,
      dailySendLimit = dailySendLimit.coerceIn(1, 5000),
      maxVipLevel = maxVipLevel.coerceIn(0, 7),
      assignedBy = actor.nickname,
      assignedAt = now,
      expiresAt = expiresAt,
      notes = notes.trim(),
      updatedAt = now
    )
    val updatedUser = target.copy(role = UserRole.ASSISTANT_OFFICIAL)
    database.userDao().updateUser(updatedUser)
    dao.upsertAssistantOfficialAccount(account)

    val assignment = RoleAssignmentRecordEntity(
      userId = target.id,
      userLivoId = target.livoId,
      userName = target.nickname,
      roleKey = RoleAssetTarget.ASSISTANT_OFFICIAL.key,
      status = "ACTIVE",
      assignedBy = actor.nickname,
      assignedByUid = actor.id,
      assignedAt = now,
      expiresAt = expiresAt,
      notes = notes.trim()
    )
    dao.upsertRoleAssignment(assignment)

    // Create matching EnterprisePanelEntity so Assistant Official automatically sees their panel in Enterprise Hub
    database.enterpriseDao().upsertPanel(
      EnterprisePanelEntity(
        panelId = "PNL-AO-${target.livoId}",
        accountId = "ACC-${target.livoId}",
        userId = target.id,
        userLivoId = target.livoId,
        userName = target.nickname,
        userAvatar = target.avatarUrl,
        panelType = PanelType.ASSISTANT_OFFICIAL.name,
        hierarchyLevel = PanelType.ASSISTANT_OFFICIAL.hierarchyLevel,
        permissionsCsv = EnterprisePermission.toCsv(EnterprisePermission.defaultCeilingFor(PanelType.ASSISTANT_OFFICIAL)),
        expiresAt = expiresAt,
        durationDays = effectiveDurationDays,
        status = "ACTIVE",
        notes = notes.trim(),
        createdBy = actor.nickname
      )
    )

    onUserMutated(target.id)
    cloudWriters().updateUserProfiles(updatedUser)
    cloudWriters().syncAssistantOfficialAccount(account)
    cloudWriters().syncRoleAssignment(assignment)
    logActivity(
      actor = actor,
      targetRole = RoleAssetTarget.ASSISTANT_OFFICIAL.key,
      targetUserId = target.id,
      action = "GRANT_ASSISTANT_OFFICIAL",
      summary = "Appointed ${target.nickname} (ID ${target.livoId}) as Assistant Official"
    )
    Result.success(account)
  }

  suspend fun updateAssistantOfficialStatus(userId: String, newStatus: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      if (!isSuperOfficial(actor)) {
        return@withContext Result.failure(SecurityException("Only Super Official Admin can update Assistant Official status."))
      }
      val acc = dao.getAssistantOfficialAccount(userId)
        ?: return@withContext Result.failure(NoSuchElementException("Assistant Official account not found."))
      val updated = acc.copy(status = newStatus, updatedAt = System.currentTimeMillis())
      dao.upsertAssistantOfficialAccount(updated)
      cloudWriters().syncAssistantOfficialAccount(updated)

      if (newStatus != "ACTIVE") {
        database.userDao().getUserById(userId)?.let { u ->
          if (u.role == UserRole.ASSISTANT_OFFICIAL) {
            val reverted = u.copy(role = UserRole.USER)
            database.userDao().updateUser(reverted)
            onUserMutated(userId)
            cloudWriters().updateUserProfiles(reverted)
          }
        }
        database.enterpriseDao().getPanelByUserAndType(userId, PanelType.ASSISTANT_OFFICIAL.name)?.let { pnl ->
          database.enterpriseDao().upsertPanel(pnl.copy(status = newStatus))
        }
      } else {
        database.userDao().getUserById(userId)?.let { u ->
          val promoted = u.copy(role = UserRole.ASSISTANT_OFFICIAL)
          database.userDao().updateUser(promoted)
          onUserMutated(userId)
          cloudWriters().updateUserProfiles(promoted)
        }
        database.enterpriseDao().getPanelByUserAndType(userId, PanelType.ASSISTANT_OFFICIAL.name)?.let { pnl ->
          database.enterpriseDao().upsertPanel(pnl.copy(status = "ACTIVE"))
        }
      }
      logActivity(
        actor = actor,
        targetRole = RoleAssetTarget.ASSISTANT_OFFICIAL.key,
        targetUserId = userId,
        action = "SET_ASSISTANT_OFFICIAL_STATUS",
        summary = "Set ${acc.userName} status to $newStatus"
      )
      Result.success(Unit)
    }

  // ---- 3. Role-Based Asset Studio: Create / Draft / Publish / Delete ----
  suspend fun saveRoleAsset(
    asset: RoleAssetEntity,
    publishNow: Boolean
  ): Result<RoleAssetEntity> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (asset.assetName.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("Asset name is required."))
    }
    val parsedRoles = RoleAssetTarget.parseTargetRoles(asset.targetRole)
    if (parsedRoles.isEmpty()) {
      return@withContext Result.failure(IllegalArgumentException("Select at least one target role."))
    }
    val targetRole = RoleAssetTarget.encodeTargetRoles(parsedRoles)
    val superOfficial = isSuperOfficial(actor)
    val perms = getEffectivePermissionsForUser(actor)

    if (!superOfficial) {
      if (!perms.canCreateAssets) {
        return@withContext Result.failure(SecurityException("You do not have permission to create assets."))
      }
      if (publishNow && !perms.canPublishAssets) {
        return@withContext Result.failure(SecurityException("You do not have permission to publish assets. Save as Draft instead."))
      }
      val actorRoleKey = RoleAssetTarget.roleKeyForUserRole(actor.role)
      if (parsedRoles.any { it.key != actorRoleKey }) {
        return@withContext Result.failure(SecurityException("You can only manage assets targeting your own role ($actorRoleKey)."))
      }
      if (actor.role == UserRole.ASSISTANT_OFFICIAL && !isActiveAssistantOfficial(actor.id)) {
        return@withContext Result.failure(SecurityException("Your Assistant Official account is inactive or expired."))
      }
    }

    val now = System.currentTimeMillis()
    val finalStatus = if (publishNow) "PUBLISHED" else "DRAFT"
    val finalAsset = asset.copy(
      assetName = asset.assetName.trim(),
      description = asset.description.trim(),
      targetRole = targetRole,
      coinPrice = asset.coinPrice.coerceAtLeast(0L),
      durationDays = if (asset.durationDays == 0) -1 else asset.durationDays,
      status = finalStatus,
      isEnabled = publishNow,
      createdBy = asset.createdBy.ifBlank { actor.nickname },
      createdByUid = asset.createdByUid.ifBlank { actor.id },
      updatedAt = now
    )
    dao.upsertRoleAsset(finalAsset)
    cloudWriters().syncRoleAsset(finalAsset)

    if (publishNow) {
      // Clear linked draft if published
      dao.deleteDraft("drf_${finalAsset.assetId}")
      cloudWriters().deleteAssetDraftDoc("drf_${finalAsset.assetId}")
    } else {
      val draft = AssetDraftEntity(
        draftId = "drf_${finalAsset.assetId}",
        linkedAssetId = finalAsset.assetId,
        assetName = finalAsset.assetName,
        assetType = finalAsset.assetType,
        targetRole = finalAsset.targetRole,
        imageUrl = finalAsset.imageUrl,
        animationUrl = finalAsset.animationUrl,
        description = finalAsset.description,
        coinPrice = finalAsset.coinPrice,
        durationDays = finalAsset.durationDays,
        category = finalAsset.category,
        createdBy = finalAsset.createdBy,
        createdByUid = finalAsset.createdByUid,
        createdAt = finalAsset.createdAt,
        updatedAt = now,
        status = "DRAFT"
      )
      dao.upsertDraft(draft)
      cloudWriters().syncAssetDraft(draft)
    }

    logActivity(
      actor = actor,
      targetRole = finalAsset.targetRole,
      action = if (publishNow) "PUBLISH_ROLE_ASSET" else "SAVE_ROLE_ASSET_DRAFT",
      summary = "${if (publishNow) "Published" else "Saved draft"} ${finalAsset.assetName} (${RoleAssetType.label(finalAsset.assetType)}) for ${RoleAssetTarget.formatDisplayNames(finalAsset.targetRole)}",
      assetId = finalAsset.assetId
    )
    Result.success(finalAsset)
  }

  suspend fun deleteRoleAsset(assetId: String): Result<Unit> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val existing = dao.getRoleAssetById(assetId)
      ?: return@withContext Result.failure(NoSuchElementException("Asset not found."))
    val superOfficial = isSuperOfficial(actor)
    if (!superOfficial) {
      val perms = getEffectivePermissionsForUser(actor)
      val actorRoleKey = RoleAssetTarget.roleKeyForUserRole(actor.role)
      val existingRoleKeys = RoleAssetTarget.parseTargetRoleKeys(existing.targetRole)
      if (!perms.canCreateAssets || existingRoleKeys != listOf(actorRoleKey)) {
        return@withContext Result.failure(SecurityException("You do not have permission to delete this role asset."))
      }
    }
    val affectedInventory = dao.getInventoryItemsByAssetId(assetId)
    dao.deleteInventoryByAssetId(assetId)
    affectedInventory.map { it.userId }.distinct().forEach { uid ->
      val u = database.userDao().getUserById(uid) ?: return@forEach
      var updated = u
      if (updated.equippedFrameId == assetId) updated = updated.copy(equippedFrameId = null, activeFrameUrl = "")
      if (updated.equippedEntryEffectId == assetId) updated = updated.copy(equippedEntryEffectId = null)
      if (updated.chatBubbleId == assetId) updated = updated.copy(chatBubbleId = "")
      if (updated.equippedProfileCardId == assetId) updated = updated.copy(equippedProfileCardId = "")
      if (updated.equippedFloatingScreenId == assetId) updated = updated.copy(equippedFloatingScreenId = "")
      if (updated != u) {
        database.userDao().updateUser(updated)
        onUserMutated(uid)
        cloudWriters().updateUserProfiles(updated)
      }
    }
    dao.deleteRoleAsset(assetId)
    dao.deleteDraft("drf_$assetId")
    cloudWriters().deleteRoleAssetDoc(assetId)
    cloudWriters().deleteAssetDraftDoc("drf_$assetId")
    logActivity(
      actor = actor,
      targetRole = existing.targetRole,
      action = "DELETE_ROLE_ASSET",
      summary = "Deleted ${existing.assetName} from ${existing.targetRole}",
      assetId = assetId
    )
    Result.success(Unit)
  }

  // ---- 4. Role-Wise Asset Delivery (Strictly blocks mismatched roles!) ----
  suspend fun sendRoleAssetToUser(
    recipientLivoId: Long,
    assetId: String,
    durationDaysOverride: Int? = null,
    notes: String = ""
  ): Result<AssetDeliveryRecordEntity> = withContext(Dispatchers.IO) {
    val sender = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val asset = dao.getRoleAssetById(assetId)
      ?: return@withContext Result.failure(NoSuchElementException("Asset not found."))
    if (asset.status != "PUBLISHED" || !asset.isEnabled) {
      return@withContext Result.failure(IllegalStateException("Only published assets can be sent to users."))
    }
    val recipient = database.userDao().getUserByLivoId(recipientLivoId)
      ?: return@withContext Result.failure(NoSuchElementException("No user found with MILO ID $recipientLivoId."))

    val superOfficial = isSuperOfficial(sender)
    val perms = getEffectivePermissionsForUser(sender)
    if (!superOfficial) {
      if (!perms.canSendAssets) {
        return@withContext Result.failure(SecurityException("You do not have permission to send assets."))
      }
      if (!RoleAssetTarget.matchesSenderRole(asset.targetRole, sender.role)) {
        val allowedLabel = RoleAssetTarget.formatDisplayNames(asset.targetRole)
        return@withContext Result.failure(SecurityException("Only $allowedLabel roles can send '${asset.assetName}'."))
      }
      if (sender.role == UserRole.ASSISTANT_OFFICIAL) {
        val acc = dao.getAssistantOfficialAccount(sender.id)
        if (acc == null || acc.status != "ACTIVE") {
          return@withContext Result.failure(SecurityException("Your Assistant Official account is inactive."))
        }
        val dayStart = System.currentTimeMillis() - 86_400_000L
        val sentToday = dao.countDeliveriesSince(sender.id, dayStart)
        if (acc.dailySendLimit > 0 && sentToday >= acc.dailySendLimit) {
          return@withContext Result.failure(IllegalStateException("Daily send limit reached (${acc.dailySendLimit}/day)."))
        }
      }
    }

    // CRITICAL: enforce strict role eligibility for recipient!
    if (!RoleAssetTarget.matchesUserRole(asset.targetRole, recipient.role)) {
      val requiredLabel = RoleAssetTarget.formatDisplayNames(asset.targetRole)
      return@withContext Result.failure(
        SecurityException("Blocked: '${asset.assetName}' is restricted to $requiredLabel users. ${recipient.nickname} is ${recipient.role.displayName}.")
      )
    }

    val now = System.currentTimeMillis()
    val effectiveDays = durationDaysOverride ?: asset.durationDays
    val expiresAt = if (effectiveDays > 0) now + effectiveDays.toLong() * 86_400_000L else -1L
    val invItem = RoleAssetInventoryEntity(
      inventoryId = "${recipient.id}__${asset.assetId}",
      userId = recipient.id,
      userLivoId = recipient.livoId,
      userName = recipient.nickname,
      assetId = asset.assetId,
      assetName = asset.assetName,
      assetType = asset.assetType,
      targetRole = asset.targetRole,
      imageUrl = asset.imageUrl,
      animationUrl = asset.animationUrl,
      isEquipped = false,
      assignedBy = sender.nickname,
      assignedByUid = sender.id,
      acquiredAt = now,
      expiresAt = expiresAt,
      status = "ACTIVE"
    )
    val delivery = AssetDeliveryRecordEntity(
      assetId = asset.assetId,
      assetName = asset.assetName,
      assetType = asset.assetType,
      targetRole = asset.targetRole,
      recipientUserId = recipient.id,
      recipientLivoId = recipient.livoId,
      recipientName = recipient.nickname,
      senderUserId = sender.id,
      senderName = sender.nickname,
      senderRole = RoleAssetTarget.roleKeyForUserRole(sender.role),
      durationDays = effectiveDays,
      coinPrice = asset.coinPrice,
      expiresAt = expiresAt,
      deliveryType = if (sender.role == UserRole.ASSISTANT_OFFICIAL) "ASSISTANT_SEND" else "ADMIN_SEND",
      notes = notes.trim(),
      status = "DELIVERED",
      deliveredAt = now
    )

    dao.upsertInventoryItem(invItem)
    dao.upsertDeliveryRecord(delivery)

    // Notify recipient via in-app Notification
    database.socialDao().insertNotification(
      NotificationEntity(
        userId = recipient.id,
        type = "SYSTEM",
        title = "New ${RoleAssetType.label(asset.assetType)} Received!",
        content = "${sender.nickname} sent you '${asset.assetName}' (${if (effectiveDays > 0) "${effectiveDays}d" else "Permanent"})."
      )
    )

    cloudWriters().syncRoleAssetInventory(invItem)
    cloudWriters().syncAssetDeliveryRecord(delivery)
    logActivity(
      actor = sender,
      targetRole = asset.targetRole,
      targetUserId = recipient.id,
      action = "SEND_ROLE_ASSET",
      summary = "Sent ${asset.assetName} to ${recipient.nickname} (ID ${recipient.livoId})",
      assetId = asset.assetId
    )
    Result.success(delivery)
  }

  // ---- 5. Equip / Unequip Role Asset (re-verifies user still holds authorized role!) ----
  suspend fun toggleEquipRoleAsset(inventoryId: String, equip: Boolean): Result<String> =
    withContext(Dispatchers.IO) {
      val user = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      val item = dao.getInventoryItem(inventoryId)
        ?: return@withContext Result.failure(NoSuchElementException("Asset not found in inventory."))
      if (item.userId != user.id) {
        return@withContext Result.failure(SecurityException("You can only equip assets from your own inventory."))
      }
      if (equip) {
        val now = System.currentTimeMillis()
        if (item.status != "ACTIVE" || (item.expiresAt in 1..now)) {
          return@withContext Result.failure(IllegalStateException("This asset has expired or been revoked."))
        }
        if (!RoleAssetTarget.matchesUserRole(item.targetRole, user.role)) {
          return@withContext Result.failure(
            SecurityException("You no longer hold any required role (${RoleAssetTarget.formatDisplayNames(item.targetRole)}) to equip ${item.assetName}.")
          )
        }
        val roleTypesToClear = when (item.assetType) {
          RoleAssetType.FRAME, RoleAssetType.DECORATION -> listOf(RoleAssetType.FRAME, RoleAssetType.DECORATION)
          else -> listOf(item.assetType)
        }
        val decorTypesToClear = when (item.assetType) {
          RoleAssetType.FRAME, RoleAssetType.DECORATION -> listOf("FRAME", "AVATAR_DECORATION")
          RoleAssetType.CHAT_BUBBLE -> listOf("BUBBLE")
          else -> listOf(item.assetType)
        }
        val vipCategoryToClear = when (item.assetType) {
          RoleAssetType.FRAME, RoleAssetType.DECORATION -> "VIP_FRAME"
          RoleAssetType.ENTRY_EFFECT -> "VIP_ENTRANCE"
          RoleAssetType.CHAT_BUBBLE -> "VIP_CHAT_BUBBLE"
          else -> null
        }
        roleTypesToClear.forEach { rt ->
          val prevEquipped = dao.getInventoryItemsByType(user.id, rt).filter { it.isEquipped && it.inventoryId != item.inventoryId }
          dao.unequipInventoryType(user.id, rt)
          prevEquipped.forEach { prev ->
            cloudWriters().syncRoleAssetInventory(prev.copy(isEquipped = false))
          }
        }
        val existingDecor = database.platformUpgradeDao().observeUserDecorations(user.id).firstOrNull().orEmpty()
        decorTypesToClear.forEach { dt ->
          existingDecor.filter { it.assetType == dt && it.isEquipped }.forEach { prev ->
            cloudWriters().syncUserDecorationOwnership(prev.copy(isEquipped = false))
          }
          database.platformUpgradeDao().unequipDecorationType(user.id, dt)
        }
        if (vipCategoryToClear != null) {
          database.growthAndBannerDao().unequipVipCategory(user.id, vipCategoryToClear)
        }
        val updated = item.copy(isEquipped = true)
        dao.upsertInventoryItem(updated)
        cloudWriters().syncRoleAssetInventory(updated)
        applyEquippedRoleAssetToUserProfile(user, updated, equip = true)
        Result.success("Equipped ${item.assetName}")
      } else {
        val updated = item.copy(isEquipped = false)
        dao.upsertInventoryItem(updated)
        cloudWriters().syncRoleAssetInventory(updated)
        applyEquippedRoleAssetToUserProfile(user, updated, equip = false)
        Result.success("Unequipped ${item.assetName}")
      }
    }

  suspend fun deleteRoleInventoryItem(inventoryId: String): Result<String> = withContext(Dispatchers.IO) {
    val user = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val item = dao.getInventoryItem(inventoryId)
      ?: return@withContext Result.failure(NoSuchElementException("Asset not found in inventory."))
    if (item.userId != user.id) {
      return@withContext Result.failure(SecurityException("You can only delete assets from your own inventory."))
    }
    applyEquippedRoleAssetToUserProfile(user, item, equip = false)
    dao.deleteInventoryItem(inventoryId)
    cloudWriters().deleteRoleAssetInventory(inventoryId)
    Result.success("Deleted ${item.assetName} from Backpack")
  }

  private suspend fun applyEquippedRoleAssetToUserProfile(
    user: UserEntity,
    item: RoleAssetInventoryEntity,
    equip: Boolean
  ) {
    val fresh = database.userDao().getUserById(user.id) ?: user
    val updated = when (item.assetType) {
      RoleAssetType.FRAME, RoleAssetType.DECORATION -> {
        if (equip) {
          database.roomDao().updateSeatProfileForUser(fresh.id, fresh.nickname, fresh.avatarUrl, item.assetId)
          fresh.copy(equippedFrameId = item.assetId, activeFrameUrl = item.imageUrl)
        } else if (fresh.equippedFrameId == item.assetId) {
          database.roomDao().updateSeatProfileForUser(fresh.id, fresh.nickname, fresh.avatarUrl, null)
          fresh.copy(equippedFrameId = null, activeFrameUrl = "")
        } else fresh
      }
      RoleAssetType.ENTRY_EFFECT -> {
        if (equip) fresh.copy(equippedEntryEffectId = item.assetId)
        else if (fresh.equippedEntryEffectId == item.assetId) fresh.copy(equippedEntryEffectId = null)
        else fresh
      }
      RoleAssetType.PROFILE_CARD -> {
        if (equip) fresh.copy(equippedProfileCardId = item.assetId)
        else if (fresh.equippedProfileCardId == item.assetId) fresh.copy(equippedProfileCardId = "")
        else fresh
      }
      RoleAssetType.FLOATING_SCREEN -> {
        if (equip) fresh.copy(equippedFloatingScreenId = item.assetId)
        else if (fresh.equippedFloatingScreenId == item.assetId) fresh.copy(equippedFloatingScreenId = "")
        else fresh
      }
      RoleAssetType.CHAT_BUBBLE -> {
        if (equip) fresh.copy(chatBubbleId = item.assetId)
        else if (fresh.chatBubbleId == item.assetId) fresh.copy(chatBubbleId = "")
        else fresh
      }
      else -> fresh
    }
    if (updated != fresh) {
      database.userDao().updateUser(updated)
      onUserMutated(fresh.id)
      cloudWriters().updateUserProfiles(updated)
    }
  }

  // ---- 6. Public Store Purchase (STRICTLY only STORE-targeted published assets!) ----
  suspend fun purchaseStoreRoleAsset(assetId: String): Result<AssetDeliveryRecordEntity> =
    withContext(Dispatchers.IO) {
      val buyer = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      val asset = dao.getRoleAssetById(assetId)
        ?: return@withContext Result.failure(NoSuchElementException("Store item not found."))
      if (!RoleAssetTarget.containsRole(asset.targetRole, RoleAssetTarget.STORE)) {
        return@withContext Result.failure(SecurityException("Administrative-only assets cannot be purchased from the Store."))
      }
      if (asset.status != "PUBLISHED" || !asset.isEnabled) {
        return@withContext Result.failure(IllegalStateException("This Store item is currently unavailable."))
      }

      val now = System.currentTimeMillis()
      val expiresAt = if (asset.durationDays > 0) now + asset.durationDays.toLong() * 86_400_000L else -1L
      val invItem = RoleAssetInventoryEntity(
        inventoryId = "${buyer.id}__${asset.assetId}",
        userId = buyer.id,
        userLivoId = buyer.livoId,
        userName = buyer.nickname,
        assetId = asset.assetId,
        assetName = asset.assetName,
        assetType = asset.assetType,
        targetRole = asset.targetRole,
        imageUrl = asset.imageUrl,
        animationUrl = asset.animationUrl,
        isEquipped = false,
        assignedBy = "STORE",
        assignedByUid = buyer.id,
        acquiredAt = now,
        expiresAt = expiresAt,
        status = "ACTIVE"
      )
      val delivery = AssetDeliveryRecordEntity(
        assetId = asset.assetId,
        assetName = asset.assetName,
        assetType = asset.assetType,
        targetRole = asset.targetRole,
        recipientUserId = buyer.id,
        recipientLivoId = buyer.livoId,
        recipientName = buyer.nickname,
        senderUserId = "STORE",
        senderName = "MILO Store",
        senderRole = RoleAssetTarget.STORE.key,
        durationDays = asset.durationDays,
        coinPrice = asset.coinPrice,
        expiresAt = expiresAt,
        deliveryType = "STORE_PURCHASE",
        notes = "Purchased from MILO Store",
        status = "DELIVERED",
        deliveredAt = now
      )

      val storeTxId = "TX-RSTORE-${UUID.randomUUID().toString().take(8)}"
      val txErr = database.withTransaction {
        if (asset.coinPrice > 0L) {
          val wallet = database.walletDao().getWallet(buyer.id)
            ?: return@withTransaction IllegalStateException("Wallet not found.")
          if (wallet.balance < asset.coinPrice) {
            return@withTransaction IllegalStateException("Insufficient coins (${asset.coinPrice} required).")
          }
          val updatedWallet = wallet.copy(
            balance = wallet.balance - asset.coinPrice,
            totalSpent = wallet.totalSpent + asset.coinPrice,
            updatedAt = now
          )
          database.walletDao().insertOrUpdateWallet(updatedWallet)
          database.walletDao().insertTransaction(
            CoinTransactionEntity(
              transactionId = storeTxId,
              userId = buyer.id,
              amount = -asset.coinPrice,
              balanceBefore = wallet.balance,
              balanceAfter = updatedWallet.balance,
              type = "GIFT_SEND",
              description = "Store purchase: ${asset.assetName}",
              referenceId = asset.assetId
            )
          )
        }
        dao.upsertInventoryItem(invItem)
        dao.upsertDeliveryRecord(delivery)
        null
      }
      if (txErr != null) return@withContext Result.failure(txErr)

      if (asset.coinPrice > 0L) {
        coinEconomyProvider()?.recordStorePurchaseAndProfit(
          sourceTxId = storeTxId,
          user = buyer,
          itemId = asset.assetId,
          itemName = asset.assetName,
          rawItemType = asset.assetType,
          durationDays = asset.durationDays,
          configuredPriceCoins = asset.coinPrice,
          isPaidPurchase = true,
          timestamp = now
        )
      }

      cloudWriters().syncRoleAssetInventory(invItem)
      cloudWriters().syncAssetDeliveryRecord(delivery)
      logActivity(
        actor = buyer,
        targetRole = RoleAssetTarget.STORE.key,
        targetUserId = buyer.id,
        action = "STORE_PURCHASE",
        summary = "${buyer.nickname} purchased ${asset.assetName} for ${asset.coinPrice} coins",
        assetId = asset.assetId
      )
      Result.success(delivery)
    }

  // ---- 6b. Assistant Official Authorized Gift Delivery ----
  suspend fun sendAuthorizedGift(
    recipientUserId: String,
    giftId: String,
    giftName: String,
    giftEmoji: String
  ): Result<String> = withContext(Dispatchers.IO) {
    val sender = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val superOfficial = isSuperOfficial(sender)
    if (!superOfficial) {
      val perms = getEffectivePermissionsForUser(sender)
      if (!perms.canSendGifts) {
        return@withContext Result.failure(SecurityException("Gift sending is disabled by Super Official Admin."))
      }
      if (sender.role == UserRole.ASSISTANT_OFFICIAL && !isActiveAssistantOfficial(sender.id)) {
        return@withContext Result.failure(SecurityException("Your Assistant Official account is inactive or expired."))
      }
    }
    val recipient = database.userDao().getUserById(recipientUserId)
      ?: return@withContext Result.failure(NoSuchElementException("Recipient not found."))

    database.socialDao().insertNotification(
      NotificationEntity(
        userId = recipient.id,
        type = "SYSTEM",
        title = "Gift from ${sender.role.displayName}",
        content = "${sender.nickname} sent you $giftEmoji $giftName!"
      )
    )
    logActivity(
      actor = sender,
      targetRole = RoleAssetTarget.roleKeyForUserRole(sender.role),
      targetUserId = recipient.id,
      action = "SEND_AUTHORIZED_GIFT",
      summary = "Sent gift '$giftName' to ${recipient.nickname} (ID ${recipient.livoId})",
      assetId = giftId
    )
    Result.success("Sent $giftName to ${recipient.nickname}")
  }

  // ---- 7. Activity Logging Helper ----
  suspend fun logActivity(
    actor: UserEntity,
    targetRole: String,
    action: String,
    summary: String,
    targetUserId: String = "",
    assetId: String = ""
  ) {
    val log = RoleActivityLogEntity(
      actorUid = actor.id,
      actorName = actor.nickname,
      actorRole = RoleAssetTarget.roleKeyForUserRole(actor.role),
      targetRole = targetRole,
      targetUserId = targetUserId,
      action = action,
      summary = summary,
      assetId = assetId,
      timestamp = System.currentTimeMillis()
    )
    dao.insertRoleActivityLog(log)
    cloudWriters().syncRoleActivityLog(log)
  }
}
