package com.example.ui.screens.room

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
  var selectedGiftCategory by remember { mutableStateOf(repository.giftCategories.first()) }
  val giftsInCategory = remember(selectedGiftCategory) {
    repository.giftCatalog.filter { it.category.equals(selectedGiftCategory, ignoreCase = true) }
  }
  var selectedGift by remember(selectedGiftCategory) {
    mutableStateOf(giftsInCategory.firstOrNull() ?: repository.giftCatalog.first())
  }
  var selectedLuckyGift by remember { mutableStateOf(repository.luckyGiftCatalog.first()) }
  var selectedMultiplier by remember { mutableStateOf(1) }
  var isSending by remember { mutableStateOf(false) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = DarkSurfaceElevated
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
        Text("Gifts, Backpack & Room History", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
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
      TabRow(selectedTabIndex = mainTab, containerColor = DarkSurfaceCard) {
        Tab(selected = mainTab == 0, onClick = { mainTab = 0 }, text = { Text("Gifts", fontSize = 11.sp, fontWeight = FontWeight.Bold) })
        Tab(selected = mainTab == 1, onClick = { mainTab = 1 }, text = { Text("🍀 Lucky", fontSize = 11.sp, fontWeight = FontWeight.Bold) })
        Tab(selected = mainTab == 2, onClick = { mainTab = 2 }, text = { Text("🎒 Backpack", fontSize = 11.sp, fontWeight = FontWeight.Bold) })
        Tab(selected = mainTab == 3, onClick = { mainTab = 3 }, text = { Text("History", fontSize = 11.sp, fontWeight = FontWeight.Bold) })
      }

      Spacer(modifier = Modifier.height(10.dp))

      when (mainTab) {
        0 -> {
          // 7 Categories Chip Bar
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(repository.giftCategories) { cat ->
              FilterChip(
                selected = selectedGiftCategory == cat,
                onClick = { selectedGiftCategory = cat },
                label = { Text(cat, fontSize = 11.sp) }
              )
            }
          }
          Spacer(modifier = Modifier.height(8.dp))

          LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.height(165.dp)
          ) {
            items(giftsInCategory, key = { it.id }) { gift ->
              val isSelected = selectedGift.id == gift.id
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) LivoViolet.copy(alpha = 0.35f) else DarkSurfaceCard,
                border = if (isSelected) BorderStroke(1.5.dp, LivoViolet) else null,
                modifier = Modifier.clickable { selectedGift = gift }
              ) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  modifier = Modifier.padding(8.dp)
                ) {
                  Text(gift.iconEmoji, fontSize = 26.sp)
                  Spacer(modifier = Modifier.height(3.dp))
                  Text(gift.name, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text("${String.format("%,d", gift.coinPrice)} 🪙", color = LivoGoldLight, fontSize = 9.sp)
                }
              }
            }
          }
        }
        1 -> {
          LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.height(195.dp)
          ) {
            items(repository.luckyGiftCatalog, key = { it.id }) { lucky ->
              val isSelected = selectedLuckyGift.id == lucky.id
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) SpeakingGreen.copy(alpha = 0.25f) else DarkSurfaceCard,
                border = if (isSelected) BorderStroke(1.5.dp, SpeakingGreen) else null,
                modifier = Modifier.clickable { selectedLuckyGift = lucky }
              ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(8.dp)) {
                  Text(lucky.iconEmoji, fontSize = 26.sp)
                  Text(lucky.name, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                  Text("${lucky.coinPrice} 🪙", color = LivoGoldLight, fontSize = 10.sp)
                  Text("+${lucky.receiverDiamondReward} 💎", color = SpeakingGreen, fontSize = 9.sp)
                }
              }
            }
          }
        }
        2 -> {
          // Real Room Backpack (UserInventoryEntity)
          if (inventoryItems.isEmpty()) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(190.dp)) {
              Text("No owned frames or decorations in your backpack yet.", color = TextTertiary, fontSize = 12.sp, textAlign = TextAlign.Center)
            }
          } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.height(195.dp)) {
              items(inventoryItems, key = { it.itemId }) { item ->
                Surface(shape = RoundedCornerShape(12.dp), color = DarkSurfaceCard, modifier = Modifier.fillMaxWidth()) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(10.dp)
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(item.itemName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                      Text(item.itemType.replace("_", " "), color = LivoCyanLight, fontSize = 10.sp)
                    }
                    Button(
                      onClick = {
                        scope.launch {
                          repository.equipFrame(if (item.isEquipped) "frame_none" else item.itemId)
                          Toast.makeText(context, if (item.isEquipped) "Unequipped" else "Equipped ${item.itemName}", Toast.LENGTH_SHORT).show()
                        }
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = if (item.isEquipped) DarkSurfaceBorder else LivoViolet)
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
          // Real Room Gift History + Top Gifters Ranking
          val topGifters = remember(giftHistory) {
            giftHistory.groupBy { it.senderId }
              .mapValues { (_, txs) -> txs.first().senderName to txs.sumOf { it.totalCoins } }
              .values.sortedByDescending { it.second }.take(5)
          }
          LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.height(230.dp)) {
            if (topGifters.isNotEmpty()) {
              item {
                Text("Room Top Gifters", color = LivoGoldLight, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              }
              items(topGifters) { (name, total) ->
                Surface(shape = RoundedCornerShape(10.dp), color = LivoGold.copy(alpha = 0.14f), modifier = Modifier.fillMaxWidth()) {
                  Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                  ) {
                    Text(name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text("${String.format("%,d", total)} 🪙", color = LivoGoldLight, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                  }
                }
              }
            }
            item {
              Text("Recent Room Gifts (${giftHistory.size})", color = LivoCyanLight, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            items(giftHistory, key = { it.id }) { tx ->
              Surface(shape = RoundedCornerShape(10.dp), color = DarkSurfaceCard, modifier = Modifier.fillMaxWidth()) {
                Row(
                  horizontalArrangement = Arrangement.SpaceBetween,
                  modifier = Modifier.padding(10.dp)
                ) {
                  Text("${tx.senderName} → ${tx.receiverName} (${tx.count}x ${tx.giftName})", color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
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
              color = if (selectedMultiplier == qty) LivoRose else DarkSurfaceCard,
              modifier = Modifier
                .weight(1f)
                .clickable { selectedMultiplier = qty }
            ) {
              Text(
                text = "${qty}x",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 8.dp)
              )
            }
          }
        }
        Spacer(modifier = Modifier.height(12.dp))

        val unitPrice = if (mainTab == 0) selectedGift.coinPrice else selectedLuckyGift.coinPrice
        val totalCost = unitPrice * selectedMultiplier
        val targetName = recipients.find { it.first == selectedRecipientId }?.second ?: room.ownerName

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Column {
            Text("Total Coins", color = TextSecondary, fontSize = 11.sp)
            Text(String.format("%,d 🪙", totalCost), color = LivoGold, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
          }
          Button(
            onClick = {
              isSending = true
              scope.launch {
                val res = if (mainTab == 0) {
                  repository.sendGift(selectedRecipientId, selectedGift.id, selectedMultiplier)
                } else {
                  repository.sendLuckyGift(selectedRecipientId, selectedLuckyGift.id, selectedMultiplier)
                }
                isSending = false
                res.onSuccess {
                  val name = if (mainTab == 0) selectedGift.name else selectedLuckyGift.name
                  onGiftSentSuccess("${currentUser?.nickname ?: "You"} sent ${selectedMultiplier}x $name to $targetName!")
                  onDismiss()
                }.onFailure { err ->
                  Toast.makeText(context, err.message ?: "Gift failed", Toast.LENGTH_LONG).show()
                }
              }
            },
            enabled = !isSending && walletBalance >= totalCost,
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
