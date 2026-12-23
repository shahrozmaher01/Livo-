package com.example.ui.screens.gaming

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.gaming.PlayingCard
import com.example.data.gaming.formatDemoCoins

object CasinoColors {
  val ObsidianBlack = Color(0xFF07040E)
  val DeepPurple = Color(0xFF15082A)
  val RoyalPurple = Color(0xFF280D4F)
  val VelvetCard = Color(0xFF1C0C36)
  val VelvetSurface = Color(0xFF251044)
  val CrimsonRed = Color(0xFFDC143C)
  val RubyGlow = Color(0xFFFF2D55)
  val DeepRuby = Color(0xFF7A0C24)
  val SapphireBlue = Color(0xFF1D4ED8)
  val ElectricBlue = Color(0xFF3B82F6)
  val GoldPrimary = Color(0xFFF5B727)
  val GoldBright = Color(0xFFFFE07D)
  val GoldDark = Color(0xFFB47808)
  val EmeraldWin = Color(0xFF10B981)
  val NeonPurple = Color(0xFFA855F7)
  val IvoryText = Color(0xFFFFF8EB)
  val MutedText = Color(0xFFBFAFD8)

  val GoldGradient = Brush.horizontalGradient(
    listOf(Color(0xFFB87B0A), Color(0xFFFFD86A), Color(0xFFF5B727), Color(0xFFCC8C0E))
  )
  val GoldVerticalGradient = Brush.verticalGradient(
    listOf(Color(0xFFFFE28A), Color(0xFFF5B727), Color(0xFF9C6606))
  )
  val BackgroundGradient = Brush.verticalGradient(
    listOf(Color(0xFF1E0938), Color(0xFF110521), Color(0xFF07040E))
  )
  val CrimsonGradient = Brush.horizontalGradient(
    listOf(Color(0xFF7A0920), Color(0xFFDC143C), Color(0xFF8C0C26))
  )
  val SapphireGradient = Brush.horizontalGradient(
    listOf(Color(0xFF0E2A6E), Color(0xFF2563EB), Color(0xFF10307A))
  )
}

val CinzelDisplayFont = FontFamily(Font(R.font.cinzel, FontWeight.Bold))
val JakartaSansFont = FontFamily(Font(R.font.plus_jakarta_sans, FontWeight.Normal))

@Composable
fun CasinoTableBackdrop(
  modifier: Modifier = Modifier,
  content: @Composable BoxScope.() -> Unit
) {
  Box(modifier = modifier.fillMaxSize().background(CasinoColors.ObsidianBlack)) {
    Image(
      painter = painterResource(id = R.drawable.img_casino_table_felt),
      contentDescription = null,
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize()
    )
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            listOf(Color(0x990A0416), Color(0x4416082C), Color(0xCC07040E))
          )
        )
    )
    content()
  }
}

@Composable
fun LivoCrownBrandLogo(
  modifier: Modifier = Modifier,
  subtitle: String = "ROYAL GAMING"
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(40.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(
          Brush.radialGradient(
            listOf(Color(0xFF3E136B), Color(0xFF160726))
          )
        )
        .border(1.4.dp, CasinoColors.GoldVerticalGradient, RoundedCornerShape(12.dp))
    ) {
      Icon(
        painter = painterResource(id = R.drawable.ic_crown),
        contentDescription = "LIVO Golden Crown",
        tint = CasinoColors.GoldBright,
        modifier = Modifier.size(24.dp)
      )
    }
    Spacer(modifier = Modifier.width(8.dp))
    Column {
      Text(
        text = "LIVO",
        fontFamily = CinzelDisplayFont,
        color = CasinoColors.GoldBright,
        fontSize = 20.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 2.4.sp
      )
      Text(
        text = subtitle,
        fontFamily = JakartaSansFont,
        color = CasinoColors.MutedText,
        fontSize = 8.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.6.sp
      )
    }
  }
}

