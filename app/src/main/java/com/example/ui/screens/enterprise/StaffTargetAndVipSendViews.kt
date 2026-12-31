package com.example.ui.screens.enterprise

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WorkspacePremium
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.room.withTransaction
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.components.UserAvatar
import com.example.ui.theme.LivoCyanLight
import com.example.ui.theme.LivoGold
import com.example.ui.theme.SpeakingGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

internal fun maxVipSendLevelForPanelType(panelType: String): Int = when (panelType) {
  PanelType.OFFICIAL.name, PanelType.ASSISTANT_OFFICIAL.name -> 7
  PanelType.MANAGER.name -> 5
  PanelType.SUPER_ADMIN.name -> 4
  PanelType.BD.name, PanelType.BD_LEADER.name -> 2
  else -> 0
}

private fun formatUsd(amount: Double): String =
  "$" + String.format(Locale.US, "%,.2f", amount.coerceAtLeast(0.0))

private fun formatDiamonds(amount: Long): String =
  String.format(Locale.US, "%,d", amount.coerceAtLeast(0L))

private data class StaffMemberWorkRow(
  val user: UserEntity,
  val roleLabel: String,
  val hierarchyLevel: Int,
  val teamMemberCount: Int,
  val totalDiamonds: Long,
  val totalUsdWork: Double,
  val ownDiamonds: Long
)

private suspend fun payStaffSalaryAtomic(
  repository: LivoRepository,
  recipient: UserEntity,
  roleLabel: String,
  targetUsd: Double,
  salaryDiamonds: Long,
  note: String
): Result<Long> = withContext(Dispatchers.IO) {
  val actor = repository.currentUser.value
    ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
  if (actor.role != UserRole.OFFICIAL && !actor.isSuperOfficialAdmin()) {
    return@withContext Result.failure(IllegalStateException("Only Official Admin can pay staff diamond salaries."))
  }
  if (salaryDiamonds <= 0L) {
    return@withContext Result.failure(IllegalArgumentException("Enter a positive Diamond salary amount."))
  }

  val now = System.currentTimeMillis()
  val txId = "SAL-DIA-${UUID.randomUUID().toString().replace("-", "").take(12).uppercase()}"
  var updatedBalance = 0L

  repository.database.withTransaction {
    val existingWallet = repository.database.walletDao().getWallet(recipient.id)
      ?: CoinWalletEntity(userId = recipient.id, balance = 0L, diamondBalance = 0L, updatedAt = now)
    val before = existingWallet.diamondBalance
    val after = before + salaryDiamonds
    updatedBalance = after
    repository.database.walletDao().insertOrUpdateWallet(
      existingWallet.copy(diamondBalance = after, updatedAt = now)
    )
    repository.database.walletDao().insertTransaction(
      CoinTransactionEntity(
        transactionId = txId,
        userId = recipient.id,
        amount = salaryDiamonds,
        balanceBefore = before,
        balanceAfter = after,
        type = "SALARY_DIAMOND",
        referenceId = actor.id,
        description = "Official Salary Paid (${formatUsd(targetUsd)} work) • ${note.ifBlank { roleLabel }}",
        status = "COMPLETED",
        timestamp = now
      )
    )
    repository.database.socialDao().insertNotification(
      NotificationEntity(
        userId = recipient.id,
        title = "Official Salary Received",
        content = "Official paid your $roleLabel salary: ${formatDiamonds(salaryDiamonds)} Diamonds credited for ${formatUsd(targetUsd)} total work.${if (note.isNotBlank()) " Note: $note" else ""} Ref: $txId",
        type = "COIN",
        isRead = false,
        timestamp = now,
        targetType = "PROFILE",
        targetId = recipient.id,
        secondaryId = txId
      )
    )
    repository.database.socialDao().insertAuditLog(
      AuditLogEntity(
        actorId = actor.id,
        actorName = actor.nickname,
        actorRole = actor.role.displayName,
        action = "OFFICIAL_STAFF_SALARY_DIAMONDS",
        targetType = "USER",
        targetId = recipient.id,
        details = "Paid ${formatDiamonds(salaryDiamonds)} Diamonds to ${recipient.nickname} ($roleLabel, ID ${recipient.livoId}) for ${formatUsd(targetUsd)} work. Ref: $txId"
      )
    )
  }

  Result.success(updatedBalance)
}

