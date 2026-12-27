package com.example.ui.screens.arcade

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.arcade.LivoGameBettingChips
import kotlinx.coroutines.delay

/**
 * Full-screen exact-artwork splash stage (tap anywhere to skip ahead immediately).
 */
@Composable
internal fun GameStageImageSplash(
  @DrawableRes drawableRes: Int,
  contentDescription: String,
  backgroundColor: Color = Color.Black,
  contentScale: ContentScale = ContentScale.Crop,
  durationMs: Long = 1200L,
  showBottomMask: Boolean = false,
  bottomMaskColor: Color = Color.Black,
  bottomLabel: String? = null,
  testTag: String,
  onComplete: () -> Unit
) {
  val alphaAnim by animateFloatAsState(
    targetValue = 1f,
    animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
    label = "stage_splash_alpha"
  )
  LaunchedEffect(drawableRes) {
    delay(durationMs)
    onComplete()
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(backgroundColor)
      .clickable { onComplete() }
      .testTag(testTag)
  ) {
    Image(
      painter = painterResource(id = drawableRes),
      contentDescription = contentDescription,
      contentScale = contentScale,
      modifier = Modifier
        .fillMaxSize()
        .alpha(alphaAnim)
    )
    if (showBottomMask) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .height(92.dp)
          .background(
            Brush.verticalGradient(
              listOf(Color.Transparent, bottomMaskColor.copy(alpha = 0.88f), bottomMaskColor)
            )
          )
          .navigationBarsPadding()
      ) {
        if (!bottomLabel.isNullOrBlank()) {
          Text(
            text = bottomLabel,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.sp
          )
        }
      }
    }
  }
}

/**
 * Full-screen exact-artwork loading stage with live animated 0–100% progress bar.
 */
@Composable
internal fun GameStageImageLoading(
  @DrawableRes drawableRes: Int,
  contentDescription: String,
  backgroundColor: Color,
  trackColor: Color,
  trackBorderColor: Color,
  fillBrush: Brush,
  labelColor: Color = Color.White,
  labelFormat: (Int) -> String = { "Loading $it%" },
  showPawKnob: Boolean = false,
  versionText: String? = null,
  versionColor: Color = Color(0xFFFFFFFF),
  bottomOffsetDp: Dp = 42.dp,
  bottomMaskHeightDp: Dp = 156.dp,
  bottomMaskBrush: Brush = Brush.verticalGradient(
    listOf(Color.Transparent, backgroundColor.copy(alpha = 0.92f), backgroundColor)
  ),
  durationMs: Long = 1600L,
  testTag: String,
  onComplete: () -> Unit,
  topOverlay: (@Composable BoxScope.() -> Unit)? = null
) {
  var targetProgress by remember { mutableFloatStateOf(0f) }
  val progress by animateFloatAsState(
    targetValue = targetProgress,
    animationSpec = tween(durationMillis = durationMs.toInt().coerceAtLeast(600), easing = FastOutSlowInEasing),
    label = "stage_loading_progress"
  )
  LaunchedEffect(drawableRes) {
    targetProgress = 1f
    delay(durationMs + 220L)
    onComplete()
  }
  val pct = (progress * 100f).toInt().coerceIn(0, 100)

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(backgroundColor)
      .clickable { onComplete() }
      .testTag(testTag)
  ) {
    Image(
      painter = painterResource(id = drawableRes),
      contentDescription = contentDescription,
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize()
    )

    if (topOverlay != null) {
      topOverlay()
    }

    // Softly blends over any static baked progress bar region at the bottom
    Box(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .height(bottomMaskHeightDp)
        .background(bottomMaskBrush)
    )

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 28.dp)
        .padding(bottom = bottomOffsetDp)
    ) {
      Text(
        text = labelFormat(pct),
        color = labelColor,
        fontSize = 15.sp,
        fontWeight = FontWeight.ExtraBold,
        textAlign = TextAlign.Center
      )
      Spacer(modifier = Modifier.height(6.dp))
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(20.dp)
      ) {
        Box(
          modifier = Modifier
            .align(Alignment.Center)
            .fillMaxWidth()
            .height(15.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(trackColor)
            .border(1.8.dp, trackBorderColor, RoundedCornerShape(999.dp))
        ) {
          Box(
            modifier = Modifier
              .fillMaxHeight()
              .fillMaxWidth(progress.coerceIn(0.03f, 1f))
              .clip(RoundedCornerShape(999.dp))
              .background(fillBrush)
          )
        }
        if (showPawKnob) {
          Row(
            modifier = Modifier
              .fillMaxWidth(progress.coerceIn(0.06f, 0.96f))
              .align(Alignment.CenterStart),
            horizontalArrangement = Arrangement.End
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(1.2.dp, Color(0xFF8B4513), CircleShape)
            ) {
              Text("🐾", fontSize = 11.sp)
            }
          }
        }
      }
    }

    if (!versionText.isNullOrBlank()) {
      Text(
        text = versionText,
        color = versionColor,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .navigationBarsPadding()
          .padding(end = 10.dp, bottom = 6.dp)
      )
    }
  }
}

/**
 * Reusable circular HUD action button with guaranteed 48.dp touch target.
 */
@Composable
internal fun GameRoundHudButton(
  icon: ImageVector,
  contentDescription: String,
  outerBrush: Brush,
  innerBrush: Brush,
  iconTint: Color = Color.White,
  visualSize: Dp = 38.dp,
  testTag: String = "",
  onClick: () -> Unit
) {
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .minimumInteractiveComponentSize()
      .size(48.dp)
      .clip(CircleShape)
      .clickable(onClick = onClick)
      .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(visualSize)
        .shadow(3.dp, CircleShape)
        .clip(CircleShape)
        .background(outerBrush)
        .padding(2.dp)
        .clip(CircleShape)
        .background(innerBrush)
    ) {
      Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        tint = iconTint,
        modifier = Modifier.size(visualSize * 0.54f)
      )
    }
  }
}

