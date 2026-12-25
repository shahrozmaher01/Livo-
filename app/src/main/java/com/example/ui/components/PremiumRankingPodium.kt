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
        RankingPeriod.DAILY -> "DAILY"
        RankingPeriod.WEEKLY -> "WEEKLY"
        RankingPeriod.MONTHLY -> "MONTHLY"
        RankingPeriod.ALL_TIME -> "ALL TIME"
      }
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.Transparent,
        border = BorderStroke(
          width = if (isSelected) 1.5.dp else 0.9.dp,
          color = if (isSelected) accentColor else Color.White.copy(alpha = 0.25f)
        ),
        shadowElevation = if (isSelected) 8.dp else 0.dp,
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 48.dp)
          .clip(RoundedCornerShape(999.dp))
          .background(
            if (isSelected) {
              Brush.horizontalGradient(
                listOf(Color(0xFFF59E0B), accentColor, Color(0xFFF59E0B))
              )
            } else {
              Brush.horizontalGradient(
                listOf(Color(0x55120A24), Color(0x551E1038))
              )
            }
          )
          .clickable { onSelectPeriod(period) }
          .testTag("premium_rank_period_${period.name.lowercase()}")
      ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
          Text(
            text = label,
            color = if (isSelected) Color(0xFF2B1400) else Color(0xFFE2E8F0),
            fontWeight = FontWeight.ExtraBold,
            fontSize = 11.5.sp,
            letterSpacing = 0.8.sp,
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
      .clip(RoundedCornerShape(22.dp))
      .background(
        Brush.verticalGradient(
          listOf(Color(0xFF2D1706), Color(0xFF1A0D2E), Color(0xFF0B0516))
        )
      )
      .border(1.2.dp, Color(0x88FFD54F), RoundedCornerShape(22.dp))
      .padding(top = 10.dp, bottom = 14.dp, start = 6.dp, end = 6.dp)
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

    // Royal golden spotlight, wings, throne arch & heraldic lions drawn natively
    Canvas(modifier = Modifier.matchParentSize()) {
      val cx = size.width / 2f
      if (config.glowEffectsEnabled) {
        drawCircle(
          brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFD54F).copy(alpha = glowAlpha), Color.Transparent),
            center = Offset(cx, size.height * 0.30f),
            radius = size.minDimension * 0.85f
          ),
          radius = size.minDimension * 0.85f,
          center = Offset(cx, size.height * 0.30f)
        )
      }
      drawRoyalThroneWingsAndLions(centerX = cx, topY = size.height * 0.08f, spanWidth = size.width * 0.72f)
    }

    Row(
      verticalAlignment = Alignment.Bottom,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(top = 14.dp)
    ) {
      // TOP 2 (Left — Silver / Gold)
      Box(modifier = Modifier.weight(1f)) {
        top2?.let {
          PodiumSpotColumn(
            entry = it,
            rank = 2,
            rankingType = rankingType,
            config = config,
            categoryEmoji = categoryEmoji,
            isRoom = isRoom,
            avatarSize = 58.dp,
            pedestalHeight = 52.dp,
            ringColors = listOf(Color(0xFFF1F5F9), Color(0xFFFFD54F), Color(0xFF94A3B8)),
            pedestalColors = listOf(Color(0xFF64748B), Color(0xFF334155), Color(0xFF1E293B)),
            badgeLabel = "#2",
            customFrameUrl = config.top2FrameUrl,
            onClick = { onEntryClick(it) }
          )
        }
      }

      // TOP 1 (Center — Royal Golden Throne, Largest)
      Box(modifier = Modifier.weight(1.24f)) {
        top1?.let {
          PodiumSpotColumn(
            entry = it,
            rank = 1,
            rankingType = rankingType,
            config = config,
            categoryEmoji = categoryEmoji,
            isRoom = isRoom,
            avatarSize = 80.dp,
            pedestalHeight = 76.dp,
            ringColors = listOf(Color(0xFFFFF59D), Color(0xFFFFB300), Color(0xFFFFE082)),
            pedestalColors = listOf(Color(0xFFB45309), Color(0xFF78350F), Color(0xFF451A03)),
            badgeLabel = "👑 #1",
            customFrameUrl = config.top1FrameUrl,
            isFirst = true,
            onClick = { onEntryClick(it) }
          )
        }
      }

      // TOP 3 (Right — Bronze / Gold)
      Box(modifier = Modifier.weight(1f)) {
        top3?.let {
          PodiumSpotColumn(
            entry = it,
            rank = 3,
            rankingType = rankingType,
            config = config,
            categoryEmoji = categoryEmoji,
            isRoom = isRoom,
            avatarSize = 56.dp,
            pedestalHeight = 42.dp,
            ringColors = listOf(Color(0xFFFDBA74), Color(0xFFD97706), Color(0xFF92400E)),
            pedestalColors = listOf(Color(0xFF92400E), Color(0xFF78350F), Color(0xFF3B1A06)),
            badgeLabel = "#3",
            customFrameUrl = config.top3FrameUrl,
            onClick = { onEntryClick(it) }
          )
        }
      }
    }
  }
}

