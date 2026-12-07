package com.example.ui.screens.admin

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.screens.enterprise.EnterpriseColors
import com.example.ui.screens.enterprise.enterpriseTextFieldColors
import com.example.ui.screens.enterprise.formatCompactNumber
import com.example.ui.screens.enterprise.formatEnterpriseDate
import kotlinx.coroutines.launch

@Composable
fun OfficialGamesAdminView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val games by repository.gamesEngine.observeGameCatalog().collectAsState(initial = emptyList())
  val settings by repository.gamesEngine.observeGameSettings().collectAsState(initial = GameSystemSettingsEntity())
  val permissions by repository.gamesEngine.observeGamePanelPermissions().collectAsState(initial = emptyList())
  val history by repository.gamesEngine.observeAllHistory().collectAsState(initial = emptyList())

  var subTab by remember { mutableStateOf(0) } // 0: Settings, 1: Catalog, 2: 12-Panel Perms, 3: History
  var editingGame by remember { mutableStateOf<RoomGameCatalogEntity?>(null) }

  Column(modifier = Modifier.fillMaxSize()) {
    ScrollableTabRow(
      selectedTabIndex = subTab,
      containerColor = EnterpriseColors.SurfaceSidebar,
      contentColor = EnterpriseColors.GoldBright,
      edgePadding = 10.dp
    ) {
      listOf("Global Settings", "Catalog (${games.size})", "Panel Perms", "Match History").forEachIndexed { idx, lbl ->
        Tab(selected = subTab == idx, onClick = { subTab = idx }, text = { Text(lbl, fontSize = 11.sp) })
      }
    }

    when (subTab) {
      0 -> {
        var masterEnabled by remember(settings) { mutableStateOf(settings.isGamesMasterEnabled) }
        var ownerToggle by remember(settings) { mutableStateOf(settings.allowRoomOwnersEnableDisable) }
        var rewardsEnabled by remember(settings) { mutableStateOf(settings.isRewardsEnabled) }
        var dailyCapStr by remember(settings) { mutableStateOf(settings.maxDailyRewardCoinsPerUser.toString()) }
        var maxRoomGamesStr by remember(settings) { mutableStateOf(settings.maxDailyGamesPerRoom.toString()) }

        LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
          item {
            Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), border = BorderStroke(1.dp, EnterpriseColors.GoldBorder), modifier = Modifier.fillMaxWidth()) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Room Games Master Configuration", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                AdminSwitchRow("Master Room Games Enabled", masterEnabled) { masterEnabled = it }
                AdminSwitchRow("Allow Room Owners to Toggle Games", ownerToggle) { ownerToggle = it }
                AdminSwitchRow("Game Coin & XP Rewards Enabled", rewardsEnabled) { rewardsEnabled = it }
                OutlinedTextField(
                  value = dailyCapStr,
                  onValueChange = { dailyCapStr = it.filter(Char::isDigit) },
                  label = { Text("Max Daily Reward Coins / User") },
                  colors = enterpriseTextFieldColors(),
                  modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                  value = maxRoomGamesStr,
                  onValueChange = { maxRoomGamesStr = it.filter(Char::isDigit) },
                  label = { Text("Max Daily Games / Room") },
                  colors = enterpriseTextFieldColors(),
                  modifier = Modifier.fillMaxWidth()
                )
                Button(
                  onClick = {
                    scope.launch {
                      val updated = settings.copy(
                        isGamesMasterEnabled = masterEnabled,
                        allowRoomOwnersEnableDisable = ownerToggle,
                        isRewardsEnabled = rewardsEnabled,
                        maxDailyRewardCoinsPerUser = (dailyCapStr.toLongOrNull() ?: 10_000L).coerceAtLeast(0L),
                        maxDailyGamesPerRoom = (maxRoomGamesStr.toIntOrNull() ?: 200).coerceAtLeast(1)
                      )
                      val res = repository.gamesEngine.officialUpdateSettings(updated)
                      Toast.makeText(context, res.fold({ "Game settings saved" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                    }
                  },
                  colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
                  modifier = Modifier.fillMaxWidth().height(48.dp).testTag("games_admin_save_settings_button")
                ) { Text("Save Game Settings", fontWeight = FontWeight.Bold) }
              }
            }
          }
        }
      }

      1 -> {
        LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
          items(games, key = { it.gameId }) { game ->
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
              border = BorderStroke(0.8.dp, if (game.isEnabledByOfficial) EnterpriseColors.Emerald.copy(alpha = 0.45f) else EnterpriseColors.Crimson.copy(alpha = 0.45f)),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Text(game.iconEmoji, fontSize = 24.sp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                      Text(game.name, color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                      Text("${game.category} • ${game.minPlayers}-${game.maxPlayers} players", color = EnterpriseColors.TextMuted, fontSize = 10.5.sp)
                      Text(
                        if (game.isFreePlay) "Free Play • Win +${game.rewardCoinsPerWin} 🪙"
                        else "Entry ${formatCompactNumber(game.entryCostCoins)} 🪙 • Win +${game.rewardCoinsPerWin} 🪙",
                        color = EnterpriseColors.GoldBright,
                        fontSize = 11.sp
                      )
                    }
                  }
                  Switch(
                    checked = game.isEnabledByOfficial,
                    onCheckedChange = { enabled ->
                      scope.launch {
                        val res = repository.gamesEngine.officialUpdateGameConfig(game.copy(isEnabledByOfficial = enabled))
                        Toast.makeText(context, res.fold({ "${it.name} ${if (enabled) "enabled" else "disabled"}" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                      }
                    }
                  )
                }
                OutlinedButton(
                  onClick = { editingGame = game },
                  modifier = Modifier.fillMaxWidth().height(36.dp)
                ) { Text("Edit Entry Cost & Rewards", fontSize = 11.5.sp, color = EnterpriseColors.Sky) }
              }
            }
          }
        }
      }

      2 -> {
        LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
          items(permissions, key = { it.panelType }) { perm ->
            Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), modifier = Modifier.fillMaxWidth()) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(perm.panelType, color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                AdminSwitchRow("View Games Admin", perm.canViewGamesAdmin) {
                  scope.launch { repository.gamesEngine.officialUpdatePanelPermission(perm.copy(canViewGamesAdmin = it)) }
                }
                AdminSwitchRow("Toggle Games", perm.canToggleGames) {
                  scope.launch { repository.gamesEngine.officialUpdatePanelPermission(perm.copy(canToggleGames = it)) }
                }
                AdminSwitchRow("Edit Config & Rewards", perm.canEditGameConfig) {
                  scope.launch { repository.gamesEngine.officialUpdatePanelPermission(perm.copy(canEditGameConfig = it, canGrantGameRewards = it)) }
                }
                AdminSwitchRow("Moderate Room Games", perm.canModerateRoomGames) {
                  scope.launch { repository.gamesEngine.officialUpdatePanelPermission(perm.copy(canModerateRoomGames = it)) }
                }
              }
            }
          }
        }
      }

      else -> {
        LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
          if (history.isEmpty()) {
            item { Text("No completed room game matches yet.", color = EnterpriseColors.TextMuted, fontSize = 12.sp) }
          } else {
            items(history.take(40), key = { it.id }) { h ->
              Surface(shape = RoundedCornerShape(10.dp), color = EnterpriseColors.SurfaceCard, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp)) {
                  Text("${h.gameName} • ${h.roomTitle}", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                  Text("Winner: ${h.winnerName} (+${formatCompactNumber(h.rewardCoinsAwarded)} 🪙)", color = EnterpriseColors.GoldBright, fontSize = 11.sp)
                  Text("${h.summaryText} • ${formatEnterpriseDate(h.timestamp)}", color = EnterpriseColors.TextMuted, fontSize = 10.sp)
                }
              }
            }
          }
        }
      }
    }
  }

  editingGame?.let { g ->
    var isFreePlay by remember(g) { mutableStateOf(g.isFreePlay) }
    var entryCostStr by remember(g) { mutableStateOf(g.entryCostCoins.toString()) }
    var rewardEnabled by remember(g) { mutableStateOf(g.rewardEnabled) }
    var rewardCoinsStr by remember(g) { mutableStateOf(g.rewardCoinsPerWin.toString()) }
    var rewardXpStr by remember(g) { mutableStateOf(g.rewardXpPerPlay.toString()) }
    var dailyLimitStr by remember(g) { mutableStateOf(g.dailyPlayLimit.toString()) }

    AlertDialog(
      onDismissRequest = { editingGame = null },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Configure ${g.iconEmoji} ${g.name}", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          AdminSwitchRow("Free Play (0 Coins Entry)", isFreePlay) { isFreePlay = it }
          if (!isFreePlay) {
            OutlinedTextField(value = entryCostStr, onValueChange = { entryCostStr = it.filter(Char::isDigit) }, label = { Text("Entry Cost Coins") }, colors = enterpriseTextFieldColors())
          }
          AdminSwitchRow("Rewards Enabled", rewardEnabled) { rewardEnabled = it }
          OutlinedTextField(value = rewardCoinsStr, onValueChange = { rewardCoinsStr = it.filter(Char::isDigit) }, label = { Text("Win Reward Coins") }, colors = enterpriseTextFieldColors())
          OutlinedTextField(value = rewardXpStr, onValueChange = { rewardXpStr = it.filter(Char::isDigit) }, label = { Text("Play Reward XP") }, colors = enterpriseTextFieldColors())
          OutlinedTextField(value = dailyLimitStr, onValueChange = { dailyLimitStr = it.filter(Char::isDigit) }, label = { Text("Daily Play Limit") }, colors = enterpriseTextFieldColors())
        }
      },
      confirmButton = {
        Button(
          onClick = {
            scope.launch {
              val updated = g.copy(
                isFreePlay = isFreePlay,
                entryCostCoins = if (isFreePlay) 0L else (entryCostStr.toLongOrNull() ?: 0L).coerceAtLeast(0L),
                rewardEnabled = rewardEnabled,
                rewardCoinsPerWin = (rewardCoinsStr.toLongOrNull() ?: 200L).coerceAtLeast(0L),
                rewardXpPerPlay = (rewardXpStr.toLongOrNull() ?: 15L).coerceAtLeast(0L),
                dailyPlayLimit = (dailyLimitStr.toIntOrNull() ?: 50).coerceAtLeast(1)
              )
              val res = repository.gamesEngine.officialUpdateGameConfig(updated)
              Toast.makeText(context, res.fold({ "Updated ${it.name}" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              editingGame = null
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black)
        ) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { editingGame = null }) { Text("Cancel", color = EnterpriseColors.TextMuted) } }
    )
  }
}

