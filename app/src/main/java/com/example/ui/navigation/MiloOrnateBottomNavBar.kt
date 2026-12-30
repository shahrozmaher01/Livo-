package com.example.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun MiloOrnateBottomNavBar(
  selectedTab: BottomTab,
  unreadMessages: Int,
  onSelectTab: (BottomTab) -> Unit,
  onOpenSearch: () -> Unit
) {
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .background(
        Brush.verticalGradient(
          listOf(Color(0x000A0118), Color(0xEE0C021C), Color(0xFF070112))
        )
      )
      .windowInsetsPadding(WindowInsets.navigationBars)
  ) {
    // Full ornate gold-and-purple frame background + bottom crystals + winged heart jewel
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(92.dp)
    ) {
      Canvas(
        modifier = Modifier
          .fillMaxWidth()
          .height(92.dp)
      ) {
        val w = size.width
        val h = size.height
        val barTop = h * 0.18f
        val barBottom = h * 0.80f
        val barH = barBottom - barTop
        val padX = w * 0.025f
        val barW = w - padX * 2f
        val cornerR = barH * 0.48f

        // Bottom purple neon aura
        drawOval(
          brush = Brush.radialGradient(
            colors = listOf(Color(0x99A855F7), Color(0x447E22CE), Color.Transparent),
            center = Offset(w * 0.5f, barBottom + 6f),
            radius = w * 0.45f
          ),
          topLeft = Offset(w * 0.08f, barBottom - 10f),
          size = Size(w * 0.84f, h * 0.34f)
        )

        // Main purple glass body
        drawRoundRect(
          brush = Brush.verticalGradient(
            listOf(Color(0xFF360B72), Color(0xFF1D0444), Color(0xFF110128))
          ),
          topLeft = Offset(padX, barTop),
          size = Size(barW, barH),
          cornerRadius = CornerRadius(cornerR, cornerR)
        )

        // Subtle inner purple top highlight sheen
        drawRoundRect(
          brush = Brush.horizontalGradient(
            listOf(
              Color(0x00C084FC),
              Color(0x66C084FC),
              Color(0x99E879F9),
              Color(0x66C084FC),
              Color(0x00C084FC)
            )
          ),
          topLeft = Offset(padX + cornerR * 0.3f, barTop + 2f),
          size = Size(barW - cornerR * 0.6f, barH * 0.16f),
          cornerRadius = CornerRadius(12f, 12f)
        )

        // Corner amethyst crystal leaves (left & right)
        val leftCrystal = Path().apply {
          moveTo(padX - 4f, barTop + barH * 0.50f)
          lineTo(padX - 10f, barTop + barH * 0.78f)
          lineTo(padX + 18f, barBottom + 4f)
          lineTo(padX + 34f, barBottom - 2f)
          close()
        }
        drawPath(
          leftCrystal,
          brush = Brush.linearGradient(
            listOf(Color(0xFFF0ABFC), Color(0xFF9333EA), Color(0xFF581C87)),
            start = Offset(padX - 8f, barTop + barH * 0.5f),
            end = Offset(padX + 34f, barBottom)
          )
        )
        val rightCrystal = Path().apply {
          moveTo(w - padX + 4f, barTop + barH * 0.50f)
          lineTo(w - padX + 10f, barTop + barH * 0.78f)
          lineTo(w - padX - 18f, barBottom + 4f)
          lineTo(w - padX - 34f, barBottom - 2f)
          close()
        }
        drawPath(
          rightCrystal,
          brush = Brush.linearGradient(
            listOf(Color(0xFFF0ABFC), Color(0xFF9333EA), Color(0xFF581C87)),
            start = Offset(w - padX + 8f, barTop + barH * 0.5f),
            end = Offset(w - padX - 34f, barBottom)
          )
        )

        // Outer gleaming gold frame border
        val goldBrush = Brush.horizontalGradient(
          listOf(
            Color(0xFFB45309),
            Color(0xFFFDE047),
            Color(0xFFFFF8D1),
            Color(0xFFF59E0B),
            Color(0xFFFDE047),
            Color(0xFFFFF8D1),
            Color(0xFFF59E0B),
            Color(0xFFB45309)
          )
        )
        drawRoundRect(
          brush = goldBrush,
          topLeft = Offset(padX, barTop),
          size = Size(barW, barH),
          cornerRadius = CornerRadius(cornerR, cornerR),
          style = Stroke(width = 4.6f)
        )
        // Thin bright cream inner highlight rim
        drawRoundRect(
          color = Color(0x99FFFBEB),
          topLeft = Offset(padX + 3.2f, barTop + 3.2f),
          size = Size(barW - 6.4f, barH - 6.4f),
          cornerRadius = CornerRadius(cornerR - 2f, cornerR - 2f),
          style = Stroke(width = 1.2f)
        )

        // Glowing vertical purple dividers between the 5 tabs
        for (i in 1..4) {
          val x = padX + barW * (i / 5f)
          drawLine(
            brush = Brush.verticalGradient(
              listOf(
                Color.Transparent,
                Color(0xCCE879F9),
                Color(0xFFFFFFFF),
                Color(0xCCE879F9),
                Color.Transparent
              )
            ),
            start = Offset(x, barTop + barH * 0.14f),
            end = Offset(x, barBottom - barH * 0.14f),
            strokeWidth = 2.4f,
            cap = StrokeCap.Round
          )
        }

        // Bottom ornate golden scroll ribbon flanking the center heart
        val scrollY = barBottom + 2f
        val leftScroll = Path().apply {
          moveTo(padX + barW * 0.12f, scrollY)
          quadraticTo(w * 0.30f, scrollY + 6f, w * 0.44f, scrollY + 1f)
        }
        drawPath(leftScroll, brush = goldBrush, style = Stroke(width = 3.8f, cap = StrokeCap.Round))
        val rightScroll = Path().apply {
          moveTo(w - padX - barW * 0.12f, scrollY)
          quadraticTo(w * 0.70f, scrollY + 6f, w * 0.56f, scrollY + 1f)
        }
        drawPath(rightScroll, brush = goldBrush, style = Stroke(width = 3.8f, cap = StrokeCap.Round))

        // Left & right bottom diamond gems
        drawDiamondGem(Offset(padX + barW * 0.13f, scrollY), 10f)
        drawDiamondGem(Offset(w - padX - barW * 0.13f, scrollY), 10f)

        // Bottom-center winged purple heart jewel
        drawWingedHeartJewel(Offset(w * 0.5f, scrollY + 3f), scale = 1.0f)

        // Ambient sparkles along top rim
        drawFourPointSparkle(Offset(w * 0.50f, barTop), 9f, Color(0xFFFFF8C5))
        drawFourPointSparkle(Offset(w * 0.84f, barTop - 4f), 10f, Color(0xFFF5D0FE))
      }

      // 5 Interactive Tabs aligned cleanly inside the ornate bar
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .fillMaxWidth()
          .height(74.dp)
          .padding(horizontal = 10.dp)
          .align(Alignment.TopCenter)
          .offset(y = 2.dp)
      ) {
        OrnateTabItem(
          label = "Home",
          iconType = OrnateIconType.HOME,
          selected = selectedTab == BottomTab.HOME,
          testTag = "nav_tab_home",
          onClick = { onSelectTab(BottomTab.HOME) }
        )
        OrnateTabItem(
          label = "Search",
          iconType = OrnateIconType.SEARCH,
          selected = false,
          testTag = "nav_tab_search",
          onClick = onOpenSearch
        )
        OrnateTabItem(
          label = "MILO",
          iconType = OrnateIconType.MILO,
          selected = selectedTab == BottomTab.MOMENT,
          testTag = "nav_tab_milo",
          onClick = { onSelectTab(BottomTab.MOMENT) }
        )
        OrnateTabItem(
          label = "Chat",
          iconType = OrnateIconType.CHAT,
          selected = selectedTab == BottomTab.CHAT,
          testTag = "nav_tab_chat",
          badgeCount = unreadMessages,
          onClick = { onSelectTab(BottomTab.CHAT) }
        )
        OrnateTabItem(
          label = "Me",
          iconType = OrnateIconType.ME,
          selected = selectedTab == BottomTab.ME,
          testTag = "nav_tab_me",
          onClick = { onSelectTab(BottomTab.ME) }
        )
      }
    }
  }
}

