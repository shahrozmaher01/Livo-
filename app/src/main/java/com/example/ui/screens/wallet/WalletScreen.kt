package com.example.ui.screens.wallet

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.CoinTransactionEntity
import com.example.data.model.DiamondTransactionEntity
import com.example.data.model.PayoutRequestEntity
import com.example.data.model.ResellerProfileEntity
import com.example.data.model.isSuperOfficialAdmin
import com.example.data.repository.LivoRepository
import com.example.ui.components.EmptyStateView
import com.example.ui.components.LivoBrandLogo
import com.example.ui.components.LivoMediaImage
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
  val isOfficial = currentUser?.isSuperOfficialAdmin() == true

  val wallet by repository.observeWallet(userId).collectAsState(initial = null)
  val transactions by repository.observeTransactions(userId).collectAsState(initial = emptyList())
  val diamondTransactions by repository.observeDiamondTransactions(userId).collectAsState(initial = emptyList())
  val exchangeTransactions by repository.observeExchangeTransactions(userId).collectAsState(initial = emptyList())
  val myWithdrawals by repository.observePayoutRequests(userId).collectAsState(initial = emptyList())
  val allWithdrawals by repository.observeAllPayoutRequests().collectAsState(initial = emptyList())
  val resellerWithdrawals by repository.observePayoutRequestsForReseller(userId).collectAsState(initial = emptyList())
  val activeResellers by repository.observeActiveResellers().collectAsState(initial = emptyList())
  val allUsers by repository.observeAllUsers().collectAsState(initial = emptyList())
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

  val myResellerProfile = remember(activeResellers, userId) {
    activeResellers.firstOrNull { it.userId == userId }
  }
  val incomingResellerOrders = remember(isOfficial, allWithdrawals, resellerWithdrawals) {
    if (isOfficial) {
      allWithdrawals.filter { it.resellerId.isNotBlank() || it.status == "PENDING" }
    } else {
      resellerWithdrawals
    }
  }

  // 0: Exchange Diamonds, 1: Recharge Coins (No-Op UI), 2: Withdraw via Resellers, 3: History
  var selectedTab by remember { mutableStateOf(0) }

  // Exchange State
  var diamondsToExchangeInput by remember { mutableStateOf("1000") }
  var isProcessingExchange by remember { mutableStateOf(false) }

  // Reseller Withdrawal State
  var resellerSearchQuery by remember { mutableStateOf("") }
  var selectedResellerForWithdraw by remember { mutableStateOf<ResellerProfileEntity?>(null) }
  var showResellerSettingsDialog by remember { mutableStateOf(false) }

  // Ledger Filter State
  var ledgerFilter by remember { mutableStateOf("ALL") } // ALL, INCOME, SPENDING, GIFT, DIAMOND, EXCHANGE

  val userAvatarById = remember(allUsers) {
    allUsers.associate { it.id to it.photoBase64.ifBlank { it.avatarUrl } }
  }

  val filteredResellers = remember(activeResellers, resellerSearchQuery, userId) {
    val q = resellerSearchQuery.trim()
    activeResellers.filter { r ->
      r.userId != userId && (
        q.isBlank() ||
          r.name.contains(q, ignoreCase = true) ||
          r.resellerId.contains(q, ignoreCase = true) ||
          r.userLivoId.toString().contains(q)
        )
    }
  }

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

  if (selectedTab == 2) {
    ExchangeToResellerWalletScreen(
      repository = repository,
      availableDiamonds = availableDiamonds,
      activeResellers = activeResellers,
      userAvatarById = userAvatarById,
      myWithdrawals = myWithdrawals,
      incomingResellerOrders = incomingResellerOrders,
      myResellerProfile = myResellerProfile,
      isOfficial = isOfficial,
      feePercent = currencySettings?.diamondExchangeFeePercent ?: 30,
      diamondsPerUsd = currencySettings?.diamondsPerUsdWithdrawal ?: 500_000L,
      onBackClick = { selectedTab = 0 },
      onOpenResellerSettings = { showResellerSettingsDialog = true },
      onRefreshBalance = {
        coroutineScope.launch {
          runCatching { repository.database.walletDao().getWallet(userId) }
          Toast.makeText(context, "Balance refreshed", Toast.LENGTH_SHORT).show()
        }
      },
      onSubmitWithdrawal = { reseller, amount, account, holder, bank ->
        repository.submitResellerDiamondWithdrawal(
          resellerId = reseller.resellerId,
          diamondsAmount = amount,
          paymentMethod = bank,
          accountDetails = account,
          accountHolderName = holder
        )
      },
      onCancelWithdrawal = { req ->
        coroutineScope.launch {
          val res = repository.updateResellerWithdrawalStatus(req.requestId, "CANCELLED", "Cancelled by requester")
          Toast.makeText(context, res.fold({ it }, { it.message ?: "Cancel failed" }), Toast.LENGTH_LONG).show()
        }
      },
      onUpdateOrderStatus = { order, status, note, proofUrl, txId ->
        coroutineScope.launch {
          val res = repository.updateResellerWithdrawalStatus(
            requestId = order.requestId,
            newStatus = status,
            note = note,
            paymentProofUrl = proofUrl,
            paymentTransactionId = txId
          )
          Toast.makeText(context, res.fold({ it }, { it.message ?: "Failed" }), Toast.LENGTH_LONG).show()
        }
      }
    )

    if (showResellerSettingsDialog && myResellerProfile != null) {
      ResellerSettingsDialog(
        reseller = myResellerProfile,
        onDismiss = { showResellerSettingsDialog = false },
        onSave = { contact, methods, rate, currency, minD, maxD, isOnline ->
          coroutineScope.launch {
            val res = repository.enterprise.updateResellerWithdrawalConfig(
              resellerId = myResellerProfile.resellerId,
              contactInfo = contact,
              paymentMethods = methods,
              exchangeRatePer10kDiamonds = rate,
              currencyCode = currency,
              minWithdrawalDiamonds = minD,
              maxWithdrawalDiamonds = maxD,
              isOnline = isOnline
            )
            res.onSuccess {
              showResellerSettingsDialog = false
              Toast.makeText(context, "Reseller profile updated & synced.", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
              Toast.makeText(context, err.message ?: "Save failed", Toast.LENGTH_LONG).show()
            }
          }
        }
      )
    }
    return
  }

  Scaffold(
    topBar = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
      ) {
        LivoTopBar(
          title = "MILO Wallet",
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
      // 1. Dual-Currency Balance Hero Card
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
                  text = "MILO Account Balance",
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

              Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                  Column {
                    Text(text = "Earned", color = Color(0xFF94A3B8), fontSize = 10.sp)
                    Text(
                      text = "${String.format("%,d", totalDiamondsEarned)} 💎",
                      color = Color(0xFF38BDF8),
                      fontSize = 11.5.sp,
                      fontWeight = FontWeight.Bold
                    )
                  }
                  Column {
                    Text(text = "Exchanged", color = Color(0xFF94A3B8), fontSize = 10.sp)
                    Text(
                      text = "${String.format("%,d", diamondsAlreadyExchanged)} 💎",
                      color = LivoGoldLight,
                      fontSize = 11.5.sp,
                      fontWeight = FontWeight.Bold
                    )
                  }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  Button(
                    onClick = {}, // Strictly non-functional / no-op Online Recharge CTA
                    colors = ButtonDefaults.buttonColors(containerColor = LivoGold),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("wallet_hero_recharge_button")
                  ) {
                    Text("Recharge", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                  }
                  Button(
                    onClick = { selectedTab = 2 },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("wallet_hero_withdraw_button")
                  ) {
                    Text("Withdraw", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                  }
                }
              }
            }
          }
        }
      }

      // 2. Navigation Tabs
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
            text = { Text("Exchange", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1) }
          )
          Tab(
            selected = selectedTab == 1,
            onClick = { selectedTab = 1 },
            text = { Text("Recharge", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1) }
          )
          Tab(
            selected = selectedTab == 2,
            onClick = { selectedTab = 2 },
            text = { Text("Withdraw", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1) }
          )
          Tab(
            selected = selectedTab == 3,
            onClick = { selectedTab = 3 },
            text = { Text("History", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1) }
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
                      TextButton(
                        onClick = { diamondsToExchangeInput = userDiamondBalance.toString() },
                        modifier = Modifier.heightIn(min = 48.dp)
                      ) {
                        Text("MAX", color = LivoCyan, fontWeight = FontWeight.Bold)
                      }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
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
          // Online Recharge UI kept visible, strictly NO-OP on all package cards, Recharge CTAs, and Pay actions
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
                  text = "Official packages for MILO ID (${currentUser?.livoId ?: ""}). Online checkout is currently disabled; contact an authorized MILO Coin Reseller to top up your balance.",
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
                .testTag("recharge_package_card_${pkg.id}")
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
                  onClick = {}, // Strictly non-functional / no-op on click
                  colors = ButtonDefaults.buttonColors(containerColor = LivoGold),
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("recharge_package_button_${pkg.id}")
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
          // Diamond Withdrawal Through Authorized Coin Resellers
          item {
            Column(
              verticalArrangement = Arrangement.spacedBy(12.dp),
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
            ) {
              Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = themeState.elevatedCardColor),
                border = BorderStroke(1.dp, LivoCyan.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(16.dp)) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = LivoCyan, modifier = Modifier.size(20.dp))
                      Spacer(modifier = Modifier.width(8.dp))
                      Text(
                        text = "Reseller Diamond Withdrawal",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                      )
                    }
                    Text(
                      text = "${String.format("%,d", availableDiamonds)} 💎",
                      color = LivoCyan,
                      fontWeight = FontWeight.ExtraBold,
                      fontSize = 14.sp
                    )
                  }
                  Text(
                    text = "Select an active verified Coin Reseller below to withdraw Diamonds. MILO holds your diamonds until the reseller completes offline cash settlement.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                  )
                  Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = LivoGold.copy(alpha = 0.14f),
                    border = BorderStroke(0.7.dp, LivoGold.copy(alpha = 0.4f))
                  ) {
                    Text(
                      text = "Offline Settlement Notice: Payment is settled directly offline between you and your chosen reseller. Rejected or cancelled requests auto-refund diamonds.",
                      color = LivoGoldLight,
                      fontSize = 11.sp,
                      modifier = Modifier.padding(10.dp)
                    )
                  }
                }
              }

              if (myResellerProfile != null || isOfficial) {
                Card(
                  shape = RoundedCornerShape(16.dp),
                  colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
                  border = BorderStroke(1.dp, LivoGold.copy(alpha = 0.55f)),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(14.dp)) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween,
                      modifier = Modifier.fillMaxWidth()
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = if (myResellerProfile != null) "Reseller Withdrawal Desk (${myResellerProfile.resellerId})" else "Official Reseller Orders Desk",
                          color = LivoGold,
                          fontWeight = FontWeight.ExtraBold,
                          fontSize = 14.sp
                        )
                        Text(
                          text = if (myResellerProfile != null) {
                            "${if (myResellerProfile.isOnline) "Online" else "Offline"} • Rate: ${myResellerProfile.exchangeRatePer10kDiamonds} ${myResellerProfile.currencyCode} / 10K 💎"
                          } else {
                            "Super Official Admin oversight for reseller withdrawal requests"
                          },
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                          fontSize = 11.5.sp
                        )
                      }
                      if (myResellerProfile != null) {
                        OutlinedButton(
                          onClick = { showResellerSettingsDialog = true },
                          modifier = Modifier.heightIn(min = 48.dp).testTag("reseller_desk_settings_button")
                        ) {
                          Text("Configure", fontSize = 12.sp, color = LivoGold)
                        }
                      }
                    }

                    if (incomingResellerOrders.isEmpty()) {
                      Text(
                        text = "No incoming reseller withdrawal requests.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                      )
                    } else {
                      incomingResellerOrders.take(15).forEach { order ->
                        ResellerOrderActionCard(
                          order = order,
                          onUploadProof = { uri -> repository.uploadPaymentProofImage(uri) },
                          onUpdateStatus = { status, note, proofUrl, txId ->
                            coroutineScope.launch {
                              val res = repository.updateResellerWithdrawalStatus(
                                requestId = order.requestId,
                                newStatus = status,
                                note = note,
                                paymentProofUrl = proofUrl,
                                paymentTransactionId = txId
                              )
                              Toast.makeText(context, res.fold({ it }, { it.message ?: "Failed" }), Toast.LENGTH_LONG).show()
                            }
                          }
                        )
                      }
                    }
                  }
                }
              }

              OutlinedTextField(
                value = resellerSearchQuery,
                onValueChange = { resellerSearchQuery = it },
                placeholder = { Text("Search resellers by name, MILO ID, or RSL ID", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = LivoCyan) },
                trailingIcon = {
                  if (resellerSearchQuery.isNotEmpty()) {
                    IconButton(onClick = { resellerSearchQuery = "" }, modifier = Modifier.size(48.dp)) {
                      Icon(Icons.Default.Close, contentDescription = "Clear search")
                    }
                  }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("reseller_search_input")
              )

              Text(
                text = "Verified Coin Resellers (${filteredResellers.size})",
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
              )
            }
            Spacer(modifier = Modifier.height(8.dp))
          }

          if (filteredResellers.isEmpty()) {
            item {
              EmptyStateView(
                icon = Icons.Default.Storefront,
                title = "No matching resellers available",
                description = "Active verified Coin Resellers assigned by Official Admin will appear here."
              )
            }
          } else {
            items(filteredResellers, key = { it.resellerId }) { reseller ->
              val resolvedAvatar = reseller.avatarUrl.ifBlank { userAvatarById[reseller.userId].orEmpty() }
              ResellerDirectoryCard(
                reseller = reseller,
                avatarModel = resolvedAvatar,
                onClick = { selectedResellerForWithdraw = reseller },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
              )
            }
          }

          item {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
              text = "My Withdrawal Requests (${myWithdrawals.size})",
              color = MaterialTheme.colorScheme.onSurface,
              fontWeight = FontWeight.Bold,
              fontSize = 14.sp,
              modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
          }

          if (myWithdrawals.isEmpty()) {
            item {
              Text(
                text = "You haven't submitted any reseller withdrawal requests yet.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 16.dp)
              )
            }
          } else {
            items(myWithdrawals, key = { it.requestId }) { req ->
              UserWithdrawalHistoryCard(
                req = req,
                onCancel = {
                  coroutineScope.launch {
                    val res = repository.updateResellerWithdrawalStatus(req.requestId, "CANCELLED", "Cancelled by requester")
                    Toast.makeText(context, res.fold({ it }, { it.message ?: "Cancel failed" }), Toast.LENGTH_LONG).show()
                  }
                },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
              )
            }
          }
        }

        3 -> {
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

    if (selectedResellerForWithdraw != null) {
      val reseller = selectedResellerForWithdraw!!
      val resolvedAvatar = reseller.avatarUrl.ifBlank { userAvatarById[reseller.userId].orEmpty() }
      ResellerWithdrawalSheetDialog(
        reseller = reseller,
        avatarModel = resolvedAvatar,
        availableDiamonds = availableDiamonds,
        onDismiss = { selectedResellerForWithdraw = null },
        onSubmit = { amount, method, details, holderName ->
          val res = repository.submitResellerDiamondWithdrawal(
            resellerId = reseller.resellerId,
            diamondsAmount = amount,
            paymentMethod = method,
            accountDetails = details,
            accountHolderName = holderName
          )
          res.onSuccess {
            selectedResellerForWithdraw = null
            Toast.makeText(context, "Withdrawal ${it.requestId} submitted! Diamonds held securely.", Toast.LENGTH_LONG).show()
          }.onFailure { err ->
            Toast.makeText(context, err.message ?: "Withdrawal failed", Toast.LENGTH_LONG).show()
          }
        }
      )
    }

    if (showResellerSettingsDialog && myResellerProfile != null) {
      ResellerSettingsDialog(
        reseller = myResellerProfile,
        onDismiss = { showResellerSettingsDialog = false },
        onSave = { contact, methods, rate, currency, minD, maxD, isOnline ->
          coroutineScope.launch {
            val res = repository.enterprise.updateResellerWithdrawalConfig(
              resellerId = myResellerProfile.resellerId,
              contactInfo = contact,
              paymentMethods = methods,
              exchangeRatePer10kDiamonds = rate,
              currencyCode = currency,
              minWithdrawalDiamonds = minD,
              maxWithdrawalDiamonds = maxD,
              isOnline = isOnline
            )
            res.onSuccess {
              showResellerSettingsDialog = false
              Toast.makeText(context, "Reseller profile updated & synced.", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
              Toast.makeText(context, err.message ?: "Save failed", Toast.LENGTH_LONG).show()
            }
          }
        }
      )
    }
  }
}