@Composable
internal fun StaffQuickActionsBar(
  activePanel: EnterprisePanelEntity,
  onOpenVipSend: () -> Unit,
  onOpenTargets: () -> Unit,
  onOpenSalaryPayout: () -> Unit
) {
  val panelType = activePanel.panelType
  val vipCap = maxVipSendLevelForPanelType(panelType)
  val canSeeTargets = panelType in setOf(
    PanelType.OFFICIAL.name,
    PanelType.ASSISTANT_OFFICIAL.name,
    PanelType.MANAGER.name,
    PanelType.SUPER_ADMIN.name,
    PanelType.BD.name,
    PanelType.BD_LEADER.name
  )
  val isOfficial = panelType == PanelType.OFFICIAL.name
  if (vipCap <= 0 && !canSeeTargets && !isOfficial) return

  Surface(
    color = Color(0xFF141933),
    border = BorderStroke(0.6.dp, EnterpriseColors.BorderSubtle),
    modifier = Modifier.fillMaxWidth()
  ) {
    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
      modifier = Modifier.fillMaxWidth()
    ) {
      if (vipCap > 0) {
        item {
          QuickActionChip(
            icon = Icons.Default.WorkspacePremium,
            label = "Send VIP (≤$vipCap)",
            accent = LivoGold,
            testTag = "staff_send_vip_button",
            onClick = onOpenVipSend
          )
        }
      }
      if (canSeeTargets) {
        item {
          QuickActionChip(
            icon = Icons.Default.AttachMoney,
            label = "Target & Work ($)",
            accent = SpeakingGreen,
            testTag = "staff_target_work_button",
            onClick = onOpenTargets
          )
        }
      }
      if (isOfficial) {
        item {
          QuickActionChip(
            icon = Icons.Default.Diamond,
            label = "Pay Salary",
            accent = LivoCyanLight,
            testTag = "official_pay_salary_button",
            onClick = onOpenSalaryPayout
          )
        }
      }
    }
  }
}

@Composable
private fun QuickActionChip(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  accent: Color,
  testTag: String,
  onClick: () -> Unit
) {
  Surface(
    shape = RoundedCornerShape(999.dp),
    color = accent.copy(alpha = 0.16f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
    modifier = Modifier
      .heightIn(min = 48.dp)
      .clip(RoundedCornerShape(999.dp))
      .clickable(onClick = onClick)
      .testTag(testTag)
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
      Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
      Text(
        text = label,
        color = Color.White,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1
      )
    }
  }
}

@Composable
internal fun RoleVipSendDialog(
  activePanel: EnterprisePanelEntity,
  repository: LivoRepository,
  allUsers: List<UserEntity>,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val panelMax = maxVipSendLevelForPanelType(activePanel.panelType).coerceIn(1, 7)
  var targetIdText by remember { mutableStateOf("") }
  var selectedLevel by remember { mutableIntStateOf(1.coerceAtMost(panelMax)) }
  var selectedDays by remember { mutableIntStateOf(30) }
  var reason by remember { mutableStateOf("") }
  var isSending by remember { mutableStateOf(false) }

  val matchedUser = remember(targetIdText, allUsers) {
    val clean = targetIdText.trim().toLongOrNull()
    if (clean != null) allUsers.firstOrNull { it.livoId == clean } else null
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = EnterpriseColors.SurfaceCard,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = LivoGold)
        Column {
          Text("Send VIP", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
          Text(
            text = "${activePanel.panelType.replace('_', ' ')} limit: VIP 1 – VIP $panelMax",
            color = LivoGold,
            fontSize = 11.sp
          )
        }
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
          value = targetIdText,
          onValueChange = { targetIdText = it.filter(Char::isDigit) },
          label = { Text("Recipient MILO ID") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth().testTag("vip_send_id_input")
        )
        if (matchedUser != null) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = SpeakingGreen.copy(alpha = 0.14f),
            border = BorderStroke(0.7.dp, SpeakingGreen.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.padding(8.dp)
            ) {
              UserAvatar(
                photoUrl = matchedUser.photoBase64.ifBlank { matchedUser.avatarUrl },
                size = 32.dp
              )
              Column {
                Text(matchedUser.nickname, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                Text("ID: ${matchedUser.livoId}", color = SpeakingGreen, fontSize = 10.5.sp)
              }
            }
          }
        }
        Text("Select VIP Level (Max VIP $panelMax)", color = Color(0xFFCBD5E1), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items((1..panelMax).toList()) { lvl ->
            val selected = selectedLevel == lvl
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = if (selected) LivoGold else Color(0xFF23284A),
              modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable { selectedLevel = lvl }
                .testTag("vip_send_level_$lvl")
            ) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                Text(
                  text = "VIP $lvl",
                  color = if (selected) Color.Black else Color.White,
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 12.sp
                )
              }
            }
          }
        }
        Text("Duration", color = Color(0xFFCBD5E1), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(listOf(7, 30, 90, 180, 365)) { days ->
            val selected = selectedDays == days
            FilterChip(
              selected = selected,
              onClick = { selectedDays = days },
              label = { Text("${days}d", fontSize = 11.5.sp) },
              modifier = Modifier.heightIn(min = 48.dp)
            )
          }
        }
        OutlinedTextField(
          value = reason,
          onValueChange = { reason = it },
          label = { Text("Note / Reason (optional)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
      }
    },
    confirmButton = {
      Button(
        enabled = !isSending && targetIdText.toLongOrNull() != null,
        onClick = {
          val id = targetIdText.toLongOrNull() ?: return@Button
          isSending = true
          scope.launch {
            val res = repository.vip.adminAssignOrExtendVip(
              targetLivoId = id,
              vipLevel = selectedLevel,
              durationDays = selectedDays,
              reason = reason.ifBlank { "Granted via ${activePanel.panelType.replace('_', ' ')} panel" }
            )
            isSending = false
            res.onSuccess {
              Toast.makeText(context, "VIP $selectedLevel sent to ID $id for $selectedDays days!", Toast.LENGTH_LONG).show()
              onDismiss()
            }.onFailure { err ->
              Toast.makeText(context, err.message ?: "Failed to send VIP", Toast.LENGTH_LONG).show()
            }
          }
        },
        colors = ButtonDefaults.buttonColors(containerColor = LivoGold),
        modifier = Modifier.heightIn(min = 48.dp).testTag("vip_send_confirm_btn")
      ) {
        Text(
          text = if (isSending) "Sending..." else "Send VIP $selectedLevel",
          color = Color.Black,
          fontWeight = FontWeight.Black
        )
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
        Text("Cancel", color = Color(0xFFCBD5E1))
      }
    }
  )
}

