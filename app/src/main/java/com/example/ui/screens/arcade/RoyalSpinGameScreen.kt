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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicOff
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
import androidx.compose.ui.graphics.drawscope.Stroke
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

private enum class RoyalSpinStage {
  SPLASH,
  LOADING,
  GAME
}

private data class LionBasketSlot(
  val key: String,
  val name: String,
  val emoji: String,
  val multLabel: String,
  val mult: Long,
  val angleDeg: Double
)

private val LION_BASKETS = listOf(
  LionBasketSlot("crown", "Chicken", "🍗", "X45", 45L, -90.0),
  LionBasketSlot("gem", "Octopus", "🐙", "X25", 25L, -45.0),
  LionBasketSlot("chalice", "Fish", "🐟", "X15", 15L, 0.0),
  LionBasketSlot("harp", "Steak", "🥩", "X10", 10L, 45.0),
  LionBasketSlot("compass", "Grapes", "🍇", "X5", 5L, 90.0),
  LionBasketSlot("lantern", "Lettuce", "🥬", "X5", 5L, 135.0),
  LionBasketSlot("feather", "Corn", "🌽", "X5", 5L, 180.0),
  LionBasketSlot("shield", "Strawberry", "🍓", "X5", 5L, -135.0)
)

private val LION_SALAD_KEYS = listOf("compass", "lantern", "feather", "shield")
private val LION_PIZZA_KEYS = listOf("crown", "gem", "chalice", "harp")
private val LION_CHIPS = listOf(
  Triple(50_000L, "50K", Color(0xFFD99B26)),
  Triple(100_000L, "100K", Color(0xFFE15D8C)),
  Triple(500_000L, "500K", Color(0xFFDB4E82)),
  Triple(1_000_000L, "1M", Color(0xFF9333EA)),
  Triple(5_000_000L, "5M", Color(0xFFD43F75))
)

/**
 * Royal Spin (Lion Greedy style) 3-stage exact redesign:
 * Stage 1 (Pick 11): Sunny Arabian palace splash with lion cub, 18+ badge, Lion Greedy logo
 * Stage 2 (Pick 12): Same sunny palace with green glowing progress bar & version
 * Stage 3 (Pick 13): Teal sky, golden dome Ferris wheel around lion cub stopwatch, salad/pizza,
 *                    terracotta bottom console, dome chips, Today's Revenue & bright green Auto Play
 */
