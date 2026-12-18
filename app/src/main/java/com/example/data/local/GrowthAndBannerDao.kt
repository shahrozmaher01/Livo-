package com.example.data.local

import androidx.room.*
import com.example.data.model.*
import kotlinx.coroutines.flow.Flow

@Dao
interface GrowthAndBannerDao {

  // ============================================================================
  // VIP Membership DAO
  // ============================================================================
  @Query("SELECT * FROM vip_levels ORDER BY level ASC")
  fun observeVipLevels(): Flow<List<VipLevelConfigEntity>>

  @Query("SELECT * FROM vip_levels ORDER BY level ASC")
  suspend fun getVipLevels(): List<VipLevelConfigEntity>

  @Query("SELECT * FROM vip_levels WHERE level = :level LIMIT 1")
  suspend fun getVipLevel(level: Int): VipLevelConfigEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertVipLevels(levels: List<VipLevelConfigEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertVipLevel(level: VipLevelConfigEntity)

  @Query("SELECT * FROM vip_packages WHERE isEnabled = 1 ORDER BY vipLevel ASC, durationDays ASC")
  fun observeVipPackages(): Flow<List<VipPackageEntity>>

  @Query("SELECT * FROM vip_packages ORDER BY vipLevel ASC, durationDays ASC")
  suspend fun getAllVipPackages(): List<VipPackageEntity>

  @Query("SELECT * FROM vip_packages ORDER BY vipLevel ASC, durationDays ASC")
  fun observeAllVipPackagesAdmin(): Flow<List<VipPackageEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertVipPackages(packages: List<VipPackageEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertVipPackage(pkg: VipPackageEntity)

  @Query("SELECT * FROM vip_benefits ORDER BY vipLevel ASC, sortOrder ASC")
  fun observeVipBenefits(): Flow<List<VipBenefitEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertVipBenefits(benefits: List<VipBenefitEntity>)

  @Query("SELECT * FROM user_vip_memberships WHERE userId = :userId LIMIT 1")
  fun observeUserVip(userId: String): Flow<UserVipMembershipEntity?>

  @Query("SELECT * FROM user_vip_memberships WHERE userId = :userId LIMIT 1")
  suspend fun getUserVip(userId: String): UserVipMembershipEntity?

  @Query("SELECT * FROM user_vip_memberships ORDER BY vipLevel DESC, updatedAt DESC")
  fun observeAllUserVips(): Flow<List<UserVipMembershipEntity>>

  @Query("SELECT * FROM user_vip_memberships WHERE status = 'ACTIVE'")
  suspend fun getActiveUserVips(): List<UserVipMembershipEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertUserVip(membership: UserVipMembershipEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertVipTransaction(tx: VipTransactionEntity)

  @Query("SELECT * FROM vip_transactions WHERE userId = :userId ORDER BY timestamp DESC")
  fun observeVipTransactionsForUser(userId: String): Flow<List<VipTransactionEntity>>

  @Query("SELECT * FROM vip_transactions ORDER BY timestamp DESC LIMIT 200")
  fun observeAllVipTransactions(): Flow<List<VipTransactionEntity>>

  @Query("SELECT * FROM vip_inventory WHERE userId = :userId ORDER BY vipLevel DESC, unlockedAt DESC")
  fun observeVipInventory(userId: String): Flow<List<VipInventoryEntity>>

  @Query("SELECT * FROM vip_inventory WHERE userId = :userId")
  suspend fun getVipInventory(userId: String): List<VipInventoryEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertVipInventoryItem(item: VipInventoryEntity)

  @Query("UPDATE vip_inventory SET isEquipped = 0 WHERE userId = :userId AND itemCategory = :category")
  suspend fun unequipVipCategory(userId: String, category: String)

  @Query("UPDATE vip_inventory SET isEquipped = 1 WHERE userId = :userId AND itemId = :itemId")
  suspend fun equipVipItem(userId: String, itemId: String)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertVipNotification(notification: VipNotificationEntity)

  @Query("SELECT * FROM vip_notifications WHERE userId = :userId ORDER BY timestamp DESC LIMIT 50")
  fun observeVipNotifications(userId: String): Flow<List<VipNotificationEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertVipAdminLog(log: VipAdminLogEntity)

  @Query("SELECT * FROM vip_admin_logs ORDER BY timestamp DESC LIMIT 200")
  fun observeVipAdminLogs(): Flow<List<VipAdminLogEntity>>

  // ============================================================================
  // CP (Charm Power) Level DAO
  // ============================================================================
  @Query("SELECT * FROM cp_profiles WHERE userId = :userId LIMIT 1")
  fun observeCpProfile(userId: String): Flow<CpProfileEntity?>

  @Query("SELECT * FROM cp_profiles WHERE userId = :userId LIMIT 1")
  suspend fun getCpProfile(userId: String): CpProfileEntity?

  @Query("SELECT * FROM cp_profiles ORDER BY totalCpPoints DESC")
  fun observeAllCpProfiles(): Flow<List<CpProfileEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCpProfile(profile: CpProfileEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertCpHistory(entry: CpHistoryEntity)

  @Query("SELECT * FROM cp_history WHERE receiverUserId = :userId ORDER BY timestamp DESC LIMIT 150")
  fun observeCpHistoryForUser(userId: String): Flow<List<CpHistoryEntity>>

  @Query("SELECT * FROM cp_history WHERE timestamp >= :sinceMillis ORDER BY timestamp DESC")
  fun observeCpHistorySince(sinceMillis: Long): Flow<List<CpHistoryEntity>>

  @Query("SELECT * FROM cp_history WHERE giftTransactionId = :txId LIMIT 1")
  suspend fun getCpHistoryByGiftTx(txId: String): CpHistoryEntity?

  @Query("SELECT * FROM cp_level_configs ORDER BY level ASC")
  fun observeCpLevelConfigs(): Flow<List<CpLevelConfigEntity>>

  @Query("SELECT * FROM cp_level_configs ORDER BY level ASC")
  suspend fun getCpLevelConfigs(): List<CpLevelConfigEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertCpLevelConfigs(configs: List<CpLevelConfigEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCpLevelConfig(config: CpLevelConfigEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertCpAdminLog(log: CpAdminLogEntity)

  @Query("SELECT * FROM cp_admin_logs ORDER BY timestamp DESC LIMIT 200")
  fun observeCpAdminLogs(): Flow<List<CpAdminLogEntity>>

  @Query("SELECT * FROM cp_system_config WHERE id = 'current' LIMIT 1")
  fun observeCpSystemConfig(): Flow<CpSystemConfigEntity?>

  @Query("SELECT * FROM cp_system_config WHERE id = 'current' LIMIT 1")
  suspend fun getCpSystemConfig(): CpSystemConfigEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCpSystemConfig(config: CpSystemConfigEntity)

  @Query("SELECT * FROM cp_level_designs ORDER BY level ASC")
  fun observeAllCpLevelDesigns(): Flow<List<CpLevelDesignEntity>>

  @Query("SELECT * FROM cp_level_designs WHERE level = :level LIMIT 1")
  fun observeCpLevelDesign(level: Int): Flow<CpLevelDesignEntity?>

  @Query("SELECT * FROM cp_level_designs WHERE level = :level LIMIT 1")
  suspend fun getCpLevelDesign(level: Int): CpLevelDesignEntity?

  @Query("SELECT * FROM cp_level_designs ORDER BY level ASC")
  suspend fun getAllCpLevelDesigns(): List<CpLevelDesignEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCpLevelDesign(design: CpLevelDesignEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertCpLevelDesigns(designs: List<CpLevelDesignEntity>)

  @Query("SELECT * FROM cp_hearts ORDER BY updatedAt DESC")
  fun observeAllCpHearts(): Flow<List<CpHeartEntity>>

  @Query("SELECT * FROM cp_hearts WHERE heartId = :heartId LIMIT 1")
  suspend fun getCpHeartById(heartId: String): CpHeartEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCpHeart(heart: CpHeartEntity)

  @Query("DELETE FROM cp_hearts WHERE heartId = :heartId")
  suspend fun deleteCpHeart(heartId: String)

  @Query("SELECT * FROM cp_card_designs ORDER BY updatedAt DESC")
  fun observeAllCpCardDesigns(): Flow<List<CpCardDesignEntity>>

  @Query("SELECT * FROM cp_card_designs WHERE designId = :designId LIMIT 1")
  suspend fun getCpCardDesign(designId: String): CpCardDesignEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCpCardDesign(design: CpCardDesignEntity)

  @Query("DELETE FROM cp_card_designs WHERE designId = :designId")
  suspend fun deleteCpCardDesign(designId: String)

  // ============================================================================
  // Dynamic Home Banners & Permissions DAO
  // ============================================================================
  @Query("SELECT * FROM home_banners ORDER BY priorityOrder ASC, updatedAt DESC")
  fun observeAllBanners(): Flow<List<HomeBannerEntity>>

  @Query("SELECT * FROM home_banners ORDER BY priorityOrder ASC, updatedAt DESC")
  suspend fun getAllBanners(): List<HomeBannerEntity>

  @Query("SELECT * FROM home_banners WHERE id = :bannerId LIMIT 1")
  suspend fun getBannerById(bannerId: String): HomeBannerEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertBanner(banner: HomeBannerEntity)

  @Query("DELETE FROM home_banners WHERE id = :bannerId")
  suspend fun deleteBanner(bannerId: String)

  @Query("UPDATE home_banners SET impressionCount = impressionCount + 1 WHERE id = :bannerId")
  suspend fun incrementBannerImpression(bannerId: String)

  @Query("UPDATE home_banners SET clickCount = clickCount + 1 WHERE id = :bannerId")
  suspend fun incrementBannerClick(bannerId: String)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertBannerAnalytics(entry: BannerAnalyticsEntity)

  @Query("SELECT * FROM banner_permissions WHERE userId = :userId LIMIT 1")
  fun observeBannerPermission(userId: String): Flow<BannerPermissionEntity?>

  @Query("SELECT * FROM banner_permissions WHERE userId = :userId LIMIT 1")
  suspend fun getBannerPermission(userId: String): BannerPermissionEntity?

  @Query("SELECT * FROM banner_permissions ORDER BY updatedAt DESC")
  fun observeAllBannerPermissions(): Flow<List<BannerPermissionEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertBannerPermission(permission: BannerPermissionEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertBannerAuditLog(log: BannerAuditLogEntity)

  @Query("SELECT * FROM banner_audit_logs ORDER BY timestamp DESC LIMIT 200")
  fun observeBannerAuditLogs(): Flow<List<BannerAuditLogEntity>>
}
