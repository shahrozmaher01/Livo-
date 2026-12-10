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
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.HomeBannerEntity
import com.example.data.model.ReelEntity
import com.example.data.model.RoomCategory
import com.example.data.model.RoomEntity
import com.example.data.model.UserEntity
import com.example.data.repository.LivoRepository
import com.example.ui.components.*
import com.example.ui.localization.livoStr
import com.example.ui.screens.reels.LivoMediaThumbnailImage
import com.example.ui.screens.reels.ReelsScreen
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
  repository: LivoRepository,
  onOpenRoom: (String) -> Unit,
  onOpenSearch: () -> Unit,
  onOpenWallet: () -> Unit,
  onOpenRankings: () -> Unit,
  onOpenNotifications: () -> Unit,
  onOpenEvents: () -> Unit,
  onOpenAgency: () -> Unit,
  onOpenReels: () -> Unit = {},
  onOpenVipCenter: () -> Unit = {},
  onOpenCpDetails: () -> Unit = {},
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
  val allUsers by repository.observeAllUsers().collectAsState(initial = emptyList())
  val reelsList by repository.reels.collectAsState()
  val ownerCountryById = remember(allUsers) {
    allUsers.associate { it.id to it.countryCode }
  }

  var selectedCategory by remember { mutableStateOf("All") }
  var showCreateRoomDialog by remember { mutableStateOf(false) }
  var showAllRoomsDialog by remember { mutableStateOf(false) }
  var selectedReelIndex by remember { mutableStateOf<Int?>(null) }
  var selectedBannerDetails by remember { mutableStateOf<HomeBannerEntity?>(null) }

  val filteredRooms = remember(activeRooms, selectedCategory, ownerCountryById) {
    when (selectedCategory) {
      "All" -> activeRooms
      "Pakistan" -> activeRooms.filter {
        ownerCountryById[it.ownerId].equals("PK", ignoreCase = true) ||
          it.title.contains("Pakistan", ignoreCase = true)
      }
      "India" -> activeRooms.filter {
        ownerCountryById[it.ownerId].equals("IN", ignoreCase = true) ||
          it.title.contains("India", ignoreCase = true)
      }
      "Bangladesh" -> activeRooms.filter {
        ownerCountryById[it.ownerId].equals("BD", ignoreCase = true) ||
          it.title.contains("Bangladesh", ignoreCase = true)
      }
      "Nepal" -> activeRooms.filter {
        ownerCountryById[it.ownerId].equals("NP", ignoreCase = true) ||
          it.title.contains("Nepal", ignoreCase = true)
      }
      else -> activeRooms.filter { it.category.displayName == selectedCategory }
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

      // 2. Clean Brand Header (Crowned 'L' + "L Voice" only, unwanted video/shortcut icons removed)
      item {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Start,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable { onOpenVipCenter() }
          ) {
            Image(
              painter = painterResource(id = R.drawable.ic_l_voice_crown),
              contentDescription = "L Voice Emblem",
              contentScale = ContentScale.Fit,
              modifier = Modifier.size(38.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "L Voice",
              color = Color(0xFFF3C775),
              fontSize = 22.sp,
              fontWeight = FontWeight.Bold,
              fontStyle = FontStyle.Italic,
              letterSpacing = 0.5.sp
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

      // 5. Top Categories Header
      item {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp)
        ) {
          Text(
            text = "Top Categories",
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp
          )

          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable { showAllRoomsDialog = true }
          ) {
            Text(
              text = "More",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontSize = 13.sp
            )
            Spacer(modifier = Modifier.width(2.dp))
            Text(
              text = ">",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontSize = 12.sp
            )
          }
        }
      }

      // 6. Top Categories Chips (Two-row layout as in screenshot)
      item {
        Column(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
        ) {
          // Row 1: All, Pakistan, India
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            CategoryChip(
              title = "All",
              emoji = "🔥",
              isSelected = selectedCategory == "All",
              modifier = Modifier.weight(1.1f),
              onClick = { selectedCategory = "All" }
            )
            CategoryChip(
              title = "Pakistan",
              emoji = "🇵🇰",
              isSelected = selectedCategory == "Pakistan",
              modifier = Modifier.weight(1.3f),
              onClick = { selectedCategory = "Pakistan" }
            )
            CategoryChip(
              title = "India",
              emoji = "🇮🇳",
              isSelected = selectedCategory == "India",
              modifier = Modifier.weight(1.2f),
              onClick = { selectedCategory = "India" }
            )
          }

          // Row 2: Bangladesh, Nepal
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            CategoryChip(
              title = "Bangladesh",
              emoji = "🇧🇩",
              isSelected = selectedCategory == "Bangladesh",
              modifier = Modifier.weight(1.4f),
              onClick = { selectedCategory = "Bangladesh" }
            )
            CategoryChip(
              title = "Nepal",
              emoji = "🇳🇵",
              isSelected = selectedCategory == "Nepal",
              modifier = Modifier.weight(1.2f),
              onClick = { selectedCategory = "Nepal" }
            )
            Spacer(modifier = Modifier.weight(1.2f))
          }
        }
      }

      // 7. User-Uploaded LIVO Media Section (Hidden when no real reels exist)
      if (reelsList.isNotEmpty()) {
        item {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 10.dp)
          ) {
            Icon(
              painter = painterResource(id = R.drawable.ic_reel),
              contentDescription = "LIVO",
              tint = MaterialTheme.colorScheme.onBackground,
              modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "LIVO",
              color = MaterialTheme.colorScheme.onBackground,
              fontWeight = FontWeight.Bold,
              fontSize = 18.sp
            )
          }
        }

        item {
          Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp)
          ) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              ReelCardItem(
                reel = reelsList[0],
                modifier = Modifier.weight(1f),
                onClick = { selectedReelIndex = 0 }
              )
              if (reelsList.size > 1) {
                ReelCardItem(
                  reel = reelsList[1],
                  modifier = Modifier.weight(1f),
                  onClick = { selectedReelIndex = 1 }
                )
              } else {
                Spacer(modifier = Modifier.weight(1f))
              }
            }

            if (reelsList.size > 2) {
              Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                ReelCardItem(
                  reel = reelsList[2],
                  modifier = Modifier.weight(1f),
                  onClick = { selectedReelIndex = 2 }
                )
                if (reelsList.size > 3) {
                  ReelCardItem(
                    reel = reelsList[3],
                    modifier = Modifier.weight(1f),
                    onClick = { selectedReelIndex = 3 }
                  )
                } else {
                  Spacer(modifier = Modifier.weight(1f))
                }
              }
            }
          }
        }
      }

      // 8. Active Voice Rooms List (Strictly real rooms created by authenticated users)
      item {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 8.dp)
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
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
              fontSize = 16.sp
            )
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            TextButton(
              onClick = { showCreateRoomDialog = true },
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
              modifier = Modifier.testTag("home_header_create_room")
            ) {
              Icon(
                imageVector = Icons.Default.Add,
                contentDescription = livoStr("home_create_room", "Create Room"),
                tint = GoldAccent,
                modifier = Modifier.size(16.dp)
              )
              Spacer(modifier = Modifier.width(3.dp))
              Text(
                text = livoStr("home_create_room", "Create"),
                color = GoldAccent,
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
                text = if (selectedCategory == "All") {
                  "Only rooms created by real users appear here. Start your own live room now!"
                } else {
                  "No active rooms in $selectedCategory right now."
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
              )
              Spacer(modifier = Modifier.height(18.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (selectedCategory != "All") {
                  OutlinedButton(
                    onClick = { selectedCategory = "All" },
                    shape = RoundedCornerShape(14.dp)
                  ) {
                    Text("Show All", color = GoldAccent, fontWeight = FontWeight.SemiBold)
                  }
                }
                Button(
                  onClick = { showCreateRoomDialog = true },
                  shape = RoundedCornerShape(14.dp),
                  colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
                  contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                  modifier = Modifier.testTag("home_create_room_button")
                ) {
                  Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(
                    text = "+ Create Room",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                  )
                }
              }
            }
          }
        }
      } else {
        val uniqueRooms = filteredRooms.distinctBy { it.id }
        val roomRows = uniqueRooms.chunked(4)
        items(roomRows, key = { row -> row.joinToString("_") { it.id } }) { rowRooms ->
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 5.dp)
          ) {
            rowRooms.forEach { room ->
              HomeRoomGridTile(
                room = room,
                onClick = { onOpenRoom(room.id) },
                modifier = Modifier.weight(1f)
              )
            }
            repeat(4 - rowRooms.size) {
              Spacer(modifier = Modifier.weight(1f))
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

    // Full-screen Reel Viewer Dialog when tapped
    if (selectedReelIndex != null) {
      Box(modifier = Modifier.fillMaxSize()) {
        ReelsScreen(
          repository = repository,
          initialReelIndex = selectedReelIndex ?: 0,
          onBackClick = { selectedReelIndex = null }
        )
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

    // All Rooms / More Categories Dialog
    if (showAllRoomsDialog) {
      AlertDialog(
        onDismissRequest = { showAllRoomsDialog = false },
        containerColor = DarkCardBg,
        title = {
          Text("All Voice Categories", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
        },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RoomCategory.values().forEach { cat ->
              val emoji = when (cat) {
                RoomCategory.CHAT -> "💬"
                RoomCategory.MUSIC -> "🎵"
                RoomCategory.GAMING -> "🎮"
                RoomCategory.KARAOKE -> "🎤"
                RoomCategory.DATING -> "💖"
                RoomCategory.RADIO -> "📻"
              }
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = themeState.elevatedCardColor,
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable {
                    selectedCategory = cat.displayName
                    showAllRoomsDialog = false
                  }
              ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                  Text(emoji, fontSize = 20.sp)
                  Spacer(modifier = Modifier.width(10.dp))
                  Column {
                    Text(cat.displayName, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("Browse active rooms", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                  }
                }
              }
            }
          }
        },
        confirmButton = {
          TextButton(onClick = { showAllRoomsDialog = false }) {
            Text("Close", color = GoldAccent)
          }
        }
      )
    }
  }
}

@Composable
private fun HomeRoomGridTile(
  room: RoomEntity,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val dpUrl = room.coverUrl.ifBlank { room.ownerAvatar }
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = modifier
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
      .padding(vertical = 2.dp)
      .testTag("home_room_grid_tile_${room.id}")
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(1f)
        .clip(RoundedCornerShape(14.dp))
        .background(MaterialTheme.colorScheme.surface)
        .border(BorderStroke(1.dp, Color(0xFFF5BA42).copy(alpha = 0.32f)), RoundedCornerShape(14.dp))
    ) {
      if (dpUrl.isNotBlank()) {
        AsyncImage(
          model = dpUrl,
          contentDescription = room.title,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize()
        )
      } else {
        LivoBrandLogo(size = 44.dp, showGlow = false)
      }
    }
    Spacer(modifier = Modifier.height(5.dp))
    Text(
      text = room.title,
      color = MaterialTheme.colorScheme.onBackground,
      fontSize = 11.sp,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = androidx.compose.ui.text.style.TextAlign.Center,
      modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp)
    )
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
        AsyncImage(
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

@Composable
private fun CategoryChip(
  title: String,
  emoji: String,
  isSelected: Boolean,
  modifier: Modifier = Modifier,
  onClick: () -> Unit
) {
  val themeState = LocalLivoThemeState.current
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = if (isSelected) Color(0xFFE5A93C).copy(alpha = 0.18f) else themeState.cardColor,
    border = BorderStroke(
      width = if (isSelected) 1.2.dp else 0.8.dp,
      color = if (isSelected) Color(0xFFE5A93C) else themeState.borderColor
    ),
    modifier = modifier
      .height(38.dp)
      .clickable(onClick = onClick)
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
      modifier = Modifier
        .fillMaxSize()
        .padding(horizontal = 10.dp)
    ) {
      Text(text = emoji, fontSize = 13.sp)
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = title,
        color = if (isSelected) Color(0xFFE5A93C) else MaterialTheme.colorScheme.onSurface,
        fontSize = 12.sp,
        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
        maxLines = 1
      )
    }
  }
}

