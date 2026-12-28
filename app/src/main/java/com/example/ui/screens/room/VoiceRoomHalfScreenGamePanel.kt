package com.example.ui.screens.room

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private enum class GamePanelHeightMode {
  COMPACT,
  HALF,
  EXPANDED
}

/**
 * Bottom-anchored half-screen container for voice room games.
 * Keeps the upper voice room (background, seats, active speaker, room controls) visible and live
 * while voice/mic stay connected continuously.
 */
@Composable
fun VoiceRoomHalfScreenGamePanel(
  gameTitle: String,
  onCloseRequest: () -> Unit,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit
) {
  var heightMode by remember(gameTitle) { mutableStateOf(GamePanelHeightMode.HALF) }
  val targetFraction = when (heightMode) {
    GamePanelHeightMode.COMPACT -> 0.085f
    GamePanelHeightMode.HALF -> 0.56f
    GamePanelHeightMode.EXPANDED -> 0.80f
  }
  val animatedFraction by animateFloatAsState(
    targetValue = targetFraction,
    animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
    label = "game_panel_height_fraction"
  )

  BackHandler(enabled = true) {
    when (heightMode) {
      GamePanelHeightMode.EXPANDED -> heightMode = GamePanelHeightMode.HALF
      GamePanelHeightMode.HALF, GamePanelHeightMode.COMPACT -> onCloseRequest()
    }
  }

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.BottomCenter
  ) {
    Surface(
      shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
      color = Color(0xF5140729),
      border = BorderStroke(1.2.dp, Color(0xFFFDE047).copy(alpha = 0.65f)),
      shadowElevation = 14.dp,
      modifier = Modifier
        .fillMaxWidth()
        .fillMaxHeight(animatedFraction)
        .navigationBarsPadding()
        .animateContentSize()
        .testTag("voice_room_half_game_panel")
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        // Compact royal header bar with Expand/Collapse, Minimize, and Close controls
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier
            .fillMaxWidth()
            .background(
              Brush.horizontalGradient(
                listOf(Color(0xFF2D0A57), Color(0xFF1D073B), Color(0xFF2D0A57))
              )
            )
            .clickable {
              heightMode = when (heightMode) {
                GamePanelHeightMode.COMPACT -> GamePanelHeightMode.HALF
                GamePanelHeightMode.HALF -> GamePanelHeightMode.EXPANDED
                GamePanelHeightMode.EXPANDED -> GamePanelHeightMode.HALF
              }
            }
            .padding(start = 12.dp, end = 4.dp)
            .height(48.dp)
            .testTag("voice_room_game_panel_header")
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
          ) {
            Box(
              modifier = Modifier
                .width(3.dp)
                .height(18.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xFFFDE047))
            )
            Icon(
              imageVector = Icons.Default.SportsEsports,
              contentDescription = null,
              tint = Color(0xFFFDE047),
              modifier = Modifier.size(18.dp)
            )
            Text(
              text = gameTitle,
              color = Color.White,
              fontSize = 13.sp,
              fontWeight = FontWeight.ExtraBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            if (heightMode == GamePanelHeightMode.COMPACT) {
              Text(
                text = "Tap to resume",
                color = Color(0xFFFDE047),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold
              )
            }
          }

          Row(verticalAlignment = Alignment.CenterVertically) {
            // Minimize / Collapse to slim bar
            IconButton(
              onClick = {
                heightMode = if (heightMode == GamePanelHeightMode.COMPACT) {
                  GamePanelHeightMode.HALF
                } else {
                  GamePanelHeightMode.COMPACT
                }
              },
              modifier = Modifier.size(48.dp).testTag("voice_room_game_minimize_button")
            ) {
              Icon(
                imageVector = Icons.Default.Remove,
                contentDescription = if (heightMode == GamePanelHeightMode.COMPACT) "Restore game" else "Minimize game",
                tint = Color(0xFFE9D5FF),
                modifier = Modifier.size(20.dp)
              )
            }

            // Expand / Collapse half <-> tall
            IconButton(
              onClick = {
                heightMode = if (heightMode == GamePanelHeightMode.EXPANDED) {
                  GamePanelHeightMode.HALF
                } else {
                  GamePanelHeightMode.EXPANDED
                }
              },
              modifier = Modifier.size(48.dp).testTag("voice_room_game_expand_button")
            ) {
              Icon(
                imageVector = if (heightMode == GamePanelHeightMode.EXPANDED) {
                  Icons.Default.ExpandMore
                } else {
                  Icons.Default.ExpandLess
                },
                contentDescription = if (heightMode == GamePanelHeightMode.EXPANDED) "Collapse game panel" else "Expand game panel",
                tint = Color(0xFFFDE047),
                modifier = Modifier.size(22.dp)
              )
            }

            // Close game panel (keeps voice/mic live)
            IconButton(
              onClick = onCloseRequest,
              modifier = Modifier.size(48.dp).testTag("voice_room_game_close_button")
            ) {
              Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Close game",
                tint = Color(0xFFFCA5A5),
                modifier = Modifier.size(20.dp)
              )
            }
          }
        }

        if (heightMode != GamePanelHeightMode.COMPACT) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f)
              .background(Color(0xFF0A0416))
          ) {
            content()
          }
        } else {
          Spacer(modifier = Modifier.height(0.dp))
        }
      }
    }
  }
}
