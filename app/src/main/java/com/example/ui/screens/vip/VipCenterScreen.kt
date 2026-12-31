package com.example.ui.screens.vip

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Backpack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.SystemSettingsEntity
import com.example.data.model.UserEntity
import com.example.data.model.VipCatalog
import com.example.data.model.VipLevelConfigEntity
import com.example.data.model.VipPackageEntity
import com.example.data.model.isSuperOfficialAdmin
import com.example.data.repository.LivoRepository
import com.example.data.repository.UserVipExtras
import com.example.data.repository.VipOutfitCategory
import com.example.data.repository.VipPrivilegeCatalog
import com.example.data.repository.VipPrivilegeSpec
import com.example.ui.components.LivoMediaImage
import com.example.ui.components.UserAvatar
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VipCenterScreen(
  repository: LivoRepository,
  onBackClick: () -> Unit,
  onNavigateToWallet: () -> Unit,
  onNavigateToBackpack: () -> Unit = {}
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val userId = currentUser?.id.orEmpty()

  val wallet by repository.observeWallet(userId).collectAsState(initial = null)
  val userVip by repository.vip.observeUserVip(userId).collectAsState(initial = null)
  val vipLevels by repository.vip.observeVipLevels().collectAsState(initial = emptyList())
  val vipPackages by repository.vip.observeVipPackages().collectAsState(initial = emptyList())
  val vipInventory by repository.vip.observeVipInventory(userId).collectAsState(initial = emptyList())
  val vipTxs by repository.vip.observeVipTransactions(userId).collectAsState(initial = emptyList())
  val vipAlerts by repository.vip.observeVipNotifications(userId).collectAsState(initial = emptyList())
  val vipExtras by repository.vip.entitlements.observeExtras(userId).collectAsState(initial = UserVipExtras())
  val sysSettings by repository.superAdmin.observeSystemSettings().collectAsState(initial = SystemSettingsEntity())
  val isOfficial = currentUser?.isSuperOfficialAdmin() == true

  val now = System.currentTimeMillis()
  val activeVipLevel = if (userVip != null && userVip!!.status == "ACTIVE" && userVip!!.expiresAt > now) {
    userVip!!.vipLevel
  } else 0
  val remainingDays = if (activeVipLevel in 1..7 && userVip != null) {
    ((userVip!!.expiresAt - now + 86_399_999L) / 86_400_000L).coerceAtLeast(0L)
  } else 0L

  var selectedLevel by remember(activeVipLevel) {
    mutableStateOf(if (activeVipLevel in 1..7) activeVipLevel else 1)
  }
  var selectedDuration by remember { mutableStateOf(30) }
  var isProcessing by remember { mutableStateOf(false) }

  var previewCategory by remember { mutableStateOf<VipOutfitCategory?>(null) }
  var showGiveDialog by remember { mutableStateOf(false) }
  var showHelpDialog by remember { mutableStateOf(false) }
  var showMyVipSheet by remember { mutableStateOf(false) }
  var showHistorySheet by remember { mutableStateOf(false) }
  var selectedPrivilege by remember { mutableStateOf<VipPrivilegeSpec?>(null) }

  val listState = rememberLazyListState()
  val tierTheme = remember(selectedLevel) { VipTierThemes.forLevel(selectedLevel) }
  val tierMedia = remember(selectedLevel) { vipTierMediaFor(selectedLevel) }
  val artworkFilter = remember(selectedLevel) { tierTheme.artworkColorFilter() }

  BackHandler(enabled = previewCategory != null) {
    previewCategory = null
  }

  val tierConfig = vipLevels.firstOrNull { it.level == selectedLevel }
  val tierStyle = VipCatalog.styleFor(selectedLevel)
  val levelPackages = remember(vipPackages, selectedLevel) {
    vipPackages.filter { it.vipLevel == selectedLevel }.sortedBy { it.durationDays }
  }
  val selectedPkg = levelPackages.firstOrNull { it.durationDays == selectedDuration }
    ?: levelPackages.firstOrNull { it.durationDays == 30 }
    ?: levelPackages.firstOrNull()

  val proratedCredit = if (activeVipLevel in 1..7 && selectedLevel > activeVipLevel) {
    repository.vip.calculateProratedCredit(userVip, selectedLevel, now)
  } else 0L
  val grossCoins = selectedPkg?.coinPrice ?: tierStyle.base30dCoins
  val renewalCoins = repository.vip.calculateRenewalPrice(selectedLevel, grossCoins)
  val isSameActiveTier = activeVipLevel == selectedLevel && activeVipLevel in 1..7
  val netCoins = if (isSameActiveTier) renewalCoins else (grossCoins - proratedCredit).coerceAtLeast(0L)
  val durationDays = selectedPkg?.durationDays ?: 30
  val balance = wallet?.balance ?: 0L
  val isDowngrade = activeVipLevel in 1..7 && selectedLevel < activeVipLevel
  val canPurchase = sysSettings.vipPurchaseEnabled || isOfficial

  val dateFmt = remember { SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()) }
  val previewDragonBg = if (LocalInspectionMode.current) painterResource(R.drawable.img_vip_dragon_bg_1798206154796) else null

  val executePurchase: () -> Unit = {
    if (!canPurchase) {
      Toast.makeText(context, "VIP purchases are currently paused by Official", Toast.LENGTH_SHORT).show()
    } else if (isDowngrade) {
      Toast.makeText(context, "Active VIP $activeVipLevel cannot downgrade until expiry", Toast.LENGTH_LONG).show()
    } else if (balance < netCoins) {
      Toast.makeText(context, "Insufficient Coins. Tap balance to top up.", Toast.LENGTH_SHORT).show()
      onNavigateToWallet()
    } else if (!isProcessing) {
      isProcessing = true
      coroutineScope.launch {
        val res = repository.vip.purchaseOrUpgradeVip(selectedLevel, durationDays)
        isProcessing = false
        res.onSuccess {
          Toast.makeText(context, "VIP $selectedLevel Activated! All 9 items added to Backpack.", Toast.LENGTH_LONG).show()
        }.onFailure { err ->
          Toast.makeText(context, err.message ?: "VIP activation failed", Toast.LENGTH_LONG).show()
        }
      }
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(tierTheme.bgDark)
  ) {
    // Rich dark tier backdrop + subtle base image
    Image(
      painter = painterResource(
        id = if (tierMedia.hasDedicatedAssets) tierMedia.heroBgRes else R.drawable.bg_vip_bronze_dark
      ),
      contentDescription = null,
      contentScale = ContentScale.Crop,
      modifier = Modifier
        .fillMaxSize()
        .alpha(if (tierMedia.hasDedicatedAssets) 0.24f else 0.72f)
    )
    // Live looping dragon video background (muted; pauses when preview overlay opens to avoid double decoders)
    if (previewCategory == null) {
      VipVideoPlayer(
        rawResId = tierMedia.rideVideoRes,
        muted = true,
        repeat = true,
        modifier = Modifier
          .fillMaxSize()
          .alpha(if (tierMedia.hasDedicatedAssets) 0.34f else 0.16f)
      )
    }
    // Tier-matched atmospheric vignette preserving video motion while keeping text crisp
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            listOf(
              tierTheme.bgDark.copy(alpha = 0.68f),
              tierTheme.bgDark.copy(alpha = 0.30f),
              tierTheme.bgDark.copy(alpha = 0.78f),
              Color(0xFF070503).copy(alpha = 0.94f)
            )
          )
        )
    )

    if (!sysSettings.vipStoreEnabled && !isOfficial) {
      Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        VipCenterTopBar(
          tierTheme = tierTheme,
          onBackClick = onBackClick,
          onMyVipClick = { showMyVipSheet = true },
          onHelpClick = { showHelpDialog = true },
          onHistoryClick = { showHistorySheet = true }
        )
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(24.dp)) {
          Surface(
            shape = RoundedCornerShape(18.dp),
            color = tierTheme.cardMid,
            border = BorderStroke(1.dp, tierTheme.accentPrimary),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
              Icon(Icons.Filled.Lock, contentDescription = null, tint = tierTheme.accentBright, modifier = Modifier.size(40.dp))
              Spacer(modifier = Modifier.height(10.dp))
              Text("VIP Center Temporarily Closed", color = tierTheme.accentBright, fontWeight = FontWeight.Bold, fontSize = 16.sp)
              Spacer(modifier = Modifier.height(6.dp))
              Text("VIP Store access is currently paused by MILO Official.", color = tierTheme.textSoft, fontSize = 12.5.sp, textAlign = TextAlign.Center)
            }
          }
        }
      }
    } else {
      Scaffold(
        containerColor = Color.Transparent,
        topBar = {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .background(
                Brush.verticalGradient(
                  listOf(
                    tierTheme.bgDark.copy(alpha = 0.98f),
                    tierTheme.bgDark.copy(alpha = 0.95f)
                  )
                )
              )
              .statusBarsPadding()
          ) {
            VipCenterTopBar(
              tierTheme = tierTheme,
              onBackClick = onBackClick,
              onMyVipClick = { showMyVipSheet = true },
              onHelpClick = { showHelpDialog = true },
              onHistoryClick = { showHistorySheet = true }
            )
            VipTierTabRow(
              selectedLevel = selectedLevel,
              activeVipLevel = activeVipLevel,
              tierTheme = tierTheme,
              onSelectLevel = { selectedLevel = it }
            )
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .height(0.8.dp)
                .background(tierTheme.accentPrimary.copy(alpha = 0.28f))
            )
          }
        },
        bottomBar = {
          VipStickyBottomDock(
            tierTheme = tierTheme,
            levelPackages = levelPackages,
            selectedDuration = durationDays,
            grossCoins = grossCoins,
            renewalCoins = renewalCoins,
            netCoins = netCoins,
            proratedCredit = proratedCredit,
            balance = balance,
            isSameActiveTier = isSameActiveTier,
            isDowngrade = isDowngrade,
            isProcessing = isProcessing,
            canPurchase = canPurchase,
            onSelectDuration = { selectedDuration = it },
            onWalletClick = onNavigateToWallet,
            onGiveClick = {
              if (!canPurchase) {
                Toast.makeText(context, "VIP gifting is paused by Official", Toast.LENGTH_SHORT).show()
              } else {
                showGiveDialog = true
              }
            },
            onPurchaseClick = executePurchase
          )
        }
      ) { innerPadding ->
        LazyColumn(
          state = listState,
          contentPadding = PaddingValues(
            top = innerPadding.calculateTopPadding() + 4.dp,
            bottom = innerPadding.calculateBottomPadding() + 18.dp,
            start = 14.dp,
            end = 14.dp
          ),
          verticalArrangement = Arrangement.spacedBy(16.dp),
          modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
        ) {
          item(key = "hero_stage") {
            AnimatedContent(
              targetState = selectedLevel,
              transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
              label = "vip_hero_switch"
            ) { lvl ->
              val cfg = vipLevels.firstOrNull { it.level == lvl }
              val stl = VipCatalog.styleFor(lvl)
              val tTheme = VipTierThemes.forLevel(lvl)
              val tMedia = vipTierMediaFor(lvl)
              VipDragonHeroStage(
                level = lvl,
                tierTheme = tTheme,
                tierMedia = tMedia,
                tierName = cfg?.name ?: stl.name,
                activeVipLevel = activeVipLevel,
                remainingDays = remainingDays,
                expiresAtText = if (activeVipLevel in 1..7 && userVip != null) {
                  dateFmt.format(Date(userVip!!.expiresAt))
                } else null,
                balance = balance,
                onWalletClick = onNavigateToWallet,
                onPlayRideClick = { previewCategory = VipOutfitCategory.RIDE }
              )
            }
          }

          item(key = "outfit_header") {
            VipOrnateSectionDivider(title = "Exclusive outfit", tierTheme = tierTheme)
          }

          item(key = "outfit_grid") {
            VipExclusiveOutfitGrid(
              selectedLevel = selectedLevel,
              tierTheme = tierTheme,
              levelConfig = tierConfig,
              currentUser = currentUser,
              onItemClick = { category -> previewCategory = category }
            )
          }

          item(key = "privileges_header") {
            VipOrnateSectionDivider(title = "Exclusive privileges", tierTheme = tierTheme)
          }

          item(key = "privileges_grid") {
            VipPrivilegesGrid(
              selectedLevel = selectedLevel,
              activeVipLevel = activeVipLevel,
              vipExtras = vipExtras,
              onPrivilegeClick = { selectedPrivilege = it }
            )
          }
        }
      }
    }

    // Full-screen swipeable preview overlay with thumbnail strip + Wear/Unequip/Purchase
    AnimatedVisibility(
      visible = previewCategory != null,
      enter = fadeIn(tween(200)),
      exit = fadeOut(tween(180)),
      modifier = Modifier.fillMaxSize()
    ) {
      val cat = previewCategory
      if (cat != null) {
        VipItemPreviewOverlay(
          initialCategory = cat,
          selectedLevel = selectedLevel,
          levelConfig = tierConfig,
          currentUser = currentUser,
          vipInventory = vipInventory,
          vipExtras = vipExtras,
          onWearItem = { item ->
            coroutineScope.launch {
              repository.vip.equipVipInventoryItem(item.itemId)
                .onSuccess { Toast.makeText(context, "Equipped ${item.itemName}", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(context, it.message ?: "Cannot wear item", Toast.LENGTH_SHORT).show() }
            }
          },
          onUnequipItem = { item ->
            coroutineScope.launch {
              repository.vip.unequipVipInventoryItem(item.itemId)
                .onSuccess { Toast.makeText(context, "Unequipped ${item.itemName}", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(context, it.message ?: "Cannot unequip item", Toast.LENGTH_SHORT).show() }
            }
          },
          onPurchaseClick = executePurchase,
          onDismiss = { previewCategory = null }
        )
      }
    }
  }

  if (showGiveDialog) {
    VipGiveDialog(
      repository = repository,
      initialLevel = selectedLevel,
      initialDurationDays = durationDays,
      vipPackages = vipPackages,
      senderBalance = balance,
      onDismiss = { showGiveDialog = false },
      onGiftSuccess = { recipient, lvl, days ->
        showGiveDialog = false
        Toast.makeText(context, "Gifted VIP $lvl ($days days) to ${recipient.nickname}!", Toast.LENGTH_LONG).show()
      }
    )
  }

  if (showHelpDialog) {
    AlertDialog(
      onDismissRequest = { showHelpDialog = false },
      containerColor = tierTheme.cardMid,
      title = { Text("VIP Center Rules", color = tierTheme.accentBright, fontWeight = FontWeight.ExtraBold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("• Each tier (VIP1–VIP7) has its own dragon theme, outfit items, and unlocked privileges.", color = tierTheme.textSoft, fontSize = 12.5.sp)
          Text("• Purchasing or receiving VIP adds all 9 exclusive outfit items to your Backpack.", color = tierTheme.textSoft, fontSize = 12.5.sp)
          Text("• Previewing never equips or buys an item automatically — tap Wear, Unequip, or Purchase when ready.", color = tierTheme.textSoft, fontSize = 12.5.sp)
          Text("• Unequipping keeps owned items safely in your Backpack so you can wear them again anytime.", color = tierTheme.textSoft, fontSize = 12.5.sp)
          Text("• Gifts deduct coins from the sender once and activate on the recipient account.", color = tierTheme.textSoft, fontSize = 12.5.sp)
        }
      },
      confirmButton = {
        TextButton(onClick = { showHelpDialog = false }) {
          Text("Got it", color = tierTheme.accentBright, fontWeight = FontWeight.Bold)
        }
      }
    )
  }

  if (showMyVipSheet) {
    ModalBottomSheet(
      onDismissRequest = { showMyVipSheet = false },
      containerColor = tierTheme.cardMid,
      contentColor = tierTheme.textSoft
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 20.dp, vertical = 10.dp)
      ) {
        Text("My VIP Status", color = tierTheme.accentBright, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
        Spacer(modifier = Modifier.height(12.dp))
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = tierTheme.bgDark,
          border = BorderStroke(1.dp, tierTheme.accentPrimary),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
            UserAvatar(
              photoUrl = currentUser?.avatarUrl,
              equippedFrameId = currentUser?.equippedFrameId?.takeIf { it != "frame_none" },
              size = 58.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = if (activeVipLevel in 1..7) "Active VIP $activeVipLevel" else "No Active VIP",
                color = tierTheme.accentBright,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 16.sp
              )
              Text(
                text = if (activeVipLevel in 1..7 && userVip != null) {
                  "$remainingDays days left • Expires ${dateFmt.format(Date(userVip!!.expiresAt))}"
                } else {
                  "Purchase or receive a VIP gift to unlock all 9 items & privileges."
                },
                color = tierTheme.textSoft,
                fontSize = 12.sp
              )
            }
          }
        }
        Spacer(modifier = Modifier.height(12.dp))
        if (activeVipLevel in 1..7 && userVip != null) {
          Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
          ) {
            Text("Show Entrance Animation", color = Color.White, fontSize = 13.5.sp)
            Switch(
              checked = userVip!!.showEntryAnimation,
              onCheckedChange = { enabled -> coroutineScope.launch { repository.vip.toggleEntryAnimation(enabled) } },
              colors = SwitchDefaults.colors(checkedTrackColor = tierTheme.accentPrimary, checkedThumbColor = tierTheme.bgDark)
            )
          }
          Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
          ) {
            Text("Show VIP Badge in Rooms", color = Color.White, fontSize = 13.5.sp)
            Switch(
              checked = userVip!!.showBadgeInRooms,
              onCheckedChange = { enabled -> coroutineScope.launch { repository.vip.toggleRoomBadge(enabled) } },
              colors = SwitchDefaults.colors(checkedTrackColor = tierTheme.accentPrimary, checkedThumbColor = tierTheme.bgDark)
            )
          }
        }
        Spacer(modifier = Modifier.height(10.dp))
        val ownedActiveCount = vipInventory.count {
          it.expiresAt == com.example.data.repository.VipEntitlementRepository.PERMANENT_EXPIRES_AT ||
            it.expiresAt <= 0L ||
            it.expiresAt > now
        }
        val equippedVipCount = vipInventory.count { it.isEquipped && (it.expiresAt == com.example.data.repository.VipEntitlementRepository.PERMANENT_EXPIRES_AT || it.expiresAt <= 0L || it.expiresAt > now) }
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = tierTheme.bgDark,
            border = BorderStroke(0.8.dp, tierTheme.accentDeep),
            modifier = Modifier.weight(1f)
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(10.dp)) {
              Text("$ownedActiveCount", color = tierTheme.accentBright, fontWeight = FontWeight.Black, fontSize = 18.sp)
              Text("Owned VIP Items", color = tierTheme.textSoft, fontSize = 10.sp)
            }
          }
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = tierTheme.bgDark,
            border = BorderStroke(0.8.dp, tierTheme.accentDeep),
            modifier = Modifier.weight(1f)
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(10.dp)) {
              Text("$equippedVipCount", color = Color(0xFF81C784), fontWeight = FontWeight.Black, fontSize = 18.sp)
              Text("Currently Equipped", color = tierTheme.textSoft, fontSize = 10.sp)
            }
          }
        }
        if (activeVipLevel in 1..7 && userVip != null) {
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = "Activated: ${dateFmt.format(Date(userVip!!.startedAt))}  •  Expires: ${dateFmt.format(Date(userVip!!.expiresAt))}",
            color = tierTheme.textSoft.copy(alpha = 0.85f),
            fontSize = 11.sp
          )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          if (activeVipLevel in 1..7) {
            OutlinedButton(
              onClick = {
                selectedLevel = activeVipLevel
                showMyVipSheet = false
                executePurchase()
              },
              border = BorderStroke(1.dp, tierTheme.accentBright),
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.weight(1f).height(48.dp)
            ) {
              Text("Renew VIP $activeVipLevel", color = tierTheme.accentBright, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
          }
          OutlinedButton(
            onClick = {
              showMyVipSheet = false
              showHistorySheet = true
            },
            border = BorderStroke(1.dp, tierTheme.accentPrimary),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1f).height(48.dp)
          ) {
            Text("History (${vipTxs.size})", color = tierTheme.textSoft, fontWeight = FontWeight.Bold, fontSize = 12.sp)
          }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Button(
          onClick = {
            showMyVipSheet = false
            onNavigateToBackpack()
          },
          colors = ButtonDefaults.buttonColors(containerColor = tierTheme.accentPrimary, contentColor = tierTheme.buttonText),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
          Icon(Icons.Filled.Backpack, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Open Backpack Equipment", fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  if (showHistorySheet) {
    ModalBottomSheet(
      onDismissRequest = { showHistorySheet = false },
      containerColor = tierTheme.cardMid,
      contentColor = tierTheme.textSoft
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 460.dp)
          .navigationBarsPadding()
          .padding(horizontal = 18.dp, vertical = 8.dp)
      ) {
        Text("VIP History & Alerts", color = tierTheme.accentBright, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
        Spacer(modifier = Modifier.height(10.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          if (vipAlerts.isNotEmpty()) {
            item { Text("Alerts", color = tierTheme.accentPrimary, fontWeight = FontWeight.Bold, fontSize = 12.5.sp) }
            items(vipAlerts.take(5), key = { it.id }) { alert ->
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = tierTheme.bgDark,
                border = BorderStroke(0.6.dp, tierTheme.accentDeep),
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                  Icon(Icons.Filled.Notifications, contentDescription = null, tint = tierTheme.accentBright, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(8.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(alert.title, color = tierTheme.accentBright, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text(alert.message, color = tierTheme.textSoft, fontSize = 11.sp)
                  }
                }
              }
            }
          }
          item {
            Spacer(modifier = Modifier.height(4.dp))
            Text("Transactions", color = tierTheme.accentPrimary, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
          }
          if (vipTxs.isEmpty()) {
            item {
              Text("No VIP purchases or gifts yet.", color = tierTheme.textSoft.copy(alpha = 0.7f), fontSize = 12.sp, modifier = Modifier.padding(vertical = 12.dp))
            }
          } else {
            items(vipTxs.take(20), key = { it.id }) { tx ->
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = tierTheme.bgDark,
                border = BorderStroke(0.6.dp, tierTheme.accentDeep.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.padding(10.dp)
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text("VIP ${tx.vipLevel} • ${tx.actionType}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text(tx.notes.ifBlank { "${tx.durationDays} days" }, color = tierTheme.textSoft, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                  Text(
                    text = if (tx.netCoinsCharged > 0L) "-🪙${String.format("%,d", tx.netCoinsCharged)}" else "Free",
                    color = if (tx.netCoinsCharged > 0L) tierTheme.accentBright else Color(0xFF81C784),
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp
                  )
                }
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(14.dp))
      }
    }
  }

  val priv = selectedPrivilege
  if (priv != null) {
    val unlockedForUser = activeVipLevel >= priv.minVipLevel
    val toggleOn = vipExtras.privilegeToggles[priv.key] ?: false
    val dailyReward = VipPrivilegeCatalog.dailyCoinsForLevel(activeVipLevel)
    val canClaimDaily = priv.key == "DAILY_COINS" && vipExtras.canClaimDailyCoins(activeVipLevel, now)
    val discountPct = VipPrivilegeCatalog.storeDiscountPercentForLevel(activeVipLevel.coerceAtLeast(selectedLevel))

    AlertDialog(
      onDismissRequest = { selectedPrivilege = null },
      containerColor = tierTheme.cardMid,
      title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(40.dp)
              .clip(CircleShape)
              .background(tierTheme.cardTop)
              .border(1.dp, tierTheme.accentBright, CircleShape)
          ) {
            Icon(
              imageVector = vipPrivilegeVectorIcon(priv.key),
              contentDescription = priv.title,
              tint = tierTheme.accentBright,
              modifier = Modifier.size(22.dp)
            )
          }
          Spacer(modifier = Modifier.width(8.dp))
          Column {
            Text(
              priv.title,
              color = if (unlockedForUser) VipTierThemes.PrivilegeGoldBright else VipTierThemes.PrivilegeSilverBright,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 16.sp
            )
            Text(
              text = if (unlockedForUser) "Unlocked on your VIP $activeVipLevel" else "Requires VIP ${priv.minVipLevel}+",
              color = if (unlockedForUser) Color(0xFF81C784) else VipTierThemes.PrivilegeSilverMuted,
              fontSize = 11.sp
            )
          }
        }
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(priv.description, color = tierTheme.textSoft, fontSize = 13.sp, lineHeight = 18.sp)
          if (priv.key == "STORE_DISCOUNT") {
            Text("Discount at selected tier: $discountPct% off eligible decorations.", color = VipTierThemes.PrivilegeGoldBright, fontWeight = FontWeight.Bold, fontSize = 12.sp)
          }
          if (priv.key == "DAILY_COINS") {
            Text(
              text = if (activeVipLevel in 1..7) {
                "Your VIP $activeVipLevel daily reward: 🪙 ${String.format("%,d", dailyReward)}"
              } else {
                "Preview reward at VIP $selectedLevel: 🪙 ${String.format("%,d", VipPrivilegeCatalog.dailyCoinsForLevel(selectedLevel))} / day"
              },
              color = VipTierThemes.PrivilegeGoldBright,
              fontWeight = FontWeight.Bold,
              fontSize = 12.5.sp
            )
          }
          if (priv.isToggleable && unlockedForUser) {
            Row(
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.fillMaxWidth()
            ) {
              Text("Enable ${priv.title}", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
              Switch(
                checked = toggleOn,
                onCheckedChange = { enabled ->
                  repository.vip.entitlements.setPrivilegeToggle(userId, priv.key, enabled, activeVipLevel)
                    .onFailure { Toast.makeText(context, it.message ?: "Locked", Toast.LENGTH_SHORT).show() }
                },
                colors = SwitchDefaults.colors(checkedTrackColor = VipTierThemes.PrivilegeGoldRich, checkedThumbColor = tierTheme.bgDark)
              )
            }
          }
        }
      },
      confirmButton = {
        if (priv.key == "DAILY_COINS" && unlockedForUser) {
          Button(
            onClick = {
              coroutineScope.launch {
                repository.vip.claimDailyVipCoins()
                  .onSuccess { amt ->
                    Toast.makeText(context, "Claimed 🪙 ${String.format("%,d", amt)} Daily VIP Coins!", Toast.LENGTH_LONG).show()
                    selectedPrivilege = null
                  }
                  .onFailure { Toast.makeText(context, it.message ?: "Already claimed today", Toast.LENGTH_SHORT).show() }
              }
            },
            enabled = canClaimDaily,
            colors = ButtonDefaults.buttonColors(containerColor = VipTierThemes.PrivilegeGoldBright, contentColor = Color(0xFF241502)),
            modifier = Modifier.testTag("vip_claim_daily_coins_button")
          ) {
            Text(if (canClaimDaily) "Claim Coins" else "Claimed Today", fontWeight = FontWeight.Bold)
          }
        } else {
          TextButton(onClick = { selectedPrivilege = null }) {
            Text("Close", color = tierTheme.accentBright, fontWeight = FontWeight.Bold)
          }
        }
      },
      dismissButton = {
        if (priv.key == "DAILY_COINS" && unlockedForUser) {
          TextButton(onClick = { selectedPrivilege = null }) { Text("Close", color = tierTheme.textSoft) }
        }
      }
    )
  }
}

@Composable
private fun VipCenterTopBar(
  tierTheme: VipTierVisualTheme,
  onBackClick: () -> Unit,
  onMyVipClick: () -> Unit,
  onHelpClick: () -> Unit,
  onHistoryClick: () -> Unit
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
      .fillMaxWidth()
      .height(52.dp)
      .padding(horizontal = 4.dp)
  ) {
    IconButton(onClick = onBackClick, modifier = Modifier.testTag("vip_back_button")) {
      Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tierTheme.accentBright)
    }

    Text(
      text = "VIP Center",
      color = tierTheme.accentBright,
      fontSize = 18.sp,
      fontWeight = FontWeight.ExtraBold,
      letterSpacing = 0.4.sp,
      textAlign = TextAlign.Center,
      modifier = Modifier.weight(1f)
    )

    Surface(
      shape = RoundedCornerShape(14.dp),
      color = tierTheme.pillBg.copy(alpha = 0.88f),
      border = BorderStroke(0.9.dp, tierTheme.accentPrimary),
      modifier = Modifier
        .defaultMinSize(minHeight = 48.dp)
        .clickable(onClick = onMyVipClick)
        .testTag("vip_my_vip_button")
        .wrapContentHeight(Alignment.CenterVertically)
    ) {
      Text(
        text = "My VIP",
        color = tierTheme.accentBright,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
      )
    }

    IconButton(onClick = onHelpClick, modifier = Modifier.testTag("vip_help_button")) {
      Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = "VIP rules", tint = tierTheme.accentBright, modifier = Modifier.size(22.dp))
    }

    IconButton(onClick = onHistoryClick, modifier = Modifier.testTag("vip_history_button")) {
      Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = "VIP history and alerts", tint = tierTheme.accentBright, modifier = Modifier.size(22.dp))
    }
  }
}

