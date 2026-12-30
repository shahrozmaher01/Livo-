package com.example.ui.screens.room

import android.widget.Toast
import androidx.compose.animation.core.*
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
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
    val cardRes = when (displayedLevel.level.coerceIn(1, 7)) {
      1 -> R.drawable.rocket_lv1_card
      2 -> R.drawable.rocket_lv2_card
      3 -> R.drawable.rocket_lv3_card
      4 -> R.drawable.rocket_lv4_card
      5 -> R.drawable.rocket_lv5_card
      6 -> R.drawable.rocket_lv6_card
      else -> R.drawable.rocket_lv7_card
    }
    var showHistorySheet by remember { mutableStateOf(false) }

    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color(0xFF0A0318))
        .testTag("rocket_launch_dialog")
    ) {
      // Full-screen exact Rocket Launch poster art (upper rocket + title crest crystal clear)
      Image(
        painter = painterResource(cardRes),
        contentDescription = "Rocket Launch Level ${displayedLevel.level}",
        contentScale = ContentScale.Crop,
        alignment = Alignment.TopCenter,
        modifier = Modifier
          .fillMaxWidth()
          .fillMaxHeight(0.68f)
          .align(Alignment.TopCenter)
      )

      // Smooth solid mask strictly over the poster's lower baked-in target/reward text zone
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              0.0f to Color(0x22070214),
              0.38f to Color.Transparent,
              0.50f to Color(0xE8120528),
              0.57f to Color(0xFF0E0420),
              1.0f to Color(0xFF080214)
            )
          )
      )

      Column(
        modifier = Modifier
          .fillMaxSize()
          .systemBarsPadding()
      ) {
        // Floating Clean Top Bar (Back / Title / Ranking / Close) — overlays baked-in poster corners cleanly
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
          Surface(
            shape = CircleShape,
            color = Color(0xCC1B0A35),
            border = BorderStroke(1.2.dp, Color(0xFFFFD54F)),
            modifier = Modifier
              .size(48.dp)
              .clip(CircleShape)
              .clickable(onClick = onDismiss)
              .testTag("rocket_close_button")
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Close Rocket Launch",
                tint = Color(0xFFFFE082),
                modifier = Modifier.size(22.dp)
              )
            }
          }

          Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color(0xCC1B0A35),
            border = BorderStroke(1.2.dp, Color(0xFFFFD54F).copy(alpha = 0.75f))
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
              Text("🚀", fontSize = 15.sp)
              Text(
                text = "Lv.${displayedLevel.level} • ${displayedLevel.name}",
                color = Color(0xFFFFE082),
                fontWeight = FontWeight.Black,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }

          Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (selectedTab == 1) Color(0xFFFFD54F) else Color(0xCC1B0A35),
            border = BorderStroke(1.2.dp, Color(0xFFFFD54F)),
            modifier = Modifier
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(999.dp))
              .clickable { selectedTab = if (selectedTab == 1) 0 else 1 }
              .testTag(if (selectedTab == 1) "rocket_tab_launch" else "rocket_tab_ranking")
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
              Icon(
                imageVector = if (selectedTab == 1) Icons.Default.RocketLaunch else Icons.Default.EmojiEvents,
                contentDescription = if (selectedTab == 1) "Rocket" else "Ranking",
                tint = if (selectedTab == 1) Color(0xFF2B1300) else Color(0xFFFFD54F),
                modifier = Modifier.size(16.dp)
              )
              Text(
                text = if (selectedTab == 1) "Rocket" else "Ranking",
                color = if (selectedTab == 1) Color(0xFF2B1300) else Color(0xFFFFE082),
                fontWeight = FontWeight.ExtraBold,
                fontSize = 11.5.sp
              )
            }
          }
        }

        if (selectedTab == 0) {
          // Leave upper poster window open so the metallic rocket & crown shine clearly
          Spacer(modifier = Modifier.weight(0.95f))

          // Bottom Royal Control Panel (100% opaque backdrop — ZERO overlapping text!)
          Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = Color(0xF6130626),
            border = BorderStroke(1.6.dp, Brush.horizontalGradient(listOf(Color(0xFF9333EA), Color(0xFFFFD54F), Color(0xFF9333EA)))),
            modifier = Modifier
              .fillMaxWidth()
              .weight(1.25f)
          ) {
            LazyColumn(
              contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.fillMaxSize()
            ) {
              // Live Progress Card (REAL Targets: 10M, 20M, 50M, 100M, 200M, 500M, 1B)
              item {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF1F0C3C))
                    .border(1.2.dp, Color(0xFFFFD54F).copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Text(
                      text = "Target: ${com.example.data.model.CoinEconomyRules.formatShortCoins(displayedLevel.requiredCoins)} Coins",
                      color = Color(0xFFFFE082),
                      fontSize = 14.sp,
                      fontWeight = FontWeight.Black
                    )
                    Surface(
                      shape = RoundedCornerShape(999.dp),
                      color = if (isReadyToLaunch) Color(0xFF15803D) else Color(0xFF4C1D95)
                    ) {
                      Text(
                        text = if (isReadyToLaunch) "READY" else "${(ratio * 100).toInt()}%",
                        color = Color.White,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                      )
                    }
                  }

                  Box(
                    modifier = Modifier
                      .fillMaxWidth()
                      .height(14.dp)
                      .clip(RoundedCornerShape(999.dp))
                      .background(Color(0xFF0A0318))
                      .border(1.2.dp, Color(0xFFFFD54F), RoundedCornerShape(999.dp))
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

                  Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(
                      text = "Current: ${String.format("%,d", progress.currentCoins)}",
                      color = Color.White,
                      fontSize = 11.5.sp,
                      fontWeight = FontWeight.Bold
                    )
                    Text(
                      text = "Left: ${String.format("%,d", remaining)}",
                      color = Color(0xFFFDE68A),
                      fontSize = 11.5.sp,
                      fontWeight = FontWeight.Bold
                    )
                  }

                  if (isReadyToLaunch) {
                    Spacer(modifier = Modifier.height(4.dp))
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
                        fontWeight = FontWeight.Black
                      )
                    }
                  } else {
                    Text(
                      text = "Send gifts in ${room.title} to fill Lv.${displayedLevel.level} • 24h Cycle",
                      color = Color(0xFFD8B4FE),
                      fontSize = 10.5.sp,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                  }
                }
              }

              // Lv.1 to Lv.7 Selector Strip
              item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  items(activeLevels, key = { it.level }) { lvl ->
                    val isSel = lvl.level == displayedLevel.level
                    val isCurrent = lvl.level == progress.currentLevel
                    Surface(
                      shape = RoundedCornerShape(12.dp),
                      color = if (isSel) Color(0xFF6B21A8) else Color(0xFF1A0933),
                      border = BorderStroke(
                        if (isSel) 1.8.dp else 1.dp,
                        if (isSel) Color(0xFFFFD54F) else if (isCurrent) Color(0xFFA855F7) else Color(0x44FFFFFF)
                      ),
                      modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable { selectedLevelNum = lvl.level }
                        .testTag("rocket_level_chip_${lvl.level}")
                    ) {
                      Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                      ) {
                        Text(
                          "${lvl.iconEmoji} Lv.${lvl.level}",
                          color = Color.White,
                          fontWeight = FontWeight.ExtraBold,
                          fontSize = 11.5.sp
                        )
                        Text(
                          com.example.data.model.CoinEconomyRules.formatShortCoins(lvl.requiredCoins),
                          color = Color(0xFFFFE082),
                          fontWeight = FontWeight.Bold,
                          fontSize = 10.sp
                        )
                      }
                    }
                  }
                }
              }

              // Treasure Rewards Card
              item {
                Surface(
                  shape = RoundedCornerShape(16.dp),
                  color = Color(0xFF1C0B36),
                  border = BorderStroke(1.dp, LivoGold.copy(alpha = 0.55f)),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)
                  ) {
                    Column {
                      Text("Owner Reward", color = Color(0xFFD8B4FE), fontSize = 10.5.sp)
                      Text(
                        "👑 +${String.format("%,d", displayedLevel.ownerRewardCoins)}",
                        color = Color(0xFFFFE082),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp
                      )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                      Text("Live Members (up to ${displayedLevel.maxRecipients.coerceAtMost(settings.maxMemberRecipients)})", color = Color(0xFFD8B4FE), fontSize = 10.5.sp)
                      Text(
                        "🎁 +${String.format("%,d", displayedLevel.memberRewardCoinsEach)} / each",
                        color = Color(0xFF6EE7B7),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp
                      )
                    }
                  }
                }
              }

              // History toggle button + inline history rows
              item {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showHistorySheet = !showHistorySheet }
                    .padding(vertical = 4.dp)
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.History, contentDescription = null, tint = LivoGold, modifier = Modifier.size(16.dp))
                    Text("Launch History (${roomHistory.size})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                  }
                  Text(if (showHistorySheet) "Hide" else "View", color = LivoGoldLight, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
              }
              if (showHistorySheet) {
                if (roomHistory.isEmpty()) {
                  item {
                    Text(
                      "No rocket launches yet in this room.",
                      color = Color(0xFFCBD5E1),
                      fontSize = 12.sp,
                      textAlign = TextAlign.Center,
                      modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                    )
                  }
                } else {
                  items(roomHistory, key = { it.launchId }) { rec ->
                    Surface(
                      shape = RoundedCornerShape(12.dp),
                      color = Color(0xFF1F0C3C),
                      border = BorderStroke(0.8.dp, Color(0x44F59E0B)),
                      modifier = Modifier.fillMaxWidth()
                    ) {
                      Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(12.dp)
                      ) {
                        Column(modifier = Modifier.weight(1f)) {
                          Text("🚀 Lv.${rec.rocketLevel} • ${timeFmt.format(Date(rec.timestamp))}", color = LivoGoldLight, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                          Text("${String.format("%,d", rec.totalCoinsCollected)} • ${rec.recipients.size} rewarded", color = Color(0xFFCBD5E1), fontSize = 10.5.sp)
                        }
                        Text("+${String.format("%,d", rec.totalRewardedCoins)}", color = Color(0xFF6EE7B7), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                      }
                    }
                  }
                }
              }
            }
          }
        } else {
          // Ranking View (clean full-screen overlay)
          Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = Color(0xF6130626),
            border = BorderStroke(1.5.dp, Color(0xFFFFD54F).copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 12.dp)
          ) {
            LazyColumn(
              contentPadding = PaddingValues(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.fillMaxSize()
            ) {
              item {
                Text("Top Rocket Contributors", color = Color(0xFFFFE082), fontWeight = FontWeight.Black, fontSize = 16.sp)
              }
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
                    color = if (idx == 0) Color(0xCC3B1D06) else Color(0xFF1F0C3C),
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
}

private data class RocketVisualTheme(
  val level: Int,
  val hullLight: Color,
  val hullMid: Color,
  val hullDark: Color,
  val accentGlow: Color,
  val beamColor: Color,
  val flameCore: Color,
  val flameOuter: Color,
  val wingColor: Color,
  val sideBoosters: Int
)

private fun rocketThemeForLevel(level: Int): RocketVisualTheme = when (level.coerceIn(1, 7)) {
  1 -> RocketVisualTheme(1, Color(0xFFE2E8F0), Color(0xFF64748B), Color(0xFF1E293B), Color(0xFF38BDF8), Color(0xFF0EA5E9), Color(0xFFE0F2FE), Color(0xFF0284C7), Color(0xFF94A3B8), 1)
  2 -> RocketVisualTheme(2, Color(0xFFA7F3D0), Color(0xFF10B981), Color(0xFF064E3B), Color(0xFF34D399), Color(0xFF059669), Color(0xFFFEF08A), Color(0xFF10B981), Color(0xFF6EE7B7), 2)
  3 -> RocketVisualTheme(3, Color(0xFFBFDBFE), Color(0xFF2563EB), Color(0xFF1E3A8A), Color(0xFF60A5FA), Color(0xFF3B82F6), Color(0xFFFFF59D), Color(0xFF2563EB), Color(0xFFFFD54F), 2)
  4 -> RocketVisualTheme(4, Color(0xFFFECACA), Color(0xFFDC2626), Color(0xFF7F1D1D), Color(0xFFFF6E40), Color(0xFFEF4444), Color(0xFFFFF59D), Color(0xFFEA580C), Color(0xFFFFB74D), 3)
  5 -> RocketVisualTheme(5, Color(0xFFE9D5FF), Color(0xFF9333EA), Color(0xFF3B0764), Color(0xFFE879F9), Color(0xFFD946EF), Color(0xFFFFF59D), Color(0xFFA855F7), Color(0xFFC084FC), 3)
  6 -> RocketVisualTheme(6, Color(0xFFFCE7F3), Color(0xFFEC4899), Color(0xFF831843), Color(0xFFF472B6), Color(0xFFDB2777), Color(0xFFFFF59D), Color(0xFFF43F5E), Color(0xFFFCD34D), 3)
  else -> RocketVisualTheme(7, Color(0xFFFFF8E1), Color(0xFFF59E0B), Color(0xFF78350F), Color(0xFFFFE082), Color(0xFFFBBF24), Color(0xFFFFFFFF), Color(0xFFFF6F00), Color(0xFFFFD54F), 3)
}

/**
 * Multi-stage metallic rocket silhouette inspired by Video 3, styled distinctively across Levels 1–7.
 */
@Composable
private fun DetailedRocketArtwork(
  theme: RocketVisualTheme,
  flamePulse: Float,
  showBeams: Boolean,
  modifier: Modifier = Modifier
) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val cx = w / 2f

    if (showBeams) {
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(theme.accentGlow.copy(alpha = 0.55f), Color.Transparent),
          center = Offset(cx, h * 0.45f),
          radius = w * 0.85f
        ),
        radius = w * 0.85f,
        center = Offset(cx, h * 0.45f)
      )
    }

    // Center & side thruster flame plumes
    val flameLen = h * (0.28f + 0.08f * flamePulse)
    val nozzleY = h * 0.70f
    val mainFlame = Path().apply {
      moveTo(cx - w * 0.11f, nozzleY)
      lineTo(cx, nozzleY + flameLen)
      lineTo(cx + w * 0.11f, nozzleY)
      close()
    }
    drawPath(mainFlame, Brush.verticalGradient(listOf(theme.flameCore, theme.flameOuter, Color.Transparent), nozzleY, nozzleY + flameLen))

    if (theme.sideBoosters >= 2) {
      listOf(-1f, 1f).forEach { dir ->
        val bx = cx + dir * w * 0.25f
        val sFlame = Path().apply {
          moveTo(bx - w * 0.06f, nozzleY - h * 0.04f)
          lineTo(bx, nozzleY + flameLen * 0.74f)
          lineTo(bx + w * 0.06f, nozzleY - h * 0.04f)
          close()
        }
        drawPath(sFlame, Brush.verticalGradient(listOf(theme.flameCore, theme.flameOuter, Color.Transparent), nozzleY - h * 0.04f, nozzleY + flameLen * 0.74f))
      }
    }

    // Swept outer wings
    listOf(-1f, 1f).forEach { dir ->
      val wing = Path().apply {
        moveTo(cx + dir * w * 0.14f, h * 0.34f)
        cubicTo(
          cx + dir * w * 0.46f, h * 0.48f,
          cx + dir * w * 0.48f, h * 0.66f,
          cx + dir * w * 0.34f, h * 0.74f
        )
        lineTo(cx + dir * w * 0.14f, h * 0.62f)
        close()
      }
      drawPath(wing, Brush.linearGradient(listOf(theme.hullLight, theme.wingColor, theme.hullDark)))
    }

    // Side boosters for Lv.2+
    if (theme.sideBoosters >= 2) {
      listOf(-1f, 1f).forEach { dir ->
        val bx = cx + dir * w * 0.25f
        val pod = Path().apply {
          moveTo(bx, h * 0.28f)
          cubicTo(bx + dir * w * 0.09f, h * 0.36f, bx + w * 0.07f, h * 0.62f, bx + w * 0.07f, h * 0.67f)
          lineTo(bx - w * 0.07f, h * 0.67f)
          cubicTo(bx - w * 0.07f, h * 0.62f, bx - dir * w * 0.09f, h * 0.36f, bx, h * 0.28f)
          close()
        }
        drawPath(pod, Brush.horizontalGradient(listOf(theme.hullDark, theme.hullLight, theme.hullMid)))
        drawCircle(theme.accentGlow.copy(alpha = 0.85f), radius = w * 0.025f, center = Offset(bx, h * 0.46f))
      }
    }

    // Main metallic fuselages (sleek chrome curve like Video 3)
    val hull = Path().apply {
      moveTo(cx, h * 0.04f)
      cubicTo(cx + w * 0.20f, h * 0.20f, cx + w * 0.20f, h * 0.56f, cx + w * 0.14f, h * 0.70f)
      lineTo(cx - w * 0.14f, h * 0.70f)
      cubicTo(cx - w * 0.20f, h * 0.56f, cx - w * 0.20f, h * 0.20f, cx, h * 0.04f)
      close()
    }
    drawPath(
      path = hull,
      brush = Brush.horizontalGradient(
        listOf(theme.hullDark, theme.hullLight, theme.hullMid, theme.hullDark),
        startX = cx - w * 0.20f,
        endX = cx + w * 0.20f
      )
    )
    // Specular metallic highlight streak
    val highlight = Path().apply {
      moveTo(cx - w * 0.04f, h * 0.10f)
      cubicTo(cx + w * 0.01f, h * 0.26f, cx + w * 0.01f, h * 0.52f, cx - w * 0.03f, h * 0.66f)
      lineTo(cx - w * 0.08f, h * 0.66f)
      cubicTo(cx - w * 0.06f, h * 0.52f, cx - w * 0.06f, h * 0.26f, cx - w * 0.04f, h * 0.10f)
      close()
    }
    drawPath(highlight, Color.White.copy(alpha = 0.45f))

    // Glowing cockpit window
    drawOval(
      brush = Brush.radialGradient(
        listOf(Color.White, theme.accentGlow, theme.hullDark),
        center = Offset(cx, h * 0.30f),
        radius = w * 0.09f
      ),
      topLeft = Offset(cx - w * 0.07f, h * 0.23f),
      size = androidx.compose.ui.geometry.Size(w * 0.14f, h * 0.16f)
    )
    // Tier emblem ring on lower fuselage
    drawCircle(
      color = theme.accentGlow,
      radius = w * 0.07f,
      center = Offset(cx, h * 0.52f),
      style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx())
    )
  }
}

