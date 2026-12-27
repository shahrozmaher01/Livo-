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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.History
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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

private enum class FruitWheelStage {
  SPLASH,
  LOADING,
  GAME
}

private data class Luck77Slice(val key: String, val label: String, val emoji: String, val mult: Long, val color: Color)

private val LUCK77_SLICES = listOf(
  Luck77Slice("watermelon", "Watermelon", "🍉", 2L, Color(0xFF0077E6)),
  Luck77Slice("plum", "Plum", "🍇", 2L, Color(0xFF1953C7)),
  Luck77Slice("watermelon", "Watermelon", "🍉", 2L, Color(0xFF0077E6)),
  Luck77Slice("plum", "Plum", "🍇", 2L, Color(0xFF1953C7)),
  Luck77Slice("royal_77", "77", "77", 8L, Color(0xFFE039D5)),
  Luck77Slice("watermelon", "Watermelon", "🍉", 2L, Color(0xFF0077E6)),
  Luck77Slice("plum", "Plum", "🍇", 2L, Color(0xFF1953C7)),
  Luck77Slice("plum", "Plum", "🍇", 2L, Color(0xFF1953C7))
)

private val FRUIT_CHIPS = listOf(
  Triple(100L, "100", Color(0xFF6B21A8)),
  Triple(500L, "500", Color(0xFFC2410C)),
  Triple(1_000L, "1K", Color(0xFF65A30D)),
  Triple(5_000L, "5K", Color(0xFF1D4ED8))
)

