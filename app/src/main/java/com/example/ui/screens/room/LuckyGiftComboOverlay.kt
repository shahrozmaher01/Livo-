package com.example.ui.screens.room

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DynamicGiftEntity
import com.example.data.model.RoomGiftAnimationEvent
import com.example.ui.components.AnimatedCosmeticImage
import com.example.ui.components.UserAvatar
import com.example.ui.components.VipBadgePill
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class LuckyComboSession(
  val gift: DynamicGiftEntity,
  val recipientIds: List<String>,
  val recipientLabel: String,
  val countPerTap: Int,
  val comboCount: Int = 1,
  val lastWinMultiplier: Int = 0,
  val lastWinCoins: Long = 0L,
  val lastTapAtMs: Long = System.currentTimeMillis()
)

private const val COMBO_WINDOW_MS = 4500L

/**
 * Floating circular orange Combo button matching Pic 1 (draining white circular progress arc,
 * warm translucent outer rim, bold italic "x1 / Combo" text). Rapid taps resend immediately
 * and reset the countdown arc every tap.
 */
@Composable
fun LuckyGiftComboButton(
  session: LuckyComboSession?,
  isSending: Boolean,
  currentCoinBalance: Long = 0L,
  onComboTap: () -> Unit,
  onExpired: () -> Unit,
  modifier: Modifier = Modifier
) {
  if (session == null) return

  var progress by remember(session.lastTapAtMs) { mutableFloatStateOf(1f) }
  val tapScale = remember { Animatable(1f) }

  LaunchedEffect(session.lastTapAtMs) {
    launch {
      tapScale.snapTo(1.22f)
      tapScale.animateTo(1f, animationSpec = tween(180, easing = FastOutSlowInEasing))
    }
    val start = session.lastTapAtMs
    while (true) {
      val elapsed = System.currentTimeMillis() - start
      val left = (1f - elapsed.toFloat() / COMBO_WINDOW_MS.toFloat()).coerceIn(0f, 1f)
      progress = left
      if (left <= 0f) {
        onExpired()
        break
      }
      delay(33L)
    }
  }

  val interactionSource = remember { MutableInteractionSource() }

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier = modifier
  ) {
    // Live user coin balance pill directly above Combo button
    Surface(
      shape = RoundedCornerShape(999.dp),
      color = Color(0xDD1A102B),
      border = BorderStroke(1.dp, Color(0xFFFFD54F).copy(alpha = 0.85f)),
      shadowElevation = 6.dp,
      modifier = Modifier.testTag("lucky_combo_coin_balance")
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
      ) {
        Icon(
          imageVector = Icons.Default.MonetizationOn,
          contentDescription = "Coins",
          tint = Color(0xFFFFD54F),
          modifier = Modifier.size(13.dp)
        )
        Text(
          text = String.format("%,d", currentCoinBalance),
          color = Color(0xFFFFF59D),
          fontSize = 11.sp,
          fontWeight = FontWeight.ExtraBold,
          maxLines = 1
        )
      }
    }

    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(96.dp)
        .graphicsLayer {
          scaleX = tapScale.value
          scaleY = tapScale.value
        }
        .clip(CircleShape)
        .clickable(
          interactionSource = interactionSource,
          indication = null,
          onClick = onComboTap
        )
        .testTag("lucky_gift_combo_button")
    ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val outerRadius = size.minDimension / 2f
      // Outer warm peach translucent rim (matching Pic 1)
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(Color(0xFFE69148), Color(0xBB9E5422), Color(0x55703410)),
          center = center,
          radius = outerRadius
        ),
        radius = outerRadius
      )
      // Inner orange-red-to-peach circle
      val innerRadius = outerRadius * 0.87f
      drawCircle(
        brush = Brush.verticalGradient(
          colors = listOf(
            Color(0xFFFF4B1F),
            Color(0xFFFF6E24),
            Color(0xFFFFA95E)
          ),
          startY = center.y - innerRadius,
          endY = center.y + innerRadius
        ),
        radius = innerRadius
      )
      // Subtle top gloss highlight
      drawCircle(
        brush = Brush.verticalGradient(
          colors = listOf(Color(0x44FFFFFF), Color.Transparent),
          startY = center.y - innerRadius,
          endY = center.y
        ),
        radius = innerRadius * 0.94f
      )
      // Draining white circular countdown arc
      val strokePx = 4.2.dp.toPx()
      val arcInset = outerRadius - innerRadius - strokePx * 0.25f
      val arcDiameter = size.minDimension - arcInset * 2f
      drawArc(
        color = Color.White,
        startAngle = -90f,
        sweepAngle = -(360f * progress),
        useCenter = false,
        topLeft = Offset(arcInset, arcInset),
        size = Size(arcDiameter, arcDiameter),
        style = Stroke(width = strokePx, cap = StrokeCap.Round)
      )
    }

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center
    ) {
      Text(
        text = "x${session.comboCount}",
        color = Color.White,
        fontSize = if (session.comboCount >= 100) 20.sp else 22.sp,
        fontWeight = FontWeight.Black,
        fontStyle = FontStyle.Italic,
        lineHeight = 22.sp,
        style = TextStyle(
          shadow = Shadow(
            color = Color(0x997A1B00),
            offset = Offset(0f, 3f),
            blurRadius = 6f
          )
        )
      )
      Text(
        text = "Combo",
        color = Color.White,
        fontSize = 16.sp,
        fontWeight = FontWeight.ExtraBold,
        fontStyle = FontStyle.Italic,
        lineHeight = 18.sp,
        style = TextStyle(
          shadow = Shadow(
            color = Color(0x997A1B00),
            offset = Offset(0f, 3f),
            blurRadius = 6f
          )
        )
      )
    }
    if (isSending) {
      Box(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .padding(bottom = 10.dp)
          .size(6.dp)
          .clip(CircleShape)
          .background(Color(0xFFFFF3B0))
      )
    }
    }
  }
}

