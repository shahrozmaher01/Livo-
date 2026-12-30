package com.example.ui.screens.gaming

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.gaming.*
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun RouletteGame(
  store: LivoGamingStore,
  uiState: LivoGamingUiState,
  onBack: () -> Unit
) {
  val scope = rememberCoroutineScope()
  val wheelAngle = remember { Animatable(0f) }

  var selectedBetType by remember { mutableStateOf(RouletteRules.BetType.RED) }
  var selectedNumber by remember { mutableIntStateOf(7) }
  var betAmount by remember { mutableLongStateOf(500L) }
  var isSpinning by remember { mutableStateOf(false) }
  var lastNumber by remember { mutableStateOf<Int?>(null) }
  var lastWin by remember { mutableLongStateOf(0L) }
  var resultBanner by remember { mutableStateOf<String?>(null) }
  var historyNumbers by remember { mutableStateOf<List<Int>>(emptyList()) }

  val wheelNumbers = RouletteRules.WHEEL_NUMBERS
  val sweep = 360f / wheelNumbers.size

  fun spin() {
    if (isSpinning) return
    val betDesc = if (selectedBetType == RouletteRules.BetType.SINGLE) "#$selectedNumber" else selectedBetType.label
    if (!store.placeBet("Roulette", betAmount, "Bet on $betDesc")) {
      resultBanner = "Not enough virtual coins. Tap + to refill demo coins."
      lastWin = 0L
      return
    }
    isSpinning = true
    resultBanner = "Ball spinning..."
    lastWin = 0L

    val winIdx = Random.nextInt(wheelNumbers.size)
    val winningNum = wheelNumbers[winIdx]
    val centerAngle = winIdx * sweep + sweep / 2f
    val currentMod = ((wheelAngle.value % 360f) + 360f) % 360f
    val desiredMod = ((270f - centerAngle) % 360f + 360f) % 360f
    val delta = ((desiredMod - currentMod + 360f) % 360f) + 360f * 4f

    scope.launch {
      wheelAngle.animateTo(
        targetValue = wheelAngle.value + delta,
        animationSpec = tween(
          durationMillis = if (uiState.animationsEnabled) 2800 else 300,
          easing = CubicBezierEasing(0.16f, 0.88f, 0.25f, 1f)
        )
      )
      lastNumber = winningNum
      historyNumbers = (listOf(winningNum) + historyNumbers).take(12)
      val payout = RouletteRules.calculatePayout(
        betType = selectedBetType,
        singleNumber = selectedNumber,
        betAmount = betAmount,
        winningNumber = winningNum
      )
      lastWin = payout
      val colorWord = when {
        winningNum == 0 -> "GREEN"
        RouletteRules.isRed(winningNum) -> "RED"
        else -> "BLACK"
      }
      if (payout > 0L) {
        store.creditWin("Roulette", payout, "Hit $winningNum ($colorWord)")
        resultBanner = "BALL ON $winningNum ($colorWord) • +${formatDemoCoins(payout)}!"
      } else {
        resultBanner = "Ball landed on $winningNum ($colorWord)"
      }
      store.recordGameResult(
        gameName = "Roulette",
        betAmount = betAmount,
        winAmount = payout,
        summary = "Number $winningNum ($colorWord)"
      )
      isSpinning = false
    }
  }

  CasinoTableBackdrop {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState()),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      CasinoGameTopBar(
        title = "ROULETTE",
        balance = uiState.balance,
        onBackClick = onBack,
        onAddCoins = { store.addDemoCoins(10_000L, "Roulette Refill") }
      )
      DemoCoinsBadge()
      Spacer(modifier = Modifier.height(8.dp))

      // History beads
      if (historyNumbers.isNotEmpty()) {
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          contentPadding = PaddingValues(horizontal = 14.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          items(historyNumbers) { n ->
            val bg = when {
              n == 0 -> Color(0xFF059669)
              RouletteRules.isRed(n) -> Color(0xFFB91C1C)
              else -> Color(0xFF18181B)
            }
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(bg)
                .border(1.dp, CasinoColors.GoldBright, CircleShape)
            ) {
              Text("$n", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            }
          }
        }
        Spacer(modifier = Modifier.height(8.dp))
      }

      // Wheel
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(230.dp)
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          val diameter = size.minDimension - 12f
          val radius = diameter / 2f
          val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
          val center = Offset(size.width / 2f, size.height / 2f)

          rotate(degrees = wheelAngle.value, pivot = center) {
            wheelNumbers.forEachIndexed { idx, n ->
              val segColor = when {
                n == 0 -> Color(0xFF059669)
                RouletteRules.isRed(n) -> Color(0xFFB91C1C)
                else -> Color(0xFF181420)
              }
              val start = idx * sweep
              drawArc(
                color = segColor,
                startAngle = start,
                sweepAngle = sweep,
                useCenter = true,
                topLeft = topLeft,
                size = Size(diameter, diameter)
              )
              drawArc(
                color = Color(0x88F5B727),
                startAngle = start,
                sweepAngle = sweep,
                useCenter = true,
                topLeft = topLeft,
                size = Size(diameter, diameter),
                style = Stroke(width = 1.6f)
              )
            }
          }
          // Outer gold rim
          drawCircle(
            color = Color(0xFFF5B727),
            radius = radius + 4f,
            center = center,
            style = Stroke(width = 10f)
          )
          // Orbiting ball indicator at top
          val ballOffset = Offset(center.x + (radius * 0.78f * cos(Math.toRadians(270.0))).toFloat(), center.y + (radius * 0.78f * sin(Math.toRadians(270.0))).toFloat())
          drawCircle(color = Color.White, radius = 9f, center = ballOffset)
          drawCircle(color = Color(0xFF2B1248), radius = radius * 0.45f, center = center)
          drawCircle(color = Color(0xFFFFE07D), radius = radius * 0.45f, center = center, style = Stroke(width = 4f))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = lastNumber?.toString() ?: "—",
            fontFamily = CinzelDisplayFont,
            color = CasinoColors.GoldBright,
            fontSize = 28.sp,
            fontWeight = FontWeight.ExtraBold
          )
          Text(
            text = when {
              lastNumber == null -> "SPIN"
              lastNumber == 0 -> "GREEN"
              RouletteRules.isRed(lastNumber!!) -> "RED"
              else -> "BLACK"
            },
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }

      AnimatedVisibility(visible = resultBanner != null, enter = fadeIn()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = if (lastWin > 0L) Color(0xCC065F46) else Color(0xCC3B134F),
          border = BorderStroke(1.2.dp, if (lastWin > 0L) CasinoColors.EmeraldWin else CasinoColors.GoldPrimary),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("roulette_result_banner")
        ) {
          Text(
            text = resultBanner.orEmpty(),
            fontFamily = CinzelDisplayFont,
            color = CasinoColors.GoldBright,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(8.dp)
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      // Betting Table Grid
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xCC12281F),
        border = BorderStroke(1.4.dp, CasinoColors.GoldPrimary.copy(alpha = 0.65f)),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp)
      ) {
        Column(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.padding(10.dp)
        ) {
          val row1 = listOf(RouletteRules.BetType.RED, RouletteRules.BetType.BLACK, RouletteRules.BetType.EVEN, RouletteRules.BetType.ODD)
          val row2 = listOf(RouletteRules.BetType.LOW, RouletteRules.BetType.HIGH, RouletteRules.BetType.ZERO)
          val row3 = listOf(RouletteRules.BetType.DOZEN_1, RouletteRules.BetType.DOZEN_2, RouletteRules.BetType.DOZEN_3)

          listOf(row1, row2, row3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
              row.forEach { betType ->
                val active = selectedBetType == betType
                val bg = when {
                  betType == RouletteRules.BetType.RED -> Color(0xFFB91C1C)
                  betType == RouletteRules.BetType.BLACK -> Color(0xFF18181B)
                  betType == RouletteRules.BetType.ZERO -> Color(0xFF059669)
                  else -> Color(0xFF1E3A30)
                }
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(bg)
                    .border(
                      width = if (active) 2.2.dp else 1.dp,
                      color = if (active) CasinoColors.GoldBright else Color.White.copy(alpha = 0.35f),
                      shape = RoundedCornerShape(10.dp)
                    )
                    .clickable(enabled = !isSpinning) { selectedBetType = betType }
                    .testTag("roulette_bet_${betType.name.lowercase()}")
                ) {
                  Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(betType.label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    Text("${betType.payoutMultiplier}x", color = CasinoColors.GoldBright, fontSize = 9.sp)
                  }
                }
              }
            }
          }

          // Quick Single Number Picker
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(if (selectedBetType == RouletteRules.BetType.SINGLE) Color(0x66F5B727) else Color(0x44000000))
              .border(
                1.dp,
                if (selectedBetType == RouletteRules.BetType.SINGLE) CasinoColors.GoldBright else Color.White.copy(alpha = 0.25f),
                RoundedCornerShape(10.dp)
              )
              .clickable(enabled = !isSpinning) { selectedBetType = RouletteRules.BetType.SINGLE }
              .padding(horizontal = 10.dp, vertical = 6.dp)
          ) {
            Text("Single Number (36x): #$selectedNumber", color = CasinoColors.IvoryText, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              FilledTonalButton(
                onClick = {
                  selectedNumber = if (selectedNumber <= 1) 36 else selectedNumber - 1
                  selectedBetType = RouletteRules.BetType.SINGLE
                },
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.size(34.dp)
              ) { Text("-") }
              FilledTonalButton(
                onClick = {
                  selectedNumber = if (selectedNumber >= 36) 1 else selectedNumber + 1
                  selectedBetType = RouletteRules.BetType.SINGLE
                },
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.size(34.dp)
              ) { Text("+") }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      Box(modifier = Modifier.padding(horizontal = 14.dp)) {
        CasinoChipSelector(
          amounts = listOf(50_000L, 100_000L, 500_000L, 1_000_000L, 5_000_000L),
          selectedAmount = betAmount,
          onSelect = { if (!isSpinning) betAmount = it }
        )
      }

      Spacer(modifier = Modifier.height(12.dp))

      GlossyGoldButton(
        text = if (isSpinning) "SPINNING..." else "SPIN ROULETTE (${formatDemoCoins(betAmount)})",
        enabled = !isSpinning,
        onClick = { spin() },
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp)
          .testTag("roulette_spin_button")
      )

      Spacer(modifier = Modifier.height(22.dp))
    }
  }
}
