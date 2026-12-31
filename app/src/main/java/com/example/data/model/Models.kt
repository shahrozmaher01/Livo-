package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

// ============================================================================
// 1. Roles & Permissions
// ============================================================================
enum class UserRole(val displayName: String, val levelPriority: Int) {
  OFFICIAL("Official Owner", 120),
  ASSISTANT_OFFICIAL("Assistant Official", 115),
  MANAGER("Manager", 110),
  SUPER_ADMIN("Super Admin", 100),
  ADMIN("Admin", 90),
  ADMIN_LEADER("Admin Leader", 85),
  BD("BD", 80),
  BD_LEADER("BD Leader", 75),
  AGENCY("Agency", 70),
  AGENCY_LEADER("Agency Leader", 65),
  HOST("Hosting", 60),
  COIN_RESELLER("Coin Reseller", 50),
  SUPER_COIN_RESELLER("Super Coin Reseller", 45),
  CS_LEADER("C's Leader", 35),
  CS("C's", 30),
  USER("User", 0)
}

const val SUPER_OFFICIAL_ADMIN_LIVO_ID = 10001001L
const val LEGACY_OFFICIAL_OWNER_LIVO_ID = 62378446L
const val SUPER_OFFICIAL_ADMIN_EMAIL = "shahrozmaher01@gmail.com"

// ============================================================================
// 2. User & Session
// ============================================================================
@Entity(tableName = "users")
data class UserEntity(
  @PrimaryKey val id: String, // UUID
  val livoId: Long, // Unique 8-digit numeric ID (e.g., 10293847)
  val email: String,
  val nickname: String,
  val avatarUrl: String,
  val bio: String = "",
  val gender: String = "unspecified",
  val countryCode: String = "US",
  val countryName: String = "",
  val countryFlag: String = "",
  val profileCompleted: Boolean = true,
  val role: UserRole = UserRole.USER,
  val level: Int = 1,
  val experiencePoints: Long = 0,
  val wealthScore: Long = 0, // Coins spent
  val charmScore: Long = 0, // Gift value received
  val followersCount: Int = 0,
  val followingCount: Int = 0,
  val visitorsCount: Int = 0,
  val equippedFrameId: String? = null,
  val equippedEntryEffectId: String? = null,
  val isOnline: Boolean = true,
  val isBanned: Boolean = false,
  val banReason: String? = null,
  val isVerified: Boolean = false,
  val suspendedUntilMillis: Long = 0L,
  val googleSubId: String? = null, // Permanent verified Google Account subject identifier
  val createdAt: Long = System.currentTimeMillis(),
  val photoBase64: String = "",
  val ownedRoomId: String? = null,
  val dateOfBirth: String = "",
  val showDobPublicly: Boolean = false,
  val phoneNumber: String = "",
  val phoneCountryCode: String = "",
  val activeFrameUrl: String = "",
  val chatBubbleId: String = "",
  val equippedProfileCardId: String = "",
  val equippedFloatingScreenId: String = "",
  val regionCode: String = "",
  val regionName: String = "",
  val regionLocked: Boolean = false,
  val regionLockedAt: Long = 0L,
  val regionUpdatedBy: String = "",
  val regionUpdatedAt: Long = 0L
)

fun UserEntity.isSuperOfficialAdmin(): Boolean =
  role == UserRole.OFFICIAL && (
    livoId == SUPER_OFFICIAL_ADMIN_LIVO_ID ||
      livoId == LEGACY_OFFICIAL_OWNER_LIVO_ID ||
      email.equals(SUPER_OFFICIAL_ADMIN_EMAIL, ignoreCase = true)
    )

fun UserEntity.isPrimarySuperOfficialId(): Boolean =
  livoId == SUPER_OFFICIAL_ADMIN_LIVO_ID ||
    livoId == LEGACY_OFFICIAL_OWNER_LIVO_ID ||
    email.equals(SUPER_OFFICIAL_ADMIN_EMAIL, ignoreCase = true)

fun UserEntity.isCurrentlySuspended(nowMillis: Long = System.currentTimeMillis()): Boolean =
  suspendedUntilMillis > nowMillis


data class UserSession(
  val userId: String,
  val token: String,
  val email: String,
  val nickname: String,
  val avatarUrl: String,
  val livoId: Long,
  val role: UserRole,
  val expiresAt: Long
)

