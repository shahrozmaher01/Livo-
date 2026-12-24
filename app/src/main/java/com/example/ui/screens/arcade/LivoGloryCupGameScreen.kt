package com.example.ui.screens.arcade

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.arcade.*
import com.example.data.model.UserEntity
import com.example.data.repository.LivoRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun LivoGloryCupGameScreen(
  currentUser: UserEntity?,
  roomScopeId: String,
  repository: LivoRepository? = null,
  onBack: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val repo = remember(context) { LivoArcadeGamesRepository.get(context) }
  val sound = remember { ArcadeSoundManager() }
  DisposableEffect(Unit) { onDispose { sound.release() } }

  val userId = currentUser?.id.orEmpty()
  val realWallet by remember(repository, userId) {
    repository?.gameWalletEngine?.observeRealWallet(userId) ?: kotlinx.coroutines.flow.flowOf(null)
  }.collectAsState(initial = null)
  val walletBalance = realWallet?.balance ?: 0L

  val configs by repo.configs.collectAsState()
  val config = configs[ArcadeGameId.GLORY_CUP.id] ?: repo.configFor(ArcadeGameId.GLORY_CUP)
  val teams = remember(config.customItemsJson) { repo.parseGloryTeams(ArcadeGameId.GLORY_CUP) }
  val isConnected by repo.isConnected.collectAsState()
  val round by repo.observeRound(ArcadeGameId.GLORY_CUP, roomScopeId).collectAsState()
  val roundHistory by repo.observeHistory(ArcadeGameId.GLORY_CUP).collectAsState()
  val leaderboard by repo.observeLeaderboard(ArcadeGameId.GLORY_CUP).collectAsState()
  val playerHistory by repo.observePlayerHistory(ArcadeGameId.GLORY_CUP, userId).collectAsState()
  val sfxOn by sound.sfxEnabled.collectAsState()
  val musicOn by sound.musicEnabled.collectAsState()

  var isLoaded by remember { mutableStateOf(false) }
  var showHistory by remember { mutableStateOf(false) }
  var showLeaderboard by remember { mutableStateOf(false) }
  var showHelp by remember { mutableStateOf(false) }
  var selectedChip by remember { mutableLongStateOf(LivoGameBettingChips.AMOUNTS.first()) }
  var pendingBets by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
  var confirmedBetTxId by remember { mutableStateOf<String?>(null) }
  var confirmedRoundId by remember { mutableStateOf<String?>(null) }
  var settledRoundId by remember { mutableStateOf<String?>(null) }
  var isSubmittingBet by remember { mutableStateOf(false) }
  var betError by remember { mutableStateOf<String?>(null) }
  var lastSettlementWon by remember { mutableLongStateOf(0L) }
  var lastSettlementStake by remember { mutableLongStateOf(0L) }
  var remainingSec by remember { mutableIntStateOf(config.countdownSeconds) }

  LaunchedEffect(round.roundId) {
    if (confirmedRoundId != round.roundId) {
      pendingBets = emptyMap()
      confirmedBetTxId = null
      confirmedRoundId = null
      settledRoundId = null
      betError = null
      lastSettlementWon = 0L
      lastSettlementStake = 0L
    }
    if (isLoaded) sound.playRoundStart()
  }

  LaunchedEffect(round.roundId, round.phase, round.phaseEndsAtMs, teams, config.isEnabled, config.maintenanceMode) {
    if (!config.isEnabled || config.maintenanceMode) return@LaunchedEffect
    val options = teams.map { it.code to "${it.flagEmoji} ${it.name}" }
    while (true) {
      val remMs = round.phaseEndsAtMs - System.currentTimeMillis()
      val newSec = ((remMs + 999L) / 1000L).toInt().coerceAtLeast(0)
      if (newSec != remainingSec && round.phase == ArcadeRoundPhase.PREPARING && newSec in 1..5 && isLoaded) {
        sound.playCountdownTick()
      }
      remainingSec = newSec
      if (remMs <= 0L) {
        val next = repo.tickOrAdvanceRound(ArcadeGameId.GLORY_CUP, roomScopeId, currentUser, options)
        if (next.phase == ArcadeRoundPhase.RESULT && isLoaded) {
          if (pendingBets.containsKey(next.resultKey)) sound.playWinFanfare() else sound.playRoundEnd()
        }
        break
      }
      delay(250)
    }
  }

  if (!config.isEnabled || config.maintenanceMode) {
    ArcadeMaintenanceView(
      displayName = config.displayName,
      message = if (config.maintenanceMode) "Glory Football Cup is under maintenance." else "This game is currently disabled by Official Panel.",
      onBack = onBack
    )
    return
  }

  if (!isLoaded) {
    ArcadeLoadingScreen(ArcadeGameId.GLORY_CUP, config.displayName) { isLoaded = true }
    return
  }

  val pulseInf = rememberInfiniteTransition(label = "trophy_pulse")
  val trophyScale by pulseInf.animateFloat(
    initialValue = 0.96f,
    targetValue = 1.05f,
    animationSpec = infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "trophy_scale"
  )
  val isBetLocked = confirmedBetTxId != null && confirmedRoundId == round.roundId
  val myStats = leaderboard.firstOrNull { it.userId == currentUser?.id }
  val canSelect = round.phase == ArcadeRoundPhase.PREPARING && !isBetLocked && !isSubmittingBet
  val winningTeam = if (round.phase == ArcadeRoundPhase.RESULT) teams.firstOrNull { it.code == round.resultKey } else null

  LaunchedEffect(round.phase, round.roundId, winningTeam?.code, confirmedBetTxId) {
    val txId = confirmedBetTxId
    if (round.phase == ArcadeRoundPhase.RESULT && winningTeam != null && txId != null &&
      confirmedRoundId == round.roundId && settledRoundId != round.roundId && repository != null && userId.isNotBlank()
    ) {
      settledRoundId = round.roundId
      val stake = pendingBets.values.sum()
      val won = (pendingBets[winningTeam.code] ?: 0L) * 3L
      lastSettlementStake = stake
      lastSettlementWon = won
      repository.gameWalletEngine.settleGamePayout(
        userId = userId,
        betTxId = txId,
        gameId = ArcadeGameId.GLORY_CUP.id,
        roundId = round.roundId,
        stakeAmount = stake,
        wonAmount = won,
        isWin = won > 0L,
        summary = "Champion: ${winningTeam.name}"
      )
    }
  }

  Box(modifier = Modifier.fillMaxSize().testTag("livo_glory_cup_screen")) {
    Image(
      painter = painterResource(id = arcadeDrawableRes(ArcadeGameId.GLORY_CUP)),
      contentDescription = null,
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize()
    )
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            listOf(Color(0xD9051A10), Color(0xCC062417), Color(0xF504100B))
          )
        )
    )

    Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
      ArcadeTopBar(
        title = config.displayName,
        roundId = round.roundId,
        isConnected = isConnected,
        sfxEnabled = sfxOn && config.soundEnabled,
        musicEnabled = musicOn && config.musicEnabled,
        onBack = onBack,
        onToggleSfx = { sound.toggleSfx() },
        onToggleMusic = { sound.toggleMusic() },
        onShowHistory = { showHistory = true },
        onShowLeaderboard = if (config.leaderboardEnabled) ({ showLeaderboard = true }) else null,
        onShowHelp = { showHelp = true }
      )

      LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
      ) {
        // Golden Trophy Status Hero
        item {
          Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xB3092D1D),
            border = BorderStroke(1.2.dp, ArcadePalette.Gold.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(4.dp),
              modifier = Modifier.padding(14.dp)
            ) {
              Text(
                text = if (winningTeam != null) winningTeam.flagEmoji else "🏆",
                fontSize = 46.sp,
                modifier = Modifier.scale(if (round.phase == ArcadeRoundPhase.SPINNING) trophyScale else 1f)
              )
              Text(
                text = when (round.phase) {
                  ArcadeRoundPhase.PREPARING -> "CHOOSE YOUR CHAMPION • ${remainingSec}s"
                  ArcadeRoundPhase.LOCKED -> "PREDICTIONS LOCKED"
                  ArcadeRoundPhase.SPINNING -> "MATCH IN PROGRESS..."
                  ArcadeRoundPhase.RESULT -> "WINNER: ${winningTeam?.flagEmoji.orEmpty()} ${winningTeam?.name ?: round.resultLabel}"
                  ArcadeRoundPhase.WAITING -> "WAITING FOR KICKOFF"
                },
                color = ArcadePalette.GoldBright,
                fontWeight = FontWeight.Black,
                fontSize = 14.sp,
                textAlign = TextAlign.Center
              )
              RealWalletBalancePill(balance = walletBalance)
              if (winningTeam != null) {
                val isWin = lastSettlementWon > 0L
                GameOutcomeBanner(
                  isWin = isWin,
                  title = if (isBetLocked) {
                    if (isWin) "CHAMPION HIT! ${winningTeam.flagEmoji} ${winningTeam.name}" else "RESULT: ${winningTeam.flagEmoji} ${winningTeam.name}"
                  } else "WINNER: ${winningTeam.flagEmoji} ${winningTeam.name}",
                  subtitle = if (isBetLocked) "Stake: ${LivoGameBettingChips.formatFull(lastSettlementStake)} • Wallet updated" else "Tap teams with chips & press BET",
                  amountText = when {
                    isBetLocked && isWin -> "+${LivoGameBettingChips.formatShort(lastSettlementWon)}"
                    isBetLocked -> "-${LivoGameBettingChips.formatShort(lastSettlementStake)}"
                    else -> "3×"
                  }
                )
              }
            }
          }
        }

        // Previous Winning Flags
        if (roundHistory.isNotEmpty()) {
          item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(roundHistory.take(12), key = { it.roundId }) { h ->
                val tm = teams.firstOrNull { it.code == h.resultKey }
                Surface(
                  shape = CircleShape,
                  color = Color(0xCC0D3B26),
                  border = BorderStroke(0.7.dp, ArcadePalette.Gold.copy(alpha = 0.55f))
                ) {
                  Text(
                    text = tm?.flagEmoji ?: h.resultLabel.take(2),
                    fontSize = 16.sp,
                    modifier = Modifier.padding(6.dp)
                  )
                }
              }
            }
          }
        }

        if (round.participants.isNotEmpty()) {
          item { ArcadeParticipantsStrip(round.participants.values.toList()) }
        }

        // Coin Chips & Team Multi-Bet Grid
        item {
          CoinChipSelectorBar(
            selectedChip = selectedChip,
            onSelectChip = { sound.playClick(); selectedChip = it; betError = null }
          )
        }
        item {
          Text("INTERNATIONAL TEAMS (3× PAYOUT)", color = ArcadePalette.GoldBright, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
        items(teams.chunked(2)) { pair ->
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            pair.forEach { team ->
              val stakeAmt = pendingBets[team.code] ?: 0L
              val isWinner = winningTeam?.code == team.code
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isWinner) Color(0xDD14532D) else if (stakeAmt > 0L) Color(0xE61F2937) else Color(0xB80A1914),
                border = BorderStroke(
                  width = if (stakeAmt > 0L || isWinner) 2.dp else 0.9.dp,
                  color = when {
                    isWinner -> ArcadePalette.OnlineGreen
                    stakeAmt > 0L -> ArcadePalette.GoldBright
                    else -> Color(team.primaryHex).copy(alpha = 0.65f)
                  }
                ),
                modifier = Modifier
                  .weight(1f)
                  .defaultMinSize(minHeight = 76.dp)
                  .clickable(enabled = canSelect) {
                    betError = null
                    val proposedTotal = pendingBets.values.sum() + selectedChip
                    if (repository != null && walletBalance < proposedTotal) {
                      betError = "Insufficient balance (${LivoGameBettingChips.formatFull(walletBalance)} coins)."
                      return@clickable
                    }
                    sound.playClick()
                    pendingBets = pendingBets + (team.code to (stakeAmt + selectedChip))
                  }
                  .testTag("glory_team_${team.code}")
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  modifier = Modifier.padding(12.dp)
                ) {
                  Text(team.flagEmoji, fontSize = 28.sp)
                  Column(modifier = Modifier.weight(1f)) {
                    Text(team.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                    Text(
                      text = if (stakeAmt > 0L) "Bet: ${LivoGameBettingChips.formatShort(stakeAmt)} • 3×" else "Win 3× Coins",
                      color = if (stakeAmt > 0L) ArcadePalette.OnlineGreen else Color(0xFF94A3B8),
                      fontSize = 10.sp,
                      fontWeight = if (stakeAmt > 0L) FontWeight.Bold else FontWeight.Normal
                    )
                  }
                }
              }
            }
            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
          }
        }
        item {
          BetSlipAndConfirmBar(
            bets = pendingBets,
            labelResolver = { code -> teams.firstOrNull { it.code == code }?.name ?: code },
            walletBalance = walletBalance,
            isConfirmed = isBetLocked,
            isSubmitting = isSubmittingBet,
            enabled = round.phase == ArcadeRoundPhase.PREPARING,
            errorText = betError,
            onRemoveBet = { pendingBets = pendingBets - it },
            onClearBets = { pendingBets = emptyMap(); betError = null },
            onConfirmBet = {
              if (!canSelect || pendingBets.isEmpty() || repository == null || currentUser == null) {
                if (repository == null || currentUser == null) betError = "Sign in to bet with real wallet."
                return@BetSlipAndConfirmBar
              }
              isSubmittingBet = true
              betError = null
              val rId = round.roundId
              val slip = pendingBets.toMap()
              scope.launch {
                val res = repository.gameWalletEngine.placeGameBet(currentUser.id, ArcadeGameId.GLORY_CUP.id, rId, slip)
                isSubmittingBet = false
                res.onSuccess { receipt ->
                  confirmedBetTxId = receipt.txId
                  confirmedRoundId = rId
                  lastSettlementStake = receipt.totalAmount
                  repo.joinAndPredict(ArcadeGameId.GLORY_CUP, roomScopeId, currentUser, slip.keys.toList())
                  sound.playMilestone()
                }.onFailure { err ->
                  betError = err.message ?: "Unable to place bet."
                }
              }
            }
          )
        }
      }
    }
  }

  if (showHistory) {
    ArcadeHistoryDialog(config.displayName, roundHistory, playerHistory) { showHistory = false }
  }
  if (showLeaderboard) {
    ArcadeLeaderboardDialog(config.displayName, leaderboard, topLimit = 5) { showLeaderboard = false }
  }
  if (showHelp) {
    ArcadeHelpDialog(
      title = config.displayName,
      rules = listOf(
        "Pick which country you predict will win the current Glory Cup round before the timer locks.",
        "You can switch your selected country any time during the countdown.",
        "Correct predictions earn 3× base free-play points and climb the Top 5 leaderboards.",
        "All members inside the same Voice Room share the identical Round ID, countdown, and winning flag.",
        "Free arcade points only — zero betting, coin staking, or cash prizes."
      )
    ) { showHelp = false }
  }
}
