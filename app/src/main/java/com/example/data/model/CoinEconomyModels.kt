package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID
import kotlin.math.roundToLong

// ============================================================================
// Coin Economy Constants & Exact Pure Calculation Helpers (Single Source of Truth)
// ============================================================================
object CoinEconomyRules {
  const val PROFIT_PERCENT_GAME = 10
  const val PROFIT_PERCENT_LUCKY_GIFT = 10
  const val LUCKY_GIFT_DIAMOND_SHARE_PERCENT = 30
  const val LUCKY_GIFT_POOL_SHARE_PERCENT = 60
  const val PROFIT_PERCENT_EXCHANGE_OF_FEE = 30
  const val PROFIT_PERCENT_VIP = 100
  const val PROFIT_PERCENT_STORE = 100
  const val PROFIT_PERCENT_LUCKY_BAG = 100
  const val AGENCY_MEMBER_GIFT_DIAMOND_SHARE_PERCENT = 10
  const val AGENCY_DAILY_ROOM_SENDING_PERCENT = 2
  const val ROOM_WEEKLY_OWNER_TARGET_PERCENT = 1

  val LUCKY_GIFT_MULTIPLIERS: List<Int> = listOf(2, 5, 10, 20, 50, 100, 500, 1000)
  val VIP_DURATIONS_DAYS: List<Int> = listOf(7, 30, 90, 180, 365)

  val VIP_BASE_7_DAY_PRICES: Map<Int, Long> = mapOf(
    1 to 500_000L,
    2 to 1_000_000L,
    3 to 2_000_000L,
    4 to 3_000_000L,
    5 to 4_000_000L,
    6 to 5_000_000L,
    7 to 7_000_000L
  )

  val CP_LEVEL_THRESHOLDS: Map<Int, Long> = mapOf(
    1 to 1_000_000L,
    2 to 20_000_000L,
    3 to 50_000_000L
  )

  val ROCKET_LEVEL_TARGETS: Map<Int, Long> = mapOf(
    1 to 10_000_000L,
    2 to 20_000_000L,
    3 to 50_000_000L,
    4 to 100_000_000L,
    5 to 200_000_000L,
    6 to 500_000_000L,
    7 to 1_000_000_000L
  )

  // Profit source constants
  const val SOURCE_GAME = "GAME"
  const val SOURCE_LUCKY_GIFT = "LUCKY_GIFT"
  const val SOURCE_EXCHANGE = "EXCHANGE"
  const val SOURCE_VIP = "VIP"
  const val SOURCE_STORE = "STORE"
  const val SOURCE_LUCKY_BAG = "LUCKY_BAG"
  const val SOURCE_AGENCY_PAYOUT = "AGENCY_PAYOUT"
  const val SOURCE_ROOM_PAYOUT = "ROOM_PAYOUT"

  // Transaction status constants
  const val STATUS_CONFIRMED = "CONFIRMED"
  const val STATUS_PENDING = "PENDING"
  const val STATUS_CANCELLED = "CANCELLED"
  const val STATUS_REFUNDED = "REFUNDED"
  const val STATUS_REVERSED = "REVERSED"

  // Store item sub-categories for profit breakdown
  const val CAT_VIP = "VIP"
  const val CAT_FRAME = "FRAMES"
  const val CAT_BADGE = "BADGES"
  const val CAT_PROFILE_CARD = "PROFILE_CARDS"
  const val CAT_CHAT_BUBBLE = "CHAT_BUBBLES"
  const val CAT_ENTRY_EFFECT = "ENTRY_EFFECTS"
  const val CAT_SOUND_WAVE = "SOUND_WAVES"
  const val CAT_RIDE = "RIDES"
  const val CAT_OTHER_STORE = "OTHER_STORE"
  const val CAT_COINS = "COINS"

  fun normalizeStoreCategory(rawType: String): String = when (rawType.uppercase()) {
    "VIP", "VIP_MEMBERSHIP" -> CAT_VIP
    "FRAME", "FRAMES", "AVATAR_FRAME", "VIP_FRAME", "DECORATION", "AVATAR_DECORATION" -> CAT_FRAME
    "BADGE", "BADGES", "VIP_BADGE" -> CAT_BADGE
    "PROFILE_CARD", "PROFILE_CARDS", "VIP_PROFILE_CARD" -> CAT_PROFILE_CARD
    "BUBBLE", "CHAT_BUBBLE", "CHAT_BUBBLES", "VIP_CHAT_BUBBLE" -> CAT_CHAT_BUBBLE
    "ENTRY", "ENTRY_EFFECT", "ENTRY_EFFECTS", "ENTRANCE", "VIP_ENTRANCE" -> CAT_ENTRY_EFFECT
    "SOUND_WAVE", "SOUND_WAVES", "VOICE_WAVE", "VIP_VOICE_WAVE" -> CAT_SOUND_WAVE
    "RIDE", "RIDES", "VEHICLE", "VIP_RIDE" -> CAT_RIDE
    "COINS", "COIN" -> CAT_COINS
    else -> CAT_OTHER_STORE
  }