@Entity(tableName = "follows", primaryKeys = ["followerId", "followingId"])
data class FollowEntity(
  val followerId: String,
  val followingId: String,
  val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "profile_visits")
data class ProfileVisitEntity(
  @PrimaryKey val id: String, // "${profileUserId}__${visitorUserId}"
  val profileUserId: String,
  val visitorUserId: String,
  val visitorLivoId: Long = 0L,
  val visitorName: String = "",
  val visitorAvatar: String = "",
  val visitedAt: Long = System.currentTimeMillis(),
  val visitCount: Int = 1
)

// ============================================================================
// 3. Voice Rooms & Seats
// ============================================================================
enum class RoomCategory(val displayName: String) {
  CHAT("Social Chat"),
  MUSIC("Live Music"),
  GAMING("Gaming & Chill"),
  KARAOKE("Karaoke Party"),
  DATING("Match & Friends"),
  RADIO("Late Night Radio")
}

@Entity(tableName = "rooms")
data class RoomEntity(
  @PrimaryKey val id: String,
  val roomNumber: Long, // 6-digit public ID
  val title: String,
  val ownerId: String,
  val ownerLivoId: Long,
  val ownerName: String,
  val ownerAvatar: String,
  val coverUrl: String,
  val backgroundUrl: String,
  val announcement: String = "Welcome to MILO Voice Room! Be respectful and have fun.",
  val category: RoomCategory = RoomCategory.CHAT,
  val seatCount: Int = 8, // 8, 9, 10 or 12
  val isLocked: Boolean = false,
  val isActive: Boolean = true,
  val status: String = "ACTIVE", // ACTIVE, CLOSED, INACTIVE
  val listenersCount: Int = 0,
  val occupiedSeatsCount: Int = 0,
  val lastHeartbeatAt: Long = System.currentTimeMillis(),
  val createdAt: Long = System.currentTimeMillis(),
  val popularityScore: Long = 0L,
  val roomLevel: Int = 1,
  val themeId: String = "SPACE",
  val wallpaperEffect: String = "STARFIELD",
  val seatStyle: String = "CIRCLE_NEON",
  val accessType: String = "PUBLIC", // PUBLIC, PASSWORD, PRIVATE, INVITE_ONLY, APPROVED_ONLY
  val passwordHash: String? = null,
  val isChatEnabled: Boolean = true,
  val slowModeSeconds: Int = 0,
  val chatRestriction: String = "ALL", // ALL, SEATED_ONLY
  val reopenedAt: Long = 0L,
  val areGamesEnabled: Boolean = true,
  val dpBase64: String = "",
  val coverBase64: String = "",
  val ownerCountryFlag: String = "",
  val regionCode: String = "",
  val countryCode: String = ""
)

@Entity(tableName = "room_participants", primaryKeys = ["roomId", "userId"])
data class RoomParticipantEntity(
  val roomId: String,
  val userId: String,
  val userLivoId: Long,
  val userName: String,
  val userAvatar: String,
  val joinedAt: Long = System.currentTimeMillis(),
  val lastHeartbeatAt: Long = System.currentTimeMillis(),
  val isConnected: Boolean = true
)

@Entity(tableName = "room_activity_logs")
data class RoomActivityLogEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val roomId: String,
  val roomNumber: Long,
  val roomTitle: String,
  val hostUserId: String,
  val participantUserId: String,
  val activityType: String, // "HOST_SESSION", "PARTICIPANT_JOIN", "ENGAGEMENT"
  val durationSeconds: Long = 0L,
  val points: Long = 0L,
  val startedAt: Long = System.currentTimeMillis(),
  val endedAt: Long = System.currentTimeMillis(),
  val isVerified: Boolean = true
)

@Entity(tableName = "room_seats", primaryKeys = ["roomId", "seatIndex"])
data class RoomSeatEntity(
  val roomId: String,
  val seatIndex: Int,
  val userId: String? = null,
  val userLivoId: Long? = null,
  val userName: String? = null,
  val userAvatar: String? = null,
  val userRole: UserRole? = null,
  val equippedFrameId: String? = null,
  val isLocked: Boolean = false,
  val isMuted: Boolean = false,
  val isSpeaking: Boolean = false,
  val isHostOrModMuted: Boolean = false,
  val lastSpokeAt: Long = 0L
)

