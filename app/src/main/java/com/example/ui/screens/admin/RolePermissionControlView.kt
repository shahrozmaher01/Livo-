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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.components.LivoMediaImage
import com.example.ui.screens.enterprise.*
import kotlinx.coroutines.launch

@Composable
fun RolePermissionControlView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val isSuperOfficial = currentUser?.let { it.isSuperOfficialAdmin() || it.role == UserRole.OFFICIAL } == true

  val allPerms by repository.roleAssets.observeAllRolePermissions().collectAsState(initial = emptyList())
  val assistantAccounts by repository.roleAssets.observeAllAssistantOfficials().collectAsState(initial = emptyList())
  val activityLogs by repository.roleAssets.observeAllRoleActivityLogs().collectAsState(initial = emptyList())

  var selectedRole by remember { mutableStateOf(RoleAssetTarget.ASSISTANT_OFFICIAL) }
  val activeConfig = remember(allPerms, selectedRole) {
    allPerms.firstOrNull { it.roleKey == selectedRole.key }
      ?: RolePermissionConfigEntity(roleKey = selectedRole.key)
  }

  // Appoint Assistant Official form
  var grantLivoInput by remember { mutableStateOf("") }
  var dailyLimitInput by remember { mutableStateOf("25") }
  var maxVipInput by remember { mutableStateOf("3") }
  var grantDaysInput by remember { mutableStateOf("-1") }

  if (!isSuperOfficial) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.fillMaxSize().background(EnterpriseColors.BgDark).padding(24.dp)
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Default.Lock, contentDescription = null, tint = EnterpriseColors.Crimson, modifier = Modifier.size(36.dp))
        Text("Restricted to Super Official Admin", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text("No role can elevate its own permissions.", color = EnterpriseColors.TextMuted, fontSize = 12.sp)
      }
    }
    return
  }

  LazyColumn(
    contentPadding = PaddingValues(12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier
      .fillMaxSize()
      .background(EnterpriseColors.BgDark)
      .testTag("role_permission_control_view")
  ) {
    // 1. Appoint / Manage Assistant Officials
    item {
      Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(0.9.dp, Color(0xFFA855F7).copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            "Assistant Official Accounts (${assistantAccounts.count { it.status == "ACTIVE" }} Active)",
            color = EnterpriseColors.GoldBright,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
          )
          OutlinedTextField(
            value = grantLivoInput,
            onValueChange = { grantLivoInput = it.filter { ch -> ch.isDigit() } },
            label = { Text("User Livo ID") },
            colors = enterpriseTextFieldColors(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("grant_assistant_livo_input")
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = dailyLimitInput,
              onValueChange = { dailyLimitInput = it.filter { ch -> ch.isDigit() } },
              label = { Text("Daily Limit") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = maxVipInput,
              onValueChange = { maxVipInput = it.filter { ch -> ch.isDigit() } },
              label = { Text("Max VIP (0-7)") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = grantDaysInput,
              onValueChange = { grantDaysInput = it },
              label = { Text("Days (-1)") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
          }
          Button(
            onClick = {
              val id = grantLivoInput.toLongOrNull()
              if (id == null) {
                Toast.makeText(context, "Enter a valid numeric Livo ID", Toast.LENGTH_SHORT).show()
                return@Button
              }
              scope.launch {
                val res = repository.roleAssets.assignAssistantOfficialByLivoId(
                  livoId = id,
                  dailySendLimit = dailyLimitInput.toIntOrNull() ?: 25,
                  maxVipLevel = (maxVipInput.toIntOrNull() ?: 3).coerceIn(0, 7),
                  durationDays = grantDaysInput.toIntOrNull() ?: -1
                )
                res.onSuccess {
                  grantLivoInput = ""
                  Toast.makeText(context, "Appointed ${it.userName} as Assistant Official", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                  Toast.makeText(context, err.message ?: "Failed", Toast.LENGTH_LONG).show()
                }
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFA855F7), contentColor = Color.White),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("grant_assistant_btn")
          ) {
            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Grant Assistant Official Role", fontWeight = FontWeight.Bold)
          }
        }
      }
    }

    if (assistantAccounts.isNotEmpty()) {
      items(assistantAccounts, key = { it.userId }) { acc ->
        Card(
          shape = RoundedCornerShape(12.dp),
          colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
          border = BorderStroke(0.7.dp, if (acc.status == "ACTIVE") Color(0xFFA855F7) else EnterpriseColors.BorderSubtle),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(12.dp)
          ) {
            LivoMediaImage(
              model = acc.userAvatar,
              contentDescription = acc.userName,
              modifier = Modifier.size(40.dp).clip(CircleShape)
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(acc.userName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
              Text(
                "ID ${acc.userLivoId} • Limit ${acc.dailySendLimit}/d • VIP ≤${acc.maxVipLevel} • ${acc.status}",
                color = EnterpriseColors.TextMuted,
                fontSize = 10.5.sp
              )
            }
            TextButton(
              onClick = {
                val nextStatus = if (acc.status == "ACTIVE") "SUSPENDED" else "ACTIVE"
                scope.launch {
                  val res = repository.roleAssets.updateAssistantOfficialStatus(acc.userId, nextStatus)
                  Toast.makeText(context, res.fold({ "Updated to $nextStatus" }, { it.message ?: "Failed" }), Toast.LENGTH_SHORT).show()
                }
              },
              modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
              Text(
                if (acc.status == "ACTIVE") "Suspend" else "Activate",
                color = if (acc.status == "ACTIVE") EnterpriseColors.Crimson else Color(0xFF34D399),
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
              )
            }
          }
        }
      }
    }

    // 2. Role Permission Matrix (8 independent switches per role)
    item {
      Text("Role Permissions Matrix", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
      Spacer(modifier = Modifier.height(6.dp))
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(RoleAssetTarget.entries, key = { it.key }) { role ->
          FilterChip(
            selected = selectedRole == role,
            onClick = { selectedRole = role },
            label = { Text(role.displayName, fontSize = 11.sp) },
            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("perm_role_chip_${role.key}")
          )
        }
      }
    }

    item {
      Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(0.8.dp, Color(selectedRole.accentColorHex).copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            "${selectedRole.displayName} Permissions",
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
          )
          Text(
            "All changes sync to Firestore /role_permissions/${selectedRole.key}",
            color = EnterpriseColors.TextMuted,
            fontSize = 10.5.sp
          )
          Spacer(modifier = Modifier.height(4.dp))

          fun toggle(update: RolePermissionConfigEntity.() -> RolePermissionConfigEntity) {
            scope.launch {
              val res = repository.roleAssets.updateRolePermissions(activeConfig.update())
              res.onFailure { err ->
                Toast.makeText(context, err.message ?: "Permission update failed", Toast.LENGTH_SHORT).show()
              }
            }
          }

          PermSwitchRow("Create Decorations", activeConfig.canCreateAssets, "perm_create_assets") {
            toggle { copy(canCreateAssets = it) }
          }
          PermSwitchRow("Publish Decorations", activeConfig.canPublishAssets, "perm_publish_assets") {
            toggle { copy(canPublishAssets = it) }
          }
          PermSwitchRow("Send Decorations", activeConfig.canSendAssets, "perm_send_assets") {
            toggle { copy(canSendAssets = it) }
          }
          PermSwitchRow("Send Gifts", activeConfig.canSendGifts, "perm_send_gifts") {
            toggle { copy(canSendGifts = it) }
          }
          PermSwitchRow("Send VIP", activeConfig.canSendVip, "perm_send_vip") {
            toggle { copy(canSendVip = it) }
          }
          PermSwitchRow("Manage Users", activeConfig.canManageUsers, "perm_manage_users") {
            toggle { copy(canManageUsers = it) }
          }
          PermSwitchRow("View Reports", activeConfig.canViewReports, "perm_view_reports") {
            toggle { copy(canViewReports = it) }
          }
          PermSwitchRow("Access Store", activeConfig.canAccessStore, "perm_access_store") {
            toggle { copy(canAccessStore = it) }
          }
        }
      }
    }

    // 3. Recent Role Activity Audit Log
    if (activityLogs.isNotEmpty()) {
      item {
        Text("Recent Role Activity Logs", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
      }
      items(activityLogs.take(20), key = { it.logId }) { log ->
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = EnterpriseColors.SurfaceCard,
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(10.dp)) {
            Text(log.summary, color = EnterpriseColors.TextMain, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text("${log.actorName} (${log.actorRole}) • ${log.action}", color = EnterpriseColors.TextMuted, fontSize = 10.sp)
          }
        }
      }
    }
  }
}

@Composable
private fun PermSwitchRow(
  label: String,
  checked: Boolean,
  tag: String,
  onCheckedChange: (Boolean) -> Unit
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
  ) {
    Text(label, color = EnterpriseColors.TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(tag)
    )
  }
}
