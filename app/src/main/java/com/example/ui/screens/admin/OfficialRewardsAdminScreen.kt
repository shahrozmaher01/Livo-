package com.example.ui.screens.admin

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.screens.enterprise.EnterpriseColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class OfficialRewardCategoryOption(val label: String, val key: String) {
  COINS("Coins", CoinEconomyRules.CAT_COINS),
  VIP("VIP", CoinEconomyRules.CAT_VIP),
  FRAMES("Frames", CoinEconomyRules.CAT_FRAME),
  BADGES("Badges", CoinEconomyRules.CAT_BADGE),
  PROFILE_CARDS("Profile Cards", CoinEconomyRules.CAT_PROFILE_CARD),
  CHAT_BUBBLES("Chat Bubbles", CoinEconomyRules.CAT_CHAT_BUBBLE),
  ENTRY_EFFECTS("Entry Effects", CoinEconomyRules.CAT_ENTRY_EFFECT),
  SOUND_WAVES("Sound Waves", CoinEconomyRules.CAT_SOUND_WAVE),
  RIDES("Rides", CoinEconomyRules.CAT_RIDE)
}

@Composable
fun OfficialRewardsAdminScreen(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsStateWithLifecycle()
  val isAuthorized = currentUser?.let { it.role == UserRole.OFFICIAL || it.isSuperOfficialAdmin() } == true

  if (!isAuthorized) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(24.dp),
      contentAlignment = Alignment.Center
    ) {
      Card(
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(1.dp, Color(0xFFEF4444)),
        shape = RoundedCornerShape(14.dp)
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(Icons.Default.Lock, contentDescription = "Restricted", tint = Color(0xFFEF4444), modifier = Modifier.size(32.dp))
          Text("Restricted Access", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
          Text(
            "Only authorized Official Panel administrators can send Official Rewards.",
            color = Color(0xFFCBD5E1),
            fontSize = 13.sp
          )
        }
      }
    }
    return
  }

  val rewardHistory by repository.coinEconomy.observeAllOfficialRewardHistory().collectAsStateWithLifecycle(initialValue = emptyList())
  val allFrames by repository.managerAssets.observeAllFrames().collectAsStateWithLifecycle(initialValue = emptyList())
  val allBadges by repository.managerAssets.observeAllBadges().collectAsStateWithLifecycle(initialValue = emptyList())
  val allBubbles by repository.managerAssets.observeAllBubbles().collectAsStateWithLifecycle(initialValue = emptyList())
  val allEntryEffects by repository.managerAssets.observeAllEntryEffects().collectAsStateWithLifecycle(initialValue = emptyList())
  val allSoundWaves by repository.managerAssets.observeAllSoundWaves().collectAsStateWithLifecycle(initialValue = emptyList())
  val allRoleAssets by repository.roleAssets.observeAllRoleAssets().collectAsStateWithLifecycle(initialValue = emptyList())

  var selectedTab by remember { mutableIntStateOf(0) } // 0 = Send Reward, 1 = History
  var userIdQuery by remember { mutableStateOf("") }
  var recipient by remember { mutableStateOf<UserEntity?>(null) }
  var lookupError by remember { mutableStateOf<String?>(null) }
  var isLookingUp by remember { mutableStateOf(false) }

  var selectedCategory by remember { mutableStateOf(OfficialRewardCategoryOption.COINS) }
  var coinAmountText by remember { mutableStateOf("10000") }
  var selectedVipLevel by remember { mutableIntStateOf(1) }
  var selectedDurationDays by remember { mutableIntStateOf(30) }
  var selectedAssetId by remember { mutableStateOf("") }
  var selectedAssetName by remember { mutableStateOf("") }
  var noteText by remember { mutableStateOf("") }
  var showConfirmDialog by remember { mutableStateOf(false) }
  var isSending by remember { mutableStateOf(false) }

  val dateFormat = remember { SimpleDateFormat("dd MMM yyyy • HH:mm", Locale.getDefault()) }

  val availableItemsForCategory: List<Pair<String, String>> = remember(
    selectedCategory,
    allFrames,
    allBadges,
    allBubbles,
    allEntryEffects,
    allSoundWaves,
    allRoleAssets
  ) {
    when (selectedCategory) {
      OfficialRewardCategoryOption.FRAMES -> allFrames.map { it.frameId to it.name }
      OfficialRewardCategoryOption.BADGES -> allBadges.map { it.badgeId to it.name }
      OfficialRewardCategoryOption.CHAT_BUBBLES -> allBubbles.map { it.bubbleId to it.name }
      OfficialRewardCategoryOption.ENTRY_EFFECTS -> allEntryEffects.map { it.effectId to it.name }
      OfficialRewardCategoryOption.SOUND_WAVES -> allSoundWaves.map { it.waveId to it.name }
      OfficialRewardCategoryOption.PROFILE_CARDS ->
        allRoleAssets.filter { it.assetType.contains("PROFILE", true) || it.assetType.contains("CARD", true) }
          .map { it.assetId to it.assetName }
      OfficialRewardCategoryOption.RIDES ->
        allRoleAssets.filter { it.assetType.contains("RIDE", true) || it.assetType.contains("VEHICLE", true) }
          .map { it.assetId to it.assetName }
      else -> emptyList<Pair<String, String>>()
    }
  }

  Column(modifier = Modifier.fillMaxSize()) {
    TabRow(
      selectedTabIndex = selectedTab,
      containerColor = EnterpriseColors.SurfaceCard,
      contentColor = EnterpriseColors.GoldBright
    ) {
      Tab(
        selected = selectedTab == 0,
        onClick = { selectedTab = 0 },
        modifier = Modifier.heightIn(min = 48.dp).testTag("official_rewards_tab_send"),
        text = { Text("Send Reward", fontWeight = FontWeight.SemiBold) }
      )
      Tab(
        selected = selectedTab == 1,
        onClick = { selectedTab = 1 },
        modifier = Modifier.heightIn(min = 48.dp).testTag("official_rewards_tab_history"),
        text = { Text("Reward History (${rewardHistory.size})", fontWeight = FontWeight.SemiBold) }
      )
    }

    if (selectedTab == 0) {
      LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
      ) {
        // Explicit Revenue Exclusion Notice
        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF064E3B).copy(alpha = 0.55f)),
            border = BorderStroke(0.9.dp, Color(0xFF10B981)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(Icons.Default.Verified, contentDescription = "Free reward", tint = Color(0xFF34D399))
              Text(
                "Free Official Reward — Strictly excluded from Coin Profit revenue totals.",
                color = Color(0xFFD1FAE5),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
              )
            }
          }
        }

        // Recipient lookup by Milo ID or UID
        item {
          Text("1. Find Recipient User", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          Spacer(modifier = Modifier.height(6.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
              value = userIdQuery,
              onValueChange = { userIdQuery = it },
              label = { Text("User ID or Milo ID") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("official_rewards_user_search_input")
            )
            Button(
              enabled = !isLookingUp && userIdQuery.isNotBlank(),
              onClick = {
                isLookingUp = true
                lookupError = null
                scope.launch {
                  val found = repository.coinEconomy.lookupUserByIdOrMiloId(userIdQuery)
                  isLookingUp = false
                  if (found != null) {
                    recipient = found
                  } else {
                    recipient = null
                    lookupError = "No user found for \"$userIdQuery\""
                  }
                }
              },
              modifier = Modifier.heightIn(min = 48.dp).testTag("official_rewards_search_button")
            ) {
              Text(if (isLookingUp) "..." else "Find")
            }
          }
          lookupError?.let {
            Spacer(modifier = Modifier.height(4.dp))
            Text(it, color = Color(0xFFEF4444), fontSize = 12.sp)
          }
          recipient?.let { u ->
            Spacer(modifier = Modifier.height(8.dp))
            Card(
              colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
              border = BorderStroke(1.dp, EnterpriseColors.GoldBorder),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().testTag("official_rewards_recipient_preview")
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
              ) {
                AsyncImage(
                  model = u.photoBase64.ifBlank { u.avatarUrl },
                  contentDescription = u.nickname,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.size(48.dp).clip(CircleShape)
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(u.nickname, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                  Text("Milo ID: ${u.livoId} • Role: ${u.role.name}", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                }
                Icon(Icons.Default.CheckCircle, contentDescription = "Selected", tint = Color(0xFF10B981))
              }
            }
          }
        }

        // Category Selection
        item {
          Text("2. Select Reward Category", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          Spacer(modifier = Modifier.height(6.dp))
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(OfficialRewardCategoryOption.values()) { opt ->
              FilterChip(
                selected = selectedCategory == opt,
                onClick = {
                  selectedCategory = opt
                  selectedAssetId = ""
                  selectedAssetName = ""
                },
                label = { Text(opt.label, fontSize = 12.sp) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("official_rewards_cat_${opt.name.lowercase()}")
              )
            }
          }
        }

        // Category-specific inputs
        item {
          Text("3. Reward Details", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          Spacer(modifier = Modifier.height(6.dp))
          when (selectedCategory) {
            OfficialRewardCategoryOption.COINS -> {
              OutlinedTextField(
                value = coinAmountText,
                onValueChange = { coinAmountText = it.filter { ch -> ch.isDigit() } },
                label = { Text("Coins Amount to Credit") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().testTag("official_rewards_coin_amount_input")
              )
            }

            OfficialRewardCategoryOption.VIP -> {
              Text("Select VIP Level (1–7)", color = Color(0xFFCBD5E1), fontSize = 12.sp)
              Spacer(modifier = Modifier.height(4.dp))
              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items((1..7).toList()) { lvl ->
                  FilterChip(
                    selected = selectedVipLevel == lvl,
                    onClick = { selectedVipLevel = lvl },
                    label = { Text("VIP $lvl") },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("official_rewards_vip_$lvl")
                  )
                }
              }
            }

            else -> {
              if (availableItemsForCategory.isNotEmpty()) {
                Text("Select from existing ${selectedCategory.label}", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                Spacer(modifier = Modifier.height(4.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  items(availableItemsForCategory) { (id, name) ->
                    FilterChip(
                      selected = selectedAssetId == id,
                      onClick = {
                        selectedAssetId = id
                        selectedAssetName = name
                      },
                      label = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                      modifier = Modifier.heightIn(min = 48.dp)
                    )
                  }
                }
                Spacer(modifier = Modifier.height(8.dp))
              }
              OutlinedTextField(
                value = selectedAssetName,
                onValueChange = { selectedAssetName = it },
                label = { Text("${selectedCategory.label} Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("official_rewards_item_name_input")
              )
            }
          }

          if (selectedCategory != OfficialRewardCategoryOption.COINS) {
            Spacer(modifier = Modifier.height(10.dp))
            Text("Duration", color = Color(0xFFCBD5E1), fontSize = 12.sp)
            Spacer(modifier = Modifier.height(4.dp))
            val durations = if (selectedCategory == OfficialRewardCategoryOption.VIP) {
              listOf(7 to "7d", 30 to "30d", 90 to "90d", 180 to "180d", 365 to "365d")
            } else {
              listOf(7 to "7d", 30 to "30d", 90 to "90d", 180 to "180d", 365 to "365d", -1 to "Permanent")
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(durations) { (days, label) ->
                FilterChip(
                  selected = selectedDurationDays == days,
                  onClick = { selectedDurationDays = days },
                  label = { Text(label) },
                  modifier = Modifier.heightIn(min = 48.dp)
                )
              }
            }
          }
        }

        // Note & Send Button
        item {
          OutlinedTextField(
            value = noteText,
            onValueChange = { noteText = it },
            label = { Text("Reason / Note (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("official_rewards_note_input")
          )
          Spacer(modifier = Modifier.height(12.dp))
          val canSend = recipient != null && when (selectedCategory) {
            OfficialRewardCategoryOption.COINS -> (coinAmountText.toLongOrNull() ?: 0L) > 0L
            OfficialRewardCategoryOption.VIP -> selectedVipLevel in 1..7
            else -> selectedAssetName.isNotBlank()
          }
          Button(
            enabled = canSend && !isSending,
            onClick = { showConfirmDialog = true },
            colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldBright, contentColor = Color.Black),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 50.dp)
              .testTag("official_rewards_send_button")
          ) {
            Icon(Icons.Default.CardGiftcard, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Send Official Free Reward", fontWeight = FontWeight.Bold)
          }
        }
      }
    } else {
      // History Tab
      LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
      ) {
        if (rewardHistory.isEmpty()) {
          item {
            Card(
              colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              Text(
                "No official free rewards have been sent yet.",
                color = Color(0xFF94A3B8),
                fontSize = 13.sp,
                modifier = Modifier.padding(18.dp)
              )
            }
          }
        } else {
          items(rewardHistory, key = { it.rewardId }) { rec ->
            Card(
              colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
              border = BorderStroke(0.7.dp, Color(0xFF334155)),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text(rec.itemName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                  Surface(
                    color = Color(0xFF065F46),
                    shape = RoundedCornerShape(999.dp)
                  ) {
                    Text(
                      "FREE OFFICIAL REWARD",
                      color = Color(0xFF6EE7B7),
                      fontSize = 9.sp,
                      fontWeight = FontWeight.Bold,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                  }
                }
                Text("Category: ${rec.category.replace('_', ' ')}", color = EnterpriseColors.GoldBright, fontSize = 11.sp)
                Text(
                  "From ${rec.senderAdminName} (ID ${rec.senderAdminLivoId}) → ${rec.receiverName} (ID ${rec.receiverLivoId})",
                  color = Color(0xFFCBD5E1),
                  fontSize = 12.sp
                )
                val durLabel = when {
                  rec.category == CoinEconomyRules.CAT_COINS -> "Credited to Wallet"
                  rec.durationDays <= 0 -> "Permanent"
                  else -> "${rec.durationDays} Days"
                }
                Text("$durLabel • ${dateFormat.format(Date(rec.timestamp))}", color = Color(0xFF94A3B8), fontSize = 11.sp)
                if (rec.note.isNotBlank()) {
                  Text("Note: ${rec.note}", color = Color(0xFF94A3B8), fontSize = 11.sp)
                }
              }
            }
          }
        }
      }
    }
  }

  if (showConfirmDialog && recipient != null) {
    val target = recipient!!
    val summaryText = when (selectedCategory) {
      OfficialRewardCategoryOption.COINS -> "${String.format(Locale.US, "%,d", coinAmountText.toLongOrNull() ?: 0L)} Coins"
      OfficialRewardCategoryOption.VIP -> "VIP $selectedVipLevel (${if (selectedDurationDays > 0) "$selectedDurationDays Days" else "30 Days"})"
      else -> "$selectedAssetName (${if (selectedDurationDays > 0) "$selectedDurationDays Days" else "Permanent"})"
    }
    AlertDialog(
      onDismissRequest = { if (!isSending) showConfirmDialog = false },
      title = { Text("Confirm Official Reward") },
      text = {
        Text("Send $summaryText directly to ${target.nickname} (Milo ID ${target.livoId})?\n\nThis is a FREE Official Reward and will NOT be counted in Coin Profit.")
      },
      confirmButton = {
        Button(
          enabled = !isSending,
          onClick = {
            isSending = true
            scope.launch {
              val res = repository.coinEconomy.sendOfficialFreeReward(
                receiverUserId = target.id,
                category = selectedCategory.key,
                itemId = selectedAssetId,
                itemName = selectedAssetName,
                coinAmount = if (selectedCategory == OfficialRewardCategoryOption.COINS) coinAmountText.toLongOrNull() ?: 0L else 0L,
                vipLevel = if (selectedCategory == OfficialRewardCategoryOption.VIP) selectedVipLevel else 0,
                durationDays = selectedDurationDays,
                note = noteText
              )
              isSending = false
              showConfirmDialog = false
              res.fold(
                onSuccess = {
                  Toast.makeText(context, "Sent $summaryText to ${target.nickname}", Toast.LENGTH_SHORT).show()
                  noteText = ""
                  selectedTab = 1
                },
                onFailure = { err ->
                  Toast.makeText(context, err.message ?: "Failed to send reward", Toast.LENGTH_LONG).show()
                }
              )
            }
          },
          modifier = Modifier.heightIn(min = 48.dp).testTag("official_rewards_confirm_send_button")
        ) {
          Text(if (isSending) "Sending..." else "Confirm & Deliver")
        }
      },
      dismissButton = {
        TextButton(
          enabled = !isSending,
          onClick = { showConfirmDialog = false },
          modifier = Modifier.heightIn(min = 48.dp)
        ) {
          Text("Cancel")
        }
      }
    )
  }
}