  fun calculateOfficialProfit(source: String, eligibleAmount: Long): Pair<Int, Long> {
    if (eligibleAmount <= 0L) return profitPercentFor(source) to 0L
    val pct = profitPercentFor(source)
    val profit = (eligibleAmount.toDouble() * pct / 100.0).roundToLong()
    return pct to profit
  }

  fun profitPercentFor(source: String): Int = when (source.uppercase()) {
    SOURCE_GAME -> PROFIT_PERCENT_GAME
    SOURCE_LUCKY_GIFT -> PROFIT_PERCENT_LUCKY_GIFT
    SOURCE_EXCHANGE -> PROFIT_PERCENT_EXCHANGE_OF_FEE
    SOURCE_VIP -> PROFIT_PERCENT_VIP
    SOURCE_STORE -> PROFIT_PERCENT_STORE
    SOURCE_LUCKY_BAG -> PROFIT_PERCENT_LUCKY_BAG
    else -> 0
  }

  fun vipPriceFor(level: Int, durationDays: Int): Long {
    val base7d = VIP_BASE_7_DAY_PRICES[level.coerceIn(1, 7)] ?: 500_000L
    return proportionalVipPrice(base7d, durationDays)
  }

  fun proportionalVipPrice(base7DayPrice: Long, durationDays: Int): Long {
    if (base7DayPrice <= 0L || durationDays <= 0) return 0L
    return ((base7DayPrice.toDouble() * durationDays.toDouble()) / 7.0).roundToLong()
  }

  /**
   * Additional coins required to advance from level (L - 1) to level L.
   * Identical progression for both Wealth Level and Charm Level.
   */
  fun additionalCoinsForLevel(level: Int): Long = when (level) {
    in 2..9 -> 1_000_000L
    in 10..19 -> 2_000_000L
    in 20..29 -> 5_000_000L
    in 30..39 -> 10_000_000L
    in 40..49 -> 20_000_000L
    in 50..59 -> 50_000_000L
    in 60..69 -> 100_000_000L
    in 70..79 -> 200_000_000L
    in 80..89 -> 500_000_000L
    in 90..99 -> 1_000_000_000L
    100 -> 5_000_000_000L
    else -> 0L
  }

  /**
   * Cumulative coins required to reach the specified Wealth/Charm level (1..100).
   */
  fun cumulativeCoinsForLevel(level: Int): Long {
    val safe = level.coerceIn(1, 100)
    if (safe == 1) return 0L
    var sum = 0L
    for (lvl in 2..safe) {
      sum += additionalCoinsForLevel(lvl)
    }
    return sum
  }

  fun levelForCumulativeCoins(coins: Long, maxLevel: Int = 100): Int {
    val safeCoins = coins.coerceAtLeast(0L)
    val safeMax = maxLevel.coerceIn(1, 100)
    var resolved = 1
    var cumulative = 0L
    for (lvl in 2..safeMax) {
      cumulative += additionalCoinsForLevel(lvl)
      if (safeCoins >= cumulative) {
        resolved = lvl
      } else {
        break
      }
    }
    return resolved
  }

  fun remainingCoinsToNextLevel(coins: Long, maxLevel: Int = 100): Long {
    val safeCoins = coins.coerceAtLeast(0L)
    val currentLevel = levelForCumulativeCoins(safeCoins, maxLevel)
    if (currentLevel >= maxLevel) return 0L
    return (cumulativeCoinsForLevel(currentLevel + 1) - safeCoins).coerceAtLeast(0L)
  }

  fun progressFractionToNextLevel(coins: Long, maxLevel: Int = 100): Float {
    val safeCoins = coins.coerceAtLeast(0L)
    val currentLevel = levelForCumulativeCoins(safeCoins, maxLevel)
    if (currentLevel >= maxLevel) return 1f
    val currentFloor = cumulativeCoinsForLevel(currentLevel)
    val nextFloor = cumulativeCoinsForLevel(currentLevel + 1)
    val span = (nextFloor - currentFloor).coerceAtLeast(1L)
    return ((safeCoins - currentFloor).toDouble() / span.toDouble()).toFloat().coerceIn(0f, 1f)
  }

  fun calculateCpLevel(totalCoins: Long): Int = when {
    totalCoins >= CP_LEVEL_THRESHOLDS[3]!! -> 3
    totalCoins >= CP_LEVEL_THRESHOLDS[2]!! -> 2
    totalCoins >= CP_LEVEL_THRESHOLDS[1]!! -> 1
    else -> 1
  }