private enum class OrnateIconType { HOME, SEARCH, MILO, CHAT, ME }

@Composable
private fun RowScope.OrnateTabItem(
  label: String,
  iconType: OrnateIconType,
  selected: Boolean,
  testTag: String,
  badgeCount: Int = 0,
  onClick: () -> Unit
) {
  val interactionSource = remember { MutableInteractionSource() }
  val iconScale by animateFloatAsState(
    targetValue = if (selected) 1.09f else 0.96f,
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
    label = "tab_icon_scale"
  )
  val labelColor by animateColorAsState(
    targetValue = if (selected) Color.White else Color(0xFFF3E8FF),
    label = "tab_label_color"
  )

  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .weight(1f)
      .fillMaxHeight()
      .heightIn(min = 48.dp)
      .semantics { contentDescription = label }
      .clickable(
        interactionSource = interactionSource,
        indication = null,
        onClick = onClick
      )
      .testTag(testTag)
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
      modifier = Modifier.fillMaxSize()
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(width = 56.dp, height = 38.dp)
          .scale(iconScale)
      ) {
        if (selected) {
          // Soft royal violet spotlight behind active icon
          Box(
            modifier = Modifier
              .size(44.dp)
              .background(
                Brush.radialGradient(listOf(Color(0x99C084FC), Color(0x339333EA), Color.Transparent))
              )
          )
        }
        Canvas(modifier = Modifier.fillMaxSize()) {
          when (iconType) {
            OrnateIconType.HOME -> drawWingedHomeIcon(selected)
            OrnateIconType.SEARCH -> drawRoyalSearchIcon(selected)
            OrnateIconType.MILO -> drawMiloSparkleIcon(selected)
            OrnateIconType.CHAT -> drawRoyalChatIcon(selected)
            OrnateIconType.ME -> drawRoyalMeIcon(selected)
          }
        }
      }

      // Active Glowing Amethyst Pill vs Clean Crisp White Label
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .offset(y = (-2).dp)
          .then(
            if (selected) {
              Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(
                  Brush.verticalGradient(
                    listOf(Color(0xFF9333EA), Color(0xFF6B21A8), Color(0xFF4C1D95))
                  )
                )
                .border(
                  width = 1.3.dp,
                  brush = Brush.horizontalGradient(
                    listOf(Color(0xFFFDE047), Color(0xFFFFF8D1), Color(0xFFF59E0B), Color(0xFFFDE047))
                  ),
                  shape = RoundedCornerShape(999.dp)
                )
                .padding(horizontal = 12.dp, vertical = 2.dp)
            } else {
              Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            }
          )
      ) {
        Text(
          text = label,
          color = labelColor,
          fontSize = if (selected) 11.sp else 10.5.sp,
          fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }

    if (badgeCount > 0) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(top = 8.dp, end = 6.dp)
          .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
          .clip(CircleShape)
          .background(Color(0xFFEF4444))
          .border(1.dp, Color(0xFFFDE047), CircleShape)
          .padding(horizontal = 4.dp)
      ) {
        Text(
          text = if (badgeCount > 99) "99+" else "$badgeCount",
          color = Color.White,
          fontSize = 8.5.sp,
          fontWeight = FontWeight.ExtraBold
        )
      }
    }
  }
}

