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
import androidx.compose.foundation.Image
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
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
      .background(Color(0xFF28083B))
      .testTag("cp_ranking_screen")
  ) {
    if (settings.backgroundUrl.isNotBlank()) {
      AnimatedCosmeticImage(
        mediaUrl = settings.backgroundUrl,
        contentDescription = "CP Ranking Backdrop",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )
    } else {
      // Exact Image 1 Royal Purple Castle Window & Pink Rose Staircase Backdrop
      Image(
        painter = painterResource(id = R.drawable.bg_cp_ranking_palace),
        contentDescription = "Royal Palace Backdrop",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              listOf(
                Color(0x4428053B),
                Color(0x2228053B),
                Color(0x55220534),
                Color(0xAA190428)
              )
            )
          )
      )
    }

    Column(modifier = Modifier.fillMaxSize()) {
      // Image 1 Ornate Yesterday | Today | Rewards Tabs
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 10.dp)
      ) {
        enabledTabs.forEach { tab ->
          val sel = selectedTab == tab
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color.Transparent,
            border = BorderStroke(
              width = if (sel) 2.dp else 1.3.dp,
              brush = if (sel) {
                Brush.linearGradient(listOf(Color(0xFFFDE047), Color(0xFFF59E0B), Color(0xFFFEF08A)))
              } else {
                Brush.linearGradient(listOf(Color(0xFFE2E8F0), Color(0xFF94A3B8), Color(0xFFE2E8F0)))
              }
            ),
            shadowElevation = if (sel) 6.dp else 0.dp,
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(999.dp))
              .background(
                if (sel) Brush.verticalGradient(listOf(Color(0xFFD93870), Color(0xFF9D174D), Color(0xFF701A3C)))
                else Brush.verticalGradient(listOf(Color(0xCC6D5155), Color(0xCC4A353B), Color(0xCC3B282E)))
              )
              .clickable { selectedTab = tab }
              .testTag("cp_ranking_tab_${tab.key}")
          ) {
            Box(contentAlignment = Alignment.Center) {
              Text(
                text = tab.label.lowercase().replaceFirstChar { it.uppercase() },
                color = if (sel) Color(0xFFFEF08A) else Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp,
                letterSpacing = 0.4.sp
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
    initialValue = 0.25f,
    targetValue = 0.55f,
    animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "cp_glow_pulse"
  )

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 2.dp, vertical = 4.dp)
  ) {
    // Winged pink-silver-gold shimmer behind Top 1 couple (lets palace & rose staircase shine through!)
    Canvas(modifier = Modifier.matchParentSize()) {
      val cx = size.width / 2f
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(Color(0xFFF472B6).copy(alpha = pulse), Color.Transparent),
          center = Offset(cx, size.height * 0.26f),
          radius = size.minDimension * 0.65f
        ),
        radius = size.minDimension * 0.65f,
        center = Offset(cx, size.height * 0.26f)
      )
      drawCpTop1AngelWings(cx, size.height * 0.26f, size.width * 0.45f)
      for (i in 0 until 8) {
        val x = size.width * (0.10f + i * 0.11f)
        val y = size.height * (0.10f + (i % 3) * 0.20f) + sin(drift + i) * 5f
        drawCircle(
          color = if (i % 2 == 0) Color(0xFFFDE047).copy(alpha = 0.65f) else Color(0xFFFBCFE8).copy(alpha = 0.72f),
          radius = if (i % 3 == 0) 4.5f else 2.8f,
          center = Offset(x, y)
        )
      }
    }

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(14.dp),
      modifier = Modifier.fillMaxWidth()
    ) {
      // TOP 1 COUPLE — Huge Winged Golden-Silver Double Heart Frame (Image 1)
      top1?.let { pair ->
        CpCoupleSpotlightCard(
          pair = pair,
          avatarSize = 74.dp,
          frameUrl = top1FrameUrl,
          isTop1 = true,
          accentBrush = Brush.linearGradient(listOf(Color(0xFFFDE047), Color(0xFFF472B6), Color(0xFFE2E8F0), Color(0xFFFDE047))),
          onPartnerClick = onPartnerClick
        )
      }

      // TOP 2 (Left) & TOP 3 (Right) — Side-by-side Ornate Double Frames (Image 1)
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        Box(modifier = Modifier.weight(1f)) {
          top2?.let { pair ->
            CpCoupleSpotlightCard(
              pair = pair,
              avatarSize = 50.dp,
              frameUrl = top2FrameUrl,
              isTop1 = false,
              accentBrush = Brush.linearGradient(listOf(Color(0xFFF8FAFC), Color(0xFFFDE047), Color(0xFFF472B6))),
              onPartnerClick = onPartnerClick
            )
          }
        }
        Box(modifier = Modifier.weight(1f)) {
          top3?.let { pair ->
            CpCoupleSpotlightCard(
              pair = pair,
              avatarSize = 50.dp,
              frameUrl = top3FrameUrl,
              isTop1 = false,
              accentBrush = Brush.linearGradient(listOf(Color(0xFFFDBA74), Color(0xFFFDE047), Color(0xFFF472B6))),
              onPartnerClick = onPartnerClick
            )
          }
        }
      }
    }
  }
}

