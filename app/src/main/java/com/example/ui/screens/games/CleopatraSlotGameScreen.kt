package com.example.ui.screens.games

import androidx.compose.foundation.BorderStroke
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

private data class EgyptSymbol(val code: String, val label: String, val bg: Color, val fg: Color, val payoutMult: Long)

private val CLEO_SYMBOLS = listOf(
  EgyptSymbol("WILD", "👑\nWILD", Color(0xFFB45309), Color(0xFFFDE047), 5L),
  EgyptSymbol("SCAT", "🔺\nSCAT", Color(0xFF92400E), Color(0xFFFEF08A), 4L),
  EgyptSymbol("ANUBIS", "🐺", Color(0xFF1E3A8A), Color(0xFF93C5FD), 3L),
  EgyptSymbol("HORUS", "🦅", Color(0xFF115E59), Color(0xFF5EEAD4), 3L),
  EgyptSymbol("PYRAMID", "🟨", Color(0xFF713F12), Color(0xFFFDE047), 2L),
  EgyptSymbol("A", "A", Color(0xFF7F1D1D), Color(0xFFFCA5A5), 1L),
  EgyptSymbol("K", "K", Color(0xFF78350F), Color(0xFFFCD34D), 1L),
  EgyptSymbol("Q", "Q", Color(0xFF14532D), Color(0xFF86EFAC), 1L),
  EgyptSymbol("J", "J", Color(0xFF581C87), Color(0xFFD8B4FE), 1L),
  EgyptSymbol("10", "10", Color(0xFF1E293B), Color(0xFF93C5FD), 1L)
)

/**
 * Cleopatra 5x4 Tumble Slot (Pics 10-13).
 * Starting bet: 10,000 (10K), stepping through 10K / 50K / 100K / 500K / 1M / 5M / 20M.
 */
