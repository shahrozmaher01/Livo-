package com.example.ui.screens.enterprise

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.screens.admin.ResellerDirectoryManageDialog
import kotlinx.coroutines.launch

/**
 * LEVEL 1: Official Panel Master Dashboard (18 Metrics + Reseller Management + Panel Provisioner + Departments)
 */
@Composable
fun OwnerMasterDashboardView(
  repository: LivoRepository,
  metrics: OwnerDashboardMetrics,
  panels: List<EnterprisePanelEntity>,
  resellers: List<ResellerProfileEntity>,
  departments: List<DepartmentEntity>,
  onOpenSettingsSubTab: (Int) -> Unit = {},
  onOpenModule: (OfficialControlModule) -> Unit = {},
  onRefreshMetrics: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var showCreatePanelDialog by remember { mutableStateOf(false) }
  var preselectedCreatePanelType by remember { mutableStateOf<PanelType?>(null) }
  var showSendInviteDialog by remember { mutableStateOf(false) }
  var preselectedInviteType by remember { mutableStateOf(PanelType.MANAGER) }
  var showCreateDeptDialog by remember { mutableStateOf(false) }
  var showManageCoinResellers by remember { mutableStateOf(false) }
  var showManageSuperResellers by remember { mutableStateOf(false) }
  var editingPanel by remember { mutableStateOf<EnterprisePanelEntity?>(null) }
  var filterRole by remember { mutableStateOf("ALL") }
  val allInvitations by repository.enterprise.observeAllInvitations().collectAsState(initial = emptyList())

  LazyColumn(
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    // 20-Module Super Official Control Center Grid
    item {
      Text(
        text = "Super Official Control Center (23 Modules)",
        color = EnterpriseColors.GoldBright,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp
      )
      Spacer(modifier = Modifier.height(6.dp))
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OfficialControlModule.values().toList().chunked(2).forEach { pair ->
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            pair.forEach { mod ->
              Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
                border = BorderStroke(0.8.dp, EnterpriseColors.GoldBorder),
                modifier = Modifier
                  .weight(1f)
                  .heightIn(min = 56.dp)
                  .clickable { onOpenModule(mod) }
                  .testTag("official_module_${mod.number}")
              ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                  Text(
                    text = "${mod.number}. ${mod.title}",
                    color = EnterpriseColors.GoldBright,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp,
                    maxLines = 1
                  )
                  Text(
                    text = mod.subtitle,
                    color = EnterpriseColors.TextMuted,
                    fontSize = 9.5.sp,
                    maxLines = 1
                  )
                }
              }
            }
            if (pair.size == 1) {
              Spacer(modifier = Modifier.weight(1f))
            }
          }
        }
      }
    }

    // Quick Action Row
    item {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        Button(
          onClick = {
            preselectedCreatePanelType = null
            showCreatePanelDialog = true
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("owner_create_panel_button")
        ) {
          Icon(Icons.Default.AddModerator, contentDescription = "Create Panel", modifier = Modifier.size(17.dp))
          Spacer(modifier = Modifier.width(5.dp))
          Text("Create / Assign Panel", fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
        }
        OutlinedButton(
          onClick = { showCreateDeptDialog = true },
          border = BorderStroke(1.dp, EnterpriseColors.GoldBorder),
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("owner_create_department_button")
        ) {
          Icon(Icons.Default.Apartment, contentDescription = "Add Department", tint = EnterpriseColors.GoldBright, modifier = Modifier.size(17.dp))
          Spacer(modifier = Modifier.width(5.dp))
          Text("Add Department", color = EnterpriseColors.GoldBright, fontSize = 11.5.sp)
        }
      }
    }

    // Official Quick Controls: VIP 1-7, CP 1-10, Home Banners
    item {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        OutlinedButton(
          onClick = { onOpenSettingsSubTab(7) },
          border = BorderStroke(0.9.dp, EnterpriseColors.GoldBorder),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
          modifier = Modifier.weight(1f).testTag("official_quick_vip_admin_btn")
        ) {
          Text("👑 VIP Admin", color = EnterpriseColors.GoldBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        OutlinedButton(
          onClick = { onOpenSettingsSubTab(8) },
          border = BorderStroke(0.9.dp, EnterpriseColors.Sky.copy(alpha = 0.6f)),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
          modifier = Modifier.weight(1f).testTag("official_quick_cp_admin_btn")
        ) {
          Text("⭐ CP Config", color = EnterpriseColors.Sky, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        OutlinedButton(
          onClick = { onOpenSettingsSubTab(10) },
          border = BorderStroke(0.9.dp, EnterpriseColors.Violet.copy(alpha = 0.6f)),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
          modifier = Modifier.weight(1f).testTag("official_quick_banners_btn")
        ) {
          Text("🖼️ Banners", color = EnterpriseColors.Violet, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        OutlinedButton(
          onClick = { onOpenSettingsSubTab(3) },
          border = BorderStroke(0.9.dp, EnterpriseColors.GoldBorder),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
          modifier = Modifier.weight(1f).testTag("official_quick_gifts_admin_btn")
        ) {
          Text("🎁 Gifts", color = EnterpriseColors.GoldBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        OutlinedButton(
          onClick = { onOpenSettingsSubTab(11) },
          border = BorderStroke(0.9.dp, EnterpriseColors.Emerald.copy(alpha = 0.6f)),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
          modifier = Modifier.weight(1f).testTag("official_quick_games_admin_btn")
        ) {
          Text("🎮 Games", color = EnterpriseColors.Emerald, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        OutlinedButton(
          onClick = { onOpenSettingsSubTab(12) },
          border = BorderStroke(0.9.dp, EnterpriseColors.Sky.copy(alpha = 0.6f)),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
          modifier = Modifier.weight(1f).testTag("official_quick_stories_admin_btn")
        ) {
          Text("🎬 Stories", color = EnterpriseColors.Sky, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
      OutlinedButton(
        onClick = { onOpenSettingsSubTab(19) },
        border = BorderStroke(0.9.dp, EnterpriseColors.Crimson.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("official_quick_livo_mod_btn")
      ) {
        Icon(Icons.Default.Gavel, contentDescription = "MILO Moderation", tint = EnterpriseColors.Crimson, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("MILO Reels Moderation & Audit Logs", color = EnterpriseColors.TextMain, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
      }
    }

    // Panel Invitation Sender & Tracker
    item {
      Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(1.dp, EnterpriseColors.GoldBorder),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
          ) {
            Text("Send Panel Invitation", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text("${allInvitations.count { it.status == "PENDING" }} Pending", color = EnterpriseColors.Sky, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
          }
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val inviteShortcuts = listOf(
              PanelType.ASSISTANT_OFFICIAL to "SEND ASSISTANT OFFICIAL",
              PanelType.MANAGER to "SEND MANAGER PANEL",
              PanelType.SUPER_ADMIN to "SEND SUPER ADMIN",
              PanelType.BD to "SEND BD",
              PanelType.AGENCY to "SEND AGENCY",
              PanelType.COIN_RESELLER to "SEND COIN RESELLER PANEL"
            )
            items(inviteShortcuts) { (pt, btnLabel) ->
              Button(
                onClick = {
                  preselectedInviteType = pt
                  showSendInviteDialog = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.heightIn(min = 48.dp).testTag("invite_shortcut_${pt.name.lowercase()}")
              ) {
                Text(btnLabel, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
              }
            }
          }
          if (allInvitations.isNotEmpty()) {
            HorizontalDivider(color = EnterpriseColors.BorderSubtle)
            Text("Recent Panel Invitations (${allInvitations.size})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            allInvitations.take(6).forEach { inv ->
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF0A1022),
                border = BorderStroke(0.7.dp, EnterpriseColors.BorderSubtle),
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                  modifier = Modifier.padding(10.dp)
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text("${inv.targetName} (MILO ${inv.targetLivoId}) • ${inv.panelType}", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    val extra = if (inv.agencyCode.isNotBlank()) " • Code ${inv.agencyCode}" else ""
                    Text("${inv.invitationId} • ${inv.status}$extra", color = EnterpriseColors.TextMuted, fontSize = 10.5.sp)
                  }
                  if (inv.status == "PENDING") {
                    OutlinedButton(
                      onClick = {
                        scope.launch {
                          val res = repository.enterprise.cancelPanelInvitation(inv.invitationId)
                          Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                        }
                      },
                      border = BorderStroke(0.8.dp, EnterpriseColors.Crimson),
                      contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                      modifier = Modifier.heightIn(min = 48.dp).testTag("cancel_invite_${inv.invitationId}")
                    ) { Text("Cancel", color = EnterpriseColors.Crimson, fontSize = 10.5.sp) }
                  } else {
                    EnterpriseStatusPill(
                      inv.status,
                      if (inv.status == "ACCEPTED") EnterpriseColors.Emerald else EnterpriseColors.TextMuted
                    )
                  }
                }
              }
            }
          }
        }
      }
    }

    // Dedicated Reseller Management Hub (Strict Coin Reseller vs Super Coin Reseller separation)
    item {
      Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(1.dp, EnterpriseColors.GoldBorder),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
          ) {
            Text("Reseller Management Hub", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(
              text = "Resellers: ${resellers.count { !it.isSuperReseller }} • Super: ${resellers.count { it.isSuperReseller }}",
              color = EnterpriseColors.Sky,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
              onClick = {
                preselectedCreatePanelType = PanelType.COIN_RESELLER
                showCreatePanelDialog = true
              },
              colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Sky, contentColor = Color.Black),
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
              modifier = Modifier.weight(1f).testTag("official_send_coin_reseller_btn")
            ) {
              Text("Send Coin Reseller", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Button(
              onClick = {
                preselectedCreatePanelType = PanelType.SUPER_COIN_RESELLER
                showCreatePanelDialog = true
              },
              colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
              modifier = Modifier.weight(1f).testTag("official_send_super_reseller_btn")
            ) {
              Text("Send Super Reseller", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
              onClick = { showManageCoinResellers = true },
              border = BorderStroke(0.9.dp, EnterpriseColors.Sky),
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
              modifier = Modifier.weight(1f).testTag("official_manage_coin_resellers_btn")
            ) {
              Text("Manage Coin Resellers", color = EnterpriseColors.Sky, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
              onClick = { showManageSuperResellers = true },
              border = BorderStroke(0.9.dp, EnterpriseColors.GoldBorder),
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
              modifier = Modifier.weight(1f).testTag("official_manage_super_resellers_btn")
            ) {
              Text("Manage Super Resellers", color = EnterpriseColors.GoldBright, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
          }
        }
      }
    }

    // 18 Live Platform Metrics Grid (paired 2 per row)
    item {
      Text("Real-Time Platform Metrics (18 KPIs)", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
      Spacer(modifier = Modifier.height(8.dp))
      val kpis = listOf(
        Triple("Total Users", "${metrics.totalUsers}", EnterpriseColors.Sky),
        Triple("Online Users", "${metrics.onlineUsers}", EnterpriseColors.Emerald),
        Triple("Active Panels", "${metrics.activePanelsCount}", EnterpriseColors.GoldPrimary),
        Triple("Active Rooms", "${metrics.activeRoomsCount}", EnterpriseColors.Emerald),
        Triple("Total BDs", "${metrics.totalBds}", EnterpriseColors.Violet),
        Triple("Total Agencies", "${metrics.totalAgencies}", EnterpriseColors.Sky),
        Triple("Total Hosts", "${metrics.totalHosts}", EnterpriseColors.GoldBright),
        Triple("Coin Resellers", "${metrics.totalCoinResellers}", EnterpriseColors.GoldPrimary),
        Triple("Super Resellers", "${metrics.totalSuperResellers}", EnterpriseColors.GoldBright),
        Triple("User Coins Total", formatCompactNumber(metrics.totalUserCoins), EnterpriseColors.GoldPrimary),
        Triple("Reseller Inventory", formatCompactNumber(metrics.totalResellerInventory), EnterpriseColors.Sky),
        Triple("User Diamonds", formatCompactNumber(metrics.totalUserDiamonds), EnterpriseColors.Violet),
        Triple("Gift Volume Coins", formatCompactNumber(metrics.totalGiftVolumeCoins), EnterpriseColors.Emerald),
        Triple("Platform Revenue", formatCompactNumber(metrics.totalPlatformRevenue), EnterpriseColors.GoldBright),
        Triple("Pending Requests", "${metrics.pendingRequestsCount}", EnterpriseColors.Crimson),
        Triple("Pending Comm.", formatCompactNumber(metrics.pendingCommissions), EnterpriseColors.GoldPrimary),
        Triple("Expiring Soon (<72h)", "${metrics.expiringPanelsSoonCount}", EnterpriseColors.Crimson),
        Triple("Unread Alerts", "${metrics.unreadNotificationsCount}", EnterpriseColors.Sky)
      )
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        kpis.chunked(2).forEach { pair ->
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            EnterpriseMetricCard(pair[0].first, pair[0].second, pair[0].third, Modifier.weight(1f))
            EnterpriseMetricCard(pair[1].first, pair[1].second, pair[1].third, Modifier.weight(1f))
          }
        }
      }
    }

    // Departments Overview
    if (departments.isNotEmpty()) {
      item {
        Text("Departments (${departments.size})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(departments) { dept ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = EnterpriseColors.SurfaceCard,
              border = BorderStroke(0.8.dp, EnterpriseColors.BorderSubtle)
            ) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text("${dept.name} (${dept.code})", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("ID: ${dept.id} • ${dept.status}", color = EnterpriseColors.TextMuted, fontSize = 10.sp)
              }
            }
          }
        }
      }
    }

    // 12-Level Panel Registry & Lifecycle Controls
    item {
      Text("All Hierarchy Panels (${panels.size})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
      Spacer(modifier = Modifier.height(6.dp))
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
          FilterChip(
            selected = filterRole == "ALL",
            onClick = { filterRole = "ALL" },
            label = { Text("All (${panels.size})", fontSize = 11.sp) }
          )
        }
        items(PanelType.values()) { pt ->
          val cnt = panels.count { it.panelType == pt.name }
          FilterChip(
            selected = filterRole == pt.name,
            onClick = { filterRole = pt.name },
            label = { Text("L${pt.hierarchyLevel} ${pt.name.take(8)} ($cnt)", fontSize = 10.sp) }
          )
        }
      }
    }

    val displayedPanels = panels.filter { filterRole == "ALL" || it.panelType == filterRole }
    if (displayedPanels.isEmpty()) {
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
          modifier = Modifier.fillMaxWidth()
        ) {
          Text("No panels created for this tier yet.", color = EnterpriseColors.TextMuted, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
        }
      }
    } else {
      items(displayedPanels, key = { it.panelId }) { pnl ->
        PanelLifecycleCard(
          panel = pnl,
          canManage = pnl.panelType != PanelType.OFFICIAL.name,
          onExtend30d = {
            scope.launch {
              val res = repository.enterprise.extendPanelExpiry(pnl.panelId, 30)
              Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              onRefreshMetrics()
            }
          },
          onToggleStatus = {
            scope.launch {
              val next = if (pnl.status == "ACTIVE") "SUSPENDED" else "ACTIVE"
              val res = repository.enterprise.updatePanelStatus(pnl.panelId, next, "Owner lifecycle action")
              Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              onRefreshMetrics()
            }
          },
          onEditPerms = { editingPanel = pnl },
          onDelete = {
            scope.launch {
              val res = repository.enterprise.deletePanel(pnl.panelId, "Owner panel removal")
              Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              onRefreshMetrics()
            }
          }
        )
      }
    }
  }

  if (showCreatePanelDialog) {
    CreatePanelDialog(
      allowedTypes = PanelType.values().filter { it != PanelType.OFFICIAL },
      parentPermissions = EnterprisePermission.ALL,
      departments = departments,
      initialSelectedType = preselectedCreatePanelType,
      isOfficialOwner = true,
      onDismiss = {
        showCreatePanelDialog = false
        preselectedCreatePanelType = null
      },
      onSubmit = { livoId, panelType, days, perms, deptId, maxAcct, coinLim, note ->
        scope.launch {
          val res = repository.enterprise.createOrAssignPanel(
            targetLivoId = livoId,
            panelType = panelType,
            durationDays = days,
            requestedPermissions = perms,
            departmentId = deptId,
            maxAccountLimit = maxAcct,
            coinInventoryLimit = coinLim,
            notes = note
          )
          res.onSuccess {
            showCreatePanelDialog = false
            preselectedCreatePanelType = null
            Toast.makeText(context, "Created ${it.panelType} (${it.panelId})", Toast.LENGTH_SHORT).show()
            onRefreshMetrics()
          }.onFailure {
            Toast.makeText(context, it.message ?: "Failed to create panel", Toast.LENGTH_LONG).show()
          }
        }
      }
    )
  }

  if (showSendInviteDialog) {
    SendPanelInvitationDialog(
      allowedTypes = PanelType.values().filter { it != PanelType.OFFICIAL },
      parentPermissions = EnterprisePermission.ALL,
      initialSelectedType = preselectedInviteType,
      isOfficialOwner = true,
      onDismiss = { showSendInviteDialog = false },
      onSend = { targetLivo, pt, perms, days, coinLim, agencyName, regionCode, note ->
        scope.launch {
          val res = repository.enterprise.sendPanelInvitation(
            targetLivoId = targetLivo,
            panelType = pt,
            requestedPermissions = perms,
            durationDays = days,
            coinAllocationLimit = coinLim,
            agencyName = agencyName,
            regionCountryCode = regionCode,
            note = note
          )
          res.onSuccess {
            showSendInviteDialog = false
            Toast.makeText(context, "Invitation ${it.invitationId} sent to ${it.targetName}", Toast.LENGTH_LONG).show()
          }.onFailure { err ->
            Toast.makeText(context, err.message ?: "Failed to send invitation", Toast.LENGTH_LONG).show()
          }
        }
      }
    )
  }

  if (showManageCoinResellers) {
    ResellerDirectoryManageDialog(
      isSuperResellerTier = false,
      resellers = resellers,
      panels = panels,
      repository = repository,
      onDismiss = { showManageCoinResellers = false },
      onMutated = onRefreshMetrics
    )
  }

  if (showManageSuperResellers) {
    ResellerDirectoryManageDialog(
      isSuperResellerTier = true,
      resellers = resellers,
      panels = panels,
      repository = repository,
      onDismiss = { showManageSuperResellers = false },
      onMutated = onRefreshMetrics
    )
  }

  if (showCreateDeptDialog) {
    var dName by remember { mutableStateOf("") }
    var dCode by remember { mutableStateOf("") }
    var dMgrId by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showCreateDeptDialog = false },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Create Department", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = dName, onValueChange = { dName = it }, label = { Text("Department Name") }, colors = enterpriseTextFieldColors())
          OutlinedTextField(value = dCode, onValueChange = { dCode = it }, label = { Text("Department Code (e.g. MENA)") }, colors = enterpriseTextFieldColors())
          OutlinedTextField(value = dMgrId, onValueChange = { dMgrId = it }, label = { Text("Manager MILO ID (Optional)") }, colors = enterpriseTextFieldColors())
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (dName.isNotBlank() && dCode.isNotBlank()) {
              scope.launch {
                val res = repository.enterprise.createDepartment(dName, dCode, dMgrId.toLongOrNull())
                Toast.makeText(context, res.fold({ "Created ${it.name}" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                showCreateDeptDialog = false
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black)
        ) { Text("Create") }
      },
      dismissButton = {
        TextButton(onClick = { showCreateDeptDialog = false }) { Text("Cancel", color = EnterpriseColors.TextMuted) }
      }
    )
  }

  if (editingPanel != null) {
    val pnl = editingPanel!!
    var selectedPerms by remember(pnl) { mutableStateOf(EnterprisePermission.fromCsv(pnl.permissionsCsv)) }
    var maxAcctText by remember(pnl) { mutableStateOf(pnl.maxAccountLimit.toString()) }
    var coinLimitText by remember(pnl) { mutableStateOf(pnl.coinInventoryLimit.toString()) }

    AlertDialog(
      onDismissRequest = { editingPanel = null },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Edit RBAC & Limits: ${pnl.userName}", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
      text = {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 360.dp)) {
          item {
            OutlinedTextField(value = maxAcctText, onValueChange = { maxAcctText = it }, label = { Text("Max Subordinate Accounts (0=Unlimited)") }, colors = enterpriseTextFieldColors())
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(value = coinLimitText, onValueChange = { coinLimitText = it }, label = { Text("Coin Inventory Limit (0=Unlimited)") }, colors = enterpriseTextFieldColors())
          }
          items(EnterprisePermission.values()) { perm ->
            val checked = selectedPerms.contains(perm)
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .fillMaxWidth()
                .clickable { selectedPerms = if (checked) selectedPerms - perm else selectedPerms + perm }
            ) {
              Checkbox(checked = checked, onCheckedChange = { selectedPerms = if (it) selectedPerms + perm else selectedPerms - perm })
              Text("${perm.displayName} — ${perm.description}", color = EnterpriseColors.TextMain, fontSize = 11.5.sp)
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            scope.launch {
              val res = repository.enterprise.updatePanelPermissionsAndLimits(
                panelId = pnl.panelId,
                newPermissions = selectedPerms,
                maxAccountLimit = maxAcctText.toIntOrNull() ?: 0,
                coinInventoryLimit = coinLimitText.toLongOrNull() ?: 0L
              )
              Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              editingPanel = null
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black)
        ) { Text("Save") }
      },
      dismissButton = {
        TextButton(onClick = { editingPanel = null }) { Text("Cancel", color = EnterpriseColors.TextMuted) }
      }
    )
  }
}

/**
 * Shared Panel Card with Expiry, Parent, Department & Lifecycle Actions
 */
@Composable
fun PanelLifecycleCard(
  panel: EnterprisePanelEntity,
  canManage: Boolean,
  canExtend30d: Boolean = true,
  onExtend30d: () -> Unit,
  onToggleStatus: () -> Unit,
  onEditPerms: () -> Unit,
  onDelete: () -> Unit
) {
  val statusColor = when (panel.status) {
    "ACTIVE" -> EnterpriseColors.Emerald
    "SUSPENDED" -> EnterpriseColors.GoldPrimary
    else -> EnterpriseColors.Crimson
  }
  Card(
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
    border = BorderStroke(0.8.dp, if (panel.status == "EXPIRED") EnterpriseColors.Crimson.copy(alpha = 0.6f) else EnterpriseColors.BorderSubtle),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("L${panel.hierarchyLevel} • ${panel.panelType}", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
          Text("${panel.userName} (MILO ${panel.userLivoId})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }
        EnterpriseStatusPill(panel.status, statusColor)
      }
      Text("Panel ID: ${panel.panelId} • Account ID: ${panel.accountId}", color = EnterpriseColors.TextMuted, fontSize = 10.5.sp)
      Text("Dept: ${panel.departmentId} • Parent: ${panel.parentPanelId ?: "ROOT"} • Expiry: ${formatEnterpriseDate(panel.expiresAt)}", color = EnterpriseColors.TextMuted, fontSize = 10.5.sp)
      Text("Permissions (${EnterprisePermission.fromCsv(panel.permissionsCsv).size}): ${panel.permissionsCsv}", color = EnterpriseColors.Sky, fontSize = 10.sp)

      if (canManage) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
          if (canExtend30d) {
            OutlinedButton(onClick = onExtend30d, modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp), contentPadding = PaddingValues(4.dp)) {
              Text("+30d", fontSize = 10.sp, color = EnterpriseColors.Sky)
            }
          }
          OutlinedButton(onClick = onEditPerms, modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp), contentPadding = PaddingValues(4.dp)) {
            Text("Perms", fontSize = 10.sp, color = EnterpriseColors.GoldBright)
          }
          Button(
            onClick = onToggleStatus,
            colors = ButtonDefaults.buttonColors(
              containerColor = if (panel.status == "ACTIVE") EnterpriseColors.GoldPrimary else EnterpriseColors.Emerald,
              contentColor = Color.Black
            ),
            contentPadding = PaddingValues(4.dp),
            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
          ) {
            Text(if (panel.status == "ACTIVE") "Suspend" else "Restore", fontSize = 10.sp, fontWeight = FontWeight.Bold)
          }
          Button(
            onClick = onDelete,
            colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Crimson),
            contentPadding = PaddingValues(4.dp),
            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
          ) {
            Text("Delete", fontSize = 10.sp, color = Color.White)
          }
        }
      }
    }
  }
}

@Composable
internal fun CreatePanelFormContent(
  allowedTypes: List<PanelType>,
  parentPermissions: Set<EnterprisePermission>,
  departments: List<DepartmentEntity>,
  simplifiedMode: Boolean,
  isOfficialOwner: Boolean = !simplifiedMode,
  livoIdText: String,
  onLivoIdChange: (String) -> Unit,
  selectedType: PanelType,
  onSelectedTypeChange: (PanelType) -> Unit,
  durationDays: Int,
  onDurationDaysChange: (Int) -> Unit,
  customDaysText: String,
  onCustomDaysChange: (String) -> Unit,
  deptId: String,
  onDeptIdChange: (String) -> Unit,
  maxAcctText: String,
  onMaxAcctChange: (String) -> Unit,
  coinLimitText: String,
  onCoinLimitChange: (String) -> Unit,
  chosenPerms: Set<EnterprisePermission>,
  onChosenPermsChange: (Set<EnterprisePermission>) -> Unit,
  notes: String,
  onNotesChange: (String) -> Unit
) {
  val durationOptions = remember(isOfficialOwner) {
    PanelDurationPolicy.allowedDurationOptions(isOfficialOwner)
  }
  val effectiveDays = if (isOfficialOwner) {
    customDaysText.toIntOrNull()?.takeIf { it > 0 } ?: durationDays
  } else {
    durationDays.coerceIn(1, PanelDurationPolicy.MAX_RESTRICTED_DAYS)
  }
  val nowMillis = remember { System.currentTimeMillis() }
  val startDateText = remember(nowMillis) { PanelDurationPolicy.formatDate(nowMillis) }
  val expiryDateText = remember(nowMillis, effectiveDays) {
    PanelDurationPolicy.formatDate(PanelDurationPolicy.computeExpiryMillis(nowMillis, effectiveDays))
  }

  Column(
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(max = 440.dp)
      .verticalScroll(rememberScrollState())
  ) {
    OutlinedTextField(
      value = livoIdText,
      onValueChange = { onLivoIdChange(it.filter { ch -> ch.isDigit() }) },
      label = { Text("Target Registered User MILO ID") },
      colors = enterpriseTextFieldColors(),
      modifier = Modifier.fillMaxWidth().testTag("panel_target_livo_id_input")
    )
    Text("Select Panel", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
    ) {
      allowedTypes.forEach { pt ->
        FilterChip(
          selected = selectedType == pt,
          onClick = { onSelectedTypeChange(pt) },
          label = { Text("L${pt.hierarchyLevel} ${pt.displayName}", fontSize = 10.5.sp) },
          modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("create_panel_role_${pt.name}")
        )
      }
    }
    Text(
      text = if (isOfficialOwner) "Validity Duration" else "Validity Duration (Max 30 Days)",
      color = EnterpriseColors.GoldBright,
      fontWeight = FontWeight.Bold,
      fontSize = 12.sp
    )
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
    ) {
      durationOptions.forEach { (d, lbl) ->
        FilterChip(
          selected = durationDays == d && (!isOfficialOwner || customDaysText.isBlank()),
          onClick = {
            onDurationDaysChange(d)
            onCustomDaysChange("")
          },
          label = { Text(lbl, fontSize = 10.5.sp) },
          modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("create_panel_duration_$d")
        )
      }
    }
    if (isOfficialOwner && !simplifiedMode) {
      OutlinedTextField(
        value = customDaysText,
        onValueChange = { onCustomDaysChange(it.filter { ch -> ch.isDigit() }) },
        label = { Text("Or Custom Days") },
        colors = enterpriseTextFieldColors(),
        modifier = Modifier.fillMaxWidth()
      )
    }
    Surface(
      shape = RoundedCornerShape(10.dp),
      color = EnterpriseColors.BgDark,
      border = BorderStroke(0.7.dp, EnterpriseColors.GoldBorder),
      modifier = Modifier.fillMaxWidth().testTag("panel_assignment_summary_card")
    ) {
      Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text("Assignment Summary", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 11.sp)
        Text("User ID: ${livoIdText.ifBlank { "Enter LIVO ID" }}", color = EnterpriseColors.TextMain, fontSize = 11.sp)
        Text("Panel: ${selectedType.displayName}", color = EnterpriseColors.TextMain, fontSize = 11.sp)
        Text("Duration: ${PanelDurationPolicy.formatDurationLabel(effectiveDays)}", color = EnterpriseColors.Sky, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Text("Start Date: $startDateText", color = EnterpriseColors.TextMuted, fontSize = 10.5.sp)
        Text("Expiration Date: $expiryDateText", color = EnterpriseColors.Emerald, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
      }
    }
    val selectedCountryCode = remember(deptId) {
      if (deptId.startsWith("COUNTRY:", ignoreCase = true)) deptId.substringAfter(":").trim().uppercase() else ""
    }
    var countryDropdownExpanded by remember { mutableStateOf(false) }
    var countryFilterQuery by remember { mutableStateOf("") }
    if (isOfficialOwner) {
      Text("Assigned Country Scope (for Manager / Assistant / Super Admin / BD)", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
      Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
          onClick = { countryDropdownExpanded = true },
          border = BorderStroke(1.dp, EnterpriseColors.GoldBorder),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("panel_country_scope_button")
        ) {
          val label = if (selectedCountryCode.isBlank()) {
            "🌍 Global / All Countries (Default)"
          } else {
            val c = com.example.data.model.RegionCountryCatalog.findCountry(selectedCountryCode)
            if (c != null) "${c.flag} ${c.name} (${c.code})" else "Country: $selectedCountryCode"
          }
          Text(label, color = EnterpriseColors.TextMain, fontSize = 12.sp)
        }
        DropdownMenu(
          expanded = countryDropdownExpanded,
          onDismissRequest = { countryDropdownExpanded = false },
          modifier = Modifier.heightIn(max = 300.dp).background(EnterpriseColors.SurfaceCard)
        ) {
          OutlinedTextField(
            value = countryFilterQuery,
            onValueChange = { countryFilterQuery = it },
            placeholder = { Text("Search country...", fontSize = 11.sp) },
            singleLine = true,
            colors = enterpriseTextFieldColors(),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
          )
          DropdownMenuItem(
            text = { Text("🌍 Global / All Countries", color = EnterpriseColors.GoldBright, fontSize = 12.sp) },
            onClick = {
              onDeptIdChange("GLOBAL")
              countryFilterQuery = ""
              countryDropdownExpanded = false
            }
          )
          val filteredCountries = com.example.data.model.RegionCountryCatalog.searchCountries(countryFilterQuery)
          filteredCountries.forEach { c ->
            DropdownMenuItem(
              text = { Text("${c.flag} ${c.name} (${c.code})", color = EnterpriseColors.TextMain, fontSize = 12.sp) },
              onClick = {
                onDeptIdChange("COUNTRY:${c.code}")
                countryFilterQuery = ""
                countryDropdownExpanded = false
              }
            )
          }
        }
      }
    } else if (selectedCountryCode.isNotBlank()) {
      val c = com.example.data.model.RegionCountryCatalog.findCountry(selectedCountryCode)
      Text(
        text = "Country Scope Locked: ${c?.flag.orEmpty()} ${c?.name ?: selectedCountryCode}",
        color = EnterpriseColors.Sky,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.5.sp
      )
    }
    OutlinedTextField(
      value = deptId,
      onValueChange = onDeptIdChange,
      label = { Text("Department / Scope (GLOBAL or COUNTRY:PK)") },
      colors = enterpriseTextFieldColors(),
      modifier = Modifier.fillMaxWidth()
    )
    if (departments.isNotEmpty()) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
      ) {
        departments.forEach { d ->
          AssistChip(onClick = { onDeptIdChange(d.id) }, label = { Text(d.code, fontSize = 10.sp) })
        }
      }
    }
    if (!simplifiedMode) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
          value = maxAcctText,
          onValueChange = { onMaxAcctChange(it.filter { c -> c.isDigit() }) },
          label = { Text("Max Sub-Accts") },
          colors = enterpriseTextFieldColors(),
          modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
          value = coinLimitText,
          onValueChange = { onCoinLimitChange(it.filter { c -> c.isDigit() }) },
          label = { Text("Coin Inv Limit") },
          colors = enterpriseTextFieldColors(),
          modifier = Modifier.weight(1f)
        )
      }
      Text("RBAC Permissions (Capped by Parent Authority)", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 12.sp)
      parentPermissions.forEach { perm ->
        val checked = chosenPerms.contains(perm)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onChosenPermsChange(if (checked) chosenPerms - perm else chosenPerms + perm) }
        ) {
          Checkbox(checked = checked, onCheckedChange = { onChosenPermsChange(if (it) chosenPerms + perm else chosenPerms - perm) })
          Text(perm.displayName, color = EnterpriseColors.TextMain, fontSize = 11.5.sp)
        }
      }
    }
    OutlinedTextField(
      value = notes,
      onValueChange = onNotesChange,
      label = { Text("Internal Assignment Notes") },
      colors = enterpriseTextFieldColors(),
      modifier = Modifier.fillMaxWidth()
    )
  }
}

