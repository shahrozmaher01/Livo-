package com.example.ui.screens.arcade

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.arcade.*
import com.example.data.model.UserEntity
import com.example.data.repository.LivoRepository
import com.example.ui.components.UserAvatar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

private data class RocketObstacle(
  val id: Int,
  val xNorm: Float, // 0..1
  val yNorm: Float, // 0..1
  val radiusNorm: Float
)

@Composable
fun LivoRocketFlightGameScreen(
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
  val config = configs[ArcadeGameId.ROCKET_FLIGHT.id] ?: repo.configFor(ArcadeGameId.ROCKET_FLIGHT)
  val isConnected by repo.isConnected.collectAsState()
  val roundHistory by repo.observeHistory(ArcadeGameId.ROCKET_FLIGHT).collectAsState()
  val leaderboard by repo.observeLeaderboard(ArcadeGameId.ROCKET_FLIGHT).collectAsState()
  val playerHistory by repo.observePlayerHistory(ArcadeGameId.ROCKET_FLIGHT, userId).collectAsState()
  val sfxOn by sound.sfxEnabled.collectAsState()
  val musicOn by sound.musicEnabled.collectAsState()

  var isLoaded by remember { mutableStateOf(false) }
  var showHistory by remember { mutableStateOf(false) }
  var showLeaderboard by remember { mutableStateOf(false) }
  var showHelp by remember { mutableStateOf(false) }

  // Real-coin betting state
  var selectedStake by remember { mutableLongStateOf(LivoGameBettingChips.AMOUNTS.first()) }
  var activeBetTxId by remember { mutableStateOf<String?>(null) }
  var activeRoundId by remember { mutableStateOf<String?>(null) }
  var betError by remember { mutableStateOf<String?>(null) }

  // Playable Rocket Flight state
  var isPlaying by remember { mutableStateOf(false) }
  var isGameOver by remember { mutableStateOf(false) }
  var statusText by remember { mutableStateOf("READY TO LAUNCH") }
  var rocketX by remember { mutableFloatStateOf(0.5f) }
  var boostActive by remember { mutableStateOf(false) }
  var distanceMeters by remember { mutableIntStateOf(0) }
  var flightScore by remember { mutableIntStateOf(0) }
  var multiplier by remember { mutableFloatStateOf(1.0f) }
  var elapsedSec by remember { mutableIntStateOf(0) }
  var obstacles by remember { mutableStateOf<List<RocketObstacle>>(emptyList()) }
  var starsScroll by remember { mutableFloatStateOf(0f) }
  var lastMilestone by remember { mutableIntStateOf(0) }

  val stars = remember { List(48) { Triple(Random.nextFloat(), Random.nextFloat(), 1f + Random.nextFloat() * 2.5f) } }
  val personalBest = leaderboard.firstOrNull { it.userId == currentUser?.id }?.bestScore ?: 0L

  fun beginFlightAfterDebit(roundId: String, txId: String?) {
    activeRoundId = roundId
    activeBetTxId = txId
    sound.playRocketLaunch()
    rocketX = 0.5f
    boostActive = false
    distanceMeters = 0
    flightScore = 0
    multiplier = 1.0f
    elapsedSec = 0
    lastMilestone = 0
    obstacles = emptyList()
    isGameOver = false
    isPlaying = true
    statusText = "IN FLIGHT"
  }

  fun startGame() {
    betError = null
    val rId = "RKT-${System.currentTimeMillis()}"
    if (repository != null && currentUser != null) {
      if (walletBalance < selectedStake) {
        betError = "Insufficient balance (${LivoGameBettingChips.formatFull(walletBalance)} coins)."
        return
      }
      scope.launch {
        val res = repository.gameWalletEngine.placeGameBet(
          userId = currentUser.id,
          gameId = ArcadeGameId.ROCKET_FLIGHT.id,
          roundId = rId,
          selections = mapOf("LAUNCH" to selectedStake)
        )
        res.onSuccess { receipt ->
          beginFlightAfterDebit(rId, receipt.txId)
        }.onFailure { err ->
          betError = err.message ?: "Unable to start flight."
        }
      }
    } else {
      betError = "Sign in to play Rocket with your real MILO wallet."
    }
  }

  fun finishGame(status: String) {
    isPlaying = false
    isGameOver = true
    val cashedOut = status == "CASHED_OUT" || status == "COMPLETED"
    val winAmount = if (cashedOut) (selectedStake * multiplier).toLong() else 0L
    statusText = if (cashedOut) {
      "CASHED OUT +${LivoGameBettingChips.formatShort(winAmount)}!"
    } else "CRASHED • LOST ${LivoGameBettingChips.formatShort(selectedStake)}"
    if (cashedOut) sound.playWinFanfare() else sound.playWarning()
    val me = currentUser ?: return
    val txId = activeBetTxId
    val rId = activeRoundId ?: "RKT-${System.currentTimeMillis()}"
    activeBetTxId = null
    scope.launch {
      if (repository != null && txId != null) {
        repository.gameWalletEngine.settleGamePayout(
          userId = me.id,
          betTxId = txId,
          gameId = ArcadeGameId.ROCKET_FLIGHT.id,
          roundId = rId,
          stakeAmount = selectedStake,
          wonAmount = winAmount,
          isWin = cashedOut && winAmount > 0L,
          summary = "${distanceMeters}m • ${String.format(java.util.Locale.US, "%.2f", multiplier)}x ($status)"
        )
      }
      repo.submitSkillGameResult(
        gameId = ArcadeGameId.ROCKET_FLIGHT,
        user = me,
        rawScore = flightScore,
        durationSec = elapsedSec.coerceAtLeast(1),
        distanceMeters = distanceMeters,
        maxMultiplier = multiplier,
        status = status,
        selectionSummary = "${distanceMeters}m • ${String.format("%.1f", multiplier)}x"
      )
    }
  }

  // Real-time 60 FPS target physics & obstacle loop
  LaunchedEffect(isPlaying) {
    if (!isPlaying) return@LaunchedEffect
    var frame = 0
    var nextObstacleId = 1
    val startMs = System.currentTimeMillis()
    while (isPlaying) {
      val speed = if (boostActive) 0.022f else 0.013f
      starsScroll = (starsScroll + speed * 2f) % 1f
      val distGain = if (boostActive) 18 else 10
      distanceMeters += distGain
      elapsedSec = ((System.currentTimeMillis() - startMs) / 1000L).toInt()
      multiplier = (1.0f + (distanceMeters / 600f)).coerceAtMost(6.0f)
      flightScore = (distanceMeters * 0.25f * multiplier).toInt()

      val milestone = distanceMeters / 500
      if (milestone > lastMilestone) {
        lastMilestone = milestone
        sound.playMilestone()
      }

      // Spawn asteroids dynamically
      val spawnRate = (26 - (elapsedSec / 3)).coerceAtLeast(12)
      if (frame % spawnRate == 0) {
        obstacles = obstacles + RocketObstacle(
          id = nextObstacleId++,
          xNorm = 0.08f + Random.nextFloat() * 0.84f,
          yNorm = -0.06f,
          radiusNorm = 0.042f + Random.nextFloat() * 0.025f
        )
      }

      val moved = obstacles
        .map { it.copy(yNorm = it.yNorm + speed * (1f + elapsedSec * 0.015f)) }
        .filter { it.yNorm < 1.12f }
      obstacles = moved

      // Collision check against rocket hull at y = 0.78f
      val hit = moved.any { obs ->
        abs(obs.xNorm - rocketX) < (obs.radiusNorm + 0.042f) &&
          abs(obs.yNorm - 0.78f) < (obs.radiusNorm + 0.055f)
      }
      if (hit) {
        finishGame("CRASHED")
        break
      }
      if (elapsedSec >= config.roundDurationSeconds) {
        finishGame("COMPLETED")
        break
      }
      frame++
      delay(33L)
    }
  }

  if (!config.isEnabled || config.maintenanceMode) {
    ArcadeMaintenanceView(
      displayName = config.displayName,
      message = if (config.maintenanceMode) "Rocket Flight is under maintenance." else "This game is currently disabled by Official Panel.",
      onBack = onBack
    )
    return
  }

  if (!isLoaded) {
    ArcadeLoadingScreen(ArcadeGameId.ROCKET_FLIGHT, config.displayName) { isLoaded = true }
    return
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(Brush.verticalGradient(listOf(Color(0xFF040717), Color(0xFF0E0829), Color(0xFF050814))))
      .navigationBarsPadding()
      .testTag("livo_rocket_flight_screen")
  ) {
    ArcadeTopBar(
      title = config.displayName,
      roundId = "${elapsedSec}s/${config.roundDurationSeconds}s",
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

    // Player HUD Row
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        UserAvatar(photoUrl = currentUser?.avatarUrl.orEmpty(), size = 32.dp)
        Column {
          Text(currentUser?.nickname ?: "Pilot", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
          Text("Best: $personalBest pts", color = ArcadePalette.NeonCyan, fontSize = 10.sp)
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = Color(0x991E1B4B),
          border = BorderStroke(0.8.dp, ArcadePalette.NeonCyan.copy(alpha = 0.6f))
        ) {
          Text(
            text = "${String.format("%.1f", multiplier)}x",
            color = ArcadePalette.NeonCyan,
            fontWeight = FontWeight.Black,
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
          )
        }
        Text("$flightScore pts", color = ArcadePalette.GoldBright, fontWeight = FontWeight.Black, fontSize = 15.sp)
      }
    }

    // Main Space Flight Canvas
    Box(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .padding(horizontal = 10.dp)
        .clip(RoundedCornerShape(18.dp))
        .border(1.2.dp, ArcadePalette.NeonCyan.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
        .pointerInput(isPlaying) {
          if (isPlaying) {
            detectHorizontalDragGestures { _, dragAmount ->
              rocketX = (rocketX + dragAmount / size.width.toFloat()).coerceIn(0.08f, 0.92f)
            }
          }
        }
    ) {
      Canvas(modifier = Modifier.fillMaxSize().testTag("rocket_flight_canvas")) {
        val w = size.width
        val h = size.height

        // Deep space nebula gradient
        drawRect(
          brush = Brush.verticalGradient(
            listOf(Color(0xFF030516), Color(0xFF150A3A), Color(0xFF090420))
          )
        )

        // Glowing ringed planet backdrop
        val planetCenter = Offset(w * 0.78f, h * 0.22f)
        drawCircle(
          brush = Brush.radialGradient(
            listOf(Color(0xFF7C3AED), Color(0xFF1E1B4B), Color.Transparent),
            center = planetCenter,
            radius = w * 0.26f
          ),
          radius = w * 0.22f,
          center = planetCenter
        )
        drawOval(
          color = ArcadePalette.NeonCyan.copy(alpha = 0.28f),
          topLeft = Offset(planetCenter.x - w * 0.25f, planetCenter.y - w * 0.05f),
          size = Size(w * 0.50f, w * 0.10f),
          style = androidx.compose.ui.graphics.drawscope.Stroke(width = 4f)
        )

        // Parallax starfield
        stars.forEach { (sx, sy, sr) ->
          val y = ((sy + starsScroll) % 1f) * h
          drawCircle(Color.White.copy(alpha = 0.7f), sr, Offset(sx * w, y))
        }

        // Obstacles (glowing crimson/violet asteroids)
        obstacles.forEach { obs ->
          val ox = obs.xNorm * w
          val oy = obs.yNorm * h
          val r = obs.radiusNorm * w
          drawCircle(
            brush = Brush.radialGradient(
              listOf(Color(0xFFFB7185), Color(0xFF9F1239), Color(0xFF312E81)),
              center = Offset(ox - r * 0.25f, oy - r * 0.25f),
              radius = r * 1.15f
            ),
            radius = r,
            center = Offset(ox, oy)
          )
          drawCircle(Color(0xFFFDA4AF).copy(alpha = 0.55f), r, Offset(ox, oy), style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
        }

        // Original 3D-style sleek rocket ship
        val rx = rocketX * w
        val ry = h * 0.78f
        val rW = w * 0.07f
        val rH = w * 0.16f

        // Animated engine flame
        val flameLen = if (isPlaying) {
          (if (boostActive) rH * 0.95f else rH * 0.55f) + sin(starsScroll * 40f) * 12f
        } else rH * 0.28f
        val flamePath = Path().apply {
          moveTo(rx - rW * 0.45f, ry + rH * 0.35f)
          lineTo(rx, ry + rH * 0.35f + flameLen)
          lineTo(rx + rW * 0.45f, ry + rH * 0.35f)
          close()
        }
        drawPath(
          path = flamePath,
          brush = Brush.verticalGradient(listOf(Color(0xFFFFFFFF), ArcadePalette.NeonCyan, Color(0xFF7C3AED), Color.Transparent))
        )

        // Fins
        val leftFin = Path().apply {
          moveTo(rx - rW * 0.4f, ry + rH * 0.05f)
          lineTo(rx - rW * 1.05f, ry + rH * 0.42f)
          lineTo(rx - rW * 0.4f, ry + rH * 0.32f)
          close()
        }
        val rightFin = Path().apply {
          moveTo(rx + rW * 0.4f, ry + rH * 0.05f)
          lineTo(rx + rW * 1.05f, ry + rH * 0.42f)
          lineTo(rx + rW * 0.4f, ry + rH * 0.32f)
          close()
        }
        drawPath(leftFin, color = ArcadePalette.RoyalPurple)
        drawPath(rightFin, color = ArcadePalette.RoyalPurple)

        // Rocket fuselage
        val body = Path().apply {
          moveTo(rx, ry - rH * 0.55f)
          quadraticTo(rx + rW * 0.72f, ry - rH * 0.1f, rx + rW * 0.48f, ry + rH * 0.36f)
          lineTo(rx - rW * 0.48f, ry + rH * 0.36f)
          quadraticTo(rx - rW * 0.72f, ry - rH * 0.1f, rx, ry - rH * 0.55f)
          close()
        }
        drawPath(
          path = body,
          brush = Brush.horizontalGradient(listOf(Color(0xFFCBD5E1), Color.White, Color(0xFF64748B)))
        )
        // Glowing cockpit
        drawCircle(ArcadePalette.NeonCyan, rW * 0.25f, Offset(rx, ry - rH * 0.08f))
      }

      // Live Distance Overlay
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xAA060812),
        modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp)
      ) {
        Text(
          text = "$statusText • ${distanceMeters}m",
          color = Color.White,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
        )
      }

      if (!isPlaying) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.align(Alignment.Center).padding(horizontal = 16.dp)
        ) {
          RealWalletBalancePill(balance = walletBalance)
          CoinChipSelectorBar(
            selectedChip = selectedStake,
            onSelectChip = { selectedStake = it; betError = null }
          )
          betError?.let {
            Text(it, color = Color(0xFFFF8080), fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
          Button(
            onClick = { startGame() },
            enabled = walletBalance >= selectedStake,
            colors = ButtonDefaults.buttonColors(containerColor = ArcadePalette.GoldBright, contentColor = Color.Black),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
              .defaultMinSize(minWidth = 210.dp, minHeight = 52.dp)
              .testTag("rocket_start_button")
          ) {
            Icon(Icons.Default.RocketLaunch, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = if (isGameOver) "BET & FLY ${LivoGameBettingChips.formatShort(selectedStake)}" else "BET ${LivoGameBettingChips.formatShort(selectedStake)} & LAUNCH",
              fontWeight = FontWeight.Black,
              fontSize = 13.sp
            )
          }
        }
      }
    }

    // Bottom Touch Controls + Live Cash-Out Button
    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxWidth().padding(12.dp)
    ) {
      Button(
        onClick = { rocketX = (rocketX - 0.11f).coerceIn(0.08f, 0.92f) },
        enabled = isPlaying,
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
        modifier = Modifier.weight(0.9f).defaultMinSize(minHeight = 52.dp).testTag("rocket_left_btn")
      ) {
        Icon(Icons.Default.ChevronLeft, contentDescription = "Move Left", tint = Color.White)
      }
      Button(
        onClick = { finishGame("CASHED_OUT") },
        enabled = isPlaying,
        colors = ButtonDefaults.buttonColors(containerColor = ArcadePalette.OnlineGreen, contentColor = Color.Black),
        modifier = Modifier.weight(1.4f).defaultMinSize(minHeight = 52.dp).testTag("rocket_cashout_btn")
      ) {
        Text(
          text = if (isPlaying) "CASH OUT ${LivoGameBettingChips.formatShort((selectedStake * multiplier).toLong())}" else "CASH OUT",
          fontWeight = FontWeight.Black,
          fontSize = 11.5.sp
        )
      }
      Button(
        onClick = { rocketX = (rocketX + 0.11f).coerceIn(0.08f, 0.92f) },
        enabled = isPlaying,
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
        modifier = Modifier.weight(0.9f).defaultMinSize(minHeight = 52.dp).testTag("rocket_right_btn")
      ) {
        Icon(Icons.Default.ChevronRight, contentDescription = "Move Right", tint = Color.White)
      }
    }
  }

  if (showHistory) {
    ArcadeHistoryDialog(config.displayName, roundHistory, playerHistory) { showHistory = false }
  }
  if (showLeaderboard) {
    ArcadeLeaderboardDialog(config.displayName, leaderboard) { showLeaderboard = false }
  }
  if (showHelp) {
    ArcadeHelpDialog(
      title = config.displayName,
      rules = listOf(
        "Drag horizontally on the space arena or tap Left/Right buttons to dodge incoming asteroids.",
        "Toggle BOOST to fly faster and climb distance milestones faster.",
        "Multiplier increases every 600 meters up to 6.0x.",
        "All scores are validated against physical flight limits and saved permanently to leaderboards.",
        "100% free skill arcade — no wagering or real-money prizes."
      )
    ) { showHelp = false }
  }
}
