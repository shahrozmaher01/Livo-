package com.example.ui.screens.home

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.HomeBannerEntity
import com.example.data.model.RoomCategory
import com.example.data.model.RoomEntity
import com.example.data.model.UserEntity
import com.example.data.repository.LivoRepository
import com.example.ui.components.*
import com.example.ui.localization.livoStr
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
  repository: LivoRepository,
  onOpenRoom: (String) -> Unit,
  onOpenRoomsHub: () -> Unit = {},
  onOpenSearch: () -> Unit,
  onOpenWallet: () -> Unit,
  onOpenRankings: () -> Unit,
  onOpenNotifications: () -> Unit,
  onOpenEvents: () -> Unit,
  onOpenAgency: () -> Unit,
  onOpenReels: () -> Unit = {},
  onOpenVipCenter: () -> Unit = {},
  onOpenCpDetails: () -> Unit = {},
  onOpenGreedyCat: () -> Unit = {},
  onOpenGamesHub: () -> Unit = {},
  onOpenUserProfile: (UserEntity) -> Unit = {}
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val themeState = LocalLivoThemeState.current
  val currentUser by repository.currentUser.collectAsState()
  val roomsInitialized by repository.roomsInitialized.collectAsState()
  var roomLimit by remember { mutableStateOf(16) }
  var isRefreshing by remember { mutableStateOf(false) }
  val activeRooms by remember(roomLimit) {
    repository.observeActiveRoomsPaged(roomLimit)
  }.collectAsState(initial = emptyList())
  val topRankedUsers by remember {
    repository.observeHomeTopRankings()
  }.collectAsState(initial = emptyList())
  val visibleBanners by repository.banners.observeVisibleBanners().collectAsState(initial = emptyList())
  val greedyCatConfig by repository.greedyCat.observeCatalogConfig().collectAsState(initial = null)
  val gamesGlobalSettings by repository.gamesEngine.observeGameSettings().collectAsState(initial = com.example.data.model.GameSystemSettingsEntity())
  val greedyCatOnlineCount by repository.greedyCat.observeOnlinePlayersCount().collectAsState(initial = 1)
  val allUsers by repository.observeAllUsers().collectAsState(initial = emptyList())
  val ownerCountryById = remember(allUsers) {
    allUsers.associate { it.id to it.countryCode }
  }
  val ownerFlagById = remember(allUsers) {
    allUsers.associate { it.id to it.countryFlag }
  }
  val ownerById = remember(allUsers) {
    allUsers.associateBy { it.id }
  }

  var showCreateRoomDialog by remember { mutableStateOf(false) }
  var selectedBannerDetails by remember { mutableStateOf<HomeBannerEntity?>(null) }

  val filteredRooms = remember(activeRooms) {
    activeRooms.filter {
      it.isActive && it.status.equals("ACTIVE", ignoreCase = true) && it.listenersCount >= 1
    }
  }

  val GoldAccent = Color(0xFFF5BA42)
  val DarkCardBg = themeState.cardColor
  val BorderSubtle = themeState.borderColor

  Box(
    modifier = Modifier
      .fillMaxSize()
  ) {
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
        .testTag("home_pull_refresh")
    ) {
      LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        modifier = Modifier.fillMaxSize()
      ) {
      // 1. Top Search Bar (compact mobile sizing)
      item {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 4.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .height(42.dp)
              .clip(RoundedCornerShape(22.dp))
              .background(themeState.elevatedCardColor)
              .border(BorderStroke(1.dp, BorderSubtle), RoundedCornerShape(22.dp))
              .clickable { onOpenSearch() }
              .padding(horizontal = 14.dp)
          ) {
            Icon(
              imageVector = Icons.Default.Search,
              contentDescription = "Search",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Search...",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontSize = 13.sp
            )
          }
        }
      }

      // 2. Clean Brand Header + Room Shortcut Pill (My Room • Recent • Followed)
      item {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable { onOpenVipCenter() }
          ) {
            LivoBrandLogo(
              size = 38.dp,
              showGlow = true
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Livo",
              color = Color(0xFFF3C775),
              fontSize = 22.sp,
              fontWeight = FontWeight.Bold,
              fontStyle = FontStyle.Italic,
              letterSpacing = 0.5.sp
            )
          }

          IconButton(
            onClick = {
              coroutineScope.launch {
                val res = repository.openOrCreateMyRoom()
                res.onSuccess { room ->
                  onOpenRoom(room.id)
                }.onFailure { err ->
                  if (err.message == "CREATE_MY_ROOM_REQUIRED") {
                    showCreateRoomDialog = true
                  } else {
                    Toast.makeText(context, err.message ?: "Unable to open My Room", Toast.LENGTH_SHORT).show()
                  }
                }
              }
            },
            modifier = Modifier
              .size(48.dp)
              .clip(CircleShape)
              .background(themeState.elevatedCardColor)
              .border(BorderStroke(1.dp, LivoCyan.copy(alpha = 0.45f)), CircleShape)
              .testTag("home_rooms_hub_shortcut")
          ) {
            Icon(
              imageVector = Icons.Default.MeetingRoom,
              contentDescription = "Open My Room",
              tint = LivoCyanLight,
              modifier = Modifier.size(22.dp)
            )
          }
        }
      }

      // 3. Dynamic Database-Driven Home Banner Carousel
      if (visibleBanners.isNotEmpty()) {
        item {
          HomeBannerCarousel(
            banners = visibleBanners,
            onImpression = { bannerId ->
              coroutineScope.launch { repository.banners.recordImpression(bannerId) }
            },
            onBannerClick = { banner ->
              coroutineScope.launch {
                repository.banners.recordClick(banner.id)
                when (banner.actionType) {
                  "ROOM" -> if (banner.targetValue.isNotBlank()) {
                    val byNum = banner.targetValue.toLongOrNull()?.let { repository.getRoomByNumber(it) }
                    if (byNum != null) onOpenRoom(byNum.id) else onOpenRoom(banner.targetValue)
                  }
                  "USER_PROFILE" -> {
                    val user = banner.targetValue.toLongOrNull()?.let { livoId ->
                      allUsers.firstOrNull { it.livoId == livoId }
                    } ?: repository.getUserById(banner.targetValue)
                    if (user != null) onOpenUserProfile(user)
                  }
                  "REELS" -> onOpenReels()
                  "EVENT" -> onOpenEvents()
                  "INTERNAL_PAGE" -> when (banner.targetValue.lowercase()) {
                    "vip_center" -> onOpenVipCenter()
                    "rankings" -> onOpenRankings()
                    "wallet" -> onOpenWallet()
                    "cp_details" -> onOpenCpDetails()
                    "agency" -> onOpenAgency()
                    "greedy_cat" -> onOpenGreedyCat()
                    else -> selectedBannerDetails = banner
                  }
                  else -> selectedBannerDetails = banner
                }
              }
            }
          )
        }
      }

      // 4. Real-Time Ranking Widget Pill: Crown "Ranking >" + #1 and #2 Real Users
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = DarkCardBg),
          border = BorderStroke(1.dp, Color(0xFF423824)),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("home_ranking_card")
            .clickable { onOpenRankings() }
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 10.dp)
          ) {
            // Left "Ranking >"
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(end = 8.dp)
            ) {
              Icon(
                painter = painterResource(id = R.drawable.ic_crown),
                contentDescription = "Crown",
                tint = GoldAccent,
                modifier = Modifier.size(18.dp)
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "Ranking",
                color = GoldAccent,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
              )
              Spacer(modifier = Modifier.width(3.dp))
              Text(
                text = ">",
                color = GoldAccent,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
              )
            }

            if (topRankedUsers.isEmpty()) {
              Text(
                text = "Ranking data will appear when users become active.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
              )
            } else {
              // Real #1 and #2 users from verified database activity
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f, fill = false)
              ) {
                topRankedUsers.getOrNull(0)?.let { user1 ->
                  RankUserPodiumItem(
                    rankNumber = 1,
                    crownColor = Color(0xFFF5BA42),
                    username = user1.name,
                    score = formatReelCount(user1.score),
                    avatarUrl = user1.avatarUrl
                  )
                }
                topRankedUsers.getOrNull(1)?.let { user2 ->
                  RankUserPodiumItem(
                    rankNumber = 2,
                    crownColor = Color(0xFFE2E8F0),
                    username = user2.name,
                    score = formatReelCount(user2.score),
                    avatarUrl = user2.avatarUrl
                  )
                }
              }
            }
          }
        }
      }

      // 4b. LIVO Royal Gaming Hub Entry Banner (Dragon Tiger • Teen Patti • Casino Suite)
      item {
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = Color.Transparent,
          border = BorderStroke(1.3.dp, Color(0xFFF5B727)),
          shadowElevation = 8.dp,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .height(92.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable { onOpenGamesHub() }
            .testTag("home_royal_gaming_banner")
        ) {
          Box(modifier = Modifier.fillMaxSize()) {
            Image(
              painter = painterResource(id = R.drawable.img_game_dragon_tiger),
              contentDescription = "LIVO Royal Gaming",
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize()
            )
            Box(
              modifier = Modifier
                .fillMaxSize()
                .background(
                  Brush.horizontalGradient(
                    listOf(Color(0xEE130624), Color(0xCC21093A), Color(0x55000000))
                  )
                )
            )
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(
                    painter = painterResource(id = R.drawable.ic_crown),
                    contentDescription = null,
                    tint = Color(0xFFFFE07D),
                    modifier = Modifier.size(16.dp)
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(
                    text = "LIVO ROYAL GAMING",
                    color = Color(0xFFFFE07D),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                  text = "Dragon Tiger • Teen Patti • Slots • Roulette",
                  color = Color(0xFFF3E8FF),
                  fontSize = 11.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = "VIRTUAL COINS • DEMO PLAY",
                  color = Color(0xFFF5B727),
                  fontSize = 9.sp,
                  fontWeight = FontWeight.Bold,
                  letterSpacing = 0.7.sp
                )
              }
              Spacer(modifier = Modifier.width(8.dp))
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFF5B727),
                border = BorderStroke(1.dp, Color(0xFFFFF3B0))
              ) {
                Text(
                  text = "PLAY NOW",
                  color = Color(0xFF2B1600),
                  fontSize = 11.sp,
                  fontWeight = FontWeight.ExtraBold,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
              }
            }
          }
        }
      }

      // 5. Active Voice Rooms List (Strictly real rooms created by authenticated users)
      item {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 8.dp)
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
              imageVector = Icons.Default.GraphicEq,
              contentDescription = null,
              tint = GoldAccent,
              modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = livoStr("home_live_rooms", "Live Voice Chat Rooms"),
              color = MaterialTheme.colorScheme.onBackground,
              fontWeight = FontWeight.Bold,
              fontSize = 16.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
          Spacer(modifier = Modifier.width(8.dp))
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = LivoViolet.copy(alpha = 0.22f),
            border = BorderStroke(0.9.dp, LivoCyan.copy(alpha = 0.55f)),
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(14.dp))
              .clickable(onClick = onOpenRoomsHub)
              .testTag("home_mine_rooms_button")
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
              Icon(
                imageVector = Icons.Default.MeetingRoom,
                contentDescription = "Mine",
                tint = LivoCyanLight,
                modifier = Modifier.size(14.dp)
              )
              Text(
                text = "Mine",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }
        }
      }

      if (!roomsInitialized) {
        item {
          Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = DarkCardBg),
            border = BorderStroke(1.dp, BorderSubtle),
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 14.dp)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.Center,
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 28.dp)
            ) {
              CircularProgressIndicator(
                color = GoldAccent,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(22.dp)
              )
              Spacer(modifier = Modifier.width(12.dp))
              Text(
                text = "Loading live rooms...",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp
              )
            }
          }
        }
      } else if (filteredRooms.isEmpty()) {
        item {
          Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = DarkCardBg),
            border = BorderStroke(1.dp, BorderSubtle),
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 12.dp)
              .testTag("home_empty_rooms_card")
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center,
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 32.dp, horizontal = 20.dp)
            ) {
              Icon(
                imageVector = Icons.Default.MeetingRoom,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(54.dp)
              )
              Spacer(modifier = Modifier.height(14.dp))
              Text(
                text = "No Live Rooms Available",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
              )
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = "Only rooms created by real users appear here. Tap the My Room icon above to open yours.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
              )
            }
          }
        }
      } else {
        val uniqueRooms = filteredRooms.distinctBy { it.id }
        item {
          BoxWithConstraints(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 4.dp)
          ) {
            val columns = when {
              maxWidth >= 840.dp -> 3
              else -> 2
            }
            val rows = uniqueRooms.chunked(columns)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
              rows.forEach { rowRooms ->
                Row(
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  rowRooms.forEach { room ->
                    val owner = ownerById[room.ownerId]
                    val flag = room.ownerCountryFlag.ifBlank { ownerFlagById[room.ownerId].orEmpty() }.ifBlank { "🌍" }
                    val ownerDp = owner?.photoBase64?.ifBlank { owner.avatarUrl }.orEmpty().ifBlank { room.ownerAvatar }
                    val displayRoomNumber = owner?.livoId?.takeIf { it > 0L }
                      ?: room.ownerLivoId.takeIf { it > 0L }
                      ?: room.roomNumber
                    LiveVoiceRoomCard(
                      room = room,
                      displayRoomNumber = displayRoomNumber,
                      ownerAvatar = ownerDp,
                      countryFlag = flag,
                      onOwnerClick = owner?.let { o -> { onOpenUserProfile(o) } },
                      onClick = { onOpenRoom(room.id) },
                      modifier = Modifier.weight(1f)
                    )
                  }
                  repeat(columns - rowRooms.size) {
                    Spacer(modifier = Modifier.weight(1f))
                  }
                }
              }
            }
          }
        }
        if (activeRooms.size >= roomLimit) {
          item {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
            ) {
              OutlinedButton(
                onClick = { roomLimit += 16 },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.5f))
              ) {
                Text(
                  text = livoStr("home_load_more", "Load More Rooms"),
                  color = GoldAccent,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.SemiBold
                )
              }
            }
          }
        }
      }
      }
    }

    // Create Room Dialog
    if (showCreateRoomDialog) {
      var isCreatingRoom by remember { mutableStateOf(false) }
      var createError by remember { mutableStateOf<String?>(null) }
      CreateRoomDialog(
        isSubmitting = isCreatingRoom,
        errorMessage = createError,
        onDismiss = { if (!isCreatingRoom) showCreateRoomDialog = false },
        onCreate = { title, announcement, category, croppedCoverUri ->
          isCreatingRoom = true
          createError = null
          coroutineScope.launch {
            val res = repository.createRoomWithImageUpload(
              title = title,
              category = category,
              coverImageUri = croppedCoverUri,
              announcement = announcement
            )
            isCreatingRoom = false
            res.onSuccess { created ->
              showCreateRoomDialog = false
              onOpenRoom(created.id)
            }.onFailure { err ->
              createError = err.message ?: "Failed to create room"
            }
          }
        }
      )
    }

    if (selectedBannerDetails != null) {
      val b = selectedBannerDetails!!
      AlertDialog(
        onDismissRequest = { selectedBannerDetails = null },
        containerColor = DarkCardBg,
        title = { Text(b.title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (b.subtitle.isNotBlank()) Text(b.subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            if (b.targetValue.isNotBlank()) Text(b.targetValue, color = LivoCyanLight, fontSize = 12.sp)
          }
        },
        confirmButton = {
          Button(onClick = { selectedBannerDetails = null }, colors = ButtonDefaults.buttonColors(containerColor = GoldAccent)) {
            Text("Close", color = Color.Black, fontWeight = FontWeight.Bold)
          }
        }
      )
    }
  }
}