@Entity(tableName = "room_messages")
data class RoomMessageEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val roomId: String,
  val senderId: String?,
  val senderName: String,
  val senderAvatar: String = "",
  val senderLivoId: Long = 0,
  val messageType: String = "TEXT", // "TEXT", "EMOJI", "STICKER", "GIFT", "SYSTEM", "JOIN", "LEAVE", "ANNOUNCEMENT"
  val content: String,
  val giftIcon: String? = null,
  val giftQuantity: Int = 0,
  val timestamp: Long = System.currentTimeMillis(),
  val replyToMessageId: String? = null,
  val replyToSenderName: String? = null,
  val replyToPreview: String? = null,
  val mentionedUserId: String? = null,
  val stickerCode: String? = null,
  val isPinned: Boolean = false,
  val isDeleted: Boolean = false
)

// ============================================================================
// 4. Direct Messages
// ============================================================================
@Entity(tableName = "conversations")
data class ConversationEntity(
  @PrimaryKey val id: String, // peerUserId or composite
  val peerUserId: String,
  val peerLivoId: Long,
  val peerName: String,
  val peerAvatar: String,
  val peerRole: UserRole,
  val lastMessage: String,
  val lastTimestamp: Long,
  val unreadCount: Int = 0
)

@Entity(tableName = "private_messages")
data class PrivateMessageEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val conversationId: String,
  val senderId: String,
  val receiverId: String,
  val content: String,
  val isRead: Boolean = false,
  val timestamp: Long = System.currentTimeMillis(),
  val mediaType: String = "TEXT", // TEXT, IMAGE, VOICE
  val mediaData: String = "",
  val durationSec: Int = 0
)

// ============================================================================
// 5. Coins, Wallet & Transactions
// Business Rule: $1 = 400,000 Coins
// ============================================================================
const val COINS_PER_USD = 400000L

@Entity(tableName = "coin_wallets")
data class CoinWalletEntity(
  @PrimaryKey val userId: String,
  val balance: Long = 0,
  val diamondBalance: Long = 0, // Received from gifts, redeemable
  val totalRecharged: Long = 0,
  val totalSpent: Long = 0,
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "coin_transactions")
data class CoinTransactionEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val transactionId: String, // Idempotency reference
  val userId: String,
  val amount: Long, // + for recharge, - for spend
  val balanceBefore: Long,
  val balanceAfter: Long,
  val type: String, // RECHARGE, GIFT_SEND, REWARD, ADMIN_ADJUST, EXCHANGE_CREDIT, WITHDRAW_DEBIT
  val referenceId: String? = null,
  val description: String,
  val paymentProvider: String? = null,
  val purchaseAmountUsd: Double? = null,
  val status: String = "COMPLETED",
  val timestamp: Long = System.currentTimeMillis()
)

data class RechargePackage(
  val id: String,
  val usdPrice: Double,
  val coinAmount: Long,
  val bonusCoins: Long = 0,
  val isPopular: Boolean = false
)

@Entity(tableName = "recharge_packages")
data class RechargePackageEntity(
  @PrimaryKey val id: String,
  val usdPrice: Double,
  val coinAmount: Long,
  val bonusCoins: Long = 0,
  val isPopular: Boolean = false,
  val isEnabled: Boolean = true,
  val sortOrder: Int = 0
)

data class PaymentProvider(
  val id: String,
  val name: String,
  val iconEmoji: String,
  val badgeText: String,
  val description: String
)

// ============================================================================
// 6. Virtual Gifts
// ============================================================================
data class GiftItem(
  val id: String,
  val name: String,
  val coinPrice: Long,
  val iconEmoji: String,
  val category: String = "Popular",
  val animationKey: String = "STANDARD"
)

@Entity(tableName = "gift_transactions")
data class GiftTransactionEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val transactionId: String = UUID.randomUUID().toString(),
  val senderId: String,
  val senderName: String,
  val receiverId: String,
  val receiverName: String,
  val roomId: String?,
  val giftId: String,
  val giftName: String,
  val count: Int,
  val totalCoins: Long,
  val diamondReward: Long = totalCoins,
  val status: String = "COMPLETED", // COMPLETED, CANCELLED, FAILED
  val timestamp: Long = System.currentTimeMillis()
)

