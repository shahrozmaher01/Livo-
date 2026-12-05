package com.example.ui.screens.enterprise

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
import com.example.data.export.ReportExporter
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import kotlinx.coroutines.launch

/**
 * FINANCE & COMMISSION MANAGEMENT (Separated 7-Bucket Ledger + Owner-Configured Plans + Anti-Abuse)
 */
@Composable
fun FinanceAndCommissionsView(
  activePanel: EnterprisePanelEntity,
  repository: LivoRepository,
  ledger: List<FinancialLedgerEntity>,
  commissionPlans: List<CommissionPlanEntity>,
  commissionRecords: List<CommissionRecordEntity>
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val isOwner = activePanel.panelType == PanelType.OFFICIAL.name
  val canAdjust = activePanel.hierarchyLevel <= 2

  var showCreatePlanDialog by remember { mutableStateOf(false) }
  var showAdjustDialog by remember { mutableStateOf(false) }
  var selectedBucketFilter by remember { mutableStateOf("ALL") }

  LazyColumn(
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    item {
      EnterpriseSectionBanner(
        title = "Centralized Financial Ledger & Commissions",
        subtitle = "7-Bucket separated accounting. All commissions use Owner-configured plans with zero hardcoded defaults.",
        badgeText = "FINANCIAL LEDGER",
        icon = Icons.Default.AccountBalance
      )
    }

    item {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        if (isOwner) {
          Button(
            onClick = { showCreatePlanDialog = true },
            colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
            modifier = Modifier.weight(1f).height(48.dp).testTag("create_commission_plan_button")
          ) { Text("New Commission Plan", fontWeight = FontWeight.Bold, fontSize = 11.5.sp) }
        }
        if (canAdjust) {
          OutlinedButton(
            onClick = { showAdjustDialog = true },
            border = BorderStroke(1.dp, EnterpriseColors.Sky),
            modifier = Modifier.weight(1f).height(48.dp)
          ) { Text("Authorized Adjust", color = EnterpriseColors.Sky, fontSize = 11.5.sp) }
        }
      }
    }

    // Owner Commission Plans Section
    item {
      Text("Configured Commission Plans (${commissionPlans.size})", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
    if (commissionPlans.isEmpty()) {
      item {
        Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), modifier = Modifier.fillMaxWidth()) {
          Text(
            text = "No commission plans configured. Official Owner can create percentage or fixed plans for BD, Agency, Hosting, or Resellers.",
            color = EnterpriseColors.TextMuted,
            fontSize = 12.sp,
            modifier = Modifier.padding(14.dp)
          )
        }
      }
    } else {
      items(commissionPlans, key = { it.id }) { plan ->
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
              Text("${plan.planName} (${plan.targetRole})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
              Text(
                text = "Rate: ${plan.rateValue}${if (plan.isPercentage) "%" else " Fixed"} • Activity: ${plan.applicableActivity}",
                color = EnterpriseColors.GoldBright,
                fontSize = 11.5.sp
              )
              Text("Authority: ${plan.approvalAuthority} • Expires: ${formatEnterpriseDate(plan.expiryDate)}", color = EnterpriseColors.TextMuted, fontSize = 10.sp)
            }
            if (isOwner) {
              TextButton(
                onClick = {
                  scope.launch {
                    val next = if (plan.status == "ACTIVE") "PAUSED" else "ACTIVE"
                    val res = repository.enterprise.toggleCommissionPlanStatus(plan.id, next)
                    Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                  }
                }
              ) { Text(if (plan.status == "ACTIVE") "Pause" else "Activate", color = EnterpriseColors.Sky, fontSize = 11.sp) }
            }
          }
        }
      }
    }

    // Commission Records & Settlement Queue
    item {
      Text("Commission Records (${commissionRecords.size})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
    items(commissionRecords.take(30), key = { it.id }) { rec ->
      Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), modifier = Modifier.fillMaxWidth()) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.padding(12.dp).fillMaxWidth()
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("${rec.planName} -> ID:${rec.beneficiaryLivoId} (${rec.beneficiaryRole})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Text("Src: ${rec.sourceTransactionId} • Base: ${rec.baseAmount} -> Comm: ${rec.commissionAmount}", color = EnterpriseColors.TextMuted, fontSize = 10.5.sp)
          }
          if (rec.status == "PENDING" && activePanel.hierarchyLevel <= 3) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              Button(
                onClick = {
                  scope.launch {
                    val res = repository.enterprise.settleCommissionRecord(rec.id, true)
                    Toast.makeText(context, res.fold({ it }, { it.message ?: "Blocked" }), Toast.LENGTH_SHORT).show()
                  }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Emerald),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
              ) { Text("Settle", fontSize = 10.sp) }
              TextButton(
                onClick = {
                  scope.launch {
                    val res = repository.enterprise.settleCommissionRecord(rec.id, false)
                    Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                  }
                }
              ) { Text("Reject", color = EnterpriseColors.Crimson, fontSize = 10.sp) }
            }
          } else {
            EnterpriseStatusPill(rec.status, if (rec.status == "SETTLED") EnterpriseColors.Emerald else EnterpriseColors.GoldPrimary)
          }
        }
      }
    }

    // Separated Financial Ledger Filter & Entries
    item {
      Text("Financial Ledger (${ledger.size})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        item { FilterChip(selected = selectedBucketFilter == "ALL", onClick = { selectedBucketFilter = "ALL" }, label = { Text("All", fontSize = 10.sp) }) }
        items(FinancialBucket.values()) { b ->
          FilterChip(selected = selectedBucketFilter == b.name, onClick = { selectedBucketFilter = b.name }, label = { Text(b.label, fontSize = 10.sp) })
        }
      }
    }

    val filteredLedger = ledger.filter {
      selectedBucketFilter == "ALL" || it.senderBucket == selectedBucketFilter || it.receiverBucket == selectedBucketFilter
    }.take(50)
    items(filteredLedger, key = { it.id }) { entry ->
      Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), modifier = Modifier.fillMaxWidth()) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.padding(12.dp).fillMaxWidth()
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("${entry.transactionType} • ${entry.transactionId}", color = EnterpriseColors.Sky, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Text("${entry.senderBucket} -> ${entry.receiverBucket}", color = EnterpriseColors.TextMuted, fontSize = 10.5.sp)
            Text(formatEnterpriseDate(entry.timestamp), color = EnterpriseColors.TextMuted, fontSize = 10.sp)
          }
          Column(horizontalAlignment = Alignment.End) {
            Text("${formatCompactNumber(entry.amount)} ${entry.currencyType}", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            EnterpriseStatusPill(entry.status, if (entry.status == "COMPLETED") EnterpriseColors.Emerald else EnterpriseColors.GoldPrimary)
          }
        }
      }
    }
  }

  if (showCreatePlanDialog) {
    var planName by remember { mutableStateOf("") }
    var targetRole by remember { mutableStateOf(PanelType.AGENCY) }
    var isPct by remember { mutableStateOf(true) }
    var rateText by remember { mutableStateOf("0") }
    var activity by remember { mutableStateOf("GIFT_VALUE") }

    AlertDialog(
      onDismissRequest = { showCreatePlanDialog = false },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Create Commission Plan (Owner)", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold) },
      text = {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 360.dp)) {
          item { OutlinedTextField(value = planName, onValueChange = { planName = it }, label = { Text("Plan Name") }, colors = enterpriseTextFieldColors()) }
          item {
            Text("Target Role:", color = EnterpriseColors.GoldBright, fontSize = 12.sp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(listOf(PanelType.BD, PanelType.BD_LEADER, PanelType.AGENCY, PanelType.AGENCY_LEADER, PanelType.HOSTING, PanelType.COIN_RESELLER, PanelType.SUPER_COIN_RESELLER)) { pt ->
                FilterChip(selected = targetRole == pt, onClick = { targetRole = pt }, label = { Text(pt.displayName, fontSize = 10.sp) })
              }
            }
          }
          item {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Checkbox(checked = isPct, onCheckedChange = { isPct = it })
              Text("Percentage-based (uncheck for fixed amount)", color = EnterpriseColors.TextMain, fontSize = 12.sp)
            }
            OutlinedTextField(value = rateText, onValueChange = { rateText = it }, label = { Text(if (isPct) "Percentage (0-100)" else "Fixed Units") }, colors = enterpriseTextFieldColors())
          }
          item {
            Text("Applicable Activity:", color = EnterpriseColors.GoldBright, fontSize = 12.sp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(listOf("GIFT_VALUE", "COIN_RESALE", "HOST_DIAMONDS", "AGENCY_REVENUE")) { act ->
                FilterChip(selected = activity == act, onClick = { activity = act }, label = { Text(act, fontSize = 10.sp) })
              }
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val rate = rateText.toDoubleOrNull() ?: return@Button
            if (planName.isNotBlank()) {
              scope.launch {
                val res = repository.enterprise.createCommissionPlan(planName, targetRole, isPct, rate, activity)
                showCreatePlanDialog = false
                Toast.makeText(context, res.fold({ "Plan '${it.planName}' saved" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black)
        ) { Text("Create Plan") }
      },
      dismissButton = {
        TextButton(onClick = { showCreatePlanDialog = false }) { Text("Cancel", color = EnterpriseColors.TextMuted) }
      }
    )
  }

  if (showAdjustDialog) {
    var livoText by remember { mutableStateOf("") }
    var deltaText by remember { mutableStateOf("") }
    var bucket by remember { mutableStateOf(FinancialBucket.USER_COINS) }
    var reason by remember { mutableStateOf("") }

    AlertDialog(
      onDismissRequest = { showAdjustDialog = false },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Authorized Ledger Adjustment", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = livoText, onValueChange = { livoText = it.filter { c -> c.isDigit() } }, label = { Text("User LIVO ID") }, colors = enterpriseTextFieldColors())
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf(FinancialBucket.USER_COINS, FinancialBucket.USER_DIAMONDS, FinancialBucket.RESELLER_INVENTORY)) { b ->
              FilterChip(selected = bucket == b, onClick = { bucket = b }, label = { Text(b.label, fontSize = 10.sp) })
            }
          }
          OutlinedTextField(value = deltaText, onValueChange = { deltaText = it }, label = { Text("Delta Amount (+/-)") }, colors = enterpriseTextFieldColors())
          OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Mandatory Audit Reason") }, colors = enterpriseTextFieldColors())
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val lId = livoText.toLongOrNull() ?: return@Button
            val delta = deltaText.toLongOrNull() ?: return@Button
            scope.launch {
              val res = repository.enterprise.adminAuthorizedBalanceAdjustment(lId, bucket, delta, reason)
              showAdjustDialog = false
              Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_LONG).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black)
        ) { Text("Apply Adjustment") }
      },
      dismissButton = {
        TextButton(onClick = { showAdjustDialog = false }) { Text("Cancel", color = EnterpriseColors.TextMuted) }
      }
    )
  }
}

