package com.example.ui.screens.room

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.GamePlayerEntry
import com.example.data.model.RoomGameSessionEntity
import com.example.data.repository.LivoRepository
import com.example.ui.theme.*
import org.json.JSONObject

@Composable
fun InteractiveRoomGameBoard(
  session: RoomGameSessionEntity,
  currentUserId: String,
  repository: LivoRepository,
  onJoinSession: (preferredTeam: String?) -> Unit,
  onPerformAction: (actionType: String, value: String) -> Unit,
  onLaunchGreedyCatOverlay: (sessionId: String) -> Unit = {}
) {
  val players = remember(session.playersJson) { repository.gamesEngine.decodePlayers(session.playersJson) }
  val board = remember(session.boardStateJson) {
    runCatching { JSONObject(session.boardStateJson.ifBlank { "{}" }) }.getOrDefault(JSONObject())
  }
  val isParticipant = players.any { it.userId == currentUserId }
  val isHost = session.hostUserId == currentUserId

  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = Color(0xFF10162F)),
    border = BorderStroke(1.dp, LivoViolet.copy(alpha = 0.65f)),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("active_game_board_${session.gameId}")
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier.padding(14.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "${session.gameName} • ${session.status}",
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp
          )
          Text(
            text = "Host: ${session.hostUserName} • Players: ${players.size} • Pool: ${session.rewardPoolCoins} 🪙",
            color = LivoCyanLight,
            fontSize = 11.sp
          )
        }
        if (isHost && session.status == "ACTIVE") {
          TextButton(onClick = { onPerformAction("CANCEL", "") }) {
            Text("End", color = LivoRose, fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
        }
      }

      if (session.status == "COMPLETED") {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = LivoGold.copy(alpha = 0.16f),
          border = BorderStroke(1.dp, LivoGold),
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = "🏆 ${session.winnerSummary}",
            color = LivoGoldLight,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(12.dp)
          )
        }
      } else {
        if (!isParticipant) {
          Button(
            onClick = { onJoinSession(null) },
            colors = ButtonDefaults.buttonColors(containerColor = SpeakingGreen),
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag("game_join_button")
          ) {
            Text(
              text = if (session.entryCostCoins > 0) "Join Game (${session.entryCostCoins} 🪙)" else "Join Free Game",
              color = Color.Black,
              fontWeight = FontWeight.Bold
            )
          }
        }

        when (session.gameId) {
          "greedy_cat" -> Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              text = "🐱 ${board.optString("lastLeader", "Match live! Feed the cat to score points.")}",
              color = LivoGoldLight,
              fontWeight = FontWeight.Bold,
              fontSize = 12.5.sp,
              textAlign = TextAlign.Center
            )
            Button(
              onClick = { onLaunchGreedyCatOverlay(session.sessionId) },
              colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFACC15), contentColor = Color(0xFF451A03)),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("open_greedy_cat_overlay_button")
            ) {
              Text("Open Greedy Cat Game", fontWeight = FontWeight.ExtraBold)
            }
          }
          "lucky_number" -> LuckyNumberBoard(players, currentUserId, isHost, onPerformAction)
          "dice_showdown" -> DiceShowdownBoard(board, players, currentUserId, isHost, onPerformAction)
          "spin_wheel" -> CosmicSpinBoard(board, players, onPerformAction)
          "tic_tac_toe" -> TicTacToeBoard(board, onPerformAction)
          "ludo_party" -> LudoSprintBoard(board, players, onPerformAction)
          "quiz_arena" -> QuizTriviaBoard(board, repository, onPerformAction)
          "team_challenge" -> TeamClashBoard(board, players, currentUserId, onJoinSession, onPerformAction)
        }
      }

      if (players.isNotEmpty()) {
        HorizontalDivider(color = DarkSurfaceBorder)
        Text("Players (${players.size})", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        players.forEach { p ->
          Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              text = "${p.name}${if (session.gameId == "team_challenge") " [Team ${p.team}]" else ""}",
              color = if (p.userId == currentUserId) LivoGoldLight else Color.White,
              fontSize = 12.sp,
              fontWeight = if (p.userId == currentUserId) FontWeight.Bold else FontWeight.Normal,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f)
            )
            Text(
              text = listOfNotNull(
                p.selection.takeIf { it.isNotBlank() },
                "${p.score} pts".takeIf { p.score > 0 }
              ).joinToString(" • ").ifBlank { "Ready" },
              color = LivoCyanLight,
              fontSize = 11.sp
            )
          }
        }
      }
    }
  }
}

