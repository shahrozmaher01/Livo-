package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

// ============================================================================
// Enterprise RBAC Permission Categories (19 Granular Permissions)
// ============================================================================
enum class EnterprisePermission(val displayName: String, val description: String) {
  VIEW("View", "View records, dashboards, and profiles"),
  CREATE("Create", "Create subordinate panels, agencies, or records"),
  EDIT("Edit", "Modify settings, metadata, or active profiles"),
  DELETE("Delete", "Remove non-protected records or revoke access"),
  APPROVE("Approve", "Approve pending workflow requests"),
  REJECT("Reject", "Reject pending workflow requests"),
  ASSIGN("Assign", "Assign roles, moderators, owners, and VIP levels"),
  TRANSFER("Transfer", "Transfer hosts, agencies, or balances"),
  MANAGE("Manage", "Manage rooms, gifts, settings, and system modules"),
  EXPORT("Export", "Export PDF & CSV/Excel operational reports"),
  VIEW_HISTORY("View History", "Inspect audit, financial, and login history"),
  SUSPEND("Suspend", "Temporarily suspend panels, users, or agencies"),
  RESTORE("Restore", "Reactivate suspended panels or accounts"),
  FINANCIAL_ACCESS("Financial Access", "View financial ledgers and payouts"),
  USER_MANAGEMENT("User Management", "Ban, unban, warn, and verify users"),
  AGENCY_MANAGEMENT("Agency Management", "Create, review, and oversee agencies"),
  HOST_MANAGEMENT("Host Management", "Assign, transfer, and monitor hosts"),
  COIN_MANAGEMENT("Coin Management", "Allocate inventory and process coin orders"),
  REPORTS_ACCESS("Reports Access", "Query multi-filter operational analytics");

  companion object {
    val ALL: Set<EnterprisePermission> = values().toSet()

    fun fromCsv(csv: String): Set<EnterprisePermission> {
      if (csv.isBlank()) return emptySet()
      return csv.split(",")
        .mapNotNull { token -> runCatching { valueOf(token.trim()) }.getOrNull() }
        .toSet()
    }

    fun toCsv(perms: Collection<EnterprisePermission>): String =
      perms.distinct().joinToString(",") { it.name }

    fun defaultCeilingFor(panelType: PanelType): Set<EnterprisePermission> = when (panelType) {
      PanelType.OFFICIAL -> ALL
      PanelType.ASSISTANT_OFFICIAL -> setOf(
        VIEW, CREATE, EDIT, APPROVE, REJECT, ASSIGN, VIEW_HISTORY, USER_MANAGEMENT, REPORTS_ACCESS
      )
      PanelType.MANAGER -> setOf(
        VIEW, CREATE, EDIT, APPROVE, REJECT, ASSIGN, TRANSFER, MANAGE, SUSPEND, RESTORE,
        EXPORT, VIEW_HISTORY, FINANCIAL_ACCESS, USER_MANAGEMENT, AGENCY_MANAGEMENT,
        HOST_MANAGEMENT, COIN_MANAGEMENT, REPORTS_ACCESS
      )
      PanelType.SUPER_ADMIN -> setOf(
        VIEW, CREATE, EDIT, APPROVE, REJECT, ASSIGN, TRANSFER, MANAGE, SUSPEND, RESTORE,
        EXPORT, VIEW_HISTORY, USER_MANAGEMENT, AGENCY_MANAGEMENT, HOST_MANAGEMENT, REPORTS_ACCESS
      )
      PanelType.ADMIN -> setOf(
        VIEW, EDIT, SUSPEND, RESTORE, VIEW_HISTORY, USER_MANAGEMENT, REPORTS_ACCESS
      )
      PanelType.ADMIN_LEADER -> setOf(
        VIEW, CREATE, EDIT, APPROVE, REJECT, ASSIGN, SUSPEND, RESTORE, EXPORT,
        VIEW_HISTORY, USER_MANAGEMENT, REPORTS_ACCESS
      )
      PanelType.BD -> setOf(
        VIEW, CREATE, EDIT, AGENCY_MANAGEMENT, HOST_MANAGEMENT, REPORTS_ACCESS
      )
      PanelType.BD_LEADER -> setOf(
        VIEW, CREATE, EDIT, APPROVE, REJECT, ASSIGN, TRANSFER, EXPORT,
        VIEW_HISTORY, AGENCY_MANAGEMENT, HOST_MANAGEMENT, REPORTS_ACCESS
      )
      PanelType.AGENCY -> setOf(
        VIEW, CREATE, EDIT, HOST_MANAGEMENT, REPORTS_ACCESS
      )
      PanelType.AGENCY_LEADER -> setOf(
        VIEW, CREATE, EDIT, APPROVE, REJECT, ASSIGN, TRANSFER, HOST_MANAGEMENT, REPORTS_ACCESS
      )
      PanelType.HOSTING -> setOf(VIEW, REPORTS_ACCESS)
      PanelType.COIN_RESELLER -> setOf(VIEW, CREATE, TRANSFER, COIN_MANAGEMENT, FINANCIAL_ACCESS, REPORTS_ACCESS)
      PanelType.SUPER_COIN_RESELLER -> setOf(
        VIEW, CREATE, EDIT, APPROVE, TRANSFER, COIN_MANAGEMENT, FINANCIAL_ACCESS,
        EXPORT, VIEW_HISTORY, REPORTS_ACCESS
      )
    }
  }
}

