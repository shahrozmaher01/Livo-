package com.example.ui.screens.admin

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.*
import com.example.data.repository.CoinEconomyEngine
import com.example.data.repository.LivoRepository
import com.example.ui.screens.enterprise.EnterpriseColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ProfitDateFilter(val label: String) {
  ALL("All Time"),
  TODAY("Today"),
  YESTERDAY("Yesterday"),
  WEEK("This Week"),
  MONTH("This Month")
}

private enum class ProfitSourceFilter(val label: String, val key: String?) {
  ALL("All", null),
  GAME("Game (10%)", CoinEconomyRules.SOURCE_GAME),
  LUCKY_GIFT("Lucky (10%)", CoinEconomyRules.SOURCE_LUCKY_GIFT),
  EXCHANGE("Exchange (30%)", CoinEconomyRules.SOURCE_EXCHANGE),
  VIP("VIP (100%)", CoinEconomyRules.SOURCE_VIP),
  STORE("Store (100%)", CoinEconomyRules.SOURCE_STORE),
  LUCKY_BAG("LP Unclaimed", CoinEconomyRules.SOURCE_LUCKY_BAG),
  AGENCY_PAYOUT("Agency 2%", CoinEconomyRules.SOURCE_AGENCY_PAYOUT),
  ROOM_PAYOUT("Room 1%", CoinEconomyRules.SOURCE_ROOM_PAYOUT)
}