private fun DrawScope.drawCpTop1AngelWings(cx: Float, cy: Float, span: Float) {
  listOf(-1f, 1f).forEach { side ->
    for (f in 0 until 4) {
      val off = f * 16f
      val path = Path().apply {
        moveTo(cx + side * 66f, cy - 10f + off * 0.4f)
        quadraticBezierTo(
          cx + side * (span * 0.78f),
          cy - 72f + off * 1.1f,
          cx + side * (span - f * 18f),
          cy - 34f + off * 1.4f
        )
        quadraticBezierTo(
          cx + side * (span * 0.65f),
          cy + 8f + off * 1.0f,
          cx + side * 68f,
          cy + 14f + off * 0.6f
        )
        close()
      }
      drawPath(
        path = path,
        brush = Brush.horizontalGradient(
          listOf(Color(0xFFFCE7F3).copy(alpha = 0.78f - f * 0.12f), Color(0xFFF472B6).copy(alpha = 0.35f))
        )
      )
      drawPath(
        path = path,
        color = Color(0xFFFDE047).copy(alpha = 0.50f),
        style = Stroke(width = 1.2f)
      )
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
      .padding(horizontal = if (isTop1) 8.dp else 2.dp, vertical = 2.dp)
      .testTag("cp_podium_rank_${pair.rank}")
  ) {
    // Embossed gold "Top 1 / Top 2 / Top 3" title crest overlapping top of the twin frame
    Text(
      text = "Top ${pair.rank}",
      color = Color(0xFFFFE57F),
      fontWeight = FontWeight.Black,
      fontSize = if (isTop1) 20.sp else 13.5.sp,
      letterSpacing = 0.6.sp
    )

    Spacer(modifier = Modifier.height(if (isTop1) 2.dp else 1.dp))

    Box(contentAlignment = Alignment.BottomCenter) {
      // Twin Partner Avatars Flanking Pink Diamond Heart Jewel
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.padding(bottom = if (isTop1) 14.dp else 11.dp)
      ) {
        PairedAvatarOnly(
          avatarUrl = pair.partner1Avatar,
          size = avatarSize,
          frameUrl = frameUrl,
          frameBrush = accentBrush,
          isTop1 = isTop1,
          onClick = { onPartnerClick(pair.partner1Id) }
        )

        // Center faceted pink jewel heart
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .offset(y = 0.dp)
            .size(if (isTop1) 42.dp else 26.dp)
            .clip(CircleShape)
            .background(
              Brush.radialGradient(
                listOf(Color(0xFFFCE7F3), Color(0xFFEC4899), Color(0xFF9D174D))
              )
            )
            .border(if (isTop1) 2.dp else 1.4.dp, Color(0xFFFDE047), CircleShape)
        ) {
          Icon(
            imageVector = Icons.Default.Favorite,
            contentDescription = "CP Heart",
            tint = Color.White,
            modifier = Modifier.size(if (isTop1) 22.dp else 14.dp)
          )
        }

        PairedAvatarOnly(
          avatarUrl = pair.partner2Avatar,
          size = avatarSize,
          frameUrl = frameUrl,
          frameBrush = accentBrush,
          isTop1 = isTop1,
          onClick = { onPartnerClick(pair.partner2Id) }
        )
      }

      // Signature Image 1 Golden Heart Score Pill overlapping bottom of double frame
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.Transparent,
        border = BorderStroke(1.3.dp, Color(0xFFFEF08A)),
        shadowElevation = 5.dp,
        modifier = Modifier
          .background(
            Brush.horizontalGradient(listOf(Color(0xFFF59E0B), Color(0xFFFBBF24), Color(0xFFD97706))),
            RoundedCornerShape(999.dp)
          )
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier.padding(
            horizontal = if (isTop1) 18.dp else 10.dp,
            vertical = if (isTop1) 4.dp else 2.dp
          )
        ) {
          Text(
            text = if (isTop1) String.format("%,d", pair.combinedScore) else formatScoreCompact(pair.combinedScore),
            color = Color.White,
            fontWeight = FontWeight.Black,
            fontSize = if (isTop1) 13.sp else 10.5.sp
          )
          Icon(
            Icons.Default.Favorite,
            contentDescription = null,
            tint = Color(0xFFFF66B2),
            modifier = Modifier.size(if (isTop1) 15.dp else 11.dp)
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(5.dp))

    // Real Partner Names Side-by-Side Underneath (Zero Demo Names!)
    Row(
      horizontalArrangement = Arrangement.SpaceEvenly,
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = if (isTop1) 16.dp else 2.dp)
    ) {
      Text(
        text = pair.partner1Name,
        color = Color.White,
        fontWeight = FontWeight.ExtraBold,
        fontSize = if (isTop1) 13.sp else 10.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        modifier = Modifier
          .weight(1f)
          .clickable { onPartnerClick(pair.partner1Id) }
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = pair.partner2Name,
        color = Color.White,
        fontWeight = FontWeight.ExtraBold,
        fontSize = if (isTop1) 13.sp else 10.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        modifier = Modifier
          .weight(1f)
          .clickable { onPartnerClick(pair.partner2Id) }
      )
    }
  }
}