enum class EnterpriseNavSection(val title: String) {
  DASHBOARD("Dashboard"),
  MANAGEMENT("Management"),
  USERS("Users"),
  AGENCIES("Agencies"),
  BD("BD"),
  HOSTING("Hosting"),
  COIN_RESELLERS("Coin Resellers"),
  FINANCE("Finance"),
  REQUESTS("Requests"),
  REPORTS("Reports"),
  NOTIFICATIONS("Notifications"),
  SETTINGS("Settings")
}

enum class OfficialControlModule(val number: Int, val title: String, val subtitle: String) {
  SUPER_DASHBOARD(1, "Super Dashboard", "Master KPIs & quick launch"),
  USER_MANAGEMENT(2, "User Management", "Search, edit, verify, ban, suspend, social"),
  ROOM_MANAGEMENT(3, "Room Management", "Create, edit, lock, close, seats, chat"),
  WALLET_MANAGEMENT(4, "Wallet Management", "Adjust coins, diamonds, inspect wallets"),
  COIN_MANAGEMENT(5, "Coin Management", "Rates, packages, coin ledger & allocations"),
  DIAMOND_MANAGEMENT(6, "Diamond Management", "Balances, exchanges, diamond payouts"),
  VIP_MANAGEMENT(7, "VIP Management", "VIP 1–7 tiers, prices, assign & revoke"),
  GIFT_MANAGEMENT(8, "Gift Management", "Gifts, lucky gifts, frames, effects"),
  AGENCY_MANAGEMENT(9, "Agency Management", "Approve, transfer hosts, commissions"),
  BD_MANAGEMENT(10, "BD Management", "BD teams, leaders & performance"),
  RESELLER_MANAGEMENT(11, "Reseller Management", "Resellers, Super Resellers, stock"),
  ADMIN_MANAGEMENT(12, "Admin Management", "12-tier admin hierarchy & accounts"),
  PERMISSION_MANAGEMENT(13, "Permission Management", "Granular 19-permission RBAC matrix"),
  REPORTS_MANAGEMENT(14, "Reports Management", "User/room reports & moderation"),
  NOTIFICATIONS(15, "Notifications", "Global, role & targeted broadcasts"),
  APP_CONFIGURATION(16, "App Configuration", "Maintenance, force update, feature flags"),
  SECURITY_CENTER(17, "Security Center", "Active sessions, revoke, auth settings"),
  AUDIT_LOGS(18, "Audit Logs", "Immutable Super Official audit trail"),
  FINANCIAL_ANALYTICS(19, "Financial Analytics", "Real revenue, coin & diamond metrics"),
  SYSTEM_MONITORING(20, "System Monitoring", "Live health, rooms, sync & backups"),
  EFFECT_MANAGEMENT(21, "Effect Management", "Gift/Entry effects, VIP 0–7 & Audio Library"),
  COIN_PROFIT(22, "Coin Profit", "10%/30%/100% revenue, refunds & history"),
  OFFICIAL_REWARDS(23, "Rewards", "Send free Coins, VIP & cosmetics"),
  REGION_CONTROL(24, "Region Control", "Search users, reassign locked region/country & audit log")
}

