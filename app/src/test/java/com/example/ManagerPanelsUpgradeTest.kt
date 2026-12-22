package com.example

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.audio.VoiceEngine
import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.screens.admin.CustomIdAdminView
import com.example.ui.screens.admin.ManagerAssetStudioView
import com.example.ui.screens.enterprise.*
import androidx.compose.material3.MaterialTheme
import kotlinx.coroutines.delay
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
class ManagerPanelsUpgradeTest {

  @get:Rule
  val composeRule = createComposeRule()

  private lateinit var ctx: Context
  private lateinit var db: LivoDatabase
  private lateinit var voiceEngine: VoiceEngine
  private lateinit var repo: LivoRepository

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(ctx, LivoDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    voiceEngine = VoiceEngine(ctx)
    repo = LivoRepository(ctx, db, voiceEngine)

    runBlocking {
      var attempts = 0
      while (!repo.roomsInitialized.value && attempts < 50) {
        delay(25)
        attempts++
      }
      repo.roleAssets.ensureDefaultsSeeded()
    }
  }

  @After
  fun tearDown() {
    repo.shutdown()
    db.close()
  }

  private fun panel(
    panelId: String,
    userId: String,
    panelType: PanelType,
    parentPanelId: String? = null,
    parentUserId: String? = null,
    departmentId: String = "GLOBAL"
  ) = EnterprisePanelEntity(
    panelId = panelId,
    accountId = "ACC-$userId",
    userId = userId,
    userLivoId = 1000L,
    userName = userId,
    parentPanelId = parentPanelId,
    parentUserId = parentUserId,
    departmentId = departmentId,
    panelType = panelType.name,
    hierarchyLevel = panelType.hierarchyLevel,
    permissionsCsv = EnterprisePermission.toCsv(EnterprisePermission.defaultCeilingFor(panelType)),
    status = "ACTIVE"
  )

  @Test
  fun navigationTrimmedForManagerSuperAdminAndBd_whileOfficialUnchanged() {
    val official = panel("P-OFF", "u_off", PanelType.OFFICIAL)
    val manager = panel("P-MGR", "u_mgr", PanelType.MANAGER)
    val superAdmin = panel("P-SA", "u_sa", PanelType.SUPER_ADMIN)
    val bd = panel("P-BD", "u_bd", PanelType.BD)

    assertEquals(EnterpriseNavSection.values().toList(), authorizedSectionsForPanel(official))

    val forbidden = setOf(
      EnterpriseNavSection.MANAGEMENT,
      EnterpriseNavSection.USERS,
      EnterpriseNavSection.COIN_RESELLERS,
      EnterpriseNavSection.FINANCE,
      EnterpriseNavSection.REQUESTS,
      EnterpriseNavSection.REPORTS,
      EnterpriseNavSection.NOTIFICATIONS
    )
    listOf(manager, superAdmin, bd).forEach { p ->
      val sections = authorizedSectionsForPanel(p)
      assertTrue("Expected forbidden nav items removed for ${p.panelType}, got $sections", sections.none { it in forbidden })
      assertTrue(EnterpriseNavSection.DASHBOARD in sections)
      assertTrue(EnterpriseNavSection.SETTINGS in sections)
    }
  }

  @Test
  fun allowedSubordinatePanelTypesExcludeForbiddenRolesForNonOfficial() {
    val manager = panel("P-MGR", "u_mgr", PanelType.MANAGER)
    val superAdmin = panel("P-SA", "u_sa", PanelType.SUPER_ADMIN)
    val official = panel("P-OFF", "u_off", PanelType.OFFICIAL)

    val forbidden = setOf(
      PanelType.ADMIN,
      PanelType.ADMIN_LEADER,
      PanelType.AGENCY,
      PanelType.AGENCY_LEADER,
      PanelType.HOSTING,
      PanelType.COIN_RESELLER,
      PanelType.SUPER_COIN_RESELLER
    )
    assertTrue(allowedSubordinatePanelTypesFor(manager).none { it in forbidden })
    assertTrue(allowedSubordinatePanelTypesFor(superAdmin).none { it in forbidden })
    assertTrue(PanelType.SUPER_ADMIN in allowedSubordinatePanelTypesFor(manager))
    assertTrue(PanelType.BD in allowedSubordinatePanelTypesFor(manager))
    assertTrue(PanelType.BD_LEADER in allowedSubordinatePanelTypesFor(superAdmin))

    // Official retains all subordinate panel types
    val offSub = allowedSubordinatePanelTypesFor(official)
    assertTrue(PanelType.ADMIN in offSub)
    assertTrue(PanelType.AGENCY in offSub)
    assertTrue(PanelType.COIN_RESELLER in offSub)
    assertTrue(PanelType.HOSTING in offSub)
  }

