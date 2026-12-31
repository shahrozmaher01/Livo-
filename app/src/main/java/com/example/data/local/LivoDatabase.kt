package com.example.data.local

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.*

class Converters {
  @TypeConverter
  fun fromUserRole(value: UserRole): String = value.name

  @TypeConverter
  fun toUserRole(value: String): UserRole = runCatching { UserRole.valueOf(value) }.getOrDefault(UserRole.USER)

  @TypeConverter
  fun fromRoomCategory(value: RoomCategory): String = value.name

  @TypeConverter
  fun toRoomCategory(value: String): RoomCategory = runCatching { RoomCategory.valueOf(value) }.getOrDefault(RoomCategory.CHAT)
}

@Database(
  entities = [
    UserEntity::class,
    FollowEntity::class,
    RoomEntity::class,
    RoomParticipantEntity::class,
    RoomActivityLogEntity::class,
    RoomSeatEntity::class,
    RoomMessageEntity::class,
    ConversationEntity::class,
    PrivateMessageEntity::class,
    CoinWalletEntity::class,
    CoinTransactionEntity::class,
    GiftTransactionEntity::class,
    AgencyEntity::class,
    AgencyMemberEntity::class,
    UserInventoryEntity::class,
    NotificationEntity::class,
    ReportEntity::class,
    BlockEntity::class,
    AuditLogEntity::class,
    PanelConfigEntity::class,
    PanelTemplateEntity::class,
    UserPanelAssignmentEntity::class,
    SystemCurrencySettingsEntity::class,
    DiamondTransactionEntity::class,
    ExchangeTransactionEntity::class,
    PromotionalRewardPoolEntity::class,
    PayoutRequestEntity::class,
    RechargePackageEntity::class,
    DepartmentEntity::class,
    EnterprisePanelEntity::class,
    BdProfileEntity::class,
    HostProfileEntity::class,
    ResellerProfileEntity::class,
    FinancialLedgerEntity::class,
    CommissionPlanEntity::class,
    CommissionRecordEntity::class,
    WorkflowRequestEntity::class,
    LoginSessionEntity::class,
    InternalAnnouncementEntity::class,
    RoomMemberPermissionEntity::class,
    RoomSeatInvitationEntity::class,
    RoomSeatRequestEntity::class,
    RoomAnnouncementEntity::class,
    RoomEventEntity::class,
    RoomEventParticipantEntity::class,
    RoomBanRestrictionEntity::class,
    RoomJoinRequestEntity::class,
    RoomAudioSettingsEntity::class,
    RoomAppealEntity::class,
    VipLevelConfigEntity::class,
    VipPackageEntity::class,
    UserVipMembershipEntity::class,
    VipTransactionEntity::class,
    VipBenefitEntity::class,
    VipInventoryEntity::class,
    VipNotificationEntity::class,
    VipAdminLogEntity::class,
    CpProfileEntity::class,
    CpHistoryEntity::class,
    CpLevelConfigEntity::class,
    CpAdminLogEntity::class,
    HomeBannerEntity::class,
    BannerPermissionEntity::class,
    BannerAnalyticsEntity::class,
    BannerAuditLogEntity::class,
    ReelEntity::class,
    ReelCommentEntity::class,
    ReelLikeEntity::class,
    StoryEntity::class,
    StoryLikeEntity::class,
    StoryInteractionEntity::class,
    StorySystemConfigEntity::class,
    DynamicGiftEntity::class,
    GiftCategoryEntity::class,
    GiftSystemSettingsEntity::class,
    GiftPanelPermissionEntity::class,
    GiftPriceLogEntity::class,
    GiftDistributionEntity::class,
    RoomGameCatalogEntity::class,
    GameSystemSettingsEntity::class,
    GamePanelPermissionEntity::class,
    RoomGameSessionEntity::class,
    GameHistoryEntity::class,
    CpSystemConfigEntity::class,
    CustomFrameEntity::class,
    ChatBubbleEntity::class,
    SoundWaveEntity::class,
    CustomBadgeEntity::class,
    UserBadgeAssignmentEntity::class,
    UserDecorationOwnershipEntity::class,
    ManagedMediaEntity::class,
    GameModuleEntity::class,
    CustomEmojiEntity::class,
    ManagerRolePermissionEntity::class,
    UploadLogEntity::class,
    LevelTierConfigEntity::class,
    LevelSystemSettingsEntity::class,
    UserLevelProgressEntity::class,
    LevelHistoryEntryEntity::class,
    LevelRewardEntity::class,
    UserLevelRewardUnlockEntity::class,
    CoupleRequestEntity::class,
    CoupleRelationshipEntity::class,
    CoupleHistoryEntity::class,
    CouplePrivacyEntity::class,
    MentionEntity::class,
    RoomMuteStateEntity::class,
    AppThemePresetEntity::class,
    UserThemePreferencesEntity::class,
    AppLanguageEntity::class,
    TranslationEntryEntity::class,
    AuthSystemSettingsEntity::class,
    UserAuthMethodEntity::class,
    UserAuthSessionEntity::class,
    LoginAuditLogEntity::class,
    EntryEffectEntity::class,
    SystemSettingsEntity::class,
    GreedyCatPlayerStatsEntity::class,
    GreedyCatScoreRecordEntity::class,
    GreedyCatAchievementEntity::class,
    GreedyCatUserAchievementEntity::class,
    GreedyCatActiveRunEntity::class,
    FollowedRoomEntity::class,
    RecentRoomEntity::class,
    RoomMusicStateEntity::class,
    RoomMusicTrackEntity::class,
    PanelInvitationEntity::class,
    AdminTargetEntity::class,
    ReelModerationLogEntity::class,
    VipCeilingOverrideEntity::class,
    EmojiUsageStatEntity::class,
    RoomEmojiEventEntity::class,
    CpLevelDesignEntity::class,
    CpHeartEntity::class,
    CpCardDesignEntity::class,
    ProfileCardEntity::class,
    FloatingScreenEntity::class,
    AdminBadgeConfigEntity::class,
    ProfileVisitEntity::class,
    RolePermissionConfigEntity::class,
    RoleAssignmentRecordEntity::class,
    RoleAssetEntity::class,
    AssistantOfficialAccountEntity::class,
    RoleAssetInventoryEntity::class,
    AssetDeliveryRecordEntity::class,
    AssetDraftEntity::class,
    RoleAssetCategoryEntity::class,
    RoleActivityLogEntity::class,
    CoinProfitRecordEntity::class,
    LuckyGiftTransactionEntity::class,
    GameProfitTransactionEntity::class,
    VipPurchaseEntity::class,
    StorePurchaseEntity::class,
    OfficialRewardHistoryEntity::class,
    RocketLaunchTransactionEntity::class,
    RegionChangeHistoryEntity::class
  ],
  version = 26,
  exportSchema = false
)
@TypeConverters(Converters::class)

abstract class LivoDatabase : RoomDatabase() {
  abstract fun userDao(): UserDao
  abstract fun roomDao(): RoomDao
  abstract fun messageDao(): MessageDao
  abstract fun walletDao(): WalletDao
  abstract fun socialDao(): SocialDao
  abstract fun panelDao(): PanelDao
  abstract fun enterpriseDao(): EnterpriseDao
  abstract fun roomAdvancedDao(): RoomAdvancedDao
  abstract fun growthAndBannerDao(): GrowthAndBannerDao
  abstract fun mediaStoriesDao(): MediaStoriesDao
  abstract fun giftSystemDao(): GiftSystemDao
  abstract fun roomGamesDao(): RoomGamesDao
  abstract fun greedyCatDao(): GreedyCatDao
  abstract fun platformUpgradeDao(): ManagerAndPlatformDao
  abstract fun followedRecentRoomDao(): FollowedRecentRoomDao
  abstract fun roomMusicDao(): RoomMusicDao
  abstract fun enterpriseUpgradeDao(): EnterpriseUpgradeDao
  abstract fun emojiDao(): EmojiDao
  abstract fun roleBasedAssetDao(): RoleBasedAssetDao
  abstract fun coinEconomyDao(): CoinEconomyDao
  abstract fun regionDao(): RegionDao

