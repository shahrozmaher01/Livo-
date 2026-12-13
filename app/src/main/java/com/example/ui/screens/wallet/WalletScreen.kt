package com.example.ui.screens.wallet

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CoinTransactionEntity
import com.example.data.model.DiamondTransactionEntity
import com.example.data.repository.LivoRepository
import com.example.ui.components.EmptyStateView
import com.example.ui.components.LivoBrandLogo
import com.example.ui.components.LivoTopBar
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletScreen(
  repository: LivoRepository,
  onBackClick: () -> Unit
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val themeState = LocalLivoThemeState.current
  val currentUser by repository.currentUser.collectAsState()
  val userId = currentUser?.id ?: ""

  val wallet by repository.observeWallet(userId).collectAsState(initial = null)
  val transactions by repository.observeTransactions(userId).collectAsState(initial = emptyList())
  val diamondTransactions by repository.observeDiamondTransactions(userId).collectAsState(initial = emptyList())
  val exchangeTransactions by repository.observeExchangeTransactions(userId).collectAsState(initial = emptyList())
  val currencySettings by repository.observeCurrencySettings().collectAsState(initial = null)
  val rechargePackageEntities by repository.observeRechargePackagesFlow().collectAsState(initial = emptyList())
  val activePackages = remember(rechargePackageEntities, repository.rechargePackages) {
    if (rechargePackageEntities.isNotEmpty()) {
      rechargePackageEntities.map {
        com.example.data.model.RechargePackage(
          id = it.id,
          usdPrice = it.usdPrice,
          coinAmount = it.coinAmount,
          bonusCoins = it.bonusCoins,
          isPopular = it.isPopular
        )
      }
    } else {
      repository.rechargePackages
    }
  }

  // 0: Exchange Diamonds, 1: Recharge Coins, 2: History
  var selectedTab by remember { mutableStateOf(0) }
  var selectedPackageForCheckout by remember { mutableStateOf<com.example.data.model.RechargePackage?>(null) }
  var selectedProvider by remember { mutableStateOf(repository.paymentProviders.first()) }
  var isProcessingRecharge by remember { mutableStateOf(false) }

  // Exchange State
  var diamondsToExchangeInput by remember { mutableStateOf("1000") }
  var isProcessingExchange by remember { mutableStateOf(false) }

  // Ledger Filter State
  var ledgerFilter by remember { mutableStateOf("ALL") } // ALL, INCOME, SPENDING, GIFT, DIAMOND, EXCHANGE

  val filteredCoinTxs = remember(transactions, ledgerFilter) {
    when (ledgerFilter) {
      "INCOME" -> transactions.filter { it.amount > 0 }
      "SPENDING" -> transactions.filter { it.amount < 0 }
      "GIFT" -> transactions.filter { it.type == "GIFT_SEND" }
      "EXCHANGE" -> transactions.filter { it.description.contains("Exchange", true) || it.type == "EXCHANGE_CREDIT" }
      "DIAMOND" -> emptyList()
      else -> transactions
    }
  }

  val filteredDiaTxs = remember(diamondTransactions, ledgerFilter) {
    when (ledgerFilter) {
      "ALL", "DIAMOND" -> diamondTransactions
      "INCOME" -> diamondTransactions.filter { it.amount > 0 }
      "SPENDING" -> diamondTransactions.filter { it.amount < 0 }
      "GIFT" -> diamondTransactions.filter { it.type == "GIFT_REWARD" }
      "EXCHANGE" -> diamondTransactions.filter { it.type == "EXCHANGE_DEBIT" }
      else -> emptyList()
    }
  }

  val totalDiamondsEarned = remember(diamondTransactions) {
    diamondTransactions.filter { it.type == "GIFT_REWARD" }.sumOf { it.amount }
  }
  val availableDiamonds = wallet?.diamondBalance ?: 0L
  val diamondsAlreadyExchanged = remember(exchangeTransactions) {
    exchangeTransactions.sumOf { it.diamondsExchanged }
  }

  Scaffold(
    topBar = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
      ) {
        LivoTopBar(
          title = "Livo Wallet",
          onBackClick = onBackClick,
          actions = {
            LivoBrandLogo(size = 30.dp, showGlow = false)
            Spacer(modifier = Modifier.width(12.dp))
          }
        )
      }
    },
    containerColor = themeState.screenContainerColor
  ) { innerPadding ->
    LazyColumn(
      contentPadding = PaddingValues(bottom = 36.dp),
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
    ) {
      // 1. Dual-Currency Balance Hero Card (Coins & Diamonds ONLY)
      item {
        Card(
          shape = RoundedCornerShape(24.dp),
          colors = CardDefaults.cardColors(containerColor = Color.Transparent),
          border = BorderStroke(1.dp, LivoGold.copy(alpha = 0.45f)),
          modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .testTag("wallet_balance_card")
        ) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .background(
                Brush.linearGradient(
                  listOf(
                    Color(0xFF2E2410),
                    Color(0xFF1E1735),
                    Color(0xFF0F172A)
                  )
                )
              )
              .padding(20.dp)
          ) {
            Column {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
              ) {
                Text(
                  text = "Livo Account Balance",
                  color = LivoGoldLight,
                  fontSize = 13.sp,
                  fontWeight = FontWeight.Bold
                )
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = LivoGold.copy(alpha = 0.2f)
                ) {
                  Text(
                    text = "VERIFIED WALLET",
                    color = LivoGold,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                  )
                }
              }

              Spacer(modifier = Modifier.height(18.dp))

              // Available Coins & Available Diamonds Side-by-Side
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(text = "Available Coins", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                  Spacer(modifier = Modifier.height(2.dp))
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = "🪙", fontSize = 24.sp)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                      text = String.format("%,d", wallet?.balance ?: 0L),
                      color = Color.White,
                      fontSize = 24.sp,
                      fontWeight = FontWeight.ExtraBold,
                      modifier = Modifier.testTag("wallet_available_coins")
                    )
                  }
                }

                Column(
                  modifier = Modifier.weight(1f),
                  horizontalAlignment = Alignment.End
                ) {
                  Text(text = "Available Diamonds", color = LivoCyanLight, fontSize = 12.sp)
                  Spacer(modifier = Modifier.height(2.dp))
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = "💎", fontSize = 24.sp)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                      text = String.format("%,d", availableDiamonds),
                      color = Color(0xFF67E8F9),
                      fontSize = 24.sp,
                      fontWeight = FontWeight.ExtraBold,
                      modifier = Modifier.testTag("wallet_available_diamonds")
                    )
                  }
                }
              }

              Spacer(modifier = Modifier.height(16.dp))
              HorizontalDivider(color = Color(0xFF334155).copy(alpha = 0.6f))
              Spacer(modifier = Modifier.height(14.dp))

              // Summary Metrics + Exchange Action
              Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                  Column {
                    Text(text = "Diamonds Earned", color = Color(0xFF94A3B8), fontSize = 10.sp)
                    Text(
                      text = "${String.format("%,d", totalDiamondsEarned)} 💎",
                      color = Color(0xFF38BDF8),
                      fontSize = 12.sp,
                      fontWeight = FontWeight.Bold
                    )
                  }
                  Column {
                    Text(text = "Exchanged", color = Color(0xFF94A3B8), fontSize = 10.sp)
                    Text(
                      text = "${String.format("%,d", diamondsAlreadyExchanged)} 💎",
                      color = LivoGoldLight,
                      fontSize = 12.sp,
                      fontWeight = FontWeight.Bold
                    )
                  }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  Button(
                    onClick = { selectedTab = 1 },
                    colors = ButtonDefaults.buttonColors(containerColor = LivoGold),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 40.dp).testTag("wallet_hero_recharge_button")
                  ) {
                    Text("Recharge", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                  }
                  Button(
                    onClick = { selectedTab = 0 },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 40.dp)
                  ) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.White)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Exchange", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                  }
                }
              }
            }
          }
        }
      }

      // 2. Navigation Tabs (Exchange Diamonds, Recharge, History)
      item {
        TabRow(
          selectedTabIndex = selectedTab,
          containerColor = themeState.topBarContainerColor,
          contentColor = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.fillMaxWidth()
        ) {
          Tab(
            selected = selectedTab == 0,
            onClick = { selectedTab = 0 },
            text = { Text("Exchange", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
          )
          Tab(
            selected = selectedTab == 1,
            onClick = { selectedTab = 1 },
            text = { Text("Recharge", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
          )
          Tab(
            selected = selectedTab == 2,
            onClick = { selectedTab = 2 },
            text = { Text("History (${transactions.size + diamondTransactions.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
          )
        }
        Spacer(modifier = Modifier.height(14.dp))
      }

      // 3. Tab Contents
      when (selectedTab) {
        0 -> {
          item {
            val diamondsAmount = diamondsToExchangeInput.toLongOrNull() ?: 0L
            val feePercent = currencySettings?.diamondExchangeFeePercent ?: 30
            val feeEquivalent = (diamondsAmount * (feePercent / 100.0)).toLong()
            val coinsOutput = (diamondsAmount * ((100 - feePercent) / 100.0)).toLong()
            val userDiamondBalance = wallet?.diamondBalance ?: 0L

            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
              verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
              Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = themeState.elevatedCardColor),
                border = BorderStroke(1.dp, LivoViolet.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(modifier = Modifier.padding(18.dp)) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("💎 ➔ 🪙", fontSize = 20.sp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                      text = "Diamond-to-Coin Exchange",
                      color = MaterialTheme.colorScheme.onSurface,
                      fontWeight = FontWeight.Bold,
                      fontSize = 15.sp
                    )
                  }
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = "Convert your earned Diamonds into Coins for gifting or store items.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                  )
                }
              }

              // Exchange Calculator Card
              Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
                border = BorderStroke(0.8.dp, themeState.borderColor),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(
                  modifier = Modifier.padding(18.dp),
                  verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                  Text(
                    text = "Enter Diamonds to Exchange",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                  )

                  OutlinedTextField(
                    value = diamondsToExchangeInput,
                    onValueChange = { diamondsToExchangeInput = it.filter { char -> char.isDigit() } },
                    placeholder = { Text("e.g. 10000") },
                    leadingIcon = { Text("💎", fontSize = 18.sp) },
                    trailingIcon = {
                      TextButton(onClick = { diamondsToExchangeInput = userDiamondBalance.toString() }) {
                        Text("MAX", color = LivoCyan, fontWeight = FontWeight.Bold)
                      }
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                      focusedBorderColor = LivoViolet,
                      unfocusedBorderColor = themeState.borderColor,
                      focusedTextColor = MaterialTheme.colorScheme.onSurface,
                      unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                      .fillMaxWidth()
                      .testTag("wallet_exchange_input")
                  )

                  // Quick Selection Chips
                  LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    items(listOf(500L, 1000L, 5000L, 10000L, 50000L)) { amount ->
                      val chipLabel = if (amount >= 1000L) "${amount / 1000}K 💎" else "$amount 💎"
                      SuggestionChip(
                        onClick = { diamondsToExchangeInput = amount.toString() },
                        label = { Text(chipLabel, fontSize = 11.sp) },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                          containerColor = if (diamondsAmount == amount) LivoViolet.copy(alpha = 0.25f) else themeState.elevatedCardColor,
                          labelColor = if (diamondsAmount == amount) LivoViolet else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        border = BorderStroke(0.8.dp, if (diamondsAmount == amount) LivoViolet else themeState.borderColor)
                      )
                    }
                  }

                  HorizontalDivider(color = themeState.borderColor)

                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Text("Diamonds to Deduct", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    Text("-$diamondsAmount 💎", color = Color(0xFFF43F5E), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                  }

                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Text("Coins You Will Receive", color = LivoGold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text("+${String.format("%,d", coinsOutput)} 🪙", color = LivoGold, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                  }

                  Button(
                    onClick = {
                      if (diamondsAmount <= 0) {
                        Toast.makeText(context, "Please enter an amount of diamonds", Toast.LENGTH_SHORT).show()
                        return@Button
                      }
                      if (diamondsAmount > userDiamondBalance) {
                        Toast.makeText(
                          context,
                          "Insufficient diamonds. You have ${String.format("%,d", userDiamondBalance)} 💎",
                          Toast.LENGTH_SHORT
                        ).show()
                        return@Button
                      }

                      isProcessingExchange = true
                      coroutineScope.launch {
                        val res = repository.exchangeDiamondsToCoins(diamondsAmount)
                        isProcessingExchange = false
                        res.onSuccess { receipt ->
                          Toast.makeText(
                            context,
                            "Exchange completed! Credited ${String.format("%,d", receipt.coinsCredited)} Coins to your balance.",
                            Toast.LENGTH_LONG
                          ).show()
                          diamondsToExchangeInput = ""
                        }.onFailure { err ->
                          Toast.makeText(context, err.message ?: "Exchange failed", Toast.LENGTH_LONG).show()
                        }
                      }
                    },
                    enabled = !isProcessingExchange && diamondsAmount > 0 && diamondsAmount <= userDiamondBalance,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6)),
                    modifier = Modifier
                      .fillMaxWidth()
                      .height(48.dp)
                      .testTag("wallet_exchange_submit_button")
                  ) {
                    if (isProcessingExchange) {
                      CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp))
                    } else {
                      Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                      Spacer(modifier = Modifier.width(6.dp))
                      Text(
                        text = "Exchange for ${String.format("%,d", coinsOutput)} Coins",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                      )
                    }
                  }
                }
              }

              // Recent Exchange Receipts
              if (exchangeTransactions.isNotEmpty()) {
                Text(
                  text = "Recent Exchange History (${exchangeTransactions.size})",
                  color = MaterialTheme.colorScheme.onSurface,
                  fontWeight = FontWeight.Bold,
                  fontSize = 14.sp
                )
                exchangeTransactions.take(10).forEach { ex ->
                  Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
                    border = BorderStroke(0.8.dp, themeState.borderColor),
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween,
                      modifier = Modifier.padding(14.dp)
                    ) {
                      Column {
                        Text(
                          text = "Exchanged ${String.format("%,d", ex.diamondsExchanged)} 💎",
                          color = MaterialTheme.colorScheme.onSurface,
                          fontWeight = FontWeight.Bold,
                          fontSize = 13.sp
                        )
                        Text(
                          text = "Ref: ${ex.transactionId.take(12)}",
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                          fontSize = 10.sp
                        )
                      }
                      Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = LivoGold.copy(alpha = 0.2f)
                      ) {
                        Text(
                          text = "+${String.format("%,d", ex.coinsCredited)} 🪙",
                          color = LivoGold,
                          fontWeight = FontWeight.Bold,
                          fontSize = 12.sp,
                          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }

        1 -> {
          // Recharge Packages & Official Reseller Top-up Info
          item {
            Card(
              shape = RoundedCornerShape(16.dp),
              colors = CardDefaults.cardColors(containerColor = themeState.elevatedCardColor),
              border = BorderStroke(1.dp, LivoGold.copy(alpha = 0.4f)),
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
            ) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                  text = "Official Coin Recharge",
                  color = MaterialTheme.colorScheme.onSurface,
                  fontWeight = FontWeight.Bold,
                  fontSize = 15.sp
                )
                Text(
                  text = "Select an official package below or top up directly via an authorized Livo Coin Reseller using your 8-digit Livo ID (${currentUser?.livoId ?: ""}).",
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  fontSize = 12.sp,
                  lineHeight = 16.sp
                )
              }
            }
            Spacer(modifier = Modifier.height(12.dp))
          }

          items(activePackages, key = { it.id }) { pkg ->
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
              border = BorderStroke(
                width = if (pkg.isPopular) 1.2.dp else 0.8.dp,
                color = if (pkg.isPopular) LivoGold else themeState.borderColor
              ),
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 5.dp)
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.padding(14.dp)
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                      text = "🪙 ${String.format("%,d", pkg.coinAmount)} Coins",
                      color = MaterialTheme.colorScheme.onSurface,
                      fontWeight = FontWeight.ExtraBold,
                      fontSize = 15.sp
                    )
                    if (pkg.isPopular) {
                      Spacer(modifier = Modifier.width(6.dp))
                      Surface(shape = RoundedCornerShape(6.dp), color = LivoGold.copy(alpha = 0.22f)) {
                        Text(
                          "POPULAR",
                          color = LivoGold,
                          fontSize = 9.sp,
                          fontWeight = FontWeight.Black,
                          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                      }
                    }
                  }
                  if (pkg.bonusCoins > 0) {
                    Text(
                      text = "+${String.format("%,d", pkg.bonusCoins)} Bonus Coins",
                      color = SpeakingGreen,
                      fontSize = 11.5.sp,
                      fontWeight = FontWeight.SemiBold
                    )
                  }
                }
                Button(
                  onClick = { selectedPackageForCheckout = pkg },
                  colors = ButtonDefaults.buttonColors(containerColor = LivoGold),
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier.heightIn(min = 48.dp)
                ) {
                  Text(
                    text = "$${String.format(Locale.US, "%.2f", pkg.usdPrice)}",
                    color = Color.Black,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                  )
                }
              }
            }
          }
        }

        2 -> {
          // Transaction, Income & Spending History Tab
          item {
            LazyRow(
              contentPadding = PaddingValues(horizontal = 16.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              listOf(
                "ALL" to "All Activity",
                "INCOME" to "Income History",
                "SPENDING" to "Spending History",
                "GIFT" to "🎁 Gift Activity",
                "DIAMOND" to "💎 Diamonds",
                "EXCHANGE" to "🔄 Exchanges"
              ).forEach { (f, label) ->
                item {
                  FilterChip(
                    selected = ledgerFilter == f,
                    onClick = { ledgerFilter = f },
                    label = { Text(label, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                      selectedContainerColor = LivoViolet,
                      selectedLabelColor = Color.White,
                      containerColor = themeState.cardColor,
                      labelColor = MaterialTheme.colorScheme.onSurface
                    )
                  )
                }
              }
            }
            Spacer(modifier = Modifier.height(10.dp))
          }

          if (filteredCoinTxs.isEmpty() && filteredDiaTxs.isEmpty()) {
            item {
              EmptyStateView(
                icon = Icons.Default.Receipt,
                title = "No transaction history yet",
                description = "Your coin income, spending, diamond rewards, and exchanges will appear here."
              )
            }
          } else {
            items(filteredCoinTxs) { tx ->
              CoinTransactionCard(tx = tx, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }

            if (ledgerFilter in setOf("ALL", "INCOME", "SPENDING", "DIAMOND", "EXCHANGE")) {
              items(filteredDiaTxs) { dTx ->
                DiamondTransactionCard(tx = dTx, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
              }
            }
          }
        }
      }
    }

    if (selectedPackageForCheckout != null) {
      val pkg = selectedPackageForCheckout!!
      AlertDialog(
        onDismissRequest = { if (!isProcessingRecharge) selectedPackageForCheckout = null },
        containerColor = themeState.elevatedCardColor,
        title = {
          Text(
            text = "Confirm Coin Recharge",
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold
          )
        },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
              text = "${String.format("%,d", pkg.coinAmount + pkg.bonusCoins)} Coins for $${String.format(Locale.US, "%.2f", pkg.usdPrice)}",
              color = LivoGold,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 15.sp
            )
            Text("Choose Payment Method:", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            repository.paymentProviders.forEach { provider ->
              FilterChip(
                selected = selectedProvider.id == provider.id,
                onClick = { selectedProvider = provider },
                label = { Text("${provider.iconEmoji} ${provider.name}", fontSize = 12.sp) },
                modifier = Modifier.fillMaxWidth()
              )
            }
          }
        },
        confirmButton = {
          Button(
            onClick = {
              isProcessingRecharge = true
              coroutineScope.launch {
                val res = repository.rechargeCoins(pkg = pkg, paymentProvider = selectedProvider.name)
                isProcessingRecharge = false
                res.onSuccess {
                  selectedPackageForCheckout = null
                  Toast.makeText(context, "Coins credited to your wallet!", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                  Toast.makeText(context, err.message ?: "Recharge failed", Toast.LENGTH_LONG).show()
                }
              }
            },
            enabled = !isProcessingRecharge,
            colors = ButtonDefaults.buttonColors(containerColor = LivoGold),
            modifier = Modifier.heightIn(min = 48.dp)
          ) {
            Text(if (isProcessingRecharge) "Processing..." else "Pay & Recharge", color = Color.Black, fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          if (!isProcessingRecharge) {
            TextButton(onClick = { selectedPackageForCheckout = null }) {
              Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
        }
      )
    }
  }
}

@Composable
fun CoinTransactionCard(
  tx: CoinTransactionEntity,
  modifier: Modifier = Modifier
) {
  val themeState = LocalLivoThemeState.current
  val dateFormat = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
  val isCredit = tx.amount > 0

  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
    border = BorderStroke(0.6.dp, themeState.borderColor),
    modifier = modifier.fillMaxWidth()
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.padding(14.dp)
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = tx.description,
          color = MaterialTheme.colorScheme.onSurface,
          fontWeight = FontWeight.SemiBold,
          fontSize = 13.sp
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = "${dateFormat.format(Date(tx.timestamp))} • Ref: ${tx.transactionId.take(16)}",
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontSize = 10.sp
        )
      }

      Column(horizontalAlignment = Alignment.End) {
        Text(
          text = if (isCredit) "+${String.format("%,d", tx.amount)} 🪙" else "${String.format("%,d", tx.amount)} 🪙",
          color = if (isCredit) SpeakingGreen else LivoRose,
          fontWeight = FontWeight.Bold,
          fontSize = 14.sp
        )
        Text(
          text = "Bal: ${String.format("%,d", tx.balanceAfter)}",
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontSize = 10.sp
        )
      }
    }
  }
}

