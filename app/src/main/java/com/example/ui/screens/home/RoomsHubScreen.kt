package com.example.ui.screens.home

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.LivoRepository
import com.example.ui.components.LivoBrandLogo
import com.example.ui.components.LivoMediaImage
import com.example.ui.components.LivoTopBar
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomsHubScreen(
  repository: LivoRepository,
  onOpenRoom: (String) -> Unit,
  onBackClick: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val userId = currentUser?.id.orEmpty()

  val myRoom by remember(userId) {
    repository.observeMyRoom(userId)
  }.collectAsState(initial = null)
  val recentRooms by remember(userId) {
    repository.observeRecentRoomsWithDetails(userId)
  }.collectAsState(initial = emptyList())
  val followedRooms by remember(userId) {
    repository.observeFollowedRoomsWithDetails(userId)
  }.collectAsState(initial = emptyList())

  var selectedTab by remember { mutableStateOf(0) } // 0: Recently, 1: Followed
  var showCreateMyRoomDialog by remember { mutableStateOf(false) }
  var isCreatingMyRoom by remember { mutableStateOf(false) }
  var createError by remember { mutableStateOf<String?>(null) }
  var isOpeningMyRoom by remember { mutableStateOf(false) }
  var showClearRecentConfirm by remember { mutableStateOf(false) }
  var isRefreshing by remember { mutableStateOf(false) }
  val themeState = LocalLivoThemeState.current
  var pendingUnfollowItem by remember { mutableStateOf<LivoRepository.RoomSummaryCardItem?>(null) }

  Scaffold(
    topBar = {
      LivoTopBar(
        title = "Mine",
        onBackClick = onBackClick,
        actions = {
          if (selectedTab == 0 && recentRooms.isNotEmpty()) {
            IconButton(
              onClick = { showClearRecentConfirm = true },
              modifier = Modifier.testTag("rooms_hub_clear_recent_button")
            ) {
              Icon(
                imageVector = Icons.Default.DeleteSweep,
                contentDescription = "Clear Recent History",
                tint = LivoRose,
                modifier = Modifier.size(20.dp)
              )
            }
          }
        }
      )
    },
    containerColor = themeState.screenContainerColor
  ) { innerPadding ->
    com.example.ui.components.MiloPullToRefreshBox(
      isRefreshing = isRefreshing,
      onRefresh = {
        if (!isRefreshing) {
          isRefreshing = true
          scope.launch {
            runCatching { repository.refreshHomeRooms() }
            delay(350)
            isRefreshing = false
          }
        }
      },
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .testTag("rooms_hub_pull_refresh")
    ) {
      LazyColumn(
        contentPadding = PaddingValues(
          start = 14.dp,
          end = 14.dp,
          top = 10.dp,
          bottom = 28.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxSize()
          .testTag("rooms_hub_screen")
      ) {
        // Global Floating Lucky Bag (LP) Banner across active rooms
        item(key = "rooms_hub_lucky_bag_global_banner") {
          com.example.ui.screens.room.LuckyBagGlobalTopBanner(
            luckyBagEngine = repository.luckyBagEngine,
            onClickEvent = { ev ->
              repository.luckyBagEngine.requestOpenPopup(ev.eventId)
              onOpenRoom(ev.roomId)
            }
          )
        }

        // =========================================================================
        // SECTION 1: COMPACT MY ROOM CARD (Room ID strictly == User ID)
        // =========================================================================
        item {
          val owned = myRoom
          val syncedMyRoomId = currentUser?.livoId?.takeIf { it > 0L }
            ?: owned?.ownerLivoId?.takeIf { it > 0L }
            ?: owned?.roomNumber
            ?: 0L

          if (owned != null) {
            val isLive = owned.isActive && owned.status.equals("ACTIVE", ignoreCase = true)
            val dpSrc = owned.dpBase64.ifBlank { owned.coverBase64 }.ifBlank { owned.coverUrl }.ifBlank { owned.ownerAvatar }
            Card(
              shape = RoundedCornerShape(16.dp),
              colors = CardDefaults.cardColors(containerColor = Color(0xFF0E1428)),
              border = BorderStroke(
                1.dp,
                if (isLive) SpeakingGreen.copy(alpha = 0.55f) else LivoViolet.copy(alpha = 0.45f)
              ),
              modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !isOpeningMyRoom) {
                  isOpeningMyRoom = true
                  scope.launch {
                    val res = repository.openOrCreateMyRoom()
                    isOpeningMyRoom = false
                    res.onSuccess { opened -> onOpenRoom(opened.id) }
                      .onFailure { err ->
                        if (err.message == "CREATE_MY_ROOM_REQUIRED") {
                          showCreateMyRoomDialog = true
                        } else {
                          Toast.makeText(context, err.message ?: "Unable to open My Room", Toast.LENGTH_SHORT).show()
                        }
                      }
                  }
                }
                .testTag("rooms_hub_my_room_card")
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .background(Brush.horizontalGradient(listOf(Color(0xFF151C3A), Color(0xFF0B1022))))
                  .padding(12.dp)
              ) {
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier
                    .size(58.dp)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF1A2242))
                    .border(1.2.dp, LivoCyan.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                ) {
                  if (dpSrc.isNotBlank()) {
                    LivoMediaImage(
                      model = dpSrc,
                      contentDescription = owned.title,
                      contentScale = ContentScale.Crop,
                      modifier = Modifier.fillMaxSize()
                    )
                  } else {
                    LivoBrandLogo(size = 32.dp, showGlow = false)
                  }
                }

                Column(
                  modifier = Modifier.weight(1f),
                  verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                  ) {
                    Text(
                      text = "MY ROOM",
                      color = LivoGold,
                      fontSize = 10.sp,
                      fontWeight = FontWeight.ExtraBold,
                      letterSpacing = 0.8.sp,
                      modifier = Modifier.testTag("rooms_hub_my_room_header")
                    )
                    RoomStatusPill(isLive = isLive)
                  }
                  Text(
                    text = owned.title,
                    color = Color.White,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                  ) {
                    Text(
                      text = "ID: $syncedMyRoomId",
                      color = LivoCyanLight,
                      fontSize = 11.5.sp,
                      fontWeight = FontWeight.SemiBold,
                      modifier = Modifier.testTag("rooms_hub_my_room_id")
                    )
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                      Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = "Live users",
                        tint = if (isLive) SpeakingGreen else TextSecondary,
                        modifier = Modifier.size(12.dp)
                      )
                      Text(
                        text = if (isLive) "${owned.listenersCount}" else "0",
                        color = if (isLive) SpeakingGreen else TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                      )
                    }
                  }
                }

                Icon(
                  imageVector = Icons.Default.ChevronRight,
                  contentDescription = "Enter My Room",
                  tint = LivoGold,
                  modifier = Modifier.size(22.dp)
                )
              }
            }
          } else {
            Card(
              shape = RoundedCornerShape(16.dp),
              colors = CardDefaults.cardColors(containerColor = Color(0xFF0E1428)),
              border = BorderStroke(1.dp, LivoViolet.copy(alpha = 0.5f)),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("rooms_hub_create_my_room_card")
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(12.dp)
              ) {
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(LivoViolet.copy(alpha = 0.25f))
                ) {
                  Icon(
                    imageVector = Icons.Default.AddHome,
                    contentDescription = "Create My Room",
                    tint = LivoCyanLight,
                    modifier = Modifier.size(26.dp)
                  )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = "My Room",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    modifier = Modifier.testTag("rooms_hub_my_room_header")
                  )
                  Text(
                    text = if (syncedMyRoomId > 0L) "ID: $syncedMyRoomId • Tap to launch" else "Create your permanent voice room",
                    color = TextSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }
                Button(
                  onClick = { showCreateMyRoomDialog = true },
                  colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
                  shape = RoundedCornerShape(10.dp),
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                  modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("rooms_hub_create_my_room_button")
                ) {
                  Text("Create", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
              }
            }
          }
        }

        // =========================================================================
        // SECTION 2: RECENTLY | FOLLOWED TABS
        // =========================================================================
        item {
          TabRow(
            selectedTabIndex = selectedTab,
            containerColor = Color(0xFF0E1428),
            contentColor = Color.White,
            indicator = { tabPositions ->
              if (selectedTab < tabPositions.size) {
                TabRowDefaults.SecondaryIndicator(
                  modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                  height = 2.5.dp,
                  color = LivoCyanLight
                )
              }
            },
            divider = {
              HorizontalDivider(color = DarkSurfaceBorder, thickness = 0.8.dp)
            },
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .border(0.8.dp, DarkSurfaceBorder, RoundedCornerShape(12.dp))
          ) {
            Tab(
              selected = selectedTab == 0,
              onClick = { selectedTab = 0 },
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("rooms_hub_tab_recently")
            ) {
              Text(
                text = "Recently",
                color = if (selectedTab == 0) Color.White else TextSecondary,
                fontSize = 13.5.sp,
                fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Medium
              )
            }
            Tab(
              selected = selectedTab == 1,
              onClick = { selectedTab = 1 },
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("rooms_hub_tab_followed")
            ) {
              Text(
                text = "Followed",
                color = if (selectedTab == 1) Color.White else TextSecondary,
                fontSize = 13.5.sp,
                fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Medium
              )
            }
          }
        }

        // =========================================================================
        // SECTION 3: TAB CONTENT (Compact Professional Room Cards)
        // =========================================================================
        if (selectedTab == 0) {
          if (recentRooms.isEmpty()) {
            item {
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF0E1428),
                border = BorderStroke(0.8.dp, DarkSurfaceBorder),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("rooms_hub_recent_empty")
              ) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp, horizontal = 16.dp)
                ) {
                  Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(30.dp)
                  )
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = "No recently visited rooms yet",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp
                  )
                  Text(
                    text = "Rooms you join will appear here automatically.",
                    color = TextSecondary,
                    fontSize = 11.5.sp
                  )
                }
              }
            }
          } else {
            items(recentRooms, key = { "recent_${it.roomId}" }) { item ->
              RoomsHubEntryRow(
                item = item,
                testTag = "rooms_hub_recent_item_${item.roomId}",
                trailingAction = null,
                onClick = {
                  scope.launch {
                    val res = repository.openFollowedOrRecentRoom(item.roomId)
                    res.onSuccess { onOpenRoom(item.roomId) }
                      .onFailure { err -> Toast.makeText(context, err.message ?: "Room unavailable", Toast.LENGTH_SHORT).show() }
                  }
                }
              )
            }
          }
        } else {
          if (followedRooms.isEmpty()) {
            item {
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF0E1428),
                border = BorderStroke(0.8.dp, DarkSurfaceBorder),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("rooms_hub_followed_empty")
              ) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp, horizontal = 16.dp)
                ) {
                  Icon(
                    imageVector = Icons.Default.FavoriteBorder,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(30.dp)
                  )
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = "No followed user rooms",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp
                  )
                  Text(
                    text = "Follow users to see their rooms appear here automatically.",
                    color = TextSecondary,
                    fontSize = 11.5.sp
                  )
                }
              }
            }
          } else {
            items(followedRooms, key = { "followed_${it.roomId}" }) { item ->
              RoomsHubEntryRow(
                item = item,
                testTag = "rooms_hub_followed_item_${item.roomId}",
                trailingAction = {
                  IconButton(
                    onClick = { pendingUnfollowItem = item },
                    modifier = Modifier.testTag("rooms_hub_unfollow_${item.roomId}")
                  ) {
                    Icon(
                      imageVector = Icons.Default.PersonRemove,
                      contentDescription = "Unfollow ${item.roomName}",
                      tint = LivoRose,
                      modifier = Modifier.size(18.dp)
                    )
                  }
                },
                onClick = {
                  scope.launch {
                    val res = repository.openFollowedOrRecentRoom(item.roomId)
                    res.onSuccess { onOpenRoom(item.roomId) }
                      .onFailure { err -> Toast.makeText(context, err.message ?: "Room unavailable", Toast.LENGTH_SHORT).show() }
                  }
                }
              )
            }
          }
        }
      }
    }
  }

  if (showCreateMyRoomDialog) {
    CreateRoomDialog(
      isSubmitting = isCreatingMyRoom,
      errorMessage = createError,
      onDismiss = { if (!isCreatingMyRoom) showCreateMyRoomDialog = false },
      onCreate = { title, announcement, category, coverUri ->
        isCreatingMyRoom = true
        createError = null
        scope.launch {
          val res = repository.createRoomWithImageUpload(
            title = title,
            category = category,
            coverImageUri = coverUri,
            announcement = announcement
          )
          isCreatingMyRoom = false
          res.onSuccess { created ->
            showCreateMyRoomDialog = false
            onOpenRoom(created.id)
          }.onFailure { err ->
            createError = err.message ?: "Unable to create My Room"
          }
        }
      }
    )
  }

  if (showClearRecentConfirm) {
    AlertDialog(
      onDismissRequest = { showClearRecentConfirm = false },
      containerColor = Color(0xFF12182D),
      title = { Text("Clear Recent History?", color = Color.White, fontWeight = FontWeight.Bold) },
      text = { Text("Remove all recently visited rooms from your history across devices?", color = TextSecondary, fontSize = 13.sp) },
      confirmButton = {
        Button(
          onClick = {
            showClearRecentConfirm = false
            scope.launch {
              repository.clearRecentRooms()
              Toast.makeText(context, "Recent rooms cleared", Toast.LENGTH_SHORT).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = LivoRose)
        ) { Text("Clear", color = Color.White, fontWeight = FontWeight.Bold) }
      },
      dismissButton = {
        TextButton(onClick = { showClearRecentConfirm = false }) { Text("Cancel", color = TextSecondary) }
      }
    )
  }

  pendingUnfollowItem?.let { target ->
    AlertDialog(
      onDismissRequest = { pendingUnfollowItem = null },
      containerColor = Color(0xFF12182D),
      title = { Text("Unfollow host of ${target.roomName}?", color = Color.White, fontWeight = FontWeight.Bold) },
      text = { Text("This will unfollow the room owner and remove their room from your Followed tab.", color = TextSecondary, fontSize = 13.sp) },
      confirmButton = {
        Button(
          onClick = {
            val ownerId = target.ownerUid
            val roomId = target.roomId
            pendingUnfollowItem = null
            scope.launch {
              if (repository.isFollowing(ownerId)) {
                repository.toggleFollow(ownerId)
              }
              repository.unfollowRoom(roomId)
              Toast.makeText(context, "Unfollowed host", Toast.LENGTH_SHORT).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = LivoRose)
        ) { Text("Unfollow", color = Color.White, fontWeight = FontWeight.Bold) }
      },
      dismissButton = {
        TextButton(onClick = { pendingUnfollowItem = null }) { Text("Cancel", color = TextSecondary) }
      }
    )
  }
}

@Composable
private fun RoomsHubEntryRow(
  item: LivoRepository.RoomSummaryCardItem,
  testTag: String,
  trailingAction: (@Composable () -> Unit)? = null,
  onClick: () -> Unit
) {
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = Color(0xFF0E1428)),
    border = BorderStroke(0.8.dp, if (item.isLive) SpeakingGreen.copy(alpha = 0.4f) else DarkSurfaceBorder),
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .testTag(testTag)
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
      // Compact Square Room DP
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(52.dp)
          .aspectRatio(1f)
          .clip(RoundedCornerShape(12.dp))
          .background(Color(0xFF18203D))
          .border(0.8.dp, LivoCyan.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
      ) {
        if (item.roomDp.isNotBlank()) {
          LivoMediaImage(
            model = item.roomDp,
            contentDescription = item.roomName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
          )
        } else {
          LivoBrandLogo(size = 28.dp, showGlow = false)
        }
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
          Text(
            text = item.roomName,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 13.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
          )
          if (item.countryFlag.isNotBlank()) {
            Text(
              text = item.countryFlag,
              fontSize = 12.sp
            )
          }
        }
        if (item.description.isNotBlank()) {
          Text(
            text = item.description,
            color = TextSecondary,
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          RoomStatusPill(isLive = item.isLive)
          if (item.roomNumber > 0L) {
            Text(
              text = "ID: ${item.roomNumber}",
              color = LivoCyanLight,
              fontSize = 10.5.sp
            )
          }
        }
      }

      Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.Center
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(3.dp),
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (item.isLive) Color(0xFF064E3B).copy(alpha = 0.7f) else Color(0xFF1E293B))
            .padding(horizontal = 7.dp, vertical = 3.dp)
        ) {
          Icon(
            imageVector = Icons.Default.GraphicEq,
            contentDescription = "Live user count",
            tint = if (item.isLive) SpeakingGreen else Color(0xFF94A3B8),
            modifier = Modifier.size(11.dp)
          )
          Text(
            text = "${item.listenersCount}",
            color = if (item.isLive) SpeakingGreen else Color(0xFFCBD5E1),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }

      if (trailingAction != null) {
        trailingAction()
      }
    }
  }
}

@Composable
private fun RoomStatusPill(
  isLive: Boolean,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(7.dp),
    color = if (isLive) Color(0xCC064E3B) else Color(0xCC1E293B),
    border = BorderStroke(0.6.dp, if (isLive) SpeakingGreen.copy(alpha = 0.7f) else Color(0xFF475569)),
    modifier = modifier
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
    ) {
      Box(
        modifier = Modifier
          .size(4.5.dp)
          .clip(CircleShape)
          .background(if (isLive) SpeakingGreen else Color(0xFF94A3B8))
      )
      Spacer(modifier = Modifier.width(3.dp))
      Text(
        text = if (isLive) "LIVE" else "OFFLINE",
        color = if (isLive) SpeakingGreen else Color(0xFFCBD5E1),
        fontSize = 8.sp,
        fontWeight = FontWeight.ExtraBold
      )
    }
  }
}
