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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.components.LivoMediaImage
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun BannerManagementSection(
  repository: LivoRepository,
  isOfficialOwner: Boolean
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val banners by repository.banners.observeAllBanners().collectAsState(initial = emptyList())
  val permissions by repository.banners.observeAllBannerPermissions().collectAsState(initial = emptyList())
  val auditLogs by repository.banners.observeBannerAuditLogs().collectAsState(initial = emptyList())
  val allUsers by repository.observeAllUsers().collectAsState(initial = emptyList())

  var showEditorDialog by remember { mutableStateOf(false) }
  var editingBanner by remember { mutableStateOf<HomeBannerEntity?>(null) }
  var showPermissionDialog by remember { mutableStateOf(false) }

  val totalImpressions = banners.sumOf { it.impressionCount }
  val totalClicks = banners.sumOf { it.clickCount }

  Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
    Card(
      shape = RoundedCornerShape(16.dp),
      colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated),
      border = BorderStroke(1.dp, LivoViolet.copy(alpha = 0.5f)),
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(modifier = Modifier.padding(14.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Column {
            Text("Home Banner Management", color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
            Text(
              text = "${banners.count { it.isEnabled }} active • $totalImpressions views • $totalClicks clicks",
              color = LivoCyanLight,
              fontSize = 11.sp
            )
          }
          Button(
            onClick = {
              editingBanner = null
              showEditorDialog = true
            },
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
            modifier = Modifier.testTag("create_banner_button")
          ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Add Banner", fontSize = 12.sp, fontWeight = FontWeight.Bold)
          }
        }

        if (isOfficialOwner) {
          Spacer(modifier = Modifier.height(10.dp))
          OutlinedButton(
            onClick = { showPermissionDialog = true },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("manage_banner_permissions_button")
          ) {
            Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = LivoGold, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Assign / Revoke Manager Banner Access (${permissions.count { it.canManageBanners }})", color = LivoGold, fontSize = 12.sp)
          }
        }
      }
    }

    banners.forEach { banner ->
      Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurfaceCard),
        border = BorderStroke(0.8.dp, if (banner.isEnabled) Color(banner.primaryColorHex) else DarkSurfaceBorder),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(width = 72.dp, height = 46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.horizontalGradient(listOf(Color(banner.primaryColorHex), Color(banner.secondaryColorHex))))
            ) {
              if (banner.imageUrl.isNotBlank()) {
                LivoMediaImage(
                  model = banner.imageUrl,
                  contentDescription = banner.title,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize()
                )
              } else {
                Text(banner.badgeText, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
              }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(banner.title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
              Text(
                text = "#${banner.priorityOrder} • ${banner.actionType}: ${banner.targetValue.ifBlank { "Details" }}",
                color = LivoCyanLight,
                fontSize = 10.sp
              )
              Text(
                text = "Views: ${banner.impressionCount} • Clicks: ${banner.clickCount}",
                color = TextTertiary,
                fontSize = 10.sp
              )
            }
            Switch(
              checked = banner.isEnabled,
              onCheckedChange = { enabled ->
                scope.launch { repository.banners.toggleBanner(banner.id, enabled) }
              }
            )
          }

          Spacer(modifier = Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
              onClick = { scope.launch { repository.banners.moveBannerPriority(banner.id, -1) } },
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
              modifier = Modifier.weight(1f)
            ) { Text("↑ Up", fontSize = 11.sp) }
            OutlinedButton(
              onClick = { scope.launch { repository.banners.moveBannerPriority(banner.id, 1) } },
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
              modifier = Modifier.weight(1f)
            ) { Text("↓ Down", fontSize = 11.sp) }
            OutlinedButton(
              onClick = {
                editingBanner = banner
                showEditorDialog = true
              },
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
              modifier = Modifier.weight(1f)
            ) { Text("Edit", fontSize = 11.sp) }
            OutlinedButton(
              onClick = {
                scope.launch {
                  repository.banners.deleteBanner(banner.id)
                  Toast.makeText(context, "Banner deleted", Toast.LENGTH_SHORT).show()
                }
              },
              colors = ButtonDefaults.outlinedButtonColors(contentColor = LivoRose),
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
              modifier = Modifier.weight(1f)
            ) { Text("Delete", fontSize = 11.sp) }
          }
        }
      }
    }

    if (auditLogs.isNotEmpty()) {
      Text("Banner Audit Log", color = TextSecondary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
      auditLogs.take(6).forEach { log ->
        Surface(shape = RoundedCornerShape(10.dp), color = DarkSurfaceCard, modifier = Modifier.fillMaxWidth()) {
          Column(modifier = Modifier.padding(8.dp)) {
            Text("${log.action} • ${log.actorName} (${log.actorRole})", color = LivoGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text(log.details, color = TextSecondary, fontSize = 10.sp)
          }
        }
      }
    }
  }

  if (showEditorDialog) {
    BannerEditorDialog(
      initial = editingBanner,
      repository = repository,
      onDismiss = { showEditorDialog = false },
      onSave = { title, subtitle, badge, imageUrl, primaryHex, secondaryHex, actionType, target, priority, durationDays, enabled ->
        scope.launch {
          val res = repository.banners.saveBanner(
            existingId = editingBanner?.id,
            title = title,
            subtitle = subtitle,
            badgeText = badge,
            imageUrl = imageUrl,
            primaryColorHex = primaryHex,
            secondaryColorHex = secondaryHex,
            actionType = actionType,
            targetValue = target,
            priorityOrder = priority,
            durationDays = durationDays,
            isEnabled = enabled
          )
          res.onSuccess {
            showEditorDialog = false
            Toast.makeText(context, "Banner saved", Toast.LENGTH_SHORT).show()
          }.onFailure { err ->
            Toast.makeText(context, err.message ?: "Error saving banner", Toast.LENGTH_SHORT).show()
          }
        }
      }
    )
  }

  if (showPermissionDialog && isOfficialOwner) {
    ManagerBannerPermissionDialog(
      managers = allUsers.filter { it.role == UserRole.MANAGER },
      permissions = permissions,
      onTogglePermission = { livoId, grant ->
        scope.launch {
          val res = repository.banners.setManagerBannerPermission(livoId, grant)
          res.onSuccess {
            Toast.makeText(context, if (grant) "Manager permission granted" else "Manager permission revoked", Toast.LENGTH_SHORT).show()
          }.onFailure { err ->
            Toast.makeText(context, err.message ?: "Failed", Toast.LENGTH_SHORT).show()
          }
        }
      },
      onDismiss = { showPermissionDialog = false }
    )
  }
}

