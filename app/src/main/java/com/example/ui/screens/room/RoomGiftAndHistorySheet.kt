package com.example.ui.screens.room

import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.data.media.LivoImageProcessor
import com.example.data.model.*
import com.example.data.remote.cloud.LivoCloudMediaManager
import com.example.data.repository.LivoRepository
import com.example.ui.components.AnimatedCosmeticImage
import com.example.ui.components.CoinPill
import com.example.ui.components.LivoMediaImage
import com.example.ui.components.rememberAnimatedImageLoader
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class GiftRecipientTarget(
  val userId: String,
  val displayName: String,
  val avatarUrl: String,
  val seatBadge: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomGiftAndBackpackSheet(
  room: RoomEntity,
  seats: List<RoomSeatEntity>,
  initialRecipientId: String?,
  initialTab: Int = 0, // 0: Gifts, 1: Lucky Gift, 2: CP, 3: Customs, 4: Flags, 5: Bag, 6: History
  walletBalance: Long,
  inventoryItems: List<UserInventoryEntity>,
  giftHistory: List<GiftTransactionEntity>,
  repository: LivoRepository,
  onOpenWallet: () -> Unit,
  onGiftSentSuccess: (bannerText: String) -> Unit,
  onStartLuckyCombo: ((gift: DynamicGiftEntity, recipientIds: List<String>, recipientLabel: String, qty: Int) -> Unit)? = null,
  onSendGiftImmediate: ((gift: DynamicGiftEntity, recipientIds: List<String>, recipientLabel: String, qty: Int) -> Unit)? = null,
  preloadedGifts: List<DynamicGiftEntity> = emptyList(),
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val allUsers by repository.observeAllUsers().collectAsState(initial = emptyList())
  val usersById = remember(allUsers) { allUsers.associateBy { it.id } }

  // Single deduplicated recipient strip: seated participants + Room Host
  val recipients = remember(room, seats, usersById) {
    val list = mutableListOf<GiftRecipientTarget>()
    val seenIds = mutableSetOf<String>()
    seats.filter { !it.userId.isNullOrBlank() }.forEach { s ->
      val uid = s.userId ?: return@forEach
      if (seenIds.add(uid)) {
        val u = usersById[uid]
        val avatar = u?.photoBase64?.ifBlank { u.avatarUrl }.orEmpty().ifBlank { s.userAvatar.orEmpty() }
        val name = u?.nickname?.ifBlank { s.userName.orEmpty() } ?: s.userName.orEmpty().ifBlank { "Guest" }
        val badge = if (uid == room.ownerId) "Host" else "#${s.seatIndex + 1}"
        list.add(GiftRecipientTarget(uid, name, avatar, badge))
      }
    }
    if (room.ownerId.isNotBlank() && seenIds.add(room.ownerId)) {
      val hostUser = usersById[room.ownerId]
      val hostAvatar = hostUser?.photoBase64?.ifBlank { hostUser.avatarUrl }.orEmpty().ifBlank { room.ownerAvatar }
      val hostName = hostUser?.nickname?.ifBlank { room.ownerName } ?: room.ownerName
      list.add(0, GiftRecipientTarget(room.ownerId, hostName, hostAvatar, "Host"))
    }
    list
  }

  // "ALL" or individual userId
  var selectedRecipientKey by remember(initialRecipientId, recipients) {
    mutableStateOf(
      when {
        !initialRecipientId.isNullOrBlank() && recipients.any { it.userId == initialRecipientId } -> initialRecipientId
        else -> recipients.firstOrNull()?.userId ?: room.ownerId
      }
    )
  }
  var mainTab by remember { mutableStateOf(initialTab) }

  val initialPublished = remember(preloadedGifts) {
    preloadedGifts.filter { it.status.equals("PUBLISHED", ignoreCase = true) || it.status.isBlank() }
  }
  val publishedGiftsRaw by repository.giftEngine.observePublishedGifts().collectAsState(initial = initialPublished)
  val publishedGifts = remember(publishedGiftsRaw, initialPublished) {
    if (publishedGiftsRaw.isNotEmpty()) publishedGiftsRaw else initialPublished
  }
  val giftSettings by repository.giftEngine.observeGiftSettings().collectAsState(initial = GiftSystemSettingsEntity())

  fun effectiveSection(gift: DynamicGiftEntity): String {
    val sec = GiftSection.normalize(gift.section)
    return if (sec == GiftSection.NORMAL && gift.giftType.equals("LUCKY", ignoreCase = true)) {
      GiftSection.LUCKY
    } else {
      sec
    }
  }

  val allowedGifts = remember(publishedGifts, giftSettings) {
    publishedGifts.filter { repository.giftEngine.isLocationAllowed(it, GiftLocation.ROOM, giftSettings) }
  }
  val normalGifts = remember(allowedGifts) { allowedGifts.filter { effectiveSection(it) == GiftSection.NORMAL } }
  val luckyGifts = remember(allowedGifts) { allowedGifts.filter { effectiveSection(it) == GiftSection.LUCKY } }
  val cpGifts = remember(allowedGifts) { allowedGifts.filter { effectiveSection(it) == GiftSection.CP } }
  val customGifts = remember(allowedGifts) { allowedGifts.filter { effectiveSection(it) == GiftSection.CUSTOM } }
  val flagGifts = remember(allowedGifts) { allowedGifts.filter { effectiveSection(it) == GiftSection.FLAG } }

  var selectedGiftId by remember(normalGifts) { mutableStateOf(normalGifts.firstOrNull()?.id ?: "") }
  var selectedLuckyGiftId by remember(luckyGifts) { mutableStateOf(luckyGifts.firstOrNull()?.id ?: "") }
  var selectedCpGiftId by remember(cpGifts) { mutableStateOf(cpGifts.firstOrNull()?.id ?: "") }
  var selectedCustomGiftId by remember(customGifts) { mutableStateOf(customGifts.firstOrNull()?.id ?: "") }
  var selectedFlagGiftId by remember(flagGifts) { mutableStateOf(flagGifts.firstOrNull()?.id ?: "") }

  val selectedGift = normalGifts.find { it.id == selectedGiftId } ?: normalGifts.firstOrNull()
  val selectedLuckyGift = luckyGifts.find { it.id == selectedLuckyGiftId } ?: luckyGifts.firstOrNull()
  val selectedCpGift = cpGifts.find { it.id == selectedCpGiftId } ?: cpGifts.firstOrNull()
  val selectedCustomGift = customGifts.find { it.id == selectedCustomGiftId } ?: customGifts.firstOrNull()
  val selectedFlagGift = flagGifts.find { it.id == selectedFlagGiftId } ?: flagGifts.firstOrNull()
  var selectedMultiplier by remember { mutableStateOf(1) }
  var isSending by remember { mutableStateOf(false) }
  var luckyPlayGift by remember { mutableStateOf<DynamicGiftEntity?>(null) }

  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface
  val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = themeState.elevatedCardColor
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 640.dp)
        .navigationBarsPadding()
        .padding(horizontal = 16.dp, vertical = 8.dp)
        .testTag("room_gift_sheet")
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Text("Gifts & Backpack", color = primaryText, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        CoinPill(balance = walletBalance, onClick = onOpenWallet)
      }

      Spacer(modifier = Modifier.height(10.dp))

      // Single Horizontal Seated-Participant DP Strip + ALL option
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(horizontal = 2.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("gift_recipient_strip")
      ) {
        if (recipients.size > 1) {
          item(key = "ALL") {
            val isAllSelected = selectedRecipientKey == "ALL"
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier
                .widthIn(min = 56.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable { selectedRecipientKey = "ALL" }
                .padding(4.dp)
                .testTag("gift_recipient_all")
            ) {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .size(44.dp)
                  .clip(CircleShape)
                  .background(
                    if (isAllSelected) Brush.linearGradient(listOf(LivoGold, LivoRose))
                    else Brush.linearGradient(listOf(themeState.cardColor, themeState.cardColor))
                  )
                  .border(
                    width = if (isAllSelected) 2.dp else 1.dp,
                    color = if (isAllSelected) LivoGoldLight else themeState.borderColor,
                    shape = CircleShape
                  )
              ) {
                Icon(
                  imageVector = Icons.Default.Groups,
                  contentDescription = "Send to All Seated",
                  tint = if (isAllSelected) Color.Black else LivoGold,
                  modifier = Modifier.size(22.dp)
                )
              }
              Spacer(modifier = Modifier.height(3.dp))
              Text(
                text = "ALL (${recipients.size})",
                color = if (isAllSelected) LivoGold else primaryText,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
              )
            }
          }
        }

        items(recipients, key = { it.userId }) { target ->
          val isSelected = selectedRecipientKey == "ALL" || selectedRecipientKey == target.userId
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
              .width(56.dp)
              .clip(RoundedCornerShape(12.dp))
              .clickable { selectedRecipientKey = target.userId }
              .padding(4.dp)
              .testTag("gift_recipient_${target.userId}")
          ) {
            Box(contentAlignment = Alignment.BottomCenter) {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .size(44.dp)
                  .clip(CircleShape)
                  .background(themeState.cardColor)
                  .border(
                    width = if (isSelected) 2.2.dp else 1.dp,
                    color = if (isSelected) LivoRose else themeState.borderColor,
                    shape = CircleShape
                  )
              ) {
                if (target.avatarUrl.isNotBlank()) {
                  LivoMediaImage(
                    model = target.avatarUrl,
                    contentDescription = target.displayName,
                    contentScale = ContentScale.Crop,
                    placeholderIcon = Icons.Default.Person,
                    modifier = Modifier.fillMaxSize()
                  )
                } else {
                  Icon(Icons.Default.Person, contentDescription = target.displayName, tint = LivoCyanLight, modifier = Modifier.size(22.dp))
                }
              }
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (isSelected) LivoRose else Color(0xCC0B1022),
                modifier = Modifier.offset(y = 3.dp)
              ) {
                Text(
                  text = target.seatBadge,
                  color = Color.White,
                  fontSize = 8.sp,
                  fontWeight = FontWeight.ExtraBold,
                  modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
              }
            }
            Spacer(modifier = Modifier.height(5.dp))
            Text(
              text = target.displayName,
              color = if (isSelected) LivoRose else primaryText,
              fontSize = 10.sp,
              fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))
      val giftTabItems = remember {
        listOf(0 to "Gifts", 1 to "Lucky", 2 to "CP", 3 to "Customs", 6 to "History")
      }
      val activeGiftTabPos = giftTabItems.indexOfFirst { it.first == mainTab }.coerceAtLeast(0)
      ScrollableTabRow(
        selectedTabIndex = activeGiftTabPos,
        containerColor = themeState.cardColor,
        edgePadding = 4.dp
      ) {
        giftTabItems.forEach { (tabCode, label) ->
          Tab(
            selected = mainTab == tabCode,
            onClick = { mainTab = tabCode },
            text = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1) },
            modifier = Modifier.testTag("room_gift_tab_$tabCode")
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      // Scrollable Middle Section (never clips bottom Send CTA!)
      Column(
        modifier = Modifier
          .weight(1f, fill = false)
          .verticalScroll(rememberScrollState())
      ) {
        when (mainTab) {
          0 -> {
            if (normalGifts.isEmpty()) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(180.dp)) {
                Text("No gifts yet", color = secondaryText, fontSize = 12.sp)
              }
            } else {
              LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.heightIn(min = 160.dp, max = 250.dp)
              ) {
                items(normalGifts, key = { it.id }) { gift ->
                  val isSelected = selectedGift?.id == gift.id
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                      .clip(RoundedCornerShape(12.dp))
                      .then(
                        if (isSelected) {
                          Modifier
                            .background(LivoViolet.copy(alpha = 0.22f))
                            .border(1.4.dp, LivoViolet, RoundedCornerShape(12.dp))
                        } else {
                          Modifier
                        }
                      )
                      .clickable { selectedGiftId = gift.id }
                  ) {
                    Column(
                      horizontalAlignment = Alignment.CenterHorizontally,
                      modifier = Modifier.fillMaxWidth().padding(horizontal = 3.dp, vertical = 6.dp)
                    ) {
                      Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxWidth(0.84f).aspectRatio(1f)
                      ) {
                        GiftThumbIcon(gift = gift, imageSize = 60.dp, emojiSize = 34.sp)
                      }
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
              Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(180.dp)) {
                Text("No gifts yet", color = secondaryText, fontSize = 12.sp)
              }
            } else {
              LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.heightIn(min = 160.dp, max = 250.dp)
              ) {
                items(luckyGifts, key = { it.id }) { lucky ->
                  val isSelected = selectedLuckyGift?.id == lucky.id
                  val rewardDiamonds = if (lucky.receiverDiamondReward >= 0) lucky.receiverDiamondReward else lucky.coinPrice
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                      .clip(RoundedCornerShape(12.dp))
                      .then(
                        if (isSelected) {
                          Modifier
                            .background(SpeakingGreen.copy(alpha = 0.20f))
                            .border(1.4.dp, SpeakingGreen, RoundedCornerShape(12.dp))
                        } else {
                          Modifier
                        }
                      )
                      .clickable { selectedLuckyGiftId = lucky.id }
                  ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 2.dp, vertical = 5.dp)) {
                      GiftThumbIcon(gift = lucky, imageSize = 54.dp, emojiSize = 30.sp)
                      Spacer(modifier = Modifier.height(3.dp))
                      Text(lucky.name, color = primaryText, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                      Text("${String.format("%,d", lucky.coinPrice)} 🪙", color = LivoGold, fontSize = 9.sp)
                      Text("+${String.format("%,d", rewardDiamonds)} 💎", color = SpeakingGreen, fontSize = 8.5.sp)
                    }
                  }
                }
              }
            }
          }
          2 -> {
            SectionGiftGrid(
              gifts = cpGifts,
              selectedGiftId = selectedCpGift?.id.orEmpty(),
              accentColor = LivoRose,
              cardColor = themeState.cardColor,
              borderColor = themeState.borderColor,
              primaryText = primaryText,
              secondaryText = secondaryText,
              onSelect = { selectedCpGiftId = it.id }
            )
          }
          3 -> {
            SectionGiftGrid(
              gifts = customGifts,
              selectedGiftId = selectedCustomGift?.id.orEmpty(),
              accentColor = LivoCyan,
              cardColor = themeState.cardColor,
              borderColor = themeState.borderColor,
              primaryText = primaryText,
              secondaryText = secondaryText,
              onSelect = { selectedCustomGiftId = it.id }
            )
          }
          4 -> {
            SectionGiftGrid(
              gifts = flagGifts,
              selectedGiftId = selectedFlagGift?.id.orEmpty(),
              accentColor = LivoGold,
              cardColor = themeState.cardColor,
              borderColor = themeState.borderColor,
              primaryText = primaryText,
              secondaryText = secondaryText,
              onSelect = { selectedFlagGiftId = it.id }
            )
          }
          5 -> {
            if (inventoryItems.isEmpty()) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(180.dp)) {
                Text("No owned frames or decorations in your backpack yet.", color = secondaryText, fontSize = 12.sp, textAlign = TextAlign.Center)
              }
            } else {
              LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 260.dp)) {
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
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 270.dp)) {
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
      }

      if (mainTab in 0..4) {
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
          listOf(1, 10, 66, 99, 520).forEach { qty ->
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = if (selectedMultiplier == qty) LivoRose else themeState.cardColor,
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 40.dp)
                .clickable { selectedMultiplier = qty }
            ) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                Text(
                  text = "${qty}x",
                  color = if (selectedMultiplier == qty) Color.White else primaryText,
                  fontWeight = FontWeight.Bold,
                  fontSize = 12.sp
                )
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(10.dp))

        val targetIds = if (selectedRecipientKey == "ALL") {
          recipients.map { it.userId }
        } else {
          listOf(selectedRecipientKey.ifBlank { room.ownerId })
        }
        val activeGiftObj = when (mainTab) {
          0 -> selectedGift
          1 -> selectedLuckyGift
          2 -> selectedCpGift
          3 -> selectedCustomGift
          4 -> selectedFlagGift
          else -> null
        }
        val unitPrice = activeGiftObj?.coinPrice ?: 0L
        val recipientCount = targetIds.size.coerceAtLeast(1)
        val totalCost = unitPrice * selectedMultiplier * recipientCount
        val targetLabel = if (selectedRecipientKey == "ALL") {
          "All Seated ($recipientCount)"
        } else {
          recipients.find { it.userId == selectedRecipientKey }?.displayName ?: room.ownerName
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
              text = "To: $targetLabel • ${recipientCount}×${selectedMultiplier}×${String.format("%,d", unitPrice)}",
              color = LivoCyanLight,
              fontSize = 10.5.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Text(
              text = String.format("%,d 🪙", totalCost),
              color = LivoGold,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 17.sp
            )
          }
          Button(
            onClick = {
              val g = activeGiftObj ?: return@Button
              if (mainTab == 1 || effectiveSection(g) == GiftSection.LUCKY) {
                if (onStartLuckyCombo != null) {
                  onStartLuckyCombo(g, targetIds, targetLabel, selectedMultiplier)
                  onDismiss()
                } else {
                  luckyPlayGift = g
                }
                return@Button
              }
              if (onSendGiftImmediate != null) {
                onSendGiftImmediate(g, targetIds, targetLabel, selectedMultiplier)
                onDismiss()
                return@Button
              }
              if (isSending) return@Button
              isSending = true
              scope.launch {
                val res = repository.sendDynamicGiftToRecipients(
                  receiverIds = targetIds,
                  giftId = g.id,
                  count = selectedMultiplier,
                  location = GiftLocation.ROOM
                )
                isSending = false
                res.onSuccess {
                  onGiftSentSuccess("${currentUser?.nickname ?: "You"} sent ${selectedMultiplier}x ${g.name} to $targetLabel!")
                  onDismiss()
                }.onFailure { err ->
                  Toast.makeText(context, err.message ?: "Gift failed", Toast.LENGTH_LONG).show()
                }
              }
            },
            enabled = !isSending && activeGiftObj != null && walletBalance >= totalCost,
            colors = ButtonDefaults.buttonColors(containerColor = if (mainTab == 1) SpeakingGreen else LivoRose),
            modifier = Modifier
              .height(48.dp)
              .testTag("room_confirm_send_gift_button")
          ) {
            Text(
              text = when {
                isSending -> "Sending..."
                mainTab == 1 -> "Play Lucky Gift"
                walletBalance < totalCost -> "Recharge Required"
                else -> "Send Gift 🎁"
              },
              color = if (mainTab == 1) Color(0xFF042214) else Color.White,
              fontWeight = FontWeight.Bold
            )
          }
        }
      }
    }
  }

  luckyPlayGift?.let { lg ->
    val targetIds = if (selectedRecipientKey == "ALL") {
      recipients.map { it.userId }
    } else {
      listOf(selectedRecipientKey.ifBlank { room.ownerId })
    }
    val singleTarget = recipients.find { it.userId == selectedRecipientKey }
    val targetName = if (selectedRecipientKey == "ALL") "All Seated (${targetIds.size})"
      else singleTarget?.displayName ?: room.ownerName
    val targetAvatar = if (selectedRecipientKey == "ALL") room.coverUrl
      else singleTarget?.avatarUrl.orEmpty()
    LuckyGiftPlayDialog(
      room = room,
      gift = lg,
      recipientIds = targetIds,
      recipientName = targetName,
      recipientAvatar = targetAvatar,
      repository = repository,
      onOpenWallet = {
        luckyPlayGift = null
        onOpenWallet()
      },
      onGiftSentSuccess = onGiftSentSuccess,
      onDismiss = { luckyPlayGift = null }
    )
  }
}

