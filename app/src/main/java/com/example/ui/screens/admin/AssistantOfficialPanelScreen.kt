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
import com.example.data.repository.LivoRepository
import com.example.ui.components.LivoMediaImage
import com.example.ui.screens.enterprise.*
import kotlinx.coroutines.launch

@Composable
fun AssistantOfficialPanelScreen(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val userId = currentUser?.id.orEmpty()
  val isSuperOfficial = currentUser?.let { it.isSuperOfficialAdmin() || it.role == UserRole.OFFICIAL } == true

  val myAccount by repository.roleAssets.observeAssistantOfficialAccount(userId).collectAsState(initial = null)
  val permConfig by repository.roleAssets.observeRolePermission(RoleAssetTarget.ASSISTANT_OFFICIAL.key).collectAsState(initial = null)
  val isActiveRole = isSuperOfficial || (currentUser?.role == UserRole.ASSISTANT_OFFICIAL && (myAccount == null || myAccount?.status == "ACTIVE"))

  if (!isActiveRole) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .fillMaxSize()
        .background(EnterpriseColors.BgDark)
        .padding(24.dp)
        .testTag("assistant_official_access_denied")
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Default.Lock, contentDescription = null, tint = EnterpriseColors.Crimson, modifier = Modifier.size(40.dp))
        Text("Assistant Official Access Required", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text(
          "This panel is restricted to active Assistant Official accounts assigned by Super Official Admin.",
          color = EnterpriseColors.TextMuted,
          fontSize = 12.sp
        )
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
  val assistantAssets by repository.roleAssets.observeRoleAssets(RoleAssetTarget.ASSISTANT_OFFICIAL.key).collectAsState(initial = emptyList())
  val deliveryHistory by repository.roleAssets.observeDeliveryHistoryForRole(RoleAssetTarget.ASSISTANT_OFFICIAL.key).collectAsState(initial = emptyList())
  val reports by repository.observeReports().collectAsState(initial = emptyList())
  val requests by repository.enterprise.observeWorkflowRequests().collectAsState(initial = emptyList())
  val activityLogs by repository.roleAssets.observeRoleActivityLogsForRole(RoleAssetTarget.ASSISTANT_OFFICIAL.key).collectAsState(initial = emptyList())
  val gifts by repository.giftEngine.observeAllGifts().collectAsState(initial = emptyList())

  var selectedTab by remember { mutableStateOf(0) }
  val tabs = listOf("Dashboard", "Decorations", "Users & Send", "Reports & Tasks", "History")

  // Users & Send state
  var searchLivoId by remember { mutableStateOf("") }
  var selectedGiftId by remember { mutableStateOf("") }
  var vipLevelToSend by remember { mutableStateOf("1") }
  var vipDaysToSend by remember { mutableStateOf("30") }

  val maxVipAllowed = if (isSuperOfficial) 7 else (myAccount?.maxVipLevel ?: perms.maxVipGiftLevel).coerceIn(0, 7)

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(EnterpriseColors.BgDark)
      .testTag("assistant_official_panel")
  ) {
    ScrollableTabRow(
      selectedTabIndex = selectedTab,
      containerColor = EnterpriseColors.SurfaceSidebar,
      contentColor = Color(0xFFA855F7),
      edgePadding = 8.dp
    ) {
      tabs.forEachIndexed { idx, title ->
        Tab(
          selected = selectedTab == idx,
          onClick = { selectedTab = idx },
          text = { Text(title, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
          modifier = Modifier.testTag("assistant_panel_tab_$idx")
        )
      }
    }

    when (selectedTab) {
      // 1. Dashboard
      0 -> LazyColumn(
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
            }
          }
        }

        item {
          val pendingReqs = requests.count { it.status == "PENDING" }
          val activeUsersCount = allUsers.count { it.isOnline }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            AssistantKpiCard("Assigned Users", "${allUsers.size}", Color(0xFFA855F7), Modifier.weight(1f))
            AssistantKpiCard("Frames & Decors", "${assistantAssets.size}", EnterpriseColors.GoldBright, Modifier.weight(1f))
          }
          Spacer(modifier = Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            AssistantKpiCard("Sent Assets", "${deliveryHistory.size}", EnterpriseColors.Sky, Modifier.weight(1f))
            AssistantKpiCard("Pending Tasks", "$pendingReqs", EnterpriseColors.Crimson, Modifier.weight(1f))
          }
          Spacer(modifier = Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            AssistantKpiCard("Active Users", "$activeUsersCount", Color(0xFF34D399), Modifier.weight(1f))
            AssistantKpiCard("Open Reports", "${reports.count { it.status == "PENDING" }}", Color(0xFFF59E0B), Modifier.weight(1f))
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
          items(activityLogs.take(15), key = { it.logId }) { log ->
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

      // 2. Assistant Official Decorations (STRICTLY locked to ASSISTANT_OFFICIAL role)
      1 -> RoleBasedAssetStudioView(
        repository = repository,
        lockedTargetRole = RoleAssetTarget.ASSISTANT_OFFICIAL,
        initialSubTab = 0
      )

      // 3. Users, Gifts & VIP Send
      2 -> {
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
              label = { Text("Search User by Livo ID") },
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
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  modifier = Modifier.padding(12.dp)
                ) {
                  LivoMediaImage(
                    model = targetUser.avatarUrl,
                    contentDescription = targetUser.nickname,
                    modifier = Modifier.size(48.dp).clip(CircleShape)
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(targetUser.nickname, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("ID ${targetUser.livoId} • Role: ${targetUser.role.displayName}", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
                    Text("Lv.${targetUser.level} • Wealth ${targetUser.wealthScore} • Charm ${targetUser.charmScore}", color = EnterpriseColors.GoldBright, fontSize = 10.5.sp)
                  }
                }
              }
            }

            // Send Authorized Gift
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

            // Send VIP Benefit (strictly capped by maxVipAllowed!)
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
          }
        }
      }

      // 4. Reports & Assigned Tasks / Requests
      3 -> LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
      ) {
        if (!perms.canViewReports) {
          item {
            Text("Reports access is disabled by Super Official Admin.", color = EnterpriseColors.Crimson, fontSize = 12.sp)
          }
        } else {
          item {
            Text("User Reports (${reports.size})", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
          }
          items(reports.take(30), key = { it.id }) { rpt ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = EnterpriseColors.SurfaceCard,
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text("${rpt.reason} • ${rpt.status}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text(rpt.details, color = EnterpriseColors.TextMuted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
              }
            }
          }
          item {
            Spacer(modifier = Modifier.height(6.dp))
            Text("Assigned Tasks / Requests (${requests.size})", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
          }
          items(requests.take(30), key = { it.id }) { req ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = EnterpriseColors.SurfaceCard,
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text("${req.requestType} • ${req.status}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("By ${req.requesterName} • ${req.reviewNotes.ifBlank { req.targetLabel }}", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
              }
            }
          }
        }
      }

      // 5. Delivery History
      else -> RoleBasedAssetStudioView(
        repository = repository,
        lockedTargetRole = RoleAssetTarget.ASSISTANT_OFFICIAL,
        initialSubTab = 2
      )
    }
  }
}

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
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(value, color = accent, fontWeight = FontWeight.Black, fontSize = 20.sp)
      Text(label, color = EnterpriseColors.TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}