@Composable
fun FullScreenRocketLaunchOverlay(
  event: RocketLaunchRecord,
  onFinished: () -> Unit
) {
  val theme = remember(event.rocketLevel) { rocketThemeForLevel(event.rocketLevel) }
  var phase by remember(event.launchId) { mutableIntStateOf(3) } // 3, 2, 1 = countdown, 0 = blastoff, -1 = rewards popup
  val rocketY = remember(event.launchId) { Animatable(0f) }
  val screenAlpha = remember(event.launchId) { Animatable(0f) }
  val numScale = remember(event.launchId) { Animatable(0.4f) }

  val infinite = rememberInfiniteTransition(label = "rkt_launch_fx")
  val flamePulse by infinite.animateFloat(
    initialValue = 0.6f,
    targetValue = 1.4f,
    animationSpec = infiniteRepeatable(tween(120, easing = LinearEasing), RepeatMode.Reverse),
    label = "flame_pulse"
  )
  val beamShift by infinite.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(800, easing = LinearEasing)),
    label = "beam_shift"
  )

  LaunchedEffect(event.launchId) {
    launch { screenAlpha.animateTo(1f, tween(260)) }
    // Countdown 3 -> 2 -> 1 matching Video 3
    for (n in listOf(3, 2, 1)) {
      phase = n
      numScale.snapTo(1.75f)
      numScale.animateTo(0.95f, tween(520, easing = FastOutSlowInEasing))
      delay(140L)
    }
    // Blast-off straight upward!
    phase = 0
    rocketY.animateTo(-1600f, tween(980, easing = FastOutSlowInEasing))
    delay(250L)
    // Show Video 3 Rewards Summary Dialog
    phase = -1
    delay(6500L)
    screenAlpha.animateTo(0f, tween(280))
    onFinished()
  }

  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xC8090218))
      .graphicsLayer(alpha = screenAlpha.value)
      .testTag("rocket_launch_fullscreen_overlay")
  ) {
    // Vertical glowing light beams & drifting sparkles framing Video 3 launch
    if (phase >= 0) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val beamXs = listOf(0.06f, 0.14f, 0.86f, 0.94f)
        beamXs.forEachIndexed { idx, fx ->
          val x = w * fx
          drawRect(
            brush = Brush.horizontalGradient(
              listOf(Color.Transparent, theme.beamColor.copy(alpha = if (idx == 0 || idx == 3) 0.55f else 0.35f), Color.Transparent),
              startX = x - 18f,
              endX = x + 18f
            ),
            topLeft = Offset(x - 18f, 0f),
            size = androidx.compose.ui.geometry.Size(36f, h)
          )
        }
        // Rising spark streaks
        for (i in 0 until 26) {
          val sx = ((i * 73) % 100) / 100f * w
          val sy = ((1f - ((beamShift + i * 0.13f) % 1f)) * h)
          drawCircle(
            color = if (i % 2 == 0) Color(0xFFFFF59D) else theme.accentGlow,
            radius = if (i % 4 == 0) 6f else 3f,
            center = Offset(sx, sy)
          )
        }
      }
    }

    if (phase >= 0) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
          .fillMaxSize()
          .systemBarsPadding()
          .padding(top = 18.dp, bottom = 28.dp)
      ) {
        // TOP 1 Golden Winged Laurel Crest (real top contributor DP!)
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .fillMaxWidth()
            .height(142.dp)
        ) {
          Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height * 0.48f
            listOf(-1f, 1f).forEach { dir ->
              val wing = Path().apply {
                moveTo(cx + dir * 48.dp.toPx(), cy)
                cubicTo(cx + dir * 135.dp.toPx(), cy - 68.dp.toPx(), cx + dir * 165.dp.toPx(), cy - 10.dp.toPx(), cx + dir * 115.dp.toPx(), cy + 32.dp.toPx())
                cubicTo(cx + dir * 132.dp.toPx(), cy + 28.dp.toPx(), cx + dir * 95.dp.toPx(), cy + 44.dp.toPx(), cx + dir * 46.dp.toPx(), cy + 26.dp.toPx())
                close()
              }
              drawPath(wing, Brush.verticalGradient(listOf(Color(0xFFFFF59D), Color(0xFFFFB300), Color(0xFFB45309))))
            }
          }
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(Color(0xFFFFF59D), theme.accentGlow, Color(0xFF4A1942))))
                .border(3.5.dp, Color(0xFFFFD54F), CircleShape)
            ) {
              UserAvatar(
                photoUrl = event.topContributorAvatar.ifBlank { event.ownerName },
                size = 76.dp
              )
            }
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = Color(0xFF78350F),
              border = BorderStroke(1.5.dp, Color(0xFFFFD54F)),
              modifier = Modifier.offset(y = (-12).dp)
            ) {
              Text(
                text = "TOP 1 • ${event.topContributorName.ifBlank { event.ownerName }}",
                color = Color(0xFFFFF59D),
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                  .widthIn(max = 180.dp)
                  .padding(horizontal = 12.dp, vertical = 3.dp)
              )
            }
          }
        }

        Spacer(modifier = Modifier.weight(1f))

        // Center Rocket + 3-2-1 Countdown
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .fillMaxWidth()
            .height(340.dp)
            .graphicsLayer { translationY = rocketY.value }
        ) {
          DetailedRocketArtwork(
            theme = theme,
            flamePulse = flamePulse,
            showBeams = true,
            modifier = Modifier.size(width = 220.dp, height = 310.dp)
          )

          if (phase in 1..3) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .graphicsLayer {
                  scaleX = numScale.value
                  scaleY = numScale.value
                }
            ) {
              Text(
                text = "$phase",
                color = Color(0xFFFFF59D),
                fontSize = 98.sp,
                fontWeight = FontWeight.Black,
                style = androidx.compose.ui.text.TextStyle(
                  shadow = androidx.compose.ui.graphics.Shadow(
                    color = Color(0xFFFF6F00),
                    offset = Offset(0f, 4f),
                    blurRadius = 24f
                  )
                )
              )
            }
          }
        }

        // Level badge at bottom
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = Color(0xAA1F0A38),
          border = BorderStroke(1.5.dp, theme.accentGlow)
        ) {
          Text(
            text = "🚀 Lv.${event.rocketLevel} LAUNCH",
            color = Color(0xFFFFF59D),
            fontWeight = FontWeight.Black,
            fontSize = 18.sp,
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp)
          )
        }
      }
    } else {
      // Rewards Summary Popup matching Video 3 (purple-gold dialog)
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 22.dp)
          .clickable(onClick = onFinished)
      ) {
        Surface(
          shape = RoundedCornerShape(22.dp),
          color = Color.Transparent,
          border = BorderStroke(2.dp, Brush.verticalGradient(listOf(Color(0xFFFFF59D), Color(0xFF9333EA), Color(0xFFFFD54F)))),
          shadowElevation = 20.dp,
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF4C1D95), Color(0xFF2E1065), Color(0xFF1A0733))))
            .clickable(enabled = false) {}
            .testTag("rocket_rewards_summary_dialog")
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
              .fillMaxWidth()
              .padding(18.dp)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth()
            ) {
              Spacer(modifier = Modifier.size(36.dp))
              Text(
                text = "✨ Rewards ✨",
                color = Color(0xFFFFE082),
                fontSize = 20.sp,
                fontWeight = FontWeight.Black
              )
              IconButton(
                onClick = onFinished,
                modifier = Modifier
                  .size(48.dp)
                  .testTag("rocket_rewards_close_btn")
              ) {
                Icon(Icons.Default.Close, contentDescription = "Close Rewards", tint = Color.White)
              }
            }
            Text(
              text = "Lv.${event.rocketLevel} • ${event.recipients.size} people received rewards",
              color = Color(0xFFE9D5FF),
              fontSize = 12.5.sp,
              fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))

            // Highlighted TOP 1 card
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = Color(0xAA2E104E),
              border = BorderStroke(1.2.dp, Color(0xFFFFD54F)),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(10.dp)
              ) {
                UserAvatar(photoUrl = event.topContributorAvatar, size = 46.dp)
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "TOP 1 • ${event.topContributorName.ifBlank { event.ownerName }}",
                    color = Color(0xFFFFF59D),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  Text(
                    text = "Owner Bonus: +${String.format("%,d", event.ownerReward)} Coins",
                    color = Color(0xFF6EE7B7),
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp
                  )
                }
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = Color(0x557C3AED),
                  border = BorderStroke(1.dp, Color(0xFFFFD54F))
                ) {
                  Text(
                    text = "🪙 ${String.format("%,d", event.totalRewardedCoins)}",
                    color = Color(0xFFFFE082),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                  )
                }
              }
            }

            if (event.recipients.size > 1) {
              Spacer(modifier = Modifier.height(10.dp))
              event.recipients.take(4).forEach { rec ->
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp, horizontal = 6.dp)
                ) {
                  Text(
                    text = "${if (rec.isOwner) "👑" else "🎁"} ${rec.userName}",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                  )
                  Text(
                    text = "+${String.format("%,d", rec.coinsAwarded)} 🪙",
                    color = Color(0xFF6EE7B7),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                  )
                }
              }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Button(
              onClick = onFinished,
              colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD54F)),
              shape = RoundedCornerShape(999.dp),
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
            ) {
              Text("Awesome!", color = Color(0xFF2B1300), fontWeight = FontWeight.Black)
            }
          }
        }
      }
    }
  }
}
