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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.RankingPeriod
import com.example.data.model.RankingType
import com.example.data.repository.RankingSystemConfig

/**
 * Unified row/podium model shared across main RankingsScreen AND in-room TopRoomLeaderboardDialog
 * so both surfaces render the exact same royal golden podium, wings, lions, throne, and cards.
 */
data class PremiumRankDisplayEntry(
  val rank: Int,
  val entityId: String,
  val title: String,
  val avatarUrl: String,
  val numericId: Long,
  val score: Long,
  val level: Int = 1,
  val countryFlag: String = "",
  val vipLevel: Int = 0,
  val frameUrl: String = "",
  val equippedFrameId: String? = null,
  val subtitle: String = "",
  val liveParticipantCount: Int = 0,
  val ownerName: String = "",
  val ownerAvatarUrl: String = ""
)

@Composable
fun PremiumPeriodTabsBar(
  selectedPeriod: RankingPeriod,
  enabledPeriods: List<RankingPeriod>,
  accentColor: Color = Color(0xFFFFD54F),
  onSelectPeriod: (RankingPeriod) -> Unit,
  modifier: Modifier = Modifier
) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 20.dp, vertical = 6.dp)
  ) {
    enabledPeriods.forEach { period ->
      val isSelected = selectedPeriod == period
      val label = when (period) {
        RankingPeriod.DAILY -> "Daily"
        RankingPeriod.WEEKLY -> "Weekly"
        RankingPeriod.MONTHLY -> "Monthly"
        RankingPeriod.ALL_TIME -> "All Time"
      }
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.Transparent,
        border = BorderStroke(
          width = if (isSelected) 1.4.dp else 0.dp,
          color = if (isSelected) Color(0xFFFFF59D) else Color.Transparent
        ),
        shadowElevation = if (isSelected) 6.dp else 0.dp,
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 48.dp)
          .clip(RoundedCornerShape(999.dp))
          .background(
            if (isSelected) {
              Brush.verticalGradient(
                listOf(Color(0xFFB48628), Color(0xFF7B5714), Color(0xFF563B0A))
              )
            } else {
              Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
            }
          )
          .clickable { onSelectPeriod(period) }
          .testTag("premium_rank_period_${period.name.lowercase()}")
      ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
          Text(
            text = label,
            color = if (isSelected) Color(0xFFFFF59D) else Color(0xFFE7D8B6),
            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
            fontSize = 14.sp,
            letterSpacing = 0.4.sp,
            maxLines = 1
          )
        }
      }
    }
  }
}

/**
 * Shared Premium Ranking View (Top 3 Royal Golden Throne Podium with Wings & Heraldic Lions + Rank 4+ Cards).
 * Strictly displays real data; shows an empty state when [entries] is empty.
 */
