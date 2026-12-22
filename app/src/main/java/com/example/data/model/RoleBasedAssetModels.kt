package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

// ============================================================================
// Role-Based Asset Studio & Assistant Official Panel Models
// Matches real Firestore collections:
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

enum class RoleAssetTarget(
  val key: String,
  val displayName: String,
  val shortLabel: String,
  val accentColorHex: Long,
  val description: String
) {
  ASSISTANT_OFFICIAL(
    key = "ASSISTANT_OFFICIAL",
    displayName = "Assistant Official",
    shortLabel = "Assistant",
    accentColorHex = 0xFFA855F7L,
    description = "Exclusive to active Assistant Official accounts only."
  ),
  MANAGER(
    key = "MANAGER",
    displayName = "Manager",
    shortLabel = "Manager",
    accentColorHex = 0xFF38BDF8L,
    description = "Exclusive to Manager role accounts only."
  ),
  SUPER_ADMIN(
    key = "SUPER_ADMIN",
    displayName = "Super Admin",
    shortLabel = "Super Admin",
    accentColorHex = 0xFFF59E0BL,
    description = "Exclusive to Super Admin role accounts only."
  ),
  BD(
    key = "BD",
    displayName = "BD",
    shortLabel = "BD",
    accentColorHex = 0xFF10B981L,
    description = "Exclusive to BD / BD Leader role accounts only."
  ),
  STORE(
    key = "STORE",
    displayName = "Store",
    shortLabel = "Store",
    accentColorHex = 0xFFEC4899L,
    description = "Public Store catalog — separate from administrative roles."
  );

  companion object {
    val validKeys: Set<String> = entries.map { it.key }.toSet()

    fun fromKey(raw: String?): RoleAssetTarget =
      entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: STORE

    fun parseTargetRoles(raw: String?): List<RoleAssetTarget> {
      if (raw.isNullOrBlank()) return emptyList()
      val requested = raw.split(',')
        .map { it.trim().uppercase() }
        .filter { it in validKeys }
        .toSet()
      return entries.filter { it.key in requested }
    }

    fun parseTargetRoleKeys(raw: String?): List<String> =
      parseTargetRoles(raw).map { it.key }

    fun encodeTargetRoles(roles: Collection<RoleAssetTarget>): String {
      if (roles.isEmpty()) return ""
      val requested = roles.toSet()
      return entries.filter { it in requested }.joinToString(",") { it.key }
    }

    fun encodeTargetRoleKeys(keys: Collection<String>): String {
      val requested = keys.map { it.trim().uppercase() }.filter { it in validKeys }.toSet()
      return entries.filter { it.key in requested }.joinToString(",") { it.key }
    }

    fun containsRole(targetRolesRaw: String?, role: RoleAssetTarget): Boolean =
      parseTargetRoles(targetRolesRaw).contains(role)

    fun containsRoleKey(targetRolesRaw: String?, roleKey: String): Boolean =
      parseTargetRoleKeys(targetRolesRaw).contains(roleKey.trim().uppercase())

    fun intersectsRoles(targetRolesRaw: String?, selectedRoles: Collection<RoleAssetTarget>): Boolean {
      if (selectedRoles.isEmpty()) return false
      val assetRoles = parseTargetRoles(targetRolesRaw)
      return assetRoles.any { it in selectedRoles }
    }

    fun matchesUserRole(targetRoleKey: String, userRole: UserRole): Boolean {
      val targets = parseTargetRoles(targetRoleKey)
      if (targets.isEmpty()) return false
      return targets.any { target ->
        when (target) {
          STORE -> true // Public Store items are eligible for any user
          ASSISTANT_OFFICIAL -> userRole == UserRole.ASSISTANT_OFFICIAL
          MANAGER -> userRole == UserRole.MANAGER
          SUPER_ADMIN -> userRole == UserRole.SUPER_ADMIN
          BD -> userRole == UserRole.BD || userRole == UserRole.BD_LEADER
        }
      }
    }

    fun matchesSenderRole(targetRolesRaw: String?, senderRole: UserRole): Boolean {
      val senderKey = roleKeyForUserRole(senderRole)
      return containsRoleKey(targetRolesRaw, senderKey)
    }

    fun formatDisplayNames(raw: String?): String {
      val parsed = parseTargetRoles(raw)
      return if (parsed.isEmpty()) STORE.displayName else parsed.joinToString(", ") { it.displayName }
    }

    fun formatShortLabels(raw: String?): String {
      val parsed = parseTargetRoles(raw)
      return if (parsed.isEmpty()) STORE.shortLabel else parsed.joinToString(", ") { it.shortLabel }
    }

    fun roleKeyForUserRole(userRole: UserRole): String = when (userRole) {
      UserRole.OFFICIAL -> "OFFICIAL"
      UserRole.ASSISTANT_OFFICIAL -> ASSISTANT_OFFICIAL.key
      UserRole.MANAGER -> MANAGER.key
      UserRole.SUPER_ADMIN -> SUPER_ADMIN.key
      UserRole.BD, UserRole.BD_LEADER -> BD.key
      else -> "USER"
    }
  }
}

