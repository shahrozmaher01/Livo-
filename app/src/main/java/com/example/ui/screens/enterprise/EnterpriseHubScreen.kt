package com.example.ui.screens.enterprise

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.screens.admin.*
import kotlinx.coroutines.launch

private fun navIconFor(section: EnterpriseNavSection): ImageVector = when (section) {
  EnterpriseNavSection.DASHBOARD -> Icons.Default.Dashboard
  EnterpriseNavSection.MANAGEMENT -> Icons.Default.AdminPanelSettings
  EnterpriseNavSection.USERS -> Icons.Default.People
  EnterpriseNavSection.AGENCIES -> Icons.Default.Groups
  EnterpriseNavSection.BD -> Icons.Default.BusinessCenter
  EnterpriseNavSection.HOSTING -> Icons.Default.Mic
  EnterpriseNavSection.COIN_RESELLERS -> Icons.Default.MonetizationOn
  EnterpriseNavSection.FINANCE -> Icons.Default.AccountBalance
  EnterpriseNavSection.REQUESTS -> Icons.Default.Approval
  EnterpriseNavSection.REPORTS -> Icons.Default.Assessment
  EnterpriseNavSection.NOTIFICATIONS -> Icons.Default.Notifications
  EnterpriseNavSection.SETTINGS -> Icons.Default.Settings
}

internal data class EnterpriseHierarchyScope(
  val subordinatePanels: List<EnterprisePanelEntity>,
  val scopedPanelIds: Set<String>,
  val scopedUserIds: Set<String>,
  val scopedBds: List<BdProfileEntity>,
  val scopedAgencies: List<AgencyEntity>,
  val scopedHosts: List<HostProfileEntity>
)

internal fun computeHierarchyScope(
  activePanel: EnterprisePanelEntity,
  allPanels: List<EnterprisePanelEntity>,
  allBds: List<BdProfileEntity>,
  allAgencies: List<AgencyEntity>,
  allHosts: List<HostProfileEntity>
): EnterpriseHierarchyScope {
  if (activePanel.panelType == PanelType.OFFICIAL.name) {
    return EnterpriseHierarchyScope(
      subordinatePanels = allPanels.filter { it.hierarchyLevel > activePanel.hierarchyLevel },
      scopedPanelIds = allPanels.map { it.panelId }.toSet(),
      scopedUserIds = allPanels.map { it.userId }.toSet() + activePanel.userId,
      scopedBds = allBds,
      scopedAgencies = allAgencies,
      scopedHosts = allHosts
    )
  }

  // Strictly traverse direct descendants via parentPanelId or parentUserId
  val visitedPanelIds = mutableSetOf(activePanel.panelId)
  val visitedUserIds = mutableSetOf(activePanel.userId)
  val descendants = mutableListOf<EnterprisePanelEntity>()
  val queue = ArrayDeque<Pair<String, String>>()
  queue.add(activePanel.panelId to activePanel.userId)

  while (queue.isNotEmpty()) {
    val (currPanelId, currUserId) = queue.removeFirst()
    val children = allPanels.filter { candidate ->
      candidate.panelId !in visitedPanelIds &&
        candidate.hierarchyLevel > activePanel.hierarchyLevel &&
        (candidate.parentPanelId == currPanelId ||
          (!candidate.parentUserId.isNullOrBlank() && candidate.parentUserId == currUserId))
    }
    children.forEach { child ->
      if (visitedPanelIds.add(child.panelId)) {
        descendants.add(child)
        visitedUserIds.add(child.userId)
        queue.add(child.panelId to child.userId)
      }
    }
  }

  // BDs strictly under this hierarchy (self or descendants or explicitly assigned to self/descendant)
  val scopedBds = allBds.filter { bd ->
    bd.userId in visitedUserIds ||
      bd.panelId in visitedPanelIds ||
      (!bd.leaderUserId.isNullOrBlank() && bd.leaderUserId in visitedUserIds) ||
      (!bd.assignedAdminUserId.isNullOrBlank() && bd.assignedAdminUserId in visitedUserIds)
  }
  val scopedBdIds = scopedBds.map { it.bdId }.toSet()
  val allScopedUserIds = visitedUserIds + scopedBds.map { it.userId }

  // Agencies strictly owned by self/descendants or linked to scoped BDs
  val scopedAgencies = allAgencies.filter { ag ->
    ag.ownerId in allScopedUserIds ||
      (!ag.bdId.isNullOrBlank() && ag.bdId in scopedBdIds)
  }
  val scopedAgencyIds = scopedAgencies.map { it.id }.toSet()

  // Hosts strictly belonging to scoped agencies, scoped BDs, or scoped panel/user IDs
  val scopedHosts = allHosts.filter { hp ->
    hp.hostUserId in allScopedUserIds ||
      (!hp.panelId.isNullOrBlank() && hp.panelId in visitedPanelIds) ||
      (!hp.bdId.isNullOrBlank() && hp.bdId in scopedBdIds) ||
      (!hp.agencyId.isNullOrBlank() && hp.agencyId in scopedAgencyIds)
  }

  return EnterpriseHierarchyScope(
    subordinatePanels = descendants,
    scopedPanelIds = visitedPanelIds,
    scopedUserIds = allScopedUserIds,
    scopedBds = scopedBds,
    scopedAgencies = scopedAgencies,
    scopedHosts = scopedHosts
  )
}

