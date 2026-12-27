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
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.example.data.model.CoupleRelationshipEntity
import com.example.data.model.CpHeartEntity
import com.example.data.model.CpLevelDesignEntity
import kotlin.math.roundToInt

private const val MILLIS_PER_DAY = 86_400_000L

fun computeCpDays(relationship: CoupleRelationshipEntity, nowMillis: Long = System.currentTimeMillis()): Long {
  val start = relationship.anniversaryAt.takeIf { it > 0L } ?: relationship.connectedAt
  return ((nowMillis - start).coerceAtLeast(0L) / MILLIS_PER_DAY).coerceAtLeast(1L)
}

private data class CpLevelArtworkSpec(
  val drawableRes: Int,
  val aspectRatio: Float,
  val leftCenterXFrac: Float,
  val rightCenterXFrac: Float,
  val avatarCenterYFrac: Float,
  val avatarDiameterHeightFrac: Float,
  val ribbonCenterYFrac: Float,
  val ribbonWidthFrac: Float,
  val ribbonHeightFrac: Float,
  val ribbonFill: List<Color>,
  val ribbonBorder: Color,
  val ribbonTextColor: Color,
  val heartTint: Color,
  val glowColor: Color,
  val pillBg: Color,
  val pillBorder: Color
)

private fun artworkSpecForLevel(level: Int): CpLevelArtworkSpec = when {
  level <= 1 -> CpLevelArtworkSpec(
    drawableRes = R.drawable.cp_level_1_card,
    aspectRatio = 2.488f,
    leftCenterXFrac = 0.232f,
    rightCenterXFrac = 0.770f,
    avatarCenterYFrac = 0.458f,
    avatarDiameterHeightFrac = 0.44f,
    ribbonCenterYFrac = 0.785f,
    ribbonWidthFrac = 0.275f,
    ribbonHeightFrac = 0.165f,
    ribbonFill = listOf(Color(0xFFFDE2B8), Color(0xFFF6C27D), Color(0xFFE5A45C)),
    ribbonBorder = Color(0xFFFFF3DC),
    ribbonTextColor = Color(0xFF5B2318),
    heartTint = Color(0xFFFF6B9D),
    glowColor = Color(0xFFFFC1D9),
    pillBg = Color(0xCC7B2544),
    pillBorder = Color(0xFFFFDFB0)
  )
  level == 2 -> CpLevelArtworkSpec(
    drawableRes = R.drawable.cp_level_2_card,
    aspectRatio = 2.498f,
    leftCenterXFrac = 0.228f,
    rightCenterXFrac = 0.778f,
    avatarCenterYFrac = 0.460f,
    avatarDiameterHeightFrac = 0.415f,
    ribbonCenterYFrac = 0.742f,
    ribbonWidthFrac = 0.305f,
    ribbonHeightFrac = 0.225f,
    ribbonFill = listOf(Color(0xFFFFF0A8), Color(0xFFF8CA65), Color(0xFFD99530)),
    ribbonBorder = Color(0xFF9333EA),
    ribbonTextColor = Color(0xFF3B0764),
    heartTint = Color(0xFFE879F9),
    glowColor = Color(0xFFF5D0FE),
    pillBg = Color(0xDD4C1D95),
    pillBorder = Color(0xFFFDE68A)
  )
  else -> CpLevelArtworkSpec(
    drawableRes = R.drawable.cp_level_3_card,
    aspectRatio = 2.470f,
    leftCenterXFrac = 0.218f,
    rightCenterXFrac = 0.782f,
    avatarCenterYFrac = 0.462f,
    avatarDiameterHeightFrac = 0.410f,
    ribbonCenterYFrac = 0.750f,
    ribbonWidthFrac = 0.295f,
    ribbonHeightFrac = 0.230f,
    ribbonFill = listOf(Color(0xFFFFF2B2), Color(0xFFF4C157), Color(0xFFC98620)),
    ribbonBorder = Color(0xFF7E22CE),
    ribbonTextColor = Color(0xFF3B0764),
    heartTint = Color(0xFFC084FC),
    glowColor = Color(0xFFE9D5FF),
    pillBg = Color(0xE63B0764),
    pillBorder = Color(0xFFFFE58F)
  )
}

