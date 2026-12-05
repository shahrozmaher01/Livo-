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
  repository: LivoRepository,
  onSelectOption: (String) -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val options = remember(isOwner, canEditSettings, canManageNotices) {
    buildList {
      add(QuickOptionItem("INFO", "Room Info", Icons.Default.Info, LivoCyanLight))
      add(QuickOptionItem("MEMBERS", "Members", Icons.Default.Groups, SpeakingGreen))
      add(QuickOptionItem("RANKINGS", "Rankings", Icons.Default.EmojiEvents, LivoGold))
      add(QuickOptionItem("GIFT_HISTORY", "Gift History", Icons.Default.CardGiftcard, LivoRose))
      add(QuickOptionItem("AUDIO", "Audio", Icons.Default.GraphicEq, LivoCyan))
      add(QuickOptionItem("CHAT_HISTORY", "Chat & Rules", Icons.Default.Forum, LivoVioletLight))
      add(QuickOptionItem("EVENTS", "Room Events", Icons.Default.Event, LivoGoldLight))
      add(QuickOptionItem("BACKPACK", "Backpack", Icons.Default.Backpack, Color(0xFF34D399)))
      add(QuickOptionItem("ANNOUNCEMENTS", "Notices", Icons.Default.Campaign, LivoGold))
      if (canEditSettings || canManageNotices) {
        add(QuickOptionItem("THEMES", "Themes", Icons.Default.Palette, LivoVioletLight))
      }
      if (canEditSettings) {
        add(QuickOptionItem("SETTINGS", "Settings", Icons.Default.Tune, Color.White))
      }
      if (isOwner) {
        add(QuickOptionItem("ROLES", "Admins/Mods", Icons.Default.AdminPanelSettings, LivoGold))
        add(QuickOptionItem("STATS", "Statistics", Icons.Default.Analytics, SpeakingGreen))
      }
      add(QuickOptionItem("SAFETY", "Report/Appeal", Icons.Default.Shield, LivoRose))
      add(QuickOptionItem("SHARE", "Share Room", Icons.Default.Share, LivoCyanLight))
      add(QuickOptionItem("INVITE", "Invite Friends", Icons.Default.PersonAdd, LivoVioletLight))
    }
  }

  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = DarkSurfaceElevated) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 12.dp)
        .testTag("room_more_options_sheet")
    ) {
      Text("Room Quick Actions", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
      Spacer(modifier = Modifier.height(12.dp))

      LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.heightIn(max = 360.dp)
      ) {
        items(options, key = { it.id }) { opt ->
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = DarkSurfaceCard,
            border = BorderStroke(0.6.dp, DarkSurfaceBorder),
            modifier = Modifier
              .clickable {
                onDismiss()
                if (opt.id == "SHARE" || opt.id == "INVITE") {
                  val shareText = repository.roomEngine.buildShareRoomPayload(room)
                  val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Join ${room.title} on LIVO")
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
              Text(opt.label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1)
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
  onShareRoom: () -> Unit,
  onDismiss: () -> Unit
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = DarkSurfaceElevated,
    title = { Text(room.title, color = Color.White, fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Room ID: ${room.roomNumber}", color = LivoCyanLight, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Text("Host: ${room.ownerName} (LIVO ID: ${room.ownerLivoId})", color = Color.White, fontSize = 12.sp)
        Text("Category: ${room.category.displayName} • Layout: ${room.seatCount} Seats", color = TextSecondary, fontSize = 12.sp)
        Text("Popularity: ${room.popularityScore} • Room Level: ${room.roomLevel}", color = LivoGoldLight, fontSize = 12.sp)
        Text("Access: ${room.accessType}", color = TextSecondary, fontSize = 12.sp)
        Text("Notice: ${room.announcement}", color = Color.White, fontSize = 12.sp)
      }
    },
    confirmButton = {
      Button(onClick = onShareRoom, colors = ButtonDefaults.buttonColors(containerColor = LivoViolet)) {
        Text("Share Link")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Close") }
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
  var stats by remember { mutableStateOf<RoomStatisticsSnapshot?>(null) }

  LaunchedEffect(room.id) {
    stats = repository.roomEngine.calculateRoomStatistics(room.id)
  }

  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = DarkSurfaceElevated) {
    Column(
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 14.dp)
        .testTag("room_statistics_sheet")
    ) {
      Text("Room Statistics (${room.title})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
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
  Surface(shape = RoundedCornerShape(10.dp), color = DarkSurfaceCard, modifier = Modifier.fillMaxWidth()) {
    Row(
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
      Text(label, color = TextSecondary, fontSize = 12.sp)
      Text(value, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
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

  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = DarkSurfaceElevated) {
    LazyColumn(
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 580.dp)
        .testTag("room_events_sheet")
    ) {
      item {
        Text("Room Events & Schedule", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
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
            Text("Create & Announce Event", fontWeight = FontWeight.Bold)
          }
        }
      }

      if (events.isEmpty()) {
        item {
          Text("No scheduled room events yet.", color = TextTertiary, fontSize = 12.sp)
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

          Surface(shape = RoundedCornerShape(12.dp), color = DarkSurfaceCard, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
              ) {
                Text(ev.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(countdown, color = if (remainingSec == 0L && ev.status != "CANCELLED") SpeakingGreen else LivoGoldLight, fontSize = 11.sp, fontWeight = FontWeight.Bold)
              }
              if (ev.description.isNotBlank()) {
                Text(ev.description, color = TextSecondary, fontSize = 12.sp)
              }
              Text("Participants: ${ev.rsvpCount} • By ${ev.creatorName}", color = TextTertiary, fontSize = 11.sp)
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
  var selectedFilter by remember { mutableStateOf(RoomRankingFilter.POPULAR_ROOMS) }
  var selectedPeriod by remember { mutableStateOf(RankingPeriod.DAILY) }
  var items by remember { mutableStateOf<List<RankingItem>>(emptyList()) }

  LaunchedEffect(selectedFilter, selectedPeriod) {
    items = repository.roomEngine.getFilteredRoomRankings(selectedFilter, selectedPeriod)
  }

  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = DarkSurfaceElevated) {
    Column(
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 560.dp)
        .padding(horizontal = 16.dp, vertical = 12.dp)
        .testTag("room_rankings_sheet")
    ) {
      Text("Live Room & Host Rankings", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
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
        Text("No ranking activity recorded for this period yet.", color = TextTertiary, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
      } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          items(items, key = { "${selectedFilter}_${selectedPeriod}_${it.entityId}" }) { item ->
            Surface(shape = RoundedCornerShape(10.dp), color = DarkSurfaceCard, modifier = Modifier.fillMaxWidth()) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.padding(10.dp)
              ) {
                Text("#${item.rank} ${item.name}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text("${String.format("%,d", item.score)} pts", color = LivoGoldLight, fontWeight = FontWeight.Bold, fontSize = 12.sp)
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
  var reportReason by remember { mutableStateOf("Inappropriate voice content") }
  var reportDetails by remember { mutableStateOf("") }
  var appealText by remember { mutableStateOf("") }

  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = DarkSurfaceElevated) {
    LazyColumn(
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 560.dp)
    ) {
      item {
        Text("Room Safety, Reports & Appeals", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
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
          Text("Report Room", fontWeight = FontWeight.Bold)
        }
      }

      item {
        HorizontalDivider(color = DarkSurfaceBorder)
        Text("Submit Restriction Appeal", color = LivoCyanLight, fontWeight = FontWeight.Bold, fontSize = 12.sp)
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
          Text("Submit Appeal", color = LivoCyanLight)
        }
      }

      if (canReviewAppeals && appeals.isNotEmpty()) {
        item {
          Text("Room Appeals Review (${appeals.size})", color = LivoGoldLight, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        items(appeals, key = { it.id }) { ap ->
          Surface(shape = RoundedCornerShape(10.dp), color = DarkSurfaceCard, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp)) {
              Text("${ap.userName} • ${ap.status}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              Text(ap.appealReason, color = TextSecondary, fontSize = 11.sp)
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