@Composable
private fun VipTierTabRow(
  selectedLevel: Int,
  activeVipLevel: Int,
  tierTheme: VipTierVisualTheme,
  onSelectLevel: (Int) -> Unit
) {
  LazyRow(
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    contentPadding = PaddingValues(horizontal = 12.dp),
    modifier = Modifier
      .fillMaxWidth()
      .height(48.dp)
  ) {
    items((1..7).toList()) { lvl ->
      val selected = selectedLevel == lvl
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
          .defaultMinSize(minWidth = 58.dp, minHeight = 48.dp)
          .clickable { onSelectLevel(lvl) }
          .padding(horizontal = 6.dp)
          .testTag("vip_tier_tab_$lvl")
      ) {
        Text(
          text = "VIP$lvl",
          color = when {
            selected -> tierTheme.accentBright
            activeVipLevel == lvl -> tierTheme.accentPrimary
            else -> Color(0xFF9C9E9F)
          },
          fontSize = if (selected) 15.sp else 13.5.sp,
          fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(5.dp))
        Box(
          modifier = Modifier
            .width(if (selected) 34.dp else 0.dp)
            .height(2.8.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(
              if (selected) Brush.horizontalGradient(listOf(Color.Transparent, tierTheme.accentBright, Color.Transparent))
              else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
            )
        )
      }
    }
  }
}

