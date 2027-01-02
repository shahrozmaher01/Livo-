package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.*
import kotlinx.coroutines.flow.Flow

@Dao
interface RoleBasedAssetDao {
  // 1. role_permissions
  @Query("SELECT * FROM role_permissions ORDER BY roleKey ASC")
  fun observeAllRolePermissions(): Flow<List<RolePermissionConfigEntity>>

  @Query("SELECT * FROM role_permissions")
  suspend fun getAllRolePermissions(): List<RolePermissionConfigEntity>

  @Query("SELECT * FROM role_permissions WHERE roleKey = :roleKey LIMIT 1")
  fun observeRolePermission(roleKey: String): Flow<RolePermissionConfigEntity?>

  @Query("SELECT * FROM role_permissions WHERE roleKey = :roleKey LIMIT 1")
  suspend fun getRolePermission(roleKey: String): RolePermissionConfigEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertRolePermission(config: RolePermissionConfigEntity)

  // 2. role_assignments
  @Query("SELECT * FROM role_assignments ORDER BY assignedAt DESC")
  fun observeAllRoleAssignments(): Flow<List<RoleAssignmentRecordEntity>>

  @Query("SELECT * FROM role_assignments WHERE roleKey = :roleKey AND status = 'ACTIVE' ORDER BY assignedAt DESC")
  fun observeActiveAssignmentsForRole(roleKey: String): Flow<List<RoleAssignmentRecordEntity>>

  @Query("SELECT * FROM role_assignments WHERE userId = :userId ORDER BY assignedAt DESC")
  fun observeAssignmentsForUser(userId: String): Flow<List<RoleAssignmentRecordEntity>>

  @Query("SELECT * FROM role_assignments WHERE userId = :userId AND roleKey = :roleKey AND status = 'ACTIVE' LIMIT 1")
  suspend fun getActiveAssignment(userId: String, roleKey: String): RoleAssignmentRecordEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertRoleAssignment(record: RoleAssignmentRecordEntity)

  // 3. role_assets
  @Query("SELECT * FROM role_assets ORDER BY updatedAt DESC")
  fun observeAllRoleAssets(): Flow<List<RoleAssetEntity>>

  @Query("SELECT * FROM role_assets WHERE (',' || targetRole || ',') LIKE '%,' || :targetRole || ',%' ORDER BY updatedAt DESC")
  fun observeRoleAssets(targetRole: String): Flow<List<RoleAssetEntity>>

  @Query("SELECT * FROM role_assets WHERE (',' || targetRole || ',') LIKE '%,' || :targetRole || ',%' AND assetType = :assetType ORDER BY updatedAt DESC")
  fun observeRoleAssetsByType(targetRole: String, assetType: String): Flow<List<RoleAssetEntity>>

  @Query("SELECT * FROM role_assets WHERE (',' || targetRole || ',') LIKE '%,STORE,%' AND status = 'PUBLISHED' AND isEnabled = 1 ORDER BY updatedAt DESC")
  fun observePublishedStoreRoleAssets(): Flow<List<RoleAssetEntity>>

  @Query("SELECT * FROM role_assets WHERE (',' || targetRole || ',') LIKE '%,' || :targetRole || ',%' AND status = 'PUBLISHED' AND isEnabled = 1 ORDER BY updatedAt DESC")
  fun observePublishedRoleAssets(targetRole: String): Flow<List<RoleAssetEntity>>

  @Query("SELECT * FROM role_assets WHERE assetId = :assetId LIMIT 1")
  suspend fun getRoleAssetById(assetId: String): RoleAssetEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertRoleAsset(asset: RoleAssetEntity)

  @Query("DELETE FROM role_assets WHERE assetId = :assetId")
  suspend fun deleteRoleAsset(assetId: String)

  // 4. assistant_official_accounts
  @Query("SELECT * FROM assistant_official_accounts ORDER BY assignedAt DESC")
  fun observeAllAssistantOfficials(): Flow<List<AssistantOfficialAccountEntity>>

  @Query("SELECT * FROM assistant_official_accounts WHERE status = 'ACTIVE' ORDER BY assignedAt DESC")
  fun observeActiveAssistantOfficials(): Flow<List<AssistantOfficialAccountEntity>>

  @Query("SELECT * FROM assistant_official_accounts WHERE userId = :userId LIMIT 1")
  fun observeAssistantOfficialAccount(userId: String): Flow<AssistantOfficialAccountEntity?>

  @Query("SELECT * FROM assistant_official_accounts WHERE userId = :userId LIMIT 1")
  suspend fun getAssistantOfficialAccount(userId: String): AssistantOfficialAccountEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAssistantOfficialAccount(account: AssistantOfficialAccountEntity)

  @Query("DELETE FROM assistant_official_accounts WHERE userId = :userId")
  suspend fun deleteAssistantOfficialAccount(userId: String)

