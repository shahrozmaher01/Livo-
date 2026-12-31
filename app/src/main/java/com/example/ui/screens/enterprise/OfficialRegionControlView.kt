package com.example.ui.screens.enterprise

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.components.UserAvatar
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Official-Owner-Only Region & Country Control Panel.
 * Manager, Super Admin, Admin, BD, Assistant Official, and all other roles are strictly denied.
 */
@Composable
fun OfficialRegionControlView(repository: LivoRepository) {
  val currentUser by repository.currentUser.collectAsStateWithLifecycle()
  val isOfficialOwner = currentUser?.isSuperOfficialAdmin() == true

  if (!isOfficialOwner) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = Color(0xFF2E1218),
      border = BorderStroke(1.dp, Color(0xFFFF5252).copy(alpha = 0.6f)),
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp)
        .testTag("official_region_access_denied")
    ) {
      Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        Icon(Icons.Default.Security, contentDescription = null, tint = Color(0xFFFF7070), modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(10.dp))
        Text("Restricted to Official Owner", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Spacer(Modifier.height(4.dp))
        Text(
          "Manager, Super Admin, Admin, BD, Assistant Official, and other roles cannot reassign locked user regions or countries.",
          color = Color(0xFFFFC2C2),
          fontSize = 12.sp
        )
      }
    }
    return
  }

  val scope = rememberCoroutineScope()
  var livoIdInput by remember { mutableStateOf("") }
  var targetUser by remember { mutableStateOf<UserEntity?>(null) }
  var lookupError by remember { mutableStateOf<String?>(null) }
  var isSearching by remember { mutableStateOf(false) }

  var selectedRegion by remember { mutableStateOf<MiloRegion?>(null) }
  var selectedCountry by remember { mutableStateOf<RegionCountry?>(null) }
  var reasonInput by remember { mutableStateOf("") }
  var isSubmitting by remember { mutableStateOf(false) }
  var statusMessage by remember { mutableStateOf<String?>(null) }
  var isStatusError by remember { mutableStateOf(false) }
  var showOnlyTargetHistory by remember { mutableStateOf(false) }

  val allHistory by repository.regionEngine.observeAllHistory(200)
    .collectAsStateWithLifecycle(initialValue = emptyList())
  val displayedHistory = remember(allHistory, showOnlyTargetHistory, targetUser) {
    if (showOnlyTargetHistory && targetUser != null) {
      allHistory.filter { it.targetUserId == targetUser?.id || it.targetLivoId == targetUser?.livoId }
    } else {
      allHistory
    }
  }
  val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .padding(horizontal = 14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    contentPadding = PaddingValues(vertical = 12.dp)
  ) {
    // Banner
    item {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF1A1432),
        border = BorderStroke(1.dp, LivoGold.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = LivoGold, modifier = Modifier.size(28.dp))
          Spacer(Modifier.width(12.dp))
          Column {
            Text("Region & Country Control", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text("Official Owner exclusive • Audited permanent reassignment", color = TextSecondary, fontSize = 11.sp)
          }
        }
      }
    }

    // Search user by MILO ID
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        OutlinedTextField(
          value = livoIdInput,
          onValueChange = { livoIdInput = it.filter { ch -> ch.isDigit() } },
          label = { Text("Search User by MILO ID") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Color(0xFF17132A),
            unfocusedContainerColor = Color(0xFF17132A),
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White
          ),
          modifier = Modifier
            .weight(1f)
            .testTag("official_region_search_id_input")
        )
        Button(
          onClick = {
            val id = livoIdInput.toLongOrNull()
            if (id == null) {
              lookupError = "Enter a valid numeric MILO ID."
              return@Button
            }
            isSearching = true
            lookupError = null
            statusMessage = null
            scope.launch {
              val found = repository.regionEngine.findTargetUserByLivoId(id)
              isSearching = false
              if (found == null) {
                targetUser = null
                lookupError = "No user found with MILO ID $id."
              } else {
                targetUser = found
                val currentRegion = RegionCountryCatalog.findRegion(found.regionCode)
                  ?: RegionCountryCatalog.regionForCountry(found.countryCode)
                selectedRegion = currentRegion
                selectedCountry = RegionCountryCatalog.findCountry(found.countryCode)
              }
            }
          },
          enabled = !isSearching,
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
          modifier = Modifier
            .height(54.dp)
            .testTag("official_region_search_btn")
        ) {
          if (isSearching) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
          else Icon(Icons.Default.Search, contentDescription = "Search")
        }
      }
      if (lookupError != null) {
        Spacer(Modifier.height(6.dp))
        Text(lookupError.orEmpty(), color = Color(0xFFFF7A7A), fontSize = 12.sp)
      }
    }

    // Target user card + Reassignment form
    if (targetUser != null) {
      val user = targetUser!!
      val currentCountry = RegionCountryCatalog.findCountry(user.countryCode)
      val currentRegion = RegionCountryCatalog.findRegion(user.regionCode) ?: currentCountry?.region

      item {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = Color(0xFF17132A),
          border = BorderStroke(1.dp, LivoViolet.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              UserAvatar(photoUrl = user.avatarUrl, size = 46.dp)
              Spacer(Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(user.nickname, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text("ID: ${user.livoId} • Role: ${user.role.displayName}", color = TextSecondary, fontSize = 11.sp)
              }
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (user.regionLocked) Color(0xFF213C2F) else Color(0xFF3E2C1A)
              ) {
                Text(
                  if (user.regionLocked) "LOCKED" else "UNLOCKED",
                  color = if (user.regionLocked) Color(0xFF4BE39A) else LivoGold,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
              }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            Text(
              "Current: ${currentCountry?.flag ?: "🌍"} ${currentCountry?.name ?: "Unset"} • ${currentRegion?.displayName ?: "Unset"}",
              color = Color.White,
              fontSize = 13.sp,
              fontWeight = FontWeight.SemiBold
            )

            Text("1. Select New Region", color = LivoGold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(RegionCountryCatalog.REGIONS, key = { it.code }) { reg ->
                val isSel = selectedRegion?.code == reg.code
                FilterChip(
                  selected = isSel,
                  onClick = {
                    selectedRegion = reg
                    selectedCountry = null
                  },
                  label = { Text("${reg.emoji} ${reg.shortName}", fontSize = 12.sp) },
                  modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("official_region_pick_${reg.code}")
                )
              }
            }

            if (selectedRegion != null) {
              val regionCountries = remember(selectedRegion) {
                RegionCountryCatalog.countriesInRegion(selectedRegion!!.code)
              }
              Text("2. Select New Country (${selectedRegion!!.displayName})", color = LivoGold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
              LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(regionCountries, key = { it.code }) { c ->
                  val isSel = selectedCountry?.code == c.code
                  FilterChip(
                    selected = isSel,
                    onClick = { selectedCountry = c },
                    label = { Text("${c.flag} ${c.name}", fontSize = 12.sp) },
                    modifier = Modifier
                      .heightIn(min = 48.dp)
                      .testTag("official_country_pick_${c.code}")
                  )
                }
              }
            }

            OutlinedTextField(
              value = reasonInput,
              onValueChange = { reasonInput = it.take(300) },
              label = { Text("Required Reason for Change") },
              placeholder = { Text("e.g. Verified relocation ticket #1234", color = TextSecondary) },
              minLines = 2,
              colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color(0xFF100D1E),
                unfocusedContainerColor = Color(0xFF100D1E),
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
              ),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("official_region_reason_input")
            )

            Button(
              onClick = {
                val reg = selectedRegion ?: return@Button
                val cty = selectedCountry ?: return@Button
                isSubmitting = true
                statusMessage = null
                scope.launch {
                  val res = repository.regionEngine.officialReassignUserRegion(
                    targetLivoId = user.livoId,
                    newRegionCode = reg.code,
                    newCountryCode = cty.code,
                    reason = reasonInput
                  )
                  isSubmitting = false
                  res.onSuccess {
                    targetUser = repository.regionEngine.findTargetUserByLivoId(user.livoId)
                    reasonInput = ""
                    isStatusError = false
                    statusMessage = "Reassigned ${user.nickname} to ${cty.flag} ${cty.name} (${reg.displayName})."
                  }.onFailure { err ->
                    isStatusError = true
                    statusMessage = err.message ?: "Reassignment failed."
                  }
                }
              },
              enabled = !isSubmitting && selectedRegion != null && selectedCountry != null && reasonInput.trim().length >= 3,
              shape = RoundedCornerShape(12.dp),
              colors = ButtonDefaults.buttonColors(containerColor = LivoGold),
              modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("official_region_confirm_reassign_btn")
            ) {
              if (isSubmitting) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.Black, strokeWidth = 2.dp)
              } else {
                Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = Color.Black)
                Spacer(Modifier.width(8.dp))
                Text("Confirm Official Reassignment", color = Color.Black, fontWeight = FontWeight.Bold)
              }
            }

            if (statusMessage != null) {
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isStatusError) Color(0xFF3A1219) else Color(0xFF143525),
                modifier = Modifier.fillMaxWidth()
              ) {
                Text(
                  statusMessage.orEmpty(),
                  color = if (isStatusError) Color(0xFFFFB4B4) else Color(0xFF8FF5BE),
                  fontSize = 12.sp,
                  modifier = Modifier.padding(10.dp)
                )
              }
            }
          }
        }
      }
    }

    // History Header & Filter
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text("Change History (${displayedHistory.size})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        if (targetUser != null) {
          FilterChip(
            selected = showOnlyTargetHistory,
            onClick = { showOnlyTargetHistory = !showOnlyTargetHistory },
            label = { Text("This User Only", fontSize = 11.sp) },
            modifier = Modifier.heightIn(min = 48.dp)
          )
        }
      }
    }

    if (displayedHistory.isEmpty()) {
      item {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = Color(0xFF151126),
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            "No region lock or reassignment records yet.",
            color = TextSecondary,
            fontSize = 12.sp,
            modifier = Modifier.padding(18.dp)
          )
        }
      }
    } else {
      items(displayedHistory, key = { it.id }) { h ->
        val isOfficial = h.actionType == RegionChangeHistoryEntity.ACTION_OFFICIAL_REASSIGN
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = Color(0xFF161229),
          border = BorderStroke(1.dp, if (isOfficial) LivoGold.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.08f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                "${h.targetUserName} (ID: ${h.targetLivoId})",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
              )
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isOfficial) LivoGold.copy(alpha = 0.2f) else LivoViolet.copy(alpha = 0.25f)
              ) {
                Text(
                  if (isOfficial) "OFFICIAL" else "LOCK",
                  color = if (isOfficial) LivoGold else Color(0xFFD8C6FF),
                  fontSize = 9.sp,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
              }
            }
            Text(
              "${h.previousCountryName.ifBlank { "Unset" }} (${h.previousRegionName.ifBlank { "Unset" }}) → ${h.newCountryName} (${h.newRegionName})",
              color = Color(0xFF9BE7FF),
              fontSize = 12.sp,
              fontWeight = FontWeight.Medium
            )
            Text("Reason: ${h.reason}", color = TextSecondary, fontSize = 11.sp)
            Text(
              "By ${h.changedByName} (${h.changedByRole}) • ${dateFmt.format(Date(h.timestamp))}",
              color = TextSecondary.copy(alpha = 0.8f),
              fontSize = 10.sp
            )
          }
        }
      }
    }
  }
}
