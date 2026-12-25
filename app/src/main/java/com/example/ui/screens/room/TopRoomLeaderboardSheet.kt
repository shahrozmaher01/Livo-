package com.example.ui.screens.room

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
  val activeRooms by repository.observeActiveRoomsForRanking().collectAsState(initial = emptyList())

  val vipLevelByUserId = remember(allVips) {
    val now = System.currentTimeMillis()
    allVips.filter { it.status.equals("ACTIVE", true) && it.expiresAt > now && it.vipLevel in 1..7 }
      .associate { it.userId to it.vipLevel }
  }

  val enabledTypes = remember(rankingConfig, cpSettings) {
    buildList {
      if (rankingConfig.wealthEnabled) add(RankingType.WEALTH)
      if (rankingConfig.charmEnabled) add(RankingType.CHARM)
      if (rankingConfig.roomEnabled) add(RankingType.ROOM)
      if (cpSettings.cpRankingEnabled) add(RankingType.CP)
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
    room.id, selectedType, topRoomPeriod, allGiftTxs, usersById, levelProgressByUserId, vipLevelByUserId, activeRooms
  ) {
    when (selectedType) {
      RankingType.WEALTH, RankingType.CHARM -> {
        val cat = if (selectedType == RankingType.WEALTH) TopRoomCategory.WEALTH else TopRoomCategory.CHARM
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
      RankingType.ROOM -> {
        val periodStartMs = TopRoomLeaderboardRepository.periodStartMillis(topRoomPeriod)
        val giftsByRoom = allGiftTxs
          .filter { it.status.equals("COMPLETED", true) && it.totalCoins > 0L && it.timestamp >= periodStartMs && !it.roomId.isNullOrBlank() }
          .groupBy { it.roomId.orEmpty() }
          .mapValues { (_, txs) -> txs.sumOf { it.totalCoins } }
        activeRooms.mapNotNull { r ->
          val score = (giftsByRoom[r.id] ?: 0L) + r.popularityScore.coerceAtLeast(0L)
          if (score <= 0L && r.listenersCount <= 0) null else r to score.coerceAtLeast(r.listenersCount.toLong())
        }.sortedByDescending { it.second }.mapIndexed { idx, (r, score) ->
          val owner = usersById[r.ownerId]
          PremiumRankDisplayEntry(
            rank = idx + 1,
            entityId = r.id,
            title = r.title,
            avatarUrl = r.coverUrl.ifBlank { r.ownerAvatar },
            numericId = r.roomNumber,
            score = score,
            level = r.roomLevel,
            liveParticipantCount = r.listenersCount,
            ownerName = owner?.nickname?.ifBlank { r.ownerName } ?: r.ownerName
          )
        }
      }
      else -> emptyList()
    }
  }

  val bgGradient = when (selectedType) {
    RankingType.CP -> Brush.verticalGradient(listOf(Color(0xFF4C1158), Color(0xFF28083B), Color(0xFF12041E)))
    RankingType.CHARM -> Brush.verticalGradient(listOf(Color(0xFF4A0D4F), Color(0xFF210A3F), Color(0xFF0A0318)))
    RankingType.ROOM -> Brush.verticalGradient(listOf(Color(0xFF063229), Color(0xFF12102C), Color(0xFF090516)))
    else -> Brush.verticalGradient(listOf(Color(0xFF3A2404), Color(0xFF1E1038), Color(0xFF0A0318)))
  }
  val accentColor = when (selectedType) {
    RankingType.CHARM -> Color(0xFFF9A8D4)
    RankingType.ROOM -> Color(0xFF6EE7B7)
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
        .systemBarsPadding()
        .testTag("top_room_leaderboard_dialog")
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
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
              "🏆 Top Room Rankings",
              color = accentColor,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 17.sp
            )
            Text(
              room.title,
              color = Color(0xFFE9D5FF),
              fontSize = 11.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
          Spacer(modifier = Modifier.size(48.dp))
        }

        // Unified Category Selector: Wealth | Charm | Room | CP
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          items(enabledTypes, key = { it.name }) { type ->
            val sel = selectedType == type
            val label = when (type) {
              RankingType.WEALTH -> "Wealth 🪙"
              RankingType.CHARM -> "Charm ✨"
              RankingType.ROOM -> "Room 🎙️"
              RankingType.CP -> "CP 💞"
              RankingType.HOST -> "Host 🌟"
            }
            val pillAccent = when (type) {
              RankingType.CHARM -> Color(0xFFEC4899)
              RankingType.ROOM -> Color(0xFF10B981)
              RankingType.CP -> Color(0xFFF472B6)
              else -> Color(0xFFF59E0B)
            }
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = if (sel) pillAccent else Color(0x44000000),
              border = BorderStroke(1.dp, if (sel) Color(0xFFFFF59D) else pillAccent.copy(alpha = 0.5f)),
              modifier = Modifier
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
                  fontSize = 12.sp
                )
              }
            }
          }
        }

        if (selectedType == RankingType.CP) {
          CpRankingContent(
            repository = repository,
            onOpenUserProfile = onOpenUserProfile
          )
        } else {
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
            emptyTitle = "No ${topRoomPeriod.label} ${selectedType.name.lowercase().replaceFirstChar { it.uppercase() }} Activity",
            emptyDescription = "Send or receive gifts in ${room.title} to claim the #1 golden throne!",
            onEntryClick = { entry ->
              if (selectedType != RankingType.ROOM) {
                openProfileById(entry.entityId)
              }
            }
          )
        }
      }
    }
  }
}
