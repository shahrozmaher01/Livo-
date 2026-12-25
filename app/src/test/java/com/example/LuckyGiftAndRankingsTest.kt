package com.example

import com.example.data.model.CoupleRelationshipEntity
import com.example.data.model.GiftTransactionEntity
import com.example.data.model.UserEntity
import com.example.data.repository.CpRankingRepository
import com.example.data.repository.CpRankingSettings
import com.example.data.repository.GiftDisplayMode
import com.example.data.repository.LuckyGiftConfig
import com.example.data.repository.RankingSystemConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LuckyGiftAndRankingsTest {

  @Test
  fun luckyGiftConfig_defaultsAndNormalization_preserveManualCloseAndBounds() {
    val defaultCfg = LuckyGiftConfig.defaultFor("gift_lucky_1")
    assertEquals(GiftDisplayMode.FULL_SCREEN, defaultCfg.displayMode)
    assertTrue(defaultCfg.manualCloseRequired)
    assertFalse(defaultCfg.autoClose)
    assertTrue(defaultCfg.repeatSendEnabled)
    assertTrue(defaultCfg.showSenderBalance)

    val halfCfg = defaultCfg.copy(
      displayMode = GiftDisplayMode.HALF_SCREEN,
      minQty = 10,
      maxQty = 5,
      animationDurationMs = 500L,
      animationScale = 5.0f,
      autoClose = true,
      manualCloseRequired = true
    ).normalized()
    assertEquals(GiftDisplayMode.HALF_SCREEN, halfCfg.displayMode)
    assertEquals(10, halfCfg.minQty)
    assertEquals(10, halfCfg.maxQty)
    assertEquals(1000L, halfCfg.animationDurationMs)
    assertEquals(2.0f, halfCfg.animationScale, 0.001f)
    assertFalse("manualCloseRequired must disable autoClose", halfCfg.autoClose)
  }

  @Test
  fun luckyGiftConfig_jsonRoundTrip_preservesAllSettings() {
    val original = LuckyGiftConfig(
      giftId = "g1",
      displayMode = GiftDisplayMode.HALF_SCREEN,
      animationDurationMs = 6000L,
      animationScale = 1.25f,
      repeatSendEnabled = true,
      multiQtyEnabled = true,
      minQty = 1,
      maxQty = 99,
      manualCloseRequired = false,
      autoClose = true,
      showSenderBalance = true
    )
    val decoded = LuckyGiftConfig.fromJson(original.toJson())
    assertEquals(original.giftId, decoded.giftId)
    assertEquals(original.displayMode, decoded.displayMode)
    assertEquals(original.animationDurationMs, decoded.animationDurationMs)
    assertEquals(original.animationScale, decoded.animationScale, 0.001f)
    assertEquals(original.autoClose, decoded.autoClose)
    assertEquals(listOf(1, 10, 66, 99), decoded.allowedQuantities())
  }

  @Test
  fun rankingSystemConfig_jsonRoundTripAndResetHourClamp() {
    val cfg = RankingSystemConfig(
      wealthEnabled = true,
      charmEnabled = false,
      roomEnabled = true,
      dailyEnabled = true,
      weeklyEnabled = true,
      monthlyEnabled = false,
      resetUtcHour = 29
    ).normalized()
    assertEquals(23, cfg.resetUtcHour)
    val decoded = RankingSystemConfig.fromJson(cfg.toJson())
    assertTrue(decoded.wealthEnabled)
    assertFalse(decoded.charmEnabled)
    assertTrue(decoded.roomEnabled)
    assertFalse(decoded.monthlyEnabled)
    assertEquals(23, decoded.resetUtcHour)
  }

  @Test
  fun cpRanking_pairedDeduplicationExcludesEndedAndNonCompletedTransactions() {
    val nowMs = 1_760_000_000_000L
    val (todayStart, _) = CpRankingRepository.dayWindowMillis(false, 0, nowMs)
    val withinToday = todayStart + 60_000L

    val u1 = UserEntity(id = "u1", livoId = 1001, email = "a@m.co", nickname = "Aria", avatarUrl = "")
    val u2 = UserEntity(id = "u2", livoId = 1002, email = "b@m.co", nickname = "Liam", avatarUrl = "")
    val u3 = UserEntity(id = "u3", livoId = 1003, email = "c@m.co", nickname = "Maya", avatarUrl = "")
    val u4 = UserEntity(id = "u4", livoId = 1004, email = "d@m.co", nickname = "Noah", avatarUrl = "")
    val users = listOf(u1, u2, u3, u4).associateBy { it.id }

    val couples = listOf(
      CoupleRelationshipEntity("rel1", "u1", 1001, "Aria", "", "u2", 1002, "Liam", "", status = "ACTIVE", couplePoints = 5000L),
      // Duplicate reversed pair for u1/u2 must NOT appear twice!
      CoupleRelationshipEntity("rel1_dup", "u2", 1002, "Liam", "", "u1", 1001, "Aria", "", status = "ACTIVE", couplePoints = 4000L),
      // Ended couple should be excluded when includeEndedCouples = false
      CoupleRelationshipEntity("rel2", "u3", 1003, "Maya", "", "u4", 1004, "Noah", "", status = "ENDED", couplePoints = 9000L)
    )

    val txs = listOf(
      GiftTransactionEntity(id = "t1", transactionId = "tx1", roomId = "r1", senderId = "u1", senderName = "Aria", receiverId = "u2", receiverName = "Liam", giftId = "g", giftName = "Rose", count = 1, totalCoins = 500, status = "COMPLETED", timestamp = withinToday),
      GiftTransactionEntity(id = "t2", transactionId = "tx2", roomId = "r1", senderId = "u2", senderName = "Liam", receiverId = "u1", receiverName = "Aria", giftId = "g", giftName = "Crown", count = 1, totalCoins = 300, status = "COMPLETED", timestamp = withinToday),
      // Duplicate tx ID must be ignored
      GiftTransactionEntity(id = "t2_dup", transactionId = "tx2", roomId = "r1", senderId = "u2", senderName = "Liam", receiverId = "u1", receiverName = "Aria", giftId = "g", giftName = "Crown", count = 1, totalCoins = 300, status = "COMPLETED", timestamp = withinToday),
      // Failed / cancelled tx must be ignored
      GiftTransactionEntity(id = "t3", transactionId = "tx3", roomId = "r1", senderId = "u1", senderName = "Aria", receiverId = "u2", receiverName = "Liam", giftId = "g", giftName = "Ring", count = 1, totalCoins = 9999, status = "FAILED", timestamp = withinToday),
      // Ended pair tx
      GiftTransactionEntity(id = "t4", transactionId = "tx4", roomId = "r1", senderId = "u3", senderName = "Maya", receiverId = "u4", receiverName = "Noah", giftId = "g", giftName = "Rose", count = 1, totalCoins = 1000, status = "COMPLETED", timestamp = withinToday),
      // Non-partner gift (u1 -> u3) must NOT count into CP score
      GiftTransactionEntity(id = "t5", transactionId = "tx5", roomId = "r1", senderId = "u1", senderName = "Aria", receiverId = "u3", receiverName = "Maya", giftId = "g", giftName = "Rose", count = 1, totalCoins = 2000, status = "COMPLETED", timestamp = withinToday)
    )

    val rankedExcludeEnded = CpRankingRepository.computePairedRankings(
      couples = couples,
      giftTransactions = txs,
      usersById = users,
      settings = CpRankingSettings(includeEndedCouples = false),
      isYesterday = false,
      nowMs = nowMs
    )
    assertEquals(1, rankedExcludeEnded.size)
    assertEquals(1, rankedExcludeEnded[0].rank)
    assertEquals(800L, rankedExcludeEnded[0].combinedScore)

    val rankedIncludeEnded = CpRankingRepository.computePairedRankings(
      couples = couples,
      giftTransactions = txs,
      usersById = users,
      settings = CpRankingSettings(includeEndedCouples = true),
      isYesterday = false,
      nowMs = nowMs
    )
    assertEquals(2, rankedIncludeEnded.size)
    assertEquals(1000L, rankedIncludeEnded[0].combinedScore)
    assertEquals(800L, rankedIncludeEnded[1].combinedScore)
  }

  @Test
  fun cpRanking_emptyInputs_returnsEmptyWithNoDemoData() {
    val result = CpRankingRepository.computePairedRankings(
      couples = emptyList(),
      giftTransactions = emptyList(),
      usersById = emptyMap(),
      settings = CpRankingSettings(),
      isYesterday = false
    )
    assertTrue(result.isEmpty())
  }
}
