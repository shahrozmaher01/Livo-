package com.example.ui.screens.games

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Menu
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class FarrisCabin(val key: String, val name: String, val emoji: String, val mult: Long, val isPizza: Boolean)

// Exact 8 cabins matching Pic 28
private val FARRIS_CABINS = listOf(
  FarrisCabin("turkey", "Chicken", "🍗", 45L, true),
  FarrisCabin("fish", "Fish", "🐟", 25L, true),
  FarrisCabin("burger", "Burger", "🍔", 15L, true),
  FarrisCabin("steak", "Steak", "🥩", 10L, true),
  FarrisCabin("cucumber", "Cucumber", "🥒", 5L, false),
  FarrisCabin("onion", "Onion", "🧅", 5L, false),
  FarrisCabin("banana", "Banana", "🍌", 5L, false),
  FarrisCabin("pineapple", "Pineapple", "🍍", 5L, false)
)

/**
 * Farris Wheel (Pics 26-29):
 * - Pic 27: Purple fireworks sky & balloons splash
 * - Pic 28: Night fireworks city skyline, 8-cabin glowing pink/purple Ferris wheel with golden star center timer,
 *           salad / pizza quick buttons, 50K..20M chips, Result strip with NEW, balance + Today's Earnings + auto bet
 * - Pic 29: Lavender star-banner result card showing current round result & earnings (current round only)
 */
