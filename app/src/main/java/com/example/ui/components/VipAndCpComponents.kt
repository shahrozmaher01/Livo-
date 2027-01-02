package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CpCatalog
import com.example.data.model.CpLevelUpEvent
import com.example.data.model.VipCatalog
import com.example.ui.theme.*
import kotlinx.coroutines.delay

fun vipNameColor(vipLevel: Int, fallback: Color = TextPrimary): Color {
  if (vipLevel !in 1..7) return fallback
  return Color(VipCatalog.styleFor(vipLevel).nameColorHex)
}

@Composable
fun VipBadgePill(
  vipLevel: Int,
  modifier: Modifier = Modifier,
  compact: Boolean = false
) {
  if (vipLevel !in 1..7) return
  val tierMedia = com.example.ui.screens.vip.vipTierMediaFor(vipLevel)
  androidx.compose.foundation.Image(
    painter = androidx.compose.ui.res.painterResource(id = tierMedia.tagRes),
    contentDescription = "VIP $vipLevel Tag",
    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
    modifier = modifier
      .height(if (compact) 18.dp else 23.dp)
      .wrapContentWidth()
  )
}

@Composable
fun VipBadgeEmblem(
  vipLevel: Int,
  size: Dp = 20.dp,
  modifier: Modifier = Modifier
) {
  if (vipLevel !in 1..7) return
  val tierMedia = com.example.ui.screens.vip.vipTierMediaFor(vipLevel)
  androidx.compose.foundation.Image(
    painter = androidx.compose.ui.res.painterResource(id = tierMedia.badgeRes),
    contentDescription = "VIP $vipLevel Badge",
    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
    modifier = modifier.size(size)
  )
}

@Composable
fun CpLevelBadge(
  cpLevel: Int,
  modifier: Modifier = Modifier,
  compact: Boolean = false
) {
  val safeLevel = cpLevel.coerceIn(1, 10)
  val style = CpCatalog.styleFor(safeLevel)
  val isLv10 = safeLevel >= 10
  val shimmerAlpha = if (isLv10) {
    val transition = rememberInfiniteTransition(label = "cp_lv10_shimmer")
    val alpha by transition.animateFloat(
      initialValue = 0.65f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
      label = "lv10_alpha"
    )
    alpha
  } else {
    1f
  }

  val pillColors = if (isLv10) {
    listOf(Color(0xFF7F1D1D), Color(0xFFF59E0B), Color(0xFFEC4899))
  } else {
    listOf(Color(style.primaryHex), Color(style.secondaryHex))
  }
  val borderColor = if (isLv10) Color(0xFFFDE047).copy(alpha = shimmerAlpha) else Color.White.copy(alpha = 0.4f)

  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .background(Brush.horizontalGradient(pillColors))
      .border(if (isLv10) 1.1.dp else 0.7.dp, borderColor, RoundedCornerShape(10.dp))
      .padding(horizontal = if (compact) 5.dp else 7.dp, vertical = if (compact) 1.5.dp else 2.5.dp)
  ) {
    CpCrestEmblem(
      cpLevel = safeLevel,
      shimmerAlpha = shimmerAlpha,
      modifier = Modifier.size(if (compact) 11.dp else 14.dp)
    )
    Spacer(modifier = Modifier.width(if (compact) 3.dp else 4.dp))
    Text(
      text = if (isLv10) "CP.10" else "CP.$safeLevel",
      color = if (isLv10) Color(0xFFFEF08A) else Color.White,
      fontSize = if (compact) 8.5.sp else 10.sp,
      fontWeight = FontWeight.ExtraBold
    )
  }
}