@Composable
private fun LiveVoiceRoomCard(
  room: RoomEntity,
  displayRoomNumber: Long = room.roomNumber,
  ownerAvatar: String,
  countryFlag: String,
  onOwnerClick: (() -> Unit)? = null,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val coverSrc = room.dpBase64.ifBlank { room.coverUrl }.ifBlank { ownerAvatar }
  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = Color(0xFF0E1428)),
    border = BorderStroke(1.dp, LivoViolet.copy(alpha = 0.35f)),
    modifier = modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .testTag("home_room_grid_tile_${room.id}")
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .background(
          Brush.verticalGradient(
            listOf(Color(0xFF0B1022), Color(0xFF151936))
          )
        )
        .padding(8.dp)
    ) {
      // 4x4 Square Room Cover Artwork + LIVE / Flag / Count / Mic badges
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .fillMaxWidth()
          .aspectRatio(1f)
          .clip(RoundedCornerShape(14.dp))
          .background(Color(0xFF141B35))
          .border(BorderStroke(1.dp, LivoCyan.copy(alpha = 0.35f)), RoundedCornerShape(14.dp))
      ) {
        if (coverSrc.isNotBlank()) {
          LivoMediaImage(
            model = coverSrc,
            contentDescription = room.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
          )
        } else {
          LivoBrandLogo(size = 56.dp, showGlow = false)
        }

        // Top-Start: LIVE badge
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = Color(0xCC064E3B),
          border = BorderStroke(0.6.dp, SpeakingGreen.copy(alpha = 0.7f)),
          modifier = Modifier
            .align(Alignment.TopStart)
            .padding(6.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
          ) {
            Box(
              modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(SpeakingGreen)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
              text = "LIVE",
              color = SpeakingGreen,
              fontSize = 8.5.sp,
              fontWeight = FontWeight.ExtraBold
            )
          }
        }

        // Top-End: Country Flag
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = Color(0xAA090D1F),
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(6.dp)
        ) {
          Text(
            text = countryFlag,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
          )
        }

        // Bottom-Start: Participants count
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = Color(0xBB090D1F),
          border = BorderStroke(0.6.dp, LivoCyan.copy(alpha = 0.45f)),
          modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(6.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
          ) {
            Icon(
              imageVector = Icons.Default.GraphicEq,
              contentDescription = "Participants",
              tint = LivoCyanLight,
              modifier = Modifier.size(11.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
              text = "${room.listenersCount}",
              color = Color.White,
              fontSize = 10.sp,
              fontWeight = FontWeight.Bold
            )
          }
        }

        // Bottom-End: Small Mic icon
        Surface(
          shape = CircleShape,
          color = Color(0xBB090D1F),
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(6.dp)
            .size(22.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Default.Mic,
              contentDescription = "Voice Room",
              tint = LivoCyanLight,
              modifier = Modifier.size(12.dp)
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(7.dp))

      // Room Title cleanly below the square DP
      Text(
        text = room.title,
        color = Color.White,
        fontSize = 13.5.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth()
      )

      Spacer(modifier = Modifier.height(3.dp))

      // Owner DP + Owner Name + Room ID
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .weight(1f)
            .then(
              if (onOwnerClick != null) {
                Modifier
                  .clip(RoundedCornerShape(8.dp))
                  .clickable(onClick = onOwnerClick)
                  .testTag("home_room_owner_dp_${room.ownerId}")
              } else Modifier
            )
        ) {
          LivoMediaImage(
            model = ownerAvatar,
            contentDescription = room.ownerName,
            contentScale = ContentScale.Crop,
            placeholderIcon = Icons.Default.Person,
            modifier = Modifier
              .size(16.dp)
              .clip(CircleShape)
              .border(0.8.dp, LivoCyan.copy(alpha = 0.7f), CircleShape)
          )
          Spacer(modifier = Modifier.width(5.dp))
          Text(
            text = room.ownerName,
            color = Color(0xFFCBD5E1),
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
          text = "$displayRoomNumber",
          color = LivoCyanLight,
          fontSize = 10.sp,
          fontWeight = FontWeight.SemiBold
        )
      }
    }
  }
}