@Composable
fun PremiumRankingContent(
  entries: List<PremiumRankDisplayEntry>,
  rankingType: RankingType,
  config: RankingSystemConfig,
  emptyTitle: String = "No Rankings Yet",
  emptyDescription: String = "Real ranking records will appear here once activity starts.",
  onEntryClick: (PremiumRankDisplayEntry) -> Unit,
  modifier: Modifier = Modifier
) {
  val isRoom = rankingType == RankingType.ROOM
  val accentColor = when (rankingType) {
    RankingType.CHARM -> Color(0xFFF9A8D4)
    RankingType.ROOM -> Color(0xFF6EE7B7)
    else -> Color(0xFFFFD54F)
  }
  val categoryEmoji = when (rankingType) {
    RankingType.WEALTH -> "🪙"
    RankingType.CHARM -> "✨"
    RankingType.ROOM -> "🎙️"
    RankingType.HOST -> "🌟"
    RankingType.CP -> "💞"
  }

  if (entries.isEmpty()) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = modifier
        .fillMaxSize()
        .padding(32.dp)
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
          imageVector = Icons.Default.EmojiEvents,
          contentDescription = null,
          tint = accentColor.copy(alpha = 0.7f),
          modifier = Modifier.size(64.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
          text = emptyTitle,
          color = Color.White,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 16.sp,
          textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = emptyDescription,
          color = Color(0xFFCBD5E1),
          fontSize = 12.5.sp,
          textAlign = TextAlign.Center
        )
      }
    }
    return
  }

  val top1 = entries.getOrNull(0)
  val top2 = entries.getOrNull(1)
  val top3 = entries.getOrNull(2)
  val rest = entries.drop(3)

  LazyColumn(
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = modifier
      .fillMaxSize()
      .testTag("premium_ranking_list")
  ) {
    // ROYAL TOP 3 PODIUM (Center #1 Largest w/ Throne, Wings & Lions; Left #2 Silver/Gold; Right #3 Bronze/Gold)
    item(key = "royal_top3_podium") {
      RoyalTopThreePodium(
        top1 = top1,
        top2 = top2,
        top3 = top3,
        rankingType = rankingType,
        config = config,
        categoryEmoji = categoryEmoji,
        accentColor = accentColor,
        isRoom = isRoom,
        onEntryClick = onEntryClick
      )
    }

    // RANK 4+ GOLD-BORDERED RECTANGULAR CARDS
    items(rest, key = { "${rankingType.name}_${it.rank}_${it.entityId}" }) { entry ->
      PremiumRankListCard(
        entry = entry,
        rankingType = rankingType,
        config = config,
        accentColor = accentColor,
        categoryEmoji = categoryEmoji,
        isRoom = isRoom,
        onClick = { onEntryClick(entry) }
      )
    }
  }
}

