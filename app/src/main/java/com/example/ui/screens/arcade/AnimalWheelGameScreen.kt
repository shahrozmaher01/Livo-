package com.example.ui.screens.arcade

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.arcade.ArcadeGameId
import com.example.data.arcade.ArcadeRoundPhase
import com.example.data.arcade.ArcadeSoundManager
import com.example.data.arcade.LivoAnimalWheelCatalog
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
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class AnimalWheelStage {
  SPLASH,
  LOADING,
  GAME
}

private data class AnimalBasketSlot(
  val catalogIndex: Int,
  val key: String,
  val name: String,
  val emoji: String,
  val multiplierLabel: String,
  val angleDeg: Double
)

private val ANIMAL_BASKETS = listOf(
  AnimalBasketSlot(0, "chicken", "Chicken", "🐓", "X45", -90.0),
  AnimalBasketSlot(1, "bull", "Cow", "🐮", "X25", -45.0),
  AnimalBasketSlot(2, "crab", "Crab", "🦀", "X15", 0.0),
  AnimalBasketSlot(3, "fish", "Fish", "🐟", "X10", 45.0),
  AnimalBasketSlot(4, "rabbit", "Carrot", "🥕", "X5", 90.0),
  AnimalBasketSlot(5, "cat", "Tomato", "🍅", "X5", 135.0),
  AnimalBasketSlot(6, "fox", "Corn", "🌽", "X5", 180.0),
  AnimalBasketSlot(7, "bird", "Chili", "🌶️", "X5", -135.0)
)

private val SALAD_KEYS = listOf("rabbit", "cat", "fox", "bird")
private val PIZZA_KEYS = listOf("chicken", "bull", "crab", "fish")
private val ANIMAL_CHIPS = listOf(50_000L to "50K", 100_000L to "100K", 500_000L to "500K", 1_000_000L to "1M", 5_000_000L to "5M")

private fun animalMultiplierFor(key: String): Long = when (key) {
  "chicken" -> 45L
  "bull" -> 25L
  "crab" -> 15L
  "fish" -> 10L
  else -> 5L
}

/**
 * Animal (Greedy Cat 2 style) 3-stage game:
 * Stage 1 (Pick 1): Black splash with Greedy Cat 2 logo
 * Stage 2 (Pick 2): Sky-blue Ferris wheel & white cat loading with paw progress bar
 * Stage 3 (Pick 3): Interactive 8-basket Ferris wheel, SALAD/PIZZA combos, TOP 5, AUTO & real wallet
 */