@Composable
private fun CpCrestEmblem(
  cpLevel: Int,
  shimmerAlpha: Float,
  modifier: Modifier = Modifier
) {
  val style = CpCatalog.styleFor(cpLevel)
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val cy = h / 2f
    when {
      cpLevel >= 10 -> {
        // Level 10 Supreme Monarch Crown Crest
        val crown = Path().apply {
          moveTo(w * 0.1f, h * 0.82f)
          lineTo(w * 0.1f, h * 0.35f)
          lineTo(w * 0.32f, h * 0.56f)
          lineTo(w * 0.5f, h * 0.14f)
          lineTo(w * 0.68f, h * 0.56f)
          lineTo(w * 0.9f, h * 0.35f)
          lineTo(w * 0.9f, h * 0.82f)
          close()
        }
        drawPath(crown, color = Color(0xFFFDE047).copy(alpha = shimmerAlpha))
        drawPath(crown, color = Color(0xFF9F1239), style = Stroke(width = w * 0.08f))
        drawCircle(color = Color(0xFFEC4899), radius = w * 0.11f, center = Offset(cx, h * 0.63f))
      }
      cpLevel >= 7 -> {
        // Winged / Royal Hexagon Crest (Lv.7-9)
        val hex = Path().apply {
          moveTo(cx, h * 0.08f)
          lineTo(w * 0.92f, h * 0.3f)
          lineTo(w * 0.82f, h * 0.78f)
          lineTo(cx, h * 0.95f)
          lineTo(w * 0.18f, h * 0.78f)
          lineTo(w * 0.08f, h * 0.3f)
          close()
        }
        drawPath(hex, color = Color.White.copy(alpha = 0.9f))
        drawCircle(color = Color(style.secondaryHex), radius = w * 0.18f, center = Offset(cx, cy))
      }
      cpLevel >= 4 -> {
        // Faceted Shield Gem Crest (Lv.4-6)
        val shield = Path().apply {
          moveTo(w * 0.15f, h * 0.18f)
          lineTo(w * 0.85f, h * 0.18f)
          lineTo(w * 0.85f, h * 0.55f)
          lineTo(cx, h * 0.92f)
          lineTo(w * 0.15f, h * 0.55f)
          close()
        }
        drawPath(shield, color = Color.White.copy(alpha = 0.9f))
        drawCircle(color = Color(style.primaryHex), radius = w * 0.16f, center = Offset(cx, h * 0.45f))
      }
      else -> {
        // 4-point Charm Diamond Spark (Lv.1-3)
        val star = Path().apply {
          moveTo(cx, h * 0.08f)
          lineTo(w * 0.64f, cy)
          lineTo(cx, h * 0.92f)
          lineTo(w * 0.36f, cy)
          close()
          moveTo(w * 0.08f, cy)
          lineTo(cx, h * 0.36f)
          lineTo(w * 0.92f, cy)
          lineTo(cx, h * 0.64f)
          close()
        }
        drawPath(star, color = Color.White.copy(alpha = 0.92f))
      }
    }
  }
}

@Composable
fun VipFrameAvatar(
  avatarUrl: String,
  vipLevel: Int,
  fallbackFrameId: String? = null,
  size: Dp = 56.dp,
  isSpeaking: Boolean = false,
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null
) {
  val resolvedFrame = if (vipLevel in 1..7) "vip_frame_$vipLevel" else fallbackFrameId
  Box(contentAlignment = Alignment.Center, modifier = modifier) {
    AvatarWithFrame(
      avatarUrl = avatarUrl,
      frameId = resolvedFrame,
      size = size,
      isSpeaking = isSpeaking,
      onClick = onClick
    )
    if (vipLevel in 5..7) {
      val style = VipCatalog.styleFor(vipLevel)
      Surface(
        shape = CircleShape,
        color = Color(style.secondaryHex),
        border = BorderStroke(1.dp, Color(style.glowHex)),
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .offset(y = 4.dp)
      ) {
        Text(
          text = style.badgeEmoji,
          fontSize = if (size >= 64.dp) 11.sp else 9.sp,
          modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
        )
      }
    }
  }
}

