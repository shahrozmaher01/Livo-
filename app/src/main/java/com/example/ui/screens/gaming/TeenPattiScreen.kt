package com.example.ui.screens.gaming

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.arcade.LivoCentralGameId
import com.example.data.arcade.LivoGameBettingChips
import com.example.data.gaming.PlayingCard
import com.example.data.gaming.TeenPattiEvaluation
import com.example.data.gaming.createShuffledDeck
import com.example.data.gaming.evaluateTeenPattiHand
import com.example.data.repository.LivoRepository
import com.example.ui.screens.arcade.CompactCoinBalancePill
import com.example.ui.screens.arcade.GameGlossyChipCircle
import com.example.ui.screens.arcade.GameRoundHudButton
import com.example.ui.screens.arcade.GameRoundWinnerEntry
import com.example.ui.screens.arcade.GameStageImageSplash
import com.example.ui.screens.arcade.GameWinnersOverlay
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

private enum class TeenPattiStage {
  SPLASH,
  GAME
}

private enum class TeenPattiRoundState {
  BETTING,
  REVEAL
}

private data class TeenPattiSeatGem(
  val key: String,
  val name: String,
  val gemRes: Int,
  val accentColor: Color
)

private val TP_GEMS = listOf(
  TeenPattiSeatGem("DIAMOND", "Diamond", R.drawable.tp_gem_diamond, Color(0xFFC084FC)),
  TeenPattiSeatGem("RUBY", "Ruby", R.drawable.tp_gem_ruby, Color(0xFFFB7185)),
  TeenPattiSeatGem("EMERALD", "Emerald", R.drawable.tp_gem_emerald, Color(0xFF4ADE80))
)

private val TP_CHIPS = listOf(
  Triple(50_000L, "50K", Color(0xFFD97706)),
  Triple(100_000L, "100K", Color(0xFF3730A3)),
  Triple(500_000L, "500K", Color(0xFF9F1239)),
  Triple(1_000_000L, "1M", Color(0xFF047857)),
  Triple(5_000_000L, "5M", Color(0xFF1F2937)),
  Triple(20_000_000L, "20M", Color(0xFFB45309))
)

/**
 * Teen Patti 2-stage exact redesign:
 * Stage 1 (Pick 7): Deep blue city night splash with 18+ badge, 3 Aces cards, gold chips, Teen Patti logo
 * Stage 2 (Pick 8): Burgundy velvet gold-bordered table with Piggy Bank HUD, 3 gemstone columns (x2.9),
 *                   live 3-card showdown, history, and 1K / 5K / 10K / 50K chips
 */
