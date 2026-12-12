package com.example.ui.screens.games

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.components.LivoMediaImage
import com.example.ui.theme.*

@Composable
fun GreedyCatLobbyScreen(
  repository: LivoRepository,
  initialShowPlay: Boolean = false,
  onStartPlay: () -> Unit,
  onBackClick: () -> Unit
) {
  val currentUser by repository.currentUser.collectAsState()
  val userId = currentUser?.id.orEmpty()

  val catalogConfig by repository.greedyCat.observeCatalogConfig().collectAsState(initial = null)
  val gameSettings by repository.gamesEngine.observeGameSettings().collectAsState(initial = GameSystemSettingsEntity())
  val personalStats by repository.greedyCat.observePlayerStats(userId).collectAsState(initial = null)
  val onlinePlayers by repository.greedyCat.observeOnlinePlayersCount().collectAsState(initial = 1)
  val achievements by repository.greedyCat.observeAchievements().collectAsState(initial = emptyList())
  val userProgress by repository.greedyCat.observeUserAchievements(userId).collectAsState(initial = emptyList())

  var selectedPeriod by remember { mutableStateOf(GreedyCatRankingPeriod.DAILY) }
  val leaderboard by remember(selectedPeriod) {
    repository.greedyCat.observeLeaderboard(selectedPeriod)
  }.collectAsState(initial = emptyList())

  var recoverableRun by remember(userId) { mutableStateOf<GreedyCatActiveRunEntity?>(null) }
  LaunchedEffect(userId) {
    if (userId.isNotBlank()) {
      recoverableRun = repository.greedyCat.getRecoverableRun(userId)
    }
  }

  var isPlayingDirectly by remember(initialShowPlay) { mutableStateOf(initialShowPlay) }

  if (isPlayingDirectly) {
    GreedyCatPlayableView(
      repository = repository,
      room = null,
      roomSessionId = null,
      onClose = { isPlayingDirectly = false },
      onOpenRankings = { isPlayingDirectly = false }
    )
    return
  }

  val isGameAvailable = gameSettings.isGamesMasterEnabled &&
    (catalogConfig?.isEnabledByOfficial != false) &&
    (catalogConfig?.isAvailableInLobby != false)

  val progressMap = remember(userProgress) { userProgress.associateBy { it.achievementId } }
  val gameTitle = catalogConfig?.name?.ifBlank { "Greedy Cat" } ?: "Greedy Cat"
  val gameDesc = catalogConfig?.description?.ifBlank {
    "Tap matching cartoon fruits & treats around the spinning wheel before the timer runs out. 100% skill-based casual play with free rewards!"
  } ?: "Tap matching cartoon fruits & treats around the spinning wheel before the timer runs out."

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(listOf(Color(0xFF1A0F36), Color(0xFF0E0B22), Color(0xFF090C18)))
      )
      .systemBarsPadding()
      .testTag("greedy_cat_lobby_screen")
  ) {
    LazyColumn(
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 600.dp)
        .align(Alignment.TopCenter)
    ) {
      // Top Navigation Bar
      item {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
              onClick = onBackClick,
              modifier = Modifier.size(48.dp).testTag("greedy_cat_lobby_back")
            ) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Spacer(modifier = Modifier.width(4.dp))
            Column {
              Text(gameTitle, color = Color(0xFFFDE047), fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
              Text("Livo Arcade • Casual Mini-Game", color = Color(0xFFC4B5FD), fontSize = 11.5.sp)
            }
          }
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF064E3B),
            border = BorderStroke(1.dp, SpeakingGreen.copy(alpha = 0.6f))
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
              Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(SpeakingGreen))
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "$onlinePlayers Online",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                modifier = Modifier.testTag("greedy_cat_online_players")
              )
            }
          }
        }
      }

      // Hero Banner / Icon + Interactive Cartoon Game Preview + Play CTA
      item {
        Card(
          shape = RoundedCornerShape(22.dp),
          colors = CardDefaults.cardColors(containerColor = Color(0xFF231646)),
          border = BorderStroke(1.5.dp, Color(0xFFF59E0B).copy(alpha = 0.7f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            if (!catalogConfig?.bannerUrl.isNullOrBlank()) {
              LivoMediaImage(
                model = catalogConfig?.bannerUrl.orEmpty(),
                contentDescription = "$gameTitle Banner",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                  .fillMaxWidth()
                  .height(120.dp)
                  .clip(RoundedCornerShape(14.dp))
              )
            }

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
              // Game Icon (Admin-uploaded or animated cartoon preview)
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .size(64.dp)
                  .clip(RoundedCornerShape(16.dp))
                  .background(Brush.linearGradient(listOf(Color(0xFF7C3AED), Color(0xFFF59E0B))))
                  .border(1.5.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
              ) {
                val customIcon = catalogConfig?.iconUrl.orEmpty()
                if (customIcon.isNotBlank()) {
                  LivoMediaImage(
                    model = customIcon,
                    contentDescription = "$gameTitle Icon",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                  )
                } else {
                  AnimatedGreedyCatCharacter(mood = GreedyCatMood.EXCITED, modifier = Modifier.size(56.dp))
                }
              }

              Column(modifier = Modifier.weight(1f)) {
                Text(gameTitle, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                Text(
                  text = gameDesc,
                  color = Color(0xFFE2E8F0),
                  fontSize = 12.sp,
                  lineHeight = 16.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = catalogConfig?.freeRewardLabel?.ifBlank { "Free Play • Skill Points • Achievement Badges" }
                    ?: "Free Play • Skill Points • Achievement Badges",
                  color = LivoGoldLight,
                  fontSize = 10.5.sp,
                  fontWeight = FontWeight.Bold
                )
              }
            }

            // Live Animated Preview Platter Strip
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = Color(0xFF150E2E),
              border = BorderStroke(1.dp, Color(0xFF6366F1).copy(alpha = 0.5f)),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(10.dp)
              ) {
                Text("Game Preview", color = LivoCyanLight, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceEvenly,
                  modifier = Modifier.fillMaxWidth()
                ) {
                  CartoonFoodIllustration(GreedyCatFood.STRAWBERRY, Modifier.size(34.dp))
                  CartoonFoodIllustration(GreedyCatFood.SUSHI_FISH, Modifier.size(34.dp))
                  AnimatedGreedyCatCharacter(mood = GreedyCatMood.CELEBRATING, modifier = Modifier.size(58.dp))
                  CartoonFoodIllustration(GreedyCatFood.PIZZA, Modifier.size(34.dp))
                  CartoonFoodIllustration(GreedyCatFood.GOLDEN_SALAD, Modifier.size(34.dp))
                }
              }
            }

            Button(
              onClick = {
                if (isGameAvailable) {
                  onStartPlay()
                  isPlayingDirectly = true
                }
              },
              enabled = isGameAvailable,
              colors = ButtonDefaults.buttonColors(
                containerColor = if (isGameAvailable) Color(0xFFFACC15) else Color(0xFF475569),
                contentColor = Color(0xFF451A03)
              ),
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("greedy_cat_lobby_play_button")
            ) {
              Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = when {
                  !isGameAvailable -> "Currently Disabled by Official"
                  recoverableRun != null -> "Resume / Play Now"
                  else -> "Play Greedy Cat"
                },
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp
              )
            }
          }
        }
      }

      // Personal Game Statistics
      item {
        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = Color(0xFF16132E)),
          border = BorderStroke(1.dp, LivoViolet.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth().testTag("greedy_cat_personal_stats")
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.SportsEsports, contentDescription = null, tint = LivoCyanLight, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Personal Game Statistics", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
            }
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              StatTile("Games", "${personalStats?.gamesPlayed ?: 0}", Color(0xFF38BDF8), Modifier.weight(1f))
              StatTile("Best Score", "${personalStats?.bestScore ?: 0}", Color(0xFFFACC15), Modifier.weight(1f))
              StatTile("Total Pts", "${personalStats?.totalPoints ?: 0}", SpeakingGreen, Modifier.weight(1f))
              StatTile("Rewards", "${personalStats?.freeRewardsClaimedCount ?: 0}", Color(0xFFF472B6), Modifier.weight(1f))
            }
          }
        }
      }

      // Leaderboards Section (Daily, Weekly, Monthly, All-Time)
      item {
        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = Color(0xFF16132E)),
          border = BorderStroke(1.dp, LivoGold.copy(alpha = 0.4f)),
          modifier = Modifier.fillMaxWidth().testTag("greedy_cat_leaderboard_card")
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = LivoGold, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Rankings & Leaderboards", color = LivoGoldLight, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
            }
            Row(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              GreedyCatRankingPeriod.entries.forEach { period ->
                val selected = selectedPeriod == period
                FilterChip(
                  selected = selected,
                  onClick = { selectedPeriod = period },
                  label = { Text(period.label, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1) },
                  modifier = Modifier.weight(1f).testTag("greedy_cat_rank_tab_${period.key}")
                )
              }
            }

            if (leaderboard.isEmpty()) {
              Text(
                text = "No ${selectedPeriod.label.lowercase()} scores recorded yet. Play a round to claim #1!",
                color = Color(0xFF94A3B8),
                fontSize = 12.sp,
                modifier = Modifier.padding(vertical = 8.dp)
              )
            } else {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                leaderboard.take(20).forEach { entry ->
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(12.dp))
                      .background(Color(0xFF211B42))
                      .padding(horizontal = 10.dp, vertical = 8.dp)
                  ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                      Text(
                        text = "#${entry.rank}",
                        color = when (entry.rank) {
                          1 -> LivoGold
                          2 -> Color(0xFFE2E8F0)
                          3 -> Color(0xFFFB923C)
                          else -> Color(0xFF94A3B8)
                        },
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        modifier = Modifier.width(30.dp)
                      )
                      if (entry.avatar.isNotBlank()) {
                        LivoMediaImage(
                          model = entry.avatar,
                          contentDescription = entry.name,
                          contentScale = ContentScale.Crop,
                          modifier = Modifier.size(34.dp).clip(CircleShape)
                        )
                      } else {
                        Box(
                          contentAlignment = Alignment.Center,
                          modifier = Modifier.size(34.dp).clip(CircleShape).background(LivoViolet)
                        ) {
                          Text(entry.name.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                      }
                      Spacer(modifier = Modifier.width(8.dp))
                      Column {
                        Text(entry.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("ID: ${entry.livoId} • Best ${entry.bestMatchScore}", color = Color(0xFF94A3B8), fontSize = 10.sp)
                      }
                    }
                    Text("${entry.score} pts", color = LivoGoldLight, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                  }
                }
              }
            }
          }
        }
      }

      // Achievements & Free Rewards
      if (achievements.isNotEmpty()) {
        item {
          Text("Achievements & Free Rewards", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
        items(achievements.filter { it.isEnabled }, key = { it.achievementId }) { ach ->
          val prog = progressMap[ach.achievementId]
          val cur = prog?.progressValue ?: 0
          val ratio = (cur.toFloat() / ach.targetValue.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF16132E),
            border = BorderStroke(1.dp, if (prog?.isUnlocked == true) SpeakingGreen else Color(0xFF312E81)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("${ach.iconEmoji} ${ach.title}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                Text(
                  text = if (prog?.isUnlocked == true) "Unlocked ✓" else "$cur / ${ach.targetValue}",
                  color = if (prog?.isUnlocked == true) SpeakingGreen else LivoGoldLight,
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Bold
                )
              }
              Text(ach.description, color = Color(0xFFCBD5E1), fontSize = 11.5.sp)
              Text("Reward: ${ach.freeRewardLabel} (+${ach.freeRewardPoints} pts)", color = LivoCyanLight, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
              LinearProgressIndicator(
                progress = { ratio },
                color = if (prog?.isUnlocked == true) SpeakingGreen else LivoVioletLight,
                trackColor = Color(0xFF312E81),
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StatTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = Color(0xFF211B42),
    modifier = modifier
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
    ) {
      Text(value, color = color, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1)
      Text(label, color = Color(0xFFCBD5E1), fontSize = 10.sp, maxLines = 1)
    }
  }
}
