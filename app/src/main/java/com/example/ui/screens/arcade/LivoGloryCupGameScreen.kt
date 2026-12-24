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
import kotlinx.coroutines.delay

@Composable
fun LivoGloryCupGameScreen(
  currentUser: UserEntity?,
  roomScopeId: String,
  onBack: () -> Unit
) {
  val context = LocalContext.current
  val repo = remember(context) { LivoArcadeGamesRepository.get(context) }
  val sound = remember { ArcadeSoundManager() }
  DisposableEffect(Unit) { onDispose { sound.release() } }

  val configs by repo.configs.collectAsState()
  val config = configs[ArcadeGameId.GLORY_CUP.id] ?: repo.configFor(ArcadeGameId.GLORY_CUP)
  val teams = remember(config.customItemsJson) { repo.parseGloryTeams(ArcadeGameId.GLORY_CUP) }
  val isConnected by repo.isConnected.collectAsState()
  val round by repo.observeRound(ArcadeGameId.GLORY_CUP, roomScopeId).collectAsState()
  val roundHistory by repo.observeHistory(ArcadeGameId.GLORY_CUP).collectAsState()
  val leaderboard by repo.observeLeaderboard(ArcadeGameId.GLORY_CUP).collectAsState()
  val playerHistory by repo.observePlayerHistory(ArcadeGameId.GLORY_CUP, currentUser?.id.orEmpty()).collectAsState()
  val sfxOn by sound.sfxEnabled.collectAsState()
  val musicOn by sound.musicEnabled.collectAsState()

  var isLoaded by remember { mutableStateOf(false) }
  var showHistory by remember { mutableStateOf(false) }
  var showLeaderboard by remember { mutableStateOf(false) }
  var showHelp by remember { mutableStateOf(false) }
  var selectedTeamCode by remember { mutableStateOf<String?>(null) }
  var remainingSec by remember { mutableIntStateOf(config.countdownSeconds) }

  LaunchedEffect(round.roundId) {
    selectedTeamCode = null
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
          if (selectedTeamCode == next.resultKey) sound.playWinFanfare() else sound.playRoundEnd()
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
  val myStats = leaderboard.firstOrNull { it.userId == currentUser?.id }
  val canSelect = round.phase == ArcadeRoundPhase.PREPARING
  val winningTeam = if (round.phase == ArcadeRoundPhase.RESULT) teams.firstOrNull { it.code == round.resultKey } else null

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
              Text(
                text = "Your Points: ${myStats?.totalPoints ?: 0L} • Correct: ${myStats?.correctPredictions ?: 0} • ${round.participants.size} Playing",
                color = Color(0xFFD1FAE5),
                fontSize = 11.sp
              )
              if (winningTeam != null && selectedTeamCode != null) {
                Text(
                  text = if (selectedTeamCode == winningTeam.code) "Champion Hit! +${config.baseFreePoints * 3} free pts" else "Missed this round — try again!",
                  color = if (selectedTeamCode == winningTeam.code) ArcadePalette.OnlineGreen else ArcadePalette.TextMuted,
                  fontWeight = FontWeight.Bold,
                  fontSize = 11.5.sp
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

        // International Team Selection Grid (2 columns)
        item {
          Text("INTERNATIONAL TEAMS (FREE PICK)", color = ArcadePalette.GoldBright, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
        items(teams.chunked(2)) { pair ->
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            pair.forEach { team ->
              val isSelected = selectedTeamCode == team.code
              val isWinner = winningTeam?.code == team.code
              val countPicking = round.participants.values.count { it.predictions.contains(team.code) }
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isWinner) Color(0xDD14532D) else if (isSelected) Color(0xE61F2937) else Color(0xB80A1914),
                border = BorderStroke(
                  width = if (isSelected || isWinner) 2.dp else 0.9.dp,
                  color = when {
                    isWinner -> ArcadePalette.OnlineGreen
                    isSelected -> ArcadePalette.GoldBright
                    else -> Color(team.primaryHex).copy(alpha = 0.65f)
                  }
                ),
                modifier = Modifier
                  .weight(1f)
                  .defaultMinSize(minHeight = 76.dp)
                  .clickable(enabled = canSelect) {
                    sound.playClick()
                    selectedTeamCode = team.code
                    currentUser?.let { u ->
                      repo.joinAndPredict(ArcadeGameId.GLORY_CUP, roomScopeId, u, listOf(team.code))
                    }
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
                      text = if (countPicking > 0) "$countPicking picking • 3×" else "Free Pick • 3× pts",
                      color = if (isSelected) ArcadePalette.GoldBright else Color(0xFF94A3B8),
                      fontSize = 10.sp
                    )
                  }
                }
              }
            }
            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
          }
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
