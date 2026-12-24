package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

// ============================================================================
// 1. VIP Membership System (VIP 1 - VIP 7)
// ============================================================================

@Entity(tableName = "vip_levels")
data class VipLevelConfigEntity(
  @PrimaryKey val level: Int, // 1..7
  val name: String,
  val tagLabel: String,
  val subtitle: String,
  val base30DayCoins: Long,
  val primaryColorHex: Long,
  val secondaryColorHex: Long,
  val glowColorHex: Long,
  val nameColorHex: Long,
  val badgeIcon: String,
  val frameName: String,
  val entranceStyle: String,
  val benefitsSummary: String,
  val isEnabled: Boolean = true,
  val updatedAt: Long = System.currentTimeMillis(),
  // Per-level perk switches (VIP Card Studio)
  val hasAvatarFrame: Boolean = true,
  val hasEntryEffect: Boolean = true,
  val hasChatBubble: Boolean = true,
  val hasSoundWaveRing: Boolean = true,
  val hasProfileCard: Boolean = true,
  val hasVipBadge: Boolean = true,
  val hasNameColor: Boolean = true,
  val hasExclusiveEmojis: Boolean = false,
  val hasExclusiveGifts: Boolean = false,
  // Linked asset IDs & styling
  val avatarFrameId: String = "",
  val entryEffectId: String = "",
  val chatBubbleId: String = "",
  val soundWaveId: String = "",
  val profileCardId: String = "",
  val badgeIconUrl: String = "",
  val nameColorEndHex: Long = 0L,
  val sampleBubbleText: String = "Welcome to MILO VIP!",
  // Rules
  val minSpendCoins: Long = 0L,
  val durationDaysDefault: Int = 30
)

@Entity(tableName = "vip_packages")
data class VipPackageEntity(
  @PrimaryKey val id: String, // e.g. "vip_1_30d"
  val vipLevel: Int,
  val durationDays: Int, // 7, 30, 90, 180, 365
  val label: String,
  val coinPrice: Long,
  val discountPercent: Int = 0,
  val isPopular: Boolean = false,
  val isEnabled: Boolean = true
)

@Entity(tableName = "user_vip_memberships")
data class UserVipMembershipEntity(
  @PrimaryKey val userId: String,
  val userLivoId: Long,
  val vipLevel: Int, // 1..7 (0 if expired/inactive)
  val status: String = "ACTIVE", // ACTIVE, EXPIRED, REVOKED
  val startedAt: Long = System.currentTimeMillis(),
  val expiresAt: Long,
  val lastPackageDurationDays: Int = 30,
  val lastPaidCoins: Long = 0L,
  val showEntryAnimation: Boolean = true,
  val showBadgeInRooms: Boolean = true,
  val grantedByAdminId: String? = null,
  val expiryWarningSent: Boolean = false,
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "vip_transactions")
data class VipTransactionEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val transactionId: String = "VIP-${UUID.randomUUID().toString().take(12).uppercase()}",
  val userId: String,
  val userLivoId: Long,
  val vipLevel: Int,
  val actionType: String, // PURCHASE, RENEW, UPGRADE, ADMIN_ASSIGN, ADMIN_EXTEND, ADMIN_REVOKE
  val durationDays: Int,
  val grossCoins: Long,
  val proratedCreditCoins: Long = 0L,
  val netCoinsCharged: Long,
  val status: String = "COMPLETED",
  val notes: String = "",
  val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "vip_benefits")
data class VipBenefitEntity(
  @PrimaryKey val id: String,
  val vipLevel: Int,
  val title: String,
  val description: String,
  val iconEmoji: String,
  val sortOrder: Int = 0
)

@Entity(tableName = "vip_inventory", primaryKeys = ["userId", "itemId"])
data class VipInventoryEntity(
  val userId: String,
  val itemId: String,
  val vipLevel: Int,
  val itemName: String,
  val itemCategory: String, // VIP_FRAME, VIP_BADGE, VIP_ENTRANCE, VIP_CHAT_BUBBLE
  val previewEmoji: String = "👑",
  val isEquipped: Boolean = false,
  val unlockedAt: Long = System.currentTimeMillis(),
  val expiresAt: Long
)