object RoleAssetType {
  const val FRAME = "FRAME"
  const val ENTRY_EFFECT = "ENTRY_EFFECT"
  const val PROFILE_CARD = "PROFILE_CARD"
  const val FLOATING_SCREEN = "FLOATING_SCREEN"
  const val DECORATION = "DECORATION"
  const val CHAT_BUBBLE = "CHAT_BUBBLE"
  const val SOUND_WAVE = "SOUND_WAVE"
  const val BADGE = "BADGE"

  val allOptions: List<Pair<String, String>> = listOf(
    FRAME to "Frame",
    ENTRY_EFFECT to "Entry Effect",
    PROFILE_CARD to "Profile Card",
    FLOATING_SCREEN to "Floating Screen",
    DECORATION to "Decoration",
    CHAT_BUBBLE to "Chat Bubble",
    SOUND_WAVE to "Sound Wave",
    BADGE to "Badge"
  )

  fun label(type: String): String =
    allOptions.firstOrNull { it.first.equals(type, ignoreCase = true) }?.second ?: type
}

// 1. role_permissions
@Entity(tableName = "role_permissions")
data class RolePermissionConfigEntity(
  @PrimaryKey val roleKey: String, // ASSISTANT_OFFICIAL, MANAGER, SUPER_ADMIN, BD, STORE
  val canCreateAssets: Boolean = false,
  val canPublishAssets: Boolean = false,
  val canSendAssets: Boolean = false,
  val canSendGifts: Boolean = false,
  val canSendVip: Boolean = false,
  val canManageUsers: Boolean = false,
  val canViewReports: Boolean = false,
  val canAccessStore: Boolean = false,
  val maxVipGiftLevel: Int = 3,
  val maxDailyAssetSends: Int = 25,
  val updatedBy: String = "OFFICIAL",
  val updatedAt: Long = System.currentTimeMillis()
)

// 2. role_assignments
@Entity(tableName = "role_assignments")
data class RoleAssignmentRecordEntity(
  @PrimaryKey val id: String = "ras_${UUID.randomUUID().toString().take(12)}",
  val userId: String,
  val userLivoId: Long,
  val userName: String,
  val roleKey: String, // ASSISTANT_OFFICIAL, MANAGER, SUPER_ADMIN, BD
  val status: String = "ACTIVE", // ACTIVE, SUSPENDED, REVOKED
  val assignedBy: String = "OFFICIAL",
  val assignedByUid: String = "",
  val assignedAt: Long = System.currentTimeMillis(),
  val expiresAt: Long = -1L,
  val notes: String = ""
)

// 3. role_assets
@Entity(tableName = "role_assets")
data class RoleAssetEntity(
  @PrimaryKey val assetId: String = "ra_${UUID.randomUUID().toString().take(12)}",
  val assetName: String,
  val assetType: String = RoleAssetType.FRAME,
  val targetRole: String = RoleAssetTarget.STORE.key, // ASSISTANT_OFFICIAL, MANAGER, SUPER_ADMIN, BD, STORE
  val imageUrl: String = "",
  val animationUrl: String = "",
  val description: String = "",
  val coinPrice: Long = 0L,
  val durationDays: Int = -1, // -1 = permanent
  val category: String = "GENERAL",
  val createdBy: String = "OFFICIAL",
  val createdByUid: String = "",
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
  val status: String = "DRAFT", // DRAFT, PUBLISHED, ARCHIVED
  val isEnabled: Boolean = true
)

