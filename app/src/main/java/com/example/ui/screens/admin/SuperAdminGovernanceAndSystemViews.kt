package com.example.ui.screens.admin

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.example.data.repository.SystemMonitoringSnapshot
import com.example.ui.screens.enterprise.*
import kotlinx.coroutines.launch

@Composable
fun SuperAdminReportsView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val reports by repository.superAdmin.observeAllReports().collectAsState(initial = emptyList())
  var statusFilter by remember { mutableStateOf("ALL") }
  var actionReport by remember { mutableStateOf<ReportEntity?>(null) }
  var actionType by remember { mutableStateOf("RESOLVED") }
  var banOrCloseTarget by remember { mutableStateOf(false) }

  val filtered = remember(statusFilter, reports) {
    if (statusFilter == "ALL") reports else reports.filter { it.status == statusFilter }
  }

  LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
    item {
      EnterpriseSectionBanner(
        title = "Module 14 — Reports & Complaints",
        subtitle = "Review user/room complaints, resolve or dismiss reports, and ban violating accounts or close rooms.",
        badgeText = "${reports.count { it.status == "PENDING" }} PENDING",
        icon = Icons.Default.Flag
      )
    }

    item {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(listOf("ALL", "PENDING", "FEEDBACK", "RESOLVED", "DISMISSED")) { st ->
          FilterChip(selected = statusFilter == st, onClick = { statusFilter = st }, label = { Text(st, fontSize = 11.sp) })
        }
      }
    }

    val visibleReports = if (statusFilter == "FEEDBACK") {
      reports.filter { it.targetType.equals("FEEDBACK", ignoreCase = true) }
    } else {
      filtered
    }

    items(visibleReports, key = { it.id }) { rep ->
      val isFeedback = rep.targetType.equals("FEEDBACK", ignoreCase = true)
      Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(
              text = if (isFeedback) "FEEDBACK: ${rep.reason}" else "${rep.targetType}: ${rep.targetName}",
              color = EnterpriseColors.TextMain,
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp
            )
            EnterpriseStatusPill(rep.status, if (rep.status == "RESOLVED") EnterpriseColors.Emerald else if (rep.status == "PENDING") EnterpriseColors.GoldPrimary else EnterpriseColors.TextMuted)
          }
          Text("Reason: ${rep.reason} • By: ${rep.reporterName}", color = EnterpriseColors.GoldBright, fontSize = 11.sp)
          Text(rep.details, color = EnterpriseColors.TextMuted, fontSize = 11.5.sp)
          if (!rep.resolutionNote.isNullOrBlank()) {
            Surface(shape = RoundedCornerShape(8.dp), color = EnterpriseColors.Emerald.copy(alpha = 0.14f), modifier = Modifier.fillMaxWidth()) {
              Text(
                text = "Official Reply: ${rep.resolutionNote}",
                color = EnterpriseColors.Emerald,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(8.dp)
              )
            }
          }
          if (rep.status == "PENDING" || isFeedback) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
              Button(
                onClick = { actionReport = rep; actionType = "RESOLVED"; banOrCloseTarget = false },
                colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Emerald, contentColor = Color.Black),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
              ) { Text(if (isFeedback) "Reply & Resolve" else "Resolve", fontSize = 10.5.sp, fontWeight = FontWeight.Bold) }
              if (rep.status == "PENDING") {
                OutlinedButton(
                  onClick = { actionReport = rep; actionType = "DISMISSED"; banOrCloseTarget = false },
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text("Dismiss", fontSize = 10.5.sp, color = EnterpriseColors.TextMuted) }
              }
              if (!isFeedback && rep.status == "PENDING") {
                Button(
                  onClick = { actionReport = rep; actionType = "RESOLVED"; banOrCloseTarget = true },
                  colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Crimson),
                  modifier = Modifier.weight(1.2f).heightIn(min = 48.dp)
                ) { Text(if (rep.targetType == "ROOM") "Close Room" else "Ban User", fontSize = 10.5.sp, color = Color.White, fontWeight = FontWeight.Bold) }
              }
            }
          }
        }
      }
    }
  }

  actionReport?.let { rep ->
    var note by remember(rep) { mutableStateOf(rep.resolutionNote.orEmpty()) }
    AlertDialog(
      onDismissRequest = { actionReport = null },
      containerColor = EnterpriseColors.SurfaceCard,
      title = {
        Text(
          text = if (rep.targetType.equals("FEEDBACK", ignoreCase = true)) "Reply to Feedback" else "Confirm $actionType",
          color = EnterpriseColors.GoldBright,
          fontWeight = FontWeight.Bold
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = if (rep.targetType.equals("FEEDBACK", ignoreCase = true)) {
              "From ${rep.reporterName} — your reply will be sent as a notification."
            } else {
              "Target: ${rep.targetName} (${rep.targetType})" + if (banOrCloseTarget) " — Action will enforce ${if (rep.targetType == "ROOM") "ROOM CLOSE" else "USER BAN"}." else ""
            },
            color = EnterpriseColors.TextMuted,
            fontSize = 12.sp
          )
          OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text(if (rep.targetType.equals("FEEDBACK", ignoreCase = true)) "Reply Message (sent to user)" else "Resolution Note") },
            minLines = 3,
            colors = enterpriseTextFieldColors(),
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            scope.launch {
              val res = repository.superAdmin.resolveReport(
                reportId = rep.id,
                status = actionType,
                resolutionNote = note,
                banTargetUser = banOrCloseTarget && rep.targetType == "USER",
                closeTargetRoom = banOrCloseTarget && rep.targetType == "ROOM"
              )
              Toast.makeText(context, res.fold({ "Report ${it.status}" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              actionReport = null
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = if (banOrCloseTarget) EnterpriseColors.Crimson else EnterpriseColors.GoldPrimary, contentColor = if (banOrCloseTarget) Color.White else Color.Black)
        ) { Text("Confirm") }
      },
      dismissButton = { TextButton(onClick = { actionReport = null }) { Text("Cancel", color = EnterpriseColors.TextMuted) } }
    )
  }
}