@Composable
private fun GiftThumbIcon(
  gift: DynamicGiftEntity,
  imageSize: androidx.compose.ui.unit.Dp,
  emojiSize: androidx.compose.ui.unit.TextUnit
) {
  val fallbackEmoji = gift.iconEmoji.ifBlank { "🎁" }
  val source = gift.iconUrl.trim()
  if (source.isBlank()) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(imageSize)) {
      Text(fallbackEmoji, fontSize = emojiSize)
    }
    return
  }

  val context = LocalContext.current
  val isBase64 = remember(source) { LivoImageProcessor.isBase64ImageSource(source) }
  val isLivoMedia = remember(source) { source.startsWith("livo-media://", ignoreCase = true) }
  var resolveDone by remember(source) { mutableStateOf(!isBase64 && !isLivoMedia) }
  val resolvedFile by produceState<File?>(initialValue = null, key1 = source) {
    if (!isBase64 && !isLivoMedia) {
      value = null
      resolveDone = true
      return@produceState
    }
    resolveDone = false
    value = withContext(Dispatchers.IO) {
      when {
        isLivoMedia -> LivoCloudMediaManager.resolveCachedOrDownloadMediaFile(context, source)
        isBase64 -> LivoImageProcessor.decodeDataUriToCacheFile(
          context = context,
          dataUriOrBase64 = source,
          fileKey = "gift_icon_${LivoImageProcessor.sha256Hex(source).take(20)}",
          fallbackExtension = "png"
        )
        else -> null
      }
    }
    resolveDone = true
  }

  val modelData: Any? = resolvedFile ?: if (!isBase64 && !isLivoMedia) source else null
  val loader = rememberAnimatedImageLoader()

  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .size(imageSize)
      .background(Color.Transparent)
  ) {
    when {
      modelData != null -> {
        SubcomposeAsyncImage(
          model = ImageRequest.Builder(context)
            .data(modelData)
            .allowHardware(false)
            .build(),
          imageLoader = loader,
          contentDescription = gift.name,
          contentScale = ContentScale.Fit,
          loading = {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
              CircularProgressIndicator(
                strokeWidth = 1.8.dp,
                color = LivoGold.copy(alpha = 0.7f),
                modifier = Modifier.size(18.dp)
              )
            }
          },
          error = {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
              Text(fallbackEmoji, fontSize = emojiSize)
            }
          },
          modifier = Modifier.fillMaxSize()
        )
      }
      !resolveDone -> {
        CircularProgressIndicator(
          strokeWidth = 1.8.dp,
          color = LivoGold.copy(alpha = 0.7f),
          modifier = Modifier.size(18.dp)
        )
      }
      else -> {
        Text(fallbackEmoji, fontSize = emojiSize)
      }
    }
  }
}

