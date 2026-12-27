package com.example.ui.screens.admin

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CustomIdAvailability
import com.example.data.model.CustomIdMigrationReport
import com.example.data.model.CustomIdUserProfile
import com.example.data.model.FlaggedDuplicateRecord
import com.example.data.model.LivoCustomIdRules
import com.example.data.model.LivoIdAuditRecord
import com.example.data.repository.LivoCustomIdRepository
import com.example.ui.components.AnimatedCustomIdBanner
import com.example.ui.components.AnimatedUserIdBanner
import com.example.ui.components.LivoMediaImage
import com.example.ui.screens.enterprise.EnterpriseColors
import com.example.ui.screens.enterprise.enterpriseTextFieldColors
import com.google.firebase.firestore.DocumentSnapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CustomIdAdminView(
  panelRoleHint: String,
  simplifiedSearchOnly: Boolean = false
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val appContext = context.applicationContext ?: context
  val customIdRepo = remember(appContext) { LivoCustomIdRepository(appContext) }

  var serverRole by remember { mutableStateOf(panelRoleHint.uppercase()) }
  var roleLoaded by remember { mutableStateOf(false) }

  var searchQuery by remember { mutableStateOf("") }
  var hasSearched by remember { mutableStateOf(false) }
  var searchResults by remember { mutableStateOf<List<CustomIdUserProfile>>(emptyList()) }
  var searchCursor by remember { mutableStateOf<DocumentSnapshot?>(null) }
  var searchHasMore by remember { mutableStateOf(false) }
  var isSearching by remember { mutableStateOf(false) }

  var selectedUser by remember { mutableStateOf<CustomIdUserProfile?>(null) }
  var auditHistory by remember { mutableStateOf<List<LivoIdAuditRecord>>(emptyList()) }
  var auditCursor by remember { mutableStateOf<DocumentSnapshot?>(null) }
  var auditHasMore by remember { mutableStateOf(false) }

  var customIdInput by remember { mutableStateOf("") }
  var availability by remember { mutableStateOf<CustomIdAvailability>(CustomIdAvailability.Empty) }
  var isCheckingAvailability by remember { mutableStateOf(false) }

  var isTemporary by remember { mutableStateOf(false) }
  var selectedDays by remember { mutableStateOf(7) }
  var customDaysText by remember { mutableStateOf("7") }

  var showConfirmDialog by remember { mutableStateOf(false) }
  var showResetConfirmDialog by remember { mutableStateOf(false) }
  var previewFontSizeSp by remember { mutableStateOf(16f) }
  var isSubmitting by remember { mutableStateOf(false) }
  var statusMessage by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

  var isMigrating by remember { mutableStateOf(false) }
  var migrationReport by remember { mutableStateOf<CustomIdMigrationReport?>(null) }
  var flaggedDuplicates by remember { mutableStateOf<List<FlaggedDuplicateRecord>>(emptyList()) }

  val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
  val allowedRangeText = remember(serverRole) { LivoCustomIdRules.allowedRangeLabel(serverRole) }
  val isSuperAdminOrOfficial = serverRole == "SUPER_ADMIN" || serverRole == "OFFICIAL"

  fun runSearch(reset: Boolean) {
    if (simplifiedSearchOnly && searchQuery.isBlank()) {
      hasSearched = false
      searchResults = emptyList()
      selectedUser = null
      return
    }
    scope.launch {
      isSearching = true
      hasSearched = true
      val res = customIdRepo.searchUsersPaginated(
        rawQuery = searchQuery,
        pageLimit = 15L,
        lastCursor = if (reset) null else searchCursor
      )
      res.onSuccess { page ->
        searchResults = if (reset) page.items else (searchResults + page.items).distinctBy { it.uid }
        searchCursor = page.lastCursor
        searchHasMore = page.hasMore
      }.onFailure { err ->
        statusMessage = false to (err.message ?: "Search failed")
      }
      isSearching = false
    }
  }

  fun loadHistory(targetUid: String?, reset: Boolean) {
    scope.launch {
      val res = customIdRepo.fetchAuditHistoryPaginated(
        targetUid = targetUid,
        pageLimit = 20L,
        lastCursor = if (reset) null else auditCursor
      )
      res.onSuccess { page ->
        auditHistory = if (reset) page.items else (auditHistory + page.items).distinctBy { it.id }
        auditCursor = page.lastCursor
        auditHasMore = page.hasMore
      }
    }
  }

  fun loadDuplicates() {
    if (!isSuperAdminOrOfficial) return
    scope.launch {
      customIdRepo.fetchFlaggedDuplicates(20L).onSuccess { flaggedDuplicates = it }
    }
  }

  fun refreshSelectedUser(uid: String) {
    scope.launch {
      customIdRepo.fetchUserProfile(uid).onSuccess { fresh ->
        if (fresh != null) {
          selectedUser = fresh
          searchResults = searchResults.map { if (it.uid == uid) fresh else it }
        }
      }
      loadHistory(uid, reset = true)
    }
  }

  LaunchedEffect(Unit) {
    val resolved = customIdRepo.resolveServerAdminRole()
    if (resolved != "USER") serverRole = resolved
    roleLoaded = true
    if (!simplifiedSearchOnly) {
      runSearch(reset = true)
      loadHistory(null, reset = true)
      if (resolved == "SUPER_ADMIN" || resolved == "OFFICIAL") {
        customIdRepo.fetchFlaggedDuplicates(20L).onSuccess { flaggedDuplicates = it }
      }
    }
  }

  // Live availability check (debounced, 1 Firestore read per check)
  LaunchedEffect(customIdInput, serverRole) {
    val candidate = customIdInput
    if (candidate.isEmpty()) {
      availability = CustomIdAvailability.Empty
      isCheckingAvailability = false
      return@LaunchedEffect
    }
    if (!LivoCustomIdRules.isValidFormat(candidate)) {
      availability = CustomIdAvailability.InvalidFormat
      isCheckingAvailability = false
      return@LaunchedEffect
    }
    if (!LivoCustomIdRules.isAllowedForRole(candidate, serverRole)) {
      availability = CustomIdAvailability.NotAllowedForRole(LivoCustomIdRules.allowedRangeLabel(serverRole))
      isCheckingAvailability = false
      return@LaunchedEffect
    }
    isCheckingAvailability = true
    delay(350)
    availability = customIdRepo.checkIdAvailability(candidate, serverRole)
    isCheckingAvailability = false
  }

  LazyColumn(
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier
      .fillMaxSize()
      .testTag("custom_id_admin_screen")
  ) {
    // Role & Spark-safe policy banner (Official Panel only)
    if (!simplifiedSearchOnly) {
      item {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
          border = BorderStroke(1.dp, EnterpriseColors.GoldBorder),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Default.Badge, contentDescription = null, tint = EnterpriseColors.GoldBright)
              Text(
                text = "Custom ID Management (Spark Firestore)",
                color = EnterpriseColors.GoldBright,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp
              )
            }
            Text(
              text = "Role: $serverRole • Allowed range: $allowedRangeText" + if (!roleLoaded) " (verifying…)" else "",
              color = EnterpriseColors.TextMain,
              fontSize = 12.5.sp,
              fontWeight = FontWeight.SemiBold
            )
            Text(
              text = "Official: 1–3 digits • Manager: 4–5 digits • Super Admin: 6–8 digits. Leading zeros preserved. Registry IDs are permanently reserved and never reassigned.",
              color = EnterpriseColors.TextMuted,
              fontSize = 11.sp
            )
          }
        }
      }
    }

    // Inline feedback banner
    if (statusMessage != null) {
      val (ok, msg) = statusMessage!!
      item {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = if (ok) Color(0xFF064E3B) else Color(0xFF7F1D1D),
          border = BorderStroke(1.dp, if (ok) Color(0xFF10B981) else Color(0xFFEF4444)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp)
          ) {
            Icon(
              imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.Error,
              contentDescription = null,
              tint = Color.White,
              modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(msg, color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
            IconButton(onClick = { statusMessage = null }) {
              Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = Color.White, modifier = Modifier.size(16.dp))
            }
          }
        }
      }
    }

    // Search bar (UID, Livo ID, or Username)
    item {
      Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = if (simplifiedSearchOnly) "Search by ID" else "Find User (UID, MILO ID, or Username)",
            color = EnterpriseColors.TextMain,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
              value = searchQuery,
              onValueChange = {
                searchQuery = it
                if (simplifiedSearchOnly && it.isBlank()) {
                  hasSearched = false
                  searchResults = emptyList()
                  selectedUser = null
                }
              },
              placeholder = { Text("Enter UID, ID (e.g. 007), or name", fontSize = 12.sp) },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier
                .weight(1f)
                .testTag("custom_id_search_input")
            )
            Button(
              onClick = { runSearch(reset = true) },
              enabled = !isSearching,
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("custom_id_search_button")
            ) {
              if (isSearching) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.Black)
              } else {
                Text("Search", fontSize = 12.sp, fontWeight = FontWeight.Bold)
              }
            }
          }

          if (searchResults.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            searchResults.forEach { user ->
              val isSelected = selectedUser?.uid == user.uid
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isSelected) Color(0xFF1E293B) else EnterpriseColors.SurfaceSidebar,
                border = BorderStroke(
                  width = if (isSelected) 1.4.dp else 0.6.dp,
                  color = if (isSelected) EnterpriseColors.GoldBright else Color(0xFF334155)
                ),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable {
                    selectedUser = user
                    customIdInput = ""
                    availability = CustomIdAvailability.Empty
                    refreshSelectedUser(user.uid)
                  }
                  .testTag("custom_id_user_row_${user.uid}")
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  modifier = Modifier.padding(10.dp)
                ) {
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                      .size(38.dp)
                      .clip(CircleShape)
                      .background(Color(0xFF334155))
                  ) {
                    if (user.avatarUrl.isNotBlank()) {
                      LivoMediaImage(
                        model = user.avatarUrl,
                        contentDescription = user.username,
                        modifier = Modifier.fillMaxSize().clip(CircleShape)
                      )
                    } else {
                      Text(user.username.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
                    }
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    Text(user.username, color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                      text = "ID: ${user.livoId.ifBlank { "—" }} • Role: ${user.role}",
                      color = EnterpriseColors.Sky,
                      fontSize = 11.sp
                    )
                    Text("UID: ${user.uid}", color = EnterpriseColors.TextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                  if (user.tempLivoId.isNotBlank() && user.tempExpiresAtMillis != null) {
                    Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFF78350F)) {
                      Text(
                        text = LivoCustomIdRules.remainingDaysLabel(user.tempExpiresAtMillis),
                        color = EnterpriseColors.GoldBright,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                      )
                    }
                  }
                }
              }
            }
            if (searchHasMore) {
              TextButton(
                onClick = { runSearch(reset = false) },
                modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp)
              ) {
                Text("Load more users", color = EnterpriseColors.Sky, fontSize = 12.sp)
              }
            }
          } else if (!isSearching) {
            Text(
              text = if (simplifiedSearchOnly) {
                if (hasSearched) "No matching user found for \"$searchQuery\"." else "Enter a MILO ID and tap Search."
              } else {
                "No matching users loaded yet."
              },
              color = EnterpriseColors.TextMuted,
              fontSize = 11.5.sp
            )
          }
        }
      }
    }

    // Selected user & Assignment Form
    val target = selectedUser
    if (target != null) {
      item {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
          border = BorderStroke(1.dp, Color(0xFF334155)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(48.dp).clip(CircleShape).background(Color(0xFF334155))
              ) {
                if (target.avatarUrl.isNotBlank()) {
                  LivoMediaImage(model = target.avatarUrl, contentDescription = target.username, modifier = Modifier.fillMaxSize().clip(CircleShape))
                } else {
                  Text(target.username.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(target.username, color = EnterpriseColors.TextMain, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                Text("Current ID: ${target.livoId.ifBlank { "—" }}", color = EnterpriseColors.GoldBright, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                Text("Permanent ID: ${target.permanentLivoId.ifBlank { target.livoId.ifBlank { "—" } }}", color = EnterpriseColors.TextMuted, fontSize = 11.5.sp)
                if (target.tempLivoId.isNotBlank() && target.tempExpiresAtMillis != null) {
                  val rem = LivoCustomIdRules.remainingDaysLabel(target.tempExpiresAtMillis)
                  Text(
                    text = "Temp Cute ID: ${target.tempLivoId} • $rem (${dateFormat.format(Date(target.tempExpiresAtMillis))})",
                    color = EnterpriseColors.Sky,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                  )
                }
              }
            }

            // Live Current Animated Custom User ID Banner
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(4.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              Text(
                text = "Current Live Animated ID Banner",
                color = EnterpriseColors.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
              )
              AnimatedUserIdBanner(
                userId = target.uid,
                fallbackNumericId = target.livoId.toLongOrNull(),
                bannerWidth = 260.dp,
                requireOwnership = false,
                testTagValue = "admin_current_user_id_banner"
              )
              Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                OutlinedButton(
                  onClick = {
                    customIdInput = target.livoId.filter { it.isDigit() }.take(8)
                  },
                  enabled = !isSubmitting && target.livoId.isNotBlank(),
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("custom_id_edit_current_button")
                ) {
                  Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Edit Current ID", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                  onClick = { showResetConfirmDialog = true },
                  enabled = !isSubmitting,
                  border = BorderStroke(1.dp, EnterpriseColors.Crimson.copy(alpha = 0.7f)),
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("custom_id_reset_system_button")
                ) {
                  Icon(Icons.Default.Refresh, contentDescription = null, tint = EnterpriseColors.Crimson, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Reset System ID", color = EnterpriseColors.Crimson, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
              }
            }

            // Temp ID management controls (Extend / Cancel / Revert if Expired)
            if (target.tempLivoId.isNotBlank() && target.tempExpiresAtMillis != null) {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                  onClick = {
                    scope.launch {
                      isSubmitting = true
                      val res = customIdRepo.extendTemporaryId(target.uid, addDays = 7)
                      res.fold(
                        onSuccess = {
                          statusMessage = true to "Extended temp ID ${target.tempLivoId} by +7 days."
                          refreshSelectedUser(target.uid)
                        },
                        onFailure = { statusMessage = false to (it.message ?: "Extend failed") }
                      )
                      isSubmitting = false
                    }
                  },
                  enabled = !isSubmitting,
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                  Text("+7 Days", fontSize = 11.sp)
                }
                OutlinedButton(
                  onClick = {
                    scope.launch {
                      isSubmitting = true
                      val res = customIdRepo.cancelTemporaryId(target.uid)
                      res.fold(
                        onSuccess = { perm ->
                          statusMessage = true to "Cancelled temp ID. Reverted to permanent ID $perm."
                          refreshSelectedUser(target.uid)
                        },
                        onFailure = { statusMessage = false to (it.message ?: "Cancel failed") }
                      )
                      isSubmitting = false
                    }
                  },
                  enabled = !isSubmitting,
                  border = BorderStroke(1.dp, EnterpriseColors.Crimson),
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                  Text("Cancel Temp", color = EnterpriseColors.Crimson, fontSize = 11.sp)
                }
                OutlinedButton(
                  onClick = {
                    scope.launch {
                      isSubmitting = true
                      val res = customIdRepo.checkAndRevertExpiredTempId(target.uid)
                      res.fold(
                        onSuccess = { reverted ->
                          statusMessage = if (reverted != null) {
                            true to "Expired temp ID reverted to $reverted."
                          } else {
                            false to "Temporary ID has not expired yet."
                          }
                          refreshSelectedUser(target.uid)
                        },
                        onFailure = { statusMessage = false to (it.message ?: "Revert check failed") }
                      )
                      isSubmitting = false
                    }
                  },
                  enabled = !isSubmitting,
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                  Text("Check Exp.", fontSize = 11.sp)
                }
              }
            }

            HorizontalDivider(color = Color(0xFF334155))

            // Custom ID input (digits only, max 8, leading zeros preserved)
            OutlinedTextField(
              value = customIdInput,
              onValueChange = { raw ->
                customIdInput = raw.filter { it.isDigit() }.take(8)
              },
              label = { Text("New Custom MILO ID (1–8 digits, leading zeros kept)") },
              supportingText = {
                Text(
                  text = "Length: ${customIdInput.length} digit(s) • Your allowed range: $allowedRangeText",
                  fontSize = 11.sp
                )
              },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              colors = enterpriseTextFieldColors(),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("custom_id_input_field")
            )

            // Real-time Animated ID Banner Preview before saving
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = Color(0xFF100720),
              border = BorderStroke(1.dp, EnterpriseColors.GoldBorder.copy(alpha = 0.55f)),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 8.dp)
              ) {
                val previewId = customIdInput.ifBlank { target.livoId.ifBlank { "12345" } }
                Text(
                  text = if (customIdInput.isNotBlank()) {
                    "Live Banner Preview • Auto size: ${String.format(Locale.US, "%.1f", previewFontSizeSp)}sp (${previewId.length} digits)"
                  } else {
                    "Live Banner Preview (type digits above to preview)"
                  },
                  color = EnterpriseColors.GoldBright,
                  fontSize = 10.5.sp,
                  fontWeight = FontWeight.Bold
                )
                AnimatedCustomIdBanner(
                  displayId = previewId,
                  bannerWidth = 280.dp,
                  onComputedFontSize = { previewFontSizeSp = it },
                  testTagValue = "admin_preview_id_banner"
                )
              }
            }

            // Live status indicator
            val (badgeColor, badgeText) = when (val st = availability) {
              CustomIdAvailability.Empty -> Color(0xFF334155) to "Type digits to check availability"
              CustomIdAvailability.InvalidFormat -> Color(0xFF7F1D1D) to "Invalid format (digits 1–8 only)"
              is CustomIdAvailability.NotAllowedForRole -> Color(0xFF78350F) to "Not allowed for your role (${st.allowedLabel})"
              is CustomIdAvailability.AlreadyTaken -> Color(0xFF7F1D1D) to "Already taken (${st.status})"
              CustomIdAvailability.Available -> Color(0xFF065F46) to "Available for assignment"
            }
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = badgeColor,
              modifier = Modifier.fillMaxWidth().testTag("custom_id_availability_pill")
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
              ) {
                if (isCheckingAvailability) {
                  CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Color.White)
                  Text("Checking registry…", color = Color.White, fontSize = 12.sp)
                } else {
                  Text(badgeText, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
              }
            }

            // Permanent vs Temporary mode toggle
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilterChip(
                selected = !isTemporary,
                onClick = { isTemporary = false },
                label = { Text("Permanent", fontSize = 12.sp) },
                modifier = Modifier.testTag("custom_id_mode_permanent")
              )
              FilterChip(
                selected = isTemporary,
                onClick = { isTemporary = true },
                label = { Text("Temporary Cute ID", fontSize = 12.sp) },
                modifier = Modifier.testTag("custom_id_mode_temp")
              )
            }

            if (isTemporary) {
              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf(1, 3, 7, 15, 30, 90)) { days ->
                  FilterChip(
                    selected = selectedDays == days,
                    onClick = {
                      selectedDays = days
                      customDaysText = days.toString()
                    },
                    label = { Text("${days}d", fontSize = 11.sp) }
                  )
                }
              }
              OutlinedTextField(
                value = customDaysText,
                onValueChange = { raw ->
                  val digits = raw.filter(Char::isDigit).take(4)
                  customDaysText = digits
                  digits.toIntOrNull()?.let { if (it in 1..3650) selectedDays = it }
                },
                label = { Text("Duration (days, 1–3650)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                colors = enterpriseTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
              )
            }

            val canAssign = availability is CustomIdAvailability.Available && !isSubmitting && !isCheckingAvailability
            Button(
              onClick = { showConfirmDialog = true },
              enabled = canAssign,
              colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldBright),
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("custom_id_assign_button")
            ) {
              Text(
                text = if (isTemporary) "Assign Temp ID ($selectedDays days)" else "Assign Permanent ID",
                color = Color.Black,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp
              )
            }

            // Per-user assignment history
            if (target.history.isNotEmpty()) {
              HorizontalDivider(color = Color(0xFF334155))
              Text("User ID History", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
              target.history.take(10).forEach { h ->
                Text(
                  text = "• ${h.action}: ${h.previousId.ifBlank { "—" }} → ${h.livoId} by ${h.byRole} (${h.byUid.take(8)})" +
                    if (h.atMillis > 0L) " • ${dateFormat.format(Date(h.atMillis))}" else "",
                  color = EnterpriseColors.TextMuted,
                  fontSize = 11.sp
                )
              }
            }
          }
        }
      }
    }

    // Super Admin tools: Migration + Flagged Duplicates (Official Panel only)
    if (!simplifiedSearchOnly && isSuperAdminOrOfficial) {
      item {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
          border = BorderStroke(0.8.dp, Color(0xFF475569)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Super Admin Registry Maintenance", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
            Text(
              "Safely registers all existing users' current IDs in batches. Never changes ownership; collisions are flagged for review.",
              color = EnterpriseColors.TextMuted,
              fontSize = 11.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Button(
                onClick = {
                  scope.launch {
                    isMigrating = true
                    val res = customIdRepo.migrateExistingUserIdsInBatches(40L)
                    res.fold(
                      onSuccess = { rep ->
                        migrationReport = rep
                        statusMessage = true to "Migration complete: scanned ${rep.scannedUsers}, created ${rep.registryCreated}, already ${rep.alreadyRegistered}, flagged ${rep.duplicatesFlagged}."
                        loadDuplicates()
                      },
                      onFailure = { statusMessage = false to (it.message ?: "Migration failed") }
                    )
                    isMigrating = false
                  }
                },
                enabled = !isMigrating,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
              ) {
                if (isMigrating) {
                  CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.Black)
                } else {
                  Text("Run Migration", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
              }
              OutlinedButton(
                onClick = { loadDuplicates() },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
              ) {
                Text("Refresh Duplicates", fontSize = 11.5.sp)
              }
            }
            migrationReport?.let { rep ->
              Text(
                "Last run: scanned=${rep.scannedUsers}, created=${rep.registryCreated}, existing=${rep.alreadyRegistered}, flagged=${rep.duplicatesFlagged}",
                color = EnterpriseColors.Sky,
                fontSize = 11.sp
              )
            }
            if (flaggedDuplicates.isNotEmpty()) {
              HorizontalDivider(color = Color(0xFF334155))
              Text("Flagged Duplicates (${flaggedDuplicates.size})", color = EnterpriseColors.Crimson, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              flaggedDuplicates.forEach { dup ->
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = EnterpriseColors.SurfaceSidebar,
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(10.dp)
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text("ID: ${dup.livoId} • ${dup.status}", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                      Text("UIDs: ${dup.ownerUids.joinToString(", ")}", color = EnterpriseColors.TextMuted, fontSize = 10.5.sp)
                      if (dup.notes.isNotBlank()) Text(dup.notes, color = EnterpriseColors.TextMuted, fontSize = 10.sp)
                    }
                    if (dup.status != "RESOLVED") {
                      TextButton(
                        onClick = {
                          scope.launch {
                            customIdRepo.resolveFlaggedDuplicate(dup.id, "Reviewed by Super Admin")
                              .onSuccess { loadDuplicates() }
                          }
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                      ) {
                        Text("Resolve", color = EnterpriseColors.Sky, fontSize = 11.sp)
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

    // Recent Audit History (paginated — Official Panel only)
    if (!simplifiedSearchOnly) {
      item {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = if (selectedUser != null) "Audit Log (${selectedUser!!.username})" else "Recent Audit Log",
            color = EnterpriseColors.TextMain,
            fontWeight = FontWeight.Bold,
            fontSize = 13.5.sp
          )
          TextButton(
            onClick = { loadHistory(selectedUser?.uid, reset = true) },
            modifier = Modifier.heightIn(min = 48.dp)
          ) {
            Text("Refresh", color = EnterpriseColors.Sky, fontSize = 11.5.sp)
          }
        }
      }

      if (auditHistory.isEmpty()) {
        item {
          Text("No ID audit entries found yet.", color = EnterpriseColors.TextMuted, fontSize = 12.sp)
        }
      } else {
        items(auditHistory, key = { it.id }) { row ->
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = EnterpriseColors.SurfaceCard,
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = "${row.action} • ID ${row.livoId}",
                color = EnterpriseColors.GoldBright,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
              )
              Text(
                text = "By ${row.byRole} (${row.byUid.take(10)}) • Target ${row.targetUid.take(10)}" +
                  if (row.atMillis > 0L) " • ${dateFormat.format(Date(row.atMillis))}" else "",
                color = EnterpriseColors.Sky,
                fontSize = 10.5.sp
              )
              if (row.details.isNotBlank()) {
                Text(row.details, color = EnterpriseColors.TextMuted, fontSize = 10.5.sp)
              }
            }
          }
        }
        if (auditHasMore) {
          item {
            TextButton(
              onClick = { loadHistory(selectedUser?.uid, reset = false) },
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
              Text("Load older audit logs", color = EnterpriseColors.Sky, fontSize = 12.sp)
            }
          }
        }
      }
    }
  }

  // Confirmation Dialog before atomic Firestore transaction
  val target = selectedUser
  if (showConfirmDialog && target != null) {
    AlertDialog(
      onDismissRequest = { if (!isSubmitting) showConfirmDialog = false },
      containerColor = EnterpriseColors.SurfaceCard,
      title = {
        Text("Confirm Custom ID Assignment", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold)
      },
      text = {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          AnimatedCustomIdBanner(
            displayId = customIdInput,
            bannerWidth = 250.dp,
            testTagValue = "confirm_preview_id_banner"
          )
          Text("User: ${target.username} (${target.uid})", color = EnterpriseColors.TextMain, fontSize = 13.sp)
          Text("Previous ID: ${target.livoId.ifBlank { "—" }} (will stay permanently reserved)", color = EnterpriseColors.TextMuted, fontSize = 12.sp)
          Text("New ID: $customIdInput (${customIdInput.length} digits)", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          Text(
            text = if (isTemporary) "Mode: Temporary Cute ID for $selectedDays day(s) — auto-reverts after expiry"
            else "Mode: Permanent ID",
            color = EnterpriseColors.Sky,
            fontSize = 12.sp
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            scope.launch {
              isSubmitting = true
              val res = customIdRepo.assignCustomIdAtomic(
                targetUid = target.uid,
                newIdRaw = customIdInput,
                isTemporary = isTemporary,
                durationDays = selectedDays
              )
              res.fold(
                onSuccess = { out ->
                  val okMsg = if (out.isTemporary) {
                    "Assigned temporary ID ${out.newLivoId} for $selectedDays day(s)!"
                  } else {
                    "Assigned permanent ID ${out.newLivoId}!"
                  }
                  statusMessage = true to okMsg
                  Toast.makeText(context, okMsg, Toast.LENGTH_SHORT).show()
                  customIdInput = ""
                  availability = CustomIdAvailability.Empty
                  showConfirmDialog = false
                  refreshSelectedUser(target.uid)
                },
                onFailure = { err ->
                  statusMessage = false to (err.message ?: "Assignment failed")
                  showConfirmDialog = false
                }
              )
              isSubmitting = false
            }
          },
          enabled = !isSubmitting,
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldBright),
          modifier = Modifier.testTag("custom_id_confirm_button")
        ) {
          Text(if (isSubmitting) "Assigning…" else "Confirm", color = Color.Black, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showConfirmDialog = false }, enabled = !isSubmitting) {
          Text("Cancel", color = EnterpriseColors.TextMuted)
        }
      }
    )
  }

  // Confirmation Dialog for resetting a user back to a unique system-generated 8-digit ID
  if (showResetConfirmDialog && target != null) {
    AlertDialog(
      onDismissRequest = { if (!isSubmitting) showResetConfirmDialog = false },
      containerColor = EnterpriseColors.SurfaceCard,
      title = {
        Text("Reset to System-Generated ID?", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold)
      },
      text = {
        Text(
          "This will assign ${target.username} a brand-new unique 8-digit system MILO ID. Their previous ID (${target.livoId.ifBlank { "—" }}) stays permanently reserved, and their permanent Firebase Auth UID is untouched.",
          color = EnterpriseColors.TextMuted,
          fontSize = 12.5.sp
        )
      },
      confirmButton = {
        Button(
          onClick = {
            scope.launch {
              isSubmitting = true
              val res = customIdRepo.resetToSystemGeneratedId(target.uid)
              res.fold(
                onSuccess = { out ->
                  val okMsg = "Reset ${target.username} to system ID ${out.newLivoId}!"
                  statusMessage = true to okMsg
                  Toast.makeText(context, okMsg, Toast.LENGTH_SHORT).show()
                  customIdInput = ""
                  availability = CustomIdAvailability.Empty
                  showResetConfirmDialog = false
                  refreshSelectedUser(target.uid)
                },
                onFailure = { err ->
                  statusMessage = false to (err.message ?: "Reset failed")
                  showResetConfirmDialog = false
                }
              )
              isSubmitting = false
            }
          },
          enabled = !isSubmitting,
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Crimson),
          modifier = Modifier.heightIn(min = 48.dp).testTag("custom_id_confirm_reset_button")
        ) {
          Text(if (isSubmitting) "Resetting…" else "Reset ID", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showResetConfirmDialog = false }, enabled = !isSubmitting) {
          Text("Cancel", color = EnterpriseColors.TextMuted)
        }
      }
    )
  }
}
