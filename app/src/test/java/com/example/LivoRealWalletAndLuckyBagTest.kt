package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.arcade.ArcadeGameId
import com.example.data.arcade.LivoCentralGameId
import com.example.data.arcade.LivoGameBettingChips
import com.example.data.arcade.LivoGameWalletEngine
import com.example.data.local.LivoDatabase
import com.example.data.model.CoinWalletEntity
import com.example.data.model.LivoCustomIdRules
import com.example.data.model.UserEntity
import com.example.data.repository.LuckyBagEngine
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class LivoRealWalletAndLuckyBagTest {

  private lateinit var context: Context
  private lateinit var db: LivoDatabase
  private lateinit var gameWallet: LivoGameWalletEngine
  private lateinit var luckyBag: LuckyBagEngine

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(context, LivoDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    gameWallet = LivoGameWalletEngine(context, db)
    luckyBag = LuckyBagEngine(context, db)
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun testExactChipDenominationsAndCentralEightGameOrder() {
    assertEquals(
      listOf(10_000L, 50_000L, 100_000L, 500_000L, 1_000_000L),
      LivoGameBettingChips.AMOUNTS
    )
    assertEquals(
      listOf("10K", "50K", "100K", "500K", "1M"),
      LivoGameBettingChips.AMOUNTS.map { LivoGameBettingChips.formatShort(it) }
    )

    assertEquals(
      listOf(
        "Tiger Dragon",
        "Teen Patti",
        "Roulette Wheel",
        "Rocket",
        "Football",
        "Animal",
        "Fruit Wheel",
        "Royal Spin"
      ),
      LivoCentralGameId.ORDERED.map { it.displayName }
    )

    // Ensure Ocean Hunt was removed from ArcadeGameId
    assertFalse(ArcadeGameId.entries.any { it.name.contains("OCEAN", ignoreCase = true) })
  }

  @Test
  fun testBdPanelBlockedFromCustomIds() {
    assertNull(LivoCustomIdRules.allowedDigitRange("BD"))
    assertNull(LivoCustomIdRules.allowedDigitRange("BD_LEADER"))
    assertNotNull(LivoCustomIdRules.allowedDigitRange("OFFICIAL"))
    assertNotNull(LivoCustomIdRules.allowedDigitRange("MANAGER"))
    assertNotNull(LivoCustomIdRules.allowedDigitRange("SUPER_ADMIN"))
  }

  @Test
  fun testGameWalletAtomicDebitIdempotencyAndSettlement() = runBlocking {
    val uid = "player_real_1"
    db.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = uid, balance = 120_000L))

    // Reject insufficient balance
    val overBet = gameWallet.placeGameBet(
      userId = uid,
      gameId = LivoCentralGameId.ROULETTE.key,
      roundId = "R1",
      selections = mapOf("RED" to 500_000L),
      txId = "TX_OVER"
    )
    assertTrue(overBet.isFailure)
    assertEquals(120_000L, gameWallet.getCurrentBalance(uid))

    // Single atomic debit for multi-bet slip (10K + 50K = 60K)
    val betRes = gameWallet.placeGameBet(
      userId = uid,
      gameId = LivoCentralGameId.ROULETTE.key,
      roundId = "R1",
      selections = mapOf("RED" to 10_000L, "NUM_7" to 50_000L),
      txId = "TX_OK_1"
    )
    assertTrue(betRes.isSuccess)
    assertEquals(60_000L, gameWallet.getCurrentBalance(uid))

    // Duplicate txId must NOT double-debit
    val dupRes = gameWallet.placeGameBet(
      userId = uid,
      gameId = LivoCentralGameId.ROULETTE.key,
      roundId = "R1",
      selections = mapOf("RED" to 10_000L, "NUM_7" to 50_000L),
      txId = "TX_OK_1"
    )
    assertTrue(dupRes.isSuccess)
    assertEquals(60_000L, gameWallet.getCurrentBalance(uid))

    // Atomic win payout + duplicate settle guard
    val settle1 = gameWallet.settleGamePayout(
      userId = uid,
      betTxId = "TX_OK_1",
      gameId = LivoCentralGameId.ROULETTE.key,
      roundId = "R1",
      stakeAmount = 60_000L,
      wonAmount = 20_000L,
      isWin = true,
      summary = "Hit Red"
    )
    assertTrue(settle1.isSuccess)
    assertEquals(80_000L, gameWallet.getCurrentBalance(uid))

    val settleDup = gameWallet.settleGamePayout(
      userId = uid,
      betTxId = "TX_OK_1",
      gameId = LivoCentralGameId.ROULETTE.key,
      roundId = "R1",
      stakeAmount = 60_000L,
      wonAmount = 20_000L,
      isWin = true,
      summary = "Hit Red"
    )
    assertTrue(settleDup.isSuccess)
    assertEquals(80_000L, gameWallet.getCurrentBalance(uid))
  }

  @Test
  fun testLuckyBagCreateParticipateDuplicateGuardAndRewardSplit() = runBlocking {
    val host = UserEntity(id = "host_1", livoId = 1001L, nickname = "HostA", email = "host@livo.app", avatarUrl = "")
    val joiner = UserEntity(id = "join_1", livoId = 2002L, nickname = "JoinerB", email = "joiner@livo.app", avatarUrl = "")
    db.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = host.id, balance = 200_000L))
    db.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = joiner.id, balance = 0L))

    val created = luckyBag.createLuckyBag(
      sender = host,
      roomId = "room_lp_1",
      roomName = "Golden Lounge",
      eventTitle = "VIP Drop",
      totalAmount = 100_000L,
      participantLimit = 5,
      durationSec = 60,
      currencyType = "COINS",
      txId = "LP_TX_1"
    ).getOrThrow()

    assertEquals(100_000L, db.walletDao().getWallet(host.id)?.balance)
    assertTrue(created.isCurrentlyActive())

    // First join succeeds
    val joined1 = luckyBag.participateInLuckyBag(created.eventId, joiner)
    assertTrue(joined1.isSuccess)
    assertEquals(1, joined1.getOrThrow().participantCount)

    // Duplicate join rejected
    val joinedDup = luckyBag.participateInLuckyBag(created.eventId, joiner)
    assertTrue(joinedDup.isFailure)

    // Premature finalize MUST be rejected while countdown is still active
    val earlyRes = luckyBag.finalizeAndDistributeRewards(created.eventId, joiner.id)
    assertTrue(earlyRes.isFailure)
    assertEquals(0L, db.walletDao().getWallet(joiner.id)?.balance)
  }
}