// ============================================================================
// 7. Rankings & Leaderboards
// ============================================================================
enum class RankingType { WEALTH, CHARM, ROOM, HOST, CP }
enum class RankingPeriod { DAILY, WEEKLY, MONTHLY, ALL_TIME }

data class RankingItem(
  val rank: Int,
  val entityId: String,
  val numericId: Long, // Livo ID or Room Number
  val name: String,
  val avatarUrl: String,
  val score: Long,
  val level: Int = 1,
  val role: UserRole = UserRole.USER,
  val frameId: String? = null,
  val subtitle: String? = null,
  val secondaryMetric: Long = 0L
)

// ============================================================================
// 8. Agency System
// ============================================================================
@Entity(tableName = "agencies")
data class AgencyEntity(
  @PrimaryKey val id: String,
  val agencyCode: String,
  val name: String,
  val ownerId: String,
  val ownerLivoId: Long = 0L,
  val ownerName: String,
  val bdId: String? = null,
  val logoUrl: String = "",
  val countryCode: String = "",
  val countryName: String = "",
  val countryFlag: String = "",
  val regionCode: String = "",
  val regionName: String = "",
  val description: String,
  val commissionRate: Double = 0.0,
  val status: String = "ACTIVE", // PENDING, APPROVED, ACTIVE, SUSPENDED, EXPIRED, REJECTED
  val validityDays: Int = -1,
  val expiresAt: Long = -1L,
  val totalMembers: Int = 0,
  val totalMonthlyDiamonds: Long = 0,
  val createdAt: Long = System.currentTimeMillis(),
  val logoBase64: String = ""
)

@Entity(tableName = "agency_members", primaryKeys = ["agencyId", "userId"])
data class AgencyMemberEntity(
  val agencyId: String,
  val userId: String,
  val userLivoId: Long,
  val userName: String,
  val userAvatar: String,
  val roleInAgency: String = "Host", // Manager, Host, Member
  val status: String = "ACTIVE", // ACTIVE, TRANSFERRED, REMOVED
  val monthlyEarnings: Long = 0,
  val leftAt: Long? = null,
  val transferredToAgencyId: String? = null,
  val joinedAt: Long = System.currentTimeMillis()
)

// ============================================================================
// 9. Inventory, Frames & Decorations
// ============================================================================
data class FrameItem(
  val id: String,
  val name: String,
  val roleCategory: UserRole? = null,
  val borderColor: Long, // ARGB
  val glowColor: Long,
  val description: String
)

@Entity(tableName = "user_inventory", primaryKeys = ["userId", "itemId"])
data class UserInventoryEntity(
  val userId: String,
  val itemId: String,
  val itemName: String,
  val itemType: String, // AVATAR_FRAME, ROOM_FRAME
  val isEquipped: Boolean = false,
  val acquiredAt: Long = System.currentTimeMillis()
)

// ============================================================================
// 10. Events
// ============================================================================
data class EventItem(
  val id: String,
  val title: String,
  val description: String,
  val bannerRes: String,
  val startTime: Long,
  val endTime: Long,
  val rewards: String,
  val rules: String,
  val isActive: Boolean = true
)

// ============================================================================
// 11. Notifications
// ============================================================================
@Entity(tableName = "notifications")
data class NotificationEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val userId: String,
  val title: String,
  val content: String,
  val type: String, // GIFT, FOLLOW, INVITE, SYSTEM, COIN, ADMIN, LIKE, COMMENT, REPLY, STORY_LIKE, STORY_COMMENT, WITHDRAWAL, AGENCY_INVITE, BD_INVITE
  val isRead: Boolean = false,
  val timestamp: Long = System.currentTimeMillis(),
  val targetType: String = "", // REEL, STORY, COMMENT, INVITATION, WITHDRAWAL, ROOM, PROFILE
  val targetId: String = "",
  val secondaryId: String = ""
)

// ============================================================================
// 12. Moderation, Reports, Blocking & Audit Logs
// ============================================================================
@Entity(tableName = "reports")
data class ReportEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val reporterId: String,
  val reporterName: String,
  val targetType: String, // USER, ROOM
  val targetId: String,
  val targetName: String,
  val reason: String,
  val details: String,
  val status: String = "PENDING", // PENDING, RESOLVED, DISMISSED
  val timestamp: Long = System.currentTimeMillis(),
  val appealText: String? = null,
  val appealStatus: String = "NONE", // NONE, SUBMITTED, APPROVED, REJECTED
  val reviewedById: String? = null,
  val resolutionNote: String? = null,
  val resolvedAt: Long = 0L
)

