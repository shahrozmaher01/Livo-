package com.example.ui.screens.arcade

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.arcade.LivoGameBettingChips
import com.example.data.model.UserEntity
import com.example.ui.components.UserAvatar

data class GameRoundWinnerEntry(
  val rank: Int,
  val userId: String,
  val nickname: String,
  val avatarUrl: String,
  val betAmount: Long,
  val winAmount: Long
)

/**
 * Shared Pic 14 "GOOD LUCK" Winners Popup rendered cleanly inside any game (compact half-screen
 * or full-screen). Displays Top 1 (gold crown, elevated), Top 2 (silver crown), Top 3 (bronze crown),
 * and the current player's own Bet/Win summary strip at the bottom.
 */
@Composable
fun GameWinnersOverlay(
  visible: Boolean,
  winners: List<GameRoundWinnerEntry>,
  currentUser: UserEntity?,
  myBetAmount: Long,
  myWinAmount: Long,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier
) {
  AnimatedVisibility(
    visible = visible,
    enter = fadeIn(tween(180)) + scaleIn(tween(220), initialScale = 0.88f),
    exit = fadeOut(tween(160)) + scaleOut(tween(160), targetScale = 0.92f),
    modifier = modifier.fillMaxSize()
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .fillMaxSize()
        .background(Color(0x88070212))
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = onDismiss
        )
        .padding(horizontal = 14.dp, vertical = 10.dp)
        .testTag("game_winners_overlay")
    ) {
      val ordered = remember(winners) {
        val sorted = winners.sortedBy { it.rank }.take(3)
        when (sorted.size) {
          3 -> listOf(sorted[1], sorted[0], sorted[2]) // 2nd | 1st | 3rd
          2 -> listOf(sorted[1], sorted[0])            // 2nd | 1st (matching Pic 14)
          else -> sorted
        }
      }

      Box(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier
          .fillMaxWidth()
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = { /* consume tap inside card */ }
          )
      ) {
        // Main deep royal-purple gold-bordered dialog card
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = Color.Transparent,
          border = BorderStroke(
            width = 2.6.dp,
            brush = Brush.verticalGradient(
              listOf(Color(0xFFFFF59D), Color(0xFFEAB308), Color(0xFFA16207))
            )
          ),
          shadowElevation = 16.dp,
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
              Brush.verticalGradient(
                listOf(Color(0xF72F0F6B), Color(0xF71E084B), Color(0xF717063A))
              )
            )
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 24.dp, start = 10.dp, end = 10.dp, bottom = 10.dp)
          ) {
            Text(
              text = "Congratulations to the following winners",
              color = Color(0xFFF3E8FF),
              fontSize = 11.5.sp,
              fontWeight = FontWeight.SemiBold,
              textAlign = TextAlign.Center,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(6.dp))

            if (ordered.isEmpty()) {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .fillMaxWidth()
                  .height(104.dp)
              ) {
                Text(
                  text = "No winners this round",
                  color = Color(0xFFD8B4FE),
                  fontSize = 13.sp,
                  fontWeight = FontWeight.Bold
                )
              }
            } else {
              Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 4.dp)
              ) {
                ordered.forEach { entry ->
                  WinnerPodiumSlot(
                    entry = entry,
                    modifier = Modifier.weight(1f, fill = ordered.size == 3)
                  )
                }
              }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Current player bottom summary strip (matching Pic 14)
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = Color(0xAA0E0524),
              border = BorderStroke(1.dp, Color(0x55A855F7)),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
              ) {
                UserAvatar(
                  photoUrl = currentUser?.avatarUrl.orEmpty(),
                  size = 34.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = currentUser?.nickname?.ifBlank { "Player" } ?: "Player",
                  color = Color.White,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.ExtraBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f)
                )
                Column(
                  verticalArrangement = Arrangement.spacedBy(3.dp),
                  horizontalAlignment = Alignment.End
                ) {
                  WinnerStatPill(
                    label = "Bet:",
                    value = LivoGameBettingChips.formatShort(myBetAmount),
                    valueColor = Color.White
                  )
                  WinnerStatPill(
                    label = "Win:",
                    value = LivoGameBettingChips.formatShort(myWinAmount),
                    valueColor = if (myWinAmount > 0L) Color(0xFFFDE047) else Color.White
                  )
                }
              }
            }
          }
        }

        // Protruding curved golden "GOOD LUCK" crest banner matching Pic 14
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .width(188.dp)
            .height(34.dp)
            .shadow(8.dp, RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp))
            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 22.dp, bottomEnd = 22.dp))
            .background(
              Brush.verticalGradient(
                listOf(Color(0xFFFFF59D), Color(0xFFF5C84B), Color(0xFFD99B26))
              )
            )
            .border(
              width = 1.6.dp,
              color = Color(0xFFFFF9C4),
              shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
            )
        ) {
          Text(
            text = "GOOD LUCK",
            color = Color(0xFF4A1D00),
            fontSize = 16.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.8.sp
          )
        }
      }
    }
  }
}