private fun DrawScope.goldVerticalBrush(top: Float, bottom: Float): Brush =
  Brush.verticalGradient(
    colors = listOf(Color(0xFFFFF7B2), Color(0xFFFBBF24), Color(0xFFD97706)),
    startY = top,
    endY = bottom
  )

private fun DrawScope.drawOrbitalGlow(center: Offset, rx: Float, ry: Float) {
  drawArc(
    brush = Brush.horizontalGradient(
      listOf(Color(0x00E879F9), Color(0xCCB86BFF), Color(0xFFFFFFFF), Color(0xCCB86BFF), Color(0x00E879F9))
    ),
    startAngle = 15f,
    sweepAngle = 165f,
    useCenter = false,
    topLeft = Offset(center.x - rx, center.y - ry),
    size = Size(rx * 2f, ry * 2f),
    style = Stroke(width = 2.6f, cap = StrokeCap.Round)
  )
}

private fun DrawScope.drawMiniCrown(cx: Float, bottomY: Float, w: Float, h: Float) {
  val path = Path().apply {
    moveTo(cx - w * 0.44f, bottomY)
    lineTo(cx - w * 0.50f, bottomY - h * 0.72f)
    lineTo(cx - w * 0.18f, bottomY - h * 0.36f)
    lineTo(cx, bottomY - h)
    lineTo(cx + w * 0.18f, bottomY - h * 0.36f)
    lineTo(cx + w * 0.50f, bottomY - h * 0.72f)
    lineTo(cx + w * 0.44f, bottomY)
    close()
  }
  drawPath(path, brush = goldVerticalBrush(bottomY - h, bottomY))
  drawPath(path, color = Color(0xFF92400E), style = Stroke(width = 1.2f, join = StrokeJoin.Round))
  // Tiny purple center jewel
  drawCircle(Color(0xFFC084FC), radius = h * 0.18f, center = Offset(cx, bottomY - h * 0.30f))
  drawCircle(Color(0xFFF5D0FE), radius = h * 0.08f, center = Offset(cx, bottomY - h * 0.32f))
}

