package com.example.ui.screens.admin

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.audio.EffectAudioPlayerManager
import com.example.data.model.*
import com.example.data.remote.cloud.LivoCloudMediaManager
import com.example.data.repository.EffectManagementRepository
import com.example.data.repository.LivoRepository
import com.example.ui.components.AnimatedCosmeticImage
import com.example.ui.screens.enterprise.EnterpriseColors
import com.example.ui.screens.enterprise.enterpriseTextFieldColors
import com.example.ui.screens.enterprise.formatCompactNumber
import com.example.ui.screens.enterprise.formatEnterpriseDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@Composable
fun OfficialGiftAdminView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val gifts by repository.giftEngine.observeAllGifts().collectAsState(initial = emptyList())
  val categories by repository.giftEngine.observeCategories().collectAsState(initial = emptyList())
  val settings by repository.giftEngine.observeGiftSettings().collectAsState(initial = GiftSystemSettingsEntity())
  val panelPermissions by repository.giftEngine.observePanelPermissions().collectAsState(initial = emptyList())
  val priceLogs by repository.giftEngine.observePriceLogs().collectAsState(initial = emptyList())
  val distributions by repository.giftEngine.observeDistributions().collectAsState(initial = emptyList())

  var subTab by remember { mutableStateOf(0) } // 0: Catalog, 1: Free/Event, 2: Locations & Settings, 3: Categories & Logs, 4: 12 Panels
  var searchQuery by remember { mutableStateOf("") }
  var statusFilter by remember { mutableStateOf("ALL") }
  var sectionFilter by remember { mutableStateOf("ALL") }
  var editingGift by remember { mutableStateOf<DynamicGiftEntity?>(null) }
  var showCreateDialog by remember { mutableStateOf(false) }
  var isGridView by remember { mutableStateOf(true) }

  LaunchedEffect(Unit) {
    runCatching { repository.giftEngine.ensureBundledVideoGiftsPresent() }
  }

  Column(modifier = Modifier.fillMaxSize()) {
    ScrollableTabRow(
      selectedTabIndex = subTab,
      containerColor = EnterpriseColors.SurfaceSidebar,
      contentColor = EnterpriseColors.GoldBright,
      edgePadding = 10.dp
    ) {
      listOf("Catalog (${gifts.size})", "Free / Event", "Settings & 5 Spots", "Categories & Audit", "12-Panel Perms", "Gift Display Settings").forEachIndexed { idx, lbl ->
        Tab(
          selected = subTab == idx,
          onClick = { subTab = idx },
          text = { Text(lbl, fontSize = 11.sp) },
          modifier = Modifier.testTag("gift_admin_tab_$idx")
        )
      }
    }

    when (subTab) {
      0 -> {
        val filtered = remember(gifts, searchQuery, statusFilter, sectionFilter) {
          gifts.filter { g ->
            (statusFilter == "ALL" || g.status == statusFilter) &&
              (sectionFilter == "ALL" || GiftSection.normalize(g.section) == sectionFilter) &&
              (searchQuery.isBlank() || g.name.contains(searchQuery.trim(), true) || g.categoryName.contains(searchQuery.trim(), true))
          }
        }
        LazyColumn(
          contentPadding = PaddingValues(14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxSize()
        ) {
          item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search gifts...", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                colors = enterpriseTextFieldColors(),
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("gift_admin_search_input")
              )
              IconButton(
                onClick = { isGridView = !isGridView },
                modifier = Modifier.size(48.dp).testTag("gift_admin_view_toggle")
              ) {
                Icon(
                  imageVector = if (isGridView) Icons.Default.ViewList else Icons.Default.GridView,
                  contentDescription = if (isGridView) "Switch to List View" else "Switch to 4x4 Grid View",
                  tint = EnterpriseColors.GoldBright
                )
              }
              Button(
                onClick = { showCreateDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
                modifier = Modifier.height(48.dp).testTag("gift_admin_create_button")
              ) {
                Icon(Icons.Default.Add, contentDescription = "Create Gift", modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("New", fontWeight = FontWeight.Bold, fontSize = 12.sp)
              }
            }
          }
          item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(listOf("ALL", "PUBLISHED", "DRAFT", "DISABLED")) { st ->
                FilterChip(
                  selected = statusFilter == st,
                  onClick = { statusFilter = st },
                  label = { Text(st, fontSize = 10.5.sp) }
                )
              }
            }
          }
          item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              item {
                FilterChip(
                  selected = sectionFilter == "ALL",
                  onClick = { sectionFilter = "ALL" },
                  label = { Text("All Sections", fontSize = 10.5.sp) },
                  modifier = Modifier.testTag("gift_admin_section_filter_all")
                )
              }
              items(GiftSection.options, key = { it.first }) { (key, label) ->
                FilterChip(
                  selected = sectionFilter == key,
                  onClick = { sectionFilter = key },
                  label = { Text(label, fontSize = 10.5.sp) },
                  modifier = Modifier.testTag("gift_admin_section_filter_$key")
                )
              }
            }
          }
          if (isGridView) {
            items(filtered.chunked(4), key = { row -> "gift_grid_row_${row.first().id}" }) { rowGifts ->
              Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                rowGifts.forEach { gift ->
                  val stColor = when (gift.status) {
                    "PUBLISHED" -> EnterpriseColors.Emerald
                    "DRAFT" -> EnterpriseColors.GoldBright
                    else -> EnterpriseColors.Crimson
                  }
                  Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
                    border = BorderStroke(0.8.dp, stColor.copy(alpha = 0.5f)),
                    onClick = { editingGift = gift },
                    modifier = Modifier
                      .weight(1f)
                      .testTag("gift_admin_grid_edit_${gift.id}")
                  ) {
                    Column(
                      horizontalAlignment = Alignment.CenterHorizontally,
                      modifier = Modifier.fillMaxWidth().padding(6.dp),
                      verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                      Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                          .fillMaxWidth()
                          .aspectRatio(1f)
                          .clip(RoundedCornerShape(8.dp))
                          .background(Color(0x22FFFFFF))
                      ) {
                        if (gift.iconUrl.isNotBlank()) {
                          AnimatedCosmeticImage(
                            mediaUrl = gift.iconUrl,
                            contentDescription = gift.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(4.dp)
                          )
                        } else {
                          Text(gift.iconEmoji.ifBlank { "🎁" }, fontSize = 26.sp)
                        }
                      }
                      Text(
                        gift.name,
                        color = EnterpriseColors.TextMain,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                      Text(
                        "🪙 ${formatCompactNumber(gift.coinPrice)}",
                        color = EnterpriseColors.GoldBright,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                      )
                      Text(
                        "Tap Edit",
                        color = EnterpriseColors.Sky,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold
                      )
                    }
                  }
                }
                repeat(4 - rowGifts.size) { Spacer(modifier = Modifier.weight(1f)) }
              }
            }
          } else {
            items(filtered, key = { it.id }) { gift ->
              val stColor = when (gift.status) {
                "PUBLISHED" -> EnterpriseColors.Emerald
                "DRAFT" -> EnterpriseColors.GoldBright
                else -> EnterpriseColors.Crimson
              }
            val secKey = GiftSection.normalize(gift.section)
            val secLabel = GiftSection.shortLabel(secKey)
            val secColor = when (secKey) {
              GiftSection.LUCKY -> EnterpriseColors.Emerald
              GiftSection.CP -> Color(0xFFF472B6)
              GiftSection.CUSTOM -> EnterpriseColors.Sky
              GiftSection.FLAG -> EnterpriseColors.GoldBright
              else -> EnterpriseColors.TextMuted
            }
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
              border = BorderStroke(0.8.dp, stColor.copy(alpha = 0.45f)),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    if (gift.iconUrl.isNotBlank()) {
                      AnimatedCosmeticImage(
                        mediaUrl = gift.iconUrl,
                        contentDescription = gift.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(38.dp)
                      )
                    } else {
                      Text(gift.iconEmoji.ifBlank { "🎁" }, fontSize = 26.sp)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                      Text(gift.name, color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                      Text("${gift.categoryName} • ${gift.giftType} • ${gift.animationType} (${gift.animationDurationSec}s)", color = EnterpriseColors.TextMuted, fontSize = 10.5.sp)
                      Text("🪙 ${formatCompactNumber(gift.coinPrice)} • CP +${gift.charmPoints} • XP +${gift.senderXpReward}", color = EnterpriseColors.GoldBright, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                  }
                  Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(shape = RoundedCornerShape(6.dp), color = stColor.copy(alpha = 0.18f)) {
                      Text(gift.status, color = stColor, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                      if (gift.videoUrl.isNotBlank()) {
                        Surface(shape = RoundedCornerShape(6.dp), color = EnterpriseColors.Sky.copy(alpha = 0.18f)) {
                          Text("MP4", color = EnterpriseColors.Sky, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                        }
                      }
                      Surface(shape = RoundedCornerShape(6.dp), color = secColor.copy(alpha = 0.18f)) {
                        Text(secLabel, color = secColor, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp))
                      }
                    }
                  }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  OutlinedButton(
                    onClick = { editingGift = gift },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("gift_admin_edit_${gift.id}")
                  ) { Text("Edit", fontSize = 11.sp, color = EnterpriseColors.Sky) }
                  OutlinedButton(
                    onClick = {
                      val nextStatus = if (gift.status == "PUBLISHED") "DISABLED" else "PUBLISHED"
                      scope.launch {
                        val res = repository.giftEngine.toggleGiftStatus(gift.id, nextStatus)
                        Toast.makeText(context, res.fold({ "${it.name} -> ${it.status}" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                      }
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("gift_admin_toggle_${gift.id}")
                  ) {
                    Text(if (gift.status == "PUBLISHED") "Disable" else "Publish", fontSize = 11.sp, color = EnterpriseColors.GoldBright)
                  }
                  OutlinedButton(
                    onClick = {
                      scope.launch {
                        val res = repository.giftEngine.deleteGift(gift.id)
                        Toast.makeText(context, res.fold({ "Deleted ${gift.name}" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                      }
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.weight(0.8f).heightIn(min = 48.dp).testTag("gift_admin_delete_${gift.id}")
                  ) { Text("Delete", fontSize = 11.sp, color = EnterpriseColors.Crimson) }
                }
              }
            }
          }
          }
        }
      }

      1 -> GiftFreeDistributionTab(repository = repository, gifts = gifts, distributions = distributions)
      2 -> GiftGlobalSettingsTab(repository = repository, settings = settings)
      3 -> GiftCategoriesAndLogsTab(repository = repository, categories = categories, priceLogs = priceLogs)
      4 -> GiftPanelPermissionsTab(repository = repository, permissions = panelPermissions)
      else -> LuckyGiftDisplaySettingsTab(repository = repository, gifts = gifts)
    }
  }

  if (showCreateDialog) {
    GiftEditorDialog(
      initial = null,
      categories = categories,
      repository = repository,
      onDismiss = { showCreateDialog = false },
      onSave = { gift, reason ->
        val res = repository.giftEngine.createOrUpdateGift(gift, reason)
        Toast.makeText(context, res.fold({ "Saved ${it.name}" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
        if (res.isSuccess) showCreateDialog = false
        res
      }
    )
  }

  editingGift?.let { existing ->
    GiftEditorDialog(
      initial = existing,
      categories = categories,
      repository = repository,
      onDismiss = { editingGift = null },
      onSave = { gift, reason ->
        val res = repository.giftEngine.createOrUpdateGift(gift, reason)
        Toast.makeText(context, res.fold({ "Updated ${it.name}" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
        if (res.isSuccess) editingGift = null
        res
      }
    )
  }
}

@Composable
private fun GiftFreeDistributionTab(
  repository: LivoRepository,
  gifts: List<DynamicGiftEntity>,
  distributions: List<GiftDistributionEntity>
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var livoIdInput by remember { mutableStateOf("") }
  var selectedGiftId by remember(gifts) { mutableStateOf(gifts.firstOrNull()?.id.orEmpty()) }
  var quantityInput by remember { mutableStateOf("1") }
  var distType by remember { mutableStateOf("FREE_ADMIN") }
  var reasonInput by remember { mutableStateOf("") }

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
          Text("Send Free / Event Gift by MILO ID", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = livoIdInput,
              onValueChange = { livoIdInput = it.filter(Char::isDigit) },
              label = { Text("Target MILO ID") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("gift_dist_livo_input")
            )
            OutlinedTextField(
              value = quantityInput,
              onValueChange = { quantityInput = it.filter(Char::isDigit) },
              label = { Text("Qty") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(0.55f)
            )
          }
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf("FREE_ADMIN", "EVENT_GIFT", "TEST_GIFT")) { dt ->
              FilterChip(selected = distType == dt, onClick = { distType = dt }, label = { Text(dt, fontSize = 10.sp) })
            }
          }
          Text("Select Gift:", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(gifts.take(25), key = { it.id }) { g ->
              FilterChip(
                selected = selectedGiftId == g.id,
                onClick = { selectedGiftId = g.id },
                label = {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (g.iconUrl.isNotBlank()) {
                      AnimatedCosmeticImage(
                        mediaUrl = g.iconUrl,
                        contentDescription = g.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(18.dp)
                      )
                    } else {
                      Text(g.iconEmoji.ifBlank { "🎁" }, fontSize = 12.sp)
                    }
                    Text(g.name, fontSize = 10.5.sp)
                  }
                }
              )
            }
          }
          OutlinedTextField(
            value = reasonInput,
            onValueChange = { reasonInput = it },
            label = { Text("Grant Reason (Logged)") },
            colors = enterpriseTextFieldColors(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          Button(
            onClick = {
              val uid = livoIdInput.toLongOrNull()
              val qty = quantityInput.toIntOrNull() ?: 1
              if (uid == null || selectedGiftId.isBlank()) {
                Toast.makeText(context, "Enter MILO ID and select a gift", Toast.LENGTH_SHORT).show()
                return@Button
              }
              scope.launch {
                val res = repository.giftEngine.adminDistributeFreeGift(uid, selectedGiftId, qty, distType, reasonInput)
                Toast.makeText(context, res.fold({ "Delivered ${it.quantity}x ${it.giftName} to ${it.targetUserName}" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("gift_dist_submit_button")
          ) { Text("Deliver Gift", fontWeight = FontWeight.Bold) }
        }
      }
    }
    item { Text("Recent Free & Event Distributions (${distributions.size})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
    items(distributions.take(20), key = { it.id }) { d ->
      Surface(shape = RoundedCornerShape(10.dp), color = EnterpriseColors.SurfaceCard, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(10.dp)) {
          Text("${d.quantity}x ${d.giftName} -> ${d.targetUserName} (ID ${d.targetLivoId})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 12.sp)
          Text("By ${d.adminName} (${d.adminPanelType}) • ${d.distributionType} • ${d.reason}", color = EnterpriseColors.TextMuted, fontSize = 10.sp)
        }
      }
    }
  }
}

@Composable
private fun GiftGlobalSettingsTab(
  repository: LivoRepository,
  settings: GiftSystemSettingsEntity
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var state by remember(settings) { mutableStateOf(settings) }

  LazyColumn(
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(0.8.dp, EnterpriseColors.BorderSubtle),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Master Gift System Switches", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          AdminSwitchRow("Gift Store Enabled", state.isStoreEnabled) { state = state.copy(isStoreEnabled = it) }
          AdminSwitchRow("Gift Sending Enabled", state.isGiftSendingEnabled) { state = state.copy(isGiftSendingEnabled = it) }
          AdminSwitchRow("Live Animations Enabled", state.isGiftAnimationsEnabled) { state = state.copy(isGiftAnimationsEnabled = it) }
          AdminSwitchRow("Free Admin Distribution Enabled", state.isFreeGiftDistributionEnabled) { state = state.copy(isFreeGiftDistributionEnabled = it) }
          HorizontalDivider(color = EnterpriseColors.BorderSubtle)
          Text("5 Global Sending Locations", color = EnterpriseColors.Sky, fontWeight = FontWeight.Bold, fontSize = 13.sp)
          AdminSwitchRow("Voice Rooms", state.globalRoomGiftEnabled) { state = state.copy(globalRoomGiftEnabled = it) }
          AdminSwitchRow("Private Chat", state.globalChatGiftEnabled) { state = state.copy(globalChatGiftEnabled = it) }
          AdminSwitchRow("User Profile", state.globalProfileGiftEnabled) { state = state.copy(globalProfileGiftEnabled = it) }
          AdminSwitchRow("Moments & Reels", state.globalMomentsGiftEnabled) { state = state.copy(globalMomentsGiftEnabled = it) }
          AdminSwitchRow("Live Streams", state.globalLiveGiftEnabled) { state = state.copy(globalLiveGiftEnabled = it) }
          Button(
            onClick = {
              scope.launch {
                val res = repository.giftEngine.updateGlobalGiftSettings(state)
                Toast.makeText(context, res.fold({ "Gift settings saved" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("gift_settings_save_button")
          ) { Text("Save Gift System Settings", fontWeight = FontWeight.Bold) }
        }
      }
    }
  }
}

@Composable
private fun GiftCategoriesAndLogsTab(
  repository: LivoRepository,
  categories: List<GiftCategoryEntity>,
  priceLogs: List<GiftPriceLogEntity>
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var newCatName by remember { mutableStateOf("") }
  var newCatEmoji by remember { mutableStateOf("🎁") }

  LazyColumn(
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    item {
      Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Add Gift Category", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = newCatEmoji, onValueChange = { newCatEmoji = it }, label = { Text("Emoji") }, colors = enterpriseTextFieldColors(), singleLine = true, modifier = Modifier.width(80.dp))
            OutlinedTextField(value = newCatName, onValueChange = { newCatName = it }, label = { Text("Category Name") }, colors = enterpriseTextFieldColors(), singleLine = true, modifier = Modifier.weight(1f))
          }
          Button(
            onClick = {
              if (newCatName.isBlank()) return@Button
              scope.launch {
                val cat = GiftCategoryEntity(
                  id = "cat_${newCatName.trim().lowercase().replace(" ", "_")}_${UUID.randomUUID().toString().take(4)}",
                  name = newCatName.trim(),
                  iconEmoji = newCatEmoji.ifBlank { "🎁" },
                  sortOrder = categories.size + 1
                )
                val res = repository.giftEngine.upsertCategory(cat)
                Toast.makeText(context, res.fold({ "Added ${it.name}" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                if (res.isSuccess) newCatName = ""
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Sky, contentColor = Color.Black),
            modifier = Modifier.fillMaxWidth().height(48.dp)
          ) { Text("Save Category", fontWeight = FontWeight.Bold) }
        }
      }
    }
    items(categories, key = { it.id }) { cat ->
      Surface(shape = RoundedCornerShape(10.dp), color = EnterpriseColors.SurfaceCard, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.padding(10.dp)) {
          Text("${cat.iconEmoji} ${cat.name} (${if (cat.isEnabled) "Active" else "Hidden"})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
          Row {
            TextButton(onClick = {
              scope.launch { repository.giftEngine.upsertCategory(cat.copy(isEnabled = !cat.isEnabled)) }
            }) { Text(if (cat.isEnabled) "Hide" else "Show", fontSize = 11.sp, color = EnterpriseColors.GoldBright) }
            TextButton(onClick = {
              scope.launch { repository.giftEngine.deleteCategory(cat.id) }
            }) { Text("Delete", fontSize = 11.sp, color = EnterpriseColors.Crimson) }
          }
        }
      }
    }
    item { Text("Gift Price Audit Logs (${priceLogs.size})", color = EnterpriseColors.Sky, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
    items(priceLogs.take(25), key = { it.id }) { log ->
      Surface(shape = RoundedCornerShape(8.dp), color = EnterpriseColors.SurfaceCard, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(10.dp)) {
          Text("${log.giftName}: ${formatCompactNumber(log.oldPrice)} -> ${formatCompactNumber(log.newPrice)} 🪙", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 12.sp)
          Text("By ${log.adminName} • ${log.reason} • ${formatEnterpriseDate(log.timestamp)}", color = EnterpriseColors.TextMuted, fontSize = 10.sp)
        }
      }
    }
  }
}

@Composable
private fun GiftPanelPermissionsTab(
  repository: LivoRepository,
  permissions: List<GiftPanelPermissionEntity>
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  LazyColumn(
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    items(permissions, key = { it.panelType }) { perm ->
      Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(perm.panelType, color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
          AdminSwitchRow("Create / Edit Gifts", perm.canCreateGift) {
            scope.launch { repository.giftEngine.updatePanelGiftPermission(perm.copy(canCreateGift = it, canEditPrice = it, canPublishOrDisable = it)) }
          }
          AdminSwitchRow("Delete Gifts & Categories", perm.canDeleteGift) {
            scope.launch { repository.giftEngine.updatePanelGiftPermission(perm.copy(canDeleteGift = it, canManageCategories = it)) }
          }
          AdminSwitchRow("Send Free / Event Gifts", perm.canSendFreeGifts) {
            scope.launch {
              val res = repository.giftEngine.updatePanelGiftPermission(perm.copy(canSendFreeGifts = it, canSendEventGifts = it, maxDailyFreeCoinsLimit = if (it) 5_000_000L else 0L))
              Toast.makeText(context, res.fold({ "Updated ${perm.panelType}" }, { e -> e.message ?: "Error" }), Toast.LENGTH_SHORT).show()
            }
          }
          AdminSwitchRow("Toggle Global Locations", perm.canToggleLocations) {
            scope.launch { repository.giftEngine.updatePanelGiftPermission(perm.copy(canToggleLocations = it, canViewAnalytics = true)) }
          }
        }
      }
    }
  }
}

@Composable
private fun GiftEditorDialog(
  initial: DynamicGiftEntity?,
  categories: List<GiftCategoryEntity>,
  repository: LivoRepository,
  onDismiss: () -> Unit,
  onSave: suspend (DynamicGiftEntity, String) -> Result<DynamicGiftEntity>
) {
  var name by remember { mutableStateOf(initial?.name ?: "") }
  var description by remember { mutableStateOf(initial?.description ?: "") }
  var emoji by remember { mutableStateOf(initial?.iconEmoji ?: "🎁") }
  var selectedCatId by remember { mutableStateOf(initial?.categoryId ?: categories.firstOrNull()?.id ?: "cat_popular") }
  var giftType by remember { mutableStateOf(initial?.giftType ?: "NORMAL") }
  var section by remember { mutableStateOf(GiftSection.normalize(initial?.section)) }
  var priceStr by remember { mutableStateOf((initial?.coinPrice ?: 100L).toString()) }
  var diamondStr by remember { mutableStateOf((initial?.receiverDiamondReward ?: -1L).toString()) }
  var cpStr by remember { mutableStateOf((initial?.charmPoints ?: 100L).toString()) }
  var xpStr by remember { mutableStateOf((initial?.senderXpReward ?: 10L).toString()) }
  var animType by remember { mutableStateOf(initial?.animationType ?: "SPARKLE") }
  var durationStr by remember { mutableStateOf((initial?.animationDurationSec ?: 3).toString()) }
  var vipGateStr by remember { mutableStateOf((initial?.requiredVipLevel ?: 0).toString()) }
  var status by remember { mutableStateOf(initial?.status ?: "PUBLISHED") }
  var hasSound by remember { mutableStateOf(initial?.hasSoundEffect ?: true) }
  var showStore by remember { mutableStateOf(initial?.showInStore ?: true) }
  var allowRooms by remember { mutableStateOf(initial?.allowSendingInRooms ?: true) }
  var allowChat by remember { mutableStateOf(initial?.allowSendingInChat ?: true) }
  var allowProfile by remember { mutableStateOf(initial?.allowSendingInProfile ?: true) }
  var allowMoments by remember { mutableStateOf(initial?.allowSendingInMoments ?: true) }
  var allowLive by remember { mutableStateOf(initial?.allowSendingInLive ?: true) }
  var priceReason by remember { mutableStateOf("Official gift catalog update") }
  var iconUrl by remember { mutableStateOf(initial?.iconUrl ?: "") }
  var pendingIconUri by remember { mutableStateOf<Uri?>(null) }
  var pendingIconLabel by remember { mutableStateOf<String?>(null) }
  var videoUrl by remember { mutableStateOf(initial?.videoUrl ?: "") }
  var pendingVideoUri by remember { mutableStateOf<Uri?>(null) }
  var pendingVideoLabel by remember { mutableStateOf<String?>(null) }
  var mediaError by remember { mutableStateOf<String?>(null) }
  var isSaving by remember { mutableStateOf(false) }

  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val effectRepo = remember(context) { EffectManagementRepository.get(context) }
  val audioPlayer = remember(context) { EffectAudioPlayerManager.get(context) }
  val currentActor by repository.currentUser.collectAsState()
  val giftConfigsMap by effectRepo.giftConfigs.collectAsState()
  val existingGiftEffect = remember(giftConfigsMap, initial?.id) {
    initial?.id?.let { giftConfigsMap[it] }
  }
  var selectedSoundId by remember(initial?.id) { mutableStateOf("") }
  var audioUrl by remember(initial?.id) { mutableStateOf("") }
  var audioName by remember(initial?.id) { mutableStateOf("") }
  var isUploadingAudio by remember { mutableStateOf(false) }
  var isPreviewingAudio by remember { mutableStateOf(false) }
  var audioRemoved by remember(initial?.id) { mutableStateOf(false) }

  LaunchedEffect(existingGiftEffect) {
    if (!audioRemoved && audioUrl.isBlank() && existingGiftEffect != null) {
      selectedSoundId = existingGiftEffect.audioSoundId
      audioUrl = existingGiftEffect.audioUrl
      audioName = existingGiftEffect.audioName
    }
  }
  DisposableEffect(Unit) {
    onDispose {
      if (isPreviewingAudio) audioPlayer.stopPreview()
    }
  }

  val giftAudioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
    if (uri == null) return@rememberLauncherForActivityResult
    val actor = currentActor
    if (actor == null) {
      mediaError = "Sign in as Official admin to upload gift audio."
      return@rememberLauncherForActivityResult
    }
    isUploadingAudio = true
    mediaError = null
    scope.launch {
      val res = effectRepo.uploadAudioToCloud(
        context = context,
        actor = actor,
        uri = uri,
        name = "${name.ifBlank { "Gift" }} Sound",
        usageType = EffectAudioUsage.GIFT,
        defaultVolume = 1.0f
      )
      isUploadingAudio = false
      res.fold(
        onSuccess = { snd ->
          selectedSoundId = snd.soundId
          audioUrl = snd.audioUrl
          audioName = snd.name
          audioRemoved = false
          hasSound = true
          Toast.makeText(context, "Audio uploaded to cloud storage!", Toast.LENGTH_SHORT).show()
        },
        onFailure = { err ->
          mediaError = err.message ?: "Audio upload failed (MP3/WAV/AAC supported)."
        }
      )
    }
  }

  val giftIconPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    scope.launch {
      val inspected = repository.mediaManager.inspectGiftIconUri(uri)
      inspected.onSuccess { info ->
        pendingIconUri = uri
        pendingIconLabel = "${info.displayName} (${info.byteSize / 1024} KB)"
        mediaError = null
      }.onFailure { err ->
        mediaError = err.message ?: "Icon must be PNG, WebP, or GIF smaller than 700 KB."
      }
    }
  }

  val giftVideoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    scope.launch {
      val inspected = repository.mediaManager.inspectGiftVideoUri(uri)
      inspected.onSuccess { info ->
        pendingVideoUri = uri
        val mb = String.format(java.util.Locale.US, "%.2f", info.byteSize / (1024.0 * 1024.0))
        pendingVideoLabel = "${info.displayName} ($mb MB • ${info.durationSec}s)"
        mediaError = null
      }.onFailure { err ->
        mediaError = err.message ?: "Video must be MP4 format, 5 MB or smaller."
      }
    }
  }

  AlertDialog(
    onDismissRequest = { if (!isSaving) onDismiss() },
    containerColor = EnterpriseColors.SurfaceCard,
    title = { Text(if (initial == null) "Create Dynamic Gift" else "Edit ${initial.name}", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold) },
    text = {
      Column(modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Gift Name") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())

        Text("Gift Icon / Media", color = EnterpriseColors.Sky, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          OutlinedButton(
            onClick = { giftIconPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            enabled = !isSaving,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("edit_gift_pick_icon_button")
          ) {
            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Pick Image/GIF", fontSize = 10.5.sp, maxLines = 1)
          }
          OutlinedButton(
            onClick = { giftVideoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
            enabled = !isSaving,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("edit_gift_pick_video_button")
          ) {
            Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Pick Video", fontSize = 10.5.sp, maxLines = 1)
          }
        }
        Text(
          text = "Icon: PNG/WebP/GIF < ${LivoCloudMediaManager.GIFT_ICON_MAX_BYTES / 1000} KB • Video: MP4 ≤ 5 MB (Firebase Storage)",
          color = EnterpriseColors.TextMuted,
          fontSize = 10.sp
        )

        if (pendingIconUri != null || iconUrl.isNotBlank()) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            AnimatedCosmeticImage(
              mediaUrl = pendingIconUri?.toString() ?: iconUrl,
              contentDescription = "Gift icon preview",
              contentScale = ContentScale.Fit,
              modifier = Modifier.size(48.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = pendingIconLabel ?: "Current gift icon",
                color = EnterpriseColors.TextMain,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              Text(
                text = if (pendingIconUri != null) "Ready to upload on Save" else "Saved icon",
                color = EnterpriseColors.Emerald,
                fontSize = 10.sp
              )
            }
            TextButton(
              onClick = {
                pendingIconUri = null
                pendingIconLabel = null
                iconUrl = ""
              },
              enabled = !isSaving,
              modifier = Modifier.heightIn(min = 48.dp).testTag("edit_gift_remove_icon_button")
            ) {
              Text("Remove", color = EnterpriseColors.Crimson, fontSize = 11.sp)
            }
          }
        }

        if (pendingVideoUri != null || videoUrl.isNotBlank()) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = EnterpriseColors.Sky.copy(alpha = 0.16f),
              modifier = Modifier.size(44.dp)
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Video animation", tint = EnterpriseColors.Sky, modifier = Modifier.size(24.dp))
              }
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = pendingVideoLabel ?: "MP4 Gift Animation attached",
                color = EnterpriseColors.TextMain,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              Text(
                text = when {
                  pendingVideoUri != null -> "Uploads to Firebase Storage on Save"
                  videoUrl.startsWith("android.resource://", ignoreCase = true) -> "Bundled MP4 (original video & audio preserved)"
                  else -> "Saved in Firebase Storage"
                },
                color = EnterpriseColors.Sky,
                fontSize = 10.sp
              )
            }
            TextButton(
              onClick = {
                pendingVideoUri = null
                pendingVideoLabel = null
                videoUrl = ""
              },
              enabled = !isSaving,
              modifier = Modifier.heightIn(min = 48.dp).testTag("edit_gift_remove_video_button")
            ) {
              Text("Remove", color = EnterpriseColors.Crimson, fontSize = 11.sp)
            }
          }
        }

        // Gift Sound Effect Audio Upload (MP3 / WAV / AAC) -> Firebase Storage
        Text("Gift Audio Sound (MP3 / WAV / AAC)", color = EnterpriseColors.GoldBright, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
          OutlinedButton(
            onClick = { giftAudioPicker.launch(arrayOf("audio/mpeg", "audio/mp3", "audio/wav", "audio/x-wav", "audio/aac", "audio/mp4", "audio/*")) },
            enabled = !isSaving && !isUploadingAudio,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("edit_gift_pick_audio_button")
          ) {
            Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = when {
                isUploadingAudio -> "Uploading..."
                audioUrl.isNotBlank() -> "Replace Audio"
                else -> "Upload Audio"
              },
              fontSize = 10.5.sp,
              maxLines = 1
            )
          }
          if (audioUrl.isNotBlank()) {
            OutlinedButton(
              onClick = {
                if (isPreviewingAudio) {
                  audioPlayer.stopPreview()
                  isPreviewingAudio = false
                } else {
                  isPreviewingAudio = true
                  audioPlayer.playPreview(
                    previewKey = "gift_editor_${initial?.id ?: "new"}",
                    audioUrl = audioUrl,
                    volume = 1.0f,
                    onCompleted = { isPreviewingAudio = false }
                  )
                }
              },
              modifier = Modifier.heightIn(min = 48.dp).testTag("edit_gift_preview_audio_button")
            ) {
              Icon(
                imageVector = if (isPreviewingAudio) Icons.Default.Stop else Icons.Default.VolumeUp,
                contentDescription = if (isPreviewingAudio) "Stop Audio Preview" else "Preview Audio",
                tint = EnterpriseColors.GoldBright,
                modifier = Modifier.size(16.dp)
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(if (isPreviewingAudio) "Stop" else "Preview", fontSize = 10.5.sp)
            }
            TextButton(
              onClick = {
                if (isPreviewingAudio) {
                  audioPlayer.stopPreview()
                  isPreviewingAudio = false
                }
                selectedSoundId = ""
                audioUrl = ""
                audioName = ""
                audioRemoved = true
              },
              enabled = !isSaving,
              modifier = Modifier.heightIn(min = 48.dp).testTag("edit_gift_remove_audio_button")
            ) {
              Text("Remove", color = EnterpriseColors.Crimson, fontSize = 10.5.sp)
            }
          }
        }
        if (audioUrl.isNotBlank()) {
          Text(
            text = "Attached: ${audioName.ifBlank { "Custom Gift Sound" }} (Cloud Storage)",
            color = EnterpriseColors.Emerald,
            fontSize = 10.sp
          )
        }

        mediaError?.let {
          Text(it, color = EnterpriseColors.Crimson, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
        }

        OutlinedTextField(
          value = emoji,
          onValueChange = { emoji = it },
          label = { Text("Emoji (Optional Fallback)") },
          colors = enterpriseTextFieldColors(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(categories, key = { it.id }) { cat ->
            FilterChip(selected = selectedCatId == cat.id, onClick = { selectedCatId = cat.id }, label = { Text("${cat.iconEmoji} ${cat.name}", fontSize = 10.sp) })
          }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(listOf("NORMAL", "PREMIUM", "VIP", "SPECIAL", "ANIMATED", "LUCKY", "EVENT")) { t ->
            FilterChip(selected = giftType == t, onClick = { giftType = t }, label = { Text(t, fontSize = 10.sp) })
          }
        }
        Text("Show In Section", color = EnterpriseColors.GoldBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(GiftSection.options, key = { it.first }) { (key, label) ->
            FilterChip(
              selected = section == key,
              onClick = { section = key },
              label = { Text(label, fontSize = 10.sp) },
              modifier = Modifier.testTag("edit_gift_section_$key")
            )
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = priceStr, onValueChange = { priceStr = it.filter(Char::isDigit) }, label = { Text("Coin Price") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
          OutlinedTextField(value = diamondStr, onValueChange = { diamondStr = it.filter { c -> c.isDigit() || c == '-' } }, label = { Text("Diamonds (-1=1:1)") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = cpStr, onValueChange = { cpStr = it.filter(Char::isDigit) }, label = { Text("CP Points") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
          OutlinedTextField(value = xpStr, onValueChange = { xpStr = it.filter(Char::isDigit) }, label = { Text("Sender XP") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = durationStr, onValueChange = { durationStr = it.filter(Char::isDigit) }, label = { Text("Anim Sec") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
          OutlinedTextField(value = vipGateStr, onValueChange = { vipGateStr = it.filter(Char::isDigit) }, label = { Text("VIP Req (0-7)") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(listOf("SPARKLE", "CROWN", "GALAXY", "PHOENIX", "DRAGON", "LUCKY_BURST")) { a ->
            FilterChip(selected = animType == a, onClick = { animType = a }, label = { Text(a, fontSize = 9.5.sp) })
          }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(listOf("PUBLISHED", "DRAFT", "DISABLED")) { st ->
            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st, fontSize = 10.sp) })
          }
        }
        AdminSwitchRow("Sound Effect", hasSound) { hasSound = it }
        AdminSwitchRow("Show in Store", showStore) { showStore = it }
        AdminSwitchRow("Allow in Rooms", allowRooms) { allowRooms = it }
        AdminSwitchRow("Allow in Private Chat", allowChat) { allowChat = it }
        AdminSwitchRow("Allow on Profiles", allowProfile) { allowProfile = it }
        AdminSwitchRow("Allow in Moments", allowMoments) { allowMoments = it }
        AdminSwitchRow("Allow in Live Streams", allowLive) { allowLive = it }
        if (initial != null) {
          OutlinedTextField(value = priceReason, onValueChange = { priceReason = it }, label = { Text("Change / Audit Reason") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
        }
      }
    },
    confirmButton = {
      Button(
        enabled = !isSaving,
        onClick = {
          scope.launch {
            isSaving = true
            mediaError = null
            var finalIconUrl = iconUrl
            var finalVideoUrl = videoUrl

            pendingIconUri?.let { uri ->
              val iconRes = repository.mediaManager.uploadGiftIcon(uri)
              if (iconRes.isFailure) {
                mediaError = iconRes.exceptionOrNull()?.message ?: "Gift icon upload failed."
                isSaving = false
                return@launch
              }
              finalIconUrl = iconRes.getOrThrow().first
              iconUrl = finalIconUrl
              pendingIconUri = null
              pendingIconLabel = null
            }

            pendingVideoUri?.let { uri ->
              val videoRes = repository.mediaManager.uploadGiftVideoToStorage(uri)
              if (videoRes.isFailure) {
                mediaError = videoRes.exceptionOrNull()?.message ?: "Gift video upload failed."
                isSaving = false
                return@launch
              }
              finalVideoUrl = videoRes.getOrThrow()
              videoUrl = finalVideoUrl
              pendingVideoUri = null
              pendingVideoLabel = null
            }

            val cat = categories.firstOrNull { it.id == selectedCatId }
            val price = (priceStr.toLongOrNull() ?: 100L).coerceAtLeast(1L)
            val entity = DynamicGiftEntity(
              id = initial?.id ?: "gift_${UUID.randomUUID().toString().replace("-", "").take(10)}",
              name = name,
              description = description,
              categoryId = cat?.id ?: selectedCatId,
              categoryName = cat?.name ?: initial?.categoryName ?: "Popular",
              giftType = giftType,
              coinPrice = price,
              receiverDiamondReward = diamondStr.toLongOrNull() ?: -1L,
              senderXpReward = (xpStr.toLongOrNull() ?: (price / 10L)).coerceAtLeast(1L),
              charmPoints = (cpStr.toLongOrNull() ?: price).coerceAtLeast(1L),
              wealthPoints = price,
              iconUrl = finalIconUrl,
              thumbnailUrl = initial?.thumbnailUrl ?: "",
              videoUrl = finalVideoUrl,
              section = GiftSection.normalize(section),
              iconEmoji = emoji.ifBlank { "🎁" },
              animationType = animType,
              animationDurationSec = (durationStr.toIntOrNull() ?: 3).coerceIn(1, 35),
              hasSoundEffect = hasSound,
              animationBase64 = initial?.animationBase64 ?: "",
              animationMimeType = initial?.animationMimeType ?: "",
              status = status,
              isAvailable = status == "PUBLISHED",
              showInStore = showStore,
              allowSendingInRooms = allowRooms,
              allowSendingInChat = allowChat,
              allowSendingInProfile = allowProfile,
              allowSendingInMoments = allowMoments,
              allowSendingInLive = allowLive,
              requiredVipLevel = (vipGateStr.toIntOrNull() ?: 0).coerceIn(0, 7)
            )
            val saveRes = onSave(entity, priceReason)
            if (saveRes.isSuccess) {
              val savedGift = saveRes.getOrThrow()
              val actor = currentActor
              if (actor != null && (audioUrl.isNotBlank() || audioRemoved)) {
                val cfg = GiftEffectConfig(
                  giftId = savedGift.id,
                  giftName = savedGift.name,
                  iconEmoji = savedGift.iconEmoji,
                  animationUrl = existingGiftEffect?.animationUrl ?: savedGift.videoUrl,
                  animationMimeType = existingGiftEffect?.animationMimeType ?: if (savedGift.videoUrl.isNotBlank()) "video/mp4" else "",
                  animationEnabled = true,
                  durationSec = savedGift.animationDurationSec,
                  audioSoundId = if (audioRemoved) "" else selectedSoundId,
                  audioUrl = if (audioRemoved) "" else audioUrl,
                  audioName = if (audioRemoved) "" else audioName,
                  audioEnabled = hasSound && audioUrl.isNotBlank()
                )
                runCatching { effectRepo.saveGiftEffectConfig(actor, cfg) }
              }
            } else {
              mediaError = saveRes.exceptionOrNull()?.message ?: "Failed to save gift."
            }
            isSaving = false
          }
        },
        colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
        modifier = Modifier.testTag("edit_gift_save_button")
      ) {
        if (isSaving) {
          CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.Black)
          Spacer(modifier = Modifier.width(6.dp))
          Text("Saving...", fontWeight = FontWeight.Bold)
        } else {
          Text("Save Gift", fontWeight = FontWeight.Bold)
        }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, enabled = !isSaving) {
        Text("Cancel", color = EnterpriseColors.TextMuted)
      }
    }
  )
}

@Composable
internal fun AdminSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
  ) {
    Text(label, color = EnterpriseColors.TextMain, fontSize = 12.sp)
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
