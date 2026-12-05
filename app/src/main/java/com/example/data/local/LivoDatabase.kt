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
    InternalAnnouncementEntity::class
  ],
  version = 6,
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

    fun getDatabase(context: Context): LivoDatabase {
      return INSTANCE ?: synchronized(this) {
        val instance = Room.databaseBuilder(
          context.applicationContext,
          LivoDatabase::class.java,
          "livo_production.db"
        )
          .addMigrations(MIGRATION_4_5, MIGRATION_5_6)
          .fallbackToDestructiveMigration()
          .build()
        INSTANCE = instance
        instance
      }
    }
  }
}
