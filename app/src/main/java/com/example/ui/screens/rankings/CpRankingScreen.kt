package com.example.ui.screens.rankings

import android.widget.Toast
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
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import com.example.ui.components.LivoMediaImage
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatScoreCompact
import kotlinx.coroutines.launch

/** Exact cropped aspect ratio of R.drawable.img_cp_podium_empty (896 x 828). */
private const val CP_PODIUM_ASPECT_RATIO = 896f / 828f

private val OvalAvatarShape = GenericShape { size, _ ->
  addOval(Rect(Offset.Zero, size))
}

private data class PodiumSlotCoords(
  val leftCx: Float,
  val leftCy: Float,
  val rightCx: Float,
  val rightCy: Float,
  val avatarWFrac: Float,
  val avatarHFrac: Float,
  val pillCx: Float,
  val pillCy: Float,
  val pillWFrac: Float,
  val pillHFrac: Float,
  val isTop1: Boolean
)

/** Pixel-measured frame coordinates on img_cp_podium_empty.jpg (896x828). */
private val TOP1_SLOT = PodiumSlotCoords(
  leftCx = 0.3158f,
  leftCy = 0.3671f,
  rightCx = 0.6786f,
  rightCy = 0.3678f,
  avatarWFrac = 0.184f,
  avatarHFrac = 0.186f,
  pillCx = 0.4989f,
  pillCy = 0.5042f,
  pillWFrac = 0.285f,
  pillHFrac = 0.048f,
  isTop1 = true
)

private val TOP2_SLOT = PodiumSlotCoords(
  leftCx = 0.1674f,
  leftCy = 0.8007f,
  rightCx = 0.3705f,
  rightCy = 0.8013f,
  avatarWFrac = 0.123f,
  avatarHFrac = 0.124f,
  pillCx = 0.2656f,
  pillCy = 0.8907f,
  pillWFrac = 0.205f,
  pillHFrac = 0.048f,
  isTop1 = false
)

private val TOP3_SLOT = PodiumSlotCoords(
  leftCx = 0.6250f,
  leftCy = 0.8013f,
  rightCx = 0.8281f,
  rightCy = 0.8013f,
  avatarWFrac = 0.123f,
  avatarHFrac = 0.124f,
  pillCx = 0.7243f,
  pillCy = 0.8907f,
  pillWFrac = 0.205f,
  pillHFrac = 0.048f,
  isTop1 = false
)