@Composable
private fun LuckyNumberBoard(
  players: List<GamePlayerEntry>,
  currentUserId: String,
  isHost: Boolean,
  onPerformAction: (String, String) -> Unit
) {
  val myPick = players.find { it.userId == currentUserId }?.selection?.toIntOrNull()
  Text("Pick a lucky number (1–20):", color = TextSecondary, fontSize = 11.sp)
  LazyVerticalGrid(
    columns = GridCells.Fixed(5),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier = Modifier.height(152.dp)
  ) {
    items((1..20).toList()) { num ->
      val selected = myPick == num
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) LivoGold else DarkSurfaceCard,
        border = BorderStroke(1.dp, if (selected) LivoGold else DarkSurfaceBorder),
        modifier = Modifier
          .height(34.dp)
          .clickable { onPerformAction("LUCKY_PICK", num.toString()) }
      ) {
        Box(contentAlignment = Alignment.Center) {
          Text("$num", color = if (selected) Color.Black else Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
      }
    }
  }
  if (isHost || players.size == 1) {
    Button(
      onClick = { onPerformAction("LUCKY_DRAW", "") },
      colors = ButtonDefaults.buttonColors(containerColor = LivoRose),
      modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
    ) {
      Text("Draw Winning Number 🎯", fontWeight = FontWeight.Bold)
    }
  }
}