  @Test
  fun hierarchyScopingStrictlyFiltersPanelsBdsAgenciesAndHosts() {
    val mgrA = panel("P-MGR-A", "u_mgr_a", PanelType.MANAGER)
    val saA = panel("P-SA-A", "u_sa_a", PanelType.SUPER_ADMIN, parentPanelId = "P-MGR-A")
    val bdA = panel("P-BD-A", "u_bd_a", PanelType.BD, parentPanelId = "P-SA-A")

    val mgrB = panel("P-MGR-B", "u_mgr_b", PanelType.MANAGER)
    val bdB = panel("P-BD-B", "u_bd_b", PanelType.BD, parentPanelId = "P-MGR-B")

    val allPanels = listOf(mgrA, saA, bdA, mgrB, bdB)
    val allBds = listOf(
      BdProfileEntity("BD-A", "u_bd_a", 201L, "BD Alpha", "P-BD-A"),
      BdProfileEntity("BD-B", "u_bd_b", 202L, "BD Beta", "P-BD-B")
    )
    val allAgencies = listOf(
      AgencyEntity(id = "AG-A", agencyCode = "AGA", name = "Agency A", ownerId = "u_ag_a", ownerName = "Owner A", bdId = "BD-A", description = ""),
      AgencyEntity(id = "AG-B", agencyCode = "AGB", name = "Agency B", ownerId = "u_ag_b", ownerName = "Owner B", bdId = "BD-B", description = "")
    )
    val allHosts = listOf(
      HostProfileEntity("u_h_a", 301L, "Host A", agencyId = "AG-A", bdId = "BD-A"),
      HostProfileEntity("u_h_b", 302L, "Host B", agencyId = "AG-B", bdId = "BD-B")
    )

    val scopeA = computeHierarchyScope(mgrA, allPanels, allBds, allAgencies, allHosts)
    assertEquals(setOf("P-SA-A", "P-BD-A"), scopeA.subordinatePanels.map { it.panelId }.toSet())
    assertEquals(listOf("BD-A"), scopeA.scopedBds.map { it.bdId })
    assertEquals(listOf("AG-A"), scopeA.scopedAgencies.map { it.id })
    assertEquals(listOf("u_h_a"), scopeA.scopedHosts.map { it.hostUserId })

    val official = panel("P-OFF", "u_off", PanelType.OFFICIAL)
    val scopeOff = computeHierarchyScope(official, allPanels, allBds, allAgencies, allHosts)
    assertEquals(2, scopeOff.scopedBds.size)
    assertEquals(2, scopeOff.scopedAgencies.size)
    assertEquals(2, scopeOff.scopedHosts.size)
  }

  @Test
  fun managerDashboardRemovesAnnouncementsAndScopesSubordinates() {
    val mgr = panel("P-MGR", "u_mgr", PanelType.MANAGER)
    val unrelatedSa = panel("P-SA-OTHER", "u_other", PanelType.SUPER_ADMIN, parentPanelId = "P-MGR-OTHER")
    val mySa = panel("P-SA-MINE", "u_mine", PanelType.SUPER_ADMIN, parentPanelId = "P-MGR")
    composeRule.setContent {
      MaterialTheme {
        ManagementTierView(
          activePanel = mgr,
          repository = repo,
          allPanels = listOf(mgr, mySa, unrelatedSa),
          allUsers = emptyList(),
          allRooms = emptyList(),
          allReports = emptyList(),
          departments = emptyList()
        )
      }
    }

    // Internal Team Announcement must be gone on Manager panel
    composeRule.onNodeWithText("Internal Team Announcement").assertDoesNotExist()
    // Subordinates Panel in Scope must ONLY count mySa (1), not unrelatedSa
    composeRule.onNodeWithText("Subordinates Panel in Scope (1)").assertExists()
    composeRule.onNodeWithTag("open_create_sub_panel_btn").assertExists()
  }

  @Test
  fun createPanelDialogSimplifiedModeHidesForbiddenFieldsAndRbac() {
    val mgr = panel("P-MGR", "u_mgr", PanelType.MANAGER)
    composeRule.setContent {
      MaterialTheme {
        CreatePanelFormContent(
          allowedTypes = allowedSubordinatePanelTypesFor(mgr),
          parentPermissions = EnterprisePermission.defaultCeilingFor(PanelType.MANAGER),
          departments = emptyList(),
          simplifiedMode = true,
          livoIdText = "",
          onLivoIdChange = {},
          selectedType = PanelType.SUPER_ADMIN,
          onSelectedTypeChange = {},
          durationDays = 30,
          onDurationDaysChange = {},
          customDaysText = "",
          onCustomDaysChange = {},
          deptId = "GLOBAL",
          onDeptIdChange = {},
          maxAcctText = "0",
          onMaxAcctChange = {},
          coinLimitText = "0",
          onCoinLimitChange = {},
          chosenPerms = emptySet(),
          onChosenPermsChange = {},
          notes = "",
          onNotesChange = {}
        )
      }
    }

    composeRule.onNodeWithTag("create_panel_role_SUPER_ADMIN").assertExists()
    composeRule.onNodeWithTag("create_panel_role_ADMIN").assertDoesNotExist()
    composeRule.onNodeWithTag("create_panel_role_AGENCY").assertDoesNotExist()
    composeRule.onNodeWithTag("create_panel_role_HOSTING").assertDoesNotExist()
    composeRule.onNodeWithTag("create_panel_role_COIN_RESELLER").assertDoesNotExist()
    composeRule.onNodeWithTag("create_panel_duration_7").assertExists()
    composeRule.onNodeWithTag("create_panel_duration_15").assertExists()
    composeRule.onNodeWithTag("create_panel_duration_30").assertExists()
    composeRule.onNodeWithTag("create_panel_duration_90").assertDoesNotExist()
    composeRule.onNodeWithTag("create_panel_duration_-1").assertDoesNotExist()
    composeRule.onNodeWithText("Or Custom Days").assertDoesNotExist()
    composeRule.onNodeWithText("Max Sub-Accts").assertDoesNotExist()
    composeRule.onNodeWithText("Coin Inv Limit").assertDoesNotExist()
    composeRule.onNodeWithText("RBAC Permissions (Capped by Parent Authority)").assertDoesNotExist()
  }