@Composable
private fun VipDragonHeroStage(
  level: Int,
  tierTheme: VipTierVisualTheme,
  tierMedia: VipTierMedia,
  tierName: String,
  activeVipLevel: Int,
  remainingDays: Long,
  expiresAtText: String?,
  balance: Long,
  onWalletClick: () -> Unit,
  onPlayRideClick: () -> Unit
) {
  val inf = rememberInfiniteTransition(label = "vip_hero_fx")
  val emberPhase by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(4200, easing = LinearEasing)), "emberPhase")
  val stagePulse by inf.animateFloat(0.985f, 1.02f, infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse), "stagePulse")
  val colorFilter = remember(level, tierMedia.applyColorTint) {
    if (tierMedia.applyColorTint) tierTheme.artworkColorFilter() else null
  }

  Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .fillMaxWidth()
        .height(258.dp)
        .clip(RoundedCornerShape(22.dp))
        .border(
          width = 1.dp,
          brush = Brush.verticalGradient(
            listOf(tierTheme.accentBright.copy(alpha = 0.55f), Color.Transparent, tierTheme.accentPrimary.copy(alpha = 0.35f))
          ),
          shape = RoundedCornerShape(22.dp)
        )
        .clickable(onClick = onPlayRideClick)
        .testTag("vip_hero_dragon_stage")
    ) {
      // Exact standing dragon + glowing magma/frost pedestal extracted from the reference videos
      Image(
        painter = painterResource(id = tierMedia.heroBgRes),
        contentDescription = "VIP $level dragon stage",
        contentScale = ContentScale.Crop,
        colorFilter = colorFilter,
        modifier = Modifier
          .fillMaxSize()
          .scale(stagePulse)
      )

      // Smooth vignette blending hero pedestal cleanly into the animated video backdrop
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              listOf(
                tierTheme.bgDark.copy(alpha = 0.25f),
                Color.Transparent,
                Color.Transparent,
                tierTheme.bgDark.copy(alpha = 0.78f)
              )
            )
          )
      )

      // Floating embers (VIP 1 / fire tiers) or frost sparks (VIP 2 / ice tiers)
      Canvas(modifier = Modifier.fillMaxSize()) {
        for (i in 0..14) {
          val seed = i * 53.7f
          val t = (emberPhase + (i / 15f)) % 1f
          val x = size.width * (0.08f + ((seed % 84f) / 100f)) + sin(t * 6.28f + i).toFloat() * 12f
          val y = size.height * (0.94f - t * 0.88f)
          val alpha = (sin(t * 3.14f).toFloat() * 0.8f).coerceIn(0f, 0.8f)
          drawCircle(
            color = tierTheme.accentBright.copy(alpha = alpha),
            radius = (1.6f + (i % 3) * 0.9f).dp.toPx(),
            center = Offset(x, y)
          )
        }
      }

      // Top-left transparent dragon badge accent matching tier
      Image(
        painter = painterResource(id = tierMedia.badgeRes),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        colorFilter = colorFilter,
        modifier = Modifier
          .align(Alignment.TopStart)
          .padding(10.dp)
          .size(46.dp)
      )

      // Top-right tap-to-watch Ride video + audio trigger
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.Black.copy(alpha = 0.56f),
        border = BorderStroke(1.dp, tierTheme.accentBright.copy(alpha = 0.85f)),
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(10.dp)
          .minimumInteractiveComponentSize()
          .clickable(onClick = onPlayRideClick)
          .testTag("vip_hero_play_ride_chip")
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
          Icon(Icons.Filled.PlayArrow, contentDescription = "Play Entry", tint = tierTheme.accentBright, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(3.dp))
          Text("Entry", color = tierTheme.accentBright, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
        }
      }

      // Bottom tier crest pill
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = tierTheme.pillBg.copy(alpha = 0.92f),
        border = BorderStroke(1.2.dp, tierTheme.accentBright),
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .padding(bottom = 12.dp)
      ) {
        Text(
          text = "VIP $level  •  $tierName",
          color = tierTheme.accentBright,
          fontSize = 12.5.sp,
          fontWeight = FontWeight.Black,
          letterSpacing = 0.6.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
        )
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = tierTheme.pillBg.copy(alpha = 0.9f),
        border = BorderStroke(0.8.dp, if (activeVipLevel in 1..7) tierTheme.accentBright else tierTheme.accentDeep)
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) {
          Icon(
            imageVector = if (activeVipLevel in 1..7) Icons.Filled.CheckCircle else Icons.Filled.WorkspacePremium,
            contentDescription = null,
            tint = if (activeVipLevel in 1..7) Color(0xFF81C784) else tierTheme.accentPrimary,
            modifier = Modifier.size(13.dp)
          )
          Spacer(modifier = Modifier.width(5.dp))
          Text(
            text = if (activeVipLevel in 1..7 && expiresAtText != null) "VIP$activeVipLevel • ${remainingDays}d left" else "Not Active",
            color = tierTheme.textSoft,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(14.dp),
        color = tierTheme.pillBg.copy(alpha = 0.9f),
        border = BorderStroke(0.8.dp, tierTheme.accentPrimary),
        modifier = Modifier
          .defaultMinSize(minHeight = 48.dp)
          .clickable(onClick = onWalletClick)
          .wrapContentHeight(Alignment.CenterVertically)
          .testTag("vip_balance_chip")
      ) {
        Text(
          text = "🪙 ${String.format("%,d", balance)}",
          color = tierTheme.accentBright,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.ExtraBold,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
      }
    }
  }
}