// 4. assistant_official_accounts
@Entity(tableName = "assistant_official_accounts")
data class AssistantOfficialAccountEntity(
  @PrimaryKey val userId: String,
  val userLivoId: Long,
  val userName: String,
  val userAvatar: String = "",
  val status: String = "ACTIVE", // ACTIVE, SUSPENDED, REVOKED
  val assignedUsersCount: Int = 0,
  val dailySendLimit: Int = 25,
  val maxVipLevel: Int = 3,
  val assignedBy: String = "OFFICIAL",
  val assignedAt: Long = System.currentTimeMillis(),
  val expiresAt: Long = -1L,
  val notes: String = "",
  val updatedAt: Long = System.currentTimeMillis()
)

// 5. asset_inventory
@Entity(tableName = "asset_inventory")
data class RoleAssetInventoryEntity(
  @PrimaryKey val inventoryId: String, // "${userId}__${assetId}"
  val userId: String,
  val userLivoId: Long = 0L,
  val userName: String = "",
  val assetId: String,
  val assetName: String,
  val assetType: String,
  val targetRole: String,
  val imageUrl: String = "",
  val animationUrl: String = "",
  val isEquipped: Boolean = false,
  val assignedBy: String = "OFFICIAL",
  val assignedByUid: String = "",
  val acquiredAt: Long = System.currentTimeMillis(),
  val expiresAt: Long = -1L,
  val status: String = "ACTIVE" // ACTIVE, EXPIRED, REVOKED
)

// 6. asset_delivery_history
@Entity(tableName = "asset_delivery_history")
data class AssetDeliveryRecordEntity(
  @PrimaryKey val deliveryId: String = "dlv_${UUID.randomUUID().toString().take(12)}",
  val assetId: String,
  val assetName: String,
  val assetType: String,
  val targetRole: String,
  val recipientUserId: String,
  val recipientLivoId: Long,
  val recipientName: String,
  val senderUserId: String,
  val senderName: String,
  val senderRole: String,
  val durationDays: Int = -1,
  val coinPrice: Long = 0L,
  val expiresAt: Long = -1L,
  val deliveryType: String = "ADMIN_SEND", // ADMIN_SEND, ASSISTANT_SEND, STORE_PURCHASE, GIFT_SEND, VIP_BENEFIT
  val notes: String = "",
  val status: String = "DELIVERED", // DELIVERED, REJECTED
  val deliveredAt: Long = System.currentTimeMillis()
)

// 7. asset_drafts
@Entity(tableName = "asset_drafts")
data class AssetDraftEntity(
  @PrimaryKey val draftId: String = "drf_${UUID.randomUUID().toString().take(12)}",
  val linkedAssetId: String = "",
  val assetName: String,
  val assetType: String = RoleAssetType.FRAME,
  val targetRole: String = RoleAssetTarget.ASSISTANT_OFFICIAL.key,
  val imageUrl: String = "",
  val animationUrl: String = "",
  val description: String = "",
  val coinPrice: Long = 0L,
  val durationDays: Int = -1,
  val category: String = "GENERAL",
  val createdBy: String = "OFFICIAL",
  val createdByUid: String = "",
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
  val status: String = "DRAFT"
)

// 8. asset_categories
@Entity(tableName = "asset_categories")
data class RoleAssetCategoryEntity(
  @PrimaryKey val categoryId: String,
  val name: String,
  val assetType: String,
  val description: String = "",
  val sortOrder: Int = 1,
  val isEnabled: Boolean = true,
  val updatedAt: Long = System.currentTimeMillis()
)

// 9. role_activity_logs
@Entity(tableName = "role_activity_logs")
data class RoleActivityLogEntity(
  @PrimaryKey val logId: String = "ral_${UUID.randomUUID().toString().take(12)}",
  val actorUid: String,
  val actorName: String,
  val actorRole: String,
  val targetRole: String = "",
  val targetUserId: String = "",
  val action: String,
  val summary: String,
  val assetId: String = "",
  val timestamp: Long = System.currentTimeMillis()
)