// ============================================================================
// Enterprise Departments (Manager Isolation)
// ============================================================================
@Entity(tableName = "departments")
data class DepartmentEntity(
  @PrimaryKey val id: String = "DEPT-${UUID.randomUUID().toString().take(8).uppercase()}",
  val name: String,
  val code: String,
  val managerUserId: String? = null,
  val status: String = "ACTIVE",
  val createdAt: Long = System.currentTimeMillis()
)

// ============================================================================
// Enterprise 12-Level Panel Instance Entity
// ============================================================================
@Entity(tableName = "enterprise_panels")
data class EnterprisePanelEntity(
  @PrimaryKey val panelId: String, // e.g. PNL-L2-XXXXXXXX
  val accountId: String, // e.g. ACC-XXXXXXXX
  val userId: String,
  val userLivoId: Long,
  val userName: String,
  val userAvatar: String = "",
  val parentPanelId: String? = null,
  val parentUserId: String? = null,
  val departmentId: String = "GLOBAL",
  val panelType: String, // PanelType.name
  val hierarchyLevel: Int, // 1..12
  val permissionsCsv: String,
  val createdAt: Long = System.currentTimeMillis(),
  val expiresAt: Long = -1L, // -1 = permanent
  val durationDays: Int = -1,
  val status: String = "ACTIVE", // ACTIVE, SUSPENDED, EXPIRED, REVOKED
  val maxAccountLimit: Int = 0, // 0 = unlimited
  val coinInventoryLimit: Long = 0L,
  val expiryWarningSent: Boolean = false,
  val notes: String = "",
  val createdBy: String = "SYSTEM"
)

// ============================================================================
// BD & BD Leader Profiles
// ============================================================================
@Entity(tableName = "bd_profiles")
data class BdProfileEntity(
  @PrimaryKey val bdId: String, // e.g. BD-XXXXXXXX
  val userId: String,
  val userLivoId: Long,
  val name: String,
  val panelId: String,
  val isLeader: Boolean = false,
  val leaderUserId: String? = null,
  val assignedAdminUserId: String? = null,
  val departmentId: String = "GLOBAL",
  val status: String = "ACTIVE", // PENDING, ACTIVE, SUSPENDED
  val pendingCommission: Long = 0L,
  val approvedCommission: Long = 0L,
  val totalPaidOut: Long = 0L,
  val createdAt: Long = System.currentTimeMillis()
)

// ============================================================================
// Host Profile Entity (Verified Hosting Records)
// ============================================================================
@Entity(tableName = "host_profiles")
data class HostProfileEntity(
  @PrimaryKey val hostUserId: String,
  val hostLivoId: Long,
  val hostName: String,
  val agencyId: String? = null,
  val bdId: String? = null,
  val panelId: String? = null,
  val status: String = "ACTIVE", // PENDING, ACTIVE, SUSPENDED
  val pendingEarnings: Long = 0L,
  val approvedEarnings: Long = 0L,
  val paidOutEarnings: Long = 0L,
  val joinedAt: Long = System.currentTimeMillis()
)