@Composable
private fun VipOrnateSectionDivider(title: String, tierTheme: VipTierVisualTheme) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 6.dp, bottom = 2.dp)
  ) {
    Box(modifier = Modifier.weight(1f).height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, tierTheme.accentPrimary))))
    Text("  ✦  ", color = tierTheme.accentBright, fontSize = 11.sp)
    Text(title, color = tierTheme.accentBright, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp)
    Text("  ✦  ", color = tierTheme.accentBright, fontSize = 11.sp)
    Box(modifier = Modifier.weight(1f).height(1.dp).background(Brush.horizontalGradient(listOf(tierTheme.accentPrimary, Color.Transparent))))
  }
}

@Composable
private fun VipExclusiveOutfitGrid(
  selectedLevel: Int,
  tierTheme: VipTierVisualTheme,
  levelConfig: VipLevelConfigEntity?,
  currentUser: UserEntity?,
  onItemClick: (VipOutfitCategory) -> Unit
) {
  val rows = remember { VipOutfitCategory.ordered.chunked(3) }
  Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
    rows.forEach { rowItems ->
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        rowItems.forEach { category ->
          VipOutfitGridCard(
            category = category,
            selectedLevel = selectedLevel,
            tierTheme = tierTheme,
            levelConfig = levelConfig,
            userAvatarUrl = currentUser?.avatarUrl,
            onClick = { onItemClick(category) },
            modifier = Modifier.weight(1f)
          )
        }
      }
    }
  }
}