@Composable
private fun BannerEditorDialog(
  initial: HomeBannerEntity?,
  repository: LivoRepository,
  onDismiss: () -> Unit,
  onSave: (String, String, String, String, Long, Long, String, String, Int, Int, Boolean) -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var title by remember { mutableStateOf(initial?.title ?: "") }
  var subtitle by remember { mutableStateOf(initial?.subtitle ?: "") }
  var badge by remember { mutableStateOf(initial?.badgeText ?: "OFFICIAL") }
  var imageUrl by remember { mutableStateOf(initial?.imageUrl ?: "") }
  var isUploadingBanner by remember { mutableStateOf(false) }
  var uploadError by remember { mutableStateOf<String?>(null) }
  var actionType by remember { mutableStateOf(initial?.actionType ?: "INTERNAL_PAGE") }
  var targetValue by remember { mutableStateOf(initial?.targetValue ?: "vip_center") }
  var priorityText by remember { mutableStateOf((initial?.priorityOrder ?: 1).toString()) }
  var durationText by remember { mutableStateOf("90") }
  var isEnabled by remember { mutableStateOf(initial?.isEnabled ?: true) }
  var selectedPaletteIdx by remember { mutableStateOf(0) }

  val palettes = listOf(
    0xFF4C1D95L to 0xFFDB2777L,
    0xFF0F172AL to 0xFF0891B2L,
    0xFF78350FL to 0xFFF59E0BL,
    0xFF064E3BL to 0xFF10B981L
  )

  val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    scope.launch {
      isUploadingBanner = true
      uploadError = null
      val res = repository.uploadImageToCloudStorage(uri, "banners", "banner")
      isUploadingBanner = false
      res.onSuccess { uploadedUrl ->
        imageUrl = uploadedUrl
        Toast.makeText(context, "Banner image uploaded to cloud storage", Toast.LENGTH_SHORT).show()
      }.onFailure { err ->
        uploadError = err.message ?: "Failed to upload banner image"
        Toast.makeText(context, uploadError, Toast.LENGTH_SHORT).show()
      }
    }
  }

  AlertDialog(
    onDismissRequest = { if (!isUploadingBanner) onDismiss() },
    containerColor = DarkSurfaceElevated,
    title = { Text(if (initial == null) "Create Home Banner" else "Edit Home Banner", color = TextPrimary, fontWeight = FontWeight.Bold) },
    text = {
      LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 420.dp)) {
        item {
          OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Banner Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        item {
          OutlinedTextField(value = subtitle, onValueChange = { subtitle = it }, label = { Text("Subtitle / Promo Text") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        item {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = badge, onValueChange = { badge = it }, label = { Text("Badge") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = priorityText, onValueChange = { priorityText = it.filter(Char::isDigit) }, label = { Text("Priority") }, singleLine = true, modifier = Modifier.weight(0.7f))
          }
        }
        item {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(
                enabled = !isUploadingBanner,
                onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.heightIn(min = 48.dp)
              ) {
                Text(if (isUploadingBanner) "Uploading..." else "Pick & Upload Image", fontSize = 11.sp)
              }
              if (imageUrl.isNotBlank() && !isUploadingBanner) {
                TextButton(onClick = { imageUrl = ""; uploadError = null }) { Text("Clear", color = LivoRose, fontSize = 11.sp) }
              }
            }
            if (imageUrl.isNotBlank() && !imageUrl.startsWith("content://")) {
              LivoMediaImage(
                model = imageUrl,
                contentDescription = "Banner Preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(10.dp))
              )
            }
            uploadError?.let { err ->
              Text(err, color = LivoRose, fontSize = 10.5.sp)
            }
          }
        }
        item {
          Text("Click Action Type", color = TextSecondary, fontSize = 11.sp)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf("INTERNAL_PAGE", "ROOM", "USER_PROFILE", "REELS", "EVENT", "DETAILS")) { act ->
              FilterChip(selected = actionType == act, onClick = { actionType = act }, label = { Text(act, fontSize = 10.sp) })
            }
          }
        }
        item {
          OutlinedTextField(
            value = targetValue,
            onValueChange = { targetValue = it },
            label = { Text("Target (vip_center, rankings, Room ID, MILO ID, or info)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
        }
        item {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
              value = durationText,
              onValueChange = { durationText = it.filter(Char::isDigit) },
              label = { Text("Active Days (0=∞)") },
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            Switch(checked = isEnabled, onCheckedChange = { isEnabled = it })
          }
        }
        item {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            palettes.forEachIndexed { idx, pair ->
              Box(
                modifier = Modifier
                  .size(28.dp)
                  .clip(RoundedCornerShape(8.dp))
                  .background(Brush.horizontalGradient(listOf(Color(pair.first), Color(pair.second))))
                  .clickable { selectedPaletteIdx = idx }
              )
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val pal = palettes[selectedPaletteIdx]
          onSave(
            title,
            subtitle,
            badge,
            imageUrl,
            pal.first,
            pal.second,
            actionType,
            targetValue,
            priorityText.toIntOrNull() ?: 1,
            durationText.toIntOrNull() ?: 90,
            isEnabled
          )
        },
        colors = ButtonDefaults.buttonColors(containerColor = LivoViolet)
      ) { Text("Save Banner") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) } }
  )
}

