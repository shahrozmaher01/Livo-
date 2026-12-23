package com.example

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.audio.VoiceEngine
import com.example.data.gaming.*
import com.example.data.local.LivoDatabase
import com.example.data.repository.LivoRepository
import com.example.ui.screens.gaming.CasinoGamesHubScreen
import com.example.ui.screens.gaming.DragonTigerScreen
import com.example.ui.screens.gaming.LivoGamingHubScreen
import com.example.ui.screens.gaming.TeenPattiScreen
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class LivoGamingAppTest {

  @get:Rule
  val composeRule = createComposeRule()

  private lateinit var ctx: Context

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    LivoGamingStore.get(ctx, "test_gaming_user").resetDemoAccount()
  }

  @Test
  fun testDragonTigerRulesAndPayouts() {
    val aceSpades = PlayingCard(CardRank.ACE, CardSuit.SPADES)
    val kingHearts = PlayingCard(CardRank.KING, CardSuit.HEARTS)
    val sevenClubs = PlayingCard(CardRank.SEVEN, CardSuit.CLUBS)
    val sevenDiamonds = PlayingCard(CardRank.SEVEN, CardSuit.DIAMONDS)

    // Ace is lowest (1), King is highest (13)
    assertEquals(DragonTigerBet.TIGER, evaluateDragonTiger(aceSpades, kingHearts))
    assertEquals(DragonTigerBet.DRAGON, evaluateDragonTiger(kingHearts, aceSpades))
    assertEquals(DragonTigerBet.TIE, evaluateDragonTiger(sevenClubs, sevenDiamonds))

    // Payouts
    assertEquals(2_000L, calculateDragonTigerPayout(DragonTigerBet.DRAGON, 1_000L, DragonTigerBet.DRAGON))
    assertEquals(0L, calculateDragonTigerPayout(DragonTigerBet.TIGER, 1_000L, DragonTigerBet.DRAGON))
    assertEquals(9_000L, calculateDragonTigerPayout(DragonTigerBet.TIE, 1_000L, DragonTigerBet.TIE))
    assertEquals(500L, calculateDragonTigerPayout(DragonTigerBet.DRAGON, 1_000L, DragonTigerBet.TIE))
  }

  @Test
  fun testTeenPattiHandRankings() {
    val trail = evaluateTeenPattiHand(
      listOf(
        PlayingCard(CardRank.THREE, CardSuit.SPADES),
        PlayingCard(CardRank.THREE, CardSuit.HEARTS),
        PlayingCard(CardRank.THREE, CardSuit.CLUBS)
      )
    )
    val pureSeqAKQ = evaluateTeenPattiHand(
      listOf(
        PlayingCard(CardRank.ACE, CardSuit.HEARTS),
        PlayingCard(CardRank.KING, CardSuit.HEARTS),
        PlayingCard(CardRank.QUEEN, CardSuit.HEARTS)
      )
    )
    val seqA23 = evaluateTeenPattiHand(
      listOf(
        PlayingCard(CardRank.ACE, CardSuit.SPADES),
        PlayingCard(CardRank.TWO, CardSuit.CLUBS),
        PlayingCard(CardRank.THREE, CardSuit.DIAMONDS)
      )
    )
    val seqKQJ = evaluateTeenPattiHand(
      listOf(
        PlayingCard(CardRank.KING, CardSuit.SPADES),
        PlayingCard(CardRank.QUEEN, CardSuit.CLUBS),
        PlayingCard(CardRank.JACK, CardSuit.DIAMONDS)
      )
    )
    val color = evaluateTeenPattiHand(
      listOf(
        PlayingCard(CardRank.ACE, CardSuit.DIAMONDS),
        PlayingCard(CardRank.NINE, CardSuit.DIAMONDS),
        PlayingCard(CardRank.FOUR, CardSuit.DIAMONDS)
      )
    )
    val pair = evaluateTeenPattiHand(
      listOf(
        PlayingCard(CardRank.ACE, CardSuit.SPADES),
        PlayingCard(CardRank.ACE, CardSuit.HEARTS),
        PlayingCard(CardRank.TWO, CardSuit.CLUBS)
      )
    )
    val highCard = evaluateTeenPattiHand(
      listOf(
        PlayingCard(CardRank.KING, CardSuit.SPADES),
        PlayingCard(CardRank.TEN, CardSuit.HEARTS),
        PlayingCard(CardRank.THREE, CardSuit.CLUBS)
      )
    )

    assertEquals(TeenPattiHandRank.TRAIL, trail.rank)
    assertEquals(TeenPattiHandRank.PURE_SEQUENCE, pureSeqAKQ.rank)
    assertEquals(TeenPattiHandRank.SEQUENCE, seqA23.rank)
    assertEquals(TeenPattiHandRank.SEQUENCE, seqKQJ.rank)
    assertEquals(TeenPattiHandRank.COLOR, color.rank)
    assertEquals(TeenPattiHandRank.PAIR, pair.rank)
    assertEquals(TeenPattiHandRank.HIGH_CARD, highCard.rank)

    assertTrue(trail > pureSeqAKQ)
    assertTrue(pureSeqAKQ > seqA23)
    assertTrue(seqA23 > seqKQJ) // Standard Indian Teen Patti: A-2-3 beats K-Q-J
    assertTrue(seqKQJ > color)
    assertTrue(color > pair)
    assertTrue(pair > highCard)
  }

  @Test
  fun testBlackjackRouletteSlotsAndWheelRules() {
    // Blackjack
    val bj = listOf(PlayingCard(CardRank.ACE, CardSuit.SPADES), PlayingCard(CardRank.KING, CardSuit.HEARTS))
    assertEquals(21, evaluateBlackjackTotal(bj))
    assertTrue(isBlackjack(bj))

    val softAce = listOf(
      PlayingCard(CardRank.ACE, CardSuit.SPADES),
      PlayingCard(CardRank.NINE, CardSuit.CLUBS),
      PlayingCard(CardRank.FIVE, CardSuit.HEARTS)
    )
    assertEquals(15, evaluateBlackjackTotal(softAce))
    assertFalse(isBlackjack(softAce))

    // Roulette
    assertTrue(RouletteRules.isRed(1))
    assertTrue(RouletteRules.isBlack(2))
    assertFalse(RouletteRules.isRed(0))
    assertFalse(RouletteRules.isBlack(0))
    assertEquals(2_000L, RouletteRules.calculatePayout(RouletteRules.BetType.RED, null, 1_000L, 1))
    assertEquals(0L, RouletteRules.calculatePayout(RouletteRules.BetType.RED, null, 1_000L, 2))
    assertEquals(36_000L, RouletteRules.calculatePayout(RouletteRules.BetType.ZERO, null, 1_000L, 0))
    assertEquals(36_000L, RouletteRules.calculatePayout(RouletteRules.BetType.SINGLE, 7, 1_000L, 7))
    assertEquals(3_000L, RouletteRules.calculatePayout(RouletteRules.BetType.DOZEN_2, null, 1_000L, 18))

    // Slot Machine
    val (tripleWin, tripleMsg) = evaluateSlotCenterPayline(
      listOf(SlotSymbol.CROWN, SlotSymbol.CROWN, SlotSymbol.CROWN),
      1_000L
    )
    assertEquals(15_000L, tripleWin)
    assertTrue(tripleMsg.contains("JACKPOT"))

    val (pairWin, _) = evaluateSlotCenterPayline(
      listOf(SlotSymbol.BELL, SlotSymbol.BELL, SlotSymbol.CHERRY),
      1_000L
    )
    assertEquals(1_500L, pairWin)

    // Lucky Wheel bounds
    val rng = Random(42)
    repeat(20) {
      val idx = LuckyWheelRules.pickSectorIndex(rng)
      assertTrue(idx in LuckyWheelRules.SECTORS.indices)
    }
  }

  @Test
  fun testLivoGamingStoreWalletBonusAndLeaderboard() {
    val store = LivoGamingStore.get(ctx, "test_gaming_user")
    assertEquals(50_000L, store.state.value.balance)

    assertTrue(store.placeBet("Dragon Tiger", 5_000L, "Dragon"))
    assertEquals(45_000L, store.state.value.balance)
    assertFalse(store.placeBet("Dragon Tiger", 999_999L, "Too big"))

    store.creditWin("Dragon Tiger", 10_000L, "Dragon Win")
    store.recordGameResult("Dragon Tiger", 5_000L, 10_000L, "K♠ vs 4♥ • DRAGON")
    assertEquals(55_000L, store.state.value.balance)
    assertEquals(1, store.state.value.totalWins)
    assertEquals(1, store.state.value.totalGamesPlayed)

    val bonusRes = store.claimDailyBonus()
    assertTrue(bonusRes.isSuccess)
    assertEquals(2_000L, bonusRes.getOrThrow())
    assertEquals(57_000L, store.state.value.balance)
    assertTrue(store.claimDailyBonus().isFailure) // cooldown enforced

    val ticketRes = store.submitSupportTicket("Coins Question", "How do demo coins reset?")
    assertTrue(ticketRes.isSuccess)
    assertEquals(1, store.state.value.supportTickets.size)

    val board = store.buildLeaderboard("Royal Tester")
    assertTrue(board.any { it.isCurrentPlayer && it.name == "Royal Tester" && it.coins == 57_000L })

    store.resetDemoAccount()
    assertEquals(50_000L, store.state.value.balance)
  }

  @Test
  fun testGamingHubDragonTigerTeenPattiAndCasinoSuiteRender() {
    val db = Room.inMemoryDatabaseBuilder(ctx, LivoDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    val repo = LivoRepository(ctx, db, VoiceEngine(ctx))
    try {
      runBlocking {
        var attempts = 0
        while (!repo.roomsInitialized.value && attempts < 60) {
          kotlinx.coroutines.delay(25)
          attempts++
        }
        repo.loginWithGoogle("gamer@livo.test", "Royal Gamer", "")
      }

      // 1. Gaming Home Hub with 3 game cards & 5 tabs
      composeRule.setContent {
        MaterialTheme {
          LivoGamingHubScreen(
            repository = repo,
            onOpenDragonTiger = {},
            onOpenTeenPatti = {},
            onOpenCasinoHub = {},
            onBackToSocialHome = {}
          )
        }
      }
      composeRule.onNodeWithText("DRAGON TIGER", useUnmergedTree = true).assertExists()
      composeRule.onNodeWithText("TEEN PATTI", useUnmergedTree = true).assertExists()
      composeRule.onNodeWithText("CASINO GAMES", useUnmergedTree = true).assertExists()
      composeRule.onNodeWithTag("gaming_nav_home").assertExists()
      composeRule.onNodeWithTag("gaming_nav_leaderboard").assertExists()
      composeRule.onNodeWithTag("gaming_nav_wallet").assertExists()
      composeRule.onNodeWithTag("gaming_nav_support").assertExists()
      composeRule.onNodeWithTag("gaming_nav_profile").assertExists()

      // Switch to Wallet tab
      composeRule.onNodeWithTag("gaming_nav_wallet").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithText("Available Virtual Coins", useUnmergedTree = true).assertExists()
    } finally {
      runCatching { db.close() }
    }
  }

  @Test
  fun testDragonTigerScreenRendersAndPlayable() {
    composeRule.setContent {
      MaterialTheme {
        DragonTigerScreen(userId = "test_gaming_user", onBackClick = {})
      }
    }
    composeRule.onNodeWithTag("dt_bet_dragon").assertExists()
    composeRule.onNodeWithTag("dt_bet_tie").assertExists()
    composeRule.onNodeWithTag("dt_bet_tiger").assertExists()
    composeRule.onNodeWithTag("dt_start_button").assertExists()
  }

  @Test
  fun testTeenPattiScreenRendersAndDeals() {
    composeRule.setContent {
      MaterialTheme {
        TeenPattiScreen(userId = "test_gaming_user", onBackClick = {})
      }
    }
    composeRule.onNodeWithTag("tp_deal_button").assertExists().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("tp_see_cards_button").assertExists()
    composeRule.onNodeWithTag("tp_call_button").assertExists()
    composeRule.onNodeWithTag("tp_raise_button").assertExists()
    composeRule.onNodeWithTag("tp_fold_button").assertExists()
    composeRule.onNodeWithTag("tp_show_button").assertExists()
  }

  @Test
  fun testCasinoSuiteHubRendersFourMiniGames() {
    composeRule.setContent {
      MaterialTheme {
        CasinoGamesHubScreen(userId = "test_gaming_user", onBackClick = {})
      }
    }
    composeRule.onNodeWithTag("casino_tile_slots").assertExists()
    composeRule.onNodeWithTag("casino_tile_wheel").assertExists()
    composeRule.onNodeWithTag("casino_tile_roulette").assertExists()
    composeRule.onNodeWithTag("casino_tile_blackjack").assertExists()

    composeRule.onNodeWithTag("casino_tile_blackjack").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("blackjack_deal_button").assertExists()
  }
}
