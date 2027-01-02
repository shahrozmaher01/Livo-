package com.example.ui.screens.room

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.SportsEsports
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.example.R
import com.example.data.arcade.ArcadeGameId
import com.example.data.arcade.LivoArcadeGamesRepository
import com.example.data.arcade.LivoCentralGameId
import com.example.data.model.GameModuleEntity
import com.example.data.model.RoomEntity
import com.example.data.repository.LivoRepository
import com.example.ui.components.LivoMediaImage
import com.example.ui.screens.arcade.arcadeDrawableRes
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomGamesSheet(
  room: RoomEntity,
  currentUserId: String,
  repository: LivoRepository,
  onLaunchGreedyCatOverlay: (sessionId: String) -> Unit = {},
  onLaunchArcadeGameOverlay: (ArcadeGameId) -> Unit = {},
  onLaunchCentralGameOverlay: (LivoCentralGameId) -> Unit = {},
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface
  val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant

  val games by repository.gamesEngine.observeGameCatalog().collectAsState(initial = emptyList())
  val managerModules by repository.managerAssets.observeEnabledGameModules().collectAsState(initial = emptyList())
  val settings by repository.gamesEngine.observeGameSettings().collectAsState(initial = com.example.data.model.GameSystemSettingsEntity())
  val sessions by repository.gamesEngine.observeRoomSessions(room.id).collectAsState(initial = emptyList())
  val roomHistory by repository.gamesEngine.observeRoomHistory(room.id).collectAsState(initial = emptyList())
  val arcadeRepo = remember(context) { LivoArcadeGamesRepository.get(context) }
  val arcadeConfigs by arcadeRepo.configs.collectAsState()
  var activeManagerModule by remember { mutableStateOf<GameModuleEntity?>(null) }

  val categories = remember {
    listOf(
      "ALL" to "Games",
      "HISTORY" to "History",
      "RANKINGS" to "Rankings"
    )
  }
  var selectedTab by remember { mutableStateOf("ALL") }

  val activeSession = remember(sessions) {
    sessions.firstOrNull { it.status == "ACTIVE" || it.status == "WAITING" }
      ?: sessions.firstOrNull { it.status == "COMPLETED" }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = themeState.elevatedCardColor
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 620.dp)
        .padding(horizontal = 16.dp, vertical = 8.dp)
        .testTag("room_games_sheet")
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.SportsEsports, contentDescription = null, tint = LivoGold, modifier = Modifier.size(22.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Column {
            Text("Milo Games", color = primaryText, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(
              text = if (!settings.isGamesMasterEnabled) "Disabled by Official" else if (!room.areGamesEnabled) "Disabled by Room Owner" else "${LivoCentralGameId.ORDERED.size} live games • Real Wallet",
              color = if (settings.isGamesMasterEnabled && room.areGamesEnabled) SpeakingGreen else LivoRose,
              fontSize = 11.sp
            )
          }
        }
        IconButton(onClick = onDismiss, modifier = Modifier.size(44.dp)) {
          Icon(Icons.Default.Close, contentDescription = "Close Games", tint = secondaryText)
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(categories, key = { it.first }) { (key, label) ->
          FilterChip(
            selected = selectedTab == key,
            onClick = { selectedTab = key },
            label = { Text(label, fontSize = 11.sp) }
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 16.dp),
        modifier = Modifier.fillMaxWidth().weight(1f, fill = false)
      ) {
        if (activeSession != null && selectedTab !in listOf("HISTORY", "RANKINGS")) {
          item(key = "active_${activeSession.sessionId}") {
            InteractiveRoomGameBoard(
              session = activeSession,
              currentUserId = currentUserId,
              repository = repository,
              onJoinSession = { team ->
                scope.launch {
                  val res = repository.gamesEngine.joinSession(activeSession.sessionId, team)
                  if (res.isFailure) {
                    Toast.makeText(context, res.exceptionOrNull()?.message ?: "Cannot join", Toast.LENGTH_SHORT).show()
                  }
                }
              },
              onPerformAction = { action, value ->
                scope.launch {
                  val res = repository.gamesEngine.performGameAction(activeSession.sessionId, action, value)
                  if (res.isFailure) {
                    Toast.makeText(context, res.exceptionOrNull()?.message ?: "Action failed", Toast.LENGTH_SHORT).show()
                  }
                }
              },
              onLaunchGreedyCatOverlay = { sid ->
                scope.launch {
                  repository.gamesEngine.joinSession(sid)
                  onDismiss()
                  onLaunchGreedyCatOverlay(sid)
                }
              }
            )
          }
        }

        when (selectedTab) {
          "HISTORY" -> {
            if (roomHistory.isEmpty()) {
              item {
                Text("No game rounds finished in this room yet.", color = secondaryText, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
              }
            } else {
              items(roomHistory, key = { it.id }) { h ->
                Surface(shape = RoundedCornerShape(12.dp), color = themeState.cardColor, modifier = Modifier.fillMaxWidth()) {
                  Column(modifier = Modifier.padding(12.dp)) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                      Text(h.gameName, color = LivoGold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                      if (h.rewardCoinsAwarded > 0) {
                        Text("+${h.rewardCoinsAwarded} 🪙", color = SpeakingGreen, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                      }
                    }
                    Text(h.summaryText, color = primaryText, fontSize = 12.sp)
                    Text("Winner: ${h.winnerName}", color = LivoCyan, fontSize = 11.sp)
                  }
                }
              }
            }
          }
          "RANKINGS" -> {
            val topWinners = roomHistory
              .filter { it.winnerId.isNotBlank() }
              .groupBy { it.winnerName }
              .mapValues { (_, list) -> list.size to list.sumOf { it.rewardCoinsAwarded } }
              .entries.sortedByDescending { it.value.first }

            if (topWinners.isEmpty()) {
              item {
                Text("Play a game to populate the room leaderboard!", color = secondaryText, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
              }
            } else {
              items(topWinners.toList()) { entry ->
                Surface(shape = RoundedCornerShape(12.dp), color = themeState.cardColor, modifier = Modifier.fillMaxWidth()) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(12.dp)
                  ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = LivoGold, modifier = Modifier.size(18.dp))
                      Spacer(modifier = Modifier.width(8.dp))
                      Text(entry.key, color = primaryText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Text("${entry.value.first} Wins • ${entry.value.second} 🪙", color = LivoGold, fontSize = 12.sp)
                  }
                }
              }
            }
          }
          else -> {
            item(key = "central_room_games_header") {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp)
              ) {
                Text(
                  text = "Milo Games (Voice Stays Live)",
                  color = LivoGold,
                  fontWeight = FontWeight.Bold,
                  fontSize = 13.5.sp
                )
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color = SpeakingGreen.copy(alpha = 0.16f),
                  border = BorderStroke(0.8.dp, SpeakingGreen.copy(alpha = 0.6f))
                ) {
                  Text(
                    text = "${LivoCentralGameId.ORDERED.size} Games • Real Wallet",
                    color = SpeakingGreen,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                  )
                }
              }
            }
            val centralRows = LivoCentralGameId.ORDERED.chunked(3)
            items(centralRows.size, key = { "central_grid_row_$it" }) { rowIndex ->
              val rowGames = centralRows[rowIndex]
              Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                rowGames.forEach { centralGame ->
                  val cfg = centralGame.arcadeGameId?.let { arcadeConfigs[it.id] }
                  val isEnabled = cfg?.isEnabled ?: true
                  val isRoomAllowed = cfg?.isRoomAccessEnabled ?: true
                  val isMaint = cfg?.maintenanceMode ?: false
                  val canLaunch = settings.isGamesMasterEnabled && room.areGamesEnabled && isEnabled && isRoomAllowed && !isMaint
                  val iconRes = when (centralGame) {
                    LivoCentralGameId.FRUIT_JACKPOT -> R.drawable.game_logo_fruit_jackpot
                    LivoCentralGameId.BOUNTY_FOOTBALL -> R.drawable.game_logo_bounty_football
                    LivoCentralGameId.CLEOPATRA -> R.drawable.game_logo_cleopatra
                    LivoCentralGameId.MR_RICH -> R.drawable.game_logo_mr_rich
                    LivoCentralGameId.BIG_EATER -> R.drawable.game_logo_big_eater
                    LivoCentralGameId.OLYMPUS -> R.drawable.game_logo_olympus
                    LivoCentralGameId.FARRIS_WHEEL -> R.drawable.game_logo_farris_wheel
                    LivoCentralGameId.FOOTBALL -> R.drawable.game_icon_football
                    LivoCentralGameId.FRUIT_WHEEL -> R.drawable.game_icon_fruit_wheel
                    LivoCentralGameId.ROYAL_SPIN -> R.drawable.game_icon_royal_spin
                    LivoCentralGameId.TIGER_DRAGON -> R.drawable.game_icon_dragon_tiger
                    LivoCentralGameId.TEEN_PATTI -> R.drawable.game_icon_teen_patti
                    LivoCentralGameId.ANIMAL -> R.drawable.game_icon_animal_wheel
                    else -> arcadeDrawableRes(centralGame.arcadeGameId ?: ArcadeGameId.GLORY_CUP)
                  }
                  Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                      .weight(1f)
                      .clip(RoundedCornerShape(16.dp))
                      .clickable(enabled = canLaunch) {
                        onDismiss()
                        onLaunchCentralGameOverlay(centralGame)
                      }
                      .padding(horizontal = 4.dp, vertical = 6.dp)
                      .testTag("room_game_grid_${centralGame.key}")
                  ) {
                    Box(
                      modifier = Modifier
                        .size(68.dp)
                        .clip(RoundedCornerShape(16.dp))
                    ) {
                      Image(
                        painter = painterResource(iconRes),
                        contentDescription = centralGame.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                      )
                      if (!canLaunch) {
                        Box(
                          contentAlignment = Alignment.Center,
                          modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xAA000000))
                        ) {
                          Text(
                            text = if (isMaint) "MAINT" else "OFF",
                            color = LivoRose,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold
                          )
                        }
                      }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                      text = centralGame.displayName,
                      color = if (canLaunch) primaryText else secondaryText,
                      fontWeight = FontWeight.Bold,
                      fontSize = 11.5.sp,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      textAlign = TextAlign.Center
                    )
                  }
                }
                repeat(3 - rowGames.size) {
                  Spacer(modifier = Modifier.weight(1f))
                }
              }
            }
          }
        }
      }
    }
  }

  activeManagerModule?.let { mod ->
    ManagerGameModulePlayDialog(
      module = mod,
      onDismiss = { activeManagerModule = null }
    )
  }
}
