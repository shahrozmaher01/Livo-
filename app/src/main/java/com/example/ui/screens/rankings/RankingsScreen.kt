package com.example.ui.screens.rankings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AdminBadgeConfigEntity
import com.example.data.model.RankingItem
import com.example.data.model.RankingPeriod
import com.example.data.model.RankingType
import com.example.data.model.UserEntity
import com.example.data.repository.LivoRepository
import com.example.data.repository.observeAdminBadgeConfig
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RankingsScreen(
  repository: LivoRepository,
  onOpenUserProfile: (UserEntity) -> Unit,
  onOpenRoom: (String) -> Unit
) {
  val coroutineScope = rememberCoroutineScope()
  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface
  val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant
  var selectedType by remember { mutableStateOf(RankingType.WEALTH) }
  var selectedPeriod by remember { mutableStateOf(RankingPeriod.ALL_TIME) }
  var isRefreshing by remember { mutableStateOf(false) }

  val baseRankings by remember(selectedType, selectedPeriod) {
    repository.observeRankings(selectedType, selectedPeriod)
  }.collectAsState(initial = emptyList())
  val topCharmProgress by repository.charmWealthLevels.observeTopCharmProgress().collectAsState(initial = emptyList())
  val topWealthProgress by repository.charmWealthLevels.observeTopWealthProgress().collectAsState(initial = emptyList())
  val topCouples by repository.coupleAndMentions.observeTopCouples().collectAsState(initial = emptyList())
  val allUsers by repository.observeAllUsers().collectAsState(initial = emptyList())
  val usersById = remember(allUsers) { allUsers.associateBy { it.id } }
  val adminBadgeCfg by repository.managerAssets.observeAdminBadgeConfig().collectAsState(initial = AdminBadgeConfigEntity())

  val rankings = remember(selectedType, selectedPeriod, baseRankings, topCharmProgress, topWealthProgress, topCouples) {
    when (selectedType) {
      RankingType.WEALTH -> {
        val mapped = topWealthProgress.mapNotNull { u ->
          val score = when (selectedPeriod) {
            RankingPeriod.DAILY -> u.wealthDailyPoints
            RankingPeriod.WEEKLY -> u.wealthWeeklyPoints
            RankingPeriod.MONTHLY -> u.wealthMonthlyPoints
            RankingPeriod.ALL_TIME -> u.wealthPoints
          }
          if (score <= 0L) null else Triple(u, score, u.wealthLevel)
        }.sortedByDescending { it.second }.mapIndexed { idx, (u, score, lvl) ->
          RankingItem(
            rank = idx + 1,
            entityId = u.userId,
            name = u.userName.ifBlank { "User ${u.userLivoId}" },
            avatarUrl = u.userAvatar,
            numericId = u.userLivoId,
            score = score,
            level = lvl,
            subtitle = repository.charmWealthLevels.tierPaletteForLevel(lvl, "WEALTH").tierName
          )
        }
        mapped.ifEmpty { baseRankings }
      }
      RankingType.CHARM -> {
        val mapped = topCharmProgress.mapNotNull { u ->
          val score = when (selectedPeriod) {
            RankingPeriod.DAILY -> u.charmDailyPoints
            RankingPeriod.WEEKLY -> u.charmWeeklyPoints
            RankingPeriod.MONTHLY -> u.charmMonthlyPoints
            RankingPeriod.ALL_TIME -> u.charmPoints
          }
          if (score <= 0L) null else Triple(u, score, u.charmLevel)
        }.sortedByDescending { it.second }.mapIndexed { idx, (u, score, lvl) ->
          RankingItem(
            rank = idx + 1,
            entityId = u.userId,
            name = u.userName.ifBlank { "User ${u.userLivoId}" },
            avatarUrl = u.userAvatar,
            numericId = u.userLivoId,
            score = score,
            level = lvl,
            subtitle = repository.charmWealthLevels.tierPaletteForLevel(lvl, "CHARM").tierName
          )
        }
        mapped.ifEmpty { baseRankings }
      }
      RankingType.CP -> {
        if (topCouples.isNotEmpty()) {
          topCouples.mapIndexed { idx, rel ->
            RankingItem(
              rank = idx + 1,
              entityId = rel.partnerOneId,
              name = "${rel.partnerOneName} & ${rel.partnerTwoName}",
              avatarUrl = rel.partnerOneAvatar,
              numericId = rel.partnerOneLivoId,
              score = rel.couplePoints,
              level = rel.coupleLevel,
              subtitle = rel.relationshipTitle
            )
          }
        } else {
          baseRankings
        }
      }
      else -> baseRankings
    }
  }

  Scaffold(
    topBar = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
      ) {
        LivoTopBar(
          title = "MILO Leaderboards",
          actions = {
            LivoBrandLogo(size = 30.dp, showGlow = false)
            Spacer(modifier = Modifier.width(12.dp))
          }
        )

        ScrollableTabRow(
          selectedTabIndex = selectedType.ordinal,
          containerColor = themeState.topBarContainerColor,
          contentColor = primaryText,
          edgePadding = 8.dp
        ) {
          Tab(
            selected = selectedType == RankingType.WEALTH,
            onClick = { selectedType = RankingType.WEALTH },
            modifier = Modifier.testTag("ranking_tab_wealth"),
            text = { Text("Wealth 🪙", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
          )
          Tab(
            selected = selectedType == RankingType.CHARM,
            onClick = { selectedType = RankingType.CHARM },
            modifier = Modifier.testTag("ranking_tab_charm"),
            text = { Text("Charm ✨", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
          )
          Tab(
            selected = selectedType == RankingType.ROOM,
            onClick = { selectedType = RankingType.ROOM },
            modifier = Modifier.testTag("ranking_tab_room"),
            text = { Text("Rooms 🎙️", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
          )
          Tab(
            selected = selectedType == RankingType.HOST,
            onClick = { selectedType = RankingType.HOST },
            modifier = Modifier.testTag("ranking_tab_host"),
            text = { Text("Host 🌟", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
          )
          Tab(
            selected = selectedType == RankingType.CP,
            onClick = { selectedType = RankingType.CP },
            modifier = Modifier.testTag("ranking_tab_cp"),
            text = { Text("Couple 💞", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
          )
        }

        Row(
          horizontalArrangement = Arrangement.Center,
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
        ) {
          RankingPeriod.values().forEach { period ->
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (selectedPeriod == period) MaterialTheme.colorScheme.primary else themeState.cardColor,
              modifier = Modifier
                .clickable { selectedPeriod = period }
                .padding(horizontal = 4.dp)
                .testTag("ranking_period_${period.name.lowercase()}")
            ) {
              Text(
                text = period.name.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() },
                color = if (selectedPeriod == period) Color.White else secondaryText,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
              )
            }
          }
        }
      }
    },
    containerColor = themeState.screenContainerColor
  ) { innerPadding ->
    PullToRefreshBox(
      isRefreshing = isRefreshing,
      onRefresh = {
        if (!isRefreshing) {
          isRefreshing = true
          coroutineScope.launch {
            runCatching { repository.refreshHomeRooms() }
            delay(350)
            isRefreshing = false
          }
        }
      },
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .testTag("rankings_pull_refresh")
    ) {
      if (rankings.isEmpty()) {
        EmptyStateView(
          icon = Icons.Default.EmojiEvents,
          title = "No Rankings Yet",
          description = "Ranking data will appear when users become active."
        )
      } else {
        LazyColumn(
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxSize()
        ) {
          items(rankings, key = { "${selectedType}_${selectedPeriod}_${it.entityId}" }) { item ->
            val matchedUser = if (selectedType != RankingType.ROOM) usersById[item.entityId] else null
            RankingRow(
              item = item,
              rankingType = selectedType,
              matchedUser = matchedUser,
              adminBadgeConfig = adminBadgeCfg,
              onClick = {
                if (selectedType == RankingType.ROOM) {
                  onOpenRoom(item.entityId)
                } else {
                  coroutineScope.launch {
                    val realUser = repository.getUserById(item.entityId)
                    if (realUser != null) {
                      onOpenUserProfile(realUser)
                    }
                  }
                }
              }
            )
          }
        }
      }
    }
  }
}

@Composable
fun RankingRow(
  item: RankingItem,
  rankingType: RankingType,
  matchedUser: UserEntity? = null,
  adminBadgeConfig: AdminBadgeConfigEntity? = null,
  onClick: () -> Unit
) {
  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface
  val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant

  val (rankBadgeColor, rankTextColor) = when (item.rank) {
    1 -> LivoGold to Color.Black
    2 -> Color(0xFFE2E8F0) to Color.Black
    3 -> Color(0xFFD97706) to Color.White
    else -> Color.Transparent to secondaryText
  }

  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
    border = if (item.rank <= 3) BorderStroke(1.dp, rankBadgeColor.copy(alpha = 0.5f)) else null,
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(12.dp)
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(32.dp)
          .clip(CircleShape)
          .then(if (item.rank <= 3) Modifier.background(rankBadgeColor) else Modifier)
      ) {
        Text(
          text = "${item.rank}",
          color = rankTextColor,
          fontWeight = FontWeight.ExtraBold,
          fontSize = if (item.rank <= 3) 14.sp else 13.sp
        )
      }

      Spacer(modifier = Modifier.width(12.dp))

      UserAvatar(
        photoUrl = item.avatarUrl,
        frameUrl = matchedUser?.activeFrameUrl,
        equippedFrameId = matchedUser?.equippedFrameId ?: item.frameId,
        size = 46.dp
      )

      Spacer(modifier = Modifier.width(12.dp))

      Column(modifier = Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = item.name,
            color = primaryText,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          if (rankingType != RankingType.ROOM && matchedUser != null) {
            Spacer(modifier = Modifier.width(5.dp))
            AdminBadge(role = matchedUser.role, badgeConfig = adminBadgeConfig, size = 16.dp)
          }
          if (rankingType == RankingType.CP) {
            Spacer(modifier = Modifier.width(6.dp))
            CpLevelBadge(cpLevel = item.level, compact = true)
          } else if (rankingType == RankingType.WEALTH) {
            Spacer(modifier = Modifier.width(6.dp))
            WealthLevelBadge(level = item.level, compact = true)
          } else if (rankingType == RankingType.CHARM) {
            Spacer(modifier = Modifier.width(6.dp))
            CharmLevelBadge(level = item.level, compact = true)
          } else if (rankingType != RankingType.ROOM) {
            Spacer(modifier = Modifier.width(6.dp))
            LevelBadge(level = item.level)
          }
        }
        Text(
          text = buildString {
            append(if (rankingType == RankingType.ROOM) "Room ID: ${item.numericId}" else "MILO ID: ${item.numericId}")
            if (!item.subtitle.isNullOrBlank()) {
              append(" • ${item.subtitle}")
            }
          },
          color = secondaryText,
          fontSize = 11.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }

      Column(horizontalAlignment = Alignment.End) {
        val scoreLabel = when (rankingType) {
          RankingType.WEALTH -> "🪙 ${String.format("%,d", item.score)}"
          RankingType.CHARM -> "✨ ${String.format("%,d", item.score)}"
          RankingType.ROOM -> "🎙️ ${String.format("%,d", item.score)} pts"
          RankingType.HOST -> "🌟 ${String.format("%,d", item.score)} pts"
          RankingType.CP -> "💞 ${String.format("%,d", item.score)} CP"
        }
        Text(
          text = scoreLabel,
          color = when (rankingType) {
            RankingType.WEALTH, RankingType.HOST, RankingType.CP -> LivoGold
            RankingType.ROOM -> SpeakingGreen
            RankingType.CHARM -> LivoRose
          },
          fontWeight = FontWeight.Bold,
          fontSize = 13.sp
        )
      }
    }
  }
}