/**
 * UNIFIED 13-TYPE WORKFLOW REQUESTS & APPROVALS QUEUE
 */
@Composable
fun WorkflowRequestsView(
  activePanel: EnterprisePanelEntity,
  repository: LivoRepository,
  requests: List<WorkflowRequestEntity>
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val myPerms = EnterprisePermission.fromCsv(activePanel.permissionsCsv)
  val canReview = activePanel.panelType == PanelType.OFFICIAL.name || myPerms.contains(EnterprisePermission.APPROVE)

  var showSubmitDialog by remember { mutableStateOf(false) }
  var filterStatus by remember { mutableStateOf("ALL") }

  LazyColumn(
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    item {
      EnterpriseSectionBanner(
        title = "Centralized Request & Approval Queue",
        subtitle = "Supports all 13 workflow request types, multi-step escalation, review notes, and strict self-approval prevention.",
        badgeText = "${requests.count { it.status == "PENDING" }} PENDING",
        icon = Icons.Default.Approval
      )
    }

    item {
      Button(
        onClick = { showSubmitDialog = true },
        colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("submit_workflow_request_button")
      ) {
        Icon(Icons.Default.Send, contentDescription = "Submit Request")
        Spacer(modifier = Modifier.width(6.dp))
        Text("Submit New Workflow Request", fontWeight = FontWeight.Bold)
      }
    }

    item {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(listOf("ALL", "PENDING", "ESCALATED", "APPROVED", "REJECTED")) { st ->
          FilterChip(selected = filterStatus == st, onClick = { filterStatus = st }, label = { Text(st, fontSize = 11.sp) })
        }
      }
    }

    val filtered = requests.filter { filterStatus == "ALL" || it.status == filterStatus }
    items(filtered, key = { it.id }) { req ->
      Card(
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(0.8.dp, EnterpriseColors.BorderSubtle),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
              Text("${req.requestCode} • ${req.requestType}", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
              Text("By: ${req.requesterName} (LIVO ${req.requesterLivoId}, ${req.requesterRole})", color = EnterpriseColors.TextMain, fontSize = 12.sp)
              Text("Target: ${req.targetLabel} • Amount: ${req.amount}", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
            }
            EnterpriseStatusPill(
              req.status,
              when (req.status) {
                "APPROVED" -> EnterpriseColors.Emerald
                "REJECTED" -> EnterpriseColors.Crimson
                "ESCALATED" -> EnterpriseColors.Sky
                else -> EnterpriseColors.GoldPrimary
              }
            )
          }
          if (req.reviewNotes.isNotBlank()) {
            Text("Notes: ${req.reviewNotes}", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
          }
          if (canReview && (req.status == "PENDING" || req.status == "ESCALATED")) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
              Button(
                onClick = {
                  scope.launch {
                    val res = repository.enterprise.processWorkflowRequest(req.id, "APPROVED", "Approved by ${activePanel.userName}")
                    Toast.makeText(context, res.fold({ it }, { it.message ?: "Blocked" }), Toast.LENGTH_LONG).show()
                  }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Emerald),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(4.dp)
              ) { Text("Approve", fontSize = 11.sp) }

              Button(
                onClick = {
                  scope.launch {
                    val res = repository.enterprise.processWorkflowRequest(req.id, "REJECTED", "Rejected by ${activePanel.userName}")
                    Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                  }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Crimson),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(4.dp)
              ) { Text("Reject", fontSize = 11.sp) }

              OutlinedButton(
                onClick = {
                  scope.launch {
                    val res = repository.enterprise.processWorkflowRequest(req.id, "ESCALATED", "Escalated to Owner by ${activePanel.userName}")
                    Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                  }
                },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(4.dp)
              ) { Text("Escalate", fontSize = 11.sp, color = EnterpriseColors.Sky) }
            }
          }
        }
      }
    }
  }

  if (showSubmitDialog) {
    var selectedType by remember { mutableStateOf(WorkflowRequestType.PANEL_RENEWAL) }
    var targetId by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("0") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
      onDismissRequest = { showSubmitDialog = false },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Submit Workflow Request (13 Types)", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold) },
      text = {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 380.dp)) {
          item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(WorkflowRequestType.values()) { wt ->
                FilterChip(selected = selectedType == wt, onClick = { selectedType = wt }, label = { Text(wt.displayName, fontSize = 10.sp) })
              }
            }
          }
          item {
            OutlinedTextField(value = targetId, onValueChange = { targetId = it }, label = { Text("Target Panel/Agency/Record ID (Optional)") }, colors = enterpriseTextFieldColors())
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(value = amountText, onValueChange = { amountText = it.filter { c -> c.isDigit() } }, label = { Text("Amount / Days (if applicable)") }, colors = enterpriseTextFieldColors())
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Justification Notes") }, colors = enterpriseTextFieldColors())
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            scope.launch {
              val res = repository.enterprise.submitWorkflowRequest(
                requestType = selectedType,
                targetEntityId = targetId,
                targetLabel = selectedType.displayName,
                amount = amountText.toLongOrNull() ?: 0L,
                notes = notes
              )
              showSubmitDialog = false
              Toast.makeText(context, res.fold({ "Submitted ${it.requestCode}" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black)
        ) { Text("Submit") }
      },
      dismissButton = {
        TextButton(onClick = { showSubmitDialog = false }) { Text("Cancel", color = EnterpriseColors.TextMuted) }
      }
    )
  }
}

