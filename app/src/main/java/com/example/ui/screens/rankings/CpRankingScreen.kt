package com.example.ui.screens.rankings

import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.data.model.isSuperOfficialAdmin
import com.example.data.repository.CpRankedPair
import com.example.data.repository.CpRankingRepository
import com.example.data.repository.CpRankingTab
import com.example.data.repository.CpRewardHistoryEntry
import com.example.data.repository.LivoRepository
import com.example.ui.components.AnimatedCosmeticImage
import com.example.ui.components.CpLevelBadge
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatScoreCompact
import kotlinx.coroutines.launch
import kotlin.math.sin

/**
 * Royal Purple & Pink CP Couple Ranking View:
 * - Royal staircase Canvas backdrop + glowing heart particle accents
 * - YESTERDAY | TODAY | REWARDS tabs
 * - TOP 1 center largest couple with twin side-by-side real partner DPs inside winged gold/pink frames
 * - TOP 2 (left) & TOP 3 (right) couples underneath with paired real DPs
 * - Rank 4+ couple cards (never split partners, never duplicate a pair)
 * - Strictly real accepted CP records & completed gift transactions (zero demo couples)
 */
@Composable
fun CpRankingContent(
  repository: LivoRepository,
  onOpenUserProfile: (UserEntity) -> Unit,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val settings by repository.cpRanking.settings.collectAsState()
  val rewardHistory by repository.cpRanking.rewardHistory.collectAsState()

  val allUsers by repository.observeAllUsers().collectAsState(initial = emptyList())
  val usersById = remember(allUsers) { allUsers.associateBy { it.id } }
  val couples by repository.coupleAndMentions.observeTopCouples().collectAsState(initial = emptyList())
  val allGiftTxs by repository.observeAllGiftTransactions().collectAsState(initial = emptyList())

  val enabledTabs = remember(settings) {
    buildList {
      if (settings.yesterdayTabEnabled) add(CpRankingTab.YESTERDAY)
      if (settings.todayTabEnabled) add(CpRankingTab.TODAY)
      if (settings.rewardsTabEnabled) add(CpRankingTab.REWARDS)
    }.ifEmpty { listOf(CpRankingTab.TODAY) }
  }
  var selectedTab by remember(enabledTabs) {
    mutableStateOf(
      if (CpRankingTab.TODAY in enabledTabs) CpRankingTab.TODAY else enabledTabs.first()
    )
  }

  val todayPairs = remember(couples, allGiftTxs, usersById, settings) {
    CpRankingRepository.computePairedRankings(
      couples = couples,
      giftTransactions = allGiftTxs,
      usersById = usersById,
      settings = settings,
      isYesterday = false
    )
  }
  val yesterdayPairs = remember(couples, allGiftTxs, usersById, settings) {
    CpRankingRepository.computePairedRankings(
      couples = couples,
      giftTransactions = allGiftTxs,
      usersById = usersById,
      settings = settings,
      isYesterday = true
    )
  }

  val openPartner: (String) -> Unit = { uid ->
    usersById[uid]?.let(onOpenUserProfile) ?: scope.launch {
      repository.getUserById(uid)?.let(onOpenUserProfile)
    }
  }

  val canDistribute = currentUser?.let {
    it.isSuperOfficialAdmin() || it.role == UserRole.OFFICIAL || it.role == UserRole.SUPER_ADMIN
  } == true

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          listOf(Color(0xFF4C1158), Color(0xFF28083B), Color(0xFF12041E))
        )
      )
      .testTag("cp_ranking_screen")
  ) {
    if (settings.backgroundUrl.isNotBlank()) {
      AnimatedCosmeticImage(
        mediaUrl = settings.backgroundUrl,
        contentDescription = "CP Ranking Backdrop",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )
    }

    Column(modifier = Modifier.fillMaxSize()) {
      // YESTERDAY | TODAY | REWARDS tabs
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 8.dp)
      ) {
        enabledTabs.forEach { tab ->
          val sel = selectedTab == tab
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color.Transparent,
            border = BorderStroke(
              width = if (sel) 1.5.dp else 0.9.dp,
              color = if (sel) Color(0xFFFDE047) else Color(0x88F9A8D4)
            ),
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(999.dp))
              .background(
                if (sel) Brush.horizontalGradient(listOf(Color(0xFFEC4899), Color(0xFFF472B6), Color(0xFFDB2777)))
                else Brush.horizontalGradient(listOf(Color(0x552E1042), Color(0x551F0730)))
              )
              .clickable { selectedTab = tab }
              .testTag("cp_ranking_tab_${tab.key}")
          ) {
            Box(contentAlignment = Alignment.Center) {
              Text(
                text = tab.label,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 11.5.sp,
                letterSpacing = 0.7.sp
              )
            }
          }
        }
      }

      if (!settings.cpRankingEnabled) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(32.dp)) {
          Text(
            "CP Ranking is temporarily disabled by Official management.",
            color = Color(0xFFFBCFE8),
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
          )
        }
        return@Column
      }

      when (selectedTab) {
        CpRankingTab.REWARDS -> {
          CpRewardsShowcaseTab(
            tiers = settings.rewardTiers(),
            history = rewardHistory,
            canDistribute = canDistribute && yesterdayPairs.isNotEmpty(),
            onDistributeYesterday = {
              val pKey = CpRankingRepository.periodKeyFor(true, settings.resetUtcHour)
              scope.launch {
                val res = repository.distributeYesterdayCpRewards(yesterdayPairs, pKey)
                Toast.makeText(
                  context,
                  res.fold({ "Distributed CP rewards to $it couple(s)!" }, { it.message ?: "Error" }),
                  Toast.LENGTH_SHORT
                ).show()
              }
            }
          )
        }
        CpRankingTab.TODAY, CpRankingTab.YESTERDAY -> {
          val pairs = if (selectedTab == CpRankingTab.YESTERDAY) yesterdayPairs else todayPairs
          if (pairs.isEmpty()) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(32.dp)) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                  imageVector = Icons.Default.Favorite,
                  contentDescription = null,
                  tint = Color(0xFFF472B6).copy(alpha = 0.75f),
                  modifier = Modifier.size(62.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                  text = if (selectedTab == CpRankingTab.YESTERDAY) "No CP Activity Yesterday" else "No CP Couples Ranked Today",
                  color = Color.White,
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 16.sp,
                  textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = "Accepted CP couples sending gifts to each other appear here as paired winners.",
                  color = Color(0xFFFBCFE8),
                  fontSize = 12.5.sp,
                  textAlign = TextAlign.Center
                )
              }
            }
          } else {
            val top1 = pairs.getOrNull(0)
            val top2 = pairs.getOrNull(1)
            val top3 = pairs.getOrNull(2)
            val rest = pairs.drop(3)

            LazyColumn(
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier
                .fillMaxSize()
                .testTag("cp_ranking_list")
            ) {
              // ROYAL STAIRCASE TOP 3 COUPLE PODIUM
              item(key = "cp_royal_podium") {
                CpRoyalStaircasePodium(
                  top1 = top1,
                  top2 = top2,
                  top3 = top3,
                  top1FrameUrl = settings.top1FrameUrl,
                  top2FrameUrl = settings.top2FrameUrl,
                  top3FrameUrl = settings.top3FrameUrl,
                  onPartnerClick = openPartner
                )
              }

              // RANK 4+ PAIRED COUPLE CARDS
              items(rest, key = { "${selectedTab.key}_${it.pairId}" }) { pair ->
                CpRankedPairRowCard(
                  pair = pair,
                  onPartnerClick = openPartner
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun CpRoyalStaircasePodium(
  top1: CpRankedPair?,
  top2: CpRankedPair?,
  top3: CpRankedPair?,
  top1FrameUrl: String,
  top2FrameUrl: String,
  top3FrameUrl: String,
  onPartnerClick: (String) -> Unit
) {
  val infinite = rememberInfiniteTransition(label = "cp_hearts_glow")
  val drift by infinite.animateFloat(
    initialValue = 0f,
    targetValue = (2f * Math.PI).toFloat(),
    animationSpec = infiniteRepeatable(tween(4500, easing = LinearEasing)),
    label = "heart_drift"
  )
  val pulse by infinite.animateFloat(
    initialValue = 0.30f,
    targetValue = 0.58f,
    animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "cp_glow_pulse"
  )

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(22.dp))
      .background(
        Brush.verticalGradient(
          listOf(Color(0xFF6B1564), Color(0xFF3A0C4E), Color(0xFF1A052B))
        )
      )
      .border(1.3.dp, Color(0x99F9A8D4), RoundedCornerShape(22.dp))
      .padding(horizontal = 8.dp, vertical = 12.dp)
  ) {
    // Royal staircase & floating heart spotlight backdrop
    Canvas(modifier = Modifier.matchParentSize()) {
      val cx = size.width / 2f
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(Color(0xFFF472B6).copy(alpha = pulse), Color.Transparent),
          center = Offset(cx, size.height * 0.25f),
          radius = size.minDimension * 0.85f
        ),
        radius = size.minDimension * 0.85f,
        center = Offset(cx, size.height * 0.25f)
      )
      drawRoyalStaircase(cx)
      for (i in 0 until 8) {
        val x = size.width * (0.12f + i * 0.11f)
        val y = size.height * (0.15f + (i % 3) * 0.18f) + sin(drift + i) * 6f
        drawCircle(
          color = if (i % 2 == 0) Color(0xFFFDE047).copy(alpha = 0.55f) else Color(0xFFF472B6).copy(alpha = 0.65f),
          radius = if (i % 3 == 0) 5f else 3.2f,
          center = Offset(x, y)
        )
      }
    }

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.fillMaxWidth()
    ) {
      // TOP 1 COUPLE (Center, Largest — Twin Winged Golden/Pink Frames)
      top1?.let { pair ->
        CpCoupleSpotlightCard(
          pair = pair,
          avatarSize = 62.dp,
          frameUrl = top1FrameUrl,
          isTop1 = true,
          accentBrush = Brush.horizontalGradient(listOf(Color(0xFFFDE047), Color(0xFFF472B6), Color(0xFFFDE047))),
          onPartnerClick = onPartnerClick
        )
      }

      // TOP 2 (Left) & TOP 3 (Right) Beneath TOP 1
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        Box(modifier = Modifier.weight(1f)) {
          top2?.let { pair ->
            CpCoupleSpotlightCard(
              pair = pair,
              avatarSize = 44.dp,
              frameUrl = top2FrameUrl,
              isTop1 = false,
              accentBrush = Brush.horizontalGradient(listOf(Color(0xFFE2E8F0), Color(0xFFF9A8D4))),
              onPartnerClick = onPartnerClick
            )
          }
        }
        Box(modifier = Modifier.weight(1f)) {
          top3?.let { pair ->
            CpCoupleSpotlightCard(
              pair = pair,
              avatarSize = 44.dp,
              frameUrl = top3FrameUrl,
              isTop1 = false,
              accentBrush = Brush.horizontalGradient(listOf(Color(0xFFFDBA74), Color(0xFFF472B6))),
              onPartnerClick = onPartnerClick
            )
          }
        }
      }
    }
  }
}