@Composable
private fun SectionGiftGrid(
  gifts: List<DynamicGiftEntity>,
  selectedGiftId: String,
  accentColor: Color,
  cardColor: Color,
  borderColor: Color,
  primaryText: Color,
  secondaryText: Color,
  onSelect: (DynamicGiftEntity) -> Unit
) {
  if (gifts.isEmpty()) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(180.dp)) {
      Text("No gifts yet", color = secondaryText, fontSize = 12.sp)
    }
  } else {
    LazyVerticalGrid(
      columns = GridCells.Fixed(4),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.heightIn(min = 160.dp, max = 250.dp)
    ) {
      items(gifts, key = { it.id }) { gift ->
        val isSelected = selectedGiftId == gift.id
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .then(
              if (isSelected) {
                Modifier
                  .background(accentColor.copy(alpha = 0.22f))
                  .border(1.4.dp, accentColor, RoundedCornerShape(12.dp))
              } else {
                Modifier
              }
            )
            .clickable { onSelect(gift) }
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 3.dp, vertical = 6.dp)
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier.fillMaxWidth(0.84f).aspectRatio(1f)
            ) {
              GiftThumbIcon(gift = gift, imageSize = 60.dp, emojiSize = 34.sp)
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
              text = gift.name,
              color = primaryText,
              fontSize = 10.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Text("${String.format("%,d", gift.coinPrice)} 🪙", color = LivoGold, fontSize = 9.sp)
          }
        }
      }
    }
  }
}