private fun DrawScope.drawWingedHomeIcon(selected: Boolean) {
  val cx = size.width * 0.5f
  val cy = size.height * 0.58f
  val hw = size.width * 0.24f
  val hh = size.height * 0.34f

  // White/lavender wings (extra prominent when selected or always regal matching Pic 3)
  val wingColor = if (selected) Color(0xFFFFFFFF) else Color(0xFFE9D5FF)
  val leftWing = Path().apply {
    moveTo(cx - hw * 0.7f, cy + hh * 0.65f)
    quadraticTo(cx - hw * 1.9f, cy + hh * 0.2f, cx - hw * 2.0f, cy - hh * 0.75f)
    quadraticTo(cx - hw * 1.25f, cy - hh * 0.2f, cx - hw * 0.8f, cy + hh * 0.1f)
    close()
  }
  drawPath(leftWing, color = wingColor.copy(alpha = if (selected) 0.96f else 0.70f))
  val rightWing = Path().apply {
    moveTo(cx + hw * 0.7f, cy + hh * 0.65f)
    quadraticTo(cx + hw * 1.9f, cy + hh * 0.2f, cx + hw * 2.0f, cy - hh * 0.75f)
    quadraticTo(cx + hw * 1.25f, cy - hh * 0.2f, cx + hw * 0.8f, cy + hh * 0.1f)
    close()
  }
  drawPath(rightWing, color = wingColor.copy(alpha = if (selected) 0.96f else 0.70f))

  // House body
  val body = Path().apply {
    moveTo(cx - hw * 0.82f, cy - hh * 0.05f)
    lineTo(cx, cy - hh * 0.78f)
    lineTo(cx + hw * 0.82f, cy - hh * 0.05f)
    lineTo(cx + hw * 0.82f, cy + hh * 0.95f)
    lineTo(cx - hw * 0.82f, cy + hh * 0.95f)
    close()
  }
  drawPath(body, brush = goldVerticalBrush(cy - hh * 0.78f, cy + hh * 0.95f))
  drawPath(body, color = Color(0xFF92400E), style = Stroke(width = 1.6f, join = StrokeJoin.Round))

  // Roof ridge
  val roof = Path().apply {
    moveTo(cx - hw * 1.05f, cy + hh * 0.04f)
    lineTo(cx, cy - hh * 0.92f)
    lineTo(cx + hw * 1.05f, cy + hh * 0.04f)
  }
  drawPath(roof, brush = goldVerticalBrush(cy - hh, cy), style = Stroke(width = 4.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))

  // 4-pane window
  val winSize = hw * 0.30f
  val winColor = Color(0xFF78350F)
  drawRect(winColor, topLeft = Offset(cx - winSize - 1.5f, cy + 2f), size = Size(winSize, winSize))
  drawRect(winColor, topLeft = Offset(cx + 1.5f, cy + 2f), size = Size(winSize, winSize))
  drawRect(winColor, topLeft = Offset(cx - winSize - 1.5f, cy + winSize + 5f), size = Size(winSize, winSize))
  drawRect(winColor, topLeft = Offset(cx + 1.5f, cy + winSize + 5f), size = Size(winSize, winSize))

  // Crown perched atop roof
  drawMiniCrown(cx = cx, bottomY = cy - hh * 0.82f, w = hw * 1.2f, h = hh * 0.68f)
}