// ============================================================================
// Coin Reseller & Super Coin Reseller Inventory Profiles
// ============================================================================
@Entity(tableName = "reseller_profiles")
data class ResellerProfileEntity(
  @PrimaryKey val resellerId: String, // e.g. RSL-XXXXXXXX
  val userId: String,
  val userLivoId: Long,
  val name: String,
  val panelId: String,
  val isSuperReseller: Boolean = false,
  val parentResellerUserId: String? = null,
  val assignedAdminUserId: String? = null,
  val status: String = "ACTIVE", // ACTIVE, SUSPENDED
  val assignedCoinLimit: Long = 0L,
  val availableCoinInventory: Long = 0L,
  val totalDistributedCoins: Long = 0L,
  val successfulOrders: Int = 0,
  val pendingOrders: Int = 0,
  val failedOrders: Int = 0,
  val reversedOrders: Int = 0,
  val createdAt: Long = System.currentTimeMillis(),
  val avatarUrl: String = "",
  val contactInfo: String = "",
  val paymentMethods: String = "",
  val exchangeRatePer10kDiamonds: Double = 0.02,
  val currencyCode: String = "USD",
  val minWithdrawalDiamonds: Long = 50000L,
  val maxWithdrawalDiamonds: Long = 10000000L,
  val isOnline: Boolean = true
)

// ============================================================================
// Centralized Multi-Bucket Financial Ledger
// ============================================================================
enum class FinancialBucket(val label: String) {
  USER_COINS("User Coins"),
  USER_DIAMONDS("User Diamonds"),
  RESELLER_INVENTORY("Reseller Coin Inventory"),
  HOST_EARNINGS("Host Earnings"),
  AGENCY_EARNINGS("Agency Earnings"),
  BD_COMMISSION("BD Commission"),
  PLATFORM_REVENUE("Platform Revenue")
}

enum class LedgerTxStatus {
  PENDING,
  PROCESSING,
  COMPLETED,
  FAILED,
  CANCELLED,
  REVERSED
}

@Entity(tableName = "financial_ledger")
data class FinancialLedgerEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val transactionId: String, // e.g. LED-XXXXXXXX
  val senderId: String,
  val senderBucket: String,
  val receiverId: String,
  val receiverBucket: String,
  val amount: Long,
  val currencyType: String, // COINS, DIAMONDS, USD_CENTS, COMMISSION
  val transactionType: String, // COIN_ALLOCATION, RESELLER_SALE, GIFT_VALUE, PAYOUT, COMMISSION_SETTLEMENT, ADMIN_ADJUSTMENT
  val status: String = LedgerTxStatus.COMPLETED.name,
  val source: String = "PLATFORM",
  val relatedRoomId: String? = null,
  val approvedById: String? = null,
  val approvalNote: String = "",
  val timestamp: Long = System.currentTimeMillis()
)

// ============================================================================
// Configurable Commission Plans & Records (Zero Invented Defaults)
// ============================================================================
@Entity(tableName = "commission_plans")
data class CommissionPlanEntity(
  @PrimaryKey val id: String = "PLAN-${UUID.randomUUID().toString().take(8).uppercase()}",
  val planName: String,
  val targetRole: String, // PanelType.name (e.g. BD, AGENCY, HOSTING, COIN_RESELLER)
  val isPercentage: Boolean = true,
  val rateValue: Double, // Owner-configured (% or fixed units)
  val applicableActivity: String, // GIFT_VALUE, HOST_DIAMONDS, COIN_RESALE, AGENCY_REVENUE
  val effectiveDate: Long = System.currentTimeMillis(),
  val expiryDate: Long = -1L,
  val approvalAuthority: String = PanelType.OFFICIAL.name,
  val status: String = "ACTIVE", // ACTIVE, PAUSED, EXPIRED
  val createdBy: String,
  val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "commission_records")
data class CommissionRecordEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val sourceTransactionId: String,
  val beneficiaryUserId: String,
  val beneficiaryLivoId: Long,
  val beneficiaryRole: String,
  val planId: String,
  val planName: String,
  val baseAmount: Long,
  val commissionAmount: Long,
  val status: String = "PENDING", // PENDING, APPROVED, SETTLED, REJECTED
  val approvedById: String? = null,
  val createdAt: Long = System.currentTimeMillis(),
  val settledAt: Long? = null
)

