package com.example.ui.screens.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AdminBadgeConfigEntity
import com.example.data.model.LivoCustomIdDisplayCache
import com.example.data.model.RegionCountryCatalog
import com.example.data.model.RoomEntity
import com.example.data.model.UserEntity
import com.example.data.model.isSuperOfficialAdmin
import com.example.data.repository.LivoRepository
import com.example.data.repository.observeAdminBadgeConfig
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SearchScreen(
  repository: LivoRepository,
  onOpenRoom: (String) -> Unit,
  onOpenUserProfile: (UserEntity) -> Unit,
  onBackClick: () -> Unit
) {
  val coroutineScope = rememberCoroutineScope()
  var searchQuery by remember { mutableStateOf("") }
  var selectedTab by remember { mutableStateOf(0) } // 0: Rooms, 1: Users

  val currentUser by repository.currentUser.collectAsState()
  val isOfficialOwner = currentUser?.isSuperOfficialAdmin() == true
  val viewerRegionCode = remember(currentUser?.regionCode, currentUser?.countryCode) {
    currentUser?.regionCode?.ifBlank {
      RegionCountryCatalog.regionForCountry(currentUser?.countryCode)?.code.orEmpty()
    }.orEmpty()
  }

  var roomResults by remember { mutableStateOf<List<RoomEntity>>(emptyList()) }
  var userResults by remember { mutableStateOf<List<UserEntity>>(emptyList()) }
  var otherRegionMatchFound by remember { mutableStateOf(false) }
  var isSearching by remember { mutableStateOf(false) }
  val adminBadgeCfg by repository.managerAssets.observeAdminBadgeConfig().collectAsState(initial = AdminBadgeConfigEntity())
  val levelProgressMap by repository.charmWealthLevels.observeAllProgressMap().collectAsState(initial = emptyMap())

  // Refresh active rooms once asynchronously on open instead of blocking every keystroke
  LaunchedEffect(Unit) {
    runCatching { repository.refreshHomeRooms() }
  }

  LaunchedEffect(searchQuery, selectedTab, viewerRegionCode, isOfficialOwner) {
    val q = searchQuery.trim()
    if (q.isBlank()) {
      roomResults = emptyList()
      userResults = emptyList()
      otherRegionMatchFound = false
      isSearching = false
      return@LaunchedEffect
    }
    isSearching = true
    delay(120L)
    if (selectedTab == 0) {
      val rawRooms = repository.searchRooms(q)
      if (isOfficialOwner || viewerRegionCode.isBlank()) {
        roomResults = rawRooms
        otherRegionMatchFound = false
      } else {
        val sameRegion = rawRooms.filter { r ->
          val roomRegion = r.regionCode.ifBlank {
            RegionCountryCatalog.regionForCountry(r.countryCode)?.code.orEmpty()
          }
          roomRegion.isBlank() || roomRegion.equals(viewerRegionCode, ignoreCase = true)
        }
        roomResults = sameRegion
        otherRegionMatchFound = sameRegion.isEmpty() && rawRooms.isNotEmpty()
      }
    } else {
      val rawUsers = repository.searchUsers(q)
      if (isOfficialOwner || viewerRegionCode.isBlank()) {
        userResults = rawUsers
        otherRegionMatchFound = false
      } else {
        val sameRegion = rawUsers.filter { u ->
          val uRegion = u.regionCode.ifBlank {
            RegionCountryCatalog.regionForCountry(u.countryCode)?.code.orEmpty()
          }
          uRegion.isBlank() || uRegion.equals(viewerRegionCode, ignoreCase = true)
        }
        userResults = sameRegion
        otherRegionMatchFound = sameRegion.isEmpty() && rawUsers.isNotEmpty()
      }
    }
    isSearching = false
  }

  val themeState = LocalLivoThemeState.current

  Scaffold(
    topBar = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
      ) {
        LivoTopBar(
          title = "Search MILO",
          onBackClick = onBackClick,
          actions = {
            LivoBrandLogo(size = 30.dp, showGlow = false)
            Spacer(modifier = Modifier.width(12.dp))
          }
        )
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = {
            Text(if (selectedTab == 0) "Enter Room ID or Room Name..." else "Enter MILO ID or Nickname...")
          },
          leadingIcon = {
            Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
          },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = themeState.elevatedCardColor,
            unfocusedContainerColor = themeState.elevatedCardColor,
            focusedBorderColor = LivoViolet,
            unfocusedBorderColor = themeState.borderColor
          ),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
        )

        TabRow(
          selectedTabIndex = selectedTab,
          containerColor = themeState.topBarContainerColor,
          contentColor = MaterialTheme.colorScheme.onSurface
        ) {
          Tab(
            selected = selectedTab == 0,
            onClick = { selectedTab = 0 },
            text = { Text("Voice Rooms (${roomResults.size})", fontWeight = FontWeight.SemiBold) },
            icon = { Icon(Icons.Default.MeetingRoom, contentDescription = null) }
          )
          Tab(
            selected = selectedTab == 1,
            onClick = { selectedTab = 1 },
            text = { Text("Users (${userResults.size})", fontWeight = FontWeight.SemiBold) },
            icon = { Icon(Icons.Default.Person, contentDescription = null) }
          )
        }
      }
    },
    containerColor = themeState.screenContainerColor
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
    ) {
      if (isSearching) {
        CircularProgressIndicator(
          color = LivoViolet,
          modifier = Modifier.align(Alignment.Center)
        )
      } else if (searchQuery.isBlank()) {
        EmptyStateView(
          icon = Icons.Default.Search,
          title = "Search Voice Rooms or Users",
          description = "Find your friends using their unique 8-digit MILO ID or join live parties by Room ID."
        )
      } else if (selectedTab == 0) {
        if (roomResults.isEmpty()) {
          if (otherRegionMatchFound) {
            EmptyStateView(
              icon = Icons.Default.MeetingRoom,
              title = "Not your region",
              description = "Room '$searchQuery' belongs to another region and cannot be opened from your region."
            )
          } else {
            EmptyStateView(
              icon = Icons.Default.MeetingRoom,
              title = "No rooms found",
              description = "No active voice rooms matched '$searchQuery' in your region."
            )
          }
        } else {
          val sortedRooms = remember(roomResults) {
            roomResults.sortedWith(
              compareByDescending<RoomEntity> {
                it.isActive && it.status.equals("ACTIVE", ignoreCase = true) && it.listenersCount >= 1
              }.thenByDescending { it.listenersCount }
            )
          }
          LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            items(sortedRooms, key = { it.id }) { room ->
              RoomCard(room = room, onClick = { onOpenRoom(room.id) })
            }
          }
        }
      } else {
        if (userResults.isEmpty()) {
          if (otherRegionMatchFound) {
            EmptyStateView(
              icon = Icons.Default.Person,
              title = "Not your region",
              description = "User '$searchQuery' belongs to another region and cannot be opened from your region."
            )
          } else {
            EmptyStateView(
              icon = Icons.Default.Person,
              title = "No users found",
              description = "No MILO users matched '$searchQuery' in your region."
            )
          }
        } else {
          LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            items(userResults) { user ->
              val vipLevel by repository.vip.observeActiveVipLevel(user.id).collectAsState(initial = 0)
              val activeCouple by repository.coupleAndMentions
                .observeActiveCoupleForUser(user.id)
                .collectAsState(initial = null)
              val countryInfo = remember(user.countryCode, user.countryName) {
                com.example.data.model.LivoCountries.findByCode(user.countryCode)
              }
              val countryDisplay = when {
                user.countryFlag.isNotBlank() && user.countryName.isNotBlank() -> "${user.countryFlag} ${user.countryName}"
                countryInfo != null -> "${countryInfo.flag} ${countryInfo.name}"
                else -> user.countryCode
              }
              Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
                border = androidx.compose.foundation.BorderStroke(1.dp, themeState.borderColor),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { onOpenUserProfile(user) }
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.padding(12.dp)
                ) {
                  UserAvatar(
                    photoUrl = user.avatarUrl,
                    frameUrl = user.activeFrameUrl,
                    equippedFrameId = user.equippedFrameId,
                    size = 48.dp
                  )
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Text(
                        text = user.nickname,
                        color = vipNameColor(vipLevel, MaterialTheme.colorScheme.onSurface),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                      )
                      Spacer(modifier = Modifier.width(5.dp))
                      AdminBadge(role = user.role, badgeConfig = adminBadgeCfg, size = 16.dp)
                      Spacer(modifier = Modifier.width(4.dp))
                      if (vipLevel > 0) {
                        VipBadgePill(vipLevel = vipLevel, compact = true)
                        Spacer(modifier = Modifier.width(4.dp))
                      }
                      if (activeCouple != null) {
                        CpLevelBadge(cpLevel = activeCouple!!.coupleLevel, compact = true)
                        Spacer(modifier = Modifier.width(4.dp))
                      }
                      RoleBadge(role = user.role)
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    val displayedId = remember(user.id, user.livoId) {
                      LivoCustomIdDisplayCache.displayId(user.id, user.livoId)
                    }
                    Text(
                      text = "MILO ID: $displayedId • $countryDisplay",
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val uProg = levelProgressMap[user.id]
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                      WealthLevelBadge(level = uProg?.wealthLevel ?: 1, compact = true)
                      CharmLevelBadge(level = uProg?.charmLevel ?: 1, compact = true)
                    }
                  }
                  Text(
                    text = "View",
                    color = LivoCyan,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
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