@Composable
fun CreatePanelDialog(
  allowedTypes: List<PanelType>,
  parentPermissions: Set<EnterprisePermission>,
  departments: List<DepartmentEntity>,
  initialSelectedType: PanelType? = null,
  simplifiedMode: Boolean = false,
  isOfficialOwner: Boolean = !simplifiedMode,
  onDismiss: () -> Unit,
  onSubmit: (Long, PanelType, Int, Set<EnterprisePermission>, String, Int, Long, String) -> Unit
) {
  var livoIdText by remember { mutableStateOf("") }
  var selectedType by remember(initialSelectedType, allowedTypes) {
    mutableStateOf(
      initialSelectedType?.takeIf { allowedTypes.contains(it) }
        ?: allowedTypes.firstOrNull()
        ?: PanelType.BD
    )
  }
  var durationDays by remember { mutableStateOf(30) }
  var customDaysText by remember { mutableStateOf("") }
  var deptId by remember { mutableStateOf("GLOBAL") }
  var maxAcctText by remember { mutableStateOf("0") }
  var coinLimitText by remember { mutableStateOf("0") }
  var notes by remember { mutableStateOf("") }
  var chosenPerms by remember(selectedType) {
    mutableStateOf(EnterprisePermission.defaultCeilingFor(selectedType).intersect(parentPermissions))
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = EnterpriseColors.SurfaceCard,
    title = { Text("Assign Panel", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
    text = {
      CreatePanelFormContent(
        allowedTypes = allowedTypes,
        parentPermissions = parentPermissions,
        departments = departments,
        simplifiedMode = simplifiedMode,
        isOfficialOwner = isOfficialOwner,
        livoIdText = livoIdText,
        onLivoIdChange = { livoIdText = it },
        selectedType = selectedType,
        onSelectedTypeChange = { selectedType = it },
        durationDays = durationDays,
        onDurationDaysChange = { durationDays = it },
        customDaysText = customDaysText,
        onCustomDaysChange = { customDaysText = it },
        deptId = deptId,
        onDeptIdChange = { deptId = it },
        maxAcctText = maxAcctText,
        onMaxAcctChange = { maxAcctText = it },
        coinLimitText = coinLimitText,
        onCoinLimitChange = { coinLimitText = it },
        chosenPerms = chosenPerms,
        onChosenPermsChange = { chosenPerms = it },
        notes = notes,
        onNotesChange = { notes = it }
      )
    },
    confirmButton = {
      Button(
        onClick = {
          val idLong = livoIdText.toLongOrNull() ?: return@Button
          val effDays = if (!isOfficialOwner) {
            durationDays.coerceIn(1, PanelDurationPolicy.MAX_RESTRICTED_DAYS)
          } else {
            customDaysText.toIntOrNull()?.takeIf { it > 0 } ?: durationDays
          }
          val effPerms = if (simplifiedMode) {
            EnterprisePermission.defaultCeilingFor(selectedType).intersect(parentPermissions)
          } else {
            chosenPerms
          }
          val effMaxAcct = if (simplifiedMode) 0 else (maxAcctText.toIntOrNull() ?: 0)
          val effCoinLimit = if (simplifiedMode) 0L else (coinLimitText.toLongOrNull() ?: 0L)
          onSubmit(
            idLong,
            selectedType,
            effDays,
            effPerms,
            deptId,
            effMaxAcct,
            effCoinLimit,
            notes
          )
        },
        colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("confirm_create_panel_button")
      ) { Text("Confirm Send", fontWeight = FontWeight.Bold) }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel", color = EnterpriseColors.TextMuted) }
    }
  )
}

/**
 * LEVEL 2 (Manager), LEVEL 3 (Super Admin), LEVEL 4 (Admin), LEVEL 5 (Admin Leader)
 */
@Composable
fun ManagementTierView(
  activePanel: EnterprisePanelEntity,
  repository: LivoRepository,
  allPanels: List<EnterprisePanelEntity>,
  allUsers: List<UserEntity>,
  allRooms: List<RoomEntity>,
  allReports: List<ReportEntity>,
  departments: List<DepartmentEntity>,
  isPreScoped: Boolean = false
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val panelType = runCatching { PanelType.valueOf(activePanel.panelType) }.getOrDefault(PanelType.ADMIN)
  val myPerms = EnterprisePermission.fromCsv(activePanel.permissionsCsv)
  val isRestrictedTier = panelType == PanelType.MANAGER ||
    panelType == PanelType.SUPER_ADMIN ||
    panelType == PanelType.BD ||
    panelType == PanelType.BD_LEADER

  var showCreateSubPanel by remember { mutableStateOf(false) }
  var searchQuery by remember { mutableStateOf("") }
  var announcementTitle by remember { mutableStateOf("") }
  var announcementBody by remember { mutableStateOf("") }

  // Strictly scope subordinate panels to the logged-in user's hierarchy tree
  val scopedPanels = remember(allPanels, activePanel, isPreScoped) {
    if (isPreScoped) {
      allPanels
    } else if (panelType == PanelType.OFFICIAL) {
      allPanels.filter { it.hierarchyLevel > activePanel.hierarchyLevel }
    } else {
      computeHierarchyScope(activePanel, allPanels, emptyList(), emptyList(), emptyList()).subordinatePanels
    }
  }

  LazyColumn(
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    item {
      EnterpriseSectionBanner(
        title = "Level ${panelType.hierarchyLevel} — ${panelType.displayName}",
        subtitle = when (panelType) {
          PanelType.MANAGER -> "Department Scope: ${activePanel.departmentId}. Oversee subordinate accounts, BDs & agencies assigned under your hierarchy."
          PanelType.SUPER_ADMIN -> "Oversight for subordinate accounts, BDs & agencies assigned under your hierarchy."
          PanelType.ADMIN -> "Inspect user profiles, rooms, complaints, and enforce community safety rules."
          PanelType.ADMIN_LEADER -> "Supervise Admin team performance, review escalations, and publish team notices."
          else -> "Subordinate operations workspace."
        },
        badgeText = "LEVEL ${panelType.hierarchyLevel}",
        icon = Icons.Default.SupervisorAccount
      )
    }

    // Supervisor actions for Manager / Super Admin / Admin Leader
    if (myPerms.contains(EnterprisePermission.CREATE) && panelType != PanelType.ADMIN) {
      item {
        Button(
          onClick = { showCreateSubPanel = true },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_create_sub_panel_btn")
        ) {
          Icon(Icons.Default.GroupAdd, contentDescription = "Assign Subordinate Panel")
          Spacer(modifier = Modifier.width(6.dp))
          Text("Create Subordinate Panel (${activePanel.departmentId})", fontWeight = FontWeight.Bold)
        }
      }
    }

    // Internal Team Announcement — removed from Manager, Super Admin, and BD panels
    if (panelType == PanelType.ADMIN_LEADER || panelType == PanelType.OFFICIAL) {
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
          border = BorderStroke(0.8.dp, EnterpriseColors.BorderSubtle),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Internal Team Announcement", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            OutlinedTextField(value = announcementTitle, onValueChange = { announcementTitle = it }, label = { Text("Announcement Title") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = announcementBody, onValueChange = { announcementBody = it }, label = { Text("Notice Details") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
            Button(
              onClick = {
                if (announcementTitle.isNotBlank() && announcementBody.isNotBlank()) {
                  scope.launch {
                    val res = repository.enterprise.publishInternalAnnouncement(announcementTitle, announcementBody, "ALL")
                    Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                    announcementTitle = ""
                    announcementBody = ""
                  }
                }
              },
              colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Sky, contentColor = Color.Black),
              modifier = Modifier.fillMaxWidth()
            ) { Text("Send Team Notice", fontWeight = FontWeight.Bold) }
          }
        }
      }
    }

    // Subordinate Panels Under Oversight (strictly scoped to logged-in hierarchy)
    item {
      Text("Subordinates Panel in Scope (${scopedPanels.size})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.testTag("subordinates_panel_in_scope_header"))
    }
    if (scopedPanels.isEmpty()) {
      item {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = EnterpriseColors.SurfaceCard,
          border = BorderStroke(0.7.dp, EnterpriseColors.BorderSubtle),
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = "No subordinate accounts or panels assigned under your hierarchy yet.",
            color = EnterpriseColors.TextMuted,
            fontSize = 12.sp,
            modifier = Modifier.padding(14.dp)
          )
        }
      }
    } else {
      items(scopedPanels, key = { it.panelId }) { pnl ->
        val canExtendThisPanel = remember(panelType, pnl.expiresAt, pnl.status) {
          panelType == PanelType.OFFICIAL || (
            pnl.expiresAt > 0L && (
              pnl.status == "EXPIRED" ||
                pnl.expiresAt + 30L * PanelDurationPolicy.DAY_MILLIS <=
                System.currentTimeMillis() + PanelDurationPolicy.MAX_RESTRICTED_DAYS.toLong() * PanelDurationPolicy.DAY_MILLIS
              )
            )
        }
        PanelLifecycleCard(
          panel = pnl,
          canManage = myPerms.contains(EnterprisePermission.SUSPEND) || myPerms.contains(EnterprisePermission.EDIT),
          canExtend30d = canExtendThisPanel,
          onExtend30d = {
            scope.launch {
              val res = repository.enterprise.extendPanelExpiry(pnl.panelId, 30)
              Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
            }
          },
          onToggleStatus = {
            scope.launch {
              val next = if (pnl.status == "ACTIVE") "SUSPENDED" else "ACTIVE"
              val res = repository.enterprise.updatePanelStatus(pnl.panelId, next, "Supervisor status action")
              Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
            }
          },
          onEditPerms = {},
          onDelete = {
            scope.launch {
              val res = repository.enterprise.deletePanel(pnl.panelId, "Supervisor removal")
              Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
            }
          }
        )
      }
    }

    // User & Moderation Search (for restricted tiers, only show matched users after searching)
    if (myPerms.contains(EnterprisePermission.USER_MANAGEMENT)) {
      item {
        Text(
          text = if (isRestrictedTier) "User Lookup & Moderation" else "User & Complaint Moderation (${allUsers.size} Users, ${allReports.size} Reports)",
          color = EnterpriseColors.TextMain,
          fontWeight = FontWeight.Bold,
          fontSize = 14.sp
        )
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          label = { Text("Search User by MILO ID or Nickname") },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
          colors = enterpriseTextFieldColors(),
          modifier = Modifier.fillMaxWidth().testTag("management_user_search_input")
        )
      }

      val matchedUsers = if (isRestrictedTier && searchQuery.isBlank()) {
        emptyList()
      } else {
        allUsers.filter {
          searchQuery.isBlank() || it.livoId.toString().contains(searchQuery.trim()) || it.nickname.contains(searchQuery.trim(), true)
        }.take(12)
      }

      if (isRestrictedTier && searchQuery.isBlank()) {
        item {
          Text(
            "Enter a MILO ID or nickname to search for a user.",
            color = EnterpriseColors.TextMuted,
            fontSize = 11.5.sp
          )
        }
      } else {
        items(matchedUsers, key = { it.id }) { u ->
          Card(
            colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
            border = BorderStroke(0.8.dp, EnterpriseColors.BorderSubtle),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.padding(12.dp).fillMaxWidth()
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("${u.nickname} (ID: ${u.livoId})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("Role: ${u.role.displayName} • Status: ${if (u.isBanned) "BANNED" else "ACTIVE"}", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
              }
              if (u.role != UserRole.OFFICIAL) {
                Button(
                  onClick = {
                    scope.launch {
                      val res = repository.enterprise.setUserBanStatus(u.livoId, !u.isBanned, "Moderation review by ${activePanel.userName}")
                      Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                    }
                  },
                  colors = ButtonDefaults.buttonColors(
                    containerColor = if (u.isBanned) EnterpriseColors.Emerald else EnterpriseColors.Crimson
                  ),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) { Text(if (u.isBanned) "Unban" else "Ban", fontSize = 11.sp) }
              }
            }
          }
        }
      }
    }

    // Active Rooms Inspection (Official / Admin / Admin Leader)
    if (!isRestrictedTier) {
      item {
        Text("Live Rooms Inspection (${allRooms.size})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
      }
      items(allRooms, key = { it.id }) { room ->
        Card(
          colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(12.dp).fillMaxWidth()
          ) {
            Column {
              Text("${room.title} (#${room.roomNumber})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
              Text("Owner: ${room.ownerName} • Online: ${room.listenersCount}", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
            }
            EnterpriseStatusPill(room.status, EnterpriseColors.Emerald)
          }
        }
      }
    }

    if (panelType == PanelType.OFFICIAL) {
      item {
        HorizontalDivider(color = EnterpriseColors.BorderSubtle)
        Spacer(modifier = Modifier.height(6.dp))
        Text("MILO Posts Moderation", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
      }
      item {
        Box(modifier = Modifier.height(420.dp).fillMaxWidth()) {
          LivoModerationAdminView(repository)
        }
      }
    }
  }

  if (showCreateSubPanel) {
    val subTypes = allowedSubordinatePanelTypesFor(activePanel)
    CreatePanelDialog(
      allowedTypes = subTypes,
      parentPermissions = myPerms,
      departments = departments,
      simplifiedMode = isRestrictedTier,
      isOfficialOwner = panelType == PanelType.OFFICIAL,
      onDismiss = { showCreateSubPanel = false },
      onSubmit = { livoId, pt, days, perms, deptId, maxAcct, coinLim, note ->
        scope.launch {
          val res = repository.enterprise.createOrAssignPanel(livoId, pt, days, perms, deptId, maxAcct, coinLim, note)
          res.onSuccess {
            showCreateSubPanel = false
            Toast.makeText(context, "Assigned ${it.panelType}", Toast.LENGTH_SHORT).show()
          }.onFailure {
            Toast.makeText(context, it.message ?: "Blocked", Toast.LENGTH_LONG).show()
          }
        }
      }
    )
  }
}

@Composable
fun SendPanelInvitationDialog(
  allowedTypes: List<PanelType>,
  parentPermissions: Set<EnterprisePermission>,
  initialSelectedType: PanelType = PanelType.MANAGER,
  isOfficialOwner: Boolean = false,
  onDismiss: () -> Unit,
  onSend: (Long, PanelType, Set<EnterprisePermission>, Int, Long, String, String, String) -> Unit
) {
  var livoIdText by remember { mutableStateOf("") }
  var selectedType by remember(initialSelectedType) {
    mutableStateOf(
      initialSelectedType.takeIf { allowedTypes.contains(it) }
        ?: allowedTypes.firstOrNull()
        ?: PanelType.MANAGER
    )
  }
  var durationDays by remember { mutableStateOf(30) }
  var coinLimitText by remember { mutableStateOf("0") }
  var agencyNameText by remember { mutableStateOf("") }
  var regionText by remember { mutableStateOf("") }
  var noteText by remember { mutableStateOf("") }
  var chosenPerms by remember(selectedType) {
    mutableStateOf(EnterprisePermission.defaultCeilingFor(selectedType).intersect(parentPermissions))
  }
  val durationOptions = remember(isOfficialOwner) {
    PanelDurationPolicy.allowedDurationOptions(isOfficialOwner)
  }
  val effectiveDays = if (isOfficialOwner) {
    durationDays
  } else {
    durationDays.coerceIn(1, PanelDurationPolicy.MAX_RESTRICTED_DAYS)
  }
  val nowMillis = remember { System.currentTimeMillis() }
  val startDateText = remember(nowMillis) { PanelDurationPolicy.formatDate(nowMillis) }
  val expiryDateText = remember(nowMillis, effectiveDays) {
    PanelDurationPolicy.formatDate(PanelDurationPolicy.computeExpiryMillis(nowMillis, effectiveDays))
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = EnterpriseColors.SurfaceCard,
    title = { Text("Send Panel Invitation", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
    text = {
      LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 420.dp)) {
        item {
          OutlinedTextField(
            value = livoIdText,
            onValueChange = { livoIdText = it.filter(Char::isDigit) },
            label = { Text("Target User MILO ID") },
            colors = enterpriseTextFieldColors(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("invite_target_livo_input")
          )
        }
        item {
          Text("Panel Role", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 12.sp)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(allowedTypes) { pt ->
              FilterChip(
                selected = selectedType == pt,
                onClick = { selectedType = pt },
                label = { Text("L${pt.hierarchyLevel} ${pt.displayName}", fontSize = 10.5.sp) },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
              )
            }
          }
        }
        if (selectedType == PanelType.AGENCY || selectedType == PanelType.AGENCY_LEADER) {
          item {
            OutlinedTextField(
              value = agencyNameText,
              onValueChange = { agencyNameText = it },
              label = { Text("Agency Name (5-digit code auto-generated)") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("invite_agency_name_input")
            )
          }
        }
        item {
          Text(
            if (isOfficialOwner) "Duration" else "Duration (Max 30 Days)",
            color = EnterpriseColors.GoldBright,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(durationOptions) { (d, lbl) ->
              FilterChip(
                selected = durationDays == d,
                onClick = { durationDays = d },
                label = { Text(lbl, fontSize = 10.5.sp) },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("invite_duration_$d")
              )
            }
          }
        }
        item {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = EnterpriseColors.BgDark,
            border = BorderStroke(0.7.dp, EnterpriseColors.GoldBorder),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Text("User ID: ${livoIdText.ifBlank { "Enter LIVO ID" }}", color = EnterpriseColors.TextMain, fontSize = 11.sp)
              Text("Panel: ${selectedType.displayName}", color = EnterpriseColors.TextMain, fontSize = 11.sp)
              Text("Duration: ${PanelDurationPolicy.formatDurationLabel(effectiveDays)}", color = EnterpriseColors.Sky, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
              Text("Start Date: $startDateText • Expires: $expiryDateText", color = EnterpriseColors.Emerald, fontSize = 10.5.sp)
            }
          }
        }
        item {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = coinLimitText,
              onValueChange = { coinLimitText = it.filter(Char::isDigit) },
              label = { Text("Coin Allocation") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = regionText,
              onValueChange = { regionText = it.uppercase().take(6) },
              label = { Text("Region (Opt)") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(0.8f)
            )
          }
        }
        item {
          OutlinedTextField(
            value = noteText,
            onValueChange = { noteText = it },
            label = { Text("Invitation Message / Note") },
            colors = enterpriseTextFieldColors(),
            modifier = Modifier.fillMaxWidth()
          )
        }
        item {
          Text("Granted Permissions", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
        items(parentPermissions.toList()) { perm ->
          val checked = chosenPerms.contains(perm)
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .clickable { chosenPerms = if (checked) chosenPerms - perm else chosenPerms + perm }
          ) {
            Checkbox(checked = checked, onCheckedChange = { chosenPerms = if (it) chosenPerms + perm else chosenPerms - perm })
            Text(perm.displayName, color = EnterpriseColors.TextMain, fontSize = 11.5.sp)
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val idLong = livoIdText.toLongOrNull() ?: return@Button
          onSend(
            idLong,
            selectedType,
            chosenPerms,
            effectiveDays,
            coinLimitText.toLongOrNull() ?: 0L,
            agencyNameText,
            regionText,
            noteText
          )
        },
        colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
        modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_send_invitation_btn")
      ) { Text("Confirm Send", fontWeight = FontWeight.Bold) }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel", color = EnterpriseColors.TextMuted) }
    }
  )
}

@Composable
fun LivoModerationAdminView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val allReels by repository.reels.collectAsState()
  val modLogs by repository.enterprise.observeReelModerationLogs().collectAsState(initial = emptyList())
  var searchQuery by remember { mutableStateOf("") }
  var deleteTarget by remember { mutableStateOf<ReelEntity?>(null) }
  var deleteReason by remember { mutableStateOf("") }

  val filteredReels = remember(allReels, searchQuery) {
    val q = searchQuery.trim()
    if (q.isBlank()) allReels else allReels.filter {
      it.creatorName.contains(q, true) || it.caption.contains(q, true) || it.id.contains(q, true)
    }
  }

  LazyColumn(
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier.fillMaxSize().testTag("livo_moderation_view")
  ) {
    item {
      EnterpriseSectionBanner(
        title = "MILO Content Moderation",
        subtitle = "Inspect uploaded MILO Moments, remove policy violations with mandatory logged reasons, and audit all moderation actions.",
        badgeText = "${allReels.size} POSTS",
        icon = Icons.Default.Gavel
      )
    }

    item {
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        label = { Text("Search MILO posts by creator, caption, or ID") },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search MILO posts") },
        colors = enterpriseTextFieldColors(),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("livo_mod_search_input")
      )
    }

    if (filteredReels.isEmpty()) {
      item {
        Text("No matching MILO posts found.", color = EnterpriseColors.TextMuted, fontSize = 12.sp)
      }
    } else {
      items(filteredReels, key = { it.id }) { reel ->
        Card(
          colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
          border = BorderStroke(0.8.dp, EnterpriseColors.BorderSubtle),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(12.dp).fillMaxWidth()
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("${reel.creatorName} • ${reel.mediaType}", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
              Text(reel.caption.ifBlank { "(No caption)" }, color = EnterpriseColors.TextMain, fontSize = 11.5.sp, maxLines = 2)
              Text("ID: ${reel.id.take(12)} • ❤️ ${reel.likesCount} • 💬 ${reel.commentsCount}", color = EnterpriseColors.TextMuted, fontSize = 10.sp)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
              onClick = {
                deleteReason = ""
                deleteTarget = reel
              },
              colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Crimson),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
              modifier = Modifier.heightIn(min = 48.dp).testTag("moderate_delete_reel_${reel.id}")
            ) {
              Text("Delete", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }

    item {
      Spacer(modifier = Modifier.height(4.dp))
      Text("Moderation Audit History (${modLogs.size})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
    }
    if (modLogs.isEmpty()) {
      item {
        Text("No MILO moderation removals logged yet.", color = EnterpriseColors.TextMuted, fontSize = 11.5.sp)
      }
    } else {
      items(modLogs, key = { it.logId }) { log ->
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = EnterpriseColors.SurfaceCard,
          border = BorderStroke(0.7.dp, EnterpriseColors.BorderSubtle),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
              Text("${log.action} • ${log.creatorName} (MILO ${log.creatorLivoId})", color = EnterpriseColors.Crimson, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
              Text(formatEnterpriseDate(log.timestamp), color = EnterpriseColors.TextMuted, fontSize = 10.sp)
            }
            Text("By: ${log.actorRole} • Reason: ${log.reason}", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
          }
        }
      }
    }
  }

  deleteTarget?.let { target ->
    AlertDialog(
      onDismissRequest = { deleteTarget = null },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Delete MILO Post?", color = EnterpriseColors.Crimson, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Creator: ${target.creatorName}\nCaption: ${target.caption.ifBlank { "(No caption)" }}", color = EnterpriseColors.TextMuted, fontSize = 12.sp)
          OutlinedTextField(
            value = deleteReason,
            onValueChange = { deleteReason = it },
            label = { Text("Mandatory Removal Reason") },
            colors = enterpriseTextFieldColors(),
            modifier = Modifier.fillMaxWidth().testTag("livo_mod_reason_input")
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (deleteReason.trim().isBlank()) {
              Toast.makeText(context, "Please enter a moderation reason", Toast.LENGTH_SHORT).show()
              return@Button
            }
            scope.launch {
              val res = repository.enterprise.moderateDeleteReel(target.id, deleteReason.trim())
              Toast.makeText(context, res.fold({ "MILO post removed & logged" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              if (res.isSuccess) deleteTarget = null
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Crimson),
          modifier = Modifier.heightIn(min = 48.dp).testTag("livo_mod_confirm_delete_btn")
        ) { Text("Confirm Delete", fontWeight = FontWeight.Bold) }
      },
      dismissButton = {
        TextButton(onClick = { deleteTarget = null }) { Text("Cancel", color = EnterpriseColors.TextMuted) }
      }
    )
  }
}