@Composable
private fun DiceShowdownBoard(
  board: JSONObject,
  players: List<GamePlayerEntry>,
  currentUserId: String,
  isHost: Boolean,
  onPerformAction: (String, String) -> Unit
) {
  val lastRoll = board.optString("lastRollText", "Tap Roll Dice to compete!")
  Surface(shape = RoundedCornerShape(10.dp), color = DarkSurfaceCard, modifier = Modifier.fillMaxWidth()) {
    Text(lastRoll, color = LivoGoldLight, fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(12.dp))
  }
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
    val myRoll = players.find { it.userId == currentUserId }?.selection.orEmpty()
    Button(
      onClick = { onPerformAction("DICE_ROLL", "") },
      colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
      modifier = Modifier.weight(1f).heightIn(min = 44.dp)
    ) {
      Text(if (myRoll.isBlank()) "Roll Twin Dice 🎲" else "Re-Roll 🎲", fontWeight = FontWeight.Bold)
    }
    if ((isHost || players.size == 1) && players.any { it.score > 0 }) {
      Button(
        onClick = { onPerformAction("FINISH_GAME", "") },
        colors = ButtonDefaults.buttonColors(containerColor = SpeakingGreen),
        modifier = Modifier.weight(1f).heightIn(min = 44.dp)
      ) {
        Text("Declare Winner", color = Color.Black, fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
private fun CosmicSpinBoard(
  board: JSONObject,
  players: List<GamePlayerEntry>,
  onPerformAction: (String, String) -> Unit
) {
  val sectorIdx = board.optInt("sectorIndex", 0)
  val sectorLabel = board.optString("sectorLabel", "Ready")
  val targetAngle = (sectorIdx * 60f) + 360f * (players.sumOf { it.score } % 4 + 1)
  val animatedAngle by animateFloatAsState(
    targetValue = targetAngle,
    animationSpec = tween(durationMillis = 800),
    label = "wheel_spin"
  )

  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxWidth()
  ) {
    Canvas(modifier = Modifier.size(92.dp)) {
      val colors = listOf(Color(0xFF7C3AED), Color(0xFFF43F5E), Color(0xFF06B6D4), Color(0xFFF5BA42), Color(0xFF10B981), Color(0xFFEC4899))
      rotate(animatedAngle) {
        colors.forEachIndexed { idx, c ->
          drawArc(
            color = c,
            startAngle = idx * 60f,
            sweepAngle = 60f,
            useCenter = true,
            topLeft = Offset.Zero,
            size = Size(size.width, size.height)
          )
        }
      }
      drawCircle(color = Color(0xFF0B1020), radius = size.minDimension * 0.18f)
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
      Text("Result: $sectorLabel", color = LivoGoldLight, fontWeight = FontWeight.Bold, fontSize = 14.sp)
      Button(
        onClick = { onPerformAction("SPIN_WHEEL", if (players.size <= 1) "SOLO_RESOLVE" else "") },
        colors = ButtonDefaults.buttonColors(containerColor = LivoGold),
        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
      ) {
        Text("Spin Cosmic Wheel 🎡", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
      }
    }
  }
}

@Composable
private fun TicTacToeBoard(
  board: JSONObject,
  onPerformAction: (String, String) -> Unit
) {
  val cells = board.optString("cells", "---------")
  val turn = board.optString("turn", "X")
  Text("Current Turn: $turn", color = LivoCyanLight, fontWeight = FontWeight.Bold, fontSize = 12.sp)
  Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
    for (row in 0..2) {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        for (col in 0..2) {
          val idx = row * 3 + col
          val ch = cells.getOrNull(idx) ?: '-'
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = DarkSurfaceCard,
            border = BorderStroke(1.dp, if (ch == '-') DarkSurfaceBorder else LivoGold),
            modifier = Modifier
              .weight(1f)
              .height(52.dp)
              .clickable(enabled = ch == '-') { onPerformAction("TTT_MOVE", idx.toString()) }
          ) {
            Box(contentAlignment = Alignment.Center) {
              Text(
                text = if (ch == '-') "" else ch.toString(),
                color = if (ch == 'X') LivoCyan else LivoRose,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun LudoSprintBoard(
  board: JSONObject,
  players: List<GamePlayerEntry>,
  onPerformAction: (String, String) -> Unit
) {
  val posObj = board.optJSONObject("positions") ?: JSONObject()
  val lastMove = board.optString("lastLudoMove", "First player to reach Tile 24 wins!")
  Text(lastMove, color = LivoGoldLight, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    players.forEach { p ->
      val tile = posObj.optInt(p.userId, 0).coerceIn(0, 24)
      Column {
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
          Text(p.name, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
          Text("Tile $tile / 24", color = SpeakingGreen, fontSize = 11.sp)
        }
        LinearProgressIndicator(
          progress = { tile / 24f },
          color = LivoGold,
          trackColor = DarkSurfaceCard,
          modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape)
        )
      }
    }
  }
  Button(
    onClick = { onPerformAction("LUDO_ROLL", "") },
    colors = ButtonDefaults.buttonColors(containerColor = SpeakingGreen),
    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
  ) {
    Text("Roll Ludo Die ♟️", color = Color.Black, fontWeight = FontWeight.Bold)
  }
}

@Composable
private fun QuizTriviaBoard(
  board: JSONObject,
  repository: LivoRepository,
  onPerformAction: (String, String) -> Unit
) {
  val questions = repository.gamesEngine.quizQuestions
  val qIdx = board.optInt("questionIndex", 0) % questions.size
  val q = questions[qIdx]
  val rounds = board.optInt("roundsAnswered", 0)
  val feedback = board.optString("lastAnswerFeedback")

  Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
    Text("Question ${rounds + 1} / 3", color = LivoGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    if (feedback.isNotBlank()) Text(feedback, color = LivoCyanLight, fontSize = 11.sp)
  }
  Text(q.prompt, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    q.options.forEachIndexed { idx, opt ->
      OutlinedButton(
        onClick = { onPerformAction("QUIZ_ANSWER", idx.toString()) },
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, LivoViolet.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Text(opt, color = Color.White, fontSize = 12.sp)
      }
    }
  }
}

@Composable
private fun TeamClashBoard(
  board: JSONObject,
  players: List<GamePlayerEntry>,
  currentUserId: String,
  onJoinSession: (String?) -> Unit,
  onPerformAction: (String, String) -> Unit
) {
  val scoreA = board.optInt("teamAScore", 0)
  val scoreB = board.optInt("teamBScore", 0)
  val myTeam = players.find { it.userId == currentUserId }?.team
  val lastBoost = board.optString("lastBoost", "First team to 150 Power wins!")

  Text(lastBoost, color = LivoGoldLight, fontSize = 11.sp)
  Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
    Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFF1E3A8A), modifier = Modifier.weight(1f)) {
      Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(10.dp)) {
        Text("Team Blue (A)", color = Color(0xFF93C5FD), fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Text("$scoreA / 150", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
      }
    }
    Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFF881337), modifier = Modifier.weight(1f)) {
      Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(10.dp)) {
        Text("Team Red (B)", color = Color(0xFFFDA4AF), fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Text("$scoreB / 150", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
      }
    }
  }
  if (myTeam == null) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      Button(onClick = { onJoinSession("A") }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)), modifier = Modifier.weight(1f)) {
        Text("Join Team A")
      }
      Button(onClick = { onJoinSession("B") }, colors = ButtonDefaults.buttonColors(containerColor = LivoRose), modifier = Modifier.weight(1f)) {
        Text("Join Team B")
      }
    }
  } else {
    Button(
      onClick = { onPerformAction("TEAM_BOOST", "") },
      colors = ButtonDefaults.buttonColors(containerColor = LivoGold),
      modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
    ) {
      Text("Boost Team $myTeam ⚡", color = Color.Black, fontWeight = FontWeight.Bold)
    }
  }
}

@Composable
fun ManagerGameModulePlayDialog(
  module: com.example.data.model.GameModuleEntity,
  onDismiss: () -> Unit
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = Color(0xFF0E1329),
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Text(
          text = "${module.iconEmoji} ${module.name}",
          color = Color.White,
          fontWeight = FontWeight.Bold,
          fontSize = 16.sp
        )
        TextButton(onClick = onDismiss) { Text("Close", color = LivoRose) }
      }
    },
    text = {
      val cleanUrl = module.html5PackageUrl.trim()
      if (cleanUrl.startsWith("https://", ignoreCase = true)) {
        Html5SecureWebGameView(url = cleanUrl)
      } else {
        when (module.gameTypeKey) {
          "PUZZLE_2048" -> Mini2048PuzzleBoard()
          "MEMORY_MATCH" -> MiniMemoryMatchBoard()
          else -> MiniReactionTapBoard(module.name)
        }
      }
    },
    confirmButton = {}
  )
}