  // 5. asset_inventory
  @Query("SELECT * FROM asset_inventory WHERE userId = :userId ORDER BY acquiredAt DESC")
  fun observeInventoryForUser(userId: String): Flow<List<RoleAssetInventoryEntity>>

  @Query("SELECT * FROM asset_inventory WHERE (',' || targetRole || ',') LIKE '%,' || :targetRole || ',%' ORDER BY acquiredAt DESC")
  fun observeInventoryForRole(targetRole: String): Flow<List<RoleAssetInventoryEntity>>

  @Query("SELECT * FROM asset_inventory WHERE inventoryId = :inventoryId LIMIT 1")
  suspend fun getInventoryItem(inventoryId: String): RoleAssetInventoryEntity?

  @Query("SELECT * FROM asset_inventory WHERE userId = :userId AND assetType = :assetType")
  suspend fun getInventoryItemsByType(userId: String, assetType: String): List<RoleAssetInventoryEntity>

  @Query("UPDATE asset_inventory SET isEquipped = 0 WHERE userId = :userId AND assetType = :assetType")
  suspend fun unequipInventoryType(userId: String, assetType: String)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertInventoryItem(item: RoleAssetInventoryEntity)

  @Query("DELETE FROM asset_inventory WHERE inventoryId = :inventoryId")
  suspend fun deleteInventoryItem(inventoryId: String)

  @Query("SELECT * FROM asset_inventory WHERE assetId = :assetId")
  suspend fun getInventoryItemsByAssetId(assetId: String): List<RoleAssetInventoryEntity>

  @Query("DELETE FROM asset_inventory WHERE assetId = :assetId")
  suspend fun deleteInventoryByAssetId(assetId: String)

  // 6. asset_delivery_history
  @Query("SELECT * FROM asset_delivery_history ORDER BY deliveredAt DESC LIMIT 200")
  fun observeAllDeliveryHistory(): Flow<List<AssetDeliveryRecordEntity>>

  @Query("SELECT * FROM asset_delivery_history WHERE (',' || targetRole || ',') LIKE '%,' || :targetRole || ',%' ORDER BY deliveredAt DESC LIMIT 200")
  fun observeDeliveryHistoryForRole(targetRole: String): Flow<List<AssetDeliveryRecordEntity>>

  @Query("SELECT * FROM asset_delivery_history WHERE senderUserId = :senderUid ORDER BY deliveredAt DESC LIMIT 200")
  fun observeDeliveryHistoryBySender(senderUid: String): Flow<List<AssetDeliveryRecordEntity>>

  @Query("SELECT * FROM asset_delivery_history WHERE recipientUserId = :recipientUid ORDER BY deliveredAt DESC LIMIT 100")
  fun observeDeliveryHistoryForRecipient(recipientUid: String): Flow<List<AssetDeliveryRecordEntity>>

  @Query("SELECT COUNT(*) FROM asset_delivery_history WHERE senderUserId = :senderUid AND deliveredAt >= :sinceMillis")
  suspend fun countDeliveriesSince(senderUid: String, sinceMillis: Long): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertDeliveryRecord(record: AssetDeliveryRecordEntity)

  // 7. asset_drafts
  @Query("SELECT * FROM asset_drafts ORDER BY updatedAt DESC")
  fun observeAllDrafts(): Flow<List<AssetDraftEntity>>

  @Query("SELECT * FROM asset_drafts WHERE (',' || targetRole || ',') LIKE '%,' || :targetRole || ',%' ORDER BY updatedAt DESC")
  fun observeDraftsForRole(targetRole: String): Flow<List<AssetDraftEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertDraft(draft: AssetDraftEntity)

  @Query("DELETE FROM asset_drafts WHERE draftId = :draftId")
  suspend fun deleteDraft(draftId: String)

  // 8. asset_categories
  @Query("SELECT * FROM asset_categories WHERE isEnabled = 1 ORDER BY sortOrder ASC")
  fun observeAssetCategories(): Flow<List<RoleAssetCategoryEntity>>

  @Query("SELECT * FROM asset_categories")
  suspend fun getAllAssetCategories(): List<RoleAssetCategoryEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCategory(category: RoleAssetCategoryEntity)

  // 9. role_activity_logs
  @Query("SELECT * FROM role_activity_logs ORDER BY timestamp DESC LIMIT 200")
  fun observeAllRoleActivityLogs(): Flow<List<RoleActivityLogEntity>>

  @Query("SELECT * FROM role_activity_logs WHERE (',' || targetRole || ',') LIKE '%,' || :targetRole || ',%' OR actorRole = :targetRole ORDER BY timestamp DESC LIMIT 150")
  fun observeRoleActivityLogsForRole(targetRole: String): Flow<List<RoleActivityLogEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertRoleActivityLog(log: RoleActivityLogEntity)
}
