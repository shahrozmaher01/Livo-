package com.example.ui.screens.arcade

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.ui.components.UserAvatar
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class Luck77Slice(
  val key: String,
  val label: String,
  val emoji: String,
  val mult: Long,
  val isHot: Boolean = false
)

private val LUCK77_SLICES = listOf(
  Luck77Slice("royal_77", "77", "77", 8L, isHot = true),
  Luck77Slice("watermelon", "Watermelon", "🍉", 2L),
  Luck77Slice("plum", "Plum", "🍇", 2L),
  Luck77Slice("watermelon", "Watermelon", "🍉", 2L),
  Luck77Slice("plum", "Plum", "🍇", 2L),
  Luck77Slice("watermelon", "Watermelon", "🍉", 2L),
  Luck77Slice("plum", "Plum", "🍇", 2L),
  Luck77Slice("watermelon", "Watermelon", "🍉", 2L)
)

private val FRUIT_CHIPS = listOf(
  Triple(50_000L, "50K", Color(0xFF6B21A8)),
  Triple(100_000L, "100K", Color(0xFFC2410C)),
  Triple(500_000L, "500K", Color(0xFF65A30D)),
  Triple(1_000_000L, "1M", Color(0xFF1D4ED8)),
  Triple(5_000_000L, "5M", Color(0xFFBE123C))
)

/**
 * Fruit Wheel (Luck 77) redesigned to match Pic 13:
 * - Royal purple/indigo column backdrop with subtle glowing pillars
 * - Glossy gold-rimmed 8-slice blue wheel, hot-magenta "77" top slice, stepped gold/purple fan wings,
 *   curved gold pedestal base, and centered red circular countdown badge
 * - Left vertical glass history tube with golden NEW pill + RoundID + Players/Chart buttons
 * - Right Trophy Ranks + ping + Help/History/Settings glossy magenta circles + glowing pink Repeat pill
 * - 3 framed purple/magenta bet cards: Watermelon x2 | 77 x8 | Plum x2
 * - Compact responsive sizing (perfect inside 0.50f half-screen panel) + 50K/100K/500K/1M/5M chips
 * - Shared Pic 14 GOOD LUCK winners popup on round RESULT
 */