@Entity(tableName = "blocks", primaryKeys = ["userId", "blockedUserId"])
data class BlockEntity(
  val userId: String,
  val blockedUserId: String,
  val blockedUserName: String,
  val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val actorId: String,
  val actorName: String,
  val actorRole: String = "SYSTEM",
  val action: String, // GRANT_COINS, BAN_USER, ASSIGN_ROLE, CREATE_AGENCY, etc.
  val targetType: String,
  val targetId: String,
  val relatedAccountId: String? = null,
  val previousValue: String = "",
  val newValue: String = "",
  val reason: String = "",
  val details: String,
  val timestamp: Long = System.currentTimeMillis()
)

// ============================================================================
// 13. Reels, Stories, Likes & Comments System
// ============================================================================
@Entity(tableName = "reels")
data class ReelEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val creatorId: String,
  val creatorName: String,
  val creatorAvatar: String = "",
  val coverDrawableName: String = "",
  val videoUri: String = "",
  val mediaAssetId: String = "",
  val thumbnailUrl: String = "",
  val mediaType: String = "VIDEO", // VIDEO, IMAGE, CAROUSEL
  val aspectRatio: Float = 0.5625f,
  val caption: String,
  val hashtags: String = "#sunset #vibes #lvoice",
  val musicTitle: String = "Original Audio",
  val durationSec: Int = 28,
  val viewsCount: Long = 0,
  val likesCount: Long = 0,
  val commentsCount: Long = 0,
  val sharesCount: Long = 0,
  val isLiked: Boolean = false,
  val isSaved: Boolean = false,
  val isFollowing: Boolean = false,
  val privacy: String = "PUBLIC", // PUBLIC, FRIENDS, PRIVATE
  val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "reel_comments")
data class ReelCommentEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val reelId: String,
  val userId: String,
  val userName: String,
  val userAvatar: String = "",
  val content: String,
  val likesCount: Int = 0,
  val isLiked: Boolean = false,
  val timestamp: Long = System.currentTimeMillis(),
  val parentCommentId: String = "",
  val replyToUserId: String = "",
  val replyToUserName: String = "",
  val replyCount: Int = 0
)

@Entity(tableName = "reel_likes", primaryKeys = ["reelId", "userId"])
data class ReelLikeEntity(
  val reelId: String,
  val userId: String,
  val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "stories")
data class StoryEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val userId: String,
  val userName: String,
  val userAvatar: String = "",
  val mediaDrawableName: String = "",
  val mediaUrl: String = "",
  val mediaAssetId: String = "",
  val thumbnailUrl: String = "",
  val mediaType: String = "IMAGE", // IMAGE, VIDEO
  val extraMediaJson: String = "[]",
  val durationSec: Int = 5,
  val caption: String = "",
  val privacy: String = "PUBLIC", // PUBLIC, FRIENDS, PRIVATE
  val viewsCount: Int = 0,
  val reactionsCount: Int = 0,
  val commentsCount: Int = 0,
  val isViewed: Boolean = false,
  val isMine: Boolean = false,
  val isDeleted: Boolean = false,
  val expiresAt: Long = System.currentTimeMillis() + 86_400_000L,
  val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "story_likes", primaryKeys = ["storyId", "userId"])
data class StoryLikeEntity(
  val storyId: String,
  val userId: String,
  val createdAt: Long = System.currentTimeMillis()
)

data class CpPartnerInfo(
  val partnerId: String,
  val partnerName: String,
  val partnerAvatar: String,
  val partnerLivoId: Long,
  val relationshipType: String,
  val affinityScore: Long,
  val establishedAt: Long = System.currentTimeMillis()
)

// ============================================================================
// 14. Owner Control Panel, Panel Builder, Roles & Official Distribution
// ============================================================================

