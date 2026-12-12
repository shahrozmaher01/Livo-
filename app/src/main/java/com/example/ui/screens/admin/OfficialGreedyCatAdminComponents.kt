package com.example.ui.screens.admin

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.media.LivoImagePreset
import com.example.data.media.LivoImageProcessor
import com.example.data.model.*
import com.example.data.repository.GreedyCatEngine
import com.example.data.repository.LivoRepository
import com.example.ui.components.LivoMediaImage
import com.example.ui.screens.enterprise.EnterpriseColors
import com.example.ui.screens.enterprise.enterpriseTextFieldColors
import com.example.ui.screens.enterprise.formatCompactNumber
import com.example.ui.screens.enterprise.formatEnterpriseDate
import kotlinx.coroutines.launch

@Composable
fun OfficialGreedyCatStatsTab(
  repository: LivoRepository,
  allStats: List<GreedyCatPlayerStatsEntity>,
  recentScores: List<GreedyCatScoreRecordEntity>
) {
  val todayKey = remember { repository.greedyCat.currentDayKey() }
  val monthKey = remember { repository.greedyCat.currentMonthKey() }
  val dailyRecords = remember(recentScores, todayKey) { recentScores.filter { it.periodDayKey == todayKey } }
  val monthlyRecords = remember(recentScores, monthKey) { recentScores.filter { it.periodMonthKey == monthKey } }

  val totalMatches = remember(allStats) { allStats.sumOf { it.gamesPlayed } }
  val totalPoints = remember(allStats) { allStats.sumOf { it.totalPoints } }
  val dailyPoints = remember(dailyRecords) { dailyRecords.sumOf { it.pointsEarned.toLong() } }
  val monthlyPoints = remember(monthlyRecords) { monthlyRecords.sumOf { it.pointsEarned.toLong() } }

  LazyColumn(
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(1.dp, EnterpriseColors.GoldBorder),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Greedy Cat Live Metrics", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            AdminMetricChip("Players", allStats.size.toString(), EnterpriseColors.Sky, Modifier.weight(1f))
            AdminMetricChip("All Matches", totalMatches.toString(), EnterpriseColors.Emerald, Modifier.weight(1f))
            AdminMetricChip("All Points", formatCompactNumber(totalPoints), EnterpriseColors.GoldBright, Modifier.weight(1f))
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            AdminMetricChip("Today Plays", "${dailyRecords.size} (${formatCompactNumber(dailyPoints)} pts)", EnterpriseColors.Sky, Modifier.weight(1f))
            AdminMetricChip("Month Plays", "${monthlyRecords.size} (${formatCompactNumber(monthlyPoints)} pts)", EnterpriseColors.Emerald, Modifier.weight(1f))
          }
        }
      }
    }

    item {
      Text("Player Performance Leaderboard (${allStats.size})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }

    if (allStats.isEmpty()) {
      item {
        Text("No Greedy Cat matches recorded yet.", color = EnterpriseColors.TextMuted, fontSize = 12.sp)
      }
    } else {
      items(allStats.sortedByDescending { it.totalPoints }, key = { it.userId }) { stat ->
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = EnterpriseColors.SurfaceCard,
          border = BorderStroke(0.6.dp, EnterpriseColors.GoldBorder.copy(alpha = 0.4f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(12.dp)
          ) {
            if (stat.userAvatar.isNotBlank()) {
              LivoMediaImage(
                model = stat.userAvatar,
                contentDescription = stat.userName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(38.dp).clip(CircleShape)
              )
            } else {
              Surface(shape = CircleShape, color = EnterpriseColors.GoldPrimary.copy(alpha = 0.2f), modifier = Modifier.size(38.dp)) {
                Box(contentAlignment = Alignment.Center) { Text("🐱", fontSize = 18.sp) }
              }
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                "${stat.userName.ifBlank { "Player" }} (ID ${stat.userLivoId})",
                color = EnterpriseColors.TextMain,
                fontWeight = FontWeight.Bold,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              Text(
                "${stat.gamesPlayed} plays • Best ${stat.bestScore} • Max Combo ${stat.maxComboAchieved}x",
                color = EnterpriseColors.TextMuted,
                fontSize = 10.5.sp
              )
              if (stat.lastPlayedAt > 0L) {
                Text("Last played ${formatEnterpriseDate(stat.lastPlayedAt)}", color = EnterpriseColors.TextMuted, fontSize = 9.5.sp)
              }
            }
            Text("${formatCompactNumber(stat.totalPoints)} pts", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
          }
        }
      }
    }
  }
}

@Composable
private fun AdminMetricChip(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = accent.copy(alpha = 0.12f),
    border = BorderStroke(0.8.dp, accent.copy(alpha = 0.38f)),
    modifier = modifier
  ) {
    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
      Text(label, color = EnterpriseColors.TextMuted, fontSize = 10.sp)
      Text(value, color = accent, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}

@Composable
fun OfficialGreedyCatAchievementsTab(
  repository: LivoRepository,
  achievements: List<GreedyCatAchievementEntity>
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var editingAchievement by remember { mutableStateOf<GreedyCatAchievementEntity?>(null) }
  var creatingAchievement by remember { mutableStateOf(false) }

  LazyColumn(
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    item {
      Button(
        onClick = { creatingAchievement = true },
        colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_add_achievement_button")
      ) {
        Icon(Icons.Default.Add, contentDescription = "Add Achievement")
        Spacer(modifier = Modifier.width(6.dp))
        Text("Add Achievement & Free Reward", fontWeight = FontWeight.Bold)
      }
    }

    items(achievements, key = { it.achievementId }) { ach ->
      Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(0.8.dp, if (ach.isEnabled) EnterpriseColors.Emerald.copy(alpha = 0.45f) else EnterpriseColors.Crimson.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              Text(ach.iconEmoji, fontSize = 24.sp)
              Spacer(modifier = Modifier.width(10.dp))
              Column {
                Text(ach.title, color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                Text(ach.description, color = EnterpriseColors.TextMuted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                  "Goal: ${ach.targetType} ≥ ${ach.targetValue} • Free Reward: ${ach.freeRewardLabel} (+${ach.freeRewardPoints} pts)",
                  color = EnterpriseColors.GoldBright,
                  fontSize = 10.5.sp
                )
              }
            }
            Switch(
              checked = ach.isEnabled,
              onCheckedChange = { enabled ->
                scope.launch {
                  val res = repository.greedyCat.officialUpsertAchievement(ach.copy(isEnabled = enabled))
                  Toast.makeText(context, res.fold({ "Updated ${it.title}" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                }
              }
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
              onClick = { editingAchievement = ach },
              modifier = Modifier.weight(1f).height(48.dp)
            ) {
              Icon(Icons.Default.Edit, contentDescription = "Edit Achievement", modifier = Modifier.size(16.dp), tint = EnterpriseColors.Sky)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Edit", color = EnterpriseColors.Sky, fontSize = 12.sp)
            }
            OutlinedButton(
              onClick = {
                scope.launch {
                  val res = repository.greedyCat.officialDeleteAchievement(ach.achievementId)
                  Toast.makeText(context, res.fold({ "Achievement removed" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                }
              },
              border = BorderStroke(1.dp, EnterpriseColors.Crimson.copy(alpha = 0.6f)),
              modifier = Modifier.height(48.dp)
            ) {
              Icon(Icons.Default.Delete, contentDescription = "Delete Achievement", modifier = Modifier.size(16.dp), tint = EnterpriseColors.Crimson)
            }
          }
        }
      }
    }
  }

  if (creatingAchievement || editingAchievement != null) {
    val existing = editingAchievement
    var title by remember(existing) { mutableStateOf(existing?.title ?: "") }
    var description by remember(existing) { mutableStateOf(existing?.description ?: "") }
    var emoji by remember(existing) { mutableStateOf(existing?.iconEmoji ?: "🏆") }
    var targetType by remember(existing) { mutableStateOf(existing?.targetType ?: GreedyCatAchievementTarget.GAMES_PLAYED.name) }
    var targetValueStr by remember(existing) { mutableStateOf((existing?.targetValue ?: 5).toString()) }
    var rewardLabel by remember(existing) { mutableStateOf(existing?.freeRewardLabel ?: "Cat Champion Badge") }
    var rewardPtsStr by remember(existing) { mutableStateOf((existing?.freeRewardPoints ?: 100).toString()) }

    AlertDialog(
      onDismissRequest = { creatingAchievement = false; editingAchievement = null },
      containerColor = EnterpriseColors.SurfaceCard,
      title = {
        Text(
          if (existing == null) "New Greedy Cat Achievement" else "Edit ${existing.title}",
          color = EnterpriseColors.GoldBright,
          fontWeight = FontWeight.Bold
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
          OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, colors = enterpriseTextFieldColors())
          OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, colors = enterpriseTextFieldColors())
          OutlinedTextField(value = emoji, onValueChange = { emoji = it.take(4) }, label = { Text("Badge Emoji") }, colors = enterpriseTextFieldColors())
          Text("Target Metric", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            GreedyCatAchievementTarget.entries.forEach { t ->
              FilterChip(
                selected = targetType == t.name,
                onClick = { targetType = t.name },
                label = { Text(t.label, fontSize = 10.sp) }
              )
            }
          }
          OutlinedTextField(value = targetValueStr, onValueChange = { targetValueStr = it.filter(Char::isDigit) }, label = { Text("Target Value") }, colors = enterpriseTextFieldColors())
          OutlinedTextField(value = rewardLabel, onValueChange = { rewardLabel = it }, label = { Text("Free Non-Monetary Reward Label") }, colors = enterpriseTextFieldColors())
          OutlinedTextField(value = rewardPtsStr, onValueChange = { rewardPtsStr = it.filter(Char::isDigit) }, label = { Text("Bonus Ranking Points") }, colors = enterpriseTextFieldColors())
        }
      },
      confirmButton = {
        Button(
          onClick = {
            scope.launch {
              val entity = (existing ?: GreedyCatAchievementEntity(
                achievementId = "",
                title = title,
                description = description
              )).copy(
                title = title.trim().ifBlank { "Greedy Cat Milestone" },
                description = description.trim().ifBlank { "Keep playing Greedy Cat!" },
                iconEmoji = emoji.trim().ifBlank { "🏆" },
                targetType = targetType,
                targetValue = (targetValueStr.toIntOrNull() ?: 1).coerceAtLeast(1),
                freeRewardLabel = rewardLabel.trim().ifBlank { "Cat Star Badge" },
                freeRewardPoints = (rewardPtsStr.toIntOrNull() ?: 50).coerceIn(0, 2000),
                isEnabled = existing?.isEnabled ?: true
              )
              val res = repository.greedyCat.officialUpsertAchievement(entity)
              Toast.makeText(context, res.fold({ "Saved ${it.title}" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              creatingAchievement = false
              editingAchievement = null
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black)
        ) { Text("Save") }
      },
      dismissButton = {
        TextButton(onClick = { creatingAchievement = false; editingAchievement = null }) {
          Text("Cancel", color = EnterpriseColors.TextMuted)
        }
      }
    )
  }
}

@Composable
fun OfficialGameCatalogEditorDialog(
  existing: RoomGameCatalogEntity?,
  repository: LivoRepository,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val isCreate = existing == null
  val isGreedyCat = existing?.gameId == GreedyCatEngine.GAME_ID

  var name by remember(existing) { mutableStateOf(existing?.name ?: "") }
  var description by remember(existing) { mutableStateOf(existing?.description ?: "") }
  var category by remember(existing) { mutableStateOf(existing?.category ?: "POPULAR") }
  var iconEmoji by remember(existing) { mutableStateOf(existing?.iconEmoji ?: "🎮") }
  var iconUrl by remember(existing) { mutableStateOf(existing?.iconUrl ?: "") }
  var bannerUrl by remember(existing) { mutableStateOf(existing?.bannerUrl ?: "") }
  var availableInLobby by remember(existing) { mutableStateOf(existing?.isAvailableInLobby ?: true) }
  var availableInRoom by remember(existing) { mutableStateOf(existing?.isAvailableInVoiceRoom ?: true) }
  var freeRewardLabel by remember(existing) { mutableStateOf(existing?.freeRewardLabel ?: "XP + Achievement Badge") }
  var isFreePlay by remember(existing) { mutableStateOf(if (isCreate || isGreedyCat) true else existing?.isFreePlay ?: true) }
  var entryCostStr by remember(existing) { mutableStateOf(if (isCreate || isGreedyCat) "0" else (existing?.entryCostCoins ?: 0L).toString()) }
  var rewardEnabled by remember(existing) { mutableStateOf(existing?.rewardEnabled ?: true) }
  var rewardCoinsStr by remember(existing) { mutableStateOf(if (isCreate || isGreedyCat) "0" else (existing?.rewardCoinsPerWin ?: 0L).toString()) }
  var rewardXpStr by remember(existing) { mutableStateOf((existing?.rewardXpPerPlay ?: 35L).toString()) }
  var dailyLimitStr by remember(existing) { mutableStateOf((existing?.dailyPlayLimit ?: 50).toString()) }

  val iconPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) {
      scope.launch {
        LivoImageProcessor.processUriToBase64(context, uri, LivoImagePreset.PROFILE_PHOTO).fold(
          onSuccess = { encoded -> iconUrl = encoded.dataUri },
          onFailure = { Toast.makeText(context, it.message ?: "Failed to load icon", Toast.LENGTH_SHORT).show() }
        )
      }
    }
  }
  val bannerPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) {
      scope.launch {
        LivoImageProcessor.processUriToBase64(context, uri, LivoImagePreset.ROOM_COVER).fold(
          onSuccess = { encoded -> bannerUrl = encoded.dataUri },
          onFailure = { Toast.makeText(context, it.message ?: "Failed to load banner", Toast.LENGTH_SHORT).show() }
        )
      }
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = EnterpriseColors.SurfaceCard,
    title = {
      Text(
        if (isCreate) "Add New Mini Game" else "Configure ${existing?.iconEmoji} ${existing?.name}",
        color = EnterpriseColors.GoldBright,
        fontWeight = FontWeight.Bold
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Game Name") }, colors = enterpriseTextFieldColors())
        OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, colors = enterpriseTextFieldColors())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = iconEmoji, onValueChange = { iconEmoji = it.take(4) }, label = { Text("Emoji") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(0.4f))
          OutlinedTextField(value = category, onValueChange = { category = it.uppercase() }, label = { Text("Category") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(0.6f))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          OutlinedButton(
            onClick = { iconPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            modifier = Modifier.weight(1f).height(48.dp)
          ) {
            Icon(Icons.Default.Image, contentDescription = "Upload Game Icon", modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (iconUrl.isBlank()) "Pick Icon" else "Change Icon", fontSize = 11.5.sp)
          }
          OutlinedButton(
            onClick = { bannerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            modifier = Modifier.weight(1f).height(48.dp)
          ) {
            Icon(Icons.Default.Image, contentDescription = "Upload Game Banner", modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (bannerUrl.isBlank()) "Pick Banner" else "Change Banner", fontSize = 11.5.sp)
          }
        }
        if (iconUrl.isNotBlank() || bannerUrl.isNotBlank()) {
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (iconUrl.isNotBlank()) {
              LivoMediaImage(model = iconUrl, contentDescription = "Icon preview", contentScale = ContentScale.Crop, modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)))
            }
            if (bannerUrl.isNotBlank()) {
              LivoMediaImage(model = bannerUrl, contentDescription = "Banner preview", contentScale = ContentScale.Crop, modifier = Modifier.width(96.dp).height(44.dp).clip(RoundedCornerShape(10.dp)))
            }
          }
        }

        AdminSwitchRow("Show in Home / Game Lobby", availableInLobby) { availableInLobby = it }
        AdminSwitchRow("Available in Voice Rooms", availableInRoom) { availableInRoom = it }
        AdminSwitchRow("Rewards Enabled", rewardEnabled) { rewardEnabled = it }
        OutlinedTextField(value = freeRewardLabel, onValueChange = { freeRewardLabel = it }, label = { Text("Free Reward Label") }, colors = enterpriseTextFieldColors())

        if (!isGreedyCat && !isCreate) {
          AdminSwitchRow("Free Play (0 Coins Entry)", isFreePlay) { isFreePlay = it }
          if (!isFreePlay) {
            OutlinedTextField(value = entryCostStr, onValueChange = { entryCostStr = it.filter(Char::isDigit) }, label = { Text("Entry Cost Coins") }, colors = enterpriseTextFieldColors())
          }
          OutlinedTextField(value = rewardCoinsStr, onValueChange = { rewardCoinsStr = it.filter(Char::isDigit) }, label = { Text("Win Reward Coins") }, colors = enterpriseTextFieldColors())
        } else {
          Text("Casual non-gambling mode enforced (0 entry fee, 0 coin staking).", color = EnterpriseColors.Emerald, fontSize = 11.sp)
        }

        OutlinedTextField(value = rewardXpStr, onValueChange = { rewardXpStr = it.filter(Char::isDigit) }, label = { Text("Play Reward XP") }, colors = enterpriseTextFieldColors())
        OutlinedTextField(value = dailyLimitStr, onValueChange = { dailyLimitStr = it.filter(Char::isDigit) }, label = { Text("Daily Play Limit") }, colors = enterpriseTextFieldColors())

        if (!isCreate && existing != null && !isGreedyCat) {
          TextButton(
            onClick = {
              scope.launch {
                val res = repository.gamesEngine.officialDeleteGame(existing.gameId)
                Toast.makeText(context, res.fold({ "Deleted ${existing.name}" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                onDismiss()
              }
            },
            modifier = Modifier.fillMaxWidth().height(48.dp)
          ) {
            Icon(Icons.Default.Delete, contentDescription = "Delete Game", tint = EnterpriseColors.Crimson)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Delete Game From Catalog", color = EnterpriseColors.Crimson, fontWeight = FontWeight.Bold)
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          scope.launch {
            val base = existing ?: RoomGameCatalogEntity(
              gameId = name.trim().lowercase().replace(Regex("[^a-z0-9_]+"), "_").ifBlank { "custom_game" },
              name = name,
              description = description,
              category = category,
              iconEmoji = iconEmoji
            )
            val updated = base.copy(
              name = name.trim().ifBlank { base.name },
              description = description.trim().ifBlank { base.description },
              category = category.trim().ifBlank { "POPULAR" },
              iconEmoji = iconEmoji.trim().ifBlank { "🎮" },
              iconUrl = iconUrl,
              bannerUrl = bannerUrl,
              isAvailableInLobby = availableInLobby,
              isAvailableInVoiceRoom = availableInRoom,
              freeRewardLabel = freeRewardLabel.trim(),
              isFreePlay = if (isGreedyCat || isCreate) true else isFreePlay,
              entryCostCoins = if (isGreedyCat || isCreate || isFreePlay) 0L else (entryCostStr.toLongOrNull() ?: 0L).coerceAtLeast(0L),
              rewardEnabled = rewardEnabled,
              rewardCoinsPerWin = if (isGreedyCat || isCreate) 0L else (rewardCoinsStr.toLongOrNull() ?: 0L).coerceAtLeast(0L),
              rewardXpPerPlay = (rewardXpStr.toLongOrNull() ?: 35L).coerceAtLeast(0L),
              dailyPlayLimit = (dailyLimitStr.toIntOrNull() ?: 50).coerceAtLeast(1)
            )
            val res = if (isCreate) repository.gamesEngine.officialCreateGame(updated) else repository.gamesEngine.officialUpdateGameConfig(updated)
            Toast.makeText(context, res.fold({ "Saved ${it.name}" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
            onDismiss()
          }
        },
        colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
        modifier = Modifier.testTag("admin_save_game_dialog_button")
      ) { Text("Save") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = EnterpriseColors.TextMuted) } }
  )
}
