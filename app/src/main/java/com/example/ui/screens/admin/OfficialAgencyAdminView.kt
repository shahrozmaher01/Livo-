package com.example.ui.screens.admin

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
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
import com.example.data.model.AgencyEntity
import com.example.data.repository.AgencyLevelConfig
import com.example.data.repository.LivoRepository
import com.example.ui.screens.enterprise.EnterpriseColors
import com.example.ui.screens.enterprise.enterpriseTextFieldColors
import kotlinx.coroutines.launch

@Composable
fun OfficialAgencyAdminView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val agencies by repository.observeAgencies().collectAsState(initial = emptyList())
  val allRooms by repository.activeRooms.collectAsState(initial = emptyList())
  val allUsers by repository.observeAllUsers().collectAsState(initial = emptyList())
  val levels by repository.agencyLevels.levelConfigs.collectAsState()
  val progressMap by repository.agencyLevels.progressMap.collectAsState()
  val settings by repository.agencyLevels.settings.collectAsState()
  val expHistory by repository.agencyLevels.expTransactions.collectAsState()

  var subTab by remember { mutableIntStateOf(0) } // 0=Config, 1=Levels, 2=EXP, 3=Limits, 4=Rooms

  Column(modifier = Modifier.fillMaxSize()) {
    ScrollableTabRow(
      selectedTabIndex = subTab,
      containerColor = EnterpriseColors.SurfaceSidebar,
      contentColor = EnterpriseColors.GoldBright
    ) {
      listOf("Config", "Levels", "EXP Settings", "Limits", "Rooms").forEachIndexed { idx, label ->
        Tab(
          selected = subTab == idx,
          onClick = { subTab = idx },
          text = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
          modifier = Modifier.testTag("agency_admin_subtab_$idx")
        )
      }
    }

    when (subTab) {
      0 -> {
        var selectedAgency by remember { mutableStateOf<AgencyEntity?>(null) }
        var adjExpInput by remember { mutableStateOf("") }
        var adjReason by remember { mutableStateOf("") }
        LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
          item {
            Text("Registered Agencies (${agencies.size})", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          }
          items(agencies, key = { it.id }) { ag ->
            val prog = progressMap[ag.id]
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
              border = BorderStroke(0.8.dp, EnterpriseColors.GoldBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(12.dp)) {
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text("${ag.countryFlag} ${ag.name}", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("Code: ${ag.agencyCode} • Leader: ${ag.ownerName} (ID: ${ag.ownerLivoId})", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
                    Text("Lv.${prog?.currentLevel ?: 1} • EXP: ${String.format("%,d", prog?.currentExp ?: 0L)} • Members: ${ag.totalMembers}", color = EnterpriseColors.GoldBright, fontSize = 11.sp)
                  }
                  TextButton(onClick = { selectedAgency = ag }) {
                    Text("Adjust EXP", color = Color(0xFF6EE7B7), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                  }
                }
              }
            }
          }
        }
        selectedAgency?.let { ag ->
          AlertDialog(
            onDismissRequest = { selectedAgency = null },
            containerColor = EnterpriseColors.SurfaceCard,
            title = { Text("Adjust EXP — ${ag.name}", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold) },
            text = {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = adjExpInput, onValueChange = { adjExpInput = it }, label = { Text("EXP Delta (+/-)") }, colors = enterpriseTextFieldColors(), singleLine = true)
                OutlinedTextField(value = adjReason, onValueChange = { adjReason = it }, label = { Text("Audit Reason") }, colors = enterpriseTextFieldColors())
              }
            },
            confirmButton = {
              Button(onClick = {
                val actor = currentUser ?: return@Button
                val delta = adjExpInput.toLongOrNull() ?: return@Button
                scope.launch {
                  val res = repository.agencyLevels.adminAdjustExp(repository, actor, ag, delta, adjReason)
                  Toast.makeText(context, res.fold({ "Updated! Total EXP: ${it.currentExp} (Lv.${it.currentLevel})" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                  selectedAgency = null
                  adjExpInput = ""
                  adjReason = ""
                }
              }) { Text("Apply EXP") }
            },
            dismissButton = { TextButton(onClick = { selectedAgency = null }) { Text("Cancel") } }
          )
        }
      }
      1 -> {
        var editingLevel by remember { mutableStateOf<AgencyLevelConfig?>(null) }
        LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
          item {
            Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
              Text("Editable Agency Levels (${levels.size})", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
              Button(onClick = {
                val nextNum = (levels.maxOfOrNull { it.level } ?: 0) + 1
                editingLevel = AgencyLevelConfig(nextNum, "Tier $nextNum", nextNum * 100_000L, "🏅", "", true, true)
              }) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Level", fontSize = 11.sp)
              }
            }
          }
          items(levels, key = { it.level }) { lvl ->
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
              border = BorderStroke(0.7.dp, EnterpriseColors.BorderSubtle),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.padding(12.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("${lvl.badgeIcon} Lv.${lvl.level} — ${lvl.name}", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                  Text("Required EXP: ${String.format("%,d", lvl.requiredExp)} • ${if (lvl.enabled) "Enabled" else "Disabled"}", color = EnterpriseColors.GoldBright, fontSize = 11.sp)
                  if (lvl.benefits.isNotBlank()) Text(lvl.benefits, color = EnterpriseColors.TextMuted, fontSize = 10.5.sp)
                }
                TextButton(onClick = { editingLevel = lvl }) { Text("Edit", fontSize = 11.sp) }
                if (lvl.level > 1) {
                  IconButton(onClick = {
                    val actor = currentUser ?: return@IconButton
                    scope.launch {
                      val res = repository.agencyLevels.deleteLevelConfig(actor, lvl.level)
                      Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                    }
                  }) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete Level", tint = Color(0xFFF43F5E), modifier = Modifier.size(18.dp))
                  }
                }
              }
            }
          }
        }
        editingLevel?.let { lvl ->
          var name by remember(lvl.level) { mutableStateOf(lvl.name) }
          var reqExp by remember(lvl.level) { mutableStateOf(lvl.requiredExp.toString()) }
          var badge by remember(lvl.level) { mutableStateOf(lvl.badgeIcon) }
          var benefits by remember(lvl.level) { mutableStateOf(lvl.benefits) }
          var enabled by remember(lvl.level) { mutableStateOf(lvl.enabled) }
          var notify by remember(lvl.level) { mutableStateOf(lvl.notifyOnUpgrade) }
          AlertDialog(
            onDismissRequest = { editingLevel = null },
            containerColor = EnterpriseColors.SurfaceCard,
            title = { Text("Edit Agency Lv.${lvl.level}", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold) },
            text = {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Level Name") }, colors = enterpriseTextFieldColors())
                OutlinedTextField(value = reqExp, onValueChange = { reqExp = it.filter(Char::isDigit) }, label = { Text("Required EXP") }, colors = enterpriseTextFieldColors())
                OutlinedTextField(value = badge, onValueChange = { badge = it }, label = { Text("Badge Emoji/Icon") }, colors = enterpriseTextFieldColors())
                OutlinedTextField(value = benefits, onValueChange = { benefits = it }, label = { Text("Level Benefits") }, colors = enterpriseTextFieldColors())
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                  Text("Enabled", color = EnterpriseColors.TextMain, fontSize = 12.sp)
                  Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                  Text("Notify on Level-Up", color = EnterpriseColors.TextMain, fontSize = 12.sp)
                  Switch(checked = notify, onCheckedChange = { notify = it })
                }
              }
            },
            confirmButton = {
              Button(onClick = {
                val actor = currentUser ?: return@Button
                scope.launch {
                  val res = repository.agencyLevels.saveLevelConfig(
                    actor,
                    lvl.copy(name = name, requiredExp = reqExp.toLongOrNull() ?: 0L, badgeIcon = badge, benefits = benefits, enabled = enabled, notifyOnUpgrade = notify)
                  )
                  Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                  editingLevel = null
                }
              }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingLevel = null }) { Text("Cancel") } }
          )
        }
      }
      2 -> {
        var autoExp by remember(settings) { mutableStateOf(settings.autoExpEnabled) }
        var rate by remember(settings) { mutableStateOf(settings.expPerCoinReceived.toString()) }
        var dailyLimit by remember(settings) { mutableStateOf(settings.dailyExpLimitPerAgency.toString()) }
        var hostsContribute by remember(settings) { mutableStateOf(settings.hostsContributeExp) }
        var ownerContributes by remember(settings) { mutableStateOf(settings.ownerContributesExp) }
        LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
          item {
            Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(14.dp)) {
                Text("Agency EXP Calculation Rules", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                  Text("Auto EXP Calculation", color = EnterpriseColors.TextMain, fontSize = 12.5.sp)
                  Switch(checked = autoExp, onCheckedChange = { autoExp = it })
                }
                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                  Text("Hosts Contribute EXP", color = EnterpriseColors.TextMain, fontSize = 12.5.sp)
                  Switch(checked = hostsContribute, onCheckedChange = { hostsContribute = it })
                }
                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                  Text("Owner Activity Contributes EXP", color = EnterpriseColors.TextMain, fontSize = 12.5.sp)
                  Switch(checked = ownerContributes, onCheckedChange = { ownerContributes = it })
                }
                OutlinedTextField(value = rate, onValueChange = { rate = it }, label = { Text("EXP per Verified Coin Received") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = dailyLimit, onValueChange = { dailyLimit = it.filter(Char::isDigit) }, label = { Text("Daily EXP Limit per Agency") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                  val actor = currentUser ?: return@Button
                  scope.launch {
                    val res = repository.agencyLevels.saveSettings(
                      actor,
                      settings.copy(
                        autoExpEnabled = autoExp,
                        expPerCoinReceived = rate.toDoubleOrNull() ?: 1.0,
                        dailyExpLimitPerAgency = dailyLimit.toLongOrNull() ?: 5_000_000L,
                        hostsContributeExp = hostsContribute,
                        ownerContributesExp = ownerContributes
                      )
                    )
                    Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                  }
                }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                  Text("Save EXP Settings", fontWeight = FontWeight.Bold)
                }
              }
            }
          }
          item { Text("Recent EXP Transactions (${expHistory.size})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
          items(expHistory.take(40), key = { it.txId }) { tx ->
            Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
              Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.padding(10.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("${tx.source} • ${tx.note}", color = EnterpriseColors.TextMain, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                  Text("Actor: ${tx.actorName} • Ref: ${tx.referenceTxId}", color = EnterpriseColors.TextMuted, fontSize = 10.sp)
                }
                Text("${if (tx.expDelta >= 0) "+" else ""}${String.format("%,d", tx.expDelta)} EXP", color = if (tx.expDelta >= 0) Color(0xFF6EE7B7) else Color(0xFFF43F5E), fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
              }
            }
          }
        }
      }
      3 -> {
        var maxMembers by remember(settings) { mutableStateOf(settings.maxAgencyMembers.toString()) }
        var maxHosts by remember(settings) { mutableStateOf(settings.maxAgencyHosts.toString()) }
        var minJoinLvl by remember(settings) { mutableStateOf(settings.minUserLevelToJoin.toString()) }
        var minHostLvl by remember(settings) { mutableStateOf(settings.minUserLevelToHost.toString()) }
        var allowMulti by remember(settings) { mutableStateOf(settings.allowMultiAgencyMembership) }
        var requireApproval by remember(settings) { mutableStateOf(settings.requireApprovalToJoin) }
        var ownerCanInvite by remember(settings) { mutableStateOf(settings.ownersCanInviteMembers) }
        LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
          item {
            Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(14.dp)) {
                Text("Agency Member & Host Limits", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                OutlinedTextField(value = maxMembers, onValueChange = { maxMembers = it.filter(Char::isDigit) }, label = { Text("Max Agency Members") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = maxHosts, onValueChange = { maxHosts = it.filter(Char::isDigit) }, label = { Text("Max Agency Hosts") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = minJoinLvl, onValueChange = { minJoinLvl = it.filter(Char::isDigit) }, label = { Text("Min User Level to Join") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = minHostLvl, onValueChange = { minHostLvl = it.filter(Char::isDigit) }, label = { Text("Min User Level to Host") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                  Text("Allow Multi-Agency Membership", color = EnterpriseColors.TextMain, fontSize = 12.sp)
                  Switch(checked = allowMulti, onCheckedChange = { allowMulti = it })
                }
                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                  Text("Require Membership Approval", color = EnterpriseColors.TextMain, fontSize = 12.sp)
                  Switch(checked = requireApproval, onCheckedChange = { requireApproval = it })
                }
                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                  Text("Owners Can Invite Members", color = EnterpriseColors.TextMain, fontSize = 12.sp)
                  Switch(checked = ownerCanInvite, onCheckedChange = { ownerCanInvite = it })
                }
                Button(onClick = {
                  val actor = currentUser ?: return@Button
                  scope.launch {
                    val res = repository.agencyLevels.saveSettings(
                      actor,
                      settings.copy(
                        maxAgencyMembers = maxMembers.toIntOrNull() ?: 100,
                        maxAgencyHosts = maxHosts.toIntOrNull() ?: 50,
                        minUserLevelToJoin = minJoinLvl.toIntOrNull() ?: 1,
                        minUserLevelToHost = minHostLvl.toIntOrNull() ?: 1,
                        allowMultiAgencyMembership = allowMulti,
                        requireApprovalToJoin = requireApproval,
                        ownersCanInviteMembers = ownerCanInvite
                      )
                    )
                    Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                  }
                }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                  Text("Save Limits & Permissions", fontWeight = FontWeight.Bold)
                }
              }
            }
          }
        }
      }
      else -> {
        LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
          item {
            Text("Agency Rooms Overview (Owner Pinned First)", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          }
          items(agencies, key = { it.id }) { ag ->
            val members by repository.enterprise.observeAgencyMembers(ag.id).collectAsState(initial = emptyList())
            val sortedRooms = remember(ag, members, allRooms, allUsers) {
              repository.agencyLevels.buildSortedAgencyRooms(ag, members, allRooms, allUsers)
            }
            Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
              Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(12.dp)) {
                Text("${ag.countryFlag} ${ag.name} (${sortedRooms.size} rooms)", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                sortedRooms.take(6).forEach { r ->
                  Text(
                    "${if (r.isOwnerRoom) "📌 OWNER • " else "• "}${r.room.title} (${r.liveParticipantCount} live • ${if (r.isLive) "LIVE" else "Offline"})",
                    color = if (r.isOwnerRoom) EnterpriseColors.GoldBright else EnterpriseColors.TextMuted,
                    fontSize = 11.sp
                  )
                }
                if (sortedRooms.isEmpty()) Text("No rooms linked to agency hosts yet.", color = EnterpriseColors.TextMuted, fontSize = 10.5.sp)
              }
            }
          }
        }
      }
    }
  }
}
