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

@Composable
fun RoleBasedAssetStudioView(
  repository: LivoRepository,
  lockedTargetRole: RoleAssetTarget? = null,
  initialSubTab: Int = 0
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val isSuperOfficial = currentUser?.let { it.isSuperOfficialAdmin() || it.role == UserRole.OFFICIAL } == true

  var selectedRole by remember(lockedTargetRole) {
    mutableStateOf(lockedTargetRole ?: RoleAssetTarget.ASSISTANT_OFFICIAL)
  }
  var activeSubTab by remember { mutableStateOf(initialSubTab) } // 0 = Studio & Inventory, 1 = Send Asset, 2 = Delivery History

  val rolePermissions by repository.roleAssets.observeRolePermission(selectedRole.key).collectAsState(initial = null)
  val effectivePerms by produceState(
    initialValue = RolePermissionConfigEntity(roleKey = selectedRole.key),
    currentUser?.id, currentUser?.role, rolePermissions
  ) {
    val u = currentUser
    value = if (u != null) repository.roleAssets.getEffectivePermissionsForUser(u)
    else RolePermissionConfigEntity(roleKey = "USER")
  }

  val canCreate = isSuperOfficial || effectivePerms.canCreateAssets
  val canPublish = isSuperOfficial || effectivePerms.canPublishAssets
  val canSend = isSuperOfficial || effectivePerms.canSendAssets

  val roleAssets by remember(selectedRole.key) {
    repository.roleAssets.observeRoleAssets(selectedRole.key)
  }.collectAsState(initial = emptyList())
  val deliveryHistory by remember(selectedRole.key) {
    repository.roleAssets.observeDeliveryHistoryForRole(selectedRole.key)
  }.collectAsState(initial = emptyList())
  val allUsers by repository.observeAllUsers().collectAsState(initial = emptyList())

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
  var selectedSendAssetId by remember(selectedRole.key) { mutableStateOf("") }
  var sendDurationOverride by remember { mutableStateOf("") }
  var sendNotes by remember { mutableStateOf("") }
  var showSendConfirm by remember { mutableStateOf(false) }

  val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) {
      scope.launch {
        isUploading = true
        val res = repository.managerAssets.uploadAssetFromUri(
          uri,
          "${selectedRole.key}_$assetType",
          assetName.ifBlank { "${selectedRole.shortLabel} ${RoleAssetType.label(assetType)}" },
          "IMAGE"
        )
        isUploading = false
        res.onSuccess { (url, _) ->
          imageUrl = url
          Toast.makeText(context, "Image uploaded for ${selectedRole.displayName}", Toast.LENGTH_SHORT).show()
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
        a.assetId.contains(searchQuery, true)
      val matchesStatus = statusFilter == "ALL" || a.status.equals(statusFilter, true)
      val matchesType = typeFilter == "ALL" || a.assetType.equals(typeFilter, true)
      matchesSearch && matchesStatus && matchesType
    }
  }

  val publishedRoleAssets = remember(roleAssets) {
    roleAssets.filter { it.status == "PUBLISHED" && it.isEnabled }
  }
  val matchedRecipient = remember(recipientLivoInput, allUsers) {
    val clean = recipientLivoInput.trim()
    if (clean.isBlank()) null else allUsers.firstOrNull { it.livoId.toString() == clean }
  }
  val selectedSendAsset = remember(selectedSendAssetId, publishedRoleAssets) {
    publishedRoleAssets.firstOrNull { it.assetId == selectedSendAssetId } ?: publishedRoleAssets.firstOrNull()
  }
  val recipientEligible = matchedRecipient != null &&
    RoleAssetTarget.matchesUserRole(selectedRole.key, matchedRecipient.role)

  val accentColor = Color(selectedRole.accentColorHex)

  LazyColumn(
    contentPadding = PaddingValues(12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier
      .fillMaxSize()
      .background(EnterpriseColors.BgDark)
      .testTag("role_based_asset_studio")
  ) {
    // 1. Role Selection Tabs (Assistant Official, Manager, Super Admin, BD, Store)
    if (lockedTargetRole == null) {
      item {
        Text(
          "1. Select Target Role",
          color = EnterpriseColors.GoldBright,
          fontWeight = FontWeight.Bold,
          fontSize = 13.sp
        )
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(RoleAssetTarget.entries, key = { it.key }) { role ->
            val selected = role == selectedRole
            val roleAccent = Color(role.accentColorHex)
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (selected) roleAccent.copy(alpha = 0.24f) else EnterpriseColors.SurfaceCard,
              border = BorderStroke(if (selected) 1.6.dp else 0.8.dp, if (selected) roleAccent else EnterpriseColors.BorderSubtle),
              modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .clickable {
                  selectedRole = role
                  resetForm()
                  selectedSendAssetId = ""
                }
                .testTag("role_tab_${role.key}")
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
              ) {
                Icon(
                  imageVector = when (role) {
                    RoleAssetTarget.ASSISTANT_OFFICIAL -> Icons.Default.SupportAgent
                    RoleAssetTarget.MANAGER -> Icons.Default.ManageAccounts
                    RoleAssetTarget.SUPER_ADMIN -> Icons.Default.Shield
                    RoleAssetTarget.BD -> Icons.Default.BusinessCenter
                    RoleAssetTarget.STORE -> Icons.Default.Storefront
                  },
                  contentDescription = role.displayName,
                  tint = if (selected) roleAccent else EnterpriseColors.TextMuted,
                  modifier = Modifier.size(18.dp)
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

    // Selected Role Banner
    item {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = accentColor.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.padding(12.dp)
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Target Role: ${selectedRole.displayName}",
              color = Color.White,
              fontWeight = FontWeight.Bold,
              fontSize = 14.sp
            )
            Text(
              text = selectedRole.description,
              color = EnterpriseColors.TextMuted,
              fontSize = 11.sp
            )
          }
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
      }
    }

    // Sub-tabs: Decorations | Send Decoration | History
    item {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        listOf("Decorations (${roleAssets.size})", "Send Decoration", "History (${deliveryHistory.size})").forEachIndexed { idx, label ->
          val active = activeSubTab == idx
          Button(
            onClick = { activeSubTab = idx },
            colors = ButtonDefaults.buttonColors(
              containerColor = if (active) EnterpriseColors.GoldPrimary else EnterpriseColors.SurfaceCard,
              contentColor = if (active) Color.Black else EnterpriseColors.TextMain
            ),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            modifier = Modifier
              .weight(1f)
              .defaultMinSize(minHeight = 48.dp)
              .testTag("role_studio_subtab_$idx")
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
                text = if (editingAssetId != null) "Edit ${selectedRole.shortLabel} Decoration" else "Create ${selectedRole.displayName} Decoration",
                color = EnterpriseColors.GoldBright,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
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
          placeholder = { Text("Search ${selectedRole.displayName} assets...") },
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
                text = "No ${selectedRole.displayName} assets yet",
                color = EnterpriseColors.TextMain,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
              )
              Text(
                text = "Assets created here are strictly isolated to ${selectedRole.displayName}.",
                color = EnterpriseColors.TextMuted,
                fontSize = 11.sp
              )
            }
          }
        }
      } else {
        items(filteredAssets, key = { it.assetId }) { asset ->
          RoleAssetInventoryCard(
            asset = asset,
            accentColor = accentColor,
            canEdit = canCreate,
            canSend = canSend && asset.status == "PUBLISHED",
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
      // 2. Role-Wise Send Asset Tab
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
          border = BorderStroke(0.8.dp, accentColor.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
              "Send ${selectedRole.displayName} Asset",
              color = EnterpriseColors.GoldBright,
              fontWeight = FontWeight.Bold,
              fontSize = 14.sp
            )
            Text(
              "Only users with the ${selectedRole.displayName} role can receive these items.",
              color = EnterpriseColors.TextMuted,
              fontSize = 11.sp
            )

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
                        text = if (recipientEligible) "Eligible to receive ${selectedRole.displayName} assets"
                        else "BLOCKED: Requires ${selectedRole.displayName} role",
                        color = if (recipientEligible) Color(0xFF6EE7B7) else Color(0xFFFCA5A5),
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.5.sp
                      )
                    }
                  }
                }
              }
            }

            Text("Select Published Asset", color = EnterpriseColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            if (publishedRoleAssets.isEmpty()) {
              Text(
                "No published ${selectedRole.displayName} assets available to send.",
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
                    label = { Text("${asset.assetName} (${RoleAssetType.label(asset.assetType)})", fontSize = 10.5.sp) },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                  )
                }
              }
            }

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
              enabled = canSend && recipientEligible && selectedSendAsset != null,
              colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
              modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("send_asset_confirm_trigger")
            ) {
              Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Deliver Asset to User", fontWeight = FontWeight.Bold)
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
              "No delivery records for ${selectedRole.displayName} yet.",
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
          if (publishNow) "Publish to ${selectedRole.displayName}?" else "Save Draft?",
          color = EnterpriseColors.GoldBright,
          fontWeight = FontWeight.Bold
        )
      },
      text = {
        Text(
          "Asset '$assetName' (${RoleAssetType.label(assetType)}) will be strictly scoped to ${selectedRole.displayName}.",
          color = EnterpriseColors.TextMain,
          fontSize = 13.sp
        )
      },
      confirmButton = {
        Button(
          onClick = {
            pendingPublishConfirm = null
            scope.launch {
              val base = editingAssetId?.let { id -> roleAssets.firstOrNull { it.assetId == id } }
                ?: RoleAssetEntity(assetName = assetName.trim(), targetRole = selectedRole.key)
              val res = repository.roleAssets.saveRoleAsset(
                asset = base.copy(
                  assetName = assetName.trim(),
                  description = assetDesc.trim(),
                  assetType = assetType,
                  targetRole = selectedRole.key,
                  imageUrl = imageUrl,
                  animationUrl = animationUrl,
                  coinPrice = coinPriceText.toLongOrNull() ?: 0L,
                  durationDays = durationDaysText.toIntOrNull() ?: -1,
                  category = selectedRole.key
                ),
                publishNow = publishNow
              )
              res.onSuccess {
                Toast.makeText(
                  context,
                  if (publishNow) "Published ${it.assetName} to ${selectedRole.displayName}" else "Saved draft ${it.assetName}",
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
  if (showSendConfirm && matchedRecipient != null && selectedSendAsset != null) {
    AlertDialog(
      onDismissRequest = { showSendConfirm = false },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Confirm Asset Delivery", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold) },
      text = {
        Text(
          "Send '${selectedSendAsset.assetName}' (${selectedRole.displayName}) to ${matchedRecipient.nickname} (ID ${matchedRecipient.livoId})?",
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
                recipientLivoId = matchedRecipient.livoId,
                assetId = selectedSendAsset.assetId,
                durationDaysOverride = overrideDays,
                notes = sendNotes
              )
              res.onSuccess {
                Toast.makeText(context, "Delivered to ${matchedRecipient.nickname}!", Toast.LENGTH_SHORT).show()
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
      title = { Text("Delete Asset?", color = EnterpriseColors.Crimson, fontWeight = FontWeight.Bold) },
      text = { Text("Remove '${asset.assetName}' from ${selectedRole.displayName}?", color = EnterpriseColors.TextMain) },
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
            "${RoleAssetType.label(asset.assetType)} • ${RoleAssetTarget.fromKey(asset.targetRole).displayName}",
            color = accentColor,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp
          )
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
        Column(modifier = Modifier.weight(1f)) {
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
