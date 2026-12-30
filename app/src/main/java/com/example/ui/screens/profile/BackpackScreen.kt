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
import androidx.compose.material.icons.filled.DeleteOutline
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

  // Automatically unequip expired decorations (bubbles, profile cards, frames, etc.) without deleting ownership
  LaunchedEffect(userId, userDecorations.size, roleInventory.size) {
    if (userId.isNotBlank()) {
      repository.managerAssets.cleanupExpiredEquippedDecorations(userId)
    }
  }

  var selectedTab by remember { mutableStateOf(0) }
  var previewItem by remember { mutableStateOf<BackpackDisplayItem?>(null) }
  var previewRoleItem by remember { mutableStateOf<com.example.data.model.RoleAssetInventoryEntity?>(null) }
  var previewVipOverlay by remember { mutableStateOf<Pair<com.example.data.repository.VipOutfitCategory, Int>?>(null) }
  var deleteTarget by remember { mutableStateOf<PendingBackpackDelete?>(null) }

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
  val vipExtras by repository.vip.entitlements.observeExtras(userId)
    .collectAsState(initial = com.example.data.repository.UserVipExtras())
  val activeVipInventory = remember(vipInventory, now) {
    vipInventory
      .filter {
        it.expiresAt == com.example.data.repository.VipEntitlementRepository.PERMANENT_EXPIRES_AT ||
          it.expiresAt <= 0L ||
          it.expiresAt > now
      }
      .sortedWith(
        compareByDescending<com.example.data.model.VipInventoryEntity> { it.vipLevel }
          .thenBy { com.example.data.repository.VipOutfitCategory.fromInventoryCategory(it.itemCategory)?.sortOrder ?: 99 }
      )
  }

  // Complete My Bubbles list (owned/received/gifted/role-assigned, including expired status so users see expiry clearly)
  val myBubbleItems = remember(userDecorations, roleInventory, bubblesById, catalogMap, currentUser?.chatBubbleId, now) {
    val fromDecor = userDecorations
      .filter { it.assetType == "BUBBLE" }
      .map { own ->
        val entity = bubblesById[own.assetId]
        val cat = catalogMap["BUBBLE:${own.assetId}"]
        val expired = own.expiresAt in 1..now
        val active = !expired && currentUser?.chatBubbleId == own.assetId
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
        val entity = bubblesById[r.assetId] ?: ChatBubbleEntity(
          bubbleId = r.assetId,
          name = r.assetName,
          description = "${RoleAssetTarget.formatDisplayNames(r.targetRole)} Exclusive Bubble",
          mediaUrl = r.imageUrl
        )
        val expired = r.status != "ACTIVE" || (r.expiresAt in 1..now)
        val active = !expired && currentUser?.chatBubbleId == r.assetId
        MyBubbleDisplayItem(
          assetId = r.assetId,
          inventoryId = r.inventoryId,
          isRoleAsset = true,
          name = r.assetName,
          description = "${RoleAssetTarget.formatDisplayNames(r.targetRole)} Exclusive Bubble",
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
      "FRAME" to "Frames",
      "BUBBLE" to "Bubbles",
      "BADGE" to "Badges",
      "HIGHLIGHT_NAME" to "Highlight Names",
      "TAG" to "Tags",
      "PROFILE_CARD" to "Profile Cards",
      "ENTRY_EFFECT" to "Entrance Effects",
      "SOUND_WAVE" to "Voice Waves",
      "RIDE" to "Rides",
      "ANIMATED_AVATAR" to "Animated Avatars",
      "BACKGROUND" to "Exclusive Backgrounds",
      "EXCLUSIVE_GIFT" to "Exclusive Gifts",
      "VIP_ITEMS" to "VIP Items"
    )
  }

  val vipLevelsList by repository.vip.observeVipLevels().collectAsState(initial = emptyList())
  val currentTabType = tabs.getOrElse(selectedTab) { tabs.first() }.first
  val tabItems = remember(ownedValid, userBadges, catalogMap, currentTabType, currentUser) {
    val fromDecorations = ownedValid.filter { it.assetType == currentTabType }.map { own ->
      val cat = catalogMap["${own.assetType}:${own.assetId}"]
      val isActive = when (own.assetType) {
        "ENTRY_EFFECT" -> currentUser?.equippedEntryEffectId == own.assetId
        "FRAME", "AVATAR_DECORATION" -> currentUser?.equippedFrameId == own.assetId
        "BUBBLE" -> currentUser?.chatBubbleId == own.assetId
        "PROFILE_CARD" -> currentUser?.equippedProfileCardId == own.assetId
        "FLOATING_SCREEN" -> currentUser?.equippedFloatingScreenId == own.assetId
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

      if (activeVipInventory.isNotEmpty()) {
        Spacer(modifier = Modifier.height(10.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = "VIP Exclusive Outfit (${activeVipInventory.size})",
            color = LivoGold,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
          )
          Text(
            text = "Tap to equip / unequip",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 10.sp
          )
        }
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          rowItems(activeVipInventory, key = { it.itemId }) { vipItem ->
            val daysLeft = ((vipItem.expiresAt - now) / 86_400_000L).coerceAtLeast(0L)
            val outfitCat = com.example.data.repository.VipOutfitCategory.fromInventoryCategory(vipItem.itemCategory)
            val isActive = when (vipItem.itemCategory) {
              "VIP_FRAME" -> currentUser?.equippedFrameId == vipItem.itemId
              "VIP_ENTRANCE" -> currentUser?.equippedEntryEffectId == vipItem.itemId
              "VIP_CHAT_BUBBLE" -> currentUser?.chatBubbleId == vipItem.itemId
              "VIP_PROFILE_CARD" -> currentUser?.equippedProfileCardId == vipItem.itemId
              else -> if (outfitCat != null) vipExtras.equippedIdFor(outfitCat) == vipItem.itemId else vipItem.isEquipped
            }
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(
                containerColor = if (isActive) Color(0xFF3E2A0B) else Color(0xFF1D1508)
              ),
              border = if (isActive) BorderStroke(1.4.dp, Color(0xFFFFD66B)) else BorderStroke(0.8.dp, Color(0xFF8C6928)),
              modifier = Modifier
                .width(142.dp)
                .defaultMinSize(minHeight = 48.dp)
                .testTag("backpack_vip_item_${vipItem.itemId}")
                .clickable {
                  coroutineScope.launch {
                    val res = if (isActive) {
                      repository.vip.unequipVipInventoryItem(vipItem.itemId)
                    } else {
                      repository.vip.equipVipInventoryItem(vipItem.itemId)
                    }
                    res.onSuccess {
                      val verb = if (isActive) "Unequipped" else "Equipped"
                      Toast.makeText(context, "$verb ${vipItem.itemName}", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                      Toast.makeText(context, err.message ?: "Failed", Toast.LENGTH_SHORT).show()
                    }
                  }
                }
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(10.dp)
              ) {
                Surface(
                  shape = RoundedCornerShape(6.dp),
                  color = Color(0xFF5A3E12).copy(alpha = 0.7f)
                ) {
                  Text(
                    text = outfitCat?.displayName ?: vipItem.itemCategory.removePrefix("VIP_"),
                    color = Color(0xFFFFE599),
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                  )
                }
                Spacer(modifier = Modifier.height(6.dp))
                if (outfitCat != null) {
                  com.example.ui.screens.vip.VipOutfitItemArtwork(
                    category = outfitCat,
                    level = vipItem.vipLevel,
                    levelConfig = vipLevelsList.firstOrNull { it.level == vipItem.vipLevel },
                    userAvatarUrl = currentUser?.photoBase64?.ifBlank { currentUser?.avatarUrl } ?: currentUser?.avatarUrl,
                    modifier = Modifier.height(62.dp).fillMaxWidth()
                  )
                } else {
                  Text(vipItem.previewEmoji, fontSize = 22.sp)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = vipItem.itemName,
                  color = Color(0xFFFFF3CC),
                  fontWeight = FontWeight.Bold,
                  fontSize = 10.5.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = if (isActive) "Equipped • Tap Off" else "${daysLeft}d left • Equip",
                  color = if (isActive) Color(0xFFFFD66B) else SpeakingGreen,
                  fontSize = 9.sp,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1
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
            val isActive = when (rItem.assetType) {
              RoleAssetType.FRAME, RoleAssetType.DECORATION -> currentUser?.equippedFrameId == rItem.assetId
              RoleAssetType.ENTRY_EFFECT -> currentUser?.equippedEntryEffectId == rItem.assetId
              RoleAssetType.PROFILE_CARD -> currentUser?.equippedProfileCardId == rItem.assetId
              RoleAssetType.FLOATING_SCREEN -> currentUser?.equippedFloatingScreenId == rItem.assetId
              RoleAssetType.CHAT_BUBBLE -> currentUser?.chatBubbleId == rItem.assetId
              else -> rItem.isEquipped
            }
            val roleLabel = RoleAssetTarget.formatShortLabels(rItem.targetRole)
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(
                containerColor = if (isActive) Color(0xFF4C1D95).copy(alpha = 0.45f) else themeState.cardColor
              ),
              border = if (isActive) BorderStroke(1.2.dp, LivoGold) else BorderStroke(0.6.dp, Color(0xFFA855F7).copy(alpha = 0.5f)),
              modifier = Modifier
                .width(148.dp)
                .defaultMinSize(minHeight = 48.dp)
                .clickable { previewRoleItem = rItem }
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
                  text = if (isActive) "Equipped • Manage" else "Equip • Preview",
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

      val matchingVipForTab = remember(activeVipInventory, currentTabType) {
        when (currentTabType) {
          "VIP_ITEMS" -> activeVipInventory
          "FRAME" -> activeVipInventory.filter { it.itemCategory == "VIP_FRAME" }
          "BUBBLE" -> activeVipInventory.filter { it.itemCategory == "VIP_CHAT_BUBBLE" }
          "BADGE" -> activeVipInventory.filter { it.itemCategory == "VIP_BADGE" }
          "HIGHLIGHT_NAME" -> activeVipInventory.filter { it.itemCategory == "VIP_HIGHLIGHT_NAME" }
          "TAG" -> activeVipInventory.filter { it.itemCategory == "VIP_TAG" }
          "PROFILE_CARD" -> activeVipInventory.filter { it.itemCategory == "VIP_PROFILE_CARD" }
          "ENTRY_EFFECT" -> activeVipInventory.filter { it.itemCategory == "VIP_ENTRANCE" }
          "SOUND_WAVE" -> activeVipInventory.filter { it.itemCategory == "VIP_VOICE_WAVE" }
          "RIDE" -> activeVipInventory.filter { it.itemCategory == "VIP_RIDE" }
          else -> emptyList()
        }
      }

      if (currentTabType == "VIP_ITEMS") {
        if (activeVipInventory.isEmpty()) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f)
          ) {
            EmptyStateView(
              icon = Icons.Default.Backpack,
              title = "No VIP Items Yet",
              description = "Purchase or receive VIP to unlock exclusive frames, badges, cards, rides, voice waves, and more."
            )
          }
        } else {
          LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f)
              .testTag("backpack_vip_items_grid")
          ) {
            items(activeVipInventory, key = { it.itemId }) { vipItem ->
              val outfitCat = com.example.data.repository.VipOutfitCategory.fromInventoryCategory(vipItem.itemCategory)
              val isPermanent = vipItem.expiresAt == com.example.data.repository.VipEntitlementRepository.PERMANENT_EXPIRES_AT || vipItem.expiresAt <= 0L
              val isActive = when (vipItem.itemCategory) {
                "VIP_FRAME" -> currentUser?.equippedFrameId == vipItem.itemId
                "VIP_ENTRANCE" -> currentUser?.equippedEntryEffectId == vipItem.itemId
                "VIP_CHAT_BUBBLE" -> currentUser?.chatBubbleId == vipItem.itemId
                "VIP_PROFILE_CARD" -> currentUser?.equippedProfileCardId == vipItem.itemId
                else -> if (outfitCat != null) vipExtras.equippedIdFor(outfitCat) == vipItem.itemId else vipItem.isEquipped
              }
              val tierTheme = com.example.ui.screens.vip.VipTierThemes.forLevel(vipItem.vipLevel)
              val expiryLabel = if (isPermanent) {
                "Permanent"
              } else {
                val fmt = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
                "Exp: ${fmt.format(Date(vipItem.expiresAt))}"
              }
              Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = tierTheme.cardMid),
                border = BorderStroke(if (isActive) 1.5.dp else 0.9.dp, if (isActive) tierTheme.accentBright else tierTheme.accentDeep),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("backpack_vip_grid_item_${vipItem.itemId}")
              ) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  modifier = Modifier.fillMaxWidth().padding(10.dp)
                ) {
                  Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Surface(shape = RoundedCornerShape(6.dp), color = tierTheme.cardTop) {
                      Text("VIP${vipItem.vipLevel}", color = tierTheme.accentBright, fontSize = 9.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                    Surface(shape = RoundedCornerShape(6.dp), color = if (isActive) Color(0xFF14532D) else Color(0xFF1E293B)) {
                      Text(if (isActive) "Equipped" else "Owned", color = if (isActive) Color(0xFF86EFAC) else Color(0xFFCBD5E1), fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                  }
                  Spacer(modifier = Modifier.height(8.dp))
                  if (outfitCat != null) {
                    com.example.ui.screens.vip.VipOutfitItemArtwork(
                      category = outfitCat,
                      level = vipItem.vipLevel,
                      tierTheme = tierTheme,
                      levelConfig = vipLevelsList.firstOrNull { it.level == vipItem.vipLevel },
                      userAvatarUrl = currentUser?.photoBase64?.ifBlank { currentUser?.avatarUrl } ?: currentUser?.avatarUrl,
                      modifier = Modifier.height(68.dp).fillMaxWidth()
                    )
                  } else {
                    Text(vipItem.previewEmoji, fontSize = 28.sp)
                  }
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(vipItem.itemName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                  Text(outfitCat?.displayName ?: vipItem.itemCategory.removePrefix("VIP_"), color = tierTheme.accentBright, fontSize = 9.5.sp, maxLines = 1)
                  Text(expiryLabel, color = if (isPermanent) Color(0xFF86EFAC) else tierTheme.textSoft.copy(alpha = 0.8f), fontSize = 9.sp, maxLines = 1)
                  Spacer(modifier = Modifier.height(8.dp))
                  Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                      onClick = {
                        if (outfitCat != null) previewVipOverlay = outfitCat to vipItem.vipLevel
                      },
                      contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                      border = BorderStroke(0.8.dp, tierTheme.accentPrimary),
                      modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                    ) {
                      Text("Preview", color = tierTheme.accentBright, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    Button(
                      onClick = {
                        coroutineScope.launch {
                          val res = if (isActive) {
                            repository.vip.unequipVipInventoryItem(vipItem.itemId)
                          } else {
                            repository.vip.equipVipInventoryItem(vipItem.itemId)
                          }
                          res.onSuccess {
                            Toast.makeText(context, "${if (isActive) "Unequipped" else "Wearing"} ${vipItem.itemName}", Toast.LENGTH_SHORT).show()
                          }.onFailure { err ->
                            Toast.makeText(context, err.message ?: "Action failed", Toast.LENGTH_SHORT).show()
                          }
                        }
                      },
                      contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                      colors = ButtonDefaults.buttonColors(
                        containerColor = if (isActive) Color(0xFF475569) else tierTheme.accentPrimary,
                        contentColor = if (isActive) Color.White else tierTheme.buttonText
                      ),
                      modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                    ) {
                      Text(if (isActive) "Unequip" else "Wear", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                    }
                  }
                }
              }
            }
          }
        }
      } else if (currentTabType == "BUBBLE") {
        if (myBubbleItems.isEmpty() && matchingVipForTab.isEmpty()) {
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
            colItems(matchingVipForTab, key = { "vip_${it.itemId}" }) { vipBubble ->
              val isEquipped = currentUser?.chatBubbleId == vipBubble.itemId
              val tierTheme = com.example.ui.screens.vip.VipTierThemes.forLevel(vipBubble.vipLevel)
              Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = tierTheme.cardMid),
                border = BorderStroke(if (isEquipped) 1.4.dp else 0.8.dp, if (isEquipped) tierTheme.accentBright else tierTheme.accentDeep),
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                  modifier = Modifier.fillMaxWidth().padding(12.dp)
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                  ) {
                    com.example.ui.screens.vip.VipOutfitItemArtwork(
                      category = com.example.data.repository.VipOutfitCategory.CHAT_BUBBLE,
                      level = vipBubble.vipLevel,
                      tierTheme = tierTheme,
                      levelConfig = vipLevelsList.firstOrNull { it.level == vipBubble.vipLevel },
                      userAvatarUrl = currentUser?.photoBase64?.ifBlank { currentUser?.avatarUrl } ?: currentUser?.avatarUrl,
                      modifier = Modifier.width(68.dp).height(46.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                      Text(vipBubble.itemName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                      Text("VIP${vipBubble.vipLevel} • ${if (isEquipped) "Equipped" else "Owned"}", color = tierTheme.accentBright, fontSize = 10.5.sp)
                    }
                  }
                  Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                      onClick = { previewVipOverlay = com.example.data.repository.VipOutfitCategory.CHAT_BUBBLE to vipBubble.vipLevel },
                      modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) { Text("Preview", color = tierTheme.accentBright, fontSize = 11.sp) }
                    Button(
                      onClick = {
                        coroutineScope.launch {
                          if (isEquipped) repository.vip.unequipVipInventoryItem(vipBubble.itemId)
                          else repository.vip.equipVipInventoryItem(vipBubble.itemId)
                        }
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = tierTheme.accentPrimary, contentColor = tierTheme.buttonText),
                      modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) { Text(if (isEquipped) "Unequip" else "Wear", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                  }
                }
              }
            }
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
                    Toast.makeText(context, res.fold({ it }, { it.message ?: "Cannot unequip bubble" }), Toast.LENGTH_SHORT).show()
                  }
                },
                onDelete = {
                  deleteTarget = PendingBackpackDelete(
                    name = bItem.name,
                    assetType = "BUBBLE",
                    assetId = bItem.assetId,
                    inventoryId = bItem.inventoryId,
                    isRoleAsset = bItem.isRoleAsset
                  )
                }
              )
            }
          }
        }
      } else if (tabItems.isEmpty() && matchingVipForTab.isEmpty()) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
        ) {
          EmptyStateView(
            icon = Icons.Default.Backpack,
            title = "No Owned ${tabs[selectedTab].second}",
            description = "Items you purchase, receive via VIP, or unlock from the MILO Store appear here."
          )
        }
      } else {
        LazyVerticalGrid(
          columns = GridCells.Fixed(2),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f)
        ) {
          items(matchingVipForTab, key = { "tab_vip_${it.itemId}" }) { vipItem ->
            val outfitCat = com.example.data.repository.VipOutfitCategory.fromInventoryCategory(vipItem.itemCategory)
            val isPermanent = vipItem.expiresAt == com.example.data.repository.VipEntitlementRepository.PERMANENT_EXPIRES_AT || vipItem.expiresAt <= 0L
            val isActive = when (vipItem.itemCategory) {
              "VIP_FRAME" -> currentUser?.equippedFrameId == vipItem.itemId
              "VIP_ENTRANCE" -> currentUser?.equippedEntryEffectId == vipItem.itemId
              "VIP_CHAT_BUBBLE" -> currentUser?.chatBubbleId == vipItem.itemId
              "VIP_PROFILE_CARD" -> currentUser?.equippedProfileCardId == vipItem.itemId
              else -> if (outfitCat != null) vipExtras.equippedIdFor(outfitCat) == vipItem.itemId else vipItem.isEquipped
            }
            val tierTheme = com.example.ui.screens.vip.VipTierThemes.forLevel(vipItem.vipLevel)
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = tierTheme.cardMid),
              border = BorderStroke(if (isActive) 1.5.dp else 0.9.dp, if (isActive) tierTheme.accentBright else tierTheme.accentDeep),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                Text("VIP${vipItem.vipLevel} • ${if (isActive) "Equipped" else "Owned"}", color = tierTheme.accentBright, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                if (outfitCat != null) {
                  com.example.ui.screens.vip.VipOutfitItemArtwork(
                    category = outfitCat,
                    level = vipItem.vipLevel,
                    tierTheme = tierTheme,
                    levelConfig = vipLevelsList.firstOrNull { it.level == vipItem.vipLevel },
                    userAvatarUrl = currentUser?.photoBase64?.ifBlank { currentUser?.avatarUrl } ?: currentUser?.avatarUrl,
                    modifier = Modifier.height(66.dp).fillMaxWidth()
                  )
                } else {
                  Text(vipItem.previewEmoji, fontSize = 26.sp)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(vipItem.itemName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                  text = if (isPermanent) "Permanent" else "Time-Limited",
                  color = if (isPermanent) Color(0xFF86EFAC) else tierTheme.textSoft.copy(alpha = 0.8f),
                  fontSize = 9.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                  OutlinedButton(
                    onClick = { if (outfitCat != null) previewVipOverlay = outfitCat to vipItem.vipLevel },
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                  ) { Text("Preview", color = tierTheme.accentBright, fontSize = 9.5.sp, maxLines = 1) }
                  Button(
                    onClick = {
                      coroutineScope.launch {
                        if (isActive) repository.vip.unequipVipInventoryItem(vipItem.itemId)
                        else repository.vip.equipVipInventoryItem(vipItem.itemId)
                      }
                    },
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = tierTheme.accentPrimary, contentColor = tierTheme.buttonText),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                  ) { Text(if (isActive) "Unequip" else "Wear", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                }
              }
            }
          }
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
              },
              onDelete = {
                deleteTarget = PendingBackpackDelete(
                  name = item.name,
                  assetType = item.assetType,
                  assetId = item.assetId,
                  inventoryId = null,
                  isRoleAsset = false
                )
              }
            )
          }
        }
      }
    }
  }

  // Full-screen VIP item preview overlay inside Backpack (never auto-equips or deletes!)
  previewVipOverlay?.let { (cat, lvl) ->
    androidx.compose.ui.window.Dialog(
      onDismissRequest = { previewVipOverlay = null },
      properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
      com.example.ui.screens.vip.VipItemPreviewOverlay(
        initialCategory = cat,
        selectedLevel = lvl,
        levelConfig = vipLevelsList.firstOrNull { it.level == lvl },
        currentUser = currentUser,
        vipInventory = activeVipInventory,
        vipExtras = vipExtras,
        onWearItem = { item ->
          coroutineScope.launch {
            repository.vip.equipVipInventoryItem(item.itemId)
              .onSuccess { Toast.makeText(context, "Wearing ${item.itemName}", Toast.LENGTH_SHORT).show() }
              .onFailure { Toast.makeText(context, it.message ?: "Cannot wear", Toast.LENGTH_SHORT).show() }
          }
        },
        onUnequipItem = { item ->
          coroutineScope.launch {
            repository.vip.unequipVipInventoryItem(item.itemId)
              .onSuccess { Toast.makeText(context, "Unequipped ${item.itemName}", Toast.LENGTH_SHORT).show() }
              .onFailure { Toast.makeText(context, it.message ?: "Cannot unequip", Toast.LENGTH_SHORT).show() }
          }
        },
        onPurchaseClick = { previewVipOverlay = null },
        onDismiss = { previewVipOverlay = null }
      )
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
          Text(if (item.isEquipped) "Unequip" else "Equip", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          TextButton(
            onClick = {
              previewItem = null
              deleteTarget = PendingBackpackDelete(
                name = item.name,
                assetType = item.assetType,
                assetId = item.assetId,
                inventoryId = null,
                isRoleAsset = false
              )
            },
            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
          ) {
            Text("Delete", color = LivoRose, fontWeight = FontWeight.SemiBold)
          }
          TextButton(onClick = { previewItem = null }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
            Text("Close", color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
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
              Text("Hello MILO! Sample chat message.", color = txtCol, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
          Text(if (bItem.isEquipped) "Unequip" else "Equip", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          TextButton(
            onClick = {
              previewBubbleItem = null
              deleteTarget = PendingBackpackDelete(
                name = bItem.name,
                assetType = "BUBBLE",
                assetId = bItem.assetId,
                inventoryId = bItem.inventoryId,
                isRoleAsset = bItem.isRoleAsset
              )
            },
            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
          ) {
            Text("Delete", color = LivoRose, fontWeight = FontWeight.SemiBold)
          }
          TextButton(onClick = { previewBubbleItem = null }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
            Text("Close", color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    )
  }

  // Role & Store Exclusive Asset Preview / Equip / Unequip / Delete Dialog
  previewRoleItem?.let { rItem ->
    val isActive = when (rItem.assetType) {
      RoleAssetType.FRAME, RoleAssetType.DECORATION -> currentUser?.equippedFrameId == rItem.assetId
      RoleAssetType.ENTRY_EFFECT -> currentUser?.equippedEntryEffectId == rItem.assetId
      RoleAssetType.PROFILE_CARD -> currentUser?.equippedProfileCardId == rItem.assetId
      RoleAssetType.FLOATING_SCREEN -> currentUser?.equippedFloatingScreenId == rItem.assetId
      RoleAssetType.CHAT_BUBBLE -> currentUser?.chatBubbleId == rItem.assetId
      else -> rItem.isEquipped
    }
    AlertDialog(
      onDismissRequest = { previewRoleItem = null },
      containerColor = themeState.elevatedCardColor,
      title = {
        Text(rItem.assetName, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
      },
      text = {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          if (rItem.imageUrl.isNotBlank()) {
            LivoMediaImage(
              model = rItem.imageUrl,
              contentDescription = rItem.assetName,
              contentScale = ContentScale.Fit,
              modifier = Modifier.size(100.dp).clip(RoundedCornerShape(16.dp))
            )
          } else {
            Text("👑", fontSize = 42.sp)
          }
          Text(
            text = "${RoleAssetTarget.formatDisplayNames(rItem.targetRole)} • ${rItem.assetType.replace('_', ' ')}",
            color = Color(0xFFC084FC),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
          )
          Text(
            text = if (isActive) "Status: Equipped" else "Status: Equip",
            color = if (isActive) SpeakingGreen else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
          )
          Text(
            text = formatBubbleExpiry(rItem.expiresAt, rItem.expiresAt in 1..now),
            color = LivoGold,
            fontSize = 12.sp
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            coroutineScope.launch {
              val res = repository.roleAssets.toggleEquipRoleAsset(rItem.inventoryId, !isActive)
              Toast.makeText(context, res.fold({ it }, { it.message ?: "Action blocked" }), Toast.LENGTH_SHORT).show()
              previewRoleItem = null
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = if (isActive) LivoRose else SpeakingGreen),
          modifier = Modifier.defaultMinSize(minHeight = 48.dp)
        ) {
          Text(if (isActive) "Unequip" else "Equip", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          TextButton(
            onClick = {
              previewRoleItem = null
              deleteTarget = PendingBackpackDelete(
                name = rItem.assetName,
                assetType = rItem.assetType,
                assetId = rItem.assetId,
                inventoryId = rItem.inventoryId,
                isRoleAsset = true
              )
            },
            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
          ) {
            Text("Delete", color = LivoRose, fontWeight = FontWeight.SemiBold)
          }
          TextButton(onClick = { previewRoleItem = null }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
            Text("Close", color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    )
  }

  // Explicit Permanent Deletion Confirmation Dialog (distinct from Unequip!)
  deleteTarget?.let { target ->
    AlertDialog(
      onDismissRequest = { deleteTarget = null },
      containerColor = themeState.elevatedCardColor,
      title = { Text("Delete ${target.name}?", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
      text = {
        Text(
          "This permanently deletes ${target.name} from your Backpack. If you only want to stop displaying it on your profile while keeping ownership, cancel and tap Unequip instead.",
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontSize = 13.sp
        )
      },
      confirmButton = {
        Button(
          onClick = {
            coroutineScope.launch {
              val res = if (target.isRoleAsset && target.inventoryId != null) {
                repository.roleAssets.deleteRoleInventoryItem(target.inventoryId)
              } else {
                repository.managerAssets.deleteBackpackItem(target.assetType, target.assetId)
              }
              Toast.makeText(context, res.fold({ it }, { it.message ?: "Delete failed" }), Toast.LENGTH_SHORT).show()
              deleteTarget = null
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = LivoRose),
          modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("backpack_confirm_delete_button")
        ) {
          Text("Delete Permanently", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { deleteTarget = null }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
          Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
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

private data class PendingBackpackDelete(
  val name: String,
  val assetType: String,
  val assetId: String,
  val inventoryId: String?,
  val isRoleAsset: Boolean
)

@Composable
private fun MyBubbleBackpackCard(
  item: MyBubbleDisplayItem,
  onPreview: () -> Unit,
  onUse: () -> Unit,
  onRemove: () -> Unit,
  onDelete: () -> Unit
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
    else -> "Equip"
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
            Text("Hello MILO!", color = txtCol, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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

      // Preview, Equip / Unequip & Delete Buttons
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
          onClick = onPreview,
          modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("bubble_preview_${item.assetId}")
        ) {
          Text("Preview", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        }
        Button(
          onClick = if (item.isEquipped) onRemove else onUse,
          enabled = !item.isExpired || item.isEquipped,
          colors = ButtonDefaults.buttonColors(containerColor = if (item.isEquipped) LivoRose else SpeakingGreen),
          modifier = Modifier.weight(1.1f).defaultMinSize(minHeight = 48.dp).testTag(if (item.isEquipped) "bubble_remove_${item.assetId}" else "bubble_use_${item.assetId}")
        ) {
          Text(if (item.isEquipped) "Unequip" else "Equip", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        }
        IconButton(
          onClick = onDelete,
          modifier = Modifier.testTag("bubble_delete_${item.assetId}")
        ) {
          Icon(
            imageVector = Icons.Default.DeleteOutline,
            contentDescription = "Delete ${item.name}",
            tint = LivoRose.copy(alpha = 0.85f),
            modifier = Modifier.size(20.dp)
          )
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
  onToggleEquip: () -> Unit,
  onDelete: () -> Unit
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
      .testTag("backpack_item_card_${item.assetType}_${item.assetId}")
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
          modifier = Modifier.align(Alignment.TopStart)
        ) {
          Icon(
            imageVector = Icons.Default.Visibility,
            contentDescription = "Preview",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
          )
        }
        IconButton(
          onClick = onDelete,
          modifier = Modifier
            .align(Alignment.TopEnd)
            .testTag("backpack_delete_${item.assetType}_${item.assetId}")
        ) {
          Icon(
            imageVector = Icons.Default.DeleteOutline,
            contentDescription = "Delete ${item.name}",
            tint = LivoRose.copy(alpha = 0.85f),
            modifier = Modifier.size(17.dp)
          )
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
      Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (item.isEquipped) SpeakingGreen.copy(alpha = 0.2f) else themeState.elevatedCardColor
      ) {
        Text(
          text = if (item.isEquipped) "Equipped" else "Equip",
          color = if (item.isEquipped) SpeakingGreen else MaterialTheme.colorScheme.onSurfaceVariant,
          fontSize = 9.5.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
      }
      Spacer(modifier = Modifier.height(4.dp))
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
          .testTag("backpack_toggle_${item.assetType}_${item.assetId}")
      ) {
        Text(
          text = if (item.isEquipped) "Unequip" else "Equip",
          color = Color.White,
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold
        )
      }
    }
  }
}