@Composable
fun CasinoCoinPill(
  balance: Long,
  onAddCoinsClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(24.dp),
    color = Color(0xDD170A2B),
    border = BorderStroke(1.1.dp, CasinoColors.GoldPrimary.copy(alpha = 0.78f)),
    modifier = modifier.heightIn(min = 38.dp)
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(start = 10.dp, end = if (onAddCoinsClick != null) 4.dp else 12.dp, top = 4.dp, bottom = 4.dp)
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(22.dp)
          .clip(CircleShape)
          .background(CasinoColors.GoldVerticalGradient)
      ) {
        Text(
          text = "₵",
          color = Color(0xFF2B1600),
          fontSize = 13.sp,
          fontWeight = FontWeight.ExtraBold
        )
      }
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = formatDemoCoins(balance),
        fontFamily = JakartaSansFont,
        color = CasinoColors.GoldBright,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 13.sp,
        maxLines = 1,
        modifier = Modifier.testTag("casino_coin_balance_text")
      )
      if (onAddCoinsClick != null) {
        Spacer(modifier = Modifier.width(6.dp))
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(26.dp)
            .clip(CircleShape)
            .background(CasinoColors.CrimsonRed)
            .border(1.dp, CasinoColors.GoldBright, CircleShape)
            .clickable(onClick = onAddCoinsClick)
            .testTag("casino_add_coins_button")
        ) {
          Icon(
            imageVector = Icons.Default.Add,
            contentDescription = "Add demo coins",
            tint = Color.White,
            modifier = Modifier.size(16.dp)
          )
        }
      }
    }
  }
}

@Composable
fun GlossyGoldButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  isCrimson: Boolean = false,
  height: Dp = 48.dp,
  leadingIcon: (@Composable () -> Unit)? = null
) {
  val bgBrush = when {
    !enabled -> Brush.horizontalGradient(listOf(Color(0xFF3E3552), Color(0xFF2C253A)))
    isCrimson -> CasinoColors.CrimsonGradient
    else -> CasinoColors.GoldGradient
  }
  val contentColor = when {
    !enabled -> Color(0xFF8A7CA8)
    isCrimson -> Color.White
    else -> Color(0xFF251200)
  }
  val borderColor = if (enabled) CasinoColors.GoldBright.copy(alpha = 0.85f) else Color(0xFF4F4568)

  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .heightIn(min = height)
      .shadow(if (enabled) 8.dp else 0.dp, RoundedCornerShape(14.dp), ambientColor = CasinoColors.GoldPrimary)
      .clip(RoundedCornerShape(14.dp))
      .background(bgBrush)
      .border(1.2.dp, borderColor, RoundedCornerShape(14.dp))
      .drawBehind {
        if (enabled) {
          drawRoundRect(
            brush = Brush.verticalGradient(
              listOf(Color.White.copy(alpha = 0.30f), Color.Transparent),
              startY = 0f,
              endY = size.height * 0.45f
            ),
            cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
          )
        }
      }
      .clickable(enabled = enabled, onClick = onClick)
      .padding(horizontal = 16.dp, vertical = 8.dp)
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center
    ) {
      if (leadingIcon != null) {
        leadingIcon()
        Spacer(modifier = Modifier.width(6.dp))
      }
      Text(
        text = text,
        fontFamily = CinzelDisplayFont,
        color = contentColor,
        fontSize = 13.5.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.9.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

@Composable
fun CasinoGameTopBar(
  title: String,
  balance: Long,
  onBackClick: () -> Unit,
  onAddCoins: () -> Unit,
  modifier: Modifier = Modifier
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
    modifier = modifier
      .fillMaxWidth()
      .statusBarsPadding()
      .padding(horizontal = 10.dp, vertical = 6.dp)
  ) {
    IconButton(
      onClick = onBackClick,
      modifier = Modifier
        .clip(CircleShape)
        .background(Color(0xAA1A0B31))
        .border(1.dp, CasinoColors.GoldPrimary.copy(alpha = 0.55f), CircleShape)
        .testTag("casino_game_back_button")
    ) {
      Icon(
        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
        contentDescription = "Back",
        tint = CasinoColors.GoldBright
      )
    }
    Text(
      text = title,
      fontFamily = CinzelDisplayFont,
      color = CasinoColors.GoldBright,
      fontSize = 16.sp,
      fontWeight = FontWeight.Bold,
      letterSpacing = 1.2.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
    )
    CasinoCoinPill(
      balance = balance,
      onAddCoinsClick = onAddCoins
    )
  }
}

/**
 * Animated Playing Card supporting face-down royal back & crisp face-up suit/rank rendering.
 */
@Composable
fun CasinoPlayingCard(
  card: PlayingCard?,
  isFaceUp: Boolean,
  modifier: Modifier = Modifier,
  width: Dp = 78.dp,
  height: Dp = 112.dp,
  highlightColor: Color? = null
) {
  val rotation by animateFloatAsState(
    targetValue = if (isFaceUp && card != null) 0f else 180f,
    animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
    label = "card_flip"
  )
  val showFront = rotation <= 90f && card != null

  val borderBrush = if (highlightColor != null) {
    Brush.linearGradient(listOf(highlightColor, CasinoColors.GoldBright, highlightColor))
  } else {
    Brush.linearGradient(listOf(CasinoColors.GoldBright, CasinoColors.GoldDark, CasinoColors.GoldBright))
  }

  Surface(
    shape = RoundedCornerShape(12.dp),
    shadowElevation = 10.dp,
    border = BorderStroke(if (highlightColor != null) 2.5.dp else 1.6.dp, borderBrush),
    color = if (showFront) Color(0xFFFFFDF7) else Color(0xFF1F0A3A),
    modifier = modifier
      .size(width, height)
      .graphicsLayer {
        rotationY = rotation
        cameraDistance = 12f * density
      }
  ) {
    if (showFront && card != null) {
      val inkColor = if (card.isRed) Color(0xFFC8102E) else Color(0xFF161326)
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(6.dp)
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.align(Alignment.TopStart)
        ) {
          Text(
            text = card.rank.label,
            color = inkColor,
            fontSize = (width.value * 0.22f).sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = (width.value * 0.22f).sp
          )
          Text(
            text = card.suit.symbol,
            color = inkColor,
            fontSize = (width.value * 0.19f).sp,
            lineHeight = (width.value * 0.19f).sp
          )
        }
        Text(
          text = card.suit.symbol,
          color = inkColor,
          fontSize = (width.value * 0.42f).sp,
          modifier = Modifier.align(Alignment.Center)
        )
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .graphicsLayer { rotationZ = 180f }
        ) {
          Text(
            text = card.rank.label,
            color = inkColor,
            fontSize = (width.value * 0.20f).sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = (width.value * 0.20f).sp
          )
        }
      }
    } else {
      // Ornate Royal Black/Purple/Gold Card Back
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .fillMaxSize()
          .padding(5.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(
            Brush.linearGradient(listOf(Color(0xFF2D0B59), Color(0xFF120622), Color(0xFF4A0E2E)))
          )
          .border(1.dp, CasinoColors.GoldPrimary.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
          .drawBehind {
            val step = 10.dp.toPx()
            var x = 0f
            while (x < size.width) {
              drawLine(
                color = Color(0x33F5B727),
                start = Offset(x, 0f),
                end = Offset(size.width, size.height - x),
                strokeWidth = 1f
              )
              x += step
            }
          }
          .graphicsLayer { rotationY = 180f }
      ) {
        Icon(
          painter = painterResource(id = R.drawable.ic_crown),
          contentDescription = null,
          tint = CasinoColors.GoldBright,
          modifier = Modifier.size(width * 0.34f)
        )
      }
    }
  }
}

