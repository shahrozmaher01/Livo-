package com.example.ui.screens.games

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.data.arcade.LivoCentralGameId
import com.example.data.arcade.LivoGameBettingChips
import com.example.data.model.UserEntity
import com.example.data.repository.LivoRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.random.Random

private data class FruitSlotCell(
  val key: String,
  val name: String,
  val emoji: String,
  val multiplier: Long
)

// Exact 3x3 layout matching Pic 3 (center cell is the digital red LED countdown)
private val FRUIT_JACKPOT_CELLS: List<FruitSlotCell?> = listOf(
  FruitSlotCell("lemon", "Lemon", "🍋", 5L),
  FruitSlotCell("raspberry", "Raspberry", "🍇", 5L),
  FruitSlotCell("kiwi", "Kiwi", "🥝", 5L),
  FruitSlotCell("cherry", "Cherry", "🍒", 40L),
  null, // Center red LED countdown slot
  FruitSlotCell("plum", "Plum", "🫐", 5L),
  FruitSlotCell("watermelon", "Watermelon", "🍉", 20L),
  FruitSlotCell("banana", "Banana", "🍌", 10L),
  FruitSlotCell("strawberry", "Strawberry", "🍓", 10L)
)

private val FRUIT_BETTABLE: List<FruitSlotCell> = FRUIT_JACKPOT_CELLS.filterNotNull()

/**
 * Fruit Jackpot (Pics 1-4):
 * - Pic 2: FRUIT PARTY arcade splash with golden striped progress bar
 * - Pic 3: Purple JACKPOT cabinet, live counter, x3 reels, 3x3 fruit grid with red LED timer,
 *          50K..20M chips, mine / Today Win / Auto, bottom result strip with NEW
 * - Pic 4: Translucent purple glass result card showing current round result & earnings
 */
