package com.example.data.local

import androidx.room.*
import com.example.data.model.*
import kotlinx.coroutines.flow.Flow

@Dao
interface EnterpriseDao {
  // Departments
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertDepartment(dept: DepartmentEntity)

  @Query("SELECT * FROM departments ORDER BY createdAt DESC")
  fun observeDepartments(): Flow<List<DepartmentEntity>>

  @Query("SELECT * FROM departments")
  suspend fun getAllDepartments(): List<DepartmentEntity>

  // Enterprise 12-Level Panels
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertPanel(panel: EnterprisePanelEntity)

  @Query("SELECT * FROM enterprise_panels ORDER BY hierarchyLevel ASC, createdAt DESC")
  fun observeAllPanels(): Flow<List<EnterprisePanelEntity>>

  @Query("SELECT * FROM enterprise_panels ORDER BY hierarchyLevel ASC, createdAt DESC")
  suspend fun getAllPanels(): List<EnterprisePanelEntity>

  @Query("SELECT * FROM enterprise_panels WHERE userId = :userId ORDER BY hierarchyLevel ASC")
  fun observePanelsForUser(userId: String): Flow<List<EnterprisePanelEntity>>

  @Query("SELECT * FROM enterprise_panels WHERE userId = :userId ORDER BY hierarchyLevel ASC")
  suspend fun getPanelsForUser(userId: String): List<EnterprisePanelEntity>

  @Query("SELECT * FROM enterprise_panels WHERE panelId = :panelId LIMIT 1")
  suspend fun getPanelById(panelId: String): EnterprisePanelEntity?

  @Query("SELECT * FROM enterprise_panels WHERE userId = :userId AND panelType = :panelType LIMIT 1")
  suspend fun getPanelByUserAndType(userId: String, panelType: String): EnterprisePanelEntity?

  @Query("SELECT * FROM enterprise_panels WHERE parentPanelId = :parentPanelId")
  suspend fun getChildPanels(parentPanelId: String): List<EnterprisePanelEntity>

  @Query("DELETE FROM enterprise_panels WHERE panelId = :panelId")
  suspend fun deletePanel(panelId: String)

  // BD Profiles
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertBdProfile(profile: BdProfileEntity)

  @Query("SELECT * FROM bd_profiles ORDER BY createdAt DESC")
  fun observeBdProfiles(): Flow<List<BdProfileEntity>>

  @Query("SELECT * FROM bd_profiles")
  suspend fun getAllBdProfiles(): List<BdProfileEntity>

  @Query("SELECT * FROM bd_profiles WHERE userId = :userId LIMIT 1")
  suspend fun getBdByUserId(userId: String): BdProfileEntity?

  @Query("SELECT * FROM bd_profiles WHERE bdId = :bdId LIMIT 1")
  suspend fun getBdById(bdId: String): BdProfileEntity?

  // Host Profiles
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertHostProfile(host: HostProfileEntity)

  @Query("SELECT * FROM host_profiles ORDER BY joinedAt DESC")
  fun observeHostProfiles(): Flow<List<HostProfileEntity>>

  @Query("SELECT * FROM host_profiles")
  suspend fun getAllHostProfiles(): List<HostProfileEntity>

  @Query("SELECT * FROM host_profiles WHERE hostUserId = :userId LIMIT 1")
  suspend fun getHostByUserId(userId: String): HostProfileEntity?

  // Reseller Profiles
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertResellerProfile(reseller: ResellerProfileEntity)

  @Query("SELECT * FROM reseller_profiles ORDER BY createdAt DESC")
  fun observeResellerProfiles(): Flow<List<ResellerProfileEntity>>

  @Query("SELECT * FROM reseller_profiles")
  suspend fun getAllResellerProfiles(): List<ResellerProfileEntity>

  @Query("SELECT * FROM reseller_profiles WHERE userId = :userId LIMIT 1")
  suspend fun getResellerByUserId(userId: String): ResellerProfileEntity?

  @Query("SELECT * FROM reseller_profiles WHERE resellerId = :resellerId LIMIT 1")
  suspend fun getResellerById(resellerId: String): ResellerProfileEntity?

  // Financial Ledger
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertLedgerEntry(entry: FinancialLedgerEntity)

  @Query("SELECT * FROM financial_ledger ORDER BY timestamp DESC")
  fun observeLedger(): Flow<List<FinancialLedgerEntity>>

  @Query("SELECT * FROM financial_ledger ORDER BY timestamp DESC")
  suspend fun getAllLedgerEntries(): List<FinancialLedgerEntity>

