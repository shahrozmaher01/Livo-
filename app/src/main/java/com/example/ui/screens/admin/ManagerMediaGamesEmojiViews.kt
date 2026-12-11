package com.example.ui.screens.admin

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import com.example.ui.screens.enterprise.*
import kotlinx.coroutines.launch

@Composable
fun ManagerOperationsStudioView(
  repository: LivoRepository,
  isOwnerOrSuperAdmin: Boolean
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val userId = currentUser?.id.orEmpty()

  val mediaList by repository.managerAssets.observeAllManagedMedia().collectAsState(initial = emptyList())
  val games by repository.managerAssets.observeAllGameModules().collectAsState(initial = emptyList())
  val emojis by repository.managerAssets.observeAllCustomEmojis().collectAsState(initial = emptyList())
  val permissions by repository.managerAssets.observeAllManagerPermissions().collectAsState(initial = emptyList())
  val uploadLogs by repository.managerAssets.observeUploadLogs().collectAsState(initial = emptyList())
  val allUsers by repository.observeAllUsers().collectAsState(initial = emptyList())

  var selectedSubTab by remember { mutableStateOf(0) } // 0=Media Center, 1=Games, 2=Emojis, 3=Manager Roles
  var mediaTitle by remember { mutableStateOf("") }
  var mediaDesc by remember { mutableStateOf("") }
  var mediaCat by remember { mutableStateOf("PROMOTIONAL") }
  var mediaOrder by remember { mutableStateOf("1") }
  var mediaUrl by remember { mutableStateOf("") }

  var gameName by remember { mutableStateOf("") }
  var gameCategory by remember { mutableStateOf("CASUAL") }
  var gameKey by remember { mutableStateOf("PUZZLE_2048") }
  var gameHtml5Url by remember { mutableStateOf("") }
  var gameReward by remember { mutableStateOf("250") }
  var gameEntryFee by remember { mutableStateOf("0") }
  var gameIconUrl by remember { mutableStateOf("") }

  var emojiName by remember { mutableStateOf("") }
  var emojiCategory by remember { mutableStateOf("LOVE") }
  var emojiUnicode by remember { mutableStateOf("✨") }
  var emojiAccess by remember { mutableStateOf("FREE") }
  var emojiPrice by remember { mutableStateOf("0") }
  var emojiUrl by remember { mutableStateOf("") }

  var roleUserLivoId by remember { mutableStateOf("") }
  var roleName by remember { mutableStateOf("DECORATION_MANAGER") }
  var permFrames by remember { mutableStateOf(true) }
  var permBubbles by remember { mutableStateOf(true) }
  var permWaves by remember { mutableStateOf(true) }
  var permBadges by remember { mutableStateOf(true) }
  var permMedia by remember { mutableStateOf(true) }
  var permGames by remember { mutableStateOf(false) }
  var permEmojis by remember { mutableStateOf(true) }

  val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) {
      scope.launch {
        val hint = if (mediaCat == "VIDEO") "VIDEO" else "IMAGE"
        val res = repository.managerAssets.uploadAssetFromUri(uri, mediaCat, mediaTitle.ifBlank { mediaCat }, hint)
        res.onSuccess { (url, _) ->
          when (selectedSubTab) {
            0 -> mediaUrl = url
            1 -> gameIconUrl = url
            2 -> emojiUrl = url
          }
          Toast.makeText(context, "Media saved to Firestore!", Toast.LENGTH_SHORT).show()
        }.onFailure { Toast.makeText(context, it.message ?: "Upload error", Toast.LENGTH_SHORT).show() }
      }
    }
  }

  val bulkEmojiPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris ->
    if (uris.isNotEmpty()) {
      scope.launch {
        val res = repository.managerAssets.bulkImportEmojis(uris, emojiCategory, emojiAccess, emojiPrice.toLongOrNull() ?: 0L)
        Toast.makeText(context, "Imported ${res.getOrDefault(0)} emojis", Toast.LENGTH_SHORT).show()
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
        title = "Media, Games, Emojis & Roles",
        subtitle = "Cloud media center, interactive games, categorized emoji packs, and granular manager RBAC.",
        badgeText = "STUDIO",
        icon = Icons.Default.PermMedia
      )
    }

    item {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val tabs = buildList {
          add(0 to "Media (${mediaList.size})")
          add(1 to "Games (${games.size})")
          add(2 to "Emojis (${emojis.size})")
          if (isOwnerOrSuperAdmin) add(3 to "Manager Roles (${permissions.size})")
        }
        items(tabs) { (idx, label) ->
          FilterChip(
            selected = selectedSubTab == idx,
            onClick = { selectedSubTab = idx },
            label = { Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
            modifier = Modifier.testTag("ops_studio_tab_$idx")
          )
        }
      }
    }

    when (selectedSubTab) {
      0 -> {
        item {
          Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
              Text("Media Upload Center", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold)
              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf("IMAGE", "PROFILE_FRAME", "ANIMATED_GIF", "VIDEO", "GAME_BANNER", "ROOM_BACKGROUND", "EVENT_POSTER", "GIFT_IMAGE", "DECORATION", "PROMOTIONAL")) { cat ->
                  FilterChip(selected = mediaCat == cat, onClick = { mediaCat = cat }, label = { Text(cat, fontSize = 10.sp) })
                }
              }
              Button(
                onClick = {
                  val mediaType = if (mediaCat == "VIDEO") ActivityResultContracts.PickVisualMedia.ImageAndVideo else ActivityResultContracts.PickVisualMedia.ImageOnly
                  mediaPicker.launch(PickVisualMediaRequest(mediaType))
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
              ) { Text("Select Media from Gallery / Video") }
              OutlinedTextField(value = mediaTitle, onValueChange = { mediaTitle = it }, label = { Text("Media Title") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
              OutlinedTextField(value = mediaDesc, onValueChange = { mediaDesc = it }, label = { Text("Description") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
              OutlinedTextField(value = mediaOrder, onValueChange = { mediaOrder = it }, label = { Text("Display Order") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
              Button(
                onClick = {
                  if (mediaUrl.isBlank() || mediaTitle.isBlank()) {
                    Toast.makeText(context, "Select media and enter title", Toast.LENGTH_SHORT).show()
                    return@Button
                  }
                  scope.launch {
                    val res = repository.managerAssets.saveManagedMedia(
                      ManagedMediaEntity(
                        title = mediaTitle.trim(),
                        description = mediaDesc.trim(),
                        category = mediaCat,
                        mediaUrl = mediaUrl,
                        displayOrder = mediaOrder.toIntOrNull() ?: 1,
                        uploadedBy = userId,
                        uploadedByName = currentUser?.nickname ?: "Manager"
                      )
                    )
                    Toast.makeText(context, res.getOrDefault("Published"), Toast.LENGTH_SHORT).show()
                    mediaTitle = ""
                    mediaDesc = ""
                    mediaUrl = ""
                  }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
              ) { Text("Publish Media", fontWeight = FontWeight.Bold) }
            }
          }
        }
        items(mediaList, key = { it.mediaId }) { item ->
          Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
              LivoMediaImage(model = item.mediaUrl, contentDescription = item.title, contentScale = ContentScale.Crop, modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)))
              Spacer(modifier = Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(item.title, color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("${item.category} • Order ${item.displayOrder}", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
              }
              Switch(checked = item.isEnabled, onCheckedChange = { scope.launch { repository.managerAssets.saveManagedMedia(item.copy(isEnabled = it)) } })
              IconButton(onClick = { scope.launch { repository.managerAssets.deleteManagedMedia(item.mediaId) } }) {
                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = EnterpriseColors.Crimson)
              }
            }
          }
        }
        if (uploadLogs.isNotEmpty()) {
          item { Text("Recent Cloud Upload Logs (${uploadLogs.size})", color = EnterpriseColors.Sky, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
        }
      }

      1 -> {
        item {
          Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
              Text("Add / Configure Room Game", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold)
              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf("CASUAL", "PUZZLE", "MULTIPLAYER", "BOARD", "ARCADE", "ROOM")) { cat ->
                  FilterChip(selected = gameCategory == cat, onClick = { gameCategory = cat }, label = { Text(cat, fontSize = 10.sp) })
                }
              }
              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf("LUDO_ARENA", "PUZZLE_2048", "MEMORY_MATCH", "REACTION_TAP", "LUCKY_DICE", "QUIZ_DUEL", "HTML5_WEB")) { k ->
                  FilterChip(selected = gameKey == k, onClick = { gameKey = k }, label = { Text(k, fontSize = 10.sp) })
                }
              }
              OutlinedTextField(value = gameName, onValueChange = { gameName = it }, label = { Text("Game Name") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
              if (gameKey == "HTML5_WEB") {
                OutlinedTextField(value = gameHtml5Url, onValueChange = { gameHtml5Url = it }, label = { Text("HTTPS Game URL (https://...)") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = gameEntryFee, onValueChange = { gameEntryFee = it }, label = { Text("Entry Coins") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
                OutlinedTextField(value = gameReward, onValueChange = { gameReward = it }, label = { Text("Reward Coins") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                  onClick = { mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text("Upload Icon", fontSize = 12.sp) }
                Button(
                  onClick = {
                    if (gameName.isBlank()) return@Button
                    scope.launch {
                      val res = repository.managerAssets.saveGameModule(
                        GameModuleEntity(
                          name = gameName.trim(),
                          category = gameCategory,
                          iconUrl = gameIconUrl,
                          gameTypeKey = gameKey,
                          html5PackageUrl = gameHtml5Url.trim(),
                          entryFeeCoins = gameEntryFee.toLongOrNull() ?: 0L,
                          rewardCoins = gameReward.toLongOrNull() ?: 200L
                        )
                      )
                      Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                      if (res.isSuccess) { gameName = ""; gameHtml5Url = ""; gameIconUrl = "" }
                    }
                  },
                  colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text("Save Game", fontWeight = FontWeight.Bold) }
              }
            }
          }
        }
        items(games, key = { it.gameId }) { g ->
          Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
              Text(g.iconEmoji, fontSize = 22.sp)
              Spacer(modifier = Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(g.name, color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("${g.category} • ${g.gameTypeKey} • Plays: ${g.totalPlays}", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
              }
              Switch(checked = g.isEnabled, onCheckedChange = { scope.launch { repository.managerAssets.saveGameModule(g.copy(isEnabled = it)) } })
              IconButton(onClick = { scope.launch { repository.managerAssets.deleteGameModule(g.gameId) } }) {
                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = EnterpriseColors.Crimson)
              }
            }
          }
        }
      }

      2 -> {
        item {
          Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
              Text("Emoji & Sticker Pack Manager", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold)
              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf("LOVE", "FUNNY", "HAPPY", "SAD", "ANGRY", "ANIMALS", "SPECIAL", "VIP", "ANIMATED")) { cat ->
                  FilterChip(selected = emojiCategory == cat, onClick = { emojiCategory = cat }, label = { Text(cat, fontSize = 10.sp) })
                }
              }
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("FREE", "VIP", "PAID").forEach { acc ->
                  FilterChip(selected = emojiAccess == acc, onClick = { emojiAccess = acc }, label = { Text(acc, fontSize = 10.sp) })
                }
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = emojiName, onValueChange = { emojiName = it }, label = { Text("Emoji Name") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
                OutlinedTextField(value = emojiUnicode, onValueChange = { emojiUnicode = it }, label = { Text("Symbol") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(0.45f))
                OutlinedTextField(value = emojiPrice, onValueChange = { emojiPrice = it }, label = { Text("Coins") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(0.55f))
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                  onClick = { mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text("Upload Icon", fontSize = 11.5.sp) }
                OutlinedButton(
                  onClick = { bulkEmojiPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text("Bulk Import", fontSize = 11.5.sp) }
              }
              Button(
                onClick = {
                  if (emojiName.isBlank()) return@Button
                  scope.launch {
                    val res = repository.managerAssets.saveCustomEmoji(
                      CustomEmojiEntity(
                        name = emojiName.trim(),
                        category = emojiCategory,
                        mediaUrl = emojiUrl,
                        fallbackUnicode = emojiUnicode.ifBlank { "✨" },
                        accessType = emojiAccess,
                        coinPrice = if (emojiAccess == "PAID") emojiPrice.toLongOrNull() ?: 50L else 0L
                      )
                    )
                    Toast.makeText(context, res.getOrDefault("Saved"), Toast.LENGTH_SHORT).show()
                    emojiName = ""; emojiUrl = ""
                  }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
              ) { Text("Save Emoji", fontWeight = FontWeight.Bold) }
            }
          }
        }
        items(emojis, key = { it.emojiId }) { e ->
          Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
              Text(e.fallbackUnicode, fontSize = 22.sp)
              Spacer(modifier = Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(e.name, color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("${e.category} • ${e.accessType} • ${e.coinPrice}c", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
              }
              Switch(checked = e.isEnabled, onCheckedChange = { scope.launch { repository.managerAssets.saveCustomEmoji(e.copy(isEnabled = it)) } })
              IconButton(onClick = { scope.launch { repository.managerAssets.deleteCustomEmoji(e.emojiId) } }) {
                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = EnterpriseColors.Crimson)
              }
            }
          }
        }
      }

      else -> {
        item {
          Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(14.dp)) {
              Text("Grant Sub-Manager Permissions", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold)
              OutlinedTextField(value = roleUserLivoId, onValueChange = { roleUserLivoId = it }, label = { Text("Target User Livo ID") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf("MANAGER", "DECORATION_MANAGER", "GAME_MANAGER", "MEDIA_MANAGER", "EMOJI_MANAGER")) { r ->
                  FilterChip(selected = roleName == r, onClick = { roleName = r }, label = { Text(r, fontSize = 10.sp) })
                }
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = permFrames, onClick = { permFrames = !permFrames }, label = { Text("Frames", fontSize = 10.sp) })
                FilterChip(selected = permBubbles, onClick = { permBubbles = !permBubbles }, label = { Text("Bubbles", fontSize = 10.sp) })
                FilterChip(selected = permWaves, onClick = { permWaves = !permWaves }, label = { Text("Waves", fontSize = 10.sp) })
                FilterChip(selected = permBadges, onClick = { permBadges = !permBadges }, label = { Text("Badges", fontSize = 10.sp) })
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = permMedia, onClick = { permMedia = !permMedia }, label = { Text("Media", fontSize = 10.sp) })
                FilterChip(selected = permGames, onClick = { permGames = !permGames }, label = { Text("Games", fontSize = 10.sp) })
                FilterChip(selected = permEmojis, onClick = { permEmojis = !permEmojis }, label = { Text("Emojis", fontSize = 10.sp) })
              }
              Button(
                onClick = {
                  val target = allUsers.firstOrNull { it.livoId.toString() == roleUserLivoId.trim() }
                  if (target == null) {
                    Toast.makeText(context, "User not found", Toast.LENGTH_SHORT).show()
                    return@Button
                  }
                  scope.launch {
                    val res = repository.managerAssets.saveManagerPermission(
                      ManagerRolePermissionEntity(
                        userId = target.id,
                        userLivoId = target.livoId,
                        userName = target.nickname,
                        managerRole = roleName,
                        canManageFrames = permFrames,
                        canManageBubbles = permBubbles,
                        canManageSoundWaves = permWaves,
                        canManageBadges = permBadges,
                        canManageMedia = permMedia,
                        canManageGames = permGames,
                        canManageEmojis = permEmojis
                      )
                    )
                    Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                    roleUserLivoId = ""
                  }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
              ) { Text("Assign Manager Role", fontWeight = FontWeight.Bold) }
            }
          }
        }
        items(permissions, key = { it.userId }) { p ->
          Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
              Column(modifier = Modifier.weight(1f)) {
                Text("${p.userName} (${p.userLivoId})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("${p.managerRole} • Active: ${p.isEnabled}", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
              }
              IconButton(onClick = { scope.launch { repository.managerAssets.deleteManagerPermission(p.userId) } }) {
                Icon(Icons.Default.Delete, contentDescription = "Revoke", tint = EnterpriseColors.Crimson)
              }
            }
          }
        }
      }
    }
  }
}