/**
 * Video 2-inspired live Lucky Gift Room FX Layer (completely non-blocking):
 * 1) Top glowing gold marquee win ticker banner
 * 2) Golden fan / fountain spray of rising gift icons
 * 3) Center crystal win orb (x5/x10 blue orb, x50+/x250+ crimson-gold winged crest with flying coins)
 * 4) Floating pink-magenta-to-gold combo ribbon showing sender DP, "All mics X people", xCombo, +Win
 */
@Composable
fun LuckyGiftLiveFxOverlay(
  event: RoomGiftAnimationEvent?,
  comboSession: LuckyComboSession?,
  modifier: Modifier = Modifier
) {
  var visibleEvent by remember { mutableStateOf<RoomGiftAnimationEvent?>(null) }
  var sprayTrigger by remember { mutableIntStateOf(0) }

  LaunchedEffect(event?.eventId) {
    if (event != null && event.isLucky) {
      visibleEvent = event
      sprayTrigger++
      val stayMs = 1_000L
      val thisId = event.eventId
      delay(stayMs)
      if (visibleEvent?.eventId == thisId) {
        visibleEvent = null
      }
    }
  }

  val active = visibleEvent
  val infinite = rememberInfiniteTransition(label = "lucky_live_fx")
  val coinBurst by infinite.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing)),
    label = "coin_burst"
  )
  val orbPulse by infinite.animateFloat(
    initialValue = 0.94f,
    targetValue = 1.07f,
    animationSpec = infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "orb_pulse"
  )

  Box(modifier = modifier.fillMaxSize()) {
    // 1) Rising Golden Gift Fan Spray (inspired by Video 2)
    if (active != null) {
      LuckyGiftFanSpray(
        triggerKey = active.eventId,
        iconUrl = active.iconUrl,
        iconEmoji = active.iconEmoji.ifBlank { "🎁" },
        isMegaWin = active.luckyWinMultiplier >= 50,
        modifier = Modifier.fillMaxSize()
      )
    }

    // 2) Top Glowing Win Marquee Banner
    AnimatedVisibility(
      visible = active != null && active.luckyWinMultiplier > 0,
      enter = fadeIn(tween(180)) + slideInHorizontally { -it / 2 },
      exit = fadeOut(tween(260)) + slideOutHorizontally { it / 2 },
      modifier = Modifier
        .align(Alignment.TopCenter)
        .statusBarsPadding()
        .padding(top = 58.dp, start = 14.dp, end = 14.dp)
    ) {
      active?.let { ev ->
        val isBig = ev.luckyWinMultiplier >= 50
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = Color.Transparent,
          border = BorderStroke(
            width = 1.6.dp,
            brush = Brush.horizontalGradient(
              if (isBig) listOf(Color(0xFFFFD54F), Color(0xFFFF5252), Color(0xFFFFF59D))
              else listOf(Color(0xFFFFD54F), Color(0xFF93C5FD), Color(0xFFFFE082))
            )
          ),
          shadowElevation = 10.dp,
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(999.dp))
            .background(
              Brush.horizontalGradient(
                if (isBig) listOf(Color(0xE64D0B28), Color(0xE69A1B1B), Color(0xE64A1D00))
                else listOf(Color(0xE62E104E), Color(0xE61E3A8A), Color(0xE63D1260))
              )
            )
            .testTag("lucky_gift_top_win_banner")
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
          ) {
            UserAvatar(photoUrl = ev.senderAvatar, size = 34.dp)
            Column(modifier = Modifier.weight(1f)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
              ) {
                Text(
                  text = ev.senderName,
                  color = Color.White,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.ExtraBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                if (ev.senderVipLevel > 0) {
                  VipBadgePill(vipLevel = ev.senderVipLevel, compact = true)
                }
              }
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
              ) {
                Text("Win", color = Color(0xFFE5E7EB), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Icon(Icons.Default.MonetizationOn, contentDescription = null, tint = Color(0xFFFFD54F), modifier = Modifier.size(13.dp))
                Text(
                  text = "${String.format("%,d", ev.luckyWinCoins)} by sending ${ev.giftName}",
                  color = Color(0xFFFFE082),
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
            }
            Text(
              text = "×${ev.luckyWinMultiplier}",
              color = Color(0xFFFFF59D),
              fontSize = if (ev.luckyWinMultiplier >= 100) 22.sp else 24.sp,
              fontWeight = FontWeight.Black,
              fontStyle = FontStyle.Italic,
              style = TextStyle(
                shadow = Shadow(color = Color(0xFFE65100), offset = Offset(0f, 2f), blurRadius = 8f)
              )
            )
          }
        }
      }
    }

    // 3) Center Multiplier Orb (Blue Crystal for x2–x49, Crimson-Gold Winged Trophy Crest for x50+)
    AnimatedVisibility(
      visible = active != null && active.luckyWinMultiplier > 0,
      enter = scaleIn(tween(220, easing = FastOutSlowInEasing), initialScale = 0.35f) + fadeIn(tween(180)),
      exit = scaleOut(tween(220), targetScale = 1.25f) + fadeOut(tween(220)),
      modifier = Modifier
        .align(Alignment.Center)
        .padding(bottom = 84.dp)
    ) {
      active?.let { ev ->
        LuckyWinMultiplierOrb(
          multiplier = ev.luckyWinMultiplier,
          winCoins = ev.luckyWinCoins,
          orbPulse = orbPulse,
          coinBurst = coinBurst
        )
      }
    }

    // 4) Floating Pink/Magenta-to-Gold Combo Ribbon (lower-middle above chat)
    val ribbonData = active ?: comboSession?.let { s ->
      RoomGiftAnimationEvent(
        eventId = "combo_${s.lastTapAtMs}",
        roomId = "",
        senderId = "",
        senderName = "You",
        receiverName = s.recipientLabel,
        giftId = s.gift.id,
        giftName = s.gift.name,
        iconEmoji = s.gift.iconEmoji,
        iconUrl = s.gift.iconUrl,
        count = s.countPerTap,
        totalCoins = s.gift.coinPrice * s.countPerTap,
        animationType = "",
        durationSec = 2,
        isLucky = true,
        recipientCount = s.recipientIds.size.coerceAtLeast(1),
        luckyWinMultiplier = s.lastWinMultiplier,
        luckyWinCoins = s.lastWinCoins,
        comboCount = s.comboCount
      )
    }
    AnimatedVisibility(
      visible = ribbonData != null && (active != null || comboSession != null),
      enter = fadeIn(tween(140)) + slideInHorizontally { -it / 3 },
      exit = fadeOut(tween(250)),
      modifier = Modifier
        .align(Alignment.CenterStart)
        .padding(top = 132.dp, start = 10.dp, end = 64.dp)
    ) {
      ribbonData?.let { rd ->
        val showComboNum = comboSession?.comboCount?.coerceAtLeast(rd.comboCount) ?: rd.comboCount
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = Color.Transparent,
          border = BorderStroke(
            width = 1.6.dp,
            brush = Brush.horizontalGradient(
              listOf(Color(0xFFFFD54F), Color(0xFFFF66B2), Color(0xFFFFE082))
            )
          ),
          shadowElevation = 8.dp,
          modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(
              Brush.horizontalGradient(
                listOf(Color(0xE67E0066), Color(0xE6EC008C), Color(0xE6FF8F00))
              )
            )
            .testTag("lucky_gift_combo_ribbon")
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 5.dp, end = 14.dp, top = 4.dp, bottom = 4.dp)
          ) {
            UserAvatar(photoUrl = rd.senderAvatar, size = 34.dp)
            Column(modifier = Modifier.widthIn(max = 128.dp)) {
              Text(
                text = rd.senderName,
                color = Color.White,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              Text(
                text = if (rd.recipientCount > 1) "All mics ${rd.recipientCount} people" else "To ${rd.receiverName}",
                color = Color(0xFFFFE4F0),
                fontSize = 9.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
            Text(
              text = "×$showComboNum",
              color = Color.White,
              fontSize = 20.sp,
              fontWeight = FontWeight.Black,
              fontStyle = FontStyle.Italic,
              style = TextStyle(
                shadow = Shadow(color = Color(0xFF880E4F), offset = Offset(0f, 2f), blurRadius = 6f)
              )
            )
            if (rd.luckyWinCoins > 0L) {
              Text(
                text = "+${rd.luckyWinCoins}",
                color = Color(0xFFFFF59D),
                fontSize = 17.sp,
                fontWeight = FontWeight.Black,
                fontStyle = FontStyle.Italic,
                style = TextStyle(
                  shadow = Shadow(color = Color(0xFFBF360C), offset = Offset(0f, 2f), blurRadius = 6f)
                )
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun LuckyWinMultiplierOrb(
  multiplier: Int,
  winCoins: Long,
  orbPulse: Float,
  coinBurst: Float
) {
  val isMega = multiplier >= 50
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .size(if (isMega) 220.dp else 188.dp)
      .scale(orbPulse)
      .testTag(if (isMega) "lucky_win_orb_mega" else "lucky_win_orb_standard")
  ) {
    // Radiance, wings & bursting gold coins
    Canvas(modifier = Modifier.fillMaxSize()) {
      val cx = size.width / 2f
      val cy = size.height / 2f
      val r = size.minDimension * 0.34f

      // Radial halo glow
      drawCircle(
        brush = Brush.radialGradient(
          colors = if (isMega) {
            listOf(Color(0xAAFFD54F), Color(0x66FF1744), Color.Transparent)
          } else {
            listOf(Color(0xAA38BDF8), Color(0x552563EB), Color.Transparent)
          },
          center = Offset(cx, cy),
          radius = size.minDimension * 0.50f
        ),
        radius = size.minDimension * 0.50f,
        center = Offset(cx, cy)
      )

      // Flying golden coins radiating outward on mega win
      val coinCount = if (isMega) 14 else 6
      for (i in 0 until coinCount) {
        val angle = (i * (2.0 * PI / coinCount)) + (coinBurst * 0.45)
        val dist = r * (1.05f + ((coinBurst + i * 0.17f) % 1f) * 0.65f)
        val px = cx + (cos(angle) * dist).toFloat()
        val py = cy + (sin(angle) * dist).toFloat()
        val alpha = (1f - ((coinBurst + i * 0.17f) % 1f) * 0.8f).coerceIn(0f, 1f)
        drawCircle(
          color = Color(0xFFFFD54F).copy(alpha = alpha),
          radius = if (isMega) 9f else 5.5f,
          center = Offset(px, py)
        )
        drawCircle(
          color = Color(0xFFFFF59D).copy(alpha = alpha),
          radius = if (isMega) 5f else 2.5f,
          center = Offset(px - 2f, py - 2f)
        )
      }

      // Stylized left & right golden wing feathers
      val wingColor = if (isMega) Color(0xFFFFD54F) else Color(0xFFFDE68A)
      listOf(-1f, 1f).forEach { dir ->
        val wing = Path().apply {
          moveTo(cx + dir * (r * 0.82f), cy + 4f)
          cubicTo(
            cx + dir * (r * 1.48f), cy - r * 0.65f,
            cx + dir * (r * 1.60f), cy + r * 0.12f,
            cx + dir * (r * 1.15f), cy + r * 0.48f
          )
          cubicTo(
            cx + dir * (r * 1.38f), cy + r * 0.35f,
            cx + dir * (r * 1.05f), cy + r * 0.62f,
            cx + dir * (r * 0.72f), cy + r * 0.36f
          )
          close()
        }
        drawPath(
          path = wing,
          brush = Brush.verticalGradient(listOf(Color(0xFFFFF59D), wingColor, Color(0xFFB45309)))
        )
      }

      // Center sphere (Crimson-Red/Gold for mega x50+, Sapphire Blue/Gold for x2–x49)
      drawCircle(
        brush = Brush.radialGradient(
          colors = if (isMega) {
            listOf(Color(0xFFFF8A80), Color(0xFFD50000), Color(0xFF7F0000))
          } else {
            listOf(Color(0xFF7DD3FC), Color(0xFF0284C7), Color(0xFF0C4A6E))
          },
          center = Offset(cx - r * 0.25f, cy - r * 0.25f),
          radius = r * 1.25f
        ),
        radius = r,
        center = Offset(cx, cy)
      )
      // Golden sphere bezel ring
      drawCircle(
        brush = Brush.linearGradient(
          listOf(Color(0xFFFFF59D), Color(0xFFFFB300), Color(0xFFB45309), Color(0xFFFFE082))
        ),
        radius = r,
        center = Offset(cx, cy),
        style = Stroke(width = if (isMega) 6.dp.toPx() else 4.5.dp.toPx())
      )
      // Glossy top crescent highlight
      drawCircle(
        brush = Brush.verticalGradient(
          listOf(Color(0x66FFFFFF), Color.Transparent),
          startY = cy - r * 0.85f,
          endY = cy
        ),
        radius = r * 0.72f,
        center = Offset(cx, cy - r * 0.14f)
      )
    }

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center
    ) {
      if (isMega) {
        Text("👑", fontSize = 18.sp)
      }
      Text(
        text = "×$multiplier",
        color = Color(0xFFFFF59D),
        fontSize = if (isMega) 34.sp else 32.sp,
        fontWeight = FontWeight.Black,
        style = TextStyle(
          shadow = Shadow(
            color = if (isMega) Color(0xFF4A0000) else Color(0xFF002147),
            offset = Offset(0f, 3f),
            blurRadius = 8f
          )
        )
      )
      Spacer(modifier = Modifier.height(6.dp))
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.Transparent,
        border = BorderStroke(1.2.dp, Color(0xFFFFE082)),
        modifier = Modifier
          .clip(RoundedCornerShape(999.dp))
          .background(
            Brush.horizontalGradient(
              if (isMega) listOf(Color(0xFFB91C1C), Color(0xFFF59E0B), Color(0xFFB91C1C))
              else listOf(Color(0xFF1D4ED8), Color(0xFF0EA5E9), Color(0xFF1D4ED8))
            )
          )
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(3.dp),
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
        ) {
          Icon(Icons.Default.MonetizationOn, contentDescription = null, tint = Color(0xFFFFD54F), modifier = Modifier.size(14.dp))
          Text(
            text = String.format("%,d", winCoins),
            color = Color.White,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Black
          )
        }
      }
    }
  }
}

@Composable
private fun LuckyGiftFanSpray(
  triggerKey: String,
  iconUrl: String,
  iconEmoji: String,
  isMegaWin: Boolean,
  modifier: Modifier = Modifier
) {
  val anim = remember(triggerKey) { Animatable(0f) }
  LaunchedEffect(triggerKey) {
    anim.snapTo(0f)
    anim.animateTo(1f, tween(if (isMegaWin) 780 else 620, easing = FastOutSlowInEasing))
  }

  val p = anim.value
  val fade = when {
    p < 0.15f -> p / 0.15f
    p > 0.72f -> ((1f - p) / 0.28f).coerceIn(0f, 1f)
    else -> 1f
  }
  if (fade <= 0.01f) return

  BoxWithFanParticles(
    progress = p,
    fade = fade,
    iconUrl = iconUrl,
    iconEmoji = iconEmoji,
    isMegaWin = isMegaWin,
    modifier = modifier
  )
}

@Composable
private fun BoxWithFanParticles(
  progress: Float,
  fade: Float,
  iconUrl: String,
  iconEmoji: String,
  isMegaWin: Boolean,
  modifier: Modifier = Modifier
) {
  // Golden fountain beams behind icons
  Box(modifier = modifier) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val originX = size.width / 2f
      val originY = size.height * 0.68f
      for (i in -3..3) {
        val targetX = originX + i * (size.width * 0.135f) * (0.4f + progress * 0.75f)
        val targetY = size.height * (0.58f - progress * 0.42f)
        drawLine(
          brush = Brush.verticalGradient(
            listOf(Color(0x66FFF59D).copy(alpha = fade * 0.6f), Color.Transparent)
          ),
          start = Offset(originX, originY),
          end = Offset(targetX, targetY),
          strokeWidth = 8f,
          cap = StrokeCap.Round
        )
      }
    }
    // 9 shimmering gift icons fanning upward like Video 2's golden gift spray
    val fanOffsets = remember {
      listOf(
        -0.36f to 0.12f, -0.24f to 0.05f, -0.12f to 0.00f,
        0.0f to -0.02f,
        0.12f to 0.00f, 0.24f to 0.05f, 0.36f to 0.12f,
        -0.18f to 0.18f, 0.18f to 0.18f
      )
    }
    androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val wPx = constraints.maxWidth.toFloat()
      val hPx = constraints.maxHeight.toFloat()
      fanOffsets.forEachIndexed { idx, (fx, fy) ->
        val stagger = ((idx % 3) * 0.07f)
        val localP = ((progress - stagger) / (1f - stagger)).coerceIn(0f, 1f)
        val x = wPx * (0.5f + fx * localP) - 42f
        val y = hPx * (0.64f - (0.40f - fy) * localP) - 42f
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
            .size(if (isMegaWin) 46.dp else 40.dp)
            .alpha(fade * (1f - localP * 0.25f))
            .scale(0.6f + localP * 0.55f)
        ) {
          if (iconUrl.isNotBlank()) {
            AnimatedCosmeticImage(
              mediaUrl = iconUrl,
              contentDescription = null,
              contentScale = ContentScale.Fit,
              modifier = Modifier.fillMaxSize()
            )
          } else {
            Text(text = iconEmoji, fontSize = 26.sp)
          }
        }
      }
    }
  }
}
