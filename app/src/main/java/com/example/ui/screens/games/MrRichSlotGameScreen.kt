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

private data class RichSymbol(val code: String, val emoji: String, val tint: Color, val weight: Long)

private val MR_RICH_SYMBOLS = listOf(
  RichSymbol("GOLD", "🪙", Color(0xFF854D0E), 4L),
  RichSymbol("WHISKEY", "🥃", Color(0xFF1E3A8A), 3L),
  RichSymbol("CASH", "💵", Color(0xFF14532D), 3L),
  RichSymbol("BANK", "🏦", Color(0xFF9A3412), 5L),
  RichSymbol("CIGAR", "🚬", Color(0xFF0E7490), 2L),
  RichSymbol("CAR", "🏎️", Color(0xFF991B1B), 4L),
  RichSymbol("WATCH", "⌚", Color(0xFF6B21A8), 3L)
)

/**
 * Mr Rich 5x3 Vault Slot (Pics 14-17).
 * Starting bet: 10,000 (10K), stepping through 10K / 50K / 100K / 500K / 1M / 5M / 20M.
 */
@Composable
fun MrRichSlotGameScreen(
  currentUser: UserEntity?,
  repository: LivoRepository?,
  onBack: () -> Unit
) {
  val scope = rememberCoroutineScope()
  val userId = currentUser?.id.orEmpty()
  val (walletBalance, walletEngine) = rememberGameWalletBalance(userId, repository)
  val gameKey = LivoCentralGameId.MR_RICH.key

  var showSplash by remember { mutableStateOf(true) }
  var betIndex by remember { mutableIntStateOf(0) } // Starts at 10,000
  val currentBet = STANDARD_SPIN_BETS[betIndex]
  var isSpinning by remember { mutableStateOf(false) }
  var isFast by remember { mutableStateOf(false) }
  var isAuto by remember { mutableStateOf(false) }
  var lastWin by remember { mutableLongStateOf(0L) }
  var toastMsg by remember { mutableStateOf<String?>(null) }

  var grid by remember {
    mutableStateOf(List(15) { MR_RICH_SYMBOLS[it % MR_RICH_SYMBOLS.size] })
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
    val roundId = "MR-${UUID.randomUUID().toString().replace("-", "").take(10)}"
    val txId = "MRB-${UUID.randomUUID().toString().replace("-", "").take(12)}"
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
      repeat(if (isFast) 4 else 8) {
        grid = List(15) { MR_RICH_SYMBOLS[Random.nextInt(MR_RICH_SYMBOLS.size)] }
        delay(if (isFast) 50L else 95L)
      }
      val finalGrid = List(15) { MR_RICH_SYMBOLS[Random.nextInt(MR_RICH_SYMBOLS.size)] }
      grid = finalGrid
      val counts = finalGrid.groupingBy { it.code }.eachCount()
      val best = counts.entries.maxByOrNull { it.value }
      val hits = best?.value ?: 0
      val winAmount = when {
        hits >= 6 -> currentBet * 5L
        hits >= 4 -> currentBet * 2L
        hits == 3 && Random.nextFloat() < 0.45f -> (currentBet * 3L) / 2L
        else -> 0L
      }
      lastWin = winAmount
      walletEngine.settleGamePayout(
        userId = userId,
        betTxId = txId,
        gameId = gameKey,
        roundId = roundId,
        stakeAmount = currentBet,
        wonAmount = winAmount,
        isWin = winAmount > 0L,
        summary = if (winAmount > 0L) "Mr Rich vault win (+$winAmount)" else "No win"
      )
      if (winAmount > 0L) toastMsg = "WIN +${LivoGameBettingChips.formatFull(winAmount)}!"
      isSpinning = false
      if (isAuto) {
        delay(if (isFast) 300L else 600L)
        if (isAuto) performSpin()
      }
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Brush.verticalGradient(listOf(Color(0xFF4C1D95), Color(0xFF2E1065), Color(0xFF140729))))
      .testTag("mr_rich_game_screen")
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
      // Top Gold Vault Header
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
          color = Color(0xFF1E1B4B),
          border = BorderStroke(1.5.dp, Color(0xFF22C55E))
        ) {
          Text(
            text = "🪙 ${LivoGameBettingChips.formatFull(walletBalance)}",
            color = Color(0xFFFDE047),
            fontSize = 12.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
          )
        }
        IconButton(onClick = { toastMsg = "Total Bet starts at 10,000 • 5x3 Vault" }, modifier = Modifier.size(48.dp)) {
          Icon(Icons.Default.Menu, contentDescription = "Info", tint = Color(0xFFFDE047))
        }
      }

      // GRAND / MAJOR / MINOR / MINI Jackpot Bar (Pic 17)
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        val tiers = listOf(
          Triple("GRAND", currentBet * 19L, Color(0xFF991B1B)),
          Triple("MAJOR", currentBet * 14L, Color(0xFF5B21B6)),
          Triple("MINOR", currentBet * 9L, Color(0xFF1E40AF)),
          Triple("MINI", currentBet * 4L, Color(0xFF166534))
        )
        tiers.forEach { (label, valAmt, bg) ->
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = bg,
            border = BorderStroke(1.2.dp, Color(0xFFFBBF24)),
            modifier = Modifier.weight(1f)
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 3.dp)) {
              Text(label, color = Color(0xFFFDE047), fontSize = 8.sp, fontWeight = FontWeight.Black)
              Text(LivoGameBettingChips.formatShort(valAmt), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      // 5x3 Purple Vault Reels (Pic 17)
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF3B0764),
        border = BorderStroke(3.dp, Color(0xFFFBBF24)),
        modifier = Modifier.fillMaxWidth().weight(1f)
      ) {
        Column(
          verticalArrangement = Arrangement.spacedBy(5.dp),
          modifier = Modifier.fillMaxSize().padding(8.dp)
        ) {
          for (r in 0 until 3) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth().weight(1f)) {
              for (c in 0 until 5) {
                val sym = grid[r * 5 + c]
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = sym.tint,
                  border = BorderStroke(1.4.dp, Color(0xFFFDE047).copy(alpha = 0.75f)),
                  modifier = Modifier.weight(1f).fillMaxHeight()
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Text(sym.emoji, fontSize = 26.sp)
                  }
                }
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      // Bottom Console: - TOTAL BET + | WIN | FAST | BIG GREEN SPIN (Pic 17)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
      ) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = Color(0xFF1E1B4B),
          border = BorderStroke(1.4.dp, Color(0xFF60A5FA)),
          modifier = Modifier.weight(1.35f)
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.padding(4.dp)) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF2563EB)).clickable(enabled = !isSpinning && betIndex > 0) {
                betIndex = (betIndex - 1).coerceAtLeast(0)
              }.testTag("mr_rich_bet_minus")
            ) { Text("−", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text("TOTAL BET", color = Color(0xFF93C5FD), fontSize = 8.sp, fontWeight = FontWeight.Bold)
              Text(LivoGameBettingChips.formatShort(currentBet), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
            }
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF2563EB)).clickable(enabled = !isSpinning && betIndex < STANDARD_SPIN_BETS.lastIndex) {
                betIndex = (betIndex + 1).coerceAtMost(STANDARD_SPIN_BETS.lastIndex)
              }.testTag("mr_rich_bet_plus")
            ) { Text("+", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black) }
          }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(0.65f)) {
          Text("WIN", color = Color(0xFFFDE047), fontSize = 9.sp, fontWeight = FontWeight.Black)
          Text(LivoGameBettingChips.formatShort(lastWin), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
        }
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = if (isFast) Color(0xFF0EA5E9) else Color(0xFF1E3A8A),
          border = BorderStroke(1.2.dp, Color(0xFF7DD3FC)),
          modifier = Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).clickable { isFast = !isFast }.testTag("mr_rich_fast_btn")
        ) {
          Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
            Text("FAST", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
          }
        }
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = Color(0xFF22C55E),
          border = BorderStroke(2.dp, Color(0xFFFEF08A)),
          modifier = Modifier
            .weight(0.95f)
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = !isSpinning) { performSpin() }
            .testTag("mr_rich_spin_btn")
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center, modifier = Modifier.padding(vertical = 4.dp)) {
            Text(if (isSpinning) "..." else "SPIN", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)
            Text(if (isAuto) "AUTO ON" else "TAP SPIN", color = Color(0xFFDCFCE7), fontSize = 7.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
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
        splashResId = R.drawable.splash_mr_rich,
        secondarySplashResId = R.drawable.splash_mr_rich_load,
        barColors = listOf(Color(0xFFEC4899), Color(0xFFC084FC), Color(0xFFF472B6)),
        versionText = "Ver: 26.12.1043",
        onFinished = { showSplash = false }
      )
    }
  }
}
