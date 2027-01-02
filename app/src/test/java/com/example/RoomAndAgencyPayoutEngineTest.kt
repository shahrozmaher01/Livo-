package com.example

import com.example.data.model.CoinEconomyRules
import com.example.data.model.CoinProfitRecordEntity
import com.example.data.repository.CoinEconomyEngine
import com.example.data.repository.RoomAndAgencyPayoutEngine
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class RoomAndAgencyPayoutEngineTest {

  @Test
  fun agencyMemberGiftSplit_exactTenPercentOwnerNinetyPercentMember() {
    val (owner1, member1) = RoomAndAgencyPayoutEngine.calculateAgencyMemberGiftSplit(1_000L)
    assertEquals(100L, owner1)
    assertEquals(900L, member1)

    val (owner2, member2) = RoomAndAgencyPayoutEngine.calculateAgencyMemberGiftSplit(1_000_000L)
    assertEquals(100_000L, owner2)
    assertEquals(900_000L, member2)

    val (ownerSmall, memberSmall) = RoomAndAgencyPayoutEngine.calculateAgencyMemberGiftSplit(5L)
    assertEquals(0L, ownerSmall)
    assertEquals(5L, memberSmall)
  }

  @Test
  fun dailyAgencyAndWeeklyRoomPayouts_exactTwoAndOnePercent() {
    assertEquals(2_000L, RoomAndAgencyPayoutEngine.calculateAgencyDailyPayout(100_000L))
    assertEquals(20_000L, RoomAndAgencyPayoutEngine.calculateAgencyDailyPayout(1_000_000L))
    assertEquals(0L, RoomAndAgencyPayoutEngine.calculateAgencyDailyPayout(0L))

    assertEquals(1_000L, RoomAndAgencyPayoutEngine.calculateRoomWeeklyPayout(100_000L))
    assertEquals(100_000L, RoomAndAgencyPayoutEngine.calculateRoomWeeklyPayout(10_000_000L))
    assertEquals(0L, RoomAndAgencyPayoutEngine.calculateRoomWeeklyPayout(-500L))
  }

  @Test
  fun saturdayMidnightWeekBoundary_closesExactlyAtSundayZeroZero() {
    val utc = TimeZone.getTimeZone("UTC")

    // Saturday 2027-01-02 23:59:00 UTC -> next cutoff is Sunday 2027-01-03 00:00:00 UTC
    val satLate = Calendar.getInstance(utc).apply {
      set(2027, Calendar.JANUARY, 2, 23, 59, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val expectedSundayMidnight = Calendar.getInstance(utc).apply {
      set(2027, Calendar.JANUARY, 3, 0, 0, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    assertEquals(expectedSundayMidnight, RoomAndAgencyPayoutEngine.nextSaturdayMidnightMillis(satLate, utc))

    // 1 minute later (Sunday 2027-01-03 00:01:00 UTC) -> start of new week is Sunday 2027-01-03 00:00:00 UTC
    val sunEarly = expectedSundayMidnight + 60_000L
    assertEquals(expectedSundayMidnight, RoomAndAgencyPayoutEngine.startOfWeekSundayMidnightMillis(sunEarly, utc))
  }

  @Test
  fun officialProfitDashboardSummary_deductsAgencyAndRoomPayoutsFromNetProfit() {
    val now = System.currentTimeMillis()
    val records = listOf(
      CoinProfitRecordEntity(
        profitId = "p1",
        sourceTxId = "tx1",
        userId = "u1",
        profitSource = CoinEconomyRules.SOURCE_GAME,
        originalTransactionAmount = 1_000_000L,
        profitPercentage = 10,
        officialProfitAmount = 100_000L,
        status = CoinEconomyRules.STATUS_CONFIRMED,
        timestamp = now
      ),
      CoinProfitRecordEntity(
        profitId = "p2",
        sourceTxId = "tx2",
        userId = "agOwner",
        profitSource = CoinEconomyRules.SOURCE_AGENCY_PAYOUT,
        originalTransactionAmount = 100_000L,
        profitPercentage = 2,
        officialProfitAmount = -2_000L,
        status = CoinEconomyRules.STATUS_CONFIRMED,
        isReversal = true,
        timestamp = now
      ),
      CoinProfitRecordEntity(
        profitId = "p3",
        sourceTxId = "tx3",
        userId = "roomOwner",
        profitSource = CoinEconomyRules.SOURCE_ROOM_PAYOUT,
        originalTransactionAmount = 100_000L,
        profitPercentage = 1,
        officialProfitAmount = -1_000L,
        status = CoinEconomyRules.STATUS_CONFIRMED,
        isReversal = true,
        timestamp = now
      )
    )

    val summary = CoinEconomyEngine.computeDashboardSummary(records, now)
    assertEquals(100_000L, summary.gameProfit)
    assertEquals(2_000L, summary.agencyDailyPayoutDeductions)
    assertEquals(1_000L, summary.roomWeeklyPayoutDeductions)
    assertEquals(97_000L, summary.lifetimeProfit)
    assertEquals(97_000L, summary.todayProfit)
  }
}