@Entity(tableName = "vip_notifications")
data class VipNotificationEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val userId: String,
  val vipLevel: Int,
  val title: String,
  val message: String,
  val notificationType: String, // ACTIVATED, RENEWED, UPGRADED, EXPIRING_SOON, EXPIRED, ADMIN_GRANTED
  val isRead: Boolean = false,
  val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "vip_admin_logs")
data class VipAdminLogEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val adminUserId: String,
  val adminName: String,
  val targetUserId: String?,
  val targetLivoId: Long?,
  val action: String, // EDIT_PRICE, EDIT_PERK, ASSIGN_VIP, EXTEND_VIP, REVOKE_VIP
  val previousValue: String = "",
  val newValue: String = "",
  val reason: String = "",
  val timestamp: Long = System.currentTimeMillis()
)

// ============================================================================
// 2. CP (Charm Power) Level System (Level 1 - Level 10)
// ============================================================================

@Entity(tableName = "cp_profiles")
data class CpProfileEntity(
  @PrimaryKey val userId: String,
  val userLivoId: Long,
  val userName: String,
  val userAvatar: String = "",
  val totalCpPoints: Long = 0L,
  val cpLevel: Int = 1, // 1..10
  val giftCpPoints: Long = 0L,
  val luckyGiftCpPoints: Long = 0L,
  val adminAdjustmentPoints: Long = 0L,
  val lastLevelUpAt: Long = 0L,
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "cp_history")
data class CpHistoryEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val receiverUserId: String,
  val receiverLivoId: Long,
  val senderUserId: String,
  val senderName: String,
  val giftTransactionId: String,
  val giftId: String,
  val giftName: String,
  val giftCoinValue: Long,
  val cpEarned: Long,
  val levelBefore: Int,
  val levelAfter: Int,
  val sourceType: String = "GIFT", // GIFT, LUCKY_GIFT, ADMIN_ADJUST
  val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "cp_level_configs")
data class CpLevelConfigEntity(
  @PrimaryKey val level: Int, // 1..10
  val title: String,
  val minCpThreshold: Long,
  val badgeColorHex: Long,
  val accentColorHex: Long,
  val badgeEmoji: String,
  val perksDescription: String,
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "cp_admin_logs")
data class CpAdminLogEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val adminUserId: String,
  val adminName: String,
  val adminRole: String,
  val action: String, // EDIT_THRESHOLD, EDIT_PERKS, ADJUST_USER_CP
  val targetUserId: String? = null,
  val targetLivoId: Long? = null,
  val previousValue: String = "",
  val newValue: String = "",
  val reason: String = "",
  val timestamp: Long = System.currentTimeMillis()
)

data class CpLevelUpEvent(
  val userId: String,
  val userName: String,
  val oldLevel: Int,
  val newLevel: Int,
  val totalCp: Long,
  val isLevel10: Boolean,
  val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "cp_level_designs")
