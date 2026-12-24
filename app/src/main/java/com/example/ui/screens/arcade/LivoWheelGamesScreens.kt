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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.arcade.*
import com.example.data.model.UserEntity
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Unified overlay host used by BOTH LivoNavGraph (Games Hub) AND VoiceRoomScreen (live overlay
 * keeping microphone and voice audio continuously active for shared room multiplayer!).
 */
@Composable
fun LivoArcadeGameOverlay(
  gameId: ArcadeGameId,
  currentUser: UserEntity?,
  roomId: String? = null,
  onBack: () -> Unit
) {
  val scopeId = roomId?.takeIf { it.isNotBlank() } ?: LivoArcadeGamesRepository.GLOBAL_ROOM_SCOPE
  when (gameId) {
    ArcadeGameId.ROULETTE -> LivoRouletteGameScreen(currentUser, scopeId, onBack)
    ArcadeGameId.ROCKET_FLIGHT -> LivoRocketFlightGameScreen(currentUser, scopeId, onBack)
    ArcadeGameId.OCEAN_HUNT -> LivoOceanHuntGameScreen(currentUser, scopeId, onBack)
    ArcadeGameId.GLORY_CUP -> LivoGloryCupGameScreen(currentUser, scopeId, onBack)
    ArcadeGameId.ANIMAL_WHEEL -> SharedWheelArcadeScreen(
      gameId = ArcadeGameId.ANIMAL_WHEEL,
      wheelSegments = LivoAnimalWheelCatalog.ITEMS,
      selectionChoices = LivoAnimalWheelCatalog.ITEMS,
      allowMultiSelect = true,
      showAutoPractice = true,
      showRepeatLast = false,
      showAchievements = false,
      centerSymbol = "🦊",
      currentUser = currentUser,
      roomScopeId = scopeId,
      onBack = onBack
    )
    ArcadeGameId.FRUIT_WHEEL -> SharedWheelArcadeScreen(
      gameId = ArcadeGameId.FRUIT_WHEEL,
      wheelSegments = LivoFruitWheelCatalog.SEGMENTS,
      selectionChoices = LivoFruitWheelCatalog.UNIQUE_CHOICES,
      allowMultiSelect = false,
      showAutoPractice = false,
      showRepeatLast = true,
      showAchievements = false,
      centerSymbol = "77",
      currentUser = currentUser,
      roomScopeId = scopeId,
      onBack = onBack
    )
    ArcadeGameId.ROYAL_SPIN -> SharedWheelArcadeScreen(
      gameId = ArcadeGameId.ROYAL_SPIN,
      wheelSegments = LivoRoyalSpinCatalog.ITEMS,
      selectionChoices = LivoRoyalSpinCatalog.ITEMS,
      allowMultiSelect = true,
      showAutoPractice = false,
      showRepeatLast = false,
      showAchievements = true,
      centerSymbol = "★",
      currentUser = currentUser,
      roomScopeId = scopeId,
      onBack = onBack
    )
  }
}