@Composable
private fun ResellerDirectoryCard(
  reseller: ResellerProfileEntity,
  avatarModel: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val themeState = LocalLivoThemeState.current
  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
    border = BorderStroke(0.9.dp, if (reseller.isOnline) LivoCyan.copy(alpha = 0.5f) else themeState.borderColor),
    modifier = modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .testTag("reseller_card_${reseller.resellerId}")
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.padding(14.dp)
    ) {
      Box(
        contentAlignment = Alignment.BottomEnd,
        modifier = Modifier.size(48.dp)
      ) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(themeState.elevatedCardColor)
        ) {
          if (avatarModel.isNotBlank()) {
            LivoMediaImage(
              model = avatarModel,
              contentDescription = reseller.name,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize()
            )
          } else {
            Icon(Icons.Default.Person, contentDescription = null, tint = LivoCyan, modifier = Modifier.size(26.dp))
          }
        }
        Box(
          modifier = Modifier
            .size(12.dp)
            .clip(CircleShape)
            .background(if (reseller.isOnline) SpeakingGreen else Color(0xFF64748B))
        )
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = reseller.name,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
            fontSize = 14.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          if (reseller.isSuperReseller) {
            Surface(shape = RoundedCornerShape(6.dp), color = LivoGold.copy(alpha = 0.2f)) {
              Text("SUPER", color = LivoGold, fontSize = 9.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
            }
          }
        }
        Text(
          text = "ID: ${reseller.userLivoId} • ${reseller.resellerId} • ${if (reseller.isOnline) "Online" else "Offline"}",
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontSize = 11.sp
        )
        Text(
          text = "Rate: $${String.format(Locale.US, "%.4f", reseller.exchangeRatePer10kDiamonds).trimEnd('0').trimEnd('.')} USD / 10K 💎 • Orders: ${reseller.successfulOrders}",
          color = LivoCyan,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.SemiBold
        )
      }

      Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        modifier = Modifier.heightIn(min = 48.dp)
      ) {
        Text("Select", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
      }
    }
  }
}

