package com.example.ui.screens.admin

import android.widget.Toast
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.data.repository.VipCustomItemConfig
import com.example.data.repository.VipOutfitCategory
import com.example.ui.screens.enterprise.EnterpriseColors
import com.example.ui.screens.enterprise.enterpriseTextFieldColors
import com.example.ui.screens.enterprise.formatCompactNumber
import kotlinx.coroutines.launch

@Composable
fun VipConfigAdminView(repository: LivoRepository) {
  var vipStudioMode by remember { mutableStateOf(0) } // 0: VIP Rules & Levels, 1: VIP Card Studio

  Column(modifier = Modifier.fillMaxSize()) {
    TabRow(
      selectedTabIndex = vipStudioMode,
      containerColor = EnterpriseColors.SurfaceSidebar,
      contentColor = EnterpriseColors.GoldBright
    ) {
      Tab(
        selected = vipStudioMode == 0,
        onClick = { vipStudioMode = 0 },
        text = { Text("VIP Rules & Levels", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
        modifier = Modifier.testTag("vip_admin_mode_rules")
      )
      Tab(
        selected = vipStudioMode == 1,
        onClick = { vipStudioMode = 1 },
        text = { Text("VIP Card Studio", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
        modifier = Modifier.testTag("vip_admin_mode_studio")
      )
    }

    if (vipStudioMode == 1) {
      LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
      ) {
        item {
          OfficialVipStudioView(repository = repository)
        }
      }
    } else {
      OfficialVipAdminView(repository = repository)
    }
  }
}

@Composable
fun OfficialVipAdminView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val vipLevels by repository.vip.observeVipLevels().collectAsState(initial = emptyList())
  val allVips by repository.vip.observeAllUserVips().collectAsState(initial = emptyList())
  val allVipTxs by repository.vip.observeAllVipTransactionsAdmin().collectAsState(initial = emptyList())
  val customItems by repository.vip.entitlements.observeCustomItems().collectAsState(initial = emptyList())
  val adminLogs by repository.vip.observeAdminLogs().collectAsState(initial = emptyList())

  var targetLivoText by remember { mutableStateOf("") }
  var selectedTier by remember { mutableStateOf(1) }
  var daysText by remember { mutableStateOf("30") }
  var reasonText by remember { mutableStateOf("") }
  var editingConfig by remember { mutableStateOf<VipLevelConfigEntity?>(null) }

  // Custom VIP Item Editor state
  var itemName by remember { mutableStateOf("") }
  var itemCategory by remember { mutableStateOf(VipOutfitCategory.AVATAR_FRAME.itemCategory) }
  var itemTier by remember { mutableStateOf(1) }
  var itemMediaUrl by remember { mutableStateOf("") }
  var itemAudioUrl by remember { mutableStateOf("") }
  var itemPriceText by remember { mutableStateOf("0") }
  var itemDurationText by remember { mutableStateOf("30") }
  var itemIsPermanent by remember { mutableStateOf(false) }
  var itemIsAvailable by remember { mutableStateOf(true) }
  var itemIsGiftable by remember { mutableStateOf(true) }
  var revokeItemIdText by remember { mutableStateOf("") }

  val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) itemMediaUrl = uri.toString()
  }

  val now = System.currentTimeMillis()
  val activeSubscribers = allVips.filter { it.status == "ACTIVE" && it.expiresAt > now }

  LazyColumn(
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(1.dp, EnterpriseColors.GoldBorder),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Assign, Extend or Revoke User VIP", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          OutlinedTextField(
            value = targetLivoText,
            onValueChange = { targetLivoText = it.filter(Char::isDigit) },
            label = { Text("Target User MILO ID") },
            colors = enterpriseTextFieldColors(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("admin_vip_livo_input")
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items((1..7).toList()) { lv ->
              FilterChip(
                selected = selectedTier == lv,
                onClick = { selectedTier = lv },
                label = { Text("VIP $lv", fontSize = 11.sp) }
              )
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = daysText,
              onValueChange = { daysText = it.filter(Char::isDigit) },
              label = { Text("Days") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(0.45f)
            )
            OutlinedTextField(
              value = reasonText,
              onValueChange = { reasonText = it },
              label = { Text("Reason / Note") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
              onClick = {
                val id = targetLivoText.toLongOrNull() ?: return@Button
                val days = daysText.toIntOrNull()?.coerceAtLeast(1) ?: 30
                scope.launch {
                  val res = repository.vip.adminAssignOrExtendVip(id, selectedTier, days, reasonText)
                  Toast.makeText(context, res.fold({ "Assigned VIP ${it.vipLevel} to $id" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                }
              },
              colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
              modifier = Modifier.weight(1f).testTag("admin_vip_assign_button")
            ) { Text("Assign / Extend", fontWeight = FontWeight.Bold, fontSize = 12.sp) }

            Button(
              onClick = {
                val id = targetLivoText.toLongOrNull() ?: return@Button
                scope.launch {
                  val res = repository.vip.adminRevokeVip(id, reasonText)
                  Toast.makeText(context, res.fold({ "Revoked VIP for $id" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                }
              },
              colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Crimson),
              modifier = Modifier.weight(0.8f).testTag("admin_vip_revoke_button")
            ) { Text("Revoke", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
          }
        }
      }
    }

    item {
      Text("VIP 1–7 Pricing & Tier Perks", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
    items(vipLevels, key = { it.level }) { cfg ->
      Card(
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(0.8.dp, Color(cfg.primaryColorHex).copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.padding(12.dp).fillMaxWidth()
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("${cfg.badgeIcon} VIP ${cfg.level} • ${cfg.name} (${cfg.tagLabel})", color = Color(cfg.nameColorHex), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text("30d Price: ${formatCompactNumber(cfg.base30DayCoins)} Coins", color = EnterpriseColors.GoldBright, fontSize = 11.sp)
            Text(cfg.benefitsSummary, color = EnterpriseColors.TextMuted, fontSize = 10.sp, maxLines = 2)
          }
          OutlinedButton(onClick = { editingConfig = cfg }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
            Text("Edit", fontSize = 11.sp, color = EnterpriseColors.Sky)
          }
        }
      }
    }

    item {
      Text("Active VIP Subscribers (${activeSubscribers.size})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
    items(activeSubscribers, key = { it.userId }) { sub ->
      val daysLeft = ((sub.expiresAt - now) / 86_400_000L).coerceAtLeast(0L)
      Surface(shape = RoundedCornerShape(10.dp), color = EnterpriseColors.SurfaceCard, modifier = Modifier.fillMaxWidth()) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.padding(10.dp).fillMaxWidth()
        ) {
          Text("MILO ${sub.userLivoId} • VIP ${sub.vipLevel}", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 12.sp)
          Text("${daysLeft}d remaining", color = EnterpriseColors.Emerald, fontSize = 11.sp)
        }
      }
    }

    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(1.dp, EnterpriseColors.GoldBorder.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("VIP Item Studio (Add / Grant / Revoke Items)", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          OutlinedTextField(
            value = itemName,
            onValueChange = { itemName = it },
            label = { Text("Item Name") },
            colors = enterpriseTextFieldColors(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("admin_vip_item_name")
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(VipOutfitCategory.ordered, key = { it.itemCategory }) { cat ->
              FilterChip(
                selected = itemCategory == cat.itemCategory,
                onClick = { itemCategory = cat.itemCategory },
                label = { Text("${cat.previewEmoji} ${cat.displayName}", fontSize = 10.sp) }
              )
            }
          }
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items((1..7).toList()) { lv ->
              FilterChip(
                selected = itemTier == lv,
                onClick = { itemTier = lv },
                label = { Text("VIP$lv", fontSize = 10.5.sp) }
              )
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
              value = itemMediaUrl,
              onValueChange = { itemMediaUrl = it },
              label = { Text("Image / Animation URL") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            OutlinedButton(
              onClick = {
                mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
              },
              modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
              Text("Pick", fontSize = 11.sp, color = EnterpriseColors.Sky)
            }
          }
          OutlinedTextField(
            value = itemAudioUrl,
            onValueChange = { itemAudioUrl = it },
            label = { Text("Audio Effect URL (optional)") },
            colors = enterpriseTextFieldColors(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = itemPriceText,
              onValueChange = { itemPriceText = it.filter(Char::isDigit) },
              label = { Text("Price (Coins)") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = itemDurationText,
              onValueChange = { itemDurationText = it.filter(Char::isDigit) },
              label = { Text("Days") },
              enabled = !itemIsPermanent,
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(0.7f)
            )
          }
          if (itemMediaUrl.isNotBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              com.example.ui.components.LivoMediaImage(
                model = itemMediaUrl,
                contentDescription = "VIP item preview",
                modifier = Modifier.size(48.dp)
              )
              Text("Asset Preview Ready", color = EnterpriseColors.Emerald, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
          }
          Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Checkbox(checked = itemIsPermanent, onCheckedChange = { itemIsPermanent = it })
              Text("Permanent", color = EnterpriseColors.TextMain, fontSize = 11.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              Checkbox(checked = itemIsAvailable, onCheckedChange = { itemIsAvailable = it })
              Text("Available", color = EnterpriseColors.TextMain, fontSize = 11.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              Checkbox(checked = itemIsGiftable, onCheckedChange = { itemIsGiftable = it })
              Text("Giftable", color = EnterpriseColors.TextMain, fontSize = 11.sp)
            }
          }
          Button(
            onClick = {
              if (itemName.isBlank()) {
                Toast.makeText(context, "Enter an item name", Toast.LENGTH_SHORT).show()
                return@Button
              }
              val cfg = VipCustomItemConfig(
                name = itemName.trim(),
                category = itemCategory,
                vipLevel = itemTier,
                mediaUrl = itemMediaUrl.trim(),
                audioUrl = itemAudioUrl.trim(),
                isPermanent = itemIsPermanent,
                durationDays = itemDurationText.toIntOrNull()?.coerceAtLeast(1) ?: 30,
                priceCoins = itemPriceText.toLongOrNull() ?: 0L,
                isAvailable = itemIsAvailable,
                isGiftable = itemIsGiftable
              )
              repository.vip.entitlements.saveCustomItem(cfg)
              Toast.makeText(context, "Saved VIP Item: ${cfg.name}", Toast.LENGTH_SHORT).show()
              itemName = ""
              itemMediaUrl = ""
              itemAudioUrl = ""
            },
            colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("admin_vip_save_item_button")
          ) {
            Text("Save VIP Item", fontWeight = FontWeight.Bold, fontSize = 12.sp)
          }

          // Revoke individual item by ID from Target MILO ID
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
              value = revokeItemIdText,
              onValueChange = { revokeItemIdText = it },
              label = { Text("Item ID to revoke") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            Button(
              onClick = {
                val uid = targetLivoText.toLongOrNull() ?: return@Button
                if (revokeItemIdText.isBlank()) return@Button
                scope.launch {
                  val res = repository.vip.adminRevokeVipItem(uid, revokeItemIdText.trim(), reasonText)
                  Toast.makeText(context, res.fold({ "Revoked item" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                }
              },
              colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Crimson),
              modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) { Text("Revoke Item", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
          }
        }
      }
    }

    if (customItems.isNotEmpty()) {
      item { Text("Custom VIP Items (${customItems.size})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
      items(customItems, key = { it.itemId }) { ci ->
        Surface(shape = RoundedCornerShape(10.dp), color = EnterpriseColors.SurfaceCard, modifier = Modifier.fillMaxWidth()) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(10.dp).fillMaxWidth()
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("VIP${ci.vipLevel} • ${ci.name}", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              Text(
                "${ci.category.removePrefix("VIP_")} • ${if (ci.isPermanent) "Permanent" else "${ci.durationDays}d"} • ${if (ci.isAvailable) "Available" else "Hidden"} • ${if (ci.isGiftable) "Giftable" else "No Gift"}",
                color = EnterpriseColors.TextMuted,
                fontSize = 10.sp
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              OutlinedButton(
                onClick = {
                  val uid = targetLivoText.toLongOrNull()
                  if (uid == null) {
                    Toast.makeText(context, "Enter Target MILO ID above first", Toast.LENGTH_SHORT).show()
                    return@OutlinedButton
                  }
                  scope.launch {
                    val res = repository.vip.adminGrantCustomItemToUser(uid, ci)
                    Toast.makeText(context, res.fold({ "Granted ${ci.name} to $uid" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                  }
                },
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
              ) { Text("Grant", fontSize = 10.5.sp, color = EnterpriseColors.Emerald) }
              TextButton(
                onClick = { repository.vip.entitlements.deleteCustomItem(ci.itemId) },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
              ) { Text("Remove", fontSize = 10.5.sp, color = EnterpriseColors.Crimson) }
            }
          }
        }
      }
    }

    if (allVipTxs.isNotEmpty()) {
      item { Text("Purchase & Gift History (${allVipTxs.size})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
      items(allVipTxs.take(25), key = { it.id }) { tx ->
        Surface(shape = RoundedCornerShape(8.dp), color = EnterpriseColors.SurfaceCard, modifier = Modifier.fillMaxWidth()) {
          Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(9.dp).fillMaxWidth()
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("ID ${tx.userLivoId} • VIP${tx.vipLevel} (${tx.actionType})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 11.sp)
              Text(tx.notes.ifBlank { "${tx.durationDays} days" }, color = EnterpriseColors.TextMuted, fontSize = 9.5.sp, maxLines = 1)
            }
            Text(
              text = if (tx.netCoinsCharged > 0L) "${formatCompactNumber(tx.netCoinsCharged)} Coins" else "Grant/Gift",
              color = EnterpriseColors.GoldBright,
              fontSize = 10.5.sp,
              fontWeight = FontWeight.Bold
            )
          }
        }
      }
    }

    if (adminLogs.isNotEmpty()) {
      item { Text("VIP Audit Logs", color = EnterpriseColors.TextMuted, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
      items(adminLogs.take(10), key = { it.id }) { log ->
        Surface(shape = RoundedCornerShape(8.dp), color = EnterpriseColors.SurfaceCard, modifier = Modifier.fillMaxWidth()) {
          Column(modifier = Modifier.padding(8.dp)) {
            Text("${log.action} • ${log.adminName}", color = EnterpriseColors.GoldBright, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text("${log.previousValue} -> ${log.newValue} (${log.reason})", color = EnterpriseColors.TextMuted, fontSize = 10.sp)
          }
        }
      }
    }
  }

  editingConfig?.let { cfg ->
    var nameInput by remember(cfg) { mutableStateOf(cfg.name) }
    var tagInput by remember(cfg) { mutableStateOf(cfg.tagLabel) }
    var priceInput by remember(cfg) { mutableStateOf(cfg.base30DayCoins.toString()) }
    var perksInput by remember(cfg) { mutableStateOf(cfg.benefitsSummary) }
    AlertDialog(
      onDismissRequest = { editingConfig = null },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Edit VIP ${cfg.level} Tier", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = nameInput, onValueChange = { nameInput = it }, label = { Text("Tier Name") }, colors = enterpriseTextFieldColors())
          OutlinedTextField(value = tagInput, onValueChange = { tagInput = it }, label = { Text("Tag Label") }, colors = enterpriseTextFieldColors())
          OutlinedTextField(value = priceInput, onValueChange = { priceInput = it.filter(Char::isDigit) }, label = { Text("30-Day Coins Price") }, colors = enterpriseTextFieldColors())
          OutlinedTextField(value = perksInput, onValueChange = { perksInput = it }, label = { Text("Benefits Summary") }, colors = enterpriseTextFieldColors(), maxLines = 3)
        }
      },
      confirmButton = {
        Button(
          onClick = {
            scope.launch {
              val price = priceInput.toLongOrNull() ?: cfg.base30DayCoins
              val res = repository.vip.adminUpdateVipConfig(cfg.level, nameInput, tagInput, price, perksInput)
              Toast.makeText(context, res.fold({ "Saved VIP ${cfg.level}" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              editingConfig = null
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black)
        ) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { editingConfig = null }) { Text("Cancel", color = EnterpriseColors.TextMuted) } }
    )
  }
}

@Composable
fun CpConfigAdminView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val configs by repository.cp.observeCpLevelConfigs().collectAsState(initial = emptyList())
  val sysConfig by repository.cp.observeCpSystemConfig().collectAsState(initial = CpSystemConfigEntity())
  val logs by repository.cp.observeCpAdminLogs().collectAsState(initial = emptyList())
  val giftTxs by repository.observeAllGiftTransactions().collectAsState(initial = emptyList())

  var isCpEnabled by remember(sysConfig) { mutableStateOf(sysConfig.isCpEnabled) }
  var coinsPerCpStr by remember(sysConfig) { mutableStateOf(sysConfig.coinsPerCpPoint.toString()) }
  var luckyMultStr by remember(sysConfig) { mutableStateOf(sysConfig.luckyGiftCpMultiplier.toString()) }
  var countSelfGifts by remember(sysConfig) { mutableStateOf(sysConfig.countSelfGifts) }
  var reverseOnRefund by remember(sysConfig) { mutableStateOf(sysConfig.reverseCpOnRefund) }
  var lv10Frame by remember(sysConfig) { mutableStateOf(sysConfig.level10FrameEnabled) }
  var lv10Entrance by remember(sysConfig) { mutableStateOf(sysConfig.level10EntranceEffectEnabled) }

  var livoIdText by remember { mutableStateOf("") }
  var deltaText by remember { mutableStateOf("") }
  var reasonText by remember { mutableStateOf("") }
  var editingLevel by remember { mutableStateOf<CpLevelConfigEntity?>(null) }
  var cpStudioMode by remember { mutableStateOf(0) } // 0: Rules & Levels, 1: CP Card Studio (10 Sections)

  Column(modifier = Modifier.fillMaxSize()) {
    TabRow(
      selectedTabIndex = cpStudioMode,
      containerColor = EnterpriseColors.SurfaceSidebar,
      contentColor = EnterpriseColors.GoldBright
    ) {
      Tab(
        selected = cpStudioMode == 0,
        onClick = { cpStudioMode = 0 },
        text = { Text("CP Rules & Levels", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
        modifier = Modifier.testTag("cp_admin_mode_rules")
      )
      Tab(
        selected = cpStudioMode == 1,
        onClick = { cpStudioMode = 1 },
        text = { Text("CP Card Studio (10)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
        modifier = Modifier.testTag("cp_admin_mode_studio")
      )
    }

    if (cpStudioMode == 1) {
      LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
      ) {
        item {
          OfficialCpStudioView(repository = repository)
        }
      }
    } else {

  LazyColumn(
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(1.dp, EnterpriseColors.GoldBorder),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("CP System Master Rules (Max Level 3)", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          AdminSwitchRow("Enable CP Level System", isCpEnabled) { isCpEnabled = it }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = coinsPerCpStr,
              onValueChange = { coinsPerCpStr = it.filter(Char::isDigit) },
              label = { Text("Coins / 1 CP") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = luckyMultStr,
              onValueChange = { luckyMultStr = it.filter { c -> c.isDigit() || c == '.' } },
              label = { Text("Lucky Multiplier") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
          }
          AdminSwitchRow("Count Self-Gifts Toward CP", countSelfGifts) { countSelfGifts = it }
          AdminSwitchRow("Reverse CP on Gift Refund", reverseOnRefund) { reverseOnRefund = it }
          AdminSwitchRow("CP Level 3 Torrid Love Frame", lv10Frame) { lv10Frame = it }
          AdminSwitchRow("CP Level 3 Entrance Spotlight", lv10Entrance) { lv10Entrance = it }
          Button(
            onClick = {
              scope.launch {
                val updated = sysConfig.copy(
                  isCpEnabled = isCpEnabled,
                  coinsPerCpPoint = (coinsPerCpStr.toLongOrNull() ?: 1L).coerceAtLeast(1L),
                  luckyGiftCpMultiplier = (luckyMultStr.toDoubleOrNull() ?: 1.0).coerceIn(0.1, 10.0),
                  countSelfGifts = countSelfGifts,
                  reverseCpOnRefund = reverseOnRefund,
                  level10FrameEnabled = lv10Frame,
                  level10EntranceEffectEnabled = lv10Entrance
                )
                val res = repository.cp.officialUpdateCpSystemConfig(updated)
                Toast.makeText(context, res.fold({ "CP system rules saved" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_cp_save_system_button")
          ) { Text("Save CP System Configuration", fontWeight = FontWeight.Bold) }
        }
      }
    }

    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(1.dp, EnterpriseColors.Sky.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Manual Charm Power (CP) Adjustment", color = EnterpriseColors.Sky, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = livoIdText,
              onValueChange = { livoIdText = it.filter(Char::isDigit) },
              label = { Text("User MILO ID") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("admin_cp_livo_input")
            )
            OutlinedTextField(
              value = deltaText,
              onValueChange = { deltaText = it.filter { c -> c.isDigit() || c == '-' } },
              label = { Text("+/- CP") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(0.75f)
            )
          }
          OutlinedTextField(
            value = reasonText,
            onValueChange = { reasonText = it },
            label = { Text("Adjustment Reason (Logged)") },
            colors = enterpriseTextFieldColors(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          Button(
            onClick = {
              val id = livoIdText.toLongOrNull() ?: return@Button
              val delta = deltaText.toLongOrNull() ?: return@Button
              scope.launch {
                val res = repository.cp.adminAdjustUserCp(id, delta, reasonText)
                Toast.makeText(context, res.fold({ "Updated CP Lv.${it.cpLevel} (${it.totalCpPoints})" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Sky, contentColor = Color.Black),
            modifier = Modifier.fillMaxWidth().testTag("admin_cp_adjust_button")
          ) { Text("Apply CP Adjustment", fontWeight = FontWeight.Bold) }
        }
      }
    }

    item { Text("CP Level 1–3 Thresholds", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
    items(configs.filter { it.level in 1..CpCatalog.MAX_LEVEL }, key = { it.level }) { cfg ->
      Card(
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(0.8.dp, Color(cfg.badgeColorHex).copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.padding(12.dp).fillMaxWidth()
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("${cfg.badgeEmoji} Lv.${cfg.level} ${cfg.title}", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text("Threshold: ${formatCompactNumber(cfg.minCpThreshold)} CP", color = EnterpriseColors.GoldBright, fontSize = 11.sp)
            Text(cfg.perksDescription, color = EnterpriseColors.TextMuted, fontSize = 10.sp)
          }
          OutlinedButton(onClick = { editingLevel = cfg }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
            Text("Edit", fontSize = 11.sp, color = EnterpriseColors.Sky)
          }
        }
      }
    }

    if (giftTxs.isNotEmpty()) {
      item { Text("Gift Refunds & Automatic CP Reversal (${giftTxs.take(12).size})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
      items(giftTxs.take(12), key = { it.transactionId }) { tx ->
        val isRefunded = tx.status == "REFUNDED"
        Surface(shape = RoundedCornerShape(10.dp), color = EnterpriseColors.SurfaceCard, modifier = Modifier.fillMaxWidth()) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(10.dp)
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("${tx.giftName} x${tx.count} (${formatCompactNumber(tx.totalCoins)} 🪙)", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              Text("${tx.senderName} -> ${tx.receiverName} • ${tx.status}", color = if (isRefunded) EnterpriseColors.Crimson else EnterpriseColors.TextMuted, fontSize = 10.sp)
            }
            if (!isRefunded) {
              OutlinedButton(
                onClick = {
                  scope.launch {
                    val res = repository.refundGiftTransaction(tx.transactionId, "Official refund & CP reversal")
                    Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                  }
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
              ) { Text("Refund & Reverse", fontSize = 10.sp, color = EnterpriseColors.Crimson) }
            }
          }
        }
      }
    }

    if (logs.isNotEmpty()) {
      item { Text("CP Audit Logs", color = EnterpriseColors.TextMuted, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
      items(logs.take(10), key = { it.id }) { log ->
        Surface(shape = RoundedCornerShape(8.dp), color = EnterpriseColors.SurfaceCard, modifier = Modifier.fillMaxWidth()) {
          Column(modifier = Modifier.padding(8.dp)) {
            Text("${log.action} • ${log.adminName} (${log.adminRole})", color = EnterpriseColors.Sky, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text("${log.previousValue} -> ${log.newValue} (${log.reason})", color = EnterpriseColors.TextMuted, fontSize = 10.sp)
          }
        }
      }
    }
    }
  }

  editingLevel?.let { cfg ->
    var titleInput by remember(cfg) { mutableStateOf(cfg.title) }
    var thresholdInput by remember(cfg) { mutableStateOf(cfg.minCpThreshold.toString()) }
    var perksInput by remember(cfg) { mutableStateOf(cfg.perksDescription) }
    AlertDialog(
      onDismissRequest = { editingLevel = null },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Edit CP Level ${cfg.level}", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = titleInput, onValueChange = { titleInput = it }, label = { Text("Title") }, colors = enterpriseTextFieldColors())
          OutlinedTextField(value = thresholdInput, onValueChange = { thresholdInput = it.filter(Char::isDigit) }, label = { Text("Min CP Threshold") }, colors = enterpriseTextFieldColors())
          OutlinedTextField(value = perksInput, onValueChange = { perksInput = it }, label = { Text("Perks Description") }, colors = enterpriseTextFieldColors())
        }
      },
      confirmButton = {
        Button(
          onClick = {
            scope.launch {
              val th = thresholdInput.toLongOrNull() ?: cfg.minCpThreshold
              val res = repository.cp.adminUpdateCpConfig(cfg.level, titleInput, th, perksInput)
              Toast.makeText(context, res.fold({ "Updated CP Lv.${cfg.level}" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              editingLevel = null
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Sky, contentColor = Color.Black)
        ) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { editingLevel = null }) { Text("Cancel", color = EnterpriseColors.TextMuted) } }
    )
  }
  }
}

@Composable
fun ResellerDirectoryManageDialog(
  isSuperResellerTier: Boolean,
  resellers: List<ResellerProfileEntity>,
  panels: List<EnterprisePanelEntity>,
  repository: LivoRepository,
  onDismiss: () -> Unit,
  onMutated: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var query by remember { mutableStateOf("") }
  var allocTargetUserId by remember { mutableStateOf<String?>(null) }
  var allocAmountText by remember { mutableStateOf("") }

  val filtered = resellers.filter {
    it.isSuperReseller == isSuperResellerTier &&
      (query.isBlank() || it.userLivoId.toString().contains(query.trim()) || it.name.contains(query.trim(), true))
  }
  val panelById = panels.associateBy { it.panelId }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = EnterpriseColors.SurfaceCard,
    title = {
      Text(
        text = if (isSuperResellerTier) "Manage Super Coin Resellers (${filtered.size})" else "Manage Coin Resellers (${filtered.size})",
        color = EnterpriseColors.GoldBright,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 420.dp)) {
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          label = { Text("Search MILO ID or Name") },
          colors = enterpriseTextFieldColors(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          if (filtered.isEmpty()) {
            item { Text("No resellers in this tier yet.", color = EnterpriseColors.TextMuted, fontSize = 12.sp) }
          }
          items(filtered, key = { it.resellerId }) { r ->
            val pnl = panelById[r.panelId]
            Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFF0A1022), border = BorderStroke(0.7.dp, EnterpriseColors.BorderSubtle)) {
              Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${r.name} (MILO ${r.userLivoId})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                Text("Stock: ${formatCompactNumber(r.availableCoinInventory)} • Sold: ${formatCompactNumber(r.totalDistributedCoins)}", color = EnterpriseColors.GoldBright, fontSize = 11.sp)
                Text("Status: ${pnl?.status ?: r.status} • Panel: ${r.panelId}", color = EnterpriseColors.TextMuted, fontSize = 10.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  Button(
                    onClick = { allocTargetUserId = r.userId },
                    colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Sky, contentColor = Color.Black),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.weight(1f)
                  ) { Text("Allocate", fontSize = 10.5.sp, fontWeight = FontWeight.Bold) }

                  OutlinedButton(
                    onClick = {
                      scope.launch {
                        val res = repository.enterprise.extendPanelExpiry(r.panelId, 30)
                        Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                        onMutated()
                      }
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.weight(0.7f)
                  ) { Text("+30d", fontSize = 10.5.sp, color = EnterpriseColors.GoldBright) }

                  OutlinedButton(
                    onClick = {
                      scope.launch {
                        val next = if ((pnl?.status ?: r.status) == "ACTIVE") "SUSPENDED" else "ACTIVE"
                        val res = repository.enterprise.updatePanelStatus(r.panelId, next, "Official Reseller status change")
                        Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                        onMutated()
                      }
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.weight(0.8f)
                  ) { Text(if ((pnl?.status ?: r.status) == "ACTIVE") "Suspend" else "Restore", fontSize = 10.5.sp) }
                }
              }
            }
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = EnterpriseColors.TextMuted) } }
  )

  if (allocTargetUserId != null) {
    AlertDialog(
      onDismissRequest = { allocTargetUserId = null },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Allocate Coin Stock", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold) },
      text = {
        OutlinedTextField(
          value = allocAmountText,
          onValueChange = { allocAmountText = it.filter(Char::isDigit) },
          label = { Text("Coins to Allocate") },
          colors = enterpriseTextFieldColors()
        )
      },
      confirmButton = {
        Button(
          onClick = {
            val amt = allocAmountText.toLongOrNull() ?: return@Button
            val targetId = allocTargetUserId ?: return@Button
            scope.launch {
              val res = repository.enterprise.allocateInventoryToReseller(targetId, amt, "Official allocation")
              Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              allocTargetUserId = null
              allocAmountText = ""
              onMutated()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black)
        ) { Text("Send Stock") }
      },
      dismissButton = { TextButton(onClick = { allocTargetUserId = null }) { Text("Cancel") } }
    )
  }
}
