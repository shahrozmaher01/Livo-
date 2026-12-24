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
 * LEVEL 10: Hosting Panel (Verified Room Hours, Gift Diamonds, Earnings, Payouts, Rules, Support)
 */
@Composable
fun HostingOperationsView(
  activePanel: EnterprisePanelEntity,
  repository: LivoRepository,
  hostProfiles: List<HostProfileEntity>,
  agencies: List<AgencyEntity>
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val isSupervisor = activePanel.hierarchyLevel <= 9
  val myHost = hostProfiles.firstOrNull { it.hostUserId == activePanel.userId }
  val myAgency = agencies.firstOrNull { it.id == myHost?.agencyId }

  var metrics by remember { mutableStateOf<EnterpriseManagementEngine.HostVerifiedMetrics?>(null) }
  LaunchedEffect(activePanel.userId) {
    metrics = repository.enterprise.getVerifiedHostMetrics(activePanel.userId)
  }

  var showPayoutDialog by remember { mutableStateOf(false) }
  var showSupportDialog by remember { mutableStateOf(false) }

  LazyColumn(
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    item {
      EnterpriseSectionBanner(
        title = "Level 10 — Hosting Panel",
        subtitle = "Verified room time and gift diamond earnings. Artificial time generation is blocked by backend validation.",
        badgeText = "LEVEL 10 • HOST",
        icon = Icons.Default.Mic
      )
    }

    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(0.8.dp, EnterpriseColors.GoldBorder),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text("Assigned Agency: ${myAgency?.name ?: "Independent / None"}", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          Text("Host ID: ${activePanel.userLivoId} • Status: ${myHost?.status ?: activePanel.status}", color = EnterpriseColors.TextMuted, fontSize = 11.5.sp)
        }
      }
    }

    item {
      val m = metrics
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          EnterpriseMetricCard("Daily Mins", "${m?.dailyMinutes ?: 0}m", EnterpriseColors.Sky, Modifier.weight(1f))
          EnterpriseMetricCard("Weekly Mins", "${m?.weeklyMinutes ?: 0}m", EnterpriseColors.Emerald, Modifier.weight(1f))
          EnterpriseMetricCard("Monthly Mins", "${m?.monthlyMinutes ?: 0}m", EnterpriseColors.GoldBright, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          EnterpriseMetricCard("Eligible Diamonds", formatCompactNumber(m?.totalDiamondsEarned ?: 0L), EnterpriseColors.Violet, Modifier.weight(1f))
          EnterpriseMetricCard("Pending Pay", formatCompactNumber(myHost?.pendingEarnings ?: 0L), EnterpriseColors.GoldPrimary, Modifier.weight(1f))
          EnterpriseMetricCard("Paid Out", formatCompactNumber(myHost?.paidOutEarnings ?: 0L), EnterpriseColors.Emerald, Modifier.weight(1f))
        }
      }
    }

    item {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Button(
          onClick = { showPayoutDialog = true },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
          modifier = Modifier.weight(1f).height(48.dp).testTag("host_request_payout_button")
        ) { Text("Request Payout", fontWeight = FontWeight.Bold, fontSize = 12.sp) }

        OutlinedButton(
          onClick = { showSupportDialog = true },
          border = BorderStroke(1.dp, EnterpriseColors.Sky),
          modifier = Modifier.weight(1f).height(48.dp)
        ) { Text("Host Support", color = EnterpriseColors.Sky, fontSize = 12.sp) }
      }
    }

    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(0.8.dp, EnterpriseColors.BorderSubtle),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Official Hosting Rules & Anti-Fraud Policy", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
          Text("• Only verified active voice room sessions with valid heartbeats count toward daily/weekly/monthly totals.", color = EnterpriseColors.TextMuted, fontSize = 11.5.sp)
          Text("• Hosts can belong to only one active agency at any time; transfers require approval.", color = EnterpriseColors.TextMuted, fontSize = 11.5.sp)
          Text("• Diamond earnings and commission settlements undergo automated anti-abuse verification.", color = EnterpriseColors.TextMuted, fontSize = 11.5.sp)
        }
      }
    }

    if (isSupervisor) {
      item {
        Text(
          text = if (activePanel.panelType == PanelType.OFFICIAL.name) "All Monitored Hosts (${hostProfiles.size})" else "Hosts in Your Hierarchy (${hostProfiles.size})",
          color = EnterpriseColors.TextMain,
          fontWeight = FontWeight.Bold,
          fontSize = 14.sp
        )
      }
      if (hostProfiles.isEmpty()) {
        item {
          Text(
            text = if (activePanel.panelType == PanelType.OFFICIAL.name) "No hosts registered yet." else "No hosting accounts assigned under your hierarchy yet.",
            color = EnterpriseColors.TextMuted,
            fontSize = 12.sp
          )
        }
      } else {
        items(hostProfiles, key = { it.hostUserId }) { hp ->
          Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), modifier = Modifier.fillMaxWidth()) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.padding(12.dp).fillMaxWidth()
            ) {
              Column {
                Text("${hp.hostName} (MILO ${hp.hostLivoId})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("Agency: ${hp.agencyId ?: "None"} • Paid: ${hp.paidOutEarnings}", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
              }
              EnterpriseStatusPill(hp.status, EnterpriseColors.Emerald)
            }
          }
        }
      }
    }
  }

  if (showPayoutDialog) {
    var amountText by remember { mutableStateOf("") }
    var method by remember { mutableStateOf("USDT_TRC20") }
    var account by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showPayoutDialog = false },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Submit Host Payout Request", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = amountText, onValueChange = { amountText = it.filter { c -> c.isDigit() } }, label = { Text("Diamonds Amount") }, colors = enterpriseTextFieldColors())
          OutlinedTextField(value = method, onValueChange = { method = it }, label = { Text("Payout Method (PAYPAL/BANK/USDT)") }, colors = enterpriseTextFieldColors())
          OutlinedTextField(value = account, onValueChange = { account = it }, label = { Text("Account / Wallet Address") }, colors = enterpriseTextFieldColors())
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val amt = amountText.toLongOrNull() ?: return@Button
            scope.launch {
              val res = repository.requestPayout(amt, method, account)
              res.onSuccess {
                repository.enterprise.submitWorkflowRequest(
                  requestType = WorkflowRequestType.PAYOUT_REQUEST,
                  targetEntityId = it.id,
                  targetLabel = "Host Payout ($method)",
                  amount = amt,
                  notes = "Account: $account"
                )
                showPayoutDialog = false
                Toast.makeText(context, "Payout request submitted (${it.requestId})", Toast.LENGTH_SHORT).show()
              }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Failed", Toast.LENGTH_LONG).show()
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black)
        ) { Text("Submit") }
      },
      dismissButton = {
        TextButton(onClick = { showPayoutDialog = false }) { Text("Cancel", color = EnterpriseColors.TextMuted) }
      }
    )
  }

  if (showSupportDialog) {
    var msg by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showSupportDialog = false },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Host Support & Agency Transfer", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold) },
      text = {
        OutlinedTextField(value = msg, onValueChange = { msg = it }, label = { Text("Describe issue or request") }, colors = enterpriseTextFieldColors())
      },
      confirmButton = {
        Button(
          onClick = {
            if (msg.isNotBlank()) {
              scope.launch {
                repository.submitFeedback("Host Support", msg)
                showSupportDialog = false
                Toast.makeText(context, "Support ticket sent", Toast.LENGTH_SHORT).show()
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Sky, contentColor = Color.Black)
        ) { Text("Send") }
      },
      dismissButton = {
        TextButton(onClick = { showSupportDialog = false }) { Text("Cancel", color = EnterpriseColors.TextMuted) }
      }
    )
  }
}

