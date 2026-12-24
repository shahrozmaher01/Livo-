package com.example.data.repository

import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.remote.cloud.LivoCloudWriters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.random.Random

data class QuizQuestion(
  val prompt: String,
  val options: List<String>,
  val correctIndex: Int
)

class RoomGamesEngine(
  private val database: LivoDatabase,
  private val getCurrentUser: () -> UserEntity?,
  private val onUserMutated: suspend (String) -> Unit,
  private val cloudWriters: () -> LivoCloudWriters? = { null },
  private val onGreedyCatStarted: (roomId: String, sessionId: String) -> Unit = { _, _ -> }
) {
  private val dao = database.roomGamesDao()

  val quizQuestions: List<QuizQuestion> = listOf(
    QuizQuestion("How many VIP membership tiers exist on MILO?", listOf("5 Levels", "7 Levels", "10 Levels", "12 Levels"), 1),
    QuizQuestion("What is the maximum Charm Power (CP) level in MILO?", listOf("Level 7", "Level 8", "Level 10", "Level 20"), 2),
    QuizQuestion("Which game mode supports 20 voice seats at once?", listOf("Solo Mode", "Mega Party Layout", "Private Audio", "Compact 4"), 1),
    QuizQuestion("How many Coins equal $1 USD on MILO?", listOf("40,000", "100,000", "400,000", "1,000,000"), 2),
    QuizQuestion("Which CP rank earns the Monarch Crown Crest?", listOf("CP Level 5", "CP Level 7", "CP Level 9", "CP Level 10"), 3),
    QuizQuestion("What instrument is famously tuned EADGBE?", listOf("Violin", "Guitar", "Harp", "Piano"), 1),
    QuizQuestion("Which planet has the most prominent ring system?", listOf("Mars", "Jupiter", "Saturn", "Neptune"), 2)
  )

  fun observeGameCatalog(): Flow<List<RoomGameCatalogEntity>> = dao.observeGameCatalog()
  fun observeGameSettings(): Flow<GameSystemSettingsEntity> =
    dao.observeGameSettings().map { it ?: GameSystemSettingsEntity() }
  fun observeGamePanelPermissions(): Flow<List<GamePanelPermissionEntity>> = dao.observeGamePanelPermissions()
  fun observeRoomSessions(roomId: String): Flow<List<RoomGameSessionEntity>> = dao.observeRoomSessions(roomId)
  fun observeRoomHistory(roomId: String): Flow<List<GameHistoryEntity>> = dao.observeRoomHistory(roomId)
  fun observeAllHistory(): Flow<List<GameHistoryEntity>> = dao.observeAllGameHistory()

  suspend fun ensureDefaultsSeeded() = withContext(Dispatchers.IO) {
    if (dao.getGameSettings() == null) {
      dao.upsertGameSettings(GameSystemSettingsEntity())
    }
    if (dao.getGameById(GreedyCatEngine.GAME_ID) == null) {
      dao.upsertGame(
        RoomGameCatalogEntity(
          gameId = GreedyCatEngine.GAME_ID,
          name = "Greedy Cat",
          description = "Feed the hungry cartoon cat its exact craving fruits & treats around the spinning wheel before time runs out!",
          category = "POPULAR",
          iconEmoji = "🐱",
          minPlayers = 1,
          maxPlayers = 12,
          isEnabledByOfficial = true,
          isFreePlay = true,
          entryCostCoins = 0L,
          rewardEnabled = true,
          rewardCoinsPerWin = 0L,
          rewardXpPerPlay = 35L,
          dailyPlayLimit = 100,
          sortOrder = 0,
          isAvailableInLobby = true,
          isAvailableInVoiceRoom = true,
          freeRewardLabel = "XP + Free Achievement Badges"
        )
      )
    }
    if (dao.getGameCatalog().size <= 1) {
      val defaults = listOf(
        RoomGameCatalogEntity("lucky_number", "Lucky Number", "Pick 1–20 & beat the live draw!", "POPULAR", "🔢", 1, 12, true, true, 0L, true, 300L, 20L, 50, 1),
        RoomGameCatalogEntity("dice_showdown", "Dice Showdown", "Roll twin dice; highest score wins.", "MULTIPLAYER", "🎲", 1, 8, true, true, 0L, true, 250L, 15L, 60, 2),
        RoomGameCatalogEntity("spin_wheel", "Cosmic Spin", "Spin the galaxy wheel for multipliers!", "POPULAR", "🎡", 1, 10, true, true, 0L, true, 350L, 20L, 40, 3),
        RoomGameCatalogEntity("tic_tac_toe", "Tic-Tac-Toe", "Classic 3×3 head-to-head duel.", "TWO_PLAYER", "⭕", 2, 2, true, true, 0L, true, 400L, 25L, 50, 4),
        RoomGameCatalogEntity("ludo_party", "Ludo Sprint", "2–4 player fast sprint to tile 24!", "MULTIPLAYER", "♟️", 2, 4, true, true, 0L, true, 500L, 30L, 35, 5),
        RoomGameCatalogEntity("quiz_arena", "Quiz Trivia", "Answer voice trivia fastest to win.", "ROOM_CHALLENGES", "🧠", 1, 12, true, true, 0L, true, 450L, 25L, 40, 6),
        RoomGameCatalogEntity("team_challenge", "Team Clash", "Blue vs Red live room team battle!", "TEAM", "⚔️", 2, 16, true, true, 0L, true, 600L, 30L, 30, 7)
      ).filter { dao.getGameById(it.gameId) == null }
      if (defaults.isNotEmpty()) dao.insertGames(defaults)
    }

    val missing = PanelType.values().mapNotNull { pt ->
      if (dao.getGamePanelPermission(pt.name) == null) {
        val isOfficial = pt == PanelType.OFFICIAL
        val isSenior = pt == PanelType.OFFICIAL || pt == PanelType.MANAGER || pt == PanelType.SUPER_ADMIN
        GamePanelPermissionEntity(
          panelType = pt.name,
          canViewGamesAdmin = isSenior,
          canToggleGames = isOfficial,
          canEditGameConfig = isOfficial,
          canGrantGameRewards = isOfficial,
          canModerateRoomGames = isSenior || pt == PanelType.ADMIN
        )
      } else null
    }
    if (missing.isNotEmpty()) dao.insertGamePanelPermissions(missing)
  }

  // =========================================================================
  // Session Lifecycle & Interactive Mechanics
  // =========================================================================
  suspend fun startGameSession(roomId: String, gameId: String): Result<RoomGameSessionEntity> =
    withContext(Dispatchers.IO) {
      ensureDefaultsSeeded()
      val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      val room = database.roomDao().getRoomById(roomId) ?: return@withContext Result.failure(IllegalArgumentException("Room not found"))
      val settings = dao.getGameSettings() ?: GameSystemSettingsEntity()
      if (!settings.isGamesMasterEnabled) {
        return@withContext Result.failure(IllegalStateException("Room games are currently disabled platform-wide by Official."))
      }
      if (!room.areGamesEnabled) {
        return@withContext Result.failure(IllegalStateException("The room owner has disabled games for this room."))
      }
      val game = dao.getGameById(gameId) ?: return@withContext Result.failure(IllegalArgumentException("Game not found"))
      if (!game.isEnabledByOfficial) {
        return@withContext Result.failure(IllegalStateException("${game.name} is temporarily disabled by Official."))
      }

      val isGreedyCat = game.gameId == GreedyCatEngine.GAME_ID
      if (isGreedyCat && !game.isAvailableInVoiceRoom) {
        return@withContext Result.failure(IllegalStateException("${game.name} is currently disabled for voice rooms."))
      }
      val entryFee = if (isGreedyCat || game.isFreePlay) 0L else game.entryCostCoins.coerceAtLeast(0L)
      if (entryFee > 0L) {
        chargeEntryFee(actor, roomId, game, entryFee).getOrElse { return@withContext Result.failure(it) }
      }

      val team = "A"
      val initialPlayers = listOf(
        GamePlayerEntry(
          userId = actor.id,
          livoId = actor.livoId,
          name = actor.nickname,
          avatar = actor.avatarUrl,
          team = team,
          score = 0,
          selection = ""
        )
      )
      val initialBoard = buildInitialBoard(game.gameId, actor.id)
      val now = System.currentTimeMillis()
      val session = RoomGameSessionEntity(
        sessionId = "game_${UUID.randomUUID().toString().replace("-", "").take(12)}",
        roomId = roomId,
        gameId = game.gameId,
        gameName = game.name,
        hostUserId = actor.id,
        hostUserName = actor.nickname,
        status = "ACTIVE",
        playersJson = encodePlayers(initialPlayers),
        boardStateJson = initialBoard.toString(),
        entryCostCoins = entryFee,
        rewardPoolCoins = entryFee,
        roundNumber = 1,
        startedAt = now,
        updatedAt = now
      )
      dao.upsertSession(session)
      cloudWriters()?.syncGameSession(session)

      val startText = if (isGreedyCat) {
        "🐱 ${actor.nickname} started Greedy Cat!"
      } else {
        "${game.iconEmoji} ${actor.nickname} started ${game.name}! Open Games to join!"
      }
      val startMsg = RoomMessageEntity(
        roomId = roomId,
        senderId = actor.id,
        senderName = actor.nickname,
        senderAvatar = actor.avatarUrl,
        senderLivoId = actor.livoId,
        messageType = "SYSTEM",
        content = startText
      )
      database.roomDao().insertRoomMessage(startMsg)
      cloudWriters()?.sendRoomMessage(startMsg)
      if (isGreedyCat) {
        onGreedyCatStarted(roomId, session.sessionId)
      }
      Result.success(session)
    }

  suspend fun joinSession(sessionId: String, preferredTeam: String? = null): Result<RoomGameSessionEntity> =
    withContext(Dispatchers.IO) {
      val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      val session = dao.getSessionById(sessionId) ?: return@withContext Result.failure(IllegalArgumentException("Game session not found"))
      if (session.status !in listOf("WAITING", "ACTIVE")) {
        return@withContext Result.failure(IllegalStateException("This game session has already finished."))
      }
      val players = decodePlayers(session.playersJson).toMutableList()
      if (players.any { it.userId == actor.id }) return@withContext Result.success(session)

      val game = dao.getGameById(session.gameId)
      val maxPlayers = game?.maxPlayers ?: 8
      if (players.size >= maxPlayers) {
        return@withContext Result.failure(IllegalStateException("Game lobby is full ($maxPlayers players)."))
      }

      if (session.entryCostCoins > 0L && game != null) {
        chargeEntryFee(actor, session.roomId, game, session.entryCostCoins).getOrElse {
          return@withContext Result.failure(it)
        }
      }

      val assignedTeam = preferredTeam ?: if (players.count { it.team == "A" } <= players.count { it.team == "B" }) "A" else "B"
      players.add(
        GamePlayerEntry(
          userId = actor.id,
          livoId = actor.livoId,
          name = actor.nickname,
          avatar = actor.avatarUrl,
          team = assignedTeam
        )
      )

      val board = JSONObject(session.boardStateJson.ifBlank { "{}" })
      if (session.gameId == "tic_tac_toe" && board.optString("playerO").isBlank() && board.optString("playerX") != actor.id) {
        board.put("playerO", actor.id)
      }
      if (session.gameId == "ludo_party") {
        val posObj = board.optJSONObject("positions") ?: JSONObject()
        if (!posObj.has(actor.id)) posObj.put(actor.id, 0)
        board.put("positions", posObj)
      }

      val updated = session.copy(
        playersJson = encodePlayers(players),
        boardStateJson = board.toString(),
        rewardPoolCoins = session.rewardPoolCoins + session.entryCostCoins,
        updatedAt = System.currentTimeMillis()
      )
      dao.upsertSession(updated)
      cloudWriters()?.syncGameSession(updated)
      Result.success(updated)
    }

  suspend fun performGameAction(sessionId: String, actionType: String, value: String = ""): Result<RoomGameSessionEntity> =
    withContext(Dispatchers.IO) {
      val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      var session = dao.getSessionById(sessionId) ?: return@withContext Result.failure(IllegalArgumentException("Session not found"))
      if (session.status == "COMPLETED" || session.status == "CANCELLED") {
        return@withContext Result.success(session)
      }

      // Auto-join player on first interaction if slot is free
      var players = decodePlayers(session.playersJson).toMutableList()
      if (players.none { it.userId == actor.id } && actionType != "CANCEL") {
        val joined = joinSession(sessionId).getOrElse { return@withContext Result.failure(it) }
        session = joined
        players = decodePlayers(session.playersJson).toMutableList()
      }

      val board = JSONObject(session.boardStateJson.ifBlank { "{}" })
      val now = System.currentTimeMillis()
      var shouldFinalize = false
      var winners = emptyList<GamePlayerEntry>()
      var summary = ""

      when (actionType) {
        "CANCEL" -> {
          val cancelled = session.copy(status = "CANCELLED", endedAt = now, updatedAt = now, winnerSummary = "Cancelled by ${actor.nickname}")
          dao.upsertSession(cancelled)
          cloudWriters()?.syncGameSession(cancelled)
          return@withContext Result.success(cancelled)
        }
        "LUCKY_PICK" -> {
          val num = value.toIntOrNull()?.coerceIn(1, 20) ?: 1
          players = players.map { if (it.userId == actor.id) it.copy(selection = num.toString()) else it }.toMutableList()
          board.put("lastPicker", actor.nickname)
        }
        "LUCKY_DRAW" -> {
          val winningNumber = Random.nextInt(1, 21)
          board.put("winningNumber", winningNumber)
          val picked = players.filter { it.selection.toIntOrNull() != null }
          val exact = picked.filter { it.selection.toIntOrNull() == winningNumber }
          winners = if (exact.isNotEmpty()) {
            exact
          } else {
            val closest = picked.minByOrNull { kotlin.math.abs((it.selection.toIntOrNull() ?: 99) - winningNumber) }
            listOfNotNull(closest)
          }
          players = players.map { p ->
            val diff = kotlin.math.abs((p.selection.toIntOrNull() ?: 99) - winningNumber)
            p.copy(score = (20 - diff).coerceAtLeast(0))
          }.toMutableList()
          shouldFinalize = true
          summary = "Winning Number: #$winningNumber • ${winners.joinToString { it.name }.ifBlank { "No picks" }}"
        }
        "DICE_ROLL" -> {
          val d1 = Random.nextInt(1, 7)
          val d2 = Random.nextInt(1, 7)
          val total = d1 + d2
          players = players.map {
            if (it.userId == actor.id) it.copy(score = total, selection = "$d1 + $d2 = $total") else it
          }.toMutableList()
          board.put("lastRollText", "${actor.nickname} rolled 🎲 $d1 + $d2 = $total")
        }
        "FINISH_GAME" -> {
          winners = resolveTopScorers(players)
          shouldFinalize = true
          summary = if (winners.isNotEmpty()) "${winners.first().name} wins with ${winners.first().score} pts!" else "Round completed"
        }
        "SPIN_WHEEL" -> {
          val sectors = listOf("1x" to 100, "2x" to 200, "3x" to 300, "5x" to 500, "JACKPOT" to 800, "BONUS" to 150)
          val idx = Random.nextInt(sectors.size)
          val (label, pts) = sectors[idx]
          board.put("sectorIndex", idx)
          board.put("sectorLabel", label)
          board.put("lastSpinner", actor.nickname)
          players = players.map {
            if (it.userId == actor.id) it.copy(score = maxOf(it.score, pts), selection = label) else it
          }.toMutableList()
          if (value == "SOLO_RESOLVE" || players.size == 1) {
            winners = listOfNotNull(players.firstOrNull { it.userId == actor.id })
            shouldFinalize = true
            summary = "${actor.nickname} landed on Cosmic $label!"
          }
        }
        "QUIZ_ANSWER" -> {
          val optIdx = value.toIntOrNull() ?: 0
          val qIdx = board.optInt("questionIndex", 0) % quizQuestions.size
          val q = quizQuestions[qIdx]
          val isCorrect = optIdx == q.correctIndex
          players = players.map {
            if (it.userId == actor.id) {
              it.copy(
                score = it.score + if (isCorrect) 100 else 0,
                selection = q.options.getOrElse(optIdx) { "" } + if (isCorrect) " ✓" else " ✗"
              )
            } else it
          }.toMutableList()
          val nextIdx = (qIdx + 1) % quizQuestions.size
          board.put("questionIndex", nextIdx)
          board.put("roundsAnswered", board.optInt("roundsAnswered", 0) + 1)
          board.put("lastAnswerFeedback", "${actor.nickname}: ${if (isCorrect) "Correct (+100)" else "Wrong"}")
          if (board.optInt("roundsAnswered", 0) >= 3) {
            winners = resolveTopScorers(players)
            shouldFinalize = true
            summary = "Quiz Champion: ${winners.firstOrNull()?.name ?: actor.nickname}!"
          }
        }
        "TTT_MOVE" -> {
          val cell = value.toIntOrNull()?.coerceIn(0, 8) ?: 0
          val cells = board.optString("cells", "---------").toCharArray()
          if (cells.size == 9 && cells[cell] == '-') {
            val playerX = board.optString("playerX")
            val playerO = board.optString("playerO")
            val turn = board.optString("turn", "X")
            val actorSymbol = when (actor.id) {
              playerX -> 'X'
              playerO -> 'O'
              else -> if (turn == "X") 'X' else 'O'
            }
            if (actorSymbol.toString() == turn || playerO.isBlank()) {
              cells[cell] = if (turn == "X") 'X' else 'O'
              board.put("cells", String(cells))
              val winChar = detectTicTacToeWinner(cells)
              if (winChar != null) {
                val winnerUid = if (winChar == 'X') playerX else playerO.ifBlank { actor.id }
                winners = players.filter { it.userId == winnerUid }
                players = players.map { if (it.userId == winnerUid) it.copy(score = 1) else it }.toMutableList()
                shouldFinalize = true
                summary = "${winners.firstOrNull()?.name ?: actor.nickname} ($winChar) wins Tic-Tac-Toe!"
              } else if (!cells.contains('-')) {
                winners = players
                shouldFinalize = true
                summary = "Tic-Tac-Toe Draw!"
              } else {
                board.put("turn", if (turn == "X") "O" else "X")
              }
            }
          }
        }
        "LUDO_ROLL" -> {
          val die = Random.nextInt(1, 7)
          val posObj = board.optJSONObject("positions") ?: JSONObject()
          val currentPos = posObj.optInt(actor.id, 0)
          val nextPos = (currentPos + die).coerceAtMost(24)
          posObj.put(actor.id, nextPos)
          board.put("positions", posObj)
          board.put("lastLudoMove", "${actor.nickname} rolled 🎲 $die → Tile $nextPos/24")
          players = players.map {
            if (it.userId == actor.id) it.copy(score = nextPos, selection = "Tile $nextPos") else it
          }.toMutableList()
          if (nextPos >= 24) {
            winners = listOfNotNull(players.firstOrNull { it.userId == actor.id })
            shouldFinalize = true
            summary = "♟️ ${actor.nickname} crossed Finish Tile 24!"
          }
        }
        "TEAM_BOOST" -> {
          val boost = Random.nextInt(10, 31)
          players = players.map {
            if (it.userId == actor.id) it.copy(score = it.score + boost, selection = "+$boost power") else it
          }.toMutableList()
          val scoreA = players.filter { it.team == "A" }.sumOf { it.score }
          val scoreB = players.filter { it.team == "B" }.sumOf { it.score }
          board.put("teamAScore", scoreA)
          board.put("teamBScore", scoreB)
          board.put("lastBoost", "${actor.nickname} boosted Team ${players.firstOrNull { it.userId == actor.id }?.team ?: "A"} (+$boost)")
          if (scoreA >= 150 || scoreB >= 150) {
            val winTeam = if (scoreA >= scoreB) "A" else "B"
            winners = players.filter { it.team == winTeam }
            shouldFinalize = true
            summary = "⚔️ Team $winTeam wins ($scoreA vs $scoreB)!"
          }
        }
        "GREEDY_ROOM_SCORE" -> {
          val scoreVal = value.substringBefore("|").toIntOrNull()?.coerceIn(0, GreedyCatEngine.MAX_MATCH_SCORE) ?: 0
          val roundLabel = value.substringAfter("|", "").ifBlank { "${scoreVal} pts" }
          players = players.map {
            if (it.userId == actor.id) it.copy(score = maxOf(it.score, scoreVal), selection = roundLabel) else it
          }.toMutableList()
          board.put("lastLeader", "${actor.nickname}: $scoreVal pts")
        }
        "GREEDY_ROOM_FINISH" -> {
          val scoreVal = value.toIntOrNull()?.coerceIn(0, GreedyCatEngine.MAX_MATCH_SCORE)
          if (scoreVal != null) {
            players = players.map {
              if (it.userId == actor.id) it.copy(score = maxOf(it.score, scoreVal), selection = "$scoreVal pts") else it
            }.toMutableList()
          }
          winners = resolveTopScorers(players)
          shouldFinalize = true
          summary = if (winners.isNotEmpty()) {
            "🐱 ${winners.first().name} leads Greedy Cat with ${winners.first().score} pts!"
          } else {
            "🐱 Greedy Cat round completed!"
          }
        }
      }

      var updated = session.copy(
        playersJson = encodePlayers(players),
        boardStateJson = board.toString(),
        roundNumber = session.roundNumber + 1,
        updatedAt = now
      )

      if (shouldFinalize) {
        updated = finalizeAndDistributeRewards(updated, players, winners, summary)
      } else {
        dao.upsertSession(updated)
        cloudWriters()?.syncGameSession(updated)
      }
      Result.success(updated)
    }

  private suspend fun finalizeAndDistributeRewards(
    session: RoomGameSessionEntity,
    players: List<GamePlayerEntry>,
    winners: List<GamePlayerEntry>,
    summary: String
  ): RoomGameSessionEntity {
    val now = System.currentTimeMillis()
    val game = dao.getGameById(session.gameId)
    val settings = dao.getGameSettings() ?: GameSystemSettingsEntity()
    val room = database.roomDao().getRoomById(session.roomId)

    var distributedCoinsTotal = 0L
    val alreadyRewarded = session.rewardsDistributed
    if (!alreadyRewarded && settings.isRewardsEnabled && (game?.rewardEnabled != false) && winners.isNotEmpty()) {
      val perWinnerCoins = ((session.rewardPoolCoins / winners.size.coerceAtLeast(1)) +
        (game?.rewardCoinsPerWin ?: 200L)).coerceAtMost(settings.maxDailyRewardCoinsPerUser)

      winners.forEach { w ->
        val idempotencyTx = "TX-GAME-${session.sessionId}-${w.userId}"
        if (database.walletDao().getTransactionById(idempotencyTx) == null && perWinnerCoins > 0L) {
          val wallet = database.walletDao().getWallet(w.userId) ?: CoinWalletEntity(userId = w.userId)
          val newBalance = wallet.balance + perWinnerCoins
          val updatedWallet = wallet.copy(balance = newBalance, updatedAt = now)
          database.walletDao().insertOrUpdateWallet(updatedWallet)
          val tx = CoinTransactionEntity(
            transactionId = idempotencyTx,
            userId = w.userId,
            amount = perWinnerCoins,
            balanceBefore = wallet.balance,
            balanceAfter = newBalance,
            type = "REWARD",
            referenceId = session.sessionId,
            description = "Won ${session.gameName}: +$perWinnerCoins Coins",
            timestamp = now
          )
          database.walletDao().insertTransaction(tx)
          cloudWriters()?.syncWallet(updatedWallet)
          cloudWriters()?.syncCoinTransaction(tx)
          distributedCoinsTotal += perWinnerCoins
          onUserMutated(w.userId)
        }
      }
    }

    val finalized = session.copy(
      status = "COMPLETED",
      winnerIdsCsv = winners.joinToString(",") { it.userId },
      winnerSummary = summary,
      rewardsDistributed = true,
      endedAt = now,
      updatedAt = now
    )
    dao.upsertSession(finalized)
    cloudWriters()?.syncGameSession(finalized)

    val topWinner = winners.firstOrNull()
    val history = GameHistoryEntity(
      sessionId = finalized.sessionId,
      roomId = finalized.roomId,
      roomTitle = room?.title ?: "Voice Room",
      gameId = finalized.gameId,
      gameName = finalized.gameName,
      participantIdsCsv = players.joinToString(",") { it.userId },
      winnerId = topWinner?.userId ?: "",
      winnerName = winners.joinToString(", ") { it.name }.ifBlank { "All Players" },
      rewardCoinsAwarded = distributedCoinsTotal,
      summaryText = summary,
      timestamp = now
    )
    dao.insertHistory(history)
    cloudWriters()?.syncGameHistory(history)

    val resultMsg = RoomMessageEntity(
      roomId = finalized.roomId,
      senderId = finalized.hostUserId,
      senderName = "MILO Games",
      messageType = "SYSTEM",
      content = "🏆 ${finalized.gameName}: $summary" +
        if (distributedCoinsTotal > 0L) " (+$distributedCoinsTotal Coins awarded)" else ""
    )
    database.roomDao().insertRoomMessage(resultMsg)
    cloudWriters()?.sendRoomMessage(resultMsg)
    return finalized
  }

  private suspend fun chargeEntryFee(
    actor: UserEntity,
    roomId: String,
    game: RoomGameCatalogEntity,
    fee: Long
  ): Result<Unit> {
    val wallet = database.walletDao().getWallet(actor.id)
      ?: return Result.failure(IllegalStateException("Wallet not found"))
    if (wallet.balance < fee) {
      return Result.failure(IllegalStateException("Insufficient Coins for ${game.name} entry ($fee required)."))
    }
    val now = System.currentTimeMillis()
    val newBal = wallet.balance - fee
    val updated = wallet.copy(balance = newBal, totalSpent = wallet.totalSpent + fee, updatedAt = now)
    database.walletDao().insertOrUpdateWallet(updated)
    val tx = CoinTransactionEntity(
      transactionId = "TX-GAME-ENTRY-${UUID.randomUUID().toString().take(12)}",
      userId = actor.id,
      amount = -fee,
      balanceBefore = wallet.balance,
      balanceAfter = newBal,
      type = "GAME_ENTRY",
      referenceId = roomId,
      description = "Joined ${game.name} (-$fee Coins)",
      timestamp = now
    )
    database.walletDao().insertTransaction(tx)
    cloudWriters()?.syncWallet(updated)
    cloudWriters()?.syncCoinTransaction(tx)
    onUserMutated(actor.id)
    return Result.success(Unit)
  }

  // =========================================================================
  // Official Admin & Room Owner Controls
  // =========================================================================
  suspend fun officialUpdateSettings(settings: GameSystemSettingsEntity): Result<GameSystemSettingsEntity> =
    withContext(Dispatchers.IO) {
      val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      if (actor.role != UserRole.OFFICIAL && !actor.isSuperOfficialAdmin()) {
        return@withContext Result.failure(IllegalStateException("Only Official Owner can update global game settings."))
      }
      val updated = settings.copy(updatedBy = actor.nickname, updatedAt = System.currentTimeMillis())
      dao.upsertGameSettings(updated)
      cloudWriters()?.syncGameSettings(updated)
      Result.success(updated)
    }

  suspend fun officialUpdateGameConfig(game: RoomGameCatalogEntity): Result<RoomGameCatalogEntity> =
    withContext(Dispatchers.IO) {
      val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      if (actor.role != UserRole.OFFICIAL && !actor.isSuperOfficialAdmin()) {
        return@withContext Result.failure(IllegalStateException("Only Official Owner can configure room games."))
      }
      val safeGame = if (game.gameId == GreedyCatEngine.GAME_ID) {
        game.copy(isFreePlay = true, entryCostCoins = 0L, rewardCoinsPerWin = 0L, updatedAt = System.currentTimeMillis())
      } else {
        game.copy(updatedAt = System.currentTimeMillis())
      }
      dao.upsertGame(safeGame)
      cloudWriters()?.syncRoomGameConfig(safeGame)
      Result.success(safeGame)
    }

  suspend fun officialCreateGame(game: RoomGameCatalogEntity): Result<RoomGameCatalogEntity> =
    withContext(Dispatchers.IO) {
      val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      if (actor.role != UserRole.OFFICIAL && !actor.isSuperOfficialAdmin()) {
        return@withContext Result.failure(IllegalStateException("Only Official Admin can add new games."))
      }
      val cleanId = game.gameId.trim().lowercase().replace(Regex("[^a-z0-9_]+"), "_").ifBlank {
        "game_${UUID.randomUUID().toString().replace("-", "").take(8)}"
      }
      val clean = game.copy(
        gameId = cleanId,
        name = game.name.trim().ifBlank { "MILO Mini Game" },
        isFreePlay = true,
        entryCostCoins = 0L,
        rewardCoinsPerWin = 0L,
        updatedAt = System.currentTimeMillis()
      )
      dao.upsertGame(clean)
      cloudWriters()?.syncRoomGameConfig(clean)
      Result.success(clean)
    }

  suspend fun officialDeleteGame(gameId: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      if (actor.role != UserRole.OFFICIAL && !actor.isSuperOfficialAdmin()) {
        return@withContext Result.failure(IllegalStateException("Only Official Admin can delete games."))
      }
      if (gameId == GreedyCatEngine.GAME_ID) {
        return@withContext Result.failure(IllegalStateException("Core Greedy Cat game can be disabled, not deleted."))
      }
      dao.deleteGame(gameId)
      cloudWriters()?.deleteRoomGameConfig(gameId)
      Result.success(Unit)
    }

  suspend fun officialUpdatePanelPermission(perm: GamePanelPermissionEntity): Result<GamePanelPermissionEntity> =
    withContext(Dispatchers.IO) {
      val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      if (actor.role != UserRole.OFFICIAL && !actor.isSuperOfficialAdmin()) {
        return@withContext Result.failure(IllegalStateException("Only Official Owner can edit Game Panel permissions."))
      }
      val updated = perm.copy(updatedBy = actor.nickname, updatedAt = System.currentTimeMillis())
      dao.upsertGamePanelPermission(updated)
      cloudWriters()?.syncGamePanelPermission(updated)
      Result.success(updated)
    }

  suspend fun setRoomGamesEnabled(roomId: String, enabled: Boolean): Result<RoomEntity> =
    withContext(Dispatchers.IO) {
      val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      val room = database.roomDao().getRoomById(roomId) ?: return@withContext Result.failure(IllegalArgumentException("Room not found"))
      if (room.ownerId != actor.id && actor.role != UserRole.OFFICIAL && actor.role != UserRole.SUPER_ADMIN && !actor.isSuperOfficialAdmin()) {
        return@withContext Result.failure(IllegalStateException("Only Room Owner or Official can toggle games in this room."))
      }
      val updated = room.copy(areGamesEnabled = enabled)
      database.roomDao().updateRoom(updated)
      cloudWriters()?.updateRoomFields(updated.id, mapOf("areGamesEnabled" to enabled))
      Result.success(updated)
    }

  // =========================================================================
  // JSON Board & Player Codecs
  // =========================================================================
  private fun buildInitialBoard(gameId: String, hostId: String): JSONObject {
    return JSONObject().apply {
      when (gameId) {
        GreedyCatEngine.GAME_ID -> {
          val seedFoods = GreedyCatFood.entries.shuffled().take(2).joinToString(",") { it.id }
          put("targetFoods", seedFoods)
          put("roundTarget", 1)
          put("lastLeader", "Match started!")
        }
        "tic_tac_toe" -> {
          put("cells", "---------")
          put("turn", "X")
          put("playerX", hostId)
          put("playerO", "")
        }
        "quiz_arena" -> {
          put("questionIndex", Random.nextInt(quizQuestions.size))
          put("roundsAnswered", 0)
        }
        "ludo_party" -> {
          put("positions", JSONObject().apply { put(hostId, 0) })
        }
        "team_challenge" -> {
          put("teamAScore", 0)
          put("teamBScore", 0)
        }
      }
    }
  }

  private fun detectTicTacToeWinner(c: CharArray): Char? {
    val lines = arrayOf(
      intArrayOf(0, 1, 2), intArrayOf(3, 4, 5), intArrayOf(6, 7, 8),
      intArrayOf(0, 3, 6), intArrayOf(1, 4, 7), intArrayOf(2, 5, 8),
      intArrayOf(0, 4, 8), intArrayOf(2, 4, 6)
    )
    lines.forEach { (a, b, d) ->
      if (c[a] != '-' && c[a] == c[b] && c[b] == c[d]) return c[a]
    }
    return null
  }

  private fun resolveTopScorers(players: List<GamePlayerEntry>): List<GamePlayerEntry> {
    if (players.isEmpty()) return emptyList()
    val best = players.maxOf { it.score }
    return players.filter { it.score == best }
  }

  fun decodePlayers(json: String): List<GamePlayerEntry> {
    if (json.isBlank() || json == "[]") return emptyList()
    return runCatching {
      val arr = JSONArray(json)
      (0 until arr.length()).mapNotNull { i ->
        val obj = arr.optJSONObject(i) ?: return@mapNotNull null
        GamePlayerEntry(
          userId = obj.optString("userId"),
          livoId = obj.optLong("livoId"),
          name = obj.optString("name", "Player"),
          avatar = obj.optString("avatar"),
          team = obj.optString("team", "A"),
          score = obj.optInt("score", 0),
          selection = obj.optString("selection")
        )
      }
    }.getOrDefault(emptyList())
  }

  private fun encodePlayers(players: List<GamePlayerEntry>): String {
    val arr = JSONArray()
    players.forEach { p ->
      arr.put(
        JSONObject().apply {
          put("userId", p.userId)
          put("livoId", p.livoId)
          put("name", p.name)
          put("avatar", p.avatar)
          put("team", p.team)
          put("score", p.score)
          put("selection", p.selection)
        }
      )
    }
    return arr.toString()
  }
}