@Composable
private fun RankUserPodiumItem(
  rankNumber: Int,
  crownColor: Color,
  username: String,
  score: String,
  avatarRes: Int? = null,
  avatarUrl: String? = null
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(5.dp),
    modifier = Modifier.widthIn(max = 118.dp)
  ) {
    // Avatar with mini crown overlay
    Box(
      contentAlignment = Alignment.TopStart,
      modifier = Modifier.size(32.dp)
    ) {
      if (!avatarUrl.isNullOrBlank()) {
        LivoMediaImage(
          model = avatarUrl,
          contentDescription = "$username Rank $rankNumber Avatar",
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .size(28.dp)
            .align(Alignment.Center)
            .clip(CircleShape)
            .border(1.2.dp, crownColor, CircleShape)
        )
      } else if (avatarRes != null) {
        Image(
          painter = painterResource(id = avatarRes),
          contentDescription = "$username Rank $rankNumber Avatar",
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .size(28.dp)
            .align(Alignment.Center)
            .clip(CircleShape)
            .border(1.2.dp, crownColor, CircleShape)
        )
      } else {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(28.dp)
            .align(Alignment.Center)
            .clip(CircleShape)
            .background(
              Brush.linearGradient(
                listOf(Color(0xFF382E1E), Color(0xFF1E1A2B))
              )
            )
            .border(1.2.dp, crownColor, CircleShape)
        ) {
          Icon(
            imageVector = Icons.Default.Person,
            contentDescription = null,
            tint = crownColor,
            modifier = Modifier.size(16.dp)
          )
        }
      }

      // Small Crown + Rank
      Surface(
        shape = CircleShape,
        color = crownColor,
        modifier = Modifier
          .size(13.dp)
          .align(Alignment.TopStart)
      ) {
        Box(contentAlignment = Alignment.Center) {
          Text(
            text = "$rankNumber",
            color = Color.Black,
            fontSize = 8.sp,
            fontWeight = FontWeight.ExtraBold
          )
        }
      }
    }

    Column {
      Text(
        text = username,
        color = MaterialTheme.colorScheme.onSurface,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      Text(
        text = "🔥 $score",
        color = Color(0xFFF5BA42),
        fontSize = 9.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1
      )
    }
  }
}