@Composable
private fun VipOutfitGridCard(
  category: VipOutfitCategory,
  selectedLevel: Int,
  tierTheme: VipTierVisualTheme,
  levelConfig: VipLevelConfigEntity?,
  userAvatarUrl: String?,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val tierMedia = remember(selectedLevel) { vipTierMediaFor(selectedLevel) }
  val colorFilter = remember(selectedLevel, tierMedia.applyColorTint) {
    if (tierMedia.applyColorTint) tierTheme.artworkColorFilter() else null
  }

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = Color.Transparent,
    border = BorderStroke(1.dp, Brush.verticalGradient(listOf(tierTheme.accentBright.copy(alpha = 0.85f), tierTheme.accentDeep))),
    modifier = modifier
      .height(118.dp)
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onClick)
      .testTag("vip_outfit_item_${category.name.lowercase()}")
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Brush.verticalGradient(listOf(tierTheme.cardTop.copy(alpha = 0.82f), tierTheme.cardMid.copy(alpha = 0.90f), tierTheme.cardBottom)))
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val c = 10.dp.toPx()
        val p = 4.dp.toPx()
        val stroke = Stroke(width = 1.2.dp.toPx())
        val path = Path().apply {
          moveTo(p, p + c); lineTo(p, p); lineTo(p + c, p)
          moveTo(size.width - p - c, p); lineTo(size.width - p, p); lineTo(size.width - p, p + c)
          moveTo(p, size.height - p - c); lineTo(p, size.height - p); lineTo(p + c, size.height - p)
          moveTo(size.width - p - c, size.height - p); lineTo(size.width - p, size.height - p); lineTo(size.width - p, size.height - p - c)
        }
        drawPath(path, color = tierTheme.accentBright.copy(alpha = 0.55f), style = stroke)
      }

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 9.dp)
      ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().weight(1f)) {
          VipOutfitItemArtwork(
            category = category,
            level = selectedLevel,
            tierTheme = tierTheme,
            levelConfig = levelConfig,
            userAvatarUrl = userAvatarUrl,
            colorFilter = colorFilter
          )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
          text = category.displayName,
          color = tierTheme.accentBright,
          fontSize = 10.5.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          textAlign = TextAlign.Center
        )
      }
    }
  }
}