@Composable
private fun WinnerPodiumSlot(
  entry: GameRoundWinnerEntry,
  modifier: Modifier = Modifier
) {
  val isFirst = entry.rank == 1
  val isSecond = entry.rank == 2
  val avatarSize: Dp = if (isFirst) 62.dp else 54.dp
  val ringBrush = when {
    isFirst -> Brush.linearGradient(listOf(Color(0xFFFFF59D), Color(0xFFF59E0B), Color(0xFFB45309)))
    isSecond -> Brush.linearGradient(listOf(Color(0xFFE0F2FE), Color(0xFF94A3B8), Color(0xFF475569)))
    else -> Brush.linearGradient(listOf(Color(0xFFFED7AA), Color(0xFFD97706), Color(0xFF78350F)))
  }
  val crownColors = when {
    isFirst -> Triple(Color(0xFFFFF59D), Color(0xFFF59E0B), Color(0xFF78350F))
    isSecond -> Triple(Color(0xFFE2E8F0), Color(0xFF64748B), Color(0xFF0F172A))
    else -> Triple(Color(0xFFFDBA74), Color(0xFFB45309), Color(0xFF451A03))
  }

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = modifier.padding(top = if (isFirst) 0.dp else 10.dp)
  ) {
    // Glossy Ranked Crown Crest (1, 2, or 3)
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(width = 40.dp, height = 24.dp)
        .offset(y = 5.dp)
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
          moveTo(w * 0.14f, h * 0.92f)
          lineTo(w * 0.04f, h * 0.28f)
          lineTo(w * 0.30f, h * 0.56f)
          lineTo(w * 0.50f, h * 0.10f)
          lineTo(w * 0.70f, h * 0.56f)
          lineTo(w * 0.96f, h * 0.28f)
          lineTo(w * 0.86f, h * 0.92f)
          close()
        }
        drawPath(path, brush = Brush.verticalGradient(listOf(crownColors.first, crownColors.second)))
        drawPath(path, color = Color(0xAAFFFFFF), style = Stroke(width = 1.6f))
      }
      Text(
        text = "${entry.rank}",
        color = crownColors.third,
        fontSize = 10.sp,
        fontWeight = FontWeight.Black,
        modifier = Modifier.padding(top = 4.dp)
      )
    }

    // Framed Avatar
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(avatarSize + 6.dp)
        .clip(CircleShape)
        .background(ringBrush)
        .padding(3.dp)
    ) {
      UserAvatar(
        photoUrl = entry.avatarUrl,
        size = avatarSize
      )
    }

    // Golden Name Ribbon overlapping bottom of avatar
    Surface(
      shape = RoundedCornerShape(6.dp),
      color = Color.Transparent,
      border = BorderStroke(1.dp, Color(0xFFFFF59D)),
      modifier = Modifier
        .offset(y = (-6).dp)
        .clip(RoundedCornerShape(6.dp))
        .background(
          Brush.horizontalGradient(listOf(Color(0xFFF5C84B), Color(0xFFFFE57F), Color(0xFFD99B26)))
        )
    ) {
      Text(
        text = entry.nickname.ifBlank { "Player" },
        color = Color(0xFF3E1C04),
        fontSize = 10.sp,
        fontWeight = FontWeight.Black,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
      )
    }

    WinnerStatPill(
      label = "Bet:",
      value = LivoGameBettingChips.formatShort(entry.betAmount),
      valueColor = Color.White
    )
    Spacer(modifier = Modifier.height(3.dp))
    WinnerStatPill(
      label = "Win:",
      value = LivoGameBettingChips.formatShort(entry.winAmount),
      valueColor = Color(0xFFFDE047)
    )
  }
}

@Composable
private fun WinnerStatPill(
  label: String,
  value: String,
  valueColor: Color
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp)
  ) {
    Text(
      text = label,
      color = Color(0xFFD8B4FE),
      fontSize = 10.sp,
      fontWeight = FontWeight.SemiBold
    )
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .width(56.dp)
        .clip(RoundedCornerShape(5.dp))
        .background(Color(0xCC0B0520))
        .border(0.6.dp, Color(0x44C084FC), RoundedCornerShape(5.dp))
        .padding(horizontal = 4.dp, vertical = 1.5.dp)
    ) {
      Text(
        text = value,
        color = valueColor,
        fontSize = 10.sp,
        fontWeight = FontWeight.ExtraBold,
        maxLines = 1
      )
    }
  }
}
