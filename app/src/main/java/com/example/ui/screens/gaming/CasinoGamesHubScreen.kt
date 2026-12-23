package com.example.ui.screens.gaming

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.gaming.LivoGamingStore

private enum class CasinoMiniGame {
  HUB,
  SLOTS,
  LUCKY_WHEEL,
  ROULETTE,
  BLACKJACK
}

@Composable
fun CasinoGamesHubScreen(
  userId: String?,
  onBackClick: () -> Unit
) {
  val context = LocalContext.current
  val store = remember(userId) { LivoGamingStore.get(context, userId) }
  val uiState by store.state.collectAsStateWithLifecycle()

  var activeGame by remember { mutableStateOf(CasinoMiniGame.HUB) }

  BackHandler {
    if (activeGame == CasinoMiniGame.HUB) onBackClick() else activeGame = CasinoMiniGame.HUB
  }

  when (activeGame) {
    CasinoMiniGame.SLOTS -> SlotMachineGame(
      store = store,
      uiState = uiState,
      onBack = { activeGame = CasinoMiniGame.HUB }
    )
    CasinoMiniGame.LUCKY_WHEEL -> LuckyWheelGame(
      store = store,
      uiState = uiState,
      onBack = { activeGame = CasinoMiniGame.HUB }
    )
    CasinoMiniGame.ROULETTE -> RouletteGame(
      store = store,
      uiState = uiState,
      onBack = { activeGame = CasinoMiniGame.HUB }
    )
    CasinoMiniGame.BLACKJACK -> BlackjackGame(
      store = store,
      uiState = uiState,
      onBack = { activeGame = CasinoMiniGame.HUB }
    )
    CasinoMiniGame.HUB -> {
      CasinoTableBackdrop {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          CasinoGameTopBar(
            title = "CASINO SUITE",
            balance = uiState.balance,
            onBackClick = onBackClick,
            onAddCoins = { store.addDemoCoins(10_000L, "Casino Suite Refill") }
          )

          DemoCoinsBadge(modifier = Modifier.padding(top = 2.dp))

          Spacer(modifier = Modifier.height(12.dp))

          // Hero Banner Card
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp)
              .height(140.dp)
              .clip(RoundedCornerShape(22.dp))
              .border(1.5.dp, CasinoColors.GoldVerticalGradient, RoundedCornerShape(22.dp))
          ) {
            Image(
              painter = painterResource(id = R.drawable.img_game_casino_suite),
              contentDescription = "LIVO Royal Casino Suite",
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize()
            )
            Box(
              modifier = Modifier
                .fillMaxSize()
                .background(
                  Brush.verticalGradient(
                    listOf(Color(0x3307040E), Color(0xCC0D051B))
                  )
                )
            )
            Column(
              modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp)
            ) {
              Text(
                text = "VIP CASINO LOUNGE",
                fontFamily = CinzelDisplayFont,
                color = CasinoColors.GoldBright,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.4.sp
              )
              Text(
                text = "Choose from 4 royal virtual-coin classics",
                color = CasinoColors.IvoryText,
                fontSize = 11.5.sp
              )
            }
          }

          Spacer(modifier = Modifier.height(16.dp))

          // 2x2 Game Grid
          Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp)
          ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
              MiniGameTileCard(
                emoji = "🎰",
                title = "SLOT MACHINE",
                subtitle = "3×3 Reels • Up to 15x",
                gradient = Brush.verticalGradient(listOf(Color(0xFF6B0F30), Color(0xFF28091C))),
                accent = CasinoColors.RubyGlow,
                testTag = "casino_tile_slots",
                onClick = { activeGame = CasinoMiniGame.SLOTS },
                modifier = Modifier.weight(1f)
              )
              MiniGameTileCard(
                emoji = "🎡",
                title = "LUCKY WHEEL",
                subtitle = "10 Sectors • Up to 20x",
                gradient = Brush.verticalGradient(listOf(Color(0xFF4C1D95), Color(0xFF1A0A35))),
                accent = CasinoColors.NeonPurple,
                testTag = "casino_tile_wheel",
                onClick = { activeGame = CasinoMiniGame.LUCKY_WHEEL },
                modifier = Modifier.weight(1f)
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
              MiniGameTileCard(
                emoji = "🎯",
                title = "ROULETTE",
                subtitle = "European 0–36 • 36x",
                gradient = Brush.verticalGradient(listOf(Color(0xFF0B4635), Color(0xFF08211B))),
                accent = CasinoColors.EmeraldWin,
                testTag = "casino_tile_roulette",
                onClick = { activeGame = CasinoMiniGame.ROULETTE },
                modifier = Modifier.weight(1f)
              )
              MiniGameTileCard(
                emoji = "🂡",
                title = "BLACKJACK",
                subtitle = "Beat Dealer • 2.5x BJ",
                gradient = Brush.verticalGradient(listOf(Color(0xFF6E4706), Color(0xFF261703))),
                accent = CasinoColors.GoldBright,
                testTag = "casino_tile_blackjack",
                onClick = { activeGame = CasinoMiniGame.BLACKJACK },
                modifier = Modifier.weight(1f)
              )
            }
          }

          Spacer(modifier = Modifier.height(24.dp))
        }
      }
    }
  }
}

@Composable
private fun MiniGameTileCard(
  emoji: String,
  title: String,
  subtitle: String,
  gradient: Brush,
  accent: Color,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(20.dp),
    color = Color.Transparent,
    border = BorderStroke(1.5.dp, accent.copy(alpha = 0.78f)),
    shadowElevation = 10.dp,
    modifier = modifier
      .height(178.dp)
      .clip(RoundedCornerShape(20.dp))
      .background(gradient)
      .clickable(onClick = onClick)
      .testTag(testTag)
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier
        .fillMaxSize()
        .padding(14.dp)
    ) {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0x55000000),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
      ) {
        Text(
          text = emoji,
          fontSize = 36.sp,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
      }
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
          text = title,
          fontFamily = CinzelDisplayFont,
          color = CasinoColors.GoldBright,
          fontSize = 13.5.sp,
          fontWeight = FontWeight.ExtraBold
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
          text = subtitle,
          color = CasinoColors.IvoryText.copy(alpha = 0.85f),
          fontSize = 10.5.sp
        )
      }
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.25f),
        border = BorderStroke(0.9.dp, accent)
      ) {
        Text(
          text = "PLAY",
          fontFamily = CinzelDisplayFont,
          color = Color.White,
          fontSize = 11.sp,
          fontWeight = FontWeight.ExtraBold,
          letterSpacing = 1.sp,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
        )
      }
    }
  }
}
