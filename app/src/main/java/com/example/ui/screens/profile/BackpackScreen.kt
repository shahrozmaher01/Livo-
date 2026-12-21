package com.example.ui.screens.profile

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items as rowItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backpack
import androidx.compose.material.icons.filled.Visibility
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items as colItems
import com.example.data.model.ChatBubbleEntity
import com.example.data.model.RoleAssetTarget
import com.example.data.model.RoleAssetType
import com.example.data.model.UserDecorationOwnershipEntity
import com.example.data.repository.LivoRepository
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BackpackScreen(
  repository: LivoRepository,
  onBackClick: () -> Unit
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val themeState = LocalLivoThemeState.current
  val currentUser by repository.currentUser.collectAsState()
  val userId = currentUser?.id.orEmpty()

  val vipInventory by repository.vip.observeVipInventory(userId).collectAsState(initial = emptyList())
  val storeCatalog by repository.managerAssets.observeUnifiedStoreCatalog().collectAsState(initial = emptyList())
  val userDecorations by repository.managerAssets.observeUserDecorations(userId).collectAsState(initial = emptyList())
  val userBadges by repository.managerAssets.observeUserBadges(userId).collectAsState(initial = emptyList())
  val roleInventory by repository.roleAssets.observeInventoryForUser(userId).collectAsState(initial = emptyList())
  val allBubbles by repository.managerAssets.observeAllBubbles().collectAsState(initial = emptyList())

  // Automatically remove expired bubbles from active use without deleting ownership records
  LaunchedEffect(userId, userDecorations.size, roleInventory.size) {
    if (userId.isNotBlank()) {
      repository.managerAssets.cleanupExpiredEquippedBubbles(userId)
    }
  }

  var selectedTab by remember { mutableStateOf(0) }
  var previewItem by remember { mutableStateOf<BackpackDisplayItem?>(null) }

  val now = System.currentTimeMillis()
  val catalogMap = remember(storeCatalog) {
    storeCatalog.associateBy { "${it.category.assetType}:${it.id}" }
  }
  val bubblesById = remember(allBubbles) {
    allBubbles.associateBy { it.bubbleId }
  }

  val ownedValid = remember(userDecorations, now) {
    userDecorations.filter { it.expiresAt <= 0L || it.expiresAt > now }
  }

  // Complete My Bubbles list (owned/received/gifted/role-assigned, including expired status so users see expiry clearly)
  val myBubbleItems = remember(userDecorations, roleInventory, bubblesById, catalogMap, currentUser?.chatBubbleId, now) {
    val fromDecor = userDecorations
      .filter { it.assetType == "BUBBLE" }
      .map { own ->
        val entity = bubblesById[own.assetId]
        val cat = catalogMap["BUBBLE:${own.assetId}"]
        val expired = own.expiresAt in 1..now
        val active = !expired && (currentUser?.chatBubbleId == own.assetId || own.isEquipped)
        MyBubbleDisplayItem(
          assetId = own.assetId,
          inventoryId = null,
          isRoleAsset = false,
          name = entity?.name?.ifBlank { own.assetName } ?: own.assetName.ifBlank { cat?.name ?: own.assetId },
          description = entity?.description?.ifBlank { cat?.description.orEmpty() } ?: cat?.description ?: "Chat Bubble",
          mediaUrl = entity?.mediaUrl?.ifBlank { cat?.mediaUrl.orEmpty() } ?: cat?.mediaUrl.orEmpty(),
          bubbleEntity = entity,
          isEquipped = active,
          isExpired = expired,
          expiresAt = own.expiresAt
        )
      }
    val seenIds = fromDecor.map { it.assetId }.toSet()
    val fromRole = roleInventory
      .filter { it.assetType == RoleAssetType.CHAT_BUBBLE && it.assetId !in seenIds }
      .map { r ->
        val entity = bubblesById[r.assetId]
        val expired = r.status != "ACTIVE" || (r.expiresAt in 1..now)
        val active = !expired && (currentUser?.chatBubbleId == r.assetId || r.isEquipped)
        MyBubbleDisplayItem(
          assetId = r.assetId,
          inventoryId = r.inventoryId,
          isRoleAsset = true,
          name = r.assetName,
          description = "${RoleAssetTarget.fromKey(r.targetRole).displayName} Exclusive Bubble",
          mediaUrl = r.imageUrl,
          bubbleEntity = entity,
          isEquipped = active,
          isExpired = expired,
          expiresAt = r.expiresAt
        )
      }
    (fromDecor + fromRole).sortedWith(compareByDescending<MyBubbleDisplayItem> { it.isEquipped }.thenBy { it.isExpired })
  }

  var previewBubbleItem by remember { mutableStateOf<MyBubbleDisplayItem?>(null) }

  val tabs = remember {
    listOf(
      "ENTRY_EFFECT" to "Entry Effects",
      "FRAME" to "Frames",
      "BUBBLE" to "My Bubbles",
      "PROFILE_CARD" to "Profile Cards",
      "FLOATING_SCREEN" to "Floating Screens",
      "SOUND_WAVE" to "Sound Waves",
      "BADGE" to "Badges"
    )
  }

  val currentTabType = tabs.getOrElse(selectedTab) { tabs.first() }.first
  val tabItems = remember(ownedValid, userBadges, catalogMap, currentTabType, currentUser) {
    val fromDecorations = ownedValid.filter { it.assetType == currentTabType }.map { own ->
      val cat = catalogMap["${own.assetType}:${own.assetId}"]
      val isActive = when (own.assetType) {
        "ENTRY_EFFECT" -> currentUser?.equippedEntryEffectId == own.assetId || own.isEquipped
        "FRAME", "AVATAR_DECORATION" -> currentUser?.equippedFrameId == own.assetId || own.isEquipped
        "BUBBLE" -> currentUser?.chatBubbleId == own.assetId || own.isEquipped
        "PROFILE_CARD" -> currentUser?.equippedProfileCardId == own.assetId || own.isEquipped
        "FLOATING_SCREEN" -> currentUser?.equippedFloatingScreenId == own.assetId || own.isEquipped
        else -> own.isEquipped
      }
      BackpackDisplayItem(
        assetType = own.assetType,
        assetId = own.assetId,
        name = own.assetName.ifBlank { cat?.name ?: own.assetId },
        description = cat?.description ?: own.assetType.replace('_', ' '),
        mediaUrl = cat?.mediaUrl.orEmpty(),
        previewEmoji = cat?.previewEmoji ?: when (own.assetType) {
          "ENTRY_EFFECT" -> "✨"
          "FRAME" -> "🖼️"
          "AVATAR_DECORATION" -> "💫"
          "BUBBLE" -> "💬"
          "PROFILE_CARD" -> "🪪"
          "FLOATING_SCREEN" -> "🌌"
          "SOUND_WAVE" -> "〰️"
          else -> "🏅"
        },
        primaryColorHex = cat?.primaryColorHex ?: 0xFF8B5CF6L,
        isEquipped = isActive,
        expiresAt = own.expiresAt
      )
    }
    if (currentTabType == "BADGE") {
      val existingIds = fromDecorations.map { it.assetId }.toSet()
      val badgeExtras = userBadges
        .filter { it.badgeId !in existingIds && (it.expiresAt <= 0L || it.expiresAt > now) }
        .map { assign ->
          val cat = catalogMap["BADGE:${assign.badgeId}"]
          BackpackDisplayItem(
            assetType = "BADGE",
            assetId = assign.badgeId,
            name = cat?.name ?: assign.badgeId,
            description = cat?.description ?: "Assigned Badge",
            mediaUrl = cat?.mediaUrl.orEmpty(),
            previewEmoji = cat?.previewEmoji ?: "🏅",
            primaryColorHex = cat?.primaryColorHex ?: 0xFFF59E0BL,
            isEquipped = assign.isEquipped,
            expiresAt = assign.expiresAt
          )
        }
      fromDecorations + badgeExtras
    } else {
      fromDecorations
    }
  }

  Scaffold(
    topBar = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
      ) {
        LivoTopBar(
          title = "My Backpack",
          onBackClick = onBackClick,
          actions = {
            LivoBrandLogo(size = 30.dp, showGlow = false)
            Spacer(modifier = Modifier.width(12.dp))
          }
        )
      }
    },
    containerColor = themeState.screenContainerColor
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(14.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = themeState.elevatedCardColor),
        border = BorderStroke(0.8.dp, themeState.borderColor),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp)
        ) {
          UserAvatar(
            photoUrl = currentUser?.avatarUrl,
            frameUrl = currentUser?.activeFrameUrl,
            equippedFrameId = currentUser?.equippedFrameId?.takeIf { it != "frame_none" },
            size = 66.dp
          )
          Spacer(modifier = Modifier.width(14.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = currentUser?.nickname ?: "My Decorations",
              color = MaterialTheme.colorScheme.onSurface,
              fontWeight = FontWeight.Bold,
              fontSize = 15.sp
            )
            Text(
              text = "Owned items: ${ownedValid.size} • Entry Effect: ${
                ownedValid.firstOrNull { it.assetId == currentUser?.equippedEntryEffectId }?.assetName ?: "None"
              }",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontSize = 11.5.sp
            )
          }
        }
      }

      val activeVipInventory = remember(vipInventory, now) {
        vipInventory.filter { it.expiresAt > now }
      }
      if (activeVipInventory.isNotEmpty()) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = "VIP Unlocked Items",
          color = LivoGold,
          fontWeight = FontWeight.Bold,
          fontSize = 13.sp,
          modifier = Modifier.align(Alignment.Start)
        )
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          rowItems(activeVipInventory, key = { it.itemId }) { vipItem ->
            val daysLeft = ((vipItem.expiresAt - now) / 86_400_000L).coerceAtLeast(0L)
            val isActive = vipItem.isEquipped
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(
                containerColor = if (isActive) LivoViolet.copy(alpha = 0.22f) else themeState.cardColor
              ),
              border = if (isActive) BorderStroke(1.2.dp, LivoGold) else BorderStroke(0.6.dp, themeState.borderColor),
              modifier = Modifier
                .width(136.dp)
                .defaultMinSize(minHeight = 48.dp)
                .clickable {
                  coroutineScope.launch {
                    val res = if (isActive) {
                      repository.vip.unequipVipInventoryItem(vipItem.itemId)
                    } else {
                      repository.vip.equipVipInventoryItem(vipItem.itemId)
                    }
                    res.onSuccess {
                      val verb = if (isActive) "Removed" else "Equipped"
                      Toast.makeText(context, "$verb ${vipItem.itemName}", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                      Toast.makeText(context, err.message ?: "Failed", Toast.LENGTH_SHORT).show()
                    }
                  }
                }
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(10.dp)) {
                Text(vipItem.previewEmoji, fontSize = 22.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text(vipItem.itemName, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                Text(
                  text = if (isActive) "Equipped • Remove" else "${daysLeft}d left • Equip",
                  color = if (isActive) LivoGold else SpeakingGreen,
                  fontSize = 9.sp,
                  fontWeight = FontWeight.SemiBold
                )
              }
            }
          }
        }
      }

      val activeRoleInv = remember(roleInventory, now) {
        roleInventory.filter { it.status == "ACTIVE" && (it.expiresAt <= 0L || it.expiresAt > now) }
      }
      if (activeRoleInv.isNotEmpty()) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = "Role & Store Exclusive Assets",
          color = Color(0xFFA855F7),
          fontWeight = FontWeight.Bold,
          fontSize = 13.sp,
          modifier = Modifier.align(Alignment.Start)
        )
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          rowItems(activeRoleInv, key = { it.inventoryId }) { rItem ->
            val isActive = rItem.isEquipped
            val roleLabel = RoleAssetTarget.fromKey(rItem.targetRole).displayName
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(
                containerColor = if (isActive) Color(0xFF4C1D95).copy(alpha = 0.45f) else themeState.cardColor
              ),
              border = if (isActive) BorderStroke(1.2.dp, LivoGold) else BorderStroke(0.6.dp, Color(0xFFA855F7).copy(alpha = 0.5f)),
              modifier = Modifier
                .width(144.dp)
                .defaultMinSize(minHeight = 48.dp)
                .clickable {
                  coroutineScope.launch {
                    val res = repository.roleAssets.toggleEquipRoleAsset(rItem.inventoryId, !isActive)
                    res.onSuccess { msg ->
                      Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                      Toast.makeText(context, err.message ?: "Blocked", Toast.LENGTH_LONG).show()
                    }
                  }
                }
                .testTag("backpack_role_item_${rItem.assetId}")
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(10.dp)) {
                if (rItem.imageUrl.isNotBlank()) {
                  LivoMediaImage(
                    model = rItem.imageUrl,
                    contentDescription = rItem.assetName,
                    modifier = Modifier.size(36.dp).clip(RoundedCornerShape(8.dp))
                  )
                } else {
                  Text("👑", fontSize = 20.sp)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(rItem.assetName, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                Text(roleLabel, color = Color(0xFFC084FC), fontSize = 9.sp, maxLines = 1)
                Text(
                  text = if (isActive) "Equipped • Remove" else "Tap to Equip",
                  color = if (isActive) LivoGold else SpeakingGreen,
                  fontSize = 9.sp,
                  fontWeight = FontWeight.SemiBold
                )
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      ScrollableTabRow(
        selectedTabIndex = selectedTab,
        containerColor = themeState.cardColor,
        contentColor = LivoCyan,
        edgePadding = 8.dp
      ) {
        tabs.forEachIndexed { idx, (typeKey, label) ->
          Tab(
            selected = selectedTab == idx,
            onClick = { selectedTab = idx },
            text = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
            modifier = Modifier.testTag("backpack_tab_$typeKey")
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      if (currentTabType == "BUBBLE") {
        if (myBubbleItems.isEmpty()) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f)
          ) {
            EmptyStateView(
              icon = Icons.Default.Backpack,
              title = "No Bubbles in My Bubbles",
              description = "Purchased, gifted, or role-assigned chat bubbles appear here."
            )
          }
        } else {
          LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f)
              .testTag("backpack_my_bubbles_list")
          ) {
            colItems(myBubbleItems, key = { it.assetId }) { bItem ->
              MyBubbleBackpackCard(
                item = bItem,
                onPreview = { previewBubbleItem = bItem },
                onUse = {
                  coroutineScope.launch {
                    val res = if (bItem.isRoleAsset && bItem.inventoryId != null) {
                      repository.roleAssets.toggleEquipRoleAsset(bItem.inventoryId, true)
                    } else {
                      repository.managerAssets.toggleEquipBackpackItem(
                        assetType = "BUBBLE",
                        assetId = bItem.assetId,
                        assetName = bItem.name,
                        equip = true
                      )
                    }
                    Toast.makeText(context, res.fold({ it }, { it.message ?: "Cannot equip bubble" }), Toast.LENGTH_SHORT).show()
                  }
                },
                onRemove = {
                  coroutineScope.launch {
                    val res = if (bItem.isRoleAsset && bItem.inventoryId != null) {
                      repository.roleAssets.toggleEquipRoleAsset(bItem.inventoryId, false)
                    } else {
                      repository.managerAssets.toggleEquipBackpackItem(
                        assetType = "BUBBLE",
                        assetId = bItem.assetId,
                        assetName = bItem.name,
                        equip = false
                      )
                    }
                    Toast.makeText(context, res.fold({ it }, { it.message ?: "Cannot remove bubble" }), Toast.LENGTH_SHORT).show()
                  }
                }
              )
            }
          }
        }
      } else if (tabItems.isEmpty()) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
        ) {
          EmptyStateView(
            icon = Icons.Default.Backpack,
            title = "No Owned ${tabs[selectedTab].second}",
            description = "Items you purchase or unlock from the Livo Store appear here."
          )
        }
      } else {
        LazyVerticalGrid(
          columns = GridCells.Fixed(2),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f)
        ) {
          items(tabItems, key = { "${it.assetType}:${it.assetId}" }) { item ->
            OwnedBackpackItemCard(
              item = item,
              onPreview = { previewItem = item },
              onToggleEquip = {
                coroutineScope.launch {
                  val res = repository.managerAssets.toggleEquipBackpackItem(
                    assetType = item.assetType,
                    assetId = item.assetId,
                    assetName = item.name,
                    equip = !item.isEquipped
                  )
                  Toast.makeText(
                    context,
                    res.fold({ it }, { it.message ?: "Action failed" }),
                    Toast.LENGTH_SHORT
                  ).show()
                }
              }
            )
          }
        }
      }
    }
  }

  // Item Preview Modal
  if (previewItem != null) {
    val item = previewItem!!
    AlertDialog(
      onDismissRequest = { previewItem = null },
      containerColor = themeState.elevatedCardColor,
      title = {
        Text(item.name, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
      },
      text = {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(108.dp)
              .clip(RoundedCornerShape(20.dp))
              .background(
                Brush.linearGradient(
                  listOf(Color(item.primaryColorHex).copy(alpha = 0.35f), LivoViolet.copy(alpha = 0.35f))
                )
              )
          ) {
            if (item.mediaUrl.isNotBlank()) {
              LivoMediaImage(
                model = item.mediaUrl,
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp))
              )
            } else {
              Text(item.previewEmoji, fontSize = 44.sp)
            }
          }
          Text(
            text = item.description,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
          )
          val expiryLabel = if (item.expiresAt <= 0L) "Permanent Ownership" else {
            val days = ((item.expiresAt - now) / 86_400_000L).coerceAtLeast(0L)
            "${days}d remaining"
          }
          Text(
            text = expiryLabel,
            color = LivoGold,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            coroutineScope.launch {
              val res = repository.managerAssets.toggleEquipBackpackItem(
                assetType = item.assetType,
                assetId = item.assetId,
                assetName = item.name,
                equip = !item.isEquipped
              )
              Toast.makeText(context, res.fold({ it }, { it.message ?: "Failed" }), Toast.LENGTH_SHORT).show()
              previewItem = null
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = if (item.isEquipped) LivoRose else SpeakingGreen),
          modifier = Modifier.defaultMinSize(minHeight = 48.dp)
        ) {
          Text(if (item.isEquipped) "Remove" else "Equip", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { previewItem = null }) {
          Text("Close", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    )
  }
  // My Bubbles Live Preview Dialog
  previewBubbleItem?.let { bItem ->
    AlertDialog(
      onDismissRequest = { previewBubbleItem = null },
      containerColor = themeState.elevatedCardColor,
      title = {
        Text(bItem.name, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
      },
      text = {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          if (bItem.bubbleEntity != null) {
            NinePatchChatBubble(bubble = bItem.bubbleEntity) { txtCol ->
              Text("Hello Livo! Sample chat message.", color = txtCol, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
          } else if (bItem.mediaUrl.isNotBlank()) {
            LivoMediaImage(
              model = bItem.mediaUrl,
              contentDescription = bItem.name,
              contentScale = ContentScale.Fit,
              modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .clip(RoundedCornerShape(14.dp))
            )
          } else {
            Text("💬 ${bItem.name}", color = LivoCyan, fontSize = 15.sp, fontWeight = FontWeight.Bold)
          }
          Text(
            text = formatBubbleExpiry(bItem.expiresAt, bItem.isExpired),
            color = if (bItem.isExpired) LivoRose else LivoGold,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
          )
          Text(
            text = when {
              bItem.isExpired -> "Status: Expired (cannot be equipped)"
              bItem.isEquipped -> "Status: Equipped in chat"
              else -> "Status: Not Equipped"
            },
            color = if (bItem.isEquipped) SpeakingGreen else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            coroutineScope.launch {
              val equipNext = !bItem.isEquipped
              val res = if (bItem.isRoleAsset && bItem.inventoryId != null) {
                repository.roleAssets.toggleEquipRoleAsset(bItem.inventoryId, equipNext)
              } else {
                repository.managerAssets.toggleEquipBackpackItem(
                  assetType = "BUBBLE",
                  assetId = bItem.assetId,
                  assetName = bItem.name,
                  equip = equipNext
                )
              }
              Toast.makeText(context, res.fold({ it }, { it.message ?: "Action failed" }), Toast.LENGTH_SHORT).show()
              previewBubbleItem = null
            }
          },
          enabled = !bItem.isExpired || bItem.isEquipped,
          colors = ButtonDefaults.buttonColors(containerColor = if (bItem.isEquipped) LivoRose else SpeakingGreen),
          modifier = Modifier.defaultMinSize(minHeight = 48.dp)
        ) {
          Text(if (bItem.isEquipped) "Remove" else "Use", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { previewBubbleItem = null }) {
          Text("Close", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    )
  }
}

private data class MyBubbleDisplayItem(
  val assetId: String,
  val inventoryId: String?,
  val isRoleAsset: Boolean,
  val name: String,
  val description: String,
  val mediaUrl: String,
  val bubbleEntity: ChatBubbleEntity?,
  val isEquipped: Boolean,
  val isExpired: Boolean,
  val expiresAt: Long
)

private fun formatBubbleExpiry(expiresAt: Long, isExpired: Boolean): String {
  if (expiresAt <= 0L) return "Expiry: Permanent"
  val formatted = SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(expiresAt))
  return if (isExpired) "Expired ($formatted)" else "Expires: $formatted"
}

@Composable
private fun MyBubbleBackpackCard(
  item: MyBubbleDisplayItem,
  onPreview: () -> Unit,
  onUse: () -> Unit,
  onRemove: () -> Unit
) {
  val themeState = LocalLivoThemeState.current
  val statusColor = when {
    item.isExpired -> LivoRose
    item.isEquipped -> SpeakingGreen
    else -> MaterialTheme.colorScheme.onSurfaceVariant
  }
  val statusLabel = when {
    item.isExpired -> "Expired"
    item.isEquipped -> "Equipped"
    else -> "Not Equipped"
  }
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(
      containerColor = if (item.isEquipped) SpeakingGreen.copy(alpha = 0.12f) else themeState.cardColor
    ),
    border = BorderStroke(
      width = if (item.isEquipped) 1.4.dp else 0.8.dp,
      color = if (item.isEquipped) SpeakingGreen else if (item.isExpired) LivoRose.copy(alpha = 0.45f) else themeState.borderColor
    ),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("backpack_bubble_card_${item.assetId}")
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(12.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
          Text(item.name, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
          Text(formatBubbleExpiry(item.expiresAt, item.isExpired), color = if (item.isExpired) LivoRose else LivoGold, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = statusColor.copy(alpha = 0.18f),
          border = BorderStroke(0.6.dp, statusColor.copy(alpha = 0.6f))
        ) {
          Text(statusLabel, color = statusColor, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
        }
      }

      // Live Bubble Image / Animation Preview
      Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(10.dp))
          .background(themeState.screenContainerColor.copy(alpha = 0.65f))
          .padding(horizontal = 10.dp, vertical = 8.dp)
      ) {
        if (item.bubbleEntity != null) {
          NinePatchChatBubble(bubble = item.bubbleEntity) { txtCol ->
            Text("Hello Livo!", color = txtCol, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
          }
        } else if (item.mediaUrl.isNotBlank()) {
          LivoMediaImage(
            model = item.mediaUrl,
            contentDescription = item.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier.height(48.dp).fillMaxWidth()
          )
        } else {
          Text("💬 ${item.name}", color = LivoCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
      }

      // Preview, Use & Remove Buttons
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
          onClick = onPreview,
          modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("bubble_preview_${item.assetId}")
        ) {
          Text("Preview", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        }
        Button(
          onClick = onUse,
          enabled = !item.isExpired && !item.isEquipped,
          colors = ButtonDefaults.buttonColors(containerColor = SpeakingGreen),
          modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("bubble_use_${item.assetId}")
        ) {
          Text("Use", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        }
        OutlinedButton(
          onClick = onRemove,
          enabled = item.isEquipped,
          modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("bubble_remove_${item.assetId}")
        ) {
          Text("Remove", color = if (item.isEquipped) LivoRose else MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

private data class BackpackDisplayItem(
  val assetType: String,
  val assetId: String,
  val name: String,
  val description: String,
  val mediaUrl: String,
  val previewEmoji: String,
  val primaryColorHex: Long,
  val isEquipped: Boolean,
  val expiresAt: Long
)

@Composable
private fun OwnedBackpackItemCard(
  item: BackpackDisplayItem,
  onPreview: () -> Unit,
  onToggleEquip: () -> Unit
) {
  val themeState = LocalLivoThemeState.current
  val accentColor = Color(item.primaryColorHex)
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(
      containerColor = if (item.isEquipped) accentColor.copy(alpha = 0.18f) else themeState.cardColor
    ),
    border = BorderStroke(if (item.isEquipped) 1.5.dp else 0.8.dp, if (item.isEquipped) accentColor else themeState.borderColor),
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onPreview)
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(12.dp)) {
      Box(modifier = Modifier.fillMaxWidth()) {
        if (item.mediaUrl.isNotBlank()) {
          LivoMediaImage(
            model = item.mediaUrl,
            contentDescription = item.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(56.dp).align(Alignment.Center).clip(CircleShape)
          )
        } else {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(56.dp)
              .align(Alignment.Center)
              .clip(CircleShape)
              .background(accentColor.copy(alpha = 0.22f))
          ) {
            Text(item.previewEmoji, fontSize = 26.sp)
          }
        }
        IconButton(
          onClick = onPreview,
          modifier = Modifier.align(Alignment.TopEnd)
        ) {
          Icon(
            imageVector = Icons.Default.Visibility,
            contentDescription = "Preview",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
          )
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = item.name,
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      Text(
        text = item.description,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 10.sp,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      Spacer(modifier = Modifier.height(8.dp))
      Button(
        onClick = onToggleEquip,
        colors = ButtonDefaults.buttonColors(
          containerColor = if (item.isEquipped) LivoRose else LivoViolet
        ),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        modifier = Modifier
          .fillMaxWidth()
          .defaultMinSize(minHeight = 48.dp)
      ) {
        Text(
          text = if (item.isEquipped) "Remove" else "Equip",
          color = Color.White,
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold
        )
      }
    }
  }
}
