package com.example.data.repository

import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.remote.cloud.LivoCloudWriters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext
import java.util.UUID

class GiftSystemEngine(
  private val database: LivoDatabase,
  private val getCurrentUser: () -> UserEntity?,
  private val getActivePanelTypesForUser: suspend (String) -> Set<PanelType>,
  private val cloudWriters: () -> LivoCloudWriters? = { null }
) {
  private val dao = database.giftSystemDao()

  private val _roomGiftAnimations = MutableSharedFlow<RoomGiftAnimationEvent>(extraBufferCapacity = 32)
  val roomGiftAnimations: SharedFlow<RoomGiftAnimationEvent> = _roomGiftAnimations.asSharedFlow()

  private val emittedAnimationIds = LinkedHashSet<String>()

  fun emitRoomGiftAnimation(event: RoomGiftAnimationEvent) {
    synchronized(emittedAnimationIds) {
      if (!emittedAnimationIds.add(event.eventId)) return
      if (emittedAnimationIds.size > 150) {
        val iterator = emittedAnimationIds.iterator()
        if (iterator.hasNext()) {
          iterator.next()
          iterator.remove()
        }
      }
    }
    _roomGiftAnimations.tryEmit(event)
  }

  fun observeAllGifts(): Flow<List<DynamicGiftEntity>> = dao.observeAllGifts()
  fun observePublishedGifts(): Flow<List<DynamicGiftEntity>> = dao.observeAllGifts().map { list ->
    list.filter { it.status == "PUBLISHED" && it.isAvailable }
  }
  fun observeCategories(): Flow<List<GiftCategoryEntity>> = dao.observeGiftCategories()
  fun observeGiftSettings(): Flow<GiftSystemSettingsEntity> =
    dao.observeGiftSettings().map { it ?: GiftSystemSettingsEntity() }
  fun observePanelPermissions(): Flow<List<GiftPanelPermissionEntity>> = dao.observePanelPermissions()
  fun observePriceLogs(): Flow<List<GiftPriceLogEntity>> = dao.observePriceLogs()
  fun observeDistributions(): Flow<List<GiftDistributionEntity>> = dao.observeDistributions()

  suspend fun ensureDefaultsSeeded(
    legacyCatalog: List<GiftItem>,
    legacyLuckyCatalog: List<LuckyGiftItem>
  ) = withContext(Dispatchers.IO) {
    if (dao.getGiftSettings() == null) {
      dao.upsertGiftSettings(GiftSystemSettingsEntity())
    }

    val existingCategories = dao.getGiftCategories()
    if (existingCategories.isEmpty()) {
      val defaultCategories = listOf(
        GiftCategoryEntity("cat_luxury", "Luxury", "👑", 1),
        GiftCategoryEntity("cat_special", "Special", "✨", 2),
        GiftCategoryEntity("cat_event", "Event", "🎉", 3),
        GiftCategoryEntity("cat_exclusive", "Exclusive", "🚀", 4),
        GiftCategoryEntity("cat_lucky", "Lucky", "🍀", 5),
        GiftCategoryEntity("cat_cp", "CP", "💑", 6)
      )
      dao.insertCategories(defaultCategories)
    } else if (existingCategories.none { it.id == "cat_cp" }) {
      dao.insertCategories(listOf(GiftCategoryEntity("cat_cp", "CP", "💑", 6)))
    }

    val existingPerms = PanelType.values().associateBy { it.name }
    val missingPerms = existingPerms.keys.mapNotNull { panelName ->
      if (dao.getPanelPermission(panelName) == null) {
        val isOfficial = panelName == PanelType.OFFICIAL.name
        GiftPanelPermissionEntity(
          panelType = panelName,
          canViewAnalytics = isOfficial || panelName == PanelType.MANAGER.name || panelName == PanelType.SUPER_ADMIN.name,
          canCreateGift = isOfficial,
          canEditPrice = isOfficial,
          canPublishOrDisable = isOfficial,
          canDeleteGift = isOfficial,
          canManageCategories = isOfficial,
          canSendFreeGifts = isOfficial,
          canSendEventGifts = isOfficial,
          canToggleLocations = isOfficial,
          maxDailyFreeCoinsLimit = if (isOfficial) Long.MAX_VALUE / 4 else 0L
        )
      } else null
    }
    if (missingPerms.isNotEmpty()) {
      dao.insertPanelPermissions(missingPerms)
    }

    if (dao.getAllGifts().isEmpty()) {
      val seededNormal = legacyCatalog.mapIndexed { idx, g ->
        val catId = "cat_${g.category.lowercase()}"
        val gType = when {
          g.category.equals("Exclusive", true) || g.coinPrice >= 15000 -> "VIP"
          g.category.equals("Luxury", true) -> "LUXURY"
          g.category.equals("Event", true) -> "EVENT"
          g.category.equals("Special", true) -> "SPECIAL"
          else -> "NORMAL"
        }
        DynamicGiftEntity(
          id = g.id,
          name = g.name,
          description = "${g.category} virtual gift for live voice appreciation",
          categoryId = catId,
          categoryName = g.category,
          giftType = gType,
          coinPrice = g.coinPrice,
          receiverDiamondReward = -1L,
          senderXpReward = (g.coinPrice / 10L).coerceAtLeast(1L),
          charmPoints = g.coinPrice,
          wealthPoints = g.coinPrice,
          iconEmoji = g.iconEmoji,
          animationType = g.animationKey,
          animationDurationSec = if (g.coinPrice >= 10000L) 5 else 3,
          sortOrder = idx + 1,
          status = "PUBLISHED",
          isAvailable = true,
          showInStore = true
        )
      }
      val seededLucky = legacyLuckyCatalog.mapIndexed { idx, lg ->
        DynamicGiftEntity(
          id = lg.id,
          name = lg.name,
          description = "Lucky Gift • ${lg.receiverDiamondReward} 💎 to host + Lucky Prize Pool",
          categoryId = "cat_lucky",
          categoryName = "Lucky",
          giftType = "LUCKY",
          section = GiftSection.LUCKY,
          coinPrice = lg.coinPrice,
          receiverDiamondReward = lg.receiverDiamondReward,
          platformCommissionCoins = lg.platformCommissionCoins,
          promotionalPoolAllocationCoins = lg.promotionalPoolAllocationCoins,
          senderXpReward = lg.senderXpReward,
          charmPoints = lg.charmPoints,
          wealthPoints = lg.wealthPoints,
          iconEmoji = lg.iconEmoji,
          animationType = lg.animationKey,
          animationDurationSec = lg.animationDurationSec,
          sortOrder = 100 + idx,
          status = "PUBLISHED",
          isAvailable = lg.isAvailable,
          showInStore = true
        )
      }
      dao.insertGifts(seededNormal + seededLucky)
    }

    // Seed the 13 exact bundled MP4 video gifts only if missing so Official Panel edits never get overwritten.
    ensureBundledVideoGiftsPresent()
  }

  suspend fun ensureBundledVideoGiftsPresent() = withContext(Dispatchers.IO) {
    bundledVideoGifts().forEach { videoGift ->
      if (dao.getGiftById(videoGift.id) == null) {
        dao.upsertGift(videoGift)
      }
    }
  }

  private fun bundledVideoGifts(): List<DynamicGiftEntity> {
    data class Spec(
      val id: String,
      val name: String,
      val emoji: String,
      val section: String,
      val categoryId: String,
      val categoryName: String,
      val giftType: String,
      val durationSec: Int,
      val sortOrder: Int,
      val animationType: String
    )
    val specs = listOf(
      // Videos 1–6: CP Gifts
      Spec("gift_cp_01", "Moonlight Waltz", "💃", GiftSection.CP, "cat_cp", "CP", "PREMIUM", 16, 1, "GALAXY"),
      Spec("gift_cp_02", "Sakura Promise", "🌸", GiftSection.CP, "cat_cp", "CP", "PREMIUM", 16, 2, "SPARKLE"),
      Spec("gift_cp_03", "Cloud Nine Love", "☁️", GiftSection.CP, "cat_cp", "CP", "PREMIUM", 12, 3, "SPARKLE"),
      Spec("gift_cp_04", "Blossom Fairy", "🧚", GiftSection.CP, "cat_cp", "CP", "PREMIUM", 25, 4, "GALAXY"),
      Spec("gift_cp_05", "Eternal Cherry Love", "🌺", GiftSection.CP, "cat_cp", "CP", "PREMIUM", 11, 5, "SPARKLE"),
      Spec("gift_cp_06", "Winged Gold Lion", "🦁", GiftSection.CP, "cat_cp", "CP", "VIP", 8, 6, "CROWN"),
      // Videos 7–13: Normal Gifts
      Spec("gift_nm_01", "Sky Castle Turtle", "🏰", GiftSection.NORMAL, "cat_luxury", "Luxury", "ANIMATED", 6, 1, "SPARKLE"),
      Spec("gift_nm_02", "Golden Helicopter", "🚁", GiftSection.NORMAL, "cat_luxury", "Luxury", "VIP", 11, 2, "CROWN"),
      Spec("gift_nm_03", "Celestial Knight", "⚔️", GiftSection.NORMAL, "cat_luxury", "Luxury", "VIP", 17, 3, "DRAGON"),
      Spec("gift_nm_04", "Roaring King Lion", "🦁", GiftSection.NORMAL, "cat_luxury", "Luxury", "VIP", 3, 4, "CROWN"),
      Spec("gift_nm_05", "Ice Rose Palace", "❄️", GiftSection.NORMAL, "cat_luxury", "Luxury", "VIP", 8, 5, "GALAXY"),
      Spec("gift_nm_06", "Silver Prince", "👑", GiftSection.NORMAL, "cat_luxury", "Luxury", "VIP", 11, 6, "CROWN"),
      Spec("gift_nm_07", "Crystal Goddess", "💎", GiftSection.NORMAL, "cat_luxury", "Luxury", "VIP", 13, 7, "PHOENIX")
    )
    return specs.map { s ->
      DynamicGiftEntity(
        id = s.id,
        name = s.name,
        description = if (s.section == GiftSection.CP) {
          "Full-screen CP video gift with original sound"
        } else {
          "Full-screen animated video gift with original sound"
        },
        categoryId = s.categoryId,
        categoryName = s.categoryName,
        giftType = s.giftType,
        section = s.section,
        coinPrice = 10_000L,
        receiverDiamondReward = -1L,
        senderXpReward = 1_000L,
        charmPoints = 10_000L,
        wealthPoints = 10_000L,
        iconEmoji = s.emoji,
        iconUrl = "file:///android_asset/gift_thumbs/${s.id}.jpg",
        thumbnailUrl = "file:///android_asset/gift_thumbs/${s.id}.jpg",
        videoUrl = "android.resource://com.aistudio.livo.app/raw/${s.id}",
        animationMimeType = "video/mp4",
        animationType = s.animationType,
        animationDurationSec = s.durationSec,
        hasSoundEffect = true,
        sortOrder = s.sortOrder,
        status = "PUBLISHED",
        isAvailable = true,
        showInStore = true
      )
    }
  }

  suspend fun getPermissionForActor(actor: UserEntity): GiftPanelPermissionEntity {
    if (actor.role == UserRole.OFFICIAL) {
      return GiftPanelPermissionEntity(
        panelType = PanelType.OFFICIAL.name,
        canViewAnalytics = true,
        canCreateGift = true,
        canEditPrice = true,
        canPublishOrDisable = true,
        canDeleteGift = true,
        canManageCategories = true,
        canSendFreeGifts = true,
        canSendEventGifts = true,
        canToggleLocations = true,
        maxDailyFreeCoinsLimit = Long.MAX_VALUE / 4
      )
    }
    val panels = getActivePanelTypesForUser(actor.id)
    val rolePanel = PanelType.values().firstOrNull { it.linkedRole == actor.role }
    val allTypes = (panels + listOfNotNull(rolePanel)).mapNotNull { dao.getPanelPermission(it.name) }
    if (allTypes.isEmpty()) {
      return GiftPanelPermissionEntity(panelType = actor.role.name)
    }
    return GiftPanelPermissionEntity(
      panelType = allTypes.first().panelType,
      canViewAnalytics = allTypes.any { it.canViewAnalytics },
      canCreateGift = allTypes.any { it.canCreateGift },
      canEditPrice = allTypes.any { it.canEditPrice },
      canPublishOrDisable = allTypes.any { it.canPublishOrDisable },
      canDeleteGift = allTypes.any { it.canDeleteGift },
      canManageCategories = allTypes.any { it.canManageCategories },
      canSendFreeGifts = allTypes.any { it.canSendFreeGifts },
      canSendEventGifts = allTypes.any { it.canSendEventGifts },
      canToggleLocations = allTypes.any { it.canToggleLocations },
      maxDailyFreeCoinsLimit = allTypes.maxOfOrNull { it.maxDailyFreeCoinsLimit } ?: 0L
    )
  }

  private suspend fun requireGiftAdmin(check: (GiftPanelPermissionEntity) -> Boolean): Result<UserEntity> {
    val actor = getCurrentUser() ?: return Result.failure(IllegalStateException("Not logged in"))
    val perm = getPermissionForActor(actor)
    if (!check(perm)) {
      return Result.failure(IllegalStateException("Permission denied by Official Gift Governance."))
    }
    return Result.success(actor)
  }

  suspend fun createOrUpdateGift(
    gift: DynamicGiftEntity,
    priceChangeReason: String = "Official gift catalog update"
  ): Result<DynamicGiftEntity> = withContext(Dispatchers.IO) {
    val actor = requireGiftAdmin { it.canCreateGift || it.canEditPrice || it.canPublishOrDisable }
      .getOrElse { return@withContext Result.failure(it) }

    if (gift.name.isBlank()) return@withContext Result.failure(IllegalArgumentException("Gift name cannot be empty"))
    if (gift.coinPrice <= 0L) return@withContext Result.failure(IllegalArgumentException("Coin price must be greater than 0"))

    val existing = dao.getGiftById(gift.id)
    val perm = getPermissionForActor(actor)
    if (existing == null && !perm.canCreateGift) {
      return@withContext Result.failure(IllegalStateException("Not permitted to create gifts"))
    }
    if (existing != null && existing.coinPrice != gift.coinPrice && !perm.canEditPrice) {
      return@withContext Result.failure(IllegalStateException("Not permitted to edit gift prices"))
    }

    val now = System.currentTimeMillis()
    val sanitized = gift.copy(
      name = gift.name.trim(),
      description = gift.description.trim(),
      iconEmoji = gift.iconEmoji.ifBlank { "🎁" },
      charmPoints = gift.charmPoints.coerceAtLeast(1L),
      wealthPoints = gift.wealthPoints.coerceAtLeast(1L),
      updatedBy = "${actor.nickname} (${actor.role.displayName})",
      updatedAt = now,
      createdAt = existing?.createdAt ?: now
    )
    dao.upsertGift(sanitized)
    cloudWriters()?.syncDynamicGift(sanitized)

    if (existing != null && existing.coinPrice != sanitized.coinPrice) {
      val log = GiftPriceLogEntity(
        giftId = sanitized.id,
        giftName = sanitized.name,
        adminUserId = actor.id,
        adminName = actor.nickname,
        oldPrice = existing.coinPrice,
        newPrice = sanitized.coinPrice,
        reason = priceChangeReason.ifBlank { "Price updated" },
        timestamp = now
      )
      dao.insertPriceLog(log)
      cloudWriters()?.syncGiftPriceLog(log)
    }

    database.socialDao().insertAuditLog(
      AuditLogEntity(
        actorId = actor.id,
        actorName = actor.nickname,
        actorRole = actor.role.name,
        action = if (existing == null) "CREATE_GIFT" else "UPDATE_GIFT",
        targetType = "GIFT",
        targetId = sanitized.id,
        previousValue = existing?.let { "${it.name} (${it.coinPrice} 🪙, ${it.status})" } ?: "",
        newValue = "${sanitized.name} (${sanitized.coinPrice} 🪙, ${sanitized.status})",
        details = "Gift ${sanitized.name} updated by ${actor.nickname}",
        timestamp = now
      )
    )
    Result.success(sanitized)
  }

  suspend fun toggleGiftStatus(giftId: String, newStatus: String): Result<DynamicGiftEntity> =
    withContext(Dispatchers.IO) {
      val actor = requireGiftAdmin { it.canPublishOrDisable }.getOrElse { return@withContext Result.failure(it) }
      val gift = dao.getGiftById(giftId) ?: return@withContext Result.failure(IllegalArgumentException("Gift not found"))
      val available = newStatus == "PUBLISHED"
      val updated = gift.copy(
        status = newStatus,
        isAvailable = available,
        updatedBy = actor.nickname,
        updatedAt = System.currentTimeMillis()
      )
      dao.upsertGift(updated)
      cloudWriters()?.syncDynamicGift(updated)
      Result.success(updated)
    }

  suspend fun deleteGift(giftId: String): Result<Unit> = withContext(Dispatchers.IO) {
    val actor = requireGiftAdmin { it.canDeleteGift }.getOrElse { return@withContext Result.failure(it) }
    val existing = dao.getGiftById(giftId) ?: return@withContext Result.failure(IllegalArgumentException("Gift not found"))
    dao.deleteGift(giftId)
    cloudWriters()?.deleteDynamicGift(giftId)
    database.socialDao().insertAuditLog(
      AuditLogEntity(
        actorId = actor.id,
        actorName = actor.nickname,
        actorRole = actor.role.name,
        action = "DELETE_GIFT",
        targetType = "GIFT",
        targetId = giftId,
        details = "Deleted gift ${existing.name} (${existing.coinPrice} Coins)"
      )
    )
    Result.success(Unit)
  }

  suspend fun upsertCategory(category: GiftCategoryEntity): Result<GiftCategoryEntity> =
    withContext(Dispatchers.IO) {
      requireGiftAdmin { it.canManageCategories }.getOrElse { return@withContext Result.failure(it) }
      if (category.name.isBlank()) return@withContext Result.failure(IllegalArgumentException("Category name required"))
      val saved = category.copy(name = category.name.trim(), updatedAt = System.currentTimeMillis())
      dao.upsertCategory(saved)
      cloudWriters()?.syncGiftCategory(saved)
      Result.success(saved)
    }

  suspend fun deleteCategory(categoryId: String): Result<Unit> = withContext(Dispatchers.IO) {
    requireGiftAdmin { it.canManageCategories }.getOrElse { return@withContext Result.failure(it) }
    dao.deleteCategory(categoryId)
    cloudWriters()?.deleteGiftCategory(categoryId)
    Result.success(Unit)
  }

  suspend fun updateGlobalGiftSettings(settings: GiftSystemSettingsEntity): Result<GiftSystemSettingsEntity> =
    withContext(Dispatchers.IO) {
      val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      if (actor.role != UserRole.OFFICIAL && !getPermissionForActor(actor).canToggleLocations) {
        return@withContext Result.failure(IllegalStateException("Official permission required for global gift toggles"))
      }
      val updated = settings.copy(updatedBy = actor.nickname, updatedAt = System.currentTimeMillis())
      dao.upsertGiftSettings(updated)
      cloudWriters()?.syncGiftSettings(updated)
      Result.success(updated)
    }

  suspend fun updatePanelGiftPermission(permission: GiftPanelPermissionEntity): Result<GiftPanelPermissionEntity> =
    withContext(Dispatchers.IO) {
      val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      if (actor.role != UserRole.OFFICIAL) {
        return@withContext Result.failure(IllegalStateException("Only Official Owner can modify Gift Panel permissions"))
      }
      val updated = permission.copy(updatedBy = actor.nickname, updatedAt = System.currentTimeMillis())
      dao.upsertPanelPermission(updated)
      cloudWriters()?.syncGiftPanelPermission(updated)
      database.socialDao().insertAuditLog(
        AuditLogEntity(
          actorId = actor.id,
          actorName = actor.nickname,
          actorRole = actor.role.name,
          action = "UPDATE_GIFT_PANEL_PERMISSION",
          targetType = "PANEL",
          targetId = updated.panelType,
          details = "Updated gift permissions for ${updated.panelType}: create=${updated.canCreateGift}, price=${updated.canEditPrice}, freeGift=${updated.canSendFreeGifts}"
        )
      )
      Result.success(updated)
    }

  suspend fun adminDistributeFreeGift(
    targetLivoId: Long,
    giftId: String,
    quantity: Int,
    distributionType: String,
    reason: String
  ): Result<GiftDistributionEntity> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val perm = getPermissionForActor(actor)
    val allowed = if (distributionType == "EVENT_GIFT") perm.canSendEventGifts || perm.canSendFreeGifts else perm.canSendFreeGifts
    if (!allowed) {
      return@withContext Result.failure(IllegalStateException("Your panel lacks permission to distribute free/event gifts."))
    }
    val settings = dao.getGiftSettings() ?: GiftSystemSettingsEntity()
    if (!settings.isFreeGiftDistributionEnabled) {
      return@withContext Result.failure(IllegalStateException("Free gift distribution is currently disabled in Gift Settings."))
    }
    if (quantity <= 0) return@withContext Result.failure(IllegalArgumentException("Quantity must be >= 1"))

    val target = database.userDao().getUserByLivoId(targetLivoId)
      ?: return@withContext Result.failure(IllegalArgumentException("User not found for MILO ID $targetLivoId"))
    val gift = dao.getGiftById(giftId)
      ?: return@withContext Result.failure(IllegalArgumentException("Gift not found"))

    val totalValue = gift.coinPrice * quantity
    if (actor.role != UserRole.OFFICIAL && totalValue > perm.maxDailyFreeCoinsLimit) {
      return@withContext Result.failure(IllegalStateException("Exceeds panel daily free distribution limit (${perm.maxDailyFreeCoinsLimit} Coins)."))
    }

    val now = System.currentTimeMillis()
    val dist = GiftDistributionEntity(
      adminUserId = actor.id,
      adminName = actor.nickname,
      adminPanelType = perm.panelType,
      targetUserId = target.id,
      targetLivoId = target.livoId,
      targetUserName = target.nickname,
      giftId = gift.id,
      giftName = gift.name,
      quantity = quantity,
      unitCoinValue = gift.coinPrice,
      distributionType = distributionType,
      reason = reason.ifBlank { "Official Gift Reward" },
      status = "DELIVERED",
      timestamp = now
    )
    dao.insertDistribution(dist)

    // Deliver into recipient backpack/inventory & notify user
    val invItemId = "gift_pack_${gift.id}"
    database.socialDao().insertInventoryItem(
      UserInventoryEntity(
        userId = target.id,
        itemId = invItemId,
        itemName = "${gift.iconEmoji} ${gift.name} x$quantity",
        itemType = "GIFT_VOUCHER",
        isEquipped = false,
        acquiredAt = now
      )
    )

    val notif = NotificationEntity(
      userId = target.id,
      title = "🎁 Official Gift Received!",
      content = "${actor.nickname} sent you ${quantity}x ${gift.name} (${gift.iconEmoji}) • Reason: ${dist.reason}",
      type = "GIFT",
      timestamp = now
    )
    database.socialDao().insertNotification(notif)

    cloudWriters()?.syncGiftDistribution(dist)
    cloudWriters()?.syncPendingAdminGiftGrant(dist)
    cloudWriters()?.syncNotification(notif)

    database.socialDao().insertAuditLog(
      AuditLogEntity(
        actorId = actor.id,
        actorName = actor.nickname,
        actorRole = actor.role.name,
        action = "ADMIN_FREE_GIFT_DISTRIBUTION",
        targetType = "USER",
        targetId = target.id,
        details = "Granted ${quantity}x ${gift.name} (${totalValue} Coins value) to ${target.nickname} (ID ${target.livoId}) • $distributionType"
      )
    )
    Result.success(dist)
  }

  fun isLocationAllowed(gift: DynamicGiftEntity, location: GiftLocation, settings: GiftSystemSettingsEntity): Boolean {
    if (!settings.isGiftSendingEnabled) return false
    if (gift.status != "PUBLISHED" || !gift.isAvailable) return false
    return when (location) {
      GiftLocation.ROOM -> settings.globalRoomGiftEnabled && gift.allowSendingInRooms
      GiftLocation.PRIVATE_CHAT -> settings.globalChatGiftEnabled && gift.allowSendingInChat
      GiftLocation.PROFILE -> settings.globalProfileGiftEnabled && gift.allowSendingInProfile
      GiftLocation.MOMENTS -> settings.globalMomentsGiftEnabled && gift.allowSendingInMoments
      GiftLocation.LIVE_STREAM -> settings.globalLiveGiftEnabled && gift.allowSendingInLive
    }
  }
}