@Composable
private fun CpCoupleSpotlightCard(
  pair: CpRankedPair,
  avatarSize: Dp,
  frameUrl: String,
  isTop1: Boolean,
  accentBrush: Brush,
  onPartnerClick: (String) -> Unit
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(18.dp))
      .background(if (isTop1) Color(0x993E0A48) else Color(0x88240736))
      .border(if (isTop1) 1.8.dp else 1.1.dp, accentBrush, RoundedCornerShape(18.dp))
      .padding(horizontal = 8.dp, vertical = if (isTop1) 12.dp else 9.dp)
      .testTag("cp_podium_rank_${pair.rank}")
  ) {
    Surface(
      shape = RoundedCornerShape(999.dp),
      color = Color.Transparent,
      border = BorderStroke(1.dp, Color(0xFFFDE047)),
      modifier = Modifier.background(accentBrush, RoundedCornerShape(999.dp))
    ) {
      Text(
        text = if (isTop1) "👑💖 TOP 1 COUPLE" else "💖 TOP ${pair.rank}",
        color = Color(0xFF280523),
        fontWeight = FontWeight.ExtraBold,
        fontSize = if (isTop1) 11.5.sp else 9.5.sp,
        modifier = Modifier.padding(horizontal = if (isTop1) 12.dp else 8.dp, vertical = 2.dp)
      )
    }

    Spacer(modifier = Modifier.height(8.dp))

    // Paired Partner Avatars Side-by-Side with Heart Connector
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center
    ) {
      PairedAvatarSlot(
        avatarUrl = pair.partner1Avatar,
        name = pair.partner1Name,
        miloId = pair.partner1MiloId,
        size = avatarSize,
        frameUrl = frameUrl,
        frameBrush = accentBrush,
        showId = isTop1,
        onClick = { onPartnerClick(pair.partner1Id) }
      )
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .padding(horizontal = if (isTop1) 6.dp else 2.dp)
          .size(if (isTop1) 30.dp else 20.dp)
          .clip(CircleShape)
          .background(Brush.radialGradient(listOf(Color(0xFFF43F5E), Color(0xFF9D174D))))
          .border(1.dp, Color(0xFFFDE047), CircleShape)
      ) {
        Icon(
          imageVector = Icons.Default.Favorite,
          contentDescription = "CP Heart",
          tint = Color.White,
          modifier = Modifier.size(if (isTop1) 16.dp else 11.dp)
        )
      }
      PairedAvatarSlot(
        avatarUrl = pair.partner2Avatar,
        name = pair.partner2Name,
        miloId = pair.partner2MiloId,
        size = avatarSize,
        frameUrl = frameUrl,
        frameBrush = accentBrush,
        showId = isTop1,
        onClick = { onPartnerClick(pair.partner2Id) }
      )
    }

    Spacer(modifier = Modifier.height(6.dp))

    // Glowing Heart Score Pill
    Surface(
      shape = RoundedCornerShape(999.dp),
      color = Color(0xCC4A0A40),
      border = BorderStroke(1.dp, Color(0xFFF472B6))
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
      ) {
        Icon(Icons.Default.Favorite, contentDescription = null, tint = Color(0xFFF472B6), modifier = Modifier.size(13.dp))
        Text(
          text = if (isTop1) "${String.format("%,d", pair.combinedScore)} CP" else formatScoreCompact(pair.combinedScore),
          color = Color(0xFFFDE047),
          fontWeight = FontWeight.ExtraBold,
          fontSize = if (isTop1) 12.sp else 10.5.sp
        )
      }
    }
  }
}

