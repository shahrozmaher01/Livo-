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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.gaming.*
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun LuckyWheelGame(
  store: LivoGamingStore,
  uiState: LivoGamingUiState,
  onBack: () -> Unit
) {
  val scope = rememberCoroutineScope()
  val rotationAnim = remember { Animatable(0f) }
  var betAmount by remember { mutableLongStateOf(500L) }
  var isSpinning by remember { mutableStateOf(false) }
  var resultText by remember { mutableStateOf<String?>(null) }
  var lastWin by remember { mutableLongStateOf(0L) }
  var recentMultipliers by remember { mutableStateOf<List<String>>(emptyList()) }

  val sectors = LuckyWheelRules.SECTORS
  val sweepAngle = 360f / sectors.size

  fun spinWheel() {
    if (isSpinning) return
    if (!store.placeBet("Lucky Wheel", betAmount, "Spin Wheel")) {
      resultText = "Not enough virtual coins. Tap + to refill demo coins."
      lastWin = 0L
      return
    }
    isSpinning = true
    resultText = "Good luck! Spinning..."
    lastWin = 0L

    val targetIndex = LuckyWheelRules.pickSectorIndex()
    val sectorCenterAngle = targetIndex * sweepAngle + sweepAngle / 2f
    // Pointer is at top (-90° / 270°). Rotate so sectorCenterAngle lands at 270°.
    val currentMod = ((rotationAnim.value % 360f) + 360f) % 360f
    val desiredMod = ((270f - sectorCenterAngle) % 360f + 360f) % 360f
    val delta = ((desiredMod - currentMod + 360f) % 360f) + 360f * 5f

    scope.launch {
      rotationAnim.animateTo(
        targetValue = rotationAnim.value + delta,
        animationSpec = tween(
          durationMillis = if (uiState.animationsEnabled) 3200 else 350,
          easing = CubicBezierEasing(0.12f, 0.85f, 0.2f, 1f)
        )
      )
      val landed = sectors[targetIndex]
      val payout = (betAmount * landed.multiplier).toLong()
      lastWin = payout
      recentMultipliers = (listOf(landed.label) + recentMultipliers).take(10)
      if (payout > 0L) {
        store.creditWin("Lucky Wheel", payout, "Landed on ${landed.label}")
      }
      store.recordGameResult(
        gameName = "Lucky Wheel",
        betAmount = betAmount,
        winAmount = payout,
        summary = "Wheel landed on ${landed.label}"
      )
      resultText = if (payout > 0L) {
        "Landed on ${landed.label}! +${formatDemoCoins(payout)} coins!"
      } else {
        "Landed on 0x • Spin again!"
      }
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
        title = "LUCKY WHEEL",
        balance = uiState.balance,
        onBackClick = onBack,
        onAddCoins = { store.addDemoCoins(10_000L, "Lucky Wheel Refill") }
      )
      DemoCoinsBadge()
      Spacer(modifier = Modifier.height(10.dp))

      if (recentMultipliers.isNotEmpty()) {
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          contentPadding = PaddingValues(horizontal = 16.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          items(recentMultipliers) { mult ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = if (mult == "0x") Color(0xAA3A1525) else Color(0xAA184A39),
              border = BorderStroke(1.dp, if (mult == "0x") CasinoColors.RubyGlow else CasinoColors.GoldBright)
            ) {
              Text(
                text = mult,
                color = CasinoColors.GoldBright,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
              )
            }
          }
        }
        Spacer(modifier = Modifier.height(10.dp))
      }

      // Wheel Canvas + Top Pointer Needle
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(300.dp)
          .padding(8.dp)
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          val diameter = size.minDimension - 16f
          val radius = diameter / 2f
          val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
          val center = Offset(size.width / 2f, size.height / 2f)

          rotate(degrees = rotationAnim.value, pivot = center) {
            sectors.forEachIndexed { idx, sector ->
              val startAngle = idx * sweepAngle
              drawArc(
                color = Color(sector.colorHex),
                startAngle = startAngle,
                sweepAngle = sweepAngle,
                useCenter = true,
                topLeft = topLeft,
                size = Size(diameter, diameter)
              )
              drawArc(
                color = Color(0xFFF5B727),
                startAngle = startAngle,
                sweepAngle = sweepAngle,
                useCenter = true,
                topLeft = topLeft,
                size = Size(diameter, diameter),
                style = Stroke(width = 3f)
              )
              val midRad = Math.toRadians((startAngle + sweepAngle / 2f).toDouble())
              val tx = center.x + (radius * 0.68f * cos(midRad)).toFloat()
              val ty = center.y + (radius * 0.68f * sin(midRad)).toFloat()
              drawContext.canvas.nativeCanvas.apply {
                save()
                rotate(startAngle + sweepAngle / 2f + 90f, tx, ty)
                val paint = android.graphics.Paint().apply {
                  color = android.graphics.Color.WHITE
                  textSize = 36f
                  isFakeBoldText = true
                  textAlign = android.graphics.Paint.Align.CENTER
                  isAntiAlias = true
                }
                drawText(sector.label, tx, ty + 12f, paint)
                restore()
              }
            }
          }

          // Outer Gold Rim
          drawCircle(
            color = Color(0xFFF5B727),
            radius = radius + 6f,
            center = center,
            style = Stroke(width = 12f)
          )
          // Center Hub
          drawCircle(
            color = Color(0xFF1C0A34),
            radius = radius * 0.19f,
            center = center
          )
          drawCircle(
            color = Color(0xFFFFE07D),
            radius = radius * 0.19f,
            center = center,
            style = Stroke(width = 6f)
          )

          // Pointer Needle at top
          val pointerPath = Path().apply {
            moveTo(center.x, 34f)
            lineTo(center.x - 20f, 0f)
            lineTo(center.x + 20f, 0f)
            close()
          }
          drawPath(pointerPath, color = Color(0xFFFFE07D))
        }
        Text(
          text = "MILO",
          fontFamily = CinzelDisplayFont,
          color = CasinoColors.GoldBright,
          fontSize = 11.sp,
          fontWeight = FontWeight.ExtraBold
        )
      }

      AnimatedVisibility(visible = resultText != null, enter = fadeIn()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = if (lastWin > 0L) Color(0xCC065F46) else Color(0xCC3B134F),
          border = BorderStroke(1.2.dp, if (lastWin > 0L) CasinoColors.EmeraldWin else CasinoColors.GoldPrimary),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 6.dp)
            .testTag("wheel_result_banner")
        ) {
          Text(
            text = resultText.orEmpty(),
            fontFamily = CinzelDisplayFont,
            color = CasinoColors.GoldBright,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(10.dp)
          )
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      Box(modifier = Modifier.padding(horizontal = 16.dp)) {
        CasinoChipSelector(
          amounts = listOf(50_000L, 100_000L, 500_000L, 1_000_000L, 5_000_000L),
          selectedAmount = betAmount,
          onSelect = { if (!isSpinning) betAmount = it }
        )
      }

      Spacer(modifier = Modifier.height(14.dp))

      GlossyGoldButton(
        text = if (isSpinning) "SPINNING..." else "SPIN WHEEL (${formatDemoCoins(betAmount)})",
        enabled = !isSpinning,
        onClick = { spinWheel() },
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp)
          .testTag("wheel_spin_button")
      )

      Spacer(modifier = Modifier.height(22.dp))
    }
  }
}
