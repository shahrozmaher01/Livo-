package com.example.ui.screens.gaming

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.arcade.LivoCentralGameId
import com.example.data.arcade.LivoGameBettingChips
import com.example.data.gaming.DragonTigerBet
import com.example.data.gaming.PlayingCard
import com.example.data.gaming.createShuffledDeck
import com.example.data.gaming.evaluateDragonTiger
import com.example.data.repository.LivoRepository
import com.example.ui.screens.arcade.GameGlossyChipCircle
import com.example.ui.screens.arcade.GameRoundHudButton
import com.example.ui.screens.arcade.GameRoundWinnerEntry
import com.example.ui.screens.arcade.GameStageImageLoading
import com.example.ui.screens.arcade.GameWinnersOverlay
import com.example.ui.screens.arcade.GoldenAlarmClockTimer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

private enum class DtStage {
  LOADING,
  GAME
}

private enum class DtRoundState {
  BETTING,
  DEALING
}

private val DT_CHIPS = listOf(
  Triple(50_000L, "50K", Color(0xFF06B6D4)),
  Triple(100_000L, "100K", Color(0xFF16A34A)),
  Triple(500_000L, "500K", Color(0xFF4F46E5)),
  Triple(1_000_000L, "1M", Color(0xFF9333EA)),
  Triple(5_000_000L, "5M", Color(0xFFF97316)),
  Triple(20_000_000L, "20M", Color(0xFFB45309))
)

/**
 * Dragon and Tiger 2-stage exact redesign:
 * Stage 1 (Pick 9): Split fiery red Dragon vs icy blue Tiger splash with live golden progress bar
 * Stage 2 (Pick 10): Fiery/icy arena, ornate card backs + alarm clock countdown, Result strip with NEW,
 *                    Dragon X2 / Tie X45 / Tiger X2 betting cards, bottom bean balance + 4 chips + Repeat
 */
