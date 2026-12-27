package com.example.ui.screens.room

import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.RoomEntity
import com.example.data.model.UserEntity
import com.example.data.repository.LivoRepository
import com.example.data.repository.RocketLaunchRecord
import com.example.ui.components.UserAvatar
import com.example.ui.theme.LivoGold
import com.example.ui.theme.LivoGoldLight
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RocketLaunchDialog(
  room: RoomEntity,
  repository: LivoRepository,
  onOpenUserProfile: (UserEntity) -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val settings by repository.rocketLaunch.settings.collectAsState()
  val levels by repository.rocketLaunch.levels.collectAsState()
  val progressMap by repository.rocketLaunch.roomProgressMap.collectAsState()
  val contributorsMap by repository.rocketLaunch.contributorsMap.collectAsState()
  val allHistory by repository.rocketLaunch.launchHistory.collectAsState()

  val progress = progressMap[room.id] ?: repository.rocketLaunch.progressForRoom(room.id)
  val activeLevels = remember(levels) { levels.filter { it.enabled }.sortedBy { it.level } }
  var selectedTab by remember { mutableIntStateOf(0) } // 0 = Rocket Launch, 1 = Ranking
  var selectedLevelNum by remember(progress.currentLevel) { mutableIntStateOf(progress.currentLevel) }
  val displayedLevel = activeLevels.firstOrNull { it.level == selectedLevelNum }
    ?: activeLevels.firstOrNull()
    ?: repository.rocketLaunch.levelConfig(1)
  val roomContributors = remember(contributorsMap, room.id) {
    contributorsMap[room.id].orEmpty().sortedByDescending { it.coinsContributed }
  }
  val roomHistory = remember(allHistory, room.id) {
    allHistory.filter { it.roomId == room.id }
  }

  val ratio = if (displayedLevel.requiredCoins > 0L) {
    (progress.currentCoins.toFloat() / displayedLevel.requiredCoins.toFloat()).coerceIn(0f, 1f)
  } else 0f
  val remaining = (displayedLevel.requiredCoins - progress.currentCoins).coerceAtLeast(0L)
  val isReadyToLaunch = progress.currentCoins >= displayedLevel.requiredCoins &&
    displayedLevel.level == progress.currentLevel

  val infinite = rememberInfiniteTransition(label = "rocket_float")
  val floatOffset by infinite.animateFloat(
    initialValue = -5f,
    targetValue = 5f,
    animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "float_y"
  )
  var countdownSec by remember(progress.countdownEndsAt) { mutableIntStateOf(0) }
  LaunchedEffect(progress.countdownEndsAt) {
    while (true) {
      val left = ((progress.countdownEndsAt - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(0)
      countdownSec = left
      if (left <= 0) break
      delay(500)
    }
  }
  val timeFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            listOf(Color(0xFF3E1C04), Color(0xFF210B3C), Color(0xFF0A0318))
          )
        )
        .systemBarsPadding()
        .testTag("rocket_launch_dialog")
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        // Header
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("🚀", fontSize = 24.sp)
            Column {
              Text("Rocket Launch", color = Color(0xFFFFE082), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
              Text(
                "${room.title} • Lv.${progress.currentLevel} Active",
                color = Color(0xFFE9D5FF),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
          IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp).testTag("rocket_close_button")) {
            Icon(Icons.Default.Close, contentDescription = "Close Rocket Launch", tint = Color.White)
          }
        }

        // Tabs: Rocket Launch | Ranking
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
          listOf("Rocket Launch", "Ranking").forEachIndexed { idx, label ->
            val selected = selectedTab == idx
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = if (selected) LivoGold else Color(0x551F1038),
              border = BorderStroke(1.dp, if (selected) Color(0xFFFFF3B0) else LivoGold.copy(alpha = 0.4f)),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clickable { selectedTab = idx }
                .testTag(if (idx == 0) "rocket_tab_launch" else "rocket_tab_ranking")
            ) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
                Text(
                  text = label,
                  color = if (selected) Color(0xFF2B1300) else Color(0xFFFDE68A),
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 13.sp
                )
              }
            }
          }
        }

        if (selectedTab == 0) {
          LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
          ) {
            // Golden Sky Rocket Showcase Card
            item {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(22.dp))
                  .background(
                    Brush.verticalGradient(
                      listOf(Color(0xFFFFB703), Color(0xFFFB8500), Color(0xFF4A1942), Color(0xFF1A0733))
                    )
                  )
                  .border(1.5.dp, Color(0xFFFFE57F), RoundedCornerShape(22.dp))
                  .padding(18.dp)
              ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                  // Decorative stars & animated rocket
                  Box(contentAlignment = Alignment.Center, modifier = Modifier.height(110.dp).fillMaxWidth()) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                      val pts = listOf(0.12f to 0.25f, 0.26f to 0.14f, 0.78f to 0.2f, 0.88f to 0.35f, 0.2f to 0.7f, 0.82f to 0.68f)
                      pts.forEach { (fx, fy) ->
                        drawCircle(Color(0xFFFFF8DC).copy(alpha = 0.75f), radius = 4f, center = Offset(size.width * fx, size.height * fy))
                      }
                      val flamePath = Path().apply {
                        moveTo(size.width / 2f - 18f, size.height * 0.72f)
                        lineTo(size.width / 2f, size.height * 0.98f)
                        lineTo(size.width / 2f + 18f, size.height * 0.72f)
                        close()
                      }
                      drawPath(flamePath, Color(0xFFFFD166).copy(alpha = 0.8f))
                    }
                    Text(
                      text = displayedLevel.iconEmoji,
                      fontSize = 62.sp,
                      modifier = Modifier.graphicsLayer(translationY = floatOffset)
                    )
                  }
                  Text(
                    text = "Lv.${displayedLevel.level} • ${displayedLevel.name}",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp
                  )
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = if (countdownSec > 0) "Launch countdown: ${countdownSec}s"
                    else if (isReadyToLaunch) "Ready to launch!"
                    else "${String.format("%,d", remaining)} more gift coins needed",
                    color = Color(0xFFFFF3B0),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                  )
                  Spacer(modifier = Modifier.height(12.dp))
                  // Golden progress bar
                  Box(
                    modifier = Modifier
                      .fillMaxWidth()
                      .height(14.dp)
                      .clip(RoundedCornerShape(999.dp))
                      .background(Color(0x66000000))
                      .border(1.dp, Color(0xFFFFD54F), RoundedCornerShape(999.dp))
                  ) {
                    Box(
                      modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(ratio.coerceAtLeast(if (progress.currentCoins > 0L) 0.04f else 0f))
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                          Brush.horizontalGradient(listOf(Color(0xFFFFD54F), Color(0xFFFF6F00), Color(0xFFFFF176)))
                        )
                    )
                  }
                  Spacer(modifier = Modifier.height(6.dp))
                  Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(
                      "Progress: ${String.format("%,d", progress.currentCoins)}",
                      color = Color.White,
                      fontSize = 11.5.sp,
                      fontWeight = FontWeight.Bold
                    )
                    Text(
                      "Goal: ${String.format("%,d", displayedLevel.requiredCoins)} 🪙",
                      color = Color(0xFFFFE082),
                      fontSize = 11.5.sp,
                      fontWeight = FontWeight.Bold
                    )
                  }
                  if (isReadyToLaunch) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                      onClick = {
                        scope.launch {
                          val res = repository.rocketLaunch.triggerManualLaunch(repository, room)
                          Toast.makeText(
                            context,
                            res.fold({ "Rocket Lv.${it.rocketLevel} Launched & Completed!" }, { it.message ?: "Unable to launch" }),
                            Toast.LENGTH_SHORT
                          ).show()
                        }
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD54F)),
                      shape = RoundedCornerShape(14.dp),
                      modifier = Modifier.fillMaxWidth().height(48.dp).testTag("rocket_manual_launch_btn")
                    ) {
                      Icon(Icons.Default.RocketLaunch, contentDescription = null, tint = Color(0xFF2B1300))
                      Spacer(modifier = Modifier.width(6.dp))
                      Text(
                        if (countdownSec > 0) "LAUNCHING IN ${countdownSec}s" else "LAUNCH ROCKET NOW",
                        color = Color(0xFF2B1300),
                        fontWeight = FontWeight.ExtraBold
                      )
                    }
                  }
                }
              }
            }

            // Lv.1 to Lv.7 Selector Strip
            item {
              Text("Rocket Levels", color = LivoGoldLight, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
              Spacer(modifier = Modifier.height(6.dp))
              LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(activeLevels, key = { it.level }) { lvl ->
                  val isSel = lvl.level == displayedLevel.level
                  val isCurrent = lvl.level == progress.currentLevel
                  Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSel) Color(0xFF6B21A8) else Color(0xAA16092A),
                    border = BorderStroke(
                      if (isSel) 1.6.dp else 1.dp,
                      if (isSel) Color(0xFFFFD54F) else if (isCurrent) Color(0xFFA855F7) else Color(0x44FFFFFF)
                    ),
                    modifier = Modifier
                      .heightIn(min = 48.dp)
                      .clickable { selectedLevelNum = lvl.level }
                      .testTag("rocket_level_chip_${lvl.level}")
                  ) {
                    Column(
                      horizontalAlignment = Alignment.CenterHorizontally,
                      modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                      Text("${lvl.iconEmoji} Lv.${lvl.level}", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                      Text("${String.format("%,d", lvl.requiredCoins)}", color = Color(0xFFFFE082), fontSize = 9.5.sp)
                    }
                  }
                }
              }
            }

            // Reward Info & Room Owner Card
            item {
              Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xCC180A2E),
                border = BorderStroke(1.dp, LivoGold.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(14.dp)) {
                  Text("Lv.${displayedLevel.level} Treasure Rewards", color = LivoGold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                  Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Column {
                      Text("Room Owner Reward", color = Color(0xFFD8B4FE), fontSize = 11.sp)
                      Text("👑 +${String.format("%,d", displayedLevel.ownerRewardCoins)} Coins", color = Color(0xFFFFE082), fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                      Text("Owner: ${room.ownerName}", color = Color(0xFFCBD5E1), fontSize = 10.5.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                      Text("Eligible Room Members", color = Color(0xFFD8B4FE), fontSize = 11.sp)
                      Text("🎁 +${String.format("%,d", displayedLevel.memberRewardCoinsEach)} / each", color = Color(0xFF6EE7B7), fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                      Text("Up to ${displayedLevel.maxRecipients.coerceAtMost(settings.maxMemberRecipients)} live users", color = Color(0xFFCBD5E1), fontSize = 10.5.sp)
                    }
                  }
                  Text(
                    "Only verified gifts sent in this room count toward rocket progress. Offline or duplicate accounts never receive rewards.",
                    color = Color(0xFFA78BFA),
                    fontSize = 10.5.sp
                  )
                }
              }
            }

            // Rocket Reward History
            item {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.History, contentDescription = null, tint = LivoGold, modifier = Modifier.size(16.dp))
                Text("Room Launch History (${roomHistory.size})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
              }
            }
            if (roomHistory.isEmpty()) {
              item {
                Text(
                  "No rocket launches yet in this room. Send gifts to charge Lv.${progress.currentLevel}!",
                  color = Color(0xFFCBD5E1),
                  fontSize = 12.sp,
                  textAlign = TextAlign.Center,
                  modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                )
              }
            } else {
              items(roomHistory, key = { it.launchId }) { rec ->
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = Color(0xAA170A2A),
                  border = BorderStroke(0.8.dp, Color(0x44F59E0B)),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(12.dp)
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text("🚀 Lv.${rec.rocketLevel} Launch • ${timeFmt.format(Date(rec.timestamp))}", color = LivoGoldLight, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                      Text("Collected ${String.format("%,d", rec.totalCoinsCollected)} • ${rec.recipients.size} rewarded", color = Color(0xFFCBD5E1), fontSize = 11.sp)
                    }
                    Text("+${String.format("%,d", rec.totalRewardedCoins)} 🪙", color = Color(0xFF6EE7B7), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                  }
                }
              }
            }
          }
        } else {
          // Ranking Tab — real contributors
          LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
          ) {
            if (roomContributors.isEmpty()) {
              item {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp)
                ) {
                  Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = LivoGold, modifier = Modifier.size(48.dp))
                  Spacer(modifier = Modifier.height(10.dp))
                  Text("No rocket contributors yet", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                  Text("Send gifts in this room to appear on the Rocket Ranking!", color = Color(0xFFCBD5E1), fontSize = 12.sp, textAlign = TextAlign.Center)
                }
              }
            } else {
              items(roomContributors.indices.toList(), key = { roomContributors[it].userId }) { idx ->
                val c = roomContributors[idx]
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = if (idx == 0) Color(0xCC3B1D06) else Color(0xAA170A2A),
                  border = BorderStroke(if (idx == 0) 1.4.dp else 0.8.dp, if (idx == 0) LivoGold else Color(0x44A855F7)),
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                      scope.launch {
                        repository.getUserById(c.userId)?.let {
                          onDismiss()
                          onOpenUserProfile(it)
                        }
                      }
                    }
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(12.dp)
                  ) {
                    Text(
                      text = when (idx) { 0 -> "🥇"; 1 -> "🥈"; 2 -> "🥉"; else -> "#${idx + 1}" },
                      color = LivoGold,
                      fontWeight = FontWeight.ExtraBold,
                      fontSize = 15.sp,
                      modifier = Modifier.width(34.dp),
                      textAlign = TextAlign.Center
                    )
                    UserAvatar(photoUrl = c.userAvatar, size = 42.dp)
                    Column(modifier = Modifier.weight(1f)) {
                      Text(c.userName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                      Text("MILO ID: ${c.userLivoId}", color = Color(0xFFC4B5FD), fontSize = 11.sp)
                    }
                    Text("${String.format("%,d", c.coinsContributed)} 🪙", color = Color(0xFFFFE082), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                  }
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
fun FullScreenRocketLaunchOverlay(
  event: RocketLaunchRecord,
  onFinished: () -> Unit
) {
  val riseAnim = remember(event.launchId) { Animatable(240f) }
  val alphaAnim = remember(event.launchId) { Animatable(0f) }
  LaunchedEffect(event.launchId) {
    try {
      launch { alphaAnim.animateTo(1f, tween(300)) }
      riseAnim.animateTo(-40f, tween(1400, easing = FastOutSlowInEasing))
      delay(1800)
      alphaAnim.animateTo(0f, tween(350))
    } finally {
      onFinished()
    }
  }

  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0x990A0218))
      .graphicsLayer(alpha = alphaAnim.value)
      .clickable(onClick = onFinished)
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier
        .padding(24.dp)
        .clip(RoundedCornerShape(24.dp))
        .background(
          Brush.verticalGradient(listOf(Color(0xFF4C1D95), Color(0xFF1A0733)))
        )
        .border(2.dp, Color(0xFFFFD54F), RoundedCornerShape(24.dp))
        .padding(22.dp)
    ) {
      Text(
        "🚀",
        fontSize = 68.sp,
        modifier = Modifier.graphicsLayer(translationY = riseAnim.value * 0.25f)
      )
      Text(
        "ROCKET LAUNCH Lv.${event.rocketLevel}!",
        color = Color(0xFFFFE082),
        fontWeight = FontWeight.ExtraBold,
        fontSize = 22.sp,
        textAlign = TextAlign.Center
      )
      Text(
        "Owner ${event.ownerName}: +${String.format("%,d", event.ownerReward)} Coins",
        color = Color.White,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp
      )
      val memberRecips = event.recipients.filter { !it.isOwner }
      if (memberRecips.isNotEmpty()) {
        Text(
          "${memberRecips.size} live room members rewarded!",
          color = Color(0xFF6EE7B7),
          fontWeight = FontWeight.SemiBold,
          fontSize = 13.sp
        )
      }
      Text(
        "Tap to dismiss • Voice chat remains live",
        color = Color(0xFFC4B5FD),
        fontSize = 11.sp
      )
    }
  }
}
