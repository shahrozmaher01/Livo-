package com.example.ui.screens.enterprise

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import com.example.data.repository.EnterpriseManagementEngine
import com.example.data.repository.LivoRepository
import kotlinx.coroutines.launch

/**
 * LEVEL 6 (BD Panel) & LEVEL 7 (BD Leader Panel)
 */
@Composable
fun BdOperationsView(
  activePanel: EnterprisePanelEntity,
  repository: LivoRepository,
  bds: List<BdProfileEntity>,
  agencies: List<AgencyEntity>
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val isLeader = activePanel.panelType == PanelType.BD_LEADER.name || activePanel.hierarchyLevel <= 3
  val myBd = bds.firstOrNull { it.userId == activePanel.userId }

  var showCreateAgencyDialog by remember { mutableStateOf(false) }

  LazyColumn(
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    item {
      EnterpriseSectionBanner(
        title = if (isLeader) "Level 7 — BD Leader Panel" else "Level 6 — Business Development (BD) Panel",
        subtitle = if (isLeader) {
          "Manage BD accounts, review agency applications, and monitor BD commission performance."
        } else {
          "Recruit verified agencies, submit BD requests, and track accrued BD commissions."
        },
        badgeText = if (isLeader) "LEVEL 7 • BD LEADER" else "LEVEL 6 • BD",
        icon = Icons.Default.BusinessCenter
      )
    }

    item {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        EnterpriseMetricCard("Pending Comm.", formatCompactNumber(myBd?.pendingCommission ?: 0L), EnterpriseColors.GoldPrimary, Modifier.weight(1f))
        EnterpriseMetricCard("Approved Comm.", formatCompactNumber(myBd?.approvedCommission ?: 0L), EnterpriseColors.Emerald, Modifier.weight(1f))
        EnterpriseMetricCard("Agencies Tracked", "${agencies.size}", EnterpriseColors.Sky, Modifier.weight(1f))
      }
    }

    item {
      Button(
        onClick = { showCreateAgencyDialog = true },
        colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("bd_create_agency_button")
      ) {
        Icon(Icons.Default.AddBusiness, contentDescription = "Create Agency")
        Spacer(modifier = Modifier.width(6.dp))
        Text("Register / Apply New Agency", fontWeight = FontWeight.Bold)
      }
    }

    if (isLeader) {
      item {
        Text(
          text = if (activePanel.panelType == PanelType.OFFICIAL.name) "BD Team Profiles (${bds.size})" else "BDs in Your Hierarchy (${bds.size})",
          color = EnterpriseColors.TextMain,
          fontWeight = FontWeight.Bold,
          fontSize = 14.sp
        )
      }
      if (bds.isEmpty()) {
        item {
          Text("No BDs assigned under your hierarchy yet.", color = EnterpriseColors.TextMuted, fontSize = 12.sp)
        }
      } else {
        items(bds, key = { it.bdId }) { bd ->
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
              Column {
                Text("${bd.name} (${bd.bdId})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("MILO ${bd.userLivoId} • Dept: ${bd.departmentId} • Paid: ${bd.totalPaidOut}", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
              }
              EnterpriseStatusPill(bd.status, if (bd.status == "ACTIVE") EnterpriseColors.Emerald else EnterpriseColors.GoldPrimary)
            }
          }
        }
      }
    }

    item {
      Text(
        text = if (activePanel.panelType == PanelType.OFFICIAL.name) "Agencies Under BD Management (${agencies.size})" else "Agencies in Your Hierarchy (${agencies.size})",
        color = EnterpriseColors.TextMain,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp
      )
    }
    if (agencies.isEmpty()) {
      item {
        Text(
          text = if (activePanel.panelType == PanelType.OFFICIAL.name) "No agencies registered yet." else "No agencies assigned under your hierarchy yet.",
          color = EnterpriseColors.TextMuted,
          fontSize = 12.sp
        )
      }
    } else {
      items(agencies, key = { it.id }) { agency ->
        AgencySummaryCard(
          agency = agency,
          canApprove = isLeader || activePanel.hierarchyLevel <= 5,
          onApprove = {
            scope.launch {
              val res = repository.enterprise.updateAgencyStatus(agency.id, "ACTIVE", "Approved via BD Panel")
              Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
            }
          },
          onSuspend = {
            scope.launch {
              val next = if (agency.status == "ACTIVE") "SUSPENDED" else "ACTIVE"
              val res = repository.enterprise.updateAgencyStatus(agency.id, next, "Status updated via BD Panel")
              Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
            }
          }
        )
      }
    }
  }

  if (showCreateAgencyDialog) {
    CreateAgencyDialog(
      defaultBdId = myBd?.bdId,
      onDismiss = { showCreateAgencyDialog = false },
      onCreate = { name, code, ownerLivoId, desc, days ->
        scope.launch {
          val res = repository.enterprise.createOrApproveAgency(name, code, ownerLivoId, myBd?.bdId, desc, days)
          res.onSuccess {
            showCreateAgencyDialog = false
            Toast.makeText(context, "Agency ${it.name} (${it.status})", Toast.LENGTH_SHORT).show()
          }.onFailure {
            Toast.makeText(context, it.message ?: "Failed", Toast.LENGTH_LONG).show()
          }
        }
      }
    )
  }
}