/**
 * Dynamic CP Couple Card synced in real time to the couple's actual CP Level:
 * - CP Level 1 → Peach/Rose Gold Winged Frame (`cp_level_1_card`)
 * - CP Level 2 → Royal Purple Crowned Winged Frame (`cp_level_2_card`)
 * - CP Level 3+ → Grand Amethyst Triple-Crest Winged Frame (`cp_level_3_card`)
 *
 * Always displays real partner info on LEFT, real logged-in user info on RIGHT,
 * animated center couple heart, actual CP level, and real binding duration in days.
 */
@Composable
fun FullCpRelationshipCard(
  relationship: CoupleRelationshipEntity?,
  levelDesign: CpLevelDesignEntity? = null,
  customHeart: CpHeartEntity? = null,
  compact: Boolean = false,
  currentUserId: String? = null,
  currentUserName: String? = null,
  currentUserAvatar: String? = null,
  onClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  if (relationship == null || !relationship.status.equals("ACTIVE", ignoreCase = true)) return

  val effectiveLevel = relationship.coupleLevel.coerceAtLeast(1)
  val spec = artworkSpecForLevel(effectiveLevel)
  val daysCount = computeCpDays(relationship)
  val durationText = if (daysCount == 1L) "1 Day" else "$daysCount Days"

  // Real partner on LEFT, real logged-in user on RIGHT (never hardcoded/demo values)
  val isPartnerOneMe = !currentUserId.isNullOrBlank() && relationship.partnerOneId == currentUserId
  val isPartnerTwoMe = !currentUserId.isNullOrBlank() && relationship.partnerTwoId == currentUserId

  val leftName = when {
    isPartnerOneMe -> relationship.partnerTwoName
    isPartnerTwoMe -> relationship.partnerOneName
    else -> relationship.partnerOneName
  }.ifBlank { "Partner" }
  val leftAvatar = when {
    isPartnerOneMe -> relationship.partnerTwoAvatar
    isPartnerTwoMe -> relationship.partnerOneAvatar
    else -> relationship.partnerOneAvatar
  }

  val rightName = when {
    isPartnerOneMe -> currentUserName?.takeIf { it.isNotBlank() } ?: relationship.partnerOneName
    isPartnerTwoMe -> currentUserName?.takeIf { it.isNotBlank() } ?: relationship.partnerTwoName
    else -> currentUserName?.takeIf { it.isNotBlank() } ?: relationship.partnerTwoName
  }.ifBlank { "User" }
  val rightAvatar = when {
    isPartnerOneMe -> currentUserAvatar?.takeIf { it.isNotBlank() } ?: relationship.partnerOneAvatar
    isPartnerTwoMe -> currentUserAvatar?.takeIf { it.isNotBlank() } ?: relationship.partnerTwoAvatar
    else -> currentUserAvatar?.takeIf { it.isNotBlank() } ?: relationship.partnerTwoAvatar
  }

  val infinite = rememberInfiniteTransition(label = "cp_level_card_anim")
  val heartPulse by infinite.animateFloat(
    initialValue = 0.90f,
    targetValue = 1.12f,
    animationSpec = infiniteRepeatable(tween(1050, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "cp_heart_pulse"
  )
  val glowAlpha by infinite.animateFloat(
    initialValue = 0.30f,
    targetValue = 0.85f,
    animationSpec = infiniteRepeatable(tween(1350, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "cp_glow_alpha"
  )

  val clickMod = if (onClick != null) {
    Modifier
      .minimumInteractiveComponentSize()
      .clickable(onClick = onClick)
  } else Modifier

  val frameBorder = levelDesign?.frameImageUrl.orEmpty()
  val leftFrame = levelDesign?.leftFrameUrl?.ifBlank { frameBorder }.orEmpty()
  val rightFrame = levelDesign?.rightFrameUrl?.ifBlank { frameBorder }.orEmpty()

  BoxWithConstraints(
    modifier = modifier
      .fillMaxWidth()
      .aspectRatio(spec.aspectRatio)
      .clip(RoundedCornerShape(14.dp))
      .then(clickMod)
      .testTag("full_cp_relationship_card")
  ) {
    val cardW = maxWidth
    val cardH = maxHeight
    val avatarSize = cardH * spec.avatarDiameterHeightFrac
    val ribbonW = cardW * spec.ribbonWidthFrac
    val ribbonH = cardH * spec.ribbonHeightFrac

    // 1. Exact CP Level Artwork (1st pick Lv.1, 2nd pick Lv.2, 3rd pick Lv.3+)
    Image(
      painter = painterResource(id = spec.drawableRes),
      contentDescription = "CP Level $effectiveLevel Card",
      contentScale = ContentScale.FillBounds,
      modifier = Modifier.fillMaxSize()
    )

    // 2. Subtle animated sparkle & ambient glow overlay
    Canvas(modifier = Modifier.fillMaxSize()) {
      val sparkles = listOf(
        Offset(size.width * 0.14f, size.height * 0.20f) to 3.5f,
        Offset(size.width * 0.36f, size.height * 0.24f) to 2.5f,
        Offset(size.width * 0.64f, size.height * 0.22f) to 2.8f,
        Offset(size.width * 0.86f, size.height * 0.20f) to 3.5f,
        Offset(size.width * 0.50f, size.height * 0.48f) to 14f
      )
      sparkles.forEachIndexed { idx, (pt, rad) ->
        val a = if (idx == 4) glowAlpha * 0.35f else if (idx % 2 == 0) glowAlpha else (1.1f - glowAlpha).coerceIn(0.2f, 0.85f)
        drawCircle(
          color = spec.glowColor.copy(alpha = a),
          radius = rad * (size.width / 360f),
          center = pt
        )
      }
    }

    // 3. LEFT Real Partner Avatar (covers baked slot cleanly)
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .align(Alignment.TopStart)
        .offset {
          IntOffset(
            x = (cardW.toPx() * spec.leftCenterXFrac - avatarSize.toPx() / 2f).roundToInt(),
            y = (cardH.toPx() * spec.avatarCenterYFrac - avatarSize.toPx() / 2f).roundToInt()
          )
        }
        .size(avatarSize)
        .shadow(4.dp, CircleShape)
        .clip(CircleShape)
        .background(Color(0xFF2B1238))
        .border(2.dp, spec.ribbonBorder, CircleShape)
        .testTag("cp_card_partner_avatar")
    ) {
      UserAvatar(
        photoUrl = leftAvatar,
        frameUrl = leftFrame,
        size = avatarSize
      )
    }

    // 4. LEFT Real Partner Username Ribbon (cleanly replaces baked text)
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .align(Alignment.TopStart)
        .offset {
          IntOffset(
            x = (cardW.toPx() * spec.leftCenterXFrac - ribbonW.toPx() / 2f).roundToInt(),
            y = (cardH.toPx() * spec.ribbonCenterYFrac - ribbonH.toPx() / 2f).roundToInt()
          )
        }
        .size(width = ribbonW, height = ribbonH)
        .shadow(3.dp, RoundedCornerShape(999.dp))
        .clip(RoundedCornerShape(999.dp))
        .background(Brush.verticalGradient(spec.ribbonFill))
        .border(1.3.dp, spec.ribbonBorder, RoundedCornerShape(999.dp))
        .padding(horizontal = 6.dp)
        .testTag("cp_card_partner_name")
    ) {
      Text(
        text = leftName,
        color = spec.ribbonTextColor,
        fontSize = if (compact) 10.sp else 11.5.sp,
        fontWeight = FontWeight.Black,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center
      )
    }

    // 5. RIGHT Real Logged-in User Avatar (covers baked slot cleanly)
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .align(Alignment.TopStart)
        .offset {
          IntOffset(
            x = (cardW.toPx() * spec.rightCenterXFrac - avatarSize.toPx() / 2f).roundToInt(),
            y = (cardH.toPx() * spec.avatarCenterYFrac - avatarSize.toPx() / 2f).roundToInt()
          )
        }
        .size(avatarSize)
        .shadow(4.dp, CircleShape)
        .clip(CircleShape)
        .background(Color(0xFF2B1238))
        .border(2.dp, spec.ribbonBorder, CircleShape)
        .testTag("cp_card_me_avatar")
    ) {
      UserAvatar(
        photoUrl = rightAvatar,
        frameUrl = rightFrame,
        size = avatarSize
      )
    }

    // 6. RIGHT Real Logged-in User Username Ribbon (cleanly replaces baked text)
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .align(Alignment.TopStart)
        .offset {
          IntOffset(
            x = (cardW.toPx() * spec.rightCenterXFrac - ribbonW.toPx() / 2f).roundToInt(),
            y = (cardH.toPx() * spec.ribbonCenterYFrac - ribbonH.toPx() / 2f).roundToInt()
          )
        }
        .size(width = ribbonW, height = ribbonH)
        .shadow(3.dp, RoundedCornerShape(999.dp))
        .clip(RoundedCornerShape(999.dp))
        .background(Brush.verticalGradient(spec.ribbonFill))
        .border(1.3.dp, spec.ribbonBorder, RoundedCornerShape(999.dp))
        .padding(horizontal = 6.dp)
        .testTag("cp_card_me_name")
    ) {
      Text(
        text = rightName,
        color = spec.ribbonTextColor,
        fontSize = if (compact) 10.sp else 11.5.sp,
        fontWeight = FontWeight.Black,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center
      )
    }

    // 7. CENTER Animated Heart + Actual CP Level + Real Relationship Duration
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
      modifier = Modifier
        .align(Alignment.Center)
        .offset(y = cardH * 0.14f)
    ) {
      val customHeartUrl = customHeart?.mediaUrl?.trim().orEmpty()
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .scale(heartPulse)
          .size(cardH * 0.28f)
      ) {
        if (customHeartUrl.isNotBlank()) {
          AnimatedCosmeticImage(
            mediaUrl = customHeartUrl,
            contentDescription = "CP Heart",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
          )
        } else {
          Icon(
            imageVector = Icons.Default.Favorite,
            contentDescription = "Animated CP Heart",
            tint = spec.heartTint.copy(alpha = 0.85f),
            modifier = Modifier.size(cardH * 0.20f)
          )
        }
      }

      // Actual CP Level + Duration pill cleanly centered below heart
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = spec.pillBg,
        border = BorderStroke(1.1.dp, spec.pillBorder),
        shadowElevation = 3.dp
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
          Text(
            text = "Lv.$effectiveLevel",
            color = Color(0xFFFFF09E),
            fontSize = if (compact) 9.5.sp else 10.5.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            modifier = Modifier.testTag("full_cp_card_level_badge")
          )
          Text(
            text = "•",
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 9.sp
          )
          Text(
            text = durationText,
            color = Color.White,
            fontSize = if (compact) 9.5.sp else 10.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.testTag("full_cp_card_duration")
          )
        }
      }
    }
  }
}