@Composable
private fun ManagerBannerPermissionDialog(
  managers: List<UserEntity>,
  permissions: List<BannerPermissionEntity>,
  onTogglePermission: (Long, Boolean) -> Unit,
  onDismiss: () -> Unit
) {
  var livoIdInput by remember { mutableStateOf("") }
  val permMap = permissions.associateBy { it.userId }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = DarkSurfaceElevated,
    title = { Text("Manager Banner Permissions", color = TextPrimary, fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Grant or revoke Manager access to create/edit Home banners:", color = TextSecondary, fontSize = 11.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
          OutlinedTextField(
            value = livoIdInput,
            onValueChange = { livoIdInput = it.filter(Char::isDigit) },
            label = { Text("Manager MILO ID") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          Button(
            onClick = { livoIdInput.toLongOrNull()?.let { onTogglePermission(it, true) } },
            colors = ButtonDefaults.buttonColors(containerColor = SpeakingGreen)
          ) { Text("Grant", fontSize = 11.sp) }
        }
        if (managers.isEmpty()) {
          Text("No Manager accounts registered yet.", color = TextTertiary, fontSize = 11.sp)
        } else {
          managers.forEach { mgr ->
            val allowed = permMap[mgr.id]?.canManageBanners == true
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth()
            ) {
              Column {
                Text(mgr.nickname, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("MILO ID: ${mgr.livoId}", color = TextTertiary, fontSize = 10.sp)
              }
              Switch(checked = allowed, onCheckedChange = { onTogglePermission(mgr.livoId, it) })
            }
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
  )
}
