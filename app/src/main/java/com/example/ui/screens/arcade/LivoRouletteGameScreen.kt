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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Chair
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.TrendingUp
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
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
import com.example.data.arcade.LivoRouletteRules
import com.example.data.model.UserEntity
import com.example.data.repository.LivoRepository
import com.example.ui.components.UserAvatar
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private enum class RouletteStage {
  LOADING,
  GAME
}

private val ROULETTE_CHIPS = listOf(
  Triple(50_000L, "50K", Color(0xFF0EA5E9)),
  Triple(100_000L, "100K", Color(0xFF9333EA)),
  Triple(500_000L, "500K", Color(0xFFDC2626)),
  Triple(1_000_000L, "1M", Color(0xFFD97706)),
  Triple(5_000_000L, "5M", Color(0xFF15803D))
)

/**
 * Roulette Wheel 2-stage exact redesign:
 * Stage 1 (Pick 14): Dark burgundy + green felt table with 3D roulette wheel, stacks of chips, golden progress bar
 * Stage 2 (Pick 15): Wooden-rail green felt casino table, European 37-pocket wheel, orange alarm clock timer,
 *                    2x4 green felt bet grid (0 x36, 1-12 x3, 13-24 x3, 25-36 x3, Red x2, Black x2, Even x2, Odd x2),
 *                    3 seat icons + players icon, red/black history strip, dark leather bottom bar with Repeat
 */
