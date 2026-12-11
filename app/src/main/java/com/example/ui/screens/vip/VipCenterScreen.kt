package com.example.ui.screens.vip

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.VipCatalog
import com.example.data.model.isSuperOfficialAdmin
import com.example.data.repository.LivoRepository
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun VipCenterScreen(
  repository: LivoRepository,
  onBackClick: () -> Unit,
  onNavigateToWallet: () -> Unit
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val themeState = LocalLivoThemeState.current
  val currentUser by repository.currentUser.collectAsState()
  val userId = currentUser?.id ?: ""

  val wallet by repository.observeWallet(userId).collectAsState(initial = null)
  val userVip by repository.vip.observeUserVip(userId).collectAsState(initial = null)
  val vipLevels by repository.vip.observeVipLevels().collectAsState(initial = emptyList())
  val vipPackages by repository.vip.observeVipPackages().collectAsState(initial = emptyList())
  val vipBenefits by repository.vip.observeVipBenefits().collectAsState(initial = emptyList())
  val vipTxs by repository.vip.observeVipTransactions(userId).collectAsState(initial = emptyList())
  val vipAlerts by repository.vip.observeVipNotifications(userId).collectAsState(initial = emptyList())
  val sysSettings by repository.superAdmin.observeSystemSettings()
    .collectAsState(initial = com.example.data.model.SystemSettingsEntity())
  val isOfficial = currentUser?.isSuperOfficialAdmin() == true

  val now = System.currentTimeMillis()
  val activeVipLevel = if (userVip != null && userVip!!.status == "ACTIVE" && userVip!!.expiresAt > now) {
    userVip!!.vipLevel
  } else 0

  var selectedLevel by remember(activeVipLevel) {
    mutableStateOf(if (activeVipLevel in 1..7) activeVipLevel else 1)
  }
  var selectedDuration by remember { mutableStateOf(30) }
  var isProcessing by remember { mutableStateOf(false) }

  val tierConfig = vipLevels.firstOrNull { it.level == selectedLevel }
  val tierStyle = VipCatalog.styleFor(selectedLevel)
  val selectedPkg = vipPackages.firstOrNull { it.vipLevel == selectedLevel && it.durationDays == selectedDuration }
    ?: vipPackages.firstOrNull { it.vipLevel == selectedLevel }

  val proratedCredit = if (activeVipLevel in 1..7 && selectedLevel > activeVipLevel) {
    repository.vip.calculateProratedCredit(userVip, selectedLevel, now)
  } else 0L
  val grossCoins = selectedPkg?.coinPrice ?: tierStyle.base30dCoins
  val netCoins = (grossCoins - proratedCredit).coerceAtLeast(0L)
  val balance = wallet?.balance ?: 0L

  val dateFmt = remember { SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()) }

  Scaffold(
    topBar = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
      ) {
        LivoTopBar(
          title = "VIP Center",
          onBackClick = onBackClick,
          actions = {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = themeState.cardColor,
              border = BorderStroke(0.8.dp, themeState.borderColor),
              modifier = Modifier
                .clickable(onClick = onNavigateToWallet)
                .padding(end = 10.dp)
            ) {
              Text(
                text = "🪙 ${String.format("%,d", balance)}",
                color = LivoGold,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
              )
            }
          }
        )
      }
    },
    containerColor = themeState.screenContainerColor
  ) { innerPadding ->
    if (!sysSettings.vipStoreEnabled && !isOfficial) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
          .padding(24.dp)
      ) {
        Card(
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = themeState.elevatedCardColor),
          border = BorderStroke(1.dp, themeState.borderColor),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(24.dp)
          ) {
            Icon(
              imageVector = Icons.Default.WorkspacePremium,
              contentDescription = "VIP Store Closed",
              tint = LivoGold,
              modifier = Modifier.size(44.dp)
            )
            Text("VIP Store Unavailable", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(
              "The VIP Store is temporarily paused by administration. Your active VIP perks remain unaffected.",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontSize = 13.sp
            )
          }
        }
      }
      return@Scaffold
    }

    LazyColumn(
      contentPadding = PaddingValues(14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
    ) {
      // Current Active Status Card
      item {
        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = themeState.elevatedCardColor),
          border = BorderStroke(
            1.dp,
            if (activeVipLevel > 0) Color(VipCatalog.styleFor(activeVipLevel).glowHex) else themeState.borderColor
          ),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              VipFrameAvatar(
                avatarUrl = currentUser?.avatarUrl ?: "",
                vipLevel = activeVipLevel,
                fallbackFrameId = currentUser?.equippedFrameId,
                size = 54.dp
              )
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(
                    text = currentUser?.nickname ?: "Member",
                    color = vipNameColor(activeVipLevel, MaterialTheme.colorScheme.onSurface),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  if (activeVipLevel > 0) VipBadgePill(vipLevel = activeVipLevel, compact = true)
                }
                if (activeVipLevel > 0 && userVip != null) {
                  val remDays = ((userVip!!.expiresAt - now) / 86_400_000L).coerceAtLeast(0L)
                  val remHours = (((userVip!!.expiresAt - now) % 86_400_000L) / 3_600_000L).coerceAtLeast(0L)
                  Text(
                    text = "Active • Expires ${dateFmt.format(Date(userVip!!.expiresAt))} (${remDays}d ${remHours}h left)",
                    color = SpeakingGreen,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                  )
                } else {
                  Text(
                    text = "No active VIP • Choose VIP 1–7 below",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                  )
                }
              }
            }

            if (activeVipLevel > 0 && userVip != null) {
              Spacer(modifier = Modifier.height(10.dp))
              HorizontalDivider(color = themeState.borderColor)
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(top = 6.dp)
              ) {
                Text("Room Entry Animation", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                Switch(
                  checked = userVip!!.showEntryAnimation,
                  onCheckedChange = { enabled ->
                    coroutineScope.launch { repository.vip.toggleEntryAnimation(enabled) }
                  }
                )
              }
            }
          }
        }
      }

      // VIP 1 - VIP 7 Tier Selector
      item {
        Text(
          text = "Select VIP Tier (1–7)",
          color = MaterialTheme.colorScheme.onBackground,
          fontWeight = FontWeight.Bold,
          fontSize = 14.sp
        )
        Spacer(modifier = Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items((1..7).toList()) { lvl ->
            val st = VipCatalog.styleFor(lvl)
            val isSelected = selectedLevel == lvl
            Surface(
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(if (isSelected) 2.dp else 0.8.dp, if (isSelected) Color(st.glowHex) else themeState.borderColor),
              color = Color.Transparent,
              modifier = Modifier
                .clickable { selectedLevel = lvl }
                .testTag("vip_tier_tab_$lvl")
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                  .background(
                    Brush.horizontalGradient(
                      if (isSelected) listOf(Color(st.primaryHex), Color(st.secondaryHex))
                      else listOf(themeState.cardColor, themeState.cardColor)
                    )
                  )
                  .padding(horizontal = 12.dp, vertical = 8.dp)
              ) {
                Text(st.badgeEmoji, fontSize = 14.sp)
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                  text = "VIP $lvl",
                  color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 12.sp
                )
              }
            }
          }
        }
      }

      // Visual VIP Showcase Card
      item {
        val cardBrush = Brush.linearGradient(
          listOf(Color(tierStyle.secondaryHex), Color(tierStyle.primaryHex), Color(0xFF0B1020))
        )
        Card(
          shape = RoundedCornerShape(20.dp),
          border = BorderStroke(1.5.dp, Color(tierStyle.glowHex)),
          colors = CardDefaults.cardColors(containerColor = Color.Transparent),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier
              .background(cardBrush)
              .padding(16.dp)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                VipFrameAvatar(
                  avatarUrl = currentUser?.avatarUrl ?: "",
                  vipLevel = selectedLevel,
                  size = 62.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                  VipBadgePill(vipLevel = selectedLevel)
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = tierConfig?.name ?: tierStyle.name,
                    color = Color(tierStyle.nameColorHex),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp
                  )
                  Text(
                    text = tierConfig?.entranceStyle ?: tierStyle.entranceTitle,
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 11.sp
                  )
                }
              }
              Text(tierStyle.badgeEmoji, fontSize = 32.sp)
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
              text = "Exclusive VIP $selectedLevel Privileges",
              color = Color.White,
              fontWeight = FontWeight.Bold,
              fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            val levelBenefits = vipBenefits.filter { it.vipLevel == selectedLevel }
            if (levelBenefits.isNotEmpty()) {
              levelBenefits.forEach { perk ->
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.padding(vertical = 2.dp)
                ) {
                  Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = Color(tierStyle.glowHex),
                    modifier = Modifier.size(14.dp)
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(perk.title, color = Color.White.copy(alpha = 0.94f), fontSize = 12.sp)
                }
              }
            } else {
              tierStyle.perks.forEach { perk ->
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.padding(vertical = 2.dp)
                ) {
                  Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(tierStyle.glowHex), modifier = Modifier.size(14.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(perk, color = Color.White.copy(alpha = 0.94f), fontSize = 12.sp)
                }
              }
            }
          }
        }
      }

      // Duration Packages & Checkout
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
          border = BorderStroke(0.8.dp, themeState.borderColor),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp)) {
            Text(
              text = "Choose Duration",
              color = MaterialTheme.colorScheme.onSurface,
              fontWeight = FontWeight.Bold,
              fontSize = 14.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(VipCatalog.durations) { (days, label) ->
                val pkg = vipPackages.firstOrNull { it.vipLevel == selectedLevel && it.durationDays == days }
                val chosen = selectedDuration == days
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = if (chosen) LivoViolet.copy(alpha = 0.25f) else themeState.elevatedCardColor,
                  border = BorderStroke(1.dp, if (chosen) LivoViolet else themeState.borderColor),
                  modifier = Modifier
                    .clickable { selectedDuration = days }
                    .testTag("vip_duration_$days")
                ) {
                  Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                  ) {
                    Text(label, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text(
                      text = "${String.format("%,d", pkg?.coinPrice ?: tierStyle.base30dCoins)} 🪙",
                      color = LivoGold,
                      fontSize = 10.sp,
                      fontWeight = FontWeight.SemiBold
                    )
                    if ((pkg?.discountPercent ?: 0) > 0) {
                      Text("-${pkg!!.discountPercent}%", color = SpeakingGreen, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                  }
                }
              }
            }

            if (proratedCredit > 0L) {
              Spacer(modifier = Modifier.height(10.dp))
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = SpeakingGreen.copy(alpha = 0.16f),
                modifier = Modifier.fillMaxWidth()
              ) {
                Text(
                  text = "Upgrade Credit Applied: -${String.format("%,d", proratedCredit)} 🪙 from active VIP $activeVipLevel",
                  color = SpeakingGreen,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.SemiBold,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
              }
            }

            Spacer(modifier = Modifier.height(12.dp))
            val actionLabel = when {
              !sysSettings.vipPurchaseEnabled && !isOfficial -> "VIP Purchases Paused"
              selectedPkg == null -> "Tier Package Unavailable"
              activeVipLevel == 0 -> "Activate VIP $selectedLevel"
              selectedLevel == activeVipLevel -> "Renew VIP $selectedLevel (+${selectedDuration}d)"
              selectedLevel > activeVipLevel -> "Upgrade to VIP $selectedLevel"
              else -> "Active VIP $activeVipLevel Higher"
            }
            val canPurchase = !isProcessing &&
              (sysSettings.vipPurchaseEnabled || isOfficial) &&
              selectedPkg != null &&
              (activeVipLevel == 0 || selectedLevel >= activeVipLevel)

            Button(
              onClick = {
                if (balance < netCoins) {
                  Toast.makeText(context, "Insufficient Coins. Recharge in Wallet first.", Toast.LENGTH_SHORT).show()
                  onNavigateToWallet()
                  return@Button
                }
                isProcessing = true
                coroutineScope.launch {
                  val res = repository.vip.purchaseOrUpgradeVip(selectedLevel, selectedDuration)
                  isProcessing = false
                  res.onSuccess {
                    Toast.makeText(context, "VIP $selectedLevel activated! Items unlocked in Backpack.", Toast.LENGTH_LONG).show()
                  }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "VIP purchase failed", Toast.LENGTH_SHORT).show()
                  }
                }
              },
              enabled = canPurchase,
              shape = RoundedCornerShape(14.dp),
              colors = ButtonDefaults.buttonColors(
                containerColor = Color(tierStyle.primaryHex)
              ),
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("vip_purchase_button")
            ) {
              if (isProcessing) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp))
              } else {
                Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = "$actionLabel • ${String.format("%,d", netCoins)} 🪙",
                  color = Color.White,
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 13.sp
                )
              }
            }
          }
        }
      }

      // Alerts & Transactions
      if (vipAlerts.isNotEmpty()) {
        item {
          Text("VIP Alerts", color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        items(vipAlerts.take(5), key = { it.id }) { alert ->
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = themeState.cardColor,
            border = BorderStroke(0.6.dp, themeState.borderColor),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
              Icon(Icons.Default.Notifications, contentDescription = null, tint = LivoGold, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(alert.title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text(alert.message, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
              }
            }
          }
        }
      }

      if (vipTxs.isNotEmpty()) {
        item {
          Text("VIP History", color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        items(vipTxs.take(10), key = { it.id }) { tx ->
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = themeState.cardColor,
            border = BorderStroke(0.6.dp, themeState.borderColor),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.padding(10.dp)
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "VIP ${tx.vipLevel} • ${tx.actionType} (${tx.durationDays}d)",
                  color = MaterialTheme.colorScheme.onSurface,
                  fontWeight = FontWeight.Bold,
                  fontSize = 12.sp
                )
                Text(tx.notes, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
              }
              Text(
                text = if (tx.netCoinsCharged > 0L) "-${String.format("%,d", tx.netCoinsCharged)} 🪙" else "Official",
                color = if (tx.netCoinsCharged > 0L) LivoGold else SpeakingGreen,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
              )
            }
          }
        }
      }
    }
  }
}