@Composable
private fun PairedAvatarSlot(
  avatarUrl: String,
  name: String,
  miloId: Long,
  size: Dp,
  frameUrl: String,
  frameBrush: Brush,
  showId: Boolean,
  onClick: () -> Unit
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier
      .widthIn(max = if (showId) 108.dp else 66.dp)
      .clickable(onClick = onClick)
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(size + 7.dp)
        .clip(CircleShape)
        .border(2.5.dp, frameBrush, CircleShape)
        .padding(3.dp)
    ) {
      UserAvatar(photoUrl = avatarUrl, frameUrl = frameUrl, size = size, onClick = onClick)
    }
    Spacer(modifier = Modifier.height(3.dp))
    Text(
      text = name,
      color = Color.White,
      fontWeight = FontWeight.Bold,
      fontSize = if (showId) 11.5.sp else 9.5.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = TextAlign.Center
    )
    if (showId && miloId > 0L) {
      Text(
        text = "ID: $miloId",
        color = Color(0xFFFBCFE8),
        fontSize = 9.sp,
        maxLines = 1
      )
    }
  }
}

@Composable
private fun CpRankedPairRowCard(
  pair: CpRankedPair,
  onPartnerClick: (String) -> Unit
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = Color(0xE626093A),
    border = BorderStroke(1.dp, Color(0x88F472B6)),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("cp_rank_row_${pair.rank}")
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(30.dp)
          .clip(CircleShape)
          .background(Color(0x44EC4899))
          .border(1.dp, Color(0xFFF472B6), CircleShape)
      ) {
        Text("${pair.rank}", color = Color(0xFFFDE047), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
      }

      UserAvatar(photoUrl = pair.partner1Avatar, size = 38.dp, onClick = { onPartnerClick(pair.partner1Id) })
      Icon(Icons.Default.Favorite, contentDescription = null, tint = Color(0xFFF472B6), modifier = Modifier.size(16.dp))
      UserAvatar(photoUrl = pair.partner2Avatar, size = 38.dp, onClick = { onPartnerClick(pair.partner2Id) })

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "${pair.partner1Name} & ${pair.partner2Name}",
          color = Color.White,
          fontWeight = FontWeight.Bold,
          fontSize = 12.5.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          CpLevelBadge(cpLevel = pair.coupleLevel, compact = true)
          if (pair.isEnded) {
            Text("Ended", color = Color(0xFFFCA5A5), fontSize = 9.sp, fontWeight = FontWeight.Bold)
          }
        }
      }

      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Icon(Icons.Default.Favorite, contentDescription = null, tint = Color(0xFFF472B6), modifier = Modifier.size(14.dp))
        Text(
          text = formatScoreCompact(pair.combinedScore),
          color = Color(0xFFFDE047),
          fontWeight = FontWeight.ExtraBold,
          fontSize = 12.5.sp
        )
      }
    }
  }
}