@Composable
private fun RoyalTopThreePodium(
  top1: PremiumRankDisplayEntry?,
  top2: PremiumRankDisplayEntry?,
  top3: PremiumRankDisplayEntry?,
  rankingType: RankingType,
  config: RankingSystemConfig,
  categoryEmoji: String,
  accentColor: Color,
  isRoom: Boolean,
  onEntryClick: (PremiumRankDisplayEntry) -> Unit
) {
  val infinite = rememberInfiniteTransition(label = "royal_podium_glow")
  val glowAlpha by infinite.animateFloat(
    initialValue = 0.25f,
    targetValue = 0.55f,
    animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "glow_pulse"
  )

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 2.dp, bottom = 10.dp, start = 4.dp, end = 4.dp)
  ) {
    // Optional Admin Podium Background Image
    if (config.podiumBgUrl.isNotBlank()) {
      AnimatedCosmeticImage(
        mediaUrl = config.podiumBgUrl,
        contentDescription = "Podium Background",
        contentScale = ContentScale.Crop,
        modifier = Modifier.matchParentSize()
      )
    }

    // Sweeping golden wings & heraldic lion crests behind #1 throne (Image 2)
    Canvas(modifier = Modifier.matchParentSize()) {
      val cx = size.width / 2f
      if (config.glowEffectsEnabled) {
        drawCircle(
          brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFD54F).copy(alpha = glowAlpha), Color.Transparent),
            center = Offset(cx, size.height * 0.24f),
            radius = size.minDimension * 0.65f
          ),
          radius = size.minDimension * 0.65f,
          center = Offset(cx, size.height * 0.24f)
        )
      }
      drawRoyalThroneWingsAndLions(centerX = cx, topY = size.height * 0.04f, spanWidth = size.width * 0.88f)
    }

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth()
    ) {
      // TOP 1 — Winged Red-Velvet Golden Royal Throne (Image 2)
      top1?.let { entry ->
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier
            .fillMaxWidth(0.72f)
            .clickable { onEntryClick(entry) }
            .testTag("premium_podium_rank_1")
        ) {
          Box(contentAlignment = Alignment.BottomCenter) {
            // Red Velvet Royal Throne Cushion Base behind avatar
            Box(
              modifier = Modifier
                .width(156.dp)
                .height(64.dp)
                .align(Alignment.BottomCenter)
                .offset(y = 14.dp)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 18.dp, bottomEnd = 18.dp))
                .background(
                  Brush.verticalGradient(listOf(Color(0xFFB91C1C), Color(0xFF7F1D1D), Color(0xFF450A0A)))
                )
                .border(
                  2.5.dp,
                  Brush.linearGradient(listOf(Color(0xFFFFF59D), Color(0xFFF59E0B), Color(0xFFD97706))),
                  RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
                )
            )
            // Gold Circular Throne Avatar Frame
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(106.dp)
                .clip(CircleShape)
                .background(
                  Brush.sweepGradient(listOf(Color(0xFFFFF59D), Color(0xFFD97706), Color(0xFFFDE047), Color(0xFFB45309), Color(0xFFFFF59D)))
                )
                .border(3.dp, Color(0xFFFFF59D), CircleShape)
                .padding(5.dp)
            ) {
              UserAvatar(
                photoUrl = entry.avatarUrl,
                frameUrl = config.top1FrameUrl.ifBlank { entry.frameUrl },
                equippedFrameId = entry.equippedFrameId,
                size = 94.dp,
                onClick = { onEntryClick(entry) }
              )
            }
            // Gold "1" Medallion at Bottom Rim
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .offset(y = 6.dp)
                .size(28.dp)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color(0xFFFFF59D), Color(0xFFD97706))))
                .border(1.5.dp, Color(0xFF451A03), CircleShape)
            ) {
              Text("1", color = Color(0xFF3E1B00), fontWeight = FontWeight.Black, fontSize = 14.sp)
            }
          }

          Spacer(modifier = Modifier.height(14.dp))

          Text(
            text = entry.title,
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 14.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
          )

          if (isRoom) {
            Text(
              text = "ID ${entry.numericId} • 👥${entry.liveParticipantCount}",
              color = Color(0xFFFEF08A),
              fontSize = 10.sp,
              maxLines = 1
            )
          } else if (config.showLevelBadge) {
            Spacer(modifier = Modifier.height(2.dp))
            when (rankingType) {
              RankingType.WEALTH -> WealthLevelBadge(level = entry.level, compact = true)
              RankingType.CHARM -> CharmLevelBadge(level = entry.level, compact = true)
              else -> LevelBadge(level = entry.level)
            }
          }

          Spacer(modifier = Modifier.height(4.dp))
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color(0xDD5C0A0A),
            border = BorderStroke(1.3.dp, Color(0xFFFFD54F))
          ) {
            Text(
              text = "${formatScoreCompact(entry.score)} $categoryEmoji",
              color = Color(0xFFFFF59D),
              fontWeight = FontWeight.Black,
              fontSize = 13.sp,
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 3.dp)
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(4.dp))

      // TOP 2 (Left — Teal Gold Shield) & TOP 3 (Right — Burgundy/Bronze Gold Shield) (Image 2)
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 4.dp)
      ) {
        Box(modifier = Modifier.weight(1f)) {
          top2?.let {
            Image2ShieldCard(
              entry = it,
              rank = 2,
              rankingType = rankingType,
              config = config,
              categoryEmoji = categoryEmoji,
              isRoom = isRoom,
              shieldColors = listOf(Color(0xFF0F5060), Color(0xFF0A3744), Color(0xFF061E26)),
              customFrameUrl = config.top2FrameUrl,
              onClick = { onEntryClick(it) }
            )
          }
        }
        Box(modifier = Modifier.weight(1f)) {
          top3?.let {
            Image2ShieldCard(
              entry = it,
              rank = 3,
              rankingType = rankingType,
              config = config,
              categoryEmoji = categoryEmoji,
              isRoom = isRoom,
              shieldColors = listOf(Color(0xFF6B2810), Color(0xFF471A0A), Color(0xFF280D04)),
              customFrameUrl = config.top3FrameUrl,
              onClick = { onEntryClick(it) }
            )
          }
        }
      }
    }
  }
}

