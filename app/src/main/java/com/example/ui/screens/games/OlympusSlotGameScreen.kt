package com.example.ui.screens.games

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import kotlin.random.Random

private data class OlympusGem(val code: String, val emoji: String, val color: Color, val mult: Long)

private val OLYMPUS_GEMS = listOf(
  OlympusGem("RED", "♦️", Color(0xFF991B1B), 1L),
  OlympusGem("PURPLE", "🔻", Color(0xFF6B21A8), 1L),
  OlympusGem("YELLOW", "🟡", Color(0xFFA16207), 1L),
  OlympusGem("GREEN", "💚", Color(0xFF166534), 1L),
  OlympusGem("HOURGLASS", "⏳", Color(0xFF0E7490), 2L),
  OlympusGem("RING", "💍", Color(0xFF9D174D), 3L),
  OlympusGem("CROWN", "👑", Color(0xFFB45309), 5L),
  OlympusGem("ORB", "🔮", Color(0xFF4F46E5), 10L)
)

/**
 * Gates of Olympus 6x5 Tumble Slot (Pics 22-25).
 * Starting bet: 10,000 (10K), stepping through 10K / 50K / 100K / 500K / 1M / 5M / 20M.
 */
@Composable
fun OlympusSlotGameScreen(
  currentUser: UserEntity?,
  repository: LivoRepository?,
  onBack: () -> Unit
) {
  val scope = rememberCoroutineScope()
  val userId = currentUser?.id.orEmpty()
  val (walletBalance, walletEngine) = rememberGameWalletBalance(userId, repository)
  val gameKey = LivoCentralGameId.OLYMPUS.key

  var showSplash by remember { mutableStateOf(true) }
  var betIndex by remember { mutableIntStateOf(0) } // Starts at 10,000
  val currentBet = STANDARD_SPIN_BETS[betIndex]
  var isSpinning by remember { mutableStateOf(false) }
  var isTurbo by remember { mutableStateOf(false) }
  var isAuto by remember { mutableStateOf(false) }
  var lastWin by remember { mutableLongStateOf(0L) }
  var toastMsg by remember { mutableStateOf<String?>(null) }

  var grid by remember {
    mutableStateOf(List(30) { OLYMPUS_GEMS[it % OLYMPUS_GEMS.size] })
  }

  fun performSpin() {
    if (isSpinning) return
    if (walletEngine == null || userId.isBlank()) {
      toastMsg = "Sign in to spin"
      isAuto = false
      return
    }
    if (walletBalance < currentBet) {
      toastMsg = "Need ${LivoGameBettingChips.formatFull(currentBet)} coins"
      isAuto = false
      return
    }
    isSpinning = true
    val roundId = "OL-${UUID.randomUUID().toString().replace("-", "").take(10)}"
    val txId = "OLB-${UUID.randomUUID().toString().replace("-", "").take(12)}"
    scope.launch {
      val betRes = walletEngine.placeGameBet(
        userId = userId,
        gameId = gameKey,
        roundId = roundId,
        selections = mapOf("spin" to currentBet),
        txId = txId
      )
      if (betRes.isFailure) {
        toastMsg = betRes.exceptionOrNull()?.message ?: "Spin failed"
        isSpinning = false
        isAuto = false
        return@launch
      }
      repeat(if (isTurbo) 4 else 8) {
        grid = List(30) { OLYMPUS_GEMS[Random.nextInt(OLYMPUS_GEMS.size)] }
        delay(if (isTurbo) 50L else 90L)
      }
      val finalGrid = List(30) { OLYMPUS_GEMS[Random.nextInt(OLYMPUS_GEMS.size)] }
      grid = finalGrid
      val counts = finalGrid.groupingBy { it.code }.eachCount()
      val best = counts.entries.filter { it.key != "ORB" }.maxByOrNull { it.value }
      val orbCount = counts["ORB"] ?: 0
      val winAmount = if ((best?.value ?: 0) >= 6) {
        val base = OLYMPUS_GEMS.firstOrNull { it.code == best?.key }?.mult ?: 1L
        val mult = (if (orbCount > 0) orbCount * 2L else 1L).coerceAtMost(10L)
        (currentBet * base * mult) / 2L
      } else 0L
      lastWin = winAmount

      walletEngine.settleGamePayout(
        userId = userId,
        betTxId = txId,
        gameId = gameKey,
        roundId = roundId,
        stakeAmount = currentBet,
        wonAmount = winAmount,
        isWin = winAmount > 0L,
        summary = if (winAmount > 0L) "Olympus tumble win (+$winAmount)" else "No tumble"
      )
      if (winAmount > 0L) toastMsg = "ZEUS WIN +${LivoGameBettingChips.formatFull(winAmount)}!"
      isSpinning = false
      if (isAuto) {
        delay(if (isTurbo) 350L else 650L)
        if (isAuto) performSpin()
      }
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Brush.verticalGradient(listOf(Color(0xFF312E81), Color(0xFF581C87), Color(0xFF1E1B4B))))
      .testTag("olympus_game_screen")
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
      // Top Bar with Zeus hero crop (Pic 25)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Column {
          IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color(0xFFFDE047))
          }
          Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFF1E1B4B), border = BorderStroke(1.2.dp, Color(0xFFFBBF24))) {
            Text(
              text = "🪙 ${LivoGameBettingChips.formatShort(walletBalance)}",
              color = Color(0xFFFDE047),
              fontSize = 11.sp,
              fontWeight = FontWeight.Black,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
          }
        }
        Image(
          painter = painterResource(R.drawable.hero_olympus_zeus),
          contentDescription = "Zeus",
          contentScale = ContentScale.Crop,
          modifier = Modifier.size(width = 120.dp, height = 74.dp).clip(RoundedCornerShape(10.dp))
        )
        IconButton(onClick = { toastMsg = "Bet starts at 10,000 • 6x5 Tumble" }, modifier = Modifier.size(48.dp)) {
          Icon(Icons.Default.Menu, contentDescription = "Info", tint = Color(0xFFFDE047))
        }
      }

      // Banner: HIT ORB TO MULTIPLY TUMBLE WIN (Pic 25)
      Surface(
        shape = RoundedCornerShape(6.dp),
        color = Color(0xFF451A03),
        border = BorderStroke(1.5.dp, Color(0xFFF59E0B)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Text(
          text = "HIT 🔮 TO MULTIPLY TUMBLE WIN",
          color = Color(0xFFFDE68A),
          fontSize = 11.sp,
          fontWeight = FontWeight.Black,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(vertical = 4.dp)
        )
      }

      Spacer(modifier = Modifier.height(6.dp))

      // 6x5 Golden Framed Purple Reel Grid (Pic 25)
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF2E1065),
        border = BorderStroke(3.dp, Color(0xFFFBBF24)),
        modifier = Modifier.fillMaxWidth().weight(1f)
      ) {
        Column(
          verticalArrangement = Arrangement.spacedBy(3.dp),
          modifier = Modifier.fillMaxSize().padding(5.dp)
        ) {
          for (r in 0 until 5) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth().weight(1f)) {
              for (c in 0 until 6) {
                val gem = grid[r * 6 + c]
                Surface(
                  shape = RoundedCornerShape(5.dp),
                  color = gem.color.copy(alpha = 0.85f),
                  border = BorderStroke(0.8.dp, Color(0xFFFDE047).copy(alpha = 0.6f)),
                  modifier = Modifier.weight(1f).fillMaxHeight()
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Text(gem.emoji, fontSize = 18.sp)
                  }
                }
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(4.dp))

      // GOOD LUCK + BET / WIN Readouts
      Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
      ) {
        Text("BET: ${LivoGameBettingChips.formatFull(currentBet)}", color = Color(0xFFF87171), fontSize = 11.5.sp, fontWeight = FontWeight.Black)
        Text("GOOD LUCK", color = Color(0xFFFDE047), fontSize = 11.sp, fontWeight = FontWeight.Black)
        Text("WIN: ${LivoGameBettingChips.formatFull(lastWin)}", color = Color(0xFFFDE047), fontSize = 11.5.sp, fontWeight = FontWeight.Black)
      }

      Spacer(modifier = Modifier.height(4.dp))

      // Winged Golden SPIN Control Row: OFF | - | SPIN | + | AUTO (Pic 25)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
      ) {
        Surface(
          shape = CircleShape,
          color = if (isTurbo) Color(0xFF0EA5E9) else Color(0xFF475569),
          border = BorderStroke(1.5.dp, Color(0xFF93C5FD)),
          modifier = Modifier.size(48.dp).clip(CircleShape).clickable { isTurbo = !isTurbo }.testTag("olympus_turbo_btn")
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text(if (isTurbo) "ON" else "OFF", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
          }
        }
        Surface(
          shape = CircleShape,
          color = Color(0xFF64748B),
          border = BorderStroke(1.5.dp, Color(0xFFFDE047)),
          modifier = Modifier.size(48.dp).clip(CircleShape).clickable(enabled = !isSpinning && betIndex > 0) {
            betIndex = (betIndex - 1).coerceAtLeast(0)
          }.testTag("olympus_bet_minus")
        ) {
          Box(contentAlignment = Alignment.Center) { Text("−", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black) }
        }
        Surface(
          shape = CircleShape,
          color = Color(0xFFEAB308),
          border = BorderStroke(3.dp, Color(0xFFFEF9C3)),
          shadowElevation = 6.dp,
          modifier = Modifier.size(64.dp).clip(CircleShape).clickable(enabled = !isSpinning) { performSpin() }.testTag("olympus_spin_btn")
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text(if (isSpinning) "..." else "↻", color = Color(0xFF451A03), fontSize = 26.sp, fontWeight = FontWeight.Black)
          }
        }
        Surface(
          shape = CircleShape,
          color = Color(0xFF64748B),
          border = BorderStroke(1.5.dp, Color(0xFFFDE047)),
          modifier = Modifier.size(48.dp).clip(CircleShape).clickable(enabled = !isSpinning && betIndex < STANDARD_SPIN_BETS.lastIndex) {
            betIndex = (betIndex + 1).coerceAtMost(STANDARD_SPIN_BETS.lastIndex)
          }.testTag("olympus_bet_plus")
        ) {
          Box(contentAlignment = Alignment.Center) { Text("+", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black) }
        }
        Surface(
          shape = CircleShape,
          color = if (isAuto) Color(0xFF16A34A) else Color(0xFF475569),
          border = BorderStroke(1.5.dp, Color(0xFF93C5FD)),
          modifier = Modifier.size(48.dp).clip(CircleShape).clickable {
            isAuto = !isAuto
            if (isAuto && !isSpinning) performSpin()
          }.testTag("olympus_auto_btn")
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text(if (isAuto) "STOP" else "AUTO", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Black)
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
        splashResId = R.drawable.splash_olympus_dark,
        secondarySplashResId = R.drawable.splash_olympus,
        barColors = listOf(Color(0xFF06B6D4), Color(0xFF38BDF8), Color(0xFF22D3EE)),
        versionText = "version: 0c8989e",
        onFinished = { showSplash = false }
      )
    }
  }
}