private fun DrawScope.drawRoyalSearchIcon(selected: Boolean) {
  val cx = size.width * 0.44f
  val cy = size.height * 0.50f
  val r = size.height * 0.27f

  drawOrbitalGlow(Offset(size.width * 0.50f, size.height * 0.72f), size.width * 0.34f, size.height * 0.16f)

  // Handle
  drawLine(
    brush = goldVerticalBrush(cy, size.height * 0.92f),
    start = Offset(cx + r * 0.68f, cy + r * 0.68f),
    end = Offset(cx + r * 1.58f, cy + r * 1.48f),
    strokeWidth = 9.5f,
    cap = StrokeCap.Round
  )
  drawLine(
    color = Color(0xFFFFF8D1),
    start = Offset(cx + r * 0.70f, cy + r * 0.60f),
    end = Offset(cx + r * 1.50f, cy + r * 1.32f),
    strokeWidth = 2.0f,
    cap = StrokeCap.Round
  )

  // Purple crystal lens
  drawCircle(
    brush = Brush.radialGradient(
      colors = listOf(Color(0xFFC084FC), Color(0xFF7E22CE), Color(0xFF3B0764)),
      center = Offset(cx - r * 0.22f, cy - r * 0.22f),
      radius = r * 1.25f
    ),
    radius = r,
    center = Offset(cx, cy)
  )
  // Lens shine arc
  drawArc(
    color = Color(0xBBF5D0FE),
    startAngle = 200f,
    sweepAngle = 70f,
    useCenter = false,
    topLeft = Offset(cx - r * 0.72f, cy - r * 0.72f),
    size = Size(r * 1.44f, r * 1.44f),
    style = Stroke(width = 2.4f, cap = StrokeCap.Round)
  )
  // Gold rim
  drawCircle(
    brush = goldVerticalBrush(cy - r, cy + r),
    radius = r,
    center = Offset(cx, cy),
    style = Stroke(width = if (selected) 5.8f else 5.0f)
  )
  // Tiny crown on top
  drawMiniCrown(cx = cx + r * 0.14f, bottomY = cy - r * 0.88f, w = r * 1.15f, h = r * 0.68f)
  drawFourPointSparkle(Offset(cx + r * 1.35f, cy - r * 0.05f), 7f, Color(0xFFF5D0FE))
}

private fun DrawScope.drawMiloSparkleIcon(selected: Boolean) {
  val cx = size.width * 0.48f
  val cy = size.height * 0.50f
  val bigR = size.height * if (selected) 0.40f else 0.36f
  drawFourPointSparkle(Offset(cx, cy), bigR, Color(0xFFFBBF24), bordered = true)
  drawFourPointSparkle(Offset(cx + bigR * 0.88f, cy - bigR * 0.50f), bigR * 0.36f, Color(0xFFFDE047), bordered = true)
  drawFourPointSparkle(Offset(cx + bigR * 0.78f, cy + bigR * 0.56f), bigR * 0.42f, Color(0xFFF59E0B), bordered = true)
  drawFourPointSparkle(Offset(cx - bigR * 0.78f, cy + bigR * 0.42f), bigR * 0.22f, Color(0xFFF5D0FE))
}

