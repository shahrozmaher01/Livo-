package com.example.ui.screens.room

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.audio.VoiceConnectionState
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class QuickOptionItem(
  val id: String,
  val label: String,
  val icon: ImageVector,
  val tint: Color
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomMoreOptionsSheet(
  room: RoomEntity,
  isOwner: Boolean,
  canEditSettings: Boolean,
  canManageNotices: Boolean,
  canMuteAll: Boolean = isOwner,
  canLockSeats: Boolean = isOwner,
  canDeleteMessages: Boolean = isOwner,
  isCurrentUserSeated: Boolean = false,
  repository: LivoRepository,
  onSelectOption: (String) -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface
  val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant

  val options = remember(isOwner, canEditSettings, canManageNotices, canMuteAll, canLockSeats, canDeleteMessages, isCurrentUserSeated) {
    buildList {
      add(QuickOptionItem("INFO", "Room Info", Icons.Default.Info, LivoCyan))
      add(QuickOptionItem("MEMBERS", "Audience", Icons.Default.Groups, SpeakingGreen))
      add(QuickOptionItem("AUDIO", "Audio", Icons.Default.GraphicEq, LivoCyan))
      add(QuickOptionItem("GAMES", "Games", Icons.Default.SportsEsports, LivoGold))
      if (canEditSettings) {
        add(QuickOptionItem("SETTINGS", "Edit & Settings", Icons.Default.Tune, LivoViolet))
      }
      if (isOwner) {
        add(QuickOptionItem("ROLES", "Staff / Roles", Icons.Default.AdminPanelSettings, LivoGold))
      }
      if (canEditSettings || canManageNotices) {
        add(QuickOptionItem("THEMES", "Room Themes", Icons.Default.Palette, LivoVioletLight))
      }
      if (canMuteAll) {
        add(QuickOptionItem("MUTE_ALL", "Mute All", Icons.Default.MicOff, LivoRose))
        add(QuickOptionItem("UNMUTE_ALL", "Unmute All", Icons.Default.Mic, SpeakingGreen))
      }
      if (canLockSeats) {
        add(QuickOptionItem("LOCK_ALL", "Lock Seats", Icons.Default.Lock, LivoGold))
        add(QuickOptionItem("UNLOCK_ALL", "Unlock Seats", Icons.Default.LockOpen, LivoCyan))
      }
      add(QuickOptionItem("ANNOUNCEMENTS", "Notices", Icons.Default.Campaign, LivoGold))
      add(QuickOptionItem("CHAT_HISTORY", "Chat & Rules", Icons.Default.Forum, LivoVioletLight))
      if (canDeleteMessages) {
        add(QuickOptionItem("CLEAR_CHAT", "Clear Chat", Icons.Default.DeleteSweep, LivoRose))
      }
      add(QuickOptionItem("RANKINGS", "Rankings", Icons.Default.EmojiEvents, LivoGold))
      add(QuickOptionItem("GIFT_HISTORY", "Gift History", Icons.Default.CardGiftcard, LivoRose))
      add(QuickOptionItem("BACKPACK", "Backpack", Icons.Default.Backpack, Color(0xFF10B981)))
      add(QuickOptionItem("EVENTS", "Room Events", Icons.Default.Event, LivoGold))
      if (isOwner) {
        add(QuickOptionItem("STATS", "Statistics", Icons.Default.Analytics, SpeakingGreen))
      }
      add(QuickOptionItem("INVITE", "Invite Friends", Icons.Default.PersonAdd, LivoViolet))
      add(QuickOptionItem("SHARE", "Share Room", Icons.Default.Share, LivoCyan))
      if (isCurrentUserSeated) {
        add(QuickOptionItem("LEAVE_SEAT", "Leave Seat", Icons.Default.ExitToApp, LivoRose))
      }
      add(QuickOptionItem("MINIMIZE", "Minimize", Icons.Default.PictureInPictureAlt, LivoCyan))
      add(QuickOptionItem("SAFETY", "Report/Safety", Icons.Default.Shield, LivoRose))
    }
  }

  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = themeState.elevatedCardColor) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 12.dp)
        .testTag("room_more_options_sheet")
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = room.title,
            color = primaryText,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp
          )
          Text(
            text = "ID: ${room.roomNumber} • ${room.listenersCount} online",
            color = secondaryText,
            fontSize = 11.sp
          )
        }
      }
      Spacer(modifier = Modifier.height(12.dp))

      LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.heightIn(max = 400.dp)
      ) {
        items(options, key = { it.id }) { opt ->
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = themeState.cardColor,
            border = BorderStroke(0.6.dp, themeState.borderColor),
            modifier = Modifier
              .clickable {
                onDismiss()
                if (opt.id == "SHARE" || opt.id == "INVITE") {
                  val shareText = repository.roomEngine.buildShareRoomPayload(room)
                  val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Join ${room.title} on MILO")
                    putExtra(Intent.EXTRA_TEXT, shareText)
                  }
                  runCatching {
                    context.startActivity(Intent.createChooser(intent, "Share Voice Room"))
                  }.onFailure {
                    Toast.makeText(context, shareText, Toast.LENGTH_LONG).show()
                  }
                } else {
                  onSelectOption(opt.id)
                }
              }
              .testTag("more_opt_${opt.id.lowercase()}")
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center,
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 4.dp)
            ) {
              Icon(opt.icon, contentDescription = opt.label, tint = opt.tint, modifier = Modifier.size(22.dp))
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = opt.label,
                color = primaryText,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1
              )
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(14.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomInfoDialog(
  room: RoomEntity,
  voiceState: VoiceConnectionState = VoiceConnectionState.CONNECTED,
  onReconnectVoice: () -> Unit = {},
  onMinimizeRoom: () -> Unit = {},
  onShareRoom: () -> Unit,
  onDismiss: () -> Unit
) {
  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface
  val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = themeState.elevatedCardColor,
    title = { Text(room.title, color = primaryText, fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Room ID: ${room.roomNumber} • ${room.listenersCount} Online", color = LivoCyan, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Text("Host: ${room.ownerName} (MILO ID: ${room.ownerLivoId})", color = primaryText, fontSize = 12.sp)
        Text("Layout: ${room.seatCount} Seats", color = secondaryText, fontSize = 12.sp)
        Text("Popularity: ${room.popularityScore} • Room Level: ${room.roomLevel}", color = LivoGold, fontSize = 12.sp)
        Text("Access: ${room.accessType}", color = secondaryText, fontSize = 12.sp)
        Text("Notice: ${room.announcement.ifBlank { "Welcome to My Room" }}", color = primaryText, fontSize = 12.sp)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
        ) {
          Text(
            text = "Voice: ${voiceState.name}",
            color = if (voiceState == VoiceConnectionState.CONNECTED) SpeakingGreen else LivoGold,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
          )
          if (voiceState != VoiceConnectionState.CONNECTED) {
            TextButton(onClick = onReconnectVoice) {
              Text("Reconnect", fontSize = 12.sp)
            }
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = onShareRoom, colors = ButtonDefaults.buttonColors(containerColor = LivoViolet)) {
        Text("Share Link", color = Color.White)
      }
    },
    dismissButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TextButton(onClick = {
          onDismiss()
          onMinimizeRoom()
        }) {
          Text("Minimize", color = LivoCyan)
        }
        TextButton(onClick = onDismiss) { Text("Close") }
      }
    }
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomStatisticsSheet(
  room: RoomEntity,
  repository: LivoRepository,
  onDismiss: () -> Unit
) {
  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface
  var stats by remember { mutableStateOf<RoomStatisticsSnapshot?>(null) }

  LaunchedEffect(room.id) {
    stats = repository.roomEngine.calculateRoomStatistics(room.id)
  }

  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = themeState.elevatedCardColor) {
    Column(
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 14.dp)
        .testTag("room_statistics_sheet")
    ) {
      Text("Room Statistics (${room.title})", color = primaryText, fontWeight = FontWeight.Bold, fontSize = 17.sp)
      val s = stats
      if (s == null) {
        CircularProgressIndicator(color = LivoViolet, modifier = Modifier.align(Alignment.CenterHorizontally))
      } else {
        StatMetricRow("Current Online Users", "${s.currentOnlineUsers}")
        StatMetricRow("Total Unique Visitors", "${s.totalVisitors}")
        StatMetricRow("Daily / Weekly / Monthly Visitors", "${s.dailyVisitors} / ${s.weeklyVisitors} / ${s.monthlyVisitors}")
        StatMetricRow("Total Gifts Received", "${String.format("%,d", s.totalGiftsReceivedCoins)} 🪙 (${s.totalGiftCount} items)")
        StatMetricRow("Active Speakers / Total Seats", "${s.activeSpeakersCount} / ${room.seatCount}")
        StatMetricRow("Total / Avg Host Activity", "${s.totalActivityMinutes} min / ${s.averageActivityMinutes} min")
        StatMetricRow("Room Messages Sent", "${s.totalMessagesCount}")
      }
      Spacer(modifier = Modifier.height(10.dp))
    }
  }
}