enum class PanelType(val displayName: String, val hierarchyLevel: Int, val linkedRole: UserRole) {
  OFFICIAL("Official Panel", 1, UserRole.OFFICIAL),
  ASSISTANT_OFFICIAL("Assistant Official Panel", 2, UserRole.ASSISTANT_OFFICIAL),
  MANAGER("Manager Panel", 2, UserRole.MANAGER),
  SUPER_ADMIN("Super Admin Panel", 3, UserRole.SUPER_ADMIN),
  ADMIN("Admin Panel", 4, UserRole.ADMIN),
  ADMIN_LEADER("Admin Leader Panel", 5, UserRole.ADMIN_LEADER),
  BD("BD Panel", 6, UserRole.BD),
  BD_LEADER("BD Leader Panel", 7, UserRole.BD_LEADER),
  AGENCY("Agency Panel", 8, UserRole.AGENCY),
  AGENCY_LEADER("Agency Leader Panel", 9, UserRole.AGENCY_LEADER),
  HOSTING("Hosting Panel", 10, UserRole.HOST),
  COIN_RESELLER("Coin Reseller Panel", 11, UserRole.COIN_RESELLER),
  SUPER_COIN_RESELLER("Super Coin Reseller Panel", 12, UserRole.SUPER_COIN_RESELLER)
}

enum class ActionPermission {
  VIEW,
  CREATE,
  EDIT,
  DELETE,
  APPROVE,
  REJECT,
  ASSIGN,
  EXPORT,
  MANAGE_PERMISSIONS
}

@Entity(tableName = "panel_configurations")
data class PanelConfigEntity(
  @PrimaryKey val id: String, // e.g. "OFFICIAL", "MANAGER", etc.
  val panelType: String, // enum name
  val displayName: String,
  val isEnabled: Boolean = true,
  val modulesJson: String, // JSON array of PanelModuleConfig
  val isPublished: Boolean = true,
  val version: Int = 1,
  val lastUpdatedBy: String = "Owner",
  val lastUpdatedAt: Long = System.currentTimeMillis()
)

data class PanelModuleConfig(
  val moduleId: String,
  val moduleName: String,
  val isEnabled: Boolean = true,
  val allowedActions: List<String> = listOf("VIEW"),
  val accessScope: String = "GLOBAL", // GLOBAL, ASSIGNED_ONLY, SELF_ONLY
  val maxLimit: Long = 0L // Optional limit (coins, hosts, etc.)
)

@Entity(tableName = "panel_templates")
data class PanelTemplateEntity(
  @PrimaryKey val id: String,
  val templateName: String,
  val panelType: String,
  val description: String,
  val modulesJson: String,
  val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "user_panel_assignments")
data class UserPanelAssignmentEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val userId: String,
  val userLivoId: Long,
  val userName: String,
  val userAvatar: String,
  val panelType: String, // OFFICIAL, MANAGER, etc.
  val roleName: String,
  val durationDays: Int, // -1 for permanent, 1, 7, 15, 30, 90
  val expiresAt: Long, // -1 for permanent, or timestamp
  val customPermissionsJson: String = "", // Override or subset of features
  val coinInventoryLimit: Long = 0L,
  val notes: String = "",
  val status: String = "ACTIVE", // ACTIVE, SUSPENDED, EXPIRED, REVOKED
  val assignedBy: String = "Owner",
  val assignedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "system_currency_settings")
data class SystemCurrencySettingsEntity(
  @PrimaryKey val id: String = "global_currency_settings",
  val referenceRateCoinsPerUsd: Long = 400000L,
  val diamondExchangeFeePercent: Int = 30,
  val exchangeOutputCoinsPer100Diamonds: Int = 70,
  val minExchangeDiamonds: Long = 100L,
  val maxDailyExchangeDiamonds: Long = 10000000L,
  val resellerDiscountPercent: Int = 5,
  val isExchangeEnabled: Boolean = true,
  val minWithdrawalDiamonds: Long = 500000L, // 500,000 Diamonds = $1.00 minimum
  val diamondsPerUsdWithdrawal: Long = 500000L,
  val isWithdrawalEnabled: Boolean = true,
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "payout_requests")
data class PayoutRequestEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val requestId: String, // e.g. "WD-20261012-XXXX"
  val userId: String,
  val userLivoId: Long,
  val userName: String,
  val userAvatar: String = "",
  val diamondsAmount: Long,
  val payoutUsdAmount: Double,
  val paymentMethod: String, // "JAZZCASH", "EASYPAISA", "BANK_TRANSFER", "COIN_RESELLER", "PAYPAL", "USDT_TRC20"
  val accountDetails: String,
  val status: String = "PENDING", // PENDING, ACCEPTED, REJECTED, PROCESSING, PAID, COMPLETED, CANCELLED, APPROVED
  val adminNote: String? = null,
  val processedAt: Long? = null,
  val createdAt: Long = System.currentTimeMillis(),
  val resellerId: String = "",
  val resellerUserId: String = "",
  val resellerLivoId: Long = 0L,
  val resellerName: String = "",
  val exchangeRate: Double = 0.0,
  val estimatedCashAmount: Double = 0.0,
  val currencyCode: String = "USD",
  val paymentProofUrl: String = "",
  val paymentTransactionId: String = "",
  val accountHolderName: String = "",
  val maskedAccountDetails: String = "",
  val settlementUpdatedAt: Long = 0L,
  val diamondRefunded: Boolean = false
)