@Composable
fun SharedWheelArcadeScreen(
  gameId: ArcadeGameId,
  wheelSegments: List<WheelItemSpec>,
  selectionChoices: List<WheelItemSpec>,
  allowMultiSelect: Boolean,
  showAutoPractice: Boolean,
  showRepeatLast: Boolean,
  showAchievements: Boolean,
  centerSymbol: String,
  currentUser: UserEntity?,
  roomScopeId: String,
  onBack: () -> Unit
) {
  val context = LocalContext.current
  val repo = remember(context) { LivoArcadeGamesRepository.get(context) }
  val sound = remember { ArcadeSoundManager() }
  DisposableEffect(Unit) { onDispose { sound.release() } }

  val configs by repo.configs.collectAsState()
  val config = configs[gameId.id] ?: repo.configFor(gameId)
  val isConnected by repo.isConnected.collectAsState()
  val round by repo.observeRound(gameId, roomScopeId).collectAsState()
  val roundHistory by repo.observeHistory(gameId).collectAsState()
  val leaderboard by repo.observeLeaderboard(gameId).collectAsState()
  val playerHistory by repo.observePlayerHistory(gameId, currentUser?.id.orEmpty()).collectAsState()
  val sfxOn by sound.sfxEnabled.collectAsState()
  val musicOn by sound.musicEnabled.collectAsState()

  var isLoaded by remember { mutableStateOf(false) }
  var showHistory by remember { mutableStateOf(false) }
  var showLeaderboard by remember { mutableStateOf(false) }
  var showHelp by remember { mutableStateOf(false) }
  var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
  var lastRoundKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
  var autoPractice by remember { mutableStateOf(false) }
  var remainingSec by remember { mutableIntStateOf(config.countdownSeconds) }

  LaunchedEffect(round.roundId) {
    if (selectedKeys.isNotEmpty()) lastRoundKeys = selectedKeys
    if (autoPractice && lastRoundKeys.isNotEmpty()) {
      selectedKeys = lastRoundKeys
      currentUser?.let { u -> repo.joinAndPredict(gameId, roomScopeId, u, selectedKeys.toList()) }
    } else {
      selectedKeys = emptySet()
    }
    if (isLoaded) sound.playRoundStart()
  }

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
        val next = repo.tickOrAdvanceRound(gameId, roomScopeId, currentUser)
        if (next.phase == ArcadeRoundPhase.SPINNING && isLoaded) sound.playWheelTick()
        if (next.phase == ArcadeRoundPhase.RESULT && isLoaded) {
          if (selectedKeys.contains(next.resultKey)) sound.playWinFanfare() else sound.playRoundEnd()
        }
        break
      }
      delay(250)
    }
  }

  if (!config.isEnabled || config.maintenanceMode) {
    ArcadeMaintenanceView(
      displayName = config.displayName,
      message = if (config.maintenanceMode) "${config.displayName} is under maintenance." else "This game is currently disabled by Official Panel.",
      onBack = onBack
    )
    return
  }

  if (!isLoaded) {
    ArcadeLoadingScreen(gameId, config.displayName) { isLoaded = true }
    return
  }

  val segCount = wheelSegments.size
  val sliceDeg = 360f / segCount
  val targetIdx = round.resultIndex.coerceIn(0, segCount - 1)
  val wheelAngle = remember { Animatable(0f) }

  LaunchedEffect(round.roundId, round.phase, targetIdx) {
    if (round.phase == ArcadeRoundPhase.SPINNING) {
      val desiredStop = (360f - (targetIdx * sliceDeg + sliceDeg / 2f)) % 360f
      val currMod = ((wheelAngle.value % 360f) + 360f) % 360f
      val delta = ((desiredStop - currMod) + 360f) % 360f
      wheelAngle.animateTo(
        targetValue = wheelAngle.value + 360f * 5f + delta,
        animationSpec = tween(durationMillis = 4400, easing = CubicBezierEasing(0.14f, 0.84f, 0.16f, 1f))
      )
    }
  }

  val accent = Color(gameId.accentHex)
  val secondary = Color(gameId.secondaryHex)
  val myStats = leaderboard.firstOrNull { it.userId == currentUser?.id }
  val canSelect = round.phase == ArcadeRoundPhase.PREPARING
  val winningItem = if (round.phase == ArcadeRoundPhase.RESULT) {
    wheelSegments.getOrNull(targetIdx) ?: selectionChoices.firstOrNull { it.key == round.resultKey }
  } else null

  Box(modifier = Modifier.fillMaxSize().testTag("arcade_wheel_${gameId.id}")) {
    Image(
      painter = painterResource(id = arcadeDrawableRes(gameId)),
      contentDescription = null,
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize()
    )
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            listOf(secondary.copy(alpha = 0.82f), Color(0xCC060916), Color(0xF5050712))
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
        contentPadding = PaddingValues(bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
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
              color = Color(0xCC0B1020),
              border = BorderStroke(0.9.dp, accent.copy(alpha = 0.65f))
            ) {
              Text(
                text = when (round.phase) {
                  ArcadeRoundPhase.PREPARING -> "SELECT • ${remainingSec}s"
                  ArcadeRoundPhase.LOCKED -> "LOCKED"
                  ArcadeRoundPhase.SPINNING -> "SPINNING..."
                  ArcadeRoundPhase.RESULT -> "LANDED: ${winningItem?.name ?: round.resultLabel}"
                  ArcadeRoundPhase.WAITING -> "WAITING..."
                },
                color = if (round.phase == ArcadeRoundPhase.RESULT) ArcadePalette.GoldBright else accent,
                fontWeight = FontWeight.Black,
                fontSize = 11.5.sp,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
              )
            }
            Text("Score: ${myStats?.totalPoints ?: 0L} pts", color = ArcadePalette.GoldBright, fontWeight = FontWeight.Bold, fontSize = 12.sp)
          }
        }

        // Previous Results Strip
        if (roundHistory.isNotEmpty()) {
          item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(horizontal = 12.dp)) {
              items(roundHistory.take(12), key = { it.roundId }) { h ->
                val item = selectionChoices.firstOrNull { it.key == h.resultKey }
                Surface(
                  shape = CircleShape,
                  color = Color(0xCC111827),
                  border = BorderStroke(0.8.dp, accent.copy(alpha = 0.55f))
                ) {
                  Text(
                    text = item?.emoji ?: "★",
                    fontSize = 14.sp,
                    modifier = Modifier.padding(6.dp)
                  )
                }
              }
            }
          }
        }

        // 3D-Style Circular Wheel Canvas
        item {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 24.dp)
              .aspectRatio(1f)
              .heightIn(max = 290.dp)
          ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
              val cx = size.width / 2f
              val cy = size.height / 2f
              val outerR = minOf(size.width, size.height) / 2f * 0.94f
              val innerR = outerR * 0.88f

              drawCircle(Color.Black.copy(alpha = 0.55f), outerR, Offset(cx, cy + 6f))
              drawCircle(
                brush = Brush.linearGradient(listOf(ArcadePalette.GoldBright, accent, Color(0xFF78510B))),
                radius = outerR,
                center = Offset(cx, cy),
                style = Stroke(width = outerR * 0.065f)
              )

              rotate(degrees = wheelAngle.value, pivot = Offset(cx, cy)) {
                wheelSegments.forEachIndexed { idx, seg ->
                  val startDeg = idx * sliceDeg - 90f
                  val isWinner = winningItem != null && idx == targetIdx
                  drawArc(
                    color = if (isWinner) Color(0xFFFDE047) else Color(seg.colorHex),
                    startAngle = startDeg,
                    sweepAngle = sliceDeg,
                    useCenter = true,
                    topLeft = Offset(cx - innerR, cy - innerR),
                    size = Size(innerR * 2f, innerR * 2f)
                  )
                  drawArc(
                    color = ArcadePalette.GoldBright.copy(alpha = 0.65f),
                    startAngle = startDeg,
                    sweepAngle = sliceDeg,
                    useCenter = true,
                    topLeft = Offset(cx - innerR, cy - innerR),
                    size = Size(innerR * 2f, innerR * 2f),
                    style = Stroke(width = 2.2f)
                  )
                  val midRad = (startDeg + sliceDeg / 2f) * PI / 180.0
                  val rPos = innerR * 0.66f
                  val tx = cx + (cos(midRad) * rPos).toFloat()
                  val ty = cy + (sin(midRad) * rPos).toFloat()
                  val paint = android.graphics.Paint().apply {
                    textSize = (outerR * (if (segCount <= 8) 0.16f else 0.11f)).coerceAtLeast(24f)
                    textAlign = android.graphics.Paint.Align.CENTER
                    isFakeBoldText = true
                    color = android.graphics.Color.WHITE
                  }
                  drawContext.canvas.nativeCanvas.drawText(seg.emoji, tx, ty + paint.textSize / 3f, paint)
                }

                // Glowing Center Hub
                drawCircle(
                  brush = Brush.radialGradient(listOf(Color(0xFFFFF7CC), accent, secondary)),
                  radius = outerR * 0.22f,
                  center = Offset(cx, cy)
                )
                drawCircle(ArcadePalette.GoldBright, outerR * 0.22f, Offset(cx, cy), style = Stroke(4f))
              }

              // Center Emblem Text
              val cPaint = android.graphics.Paint().apply {
                textSize = outerR * 0.16f
                textAlign = android.graphics.Paint.Align.CENTER
                isFakeBoldText = true
                color = android.graphics.Color.BLACK
              }
              drawContext.canvas.nativeCanvas.drawText(centerSymbol, cx, cy + cPaint.textSize / 3f, cPaint)

              // Top Indicator Arrow
              val ptr = Path().apply {
                moveTo(cx, cy - outerR + 20f)
                lineTo(cx - 14f, cy - outerR - 6f)
                lineTo(cx + 14f, cy - outerR - 6f)
                close()
              }
              drawPath(ptr, color = ArcadePalette.GoldBright)
            }
          }
        }

        // Result Banner
        if (winningItem != null) {
          val hit = selectedKeys.contains(winningItem.key)
          item {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = Color(0xE60B1224),
              border = BorderStroke(1.2.dp, if (hit) ArcadePalette.OnlineGreen else accent),
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(10.dp)) {
                Text("${winningItem.emoji} ${winningItem.name} (${winningItem.multiplierLabel})", color = ArcadePalette.GoldBright, fontWeight = FontWeight.Black, fontSize = 14.sp)
                Text(
                  if (hit) "Matched! +${config.baseFreePoints * winningItem.pointsMultiplier} free pts"
                  else if (selectedKeys.isNotEmpty()) "Next round starting automatically..."
                  else "Pick an item next round!",
                  color = if (hit) ArcadePalette.OnlineGreen else ArcadePalette.TextMuted,
                  fontSize = 11.sp
                )
              }
            }
          }
        }

        if (round.participants.isNotEmpty()) {
          item { ArcadeParticipantsStrip(round.participants.values.toList()) }
        }

        // Quick Controls (Auto-Play / Repeat Last)
        if (showAutoPractice || showRepeatLast) {
          item {
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
            ) {
              if (showAutoPractice) {
                FilterChip(
                  selected = autoPractice,
                  onClick = { autoPractice = !autoPractice; sound.playClick() },
                  label = { Text(if (autoPractice) "Auto Practice: ON" else "Auto Practice: OFF", fontSize = 11.sp) },
                  modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                )
              }
              if (showRepeatLast) {
                OutlinedButton(
                  enabled = canSelect && lastRoundKeys.isNotEmpty(),
                  onClick = {
                    selectedKeys = lastRoundKeys
                    sound.playClick()
                    currentUser?.let { u -> repo.joinAndPredict(gameId, roomScopeId, u, selectedKeys.toList()) }
                  },
                  modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                ) {
                  Text("Repeat Last Pick", fontSize = 11.sp, color = ArcadePalette.GoldBright)
                }
              }
            }
          }
        }

        // Selection Choices Grid
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 12.dp)) {
            val cols = if (selectionChoices.size <= 3) selectionChoices.size else 4
            selectionChoices.chunked(cols).forEach { rowItems ->
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                rowItems.forEach { item ->
                  val isSel = selectedKeys.contains(item.key)
                  val isHit = winningItem?.key == item.key
                  Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isHit) Color(0xDD14532D) else if (isSel) Color(item.colorHex).copy(alpha = 0.85f) else Color(0xCC0D1324),
                    border = BorderStroke(if (isSel || isHit) 2.dp else 0.8.dp, if (isHit) ArcadePalette.OnlineGreen else if (isSel) ArcadePalette.GoldBright else accent.copy(alpha = 0.35f)),
                    modifier = Modifier
                      .weight(1f)
                      .defaultMinSize(minHeight = 64.dp)
                      .clickable(enabled = canSelect) {
                        sound.playClick()
                        val next = if (allowMultiSelect) {
                          if (selectedKeys.contains(item.key)) selectedKeys - item.key else selectedKeys + item.key
                        } else {
                          setOf(item.key)
                        }
                        selectedKeys = next
                        currentUser?.let { u -> repo.joinAndPredict(gameId, roomScopeId, u, next.toList()) }
                      }
                      .testTag("wheel_pick_${gameId.id}_${item.key}")
                  ) {
                    Column(
                      horizontalAlignment = Alignment.CenterHorizontally,
                      verticalArrangement = Arrangement.Center,
                      modifier = Modifier.padding(6.dp)
                    ) {
                      Text(item.emoji, fontSize = 20.sp)
                      Text(item.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 9.5.sp, maxLines = 1, textAlign = TextAlign.Center)
                      Text(item.multiplierLabel, color = ArcadePalette.GoldBright, fontSize = 9.sp, fontWeight = FontWeight.Black)
                    }
                  }
                }
              }
            }
          }
        }

        // Royal Spin Achievements & Cosmetic Unlocks
        if (showAchievements) {
          item {
            val unlocked = myStats?.unlockedCosmeticsCsv?.split(",")?.filter { it.isNotBlank() }?.toSet().orEmpty()
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = Color(0xCC0D1324),
              border = BorderStroke(0.8.dp, accent.copy(alpha = 0.45f)),
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("FREE ACHIEVEMENTS (${unlocked.size}/${LivoRoyalSpinCatalog.ACHIEVEMENTS.size})", color = ArcadePalette.GoldBright, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                LivoRoyalSpinCatalog.ACHIEVEMENTS.forEach { (id, desc) ->
                  val done = unlocked.contains(id)
                  Text(
                    text = "${if (done) "✓" else "○"} $desc",
                    color = if (done) ArcadePalette.OnlineGreen else ArcadePalette.TextMuted,
                    fontSize = 11.sp
                  )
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
    ArcadeLeaderboardDialog(config.displayName, leaderboard, topLimit = 5) { showLeaderboard = false }
  }
  if (showHelp) {
    ArcadeHelpDialog(
      title = config.displayName,
      rules = listOf(
        "Select ${if (allowMultiSelect) "one or more items" else "your preferred item"} before the countdown locks.",
        "The wheel stops at the exact segment calculated by the secure game engine.",
        "All players inside the same Voice Room see the identical Round ID and result.",
        "Free-play arcade points only — zero real-money betting, coin staking, or cash-out."
      )
    ) { showHelp = false }
  }
}