@Composable
private fun Html5SecureWebGameView(url: String) {
  androidx.compose.ui.viewinterop.AndroidView(
    factory = { ctx ->
      android.webkit.WebView(ctx).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        webViewClient = object : android.webkit.WebViewClient() {
          override fun shouldOverrideUrlLoading(
            view: android.webkit.WebView?,
            request: android.webkit.WebResourceRequest?
          ): Boolean {
            val target = request?.url?.toString().orEmpty()
            return !target.startsWith("https://", ignoreCase = true)
          }
        }
        loadUrl(url)
      }
    },
    modifier = Modifier
      .fillMaxWidth()
      .height(360.dp)
      .clip(RoundedCornerShape(12.dp))
  )
}

@Composable
private fun Mini2048PuzzleBoard() {
  var grid by remember {
    mutableStateOf(
      List(16) { idx -> if (idx == 0 || idx == 5) 2 else 0 }
    )
  }
  var score by remember { mutableStateOf(0) }

  fun slideLine(line: List<Int>): Pair<List<Int>, Int> {
    val nonZero = line.filter { it != 0 }.toMutableList()
    var gained = 0
    val merged = mutableListOf<Int>()
    var i = 0
    while (i < nonZero.size) {
      if (i + 1 < nonZero.size && nonZero[i] == nonZero[i + 1]) {
        val v = nonZero[i] * 2
        merged.add(v)
        gained += v
        i += 2
      } else {
        merged.add(nonZero[i])
        i += 1
      }
    }
    while (merged.size < 4) merged.add(0)
    return merged to gained
  }

  fun move(dir: String) {
    val arr = grid.toMutableList()
    var gainedTotal = 0
    for (i in 0..3) {
      val indices = when (dir) {
        "LEFT" -> listOf(i * 4, i * 4 + 1, i * 4 + 2, i * 4 + 3)
        "RIGHT" -> listOf(i * 4 + 3, i * 4 + 2, i * 4 + 1, i * 4)
        "UP" -> listOf(i, i + 4, i + 8, i + 12)
        else -> listOf(i + 12, i + 8, i + 4, i)
      }
      val (res, g) = slideLine(indices.map { arr[it] })
      gainedTotal += g
      indices.forEachIndexed { pos, idx -> arr[idx] = res[pos] }
    }
    val empty = arr.indices.filter { arr[it] == 0 }
    if (empty.isNotEmpty() && arr != grid) {
      arr[empty.random()] = if (kotlin.random.Random.nextFloat() < 0.85f) 2 else 4
    }
    grid = arr
    score += gainedTotal
  }

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
      Text("Score: $score", color = LivoGoldLight, fontWeight = FontWeight.Bold, fontSize = 14.sp)
      TextButton(onClick = {
        grid = List(16) { idx -> if (idx == 0 || idx == 5) 2 else 0 }
        score = 0
      }) { Text("Reset", color = LivoCyanLight) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      for (r in 0..3) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
          for (c in 0..3) {
            val v = grid[r * 4 + c]
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = if (v == 0) DarkSurfaceCard else LivoViolet.copy(alpha = (0.28f + (v / 128f)).coerceAtMost(0.95f)),
              modifier = Modifier.weight(1f).height(46.dp)
            ) {
              Box(contentAlignment = Alignment.Center) {
                if (v > 0) Text("$v", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
              }
            }
          }
        }
      }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
      listOf("LEFT" to "◀", "UP" to "▲", "DOWN" to "▼", "RIGHT" to "▶").forEach { (d, lbl) ->
        OutlinedButton(onClick = { move(d) }, modifier = Modifier.weight(1f)) {
          Text(lbl, color = Color.White, fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

@Composable
private fun MiniMemoryMatchBoard() {
  val symbols = remember { listOf("👑", "💎", "🎵", "🎮", "🚀", "💖", "👑", "💎", "🎵", "🎮", "🚀", "💖").shuffled() }
  var matched by remember { mutableStateOf(setOf<Int>()) }
  var flipped by remember { mutableStateOf(listOf<Int>()) }
  var moves by remember { mutableStateOf(0) }

  LaunchedEffect(flipped) {
    if (flipped.size == 2) {
      moves++
      val (a, b) = flipped[0] to flipped[1]
      if (symbols[a] == symbols[b]) {
        matched = matched + a + b
        flipped = emptyList()
      } else {
        kotlinx.coroutines.delay(550)
        flipped = emptyList()
      }
    }
  }

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("Pairs: ${matched.size / 2}/6 • Moves: $moves", color = LivoGoldLight, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    for (r in 0..2) {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        for (c in 0..3) {
          val idx = r * 4 + c
          val open = idx in matched || idx in flipped
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (idx in matched) SpeakingGreen.copy(alpha = 0.25f) else DarkSurfaceCard,
            border = BorderStroke(1.dp, if (open) LivoGold else DarkSurfaceBorder),
            modifier = Modifier
              .weight(1f)
              .height(52.dp)
              .clickable(enabled = !open && flipped.size < 2) {
                flipped = flipped + idx
              }
          ) {
            Box(contentAlignment = Alignment.Center) {
              Text(if (open) symbols[idx] else "❓", fontSize = 20.sp)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun MiniReactionTapBoard(gameName: String) {
  var taps by remember { mutableStateOf(0) }
  var secondsLeft by remember { mutableStateOf(10) }
  var running by remember { mutableStateOf(false) }

  LaunchedEffect(running) {
    if (running) {
      secondsLeft = 10
      taps = 0
      while (secondsLeft > 0) {
        kotlinx.coroutines.delay(1000)
        secondsLeft--
      }
      running = false
    }
  }

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxWidth()
  ) {
    Text(gameName, color = LivoGoldLight, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    Text(
      text = if (running) "${secondsLeft}s remaining • Taps: $taps" else "Final Score: $taps taps",
      color = Color.White,
      fontSize = 14.sp
    )
    Button(
      onClick = {
        if (!running) running = true else taps++
      },
      colors = ButtonDefaults.buttonColors(containerColor = if (running) SpeakingGreen else LivoViolet),
      modifier = Modifier.fillMaxWidth().height(56.dp)
    ) {
      Text(
        text = if (running) "TAP FAST! ⚡ ($taps)" else "Start 10s Challenge",
        color = if (running) Color.Black else Color.White,
        fontWeight = FontWeight.ExtraBold
      )
    }
  }
}