@Composable
internal fun StaffTargetDashboardDialog(
  activePanel: EnterprisePanelEntity,
  hierarchyScope: EnterpriseHierarchyScope,
  allUsers: List<UserEntity>,
  allPanels: List<EnterprisePanelEntity>,
  allWallets: List<CoinWalletEntity>,
  diamondsPerUsd: Long,
  onDismiss: () -> Unit
) {
  val rate = diamondsPerUsd.coerceAtLeast(1L).toDouble()
  val walletsByUser = remember(allWallets) { allWallets.associateBy { it.userId } }
  val usersById = remember(allUsers) { allUsers.associateBy { it.id } }

  val rows = remember(hierarchyScope, allUsers, allPanels, walletsByUser, rate, activePanel) {
    val memberIds = (hierarchyScope.scopedUserIds +
      hierarchyScope.scopedHosts.map { it.hostUserId } +
      hierarchyScope.scopedAgencies.map { it.ownerId } +
      hierarchyScope.scopedBds.map { it.userId }).distinct()
    val panelByUser = allPanels.associateBy { it.userId }
    memberIds.mapNotNull { uid ->
      val u = usersById[uid] ?: return@mapNotNull null
      val diamonds = walletsByUser[uid]?.diamondBalance ?: 0L
      val usd = diamonds / rate
      val p = panelByUser[uid]
      val label = p?.panelType?.replace('_', ' ') ?: u.role.displayName
      StaffMemberWorkRow(
        user = u,
        roleLabel = label,
        hierarchyLevel = p?.hierarchyLevel ?: 99,
        teamMemberCount = 1,
        totalDiamonds = diamonds,
        totalUsdWork = usd,
        ownDiamonds = diamonds
      )
    }.sortedByDescending { it.totalUsdWork }
  }

  val totalDiamonds = remember(rows) { rows.sumOf { it.totalDiamonds } }
  val totalUsdWork = totalDiamonds / rate

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .background(EnterpriseColors.BgDark)
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(14.dp)
        .testTag("staff_target_dashboard_dialog")
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Target & Work ($)",
            color = EnterpriseColors.GoldBright,
            fontSize = 18.sp,
            fontWeight = FontWeight.Black
          )
          Text(
            text = "${activePanel.panelType.replace('_', ' ')} • ${rows.size} members under you",
            color = EnterpriseColors.TextMuted,
            fontSize = 11.5.sp
          )
        }
        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
          Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        modifier = Modifier
          .fillMaxWidth()
          .background(
            Brush.linearGradient(listOf(Color(0xFF064E3B), Color(0xFF0F172A))),
            RoundedCornerShape(16.dp)
          )
      ) {
        Row(
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) {
          Column {
            Text("TOTAL $ WORK", color = Color(0xFFA7F3D0), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            Text(formatUsd(totalUsdWork), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black)
          }
          Column(horizontalAlignment = Alignment.End) {
            Text("DIAMOND EQUIV.", color = Color(0xFFBAE6FD), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            Text("${formatDiamonds(totalDiamonds)} 💎", color = LivoCyanLight, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
            Text("Rate: ${formatDiamonds(diamondsPerUsd)} = $1", color = Color(0xFF94A3B8), fontSize = 10.sp)
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      if (rows.isEmpty()) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f).fillMaxWidth()) {
          Text("No users assigned under this panel yet.", color = EnterpriseColors.TextMuted, fontSize = 13.sp)
        }
      } else {
        LazyColumn(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f)
        ) {
          items(rows, key = { it.user.id }) { row ->
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = EnterpriseColors.SurfaceCard,
              border = BorderStroke(0.8.dp, EnterpriseColors.BorderSubtle),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(12.dp)
              ) {
                UserAvatar(
                  photoUrl = row.user.photoBase64.ifBlank { row.user.avatarUrl },
                  size = 42.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(row.user.nickname, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text("ID: ${row.user.livoId} • ${row.roleLabel}", color = EnterpriseColors.TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Column(horizontalAlignment = Alignment.End) {
                  Text(formatUsd(row.totalUsdWork), color = SpeakingGreen, fontWeight = FontWeight.Black, fontSize = 14.sp)
                  Text("${formatDiamonds(row.totalDiamonds)} 💎", color = LivoCyanLight, fontSize = 10.5.sp)
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun OfficialSalaryPayoutDialog(
  repository: LivoRepository,
  allPanels: List<EnterprisePanelEntity>,
  allBds: List<BdProfileEntity>,
  allAgencies: List<AgencyEntity>,
  allHosts: List<HostProfileEntity>,
  allUsers: List<UserEntity>,
  allWallets: List<CoinWalletEntity>,
  diamondsPerUsd: Long,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val rate = diamondsPerUsd.coerceAtLeast(1L).toDouble()
  val walletsByUser = remember(allWallets) { allWallets.associateBy { it.userId } }
  val usersById = remember(allUsers) { allUsers.associateBy { it.id } }

  var searchQuery by remember { mutableStateOf("") }
  var payoutTarget by remember { mutableStateOf<StaffMemberWorkRow?>(null) }
  var salaryInput by remember { mutableStateOf("") }
  var noteInput by remember { mutableStateOf("") }
  var isPaying by remember { mutableStateOf(false) }

  val targetRoleTypes = remember {
    setOf(
      PanelType.MANAGER.name,
      PanelType.SUPER_ADMIN.name,
      PanelType.BD.name,
      PanelType.BD_LEADER.name,
      PanelType.ASSISTANT_OFFICIAL.name
    )
  }

  val staffRows = remember(allPanels, allBds, allAgencies, allHosts, usersById, walletsByUser, rate, searchQuery) {
    val q = searchQuery.trim()
    allPanels
      .filter { it.status == "ACTIVE" && it.panelType in targetRoleTypes }
      .mapNotNull { panel ->
        val u = usersById[panel.userId] ?: return@mapNotNull null
        val subScope = computeHierarchyScope(panel, allPanels, allBds, allAgencies, allHosts)
        val scopedIds = (subScope.scopedUserIds +
          subScope.scopedHosts.map { it.hostUserId } +
          subScope.scopedAgencies.map { it.ownerId } +
          subScope.scopedBds.map { it.userId }).distinct()
        val totalDiamonds = scopedIds.sumOf { walletsByUser[it]?.diamondBalance ?: 0L }
        val ownDiamonds = walletsByUser[u.id]?.diamondBalance ?: 0L
        StaffMemberWorkRow(
          user = u,
          roleLabel = panel.panelType.replace('_', ' '),
          hierarchyLevel = panel.hierarchyLevel,
          teamMemberCount = scopedIds.size,
          totalDiamonds = totalDiamonds,
          totalUsdWork = totalDiamonds / rate,
          ownDiamonds = ownDiamonds
        )
      }
      .distinctBy { it.user.id }
      .filter { row ->
        q.isBlank() ||
          row.user.nickname.contains(q, ignoreCase = true) ||
          row.user.livoId.toString().contains(q) ||
          row.roleLabel.contains(q, ignoreCase = true)
      }
      .sortedByDescending { it.totalUsdWork }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .background(EnterpriseColors.BgDark)
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(14.dp)
        .testTag("official_salary_payout_dialog")
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Official Diamond Salary", color = LivoCyanLight, fontSize = 18.sp, fontWeight = FontWeight.Black)
          Text("Managers, Super Admins, BDs & Assistant Officials", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
        }
        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
          Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
        }
      }
      Spacer(modifier = Modifier.height(8.dp))
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = LivoCyanLight) },
        label = { Text("Search name, ID, or role") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
      )
      Spacer(modifier = Modifier.height(10.dp))

      if (staffRows.isEmpty()) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f).fillMaxWidth()) {
          Text("No active staff panels found.", color = EnterpriseColors.TextMuted, fontSize = 13.sp)
        }
      } else {
        LazyColumn(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f)
        ) {
          items(staffRows, key = { it.user.id }) { row ->
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = EnterpriseColors.SurfaceCard,
              border = BorderStroke(0.8.dp, EnterpriseColors.BorderSubtle),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(12.dp)
              ) {
                UserAvatar(
                  photoUrl = row.user.photoBase64.ifBlank { row.user.avatarUrl },
                  size = 44.dp
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(row.user.nickname, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text("ID: ${row.user.livoId} • ${row.roleLabel}", color = LivoGold, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                  Text(
                    text = "Work: ${formatUsd(row.totalUsdWork)} (${row.teamMemberCount} users) • Bal: ${formatDiamonds(row.ownDiamonds)} 💎",
                    color = SpeakingGreen,
                    fontSize = 10.5.sp
                  )
                }
                Button(
                  onClick = {
                    payoutTarget = row
                    salaryInput = ""
                    noteInput = ""
                  },
                  colors = ButtonDefaults.buttonColors(containerColor = LivoCyanLight),
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                  modifier = Modifier.heightIn(min = 48.dp).testTag("pay_staff_${row.user.livoId}")
                ) {
                  Text("Pay 💎", color = Color(0xFF0A1024), fontWeight = FontWeight.Black, fontSize = 12.sp)
                }
              }
            }
          }
        }
      }
    }
  }

  payoutTarget?.let { target ->
    AlertDialog(
      onDismissRequest = { if (!isPaying) payoutTarget = null },
      containerColor = EnterpriseColors.SurfaceCard,
      title = {
        Text("Pay Salary to ${target.user.nickname}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
          Text(
            text = "${target.roleLabel} • ID ${target.user.livoId}\nTotal Work: ${formatUsd(target.totalUsdWork)} (${target.teamMemberCount} users)",
            color = SpeakingGreen,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold
          )
          OutlinedTextField(
            value = salaryInput,
            onValueChange = { salaryInput = it.filter(Char::isDigit) },
            label = { Text("Salary in Diamonds") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().testTag("salary_diamonds_input")
          )
          val amt = salaryInput.toLongOrNull() ?: 0L
          if (amt > 0L) {
            Text(
              text = "≈ ${formatUsd(amt / rate)} will be credited + official notification sent.",
              color = LivoCyanLight,
              fontSize = 11.5.sp
            )
          }
          OutlinedTextField(
            value = noteInput,
            onValueChange = { noteInput = it },
            label = { Text("Message / Note (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {
        Button(
          enabled = !isPaying && (salaryInput.toLongOrNull() ?: 0L) > 0L,
          onClick = {
            val diamonds = salaryInput.toLongOrNull() ?: return@Button
            isPaying = true
            scope.launch {
              val res = payStaffSalaryAtomic(
                repository = repository,
                recipient = target.user,
                roleLabel = target.roleLabel,
                targetUsd = target.totalUsdWork,
                salaryDiamonds = diamonds,
                note = noteInput.trim()
              )
              isPaying = false
              res.onSuccess { newBal ->
                Toast.makeText(
                  context,
                  "Paid ${formatDiamonds(diamonds)} Diamonds to ${target.user.nickname}. Notification sent! (Bal: ${formatDiamonds(newBal)})",
                  Toast.LENGTH_LONG
                ).show()
                payoutTarget = null
              }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Salary payout failed", Toast.LENGTH_LONG).show()
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = SpeakingGreen),
          modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_salary_payout_btn")
        ) {
          Text(if (isPaying) "Paying..." else "Send Diamonds", color = Color.Black, fontWeight = FontWeight.Black)
        }
      },
      dismissButton = {
        TextButton(
          onClick = { if (!isPaying) payoutTarget = null },
          modifier = Modifier.heightIn(min = 48.dp)
        ) {
          Text("Cancel", color = Color(0xFFCBD5E1))
        }
      }
    )
  }
}
