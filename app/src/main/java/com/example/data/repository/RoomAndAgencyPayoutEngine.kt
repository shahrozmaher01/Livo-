package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.LivoDatabase
import com.example.data.model.AgencyEntity
import com.example.data.model.CoinEconomyRules
import com.example.data.model.CoinProfitRecordEntity
import com.example.data.model.CoinTransactionEntity
import com.example.data.model.CoinWalletEntity
import com.example.data.model.NotificationEntity
import com.example.data.remote.cloud.LivoCloudWriters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class PayoutSettlementSummary(
  val dailyAgencyPayoutsCount: Int = 0,
  val dailyAgencyTotalCoins: Long = 0L,
  val weeklyRoomPayoutsCount: Int = 0,
  val weeklyRoomTotalCoins: Long = 0L
)

/**
 * Handles automated, idempotent midnight settlements funded from Official Panel Profit:
 * 1. Daily 12:00 AM (24h): 2% of each room's completed gift sending coins -> Agency Owner
 * 2. Weekly Saturday 12:00 AM (Sun 00:00): 1% of each room's weekly gift sending coins -> Room Owner
 *
 * Every payout deducts directly from Official Panel Profit via a negative CoinProfitRecordEntity
 * and dispatches a real in-app + Firestore notification to the recipient owner.
 */
