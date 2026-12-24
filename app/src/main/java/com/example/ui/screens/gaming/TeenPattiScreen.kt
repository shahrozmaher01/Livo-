package com.example.ui.screens.gaming

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.arcade.LivoCentralGameId
import com.example.data.arcade.LivoGameBettingChips
import com.example.data.gaming.*
import com.example.data.repository.LivoRepository
import com.example.ui.screens.arcade.CoinChipSelectorBar
import com.example.ui.screens.arcade.GameOutcomeBanner
import com.example.ui.screens.arcade.RealWalletBalancePill
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

private enum class TeenPattiPhase {
  WAITING_DEAL,
  PLAYER_TURN,
  AI_TURN,
  SHOWDOWN
}

private data class AiSeat(
  val id: Int,
  val name: String,
  val avatarEmoji: String,
  val accentColor: Color,
  val cards: List<PlayingCard> = emptyList(),
  val isFolded: Boolean = false,
  val isSeen: Boolean = false,
  val lastAction: String = "Ready",
  val evaluation: TeenPattiEvaluation? = null
)

@Composable
fun TeenPattiScreen(
  userId: String?,
  repository: LivoRepository? = null,
  onBackClick: () -> Unit
) {
  val scope = rememberCoroutineScope()
  val gameId = LivoCentralGameId.TEEN_PATTI.key
  val engine = repository?.gameWalletEngine
  val effectiveUserId = userId.orEmpty()

  val wallet by remember(engine, effectiveUserId) {
    if (engine != null && effectiveUserId.isNotBlank()) engine.observeRealWallet(effectiveUserId) else flowOf(null)
  }.collectAsStateWithLifecycle(initialValue = null)
  val walletBalance = wallet?.balance ?: 0L

  val historyMap by remember(engine) {
    engine?.betHistoryByGame ?: kotlinx.coroutines.flow.MutableStateFlow(emptyMap())
  }.collectAsStateWithLifecycle()
  val tpHistory = remember(historyMap, effectiveUserId, engine) {
    engine?.getHistory(gameId, effectiveUserId)?.take(6).orEmpty()
  }

  LaunchedEffect(engine, effectiveUserId) {
    if (engine != null && effectiveUserId.isNotBlank()) {
      engine.reconcilePendingGameBets(effectiveUserId)
    }
  }

  BackHandler { onBackClick() }

  val initialSeats = remember {
    listOf(
      AiSeat(0, "Vikram", "👑", Color(0xFFDC143C)),
      AiSeat(1, "Maya", "💎", Color(0xFFA855F7)),
      AiSeat(2, "Tariq", "🔥", Color(0xFFF59E0B))
    )
  }

  var bootAmount by remember { mutableLongStateOf(LivoGameBettingChips.AMOUNTS.first()) }
  var currentStake by remember { mutableLongStateOf(LivoGameBettingChips.AMOUNTS.first()) }
  var potAmount by remember { mutableLongStateOf(0L) }
  var playerTotalBet by remember { mutableLongStateOf(0L) }
  var activeHandBetTxIds by remember { mutableStateOf<List<Pair<String, Long>>>(emptyList()) }
  var activeRoundId by remember { mutableStateOf("") }
  var roundNumber by remember { mutableIntStateOf(1) }
  var phase by remember { mutableStateOf(TeenPattiPhase.WAITING_DEAL) }
  var isSubmitting by remember { mutableStateOf(false) }
  var playerCards by remember { mutableStateOf<List<PlayingCard>>(emptyList()) }
  var isPlayerSeen by remember { mutableStateOf(false) }
  var isPlayerFolded by remember { mutableStateOf(false) }
  var aiSeats by remember { mutableStateOf(initialSeats) }
  var playerEval by remember { mutableStateOf<TeenPattiEvaluation?>(null) }
  var statusText by remember { mutableStateOf("Choose Boot Chip (10K–1M) and tap BET & DEAL") }
  var winnerBanner by remember { mutableStateOf<String?>(null) }
  var lastWonAmount by remember { mutableLongStateOf(0L) }
  var roundWon by remember { mutableStateOf(false) }
  var errorText by remember { mutableStateOf<String?>(null) }

  fun activeAiCount(): Int = aiSeats.count { !it.isFolded }

  fun settleShowdown(reason: String, autoWinIfLast: Boolean = false) {
    val pEval = if (playerCards.size == 3) evaluateTeenPattiHand(playerCards) else null
    playerEval = pEval
    isPlayerSeen = true

    val evaluatedAi = aiSeats.map { seat ->
      if (seat.cards.size == 3) seat.copy(evaluation = evaluateTeenPattiHand(seat.cards)) else seat
    }
    aiSeats = evaluatedAi
    phase = TeenPattiPhase.SHOWDOWN

    val contenders = buildList<Triple<String, TeenPattiEvaluation, Boolean>> {
      if (!isPlayerFolded && pEval != null) add(Triple("You", pEval, true))
      evaluatedAi.filter { !it.isFolded && it.evaluation != null }.forEach {
        add(Triple(it.name, it.evaluation!!, false))
      }
    }

    val winner = contenders.maxByOrNull { it.second }
    val playerWins = winner?.third == true
    val wonTotal = if (playerWins) potAmount else 0L
    lastWonAmount = wonTotal
    roundWon = playerWins

    if (winner == null) {
      winnerBanner = "Round ended • No active contenders."
    } else if (playerWins) {
      winnerBanner = "${winner.second.label} wins the pot!"
      statusText = if (autoWinIfLast) "All opponents folded!" else "Showdown winner: You!"
    } else {
      winnerBanner = "${winner.first} won • ${winner.second.label}"
      statusText = "Better luck next hand!"
    }

    val txSnapshot = activeHandBetTxIds
    val roundIdSnapshot = activeRoundId
    activeHandBetTxIds = emptyList()
    roundNumber++

    if (engine != null && effectiveUserId.isNotBlank() && txSnapshot.isNotEmpty()) {
      scope.launch {
        txSnapshot.forEachIndexed { idx, (txId, stake) ->
          val creditHere = if (idx == 0) wonTotal else 0L
          engine.settleGamePayout(
            userId = effectiveUserId,
            betTxId = txId,
            gameId = gameId,
            roundId = roundIdSnapshot,
            stakeAmount = stake,
            wonAmount = creditHere,
            isWin = playerWins,
            summary = winnerBanner.orEmpty()
          )
        }
      }
    }
  }

  fun dealNewHand() {
    if (isSubmitting) return
    if (engine == null || effectiveUserId.isBlank()) {
      errorText = "Sign in to play with your real coin wallet."
      return
    }
    if (walletBalance < bootAmount) {
      errorText = "Insufficient balance. Need ${LivoGameBettingChips.formatFull(bootAmount)} Coins."
      return
    }
    val newRoundId = "TP-R$roundNumber-${System.currentTimeMillis().toString().takeLast(6)}"
    isSubmitting = true
    errorText = null

    scope.launch {
      val debitRes = engine.placeGameBet(
        userId = effectiveUserId,
        gameId = gameId,
        roundId = newRoundId,
        selections = mapOf("BOOT" to bootAmount)
      )
      isSubmitting = false
      val receipt = debitRes.getOrElse { err ->
        errorText = err.message ?: "Unable to place Boot bet."
        return@launch
      }

      val deck = createShuffledDeck()
      val pCards = deck.subList(0, 3)
      playerCards = pCards
      playerEval = evaluateTeenPattiHand(pCards)
      isPlayerSeen = false
      isPlayerFolded = false
      winnerBanner = null
      lastWonAmount = 0L
      roundWon = false
      currentStake = bootAmount
      playerTotalBet = receipt.totalAmount
      potAmount = bootAmount * 4L
      activeRoundId = newRoundId
      activeHandBetTxIds = listOf(receipt.txId to receipt.totalAmount)

      aiSeats = listOf(
        AiSeat(0, "Vikram", "👑", Color(0xFFDC143C), deck.subList(3, 6), lastAction = "Boot paid"),
        AiSeat(1, "Maya", "💎", Color(0xFFA855F7), deck.subList(6, 9), lastAction = "Boot paid"),
        AiSeat(2, "Tariq", "🔥", Color(0xFFF59E0B), deck.subList(9, 12), lastAction = "Boot paid")
      )
      phase = TeenPattiPhase.PLAYER_TURN
      statusText = "Cards dealt! Play BLIND (1×) or tap SEE CARDS (2× stake)"
    }
  }

  fun runAiTurns() {
    phase = TeenPattiPhase.AI_TURN
    scope.launch {
      delay(480L)
      val updated = aiSeats.toMutableList()
      var potDelta = 0L

      for (i in updated.indices) {
        val seat = updated[i]
        if (seat.isFolded) continue
        val ev = evaluateTeenPattiHand(seat.cards)
        val roll = (1..100).random()
        val strong = ev.rank.power >= TeenPattiHandRank.PAIR.power
        val foldChance = if (strong) 8 else if (seat.isSeen) 32 else 18

        if (roll <= foldChance && updated.count { !it.isFolded } > 1) {
          updated[i] = seat.copy(isFolded = true, lastAction = "Folded")
        } else {
          val becomesSeen = seat.isSeen || roll > 52
          val callCost = if (becomesSeen) currentStake * 2L else currentStake
          potDelta += callCost
          updated[i] = seat.copy(
            isSeen = becomesSeen,
            lastAction = if (becomesSeen) "Seen • Chaal" else "Blind • Call"
          )
        }
        aiSeats = updated.toList()
        delay(260L)
      }

      potAmount += potDelta
      val remainingAi = updated.count { !it.isFolded }
      if (remainingAi == 0) {
        settleShowdown("Opponents folded", autoWinIfLast = true)
      } else {
        phase = TeenPattiPhase.PLAYER_TURN
        statusText = "Your turn • Pot is ${LivoGameBettingChips.formatShort(potAmount)} Coins"
      }
    }
  }

  fun playerCallOrRaise(multiplier: Int) {
    if (isSubmitting || engine == null || effectiveUserId.isBlank()) return
    val stake = (if (isPlayerSeen) currentStake * 2L else currentStake) * multiplier
    if (walletBalance < stake) {
      errorText = "Insufficient balance for ${LivoGameBettingChips.formatFull(stake)} Coins."
      return
    }
    isSubmitting = true
    errorText = null
    scope.launch {
      val debitRes = engine.placeGameBet(
        userId = effectiveUserId,
        gameId = gameId,
        roundId = activeRoundId,
        selections = mapOf((if (multiplier > 1) "RAISE" else "CALL") to stake)
      )
      isSubmitting = false
      val receipt = debitRes.getOrElse { err ->
        errorText = err.message ?: "Action failed."
        return@launch
      }
      activeHandBetTxIds = activeHandBetTxIds + (receipt.txId to receipt.totalAmount)
      if (multiplier > 1) currentStake *= 2L
      potAmount += stake
      playerTotalBet += stake
      statusText = if (multiplier > 1) "You RAISED ${LivoGameBettingChips.formatShort(stake)}!" else "You CALLED ${LivoGameBettingChips.formatShort(stake)}."
      runAiTurns()
    }
  }

  fun playerShow() {
    if (isSubmitting || engine == null || effectiveUserId.isBlank()) return
    val showCost = if (isPlayerSeen) currentStake * 2L else currentStake
    if (walletBalance < showCost) {
      errorText = "Insufficient balance to Show (${LivoGameBettingChips.formatFull(showCost)} Coins)."
      return
    }
    isSubmitting = true
    errorText = null
    scope.launch {
      val debitRes = engine.placeGameBet(
        userId = effectiveUserId,
        gameId = gameId,
        roundId = activeRoundId,
        selections = mapOf("SHOW" to showCost)
      )
      isSubmitting = false
      val receipt = debitRes.getOrElse { err ->
        errorText = err.message ?: "Show failed."
        return@launch
      }
      activeHandBetTxIds = activeHandBetTxIds + (receipt.txId to receipt.totalAmount)
      potAmount += showCost
      playerTotalBet += showCost
      settleShowdown("Showdown")
    }
  }

  fun playerFold() {
    isPlayerFolded = true
    settleShowdown("Player folded")
  }

  val callCost = if (isPlayerSeen) currentStake * 2L else currentStake

  CasinoTableBackdrop {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState()),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      // Top Bar with real CoinWalletEntity balance
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
          .padding(horizontal = 10.dp, vertical = 8.dp)
      ) {
        IconButton(
          onClick = onBackClick,
          modifier = Modifier
            .clip(CircleShape)
            .background(Color(0xAA1A0B31))
            .border(1.dp, CasinoColors.GoldPrimary.copy(alpha = 0.55f), CircleShape)
            .testTag("casino_game_back_button")
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back",
            tint = CasinoColors.GoldBright
          )
        }
        Text(
          text = "TEEN PATTI",
          fontFamily = CinzelDisplayFont,
          color = CasinoColors.GoldBright,
          fontSize = 15.sp,
          fontWeight = FontWeight.Bold,
          letterSpacing = 1.1.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
        )
        RealWalletBalancePill(balance = walletBalance)
      }

      Spacer(modifier = Modifier.height(6.dp))

      // AI Opponents Row
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
      ) {
        aiSeats.forEach { seat ->
          AiOpponentCard(
            seat = seat,
            revealCards = phase == TeenPattiPhase.SHOWDOWN && !seat.isFolded,
            modifier = Modifier.weight(1f)
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      // Center Pot & Status Table Oval
      Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xBB1B0933),
        border = BorderStroke(1.6.dp, CasinoColors.GoldVerticalGradient),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp)
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.padding(vertical = 14.dp, horizontal = 14.dp)
        ) {
          Text(
            text = "TOTAL POT • ROUND $roundNumber",
            color = CasinoColors.MutedText,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.3.sp
          )
          Text(
            text = "${LivoGameBettingChips.formatFull(potAmount)} Coins",
            fontFamily = CinzelDisplayFont,
            color = CasinoColors.GoldBright,
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.testTag("tp_pot_amount")
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = statusText,
            color = CasinoColors.IvoryText,
            fontSize = 12.sp,
            textAlign = TextAlign.Center
          )
          AnimatedVisibility(visible = winnerBanner != null, enter = fadeIn()) {
            GameOutcomeBanner(
              isWin = roundWon,
              title = if (roundWon) "YOU WIN!" else "HAND LOST",
              subtitle = winnerBanner.orEmpty(),
              amountText = if (roundWon) "+${LivoGameBettingChips.formatShort(lastWonAmount)}" else "-${LivoGameBettingChips.formatShort(playerTotalBet)}",
              modifier = Modifier.padding(top = 10.dp).testTag("tp_winner_banner")
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      // Player Hand Area
      Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xCC160827),
        border = BorderStroke(1.4.dp, if (isPlayerSeen) CasinoColors.GoldBright else CasinoColors.NeonPurple.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp)
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.padding(14.dp)
        ) {
          Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              text = "YOUR HAND",
              fontFamily = CinzelDisplayFont,
              color = CasinoColors.GoldBright,
              fontSize = 13.sp,
              fontWeight = FontWeight.Bold
            )
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = if (isPlayerSeen) CasinoColors.EmeraldWin.copy(alpha = 0.25f) else CasinoColors.RoyalPurple,
              border = BorderStroke(1.dp, if (isPlayerSeen) CasinoColors.EmeraldWin else CasinoColors.NeonPurple)
            ) {
              Text(
                text = when {
                  phase == TeenPattiPhase.WAITING_DEAL -> "READY"
                  isPlayerFolded -> "FOLDED"
                  isPlayerSeen -> "SEEN (2×)"
                  else -> "BLIND (1×)"
                },
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
              )
            }
          }

          Spacer(modifier = Modifier.height(12.dp))

          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (i in 0 until 3) {
              CasinoPlayingCard(
                card = playerCards.getOrNull(i),
                isFaceUp = isPlayerSeen && playerCards.size == 3,
                width = 80.dp,
                height = 116.dp,
                highlightColor = if (phase == TeenPattiPhase.SHOWDOWN && roundWon) CasinoColors.EmeraldWin else null
              )
            }
          }

          if (isPlayerSeen && playerEval != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = playerEval!!.label,
              fontFamily = CinzelDisplayFont,
              color = CasinoColors.GoldBright,
              fontSize = 13.5.sp,
              fontWeight = FontWeight.Bold
            )
          }

          if (phase == TeenPattiPhase.PLAYER_TURN && !isPlayerSeen) {
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
              onClick = { isPlayerSeen = true },
              border = BorderStroke(1.dp, CasinoColors.GoldBright),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = CasinoColors.GoldBright),
              modifier = Modifier.heightIn(min = 48.dp).testTag("tp_see_cards_button")
            ) {
              Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("SEE CARDS", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
          }
        }
      }

      if (!errorText.isNullOrBlank()) {
        Text(
          text = errorText.orEmpty(),
          color = Color(0xFFFF8080),
          fontSize = 11.5.sp,
          fontWeight = FontWeight.SemiBold,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )
      }

      Spacer(modifier = Modifier.height(12.dp))

      if (phase == TeenPattiPhase.WAITING_DEAL || phase == TeenPattiPhase.SHOWDOWN) {
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = Color(0xCC170929),
          border = BorderStroke(1.dp, CasinoColors.GoldPrimary.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp)
        ) {
          Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(12.dp)
          ) {
            CoinChipSelectorBar(
              selectedChip = bootAmount,
              onSelectChip = { bootAmount = it; errorText = null }
            )
            GlossyGoldButton(
              text = when {
                isSubmitting -> "PLACING BET..."
                walletBalance < bootAmount -> "INSUFFICIENT BALANCE"
                phase == TeenPattiPhase.SHOWDOWN -> "BET ${LivoGameBettingChips.formatShort(bootAmount)} & DEAL"
                else -> "BET ${LivoGameBettingChips.formatShort(bootAmount)} • DEAL"
              },
              enabled = !isSubmitting && walletBalance >= bootAmount,
              onClick = { dealNewHand() },
              modifier = Modifier.fillMaxWidth().testTag("tp_deal_button")
            )
          }
        }
      } else {
        Column(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp)
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            GlossyGoldButton(
              text = "CALL ${LivoGameBettingChips.formatShort(callCost)}",
              enabled = phase == TeenPattiPhase.PLAYER_TURN && !isSubmitting && walletBalance >= callCost,
              onClick = { playerCallOrRaise(1) },
              modifier = Modifier.weight(1f).testTag("tp_call_button")
            )
            GlossyGoldButton(
              text = "RAISE ${LivoGameBettingChips.formatShort(callCost * 2L)}",
              enabled = phase == TeenPattiPhase.PLAYER_TURN && !isSubmitting && walletBalance >= callCost * 2L,
              onClick = { playerCallOrRaise(2) },
              modifier = Modifier.weight(1f).testTag("tp_raise_button")
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            GlossyGoldButton(
              text = "FOLD",
              isCrimson = true,
              enabled = phase == TeenPattiPhase.PLAYER_TURN && !isSubmitting,
              onClick = { playerFold() },
              modifier = Modifier.weight(1f).testTag("tp_fold_button")
            )
            GlossyGoldButton(
              text = "SHOW (${activeAiCount()} AI)",
              enabled = phase == TeenPattiPhase.PLAYER_TURN && !isSubmitting && walletBalance >= callCost,
              onClick = { playerShow() },
              modifier = Modifier.weight(1f).testTag("tp_show_button")
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      if (tpHistory.isNotEmpty()) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = Color(0xAA140724),
          border = BorderStroke(1.dp, Color(0x44F5B727)),
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp)
        ) {
          Column(modifier = Modifier.padding(12.dp)) {
            Text(
              text = "RECENT HANDS",
              color = CasinoColors.GoldBright,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              letterSpacing = 1.2.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            tpHistory.forEach { h ->
              Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
              ) {
                Text(
                  text = "${h.selectionsSummary} • ${h.status}",
                  color = CasinoColors.IvoryText,
                  fontSize = 11.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Text(
                  text = if (h.wonAmount > 0) "+${LivoGameBettingChips.formatShort(h.wonAmount)}" else "-${LivoGameBettingChips.formatShort(h.stakeAmount)}",
                  color = if (h.status == "WIN") CasinoColors.EmeraldWin else CasinoColors.RubyGlow,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold
                )
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0x99140724),
        border = BorderStroke(1.dp, Color(0x33F5B727)),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp)
      ) {
        Text(
          text = "Rankings: Trail > Pure Seq > Seq (A-K-Q > A-2-3) > Color > Pair > High Card",
          color = CasinoColors.MutedText,
          fontSize = 10.5.sp,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(10.dp)
        )
      }

      Spacer(modifier = Modifier.height(22.dp))
    }
  }
}

