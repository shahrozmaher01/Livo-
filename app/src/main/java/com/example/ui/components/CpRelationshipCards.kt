package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CoupleRelationshipEntity
import com.example.data.model.CpHeartEntity
import com.example.data.model.CpLevelDesignEntity

private const val MILLIS_PER_DAY = 86_400_000L

fun computeCpDays(relationship: CoupleRelationshipEntity, nowMillis: Long = System.currentTimeMillis()): Long {
  val start = relationship.anniversaryAt.takeIf { it > 0L } ?: relationship.connectedAt
  return ((nowMillis - start).coerceAtLeast(0L) / MILLIS_PER_DAY).coerceAtLeast(1L)
}

@Composable
fun FullCpRelationshipCard(
  relationship: CoupleRelationshipEntity?,
  levelDesign: CpLevelDesignEntity? = null,
  customHeart: CpHeartEntity? = null,
  compact: Boolean = false,
  onClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  if (relationship == null || !relationship.status.equals("ACTIVE", ignoreCase = true)) return

  val design = levelDesign ?: CpLevelDesignEntity(level = relationship.coupleLevel.coerceIn(1, 10))
  val borderColor = Color(design.borderColorHex)
  val primaryColor = Color(design.primaryColorHex)
  val secondaryColor = Color(design.secondaryColorHex)
  val heartColor = Color(design.heartColorHex)
  val glowColor = Color(design.glowColorHex)
  val textColor = Color(design.textColorHex)
  val gradStart = Color(design.gradientStartHex)
  val gradEnd = Color(design.gradientEndHex)

  val infinite = rememberInfiniteTransition(label = "cp_card_fx")
  val heartPulse by infinite.animateFloat(
    initialValue = 0.94f,
    targetValue = 1.08f,
    animationSpec = infiniteRepeatable(tween(950, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "heart_pulse"
  )
  val sparkleAlpha by infinite.animateFloat(
    initialValue = 0.35f,
    targetValue = 0.95f,
    animationSpec = infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "sparkle_alpha"
  )

  val daysCount = computeCpDays(relationship)
  val durationText = listOf(design.durationLabelPrefix.trim(), "$daysCount", design.durationLabelSuffix.trim().ifBlank { "Days" })
    .filter { it.isNotBlank() }
    .joinToString(" ")

  val leftFrame = design.leftFrameUrl.ifBlank { design.frameImageUrl }
  val rightFrame = design.rightFrameUrl.ifBlank { design.frameImageUrl }

  val clickMod = if (onClick != null) {
    Modifier
      .minimumInteractiveComponentSize()
      .clickable(onClick = onClick)
  } else Modifier

  Surface(
    shape = RoundedCornerShape(20.dp),
    border = BorderStroke(
      width = 1.8.dp,
      brush = Brush.horizontalGradient(listOf(borderColor, glowColor, primaryColor, borderColor))
    ),
    color = Color.Transparent,
    shadowElevation = 8.dp,
    modifier = modifier
      .fillMaxWidth()
      .then(clickMod)
      .testTag("full_cp_relationship_card")
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(Brush.linearGradient(listOf(gradStart, secondaryColor.copy(alpha = 0.45f), gradEnd)))
    ) {
      if (design.backgroundImageUrl.isNotBlank()) {
        AnimatedCosmeticImage(
          mediaUrl = design.backgroundImageUrl,
          contentDescription = "CP Card Background",
          contentScale = ContentScale.Crop,
          modifier = Modifier.matchParentSize()
        )
        Box(
          modifier = Modifier
            .matchParentSize()
            .background(Color(design.backgroundColorHex).copy(alpha = 0.42f))
        )
      }

      if (design.sparkleEnabled && design.animationStyle != "NONE") {
        Canvas(modifier = Modifier.matchParentSize()) {
          val pts = listOf(
            Offset(size.width * 0.14f, size.height * 0.22f),
            Offset(size.width * 0.86f, size.height * 0.20f),
            Offset(size.width * 0.24f, size.height * 0.78f),
            Offset(size.width * 0.77f, size.height * 0.76f),
            Offset(size.width * 0.50f, size.height * 0.14f)
          )
          pts.forEachIndexed { idx, offset ->
            val a = if (idx % 2 == 0) sparkleAlpha else (1.1f - sparkleAlpha).coerceIn(0.25f, 0.9f)
            drawCircle(color = glowColor.copy(alpha = a), radius = 3.5f + idx, center = offset)
          }
        }
      }

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
          .fillMaxWidth()
          .padding(
            horizontal = if (compact) 12.dp else 16.dp,
            vertical = if (compact) 8.dp else 14.dp
          )
      ) {
        // Golden Header Crest
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = primaryColor.copy(alpha = 0.24f),
          border = BorderStroke(0.9.dp, borderColor.copy(alpha = 0.75f))
        ) {
          Text(
            text = "${relationship.relationshipTitle} • ${design.levelTitle}",
            color = glowColor,
            fontSize = if (compact) 9.5.sp else 11.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(
              horizontal = if (compact) 8.dp else 10.dp,
              vertical = if (compact) 1.5.dp else 3.dp
            )
          )
        }

        Spacer(modifier = Modifier.height(if (compact) 6.dp else 12.dp))

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          // Left CP Member
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.weight(1f)
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .clip(CircleShape)
                .border(2.dp, borderColor, CircleShape)
                .padding(2.dp)
            ) {
              UserAvatar(
                photoUrl = relationship.partnerOneAvatar,
                frameUrl = leftFrame,
                size = if (compact) 38.dp else 54.dp
              )
            }
            Spacer(modifier = Modifier.height(if (compact) 3.dp else 6.dp))
            Text(
              text = relationship.partnerOneName,
              color = textColor,
              fontSize = if (compact) 10.5.sp else 12.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }

          // Center Heart + Level Pill
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
              .padding(horizontal = 8.dp)
              .offset(y = design.heartOffsetY.dp)
          ) {
            val scaleFactor = design.heartScale.coerceIn(0.65f, 1.65f) *
              if (design.animationStyle == "NONE") 1f else heartPulse

            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier.scale(scaleFactor)
            ) {
              if (design.heartGlowEnabled) {
                Box(
                  modifier = Modifier
                    .size(if (compact) 36.dp else 56.dp)
                    .clip(CircleShape)
                    .background(
                      Brush.radialGradient(
                        listOf(heartColor.copy(alpha = 0.50f), glowColor.copy(alpha = 0.18f), Color.Transparent)
                      )
                    )
                )
              }
              val heartUrl = customHeart?.mediaUrl?.trim().orEmpty()
              if (heartUrl.isNotBlank()) {
                AnimatedCosmeticImage(
                  mediaUrl = heartUrl,
                  contentDescription = customHeart?.name ?: "CP Heart",
                  contentScale = ContentScale.Fit,
                  modifier = Modifier.size(if (compact) 28.dp else 44.dp)
                )
              } else {
                Icon(
                  imageVector = Icons.Default.Favorite,
                  contentDescription = "CP Heart",
                  tint = heartColor,
                  modifier = Modifier.size(if (compact) 26.dp else 40.dp)
                )
              }
            }

            Spacer(modifier = Modifier.height(if (compact) 2.dp else 4.dp))

            Surface(
              shape = RoundedCornerShape(10.dp),
              color = primaryColor.copy(alpha = 0.32f),
              border = BorderStroke(1.dp, borderColor)
            ) {
              Text(
                text = "Lv.${relationship.coupleLevel}",
                color = Color.White,
                fontSize = if (compact) 9.5.sp else 11.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier
                  .padding(
                    horizontal = if (compact) 7.dp else 10.dp,
                    vertical = if (compact) 1.dp else 2.dp
                  )
                  .testTag("full_cp_card_level_badge")
              )
            }
          }

          // Right CP Member
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.weight(1f)
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .clip(CircleShape)
                .border(2.dp, borderColor, CircleShape)
                .padding(2.dp)
            ) {
              UserAvatar(
                photoUrl = relationship.partnerTwoAvatar,
                frameUrl = rightFrame,
                size = if (compact) 38.dp else 54.dp
              )
            }
            Spacer(modifier = Modifier.height(if (compact) 3.dp else 6.dp))
            Text(
              text = relationship.partnerTwoName,
              color = textColor,
              fontSize = if (compact) 10.5.sp else 12.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }

        if (design.showDurationBadge) {
          Spacer(modifier = Modifier.height(if (compact) 5.dp else 10.dp))
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xCC0F172A),
            border = BorderStroke(1.dp, borderColor.copy(alpha = 0.8f))
          ) {
            Text(
              text = durationText,
              color = glowColor,
              fontSize = if (compact) 10.sp else 11.5.sp,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier
                .padding(
                  horizontal = if (compact) 10.dp else 14.dp,
                  vertical = if (compact) 2.dp else 4.dp
                )
                .testTag("full_cp_card_duration")
            )
          }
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