class RoomAndAgencyPayoutEngine(
  private val database: LivoDatabase,
  private val coinEconomy: CoinEconomyEngine,
  private val cloudWriters: () -> LivoCloudWriters?
) {
  private val mutex = Mutex()

  suspend fun evaluateDuePayouts(
    nowMillis: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault()
  ): PayoutSettlementSummary = withContext(Dispatchers.IO) {
    mutex.withLock {
      val dailySummary = settleDueDailyAgencyPayouts(nowMillis, timeZone)
      val weeklySummary = settleDueWeeklyRoomPayouts(nowMillis, timeZone)
      PayoutSettlementSummary(
        dailyAgencyPayoutsCount = dailySummary.first,
        dailyAgencyTotalCoins = dailySummary.second,
        weeklyRoomPayoutsCount = weeklySummary.first,
        weeklyRoomTotalCoins = weeklySummary.second
      )
    }
  }

  private suspend fun settleDueDailyAgencyPayouts(
    nowMillis: Long,
    timeZone: TimeZone
  ): Pair<Int, Long> {
    val todayStart = startOfDayMillis(nowMillis, timeZone)
    val oldestDayStart = addDaysMillis(todayStart, -MAX_DAILY_LOOKBACK_DAYS, timeZone)
    val recentTxs = database.walletDao().getCompletedGiftTransactionsSince(oldestDayStart)
      .filter { !it.roomId.isNullOrBlank() && it.totalCoins > 0L && it.timestamp < todayStart }
    if (recentTxs.isEmpty()) return 0 to 0L

    val activeAgencies = database.enterpriseDao().getAllAgenciesSnapshot()
      .filter { it.status == "ACTIVE" && it.ownerId.isNotBlank() }
    val agencyById = activeAgencies.associateBy { it.id }
    val agencyByOwnerId = activeAgencies.associateBy { it.ownerId }
    val roomsById = database.roomDao().getAllRooms().associateBy { it.id }
    val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { this.timeZone = timeZone }

    var paidCount = 0
    var paidCoinsTotal = 0L

    for (daysAgo in MAX_DAILY_LOOKBACK_DAYS downTo 1) {
      val windowStart = addDaysMillis(todayStart, -daysAgo, timeZone)
      val windowEnd = addDaysMillis(windowStart, 1, timeZone)
      val dayKey = dayFmt.format(Date(windowStart))

      val dayCoinsByRoom = recentTxs
        .filter { it.timestamp in windowStart until windowEnd }
        .groupBy { it.roomId!! }
        .mapValues { (_, list) -> list.sumOf { it.totalCoins } }

      for ((roomId, roomSendingCoins) in dayCoinsByRoom) {
        val payoutCoins = calculateAgencyDailyPayout(roomSendingCoins)
        if (payoutCoins <= 0L) continue

        val room = roomsById[roomId] ?: database.roomDao().getRoomById(roomId) ?: continue
        val agency = resolveAgencyForRoomOwner(room.ownerId, agencyById, agencyByOwnerId) ?: continue
        val txId = "AGENCY-DAILY-2PCT-${dayKey}-${roomId}"
        val profitSourceTxId = "PAYOUT-$txId"

        if (database.walletDao().getTransactionById(txId) != null) continue
        if (database.coinEconomyDao().getProfitBySourceTxId(profitSourceTxId) != null) continue

        val ownerUser = database.userDao().getUserById(agency.ownerId) ?: continue
        val settlementResult = database.withTransaction {
          if (database.walletDao().getTransactionById(txId) != null) return@withTransaction null
          val wallet = database.walletDao().getWallet(agency.ownerId) ?: CoinWalletEntity(userId = agency.ownerId)
          val newBalance = wallet.balance + payoutCoins
          val updatedWallet = wallet.copy(
            balance = newBalance,
            updatedAt = nowMillis
          )
          database.walletDao().insertOrUpdateWallet(updatedWallet)

          val coinTx = CoinTransactionEntity(
            transactionId = txId,
            userId = agency.ownerId,
            amount = payoutCoins,
            balanceBefore = wallet.balance,
            balanceAfter = newBalance,
            type = "AGENCY_DAILY_PAYOUT_2PCT",
            referenceId = roomId,
            description = "Daily 2% room sending payout for ${room.title} ($dayKey) from Official Profit",
            timestamp = nowMillis
          )
          database.walletDao().insertTransaction(coinTx)

          val profitDeduction = CoinProfitRecordEntity(
            profitId = "PRF-$txId",
            sourceTxId = profitSourceTxId,
            userId = agency.ownerId,
            userLivoId = ownerUser.livoId,
            username = ownerUser.nickname,
            profitSource = CoinEconomyRules.SOURCE_AGENCY_PAYOUT,
            itemCategory = "AGENCY_DAILY_2PCT",
            itemName = "${agency.name} • ${room.title} ($dayKey)",
            originalTransactionAmount = roomSendingCoins,
            eligibleFeeAmount = roomSendingCoins,
            profitPercentage = CoinEconomyRules.AGENCY_DAILY_ROOM_SENDING_PERCENT,
            officialProfitAmount = -payoutCoins,
            status = CoinEconomyRules.STATUS_CONFIRMED,
            isReversal = true,
            note = "Auto-sent 2% daily room sending payout after 12:00 AM from Official Panel Profit",
            timestamp = nowMillis
          )
          database.coinEconomyDao().insertProfitRecordIgnore(profitDeduction)

          val notif = NotificationEntity(
            id = "NOTIF-$txId",
            userId = agency.ownerId,
            title = "Daily Agency Payout (2%)",
            content = "You received ${formatCoins(payoutCoins)} Coins (2%) from ${room.title} sending (${formatCoins(roomSendingCoins)} Coins) for $dayKey. Paid from Official Panel Profit.",
            type = "AGENCY_DAILY_PAYOUT_2PCT",
            timestamp = nowMillis,
            targetType = "ROOM",
            targetId = roomId,
            secondaryId = agency.id
          )
          database.socialDao().insertNotification(notif)
          Triple(updatedWallet, coinTx, Pair(profitDeduction, notif))
        }

        if (settlementResult != null) {
          val (updatedWallet, coinTx, pair) = settlementResult
          val (profitDeduction, notif) = pair
          paidCount++
          paidCoinsTotal += payoutCoins
          runCatching { cloudWriters()?.syncWallet(updatedWallet, asAdminAction = true) }
          runCatching { cloudWriters()?.syncCoinTransaction(coinTx, asAdminAction = true) }
          runCatching { coinEconomy.mirrorProfitRecordToFirestore(profitDeduction) }
          runCatching { cloudWriters()?.syncNotification(notif) }
        }
      }
    }

    return paidCount to paidCoinsTotal
  }

  private suspend fun settleDueWeeklyRoomPayouts(
    nowMillis: Long,
    timeZone: TimeZone
  ): Pair<Int, Long> {
    // Most recent Saturday night 12:00 AM (== Sunday 00:00:00.000)
    val currentWeekStart = startOfWeekSundayMidnightMillis(nowMillis, timeZone)
    val oldestWeekStart = addDaysMillis(currentWeekStart, -7 * MAX_WEEKLY_LOOKBACK_WEEKS, timeZone)
    val recentTxs = database.walletDao().getCompletedGiftTransactionsSince(oldestWeekStart)
      .filter { !it.roomId.isNullOrBlank() && it.totalCoins > 0L && it.timestamp < currentWeekStart }
    if (recentTxs.isEmpty()) return 0 to 0L

    val roomsById = database.roomDao().getAllRooms().associateBy { it.id }
    val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { this.timeZone = timeZone }

    var paidCount = 0
    var paidCoinsTotal = 0L

    for (weeksAgo in MAX_WEEKLY_LOOKBACK_WEEKS downTo 1) {
      val windowStart = addDaysMillis(currentWeekStart, -7 * weeksAgo, timeZone)
      val windowEnd = addDaysMillis(windowStart, 7, timeZone)
      val weekStartKey = dateFmt.format(Date(windowStart))
      val weekEndSatKey = dateFmt.format(Date(windowEnd - 1_000L))
      val weekKey = "${weekStartKey}_to_${weekEndSatKey}"

      val weekCoinsByRoom = recentTxs
        .filter { it.timestamp in windowStart until windowEnd }
        .groupBy { it.roomId!! }
        .mapValues { (_, list) -> list.sumOf { it.totalCoins } }

      for ((roomId, weeklySendingCoins) in weekCoinsByRoom) {
        val payoutCoins = calculateRoomWeeklyPayout(weeklySendingCoins)
        if (payoutCoins <= 0L) continue

        val room = roomsById[roomId] ?: database.roomDao().getRoomById(roomId) ?: continue
        if (room.ownerId.isBlank()) continue
        val txId = "ROOM-WEEKLY-1PCT-${weekKey}-${roomId}"
        val profitSourceTxId = "PAYOUT-$txId"

        if (database.walletDao().getTransactionById(txId) != null) continue
        if (database.coinEconomyDao().getProfitBySourceTxId(profitSourceTxId) != null) continue

        val ownerUser = database.userDao().getUserById(room.ownerId) ?: continue
        val settlementResult = database.withTransaction {
          if (database.walletDao().getTransactionById(txId) != null) return@withTransaction null
          val wallet = database.walletDao().getWallet(room.ownerId) ?: CoinWalletEntity(userId = room.ownerId)
          val newBalance = wallet.balance + payoutCoins
          val updatedWallet = wallet.copy(
            balance = newBalance,
            updatedAt = nowMillis
          )
          database.walletDao().insertOrUpdateWallet(updatedWallet)

          val coinTx = CoinTransactionEntity(
            transactionId = txId,
            userId = room.ownerId,
            amount = payoutCoins,
            balanceBefore = wallet.balance,
            balanceAfter = newBalance,
            type = "ROOM_WEEKLY_PAYOUT_1PCT",
            referenceId = roomId,
            description = "Weekly 1% room target payout for ${room.title} ($weekStartKey to $weekEndSatKey)",
            timestamp = nowMillis
          )
          database.walletDao().insertTransaction(coinTx)

          val profitDeduction = CoinProfitRecordEntity(
            profitId = "PRF-$txId",
            sourceTxId = profitSourceTxId,
            userId = room.ownerId,
            userLivoId = ownerUser.livoId,
            username = ownerUser.nickname,
            profitSource = CoinEconomyRules.SOURCE_ROOM_PAYOUT,
            itemCategory = "ROOM_WEEKLY_1PCT",
            itemName = "${room.title} ($weekStartKey – $weekEndSatKey)",
            originalTransactionAmount = weeklySendingCoins,
            eligibleFeeAmount = weeklySendingCoins,
            profitPercentage = CoinEconomyRules.ROOM_WEEKLY_OWNER_TARGET_PERCENT,
            officialProfitAmount = -payoutCoins,
            status = CoinEconomyRules.STATUS_CONFIRMED,
            isReversal = true,
            note = "Auto-sent 1% weekly room target payout (closed Saturday 12:00 AM)",
            timestamp = nowMillis
          )
          database.coinEconomyDao().insertProfitRecordIgnore(profitDeduction)

          val notif = NotificationEntity(
            id = "NOTIF-$txId",
            userId = room.ownerId,
            title = "Weekly Room Target Bonus (1%)",
            content = "Your room ${room.title} closed the week ($weekStartKey to $weekEndSatKey, Saturday 12:00 AM) with ${formatCoins(weeklySendingCoins)} Coins sent. You received ${formatCoins(payoutCoins)} Coins (1%).",
            type = "ROOM_WEEKLY_PAYOUT_1PCT",
            timestamp = nowMillis,
            targetType = "ROOM",
            targetId = roomId
          )
          database.socialDao().insertNotification(notif)
          Triple(updatedWallet, coinTx, Pair(profitDeduction, notif))
        }

        if (settlementResult != null) {
          val (updatedWallet, coinTx, pair) = settlementResult
          val (profitDeduction, notif) = pair
          paidCount++
          paidCoinsTotal += payoutCoins
          runCatching { cloudWriters()?.syncWallet(updatedWallet, asAdminAction = true) }
          runCatching { cloudWriters()?.syncCoinTransaction(coinTx, asAdminAction = true) }
          runCatching { coinEconomy.mirrorProfitRecordToFirestore(profitDeduction) }
          runCatching { cloudWriters()?.syncNotification(notif) }
        }
      }
    }

    return paidCount to paidCoinsTotal
  }

  private suspend fun resolveAgencyForRoomOwner(
    roomOwnerId: String,
    agencyById: Map<String, AgencyEntity>,
    agencyByOwnerId: Map<String, AgencyEntity>
  ): AgencyEntity? {
    val membership = database.socialDao().getUserAgencyMembership(roomOwnerId)
    if (membership != null) {
      agencyById[membership.agencyId]?.let { return it }
      database.socialDao().getAgencyById(membership.agencyId)?.takeIf { it.status == "ACTIVE" }?.let { return it }
    }
    return agencyByOwnerId[roomOwnerId]
  }

  companion object {
    const val MAX_DAILY_LOOKBACK_DAYS = 7
    const val MAX_WEEKLY_LOOKBACK_WEEKS = 4

    fun calculateAgencyMemberGiftSplit(grossDiamonds: Long): Pair<Long, Long> {
      if (grossDiamonds <= 0L) return 0L to 0L
      val ownerCut = (grossDiamonds * CoinEconomyRules.AGENCY_MEMBER_GIFT_DIAMOND_SHARE_PERCENT) / 100L
      val memberNet = (grossDiamonds - ownerCut).coerceAtLeast(0L)
      return ownerCut to memberNet
    }

    fun calculateAgencyDailyPayout(roomDailySendingCoins: Long): Long {
      if (roomDailySendingCoins <= 0L) return 0L
      return (roomDailySendingCoins * CoinEconomyRules.AGENCY_DAILY_ROOM_SENDING_PERCENT) / 100L
    }

    fun calculateRoomWeeklyPayout(roomWeeklySendingCoins: Long): Long {
      if (roomWeeklySendingCoins <= 0L) return 0L
      return (roomWeeklySendingCoins * CoinEconomyRules.ROOM_WEEKLY_OWNER_TARGET_PERCENT) / 100L
    }

    fun startOfDayMillis(
      nowMillis: Long,
      timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
      val cal = Calendar.getInstance(timeZone).apply {
        timeInMillis = nowMillis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }
      return cal.timeInMillis
    }

    /**
     * Weekly cutoff is Saturday night 12:00 AM, which is Sunday 00:00:00.000.
     * Returns the most recent Sunday 00:00:00.000 <= nowMillis.
     */
    fun startOfWeekSundayMidnightMillis(
      nowMillis: Long,
      timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
      val cal = Calendar.getInstance(timeZone).apply {
        timeInMillis = nowMillis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        val dow = get(Calendar.DAY_OF_WEEK) // SUNDAY=1 .. SATURDAY=7
        add(Calendar.DAY_OF_YEAR, -(dow - Calendar.SUNDAY))
      }
      return cal.timeInMillis
    }

    fun nextDailyMidnightMillis(
      nowMillis: Long,
      timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
      val today = startOfDayMillis(nowMillis, timeZone)
      return addDaysMillis(today, 1, timeZone)
    }

    fun nextSaturdayMidnightMillis(
      nowMillis: Long,
      timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
      val thisSunday = startOfWeekSundayMidnightMillis(nowMillis, timeZone)
      return addDaysMillis(thisSunday, 7, timeZone)
    }

    fun addDaysMillis(
      baseMillis: Long,
      days: Int,
      timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
      val cal = Calendar.getInstance(timeZone).apply {
        timeInMillis = baseMillis
        add(Calendar.DAY_OF_YEAR, days)
      }
      return cal.timeInMillis
    }

    private fun formatCoins(amount: Long): String = String.format(Locale.US, "%,d", amount)
  }
}
