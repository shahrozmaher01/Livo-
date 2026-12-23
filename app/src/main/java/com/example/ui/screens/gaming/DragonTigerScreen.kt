package com.example.ui.screens.gaming

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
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

private enum class DragonTigerPhase {
  BETTING,
  DEALING,
  RESULT
}

@Composable
fun DragonTigerScreen(
  userId: String?,
  onBackClick: () -> Unit
) {
  val context = LocalContext.current
  val store = remember(userId) { LivoGamingStore.get(context, userId) }
  val uiState by store.state.collectAsStateWithLifecycle()
  val scope = rememberCoroutineScope()

  BackHandler { onBackClick() }

  var selectedBet by remember { mutableStateOf(DragonTigerBet.DRAGON) }
  var betAmount by remember { mutableLongStateOf(1_000L) }
  var phase by remember { mutableStateOf(DragonTigerPhase.BETTING) }
  var dragonCard by remember { mutableStateOf<PlayingCard?>(null) }
  var tigerCard by remember { mutableStateOf<PlayingCard?>(null) }
  var dragonFaceUp by remember { mutableStateOf(false) }
  var tigerFaceUp by remember { mutableStateOf(false) }
  var outcome by remember { mutableStateOf<DragonTigerBet?>(null) }
  var payoutWon by remember { mutableLongStateOf(0L) }
  var statusMessage by remember { mutableStateOf<String?>(null) }
  var roadHistory by remember { mutableStateOf(listOf<DragonTigerBet>()) }
  var errorBanner by remember { mutableStateOf<String?>(null) }

  val pulseAnim = rememberInfiniteTransition(label = "dt_pulse")
  val vsGlow by pulseAnim.animateFloat(
    initialValue = 0.92f,
    targetValue = 1.08f,
    animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "vs_glow"
  )

  fun startRound() {
    if (phase == DragonTigerPhase.DEALING) return
    errorBanner = null
    if (!store.placeBet("Dragon Tiger", betAmount, "Bet on ${selectedBet.label}")) {
      errorBanner = "Not enough virtual coins. Tap + to refill demo coins."
      return
    }
    phase = DragonTigerPhase.DEALING
    dragonFaceUp = false
    tigerFaceUp = false
    outcome = null
    payoutWon = 0L
    statusMessage = "Dealing cards..."

    val deck = createShuffledDeck()
    val dCard = deck[0]
    val tCard = deck[1]
    dragonCard = dCard
    tigerCard = tCard

    scope.launch {
      delay(if (uiState.animationsEnabled) 400L else 80L)
      dragonFaceUp = true
      delay(if (uiState.animationsEnabled) 550L else 80L)
      tigerFaceUp = true
      delay(if (uiState.animationsEnabled) 480L else 80L)

      val result = evaluateDragonTiger(dCard, tCard)
      val payout = calculateDragonTigerPayout(selectedBet, betAmount, result)
      outcome = result
      payoutWon = payout
      roadHistory = (listOf(result) + roadHistory).take(24)

      val message = when {
        result == DragonTigerBet.TIE && selectedBet == DragonTigerBet.TIE -> {
          store.creditWin("Dragon Tiger", payout, "Tie Win (8:1)")
          "TIE! You won +${formatDemoCoins(payout)} coins!"
        }
        result == DragonTigerBet.TIE -> {
          if (payout > 0L) store.creditWin("Dragon Tiger", payout, "Tie 50% Refund")
          "TIE! 50% refunded (+${formatDemoCoins(payout)})"
        }
        result == selectedBet -> {
          store.creditWin("Dragon Tiger", payout, "${result.label} Win")
          "${result.label} WINS! +${formatDemoCoins(payout)} coins!"
        }
        else -> "${result.label} wins this round."
      }
      store.recordGameResult(
        gameName = "Dragon Tiger",
        betAmount = betAmount,
        winAmount = payout,
        summary = "${dCard.displayLabel} vs ${tCard.displayLabel} • ${result.label}"
      )
      statusMessage = message
      phase = DragonTigerPhase.RESULT
    }
  }

  fun resetForReplay() {
    phase = DragonTigerPhase.BETTING
    dragonCard = null
    tigerCard = null
    dragonFaceUp = false
    tigerFaceUp = false
    outcome = null
    payoutWon = 0L
    statusMessage = null
    errorBanner = null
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
        title = "DRAGON TIGER",
        balance = uiState.balance,
        onBackClick = onBackClick,
        onAddCoins = { store.addDemoCoins(10_000L, "Dragon Tiger Refill") }
      )

      DemoCoinsBadge(modifier = Modifier.padding(top = 2.dp))

      Spacer(modifier = Modifier.height(10.dp))

      // History Bead Road
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xBB140726),
        border = BorderStroke(1.dp, CasinoColors.GoldPrimary.copy(alpha = 0.45f)),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
          Text(
            text = "ROAD",
            color = CasinoColors.MutedText,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
          )
          Spacer(modifier = Modifier.width(8.dp))
          if (roadHistory.isEmpty()) {
            Text(
              text = "No rounds played yet • Ace low (1) to King high (13)",
              color = CasinoColors.MutedText.copy(alpha = 0.75f),
              fontSize = 10.5.sp
            )
          } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(roadHistory) { item ->
                val bg = when (item) {
                  DragonTigerBet.DRAGON -> CasinoColors.CrimsonRed
                  DragonTigerBet.TIGER -> CasinoColors.SapphireBlue
                  DragonTigerBet.TIE -> CasinoColors.GoldDark
                }
                val ch = when (item) {
                  DragonTigerBet.DRAGON -> "D"
                  DragonTigerBet.TIGER -> "T"
                  DragonTigerBet.TIE -> "="
                }
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(bg)
                    .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape)
                ) {
                  Text(ch, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                }
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Dragon vs Tiger Table Arena
      Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xAA160829),
        border = BorderStroke(1.6.dp, CasinoColors.GoldVerticalGradient),
        shadowElevation = 14.dp,
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp)
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.padding(vertical = 18.dp, horizontal = 12.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier.fillMaxWidth()
          ) {
            // Dragon Card Column
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier.weight(1f)
            ) {
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = CasinoColors.DeepRuby,
                border = BorderStroke(1.2.dp, CasinoColors.RubyGlow)
              ) {
                Text(
                  text = "DRAGON",
                  fontFamily = CinzelDisplayFont,
                  color = Color.White,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.ExtraBold,
                  letterSpacing = 1.sp,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
              }
              Spacer(modifier = Modifier.height(10.dp))
              CasinoPlayingCard(
                card = dragonCard,
                isFaceUp = dragonFaceUp,
                width = 88.dp,
                height = 126.dp,
                highlightColor = if (outcome == DragonTigerBet.DRAGON) CasinoColors.RubyGlow else null
              )
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = if (dragonFaceUp && dragonCard != null) "Value: ${dragonCard!!.rank.dragonTigerValue}" else "—",
                color = if (outcome == DragonTigerBet.DRAGON) CasinoColors.GoldBright else CasinoColors.MutedText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
              )
            }

            // Center VS Emblem
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .scale(if (phase == DragonTigerPhase.DEALING) vsGlow else 1f)
                .size(48.dp)
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(CasinoColors.GoldBright, CasinoColors.GoldDark)))
                .border(2.dp, Color.White.copy(alpha = 0.8f), CircleShape)
            ) {
              Text(
                text = "VS",
                fontFamily = CinzelDisplayFont,
                color = Color(0xFF281200),
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold
              )
            }

            // Tiger Card Column
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier.weight(1f)
            ) {
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF0E2A6E),
                border = BorderStroke(1.2.dp, CasinoColors.ElectricBlue)
              ) {
                Text(
                  text = "TIGER",
                  fontFamily = CinzelDisplayFont,
                  color = Color.White,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.ExtraBold,
                  letterSpacing = 1.sp,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
              }
              Spacer(modifier = Modifier.height(10.dp))
              CasinoPlayingCard(
                card = tigerCard,
                isFaceUp = tigerFaceUp,
                width = 88.dp,
                height = 126.dp,
                highlightColor = if (outcome == DragonTigerBet.TIGER) CasinoColors.ElectricBlue else null
              )
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = if (tigerFaceUp && tigerCard != null) "Value: ${tigerCard!!.rank.dragonTigerValue}" else "—",
                color = if (outcome == DragonTigerBet.TIGER) CasinoColors.GoldBright else CasinoColors.MutedText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }

          AnimatedVisibility(
            visible = statusMessage != null,
            enter = fadeIn() + scaleIn(initialScale = 0.9f)
          ) {
            val isGood = payoutWon > 0L && (outcome == selectedBet || outcome == DragonTigerBet.TIE)
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (isGood) Color(0xCC065F46) else Color(0xCC581C2E),
              border = BorderStroke(
                1.2.dp,
                if (isGood) CasinoColors.EmeraldWin else CasinoColors.RubyGlow
              ),
              modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp)
                .testTag("dt_result_banner")
            ) {
              Text(
                text = statusMessage.orEmpty(),
                fontFamily = CinzelDisplayFont,
                color = CasinoColors.GoldBright,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Betting Zone Cards
      Text(
        text = "CHOOSE YOUR SIDE",
        color = CasinoColors.GoldBright,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.6.sp
      )
      Spacer(modifier = Modifier.height(8.dp))
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp)
      ) {
        BetZoneCard(
          label = "DRAGON",
          payout = "1:1 PAYOUT",
          accentColor = CasinoColors.CrimsonRed,
          gradient = CasinoColors.CrimsonGradient,
          selected = selectedBet == DragonTigerBet.DRAGON,
          enabled = phase != DragonTigerPhase.DEALING,
          testTag = "dt_bet_dragon",
          onClick = { selectedBet = DragonTigerBet.DRAGON },
          modifier = Modifier.weight(1.15f)
        )
        BetZoneCard(
          label = "TIE",
          payout = "8:1 PAYOUT",
          accentColor = CasinoColors.GoldPrimary,
          gradient = Brush.verticalGradient(listOf(Color(0xFF4B3005), Color(0xFF281902))),
          selected = selectedBet == DragonTigerBet.TIE,
          enabled = phase != DragonTigerPhase.DEALING,
          testTag = "dt_bet_tie",
          onClick = { selectedBet = DragonTigerBet.TIE },
          modifier = Modifier.weight(0.85f)
        )
        BetZoneCard(
          label = "TIGER",
          payout = "1:1 PAYOUT",
          accentColor = CasinoColors.ElectricBlue,
          gradient = CasinoColors.SapphireGradient,
          selected = selectedBet == DragonTigerBet.TIGER,
          enabled = phase != DragonTigerPhase.DEALING,
          testTag = "dt_bet_tiger",
          onClick = { selectedBet = DragonTigerBet.TIGER },
          modifier = Modifier.weight(1.15f)
        )
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Chip Selector Panel
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xCC170929),
        border = BorderStroke(1.dp, CasinoColors.GoldPrimary.copy(alpha = 0.45f)),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp)
      ) {
        Column(modifier = Modifier.padding(12.dp)) {
          Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              text = "BET AMOUNT",
              color = CasinoColors.MutedText,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              letterSpacing = 1.2.sp
            )
            Text(
              text = "${formatDemoCoins(betAmount)} on ${selectedBet.label}",
              color = CasinoColors.GoldBright,
              fontSize = 12.5.sp,
              fontWeight = FontWeight.ExtraBold
            )
          }
          Spacer(modifier = Modifier.height(10.dp))
          CasinoChipSelector(
            selectedAmount = betAmount,
            onSelect = { if (phase != DragonTigerPhase.DEALING) betAmount = it }
          )
        }
      }

      if (errorBanner != null) {
        Text(
          text = errorBanner.orEmpty(),
          color = CasinoColors.RubyGlow,
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.padding(top = 8.dp, start = 16.dp, end = 16.dp),
          textAlign = TextAlign.Center
        )
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Primary Action Row
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp)
      ) {
        if (phase == DragonTigerPhase.RESULT) {
          GlossyGoldButton(
            text = "REPLAY",
            onClick = { resetForReplay() },
            isCrimson = true,
            modifier = Modifier
              .weight(0.45f)
              .testTag("dt_replay_button"),
            leadingIcon = {
              Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
          )
        }
        GlossyGoldButton(
          text = when (phase) {
            DragonTigerPhase.DEALING -> "DEALING..."
            DragonTigerPhase.RESULT -> "DEAL AGAIN"
            DragonTigerPhase.BETTING -> "START GAME"
          },
          enabled = phase != DragonTigerPhase.DEALING,
          onClick = { startRound() },
          modifier = Modifier
            .weight(1f)
            .testTag("dt_start_button"),
          leadingIcon = {
            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color(0xFF281200), modifier = Modifier.size(20.dp))
          }
        )
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Recent Dragon Tiger Entries
      val dtHistory = uiState.history.filter { it.gameName == "Dragon Tiger" }.take(5)
      if (dtHistory.isNotEmpty()) {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = Color(0xAA140724),
          border = BorderStroke(1.dp, Color(0x44F5B727)),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
        ) {
          Column(modifier = Modifier.padding(12.dp)) {
            Text(
              text = "RECENT ROUNDS",
              color = CasinoColors.GoldBright,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              letterSpacing = 1.2.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            dtHistory.forEach { h ->
              Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 3.dp)
              ) {
                Text(h.summary, color = CasinoColors.IvoryText, fontSize = 12.sp)
                Text(
                  text = if (h.winAmount > 0) "+${formatDemoCoins(h.winAmount)}" else "-${formatDemoCoins(h.betAmount)}",
                  color = if (h.isWin) CasinoColors.EmeraldWin else CasinoColors.RubyGlow,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Bold
                )
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(22.dp))
    }
  }
}