@Composable
private fun CpRewardsShowcaseTab(
  tiers: List<com.example.data.repository.CpRewardTier>,
  history: List<CpRewardHistoryEntry>,
  canDistribute: Boolean,
  onDistributeYesterday: () -> Unit
) {
  LazyColumn(
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier.fillMaxSize().testTag("cp_rewards_tab")
  ) {
    item {
      Text("Daily CP Couple Rewards (Both Partners)", color = Color(0xFFFDE047), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
      Text("Every winning couple receives identical rewards credited safely to BOTH partner wallets.", color = Color(0xFFFBCFE8), fontSize = 11.5.sp)
    }

    items(tiers, key = { it.rankLabel }) { tier ->
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xCC2C0A42),
        border = BorderStroke(1.dp, Color(0x88F9A8D4)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.padding(14.dp)
        ) {
          Icon(Icons.Default.CardGiftcard, contentDescription = null, tint = Color(0xFFFDE047), modifier = Modifier.size(28.dp))
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(tier.rankLabel, color = Color(0xFFFDE047), fontWeight = FontWeight.ExtraBold, fontSize = 13.5.sp)
            Text(
              "🪙 ${String.format("%,d", tier.coinsPerPartner)} Coins each  •  💎 ${String.format("%,d", tier.diamondsPerPartner)} Diamonds each",
              color = Color.White,
              fontSize = 11.5.sp
            )
            if (tier.frameLabel.isNotBlank() || tier.giftLabel.isNotBlank()) {
              Text(
                listOf(tier.frameLabel, tier.giftLabel).filter { it.isNotBlank() }.joinToString(" + "),
                color = Color(0xFFF9A8D4),
                fontSize = 11.sp
              )
            }
          }
        }
      }
    }

    if (canDistribute) {
      item {
        Button(
          onClick = onDistributeYesterday,
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEC4899), contentColor = Color.White),
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("cp_distribute_rewards_btn")
        ) {
          Text("Distribute Yesterday's CP Rewards Now", fontWeight = FontWeight.ExtraBold)
        }
      }
    }

    item {
      Spacer(modifier = Modifier.height(6.dp))
      Text("Reward Payout History (${history.size})", color = Color(0xFFF9A8D4), fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }

    if (history.isEmpty()) {
      item {
        Text("No CP rewards have been distributed yet.", color = Color(0xFFCBD5E1), fontSize = 12.sp)
      }
    } else {
      items(history.take(30), key = { it.payoutKey }) { entry ->
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = Color(0xAA1E0730),
          border = BorderStroke(0.7.dp, Color(0x55F472B6)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(10.dp)) {
            Text(
              "TOP #${entry.rank} • ${entry.partner1Name} & ${entry.partner2Name} (${entry.periodKey})",
              color = Color.White,
              fontWeight = FontWeight.Bold,
              fontSize = 12.sp
            )
            Text(
              "Each received: ${String.format("%,d", entry.coinsEach)} Coins, ${String.format("%,d", entry.diamondsEach)} Diamonds" +
                if (entry.frameName.isNotBlank()) " + ${entry.frameName}" else "",
              color = Color(0xFFFDE047),
              fontSize = 10.5.sp
            )
          }
        }
      }
    }
  }
}

