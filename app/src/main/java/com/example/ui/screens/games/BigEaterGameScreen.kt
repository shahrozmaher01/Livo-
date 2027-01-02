package com.example.ui.screens.games

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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

private data class BigEaterFood(val key: String, val name: String, val emoji: String, val mult: Long, val isPizza: Boolean)

// Exact 8 foods matching Pic 20
private val BIG_EATER_FOODS = listOf(
  BigEaterFood("sausage", "Sausage", "🌭", 10L, true),
  BigEaterFood("drumstick", "Chicken", "🍗", 15L, true),
  BigEaterFood("shrimp", "Shrimp", "🍤", 25L, true),
  BigEaterFood("steak", "Steak", "🥩", 45L, true),
  BigEaterFood("tomato", "Tomato", "🍅", 5L, false),
  BigEaterFood("radish", "Radish", "🧅", 5L, false),
  BigEaterFood("mushroom", "Mushroom", "🍄", 5L, false),
  BigEaterFood("corn", "Corn", "🌽", 5L, false)
)

/**
 * Big Eater (Pics 18-21):
 * - Pic 19: Pastel mint splash with green loading bar
 * - Pic 20: Yellow food board, Salad/Pizza orbs, orange timer, 8 foods (5X..45X),
 *           50K..20M pill chips, green balance pill, Today's profits, history strip with NEW
 * - Pic 21: Cream pinned notepad result card showing current round result & winner
 */
