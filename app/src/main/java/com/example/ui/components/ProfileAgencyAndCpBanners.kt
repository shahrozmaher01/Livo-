package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AgencyEntity
import kotlin.math.roundToInt

/**
 * Computes an agency's visual tier level (1–10) from its monthly diamonds and member count.
 * Higher levels dynamically shift the entire agency card's neon border, ribbon, and crest palette.
 */
fun computeAgencyLevel(agency: AgencyEntity): Int {
  val d = agency.totalMonthlyDiamonds
  val m = agency.totalMembers
  return when {
    d >= 50_000_000L || m >= 200 -> 10
    d >= 25_000_000L || m >= 120 -> 9
    d >= 12_000_000L || m >= 80 -> 8
    d >= 6_000_000L || m >= 50 -> 7
    d >= 3_000_000L || m >= 35 -> 6
    d >= 1_500_000L || m >= 25 -> 5
    d >= 700_000L || m >= 15 -> 4
    d >= 250_000L || m >= 10 -> 3
    d >= 50_000L || m >= 5 -> 2
    else -> 1
  }
}

private data class AgencyBannerPalette(
  val bgStart: Color,
  val bgMid: Color,
  val bgEnd: Color,
  val borderPrimary: Color,
  val borderGlow: Color,
  val ribbonColor: Color,
  val pillBg: Color,
  val pillBorder: Color,
  val crestPrimary: Color,
  val crestSecondary: Color,
  val crownGold: Color,
  val levelText: Color
)

private fun agencyPaletteForLevel(level: Int): AgencyBannerPalette = when {
  level >= 9 -> AgencyBannerPalette(
    bgStart = Color(0xFF1F0711),
    bgMid = Color(0xFF14050C),
    bgEnd = Color(0xFF310A1E),
    borderPrimary = Color(0xFFF43F5E),
    borderGlow = Color(0xFFFDE047),
    ribbonColor = Color(0xFFBE123C),
    pillBg = Color(0xCC2A0A17),
    pillBorder = Color(0xAAFB7185),
    crestPrimary = Color(0xFFFFE58F),
    crestSecondary = Color(0xFFFB7185),
    crownGold = Color(0xFFFACC15),
    levelText = Color(0xFFFEF08A)
  )
  level >= 7 -> AgencyBannerPalette(
    bgStart = Color(0xFF1C1304),
    bgMid = Color(0xFF120C03),
    bgEnd = Color(0xFF2E1E06),
    borderPrimary = Color(0xFFF59E0B),
    borderGlow = Color(0xFFFEF08A),
    ribbonColor = Color(0xFFD97706),
    pillBg = Color(0xCC271A06),
    pillBorder = Color(0xAAFBBF24),
    crestPrimary = Color(0xFFFEF08A),
    crestSecondary = Color(0xFFF59E0B),
    crownGold = Color(0xFFFDE047),
    levelText = Color(0xFFFEF9C3)
  )
  level >= 5 -> AgencyBannerPalette(
    bgStart = Color(0xFF041C16),
    bgMid = Color(0xFF04120E),
    bgEnd = Color(0xFF082E23),
    borderPrimary = Color(0xFF10B981),
    borderGlow = Color(0xFF6EE7B7),
    ribbonColor = Color(0xFF059669),
    pillBg = Color(0xCC06281F),
    pillBorder = Color(0xAA34D399),
    crestPrimary = Color(0xFFA7F3D0),
    crestSecondary = Color(0xFF10B981),
    crownGold = Color(0xFFFACC15),
    levelText = Color(0xFFD1FAE5)
  )
  level >= 3 -> AgencyBannerPalette(
    bgStart = Color(0xFF061529),
    bgMid = Color(0xFF040D1B),
    bgEnd = Color(0xFF0B2547),
    borderPrimary = Color(0xFF38BDF8),
    borderGlow = Color(0xFF7DD3FC),
    ribbonColor = Color(0xFF0284C7),
    pillBg = Color(0xCC071E38),
    pillBorder = Color(0xAA38BDF8),
    crestPrimary = Color(0xFFBAE6FD),
    crestSecondary = Color(0xFF3B82F6),
    crownGold = Color(0xFFFBBF24),
    levelText = Color(0xFFE0F2FE)
  )
  else -> AgencyBannerPalette(
    // Levels 1–2: Iconic glowing royal purple theme matching reference banner
    bgStart = Color(0xFF140724),
    bgMid = Color(0xFF0C0417),
    bgEnd = Color(0xFF280B47),
    borderPrimary = Color(0xFF9333EA),
    borderGlow = Color(0xFFC084FC),
    ribbonColor = Color(0xFF7E22CE),
    pillBg = Color(0xCC1E0B33),
    pillBorder = Color(0xAA9333EA),
    crestPrimary = Color(0xFFE2E8F0),
    crestSecondary = Color(0xFF9333EA),
    crownGold = Color(0xFFF59E0B),
    levelText = Color(0xFFE9D5FF)
  )
}

