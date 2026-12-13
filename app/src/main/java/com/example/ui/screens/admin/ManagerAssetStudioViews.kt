package com.example.ui.screens.admin

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.data.repository.ManagerAssetsEngine
import com.example.ui.components.LivoMediaImage
import com.example.ui.screens.enterprise.*
import kotlinx.coroutines.launch

@Composable
fun ManagerAssetStudioView(
  repository: LivoRepository,
  isOwnerOrSuperAdmin: Boolean
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val userId = currentUser?.id.orEmpty()
  val canFrames by remember(userId, isOwnerOrSuperAdmin) {
    mutableStateOf(isOwnerOrSuperAdmin)
  }.let { state ->
    LaunchedEffect(userId) { state.value = isOwnerOrSuperAdmin || repository.managerAssets.canManageCapability(userId, "FRAMES") }
    state
  }
  val canBubbles by produceState(initialValue = isOwnerOrSuperAdmin, userId) {
    value = isOwnerOrSuperAdmin || repository.managerAssets.canManageCapability(userId, "BUBBLES")
  }
  val canWaves by produceState(initialValue = isOwnerOrSuperAdmin, userId) {
    value = isOwnerOrSuperAdmin || repository.managerAssets.canManageCapability(userId, "SOUND_WAVES")
  }
  val canBadges by produceState(initialValue = isOwnerOrSuperAdmin, userId) {
    value = isOwnerOrSuperAdmin || repository.managerAssets.canManageCapability(userId, "BADGES")
  }

  val frames by repository.managerAssets.observeAllFrames().collectAsState(initial = emptyList())
  val bubbles by repository.managerAssets.observeAllBubbles().collectAsState(initial = emptyList())
  val waves by repository.managerAssets.observeAllSoundWaves().collectAsState(initial = emptyList())
  val badges by repository.managerAssets.observeAllBadges().collectAsState(initial = emptyList())
  val allUsers by repository.observeAllUsers().collectAsState(initial = emptyList())
  val badgeAssignments by repository.managerAssets.observeAllBadgeAssignments().collectAsState(initial = emptyList())

  var selectedSubTab by remember { mutableStateOf(0) } // 0=Frames, 1=Bubbles, 2=Sound Waves, 3=Badges
  var assignTargetLivoId by remember { mutableStateOf("") }

  // Form states
  var assetName by remember { mutableStateOf("") }
  var assetDesc by remember { mutableStateOf("") }
  var assetCategory by remember { mutableStateOf("GENERAL") }
  var assetPrice by remember { mutableStateOf("0") }
  var assetDuration by remember { mutableStateOf("-1") }
  var assetOrder by remember { mutableStateOf("1") }
  var isFree by remember { mutableStateOf(true) }
  var isVipOnly by remember { mutableStateOf(false) }
  var isAnimated by remember { mutableStateOf(false) }
  var uploadedMediaUrl by remember { mutableStateOf("") }
  var wavePattern by remember { mutableStateOf("NEON_PULSE") }
  var badgeRarity by remember { mutableStateOf("RARE") }
  var badgeTier by remember { mutableStateOf("VIP") }
  var badgeEmoji by remember { mutableStateOf("🏅") }
  var isUploading by remember { mutableStateOf(false) }
  var lastPickedAssetUri by remember { mutableStateOf<Uri?>(null) }
  var isAnalyzing by remember { mutableStateOf(false) }
  var aiSuggestion by remember { mutableStateOf<ManagerAssetsEngine.AssetAiSuggestion?>(null) }

  val mediaPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      lastPickedAssetUri = uri
      aiSuggestion = null
      scope.launch {
        isUploading = true
        val cat = when (selectedSubTab) {
          0 -> "FRAME"
          1 -> "BUBBLE"
          2 -> "SOUND_WAVE"
          else -> "BADGE"
        }
        val res = repository.managerAssets.uploadAssetFromUri(uri, cat, assetName.ifBlank { cat }, "IMAGE")
        isUploading = false
        res.onSuccess { (url, _) ->
          uploadedMediaUrl = url
          Toast.makeText(context, "Media uploaded to Cloud Storage!", Toast.LENGTH_SHORT).show()
        }.onFailure { err ->
          Toast.makeText(context, err.message ?: "Upload failed", Toast.LENGTH_SHORT).show()
        }
      }
    }
  }

  LazyColumn(
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    item {
      EnterpriseSectionBanner(
        title = "Manager Decoration Studio",
        subtitle = "Publish PNG, WEBP & GIF Frames, Chat Bubbles, Sound Waves, and Badges directly to user backpacks.",
        badgeText = "LIVE SYNC",
        icon = Icons.Default.AutoAwesome
      )
    }

    item {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val tabs = listOf(0 to "Frames (${frames.size})", 1 to "Bubbles (${bubbles.size})", 2 to "Sound Waves (${waves.size})", 3 to "Badges (${badges.size})")
        items(tabs) { (idx, label) ->
          FilterChip(
            selected = selectedSubTab == idx,
            onClick = { selectedSubTab = idx },
            label = { Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
            modifier = Modifier.testTag("studio_tab_$idx")
          )
        }
      }
    }

    item {
      val allowed = when (selectedSubTab) {
        0 -> canFrames
        1 -> canBubbles
        2 -> canWaves
        else -> canBadges
      }
      if (!allowed) {
        Text("You do not have manager permission for this section.", color = EnterpriseColors.Crimson, fontSize = 13.sp)
      } else {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
          border = BorderStroke(0.8.dp, EnterpriseColors.GoldBorder)
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
            Text(
              text = when (selectedSubTab) {
                0 -> "Create / Upload Profile Frame"
                1 -> "Create / Upload Chat Bubble"
                2 -> "Create / Upload Sound Wave"
                else -> "Create / Upload Custom Badge"
              },
              color = EnterpriseColors.GoldBright,
              fontWeight = FontWeight.Bold,
              fontSize = 14.sp
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              if (uploadedMediaUrl.isNotBlank()) {
                LivoMediaImage(
                  model = uploadedMediaUrl,
                  contentDescription = "Uploaded Preview",
                  contentScale = ContentScale.Fit,
                  modifier = Modifier.size(56.dp).clip(CircleShape).background(EnterpriseColors.SurfaceElevated)
                )
              }
              Button(
                onClick = { mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                enabled = !isUploading,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
              ) {
                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isUploading) "Uploading..." else "Pick PNG / WEBP / GIF", fontSize = 11.5.sp)
              }
              OutlinedButton(
                onClick = {
                  val targetUri = lastPickedAssetUri ?: return@OutlinedButton
                  scope.launch {
                    isAnalyzing = true
                    val res = repository.managerAssets.analyzeDecorationAsset(context, targetUri, assetName)
                    isAnalyzing = false
                    res.onSuccess { sug ->
                      aiSuggestion = sug
                      if (assetName.isBlank()) assetName = sug.suggestedTitle
                      if (assetDesc.isBlank()) assetDesc = sug.suggestedDescription
                      Toast.makeText(context, "AI analyzed ${sug.widthPx}x${sug.heightPx} (${sug.base64Kb} KB)", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                      Toast.makeText(context, err.message ?: "AI analysis failed", Toast.LENGTH_SHORT).show()
                    }
                  }
                },
                enabled = lastPickedAssetUri != null && !isUploading && !isAnalyzing,
                border = BorderStroke(1.dp, EnterpriseColors.Sky),
                modifier = Modifier.heightIn(min = 48.dp).testTag("studio_ai_analyze_button")
              ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = "AI Analyze Asset", tint = EnterpriseColors.Sky, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (isAnalyzing) "..." else "AI Analyze", color = EnterpriseColors.Sky, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
              }
            }

            aiSuggestion?.let { sug ->
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (sug.isDuplicate) EnterpriseColors.Crimson.copy(alpha = 0.16f) else EnterpriseColors.Sky.copy(alpha = 0.12f),
                border = BorderStroke(0.8.dp, if (sug.isDuplicate) EnterpriseColors.Crimson else EnterpriseColors.Sky),
                modifier = Modifier.fillMaxWidth().testTag("studio_ai_suggestion_card")
              ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                  Text(
                    text = "AI Media Inspector • ${sug.widthPx}×${sug.heightPx}px • ${sug.base64Kb} KB • Suggested: ${sug.suggestedCategory}",
                    color = EnterpriseColors.Sky,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                  )
                  Text(sug.suggestedDescription, color = EnterpriseColors.TextMuted, fontSize = 10.5.sp)
                  if (sug.isDuplicate) {
                    Text(
                      text = "Duplicate Alert (SHA-256 match): Matches existing '${sug.duplicateAssetName ?: "catalog asset"}'.",
                      color = EnterpriseColors.Crimson,
                      fontWeight = FontWeight.Bold,
                      fontSize = 11.sp
                    )
                  }
                }
              }
            }

            OutlinedTextField(
              value = assetName,
              onValueChange = { assetName = it },
              label = { Text("Asset Name") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("studio_asset_name")
            )
            OutlinedTextField(
              value = assetDesc,
              onValueChange = { assetDesc = it },
              label = { Text("Description") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = assetPrice,
                onValueChange = { assetPrice = it },
                label = { Text("Coin Price") },
                colors = enterpriseTextFieldColors(),
                singleLine = true,
                modifier = Modifier.weight(1f)
              )
              OutlinedTextField(
                value = assetDuration,
                onValueChange = { assetDuration = it },
                label = { Text("Days (-1 perm)") },
                colors = enterpriseTextFieldColors(),
                singleLine = true,
                modifier = Modifier.weight(1f)
              )
              OutlinedTextField(
                value = assetOrder,
                onValueChange = { assetOrder = it },
                label = { Text("Order") },
                colors = enterpriseTextFieldColors(),
                singleLine = true,
                modifier = Modifier.weight(0.7f)
              )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = isFree, onCheckedChange = { isFree = it })
                Text("Free", color = EnterpriseColors.TextMain, fontSize = 12.sp)
              }
              Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = isVipOnly, onCheckedChange = { isVipOnly = it })
                Text("VIP", color = EnterpriseColors.TextMain, fontSize = 12.sp)
              }
              Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = isAnimated, onCheckedChange = { isAnimated = it })
                Text("Animated", color = EnterpriseColors.TextMain, fontSize = 12.sp)
              }
            }

            when (selectedSubTab) {
              0 -> LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf("GENERAL", "VIP", "ROYAL", "EVENT", "SPECIAL")) { cat ->
                  FilterChip(selected = assetCategory == cat, onClick = { assetCategory = cat }, label = { Text(cat, fontSize = 10.sp) })
                }
              }
              2 -> LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf("NEON_PULSE", "RIPPLE_GOLD", "AURORA_RING", "HEARTBEAT", "CYBER_EQ")) { p ->
                  FilterChip(selected = wavePattern == p, onClick = { wavePattern = p }, label = { Text(p, fontSize = 10.sp) })
                }
              }
              3 -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  OutlinedTextField(
                    value = badgeEmoji,
                    onValueChange = { badgeEmoji = it },
                    label = { Text("Emoji") },
                    colors = enterpriseTextFieldColors(),
                    singleLine = true,
                    modifier = Modifier.weight(0.4f)
                  )
                  LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    items(listOf("COMMON", "RARE", "EPIC", "ROYAL", "LEGENDARY")) { r ->
                      FilterChip(selected = badgeRarity == r, onClick = { badgeRarity = r }, label = { Text(r, fontSize = 10.sp) })
                    }
                  }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  items(listOf("VIP", "ROYAL", "PREMIUM", "SPECIAL")) { t ->
                    FilterChip(selected = badgeTier == t, onClick = { badgeTier = t }, label = { Text(t, fontSize = 10.sp) })
                  }
                }
              }
            }

            Button(
              onClick = {
                if (assetName.isBlank()) {
                  Toast.makeText(context, "Enter an asset name", Toast.LENGTH_SHORT).show()
                  return@Button
                }
                scope.launch {
                  val price = assetPrice.toLongOrNull() ?: 0L
                  val days = assetDuration.toIntOrNull() ?: -1
                  val order = assetOrder.toIntOrNull() ?: 1
                  val res = when (selectedSubTab) {
                    0 -> repository.managerAssets.saveFrame(
                      CustomFrameEntity(
                        name = assetName.trim(),
                        description = assetDesc.trim(),
                        category = assetCategory,
                        mediaUrl = uploadedMediaUrl,
                        isAnimated = isAnimated,
                        coinPrice = if (isFree) 0L else price,
                        isFree = isFree,
                        isVipOnly = isVipOnly,
                        durationDays = days,
                        sortOrder = order
                      )
                    )
                    1 -> repository.managerAssets.saveBubble(
                      ChatBubbleEntity(
                        name = assetName.trim(),
                        description = assetDesc.trim(),
                        mediaUrl = uploadedMediaUrl,
                        isAnimated = isAnimated,
                        coinPrice = if (isFree) 0L else price,
                        isFree = isFree,
                        isVipOnly = isVipOnly,
                        durationDays = days,
                        sortOrder = order
                      )
                    )
                    2 -> repository.managerAssets.saveSoundWave(
                      SoundWaveEntity(
                        name = assetName.trim(),
                        description = assetDesc.trim(),
                        mediaUrl = uploadedMediaUrl,
                        animationPattern = wavePattern,
                        coinPrice = if (isFree) 0L else price,
                        isFree = isFree,
                        durationDays = days,
                        sortOrder = order
                      )
                    )
                    else -> repository.managerAssets.saveBadge(
                      CustomBadgeEntity(
                        name = assetName.trim(),
                        description = assetDesc.trim(),
                        imageUrl = uploadedMediaUrl,
                        iconEmoji = badgeEmoji.ifBlank { "🏅" },
                        rarity = badgeRarity,
                        badgeTierType = badgeTier,
                        coinPrice = if (isFree) 0L else price,
                        isFree = isFree,
                        durationDays = days,
                        sortOrder = order
                      )
                    )
                  }
                  Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                  assetName = ""
                  assetDesc = ""
                  uploadedMediaUrl = ""
                }
              },
              colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("studio_publish_button")
            ) {
              Text("Publish to Livo Catalog", fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }

    item {
      OutlinedTextField(
        value = assignTargetLivoId,
        onValueChange = { assignTargetLivoId = it },
        label = { Text("Assign to User Livo ID (optional, for instant grant)") },
        colors = enterpriseTextFieldColors(),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
      )
    }

    when (selectedSubTab) {
      0 -> items(frames, key = { it.frameId }) { f ->
        AssetCatalogRow(
          title = f.name,
          subtitle = "${f.category} • ${if (f.isFree) "Free" else "${f.coinPrice}c"} • Order ${f.sortOrder}",
          imageUrl = f.mediaUrl,
          fallback = "🖼️",
          isEnabled = f.isEnabled,
          onToggle = { scope.launch { repository.managerAssets.saveFrame(f.copy(isEnabled = !f.isEnabled)) } },
          onAssign = {
            val u = allUsers.firstOrNull { it.livoId.toString() == assignTargetLivoId.trim() }
            if (u == null) Toast.makeText(context, "Enter a valid user Livo ID above", Toast.LENGTH_SHORT).show()
            else scope.launch {
              val res = repository.managerAssets.assignDecorationToUser(u.id, "FRAME", f.frameId, f.name, f.durationDays)
              Toast.makeText(context, res.getOrDefault("Assigned"), Toast.LENGTH_SHORT).show()
            }
          },
          onDelete = { scope.launch { repository.managerAssets.deleteFrame(f.frameId) } }
        )
      }
      1 -> items(bubbles, key = { it.bubbleId }) { b ->
        AssetCatalogRow(
          title = b.name,
          subtitle = "${if (b.isFree) "Free" else "${b.coinPrice}c"} • Order ${b.sortOrder}",
          imageUrl = b.mediaUrl,
          fallback = "💬",
          isEnabled = b.isEnabled,
          onToggle = { scope.launch { repository.managerAssets.saveBubble(b.copy(isEnabled = !b.isEnabled)) } },
          onAssign = {
            val u = allUsers.firstOrNull { it.livoId.toString() == assignTargetLivoId.trim() }
            if (u == null) Toast.makeText(context, "Enter a valid user Livo ID above", Toast.LENGTH_SHORT).show()
            else scope.launch {
              val res = repository.managerAssets.assignDecorationToUser(u.id, "BUBBLE", b.bubbleId, b.name, b.durationDays)
              Toast.makeText(context, res.getOrDefault("Assigned"), Toast.LENGTH_SHORT).show()
            }
          },
          onDelete = { scope.launch { repository.managerAssets.deleteBubble(b.bubbleId) } }
        )
      }
      2 -> items(waves, key = { it.waveId }) { w ->
        AssetCatalogRow(
          title = w.name,
          subtitle = "${w.animationPattern} • ${if (w.isFree) "Free" else "${w.coinPrice}c"}",
          imageUrl = w.mediaUrl,
          fallback = "〰️",
          isEnabled = w.isEnabled,
          onToggle = { scope.launch { repository.managerAssets.saveSoundWave(w.copy(isEnabled = !w.isEnabled)) } },
          onAssign = {
            val u = allUsers.firstOrNull { it.livoId.toString() == assignTargetLivoId.trim() }
            if (u == null) Toast.makeText(context, "Enter a valid user Livo ID above", Toast.LENGTH_SHORT).show()
            else scope.launch {
              val res = repository.managerAssets.assignDecorationToUser(u.id, "SOUND_WAVE", w.waveId, w.name, w.durationDays)
              Toast.makeText(context, res.getOrDefault("Assigned"), Toast.LENGTH_SHORT).show()
            }
          },
          onDelete = { scope.launch { repository.managerAssets.deleteSoundWave(w.waveId) } }
        )
      }
      else -> {
        items(badges, key = { it.badgeId }) { b ->
          AssetCatalogRow(
            title = "${b.iconEmoji} ${b.name}",
            subtitle = "${b.rarity} • ${b.badgeTierType} • ${if (b.isFree) "Free" else "${b.coinPrice}c"}",
            imageUrl = b.imageUrl,
            fallback = b.iconEmoji,
            isEnabled = b.isEnabled,
            onToggle = { scope.launch { repository.managerAssets.saveBadge(b.copy(isEnabled = !b.isEnabled)) } },
            onAssign = {
              val u = allUsers.firstOrNull { it.livoId.toString() == assignTargetLivoId.trim() }
              if (u == null) Toast.makeText(context, "Enter a valid user Livo ID above", Toast.LENGTH_SHORT).show()
              else scope.launch {
                val res = repository.managerAssets.assignDecorationToUser(u.id, "BADGE", b.badgeId, b.name, b.durationDays)
                Toast.makeText(context, res.getOrDefault("Assigned"), Toast.LENGTH_SHORT).show()
              }
            },
            onDelete = { scope.launch { repository.managerAssets.deleteBadge(b.badgeId) } }
          )
        }
        if (badgeAssignments.isNotEmpty()) {
          item {
            Text("Assigned User Badges (${badgeAssignments.size})", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
          }
          items(badgeAssignments, key = { "${it.userId}_${it.badgeId}" }) { assign ->
            Surface(shape = RoundedCornerShape(10.dp), color = EnterpriseColors.SurfaceCard, modifier = Modifier.fillMaxWidth()) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
              ) {
                Text("User: ${assign.userId.take(10)} • Badge: ${assign.badgeId}", color = EnterpriseColors.TextMain, fontSize = 11.5.sp)
                TextButton(onClick = { scope.launch { repository.managerAssets.removeUserBadge(assign.userId, assign.badgeId) } }) {
                  Text("Remove", color = EnterpriseColors.Crimson, fontSize = 11.sp)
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
private fun AssetCatalogRow(
  title: String,
  subtitle: String,
  imageUrl: String,
  fallback: String,
  isEnabled: Boolean,
  onToggle: () -> Unit,
  onAssign: () -> Unit,
  onDelete: () -> Unit
) {
  Card(
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
    border = BorderStroke(0.7.dp, EnterpriseColors.BorderSubtle),
    modifier = Modifier.fillMaxWidth()
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(10.dp)
    ) {
      if (imageUrl.isNotBlank()) {
        LivoMediaImage(model = imageUrl, contentDescription = title, contentScale = ContentScale.Fit, modifier = Modifier.size(40.dp).clip(CircleShape))
      } else {
        Text(fallback, fontSize = 22.sp)
      }
      Spacer(modifier = Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(title, color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Text(subtitle, color = EnterpriseColors.TextMuted, fontSize = 11.sp)
      }
      Switch(checked = isEnabled, onCheckedChange = { onToggle() })
      IconButton(onClick = onAssign, modifier = Modifier.size(44.dp)) {
        Icon(Icons.Default.PersonAdd, contentDescription = "Assign", tint = EnterpriseColors.Sky)
      }
      IconButton(onClick = onDelete, modifier = Modifier.size(44.dp)) {
        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = EnterpriseColors.Crimson)
      }
    }
  }
}
