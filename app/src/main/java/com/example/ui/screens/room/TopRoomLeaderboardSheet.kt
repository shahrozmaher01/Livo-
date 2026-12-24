package com.example.ui.screens.room

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.example.data.model.UserLevelProgressEntity
import com.example.data.repository.LivoRepository
import com.example.data.repository.TopRoomCategory
import com.example.data.repository.TopRoomPeriod
import com.example.data.repository.TopRoomRankEntry
import com.example.ui.components.CharmLevelBadge
import com.example.ui.components.UserAvatar
import com.example.ui.components.WealthLevelBadge
import kotlinx.coroutines.launch

@Composable
fun TopRoomLeaderboardDialog(
  room: RoomEntity,
  repository: LivoRepository,
  usersById: Map<String, UserEntity>,
  levelProgressByUserId: Map<String, UserLevelProgressEntity>,
  onOpenUserProfile: (UserEntity) -> Unit,
  onDismiss: () -> Unit
) {
  val scope = rememberCoroutineScope()
  val allGiftTxs by repository.observeAllGiftTransactions().collectAsState(initial = emptyList())
  var selectedCategory by remember { mutableStateOf(TopRoomCategory.WEALTH) }
  var selectedPeriod by remember { mutableStateOf(TopRoomPeriod.DAILY) }

  val entries = remember(room.id, selectedCategory, selectedPeriod, allGiftTxs, usersById, levelProgressByUserId) {
    repository.topRoomLeaderboard.computeRoomLeaderboard(
      roomId = room.id,
      period = selectedPeriod,
      category = selectedCategory,
      allGiftTransactions = allGiftTxs,
      usersById = usersById,
      levelProgressByUserId = levelProgressByUserId
    )
  }

  val isWealth = selectedCategory == TopRoomCategory.WEALTH
  val bgGradient = if (isWealth) {
    Brush.verticalGradient(listOf(Color(0xFF3A2404), Color(0xFF1E1038), Color(0xFF0A0318)))
  } else {
    Brush.verticalGradient(listOf(Color(0xFF4A0D4F), Color(0xFF210A3F), Color(0xFF0A0318)))
  }
  val accentColor = if (isWealth) Color(0xFFFFD54F) else Color(0xFFF472B6)

  val openProfileById: (String) -> Unit = { uid ->
    val cached = usersById[uid]
    if (cached != null) {
      onOpenUserProfile(cached)
    } else {
      scope.launch {
        repository.getUserById(uid)?.let(onOpenUserProfile)
      }
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(bgGradient)
        .systemBarsPadding()
        .testTag("top_room_leaderboard_dialog")
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        // Top Header with Back (keeps voice room connected!)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
          IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp).testTag("top_room_back_button")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Room", tint = Color.White)
          }
          Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
            Text(
              "🏆 Top Room",
              color = accentColor,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 18.sp
            )
            Text(
              room.title,
              color = Color(0xFFE9D5FF),
              fontSize = 11.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
          Spacer(modifier = Modifier.size(48.dp))
        }

        // Category Tabs: WEALTH | CHARM
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
          TopRoomCategory.entries.forEach { cat ->
            val sel = selectedCategory == cat
            val pillColor = if (cat == TopRoomCategory.WEALTH) Color(0xFFFFC107) else Color(0xFFEC4899)
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = if (sel) pillColor else Color(0x44000000),
              border = BorderStroke(1.dp, if (sel) Color.White else pillColor.copy(alpha = 0.55f)),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clickable { selectedCategory = cat }
                .testTag("top_room_cat_${cat.key}")
            ) {
              Box(contentAlignment = Alignment.Center) {
                Text(
                  cat.label,
                  color = if (sel) (if (cat == TopRoomCategory.WEALTH) Color(0xFF281200) else Color.White) else Color.White,
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 13.5.sp,
                  letterSpacing = 1.sp
                )
              }
            }
          }
        }

        // Period Selector: Daily | Weekly | Monthly
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 8.dp)
        ) {
          TopRoomPeriod.entries.forEach { p ->
            val sel = selectedPeriod == p
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (sel) accentColor.copy(alpha = 0.25f) else Color(0x33000000),
              border = BorderStroke(1.dp, if (sel) accentColor else Color(0x33FFFFFF)),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 40.dp)
                .clickable { selectedPeriod = p }
                .testTag("top_room_period_${p.key}")
            ) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                Text(
                  p.label,
                  color = if (sel) accentColor else Color(0xFFCBD5E1),
                  fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.Medium,
                  fontSize = 12.sp
                )
              }
            }
          }
        }

        if (entries.isEmpty()) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize().padding(32.dp)
          ) {
            Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = accentColor.copy(alpha = 0.7f), modifier = Modifier.size(56.dp))
            Spacer(modifier = Modifier.height(12.dp))
            Text(
              "No ${selectedPeriod.label} ${selectedCategory.label} activity yet",
              color = Color.White,
              fontWeight = FontWeight.Bold,
              fontSize = 15.sp,
              textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              "Send or receive gifts in ${room.title} to claim the #1 winged frame!",
              color = Color(0xFFCBD5E1),
              fontSize = 12.5.sp,
              textAlign = TextAlign.Center
            )
          }
        } else {
          val top3 = entries.take(3)
          val rest = entries.drop(3)

          LazyColumn(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
          ) {
            // Premium Top 3 Podium (Rank 2 | Rank 1 raised & larger | Rank 3)
            item(key = "top_3_podium") {
              Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp)
              ) {
                Box(modifier = Modifier.weight(1f)) {
                  top3.getOrNull(1)?.let { r2 ->
                    TopPodiumCard(
                      entry = r2,
                      isWealth = isWealth,
                      frameGradient = Brush.linearGradient(listOf(Color(0xFFA855F7), Color(0xFFEC4899))),
                      avatarSize = 58.dp,
                      badgeText = "🥈 #2",
                      onClick = { openProfileById(r2.userId) }
                    )
                  }
                }
                Box(modifier = Modifier.weight(1.18f).padding(bottom = 16.dp)) {
                  top3.getOrNull(0)?.let { r1 ->
                    TopPodiumCard(
                      entry = r1,
                      isWealth = isWealth,
                      frameGradient = Brush.linearGradient(listOf(Color(0xFFFFF176), Color(0xFFF59E0B), Color(0xFFFFD54F))),
                      avatarSize = 74.dp,
                      badgeText = "🪽👑 #1",
                      isFirst = true,
                      onClick = { openProfileById(r1.userId) }
                    )
                  }
                }
                Box(modifier = Modifier.weight(1f)) {
                  top3.getOrNull(2)?.let { r3 ->
                    TopPodiumCard(
                      entry = r3,
                      isWealth = isWealth,
                      frameGradient = Brush.linearGradient(listOf(Color(0xFFFB923C), Color(0xFFF59E0B))),
                      avatarSize = 58.dp,
                      badgeText = "🥉 #3",
                      onClick = { openProfileById(r3.userId) }
                    )
                  }
                }
              }
            }

            // Remaining Ranked Users (scrollable list filling remaining screen)
            items(rest, key = { it.userId }) { entry ->
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xCC160A2B),
                border = BorderStroke(0.8.dp, accentColor.copy(alpha = 0.3f)),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { openProfileById(entry.userId) }
                  .testTag("top_room_row_${entry.rank}")
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                  Text(
                    "#${entry.rank}",
                    color = accentColor,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    modifier = Modifier.width(34.dp),
                    textAlign = TextAlign.Center
                  )
                  UserAvatar(photoUrl = entry.avatarUrl, size = 42.dp, onClick = { openProfileById(entry.userId) })
                  Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                      Text(
                        entry.userName,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                      )
                      if (isWealth) WealthLevelBadge(level = entry.wealthLevel, compact = true)
                      else CharmLevelBadge(level = entry.charmLevel, compact = true)
                    }
                    Text(
                      "ID: ${entry.miloId} • Lv.${entry.userLevel}",
                      color = Color(0xFFC4B5FD),
                      fontSize = 10.5.sp
                    )
                  }
                  Text(
                    "${String.format("%,d", entry.totalValue)} 🪙",
                    color = accentColor,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.5.sp
                  )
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
private fun TopPodiumCard(
  entry: TopRoomRankEntry,
  isWealth: Boolean,
  frameGradient: Brush,
  avatarSize: androidx.compose.ui.unit.Dp,
  badgeText: String,
  isFirst: Boolean = false,
  onClick: () -> Unit
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(18.dp))
      .background(if (isFirst) Color(0x664A2506) else Color(0x55180A2D))
      .border(if (isFirst) 1.6.dp else 1.1.dp, frameGradient, RoundedCornerShape(18.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 6.dp, vertical = 10.dp)
  ) {
    Text(badgeText, color = Color(0xFFFFF3B0), fontWeight = FontWeight.ExtraBold, fontSize = if (isFirst) 12.sp else 10.5.sp)
    Spacer(modifier = Modifier.height(4.dp))
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(avatarSize + 8.dp)
        .clip(CircleShape)
        .border(3.dp, frameGradient, CircleShape)
        .padding(4.dp)
    ) {
      UserAvatar(photoUrl = entry.avatarUrl, size = avatarSize, onClick = onClick)
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      entry.userName,
      color = Color.White,
      fontWeight = FontWeight.ExtraBold,
      fontSize = if (isFirst) 12.5.sp else 11.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = TextAlign.Center
    )
    Text(
      "ID: ${entry.miloId}",
      color = Color(0xFFD8B4FE),
      fontSize = 9.sp,
      maxLines = 1
    )
    Spacer(modifier = Modifier.height(3.dp))
    if (isWealth) WealthLevelBadge(level = entry.wealthLevel, compact = true)
    else CharmLevelBadge(level = entry.charmLevel, compact = true)
    Spacer(modifier = Modifier.height(3.dp))
    Text(
      "${String.format("%,d", entry.totalValue)} 🪙",
      color = Color(0xFFFFE082),
      fontWeight = FontWeight.ExtraBold,
      fontSize = if (isFirst) 11.5.sp else 10.sp,
      maxLines = 1
    )
  }
}