/**
 * LEVEL 8 (Agency Panel) & LEVEL 9 (Agency Leader Panel)
 */
@Composable
fun AgencyOperationsView(
  activePanel: EnterprisePanelEntity,
  repository: LivoRepository,
  agencies: List<AgencyEntity>,
  hosts: List<HostProfileEntity>
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val isLeader = activePanel.panelType == PanelType.AGENCY_LEADER.name || activePanel.hierarchyLevel <= 7
  var showAddHostDialog by remember { mutableStateOf(false) }
  var showTransferDialog by remember { mutableStateOf(false) }
  var showCreateAgencyDialog by remember { mutableStateOf(false) }
  var detailsSnapshot by remember { mutableStateOf<EnterpriseManagementEngine.AgencyDetailsSnapshot?>(null) }
  var selectedAgency by remember(agencies) { mutableStateOf(agencies.firstOrNull { it.ownerId == activePanel.userId } ?: agencies.firstOrNull()) }

  val members by remember(selectedAgency) {
    if (selectedAgency != null) {
      repository.enterprise.observeAgencyMembers(selectedAgency!!.id)
    } else {
      kotlinx.coroutines.flow.flowOf(emptyList())
    }
  }.collectAsState(initial = emptyList())

  LazyColumn(
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    item {
      EnterpriseSectionBanner(
        title = if (isLeader) "Level 9 — Agency Leader Panel" else "Level 8 — Agency Panel",
        subtitle = "Manage hosts (1 active agency per host), process transfers with historical preservation, and track monthly diamonds.",
        badgeText = if (isLeader) "LEVEL 9 • LEADER" else "LEVEL 8 • AGENCY",
        icon = Icons.Default.Groups
      )
    }

    item {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Button(
          onClick = { showCreateAgencyDialog = true },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
          modifier = Modifier.weight(1f).height(48.dp)
        ) { Text("New Agency", fontWeight = FontWeight.Bold, fontSize = 11.5.sp) }

        Button(
          onClick = { showAddHostDialog = true },
          enabled = selectedAgency != null,
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Sky, contentColor = Color.Black),
          modifier = Modifier.weight(1f).height(48.dp).testTag("agency_add_host_button")
        ) { Text("Add Host", fontWeight = FontWeight.Bold, fontSize = 11.5.sp) }

        OutlinedButton(
          onClick = { showTransferDialog = true },
          enabled = agencies.size >= 2,
          border = BorderStroke(1.dp, EnterpriseColors.GoldBorder),
          modifier = Modifier.weight(1f).height(48.dp).testTag("agency_transfer_host_button")
        ) { Text("Transfer", color = EnterpriseColors.GoldBright, fontSize = 11.5.sp) }
      }
    }

    if (agencies.isEmpty()) {
      item {
        Text("No agencies created yet. Tap 'New Agency' to create an agency.", color = EnterpriseColors.TextMuted, fontSize = 12.sp)
      }
    } else {
      item {
        Text("Select Active Agency (${agencies.size})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
      }
      items(agencies, key = { it.id }) { ag ->
        val isSel = selectedAgency?.id == ag.id
        Card(
          colors = CardDefaults.cardColors(containerColor = if (isSel) EnterpriseColors.SurfaceElevated else EnterpriseColors.SurfaceCard),
          border = BorderStroke(1.dp, if (isSel) EnterpriseColors.GoldPrimary else EnterpriseColors.BorderSubtle),
          onClick = { selectedAgency = ag },
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
              Text("${ag.name} (${ag.agencyCode})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
              EnterpriseStatusPill(ag.status, if (ag.status == "ACTIVE") EnterpriseColors.Emerald else EnterpriseColors.GoldPrimary)
            }
            Text("Owner: ${ag.ownerName} • Active Hosts: ${ag.totalMembers} • Diamonds: ${formatCompactNumber(ag.totalMonthlyDiamonds)}", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
              OutlinedButton(
                onClick = {
                  selectedAgency = ag
                  scope.launch {
                    val snap = repository.enterprise.getAgencyDetailsSnapshot(ag.id)
                    if (snap != null) detailsSnapshot = snap
                    else Toast.makeText(context, "Unable to load agency details", Toast.LENGTH_SHORT).show()
                  }
                },
                border = BorderStroke(0.9.dp, EnterpriseColors.Sky.copy(alpha = 0.7f)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.heightIn(min = 48.dp).testTag("agency_details_btn_${ag.id}")
              ) {
                Icon(Icons.Default.Visibility, contentDescription = "View Agency Details", tint = EnterpriseColors.Sky, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Agency Details & Live Rooms", color = EnterpriseColors.Sky, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
              }
            }
          }
        }
      }

      if (selectedAgency != null) {
        item {
          Text("Active Hosts in ${selectedAgency!!.name} (${members.size})", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        items(members, key = { "${it.agencyId}:${it.userId}" }) { mem ->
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
                Text("${mem.userName} (MILO ${mem.userLivoId})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("Role: ${mem.roleInAgency} • Status: ${mem.status}", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
              }
              TextButton(
                onClick = {
                  scope.launch {
                    val res = repository.enterprise.removeHostFromAgency(mem.agencyId, mem.userId, "Removed by ${activePanel.userName}")
                    Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                  }
                }
              ) { Text("Remove", color = EnterpriseColors.Crimson, fontSize = 11.sp) }
            }
          }
        }
      }
    }
  }

  if (showCreateAgencyDialog) {
    CreateAgencyDialog(
      defaultBdId = null,
      onDismiss = { showCreateAgencyDialog = false },
      onCreate = { name, code, ownerId, desc, days ->
        scope.launch {
          val res = repository.enterprise.createOrApproveAgency(name, code, ownerId, null, desc, days)
          res.onSuccess {
            showCreateAgencyDialog = false
            selectedAgency = it
            Toast.makeText(context, "Created ${it.name}", Toast.LENGTH_SHORT).show()
          }.onFailure {
            Toast.makeText(context, it.message ?: "Error", Toast.LENGTH_LONG).show()
          }
        }
      }
    )
  }

  if (showAddHostDialog && selectedAgency != null) {
    var hostLivoText by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showAddHostDialog = false },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Add Host to ${selectedAgency!!.name}", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold) },
      text = {
        OutlinedTextField(
          value = hostLivoText,
          onValueChange = { hostLivoText = it.filter { c -> c.isDigit() } },
          label = { Text("Host Registered MILO ID") },
          colors = enterpriseTextFieldColors(),
          modifier = Modifier.fillMaxWidth()
        )
      },
      confirmButton = {
        Button(
          onClick = {
            val lId = hostLivoText.toLongOrNull() ?: return@Button
            scope.launch {
              val res = repository.enterprise.addHostToAgency(selectedAgency!!.id, lId)
              res.onSuccess {
                showAddHostDialog = false
                Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
              }.onFailure {
                Toast.makeText(context, it.message ?: "Error", Toast.LENGTH_LONG).show()
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black)
        ) { Text("Add Host") }
      },
      dismissButton = {
        TextButton(onClick = { showAddHostDialog = false }) { Text("Cancel", color = EnterpriseColors.TextMuted) }
      }
    )
  }

  if (showTransferDialog && agencies.size >= 2) {
    var hostLivoText by remember { mutableStateOf("") }
    var targetAgencyId by remember { mutableStateOf(agencies.last().id) }
    var reason by remember { mutableStateOf("Host transfer approved") }
    AlertDialog(
      onDismissRequest = { showTransferDialog = false },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Transfer Host Between Agencies", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = hostLivoText, onValueChange = { hostLivoText = it.filter { c -> c.isDigit() } }, label = { Text("Host MILO ID") }, colors = enterpriseTextFieldColors())
          Text("Target Agency:", color = EnterpriseColors.GoldBright, fontSize = 12.sp, fontWeight = FontWeight.Bold)
          agencies.forEach { ag ->
            Row(verticalAlignment = Alignment.CenterVertically) {
              RadioButton(selected = targetAgencyId == ag.id, onClick = { targetAgencyId = ag.id })
              Text("${ag.name} (${ag.agencyCode})", color = EnterpriseColors.TextMain, fontSize = 12.sp)
            }
          }
          OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Transfer Reason") }, colors = enterpriseTextFieldColors())
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val lId = hostLivoText.toLongOrNull() ?: return@Button
            scope.launch {
              val res = repository.enterprise.transferHostToAgency(lId, targetAgencyId, reason)
              res.onSuccess {
                showTransferDialog = false
                Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
              }.onFailure {
                Toast.makeText(context, it.message ?: "Error", Toast.LENGTH_LONG).show()
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black)
        ) { Text("Confirm Transfer") }
      },
      dismissButton = {
        TextButton(onClick = { showTransferDialog = false }) { Text("Cancel", color = EnterpriseColors.TextMuted) }
      }
    )
  }

  detailsSnapshot?.let { snap ->
    var memberSearch by remember(snap.agency.id) { mutableStateOf("") }
    val filteredMembers = remember(snap.members, memberSearch) {
      val q = memberSearch.trim()
      if (q.isBlank()) snap.members
      else snap.members.filter {
        it.userName.contains(q, true) || it.userLivoId.toString().contains(q)
      }
    }
    AlertDialog(
      onDismissRequest = { detailsSnapshot = null },
      containerColor = EnterpriseColors.SurfaceCard,
      title = {
        Column {
          Text("${snap.agency.name} (Code: ${snap.agency.agencyCode})", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 16.sp)
          Text("Owner: ${snap.agency.ownerName} • Hosts: ${snap.members.size} • Live Rooms: ${snap.liveRoomsSorted.size}", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
        }
      },
      text = {
        LazyColumn(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.heightIn(max = 420.dp).fillMaxWidth()
        ) {
          item {
            Text("Live Agency Rooms (By Active Listeners)", color = EnterpriseColors.Emerald, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
          }
          if (snap.liveRoomsSorted.isEmpty()) {
            item {
              Text("No active live rooms from agency members right now.", color = EnterpriseColors.TextMuted, fontSize = 11.5.sp)
            }
          } else {
            items(snap.liveRoomsSorted, key = { it.id }) { room ->
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = EnterpriseColors.SurfaceElevated,
                border = BorderStroke(0.8.dp, EnterpriseColors.Emerald.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                  modifier = Modifier.padding(10.dp)
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text("${room.title} (#${room.roomNumber})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    Text("Host: ${room.ownerName}", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
                  }
                  EnterpriseStatusPill("${room.listenersCount} Live", EnterpriseColors.Emerald)
                }
              }
            }
          }

          item {
            Spacer(modifier = Modifier.height(4.dp))
            Text("Agency Members (${filteredMembers.size}/${snap.members.size})", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedTextField(
              value = memberSearch,
              onValueChange = { memberSearch = it },
              label = { Text("Search host by name or MILO ID") },
              leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search hosts") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("agency_details_member_search")
            )
          }
          if (filteredMembers.isEmpty()) {
            item {
              Text("No matching members found.", color = EnterpriseColors.TextMuted, fontSize = 11.5.sp)
            }
          } else {
            items(filteredMembers, key = { "${it.agencyId}_${it.userId}" }) { m ->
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
                    Text("${m.userName} (ID: ${m.userLivoId})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text("${m.roleInAgency} • ${m.status}", color = EnterpriseColors.TextMuted, fontSize = 10.5.sp)
                  }
                  EnterpriseStatusPill(m.roleInAgency, if (m.roleInAgency == "Owner") EnterpriseColors.GoldPrimary else EnterpriseColors.Sky)
                }
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(
          onClick = { detailsSnapshot = null },
          modifier = Modifier.heightIn(min = 48.dp)
        ) {
          Text("Close", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold)
        }
      }
    )
  }
}

@Composable
private fun AgencySummaryCard(
  agency: AgencyEntity,
  canApprove: Boolean,
  onApprove: () -> Unit,
  onSuspend: () -> Unit
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
    border = BorderStroke(0.8.dp, EnterpriseColors.BorderSubtle),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        Column {
          Text("${agency.name} (${agency.agencyCode})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          Text("Owner: ${agency.ownerName} (ID: ${agency.ownerLivoId}) • BD: ${agency.bdId ?: "DIRECT"}", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
        }
        EnterpriseStatusPill(agency.status, if (agency.status == "ACTIVE") EnterpriseColors.Emerald else EnterpriseColors.GoldPrimary)
      }
      Text("Members: ${agency.totalMembers} • Diamonds: ${formatCompactNumber(agency.totalMonthlyDiamonds)} • Expires: ${formatEnterpriseDate(agency.expiresAt)}", color = EnterpriseColors.Sky, fontSize = 11.sp)
      if (canApprove) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          if (agency.status == "PENDING") {
            Button(onClick = onApprove, colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Emerald)) {
              Text("Approve", fontSize = 11.sp)
            }
          }
          OutlinedButton(onClick = onSuspend) {
            Text(if (agency.status == "ACTIVE") "Suspend" else "Activate", fontSize = 11.sp, color = EnterpriseColors.GoldBright)
          }
        }
      }
    }
  }
}

