package com.example.ui.screens.arcade

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.arcade.*
import com.example.ui.components.UserAvatar
import kotlinx.coroutines.delay

@DrawableRes
fun arcadeDrawableRes(gameId: ArcadeGameId): Int = when (gameId) {
  ArcadeGameId.ROULETTE -> R.drawable.arcade_livo_roulette
  ArcadeGameId.ROCKET_FLIGHT -> R.drawable.arcade_livo_rocket
  ArcadeGameId.OCEAN_HUNT -> R.drawable.arcade_livo_ocean
  ArcadeGameId.GLORY_CUP -> R.drawable.arcade_livo_glory_cup
  ArcadeGameId.ANIMAL_WHEEL -> R.drawable.arcade_livo_animal_wheel
  ArcadeGameId.FRUIT_WHEEL -> R.drawable.arcade_livo_fruit_wheel
  ArcadeGameId.ROYAL_SPIN -> R.drawable.arcade_livo_royal_spin
}

object ArcadePalette {
  val Gold = Color(0xFFD4AF37)
  val GoldBright = Color(0xFFFFE082)
  val EmeraldDeep = Color(0xFF062C22)
  val Obsidian = Color(0xFF060812)
  val SurfaceDark = Color(0xCC0D1324)
  val TextMain = Color(0xFFF8FAFC)
  val TextMuted = Color(0xFF94A3B8)
  val OnlineGreen = Color(0xFF34D399)
  val DangerRed = Color(0xFFEF4444)
  val NeonCyan = Color(0xFF00E5FF)
  val RoyalPurple = Color(0xFFA855F7)
}

@Composable
fun ArcadeLoadingScreen(
  gameId: ArcadeGameId,
  displayName: String,
  onReady: () -> Unit
) {
  var progress by remember { mutableFloatStateOf(0.08f) }
  LaunchedEffect(gameId) {
    val steps = listOf(0.28f, 0.56f, 0.84f, 1f)
    for (target in steps) {
      delay(140)
      progress = target
    }
    delay(120)
    onReady()
  }

  val animProgress by animateFloatAsState(
    targetValue = progress,
    animationSpec = tween(180),
    label = "arcade_loading_progress"
  )
  val accent = Color(gameId.accentHex)

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(ArcadePalette.Obsidian)
      .testTag("arcade_loading_${gameId.id}")
  ) {
    Image(
      painter = painterResource(id = arcadeDrawableRes(gameId)),
      contentDescription = displayName,
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize()
    )
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            listOf(
              Color(0x9904060E),
              Color(0xCC04060E),
              Color(0xF504060E)
            )
          )
        )
    )
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(14.dp),
      modifier = Modifier
        .align(Alignment.Center)
        .padding(horizontal = 32.dp)
    ) {
      Surface(
        shape = CircleShape,
        color = accent.copy(alpha = 0.2f),
        border = BorderStroke(1.5.dp, accent),
        modifier = Modifier.size(72.dp)
      ) {
        Box(contentAlignment = Alignment.Center) {
          Text(gameId.emoji, fontSize = 34.sp)
        }
      }
      Text(
        text = displayName,
        color = ArcadePalette.GoldBright,
        fontSize = 24.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = 1.5.sp,
        textAlign = TextAlign.Center
      )
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = ArcadePalette.OnlineGreen.copy(alpha = 0.16f),
        border = BorderStroke(0.8.dp, ArcadePalette.OnlineGreen.copy(alpha = 0.6f))
      ) {
        Text(
          text = "FREE PLAY • NO WAGERING",
          color = ArcadePalette.OnlineGreen,
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
        )
      }
      Spacer(modifier = Modifier.height(8.dp))
      LinearProgressIndicator(
        progress = { animProgress },
        color = accent,
        trackColor = Color.White.copy(alpha = 0.16f),
        modifier = Modifier
          .fillMaxWidth()
          .height(6.dp)
          .clip(RoundedCornerShape(4.dp))
      )
      Text(
        text = "Loading arena... ${(animProgress * 100).toInt()}%",
        color = ArcadePalette.TextMuted,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Medium
      )
    }
  }
}