@Composable
fun CoinProfitAdminScreen(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsStateWithLifecycle()
  val isAuthorized = currentUser?.let { it.role == UserRole.OFFICIAL || it.isSuperOfficialAdmin() } == true

  if (!isAuthorized) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(24.dp),
      contentAlignment = Alignment.Center
    ) {
      Card(
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(1.dp, Color(0xFFEF4444)),
        shape = RoundedCornerShape(14.dp)
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(Icons.Default.Lock, contentDescription = "Restricted", tint = Color(0xFFEF4444), modifier = Modifier.size(32.dp))
          Text("Restricted Access", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
          Text(
            "Only authorized Official Panel administrators can view Coin Profit analytics.",
            color = Color(0xFFCBD5E1),
            fontSize = 13.sp
          )
        }
      }
    }
    return
  }

  val allProfitRecords by repository.coinEconomy.observeAllProfitRecords().collectAsStateWithLifecycle(initialValue = emptyList())
  val dashboardSummary by repository.coinEconomy.observeDashboardSummary().collectAsStateWithLifecycle(initialValue = CoinProfitDashboardSummary())
  val luckyTxs by repository.coinEconomy.observeAllLuckyGiftTransactions().collectAsStateWithLifecycle(initialValue = emptyList())
  val luckyAnalytics by repository.coinEconomy.observeLuckyGiftAnalytics().collectAsStateWithLifecycle(initialValue = LuckyGiftAnalyticsSummary())

  var selectedTab by remember { mutableIntStateOf(0) } // 0 = Profit Dashboard & Ledger, 1 = Lucky Gift Analytics
  var dateFilter by remember { mutableStateOf(ProfitDateFilter.ALL) }
  var sourceFilter by remember { mutableStateOf(ProfitSourceFilter.ALL) }
  var searchQuery by remember { mutableStateOf("") }
  var recordToReverse by remember { mutableStateOf<CoinProfitRecordEntity?>(null) }
  var reverseReason by remember { mutableStateOf("") }
  var reversing by remember { mutableStateOf(false) }

  val dateFormat = remember { SimpleDateFormat("dd MMM yyyy • HH:mm", Locale.getDefault()) }

  val filteredRecords by remember(allProfitRecords, dateFilter, sourceFilter, searchQuery) {
    derivedStateOf {
      val now = System.currentTimeMillis()
      val todayStart = CoinEconomyEngine.startOfDayMillis(now)
      val yesterdayStart = todayStart - 86_400_000L
      val weekStart = CoinEconomyEngine.startOfWeekMillis(now)
      val monthStart = CoinEconomyEngine.startOfMonthMillis(now)
      val q = searchQuery.trim().lowercase()

      allProfitRecords.filter { r ->
        val matchesDate = when (dateFilter) {
          ProfitDateFilter.ALL -> true
          ProfitDateFilter.TODAY -> r.timestamp >= todayStart
          ProfitDateFilter.YESTERDAY -> r.timestamp in yesterdayStart until todayStart
          ProfitDateFilter.WEEK -> r.timestamp >= weekStart
          ProfitDateFilter.MONTH -> r.timestamp >= monthStart
        }
        val matchesSource = sourceFilter.key == null || r.profitSource.equals(sourceFilter.key, ignoreCase = true)
        val matchesQuery = q.isEmpty() ||
          r.profitId.lowercase().contains(q) ||
          r.sourceTxId.lowercase().contains(q) ||
          r.username.lowercase().contains(q) ||
          r.userId.lowercase().contains(q) ||
          r.userLivoId.toString().contains(q) ||
          r.itemName.lowercase().contains(q)
        matchesDate && matchesSource && matchesQuery
      }
    }
  }

  Column(modifier = Modifier.fillMaxSize()) {
    // Sub-tab switcher
    TabRow(
      selectedTabIndex = selectedTab,
      containerColor = EnterpriseColors.SurfaceCard,
      contentColor = EnterpriseColors.GoldBright
    ) {
      Tab(
        selected = selectedTab == 0,
        onClick = { selectedTab = 0 },
        modifier = Modifier.heightIn(min = 48.dp).testTag("coin_profit_tab_dashboard"),
        text = { Text("Coin Profit", fontWeight = FontWeight.SemiBold, maxLines = 1) }
      )
      Tab(
        selected = selectedTab == 1,
        onClick = { selectedTab = 1 },
        modifier = Modifier.heightIn(min = 48.dp).testTag("coin_profit_tab_lucky"),
        text = { Text("Lucky Gift Analytics", fontWeight = FontWeight.SemiBold, maxLines = 1) }
      )
    }

    if (selectedTab == 0) {
      LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
      ) {
        // KPI Period Grid
        item {
          Text("Official Profit Overview", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 15.sp)
          Spacer(modifier = Modifier.height(6.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            ProfitKpiCard("Today", dashboardSummary.todayProfit, Color(0xFF10B981), Modifier.weight(1f))
            ProfitKpiCard("Yesterday", dashboardSummary.yesterdayProfit, Color(0xFF38BDF8), Modifier.weight(1f))
          }
          Spacer(modifier = Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            ProfitKpiCard("This Week", dashboardSummary.thisWeekProfit, Color(0xFFA855F7), Modifier.weight(1f))
            ProfitKpiCard("This Month", dashboardSummary.thisMonthProfit, Color(0xFFF59E0B), Modifier.weight(1f))
          }
          Spacer(modifier = Modifier.height(8.dp))
          ProfitKpiCard(
            label = "Total Lifetime Profit",
            value = dashboardSummary.lifetimeProfit,
            accent = EnterpriseColors.GoldBright,
            modifier = Modifier.fillMaxWidth(),
            subtitle = "Confirmed & net of refunds • Free Official Rewards excluded"
          )
        }

        // Profit by Source
        item {
          Text("Revenue Breakdown by Source", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          Spacer(modifier = Modifier.height(6.dp))
          Card(
            colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
            border = BorderStroke(0.8.dp, EnterpriseColors.GoldBorder),
            shape = RoundedCornerShape(12.dp)
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              SourceBreakdownRow("Game Profit", "10% of eligible bet amount", dashboardSummary.gameProfit, Color(0xFF38BDF8))
              SourceBreakdownRow("Lucky Gift Profit", "10% of eligible gift spend", dashboardSummary.luckyGiftProfit, Color(0xFFF43F5E))
              SourceBreakdownRow("Exchange Profit", "30% of configured exchange fee", dashboardSummary.exchangeProfit, Color(0xFFA855F7))
              SourceBreakdownRow("VIP Purchase Profit", "100% of paid VIP price (self & gift)", dashboardSummary.vipProfit, EnterpriseColors.GoldBright)
              SourceBreakdownRow("Store Purchase Profit", "100% of paid store sale price", dashboardSummary.storeProfit, Color(0xFF10B981))
              SourceBreakdownRow("Unclaimed Lucky Bag (LP)", "100% of leftover coins after 5s expiry", dashboardSummary.luckyBagProfit, Color(0xFFF59E0B))
              SourceBreakdownRow("Agency Daily Payout (2%)", "Auto-sent at 12:00 AM from Official Profit", -dashboardSummary.agencyDailyPayoutDeductions, Color(0xFFFB7185))
              SourceBreakdownRow("Room Weekly Payout (1%)", "Auto-sent Saturday 12:00 AM from Official Profit", -dashboardSummary.roomWeeklyPayoutDeductions, Color(0xFFFBBF24))
            }
          }
        }

        // Daily 10% Game Profit 24h Midnight Settlement Cycle
        item {
          val nowCal = remember { java.util.Calendar.getInstance() }
          val nextMidnight = remember(nowCal.timeInMillis) {
            (nowCal.clone() as java.util.Calendar).apply {
              add(java.util.Calendar.DAY_OF_YEAR, 1)
              set(java.util.Calendar.HOUR_OF_DAY, 0)
              set(java.util.Calendar.MINUTE, 0)
              set(java.util.Calendar.SECOND, 0)
              set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
          }
          val remainingMs = (nextMidnight - System.currentTimeMillis()).coerceAtLeast(0L)
          val hrs = remainingMs / 3_600_000L
          val mins = (remainingMs % 3_600_000L) / 60_000L
          val todayStartMs = remember { com.example.data.repository.CoinEconomyEngine.startOfDayMillis(System.currentTimeMillis()) }
          val yesterdayStartMs = todayStartMs - 86_400_000L
          val todayGameProfit = remember(allProfitRecords) {
            allProfitRecords.filter {
              it.profitSource == CoinEconomyRules.SOURCE_GAME &&
                it.timestamp >= todayStartMs &&
                (it.status == CoinEconomyRules.STATUS_CONFIRMED || it.status == CoinEconomyRules.STATUS_REFUNDED || it.status == CoinEconomyRules.STATUS_REVERSED)
            }.sumOf { it.officialProfitAmount }
          }
          val yesterdayGameProfit = remember(allProfitRecords) {
            allProfitRecords.filter {
              it.profitSource == CoinEconomyRules.SOURCE_GAME &&
                it.timestamp in yesterdayStartMs until todayStartMs &&
                (it.status == CoinEconomyRules.STATUS_CONFIRMED || it.status == CoinEconomyRules.STATUS_REFUNDED || it.status == CoinEconomyRules.STATUS_REVERSED)
            }.sumOf { it.officialProfitAmount }
          }
          Card(
            colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
            border = BorderStroke(0.9.dp, Color(0xFF38BDF8).copy(alpha = 0.65f)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("coin_profit_daily_game_cycle_card")
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
              ) {
                Text("Daily 10% Game Profit (24h Cycle)", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("12:00 AM in ${hrs}h ${mins}m", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
              }
              Text(
                "All games contribute 10% of every round bet directly to Official Panel Profit and roll over every midnight (24h).",
                color = Color(0xFF94A3B8),
                fontSize = 11.sp
              )
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ProfitKpiCard("Today 10% Accrued", todayGameProfit, Color(0xFF38BDF8), Modifier.weight(1f))
                ProfitKpiCard("Last 24h Settled", yesterdayGameProfit, Color(0xFF10B981), Modifier.weight(1f))
              }
            }
          }
        }

        // Automated Agency 2% Daily (12 AM) & Room Owner 1% Weekly (Saturday 12 AM) Payouts Card
        item {
          val nowMs = remember { System.currentTimeMillis() }
          val nextDailyMs = remember(nowMs) { com.example.data.repository.RoomAndAgencyPayoutEngine.nextDailyMidnightMillis(nowMs) }
          val nextSatMs = remember(nowMs) { com.example.data.repository.RoomAndAgencyPayoutEngine.nextSaturdayMidnightMillis(nowMs) }
          val dailyRemMs = (nextDailyMs - nowMs).coerceAtLeast(0L)
          val dailyHrs = dailyRemMs / 3_600_000L
          val dailyMins = (dailyRemMs % 3_600_000L) / 60_000L
          val satRemMs = (nextSatMs - nowMs).coerceAtLeast(0L)
          val satDays = satRemMs / 86_400_000L
          val satHrs = (satRemMs % 86_400_000L) / 3_600_000L
          Card(
            colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
            border = BorderStroke(0.9.dp, Color(0xFFFB7185).copy(alpha = 0.6f)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("coin_profit_room_agency_payouts_card")
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                "Agency & Room Auto-Payouts",
                color = Color(0xFFFDA4AF),
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
              )
              Text(
                "• Member gifts: 10% Diamonds go instantly to Agency Owner.\n" +
                  "• Daily 12:00 AM (in ${dailyHrs}h ${dailyMins}m): 2% of room sending auto-sent to Agency Owner from Official Profit.\n" +
                  "• Weekly Saturday 12:00 AM (in ${satDays}d ${satHrs}h): 1% of weekly room sending auto-sent to Room Owner.",
                color = Color(0xFFCBD5E1),
                fontSize = 11.sp,
                lineHeight = 16.sp
              )
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ProfitKpiCard("2% Agency Paid", dashboardSummary.agencyDailyPayoutDeductions, Color(0xFFFB7185), Modifier.weight(1f))
                ProfitKpiCard("1% Room Paid", dashboardSummary.roomWeeklyPayoutDeductions, Color(0xFFFBBF24), Modifier.weight(1f))
              }
            }
          }
        }

        // Store sub-categories breakdown
        if (dashboardSummary.storeByCategory.isNotEmpty()) {
          item {
            Card(
              colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
              border = BorderStroke(0.8.dp, Color(0xFF334155)),
              shape = RoundedCornerShape(12.dp)
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Store Profit by Category", color = Color(0xFF94A3B8), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                dashboardSummary.storeByCategory.entries.sortedByDescending { it.value }.forEach { (cat, amt) ->
                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(cat.replace('_', ' '), color = Color(0xFFE2E8F0), fontSize = 12.sp)
                    Text("${String.format(Locale.US, "%,d", amt)} Coins", color = Color(0xFF10B981), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                  }
                }
              }
            }
          }
        }

        // Filters & Search
        item {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = { Text("Search TX ID, User ID, Username, Item") },
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
            modifier = Modifier.fillMaxWidth().testTag("coin_profit_search_input")
          )
          Spacer(modifier = Modifier.height(8.dp))
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(ProfitDateFilter.values()) { df ->
              FilterChip(
                selected = dateFilter == df,
                onClick = { dateFilter = df },
                label = { Text(df.label, fontSize = 12.sp) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("coin_profit_date_${df.name.lowercase()}")
              )
            }
          }
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(ProfitSourceFilter.values()) { sf ->
              FilterChip(
                selected = sourceFilter == sf,
                onClick = { sourceFilter = sf },
                label = { Text(sf.label, fontSize = 12.sp) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("coin_profit_source_${sf.name.lowercase()}")
              )
            }
          }
        }

        item {
          Text(
            "Transaction History (${filteredRecords.size})",
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
          )
        }

        if (filteredRecords.isEmpty()) {
          item {
            Card(
              colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              Text(
                "No confirmed profit transactions match your filters yet.",
                color = Color(0xFF94A3B8),
                fontSize = 13.sp,
                modifier = Modifier.padding(18.dp)
              )
            }
          }
        } else {
          items(filteredRecords, key = { it.profitId }) { rec ->
            ProfitTransactionCard(
              record = rec,
              formattedTime = dateFormat.format(Date(rec.timestamp)),
              canReverse = !rec.isReversal && rec.status == CoinEconomyRules.STATUS_CONFIRMED,
              onReverseClick = {
                reverseReason = ""
                recordToReverse = rec
              }
            )
          }
        }
      }
    } else {
      // Lucky Gift Analytics Tab
      LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
      ) {
        item {
          Text("Lucky Gift Performance (20x / 50x / 100x / 500x)", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 15.sp)
          Spacer(modifier = Modifier.height(6.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            ProfitKpiCard("Total Gift Revenue", luckyAnalytics.totalGiftRevenueCoins, Color(0xFF38BDF8), Modifier.weight(1f))
            ProfitKpiCard("Official 10% Profit", luckyAnalytics.totalOfficialProfitCoins, Color(0xFF10B981), Modifier.weight(1f))
          }
          Spacer(modifier = Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            ProfitKpiCard("Today Revenue", luckyAnalytics.todayRevenueCoins, Color(0xFFA855F7), Modifier.weight(1f))
            ProfitKpiCard("Today Profit", luckyAnalytics.todayProfitCoins, EnterpriseColors.GoldBright, Modifier.weight(1f))
          }
          Spacer(modifier = Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            ProfitKpiCard("Month Revenue", luckyAnalytics.monthRevenueCoins, Color(0xFFF59E0B), Modifier.weight(1f))
            ProfitKpiCard("Month Profit", luckyAnalytics.monthProfitCoins, Color(0xFFF43F5E), Modifier.weight(1f))
          }
        }

        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
            border = BorderStroke(0.8.dp, EnterpriseColors.GoldBorder),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text("Multiplier Hit Counts", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                CoinEconomyRules.LUCKY_GIFT_MULTIPLIERS.forEach { mult ->
                  val count = luckyAnalytics.multiplierCounts[mult] ?: 0
                  Surface(
                    color = Color(0xFF1E293B),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                  ) {
                    Column(
                      modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                      horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                      Text("${mult}x", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                      Text("$count hits", color = Color(0xFFCBD5E1), fontSize = 11.sp)
                    }
                  }
                }
              }
              Text(
                "Total Rewards Paid: ${String.format(Locale.US, "%,d", luckyAnalytics.totalRewardsPaidCoins)} Coins • Verified Txs: ${luckyAnalytics.totalTransactions}",
                color = Color(0xFF94A3B8),
                fontSize = 11.sp
              )
            }
          }
        }

        item {
          Text("Lucky Gift History (${luckyTxs.size})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }

        if (luckyTxs.isEmpty()) {
          item {
            Card(
              colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              Text(
                "No Lucky Gift transactions recorded yet.",
                color = Color(0xFF94A3B8),
                fontSize = 13.sp,
                modifier = Modifier.padding(18.dp)
              )
            }
          }
        } else {
          items(luckyTxs, key = { it.id }) { tx ->
            Card(
              colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
              border = BorderStroke(0.6.dp, Color(0xFF334155)),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text("${tx.giftName} x${tx.quantity}", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                  val badgeColor = if (tx.multiplier > 0) Color(0xFFF59E0B) else Color(0xFF64748B)
                  Text(
                    if (tx.multiplier > 0) "${tx.multiplier}x WIN" else "No Bonus",
                    color = badgeColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                  )
                }
                Text(
                  "From ${tx.senderName} (ID ${tx.senderLivoId}) → ${tx.receiverName}",
                  color = Color(0xFFCBD5E1),
                  fontSize = 12.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Text(
                  "Spend: ${String.format(Locale.US, "%,d", tx.totalCoinsSpent)} • Profit: +${String.format(Locale.US, "%,d", tx.officialProfitCoins)} • Reward: ${String.format(Locale.US, "%,d", tx.rewardCoins)}",
                  color = Color(0xFF10B981),
                  fontSize = 11.sp
                )
                Text(
                  "Pool After: ${String.format(Locale.US, "%,d", tx.prizePoolAfterCoins)} • ${tx.status} • ${dateFormat.format(Date(tx.timestamp))}",
                  color = Color(0xFF94A3B8),
                  fontSize = 10.sp
                )
              }
            }
          }
        }
      }
    }
  }

  // Refund Reversal Confirmation Dialog
  recordToReverse?.let { target ->
    AlertDialog(
      onDismissRequest = { if (!reversing) recordToReverse = null },
      title = { Text("Reverse Profit Record?") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            "This marks TX ${target.sourceTxId} as REFUNDED and inserts an offsetting reversal row for -${String.format(Locale.US, "%,d", target.officialProfitAmount)} Coins.",
            fontSize = 13.sp
          )
          OutlinedTextField(
            value = reverseReason,
            onValueChange = { reverseReason = it },
            label = { Text("Reversal Reason") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("coin_profit_reverse_reason_input")
          )
        }
      },
      confirmButton = {
        Button(
          enabled = !reversing,
          onClick = {
            reversing = true
            scope.launch {
              val res = repository.coinEconomy.adminReverseProfitTransaction(target.profitId, reverseReason)
              reversing = false
              res.fold(
                onSuccess = {
                  Toast.makeText(context, "Profit reversed & logged.", Toast.LENGTH_SHORT).show()
                  recordToReverse = null
                },
                onFailure = { err ->
                  Toast.makeText(context, err.message ?: "Reversal failed", Toast.LENGTH_LONG).show()
                }
              )
            }
          },
          modifier = Modifier.heightIn(min = 48.dp).testTag("coin_profit_confirm_reverse_button")
        ) {
          Text(if (reversing) "Reversing..." else "Confirm Reverse")
        }
      },
      dismissButton = {
        TextButton(
          enabled = !reversing,
          onClick = { recordToReverse = null },
          modifier = Modifier.heightIn(min = 48.dp)
        ) {
          Text("Cancel")
        }
      }
    )
  }
}

