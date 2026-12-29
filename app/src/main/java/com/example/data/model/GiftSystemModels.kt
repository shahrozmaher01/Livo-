package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

object GiftSection {
  const val NORMAL = "normal"
  const val LUCKY = "lucky"
  const val CP = "cp"
  const val CUSTOM = "custom"
  const val FLAG = "flag"

  val options: List<Pair<String, String>> = listOf(
    NORMAL to "Normal / Default",
    LUCKY to "Lucky Gift",
    CP to "CP",
    CUSTOM to "Customs",
    FLAG to "Flags"
  )

  fun normalize(raw: String?): String = when (raw?.trim()?.lowercase()) {
    LUCKY, "lucky gift" -> LUCKY
    CP -> CP
    CUSTOM, "customs" -> CUSTOM
    FLAG, "flags" -> FLAG
    else -> NORMAL
  }

  fun shortLabel(raw: String?): String = when (normalize(raw)) {
    LUCKY -> "Lucky"
    CP -> "CP"
    CUSTOM -> "Customs"
    FLAG -> "Flags"
    else -> "Normal"
  }
}

@Entity(tableName = "dynamic_gifts")
data class DynamicGiftEntity(
  @PrimaryKey val id: String,
  val name: String,
  val description: String = "",
  val categoryId: String,
  val categoryName: String,
  val giftType: String = "NORMAL", // NORMAL, PREMIUM, VIP, SPECIAL, ANIMATED, LUCKY, EVENT
  val coinPrice: Long,
  val receiverDiamondReward: Long = -1L, // -1 = 1:1 coinPrice ratio, >=0 = explicit diamond payout (e.g. lucky gifts)
  val platformCommissionCoins: Long = 0L,
  val promotionalPoolAllocationCoins: Long = 0L,
  val senderXpReward: Long = 10L,
  val charmPoints: Long = 10L,
  val wealthPoints: Long = 10L,
  val iconEmoji: String = "🎁",
  val iconUrl: String = "",
  val thumbnailUrl: String = "",
  val videoUrl: String = "",
  val section: String = GiftSection.NORMAL, // lucky | cp | custom | flag | normal
  val animationBase64: String = "",
  val animationMimeType: String = "",
  val animationType: String = "SPARKLE",
  val animationDurationSec: Int = 3,
  val hasSoundEffect: Boolean = true,
  val sortOrder: Int = 10,
  val status: String = "PUBLISHED", // DRAFT, PUBLISHED, DISABLED
  val isAvailable: Boolean = true,
  val showInStore: Boolean = true,
  val allowSendingInRooms: Boolean = true,
  val allowSendingInChat: Boolean = true,
  val allowSendingInProfile: Boolean = true,
  val allowSendingInMoments: Boolean = true,
  val allowSendingInLive: Boolean = true,
  val isSeasonalEvent: Boolean = false,
  val requiredVipLevel: Int = 0,
  val updatedBy: String = "SYSTEM",
  val updatedAt: Long = System.currentTimeMillis(),
  val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "gift_categories")
data class GiftCategoryEntity(
  @PrimaryKey val id: String,
  val name: String,
  val iconEmoji: String = "🎁",
  val sortOrder: Int = 1,
  val isEnabled: Boolean = true,
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "gift_system_settings")
data class GiftSystemSettingsEntity(
  @PrimaryKey val id: String = "current",
  val isStoreEnabled: Boolean = true,
  val isGiftSendingEnabled: Boolean = true,
  val isGiftAnimationsEnabled: Boolean = true,
  val isFreeGiftDistributionEnabled: Boolean = true,
  val globalRoomGiftEnabled: Boolean = true,
  val globalChatGiftEnabled: Boolean = true,
  val globalProfileGiftEnabled: Boolean = true,
  val globalMomentsGiftEnabled: Boolean = true,
  val globalLiveGiftEnabled: Boolean = true,
  val updatedBy: String = "SYSTEM",
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "gift_permissions")
data class GiftPanelPermissionEntity(
  @PrimaryKey val panelType: String, // PanelType.name
  val canViewAnalytics: Boolean = false,
  val canCreateGift: Boolean = false,
  val canEditPrice: Boolean = false,
  val canPublishOrDisable: Boolean = false,
  val canDeleteGift: Boolean = false,
  val canManageCategories: Boolean = false,
  val canSendFreeGifts: Boolean = false,
  val canSendEventGifts: Boolean = false,
  val canToggleLocations: Boolean = false,
  val maxDailyFreeCoinsLimit: Long = 0L,
  val updatedBy: String = "SYSTEM",
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "gift_price_logs")
data class GiftPriceLogEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val giftId: String,
  val giftName: String,
  val adminUserId: String,
  val adminName: String,
  val oldPrice: Long,
  val newPrice: Long,
  val reason: String,
  val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "gift_distributions")
data class GiftDistributionEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val adminUserId: String,
  val adminName: String,
  val adminPanelType: String,
  val targetUserId: String,
  val targetLivoId: Long,
  val targetUserName: String,
  val giftId: String,
  val giftName: String,
  val quantity: Int,
  val unitCoinValue: Long,
  val distributionType: String = "FREE_ADMIN", // FREE_ADMIN, EVENT_GIFT, TEST_GIFT
  val reason: String,
  val status: String = "DELIVERED",
  val timestamp: Long = System.currentTimeMillis()
)

enum class GiftLocation {
  ROOM, PRIVATE_CHAT, PROFILE, MOMENTS, LIVE_STREAM
}

data class RoomGiftAnimationEvent(
  val eventId: String,
  val roomId: String,
  val senderId: String,
  val senderName: String,
  val receiverName: String,
  val giftId: String,
  val giftName: String,
  val iconEmoji: String,
  val iconUrl: String = "",
  val videoUrl: String = "",
  val animationBase64: String = "",
  val animationMimeType: String = "",
  val count: Int,
  val totalCoins: Long,
  val animationType: String,
  val durationSec: Int,
  val isLucky: Boolean = false,
  val timestamp: Long = System.currentTimeMillis(),
  val soundUrl: String = "",
  val soundVolume: Float = 0.85f,
  val soundEnabled: Boolean = true,
  val animationEnabled: Boolean = true,
  val senderAvatar: String = "",
  val senderVipLevel: Int = 0,
  val senderLevel: Int = 1,
  val recipientCount: Int = 1,
  val luckyWinMultiplier: Int = 0,
  val luckyWinCoins: Long = 0L,
  val comboCount: Int = 1
)