// ============================================================================
// Centralized Request & Approval Management (All 13 Request Types)
// ============================================================================
enum class WorkflowRequestType(val displayName: String, val isFinancial: Boolean) {
  NEW_BD_APP("New BD Application", false),
  NEW_AGENCY_APP("New Agency Application", false),
  NEW_HOST_APP("New Host Application", false),
  AGENCY_TRANSFER("Agency Transfer Request", false),
  HOST_TRANSFER("Host Transfer Request", false),
  PANEL_CREATION("Panel Creation Request", false),
  PANEL_RENEWAL("Panel Renewal Request", false),
  PANEL_UPGRADE("Panel Upgrade Request", false),
  PANEL_SUSPENSION("Panel Suspension Request", false),
  COIN_ALLOCATION("Coin Allocation Request", true),
  COMMISSION_SETTLEMENT("Commission Settlement Request", true),
  PAYOUT_REQUEST("Payout Request", true),
  ACCOUNT_REACTIVATION("Account Reactivation Request", false)
}

@Entity(tableName = "workflow_requests")
data class WorkflowRequestEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val requestCode: String, // e.g. REQ-XXXXXXXX
  val requestType: String, // WorkflowRequestType.name
  val requesterId: String,
  val requesterLivoId: Long,
  val requesterName: String,
  val requesterRole: String,
  val assignedReviewerId: String? = null,
  val reviewerRole: String = PanelType.OFFICIAL.name,
  val targetEntityId: String = "",
  val targetLabel: String = "",
  val amount: Long = 0L,
  val payloadJson: String = "{}",
  val status: String = "PENDING", // PENDING, ESCALATED, APPROVED, REJECTED, CANCELLED
  val reviewNotes: String = "",
  val approvalHistoryJson: String = "[]",
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis()
)

// ============================================================================
// Security: Login Sessions & Internal Announcements
// ============================================================================
@Entity(tableName = "login_sessions")
data class LoginSessionEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val userId: String,
  val userLivoId: Long = 0L,
  val email: String,
  val deviceModel: String,
  val clientIp: String,
  val isSuccess: Boolean = true,
  val failureReason: String? = null,
  val isCurrent: Boolean = true,
  val loginAt: Long = System.currentTimeMillis(),
  val lastActiveAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "internal_announcements")
data class InternalAnnouncementEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val title: String,
  val content: String,
  val targetRole: String = "ALL",
  val senderId: String,
  val senderName: String,
  val createdAt: Long = System.currentTimeMillis()
)

// ============================================================================
// Enterprise Reports Catalog (All 14 Report Types) & Filter Query
// ============================================================================
enum class EnterpriseReportType(val displayName: String) {
  DAILY_SUMMARY("Daily Summary Report"),
  WEEKLY_PERFORMANCE("Weekly Performance Report"),
  MONTHLY_REVENUE("Monthly Revenue & Coin Report"),
  USER_ACTIVITY("User Activity Report"),
  HOST_PERFORMANCE("Host Performance Report"),
  AGENCY_PERFORMANCE("Agency Performance Report"),
  BD_PERFORMANCE("BD Performance Report"),
  COIN_RESELLER_SALES("Coin Reseller Sales Report"),
  SUPER_RESELLER_SUMMARY("Super Coin Reseller Summary Report"),
  COMMISSION_REPORT("Commission Report"),
  TRANSACTION_LEDGER("Transaction & Ledger Report"),
  PANEL_ASSIGNMENT_EXPIRY("Panel Assignment & Expiry Report"),
  REQUEST_APPROVAL("Request & Approval Report"),
  MODERATION_SECURITY_AUDIT("Moderation & Security Audit Report")
}

data class ReportFilterQuery(
  val reportType: EnterpriseReportType = EnterpriseReportType.DAILY_SUMMARY,
  val dateFrom: Long = 0L,
  val dateTo: Long = Long.MAX_VALUE,
  val userIdFilter: String = "",
  val agencyIdFilter: String = "",
  val bdIdFilter: String = "",
  val panelIdFilter: String = "",
  val transactionIdFilter: String = "",
  val statusFilter: String = ""
)