/**
 * Sleek Agency profile banner displaying the agency DP topped with a gold crown,
 * agency name, `ID:<code> | member count` pill, dynamic level color scheme, and winged diamond crest.
 */
@Composable
fun AgencyProfileBannerCard(
  agency: AgencyEntity,
  onClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  val agencyLevel = computeAgencyLevel(agency)
  val palette = agencyPaletteForLevel(agencyLevel)
  val logoSource = agency.logoBase64.ifBlank { agency.logoUrl }

  val clickMod = if (onClick != null) {
    Modifier
      .minimumInteractiveComponentSize()
      .clickable(onClick = onClick)
  } else Modifier

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = Color.Transparent,
    border = BorderStroke(
      width = 1.6.dp,
      brush = Brush.horizontalGradient(
        listOf(palette.borderGlow, palette.borderPrimary, palette.borderGlow)
      )
    ),
    shadowElevation = 6.dp,
    modifier = modifier
      .fillMaxWidth()
      .height(94.dp)
      .clip(RoundedCornerShape(16.dp))
      .then(clickMod)
      .testTag("profile_agency_banner_card")
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.horizontalGradient(listOf(palette.bgStart, palette.bgMid, palette.bgEnd))
        )
    ) {
      // Diagonal light ribbons, subtle sheen, and ambient sparkles
      Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val ribbonPath = Path().apply {
          moveTo(w * 0.62f, h)
          lineTo(w * 0.78f, 0f)
          lineTo(w * 0.84f, 0f)
          lineTo(w * 0.70f, h)
          close()
        }
        drawPath(
          path = ribbonPath,
          brush = Brush.verticalGradient(
            listOf(palette.borderGlow.copy(alpha = 0.28f), palette.ribbonColor.copy(alpha = 0.55f))
          )
        )
        val wavePath = Path().apply {
          moveTo(w * 0.52f, h * 0.96f)
          quadraticBezierTo(w * 0.72f, h * 0.60f, w, h * 0.32f)
          lineTo(w, h)
          close()
        }
        drawPath(
          path = wavePath,
          brush = Brush.horizontalGradient(
            listOf(Color.Transparent, palette.ribbonColor.copy(alpha = 0.34f), palette.borderGlow.copy(alpha = 0.22f))
          )
        )
        // Subtle 4-point star sparkle near center-right
        val sx = w * 0.67f
        val sy = h * 0.52f
        val sr = h * 0.10f
        val star = Path().apply {
          moveTo(sx, sy - sr)
          lineTo(sx + sr * 0.25f, sy - sr * 0.25f)
          lineTo(sx + sr, sy)
          lineTo(sx + sr * 0.25f, sy + sr * 0.25f)
          lineTo(sx, sy + sr)
          lineTo(sx - sr * 0.25f, sy + sr * 0.25f)
          lineTo(sx - sr, sy)
          lineTo(sx - sr * 0.25f, sy - sr * 0.25f)
          close()
        }
        drawPath(star, color = palette.borderGlow.copy(alpha = 0.85f))
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 12.dp, vertical = 10.dp)
      ) {
        // Crown-topped circular Agency DP
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier.size(66.dp)
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(58.dp)
              .shadow(6.dp, CircleShape)
              .clip(CircleShape)
              .background(palette.bgEnd)
              .border(2.dp, palette.borderGlow, CircleShape)
          ) {
            UserAvatar(
              photoUrl = logoSource,
              size = 54.dp
            )
          }
          // Tilted golden crown on top-left rim of agency avatar
          Canvas(
            modifier = Modifier
              .align(Alignment.TopStart)
              .offset(x = 0.dp, y = (-2).dp)
              .size(22.dp)
          ) {
            val w = size.width
            val h = size.height
            val crown = Path().apply {
              moveTo(w * 0.10f, h * 0.82f)
              lineTo(w * 0.04f, h * 0.34f)
              lineTo(w * 0.32f, h * 0.56f)
              lineTo(w * 0.48f, h * 0.14f)
              lineTo(w * 0.68f, h * 0.50f)
              lineTo(w * 0.94f, h * 0.26f)
              lineTo(w * 0.86f, h * 0.78f)
              close()
            }
            drawPath(
              crown,
              brush = Brush.verticalGradient(listOf(Color(0xFFFEF08A), palette.crownGold, Color(0xFFB45309)))
            )
            drawPath(crown, color = Color(0xFFFEF9C3), style = Stroke(width = 1.dp.toPx()))
          }
        }

        Spacer(modifier = Modifier.width(10.dp))

        // Agency Name + ID/Members pill + level badge
        Column(
          verticalArrangement = Arrangement.Center,
          modifier = Modifier.weight(1f)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Text(
              text = agency.name.ifBlank { "Agency" },
              color = Color.White,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 15.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false)
            )
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = palette.ribbonColor.copy(alpha = 0.75f),
              border = BorderStroke(0.7.dp, palette.borderGlow)
            ) {
              Text(
                text = "Lv.$agencyLevel",
                color = palette.levelText,
                fontSize = 9.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
              )
            }
          }
          Spacer(modifier = Modifier.height(6.dp))
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = palette.pillBg,
            border = BorderStroke(0.9.dp, palette.pillBorder)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
              Text(
                text = "ID:${agency.agencyCode.ifBlank { agency.id.take(6) }}",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
              )
              Box(
                modifier = Modifier
                  .width(1.dp)
                  .height(11.dp)
                  .background(palette.borderGlow.copy(alpha = 0.6f))
              )
              Icon(
                imageVector = Icons.Default.Groups,
                contentDescription = "Members",
                tint = Color.White,
                modifier = Modifier.size(13.dp)
              )
              Text(
                text = "${agency.totalMembers.coerceAtLeast(1)}",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
              )
            }
          }
        }

        Spacer(modifier = Modifier.width(6.dp))

        // Right Winged Crown Diamond Crest Emblem (color-shifts with agency level)
        AgencyWingedCrest(
          primaryColor = palette.crestPrimary,
          accentColor = palette.crestSecondary,
          glowColor = palette.borderGlow,
          modifier = Modifier.size(66.dp)
        )
      }
    }
  }
}