@Composable
private fun Image2ShieldCard(
  entry: PremiumRankDisplayEntry,
  rank: Int,
  rankingType: RankingType,
  config: RankingSystemConfig,
  categoryEmoji: String,
  isRoom: Boolean,
  shieldColors: List<Color>,
  customFrameUrl: String,
  onClick: () -> Unit
) {
  val goldBorder = Brush.linearGradient(listOf(Color(0xFFFFF59D), Color(0xFFD97706), Color(0xFFFDE047)))
  Surface(
    shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 28.dp, bottomEnd = 28.dp),
    color = Color.Transparent,
    border = BorderStroke(2.2.dp, goldBorder),
    shadowElevation = 6.dp,
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 28.dp, bottomEnd = 28.dp))
      .background(Brush.verticalGradient(shieldColors))
      .clickable(onClick = onClick)
      .testTag("premium_podium_rank_$rank")
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp, vertical = 12.dp)
    ) {
      Box(contentAlignment = Alignment.BottomCenter) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(goldBorder)
            .padding(3.5.dp)
        ) {
          UserAvatar(
            photoUrl = entry.avatarUrl,
            frameUrl = customFrameUrl.ifBlank { entry.frameUrl },
            equippedFrameId = entry.equippedFrameId,
            size = 64.dp,
            onClick = onClick
          )
        }
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .offset(y = 5.dp)
            .size(24.dp)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFFFFF59D), Color(0xFFD97706))))
            .border(1.2.dp, Color(0xFF3E1B00), CircleShape)
        ) {
          Text("$rank", color = Color(0xFF3E1B00), fontWeight = FontWeight.Black, fontSize = 12.sp)
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      Text(
        text = entry.title,
        color = Color.White,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 12.5.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center
      )

      Spacer(modifier = Modifier.height(3.dp))

      if (isRoom) {
        Text(
          text = "ID ${entry.numericId} • 👥${entry.liveParticipantCount}",
          color = Color(0xFFFEF08A),
          fontSize = 9.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      } else if (config.showLevelBadge) {
        when (rankingType) {
          RankingType.WEALTH -> WealthLevelBadge(level = entry.level, compact = true)
          RankingType.CHARM -> CharmLevelBadge(level = entry.level, compact = true)
          else -> LevelBadge(level = entry.level)
        }
      }

      Spacer(modifier = Modifier.height(5.dp))

      Text(
        text = "${formatScoreCompact(entry.score)} $categoryEmoji",
        color = Color(0xFFFFF59D),
        fontWeight = FontWeight.Black,
        fontSize = 12.5.sp,
        maxLines = 1
      )
    }
  }
}

@Composable
private fun PremiumRankListCard(
  entry: PremiumRankDisplayEntry,
  rankingType: RankingType,
  config: RankingSystemConfig,
  accentColor: Color,
  categoryEmoji: String,
  isRoom: Boolean,
  onClick: () -> Unit
) {
  // Exact Image 2 Dark Bronze / Gold-Bordered Horizontal Card
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = Color.Transparent,
    border = BorderStroke(
      1.5.dp,
      Brush.horizontalGradient(listOf(Color(0xFFFDE047), Color(0xFFB45309), Color(0xFFFDE047)))
    ),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(10.dp))
      .background(
        Brush.verticalGradient(listOf(Color(0xEE36210C), Color(0xEE221407), Color(0xEE180D04)))
      )
      .clickable(onClick = onClick)
      .testTag("premium_rank_row_${entry.rank}")
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
      // Rank Number
      Text(
        text = "${entry.rank}",
        color = Color(0xFFFEF08A),
        fontWeight = FontWeight.Black,
        fontSize = 15.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.widthIn(min = 24.dp)
      )

      Box(
        modifier = Modifier
          .size(48.dp)
          .clip(CircleShape)
          .border(1.5.dp, Color(0xFFFDE047), CircleShape)
          .padding(2.dp)
      ) {
        UserAvatar(
          photoUrl = entry.avatarUrl,
          frameUrl = entry.frameUrl,
          equippedFrameId = entry.equippedFrameId,
          size = 44.dp,
          onClick = onClick
        )
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
          Text(
            text = entry.title,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 13.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
          )
          if (!isRoom && config.showCountryFlag && entry.countryFlag.isNotBlank()) {
            Text(text = entry.countryFlag, fontSize = 12.sp)
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          if (isRoom) {
            Icon(Icons.Default.Groups, contentDescription = null, tint = Color(0xFFFEF08A), modifier = Modifier.size(13.dp))
            Text(
              text = "${entry.liveParticipantCount} live • Room ${entry.numericId}",
              color = Color(0xFFFDE68A),
              fontSize = 10.5.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          } else {
            if (config.showVipBadge && entry.vipLevel in 1..7) {
              VipBadgePill(vipLevel = entry.vipLevel, compact = true)
            }
            if (config.showLevelBadge) {
              when (rankingType) {
                RankingType.WEALTH -> WealthLevelBadge(level = entry.level, compact = true)
                RankingType.CHARM -> CharmLevelBadge(level = entry.level, compact = true)
                else -> LevelBadge(level = entry.level)
              }
            }
          }
        }
      }

      Column(horizontalAlignment = Alignment.End) {
        Text(
          text = "${formatScoreCompact(entry.score)} $categoryEmoji",
          color = Color(0xFFFFE082),
          fontWeight = FontWeight.Black,
          fontSize = 13.sp,
          maxLines = 1
        )
        if (entry.subtitle.isNotBlank()) {
          Text(
            text = entry.subtitle,
            color = Color(0xFFD6B98C),
            fontSize = 9.5.sp,
            maxLines = 1
          )
        }
      }
    }
  }
}

