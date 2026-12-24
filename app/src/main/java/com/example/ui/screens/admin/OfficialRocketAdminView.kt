package com.example.ui.screens.admin

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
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
import com.example.data.repository.LivoRepository
import com.example.data.repository.RocketLevelConfig
import com.example.ui.screens.enterprise.EnterpriseColors
import com.example.ui.screens.enterprise.enterpriseTextFieldColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun OfficialRocketAdminView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val settings by repository.rocketLaunch.settings.collectAsState()
  val levels by repository.rocketLaunch.levels.collectAsState()
  val history by repository.rocketLaunch.launchHistory.collectAsState()

  var subTab by remember { mutableIntStateOf(0) } // 0=General, 1=Levels, 2=Owner, 3=Members, 4=Rules, 5=History
  val timeFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

  Column(modifier = Modifier.fillMaxSize()) {
    ScrollableTabRow(
      selectedTabIndex = subTab,
      containerColor = EnterpriseColors.SurfaceSidebar,
      contentColor = EnterpriseColors.GoldBright
    ) {
      listOf("General", "Levels", "Owner", "Members", "Rules", "History").forEachIndexed { idx, label ->
        Tab(
          selected = subTab == idx,
          onClick = { subTab = idx },
          text = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
          modifier = Modifier.testTag("rocket_admin_subtab_$idx")
        )
      }
    }

    when (subTab) {
      0 -> {
        var sysEnabled by remember(settings) { mutableStateOf(settings.systemEnabled) }
        var btnEnabled by remember(settings) { mutableStateOf(settings.roomButtonEnabled) }
        var animEnabled by remember(settings) { mutableStateOf(settings.animationEnabled) }
        var soundEnabled by remember(settings) { mutableStateOf(settings.soundEnabled) }
        var countdown by remember(settings) { mutableStateOf(settings.launchCountdownSec.toString()) }
        var minParticipants by remember(settings) { mutableStateOf(settings.minRoomParticipants.toString()) }
        LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
          item {
            Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(14.dp)) {
                Text("General Rocket Settings", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                RocketAdminSwitchRow("Enable Rocket Launch System", sysEnabled) { sysEnabled = it }
                RocketAdminSwitchRow("Show In-Room Rocket Button", btnEnabled) { btnEnabled = it }
                RocketAdminSwitchRow("Enable Launch Animation", animEnabled) { animEnabled = it }
                RocketAdminSwitchRow("Enable Launch Sound", soundEnabled) { soundEnabled = it }
                OutlinedTextField(value = countdown, onValueChange = { countdown = it.filter(Char::isDigit) }, label = { Text("Launch Countdown (seconds)") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = minParticipants, onValueChange = { minParticipants = it.filter(Char::isDigit) }, label = { Text("Min Room Participants") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                  val actor = currentUser ?: return@Button
                  scope.launch {
                    val res = repository.rocketLaunch.saveSettings(
                      actor,
                      settings.copy(
                        systemEnabled = sysEnabled,
                        roomButtonEnabled = btnEnabled,
                        animationEnabled = animEnabled,
                        soundEnabled = soundEnabled,
                        launchCountdownSec = countdown.toIntOrNull() ?: 5,
                        minRoomParticipants = minParticipants.toIntOrNull() ?: 1
                      )
                    )
                    Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                  }
                }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Save General Settings", fontWeight = FontWeight.Bold) }
              }
            }
          }
        }
      }
      1 -> {
        var editing by remember { mutableStateOf<RocketLevelConfig?>(null) }
        LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
          item {
            Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
              Text("Rocket Levels (${levels.size})", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
              Button(onClick = {
                val next = (levels.maxOfOrNull { it.level } ?: 0) + 1
                editing = RocketLevelConfig(next, "Lv.$next Rocket", next * 100_000L, next * 5_000L, next * 500L, 20, "🚀", true)
              }) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add", fontSize = 11.sp)
              }
            }
          }
          items(levels, key = { it.level }) { lvl ->
            Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), border = BorderStroke(0.7.dp, EnterpriseColors.GoldBorder), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.padding(12.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("${lvl.iconEmoji} Lv.${lvl.level} — ${lvl.name}", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                  Text("Goal: ${String.format("%,d", lvl.requiredCoins)} • Owner: +${lvl.ownerRewardCoins} • Members: +${lvl.memberRewardCoinsEach} (max ${lvl.maxRecipients})", color = EnterpriseColors.GoldBright, fontSize = 10.5.sp)
                }
                TextButton(onClick = { editing = lvl }) { Text("Edit", fontSize = 11.sp) }
                if (levels.size > 1) {
                  IconButton(onClick = {
                    val actor = currentUser ?: return@IconButton
                    scope.launch {
                      val res = repository.rocketLaunch.deleteLevel(actor, lvl.level)
                      Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                    }
                  }) { Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFF43F5E), modifier = Modifier.size(18.dp)) }
                }
              }
            }
          }
        }
        editing?.let { lvl ->
          var name by remember(lvl.level) { mutableStateOf(lvl.name) }
          var reqCoins by remember(lvl.level) { mutableStateOf(lvl.requiredCoins.toString()) }
          var ownerRew by remember(lvl.level) { mutableStateOf(lvl.ownerRewardCoins.toString()) }
          var memberRew by remember(lvl.level) { mutableStateOf(lvl.memberRewardCoinsEach.toString()) }
          var maxRec by remember(lvl.level) { mutableStateOf(lvl.maxRecipients.toString()) }
          var icon by remember(lvl.level) { mutableStateOf(lvl.iconEmoji) }
          var enabled by remember(lvl.level) { mutableStateOf(lvl.enabled) }
          AlertDialog(
            onDismissRequest = { editing = null },
            containerColor = EnterpriseColors.SurfaceCard,
            title = { Text("Edit Rocket Lv.${lvl.level}", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold) },
            text = {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, colors = enterpriseTextFieldColors())
                OutlinedTextField(value = reqCoins, onValueChange = { reqCoins = it.filter(Char::isDigit) }, label = { Text("Required Gift Coins") }, colors = enterpriseTextFieldColors())
                OutlinedTextField(value = ownerRew, onValueChange = { ownerRew = it.filter(Char::isDigit) }, label = { Text("Owner Reward Coins") }, colors = enterpriseTextFieldColors())
                OutlinedTextField(value = memberRew, onValueChange = { memberRew = it.filter(Char::isDigit) }, label = { Text("Member Reward Each") }, colors = enterpriseTextFieldColors())
                OutlinedTextField(value = maxRec, onValueChange = { maxRec = it.filter(Char::isDigit) }, label = { Text("Max Recipients") }, colors = enterpriseTextFieldColors())
                OutlinedTextField(value = icon, onValueChange = { icon = it }, label = { Text("Icon Emoji") }, colors = enterpriseTextFieldColors())
                RocketAdminSwitchRow("Enabled", enabled) { enabled = it }
              }
            },
            confirmButton = {
              Button(onClick = {
                val actor = currentUser ?: return@Button
                scope.launch {
                  val res = repository.rocketLaunch.saveLevel(
                    actor,
                    lvl.copy(
                      name = name,
                      requiredCoins = reqCoins.toLongOrNull() ?: 10_000L,
                      ownerRewardCoins = ownerRew.toLongOrNull() ?: 0L,
                      memberRewardCoinsEach = memberRew.toLongOrNull() ?: 0L,
                      maxRecipients = maxRec.toIntOrNull() ?: 20,
                      iconEmoji = icon,
                      enabled = enabled
                    )
                  )
                  Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                  editing = null
                }
              }) { Text("Save Level") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } }
          )
        }
      }
      2 -> {
        var eligible by remember(settings) { mutableStateOf(settings.ownerRewardEligible) }
        var excludeFromPool by remember(settings) { mutableStateOf(settings.excludeOwnerFromMemberPool) }
        var maxLimit by remember(settings) { mutableStateOf(settings.ownerRewardMaxLimit.toString()) }
        LazyColumn(contentPadding = PaddingValues(14.dp), modifier = Modifier.fillMaxSize()) {
          item {
            Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(14.dp)) {
                Text("Owner Reward Rules", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                RocketAdminSwitchRow("Room Owner Eligible for Reward", eligible) { eligible = it }
                RocketAdminSwitchRow("Exclude Owner from Member Pool", excludeFromPool) { excludeFromPool = it }
                OutlinedTextField(value = maxLimit, onValueChange = { maxLimit = it.filter(Char::isDigit) }, label = { Text("Max Owner Reward Limit") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                  val actor = currentUser ?: return@Button
                  scope.launch {
                    val res = repository.rocketLaunch.saveSettings(actor, settings.copy(ownerRewardEligible = eligible, excludeOwnerFromMemberPool = excludeFromPool, ownerRewardMaxLimit = maxLimit.toLongOrNull() ?: 500_000L))
                    Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                  }
                }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Save Owner Rules", fontWeight = FontWeight.Bold) }
              }
            }
          }
        }
      }
      3 -> {
        var minR by remember(settings) { mutableStateOf(settings.minMemberRecipients.toString()) }
        var maxR by remember(settings) { mutableStateOf(settings.maxMemberRecipients.toString()) }
        var maxPerUser by remember(settings) { mutableStateOf(settings.maxRewardPerUser.toString()) }
        var priority by remember(settings) { mutableStateOf(settings.contributorPriority) }
        LazyColumn(contentPadding = PaddingValues(14.dp), modifier = Modifier.fillMaxSize()) {
          item {
            Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(14.dp)) {
                Text("Member Reward Pool Settings", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                OutlinedTextField(value = minR, onValueChange = { minR = it.filter(Char::isDigit) }, label = { Text("Min Recipients") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = maxR, onValueChange = { maxR = it.filter(Char::isDigit) }, label = { Text("Max Recipients") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = maxPerUser, onValueChange = { maxPerUser = it.filter(Char::isDigit) }, label = { Text("Max Coins per User") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
                RocketAdminSwitchRow("Prioritize Gift Contributors", priority) { priority = it }
                Button(onClick = {
                  val actor = currentUser ?: return@Button
                  scope.launch {
                    val res = repository.rocketLaunch.saveSettings(actor, settings.copy(minMemberRecipients = minR.toIntOrNull() ?: 1, maxMemberRecipients = maxR.toIntOrNull() ?: 20, maxRewardPerUser = maxPerUser.toLongOrNull() ?: 100_000L, contributorPriority = priority))
                    Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                  }
                }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Save Member Settings", fontWeight = FontWeight.Bold) }
              }
            }
          }
        }
      }
      4 -> {
        var minGift by remember(settings) { mutableStateOf(settings.minGiftContribution.toString()) }
        var cooldown by remember(settings) { mutableStateOf(settings.launchCooldownSec.toString()) }
        var autoLaunch by remember(settings) { mutableStateOf(settings.autoLaunchOnThreshold) }
        var resetAfter by remember(settings) { mutableStateOf(settings.resetProgressAfterLaunch) }
        var carry by remember(settings) { mutableStateOf(settings.carryForwardOverflow) }
        LazyColumn(contentPadding = PaddingValues(14.dp), modifier = Modifier.fillMaxSize()) {
          item {
            Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(14.dp)) {
                Text("Launch Rules & Cooldown", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                OutlinedTextField(value = minGift, onValueChange = { minGift = it.filter(Char::isDigit) }, label = { Text("Min Gift Contribution (Coins)") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = cooldown, onValueChange = { cooldown = it.filter(Char::isDigit) }, label = { Text("Launch Cooldown (seconds)") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
                RocketAdminSwitchRow("Automatic Launch on Threshold", autoLaunch) { autoLaunch = it }
                RocketAdminSwitchRow("Reset Progress After Launch", resetAfter) { resetAfter = it }
                RocketAdminSwitchRow("Carry Forward Overflow Coins", carry) { carry = it }
                Button(onClick = {
                  val actor = currentUser ?: return@Button
                  scope.launch {
                    val res = repository.rocketLaunch.saveSettings(
                      actor,
                      settings.copy(
                        minGiftContribution = minGift.toLongOrNull() ?: 100L,
                        launchCooldownSec = cooldown.toIntOrNull() ?: 30,
                        autoLaunchOnThreshold = autoLaunch,
                        resetProgressAfterLaunch = resetAfter,
                        carryForwardOverflow = carry
                      )
                    )
                    Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                  }
                }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Save Launch Rules", fontWeight = FontWeight.Bold) }
              }
            }
          }
        }
      }
      else -> {
        LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
          item { Text("Reward Launch History (${history.size})", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
          if (history.isEmpty()) {
            item { Text("No verified rocket launches recorded yet.", color = EnterpriseColors.TextMuted, fontSize = 12.sp) }
          } else {
            items(history, key = { it.launchId }) { rec ->
              Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.padding(12.dp)) {
                  Text("🚀 ${rec.roomName} (ID ${rec.roomNumber}) • Lv.${rec.rocketLevel}", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                  Text("Owner: ${rec.ownerName} (+${rec.ownerReward}) • Collected: ${String.format("%,d", rec.totalCoinsCollected)} • ${timeFmt.format(Date(rec.timestamp))}", color = EnterpriseColors.GoldBright, fontSize = 11.sp)
                  Text("Total Awarded: ${String.format("%,d", rec.totalRewardedCoins)} Coins • ${rec.recipients.size} recipients • ${rec.status}", color = Color(0xFF6EE7B7), fontSize = 10.5.sp)
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun RocketAdminSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
  Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
    Text(label, color = EnterpriseColors.TextMain, fontSize = 12.5.sp)
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