  @Test
  fun restrictedDecorationsModeShowsSendAndHistoryWithSevenCategoriesAfterUserSelect() = runBlocking {
    val loginMgr = repo.loginWithGoogle("mgr1@livo.test", "Manager One", "")
    val elevated = loginMgr.copy(livoId = 1001L, role = UserRole.MANAGER)
    db.userDao().updateUser(elevated)
    repo.loginWithGoogle("mgr1@livo.test", "Manager One", "")

    val recipient = UserEntity(
      id = "u_target",
      livoId = 2002L,
      email = "target@livo.test",
      nickname = "Target Mgr",
      avatarUrl = "",
      role = UserRole.MANAGER
    )
    db.userDao().insertUser(recipient)

    db.roleBasedAssetDao().upsertRolePermission(
      RolePermissionConfigEntity(roleKey = RoleAssetTarget.MANAGER.key, canSendAssets = true)
    )
    db.roleBasedAssetDao().upsertRoleAsset(
      RoleAssetEntity(
        assetId = "mgr_frame_1",
        assetName = "Manager Gold Frame",
        assetType = RoleAssetType.FRAME,
        targetRole = RoleAssetTarget.MANAGER.key,
        status = "PUBLISHED",
        isEnabled = true
      )
    )
    db.roleBasedAssetDao().upsertRoleAsset(
      RoleAssetEntity(
        assetId = "bd_frame_1",
        assetName = "BD Exclusive Frame",
        assetType = RoleAssetType.FRAME,
        targetRole = RoleAssetTarget.BD.key,
        status = "PUBLISHED",
        isEnabled = true
      )
    )

    composeRule.setContent {
      MaterialTheme {
        ManagerAssetStudioView(repository = repo, isOwnerOrSuperAdmin = false, restrictedSendOnly = true)
      }
    }

    // Global Decorations and creation studio tab must be gone; Send Decorations & History remain
    composeRule.onNodeWithTag("studio_mode_legacy").assertDoesNotExist()
    composeRule.onNodeWithTag("role_studio_subtab_0").assertDoesNotExist()
    composeRule.onNodeWithTag("role_studio_subtab_1").assertExists()
    composeRule.onNodeWithTag("role_studio_subtab_2").assertExists()

    // Before selecting user, 7 categories are not yet shown
    composeRule.onNodeWithTag("send_category_FRAME").assertDoesNotExist()

    // Search Livo ID -> Select user -> 7 categories appear
    composeRule.onNodeWithTag("send_asset_livo_id_input").performTextInput("2002")
    composeRule.onNodeWithTag("send_asset_search_btn").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("send_asset_select_user_btn").performClick()
    composeRule.waitForIdle()

    listOf(
      "FRAME", "ENTRY_EFFECT", "PROFILE_CARD", "FLOATING_SCREEN",
      "CHAT_BUBBLE", "SOUND_WAVE", "BADGE"
    ).forEach { cat ->
      composeRule.onNodeWithTag("send_category_$cat").assertExists()
    }

    // Selecting Frame shows ONLY Manager's permitted published frame, NOT BD's
    composeRule.onNodeWithTag("send_category_FRAME").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("send_decoration_item_mgr_frame_1").assertExists()
    composeRule.onNodeWithTag("send_decoration_item_bd_frame_1").assertDoesNotExist()
  }

  @Test
  fun simplifiedCustomIdViewHidesHeaderSparkAuditLogAndAutoUserList() {
    composeRule.setContent {
      MaterialTheme {
        CustomIdAdminView(panelRoleHint = "MANAGER", simplifiedSearchOnly = true)
      }
    }

    composeRule.onNodeWithText("Custom ID Management (Spark Firestore)").assertDoesNotExist()
    composeRule.onNodeWithText("Spark", substring = true).assertDoesNotExist()
    composeRule.onNodeWithText("Recent Audit Log").assertDoesNotExist()
    composeRule.onNodeWithText("Super Admin Registry Maintenance").assertDoesNotExist()
    composeRule.onNodeWithTag("custom_id_search_input").assertExists()
    composeRule.onNodeWithTag("custom_id_search_button").assertExists()
    composeRule.onNodeWithText("Enter a Livo ID and tap Search.").assertExists()
  }
}