  @Query("SELECT * FROM financial_ledger WHERE transactionId = :txId LIMIT 1")
  suspend fun getLedgerByTxId(txId: String): FinancialLedgerEntity?

  // Commission Plans & Records
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCommissionPlan(plan: CommissionPlanEntity)

  @Query("SELECT * FROM commission_plans ORDER BY createdAt DESC")
  fun observeCommissionPlans(): Flow<List<CommissionPlanEntity>>

  @Query("SELECT * FROM commission_plans WHERE status = 'ACTIVE'")
  suspend fun getActiveCommissionPlans(): List<CommissionPlanEntity>

  @Query("SELECT * FROM commission_plans WHERE id = :planId LIMIT 1")
  suspend fun getCommissionPlanById(planId: String): CommissionPlanEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertCommissionRecord(record: CommissionRecordEntity)

  @Query("SELECT * FROM commission_records ORDER BY createdAt DESC")
  fun observeCommissionRecords(): Flow<List<CommissionRecordEntity>>

  @Query("SELECT * FROM commission_records")
  suspend fun getAllCommissionRecords(): List<CommissionRecordEntity>

  @Query("SELECT * FROM commission_records WHERE sourceTransactionId = :sourceTxId AND beneficiaryUserId = :beneficiaryId AND planId = :planId LIMIT 1")
  suspend fun findDuplicateCommission(sourceTxId: String, beneficiaryId: String, planId: String): CommissionRecordEntity?

  @Query("SELECT * FROM commission_records WHERE id = :recordId LIMIT 1")
  suspend fun getCommissionRecordById(recordId: String): CommissionRecordEntity?

  // Workflow Requests (13 Types)
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertWorkflowRequest(request: WorkflowRequestEntity)

  @Query("SELECT * FROM workflow_requests ORDER BY createdAt DESC")
  fun observeWorkflowRequests(): Flow<List<WorkflowRequestEntity>>

  @Query("SELECT * FROM workflow_requests")
  suspend fun getAllWorkflowRequests(): List<WorkflowRequestEntity>

  @Query("SELECT * FROM workflow_requests WHERE id = :id LIMIT 1")
  suspend fun getWorkflowRequestById(id: String): WorkflowRequestEntity?

  // Login Sessions & Internal Announcements
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertLoginSession(session: LoginSessionEntity)

  @Query("SELECT * FROM login_sessions ORDER BY loginAt DESC LIMIT 100")
  fun observeLoginSessions(): Flow<List<LoginSessionEntity>>

  @Query("SELECT * FROM login_sessions ORDER BY loginAt DESC LIMIT 100")
  suspend fun getAllLoginSessions(): List<LoginSessionEntity>

  @Query("UPDATE login_sessions SET isCurrent = 0 WHERE userId = :userId")
  suspend fun clearCurrentSessionFlag(userId: String)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAnnouncement(announcement: InternalAnnouncementEntity)

  @Query("SELECT * FROM internal_announcements ORDER BY createdAt DESC")
  fun observeAnnouncements(): Flow<List<InternalAnnouncementEntity>>

  // Extra snapshots for reports & backups
  @Query("SELECT * FROM coin_wallets")
  suspend fun getAllWalletsSnapshot(): List<CoinWalletEntity>

  @Query("SELECT * FROM coin_transactions ORDER BY timestamp DESC")
  suspend fun getAllCoinTransactionsSnapshot(): List<CoinTransactionEntity>

  @Query("SELECT * FROM gift_transactions ORDER BY timestamp DESC")
  suspend fun getAllGiftTransactionsSnapshot(): List<GiftTransactionEntity>

  @Query("SELECT * FROM payout_requests ORDER BY createdAt DESC")
  suspend fun getAllPayoutRequestsSnapshot(): List<PayoutRequestEntity>

  @Query("SELECT * FROM agency_members")
  suspend fun getAllAgencyMembersSnapshot(): List<AgencyMemberEntity>

  @Query("SELECT * FROM agencies")
  suspend fun getAllAgenciesSnapshot(): List<AgencyEntity>

  @Query("SELECT * FROM reports ORDER BY timestamp DESC")
  suspend fun getAllReportsSnapshot(): List<ReportEntity>

  @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC")
  suspend fun getAllAuditLogsSnapshot(): List<AuditLogEntity>

  @Query("SELECT * FROM users")
  suspend fun getAllUsersSnapshot(): List<UserEntity>

  @Query("SELECT * FROM notifications WHERE userId = :userId ORDER BY timestamp DESC")
  suspend fun getNotificationsForUser(userId: String): List<NotificationEntity>
}
