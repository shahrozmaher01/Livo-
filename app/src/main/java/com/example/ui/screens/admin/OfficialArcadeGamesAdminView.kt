package com.example.ui.screens.admin

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.example.data.arcade.*
import com.example.data.repository.LivoRepository
import com.example.ui.screens.enterprise.EnterpriseColors
import com.example.ui.screens.enterprise.enterpriseTextFieldColors
import kotlinx.coroutines.launch

/**
 * Official Panel management hub for all 7 free-play Livo Arcade Games:
 * Roulette, Rocket Flight, Ocean Hunt, Glory Cup, Animal Wheel, Fruit Wheel, Royal Spin.
 */
@Composable
fun OfficialArcadeGamesAdminView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val arcadeRepo = remember(context) { LivoArcadeGamesRepository.get(context) }
  val configs by arcadeRepo.configs.collectAsState()
  val isConnected by arcadeRepo.isConnected.collectAsState()

  val isAuthorized = LivoArcadeGamesRepository.isOfficialAuthorized(currentUser)
  var selectedGame by remember { mutableStateOf(ArcadeGameId.ROULETTE) }
  val activeConfig = configs[selectedGame.id] ?: arcadeRepo.configFor(selectedGame)
  val history by arcadeRepo.observeHistory(selectedGame).collectAsState()
  val leaderboard by arcadeRepo.observeLeaderboard(selectedGame).collectAsState()

  var displayName by remember(activeConfig) { mutableStateOf(activeConfig.displayName) }
  var iconEmoji by remember(activeConfig) { mutableStateOf(activeConfig.iconEmoji) }
  var bgUrl by remember(activeConfig) { mutableStateOf(activeConfig.backgroundUrl) }
  var isEnabled by remember(activeConfig) { mutableStateOf(activeConfig.isEnabled) }
  var roomAccess by remember(activeConfig) { mutableStateOf(activeConfig.isRoomAccessEnabled) }
  var soundEnabled by remember(activeConfig) { mutableStateOf(activeConfig.soundEnabled) }
  var musicEnabled by remember(activeConfig) { mutableStateOf(activeConfig.musicEnabled) }
  var animationsEnabled by remember(activeConfig) { mutableStateOf(activeConfig.animationsEnabled) }
  var leaderboardEnabled by remember(activeConfig) { mutableStateOf(activeConfig.leaderboardEnabled) }
  var maintenanceMode by remember(activeConfig) { mutableStateOf(activeConfig.maintenanceMode) }
  var countdownStr by remember(activeConfig) { mutableStateOf(activeConfig.countdownSeconds.toString()) }
  var roundSecStr by remember(activeConfig) { mutableStateOf(activeConfig.roundDurationSeconds.toString()) }
  var basePtsStr by remember(activeConfig) { mutableStateOf(activeConfig.baseFreePoints.toString()) }
  var customJson by remember(activeConfig) { mutableStateOf(activeConfig.customItemsJson) }

  LazyColumn(
    contentPadding = PaddingValues(12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier.fillMaxSize().testTag("official_arcade_games_admin")
  ) {
    item {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = EnterpriseColors.SurfaceCard,
        border = BorderStroke(0.8.dp, if (isConnected) EnterpriseColors.Emerald else EnterpriseColors.Crimson),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.padding(12.dp)
        ) {
          Column {
            Text("7 Arcade Games Control Center", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(
              "Server Sync: ${if (isConnected) "ONLINE" else "OFFLINE"} • Players Recorded: ${leaderboard.size} • Rounds: ${history.size}",
              color = EnterpriseColors.TextMuted,
              fontSize = 10.5.sp
            )
          }
        }
      }
    }

    if (!isAuthorized) {
      item {
        Text(
          "Only authorized Official Panel administrators can modify arcade game settings.",
          color = EnterpriseColors.Crimson,
          fontSize = 12.sp,
          modifier = Modifier.testTag("arcade_admin_readonly_notice")
        )
      }
    }

    item {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(ArcadeGameId.entries, key = { it.id }) { g ->
          FilterChip(
            selected = selectedGame == g,
            onClick = { selectedGame = g },
            label = { Text("${g.emoji} ${g.defaultTitle.removePrefix("MILO ")}", fontSize = 10.5.sp) },
            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("arcade_admin_chip_${g.id}")
          )
        }
      }
    }

    item {
      Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(0.8.dp, EnterpriseColors.GoldBorder),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("${selectedGame.emoji} ${activeConfig.displayName} Settings", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          AdminSwitchRow("Game Enabled", isEnabled) { isEnabled = it }
          AdminSwitchRow("Voice Room Access Enabled", roomAccess) { roomAccess = it }
          AdminSwitchRow("Maintenance Mode", maintenanceMode) { maintenanceMode = it }
          AdminSwitchRow("Sound Effects Allowed", soundEnabled) { soundEnabled = it }
          AdminSwitchRow("Background Music Allowed", musicEnabled) { musicEnabled = it }
          AdminSwitchRow("Animations Enabled", animationsEnabled) { animationsEnabled = it }
          AdminSwitchRow("Leaderboard Enabled", leaderboardEnabled) { leaderboardEnabled = it }

          OutlinedTextField(
            value = displayName,
            onValueChange = { displayName = it },
            label = { Text("Display Name") },
            colors = enterpriseTextFieldColors(),
            modifier = Modifier.fillMaxWidth()
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = iconEmoji,
              onValueChange = { iconEmoji = it.take(4) },
              label = { Text("Icon") },
              colors = enterpriseTextFieldColors(),
              modifier = Modifier.weight(0.4f)
            )
            OutlinedTextField(
              value = bgUrl,
              onValueChange = { bgUrl = it },
              label = { Text("Background URL (Optional)") },
              colors = enterpriseTextFieldColors(),
              modifier = Modifier.weight(1f)
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = countdownStr,
              onValueChange = { countdownStr = it.filter(Char::isDigit) },
              label = { Text("Countdown (s)") },
              colors = enterpriseTextFieldColors(),
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = roundSecStr,
              onValueChange = { roundSecStr = it.filter(Char::isDigit) },
              label = { Text("Round Sec") },
              colors = enterpriseTextFieldColors(),
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = basePtsStr,
              onValueChange = { basePtsStr = it.filter(Char::isDigit) },
              label = { Text("Base Pts") },
              colors = enterpriseTextFieldColors(),
              modifier = Modifier.weight(1f)
            )
          }
          if (selectedGame == ArcadeGameId.GLORY_CUP || selectedGame == ArcadeGameId.ROYAL_SPIN) {
            OutlinedTextField(
              value = customJson,
              onValueChange = { customJson = it },
              label = { Text("Custom Teams/Categories JSON (Optional)") },
              colors = enterpriseTextFieldColors(),
              modifier = Modifier.fillMaxWidth()
            )
          }
          Button(
            enabled = isAuthorized,
            onClick = {
              scope.launch {
                val res = arcadeRepo.updateGameConfig(
                  currentUser,
                  activeConfig.copy(
                    displayName = displayName,
                    iconEmoji = iconEmoji,
                    backgroundUrl = bgUrl,
                    isEnabled = isEnabled,
                    isRoomAccessEnabled = roomAccess,
                    maintenanceMode = maintenanceMode,
                    soundEnabled = soundEnabled,
                    musicEnabled = musicEnabled,
                    animationsEnabled = animationsEnabled,
                    leaderboardEnabled = leaderboardEnabled,
                    countdownSeconds = countdownStr.toIntOrNull() ?: selectedGame.defaultCountdownSec,
                    roundDurationSeconds = roundSecStr.toIntOrNull() ?: selectedGame.defaultRoundSec,
                    baseFreePoints = basePtsStr.toIntOrNull() ?: selectedGame.defaultBasePoints,
                    customItemsJson = customJson
                  )
                )
                Toast.makeText(
                  context,
                  res.fold({ "Saved ${it.displayName}" }, { it.message ?: "Save blocked" }),
                  Toast.LENGTH_SHORT
                ).show()
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("save_arcade_config_btn")
          ) { Text("Save Game Configuration", fontWeight = FontWeight.Bold) }
        }
      }
    }

    item {
      Text("Recent Rounds (${history.size})", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
    if (history.isEmpty()) {
      item { Text("No completed rounds yet.", color = EnterpriseColors.TextMuted, fontSize = 11.5.sp) }
    } else {
      items(history.take(15), key = { it.roundId }) { h ->
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = EnterpriseColors.SurfaceCard,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(10.dp)
          ) {
            Column {
              Text("${h.roundId} • ${h.resultLabel}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              Text("Scope: ${h.roomScopeId.ifBlank { "Global" }} • Players: ${h.participantCount}", color = EnterpriseColors.TextMuted, fontSize = 10.sp)
            }
            Text(ArcadeValidation.formatTime(h.timestampMs), color = EnterpriseColors.TextMuted, fontSize = 9.5.sp)
          }
        }
      }
    }
  }
}