@Composable
private fun ProfitKpiCard(
  label: String,
  value: Long,
  accent: Color,
  modifier: Modifier = Modifier,
  subtitle: String? = null
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
    border = BorderStroke(0.9.dp, accent.copy(alpha = 0.65f)),
    shape = RoundedCornerShape(12.dp),
    modifier = modifier
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
      Text(label, color = Color(0xFF94A3B8), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(
        text = "${String.format(Locale.US, "%,d", value)}",
        color = accent,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 17.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      Text(
        text = subtitle ?: "Coins",
        color = Color(0xFFCBD5E1),
        fontSize = 10.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

@Composable
private fun SourceBreakdownRow(label: String, rule: String, amount: Long, color: Color) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
      Text(rule, color = Color(0xFF94A3B8), fontSize = 11.sp)
    }
    Text(
      "${String.format(Locale.US, "%,d", amount)} Coins",
      color = color,
      fontWeight = FontWeight.Bold,
      fontSize = 13.sp
    )
  }
}

@Composable
private fun ProfitTransactionCard(
  record: CoinProfitRecordEntity,
  formattedTime: String,
  canReverse: Boolean,
  onReverseClick: () -> Unit
) {
  val statusColor = when (record.status) {
    CoinEconomyRules.STATUS_CONFIRMED -> Color(0xFF10B981)
    CoinEconomyRules.STATUS_REFUNDED, CoinEconomyRules.STATUS_REVERSED -> Color(0xFFEF4444)
    else -> Color(0xFFF59E0B)
  }
  Card(
    colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
    border = BorderStroke(0.7.dp, Color(0xFF334155)),
    shape = RoundedCornerShape(12.dp),
    modifier = Modifier.fillMaxWidth().testTag("coin_profit_tx_${record.profitId}")
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(
          "${record.profitSource} • ${record.profitPercentage}%",
          color = EnterpriseColors.GoldBright,
          fontWeight = FontWeight.Bold,
          fontSize = 12.sp
        )
        Surface(
          color = statusColor.copy(alpha = 0.18f),
          shape = RoundedCornerShape(999.dp)
        ) {
          Text(
            record.status,
            color = statusColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
          )
        }
      }
      Text(
        "${record.username} (ID ${record.userLivoId})",
        color = Color.White,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp
      )
      Text("TX: ${record.sourceTxId}", color = Color(0xFF94A3B8), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
          "Original: ${String.format(Locale.US, "%,d", record.originalTransactionAmount)}",
          color = Color(0xFFCBD5E1),
          fontSize = 12.sp
        )
        Text(
          "Profit: ${if (record.officialProfitAmount >= 0) "+" else ""}${String.format(Locale.US, "%,d", record.officialProfitAmount)}",
          color = if (record.officialProfitAmount >= 0) Color(0xFF10B981) else Color(0xFFEF4444),
          fontWeight = FontWeight.Bold,
          fontSize = 12.sp
        )
      }
      if (record.note.isNotBlank()) {
        Text(record.note, color = Color(0xFF94A3B8), fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(formattedTime, color = Color(0xFF64748B), fontSize = 10.sp)
        if (canReverse) {
          TextButton(
            onClick = onReverseClick,
            modifier = Modifier.heightIn(min = 48.dp).testTag("coin_profit_reverse_${record.profitId}")
          ) {
            Icon(Icons.Default.Undo, contentDescription = "Reverse", tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Reverse", color = Color(0xFFEF4444), fontSize = 12.sp)
          }
        }
      }
    }
  }
}