@Composable
private fun CreateAgencyDialog(
  defaultBdId: String?,
  onDismiss: () -> Unit,
  onCreate: (String, String, Long, String, Int) -> Unit
) {
  var name by remember { mutableStateOf("") }
  var code by remember { mutableStateOf("") }
  var ownerLivo by remember { mutableStateOf("") }
  var desc by remember { mutableStateOf("") }
  var validity by remember { mutableStateOf("-1") }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = EnterpriseColors.SurfaceCard,
    title = { Text("Create / Register Agency", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Agency Name") }, colors = enterpriseTextFieldColors())
        OutlinedTextField(value = code, onValueChange = { code = it.filter(Char::isDigit).take(5) }, label = { Text("5-Digit Agency Code (e.g. 48291)") }, colors = enterpriseTextFieldColors())
        OutlinedTextField(value = ownerLivo, onValueChange = { ownerLivo = it.filter { c -> c.isDigit() } }, label = { Text("Agency Owner MILO ID") }, colors = enterpriseTextFieldColors())
        OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, colors = enterpriseTextFieldColors())
        OutlinedTextField(value = validity, onValueChange = { validity = it }, label = { Text("Validity Days (-1 for Permanent)") }, colors = enterpriseTextFieldColors())
        if (!defaultBdId.isNullOrBlank()) {
          Text("Assigned BD: $defaultBdId", color = EnterpriseColors.GoldBright, fontSize = 11.sp)
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val idLong = ownerLivo.toLongOrNull() ?: return@Button
          if (name.isNotBlank() && code.isNotBlank()) {
            onCreate(name, code, idLong, desc, validity.toIntOrNull() ?: -1)
          }
        },
        colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black)
      ) { Text("Save Agency") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel", color = EnterpriseColors.TextMuted) }
    }
  )
}