/**
 * LEVEL 11 (Coin Reseller Panel) & LEVEL 12 (Super Coin Reseller Panel)
 */
@Composable
fun CoinResellerOperationsView(
  activePanel: EnterprisePanelEntity,
  repository: LivoRepository,
  resellers: List<ResellerProfileEntity>,
  ledger: List<FinancialLedgerEntity>
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val isSuperReseller = activePanel.panelType == PanelType.SUPER_COIN_RESELLER.name
  val isHigherAdmin = activePanel.hierarchyLevel <= 3
  val myReseller = resellers.firstOrNull { it.userId == activePanel.userId }

  var targetLivoText by remember { mutableStateOf("") }
  var coinAmountText by remember { mutableStateOf("") }
  var orderNote by remember { mutableStateOf("") }
  var externalRefId by remember { mutableStateOf("") }
  var resellerTierFilter by remember { mutableStateOf("ALL") }
  var ledgerFilter by remember { mutableStateOf("ALL") }
  var ledgerSearch by remember { mutableStateOf("") }

  var showRequestStockDialog by remember { mutableStateOf(false) }
  var showAllocateChildDialog by remember { mutableStateOf(false) }
  var selectedChildUserId by remember { mutableStateOf<String?>(null) }

  val startOfToday = remember {
    java.util.Calendar.getInstance().apply {
      set(java.util.Calendar.HOUR_OF_DAY, 0)
      set(java.util.Calendar.MINUTE, 0)
      set(java.util.Calendar.SECOND, 0)
      set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis
  }

  val myOrders = remember(ledger, activePanel) {
    ledger.filter {
      (it.transactionType == "RESELLER_SALE" || it.transactionType == "COIN_ALLOCATION") &&
        (isHigherAdmin || it.senderId == activePanel.userId || it.receiverId == activePanel.userId)
    }
  }
  val totalReceivedStock = remember(myOrders, activePanel.userId) {
    myOrders.filter { it.transactionType == "COIN_ALLOCATION" && it.receiverId == activePanel.userId }.sumOf { it.amount }
  }
  val todayTxCount = remember(myOrders, startOfToday) {
    myOrders.count { it.timestamp >= startOfToday }
  }
  val filteredOrders = remember(myOrders, ledgerFilter, ledgerSearch) {
    val q = ledgerSearch.trim()
    myOrders.filter { tx ->
      (ledgerFilter == "ALL" || tx.transactionType == ledgerFilter) &&
        (q.isBlank() || tx.transactionId.contains(q, true) || tx.receiverId.contains(q, true) || tx.approvalNote.contains(q, true))
    }
  }

  LazyColumn(
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    item {
      EnterpriseSectionBanner(
        title = if (isSuperReseller) "Level 12 — Super Coin Reseller Panel" else if (isHigherAdmin) "Reseller Network Control" else "Level 11 — Coin Reseller Panel",
        subtitle = if (isSuperReseller) "Wholesale stock & downstream Coin Reseller provisioning." else "Coins come strictly from verified inventory allocations. Resellers cannot mint coins out of thin air.",
        badgeText = if (isSuperReseller) "LEVEL 12 • SUPER" else if (isHigherAdmin) "NETWORK CONTROL" else "LEVEL 11 • RESELLER",
        icon = Icons.Default.MonetizationOn
      )
    }

    item {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          EnterpriseMetricCard("Available Stock", formatCompactNumber(myReseller?.availableCoinInventory ?: 0L), EnterpriseColors.GoldBright, Modifier.weight(1f))
          EnterpriseMetricCard("Received Stock", formatCompactNumber(totalReceivedStock), EnterpriseColors.Sky, Modifier.weight(1f))
          EnterpriseMetricCard("Distributed", formatCompactNumber(myReseller?.totalDistributedCoins ?: 0L), EnterpriseColors.Emerald, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          EnterpriseMetricCard("Today Tx", "$todayTxCount", EnterpriseColors.Violet, Modifier.weight(1f))
          EnterpriseMetricCard("Total Tx", "${myOrders.size}", EnterpriseColors.Sky, Modifier.weight(1f))
          EnterpriseMetricCard("Orders (Ok/Fail)", "${myReseller?.successfulOrders ?: 0}/${myReseller?.failedOrders ?: 0}", EnterpriseColors.GoldPrimary, Modifier.weight(1f))
        }
      }
    }

    // Request Allocation from Official / Super Reseller
    if (myReseller != null) {
      item {
        OutlinedButton(
          onClick = { showRequestStockDialog = true },
          border = BorderStroke(1.dp, EnterpriseColors.GoldBorder),
          modifier = Modifier.fillMaxWidth().height(46.dp).testTag("reseller_request_stock_button")
        ) {
          Icon(Icons.Default.RequestQuote, contentDescription = "Request Coin Allocation", tint = EnterpriseColors.GoldBright)
          Spacer(modifier = Modifier.width(6.dp))
          Text("Request Coin Stock Allocation", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold)
        }
      }

      // Direct Coin Distribution Form (User ID + Amount -> Atomic Inventory Deduction)
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
          border = BorderStroke(1.dp, EnterpriseColors.GoldBorder),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Distribute Coins to User ID", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            OutlinedTextField(
              value = targetLivoText,
              onValueChange = { targetLivoText = it.filter { c -> c.isDigit() } },
              label = { Text("Recipient User MILO ID") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("reseller_target_livo_input")
            )
            OutlinedTextField(
              value = coinAmountText,
              onValueChange = { coinAmountText = it.filter { c -> c.isDigit() } },
              label = { Text("Coins to Deliver") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("reseller_coin_amount_input")
            )
            OutlinedTextField(
              value = orderNote,
              onValueChange = { orderNote = it },
              label = { Text("Customer Payment Reference / Note") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
              value = externalRefId,
              onValueChange = { externalRefId = it },
              label = { Text("Unique Reference ID (Optional, prevents duplicates)") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("reseller_external_ref_input")
            )
            Button(
              onClick = {
                val targetId = targetLivoText.toLongOrNull()
                val amt = coinAmountText.toLongOrNull()
                if (targetId != null && amt != null && amt > 0L) {
                  scope.launch {
                    val res = repository.enterprise.resellerDistributeCoinsToUser(
                      targetLivoId = targetId,
                      coinAmount = amt,
                      paymentNote = orderNote.ifBlank { "Reseller top-up" },
                      externalReferenceId = externalRefId.trim()
                    )
                    res.onSuccess {
                      targetLivoText = ""
                      coinAmountText = ""
                      orderNote = ""
                      externalRefId = ""
                      Toast.makeText(context, "Delivered $amt Coins (Ref: ${it.transactionId})", Toast.LENGTH_LONG).show()
                    }.onFailure { err ->
                      Toast.makeText(context, err.message ?: "Delivery failed", Toast.LENGTH_LONG).show()
                    }
                  }
                }
              },
              colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
              modifier = Modifier.fillMaxWidth().height(46.dp).testTag("reseller_send_coins_button")
            ) {
              Text("Deliver Coins & Generate Receipt", fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }

    // Strictly Separated Super Coin Resellers vs Coin Resellers Lists
    if (isSuperReseller || isHigherAdmin) {
      val visibleResellers = resellers.filter {
        when (resellerTierFilter) {
          "COIN_RESELLER" -> !it.isSuperReseller
          "SUPER_RESELLER" -> it.isSuperReseller
          else -> true
        }
      }
      item {
        Text("Reseller Directory (${visibleResellers.size})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf("ALL" to "All (${resellers.size})", "COIN_RESELLER" to "Coin Resellers (${resellers.count { !it.isSuperReseller }})", "SUPER_RESELLER" to "Super (${resellers.count { it.isSuperReseller }})").forEach { (key, lbl) ->
            FilterChip(
              selected = resellerTierFilter == key,
              onClick = { resellerTierFilter = key },
              label = { Text(lbl, fontSize = 10.5.sp) }
            )
          }
        }
      }
      items(visibleResellers, key = { it.resellerId }) { r ->
        Card(
          colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
          border = BorderStroke(0.8.dp, if (r.isSuperReseller) EnterpriseColors.GoldBorder else EnterpriseColors.BorderSubtle),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(12.dp).fillMaxWidth()
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("${r.name} (${r.resellerId})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
              Text("${if (r.isSuperReseller) "Level 12 Super Reseller" else "Level 11 Coin Reseller"} • MILO ${r.userLivoId}", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
              Text("Stock: ${formatCompactNumber(r.availableCoinInventory)} • Limit: ${if (r.assignedCoinLimit == 0L) "Unlimited" else formatCompactNumber(r.assignedCoinLimit)}", color = EnterpriseColors.GoldBright, fontSize = 11.sp)
            }
            if ((isHigherAdmin || !r.isSuperReseller) && (r.userId != activePanel.userId || isHigherAdmin)) {
              Button(
                onClick = {
                  selectedChildUserId = r.userId
                  showAllocateChildDialog = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Sky, contentColor = Color.Black),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
              ) { Text("Allocate", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            }
          }
        }
      }
    }

    // Reseller Transaction & Receipt History with Filters
    item {
      Text("Reseller Inventory & Delivery Ledger (${filteredOrders.size})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
      Spacer(modifier = Modifier.height(6.dp))
      OutlinedTextField(
        value = ledgerSearch,
        onValueChange = { ledgerSearch = it },
        label = { Text("Filter by Ref ID or Note") },
        colors = enterpriseTextFieldColors(),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
      )
      Spacer(modifier = Modifier.height(6.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("ALL" to "All", "COIN_ALLOCATION" to "Received Stock", "RESELLER_SALE" to "Deliveries").forEach { (key, lbl) ->
          FilterChip(selected = ledgerFilter == key, onClick = { ledgerFilter = key }, label = { Text(lbl, fontSize = 10.5.sp) })
        }
      }
    }
    items(filteredOrders, key = { it.id }) { tx ->
      Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), modifier = Modifier.fillMaxWidth()) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.padding(12.dp).fillMaxWidth()
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("${tx.transactionType} • ${tx.transactionId}", color = EnterpriseColors.Sky, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Text("${tx.senderBucket} -> ${tx.receiverBucket}", color = EnterpriseColors.TextMuted, fontSize = 10.5.sp)
            Text(formatEnterpriseDate(tx.timestamp), color = EnterpriseColors.TextMuted, fontSize = 10.sp)
          }
          Column(horizontalAlignment = Alignment.End) {
            Text("${formatCompactNumber(tx.amount)} Coins", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            EnterpriseStatusPill(tx.status, EnterpriseColors.Emerald)
          }
        }
      }
    }
  }

  if (showRequestStockDialog) {
    var reqAmtText by remember { mutableStateOf("") }
    var reqNote by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showRequestStockDialog = false },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Request Coin Stock Allocation", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = reqAmtText, onValueChange = { reqAmtText = it.filter { c -> c.isDigit() } }, label = { Text("Requested Coin Amount") }, colors = enterpriseTextFieldColors())
          OutlinedTextField(value = reqNote, onValueChange = { reqNote = it }, label = { Text("Payment / Justification Note") }, colors = enterpriseTextFieldColors())
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val amt = reqAmtText.toLongOrNull() ?: return@Button
            scope.launch {
              val res = repository.enterprise.submitWorkflowRequest(
                requestType = WorkflowRequestType.COIN_ALLOCATION,
                targetEntityId = myReseller?.resellerId ?: "",
                targetLabel = "Reseller Stock Allocation (${formatCompactNumber(amt)} Coins)",
                amount = amt,
                notes = reqNote
              )
              showRequestStockDialog = false
              Toast.makeText(context, res.fold({ "Submitted ${it.requestCode}" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black)
        ) { Text("Submit Request") }
      },
      dismissButton = {
        TextButton(onClick = { showRequestStockDialog = false }) { Text("Cancel", color = EnterpriseColors.TextMuted) }
      }
    )
  }

  if (showAllocateChildDialog && selectedChildUserId != null) {
    var allocAmtText by remember { mutableStateOf("") }
    var allocNote by remember { mutableStateOf("Inventory allocation") }
    AlertDialog(
      onDismissRequest = { showAllocateChildDialog = false },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Allocate Coin Stock to Reseller", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = allocAmtText, onValueChange = { allocAmtText = it.filter { c -> c.isDigit() } }, label = { Text("Coin Amount") }, colors = enterpriseTextFieldColors())
          OutlinedTextField(value = allocNote, onValueChange = { allocNote = it }, label = { Text("Allocation Note") }, colors = enterpriseTextFieldColors())
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val amt = allocAmtText.toLongOrNull() ?: return@Button
            scope.launch {
              val res = repository.enterprise.allocateInventoryToReseller(selectedChildUserId!!, amt, allocNote)
              showAllocateChildDialog = false
              Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_LONG).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black)
        ) { Text("Allocate Stock") }
      },
      dismissButton = {
        TextButton(onClick = { showAllocateChildDialog = false }) { Text("Cancel", color = EnterpriseColors.TextMuted) }
      }
    )
  }
}