@Composable
fun ArcadeMaintenanceView(
  displayName: String,
  message: String,
  onBack: () -> Unit
) {
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .fillMaxSize()
      .background(ArcadePalette.Obsidian)
      .padding(24.dp)
      .testTag("arcade_maintenance_view")
  ) {
    Card(
      shape = RoundedCornerShape(20.dp),
      colors = CardDefaults.cardColors(containerColor = Color(0xFF10172A)),
      border = BorderStroke(1.dp, ArcadePalette.Gold.copy(alpha = 0.55f))
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(24.dp)
      ) {
        Icon(Icons.Default.Build, contentDescription = null, tint = ArcadePalette.GoldBright, modifier = Modifier.size(40.dp))
        Text(displayName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text(message, color = ArcadePalette.TextMuted, fontSize = 12.5.sp, textAlign = TextAlign.Center)
        Button(
          onClick = onBack,
          colors = ButtonDefaults.buttonColors(containerColor = ArcadePalette.Gold, contentColor = Color.Black),
          modifier = Modifier.defaultMinSize(minHeight = 48.dp)
        ) {
          Text("Return", fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

@Composable
fun ArcadeTopBar(
  title: String,
  roundId: String,
  isConnected: Boolean,
  sfxEnabled: Boolean,
  musicEnabled: Boolean,
  onBack: () -> Unit,
  onToggleSfx: () -> Unit,
  onToggleMusic: () -> Unit,
  onShowHistory: () -> Unit,
  onShowLeaderboard: (() -> Unit)? = null,
  onShowHelp: () -> Unit
) {
  Surface(
    color = Color(0xE0070A16),
    border = BorderStroke(0.6.dp, ArcadePalette.Gold.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth()
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier
        .fillMaxWidth()
        .statusBarsPadding()
        .padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
      IconButton(onClick = onBack, modifier = Modifier.testTag("arcade_back_button")) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          color = ArcadePalette.GoldBright,
          fontSize = 13.sp,
          fontWeight = FontWeight.Black,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
          Box(
            modifier = Modifier
              .size(6.dp)
              .clip(CircleShape)
              .background(if (isConnected) ArcadePalette.OnlineGreen else ArcadePalette.DangerRed)
          )
          Text(
            text = if (roundId.isNotBlank()) "$roundId • FREE PLAY" else "FREE PLAY",
            color = ArcadePalette.TextMuted,
            fontSize = 9.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
      IconButton(onClick = onToggleSfx, modifier = Modifier.testTag("arcade_sfx_toggle")) {
        Icon(
          imageVector = if (sfxEnabled) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
          contentDescription = "Sound Effects",
          tint = if (sfxEnabled) ArcadePalette.GoldBright else ArcadePalette.TextMuted,
          modifier = Modifier.size(19.dp)
        )
      }
      IconButton(onClick = onToggleMusic, modifier = Modifier.testTag("arcade_music_toggle")) {
        Icon(
          imageVector = if (musicEnabled) Icons.Default.MusicNote else Icons.Default.MusicOff,
          contentDescription = "Background Music",
          tint = if (musicEnabled) ArcadePalette.NeonCyan else ArcadePalette.TextMuted,
          modifier = Modifier.size(19.dp)
        )
      }
      IconButton(onClick = onShowHistory, modifier = Modifier.testTag("arcade_history_button")) {
        Icon(Icons.Default.History, contentDescription = "History", tint = Color.White, modifier = Modifier.size(19.dp))
      }
      if (onShowLeaderboard != null) {
        IconButton(onClick = onShowLeaderboard, modifier = Modifier.testTag("arcade_leaderboard_button")) {
          Icon(Icons.Default.EmojiEvents, contentDescription = "Leaderboard", tint = ArcadePalette.GoldBright, modifier = Modifier.size(19.dp))
        }
      }
      IconButton(onClick = onShowHelp, modifier = Modifier.testTag("arcade_help_button")) {
        Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = "Help", tint = Color.White, modifier = Modifier.size(19.dp))
      }
    }
  }
}

@Composable
fun ArcadeFreePlayPill(text: String = "FREE PLAY POINTS ONLY") {
  Surface(
    shape = RoundedCornerShape(999.dp),
    color = ArcadePalette.OnlineGreen.copy(alpha = 0.14f),
    border = BorderStroke(0.6.dp, ArcadePalette.OnlineGreen.copy(alpha = 0.55f))
  ) {
    Text(
      text = text,
      color = ArcadePalette.OnlineGreen,
      fontSize = 9.sp,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
    )
  }
}

@Composable
fun ArcadeParticipantsStrip(participants: List<ArcadeParticipant>) {
  if (participants.isEmpty()) return
  LazyRow(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    contentPadding = PaddingValues(horizontal = 12.dp),
    modifier = Modifier.fillMaxWidth()
  ) {
    items(participants.take(16), key = { it.userId }) { p ->
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color(0xAA10172A),
        border = BorderStroke(0.6.dp, ArcadePalette.Gold.copy(alpha = 0.35f))
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
          modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        ) {
          UserAvatar(photoUrl = p.avatarUrl, size = 18.dp)
          Text(
            text = if (p.predictions.isNotEmpty()) "${p.nickname} (${p.predictions.size})" else p.nickname,
            color = Color.White,
            fontSize = 9.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }
  }
}

@Composable
fun ArcadeHistoryDialog(
  title: String,
  roundHistory: List<ArcadeRoundHistory>,
  playerHistory: List<ArcadePlayerHistoryEntry>,
  onDismiss: () -> Unit
) {
  var showPersonal by remember { mutableStateOf(false) }
  var page by remember { mutableIntStateOf(0) }
  val pageSize = 15

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = Color(0xFF0E1428),
    title = {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("$title — History", color = ArcadePalette.GoldBright, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = !showPersonal,
            onClick = { showPersonal = false; page = 0 },
            label = { Text("Rounds (${roundHistory.size})", fontSize = 11.sp) },
            modifier = Modifier.defaultMinSize(minHeight = 40.dp)
          )
          FilterChip(
            selected = showPersonal,
            onClick = { showPersonal = true; page = 0 },
            label = { Text("My Results (${playerHistory.size})", fontSize = 11.sp) },
            modifier = Modifier.defaultMinSize(minHeight = 40.dp)
          )
        }
      }
    },
    text = {
      if (!showPersonal) {
        if (roundHistory.isEmpty()) {
          Text("No completed rounds recorded yet.", color = ArcadePalette.TextMuted, fontSize = 12.sp)
        } else {
          val maxPage = ((roundHistory.size - 1) / pageSize).coerceAtLeast(0)
          val pageItems = roundHistory.drop(page * pageSize).take(pageSize)
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.heightIn(max = 310.dp)) {
              items(pageItems, key = { it.roundId }) { h ->
                val badgeColor = when (h.resultColor) {
                  "RED" -> Color(0xFFEF4444)
                  "BLACK" -> Color(0xFF334155)
                  "GREEN" -> Color(0xFF10B981)
                  else -> ArcadePalette.Gold
                }
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = Color(0xFF18203A),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(10.dp)
                  ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                          .size(32.dp)
                          .clip(CircleShape)
                          .background(badgeColor)
                      ) {
                        Text(h.resultLabel.take(3), color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp)
                      }
                      Column {
                        Text(h.resultLabel, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text("${h.roundId} • ${h.resultColor} ${if (h.resultParity != "N/A") "• ${h.resultParity}" else ""}", color = ArcadePalette.TextMuted, fontSize = 9.5.sp)
                      }
                    }
                    Text(ArcadeValidation.formatTime(h.timestampMs), color = ArcadePalette.TextMuted, fontSize = 9.5.sp)
                  }
                }
              }
            }
            if (maxPage > 0) {
              Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                TextButton(enabled = page > 0, onClick = { page-- }) { Text("Prev") }
                Text("Page ${page + 1} / ${maxPage + 1}", color = ArcadePalette.TextMuted, fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterVertically))
                TextButton(enabled = page < maxPage, onClick = { page++ }) { Text("Next") }
              }
            }
          }
        }
      } else {
        if (playerHistory.isEmpty()) {
          Text("Play a round to record your personal results.", color = ArcadePalette.TextMuted, fontSize = 12.sp)
        } else {
          LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.heightIn(max = 330.dp)) {
            items(playerHistory, key = { it.entryId }) { e ->
              Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFF18203A), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(e.winningResult, color = ArcadePalette.GoldBright, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text(
                      "+${e.pointsEarned} pts (${e.status})",
                      color = if (e.pointsEarned > 0) ArcadePalette.OnlineGreen else ArcadePalette.TextMuted,
                      fontWeight = FontWeight.Bold,
                      fontSize = 11.sp
                    )
                  }
                  Text("Pick: ${e.selectionSummary} • ${e.roundId}", color = ArcadePalette.TextMuted, fontSize = 9.5.sp)
                  Text(ArcadeValidation.formatTime(e.timestampMs), color = ArcadePalette.TextMuted, fontSize = 9.sp)
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Close", color = ArcadePalette.GoldBright) }
    }
  )
}

