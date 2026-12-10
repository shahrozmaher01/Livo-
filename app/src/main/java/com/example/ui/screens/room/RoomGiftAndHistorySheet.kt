package com.example.ui.screens.room

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.components.CoinPill
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomGiftAndBackpackSheet(
  room: RoomEntity,
  seats: List<RoomSeatEntity>,
  initialRecipientId: String?,
  initialTab: Int = 0, // 0: Gifts, 1: Lucky, 2: Backpack, 3: History & Ranking
  walletBalance: Long,
  inventoryItems: List<UserInventoryEntity>,
  giftHistory: List<GiftTransactionEntity>,
  repository: LivoRepository,
  onOpenWallet: () -> Unit,
  onGiftSentSuccess: (bannerText: String) -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()

  // Potential recipients: Room Owner + seated users
  val recipients = remember(room, seats) {
    val list = mutableListOf(room.ownerId to "${room.ownerName} (Host)")
    seats.forEach { s ->
      if (s.userId != null && s.userId != room.ownerId) {
        list.add(s.userId to "${s.userName} (#${s.seatIndex + 1})")
      }
    }
    list.distinctBy { it.first }
  }

  var selectedRecipientId by remember {
    mutableStateOf(initialRecipientId ?: room.ownerId)
  }
  var mainTab by remember { mutableStateOf(initialTab) }

  val publishedGifts by repository.giftEngine.observePublishedGifts().collectAsState(initial = emptyList())
  val dynamicCategories by repository.giftEngine.observeCategories().collectAsState(initial = emptyList())
  val giftSettings by repository.giftEngine.observeGiftSettings().collectAsState(initial = GiftSystemSettingsEntity())

  val allowedGifts = remember(publishedGifts, giftSettings) {
    publishedGifts.filter { repository.giftEngine.isLocationAllowed(it, GiftLocation.ROOM, giftSettings) }
  }
  val standardGifts = remember(allowedGifts) { allowedGifts.filter { it.giftType != "LUCKY" } }
  val luckyGifts = remember(allowedGifts) { allowedGifts.filter { it.giftType == "LUCKY" } }

  val categoryNames = remember(dynamicCategories, standardGifts) {
    val enabledCats = dynamicCategories.filter { it.isEnabled && !it.name.equals("Lucky", ignoreCase = true) }.map { it.name }
    if (enabledCats.isNotEmpty()) enabledCats else standardGifts.map { it.categoryName }.distinct().ifEmpty { repository.giftCategories }
  }
  var selectedGiftCategory by remember(categoryNames) { mutableStateOf(categoryNames.firstOrNull() ?: "Popular") }
  val giftsInCategory = remember(standardGifts, selectedGiftCategory) {
    val filtered = standardGifts.filter { it.categoryName.equals(selectedGiftCategory, ignoreCase = true) }
    if (filtered.isNotEmpty()) filtered else standardGifts
  }
  var selectedGiftId by remember(giftsInCategory) { mutableStateOf(giftsInCategory.firstOrNull()?.id ?: "") }
  var selectedLuckyGiftId by remember(luckyGifts) { mutableStateOf(luckyGifts.firstOrNull()?.id ?: "") }
  val selectedGift = giftsInCategory.find { it.id == selectedGiftId } ?: giftsInCategory.firstOrNull()
  val selectedLuckyGift = luckyGifts.find { it.id == selectedLuckyGiftId } ?: luckyGifts.firstOrNull()
  var selectedMultiplier by remember { mutableStateOf(1) }
  var isSending by remember { mutableStateOf(false) }

  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface
  val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = themeState.elevatedCardColor
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 10.dp)
        .testTag("room_gift_sheet")
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Text("Gifts, Backpack & Room History", color = primaryText, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        CoinPill(balance = walletBalance, onClick = onOpenWallet)
      }

      Spacer(modifier = Modifier.height(8.dp))

      // Recipient Picker Strip
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(recipients, key = { it.first }) { (uid, label) ->
          FilterChip(
            selected = selectedRecipientId == uid,
            onClick = { selectedRecipientId = uid },
            label = { Text(label, fontSize = 11.sp, maxLines = 1) }
          )
        }
      }

      Spacer(modifier = Modifier.height(6.dp))
      TabRow(selectedTabIndex = mainTab, containerColor = themeState.cardColor) {
        Tab(selected = mainTab == 0, onClick = { mainTab = 0 }, text = { Text("Gifts", fontSize = 11.sp, fontWeight = FontWeight.Bold) })
        Tab(selected = mainTab == 1, onClick = { mainTab = 1 }, text = { Text("🍀 Lucky", fontSize = 11.sp, fontWeight = FontWeight.Bold) })
        Tab(selected = mainTab == 2, onClick = { mainTab = 2 }, text = { Text("🎒 Backpack", fontSize = 11.sp, fontWeight = FontWeight.Bold) })
        Tab(selected = mainTab == 3, onClick = { mainTab = 3 }, text = { Text("History", fontSize = 11.sp, fontWeight = FontWeight.Bold) })
      }

      Spacer(modifier = Modifier.height(10.dp))

      when (mainTab) {
        0 -> {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(categoryNames) { cat ->
              FilterChip(
                selected = selectedGiftCategory == cat,
                onClick = { selectedGiftCategory = cat },
                label = { Text(cat, fontSize = 11.sp) }
              )
            }
          }
          Spacer(modifier = Modifier.height(8.dp))

          if (giftsInCategory.isEmpty()) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(165.dp)) {
              Text("No gifts enabled for voice rooms right now.", color = secondaryText, fontSize = 12.sp)
            }
          } else {
            LazyVerticalGrid(
              columns = GridCells.Fixed(4),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.height(165.dp)
            ) {
              items(giftsInCategory, key = { it.id }) { gift ->
                val isSelected = selectedGift?.id == gift.id
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = if (isSelected) LivoViolet.copy(alpha = 0.25f) else themeState.cardColor,
                  border = if (isSelected) BorderStroke(1.5.dp, LivoViolet) else BorderStroke(0.5.dp, themeState.borderColor),
                  modifier = Modifier.clickable { selectedGiftId = gift.id }
                ) {
                  Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(8.dp)
                  ) {
                    Text(gift.iconEmoji, fontSize = 26.sp)
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(gift.name, color = primaryText, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${String.format("%,d", gift.coinPrice)} 🪙", color = LivoGold, fontSize = 9.sp)
                  }
                }
              }
            }
          }
        }
        1 -> {
          if (luckyGifts.isEmpty()) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(195.dp)) {
              Text("No lucky gifts available in rooms.", color = secondaryText, fontSize = 12.sp)
            }
          } else {
            LazyVerticalGrid(
              columns = GridCells.Fixed(3),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.height(195.dp)
            ) {
              items(luckyGifts, key = { it.id }) { lucky ->
                val isSelected = selectedLuckyGift?.id == lucky.id
                val rewardDiamonds = if (lucky.receiverDiamondReward >= 0) lucky.receiverDiamondReward else lucky.coinPrice
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = if (isSelected) SpeakingGreen.copy(alpha = 0.25f) else themeState.cardColor,
                  border = if (isSelected) BorderStroke(1.5.dp, SpeakingGreen) else BorderStroke(0.5.dp, themeState.borderColor),
                  modifier = Modifier.clickable { selectedLuckyGiftId = lucky.id }
                ) {
                  Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(8.dp)) {
                    Text(lucky.iconEmoji, fontSize = 26.sp)
                    Text(lucky.name, color = primaryText, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text("${lucky.coinPrice} 🪙", color = LivoGold, fontSize = 10.sp)
                    Text("+${rewardDiamonds} 💎", color = SpeakingGreen, fontSize = 9.sp)
                  }
                }
              }
            }
          }
        }
        2 -> {
          if (inventoryItems.isEmpty()) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(190.dp)) {
              Text("No owned frames or decorations in your backpack yet.", color = secondaryText, fontSize = 12.sp, textAlign = TextAlign.Center)
            }
          } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.height(195.dp)) {
              items(inventoryItems, key = { it.itemId }) { item ->
                Surface(shape = RoundedCornerShape(12.dp), color = themeState.cardColor, modifier = Modifier.fillMaxWidth()) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(10.dp)
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(item.itemName, color = primaryText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                      Text(item.itemType.replace("_", " "), color = LivoCyan, fontSize = 10.sp)
                    }
                    Button(
                      onClick = {
                        scope.launch {
                          repository.equipFrame(if (item.isEquipped) "frame_none" else item.itemId)
                          Toast.makeText(context, if (item.isEquipped) "Unequipped" else "Equipped ${item.itemName}", Toast.LENGTH_SHORT).show()
                        }
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = if (item.isEquipped) themeState.borderColor else LivoViolet)
                    ) {
                      Text(if (item.isEquipped) "Equipped" else "Equip", fontSize = 11.sp)
                    }
                  }
                }
              }
            }
          }
        }
        else -> {
          val topGifters = remember(giftHistory) {
            giftHistory.groupBy { it.senderId }
              .mapValues { (_, txs) -> txs.first().senderName to txs.sumOf { it.totalCoins } }
              .values.sortedByDescending { it.second }.take(5)
          }
          LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.height(230.dp)) {
            if (topGifters.isNotEmpty()) {
              item {
                Text("Room Top Gifters", color = LivoGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              }
              items(topGifters) { (name, total) ->
                Surface(shape = RoundedCornerShape(10.dp), color = LivoGold.copy(alpha = 0.14f), modifier = Modifier.fillMaxWidth()) {
                  Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                  ) {
                    Text(name, color = primaryText, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text("${String.format("%,d", total)} 🪙", color = LivoGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                  }
                }
              }
            }
            item {
              Text("Recent Room Gifts (${giftHistory.size})", color = LivoCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            items(giftHistory, key = { it.id }) { tx ->
              Surface(shape = RoundedCornerShape(10.dp), color = themeState.cardColor, modifier = Modifier.fillMaxWidth()) {
                Row(
                  horizontalArrangement = Arrangement.SpaceBetween,
                  modifier = Modifier.padding(10.dp)
                ) {
                  Text("${tx.senderName} → ${tx.receiverName} (${tx.count}x ${tx.giftName})", color = primaryText, fontSize = 11.sp, modifier = Modifier.weight(1f))
                  Text("${String.format("%,d", tx.totalCoins)} 🪙", color = LivoGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
              }
            }
          }
        }
      }

      if (mainTab == 0 || mainTab == 1) {
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
          listOf(1, 10, 66, 99, 520).forEach { qty ->
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = if (selectedMultiplier == qty) LivoRose else themeState.cardColor,
              modifier = Modifier
                .weight(1f)
                .clickable { selectedMultiplier = qty }
            ) {
              Text(
                text = "${qty}x",
                color = if (selectedMultiplier == qty) Color.White else primaryText,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 8.dp)
              )
            }
          }
        }
        Spacer(modifier = Modifier.height(12.dp))

        val activeGiftObj = if (mainTab == 0) selectedGift else selectedLuckyGift
        val unitPrice = activeGiftObj?.coinPrice ?: 0L
        val totalCost = unitPrice * selectedMultiplier
        val targetName = recipients.find { it.first == selectedRecipientId }?.second ?: room.ownerName

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Column {
            Text("Total Coins", color = secondaryText, fontSize = 11.sp)
            Text(String.format("%,d 🪙", totalCost), color = LivoGold, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
          }
          Button(
            onClick = {
              val g = activeGiftObj ?: return@Button
              isSending = true
              scope.launch {
                val res = repository.sendDynamicGift(
                  receiverId = selectedRecipientId,
                  giftId = g.id,
                  count = selectedMultiplier,
                  location = GiftLocation.ROOM
                )
                isSending = false
                res.onSuccess {
                  onGiftSentSuccess("${currentUser?.nickname ?: "You"} sent ${selectedMultiplier}x ${g.name} to $targetName!")
                  onDismiss()
                }.onFailure { err ->
                  Toast.makeText(context, err.message ?: "Gift failed", Toast.LENGTH_LONG).show()
                }
              }
            },
            enabled = !isSending && activeGiftObj != null && walletBalance >= totalCost,
            colors = ButtonDefaults.buttonColors(containerColor = LivoRose),
            modifier = Modifier
              .height(48.dp)
              .testTag("room_confirm_send_gift_button")
          ) {
            Text(if (walletBalance < totalCost) "Recharge Required" else "Send Gift 🎁", fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}

@Composable
fun RoomFullScreenGiftAnimationOverlay(
  event: RoomGiftAnimationEvent?,
  onFinished: () -> Unit
) {
  if (event == null) return

  LaunchedEffect(event.eventId) {
    delay((event.durationSec.coerceIn(2, 6) * 1000L))
    onFinished()
  }

  val infiniteTransition = rememberInfiniteTransition(label = "gift_anim_pulse")
  val pulseScale by infiniteTransition.animateFloat(
    initialValue = 0.92f,
    targetValue = 1.15f,
    animationSpec = infiniteRepeatable(
      animation = tween(550, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse
    ),
    label = "gift_emoji_scale"
  )

  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black.copy(alpha = 0.42f))
      .testTag("room_gift_fullscreen_overlay")
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier.padding(24.dp)
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(146.dp)
          .scale(pulseScale)
          .clip(CircleShape)
          .background(
            Brush.radialGradient(
              listOf(
                if (event.isLucky) SpeakingGreen.copy(alpha = 0.55f) else LivoGold.copy(alpha = 0.55f),
                LivoViolet.copy(alpha = 0.35f),
                Color.Transparent
              )
            )
          )
      ) {
        Text(event.iconEmoji, fontSize = 72.sp)
      }

      Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xEE11152C),
        border = BorderStroke(1.5.dp, if (event.isLucky) SpeakingGreen else LivoGold)
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
          Text(
            text = "${event.senderName} → ${event.receiverName}",
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 15.sp
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "Sent ${event.count}x ${event.giftName} (${String.format("%,d", event.totalCoins)} 🪙)",
            color = if (event.isLucky) SpeakingGreen else LivoGoldLight,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
          )
        }
      }
    }
  }
}
