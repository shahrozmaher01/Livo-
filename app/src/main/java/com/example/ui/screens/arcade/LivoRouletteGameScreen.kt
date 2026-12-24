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
import com.example.data.arcade.*
import com.example.data.model.UserEntity
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun LivoRouletteGameScreen(
  currentUser: UserEntity?,
  roomScopeId: String,
  onBack: () -> Unit
) {
  val context = LocalContext.current
  val repo = remember(context) { LivoArcadeGamesRepository.get(context) }
  val sound = remember { ArcadeSoundManager() }
  DisposableEffect(Unit) { onDispose { sound.release() } }

  val configs by repo.configs.collectAsState()
  val config = configs[ArcadeGameId.ROULETTE.id] ?: repo.configFor(ArcadeGameId.ROULETTE)
  val isConnected by repo.isConnected.collectAsState()
  val round by repo.observeRound(ArcadeGameId.ROULETTE, roomScopeId).collectAsState()
  val roundHistory by repo.observeHistory(ArcadeGameId.ROULETTE).collectAsState()
  val leaderboard by repo.observeLeaderboard(ArcadeGameId.ROULETTE).collectAsState()
  val playerHistory by repo.observePlayerHistory(ArcadeGameId.ROULETTE, currentUser?.id.orEmpty()).collectAsState()
  val sfxOn by sound.sfxEnabled.collectAsState()
  val musicOn by sound.musicEnabled.collectAsState()

  var isLoaded by remember { mutableStateOf(false) }
  var showHistory by remember { mutableStateOf(false) }
  var showLeaderboard by remember { mutableStateOf(false) }
  var showHelp by remember { mutableStateOf(false) }
  var selectedPicks by remember { mutableStateOf<Set<String>>(emptySet()) }
  var showNumberGrid by remember { mutableStateOf(false) }
  var remainingSec by remember { mutableIntStateOf(config.countdownSeconds) }

  // Reset picks on each new round
  LaunchedEffect(round.roundId) {
    selectedPicks = emptySet()
    if (isLoaded) sound.playRoundStart()
  }

  // Server-authoritative round tick loop
  LaunchedEffect(round.roundId, round.phase, round.phaseEndsAtMs, config.isEnabled, config.maintenanceMode) {
    if (!config.isEnabled || config.maintenanceMode) return@LaunchedEffect
    while (true) {
      val remMs = round.phaseEndsAtMs - System.currentTimeMillis()
      val newSec = ((remMs + 999L) / 1000L).toInt().coerceAtLeast(0)
      if (newSec != remainingSec && round.phase == ArcadeRoundPhase.PREPARING && newSec in 1..5 && isLoaded) {
        sound.playCountdownTick()
      }
      remainingSec = newSec
      if (remMs <= 0L) {
        val next = repo.tickOrAdvanceRound(ArcadeGameId.ROULETTE, roomScopeId, currentUser)
        if (next.phase == ArcadeRoundPhase.SPINNING && isLoaded) sound.playWheelTick()
        if (next.phase == ArcadeRoundPhase.RESULT && isLoaded) {
          sound.playBallStop()
          val winNum = next.resultKey.removePrefix("NUM_").toIntOrNull() ?: -1
          val (earned, _) = LivoRouletteRules.evaluatePredictions(selectedPicks.toList(), winNum, config.baseFreePoints)
          if (earned > 0) sound.playWinFanfare() else sound.playRoundEnd()
        }
        break
      }
      delay(250)
    }
  }

  if (!config.isEnabled || config.maintenanceMode) {
    ArcadeMaintenanceView(
      displayName = config.displayName,
      message = if (config.maintenanceMode) "LIVO Roulette is temporarily under maintenance." else "This game is currently disabled by Official Panel.",
      onBack = onBack
    )
    return
  }

  if (!isLoaded) {
    ArcadeLoadingScreen(ArcadeGameId.ROULETTE, config.displayName) { isLoaded = true }
    return
  }

  // Exact wheel + ball animation guaranteed to stop on round.resultIndex
  val pocketCount = LivoRouletteRules.WHEEL_ORDER.size
  val sliceDeg = 360f / pocketCount
  val targetPocketIdx = round.resultIndex.coerceIn(0, pocketCount - 1)
  val wheelAngle = remember { Animatable(0f) }
  val ballAngle = remember { Animatable(0f) }
  val ballRadiusFactor = remember { Animatable(0.87f) }

  LaunchedEffect(round.roundId, round.phase, targetPocketIdx) {
    if (round.phase == ArcadeRoundPhase.SPINNING) {
      // Top indicator is at -90 deg (270 deg). Align winning pocket center straight under pointer.
      val desiredStop = (360f - (targetPocketIdx * sliceDeg + sliceDeg / 2f)) % 360f
      val currentMod = ((wheelAngle.value % 360f) + 360f) % 360f
      val delta = ((desiredStop - currentMod) + 360f) % 360f
      wheelAngle.animateTo(
        targetValue = wheelAngle.value + 360f * 5f + delta,
        animationSpec = tween(durationMillis = 4400, easing = CubicBezierEasing(0.12f, 0.85f, 0.18f, 1f))
      )
    } else if (round.phase == ArcadeRoundPhase.PREPARING) {
      ballRadiusFactor.snapTo(0.88f)
    }
  }

  LaunchedEffect(round.roundId, round.phase) {
    if (round.phase == ArcadeRoundPhase.SPINNING) {
      ballRadiusFactor.snapTo(0.90f)
      ballAngle.animateTo(
        targetValue = ballAngle.value - 360f * 7f,
        animationSpec = tween(durationMillis = 3900, easing = CubicBezierEasing(0.18f, 0.78f, 0.22f, 1f))
      )
      ballRadiusFactor.animateTo(0.68f, tween(450, easing = FastOutSlowInEasing))
    }
  }

  val winningNumber = if (round.phase == ArcadeRoundPhase.RESULT) {
    round.resultKey.removePrefix("NUM_").toIntOrNull()
  } else null
  val evalResult = remember(winningNumber, selectedPicks) {
    if (winningNumber != null) {
      LivoRouletteRules.evaluatePredictions(selectedPicks.toList(), winningNumber, config.baseFreePoints)
    } else 0 to emptyList()
  }

  val myScore = leaderboard.firstOrNull { it.userId == currentUser?.id }?.totalPoints ?: 0L
  val canSelect = round.phase == ArcadeRoundPhase.PREPARING

  fun togglePick(key: String) {
    if (!canSelect) return
    sound.playClick()
    val next = if (selectedPicks.contains(key)) selectedPicks - key else selectedPicks + key
    selectedPicks = next
    currentUser?.let { u -> repo.joinAndPredict(ArcadeGameId.ROULETTE, roomScopeId, u, next.toList()) }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          listOf(Color(0xFF041410), ArcadePalette.EmeraldDeep, Color(0xFF03100C))
        )
      )
      .testTag("livo_roulette_screen")
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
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
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize().navigationBarsPadding()
      ) {
        // Status & Score Row
        item {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
          ) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = Color(0xAA0A2A20),
              border = BorderStroke(0.8.dp, ArcadePalette.Gold.copy(alpha = 0.5f))
            ) {
              Text(
                text = when (round.phase) {
                  ArcadeRoundPhase.PREPARING -> "PREDICT • ${remainingSec}s"
                  ArcadeRoundPhase.LOCKED -> "LOCKED"
                  ArcadeRoundPhase.SPINNING -> "SPINNING..."
                  ArcadeRoundPhase.RESULT -> "RESULT: ${winningNumber ?: "--"}"
                  ArcadeRoundPhase.WAITING -> "WAITING..."
                },
                color = if (round.phase == ArcadeRoundPhase.RESULT) ArcadePalette.GoldBright else ArcadePalette.OnlineGreen,
                fontWeight = FontWeight.Black,
                fontSize = 11.5.sp,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
              )
            }
            Text(
              text = "Score: $myScore pts",
              color = ArcadePalette.GoldBright,
              fontWeight = FontWeight.Bold,
              fontSize = 12.sp
            )
          }
        }

        // Recent Winning Numbers Strip (real history only)
        if (roundHistory.isNotEmpty()) {
          item {
            LazyRow(
              horizontalArrangement = Arrangement.spacedBy(5.dp),
              contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
              items(roundHistory.take(14), key = { it.roundId }) { h ->
                val bg = when (h.resultColor) {
                  "RED" -> Color(0xFFB91C1C)
                  "GREEN" -> Color(0xFF047857)
                  else -> Color(0xFF0F172A)
                }
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(bg)
                    .border(0.8.dp, ArcadePalette.Gold.copy(alpha = 0.6f), CircleShape)
                ) {
                  Text(h.resultLabel, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                }
              }
            }
          }
        }

        // 3D-Style European Roulette Wheel
        item {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp)
              .aspectRatio(1f)
              .heightIn(max = 310.dp)
          ) {
            Canvas(modifier = Modifier.fillMaxSize().testTag("roulette_wheel_canvas")) {
              val cx = size.width / 2f
              val cy = size.height / 2f
              val outerR = minOf(size.width, size.height) / 2f * 0.96f
              val pocketOuterR = outerR * 0.86f
              val pocketInnerR = outerR * 0.56f

              // Drop shadow & mahogany bowl
              drawCircle(Color.Black.copy(alpha = 0.55f), outerR, Offset(cx, cy + 6f))
              drawCircle(
                brush = Brush.radialGradient(
                  listOf(Color(0xFF3E2212), Color(0xFF1F1007), Color(0xFF0E0703)),
                  center = Offset(cx, cy),
                  radius = outerR
                ),
                radius = outerR,
                center = Offset(cx, cy)
              )
              // Metallic gold outer rim
              drawCircle(
                brush = Brush.linearGradient(listOf(ArcadePalette.GoldBright, Color(0xFF996515), ArcadePalette.GoldBright)),
                radius = outerR,
                center = Offset(cx, cy),
                style = Stroke(width = outerR * 0.045f)
              )

              // Rotating European pocket ring (0–36)
              rotate(degrees = wheelAngle.value, pivot = Offset(cx, cy)) {
                LivoRouletteRules.WHEEL_ORDER.forEachIndexed { idx, num ->
                  val startDeg = idx * sliceDeg - 90f
                  val pocketColor = when (LivoRouletteRules.colorOf(num)) {
                    "GREEN" -> Color(0xFF047857)
                    "RED" -> Color(0xFFB91C1C)
                    else -> Color(0xFF111827)
                  }
                  val isWinner = winningNumber == num
                  drawArc(
                    color = if (isWinner) Color(0xFFFACC15) else pocketColor,
                    startAngle = startDeg,
                    sweepAngle = sliceDeg,
                    useCenter = true,
                    topLeft = Offset(cx - pocketOuterR, cy - pocketOuterR),
                    size = Size(pocketOuterR * 2f, pocketOuterR * 2f)
                  )
                  drawArc(
                    color = ArcadePalette.Gold.copy(alpha = 0.55f),
                    startAngle = startDeg,
                    sweepAngle = sliceDeg,
                    useCenter = true,
                    topLeft = Offset(cx - pocketOuterR, cy - pocketOuterR),
                    size = Size(pocketOuterR * 2f, pocketOuterR * 2f),
                    style = Stroke(width = 1.2f)
                  )

                  // Pocket numeral
                  val midRad = ((startDeg + sliceDeg / 2f) * PI / 180.0)
                  val textR = (pocketOuterR + pocketInnerR) / 2f
                  val tx = cx + (cos(midRad) * textR).toFloat()
                  val ty = cy + (sin(midRad) * textR).toFloat()
                  val paint = android.graphics.Paint().apply {
                    color = if (isWinner) android.graphics.Color.BLACK else android.graphics.Color.WHITE
                    textSize = (outerR * 0.072f).coerceAtLeast(16f)
                    textAlign = android.graphics.Paint.Align.CENTER
                    isFakeBoldText = true
                    isAntiAlias = true
                  }
                  drawContext.canvas.nativeCanvas.drawText(
                    num.toString(),
                    tx,
                    ty + paint.textSize / 3f,
                    paint
                  )
                }

                // Inner wooden cone & golden turret
                drawCircle(
                  brush = Brush.radialGradient(
                    listOf(Color(0xFF5A3219), Color(0xFF281409)),
                    center = Offset(cx, cy),
                    radius = pocketInnerR
                  ),
                  radius = pocketInnerR,
                  center = Offset(cx, cy)
                )
                drawCircle(ArcadePalette.Gold, pocketInnerR, Offset(cx, cy), style = Stroke(3f))
                for (spoke in 0 until 4) {
                  val rad = (spoke * 45.0) * PI / 180.0
                  drawLine(
                    color = ArcadePalette.GoldBright,
                    start = Offset(cx - (cos(rad) * pocketInnerR * 0.65f).toFloat(), cy - (sin(rad) * pocketInnerR * 0.65f).toFloat()),
                    end = Offset(cx + (cos(rad) * pocketInnerR * 0.65f).toFloat(), cy + (sin(rad) * pocketInnerR * 0.65f).toFloat()),
                    strokeWidth = 6f
                  )
                }
                drawCircle(
                  brush = Brush.radialGradient(listOf(Color(0xFFFFF7CC), ArcadePalette.Gold, Color(0xFF78510B))),
                  radius = outerR * 0.14f,
                  center = Offset(cx, cy)
                )
              }

              // Rolling metallic ivory ball
              val bRad = if (round.phase == ArcadeRoundPhase.RESULT) {
                ((-90f) * PI / 180.0)
              } else {
                (ballAngle.value * PI / 180.0)
              }
              val bDist = if (round.phase == ArcadeRoundPhase.RESULT) outerR * 0.72f else outerR * ballRadiusFactor.value
              val bx = cx + (cos(bRad) * bDist).toFloat()
              val by = cy + (sin(bRad) * bDist).toFloat()
              drawCircle(Color.Black.copy(alpha = 0.5f), outerR * 0.042f, Offset(bx + 2f, by + 3f))
              drawCircle(
                brush = Brush.radialGradient(
                  listOf(Color.White, Color(0xFFE2E8F0), Color(0xFF94A3B8)),
                  center = Offset(bx - 3f, by - 3f),
                  radius = outerR * 0.05f
                ),
                radius = outerR * 0.04f,
                center = Offset(bx, by)
              )

              // Fixed golden top marker pointer
              val pointerPath = androidx.compose.ui.graphics.Path().apply {
                moveTo(cx, cy - outerR + 18f)
                lineTo(cx - 12f, cy - outerR - 4f)
                lineTo(cx + 12f, cy - outerR - 4f)
                close()
              }
              drawPath(pointerPath, color = ArcadePalette.GoldBright)
            }
          }
        }

        // Round Result Banner
        if (round.phase == ArcadeRoundPhase.RESULT && winningNumber != null) {
          item {
            val cName = LivoRouletteRules.colorOf(winningNumber)
            val pName = LivoRouletteRules.parityOf(winningNumber)
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = Color(0xE60B2920),
              border = BorderStroke(1.2.dp, ArcadePalette.GoldBright),
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(10.dp)
              ) {
                Text(
                  "Winning Number: $winningNumber ($cName • $pName)",
                  color = ArcadePalette.GoldBright,
                  fontWeight = FontWeight.Black,
                  fontSize = 14.sp
                )
                Text(
                  if (evalResult.first > 0) "Matched ${evalResult.second.size} pick(s)! +${evalResult.first} free pts"
                  else if (selectedPicks.isNotEmpty()) "No match this round — next round starts shortly!"
                  else "Round complete — make free predictions next round!",
                  color = if (evalResult.first > 0) ArcadePalette.OnlineGreen else ArcadePalette.TextMuted,
                  fontSize = 11.5.sp
                )
              }
            }
          }
        }

        // Active Room Participants Strip
        if (round.participants.isNotEmpty()) {
          item {
            ArcadeParticipantsStrip(round.participants.values.toList())
          }
        }

        // Interactive Free-Play Prediction Table
        item {
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xCC06241B),
            border = BorderStroke(1.dp, ArcadePalette.Gold.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
              ) {
                Text("FREE PREDICTIONS", color = ArcadePalette.GoldBright, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                ArcadeFreePlayPill("${selectedPicks.size} Selected")
              }

              // Outside Bets Row 1: Red / Black / Even / Odd
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("RED" to Color(0xFFB91C1C), "BLACK" to Color(0xFF111827), "EVEN" to Color(0xFF0E4434), "ODD" to Color(0xFF0E4434))
                  .forEach { (key, bg) ->
                    val isSel = selectedPicks.contains(key)
                    val isHit = winningNumber != null && LivoRouletteRules.matchesSelection(key, winningNumber)
                    RoulettePickTile(
                      label = LivoRouletteRules.labelForSelection(key),
                      bg = bg,
                      isSelected = isSel,
                      isHit = isHit,
                      enabled = canSelect,
                      modifier = Modifier.weight(1f).testTag("roulette_pick_$key"),
                      onClick = { togglePick(key) }
                    )
                  }
              }

              // Outside Bets Row 2: 1–18 / 19–36
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("LOW_1_18", "HIGH_19_36").forEach { key ->
                  RoulettePickTile(
                    label = LivoRouletteRules.labelForSelection(key),
                    bg = Color(0xFF0E4434),
                    isSelected = selectedPicks.contains(key),
                    isHit = winningNumber != null && LivoRouletteRules.matchesSelection(key, winningNumber),
                    enabled = canSelect,
                    modifier = Modifier.weight(1f).testTag("roulette_pick_$key"),
                    onClick = { togglePick(key) }
                  )
                }
              }

              // Dozens Row
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("DOZEN_1", "DOZEN_2", "DOZEN_3").forEach { key ->
                  RoulettePickTile(
                    label = LivoRouletteRules.labelForSelection(key),
                    bg = Color(0xFF0B3629),
                    isSelected = selectedPicks.contains(key),
                    isHit = winningNumber != null && LivoRouletteRules.matchesSelection(key, winningNumber),
                    enabled = canSelect,
                    modifier = Modifier.weight(1f).testTag("roulette_pick_$key"),
                    onClick = { togglePick(key) }
                  )
                }
              }

              // Toggleable Individual Number Grid (0–36)
              OutlinedButton(
                onClick = { showNumberGrid = !showNumberGrid },
                border = BorderStroke(0.8.dp, ArcadePalette.Gold.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 44.dp)
              ) {
                Text(
                  if (showNumberGrid) "Hide Numbers (0–36)" else "Pick Exact Numbers (0–36)",
                  color = ArcadePalette.GoldBright,
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Bold
                )
              }

              if (showNumberGrid) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  // Zero pocket
                  RoulettePickTile(
                    label = "0 (Green)",
                    bg = Color(0xFF047857),
                    isSelected = selectedPicks.contains("NUM_0"),
                    isHit = winningNumber == 0,
                    enabled = canSelect,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { togglePick("NUM_0") }
                  )
                  for (rowStart in 1..36 step 6) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                      for (n in rowStart until (rowStart + 6).coerceAtMost(37)) {
                        val key = "NUM_$n"
                        val bg = if (LivoRouletteRules.colorOf(n) == "RED") Color(0xFFB91C1C) else Color(0xFF111827)
                        RoulettePickTile(
                          label = "$n",
                          bg = bg,
                          isSelected = selectedPicks.contains(key),
                          isHit = winningNumber == n,
                          enabled = canSelect,
                          modifier = Modifier.weight(1f),
                          onClick = { togglePick(key) }
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }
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
        "European wheel with 37 pockets (0 green, 18 red, 18 black).",
        "Make free predictions on colors, parity, halves, dozens, or individual numbers before the countdown ends.",
        "The wheel spin stops at the exact pocket chosen by the secure game engine.",
        "All members inside the same Voice Room share the identical Round ID and result.",
        "Correct predictions earn free-play points only: Red/Black/Even/Odd/1–18/19–36 = 2×, Dozen = 3×, Exact Number = 12× base points."
      )
    ) { showHelp = false }
  }
}

@Composable
private fun RoulettePickTile(
  label: String,
  bg: Color,
  isSelected: Boolean,
  isHit: Boolean,
  enabled: Boolean,
  modifier: Modifier = Modifier,
  onClick: () -> Unit
) {
  val borderColor = when {
    isHit -> Color(0xFF34D399)
    isSelected -> ArcadePalette.GoldBright
    else -> ArcadePalette.Gold.copy(alpha = 0.28f)
  }
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = if (isSelected) bg.copy(alpha = 0.98f) else bg.copy(alpha = 0.80f),
    border = BorderStroke(if (isSelected || isHit) 2.dp else 0.8.dp, borderColor),
    modifier = modifier
      .defaultMinSize(minHeight = 44.dp)
      .clickable(enabled = enabled, onClick = onClick)
  ) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
      Text(
        text = label,
        color = if (isSelected || isHit) ArcadePalette.GoldBright else Color.White,
        fontWeight = FontWeight.Bold,
        fontSize = 10.5.sp,
        textAlign = TextAlign.Center,
        maxLines = 1
      )
    }
  }
}
