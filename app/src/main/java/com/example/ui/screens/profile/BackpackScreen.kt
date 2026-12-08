package com.example.ui.screens.profile

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as rowItems
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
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
  val currentUser by repository.currentUser.collectAsState()
  val userId = currentUser?.id.orEmpty()
  val vipInventory by repository.vip.observeVipInventory(userId).collectAsState(initial = emptyList())
  val customFrames by repository.managerAssets.observeEnabledFrames().collectAsState(initial = emptyList())
  val customBubbles by repository.managerAssets.observeEnabledBubbles().collectAsState(initial = emptyList())
  val customWaves by repository.managerAssets.observeEnabledSoundWaves().collectAsState(initial = emptyList())
  val customBadges by repository.managerAssets.observeEnabledBadges().collectAsState(initial = emptyList())
  val userDecorations by repository.managerAssets.observeUserDecorations(userId).collectAsState(initial = emptyList())
  val userBadges by repository.managerAssets.observeUserBadges(userId).collectAsState(initial = emptyList())

  var selectedFrameId by remember(currentUser?.equippedFrameId) { mutableStateOf(currentUser?.equippedFrameId ?: "frame_none") }
  var selectedTab by remember { mutableStateOf(0) } // 0=Frames, 1=Bubbles, 2=Sound Waves, 3=Badges
  val now = System.currentTimeMillis()
  val equippedMap = remember(userDecorations) {
    userDecorations.filter { it.isEquipped }.associate { it.assetType to it.assetId }
  }
  val ownedIds = remember(userDecorations, now) {
    userDecorations.filter { it.expiresAt <= 0L || it.expiresAt > now }.map { "${it.assetType}:${it.assetId}" }.toSet()
  }

  Scaffold(
    topBar = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
      ) {
        LivoTopBar(
          title = "Backpack & Decorations",
          onBackClick = onBackClick,
          actions = {
            LivoBrandLogo(size = 30.dp, showGlow = false)
            Spacer(modifier = Modifier.width(12.dp))
          }
        )
      }
    },
    containerColor = DarkBackground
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
        colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp)
        ) {
          AvatarWithFrame(
            avatarUrl = currentUser?.avatarUrl ?: "",
            frameId = if (selectedFrameId == "frame_none") null else selectedFrameId,
            size = 78.dp
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text("Active Decoration Preview", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          Text("Equip frames, chat bubbles, sound waves & badges for live rooms", color = TextTertiary, fontSize = 11.sp)
        }
      }

      if (vipInventory.isNotEmpty()) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = "Unlocked VIP Perks",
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
                containerColor = if (vipItem.isEquipped && !expired) LivoViolet.copy(alpha = 0.25f) else DarkSurfaceCard
              ),
              border = if (vipItem.isEquipped && !expired) BorderStroke(1.2.dp, LivoGold) else null,
              modifier = Modifier
                .width(130.dp)
                .clickable(enabled = !expired) {
                  coroutineScope.launch {
                    val res = repository.vip.equipVipInventoryItem(vipItem.itemId)
                    res.onSuccess {
                      if (vipItem.itemCategory == "VIP_FRAME") selectedFrameId = vipItem.itemId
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
                Text(vipItem.itemName, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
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

      TabRow(
        selectedTabIndex = selectedTab,
        containerColor = DarkSurfaceCard,
        contentColor = LivoCyanLight
      ) {
        Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Frames", fontSize = 11.5.sp) }, modifier = Modifier.testTag("backpack_tab_frames"))
        Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Bubbles", fontSize = 11.5.sp) }, modifier = Modifier.testTag("backpack_tab_bubbles"))
        Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Waves", fontSize = 11.5.sp) }, modifier = Modifier.testTag("backpack_tab_waves"))
        Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("Badges", fontSize = 11.5.sp) }, modifier = Modifier.testTag("backpack_tab_badges"))
      }

      Spacer(modifier = Modifier.height(10.dp))

      when (selectedTab) {
        0 -> {
          LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
          ) {
            items(customFrames, key = { it.frameId }) { frame ->
              val isEquipped = selectedFrameId == frame.frameId || equippedMap["FRAME"] == frame.frameId
              val isOwned = "FRAME:${frame.frameId}" in ownedIds || frame.isFree || frame.coinPrice <= 0L
              DecorationGridCard(
                title = frame.name,
                subtitle = frame.description.ifBlank { frame.category },
                imageUrl = frame.mediaUrl,
                fallbackEmoji = "🖼️",
                priceCoins = frame.coinPrice,
                isFree = frame.isFree,
                isOwned = isOwned,
                isEquipped = isEquipped,
                onAction = {
                  coroutineScope.launch {
                    val res = repository.managerAssets.acquireAndEquipDecoration(
                      assetType = "FRAME",
                      assetId = frame.frameId,
                      assetName = frame.name,
                      coinPrice = frame.coinPrice,
                      isFree = frame.isFree,
                      durationDays = frame.durationDays
                    )
                    res.onSuccess {
                      selectedFrameId = frame.frameId
                      Toast.makeText(context, "Equipped ${frame.name}", Toast.LENGTH_SHORT).show()
                    }.onFailure { Toast.makeText(context, it.message ?: "Failed", Toast.LENGTH_SHORT).show() }
                  }
                }
              )
            }
            items(repository.availableFrames, key = { it.id }) { frame ->
              val isEquipped = selectedFrameId == frame.id
              Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                  containerColor = if (isEquipped) LivoViolet.copy(alpha = 0.25f) else DarkSurfaceCard
                ),
                border = if (isEquipped) BorderStroke(1.5.dp, LivoViolet) else null,
                modifier = Modifier.fillMaxWidth().clickable {
                  selectedFrameId = frame.id
                  coroutineScope.launch {
                    repository.equipFrame(frame.id)
                    Toast.makeText(context, "Equipped ${frame.name}", Toast.LENGTH_SHORT).show()
                  }
                }
              ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(12.dp)) {
                  AvatarWithFrame(
                    avatarUrl = currentUser?.avatarUrl ?: "",
                    frameId = if (frame.id == "frame_none") null else frame.id,
                    size = 50.dp
                  )
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(frame.name, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                  Text(if (isEquipped) "Equipped" else "Equip", color = if (isEquipped) SpeakingGreen else TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
              }
            }
          }
        }

        1 -> {
          LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
          ) {
            items(customBubbles, key = { it.bubbleId }) { bubble ->
              val isEquipped = equippedMap["BUBBLE"] == bubble.bubbleId
              val isOwned = "BUBBLE:${bubble.bubbleId}" in ownedIds || bubble.isFree || bubble.coinPrice <= 0L
              DecorationGridCard(
                title = bubble.name,
                subtitle = bubble.description.ifBlank { "Chat Bubble" },
                imageUrl = bubble.mediaUrl,
                fallbackEmoji = "💬",
                accentColor = Color(bubble.borderColorHex),
                priceCoins = bubble.coinPrice,
                isFree = bubble.isFree,
                isOwned = isOwned,
                isEquipped = isEquipped,
                onAction = {
                  coroutineScope.launch {
                    val res = repository.managerAssets.acquireAndEquipDecoration(
                      assetType = "BUBBLE",
                      assetId = bubble.bubbleId,
                      assetName = bubble.name,
                      coinPrice = bubble.coinPrice,
                      isFree = bubble.isFree,
                      durationDays = bubble.durationDays
                    )
                    Toast.makeText(context, res.fold({ "Equipped ${bubble.name}" }, { it.message ?: "Failed" }), Toast.LENGTH_SHORT).show()
                  }
                }
              )
            }
          }
        }

        2 -> {
          LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
          ) {
            items(customWaves, key = { it.waveId }) { wave ->
              val isEquipped = equippedMap["SOUND_WAVE"] == wave.waveId
              val isOwned = "SOUND_WAVE:${wave.waveId}" in ownedIds || wave.isFree || wave.coinPrice <= 0L
              DecorationGridCard(
                title = wave.name,
                subtitle = wave.animationPattern,
                imageUrl = wave.mediaUrl,
                fallbackEmoji = "〰️",
                accentColor = Color(wave.primaryColorHex),
                priceCoins = wave.coinPrice,
                isFree = wave.isFree,
                isOwned = isOwned,
                isEquipped = isEquipped,
                onAction = {
                  coroutineScope.launch {
                    val res = repository.managerAssets.acquireAndEquipDecoration(
                      assetType = "SOUND_WAVE",
                      assetId = wave.waveId,
                      assetName = wave.name,
                      coinPrice = wave.coinPrice,
                      isFree = wave.isFree,
                      durationDays = wave.durationDays
                    )
                    Toast.makeText(context, res.fold({ "Equipped ${wave.name}" }, { it.message ?: "Failed" }), Toast.LENGTH_SHORT).show()
                  }
                }
              )
            }
          }
        }

        else -> {
          val assignedIds = userBadges.map { it.badgeId }.toSet()
          LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
          ) {
            items(customBadges, key = { it.badgeId }) { badge ->
              val isOwned = badge.badgeId in assignedIds || "BADGE:${badge.badgeId}" in ownedIds || badge.isFree || badge.coinPrice <= 0L
              val isEquipped = equippedMap["BADGE"] == badge.badgeId || userBadges.any { it.badgeId == badge.badgeId && it.isEquipped }
              DecorationGridCard(
                title = badge.name,
                subtitle = "${badge.rarity} • ${badge.badgeTierType}",
                imageUrl = badge.imageUrl,
                fallbackEmoji = badge.iconEmoji,
                accentColor = LivoGold,
                priceCoins = badge.coinPrice,
                isFree = badge.isFree,
                isOwned = isOwned,
                isEquipped = isEquipped,
                onAction = {
                  coroutineScope.launch {
                    val res = repository.managerAssets.acquireAndEquipDecoration(
                      assetType = "BADGE",
                      assetId = badge.badgeId,
                      assetName = badge.name,
                      coinPrice = badge.coinPrice,
                      isFree = badge.isFree,
                      durationDays = badge.durationDays
                    )
                    Toast.makeText(context, res.fold({ "Equipped ${badge.name}" }, { it.message ?: "Failed" }), Toast.LENGTH_SHORT).show()
                  }
                }
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DecorationGridCard(
  title: String,
  subtitle: String,
  imageUrl: String,
  fallbackEmoji: String,
  accentColor: Color = LivoViolet,
  priceCoins: Long,
  isFree: Boolean,
  isOwned: Boolean,
  isEquipped: Boolean,
  onAction: () -> Unit
) {
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(
      containerColor = if (isEquipped) accentColor.copy(alpha = 0.22f) else DarkSurfaceCard
    ),
    border = BorderStroke(if (isEquipped) 1.5.dp else 0.7.dp, if (isEquipped) accentColor else DarkSurfaceBorder),
    modifier = Modifier.fillMaxWidth().clickable(onClick = onAction)
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(12.dp)) {
      if (imageUrl.isNotBlank()) {
        AsyncImage(
          model = imageUrl,
          contentDescription = title,
          contentScale = ContentScale.Fit,
          modifier = Modifier.size(52.dp).clip(CircleShape)
        )
      } else {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier.size(52.dp).clip(CircleShape).background(accentColor.copy(alpha = 0.22f))
        ) {
          Text(fallbackEmoji, fontSize = 24.sp)
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
      Text(title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
      Text(subtitle, color = TextTertiary, fontSize = 10.sp, textAlign = TextAlign.Center, maxLines = 1)
      Spacer(modifier = Modifier.height(6.dp))
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = when {
          isEquipped -> SpeakingGreen
          isOwned || isFree || priceCoins <= 0L -> DarkSurfaceBorder
          else -> LivoGold.copy(alpha = 0.25f)
        }
      ) {
        Text(
          text = when {
            isEquipped -> "Equipped"
            isOwned || isFree || priceCoins <= 0L -> "Equip Free"
            else -> "🪙 $priceCoins"
          },
          color = if (isEquipped) Color.White else if (isOwned || isFree || priceCoins <= 0L) TextSecondary else LivoGold,
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
      }
    }
  }
}