@Composable
private fun ResellerWithdrawalSheetDialog(
  reseller: ResellerProfileEntity,
  avatarModel: String,
  availableDiamonds: Long,
  onDismiss: () -> Unit,
  onSubmit: suspend (Long, String, String, String) -> Unit
) {
  val themeState = LocalLivoThemeState.current
  val scope = rememberCoroutineScope()
  val methods = remember(reseller.paymentMethods) {
    val base = reseller.paymentMethods.split(",").map { it.trim() }.filter { it.isNotBlank() }
    (listOf("JazzCash", "EasyPaisa", "Bank Transfer") + base).distinct()
  }
  var selectedMethod by remember(reseller.resellerId) { mutableStateOf(methods.first()) }
  var diamondsInput by remember(reseller.resellerId) {
    mutableStateOf(reseller.minWithdrawalDiamonds.coerceAtMost(availableDiamonds.coerceAtLeast(reseller.minWithdrawalDiamonds)).toString())
  }
  var holderName by remember { mutableStateOf("") }
  var accountDetails by remember { mutableStateOf("") }
  var isSubmitting by remember { mutableStateOf(false) }

  val diamondsValue = diamondsInput.toLongOrNull() ?: 0L
  val estimatedCash = (diamondsValue.toDouble() / 10_000.0) * reseller.exchangeRatePer10kDiamonds.coerceAtLeast(0.0)

  Dialog(onDismissRequest = { if (!isSubmitting) onDismiss() }) {
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = themeState.cardColor,
      border = BorderStroke(1.dp, LivoCyan.copy(alpha = 0.45f)),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("reseller_withdrawal_dialog")
    ) {
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().padding(18.dp)
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(46.dp).clip(CircleShape).background(themeState.elevatedCardColor)
          ) {
            if (avatarModel.isNotBlank()) {
              LivoMediaImage(model = avatarModel, contentDescription = reseller.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
              Icon(Icons.Default.Person, contentDescription = null, tint = LivoCyan)
            }
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(reseller.name, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            Text("MILO ID: ${reseller.userLivoId} • ${reseller.resellerId}", color = LivoCyan, fontSize = 11.5.sp)
          }
          IconButton(onClick = { if (!isSubmitting) onDismiss() }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Default.Close, contentDescription = "Close dialog")
          }
        }

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = themeState.elevatedCardColor,
          border = BorderStroke(0.7.dp, themeState.borderColor),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(10.dp)) {
            Text(
              "Live Rate: ${reseller.exchangeRatePer10kDiamonds} ${reseller.currencyCode} per 10,000 💎",
              color = LivoGold,
              fontWeight = FontWeight.Bold,
              fontSize = 12.sp
            )
            Text(
              "Limits: ${String.format("%,d", reseller.minWithdrawalDiamonds)} – ${String.format("%,d", reseller.maxWithdrawalDiamonds)} 💎",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontSize = 11.sp
            )
            if (reseller.contactInfo.isNotBlank()) {
              Text("Contact: ${reseller.contactInfo}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
            }
          }
        }

        OutlinedTextField(
          value = diamondsInput,
          onValueChange = { diamondsInput = it.filter { ch -> ch.isDigit() } },
          label = { Text("Diamonds Amount (Avail: ${String.format("%,d", availableDiamonds)})") },
          trailingIcon = {
            TextButton(
              onClick = { diamondsInput = availableDiamonds.coerceAtMost(reseller.maxWithdrawalDiamonds).toString() },
              modifier = Modifier.heightIn(min = 48.dp)
            ) {
              Text("MAX", color = LivoCyan, fontWeight = FontWeight.Bold)
            }
          },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("withdraw_diamonds_input")
        )

        Text("Payment Method", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(methods) { method ->
            FilterChip(
              selected = selectedMethod == method,
              onClick = { selectedMethod = method },
              label = { Text(method, fontSize = 11.sp) }
            )
          }
        }

        OutlinedTextField(
          value = holderName,
          onValueChange = { holderName = it },
          label = { Text("Account Holder Name") },
          placeholder = { Text("Full registered account title") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("withdraw_holder_input")
        )

        OutlinedTextField(
          value = accountDetails,
          onValueChange = { accountDetails = it },
          label = { Text("Account / Mobile Wallet Number") },
          placeholder = { Text("e.g. 03001234567 or IBAN") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("withdraw_account_input")
        )
        if (accountDetails.trim().length >= 4) {
          Text(
            text = "History displays masked: ****${accountDetails.trim().takeLast(4)}",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 10.5.sp
          )
        }

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = Color(0xFF0EA5E9).copy(alpha = 0.12f),
          border = BorderStroke(0.8.dp, Color(0xFF0EA5E9).copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(10.dp)) {
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
              Text("Estimated Cash Payout", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
              Text(
                text = "${String.format(Locale.US, "%.2f", estimatedCash)} ${reseller.currencyCode}",
                color = LivoCyan,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp
              )
            }
            Text(
              text = "Offline Settlement: Cash payout is processed by ${reseller.name} with payment proof screenshot.",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontSize = 10.5.sp
            )
          }
        }

        Button(
          enabled = !isSubmitting && diamondsValue > 0 && holderName.trim().length >= 2 && accountDetails.trim().length >= 4,
          onClick = {
            isSubmitting = true
            scope.launch {
              onSubmit(diamondsValue, selectedMethod, accountDetails, holderName)
              isSubmitting = false
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("submit_reseller_withdrawal_button")
        ) {
          if (isSubmitting) {
            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp))
          } else {
            Text("Confirm & Hold Diamonds", color = Color.White, fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}

@Composable
internal fun UserWithdrawalHistoryCard(
  req: PayoutRequestEntity,
  onCancel: () -> Unit,
  modifier: Modifier = Modifier
) {
  val themeState = LocalLivoThemeState.current
  val dateFormat = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
  var showProofViewer by remember { mutableStateOf(false) }
  val statusColor = when (req.status.uppercase()) {
    "COMPLETED", "PAID", "APPROVED" -> SpeakingGreen
    "ACCEPTED", "PROCESSING" -> LivoCyan
    "REJECTED", "CANCELLED" -> LivoRose
    else -> LivoGold
  }
  val maskedDisplay = req.maskedAccountDetails.ifBlank {
    val raw = req.accountDetails.trim()
    if (raw.length > 4) "****${raw.takeLast(4)}" else "****"
  }
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
    border = BorderStroke(0.8.dp, statusColor.copy(alpha = 0.45f)),
    modifier = modifier.fillMaxWidth().testTag("withdrawal_history_card_${req.requestId}")
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(14.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "${String.format("%,d", req.diamondsAmount)} 💎 → $${String.format(Locale.US, "%.2f", if (req.payoutUsdAmount > 0.0) req.payoutUsdAmount else req.estimatedCashAmount)} USD",
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
          )
          Text(
            text = "Reseller: ${req.resellerName.ifBlank { "Official Desk" }} • ${req.paymentMethod} ($maskedDisplay)",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.5.sp
          )
          if (req.accountHolderName.isNotBlank()) {
            Text(
              text = "Holder: ${req.accountHolderName}",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontSize = 11.sp
            )
          }
        }
        Surface(shape = RoundedCornerShape(8.dp), color = statusColor.copy(alpha = 0.18f)) {
          Text(
            text = if (req.status.equals("COMPLETED", true)) "PAID" else req.status,
            color = statusColor,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 10.sp,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
          )
        }
      }
      if (req.paymentTransactionId.isNotBlank()) {
        Text(
          text = "Txn ID: ${req.paymentTransactionId}",
          color = LivoCyan,
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold
        )
      }
      Text(
        text = "Ref: ${req.requestId} • ${dateFormat.format(Date(req.createdAt))}",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 10.sp
      )
      if (!req.adminNote.isNullOrBlank()) {
        Text(
          text = "Note: ${req.adminNote}",
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontSize = 11.sp
        )
      }
      if (req.paymentProofUrl.isNotBlank()) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(themeState.elevatedCardColor)
            .clickable { showProofViewer = true }
            .padding(8.dp)
            .testTag("withdrawal_proof_thumb_${req.requestId}")
        ) {
          LivoMediaImage(
            model = req.paymentProofUrl,
            contentDescription = "Payment Proof Screenshot",
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp))
          )
          Column(modifier = Modifier.weight(1f)) {
            Text("Payment Proof Available", color = SpeakingGreen, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Text("Tap to view receipt screenshot", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.5.sp)
          }
          Icon(Icons.Default.ZoomIn, contentDescription = "View Proof", tint = LivoCyan)
        }
      }
      if (req.status.equals("PENDING", ignoreCase = true)) {
        OutlinedButton(
          onClick = onCancel,
          border = BorderStroke(1.dp, LivoRose.copy(alpha = 0.6f)),
          modifier = Modifier.heightIn(min = 48.dp).testTag("cancel_withdrawal_button_${req.requestId}")
        ) {
          Text("Cancel & Auto-Refund Diamonds", color = LivoRose, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
      }
    }
  }

  if (showProofViewer && req.paymentProofUrl.isNotBlank()) {
    PaymentProofViewerDialog(
      imageUrl = req.paymentProofUrl,
      title = "Payment Proof • ${req.requestId}",
      transactionId = req.paymentTransactionId,
      onDismiss = { showProofViewer = false }
    )
  }
}