/**
 * 14-TYPE FILTERED REPORTS & REAL PDF/CSV EXPORT
 */
@Composable
fun EnterpriseReportsView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var selectedReportType by remember { mutableStateOf(EnterpriseReportType.DAILY_SUMMARY) }
  var userIdFilter by remember { mutableStateOf("") }
  var agencyIdFilter by remember { mutableStateOf("") }
  var bdIdFilter by remember { mutableStateOf("") }
  var panelIdFilter by remember { mutableStateOf("") }
  var txIdFilter by remember { mutableStateOf("") }
  var statusFilter by remember { mutableStateOf("") }
  var generatedReport by remember { mutableStateOf<GeneratedReportResult?>(null) }

  LaunchedEffect(selectedReportType) {
    generatedReport = repository.enterprise.generateReport(
      ReportFilterQuery(
        reportType = selectedReportType,
        userIdFilter = userIdFilter,
        agencyIdFilter = agencyIdFilter,
        bdIdFilter = bdIdFilter,
        panelIdFilter = panelIdFilter,
        transactionIdFilter = txIdFilter,
        statusFilter = statusFilter
      )
    )
  }

  LazyColumn(
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    item {
      EnterpriseSectionBanner(
        title = "Enterprise Analytics & 14-Type Reporting",
        subtitle = "Filter by User ID, Agency ID, BD ID, Panel ID, Tx ID, or Status and export directly to PDF or Excel CSV.",
        badgeText = "PDF & EXCEL",
        icon = Icons.Default.Assessment
      )
    }

    item {
      Text("Select Report Category (14 Types)", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
      Spacer(modifier = Modifier.height(6.dp))
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(EnterpriseReportType.values()) { rt ->
          FilterChip(
            selected = selectedReportType == rt,
            onClick = { selectedReportType = rt },
            label = { Text(rt.displayName, fontSize = 10.5.sp) }
          )
        }
      }
    }

    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(0.8.dp, EnterpriseColors.BorderSubtle),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Query Filters", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = userIdFilter, onValueChange = { userIdFilter = it }, label = { Text("User/LIVO ID") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
            OutlinedTextField(value = agencyIdFilter, onValueChange = { agencyIdFilter = it }, label = { Text("Agency ID") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = bdIdFilter, onValueChange = { bdIdFilter = it }, label = { Text("BD ID") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
            OutlinedTextField(value = panelIdFilter, onValueChange = { panelIdFilter = it }, label = { Text("Panel ID") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = txIdFilter, onValueChange = { txIdFilter = it }, label = { Text("Tx ID") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
            OutlinedTextField(value = statusFilter, onValueChange = { statusFilter = it }, label = { Text("Status") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
              onClick = {
                scope.launch {
                  generatedReport = repository.enterprise.generateReport(
                    ReportFilterQuery(
                      reportType = selectedReportType,
                      userIdFilter = userIdFilter,
                      agencyIdFilter = agencyIdFilter,
                      bdIdFilter = bdIdFilter,
                      panelIdFilter = panelIdFilter,
                      transactionIdFilter = txIdFilter,
                      statusFilter = statusFilter
                    )
                  )
                }
              },
              colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
              modifier = Modifier.weight(1f).height(48.dp)
            ) { Text("Run Query", fontWeight = FontWeight.Bold, fontSize = 11.5.sp) }

            Button(
              onClick = {
                val rep = generatedReport ?: return@Button
                runCatching {
                  val pdfFile = ReportExporter.exportToPdf(context, rep)
                  ReportExporter.shareExportedFile(context, pdfFile, "application/pdf")
                }.onFailure {
                  Toast.makeText(context, "PDF error: ${it.message}", Toast.LENGTH_SHORT).show()
                }
              },
              colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Crimson),
              modifier = Modifier.weight(1f).height(48.dp).testTag("export_pdf_button")
            ) { Text("Export PDF", fontWeight = FontWeight.Bold, fontSize = 11.5.sp) }

            Button(
              onClick = {
                val rep = generatedReport ?: return@Button
                runCatching {
                  val csvFile = ReportExporter.exportToCsv(context, rep)
                  ReportExporter.shareExportedFile(context, csvFile, "text/csv")
                }.onFailure {
                  Toast.makeText(context, "CSV error: ${it.message}", Toast.LENGTH_SHORT).show()
                }
              },
              colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Emerald),
              modifier = Modifier.weight(1f).height(48.dp).testTag("export_csv_button")
            ) { Text("Export Excel", fontWeight = FontWeight.Bold, fontSize = 11.5.sp) }
          }
        }
      }
    }

    generatedReport?.let { rep ->
      item {
        Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceElevated), modifier = Modifier.fillMaxWidth()) {
          Column(modifier = Modifier.padding(12.dp)) {
            Text(rep.reportType.displayName, color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(rep.summaryText, color = EnterpriseColors.Sky, fontSize = 12.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Text(rep.headers.joinToString(" | "), color = EnterpriseColors.TextMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
          }
        }
      }

      if (rep.rows.isEmpty()) {
        item {
          Text("No records matched the selected filter criteria.", color = EnterpriseColors.TextMuted, fontSize = 12.sp)
        }
      } else {
        items(rep.rows.take(80)) { row ->
          Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp)) {
              Text("${row.col1} • ${row.col2}", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              Text("${row.col3} | ${row.col4}", color = EnterpriseColors.GoldBright, fontSize = 11.sp)
              Text(row.col5, color = EnterpriseColors.TextMuted, fontSize = 10.sp)
            }
          }
        }
      }
    }
  }
}