@Composable
fun DragonTigerScreen(
  userId: String?,
  repository: LivoRepository? = null,
  onBackClick: () -> Unit
) {
  BackHandler { onBackClick() }

  val scope = rememberCoroutineScope()
  val gameId = LivoCentralGameId.TIGER_DRAGON.key
  val engine = repository?.gameWalletEngine
  val effectiveUserId = userId.orEmpty()

  val wallet by remember(engine, effectiveUserId) {
    if (engine != null && effectiveUserId.isNotBlank()) engine.observeRealWallet(effectiveUserId) else flowOf(null)
  }.collectAsStateWithLifecycle(initialValue = null)
  val walletBalance = wallet?.balance ?: 0L

  val historyMap by remember(engine) {
    engine?.betHistoryByGame ?: MutableStateFlow(emptyMap())
  }.collectAsStateWithLifecycle()
  val dtHistory = remember(historyMap, effectiveUserId, engine) {
    engine?.getHistory(gameId, effectiveUserId)?.take(12).orEmpty()
  }

  LaunchedEffect(engine, effectiveUserId) {
    if (engine != null && effectiveUserId.isNotBlank()) {
      engine.reconcilePendingGameBets(effectiveUserId)
    }
  }

  var stage by remember { mutableStateOf(DtStage.GAME) }
  var roundState by remember { mutableStateOf(DtRoundState.BETTING) }
  var roundNumber by remember { mutableIntStateOf(1) }
  var countdownSec by remember { mutableIntStateOf(16) }
  var selectedChip by remember { mutableLongStateOf(DT_CHIPS.first().first) }
  var showWinnersPopup by remember { mutableStateOf(false) }
  var lastRoundStake by remember { mutableLongStateOf(0L) }
  var lastRoundWin by remember { mutableLongStateOf(0L) }
  var myBets by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
  var lastRoundBets by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
  var txList by remember { mutableStateOf<List<Pair<String, Map<String, Long>>>>(emptyList()) }
  var dragonCard by remember { mutableStateOf<PlayingCard?>(null) }
  var tigerCard by remember { mutableStateOf<PlayingCard?>(null) }
  var revealCards by remember { mutableStateOf(false) }
  var lastWinner by remember { mutableStateOf<DragonTigerBet?>(null) }
  var roadHistory by remember {
    mutableStateOf(
      listOf(
        DragonTigerBet.TIGER, DragonTigerBet.DRAGON, DragonTigerBet.DRAGON,
        DragonTigerBet.DRAGON, DragonTigerBet.DRAGON, DragonTigerBet.TIGER,
        DragonTigerBet.DRAGON, DragonTigerBet.DRAGON, DragonTigerBet.TIGER
      )
    )
  }
  var isSubmitting by remember { mutableStateOf(false) }
  var statusToast by remember { mutableStateOf<String?>(null) }
  var showHistoryDialog by remember { mutableStateOf(false) }
  var showRulesDialog by remember { mutableStateOf(false) }

  LaunchedEffect(stage, roundNumber) {
    if (stage != DtStage.GAME) return@LaunchedEffect
    if (myBets.isNotEmpty()) lastRoundBets = myBets
    roundState = DtRoundState.BETTING
    revealCards = false
    dragonCard = null
    tigerCard = null
    lastWinner = null
    myBets = emptyMap()
    txList = emptyList()
    showWinnersPopup = false
    lastRoundStake = 0L
    lastRoundWin = 0L

    for (s in 16 downTo 1) {
      countdownSec = s
      delay(1000L)
    }
    countdownSec = 0
    roundState = DtRoundState.DEALING
    val deck = createShuffledDeck()
    val d = deck[0]
    val t = deck[1]
    dragonCard = d
    tigerCard = t
    revealCards = true
    val winner = evaluateDragonTiger(d, t)
    lastWinner = winner
    roadHistory = (listOf(winner) + roadHistory).take(12)

    // Settle real wallet (X2 Dragon/Tiger, X45 Tie matching Pick 10)
    val snapshotTx = txList
    var totalWin = 0L
    var totalStake = 0L
    if (engine != null && effectiveUserId.isNotBlank() && snapshotTx.isNotEmpty()) {
      val rId = "DT-$roundNumber"
      snapshotTx.forEach { (txId, slip) ->
        val stake = slip.values.sum()
        val won = when (winner) {
          DragonTigerBet.DRAGON -> (slip["DRAGON"] ?: 0L) * 2L
          DragonTigerBet.TIGER -> (slip["TIGER"] ?: 0L) * 2L
          DragonTigerBet.TIE -> (slip["TIE"] ?: 0L) * 45L
        }
        totalStake += stake
        totalWin += won
        engine.settleGamePayout(
          userId = effectiveUserId,
          betTxId = txId,
          gameId = gameId,
          roundId = rId,
          stakeAmount = stake,
          wonAmount = won,
          isWin = won > 0L,
          summary = "${d.displayLabel} vs ${t.displayLabel} • ${winner.label}"
        )
      }
      statusToast = if (totalWin > 0L) "WON +${LivoGameBettingChips.formatShort(totalWin)} on ${winner.label}!" else "${winner.label} wins!"
    } else {
      statusToast = "${winner.label} wins (${d.displayLabel} vs ${t.displayLabel})"
    }
    lastRoundStake = totalStake
    lastRoundWin = totalWin
    showWinnersPopup = true

    delay(4200L)
    roundNumber++
  }

  if (statusToast != null) {
    LaunchedEffect(statusToast) {
      delay(2200L)
      statusToast = null
    }
  }

  fun placeBet(slip: Map<String, Long>) {
    if (roundState != DtRoundState.BETTING || isSubmitting) return
    if (engine == null || effectiveUserId.isBlank()) {
      statusToast = "Sign in to bet with real coins"
      return
    }
    val total = slip.values.sum()
    if (walletBalance < total) {
      statusToast = "Insufficient balance"
      return
    }
    isSubmitting = true
    val rId = "DT-$roundNumber"
    scope.launch {
      val res = engine.placeGameBet(effectiveUserId, gameId, rId, slip)
      isSubmitting = false
      res.onSuccess { receipt ->
        val merged = myBets.toMutableMap()
        slip.forEach { (k, v) -> merged[k] = (merged[k] ?: 0L) + v }
        myBets = merged
        lastRoundBets = merged
        txList = txList + (receipt.txId to slip)
      }.onFailure { err ->
        statusToast = err.message ?: "Unable to bet"
      }
    }
  }

  when (stage) {
    DtStage.LOADING -> {
      GameStageImageLoading(
        drawableRes = R.drawable.dragontiger_stage1_splash,
        contentDescription = "Dragon Tight Loading",
        backgroundColor = Color(0xFF1B0A16),
        trackColor = Color(0xFF450A0A),
        trackBorderColor = Color(0xFFEF4444),
        fillBrush = Brush.horizontalGradient(listOf(Color(0xFFFFF176), Color(0xFFF59E0B))),
        labelColor = Color.White,
        labelFormat = { "Loading... $it%" },
        bottomOffsetDp = 110.dp,
        bottomMaskHeightDp = 190.dp,
        bottomMaskBrush = Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000), Color(0x55000000))),
        testTag = "dragon_tiger_stage_one",
        onComplete = { stage = DtStage.GAME }
      )
    }

    DtStage.GAME -> {
      val goldOuter = Brush.verticalGradient(listOf(Color(0xFFFFE082), Color(0xFFB45309)))
      val warmBrown = Brush.verticalGradient(listOf(Color(0xFF7C2D12), Color(0xFF431407)))

      Box(modifier = Modifier.fillMaxSize().testTag("dragon_tiger_screen")) {
        // Split fiery red Dragon / icy blue Tiger backdrop from exact user art
        Image(
          painter = painterResource(id = R.drawable.dragontiger_lower_creatures),
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize().alpha(0.62f)
        )
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.horizontalGradient(
                listOf(Color(0xAA7F1D1D), Color(0x66450A0A), Color(0xAA0C4A6E))
              )
            )
        )

        Column(modifier = Modifier.fillMaxSize()) {
          // TOP BAR matching Pick 10
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)
          ) {
            GameRoundHudButton(
              icon = Icons.AutoMirrored.Filled.Reply,
              contentDescription = "Back",
              outerBrush = goldOuter,
              innerBrush = warmBrown,
              iconTint = Color(0xFFFFD166),
              visualSize = 36.dp,
              testTag = "dt_back_button",
              onClick = onBackClick
            )
            GameRoundHudButton(
              icon = Icons.Default.Group,
              contentDescription = "Players",
              outerBrush = goldOuter,
              innerBrush = warmBrown,
              iconTint = Color(0xFFFFD166),
              visualSize = 36.dp,
              onClick = { showRulesDialog = true }
            )
            Spacer(modifier = Modifier.weight(1f))
            // TOP5 pill bar
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = Color(0x88000000),
              border = BorderStroke(1.dp, Color(0x88FFD166))
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
              ) {
                Text("TOP5", color = Color(0xFFFFD166), fontSize = 9.sp, fontWeight = FontWeight.Black)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                  repeat(5) {
                    Box(
                      modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color(0x55FFFFFF))
                        .border(1.dp, Color(0xFFFFD166), CircleShape)
                    )
                  }
                }
              }
            }
            Spacer(modifier = Modifier.weight(1f))
            GameRoundHudButton(
              icon = Icons.Default.Assignment,
              contentDescription = "History",
              outerBrush = goldOuter,
              innerBrush = warmBrown,
              iconTint = Color(0xFFFFD166),
              visualSize = 36.dp,
              onClick = { showHistoryDialog = true }
            )
            GameRoundHudButton(
              icon = Icons.Default.QuestionMark,
              contentDescription = "Help",
              outerBrush = goldOuter,
              innerBrush = warmBrown,
              iconTint = Color(0xFFFFD166),
              visualSize = 36.dp,
              onClick = { showRulesDialog = true }
            )
          }

          // CARD DUEL AREA: Dragon Card | Golden Alarm Clock | Tiger Card (compact for half-screen)
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 2.dp)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceEvenly,
              modifier = Modifier.fillMaxWidth()
            ) {
              DtCardSlot(
                card = dragonCard,
                faceUp = revealCards,
                backDrawable = R.drawable.dt_card_back_dragon,
                accentColor = Color(0xFFEF4444)
              )
              GoldenAlarmClockTimer(
                seconds = countdownSec,
                isLocked = roundState == DtRoundState.DEALING
              )
              DtCardSlot(
                card = tigerCard,
                faceUp = revealCards,
                backDrawable = R.drawable.dt_card_back_tiger,
                accentColor = Color(0xFF38BDF8)
              )
            }
            // Ping corner
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.align(Alignment.CenterEnd).offset(y = (-34).dp)
            ) {
              Icon(Icons.Default.Wifi, contentDescription = "Ping", tint = Color(0xFF4ADE80), modifier = Modifier.size(13.dp))
              Text("48ms", color = Color(0xFF86EFAC), fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
            }
          }

          // Horizontal Result: Strip with NEW medallion
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0xAA2A0A0A),
            border = BorderStroke(1.dp, Color(0x55FFD166)),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
              Text("Result:", color = Color(0xFFFFE082), fontSize = 11.sp, fontWeight = FontWeight.Bold)
              Spacer(modifier = Modifier.width(6.dp))
              LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                itemsIndexed(roadHistory) { idx, item ->
                  Box(contentAlignment = Alignment.BottomCenter) {
                    Box(
                      contentAlignment = Alignment.Center,
                      modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(
                          when (item) {
                            DragonTigerBet.DRAGON -> Color(0xFFDC2626)
                            DragonTigerBet.TIGER -> Color(0xFF0284C7)
                            DragonTigerBet.TIE -> Color(0xFFB45309)
                          }
                        )
                        .border(1.4.dp, Color(0xFFFFD166), CircleShape)
                    ) {
                      Text(
                        text = when (item) {
                          DragonTigerBet.DRAGON -> "🐉"
                          DragonTigerBet.TIGER -> "🐯"
                          DragonTigerBet.TIE -> "T"
                        },
                        fontSize = 13.sp,
                        color = Color.White,
                        fontWeight = FontWeight.Black
                      )
                    }
                    if (idx == 0) {
                      Box(
                        modifier = Modifier
                          .offset(y = 3.dp)
                          .clip(RoundedCornerShape(4.dp))
                          .background(Color(0xFF111827))
                          .padding(horizontal = 2.dp)
                      ) {
                        Text("NEW", color = Color.White, fontSize = 6.sp, fontWeight = FontWeight.Black)
                      }
                    }
                  }
                }
              }
            }
          }

          // 3 ORNATE BETTING CARDS: Dragon X2 | Tie X45 | Tiger X2
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth()
              .padding(horizontal = 10.dp, vertical = 4.dp)
          ) {
            listOf(
              Triple(DragonTigerBet.DRAGON, "X2", Color(0xFF7F1D1D)),
              Triple(DragonTigerBet.TIE, "X45", Color(0xFF78350F)),
              Triple(DragonTigerBet.TIGER, "X2", Color(0xFF1E3A8A))
            ).forEach { (side, mult, bgColor) ->
              val myAmt = myBets[side.name] ?: 0L
              val isWin = lastWinner == side && revealCards
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
              ) {
                Box(
                  contentAlignment = Alignment.TopCenter,
                  modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clickable(enabled = roundState == DtRoundState.BETTING && !isSubmitting) {
                      placeBet(mapOf(side.name to selectedChip))
                    }
                    .testTag("dt_bet_${side.name.lowercase()}")
                ) {
                  Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = bgColor.copy(alpha = 0.88f),
                    border = BorderStroke(if (isWin || myAmt > 0L) 2.2.dp else 1.4.dp, if (isWin) Color(0xFF4ADE80) else Color(0xFFFFD166)),
                    modifier = Modifier.fillMaxSize().padding(top = 10.dp)
                  ) {
                    Column(
                      horizontalAlignment = Alignment.CenterHorizontally,
                      verticalArrangement = Arrangement.SpaceBetween,
                      modifier = Modifier.fillMaxSize().padding(top = 14.dp, bottom = 4.dp)
                    ) {
                      Text(
                        text = when (side) {
                          DragonTigerBet.DRAGON -> "🐉"
                          DragonTigerBet.TIE -> "Tie"
                          DragonTigerBet.TIGER -> "🐯"
                        },
                        color = Color(0xCCFFE082),
                        fontSize = if (side == DragonTigerBet.TIE) 22.sp else 26.sp,
                        fontWeight = FontWeight.Black
                      )
                      Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                          .clip(RoundedCornerShape(6.dp))
                          .background(
                            when (side) {
                              DragonTigerBet.DRAGON -> Color(0xFFB91C1C)
                              DragonTigerBet.TIE -> Color(0xFFB45309)
                              DragonTigerBet.TIGER -> Color(0xFF1D4ED8)
                            }
                          )
                          .padding(horizontal = 12.dp, vertical = 2.dp)
                      ) {
                        Text(mult, color = Color(0xFFFFF59D), fontSize = 11.5.sp, fontWeight = FontWeight.Black)
                      }
                    }
                  }
                  // Header circle badge overlapping top edge
                  Surface(
                    shape = CircleShape,
                    color = bgColor,
                    border = BorderStroke(1.5.dp, Color(0xFFFFD166)),
                    modifier = Modifier.size(width = 58.dp, height = 22.dp)
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Text(side.label, color = Color(0xFFFFE082), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                    }
                  }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text("Me: ${LivoGameBettingChips.formatShort(myAmt)}", color = Color(0xFFFFE082), fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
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
              Text(statusToast.orEmpty(), color = Color(0xFFFFE58F), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp))
            }
          }

          Text(
            text = "Round:$roundNumber",
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 10.dp, bottom = 2.dp)
          )

          // BOTTOM BAR: Bean balance + 4 Glossy Chips (100, 1K, 5K, 20K) + Repeat
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .background(Color(0xEE220C06))
              .border(1.dp, Color(0xFFFFD166).copy(alpha = 0.5f))
              .padding(horizontal = 8.dp, vertical = 6.dp)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xFF3E190C),
                border = BorderStroke(1.dp, Color(0xFFFFD166)),
                modifier = Modifier.width(86.dp)
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                  Text("🫘", fontSize = 13.sp)
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(LivoGameBettingChips.formatShort(walletBalance), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                }
              }
              DT_CHIPS.forEach { (amt, label, color) ->
                GameGlossyChipCircle(
                  amount = amt,
                  label = label,
                  rimColor = Color(0xFFFFFFFF),
                  centerColor = color,
                  selected = selectedChip == amt,
                  visualSize = 33.dp,
                  testTag = "dt_chip_$label",
                  onClick = { selectedChip = amt }
                )
              }
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (lastRoundBets.isNotEmpty()) Color(0xFF374151) else Color(0xFF1F2937),
                border = BorderStroke(1.dp, Color(0xFFFFD166)),
                modifier = Modifier
                  .weight(1f)
                  .height(40.dp)
                  .clickable(enabled = roundState == DtRoundState.BETTING && lastRoundBets.isNotEmpty() && !isSubmitting) {
                    placeBet(lastRoundBets)
                  }
                  .testTag("dt_repeat_button")
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Text("Repeat", color = Color(0xFFFFE082), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                }
              }
            }
            Text(
              text = "Select Amount → Tap Dragon / Tie / Tiger",
              color = Color.White.copy(alpha = 0.55f),
              fontSize = 9.sp,
              textAlign = TextAlign.Center,
              modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
            )
          }
        }

        val dtCurrentUser by (repository?.currentUser ?: MutableStateFlow(null)).collectAsStateWithLifecycle()
        val dtWinners = remember(roundNumber, dtCurrentUser, lastRoundStake, lastRoundWin) {
          if (lastRoundWin > 0L && dtCurrentUser != null) {
            listOf(GameRoundWinnerEntry(1, dtCurrentUser!!.id, dtCurrentUser!!.nickname, dtCurrentUser!!.avatarUrl, lastRoundStake, lastRoundWin))
          } else emptyList()
        }
        GameWinnersOverlay(
          visible = showWinnersPopup && roundState == DtRoundState.DEALING,
          winners = dtWinners,
          currentUser = dtCurrentUser,
          myBetAmount = lastRoundStake,
          myWinAmount = lastRoundWin,
          onDismiss = { showWinnersPopup = false }
        )
      }
    }
  }

  if (showHistoryDialog) {
    AlertDialog(
      onDismissRequest = { showHistoryDialog = false },
      containerColor = Color(0xFF230A0E),
      title = { Text("Dragon & Tiger History", color = Color(0xFFFFD166), fontWeight = FontWeight.Bold) },
      text = {
        if (dtHistory.isEmpty()) {
          Text("No bets placed yet.", color = Color.White.copy(alpha = 0.75f))
        } else {
          LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.height(220.dp)) {
            items(dtHistory) { rec ->
              Text(
                text = "${rec.roundId}: ${rec.selectionsSummary} • ${rec.status} (${LivoGameBettingChips.formatShort(rec.wonAmount)})",
                color = if (rec.status == "WIN") Color(0xFF4ADE80) else Color.White,
                fontSize = 12.sp
              )
            }
          }
        }
      },
      confirmButton = { TextButton(onClick = { showHistoryDialog = false }) { Text("Close", color = Color(0xFFFFD166)) } }
    )
  }

  if (showRulesDialog) {
    AlertDialog(
      onDismissRequest = { showRulesDialog = false },
      containerColor = Color(0xFF230A0E),
      title = { Text("Dragon & Tiger Rules", color = Color(0xFFFFD166), fontWeight = FontWeight.Bold) },
      text = {
        Text(
          "Select a chip (50K–5M) and tap Dragon (X2), Tie (X45), or Tiger (X2) before the alarm clock reaches 0. Higher card wins! Real MILO coin wallet settles payouts automatically.",
          color = Color.White.copy(alpha = 0.85f),
          fontSize = 13.sp
        )
      },
      confirmButton = { TextButton(onClick = { showRulesDialog = false }) { Text("Got it", color = Color(0xFFFFD166)) } }
    )
  }
}

@Composable
private fun DtCardSlot(
  card: PlayingCard?,
  faceUp: Boolean,
  backDrawable: Int,
  accentColor: Color
) {
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = Color.White,
    border = BorderStroke(1.8.dp, accentColor),
    modifier = Modifier.size(width = 58.dp, height = 82.dp).shadow(6.dp, RoundedCornerShape(8.dp))
  ) {
    if (faceUp && card != null) {
      val isRed = card.suit.name == "HEARTS" || card.suit.name == "DIAMONDS"
      Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().background(Color.White)) {
        Text(
          text = card.displayLabel,
          color = if (isRed) Color(0xFFDC2626) else Color(0xFF0F172A),
          fontSize = 18.sp,
          fontWeight = FontWeight.Black
        )
      }
    } else {
      Image(
        painter = painterResource(id = backDrawable),
        contentDescription = "Card Back",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )
    }
  }
}