data class GeneratedReportRow(
  val col1: String,
  val col2: String,
  val col3: String,
  val col4: String,
  val col5: String
)

data class GeneratedReportResult(
  val reportType: EnterpriseReportType,
  val headers: List<String>,
  val rows: List<GeneratedReportRow>,
  val summaryText: String,
  val generatedAt: Long = System.currentTimeMillis()
)

// ============================================================================
// Owner 18-Metric Dashboard Snapshot
// ============================================================================
data class OwnerDashboardMetrics(
  val totalUsers: Int = 0,
  val onlineUsers: Int = 0,
  val activePanelsCount: Int = 0,
  val activeRoomsCount: Int = 0,
  val totalBds: Int = 0,
  val totalAgencies: Int = 0,
  val totalHosts: Int = 0,
  val totalCoinResellers: Int = 0,
  val totalSuperResellers: Int = 0,
  val totalUserCoins: Long = 0L,
  val totalResellerInventory: Long = 0L,
  val totalUserDiamonds: Long = 0L,
  val totalGiftVolumeCoins: Long = 0L,
  val totalPlatformRevenue: Long = 0L,
  val pendingRequestsCount: Int = 0,
  val pendingCommissions: Long = 0L,
  val expiringPanelsSoonCount: Int = 0,
  val unreadNotificationsCount: Int = 0
)

@Entity(tableName = "panel_invitations")
data class PanelInvitationEntity(
  @PrimaryKey val invitationId: String = "INV-${UUID.randomUUID().toString().take(10).uppercase()}",
  val senderUserId: String,
  val senderLivoId: Long,
  val senderName: String,
  val targetUserId: String,
  val targetLivoId: Long,
  val targetName: String,
  val targetAvatar: String = "",
  val panelType: String, // MANAGER, SUPER_ADMIN, BD, AGENCY, COIN_RESELLER, etc.
  val hierarchyLevel: Int,
  val permissionsCsv: String,
  val durationDays: Int = 30,
  val coinAllocationLimit: Long = 0L,
  val vipMaxLevelAllowed: Int = 0,
  val agencyName: String = "",
  val agencyCode: String = "",
  val regionCountryCode: String = "",
  val note: String = "",
  val status: String = "PENDING", // PENDING, ACCEPTED, REJECTED, CANCELLED, EXPIRED
  val createdAt: Long = System.currentTimeMillis(),
  val respondedAt: Long = 0L,
  val expiresAt: Long = System.currentTimeMillis() + 7L * 86_400_000L
)

@Entity(tableName = "admin_targets")
data class AdminTargetEntity(
  @PrimaryKey val targetId: String = "TGT-${UUID.randomUUID().toString().take(8).uppercase()}",
  val assigneeUserId: String,
  val assigneeLivoId: Long,
  val assigneeName: String,
  val panelType: String,
  val periodKey: String = "MONTHLY",
  val targetUsdCents: Long,
  val achievedUsdCents: Long = 0L,
  val targetDiamonds: Long = 0L,
  val achievedDiamonds: Long = 0L,
  val assignedByUid: String,
  val status: String = "ACTIVE", // ACTIVE, COMPLETED, CANCELLED
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "reel_moderation_logs")
data class ReelModerationLogEntity(
  @PrimaryKey val logId: String = "RMOD-${UUID.randomUUID().toString().take(8).uppercase()}",
  val reelId: String,
  val creatorId: String,
  val creatorLivoId: Long = 0L,
  val creatorName: String,
  val actorUserId: String,
  val actorRole: String,
  val action: String, // DELETE
  val reason: String,
  val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "vip_ceiling_overrides")
data class VipCeilingOverrideEntity(
  @PrimaryKey val userId: String,
  val panelType: String,
  val maxVipLevel: Int, // Default: BD=3, SUPER_ADMIN=4, Official=7
  val grantedByOfficialUid: String,
  val updatedAt: Long = System.currentTimeMillis()
)

