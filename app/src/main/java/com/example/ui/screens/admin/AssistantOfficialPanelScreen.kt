package com.example.ui.screens.admin

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.EffectManagementRepository
import com.example.data.repository.LivoRepository
import com.example.ui.components.LivoMediaImage
import com.example.ui.screens.enterprise.*
import kotlinx.coroutines.launch

private enum class AssistantPanelTab(val label: String) {
  DASHBOARD("Dashboard"),
  USERS("Users"),
  PANELS("Panels"),
  COINS("Coins"),
  VIP("VIP"),
  GIFTS("Gifts"),
  EFFECTS("Effects"),
  ROOMS("Rooms"),
  DECORATIONS("Decorations"),
  GAMES("Games"),
  BANNERS("Banners"),
  REPORTS("Reports"),
  HISTORY("History")
}

@Composable
fun AssistantOfficialPanelScreen(
  repository: LivoRepository,
  activePanel: EnterprisePanelEntity? = null
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val userId = currentUser?.id.orEmpty()
  val isSuperOfficial = currentUser?.let { it.isSuperOfficialAdmin() || it.role == UserRole.OFFICIAL } == true

  val myAccount by repository.roleAssets.observeAssistantOfficialAccount(userId).collectAsState(initial = null)
  val permConfig by repository.roleAssets.observeRolePermission(RoleAssetTarget.ASSISTANT_OFFICIAL.key).collectAsState(initial = null)
  val allPanels by repository.enterprise.observeAllPanels().collectAsState(initial = emptyList())

  val now = remember { System.currentTimeMillis() }
  val resolvedAssistantPanel = remember(activePanel, allPanels, userId) {
    activePanel?.takeIf { it.panelType == PanelType.ASSISTANT_OFFICIAL.name }
      ?: allPanels.firstOrNull {
        it.userId == userId && it.panelType == PanelType.ASSISTANT_OFFICIAL.name
      }
  }
  val isPanelExpired = resolvedAssistantPanel != null &&
    (resolvedAssistantPanel.status == "EXPIRED" ||
      (resolvedAssistantPanel.expiresAt > 0L && resolvedAssistantPanel.expiresAt <= now))
  val isAccountSuspended = myAccount?.status == "SUSPENDED" || resolvedAssistantPanel?.status == "SUSPENDED"
  val hasActivePanelRecord = resolvedAssistantPanel != null &&
    resolvedAssistantPanel.status == "ACTIVE" &&
    (resolvedAssistantPanel.expiresAt <= 0L || resolvedAssistantPanel.expiresAt > now)

  val isActiveRole = isSuperOfficial || (
    !isAccountSuspended &&
      !isPanelExpired &&
      (currentUser?.role == UserRole.ASSISTANT_OFFICIAL || hasActivePanelRecord)
    )

  if (!isActiveRole) {
    val deniedTitle = when {
      isPanelExpired -> "Assistant Official Panel Expired"
      isAccountSuspended -> "Assistant Official Access Suspended"
      else -> "Assistant Official Access Required"
    }
    val deniedMessage = when {
      isPanelExpired -> "Your assigned panel validity period has ended. Contact the Main Official Panel to renew your access."
      isAccountSuspended -> "Your Assistant Official privileges are currently suspended by the Main Official Panel."
      else -> "This panel is restricted to active Assistant Official accounts assigned by Super Official Admin."
    }
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .fillMaxSize()
        .background(EnterpriseColors.BgDark)
        .padding(24.dp)
        .testTag("assistant_official_access_denied")
    ) {
      Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(0.9.dp, EnterpriseColors.Crimson.copy(alpha = 0.55f))
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.padding(24.dp)
        ) {
          Icon(Icons.Default.Lock, contentDescription = null, tint = EnterpriseColors.Crimson, modifier = Modifier.size(40.dp))
          Text(deniedTitle, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
          Text(deniedMessage, color = EnterpriseColors.TextMuted, fontSize = 12.sp)
        }
      }
    }
    return
  }

  val perms = if (isSuperOfficial) {
    RolePermissionConfigEntity(
      roleKey = "OFFICIAL",
      canCreateAssets = true,
      canPublishAssets = true,
      canSendAssets = true,
      canSendGifts = true,
      canSendVip = true,
      canManageUsers = true,
      canViewReports = true,
      canAccessStore = true,
      maxVipGiftLevel = 7,
      maxDailyAssetSends = 5000
    )
  } else {
    permConfig ?: RolePermissionConfigEntity(
      roleKey = RoleAssetTarget.ASSISTANT_OFFICIAL.key,
      canCreateAssets = true,
      canSendAssets = true,
      canSendGifts = true,
      canViewReports = true
    )
  }

  val allUsers by repository.observeAllUsers().collectAsState(initial = emptyList())
  val allRooms by repository.activeRooms.collectAsState(initial = emptyList())
  val allAgencies by repository.observeAgencies().collectAsState(initial = emptyList())
  val allHosts by repository.enterprise.observeHostProfiles().collectAsState(initial = emptyList())
  val allResellers by repository.enterprise.observeResellerProfiles().collectAsState(initial = emptyList())
  val departments by repository.enterprise.observeDepartments().collectAsState(initial = emptyList())
  val assistantAssets by repository.roleAssets.observeRoleAssets(RoleAssetTarget.ASSISTANT_OFFICIAL.key).collectAsState(initial = emptyList())
  val deliveryHistory by repository.roleAssets.observeDeliveryHistoryForRole(RoleAssetTarget.ASSISTANT_OFFICIAL.key).collectAsState(initial = emptyList())
  val reports by repository.observeReports().collectAsState(initial = emptyList())
  val requests by repository.enterprise.observeWorkflowRequests().collectAsState(initial = emptyList())
  val activityLogs by repository.roleAssets.observeRoleActivityLogsForRole(RoleAssetTarget.ASSISTANT_OFFICIAL.key).collectAsState(initial = emptyList())
  val gifts by repository.giftEngine.observeAllGifts().collectAsState(initial = emptyList())

  val availableTabs = remember(isSuperOfficial, perms, currentUser) {
    buildList {
      add(AssistantPanelTab.DASHBOARD)
      add(AssistantPanelTab.USERS)
      add(AssistantPanelTab.PANELS)
      if (isSuperOfficial || perms.canManageUsers) add(AssistantPanelTab.COINS)
      if (isSuperOfficial || perms.canSendVip) add(AssistantPanelTab.VIP)
      if (isSuperOfficial || perms.canSendGifts) add(AssistantPanelTab.GIFTS)
      if (EffectManagementRepository.isOfficialAuthorized(currentUser)) add(AssistantPanelTab.EFFECTS)
      if (isSuperOfficial || perms.canManageUsers) add(AssistantPanelTab.ROOMS)
      add(AssistantPanelTab.DECORATIONS)
      if (isSuperOfficial || perms.canCreateAssets) add(AssistantPanelTab.GAMES)
      if (isSuperOfficial || perms.canPublishAssets) add(AssistantPanelTab.BANNERS)
      if (isSuperOfficial || perms.canViewReports) add(AssistantPanelTab.REPORTS)
      add(AssistantPanelTab.HISTORY)
    }
  }

  var selectedTab by remember(availableTabs) { mutableStateOf(AssistantPanelTab.DASHBOARD) }
  if (selectedTab !in availableTabs) selectedTab = availableTabs.first()

  // Users & Send state
  var searchLivoId by remember { mutableStateOf("") }
  var selectedGiftId by remember { mutableStateOf("") }
  var vipLevelToSend by remember { mutableStateOf("1") }
  var vipDaysToSend by remember { mutableStateOf("30") }
  var showCreateSubPanelDialog by remember { mutableStateOf(false) }
  var showReportsAuditLogs by remember { mutableStateOf(false) }

  val maxVipAllowed = if (isSuperOfficial) 7 else (myAccount?.maxVipLevel ?: perms.maxVipGiftLevel).coerceIn(0, 7)

  val managedPanels = remember(allPanels, resolvedAssistantPanel, isSuperOfficial, userId) {
    if (isSuperOfficial) {
      allPanels.filter { it.panelType != PanelType.OFFICIAL.name }
    } else if (resolvedAssistantPanel != null) {
      computeHierarchyScope(resolvedAssistantPanel, allPanels, emptyList(), emptyList(), emptyList()).subordinatePanels
    } else {
      allPanels.filter { it.parentUserId == userId }
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(EnterpriseColors.BgDark)
      .testTag("assistant_official_panel")
  ) {
    ScrollableTabRow(
      selectedTabIndex = availableTabs.indexOf(selectedTab).coerceAtLeast(0),
      containerColor = EnterpriseColors.SurfaceSidebar,
      contentColor = Color(0xFFA855F7),
      edgePadding = 8.dp
    ) {
      availableTabs.forEachIndexed { idx, tab ->
        Tab(
          selected = selectedTab == tab,
          onClick = { selectedTab = tab },
          text = { Text(tab.label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
          modifier = Modifier.testTag("assistant_panel_tab_${tab.name.lowercase()}")
        )
      }
    }

    when (selectedTab) {
      AssistantPanelTab.DASHBOARD -> {
        val kpi = remember(allUsers, allRooms, allAgencies, allHosts, allPanels, allResellers, requests, reports) {
          AssistantDashboardKpis(
            totalUsers = allUsers.size,
            activeUsers = allUsers.count { !it.isBanned },
            onlineUsers = allUsers.count { it.isOnline },
            totalRooms = allRooms.size,
            activeRooms = allRooms.count { it.status == "LIVE" || it.listenersCount > 0 },
            totalAgencies = allAgencies.size,
            totalHosts = allHosts.size,
            totalAdmins = allPanels.count { (it.panelType == PanelType.ADMIN.name || it.panelType == PanelType.ADMIN_LEADER.name) && it.status == "ACTIVE" },
            totalManagers = allPanels.count { it.panelType == PanelType.MANAGER.name && it.status == "ACTIVE" },
            totalCoinResellers = allResellers.count { !it.isSuperReseller },
            totalSuperCoinResellers = allResellers.count { it.isSuperReseller },
            pendingRequests = requests.count { it.status == "PENDING" },
            openReports = reports.count { it.status == "PENDING" }
          )
        }
        LazyColumn(
          contentPadding = PaddingValues(12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxSize()
        ) {
          item {
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = Color.Transparent,
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF4C1D95), Color(0xFF1E1B4B))))
            ) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Assistant Official Command", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Black, fontSize = 17.sp)
                Text(
                  "${currentUser?.nickname.orEmpty()} • Daily Limit: ${myAccount?.dailySendLimit ?: perms.maxDailyAssetSends}/day • VIP Cap: Lv.$maxVipAllowed",
                  color = Color(0xFFE2E8F0),
                  fontSize = 11.5.sp
                )
                resolvedAssistantPanel?.let { pnl ->
                  Text(
                    "Panel Valid Until: ${formatEnterpriseDate(pnl.expiresAt)} • Status: ${pnl.status}",
                    color = EnterpriseColors.Emerald,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold
                  )
                }
              }
            }
          }

          item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                AssistantKpiCard("Registered Users", "${kpi.totalUsers}", Color(0xFFA855F7), Modifier.weight(1f))
                AssistantKpiCard("Active Users", "${kpi.activeUsers}", Color(0xFF34D399), Modifier.weight(1f))
                AssistantKpiCard("Online Users", "${kpi.onlineUsers}", EnterpriseColors.Sky, Modifier.weight(1f))
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                AssistantKpiCard("Total Rooms", "${kpi.totalRooms}", EnterpriseColors.GoldBright, Modifier.weight(1f))
                AssistantKpiCard("Active Rooms", "${kpi.activeRooms}", Color(0xFF22D3EE), Modifier.weight(1f))
                AssistantKpiCard("Agencies", "${kpi.totalAgencies}", Color(0xFFF59E0B), Modifier.weight(1f))
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                AssistantKpiCard("Hosts", "${kpi.totalHosts}", Color(0xFFF472B6), Modifier.weight(1f))
                AssistantKpiCard("Admins", "${kpi.totalAdmins}", Color(0xFF818CF8), Modifier.weight(1f))
                AssistantKpiCard("Managers", "${kpi.totalManagers}", Color(0xFF60A5FA), Modifier.weight(1f))
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                AssistantKpiCard("Coin Resellers", "${kpi.totalCoinResellers}", Color(0xFFFBBF24), Modifier.weight(1f))
                AssistantKpiCard("Super Resellers", "${kpi.totalSuperCoinResellers}", EnterpriseColors.GoldPrimary, Modifier.weight(1f))
                AssistantKpiCard("Pending Reqs", "${kpi.pendingRequests}", EnterpriseColors.Crimson, Modifier.weight(1f))
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                AssistantKpiCard("Decorations", "${assistantAssets.size}", Color(0xFFC084FC), Modifier.weight(1f))
                AssistantKpiCard("Sent Assets", "${deliveryHistory.size}", EnterpriseColors.Sky, Modifier.weight(1f))
                AssistantKpiCard("Open Reports", "${kpi.openReports}", Color(0xFFFB923C), Modifier.weight(1f))
              }
            }
          }

          item {
            Text("Recent Activities", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
          }
          if (activityLogs.isEmpty()) {
            item {
              Text("No recent Assistant Official activities yet.", color = EnterpriseColors.TextMuted, fontSize = 12.sp)
            }
          } else {
            items(activityLogs.take(20), key = { it.logId }) { log ->
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = EnterpriseColors.SurfaceCard,
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(modifier = Modifier.padding(10.dp)) {
                  Text(log.summary, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                  Text("${log.actorName} • ${log.action}", color = EnterpriseColors.TextMuted, fontSize = 10.sp)
                }
              }
            }
          }
        }
      }

      AssistantPanelTab.USERS -> {
        val targetUser = remember(searchLivoId, allUsers) {
          val clean = searchLivoId.trim()
          if (clean.isBlank()) null else allUsers.firstOrNull { it.livoId.toString() == clean }
        }
        LazyColumn(
          contentPadding = PaddingValues(12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxSize()
        ) {
          item {
            OutlinedTextField(
              value = searchLivoId,
              onValueChange = { searchLivoId = it.filter { ch -> ch.isDigit() } },
              label = { Text("Search User by MILO ID") },
              leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("assistant_search_livo_input")
            )
          }

          if (targetUser != null) {
            item {
              Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
                border = BorderStroke(0.9.dp, Color(0xFFA855F7)),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                  ) {
                    LivoMediaImage(
                      model = targetUser.avatarUrl,
                      contentDescription = targetUser.nickname,
                      modifier = Modifier.size(48.dp).clip(CircleShape)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                      Text(targetUser.nickname, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                      Text(
                        "ID ${targetUser.livoId} • Role: ${targetUser.role.displayName} • ${if (targetUser.isBanned) "BANNED" else if (targetUser.isOnline) "ONLINE" else "ACTIVE"}",
                        color = EnterpriseColors.TextMuted,
                        fontSize = 11.sp
                      )
                      Text(
                        "Lv.${targetUser.level} • Wealth ${targetUser.wealthScore} • Charm ${targetUser.charmScore}",
                        color = EnterpriseColors.GoldBright,
                        fontSize = 10.5.sp
                      )
                    }
                  }
                  if (perms.canManageUsers && targetUser.role != UserRole.OFFICIAL && !targetUser.isSuperOfficialAdmin()) {
                    Button(
                      onClick = {
                        scope.launch {
                          val res = repository.enterprise.setUserBanStatus(
                            targetUser.livoId,
                            !targetUser.isBanned,
                            "Moderation action by Assistant Official ${currentUser?.nickname.orEmpty()}"
                          )
                          Toast.makeText(context, res.fold({ it }, { it.message ?: "Action blocked" }), Toast.LENGTH_SHORT).show()
                        }
                      },
                      colors = ButtonDefaults.buttonColors(
                        containerColor = if (targetUser.isBanned) EnterpriseColors.Emerald else EnterpriseColors.Crimson,
                        contentColor = Color.White
                      ),
                      modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                    ) {
                      Text(if (targetUser.isBanned) "Unban User" else "Ban User", fontWeight = FontWeight.Bold)
                    }
                  }
                }
              }
            }

            item {
              Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
                border = BorderStroke(0.7.dp, EnterpriseColors.BorderSubtle),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Text("Send Authorized Gift", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                  if (!perms.canSendGifts) {
                    Text("Disabled by Super Official Admin.", color = EnterpriseColors.Crimson, fontSize = 11.sp)
                  } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      items(gifts.filter { it.isAvailable }.take(20), key = { it.id }) { gift ->
                        FilterChip(
                          selected = selectedGiftId == gift.id,
                          onClick = { selectedGiftId = gift.id },
                          label = { Text("${gift.iconEmoji} ${gift.name}", fontSize = 10.5.sp) },
                          modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        )
                      }
                    }
                    Button(
                      onClick = {
                        val g = gifts.firstOrNull { it.id == selectedGiftId } ?: return@Button
                        scope.launch {
                          val res = repository.roleAssets.sendAuthorizedGift(
                            recipientUserId = targetUser.id,
                            giftId = g.id,
                            giftName = g.name,
                            giftEmoji = g.iconEmoji
                          )
                          res.onSuccess { msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                          }.onFailure { err ->
                            Toast.makeText(context, err.message ?: "Gift send blocked", Toast.LENGTH_SHORT).show()
                          }
                        }
                      },
                      enabled = selectedGiftId.isNotBlank(),
                      colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
                      modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                    ) { Text("Send Gift", fontWeight = FontWeight.Bold) }
                  }
                }
              }
            }

            item {
              Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
                border = BorderStroke(0.7.dp, EnterpriseColors.BorderSubtle),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Text("Grant VIP Benefit (Max Lv.$maxVipAllowed)", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                  if (!perms.canSendVip || maxVipAllowed <= 0) {
                    Text("VIP granting is currently disabled by Super Official Admin.", color = EnterpriseColors.Crimson, fontSize = 11.sp)
                  } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      OutlinedTextField(
                        value = vipLevelToSend,
                        onValueChange = { vipLevelToSend = it.filter { ch -> ch.isDigit() } },
                        label = { Text("VIP Level (1-$maxVipAllowed)") },
                        colors = enterpriseTextFieldColors(),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                      )
                      OutlinedTextField(
                        value = vipDaysToSend,
                        onValueChange = { vipDaysToSend = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Days") },
                        colors = enterpriseTextFieldColors(),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                      )
                    }
                    Button(
                      onClick = {
                        val lvl = (vipLevelToSend.toIntOrNull() ?: 1).coerceAtLeast(1)
                        val days = (vipDaysToSend.toIntOrNull() ?: 30).coerceIn(1, 365)
                        if (lvl > maxVipAllowed) {
                          Toast.makeText(context, "Blocked: Your max allowed VIP level is $maxVipAllowed", Toast.LENGTH_LONG).show()
                          return@Button
                        }
                        scope.launch {
                          val res = repository.vip.adminAssignOrExtendVip(
                            targetLivoId = targetUser.livoId,
                            vipLevel = lvl,
                            durationDays = days,
                            reason = "Granted by Assistant Official ${currentUser?.nickname}"
                          )
                          res.onSuccess {
                            repository.roleAssets.logActivity(
                              actor = currentUser ?: return@launch,
                              targetRole = RoleAssetTarget.ASSISTANT_OFFICIAL.key,
                              targetUserId = targetUser.id,
                              action = "GRANT_VIP_BENEFIT",
                              summary = "Granted VIP $lvl (${days}d) to ${targetUser.nickname} (ID ${targetUser.livoId})"
                            )
                            Toast.makeText(context, "Granted VIP $lvl to ${targetUser.nickname}", Toast.LENGTH_SHORT).show()
                          }.onFailure { err ->
                            Toast.makeText(context, err.message ?: "Failed to grant VIP", Toast.LENGTH_SHORT).show()
                          }
                        }
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFA855F7), contentColor = Color.White),
                      modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                    ) { Text("Grant VIP Benefit", fontWeight = FontWeight.Bold) }
                  }
                }
              }
            }
          } else {
            item {
              Text(
                "Enter an exact MILO ID above to inspect user profile, moderate status, send gifts, or grant VIP (capped at Lv.$maxVipAllowed).",
                color = EnterpriseColors.TextMuted,
                fontSize = 11.5.sp
              )
            }
          }
        }
      }

      AssistantPanelTab.PANELS -> {
        LazyColumn(
          contentPadding = PaddingValues(12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxSize()
        ) {
          item {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = EnterpriseColors.SurfaceCard,
              border = BorderStroke(0.8.dp, EnterpriseColors.GoldBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Subordinate Panel Assignment", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(
                  if (isSuperOfficial) "Main Official authority: Full duration control." else "Strict 30-day maximum duration applies. Permanent access requires Main Official Panel.",
                  color = EnterpriseColors.TextMuted,
                  fontSize = 11.sp
                )
                Button(
                  onClick = { showCreateSubPanelDialog = true },
                  colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
                  modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("assistant_assign_panel_btn")
                ) {
                  Icon(Icons.Default.GroupAdd, contentDescription = null)
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Assign Subordinate Panel", fontWeight = FontWeight.Bold)
                }
              }
            }
          }

          item {
            Text("Panels in Scope (${managedPanels.size})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
          }
          if (managedPanels.isEmpty()) {
            item {
              Text("No subordinate panels assigned under your scope yet.", color = EnterpriseColors.TextMuted, fontSize = 12.sp)
            }
          } else {
            items(managedPanels, key = { it.panelId }) { pnl ->
              val canExtend = isSuperOfficial || (
                pnl.expiresAt > 0L && (
                  pnl.status == "EXPIRED" ||
                    pnl.expiresAt + 30L * PanelDurationPolicy.DAY_MILLIS <=
                    System.currentTimeMillis() + PanelDurationPolicy.MAX_RESTRICTED_DAYS.toLong() * PanelDurationPolicy.DAY_MILLIS
                  )
                )
              PanelLifecycleCard(
                panel = pnl,
                canManage = isSuperOfficial || perms.canManageUsers,
                canExtend30d = canExtend,
                onExtend30d = {
                  scope.launch {
                    val res = repository.enterprise.extendPanelExpiry(pnl.panelId, 30)
                    Toast.makeText(context, res.fold({ it }, { it.message ?: "Blocked" }), Toast.LENGTH_SHORT).show()
                  }
                },
                onToggleStatus = {
                  scope.launch {
                    val next = if (pnl.status == "ACTIVE") "SUSPENDED" else "ACTIVE"
                    val res = repository.enterprise.updatePanelStatus(pnl.panelId, next, "Assistant Official action")
                    Toast.makeText(context, res.fold({ it }, { it.message ?: "Blocked" }), Toast.LENGTH_SHORT).show()
                  }
                },
                onEditPerms = {},
                onDelete = {
                  scope.launch {
                    val res = repository.enterprise.deletePanel(pnl.panelId, "Assistant Official removal")
                    Toast.makeText(context, res.fold({ it }, { it.message ?: "Blocked" }), Toast.LENGTH_SHORT).show()
                  }
                }
              )
            }
          }
        }
      }

      AssistantPanelTab.COINS -> SuperAdminCoinManagementView(repository)
      AssistantPanelTab.VIP -> SuperAdminVipControlView(repository)
      AssistantPanelTab.GIFTS -> OfficialGiftAdminView(repository)
      AssistantPanelTab.EFFECTS -> OfficialEffectManagementView(repository)
      AssistantPanelTab.ROOMS -> SuperAdminRoomManagementView(repository)
      AssistantPanelTab.DECORATIONS -> RoleBasedAssetStudioView(
        repository = repository,
        lockedTargetRole = RoleAssetTarget.ASSISTANT_OFFICIAL,
        initialSubTab = 0
      )
      AssistantPanelTab.GAMES -> OfficialGamesAdminView(repository)
      AssistantPanelTab.BANNERS -> LazyColumn(contentPadding = PaddingValues(14.dp), modifier = Modifier.fillMaxSize()) {
        item { BannerManagementSection(repository, isOfficialOwner = isSuperOfficial) }
      }
      AssistantPanelTab.REPORTS -> Column(modifier = Modifier.fillMaxSize()) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
          FilterChip(
            selected = !showReportsAuditLogs,
            onClick = { showReportsAuditLogs = false },
            label = { Text("Reports & Pending (${reports.count { it.status == "PENDING" }})") },
            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
          )
          FilterChip(
            selected = showReportsAuditLogs,
            onClick = { showReportsAuditLogs = true },
            label = { Text("Audit Logs") },
            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
          )
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          if (showReportsAuditLogs) {
            SuperAdminAuditLogsView(repository)
          } else {
            SuperAdminReportsView(repository)
          }
        }
      }
      AssistantPanelTab.HISTORY -> RoleBasedAssetStudioView(
        repository = repository,
        lockedTargetRole = RoleAssetTarget.ASSISTANT_OFFICIAL,
        initialSubTab = 2
      )
    }
  }

  if (showCreateSubPanelDialog) {
    val allowedTypes = remember(isSuperOfficial) {
      if (isSuperOfficial) {
        PanelType.values().filter { it != PanelType.OFFICIAL }
      } else {
        listOf(PanelType.MANAGER, PanelType.SUPER_ADMIN, PanelType.BD, PanelType.BD_LEADER, PanelType.AGENCY, PanelType.HOSTING)
      }
    }
    CreatePanelDialog(
      allowedTypes = allowedTypes,
      parentPermissions = if (isSuperOfficial) EnterprisePermission.ALL else EnterprisePermission.fromCsv(resolvedAssistantPanel?.permissionsCsv.orEmpty()).ifEmpty {
        EnterprisePermission.defaultCeilingFor(PanelType.ASSISTANT_OFFICIAL)
      },
      departments = departments,
      simplifiedMode = !isSuperOfficial,
      isOfficialOwner = isSuperOfficial,
      onDismiss = { showCreateSubPanelDialog = false },
      onSubmit = { livoId, pt, days, chosenPerms, deptId, maxAcct, coinLim, note ->
        scope.launch {
          val res = repository.enterprise.createOrAssignPanel(livoId, pt, days, chosenPerms, deptId, maxAcct, coinLim, note)
          res.onSuccess {
            showCreateSubPanelDialog = false
            Toast.makeText(context, "Assigned ${it.panelType} (${PanelDurationPolicy.formatDurationLabel(days)})", Toast.LENGTH_SHORT).show()
          }.onFailure { err ->
            Toast.makeText(context, err.message ?: "Assignment blocked", Toast.LENGTH_LONG).show()
          }
        }
      }
    )
  }
}

private data class AssistantDashboardKpis(
  val totalUsers: Int,
  val activeUsers: Int,
  val onlineUsers: Int,
  val totalRooms: Int,
  val activeRooms: Int,
  val totalAgencies: Int,
  val totalHosts: Int,
  val totalAdmins: Int,
  val totalManagers: Int,
  val totalCoinResellers: Int,
  val totalSuperCoinResellers: Int,
  val pendingRequests: Int,
  val openReports: Int
)

@Composable
private fun AssistantKpiCard(
  label: String,
  value: String,
  accent: Color,
  modifier: Modifier = Modifier
) {
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
    border = BorderStroke(0.8.dp, accent.copy(alpha = 0.45f)),
    modifier = modifier
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(value, color = accent, fontWeight = FontWeight.Black, fontSize = 18.sp)
      Text(label, color = EnterpriseColors.TextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}
