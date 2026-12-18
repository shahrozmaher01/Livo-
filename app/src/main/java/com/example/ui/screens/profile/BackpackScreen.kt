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
import com.example.data.model.UserDecorationOwnershipEntity
import com.example.data.repository.LivoRepository
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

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

  var selectedTab by remember { mutableStateOf(0) }
  var previewItem by remember { mutableStateOf<BackpackDisplayItem?>(null) }

  val now = System.currentTimeMillis()
  val catalogMap = remember(storeCatalog) {
    storeCatalog.associateBy { "${it.category.assetType}:${it.id}" }
  }

  val ownedValid = remember(userDecorations, now) {
    userDecorations.filter { it.expiresAt <= 0L || it.expiresAt > now }
  }

  val tabs = remember {
    listOf(
      "ENTRY_EFFECT" to "Entry Effects",
      "FRAME" to "Frames",
      "AVATAR_DECORATION" to "Avatar Decor",
      "BUBBLE" to "Bubbles",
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
      val badgeExtras = userBadges.filter { it.badgeId !in existingIds }.map { assign ->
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

      if (vipInventory.isNotEmpty()) {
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
          rowItems(vipInventory, key = { it.itemId }) { vipItem ->
            val expired = vipItem.expiresAt <= now
            val daysLeft = ((vipItem.expiresAt - now) / 86_400_000L).coerceAtLeast(0L)
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(
                containerColor = if (vipItem.isEquipped && !expired) LivoViolet.copy(alpha = 0.22f) else themeState.cardColor
              ),
              border = if (vipItem.isEquipped && !expired) BorderStroke(1.2.dp, LivoGold) else BorderStroke(0.6.dp, themeState.borderColor),
              modifier = Modifier
                .width(130.dp)
                .clickable(enabled = !expired) {
                  coroutineScope.launch {
                    val res = repository.vip.equipVipInventoryItem(vipItem.itemId)
                    res.onSuccess {
                      Toast.makeText(context, "Equipped ${vipItem.itemName}", Toast.LENGTH_SHORT).show()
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
                  text = if (expired) "Expired" else "${daysLeft}d left",
                  color = if (expired) LivoRose else SpeakingGreen,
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

      if (tabItems.isEmpty()) {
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
          colors = ButtonDefaults.buttonColors(containerColor = if (item.isEquipped) LivoRose else SpeakingGreen)
        ) {
          Text(if (item.isEquipped) "Deactivate" else "Activate", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { previewItem = null }) {
          Text("Close", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    )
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
          modifier = Modifier.align(Alignment.TopEnd).size(26.dp)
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
          containerColor = if (item.isEquipped) SpeakingGreen else LivoViolet
        ),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        modifier = Modifier
          .fillMaxWidth()
          .height(34.dp)
      ) {
        Text(
          text = if (item.isEquipped) "Active" else "Inactive • Activate",
          color = Color.White,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold
        )
      }
    }
  }
}