@Composable
private fun PaymentProofViewerDialog(
  imageUrl: String,
  title: String,
  transactionId: String = "",
  onDismiss: () -> Unit
) {
  Dialog(onDismissRequest = onDismiss) {
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = Color(0xFF0A0E1E),
      border = BorderStroke(1.dp, LivoCyan.copy(alpha = 0.45f)),
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(14.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
          IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Default.Close, contentDescription = "Close proof viewer", tint = Color.White)
          }
        }
        if (transactionId.isNotBlank()) {
          Text("Transaction ID: $transactionId", color = LivoGoldLight, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        LivoMediaImage(
          model = imageUrl,
          contentDescription = "Full Payment Proof",
          contentScale = ContentScale.Fit,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 240.dp, max = 460.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black)
        )
      }
    }
  }
}

@Composable
internal fun ResellerOrderActionCard(
  order: PayoutRequestEntity,
  onUploadProof: suspend (Uri) -> Result<String>,
  onUpdateStatus: (status: String, note: String?, proofUrl: String?, transactionId: String?) -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val themeState = LocalLivoThemeState.current
  val isFinal = order.status.uppercase() in listOf("COMPLETED", "PAID", "REJECTED", "CANCELLED", "APPROVED")

  var showMarkPaidDialog by remember { mutableStateOf(false) }
  var showRejectDialog by remember { mutableStateOf(false) }
  var showProofViewer by remember { mutableStateOf(false) }

  Card(
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(containerColor = themeState.elevatedCardColor),
    border = BorderStroke(0.7.dp, themeState.borderColor),
    modifier = Modifier.fillMaxWidth().testTag("reseller_order_card_${order.requestId}")
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(10.dp)) {
      Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "${order.userName} (ID ${order.userLivoId})",
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
          )
          Text(
            text = "${String.format("%,d", order.diamondsAmount)} 💎 → $${String.format(Locale.US, "%.2f", if (order.payoutUsdAmount > 0.0) order.payoutUsdAmount else order.estimatedCashAmount)} USD",
            color = LivoCyan,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold
          )
          Text(
            text = "${order.paymentMethod}${if (order.accountHolderName.isNotBlank()) " • ${order.accountHolderName}" else ""} • ${order.accountDetails}",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp
          )
        }
        Surface(shape = RoundedCornerShape(6.dp), color = LivoGold.copy(alpha = 0.2f)) {
          Text(
            text = if (order.status.equals("COMPLETED", true)) "PAID" else order.status,
            color = LivoGold,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
          )
        }
      }
      if (order.paymentProofUrl.isNotBlank()) {
        TextButton(
          onClick = { showProofViewer = true },
          modifier = Modifier.heightIn(min = 48.dp)
        ) {
          Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = SpeakingGreen, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("View Uploaded Proof", color = SpeakingGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
      }
      if (!isFinal) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
          if (order.status == "PENDING") {
            Button(
              onClick = { onUpdateStatus("ACCEPTED", "Accepted by reseller", null, null) },
              colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
              contentPadding = PaddingValues(horizontal = 8.dp),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) {
              Text("Accept", fontSize = 11.sp, color = Color.White)
            }
          } else if (order.status == "ACCEPTED") {
            Button(
              onClick = { onUpdateStatus("PROCESSING", "Transferring offline", null, null) },
              colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
              contentPadding = PaddingValues(horizontal = 8.dp),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) {
              Text("Processing", fontSize = 11.sp, color = Color.White)
            }
          }
          Button(
            onClick = { showMarkPaidDialog = true },
            colors = ButtonDefaults.buttonColors(containerColor = SpeakingGreen),
            contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("reseller_mark_paid_button_${order.requestId}")
          ) {
            Text("Mark Paid", fontSize = 11.sp, color = Color.Black, fontWeight = FontWeight.Bold)
          }
          OutlinedButton(
            onClick = { showRejectDialog = true },
            border = BorderStroke(1.dp, LivoRose),
            contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("reseller_reject_button_${order.requestId}")
          ) {
            Text("Reject", fontSize = 11.sp, color = LivoRose)
          }
        }
      }
    }
  }

  if (showMarkPaidDialog) {
    var uploadedProofDataUri by remember { mutableStateOf(order.paymentProofUrl) }
    var isUploadingProof by remember { mutableStateOf(false) }
    var txIdInput by remember { mutableStateOf(order.paymentTransactionId) }
    var noteInput by remember { mutableStateOf("Offline payment transferred") }

    val proofPicker = rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
      if (uri != null) {
        isUploadingProof = true
        scope.launch {
          val uploaded = onUploadProof(uri)
          isUploadingProof = false
          uploaded.onSuccess { url ->
            uploadedProofDataUri = url
            Toast.makeText(context, "Payment proof attached!", Toast.LENGTH_SHORT).show()
          }.onFailure { err ->
            Toast.makeText(context, err.message ?: "Proof upload failed", Toast.LENGTH_LONG).show()
          }
        }
      }
    }

    AlertDialog(
      onDismissRequest = { if (!isUploadingProof) showMarkPaidDialog = false },
      containerColor = themeState.cardColor,
      title = { Text("Upload Proof & Mark Paid", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            "Payment proof screenshot is required before marking ${order.requestId} as Paid.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          OutlinedButton(
            onClick = {
              proofPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            enabled = !isUploadingProof,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("upload_proof_screenshot_button")
          ) {
            if (isUploadingProof) {
              CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Uploading proof...")
            } else {
              Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(if (uploadedProofDataUri.isNotBlank()) "Replace Proof Screenshot" else "Attach Proof Screenshot *")
            }
          }
          if (uploadedProofDataUri.isNotBlank()) {
            LivoMediaImage(
              model = uploadedProofDataUri,
              contentDescription = "Attached Payment Proof",
              contentScale = ContentScale.Crop,
              modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .clip(RoundedCornerShape(10.dp))
            )
          }
          OutlinedTextField(
            value = txIdInput,
            onValueChange = { txIdInput = it },
            label = { Text("Transaction ID (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          OutlinedTextField(
            value = noteInput,
            onValueChange = { noteInput = it },
            label = { Text("Settlement Note") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {
        Button(
          enabled = !isUploadingProof && uploadedProofDataUri.isNotBlank(),
          onClick = {
            showMarkPaidDialog = false
            onUpdateStatus("COMPLETED", noteInput, uploadedProofDataUri, txIdInput)
          },
          colors = ButtonDefaults.buttonColors(containerColor = SpeakingGreen),
          modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_mark_paid_button")
        ) {
          Text("Confirm Paid", color = Color.Black, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showMarkPaidDialog = false }) { Text("Cancel") }
      }
    )
  }

  if (showRejectDialog) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showRejectDialog = false },
      containerColor = themeState.cardColor,
      title = { Text("Reject Withdrawal?", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            "Held diamonds will be refunded automatically once (idempotent refund guard).",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          OutlinedTextField(
            value = reason,
            onValueChange = { reason = it },
            label = { Text("Rejection Reason") },
            placeholder = { Text("e.g. Invalid account number") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            showRejectDialog = false
            onUpdateStatus("REJECTED", reason.ifBlank { "Rejected by reseller" }, null, null)
          },
          colors = ButtonDefaults.buttonColors(containerColor = LivoRose),
          modifier = Modifier.heightIn(min = 48.dp)
        ) {
          Text("Reject & Refund", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showRejectDialog = false }) { Text("Cancel") }
      }
    )
  }

  if (showProofViewer && order.paymentProofUrl.isNotBlank()) {
    PaymentProofViewerDialog(
      imageUrl = order.paymentProofUrl,
      title = "Payment Proof • ${order.requestId}",
      transactionId = order.paymentTransactionId,
      onDismiss = { showProofViewer = false }
    )
  }
}

@Composable
private fun ResellerSettingsDialog(
  reseller: ResellerProfileEntity,
  onDismiss: () -> Unit,
  onSave: (String, String, Double, String, Long, Long, Boolean) -> Unit
) {
  val themeState = LocalLivoThemeState.current
  var contact by remember { mutableStateOf(reseller.contactInfo) }
  var methods by remember { mutableStateOf(reseller.paymentMethods) }
  var rateText by remember { mutableStateOf(reseller.exchangeRatePer10kDiamonds.toString()) }
  var minText by remember { mutableStateOf(reseller.minWithdrawalDiamonds.toString()) }
  var maxText by remember { mutableStateOf(reseller.maxWithdrawalDiamonds.toString()) }
  var isOnline by remember { mutableStateOf(reseller.isOnline) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = themeState.cardColor,
    title = { Text("Configure Reseller Withdrawal Desk", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
          Text("Online for Withdrawals", fontSize = 13.sp)
          Switch(checked = isOnline, onCheckedChange = { isOnline = it })
        }
        OutlinedTextField(value = rateText, onValueChange = { rateText = it }, label = { Text("Rate ($ USD) per 10,000 Diamonds") }, singleLine = true)
        OutlinedTextField(value = methods, onValueChange = { methods = it }, label = { Text("Payment Methods (comma-separated)") }, singleLine = true)
        OutlinedTextField(value = contact, onValueChange = { contact = it }, label = { Text("Contact / Phone Number") }, singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = minText, onValueChange = { minText = it.filter(Char::isDigit) }, label = { Text("Min 💎") }, singleLine = true, modifier = Modifier.weight(1f))
          OutlinedTextField(value = maxText, onValueChange = { maxText = it.filter(Char::isDigit) }, label = { Text("Max 💎") }, singleLine = true, modifier = Modifier.weight(1f))
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(
            contact,
            methods,
            rateText.toDoubleOrNull() ?: reseller.exchangeRatePer10kDiamonds,
            "USD",
            minText.toLongOrNull() ?: 5_000_000L,
            maxText.toLongOrNull() ?: 100_000_000L,
            isOnline
          )
        },
        modifier = Modifier.heightIn(min = 48.dp)
      ) {
        Text("Save")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
        Text("Cancel")
      }
    }
  )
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
