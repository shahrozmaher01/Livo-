package com.example.ui.screens.arcade

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import com.example.R
import com.example.data.arcade.ArcadeGameId
import com.example.data.arcade.ArcadeRoundPhase
import com.example.data.arcade.ArcadeSoundManager
import com.example.data.arcade.LivoArcadeGamesRepository
import com.example.data.arcade.LivoGameBettingChips
import com.example.data.model.UserEntity
import com.example.data.repository.LivoRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

private data class GloryCupPlacedTx(
  val txId: String,
  val stakes: Map<String, Long>,
  val roundId: String
)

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
    repository?.gameWalletEngine?.observeRealWallet(userId) ?: flowOf(null)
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

  var stage by remember { mutableStateOf(GloryCupStage.GAME) }
  var showHistory by remember { mutableStateOf(false) }
  var showLeaderboard by remember { mutableStateOf(false) }
  var showHelp by remember { mutableStateOf(false) }
  var showWinnersPopup by remember { mutableStateOf(false) }
  var selectedChip by remember { mutableLongStateOf(GLORY_CUP_CHIPS.first().amount) }
  var placedBets by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
  var placedTxList by remember { mutableStateOf<List<GloryCupPlacedTx>>(emptyList()) }
  var lastRoundSlip by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
  var settledRoundId by remember { mutableStateOf<String?>(null) }
  var isSubmittingBet by remember { mutableStateOf(false) }
  var statusBanner by remember { mutableStateOf<String?>(null) }
  var lastSettlementWon by remember { mutableLongStateOf(0L) }
  var lastSettlementStake by remember { mutableLongStateOf(0L) }
  var remainingSec by remember { mutableIntStateOf(config.countdownSeconds) }

  // Clear round stakes when a brand new round opens, preserving lastRoundSlip for Repeat
  LaunchedEffect(round.roundId) {
    if (placedBets.isNotEmpty()) {
      lastRoundSlip = placedBets
    }
    placedBets = emptyMap()
    placedTxList = emptyList()
    settledRoundId = null
    showWinnersPopup = false
    statusBanner = null
    lastSettlementWon = 0L
    lastSettlementStake = 0L
    if (stage == GloryCupStage.GAME) sound.playRoundStart()
  }

  // Live countdown ticker synced with shared room round state
  LaunchedEffect(round.roundId, round.phase, round.phaseEndsAtMs, teams, config.isEnabled, config.maintenanceMode) {
    if (!config.isEnabled || config.maintenanceMode) return@LaunchedEffect
    val options = teams.map { it.code to "${it.flagEmoji} ${it.name}" }
    while (true) {
      val remMs = round.phaseEndsAtMs - System.currentTimeMillis()
      val newSec = ((remMs + 999L) / 1000L).toInt().coerceAtLeast(0)
      if (newSec != remainingSec && round.phase == ArcadeRoundPhase.PREPARING && newSec in 1..5 && stage == GloryCupStage.GAME) {
        sound.playCountdownTick()
      }
      remainingSec = newSec
      if (remMs <= 0L) {
        val next = repo.tickOrAdvanceRound(ArcadeGameId.GLORY_CUP, roomScopeId, currentUser, options)
        if (next.phase == ArcadeRoundPhase.RESULT && stage == GloryCupStage.GAME) {
          if (placedBets.containsKey(next.resultKey)) sound.playWinFanfare() else sound.playRoundEnd()
        }
        break
      }
      delay(250L)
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

  // Exact requested 3-stage flow: 1st black trophy -> 2nd Glory Cup loading -> 3rd live game
  when (stage) {
    GloryCupStage.TROPHY_INTRO -> {
      GloryCupStageOneTrophySplash { stage = GloryCupStage.LOADING }
      return
    }
    GloryCupStage.LOADING -> {
      GloryCupStageTwoLoading { stage = GloryCupStage.GAME }
      return
    }
    GloryCupStage.GAME -> Unit
  }

  val winningTeam = if (round.phase == ArcadeRoundPhase.RESULT) {
    teams.firstOrNull { it.code == round.resultKey }
  } else null

  // Real wallet payout settlement once per completed round
  LaunchedEffect(round.phase, round.roundId, winningTeam?.code) {
    if (round.phase == ArcadeRoundPhase.RESULT && winningTeam != null && settledRoundId != round.roundId) {
      settledRoundId = round.roundId
      var totalStake = 0L
      var totalWon = 0L
      if (placedTxList.isNotEmpty() && repository != null && userId.isNotBlank()) {
        val txs = placedTxList.filter { it.roundId == round.roundId }
        txs.forEach { tx ->
          val stake = tx.stakes.values.sum()
          val won = (tx.stakes[winningTeam.code] ?: 0L) * gloryCupMultiplier(winningTeam.code)
          totalStake += stake
          totalWon += won
          repository.gameWalletEngine.settleGamePayout(
            userId = userId,
            betTxId = tx.txId,
            gameId = ArcadeGameId.GLORY_CUP.id,
            roundId = round.roundId,
            stakeAmount = stake,
            wonAmount = won,
            isWin = won > 0L,
            summary = "Champion: ${winningTeam.name} (X${gloryCupMultiplier(winningTeam.code)})"
          )
        }
      }
      lastSettlementStake = totalStake
      lastSettlementWon = totalWon
      showWinnersPopup = true
    }
  }

  // Auto-dismiss transient toast banner
  LaunchedEffect(statusBanner) {
    if (statusBanner != null) {
      delay(2200L)
      statusBanner = null
    }
  }

  val canBet = round.phase == ArcadeRoundPhase.PREPARING && !isSubmittingBet
  val repeatTotal = lastRoundSlip.values.sum()
  val liveJackpot = remember(round.participants.size, roundHistory.size, placedBets) {
    171_219L + (round.participants.size * 2_450L) + (roundHistory.size * 1_125L) + placedBets.values.sum()
  }

  val pulseInf = rememberInfiniteTransition(label = "glory_spot_glow")
  val spotAlpha by pulseInf.animateFloat(
    initialValue = 0.08f,
    targetValue = 0.24f,
    animationSpec = infiniteRepeatable(tween(950, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "glory_spot_alpha"
  )

  fun submitStakeSlip(slip: Map<String, Long>) {
    if (!canBet || slip.isEmpty()) return
    if (repository == null || currentUser == null) {
      statusBanner = "Sign in to place real coin bets."
      return
    }
    val needed = slip.values.sum()
    if (walletBalance < needed) {
      statusBanner = "Insufficient coins (${LivoGameBettingChips.formatFull(walletBalance)} available)."
      return
    }
    isSubmittingBet = true
    val rId = round.roundId
    scope.launch {
      val result = repository.gameWalletEngine.placeGameBet(
        userId = currentUser.id,
        gameId = ArcadeGameId.GLORY_CUP.id,
        roundId = rId,
        selections = slip
      )
      isSubmittingBet = false
      result.onSuccess { receipt ->
        sound.playClick()
        val merged = placedBets.toMutableMap()
        slip.forEach { (code, amt) -> merged[code] = (merged[code] ?: 0L) + amt }
        placedBets = merged
        lastRoundSlip = merged
        placedTxList = placedTxList + GloryCupPlacedTx(receipt.txId, slip, rId)
        repo.joinAndPredict(ArcadeGameId.GLORY_CUP, roomScopeId, currentUser, merged.keys.toList())
      }.onFailure { err ->
        statusBanner = err.message ?: "Unable to place bet."
      }
    }
  }

  // Exact STAGE 3 Layout matching Screenshot 3
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          0.0f to Color(0xFF030F1B),
          0.14f to Color(0xFF062033),
          0.38f to Color(0xFF1F6136),
          0.62f to Color(0xFF114424),
          1.0f to Color(0xFF051C0E)
        )
      )
      .testTag("livo_glory_cup_screen")
  ) {
    // Seamless stadium arena + floodlights + golden trophy backdrop
    Image(
      painter = painterResource(id = R.drawable.glory_cup_stadium_hero),
      contentDescription = null,
      contentScale = ContentScale.FillWidth,
      alignment = Alignment.TopCenter,
      modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(720f / 260f)
        .align(Alignment.TopCenter)
        .padding(top = 66.dp)
    )

    // Subtle animated spotlight aura behind trophy when match runs or finishes
    if (round.phase == ArcadeRoundPhase.SPINNING || round.phase == ArcadeRoundPhase.RESULT) {
      Box(
        modifier = Modifier
          .align(Alignment.TopCenter)
          .padding(top = 120.dp)
          .fillMaxWidth(0.55f)
          .height(140.dp)
          .alpha(spotAlpha)
          .background(
            Brush.radialGradient(
              listOf(Color(0xFFFFD84D), Color.Transparent)
            )
          )
      )
    }

    Column(
      modifier = Modifier
        .fillMaxSize()
        .navigationBarsPadding()
    ) {
      // Top HUD: Back, Wi-Fi, COUNT DOWN clock, Mute, Trophy, Help, History
      GloryCupTopHudBar(
        remainingSec = remainingSec,
        isConnected = isConnected,
        soundEnabled = (sfxOn || musicOn) && config.soundEnabled,
        onBack = onBack,
        onToggleSound = {
          sound.toggleSfx()
          sound.toggleMusic()
        },
        onShowLeaderboard = if (config.leaderboardEnabled) ({ showLeaderboard = true }) else null,
        onShowHelp = { showHelp = true },
        onShowHistory = { showHistory = true }
      )

      // Open stadium stage framing the illuminated golden football trophy
      Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f)
      ) {
        // Result celebration / error overlay pill positioned cleanly above jackpot without hiding trophy
        androidx.compose.animation.AnimatedVisibility(
          visible = winningTeam != null || statusBanner != null,
          enter = fadeIn(),
          exit = fadeOut(),
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(start = 24.dp, end = 24.dp, bottom = 8.dp)
        ) {
          val bannerText = when {
            statusBanner != null -> statusBanner.orEmpty()
            winningTeam != null && lastSettlementWon > 0L ->
              "WINNER ${winningTeam.flagEmoji} ${winningTeam.name} • +${LivoGameBettingChips.formatFull(lastSettlementWon)}"
            winningTeam != null && lastSettlementStake > 0L ->
              "WINNER ${winningTeam.flagEmoji} ${winningTeam.name} • Try again"
            winningTeam != null ->
              "WINNER: ${winningTeam.flagEmoji} ${winningTeam.name} (X${gloryCupMultiplier(winningTeam.code)})"
            else -> ""
          }
          if (bannerText.isNotEmpty()) {
            Surface(
              shape = RoundedCornerShape(18.dp),
              color = if (lastSettlementWon > 0L && statusBanner == null) Color(0xE614532D) else Color(0xE60B2118),
              border = BorderStroke(1.2.dp, Color(0xFFFFE175))
            ) {
              Text(
                text = bannerText,
                color = Color(0xFFFFF4B8),
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
              )
            }
          }
        }
      }

      // J·A·C·K·P·O·T odometer + players button
      GloryCupJackpotRow(
        jackpotValue = liveJackpot,
        playerCount = round.participants.size,
        onPlayersClick = {
          if (config.leaderboardEnabled) showLeaderboard = true else showHistory = true
        }
      )

      Spacer(modifier = Modifier.height(10.dp))

      // 2×4 Country Flag Betting Grid (ES/BR/PT/TR & FR/AR/DE/SA with X4/X6/X12/X40)
      GloryCupTeamGrid(
        teams = teams,
        placedBets = placedBets,
        winningTeamCode = winningTeam?.code,
        enabled = canBet,
        onTapTeam = { team -> submitStakeSlip(mapOf(team.code to selectedChip)) }
      )

      Spacer(modifier = Modifier.height(14.dp))

      // Record ribbon + circular winning flag strip
      GloryCupRecordStrip(
        history = roundHistory,
        teams = teams,
        onClickRecord = { showHistory = true }
      )

      Spacer(modifier = Modifier.height(8.dp))

      // Bottom Dock: Avatar + Balance, 4 Soccer Chips (200/1K/10K/500K), Repeat pill
      GloryCupBottomDock(
        photoUrl = currentUser?.avatarUrl,
        walletBalance = walletBalance,
        selectedChip = selectedChip,
        repeatAmount = repeatTotal,
        canRepeat = canBet && repeatTotal > 0L,
        onSelectChip = { chip ->
          sound.playClick()
          selectedChip = chip
        },
        onRepeat = { submitStakeSlip(lastRoundSlip) },
        onOpenBalance = { showHistory = true }
      )

      Spacer(modifier = Modifier.height(6.dp))

      // Live Round ID footer
      Row(
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 8.dp)
      ) {
        Text(
          text = "Round ID:${round.roundId}",
          color = Color(0xFFD1FAE5).copy(alpha = 0.85f),
          fontSize = 11.sp,
          fontWeight = FontWeight.Medium
        )
      }
    }

    val cupWinners = remember(round.roundId, leaderboard, currentUser, lastSettlementStake, lastSettlementWon) {
      buildList {
        if (lastSettlementWon > 0L && currentUser != null) {
          add(GameRoundWinnerEntry(1, currentUser.id, currentUser.nickname, currentUser.avatarUrl, lastSettlementStake, lastSettlementWon))
        }
        leaderboard.filter { it.userId != currentUser?.id || lastSettlementWon <= 0L }.take(3).forEach { lb ->
          if (size < 3 && lb.totalPoints > 0L) {
            add(GameRoundWinnerEntry(size + 1, lb.userId, lb.nickname, lb.avatarUrl, (lb.totalPoints / 2L).coerceAtLeast(selectedChip), lb.totalPoints))
          }
        }
      }.sortedByDescending { it.winAmount }.take(3).mapIndexed { idx, e -> e.copy(rank = idx + 1) }
    }
    GameWinnersOverlay(
      visible = showWinnersPopup && round.phase == ArcadeRoundPhase.RESULT,
      winners = cupWinners,
      currentUser = currentUser,
      myBetAmount = lastSettlementStake,
      myWinAmount = lastSettlementWon,
      onDismiss = { showWinnersPopup = false }
    )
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
        "Select a soccer chip (50K, 100K, 500K, 1M, or 5M) and tap any country flag before the COUNT DOWN ends.",
        "Payout multipliers: Spain & France X4, Brazil & Argentina X6, Portugal & Germany X12, Turkey & Saudi Arabia X40.",
        "Tap Repeat to quickly place your previous round's selections again.",
        "All players inside the same Voice Room share the live Round ID, countdown, jackpot pool, and winning flag.",
        "Winnings are automatically settled into your real MILO coin wallet."
      )
    ) { showHelp = false }
  }
}
