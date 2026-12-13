package com.example.data.repository

import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.remote.cloud.LivoCloudWriters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

class BannerEngine(
  private val database: LivoDatabase,
  private val getCurrentUser: () -> UserEntity?,
  private val cloudWriters: () -> LivoCloudWriters? = { null }
) {
  private val dao = database.growthAndBannerDao()

  suspend fun ensureInitialBannerSeeded() = withContext(Dispatchers.IO) {
    if (dao.getAllBanners().isEmpty()) {
      val now = System.currentTimeMillis()
      val yearLater = now + 365L * 86_400_000L
      dao.upsertBanner(
        HomeBannerEntity(
          id = "banner_livo_vip_royalty",
          title = "Livo VIP Royalty 1–7",
          subtitle = "Unlock Crown Frames, Entrance Effects & Priority Perks",
          badgeText = "VIP CENTER",
          imageUrl = "",
          primaryColorHex = 0xFF4C1D95L,
          secondaryColorHex = 0xFFDB2777L,
          actionType = "INTERNAL_PAGE",
          targetValue = "vip_center",
          priorityOrder = 1,
          isEnabled = true,
          startTime = now - 60_000L,
          endTime = yearLater,
          createdByName = "Official"
        )
      )
      dao.upsertBanner(
        HomeBannerEntity(
          id = "banner_cp_leaderboard",
          title = "Charm Power Lv.1–10",
          subtitle = "Send & receive gifts in live rooms to climb CP Rankings",
          badgeText = "CP STAR",
          imageUrl = "",
          primaryColorHex = 0xFF0F172AL,
          secondaryColorHex = 0xFF0891B2L,
          actionType = "INTERNAL_PAGE",
          targetValue = "rankings",
          priorityOrder = 2,
          isEnabled = true,
          startTime = now - 60_000L,
          endTime = yearLater,
          createdByName = "Official"
        )
      )
    }
  }

  suspend fun syncAllBannersToCloud() = withContext(Dispatchers.IO) {
    pruneExpiredBanners()
    val writers = cloudWriters() ?: return@withContext
    dao.getAllBanners().forEach { banner ->
      writers.saveBanner(banner)
    }
  }

  /**
   * Permanently deletes banners whose explicit scheduled endTime has elapsed (Fix #2).
   * Called on Home refresh and banner sync so expired promotions never linger in local DB or Firestore.
   */
  suspend fun pruneExpiredBanners(now: Long = System.currentTimeMillis()): Int = withContext(Dispatchers.IO) {
    val all = dao.getAllBanners()
    val expired = all.filter { b -> b.endTime in 1L until now }
    if (expired.isEmpty()) return@withContext 0
    val writers = cloudWriters()
    expired.forEach { b ->
      dao.deleteBanner(b.id)
      writers?.deleteBanner(b.id)
    }
    expired.size
  }

  fun observeAllBanners(): Flow<List<HomeBannerEntity>> = dao.observeAllBanners()

  fun observeVisibleBanners(): Flow<List<HomeBannerEntity>> =
    dao.observeAllBanners().map { banners ->
      val now = System.currentTimeMillis()
      banners.filter { b ->
        b.isEnabled &&
          b.startTime <= now &&
          (b.endTime <= 0L || b.endTime >= now)
      }.sortedBy { it.priorityOrder }
    }

  fun observeBannerAuditLogs(): Flow<List<BannerAuditLogEntity>> = dao.observeBannerAuditLogs()
  fun observeAllBannerPermissions(): Flow<List<BannerPermissionEntity>> = dao.observeAllBannerPermissions()

  fun observeCanManageBanners(userId: String): Flow<Boolean> =
    combine(
      database.userDao().observeUserById(userId),
      dao.observeBannerPermission(userId)
    ) { user, perm ->
      if (user == null) false
      else if (user.role == UserRole.OFFICIAL) true
      else user.role == UserRole.MANAGER && perm?.canManageBanners == true
    }

  suspend fun canManageBanners(user: UserEntity?): Boolean = withContext(Dispatchers.IO) {
    if (user == null) return@withContext false
    if (user.role == UserRole.OFFICIAL) return@withContext true
    if (user.role != UserRole.MANAGER) return@withContext false
    dao.getBannerPermission(user.id)?.canManageBanners == true
  }

  suspend fun saveBanner(
    existingId: String?,
    title: String,
    subtitle: String,
    badgeText: String,
    imageUrl: String,
    primaryColorHex: Long,
    secondaryColorHex: Long,
    actionType: String,
    targetValue: String,
    priorityOrder: Int,
    durationDays: Int,
    isEnabled: Boolean
  ): Result<HomeBannerEntity> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (!canManageBanners(actor)) {
      return@withContext Result.failure(IllegalStateException("Permission denied. Ask Official for Banner Management access."))
    }
    if (title.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("Banner title is required"))
    }

    val now = System.currentTimeMillis()
    val existing = existingId?.let { dao.getBannerById(it) }
    val endMillis = if (durationDays <= 0) Long.MAX_VALUE else now + (durationDays.toLong() * 86_400_000L)

    val banner = HomeBannerEntity(
      id = existing?.id ?: "banner_${UUID.randomUUID().toString().take(10)}",
      title = title.trim(),
      subtitle = subtitle.trim(),
      badgeText = badgeText.trim().ifBlank { "FEATURED" },
      imageUrl = imageUrl.trim(),
      primaryColorHex = primaryColorHex,
      secondaryColorHex = secondaryColorHex,
      actionType = actionType.ifBlank { "DETAILS" },
      targetValue = targetValue.trim(),
      priorityOrder = priorityOrder.coerceAtLeast(1),
      isEnabled = isEnabled,
      startTime = existing?.startTime ?: now,
      endTime = endMillis,
      clickCount = existing?.clickCount ?: 0L,
      impressionCount = existing?.impressionCount ?: 0L,
      createdByUserId = existing?.createdByUserId?.ifBlank { actor.id } ?: actor.id,
      createdByName = existing?.createdByName?.ifBlank { actor.nickname } ?: actor.nickname,
      createdAt = existing?.createdAt ?: now,
      updatedAt = now
    )
    dao.upsertBanner(banner)
    dao.insertBannerAuditLog(
      BannerAuditLogEntity(
        actorUserId = actor.id,
        actorName = actor.nickname,
        actorRole = actor.role.name,
        action = if (existing == null) "CREATE_BANNER" else "UPDATE_BANNER",
        bannerId = banner.id,
        details = "${banner.title} (${banner.actionType} -> ${banner.targetValue.ifBlank { "N/A" }}, priority ${banner.priorityOrder})"
      )
    )
    cloudWriters()?.saveBanner(banner)
    Result.success(banner)
  }

  suspend fun toggleBanner(bannerId: String, enabled: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (!canManageBanners(actor)) return@withContext Result.failure(IllegalStateException("Permission denied"))
    val banner = dao.getBannerById(bannerId) ?: return@withContext Result.failure(IllegalArgumentException("Banner not found"))
    val updatedBanner = banner.copy(isEnabled = enabled, updatedAt = System.currentTimeMillis())
    dao.upsertBanner(updatedBanner)
    dao.insertBannerAuditLog(
      BannerAuditLogEntity(
        actorUserId = actor.id,
        actorName = actor.nickname,
        actorRole = actor.role.name,
        action = "TOGGLE_BANNER",
        bannerId = bannerId,
        details = "Set '${banner.title}' enabled=$enabled"
      )
    )
    cloudWriters()?.saveBanner(updatedBanner)
    Result.success(Unit)
  }

  suspend fun deleteBanner(bannerId: String): Result<Unit> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (!canManageBanners(actor)) return@withContext Result.failure(IllegalStateException("Permission denied"))
    val banner = dao.getBannerById(bannerId) ?: return@withContext Result.failure(IllegalArgumentException("Banner not found"))
    dao.deleteBanner(bannerId)
    dao.insertBannerAuditLog(
      BannerAuditLogEntity(
        actorUserId = actor.id,
        actorName = actor.nickname,
        actorRole = actor.role.name,
        action = "DELETE_BANNER",
        bannerId = bannerId,
        details = "Deleted banner '${banner.title}'"
      )
    )
    cloudWriters()?.deleteBanner(bannerId)
    Result.success(Unit)
  }

  suspend fun moveBannerPriority(bannerId: String, delta: Int): Result<Unit> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (!canManageBanners(actor)) return@withContext Result.failure(IllegalStateException("Permission denied"))
    val banner = dao.getBannerById(bannerId) ?: return@withContext Result.failure(IllegalArgumentException("Banner not found"))
    val updatedPriority = (banner.priorityOrder + delta).coerceAtLeast(1)
    val updatedBanner = banner.copy(priorityOrder = updatedPriority, updatedAt = System.currentTimeMillis())
    dao.upsertBanner(updatedBanner)
    dao.insertBannerAuditLog(
      BannerAuditLogEntity(
        actorUserId = actor.id,
        actorName = actor.nickname,
        actorRole = actor.role.name,
        action = "REORDER",
        bannerId = bannerId,
        details = "Updated priority of '${banner.title}' to $updatedPriority"
      )
    )
    cloudWriters()?.saveBanner(updatedBanner)
    Result.success(Unit)
  }

  suspend fun setManagerBannerPermission(managerLivoId: Long, canManage: Boolean): Result<BannerPermissionEntity> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (actor.role != UserRole.OFFICIAL) {
      return@withContext Result.failure(IllegalStateException("Only Official can assign or revoke Manager banner permissions"))
    }
    val manager = database.userDao().getUserByLivoId(managerLivoId)
      ?: return@withContext Result.failure(IllegalArgumentException("No user found with Livo ID $managerLivoId"))
    if (manager.role != UserRole.MANAGER && manager.role != UserRole.OFFICIAL) {
      return@withContext Result.failure(IllegalArgumentException("User ${manager.nickname} must hold Manager role first"))
    }
    val perm = BannerPermissionEntity(
      userId = manager.id,
      userLivoId = manager.livoId,
      userName = manager.nickname,
      canManageBanners = canManage,
      grantedByUserId = actor.id,
      grantedByName = actor.nickname,
      updatedAt = System.currentTimeMillis()
    )
    dao.upsertBannerPermission(perm)
    dao.insertBannerAuditLog(
      BannerAuditLogEntity(
        actorUserId = actor.id,
        actorName = actor.nickname,
        actorRole = actor.role.name,
        action = if (canManage) "GRANT_PERMISSION" else "REVOKE_PERMISSION",
        targetUserId = manager.id,
        details = "${if (canManage) "Granted" else "Revoked"} Banner Management permission for ${manager.nickname} (${manager.livoId})"
      )
    )
    cloudWriters()?.syncBannerPermission(perm)
    Result.success(perm)
  }

  suspend fun recordImpression(bannerId: String) = withContext(Dispatchers.IO) {
    val userId = getCurrentUser()?.id ?: "anon"
    dao.incrementBannerImpression(bannerId)
    dao.insertBannerAnalytics(BannerAnalyticsEntity(bannerId = bannerId, userId = userId, eventType = "IMPRESSION"))
    cloudWriters()?.incrementBannerStat(bannerId, impressionDelta = 1L)
  }

  suspend fun recordClick(bannerId: String) = withContext(Dispatchers.IO) {
    val userId = getCurrentUser()?.id ?: "anon"
    dao.incrementBannerClick(bannerId)
    dao.insertBannerAnalytics(BannerAnalyticsEntity(bannerId = bannerId, userId = userId, eventType = "CLICK"))
    cloudWriters()?.incrementBannerStat(bannerId, clickDelta = 1L)
  }
}
