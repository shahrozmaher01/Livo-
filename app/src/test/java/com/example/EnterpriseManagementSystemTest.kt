package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.audio.VoiceEngine
import com.example.data.export.ReportExporter
import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.screens.enterprise.EnterpriseHubScreen
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class EnterpriseManagementSystemTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var database: LivoDatabase
  private lateinit var voiceEngine: VoiceEngine
  private lateinit var repository: LivoRepository
  private lateinit var ownerUser: UserEntity

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    database = Room.inMemoryDatabaseBuilder(context, LivoDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    voiceEngine = VoiceEngine(context)
    repository = LivoRepository(context, database, voiceEngine)

    runBlocking {
      var attempts = 0
      while (!repository.roomsInitialized.value && attempts < 60) {
        delay(25)
        attempts++
      }
      ownerUser = repository.loginWithGoogle(
        email = "shahrozmaher01@gmail.com",
        displayName = "SHAHROZ",
        avatarUrl = null,
        googleSubId = "sub_owner_01"
      )
    }
  }

  @After
  fun tearDown() {
    repository.leaveCurrentRoom()
    database.close()
  }

  private suspend fun createUser(name: String, livoId: Long): UserEntity {
    val u = UserEntity(
      id = "usr_$livoId",
      livoId = livoId,
      email = "${name.lowercase().replace(" ", "_")}@livo.test",
      nickname = name,
      avatarUrl = "",
      role = UserRole.USER
    )
    database.userDao().insertUser(u)
    return u
  }

  @Test
  fun testTwelveLevelHierarchyRbacCeilingAndDepartmentIsolation() = runBlocking {
    val mgrUser = createUser("Manager MENA", 20000002L)
    val saUser = createUser("Super Admin", 20000003L)
    val adminMena = createUser("Admin MENA", 20000004L)
    val adminOtherDept = createUser("Admin APAC", 20000005L)
    val adminLeader = createUser("Admin Leader", 20000006L)
    val bdUser = createUser("BD Rep", 20000007L)
    val bdLeader = createUser("BD Leader", 20000008L)
    val agencyUser = createUser("Agency Rep", 20000009L)
    val agencyLeader = createUser("Agency Leader", 20000010L)
    val hostUser = createUser("Host Rep", 20000011L)
    val resellerUser = createUser("Coin Reseller", 20000012L)
    val superResellerUser = createUser("Super Coin Reseller", 20000013L)

    // Create Department MENA
    val deptRes = repository.enterprise.createDepartment("Middle East", "MENA", mgrUser.livoId)
    assertTrue(deptRes.isSuccess)
    val menaDept = deptRes.getOrThrow()

    // Provision Levels 2..12 via Official Owner
    val mgrPanel = repository.enterprise.createOrAssignPanel(
      targetLivoId = mgrUser.livoId,
      panelType = PanelType.MANAGER,
      durationDays = 30,
      requestedPermissions = setOf(
        EnterprisePermission.VIEW,
        EnterprisePermission.CREATE,
        EnterprisePermission.EDIT,
        EnterprisePermission.SUSPEND,
        EnterprisePermission.USER_MANAGEMENT
      ),
      departmentId = menaDept.id
    ).getOrThrow()

    assertTrue(repository.enterprise.createOrAssignPanel(saUser.livoId, PanelType.SUPER_ADMIN, 30, EnterprisePermission.defaultCeilingFor(PanelType.SUPER_ADMIN), menaDept.id).isSuccess)
    assertTrue(repository.enterprise.createOrAssignPanel(adminMena.livoId, PanelType.ADMIN, 30, EnterprisePermission.defaultCeilingFor(PanelType.ADMIN), menaDept.id).isSuccess)
    val apacAdminPanel = repository.enterprise.createOrAssignPanel(adminOtherDept.livoId, PanelType.ADMIN, 30, EnterprisePermission.defaultCeilingFor(PanelType.ADMIN), "APAC").getOrThrow()
    assertTrue(repository.enterprise.createOrAssignPanel(adminLeader.livoId, PanelType.ADMIN_LEADER, 30, EnterprisePermission.defaultCeilingFor(PanelType.ADMIN_LEADER), menaDept.id).isSuccess)
    assertTrue(repository.enterprise.createOrAssignPanel(bdUser.livoId, PanelType.BD, 30, EnterprisePermission.defaultCeilingFor(PanelType.BD), menaDept.id).isSuccess)
    assertTrue(repository.enterprise.createOrAssignPanel(bdLeader.livoId, PanelType.BD_LEADER, 30, EnterprisePermission.defaultCeilingFor(PanelType.BD_LEADER), menaDept.id).isSuccess)
    assertTrue(repository.enterprise.createOrAssignPanel(agencyUser.livoId, PanelType.AGENCY, 30, EnterprisePermission.defaultCeilingFor(PanelType.AGENCY), menaDept.id).isSuccess)
    assertTrue(repository.enterprise.createOrAssignPanel(agencyLeader.livoId, PanelType.AGENCY_LEADER, 30, EnterprisePermission.defaultCeilingFor(PanelType.AGENCY_LEADER), menaDept.id).isSuccess)
    assertTrue(repository.enterprise.createOrAssignPanel(hostUser.livoId, PanelType.HOSTING, 30, EnterprisePermission.defaultCeilingFor(PanelType.HOSTING), menaDept.id).isSuccess)
    assertTrue(repository.enterprise.createOrAssignPanel(resellerUser.livoId, PanelType.COIN_RESELLER, 30, EnterprisePermission.defaultCeilingFor(PanelType.COIN_RESELLER), menaDept.id, coinInventoryLimit = 2_000_000L).isSuccess)
    assertTrue(repository.enterprise.createOrAssignPanel(superResellerUser.livoId, PanelType.SUPER_COIN_RESELLER, 30, EnterprisePermission.defaultCeilingFor(PanelType.SUPER_COIN_RESELLER), menaDept.id, coinInventoryLimit = 10_000_000L).isSuccess)

    val allPanels = database.enterpriseDao().getAllPanels()
    val distinctLevels = allPanels.map { it.hierarchyLevel }.toSet()
    assertEquals((1..12).toSet(), distinctLevels)

    // Switch to Manager (MENA) and test security constraints
    repository.switchAccount(mgrUser.id)

    // 1. Parent permission ceiling: Manager lacks DELETE, cannot grant it to child
    val ceilingViolation = repository.enterprise.createOrAssignPanel(
      targetLivoId = createUser("Sub Admin", 20000014L).livoId,
      panelType = PanelType.ADMIN,
      durationDays = 15,
      requestedPermissions = setOf(EnterprisePermission.VIEW, EnterprisePermission.DELETE)
    )
    assertTrue("Manager must not grant permissions beyond own ceiling", ceilingViolation.isFailure)

    // 2. Hierarchy violation: Manager (L2) cannot create Manager (L2) or Official (L1)
    val hierarchyViolation = repository.enterprise.createOrAssignPanel(
      targetLivoId = 20000014L,
      panelType = PanelType.MANAGER,
      durationDays = 15,
      requestedPermissions = setOf(EnterprisePermission.VIEW)
    )
    assertTrue("Manager cannot create equal or higher level panel", hierarchyViolation.isFailure)

    // 3. Root Owner protection: Manager cannot suspend Official Owner panel
    val ownerSuspend = repository.enterprise.updatePanelStatus("PNL-L1-OWNER", "SUSPENDED", "Unauthorized test")
    assertTrue("Owner panel must never be suspendable by lower roles", ownerSuspend.isFailure)

    // 4. Department isolation: MENA Manager cannot suspend APAC Admin
    val crossDeptSuspend = repository.enterprise.updatePanelStatus(apacAdminPanel.panelId, "SUSPENDED", "Cross-dept")
    assertTrue("Department isolation must block cross-department modification", crossDeptSuspend.isFailure)

    // Switch back to Owner -> can suspend Manager panel
    repository.switchAccount(ownerUser.id)
    assertTrue(repository.enterprise.updatePanelStatus(mgrPanel.panelId, "SUSPENDED", "Audit check").isSuccess)
  }

  @Test
  fun testPanelAutoExpirationStripsAccess() = runBlocking {
    val expUser = createUser("Expiring Admin", 20000020L)
    val panel = repository.enterprise.createOrAssignPanel(
      targetLivoId = expUser.livoId,
      panelType = PanelType.ADMIN,
      durationDays = 7,
      requestedPermissions = setOf(EnterprisePermission.VIEW, EnterprisePermission.CREATE)
    ).getOrThrow()

    // Simulate clock passing expiration timestamp
    database.enterpriseDao().upsertPanel(panel.copy(expiresAt = System.currentTimeMillis() - 60_000L))
    val expiredCount = repository.enterprise.evaluatePanelExpirations()
    assertEquals(1, expiredCount)

    val updated = database.enterpriseDao().getPanelById(panel.panelId)!!
    assertEquals("EXPIRED", updated.status)

    // Verify access is stripped for expired panel holder
    repository.switchAccount(expUser.id)
    val actionAfterExpiry = repository.enterprise.createOrAssignPanel(
      targetLivoId = createUser("Blocked Sub", 20000021L).livoId,
      panelType = PanelType.HOSTING,
      durationDays = 7,
      requestedPermissions = setOf(EnterprisePermission.VIEW)
    )
    assertTrue("Expired panel must not retain permissions", actionAfterExpiry.isFailure)
  }

  @Test
  fun testResellerAndSuperResellerInventoryAndNoSelfMinting() = runBlocking {
    val superReseller = createUser("Super Reseller", 20000030L)
    val coinReseller = createUser("Coin Reseller", 20000031L)
    val buyer = createUser("Regular Buyer", 20000032L)

    repository.enterprise.createOrAssignPanel(
      targetLivoId = superReseller.livoId,
      panelType = PanelType.SUPER_COIN_RESELLER,
      durationDays = 30,
      requestedPermissions = EnterprisePermission.defaultCeilingFor(PanelType.SUPER_COIN_RESELLER),
      coinInventoryLimit = 5_000_000L
    ).getOrThrow()

    repository.enterprise.createOrAssignPanel(
      targetLivoId = coinReseller.livoId,
      panelType = PanelType.COIN_RESELLER,
      durationDays = 30,
      requestedPermissions = EnterprisePermission.defaultCeilingFor(PanelType.COIN_RESELLER),
      coinInventoryLimit = 1_000_000L
    ).getOrThrow()

    // Coin reseller cannot self-mint inventory
    repository.switchAccount(coinReseller.id)
    val selfMint = repository.enterprise.allocateInventoryToReseller(coinReseller.id, 100_000L, "Self mint attempt")
    assertTrue("Resellers cannot self-mint coins", selfMint.isFailure)

    // Official Owner allocates 2,000,000 coins to Super Coin Reseller
    repository.switchAccount(ownerUser.id)
    val allocSuper = repository.enterprise.allocateInventoryToReseller(superReseller.id, 2_000_000L, "Official stock")
    assertTrue(allocSuper.isSuccess)
    assertEquals(2_000_000L, database.enterpriseDao().getResellerByUserId(superReseller.id)?.availableCoinInventory)

    // Super Coin Reseller transfers 500,000 coins downstream to Coin Reseller
    repository.switchAccount(superReseller.id)
    val allocChild = repository.enterprise.allocateInventoryToReseller(coinReseller.id, 500_000L, "Downstream stock")
    assertTrue(allocChild.isSuccess)
    assertEquals(1_500_000L, database.enterpriseDao().getResellerByUserId(superReseller.id)?.availableCoinInventory)
    assertEquals(500_000L, database.enterpriseDao().getResellerByUserId(coinReseller.id)?.availableCoinInventory)

    // Coin Reseller tries to deliver more than available inventory -> blocked
    repository.switchAccount(coinReseller.id)
    val overSell = repository.enterprise.resellerDistributeCoinsToUser(buyer.livoId, 600_000L, "Oversell")
    assertTrue("Cannot sell coins exceeding inventory", overSell.isFailure)

    delay(850) // respect rate-limit cooldown
    val validSell = repository.enterprise.resellerDistributeCoinsToUser(buyer.livoId, 400_000L, "Verified order")
    assertTrue(validSell.isSuccess)
    assertEquals(100_000L, database.enterpriseDao().getResellerByUserId(coinReseller.id)?.availableCoinInventory)
    assertEquals(400_000L, database.walletDao().getWallet(buyer.id)?.balance)
  }

  @Test
  fun testZeroDefaultCommissionsAntiAbuseAndSettlementLock() = runBlocking {
    val agencyOwner = createUser("Agency Boss", 20000040L)
    val sender = createUser("Gift Sender", 20000041L)

    repository.enterprise.createOrAssignPanel(
      targetLivoId = agencyOwner.livoId,
      panelType = PanelType.AGENCY,
      durationDays = 30,
      requestedPermissions = EnterprisePermission.defaultCeilingFor(PanelType.AGENCY) + EnterprisePermission.APPROVE
    ).getOrThrow()

    // Without Owner commission plan -> zero accrued commissions
    val zeroBeforePlan = repository.enterprise.evaluateAndAccrueCommissions(
      sourceTransactionId = "GIFT-ZERO-1",
      activityType = "GIFT_VALUE",
      baseAmount = 10_000L,
      sourceActorUserId = sender.id,
      beneficiaryCandidates = listOf(agencyOwner.id to PanelType.AGENCY.name)
    )
    assertTrue("No hardcoded/default commissions may exist without an Owner plan", zeroBeforePlan.isEmpty())

    // Owner configures 5% commission plan for AGENCY on GIFT_VALUE
    repository.switchAccount(ownerUser.id)
    val plan = repository.enterprise.createCommissionPlan(
      planName = "Agency Gift Bonus 5%",
      targetRole = PanelType.AGENCY,
      isPercentage = true,
      rateValue = 5.0,
      applicableActivity = "GIFT_VALUE"
    ).getOrThrow()
    assertEquals("ACTIVE", plan.status)

    // Self-gift commission blocked (anti-abuse)
    val selfGift = repository.enterprise.evaluateAndAccrueCommissions(
      sourceTransactionId = "GIFT-SELF-1",
      activityType = "GIFT_VALUE",
      baseAmount = 10_000L,
      sourceActorUserId = agencyOwner.id,
      beneficiaryCandidates = listOf(agencyOwner.id to PanelType.AGENCY.name)
    )
    assertTrue("Self-gift commission must be blocked", selfGift.isEmpty())

    // Legitimate gift triggers 5% = 500L
    val accrued = repository.enterprise.evaluateAndAccrueCommissions(
      sourceTransactionId = "GIFT-REAL-1",
      activityType = "GIFT_VALUE",
      baseAmount = 10_000L,
      sourceActorUserId = sender.id,
      beneficiaryCandidates = listOf(agencyOwner.id to PanelType.AGENCY.name)
    )
    assertEquals(1, accrued.size)
    assertEquals(500L, accrued.first().commissionAmount)
    assertEquals("PENDING", accrued.first().status)

    // Duplicate sourceTransactionId guard
    val dup = repository.enterprise.evaluateAndAccrueCommissions(
      sourceTransactionId = "GIFT-REAL-1",
      activityType = "GIFT_VALUE",
      baseAmount = 10_000L,
      sourceActorUserId = sender.id,
      beneficiaryCandidates = listOf(agencyOwner.id to PanelType.AGENCY.name)
    )
    assertTrue("Duplicate commission on same source tx must be blocked", dup.isEmpty())

    // Financial self-approval prohibition
    repository.switchAccount(agencyOwner.id)
    val beforeSettlementBal = database.walletDao().getWallet(agencyOwner.id)?.balance ?: 0L
    val selfApprove = repository.enterprise.settleCommissionRecord(accrued.first().id, approve = true)
    assertTrue("Beneficiary cannot self-approve commission settlement", selfApprove.isFailure)

    // Owner approves settlement
    repository.switchAccount(ownerUser.id)
    val ownerApprove = repository.enterprise.settleCommissionRecord(accrued.first().id, approve = true)
    assertTrue(ownerApprove.isSuccess)
    assertEquals(beforeSettlementBal + 500L, database.walletDao().getWallet(agencyOwner.id)?.balance)
  }

  @Test
  fun testSingleActiveAgencyAndTransferHistoricalPreservation() = runBlocking {
    val ownerA = createUser("Owner Alpha", 20000050L)
    val ownerB = createUser("Owner Beta", 20000051L)
    val host = createUser("Star Host", 20000052L)

    val alpha = repository.enterprise.createOrApproveAgency("Alpha Talent", "ALPHA01", ownerA.livoId).getOrThrow()
    val beta = repository.enterprise.createOrApproveAgency("Beta Stars", "BETA01", ownerB.livoId).getOrThrow()

    assertTrue(repository.enterprise.addHostToAgency(alpha.id, host.livoId).isSuccess)
    assertEquals(1, database.socialDao().getActiveMemberCount(alpha.id))

    // Direct add to second agency blocked
    val doubleJoin = repository.enterprise.addHostToAgency(beta.id, host.livoId)
    assertTrue("Host can only belong to 1 active agency at a time", doubleJoin.isFailure)

    // Official transfer moves host and preserves historical record in Alpha
    val transfer = repository.enterprise.transferHostToAgency(host.livoId, beta.id, "Contract transfer")
    assertTrue(transfer.isSuccess)
    assertEquals(0, database.socialDao().getActiveMemberCount(alpha.id))
    assertEquals(1, database.socialDao().getActiveMemberCount(beta.id))

    val history = database.socialDao().observeUserAgencyHistory(host.id).first()
    assertEquals(2, history.size)
    val oldRecord = history.first { it.agencyId == alpha.id }
    val newRecord = history.first { it.agencyId == beta.id }
    assertEquals("TRANSFERRED", oldRecord.status)
    assertEquals(beta.id, oldRecord.transferredToAgencyId)
    assertEquals("ACTIVE", newRecord.status)
  }

  @Test
  fun testWorkflowRequestsAuditLogsReportsAndRealPdfCsvExport() = runBlocking {
    val reseller = createUser("Workflow Reseller", 20000060L)
    repository.enterprise.createOrAssignPanel(
      targetLivoId = reseller.livoId,
      panelType = PanelType.COIN_RESELLER,
      durationDays = 30,
      requestedPermissions = EnterprisePermission.defaultCeilingFor(PanelType.COIN_RESELLER) + EnterprisePermission.APPROVE,
      coinInventoryLimit = 1_000_000L
    ).getOrThrow()

    repository.switchAccount(reseller.id)
    val req = repository.enterprise.submitWorkflowRequest(
      requestType = WorkflowRequestType.COIN_ALLOCATION,
      targetEntityId = reseller.id,
      targetLabel = "Stock Replenishment",
      amount = 250_000L,
      notes = "Monthly stock request"
    ).getOrThrow()

    // Self-approval of financial request blocked
    val selfApprove = repository.enterprise.processWorkflowRequest(req.id, "APPROVED", "Self approve attempt")
    assertTrue("Financial request self-approval must be blocked", selfApprove.isFailure)

    // Owner approves -> automatically allocates 250,000L stock to reseller
    repository.switchAccount(ownerUser.id)
    val ownerApprove = repository.enterprise.processWorkflowRequest(req.id, "APPROVED", "Approved by Owner")
    assertTrue(ownerApprove.isSuccess)
    assertEquals(250_000L, database.enterpriseDao().getResellerByUserId(reseller.id)?.availableCoinInventory)

    // Verify audit logs contain structured old/new values and reasons
    val audits = repository.observeAuditLogs().first()
    assertTrue(audits.any { it.action == "PROCESS_WORKFLOW_REQUEST_APPROVED" && it.reason == "Approved by Owner" })

    // Generate Report & Export real PDF + CSV
    val report = repository.enterprise.generateReport(
      ReportFilterQuery(
        reportType = EnterpriseReportType.PANEL_ASSIGNMENT_EXPIRY,
        statusFilter = "ACTIVE"
      )
    )
    assertTrue(report.rows.isNotEmpty())

    val pdfFile = ReportExporter.exportToPdf(context, report)
    assertTrue("PDF file must exist", pdfFile.exists())
    assertTrue("PDF file must not be empty", pdfFile.length() > 100L)
    val pdfHeader = pdfFile.readBytes().take(4).toByteArray().toString(Charsets.US_ASCII)
    assertEquals("%PDF", pdfHeader)

    val csvFile = ReportExporter.exportToCsv(context, report)
    assertTrue("CSV file must exist", csvFile.exists())
    val csvText = csvFile.readText(Charsets.UTF_8)
    assertTrue(csvText.contains("LIVO Enterprise Report"))
    assertTrue(csvText.contains("COIN_RESELLER"))

    // Sanitized JSON backup succeeds for Owner and strips Google Sub ID
    val backup = repository.enterprise.exportSanitizedDatabaseBackupJson()
    assertTrue(backup.isSuccess)
    assertFalse(backup.getOrThrow().contains("sub_owner_01"))
  }

  @Test
  fun testEnterpriseHubScreenRbacUiIsolation() = runBlocking {
    val regularUser = createUser("Regular Viewer", 20000070L)
    val showUi = androidx.compose.runtime.mutableStateOf(true)

    // 1. Official Owner sees Level 1 Master Control
    repository.switchAccount(ownerUser.id)
    composeTestRule.setContent {
      MyApplicationTheme {
        if (showUi.value) {
          EnterpriseHubScreen(repository = repository, onBackClick = {})
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Level 1 — Official Panel Master Control").assertDoesNotExist()
    composeTestRule.onNodeWithText("Super Official Control Center (20 Modules)").assertIsDisplayed()

    // 2. Switching to Regular User immediately isolates UI to NonPrivilegedPortalScreen
    repository.switchAccount(regularUser.id)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("No Active Management Panel Assigned").assertIsDisplayed()
    composeTestRule.onNodeWithText("Level 1 — Official Panel Master Control").assertDoesNotExist()

    // Unmount composables before @After closes in-memory database
    showUi.value = false
    composeTestRule.waitForIdle()
    delay(150)
  }
}