@Composable
private fun PairedAvatarOnly(
  avatarUrl: String,
  size: Dp,
  frameUrl: String,
  frameBrush: Brush,
  isTop1: Boolean,
  onClick: () -> Unit
) {
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .size(size + if (isTop1) 12.dp else 8.dp)
      .clip(CircleShape)
      .background(
        Brush.sweepGradient(
          listOf(Color(0xFFE2E8F0), Color(0xFFFDE047), Color(0xFFEC4899), Color(0xFFFDE047), Color(0xFFE2E8F0))
        )
      )
      .border(if (isTop1) 2.5.dp else 1.8.dp, frameBrush, CircleShape)
      .padding(if (isTop1) 4.dp else 3.dp)
      .clickable(onClick = onClick)
  ) {
    UserAvatar(photoUrl = avatarUrl, frameUrl = frameUrl, size = size, onClick = onClick)
  }
}

@Composable
private fun CpRankedPairRowCard(
  pair: CpRankedPair,
  onPartnerClick: (String) -> Unit
) {
  // Exact Image 1 Ornate Gold-Trimmed Purple Couple Card
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = Color.Transparent,
    border = BorderStroke(
      width = 1.8.dp,
      brush = Brush.horizontalGradient(listOf(Color(0xFFFDE047), Color(0xFFF472B6), Color(0xFFFDE047)))
    ),
    shadowElevation = 6.dp,
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(
        Brush.verticalGradient(listOf(Color(0xEE6A1B9A), Color(0xEE4A148C), Color(0xEE310A61)))
      )
      .testTag("cp_rank_row_${pair.rank}")
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
      // Rank number
      Text(
        text = "${pair.rank}",
        color = Color.White,
        fontWeight = FontWeight.Black,
        fontSize = 18.sp,
        modifier = Modifier.widthIn(min = 24.dp),
        textAlign = TextAlign.Center
      )

      // Partner 1 Avatar + Name
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
          .width(78.dp)
          .clickable { onPartnerClick(pair.partner1Id) }
      ) {
        Box(
          modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .border(1.8.dp, Color(0xFFFDE047), CircleShape)
            .padding(2.dp)
        ) {
          UserAvatar(photoUrl = pair.partner1Avatar, size = 44.dp, onClick = { onPartnerClick(pair.partner1Id) })
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
          text = pair.partner1Name,
          color = Color.White,
          fontWeight = FontWeight.Bold,
          fontSize = 11.5.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          textAlign = TextAlign.Center
        )
      }

      // Center Golden Heart Pill
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = Color.Transparent,
          border = BorderStroke(1.2.dp, Color(0xFFFEF08A)),
          modifier = Modifier.background(
            Brush.horizontalGradient(listOf(Color(0xFFF59E0B), Color(0xFFFBBF24), Color(0xFFD97706))),
            RoundedCornerShape(999.dp)
          )
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
          ) {
            Text(
              text = formatScoreCompact(pair.combinedScore),
              color = Color.White,
              fontWeight = FontWeight.Black,
              fontSize = 12.5.sp
            )
            Icon(
              Icons.Default.Favorite,
              contentDescription = null,
              tint = Color(0xFFFF66B2),
              modifier = Modifier.size(14.dp)
            )
          }
        }
        Spacer(modifier = Modifier.height(3.dp))
        CpLevelBadge(cpLevel = pair.coupleLevel, compact = true)
      }

      // Partner 2 Avatar + Name
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
          .width(78.dp)
          .clickable { onPartnerClick(pair.partner2Id) }
      ) {
        Box(
          modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .border(1.8.dp, Color(0xFFFDE047), CircleShape)
            .padding(2.dp)
        ) {
          UserAvatar(photoUrl = pair.partner2Avatar, size = 44.dp, onClick = { onPartnerClick(pair.partner2Id) })
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
          text = pair.partner2Name,
          color = Color.White,
          fontWeight = FontWeight.Bold,
          fontSize = 11.5.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          textAlign = TextAlign.Center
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