data class CpLevelDesignEntity(
  @PrimaryKey val level: Int, // 1..10 independent per-level design
  val levelTitle: String = "Soulmates Lv.1",
  val primaryColorHex: Long = 0xFFD97706L,
  val secondaryColorHex: Long = 0xFF7C3AEDL,
  val borderColorHex: Long = 0xFFFACC15L,
  val heartColorHex: Long = 0xFFF43F5EL,
  val glowColorHex: Long = 0xFFFDE68AL,
  val textColorHex: Long = 0xFFFFFFFFL,
  val backgroundColorHex: Long = 0xFF1F1638L,
  val gradientStartHex: Long = 0xFF2D1B4EL,
  val gradientEndHex: Long = 0xFF1A1030L,
  val backgroundImageUrl: String = "",
  val frameImageUrl: String = "",
  val leftFrameUrl: String = "",
  val rightFrameUrl: String = "",
  val heartId: String = "",
  val heartScale: Float = 1.0f,
  val heartOffsetY: Float = 0f,
  val heartGlowEnabled: Boolean = true,
  val animationStyle: String = "SPARKLE_GLOW", // NONE, SPARKLE_GLOW, PULSE_AURA, GOLDEN_SHIMMER, FLOATING_HEARTS
  val sparkleEnabled: Boolean = true,
  val showDurationBadge: Boolean = true,
  val durationLabelPrefix: String = "",
  val durationLabelSuffix: String = "Days",
  val compactBadgeEnabled: Boolean = true,
  val compactBadgeStyle: String = "GOLD_PILL", // GOLD_PILL, HEART_CREST, ROYAL_RIBBON
  val badgeIconUrl: String = "",
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "cp_hearts")
data class CpHeartEntity(
  @PrimaryKey val heartId: String = "cp_hrt_${UUID.randomUUID().toString().take(10)}",
  val name: String,
  val description: String = "",
  val mediaUrl: String = "", // transparent PNG / animated GIF / WebP data URI or HTTPS URL
  val mimeType: String = "image/png",
  val isAnimated: Boolean = false,
  val defaultScale: Float = 1.0f,
  val defaultOffsetY: Float = 0f,
  val glowColorHex: Long = 0xFFF43F5EL,
  val glowEnabled: Boolean = true,
  val animationStyle: String = "HEARTBEAT_GLOW",
  val assignedLevelsCsv: String = "",
  val isEnabled: Boolean = true,
  val createdBy: String = "OFFICIAL",
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "cp_card_designs")
data class CpCardDesignEntity(
  @PrimaryKey val designId: String = "cp_des_${UUID.randomUUID().toString().take(10)}",
  val name: String,
  val targetLevel: Int = 1,
  val status: String = "DRAFT", // DRAFT or PUBLISHED (AI designs start as DRAFT until explicit publish)
  val primaryColorHex: Long = 0xFFD97706L,
  val secondaryColorHex: Long = 0xFF7C3AEDL,
  val borderColorHex: Long = 0xFFFACC15L,
  val heartColorHex: Long = 0xFFF43F5EL,
  val glowColorHex: Long = 0xFFFDE68AL,
  val textColorHex: Long = 0xFFFFFFFFL,
  val backgroundColorHex: Long = 0xFF1F1638L,
  val gradientStartHex: Long = 0xFF2D1B4EL,
  val gradientEndHex: Long = 0xFF1A1030L,
  val backgroundImageUrl: String = "",
  val frameImageUrl: String = "",
  val heartId: String = "",
  val animationStyle: String = "SPARKLE_GLOW",
  val aiPrompt: String = "",
  val aiSummary: String = "",
  val createdBy: String = "OFFICIAL",
  val updatedAt: Long = System.currentTimeMillis()
)

// ============================================================================
// 3. Dynamic Home Banner System & Permission Control
// ============================================================================

@Entity(tableName = "home_banners")
data class HomeBannerEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val title: String,
  val subtitle: String = "",
  val badgeText: String = "FEATURED",
  val imageUrl: String = "", // Local PickVisualMedia URI or HTTPS URL; empty renders styled gradient card
  val primaryColorHex: Long = 0xFF4C1D95L,
  val secondaryColorHex: Long = 0xFFEC4899L,
  val actionType: String = "DETAILS", // ROOM, USER_PROFILE, REELS, EVENT, INTERNAL_PAGE, DETAILS
  val targetValue: String = "", // roomId, userId/livoId, screen route, or details body
  val priorityOrder: Int = 1,
  val isEnabled: Boolean = true,
  val startTime: Long = 0L,
  val endTime: Long = Long.MAX_VALUE,
  val clickCount: Long = 0L,
  val impressionCount: Long = 0L,
  val createdByUserId: String = "",
  val createdByName: String = "Official",
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "banner_permissions")
data class BannerPermissionEntity(
  @PrimaryKey val userId: String,
  val userLivoId: Long,
  val userName: String,
  val canManageBanners: Boolean = false,
  val grantedByUserId: String = "",
  val grantedByName: String = "Official",
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "banner_analytics")
data class BannerAnalyticsEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val bannerId: String,
  val userId: String,
  val eventType: String, // IMPRESSION, CLICK
  val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "banner_audit_logs")
data class BannerAuditLogEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val actorUserId: String,
  val actorName: String,
  val actorRole: String,
  val action: String, // CREATE_BANNER, UPDATE_BANNER, TOGGLE_BANNER, DELETE_BANNER, REORDER, GRANT_PERMISSION, REVOKE_PERMISSION
  val bannerId: String? = null,
  val targetUserId: String? = null,
  val details: String,
  val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "cp_system_config")