  fun formatShortCoins(amount: Long): String {
    val abs = kotlin.math.abs(amount)
    val sign = if (amount < 0L) "-" else ""
    return when {
      abs >= 1_000_000_000L -> {
        val v = abs / 1_000_000_000.0
        if (abs % 1_000_000_000L == 0L) "$sign${abs / 1_000_000_000L}B" else String.format(java.util.Locale.US, "%s%.2fB", sign, v)
      }
      abs >= 1_000_000L -> {
        val v = abs / 1_000_000.0
        if (abs % 1_000_000L == 0L) "$sign${abs / 1_000_000L}M" else String.format(java.util.Locale.US, "%s%.2fM", sign, v)
      }
      abs >= 1_000L -> {
        val v = abs / 1_000.0
        if (abs % 1_000L == 0L) "$sign${abs / 1_000L}K" else String.format(java.util.Locale.US, "%s%.1fK", sign, v)
      }
      else -> "$sign$abs"
    }
  }
}

// ============================================================================
// Room Entities (Schema v25 — Idempotent Coin Profit & Economy Audit Tables)
// ============================================================================

@Entity(
  tableName = "coin_profit_records",
  indices = [
    Index(value = ["sourceTxId"], unique = true),
    Index(value = ["profitSource", "timestamp"]),
    Index(value = ["userId", "timestamp"])
  ]
)
data class CoinProfitRecordEntity(
  @PrimaryKey val profitId: String = "PRF-${UUID.randomUUID().toString().replace("-", "").take(12).uppercase()}",
  val sourceTxId: String,
  val userId: String,
  val userLivoId: Long = 0L,
  val username: String = "",
  val profitSource: String, // GAME, LUCKY_GIFT, EXCHANGE, VIP, STORE
  val itemCategory: String = "", // VIP, FRAMES, BADGES, PROFILE_CARDS, CHAT_BUBBLES, ENTRY_EFFECTS, SOUND_WAVES, RIDES, OTHER_STORE
  val itemName: String = "",
  val originalTransactionAmount: Long,
  val eligibleFeeAmount: Long = originalTransactionAmount, // For EXCHANGE this is the fee amount (30% profit taken from fee)
  val profitPercentage: Int,
  val officialProfitAmount: Long, // Negative on reversal rows
  val status: String = CoinEconomyRules.STATUS_CONFIRMED, // CONFIRMED, PENDING, CANCELLED, REFUNDED, REVERSED
  val isReversal: Boolean = false,
  val reversalOfProfitId: String = "",
  val note: String = "",
  val timestamp: Long = System.currentTimeMillis()
)

@Entity(
  tableName = "lucky_gift_transactions",
  indices = [
    Index(value = ["sourceTxId"], unique = true),
    Index(value = ["senderUserId", "timestamp"])
  ]
)
data class LuckyGiftTransactionEntity(
  @PrimaryKey val id: String = "LG-${UUID.randomUUID().toString().replace("-", "").take(12).uppercase()}",
  val sourceTxId: String,
  val rewardTxId: String = "",
  val senderUserId: String,
  val senderLivoId: Long = 0L,
  val senderName: String = "",
  val receiverUserId: String,
  val receiverName: String = "",
  val roomId: String = "",
  val giftId: String,
  val giftName: String,
  val quantity: Int = 1,
  val totalCoinsSpent: Long,
  val multiplier: Int = 0, // 0, 20, 50, 100, 500
  val rewardCoins: Long = 0L,
  val prizePoolAfterCoins: Long = 0L,
  val officialProfitCoins: Long = 0L, // 10% of totalCoinsSpent
  val status: String = CoinEconomyRules.STATUS_CONFIRMED,
  val timestamp: Long = System.currentTimeMillis()
)

@Entity(
  tableName = "game_profit_transactions",
  indices = [
    Index(value = ["betTxId"], unique = true),
    Index(value = ["userId", "timestamp"])
  ]
)
data class GameProfitTransactionEntity(
  @PrimaryKey val id: String = "GP-${UUID.randomUUID().toString().replace("-", "").take(12).uppercase()}",
  val betTxId: String,
  val settleTxId: String = "",
  val gameId: String,
  val roundId: String,
  val userId: String,
  val userLivoId: Long = 0L,
  val username: String = "",
  val stakeAmount: Long,
  val payoutAmount: Long = 0L,
  val officialProfitCoins: Long, // 10% of eligible game transaction amount
  val status: String = CoinEconomyRules.STATUS_CONFIRMED, // CONFIRMED, REFUNDED, CANCELLED
  val timestamp: Long = System.currentTimeMillis()
)

