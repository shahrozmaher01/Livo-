package com.example.ui.screens.games

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.arcade.LivoGameBettingChips
import com.example.data.arcade.LivoGameWalletEngine
import com.example.data.model.UserEntity
import com.example.data.repository.LivoRepository
import kotlinx.coroutines.delay

/** Standard 6 betting chips required across every round game. */
val STANDARD_GAME_CHIPS: List<Triple<Long, String, Color>> = listOf(
  Triple(50_000L, "50K", Color(0xFF16A34A)),
  Triple(100_000L, "100K", Color(0xFF0EA5E9)),
  Triple(500_000L, "500K", Color(0xFF9333EA)),
  Triple(1_000_000L, "1M", Color(0xFFD97706)),
  Triple(5_000_000L, "5M", Color(0xFFDC2626)),
  Triple(20_000_000L, "20M", Color(0xFFB45309))
)

/** Standard spin bets starting from 10K (10,000) required across Cleopatra, Mr Rich & Olympus. */
val STANDARD_SPIN_BETS: List<Long> = LivoGameBettingChips.SPIN_AMOUNTS

/** Exact current-round-only winner record (never populated from old lifetime leaderboards). */
data class CurrentRoundWinnerItem(
  val rank: Int,
  val nickname: String,
  val avatarUrl: String = "",
  val amountWon: Long
)

/**
 * Shared 2-stage splash/loading overlay using the exact user-provided splash image.
 */
@Composable
fun NewGameSplashOverlay(
  splashResId: Int,
  secondarySplashResId: Int? = null,
  barColors: List<Color>,
  showPercentLabel: Boolean = true,
  versionText: String = "",
  durationMs: Int = 1400,
  onFinished: () -> Unit
) {
  var phase by remember { mutableIntStateOf(0) }
  var progress by remember { mutableFloatStateOf(0.08f) }
  val animatedProgress by animateFloatAsState(
    targetValue = progress,
    animationSpec = tween(durationMillis = (durationMs * 0.55f).toInt(), easing = LinearEasing),
    label = "game_splash_progress"
  )

  LaunchedEffect(Unit) {
    if (secondarySplashResId != null) {
      delay((durationMs * 0.36f).toLong())
      phase = 1
      progress = 0.65f
      delay((durationMs * 0.36f).toLong())
      progress = 1f
      delay((durationMs * 0.28f).toLong())
    } else {
      progress = 0.55f
      delay((durationMs * 0.5f).toLong())
      progress = 1f
      delay((durationMs * 0.5f).toLong())
    }
    onFinished()
  }

  val activeRes = if (phase == 1 && secondarySplashResId != null) secondarySplashResId else splashResId

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black)
      .zIndex(50f)
  ) {
    Image(
      painter = painterResource(activeRes),
      contentDescription = "Game Loading",
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize()
    )

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .padding(horizontal = 28.dp, vertical = 28.dp)
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(18.dp)
          .clip(RoundedCornerShape(999.dp))
          .background(Color(0xCC0F172A))
          .border(1.5.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(999.dp))
          .padding(2.dp)
      ) {
        Box(
          modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth(animatedProgress.coerceIn(0.05f, 1f))
            .clip(RoundedCornerShape(999.dp))
            .background(Brush.horizontalGradient(barColors))
        )
      }
      if (showPercentLabel) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = "Loading ${(animatedProgress * 100).toInt().coerceIn(1, 100)}%",
          color = Color.White,
          fontSize = 12.sp,
          fontWeight = FontWeight.ExtraBold
        )
      }
      if (versionText.isNotBlank()) {
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = versionText,
          color = Color.White.copy(alpha = 0.72f),
          fontSize = 10.sp,
          fontWeight = FontWeight.Medium
        )
      }
    }
  }
}

/**
 * Shared 6-chip selector row (`50K`, `100K`, `500K`, `1M`, `5M`, `20M`) for round games.
 */
@Composable
fun StandardSixChipRow(
  selectedChip: Long,
  onSelectChip: (Long) -> Unit,
  tagPrefix: String,
  chipSize: Dp = 40.dp,
  pillStyle: Boolean = false,
  modifier: Modifier = Modifier
) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(5.dp),
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier
      .fillMaxWidth()
      .horizontalScroll(rememberScrollState())
  ) {
    STANDARD_GAME_CHIPS.forEach { (amt, label, color) ->
      val selected = selectedChip == amt
      if (pillStyle) {
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = if (selected) Color(0xFFF59E0B) else color,
          border = BorderStroke(if (selected) 2.2.dp else 1.2.dp, if (selected) Color(0xFFFFF59D) else Color.White.copy(alpha = 0.75f)),
          shadowElevation = if (selected) 6.dp else 2.dp,
          modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable { onSelectChip(amt) }
            .testTag("${tagPrefix}_chip_$label")
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
          ) {
            Text(
              text = label,
              color = Color.White,
              fontSize = 12.sp,
              fontWeight = FontWeight.Black,
              maxLines = 1
            )
          }
        }
      } else {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(chipSize)
            .clip(CircleShape)
            .background(
              Brush.radialGradient(
                listOf(color.copy(alpha = 0.95f), color.copy(alpha = 0.65f), Color(0xFF0F172A))
              )
            )
            .border(
              width = if (selected) 2.6.dp else 1.4.dp,
              color = if (selected) Color(0xFFFDE047) else Color.White.copy(alpha = 0.85f),
              shape = CircleShape
            )
            .clickable { onSelectChip(amt) }
            .testTag("${tagPrefix}_chip_$label")
        ) {
          Text(
            text = label,
            color = Color.White,
            fontSize = if (label.length >= 4) 8.5.sp else 9.5.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            textAlign = TextAlign.Center
          )
        }
      }
    }
  }
}

/**
 * Shared real-wallet state binder for all 7 new games.
 * Routes every bet & settlement through `LivoGameWalletEngine` so 10% profit hits Official Panel automatically.
 */
@Composable
fun rememberGameWalletBalance(
  userId: String,
  repository: LivoRepository?
): Pair<Long, LivoGameWalletEngine?> {
  val engine = remember(repository) {
    repository?.gameWalletEngine
  }
  val walletFlow = remember(repository, userId) {
    if (repository != null && userId.isNotBlank()) repository.observeWallet(userId)
    else kotlinx.coroutines.flow.flowOf(null)
  }
  val wallet by walletFlow.collectAsState(initial = null)
  return (wallet?.balance ?: 0L) to engine
}

@Composable
fun CompactGameStatusToast(
  message: String?,
  onClear: () -> Unit,
  modifier: Modifier = Modifier
) {
  LaunchedEffect(message) {
    if (!message.isNullOrBlank()) {
      delay(2200)
      onClear()
    }
  }
  if (!message.isNullOrBlank()) {
    Surface(
      shape = RoundedCornerShape(999.dp),
      color = Color(0xDD111827),
      border = BorderStroke(1.dp, Color(0xFFFDE047).copy(alpha = 0.7f)),
      modifier = modifier.padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
      Text(
        text = message,
        color = Color.White,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
      )
    }
  }
}

internal fun currentRoundWinnerList(
  currentUser: UserEntity?,
  stakeAmount: Long,
  winAmount: Long
): List<CurrentRoundWinnerItem> {
  if (currentUser == null || winAmount <= 0L) return emptyList()
  return listOf(
    CurrentRoundWinnerItem(
      rank = 1,
      nickname = currentUser.nickname.ifBlank { "Player" },
      avatarUrl = currentUser.avatarUrl,
      amountWon = winAmount
    )
  )
}