@Composable
private fun AiOpponentCard(
  seat: AiSeat,
  revealCards: Boolean,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = if (seat.isFolded) Color(0x77120A1E) else Color(0xCC1E0B38),
    border = BorderStroke(1.dp, if (seat.isFolded) Color(0x44808080) else seat.accentColor.copy(alpha = 0.75f)),
    modifier = modifier
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.padding(8.dp)
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(34.dp)
          .clip(CircleShape)
          .background(Brush.radialGradient(listOf(seat.accentColor, Color(0xFF140726))))
          .border(1.2.dp, CasinoColors.GoldBright, CircleShape)
      ) {
        Text(seat.avatarEmoji, fontSize = 16.sp)
      }
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = seat.name,
        color = if (seat.isFolded) CasinoColors.MutedText else Color.White,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Bold
      )
      Text(
        text = seat.lastAction,
        color = if (seat.isFolded) CasinoColors.RubyGlow else CasinoColors.GoldBright,
        fontSize = 9.sp,
        maxLines = 1
      )
      Spacer(modifier = Modifier.height(6.dp))
      if (revealCards && seat.cards.size == 3) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
          seat.cards.forEach { card ->
            CasinoPlayingCard(card = card, isFaceUp = true, width = 28.dp, height = 42.dp)
          }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
          text = seat.evaluation?.rank?.displayName.orEmpty(),
          color = CasinoColors.EmeraldWin,
          fontSize = 8.5.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1
        )
      } else {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
          repeat(3) {
            CasinoPlayingCard(card = null, isFaceUp = false, width = 26.dp, height = 38.dp)
          }
        }
      }
    }
  }
}