internal fun allowedSubordinatePanelTypesFor(panel: EnterprisePanelEntity): List<PanelType> {
  val panelType = runCatching { PanelType.valueOf(panel.panelType) }.getOrDefault(PanelType.HOSTING)
  if (panelType == PanelType.OFFICIAL) {
    return PanelType.values().filter { it.hierarchyLevel > panel.hierarchyLevel }
  }
  val excludedForNonOfficial = setOf(
    PanelType.ADMIN,
    PanelType.ADMIN_LEADER,
    PanelType.AGENCY,
    PanelType.AGENCY_LEADER,
    PanelType.HOSTING,
    PanelType.COIN_RESELLER,
    PanelType.SUPER_COIN_RESELLER
  )
  return PanelType.values().filter {
    val managerCanGrantAssistant =
      panelType == PanelType.MANAGER && it == PanelType.ASSISTANT_OFFICIAL
    managerCanGrantAssistant || (
      it.hierarchyLevel > panel.hierarchyLevel &&
        (panelType != PanelType.MANAGER && panelType != PanelType.SUPER_ADMIN &&
          panelType != PanelType.BD && panelType != PanelType.BD_LEADER || it !in excludedForNonOfficial)
      )
  }
}

internal fun authorizedSectionsForPanel(panel: EnterprisePanelEntity): List<EnterpriseNavSection> {
  val panelType = runCatching { PanelType.valueOf(panel.panelType) }.getOrDefault(PanelType.HOSTING)
  val perms = if (panelType == PanelType.OFFICIAL) EnterprisePermission.ALL else EnterprisePermission.fromCsv(panel.permissionsCsv)

  val list = mutableListOf(EnterpriseNavSection.DASHBOARD)
  when (panelType) {
    PanelType.OFFICIAL -> return EnterpriseNavSection.values().toList()
    PanelType.MANAGER, PanelType.SUPER_ADMIN -> {
      if (perms.contains(EnterprisePermission.AGENCY_MANAGEMENT)) list += EnterpriseNavSection.AGENCIES
      list += EnterpriseNavSection.BD
      if (perms.contains(EnterprisePermission.HOST_MANAGEMENT)) list += EnterpriseNavSection.HOSTING
      list += EnterpriseNavSection.SETTINGS
    }
    PanelType.ADMIN, PanelType.ADMIN_LEADER -> {
      list += EnterpriseNavSection.MANAGEMENT
      if (perms.contains(EnterprisePermission.USER_MANAGEMENT)) list += EnterpriseNavSection.USERS
      list += EnterpriseNavSection.REQUESTS
      if (perms.contains(EnterprisePermission.REPORTS_ACCESS)) list += EnterpriseNavSection.REPORTS
      list += EnterpriseNavSection.NOTIFICATIONS
    }
    PanelType.BD, PanelType.BD_LEADER -> {
      list += EnterpriseNavSection.BD
      list += EnterpriseNavSection.AGENCIES
      list += EnterpriseNavSection.SETTINGS
    }
    PanelType.AGENCY, PanelType.AGENCY_LEADER -> {
      list += EnterpriseNavSection.AGENCIES
      list += EnterpriseNavSection.HOSTING
      list += EnterpriseNavSection.REQUESTS
      if (perms.contains(EnterprisePermission.REPORTS_ACCESS)) list += EnterpriseNavSection.REPORTS
      list += EnterpriseNavSection.NOTIFICATIONS
    }
    PanelType.HOSTING -> {
      list += EnterpriseNavSection.HOSTING
      list += EnterpriseNavSection.REQUESTS
      if (perms.contains(EnterprisePermission.REPORTS_ACCESS)) list += EnterpriseNavSection.REPORTS
      list += EnterpriseNavSection.NOTIFICATIONS
    }
    PanelType.ASSISTANT_OFFICIAL -> {
      return listOf(EnterpriseNavSection.DASHBOARD)
    }
    PanelType.COIN_RESELLER, PanelType.SUPER_COIN_RESELLER -> {
      list += EnterpriseNavSection.COIN_RESELLERS
      if (perms.contains(EnterprisePermission.FINANCIAL_ACCESS)) list += EnterpriseNavSection.FINANCE
      list += EnterpriseNavSection.REQUESTS
      if (perms.contains(EnterprisePermission.REPORTS_ACCESS)) list += EnterpriseNavSection.REPORTS
      list += EnterpriseNavSection.NOTIFICATIONS
    }
  }
  return list.distinct()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnterpriseHubScreen(
  repository: LivoRepository,
  onBackClick: () -> Unit,
  initialPanelId: String? = null
) {
  val currentUser by repository.currentUser.collectAsState()
  val scope = rememberCoroutineScope()

  // Live DB streams
  val allPanels by repository.enterprise.observeAllPanels().collectAsState(initial = emptyList())
  val departments by repository.enterprise.observeDepartments().collectAsState(initial = emptyList())
  val bdProfiles by repository.enterprise.observeBdProfiles().collectAsState(initial = emptyList())
  val hostProfiles by repository.enterprise.observeHostProfiles().collectAsState(initial = emptyList())
  val resellerProfiles by repository.enterprise.observeResellerProfiles().collectAsState(initial = emptyList())
  val ledger by repository.enterprise.observeFinancialLedger().collectAsState(initial = emptyList())
  val commissionPlans by repository.enterprise.observeCommissionPlans().collectAsState(initial = emptyList())
  val commissionRecords by repository.enterprise.observeCommissionRecords().collectAsState(initial = emptyList())
  val workflowRequests by repository.enterprise.observeWorkflowRequests().collectAsState(initial = emptyList())
  val loginSessions by repository.enterprise.observeLoginSessions().collectAsState(initial = emptyList())
  val announcements by repository.enterprise.observeAnnouncements().collectAsState(initial = emptyList())

  val allUsers by repository.observeAllUsers().collectAsState(initial = emptyList())
  val allRooms by repository.activeRooms.collectAsState(initial = emptyList())
  val allAgencies by repository.observeAgencies().collectAsState(initial = emptyList())
  val allReports by repository.observeReports().collectAsState(initial = emptyList())
  val auditLogs by repository.observeAuditLogs().collectAsState(initial = emptyList())
  val notifications by repository.observeNotifications(currentUser?.id ?: "").collectAsState(initial = emptyList())

  val panelConfigs by repository.observeAllPanelConfigs().collectAsState(initial = emptyList())
  val panelTemplates by repository.observeAllPanelTemplates().collectAsState(initial = emptyList())
  val currencySettings by repository.observeCurrencySettings().collectAsState(initial = null)
  val allWallets by repository.superAdmin.observeAllWallets().collectAsState(initial = emptyList())

  var ownerMetrics by remember { mutableStateOf(OwnerDashboardMetrics()) }
  var refreshTrigger by remember { mutableStateOf(0) }
  var lastExpiryCheckMs by remember { mutableStateOf(0L) }

  LaunchedEffect(currentUser?.id, refreshTrigger, allPanels.size, workflowRequests.size, ledger.size) {
    val nowMs = System.currentTimeMillis()
    if (refreshTrigger > 0 || nowMs - lastExpiryCheckMs >= 60_000L) {
      lastExpiryCheckMs = nowMs
      repository.enterprise.evaluatePanelExpirations()
    }
    ownerMetrics = repository.enterprise.getOwnerDashboardMetrics()
  }

  val myManagerPerm by repository.managerAssets
    .observeManagerPermission(currentUser?.id.orEmpty())
    .collectAsState(initial = null)

  val myActivePanels = remember(currentUser, allPanels, myManagerPerm) {
    val user = currentUser ?: return@remember emptyList()
    val now = System.currentTimeMillis()
    val active = allPanels.filter { it.userId == user.id && it.status == "ACTIVE" && (it.expiresAt <= 0L || it.expiresAt > now) }
    if ((user.role == UserRole.OFFICIAL || user.isSuperOfficialAdmin()) && active.none { it.panelType == PanelType.OFFICIAL.name }) {
      listOf(
        EnterprisePanelEntity(
          panelId = "PNL-L1-OWNER",
          accountId = "ACC-${user.livoId}",
          userId = user.id,
          userLivoId = user.livoId,
          userName = user.nickname,
          userAvatar = user.avatarUrl,
          panelType = PanelType.OFFICIAL.name,
          hierarchyLevel = 1,
          permissionsCsv = EnterprisePermission.toCsv(EnterprisePermission.ALL),
          status = "ACTIVE"
        )
      ) + active
    } else if (active.isEmpty() && myManagerPerm?.isEnabled == true) {
      listOf(
        EnterprisePanelEntity(
          panelId = "PNL-MGR-${user.livoId}",
          accountId = "ACC-${user.livoId}",
          userId = user.id,
          userLivoId = user.livoId,
          userName = user.nickname,
          userAvatar = user.avatarUrl,
          panelType = PanelType.MANAGER.name,
          hierarchyLevel = 3,
          permissionsCsv = EnterprisePermission.toCsv(listOf(EnterprisePermission.REPORTS_ACCESS)),
          status = "ACTIVE"
        )
      )
    } else {
      active
    }
  }

  if (currentUser == null || myActivePanels.isEmpty()) {
    NonPrivilegedPortalScreen(
      currentUser = currentUser,
      repository = repository,
      onBackClick = onBackClick
    )
    return
  }

  val activeUserId = currentUser?.id ?: ""
  val canManageBanners by repository.banners.observeCanManageBanners(activeUserId).collectAsState(initial = false)

  var selectedPanelId by remember(myActivePanels, initialPanelId) {
    mutableStateOf(
      initialPanelId?.takeIf { id -> myActivePanels.any { it.panelId == id } }
        ?: myActivePanels.first().panelId
    )
  }
  val activePanel = myActivePanels.firstOrNull { it.panelId == selectedPanelId } ?: myActivePanels.first()
  val hierarchyScope = remember(activePanel, allPanels, bdProfiles, allAgencies, hostProfiles) {
    computeHierarchyScope(activePanel, allPanels, bdProfiles, allAgencies, hostProfiles)
  }
  val authorizedSections = remember(activePanel) { authorizedSectionsForPanel(activePanel) }
  var currentSection by remember(activePanel.panelId) { mutableStateOf(authorizedSections.first()) }
  val sectionHistory = remember(activePanel.panelId) { mutableStateListOf<EnterpriseNavSection>() }
  if (!authorizedSections.contains(currentSection)) {
    currentSection = authorizedSections.first()
  }

  var ownerToolTab by remember { mutableStateOf(0) } // Used inside Owner/Manager Settings subtabs
  var activeOfficialModule by remember(activePanel.panelId) { mutableStateOf<OfficialControlModule?>(null) }
  var selectedWalletUser by remember { mutableStateOf<UserEntity?>(null) }
  var showVipSendDialog by remember { mutableStateOf(false) }
  var showTargetDashboardDialog by remember { mutableStateOf(false) }
  var showSalaryPayoutDialog by remember { mutableStateOf(false) }

  val navigateToSection: (EnterpriseNavSection) -> Unit = { target ->
    if (target != currentSection) {
      sectionHistory.remove(target)
      sectionHistory.add(currentSection)
      currentSection = target
    }
    activeOfficialModule = null
  }

  val handleBack: () -> Unit = {
    when {
      activeOfficialModule != null && activeOfficialModule != OfficialControlModule.SUPER_DASHBOARD -> {
        activeOfficialModule = null
      }
      sectionHistory.isNotEmpty() -> {
        currentSection = sectionHistory.removeAt(sectionHistory.lastIndex)
      }
      else -> onBackClick()
    }
  }

  BackHandler(enabled = (activeOfficialModule != null && activeOfficialModule != OfficialControlModule.SUPER_DASHBOARD) || sectionHistory.isNotEmpty()) {
    handleBack()
  }

  BoxWithConstraints(
    modifier = Modifier
      .fillMaxSize()
      .background(EnterpriseColors.BgDark)
  ) {
    val isExpandedScreen = maxWidth >= 840.dp

    Row(modifier = Modifier.fillMaxSize()) {
      if (isExpandedScreen) {
        NavigationRail(
          containerColor = EnterpriseColors.SurfaceSidebar,
          contentColor = EnterpriseColors.TextMain,
          modifier = Modifier.statusBarsPadding().navigationBarsPadding()
        ) {
          IconButton(onClick = handleBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = EnterpriseColors.GoldBright)
          }
          Spacer(modifier = Modifier.height(6.dp))
          authorizedSections.forEach { sec ->
            NavigationRailItem(
              selected = currentSection == sec && activeOfficialModule == null,
              onClick = { navigateToSection(sec) },
              icon = { Icon(navIconFor(sec), contentDescription = sec.title) },
              label = { Text(sec.title, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
              colors = NavigationRailItemDefaults.colors(
                selectedIconColor = EnterpriseColors.GoldBright,
                selectedTextColor = EnterpriseColors.GoldBright,
                indicatorColor = EnterpriseColors.GoldPrimary.copy(alpha = 0.2f),
                unselectedIconColor = EnterpriseColors.TextMuted,
                unselectedTextColor = EnterpriseColors.TextMuted
              )
            )
          }
        }
      }

      Scaffold(
        containerColor = EnterpriseColors.BgDark,
        topBar = {
          Surface(
            color = EnterpriseColors.SurfaceSidebar,
            border = BorderStroke(0.8.dp, EnterpriseColors.BorderSubtle),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
              ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                  if (!isExpandedScreen) {
                    IconButton(onClick = handleBack, modifier = Modifier.testTag("enterprise_back_button")) {
                      Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = EnterpriseColors.TextMain)
                    }
                  }
                  Column {
                    val pType = runCatching { PanelType.valueOf(activePanel.panelType) }.getOrNull()
                    Text(
                      text = pType?.displayName ?: activePanel.panelType,
                      color = EnterpriseColors.GoldBright,
                      fontWeight = FontWeight.Black,
                      fontSize = 15.sp,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                    Text(
                      text = if (activePanel.panelType == PanelType.OFFICIAL.name) {
                        "SUPER OFFICIAL ADMIN ID: $SUPER_OFFICIAL_ADMIN_LIVO_ID"
                      } else {
                        "Panel: ${activePanel.panelId} • Acct: ${activePanel.accountId} • Exp: ${formatEnterpriseDate(activePanel.expiresAt)}"
                      },
                      color = EnterpriseColors.TextMuted,
                      fontSize = 10.sp,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                  }
                }
                EnterpriseStatusPill(
                  text = if (activePanel.panelType == PanelType.OFFICIAL.name) "ID $SUPER_OFFICIAL_ADMIN_LIVO_ID" else "L${activePanel.hierarchyLevel}",
                  color = EnterpriseColors.GoldPrimary
                )
              }

              // Multi-panel switcher if user holds more than one authorized role panel
              if (myActivePanels.size > 1) {
                LazyRow(
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                  items(myActivePanels, key = { it.panelId }) { p ->
                    FilterChip(
                      selected = p.panelId == activePanel.panelId,
                      onClick = { selectedPanelId = p.panelId },
                      label = { Text("L${p.hierarchyLevel} ${p.panelType}", fontSize = 10.sp) },
                      modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    )
                  }
                }
              }

              if (!isExpandedScreen) {
                ScrollableTabRow(
                  selectedTabIndex = authorizedSections.indexOf(currentSection).coerceAtLeast(0),
                  containerColor = EnterpriseColors.SurfaceSidebar,
                  contentColor = EnterpriseColors.GoldBright,
                  edgePadding = 8.dp,
                  divider = {}
                ) {
                  authorizedSections.forEach { sec ->
                    Tab(
                      selected = currentSection == sec && activeOfficialModule == null,
                      onClick = { navigateToSection(sec) },
                      text = {
                        Text(
                          text = sec.title,
                          fontSize = 11.5.sp,
                          fontWeight = if (currentSection == sec) FontWeight.Bold else FontWeight.Normal,
                          color = if (currentSection == sec) EnterpriseColors.GoldBright else EnterpriseColors.TextMuted
                        )
                      }
                    )
                  }
                }
              }
              StaffQuickActionsBar(
                activePanel = activePanel,
                onOpenVipSend = { showVipSendDialog = true },
                onOpenTargets = { showTargetDashboardDialog = true },
                onOpenSalaryPayout = { showSalaryPayoutDialog = true }
              )
            }
          }
        }
      ) { paddingVals ->
        Box(modifier = Modifier.fillMaxSize().padding(paddingVals)) {
          val openedModule = activeOfficialModule
          if (activePanel.panelType == PanelType.OFFICIAL.name &&
            openedModule != null &&
            openedModule != OfficialControlModule.SUPER_DASHBOARD
          ) {
            Column(modifier = Modifier.fillMaxSize()) {
              Surface(
                color = EnterpriseColors.SurfaceSidebar,
                border = BorderStroke(0.6.dp, EnterpriseColors.BorderSubtle),
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                  IconButton(
                    onClick = { activeOfficialModule = null },
                    modifier = Modifier.testTag("official_module_back_btn")
                  ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Master Control", tint = EnterpriseColors.GoldBright)
                  }
                  Text(
                    text = "Module ${openedModule.number}: ${openedModule.title}",
                    color = EnterpriseColors.GoldBright,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }
              }
              Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (openedModule) {
                  OfficialControlModule.SUPER_DASHBOARD -> Unit
                  OfficialControlModule.USER_MANAGEMENT -> SuperAdminUserManagementView(
                    repository = repository,
                    onOpenWalletForUser = { u ->
                      selectedWalletUser = u
                      activeOfficialModule = OfficialControlModule.WALLET_MANAGEMENT
                    }
                  )
                  OfficialControlModule.ROOM_MANAGEMENT -> SuperAdminRoomManagementView(repository)
                  OfficialControlModule.WALLET_MANAGEMENT -> SuperAdminWalletManagementView(repository, selectedWalletUser)
                  OfficialControlModule.COIN_MANAGEMENT -> SuperAdminCoinManagementView(repository)
                  OfficialControlModule.DIAMOND_MANAGEMENT -> SuperAdminDiamondManagementView(repository)
                  OfficialControlModule.VIP_MANAGEMENT -> SuperAdminVipControlView(repository)
                  OfficialControlModule.GIFT_MANAGEMENT -> OfficialGiftAdminView(repository)
                  OfficialControlModule.AGENCY_MANAGEMENT -> AgencyOperationsView(activePanel, repository, allAgencies, hostProfiles)
                  OfficialControlModule.BD_MANAGEMENT -> BdOperationsView(activePanel, repository, bdProfiles, allAgencies)
                  OfficialControlModule.RESELLER_MANAGEMENT -> CoinResellerOperationsView(activePanel, repository, resellerProfiles, ledger)
                  OfficialControlModule.ADMIN_MANAGEMENT -> ManagementTierView(activePanel, repository, allPanels, allUsers, allRooms, allReports, departments)
                  OfficialControlModule.PERMISSION_MANAGEMENT -> DynamicPanelBuilderView(repository, panelConfigs, panelTemplates)
                  OfficialControlModule.REPORTS_MANAGEMENT -> SuperAdminReportsView(repository)
                  OfficialControlModule.NOTIFICATIONS -> SuperAdminNotificationsView(repository)
                  OfficialControlModule.APP_CONFIGURATION -> SuperAdminAppConfigView(repository)
                  OfficialControlModule.SECURITY_CENTER -> SuperAdminSecurityCenterView(repository)
                  OfficialControlModule.AUDIT_LOGS -> SuperAdminAuditLogsView(repository)
                  OfficialControlModule.FINANCIAL_ANALYTICS -> SuperAdminFinancialAnalyticsView(repository)
                  OfficialControlModule.SYSTEM_MONITORING -> SuperAdminSystemMonitoringView(repository)
                  OfficialControlModule.EFFECT_MANAGEMENT -> OfficialEffectManagementView(repository)
                  OfficialControlModule.COIN_PROFIT -> CoinProfitAdminScreen(repository)
                  OfficialControlModule.OFFICIAL_REWARDS -> OfficialRewardsAdminScreen(repository)
                  OfficialControlModule.REGION_CONTROL -> OfficialRegionControlView(repository)
                }
              }
            }
          } else when (currentSection) {
            EnterpriseNavSection.DASHBOARD -> {
              when (activePanel.panelType) {
                PanelType.OFFICIAL.name -> OwnerMasterDashboardView(
                  repository = repository,
                  metrics = ownerMetrics,
                  panels = allPanels,
                  resellers = resellerProfiles,
                  departments = departments,
                  onOpenSettingsSubTab = { idx ->
                    val remapped = when {
                      idx == 4 || idx == 5 -> 3 // Removed Lucky Gifts & Frames tabs redirect to Gifts
                      idx > 5 -> idx - 2
                      else -> idx
                    }
                    ownerToolTab = remapped
                    navigateToSection(EnterpriseNavSection.SETTINGS)
                  },
                  onOpenModule = { mod ->
                    if (mod == OfficialControlModule.SUPER_DASHBOARD) {
                      activeOfficialModule = null
                    } else {
                      selectedWalletUser = null
                      activeOfficialModule = mod
                    }
                  },
                  onRefreshMetrics = { refreshTrigger++ }
                )
                PanelType.ASSISTANT_OFFICIAL.name -> AssistantOfficialPanelScreen(repository = repository, activePanel = activePanel)
                PanelType.BD.name, PanelType.BD_LEADER.name -> BdOperationsView(activePanel, repository, hierarchyScope.scopedBds, hierarchyScope.scopedAgencies)
                PanelType.AGENCY.name, PanelType.AGENCY_LEADER.name -> AgencyOperationsView(activePanel, repository, hierarchyScope.scopedAgencies, hierarchyScope.scopedHosts)
                PanelType.HOSTING.name -> HostingOperationsView(activePanel, repository, hierarchyScope.scopedHosts, hierarchyScope.scopedAgencies)
                PanelType.COIN_RESELLER.name, PanelType.SUPER_COIN_RESELLER.name -> CoinResellerOperationsView(activePanel, repository, resellerProfiles, ledger)
                else -> ManagementTierView(
                  activePanel = activePanel,
                  repository = repository,
                  allPanels = hierarchyScope.subordinatePanels,
                  allUsers = allUsers,
                  allRooms = allRooms,
                  allReports = allReports,
                  departments = departments,
                  isPreScoped = true
                )
              }
            }
            EnterpriseNavSection.MANAGEMENT, EnterpriseNavSection.USERS -> {
              ManagementTierView(
                activePanel = activePanel,
                repository = repository,
                allPanels = hierarchyScope.subordinatePanels,
                allUsers = allUsers,
                allRooms = allRooms,
                allReports = allReports,
                departments = departments,
                isPreScoped = true
              )
            }
            EnterpriseNavSection.BD -> BdOperationsView(activePanel, repository, hierarchyScope.scopedBds, hierarchyScope.scopedAgencies)
            EnterpriseNavSection.AGENCIES -> AgencyOperationsView(activePanel, repository, hierarchyScope.scopedAgencies, hierarchyScope.scopedHosts)
            EnterpriseNavSection.HOSTING -> HostingOperationsView(activePanel, repository, hierarchyScope.scopedHosts, hierarchyScope.scopedAgencies)
            EnterpriseNavSection.COIN_RESELLERS -> CoinResellerOperationsView(activePanel, repository, resellerProfiles, ledger)
            EnterpriseNavSection.FINANCE -> FinanceAndCommissionsView(activePanel, repository, ledger, commissionPlans, commissionRecords)
            EnterpriseNavSection.REQUESTS -> WorkflowRequestsView(activePanel, repository, workflowRequests)
            EnterpriseNavSection.REPORTS -> EnterpriseReportsView(repository)
            EnterpriseNavSection.NOTIFICATIONS -> NotificationsAndSecurityView(true, activePanel, repository, notifications, announcements, loginSessions, auditLogs)
            EnterpriseNavSection.SETTINGS -> {
              if (activePanel.panelType == PanelType.OFFICIAL.name) {
                Column(modifier = Modifier.fillMaxSize()) {
                  ScrollableTabRow(
                    selectedTabIndex = ownerToolTab.coerceIn(0, 24),
                    containerColor = EnterpriseColors.SurfaceSidebar,
                    contentColor = EnterpriseColors.GoldBright
                  ) {
                    listOf(
                      "Security & Audit",
                      "Currency & Payouts",
                      "Panel Builder",
                      "Gifts",
                      "Rankings",
                      "VIP Admin",
                      "CP Config",
                      "VIP Config",
                      "Home Banners",
                      "Room Games",
                      "Stories & Media",
                      "Decorations",
                      "Media/Games/Emoji",
                      "Charm & Wealth",
                      "Theme Store",
                      "18 Languages",
                      "Auth & Security",
                      "MILO Moderation",
                      "Custom IDs",
                      "Role Permissions",
                      "Assistant Official",
                      "Effect Management",
                      "Agency Management",
                      "Rocket Launch",
                      "CP Ranking"
                    ).forEachIndexed { idx, lbl ->
                      Tab(selected = ownerToolTab == idx, onClick = { ownerToolTab = idx }, text = { Text(lbl, fontSize = 11.sp) })
                    }
                  }
                  when (ownerToolTab) {
                    0 -> NotificationsAndSecurityView(false, activePanel, repository, notifications, announcements, loginSessions, auditLogs)
                    1 -> CurrencyManagementAdminView(repository, currencySettings)
                    2 -> DynamicPanelBuilderView(repository, panelConfigs, panelTemplates)
                    3 -> OfficialGiftAdminView(repository)
                    4 -> RankingManagementAdminView(repository)
                    5 -> OfficialVipAdminView(repository)
                    6 -> CpConfigAdminView(repository)
                    7 -> VipConfigAdminView(repository)
                    8 -> LazyColumn(contentPadding = PaddingValues(14.dp), modifier = Modifier.fillMaxSize()) {
                      item { BannerManagementSection(repository, isOfficialOwner = true) }
                    }
                    9 -> OfficialGamesAdminView(repository)
                    10 -> OfficialStoriesAdminView(repository)
                    11 -> ManagerAssetStudioView(repository, isOwnerOrSuperAdmin = true)
                    12 -> ManagerOperationsStudioView(repository, isOwnerOrSuperAdmin = true)
                    13 -> OwnerCharmWealthAdminView(repository)
                    14 -> OwnerThemeStoreAdminView(repository)
                    15 -> OwnerLanguageAdminView(repository)
                    16 -> OwnerAuthSecurityAdminView(repository)
                    17 -> LivoModerationAdminView(repository)
                    18 -> CustomIdAdminView(panelRoleHint = "OFFICIAL")
                    19 -> RolePermissionControlView(repository)
                    20 -> AssistantOfficialPanelScreen(repository)
                    21 -> OfficialEffectManagementView(repository)
                    22 -> com.example.ui.screens.admin.OfficialAgencyAdminView(repository)
                    23 -> com.example.ui.screens.admin.OfficialRocketAdminView(repository)
                    else -> com.example.ui.screens.admin.OfficialCpRankingAdminView(repository)
                  }
                }
              } else if (
                activePanel.panelType == PanelType.MANAGER.name ||
                activePanel.panelType == PanelType.SUPER_ADMIN.name ||
                activePanel.panelType == PanelType.BD.name ||
                activePanel.panelType == PanelType.BD_LEADER.name
              ) {
                val isSuper = activePanel.panelType == PanelType.SUPER_ADMIN.name || currentUser?.role == UserRole.SUPER_ADMIN
                val isBdPanel = activePanel.panelType == PanelType.BD.name || activePanel.panelType == PanelType.BD_LEADER.name
                val roleHint = when (activePanel.panelType) {
                  PanelType.SUPER_ADMIN.name -> "SUPER_ADMIN"
                  PanelType.BD.name, PanelType.BD_LEADER.name -> "BD"
                  else -> "MANAGER"
                }
                val subtabs = remember(canManageBanners, isBdPanel) {
                  buildList {
                    add("Decorations")
                    if (!isBdPanel) add("Custom IDs")
                    if (!isBdPanel && canManageBanners) add("Home Banners")
                  }
                }
                val safeIdx = ownerToolTab.coerceIn(0, subtabs.lastIndex)
                Column(modifier = Modifier.fillMaxSize()) {
                  ScrollableTabRow(
                    selectedTabIndex = safeIdx,
                    containerColor = EnterpriseColors.SurfaceSidebar,
                    contentColor = EnterpriseColors.GoldBright
                  ) {
                    subtabs.forEachIndexed { idx, lbl ->
                      Tab(
                        selected = safeIdx == idx,
                        onClick = { ownerToolTab = idx },
                        text = { Text(lbl, fontSize = 11.sp) },
                        modifier = Modifier.testTag("settings_subtab_${lbl.lowercase().replace(" ", "_")}")
                      )
                    }
                  }
                  when (subtabs[safeIdx]) {
                    "Decorations" -> ManagerAssetStudioView(
                      repository = repository,
                      isOwnerOrSuperAdmin = isSuper,
                      restrictedSendOnly = true
                    )
                    "Custom IDs" -> CustomIdAdminView(
                      panelRoleHint = roleHint,
                      simplifiedSearchOnly = true
                    )
                    "Home Banners" -> LazyColumn(contentPadding = PaddingValues(14.dp), modifier = Modifier.fillMaxSize()) {
                      item { BannerManagementSection(repository, isOfficialOwner = false) }
                    }
                  }
                }
              } else {
                NotificationsAndSecurityView(false, activePanel, repository, notifications, announcements, loginSessions, auditLogs)
              }
            }
          }
        }
      }
    }
  }

  val diamondsPerUsdRate = currencySettings?.diamondsPerUsdWithdrawal ?: 500_000L
  if (showVipSendDialog) {
    RoleVipSendDialog(
      activePanel = activePanel,
      repository = repository,
      allUsers = allUsers,
      onDismiss = { showVipSendDialog = false }
    )
  }
  if (showTargetDashboardDialog) {
    StaffTargetDashboardDialog(
      activePanel = activePanel,
      hierarchyScope = hierarchyScope,
      allUsers = allUsers,
      allPanels = allPanels,
      allWallets = allWallets,
      diamondsPerUsd = diamondsPerUsdRate,
      onDismiss = { showTargetDashboardDialog = false }
    )
  }
  if (showSalaryPayoutDialog && activePanel.panelType == PanelType.OFFICIAL.name) {
    OfficialSalaryPayoutDialog(
      repository = repository,
      allPanels = allPanels,
      allBds = bdProfiles,
      allAgencies = allAgencies,
      allHosts = hostProfiles,
      allUsers = allUsers,
      allWallets = allWallets,
      diamondsPerUsd = diamondsPerUsdRate,
      onDismiss = { showSalaryPayoutDialog = false }
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NonPrivilegedPortalScreen(
  currentUser: UserEntity?,
  repository: LivoRepository,
  onBackClick: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var selectedReqType by remember { mutableStateOf(WorkflowRequestType.NEW_HOST_APP) }
  var notes by remember { mutableStateOf("") }

  Scaffold(
    containerColor = EnterpriseColors.BgDark,
    topBar = {
      TopAppBar(
        title = { Text("Management Access & Applications", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold) },
        navigationIcon = {
          IconButton(onClick = onBackClick) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = EnterpriseColors.TextMain)
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = EnterpriseColors.SurfaceSidebar)
      )
    }
  ) { pad ->
    LazyColumn(
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.fillMaxSize().padding(pad)
    ) {
      item {
        EnterpriseSectionBanner(
          title = "No Active Management Panel Assigned",
          subtitle = "RBAC Protection: Your account (${currentUser?.livoId ?: "Guest"}) does not hold an active management panel. Submit an application below for review.",
          badgeText = "STANDARD USER",
          icon = Icons.Default.Lock
        )
      }

      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
          border = BorderStroke(0.8.dp, EnterpriseColors.GoldBorder),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Apply for Management / Host / Agency / BD Role", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(listOf(WorkflowRequestType.NEW_HOST_APP, WorkflowRequestType.NEW_AGENCY_APP, WorkflowRequestType.NEW_BD_APP, WorkflowRequestType.PANEL_CREATION)) { wt ->
                FilterChip(selected = selectedReqType == wt, onClick = { selectedReqType = wt }, label = { Text(wt.displayName, fontSize = 10.5.sp) })
              }
            }
            OutlinedTextField(
              value = notes,
              onValueChange = { notes = it },
              label = { Text("Application Details / Contact / Experience") },
              colors = enterpriseTextFieldColors(),
              modifier = Modifier.fillMaxWidth()
            )
            Button(
              onClick = {
                scope.launch {
                  val res = repository.enterprise.submitWorkflowRequest(selectedReqType, notes = notes)
                  Toast.makeText(context, res.fold({ "Submitted ${it.requestCode}" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                  notes = ""
                }
              },
              colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
              modifier = Modifier.fillMaxWidth().height(48.dp)
            ) { Text("Submit Application", fontWeight = FontWeight.Bold) }
          }
        }
      }
    }
  }
}