@Composable
fun OfficialStoriesAdminView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val config by repository.observeStoryConfig().collectAsState(initial = StorySystemConfigEntity())

  var storiesEnabled by remember(config) { mutableStateOf(config.isStoriesEnabled) }
  var expiryHoursStr by remember(config) { mutableStateOf(config.defaultExpiryHours.toString()) }
  var maxVideoSecStr by remember(config) { mutableStateOf(config.maxVideoSeconds.toString()) }
  var maxImgMbStr by remember(config) { mutableStateOf(config.maxImageSizeMb.toString()) }
  var maxVidMbStr by remember(config) { mutableStateOf(config.maxVideoSizeMb.toString()) }

  LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
    item {
      Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), border = BorderStroke(1.dp, EnterpriseColors.Sky.copy(alpha = 0.5f)), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Moments & Stories Media Policy", color = EnterpriseColors.Sky, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
          Text("Controls cloud media chunk size, video duration limits, and 24-hour Story lifecycle.", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
          AdminSwitchRow("Enable Stories System", storiesEnabled) { storiesEnabled = it }
          OutlinedTextField(value = expiryHoursStr, onValueChange = { expiryHoursStr = it.filter(Char::isDigit) }, label = { Text("Story Expiry Hours (e.g. 24)") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = maxVideoSecStr, onValueChange = { maxVideoSecStr = it.filter(Char::isDigit) }, label = { Text("Max Video Duration (seconds)") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = maxImgMbStr, onValueChange = { maxImgMbStr = it.filter(Char::isDigit) }, label = { Text("Max Image MB") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
            OutlinedTextField(value = maxVidMbStr, onValueChange = { maxVidMbStr = it.filter(Char::isDigit) }, label = { Text("Max Video MB") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
          }
          Button(
            onClick = {
              scope.launch {
                val updated = config.copy(
                  isStoriesEnabled = storiesEnabled,
                  defaultExpiryHours = (expiryHoursStr.toIntOrNull() ?: 24).coerceIn(1, 168),
                  maxVideoSeconds = (maxVideoSecStr.toIntOrNull() ?: 60).coerceIn(5, 180),
                  maxImageSizeMb = (maxImgMbStr.toIntOrNull() ?: 10).coerceIn(1, 25),
                  maxVideoSizeMb = (maxVidMbStr.toIntOrNull() ?: 12).coerceIn(2, 50)
                )
                val res = repository.officialUpdateStoryConfig(updated)
                Toast.makeText(context, res.fold({ "Story & Media policy saved" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Sky, contentColor = Color.Black),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("stories_admin_save_button")
          ) { Text("Save Stories & Media Config", fontWeight = FontWeight.Bold) }
        }
      }
    }
  }
}