@Composable
fun CasinoChipSelector(
  amounts: List<Long> = listOf(100L, 500L, 1_000L, 5_000L, 10_000L),
  selectedAmount: Long,
  onSelect: (Long) -> Unit,
  modifier: Modifier = Modifier
) {
  val chipColors = listOf(
    Color(0xFF2563EB),
    Color(0xFF7C3AED),
    Color(0xFFDC143C),
    Color(0xFFD97706),
    Color(0xFF059669)
  )
  LazyRow(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    modifier = modifier.fillMaxWidth(),
    contentPadding = PaddingValues(horizontal = 4.dp)
  ) {
    items(amounts.indices.toList()) { idx ->
      val amt = amounts[idx]
      val isSelected = selectedAmount == amt
      val baseColor = chipColors[idx % chipColors.size]
      val label = if (amt >= 1_000L) "${amt / 1_000L}K" else "$amt"

      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(52.dp)
          .clip(CircleShape)
          .background(if (isSelected) baseColor else baseColor.copy(alpha = 0.55f))
          .border(
            width = if (isSelected) 3.dp else 1.5.dp,
            color = if (isSelected) CasinoColors.GoldBright else Color.White.copy(alpha = 0.5f),
            shape = CircleShape
          )
          .drawBehind {
            drawCircle(
              color = Color.White.copy(alpha = if (isSelected) 0.75f else 0.3f),
              radius = size.minDimension * 0.36f,
              style = Stroke(
                width = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
              )
            )
          }
          .clickable { onSelect(amt) }
          .testTag("casino_chip_$amt")
      ) {
        Text(
          text = label,
          color = Color.White,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.ExtraBold
        )
      }
    }
  }
}

@Composable
fun DemoCoinsBadge(modifier: Modifier = Modifier) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = Color(0x661E0A38),
    border = BorderStroke(0.7.dp, CasinoColors.GoldPrimary.copy(alpha = 0.55f)),
    modifier = modifier
  ) {
    Text(
      text = "VIRTUAL COINS • DEMO PLAY",
      color = CasinoColors.GoldBright,
      fontSize = 9.sp,
      fontWeight = FontWeight.Bold,
      letterSpacing = 0.8.sp,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
    )
  }
}
