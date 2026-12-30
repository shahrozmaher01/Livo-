package com.example.ui.screens.gaming

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material3.*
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
import com.example.data.gaming.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SlotMachineGame(
  store: LivoGamingStore,
  uiState: LivoGamingUiState,
  onBack: () -> Unit
) {
  val scope = rememberCoroutineScope()
  var betAmount by remember { mutableLongStateOf(500L) }
  var isSpinning by remember { mutableStateOf(false) }
  var grid by remember {
    mutableStateOf(
      List(3) { List(3) { SlotSymbol.entries.random() } }
    )
  }
  var resultText by remember { mutableStateOf<String?>(null) }
  var lastWin by remember { mutableLongStateOf(0L) }

  fun spin() {
    if (isSpinning) return
    if (!store.placeBet("Slot Machine", betAmount, "Spin 3×3 Reels")) {
      resultText = "Not enough virtual coins. Tap + to refill demo coins."
      lastWin = 0L
      return
    }
    isSpinning = true
    resultText = "Spinning..."
    lastWin = 0L

    scope.launch {
      val steps = if (uiState.animationsEnabled) 12 else 2
      repeat(steps) { tick ->
        grid = List(3) { row ->
          List(3) { col ->
            if (tick > 6 && col == 0) grid[row][col]
            else if (tick > 9 && col == 1) grid[row][col]
            else spinSlotSymbol()
          }
        }
        delay(if (uiState.animationsEnabled) 90L else 40L)
      }

      val centerLine = grid[1]
      val (payout, message) = evaluateSlotCenterPayline(centerLine, betAmount)
      lastWin = payout
      resultText = if (payout > 0L) "$message • +${formatDemoCoins(payout)}" else message
      if (payout > 0L) {
        store.creditWin("Slot Machine", payout, message)
      }
      store.recordGameResult(
        gameName = "Slot Machine",
        betAmount = betAmount,
        winAmount = payout,
        summary = centerLine.joinToString(" ") { it.glyph }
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
        title = "ROYAL SLOTS",
        balance = uiState.balance,
        onBackClick = onBack,
        onAddCoins = { store.addDemoCoins(10_000L, "Slots Refill") }
      )
      DemoCoinsBadge()
      Spacer(modifier = Modifier.height(16.dp))

      // Slot Cabinet Frame
      Surface(
        shape = RoundedCornerShape(26.dp),
        color = Color(0xDD1A082E),
        border = BorderStroke(2.5.dp, CasinoColors.GoldVerticalGradient),
        shadowElevation = 16.dp,
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp)
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.padding(16.dp)
        ) {
          Text(
            text = "★ ROYAL 777 JACKPOT ★",
            fontFamily = CinzelDisplayFont,
            color = CasinoColors.GoldBright,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.4.sp
          )
          Spacer(modifier = Modifier.height(12.dp))

          // 3x3 Reels
          Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(18.dp))
              .background(Color(0xFF0A0414))
              .border(1.5.dp, CasinoColors.GoldDark, RoundedCornerShape(18.dp))
              .padding(10.dp)
          ) {
            grid.forEachIndexed { rowIdx, row ->
              val isCenter = rowIdx == 1
              Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .background(
                    if (isCenter) Brush.horizontalGradient(listOf(Color(0x55F5B727), Color(0x33DC143C), Color(0x55F5B727)))
                    else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                  )
                  .border(
                    width = if (isCenter) 1.6.dp else 0.dp,
                    color = if (isCenter) CasinoColors.GoldBright else Color.Transparent,
                    shape = RoundedCornerShape(12.dp)
                  )
                  .padding(vertical = 8.dp, horizontal = 6.dp)
              ) {
                row.forEach { sym ->
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                      .weight(1f)
                      .height(66.dp)
                      .clip(RoundedCornerShape(12.dp))
                      .background(Color(0xFF21103C))
                      .border(1.dp, if (isCenter) CasinoColors.GoldPrimary else Color(0x448B5CF6), RoundedCornerShape(12.dp))
                  ) {
                    Text(text = sym.glyph, fontSize = 34.sp)
                  }
                }
              }
            }
          }

          AnimatedVisibility(visible = resultText != null, enter = fadeIn()) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (lastWin > 0L) Color(0xCC065F46) else Color(0xCC3B134F),
              border = BorderStroke(1.2.dp, if (lastWin > 0L) CasinoColors.EmeraldWin else CasinoColors.GoldPrimary),
              modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .testTag("slots_result_banner")
            ) {
              Text(
                text = resultText.orEmpty(),
                fontFamily = CinzelDisplayFont,
                color = CasinoColors.GoldBright,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(10.dp)
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Bet Selector & Spin
      Box(modifier = Modifier.padding(horizontal = 16.dp)) {
        CasinoChipSelector(
          amounts = listOf(50_000L, 100_000L, 500_000L, 1_000_000L, 5_000_000L),
          selectedAmount = betAmount,
          onSelect = { if (!isSpinning) betAmount = it }
        )
      }
      Spacer(modifier = Modifier.height(14.dp))
      GlossyGoldButton(
        text = if (isSpinning) "SPINNING..." else "SPIN (${formatDemoCoins(betAmount)})",
        enabled = !isSpinning,
        onClick = { spin() },
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp)
          .testTag("slots_spin_button"),
        leadingIcon = {
          Icon(Icons.Default.Casino, contentDescription = null, tint = Color(0xFF281200), modifier = Modifier.size(20.dp))
        }
      )

      Spacer(modifier = Modifier.height(16.dp))

      // Paytable Legend
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xAA140724),
        border = BorderStroke(1.dp, Color(0x44F5B727)),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp)
      ) {
        Column(modifier = Modifier.padding(12.dp)) {
          Text(
            text = "CENTER PAYLINE PAYTABLE (3-OF-A-KIND)",
            color = CasinoColors.GoldBright,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
          )
          Spacer(modifier = Modifier.height(6.dp))
          Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            SlotSymbol.entries.chunked(3).forEach { col ->
              Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                col.forEach { s ->
                  Text(
                    text = "${s.glyph} ${s.tripleMultiplier}x",
                    color = CasinoColors.IvoryText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                  )
                }
              }
            }
            Column(verticalArrangement = Arrangement.Center) {
              Text("Any Pair", color = CasinoColors.MutedText, fontSize = 11.sp)
              Text("1.5x", color = CasinoColors.EmeraldWin, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(22.dp))
    }
  }
}
