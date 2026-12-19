package com.example.ui.screens.games

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.GreedyCatEngine
import com.example.data.repository.LivoRepository
import com.example.ui.components.LivoMediaImage
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Playable Greedy Cat game view shared seamlessly between standalone play and live Voice Room overlay.
 * Never modifies voice connection or microphone state unless the user explicitly taps the mic button.
 */
@Composable
fun GreedyCatPlayableView(
  repository: LivoRepository,
  room: RoomEntity? = null,
  roomSessionId: String? = null,
  onClose: () -> Unit,
  onOpenRankings: (() -> Unit)? = null
) {
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val catalog by repository.greedyCat.observeCatalogConfig().collectAsState(initial = null)
  val achievements by repository.greedyCat.observeAchievements().collectAsState(initial = emptyList())
  val userAchievements by repository.greedyCat.observeUserAchievements(currentUser?.id.orEmpty()).collectAsState(initial = emptyList())
  val isVoiceMicMuted by repository.voiceEngine.isMuted.collectAsState()
  val voiceState by repository.voiceEngine.connectionState.collectAsState()

  val soundManager = remember { GreedyCatSoundManager() }
  val isSfxEnabled by soundManager.isSfxEnabled.collectAsState()
  val isMusicEnabled by soundManager.isMusicEnabled.collectAsState()
  DisposableEffect(Unit) {
    onDispose { soundManager.release() }
  }

  val wheelFoods = remember { GreedyCatFood.entries.toList() }
  val roomKey = room?.id.orEmpty()
  val userId = currentUser?.id.orEmpty()

  var runId by remember { mutableStateOf("gc_run_${UUID.randomUUID().toString().replace("-", "").take(12)}") }
  var idempotencyKey by remember { mutableStateOf("gc_rec_${UUID.randomUUID().toString().replace("-", "").take(14)}") }
  var currentRound by remember { mutableIntStateOf(1) }
  var totalScore by remember { mutableIntStateOf(0) }
  var comboStreak by remember { mutableIntStateOf(0) }
  var maxCombo by remember { mutableIntStateOf(0) }
  var hitsCount by remember { mutableIntStateOf(0) }
  var attemptsCount by remember { mutableIntStateOf(0) }
  var targetFoods by remember { mutableStateOf(repository.greedyCat.generateTargetFoodsForRound(1, wheelFoods)) }
  var selectedFoods by remember { mutableStateOf<List<GreedyCatFood>>(emptyList()) }
  var secondsLeft by remember { mutableIntStateOf(repository.greedyCat.getRoundDurationSeconds(1)) }
  var totalRoundSeconds by remember { mutableIntStateOf(repository.greedyCat.getRoundDurationSeconds(1)) }
  var bonusMultiplier by remember { mutableIntStateOf(1) }
  var catMood by remember { mutableStateOf(GreedyCatMood.THINKING) }
  var roundFeedback by remember { mutableStateOf<GreedyCatRoundEvaluation?>(null) }
  var roundHistory by remember { mutableStateOf<List<GreedyCatRoundEvaluation>>(emptyList()) }
  var isSubmittingResult by remember { mutableStateOf(false) }
  var matchSummary by remember { mutableStateOf<GreedyCatMatchSummary?>(null) }
  var restoredRunChecked by remember(userId, roomKey) { mutableStateOf(false) }
  var playAgainCount by remember { mutableIntStateOf(0) }

  LaunchedEffect(roomKey, runId, playAgainCount) {
    if (roomKey.isNotBlank() && userId.isNotBlank()) {
      val notifKey = if (playAgainCount > 0) runId else (roomSessionId ?: runId)
      repository.greedyCat.notifyGreedyCatStarted(roomKey, notifKey)
    }
  }

  // Restore interrupted run cleanly if available
  LaunchedEffect(userId, roomKey) {
    if (userId.isNotBlank() && !restoredRunChecked) {
      restoredRunChecked = true
      val saved = repository.greedyCat.getRecoverableRun(userId, roomKey)
      if (saved != null && saved.status == "ACTIVE") {
        runId = saved.runId
        currentRound = saved.currentRound.coerceIn(1, GreedyCatEngine.TOTAL_ROUNDS)
        totalScore = saved.totalScore
        comboStreak = saved.comboStreak
        maxCombo = saved.maxCombo
        hitsCount = saved.hitsCount
        attemptsCount = saved.attemptsCount
        val parsedTargets = saved.targetFoodsCsv.split(",")
          .mapNotNull { id -> GreedyCatFood.entries.firstOrNull { it.id == id.trim() } }
        targetFoods = if (parsedTargets.isNotEmpty()) parsedTargets else repository.greedyCat.generateTargetFoodsForRound(currentRound, wheelFoods)
        selectedFoods = saved.selectedFoodsCsv.split(",")
          .mapNotNull { id -> GreedyCatFood.entries.firstOrNull { it.id == id.trim() } }
        val dur = repository.greedyCat.getRoundDurationSeconds(currentRound)
        totalRoundSeconds = dur
        secondsLeft = saved.roundSecondsRemaining.coerceIn(3, dur)
      }
    }
  }

  fun resetForNewMatch() {
    runId = "gc_run_${UUID.randomUUID().toString().replace("-", "").take(12)}"
    idempotencyKey = "gc_rec_${UUID.randomUUID().toString().replace("-", "").take(14)}"
    currentRound = 1
    totalScore = 0
    comboStreak = 0
    maxCombo = 0
    hitsCount = 0
    attemptsCount = 0
    val dur = repository.greedyCat.getRoundDurationSeconds(1)
    totalRoundSeconds = dur
    secondsLeft = dur
    bonusMultiplier = 1
    targetFoods = repository.greedyCat.generateTargetFoodsForRound(1, wheelFoods)
    selectedFoods = emptyList()
    catMood = GreedyCatMood.THINKING
    roundFeedback = null
    roundHistory = emptyList()
    isSubmittingResult = false
    matchSummary = null
    playAgainCount += 1
  }

  fun persistRecoverySnapshot() {
    if (userId.isBlank() || matchSummary != null) return
    scope.launch {
      repository.greedyCat.saveActiveRun(
        GreedyCatActiveRunEntity(
          runId = runId,
          userId = userId,
          roomId = roomKey,
          currentRound = currentRound,
          totalRounds = GreedyCatEngine.TOTAL_ROUNDS,
          totalScore = totalScore,
          comboStreak = comboStreak,
          maxCombo = maxCombo,
          hitsCount = hitsCount,
          attemptsCount = attemptsCount,
          targetFoodsCsv = targetFoods.joinToString(",") { it.id },
          selectedFoodsCsv = selectedFoods.joinToString(",") { it.id },
          roundSecondsRemaining = secondsLeft,
          status = "ACTIVE"
        )
      )
    }
  }

  fun resolveCurrentRound(timedOut: Boolean = false) {
    if (roundFeedback != null || matchSummary != null || isSubmittingResult) return
    val eval = repository.greedyCat.evaluateRound(
      roundNumber = currentRound,
      targetFoods = targetFoods,
      selectedFoods = selectedFoods,
      secondsRemaining = if (timedOut) 0 else secondsLeft,
      totalRoundSeconds = totalRoundSeconds,
      previousCombo = comboStreak,
      wheelBonusMultiplier = bonusMultiplier
    )

    attemptsCount += 1
    if (eval.isSuccess) {
      hitsCount += 1
      comboStreak += 1
      maxCombo = maxOf(maxCombo, comboStreak)
      catMood = if (currentRound >= GreedyCatEngine.TOTAL_ROUNDS || comboStreak >= 3) GreedyCatMood.CELEBRATING else GreedyCatMood.EATING
      soundManager.playSuccess()
    } else {
      comboStreak = 0
      catMood = GreedyCatMood.OOPS
      soundManager.playMiss()
    }

    val nextTotal = (totalScore + eval.totalRoundPoints).coerceIn(0, GreedyCatEngine.MAX_MATCH_SCORE)
    totalScore = nextTotal
    roundHistory = roundHistory + eval
    roundFeedback = eval

    if (!roomSessionId.isNullOrBlank()) {
      scope.launch {
        repository.gamesEngine.performGameAction(
          roomSessionId,
          "GREEDY_ROOM_SCORE",
          "$nextTotal|R$currentRound/${GreedyCatEngine.TOTAL_ROUNDS}"
        )
      }
    }

    scope.launch {
      delay(1050)
      if (currentRound < GreedyCatEngine.TOTAL_ROUNDS) {
        val nextR = currentRound + 1
        val nextDur = repository.greedyCat.getRoundDurationSeconds(nextR)
        currentRound = nextR
        totalRoundSeconds = nextDur
        secondsLeft = nextDur
        bonusMultiplier = if (nextR % 2 == 0) 2 else 1
        targetFoods = repository.greedyCat.generateTargetFoodsForRound(nextR, wheelFoods)
        selectedFoods = emptyList()
        catMood = GreedyCatMood.THINKING
        roundFeedback = null
        persistRecoverySnapshot()
      } else {
        isSubmittingResult = true
        soundManager.playVictory()
        repository.greedyCat.clearActiveRun(runId, userId)
        val cleared = roundHistory.count { it.isSuccess }
        val res = repository.greedyCat.submitCompletedMatch(
          idempotencyKey = idempotencyKey,
          sessionId = roomSessionId ?: runId,
          roomId = roomKey,
          totalScore = totalScore,
          roundsCleared = cleared,
          hitsCount = hitsCount,
          attemptsCount = attemptsCount,
          maxCombo = maxCombo,
          roundSummaryText = "Cleared $cleared/${GreedyCatEngine.TOTAL_ROUNDS} rounds • Max Combo ${maxCombo}× • $totalScore pts"
        )
        if (!roomSessionId.isNullOrBlank()) {
          repository.gamesEngine.performGameAction(roomSessionId, "GREEDY_ROOM_FINISH", totalScore.toString())
        }
        isSubmittingResult = false
        matchSummary = res.getOrNull()
      }
    }
  }

  // Per-second countdown timer while round is active
  LaunchedEffect(runId, currentRound, roundFeedback == null && matchSummary == null && !isSubmittingResult) {
    if (roundFeedback == null && matchSummary == null && !isSubmittingResult) {
      while (secondsLeft > 0) {
        delay(1000)
        secondsLeft = (secondsLeft - 1).coerceAtLeast(0)
        if (secondsLeft % 5 == 0) persistRecoverySnapshot()
      }
      resolveCurrentRound(timedOut = true)
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          listOf(Color(0xFF1E103C), Color(0xFF110A29), Color(0xFF0A0D1C))
        )
      )
      .systemBarsPadding()
      .testTag("greedy_cat_game_screen")
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 560.dp)
        .align(Alignment.TopCenter)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 14.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      // Optional persistent Voice Room Live Strip (preserves connection & mic status!)
      if (room != null) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = Color(0xFF141E3E),
          border = BorderStroke(1.dp, SpeakingGreen.copy(alpha = 0.55f)),
          modifier = Modifier.fillMaxWidth().testTag("greedy_cat_voice_room_bar")
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              Box(
                modifier = Modifier
                  .size(8.dp)
                  .clip(CircleShape)
                  .background(SpeakingGreen)
              )
              Spacer(modifier = Modifier.width(8.dp))
              Column {
                Text(
                  text = "Voice Live: ${room.title}",
                  color = Color.White,
                  fontWeight = FontWeight.Bold,
                  fontSize = 12.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Text(
                  text = "Audio ${voiceState.name} • Mic ${if (isVoiceMicMuted) "Muted" else "Active"}",
                  color = LivoCyanLight,
                  fontSize = 10.sp
                )
              }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
              IconButton(
                onClick = { repository.voiceEngine.setMuted(!isVoiceMicMuted) },
                modifier = Modifier.size(48.dp).testTag("greedy_cat_overlay_mic_toggle")
              ) {
                Icon(
                  imageVector = if (isVoiceMicMuted) Icons.Default.MicOff else Icons.Default.Mic,
                  contentDescription = if (isVoiceMicMuted) "Unmute Mic" else "Mute Mic",
                  tint = if (isVoiceMicMuted) LivoRose else SpeakingGreen
                )
              }
              TextButton(
                onClick = onClose,
                modifier = Modifier.heightIn(min = 48.dp).testTag("greedy_cat_return_to_room_button")
              ) {
                Text("Room", color = LivoGoldLight, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              }
            }
          }
        }
      }

      // Top Header Bar: Back, Title, Music & SFX Controls
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = {
              persistRecoverySnapshot()
              onClose()
            },
            modifier = Modifier.size(48.dp).testTag("greedy_cat_back_button")
          ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
          }
          Column {
            Text(
              text = "${catalog?.iconEmoji ?: "🐱"} ${catalog?.name ?: "Greedy Cat"}",
              color = Color(0xFFFDE047),
              fontWeight = FontWeight.ExtraBold,
              fontSize = 18.sp
            )
            Text(
              text = "Casual Skill Feast • Free Rewards",
              color = Color(0xFFC4B5FD),
              fontSize = 11.sp
            )
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          IconButton(
            onClick = { soundManager.toggleMusic() },
            modifier = Modifier.size(48.dp).testTag("greedy_cat_music_toggle")
          ) {
            Icon(
              imageVector = if (isMusicEnabled) Icons.Default.MusicNote else Icons.Default.MusicOff,
              contentDescription = if (isMusicEnabled) "Disable Music" else "Enable Music",
              tint = if (isMusicEnabled) Color(0xFFFDE047) else Color(0xFF94A3B8)
            )
          }
          IconButton(
            onClick = { soundManager.toggleSfx() },
            modifier = Modifier.size(48.dp).testTag("greedy_cat_sfx_toggle")
          ) {
            Icon(
              imageVector = if (isSfxEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
              contentDescription = if (isSfxEnabled) "Disable Sound Effects" else "Enable Sound Effects",
              tint = if (isSfxEnabled) LivoCyanLight else Color(0xFF94A3B8)
            )
          }
        }
      }

      val completedSummary = matchSummary
      if (completedSummary != null) {
        GreedyCatResultsCard(
          summary = completedSummary,
          user = currentUser,
          achievements = achievements,
          userProgress = userAchievements,
          onPlayAgain = { resetForNewMatch() },
          onOpenRankings = onOpenRankings,
          onExit = onClose,
          isInVoiceRoom = room != null
        )
      } else {
        // Live Scoreboard HUD: Round, Score, Combo, Timer
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = Color(0xFF231646),
          border = BorderStroke(1.dp, Color(0xFF7C3AED).copy(alpha = 0.6f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Row(
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.fillMaxWidth()
            ) {
              HudPill("ROUND", "$currentRound / ${GreedyCatEngine.TOTAL_ROUNDS}", Color(0xFFA78BFA))
              HudPill("SCORE", "$totalScore pts", Color(0xFFFDE047), testTag = "greedy_cat_score_text")
              HudPill("COMBO", "${comboStreak}×", if (comboStreak >= 2) SpeakingGreen else Color(0xFF38BDF8))
              HudPill("TIME", "${secondsLeft}s", if (secondsLeft <= 5) LivoRose else Color(0xFF34D399), testTag = "greedy_cat_timer_text")
            }
            LinearProgressIndicator(
              progress = { (secondsLeft.toFloat() / totalRoundSeconds.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f) },
              color = if (secondsLeft <= 5) LivoRose else Color(0xFFFACC15),
              trackColor = Color(0xFF312E81),
              modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
            )
          }
        }

        // Greedy Cat Craving Bubble (what to feed the cat!)
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = Color(0xFFFFFBEB),
          border = BorderStroke(2.dp, Color(0xFFF59E0B)),
          modifier = Modifier.fillMaxWidth().testTag("greedy_cat_craving_bubble")
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
          ) {
            Text(
              text = "🐱 Greedy Cat's Craving Order (${selectedFoods.size}/${targetFoods.size})",
              color = Color(0xFF78350F),
              fontWeight = FontWeight.ExtraBold,
              fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              targetFoods.forEachIndexed { idx, food ->
                val isAlreadyPicked = idx < selectedFoods.size && selectedFoods.count { it == food } >= targetFoods.take(idx + 1).count { it == food }
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = if (isAlreadyPicked) Color(0xFFBBF7D0) else Color(food.plateBgHex),
                  border = BorderStroke(1.5.dp, if (isAlreadyPicked) Color(0xFF16A34A) else Color(food.accentColorHex))
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                  ) {
                    CartoonFoodIllustration(food = food, modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                      text = food.displayName,
                      color = Color(0xFF1E1B4B),
                      fontWeight = FontWeight.Bold,
                      fontSize = 11.5.sp
                    )
                  }
                }
              }
            }
          }
        }

        // Feedback Banner between rounds
        AnimatedVisibility(visible = roundFeedback != null || isSubmittingResult) {
          val fb = roundFeedback
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (fb?.isSuccess == true) Color(0xFF065F46) else Color(0xFF7F1D1D),
            border = BorderStroke(1.5.dp, if (fb?.isSuccess == true) SpeakingGreen else LivoRose),
            modifier = Modifier.fillMaxWidth().testTag("greedy_cat_round_feedback")
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier.padding(10.dp)
            ) {
              Text(
                text = if (isSubmittingResult) "Calculating Final Score..." else fb?.feedbackTitle.orEmpty(),
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp
              )
              if (fb != null) {
                Text(
                  text = "${fb.feedbackDetail} • +${fb.totalRoundPoints} pts",
                  color = Color(0xFFFEF08A),
                  fontSize = 11.5.sp
                )
              }
            }
          }
        }

        // Interactive Circular Board with Animated Cat & Food Medallions
        InteractiveCircularGreedyCatBoard(
          foods = wheelFoods,
          selectedFoods = selectedFoods,
          targetFoods = targetFoods,
          mood = catMood,
          wheelBonusMultiplier = bonusMultiplier,
          isInputEnabled = roundFeedback == null && !isSubmittingResult,
          onSelectFood = { food ->
            if (roundFeedback != null || isSubmittingResult) return@InteractiveCircularGreedyCatBoard
            soundManager.playSelect()
            val updated = selectedFoods + food
            selectedFoods = updated
            catMood = GreedyCatMood.EXCITED
            if (updated.size >= targetFoods.size) {
              resolveCurrentRound(timedOut = false)
            }
          }
        )

        // Selected Tray & Action Controls
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = Color(0xFF1B1438),
          border = BorderStroke(1.dp, Color(0xFF6366F1).copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Cat's Platter", color = Color(0xFFC4B5FD), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
              Text(
                text = if (selectedFoods.isEmpty()) "Tap cravings on the wheel!" else selectedFoods.joinToString("  ") { "${it.emoji} ${it.displayName}" },
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              OutlinedButton(
                onClick = {
                  selectedFoods = emptyList()
                  catMood = GreedyCatMood.THINKING
                },
                enabled = selectedFoods.isNotEmpty() && roundFeedback == null,
                modifier = Modifier.heightIn(min = 48.dp).testTag("greedy_cat_clear_tray_button")
              ) {
                Text("Clear", color = Color.White, fontSize = 12.sp)
              }
              Button(
                onClick = { resolveCurrentRound(timedOut = false) },
                enabled = selectedFoods.isNotEmpty() && roundFeedback == null,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFACC15), contentColor = Color(0xFF451A03)),
                modifier = Modifier.heightIn(min = 48.dp).testTag("greedy_cat_serve_button")
              ) {
                Text("Feed Cat!", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun HudPill(label: String, value: String, accent: Color, testTag: String? = null) {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(label, color = Color(0xFF94A3B8), fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
    Text(
      text = value,
      color = accent,
      fontWeight = FontWeight.ExtraBold,
      fontSize = 14.sp,
      modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
    )
  }
}

@Composable
fun GreedyCatResultsCard(
  summary: GreedyCatMatchSummary,
  user: UserEntity?,
  achievements: List<GreedyCatAchievementEntity>,
  userProgress: List<GreedyCatUserAchievementEntity>,
  onPlayAgain: () -> Unit,
  onOpenRankings: (() -> Unit)?,
  onExit: () -> Unit,
  isInVoiceRoom: Boolean
) {
  val progressByAchId = remember(userProgress) { userProgress.associateBy { it.achievementId } }
  Card(
    shape = RoundedCornerShape(22.dp),
    colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1336)),
    border = BorderStroke(1.5.dp, Color(0xFFFACC15)),
    modifier = Modifier.fillMaxWidth().testTag("greedy_cat_results_card")
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.padding(18.dp)
    ) {
      AnimatedGreedyCatCharacter(mood = GreedyCatMood.CELEBRATING, modifier = Modifier.size(92.dp))
      Text(
        text = "Match Complete!",
        color = Color(0xFFFDE047),
        fontSize = 21.sp,
        fontWeight = FontWeight.ExtraBold
      )

      // Player Avatar + Name
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        val avatarSource = user?.photoBase64?.ifBlank { user.avatarUrl } ?: summary.record.userAvatar
        if (avatarSource.isNotBlank()) {
          LivoMediaImage(
            model = avatarSource,
            contentDescription = summary.record.userName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(44.dp).clip(CircleShape)
          )
        } else {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(44.dp).clip(CircleShape).background(LivoViolet)
          ) {
            Text(summary.record.userName.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
          }
        }
        Column {
          Text(
            text = summary.record.userName.ifBlank { user?.nickname ?: "Player" },
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp
          )
          Text(
            text = "Best Score: ${summary.updatedStats.bestScore} pts • ${summary.updatedStats.gamesPlayed} games",
            color = LivoCyanLight,
            fontSize = 11.sp
          )
        }
      }

      // Score Breakdown Card
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF281D52),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.padding(14.dp)
        ) {
          Text("FINAL SCORE", color = Color(0xFFC4B5FD), fontSize = 11.sp, fontWeight = FontWeight.Bold)
          Text(
            text = "${summary.record.score}",
            color = Color(0xFFFACC15),
            fontSize = 34.sp,
            fontWeight = FontWeight.ExtraBold
          )
          Text(
            text = "+${summary.record.pointsEarned} Ranking Points • +${summary.xpAwarded} Free XP",
            color = SpeakingGreen,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp
          )
          Text(
            text = "Rounds Cleared: ${summary.record.roundsCleared}/${GreedyCatEngine.TOTAL_ROUNDS} • Accuracy: ${summary.record.accuracyPercent}% • Max Combo: ${summary.record.maxCombo}×",
            color = Color(0xFFE2E8F0),
            fontSize = 11.sp,
            textAlign = TextAlign.Center
          )
        }
      }

      if (summary.newlyUnlockedAchievements.isNotEmpty()) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = Color(0xFF064E3B),
          border = BorderStroke(1.dp, SpeakingGreen),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("🎉 New Free Achievement Reward Unlocked!", color = Color(0xFF6EE7B7), fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
            summary.newlyUnlockedAchievements.forEach { ach ->
              Text("${ach.iconEmoji} ${ach.title} — ${ach.freeRewardLabel} (+${ach.freeRewardPoints} pts)", color = Color.White, fontSize = 12.sp)
            }
          }
        }
      }

      // Achievement Progress Summary
      if (achievements.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
          Text("Achievement Progress", color = Color(0xFFC4B5FD), fontWeight = FontWeight.Bold, fontSize = 12.sp)
          achievements.filter { it.isEnabled }.take(3).forEach { ach ->
            val p = progressByAchId[ach.achievementId]
            val ratio = ((p?.progressValue ?: 0).toFloat() / ach.targetValue.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth()
            ) {
              Text("${ach.iconEmoji} ${ach.title}", color = Color.White, fontSize = 11.5.sp, modifier = Modifier.weight(1f))
              Text(
                text = if (p?.isUnlocked == true) "Unlocked ✓" else "${p?.progressValue ?: 0}/${ach.targetValue}",
                color = if (p?.isUnlocked == true) SpeakingGreen else LivoGoldLight,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
              )
            }
            LinearProgressIndicator(
              progress = { ratio },
              color = if (p?.isUnlocked == true) SpeakingGreen else LivoVioletLight,
              trackColor = Color(0xFF312E81),
              modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
            )
          }
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        Button(
          onClick = onPlayAgain,
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFACC15), contentColor = Color(0xFF451A03)),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("greedy_cat_play_again_button")
        ) {
          Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Play Again", fontWeight = FontWeight.ExtraBold)
        }
        OutlinedButton(
          onClick = onExit,
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("greedy_cat_exit_results_button")
        ) {
          Text(if (isInVoiceRoom) "Back to Room" else "Lobby", color = Color.White, fontWeight = FontWeight.Bold)
        }
      }

      if (onOpenRankings != null) {
        TextButton(onClick = onOpenRankings, modifier = Modifier.heightIn(min = 48.dp)) {
          Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = LivoGoldLight, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("View Full Leaderboards", color = LivoGoldLight, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
        }
      }
    }
  }
}