/**
 * NOTIFICATIONS, LOGIN SESSIONS, IMMUTABLE AUDIT LOGS & OWNER DB BACKUP
 */
@Composable
fun NotificationsAndSecurityView(
  isNotificationsMode: Boolean,
  activePanel: EnterprisePanelEntity,
  repository: LivoRepository,
  notifications: List<NotificationEntity>,
  announcements: List<InternalAnnouncementEntity>,
  sessions: List<LoginSessionEntity>,
  auditLogs: List<AuditLogEntity>
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var backupPreview by remember { mutableStateOf<String?>(null) }

  LazyColumn(
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    if (isNotificationsMode) {
      item {
        EnterpriseSectionBanner(
          title = "Internal Notifications & Team Notices",
          subtitle = "Real-time alerts for approvals, commission settlements, suspensions, and expiry warnings.",
          badgeText = "${notifications.count { !it.isRead }} UNREAD",
          icon = Icons.Default.NotificationsActive
        )
      }
      if (announcements.isNotEmpty()) {
        item { Text("Team Announcements (${announcements.size})", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
        items(announcements, key = { it.id }) { ann ->
          Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceElevated), border = BorderStroke(0.8.dp, EnterpriseColors.GoldBorder), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp)) {
              Text(ann.title, color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
              Text(ann.content, color = EnterpriseColors.TextMain, fontSize = 12.sp)
              Text("By ${ann.senderName} • Target: ${ann.targetRole} • ${formatEnterpriseDate(ann.createdAt)}", color = EnterpriseColors.TextMuted, fontSize = 10.sp)
            }
          }
        }
      }
      item {
        Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
          Text("Account Notifications (${notifications.size})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          TextButton(onClick = { scope.launch { repository.markNotificationsRead(activePanel.userId) } }) {
            Text("Mark All Read", color = EnterpriseColors.Sky, fontSize = 11.sp)
          }
        }
      }
      items(notifications, key = { it.id }) { n ->
        Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), modifier = Modifier.fillMaxWidth()) {
          Column(modifier = Modifier.padding(12.dp)) {
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
              Text(n.title, color = if (n.isRead) EnterpriseColors.TextMuted else EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
              Text(formatEnterpriseDate(n.timestamp), color = EnterpriseColors.TextMuted, fontSize = 10.sp)
            }
            Text(n.content, color = EnterpriseColors.TextMain, fontSize = 11.5.sp)
          }
        }
      }
    } else {
      item {
        EnterpriseSectionBanner(
          title = "Security, Sessions, Backup & Audit Trail",
          subtitle = "Immutable audit logs recording previous/new values, active device login sessions, and sanitized Owner DB snapshots.",
          badgeText = "ZERO TRUST",
          icon = Icons.Default.Security
        )
      }

      if (activePanel.panelType == PanelType.OFFICIAL.name) {
        item {
          Button(
            onClick = {
              scope.launch {
                val res = repository.enterprise.exportSanitizedDatabaseBackupJson()
                res.onSuccess { backupPreview = it }.onFailure {
                  Toast.makeText(context, it.message ?: "Error", Toast.LENGTH_SHORT).show()
                }
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
            modifier = Modifier.fillMaxWidth().height(48.dp)
          ) {
            Icon(Icons.Default.Backup, contentDescription = "Generate Backup")
            Spacer(modifier = Modifier.width(6.dp))
            Text("Generate Owner Database Backup Snapshot", fontWeight = FontWeight.Bold)
          }
        }
      }

      backupPreview?.let { json ->
        item {
          Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceElevated), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp)) {
              Text("Sanitized Backup Snapshot Ready", color = EnterpriseColors.Emerald, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              Text(json.take(500), color = EnterpriseColors.TextMuted, fontSize = 10.5.sp)
            }
          }
        }
      }

      item {
        Text("Login Sessions & Security Events (${sessions.size})", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
      }
      items(sessions.take(15), key = { it.id }) { s ->
        Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), modifier = Modifier.fillMaxWidth()) {
          Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp).fillMaxWidth()) {
            Column {
              Text("${s.email} (LIVO ${s.userLivoId})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              Text("${s.deviceModel} • ${formatEnterpriseDate(s.loginAt)}", color = EnterpriseColors.TextMuted, fontSize = 10.5.sp)
            }
            EnterpriseStatusPill(if (s.isSuccess) "SUCCESS" else "FAILED", if (s.isSuccess) EnterpriseColors.Emerald else EnterpriseColors.Crimson)
          }
        }
      }

      item {
        Text("Immutable Audit Logs (${auditLogs.size})", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
      }
      items(auditLogs, key = { it.id }) { log ->
        Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), border = BorderStroke(0.6.dp, EnterpriseColors.BorderSubtle), modifier = Modifier.fillMaxWidth()) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
              Text(log.action, color = EnterpriseColors.Sky, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              Text(formatEnterpriseDate(log.timestamp), color = EnterpriseColors.TextMuted, fontSize = 10.sp)
            }
            Text("Actor: ${log.actorName} (${log.actorRole}) -> ${log.targetType}/${log.targetId}", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
            if (log.previousValue.isNotBlank() || log.newValue.isNotBlank()) {
              Text("Change: ${log.previousValue} -> ${log.newValue}", color = EnterpriseColors.GoldBright, fontSize = 10.5.sp)
            }
            if (log.reason.isNotBlank()) {
              Text("Reason: ${log.reason}", color = EnterpriseColors.TextMuted, fontSize = 10.5.sp)
            }
            Text(log.details, color = EnterpriseColors.TextMain, fontSize = 11.sp)
          }
        }
      }
    }
  }
}