@Composable
fun RoyalSpinGameScreen(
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
  val config = configs[ArcadeGameId.ROYAL_SPIN.id] ?: repo.configFor(ArcadeGameId.ROYAL_SPIN)
  val isConnected by repo.isConnected.collectAsState()
  val round by repo.observeRound(ArcadeGameId.ROYAL_SPIN, roomScopeId).collectAsState()
  val roundHistory by repo.observeHistory(ArcadeGameId.ROYAL_SPIN).collectAsState()
  val leaderboard by repo.observeLeaderboard(ArcadeGameId.ROYAL_SPIN).collectAsState()
  val playerHistory by repo.observePlayerHistory(ArcadeGameId.ROYAL_SPIN, userId).collectAsState()
  val musicOn by sound.musicEnabled.collectAsState()

  var stage by remember { mutableStateOf(RoyalSpinStage.GAME) }
  var showHistory by remember { mutableStateOf(false) }
  var showHelp by remember { mutableStateOf(false) }
  var showWinnersPopup by remember { mutableStateOf(false) }
  var lastRoundStake by remember { mutableLongStateOf(0L) }
  var lastRoundWin by remember { mutableLongStateOf(0L) }
  var selectedChip by remember { mutableLongStateOf(LION_CHIPS.first().first) }
  var placedBets by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
  var lastRoundBets by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
  var txList by remember { mutableStateOf<List<Pair<String, Map<String, Long>>>>(emptyList()) }
  var settledRoundId by remember { mutableStateOf<String?>(null) }
  var autoPlay by remember { mutableStateOf(false) }
  var todayRevenue by remember { mutableLongStateOf(0L) }
  var isSubmitting by remember { mutableStateOf(false) }
  var statusToast by remember { mutableStateOf<String?>(null) }
  var highlightIdx by remember { mutableIntStateOf(0) }
  var remainingSec by remember { mutableIntStateOf(config.countdownSeconds) }

  LaunchedEffect(round.roundId) {
    if (placedBets.isNotEmpty()) lastRoundBets = placedBets
    placedBets = emptyMap()
    txList = emptyList()
    settledRoundId = null
    showWinnersPopup = false
    lastRoundStake = 0L
    lastRoundWin = 0L
    if (autoPlay && lastRoundBets.isNotEmpty() && repository != null && currentUser != null && stage == RoyalSpinStage.GAME) {
      val total = lastRoundBets.values.sum()
      if (walletBalance >= total) {
        val snap = lastRoundBets
        val res = repository.gameWalletEngine.placeGameBet(currentUser.id, ArcadeGameId.ROYAL_SPIN.id, round.roundId, snap)
        res.onSuccess { receipt ->
          placedBets = snap
          txList = listOf(receipt.txId to snap)
          repo.joinAndPredict(ArcadeGameId.ROYAL_SPIN, roomScopeId, currentUser, snap.keys.toList())
        }
      }
    }
  }

  LaunchedEffect(round.roundId, round.phase, round.phaseEndsAtMs, config.isEnabled, config.maintenanceMode) {
    if (!config.isEnabled || config.maintenanceMode) return@LaunchedEffect
    while (true) {
      val remMs = round.phaseEndsAtMs - System.currentTimeMillis()
      val newSec = ((remMs + 999L) / 1000L).toInt().coerceAtLeast(0)
      remainingSec = newSec
      if (remMs <= 0L) {
        repo.tickOrAdvanceRound(ArcadeGameId.ROYAL_SPIN, roomScopeId, currentUser)
        break
      }
      delay(250)
    }
  }

  val targetIdx = round.resultIndex.coerceIn(0, LION_BASKETS.lastIndex)
  LaunchedEffect(round.roundId, round.phase, targetIdx) {
    if (round.phase == ArcadeRoundPhase.SPINNING) {
      val steps = LION_BASKETS.size * 3 + ((targetIdx - highlightIdx + LION_BASKETS.size) % LION_BASKETS.size)
      for (i in 1..steps) {
        highlightIdx = (highlightIdx + 1) % LION_BASKETS.size
        delay(if (i < steps - 5) 85L else 170L)
      }
      highlightIdx = targetIdx
    } else if (round.phase == ArcadeRoundPhase.RESULT) {
      highlightIdx = targetIdx
    }
  }

  LaunchedEffect(round.phase, round.roundId, targetIdx) {
    if (round.phase == ArcadeRoundPhase.RESULT && settledRoundId != round.roundId) {
      settledRoundId = round.roundId
      val winner = LION_BASKETS[targetIdx]
      var totalWin = 0L
      var totalStake = 0L
      if (txList.isNotEmpty() && repository != null && userId.isNotBlank()) {
        txList.forEach { (txId, slip) ->
          val stake = slip.values.sum()
          val won = (slip[winner.key] ?: 0L) * winner.mult
          totalStake += stake
          totalWin += won
          repository.gameWalletEngine.settleGamePayout(
            userId = userId,
            betTxId = txId,
            gameId = ArcadeGameId.ROYAL_SPIN.id,
            roundId = round.roundId,
            stakeAmount = stake,
            wonAmount = won,
            isWin = won > 0L,
            summary = "${winner.name} (${winner.multLabel})"
          )
        }
        todayRevenue += totalWin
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
      statusToast = "Sign in to bet with real coins"
      return
    }
    val total = selectedChip * keys.size
    if (walletBalance < total) {
      statusToast = "Insufficient balance"
      return
    }
    isSubmitting = true
    val slip = keys.associateWith { selectedChip }
    scope.launch {
      val res = repository.gameWalletEngine.placeGameBet(currentUser.id, ArcadeGameId.ROYAL_SPIN.id, round.roundId, slip)
      isSubmitting = false
      res.onSuccess { receipt ->
        val m = placedBets.toMutableMap()
        slip.forEach { (k, v) -> m[k] = (m[k] ?: 0L) + v }
        placedBets = m
        lastRoundBets = m
        txList = txList + (receipt.txId to slip)
        repo.joinAndPredict(ArcadeGameId.ROYAL_SPIN, roomScopeId, currentUser, m.keys.toList())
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
    RoyalSpinStage.SPLASH -> {
      GameStageImageSplash(
        drawableRes = R.drawable.royalspin_stage1_splash,
        contentDescription = "Lion Greedy Splash",
        backgroundColor = Color(0xFF1D9BF0),
        durationMs = 1100L,
        testTag = "royal_spin_stage_one",
        onComplete = { stage = RoyalSpinStage.LOADING }
      )
    }

    RoyalSpinStage.LOADING -> {
      GameStageImageLoading(
        drawableRes = R.drawable.royalspin_stage2_loading,
        contentDescription = "Lion Greedy Loading",
        backgroundColor = Color(0xFF39A0ED),
        trackColor = Color(0xFF0A4D18),
        trackBorderColor = Color(0xFFFCD34D),
        fillBrush = Brush.horizontalGradient(listOf(Color(0xFF22C55E), Color(0xFF84CC16))),
        labelColor = Color.White,
        labelFormat = { "Loading $it%" },
        versionText = "Ver:26.12.1042",
        versionColor = Color(0xFF1F2937),
        bottomOffsetDp = 42.dp,
        bottomMaskHeightDp = 120.dp,
        bottomMaskBrush = Brush.verticalGradient(listOf(Color.Transparent, Color(0xAA4D96FF), Color(0xCC2563EB))),
        testTag = "royal_spin_stage_two",
        onComplete = { stage = RoyalSpinStage.GAME }
      )
    }

    RoyalSpinStage.GAME -> {
      val tealBtnOuter = Brush.verticalGradient(listOf(Color(0xFF7DD3FC), Color(0xFF0284C7)))
      val tealBtnInner = Brush.verticalGradient(listOf(Color(0xFF38BDF8), Color(0xFF0369A1)))

      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Brush.verticalGradient(listOf(Color(0xFF0288A7), Color(0xFF00B4D8), Color(0xFF06B6D4))))
          .testTag("arcade_wheel_${ArcadeGameId.ROYAL_SPIN.id}")
      ) {
        Column(modifier = Modifier.fillMaxSize()) {
          // TOP BAR matching Pick 13
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)
          ) {
            GameRoundHudButton(
              icon = Icons.AutoMirrored.Filled.HelpOutline,
              contentDescription = "Help",
              outerBrush = tealBtnOuter,
              innerBrush = tealBtnInner,
              visualSize = 36.dp,
              onClick = { showHelp = true }
            )
            Text(
              text = "Round:${round.roundId.takeLast(4)}",
              color = Color(0xFF062C3B),
              fontSize = 13.sp,
              fontWeight = FontWeight.Black
            )
            Spacer(modifier = Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.Wifi, contentDescription = "Ping", tint = Color(0xFF86EFAC), modifier = Modifier.size(16.dp))
              Text(if (isConnected) "32ms" else "OFF", color = Color(0xFF86EFAC), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            GameRoundHudButton(
              icon = if (musicOn) Icons.Default.MusicNote else Icons.Default.MusicOff,
              contentDescription = "Music",
              outerBrush = tealBtnOuter,
              innerBrush = tealBtnInner,
              visualSize = 36.dp,
              onClick = { sound.toggleMusic() }
            )
            GameRoundHudButton(
              icon = Icons.Default.Close,
              contentDescription = "Close",
              outerBrush = tealBtnOuter,
              innerBrush = tealBtnInner,
              visualSize = 36.dp,
              testTag = "royal_spin_back_button",
              onClick = onBack
            )
          }

          // MAIN AREA: results (left) | Lion dome wheel (center) | MyHistory (right)
          Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            // Left vertical results strip
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier.align(Alignment.TopStart).padding(start = 6.dp, top = 6.dp)
            ) {
              Text("results", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
              Spacer(modifier = Modifier.height(2.dp))
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0x66064E63),
                border = BorderStroke(1.dp, Color(0x88E0F2FE))
              ) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                  modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                ) {
                  val slice = roundHistory.take(6)
                  val fallbackEmojis = listOf("🌽", "🥬", "🥬", "🍇", "🌽", "🍓")
                  for (idx in 0 until 6) {
                    val emo = slice.getOrNull(idx)?.let { h ->
                      LION_BASKETS.firstOrNull { it.key == h.resultKey }?.emoji
                    } ?: fallbackEmojis[idx]
                    Box(contentAlignment = Alignment.TopCenter) {
                      Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(28.dp).clip(CircleShape).background(Color(0xFFFEF9C3)).border(1.dp, Color(0xFFD97706), CircleShape)
                      ) {
                        Text(emo, fontSize = 14.sp)
                      }
                      if (idx == 0) {
                        Box(
                          modifier = Modifier.offset(y = (-5).dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF1F2937)).padding(horizontal = 3.dp)
                        ) {
                          Text("NEW", color = Color(0xFFFDE047), fontSize = 6.sp, fontWeight = FontWeight.Black)
                        }
                      }
                    }
                  }
                }
              }
            }

            // Right MyHistory button
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 8.dp, top = 12.dp)
                .minimumInteractiveComponentSize()
                .clickable { showHistory = true }
                .testTag("royal_spin_history_button")
            ) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFFEF3C7),
                border = BorderStroke(1.5.dp, Color(0xFFD97706))
              ) {
                Icon(Icons.Default.History, contentDescription = "MyHistory", tint = Color(0xFF92400E), modifier = Modifier.padding(8.dp).size(22.dp))
              }
              Text("MyHistory", color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold)
            }

            // Center Lion Greedy Ferris Wheel with Arabian Golden Domes
            BoxWithConstraints(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.76f)
                .fillMaxHeight()
            ) {
              val w = minOf(maxWidth, maxHeight).coerceAtLeast(140.dp)
              val rDp = w * 0.37f
              val basketW = (w * 0.22f).coerceIn(42.dp, 62.dp)
              val basketH = (w * 0.20f).coerceIn(38.dp, 58.dp)
              val mascotSize = (w * 0.32f).coerceIn(58.dp, 96.dp)

              Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val r = rDp.toPx()
                // A-frame wooden golden legs
                drawLine(Color(0xFFD99B26), Offset(cx - r * 0.25f, cy), Offset(cx - r * 0.56f, size.height), strokeWidth = 22f)
                drawLine(Color(0xFFD99B26), Offset(cx + r * 0.25f, cy), Offset(cx + r * 0.56f, size.height), strokeWidth = 22f)
                drawCircle(Color(0xFFB4781A), radius = r, center = Offset(cx, cy), style = Stroke(width = 16f))
                drawCircle(Color(0xFFF6C667), radius = r, center = Offset(cx, cy), style = Stroke(width = 9f))
                LION_BASKETS.forEach { b ->
                  val rad = b.angleDeg * PI / 180.0
                  drawLine(Color(0xFFB4781A), Offset(cx, cy), Offset(cx + (cos(rad) * r).toFloat(), cy + (sin(rad) * r).toFloat()), strokeWidth = 6f)
                }
              }

              // Center Lion Cub wearing keffiyeh + live stopwatch badge
              Surface(
                shape = CircleShape,
                color = Color(0xFFD99B26),
                border = BorderStroke(3.dp, Color(0xFFFDE68A)),
                modifier = Modifier.size(mascotSize).shadow(6.dp, CircleShape)
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Image(
                    painter = painterResource(id = R.drawable.royalspin_lion_mascot),
                    contentDescription = "Lion Greedy",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                  )
                  Surface(
                    shape = CircleShape,
                    color = Color(0xFFFFD166),
                    border = BorderStroke(2.dp, Color(0xFF92400E)),
                    modifier = Modifier.align(Alignment.BottomCenter).size(34.dp)
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Text(
                        text = if (round.phase == ArcadeRoundPhase.PREPARING) "$remainingSec" else "GO",
                        color = Color(0xFF78350F),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Black
                      )
                    }
                  }
                }
              }

              // 8 Interactive Golden-Dome Food Baskets
              LION_BASKETS.forEachIndexed { idx, slot ->
                val rad = slot.angleDeg * PI / 180.0
                val ox = (cos(rad) * rDp.value).dp
                val oy = (sin(rad) * rDp.value).dp
                val stake = placedBets[slot.key] ?: 0L
                val isLit = (round.phase == ArcadeRoundPhase.SPINNING || round.phase == ArcadeRoundPhase.RESULT) && idx == highlightIdx
                Surface(
                  shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 10.dp, bottomEnd = 10.dp),
                  color = if (stake > 0L) Color(0xFFE15D8C) else Color(0xFFF4C57A),
                  border = BorderStroke(
                    width = if (isLit || stake > 0L) 2.5.dp else 1.5.dp,
                    color = if (isLit) Color(0xFFFFEE58) else if (stake > 0L) Color.White else Color(0xFF92400E)
                  ),
                  modifier = Modifier
                    .offset { IntOffset(ox.roundToPx(), oy.roundToPx()) }
                    .size(width = basketW, height = basketH)
                    .shadow(if (isLit) 10.dp else 3.dp, RoundedCornerShape(16.dp))
                    .clickable(enabled = round.phase == ArcadeRoundPhase.PREPARING && !isSubmitting) {
                      placeKeysBet(listOf(slot.key))
                    }
                    .testTag("wheel_pick_${ArcadeGameId.ROYAL_SPIN.id}_${slot.key}")
                ) {
                  Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxSize()
                  ) {
                    Text(slot.emoji, fontSize = 22.sp)
                    Text(
                      text = if (stake > 0L) LivoGameBettingChips.formatShort(stake) else slot.multLabel,
                      color = if (stake > 0L) Color.White else Color(0xFF78350F),
                      fontSize = 10.sp,
                      fontWeight = FontWeight.Black
                    )
                  }
                }
              }
            }

            androidx.compose.animation.AnimatedVisibility(
              visible = statusToast != null,
              enter = fadeIn(),
              exit = fadeOut(),
              modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)
            ) {
              Surface(shape = RoundedCornerShape(999.dp), color = Color(0xEE1F2937), border = BorderStroke(1.dp, Color(0xFFFFD166))) {
                Text(statusToast.orEmpty(), color = Color(0xFFFFE58F), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp))
              }
            }
          }

          // SALAD & PIZZA Plates Row
          Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 42.dp, vertical = 2.dp)
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier.clickable(enabled = round.phase == ArcadeRoundPhase.PREPARING && !isSubmitting) {
                placeKeysBet(LION_SALAD_KEYS)
              }
            ) {
              Image(
                painter = painterResource(id = R.drawable.royalspin_salad_icon),
                contentDescription = "salad",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(width = 62.dp, height = 40.dp).clip(RoundedCornerShape(8.dp))
              )
              Text("salad", color = Color(0xFF7F1D1D), fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.background(Color(0xFFFEF3C7), RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 1.dp))
            }
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier.clickable(enabled = round.phase == ArcadeRoundPhase.PREPARING && !isSubmitting) {
                placeKeysBet(LION_PIZZA_KEYS)
              }
            ) {
              Image(
                painter = painterResource(id = R.drawable.royalspin_pizza_icon),
                contentDescription = "pizza",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(width = 62.dp, height = 40.dp).clip(RoundedCornerShape(8.dp))
              )
              Text("pizza", color = Color(0xFF7F1D1D), fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.background(Color(0xFFFEF3C7), RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 1.dp))
            }
          }

          // TERRACOTTA BOTTOM CONSOLE matching Pick 13
          Surface(
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
            color = Color(0xFFD65A4F),
            border = BorderStroke(2.dp, Color(0xFFFFB28B)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
            ) {
              // Top row: Player placeholder card + 4 dome chips (100, 1K, 5K, 10K)
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = Color(0xFFFEF3C7),
                  modifier = Modifier.weight(1.3f).height(52.dp)
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 8.dp)
                  ) {
                    Text("🦁", fontSize = 22.sp)
                    Column {
                      Text(
                        text = leaderboard.firstOrNull()?.nickname ?: "--",
                        color = Color(0xFF78350F),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                      Text(
                        text = "G ${LivoGameBettingChips.formatShort(leaderboard.firstOrNull()?.totalPoints ?: 0L)}",
                        color = Color(0xFFB45309),
                        fontSize = 10.sp
                      )
                    }
                  }
                }
                LION_CHIPS.forEach { (amt, label, color) ->
                  val isSel = selectedChip == amt
                  Surface(
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 8.dp, bottomEnd = 8.dp),
                    color = color,
                    border = BorderStroke(if (isSel) 2.5.dp else 1.2.dp, if (isSel) Color(0xFFFFEE58) else Color(0xFFFDE68A)),
                    modifier = Modifier
                      .weight(0.9f)
                      .height(52.dp)
                      .clickable {
                        selectedChip = amt
                        sound.playClick()
                      }
                      .testTag("royal_spin_chip_$label")
                  ) {
                    Column(
                      horizontalAlignment = Alignment.CenterHorizontally,
                      verticalArrangement = Arrangement.Center
                    ) {
                      Text("G", color = Color(0xFFFFE082), fontSize = 13.sp, fontWeight = FontWeight.Black)
                      Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black)
                    }
                  }
                }
              }

              // Bottom row: Avatar + Balance + Today's Revenue + Bright Green Auto Play
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                UserAvatar(photoUrl = currentUser?.avatarUrl.orEmpty(), size = 38.dp)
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
                    pillBackground = Color(0xFFFEF3C7),
                    borderColor = Color(0xFFD97706),
                    textColor = Color(0xFF78350F),
                    onAddClick = { statusToast = "Wallet: ${LivoGameBettingChips.formatFull(walletBalance)}" }
                  )
                }
                Column(horizontalAlignment = Alignment.Start) {
                  Text("Today's Revenue:", color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                  Surface(shape = RoundedCornerShape(999.dp), color = Color(0xFFFEF3C7)) {
                    Text(
                      text = "G ${LivoGameBettingChips.formatShort(todayRevenue)}",
                      color = Color(0xFF78350F),
                      fontSize = 10.5.sp,
                      fontWeight = FontWeight.ExtraBold,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                  }
                }
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color = if (autoPlay) Color(0xFF15803D) else Color(0xFF65E300),
                  border = BorderStroke(1.8.dp, Color(0xFFECFCCB)),
                  modifier = Modifier
                    .height(48.dp)
                    .clickable {
                      autoPlay = !autoPlay
                      statusToast = if (autoPlay) "Auto Play ON" else "Auto Play OFF"
                      sound.playClick()
                    }
                    .testTag("royal_spin_auto_play")
                ) {
                  Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                    Text(
                      text = if (autoPlay) "Stop Auto" else "Auto Play",
                      color = Color.White,
                      fontSize = 12.5.sp,
                      fontWeight = FontWeight.Black
                    )
                  }
                }
              }
            }
          }
        }

        val lionWinners = remember(round.roundId, leaderboard, currentUser, lastRoundStake, lastRoundWin) {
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
          winners = lionWinners,
          currentUser = currentUser,
          myBetAmount = lastRoundStake,
          myWinAmount = lastRoundWin,
          onDismiss = { showWinnersPopup = false }
        )
      }
    }
  }

  if (showHistory) ArcadeHistoryDialog(config.displayName, roundHistory, playerHistory) { showHistory = false }
  if (showHelp) {
    ArcadeHelpDialog(
      title = "Lion Greedy • Royal Spin",
      rules = listOf(
        "Tap any dome basket (X5 to X45) or salad/pizza combo to bet from your real MILO coin wallet.",
        "When countdown ends, the golden light spins and awards real payouts automatically.",
        "Toggle Auto Play to repeat your last round's slip automatically."
      )
    ) { showHelp = false }
  }
}