private fun DrawScope.drawRoyalChatIcon(selected: Boolean) {
  val cx = size.width * 0.50f
  val cy = size.height * 0.48f
  val rx = size.width * 0.30f
  val ry = size.height * 0.29f

  drawOrbitalGlow(Offset(cx, size.height * 0.74f), size.width * 0.36f, size.height * 0.16f)

  val bubble = Path().apply {
    addOval(androidx.compose.ui.geometry.Rect(cx - rx, cy - ry, cx + rx, cy + ry))
  }
  val tail = Path().apply {
    moveTo(cx - rx * 0.55f, cy + ry * 0.55f)
    lineTo(cx - rx * 0.92f, cy + ry * 1.15f)
    lineTo(cx - rx * 0.08f, cy + ry * 0.82f)
    close()
  }
  val brush = goldVerticalBrush(cy - ry, cy + ry * 1.1f)
  drawPath(tail, brush = brush)
  drawPath(bubble, brush = brush)
  drawPath(bubble, color = Color(0xFF92400E), style = Stroke(width = if (selected) 2.2f else 1.5f))

  // 3 purple jewel dots inside bubble
  listOf(-rx * 0.42f, 0f, rx * 0.42f).forEach { dx ->
    val dotC = Offset(cx + dx, cy)
    drawCircle(
      brush = Brush.radialGradient(
        colors = listOf(Color(0xFFF0ABFC), Color(0xFF9333EA), Color(0xFF4C1D95)),
        center = Offset(dotC.x - 1.5f, dotC.y - 1.5f),
        radius = ry * 0.42f
      ),
      radius = ry * 0.24f,
      center = dotC
    )
    drawCircle(Color(0xFF3B0764), radius = ry * 0.24f, center = dotC, style = Stroke(width = 1.0f))
  }
}

private fun DrawScope.drawRoyalMeIcon(selected: Boolean) {
  val cx = size.width * 0.48f
  val cy = size.height * 0.54f
  val rHead = size.height * 0.21f

  drawOrbitalGlow(Offset(size.width * 0.50f, size.height * 0.72f), size.width * 0.34f, size.height * 0.16f)

  // Shoulders bust
  val body = Path().apply {
    moveTo(cx - rHead * 1.65f, cy + rHead * 1.60f)
    quadraticTo(cx - rHead * 1.50f, cy + rHead * 0.20f, cx, cy + rHead * 0.20f)
    quadraticTo(cx + rHead * 1.50f, cy + rHead * 0.20f, cx + rHead * 1.65f, cy + rHead * 1.60f)
    close()
  }
  drawPath(body, brush = goldVerticalBrush(cy + rHead * 0.20f, cy + rHead * 1.60f))
  drawPath(body, color = Color(0xFF92400E), style = Stroke(width = if (selected) 2.0f else 1.4f, join = StrokeJoin.Round))

  // Head
  val headCenter = Offset(cx, cy - rHead * 0.52f)
  drawCircle(
    brush = Brush.radialGradient(
      colors = listOf(Color(0xFFFFF8C5), Color(0xFFFBBF24), Color(0xFFD97706)),
      center = Offset(headCenter.x - rHead * 0.28f, headCenter.y - rHead * 0.28f),
      radius = rHead * 1.4f
    ),
    radius = rHead,
    center = headCenter
  )
  drawCircle(Color(0xFF92400E), radius = rHead, center = headCenter, style = Stroke(width = 1.4f))

  // Crown perched atop right side of head
  drawMiniCrown(cx = cx + rHead * 0.78f, bottomY = headCenter.y - rHead * 0.45f, w = rHead * 1.25f, h = rHead * 0.90f)
}