@Composable
fun CompactCpProfileBadge(
  relationship: CoupleRelationshipEntity?,
  levelDesign: CpLevelDesignEntity? = null,
  onClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  if (relationship == null || !relationship.status.equals("ACTIVE", ignoreCase = true)) return
  if (levelDesign?.compactBadgeEnabled == false) return

  val borderColor = Color(levelDesign?.borderColorHex ?: 0xFFFACC15L)
  val primaryColor = Color(levelDesign?.primaryColorHex ?: 0xFFD97706L)
  val secondaryColor = Color(levelDesign?.secondaryColorHex ?: 0xFF7C3AEDL)
  val heartColor = Color(levelDesign?.heartColorHex ?: 0xFFF43F5EL)

  val clickMod = if (onClick != null) {
    Modifier
      .minimumInteractiveComponentSize()
      .clickable(onClick = onClick)
  } else Modifier

  Surface(
    shape = RoundedCornerShape(999.dp),
    color = Color.Transparent,
    border = BorderStroke(1.2.dp, borderColor),
    shadowElevation = 4.dp,
    modifier = modifier
      .then(clickMod)
      .testTag("compact_cp_profile_badge")
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(3.dp),
      modifier = Modifier
        .background(Brush.horizontalGradient(listOf(secondaryColor.copy(alpha = 0.94f), primaryColor.copy(alpha = 0.94f))))
        .padding(horizontal = 6.dp, vertical = 3.dp)
    ) {
      UserAvatar(
        photoUrl = relationship.partnerOneAvatar,
        size = 18.dp
      )
      Icon(
        imageVector = Icons.Default.Favorite,
        contentDescription = "CP Heart",
        tint = heartColor,
        modifier = Modifier.size(11.dp)
      )
      UserAvatar(
        photoUrl = relationship.partnerTwoAvatar,
        size = 18.dp
      )
      Spacer(modifier = Modifier.width(2.dp))
      Text(
        text = "Lv.${relationship.coupleLevel}",
        color = Color.White,
        fontSize = 9.5.sp,
        fontWeight = FontWeight.ExtraBold
      )
    }
  }
}