private fun DrawScope.drawRoyalThroneWingsAndLions(centerX: Float, topY: Float, spanWidth: Float) {
  val gold = Color(0xFFFFD54F)
  val amber = Color(0xFFF59E0B)
  val wingSpan = spanWidth * 0.48f
  val wingY = topY + 62f

  // Sweeping Golden Wings (Left & Right) around Top 1 Throne
  listOf(-1f, 1f).forEach { side ->
    for (feather in 0 until 4) {
      val fOffset = feather * 14f
      val path = Path().apply {
        moveTo(centerX + side * 44f, wingY + fOffset * 0.6f)
        quadraticBezierTo(
          centerX + side * (wingSpan * 0.62f),
          wingY - 38f + fOffset * 1.1f,
          centerX + side * (wingSpan - feather * 20f),
          wingY - 10f + fOffset * 1.4f
        )
        quadraticBezierTo(
          centerX + side * (wingSpan * 0.55f),
          wingY + 14f + fOffset * 1.0f,
          centerX + side * 46f,
          wingY + 12f + fOffset * 0.7f
        )
        close()
      }
      drawPath(
        path = path,
        brush = Brush.horizontalGradient(
          listOf(gold.copy(alpha = 0.55f - feather * 0.08f), amber.copy(alpha = 0.22f))
        )
      )
      drawPath(
        path = path,
        color = gold.copy(alpha = 0.45f),
        style = Stroke(width = 1.2f)
      )
    }

    // Heraldic Golden Lion Crest silhouettes flanking the throne base
    val lionX = centerX + side * (spanWidth * 0.31f)
    val lionY = topY + 150f
    drawCircle(color = amber.copy(alpha = 0.30f), radius = 17f, center = Offset(lionX, lionY))
    drawCircle(color = gold.copy(alpha = 0.55f), radius = 10f, center = Offset(lionX, lionY))
    drawRoundRect(
      color = gold.copy(alpha = 0.35f),
      topLeft = Offset(lionX - 8f, lionY + 10f),
      size = Size(16f, 22f),
      cornerRadius = CornerRadius(6f, 6f)
    )
  }

  // Royal Golden Throne Arch framing Top 1
  val archPath = Path().apply {
    moveTo(centerX - 68f, topY + 135f)
    lineTo(centerX - 62f, topY + 26f)
    quadraticBezierTo(centerX, topY - 22f, centerX + 62f, topY + 26f)
    lineTo(centerX + 68f, topY + 135f)
  }
  drawPath(
    path = archPath,
    color = gold.copy(alpha = 0.42f),
    style = Stroke(width = 3.2f)
  )
}

fun formatScoreCompact(score: Long): String = when {
  score >= 1_000_000_000L -> String.format("%.2fB", score / 1_000_000_000.0)
  score >= 1_000_000L -> String.format("%.2fM", score / 1_000_000.0)
  score >= 1_000L -> String.format("%.1fK", score / 1_000.0)
  else -> score.toString()
}
