package com.example.ui.screens.gaming

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.gaming.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class BlackjackPhase {
  BETTING,
  PLAYER_TURN,
  DEALER_TURN,
  FINISHED
}

@Composable
fun BlackjackGame(
  store: LivoGamingStore,
  uiState: LivoGamingUiState,
  onBack: () -> Unit
) {
  val scope = rememberCoroutineScope()
  var deck by remember { mutableStateOf(createShuffledDeck()) }
  var playerHand by remember { mutableStateOf<List<PlayingCard>>(emptyList()) }
  var dealerHand by remember { mutableStateOf<List<PlayingCard>>(emptyList()) }
  var betAmount by remember { mutableLongStateOf(1_000L) }
  var activeBet by remember { mutableLongStateOf(1_000L) }
  var phase by remember { mutableStateOf(BlackjackPhase.BETTING) }
  var hideDealerHole by remember { mutableStateOf(true) }
  var outcomeBanner by remember { mutableStateOf<String?>(null) }
  var didWin by remember { mutableStateOf(false) }

  fun drawCard(): PlayingCard {
    if (deck.isEmpty()) deck = createShuffledDeck()
    val top = deck.first()
    deck = deck.drop(1)
    return top
  }

  fun finishRound(pHand: List<PlayingCard>, dHand: List<PlayingCard>, wager: Long) {
    hideDealerHole = false
    val pTotal = evaluateBlackjackTotal(pHand)
    val dTotal = evaluateBlackjackTotal(dHand)
    val pBj = isBlackjack(pHand)
    val dBj = isBlackjack(dHand)

    val (payout, msg, winFlag) = when {
      pTotal > 21 -> Triple(0L, "BUST ($pTotal)! Dealer wins.", false)
      pBj && !dBj -> {
        val pay = (wager * 2.5).toLong()
        Triple(pay, "BLACKJACK! +${formatDemoCoins(pay)} coins!", true)
      }
      dTotal > 21 -> {
        val pay = wager * 2L
        Triple(pay, "DEALER BUST ($dTotal)! +${formatDemoCoins(pay)}", true)
      }
      pTotal > dTotal -> {
        val pay = wager * 2L
        Triple(pay, "YOU WIN $pTotal vs $dTotal! +${formatDemoCoins(pay)}", true)
      }
      pTotal == dTotal -> Triple(wager, "PUSH ($pTotal vs $dTotal) • Bet returned", true)
      else -> Triple(0L, "Dealer wins ($dTotal vs $pTotal)", false)
    }

    if (payout > 0L) store.creditWin("Blackjack", payout, msg)
    store.recordGameResult(
      gameName = "Blackjack",
      betAmount = wager,
      winAmount = payout,
      summary = "You $pTotal vs Dealer $dTotal"
    )
    didWin = winFlag
    outcomeBanner = msg
    phase = BlackjackPhase.FINISHED
  }

  fun dealerPlay(currentPlayer: List<PlayingCard>, currentDealer: List<PlayingCard>, wager: Long) {
    phase = BlackjackPhase.DEALER_TURN
    hideDealerHole = false
    scope.launch {
      var dHand = currentDealer
      while (evaluateBlackjackTotal(dHand) < 17) {
        delay(if (uiState.animationsEnabled) 500L else 100L)
        dHand = dHand + drawCard()
        dealerHand = dHand
      }
      delay(250L)
      finishRound(currentPlayer, dHand, wager)
    }
  }

  fun startDeal() {
    if (!store.placeBet("Blackjack", betAmount, "Blackjack deal")) {
      outcomeBanner = "Not enough virtual coins. Tap + to refill demo coins."
      didWin = false
      return
    }
    deck = createShuffledDeck()
    val p = listOf(drawCard(), drawCard())
    val d = listOf(drawCard(), drawCard())
    playerHand = p
    dealerHand = d
    activeBet = betAmount
    hideDealerHole = true
    outcomeBanner = null
    didWin = false

    if (isBlackjack(p)) {
      finishRound(p, d, betAmount)
    } else {
      phase = BlackjackPhase.PLAYER_TURN
    }
  }

  fun hit() {
    if (phase != BlackjackPhase.PLAYER_TURN) return
    val next = playerHand + drawCard()
    playerHand = next
    if (evaluateBlackjackTotal(next) > 21) {
      finishRound(next, dealerHand, activeBet)
    }
  }

  fun stand() {
    if (phase != BlackjackPhase.PLAYER_TURN) return
    dealerPlay(playerHand, dealerHand, activeBet)
  }

  fun doubleDown() {
    if (phase != BlackjackPhase.PLAYER_TURN || playerHand.size != 2) return
    if (!store.placeBet("Blackjack", activeBet, "Double Down")) {
      outcomeBanner = "Not enough virtual coins to double down."
      return
    }
    val doubledBet = activeBet * 2L
    activeBet = doubledBet
    val next = playerHand + drawCard()
    playerHand = next
    if (evaluateBlackjackTotal(next) > 21) {
      finishRound(next, dealerHand, doubledBet)
    } else {
      dealerPlay(next, dealerHand, doubledBet)
    }
  }

  val playerTotal = evaluateBlackjackTotal(playerHand)
  val dealerShownTotal = if (hideDealerHole && dealerHand.isNotEmpty()) {
    evaluateBlackjackTotal(listOf(dealerHand.first()))
  } else {
    evaluateBlackjackTotal(dealerHand)
  }

  CasinoTableBackdrop {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState()),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      CasinoGameTopBar(
        title = "BLACKJACK 21",
        balance = uiState.balance,
        onBackClick = onBack,
        onAddCoins = { store.addDemoCoins(10_000L, "Blackjack Refill") }
      )
      DemoCoinsBadge()
      Spacer(modifier = Modifier.height(14.dp))

      // Dealer Area
      Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xBB160829),
        border = BorderStroke(1.3.dp, CasinoColors.GoldPrimary.copy(alpha = 0.6f)),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp)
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
              text = "DEALER",
              fontFamily = CinzelDisplayFont,
              color = CasinoColors.GoldBright,
              fontSize = 13.sp,
              fontWeight = FontWeight.Bold
            )
            Text(
              text = if (dealerHand.isEmpty()) "—" else if (hideDealerHole) "$dealerShownTotal + ?" else "$dealerShownTotal",
              color = CasinoColors.IvoryText,
              fontSize = 13.sp,
              fontWeight = FontWeight.ExtraBold
            )
          }
          Spacer(modifier = Modifier.height(10.dp))
          if (dealerHand.isEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              repeat(2) { CasinoPlayingCard(null, false, width = 72.dp, height = 104.dp) }
            }
          } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              dealerHand.forEachIndexed { idx, card ->
                CasinoPlayingCard(
                  card = card,
                  isFaceUp = !(hideDealerHole && idx == 1),
                  width = 72.dp,
                  height = 104.dp
                )
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      AnimatedVisibility(visible = outcomeBanner != null, enter = fadeIn()) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = if (didWin) Color(0xCC065F46) else Color(0xCC6B142C),
          border = BorderStroke(1.2.dp, if (didWin) CasinoColors.EmeraldWin else CasinoColors.RubyGlow),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .testTag("blackjack_result_banner")
        ) {
          Text(
            text = outcomeBanner.orEmpty(),
            fontFamily = CinzelDisplayFont,
            color = CasinoColors.GoldBright,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(10.dp)
          )
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      // Player Area
      Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xCC1B0A33),
        border = BorderStroke(1.5.dp, if (phase == BlackjackPhase.PLAYER_TURN) CasinoColors.GoldBright else CasinoColors.NeonPurple.copy(alpha = 0.65f)),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp)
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
            Text(
              text = if (playerHand.isEmpty()) "—" else "$playerTotal",
              color = if (playerTotal > 21) CasinoColors.RubyGlow else CasinoColors.GoldBright,
              fontSize = 16.sp,
              fontWeight = FontWeight.ExtraBold
            )
          }
          Spacer(modifier = Modifier.height(10.dp))
          if (playerHand.isEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              repeat(2) { CasinoPlayingCard(null, false, width = 72.dp, height = 104.dp) }
            }
          } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              playerHand.forEach { card ->
                CasinoPlayingCard(
                  card = card,
                  isFaceUp = true,
                  width = 72.dp,
                  height = 104.dp,
                  highlightColor = if (playerTotal == 21) CasinoColors.EmeraldWin else null
                )
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      if (phase == BlackjackPhase.BETTING || phase == BlackjackPhase.FINISHED) {
        Box(modifier = Modifier.padding(horizontal = 14.dp)) {
          CasinoChipSelector(
            amounts = listOf(50_000L, 100_000L, 500_000L, 1_000_000L, 5_000_000L),
            selectedAmount = betAmount,
            onSelect = { betAmount = it }
          )
        }
        Spacer(modifier = Modifier.height(14.dp))
        GlossyGoldButton(
          text = if (phase == BlackjackPhase.FINISHED) "NEW DEAL (${formatDemoCoins(betAmount)})" else "DEAL HAND (${formatDemoCoins(betAmount)})",
          onClick = { startDeal() },
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .testTag("blackjack_deal_button")
        )
      } else {
        Column(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            GlossyGoldButton(
              text = "HIT",
              enabled = phase == BlackjackPhase.PLAYER_TURN,
              onClick = { hit() },
              modifier = Modifier
                .weight(1f)
                .testTag("blackjack_hit_button")
            )
            GlossyGoldButton(
              text = "STAND",
              isCrimson = true,
              enabled = phase == BlackjackPhase.PLAYER_TURN,
              onClick = { stand() },
              modifier = Modifier
                .weight(1f)
                .testTag("blackjack_stand_button")
            )
          }
          if (playerHand.size == 2 && phase == BlackjackPhase.PLAYER_TURN) {
            GlossyGoldButton(
              text = "DOUBLE DOWN (+${formatDemoCoins(activeBet)})",
              onClick = { doubleDown() },
              modifier = Modifier
                .fillMaxWidth()
                .testTag("blackjack_double_button")
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(22.dp))
    }
  }
}