/**
 * Shared VIP outfit artwork renderer used identically in BOTH VIP Center and Backpack
 * so every owned VIP Frame, Highlight Name, Badge, Profile Card, Chat Bubble, Tag, Entrance,
 * Voice Wave, and Ride looks 100% consistent across the app.
 */
@Composable
fun VipOutfitItemArtwork(
  category: VipOutfitCategory,
  level: Int,
  tierTheme: VipTierVisualTheme = VipTierThemes.forLevel(level),
  levelConfig: VipLevelConfigEntity? = null,
  userAvatarUrl: String? = null,
  colorFilter: ColorFilter? = null,
  modifier: Modifier = Modifier
) {
  val tierMedia = remember(level) { vipTierMediaFor(level) }
  val resolvedFilter = colorFilter ?: remember(level, tierMedia.applyColorTint) {
    if (tierMedia.applyColorTint) tierTheme.artworkColorFilter() else null
  }
  Box(contentAlignment = Alignment.Center, modifier = modifier) {
    when (category) {
      VipOutfitCategory.HIGHLIGHT_NAME -> {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = tierTheme.pillBg.copy(alpha = 0.92f),
          border = BorderStroke(1.dp, Brush.horizontalGradient(listOf(tierTheme.accentBright, tierTheme.accentPrimary)))
        ) {
          Text(
            text = "MILO VIP$level",
            color = tierTheme.accentBright,
            fontSize = 10.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.5.sp,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
          )
        }
      }
      VipOutfitCategory.BADGE -> {
        val customUrl = levelConfig?.badgeIconUrl.orEmpty()
        if (customUrl.isNotBlank()) {
          LivoMediaImage(model = customUrl, contentDescription = "VIP Badge", contentScale = ContentScale.Fit, modifier = Modifier.size(58.dp))
        } else {
          Image(
            painter = painterResource(id = tierMedia.badgeRes),
            contentDescription = "VIP $level Badge",
            contentScale = ContentScale.Fit,
            colorFilter = resolvedFilter,
            modifier = Modifier.size(62.dp)
          )
        }
      }
      VipOutfitCategory.AVATAR_FRAME -> {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(66.dp)) {
          UserAvatar(photoUrl = userAvatarUrl, equippedFrameId = null, size = 38.dp)
          Image(
            painter = painterResource(id = tierMedia.avatarFrameRes),
            contentDescription = "VIP $level Avatar Frame",
            contentScale = ContentScale.Fit,
            colorFilter = resolvedFilter,
            modifier = Modifier.fillMaxSize()
          )
        }
      }
      VipOutfitCategory.PROFILE_CARD -> {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(54.dp)) {
          UserAvatar(
            photoUrl = userAvatarUrl,
            equippedFrameId = null,
            size = 24.dp,
            modifier = Modifier.offset(y = (-1).dp)
          )
          Image(
            painter = painterResource(id = tierMedia.profileCardRes),
            contentDescription = "VIP $level Profile Card",
            contentScale = ContentScale.Fit,
            colorFilter = resolvedFilter,
            modifier = Modifier.fillMaxSize()
          )
        }
      }
      VipOutfitCategory.CHAT_BUBBLE -> {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth(0.92f).height(50.dp)) {
          Image(
            painter = painterResource(id = tierMedia.chatBubbleRes),
            contentDescription = "VIP $level Chat Bubble",
            contentScale = ContentScale.Fit,
            colorFilter = resolvedFilter,
            modifier = Modifier.fillMaxSize()
          )
          Text(
            text = "Hi!",
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold
          )
        }
      }
      VipOutfitCategory.TAG -> {
        Image(
          painter = painterResource(id = tierMedia.tagRes),
          contentDescription = "VIP $level Tag",
          contentScale = ContentScale.Fit,
          colorFilter = resolvedFilter,
          modifier = Modifier.fillMaxWidth(0.90f).height(34.dp)
        )
      }
      VipOutfitCategory.ENTRANCE -> {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = Color.Transparent,
          border = BorderStroke(1.dp, tierTheme.accentBright),
          modifier = Modifier.fillMaxWidth(0.95f)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .background(
                Brush.horizontalGradient(
                  listOf(tierTheme.accentDeep, tierTheme.cardMid, tierTheme.bgDark.copy(alpha = 0.9f))
                )
              )
              .padding(horizontal = 5.dp, vertical = 5.dp)
          ) {
            UserAvatar(photoUrl = userAvatarUrl, equippedFrameId = null, size = 20.dp)
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = "Welcome",
              color = tierTheme.accentBright,
              fontSize = 9.sp,
              fontWeight = FontWeight.ExtraBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
      }
      VipOutfitCategory.VOICE_WAVE -> {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(62.dp)) {
          Image(
            painter = painterResource(id = tierMedia.voiceWaveRes),
            contentDescription = "VIP $level Voice Wave",
            contentScale = ContentScale.Fit,
            colorFilter = resolvedFilter,
            modifier = Modifier.fillMaxSize()
          )
          UserAvatar(photoUrl = userAvatarUrl, equippedFrameId = null, size = 26.dp)
        }
      }
      VipOutfitCategory.RIDE -> {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(width = 76.dp, height = 52.dp)) {
          Image(
            painter = painterResource(id = tierMedia.rideThumbRes),
            contentDescription = "VIP $level Ride",
            contentScale = ContentScale.Crop,
            colorFilter = resolvedFilter,
            modifier = Modifier
              .fillMaxSize()
              .clip(RoundedCornerShape(8.dp))
              .border(1.dp, tierTheme.accentBright, RoundedCornerShape(8.dp))
          )
          Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.58f),
            border = BorderStroke(0.9.dp, tierTheme.accentBright),
            modifier = Modifier.size(22.dp)
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(Icons.Filled.PlayArrow, contentDescription = "Play ride", tint = tierTheme.accentBright, modifier = Modifier.size(14.dp))
            }
          }
        }
      }
    }
  }
}