@Entity(
  tableName = "vip_purchases",
  indices = [Index(value = ["sourceTxId"], unique = true)]
)
data class VipPurchaseEntity(
  @PrimaryKey val purchaseId: String = "VIPP-${UUID.randomUUID().toString().replace("-", "").take(12).uppercase()}",
  val sourceTxId: String,
  val buyerUserId: String,
  val buyerLivoId: Long = 0L,
  val buyerName: String = "",
  val recipientUserId: String,
  val recipientLivoId: Long = 0L,
  val recipientName: String = "",
  val isGift: Boolean = false,
  val vipLevel: Int,
  val durationDays: Int,
  val configuredPriceCoins: Long,
  val netCoinsCharged: Long,
  val officialProfitCoins: Long, // 100% of paid sale price; 0 if free official grant
  val isPaidPurchase: Boolean = true,
  val startsAt: Long,
  val expiresAt: Long,
  val status: String = CoinEconomyRules.STATUS_CONFIRMED,
  val timestamp: Long = System.currentTimeMillis()
)

@Entity(
  tableName = "store_purchases",
  indices = [Index(value = ["sourceTxId"], unique = true)]
)
data class StorePurchaseEntity(
  @PrimaryKey val purchaseId: String = "STRP-${UUID.randomUUID().toString().replace("-", "").take(12).uppercase()}",
  val sourceTxId: String,
  val userId: String,
  val userLivoId: Long = 0L,
  val username: String = "",
  val itemId: String,
  val itemName: String,
  val itemCategory: String, // FRAMES, BADGES, PROFILE_CARDS, CHAT_BUBBLES, ENTRY_EFFECTS, SOUND_WAVES, RIDES, OTHER_STORE
  val durationDays: Int = -1,
  val configuredPriceCoins: Long,
  val officialProfitCoins: Long, // 100% of paid sale price; 0 if free
  val isPaidPurchase: Boolean = true,
  val status: String = CoinEconomyRules.STATUS_CONFIRMED,
  val timestamp: Long = System.currentTimeMillis()
)

@Entity(
  tableName = "official_reward_history",
  indices = [Index(value = ["receiverUserId", "timestamp"])]
)
data class OfficialRewardHistoryEntity(
  @PrimaryKey val rewardId: String = "OREW-${UUID.randomUUID().toString().replace("-", "").take(12).uppercase()}",
  val senderAdminId: String,
  val senderAdminLivoId: Long = 0L,
  val senderAdminName: String = "",
  val receiverUserId: String,
  val receiverLivoId: Long = 0L,
  val receiverName: String = "",
  val receiverAvatar: String = "",
  val category: String, // COINS, VIP, FRAMES, BADGES, PROFILE_CARDS, CHAT_BUBBLES, ENTRY_EFFECTS, SOUND_WAVES, RIDES
  val itemId: String = "",
  val itemName: String,
  val coinAmount: Long = 0L,
  val vipLevel: Int = 0,
  val durationDays: Int = 0, // -1 = permanent
  val expiresAt: Long = -1L,
  val isPaidRevenue: Boolean = false, // Always false — strictly excluded from Coin Profit!
  val note: String = "",
  val status: String = "DELIVERED",
  val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "rocket_launch_transactions")
data class RocketLaunchTransactionEntity(
  @PrimaryKey val txId: String = "RKTTX-${UUID.randomUUID().toString().replace("-", "").take(12).uppercase()}",
  val roomId: String,
  val roomName: String,
  val senderUserId: String,
  val senderName: String,
  val giftTxId: String,
  val coinsContributed: Long,
  val rocketLevelBefore: Int,
  val rocketLevelAfter: Int,
  val totalCoinsAfter: Long,
  val launched: Boolean = false,
  val timestamp: Long = System.currentTimeMillis()
)

// Dashboard aggregation snapshot
data class CoinProfitDashboardSummary(
  val todayProfit: Long = 0L,
  val yesterdayProfit: Long = 0L,
  val thisWeekProfit: Long = 0L,
  val thisMonthProfit: Long = 0L,
  val lifetimeProfit: Long = 0L,
  val gameProfit: Long = 0L,
  val luckyGiftProfit: Long = 0L,
  val exchangeProfit: Long = 0L,
  val vipProfit: Long = 0L,
  val storeProfit: Long = 0L,
  val luckyBagProfit: Long = 0L,
  val agencyDailyPayoutDeductions: Long = 0L,
  val roomWeeklyPayoutDeductions: Long = 0L,
  val storeByCategory: Map<String, Long> = emptyMap()
)

data class LuckyGiftAnalyticsSummary(
  val totalGiftRevenueCoins: Long = 0L,
  val totalOfficialProfitCoins: Long = 0L,
  val totalRewardsPaidCoins: Long = 0L,
  val totalTransactions: Int = 0,
  val todayRevenueCoins: Long = 0L,
  val todayProfitCoins: Long = 0L,
  val monthRevenueCoins: Long = 0L,
  val monthProfitCoins: Long = 0L,
  val multiplierCounts: Map<Int, Int> = emptyMap()
)
