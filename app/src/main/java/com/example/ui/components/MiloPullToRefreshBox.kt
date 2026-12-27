package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import kotlin.math.roundToInt

/**
 * Custom pull-to-refresh container replacing the default circular arrow spinner
 * with the winking crowned MILO mascot logo icon from the app's official dark theme.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MiloPullToRefreshBox(
  isRefreshing: Boolean,
  onRefresh: () -> Unit,
  modifier: Modifier = Modifier,
  state: PullToRefreshState = rememberPullToRefreshState(),
  contentAlignment: Alignment = Alignment.TopStart,
  content: @Composable BoxScope.() -> Unit
) {
  PullToRefreshBox(
    isRefreshing = isRefreshing,
    onRefresh = onRefresh,
    state = state,
    contentAlignment = contentAlignment,
    modifier = modifier,
    indicator = {
      val fraction = state.distanceFraction.coerceIn(0f, 1.4f)
      if (isRefreshing || fraction > 0.05f) {
        val infinite = rememberInfiniteTransition(label = "milo_refresh_spin")
        val spin by infinite.animateFloat(
          initialValue = 0f,
          targetValue = 360f,
          animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
          ),
          label = "spin"
        )
        val pulse by infinite.animateFloat(
          initialValue = 0.92f,
          targetValue = 1.08f,
          animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 550),
            repeatMode = RepeatMode.Reverse
          ),
          label = "pulse"
        )
        val yOffsetPx = if (isRefreshing) 72 else (fraction * 90f).roundToInt()
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .align(Alignment.TopCenter)
            .offset { IntOffset(0, yOffsetPx - 24) }
            .size(48.dp)
            .scale(if (isRefreshing) pulse else fraction.coerceIn(0.45f, 1f))
            .alpha(if (isRefreshing) 1f else fraction.coerceIn(0.25f, 1f))
            .clip(CircleShape)
            .background(Color(0xE6140529))
            .border(1.5.dp, Color(0xFFB366FF), CircleShape)
        ) {
          Image(
            painter = painterResource(id = R.drawable.ic_milo_refresh_logo),
            contentDescription = "Refreshing",
            contentScale = ContentScale.Crop,
            modifier = Modifier
              .size(42.dp)
              .clip(CircleShape)
              .rotate(if (isRefreshing) spin else fraction * 180f)
          )
        }
      }
    },
    content = content
  )
}