@Composable
fun CleopatraSlotGameScreen(
  currentUser: UserEntity?,
  repository: LivoRepository?,
  onBack: () -> Unit
) {
  val scope = rememberCoroutineScope()
  val userId = currentUser?.id.orEmpty()
  val (walletBalance, walletEngine) = rememberGameWalletBalance(userId, repository)
  val gameKey = LivoCentralGameId.CLEOPATRA.key

  var showSplash by remember { mutableStateOf(true) }
  var betIndex by remember { mutableIntStateOf(0) } // Starts at 10,000 (10K)
  val currentBet = STANDARD_SPIN_BETS[betIndex]
  var isSpinning by remember { mutableStateOf(false) }
  var isTurbo by remember { mutableStateOf(false) }
  var isAuto by remember { mutableStateOf(false) }
  var activeMultIdx by remember { mutableIntStateOf(0) }
  var lastWin by remember { mutableLongStateOf(0L) }
  var toastMsg by remember { mutableStateOf<String?>(null) }

  var grid by remember {
    mutableStateOf(List(20) { CLEO_SYMBOLS[it % CLEO_SYMBOLS.size] })
  }

  val mults = listOf(1, 2, 3, 5)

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
    val roundId = "CL-${UUID.randomUUID().toString().replace("-", "").take(10)}"
    val txId = "CLB-${UUID.randomUUID().toString().replace("-", "").take(12)}"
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
      val ticks = if (isTurbo) 4 else 8
      repeat(ticks) {
        grid = List(20) { CLEO_SYMBOLS[Random.nextInt(CLEO_SYMBOLS.size)] }
        delay(if (isTurbo) 55L else 95L)
      }
      val finalGrid = List(20) { CLEO_SYMBOLS[Random.nextInt(CLEO_SYMBOLS.size)] }
      grid = finalGrid
      val counts = finalGrid.groupingBy { it.code }.eachCount()
      val bestSym = counts.entries.maxByOrNull { it.value }
      val wildCount = counts["WILD"] ?: 0
      val winHits = (bestSym?.value ?: 0) + (if (bestSym?.key != "WILD") wildCount else 0)
      val matchedMult = when {
        winHits >= 7 -> 5
        winHits >= 5 -> 3
        winHits >= 4 -> 2
        else -> 0
      }
      activeMultIdx = when (matchedMult) {
        5 -> 3
        3 -> 2
        2 -> 1
        else -> 0
      }
      val symPayout = CLEO_SYMBOLS.firstOrNull { it.code == bestSym?.key }?.payoutMult ?: 1L
      val winAmount = if (matchedMult > 0) (currentBet * matchedMult * symPayout) / 2L else 0L
      lastWin = winAmount

      walletEngine.settleGamePayout(
        userId = userId,
        betTxId = txId,
        gameId = gameKey,
        roundId = roundId,
        stakeAmount = currentBet,
        wonAmount = winAmount,
        isWin = winAmount > 0L,
        summary = if (winAmount > 0L) "x$matchedMult tumble win (+$winAmount)" else "No match"
      )
      if (winAmount > 0L) {
        toastMsg = "WIN +${LivoGameBettingChips.formatFull(winAmount)}!"
      }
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
      .background(Brush.verticalGradient(listOf(Color(0xFF78350F), Color(0xFF450A0A), Color(0xFF1C1917))))
      .testTag("cleopatra_game_screen")
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
      // Top Gold Bar: Balance & Menu
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color(0xFFFDE047))
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = Color(0xFF451A03),
          border = BorderStroke(1.5.dp, Color(0xFFFBBF24))
        ) {
          Text(
            text = "🪙 ${LivoGameBettingChips.formatFull(walletBalance)}",
            color = Color(0xFFFDE047),
            fontSize = 12.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
          )
        }
        IconButton(onClick = { toastMsg = "Bet starts at 10,000 • 5x4 Wild Reel" }, modifier = Modifier.size(48.dp)) {
          Icon(Icons.Default.Menu, contentDescription = "Info", tint = Color(0xFFFDE047))
        }
      }

      // Top Multiplier Bar: x1 x2 x3 x5 (Pic 13)
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF115E59),
        border = BorderStroke(2.dp, Color(0xFFFBBF24)),
        modifier = Modifier.fillMaxWidth(0.85f)
      ) {
        Row(
          horizontalArrangement = Arrangement.SpaceEvenly,
          modifier = Modifier.padding(vertical = 5.dp)
        ) {
          mults.forEachIndexed { idx, m ->
            Text(
              text = "x$m",
              color = if (activeMultIdx == idx) Color(0xFFFDE047) else Color(0xFF0F172A),
              fontSize = 18.sp,
              fontWeight = FontWeight.Black
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      // 5x4 Egyptian Reel Frame (Pic 13)
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF2B0B0B),
        border = BorderStroke(3.dp, Color(0xFFF59E0B)),
        modifier = Modifier.fillMaxWidth().weight(1f)
      ) {
        Column(
          verticalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier.fillMaxSize().padding(6.dp)
        ) {
          for (r in 0 until 4) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth().weight(1f)) {
              for (c in 0 until 5) {
                val sym = grid[r * 5 + c]
                Surface(
                  shape = RoundedCornerShape(6.dp),
                  color = sym.bg,
                  border = BorderStroke(1.dp, Color(0xFFFBBF24).copy(alpha = 0.7f)),
                  modifier = Modifier.weight(1f).fillMaxHeight()
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Text(
                      text = sym.label,
                      color = sym.fg,
                      fontSize = if (sym.code == "WILD" || sym.code == "SCAT") 9.sp else 16.sp,
                      fontWeight = FontWeight.Black,
                      lineHeight = 10.sp,
                      textAlign = TextAlign.Center
                    )
                  }
                }
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      // Bet & Win Readout Row (Starting at 10,000)
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = Color(0xFF451A03),
          border = BorderStroke(1.2.dp, Color(0xFFFBBF24)),
          modifier = Modifier.weight(1f)
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(4.dp)) {
            Text("BET", color = Color(0xFFFCD34D), fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Text(LivoGameBettingChips.formatFull(currentBet), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
          }
        }
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = Color(0xFF451A03),
          border = BorderStroke(1.2.dp, Color(0xFFFBBF24)),
          modifier = Modifier.weight(1f)
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(4.dp)) {
            Text("WIN", color = Color(0xFFFCD34D), fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Text(LivoGameBettingChips.formatFull(lastWin), color = Color(0xFFFDE047), fontSize = 12.sp, fontWeight = FontWeight.Black)
          }
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      // Bottom Egyptian Control Console: TURBO | - | SPIN | + | AUTO (Pic 13)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
      ) {
        Surface(
          shape = CircleShape,
          color = if (isTurbo) Color(0xFFF59E0B) else Color(0xFF78350F),
          border = BorderStroke(1.5.dp, Color(0xFFFDE047)),
          modifier = Modifier.size(48.dp).clip(CircleShape).clickable { isTurbo = !isTurbo }.testTag("cleopatra_turbo_btn")
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text("⚡\nTURBO", color = Color.White, fontSize = 8.sp, lineHeight = 9.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
          }
        }
        Surface(
          shape = CircleShape,
          color = Color(0xFF57534E),
          border = BorderStroke(1.5.dp, Color(0xFFFBBF24)),
          modifier = Modifier.size(48.dp).clip(CircleShape).clickable(enabled = !isSpinning && betIndex > 0) {
            betIndex = (betIndex - 1).coerceAtLeast(0)
          }.testTag("cleopatra_bet_minus")
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text("−", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
          }
        }
        Surface(
          shape = CircleShape,
          color = Color(0xFF0F766E),
          border = BorderStroke(3.dp, Color(0xFFFDE047)),
          shadowElevation = 6.dp,
          modifier = Modifier.size(64.dp).clip(CircleShape).clickable(enabled = !isSpinning) {
            performSpin()
          }.testTag("cleopatra_spin_btn")
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text(if (isSpinning) "..." else "↻", color = Color(0xFFFDE047), fontSize = 26.sp, fontWeight = FontWeight.Black)
          }
        }
        Surface(
          shape = CircleShape,
          color = Color(0xFF57534E),
          border = BorderStroke(1.5.dp, Color(0xFFFBBF24)),
          modifier = Modifier.size(48.dp).clip(CircleShape).clickable(enabled = !isSpinning && betIndex < STANDARD_SPIN_BETS.lastIndex) {
            betIndex = (betIndex + 1).coerceAtMost(STANDARD_SPIN_BETS.lastIndex)
          }.testTag("cleopatra_bet_plus")
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text("+", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
          }
        }
        Surface(
          shape = CircleShape,
          color = if (isAuto) Color(0xFF16A34A) else Color(0xFF78350F),
          border = BorderStroke(1.5.dp, Color(0xFFFDE047)),
          modifier = Modifier.size(48.dp).clip(CircleShape).clickable {
            isAuto = !isAuto
            if (isAuto && !isSpinning) performSpin()
          }.testTag("cleopatra_auto_btn")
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
        splashResId = R.drawable.splash_cleopatra,
        secondarySplashResId = R.drawable.splash_cleopatra_load,
        barColors = listOf(Color(0xFF16A34A), Color(0xFF4ADE80), Color(0xFF22C55E)),
        versionText = "Ver: 26.12.1016",
        onFinished = { showSplash = false }
      )
    }
  }
}
