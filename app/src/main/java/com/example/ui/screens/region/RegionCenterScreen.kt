package com.example.ui.screens.region

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.data.repository.RegionStats
import com.example.ui.components.UserAvatar
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class RegionCenterTab(val label: String) {
  ROOMS("Rooms"),
  USERS("Users"),
  AGENCIES("Agencies"),
  RANKINGS("Rankings"),
  EVENTS("Events")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegionCenterScreen(
  repository: LivoRepository,
  onBack: () -> Unit,
  onEnterRoom: (String) -> Unit,
  onOpenUserProfile: (UserEntity) -> Unit,
  onOpenAgency: (String) -> Unit,
  onRequestInitialLock: (() -> Unit)? = null
) {
  val currentUser by repository.currentUser.collectAsStateWithLifecycle()
  val userRegion = remember(currentUser?.regionCode, currentUser?.countryCode) {
    RegionCountryCatalog.findRegion(currentUser?.regionCode)
      ?: RegionCountryCatalog.regionForCountry(currentUser?.countryCode)
  }

  var searchQuery by remember { mutableStateOf("") }
  var selectedRegion by remember { mutableStateOf<MiloRegion?>(userRegion) }
  var selectedCountry by remember { mutableStateOf<RegionCountry?>(null) }
  var activeTab by remember { mutableStateOf(RegionCenterTab.ROOMS) }
  var rankingTypeWealth by remember { mutableStateOf(true) }

  // Real regional counts from Room DB
  var regionStats by remember { mutableStateOf<Map<String, RegionStats>>(emptyMap()) }
  LaunchedEffect(Unit) {
    val map = mutableMapOf<String, RegionStats>()
    RegionCountryCatalog.REGIONS.forEach { reg ->
      map[reg.code] = repository.regionEngine.getRegionCounts(reg)
    }
    regionStats = map
  }

  val activeRegionCode = selectedRegion?.code.orEmpty()
  val activeCountryCode = selectedCountry?.code.orEmpty()

  val rooms by repository.regionEngine.observeRooms(activeRegionCode, activeCountryCode)
    .collectAsStateWithLifecycle(initialValue = emptyList())
  val users by repository.regionEngine.observeUsers(activeRegionCode, activeCountryCode)
    .collectAsStateWithLifecycle(initialValue = emptyList())
  val agencies by repository.regionEngine.observeAgencies(activeRegionCode, activeCountryCode)
    .collectAsStateWithLifecycle(initialValue = emptyList())
  val wealthRankings by repository.regionEngine.observeWealthRankings(activeRegionCode, activeCountryCode)
    .collectAsStateWithLifecycle(initialValue = emptyList())
  val charmRankings by repository.regionEngine.observeCharmRankings(activeRegionCode, activeCountryCode)
    .collectAsStateWithLifecycle(initialValue = emptyList())
  val events by repository.regionEngine.observeEvents(activeRegionCode, activeCountryCode)
    .collectAsStateWithLifecycle(initialValue = emptyList())

  val filteredRegions = remember(searchQuery) {
    RegionCountryCatalog.searchRegions(searchQuery)
  }
  val countriesForFilter = remember(selectedRegion, searchQuery) {
    RegionCountryCatalog.searchCountries(searchQuery, selectedRegion?.code)
  }

  Scaffold(
    containerColor = Color(0xFF0A0816),
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF0F0B20)),
        navigationIcon = {
          IconButton(
            onClick = onBack,
            modifier = Modifier
              .size(48.dp)
              .testTag("region_center_back")
          ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
          }
        },
        title = {
          Column {
            Text("Region Center", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(
              "8 Global Regions • Country Communities",
              color = TextSecondary,
              fontSize = 11.sp
            )
          }
        },
        actions = {
          if (currentUser?.regionLocked == true) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = Color(0xFF1F382E),
              border = BorderStroke(1.dp, Color(0xFF39D98A).copy(alpha = 0.55f)),
              modifier = Modifier.padding(end = 10.dp)
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
              ) {
                Icon(Icons.Default.Lock, contentDescription = "Locked", tint = Color(0xFF39D98A), modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                  "${currentUser?.countryFlag.orEmpty()} ${currentUser?.countryCode.orEmpty()}",
                  color = Color.White,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold
                )
              }
            }
          }
        }
      )
    }
  ) { padding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .widthIn(max = 600.dp),
      contentPadding = PaddingValues(14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      // User's locked assignment card
      item {
        val myCountry = RegionCountryCatalog.findCountry(currentUser?.countryCode)
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = Color.Transparent,
          border = BorderStroke(1.dp, LivoViolet.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Box(
            modifier = Modifier
              .background(
                Brush.horizontalGradient(listOf(Color(0xFF1E163B), Color(0xFF121024)))
              )
              .padding(14.dp)
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(myCountry?.flag ?: "🌍", fontSize = 30.sp)
              Spacer(Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  if (currentUser?.regionLocked == true) "Your Locked Region & Country" else "Region Not Locked Yet",
                  color = if (currentUser?.regionLocked == true) LivoGold else Color(0xFFFFAB91),
                  fontSize = 11.sp,
                  fontWeight = FontWeight.SemiBold
                )
                Text(
                  if (myCountry != null && userRegion != null) {
                    "${myCountry.name} • ${userRegion.displayName}"
                  } else {
                    "Select your permanent region & country"
                  },
                  color = Color.White,
                  fontWeight = FontWeight.Bold,
                  fontSize = 15.sp
                )
                if (currentUser?.regionLocked == true) {
                  Text(
                    "Only Official Owner can reassign locked accounts.",
                    color = TextSecondary,
                    fontSize = 11.sp
                  )
                }
              }
              if (currentUser?.regionLocked == true) {
                Icon(Icons.Default.Lock, contentDescription = "Locked", tint = LivoGold)
              } else if (onRequestInitialLock != null) {
                Button(
                  onClick = onRequestInitialLock,
                  shape = RoundedCornerShape(10.dp),
                  colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
                  modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("region_center_lock_now_btn")
                ) {
                  Text("Set Now", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
              }
            }
          }
        }
      }

      // Global Search bar
      item {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text("Search regions or countries (e.g. Turkey, UAE, Pakistan)...", color = TextSecondary) },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextSecondary) },
          trailingIcon = {
            if (searchQuery.isNotBlank()) {
              IconButton(
                onClick = { searchQuery = "" },
                modifier = Modifier.size(48.dp)
              ) {
                Icon(Icons.Default.Close, contentDescription = "Clear", tint = TextSecondary)
              }
            }
          },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Color(0xFF17132A),
            unfocusedContainerColor = Color(0xFF17132A),
            focusedBorderColor = LivoViolet,
            unfocusedBorderColor = Color.White.copy(alpha = 0.12f),
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White
          ),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("region_center_search_input")
        )
      }

      // 8 Regional Cards (horizontal carousel)
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text("Regions (${filteredRegions.size})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
          if (selectedRegion != null || selectedCountry != null) {
            TextButton(
              onClick = {
                selectedRegion = null
                selectedCountry = null
              },
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("region_center_all_btn")
            ) {
              Text("Show Global", color = LivoGold, fontSize = 12.sp)
            }
          }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          items(filteredRegions, key = { it.code }) { region ->
            val isSelected = selectedRegion?.code == region.code
            val accent = Color(region.accentColorHex)
            val stats = regionStats[region.code]
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = if (isSelected) accent.copy(alpha = 0.22f) else Color(0xFF161229),
              border = BorderStroke(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) accent else Color.White.copy(alpha = 0.1f)
              ),
              modifier = Modifier
                .width(164.dp)
                .clickable {
                  selectedRegion = if (isSelected) null else region
                  selectedCountry = null
                }
                .testTag("region_card_${region.code}")
            ) {
              Column(modifier = Modifier.padding(12.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text(region.emoji, fontSize = 24.sp)
                  Text(
                    "${RegionCountryCatalog.countriesInRegion(region.code).size} countries",
                    color = accent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                  )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                  region.displayName,
                  color = Color.White,
                  fontWeight = FontWeight.Bold,
                  fontSize = 13.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                  "${stats?.userCount ?: 0} users • ${stats?.roomCount ?: 0} rooms",
                  color = TextSecondary,
                  fontSize = 10.sp
                )
              }
            }
          }
        }
      }

      // Country chips (flag + name)
      item {
        Text(
          text = selectedRegion?.let { "Countries in ${it.displayName} (${countriesForFilter.size})" }
            ?: "All Countries (${countriesForFilter.size})",
          color = Color.White,
          fontWeight = FontWeight.SemiBold,
          fontSize = 13.sp
        )
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(countriesForFilter, key = { it.code }) { country ->
            val isSelected = selectedCountry?.code == country.code
            val accent = Color(country.region.accentColorHex)
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = if (isSelected) accent.copy(alpha = 0.28f) else Color(0xFF19152D),
              border = BorderStroke(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) accent else Color.White.copy(alpha = 0.1f)
              ),
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .heightIn(min = 48.dp)
                .clickable {
                  if (isSelected) {
                    selectedCountry = null
                  } else {
                    selectedCountry = country
                    selectedRegion = country.region
                  }
                }
                .testTag("country_chip_${country.code}")
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(country.flag, fontSize = 16.sp)
                Spacer(Modifier.width(6.dp))
                Text(country.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
              }
            }
          }
        }
      }

      // Active filter summary + 5 community tabs
      item {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          RegionCenterTab.entries.forEach { tab ->
            val isSelected = activeTab == tab
            FilterChip(
              selected = isSelected,
              onClick = { activeTab = tab },
              label = { Text(tab.label, fontWeight = FontWeight.SemiBold, fontSize = 12.sp) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = LivoViolet,
                selectedLabelColor = Color.White,
                containerColor = Color(0xFF18132B),
                labelColor = TextSecondary
              ),
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("region_tab_${tab.name}")
            )
          }
        }
      }

      // Tab Content (100% real DB records)
      when (activeTab) {
        RegionCenterTab.ROOMS -> {
          if (rooms.isEmpty()) {
            item { RegionEmptyCard("No active voice rooms in this region/country yet.") }
          } else {
            items(rooms, key = { it.id }) { room ->
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF161229),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { onEnterRoom(room.id) }
                  .testTag("region_room_${room.id}")
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  UserAvatar(photoUrl = room.coverUrl.ifBlank { room.ownerAvatar }, size = 48.dp)
                  Spacer(Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(room.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                      "${room.ownerCountryFlag} ${room.ownerName} • ${room.category.displayName}",
                      color = TextSecondary,
                      fontSize = 12.sp,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                  }
                  Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = LivoViolet.copy(alpha = 0.25f)
                  ) {
                    Text(
                      "${room.listenersCount + room.occupiedSeatsCount} live",
                      color = Color(0xFFD9C7FF),
                      fontSize = 11.sp,
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                  }
                }
              }
            }
          }
        }

        RegionCenterTab.USERS -> {
          if (users.isEmpty()) {
            item { RegionEmptyCard("No users registered in this region/country yet.") }
          } else {
            items(users, key = { it.id }) { user ->
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF161229),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { onOpenUserProfile(user) }
                  .testTag("region_user_${user.livoId}")
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  UserAvatar(photoUrl = user.avatarUrl, size = 44.dp)
                  Spacer(Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text("${user.countryFlag} ${user.nickname}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("ID: ${user.livoId} • Lv.${user.level}", color = TextSecondary, fontSize = 12.sp)
                  }
                  if (user.regionLocked) {
                    Icon(Icons.Default.Lock, contentDescription = "Locked", tint = LivoGold, modifier = Modifier.size(16.dp))
                  }
                }
              }
            }
          }
        }

        RegionCenterTab.AGENCIES -> {
          if (agencies.isEmpty()) {
            item { RegionEmptyCard("No active agencies in this region/country yet.") }
          } else {
            items(agencies, key = { it.id }) { agency ->
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF161229),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { onOpenAgency(agency.id) }
                  .testTag("region_agency_${agency.id}")
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  UserAvatar(photoUrl = agency.logoUrl, size = 44.dp)
                  Spacer(Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text("${agency.countryFlag} ${agency.name}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("Code: ${agency.agencyCode} • ${agency.totalMembers} members", color = TextSecondary, fontSize = 12.sp)
                  }
                  Icon(Icons.Default.ChevronRight, contentDescription = "Open", tint = TextSecondary)
                }
              }
            }
          }
        }

        RegionCenterTab.RANKINGS -> {
          item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilterChip(
                selected = rankingTypeWealth,
                onClick = { rankingTypeWealth = true },
                label = { Text("Wealth") },
                modifier = Modifier.heightIn(min = 48.dp)
              )
              FilterChip(
                selected = !rankingTypeWealth,
                onClick = { rankingTypeWealth = false },
                label = { Text("Charm") },
                modifier = Modifier.heightIn(min = 48.dp)
              )
            }
          }
          val list = if (rankingTypeWealth) wealthRankings else charmRankings
          if (list.isEmpty()) {
            item { RegionEmptyCard("No ranked users in this region/country yet.") }
          } else {
            items(list.withIndex().toList(), key = { it.value.id }) { (idx, user) ->
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF161229),
                border = BorderStroke(1.dp, if (idx < 3) LivoGold.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.08f)),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { onOpenUserProfile(user) }
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Box(
                    modifier = Modifier
                      .size(28.dp)
                      .clip(CircleShape)
                      .background(if (idx == 0) LivoGold else if (idx == 1) Color(0xFFC0C0C0) else if (idx == 2) Color(0xFFCD7F32) else Color(0xFF282242)),
                    contentAlignment = Alignment.Center
                  ) {
                    Text("${idx + 1}", color = if (idx < 3) Color.Black else Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                  }
                  Spacer(Modifier.width(10.dp))
                  UserAvatar(photoUrl = user.avatarUrl, size = 40.dp)
                  Spacer(Modifier.width(10.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text("${user.countryFlag} ${user.nickname}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("ID: ${user.livoId}", color = TextSecondary, fontSize = 11.sp)
                  }
                  Text(
                    if (rankingTypeWealth) "${user.wealthScore}" else "${user.charmScore}",
                    color = LivoGold,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                  )
                }
              }
            }
          }
        }

        RegionCenterTab.EVENTS -> {
          if (events.isEmpty()) {
            item { RegionEmptyCard("No live or scheduled events in this region/country yet.") }
          } else {
            items(events, key = { it.id }) { ev ->
              val fmt = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()) }
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF161229),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { onEnterRoom(ev.roomId) }
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Icon(Icons.Default.Event, contentDescription = null, tint = LivoGold, modifier = Modifier.size(28.dp))
                  Spacer(Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text("${ev.countryFlag} ${ev.title}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("${ev.roomTitle} • ${fmt.format(Date(ev.scheduledAt))}", color = TextSecondary, fontSize = 12.sp)
                  }
                  Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (ev.status == "LIVE") Color(0xFF8B1A2A) else Color(0xFF282242)
                  ) {
                    Text(ev.status, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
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
private fun RegionEmptyCard(message: String) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = Color(0xFF151126),
    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier.padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Icon(Icons.Default.Public, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(32.dp))
      Spacer(Modifier.height(8.dp))
      Text(message, color = TextSecondary, fontSize = 13.sp)
    }
  }
}
