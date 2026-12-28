package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.RankingPeriod
import com.example.data.model.RankingType
import com.example.data.repository.RankingSystemConfig

/** Exact cropped aspect ratio of R.drawable.img_rankings_throne_empty (896 x 948). */
private const val THRONE_PODIUM_ASPECT_RATIO = 896f / 948f

private val OvalPortraitShape = GenericShape { size, _ ->
  addOval(Rect(Offset.Zero, size))
}

/**
 * Unified row/podium model shared across main RankingsScreen AND in-room TopRoomLeaderboardDialog
 * so both surfaces render the exact same sharp golden throne podium, roaring lions, teal/bronze shields, and cards.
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
          width = if (isSelected) 1.5.dp else 0.dp,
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
                listOf(Color(0xFFC8962E), Color(0xFF8A6114), Color(0xFF563B0A))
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
 * Shared Premium Ranking View:
 * - Sharp unblurred Royal Golden Winged Throne (#1), roaring lions, teal shield (#2), and bronze shield (#3)
 * - Populates strictly real in-app users' DPs, usernames, real level badges, and real scores (zero demo data)
 * - Sleek dark-bronze gold-trimmed Rank 4+ rectangular cards displaying real user ID, VIP, and level badges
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

  val top1 = entries.getOrNull(0)
  val top2 = entries.getOrNull(1)
  val top3 = entries.getOrNull(2)
  val rest = entries.drop(3)

  LazyColumn(
    contentPadding = PaddingValues(bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = modifier
      .fillMaxSize()
      .testTag("premium_ranking_list")
  ) {
    // ALWAYS render the exact sharp ornate golden throne + lions + teal/bronze shields
    item(key = "royal_top3_podium") {
      RoyalThronePodiumScene(
        top1 = top1,
        top2 = top2,
        top3 = top3,
        rankingType = rankingType,
        config = config,
        categoryEmoji = categoryEmoji,
        isRoom = isRoom,
        onEntryClick = onEntryClick
      )
    }

    if (entries.isEmpty()) {
      item(key = "ranking_empty_banner") {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = Color(0xDD281607),
          border = BorderStroke(
            1.4.dp,
            Brush.horizontalGradient(listOf(Color(0xFFFDE047), Color(0xFFB45309), Color(0xFFFDE047)))
          ),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)
          ) {
            Text(
              text = emptyTitle,
              color = accentColor,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 14.sp,
              textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = emptyDescription,
              color = Color(0xFFE7D8B6),
              fontSize = 12.sp,
              textAlign = TextAlign.Center
            )
          }
        }
      }
    } else {
      // RANK 4+ GOLD-BORDERED RECTANGULAR CARDS (real users + IDs + VIP + Level + Score)
      items(rest, key = { "${rankingType.name}_${it.rank}_${it.entityId}" }) { entry ->
        Box(modifier = Modifier.padding(horizontal = 10.dp)) {
          PremiumRankListCard(
            entry = entry,
            rankingType = rankingType,
            config = config,
            categoryEmoji = categoryEmoji,
            isRoom = isRoom,
            onClick = { onEntryClick(entry) }
          )
        }
      }
    }
  }
}

@Composable
private fun RoyalThronePodiumScene(
  top1: PremiumRankDisplayEntry?,
  top2: PremiumRankDisplayEntry?,
  top3: PremiumRankDisplayEntry?,
  rankingType: RankingType,
  config: RankingSystemConfig,
  categoryEmoji: String,
  isRoom: Boolean,
  onEntryClick: (PremiumRankDisplayEntry) -> Unit
) {
  BoxWithConstraints(
    modifier = Modifier
      .fillMaxWidth()
      .aspectRatio(THRONE_PODIUM_ASPECT_RATIO)
  ) {
    val boxW = maxWidth
    val boxH = maxHeight

    // Exact sharp, demo-free golden throne + wings + roaring lions + teal/bronze shields
    Image(
      painter = painterResource(id = R.drawable.img_rankings_throne_empty),
      contentDescription = "Royal Ranking Podium",
      contentScale = ContentScale.FillBounds,
      modifier = Modifier.fillMaxSize()
    )

    // ─── #1 TOP CENTER (Red-Velvet Golden Throne) ───
    val r1W = boxW * 0.194f
    val r1H = boxH * 0.150f
    PodiumAvatarSlot(
      entry = top1,
      cx = 0.4989f,
      cy = 0.278f,
      slotW = r1W,
      slotH = r1H,
      boxW = boxW,
      boxH = boxH,
      bgColor = Color(0xFF2B2219),
      testTag = "premium_podium_rank_1",
      onEntryClick = onEntryClick
    )

    // #1 Real Name on red cushion
    val r1TextW = boxW * 0.44f
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .width(r1TextW)
        .offset(x = boxW * 0.50f - r1TextW / 2f, y = boxH * 0.415f)
        .then(if (top1 != null) Modifier.clickable { onEntryClick(top1) } else Modifier)
    ) {
      Text(
        text = top1?.title ?: "—",
        color = Color.White,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 13.5.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        style = TextStyle(
          shadow = Shadow(color = Color(0xEE2B0303), offset = Offset(0f, 1.5f), blurRadius = 4f)
        )
      )
    }

    // #1 Real Level Badge (or Room ID) right below name
    if (top1 != null) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .width(r1TextW)
          .offset(x = boxW * 0.50f - r1TextW / 2f, y = boxH * 0.464f)
      ) {
        if (isRoom) {
          Text(
            text = "ID ${top1.numericId} • 👥${top1.liveParticipantCount}",
            color = Color(0xFFFFF59D),
            fontWeight = FontWeight.Bold,
            fontSize = 9.5.sp,
            maxLines = 1
          )
        } else if (config.showLevelBadge) {
          when (rankingType) {
            RankingType.WEALTH -> WealthLevelBadge(level = top1.level, compact = true)
            RankingType.CHARM -> CharmLevelBadge(level = top1.level, compact = true)
            else -> LevelBadge(level = top1.level)
          }
        }
      }
    }

    // #1 Real Score inside the blank dark crimson gold-rimmed pill
    val p1W = boxW * 0.180f
    val p1H = boxH * 0.048f
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(width = p1W, height = p1H)
        .offset(x = boxW * 0.500f - p1W / 2f, y = boxH * 0.545f - p1H / 2f)
    ) {
      Text(
        text = if (top1 != null) "${formatScoreCompact(top1.score)} $categoryEmoji" else "—",
        color = Color(0xFFFFF59D),
        fontWeight = FontWeight.Black,
        fontSize = 11.5.sp,
        maxLines = 1,
        textAlign = TextAlign.Center
      )
    }

    // ─── #2 LEFT (Teal-Gold Shield) ───
    val shieldAvW = boxW * 0.164f
    val shieldAvH = boxH * 0.123f
    PodiumShieldContent(
      entry = top2,
      cx = 0.2640f,
      avatarCy = 0.6751f,
      slotW = shieldAvW,
      slotH = shieldAvH,
      boxW = boxW,
      boxH = boxH,
      avatarBg = Color(0xFF0A2A2D),
      rankingType = rankingType,
      config = config,
      categoryEmoji = categoryEmoji,
      isRoom = isRoom,
      testTag = "premium_podium_rank_2",
      onEntryClick = onEntryClick
    )

    // ─── #3 RIGHT (Bronze-Gold Shield) ───
    PodiumShieldContent(
      entry = top3,
      cx = 0.7494f,
      avatarCy = 0.6751f,
      slotW = shieldAvW,
      slotH = shieldAvH,
      boxW = boxW,
      boxH = boxH,
      avatarBg = Color(0xFF2E170A),
      rankingType = rankingType,
      config = config,
      categoryEmoji = categoryEmoji,
      isRoom = isRoom,
      testTag = "premium_podium_rank_3",
      onEntryClick = onEntryClick
    )

    // Soft bottom feather strip so podium blends seamlessly into the hall background
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(14.dp)
        .align(Alignment.BottomCenter)
        .background(
          Brush.verticalGradient(
            listOf(Color.Transparent, Color(0x88100802))
          )
        )
    )
  }
}

@Composable
private fun BoxScope.PodiumShieldContent(
  entry: PremiumRankDisplayEntry?,
  cx: Float,
  avatarCy: Float,
  slotW: Dp,
  slotH: Dp,
  boxW: Dp,
  boxH: Dp,
  avatarBg: Color,
  rankingType: RankingType,
  config: RankingSystemConfig,
  categoryEmoji: String,
  isRoom: Boolean,
  testTag: String,
  onEntryClick: (PremiumRankDisplayEntry) -> Unit
) {
  PodiumAvatarSlot(
    entry = entry,
    cx = cx,
    cy = avatarCy,
    slotW = slotW,
    slotH = slotH,
    boxW = boxW,
    boxH = boxH,
    bgColor = avatarBg,
    testTag = testTag,
    onEntryClick = onEntryClick
  )

  val panelW = boxW * 0.29f
  val baseModifier = Modifier
    .width(panelW)
    .offset(x = boxW * cx - panelW / 2f, y = boxH * 0.790f)
    .then(if (entry != null) Modifier.clickable { onEntryClick(entry) } else Modifier)

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(3.dp),
    modifier = baseModifier
  ) {
    Text(
      text = entry?.title ?: "—",
      color = Color.White,
      fontWeight = FontWeight.ExtraBold,
      fontSize = 11.5.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = TextAlign.Center,
      style = TextStyle(
        shadow = Shadow(color = Color(0xDD000000), offset = Offset(0f, 1.5f), blurRadius = 3f)
      )
    )

    if (entry != null) {
      if (isRoom) {
        Text(
          text = "ID ${entry.numericId}",
          color = Color(0xFFFEF08A),
          fontWeight = FontWeight.Bold,
          fontSize = 8.5.sp,
          maxLines = 1
        )
      } else if (config.showLevelBadge) {
        when (rankingType) {
          RankingType.WEALTH -> WealthLevelBadge(level = entry.level, compact = true)
          RankingType.CHARM -> CharmLevelBadge(level = entry.level, compact = true)
          else -> LevelBadge(level = entry.level)
        }
      }
    }

    Text(
      text = if (entry != null) "${formatScoreCompact(entry.score)} $categoryEmoji" else "—",
      color = Color(0xFFFFF59D),
      fontWeight = FontWeight.Black,
      fontSize = 11.sp,
      maxLines = 1,
      textAlign = TextAlign.Center
    )
  }
}

@Composable
private fun BoxScope.PodiumAvatarSlot(
  entry: PremiumRankDisplayEntry?,
  cx: Float,
  cy: Float,
  slotW: Dp,
  slotH: Dp,
  boxW: Dp,
  boxH: Dp,
  bgColor: Color,
  testTag: String,
  onEntryClick: (PremiumRankDisplayEntry) -> Unit
) {
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .size(width = slotW, height = slotH)
      .offset(
        x = boxW * cx - slotW / 2f,
        y = boxH * cy - slotH / 2f
      )
      .clip(OvalPortraitShape)
      .background(bgColor)
      .then(if (entry != null) Modifier.clickable { onEntryClick(entry) } else Modifier)
      .testTag(testTag)
  ) {
    if (entry != null) {
      LivoMediaImage(
        model = entry.avatarUrl,
        contentDescription = entry.title,
        contentScale = ContentScale.Crop,
        placeholderIcon = Icons.Default.Person,
        modifier = Modifier
          .fillMaxSize()
          .clip(OvalPortraitShape)
      )
    } else {
      Icon(
        imageVector = Icons.Default.Person,
        contentDescription = "Empty Rank Slot",
        tint = Color(0x66FDE68A),
        modifier = Modifier.size(slotW * 0.48f)
      )
    }
  }
}

@Composable
private fun PremiumRankListCard(
  entry: PremiumRankDisplayEntry,
  rankingType: RankingType,
  config: RankingSystemConfig,
  categoryEmoji: String,
  isRoom: Boolean,
  onClick: () -> Unit
) {
  // Exact Reference Image 1 Dark Bronze / Gold-Bordered Horizontal Card
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = Color.Transparent,
    border = BorderStroke(
      1.6.dp,
      Brush.horizontalGradient(listOf(Color(0xFFFDE047), Color(0xFFB45309), Color(0xFFFDE047)))
    ),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(8.dp))
      .background(
        Brush.verticalGradient(listOf(Color(0xF038210C), Color(0xF0241508), Color(0xF0170C03)))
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
        color = Color(0xFFFFF59D),
        fontWeight = FontWeight.Black,
        fontSize = 16.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.widthIn(min = 24.dp)
      )

      // Circular Real DP (fallback to clean Person icon — zero letter badges)
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(48.dp)
          .clip(CircleShape)
          .border(1.6.dp, Color(0xFFFDE047), CircleShape)
          .padding(2.dp)
          .clip(CircleShape)
          .background(Color(0xFF281608))
      ) {
        LivoMediaImage(
          model = entry.avatarUrl,
          contentDescription = entry.title,
          contentScale = ContentScale.Crop,
          placeholderIcon = Icons.Default.Person,
          modifier = Modifier.fillMaxSize().clip(CircleShape)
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
              text = "${entry.liveParticipantCount} live • ID ${entry.numericId}",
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
            if (entry.numericId > 0L) {
              Text(
                text = "ID ${entry.numericId}",
                color = Color(0xFFD6B98C),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
              )
            }
          }
        }
      }

      Column(horizontalAlignment = Alignment.End) {
        Text(
          text = "${formatScoreCompact(entry.score)} $categoryEmoji",
          color = Color(0xFFFFE082),
          fontWeight = FontWeight.Black,
          fontSize = 13.5.sp,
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

fun formatScoreCompact(score: Long): String = when {
  score >= 1_000_000_000L -> String.format("%.2fB", score / 1_000_000_000.0)
  score >= 1_000_000L -> String.format("%.2fM", score / 1_000_000.0)
  score >= 1_000L -> String.format("%.1fK", score / 1_000.0)
  else -> score.toString()
}