  companion object {
    @Volatile
    private var INSTANCE: LivoDatabase? = null

    val MIGRATION_4_5 = object : Migration(4, 5) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE rooms ADD COLUMN status TEXT NOT NULL DEFAULT 'ACTIVE'")
        db.execSQL("ALTER TABLE rooms ADD COLUMN occupiedSeatsCount INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE rooms ADD COLUMN lastHeartbeatAt INTEGER NOT NULL DEFAULT 0")

        db.execSQL("ALTER TABLE gift_transactions ADD COLUMN transactionId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE gift_transactions ADD COLUMN diamondReward INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE gift_transactions ADD COLUMN status TEXT NOT NULL DEFAULT 'COMPLETED'")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `room_participants` (
            `roomId` TEXT NOT NULL,
            `userId` TEXT NOT NULL,
            `userLivoId` INTEGER NOT NULL,
            `userName` TEXT NOT NULL,
            `userAvatar` TEXT NOT NULL,
            `joinedAt` INTEGER NOT NULL,
            `lastHeartbeatAt` INTEGER NOT NULL,
            `isConnected` INTEGER NOT NULL,
            PRIMARY KEY(`roomId`, `userId`)
          )
          """.trimIndent()
        )

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `room_activity_logs` (
            `id` TEXT NOT NULL,
            `roomId` TEXT NOT NULL,
            `roomNumber` INTEGER NOT NULL,
            `roomTitle` TEXT NOT NULL,
            `hostUserId` TEXT NOT NULL,
            `participantUserId` TEXT NOT NULL,
            `activityType` TEXT NOT NULL,
            `durationSeconds` INTEGER NOT NULL,
            `points` INTEGER NOT NULL,
            `startedAt` INTEGER NOT NULL,
            `endedAt` INTEGER NOT NULL,
            `isVerified` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
      }
    }

    val MIGRATION_5_6 = object : Migration(5, 6) {
      override fun migrate(db: SupportSQLiteDatabase) {
        // Extend existing tables non-destructively
        db.execSQL("ALTER TABLE agencies ADD COLUMN ownerLivoId INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE agencies ADD COLUMN bdId TEXT")
        db.execSQL("ALTER TABLE agencies ADD COLUMN logoUrl TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE agencies ADD COLUMN status TEXT NOT NULL DEFAULT 'ACTIVE'")
        db.execSQL("ALTER TABLE agencies ADD COLUMN validityDays INTEGER NOT NULL DEFAULT -1")
        db.execSQL("ALTER TABLE agencies ADD COLUMN expiresAt INTEGER NOT NULL DEFAULT -1")

        db.execSQL("ALTER TABLE agency_members ADD COLUMN status TEXT NOT NULL DEFAULT 'ACTIVE'")
        db.execSQL("ALTER TABLE agency_members ADD COLUMN leftAt INTEGER")
        db.execSQL("ALTER TABLE agency_members ADD COLUMN transferredToAgencyId TEXT")

        db.execSQL("ALTER TABLE audit_logs ADD COLUMN actorRole TEXT NOT NULL DEFAULT 'SYSTEM'")
        db.execSQL("ALTER TABLE audit_logs ADD COLUMN relatedAccountId TEXT")
        db.execSQL("ALTER TABLE audit_logs ADD COLUMN previousValue TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE audit_logs ADD COLUMN newValue TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE audit_logs ADD COLUMN reason TEXT NOT NULL DEFAULT ''")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `departments` (
            `id` TEXT NOT NULL,
            `name` TEXT NOT NULL,
            `code` TEXT NOT NULL,
            `managerUserId` TEXT,
            `status` TEXT NOT NULL,
            `createdAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `enterprise_panels` (
            `panelId` TEXT NOT NULL,
            `accountId` TEXT NOT NULL,
            `userId` TEXT NOT NULL,
            `userLivoId` INTEGER NOT NULL,
            `userName` TEXT NOT NULL,
            `userAvatar` TEXT NOT NULL,
            `parentPanelId` TEXT,
            `parentUserId` TEXT,
            `departmentId` TEXT NOT NULL,
            `panelType` TEXT NOT NULL,
            `hierarchyLevel` INTEGER NOT NULL,
            `permissionsCsv` TEXT NOT NULL,
            `createdAt` INTEGER NOT NULL,
            `expiresAt` INTEGER NOT NULL,
            `durationDays` INTEGER NOT NULL,
            `status` TEXT NOT NULL,
            `maxAccountLimit` INTEGER NOT NULL,
            `coinInventoryLimit` INTEGER NOT NULL,
            `expiryWarningSent` INTEGER NOT NULL,
            `notes` TEXT NOT NULL,
            `createdBy` TEXT NOT NULL,
            PRIMARY KEY(`panelId`)
          )
          """.trimIndent()
        )

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `bd_profiles` (
            `bdId` TEXT NOT NULL,
            `userId` TEXT NOT NULL,
            `userLivoId` INTEGER NOT NULL,
            `name` TEXT NOT NULL,
            `panelId` TEXT NOT NULL,
            `isLeader` INTEGER NOT NULL,
            `leaderUserId` TEXT,
            `assignedAdminUserId` TEXT,
            `departmentId` TEXT NOT NULL,
            `status` TEXT NOT NULL,
            `pendingCommission` INTEGER NOT NULL,
            `approvedCommission` INTEGER NOT NULL,
            `totalPaidOut` INTEGER NOT NULL,
            `createdAt` INTEGER NOT NULL,
            PRIMARY KEY(`bdId`)
          )
          """.trimIndent()
        )

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `host_profiles` (
            `hostUserId` TEXT NOT NULL,
            `hostLivoId` INTEGER NOT NULL,
            `hostName` TEXT NOT NULL,
            `agencyId` TEXT,
            `bdId` TEXT,
            `panelId` TEXT,
            `status` TEXT NOT NULL,
            `pendingEarnings` INTEGER NOT NULL,
            `approvedEarnings` INTEGER NOT NULL,
            `paidOutEarnings` INTEGER NOT NULL,
            `joinedAt` INTEGER NOT NULL,
            PRIMARY KEY(`hostUserId`)
          )
          """.trimIndent()
        )

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `reseller_profiles` (
            `resellerId` TEXT NOT NULL,
            `userId` TEXT NOT NULL,
            `userLivoId` INTEGER NOT NULL,
            `name` TEXT NOT NULL,
            `panelId` TEXT NOT NULL,
            `isSuperReseller` INTEGER NOT NULL,
            `parentResellerUserId` TEXT,
            `assignedAdminUserId` TEXT,
            `status` TEXT NOT NULL,
            `assignedCoinLimit` INTEGER NOT NULL,
            `availableCoinInventory` INTEGER NOT NULL,
            `totalDistributedCoins` INTEGER NOT NULL,
            `successfulOrders` INTEGER NOT NULL,
            `pendingOrders` INTEGER NOT NULL,
            `failedOrders` INTEGER NOT NULL,
            `reversedOrders` INTEGER NOT NULL,
            `createdAt` INTEGER NOT NULL,
            PRIMARY KEY(`resellerId`)
          )
          """.trimIndent()
        )

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `financial_ledger` (
            `id` TEXT NOT NULL,
            `transactionId` TEXT NOT NULL,
            `senderId` TEXT NOT NULL,
            `senderBucket` TEXT NOT NULL,
            `receiverId` TEXT NOT NULL,
            `receiverBucket` TEXT NOT NULL,
            `amount` INTEGER NOT NULL,
            `currencyType` TEXT NOT NULL,
            `transactionType` TEXT NOT NULL,
            `status` TEXT NOT NULL,
            `source` TEXT NOT NULL,
            `relatedRoomId` TEXT,
            `approvedById` TEXT,
            `approvalNote` TEXT NOT NULL,
            `timestamp` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `commission_plans` (
            `id` TEXT NOT NULL,
            `planName` TEXT NOT NULL,
            `targetRole` TEXT NOT NULL,
            `isPercentage` INTEGER NOT NULL,
            `rateValue` REAL NOT NULL,
            `applicableActivity` TEXT NOT NULL,
            `effectiveDate` INTEGER NOT NULL,
            `expiryDate` INTEGER NOT NULL,
            `approvalAuthority` TEXT NOT NULL,
            `status` TEXT NOT NULL,
            `createdBy` TEXT NOT NULL,
            `createdAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `commission_records` (
            `id` TEXT NOT NULL,
            `sourceTransactionId` TEXT NOT NULL,
            `beneficiaryUserId` TEXT NOT NULL,
            `beneficiaryLivoId` INTEGER NOT NULL,
            `beneficiaryRole` TEXT NOT NULL,
            `planId` TEXT NOT NULL,
            `planName` TEXT NOT NULL,
            `baseAmount` INTEGER NOT NULL,
            `commissionAmount` INTEGER NOT NULL,
            `status` TEXT NOT NULL,
            `approvedById` TEXT,
            `createdAt` INTEGER NOT NULL,
            `settledAt` INTEGER,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `workflow_requests` (
            `id` TEXT NOT NULL,
            `requestCode` TEXT NOT NULL,
            `requestType` TEXT NOT NULL,
            `requesterId` TEXT NOT NULL,
            `requesterLivoId` INTEGER NOT NULL,
            `requesterName` TEXT NOT NULL,
            `requesterRole` TEXT NOT NULL,
            `assignedReviewerId` TEXT,
            `reviewerRole` TEXT NOT NULL,
            `targetEntityId` TEXT NOT NULL,
            `targetLabel` TEXT NOT NULL,
            `amount` INTEGER NOT NULL,
            `payloadJson` TEXT NOT NULL,
            `status` TEXT NOT NULL,
            `reviewNotes` TEXT NOT NULL,
            `approvalHistoryJson` TEXT NOT NULL,
            `createdAt` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `login_sessions` (
            `id` TEXT NOT NULL,
            `userId` TEXT NOT NULL,
            `userLivoId` INTEGER NOT NULL,
            `email` TEXT NOT NULL,
            `deviceModel` TEXT NOT NULL,
            `clientIp` TEXT NOT NULL,
            `isSuccess` INTEGER NOT NULL,
            `failureReason` TEXT,
            `isCurrent` INTEGER NOT NULL,
            `loginAt` INTEGER NOT NULL,
            `lastActiveAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `internal_announcements` (
            `id` TEXT NOT NULL,
            `title` TEXT NOT NULL,
            `content` TEXT NOT NULL,
            `targetRole` TEXT NOT NULL,
            `senderId` TEXT NOT NULL,
            `senderName` TEXT NOT NULL,
            `createdAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
      }
    }

    val MIGRATION_6_7 = object : Migration(6, 7) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE rooms ADD COLUMN popularityScore INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE rooms ADD COLUMN roomLevel INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE rooms ADD COLUMN themeId TEXT NOT NULL DEFAULT 'SPACE'")
        db.execSQL("ALTER TABLE rooms ADD COLUMN wallpaperEffect TEXT NOT NULL DEFAULT 'STARFIELD'")
        db.execSQL("ALTER TABLE rooms ADD COLUMN seatStyle TEXT NOT NULL DEFAULT 'CIRCLE_NEON'")
        db.execSQL("ALTER TABLE rooms ADD COLUMN accessType TEXT NOT NULL DEFAULT 'PUBLIC'")
        db.execSQL("ALTER TABLE rooms ADD COLUMN passwordHash TEXT")
        db.execSQL("ALTER TABLE rooms ADD COLUMN isChatEnabled INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE rooms ADD COLUMN slowModeSeconds INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE rooms ADD COLUMN chatRestriction TEXT NOT NULL DEFAULT 'ALL'")
        db.execSQL("ALTER TABLE rooms ADD COLUMN reopenedAt INTEGER NOT NULL DEFAULT 0")

        db.execSQL("ALTER TABLE room_seats ADD COLUMN isHostOrModMuted INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE room_seats ADD COLUMN lastSpokeAt INTEGER NOT NULL DEFAULT 0")

        db.execSQL("ALTER TABLE room_messages ADD COLUMN replyToMessageId TEXT")
        db.execSQL("ALTER TABLE room_messages ADD COLUMN replyToSenderName TEXT")
        db.execSQL("ALTER TABLE room_messages ADD COLUMN replyToPreview TEXT")
        db.execSQL("ALTER TABLE room_messages ADD COLUMN mentionedUserId TEXT")
        db.execSQL("ALTER TABLE room_messages ADD COLUMN stickerCode TEXT")
        db.execSQL("ALTER TABLE room_messages ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE room_messages ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")

        db.execSQL("ALTER TABLE reports ADD COLUMN appealText TEXT")
        db.execSQL("ALTER TABLE reports ADD COLUMN appealStatus TEXT NOT NULL DEFAULT 'NONE'")
        db.execSQL("ALTER TABLE reports ADD COLUMN reviewedById TEXT")
        db.execSQL("ALTER TABLE reports ADD COLUMN resolutionNote TEXT")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `room_role_permissions` (
            `roomId` TEXT NOT NULL,
            `userId` TEXT NOT NULL,
            `userLivoId` INTEGER NOT NULL,
            `userName` TEXT NOT NULL,
            `userAvatar` TEXT NOT NULL,
            `roomRole` TEXT NOT NULL,
            `permissionsCsv` TEXT NOT NULL,
            `assignedById` TEXT NOT NULL,
            `assignedAt` INTEGER NOT NULL,
            PRIMARY KEY(`roomId`, `userId`)
          )
          """.trimIndent()
        )

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `room_seat_invitations` (
            `id` TEXT NOT NULL,
            `roomId` TEXT NOT NULL,
            `seatIndex` INTEGER NOT NULL,
            `inviterId` TEXT NOT NULL,
            `inviterName` TEXT NOT NULL,
            `inviteeId` TEXT NOT NULL,
            `inviteeName` TEXT NOT NULL,
            `status` TEXT NOT NULL,
            `createdAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `room_seat_requests` (
            `id` TEXT NOT NULL,
            `roomId` TEXT NOT NULL,
            `seatIndex` INTEGER NOT NULL,
            `requesterId` TEXT NOT NULL,
            `requesterLivoId` INTEGER NOT NULL,
            `requesterName` TEXT NOT NULL,
            `requesterAvatar` TEXT NOT NULL,
            `status` TEXT NOT NULL,
            `createdAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `room_announcements` (
            `id` TEXT NOT NULL,
            `roomId` TEXT NOT NULL,
            `title` TEXT NOT NULL,
            `content` TEXT NOT NULL,
            `authorId` TEXT NOT NULL,
            `authorName` TEXT NOT NULL,
            `isPinned` INTEGER NOT NULL,
            `isVisibleToAll` INTEGER NOT NULL,
            `createdAt` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `room_events` (
            `id` TEXT NOT NULL,
            `roomId` TEXT NOT NULL,
            `roomTitle` TEXT NOT NULL,
            `title` TEXT NOT NULL,
            `description` TEXT NOT NULL,
            `scheduledAt` INTEGER NOT NULL,
            `creatorId` TEXT NOT NULL,
            `creatorName` TEXT NOT NULL,
            `status` TEXT NOT NULL,
            `rsvpCount` INTEGER NOT NULL,
            `createdAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `room_event_participants` (
            `eventId` TEXT NOT NULL,
            `roomId` TEXT NOT NULL,
            `userId` TEXT NOT NULL,
            `userName` TEXT NOT NULL,
            `joinedAt` INTEGER NOT NULL,
            PRIMARY KEY(`eventId`, `userId`)
          )
          """.trimIndent()
        )

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `room_bans` (
            `roomId` TEXT NOT NULL,
            `userId` TEXT NOT NULL,
            `userLivoId` INTEGER NOT NULL,
            `userName` TEXT NOT NULL,
            `restrictionType` TEXT NOT NULL,
            `reason` TEXT NOT NULL,
            `restrictedById` TEXT NOT NULL,
            `restrictedByName` TEXT NOT NULL,
            `expiresAt` INTEGER NOT NULL,
            `createdAt` INTEGER NOT NULL,
            PRIMARY KEY(`roomId`, `userId`)
          )
          """.trimIndent()
        )

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `room_join_requests` (
            `roomId` TEXT NOT NULL,
            `userId` TEXT NOT NULL,
            `userLivoId` INTEGER NOT NULL,
            `userName` TEXT NOT NULL,
            `userAvatar` TEXT NOT NULL,
            `message` TEXT NOT NULL,
            `status` TEXT NOT NULL,
            `createdAt` INTEGER NOT NULL,
            `reviewedById` TEXT,
            PRIMARY KEY(`roomId`, `userId`)
          )
          """.trimIndent()
        )

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `room_audio_settings` (
            `userId` TEXT NOT NULL,
            `isSpeakerOn` INTEGER NOT NULL,
            `masterVolume` INTEGER NOT NULL,
            `voiceVolume` INTEGER NOT NULL,
            `bgmVolume` INTEGER NOT NULL,
            `soundEffectsEnabled` INTEGER NOT NULL,
            `giftSoundEnabled` INTEGER NOT NULL,
            `joinSoundEnabled` INTEGER NOT NULL,
            `noiseSuppressionEnabled` INTEGER NOT NULL,
            `echoCancellationEnabled` INTEGER NOT NULL,
            `micInputDeviceId` INTEGER NOT NULL,
            `audioOutputDeviceId` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`userId`)
          )
          """.trimIndent()
        )

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `room_appeals` (
            `id` TEXT NOT NULL,
            `roomId` TEXT NOT NULL,
            `userId` TEXT NOT NULL,
            `userName` TEXT NOT NULL,
            `restrictionType` TEXT NOT NULL,
            `appealReason` TEXT NOT NULL,
            `status` TEXT NOT NULL,
            `reviewedById` TEXT,
            `resolutionNote` TEXT,
            `createdAt` INTEGER NOT NULL,
            `resolvedAt` INTEGER,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
      }
    }

    val MIGRATION_7_8 = object : Migration(7, 8) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `vip_levels` (
            `level` INTEGER NOT NULL,
            `name` TEXT NOT NULL,
            `tagLabel` TEXT NOT NULL,
            `subtitle` TEXT NOT NULL,
            `base30DayCoins` INTEGER NOT NULL,
            `primaryColorHex` INTEGER NOT NULL,
            `secondaryColorHex` INTEGER NOT NULL,
            `glowColorHex` INTEGER NOT NULL,
            `nameColorHex` INTEGER NOT NULL,
            `badgeIcon` TEXT NOT NULL,
            `frameName` TEXT NOT NULL,
            `entranceStyle` TEXT NOT NULL,
            `benefitsSummary` TEXT NOT NULL,
            `isEnabled` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`level`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `vip_packages` (
            `id` TEXT NOT NULL,
            `vipLevel` INTEGER NOT NULL,
            `durationDays` INTEGER NOT NULL,
            `label` TEXT NOT NULL,
            `coinPrice` INTEGER NOT NULL,
            `discountPercent` INTEGER NOT NULL,
            `isPopular` INTEGER NOT NULL,
            `isEnabled` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `user_vip_memberships` (
            `userId` TEXT NOT NULL,
            `userLivoId` INTEGER NOT NULL,
            `vipLevel` INTEGER NOT NULL,
            `status` TEXT NOT NULL,
            `startedAt` INTEGER NOT NULL,
            `expiresAt` INTEGER NOT NULL,
            `lastPackageDurationDays` INTEGER NOT NULL,
            `lastPaidCoins` INTEGER NOT NULL,
            `showEntryAnimation` INTEGER NOT NULL,
            `showBadgeInRooms` INTEGER NOT NULL,
            `grantedByAdminId` TEXT,
            `expiryWarningSent` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`userId`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `vip_transactions` (
            `id` TEXT NOT NULL,
            `transactionId` TEXT NOT NULL,
            `userId` TEXT NOT NULL,
            `userLivoId` INTEGER NOT NULL,
            `vipLevel` INTEGER NOT NULL,
            `actionType` TEXT NOT NULL,
            `durationDays` INTEGER NOT NULL,
            `grossCoins` INTEGER NOT NULL,
            `proratedCreditCoins` INTEGER NOT NULL,
            `netCoinsCharged` INTEGER NOT NULL,
            `status` TEXT NOT NULL,
            `notes` TEXT NOT NULL,
            `timestamp` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `vip_benefits` (
            `id` TEXT NOT NULL,
            `vipLevel` INTEGER NOT NULL,
            `title` TEXT NOT NULL,
            `description` TEXT NOT NULL,
            `iconEmoji` TEXT NOT NULL,
            `sortOrder` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `vip_inventory` (
            `userId` TEXT NOT NULL,
            `itemId` TEXT NOT NULL,
            `vipLevel` INTEGER NOT NULL,
            `itemName` TEXT NOT NULL,
            `itemCategory` TEXT NOT NULL,
            `previewEmoji` TEXT NOT NULL,
            `isEquipped` INTEGER NOT NULL,
            `unlockedAt` INTEGER NOT NULL,
            `expiresAt` INTEGER NOT NULL,
            PRIMARY KEY(`userId`, `itemId`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `vip_notifications` (
            `id` TEXT NOT NULL,
            `userId` TEXT NOT NULL,
            `vipLevel` INTEGER NOT NULL,
            `title` TEXT NOT NULL,
            `message` TEXT NOT NULL,
            `notificationType` TEXT NOT NULL,
            `isRead` INTEGER NOT NULL,
            `timestamp` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `vip_admin_logs` (
            `id` TEXT NOT NULL,
            `adminUserId` TEXT NOT NULL,
            `adminName` TEXT NOT NULL,
            `targetUserId` TEXT,
            `targetLivoId` INTEGER,
            `action` TEXT NOT NULL,
            `previousValue` TEXT NOT NULL,
            `newValue` TEXT NOT NULL,
            `reason` TEXT NOT NULL,
            `timestamp` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `cp_profiles` (
            `userId` TEXT NOT NULL,
            `userLivoId` INTEGER NOT NULL,
            `userName` TEXT NOT NULL,
            `userAvatar` TEXT NOT NULL,
            `totalCpPoints` INTEGER NOT NULL,
            `cpLevel` INTEGER NOT NULL,
            `giftCpPoints` INTEGER NOT NULL,
            `luckyGiftCpPoints` INTEGER NOT NULL,
            `adminAdjustmentPoints` INTEGER NOT NULL,
            `lastLevelUpAt` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`userId`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `cp_history` (
            `id` TEXT NOT NULL,
            `receiverUserId` TEXT NOT NULL,
            `receiverLivoId` INTEGER NOT NULL,
            `senderUserId` TEXT NOT NULL,
            `senderName` TEXT NOT NULL,
            `giftTransactionId` TEXT NOT NULL,
            `giftId` TEXT NOT NULL,
            `giftName` TEXT NOT NULL,
            `giftCoinValue` INTEGER NOT NULL,
            `cpEarned` INTEGER NOT NULL,
            `levelBefore` INTEGER NOT NULL,
            `levelAfter` INTEGER NOT NULL,
            `sourceType` TEXT NOT NULL,
            `timestamp` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `cp_level_configs` (
            `level` INTEGER NOT NULL,
            `title` TEXT NOT NULL,
            `minCpThreshold` INTEGER NOT NULL,
            `badgeColorHex` INTEGER NOT NULL,
            `accentColorHex` INTEGER NOT NULL,
            `badgeEmoji` TEXT NOT NULL,
            `perksDescription` TEXT NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`level`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `cp_admin_logs` (
            `id` TEXT NOT NULL,
            `adminUserId` TEXT NOT NULL,
            `adminName` TEXT NOT NULL,
            `adminRole` TEXT NOT NULL,
            `action` TEXT NOT NULL,
            `targetUserId` TEXT,
            `targetLivoId` INTEGER,
            `previousValue` TEXT NOT NULL,
            `newValue` TEXT NOT NULL,
            `reason` TEXT NOT NULL,
            `timestamp` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `home_banners` (
            `id` TEXT NOT NULL,
            `title` TEXT NOT NULL,
            `subtitle` TEXT NOT NULL,
            `badgeText` TEXT NOT NULL,
            `imageUrl` TEXT NOT NULL,
            `primaryColorHex` INTEGER NOT NULL,
            `secondaryColorHex` INTEGER NOT NULL,
            `actionType` TEXT NOT NULL,
            `targetValue` TEXT NOT NULL,
            `priorityOrder` INTEGER NOT NULL,
            `isEnabled` INTEGER NOT NULL,
            `startTime` INTEGER NOT NULL,
            `endTime` INTEGER NOT NULL,
            `clickCount` INTEGER NOT NULL,
            `impressionCount` INTEGER NOT NULL,
            `createdByUserId` TEXT NOT NULL,
            `createdByName` TEXT NOT NULL,
            `createdAt` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `banner_permissions` (
            `userId` TEXT NOT NULL,
            `userLivoId` INTEGER NOT NULL,
            `userName` TEXT NOT NULL,
            `canManageBanners` INTEGER NOT NULL,
            `grantedByUserId` TEXT NOT NULL,
            `grantedByName` TEXT NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`userId`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `banner_analytics` (
            `id` TEXT NOT NULL,
            `bannerId` TEXT NOT NULL,
            `userId` TEXT NOT NULL,
            `eventType` TEXT NOT NULL,
            `timestamp` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `banner_audit_logs` (
            `id` TEXT NOT NULL,
            `actorUserId` TEXT NOT NULL,
            `actorName` TEXT NOT NULL,
            `actorRole` TEXT NOT NULL,
            `action` TEXT NOT NULL,
            `bannerId` TEXT,
            `targetUserId` TEXT,
            `details` TEXT NOT NULL,
            `timestamp` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
      }
    }

    val MIGRATION_8_9 = object : Migration(8, 9) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE rooms ADD COLUMN areGamesEnabled INTEGER NOT NULL DEFAULT 1")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `reels` (
            `id` TEXT NOT NULL,
            `creatorId` TEXT NOT NULL,
            `creatorName` TEXT NOT NULL,
            `creatorAvatar` TEXT NOT NULL,
            `coverDrawableName` TEXT NOT NULL,
            `videoUri` TEXT NOT NULL,
            `mediaAssetId` TEXT NOT NULL,
            `thumbnailUrl` TEXT NOT NULL,
            `mediaType` TEXT NOT NULL,
            `aspectRatio` REAL NOT NULL,
            `caption` TEXT NOT NULL,
            `hashtags` TEXT NOT NULL,
            `musicTitle` TEXT NOT NULL,
            `durationSec` INTEGER NOT NULL,
            `viewsCount` INTEGER NOT NULL,
            `likesCount` INTEGER NOT NULL,
            `commentsCount` INTEGER NOT NULL,
            `sharesCount` INTEGER NOT NULL,
            `isLiked` INTEGER NOT NULL,
            `isSaved` INTEGER NOT NULL,
            `isFollowing` INTEGER NOT NULL,
            `privacy` TEXT NOT NULL,
            `createdAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `reel_comments` (
            `id` TEXT NOT NULL,
            `reelId` TEXT NOT NULL,
            `userId` TEXT NOT NULL,
            `userName` TEXT NOT NULL,
            `userAvatar` TEXT NOT NULL,
            `content` TEXT NOT NULL,
            `likesCount` INTEGER NOT NULL,
            `isLiked` INTEGER NOT NULL,
            `timestamp` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `stories` (
            `id` TEXT NOT NULL,
            `userId` TEXT NOT NULL,
            `userName` TEXT NOT NULL,
            `userAvatar` TEXT NOT NULL,
            `mediaDrawableName` TEXT NOT NULL,
            `mediaUrl` TEXT NOT NULL,
            `mediaAssetId` TEXT NOT NULL,
            `thumbnailUrl` TEXT NOT NULL,
            `mediaType` TEXT NOT NULL,
            `extraMediaJson` TEXT NOT NULL,
            `durationSec` INTEGER NOT NULL,
            `caption` TEXT NOT NULL,
            `privacy` TEXT NOT NULL,
            `viewsCount` INTEGER NOT NULL,
            `reactionsCount` INTEGER NOT NULL,
            `isViewed` INTEGER NOT NULL,
            `isMine` INTEGER NOT NULL,
            `isDeleted` INTEGER NOT NULL,
            `expiresAt` INTEGER NOT NULL,
            `createdAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `story_interactions` (
            `id` TEXT NOT NULL,
            `storyId` TEXT NOT NULL,
            `storyOwnerId` TEXT NOT NULL,
            `actorId` TEXT NOT NULL,
            `actorName` TEXT NOT NULL,
            `actorAvatar` TEXT NOT NULL,
            `interactionType` TEXT NOT NULL,
            `payload` TEXT NOT NULL,
            `createdAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `story_config` (
            `id` TEXT NOT NULL,
            `isStoriesEnabled` INTEGER NOT NULL,
            `defaultExpiryHours` INTEGER NOT NULL,
            `maxVideoSeconds` INTEGER NOT NULL,
            `maxImageSizeMb` INTEGER NOT NULL,
            `maxVideoSizeMb` INTEGER NOT NULL,
            `updatedBy` TEXT NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `dynamic_gifts` (
            `id` TEXT NOT NULL,
            `name` TEXT NOT NULL,
            `description` TEXT NOT NULL,
            `categoryId` TEXT NOT NULL,
            `categoryName` TEXT NOT NULL,
            `giftType` TEXT NOT NULL,
            `coinPrice` INTEGER NOT NULL,
            `receiverDiamondReward` INTEGER NOT NULL,
            `platformCommissionCoins` INTEGER NOT NULL,
            `promotionalPoolAllocationCoins` INTEGER NOT NULL,
            `senderXpReward` INTEGER NOT NULL,
            `charmPoints` INTEGER NOT NULL,
            `wealthPoints` INTEGER NOT NULL,
            `iconEmoji` TEXT NOT NULL,
            `iconUrl` TEXT NOT NULL,
            `thumbnailUrl` TEXT NOT NULL,
            `animationType` TEXT NOT NULL,
            `animationDurationSec` INTEGER NOT NULL,
            `hasSoundEffect` INTEGER NOT NULL,
            `sortOrder` INTEGER NOT NULL,
            `status` TEXT NOT NULL,
            `isAvailable` INTEGER NOT NULL,
            `showInStore` INTEGER NOT NULL,
            `allowSendingInRooms` INTEGER NOT NULL,
            `allowSendingInChat` INTEGER NOT NULL,
            `allowSendingInProfile` INTEGER NOT NULL,
            `allowSendingInMoments` INTEGER NOT NULL,
            `allowSendingInLive` INTEGER NOT NULL,
            `isSeasonalEvent` INTEGER NOT NULL,
            `requiredVipLevel` INTEGER NOT NULL,
            `updatedBy` TEXT NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            `createdAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `gift_categories` (
            `id` TEXT NOT NULL,
            `name` TEXT NOT NULL,
            `iconEmoji` TEXT NOT NULL,
            `sortOrder` INTEGER NOT NULL,
            `isEnabled` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `gift_system_settings` (
            `id` TEXT NOT NULL,
            `isStoreEnabled` INTEGER NOT NULL,
            `isGiftSendingEnabled` INTEGER NOT NULL,
            `isGiftAnimationsEnabled` INTEGER NOT NULL,
            `isFreeGiftDistributionEnabled` INTEGER NOT NULL,
            `globalRoomGiftEnabled` INTEGER NOT NULL,
            `globalChatGiftEnabled` INTEGER NOT NULL,
            `globalProfileGiftEnabled` INTEGER NOT NULL,
            `globalMomentsGiftEnabled` INTEGER NOT NULL,
            `globalLiveGiftEnabled` INTEGER NOT NULL,
            `updatedBy` TEXT NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `gift_permissions` (
            `panelType` TEXT NOT NULL,
            `canViewAnalytics` INTEGER NOT NULL,
            `canCreateGift` INTEGER NOT NULL,
            `canEditPrice` INTEGER NOT NULL,
            `canPublishOrDisable` INTEGER NOT NULL,
            `canDeleteGift` INTEGER NOT NULL,
            `canManageCategories` INTEGER NOT NULL,
            `canSendFreeGifts` INTEGER NOT NULL,
            `canSendEventGifts` INTEGER NOT NULL,
            `canToggleLocations` INTEGER NOT NULL,
            `maxDailyFreeCoinsLimit` INTEGER NOT NULL,
            `updatedBy` TEXT NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`panelType`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `gift_price_logs` (
            `id` TEXT NOT NULL,
            `giftId` TEXT NOT NULL,
            `giftName` TEXT NOT NULL,
            `adminUserId` TEXT NOT NULL,
            `adminName` TEXT NOT NULL,
            `oldPrice` INTEGER NOT NULL,
            `newPrice` INTEGER NOT NULL,
            `reason` TEXT NOT NULL,
            `timestamp` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `gift_distributions` (
            `id` TEXT NOT NULL,
            `adminUserId` TEXT NOT NULL,
            `adminName` TEXT NOT NULL,
            `adminPanelType` TEXT NOT NULL,
            `targetUserId` TEXT NOT NULL,
            `targetLivoId` INTEGER NOT NULL,
            `targetUserName` TEXT NOT NULL,
            `giftId` TEXT NOT NULL,
            `giftName` TEXT NOT NULL,
            `quantity` INTEGER NOT NULL,
            `unitCoinValue` INTEGER NOT NULL,
            `distributionType` TEXT NOT NULL,
            `reason` TEXT NOT NULL,
            `status` TEXT NOT NULL,
            `timestamp` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `room_games` (
            `gameId` TEXT NOT NULL,
            `name` TEXT NOT NULL,
            `description` TEXT NOT NULL,
            `category` TEXT NOT NULL,
            `iconEmoji` TEXT NOT NULL,
            `minPlayers` INTEGER NOT NULL,
            `maxPlayers` INTEGER NOT NULL,
            `isEnabledByOfficial` INTEGER NOT NULL,
            `isFreePlay` INTEGER NOT NULL,
            `entryCostCoins` INTEGER NOT NULL,
            `rewardEnabled` INTEGER NOT NULL,
            `rewardCoinsPerWin` INTEGER NOT NULL,
            `rewardXpPerPlay` INTEGER NOT NULL,
            `dailyPlayLimit` INTEGER NOT NULL,
            `sortOrder` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`gameId`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `game_settings` (
            `id` TEXT NOT NULL,
            `isGamesMasterEnabled` INTEGER NOT NULL,
            `allowRoomOwnersEnableDisable` INTEGER NOT NULL,
            `isRewardsEnabled` INTEGER NOT NULL,
            `maxDailyRewardCoinsPerUser` INTEGER NOT NULL,
            `maxDailyGamesPerRoom` INTEGER NOT NULL,
            `updatedBy` TEXT NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `game_permissions` (
            `panelType` TEXT NOT NULL,
            `canViewGamesAdmin` INTEGER NOT NULL,
            `canToggleGames` INTEGER NOT NULL,
            `canEditGameConfig` INTEGER NOT NULL,
            `canGrantGameRewards` INTEGER NOT NULL,
            `canModerateRoomGames` INTEGER NOT NULL,
            `updatedBy` TEXT NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`panelType`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `room_game_sessions` (
            `sessionId` TEXT NOT NULL,
            `roomId` TEXT NOT NULL,
            `gameId` TEXT NOT NULL,
            `gameName` TEXT NOT NULL,
            `hostUserId` TEXT NOT NULL,
            `hostUserName` TEXT NOT NULL,
            `status` TEXT NOT NULL,
            `playersJson` TEXT NOT NULL,
            `boardStateJson` TEXT NOT NULL,
            `entryCostCoins` INTEGER NOT NULL,
            `rewardPoolCoins` INTEGER NOT NULL,
            `winnerIdsCsv` TEXT NOT NULL,
            `winnerSummary` TEXT NOT NULL,
            `rewardsDistributed` INTEGER NOT NULL,
            `roundNumber` INTEGER NOT NULL,
            `turnDeadlineAt` INTEGER NOT NULL,
            `startedAt` INTEGER NOT NULL,
            `endedAt` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`sessionId`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `game_history` (
            `id` TEXT NOT NULL,
            `sessionId` TEXT NOT NULL,
            `roomId` TEXT NOT NULL,
            `roomTitle` TEXT NOT NULL,
            `gameId` TEXT NOT NULL,
            `gameName` TEXT NOT NULL,
            `participantIdsCsv` TEXT NOT NULL,
            `winnerId` TEXT NOT NULL,
            `winnerName` TEXT NOT NULL,
            `rewardCoinsAwarded` INTEGER NOT NULL,
            `summaryText` TEXT NOT NULL,
            `timestamp` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `cp_system_config` (
            `id` TEXT NOT NULL,
            `isCpEnabled` INTEGER NOT NULL,
            `maximumLevel` INTEGER NOT NULL,
            `coinsPerCpPoint` INTEGER NOT NULL,
            `luckyGiftCpMultiplier` REAL NOT NULL,
            `countSelfGifts` INTEGER NOT NULL,
            `reverseCpOnRefund` INTEGER NOT NULL,
            `level10FrameEnabled` INTEGER NOT NULL,
            `level10EntranceEffectEnabled` INTEGER NOT NULL,
            `level10BenefitsSummary` TEXT NOT NULL,
            `updatedBy` TEXT NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
      }
    }

    val MIGRATION_9_10 = object : Migration(9, 10) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS `custom_frames` (`frameId` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `category` TEXT NOT NULL, `mediaUrl` TEXT NOT NULL, `thumbnailUrl` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `isAnimated` INTEGER NOT NULL, `coinPrice` INTEGER NOT NULL, `isFree` INTEGER NOT NULL, `isVipOnly` INTEGER NOT NULL, `minVipLevel` INTEGER NOT NULL, `durationDays` INTEGER NOT NULL, `isEnabled` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `availableFromMillis` INTEGER NOT NULL, `availableUntilMillis` INTEGER NOT NULL, `createdBy` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`frameId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `chat_bubbles` (`bubbleId` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `mediaUrl` TEXT NOT NULL, `thumbnailUrl` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `isAnimated` INTEGER NOT NULL, `bgColorHex` INTEGER NOT NULL, `borderColorHex` INTEGER NOT NULL, `textColorHex` INTEGER NOT NULL, `coinPrice` INTEGER NOT NULL, `isFree` INTEGER NOT NULL, `isVipOnly` INTEGER NOT NULL, `durationDays` INTEGER NOT NULL, `isEnabled` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `createdBy` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`bubbleId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `sound_waves` (`waveId` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `mediaUrl` TEXT NOT NULL, `animationPattern` TEXT NOT NULL, `primaryColorHex` INTEGER NOT NULL, `secondaryColorHex` INTEGER NOT NULL, `coinPrice` INTEGER NOT NULL, `isFree` INTEGER NOT NULL, `durationDays` INTEGER NOT NULL, `isEnabled` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `createdBy` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`waveId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `custom_badges` (`badgeId` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `imageUrl` TEXT NOT NULL, `iconEmoji` TEXT NOT NULL, `badgeLevel` INTEGER NOT NULL, `rarity` TEXT NOT NULL, `badgeTierType` TEXT NOT NULL, `coinPrice` INTEGER NOT NULL, `isFree` INTEGER NOT NULL, `durationDays` INTEGER NOT NULL, `isEnabled` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `createdBy` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`badgeId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `user_badge_assignments` (`userId` TEXT NOT NULL, `badgeId` TEXT NOT NULL, `isEquipped` INTEGER NOT NULL, `assignedBy` TEXT NOT NULL, `assignedAt` INTEGER NOT NULL, `expiresAt` INTEGER NOT NULL, PRIMARY KEY(`userId`, `badgeId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `user_decoration_ownership` (`userId` TEXT NOT NULL, `assetType` TEXT NOT NULL, `assetId` TEXT NOT NULL, `assetName` TEXT NOT NULL, `isEquipped` INTEGER NOT NULL, `assignedBy` TEXT NOT NULL, `acquiredAt` INTEGER NOT NULL, `expiresAt` INTEGER NOT NULL, PRIMARY KEY(`userId`, `assetType`, `assetId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `managed_media` (`mediaId` TEXT NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `category` TEXT NOT NULL, `mediaUrl` TEXT NOT NULL, `thumbnailUrl` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `byteSize` INTEGER NOT NULL, `isEnabled` INTEGER NOT NULL, `displayOrder` INTEGER NOT NULL, `uploadedBy` TEXT NOT NULL, `uploadedByName` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`mediaId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `game_modules` (`gameId` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `category` TEXT NOT NULL, `iconUrl` TEXT NOT NULL, `bannerUrl` TEXT NOT NULL, `iconEmoji` TEXT NOT NULL, `gameTypeKey` TEXT NOT NULL, `html5PackageUrl` TEXT NOT NULL, `entryFeeCoins` INTEGER NOT NULL, `rewardCoins` INTEGER NOT NULL, `minPlayers` INTEGER NOT NULL, `maxPlayers` INTEGER NOT NULL, `isFeatured` INTEGER NOT NULL, `isEnabled` INTEGER NOT NULL, `displayOrder` INTEGER NOT NULL, `totalPlays` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`gameId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `custom_emojis` (`emojiId` TEXT NOT NULL, `name` TEXT NOT NULL, `category` TEXT NOT NULL, `mediaUrl` TEXT NOT NULL, `fallbackUnicode` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `isAnimated` INTEGER NOT NULL, `accessType` TEXT NOT NULL, `coinPrice` INTEGER NOT NULL, `minVipLevel` INTEGER NOT NULL, `isEnabled` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `createdBy` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`emojiId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `manager_role_permissions` (`userId` TEXT NOT NULL, `userLivoId` INTEGER NOT NULL, `userName` TEXT NOT NULL, `managerRole` TEXT NOT NULL, `canManageFrames` INTEGER NOT NULL, `canManageBubbles` INTEGER NOT NULL, `canManageSoundWaves` INTEGER NOT NULL, `canManageBadges` INTEGER NOT NULL, `canManageMedia` INTEGER NOT NULL, `canManageGames` INTEGER NOT NULL, `canManageEmojis` INTEGER NOT NULL, `canManageLevels` INTEGER NOT NULL, `canManageThemes` INTEGER NOT NULL, `canManageLanguages` INTEGER NOT NULL, `canManageAuth` INTEGER NOT NULL, `isEnabled` INTEGER NOT NULL, `grantedBy` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`userId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `upload_logs` (`id` TEXT NOT NULL, `actorId` TEXT NOT NULL, `actorName` TEXT NOT NULL, `assetCategory` TEXT NOT NULL, `assetId` TEXT NOT NULL, `assetName` TEXT NOT NULL, `mediaUrl` TEXT NOT NULL, `byteSize` INTEGER NOT NULL, `status` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`id`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `level_tier_configs` (`configId` TEXT NOT NULL, `systemType` TEXT NOT NULL, `level` INTEGER NOT NULL, `requiredPoints` INTEGER NOT NULL, `tierName` TEXT NOT NULL, `badgeIcon` TEXT NOT NULL, `primaryColorHex` INTEGER NOT NULL, `secondaryColorHex` INTEGER NOT NULL, `rewardFrameId` TEXT NOT NULL, `rewardBubbleId` TEXT NOT NULL, `rewardWaveId` TEXT NOT NULL, `rewardBadgeId` TEXT NOT NULL, `rewardSummary` TEXT NOT NULL, PRIMARY KEY(`configId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `level_system_settings` (`id` TEXT NOT NULL, `charmPointsPerCoinReceived` REAL NOT NULL, `wealthPointsPerCoinSpent` REAL NOT NULL, `excludeRefundedGifts` INTEGER NOT NULL, `maxLevel` INTEGER NOT NULL, `levelUpSoundEnabled` INTEGER NOT NULL, `levelUpAnimationEnabled` INTEGER NOT NULL, `updatedBy` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `user_level_progress` (`userId` TEXT NOT NULL, `userLivoId` INTEGER NOT NULL, `userName` TEXT NOT NULL, `userAvatar` TEXT NOT NULL, `charmPoints` INTEGER NOT NULL, `charmLevel` INTEGER NOT NULL, `charmDailyPoints` INTEGER NOT NULL, `charmWeeklyPoints` INTEGER NOT NULL, `charmMonthlyPoints` INTEGER NOT NULL, `charmYearlyPoints` INTEGER NOT NULL, `wealthPoints` INTEGER NOT NULL, `wealthLevel` INTEGER NOT NULL, `wealthDailyPoints` INTEGER NOT NULL, `wealthWeeklyPoints` INTEGER NOT NULL, `wealthMonthlyPoints` INTEGER NOT NULL, `wealthYearlyPoints` INTEGER NOT NULL, `lastUpdatedMillis` INTEGER NOT NULL, PRIMARY KEY(`userId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `level_history_entries` (`id` TEXT NOT NULL, `userId` TEXT NOT NULL, `systemType` TEXT NOT NULL, `pointsDelta` INTEGER NOT NULL, `totalPointsAfter` INTEGER NOT NULL, `levelBefore` INTEGER NOT NULL, `levelAfter` INTEGER NOT NULL, `sourceType` TEXT NOT NULL, `referenceId` TEXT NOT NULL, `note` TEXT NOT NULL, `actorId` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`id`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `level_rewards` (`rewardId` TEXT NOT NULL, `systemType` TEXT NOT NULL, `unlockLevel` INTEGER NOT NULL, `rewardType` TEXT NOT NULL, `assetId` TEXT NOT NULL, `rewardTitle` TEXT NOT NULL, `description` TEXT NOT NULL, `isEnabled` INTEGER NOT NULL, PRIMARY KEY(`rewardId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `user_level_reward_unlocks` (`userId` TEXT NOT NULL, `rewardId` TEXT NOT NULL, `systemType` TEXT NOT NULL, `unlockedLevel` INTEGER NOT NULL, `unlockedAt` INTEGER NOT NULL, PRIMARY KEY(`userId`, `rewardId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `couple_requests` (`requestId` TEXT NOT NULL, `senderId` TEXT NOT NULL, `senderLivoId` INTEGER NOT NULL, `senderName` TEXT NOT NULL, `senderAvatar` TEXT NOT NULL, `receiverId` TEXT NOT NULL, `receiverLivoId` INTEGER NOT NULL, `receiverName` TEXT NOT NULL, `receiverAvatar` TEXT NOT NULL, `relationshipTitle` TEXT NOT NULL, `message` TEXT NOT NULL, `status` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `respondedAt` INTEGER NOT NULL, PRIMARY KEY(`requestId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `couple_relationships` (`relationshipId` TEXT NOT NULL, `partnerOneId` TEXT NOT NULL, `partnerOneLivoId` INTEGER NOT NULL, `partnerOneName` TEXT NOT NULL, `partnerOneAvatar` TEXT NOT NULL, `partnerTwoId` TEXT NOT NULL, `partnerTwoLivoId` INTEGER NOT NULL, `partnerTwoName` TEXT NOT NULL, `partnerTwoAvatar` TEXT NOT NULL, `relationshipTitle` TEXT NOT NULL, `status` TEXT NOT NULL, `couplePoints` INTEGER NOT NULL, `coupleLevel` INTEGER NOT NULL, `isPublicOnProfile` INTEGER NOT NULL, `connectedAt` INTEGER NOT NULL, `anniversaryAt` INTEGER NOT NULL, `endedAt` INTEGER NOT NULL, PRIMARY KEY(`relationshipId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `couple_history` (`id` TEXT NOT NULL, `relationshipId` TEXT NOT NULL, `senderId` TEXT NOT NULL, `receiverId` TEXT NOT NULL, `eventType` TEXT NOT NULL, `pointsAdded` INTEGER NOT NULL, `details` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`id`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `couple_privacy_settings` (`userId` TEXT NOT NULL, `allowCpRequests` INTEGER NOT NULL, `showCpPublicly` INTEGER NOT NULL, `allowMentionsFrom` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`userId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `user_mentions` (`mentionId` TEXT NOT NULL, `roomId` TEXT NOT NULL, `senderId` TEXT NOT NULL, `senderName` TEXT NOT NULL, `mentionedUserId` TEXT NOT NULL, `mentionedUserName` TEXT NOT NULL, `messagePreview` TEXT NOT NULL, `isRead` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`mentionId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `room_mute_states` (`roomId` TEXT NOT NULL, `userId` TEXT NOT NULL, `isMicMuted` INTEGER NOT NULL, `isSpeakerMuted` INTEGER NOT NULL, `isModMuted` INTEGER NOT NULL, `mutedBy` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`roomId`, `userId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `app_theme_presets` (`themeId` TEXT NOT NULL, `name` TEXT NOT NULL, `category` TEXT NOT NULL, `baseMode` TEXT NOT NULL, `primaryColorHex` INTEGER NOT NULL, `secondaryColorHex` INTEGER NOT NULL, `backgroundStartHex` INTEGER NOT NULL, `backgroundEndHex` INTEGER NOT NULL, `cardSurfaceHex` INTEGER NOT NULL, `backgroundImageUrl` TEXT NOT NULL, `coinPrice` INTEGER NOT NULL, `isFree` INTEGER NOT NULL, `isVipOnly` INTEGER NOT NULL, `isEnabled` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `createdBy` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`themeId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `user_theme_preferences` (`userId` TEXT NOT NULL, `themeMode` TEXT NOT NULL, `activePresetId` TEXT NOT NULL, `customBackgroundUrl` TEXT NOT NULL, `customBgType` TEXT NOT NULL, `customBgPrimaryHex` INTEGER NOT NULL, `customBgSecondaryHex` INTEGER NOT NULL, `backgroundBrightness` REAL NOT NULL, `overlayAlpha` REAL NOT NULL, `blurIntensity` REAL NOT NULL, `imageFitMode` TEXT NOT NULL, `applyScope` TEXT NOT NULL, `homeOverridePresetId` TEXT NOT NULL, `roomOverridePresetId` TEXT NOT NULL, `profileOverridePresetId` TEXT NOT NULL, `chatOverridePresetId` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`userId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `app_languages` (`languageCode` TEXT NOT NULL, `englishName` TEXT NOT NULL, `nativeName` TEXT NOT NULL, `isRtl` INTEGER NOT NULL, `isEnabled` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `completionPercent` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`languageCode`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `translation_entries` (`languageCode` TEXT NOT NULL, `stringKey` TEXT NOT NULL, `translatedText` TEXT NOT NULL, `updatedBy` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`languageCode`, `stringKey`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `auth_system_settings` (`id` TEXT NOT NULL, `enableGoogleSignIn` INTEGER NOT NULL, `enableGmailPassword` INTEGER NOT NULL, `enableGmailCode` INTEGER NOT NULL, `enableMobilePassword` INTEGER NOT NULL, `enableMobileOtp` INTEGER NOT NULL, `enableWhatsAppOtp` INTEGER NOT NULL, `enableLivoIdPassword` INTEGER NOT NULL, `otpExpirySeconds` INTEGER NOT NULL, `otpCooldownSeconds` INTEGER NOT NULL, `maxLoginAttempts` INTEGER NOT NULL, `lockoutMinutes` INTEGER NOT NULL, `otpWebhookUrl` TEXT NOT NULL, `isWhatsAppProviderConfigured` INTEGER NOT NULL, `updatedBy` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `user_auth_methods` (`methodId` TEXT NOT NULL, `userId` TEXT NOT NULL, `livoId` INTEGER NOT NULL, `methodType` TEXT NOT NULL, `identifier` TEXT NOT NULL, `passwordSalt` TEXT NOT NULL, `passwordHash` TEXT NOT NULL, `isVerified` INTEGER NOT NULL, `isEnabled` INTEGER NOT NULL, `failedAttempts` INTEGER NOT NULL, `lockedUntilMillis` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`methodId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `user_auth_sessions` (`sessionId` TEXT NOT NULL, `userId` TEXT NOT NULL, `deviceLabel` TEXT NOT NULL, `authMethod` TEXT NOT NULL, `isActive` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `lastSeenAt` INTEGER NOT NULL, `revokedAt` INTEGER NOT NULL, PRIMARY KEY(`sessionId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `login_audit_logs` (`id` TEXT NOT NULL, `userId` TEXT NOT NULL, `identifier` TEXT NOT NULL, `authMethod` TEXT NOT NULL, `status` TEXT NOT NULL, `detail` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`id`))""")
      }
    }

    val MIGRATION_10_11 = object : Migration(10, 11) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE users ADD COLUMN countryName TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE users ADD COLUMN countryFlag TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE users ADD COLUMN profileCompleted INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE users ADD COLUMN equippedEntryEffectId TEXT")

        db.execSQL("ALTER TABLE agencies ADD COLUMN countryCode TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE agencies ADD COLUMN countryName TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE agencies ADD COLUMN countryFlag TEXT NOT NULL DEFAULT ''")

        db.execSQL("ALTER TABLE couple_requests ADD COLUMN bindCostCoins INTEGER NOT NULL DEFAULT 50000")
        db.execSQL("ALTER TABLE couple_requests ADD COLUMN coinSettled INTEGER NOT NULL DEFAULT 0")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `entry_effects` (
            `effectId` TEXT NOT NULL,
            `name` TEXT NOT NULL,
            `description` TEXT NOT NULL,
            `mediaUrl` TEXT NOT NULL,
            `animationStyle` TEXT NOT NULL,
            `primaryColorHex` INTEGER NOT NULL,
            `secondaryColorHex` INTEGER NOT NULL,
            `durationSec` INTEGER NOT NULL,
            `coinPrice` INTEGER NOT NULL,
            `isFree` INTEGER NOT NULL,
            `isEnabled` INTEGER NOT NULL,
            `sortOrder` INTEGER NOT NULL,
            `createdBy` TEXT NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`effectId`)
          )
          """.trimIndent()
        )
      }
    }

    val MIGRATION_11_12 = object : Migration(11, 12) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE users ADD COLUMN isVerified INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE users ADD COLUMN suspendedUntilMillis INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE reports ADD COLUMN resolvedAt INTEGER NOT NULL DEFAULT 0")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `system_settings` (
            `id` TEXT NOT NULL,
            `appName` TEXT NOT NULL,
            `maintenanceMode` INTEGER NOT NULL,
            `maintenanceMessage` TEXT NOT NULL,
            `minSupportedVersionCode` INTEGER NOT NULL,
            `forceUpdateEnabled` INTEGER NOT NULL,
            `forceUpdateMessage` TEXT NOT NULL,
            `registrationEnabled` INTEGER NOT NULL,
            `roomCreationEnabled` INTEGER NOT NULL,
            `minLevelForRoomCreation` INTEGER NOT NULL,
            `globalChatEnabled` INTEGER NOT NULL,
            `giftSendingEnabled` INTEGER NOT NULL,
            `vipStoreEnabled` INTEGER NOT NULL,
            `vipPurchaseEnabled` INTEGER NOT NULL,
            `promotionalNotice` TEXT NOT NULL,
            `announcementBannerText` TEXT NOT NULL,
            `updatedBy` TEXT NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
      }
    }

    val MIGRATION_12_13 = object : Migration(12, 13) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE users ADD COLUMN photoBase64 TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE rooms ADD COLUMN dpBase64 TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE rooms ADD COLUMN coverBase64 TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE rooms ADD COLUMN ownerCountryFlag TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE private_messages ADD COLUMN mediaType TEXT NOT NULL DEFAULT 'TEXT'")
        db.execSQL("ALTER TABLE private_messages ADD COLUMN mediaData TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE private_messages ADD COLUMN durationSec INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE agencies ADD COLUMN logoBase64 TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE user_theme_preferences ADD COLUMN bgBase64 TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE user_theme_preferences ADD COLUMN bgHash TEXT NOT NULL DEFAULT ''")
      }
    }

    val MIGRATION_13_14 = object : Migration(13, 14) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE room_games ADD COLUMN iconUrl TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE room_games ADD COLUMN bannerUrl TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE room_games ADD COLUMN isAvailableInLobby INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE room_games ADD COLUMN isAvailableInVoiceRoom INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE room_games ADD COLUMN freeRewardLabel TEXT NOT NULL DEFAULT ''")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `greedy_cat_stats` (
            `userId` TEXT NOT NULL,
            `userLivoId` INTEGER NOT NULL,
            `userName` TEXT NOT NULL,
            `userAvatar` TEXT NOT NULL,
            `gamesPlayed` INTEGER NOT NULL,
            `gamesWon` INTEGER NOT NULL,
            `bestScore` INTEGER NOT NULL,
            `totalPoints` INTEGER NOT NULL,
            `roundsCompleted` INTEGER NOT NULL,
            `maxComboAchieved` INTEGER NOT NULL,
            `unlockedAchievementsCsv` TEXT NOT NULL,
            `freeRewardsClaimedCount` INTEGER NOT NULL,
            `dailyPoints` INTEGER NOT NULL,
            `weeklyPoints` INTEGER NOT NULL,
            `monthlyPoints` INTEGER NOT NULL,
            `dailyKey` TEXT NOT NULL,
            `weeklyKey` TEXT NOT NULL,
            `monthlyKey` TEXT NOT NULL,
            `lastPlayedAt` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`userId`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `greedy_cat_scores` (
            `recordId` TEXT NOT NULL,
            `sessionId` TEXT NOT NULL,
            `roomId` TEXT NOT NULL,
            `userId` TEXT NOT NULL,
            `userLivoId` INTEGER NOT NULL,
            `userName` TEXT NOT NULL,
            `userAvatar` TEXT NOT NULL,
            `gameId` TEXT NOT NULL,
            `score` INTEGER NOT NULL,
            `pointsEarned` INTEGER NOT NULL,
            `roundsCleared` INTEGER NOT NULL,
            `accuracyPercent` INTEGER NOT NULL,
            `maxCombo` INTEGER NOT NULL,
            `periodDayKey` TEXT NOT NULL,
            `periodWeekKey` TEXT NOT NULL,
            `periodMonthKey` TEXT NOT NULL,
            `freeRewardGranted` TEXT NOT NULL,
            `summaryText` TEXT NOT NULL,
            `timestamp` INTEGER NOT NULL,
            PRIMARY KEY(`recordId`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `greedy_cat_achievements` (
            `achievementId` TEXT NOT NULL,
            `title` TEXT NOT NULL,
            `description` TEXT NOT NULL,
            `iconEmoji` TEXT NOT NULL,
            `targetType` TEXT NOT NULL,
            `targetValue` INTEGER NOT NULL,
            `freeRewardLabel` TEXT NOT NULL,
            `freeRewardPoints` INTEGER NOT NULL,
            `isEnabled` INTEGER NOT NULL,
            `sortOrder` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`achievementId`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `greedy_cat_user_achievements` (
            `id` TEXT NOT NULL,
            `userId` TEXT NOT NULL,
            `achievementId` TEXT NOT NULL,
            `progressValue` INTEGER NOT NULL,
            `isUnlocked` INTEGER NOT NULL,
            `isRewardClaimed` INTEGER NOT NULL,
            `unlockedAt` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `greedy_cat_active_runs` (
            `runId` TEXT NOT NULL,
            `userId` TEXT NOT NULL,
            `roomId` TEXT NOT NULL,
            `currentRound` INTEGER NOT NULL,
            `totalRounds` INTEGER NOT NULL,
            `totalScore` INTEGER NOT NULL,
            `comboStreak` INTEGER NOT NULL,
            `maxCombo` INTEGER NOT NULL,
            `hitsCount` INTEGER NOT NULL,
            `attemptsCount` INTEGER NOT NULL,
            `targetFoodsCsv` TEXT NOT NULL,
            `selectedFoodsCsv` TEXT NOT NULL,
            `roundSecondsRemaining` INTEGER NOT NULL,
            `status` TEXT NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`runId`)
          )
          """.trimIndent()
        )
      }
    }

    val MIGRATION_14_15 = object : Migration(14, 15) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE users ADD COLUMN ownedRoomId TEXT")
        db.execSQL("ALTER TABLE users ADD COLUMN dateOfBirth TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE users ADD COLUMN showDobPublicly INTEGER NOT NULL DEFAULT 0")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `followed_rooms` (
            `id` TEXT NOT NULL,
            `userId` TEXT NOT NULL,
            `roomId` TEXT NOT NULL,
            `roomName` TEXT NOT NULL,
            `roomDpUrl` TEXT NOT NULL,
            `ownerId` TEXT NOT NULL,
            `ownerName` TEXT NOT NULL,
            `followedAt` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `recent_rooms` (
            `id` TEXT NOT NULL,
            `userId` TEXT NOT NULL,
            `roomId` TEXT NOT NULL,
            `roomName` TEXT NOT NULL,
            `roomDpUrl` TEXT NOT NULL,
            `ownerId` TEXT NOT NULL,
            `ownerName` TEXT NOT NULL,
            `lastVisitedAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `room_music_states` (
            `roomId` TEXT NOT NULL,
            `trackId` TEXT NOT NULL,
            `trackTitle` TEXT NOT NULL,
            `artistName` TEXT NOT NULL,
            `streamUrl` TEXT NOT NULL,
            `coverUrl` TEXT NOT NULL,
            `durationMs` INTEGER NOT NULL,
            `positionMs` INTEGER NOT NULL,
            `isPlaying` INTEGER NOT NULL,
            `repeatMode` TEXT NOT NULL,
            `shuffleEnabled` INTEGER NOT NULL,
            `queueCsv` TEXT NOT NULL,
            `authorizedControllerUidsCsv` TEXT NOT NULL,
            `startedAtMs` INTEGER NOT NULL,
            `updatedByUid` TEXT NOT NULL,
            `updatedByName` TEXT NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`roomId`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `room_music_tracks` (
            `trackId` TEXT NOT NULL,
            `title` TEXT NOT NULL,
            `artist` TEXT NOT NULL,
            `streamUrl` TEXT NOT NULL,
            `coverUrl` TEXT NOT NULL,
            `durationMs` INTEGER NOT NULL,
            `sourceType` TEXT NOT NULL,
            `addedByUid` TEXT NOT NULL,
            `addedAt` INTEGER NOT NULL,
            PRIMARY KEY(`trackId`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `panel_invitations` (
            `invitationId` TEXT NOT NULL,
            `senderUserId` TEXT NOT NULL,
            `senderLivoId` INTEGER NOT NULL,
            `senderName` TEXT NOT NULL,
            `targetUserId` TEXT NOT NULL,
            `targetLivoId` INTEGER NOT NULL,
            `targetName` TEXT NOT NULL,
            `targetAvatar` TEXT NOT NULL,
            `panelType` TEXT NOT NULL,
            `hierarchyLevel` INTEGER NOT NULL,
            `permissionsCsv` TEXT NOT NULL,
            `durationDays` INTEGER NOT NULL,
            `coinAllocationLimit` INTEGER NOT NULL,
            `vipMaxLevelAllowed` INTEGER NOT NULL,
            `agencyName` TEXT NOT NULL,
            `agencyCode` TEXT NOT NULL,
            `regionCountryCode` TEXT NOT NULL,
            `note` TEXT NOT NULL,
            `status` TEXT NOT NULL,
            `createdAt` INTEGER NOT NULL,
            `respondedAt` INTEGER NOT NULL,
            `expiresAt` INTEGER NOT NULL,
            PRIMARY KEY(`invitationId`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `admin_targets` (
            `targetId` TEXT NOT NULL,
            `assigneeUserId` TEXT NOT NULL,
            `assigneeLivoId` INTEGER NOT NULL,
            `assigneeName` TEXT NOT NULL,
            `panelType` TEXT NOT NULL,
            `periodKey` TEXT NOT NULL,
            `targetUsdCents` INTEGER NOT NULL,
            `achievedUsdCents` INTEGER NOT NULL,
            `targetDiamonds` INTEGER NOT NULL,
            `achievedDiamonds` INTEGER NOT NULL,
            `assignedByUid` TEXT NOT NULL,
            `status` TEXT NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`targetId`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `reel_moderation_logs` (
            `logId` TEXT NOT NULL,
            `reelId` TEXT NOT NULL,
            `creatorId` TEXT NOT NULL,
            `creatorLivoId` INTEGER NOT NULL,
            `creatorName` TEXT NOT NULL,
            `actorUserId` TEXT NOT NULL,
            `actorRole` TEXT NOT NULL,
            `action` TEXT NOT NULL,
            `reason` TEXT NOT NULL,
            `timestamp` INTEGER NOT NULL,
            PRIMARY KEY(`logId`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `vip_ceiling_overrides` (
            `userId` TEXT NOT NULL,
            `panelType` TEXT NOT NULL,
            `maxVipLevel` INTEGER NOT NULL,
            `grantedByOfficialUid` TEXT NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`userId`)
          )
          """.trimIndent()
        )
      }
    }

    val MIGRATION_15_16 = object : Migration(15, 16) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `emoji_usage_stats` (
            `userId` TEXT NOT NULL,
            `emojiId` TEXT NOT NULL,
            `emojiSymbol` TEXT NOT NULL,
            `emojiName` TEXT NOT NULL,
            `category` TEXT NOT NULL,
            `useCount` INTEGER NOT NULL,
            `lastUsedAt` INTEGER NOT NULL,
            PRIMARY KEY(`userId`, `emojiId`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `room_emoji_events` (
            `eventId` TEXT NOT NULL,
            `roomId` TEXT NOT NULL,
            `userId` TEXT NOT NULL,
            `userName` TEXT NOT NULL,
            `userAvatar` TEXT NOT NULL,
            `seatIndex` INTEGER NOT NULL,
            `emojiId` TEXT NOT NULL,
            `emojiSymbol` TEXT NOT NULL,
            `emojiName` TEXT NOT NULL,
            `mediaUrl` TEXT NOT NULL,
            `mimeType` TEXT NOT NULL,
            `isAnimated` INTEGER NOT NULL,
            `animationStyle` TEXT NOT NULL,
            `eventType` TEXT NOT NULL,
            `timestamp` INTEGER NOT NULL,
            `durationMs` INTEGER NOT NULL,
            PRIMARY KEY(`eventId`)
          )
          """.trimIndent()
        )
      }
    }

    val MIGRATION_16_17 = object : Migration(16, 17) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE room_emoji_events ADD COLUMN animationUrl TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE room_emoji_events ADD COLUMN eventStatus TEXT NOT NULL DEFAULT 'ACTIVE'")
      }
    }

    val MIGRATION_17_18 = object : Migration(17, 18) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE users ADD COLUMN phoneNumber TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE users ADD COLUMN phoneCountryCode TEXT NOT NULL DEFAULT ''")

        db.execSQL("ALTER TABLE notifications ADD COLUMN targetType TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE notifications ADD COLUMN targetId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE notifications ADD COLUMN secondaryId TEXT NOT NULL DEFAULT ''")

        db.execSQL("ALTER TABLE reel_comments ADD COLUMN parentCommentId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE reel_comments ADD COLUMN replyToUserId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE reel_comments ADD COLUMN replyToUserName TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE reel_comments ADD COLUMN replyCount INTEGER NOT NULL DEFAULT 0")

        db.execSQL("ALTER TABLE stories ADD COLUMN commentsCount INTEGER NOT NULL DEFAULT 0")

        db.execSQL("ALTER TABLE payout_requests ADD COLUMN resellerId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE payout_requests ADD COLUMN resellerUserId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE payout_requests ADD COLUMN resellerLivoId INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE payout_requests ADD COLUMN resellerName TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE payout_requests ADD COLUMN exchangeRate REAL NOT NULL DEFAULT 0.0")
        db.execSQL("ALTER TABLE payout_requests ADD COLUMN estimatedCashAmount REAL NOT NULL DEFAULT 0.0")
        db.execSQL("ALTER TABLE payout_requests ADD COLUMN currencyCode TEXT NOT NULL DEFAULT 'USD'")

        db.execSQL("ALTER TABLE reseller_profiles ADD COLUMN avatarUrl TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE reseller_profiles ADD COLUMN contactInfo TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE reseller_profiles ADD COLUMN paymentMethods TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE reseller_profiles ADD COLUMN exchangeRatePer10kDiamonds REAL NOT NULL DEFAULT 0.02")
        db.execSQL("ALTER TABLE reseller_profiles ADD COLUMN currencyCode TEXT NOT NULL DEFAULT 'USD'")
        db.execSQL("ALTER TABLE reseller_profiles ADD COLUMN minWithdrawalDiamonds INTEGER NOT NULL DEFAULT 50000")
        db.execSQL("ALTER TABLE reseller_profiles ADD COLUMN maxWithdrawalDiamonds INTEGER NOT NULL DEFAULT 10000000")
        db.execSQL("ALTER TABLE reseller_profiles ADD COLUMN isOnline INTEGER NOT NULL DEFAULT 1")

        db.execSQL("ALTER TABLE custom_frames ADD COLUMN status TEXT NOT NULL DEFAULT 'PUBLISHED'")
        db.execSQL("ALTER TABLE custom_frames ADD COLUMN parentAssetId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE custom_frames ADD COLUMN aiPrompt TEXT NOT NULL DEFAULT ''")

        db.execSQL("ALTER TABLE chat_bubbles ADD COLUMN status TEXT NOT NULL DEFAULT 'PUBLISHED'")
        db.execSQL("ALTER TABLE chat_bubbles ADD COLUMN parentAssetId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE chat_bubbles ADD COLUMN aiPrompt TEXT NOT NULL DEFAULT ''")

        db.execSQL("ALTER TABLE sound_waves ADD COLUMN status TEXT NOT NULL DEFAULT 'PUBLISHED'")
        db.execSQL("ALTER TABLE sound_waves ADD COLUMN parentAssetId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE sound_waves ADD COLUMN aiPrompt TEXT NOT NULL DEFAULT ''")

        db.execSQL("ALTER TABLE custom_badges ADD COLUMN status TEXT NOT NULL DEFAULT 'PUBLISHED'")
        db.execSQL("ALTER TABLE custom_badges ADD COLUMN parentAssetId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE custom_badges ADD COLUMN aiPrompt TEXT NOT NULL DEFAULT ''")

        db.execSQL("ALTER TABLE managed_media ADD COLUMN status TEXT NOT NULL DEFAULT 'PUBLISHED'")
        db.execSQL("ALTER TABLE managed_media ADD COLUMN parentAssetId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE managed_media ADD COLUMN aiPrompt TEXT NOT NULL DEFAULT ''")

        db.execSQL("ALTER TABLE custom_emojis ADD COLUMN status TEXT NOT NULL DEFAULT 'PUBLISHED'")
        db.execSQL("ALTER TABLE custom_emojis ADD COLUMN parentAssetId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE custom_emojis ADD COLUMN aiPrompt TEXT NOT NULL DEFAULT ''")

        db.execSQL("ALTER TABLE entry_effects ADD COLUMN category TEXT NOT NULL DEFAULT 'GENERAL'")
        db.execSQL("ALTER TABLE entry_effects ADD COLUMN videoUrl TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE entry_effects ADD COLUMN soundUrl TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE entry_effects ADD COLUMN backgroundUrl TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE entry_effects ADD COLUMN speedMultiplier REAL NOT NULL DEFAULT 1.0")
        db.execSQL("ALTER TABLE entry_effects ADD COLUMN displayPosition TEXT NOT NULL DEFAULT 'BELOW_SEATS'")
        db.execSQL("ALTER TABLE entry_effects ADD COLUMN isVipOnly INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE entry_effects ADD COLUMN minVipLevel INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE entry_effects ADD COLUMN durationDays INTEGER NOT NULL DEFAULT -1")
        db.execSQL("ALTER TABLE entry_effects ADD COLUMN availableFromMillis INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE entry_effects ADD COLUMN availableUntilMillis INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE entry_effects ADD COLUMN status TEXT NOT NULL DEFAULT 'PUBLISHED'")
        db.execSQL("ALTER TABLE entry_effects ADD COLUMN parentAssetId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE entry_effects ADD COLUMN aiPrompt TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE entry_effects ADD COLUMN aiAnalysis TEXT NOT NULL DEFAULT ''")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `reel_likes` (
            `reelId` TEXT NOT NULL,
            `userId` TEXT NOT NULL,
            `createdAt` INTEGER NOT NULL,
            PRIMARY KEY(`reelId`, `userId`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `story_likes` (
            `storyId` TEXT NOT NULL,
            `userId` TEXT NOT NULL,
            `createdAt` INTEGER NOT NULL,
            PRIMARY KEY(`storyId`, `userId`)
          )
          """.trimIndent()
        )
      }
    }

    val MIGRATION_18_19 = object : Migration(18, 19) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE users ADD COLUMN activeFrameUrl TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE users ADD COLUMN chatBubbleId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE users ADD COLUMN equippedProfileCardId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE users ADD COLUMN equippedFloatingScreenId TEXT NOT NULL DEFAULT ''")

        db.execSQL("ALTER TABLE chat_bubbles ADD COLUMN stretchLeft REAL NOT NULL DEFAULT 0.25")
        db.execSQL("ALTER TABLE chat_bubbles ADD COLUMN stretchTop REAL NOT NULL DEFAULT 0.25")
        db.execSQL("ALTER TABLE chat_bubbles ADD COLUMN stretchRight REAL NOT NULL DEFAULT 0.75")
        db.execSQL("ALTER TABLE chat_bubbles ADD COLUMN stretchBottom REAL NOT NULL DEFAULT 0.75")
        db.execSQL("ALTER TABLE chat_bubbles ADD COLUMN textTheme TEXT NOT NULL DEFAULT 'LIGHT'")

        db.execSQL("ALTER TABLE entry_effects ADD COLUMN entryBannerImageUrl TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE entry_effects ADD COLUMN entryEffectVideoUrl TEXT NOT NULL DEFAULT ''")

        db.execSQL("ALTER TABLE dynamic_gifts ADD COLUMN animationBase64 TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE dynamic_gifts ADD COLUMN animationMimeType TEXT NOT NULL DEFAULT ''")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `cp_level_designs` (
            `level` INTEGER NOT NULL,
            `levelTitle` TEXT NOT NULL,
            `primaryColorHex` INTEGER NOT NULL,
            `secondaryColorHex` INTEGER NOT NULL,
            `borderColorHex` INTEGER NOT NULL,
            `heartColorHex` INTEGER NOT NULL,
            `glowColorHex` INTEGER NOT NULL,
            `textColorHex` INTEGER NOT NULL,
            `backgroundColorHex` INTEGER NOT NULL,
            `gradientStartHex` INTEGER NOT NULL,
            `gradientEndHex` INTEGER NOT NULL,
            `backgroundImageUrl` TEXT NOT NULL,
            `frameImageUrl` TEXT NOT NULL,
            `leftFrameUrl` TEXT NOT NULL,
            `rightFrameUrl` TEXT NOT NULL,
            `heartId` TEXT NOT NULL,
            `heartScale` REAL NOT NULL,
            `heartOffsetY` REAL NOT NULL,
            `heartGlowEnabled` INTEGER NOT NULL,
            `animationStyle` TEXT NOT NULL,
            `sparkleEnabled` INTEGER NOT NULL,
            `showDurationBadge` INTEGER NOT NULL,
            `durationLabelPrefix` TEXT NOT NULL,
            `durationLabelSuffix` TEXT NOT NULL,
            `compactBadgeEnabled` INTEGER NOT NULL,
            `compactBadgeStyle` TEXT NOT NULL,
            `badgeIconUrl` TEXT NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`level`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `cp_hearts` (
            `heartId` TEXT NOT NULL,
            `name` TEXT NOT NULL,
            `description` TEXT NOT NULL,
            `mediaUrl` TEXT NOT NULL,
            `mimeType` TEXT NOT NULL,
            `isAnimated` INTEGER NOT NULL,
            `defaultScale` REAL NOT NULL,
            `defaultOffsetY` REAL NOT NULL,
            `glowColorHex` INTEGER NOT NULL,
            `glowEnabled` INTEGER NOT NULL,
            `animationStyle` TEXT NOT NULL,
            `assignedLevelsCsv` TEXT NOT NULL,
            `isEnabled` INTEGER NOT NULL,
            `createdBy` TEXT NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`heartId`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `cp_card_designs` (
            `designId` TEXT NOT NULL,
            `name` TEXT NOT NULL,
            `targetLevel` INTEGER NOT NULL,
            `status` TEXT NOT NULL,
            `primaryColorHex` INTEGER NOT NULL,
            `secondaryColorHex` INTEGER NOT NULL,
            `borderColorHex` INTEGER NOT NULL,
            `heartColorHex` INTEGER NOT NULL,
            `glowColorHex` INTEGER NOT NULL,
            `textColorHex` INTEGER NOT NULL,
            `backgroundColorHex` INTEGER NOT NULL,
            `gradientStartHex` INTEGER NOT NULL,
            `gradientEndHex` INTEGER NOT NULL,
            `backgroundImageUrl` TEXT NOT NULL,
            `frameImageUrl` TEXT NOT NULL,
            `heartId` TEXT NOT NULL,
            `animationStyle` TEXT NOT NULL,
            `aiPrompt` TEXT NOT NULL,
            `aiSummary` TEXT NOT NULL,
            `createdBy` TEXT NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`designId`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `profile_cards` (
            `cardId` TEXT NOT NULL,
            `name` TEXT NOT NULL,
            `description` TEXT NOT NULL,
            `mediaUrl` TEXT NOT NULL,
            `primaryColorHex` INTEGER NOT NULL,
            `secondaryColorHex` INTEGER NOT NULL,
            `borderColorHex` INTEGER NOT NULL,
            `textColorHex` INTEGER NOT NULL,
            `isAnimated` INTEGER NOT NULL,
            `coinPrice` INTEGER NOT NULL,
            `isFree` INTEGER NOT NULL,
            `isVipOnly` INTEGER NOT NULL,
            `minVipLevel` INTEGER NOT NULL,
            `durationDays` INTEGER NOT NULL,
            `isEnabled` INTEGER NOT NULL,
            `sortOrder` INTEGER NOT NULL,
            `status` TEXT NOT NULL,
            `createdBy` TEXT NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`cardId`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `floating_screens` (
            `screenId` TEXT NOT NULL,
            `name` TEXT NOT NULL,
            `description` TEXT NOT NULL,
            `mediaUrl` TEXT NOT NULL,
            `videoUrl` TEXT NOT NULL,
            `animationStyle` TEXT NOT NULL,
            `primaryColorHex` INTEGER NOT NULL,
            `secondaryColorHex` INTEGER NOT NULL,
            `durationSec` INTEGER NOT NULL,
            `coinPrice` INTEGER NOT NULL,
            `isFree` INTEGER NOT NULL,
            `isVipOnly` INTEGER NOT NULL,
            `minVipLevel` INTEGER NOT NULL,
            `durationDays` INTEGER NOT NULL,
            `isEnabled` INTEGER NOT NULL,
            `sortOrder` INTEGER NOT NULL,
            `status` TEXT NOT NULL,
            `createdBy` TEXT NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`screenId`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `admin_badge_config` (
            `id` TEXT NOT NULL,
            `badgeName` TEXT NOT NULL,
            `badgeIconUrl` TEXT NOT NULL,
            `adminCrownColorHex` INTEGER NOT NULL,
            `leaderCrownColorHex` INTEGER NOT NULL,
            `superAdminColorHex` INTEGER NOT NULL,
            `officialColorHex` INTEGER NOT NULL,
            `showInRooms` INTEGER NOT NULL,
            `showInChat` INTEGER NOT NULL,
            `showInProfile` INTEGER NOT NULL,
            `showInLeaderboards` INTEGER NOT NULL,
            `isEnabled` INTEGER NOT NULL,
            `updatedBy` TEXT NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
      }
    }

    val MIGRATION_19_20 = object : Migration(19, 20) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE payout_requests ADD COLUMN paymentProofUrl TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE payout_requests ADD COLUMN paymentTransactionId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE payout_requests ADD COLUMN accountHolderName TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE payout_requests ADD COLUMN maskedAccountDetails TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE payout_requests ADD COLUMN settlementUpdatedAt INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE payout_requests ADD COLUMN diamondRefunded INTEGER NOT NULL DEFAULT 0")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `profile_visits` (
            `id` TEXT NOT NULL,
            `profileUserId` TEXT NOT NULL,
            `visitorUserId` TEXT NOT NULL,
            `visitorLivoId` INTEGER NOT NULL,
            `visitorName` TEXT NOT NULL,
            `visitorAvatar` TEXT NOT NULL,
            `visitedAt` INTEGER NOT NULL,
            `visitCount` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
      }
    }

    val MIGRATION_20_21 = object : Migration(20, 21) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE dynamic_gifts ADD COLUMN videoUrl TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE dynamic_gifts ADD COLUMN section TEXT NOT NULL DEFAULT 'normal'")
      }
    }

    val MIGRATION_21_22 = object : Migration(21, 22) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE entry_effects ADD COLUMN targetType TEXT NOT NULL DEFAULT 'EQUIPPED'")
        db.execSQL("ALTER TABLE entry_effects ADD COLUMN targetValue TEXT NOT NULL DEFAULT ''")
      }
    }

    val MIGRATION_22_23 = object : Migration(22, 23) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE vip_levels ADD COLUMN hasAvatarFrame INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE vip_levels ADD COLUMN hasEntryEffect INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE vip_levels ADD COLUMN hasChatBubble INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE vip_levels ADD COLUMN hasSoundWaveRing INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE vip_levels ADD COLUMN hasProfileCard INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE vip_levels ADD COLUMN hasVipBadge INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE vip_levels ADD COLUMN hasNameColor INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE vip_levels ADD COLUMN hasExclusiveEmojis INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE vip_levels ADD COLUMN hasExclusiveGifts INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE vip_levels ADD COLUMN avatarFrameId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE vip_levels ADD COLUMN entryEffectId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE vip_levels ADD COLUMN chatBubbleId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE vip_levels ADD COLUMN soundWaveId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE vip_levels ADD COLUMN profileCardId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE vip_levels ADD COLUMN badgeIconUrl TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE vip_levels ADD COLUMN nameColorEndHex INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE vip_levels ADD COLUMN sampleBubbleText TEXT NOT NULL DEFAULT 'Welcome to MILO VIP!'")
        db.execSQL("ALTER TABLE vip_levels ADD COLUMN minSpendCoins INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE vip_levels ADD COLUMN durationDaysDefault INTEGER NOT NULL DEFAULT 30")
      }
    }

    val MIGRATION_23_24 = object : Migration(23, 24) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS `role_permissions` (`roleKey` TEXT NOT NULL, `canCreateAssets` INTEGER NOT NULL, `canPublishAssets` INTEGER NOT NULL, `canSendAssets` INTEGER NOT NULL, `canSendGifts` INTEGER NOT NULL, `canSendVip` INTEGER NOT NULL, `canManageUsers` INTEGER NOT NULL, `canViewReports` INTEGER NOT NULL, `canAccessStore` INTEGER NOT NULL, `maxVipGiftLevel` INTEGER NOT NULL, `maxDailyAssetSends` INTEGER NOT NULL, `updatedBy` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`roleKey`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `role_assignments` (`id` TEXT NOT NULL, `userId` TEXT NOT NULL, `userLivoId` INTEGER NOT NULL, `userName` TEXT NOT NULL, `roleKey` TEXT NOT NULL, `status` TEXT NOT NULL, `assignedBy` TEXT NOT NULL, `assignedByUid` TEXT NOT NULL, `assignedAt` INTEGER NOT NULL, `expiresAt` INTEGER NOT NULL, `notes` TEXT NOT NULL, PRIMARY KEY(`id`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `role_assets` (`assetId` TEXT NOT NULL, `assetName` TEXT NOT NULL, `assetType` TEXT NOT NULL, `targetRole` TEXT NOT NULL, `imageUrl` TEXT NOT NULL, `animationUrl` TEXT NOT NULL, `description` TEXT NOT NULL, `coinPrice` INTEGER NOT NULL, `durationDays` INTEGER NOT NULL, `category` TEXT NOT NULL, `createdBy` TEXT NOT NULL, `createdByUid` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `status` TEXT NOT NULL, `isEnabled` INTEGER NOT NULL, PRIMARY KEY(`assetId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `assistant_official_accounts` (`userId` TEXT NOT NULL, `userLivoId` INTEGER NOT NULL, `userName` TEXT NOT NULL, `userAvatar` TEXT NOT NULL, `status` TEXT NOT NULL, `assignedUsersCount` INTEGER NOT NULL, `dailySendLimit` INTEGER NOT NULL, `maxVipLevel` INTEGER NOT NULL, `assignedBy` TEXT NOT NULL, `assignedAt` INTEGER NOT NULL, `expiresAt` INTEGER NOT NULL, `notes` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`userId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `asset_inventory` (`inventoryId` TEXT NOT NULL, `userId` TEXT NOT NULL, `userLivoId` INTEGER NOT NULL, `userName` TEXT NOT NULL, `assetId` TEXT NOT NULL, `assetName` TEXT NOT NULL, `assetType` TEXT NOT NULL, `targetRole` TEXT NOT NULL, `imageUrl` TEXT NOT NULL, `animationUrl` TEXT NOT NULL, `isEquipped` INTEGER NOT NULL, `assignedBy` TEXT NOT NULL, `assignedByUid` TEXT NOT NULL, `acquiredAt` INTEGER NOT NULL, `expiresAt` INTEGER NOT NULL, `status` TEXT NOT NULL, PRIMARY KEY(`inventoryId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `asset_delivery_history` (`deliveryId` TEXT NOT NULL, `assetId` TEXT NOT NULL, `assetName` TEXT NOT NULL, `assetType` TEXT NOT NULL, `targetRole` TEXT NOT NULL, `recipientUserId` TEXT NOT NULL, `recipientLivoId` INTEGER NOT NULL, `recipientName` TEXT NOT NULL, `senderUserId` TEXT NOT NULL, `senderName` TEXT NOT NULL, `senderRole` TEXT NOT NULL, `durationDays` INTEGER NOT NULL, `coinPrice` INTEGER NOT NULL, `expiresAt` INTEGER NOT NULL, `deliveryType` TEXT NOT NULL, `notes` TEXT NOT NULL, `status` TEXT NOT NULL, `deliveredAt` INTEGER NOT NULL, PRIMARY KEY(`deliveryId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `asset_drafts` (`draftId` TEXT NOT NULL, `linkedAssetId` TEXT NOT NULL, `assetName` TEXT NOT NULL, `assetType` TEXT NOT NULL, `targetRole` TEXT NOT NULL, `imageUrl` TEXT NOT NULL, `animationUrl` TEXT NOT NULL, `description` TEXT NOT NULL, `coinPrice` INTEGER NOT NULL, `durationDays` INTEGER NOT NULL, `category` TEXT NOT NULL, `createdBy` TEXT NOT NULL, `createdByUid` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `status` TEXT NOT NULL, PRIMARY KEY(`draftId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `asset_categories` (`categoryId` TEXT NOT NULL, `name` TEXT NOT NULL, `assetType` TEXT NOT NULL, `description` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, `isEnabled` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`categoryId`))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `role_activity_logs` (`logId` TEXT NOT NULL, `actorUid` TEXT NOT NULL, `actorName` TEXT NOT NULL, `actorRole` TEXT NOT NULL, `targetRole` TEXT NOT NULL, `targetUserId` TEXT NOT NULL, `action` TEXT NOT NULL, `summary` TEXT NOT NULL, `assetId` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`logId`))""")
      }
    }

    val MIGRATION_24_25 = object : Migration(24, 25) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS `coin_profit_records` (`profitId` TEXT NOT NULL, `sourceTxId` TEXT NOT NULL, `userId` TEXT NOT NULL, `userLivoId` INTEGER NOT NULL, `username` TEXT NOT NULL, `profitSource` TEXT NOT NULL, `itemCategory` TEXT NOT NULL, `itemName` TEXT NOT NULL, `originalTransactionAmount` INTEGER NOT NULL, `eligibleFeeAmount` INTEGER NOT NULL, `profitPercentage` INTEGER NOT NULL, `officialProfitAmount` INTEGER NOT NULL, `status` TEXT NOT NULL, `isReversal` INTEGER NOT NULL, `reversalOfProfitId` TEXT NOT NULL, `note` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`profitId`))""")
        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_coin_profit_records_sourceTxId` ON `coin_profit_records` (`sourceTxId`)""")
        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_coin_profit_records_profitSource_timestamp` ON `coin_profit_records` (`profitSource`, `timestamp`)""")
        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_coin_profit_records_userId_timestamp` ON `coin_profit_records` (`userId`, `timestamp`)""")

        db.execSQL("""CREATE TABLE IF NOT EXISTS `lucky_gift_transactions` (`id` TEXT NOT NULL, `sourceTxId` TEXT NOT NULL, `rewardTxId` TEXT NOT NULL, `senderUserId` TEXT NOT NULL, `senderLivoId` INTEGER NOT NULL, `senderName` TEXT NOT NULL, `receiverUserId` TEXT NOT NULL, `receiverName` TEXT NOT NULL, `roomId` TEXT NOT NULL, `giftId` TEXT NOT NULL, `giftName` TEXT NOT NULL, `quantity` INTEGER NOT NULL, `totalCoinsSpent` INTEGER NOT NULL, `multiplier` INTEGER NOT NULL, `rewardCoins` INTEGER NOT NULL, `prizePoolAfterCoins` INTEGER NOT NULL, `officialProfitCoins` INTEGER NOT NULL, `status` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`id`))""")
        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_lucky_gift_transactions_sourceTxId` ON `lucky_gift_transactions` (`sourceTxId`)""")
        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_lucky_gift_transactions_senderUserId_timestamp` ON `lucky_gift_transactions` (`senderUserId`, `timestamp`)""")

        db.execSQL("""CREATE TABLE IF NOT EXISTS `game_profit_transactions` (`id` TEXT NOT NULL, `betTxId` TEXT NOT NULL, `settleTxId` TEXT NOT NULL, `gameId` TEXT NOT NULL, `roundId` TEXT NOT NULL, `userId` TEXT NOT NULL, `userLivoId` INTEGER NOT NULL, `username` TEXT NOT NULL, `stakeAmount` INTEGER NOT NULL, `payoutAmount` INTEGER NOT NULL, `officialProfitCoins` INTEGER NOT NULL, `status` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`id`))""")
        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_game_profit_transactions_betTxId` ON `game_profit_transactions` (`betTxId`)""")
        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_game_profit_transactions_userId_timestamp` ON `game_profit_transactions` (`userId`, `timestamp`)""")

        db.execSQL("""CREATE TABLE IF NOT EXISTS `vip_purchases` (`purchaseId` TEXT NOT NULL, `sourceTxId` TEXT NOT NULL, `buyerUserId` TEXT NOT NULL, `buyerLivoId` INTEGER NOT NULL, `buyerName` TEXT NOT NULL, `recipientUserId` TEXT NOT NULL, `recipientLivoId` INTEGER NOT NULL, `recipientName` TEXT NOT NULL, `isGift` INTEGER NOT NULL, `vipLevel` INTEGER NOT NULL, `durationDays` INTEGER NOT NULL, `configuredPriceCoins` INTEGER NOT NULL, `netCoinsCharged` INTEGER NOT NULL, `officialProfitCoins` INTEGER NOT NULL, `isPaidPurchase` INTEGER NOT NULL, `startsAt` INTEGER NOT NULL, `expiresAt` INTEGER NOT NULL, `status` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`purchaseId`))""")
        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_vip_purchases_sourceTxId` ON `vip_purchases` (`sourceTxId`)""")

        db.execSQL("""CREATE TABLE IF NOT EXISTS `store_purchases` (`purchaseId` TEXT NOT NULL, `sourceTxId` TEXT NOT NULL, `userId` TEXT NOT NULL, `userLivoId` INTEGER NOT NULL, `username` TEXT NOT NULL, `itemId` TEXT NOT NULL, `itemName` TEXT NOT NULL, `itemCategory` TEXT NOT NULL, `durationDays` INTEGER NOT NULL, `configuredPriceCoins` INTEGER NOT NULL, `officialProfitCoins` INTEGER NOT NULL, `isPaidPurchase` INTEGER NOT NULL, `status` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`purchaseId`))""")
        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_store_purchases_sourceTxId` ON `store_purchases` (`sourceTxId`)""")

        db.execSQL("""CREATE TABLE IF NOT EXISTS `official_reward_history` (`rewardId` TEXT NOT NULL, `senderAdminId` TEXT NOT NULL, `senderAdminLivoId` INTEGER NOT NULL, `senderAdminName` TEXT NOT NULL, `receiverUserId` TEXT NOT NULL, `receiverLivoId` INTEGER NOT NULL, `receiverName` TEXT NOT NULL, `receiverAvatar` TEXT NOT NULL, `category` TEXT NOT NULL, `itemId` TEXT NOT NULL, `itemName` TEXT NOT NULL, `coinAmount` INTEGER NOT NULL, `vipLevel` INTEGER NOT NULL, `durationDays` INTEGER NOT NULL, `expiresAt` INTEGER NOT NULL, `isPaidRevenue` INTEGER NOT NULL, `note` TEXT NOT NULL, `status` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`rewardId`))""")
        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_official_reward_history_receiverUserId_timestamp` ON `official_reward_history` (`receiverUserId`, `timestamp`)""")

        db.execSQL("""CREATE TABLE IF NOT EXISTS `rocket_launch_transactions` (`txId` TEXT NOT NULL, `roomId` TEXT NOT NULL, `roomName` TEXT NOT NULL, `senderUserId` TEXT NOT NULL, `senderName` TEXT NOT NULL, `giftTxId` TEXT NOT NULL, `coinsContributed` INTEGER NOT NULL, `rocketLevelBefore` INTEGER NOT NULL, `rocketLevelAfter` INTEGER NOT NULL, `totalCoinsAfter` INTEGER NOT NULL, `launched` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`txId`))""")
      }
    }

    val MIGRATION_25_26 = object : Migration(25, 26) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE users ADD COLUMN regionCode TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE users ADD COLUMN regionName TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE users ADD COLUMN regionLocked INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE users ADD COLUMN regionLockedAt INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE users ADD COLUMN regionUpdatedBy TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE users ADD COLUMN regionUpdatedAt INTEGER NOT NULL DEFAULT 0")

        db.execSQL("ALTER TABLE rooms ADD COLUMN regionCode TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE rooms ADD COLUMN countryCode TEXT NOT NULL DEFAULT ''")

        db.execSQL("ALTER TABLE agencies ADD COLUMN regionCode TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE agencies ADD COLUMN regionName TEXT NOT NULL DEFAULT ''")

        db.execSQL("ALTER TABLE room_events ADD COLUMN regionCode TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE room_events ADD COLUMN countryCode TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE room_events ADD COLUMN countryFlag TEXT NOT NULL DEFAULT ''")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `region_change_history` (
            `id` TEXT NOT NULL,
            `targetUserId` TEXT NOT NULL,
            `targetLivoId` INTEGER NOT NULL,
            `targetUserName` TEXT NOT NULL,
            `previousRegionCode` TEXT NOT NULL,
            `previousRegionName` TEXT NOT NULL,
            `previousCountryCode` TEXT NOT NULL,
            `previousCountryName` TEXT NOT NULL,
            `newRegionCode` TEXT NOT NULL,
            `newRegionName` TEXT NOT NULL,
            `newCountryCode` TEXT NOT NULL,
            `newCountryName` TEXT NOT NULL,
            `changedByUserId` TEXT NOT NULL,
            `changedByLivoId` INTEGER NOT NULL,
            `changedByName` TEXT NOT NULL,
            `changedByRole` TEXT NOT NULL,
            `reason` TEXT NOT NULL,
            `actionType` TEXT NOT NULL,
            `timestamp` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_region_change_history_targetUserId_timestamp` ON `region_change_history` (`targetUserId`, `timestamp`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_region_change_history_targetLivoId_timestamp` ON `region_change_history` (`targetLivoId`, `timestamp`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_region_change_history_timestamp` ON `region_change_history` (`timestamp`)")
      }
    }

    fun getDatabase(context: Context): LivoDatabase {
      return INSTANCE ?: synchronized(this) {
        val instance = Room.databaseBuilder(
          context.applicationContext,
          LivoDatabase::class.java,
          "livo_production.db"
        )
          .addMigrations(
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9,
            MIGRATION_9_10,
            MIGRATION_10_11,
            MIGRATION_11_12,
            MIGRATION_12_13,
            MIGRATION_13_14,
            MIGRATION_14_15,
            MIGRATION_15_16,
            MIGRATION_16_17,
            MIGRATION_17_18,
            MIGRATION_18_19,
            MIGRATION_19_20,
            MIGRATION_20_21,
            MIGRATION_21_22,
            MIGRATION_22_23,
            MIGRATION_23_24,
            MIGRATION_24_25,
            MIGRATION_25_26
          )
          .fallbackToDestructiveMigration()
          .build()
        INSTANCE = instance
        instance
      }
    }
  }
}