@Composable
fun DiamondTransactionCard(
  tx: DiamondTransactionEntity,
  modifier: Modifier = Modifier
) {
  val themeState = LocalLivoThemeState.current
  val dateFormat = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
  val isCredit = tx.amount > 0

  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = themeState.elevatedCardColor),
    border = BorderStroke(0.6.dp, Color(0xFF0284C7).copy(alpha = 0.45f)),
    modifier = modifier.fillMaxWidth()
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.padding(14.dp)
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = tx.description,
          color = MaterialTheme.colorScheme.onSurface,
          fontWeight = FontWeight.SemiBold,
          fontSize = 13.sp
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = "${dateFormat.format(Date(tx.timestamp))} • Ref: ${tx.transactionId.take(16)}",
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontSize = 10.sp
        )
      }

      Column(horizontalAlignment = Alignment.End) {
        Text(
          text = if (isCredit) "+${String.format("%,d", tx.amount)} 💎" else "${String.format("%,d", tx.amount)} 💎",
          color = if (isCredit) Color(0xFF0284C7) else Color(0xFFF43F5E),
          fontWeight = FontWeight.Bold,
          fontSize = 14.sp
        )
        Text(
          text = "Bal: ${String.format("%,d", tx.balanceAfter)} 💎",
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontSize = 10.sp
        )
      }
    }
  }
}