private fun DrawScope.drawFourPointSparkle(center: Offset, radius: Float, color: Color, bordered: Boolean = false) {
  val inner = radius * 0.28f
  val path = Path().apply {
    moveTo(center.x, center.y - radius)
    quadraticTo(center.x + inner * 0.4f, center.y - inner * 0.4f, center.x + radius * 0.88f, center.y)
    quadraticTo(center.x + inner * 0.4f, center.y + inner * 0.4f, center.x, center.y + radius)
    quadraticTo(center.x - inner * 0.4f, center.y + inner * 0.4f, center.x - radius * 0.88f, center.y)
    quadraticTo(center.x - inner * 0.4f, center.y - inner * 0.4f, center.x, center.y - radius)
    close()
  }
  if (bordered) {
    drawPath(
      path,
      brush = Brush.verticalGradient(
        listOf(Color(0xFFFFF8C5), color, Color(0xFFB45309)),
        startY = center.y - radius,
        endY = center.y + radius
      )
    )
    drawPath(path, color = Color(0xFF92400E), style = Stroke(width = 1.4f, join = StrokeJoin.Round))
  } else {
    drawPath(path, color = color)
  }
}

private fun DrawScope.drawDiamondGem(center: Offset, r: Float) {
  val path = Path().apply {
    moveTo(center.x, center.y - r)
    lineTo(center.x + r, center.y)
    lineTo(center.x, center.y + r)
    lineTo(center.x - r, center.y)
    close()
  }
  drawPath(
    path,
    brush = Brush.linearGradient(
      listOf(Color(0xFFF5D0FE), Color(0xFFA855F7), Color(0xFF581C87)),
      start = Offset(center.x - r, center.y - r),
      end = Offset(center.x + r, center.y + r)
    )
  )
  drawPath(path, color = Color(0xFFFDE047), style = Stroke(width = 2.0f, join = StrokeJoin.Round))
}

private fun DrawScope.drawWingedHeartJewel(center: Offset, scale: Float) {
  val r = 13f * scale
  val gold = goldVerticalBrush(center.y - r, center.y + r)
  // Golden wings
  val lw = Path().apply {
    moveTo(center.x - r * 0.5f, center.y + r * 0.3f)
    quadraticTo(center.x - r * 2.4f, center.y + r * 0.1f, center.x - r * 2.6f, center.y - r * 0.9f)
    quadraticTo(center.x - r * 1.4f, center.y - r * 0.2f, center.x - r * 0.6f, center.y - r * 0.1f)
    close()
  }
  val rw = Path().apply {
    moveTo(center.x + r * 0.5f, center.y + r * 0.3f)
    quadraticTo(center.x + r * 2.4f, center.y + r * 0.1f, center.x + r * 2.6f, center.y - r * 0.9f)
    quadraticTo(center.x + r * 1.4f, center.y - r * 0.2f, center.x + r * 0.6f, center.y - r * 0.1f)
    close()
  }
  drawPath(lw, brush = gold)
  drawPath(lw, color = Color(0xFF92400E), style = Stroke(width = 1.2f))
  drawPath(rw, brush = gold)
  drawPath(rw, color = Color(0xFF92400E), style = Stroke(width = 1.2f))

  // Heart gem
  val heart = Path().apply {
    moveTo(center.x, center.y + r * 0.95f)
    cubicTo(center.x - r * 1.55f, center.y + r * 0.1f, center.x - r * 1.05f, center.y - r * 1.15f, center.x, center.y - r * 0.35f)
    cubicTo(center.x + r * 1.05f, center.y - r * 1.15f, center.x + r * 1.55f, center.y + r * 0.1f, center.x, center.y + r * 0.95f)
    close()
  }
  drawPath(
    heart,
    brush = Brush.radialGradient(
      colors = listOf(Color(0xFFF5D0FE), Color(0xFFA855F7), Color(0xFF6B21A8)),
      center = Offset(center.x - r * 0.22f, center.y - r * 0.22f),
      radius = r * 1.4f
    )
  )
  drawPath(heart, brush = gold, style = Stroke(width = 3.0f, join = StrokeJoin.Round))
}