/**
 * Fruit Wheel (Luck 77 style) 3-stage game:
 * Stage 1 (Pick 4): Neon star arch splash with 18+ badge & LUCK 77 logo
 * Stage 2 (Pick 5): Same neon arch with live golden progress bar
 * Stage 3 (Pick 6): Purple/blue neon casino stage, 8-slice golden wheel, Repeat, 3 bet cards, bottom chips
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

  var stage by remember { mutableStateOf(FruitWheelStage.SPLASH) }
  var showHistory by remember { mutableStateOf(false) }
  var showLeaderboard by remember { mutableStateOf(false) }
  var showHelp by remember { mutableStateOf(false) }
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
    if (stage == FruitWheelStage.GAME) sound.playRoundStart()
  }

  LaunchedEffect(round.roundId, round.phase, round.phaseEndsAtMs, config.isEnabled, config.maintenanceMode) {
    if (!config.isEnabled || config.maintenanceMode) return@LaunchedEffect
    while (true) {
      val remMs = round.phaseEndsAtMs - System.currentTimeMillis()
      val newSec = ((remMs + 999L) / 1000L).toInt().coerceAtLeast(0)
      if (newSec != remainingSec && round.phase == ArcadeRoundPhase.PREPARING && newSec in 1..5 && stage == FruitWheelStage.GAME) {
        sound.playCountdownTick()
      }
      remainingSec = newSec
      if (remMs <= 0L) {
        val next = repo.tickOrAdvanceRound(ArcadeGameId.FRUIT_WHEEL, roomScopeId, currentUser)
        if (next.phase == ArcadeRoundPhase.SPINNING && stage == FruitWheelStage.GAME) sound.playWheelTick()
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
        animationSpec = tween(4200, easing = CubicBezierEasing(0.14f, 0.84f, 0.16f, 1f))
      )
    }
  }

  LaunchedEffect(round.phase, round.roundId, targetSliceIdx) {
    if (round.phase == ArcadeRoundPhase.RESULT && settledRoundId != round.roundId && txList.isNotEmpty() && repository != null && userId.isNotBlank()) {
      settledRoundId = round.roundId
      val winner = LUCK77_SLICES[targetSliceIdx]
      var wonSum = 0L
      txList.forEach { (txId, slip) ->
        val stake = slip.values.sum()
        val won = (slip[winner.key] ?: 0L) * winner.mult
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
  }

  if (statusToast != null) {
    LaunchedEffect(statusToast) {
      delay(2200L)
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

  when (stage) {
    FruitWheelStage.SPLASH -> {
      GameStageImageSplash(
        drawableRes = R.drawable.fruit_stage1_splash,
        contentDescription = "Luck 77 Splash",
        backgroundColor = Color(0xFF150A28),
        durationMs = 1100L,
        testTag = "fruit_stage_one",
        onComplete = { stage = FruitWheelStage.LOADING }
      )
    }

    FruitWheelStage.LOADING -> {
      GameStageImageLoading(
        drawableRes = R.drawable.fruit_stage2_loading,
        contentDescription = "Luck 77 Loading",
        backgroundColor = Color(0xFF150A28),
        trackColor = Color(0xFF280A4B),
        trackBorderColor = Color(0xFFFFD166),
        fillBrush = Brush.horizontalGradient(listOf(Color(0xFFFFEB3B), Color(0xFFFF9800))),
        labelColor = Color.White,
        labelFormat = { "Loading $it%" },
        versionText = "Ver:26.12.1068",
        bottomOffsetDp = 42.dp,
        bottomMaskHeightDp = 128.dp,
        bottomMaskBrush = Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF22083D).copy(alpha = 0.92f), Color(0xFF1A0630))),
        testTag = "fruit_stage_two",
        onComplete = { stage = FruitWheelStage.GAME }
      )
    }

    FruitWheelStage.GAME -> {
      val purpleBtnOuter = Brush.verticalGradient(listOf(Color(0xFFE9D5FF), Color(0xFF9333EA)))
      val purpleBtnInner = Brush.verticalGradient(listOf(Color(0xFFA855F7), Color(0xFF6B21A8)))

      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(listOf(Color(0xFF250B56), Color(0xFF3E1075), Color(0xFF1A073B)))
          )
          .testTag("arcade_wheel_${ArcadeGameId.FRUIT_WHEEL.id}")
      ) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
          // TOP BAR matching Pick 6
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)
          ) {
            GameRoundHudButton(
              icon = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Back",
              outerBrush = purpleBtnOuter,
              innerBrush = purpleBtnInner,
              visualSize = 36.dp,
              testTag = "fruit_back_button",
              onClick = onBack
            )
            GameRoundHudButton(
              icon = Icons.Default.BarChart,
              contentDescription = "Stats",
              outerBrush = purpleBtnOuter,
              innerBrush = purpleBtnInner,
              visualSize = 36.dp,
              onClick = { showHistory = true }
            )
            Spacer(modifier = Modifier.weight(1f))
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier.clickable { showLeaderboard = true }.padding(horizontal = 6.dp)
            ) {
              Icon(Icons.Default.EmojiEvents, contentDescription = "Ranks", tint = Color(0xFFFFD600), modifier = Modifier.size(22.dp))
              Text("Ranks", color = Color(0xFFFDE68A), fontSize = 8.5.sp, fontWeight = FontWeight.Black)
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Wifi, contentDescription = "Ping", tint = if (isConnected) Color(0xFF4ADE80) else Color(0xFFF87171), modifier = Modifier.size(11.dp))
                Text(if (isConnected) "48ms" else "OFF", color = Color(0xFFFEF08A), fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
              }
            }
            GameRoundHudButton(
              icon = Icons.AutoMirrored.Filled.HelpOutline,
              contentDescription = "Help",
              outerBrush = purpleBtnOuter,
              innerBrush = purpleBtnInner,
              visualSize = 34.dp,
              onClick = { showHelp = true }
            )
            GameRoundHudButton(
              icon = Icons.Default.History,
              contentDescription = "History",
              outerBrush = purpleBtnOuter,
              innerBrush = purpleBtnInner,
              visualSize = 34.dp,
              onClick = { showHistory = true }
            )
            GameRoundHudButton(
              icon = Icons.Default.Settings,
              contentDescription = "Sound Toggle",
              outerBrush = purpleBtnOuter,
              innerBrush = purpleBtnInner,
              visualSize = 34.dp,
              onClick = { sound.toggleSfx() }
            )
          }

          // RoundID label
          Text(
            text = "RoundID : ${round.roundId.takeLast(6)}",
            color = Color(0xFFE9D5FF),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 10.dp)
          )

          // MIDDLE STAGE: Left History Strip + Center Ornate Golden Wheel + Right Repeat Button
          Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            // Left Vertical Results Column
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = Color(0x993B0764),
              border = BorderStroke(1.2.dp, Color(0xFFA855F7)),
              modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 8.dp)
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 7.dp)
              ) {
                val slice = roundHistory.take(6)
                if (slice.isEmpty()) {
                  listOf("🍉", "🍇", "🍉", "77", "🍇", "🍉").forEachIndexed { idx, emo ->
                    Box(contentAlignment = Alignment.TopEnd) {
                      Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(30.dp).clip(CircleShape).background(if (emo == "77") Color(0xFF9333EA) else Color(0xFF1E3A8A))
                      ) {
                        Text(emo, fontSize = if (emo == "77") 11.sp else 16.sp, color = Color(0xFFFFD600), fontWeight = FontWeight.Black)
                      }
                      if (idx == 0) {
                        Box(
                          modifier = Modifier.offset(x = 6.dp, y = (-4).dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFEC4899)).padding(horizontal = 3.dp)
                        ) {
                          Text("NEW", color = Color.White, fontSize = 6.5.sp, fontWeight = FontWeight.Black)
                        }
                      }
                    }
                  }
                } else {
                  slice.forEachIndexed { idx, h ->
                    val emo = when (h.resultKey) {
                      "royal_77" -> "77"
                      "plum" -> "🍇"
                      else -> "🍉"
                    }
                    Box(contentAlignment = Alignment.TopEnd) {
                      Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(30.dp).clip(CircleShape).background(if (emo == "77") Color(0xFFD946EF) else Color(0xFF1E3A8A))
                      ) {
                        Text(emo, fontSize = if (emo == "77") 11.sp else 16.sp, color = Color(0xFFFFD600), fontWeight = FontWeight.Black)
                      }
                      if (idx == 0) {
                        Box(
                          modifier = Modifier.offset(x = 6.dp, y = (-4).dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFEC4899)).padding(horizontal = 3.dp)
                        ) {
                          Text("NEW", color = Color.White, fontSize = 6.5.sp, fontWeight = FontWeight.Black)
                        }
                      }
                    }
                  }
                }
              }
            }

            // Center Golden Ornate 8-Slice Wheel
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.76f)
                .aspectRatio(1f)
            ) {
              Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val outerR = minOf(size.width, size.height) / 2f * 0.94f
                val innerR = outerR * 0.86f

                drawCircle(Color(0x66000000), outerR * 1.03f, Offset(cx, cy + 5f))
                drawCircle(
                  brush = Brush.sweepGradient(listOf(Color(0xFFFFE57F), Color(0xFFD97706), Color(0xFFFFF59D), Color(0xFFB45309), Color(0xFFFFE57F))),
                  radius = outerR,
                  center = Offset(cx, cy),
                  style = Stroke(width = outerR * 0.11f)
                )

                rotate(degrees = wheelAngle.value, pivot = Offset(cx, cy)) {
                  LUCK77_SLICES.forEachIndexed { idx, s ->
                    val start = idx * sliceDeg - 90f
                    drawArc(
                      color = s.color,
                      startAngle = start,
                      sweepAngle = sliceDeg,
                      useCenter = true,
                      topLeft = Offset(cx - innerR, cy - innerR),
                      size = Size(innerR * 2f, innerR * 2f)
                    )
                    drawArc(
                      color = Color(0xFFFFD166).copy(alpha = 0.7f),
                      startAngle = start,
                      sweepAngle = sliceDeg,
                      useCenter = true,
                      topLeft = Offset(cx - innerR, cy - innerR),
                      size = Size(innerR * 2f, innerR * 2f),
                      style = Stroke(width = 2.5f)
                    )
                    val midRad = (start + sliceDeg / 2f) * PI / 180.0
                    val rPos = innerR * 0.62f
                    val tx = cx + (cos(midRad) * rPos).toFloat()
                    val ty = cy + (sin(midRad) * rPos).toFloat()
                    val p = android.graphics.Paint().apply {
                      textSize = outerR * 0.22f
                      textAlign = android.graphics.Paint.Align.CENTER
                      isFakeBoldText = true
                      color = android.graphics.Color.YELLOW
                    }
                    drawContext.canvas.nativeCanvas.drawText(s.emoji, tx, ty + p.textSize / 3f, p)
                  }
                }

                // Glowing top wedge frame
                val wedgePath = Path().apply {
                  moveTo(cx, cy)
                  lineTo(cx - innerR * 0.36f, cy - outerR * 0.94f)
                  lineTo(cx + innerR * 0.36f, cy - outerR * 0.94f)
                  close()
                }
                drawPath(wedgePath, color = Color(0xFFFFD166).copy(alpha = 0.28f))
                drawPath(wedgePath, color = Color(0xFFFFE57F), style = Stroke(width = 5f))

                // Center countdown hub
                drawCircle(
                  brush = Brush.radialGradient(listOf(Color(0xFF4C1D95), Color(0xFF1E1B4B))),
                  radius = outerR * 0.22f,
                  center = Offset(cx, cy)
                )
                drawCircle(Color(0xFFFFD166), outerR * 0.22f, Offset(cx, cy), style = Stroke(5f))
              }
              Text(
                text = when (round.phase) {
                  ArcadeRoundPhase.PREPARING -> "${remainingSec}s"
                  ArcadeRoundPhase.SPINNING -> "•••"
                  else -> LUCK77_SLICES[targetSliceIdx].emoji
                },
                color = Color(0xFFFFE57F),
                fontSize = 18.sp,
                fontWeight = FontWeight.Black
              )
            }

            // Pink Repeat Button (Right edge matching Pick 6)
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = Color(0xFFEC4899),
              border = BorderStroke(1.5.dp, Color(0xFFFBCFE8)),
              modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 8.dp, bottom = 10.dp)
                .shadow(4.dp, RoundedCornerShape(14.dp))
                .clickable(enabled = round.phase == ArcadeRoundPhase.PREPARING && lastRoundBets.isNotEmpty() && !isSubmitting) {
                  placeFruitBet(lastRoundBets)
                }
                .testTag("fruit_repeat_button")
            ) {
              Text(
                text = "Repeat",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
              )
            }

            // Toast banner
            androidx.compose.animation.AnimatedVisibility(
              visible = statusToast != null,
              enter = fadeIn(),
              exit = fadeOut(),
              modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp)
            ) {
              Surface(shape = RoundedCornerShape(999.dp), color = Color(0xEE1E1B4B), border = BorderStroke(1.dp, Color(0xFFFFD600))) {
                Text(statusToast.orEmpty(), color = Color(0xFFFFE58F), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
              }
            }
          }

          // 3 PURPLE/GOLD BET CARDS: Watermelon x2 | 77 x8 | Plum x2
          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 10.dp, vertical = 8.dp)
              .background(Color(0xFF31105E), RoundedCornerShape(14.dp))
              .border(2.dp, Color(0xFFD99B26), RoundedCornerShape(14.dp))
              .padding(6.dp)
          ) {
            listOf(
              Triple("watermelon", R.drawable.fruit_icon_watermelon, "x2"),
              Triple("royal_77", R.drawable.fruit_icon_77, "x8"),
              Triple("plum", R.drawable.fruit_icon_plum, "x2")
            ).forEach { (key, iconRes, mult) ->
              val stake = myBets[key] ?: 0L
              val isWin = round.phase == ArcadeRoundPhase.RESULT && LUCK77_SLICES[targetSliceIdx].key == key
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isWin) Color(0xFF14532D) else Color(0xFF5B1B88),
                border = BorderStroke(if (isWin || stake > 0L) 2.2.dp else 1.2.dp, if (isWin) Color(0xFF4ADE80) else if (stake > 0L) Color(0xFFFFD600) else Color(0xFFA855F7)),
                modifier = Modifier
                  .weight(1f)
                  .height(112.dp)
                  .clickable(enabled = round.phase == ArcadeRoundPhase.PREPARING && !isSubmitting) {
                    placeFruitBet(mapOf(key to selectedChip))
                  }
                  .testTag("wheel_pick_${ArcadeGameId.FRUIT_WHEEL.id}_$key")
              ) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.SpaceBetween,
                  modifier = Modifier.fillMaxSize().padding(vertical = 6.dp, horizontal = 4.dp)
                ) {
                  Text(
                    text = if (stake > 0L) LivoGameBettingChips.formatShort(stake) else "0",
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Black
                  )
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Image(
                      painter = painterResource(id = iconRes),
                      contentDescription = key,
                      contentScale = ContentScale.Crop,
                      modifier = Modifier.size(46.dp).clip(RoundedCornerShape(10.dp))
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(mult, color = Color(0xFFFFD166), fontSize = 16.sp, fontWeight = FontWeight.Black)
                  }
                  Text(
                    text = if (stake > 0L) "My: ${LivoGameBettingChips.formatShort(stake)}" else "0",
                    color = Color(0xFFFFEE58),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                  )
                }
              }
            }
          }

          // BOTTOM BAR: Avatar + Name + Balance + 4 Chips (100, 500, 1K, 5K)
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
              .fillMaxWidth()
              .background(Color(0xDD1A073B))
              .padding(horizontal = 8.dp, vertical = 6.dp)
          ) {
            UserAvatar(
              photoUrl = currentUser?.avatarUrl.orEmpty(),
              size = 40.dp
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = currentUser?.nickname ?: "Player",
                color = Color.White,
                fontSize = 11.sp,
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
                visualSize = 42.dp,
                testTag = "fruit_chip_$label",
                onClick = {
                  selectedChip = amt
                  sound.playClick()
                }
              )
            }
          }
        }
      }
    }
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
