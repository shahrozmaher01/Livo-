package com.example.ui.screens.gaming

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.gaming.*
import kotlinx.coroutines.delay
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
  onBackClick: () -> Unit
) {
  val context = LocalContext.current
  val store = remember(userId) { LivoGamingStore.get(context, userId) }
  val uiState by store.state.collectAsStateWithLifecycle()
  val scope = rememberCoroutineScope()

  BackHandler { onBackClick() }

  val initialSeats = remember {
    listOf(
      AiSeat(0, "Vikram", "👑", Color(0xFFDC143C)),
      AiSeat(1, "Maya", "💎", Color(0xFFA855F7)),
      AiSeat(2, "Tariq", "🔥", Color(0xFFF59E0B))
    )
  }

  var bootAmount by remember { mutableLongStateOf(500L) }
  var currentStake by remember { mutableLongStateOf(500L) }
  var potAmount by remember { mutableLongStateOf(0L) }
  var playerTotalBet by remember { mutableLongStateOf(0L) }
  var phase by remember { mutableStateOf(TeenPattiPhase.WAITING_DEAL) }
  var playerCards by remember { mutableStateOf<List<PlayingCard>>(emptyList()) }
  var isPlayerSeen by remember { mutableStateOf(false) }
  var isPlayerFolded by remember { mutableStateOf(false) }
  var aiSeats by remember { mutableStateOf(initialSeats) }
  var playerEval by remember { mutableStateOf<TeenPattiEvaluation?>(null) }
  var statusText by remember { mutableStateOf("Choose Boot Amount and tap DEAL CARDS") }
  var winnerBanner by remember { mutableStateOf<String?>(null) }
  var roundWon by remember { mutableStateOf(false) }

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

    if (contenders.isEmpty()) {
      winnerBanner = "Round ended • No active contenders."
      roundWon = false
      return
    }

    val winner = contenders.maxByOrNull { it.second }!!
    if (winner.third) {
      store.creditWin("Teen Patti", potAmount, "$reason • ${winner.second.label}")
      roundWon = true
      winnerBanner = "YOU WIN ${formatDemoCoins(potAmount)}!\n${winner.second.label}"
      statusText = if (autoWinIfLast) "All opponents folded!" else "Showdown winner: You!"
    } else {
      roundWon = false
      winnerBanner = "${winner.first} WINS ${formatDemoCoins(potAmount)}\n${winner.second.label}"
      statusText = "Better luck next hand!"
    }
    store.recordGameResult(
      gameName = "Teen Patti",
      betAmount = playerTotalBet,
      winAmount = if (winner.third) potAmount else 0L,
      summary = "${winner.first} won • ${winner.second.label}"
    )
  }

  fun dealNewHand() {
    if (!store.placeBet("Teen Patti", bootAmount, "Boot ante")) {
      statusText = "Not enough virtual coins. Tap + to refill demo coins."
      return
    }
    val deck = createShuffledDeck()
    val pCards = deck.subList(0, 3)
    playerCards = pCards
    playerEval = evaluateTeenPattiHand(pCards)
    isPlayerSeen = false
    isPlayerFolded = false
    winnerBanner = null
    roundWon = false
    currentStake = bootAmount
    playerTotalBet = bootAmount
    potAmount = bootAmount * 4L // Player + 3 AI seats

    aiSeats = listOf(
      AiSeat(0, "Vikram", "👑", Color(0xFFDC143C), deck.subList(3, 6), lastAction = "Boot paid"),
      AiSeat(1, "Maya", "💎", Color(0xFFA855F7), deck.subList(6, 9), lastAction = "Boot paid"),
      AiSeat(2, "Tariq", "🔥", Color(0xFFF59E0B), deck.subList(9, 12), lastAction = "Boot paid")
    )
    phase = TeenPattiPhase.PLAYER_TURN
    statusText = "Cards dealt! Play BLIND (1×) or tap SEE CARDS (2× stake)"
  }

  fun runAiTurns() {
    phase = TeenPattiPhase.AI_TURN
    scope.launch {
      delay(if (uiState.animationsEnabled) 600L else 120L)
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
        delay(if (uiState.animationsEnabled) 320L else 60L)
      }

      potAmount += potDelta
      val remainingAi = updated.count { !it.isFolded }
      if (remainingAi == 0) {
        settleShowdown("Opponents folded", autoWinIfLast = true)
      } else {
        phase = TeenPattiPhase.PLAYER_TURN
        statusText = "Your turn • Pot is ${formatDemoCoins(potAmount)}"
      }
    }
  }

  fun playerCallOrRaise(multiplier: Int) {
    val stake = (if (isPlayerSeen) currentStake * 2L else currentStake) * multiplier
    if (!store.placeBet("Teen Patti", stake, if (multiplier > 1) "Raise" else "Call")) {
      statusText = "Not enough virtual coins for ${formatDemoCoins(stake)}."
      return
    }
    if (multiplier > 1) currentStake *= 2L
    potAmount += stake
    playerTotalBet += stake
    statusText = if (multiplier > 1) "You RAISED to ${formatDemoCoins(stake)}!" else "You CALLED ${formatDemoCoins(stake)}."
    runAiTurns()
  }

  fun playerShow() {
    val showCost = if (isPlayerSeen) currentStake * 2L else currentStake
    if (!store.placeBet("Teen Patti", showCost, "Show")) {
      statusText = "Not enough virtual coins to Show."
      return
    }
    potAmount += showCost
    playerTotalBet += showCost
    settleShowdown("Showdown")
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
      CasinoGameTopBar(
        title = "TEEN PATTI",
        balance = uiState.balance,
        onBackClick = onBackClick,
        onAddCoins = { store.addDemoCoins(10_000L, "Teen Patti Refill") }
      )

      DemoCoinsBadge(modifier = Modifier.padding(top = 2.dp))

      Spacer(modifier = Modifier.height(10.dp))

      // AI Opponents Row
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp)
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
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp)
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.padding(vertical = 14.dp, horizontal = 14.dp)
        ) {
          Text(
            text = "TOTAL POT",
            color = CasinoColors.MutedText,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.6.sp
          )
          Text(
            text = "₵ ${formatDemoCoins(potAmount)}",
            fontFamily = CinzelDisplayFont,
            color = CasinoColors.GoldBright,
            fontSize = 26.sp,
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
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (roundWon) Color(0xCC065F46) else Color(0xCC6B142C),
              border = BorderStroke(1.2.dp, if (roundWon) CasinoColors.EmeraldWin else CasinoColors.GoldPrimary),
              modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
                .testTag("tp_winner_banner")
            ) {
              Text(
                text = winnerBanner.orEmpty(),
                fontFamily = CinzelDisplayFont,
                color = CasinoColors.GoldBright,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(10.dp)
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Player Hand Area
      Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xCC160827),
        border = BorderStroke(1.4.dp, if (isPlayerSeen) CasinoColors.GoldBright else CasinoColors.NeonPurple.copy(alpha = 0.7f)),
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
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("tp_see_cards_button")
            ) {
              Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("SEE CARDS", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Controls based on Phase
      if (phase == TeenPattiPhase.WAITING_DEAL || phase == TeenPattiPhase.SHOWDOWN) {
        Text(
          text = "SELECT BOOT AMOUNT",
          color = CasinoColors.MutedText,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
          letterSpacing = 1.2.sp
        )
        Spacer(modifier = Modifier.height(8.dp))
        Box(modifier = Modifier.padding(horizontal = 14.dp)) {
          CasinoChipSelector(
            amounts = listOf(100L, 500L, 1_000L, 2_500L, 5_000L),
            selectedAmount = bootAmount,
            onSelect = { bootAmount = it }
          )
        }
        Spacer(modifier = Modifier.height(14.dp))
        GlossyGoldButton(
          text = if (phase == TeenPattiPhase.SHOWDOWN) "NEW HAND • DEAL" else "DEAL CARDS",
          onClick = { dealNewHand() },
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .testTag("tp_deal_button")
        )
      } else {
        Column(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            GlossyGoldButton(
              text = "CALL ${formatDemoCoins(callCost)}",
              enabled = phase == TeenPattiPhase.PLAYER_TURN,
              onClick = { playerCallOrRaise(1) },
              modifier = Modifier
                .weight(1f)
                .testTag("tp_call_button")
            )
            GlossyGoldButton(
              text = "RAISE 2×",
              enabled = phase == TeenPattiPhase.PLAYER_TURN,
              onClick = { playerCallOrRaise(2) },
              modifier = Modifier
                .weight(1f)
                .testTag("tp_raise_button")
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            GlossyGoldButton(
              text = "FOLD",
              isCrimson = true,
              enabled = phase == TeenPattiPhase.PLAYER_TURN,
              onClick = { playerFold() },
              modifier = Modifier
                .weight(1f)
                .testTag("tp_fold_button")
            )
            GlossyGoldButton(
              text = "SHOW (${activeAiCount()} AI)",
              enabled = phase == TeenPattiPhase.PLAYER_TURN,
              onClick = { playerShow() },
              modifier = Modifier
                .weight(1f)
                .testTag("tp_show_button")
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Hand Ranking Cheat Sheet
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0x99140724),
        border = BorderStroke(1.dp, Color(0x33F5B727)),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp)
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
            CasinoPlayingCard(
              card = card,
              isFaceUp = true,
              width = 28.dp,
              height = 42.dp
            )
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
            CasinoPlayingCard(
              card = null,
              isFaceUp = false,
              width = 26.dp,
              height = 38.dp
            )
          }
        }
      }
    }
  }
}