data class CpSystemConfigEntity(
  @PrimaryKey val id: String = "current",
  val isCpEnabled: Boolean = true,
  val maximumLevel: Int = 10,
  val coinsPerCpPoint: Long = 1L,
  val luckyGiftCpMultiplier: Double = 1.0,
  val countSelfGifts: Boolean = false,
  val reverseCpOnRefund: Boolean = true,
  val level10FrameEnabled: Boolean = true,
  val level10EntranceEffectEnabled: Boolean = true,
  val level10BenefitsSummary: String = "Monarch Crown Crest, Special Profile Frame, Room Entrance Spotlight & Top Leaderboard Honor",
  val updatedBy: String = "SYSTEM",
  val updatedAt: Long = System.currentTimeMillis()
)

// ============================================================================
// 4. Visual Identity Catalogs (VIP 1-7 & CP 1-10)
// ============================================================================

data class VipTierStyle(
  val level: Int,
  val name: String,
  val tag: String,
  val badgeEmoji: String,
  val primaryHex: Long,
  val secondaryHex: Long,
  val glowHex: Long,
  val nameColorHex: Long,
  val base30dCoins: Long,
  val entranceTitle: String,
  val perks: List<String>
)

data class CpTierStyle(
  val level: Int,
  val title: String,
  val minThreshold: Long,
  val primaryHex: Long,
  val secondaryHex: Long,
  val badgeEmoji: String,
  val perksSummary: String
)

object VipCatalog {
  val durations = listOf(
    7 to "7 Days",
    30 to "30 Days",
    90 to "90 Days",
    180 to "180 Days",
    365 to "365 Days"
  )

  val tiers: List<VipTierStyle> = listOf(
    VipTierStyle(
      level = 1,
      name = "VIP 1 • Bronze Noble",
      tag = "VIP 1",
      badgeEmoji = "🥉",
      primaryHex = 0xFFD97706L,
      secondaryHex = 0xFF78350FL,
      glowHex = 0xFFF59E0BL,
      nameColorHex = 0xFFFCD34DL,
      base30dCoins = 50_000L,
      entranceTitle = "Bronze Crest Entrance",
      perks = listOf("VIP 1 Bronze Profile Frame", "Golden Name Tint", "Room Entry Badge", "+5% Gift Combo Sparkle")
    ),
    VipTierStyle(
      level = 2,
      name = "VIP 2 • Silver Marquess",
      tag = "VIP 2",
      badgeEmoji = "🥈",
      primaryHex = 0xFF94A3B8L,
      secondaryHex = 0xFF334155L,
      glowHex = 0xFFE2E8F0L,
      nameColorHex = 0xFFE2E8F0L,
      base30dCoins = 120_000L,
      entranceTitle = "Silver Aurora Entrance",
      perks = listOf("VIP 2 Silver Frame", "Exclusive Chat Crest", "Priority Seat Request", "Silver Room Arrival Banner")
    ),
    VipTierStyle(
      level = 3,
      name = "VIP 3 • Auric Duke",
      tag = "VIP 3",
      badgeEmoji = "🌟",
      primaryHex = 0xFFF59E0BL,
      secondaryHex = 0xFFB45309L,
      glowHex = 0xFFFDE68AL,
      nameColorHex = 0xFFFDE047L,
      base30dCoins = 280_000L,
      entranceTitle = "Luxury Gold Carpet",
      perks = listOf("VIP 3 Auric 3D Frame", "Luxury Gold Nameplate", "Special Chat Bubble Accent", "Gift Showcase Priority")
    ),
    VipTierStyle(
      level = 4,
      name = "VIP 4 • Royal Amethyst",
      tag = "VIP 4",
      badgeEmoji = "🔮",
      primaryHex = 0xFFA855F7L,
      secondaryHex = 0xFF581C87L,
      glowHex = 0xFFD8B4FEL,
      nameColorHex = 0xFFE9D5FFL,
      base30dCoins = 600_000L,
      entranceTitle = "Royal Amethyst Banner",
      perks = listOf("VIP 4 Royal Crystal Frame", "Amethyst VIP Tag", "Royal Room Entry Effect", "Anti-Kick Seat Shield")
    ),
    VipTierStyle(
      level = 5,
      name = "VIP 5 • Diamond Sovereign",
      tag = "VIP 5",
      badgeEmoji = "💎",
      primaryHex = 0xFF06B6D4L,
      secondaryHex = 0xFF1E3A8AL,
      glowHex = 0xFF67E8F9L,
      nameColorHex = 0xFF67E8F9L,
      base30dCoins = 1_200_000L,
      entranceTitle = "Prismatic Diamond Portal",
      perks = listOf("VIP 5 Animated Diamond Frame", "Cyan Prism Name Color", "Full Room Entry Spotlight", "Priority Support Queue")
    ),
    VipTierStyle(
      level = 6,
      name = "VIP 6 • Celestial Legend",
      tag = "VIP 6",
      badgeEmoji = "🔥",
      primaryHex = 0xFFEC4899L,
      secondaryHex = 0xFF701A75L,
      glowHex = 0xFFF9A8D4L,
      nameColorHex = 0xFFF472B6L,
      base30dCoins = 2_500_000L,
      entranceTitle = "Phoenix Flame Arrival",
      perks = listOf("VIP 6 Celestial Wing Frame", "Legend Animated Name Tint", "Phoenix Entry Banner + SFX", "Exclusive VIP Lounge Access")
    ),
    VipTierStyle(
      level = 7,
      name = "VIP 7 • Imperial Emperor",
      tag = "VIP 7",
      badgeEmoji = "👑",
      primaryHex = 0xFFFACC15L,
      secondaryHex = 0xFFDC2626L,
      glowHex = 0xFFFEF08AL,
      nameColorHex = 0xFFFACC15L,
      base30dCoins = 5_000_000L,
      entranceTitle = "Supreme Imperial Coronation",
      perks = listOf(
        "VIP 7 Sovereign Animated Crown Frame",
        "Supreme Imperial Gold Name & Tag",
        "Full-Width Coronation Room Entrance",
        "All VIP Frames & Decorations Unlocked",
        "Top Room Spotlight & VIP Concierge"
      )
    )
  )