@Composable
fun BigEaterGameScreen(
  currentUser: UserEntity?,
  repository: LivoRepository?,
  onBack: () -> Unit
) {
  val scope = rememberCoroutineScope()
  val userId = currentUser?.id.orEmpty()
  val (walletBalance, walletEngine) = rememberGameWalletBalance(userId, repository)
  val gameKey = LivoCentralGameId.BIG_EATER.key

  var showSplash by remember { mutableStateOf(true) }
  var isMuted by remember { mutableStateOf(false) }
  var selectedChip by remember { mutableLongStateOf(50_000L) }
  var roundNumber by remember { mutableIntStateOf(171) }
  var phase by remember { mutableStateOf("BETTING") }
  var countdown by remember { mutableIntStateOf(28) }
  var highlightKey by remember { mutableStateOf<String?>(null) }
  var todayProfit by remember { mutableLongStateOf(0L) }

  var currentBets by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
  var betTxIds by remember { mutableStateOf<List<Pair<String, Long>>>(emptyList()) }
  var winningFood by remember { mutableStateOf(BIG_EATER_FOODS[4]) }
  var lastRoundStake by remember { mutableLongStateOf(0L) }
  var lastRoundWin by remember { mutableLongStateOf(0L) }
  var history by remember { mutableStateOf(listOf(BIG_EATER_FOODS[6], BIG_EATER_FOODS[4], BIG_EATER_FOODS[5], BIG_EATER_FOODS[2], BIG_EATER_FOODS[4])) }
  var toastMsg by remember { mutableStateOf<String?>(null) }

  fun placeFoodBet(food: BigEaterFood) {
    if (phase != "BETTING") {
      toastMsg = "Drawing in progress..."
      return
    }
    if (walletEngine == null || userId.isBlank()) {
      toastMsg = "Sign in to place bets"
      return
    }
    if (walletBalance < selectedChip) {
      toastMsg = "Insufficient coins"
      return
    }
    val txId = "BE-${UUID.randomUUID().toString().replace("-", "").take(12)}"
    scope.launch {
      val res = walletEngine.placeGameBet(
        userId = userId,
        gameId = gameKey,
        roundId = "R$roundNumber",
        selections = mapOf(food.key to selectedChip),
        txId = txId
      )
      res.fold(
        onSuccess = {
          currentBets = currentBets.toMutableMap().apply {
            this[food.key] = (this[food.key] ?: 0L) + selectedChip
          }
          betTxIds = betTxIds + (txId to selectedChip)
        },
        onFailure = { toastMsg = it.message ?: "Bet failed" }
      )
    }
  }

  fun placeGroupBet(isPizza: Boolean) {
    BIG_EATER_FOODS.filter { it.isPizza == isPizza }.forEach { placeFoodBet(it) }
  }

  LaunchedEffect(showSplash, roundNumber) {
    if (showSplash) return@LaunchedEffect
    phase = "BETTING"
    countdown = 20
    highlightKey = null
    while (countdown > 0) {
      delay(1000L)
      countdown -= 1
    }
    phase = "SPINNING"
    val picked = BIG_EATER_FOODS[Random.nextInt(BIG_EATER_FOODS.size)]
    repeat(14) { i ->
      highlightKey = BIG_EATER_FOODS[i % BIG_EATER_FOODS.size].key
      delay(90L + i * 8L)
    }
    highlightKey = picked.key
    winningFood = picked
    val myStake = currentBets.values.sum()
    val winningStake = currentBets[picked.key] ?: 0L
    val payout = winningStake * picked.mult
    lastRoundStake = myStake
    lastRoundWin = payout

    if (walletEngine != null && betTxIds.isNotEmpty() && userId.isNotBlank()) {
      var remaining = payout
      betTxIds.forEachIndexed { idx, (txId, stake) ->
        val share = if (idx == betTxIds.lastIndex) remaining else 0L
        remaining -= share
        walletEngine.settleGamePayout(
          userId = userId,
          betTxId = txId,
          gameId = gameKey,
          roundId = "R$roundNumber",
          stakeAmount = stake,
          wonAmount = share,
          isWin = share > 0L,
          summary = if (share > 0L) "${picked.name} win ${picked.mult}X (+$share)" else "${picked.name} missed"
        )
      }
      if (payout > 0L) todayProfit += payout
    }

    history = (listOf(picked) + history).take(12)
    phase = "RESULT"
    delay(3500L)
    currentBets = emptyMap()
    betTxIds = emptyList()
    roundNumber += 1
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Brush.verticalGradient(listOf(Color(0xFFDCFCE7), Color(0xFFD9F99D), Color(0xFFCFFAFE))))
      .testTag("big_eater_game_screen")
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
      // Top Pastel Bar (Pic 20)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color(0xFF15803D))
          }
          Text("Round ${roundNumber.toString().padStart(4, '0')}", color = Color(0xFF15803D), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
        }
        IconButton(onClick = { isMuted = !isMuted }, modifier = Modifier.size(48.dp)) {
          Icon(if (isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp, contentDescription = "Sound", tint = Color(0xFF15803D))
        }
      }

      // Salad / Countdown / Pizza Top Orbs (Pic 20)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxWidth()
      ) {
        Surface(
          shape = CircleShape,
          color = Color(0xFFECFCCB),
          border = BorderStroke(1.5.dp, Color(0xFF22C55E)),
          modifier = Modifier.size(48.dp).clip(CircleShape).clickable { placeGroupBet(false) }.testTag("big_eater_salad_btn")
        ) {
          Box(contentAlignment = Alignment.Center) { Text("🥗", fontSize = 22.sp) }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Surface(
          shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
          color = Color(0xFFF59E0B),
          border = BorderStroke(1.5.dp, Color(0xFFFEF08A))
        ) {
          Text(
            text = if (phase == "BETTING") "${countdown}s" else "Drawing",
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)
          )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Surface(
          shape = CircleShape,
          color = Color(0xFFFFEDD5),
          border = BorderStroke(1.5.dp, Color(0xFFF97316)),
          modifier = Modifier.size(48.dp).clip(CircleShape).clickable { placeGroupBet(true) }.testTag("big_eater_pizza_btn")
        ) {
          Box(contentAlignment = Alignment.Center) { Text("🍕", fontSize = 22.sp) }
        }
      }

      // Yellow Rounded Food Board (Pic 20)
      Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFFFDE047),
        border = BorderStroke(3.dp, Color.White),
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth().weight(1f)
      ) {
        Column(
          verticalArrangement = Arrangement.SpaceEvenly,
          modifier = Modifier.fillMaxSize().padding(10.dp)
        ) {
          for (row in 0 until 2) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
              for (col in 0 until 4) {
                val food = BIG_EATER_FOODS[row * 4 + col]
                val myBet = currentBets[food.key] ?: 0L
                val isLit = highlightKey == food.key
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.Center,
                  modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable { placeFoodBet(food) }
                    .testTag("big_eater_food_${food.key}")
                ) {
                  Surface(
                    shape = CircleShape,
                    color = if (isLit) Color(0xFFBBF7D0) else Color.White,
                    border = BorderStroke(if (isLit) 3.dp else 2.dp, if (isLit) Color(0xFFEA580C) else Color(0xFF16A34A)),
                    modifier = Modifier.size(58.dp)
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Text(food.emoji, fontSize = 28.sp)
                    }
                  }
                  Spacer(modifier = Modifier.height(3.dp))
                  Text(
                    text = if (myBet > 0L) LivoGameBettingChips.formatShort(myBet) else "win ${food.mult}X",
                    color = if (myBet > 0L) Color(0xFF15803D) else Color(0xFFDC2626),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center
                  )
                }
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      // 6 Pill Chips: 50K, 100K, 500K, 1M, 5M, 20M (Pic 20 style)
      StandardSixChipRow(
        selectedChip = selectedChip,
        onSelectChip = { selectedChip = it },
        tagPrefix = "big_eater",
        pillStyle = true
      )

      Spacer(modifier = Modifier.height(8.dp))

      // Balance & Today's profits Row (Pic 20)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = Color(0xFF22C55E),
          border = BorderStroke(1.5.dp, Color.White),
          modifier = Modifier.weight(1.2f).heightIn(min = 42.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
          ) {
            Text("🪙 ${LivoGameBettingChips.formatShort(walletBalance)}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
            Surface(shape = RoundedCornerShape(999.dp), color = Color(0xFFF59E0B)) {
              Text("Real", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
            }
          }
        }
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = Color.White,
          border = BorderStroke(1.dp, Color(0xFF22C55E)),
          modifier = Modifier.weight(0.8f)
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Today's profits", color = Color.White, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().background(Color(0xFF22C55E)).padding(vertical = 2.dp), textAlign = TextAlign.Center)
            Text(LivoGameBettingChips.formatShort(todayProfit), color = Color(0xFFEA580C), fontSize = 12.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(vertical = 2.dp))
          }
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      // History Strip with NEW badge (Pic 20)
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color(0xFFFFFBEB),
        border = BorderStroke(1.2.dp, Color(0xFFFDE047)),
        modifier = Modifier.fillMaxWidth()
      ) {
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)
        ) {
          itemsIndexed(history) { idx, item ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text(item.emoji, fontSize = 17.sp)
              if (idx == 0) Text("NEW", color = Color(0xFFEA580C), fontSize = 7.sp, fontWeight = FontWeight.Black)
            }
          }
        }
      }
    }

    // Pic 21: Cream Notepad Result Popup (Current Round Only)
    AnimatedVisibility(
      visible = phase == "RESULT",
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.align(Alignment.BottomCenter).zIndex(20f)
    ) {
      val winners = currentRoundWinnerList(currentUser, lastRoundStake, lastRoundWin)
      Surface(
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        color = Color(0xFFFFFDE7),
        border = BorderStroke(2.dp, Color(0xFF22C55E)),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.padding(16.dp)
        ) {
          Text(winningFood.emoji, fontSize = 38.sp)
          Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFDCFCE7)) {
            Text(
              "The ${roundNumber.toString().padStart(4, '0')} round's results: ${winningFood.name} (${winningFood.mult}X)",
              color = Color(0xFF15803D),
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
          }
          Text(
            text = when {
              lastRoundWin > 0L -> "🎉 You won +${LivoGameBettingChips.formatFull(lastRoundWin)} Coins!"
              lastRoundStake > 0L -> "Sorry, you just missed the jackpot~"
              else -> "No bet placed in this round"
            },
            color = if (lastRoundWin > 0L) Color(0xFF15803D) else Color(0xFF16A34A),
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
          )
          if (winners.isNotEmpty()) {
            winners.forEach { w ->
              Text(
                text = "👑 ${w.nickname}  +${LivoGameBettingChips.formatShort(w.amountWon)}",
                color = Color(0xFFEA580C),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Black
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
        splashResId = R.drawable.splash_big_eater,
        barColors = listOf(Color(0xFF16A34A), Color(0xFF4ADE80), Color(0xFF22C55E)),
        onFinished = { showSplash = false }
      )
    }
  }
}