private fun DrawScope.drawRoyalStaircase(centerX: Float) {
  val stepCount = 5
  val baseTopY = size.height * 0.56f
  val stepH = 22f
  for (i in 0 until stepCount) {
    val w = size.width * (0.48f + i * 0.11f)
    val y = baseTopY + i * stepH
    drawRect(
      color = Color(0xFFEC4899).copy(alpha = 0.08f + i * 0.025f),
      topLeft = Offset(centerX - w / 2f, y),
      size = Size(w, stepH - 2f)
    )
    drawLine(
      color = Color(0xFFFDE047).copy(alpha = 0.25f),
      start = Offset(centerX - w / 2f, y),
      end = Offset(centerX + w / 2f, y),
      strokeWidth = 1.4f
    )
  }
  // Ornate arch behind Top 1 Couple
  val arch = Path().apply {
    moveTo(centerX - 108f, size.height * 0.44f)
    lineTo(centerX - 100f, size.height * 0.08f)
    quadraticBezierTo(centerX, size.height * -0.02f, centerX + 100f, size.height * 0.08f)
    lineTo(centerX + 108f, size.height * 0.44f)
  }
  drawPath(arch, color = Color(0xFFF9A8D4).copy(alpha = 0.32f), style = Stroke(width = 2.6f))
}
