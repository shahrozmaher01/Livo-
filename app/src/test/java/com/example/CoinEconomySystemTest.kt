package com.example

import com.example.data.model.CoinEconomyRules
import com.example.data.model.CoinProfitRecordEntity
import com.example.data.model.LuckyGiftTransactionEntity
import com.example.data.repository.CoinEconomyEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import kotlin.math.roundToLong

class CoinEconomySystemTest {

  @Test
  fun profitPercentages_matchSpecification() {
    val (gamePct, gameProfit) = CoinEconomyRules.calculateOfficialProfit(CoinEconomyRules.SOURCE_GAME, 10_000L)
    assertEquals(10, gamePct)
    assertEquals(1_000L, gameProfit)

    val (luckyPct, luckyProfit) = CoinEconomyRules.calculateOfficialProfit(CoinEconomyRules.SOURCE_LUCKY_GIFT, 50_000L)
    assertEquals(10, luckyPct)
    assertEquals(5_000L, luckyProfit)

    // Exchange profit: 30% of the configured exchange fee (1000 exchanged, 300 fee -> 90 profit, 700 user received)
    val diamondsExchanged = 1_000L
    val configuredFee = 300L
    val userReceived = diamondsExchanged - configuredFee
    val (exPct, exProfit) = CoinEconomyRules.calculateOfficialProfit(CoinEconomyRules.SOURCE_EXCHANGE, configuredFee)
    assertEquals(30, exPct)
    assertEquals(90L, exProfit)
    assertEquals(700L, userReceived)

    val (vipPct, vipProfit) = CoinEconomyRules.calculateOfficialProfit(CoinEconomyRules.SOURCE_VIP, 2_000_000L)
    assertEquals(100, vipPct)
    assertEquals(2_000_000L, vipProfit)

    val (storePct, storeProfit) = CoinEconomyRules.calculateOfficialProfit(CoinEconomyRules.SOURCE_STORE, 150_000L)
    assertEquals(100, storePct)
    assertEquals(150_000L, storeProfit)
  }

  @Test
  fun wealthAndCharmProgression_matchesExactCumulativeThresholds() {
    // Lv.1 starts at 0
    assertEquals(0L, CoinEconomyRules.cumulativeCoinsForLevel(1))
    // Lv 2-9: +1M each
    assertEquals(1_000_000L, CoinEconomyRules.cumulativeCoinsForLevel(2))
    assertEquals(8_000_000L, CoinEconomyRules.cumulativeCoinsForLevel(9))
    // Lv 10-19: +2M each
    assertEquals(10_000_000L, CoinEconomyRules.cumulativeCoinsForLevel(10))
    assertEquals(28_000_000L, CoinEconomyRules.cumulativeCoinsForLevel(19))
    // Lv 20-29: +5M each
    assertEquals(33_000_000L, CoinEconomyRules.cumulativeCoinsForLevel(20))
    assertEquals(78_000_000L, CoinEconomyRules.cumulativeCoinsForLevel(29))
    // Lv 30-39: +10M each
    assertEquals(88_000_000L, CoinEconomyRules.cumulativeCoinsForLevel(30))
    // Lv 40-49: +20M each
    assertEquals(198_000_000L, CoinEconomyRules.cumulativeCoinsForLevel(40))
    // Lv 50-59: +50M each
    assertEquals(428_000_000L, CoinEconomyRules.cumulativeCoinsForLevel(50))
    // Lv 60-69: +100M each
    assertEquals(978_000_000L, CoinEconomyRules.cumulativeCoinsForLevel(60))
    // Lv 70-79: +200M each
    assertEquals(2_078_000_000L, CoinEconomyRules.cumulativeCoinsForLevel(70))
    // Lv 80-89: +500M each
    assertEquals(4_378_000_000L, CoinEconomyRules.cumulativeCoinsForLevel(80))
    // Lv 90-99: +1000M each
    assertEquals(9_878_000_000L, CoinEconomyRules.cumulativeCoinsForLevel(90))
    // Lv 100: +5000M
    assertEquals(23_878_000_000L, CoinEconomyRules.cumulativeCoinsForLevel(100))

    assertEquals(1, CoinEconomyRules.levelForCumulativeCoins(0L))
    assertEquals(1, CoinEconomyRules.levelForCumulativeCoins(999_999L))
    assertEquals(2, CoinEconomyRules.levelForCumulativeCoins(1_000_000L))
    assertEquals(10, CoinEconomyRules.levelForCumulativeCoins(10_000_000L))
    assertEquals(100, CoinEconomyRules.levelForCumulativeCoins(23_878_000_000L))
  }