  fun styleFor(level: Int): VipTierStyle =
    tiers.firstOrNull { it.level == level } ?: tiers.first()
}

object CpCatalog {
  val defaultThresholds: List<Long> = listOf(
    0L,          // Lv 1
    1_000L,      // Lv 2
    5_000L,      // Lv 3
    15_000L,     // Lv 4
    40_000L,     // Lv 5
    100_000L,    // Lv 6
    250_000L,    // Lv 7
    600_000L,    // Lv 8
    1_200_000L,  // Lv 9
    2_500_000L   // Lv 10 (Ultimate Max)
  )

  val tiers: List<CpTierStyle> = listOf(
    CpTierStyle(1, "Charm Spark", 0L, 0xFF64748BL, 0xFF334155L, "✨", "Entry Charm Power badge on profile & rooms"),
    CpTierStyle(2, "Rising Star", 1_000L, 0xFF10B981L, 0xFF047857L, "🌿", "Emerald Charm badge & CP ranking eligibility"),
    CpTierStyle(3, "Aqua Muse", 5_000L, 0xFF06B6D4L, 0xFF0E7490L, "💠", "Cyan Aura badge in room chat & seat card"),
    CpTierStyle(4, "Velvet Heart", 15_000L, 0xFF3B82F6L, 0xFF1D4ED8L, "💙", "Cobalt Charm tag & gift spotlight chime"),
    CpTierStyle(5, "Amethyst Charm", 40_000L, 0xFF8B5CF6L, 0xFF5B21B6L, "🔮", "Royal Violet CP crest across leaderboards"),
    CpTierStyle(6, "Rose Enchantress", 100_000L, 0xFFEC4899L, 0xFF9D174DL, "🌹", "Rose Quartz badge + highlighted sender feed"),
    CpTierStyle(7, "Crimson Idol", 250_000L, 0xFFF43F5EL, 0xFF9F1239L, "❤️‍🔥", "Crimson Halo CP crest & room top spotlight"),
    CpTierStyle(8, "Amber Phoenix", 600_000L, 0xFFF59E0BL, 0xFFB45309L, "🔥", "Golden Phoenix CP wing emblem"),
    CpTierStyle(9, "Diamond Icon", 1_200_000L, 0xFF38BDF8L, 0xFF312E81L, "💎", "Prismatic Diamond Lv.9 prestige insignia"),
    CpTierStyle(10, "Supreme CP Monarch", 2_500_000L, 0xFFFACC15L, 0xFFEC4899L, "👑", "Ultimate CP Lv.10 Crown Crest, Celebration Effect & Top Leaderboard Honor")
  )

  fun styleFor(level: Int): CpTierStyle =
    tiers.firstOrNull { it.level == level.coerceIn(1, 10) } ?: tiers.first()
}