private fun formatReelCount(count: Long): String {
  return when {
    count >= 1_000_000 -> String.format(java.util.Locale.US, "%.1fM", count / 1_000_000.0).replace(".0M", "M")
    count >= 1_000 -> String.format(java.util.Locale.US, "%.1fK", count / 1_000.0).replace(".0K", "K")
    else -> "$count"
  }
}

@Composable
fun CreateRoomDialog(
  isSubmitting: Boolean = false,
  errorMessage: String? = null,
  onDismiss: () -> Unit,
  onCreate: (title: String, announcement: String, category: RoomCategory, coverImageUri: Uri) -> Unit
) {
  val themeState = LocalLivoThemeState.current
  var title by remember { mutableStateOf("") }
  var announcement by remember { mutableStateOf("") }
  var rawImageUri by remember { mutableStateOf<Uri?>(null) }
  var croppedCoverUri by remember { mutableStateOf<Uri?>(null) }
  var localError by remember { mutableStateOf<String?>(null) }

  val coverPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      rawImageUri = uri
      localError = null
    }
  }

  AlertDialog(
    onDismissRequest = { if (!isSubmitting) onDismiss() },
    containerColor = themeState.elevatedCardColor,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        LivoBrandLogo(size = 24.dp, showGlow = false)
        Spacer(modifier = Modifier.width(8.dp))
        Text("Create Voice Room", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Mandatory Room DP Picker
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(themeState.cardColor)
            .border(
              BorderStroke(
                1.dp,
                if (croppedCoverUri != null) Color(0xFFF5BA42) else themeState.borderColor
              ),
              RoundedCornerShape(14.dp)
            )
            .clickable(enabled = !isSubmitting) {
              coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            .padding(10.dp)
            .testTag("create_room_dp_picker")
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(56.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(themeState.elevatedCardColor)
              .border(1.dp, themeState.borderColor, RoundedCornerShape(12.dp))
          ) {
            if (croppedCoverUri != null) {
              LivoMediaImage(
                model = croppedCoverUri.toString(),
                contentDescription = "Room DP Preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
              )
            } else {
              Icon(
                imageVector = Icons.Default.AddAPhoto,
                contentDescription = "Select Room DP",
                tint = Color(0xFFF5BA42),
                modifier = Modifier.size(24.dp)
              )
            }
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = if (croppedCoverUri != null) "Room DP Selected" else "Select Room DP *",
              color = MaterialTheme.colorScheme.onSurface,
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp
            )
            Text(
              text = if (croppedCoverUri != null) "Tap to change & crop cover photo" else "Required: choose & crop a room cover image",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontSize = 11.sp
            )
          }
        }

        OutlinedTextField(
          value = title,
          onValueChange = {
            title = it
            localError = null
          },
          label = { Text("Room Name *") },
          placeholder = { Text("e.g. Late Night Hangout") },
          singleLine = true,
          enabled = !isSubmitting,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("create_room_title_input")
        )
        OutlinedTextField(
          value = announcement,
          onValueChange = { announcement = it },
          label = { Text("Announcement / Rules") },
          placeholder = { Text("Welcome to our voice room!") },
          enabled = !isSubmitting,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("create_room_announcement_input")
        )
        val activeError = localError ?: errorMessage
        if (!activeError.isNullOrBlank()) {
          Text(
            text = activeError,
            color = Color(0xFFEF4444),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          when {
            title.trim().isEmpty() -> localError = "Please enter a room name."
            croppedCoverUri == null -> localError = "Please select and crop a Room DP."
            else -> {
              localError = null
              onCreate(title.trim(), announcement.trim(), RoomCategory.CHAT, croppedCoverUri!!)
            }
          }
        },
        enabled = !isSubmitting,
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF5BA42)),
        modifier = Modifier.testTag("confirm_create_room_button")
      ) {
        if (isSubmitting) {
          CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Uploading...", color = Color.Black, fontWeight = FontWeight.Bold)
        } else {
          Text("Create", color = Color.Black, fontWeight = FontWeight.Bold)
        }
      }
    },
    dismissButton = {
      if (!isSubmitting) {
        TextButton(onClick = onDismiss) {
          Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    }
  )

  if (rawImageUri != null) {
    ImageCropDialog(
      sourceUri = rawImageUri!!,
      title = "Crop Room DP",
      isCircularPreview = false,
      aspectRatio = 1f,
      onCropped = { cropped ->
        croppedCoverUri = cropped
        rawImageUri = null
      },
      onDismiss = { rawImageUri = null }
    )
  }
}