@Composable
private fun VipPrivilegesGrid(
  selectedLevel: Int,
  activeVipLevel: Int,
  vipExtras: UserVipExtras,
  onPrivilegeClick: (VipPrivilegeSpec) -> Unit
) {
  val rows = remember { VipPrivilegeCatalog.all.chunked(3) }
  Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
    rows.forEach { rowSpecs ->
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        rowSpecs.forEach { spec ->
          val unlockedAtSelectedTier = selectedLevel >= spec.minVipLevel
          val ownedByUser = activeVipLevel >= spec.minVipLevel
          val toggleOn = spec.isToggleable && ownedByUser && (vipExtras.privilegeToggles[spec.key] ?: false)
          VipPrivilegeEmblem(
            spec = spec,
            isGold = unlockedAtSelectedTier,
            isOwned = ownedByUser,
            isToggleOn = toggleOn,
            onClick = { onPrivilegeClick(spec) },
            modifier = Modifier.weight(1f)
          )
        }
        repeat(3 - rowSpecs.size) { Spacer(modifier = Modifier.weight(1f)) }
      }
    }
  }
}

@Composable
private fun VipPrivilegeEmblem(
  spec: VipPrivilegeSpec,
  isGold: Boolean,
  isOwned: Boolean,
  isToggleOn: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  // Exact Image 3 Silver Metallic Coiled Dragon Medallions (golden tint when unlocked!)
  val labelColor = if (isGold) Color(0xFFF3E5C0) else Color(0xFFCFC8B8)

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = modifier
      .defaultMinSize(minHeight = 48.dp)
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onClick)
      .padding(vertical = 6.dp, horizontal = 2.dp)
      .testTag("vip_privilege_${spec.key.lowercase()}")
  ) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(88.dp)) {
      if (isGold) {
        // Warm golden halo behind unlocked dragon medallion
        Canvas(modifier = Modifier.fillMaxSize()) {
          drawCircle(
            brush = Brush.radialGradient(
              listOf(Color(0x55FFD54F), Color.Transparent)
            ),
            radius = size.minDimension * 0.50f
          )
        }
      }
      Image(
        painter = painterResource(id = R.drawable.vip_dragon_medallion),
        contentDescription = spec.title,
        contentScale = ContentScale.Fit,
        colorFilter = if (isGold) ColorFilter.tint(Color(0xFFFFD54F), BlendMode.Modulate) else null,
        modifier = Modifier
          .fillMaxSize()
          .alpha(if (isGold) 1f else 0.96f)
      )
      // Real metallic sculpted vector emblem inside the dragon medallion (zero raw emojis across VIP 1–7)
      val sealBrush = if (isGold) {
        Brush.radialGradient(listOf(Color(0xFF4A320C), Color(0xFF1F1405)))
      } else {
        Brush.radialGradient(listOf(Color(0xFF2D333B), Color(0xFF13161A)))
      }
      val iconTint = if (isGold) Color(0xFFFFE58F) else Color(0xFFCBD5E1)
      val ringBorder = if (isGold) Color(0xFFFFD54F).copy(alpha = 0.85f) else Color(0xFF94A3B8).copy(alpha = 0.65f)
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .offset(x = 1.dp, y = 4.dp)
          .size(40.dp)
          .clip(CircleShape)
          .background(sealBrush)
          .border(1.1.dp, ringBorder, CircleShape)
      ) {
        Icon(
          imageVector = vipPrivilegeVectorIcon(spec.key),
          contentDescription = spec.title,
          tint = iconTint,
          modifier = Modifier.size(22.dp)
        )
      }
      if (!isGold) {
        Surface(
          shape = CircleShape,
          color = Color.Black.copy(alpha = 0.78f),
          border = BorderStroke(0.7.dp, Color(0xFFB0BEC5)),
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .offset(x = (-6).dp, y = (-6).dp)
            .size(18.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Lock, contentDescription = "Locked", tint = Color(0xFFE2E8F0), modifier = Modifier.size(10.dp))
          }
        }
      } else if (isToggleOn || (spec.key == "DAILY_COINS" && isOwned)) {
        Surface(
          shape = CircleShape,
          color = Color(0xFF1A3A1E),
          border = BorderStroke(0.8.dp, Color(0xFF81C784)),
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .offset(x = (-6).dp, y = (-6).dp)
            .size(18.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.CheckCircle, contentDescription = "Active", tint = Color(0xFF81C784), modifier = Modifier.size(12.dp))
          }
        }
      }
    }
    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = spec.title,
      color = labelColor,
      fontSize = 11.5.sp,
      fontWeight = if (isGold) FontWeight.Bold else FontWeight.Medium,
      textAlign = TextAlign.Center,
      maxLines = 2,
      lineHeight = 13.sp,
      overflow = TextOverflow.Ellipsis
    )
  }
}