@Composable
private fun AgencyWingedCrest(
  primaryColor: Color,
  accentColor: Color,
  glowColor: Color,
  modifier: Modifier = Modifier
) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val cy = h * 0.56f

    // Radial halo glow behind crest
    drawCircle(
      brush = Brush.radialGradient(listOf(glowColor.copy(alpha = 0.45f), Color.Transparent)),
      radius = w * 0.48f,
      center = Offset(cx, cy)
    )

    // Left & right metallic wings
    listOf(-1f, 1f).forEach { dir ->
      val wing = Path().apply {
        moveTo(cx + dir * w * 0.14f, cy - h * 0.10f)
        lineTo(cx + dir * w * 0.46f, cy - h * 0.24f)
        lineTo(cx + dir * w * 0.36f, cy - h * 0.02f)
        lineTo(cx + dir * w * 0.42f, cy + h * 0.08f)
        lineTo(cx + dir * w * 0.26f, cy + h * 0.22f)
        lineTo(cx + dir * w * 0.08f, cy + h * 0.30f)
        close()
      }
      drawPath(
        wing,
        brush = Brush.verticalGradient(listOf(primaryColor, Color(0xFF94A3B8), primaryColor.copy(alpha = 0.85f)))
      )
      drawPath(wing, color = Color(0xFF1E1B4B).copy(alpha = 0.55f), style = Stroke(width = 1.dp.toPx()))
    }

    // Center shield backing
    val shield = Path().apply {
      moveTo(cx, cy - h * 0.24f)
      lineTo(cx + w * 0.22f, cy - h * 0.12f)
      lineTo(cx + w * 0.18f, cy + h * 0.14f)
      lineTo(cx, cy + h * 0.32f)
      lineTo(cx - w * 0.18f, cy + h * 0.14f)
      lineTo(cx - w * 0.22f, cy - h * 0.12f)
      close()
    }
    drawPath(shield, color = Color(0xFF0F172A))
    drawPath(shield, color = primaryColor, style = Stroke(width = 1.5.dp.toPx()))

    // Faceted center diamond gem
    val gem = Path().apply {
      moveTo(cx - w * 0.11f, cy - h * 0.10f)
      lineTo(cx + w * 0.11f, cy - h * 0.10f)
      lineTo(cx + w * 0.16f, cy - h * 0.01f)
      lineTo(cx, cy + h * 0.20f)
      lineTo(cx - w * 0.16f, cy - h * 0.01f)
      close()
    }
    drawPath(
      gem,
      brush = Brush.verticalGradient(listOf(Color.White, glowColor, accentColor))
    )
    drawPath(gem, color = Color.White.copy(alpha = 0.7f), style = Stroke(width = 0.9.dp.toPx()))

    // Royal crown atop crest
    val crown = Path().apply {
      moveTo(cx - w * 0.16f, h * 0.30f)
      lineTo(cx - w * 0.20f, h * 0.14f)
      lineTo(cx - w * 0.08f, h * 0.22f)
      lineTo(cx, h * 0.08f)
      lineTo(cx + w * 0.08f, h * 0.22f)
      lineTo(cx + w * 0.20f, h * 0.14f)
      lineTo(cx + w * 0.16f, h * 0.30f)
      close()
    }
    drawPath(crown, brush = Brush.verticalGradient(listOf(Color.White, primaryColor)))
    drawCircle(color = accentColor, radius = w * 0.032f, center = Offset(cx, h * 0.24f))
  }
}