  @Test
  fun cpAndRocketAndVipPricing_matchExactValues() {
    // CP Levels
    assertEquals(1_000_000L, CoinEconomyRules.CP_LEVEL_THRESHOLDS[1])
    assertEquals(20_000_000L, CoinEconomyRules.CP_LEVEL_THRESHOLDS[2])
    assertEquals(50_000_000L, CoinEconomyRules.CP_LEVEL_THRESHOLDS[3])

    // Rocket Targets
    assertEquals(10_000_000L, CoinEconomyRules.ROCKET_LEVEL_TARGETS[1])
    assertEquals(20_000_000L, CoinEconomyRules.ROCKET_LEVEL_TARGETS[2])
    assertEquals(50_000_000L, CoinEconomyRules.ROCKET_LEVEL_TARGETS[3])
    assertEquals(100_000_000L, CoinEconomyRules.ROCKET_LEVEL_TARGETS[4])
    assertEquals(200_000_000L, CoinEconomyRules.ROCKET_LEVEL_TARGETS[5])
    assertEquals(500_000_000L, CoinEconomyRules.ROCKET_LEVEL_TARGETS[6])
    assertEquals(1_000_000_000L, CoinEconomyRules.ROCKET_LEVEL_TARGETS[7])

    // VIP 7-Day Base Prices
    assertEquals(500_000L, CoinEconomyRules.vipPriceFor(1, 7))
    assertEquals(1_000_000L, CoinEconomyRules.vipPriceFor(2, 7))
    assertEquals(2_000_000L, CoinEconomyRules.vipPriceFor(3, 7))
    assertEquals(3_000_000L, CoinEconomyRules.vipPriceFor(4, 7))
    assertEquals(4_000_000L, CoinEconomyRules.vipPriceFor(5, 7))
    assertEquals(5_000_000L, CoinEconomyRules.vipPriceFor(6, 7))
    assertEquals(7_000_000L, CoinEconomyRules.vipPriceFor(7, 7))

    // Proportional duration pricing for 30, 90, 180, 365 days
    assertEquals((500_000.0 * 30.0 / 7.0).roundToLong(), CoinEconomyRules.vipPriceFor(1, 30))
    assertEquals((2_000_000.0 * 90.0 / 7.0).roundToLong(), CoinEconomyRules.vipPriceFor(3, 90))
    assertEquals((5_000_000.0 * 180.0 / 7.0).roundToLong(), CoinEconomyRules.vipPriceFor(6, 180))
    assertEquals((7_000_000.0 * 365.0 / 7.0).roundToLong(), CoinEconomyRules.vipPriceFor(7, 365))
  }