/**
 * Reusable glossy poker chip selector used across redesigned games.
 */
@Composable
internal fun GameGlossyChipCircle(
  amount: Long,
  label: String,
  rimColor: Color,
  centerColor: Color,
  selected: Boolean,
  enabled: Boolean = true,
  visualSize: Dp = 44.dp,
  testTag: String = "",
  onClick: () -> Unit
) {
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .minimumInteractiveComponentSize()
      .size(48.dp)
      .clickable(enabled = enabled, onClick = onClick)
      .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(if (selected) visualSize + 4.dp else visualSize)
        .shadow(if (selected) 8.dp else 2.dp, CircleShape)
        .clip(CircleShape)
        .background(if (selected) Color(0xFFFFF09E) else rimColor)
        .padding(if (selected) 2.5.dp else 2.dp)
        .clip(CircleShape)
        .background(centerColor)
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val r = size.minDimension / 2f
        drawCircle(
          color = Color.White.copy(alpha = 0.85f),
          radius = r * 0.88f,
          style = Stroke(width = 3.2f)
        )
        // Dashed casino edge notches
        for (i in 0 until 8) {
          drawArc(
            color = Color.White.copy(alpha = 0.9f),
            startAngle = i * 45f - 8f,
            sweepAngle = 16f,
            useCenter = false,
            topLeft = Offset(size.width * 0.06f, size.height * 0.06f),
            size = Size(size.width * 0.88f, size.height * 0.88f),
            style = Stroke(width = 4.5f, cap = StrokeCap.Butt)
          )
        }
      }
      Text(
        text = label,
        color = Color.White,
        fontSize = if (label.length >= 4) 10.sp else 11.5.sp,
        fontWeight = FontWeight.Black,
        maxLines = 1
      )
    }
  }
}

/**
 * Reusable golden alarm-clock countdown badge matching Tiger Dragon & Roulette screenshots.
 */
@Composable
internal fun GoldenAlarmClockTimer(
  seconds: Int,
  isLocked: Boolean = false,
  modifier: Modifier = Modifier
) {
  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier.size(66.dp)
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val cx = size.width / 2f
      val cy = size.height * 0.56f
      val r = size.minDimension * 0.36f
      // Ears / bells
      drawCircle(Color(0xFFFFB703), r * 0.34f, Offset(cx - r * 0.72f, cy - r * 0.72f))
      drawCircle(Color(0xFFFFB703), r * 0.34f, Offset(cx + r * 0.72f, cy - r * 0.72f))
      drawCircle(Color(0xFF9A3412), r * 0.14f, Offset(cx, cy - r * 1.02f))
      // Feet
      drawLine(Color(0xFFFFB703), Offset(cx - r * 0.55f, cy + r * 0.75f), Offset(cx - r * 0.82f, cy + r * 1.05f), 5f, StrokeCap.Round)
      drawLine(Color(0xFFFFB703), Offset(cx + r * 0.55f, cy + r * 0.75f), Offset(cx + r * 0.82f, cy + r * 1.05f), 5f, StrokeCap.Round)
      // Clock body
      drawCircle(
        brush = Brush.radialGradient(listOf(Color(0xFFFFE57F), Color(0xFFF59E0B), Color(0xFFB45309))),
        radius = r * 1.06f,
        center = Offset(cx, cy)
      )
      drawCircle(Color(0xFFFFF8E1), r * 0.84f, Offset(cx, cy))
      drawCircle(Color(0xFFD97706), r * 0.84f, Offset(cx, cy), style = Stroke(2.5f))
    }
    Text(
      text = if (isLocked) "GO" else seconds.coerceAtLeast(0).toString(),
      color = if (seconds <= 3 && !isLocked) Color(0xFFDC2626) else Color(0xFF7C2D12),
      fontSize = if (isLocked) 14.sp else 19.sp,
      fontWeight = FontWeight.Black,
      modifier = Modifier.padding(top = 7.dp)
    )
  }
}

/**
 * Compact dark/gold coin balance bar with working + button.
 */
@Composable
internal fun CompactCoinBalancePill(
  balance: Long,
  pillBackground: Color = Color(0xCC2A1A0B),
  borderColor: Color = Color(0xFFFFD166),
  textColor: Color = Color.White,
  onAddClick: () -> Unit = {},
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(999.dp),
    color = pillBackground,
    border = BorderStroke(1.2.dp, borderColor),
    modifier = modifier
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
      modifier = Modifier.padding(start = 6.dp, end = 4.dp, top = 3.dp, bottom = 3.dp)
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(20.dp)
          .clip(CircleShape)
          .background(Brush.radialGradient(listOf(Color(0xFFFFF59D), Color(0xFFF59E0B))))
          .border(1.dp, Color(0xFF92400E), CircleShape)
      ) {
        Text("G", color = Color(0xFF78350F), fontSize = 11.sp, fontWeight = FontWeight.Black)
      }
      Text(
        text = LivoGameBettingChips.formatFull(balance),
        color = textColor,
        fontSize = 12.sp,
        fontWeight = FontWeight.ExtraBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .size(22.dp)
          .clip(CircleShape)
          .background(Color(0xFFFFA000))
          .border(1.dp, Color(0xFFFFF3CD), CircleShape)
          .clickable(onClick = onAddClick)
      ) {
        Icon(Icons.Default.Add, contentDescription = "Wallet", tint = Color(0xFF3E2723), modifier = Modifier.size(14.dp))
      }
    }
  }
}