/**
 * Exact CP "Nobody" royal purple & gold banner (`cp_nobody_card.png`) used when a user has no active CP partner.
 * Cleanly covers the baked black circle on the left with the user's real DP and adds a matching gold nameplate below it.
 */
@Composable
fun CpNobodyBannerCard(
  userName: String,
  userAvatar: String,
  userFrameUrl: String = "",
  onClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  val infinite = rememberInfiniteTransition(label = "cp_nobody_glow")
  val pulseAlpha by infinite.animateFloat(
    initialValue = 0.3f,
    targetValue = 0.8f,
    animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "cp_nobody_alpha"
  )

  val clickMod = if (onClick != null) {
    Modifier
      .minimumInteractiveComponentSize()
      .clickable(onClick = onClick)
  } else Modifier

  BoxWithConstraints(
    modifier = modifier
      .fillMaxWidth()
      .aspectRatio(2.3443f)
      .clip(RoundedCornerShape(14.dp))
      .then(clickMod)
      .testTag("cp_nobody_banner_card")
  ) {
    val cardW = maxWidth
    val cardH = maxHeight
    // Exact measured coordinates on 1920x819 cp_nobody_card.png (left black circle bbox: x=275..629, y=201..539)
    val leftCenterXFrac = 0.2354f
    val leftCenterYFrac = 0.4518f
    val avatarSize = cardH * 0.455f
    val ribbonW = cardW * 0.265f
    val ribbonH = cardH * 0.145f
    val ribbonCenterYFrac = 0.825f

    Image(
      painter = painterResource(id = R.drawable.cp_nobody_card),
      contentDescription = "CP Nobody Card",
      contentScale = ContentScale.FillBounds,
      modifier = Modifier.fillMaxSize()
    )

    // Real user DP cleanly covering the black hole inside the left gold ring
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .align(Alignment.TopStart)
        .offset {
          IntOffset(
            x = (cardW.toPx() * leftCenterXFrac - avatarSize.toPx() / 2f).roundToInt(),
            y = (cardH.toPx() * leftCenterYFrac - avatarSize.toPx() / 2f).roundToInt()
          )
        }
        .size(avatarSize)
        .shadow(4.dp, CircleShape)
        .clip(CircleShape)
        .background(Color(0xFF280B47))
        .border(1.8.dp, Color(0xFFFFE082).copy(alpha = 0.75f + 0.25f * pulseAlpha), CircleShape)
        .testTag("cp_nobody_user_avatar")
    ) {
      UserAvatar(
        photoUrl = userAvatar,
        frameUrl = userFrameUrl,
        size = avatarSize
      )
    }

    // Matching royal-purple & gold nameplate under the user DP mirroring "Nobody" on the right
    Surface(
      shape = RoundedCornerShape(999.dp),
      color = Color(0xE62E0A4F),
      border = BorderStroke(1.3.dp, Color(0xFFFFD54F)),
      shadowElevation = 4.dp,
      modifier = Modifier
        .align(Alignment.TopStart)
        .offset {
          IntOffset(
            x = (cardW.toPx() * leftCenterXFrac - ribbonW.toPx() / 2f).roundToInt(),
            y = (cardH.toPx() * ribbonCenterYFrac - ribbonH.toPx() / 2f).roundToInt()
          )
        }
        .size(width = ribbonW, height = ribbonH)
        .testTag("cp_nobody_user_name")
    ) {
      Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
        Text(
          text = userName.ifBlank { "User" },
          color = Color.White,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.ExtraBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          textAlign = TextAlign.Center
        )
      }
    }
  }
}