@Composable
fun FruitWheelGameScreen(
  currentUser: UserEntity?,
  roomScopeId: String,
  repository: LivoRepository? = null,
  onBack: () -> Unit
) {
  BackHandler { onBack() }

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
  val config = configs[ArcadeGameId.FRUIT_WHEEL.id] ?: repo.configFor(ArcadeGameId.FRUIT_WHEEL)
  val isConnected by repo.isConnected.collectAsState()
  val round by repo.observeRound(ArcadeGameId.FRUIT_WHEEL, roomScopeId).collectAsState()
  val roundHistory by repo.observeHistory(ArcadeGameId.FRUIT_WHEEL).collectAsState()
  val leaderboard by repo.observeLeaderboard(ArcadeGameId.FRUIT_WHEEL).collectAsState()
  val playerHistory by repo.observePlayerHistory(ArcadeGameId.FRUIT_WHEEL, userId).collectAsState()

  var showHistory by remember { mutableStateOf(false) }
  var showLeaderboard by remember { mutableStateOf(false) }
  var showHelp by remember { mutableStateOf(false) }
  var showWinnersPopup by remember { mutableStateOf(false) }
  var lastRoundWinAmount by remember { mutableLongStateOf(0L) }
  var lastRoundStakeAmount by remember { mutableLongStateOf(0L) }
  var selectedChip by remember { mutableLongStateOf(FRUIT_CHIPS.first().first) }
  var myBets by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
  var lastRoundBets by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
  var txList by remember { mutableStateOf<List<Pair<String, Map<String, Long>>>>(emptyList()) }
  var settledRoundId by remember { mutableStateOf<String?>(null) }
  var isSubmitting by remember { mutableStateOf(false) }
  var statusToast by remember { mutableStateOf<String?>(null) }
  var remainingSec by remember { mutableIntStateOf(config.countdownSeconds) }
  val wheelAngle = remember { Animatable(0f) }

  LaunchedEffect(round.roundId) {
    if (myBets.isNotEmpty()) lastRoundBets = myBets
    myBets = emptyMap()
    txList = emptyList()
    settledRoundId = null
    showWinnersPopup = false
    lastRoundWinAmount = 0L
    lastRoundStakeAmount = 0L
    sound.playRoundStart()
  }

  LaunchedEffect(round.roundId, round.phase, round.phaseEndsAtMs, config.isEnabled, config.maintenanceMode) {
    if (!config.isEnabled || config.maintenanceMode) return@LaunchedEffect
    while (true) {
      val remMs = round.phaseEndsAtMs - System.currentTimeMillis()
      val newSec = ((remMs + 999L) / 1000L).toInt().coerceAtLeast(0)
      if (newSec != remainingSec && round.phase == ArcadeRoundPhase.PREPARING && newSec in 1..5) {
        sound.playCountdownTick()
      }
      remainingSec = newSec
      if (remMs <= 0L) {
        val next = repo.tickOrAdvanceRound(ArcadeGameId.FRUIT_WHEEL, roomScopeId, currentUser)
        if (next.phase == ArcadeRoundPhase.SPINNING) sound.playWheelTick()
        break
      }
      delay(250)
    }
  }

  val targetSliceIdx = (round.resultIndex.coerceAtLeast(0)) % LUCK77_SLICES.size
  val sliceDeg = 360f / LUCK77_SLICES.size

  LaunchedEffect(round.roundId, round.phase, targetSliceIdx) {
    if (round.phase == ArcadeRoundPhase.SPINNING) {
      val desiredStop = (360f - (targetSliceIdx * sliceDeg + sliceDeg / 2f)) % 360f
      val currMod = ((wheelAngle.value % 360f) + 360f) % 360f
      val delta = ((desiredStop - currMod) + 360f) % 360f
      wheelAngle.animateTo(
        targetValue = wheelAngle.value + 360f * 5f + delta,
        animationSpec = tween(3600, easing = CubicBezierEasing(0.14f, 0.84f, 0.16f, 1f))
      )
    }
  }

  LaunchedEffect(round.phase, round.roundId, targetSliceIdx) {
    if (round.phase == ArcadeRoundPhase.RESULT && settledRoundId != round.roundId) {
      settledRoundId = round.roundId
      val winner = LUCK77_SLICES[targetSliceIdx]
      var wonSum = 0L
      var stakeSum = 0L
      if (txList.isNotEmpty() && repository != null && userId.isNotBlank()) {
        txList.forEach { (txId, slip) ->
          val stake = slip.values.sum()
          val won = (slip[winner.key] ?: 0L) * winner.mult
          stakeSum += stake
          wonSum += won
          repository.gameWalletEngine.settleGamePayout(
            userId = userId,
            betTxId = txId,
            gameId = ArcadeGameId.FRUIT_WHEEL.id,
            roundId = round.roundId,
            stakeAmount = stake,
            wonAmount = won,
            isWin = won > 0L,
            summary = "${winner.label} (x${winner.mult})"
          )
        }
        statusToast = if (wonSum > 0L) "WON +${LivoGameBettingChips.formatShort(wonSum)} on ${winner.label}!" else "${winner.label} landed"
        if (wonSum > 0L) sound.playWinFanfare() else sound.playRoundEnd()
      }
      lastRoundStakeAmount = stakeSum
      lastRoundWinAmount = wonSum
      showWinnersPopup = true
    }
  }

  if (statusToast != null) {
    LaunchedEffect(statusToast) {
      delay(2000L)
      statusToast = null
    }
  }

  fun placeFruitBet(slip: Map<String, Long>) {
    if (round.phase != ArcadeRoundPhase.PREPARING || isSubmitting) return
    if (repository == null || currentUser == null) {
      statusToast = "Sign in to play with real coins"
      return
    }
    val total = slip.values.sum()
    if (walletBalance < total) {
      statusToast = "Insufficient balance"
      return
    }
    isSubmitting = true
    val rId = round.roundId
    scope.launch {
      val res = repository.gameWalletEngine.placeGameBet(currentUser.id, ArcadeGameId.FRUIT_WHEEL.id, rId, slip)
      isSubmitting = false
      res.onSuccess { receipt ->
        val m = myBets.toMutableMap()
        slip.forEach { (k, v) -> m[k] = (m[k] ?: 0L) + v }
        myBets = m
        lastRoundBets = m
        txList = txList + (receipt.txId to slip)
        repo.joinAndPredict(ArcadeGameId.FRUIT_WHEEL, roomScopeId, currentUser, m.keys.toList())
        sound.playClick()
      }.onFailure { err ->
        statusToast = err.message ?: "Unable to bet"
      }
    }
  }

  if (!config.isEnabled || config.maintenanceMode) {
    ArcadeMaintenanceView(config.displayName, "Under maintenance.", onBack)
    return
  }

  val roundWinners = remember(round.roundId, leaderboard, currentUser, lastRoundStakeAmount, lastRoundWinAmount) {
    val entries = mutableListOf<GameRoundWinnerEntry>()
    if (lastRoundWinAmount > 0L && currentUser != null) {
      entries.add(
        GameRoundWinnerEntry(
          rank = 1,
          userId = currentUser.id,
          nickname = currentUser.nickname,
          avatarUrl = currentUser.avatarUrl,
          betAmount = lastRoundStakeAmount,
          winAmount = lastRoundWinAmount
        )
      )
    }
    leaderboard.filter { it.userId != currentUser?.id || lastRoundWinAmount <= 0L }.take(3).forEach { lb ->
      if (entries.size < 3 && lb.totalPoints > 0L) {
        entries.add(
          GameRoundWinnerEntry(
            rank = entries.size + 1,
            userId = lb.userId,
            nickname = lb.nickname,
            avatarUrl = lb.avatarUrl,
            betAmount = (lb.totalPoints / 2L).coerceAtLeast(selectedChip),
            winAmount = lb.totalPoints
          )
        )
      }
    }
    entries.sortedByDescending { it.winAmount }
      .take(3)
      .mapIndexed { idx, e -> e.copy(rank = idx + 1) }
  }

  val purpleBtnOuter = Brush.verticalGradient(listOf(Color(0xFFF5D0FE), Color(0xFF9333EA)))
  val purpleBtnInner = Brush.verticalGradient(listOf(Color(0xFFC026D3), Color(0xFF6B21A8)))

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          listOf(Color(0xFF1F0A4A), Color(0xFF391073), Color(0xFF1D0742))
        )
      )
      .testTag("arcade_wheel_${ArcadeGameId.FRUIT_WHEEL.id}")
  ) {
    // Subtle Pic 13 stage columns & cyan side glow backdrop
    Canvas(modifier = Modifier.fillMaxSize()) {
      val pillarW = size.width * 0.14f
      drawRect(
        brush = Brush.horizontalGradient(
          listOf(Color(0x444C1D95), Color(0x226366F1), Color(0x441E1B4B)),
          startX = 0f, endX = pillarW
        ),
        topLeft = Offset(0f, 0f),
        size = Size(pillarW, size.height)
      )
      drawRect(
        brush = Brush.horizontalGradient(
          listOf(Color(0x441E1B4B), Color(0x226366F1), Color(0x444C1D95)),
          startX = size.width - pillarW, endX = size.width
        ),
        topLeft = Offset(size.width - pillarW, 0f),
        size = Size(pillarW, size.height)
      )
      drawCircle(
        brush = Brush.radialGradient(listOf(Color(0x3322D3EE), Color.Transparent)),
        radius = size.width * 0.32f,
        center = Offset(size.width * 0.08f, size.height * 0.56f)
      )
      drawCircle(
        brush = Brush.radialGradient(listOf(Color(0x3322D3EE), Color.Transparent)),
        radius = size.width * 0.32f,
        center = Offset(size.width * 0.92f, size.height * 0.56f)
      )
    }

    Column(modifier = Modifier.fillMaxSize()) {
      // TOP STAGE: Wheel + Left History Tube + Top-Left/Right HUD + Repeat button
      BoxWithConstraints(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
      ) {
        val stageH = maxHeight
        val wheelSize = (stageH * 0.92f).coerceIn(136.dp, 260.dp)

        // Top-Left glossy circular buttons + RoundID (Pic 13)
        Column(
          modifier = Modifier
            .align(Alignment.TopStart)
            .padding(start = 6.dp, top = 4.dp)
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            GameRoundHudButton(
              icon = Icons.Default.Person,
              contentDescription = "Players",
              outerBrush = purpleBtnOuter,
              innerBrush = purpleBtnInner,
              visualSize = 30.dp,
              testTag = "fruit_players_button",
              onClick = { showLeaderboard = true }
            )
            GameRoundHudButton(
              icon = Icons.Default.BarChart,
              contentDescription = "Stats",
              outerBrush = purpleBtnOuter,
              innerBrush = purpleBtnInner,
              visualSize = 30.dp,
              onClick = { showHistory = true }
            )
          }
          Text(
            text = "RoundID : ${round.roundId.takeLast(5)}",
            color = Color(0xFFEDE9FE),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp)
          )
        }

        // Left Vertical Glass History Tube with NEW badge (Pic 13)
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = Color(0x88321464),
          border = BorderStroke(1.2.dp, Color(0xBBA78BFA)),
          modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(start = 8.dp, bottom = 6.dp)
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 5.dp)
          ) {
            val maxItems = if (stageH < 185.dp) 4 else 6
            val slice = roundHistory.take(maxItems)
            val fallback = listOf("plum", "watermelon", "watermelon", "plum", "plum", "royal_77")
            for (idx in 0 until maxItems) {
              val key = slice.getOrNull(idx)?.resultKey ?: fallback[idx % fallback.size]
              Box(contentAlignment = Alignment.TopEnd) {
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (key == "royal_77") Color(0xFFDB2777) else Color(0xFF1E3A8A))
                ) {
                  when (key) {
                    "royal_77" -> Text("77", color = Color(0xFFFFD600), fontSize = 8.5.sp, fontWeight = FontWeight.Black)
                    "plum" -> Text("🍇", fontSize = 12.sp)
                    else -> Text("🍉", fontSize = 12.sp)
                  }
                }
                if (idx == 0) {
                  Box(
                    modifier = Modifier
                      .offset(x = 6.dp, y = (-4).dp)
                      .clip(RoundedCornerShape(4.dp))
                      .background(Brush.horizontalGradient(listOf(Color(0xFFFDE047), Color(0xFFF59E0B))))
                      .padding(horizontal = 2.dp)
                  ) {
                    Text("NEW", color = Color(0xFF451A03), fontSize = 5.5.sp, fontWeight = FontWeight.Black)
                  }
                }
              }
            }
          }
        }

        // Top-Right Trophy Ranks + Ping + Vertical ?, History, Gear (Pic 13)
        Row(
          verticalAlignment = Alignment.Top,
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(end = 4.dp, top = 4.dp)
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
              .clickable { showLeaderboard = true }
              .padding(end = 2.dp)
          ) {
            Icon(Icons.Default.EmojiEvents, contentDescription = "Ranks", tint = Color(0xFFFFD54F), modifier = Modifier.size(22.dp))
            Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFF9333EA)) {
              Text("Ranks", color = Color(0xFFFFF59D), fontSize = 7.5.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 4.dp, vertical = 0.5.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                Icons.Default.Wifi,
                contentDescription = "Ping",
                tint = if (isConnected) Color(0xFF4ADE80) else Color(0xFFF87171),
                modifier = Modifier.size(10.dp)
              )
              Text(
                text = if (isConnected) "48ms" else "OFF",
                color = if (isConnected) Color(0xFF86EFAC) else Color(0xFFFCA5A5),
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }
          Column(
            verticalArrangement = Arrangement.spacedBy((-8).dp),
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            GameRoundHudButton(
              icon = Icons.AutoMirrored.Filled.HelpOutline,
              contentDescription = "Help",
              outerBrush = purpleBtnOuter,
              innerBrush = purpleBtnInner,
              visualSize = 28.dp,
              onClick = { showHelp = true }
            )
            GameRoundHudButton(
              icon = Icons.Default.History,
              contentDescription = "History",
              outerBrush = purpleBtnOuter,
              innerBrush = purpleBtnInner,
              visualSize = 28.dp,
              onClick = { showHistory = true }
            )
            GameRoundHudButton(
              icon = Icons.Default.Settings,
              contentDescription = "Sound Toggle",
              outerBrush = purpleBtnOuter,
              innerBrush = purpleBtnInner,
              visualSize = 28.dp,
              onClick = { sound.toggleSfx() }
            )
          }
        }

        // CENTER 3D ORNATE PIC 13 WHEEL WITH STEPPED GOLD/PURPLE WINGS & PEDESTAL BASE
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .align(Alignment.Center)
            .size(width = wheelSize * 1.32f, height = wheelSize)
        ) {
          Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height * 0.48f
            val outerR = minOf(size.width * 0.36f, size.height * 0.44f)
            val innerR = outerR * 0.86f

            // Stepped golden/purple fan wings left & right (Pic 13)
            listOf(-1f, 1f).forEach { dir ->
              for (step in -2..2) {
                val angle = (step * 18f) * PI / 180.0
                val innerX = cx + dir * cos(angle).toFloat() * (outerR * 0.94f)
                val innerY = cy + sin(angle).toFloat() * (outerR * 0.94f)
                val wingLen = outerR * (0.34f - kotlin.math.abs(step) * 0.03f)
                val outerX = cx + dir * cos(angle).toFloat() * (outerR * 0.94f + wingLen)
                val outerY = cy + sin(angle).toFloat() * (outerR * 0.94f + wingLen)
                val perpX = -sin(angle).toFloat() * (outerR * 0.14f)
                val perpY = dir * cos(angle).toFloat() * (outerR * 0.14f)
                val wingPath = Path().apply {
                  moveTo(innerX - perpX, innerY - perpY)
                  lineTo(outerX - perpX * 1.1f, outerY - perpY * 1.1f)
                  lineTo(outerX + perpX * 1.1f, outerY + perpY * 1.1f)
                  lineTo(innerX + perpX, innerY + perpY)
                  close()
                }
                drawPath(wingPath, brush = Brush.verticalGradient(listOf(Color(0xFF4C1D95), Color(0xFF2E1065))))
                drawPath(wingPath, color = Color(0xFFEAB308), style = Stroke(width = 3.2f))
              }
            }

            // Curved ornate golden pedestal stand at bottom
            val baseY = cy + outerR * 0.94f
            drawRoundRect(
              brush = Brush.verticalGradient(listOf(Color(0xFFFFE57F), Color(0xFFB45309))),
              topLeft = Offset(cx - outerR * 0.78f, baseY),
              size = Size(outerR * 1.56f, outerR * 0.16f),
              cornerRadius = CornerRadius(12f, 12f)
            )

            // Outer drop shadow + gleaming 3D gold rim
            drawCircle(Color(0x88000000), outerR * 1.04f, Offset(cx, cy + 5f))
            drawCircle(
              brush = Brush.sweepGradient(
                listOf(Color(0xFFFFF59D), Color(0xFFD97706), Color(0xFFFFE57F), Color(0xFF92400E), Color(0xFFFFF59D))
              ),
              radius = outerR,
              center = Offset(cx, cy)
            )
            drawCircle(Color(0xFF6B21A8), outerR * 0.93f, Offset(cx, cy))

            // 8 Rotating glossy blue slices (with hot-magenta 77 slice)
            rotate(degrees = wheelAngle.value, pivot = Offset(cx, cy)) {
              LUCK77_SLICES.forEachIndexed { idx, s ->
                val start = idx * sliceDeg - 90f - sliceDeg / 2f
                drawArc(
                  brush = if (s.isHot) {
                    Brush.radialGradient(listOf(Color(0xFFF472B6), Color(0xFFDB2777), Color(0xFF9D174D)), center = Offset(cx, cy), radius = innerR)
                  } else if (idx % 2 == 1) {
                    Brush.radialGradient(listOf(Color(0xFF38BDF8), Color(0xFF0284C7), Color(0xFF1E3A8A)), center = Offset(cx, cy), radius = innerR)
                  } else {
                    Brush.radialGradient(listOf(Color(0xFF2563EB), Color(0xFF1D4ED8), Color(0xFF1E3A8A)), center = Offset(cx, cy), radius = innerR)
                  },
                  startAngle = start,
                  sweepAngle = sliceDeg,
                  useCenter = true,
                  topLeft = Offset(cx - innerR, cy - innerR),
                  size = Size(innerR * 2f, innerR * 2f)
                )
                drawArc(
                  color = Color(0x99FDE047),
                  startAngle = start,
                  sweepAngle = sliceDeg,
                  useCenter = true,
                  topLeft = Offset(cx - innerR, cy - innerR),
                  size = Size(innerR * 2f, innerR * 2f),
                  style = Stroke(width = 2.4f)
                )
                val midRad = (start + sliceDeg / 2f) * PI / 180.0
                val rPos = innerR * 0.65f
                val tx = cx + (cos(midRad) * rPos).toFloat()
                val ty = cy + (sin(midRad) * rPos).toFloat()
                val paint = android.graphics.Paint().apply {
                  textSize = outerR * (if (s.isHot) 0.30f else 0.27f)
                  textAlign = android.graphics.Paint.Align.CENTER
                  isFakeBoldText = true
                  color = if (s.isHot) android.graphics.Color.rgb(255, 224, 102) else android.graphics.Color.WHITE
                  setShadowLayer(4f, 0f, 2f, android.graphics.Color.argb(180, 0, 0, 0))
                }
                drawContext.canvas.nativeCanvas.drawText(s.emoji, tx, ty + paint.textSize / 3f, paint)
              }
            }

            // Highlighted golden/magenta top winner wedge frame (Pic 13)
            val wedgePath = Path().apply {
              moveTo(cx, cy)
              lineTo(cx - innerR * 0.38f, cy - outerR * 0.90f)
              lineTo(cx + innerR * 0.38f, cy - outerR * 0.90f)
              close()
            }
            drawPath(wedgePath, color = Color(0x44EC4899))
            drawPath(wedgePath, color = Color(0xFFFDE047), style = Stroke(width = 4.6f, cap = StrokeCap.Round))

            // Top diamond gem crest
            val gemPath = Path().apply {
              moveTo(cx, cy - outerR * 1.12f)
              lineTo(cx + outerR * 0.10f, cy - outerR * 0.98f)
              lineTo(cx, cy - outerR * 0.84f)
              lineTo(cx - outerR * 0.10f, cy - outerR * 0.98f)
              close()
            }
            drawPath(gemPath, brush = Brush.verticalGradient(listOf(Color(0xFFF0ABFC), Color(0xFFC026D3))))
            drawPath(gemPath, color = Color(0xFFFFF59D), style = Stroke(width = 3f))

            // Glossy purple center hub with red countdown circle
            drawCircle(
              brush = Brush.radialGradient(listOf(Color(0xFF7E22CE), Color(0xFF3B0764), Color(0xFF1E1B4B))),
              radius = outerR * 0.31f,
              center = Offset(cx, cy)
            )
            drawCircle(Color(0xFFFDE047), outerR * 0.31f, Offset(cx, cy), style = Stroke(3.2f))
            drawCircle(Color(0xFF0A0518), outerR * 0.17f, Offset(cx, cy))
            drawCircle(Color(0xFFEF4444), outerR * 0.17f, Offset(cx, cy), style = Stroke(3.5f))
          }

          Text(
            text = when (round.phase) {
              ArcadeRoundPhase.PREPARING -> "$remainingSec"
              ArcadeRoundPhase.SPINNING -> "••"
              else -> if (LUCK77_SLICES[targetSliceIdx].isHot) "77" else LUCK77_SLICES[targetSliceIdx].emoji
            },
            color = Color(0xFFFF5252),
            fontSize = (wheelSize.value * 0.11f).sp,
            fontWeight = FontWeight.Black,
            style = TextStyle(shadow = Shadow(Color.Black, Offset(0f, 1f), 4f)),
            modifier = Modifier.offset(y = -(wheelSize * 0.02f))
          )
        }

        // Glowing Hot-Magenta Repeat Pill Button (Pic 13)
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = Color.Transparent,
          border = BorderStroke(1.6.dp, Color(0xFFFBCFE8)),
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 6.dp, bottom = 4.dp)
            .shadow(6.dp, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .background(
              Brush.verticalGradient(listOf(Color(0xFFF472B6), Color(0xFFEC4899), Color(0xFFBE185D)))
            )
            .clickable(enabled = round.phase == ArcadeRoundPhase.PREPARING && lastRoundBets.isNotEmpty() && !isSubmitting) {
              placeFruitBet(lastRoundBets)
            }
            .testTag("fruit_repeat_button")
        ) {
          Text(
            text = "Repeat",
            color = Color.White,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
          )
        }

        // Subtle floating status toast
        androidx.compose.animation.AnimatedVisibility(
          visible = statusToast != null,
          enter = fadeIn(),
          exit = fadeOut(),
          modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp)
        ) {
          Surface(shape = RoundedCornerShape(999.dp), color = Color(0xEE1E1B4B), border = BorderStroke(1.dp, Color(0xFFFFD600))) {
            Text(statusToast.orEmpty(), color = Color(0xFFFFE58F), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
          }
        }
      }

      // 3 FRAMED PURPLE/MAGENTA BET CARDS: Watermelon x2 | 77 x8 | Plum x2 (Pic 13)
      Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 6.dp, vertical = 4.dp)
          .background(
            Brush.verticalGradient(listOf(Color(0xFF4C1D95), Color(0xFF2E1065))),
            RoundedCornerShape(12.dp)
          )
          .border(
            2.dp,
            Brush.verticalGradient(listOf(Color(0xFFFFF59D), Color(0xFFD99B26))),
            RoundedCornerShape(12.dp)
          )
          .padding(4.dp)
      ) {
        listOf(
          Triple("watermelon", R.drawable.fruit_icon_watermelon, "x2"),
          Triple("royal_77", R.drawable.fruit_icon_77, "x8"),
          Triple("plum", R.drawable.fruit_icon_plum, "x2")
        ).forEach { (key, iconRes, mult) ->
          val stake = myBets[key] ?: 0L
          val isWin = round.phase == ArcadeRoundPhase.RESULT && LUCK77_SLICES[targetSliceIdx].key == key
          Box(
            modifier = Modifier
              .weight(1f)
              .height(82.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(
                if (isWin) Brush.verticalGradient(listOf(Color(0xFF15803D), Color(0xFF14532D)))
                else Brush.verticalGradient(listOf(Color(0xFF581C87), Color(0xFF9D174D), Color(0xFFBE185D)))
              )
              .border(
                width = if (isWin || stake > 0L) 2.2.dp else 1.2.dp,
                color = if (isWin) Color(0xFF4ADE80) else if (stake > 0L) Color(0xFFFFD600) else Color(0xFFE879F9),
                shape = RoundedCornerShape(10.dp)
              )
              .clickable(enabled = round.phase == ArcadeRoundPhase.PREPARING && !isSubmitting) {
                placeFruitBet(mapOf(key to selectedChip))
              }
              .testTag("wheel_pick_${ArcadeGameId.FRUIT_WHEEL.id}_$key")
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxSize().padding(vertical = 3.dp, horizontal = 3.dp)
            ) {
              Text(
                text = if (stake > 0L) LivoGameBettingChips.formatShort(stake) else "0",
                color = Color.White,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Black
              )
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
              ) {
                Image(
                  painter = painterResource(id = iconRes),
                  contentDescription = key,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.2.dp, Color(0xFFFDE047).copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                  text = mult,
                  color = Color(0xFFFFD54F),
                  fontSize = 17.sp,
                  fontWeight = FontWeight.Black,
                  style = TextStyle(shadow = Shadow(Color(0xFF78350F), Offset(0f, 2f), 4f))
                )
              }
              Text(
                text = if (stake > 0L) LivoGameBettingChips.formatShort(stake) else "0",
                color = Color(0xFFFFEE58),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.ExtraBold
              )
            }
          }
        }
      }

      // BOTTOM BAR: Avatar + Name + Balance + 5 Standard Chips (50K, 100K, 500K, 1M, 5M)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
          .fillMaxWidth()
          .background(Color(0xE614052E))
          .padding(horizontal = 6.dp, vertical = 4.dp)
      ) {
        UserAvatar(
          photoUrl = currentUser?.avatarUrl.orEmpty(),
          size = 34.dp
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = currentUser?.nickname ?: "Player",
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          CompactCoinBalancePill(
            balance = walletBalance,
            pillBackground = Color(0xFF2E1065),
            borderColor = Color(0xFFFFD166),
            onAddClick = { statusToast = "Wallet: ${LivoGameBettingChips.formatFull(walletBalance)}" }
          )
        }
        FRUIT_CHIPS.forEach { (amt, label, color) ->
          GameGlossyChipCircle(
            amount = amt,
            label = label,
            rimColor = Color(0xFFE9D5FF),
            centerColor = color,
            selected = selectedChip == amt,
            visualSize = 36.dp,
            testTag = "fruit_chip_$label",
            onClick = {
              selectedChip = amt
              sound.playClick()
            }
          )
        }
      }
    }

    // Shared Pic 14 GOOD LUCK Winners Popup on round RESULT
    GameWinnersOverlay(
      visible = showWinnersPopup && round.phase == ArcadeRoundPhase.RESULT,
      winners = roundWinners,
      currentUser = currentUser,
      myBetAmount = lastRoundStakeAmount,
      myWinAmount = lastRoundWinAmount,
      onDismiss = { showWinnersPopup = false }
    )
  }

  if (showHistory) ArcadeHistoryDialog(config.displayName, roundHistory, playerHistory) { showHistory = false }
  if (showLeaderboard) ArcadeLeaderboardDialog(config.displayName, leaderboard) { showLeaderboard = false }
  if (showHelp) {
    ArcadeHelpDialog(
      title = "Luck 77 • Fruit Wheel",
      rules = listOf(
        "Pick Watermelon (x2), Plum (x2), or Pink 77 (x8) before the wheel locks.",
        "Tap Repeat to quickly place your previous round's selection.",
        "All bets and payouts update your real MILO coin wallet atomically."
      )
    ) { showHelp = false }
  }
}