@Composable
fun AnimalWheelGameScreen(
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
  val config = configs[ArcadeGameId.ANIMAL_WHEEL.id] ?: repo.configFor(ArcadeGameId.ANIMAL_WHEEL)
  val isConnected by repo.isConnected.collectAsState()
  val round by repo.observeRound(ArcadeGameId.ANIMAL_WHEEL, roomScopeId).collectAsState()
  val roundHistory by repo.observeHistory(ArcadeGameId.ANIMAL_WHEEL).collectAsState()
  val leaderboard by repo.observeLeaderboard(ArcadeGameId.ANIMAL_WHEEL).collectAsState()
  val playerHistory by repo.observePlayerHistory(ArcadeGameId.ANIMAL_WHEEL, userId).collectAsState()
  val sfxOn by sound.sfxEnabled.collectAsState()

  var stage by remember { mutableStateOf(AnimalWheelStage.GAME) }
  var showHistory by remember { mutableStateOf(false) }
  var showLeaderboard by remember { mutableStateOf(false) }
  var showHelp by remember { mutableStateOf(false) }
  var showWinnersPopup by remember { mutableStateOf(false) }
  var lastRoundStake by remember { mutableLongStateOf(0L) }
  var lastRoundWin by remember { mutableLongStateOf(0L) }
  var selectedChip by remember { mutableLongStateOf(ANIMAL_CHIPS.first().first) }
  var placedBets by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
  var lastRoundBets by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
  var confirmedTxList by remember { mutableStateOf<List<Pair<String, Map<String, Long>>>>(emptyList()) }
  var settledRoundId by remember { mutableStateOf<String?>(null) }
  var isSubmitting by remember { mutableStateOf(false) }
  var autoPlay by remember { mutableStateOf(false) }
  var statusToast by remember { mutableStateOf<String?>(null) }
  var highlightIdx by remember { mutableIntStateOf(0) }
  var remainingSec by remember { mutableIntStateOf(config.countdownSeconds) }

  LaunchedEffect(repository, userId) {
    if (repository != null && userId.isNotBlank()) {
      repository.gameWalletEngine.reconcilePendingGameBets(userId)
    }
  }

  LaunchedEffect(round.roundId) {
    if (placedBets.isNotEmpty()) lastRoundBets = placedBets
    placedBets = emptyMap()
    confirmedTxList = emptyList()
    settledRoundId = null
    showWinnersPopup = false
    lastRoundStake = 0L
    lastRoundWin = 0L
    if (stage == AnimalWheelStage.GAME) sound.playRoundStart()
    // Auto play automatically replays last round's slip if enabled
    if (autoPlay && lastRoundBets.isNotEmpty() && repository != null && currentUser != null && stage == AnimalWheelStage.GAME) {
      val total = lastRoundBets.values.sum()
      if (walletBalance >= total) {
        val snap = lastRoundBets
        val rId = round.roundId
        val res = repository.gameWalletEngine.placeGameBet(currentUser.id, ArcadeGameId.ANIMAL_WHEEL.id, rId, snap)
        res.onSuccess { receipt ->
          placedBets = snap
          confirmedTxList = listOf(receipt.txId to snap)
          repo.joinAndPredict(ArcadeGameId.ANIMAL_WHEEL, roomScopeId, currentUser, snap.keys.toList())
        }
      }
    }
  }

  LaunchedEffect(round.roundId, round.phase, round.phaseEndsAtMs, config.isEnabled, config.maintenanceMode) {
    if (!config.isEnabled || config.maintenanceMode) return@LaunchedEffect
    while (true) {
      val remMs = round.phaseEndsAtMs - System.currentTimeMillis()
      val newSec = ((remMs + 999L) / 1000L).toInt().coerceAtLeast(0)
      if (newSec != remainingSec && round.phase == ArcadeRoundPhase.PREPARING && newSec in 1..5 && stage == AnimalWheelStage.GAME) {
        sound.playCountdownTick()
      }
      remainingSec = newSec
      if (remMs <= 0L) {
        val next = repo.tickOrAdvanceRound(ArcadeGameId.ANIMAL_WHEEL, roomScopeId, currentUser)
        if (next.phase == ArcadeRoundPhase.SPINNING && stage == AnimalWheelStage.GAME) sound.playWheelTick()
        break
      }
      delay(250)
    }
  }

  // Smooth clockwise highlight chase during SPINNING
  val targetIdx = round.resultIndex.coerceIn(0, ANIMAL_BASKETS.lastIndex)
  LaunchedEffect(round.roundId, round.phase, targetIdx) {
    if (round.phase == ArcadeRoundPhase.SPINNING) {
      val totalSteps = ANIMAL_BASKETS.size * 3 + ((targetIdx - highlightIdx + ANIMAL_BASKETS.size) % ANIMAL_BASKETS.size)
      for (step in 1..totalSteps) {
        highlightIdx = (highlightIdx + 1) % ANIMAL_BASKETS.size
        delay(if (step < totalSteps - 5) 85L else 170L)
      }
      highlightIdx = targetIdx
    } else if (round.phase == ArcadeRoundPhase.RESULT) {
      highlightIdx = targetIdx
    }
  }

  // Settle real wallet payout on RESULT
  LaunchedEffect(round.phase, round.roundId, targetIdx) {
    if (round.phase == ArcadeRoundPhase.RESULT && settledRoundId != round.roundId) {
      settledRoundId = round.roundId
      val winner = ANIMAL_BASKETS.getOrNull(targetIdx) ?: ANIMAL_BASKETS.first()
      var totalWin = 0L
      var totalStake = 0L
      if (confirmedTxList.isNotEmpty() && repository != null && userId.isNotBlank()) {
        confirmedTxList.forEach { (txId, slip) ->
          val stake = slip.values.sum()
          val won = (slip[winner.key] ?: 0L) * animalMultiplierFor(winner.key)
          totalWin += won
          totalStake += stake
          repository.gameWalletEngine.settleGamePayout(
            userId = userId,
            betTxId = txId,
            gameId = ArcadeGameId.ANIMAL_WHEEL.id,
            roundId = round.roundId,
            stakeAmount = stake,
            wonAmount = won,
            isWin = won > 0L,
            summary = "${winner.name} (${winner.multiplierLabel})"
          )
        }
        statusToast = if (totalWin > 0L) "WON +${LivoGameBettingChips.formatShort(totalWin)} on ${winner.name}!" else "${winner.emoji} ${winner.name} landed"
        if (totalWin > 0L) sound.playWinFanfare() else sound.playRoundEnd()
      }
      lastRoundStake = totalStake
      lastRoundWin = totalWin
      showWinnersPopup = true
    }
  }

  if (statusToast != null) {
    LaunchedEffect(statusToast) {
      delay(2200L)
      statusToast = null
    }
  }

  fun placeKeysBet(keys: List<String>) {
    if (round.phase != ArcadeRoundPhase.PREPARING || isSubmitting) return
    if (repository == null || currentUser == null) {
      statusToast = "Sign in to play with real coins"
      return
    }
    val totalNeeded = selectedChip * keys.size
    if (walletBalance < totalNeeded) {
      statusToast = "Insufficient balance (${LivoGameBettingChips.formatShort(walletBalance)})"
      return
    }
    isSubmitting = true
    val slip = keys.associateWith { selectedChip }
    val rId = round.roundId
    scope.launch {
      val res = repository.gameWalletEngine.placeGameBet(currentUser.id, ArcadeGameId.ANIMAL_WHEEL.id, rId, slip)
      isSubmitting = false
      res.onSuccess { receipt ->
        val merged = placedBets.toMutableMap()
        slip.forEach { (k, v) -> merged[k] = (merged[k] ?: 0L) + v }
        placedBets = merged
        lastRoundBets = merged
        confirmedTxList = confirmedTxList + (receipt.txId to slip)
        repo.joinAndPredict(ArcadeGameId.ANIMAL_WHEEL, roomScopeId, currentUser, merged.keys.toList())
        sound.playClick()
      }.onFailure { err ->
        statusToast = err.message ?: "Unable to place bet"
      }
    }
  }

  if (!config.isEnabled || config.maintenanceMode) {
    ArcadeMaintenanceView(
      displayName = config.displayName,
      message = if (config.maintenanceMode) "${config.displayName} is under maintenance." else "Game disabled.",
      onBack = onBack
    )
    return
  }

  when (stage) {
    AnimalWheelStage.SPLASH -> {
      GameStageImageSplash(
        drawableRes = R.drawable.animal_stage1_splash,
        contentDescription = "Greedy Cat 2 Splash",
        backgroundColor = Color.Black,
        contentScale = ContentScale.Fit,
        durationMs = 1200L,
        testTag = "animal_stage_one",
        onComplete = { stage = AnimalWheelStage.LOADING }
      )
    }

    AnimalWheelStage.LOADING -> {
      GameStageImageLoading(
        drawableRes = R.drawable.animal_stage2_loading,
        contentDescription = "Greedy Cat 2 Loading",
        backgroundColor = Color(0xFFDDA15E),
        trackColor = Color(0xFFD8844A),
        trackBorderColor = Color(0xFF7C3F19),
        fillBrush = Brush.horizontalGradient(listOf(Color(0xFFF3722C), Color(0xFFF9C74F))),
        labelColor = Color(0xFF2B180A),
        labelFormat = { "$it%" },
        showPawKnob = true,
        versionText = "version:986fb5a",
        versionColor = Color.White,
        bottomOffsetDp = 42.dp,
        bottomMaskHeightDp = 110.dp,
        bottomMaskBrush = Brush.verticalGradient(listOf(Color.Transparent, Color(0xFFE6AC72).copy(alpha = 0.88f), Color(0xFFD89D60))),
        testTag = "animal_stage_two",
        onComplete = { stage = AnimalWheelStage.GAME }
      )
    }

    AnimalWheelStage.GAME -> {
      val topRankUser = leaderboard.firstOrNull()
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(listOf(Color(0xFF76D1FF), Color(0xFF9BE1FF), Color(0xFF7ACBF7)))
          )
          .testTag("arcade_wheel_${ArcadeGameId.ANIMAL_WHEEL.id}")
      ) {
        Column(modifier = Modifier.fillMaxSize()) {
          // TOP BAR matching Pick 3
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp)
          ) {
            GameRoundHudButton(
              icon = Icons.AutoMirrored.Filled.Reply,
              contentDescription = "Back",
              outerBrush = Brush.verticalGradient(listOf(Color(0xFFFFF3E0), Color(0xFFD69A64))),
              innerBrush = Brush.verticalGradient(listOf(Color(0xFFF1B87D), Color(0xFFC98249))),
              iconTint = Color.White,
              testTag = "animal_back_button",
              onClick = onBack
            )
            GameRoundHudButton(
              icon = Icons.Default.FormatListBulleted,
              contentDescription = "History",
              outerBrush = Brush.verticalGradient(listOf(Color(0xFFFFF3E0), Color(0xFFD69A64))),
              innerBrush = Brush.verticalGradient(listOf(Color(0xFFF1B87D), Color(0xFFC98249))),
              iconTint = Color.White,
              onClick = { showHistory = true }
            )
            GameRoundHudButton(
              icon = if (sfxOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
              contentDescription = "Sound",
              outerBrush = Brush.verticalGradient(listOf(Color(0xFFFFF3E0), Color(0xFFD69A64))),
              innerBrush = Brush.verticalGradient(listOf(Color(0xFFF1B87D), Color(0xFFC98249))),
              iconTint = Color.White,
              onClick = { sound.toggleSfx() }
            )
            Spacer(modifier = Modifier.weight(1f))
            CompactCoinBalancePill(
              balance = walletBalance,
              pillBackground = Color(0xFFFFE5B8),
              borderColor = Color(0xFF9E5A28),
              textColor = Color(0xFF5D2E0A),
              onAddClick = { statusToast = "Wallet balance: ${LivoGameBettingChips.formatFull(walletBalance)}" }
            )
          }

          // MIDDLE WHEEL AREA with Players / Today Rank / Ping / Result Strip
          Box(
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth()
          ) {
            // Left: Players + TODAY RANK
            Column(
              verticalArrangement = Arrangement.spacedBy(8.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 8.dp, top = 4.dp)
            ) {
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFFFE4B5),
                border = BorderStroke(1.5.dp, Color(0xFF7B441C)),
                modifier = Modifier
                  .minimumInteractiveComponentSize()
                  .clickable { showLeaderboard = true }
              ) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                  Icon(Icons.Default.Group, contentDescription = "Players", tint = Color(0xFF8B4513), modifier = Modifier.size(18.dp))
                  Text("Players", color = Color(0xFF4A250A), fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                }
              }

              Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFFFF8D6),
                border = BorderStroke(2.dp, Color(0xFF8B5A2B)),
                modifier = Modifier
                  .width(62.dp)
                  .clickable { showLeaderboard = true }
              ) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp)
                ) {
                  Text("👑", fontSize = 14.sp)
                  UserAvatar(
                    photoUrl = topRankUser?.avatarUrl.orEmpty(),
                    size = 34.dp
                  )
                  Spacer(modifier = Modifier.height(2.dp))
                  Text(
                    text = "TODAY\nRANK",
                    color = Color(0xFF5D2E0A),
                    fontSize = 8.5.sp,
                    lineHeight = 9.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center
                  )
                }
              }
            }

            // Right: Ping + Vertical Result Strip
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 6.dp, top = 4.dp)
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.Wifi, contentDescription = "Ping", tint = if (isConnected) Color(0xFF16A34A) else Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                Text(if (isConnected) "42ms" else "OFF", color = Color(0xFF14532D), fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
              }
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFFFFD8A8),
                border = BorderStroke(1.2.dp, Color(0xFF7B441C))
              ) {
                Text(
                  text = "Result",
                  color = Color(0xFF5D2E0A),
                  fontSize = 9.sp,
                  fontWeight = FontWeight.ExtraBold,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
              }
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFE6C5A2).copy(alpha = 0.94f),
                border = BorderStroke(1.5.dp, Color(0xFF6F3C16))
              ) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                  modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                ) {
                  val historySlice = roundHistory.take(5)
                  if (historySlice.isEmpty()) {
                    ANIMAL_BASKETS.take(5).forEach { slot ->
                      Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(30.dp).clip(CircleShape).background(Color(0xFFFFF5E1)).border(1.dp, Color(0xFF8B5A2B), CircleShape)
                      ) {
                        Text(slot.emoji, fontSize = 15.sp)
                      }
                    }
                  } else {
                    historySlice.forEachIndexed { idx, item ->
                      val emoji = ANIMAL_BASKETS.firstOrNull { it.key == item.resultKey }?.emoji ?: "🐾"
                      Box(contentAlignment = Alignment.BottomCenter) {
                        Box(
                          contentAlignment = Alignment.Center,
                          modifier = Modifier.size(30.dp).clip(CircleShape).background(Color(0xFFFFF5E1)).border(1.dp, Color(0xFF8B5A2B), CircleShape)
                        ) {
                          Text(emoji, fontSize = 15.sp)
                        }
                        if (idx == 0) {
                          Box(
                            modifier = Modifier
                              .offset(y = 3.dp)
                              .clip(RoundedCornerShape(4.dp))
                              .background(Color(0xFF1F2937))
                              .padding(horizontal = 3.dp)
                          ) {
                            Text("NEW", color = Color.White, fontSize = 6.5.sp, fontWeight = FontWeight.Black)
                          }
                        }
                      }
                    }
                  }
                }
              }
            }

            // Center: 8-Basket Wooden Ferris Wheel + Fluffy White Cat Center Hub
            BoxWithConstraints(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.76f)
                .height(312.dp)
            ) {
              val wheelSize = minOf(maxWidth, maxHeight)
              val radiusDp = wheelSize * 0.375f
              val basketSize = 62.dp

              // Wooden Ferris Wheel Spokes & A-frame Legs
              Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val r = radiusDp.toPx()
                // A-frame wooden legs
                drawLine(Color(0xFFD69F6E), Offset(cx - r * 0.25f, cy), Offset(cx - r * 0.62f, size.height), strokeWidth = 24f)
                drawLine(Color(0xFFD69F6E), Offset(cx + r * 0.25f, cy), Offset(cx + r * 0.62f, size.height), strokeWidth = 24f)
                drawLine(Color(0xFF8B5A2B), Offset(cx - r * 0.25f, cy), Offset(cx - r * 0.62f, size.height), strokeWidth = 3f)
                drawLine(Color(0xFF8B5A2B), Offset(cx + r * 0.25f, cy), Offset(cx + r * 0.62f, size.height), strokeWidth = 3f)
                // Rim
                drawCircle(Color(0xFF7B441C), radius = r, center = Offset(cx, cy), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 16f))
                drawCircle(Color(0xFFE7B98A), radius = r, center = Offset(cx, cy), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 10f))
                // 8 Spokes
                ANIMAL_BASKETS.forEach { slot ->
                  val rad = slot.angleDeg * PI / 180.0
                  drawLine(
                    Color(0xFF8B5A2B),
                    start = Offset(cx, cy),
                    end = Offset(cx + (cos(rad) * r).toFloat(), cy + (sin(rad) * r).toFloat()),
                    strokeWidth = 8f
                  )
                  drawLine(
                    Color(0xFFF3C89B),
                    start = Offset(cx, cy),
                    end = Offset(cx + (cos(rad) * r).toFloat(), cy + (sin(rad) * r).toFloat()),
                    strokeWidth = 4f
                  )
                }
              }

              // Center Fluffy Cat Hub with Live SELECT TIME / Countdown
              Surface(
                shape = CircleShape,
                color = Color(0xFFFFF5E1),
                border = BorderStroke(3.dp, Color(0xFF6F3C16)),
                modifier = Modifier.size(96.dp).shadow(6.dp, CircleShape)
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Image(
                    painter = painterResource(id = R.drawable.animal_cat_mascot),
                    contentDescription = "Greedy Cat",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                  )
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                      .align(Alignment.BottomCenter)
                      .fillMaxWidth()
                      .background(Color(0xEBFFF3D6))
                      .padding(vertical = 3.dp)
                  ) {
                    Text(
                      text = when (round.phase) {
                        ArcadeRoundPhase.PREPARING -> "SELECT ${remainingSec}s"
                        ArcadeRoundPhase.SPINNING -> "SPINNING"
                        ArcadeRoundPhase.RESULT -> ANIMAL_BASKETS[targetIdx].name.uppercase()
                        else -> "WAIT"
                      },
                      color = Color(0xFF5D2E0A),
                      fontSize = 9.sp,
                      fontWeight = FontWeight.Black,
                      maxLines = 1
                    )
                  }
                }
              }

              // 8 Interactive Animal/Veggie Baskets
              ANIMAL_BASKETS.forEachIndexed { idx, slot ->
                val rad = slot.angleDeg * PI / 180.0
                val ox = (cos(rad) * radiusDp.value).dp
                val oy = (sin(rad) * radiusDp.value).dp
                val stake = placedBets[slot.key] ?: 0L
                val isLit = (round.phase == ArcadeRoundPhase.SPINNING || round.phase == ArcadeRoundPhase.RESULT) && idx == highlightIdx
                Surface(
                  shape = CircleShape,
                  color = Color(0xFFFFF9EA),
                  border = BorderStroke(
                    width = if (isLit || stake > 0L) 3.dp else 1.8.dp,
                    color = when {
                      isLit -> Color(0xFFFFD600)
                      stake > 0L -> Color(0xFF16A34A)
                      else -> Color(0xFF6F3C16)
                    }
                  ),
                  modifier = Modifier
                    .offset { IntOffset(ox.roundToPx(), oy.roundToPx()) }
                    .size(basketSize)
                    .shadow(if (isLit) 10.dp else 3.dp, CircleShape)
                    .clickable(enabled = round.phase == ArcadeRoundPhase.PREPARING && !isSubmitting) {
                      placeKeysBet(listOf(slot.key))
                    }
                    .testTag("wheel_pick_${ArcadeGameId.ANIMAL_WHEEL.id}_${slot.key}")
                ) {
                  Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxSize()
                  ) {
                    Text(slot.emoji, fontSize = 23.sp, modifier = Modifier.padding(top = 4.dp))
                    Box(
                      contentAlignment = Alignment.Center,
                      modifier = Modifier
                        .fillMaxWidth()
                        .background(if (stake > 0L) Color(0xFF15803D) else Color(0xFFEB8348))
                        .padding(vertical = 2.dp)
                    ) {
                      Text(
                        text = if (stake > 0L) LivoGameBettingChips.formatShort(stake) else slot.multiplierLabel,
                        color = if (stake > 0L) Color.White else Color(0xFF3E1C04),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1
                      )
                    }
                  }
                }
              }
            }

            // Floating status feedback toast
            androidx.compose.animation.AnimatedVisibility(
              visible = statusToast != null,
              enter = fadeIn(),
              exit = fadeOut(),
              modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
            ) {
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xEE1F2937),
                border = BorderStroke(1.dp, Color(0xFFFFD166))
              ) {
                Text(
                  text = statusToast.orEmpty(),
                  color = Color(0xFFFFE58F),
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
              }
            }
          }

          // SALAD & PIZZA Side Combo Plates + Round ID Bar
          Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = round.phase == ArcadeRoundPhase.PREPARING && !isSubmitting) {
                  placeKeysBet(SALAD_KEYS)
                }
                .padding(4.dp)
                .testTag("animal_salad_combo")
            ) {
              Image(
                painter = painterResource(id = R.drawable.animal_salad_icon),
                contentDescription = "Salad Combo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(width = 62.dp, height = 40.dp).clip(RoundedCornerShape(10.dp)).border(1.2.dp, Color(0xFF6F3C16), RoundedCornerShape(10.dp))
              )
              Text("SALAD", color = Color(0xFF5D2E0A), fontSize = 10.sp, fontWeight = FontWeight.Black)
            }

            Text(
              text = "Round ID: ${round.roundId.takeLast(14)}",
              color = Color(0xFF7B4B2A),
              fontSize = 10.5.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(bottom = 6.dp)
            )

            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = round.phase == ArcadeRoundPhase.PREPARING && !isSubmitting) {
                  placeKeysBet(PIZZA_KEYS)
                }
                .padding(4.dp)
                .testTag("animal_pizza_combo")
            ) {
              Image(
                painter = painterResource(id = R.drawable.animal_pizza_icon),
                contentDescription = "Pizza Combo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(width = 62.dp, height = 40.dp).clip(RoundedCornerShape(10.dp)).border(1.2.dp, Color(0xFF6F3C16), RoundedCornerShape(10.dp))
              )
              Text("PIZZA", color = Color(0xFF5D2E0A), fontSize = 10.sp, fontWeight = FontWeight.Black)
            }
          }

          // BOTTOM ORANGE-CREAM CONSOLE (5 chips + TOP 5 chairs + AUTO button)
          Surface(
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            color = Color(0xFFEB8348),
            border = BorderStroke(2.5.dp, Color(0xFF3E1C04)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
            ) {
              // 5 Chip Boxes: 300, 1K, 5K, 10K, 20K
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                ANIMAL_CHIPS.forEach { (amt, label) ->
                  val isSel = selectedChip == amt
                  Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSel) Color(0xFFFFF7CC) else Color(0xFFFFF9F0),
                    border = BorderStroke(if (isSel) 2.5.dp else 1.5.dp, if (isSel) Color(0xFFFFD600) else Color(0xFF5D2E0A)),
                    modifier = Modifier
                      .weight(1f)
                      .height(62.dp)
                      .clickable {
                        selectedChip = amt
                        sound.playClick()
                      }
                      .testTag("animal_chip_$label")
                  ) {
                    Column(
                      horizontalAlignment = Alignment.CenterHorizontally,
                      verticalArrangement = Arrangement.SpaceBetween,
                      modifier = Modifier.fillMaxSize()
                    ) {
                      Text("🪙", fontSize = 22.sp, modifier = Modifier.padding(top = 6.dp))
                      Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                          .fillMaxWidth()
                          .background(if (isSel) Color(0xFF1F2937) else Color(0xFFFFDF8E))
                          .padding(vertical = 3.dp)
                      ) {
                        Text(
                          text = label,
                          color = if (isSel) Color.White else Color(0xFF3E1C04),
                          fontSize = 11.sp,
                          fontWeight = FontWeight.Black
                        )
                      }
                    }
                  }
                }
              }

              // TOP 5 seats + AUTO button
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = Color(0xFFFFB27D),
                  border = BorderStroke(1.5.dp, Color(0xFF5D2E0A)),
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clickable { showLeaderboard = true }
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(horizontal = 8.dp)
                  ) {
                    Box(
                      modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFFEF4444)).padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                      Text("TOP 5", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
                    }
                    repeat(5) { idx ->
                      val entry = leaderboard.getOrNull(idx)
                      Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                          .weight(1f)
                          .height(32.dp)
                          .clip(RoundedCornerShape(6.dp))
                          .background(Color(0xFFFFEAD2))
                          .border(1.dp, Color(0xFF8B5A2B), RoundedCornerShape(6.dp))
                      ) {
                        if (entry != null) {
                          UserAvatar(photoUrl = entry.avatarUrl, size = 24.dp)
                        } else {
                          Text("🪑", fontSize = 13.sp)
                        }
                      }
                    }
                  }
                }

                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = if (autoPlay) Color(0xFF22C55E) else Color(0xFFFFF8D6),
                  border = BorderStroke(2.dp, Color(0xFF3E1C04)),
                  modifier = Modifier
                    .width(92.dp)
                    .height(48.dp)
                    .clickable {
                      autoPlay = !autoPlay
                      statusToast = if (autoPlay) "AUTO PLAY ON" else "AUTO PLAY OFF"
                      sound.playClick()
                    }
                    .testTag("animal_auto_button")
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Text(
                      text = if (autoPlay) "AUTO ON" else "AUTO",
                      color = if (autoPlay) Color.White else Color(0xFF3E1C04),
                      fontSize = 14.sp,
                      fontWeight = FontWeight.Black
                    )
                  }
                }
              }
            }
          }
        }
        val animalWinners = remember(round.roundId, leaderboard, currentUser, lastRoundStake, lastRoundWin) {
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
          winners = animalWinners,
          currentUser = currentUser,
          myBetAmount = lastRoundStake,
          myWinAmount = lastRoundWin,
          onDismiss = { showWinnersPopup = false }
        )
      }
    }
  }

  if (showHistory) ArcadeHistoryDialog(config.displayName, roundHistory, playerHistory) { showHistory = false }
  if (showLeaderboard) ArcadeLeaderboardDialog(config.displayName, leaderboard, topLimit = 5) { showLeaderboard = false }
  if (showHelp) {
    ArcadeHelpDialog(
      title = "Greedy Cat 2 • Animal Wheel",
      rules = listOf(
        "Tap any basket (X5 to X45) or SALAD/PIZZA combo to place chips from your real wallet.",
        "When countdown ends, the wheel spins and settles exact winnings automatically.",
        "Toggle AUTO to repeat your previous slip each round automatically."
      )
    ) { showHelp = false }
  }
}