@Composable
private fun BetZoneCard(
  label: String,
  payout: String,
  accentColor: Color,
  gradient: Brush,
  selected: Boolean,
  enabled: Boolean,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = Color.Transparent,
    border = BorderStroke(
      width = if (selected) 2.4.dp else 1.1.dp,
      color = if (selected) CasinoColors.GoldBright else accentColor.copy(alpha = 0.7f)
    ),
    modifier = modifier
      .height(82.dp)
      .shadow(if (selected) 10.dp else 2.dp, RoundedCornerShape(16.dp), ambientColor = accentColor)
      .clip(RoundedCornerShape(16.dp))
      .background(gradient)
      .clickable(enabled = enabled, onClick = onClick)
      .testTag(testTag)
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
      modifier = Modifier
        .fillMaxSize()
        .padding(6.dp)
    ) {
      Text(
        text = label,
        fontFamily = CinzelDisplayFont,
        color = if (selected) CasinoColors.GoldBright else Color.White,
        fontSize = 13.5.sp,
        fontWeight = FontWeight.ExtraBold
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = payout,
        color = Color.White.copy(alpha = 0.85f),
        fontSize = 9.5.sp,
        fontWeight = FontWeight.Bold
      )
      if (selected) {
        Spacer(modifier = Modifier.height(3.dp))
        Text(
          text = "SELECTED",
          color = CasinoColors.GoldBright,
          fontSize = 8.sp,
          fontWeight = FontWeight.ExtraBold,
          letterSpacing = 0.8.sp
        )
      }
    }
  }
}