@Composable
fun FarrisWheelGameScreen(
  currentUser: UserEntity?,
  repository: LivoRepository?,
  onBack: () -> Unit
) {
  val scope = rememberCoroutineScope()
  val userId = currentUser?.id.orEmpty()
  val (walletBalance, walletEngine) = rememberGameWalletBalance(userId, repository)
  val gameKey = LivoCentralGameId.FARRIS_WHEEL.key

  var showSplash by remember { mutableStateOf(true) }
  var selectedChip by remember { mutableLongStateOf(50_000L) }
  var autoBet by remember { mutableStateOf(false) }
  var roundNumber by remember { mutableIntStateOf(1334) }
  var phase by remember { mutableStateOf("BETTING") }
  var countdown by remember { mutableIntStateOf(12) }
  var highlightKey by remember { mutableStateOf<String?>(null) }
  var todayEarnings by remember { mutableLongStateOf(0L) }

  var currentBets by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
  var betTxIds by remember { mutableStateOf<List<Pair<String, Long>>>(emptyList()) }
  var winnerCabin by remember { mutableStateOf(FARRIS_CABINS[7]) }
  var lastRoundStake by remember { mutableLongStateOf(0L) }
  var lastRoundWin by remember { mutableLongStateOf(0L) }
  var history by remember { mutableStateOf(listOf(FARRIS_CABINS[2], FARRIS_CABINS[6], FARRIS_CABINS[5], FARRIS_CABINS[6], FARRIS_CABINS[7])) }
  var toastMsg by remember { mutableStateOf<String?>(null) }

  fun placeCabinBet(cabin: FarrisCabin) {
    if (phase != "BETTING") {
      toastMsg = "Wait for next round!"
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
    val txId = "FW-${UUID.randomUUID().toString().replace("-", "").take(12)}"
    scope.launch {
      val res = walletEngine.placeGameBet(
        userId = userId,
        gameId = gameKey,
        roundId = "R$roundNumber",
        selections = mapOf(cabin.key to selectedChip),
        txId = txId
      )
      res.fold(
        onSuccess = {
          currentBets = currentBets.toMutableMap().apply {
            this[cabin.key] = (this[cabin.key] ?: 0L) + selectedChip
          }
          betTxIds = betTxIds + (txId to selectedChip)
        },
        onFailure = { toastMsg = it.message ?: "Bet failed" }
      )
    }
  }

  fun placeGroupBet(isPizza: Boolean) {
    FARRIS_CABINS.filter { it.isPizza == isPizza }.forEach { placeCabinBet(it) }
  }

  LaunchedEffect(showSplash, roundNumber) {
    if (showSplash) return@LaunchedEffect
    phase = "BETTING"
    countdown = 12
    highlightKey = null
    while (countdown > 0) {
      delay(1000L)
      countdown -= 1
    }
    phase = "SPINNING"
    val picked = FARRIS_CABINS[Random.nextInt(FARRIS_CABINS.size)]
    repeat(16) { i ->
      highlightKey = FARRIS_CABINS[i % FARRIS_CABINS.size].key
      delay(90L + i * 7L)
    }
    highlightKey = picked.key
    winnerCabin = picked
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
          summary = if (share > 0L) "${picked.name} x${picked.mult} (+$share)" else "${picked.name} missed"
        )
      }
      if (payout > 0L) todayEarnings += payout
    }

    history = (listOf(picked) + history).take(12)
    phase = "RESULT"
    delay(3200L)
    currentBets = emptyMap()
    betTxIds = emptyList()
    roundNumber += 1
    if (autoBet && walletBalance >= selectedChip) {
      placeCabinBet(FARRIS_CABINS[7])
    }
  }

  Box(modifier = Modifier.fillMaxSize().testTag("farris_wheel_game_screen")) {
    Image(
      painter = painterResource(R.drawable.bg_farris_fireworks),
      contentDescription = null,
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize()
    )
    Box(modifier = Modifier.fillMaxSize().background(Color(0x992E1065)))

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
      // Top Controls Row (Pic 28)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
          }
          Text("Round: $roundNumber", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        IconButton(onClick = { toastMsg = "50K–20M Chips • 8-Cabin Night Wheel" }, modifier = Modifier.size(48.dp)) {
          Icon(Icons.Default.Menu, contentDescription = "Rules", tint = Color.White)
        }
      }

      // 8-Cabin Circular Ferris Wheel with Golden Star Countdown Center (Pic 28)
      BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxWidth().weight(1f)
      ) {
        val radiusDp = (minOf(maxWidth, maxHeight) * 0.36f).coerceIn(76.dp, 125.dp)

        // Glowing wheel ring behind cabins
        Box(
          modifier = Modifier
            .size(radiusDp * 2f)
            .clip(CircleShape)
            .background(Color(0x337C3AED))
            .padding(6.dp)
        )

        // Golden Star Center Countdown
        Surface(
          shape = CircleShape,
          color = Color(0xFFFDE047),
          border = BorderStroke(3.dp, Color(0xFFFB7185)),
          modifier = Modifier.size(72.dp)
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(if (phase == "BETTING") "${countdown}s" else "--", color = Color(0xFFB45309), fontSize = 20.sp, fontWeight = FontWeight.Black)
            Text("Select time", color = Color(0xFF92400E), fontSize = 8.sp, fontWeight = FontWeight.Bold)
          }
        }

        // 8 Orbiting Cabins
        FARRIS_CABINS.forEachIndexed { idx, cabin ->
          val angle = (idx * 45.0 - 90.0) * PI / 180.0
          val ox = radiusDp * cos(angle).toFloat()
          val oy = radiusDp * sin(angle).toFloat()
          val myBet = currentBets[cabin.key] ?: 0L
          val isLit = highlightKey == cabin.key
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (isLit) Color(0xFF2563EB) else Color(0xFFFB923C),
            border = BorderStroke(if (isLit) 2.5.dp else 1.5.dp, if (isLit) Color(0xFF93C5FD) else Color(0xFFFDE047)),
            modifier = Modifier
              .offset(x = ox, y = oy)
              .size(width = 58.dp, height = 52.dp)
              .clip(RoundedCornerShape(10.dp))
              .clickable { placeCabinBet(cabin) }
              .testTag("farris_cabin_${cabin.key}")
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
              Text(cabin.emoji, fontSize = 18.sp)
              Text(
                text = if (myBet > 0L) LivoGameBettingChips.formatShort(myBet) else "x${cabin.mult}",
                color = if (myBet > 0L) Color(0xFFFEF08A) else Color.White,
                fontSize = 9.sp,
                fontWeight = FontWeight.Black
              )
            }
          }
        }
      }

      // Salad / Pizza quick buttons (Pic 28)
      Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 2.dp)
      ) {
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = Color(0xFF7E22CE),
          border = BorderStroke(1.2.dp, Color(0xFF86EFAC)),
          modifier = Modifier.heightIn(min = 38.dp).clip(RoundedCornerShape(999.dp)).clickable { placeGroupBet(false) }
        ) {
          Text("🥗 salad", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = Color(0xFF7E22CE),
          border = BorderStroke(1.2.dp, Color(0xFFFDE047)),
          modifier = Modifier.heightIn(min = 38.dp).clip(RoundedCornerShape(999.dp)).clickable { placeGroupBet(true) }
        ) {
          Text("🍕 pizza", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
        }
      }

      // 6 Chip Buttons (50K, 100K, 500K, 1M, 5M, 20M)
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xCC5B21B6),
        border = BorderStroke(1.5.dp, Color(0xFFC4B5FD)),
        modifier = Modifier.fillMaxWidth()
      ) {
        StandardSixChipRow(
          selectedChip = selectedChip,
          onSelectChip = { selectedChip = it },
          tagPrefix = "farris_wheel",
          pillStyle = true,
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
        )
      }

      Spacer(modifier = Modifier.height(4.dp))

      // Result History Strip (Pic 28)
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xCC3B0764),
        border = BorderStroke(1.dp, Color(0xFFA78BFA)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
          Text("Result", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
          Spacer(modifier = Modifier.width(6.dp))
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(history) { idx, c ->
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(c.emoji, fontSize = 16.sp)
                if (idx == 0) Text("NEW", color = Color(0xFFFDE047), fontSize = 7.sp, fontWeight = FontWeight.Black)
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(4.dp))

      // Bottom Wallet / Today's Earnings / auto bet Row (Pic 28)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)
      ) {
        Surface(shape = RoundedCornerShape(999.dp), color = Color(0xFF1E1B4B), border = BorderStroke(1.dp, Color(0xFFC4B5FD)), modifier = Modifier.weight(1f)) {
          Text("🪙 ${LivoGameBettingChips.formatShort(walletBalance)}", color = Color(0xFFFDE047), fontSize = 11.5.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 8.dp))
        }
        Surface(shape = RoundedCornerShape(999.dp), color = Color(0xFF1E1B4B), border = BorderStroke(1.dp, Color(0xFFC4B5FD)), modifier = Modifier.weight(1f)) {
          Text("Today: ${LivoGameBettingChips.formatShort(todayEarnings)}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 8.dp))
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = if (autoBet) Color(0xFF16A34A) else Color(0xFFD97706),
          border = BorderStroke(1.2.dp, Color(0xFFFEF08A)),
          modifier = Modifier.heightIn(min = 42.dp).clip(RoundedCornerShape(999.dp)).clickable { autoBet = !autoBet }.testTag("farris_auto_btn")
        ) {
          Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
            Text(if (autoBet) "auto ON" else "auto bet", color = Color(0xFF1E1B4B), fontSize = 11.sp, fontWeight = FontWeight.Black)
          }
        }
      }
    }

    // Pic 29: Lavender Star-Banner Result Overlay (Current Round Only)
    AnimatedVisibility(
      visible = phase == "RESULT",
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.align(Alignment.BottomCenter).zIndex(20f)
    ) {
      val winners = currentRoundWinnerList(currentUser, lastRoundStake, lastRoundWin)
      Surface(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = Color(0xEE8B5CF6),
        border = BorderStroke(2.dp, Color(0xFFFDE047)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.padding(16.dp)
        ) {
          Text("⭐", fontSize = 26.sp)
          Text("Round $roundNumber Result:", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
          Row(horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text("Current Earnings: 🪙 ${LivoGameBettingChips.formatFull(lastRoundWin)}", color = Color(0xFFFDE047), fontSize = 12.sp, fontWeight = FontWeight.Black)
              Text("Current Bet: 🪙 ${LivoGameBettingChips.formatFull(lastRoundStake)}", color = Color.White, fontSize = 11.5.sp)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text(winnerCabin.emoji, fontSize = 34.sp)
              Text("x${winnerCabin.mult}", color = Color(0xFFFDE047), fontSize = 14.sp, fontWeight = FontWeight.Black)
            }
          }
          Text("Ranking in this Round:", color = Color(0xFFEDE9FE), fontSize = 12.sp, fontWeight = FontWeight.Bold)
          if (winners.isEmpty()) {
            Text(if (lastRoundStake > 0L) "No win this round" else "You placed no bets this round", color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp)
          } else {
            winners.forEach { w ->
              Text("#${w.rank} ${w.nickname}  +${LivoGameBettingChips.formatShort(w.amountWon)}", color = Color(0xFFFDE047), fontSize = 12.sp, fontWeight = FontWeight.Black)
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
        splashResId = R.drawable.splash_farris_wheel,
        barColors = listOf(Color(0xFFA855F7), Color(0xFFF472B6), Color(0xFF38BDF8)),
        onFinished = { showSplash = false }
      )
    }
  }
}