@Composable
fun RoomFullScreenGiftAnimationOverlay(
  event: RoomGiftAnimationEvent?,
  floatingScreen: FloatingScreenEntity? = null,
  isMutedExternally: Boolean = false,
  luckyGiftConfig: com.example.data.repository.LuckyGiftConfig? = null,
  onFinished: () -> Unit
) {
  if (event == null || !event.animationEnabled) return

  val latestOnFinished by rememberUpdatedState(onFinished)
  var finishedDispatched by remember(event.eventId) { mutableStateOf(false) }

  fun dispatchFinishedOnce() {
    if (!finishedDispatched) {
      finishedDispatched = true
      latestOnFinished()
    }
  }

  val isHalfScreen = luckyGiftConfig?.displayMode == com.example.data.repository.GiftDisplayMode.HALF_SCREEN
  val animScale = (luckyGiftConfig?.animationScale ?: 1.0f).coerceIn(0.6f, 1.8f)
  val stageAlign = when (luckyGiftConfig?.animationPosition) {
    com.example.data.repository.GiftAnimPosition.TOP -> Alignment.TopCenter
    com.example.data.repository.GiftAnimPosition.BOTTOM -> Alignment.BottomCenter
    else -> if (isHalfScreen) Alignment.BottomCenter else Alignment.Center
  }

  val hasRemoteVideo = event.videoUrl.isNotBlank() || !luckyGiftConfig?.animationUrl.isNullOrBlank() &&
    luckyGiftConfig!!.animationUrl.endsWith(".mp4", ignoreCase = true)
  val isBase64Video = event.animationBase64.isNotBlank() && (
    event.animationMimeType.startsWith("video/", ignoreCase = true) ||
      event.animationBase64.startsWith("data:video/", ignoreCase = true)
    )
  val isVideoAnim = hasRemoteVideo || isBase64Video
  val resolvedAnimSource = remember(event.eventId, event.videoUrl, event.animationBase64, event.animationMimeType, luckyGiftConfig?.animationUrl) {
    when {
      !luckyGiftConfig?.animationUrl.isNullOrBlank() -> luckyGiftConfig!!.animationUrl
      event.videoUrl.isNotBlank() -> event.videoUrl
      event.animationBase64.isNotBlank() -> {
        val raw = event.animationBase64.trim()
        if (
          raw.startsWith("data:", ignoreCase = true) ||
          raw.startsWith("http://", ignoreCase = true) ||
          raw.startsWith("https://", ignoreCase = true) ||
          raw.startsWith("livo-media://", ignoreCase = true)
        ) {
          raw
        } else {
          val mime = event.animationMimeType.ifBlank { if (isBase64Video) "video/mp4" else "image/gif" }
          "data:$mime;base64,$raw"
        }
      }
      else -> ""
    }
  }

  val configuredMs = luckyGiftConfig?.animationDurationMs ?: (event.durationSec.coerceIn(1, 35) * 1000L)
  val displayDurationMs = if (event.isLucky) 1_000L else configuredMs.coerceIn(1000L, 35_000L)
  LaunchedEffect(event.eventId, isVideoAnim, displayDurationMs) {
    if (!isVideoAnim || event.isLucky) {
      delay(displayDurationMs)
      dispatchFinishedOnce()
    }
  }

  val infiniteTransition = rememberInfiniteTransition(label = "gift_anim_pulse")
  val pulseScale by infiniteTransition.animateFloat(
    initialValue = 0.94f,
    targetValue = 1.08f,
    animationSpec = infiniteRepeatable(
      animation = tween(550, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse
    ),
    label = "gift_emoji_scale"
  )

  var dragOffsetX by remember(event.eventId) { mutableFloatStateOf(0f) }

  // Transparent, non-blocking overlay honoring FULL_SCREEN vs HALF_SCREEN mode without cropping.
  // Supports horizontal swipe-to-dismiss without blocking normal taps.
  Box(
    modifier = Modifier
      .fillMaxSize()
      .offset { IntOffset(dragOffsetX.roundToInt(), 0) }
      .pointerInput(event.eventId) {
        detectHorizontalDragGestures(
          onHorizontalDrag = { _, dragAmount ->
            dragOffsetX += dragAmount
            if (abs(dragOffsetX) > 170f) {
              dispatchFinishedOnce()
            }
          },
          onDragEnd = {
            if (abs(dragOffsetX) > 110f) {
              dispatchFinishedOnce()
            } else {
              dragOffsetX = 0f
            }
          },
          onDragCancel = { dragOffsetX = 0f }
        )
      }
      .testTag(if (isHalfScreen) "room_gift_halfscreen_overlay" else "room_gift_fullscreen_overlay")
  ) {
    val contentModifier = if (isHalfScreen) {
      Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .fillMaxHeight(0.52f)
        .scale(animScale)
    } else {
      Modifier
        .align(stageAlign)
        .fillMaxSize()
        .scale(animScale)
    }

    if (!isHalfScreen && floatingScreen != null && floatingScreen.mediaUrl.isNotBlank()) {
      AnimatedCosmeticImage(
        mediaUrl = floatingScreen.mediaUrl,
        contentDescription = floatingScreen.name,
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize()
      )
    }

    Box(modifier = contentModifier, contentAlignment = Alignment.Center) {
      when {
        isVideoAnim -> {
          com.example.ui.components.Media3VideoOverlay(
            videoSourceUrl = resolvedAnimSource,
            cacheKey = "gift_anim_${event.eventId}",
            mutedByDefault = isMutedExternally,
            showMuteToggle = false,
            showOverlayControls = false,
            useCoverResize = !isHalfScreen,
            isMutedExternally = isMutedExternally,
            maxDurationMs = maxOf(displayDurationMs, event.durationSec.coerceIn(1, 35) * 1000L + 1_500L, 15_000L),
            modifier = Modifier.fillMaxSize(),
            onFinished = { dispatchFinishedOnce() }
          )
        }
        resolvedAnimSource.isNotBlank() -> {
          AnimatedCosmeticImage(
            mediaUrl = resolvedAnimSource,
            contentDescription = event.giftName,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
          )
        }
        event.iconUrl.isNotBlank() -> {
          AnimatedCosmeticImage(
            mediaUrl = event.iconUrl,
            contentDescription = event.giftName,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
          )
        }
        else -> {
          Text(
            text = event.iconEmoji.ifBlank { "🎁" },
            fontSize = if (isHalfScreen) 84.sp else 118.sp,
            modifier = Modifier.scale(pulseScale)
          )
        }
      }
    }

    // Subtle non-blocking gift caption pinned near top so center room stays visually clear.
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = Color(0xCC11152C),
      border = BorderStroke(1.2.dp, if (event.isLucky) SpeakingGreen else LivoGold),
      modifier = Modifier
        .align(Alignment.TopCenter)
        .statusBarsPadding()
        .padding(top = 12.dp, start = 16.dp, end = 16.dp)
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
      ) {
        Text(
          text = "${event.senderName} → ${event.receiverName}",
          color = Color.White,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 13.5.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = "Sent ${event.count}x ${event.giftName} (${String.format("%,d", event.totalCoins)} 🪙)",
          color = if (event.isLucky) SpeakingGreen else LivoGoldLight,
          fontWeight = FontWeight.Bold,
          fontSize = 11.5.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
    // Top-right accessible Skip button so users can immediately dismiss any playing gift animation
    Surface(
      shape = RoundedCornerShape(999.dp),
      color = Color(0xCC0F172A),
      border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
      modifier = Modifier
        .align(Alignment.TopEnd)
        .statusBarsPadding()
        .padding(top = 12.dp, end = 12.dp)
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(999.dp))
        .clickable { dispatchFinishedOnce() }
        .testTag("room_gift_skip_button")
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
      ) {
        Text(
          text = "Skip",
          color = Color.White,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.Bold
        )
        Icon(
          imageVector = Icons.Default.SkipNext,
          contentDescription = "Skip gift animation",
          tint = Color.White,
          modifier = Modifier.size(16.dp)
        )
      }
    }
  }
}