@Composable
private fun PodiumSpotColumn(
  entry: PremiumRankDisplayEntry,
  rank: Int,
  rankingType: RankingType,
  config: RankingSystemConfig,
  categoryEmoji: String,
  isRoom: Boolean,
  avatarSize: Dp,
  pedestalHeight: Dp,
  ringColors: List<Color>,
  pedestalColors: List<Color>,
  badgeLabel: String,
  customFrameUrl: String,
  isFirst: Boolean = false,
  onClick: () -> Unit
) {
  val frameBrush = Brush.linearGradient(ringColors)
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onClick)
      .testTag("premium_podium_rank_$rank")
  ) {
    // Crown/Rank crest above avatar
    Surface(
      shape = RoundedCornerShape(999.dp),
      color = Color.Transparent,
      border = BorderStroke(1.dp, ringColors.first()),
      modifier = Modifier
        .background(
          Brush.horizontalGradient(ringColors.take(2)),
          RoundedCornerShape(999.dp)
        )
    ) {
      Text(
        text = badgeLabel,
        color = Color(0xFF261200),
        fontWeight = FontWeight.ExtraBold,
        fontSize = if (isFirst) 11.5.sp else 10.sp,
        modifier = Modifier.padding(horizontal = if (isFirst) 10.dp else 7.dp, vertical = 2.dp)
      )
    }

    Spacer(modifier = Modifier.height(4.dp))

    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(avatarSize + if (isFirst) 10.dp else 7.dp)
        .clip(CircleShape)
        .border(if (isFirst) 3.5.dp else 2.5.dp, frameBrush, CircleShape)
        .padding(if (isFirst) 4.dp else 3.dp)
    ) {
      UserAvatar(
        photoUrl = entry.avatarUrl,
        frameUrl = customFrameUrl.ifBlank { entry.frameUrl },
        equippedFrameId = entry.equippedFrameId,
        size = avatarSize,
        onClick = onClick
      )
    }

    Spacer(modifier = Modifier.height(4.dp))

    Text(
      text = entry.title,
      color = Color.White,
      fontWeight = FontWeight.ExtraBold,
      fontSize = if (isFirst) 12.5.sp else 10.5.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = TextAlign.Center,
      modifier = Modifier.padding(horizontal = 2.dp)
    )

    if (isRoom) {
      Text(
        text = "ID ${entry.numericId} • 👥${entry.liveParticipantCount}",
        color = Color(0xFFD1FAE5),
        fontSize = 8.5.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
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

    // Golden/Silver/Bronze Pedestal Block
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .fillMaxWidth()
        .height(pedestalHeight)
        .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 6.dp, bottomEnd = 6.dp))
        .background(Brush.verticalGradient(pedestalColors))
        .border(
          1.2.dp,
          frameBrush,
          RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
        )
        .padding(horizontal = 4.dp)
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
          text = "TOP $rank",
          color = ringColors.first(),
          fontWeight = FontWeight.ExtraBold,
          fontSize = if (isFirst) 11.5.sp else 9.5.sp,
          letterSpacing = 0.6.sp
        )
        Text(
          text = "$categoryEmoji ${formatScoreCompact(entry.score)}",
          color = Color.White,
          fontWeight = FontWeight.ExtraBold,
          fontSize = if (isFirst) 11.sp else 9.5.sp,
          maxLines = 1
        )
        if (isRoom && entry.ownerName.isNotBlank()) {
          Text(
            text = entry.ownerName,
            color = Color(0xFFE2E8F0),
            fontSize = 8.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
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
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = Color(0xE6140A26),
    border = BorderStroke(1.dp, Color(0x88FFD54F)),
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .testTag("premium_rank_row_${entry.rank}")
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier
        .background(
          Brush.horizontalGradient(
            listOf(Color(0x33FFD54F), Color.Transparent, Color(0x22F59E0B))
          )
        )
        .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
      // Rank Number Crest
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(34.dp)
          .clip(CircleShape)
          .background(Color(0x33FFD54F))
          .border(1.dp, accentColor.copy(alpha = 0.6f), CircleShape)
      ) {
        Text(
          text = "${entry.rank}",
          color = accentColor,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 13.sp
        )
      }

      UserAvatar(
        photoUrl = entry.avatarUrl,
        frameUrl = entry.frameUrl,
        equippedFrameId = entry.equippedFrameId,
        size = 46.dp,
        onClick = onClick
      )

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
          if (!isRoom && config.showVipBadge && entry.vipLevel in 1..7) {
            VipBadgePill(vipLevel = entry.vipLevel, compact = true)
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          if (isRoom) {
            Icon(Icons.Default.Groups, contentDescription = null, tint = Color(0xFF6EE7B7), modifier = Modifier.size(13.dp))
            Text(
              text = "${entry.liveParticipantCount} live • Room ${entry.numericId}" +
                if (entry.ownerName.isNotBlank()) " • ${entry.ownerName}" else "",
              color = Color(0xFFD1FAE5),
              fontSize = 10.5.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          } else {
            if (config.showLevelBadge) {
              when (rankingType) {
                RankingType.WEALTH -> WealthLevelBadge(level = entry.level, compact = true)
                RankingType.CHARM -> CharmLevelBadge(level = entry.level, compact = true)
                else -> LevelBadge(level = entry.level)
              }
            }
            Text(
              text = "ID: ${entry.numericId}",
              color = Color(0xFFCBD5E1),
              fontSize = 10.5.sp,
              maxLines = 1
            )
          }
        }
      }

      Column(horizontalAlignment = Alignment.End) {
        Text(
          text = "$categoryEmoji ${String.format("%,d", entry.score)}",
          color = accentColor,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 12.5.sp,
          maxLines = 1
        )
        if (entry.subtitle.isNotBlank()) {
          Text(
            text = entry.subtitle,
            color = Color(0xFF94A3B8),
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