@Composable
private fun HomeBannerCarousel(
  banners: List<HomeBannerEntity>,
  onImpression: (String) -> Unit,
  onBannerClick: (HomeBannerEntity) -> Unit
) {
  val pagerState = rememberPagerState(pageCount = { banners.size })

  LaunchedEffect(banners.size) {
    if (banners.size > 1) {
      while (true) {
        delay(4500L)
        val next = (pagerState.currentPage + 1) % banners.size
        pagerState.animateScrollToPage(next)
      }
    }
  }

  LaunchedEffect(pagerState.currentPage, banners) {
    banners.getOrNull(pagerState.currentPage)?.let { onImpression(it.id) }
  }

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 14.dp, vertical = 6.dp)
  ) {
    HorizontalPager(
      state = pagerState,
      modifier = Modifier
        .fillMaxWidth()
        .height(136.dp)
        .testTag("home_banner_pager")
    ) { page ->
      val banner = banners[page]
      val bgBrush = Brush.horizontalGradient(
        listOf(Color(banner.primaryColorHex), Color(banner.secondaryColorHex))
      )
      Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.8.dp, Color(0xFFF5BA42).copy(alpha = 0.45f)),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier = Modifier
          .fillMaxSize()
          .clickable { onBannerClick(banner) }
      ) {
        Box(modifier = Modifier.fillMaxSize().background(bgBrush)) {
          if (banner.imageUrl.isNotBlank()) {
            LivoMediaImage(
              model = banner.imageUrl,
              contentDescription = banner.title.ifBlank { "Promotional Banner" },
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize()
            )
          } else {
            Column(
              verticalArrangement = Arrangement.Center,
              modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.Black.copy(alpha = 0.35f)
              ) {
                Text(
                  text = banner.badgeText,
                  color = Color(0xFFFDE047),
                  fontSize = 10.sp,
                  fontWeight = FontWeight.ExtraBold,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
              }
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = banner.title,
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              if (banner.subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                  text = banner.subtitle,
                  color = Color.White.copy(alpha = 0.9f),
                  fontSize = 11.sp,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis
                )
              }
            }
          }
        }
      }
    }

    if (banners.size > 1) {
      Spacer(modifier = Modifier.height(6.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(banners.size) { idx ->
          val active = pagerState.currentPage == idx
          Box(
            modifier = Modifier
              .height(5.dp)
              .width(if (active) 16.dp else 5.dp)
              .clip(CircleShape)
              .background(if (active) Color(0xFFF5BA42) else Color(0xFF475569))
          )
        }
      }
    }
  }
}