@Composable
fun VipEntryBannerOverlay(
  nickname: String,
  vipLevel: Int,
  avatarUrl: String = "",
  visible: Boolean,
  onFinished: () -> Unit,
  modifier: Modifier = Modifier
) {
  if (vipLevel !in 1..7) return
  val style = VipCatalog.styleFor(vipLevel)

  LaunchedEffect(visible, nickname, vipLevel) {
    if (visible) {
      delay(3600L)
      onFinished()
    }
  }

  var dragOffsetX by remember(visible, nickname, vipLevel) { mutableFloatStateOf(0f) }

  AnimatedVisibility(
    visible = visible,
    enter = slideInHorizontally(initialOffsetX = { -it }) + fadeIn(),
    exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
    modifier = modifier
      .offset { IntOffset(dragOffsetX.roundToInt(), 0) }
      .pointerInput(visible, nickname, vipLevel) {
        detectHorizontalDragGestures(
          onHorizontalDrag = { _, dragAmount ->
            dragOffsetX += dragAmount
            if (abs(dragOffsetX) > 140f) {
              onFinished()
            }
          },
          onDragEnd = {
            if (abs(dragOffsetX) > 90f) {
              onFinished()
            } else {
              dragOffsetX = 0f
            }
          },
          onDragCancel = { dragOffsetX = 0f }
        )
      }
  ) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      border = BorderStroke(1.5.dp, Color(style.glowHex)),
      shadowElevation = 8.dp,
      color = Color.Transparent,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .background(
            Brush.horizontalGradient(
              listOf(
                Color(style.secondaryHex).copy(alpha = 0.95f),
                Color(style.primaryHex).copy(alpha = 0.92f),
                Color(0xFF0F172A).copy(alpha = 0.95f)
              )
            )
          )
          .padding(horizontal = 12.dp, vertical = 8.dp)
      ) {
        if (avatarUrl.isNotBlank()) {
          LivoMediaImage(
            model = avatarUrl,
            contentDescription = "VIP Entry Avatar",
            contentScale = ContentScale.Crop,
            modifier = Modifier
              .size(34.dp)
              .clip(CircleShape)
              .border(1.5.dp, Color(style.glowHex), CircleShape)
          )
        } else {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(34.dp)
              .clip(CircleShape)
              .background(Color(style.primaryHex).copy(alpha = 0.6f))
              .border(1.5.dp, Color(style.glowHex), CircleShape)
          ) {
            Icon(
              imageVector = Icons.Default.Person,
              contentDescription = "VIP Entry Avatar",
              tint = Color.White,
              modifier = Modifier.size(20.dp)
            )
          }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            VipBadgePill(vipLevel = vipLevel, compact = true)
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = nickname,
              color = Color(style.nameColorHex),
              fontWeight = FontWeight.ExtraBold,
              fontSize = 13.sp
            )
          }
          Text(
            text = "${style.entranceTitle} • Joined the voice room",
            color = Color.White.copy(alpha = 0.92f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
          )
        }
        Text(
          text = style.badgeEmoji,
          fontSize = 20.sp
        )
      }
    }
  }
}

@Composable
fun CpLevelUpOverlay(
  event: CpLevelUpEvent?,
  onDismiss: () -> Unit
) {
  if (event == null) return
  val style = CpCatalog.styleFor(event.newLevel)

  LaunchedEffect(event) {
    delay(if (event.isLevel10) 5000L else 3600L)
    onDismiss()
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = DarkSurfaceElevated,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(style.badgeEmoji, fontSize = 24.sp)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = if (event.isLevel10) "CP Level 10 Monarch!" else "CP Level Up!",
          color = if (event.isLevel10) LivoGold else TextPrimary,
          fontWeight = FontWeight.ExtraBold
        )
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "${event.userName} advanced from CP Lv.${event.oldLevel} to CP Lv.${event.newLevel} (${style.title})!",
          color = TextPrimary,
          fontWeight = FontWeight.SemiBold,
          fontSize = 13.sp
        )
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = Color(style.primaryHex).copy(alpha = 0.2f),
          border = BorderStroke(1.dp, Color(style.primaryHex))
        ) {
          Column(modifier = Modifier.padding(10.dp)) {
            Text(
              text = "Total Charm Power: ${String.format("%,d", event.totalCp)} CP",
              color = Color.White,
              fontWeight = FontWeight.Bold,
              fontSize = 12.sp
            )
            Text(
              text = style.perksSummary,
              color = TextSecondary,
              fontSize = 11.sp
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        colors = ButtonDefaults.buttonColors(containerColor = Color(style.primaryHex))
      ) {
        Text("Awesome", color = Color.White, fontWeight = FontWeight.Bold)
      }
    }
  )
}
