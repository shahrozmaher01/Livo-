package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.audio.VoiceEngine
import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.repository.GreedyCatEngine
import com.example.data.repository.LivoRepository
import com.example.ui.screens.games.GreedyCatLobbyScreen
import com.example.ui.screens.games.GreedyCatPlayableView
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class GreedyCatGameSystemTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var database: LivoDatabase
  private lateinit var voiceEngine: VoiceEngine
  private lateinit var repository: LivoRepository
  private lateinit var officialUser: UserEntity
  private lateinit var playerOne: UserEntity
  private lateinit var playerTwo: UserEntity

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    database = Room.inMemoryDatabaseBuilder(context, LivoDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    voiceEngine = VoiceEngine(context)
    repository = LivoRepository(context, database, voiceEngine)

    runBlocking {
      var attempts = 0
      while (!repository.roomsInitialized.value && attempts < 60) {
        delay(25)
        attempts++
      }
      officialUser = UserEntity(
        id = "uid_official_10001001",
        livoId = SUPER_OFFICIAL_ADMIN_LIVO_ID,
        email = "official10001001@livo.app",
        nickname = "Super Official Master",
        avatarUrl = "",
        role = UserRole.OFFICIAL,
        isVerified = true,
        profileCompleted = true,
        level = 100
      )
      playerOne = UserEntity(
        id = "uid_player_1",
        livoId = 10005501L,
        email = "p1@livo.test",
        nickname = "MochiCat",
        avatarUrl = "",
        role = UserRole.USER,
        profileCompleted = true,
        level = 4,
        isOnline = true
      )
      playerTwo = UserEntity(
        id = "uid_player_2",
        livoId = 10005502L,
        email = "p2@livo.test",
        nickname = "LunaVoice",
        avatarUrl = "",
        role = UserRole.USER,
        profileCompleted = true,
        level = 6,
        isOnline = true
      )
      database.userDao().insertUser(officialUser)
      database.userDao().insertUser(playerOne)
      database.userDao().insertUser(playerTwo)
      database.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = officialUser.id, balance = 50_000L))
      database.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = playerOne.id, balance = 12_345L, diamondBalance = 90L))
      database.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = playerTwo.id, balance = 8_000L, diamondBalance = 40L))
      repository.switchAccount(playerOne.id)
      repository.gamesEngine.ensureDefaultsSeeded()
      repository.greedyCat.ensureDefaultsSeeded()
    }
  }

  @After
  fun tearDown() {
    runBlocking { repository.leaveCurrentRoomSuspending() }
    repository.shutdown()
    Thread.sleep(80)
    database.close()
  }

  @Test
  fun testZeroGamblingDefaultsAndWalletPreservation() {
    runBlocking {
      val catalog = repository.greedyCat.observeCatalogConfig().first()
      assertNotNull("Greedy Cat catalog entry must be seeded", catalog)
      assertTrue("Greedy Cat must always be free play", catalog!!.isFreePlay)
      assertEquals("Entry cost must be 0 (no wagering)", 0L, catalog.entryCostCoins)
      assertEquals("Win coin reward must be 0 (no gambling payout)", 0L, catalog.rewardCoinsPerWin)
      assertTrue(catalog.isAvailableInLobby)
      assertTrue(catalog.isAvailableInVoiceRoom)

      val beforeWallet = database.walletDao().getWallet(playerOne.id)!!
      val result = repository.greedyCat.submitCompletedMatch(
        idempotencyKey = "gc_wallet_check_1",
        sessionId = "sess_w_1",
        roomId = "",
        totalScore = 1650,
        roundsCleared = 5,
        hitsCount = 8,
        attemptsCount = 8,
        maxCombo = 5,
        roundSummaryText = "All 5 rounds cleared"
      ).getOrThrow()

      val afterWallet = database.walletDao().getWallet(playerOne.id)!!
      assertEquals("Coins balance must remain unchanged", beforeWallet.balance, afterWallet.balance)
      assertEquals("Diamonds balance must remain unchanged", beforeWallet.diamondBalance, afterWallet.diamondBalance)
      assertTrue("Casual play grants non-monetary XP", result.xpAwarded > 0L)
    }
  }

  @Test
  fun testSkillBasedRoundEvaluationAndScoring() {
    // 1. Exact order match with combo and spin boost
    val targets = listOf(GreedyCatFood.STRAWBERRY, GreedyCatFood.SUSHI_FISH)
    val exactEval = repository.greedyCat.evaluateRound(
      roundNumber = 2,
      targetFoods = targets,
      selectedFoods = targets,
      secondsRemaining = 12,
      totalRoundSeconds = 20,
      previousCombo = 2,
      wheelBonusMultiplier = 2
    )
    assertTrue(exactEval.isSuccess)
    assertTrue(exactEval.isExactOrder)
    assertTrue(exactEval.isBonusDish)
    assertTrue(exactEval.comboBonus > 0)
    assertTrue(exactEval.speedBonus > 0)
    assertTrue(exactEval.multiplierBonus > 0)
    assertEquals(
      exactEval.basePoints + exactEval.comboBonus + exactEval.speedBonus + exactEval.multiplierBonus + (80 * 2),
      exactEval.totalRoundPoints
    )

    // 2. Partial match without wrong picks
    val partialEval = repository.greedyCat.evaluateRound(
      roundNumber = 2,
      targetFoods = targets,
      selectedFoods = listOf(GreedyCatFood.STRAWBERRY),
      secondsRemaining = 10,
      totalRoundSeconds = 20,
      previousCombo = 1
    )
    assertFalse(partialEval.isSuccess)
    assertEquals(55, partialEval.totalRoundPoints)

    // 3. Wrong pick yields 0 points
    val wrongEval = repository.greedyCat.evaluateRound(
      roundNumber = 2,
      targetFoods = targets,
      selectedFoods = listOf(GreedyCatFood.PIZZA),
      secondsRemaining = 10,
      totalRoundSeconds = 20,
      previousCombo = 1
    )
    assertFalse(wrongEval.isSuccess)
    assertEquals(0, wrongEval.totalRoundPoints)
  }

  @Test
  fun testIdempotencyAchievementsAndMultiPeriodLeaderboards() = runBlocking {
    val first = repository.greedyCat.submitCompletedMatch(
      idempotencyKey = "idem_match_01",
      sessionId = "s_01",
      roomId = "",
      totalScore = 1750,
      roundsCleared = 5,
      hitsCount = 9,
      attemptsCount = 9,
      maxCombo = 4,
      roundSummaryText = "Purr-fect run"
    ).getOrThrow()

    assertEquals(1, first.updatedStats.gamesPlayed)
    assertTrue("First Feast + Purr-fect Chef + Speedy Paws should unlock", first.newlyUnlockedAchievements.size >= 3)

    // Duplicate retry with same idempotencyKey must NOT double count gamesPlayed or points
    val duplicate = repository.greedyCat.submitCompletedMatch(
      idempotencyKey = "idem_match_01",
      sessionId = "s_01",
      roomId = "",
      totalScore = 1750,
      roundsCleared = 5,
      hitsCount = 9,
      attemptsCount = 9,
      maxCombo = 4,
      roundSummaryText = "Duplicate retry"
    ).getOrThrow()
    assertEquals(1, duplicate.updatedStats.gamesPlayed)
    assertEquals(first.updatedStats.totalPoints, duplicate.updatedStats.totalPoints)

    // Player Two plays and scores lower -> verify ranking order across all 4 periods
    repository.switchAccount(playerTwo.id)
    repository.greedyCat.submitCompletedMatch(
      idempotencyKey = "idem_p2_match_01",
      sessionId = "s_p2_01",
      roomId = "",
      totalScore = 920,
      roundsCleared = 3,
      hitsCount = 5,
      attemptsCount = 7,
      maxCombo = 2,
      roundSummaryText = "Nice round"
    ).getOrThrow()

    GreedyCatRankingPeriod.entries.forEach { period ->
      val board = repository.greedyCat.observeLeaderboard(period).first()
      assertEquals("Leaderboard for $period must contain both real players", 2, board.size)
      assertEquals(playerOne.id, board[0].userId)
      assertEquals(1, board[0].rank)
      assertEquals(playerTwo.id, board[1].userId)
      assertEquals(2, board[1].rank)
    }
  }

  @Test
  fun testSessionRecoveryLifecycle() = runBlocking {
    val run = GreedyCatActiveRunEntity(
      runId = "gc_run_recover_1",
      userId = playerOne.id,
      roomId = GreedyCatEngine.SOLO_ROOM_KEY,
      currentRound = 3,
      totalRounds = 5,
      totalScore = 840,
      comboStreak = 2,
      maxCombo = 2,
      hitsCount = 4,
      attemptsCount = 4,
      targetFoodsCsv = "STRAWBERRY,MILK",
      selectedFoodsCsv = "STRAWBERRY",
      roundSecondsRemaining = 14
    )
    repository.greedyCat.saveActiveRun(run)

    val loaded = repository.greedyCat.getRecoverableRun(playerOne.id)
    assertNotNull(loaded)
    assertEquals(3, loaded!!.currentRound)
    assertEquals(840, loaded.totalScore)

    repository.greedyCat.clearActiveRun(run.runId, playerOne.id)
    assertNull(repository.greedyCat.getRecoverableRun(playerOne.id))
  }

  @Test
  fun testVoiceRoomIntegrationPreservesVoiceAndMicState() {
    runBlocking {
      val room = repository.createRoom(
        title = "Greedy Cat Party Room",
        category = RoomCategory.GAMING,
        coverUrl = "",
        backgroundUrl = "",
        announcement = "Come play Greedy Cat!",
        seatCount = 8
      )
      assertTrue("Should join created voice room", repository.currentRoom.value?.id == room.id)
      voiceEngine.setMuted(false)
      assertFalse("Mic starts unmuted before opening game", voiceEngine.isMuted.value)

      val session = repository.gamesEngine.startGameSession(room.id, GreedyCatEngine.GAME_ID).getOrThrow()
      assertEquals(GreedyCatEngine.GAME_ID, session.gameId)
      assertEquals(0L, session.entryCostCoins)

      composeTestRule.setContent {
        MyApplicationTheme {
          GreedyCatPlayableView(
            repository = repository,
            room = room,
            roomSessionId = session.sessionId,
            onClose = {}
          )
        }
      }
      composeTestRule.waitForIdle()

      // Voice room HUD controls visible, mic stays unmuted, room connection intact
      composeTestRule.onNodeWithTag("greedy_cat_overlay_mic_toggle").assertIsDisplayed()
      composeTestRule.onNodeWithTag("greedy_cat_return_to_room_button").assertIsDisplayed()
      composeTestRule.onNodeWithTag("greedy_cat_sfx_toggle").performClick()
      composeTestRule.onNodeWithTag("greedy_cat_music_toggle").performClick()
      composeTestRule.waitForIdle()

      assertFalse("Opening & interacting with Greedy Cat must NEVER mute or reset mic", voiceEngine.isMuted.value)
      assertEquals("Voice room must stay active during gameplay", room.id, repository.currentRoom.value?.id)
    }
  }

  @Test
  fun testLobbyUiDisplaysStatsAndRankings() {
    runBlocking {
      repository.greedyCat.submitCompletedMatch(
        idempotencyKey = "idem_lobby_ui_1",
        sessionId = "s_lobby_1",
        roomId = "",
        totalScore = 1400,
        roundsCleared = 4,
        hitsCount = 7,
        attemptsCount = 8,
        maxCombo = 3,
        roundSummaryText = "Lobby showcase"
      ).getOrThrow()

      composeTestRule.setContent {
        MyApplicationTheme {
          GreedyCatLobbyScreen(
            repository = repository,
            onStartPlay = {},
            onBackClick = {}
          )
        }
      }
      composeTestRule.waitForIdle()

      composeTestRule.onNodeWithTag("greedy_cat_lobby_play_button").assertIsDisplayed()
      composeTestRule.onAllNodesWithText("Greedy Cat")[0].assertIsDisplayed()
      composeTestRule.onNodeWithText("Personal Game Statistics").performScrollTo().assertIsDisplayed()
      composeTestRule.onNodeWithTag("greedy_cat_rank_tab_WEEKLY").performScrollTo().performClick()
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithText("MochiCat").performScrollTo().assertIsDisplayed()
      Unit
    }
  }

  @Test
  fun testOfficialAdminGameAndAchievementControl() = runBlocking {
    // Non-official user cannot create games or achievements
    repository.switchAccount(playerOne.id)
    val unauthGame = repository.gamesEngine.officialCreateGame(
      RoomGameCatalogEntity(
        gameId = "unauth_game",
        name = "Hack Game",
        description = "Nope",
        category = "POPULAR",
        iconEmoji = "🚫"
      )
    )
    assertTrue(unauthGame.isFailure)

    val unauthAch = repository.greedyCat.officialUpsertAchievement(
      GreedyCatAchievementEntity(
        achievementId = "unauth_ach",
        title = "Nope",
        description = "Nope"
      )
    )
    assertTrue(unauthAch.isFailure)

    // Super Official Admin (10001001) succeeds
    repository.switchAccount(officialUser.id)
    val createdGame = repository.gamesEngine.officialCreateGame(
      RoomGameCatalogEntity(
        gameId = "cat_bingo",
        name = "Cat Bingo",
        description = "Casual cat bingo fun",
        category = "POPULAR",
        iconEmoji = "🐾",
        isAvailableInLobby = true,
        isAvailableInVoiceRoom = true
      )
    ).getOrThrow()
    assertTrue(createdGame.isFreePlay)
    assertEquals(0L, createdGame.entryCostCoins)

    val customAch = repository.greedyCat.officialUpsertAchievement(
      GreedyCatAchievementEntity(
        achievementId = "gc_admin_crown",
        title = "Official Cat Friend",
        description = "Clear 10 rounds",
        iconEmoji = "🌟",
        targetType = GreedyCatAchievementTarget.ROUNDS_CLEARED.name,
        targetValue = 10,
        freeRewardLabel = "Star Whiskers Badge",
        freeRewardPoints = 200
      )
    ).getOrThrow()
    assertEquals("Official Cat Friend", customAch.title)

    // Core greedy_cat cannot be deleted, only custom games
    assertTrue(repository.gamesEngine.officialDeleteGame(GreedyCatEngine.GAME_ID).isFailure)
    assertTrue(repository.gamesEngine.officialDeleteGame(createdGame.gameId).isSuccess)
    assertTrue(repository.greedyCat.officialDeleteAchievement(customAch.achievementId).isSuccess)
  }
}
