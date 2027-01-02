package com.example.ui.screens.admin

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
import com.example.data.repository.EnterpriseManagementEngine
import com.example.data.repository.FinancialAnalyticsSummary
import com.example.data.repository.LivoRepository
import com.example.ui.screens.enterprise.*
import kotlinx.coroutines.launch

@Composable
fun SuperAdminWalletManagementView(
  repository: LivoRepository,
  initialSelectedUser: UserEntity? = null
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val users by repository.superAdmin.observeAllUsers().collectAsState(initial = emptyList())
  val wallets by repository.superAdmin.observeAllWallets().collectAsState(initial = emptyList())
  val walletByUser = remember(wallets) { wallets.associateBy { it.userId } }

  var searchQuery by remember { mutableStateOf("") }
  var adjustTarget by remember(initialSelectedUser) { mutableStateOf(initialSelectedUser) }

  val filtered = remember(searchQuery, users) {
    val q = searchQuery.trim()
    if (q.isBlank()) users else users.filter {
      it.livoId.toString().contains(q) || it.nickname.contains(q, true)
    }
  }

  LazyColumn(
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier.fillMaxSize().testTag("super_admin_wallet_view")
  ) {
    item {
      EnterpriseSectionBanner(
        title = "Module 4 — Wallet Management",
        subtitle = "Inspect real Coin & Diamond balances and apply atomic audited credits or debits.",
        badgeText = "${wallets.size} WALLETS",
        icon = Icons.Default.AccountBalanceWallet
      )
    }

    item {
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        label = { Text("Search User by MILO ID or Name") },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search wallets") },
        singleLine = true,
        colors = enterpriseTextFieldColors(),
        modifier = Modifier.fillMaxWidth()
      )
    }

    items(filtered, key = { it.id }) { u ->
      val w = walletByUser[u.id]
      Card(
        shape = RoundedCornerShape(12.dp),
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
            Text("${u.nickname} (MILO ${u.livoId})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text("Coins: ${formatCompactNumber(w?.balance ?: 0L)} • Diamonds: ${formatCompactNumber(w?.diamondBalance ?: 0L)}", color = EnterpriseColors.GoldBright, fontSize = 11.5.sp)
            Text("Recharged: ${formatCompactNumber(w?.totalRecharged ?: 0L)} • Spent: ${formatCompactNumber(w?.totalSpent ?: 0L)}", color = EnterpriseColors.TextMuted, fontSize = 10.sp)
          }
          Button(
            onClick = { adjustTarget = u },
            colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
            modifier = Modifier.heightIn(min = 48.dp).testTag("sa_wallet_adjust_${u.livoId}")
          ) { Text("Adjust", fontWeight = FontWeight.Bold, fontSize = 11.sp) }
        }
      }
    }
  }

  adjustTarget?.let { user ->
    val currentW = walletByUser[user.id]
    var coinDeltaText by remember { mutableStateOf("0") }
    var diamondDeltaText by remember { mutableStateOf("0") }
    var reason by remember { mutableStateOf("") }
    var confirmPending by remember { mutableStateOf(false) }

    AlertDialog(
      onDismissRequest = { adjustTarget = null },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Adjust Wallet: ${user.nickname}", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Current: ${formatCompactNumber(currentW?.balance ?: 0L)} Coins • ${formatCompactNumber(currentW?.diamondBalance ?: 0L)} Diamonds", color = EnterpriseColors.Sky, fontSize = 12.sp)
          OutlinedTextField(
            value = coinDeltaText,
            onValueChange = { coinDeltaText = it.filter { c -> c.isDigit() || c == '-' } },
            label = { Text("Coin Delta (+/-)") },
            colors = enterpriseTextFieldColors(),
            modifier = Modifier.fillMaxWidth().testTag("sa_wallet_coin_delta_input")
          )
          OutlinedTextField(
            value = diamondDeltaText,
            onValueChange = { diamondDeltaText = it.filter { c -> c.isDigit() || c == '-' } },
            label = { Text("Diamond Delta (+/-)") },
            colors = enterpriseTextFieldColors(),
            modifier = Modifier.fillMaxWidth().testTag("sa_wallet_diamond_delta_input")
          )
          OutlinedTextField(
            value = reason,
            onValueChange = { reason = it },
            label = { Text("Reason (Required for Audit)") },
            colors = enterpriseTextFieldColors(),
            modifier = Modifier.fillMaxWidth()
          )
          if (confirmPending) {
            Text("Tap Confirm Adjustment again to commit atomically to Room + Firestore.", color = EnterpriseColors.GoldPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (!confirmPending) {
              confirmPending = true
              return@Button
            }
            val cDelta = coinDeltaText.toLongOrNull() ?: 0L
            val dDelta = diamondDeltaText.toLongOrNull() ?: 0L
            scope.launch {
              val res = repository.superAdmin.adjustUserWalletAtomically(user.id, cDelta, dDelta, reason)
              Toast.makeText(context, res.fold({ "Updated wallet (${it.balance} Coins)" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              if (res.isSuccess) adjustTarget = null else confirmPending = false
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
          modifier = Modifier.testTag("sa_wallet_confirm_btn")
        ) { Text(if (confirmPending) "Confirm Adjustment" else "Review Adjustment") }
      },
      dismissButton = { TextButton(onClick = { adjustTarget = null }) { Text("Cancel", color = EnterpriseColors.TextMuted) } }
    )
  }
}

@Composable
fun SuperAdminCoinManagementView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val packages by repository.superAdmin.observeAllRechargePackages().collectAsState(initial = emptyList())
  val coinTxs by repository.superAdmin.observeAllCoinTransactions().collectAsState(initial = emptyList())
  val currencySettings by repository.observeCurrencySettings().collectAsState(initial = null)
  var subTab by remember { mutableIntStateOf(0) }
  var editingPkg by remember { mutableStateOf<RechargePackageEntity?>(null) }
  var confirmRefundTx by remember { mutableStateOf<CoinTransactionEntity?>(null) }

  Column(modifier = Modifier.fillMaxSize()) {
    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
    ) {
      item { FilterChip(selected = subTab == 0, onClick = { subTab = 0 }, label = { Text("Recharge Packages (${packages.size})", fontSize = 11.sp) }) }
      item { FilterChip(selected = subTab == 1, onClick = { subTab = 1 }, label = { Text("Coin Transactions (${coinTxs.size})", fontSize = 11.sp) }) }
      item { FilterChip(selected = subTab == 2, onClick = { subTab = 2 }, label = { Text("Rates & Currency", fontSize = 11.sp) }) }
    }

    if (subTab == 2) {
      CurrencyManagementAdminView(repository, currencySettings)
    } else {
      LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        if (subTab == 0) {
          item {
            Button(
              onClick = {
                editingPkg = RechargePackageEntity(id = "pkg_${System.currentTimeMillis()}", usdPrice = 1.0, coinAmount = 400000L, bonusCoins = 0L, isEnabled = true, sortOrder = packages.size + 1)
              },
              colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) { Text("Add Recharge Package", fontWeight = FontWeight.Bold) }
          }
          items(packages, key = { it.id }) { pkg ->
            Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), modifier = Modifier.fillMaxWidth()) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.padding(12.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("${formatCompactNumber(pkg.coinAmount)} Coins (+${formatCompactNumber(pkg.bonusCoins)} bonus)", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                  Text("$${pkg.usdPrice} USD • ID: ${pkg.id}", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
                }
                TextButton(onClick = { editingPkg = pkg }) { Text("Edit", color = EnterpriseColors.Sky, fontSize = 11.sp) }
                Switch(
                  checked = pkg.isEnabled,
                  onCheckedChange = { enabled ->
                    scope.launch {
                      repository.superAdmin.saveRechargePackage(pkg.copy(isEnabled = enabled))
                    }
                  }
                )
              }
            }
          }
        } else {
          items(coinTxs.take(80), key = { it.id }) { tx ->
            Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), modifier = Modifier.fillMaxWidth()) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.padding(10.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("${tx.type} • ${formatCompactNumber(tx.amount)} Coins", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                  Text("UID ${tx.userId.take(10)} • ${tx.description}", color = EnterpriseColors.TextMuted, fontSize = 10.sp)
                  Text("${tx.status} • ${formatEnterpriseDate(tx.timestamp)}", color = if (tx.status == "REFUNDED") EnterpriseColors.Crimson else EnterpriseColors.Sky, fontSize = 10.sp)
                }
                if (tx.status != "REFUNDED") {
                  OutlinedButton(onClick = { confirmRefundTx = tx }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                    Text("Refund", color = EnterpriseColors.Crimson, fontSize = 10.5.sp)
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  editingPkg?.let { pkg ->
    var priceText by remember(pkg) { mutableStateOf(pkg.usdPrice.toString()) }
    var coinsText by remember(pkg) { mutableStateOf(pkg.coinAmount.toString()) }
    var bonusText by remember(pkg) { mutableStateOf(pkg.bonusCoins.toString()) }
    AlertDialog(
      onDismissRequest = { editingPkg = null },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Save Recharge Package", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = priceText, onValueChange = { priceText = it }, label = { Text("USD Price") }, colors = enterpriseTextFieldColors())
          OutlinedTextField(value = coinsText, onValueChange = { coinsText = it.filter(Char::isDigit) }, label = { Text("Coin Amount") }, colors = enterpriseTextFieldColors())
          OutlinedTextField(value = bonusText, onValueChange = { bonusText = it.filter(Char::isDigit) }, label = { Text("Bonus Coins") }, colors = enterpriseTextFieldColors())
        }
      },
      confirmButton = {
        Button(
          onClick = {
            scope.launch {
              val res = repository.superAdmin.saveRechargePackage(
                pkg.copy(
                  usdPrice = priceText.toDoubleOrNull() ?: pkg.usdPrice,
                  coinAmount = coinsText.toLongOrNull() ?: pkg.coinAmount,
                  bonusCoins = bonusText.toLongOrNull() ?: pkg.bonusCoins
                )
              )
              Toast.makeText(context, res.fold({ "Package saved" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              editingPkg = null
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black)
        ) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { editingPkg = null }) { Text("Cancel", color = EnterpriseColors.TextMuted) } }
    )
  }

  confirmRefundTx?.let { tx ->
    AlertDialog(
      onDismissRequest = { confirmRefundTx = null },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Refund Transaction?", color = EnterpriseColors.Crimson, fontWeight = FontWeight.Bold) },
      text = { Text("Reverse ${formatCompactNumber(tx.amount)} Coins for ${tx.transactionId}?", color = EnterpriseColors.TextMuted, fontSize = 12.sp) },
      confirmButton = {
        Button(
          onClick = {
            scope.launch {
              val res = repository.superAdmin.refundCoinTransaction(tx.transactionId, "Super Official coin refund")
              Toast.makeText(context, res.fold({ "Refunded" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              confirmRefundTx = null
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Crimson)
        ) { Text("Confirm Refund") }
      },
      dismissButton = { TextButton(onClick = { confirmRefundTx = null }) { Text("Cancel", color = EnterpriseColors.TextMuted) } }
    )
  }
}

@Composable
fun SuperAdminDiamondManagementView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val wallets by repository.superAdmin.observeAllWallets().collectAsState(initial = emptyList())
  val diamondTxs by repository.superAdmin.observeAllDiamondTransactions().collectAsState(initial = emptyList())
  val payouts by repository.observeAllPayoutRequests().collectAsState(initial = emptyList())

  LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
    item {
      EnterpriseSectionBanner(
        title = "Module 6 — Diamond Management",
        subtitle = "Monitor platform Diamond holdings, exchange ledger, and approve or reject host payouts.",
        badgeText = "${formatCompactNumber(wallets.sumOf { it.diamondBalance })} 💎",
        icon = Icons.Default.Diamond
      )
    }

    item { Text("Payout Requests (${payouts.size})", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
    items(payouts, key = { it.id }) { req ->
      Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("${req.userName} (${req.userLivoId})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            EnterpriseStatusPill(req.status, if (req.status == "APPROVED") EnterpriseColors.Emerald else EnterpriseColors.GoldPrimary)
          }
          Text("${formatCompactNumber(req.diamondsAmount)} Diamonds -> $${String.format("%.2f", req.payoutUsdAmount)} USD • ${req.paymentMethod}", color = EnterpriseColors.Sky, fontSize = 11.sp)
          if (req.status == "PENDING") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              Button(
                onClick = {
                  scope.launch {
                    val res = repository.adminProcessPayout(req.id, true, "Approved by Super Official 10001001")
                    Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                  }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Emerald, contentColor = Color.Black),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
              ) { Text("Approve", fontWeight = FontWeight.Bold, fontSize = 11.sp) }
              Button(
                onClick = {
                  scope.launch {
                    val res = repository.adminProcessPayout(req.id, false, "Rejected by Super Official 10001001")
                    Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                  }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Crimson),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
              ) { Text("Reject & Refund", fontWeight = FontWeight.Bold, fontSize = 11.sp) }
            }
          }
        }
      }
    }

    item { Text("Diamond Transactions (${diamondTxs.size})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
    items(diamondTxs.take(50), key = { it.id }) { d ->
      Surface(shape = RoundedCornerShape(10.dp), color = EnterpriseColors.SurfaceCard, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.padding(10.dp)) {
          Column(modifier = Modifier.weight(1f)) {
            Text("${d.type} • ${formatCompactNumber(d.amount)} 💎", color = EnterpriseColors.Sky, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Text(d.description, color = EnterpriseColors.TextMuted, fontSize = 10.sp)
          }
          Text(formatEnterpriseDate(d.timestamp), color = EnterpriseColors.TextMuted, fontSize = 10.sp)
        }
      }
    }
  }
}

@Composable
fun SuperAdminVipControlView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val allPackages by repository.vip.observeAllVipPackagesAdmin().collectAsState(initial = emptyList())
  val vipOverrides by repository.enterprise.observeAllVipOverrides().collectAsState(initial = emptyList())
  var subTab by remember { mutableIntStateOf(0) }
  var overrideLivoId by remember { mutableStateOf("") }
  var overrideLevel by remember { mutableIntStateOf(1) }
  var overrideDays by remember { mutableStateOf("30") }
  var overrideReason by remember { mutableStateOf("") }
  var ceilingLivoId by remember { mutableStateOf("") }
  var ceilingLevel by remember { mutableIntStateOf(7) }

  var searchVipUserQuery by remember { mutableStateOf("") }
  var searchedVipUser by remember { mutableStateOf<UserEntity?>(null) }
  var searchedVipError by remember { mutableStateOf<String?>(null) }
  var isSearchingVipUser by remember { mutableStateOf(false) }

  val allUsersForVipSearch by repository.superAdmin.observeAllUsers().collectAsState(initial = emptyList())
  val searchedVipStatus by remember(searchedVipUser?.id) {
    val uid = searchedVipUser?.id
    if (uid != null) repository.vip.observeUserVip(uid)
    else kotlinx.coroutines.flow.flowOf<UserVipMembershipEntity?>(null)
  }.collectAsState(initial = null)

  Column(modifier = Modifier.fillMaxSize()) {
    Card(
      shape = RoundedCornerShape(12.dp),
      colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
      border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.55f)),
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 6.dp)
        .testTag("sa_vip_search_remove_card")
    ) {
      Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          "Search & Remove VIP by User ID",
          color = Color(0xFFFCA5A5),
          fontWeight = FontWeight.Bold,
          fontSize = 13.sp
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          OutlinedTextField(
            value = searchVipUserQuery,
            onValueChange = {
              searchVipUserQuery = it.filter(Char::isDigit)
              searchedVipError = null
            },
            label = { Text("MILO ID / Cute ID") },
            colors = enterpriseTextFieldColors(),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("sa_vip_search_id_input")
          )
          Button(
            onClick = {
              val idNum = searchVipUserQuery.trim().toLongOrNull()
              if (idNum == null) {
                searchedVipError = "Enter a valid numeric user ID"
                searchedVipUser = null
                return@Button
              }
              isSearchingVipUser = true
              searchedVipError = null
              scope.launch {
                val matched = allUsersForVipSearch.firstOrNull { it.livoId == idNum }
                  ?: runCatching { repository.searchUserByLivoIdOnline(idNum) }.getOrNull()
                if (matched == null) {
                  searchedVipUser = null
                  searchedVipError = "No user found for ID $idNum"
                } else {
                  searchedVipUser = matched
                }
                isSearchingVipUser = false
              }
            },
            enabled = !isSearchingVipUser,
            colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
            modifier = Modifier.heightIn(min = 48.dp).testTag("sa_vip_search_id_btn")
          ) {
            Text(if (isSearchingVipUser) "..." else "Search", fontWeight = FontWeight.Bold)
          }
        }
        searchedVipError?.let { err ->
          Text(err, color = Color(0xFFFCA5A5), fontSize = 11.5.sp)
        }
        searchedVipUser?.let { u ->
          val activeVip = searchedVipStatus?.takeIf {
            it.status == "ACTIVE" && it.vipLevel > 0 && (it.expiresAt <= 0L || it.expiresAt > System.currentTimeMillis())
          }
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = EnterpriseColors.SurfaceElevated,
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(u.nickname, color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(
                  text = "ID: ${u.livoId}",
                  color = EnterpriseColors.TextMuted,
                  fontSize = 11.sp
                )
                Text(
                  text = if (activeVip != null) "Active: VIP ${activeVip.vipLevel}" else "No active VIP",
                  color = if (activeVip != null) EnterpriseColors.GoldBright else EnterpriseColors.TextMuted,
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.SemiBold
                )
              }
              Button(
                onClick = {
                  scope.launch {
                    val res = repository.vip.adminSetVipLevelOverride(u.livoId, 0, 0, "Removed by Official")
                    res.fold(
                      onSuccess = {
                        Toast.makeText(context, "Removed VIP for ${u.nickname} (${u.livoId})", Toast.LENGTH_SHORT).show()
                      },
                      onFailure = {
                        Toast.makeText(context, it.message ?: "Failed to remove VIP", Toast.LENGTH_SHORT).show()
                      }
                    )
                  }
                },
                enabled = activeVip != null,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626), contentColor = Color.White),
                modifier = Modifier.heightIn(min = 48.dp).testTag("sa_vip_remove_btn")
              ) {
                Text("Remove VIP", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
              }
            }
          }
        }
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
      FilterChip(selected = subTab == 0, onClick = { subTab = 0 }, label = { Text("VIP 1–7 & Assign", fontSize = 11.sp) })
      FilterChip(selected = subTab == 1, onClick = { subTab = 1 }, label = { Text("Tier Toggles & Override", fontSize = 11.sp) })
    }
    if (subTab == 0) {
      OfficialVipAdminView(repository)
    } else {
      LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        item {
          Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
            border = BorderStroke(1.dp, EnterpriseColors.GoldBorder),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text("Role VIP Ceiling Override (Official Custom Grant)", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
              Text("Defaults: Official = VIP 7 • Manager = VIP 7 • Super Admin = VIP 4 • BD = VIP 3", color = EnterpriseColors.Sky, fontSize = 11.sp)
              OutlinedTextField(
                value = ceilingLivoId,
                onValueChange = { ceilingLivoId = it.filter(Char::isDigit) },
                label = { Text("Admin / BD MILO ID") },
                colors = enterpriseTextFieldColors(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("sa_vip_ceiling_livo_input")
              )
              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items((1..7).toList()) { lv ->
                  FilterChip(selected = ceilingLevel == lv, onClick = { ceilingLevel = lv }, label = { Text("Max VIP $lv", fontSize = 10.sp) })
                }
              }
              Button(
                onClick = {
                  val livo = ceilingLivoId.toLongOrNull() ?: return@Button
                  scope.launch {
                    val res = repository.enterprise.setAdminVipCeilingOverride(livo, ceilingLevel)
                    Toast.makeText(
                      context,
                      res.fold({ "Saved max VIP ${it.maxVipLevel} ceiling for $livo" }, { it.message ?: "Error" }),
                      Toast.LENGTH_SHORT
                    ).show()
                    if (res.isSuccess) ceilingLivoId = ""
                  }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Sky, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("sa_vip_ceiling_save_btn")
              ) { Text("Save Role VIP Ceiling Override", fontWeight = FontWeight.Bold) }
              if (vipOverrides.isNotEmpty()) {
                HorizontalDivider(color = EnterpriseColors.BorderSubtle)
                Text("Active Custom Overrides (${vipOverrides.size})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
                vipOverrides.forEach { ov ->
                  Text(
                    text = "• UID ${ov.userId.take(10)} (${ov.panelType}) -> Max VIP ${ov.maxVipLevel}",
                    color = EnterpriseColors.GoldBright,
                    fontSize = 11.sp
                  )
                }
              }
            }
          }
        }

        item {
          Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text("Direct VIP Level Override (0 = Revoke, 1–7 = Set)", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
              OutlinedTextField(value = overrideLivoId, onValueChange = { overrideLivoId = it.filter(Char::isDigit) }, label = { Text("Target User MILO ID") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items((0..7).toList()) { lv ->
                  FilterChip(selected = overrideLevel == lv, onClick = { overrideLevel = lv }, label = { Text(if (lv == 0) "VIP 0" else "VIP $lv", fontSize = 10.sp) })
                }
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = overrideDays, onValueChange = { overrideDays = it.filter(Char::isDigit) }, label = { Text("Days") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(0.5f))
                OutlinedTextField(value = overrideReason, onValueChange = { overrideReason = it }, label = { Text("Reason") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
              }
              Button(
                onClick = {
                  val livo = overrideLivoId.toLongOrNull() ?: return@Button
                  scope.launch {
                    val res = repository.vip.adminSetVipLevelOverride(livo, overrideLevel, overrideDays.toIntOrNull() ?: 30, overrideReason)
                    Toast.makeText(context, res.fold({ "Set VIP ${it.vipLevel} for $livo" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                  }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
              ) { Text("Apply VIP Override", fontWeight = FontWeight.Bold) }
            }
          }
        }

        item { Text("VIP 1–7 Store Tier Availability", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
        items((1..7).toList()) { lvl ->
          val tierPkgs = allPackages.filter { it.vipLevel == lvl }
          val anyEnabled = tierPkgs.any { it.isEnabled }
          Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("VIP Tier $lvl (${tierPkgs.count { it.isEnabled }}/${tierPkgs.size} packages enabled)", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Switch(
                  checked = anyEnabled,
                  onCheckedChange = { enabled -> scope.launch { repository.vip.adminToggleVipTierEnabled(lvl, enabled) } }
                )
              }
              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(tierPkgs, key = { it.id }) { pkg ->
                  FilterChip(
                    selected = pkg.isEnabled,
                    onClick = { scope.launch { repository.vip.adminToggleVipPackageEnabled(pkg.id, !pkg.isEnabled) } },
                    label = { Text("${pkg.durationDays}d (${formatCompactNumber(pkg.coinPrice)})", fontSize = 10.sp) }
                  )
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
fun SuperAdminFinancialAnalyticsView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var summary by remember { mutableStateOf<FinancialAnalyticsSummary?>(null) }
  var usdSummary by remember { mutableStateOf<EnterpriseManagementEngine.UsdAnalyticsSummary?>(null) }
  val adminTargets by repository.enterprise.observeAdminTargets().collectAsState(initial = emptyList())
  var refreshTick by remember { mutableIntStateOf(0) }

  var targetAssigneeLivo by remember { mutableStateOf("") }
  var targetPanelType by remember { mutableStateOf(PanelType.BD) }
  var targetPeriodKey by remember { mutableStateOf("MONTHLY") }
  var targetUsdText by remember { mutableStateOf("") }
  var targetDiamondsText by remember { mutableStateOf("") }

  LaunchedEffect(refreshTick) {
    summary = repository.superAdmin.getFinancialAnalyticsSummary()
    usdSummary = repository.enterprise.getUsdAnalyticsSummary()
  }

  val s = summary
  val u = usdSummary
  LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize().testTag("super_admin_analytics_view")) {
    item {
      EnterpriseSectionBanner(
        title = "Module 19 — USD ($) & Financial Analytics",
        subtitle = "Live USD ($) revenue metrics, coin & diamond totals, payouts, and Admin/BD performance targets.",
        badgeText = "LIVE USD $",
        icon = Icons.Default.Analytics
      )
    }

    item {
      OutlinedButton(onClick = { refreshTick++ }, border = BorderStroke(1.dp, EnterpriseColors.GoldBorder), modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Icon(Icons.Default.Refresh, contentDescription = "Refresh financial analytics", tint = EnterpriseColors.GoldBright)
        Spacer(modifier = Modifier.width(6.dp))
        Text("Refresh USD & Financial Metrics", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold)
      }
    }

    if (u != null) {
      item {
        Text(
          text = "Real USD ($) Revenue Overview (Rate: ${formatCompactNumber(u.coinsPerUsdRate)} Coins = $1 USD)",
          color = EnterpriseColors.GoldBright,
          fontWeight = FontWeight.Bold,
          fontSize = 13.5.sp
        )
      }
      val usdCards = listOf(
        Triple("Gross USD Revenue", "$${String.format("%.2f", u.grossRevenueUsd)}", EnterpriseColors.GoldPrimary),
        Triple("Daily USD Volume", "$${String.format("%.2f", u.dailyRevenueUsd)}", EnterpriseColors.Sky),
        Triple("Monthly USD Volume", "$${String.format("%.2f", u.monthlyRevenueUsd)}", EnterpriseColors.Emerald),
        Triple("Pending Payout USD", "$${String.format("%.2f", u.pendingPayoutUsd)}", EnterpriseColors.Crimson),
        Triple("Paid Out USD", "$${String.format("%.2f", u.totalPaidOutUsd)}", EnterpriseColors.Violet),
        Triple("Net USD Margin", "$${String.format("%.2f", u.netMarginUsd)}", EnterpriseColors.GoldBright)
      )
      items(usdCards.chunked(2)) { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          EnterpriseMetricCard(pair[0].first, pair[0].second, pair[0].third, Modifier.weight(1f))
          EnterpriseMetricCard(pair[1].first, pair[1].second, pair[1].third, Modifier.weight(1f))
        }
      }
    }

    if (s != null) {
      item {
        Text("Coins, Diamonds & Payout Ledger", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
      }
      val cards = listOf(
        Triple("Total Coins in Wallets", formatCompactNumber(s.totalCoinsInWallets), EnterpriseColors.GoldPrimary),
        Triple("Total Diamonds in Wallets", formatCompactNumber(s.totalDiamondsInWallets), EnterpriseColors.Sky),
        Triple("Total Recharged Coins", formatCompactNumber(s.totalRechargedCoins), EnterpriseColors.Emerald),
        Triple("Total Spent Coins", formatCompactNumber(s.totalSpentCoins), EnterpriseColors.Crimson),
        Triple("Gift Volume Coins", formatCompactNumber(s.totalGiftVolumeCoins), EnterpriseColors.GoldBright),
        Triple("Coin Transactions Count", "${s.totalCoinTransactions}", EnterpriseColors.Violet),
        Triple("Pending Payouts", "${s.pendingPayoutRequestsCount} ($${String.format("%.2f", s.pendingPayoutUsd)})", EnterpriseColors.GoldPrimary),
        Triple("Approved Payouts USD", "$${String.format("%.2f", s.totalApprovedPayoutUsd)}", EnterpriseColors.Emerald),
        Triple("Reseller Allocated Coins", formatCompactNumber(s.totalResellerAllocatedCoins), EnterpriseColors.Sky),
        Triple("Reseller Sold Coins", formatCompactNumber(s.totalResellerSoldCoins), EnterpriseColors.GoldBright),
        Triple("Commissions Settled", formatCompactNumber(s.totalCommissionSettledCoins), EnterpriseColors.Emerald),
        Triple("Net Coin Velocity", formatCompactNumber(s.totalRechargedCoins - s.totalSpentCoins), EnterpriseColors.TextMain)
      )
      items(cards.chunked(2)) { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          EnterpriseMetricCard(pair[0].first, pair[0].second, pair[0].third, Modifier.weight(1f))
          EnterpriseMetricCard(pair[1].first, pair[1].second, pair[1].third, Modifier.weight(1f))
        }
      }
    }

    item {
      Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(1.dp, EnterpriseColors.GoldBorder),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Assign Admin / Team Target (USD $ & Diamonds)", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
          OutlinedTextField(
            value = targetAssigneeLivo,
            onValueChange = { targetAssigneeLivo = it.filter(Char::isDigit) },
            label = { Text("Assignee MILO ID") },
            colors = enterpriseTextFieldColors(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("sa_target_livo_input")
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf(PanelType.MANAGER, PanelType.SUPER_ADMIN, PanelType.BD, PanelType.AGENCY, PanelType.COIN_RESELLER)) { pt ->
              FilterChip(
                selected = targetPanelType == pt,
                onClick = { targetPanelType = pt },
                label = { Text(pt.displayName, fontSize = 10.sp) }
              )
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = targetPeriodKey,
              onValueChange = { targetPeriodKey = it },
              label = { Text("Period (e.g. 2026-12)") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = targetUsdText,
              onValueChange = { targetUsdText = it.filter { c -> c.isDigit() || c == '.' } },
              label = { Text("Target USD ($)") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(0.8f).testTag("sa_target_usd_input")
            )
            OutlinedTextField(
              value = targetDiamondsText,
              onValueChange = { targetDiamondsText = it.filter(Char::isDigit) },
              label = { Text("Diamonds") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(0.8f)
            )
          }
          Button(
            onClick = {
              val livo = targetAssigneeLivo.toLongOrNull() ?: return@Button
              val usd = targetUsdText.toDoubleOrNull() ?: 0.0
              val diamonds = targetDiamondsText.toLongOrNull() ?: 0L
              scope.launch {
                val res = repository.enterprise.assignAdminTarget(livo, targetPanelType, targetPeriodKey, usd, diamonds)
                Toast.makeText(
                  context,
                  res.fold({ "Target ${it.targetId} assigned to ${it.assigneeName}" }, { it.message ?: "Error" }),
                  Toast.LENGTH_SHORT
                ).show()
                if (res.isSuccess) {
                  targetAssigneeLivo = ""
                  targetUsdText = ""
                  targetDiamondsText = ""
                }
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("sa_assign_target_btn")
          ) { Text("Assign Target", fontWeight = FontWeight.Bold) }
        }
      }
    }

    if (adminTargets.isNotEmpty()) {
      item {
        Text("Assigned Targets Progress (${adminTargets.size})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
      }
      items(adminTargets, key = { it.targetId }) { tgt ->
        val achievedUsd = tgt.achievedUsdCents / 100.0
        val goalUsd = tgt.targetUsdCents / 100.0
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = EnterpriseColors.SurfaceCard,
          border = BorderStroke(0.7.dp, EnterpriseColors.BorderSubtle),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
              Text("${tgt.assigneeName} (MILO ${tgt.assigneeLivoId}) • ${tgt.panelType}", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              EnterpriseStatusPill(tgt.status, if (tgt.status == "COMPLETED") EnterpriseColors.Emerald else EnterpriseColors.Sky)
            }
            Text(
              text = "Period: ${tgt.periodKey} • USD: $${String.format("%.2f", achievedUsd)} / $${String.format("%.2f", goalUsd)} • Diamonds: ${formatCompactNumber(tgt.achievedDiamonds)} / ${formatCompactNumber(tgt.targetDiamonds)}",
              color = EnterpriseColors.TextMuted,
              fontSize = 11.sp
            )
          }
        }
      }
    }
  }
}