@Composable
fun SuperAdminNotificationsView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var targetMode by remember { mutableStateOf("ALL") }
  var selectedRole by remember { mutableStateOf(UserRole.USER) }
  var targetLivoText by remember { mutableStateOf("") }
  var title by remember { mutableStateOf("") }
  var content by remember { mutableStateOf("") }

  LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
    item {
      EnterpriseSectionBanner(
        title = "Module 15 — Notifications",
        subtitle = "Dispatch targeted notifications to all registered users, specific admin/host roles, or an individual MILO ID.",
        badgeText = "BROADCAST",
        icon = Icons.Default.NotificationsActive
      )
    }

    item {
      Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Target Audience", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("ALL" to "All Users", "ROLE" to "By Role", "USER" to "Single MILO ID").forEach { (m, lbl) ->
              FilterChip(selected = targetMode == m, onClick = { targetMode = m }, label = { Text(lbl, fontSize = 11.sp) })
            }
          }
          if (targetMode == "ROLE") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(UserRole.values()) { r ->
                FilterChip(selected = selectedRole == r, onClick = { selectedRole = r }, label = { Text(r.displayName, fontSize = 10.sp) })
              }
            }
          } else if (targetMode == "USER") {
            OutlinedTextField(value = targetLivoText, onValueChange = { targetLivoText = it.filter(Char::isDigit) }, label = { Text("Recipient MILO ID") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
          }
          OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Notification Title") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth().testTag("sa_notif_title_input"))
          OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Message Body") }, maxLines = 4, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth().testTag("sa_notif_body_input"))
          Button(
            onClick = {
              scope.launch {
                val res = repository.superAdmin.broadcastNotification(targetMode, selectedRole, targetLivoText.toLongOrNull(), title, content)
                Toast.makeText(context, res.fold({ "Sent to $it user(s)" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                if (res.isSuccess) { title = ""; content = "" }
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("sa_notif_send_btn")
          ) { Text("Send Notification", fontWeight = FontWeight.Bold) }
        }
      }
    }
  }
}

@Composable
fun SuperAdminAppConfigView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val settings by repository.superAdmin.observeSystemSettings().collectAsState(initial = SystemSettingsEntity())

  var appName by remember(settings) { mutableStateOf(settings.appName) }
  var maintenanceMode by remember(settings) { mutableStateOf(settings.maintenanceMode) }
  var maintenanceMsg by remember(settings) { mutableStateOf(settings.maintenanceMessage) }
  var minVerText by remember(settings) { mutableStateOf(settings.minSupportedVersionCode.toString()) }
  var forceUpdate by remember(settings) { mutableStateOf(settings.forceUpdateEnabled) }
  var forceUpdateMsg by remember(settings) { mutableStateOf(settings.forceUpdateMessage) }
  var regEnabled by remember(settings) { mutableStateOf(settings.registrationEnabled) }
  var roomEnabled by remember(settings) { mutableStateOf(settings.roomCreationEnabled) }
  var minRoomLvText by remember(settings) { mutableStateOf(settings.minLevelForRoomCreation.toString()) }
  var chatEnabled by remember(settings) { mutableStateOf(settings.globalChatEnabled) }
  var giftsEnabled by remember(settings) { mutableStateOf(settings.giftSendingEnabled) }
  var vipStoreEnabled by remember(settings) { mutableStateOf(settings.vipStoreEnabled) }
  var vipPurchaseEnabled by remember(settings) { mutableStateOf(settings.vipPurchaseEnabled) }
  var promoNotice by remember(settings) { mutableStateOf(settings.promotionalNotice) }
  var confirmMaintenanceDialog by remember { mutableStateOf(false) }

  LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize().testTag("super_admin_app_config_view")) {
    item {
      EnterpriseSectionBanner(
        title = "Module 16 — App Configuration",
        subtitle = "Control maintenance mode, minimum version, registrations, rooms, chat, gifts, VIP store, and notices globally.",
        badgeText = if (settings.maintenanceMode) "MAINTENANCE ON" else "LIVE",
        icon = Icons.Default.Tune
      )
    }

    item {
      Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = appName, onValueChange = { appName = it }, label = { Text("App Name") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = promoNotice, onValueChange = { promoNotice = it }, label = { Text("Global Promotional Notice Banner") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())

          AdminSwitchRow("Maintenance Mode (Blocks Standard Users)", maintenanceMode) { next ->
            if (next) confirmMaintenanceDialog = true else maintenanceMode = false
          }
          OutlinedTextField(value = maintenanceMsg, onValueChange = { maintenanceMsg = it }, label = { Text("Maintenance Message") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = minVerText, onValueChange = { minVerText = it.filter(Char::isDigit) }, label = { Text("Min Version Code") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
            OutlinedTextField(value = minRoomLvText, onValueChange = { minRoomLvText = it.filter(Char::isDigit) }, label = { Text("Min Room Lv") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
          }
          AdminSwitchRow("Force App Update Gate", forceUpdate) { forceUpdate = it }
          OutlinedTextField(value = forceUpdateMsg, onValueChange = { forceUpdateMsg = it }, label = { Text("Force Update Message") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())

          HorizontalDivider(color = EnterpriseColors.BorderSubtle)
          AdminSwitchRow("Allow New Registrations", regEnabled) { regEnabled = it }
          AdminSwitchRow("Allow Room Creation", roomEnabled) { roomEnabled = it }
          AdminSwitchRow("Allow Global Room Chat", chatEnabled) { chatEnabled = it }
          AdminSwitchRow("Allow Virtual Gift Sending", giftsEnabled) { giftsEnabled = it }
          AdminSwitchRow("VIP Store Visible", vipStoreEnabled) { vipStoreEnabled = it }
          AdminSwitchRow("Allow VIP Purchases", vipPurchaseEnabled) { vipPurchaseEnabled = it }

          Button(
            onClick = {
              scope.launch {
                val res = repository.superAdmin.updateSystemSettings(
                  settings.copy(
                    appName = appName,
                    maintenanceMode = maintenanceMode,
                    maintenanceMessage = maintenanceMsg,
                    minSupportedVersionCode = (minVerText.toIntOrNull() ?: 1).coerceAtLeast(1),
                    forceUpdateEnabled = forceUpdate,
                    forceUpdateMessage = forceUpdateMsg,
                    registrationEnabled = regEnabled,
                    roomCreationEnabled = roomEnabled,
                    minLevelForRoomCreation = (minRoomLvText.toIntOrNull() ?: 1).coerceAtLeast(1),
                    globalChatEnabled = chatEnabled,
                    giftSendingEnabled = giftsEnabled,
                    vipStoreEnabled = vipStoreEnabled,
                    vipPurchaseEnabled = vipPurchaseEnabled,
                    promotionalNotice = promoNotice.trim()
                  ),
                  reason = "Updated global app settings via Official Panel"
                )
                Toast.makeText(context, res.fold({ "App settings published" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("sa_save_app_config_btn")
          ) { Text("Save Global App Configuration", fontWeight = FontWeight.Bold) }
        }
      }
    }
  }

  if (confirmMaintenanceDialog) {
    AlertDialog(
      onDismissRequest = { confirmMaintenanceDialog = false },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Enable Maintenance Mode?", color = EnterpriseColors.Crimson, fontWeight = FontWeight.Bold) },
      text = { Text("Non-Official users will be shown the maintenance screen until disabled.", color = EnterpriseColors.TextMuted, fontSize = 12.sp) },
      confirmButton = {
        Button(
          onClick = { maintenanceMode = true; confirmMaintenanceDialog = false },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Crimson)
        ) { Text("Enable") }
      },
      dismissButton = { TextButton(onClick = { confirmMaintenanceDialog = false }) { Text("Cancel", color = EnterpriseColors.TextMuted) } }
    )
  }
}

@Composable
fun SuperAdminSecurityCenterView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val sessions by repository.multiAuth.observeAllSessions().collectAsState(initial = emptyList())
  var subTab by remember { mutableIntStateOf(0) }
  var confirmRevoke by remember { mutableStateOf<UserAuthSessionEntity?>(null) }

  Column(modifier = Modifier.fillMaxSize()) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
      FilterChip(selected = subTab == 0, onClick = { subTab = 0 }, label = { Text("Active Sessions (${sessions.count { it.isActive }})", fontSize = 11.sp) })
      FilterChip(selected = subTab == 1, onClick = { subTab = 1 }, label = { Text("Auth Providers & Policy", fontSize = 11.sp) })
    }
    if (subTab == 1) {
      OwnerAuthSecurityAdminView(repository)
    } else {
      LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
        items(sessions.take(50), key = { it.sessionId }) { s ->
          Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.padding(12.dp)) {
              Column(modifier = Modifier.weight(1f)) {
                Text("${s.deviceLabel} • ${s.authMethod}", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                Text("UID ${s.userId.take(12)} • Active: ${s.isActive}", color = EnterpriseColors.TextMuted, fontSize = 10.5.sp)
              }
              if (s.isActive) {
                Button(
                  onClick = { confirmRevoke = s },
                  colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Crimson),
                  modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Revoke", color = Color.White, fontSize = 11.sp) }
              }
            }
          }
        }
      }
    }
  }

  confirmRevoke?.let { sess ->
    AlertDialog(
      onDismissRequest = { confirmRevoke = null },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Revoke Session?", color = EnterpriseColors.Crimson, fontWeight = FontWeight.Bold) },
      text = { Text("Force logout ${sess.deviceLabel} (${sess.authMethod})?", color = EnterpriseColors.TextMuted, fontSize = 12.sp) },
      confirmButton = {
        Button(
          onClick = {
            scope.launch {
              val res = repository.superAdmin.adminRevokeSession(sess.sessionId, "Revoked by Super Official")
              Toast.makeText(context, res.fold({ "Session revoked" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              confirmRevoke = null
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Crimson)
        ) { Text("Revoke") }
      },
      dismissButton = { TextButton(onClick = { confirmRevoke = null }) { Text("Cancel", color = EnterpriseColors.TextMuted) } }
    )
  }
}

@Composable
fun SuperAdminAuditLogsView(repository: LivoRepository) {
  val logs by repository.superAdmin.observeAuditLogs().collectAsState(initial = emptyList())
  var query by remember { mutableStateOf("") }
  val filtered = remember(query, logs) {
    val q = query.trim()
    if (q.isBlank()) logs else logs.filter {
      it.action.contains(q, true) || it.actorName.contains(q, true) || it.details.contains(q, true)
    }
  }

  LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
    item {
      EnterpriseSectionBanner(
        title = "Module 18 — Super Official Audit Logs",
        subtitle = "Immutable record of all administrative operations across users, rooms, wallets, VIP, and configuration.",
        badgeText = "${logs.size} LOGS",
        icon = Icons.Default.History
      )
      Spacer(modifier = Modifier.height(8.dp))
      OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Filter by action, actor, or details") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
    }
    items(filtered.take(100), key = { it.id }) { log ->
      Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(log.action, color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Text(formatEnterpriseDate(log.timestamp), color = EnterpriseColors.TextMuted, fontSize = 10.sp)
          }
          Text("${log.actorName} (${log.actorRole}) -> ${log.targetType}:${log.targetId}", color = EnterpriseColors.Sky, fontSize = 11.sp)
          Text(log.details, color = EnterpriseColors.TextMain, fontSize = 11.sp)
        }
      }
    }
  }
}

@Composable
fun SuperAdminSystemMonitoringView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val syncState by repository.accountSyncState.collectAsState()
  var snapshot by remember { mutableStateOf<SystemMonitoringSnapshot?>(null) }
  var refreshTick by remember { mutableIntStateOf(0) }

  LaunchedEffect(refreshTick) {
    snapshot = repository.superAdmin.getSystemMonitoringSnapshot()
  }

  LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
    item {
      EnterpriseSectionBanner(
        title = "Module 20 — System Monitoring",
        subtitle = "Live platform health, online user/room telemetry, cloud sync state, and sanitized database export.",
        badgeText = "SYSTEM HEALTH",
        icon = Icons.Default.MonitorHeart
      )
    }
    item {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { refreshTick++ }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
          Text("Refresh Health", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold)
        }
        Button(
          onClick = {
            scope.launch {
              val res = repository.enterprise.exportSanitizedDatabaseBackupJson()
              res.onSuccess { json ->
                val share = Intent(Intent.ACTION_SEND).apply {
                  type = "text/plain"
                  putExtra(Intent.EXTRA_SUBJECT, "Livo_System_Backup.json")
                  putExtra(Intent.EXTRA_TEXT, json)
                }
                context.startActivity(Intent.createChooser(share, "Export Backup JSON"))
              }.onFailure {
                Toast.makeText(context, it.message ?: "Export failed", Toast.LENGTH_SHORT).show()
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp)
        ) { Text("Export Backup", fontWeight = FontWeight.Bold) }
      }
    }
    item {
      Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), modifier = Modifier.fillMaxWidth()) {
        Text("Cloud Sync State: ${syncState::class.simpleName}", color = EnterpriseColors.Sky, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
      }
    }
    snapshot?.let { snap ->
      val metrics = listOf(
        Triple("Total Users", "${snap.totalUsers}", EnterpriseColors.Sky),
        Triple("Online Users", "${snap.onlineUsers}", EnterpriseColors.Emerald),
        Triple("Banned Users", "${snap.bannedUsers}", EnterpriseColors.Crimson),
        Triple("Active / Total Rooms", "${snap.activeRooms} / ${snap.totalRooms}", EnterpriseColors.GoldBright),
        Triple("Pending Reports", "${snap.pendingReports}", EnterpriseColors.Crimson),
        Triple("Active Admin Panels", "${snap.activeAdminPanels}", EnterpriseColors.GoldPrimary),
        Triple("Active Sessions", "${snap.activeSessions}", EnterpriseColors.Violet),
        Triple("Maintenance / Reg", "${if (snap.maintenanceMode) "MAINT" else "LIVE"} / ${if (snap.registrationEnabled) "REG ON" else "REG OFF"}", EnterpriseColors.TextMain)
      )
      items(metrics.chunked(2)) { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          EnterpriseMetricCard(pair[0].first, pair[0].second, pair[0].third, Modifier.weight(1f))
          EnterpriseMetricCard(pair[1].first, pair[1].second, pair[1].third, Modifier.weight(1f))
        }
      }
    }
  }
}
