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
        title = "My Room • Recent • Followed",
        onBackClick = onBackClick
      )
    },
    containerColor = themeState.screenContainerColor
  ) { innerPadding ->
    PullToRefreshBox(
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
        start = 16.dp,
        end = 16.dp,
        top = 12.dp,
        bottom = 32.dp
      ),
      verticalArrangement = Arrangement.spacedBy(16.dp),
      modifier = Modifier
        .fillMaxSize()
        .testTag("rooms_hub_screen")
    ) {
      // =========================================================================
      // SECTION 1: MY ROOM
      // =========================================================================
      item {
        Text(
          text = "MY ROOM",
          color = LivoGold,
          fontSize = 12.sp,
          fontWeight = FontWeight.ExtraBold,
          letterSpacing = 1.sp,
          modifier = Modifier.testTag("rooms_hub_my_room_header")
        )
        Spacer(modifier = Modifier.height(8.dp))

        val owned = myRoom
        if (owned != null) {
          val isLive = owned.isActive && owned.status.equals("ACTIVE", ignoreCase = true)
          val dpSrc = owned.dpBase64.ifBlank { owned.coverBase64 }.ifBlank { owned.coverUrl }.ifBlank { owned.ownerAvatar }
          Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0E1428)),
            border = BorderStroke(1.dp, if (isLive) SpeakingGreen.copy(alpha = 0.65f) else LivoViolet.copy(alpha = 0.45f)),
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
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0xFF131A35), Color(0xFF0B1022))))
                .padding(16.dp)
            ) {
              // 4x4 Square DP
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .size(124.dp)
                  .aspectRatio(1f)
                  .clip(RoundedCornerShape(18.dp))
                  .background(Color(0xFF1A2242))
                  .border(1.5.dp, LivoCyan.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
              ) {
                if (dpSrc.isNotBlank()) {
                  LivoMediaImage(
                    model = dpSrc,
                    contentDescription = owned.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                  )
                } else {
                  LivoBrandLogo(size = 56.dp, showGlow = false)
                }

                // LIVE / OFFLINE Pill
                RoomStatusPill(
                  isLive = isLive,
                  modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                )
              }

              Spacer(modifier = Modifier.height(10.dp))

              Text(
                text = owned.title,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              Spacer(modifier = Modifier.height(4.dp))
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Text(
                  text = "ID: ${owned.roomNumber}",
                  color = LivoCyanLight,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.SemiBold
                )
                Text(
                  text = if (isLive) "• ${owned.listenersCount} online" else "• Tap to go LIVE",
                  color = if (isLive) SpeakingGreen else TextSecondary,
                  fontSize = 12.sp
                )
              }
            }
          }
        } else {
          Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0E1428)),
            border = BorderStroke(1.dp, LivoViolet.copy(alpha = 0.5f)),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("rooms_hub_create_my_room_card")
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
            ) {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .size(64.dp)
                  .clip(RoundedCornerShape(16.dp))
                  .background(LivoViolet.copy(alpha = 0.25f))
              ) {
                Icon(
                  imageVector = Icons.Default.AddHome,
                  contentDescription = "Create My Room",
                  tint = LivoCyanLight,
                  modifier = Modifier.size(32.dp)
                )
              }
              Text(
                text = "You haven't created your personal room yet",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
              )
              Text(
                text = "Create your permanent Livo voice room to host friends anytime with a single tap.",
                color = TextSecondary,
                fontSize = 12.sp
              )
              Button(
                onClick = { showCreateMyRoomDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .testTag("rooms_hub_create_my_room_button")
              ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Create My Room", fontWeight = FontWeight.Bold)
              }
            }
          }
        }
      }

      // =========================================================================
      // SECTION 2: RECENTLY VISITED ROOMS
      // =========================================================================
      item {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = "RECENTLY VISITED ROOMS (${recentRooms.size})",
            color = LivoCyanLight,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.sp,
            modifier = Modifier.testTag("rooms_hub_recent_header")
          )
          if (recentRooms.isNotEmpty()) {
            TextButton(
              onClick = { showClearRecentConfirm = true },
              modifier = Modifier.testTag("rooms_hub_clear_recent_button")
            ) {
              Icon(Icons.Default.DeleteSweep, contentDescription = "Clear Recent History", tint = LivoRose, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Clear History", color = LivoRose, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
      }

      if (recentRooms.isEmpty()) {
        item {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF0E1428),
            border = BorderStroke(0.8.dp, DarkSurfaceBorder),
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              text = "Rooms you visit will appear here automatically (last 20).",
              color = TextSecondary,
              fontSize = 12.5.sp,
              modifier = Modifier.padding(16.dp)
            )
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

      // =========================================================================
      // SECTION 3: FOLLOWED ROOMS
      // =========================================================================
      item {
        Text(
          text = "FOLLOWED ROOMS (${followedRooms.size})",
          color = SpeakingGreen,
          fontSize = 12.sp,
          fontWeight = FontWeight.ExtraBold,
          letterSpacing = 1.sp,
          modifier = Modifier.testTag("rooms_hub_followed_header")
        )
      }

      if (followedRooms.isEmpty()) {
        item {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF0E1428),
            border = BorderStroke(0.8.dp, DarkSurfaceBorder),
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              text = "Tap Follow inside any voice room to save it here across devices.",
              color = TextSecondary,
              fontSize = 12.5.sp,
              modifier = Modifier.padding(16.dp)
            )
          }
        }
      } else {
        items(followedRooms, key = { "followed_${it.roomId}" }) { item ->
          RoomsHubEntryRow(
            item = item,
            testTag = "rooms_hub_followed_item_${item.roomId}",
            trailingAction = {
              OutlinedButton(
                onClick = { pendingUnfollowItem = item },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(0.8.dp, LivoRose.copy(alpha = 0.6f)),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier
                  .heightIn(min = 40.dp)
                  .testTag("rooms_hub_unfollow_${item.roomId}")
              ) {
                Text("Unfollow", color = LivoRose, fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
      title = { Text("Unfollow ${target.roomName}?", color = Color.White, fontWeight = FontWeight.Bold) },
      text = { Text("This room will be removed from your Followed Rooms list.", color = TextSecondary, fontSize = 13.sp) },
      confirmButton = {
        Button(
          onClick = {
            val rid = target.roomId
            pendingUnfollowItem = null
            scope.launch {
              repository.unfollowRoom(rid)
              Toast.makeText(context, "Unfollowed ${target.roomName}", Toast.LENGTH_SHORT).show()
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
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = Color(0xFF0E1428)),
    border = BorderStroke(0.9.dp, if (item.isLive) SpeakingGreen.copy(alpha = 0.45f) else DarkSurfaceBorder),
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .testTag(testTag)
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp)
    ) {
      // 4x4 Square Room DP
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(64.dp)
          .aspectRatio(1f)
          .clip(RoundedCornerShape(14.dp))
          .background(Color(0xFF18203D))
          .border(0.8.dp, LivoCyan.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
      ) {
        if (item.roomDp.isNotBlank()) {
          LivoMediaImage(
            model = item.roomDp,
            contentDescription = item.roomName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
          )
        } else {
          LivoBrandLogo(size = 36.dp, showGlow = false)
        }
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = item.roomName,
          color = Color.White,
          fontWeight = FontWeight.Bold,
          fontSize = 14.5.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          RoomStatusPill(isLive = item.isLive)
          if (item.roomNumber > 0L) {
            Text(
              text = "ID: ${item.roomNumber}",
              color = LivoCyanLight,
              fontSize = 11.sp
            )
          }
          if (item.isLive) {
            Text(
              text = "• ${item.listenersCount} online",
              color = SpeakingGreen,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold
            )
          }
        }
      }

      if (trailingAction != null) {
        trailingAction()
      } else {
        Icon(
          imageVector = Icons.Default.ChevronRight,
          contentDescription = "Open ${item.roomName}",
          tint = LivoCyanLight
        )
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
    shape = RoundedCornerShape(8.dp),
    color = if (isLive) Color(0xCC064E3B) else Color(0xCC1E293B),
    border = BorderStroke(0.6.dp, if (isLive) SpeakingGreen.copy(alpha = 0.7f) else Color(0xFF475569)),
    modifier = modifier
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
      Box(
        modifier = Modifier
          .size(5.dp)
          .clip(CircleShape)
          .background(if (isLive) SpeakingGreen else Color(0xFF94A3B8))
      )
      Spacer(modifier = Modifier.width(4.dp))
      Text(
        text = if (isLive) "LIVE" else "OFFLINE",
        color = if (isLive) SpeakingGreen else Color(0xFFCBD5E1),
        fontSize = 8.5.sp,
        fontWeight = FontWeight.ExtraBold
      )
    }
  }
}