  @Test
  fun dashboardSummary_excludesPendingCancelledAndNetsRefunds() {
    val nowCal = Calendar.getInstance().apply {
      set(2026, Calendar.JUNE, 15, 12, 0, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val now = nowCal.timeInMillis
    val yesterday = now - 86_400_000L

    val records = listOf(
      CoinProfitRecordEntity(
        sourceTxId = "tx_game_1", userId = "u1", profitSource = CoinEconomyRules.SOURCE_GAME,
        itemCategory = "GAME", itemName = "Tiger Dragon",
        originalTransactionAmount = 10_000L, eligibleFeeAmount = 10_000L,
        profitPercentage = 10, officialProfitAmount = 1_000L,
        status = CoinEconomyRules.STATUS_CONFIRMED, timestamp = now
      ),
      CoinProfitRecordEntity(
        sourceTxId = "tx_lucky_1", userId = "u1", profitSource = CoinEconomyRules.SOURCE_LUCKY_GIFT,
        itemCategory = "LUCKY_GIFT", itemName = "Blue Eyes",
        originalTransactionAmount = 20_000L, eligibleFeeAmount = 20_000L,
        profitPercentage = 10, officialProfitAmount = 2_000L,
        status = CoinEconomyRules.STATUS_CONFIRMED, timestamp = yesterday
      ),
      CoinProfitRecordEntity(
        sourceTxId = "tx_ex_1", userId = "u2", profitSource = CoinEconomyRules.SOURCE_EXCHANGE,
        itemCategory = "EXCHANGE", itemName = "Exchange",
        originalTransactionAmount = 1_000L, eligibleFeeAmount = 300L,
        profitPercentage = 30, officialProfitAmount = 90L,
        status = CoinEconomyRules.STATUS_CONFIRMED, timestamp = now
      ),
      CoinProfitRecordEntity(
        sourceTxId = "tx_vip_1", userId = "u2", profitSource = CoinEconomyRules.SOURCE_VIP,
        itemCategory = CoinEconomyRules.CAT_VIP, itemName = "VIP 1",
        originalTransactionAmount = 500_000L, eligibleFeeAmount = 500_000L,
        profitPercentage = 100, officialProfitAmount = 500_000L,
        status = CoinEconomyRules.STATUS_CONFIRMED, timestamp = now
      ),
      CoinProfitRecordEntity(
        sourceTxId = "tx_store_frame", userId = "u3", profitSource = CoinEconomyRules.SOURCE_STORE,
        itemCategory = CoinEconomyRules.CAT_FRAME, itemName = "Gold Frame",
        originalTransactionAmount = 50_000L, eligibleFeeAmount = 50_000L,
        profitPercentage = 100, officialProfitAmount = 50_000L,
        status = CoinEconomyRules.STATUS_CONFIRMED, timestamp = now
      ),
      // Refunded + reversal pair must net to 0
      CoinProfitRecordEntity(
        sourceTxId = "tx_game_refunded", userId = "u1", profitSource = CoinEconomyRules.SOURCE_GAME,
        itemCategory = "GAME", itemName = "Fruit Wheel",
        originalTransactionAmount = 5_000L, eligibleFeeAmount = 5_000L,
        profitPercentage = 10, officialProfitAmount = 500L,
        status = CoinEconomyRules.STATUS_REFUNDED, timestamp = now
      ),
      CoinProfitRecordEntity(
        sourceTxId = "REV-tx_game_refunded", userId = "u1", profitSource = CoinEconomyRules.SOURCE_GAME,
        itemCategory = "GAME", itemName = "Fruit Wheel (Refund Reversal)",
        originalTransactionAmount = -5_000L, eligibleFeeAmount = -5_000L,
        profitPercentage = 10, officialProfitAmount = -500L,
        status = CoinEconomyRules.STATUS_REVERSED, isReversal = true, timestamp = now
      ),
      // Pending & Cancelled must be completely excluded
      CoinProfitRecordEntity(
        sourceTxId = "tx_pending", userId = "u4", profitSource = CoinEconomyRules.SOURCE_VIP,
        itemCategory = CoinEconomyRules.CAT_VIP, itemName = "VIP 7",
        originalTransactionAmount = 7_000_000L, eligibleFeeAmount = 7_000_000L,
        profitPercentage = 100, officialProfitAmount = 7_000_000L,
        status = CoinEconomyRules.STATUS_PENDING, timestamp = now
      ),
      CoinProfitRecordEntity(
        sourceTxId = "tx_cancelled", userId = "u4", profitSource = CoinEconomyRules.SOURCE_STORE,
        itemCategory = CoinEconomyRules.CAT_RIDE, itemName = "Dragon Ride",
        originalTransactionAmount = 999_999L, eligibleFeeAmount = 999_999L,
        profitPercentage = 100, officialProfitAmount = 999_999L,
        status = CoinEconomyRules.STATUS_CANCELLED, timestamp = now
      )
    )

    val summary = CoinEconomyEngine.computeDashboardSummary(records, nowMillis = now)
    assertEquals(1_000L, summary.gameProfit)
    assertEquals(2_000L, summary.luckyGiftProfit)
    assertEquals(90L, summary.exchangeProfit)
    assertEquals(500_000L, summary.vipProfit)
    assertEquals(50_000L, summary.storeProfit)
    assertEquals(50_000L, summary.storeByCategory[CoinEconomyRules.CAT_FRAME])
    assertEquals(553_090L, summary.lifetimeProfit)
    assertEquals(551_090L, summary.todayProfit)
    assertEquals(2_000L, summary.yesterdayProfit)
  }

  @Test
  fun luckyGiftAnalytics_countsConfiguredMultipliersOnly() {
    val now = System.currentTimeMillis()
    val txs = listOf(
      LuckyGiftTransactionEntity(
        sourceTxId = "lg_1", senderUserId = "u1", receiverUserId = "u2",
        giftId = "g1", giftName = "Blue Eyes", totalCoinsSpent = 1_000L,
        multiplier = 20, rewardCoins = 20_000L, officialProfitCoins = 100L,
        status = CoinEconomyRules.STATUS_CONFIRMED, timestamp = now
      ),
      LuckyGiftTransactionEntity(
        sourceTxId = "lg_2", senderUserId = "u1", receiverUserId = "u2",
        giftId = "g1", giftName = "Blue Eyes", totalCoinsSpent = 2_000L,
        multiplier = 500, rewardCoins = 1_000_000L, officialProfitCoins = 200L,
        status = CoinEconomyRules.STATUS_CONFIRMED, timestamp = now
      ),
      LuckyGiftTransactionEntity(
        sourceTxId = "lg_3", senderUserId = "u1", receiverUserId = "u2",
        giftId = "g1", giftName = "Blue Eyes", totalCoinsSpent = 500L,
        multiplier = 0, rewardCoins = 0L, officialProfitCoins = 50L,
        status = CoinEconomyRules.STATUS_CONFIRMED, timestamp = now
      ),
      // Refunded should not be counted
      LuckyGiftTransactionEntity(
        sourceTxId = "lg_4", senderUserId = "u1", receiverUserId = "u2",
        giftId = "g1", giftName = "Blue Eyes", totalCoinsSpent = 10_000L,
        multiplier = 100, rewardCoins = 1_000_000L, officialProfitCoins = 1_000L,
        status = CoinEconomyRules.STATUS_REFUNDED, timestamp = now
      )
    )

    val analytics = CoinEconomyEngine.computeLuckyGiftAnalytics(txs, nowMillis = now)
    assertEquals(3, analytics.totalTransactions)
    assertEquals(3_500L, analytics.totalGiftRevenueCoins)
    assertEquals(350L, analytics.totalOfficialProfitCoins)
    assertEquals(1_020_000L, analytics.totalRewardsPaidCoins)
    assertEquals(1, analytics.multiplierCounts[20])
    assertEquals(0, analytics.multiplierCounts[50])
    assertEquals(0, analytics.multiplierCounts[100])
    assertEquals(1, analytics.multiplierCounts[500])
    assertTrue(CoinEconomyRules.LUCKY_GIFT_MULTIPLIERS == listOf(20, 50, 100, 500))
  }
}
