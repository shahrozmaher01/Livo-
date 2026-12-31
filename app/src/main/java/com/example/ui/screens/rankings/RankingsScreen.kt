package com.example.ui.screens.rankings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.RankingPeriod
import com.example.data.model.RankingType
import com.example.data.model.UserEntity
import com.example.data.repository.LivoRepository
import com.example.data.repository.TopRoomLeaderboardRepository
import com.example.data.repository.TopRoomPeriod
import com.example.ui.components.LivoBrandLogo
import com.example.ui.components.LivoTopBar
import com.example.ui.components.MiloPullToRefreshBox
import com.example.ui.components.PremiumPeriodTabsBar
import com.example.ui.components.PremiumRankDisplayEntry
import com.example.ui.components.PremiumRankingContent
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
  val rankingConfig by repository.rankingConfig.config.collectAsState()
  val cpSettings by repository.cpRanking.settings.collectAsState()

  val enabledTypes = remember(rankingConfig, cpSettings) {
    buildList {
      if (rankingConfig.wealthEnabled) add(RankingType.WEALTH)
      if (rankingConfig.charmEnabled) add(RankingType.CHARM)
      if (rankingConfig.roomEnabled) add(RankingType.ROOM)
      if (cpSettings.cpRankingEnabled) add(RankingType.CP)
    }.ifEmpty { listOf(RankingType.WEALTH) }
  }
  val enabledPeriods = remember(rankingConfig) {
    buildList {
      if (rankingConfig.dailyEnabled) add(RankingPeriod.DAILY)
      if (rankingConfig.weeklyEnabled) add(RankingPeriod.WEEKLY)
      if (rankingConfig.monthlyEnabled) add(RankingPeriod.MONTHLY)
    }.ifEmpty { listOf(RankingPeriod.DAILY) }
  }

  var selectedType by remember(enabledTypes) {
    mutableStateOf(if (selectedTypeOrDefault(enabledTypes) in enabledTypes) selectedTypeOrDefault(enabledTypes) else enabledTypes.first())
  }
  var selectedPeriod by remember(enabledPeriods) {
    mutableStateOf(if (RankingPeriod.DAILY in enabledPeriods) RankingPeriod.DAILY else enabledPeriods.first())
  }
  var isRefreshing by remember { mutableStateOf(false) }
  var selectedRegionCode by remember { mutableStateOf("") }
  var selectedCountryCode by remember { mutableStateOf("") }

  val allUsers by repository.observeAllUsers().collectAsState(initial = emptyList())
  val usersById = remember(allUsers) { allUsers.associateBy { it.id } }
  val allVips by repository.vip.observeAllUserVips().collectAsState(initial = emptyList())
  val vipLevelByUserId = remember(allVips) {
    val now = System.currentTimeMillis()
    allVips.filter { it.status.equals("ACTIVE", true) && it.expiresAt > now && it.vipLevel in 1..7 }
      .associate { it.userId to it.vipLevel }
  }
  val topCharmProgress by repository.charmWealthLevels.observeTopCharmProgress().collectAsState(initial = emptyList())
  val topWealthProgress by repository.charmWealthLevels.observeTopWealthProgress().collectAsState(initial = emptyList())
  val activeRooms by repository.observeActiveRoomsForRanking().collectAsState(initial = emptyList())
  val allGiftTxs by repository.observeAllGiftTransactions().collectAsState(initial = emptyList())

  val premiumEntries = remember(
    selectedType, selectedPeriod, topWealthProgress, topCharmProgress, activeRooms, allGiftTxs, usersById, vipLevelByUserId, selectedRegionCode, selectedCountryCode
  ) {
    fun matchesUserRegion(u: UserEntity?): Boolean {
      if (selectedRegionCode.isBlank() && selectedCountryCode.isBlank()) return true
      if (u == null) return false
      val effCountry = u.countryCode
      val effRegion = u.regionCode.ifBlank {
        com.example.data.model.RegionCountryCatalog.regionForCountry(effCountry)?.code.orEmpty()
      }
      val rOk = selectedRegionCode.isBlank() || effRegion.equals(selectedRegionCode, ignoreCase = true)
      val cOk = selectedCountryCode.isBlank() || effCountry.equals(selectedCountryCode, ignoreCase = true)
      return rOk && cOk
    }
    fun matchesRoomRegion(room: com.example.data.model.RoomEntity, owner: UserEntity?): Boolean {
      if (selectedRegionCode.isBlank() && selectedCountryCode.isBlank()) return true
      val effCountry = room.countryCode.ifBlank { owner?.countryCode.orEmpty() }
      val effRegion = room.regionCode.ifBlank {
        owner?.regionCode?.ifBlank {
          com.example.data.model.RegionCountryCatalog.regionForCountry(effCountry)?.code.orEmpty()
        }.orEmpty()
      }
      val rOk = selectedRegionCode.isBlank() || effRegion.equals(selectedRegionCode, ignoreCase = true)
      val cOk = selectedCountryCode.isBlank() || effCountry.equals(selectedCountryCode, ignoreCase = true)
      return rOk && cOk
    }
    val periodStartMs = when (selectedPeriod) {
      RankingPeriod.DAILY -> System.currentTimeMillis() - 86_400_000L
      RankingPeriod.WEEKLY -> TopRoomLeaderboardRepository.periodStartMillis(TopRoomPeriod.WEEKLY)
      RankingPeriod.MONTHLY -> TopRoomLeaderboardRepository.periodStartMillis(TopRoomPeriod.MONTHLY)
      RankingPeriod.ALL_TIME -> 0L
    }

    when (selectedType) {
      RankingType.WEALTH -> {
        val fromGifts = allGiftTxs
          .filter { it.status.equals("COMPLETED", true) && it.totalCoins > 0L && it.timestamp >= periodStartMs && it.senderId.isNotBlank() }
          .groupBy { it.senderId }
          .mapValues { (_, txs) -> txs.sumOf { it.totalCoins } }

        val fromProgress = if (selectedPeriod == RankingPeriod.DAILY) {
          emptyMap()
        } else {
          topWealthProgress.mapNotNull { u ->
            val sc = when (selectedPeriod) {
              RankingPeriod.DAILY -> 0L
              RankingPeriod.WEEKLY -> u.wealthWeeklyPoints
              RankingPeriod.MONTHLY -> u.wealthMonthlyPoints
              RankingPeriod.ALL_TIME -> u.wealthPoints
            }
            if (sc <= 0L) null else u.userId to sc
          }.toMap()
        }

        val progressByUid = topWealthProgress.associateBy { it.userId }
        val mergedIds = (fromGifts.keys + fromProgress.keys)
        mergedIds.mapNotNull { uid ->
          val score = if (selectedPeriod == RankingPeriod.DAILY) {
            fromGifts[uid] ?: 0L
          } else {
            maxOf(fromGifts[uid] ?: 0L, fromProgress[uid] ?: 0L)
          }
          if (score <= 0L) return@mapNotNull null
          val u = usersById[uid]
          if (!matchesUserRegion(u)) return@mapNotNull null
          val p = progressByUid[uid]
          Triple(uid, score, Pair(u, p))
        }.sortedByDescending { it.second }
          .mapIndexed { idx, (uid, score, pair) ->
            val (u, p) = pair
            val lvl = p?.wealthLevel ?: u?.level ?: 1
            PremiumRankDisplayEntry(
              rank = idx + 1,
              entityId = uid,
              title = u?.nickname?.ifBlank { p?.userName.orEmpty() } ?: p?.userName.orEmpty().ifBlank { "MILO User" },
              avatarUrl = u?.photoBase64?.ifBlank { u.avatarUrl }.orEmpty().ifBlank { p?.userAvatar.orEmpty() },
              numericId = u?.livoId ?: p?.userLivoId ?: 0L,
              score = score,
              level = lvl,
              countryFlag = u?.countryFlag.orEmpty(),
              vipLevel = vipLevelByUserId[uid] ?: 0,
              frameUrl = u?.activeFrameUrl.orEmpty(),
              equippedFrameId = u?.equippedFrameId,
              subtitle = repository.charmWealthLevels.tierPaletteForLevel(lvl, "WEALTH").tierName
            )
          }
      }

      RankingType.CHARM -> {
        val fromGifts = allGiftTxs
          .filter { it.status.equals("COMPLETED", true) && it.totalCoins > 0L && it.timestamp >= periodStartMs && it.receiverId.isNotBlank() }
          .groupBy { it.receiverId }
          .mapValues { (_, txs) -> txs.sumOf { it.totalCoins } }

        val fromProgress = if (selectedPeriod == RankingPeriod.DAILY) {
          emptyMap()
        } else {
          topCharmProgress.mapNotNull { u ->
            val sc = when (selectedPeriod) {
              RankingPeriod.DAILY -> 0L
              RankingPeriod.WEEKLY -> u.charmWeeklyPoints
              RankingPeriod.MONTHLY -> u.charmMonthlyPoints
              RankingPeriod.ALL_TIME -> u.charmPoints
            }
            if (sc <= 0L) null else u.userId to sc
          }.toMap()
        }

        val progressByUid = topCharmProgress.associateBy { it.userId }
        val mergedIds = (fromGifts.keys + fromProgress.keys)
        mergedIds.mapNotNull { uid ->
          val score = if (selectedPeriod == RankingPeriod.DAILY) {
            fromGifts[uid] ?: 0L
          } else {
            maxOf(fromGifts[uid] ?: 0L, fromProgress[uid] ?: 0L)
          }
          if (score <= 0L) return@mapNotNull null
          val u = usersById[uid]
          if (!matchesUserRegion(u)) return@mapNotNull null
          val p = progressByUid[uid]
          Triple(uid, score, Pair(u, p))
        }.sortedByDescending { it.second }
          .mapIndexed { idx, (uid, score, pair) ->
            val (u, p) = pair
            val lvl = p?.charmLevel ?: u?.level ?: 1
            PremiumRankDisplayEntry(
              rank = idx + 1,
              entityId = uid,
              title = u?.nickname?.ifBlank { p?.userName.orEmpty() } ?: p?.userName.orEmpty().ifBlank { "MILO User" },
              avatarUrl = u?.photoBase64?.ifBlank { u.avatarUrl }.orEmpty().ifBlank { p?.userAvatar.orEmpty() },
              numericId = u?.livoId ?: p?.userLivoId ?: 0L,
              score = score,
              level = lvl,
              countryFlag = u?.countryFlag.orEmpty(),
              vipLevel = vipLevelByUserId[uid] ?: 0,
              frameUrl = u?.activeFrameUrl.orEmpty(),
              equippedFrameId = u?.equippedFrameId,
              subtitle = repository.charmWealthLevels.tierPaletteForLevel(lvl, "CHARM").tierName
            )
          }
      }

      RankingType.ROOM -> {
        val giftsByRoom = allGiftTxs
          .filter { it.status.equals("COMPLETED", true) && it.totalCoins > 0L && it.timestamp >= periodStartMs && !it.roomId.isNullOrBlank() }
          .groupBy { it.roomId.orEmpty() }
          .mapValues { (_, txs) -> txs.sumOf { it.totalCoins } }

        val roomsById = activeRooms.associateBy { it.id }
        val candidates = (activeRooms.map { it.id } + giftsByRoom.keys).distinct()
        candidates.mapNotNull { roomId ->
          val room = roomsById[roomId] ?: return@mapNotNull null
          if (!matchesRoomRegion(room, usersById[room.ownerId])) return@mapNotNull null
          val giftScore = giftsByRoom[roomId] ?: 0L
          val score = giftScore + room.popularityScore.coerceAtLeast(0L)
          if (score <= 0L && room.listenersCount <= 0) return@mapNotNull null
          Triple(room, score.coerceAtLeast(room.listenersCount.toLong()), giftScore)
        }.sortedByDescending { it.second }
          .mapIndexed { idx, (room, score, _) ->
            val owner = usersById[room.ownerId]
            PremiumRankDisplayEntry(
              rank = idx + 1,
              entityId = room.id,
              title = room.title.ifBlank { "Room ${room.roomNumber}" },
              avatarUrl = room.coverUrl.ifBlank { room.ownerAvatar },
              numericId = room.roomNumber,
              score = score,
              level = room.roomLevel,
              liveParticipantCount = room.listenersCount,
              ownerName = owner?.nickname?.ifBlank { room.ownerName } ?: room.ownerName,
              ownerAvatarUrl = owner?.avatarUrl.orEmpty().ifBlank { room.ownerAvatar }
            )
          }
      }

      else -> emptyList()
    }
  }

  val screenBg = when (selectedType) {
    RankingType.CP -> Brush.verticalGradient(listOf(Color(0xFF4C1158), Color(0xFF28083B), Color(0xFF12041E)))
    RankingType.CHARM -> Brush.verticalGradient(listOf(Color(0xFF3F0C3F), Color(0xFF1B082E), Color(0xFF0A0415)))
    RankingType.ROOM -> Brush.verticalGradient(listOf(Color(0xFF063229), Color(0xFF12102C), Color(0xFF090516)))
    else -> Brush.verticalGradient(listOf(Color(0xFF351D04), Color(0xFF190C2A), Color(0xFF090414)))
  }

  Scaffold(
    topBar = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .background(Color(0xFF110722))
          .statusBarsPadding()
      ) {
        LivoTopBar(
          title = "MILO Rankings",
          actions = {
            LivoBrandLogo(size = 30.dp, showGlow = false)
            Spacer(modifier = Modifier.width(12.dp))
          }
        )

        com.example.ui.screens.region.RegionFilterChipBar(
          selectedRegionCode = selectedRegionCode,
          selectedCountryCode = selectedCountryCode,
          onSelectRegion = { selectedRegionCode = it },
          onSelectCountry = { selectedCountryCode = it },
          modifier = Modifier.padding(bottom = 4.dp)
        )

        // Category Selector: Wealth | Charm | Room | CP
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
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
              color = if (sel) pillAccent else Color(0x441E1038),
              border = BorderStroke(1.dp, if (sel) Color(0xFFFFF59D) else pillAccent.copy(alpha = 0.45f)),
              modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(999.dp))
                .clickable { selectedType = type }
                .testTag("ranking_tab_${type.name.lowercase()}")
            ) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 16.dp)) {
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

        // Unified Glowing Golden DAILY | WEEKLY | MONTHLY Tabs (Wealth / Charm / Room)
        if (selectedType != RankingType.CP) {
          PremiumPeriodTabsBar(
            selectedPeriod = selectedPeriod,
            enabledPeriods = enabledPeriods,
            accentColor = when (selectedType) {
              RankingType.CHARM -> Color(0xFFF9A8D4)
              RankingType.ROOM -> Color(0xFF6EE7B7)
              else -> Color(0xFFFFD54F)
            },
            onSelectPeriod = { selectedPeriod = it }
          )
        }
      }
    },
    containerColor = Color(0xFF0A0414)
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(screenBg)
        .padding(innerPadding)
    ) {
      if (selectedType == RankingType.CP) {
        CpRankingContent(
          repository = repository,
          onOpenUserProfile = onOpenUserProfile
        )
      } else {
        // Sharp, demo-free dark golden candlelit palace hall backdrop for Wealth, Charm, and Room
        Image(
          painter = painterResource(id = R.drawable.img_rankings_hall_bg),
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize()
        )
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                listOf(Color(0x281B0F02), Color.Transparent, Color(0x660C0602), Color(0xBB0A0501))
              )
            )
        )

        MiloPullToRefreshBox(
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
            .testTag("rankings_pull_refresh")
        ) {
          PremiumRankingContent(
            entries = premiumEntries,
            rankingType = selectedType,
            config = rankingConfig,
            emptyTitle = "No ${selectedPeriod.name.lowercase().replaceFirstChar { it.uppercase() }} ${selectedType.name.lowercase().replaceFirstChar { it.uppercase() }} Rankings Yet",
            emptyDescription = "Real rankings appear automatically as gifts and room activity occur.",
            onEntryClick = { entry ->
              if (selectedType == RankingType.ROOM) {
                onOpenRoom(entry.entityId)
              } else {
                usersById[entry.entityId]?.let(onOpenUserProfile) ?: coroutineScope.launch {
                  repository.getUserById(entry.entityId)?.let(onOpenUserProfile)
                }
              }
            }
          )
        }
      }
    }
  }
}

private fun selectedTypeOrDefault(types: List<RankingType>): RankingType =
  types.firstOrNull { it == RankingType.WEALTH } ?: types.first()
