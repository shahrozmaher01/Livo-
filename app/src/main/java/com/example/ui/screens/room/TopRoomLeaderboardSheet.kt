package com.example.ui.screens.room

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.model.RankingPeriod
import com.example.data.model.RankingType
import com.example.data.model.RoomEntity
import com.example.data.model.UserEntity
import com.example.data.model.UserLevelProgressEntity
import com.example.data.repository.LivoRepository
import com.example.data.repository.TopRoomCategory
import com.example.data.repository.TopRoomLeaderboardRepository
import com.example.data.repository.TopRoomPeriod
import com.example.ui.components.PremiumPeriodTabsBar
import com.example.ui.components.PremiumRankDisplayEntry
import com.example.ui.components.PremiumRankingContent
import com.example.ui.screens.rankings.CpRankingContent
import kotlinx.coroutines.launch

/**
 * In-Room Ranking Dialog rendering the EXACT same unified [PremiumRankingContent] layout
 * (royal golden throne, wings, lions, DAILY/WEEKLY/MONTHLY tabs) as the main RankingsScreen,
 * plus CP Couple Ranking inside the room without disconnecting voice/mic/seat.
 */
@Composable
fun TopRoomLeaderboardDialog(
  room: RoomEntity,
  repository: LivoRepository,
  usersById: Map<String, UserEntity>,
  levelProgressByUserId: Map<String, UserLevelProgressEntity>,
  onOpenUserProfile: (UserEntity) -> Unit,
  onDismiss: () -> Unit
) {
  val scope = rememberCoroutineScope()
  val rankingConfig by repository.rankingConfig.config.collectAsState()
  val cpSettings by repository.cpRanking.settings.collectAsState()
  val allGiftTxs by repository.observeAllGiftTransactions().collectAsState(initial = emptyList())
  val allVips by repository.vip.observeAllUserVips().collectAsState(initial = emptyList())

  val vipLevelByUserId = remember(allVips) {
    val now = System.currentTimeMillis()
    allVips.filter { it.status.equals("ACTIVE", true) && it.expiresAt > now && it.vipLevel in 1..7 }
      .associate { it.userId to it.vipLevel }
  }

  // Strictly show ONLY this room's sending (WEALTH) and receiving (CHARM) rankings
  val enabledTypes = remember(rankingConfig) {
    buildList {
      if (rankingConfig.wealthEnabled) add(RankingType.WEALTH)
      if (rankingConfig.charmEnabled) add(RankingType.CHARM)
    }.ifEmpty { listOf(RankingType.WEALTH, RankingType.CHARM) }
  }
  val enabledPeriods = remember(rankingConfig) {
    buildList {
      if (rankingConfig.dailyEnabled) add(RankingPeriod.DAILY)
      if (rankingConfig.weeklyEnabled) add(RankingPeriod.WEEKLY)
      if (rankingConfig.monthlyEnabled) add(RankingPeriod.MONTHLY)
    }.ifEmpty { listOf(RankingPeriod.DAILY) }
  }

  var selectedType by remember(enabledTypes) { mutableStateOf(enabledTypes.first()) }
  var selectedPeriod by remember(enabledPeriods) {
    mutableStateOf(if (RankingPeriod.DAILY in enabledPeriods) RankingPeriod.DAILY else enabledPeriods.first())
  }

  val topRoomPeriod = when (selectedPeriod) {
    RankingPeriod.WEEKLY -> TopRoomPeriod.WEEKLY
    RankingPeriod.MONTHLY -> TopRoomPeriod.MONTHLY
    else -> TopRoomPeriod.DAILY
  }

  val entries = remember(
    room.id, selectedType, topRoomPeriod, allGiftTxs, usersById, levelProgressByUserId, vipLevelByUserId
  ) {
    val cat = if (selectedType == RankingType.CHARM) TopRoomCategory.CHARM else TopRoomCategory.WEALTH
    repository.topRoomLeaderboard.computeRoomLeaderboard(
      roomId = room.id,
      period = topRoomPeriod,
      category = cat,
      allGiftTransactions = allGiftTxs,
      usersById = usersById,
      levelProgressByUserId = levelProgressByUserId
    ).map { e ->
      val u = usersById[e.userId]
      PremiumRankDisplayEntry(
        rank = e.rank,
        entityId = e.userId,
        title = e.userName,
        avatarUrl = u?.photoBase64?.ifBlank { u.avatarUrl }.orEmpty().ifBlank { e.avatarUrl },
        numericId = e.miloId,
        score = e.totalValue,
        level = if (cat == TopRoomCategory.WEALTH) e.wealthLevel else e.charmLevel,
        countryFlag = u?.countryFlag.orEmpty(),
        vipLevel = vipLevelByUserId[e.userId] ?: 0,
        frameUrl = u?.activeFrameUrl.orEmpty(),
        equippedFrameId = u?.equippedFrameId
      )
    }
  }

  val bgGradient = when (selectedType) {
    RankingType.CHARM -> Brush.verticalGradient(listOf(Color(0xFF4A0D4F), Color(0xFF210A3F), Color(0xFF0A0318)))
    else -> Brush.verticalGradient(listOf(Color(0xFF3A2404), Color(0xFF1E1038), Color(0xFF0A0318)))
  }
  val accentColor = when (selectedType) {
    RankingType.CHARM -> Color(0xFFF9A8D4)
    else -> Color(0xFFFFD54F)
  }

  val openProfileById: (String) -> Unit = { uid ->
    usersById[uid]?.let(onOpenUserProfile) ?: scope.launch {
      repository.getUserById(uid)?.let(onOpenUserProfile)
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(bgGradient)
        .testTag("top_room_leaderboard_dialog")
    ) {
      Image(
        painter = painterResource(id = R.drawable.bg_ranking_golden_hall),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              listOf(Color(0x661B0F02), Color(0x33100802), Color(0xB30C0602), Color(0xE00A0501))
            )
          )
      )
      Column(modifier = Modifier.fillMaxSize().systemBarsPadding()) {
        // Header with Back (keeps voice room connected!)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
          IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp).testTag("top_room_back_button")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Room", tint = Color.White)
          }
          Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
            Text(
              "🏆 Room Ranking",
              color = accentColor,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 17.sp
            )
            Text(
              "${room.title} • This Room Only",
              color = Color(0xFFE9D5FF),
              fontSize = 11.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
          Spacer(modifier = Modifier.size(48.dp))
        }

        // Category Selector: Room Sending (Wealth) | Room Receiving (Charm)
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
        ) {
          enabledTypes.forEach { type ->
            val sel = selectedType == type
            val label = if (type == RankingType.CHARM) "Received ✨" else "Sending 🪙"
            val pillAccent = if (type == RankingType.CHARM) Color(0xFFEC4899) else Color(0xFFF59E0B)
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = if (sel) pillAccent else Color(0x44000000),
              border = BorderStroke(1.dp, if (sel) Color(0xFFFFF59D) else pillAccent.copy(alpha = 0.5f)),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(999.dp))
                .clickable { selectedType = type }
                .testTag("top_room_cat_${type.name.lowercase()}")
            ) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 15.dp)) {
                Text(
                  text = label,
                  color = if (sel && type == RankingType.WEALTH) Color(0xFF281200) else Color.White,
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 12.5.sp
                )
              }
            }
          }
        }

        PremiumPeriodTabsBar(
          selectedPeriod = selectedPeriod,
          enabledPeriods = enabledPeriods,
          accentColor = accentColor,
          onSelectPeriod = { selectedPeriod = it }
        )

        PremiumRankingContent(
          entries = entries,
          rankingType = selectedType,
          config = rankingConfig,
          emptyTitle = if (selectedType == RankingType.CHARM) {
            "No ${topRoomPeriod.label} Room Gifts Received"
          } else {
            "No ${topRoomPeriod.label} Room Sending Yet"
          },
          emptyDescription = "Send gifts inside ${room.title} to claim the #1 golden throne!",
          onEntryClick = { entry ->
            openProfileById(entry.entityId)
          }
        )
      }
    }
  }
}