/**
 * Royal Purple & Pink CP Couple Ranking View:
 * - Sharp unblurred Royal Palace & Rose Staircase backdrop (zero demo faces/text)
 * - Ornate Yesterday | Today | Rewards tabs
 * - Exact ornate winged silver-gold-pink Top 1, Top 2, Top 3 double-heart frames
 *   populated strictly with real in-app users' DPs, real usernames, and real sending/CP scores
 * - Ornate gold-trimmed purple bottom rank cards for couples ranked below Top 3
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
    if (uid.isNotBlank()) {
      usersById[uid]?.let(onOpenUserProfile) ?: scope.launch {
        repository.getUserById(uid)?.let(onOpenUserProfile)
      }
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
    // Full-screen sharp, clean Royal Palace background (zero demo faces/text)
    if (settings.backgroundUrl.isNotBlank()) {
      AnimatedCosmeticImage(
        mediaUrl = settings.backgroundUrl,
        contentDescription = "CP Ranking Backdrop",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )
    } else {
      Image(
        painter = painterResource(id = R.drawable.img_cp_palace_bg),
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
                Color(0x281D0430),
                Color.Transparent,
                Color(0x2A1E0532),
                Color(0x991A042B)
              )
            )
          )
      )
    }

    Column(modifier = Modifier.fillMaxSize()) {
      // Ornate Yesterday | Today | Rewards Tabs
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
              width = if (sel) 2.2.dp else 1.4.dp,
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
                else Brush.verticalGradient(listOf(Color(0xDD6D5155), Color(0xDD4A353B), Color(0xDD3B282E)))
              )
              .clickable { selectedTab = tab }
              .testTag("cp_ranking_tab_${tab.key}")
          ) {
            Box(contentAlignment = Alignment.Center) {
              Text(
                text = tab.label.lowercase().replaceFirstChar { it.uppercase() },
                color = if (sel) Color(0xFFFEF08A) else Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.5.sp,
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
          val top1 = pairs.getOrNull(0)
          val top2 = pairs.getOrNull(1)
          val top3 = pairs.getOrNull(2)
          val rest = pairs.drop(3)

          LazyColumn(
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
              .fillMaxSize()
              .testTag("cp_ranking_list")
          ) {
            // ALWAYS render the exact sharp ornate Top 1 / Top 2 / Top 3 palace podium
            // with real app users' DPs, names, and sending points (never blurred demo art).
            item(key = "cp_royal_podium") {
              CpRoyalPalacePodiumScene(
                top1 = top1,
                top2 = top2,
                top3 = top3,
                onPartnerClick = openPartner
              )
            }

            if (pairs.isEmpty()) {
              item(key = "cp_empty_status_card") {
                Surface(
                  shape = RoundedCornerShape(16.dp),
                  color = Color(0xCC411264),
                  border = BorderStroke(
                    1.4.dp,
                    Brush.horizontalGradient(listOf(Color(0xFFFDE047), Color(0xFFF472B6), Color(0xFFFDE047)))
                  ),
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                  Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)
                  ) {
                    Text(
                      text = if (selectedTab == CpRankingTab.YESTERDAY) {
                        "No CP Couples Ranked Yesterday"
                      } else {
                        "No CP Couples Ranked Yet"
                      },
                      color = Color(0xFFFEF08A),
                      fontWeight = FontWeight.ExtraBold,
                      fontSize = 14.sp,
                      textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                      text = "Active CP couples with the highest real gift sending points & level appear in Top 1–3 automatically.",
                      color = Color(0xFFFCE7F3),
                      fontSize = 12.sp,
                      textAlign = TextAlign.Center
                    )
                  }
                }
              }
            } else {
              // Show ornate bottom card for Rank 4+ couples (or if only 1–3 couples exist,
              // show Rank 2/3 card below like the reference layout only when there's room—
              // actually display Rank 4+ normally, and if none exist, show a crisp purple-gold summary card for the leading couple).
              if (rest.isNotEmpty()) {
                items(rest, key = { "${selectedTab.key}_${it.pairId}" }) { pair ->
                  Box(modifier = Modifier.padding(horizontal = 10.dp)) {
                    CpRankedPairRowCard(
                      pair = pair,
                      onPartnerClick = openPartner
                    )
                  }
                }
              } else {
                // Mirror the iconic bottom purple-gold card below the podium with real rank #1/#2 data
                val spotlightRow = top2 ?: top1
                if (spotlightRow != null) {
                  item(key = "cp_bottom_spotlight_${spotlightRow.pairId}") {
                    Box(modifier = Modifier.padding(horizontal = 10.dp)) {
                      CpRankedPairRowCard(
                        pair = spotlightRow,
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
    }
  }
}

@Composable
private fun CpRoyalPalacePodiumScene(
  top1: CpRankedPair?,
  top2: CpRankedPair?,
  top3: CpRankedPair?,
  onPartnerClick: (String) -> Unit
) {
  Column(modifier = Modifier.fillMaxWidth()) {
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(CP_PODIUM_ASPECT_RATIO)
    ) {
      val boxW = maxWidth
      val boxH = maxHeight

      // Exact sharp, demo-free palace staircase + ornate winged Top 1/2/3 frames
      Image(
        painter = painterResource(id = R.drawable.img_cp_podium_empty),
        contentDescription = "CP Ranking Royal Podium",
        contentScale = ContentScale.FillBounds,
        modifier = Modifier.fillMaxSize()
      )

      // Overlay real DPs and real scores inside the 3 exact ornate frames
      PodiumPairOverlay(
        pair = top1,
        coords = TOP1_SLOT,
        boxW = boxW,
        boxH = boxH,
        onPartnerClick = onPartnerClick
      )
      PodiumPairOverlay(
        pair = top2,
        coords = TOP2_SLOT,
        boxW = boxW,
        boxH = boxH,
        onPartnerClick = onPartnerClick
      )
      PodiumPairOverlay(
        pair = top3,
        coords = TOP3_SLOT,
        boxW = boxW,
        boxH = boxH,
        onPartnerClick = onPartnerClick
      )

      // Top 1 real partner names placed right under Top 1 frame on the rose staircase
      if (top1 != null) {
        val nameW = boxW * 0.30f
        PodiumPartnerNameLabel(
          name = top1.partner1Name,
          fontSize = 13.sp,
          modifier = Modifier
            .width(nameW)
            .offset(
              x = boxW * TOP1_SLOT.leftCx - nameW / 2f,
              y = boxH * 0.590f
            )
            .clickable { onPartnerClick(top1.partner1Id) }
        )
        PodiumPartnerNameLabel(
          name = top1.partner2Name,
          fontSize = 13.sp,
          modifier = Modifier
            .width(nameW)
            .offset(
              x = boxW * TOP1_SLOT.rightCx - nameW / 2f,
              y = boxH * 0.590f
            )
            .clickable { onPartnerClick(top1.partner2Id) }
        )
      }

      // Soft bottom feather strip so the podium blends cleanly into the palace background
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(14.dp)
          .align(Alignment.BottomCenter)
          .background(
            Brush.verticalGradient(
              listOf(Color.Transparent, Color(0x4428083B))
            )
          )
      )
    }

    // Top 2 & Top 3 real partner names positioned cleanly below the cropped podium frames
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxWidth()
        .height(24.dp)
        .padding(top = 2.dp)
    ) {
      val rowW = maxWidth
      val labelW = rowW * 0.21f
      listOf(
        Pair(top2, TOP2_SLOT),
        Pair(top3, TOP3_SLOT)
      ).forEach { (pair, slot) ->
        if (pair != null) {
          PodiumPartnerNameLabel(
            name = pair.partner1Name,
            fontSize = 10.5.sp,
            modifier = Modifier
              .width(labelW)
              .offset(x = (rowW * slot.leftCx - labelW / 2f).coerceAtLeast(2.dp))
              .clickable { onPartnerClick(pair.partner1Id) }
          )
          PodiumPartnerNameLabel(
            name = pair.partner2Name,
            fontSize = 10.5.sp,
            modifier = Modifier
              .width(labelW)
              .offset(x = (rowW * slot.rightCx - labelW / 2f).coerceAtMost(rowW - labelW - 2.dp))
              .clickable { onPartnerClick(pair.partner2Id) }
          )
        }
      }
    }
  }
}

@Composable
private fun BoxScope.PodiumPairOverlay(
  pair: CpRankedPair?,
  coords: PodiumSlotCoords,
  boxW: Dp,
  boxH: Dp,
  onPartnerClick: (String) -> Unit
) {
  val avW = boxW * coords.avatarWFrac
  val avH = boxH * coords.avatarHFrac
  val pillW = boxW * coords.pillWFrac
  val pillH = boxH * coords.pillHFrac

  // Left circular/oval real user DP slot
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .size(width = avW, height = avH)
      .offset(
        x = boxW * coords.leftCx - avW / 2f,
        y = boxH * coords.leftCy - avH / 2f
      )
      .clip(OvalAvatarShape)
      .background(Color(0xFF220738))
      .then(
        if (pair != null) {
          Modifier.clickable { onPartnerClick(pair.partner1Id) }
        } else {
          Modifier
        }
      )
      .testTag(if (coords.isTop1) "cp_podium_rank_1_left" else "cp_podium_slot_left_${coords.leftCx}")
  ) {
    if (pair != null) {
      LivoMediaImage(
        model = pair.partner1Avatar,
        contentDescription = pair.partner1Name,
        contentScale = ContentScale.Crop,
        placeholderIcon = Icons.Default.Person,
        modifier = Modifier.fillMaxSize().clip(OvalAvatarShape)
      )
    } else {
      Icon(
        imageVector = Icons.Default.Person,
        contentDescription = "Empty CP Slot",
        tint = Color(0x66FBCFE8),
        modifier = Modifier.size(avW * 0.48f)
      )
    }
  }

  // Right circular/oval real user DP slot
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .size(width = avW, height = avH)
      .offset(
        x = boxW * coords.rightCx - avW / 2f,
        y = boxH * coords.rightCy - avH / 2f
      )
      .clip(OvalAvatarShape)
      .background(Color(0xFF220738))
      .then(
        if (pair != null) {
          Modifier.clickable { onPartnerClick(pair.partner2Id) }
        } else {
          Modifier
        }
      )
      .testTag(if (coords.isTop1) "cp_podium_rank_1_right" else "cp_podium_slot_right_${coords.rightCx}")
  ) {
    if (pair != null) {
      LivoMediaImage(
        model = pair.partner2Avatar,
        contentDescription = pair.partner2Name,
        contentScale = ContentScale.Crop,
        placeholderIcon = Icons.Default.Person,
        modifier = Modifier.fillMaxSize().clip(OvalAvatarShape)
      )
    } else {
      Icon(
        imageVector = Icons.Default.Person,
        contentDescription = "Empty CP Slot",
        tint = Color(0x66FBCFE8),
        modifier = Modifier.size(avW * 0.48f)
      )
    }
  }

  // Real score + pink heart inside the blank glossy gold pill bar
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .size(width = pillW, height = pillH)
      .offset(
        x = boxW * coords.pillCx - pillW / 2f,
        y = boxH * coords.pillCy - pillH / 2f
      )
      .testTag(if (coords.isTop1) "cp_podium_rank_1" else "cp_podium_pill_${coords.pillCx}")
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(if (coords.isTop1) 4.dp else 2.dp)
    ) {
      Text(
        text = when {
          pair == null -> "—"
          coords.isTop1 -> String.format("%,d", pair.combinedScore)
          else -> formatScoreCompact(pair.combinedScore)
        },
        color = Color.White,
        fontWeight = FontWeight.Black,
        fontSize = if (coords.isTop1) 12.sp else 9.5.sp,
        maxLines = 1,
        style = TextStyle(
          shadow = Shadow(
            color = Color(0xAA78350F),
            offset = Offset(0f, 1f),
            blurRadius = 2f
          )
        )
      )
      if (pair != null) {
        Icon(
          imageVector = Icons.Default.Favorite,
          contentDescription = "CP Sending Points",
          tint = Color(0xFFFF4DA6),
          modifier = Modifier.size(if (coords.isTop1) 13.dp else 9.5.dp)
        )
      }
    }
  }
}

@Composable
private fun PodiumPartnerNameLabel(
  name: String,
  fontSize: androidx.compose.ui.unit.TextUnit,
  modifier: Modifier = Modifier
) {
  Text(
    text = name,
    color = Color.White,
    fontWeight = FontWeight.ExtraBold,
    fontSize = fontSize,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    textAlign = TextAlign.Center,
    style = TextStyle(
      shadow = Shadow(
        color = Color(0xEE1A0428),
        offset = Offset(0f, 1.5f),
        blurRadius = 4f
      )
    ),
    modifier = modifier
  )
}

@Composable
private fun CpRankedPairRowCard(
  pair: CpRankedPair,
  onPartnerClick: (String) -> Unit
) {
  // Exact ornate gold-trimmed royal purple couple card matching Reference Image 1
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = Color.Transparent,
    border = BorderStroke(
      width = 2.dp,
      brush = Brush.horizontalGradient(listOf(Color(0xFFFDE047), Color(0xFFF472B6), Color(0xFFFDE047)))
    ),
    shadowElevation = 6.dp,
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(
        Brush.verticalGradient(listOf(Color(0xF07B1FA2), Color(0xF0581C87), Color(0xF03B0764)))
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

      // Partner 1 real DP + real username
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
          .width(78.dp)
          .clickable { onPartnerClick(pair.partner1Id) }
      ) {
        Box(
          modifier = Modifier
            .size(50.dp)
            .clip(CircleShape)
            .border(1.8.dp, Color(0xFFFDE047), CircleShape)
            .padding(2.dp)
        ) {
          UserAvatar(
            photoUrl = pair.partner1Avatar,
            size = 46.dp,
            onClick = { onPartnerClick(pair.partner1Id) }
          )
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

      // Center golden heart score pill + CP level badge
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = Color.Transparent,
          border = BorderStroke(1.3.dp, Color(0xFFFEF08A)),
          modifier = Modifier
            .shadow(4.dp, RoundedCornerShape(999.dp))
            .background(
              Brush.horizontalGradient(listOf(Color(0xFFF59E0B), Color(0xFFFBBF24), Color(0xFFD97706))),
              RoundedCornerShape(999.dp)
            )
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
          ) {
            Text(
              text = formatScoreCompact(pair.combinedScore),
              color = Color.White,
              fontWeight = FontWeight.Black,
              fontSize = 13.sp
            )
            Icon(
              Icons.Default.Favorite,
              contentDescription = null,
              tint = Color(0xFFFF4DA6),
              modifier = Modifier.size(14.dp)
            )
          }
        }
        Spacer(modifier = Modifier.height(4.dp))
        CpLevelBadge(cpLevel = pair.coupleLevel, compact = true)
      }

      // Partner 2 real DP + real username
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
          .width(78.dp)
          .clickable { onPartnerClick(pair.partner2Id) }
      ) {
        Box(
          modifier = Modifier
            .size(50.dp)
            .clip(CircleShape)
            .border(1.8.dp, Color(0xFFFDE047), CircleShape)
            .padding(2.dp)
        ) {
          UserAvatar(
            photoUrl = pair.partner2Avatar,
            size = 46.dp,
            onClick = { onPartnerClick(pair.partner2Id) }
          )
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