@Composable
fun TeenPattiScreen(
  userId: String?,
  repository: LivoRepository? = null,
  onBackClick: () -> Unit
) {
  BackHandler { onBackClick() }

  val scope = rememberCoroutineScope()
  val gameId = LivoCentralGameId.TEEN_PATTI.key
  val engine = repository?.gameWalletEngine
  val effectiveUserId = userId.orEmpty()

  val wallet by remember(engine, effectiveUserId) {
    if (engine != null && effectiveUserId.isNotBlank()) engine.observeRealWallet(effectiveUserId) else flowOf(null)
  }.collectAsStateWithLifecycle(initialValue = null)
  val walletBalance = wallet?.balance ?: 0L

  val historyMap by remember(engine) {
    engine?.betHistoryByGame ?: MutableStateFlow(emptyMap())
  }.collectAsStateWithLifecycle()
  val tpHistory = remember(historyMap, effectiveUserId, engine) {
    engine?.getHistory(gameId, effectiveUserId)?.take(12).orEmpty()
  }

  LaunchedEffect(engine, effectiveUserId) {
    if (engine != null && effectiveUserId.isNotBlank()) {
      engine.reconcilePendingGameBets(effectiveUserId)
    }
  }

  var stage by remember { mutableStateOf(TeenPattiStage.GAME) }
  var roundState by remember { mutableStateOf(TeenPattiRoundState.BETTING) }
  var roundNumber by remember { mutableIntStateOf(1496) }
  var countdownSec by remember { mutableIntStateOf(15) }
  var selectedChip by remember { mutableLongStateOf(TP_CHIPS.first().first) }
  var showWinnersPopup by remember { mutableStateOf(false) }
  var lastRoundStake by remember { mutableLongStateOf(0L) }
  var lastRoundWin by remember { mutableLongStateOf(0L) }
  var placedBets by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
  var txList by remember { mutableStateOf<List<Pair<String, Map<String, Long>>>>(emptyList()) }
  var dealtHands by remember { mutableStateOf<Map<String, List<PlayingCard>>>(emptyMap()) }
  var handEvals by remember { mutableStateOf<Map<String, TeenPattiEvaluation>>(emptyMap()) }
  var winningGemKey by remember { mutableStateOf<String?>(null) }
  var isSubmitting by remember { mutableStateOf(false) }
  var statusToast by remember { mutableStateOf<String?>(null) }
  var showHistoryDialog by remember { mutableStateOf(false) }
  var showRulesDialog by remember { mutableStateOf(false) }

  // Automatic round countdown & 3-card showdown loop
  LaunchedEffect(stage, roundNumber) {
    if (stage != TeenPattiStage.GAME) return@LaunchedEffect
    roundState = TeenPattiRoundState.BETTING
    winningGemKey = null
    dealtHands = emptyMap()
    handEvals = emptyMap()
    placedBets = emptyMap()
    txList = emptyList()
    showWinnersPopup = false
    lastRoundStake = 0L
    lastRoundWin = 0L
    for (s in 15 downTo 1) {
      countdownSec = s
      delay(1000L)
    }
    countdownSec = 0
    // Reveal 3 cards per gem using authentic Teen Patti evaluator
    val deck = createShuffledDeck()
    val hands = mapOf(
      "DIAMOND" to deck.subList(0, 3),
      "RUBY" to deck.subList(3, 6),
      "EMERALD" to deck.subList(6, 9)
    )
    val evals = hands.mapValues { evaluateTeenPattiHand(it.value) }
    val winnerKey = evals.maxByOrNull { it.value }?.key ?: "DIAMOND"
    dealtHands = hands
    handEvals = evals
    winningGemKey = winnerKey
    roundState = TeenPattiRoundState.REVEAL

    // Settle real wallet transactions atomically (x2.9 payout matching Pick 8)
    val snapshotTx = txList
    var wonTotal = 0L
    var stakeTotal = 0L
    if (engine != null && effectiveUserId.isNotBlank() && snapshotTx.isNotEmpty()) {
      val rId = "TP-$roundNumber"
      snapshotTx.forEach { (txId, slip) ->
        val stake = slip.values.sum()
        val won = ((slip[winnerKey] ?: 0L) * 29L) / 10L
        stakeTotal += stake
        wonTotal += won
        engine.settleGamePayout(
          userId = effectiveUserId,
          betTxId = txId,
          gameId = gameId,
          roundId = rId,
          stakeAmount = stake,
          wonAmount = won,
          isWin = won > 0L,
          summary = "$winnerKey won • ${evals[winnerKey]?.label.orEmpty()}"
        )
      }
      statusToast = if (wonTotal > 0L) "WON +${LivoGameBettingChips.formatShort(wonTotal)} on $winnerKey!" else "$winnerKey wins (${evals[winnerKey]?.label.orEmpty()})"
    } else {
      statusToast = "$winnerKey wins • ${evals[winnerKey]?.label.orEmpty()}"
    }
    lastRoundStake = stakeTotal
    lastRoundWin = wonTotal
    showWinnersPopup = true

    delay(4200L)
    roundNumber++
  }

  if (statusToast != null) {
    LaunchedEffect(statusToast) {
      delay(2200L)
      statusToast = null
    }
  }

  fun betOnGem(key: String) {
    if (roundState != TeenPattiRoundState.BETTING || isSubmitting) return
    if (engine == null || effectiveUserId.isBlank()) {
      statusToast = "Sign in to bet with real coins"
      return
    }
    if (walletBalance < selectedChip) {
      statusToast = "Insufficient balance"
      return
    }
    isSubmitting = true
    val slip = mapOf(key to selectedChip)
    val rId = "TP-$roundNumber"
    scope.launch {
      val res = engine.placeGameBet(effectiveUserId, gameId, rId, slip)
      isSubmitting = false
      res.onSuccess { receipt ->
        placedBets = placedBets + (key to ((placedBets[key] ?: 0L) + selectedChip))
        txList = txList + (receipt.txId to slip)
      }.onFailure { err ->
        statusToast = err.message ?: "Unable to bet"
      }
    }
  }

  when (stage) {
    TeenPattiStage.SPLASH -> {
      GameStageImageSplash(
        drawableRes = R.drawable.teenpatti_stage1_splash,
        contentDescription = "Teen Patti Splash",
        backgroundColor = Color(0xFF0A1452),
        durationMs = 1350L,
        testTag = "teen_patti_stage_one",
        onComplete = { stage = TeenPattiStage.GAME }
      )
    }

    TeenPattiStage.GAME -> {
      val goldOuter = Brush.verticalGradient(listOf(Color(0xFFFFE082), Color(0xFFB45309)))
      val maroonInner = Brush.verticalGradient(listOf(Color(0xFF9E1C28), Color(0xFF5D0F18)))

      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(listOf(Color(0xFF6B1B2B), Color(0xFF882634), Color(0xFF4F101B)))
          )
          .border(2.5.dp, Color(0xFFE0B45A))
          .testTag("teen_patti_screen")
      ) {
        Column(modifier = Modifier.fillMaxSize()) {
          // TOP BAR matching Pick 8
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp)
          ) {
            GameRoundHudButton(
              icon = Icons.Default.Menu,
              contentDescription = "Back",
              outerBrush = goldOuter,
              innerBrush = maroonInner,
              iconTint = Color(0xFFFFE082),
              visualSize = 38.dp,
              testTag = "tp_back_button",
              onClick = onBackClick
            )
            GameRoundHudButton(
              icon = Icons.Default.History,
              contentDescription = "History",
              outerBrush = goldOuter,
              innerBrush = maroonInner,
              iconTint = Color(0xFFFFE082),
              visualSize = 38.dp,
              onClick = { showHistoryDialog = true }
            )
            Spacer(modifier = Modifier.width(4.dp))
            // Piggy Bank countdown badge
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFFFB703),
                border = BorderStroke(1.2.dp, Color(0xFF78350F))
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                  Icon(Icons.Default.Savings, contentDescription = "Pot", tint = Color(0xFF7F1D1D), modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(3.dp))
                  Text("POT", color = Color(0xFF7F1D1D), fontSize = 9.5.sp, fontWeight = FontWeight.Black)
                }
              }
              Text(
                text = if (roundState == TeenPattiRoundState.BETTING) "00:${String.format("%02d", countdownSec)}" else "OPEN",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier
                  .clip(RoundedCornerShape(6.dp))
                  .background(Color(0xFF6B21A8))
                  .padding(horizontal = 6.dp, vertical = 1.dp)
              )
            }
            Spacer(modifier = Modifier.weight(1f))
            GameRoundHudButton(
              icon = Icons.Default.BarChart,
              contentDescription = "Stats",
              outerBrush = goldOuter,
              innerBrush = maroonInner,
              iconTint = Color(0xFFFFE082),
              visualSize = 38.dp,
              onClick = { showHistoryDialog = true }
            )
            GameRoundHudButton(
              icon = Icons.Default.CalendarMonth,
              contentDescription = "Rules",
              outerBrush = goldOuter,
              innerBrush = maroonInner,
              iconTint = Color(0xFFFFE082),
              visualSize = 38.dp,
              onClick = { showRulesDialog = true }
            )
          }

          // Players + RoundID + Ping Row
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0x44FFFFFF),
                modifier = Modifier.clickable { showRulesDialog = true }
              ) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                  Icon(Icons.Default.Group, contentDescription = "Players", tint = Color(0xFFFFE4E6), modifier = Modifier.size(18.dp))
                  Text("Players", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
              }
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0x77000000)
              ) {
                Text(
                  text = "RoundID:$roundNumber",
                  color = Color.White,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.SemiBold,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
              }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.Wifi, contentDescription = "Ping", tint = Color(0xFF4ADE80), modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(3.dp))
              Text("46ms", color = Color(0xFF4ADE80), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
          }

          // 3 TALL GEMSTONE BETTING COLUMNS matching Pick 8
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 8.dp)
          ) {
            TP_GEMS.forEach { gem ->
              val stake = placedBets[gem.key] ?: 0L
              val isWin = roundState == TeenPattiRoundState.REVEAL && winningGemKey == gem.key
              val cards = dealtHands[gem.key].orEmpty()
              val evalLabel = handEvals[gem.key]?.label

              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                  .weight(1f)
                  .fillMaxHeight()
              ) {
                Image(
                  painter = painterResource(id = gem.gemRes),
                  contentDescription = gem.name,
                  contentScale = ContentScale.Fit,
                  modifier = Modifier.size(58.dp).padding(bottom = 4.dp)
                )
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = if (isWin) Color(0xFF14532D).copy(alpha = 0.72f) else Color(0x55FFFFFF).copy(alpha = 0.14f),
                  border = BorderStroke(
                    width = if (isWin || stake > 0L) 2.4.dp else 1.2.dp,
                    color = when {
                      isWin -> Color(0xFFFFD600)
                      stake > 0L -> gem.accentColor
                      else -> Color(0x88F5D0C5)
                    }
                  ),
                  modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clickable(enabled = roundState == TeenPattiRoundState.BETTING && !isSubmitting) {
                      betOnGem(gem.key)
                    }
                    .testTag("tp_gem_${gem.key}")
                ) {
                  Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxSize().padding(vertical = 10.dp, horizontal = 6.dp)
                  ) {
                    Text(
                      text = "pot ${if (stake > 0L) LivoGameBettingChips.formatShort(stake) else "0"}",
                      color = Color(0xFFFFF5D1),
                      fontSize = 12.sp,
                      fontWeight = FontWeight.ExtraBold
                    )

                    if (cards.size == 3) {
                      Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                          cards.forEach { card ->
                            val isRed = card.suit.name == "HEARTS" || card.suit.name == "DIAMONDS"
                            Surface(
                              shape = RoundedCornerShape(4.dp),
                              color = Color.White,
                              border = BorderStroke(0.8.dp, Color(0xFFCBD5E1)),
                              modifier = Modifier.size(width = 27.dp, height = 38.dp)
                            ) {
                              Box(contentAlignment = Alignment.Center) {
                                Text(
                                  text = card.displayLabel,
                                  color = if (isRed) Color(0xFFDC2626) else Color(0xFF0F172A),
                                  fontSize = 9.sp,
                                  fontWeight = FontWeight.Black,
                                  textAlign = TextAlign.Center
                                )
                              }
                            }
                          }
                        }
                        if (!evalLabel.isNullOrBlank()) {
                          Text(
                            text = evalLabel,
                            color = if (isWin) Color(0xFFFFE57F) else Color.White,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 1
                          )
                        }
                      }
                    } else {
                      Text(
                        text = "🃏🃏🃏",
                        fontSize = 24.sp,
                        color = Color.White.copy(alpha = 0.25f)
                      )
                    }

                    Text(
                      text = "x2.9",
                      color = if (isWin) Color(0xFFFFE57F) else Color(0xAA4A1019),
                      fontSize = 22.sp,
                      fontWeight = FontWeight.Black
                    )
                  }
                }
              }
            }
          }

          // Floating Toast
          AnimatedVisibility(
            visible = statusToast != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 4.dp)
          ) {
            Surface(shape = RoundedCornerShape(999.dp), color = Color(0xDD1A050A), border = BorderStroke(1.dp, Color(0xFFFFD166))) {
              Text(statusToast.orEmpty(), color = Color(0xFFFFE58F), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
            }
          }

          // BOTTOM BAR: Balance + 4 Casino Chips (1K, 5K, 10K, 50K)
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
              .fillMaxWidth()
              .background(Color(0x993E0A14))
              .padding(horizontal = 8.dp, vertical = 8.dp)
          ) {
            CompactCoinBalancePill(
              balance = walletBalance,
              pillBackground = Color(0xFF28050C),
              borderColor = Color(0xFFFFD166),
              onAddClick = { statusToast = "Wallet: ${LivoGameBettingChips.formatFull(walletBalance)}" },
              modifier = Modifier.weight(1f)
            )
            TP_CHIPS.forEach { (amt, label, color) ->
              GameGlossyChipCircle(
                amount = amt,
                label = label,
                rimColor = Color(0xFFFFD166),
                centerColor = color,
                selected = selectedChip == amt,
                visualSize = 34.dp,
                testTag = "tp_chip_$label",
                onClick = { selectedChip = amt }
              )
            }
          }
        }

        val tpCurrentUser by (repository?.currentUser ?: MutableStateFlow(null)).collectAsStateWithLifecycle()
        val tpWinners = remember(roundNumber, tpCurrentUser, lastRoundStake, lastRoundWin) {
          if (lastRoundWin > 0L && tpCurrentUser != null) {
            listOf(GameRoundWinnerEntry(1, tpCurrentUser!!.id, tpCurrentUser!!.nickname, tpCurrentUser!!.avatarUrl, lastRoundStake, lastRoundWin))
          } else emptyList()
        }
        GameWinnersOverlay(
          visible = showWinnersPopup && roundState == TeenPattiRoundState.REVEAL,
          winners = tpWinners,
          currentUser = tpCurrentUser,
          myBetAmount = lastRoundStake,
          myWinAmount = lastRoundWin,
          onDismiss = { showWinnersPopup = false }
        )
      }
    }
  }

  if (showHistoryDialog) {
    AlertDialog(
      onDismissRequest = { showHistoryDialog = false },
      containerColor = Color(0xFF2A0812),
      title = { Text("Teen Patti History", color = Color(0xFFFFE082), fontWeight = FontWeight.Bold) },
      text = {
        if (tpHistory.isEmpty()) {
          Text("No bets placed yet.", color = Color.White.copy(alpha = 0.75f))
        } else {
          LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.height(220.dp)) {
            items(tpHistory) { rec ->
              Text(
                text = "${rec.roundId}: ${rec.selectionsSummary} • ${rec.status} (${LivoGameBettingChips.formatShort(rec.wonAmount)})",
                color = if (rec.status == "WIN") Color(0xFF4ADE80) else Color.White,
                fontSize = 12.sp
              )
            }
          }
        }
      },
      confirmButton = { TextButton(onClick = { showHistoryDialog = false }) { Text("Close", color = Color(0xFFFFD166)) } }
    )
  }

  if (showRulesDialog) {
    AlertDialog(
      onDismissRequest = { showRulesDialog = false },
      containerColor = Color(0xFF2A0812),
      title = { Text("Teen Patti Rules", color = Color(0xFFFFE082), fontWeight = FontWeight.Bold) },
      text = {
        Text(
          "Pick a chip (50K–5M) and tap Diamond, Ruby, or Emerald before the timer ends. Each column receives a 3-card Teen Patti hand; the highest hand wins x2.9 from your real MILO coin wallet.",
          color = Color.White.copy(alpha = 0.85f),
          fontSize = 13.sp
        )
      },
      confirmButton = { TextButton(onClick = { showRulesDialog = false }) { Text("Got it", color = Color(0xFFFFD166)) } }
    )
  }
}