// ============================================================================
// 15. Diamond & Exchange Transactions Ledger
// ============================================================================
@Entity(tableName = "diamond_transactions")
data class DiamondTransactionEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val transactionId: String,
  val userId: String,
  val amount: Long, // + for gift received, - for exchange
  val balanceBefore: Long,
  val balanceAfter: Long,
  val type: String, // "GIFT_REWARD", "EXCHANGE_DEBIT", "ADMIN_ADJUST"
  val referenceId: String? = null,
  val description: String,
  val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "exchange_transactions")
data class ExchangeTransactionEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val transactionId: String, // Idempotency reference
  val userId: String,
  val diamondsExchanged: Long,
  val feePercentage: Int, // e.g. 30
  val feeDiamondsEquivalent: Long, // 30% retained
  val coinsCredited: Long, // 70% credited
  val exchangeRateUsed: Double, // 0.70
  val status: String = "COMPLETED", // COMPLETED, FAILED, PENDING
  val timestamp: Long = System.currentTimeMillis()
)

// ============================================================================
// 16. Lucky Gift & Promotional Reward Pool
// ============================================================================
data class LuckyGiftItem(
  val id: String,
  val name: String,
  val coinPrice: Long, // e.g. 500 Coins
  val iconEmoji: String,
  val receiverDiamondReward: Long, // e.g. 100 Diamonds
  val platformCommissionCoins: Long, // e.g. 100 Coins
  val promotionalPoolAllocationCoins: Long, // e.g. 300 Coins
  val senderXpReward: Long, // e.g. 50 XP
  val charmPoints: Long, // e.g. 500 Charm
  val wealthPoints: Long, // e.g. 500 Wealth
  val animationDurationSec: Int = 3,
  val animationKey: String = "LUCKY_BURST",
  val isAvailable: Boolean = true
)

@Entity(tableName = "promotional_reward_pools")
data class PromotionalRewardPoolEntity(
  @PrimaryKey val id: String = "global_promo_pool",
  val totalBudgetCoins: Long = 5000000L,
  val allocatedCoins: Long = 0L,
  val remainingCoins: Long = 5000000L,
  val maxRewardPerUserCoins: Long = 50000L,
  val bonusXpMultiplier: Double = 1.2,
  val isActive: Boolean = true,
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "system_settings")
data class SystemSettingsEntity(
  @PrimaryKey val id: String = "current",
  val appName: String = "MILO",
  val maintenanceMode: Boolean = false,
  val maintenanceMessage: String = "MILO is currently undergoing scheduled maintenance. Please check back shortly.",
  val minSupportedVersionCode: Int = 1,
  val forceUpdateEnabled: Boolean = false,
  val forceUpdateMessage: String = "A newer version of MILO is required to continue.",
  val registrationEnabled: Boolean = true,
  val roomCreationEnabled: Boolean = true,
  val minLevelForRoomCreation: Int = 1,
  val globalChatEnabled: Boolean = true,
  val giftSendingEnabled: Boolean = true,
  val vipStoreEnabled: Boolean = true,
  val vipPurchaseEnabled: Boolean = true,
  val promotionalNotice: String = "",
  val announcementBannerText: String = "",
  val updatedBy: String = SUPER_OFFICIAL_ADMIN_LIVO_ID.toString(),
  val updatedAt: Long = System.currentTimeMillis()
)