@Composable
fun ArcadeLeaderboardDialog(
  title: String,
  entries: List<ArcadeLeaderboardEntry>,
  topLimit: Int = 20,
  onDismiss: () -> Unit
) {
  var period by remember { mutableStateOf("DAILY") }
  val periods = listOf("DAILY", "WEEKLY", "MONTHLY", "ALL")
  val nowDay = remember { ArcadeValidation.dayKey() }
  val nowWeek = remember { ArcadeValidation.weekKey() }
  val nowMonth = remember { ArcadeValidation.monthKey() }

  val ranked = remember(entries, period, topLimit) {
    entries.map { e ->
      val pts = when (period) {
        "DAILY" -> if (e.dayKey == nowDay) e.dailyPoints else 0L
        "WEEKLY" -> if (e.weekKey == nowWeek) e.weeklyPoints else 0L
        "MONTHLY" -> if (e.monthKey == nowMonth) e.monthlyPoints else 0L
        else -> e.totalPoints
      }
      e to pts
    }
      .filter { period == "ALL" || it.second > 0L }
      .sortedByDescending { it.second }
      .take(topLimit)
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = Color(0xFF0E1428),
    title = {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("$title — Leaderboard", color = ArcadePalette.GoldBright, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(periods) { p ->
            FilterChip(
              selected = period == p,
              onClick = { period = p },
              label = { Text(p, fontSize = 10.sp) },
              modifier = Modifier.defaultMinSize(minHeight = 40.dp)
            )
          }
        }
      }
    },
    text = {
      if (ranked.isEmpty()) {
        Text("No real player scores recorded for this period yet.", color = ArcadePalette.TextMuted, fontSize = 12.sp)
      } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.heightIn(max = 330.dp)) {
          items(ranked.withIndex().toList(), key = { it.value.first.userId }) { indexed ->
            val rank = indexed.index + 1
            val (entry, pts) = indexed.value
            Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFF18203A), modifier = Modifier.fillMaxWidth()) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(10.dp)
              ) {
                Text(
                  text = "#$rank",
                  color = if (rank <= 3) ArcadePalette.GoldBright else ArcadePalette.TextMuted,
                  fontWeight = FontWeight.Black,
                  fontSize = 13.sp,
                  modifier = Modifier.width(26.dp)
                )
                UserAvatar(photoUrl = entry.avatarUrl, size = 30.dp)
                Column(modifier = Modifier.weight(1f)) {
                  Text(entry.nickname, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text("ID ${entry.livoId} • ${entry.completedRounds} rounds • Best ${entry.bestScore}", color = ArcadePalette.TextMuted, fontSize = 9.5.sp)
                }
                Text("$pts pts", color = ArcadePalette.OnlineGreen, fontWeight = FontWeight.Black, fontSize = 12.sp)
              }
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Close", color = ArcadePalette.GoldBright) }
    }
  )
}

@Composable
fun ArcadeHelpDialog(
  title: String,
  rules: List<String>,
  onDismiss: () -> Unit
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = Color(0xFF0E1428),
    title = { Text("How to Play — $title", color = ArcadePalette.GoldBright, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        ArcadeFreePlayPill("100% FREE ARCADE • NO REAL MONEY OR STAKING")
        Spacer(modifier = Modifier.height(4.dp))
        rules.forEach { rule ->
          Text("• $rule", color = Color(0xFFE2E8F0), fontSize = 12.sp)
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Got It", color = ArcadePalette.GoldBright) }
    }
  )
}