@Composable
fun LivoRouletteGameScreen(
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
  val config = configs[ArcadeGameId.ROULETTE.id] ?: repo.configFor(ArcadeGameId.ROULETTE)
  val isConnected by repo.isConnected.collectAsState()
  val round by repo.observeRound(ArcadeGameId.ROULETTE, roomScopeId).collectAsState()
  val roundHistory by repo.observeHistory(ArcadeGameId.ROULETTE).collectAsState()
  val leaderboard by repo.observeLeaderboard(ArcadeGameId.ROULETTE).collectAsState()
  val playerHistory by repo.observePlayerHistory(ArcadeGameId.ROULETTE, userId).collectAsState()
  val sfxOn by sound.sfxEnabled.collectAsState()

  var stage by remember { mutableStateOf(RouletteStage.GAME) }
  var showHistory by remember { mutableStateOf(false) }
  var showLeaderboard by remember { mutableStateOf(false) }
  var showHelp by remember { mutableStateOf(false) }
  var showWinnersPopup by remember { mutableStateOf(false) }
  var lastRoundStake by remember { mutableLongStateOf(0L) }
  var lastRoundWin by remember { mutableLongStateOf(0L) }
  var selectedChip by remember { mutableLongStateOf(ROULETTE_CHIPS.first().first) }
  var myBets by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
  var lastRoundBets by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
  var txList by remember { mutableStateOf<List<Pair<String, Map<String, Long>>>>(emptyList()) }
  var settledRoundId by remember { mutableStateOf<String?>(null) }
  var isSubmitting by remember { mutableStateOf(false) }
  var statusToast by remember { mutableStateOf<String?>(null) }
  var remainingSec by remember { mutableIntStateOf(config.countdownSeconds) }
  val wheelAngle = remember { Animatable(0f) }

  LaunchedEffect(repository, userId) {
    if (repository != null && userId.isNotBlank()) {
      repository.gameWalletEngine.reconcilePendingGameBets(userId)
    }
  }

  LaunchedEffect(round.roundId) {
    if (myBets.isNotEmpty()) lastRoundBets = myBets
    myBets = emptyMap()
    txList = emptyList()
    settledRoundId = null
    showWinnersPopup = false
    lastRoundStake = 0L
    lastRoundWin = 0L
    if (stage == RouletteStage.GAME) sound.playRoundStart()
  }

  LaunchedEffect(round.roundId, round.phase, round.phaseEndsAtMs, config.isEnabled, config.maintenanceMode) {
    if (!config.isEnabled || config.maintenanceMode) return@LaunchedEffect
    while (true) {
      val remMs = round.phaseEndsAtMs - System.currentTimeMillis()
      val newSec = ((remMs + 999L) / 1000L).toInt().coerceAtLeast(0)
      if (newSec != remainingSec && round.phase == ArcadeRoundPhase.PREPARING && newSec in 1..5 && stage == RouletteStage.GAME) {
        sound.playCountdownTick()
      }
      remainingSec = newSec
      if (remMs <= 0L) {
        val next = repo.tickOrAdvanceRound(ArcadeGameId.ROULETTE, roomScopeId, currentUser)
        if (next.phase == ArcadeRoundPhase.SPINNING && stage == RouletteStage.GAME) sound.playWheelTick()
        break
      }
      delay(250)
    }
  }

  val pocketCount = LivoRouletteRules.WHEEL_ORDER.size
  val sliceDeg = 360f / pocketCount
  val targetIdx = round.resultIndex.coerceIn(0, pocketCount - 1)
  val winningNumber = if (round.phase == ArcadeRoundPhase.RESULT) round.resultKey.removePrefix("NUM_").toIntOrNull() else null

  LaunchedEffect(round.roundId, round.phase, targetIdx) {
    if (round.phase == ArcadeRoundPhase.SPINNING) {
      val desiredStop = (360f - (targetIdx * sliceDeg + sliceDeg / 2f)) % 360f
      val currMod = ((wheelAngle.value % 360f) + 360f) % 360f
      val delta = ((desiredStop - currMod) + 360f) % 360f
      wheelAngle.animateTo(
        targetValue = wheelAngle.value + 360f * 5f + delta,
        animationSpec = tween(4200, easing = CubicBezierEasing(0.12f, 0.85f, 0.18f, 1f))
      )
    }
  }

  LaunchedEffect(round.phase, round.roundId, winningNumber) {
    if (round.phase == ArcadeRoundPhase.RESULT && winningNumber != null && settledRoundId != round.roundId) {
      settledRoundId = round.roundId
      var wonTotal = 0L
      var stakeTotal = 0L
      if (txList.isNotEmpty() && repository != null && userId.isNotBlank()) {
        txList.forEach { (txId, slip) ->
          val stake = slip.values.sum()
          var won = 0L
          slip.forEach { (pos, amt) ->
            if (LivoRouletteRules.matchesSelection(pos, winningNumber)) {
              val mult = when {
                pos.startsWith("NUM_") -> 36L
                pos.startsWith("DOZEN_") -> 3L
                else -> 2L
              }
              won += amt * mult
            }
          }
          stakeTotal += stake
          wonTotal += won
          repository.gameWalletEngine.settleGamePayout(
            userId = userId,
            betTxId = txId,
            gameId = ArcadeGameId.ROULETTE.id,
            roundId = round.roundId,
            stakeAmount = stake,
            wonAmount = won,
            isWin = won > 0L,
            summary = "#$winningNumber (${LivoRouletteRules.colorOf(winningNumber)})"
          )
        }
        statusToast = if (wonTotal > 0L) "WON +${LivoGameBettingChips.formatShort(wonTotal)} on #$winningNumber!" else "#$winningNumber (${LivoRouletteRules.colorOf(winningNumber)})"
        if (wonTotal > 0L) sound.playWinFanfare() else sound.playRoundEnd()
      }
      lastRoundStake = stakeTotal
      lastRoundWin = wonTotal
      showWinnersPopup = true
    }
  }

  if (statusToast != null) {
    LaunchedEffect(statusToast) {
      delay(2200L)
      statusToast = null
    }
  }

  fun placeRouletteBet(slip: Map<String, Long>) {
    if (round.phase != ArcadeRoundPhase.PREPARING || isSubmitting) return
    if (repository == null || currentUser == null) {
      statusToast = "Sign in to bet with real coins"
      return
    }
    val total = slip.values.sum()
    if (walletBalance < total) {
      statusToast = "Insufficient balance"
      return
    }
    isSubmitting = true
    scope.launch {
      val res = repository.gameWalletEngine.placeGameBet(currentUser.id, ArcadeGameId.ROULETTE.id, round.roundId, slip)
      isSubmitting = false
      res.onSuccess { receipt ->
        val m = myBets.toMutableMap()
        slip.forEach { (k, v) -> m[k] = (m[k] ?: 0L) + v }
        myBets = m
        lastRoundBets = m
        txList = txList + (receipt.txId to slip)
        repo.joinAndPredict(ArcadeGameId.ROULETTE, roomScopeId, currentUser, m.keys.toList())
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

  when (stage) {
    RouletteStage.LOADING -> {
      GameStageImageLoading(
        drawableRes = R.drawable.roulette_stage1_loading,
        contentDescription = "Roulette Loading",
        backgroundColor = Color(0xFF0A4D18),
        trackColor = Color(0xFF2B1004),
        trackBorderColor = Color(0xFF78350F),
        fillBrush = Brush.horizontalGradient(listOf(Color(0xFFF59E0B), Color(0xFFEA580C))),
        labelColor = Color.White,
        labelFormat = { "$it%" },
        versionText = "version:aff8db9",
        bottomOffsetDp = 96.dp,
        bottomMaskHeightDp = 190.dp,
        bottomMaskBrush = Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC1E6B1E), Color(0xFF1A5E1A))),
        testTag = "roulette_stage_one",
        onComplete = { stage = RouletteStage.GAME }
      )
    }

    RouletteStage.GAME -> {
      val goldOuter = Brush.verticalGradient(listOf(Color(0xFFFDE68A), Color(0xFF92400E)))
      val brownInner = Brush.verticalGradient(listOf(Color(0xFF5A2A10), Color(0xFF2B1206)))

      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Brush.horizontalGradient(listOf(Color(0xFFB46927), Color(0xFF0C8338), Color(0xFF0D7D35), Color(0xFFB46927))))
          .padding(horizontal = 6.dp)
          .background(Brush.verticalGradient(listOf(Color(0xFF0D8B3A), Color(0xFF066328), Color(0xFF04441C))))
          .testTag("livo_roulette_screen")
      ) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
          // TOP BAR matching Pick 15
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)
          ) {
            GameRoundHudButton(
              icon = Icons.AutoMirrored.Filled.Reply,
              contentDescription = "Back",
              outerBrush = goldOuter,
              innerBrush = brownInner,
              iconTint = Color(0xFFFFE082),
              visualSize = 38.dp,
              testTag = "roulette_back_button",
              onClick = onBack
            )
            GameRoundHudButton(
              icon = if (sfxOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
              contentDescription = "Sound",
              outerBrush = goldOuter,
              innerBrush = brownInner,
              iconTint = Color(0xFFFFE082),
              visualSize = 38.dp,
              onClick = { sound.toggleSfx() }
            )
            Spacer(modifier = Modifier.weight(1f))
            GameRoundHudButton(
              icon = Icons.Default.EmojiEvents,
              contentDescription = "Leaderboard",
              outerBrush = goldOuter,
              innerBrush = brownInner,
              iconTint = Color(0xFFFFE082),
              visualSize = 38.dp,
              onClick = { showLeaderboard = true }
            )
            GameRoundHudButton(
              icon = Icons.Default.QuestionMark,
              contentDescription = "Help",
              outerBrush = goldOuter,
              innerBrush = brownInner,
              iconTint = Color(0xFFFFE082),
              visualSize = 38.dp,
              onClick = { showHelp = true }
            )
            GameRoundHudButton(
              icon = Icons.Default.Assignment,
              contentDescription = "History",
              outerBrush = goldOuter,
              innerBrush = brownInner,
              iconTint = Color(0xFFFFE082),
              visualSize = 38.dp,
              onClick = { showHistory = true }
            )
          }

          // Ping badge + Centered European 37-Pocket Roulette Wheel
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f)
              .padding(horizontal = 18.dp)
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier.align(Alignment.TopStart).padding(top = 2.dp)
            ) {
              Icon(Icons.Default.Wifi, contentDescription = "Ping", tint = if (isConnected) Color(0xFF4ADE80) else Color(0xFFF87171), modifier = Modifier.size(18.dp))
              Text(if (isConnected) "42ms" else "OFF", color = Color(0xFFFFE082), fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
            }

            // Orange alarm clock timer positioned bottom-left of wheel matching Pick 15
            GoldenAlarmClockTimer(
              seconds = remainingSec,
              isLocked = round.phase != ArcadeRoundPhase.PREPARING,
              modifier = Modifier.align(Alignment.BottomStart).padding(start = 6.dp, bottom = 6.dp)
            )

            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(236.dp)
                .aspectRatio(1f)
            ) {
              Canvas(modifier = Modifier.fillMaxSize().testTag("roulette_wheel_canvas")) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val outerR = size.minDimension / 2f * 0.96f
                val pocketOuterR = outerR * 0.85f
                val pocketInnerR = outerR * 0.56f

                drawCircle(Color(0x66000000), outerR, Offset(cx, cy + 5f))
                drawCircle(
                  brush = Brush.radialGradient(listOf(Color(0xFF7B3F19), Color(0xFF3E1C07))),
                  radius = outerR,
                  center = Offset(cx, cy)
                )
                drawCircle(Color(0xFFD99B26), outerR, Offset(cx, cy), style = Stroke(4f))

                rotate(degrees = wheelAngle.value, pivot = Offset(cx, cy)) {
                  LivoRouletteRules.WHEEL_ORDER.forEachIndexed { idx, num ->
                    val startDeg = idx * sliceDeg - 90f
                    val col = when (LivoRouletteRules.colorOf(num)) {
                      "GREEN" -> Color(0xFF059669)
                      "RED" -> Color(0xFFDC2626)
                      else -> Color(0xFF111827)
                    }
                    val isWin = winningNumber == num
                    drawArc(
                      color = if (isWin) Color(0xFFFACC15) else col,
                      startAngle = startDeg,
                      sweepAngle = sliceDeg,
                      useCenter = true,
                      topLeft = Offset(cx - pocketOuterR, cy - pocketOuterR),
                      size = Size(pocketOuterR * 2f, pocketOuterR * 2f)
                    )
                    drawArc(
                      color = Color(0xFFFFD166).copy(alpha = 0.6f),
                      startAngle = startDeg,
                      sweepAngle = sliceDeg,
                      useCenter = true,
                      topLeft = Offset(cx - pocketOuterR, cy - pocketOuterR),
                      size = Size(pocketOuterR * 2f, pocketOuterR * 2f),
                      style = Stroke(1.2f)
                    )
                    val midRad = ((startDeg + sliceDeg / 2f) * PI / 180.0)
                    val textR = (pocketOuterR + pocketInnerR) / 2f
                    val tx = cx + (cos(midRad) * textR).toFloat()
                    val ty = cy + (sin(midRad) * textR).toFloat()
                    val p = android.graphics.Paint().apply {
                      color = if (isWin) android.graphics.Color.BLACK else android.graphics.Color.WHITE
                      textSize = (outerR * 0.085f).coerceAtLeast(13f)
                      textAlign = android.graphics.Paint.Align.CENTER
                      isFakeBoldText = true
                      isAntiAlias = true
                    }
                    drawContext.canvas.nativeCanvas.drawText(num.toString(), tx, ty + p.textSize / 3f, p)
                  }
                  // Inner brass dish & cross spinner
                  drawCircle(
                    brush = Brush.radialGradient(listOf(Color(0xFFE0BA6E), Color(0xFF8C6226))),
                    radius = pocketInnerR,
                    center = Offset(cx, cy)
                  )
                  drawCircle(Color(0xFF3E1C07), pocketInnerR, Offset(cx, cy), style = Stroke(3f))
                  drawLine(Color(0xFF7C4A12), Offset(cx - pocketInnerR * 0.48f, cy), Offset(cx + pocketInnerR * 0.48f, cy), 6f)
                  drawLine(Color(0xFF7C4A12), Offset(cx, cy - pocketInnerR * 0.48f), Offset(cx, cy + pocketInnerR * 0.48f), 6f)
                  drawCircle(Color(0xFFFDE68A), 12f, Offset(cx, cy))
                }

                // White resting/landed ball
                drawCircle(Color.White, 7f, Offset(cx, cy - pocketInnerR - 4f))
              }
            }
          }

          // 2x4 GREEN FELT BETTING GRID matching Pick 15
          val gridRows = listOf(
            listOf(Triple("NUM_0", "0", "x36"), Triple("DOZEN_1", "1-12", "x3"), Triple("DOZEN_2", "13-24", "x3"), Triple("DOZEN_3", "25-36", "x3")),
            listOf(Triple("RED", "Red", "x2"), Triple("BLACK", "Black", "x2"), Triple("EVEN", "Even", "x2"), Triple("ODD", "Odd", "x2"))
          )
          Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 10.dp)
              .border(1.2.dp, Color(0x8886EFAC), RoundedCornerShape(8.dp))
          ) {
            gridRows.forEach { rowItems ->
              Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
                rowItems.forEach { (key, label, mult) ->
                  val stake = myBets[key] ?: 0L
                  val isHit = winningNumber != null && LivoRouletteRules.matchesSelection(key, winningNumber)
                  Surface(
                    color = when {
                      isHit -> Color(0xFF15803D)
                      stake > 0L -> Color(0xFF065F46)
                      else -> Color(0x66064E28)
                    },
                    border = BorderStroke(if (isHit || stake > 0L) 1.8.dp else 0.7.dp, if (isHit) Color(0xFFFFD600) else Color(0x5586EFAC)),
                    modifier = Modifier
                      .weight(1f)
                      .height(72.dp)
                      .clickable(enabled = round.phase == ArcadeRoundPhase.PREPARING && !isSubmitting) {
                        placeRouletteBet(mapOf(key to selectedChip))
                      }
                      .testTag("roulette_pick_$key")
                  ) {
                    Column(
                      horizontalAlignment = Alignment.CenterHorizontally,
                      verticalArrangement = Arrangement.SpaceEvenly,
                      modifier = Modifier.fillMaxSize().padding(4.dp)
                    ) {
                      Text(if (stake > 0L) LivoGameBettingChips.formatShort(stake) else "0", color = Color(0xFFD1FAE5), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                      Text(label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black, maxLines = 1)
                      Text(mult, color = Color(0xFF86EFAC), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                  }
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(6.dp))

          // 3 Seats + Players icons row matching Pick 15
          Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 34.dp, vertical = 2.dp)
          ) {
            repeat(3) {
              GameRoundHudButton(
                icon = Icons.Default.Chair,
                contentDescription = "Seat",
                outerBrush = goldOuter,
                innerBrush = brownInner,
                iconTint = Color(0xFFFDE68A),
                visualSize = 36.dp,
                onClick = { showLeaderboard = true }
              )
            }
            GameRoundHudButton(
              icon = Icons.Default.Group,
              contentDescription = "Players",
              outerBrush = goldOuter,
              innerBrush = brownInner,
              iconTint = Color(0xFFFDE68A),
              visualSize = 36.dp,
              onClick = { showLeaderboard = true }
            )
          }

          // Recent Results Strip matching Pick 15
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)
          ) {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = Color(0xFFFFB703),
              modifier = Modifier.clickable { showHistory = true }
            ) {
              Icon(Icons.Default.TrendingUp, contentDescription = "Trend", tint = Color(0xFF78350F), modifier = Modifier.padding(4.dp).size(18.dp))
            }
            Spacer(modifier = Modifier.width(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              val pills = if (roundHistory.isNotEmpty()) {
                roundHistory.take(10).map { it.resultLabel to it.resultColor }
              } else {
                listOf("12" to "RED", "17" to "BLACK", "7" to "RED", "29" to "BLACK", "3" to "RED", "11" to "BLACK", "33" to "BLACK", "30" to "RED")
              }
              items(pills) { (num, colorName) ->
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier
                    .size(25.dp)
                    .clip(CircleShape)
                    .background(
                      when (colorName) {
                        "RED" -> Color(0xFF991B1B)
                        "GREEN" -> Color(0xFF047857)
                        else -> Color(0xFF111827)
                      }
                    )
                    .border(1.dp, Color(0xFFFFD166).copy(alpha = 0.7f), CircleShape)
                ) {
                  Text(num, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
              }
            }
          }

          AnimatedVisibility(
            visible = statusToast != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 2.dp)
          ) {
            Surface(shape = RoundedCornerShape(999.dp), color = Color(0xEE1F1209), border = BorderStroke(1.dp, Color(0xFFFFD166))) {
              Text(statusToast.orEmpty(), color = Color(0xFFFFE58F), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp))
            }
          }

          // DARK LEATHER BOTTOM BAR matching Pick 15
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .background(Color(0xFF141414))
              .padding(horizontal = 6.dp, vertical = 6.dp)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                UserAvatar(photoUrl = currentUser?.avatarUrl.orEmpty(), size = 38.dp)
                CompactCoinBalancePill(
                  balance = walletBalance,
                  pillBackground = Color(0xFF262626),
                  borderColor = Color(0xFFD97706),
                  onAddClick = { statusToast = "Wallet: ${LivoGameBettingChips.formatFull(walletBalance)}" }
                )
              }
              ROULETTE_CHIPS.forEach { (amt, label, color) ->
                GameGlossyChipCircle(
                  amount = amt,
                  label = label,
                  rimColor = Color(0xFFFFFFFF),
                  centerColor = color,
                  selected = selectedChip == amt,
                  visualSize = 38.dp,
                  testTag = "roulette_chip_$label",
                  onClick = {
                    selectedChip = amt
                    sound.playClick()
                  }
                )
              }
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (lastRoundBets.isNotEmpty()) Color(0xFFD99B26) else Color(0xFF785A18),
                border = BorderStroke(1.dp, Color(0xFFFFE082)),
                modifier = Modifier
                  .weight(1f)
                  .height(44.dp)
                  .clickable(enabled = round.phase == ArcadeRoundPhase.PREPARING && lastRoundBets.isNotEmpty() && !isSubmitting) {
                    placeRouletteBet(lastRoundBets)
                  }
                  .testTag("roulette_repeat_button")
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Text("Repeat", color = Color(0xFF2B1206), fontSize = 11.5.sp, fontWeight = FontWeight.Black)
                }
              }
            }
            Text(
              text = "Round ID: ${round.roundId}",
              color = Color.White.copy(alpha = 0.45f),
              fontSize = 9.5.sp,
              textAlign = TextAlign.Center,
              modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
            )
          }
        }
        val rouletteWinners = remember(round.roundId, leaderboard, currentUser, lastRoundStake, lastRoundWin) {
          buildList {
            if (lastRoundWin > 0L && currentUser != null) {
              add(GameRoundWinnerEntry(1, currentUser.id, currentUser.nickname, currentUser.avatarUrl, lastRoundStake, lastRoundWin))
            }
            leaderboard.filter { it.userId != currentUser?.id || lastRoundWin <= 0L }.take(3).forEach { lb ->
              if (size < 3 && lb.totalPoints > 0L) {
                add(GameRoundWinnerEntry(size + 1, lb.userId, lb.nickname, lb.avatarUrl, (lb.totalPoints / 2L).coerceAtLeast(selectedChip), lb.totalPoints))
              }
            }
          }.sortedByDescending { it.winAmount }.take(3).mapIndexed { idx, e -> e.copy(rank = idx + 1) }
        }
        GameWinnersOverlay(
          visible = showWinnersPopup && round.phase == ArcadeRoundPhase.RESULT,
          winners = rouletteWinners,
          currentUser = currentUser,
          myBetAmount = lastRoundStake,
          myWinAmount = lastRoundWin,
          onDismiss = { showWinnersPopup = false }
        )
      }
    }
  }

  if (showHistory) ArcadeHistoryDialog(config.displayName, roundHistory, playerHistory) { showHistory = false }
  if (showLeaderboard) ArcadeLeaderboardDialog(config.displayName, leaderboard) { showLeaderboard = false }
  if (showHelp) {
    ArcadeHelpDialog(
      title = "Roulette Wheel",
      rules = listOf(
        "European single-zero wheel (0–36).",
        "Select a chip (50K–5M) and tap any felt square before the alarm clock reaches 0.",
        "Payouts: 0 (x36), Dozens (x3), Red/Black/Even/Odd (x2) paid directly to your real wallet."
      )
    ) { showHelp = false }
  }
}