@Composable
private fun VipStickyBottomDock(
  tierTheme: VipTierVisualTheme,
  levelPackages: List<VipPackageEntity>,
  selectedDuration: Int,
  grossCoins: Long,
  renewalCoins: Long,
  netCoins: Long,
  proratedCredit: Long,
  balance: Long,
  isSameActiveTier: Boolean,
  isDowngrade: Boolean,
  isProcessing: Boolean,
  canPurchase: Boolean,
  onSelectDuration: (Int) -> Unit,
  onWalletClick: () -> Unit,
  onGiveClick: () -> Unit,
  onPurchaseClick: () -> Unit
) {
  Surface(
    color = Color(0xF0141006),
    shadowElevation = 14.dp,
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
      // Exact Image 3 Right-Aligned Dark Renewal Price Bubble
      Row(
        horizontalArrangement = Arrangement.End,
        modifier = Modifier.fillMaxWidth()
      ) {
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = Color(0xFF0A0906),
          border = BorderStroke(0.6.dp, Color(0x55E5C158))
        ) {
          Text(
            text = if (proratedCredit > 0L) {
              "Upgrade credit: -${String.format("%,d", proratedCredit)} 🪙"
            } else {
              "Renewal price: ${String.format("%,d", renewalCoins)} 🪙 /${selectedDuration}days"
            },
            color = if (proratedCredit > 0L) Color(0xFF81C784) else Color(0xFFE5C158),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
          )
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      if (levelPackages.size > 1) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
          items(levelPackages, key = { it.id }) { pkg ->
            val selected = pkg.durationDays == selectedDuration
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = if (selected) Color(0xFF4F3810) else Color(0xFF1F1A0D),
              border = BorderStroke(0.9.dp, if (selected) Color(0xFFFFD54F) else Color(0x44C8A24A)),
              modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .clickable { onSelectDuration(pkg.durationDays) }
                .testTag("vip_duration_${pkg.durationDays}")
                .wrapContentHeight(Alignment.CenterVertically)
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                Text("${pkg.durationDays}d", color = if (selected) Color(0xFFFFF59D) else Color(0xFFCFC8B8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                if (pkg.discountPercent > 0) {
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("-${pkg.discountPercent}%", color = Color(0xFF81C784), fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold)
                }
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(8.dp))
      }

      // Exact Image 3 Golden Metallic Capsule Bar with White Split Pill (Give | Purchase)
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.Transparent,
        shadowElevation = 8.dp,
        modifier = Modifier
          .fillMaxWidth()
          .height(58.dp)
          .clip(RoundedCornerShape(999.dp))
          .background(
            Brush.horizontalGradient(
              listOf(Color(0xFFD6A442), Color(0xFFB38632), Color(0xFF7B5B20))
            )
          )
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxSize()
            .padding(start = 18.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .weight(1f)
              .fillMaxHeight()
              .clickable(onClick = onWalletClick)
          ) {
            Text(
              text = "${String.format("%,d", netCoins)}",
              color = Color.White,
              fontSize = 18.sp,
              fontWeight = FontWeight.Black,
              maxLines = 1
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
              text = "🪙 /${selectedDuration}days",
              color = Color(0xFFFFF3C4),
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1
            )
          }

          // White Split Pill: Give | Purchase (Image 3)
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color(0xFFFDF8EC),
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxHeight()
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.fillMaxHeight()
            ) {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .fillMaxHeight()
                  .width(68.dp)
                  .clickable(enabled = !isProcessing && canPurchase, onClick = onGiveClick)
                  .testTag("vip_give_button")
              ) {
                Text(
                  text = "Give",
                  color = Color(0xFF7A5317),
                  fontSize = 14.5.sp,
                  fontWeight = FontWeight.Bold
                )
              }

              Box(
                modifier = Modifier
                  .width(1.dp)
                  .height(22.dp)
                  .background(Color(0x557A5317))
              )

              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .fillMaxHeight()
                  .width(102.dp)
                  .clickable(enabled = !isProcessing, onClick = onPurchaseClick)
                  .testTag("vip_purchase_button")
              ) {
                if (isProcessing) {
                  CircularProgressIndicator(strokeWidth = 2.dp, color = Color(0xFF7A5317), modifier = Modifier.size(18.dp))
                } else {
                  Text(
                    text = when {
                      isDowngrade -> "Higher"
                      isSameActiveTier -> "Renew"
                      else -> "Purchase"
                    },
                    color = if (canPurchase && !isDowngrade) Color(0xFF7A5317) else Color(0xFF6B7280),
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold
                  )
                }
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = if (balance < netCoins) {
          "Insufficient balance • Tap price to recharge  |  Gifts are not eligible for renewal discount"
        } else {
          "Gifts are not eligible for renewal discount"
        },
        color = if (balance < netCoins) Color(0xFFFFB74D) else Color(0xFF8C8575),
        fontSize = 11.sp,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

private fun vipPrivilegeVectorIcon(key: String): ImageVector = when (key.uppercase()) {
  "EXCLUSIVE_GIFT" -> Icons.Filled.CardGiftcard
  "MIC_EMOJI" -> Icons.Filled.Mood
  "PRIORITY_ROOM" -> Icons.Filled.Bolt
  "COLOR_NAME" -> Icons.Filled.Palette
  "ANIMATED_AVATAR" -> Icons.Filled.SlowMotionVideo
  "CUSTOM_BG" -> Icons.Filled.Wallpaper
  "BULLET_CHAT" -> Icons.Filled.Forum
  "VIEW_VISITORS" -> Icons.Filled.Visibility
  "ANTI_INVITE" -> Icons.Filled.Block
  "INVISIBLE" -> Icons.Filled.VisibilityOff
  "ANONYMOUS_RANK" -> Icons.Filled.PersonOff
  "STORE_DISCOUNT" -> Icons.Filled.Sell
  "ANTI_KICK" -> Icons.Filled.Shield
  "ANTI_FOLLOW" -> Icons.Filled.Lock
  "ANTI_MUTE" -> Icons.Filled.MicOff
  "MIC_PROTECT" -> Icons.Filled.WorkspacePremium
  "DAILY_COINS" -> Icons.Filled.MonetizationOn
  else -> Icons.Filled.WorkspacePremium
}

