package com.example.ui.screens.admin

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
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
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.components.LivoMediaImage
import com.example.ui.screens.enterprise.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoleBasedAssetStudioView(
  repository: LivoRepository,
  lockedTargetRole: RoleAssetTarget? = null,
  initialSubTab: Int = 0,
  sendOnlyMode: Boolean = false
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val isSuperOfficial = currentUser?.let { it.isSuperOfficialAdmin() || it.role == UserRole.OFFICIAL } == true

  var selectedRoles by remember(lockedTargetRole) {
    mutableStateOf(
      if (lockedTargetRole != null) setOf(lockedTargetRole)
      else setOf(RoleAssetTarget.ASSISTANT_OFFICIAL)
    )
  }
  val primaryRole = remember(selectedRoles, lockedTargetRole) {
    lockedTargetRole ?: RoleAssetTarget.entries.firstOrNull { it in selectedRoles } ?: RoleAssetTarget.ASSISTANT_OFFICIAL
  }
  val selectedRoleKeysCsv = remember(selectedRoles) {
    RoleAssetTarget.encodeTargetRoles(selectedRoles)
  }
  val selectedRolesDisplay = remember(selectedRoles) {
    RoleAssetTarget.formatDisplayNames(RoleAssetTarget.encodeTargetRoles(selectedRoles))
  }
  // Normal mode: 0 = Studio & Inventory, 1 = Send Asset, 2 = Delivery History
  // sendOnlyMode: 1 = Send Decorations, 2 = History
  var activeSubTab by remember(sendOnlyMode, initialSubTab) {
    mutableStateOf(if (sendOnlyMode) (if (initialSubTab == 2) 2 else 1) else initialSubTab)
  }

  val rolePermissions by repository.roleAssets.observeRolePermission(primaryRole.key).collectAsState(initial = null)
  val effectivePerms by produceState(
    initialValue = RolePermissionConfigEntity(roleKey = primaryRole.key),
    currentUser?.id, currentUser?.role, rolePermissions
  ) {
    val u = currentUser
    value = if (u != null) repository.roleAssets.getEffectivePermissionsForUser(u)
    else RolePermissionConfigEntity(roleKey = "USER")
  }

  val canCreate = isSuperOfficial || effectivePerms.canCreateAssets
  val canPublish = isSuperOfficial || effectivePerms.canPublishAssets
  val canSend = isSuperOfficial || effectivePerms.canSendAssets

  val allRoleAssets by repository.roleAssets.observeAllRoleAssets().collectAsState(initial = emptyList())
  val allDeliveryHistory by repository.roleAssets.observeAllDeliveryHistory().collectAsState(initial = emptyList())
  val allUsers by repository.observeAllUsers().collectAsState(initial = emptyList())

  val roleAssets = remember(allRoleAssets, selectedRoles, lockedTargetRole, isSuperOfficial, currentUser?.role) {
    if (lockedTargetRole != null) {
      allRoleAssets.filter { RoleAssetTarget.containsRole(it.targetRole, lockedTargetRole) }
    } else if (!isSuperOfficial) {
      val actorRoleKey = currentUser?.let { RoleAssetTarget.roleKeyForUserRole(it.role) } ?: "USER"
      allRoleAssets.filter { RoleAssetTarget.containsRoleKey(it.targetRole, actorRoleKey) }
    } else {
      allRoleAssets.filter { RoleAssetTarget.intersectsRoles(it.targetRole, selectedRoles) }
    }
  }
  val deliveryHistory = remember(allDeliveryHistory, selectedRoles, lockedTargetRole, isSuperOfficial, currentUser?.role) {
    if (lockedTargetRole != null) {
      allDeliveryHistory.filter { RoleAssetTarget.containsRole(it.targetRole, lockedTargetRole) }
    } else if (!isSuperOfficial) {
      val actorRoleKey = currentUser?.let { RoleAssetTarget.roleKeyForUserRole(it.role) } ?: "USER"
      allDeliveryHistory.filter { RoleAssetTarget.containsRoleKey(it.targetRole, actorRoleKey) }
    } else {
      allDeliveryHistory.filter { RoleAssetTarget.intersectsRoles(it.targetRole, selectedRoles) }
    }
  }

  // Studio editor form state
  var editingAssetId by remember { mutableStateOf<String?>(null) }
  var assetName by remember { mutableStateOf("") }
  var assetDesc by remember { mutableStateOf("") }
  var assetType by remember { mutableStateOf(RoleAssetType.FRAME) }
  var coinPriceText by remember { mutableStateOf("0") }
  var durationDaysText by remember { mutableStateOf("-1") }
  var imageUrl by remember { mutableStateOf("") }
  var animationUrl by remember { mutableStateOf("") }
  var isUploading by remember { mutableStateOf(false) }

  // Search & filter
  var searchQuery by remember { mutableStateOf("") }
  var statusFilter by remember { mutableStateOf("ALL") } // ALL, PUBLISHED, DRAFT
  var typeFilter by remember { mutableStateOf("ALL") }

  // Preview & confirm dialogs
  var previewAsset by remember { mutableStateOf<RoleAssetEntity?>(null) }
  var pendingPublishConfirm by remember { mutableStateOf<Boolean?>(null) }
  var pendingDeleteAsset by remember { mutableStateOf<RoleAssetEntity?>(null) }

  // Send Asset tab state
  var recipientLivoInput by remember { mutableStateOf("") }
  var searchedRecipientId by remember { mutableStateOf("") }
  var selectedRecipientUserId by remember { mutableStateOf<String?>(null) }
  var selectedSendCategory by remember { mutableStateOf<String?>(null) }
  var selectedSendAssetId by remember { mutableStateOf("") }
  var sendDurationOverride by remember { mutableStateOf("") }
  var sendNotes by remember { mutableStateOf("") }
  var showSendConfirm by remember { mutableStateOf(false) }

  val sendCategories = remember {
    listOf(
      RoleAssetType.FRAME to "Frame",
      RoleAssetType.ENTRY_EFFECT to "Entry Effect",
      RoleAssetType.PROFILE_CARD to "Profile Card",
      RoleAssetType.FLOATING_SCREEN to "Floating Screen",
      RoleAssetType.CHAT_BUBBLE to "Chat Bubble",
      RoleAssetType.SOUND_WAVE to "Sound Wave",
      RoleAssetType.BADGE to "Badge"
    )
  }

  val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) {
      scope.launch {
        isUploading = true
        val res = repository.managerAssets.uploadAssetFromUri(
          uri,
          "${primaryRole.key}_$assetType",
          assetName.ifBlank { "${primaryRole.shortLabel} ${RoleAssetType.label(assetType)}" },
          "IMAGE"
        )
        isUploading = false
        res.onSuccess { (url, _) ->
          imageUrl = url
          Toast.makeText(context, "Image uploaded for $selectedRolesDisplay", Toast.LENGTH_SHORT).show()
        }.onFailure { err ->
          Toast.makeText(context, err.message ?: "Upload failed", Toast.LENGTH_SHORT).show()
        }
      }
    }
  }

  val animationPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) {
      scope.launch {
        isUploading = true
        val res = repository.mediaManager.uploadEntryVideoToStorage(uri)
        isUploading = false
        res.onSuccess { url ->
          animationUrl = url
          Toast.makeText(context, "Animation attached!", Toast.LENGTH_SHORT).show()
        }.onFailure { err ->
          Toast.makeText(context, err.message ?: "Animation upload failed", Toast.LENGTH_SHORT).show()
        }
      }
    }
  }

  fun resetForm() {
    editingAssetId = null
    assetName = ""
    assetDesc = ""
    coinPriceText = "0"
    durationDaysText = "-1"
    imageUrl = ""
    animationUrl = ""
  }

  val filteredAssets = remember(roleAssets, searchQuery, statusFilter, typeFilter) {
    roleAssets.filter { a ->
      val matchesSearch = searchQuery.isBlank() ||
        a.assetName.contains(searchQuery, true) ||
        a.description.contains(searchQuery, true) ||
        a.assetId.contains(searchQuery, true) ||
        RoleAssetTarget.formatDisplayNames(a.targetRole).contains(searchQuery, true)
      val matchesStatus = statusFilter == "ALL" || a.status.equals(statusFilter, true)
      val matchesType = typeFilter == "ALL" || a.assetType.equals(typeFilter, true)
      matchesSearch && matchesStatus && matchesType
    }
  }

  val publishedRoleAssets = remember(roleAssets, isSuperOfficial, currentUser?.role) {
    roleAssets.filter { asset ->
      asset.status == "PUBLISHED" && asset.isEnabled &&
        (isSuperOfficial || (currentUser != null && RoleAssetTarget.matchesSenderRole(asset.targetRole, currentUser!!.role)))
    }
  }
  val matchedRecipient = remember(recipientLivoInput, searchedRecipientId, allUsers, sendOnlyMode) {
    val clean = if (sendOnlyMode) searchedRecipientId.trim() else recipientLivoInput.trim()
    if (clean.isBlank()) null else allUsers.firstOrNull { it.livoId.toString() == clean }
  }
  val selectedRecipient = remember(selectedRecipientUserId, matchedRecipient, sendOnlyMode) {
    if (!sendOnlyMode) matchedRecipient
    else matchedRecipient?.takeIf { it.id == selectedRecipientUserId }
  }
  val categoryFilteredSendAssets = remember(publishedRoleAssets, selectedSendCategory, sendOnlyMode) {
    if (!sendOnlyMode) publishedRoleAssets
    else if (selectedSendCategory.isNullOrBlank()) emptyList()
    else publishedRoleAssets.filter { it.assetType.equals(selectedSendCategory, ignoreCase = true) }
  }
  val selectedSendAsset = remember(selectedSendAssetId, categoryFilteredSendAssets, sendOnlyMode) {
    if (sendOnlyMode) categoryFilteredSendAssets.firstOrNull { it.assetId == selectedSendAssetId }
    else categoryFilteredSendAssets.firstOrNull { it.assetId == selectedSendAssetId } ?: categoryFilteredSendAssets.firstOrNull()
  }
  val effectiveSendTargetCsv = selectedSendAsset?.targetRole ?: selectedRoleKeysCsv
  val effectiveSendRolesDisplay = RoleAssetTarget.formatDisplayNames(effectiveSendTargetCsv)
  val recipientEligible = selectedRecipient != null &&
    RoleAssetTarget.matchesUserRole(effectiveSendTargetCsv, selectedRecipient.role)
  val senderAuthorizedForAsset = isSuperOfficial || (
    canSend &&
      selectedSendAsset != null &&
      currentUser != null &&
      RoleAssetTarget.matchesSenderRole(selectedSendAsset.targetRole, currentUser!!.role)
    )

  val accentColor = Color(primaryRole.accentColorHex)

  LazyColumn(
    contentPadding = PaddingValues(12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier
      .fillMaxSize()
      .background(EnterpriseColors.BgDark)
      .testTag("role_based_asset_studio")
  ) {
    // 1. Multi-Select Target Roles (Assistant Official, Manager, Super Admin, BD, Store)
    if (!sendOnlyMode && lockedTargetRole == null) {
      item {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            "1. Select Target Roles (${selectedRoles.size} selected)",
            color = EnterpriseColors.GoldBright,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
          )
          TextButton(
            onClick = {
              selectedRoles = if (selectedRoles.size == RoleAssetTarget.entries.size) {
                setOf(primaryRole)
              } else {
                RoleAssetTarget.entries.toSet()
              }
            },
            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("role_select_all_btn")
          ) {
            Text(
              text = if (selectedRoles.size == RoleAssetTarget.entries.size) "Only ${primaryRole.shortLabel}" else "Select All",
              color = EnterpriseColors.Sky,
              fontWeight = FontWeight.Bold,
              fontSize = 11.5.sp
            )
          }
        }
        Text(
          "Tap multiple roles to select or deselect them without clearing other selections.",
          color = EnterpriseColors.TextMuted,
          fontSize = 11.sp
        )
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          RoleAssetTarget.entries.forEach { role ->
            val selected = role in selectedRoles
            val roleAccent = Color(role.accentColorHex)
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (selected) roleAccent.copy(alpha = 0.24f) else EnterpriseColors.SurfaceCard,
              border = BorderStroke(if (selected) 1.6.dp else 0.8.dp, if (selected) roleAccent else EnterpriseColors.BorderSubtle),
              modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .clickable {
                  if (selected && selectedRoles.size == 1) {
                    Toast.makeText(context, "Keep at least one role selected", Toast.LENGTH_SHORT).show()
                  } else {
                    selectedRoles = if (selected) selectedRoles - role else selectedRoles + role
                  }
                }
                .testTag("role_tab_${role.key}")
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
              ) {
                Icon(
                  imageVector = if (selected) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                  contentDescription = if (selected) "${role.displayName} selected" else "${role.displayName} not selected",
                  tint = if (selected) roleAccent else EnterpriseColors.TextMuted,
                  modifier = Modifier.size(18.dp)
                )
                Icon(
                  imageVector = when (role) {
                    RoleAssetTarget.ASSISTANT_OFFICIAL -> Icons.Default.SupportAgent
                    RoleAssetTarget.MANAGER -> Icons.Default.ManageAccounts
                    RoleAssetTarget.SUPER_ADMIN -> Icons.Default.Shield
                    RoleAssetTarget.BD -> Icons.Default.BusinessCenter
                    RoleAssetTarget.STORE -> Icons.Default.Storefront
                  },
                  contentDescription = null,
                  tint = if (selected) roleAccent else EnterpriseColors.TextMuted,
                  modifier = Modifier.size(16.dp)
                )
                Text(
                  text = role.displayName,
                  color = if (selected) Color.White else EnterpriseColors.TextMuted,
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                  fontSize = 12.sp
                )
              }
            }
          }
        }
      }
    }

    // Selected Roles Banner (Official / Full Studio only)
    if (!sendOnlyMode) {
      item {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = accentColor.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, accentColor.copy(alpha = 0.6f)),
          modifier = Modifier.fillMaxWidth().testTag("selected_roles_banner")
        ) {
          Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(12.dp)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth()
            ) {
              Text(
                text = if (selectedRoles.size == 1) "Target Role: $selectedRolesDisplay"
                else "Target Roles (${selectedRoles.size}): $selectedRolesDisplay",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp,
                modifier = Modifier.weight(1f)
              )
              Spacer(modifier = Modifier.width(8.dp))
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = accentColor.copy(alpha = 0.25f)
              ) {
                Text(
                  text = "${roleAssets.size} Decorations",
                  color = Color.White,
                  fontWeight = FontWeight.Bold,
                  fontSize = 11.sp,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
              }
            }
            Text(
              text = "Only visible to and sendable by: $selectedRolesDisplay.",
              color = EnterpriseColors.TextMuted,
              fontSize = 11.sp
            )
          }
        }
      }
    }

    // Sub-tabs: in sendOnlyMode show ONLY Send Decorations & History
    item {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        val tabs = if (sendOnlyMode) {
          listOf(1 to "Send Decorations", 2 to "History (${deliveryHistory.size})")
        } else {
          listOf(0 to "Decorations (${roleAssets.size})", 1 to "Send Decoration", 2 to "History (${deliveryHistory.size})")
        }
        tabs.forEach { (tabIdx, label) ->
          val active = activeSubTab == tabIdx
          Button(
            onClick = { activeSubTab = tabIdx },
            colors = ButtonDefaults.buttonColors(
              containerColor = if (active) EnterpriseColors.GoldPrimary else EnterpriseColors.SurfaceCard,
              contentColor = if (active) Color.Black else EnterpriseColors.TextMain
            ),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            modifier = Modifier
              .weight(1f)
              .defaultMinSize(minHeight = 48.dp)
              .testTag("role_studio_subtab_$tabIdx")
          ) {
            Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }
    }

    if (activeSubTab == 0) {
      // Studio Creation / Editing Card
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
          border = BorderStroke(0.8.dp, EnterpriseColors.BorderSubtle),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.fillMaxWidth()
            ) {
              Text(
                text = if (editingAssetId != null) "Edit Decoration (${selectedRoles.size} role${if (selectedRoles.size == 1) "" else "s"})"
                else "Create Decoration for $selectedRolesDisplay",
                color = EnterpriseColors.GoldBright,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                modifier = Modifier.weight(1f)
              )
              if (editingAssetId != null) {
                TextButton(onClick = { resetForm() }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                  Text("Cancel Edit", color = EnterpriseColors.Sky, fontSize = 11.sp)
                }
              }
            }

            if (!canCreate) {
              Text(
                text = "Read-only: Your role does not currently have Create Decorations permission.",
                color = EnterpriseColors.Crimson,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold
              )
            }

            // Decoration Category Selector
            Text("Decoration Category", color = EnterpriseColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(RoleAssetType.allOptions, key = { it.first }) { (key, label) ->
                FilterChip(
                  selected = assetType == key,
                  onClick = { assetType = key },
                  label = { Text(label, fontSize = 10.5.sp) },
                  modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                )
              }
            }

            // Upload Image & Animation
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              if (imageUrl.isNotBlank()) {
                LivoMediaImage(
                  model = imageUrl,
                  contentDescription = "Preview",
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp))
                )
              } else {
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.linearGradient(listOf(accentColor.copy(alpha = 0.3f), Color(0xFF312E81))))
                ) {
                  Icon(Icons.Default.Image, contentDescription = null, tint = Color.White)
                }
              }
              OutlinedButton(
                onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                enabled = canCreate && !isUploading,
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("role_asset_upload_image")
              ) {
                Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (isUploading) "Uploading..." else "Image / GIF / WebP", fontSize = 10.5.sp)
              }
              OutlinedButton(
                onClick = { animationPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                enabled = canCreate && !isUploading,
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("role_asset_upload_anim")
              ) {
                Icon(Icons.Default.Movie, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (animationUrl.isNotBlank()) "Anim Attached" else "Video/Anim", fontSize = 11.sp)
              }
            }

            OutlinedTextField(
              value = assetName,
              onValueChange = { assetName = it },
              label = { Text("Asset Name") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              enabled = canCreate,
              modifier = Modifier.fillMaxWidth().testTag("role_asset_name_input")
            )
            OutlinedTextField(
              value = assetDesc,
              onValueChange = { assetDesc = it },
              label = { Text("Description") },
              colors = enterpriseTextFieldColors(),
              maxLines = 2,
              enabled = canCreate,
              modifier = Modifier.fillMaxWidth().testTag("role_asset_desc_input")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = coinPriceText,
                onValueChange = { coinPriceText = it.filter { ch -> ch.isDigit() } },
                label = { Text("Coin Price") },
                colors = enterpriseTextFieldColors(),
                singleLine = true,
                enabled = canCreate,
                modifier = Modifier.weight(1f).testTag("role_asset_price_input")
              )
              OutlinedTextField(
                value = durationDaysText,
                onValueChange = { durationDaysText = it },
                label = { Text("Days (-1 perm)") },
                colors = enterpriseTextFieldColors(),
                singleLine = true,
                enabled = canCreate,
                modifier = Modifier.weight(1f).testTag("role_asset_days_input")
              )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              OutlinedButton(
                onClick = {
                  if (assetName.isBlank()) {
                    Toast.makeText(context, "Enter an asset name", Toast.LENGTH_SHORT).show()
                  } else {
                    pendingPublishConfirm = false
                  }
                },
                enabled = canCreate,
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("role_asset_save_draft_btn")
              ) {
                Text("Save Draft", color = EnterpriseColors.Sky, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              }
              Button(
                onClick = {
                  if (assetName.isBlank()) {
                    Toast.makeText(context, "Enter an asset name", Toast.LENGTH_SHORT).show()
                  } else {
                    pendingPublishConfirm = true
                  }
                },
                enabled = canCreate && canPublish,
                colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
                modifier = Modifier.weight(1.2f).defaultMinSize(minHeight = 48.dp).testTag("role_asset_publish_btn")
              ) {
                Text(if (editingAssetId != null) "Update & Publish" else "Publish", fontWeight = FontWeight.Bold, fontSize = 12.sp)
              }
            }
          }
        }
      }

      // Search & Filter Bar
      item {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text("Search $selectedRolesDisplay decorations...") },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = EnterpriseColors.TextMuted) },
          colors = enterpriseTextFieldColors(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("role_asset_search_input")
        )
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(listOf("ALL", "PUBLISHED", "DRAFT")) { st ->
            FilterChip(
              selected = statusFilter == st,
              onClick = { statusFilter = st },
              label = { Text(st, fontSize = 10.sp) },
              modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            )
          }
          items(listOf("ALL" to "All Types") + RoleAssetType.allOptions) { (key, label) ->
            FilterChip(
              selected = typeFilter == key,
              onClick = { typeFilter = key },
              label = { Text(label, fontSize = 10.sp) },
              modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            )
          }
        }
      }

      if (filteredAssets.isEmpty()) {
        item {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = EnterpriseColors.SurfaceCard,
            border = BorderStroke(0.7.dp, EnterpriseColors.BorderSubtle),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier.padding(24.dp)
            ) {
              Icon(Icons.Default.Inventory2, contentDescription = null, tint = EnterpriseColors.TextMuted, modifier = Modifier.size(32.dp))
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = "No decorations for selected roles yet",
                color = EnterpriseColors.TextMain,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
              )
              Text(
                text = "Decorations created here are strictly limited to: $selectedRolesDisplay.",
                color = EnterpriseColors.TextMuted,
                fontSize = 11.sp
              )
            }
          }
        }
      } else {
        items(filteredAssets, key = { it.assetId }) { asset ->
          val assetCanSend = isSuperOfficial || (canSend && currentUser != null && RoleAssetTarget.matchesSenderRole(asset.targetRole, currentUser!!.role))
          val assetCanEdit = isSuperOfficial || (canCreate && lockedTargetRole != null && RoleAssetTarget.parseTargetRoles(asset.targetRole) == listOf(lockedTargetRole))
          RoleAssetInventoryCard(
            asset = asset,
            accentColor = Color(RoleAssetTarget.parseTargetRoles(asset.targetRole).firstOrNull()?.accentColorHex ?: primaryRole.accentColorHex),
            canEdit = assetCanEdit,
            canSend = assetCanSend && asset.status == "PUBLISHED",
            onPreview = { previewAsset = asset },
            onEdit = {
              editingAssetId = asset.assetId
              assetName = asset.assetName
              assetDesc = asset.description
              assetType = asset.assetType
              coinPriceText = asset.coinPrice.toString()
              durationDaysText = asset.durationDays.toString()
              imageUrl = asset.imageUrl
              animationUrl = asset.animationUrl
              if (lockedTargetRole == null) {
                val parsed = RoleAssetTarget.parseTargetRoles(asset.targetRole).toSet()
                if (parsed.isNotEmpty()) selectedRoles = parsed
              }
            },
            onSend = {
              selectedSendAssetId = asset.assetId
              activeSubTab = 1
            },
            onDelete = { pendingDeleteAsset = asset }
          )
        }
      }
    } else if (activeSubTab == 1) {
      // 2. Role-Wise Send Decorations Tab
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
          border = BorderStroke(0.8.dp, accentColor.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
              text = if (sendOnlyMode) "Send Decorations" else "Send Decoration ($effectiveSendRolesDisplay)",
              color = EnterpriseColors.GoldBright,
              fontWeight = FontWeight.Bold,
              fontSize = 14.sp
            )
            Text(
              text = if (sendOnlyMode) "1. Search a user by Livo ID and select them. 2. Choose a category. 3. Pick a decoration to send."
              else "Only $effectiveSendRolesDisplay roles can see/send this decoration and receive it.",
              color = EnterpriseColors.TextMuted,
              fontSize = 11.sp
            )

            if (sendOnlyMode) {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                  value = recipientLivoInput,
                  onValueChange = {
                    val digits = it.filter { ch -> ch.isDigit() }
                    recipientLivoInput = digits
                    if (digits != searchedRecipientId) {
                      selectedRecipientUserId = null
                      selectedSendCategory = null
                      selectedSendAssetId = ""
                    }
                  },
                  label = { Text("Enter Livo ID") },
                  leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                  colors = enterpriseTextFieldColors(),
                  singleLine = true,
                  modifier = Modifier.weight(1f).testTag("send_asset_livo_id_input")
                )
                Button(
                  onClick = {
                    searchedRecipientId = recipientLivoInput.trim()
                    selectedRecipientUserId = null
                    selectedSendCategory = null
                    selectedSendAssetId = ""
                  },
                  enabled = recipientLivoInput.isNotBlank(),
                  colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
                  modifier = Modifier.defaultMinSize(minHeight = 52.dp).testTag("send_asset_search_btn")
                ) {
                  Text("Search", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
              }

              if (searchedRecipientId.isNotBlank()) {
                val found = matchedRecipient
                if (found == null) {
                  Text("No user found with Livo ID $searchedRecipientId", color = EnterpriseColors.Crimson, fontSize = 11.5.sp)
                } else {
                  val isUserSelected = selectedRecipientUserId == found.id
                  Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isUserSelected) Color(0xFF064E3B).copy(alpha = 0.55f) else EnterpriseColors.SurfaceSidebar,
                    border = BorderStroke(if (isUserSelected) 1.6.dp else 1.dp, if (isUserSelected) Color(0xFF10B981) else EnterpriseColors.BorderSubtle),
                    modifier = Modifier
                      .fillMaxWidth()
                      .clickable {
                        selectedRecipientUserId = found.id
                        selectedSendCategory = null
                        selectedSendAssetId = ""
                      }
                      .testTag("send_asset_select_user_card")
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                      modifier = Modifier.padding(10.dp)
                    ) {
                      LivoMediaImage(
                        model = found.avatarUrl,
                        contentDescription = found.nickname,
                        modifier = Modifier.size(44.dp).clip(CircleShape)
                      )
                      Column(modifier = Modifier.weight(1f)) {
                        Text(found.nickname, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(
                          "ID ${found.livoId} • Role: ${found.role.displayName}",
                          color = Color(0xFFE2E8F0),
                          fontSize = 11.sp
                        )
                      }
                      Button(
                        onClick = {
                          selectedRecipientUserId = found.id
                          selectedSendCategory = null
                          selectedSendAssetId = ""
                        },
                        colors = ButtonDefaults.buttonColors(
                          containerColor = if (isUserSelected) Color(0xFF10B981) else EnterpriseColors.Sky,
                          contentColor = Color.Black
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("send_asset_select_user_btn")
                      ) {
                        Text(if (isUserSelected) "Selected" else "Select", fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                      }
                    }
                  }
                }
              }

              // Step 2: Only show the 7 categories after a user has been selected
              if (selectedRecipient != null) {
                HorizontalDivider(color = EnterpriseColors.BorderSubtle)
                Text(
                  "Select Decoration Category",
                  color = EnterpriseColors.GoldBright,
                  fontWeight = FontWeight.Bold,
                  fontSize = 12.5.sp
                )
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  sendCategories.forEach { (catKey, catLabel) ->
                    val chosen = selectedSendCategory == catKey
                    FilterChip(
                      selected = chosen,
                      onClick = {
                        selectedSendCategory = catKey
                        selectedSendAssetId = ""
                      },
                      label = { Text(catLabel, fontSize = 11.5.sp, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium) },
                      modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("send_category_$catKey")
                    )
                  }
                }

                // Step 3: Show available authorized published decorations in chosen category
                if (selectedSendCategory != null) {
                  val catLabel = sendCategories.firstOrNull { it.first == selectedSendCategory }?.second ?: selectedSendCategory!!
                  Text(
                    "Available $catLabel Decorations (${categoryFilteredSendAssets.size})",
                    color = EnterpriseColors.TextMain,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp
                  )
                  if (categoryFilteredSendAssets.isEmpty()) {
                    Surface(
                      shape = RoundedCornerShape(10.dp),
                      color = EnterpriseColors.SurfaceSidebar,
                      modifier = Modifier.fillMaxWidth()
                    ) {
                      Text(
                        "No published $catLabel decorations available for your role to send.",
                        color = EnterpriseColors.TextMuted,
                        fontSize = 11.5.sp,
                        modifier = Modifier.padding(12.dp)
                      )
                    }
                  } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                      categoryFilteredSendAssets.forEach { asset ->
                        val chosen = selectedSendAssetId == asset.assetId
                        val eligible = RoleAssetTarget.matchesUserRole(asset.targetRole, selectedRecipient.role)
                        Surface(
                          shape = RoundedCornerShape(12.dp),
                          color = if (chosen) accentColor.copy(alpha = 0.22f) else EnterpriseColors.SurfaceSidebar,
                          border = BorderStroke(if (chosen) 1.5.dp else 0.8.dp, if (chosen) accentColor else EnterpriseColors.BorderSubtle),
                          modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedSendAssetId = asset.assetId }
                            .testTag("send_decoration_item_${asset.assetId}")
                        ) {
                          Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(10.dp)
                          ) {
                            if (asset.imageUrl.isNotBlank()) {
                              LivoMediaImage(
                                model = asset.imageUrl,
                                contentDescription = asset.assetName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp))
                              )
                            } else {
                              Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                  .size(44.dp)
                                  .clip(RoundedCornerShape(10.dp))
                                  .background(accentColor.copy(alpha = 0.2f))
                              ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = EnterpriseColors.GoldBright, modifier = Modifier.size(20.dp))
                              }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                              Text(asset.assetName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                              Text(
                                "${if (asset.durationDays > 0) "${asset.durationDays}d" else "Permanent"} • ${asset.coinPrice} coins",
                                color = EnterpriseColors.TextMuted,
                                fontSize = 10.5.sp
                              )
                              Text(
                                text = if (eligible) "Eligible for ${selectedRecipient.role.displayName}"
                                else "Requires ${RoleAssetTarget.formatDisplayNames(asset.targetRole)}",
                                color = if (eligible) Color(0xFF6EE7B7) else Color(0xFFFCA5A5),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                              )
                            }
                            RadioButton(
                              selected = chosen,
                              onClick = { selectedSendAssetId = asset.assetId }
                            )
                          }
                        }
                      }
                    }
                  }
                }
              }
            } else {
              // Original Official / Full Studio send view (unchanged)
              OutlinedTextField(
                value = recipientLivoInput,
                onValueChange = { recipientLivoInput = it.filter { ch -> ch.isDigit() } },
                label = { Text("Recipient Livo ID") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                colors = enterpriseTextFieldColors(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("send_asset_livo_id_input")
              )

              if (recipientLivoInput.isNotBlank()) {
                if (matchedRecipient == null) {
                  Text("No user found with Livo ID $recipientLivoInput", color = EnterpriseColors.Crimson, fontSize = 11.5.sp)
                } else {
                  Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (recipientEligible) Color(0xFF064E3B).copy(alpha = 0.55f) else Color(0xFF7F1D1D).copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, if (recipientEligible) Color(0xFF10B981) else EnterpriseColors.Crimson),
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                      modifier = Modifier.padding(10.dp)
                    ) {
                      LivoMediaImage(
                        model = matchedRecipient.avatarUrl,
                        contentDescription = matchedRecipient.nickname,
                        modifier = Modifier.size(44.dp).clip(CircleShape)
                      )
                      Column(modifier = Modifier.weight(1f)) {
                        Text(matchedRecipient.nickname, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(
                          "ID ${matchedRecipient.livoId} • Role: ${matchedRecipient.role.displayName}",
                          color = Color(0xFFE2E8F0),
                          fontSize = 11.sp
                        )
                        Text(
                          text = if (recipientEligible) "Eligible to receive this decoration ($effectiveSendRolesDisplay)"
                          else "BLOCKED: Requires $effectiveSendRolesDisplay",
                          color = if (recipientEligible) Color(0xFF6EE7B7) else Color(0xFFFCA5A5),
                          fontWeight = FontWeight.Bold,
                          fontSize = 10.5.sp
                        )
                      }
                    }
                  }
                }
              }

              Text("Select Published Decoration", color = EnterpriseColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
              if (publishedRoleAssets.isEmpty()) {
                Text(
                  "No published decorations available for $selectedRolesDisplay.",
                  color = EnterpriseColors.TextMuted,
                  fontSize = 11.5.sp
                )
              } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  items(publishedRoleAssets, key = { it.assetId }) { asset ->
                    val chosen = selectedSendAsset?.assetId == asset.assetId
                    FilterChip(
                      selected = chosen,
                      onClick = { selectedSendAssetId = asset.assetId },
                      label = {
                        Text(
                          "${asset.assetName} (${RoleAssetTarget.formatShortLabels(asset.targetRole)})",
                          fontSize = 10.5.sp
                        )
                      },
                      modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    )
                  }
                }
              }
            }

            if (!sendOnlyMode || selectedSendAsset != null) {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                  value = sendDurationOverride,
                  onValueChange = { sendDurationOverride = it },
                  label = { Text("Override Days (optional)") },
                  colors = enterpriseTextFieldColors(),
                  singleLine = true,
                  modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                  value = sendNotes,
                  onValueChange = { sendNotes = it },
                  label = { Text("Notes") },
                  colors = enterpriseTextFieldColors(),
                  singleLine = true,
                  modifier = Modifier.weight(1f)
                )
              }

              Button(
                onClick = { showSendConfirm = true },
                enabled = senderAuthorizedForAsset && recipientEligible && selectedSendAsset != null,
                colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("send_asset_confirm_trigger")
              ) {
                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (sendOnlyMode) "Send Decoration" else "Deliver Decoration to User", fontWeight = FontWeight.Bold)
              }
            }
          }
        }
      }
    } else {
      // 3. Delivery History Tab
      if (deliveryHistory.isEmpty()) {
        item {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = EnterpriseColors.SurfaceCard,
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              "No delivery records for $selectedRolesDisplay yet.",
              color = EnterpriseColors.TextMuted,
              fontSize = 12.sp,
              modifier = Modifier.padding(20.dp)
            )
          }
        }
      } else {
        items(deliveryHistory, key = { it.deliveryId }) { rec ->
          val sdf = remember { SimpleDateFormat("dd MMM HH:mm", Locale.US) }
          Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
            border = BorderStroke(0.6.dp, EnterpriseColors.BorderSubtle),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(rec.assetName, color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(rec.deliveryType, color = EnterpriseColors.GoldBright, fontWeight = FontWeight.SemiBold, fontSize = 10.sp)
              }
              Text(
                "To: ${rec.recipientName} (ID ${rec.recipientLivoId}) • From: ${rec.senderName}",
                color = EnterpriseColors.TextMuted,
                fontSize = 11.sp
              )
              Text(
                "${RoleAssetType.label(rec.assetType)} • ${if (rec.durationDays > 0) "${rec.durationDays}d" else "Permanent"} • ${sdf.format(Date(rec.deliveredAt))}",
                color = EnterpriseColors.Sky,
                fontSize = 10.5.sp
              )
            }
          }
        }
      }
    }
  }

  // Publish / Draft Confirmation Dialog
  pendingPublishConfirm?.let { publishNow ->
    AlertDialog(
      onDismissRequest = { pendingPublishConfirm = null },
      containerColor = EnterpriseColors.SurfaceCard,
      title = {
        Text(
          if (publishNow) "Publish to ${selectedRoles.size} Role${if (selectedRoles.size == 1) "" else "s"}?" else "Save Draft?",
          color = EnterpriseColors.GoldBright,
          fontWeight = FontWeight.Bold
        )
      },
      text = {
        Text(
          "Decoration '$assetName' (${RoleAssetType.label(assetType)}) will ONLY be visible to and sendable by: $selectedRolesDisplay.",
          color = EnterpriseColors.TextMain,
          fontSize = 13.sp
        )
      },
      confirmButton = {
        Button(
          onClick = {
            pendingPublishConfirm = null
            scope.launch {
              val base = editingAssetId?.let { id -> allRoleAssets.firstOrNull { it.assetId == id } }
                ?: RoleAssetEntity(assetName = assetName.trim(), targetRole = selectedRoleKeysCsv)
              val res = repository.roleAssets.saveRoleAsset(
                asset = base.copy(
                  assetName = assetName.trim(),
                  description = assetDesc.trim(),
                  assetType = assetType,
                  targetRole = selectedRoleKeysCsv,
                  imageUrl = imageUrl,
                  animationUrl = animationUrl,
                  coinPrice = coinPriceText.toLongOrNull() ?: 0L,
                  durationDays = durationDaysText.toIntOrNull() ?: -1,
                  category = selectedRoleKeysCsv
                ),
                publishNow = publishNow
              )
              res.onSuccess {
                Toast.makeText(
                  context,
                  if (publishNow) "Published ${it.assetName} to $selectedRolesDisplay" else "Saved draft ${it.assetName}",
                  Toast.LENGTH_SHORT
                ).show()
                resetForm()
              }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Save failed", Toast.LENGTH_LONG).show()
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black)
        ) { Text(if (publishNow) "Confirm Publish" else "Save Draft", fontWeight = FontWeight.Bold) }
      },
      dismissButton = {
        TextButton(onClick = { pendingPublishConfirm = null }) { Text("Cancel", color = EnterpriseColors.TextMuted) }
      }
    )
  }

  // Send Asset Confirmation Dialog
  if (showSendConfirm && selectedRecipient != null && selectedSendAsset != null) {
    AlertDialog(
      onDismissRequest = { showSendConfirm = false },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Confirm Asset Delivery", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold) },
      text = {
        Text(
          "Send '${selectedSendAsset.assetName}' (${RoleAssetTarget.formatDisplayNames(selectedSendAsset.targetRole)}) to ${selectedRecipient.nickname} (ID ${selectedRecipient.livoId})?",
          color = EnterpriseColors.TextMain,
          fontSize = 13.sp
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showSendConfirm = false
            scope.launch {
              val overrideDays = sendDurationOverride.trim().toIntOrNull()
              val res = repository.roleAssets.sendRoleAssetToUser(
                recipientLivoId = selectedRecipient.livoId,
                assetId = selectedSendAsset.assetId,
                durationDaysOverride = overrideDays,
                notes = sendNotes
              )
              res.onSuccess {
                Toast.makeText(context, "Delivered to ${selectedRecipient.nickname}!", Toast.LENGTH_SHORT).show()
                sendNotes = ""
                sendDurationOverride = ""
              }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Delivery blocked", Toast.LENGTH_LONG).show()
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black)
        ) { Text("Confirm Send", fontWeight = FontWeight.Bold) }
      },
      dismissButton = {
        TextButton(onClick = { showSendConfirm = false }) { Text("Cancel", color = EnterpriseColors.TextMuted) }
      }
    )
  }

  // Delete Confirmation Dialog
  pendingDeleteAsset?.let { asset ->
    AlertDialog(
      onDismissRequest = { pendingDeleteAsset = null },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Delete Decoration?", color = EnterpriseColors.Crimson, fontWeight = FontWeight.Bold) },
      text = { Text("Remove '${asset.assetName}' from ${RoleAssetTarget.formatDisplayNames(asset.targetRole)}?", color = EnterpriseColors.TextMain) },
      confirmButton = {
        Button(
          onClick = {
            pendingDeleteAsset = null
            scope.launch {
              val res = repository.roleAssets.deleteRoleAsset(asset.assetId)
              Toast.makeText(context, res.fold({ "Deleted" }, { it.message ?: "Failed" }), Toast.LENGTH_SHORT).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Crimson)
        ) { Text("Delete", color = Color.White, fontWeight = FontWeight.Bold) }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeleteAsset = null }) { Text("Cancel", color = EnterpriseColors.TextMuted) }
      }
    )
  }

  // Live Preview Dialog
  previewAsset?.let { asset ->
    AlertDialog(
      onDismissRequest = { previewAsset = null },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text(asset.assetName, color = Color.White, fontWeight = FontWeight.Bold) },
      text = {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(130.dp)
              .clip(RoundedCornerShape(20.dp))
              .background(Brush.linearGradient(listOf(accentColor.copy(alpha = 0.3f), Color(0xFF1E1B4B))))
          ) {
            if (asset.imageUrl.isNotBlank()) {
              LivoMediaImage(
                model = asset.imageUrl,
                contentDescription = asset.assetName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp))
              )
            } else {
              Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = EnterpriseColors.GoldBright, modifier = Modifier.size(44.dp))
            }
          }
          Text(
            "${RoleAssetType.label(asset.assetType)} • ${RoleAssetTarget.formatDisplayNames(asset.targetRole)}",
            color = accentColor,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            RoleAssetTarget.parseTargetRoles(asset.targetRole).forEach { r ->
              val c = Color(r.accentColorHex)
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = c.copy(alpha = 0.22f),
                border = BorderStroke(0.8.dp, c.copy(alpha = 0.7f))
              ) {
                Text(
                  text = r.shortLabel,
                  color = Color.White,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
              }
            }
          }
          if (asset.description.isNotBlank()) {
            Text(asset.description, color = EnterpriseColors.TextMuted, fontSize = 12.sp)
          }
          Text(
            "${asset.coinPrice} coins • ${if (asset.durationDays > 0) "${asset.durationDays} days" else "Permanent"} • ${asset.status}",
            color = EnterpriseColors.GoldBright,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold
          )
        }
      },
      confirmButton = {
        TextButton(onClick = { previewAsset = null }) { Text("Close", color = EnterpriseColors.GoldBright) }
      }
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoleAssetInventoryCard(
  asset: RoleAssetEntity,
  accentColor: Color,
  canEdit: Boolean,
  canSend: Boolean,
  onPreview: () -> Unit,
  onEdit: () -> Unit,
  onSend: () -> Unit,
  onDelete: () -> Unit
) {
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
    border = BorderStroke(0.8.dp, if (asset.status == "DRAFT") EnterpriseColors.Sky else accentColor.copy(alpha = 0.55f)),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (asset.imageUrl.isNotBlank()) {
          LivoMediaImage(
            model = asset.imageUrl,
            contentDescription = asset.assetName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp))
          )
        } else {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(48.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(accentColor.copy(alpha = 0.22f))
          ) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = accentColor)
          }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              asset.assetName,
              color = Color.White,
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false)
            )
            Text(
              asset.status,
              color = if (asset.status == "PUBLISHED") Color(0xFF34D399) else EnterpriseColors.Sky,
              fontWeight = FontWeight.Bold,
              fontSize = 9.5.sp
            )
          }
          Text(
            "${RoleAssetType.label(asset.assetType)} • ${asset.coinPrice} coins • ${if (asset.durationDays > 0) "${asset.durationDays}d" else "Perm"}",
            color = EnterpriseColors.TextMuted,
            fontSize = 11.sp
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            RoleAssetTarget.parseTargetRoles(asset.targetRole).forEach { r ->
              val c = Color(r.accentColorHex)
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = c.copy(alpha = 0.2f),
                border = BorderStroke(0.6.dp, c.copy(alpha = 0.65f))
              ) {
                Text(
                  text = r.shortLabel,
                  color = Color.White,
                  fontSize = 9.5.sp,
                  fontWeight = FontWeight.SemiBold,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
              }
            }
          }
        }
      }
      Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
        IconButton(onClick = onPreview, modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)) {
          Icon(Icons.Default.Visibility, contentDescription = "Preview", tint = EnterpriseColors.TextMuted)
        }
        if (canEdit) {
          IconButton(onClick = onEdit, modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)) {
            Icon(Icons.Default.Edit, contentDescription = "Edit", tint = EnterpriseColors.GoldBright)
          }
        }
        if (canSend) {
          IconButton(onClick = onSend, modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)) {
            Icon(Icons.Default.Send, contentDescription = "Send to User", tint = EnterpriseColors.Sky)
          }
        }
        if (canEdit) {
          IconButton(onClick = onDelete, modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)) {
            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = EnterpriseColors.Crimson)
          }
        }
      }
    }
  }
}