@Composable
private fun StatMetricRow(label: String, value: String) {
  val themeState = LocalLivoThemeState.current
  Surface(shape = RoundedCornerShape(10.dp), color = themeState.cardColor, modifier = Modifier.fillMaxWidth()) {
    Row(
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
      Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
      Text(value, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomEventsSheet(
  room: RoomEntity,
  events: List<RoomEventEntity>,
  canManage: Boolean,
  repository: LivoRepository,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface
  val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant

  var title by remember { mutableStateOf("") }
  var description by remember { mutableStateOf("") }
  var delayMinutes by remember { mutableStateOf(30) }
  var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }

  LaunchedEffect(Unit) {
    while (true) {
      delay(1000)
      nowMillis = System.currentTimeMillis()
    }
  }

  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = themeState.elevatedCardColor) {
    LazyColumn(
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 580.dp)
        .testTag("room_events_sheet")
    ) {
      item {
        Text("Room Events & Schedule", color = primaryText, fontWeight = FontWeight.Bold, fontSize = 17.sp)
      }
      if (canManage) {
        item {
          OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Event Title") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
        }
        item {
          OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Event Description") },
            maxLines = 2,
            modifier = Modifier.fillMaxWidth()
          )
        }
        item {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf(15, 30, 60, 120)) { mins ->
              FilterChip(
                selected = delayMinutes == mins,
                onClick = { delayMinutes = mins },
                label = { Text("In ${mins}m", fontSize = 11.sp) }
              )
            }
          }
          Spacer(modifier = Modifier.height(6.dp))
          Button(
            onClick = {
              scope.launch {
                val res = repository.roomEngine.createRoomEvent(
                  roomId = room.id,
                  title = title,
                  description = description,
                  scheduledAtMillis = System.currentTimeMillis() + (delayMinutes * 60_000L)
                )
                if (res.isSuccess) {
                  title = ""
                  description = ""
                  Toast.makeText(context, "Event scheduled!", Toast.LENGTH_SHORT).show()
                }
              }
            },
            enabled = title.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
            modifier = Modifier.fillMaxWidth()
          ) {
            Text("Create & Announce Event", color = Color.White, fontWeight = FontWeight.Bold)
          }
        }
      }

      if (events.isEmpty()) {
        item {
          Text("No scheduled room events yet.", color = secondaryText, fontSize = 12.sp)
        }
      } else {
        items(events, key = { it.id }) { ev ->
          val remainingSec = ((ev.scheduledAt - nowMillis) / 1000L).coerceAtLeast(0L)
          val hrs = remainingSec / 3600L
          val mins = (remainingSec % 3600L) / 60L
          val secs = remainingSec % 60L
          val countdown = if (ev.status == "CANCELLED") "Cancelled"
          else if (remainingSec == 0L) "LIVE NOW"
          else String.format("%02dh %02dm %02ds", hrs, mins, secs)

          Surface(shape = RoundedCornerShape(12.dp), color = themeState.cardColor, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
              ) {
                Text(ev.title, color = primaryText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(countdown, color = if (remainingSec == 0L && ev.status != "CANCELLED") SpeakingGreen else LivoGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
              }
              if (ev.description.isNotBlank()) {
                Text(ev.description, color = secondaryText, fontSize = 12.sp)
              }
              Text("Participants: ${ev.rsvpCount} • By ${ev.creatorName}", color = secondaryText, fontSize = 11.sp)
              if (ev.status != "CANCELLED") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                  Button(
                    onClick = {
                      scope.launch {
                        val joined = repository.roomEngine.toggleEventRsvp(ev.id).getOrDefault(false)
                        Toast.makeText(context, if (joined) "Joined event reminder" else "Left event", Toast.LENGTH_SHORT).show()
                      }
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LivoCyan)
                  ) {
                    Text("RSVP / Participate", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                  }
                  if (canManage) {
                    TextButton(onClick = {
                      scope.launch { repository.roomEngine.cancelRoomEvent(room.id, ev.id) }
                    }) {
                      Text("Cancel Event", color = LivoRose, fontSize = 11.sp)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomRankingsSheet(
  repository: LivoRepository,
  onDismiss: () -> Unit
) {
  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface
  val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant

  var selectedFilter by remember { mutableStateOf(RoomRankingFilter.POPULAR_ROOMS) }
  var selectedPeriod by remember { mutableStateOf(RankingPeriod.DAILY) }
  var items by remember { mutableStateOf<List<RankingItem>>(emptyList()) }

  LaunchedEffect(selectedFilter, selectedPeriod) {
    items = repository.roomEngine.getFilteredRoomRankings(selectedFilter, selectedPeriod)
  }

  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = themeState.elevatedCardColor) {
    Column(
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 560.dp)
        .padding(horizontal = 16.dp, vertical = 12.dp)
        .testTag("room_rankings_sheet")
    ) {
      Text("Live Room & Host Rankings", color = primaryText, fontWeight = FontWeight.Bold, fontSize = 17.sp)
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(RoomRankingFilter.entries) { f ->
          FilterChip(selected = selectedFilter == f, onClick = { selectedFilter = f }, label = { Text(f.displayName, fontSize = 11.sp) })
        }
      }
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(listOf(RankingPeriod.DAILY, RankingPeriod.WEEKLY, RankingPeriod.MONTHLY)) { p ->
          FilterChip(selected = selectedPeriod == p, onClick = { selectedPeriod = p }, label = { Text(p.name, fontSize = 10.sp) })
        }
      }
      if (items.isEmpty()) {
        Text("No ranking activity recorded for this period yet.", color = secondaryText, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
      } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          items(items, key = { "${selectedFilter}_${selectedPeriod}_${it.entityId}" }) { item ->
            Surface(shape = RoundedCornerShape(10.dp), color = themeState.cardColor, modifier = Modifier.fillMaxWidth()) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.padding(10.dp)
              ) {
                Text("#${item.rank} ${item.name}", color = primaryText, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text("${String.format("%,d", item.score)} pts", color = LivoGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomSafetyAndAppealsSheet(
  room: RoomEntity,
  appeals: List<RoomAppealEntity>,
  canReviewAppeals: Boolean,
  repository: LivoRepository,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface
  val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant

  var reportReason by remember { mutableStateOf("Inappropriate voice content") }
  var reportDetails by remember { mutableStateOf("") }
  var appealText by remember { mutableStateOf("") }

  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = themeState.elevatedCardColor) {
    LazyColumn(
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 560.dp)
    ) {
      item {
        Text("Room Safety, Reports & Appeals", color = primaryText, fontWeight = FontWeight.Bold, fontSize = 17.sp)
      }
      item {
        OutlinedTextField(
          value = reportReason,
          onValueChange = { reportReason = it },
          label = { Text("Report Reason") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedTextField(
          value = reportDetails,
          onValueChange = { reportDetails = it },
          label = { Text("Report Details") },
          maxLines = 2,
          modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(6.dp))
        Button(
          onClick = {
            scope.launch {
              repository.report("ROOM", room.id, room.title, reportReason, reportDetails)
              reportDetails = ""
              Toast.makeText(context, "Room report submitted", Toast.LENGTH_SHORT).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = LivoRose),
          modifier = Modifier.fillMaxWidth()
        ) {
          Text("Report Room", color = Color.White, fontWeight = FontWeight.Bold)
        }
      }

      item {
        HorizontalDivider(color = themeState.borderColor)
        Text("Submit Restriction Appeal", color = LivoCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        OutlinedTextField(
          value = appealText,
          onValueChange = { appealText = it },
          label = { Text("Appeal explanation...") },
          maxLines = 2,
          modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedButton(
          onClick = {
            scope.launch {
              val res = repository.roomEngine.submitRoomAppeal(room.id, "CHAT_MUTED", appealText)
              if (res.isSuccess) {
                appealText = ""
                Toast.makeText(context, "Appeal submitted", Toast.LENGTH_SHORT).show()
              }
            }
          },
          enabled = appealText.isNotBlank(),
          modifier = Modifier.fillMaxWidth()
        ) {
          Text("Submit Appeal", color = LivoCyan)
        }
      }

      if (canReviewAppeals && appeals.isNotEmpty()) {
        item {
          Text("Room Appeals Review (${appeals.size})", color = LivoGold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        items(appeals, key = { it.id }) { ap ->
          Surface(shape = RoundedCornerShape(10.dp), color = themeState.cardColor, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp)) {
              Text("${ap.userName} • ${ap.status}", color = primaryText, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              Text(ap.appealReason, color = secondaryText, fontSize = 11.sp)
              if (ap.status == "PENDING") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  TextButton(onClick = {
                    scope.launch { repository.roomEngine.resolveRoomAppeal(ap.id, false, "Maintained by moderator") }
                  }) { Text("Reject", color = LivoRose, fontSize = 11.sp) }
                  Button(onClick = {
                    scope.launch { repository.roomEngine.resolveRoomAppeal(ap.id, true, "Approved by moderator") }
                  }) { Text("Approve & Unban", fontSize = 11.sp) }
                }
              }
            }
          }
        }
      }
    }
  }
}
