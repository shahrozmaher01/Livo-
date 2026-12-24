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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import com.example.ui.screens.arcade.BetSlipAndConfirmBar
import com.example.ui.screens.arcade.CoinChipSelectorBar
import com.example.ui.screens.arcade.GameOutcomeBanner
import com.example.ui.screens.arcade.RealWalletBalancePill
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

private enum class DragonTigerPhase {
  BETTING,
  DEALING,
  RESULT
}

@Composable
fun DragonTigerScreen(
  userId: String?,
  repository: LivoRepository? = null,
  onBackClick: () -> Unit
) {
  val scope = rememberCoroutineScope()
  val gameId = LivoCentralGameId.TIGER_DRAGON.key
  val engine = repository?.gameWalletEngine
  val effectiveUserId = userId.orEmpty()

  val wallet by remember(engine, effectiveUserId) {
    if (engine != null && effectiveUserId.isNotBlank()) engine.observeRealWallet(effectiveUserId) else flowOf(null)
  }.collectAsStateWithLifecycle(initialValue = null)
  val walletBalance = wallet?.balance ?: 0L

  val historyMap by remember(engine) {
    engine?.betHistoryByGame ?: kotlinx.coroutines.flow.MutableStateFlow(emptyMap())
  }.collectAsStateWithLifecycle()
  val dtHistory = remember(historyMap, effectiveUserId, engine) {
    engine?.getHistory(gameId, effectiveUserId)?.take(8).orEmpty()
  }

  LaunchedEffect(engine, effectiveUserId) {
    if (engine != null && effectiveUserId.isNotBlank()) {
      engine.reconcilePendingGameBets(effectiveUserId)
    }
  }

  BackHandler { onBackClick() }

  var selectedChip by remember { mutableLongStateOf(LivoGameBettingChips.AMOUNTS.first()) }
  var pendingBets by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
  var roundNumber by remember { mutableIntStateOf(1) }
  var phase by remember { mutableStateOf(DragonTigerPhase.BETTING) }
  var isSubmitting by remember { mutableStateOf(false) }
  var dragonCard by remember { mutableStateOf<PlayingCard?>(null) }
  var tigerCard by remember { mutableStateOf<PlayingCard?>(null) }
  var dragonFaceUp by remember { mutableStateOf(false) }
  var tigerFaceUp by remember { mutableStateOf(false) }
  var outcome by remember { mutableStateOf<DragonTigerBet?>(null) }
  var lastStake by remember { mutableLongStateOf(0L) }
  var payoutWon by remember { mutableLongStateOf(0L) }
  var outcomeSummary by remember { mutableStateOf<String?>(null) }
  var roadHistory by remember { mutableStateOf(listOf<DragonTigerBet>()) }
  var errorBanner by remember { mutableStateOf<String?>(null) }

  val pulseAnim = rememberInfiniteTransition(label = "dt_pulse")
  val vsGlow by pulseAnim.animateFloat(
    initialValue = 0.92f,
    targetValue = 1.08f,
    animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "vs_glow"
  )

  fun addChipTo(side: DragonTigerBet) {
    if (phase == DragonTigerPhase.DEALING || isSubmitting) return
    if (phase == DragonTigerPhase.RESULT) {
      phase = DragonTigerPhase.BETTING
      outcome = null
      outcomeSummary = null
      dragonCard = null
      tigerCard = null
      dragonFaceUp = false
      tigerFaceUp = false
    }
    errorBanner = null
    val key = side.name
    val nextTotal = pendingBets.values.sum() + selectedChip
    if (nextTotal > walletBalance) {
      errorBanner = "Insufficient balance. Available: ${LivoGameBettingChips.formatFull(walletBalance)} Coins."
      return
    }
    pendingBets = pendingBets + (key to ((pendingBets[key] ?: 0L) + selectedChip))
  }

  fun confirmBetAndDeal() {
    if (phase == DragonTigerPhase.DEALING || isSubmitting) return
    if (engine == null || effectiveUserId.isBlank()) {
      errorBanner = "Sign in to place real-coin bets."
      return
    }
    val snapshot = pendingBets.filterValues { it > 0L }
    if (snapshot.isEmpty()) {
      errorBanner = "Tap Dragon, Tie, or Tiger to add your bet chip."
      return
    }
    val totalStake = snapshot.values.sum()
    if (walletBalance < totalStake) {
      errorBanner = "Insufficient balance. Need ${LivoGameBettingChips.formatFull(totalStake)} Coins."
      return
    }
    val roundId = "DT-R$roundNumber-${System.currentTimeMillis().toString().takeLast(6)}"
    isSubmitting = true
    errorBanner = null

    scope.launch {
      val debitRes = engine.placeGameBet(
        userId = effectiveUserId,
        gameId = gameId,
        roundId = roundId,
        selections = snapshot
      )
      isSubmitting = false
      val receipt = debitRes.getOrElse { err ->
        errorBanner = err.message ?: "Unable to place bet."
        return@launch
      }

      lastStake = receipt.totalAmount
      phase = DragonTigerPhase.DEALING
      dragonFaceUp = false
      tigerFaceUp = false
      outcome = null
      payoutWon = 0L
      outcomeSummary = null

      val deck = createShuffledDeck()
      val dCard = deck[0]
      val tCard = deck[1]
      dragonCard = dCard
      tigerCard = tCard

      delay(360L)
      dragonFaceUp = true
      delay(480L)
      tigerFaceUp = true
      delay(420L)

      val result = evaluateDragonTiger(dCard, tCard)
      var totalPayout = 0L
      snapshot.forEach { (key, stake) ->
        val betSide = runCatching { DragonTigerBet.valueOf(key) }.getOrNull() ?: return@forEach
        totalPayout += calculateDragonTigerPayout(betSide, stake, result)
      }

      val isWin = totalPayout >= totalStake && totalPayout > 0L
      val summary = "${dCard.displayLabel} vs ${tCard.displayLabel} • ${result.label}"
      engine.settleGamePayout(
        userId = effectiveUserId,
        betTxId = receipt.txId,
        gameId = gameId,
        roundId = roundId,
        stakeAmount = receipt.totalAmount,
        wonAmount = totalPayout,
        isWin = isWin,
        summary = summary
      )

      outcome = result
      payoutWon = totalPayout
      outcomeSummary = summary
      roadHistory = (listOf(result) + roadHistory).take(24)
      pendingBets = emptyMap()
      roundNumber++
      phase = DragonTigerPhase.RESULT
    }
  }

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
          text = "TIGER DRAGON",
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

      // History Bead Road
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xBB140726),
        border = BorderStroke(1.dp, CasinoColors.GoldPrimary.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
          Text(
            text = "ROAD • R$roundNumber",
            color = CasinoColors.GoldBright,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
          )
          Spacer(modifier = Modifier.width(8.dp))
          if (roadHistory.isEmpty()) {
            Text(
              text = "Ace low (1) to King high (13) • Tie 8:1",
              color = CasinoColors.MutedText.copy(alpha = 0.85f),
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

      Spacer(modifier = Modifier.height(12.dp))

      // Arena Card Table
      Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xAA160829),
        border = BorderStroke(1.6.dp, CasinoColors.GoldVerticalGradient),
        shadowElevation = 14.dp,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp)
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
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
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

            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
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
            visible = phase == DragonTigerPhase.RESULT && outcomeSummary != null,
            enter = fadeIn() + scaleIn(initialScale = 0.92f)
          ) {
            val isWin = payoutWon > 0L
            GameOutcomeBanner(
              isWin = isWin,
              title = if (payoutWon >= lastStake && lastStake > 0L) "YOU WIN!" else if (payoutWon > 0L) "TIE REFUND" else "ROUND LOST",
              subtitle = outcomeSummary.orEmpty(),
              amountText = if (payoutWon > 0L) "+${LivoGameBettingChips.formatShort(payoutWon)}" else "-${LivoGameBettingChips.formatShort(lastStake)}",
              modifier = Modifier.padding(top = 12.dp).testTag("dt_result_banner")
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      // Multi-bet zones
      Text(
        text = "TAP ZONES TO STACK BETS",
        color = CasinoColors.GoldBright,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.4.sp
      )
      Spacer(modifier = Modifier.height(8.dp))
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp)
      ) {
        BetZoneCard(
          label = "DRAGON",
          payout = "1:1 PAYOUT",
          stakedAmount = pendingBets[DragonTigerBet.DRAGON.name] ?: 0L,
          accentColor = CasinoColors.CrimsonRed,
          gradient = CasinoColors.CrimsonGradient,
          enabled = phase != DragonTigerPhase.DEALING && !isSubmitting,
          testTag = "dt_bet_dragon",
          onClick = { addChipTo(DragonTigerBet.DRAGON) },
          modifier = Modifier.weight(1.1f)
        )
        BetZoneCard(
          label = "TIE",
          payout = "8:1 PAYOUT",
          stakedAmount = pendingBets[DragonTigerBet.TIE.name] ?: 0L,
          accentColor = CasinoColors.GoldPrimary,
          gradient = Brush.verticalGradient(listOf(Color(0xFF4B3005), Color(0xFF281902))),
          enabled = phase != DragonTigerPhase.DEALING && !isSubmitting,
          testTag = "dt_bet_tie",
          onClick = { addChipTo(DragonTigerBet.TIE) },
          modifier = Modifier.weight(0.9f)
        )
        BetZoneCard(
          label = "TIGER",
          payout = "1:1 PAYOUT",
          stakedAmount = pendingBets[DragonTigerBet.TIGER.name] ?: 0L,
          accentColor = CasinoColors.ElectricBlue,
          gradient = CasinoColors.SapphireGradient,
          enabled = phase != DragonTigerPhase.DEALING && !isSubmitting,
          testTag = "dt_bet_tiger",
          onClick = { addChipTo(DragonTigerBet.TIGER) },
          modifier = Modifier.weight(1.1f)
        )
      }

      Spacer(modifier = Modifier.height(12.dp))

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
            selectedChip = selectedChip,
            onSelectChip = { selectedChip = it }
          )
          BetSlipAndConfirmBar(
            bets = pendingBets,
            labelResolver = { key -> key },
            walletBalance = walletBalance,
            isConfirmed = phase == DragonTigerPhase.DEALING,
            isSubmitting = isSubmitting,
            enabled = phase != DragonTigerPhase.DEALING,
            errorText = errorBanner,
            onRemoveBet = { key -> pendingBets = pendingBets - key },
            onClearBets = { pendingBets = emptyMap(); errorBanner = null },
            onConfirmBet = { confirmBetAndDeal() }
          )
        }
      }

      if (phase == DragonTigerPhase.RESULT && pendingBets.isEmpty()) {
        Spacer(modifier = Modifier.height(8.dp))
        TextButton(
          onClick = {
            phase = DragonTigerPhase.BETTING
            dragonCard = null
            tigerCard = null
            dragonFaceUp = false
            tigerFaceUp = false
            outcome = null
            outcomeSummary = null
          },
          modifier = Modifier.testTag("dt_replay_button")
        ) {
          Icon(Icons.Default.Refresh, contentDescription = null, tint = CasinoColors.GoldBright, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Reset Table", color = CasinoColors.GoldBright, fontWeight = FontWeight.Bold)
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      if (dtHistory.isNotEmpty()) {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = Color(0xAA140724),
          border = BorderStroke(1.dp, Color(0x44F5B727)),
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp)
        ) {
          Column(modifier = Modifier.padding(12.dp)) {
            Text(
              text = "RECENT BET HISTORY",
              color = CasinoColors.GoldBright,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              letterSpacing = 1.2.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            dtHistory.forEach { h ->
              Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
              ) {
                Text(
                  text = "${h.selectionsSummary} • ${h.status}",
                  color = CasinoColors.IvoryText,
                  fontSize = 11.5.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Text(
                  text = if (h.wonAmount > 0) "+${LivoGameBettingChips.formatShort(h.wonAmount)}" else "-${LivoGameBettingChips.formatShort(h.stakeAmount)}",
                  color = if (h.status == "WIN") CasinoColors.EmeraldWin else if (h.status == "REFUNDED") CasinoColors.GoldBright else CasinoColors.RubyGlow,
                  fontSize = 11.5.sp,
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
  stakedAmount: Long,
  accentColor: Color,
  gradient: Brush,
  enabled: Boolean,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val selected = stakedAmount > 0L
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = Color.Transparent,
    border = BorderStroke(
      width = if (selected) 2.4.dp else 1.1.dp,
      color = if (selected) CasinoColors.GoldBright else accentColor.copy(alpha = 0.7f)
    ),
    modifier = modifier
      .height(86.dp)
      .shadow(if (selected) 10.dp else 2.dp, RoundedCornerShape(16.dp), ambientColor = accentColor)
      .clip(RoundedCornerShape(16.dp))
      .background(gradient)
      .clickable(enabled = enabled, onClick = onClick)
      .testTag(testTag)
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
      modifier = Modifier.fillMaxSize().padding(6.dp)
    ) {
      Text(
        text = label,
        fontFamily = CinzelDisplayFont,
        color = if (selected) CasinoColors.GoldBright else Color.White,
        fontSize = 13.sp,
        fontWeight = FontWeight.ExtraBold
      )
      Spacer(modifier = Modifier.height(3.dp))
      Text(
        text = payout,
        color = Color.White.copy(alpha = 0.85f),
        fontSize = 9.5.sp,
        fontWeight = FontWeight.Bold
      )
      if (selected) {
        Spacer(modifier = Modifier.height(4.dp))
        Surface(shape = RoundedCornerShape(999.dp), color = CasinoColors.GoldBright) {
          Text(
            text = LivoGameBettingChips.formatShort(stakedAmount),
            color = Color.Black,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
          )
        }
      }
    }
  }
}
