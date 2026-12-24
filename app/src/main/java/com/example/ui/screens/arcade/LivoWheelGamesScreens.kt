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
import kotlinx.coroutines.launch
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
  repository: com.example.data.repository.LivoRepository? = null,
  onBack: () -> Unit
) {
  val scopeId = roomId?.takeIf { it.isNotBlank() } ?: LivoArcadeGamesRepository.GLOBAL_ROOM_SCOPE
  when (gameId) {
    ArcadeGameId.ROULETTE -> LivoRouletteGameScreen(currentUser, scopeId, repository, onBack)
    ArcadeGameId.ROCKET_FLIGHT -> LivoRocketFlightGameScreen(currentUser, scopeId, repository, onBack)
    ArcadeGameId.GLORY_CUP -> LivoGloryCupGameScreen(currentUser, scopeId, repository, onBack)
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
      repository = repository,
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
      repository = repository,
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
      repository = repository,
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
  repository: com.example.data.repository.LivoRepository? = null,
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
  val config = configs[gameId.id] ?: repo.configFor(gameId)
  val isConnected by repo.isConnected.collectAsState()
  val round by repo.observeRound(gameId, roomScopeId).collectAsState()
  val roundHistory by repo.observeHistory(gameId).collectAsState()
  val leaderboard by repo.observeLeaderboard(gameId).collectAsState()
  val playerHistory by repo.observePlayerHistory(gameId, userId).collectAsState()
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
  var lastRoundBets by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
  var autoPractice by remember { mutableStateOf(false) }
  var remainingSec by remember { mutableIntStateOf(config.countdownSeconds) }

  LaunchedEffect(round.roundId) {
    if (pendingBets.isNotEmpty() && confirmedRoundId != round.roundId) lastRoundBets = pendingBets
    if (confirmedRoundId != round.roundId) {
      pendingBets = if (autoPractice && lastRoundBets.isNotEmpty()) lastRoundBets else emptyMap()
      confirmedBetTxId = null
      confirmedRoundId = null
      settledRoundId = null
      betError = null
      lastSettlementWon = 0L
      lastSettlementStake = 0L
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
  val isBetLocked = confirmedBetTxId != null && confirmedRoundId == round.roundId
  val myStats = leaderboard.firstOrNull { it.userId == currentUser?.id }
  val canSelect = round.phase == ArcadeRoundPhase.PREPARING && !isBetLocked && !isSubmittingBet
  val winningItem = if (round.phase == ArcadeRoundPhase.RESULT) {
    wheelSegments.getOrNull(targetIdx) ?: selectionChoices.firstOrNull { it.key == round.resultKey }
  } else null

  LaunchedEffect(round.phase, round.roundId, winningItem?.key, confirmedBetTxId) {
    val txId = confirmedBetTxId
    if (round.phase == ArcadeRoundPhase.RESULT && winningItem != null && txId != null &&
      confirmedRoundId == round.roundId && settledRoundId != round.roundId && repository != null && userId.isNotBlank()
    ) {
      settledRoundId = round.roundId
      val stake = pendingBets.values.sum()
      val winningStake = pendingBets[winningItem.key] ?: 0L
      val won = winningStake * winningItem.pointsMultiplier.coerceAtLeast(1)
      lastSettlementStake = stake
      lastSettlementWon = won
      repository.gameWalletEngine.settleGamePayout(
        userId = userId,
        betTxId = txId,
        gameId = gameId.id,
        roundId = round.roundId,
        stakeAmount = stake,
        wonAmount = won,
        isWin = won > 0L,
        summary = "${winningItem.name} (${winningItem.multiplierLabel})"
      )
    }
  }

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
          val isWin = lastSettlementWon > 0L
          item {
            GameOutcomeBanner(
              isWin = isWin,
              title = if (isBetLocked) {
                if (isWin) "YOU WON! ${winningItem.emoji} ${winningItem.name}" else "RESULT: ${winningItem.emoji} ${winningItem.name}"
              } else {
                "${winningItem.emoji} ${winningItem.name} (${winningItem.multiplierLabel})"
              },
              subtitle = if (isBetLocked) "Stake: ${LivoGameBettingChips.formatFull(lastSettlementStake)} • Real wallet updated" else "Place chips & tap BET next round",
              amountText = when {
                isBetLocked && isWin -> "+${LivoGameBettingChips.formatShort(lastSettlementWon)}"
                isBetLocked -> "-${LivoGameBettingChips.formatShort(lastSettlementStake)}"
                else -> winningItem.multiplierLabel
              },
              modifier = Modifier.padding(horizontal = 12.dp)
            )
          }
        }

        if (round.participants.isNotEmpty()) {
          item { ArcadeParticipantsStrip(round.participants.values.toList()) }
        }

        // Real Wallet Balance + Coin Chips (10K - 1M)
        item {
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xCC0B1020),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
              ) {
                RealWalletBalancePill(balance = walletBalance)
                if (showRepeatLast) {
                  OutlinedButton(
                    enabled = canSelect && lastRoundBets.isNotEmpty(),
                    onClick = {
                      pendingBets = lastRoundBets
                      betError = null
                      sound.playClick()
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                  ) {
                    Text("Repeat", fontSize = 11.sp, color = ArcadePalette.GoldBright)
                  }
                }
              }

              CoinChipSelectorBar(
                selectedChip = selectedChip,
                onSelectChip = {
                  sound.playClick()
                  selectedChip = it
                  betError = null
                }
              )

              val cols = if (selectionChoices.size <= 3) selectionChoices.size else 4
              selectionChoices.chunked(cols).forEach { rowItems ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                  rowItems.forEach { item ->
                    val stakeAmt = pendingBets[item.key] ?: 0L
                    val isHit = winningItem?.key == item.key
                    Surface(
                      shape = RoundedCornerShape(12.dp),
                      color = if (isHit) Color(0xDD14532D) else if (stakeAmt > 0L) Color(item.colorHex).copy(alpha = 0.9f) else Color(0xCC0D1324),
                      border = BorderStroke(if (stakeAmt > 0L || isHit) 2.dp else 0.8.dp, if (isHit) ArcadePalette.OnlineGreen else if (stakeAmt > 0L) ArcadePalette.GoldBright else accent.copy(alpha = 0.35f)),
                      modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 72.dp)
                        .clickable(enabled = canSelect) {
                          betError = null
                          val baseMap = if (allowMultiSelect) pendingBets else emptyMap()
                          val cur = baseMap[item.key] ?: 0L
                          val proposedTotal = baseMap.values.sum() + selectedChip
                          if (repository != null && walletBalance < proposedTotal) {
                            betError = "Insufficient balance (${LivoGameBettingChips.formatFull(walletBalance)} coins)."
                            return@clickable
                          }
                          sound.playClick()
                          pendingBets = baseMap + (item.key to (cur + selectedChip))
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
                        Text(
                          text = if (stakeAmt > 0L) LivoGameBettingChips.formatShort(stakeAmt) else item.multiplierLabel,
                          color = if (stakeAmt > 0L) ArcadePalette.OnlineGreen else ArcadePalette.GoldBright,
                          fontSize = 9.5.sp,
                          fontWeight = FontWeight.Black
                        )
                      }
                    }
                  }
                }
              }

              BetSlipAndConfirmBar(
                bets = pendingBets,
                labelResolver = { k -> selectionChoices.firstOrNull { it.key == k }?.name ?: k },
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
                    val res = repository.gameWalletEngine.placeGameBet(currentUser.id, gameId.id, rId, slip)
                    isSubmittingBet = false
                    res.onSuccess { receipt ->
                      confirmedBetTxId = receipt.txId
                      confirmedRoundId = rId
                      lastSettlementStake = receipt.totalAmount
                      lastRoundBets = slip
                      repo.joinAndPredict(gameId, roomScopeId, currentUser, slip.keys.toList())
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
