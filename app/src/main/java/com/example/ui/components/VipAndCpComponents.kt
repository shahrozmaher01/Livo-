package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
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
  val style = VipCatalog.styleFor(vipLevel)
  val brush = Brush.horizontalGradient(
    listOf(Color(style.primaryHex), Color(style.secondaryHex))
  )

  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .background(brush)
      .border(0.8.dp, Color(style.glowHex).copy(alpha = 0.8f), RoundedCornerShape(10.dp))
      .padding(horizontal = if (compact) 5.dp else 7.dp, vertical = if (compact) 1.5.dp else 2.dp)
  ) {
    Text(
      text = "${style.badgeEmoji} ${style.tag}",
      color = Color.White,
      fontSize = if (compact) 9.sp else 10.sp,
      fontWeight = FontWeight.ExtraBold
    )
  }
}

@Composable
fun CpLevelBadge(
  cpLevel: Int,
  modifier: Modifier = Modifier,
  compact: Boolean = false
) {
  val style = CpCatalog.styleFor(cpLevel)
  val brush = Brush.horizontalGradient(
    listOf(Color(style.primaryHex), Color(style.secondaryHex))
  )
  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .background(brush)
      .border(0.6.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
      .padding(horizontal = if (compact) 5.dp else 7.dp, vertical = if (compact) 1.5.dp else 2.dp)
  ) {
    Text(
      text = "${style.badgeEmoji} CP.${style.level}",
      color = Color.White,
      fontSize = if (compact) 9.sp else 10.sp,
      fontWeight = FontWeight.Bold
    )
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

  AnimatedVisibility(
    visible = visible,
    enter = slideInHorizontally(initialOffsetX = { -it }) + fadeIn(),
    exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
    modifier = modifier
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
        AsyncImage(
          model = avatarUrl.ifBlank { "https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=200" },
          contentDescription = "VIP Entry Avatar",
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .border(1.5.dp, Color(style.glowHex), CircleShape)
        )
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