@Composable
fun FruitJackpotGameScreen(
  currentUser: UserEntity?,
  repository: LivoRepository?,
  onBack: () -> Unit
) {
  val scope = rememberCoroutineScope()
  val userId = currentUser?.id.orEmpty()
  val (walletBalance, walletEngine) = rememberGameWalletBalance(userId, repository)
  val gameKey = LivoCentralGameId.FRUIT_JACKPOT.key

  var showSplash by remember { mutableStateOf(true) }
  var isMuted by remember { mutableStateOf(false) }
  var selectedChip by remember { mutableLongStateOf(50_000L) }
  var autoBet by remember { mutableStateOf(false) }
  var roundNumber by remember { mutableIntStateOf(1203) }
  var phase by remember { mutableStateOf("BETTING") } // BETTING, SPINNING, RESULT
  var countdown by remember { mutableIntStateOf(15) }
  var activeHighlightKey by remember { mutableStateOf<String?>(null) }
  var jackpotCounter by remember { mutableLongStateOf(34_479_719L) }
  var todayWin by remember { mutableLongStateOf(0L) }

  var currentBets by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
  var betTxIds by remember { mutableStateOf<List<Pair<String, Long>>>(emptyList()) }
  var lastRoundWinningCell by remember { mutableStateOf(FRUIT_BETTABLE.first()) }
  var lastRoundBetTotal by remember { mutableLongStateOf(0L) }
  var lastRoundWin by remember { mutableLongStateOf(0L) }
  var history by remember { mutableStateOf<List<FruitSlotCell>>(listOf(FRUIT_BETTABLE[4], FRUIT_BETTABLE[0], FRUIT_BETTABLE[1], FRUIT_BETTABLE[2], FRUIT_BETTABLE[7])) }
  var toastMsg by remember { mutableStateOf<String?>(null) }

  fun placeFruitBet(cell: FruitSlotCell) {
    if (phase != "BETTING") {
      toastMsg = "Wait for next round!"
      return
    }
    if (walletEngine == null || userId.isBlank()) {
      toastMsg = "Sign in to place bets"
      return
    }
    if (walletBalance < selectedChip) {
      toastMsg = "Insufficient coins for ${LivoGameBettingChips.formatShort(selectedChip)}"
      return
    }
    val txId = "FJ-${UUID.randomUUID().toString().replace("-", "").take(12)}"
    scope.launch {
      val res = walletEngine.placeGameBet(
        userId = userId,
        gameId = gameKey,
        roundId = "R$roundNumber",
        selections = mapOf(cell.key to selectedChip),
        txId = txId
      )
      res.fold(
        onSuccess = {
          currentBets = currentBets.toMutableMap().apply {
            this[cell.key] = (this[cell.key] ?: 0L) + selectedChip
          }
          betTxIds = betTxIds + (txId to selectedChip)
          jackpotCounter += (selectedChip / 10L).coerceAtLeast(1L)
        },
        onFailure = { toastMsg = it.message ?: "Bet failed" }
      )
    }
  }

  LaunchedEffect(showSplash, roundNumber) {
    if (showSplash) return@LaunchedEffect
    phase = "BETTING"
    countdown = 15
    activeHighlightKey = null
    while (countdown > 0) {
      delay(1000L)
      countdown -= 1
    }
    // Spinning sweep
    phase = "SPINNING"
    val winner = FRUIT_BETTABLE[Random.nextInt(FRUIT_BETTABLE.size)]
    repeat(14) { idx ->
      activeHighlightKey = FRUIT_BETTABLE[idx % FRUIT_BETTABLE.size].key
      delay(95L + (idx * 8L))
    }
    activeHighlightKey = winner.key
    lastRoundWinningCell = winner
    val myStake = currentBets.values.sum()
    val winningStake = currentBets[winner.key] ?: 0L
    val payout = winningStake * winner.multiplier
    lastRoundBetTotal = myStake
    lastRoundWin = payout

    if (walletEngine != null && betTxIds.isNotEmpty() && userId.isNotBlank()) {
      var remainingPayout = payout
      betTxIds.forEachIndexed { idx, (txId, stake) ->
        val share = if (idx == betTxIds.lastIndex) remainingPayout else 0L
        remainingPayout -= share
        walletEngine.settleGamePayout(
          userId = userId,
          betTxId = txId,
          gameId = gameKey,
          roundId = "R$roundNumber",
          stakeAmount = stake,
          wonAmount = share,
          isWin = share > 0L,
          summary = if (share > 0L) "${winner.name} x${winner.multiplier} (+$share)" else "${winner.name} missed"
        )
      }
      if (payout > 0L) todayWin += payout
    }

    history = (listOf(winner) + history).take(12)
    phase = "RESULT"
    delay(3200L)
    currentBets = emptyMap()
    betTxIds = emptyList()
    roundNumber += 1
    if (autoBet && walletBalance >= selectedChip) {
      placeFruitBet(FRUIT_BETTABLE.first())
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Brush.verticalGradient(listOf(Color(0xFF2B0A59), Color(0xFF4C1D95), Color(0xFF1A0633))))
      .testTag("fruit_jackpot_game_screen")
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier
        .fillMaxSize()
        .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
      // Top Controls Row (Back, Round, Mute)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color(0xFF93C5FD))
        }
        Text(
          text = "round:$roundNumber",
          color = Color.White,
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold
        )
        IconButton(onClick = { isMuted = !isMuted }, modifier = Modifier.size(48.dp)) {
          Icon(
            if (isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
            contentDescription = "Audio",
            tint = Color(0xFF93C5FD)
          )
        }
      }

      // JACKPOT Header Banner (Pic 3)
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
          text = "JACKPOT",
          color = Color(0xFFFDE047),
          fontSize = 26.sp,
          fontWeight = FontWeight.Black,
          letterSpacing = 1.5.sp
        )
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = Color(0xFF1E1B4B),
          border = BorderStroke(2.dp, Color(0xFFFBBF24))
        ) {
          Text(
            text = String.format("%,d", jackpotCounter),
            color = Color(0xFFFDE047),
            fontSize = 19.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 3.dp)
          )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          repeat(3) {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = Color(0xFFEDE9FE),
              border = BorderStroke(1.5.dp, Color(0xFFF59E0B))
            ) {
              Text(
                text = "×3",
                color = Color(0xFF9D174D),
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      // 3x3 Purple Cabinet Fruit Grid (Pic 3)
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF3B1A7A),
        border = BorderStroke(2.5.dp, Color(0xFFA78BFA)),
        modifier = Modifier.fillMaxWidth().weight(1f)
      ) {
        Column(
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.fillMaxSize().padding(8.dp)
        ) {
          for (rowIdx in 0 until 3) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
              for (colIdx in 0 until 3) {
                val cell = FRUIT_JACKPOT_CELLS[rowIdx * 3 + colIdx]
                if (cell == null) {
                  // Center Red Digital LED Countdown (Pic 3)
                  Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF450A0A),
                    border = BorderStroke(2.5.dp, Color(0xFFF472B6)),
                    modifier = Modifier.weight(1f).fillMaxHeight()
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Text(
                        text = if (phase == "BETTING") countdown.toString().padStart(2, '0') else if (phase == "SPINNING") "--" else "00",
                        color = Color(0xFFFDE047),
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Black
                      )
                    }
                  }
                } else {
                  val betAmt = currentBets[cell.key] ?: 0L
                  val isLit = activeHighlightKey == cell.key || (phase == "RESULT" && lastRoundWinningCell.key == cell.key)
                  Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isLit) Color(0xFF1D4ED8) else Color(0xFF1E293B).copy(alpha = 0.9f),
                    border = BorderStroke(
                      if (isLit) 2.5.dp else 1.5.dp,
                      if (isLit) Color(0xFF93C5FD) else Color(0xFF8B5CF6)
                    ),
                    modifier = Modifier
                      .weight(1f)
                      .fillMaxHeight()
                      .clip(RoundedCornerShape(12.dp))
                      .clickable { placeFruitBet(cell) }
                      .testTag("fruit_jackpot_cell_${cell.key}")
                  ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                      Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxSize().padding(2.dp)
                      ) {
                        Text(cell.emoji, fontSize = 26.sp)
                        Text(
                          text = "${cell.multiplier} times",
                          color = Color.White,
                          fontSize = 10.sp,
                          fontWeight = FontWeight.Bold
                        )
                      }
                      if (betAmt > 0L) {
                        Surface(
                          shape = CircleShape,
                          color = Color(0xFF0EA5E9),
                          border = BorderStroke(1.dp, Color.White),
                          modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)
                        ) {
                          Text(
                            text = LivoGameBettingChips.formatShort(betAmt),
                            color = Color.White,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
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

      Spacer(modifier = Modifier.height(6.dp))

      // 6 Chip Buttons (50K, 100K, 500K, 1M, 5M, 20M)
      StandardSixChipRow(
        selectedChip = selectedChip,
        onSelectChip = { selectedChip = it },
        tagPrefix = "fruit_jackpot",
        pillStyle = true
      )

      Spacer(modifier = Modifier.height(6.dp))

      // Console Row: mine | Today Win | Auto
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
      ) {
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = Color(0xFF4C1D95),
          border = BorderStroke(1.4.dp, Color(0xFFC4B5FD)),
          modifier = Modifier.weight(1f).heightIn(min = 44.dp)
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center, modifier = Modifier.padding(4.dp)) {
            Text("mine", color = Color(0xFFE9D5FF), fontSize = 9.sp)
            Text(LivoGameBettingChips.formatShort(walletBalance), color = Color(0xFFFDE047), fontSize = 11.5.sp, fontWeight = FontWeight.Black)
          }
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = Color(0xFF4C1D95),
          border = BorderStroke(1.4.dp, Color(0xFFC4B5FD)),
          modifier = Modifier.weight(1f).heightIn(min = 44.dp)
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center, modifier = Modifier.padding(4.dp)) {
            Text("Today Win", color = Color(0xFFE9D5FF), fontSize = 9.sp)
            Text(LivoGameBettingChips.formatShort(todayWin), color = Color(0xFFFDE047), fontSize = 11.5.sp, fontWeight = FontWeight.Black)
          }
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = if (autoBet) Color(0xFF16A34A) else Color(0xFF6B21A8),
          border = BorderStroke(1.4.dp, Color(0xFFFDE047)),
          modifier = Modifier
            .weight(0.9f)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable { autoBet = !autoBet }
            .testTag("fruit_jackpot_auto_btn")
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text(if (autoBet) "Auto ON" else "Auto", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
          }
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      // Result History Strip with NEW badge (Pic 3)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .fillMaxWidth()
          .background(Color(0xFF2E1065), RoundedCornerShape(8.dp))
          .padding(horizontal = 8.dp, vertical = 4.dp)
      ) {
        Text("result", color = Color(0xFFE9D5FF), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.width(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
          itemsIndexed(history) { idx, item ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text(item.emoji, fontSize = 17.sp)
              if (idx == 0) {
                Text("NEW", color = Color(0xFFFDE047), fontSize = 7.sp, fontWeight = FontWeight.Black)
              }
            }
          }
        }
      }
    }

    // Pic 4: Round Result Glass Overlay (Current Round Only)
    AnimatedVisibility(
      visible = phase == "RESULT",
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.align(Alignment.BottomCenter).zIndex(20f)
    ) {
      val winners = currentRoundWinnerList(currentUser, lastRoundBetTotal, lastRoundWin)
      Surface(
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        color = Color(0xD93B0764),
        border = BorderStroke(1.5.dp, Color(0xFFC4B5FD)),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 32.dp)
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.padding(16.dp)
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Round $roundNumber's Result:",
              color = Color.White,
              fontSize = 15.sp,
              fontWeight = FontWeight.Bold
            )
            Text(lastRoundWinningCell.emoji, fontSize = 26.sp)
          }
          Text(
            text = "This Round Earnings:  🪙 ${LivoGameBettingChips.formatFull(lastRoundWin)}",
            color = if (lastRoundWin > 0L) Color(0xFFFDE047) else Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
          )
          Text(
            text = "This Round Bets:  🪙 ${LivoGameBettingChips.formatFull(lastRoundBetTotal)}",
            color = Color(0xFFE9D5FF),
            fontSize = 12.5.sp
          )
          Text(
            text = "------ This round ranking: ------",
            color = Color(0xFFFBBF24),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
          )
          if (winners.isEmpty()) {
            Text(
              text = if (lastRoundBetTotal > 0L) "Better luck next round!" else "No bets placed this round",
              color = Color.White.copy(alpha = 0.8f),
              fontSize = 11.5.sp,
              textAlign = TextAlign.Center
            )
          } else {
            winners.forEach { w ->
              Text(
                text = "#${w.rank} ${w.nickname}  +${LivoGameBettingChips.formatShort(w.amountWon)}",
                color = Color(0xFFFDE047),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }
      }
    }

    CompactGameStatusToast(
      message = toastMsg,
      onClear = { toastMsg = null },
      modifier = Modifier.align(Alignment.TopCenter).padding(top = 52.dp).zIndex(30f)
    )

    if (showSplash) {
      NewGameSplashOverlay(
        splashResId = R.drawable.splash_fruit_jackpot,
        barColors = listOf(Color(0xFFF59E0B), Color(0xFFFDE047), Color(0xFFF97316)),
        onFinished = { showSplash = false }
      )
    }
  }
}