@Composable
private fun ReelCardItem(
  reel: ReelEntity,
  modifier: Modifier = Modifier,
  onClick: () -> Unit
) {
  val themeState = LocalLivoThemeState.current
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
    border = BorderStroke(0.8.dp, themeState.borderColor),
    modifier = modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
  ) {
    Column {
      // Reel Video Cover Box
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .aspectRatio(1.15f)
          .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
      ) {
        LivoMediaThumbnailImage(
          thumbnailUrl = reel.thumbnailUrl,
          fallbackDrawableName = reel.coverDrawableName,
          contentDescription = reel.caption,
          modifier = Modifier.fillMaxSize()
        )

        // Bottom gradient for view count readability
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                colors = listOf(
                  Color.Transparent,
                  Color(0xAA000000)
                ),
                startY = 60f
              )
            )
        )

        // "Reel" Pill Badge at Top Right
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = Color(0x99000000),
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(6.dp)
        ) {
          Text(
            text = "Reel",
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
          )
        }

        // Bottom Stats Row (Play icon + Views on left, Duration on right)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier
            .fillMaxWidth()
            .align(Alignment.BottomCenter)
            .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Default.PlayArrow,
              contentDescription = null,
              tint = Color.White,
              modifier = Modifier.size(12.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
              text = formatReelCount(reel.viewsCount),
              color = Color.White,
              fontSize = 10.sp,
              fontWeight = FontWeight.SemiBold
            )
          }

          Text(
            text = "00:${reel.durationSec.toString().padStart(2, '0')}",
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Normal
          )
        }
      }

      // LIVO Caption Below Image
      Text(
        text = reel.caption,
        color = MaterialTheme.colorScheme.onSurface,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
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
  var selectedCategory by remember { mutableStateOf(RoomCategory.CHAT) }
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
              AsyncImage(
                model = croppedCoverUri,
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
        Text("Room Category", color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(RoomCategory.values()) { cat ->
            FilterChip(
              selected = selectedCategory == cat,
              onClick = { if (!isSubmitting) selectedCategory = cat },
              label = { Text(cat.displayName, fontSize = 11.sp) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = Color(0xFFF5BA42),
                selectedLabelColor = Color.Black,
                containerColor = themeState.cardColor,
                labelColor = MaterialTheme.colorScheme.onSurface
              )
            )
          }
        }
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
              onCreate(title.trim(), announcement.trim(), selectedCategory, croppedCoverUri!!)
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
            AsyncImage(
              model = banner.imageUrl,
              contentDescription = banner.title,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize()
            )
            Box(
              modifier = Modifier
                .fillMaxSize()
                .background(Brush.horizontalGradient(listOf(Color(0xBB000000), Color(0x33000000))))
            )
          }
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
