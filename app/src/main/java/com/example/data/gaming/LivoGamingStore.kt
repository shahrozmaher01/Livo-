package com.example.data.gaming

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class DemoCoinTransaction(
  val id: String,
  val gameOrSource: String,
  val amountDelta: Long, // positive = credit/win, negative = bet/usage
  val balanceAfter: Long,
  val note: String,
  val timestampMillis: Long
)

data class GameHistoryEntry(
  val id: String,
  val gameName: String,
  val betAmount: Long,
  val winAmount: Long,
  val summary: String,
  val isWin: Boolean,
  val timestampMillis: Long
)

data class GamingNotification(
  val id: String,
  val title: String,
  val message: String,
  val isRead: Boolean,
  val timestampMillis: Long
)

data class SupportTicketEntry(
  val id: String,
  val subject: String,
  val message: String,
  val status: String,
  val timestampMillis: Long
)

data class LivoGamingUiState(
  val balance: Long = DEFAULT_STARTING_COINS,
  val totalGamesPlayed: Int = 0,
  val totalWins: Int = 0,
  val totalWagered: Long = 0L,
  val totalWon: Long = 0L,
  val biggestWin: Long = 0L,
  val dailyBonusStreak: Int = 0,
  val lastDailyBonusMillis: Long = 0L,
  val soundEnabled: Boolean = true,
  val animationsEnabled: Boolean = true,
  val transactions: List<DemoCoinTransaction> = emptyList(),
  val history: List<GameHistoryEntry> = emptyList(),
  val notifications: List<GamingNotification> = emptyList(),
  val supportTickets: List<SupportTicketEntry> = emptyList()
) {
  val winRatePercent: Int
    get() = if (totalGamesPlayed <= 0) 0 else ((totalWins * 100f) / totalGamesPlayed).toInt()

  val canClaimDailyBonus: Boolean
    get() = System.currentTimeMillis() - lastDailyBonusMillis >= DAILY_BONUS_COOLDOWN_MS

  val nextDailyBonusAmount: Long
    get() = DAILY_BONUS_REWARDS[dailyBonusStreak % DAILY_BONUS_REWARDS.size]

  val unreadNotificationsCount: Int
    get() = notifications.count { !it.isRead }

  companion object {
    const val DEFAULT_STARTING_COINS = 50_000L
    const val DAILY_BONUS_COOLDOWN_MS = 24L * 60L * 60L * 1000L
    val DAILY_BONUS_REWARDS = listOf(2_000L, 3_500L, 5_000L, 7_500L, 10_000L, 15_000L, 25_000L)
  }
}

data class GamingLeaderboardEntry(
  val rank: Int,
  val name: String,
  val coins: Long,
  val totalWins: Int,
  val badge: String,
  val isCurrentPlayer: Boolean = false
)

class LivoGamingStore private constructor(
  private val appContext: Context,
  userScope: String
) {
  private val prefs: SharedPreferences = appContext.getSharedPreferences(
    "livo_gaming_demo_${userScope.ifBlank { "guest" }}",
    Context.MODE_PRIVATE
  )

  private val _state = MutableStateFlow(loadState())
  val state: StateFlow<LivoGamingUiState> = _state.asStateFlow()

  private fun loadState(): LivoGamingUiState {
    val initialized = prefs.getBoolean("initialized", false)
    if (!initialized) {
      val now = System.currentTimeMillis()
      val initial = LivoGamingUiState(
        balance = LivoGamingUiState.DEFAULT_STARTING_COINS,
        transactions = listOf(
          DemoCoinTransaction(
            id = "tx_welcome",
            gameOrSource = "Welcome Gift",
            amountDelta = LivoGamingUiState.DEFAULT_STARTING_COINS,
            balanceAfter = LivoGamingUiState.DEFAULT_STARTING_COINS,
            note = "Starting virtual demo coins",
            timestampMillis = now
          )
        ),
        notifications = listOf(
          GamingNotification(
            id = "n_welcome",
            title = "Welcome to LIVO Royal Gaming",
            message = "Enjoy 50,000 free virtual demo coins! Play Dragon Tiger, Teen Patti, Slots, Roulette, Lucky Wheel & Blackjack.",
            isRead = false,
            timestampMillis = now
          ),
          GamingNotification(
            id = "n_bonus",
            title = "Daily Bonus Ready",
            message = "Claim your Day 1 Daily Bonus of 2,000 virtual coins from the Home or Wallet screen.",
            isRead = false,
            timestampMillis = now - 60_000L
          )
        )
      )
      persistState(initial)
      return initial
    }

    return LivoGamingUiState(
      balance = prefs.getLong("balance", LivoGamingUiState.DEFAULT_STARTING_COINS),
      totalGamesPlayed = prefs.getInt("totalGamesPlayed", 0),
      totalWins = prefs.getInt("totalWins", 0),
      totalWagered = prefs.getLong("totalWagered", 0L),
      totalWon = prefs.getLong("totalWon", 0L),
      biggestWin = prefs.getLong("biggestWin", 0L),
      dailyBonusStreak = prefs.getInt("dailyBonusStreak", 0),
      lastDailyBonusMillis = prefs.getLong("lastDailyBonusMillis", 0L),
      soundEnabled = prefs.getBoolean("soundEnabled", true),
      animationsEnabled = prefs.getBoolean("animationsEnabled", true),
      transactions = parseTransactions(prefs.getString("transactions", "[]").orEmpty()),
      history = parseHistory(prefs.getString("history", "[]").orEmpty()),
      notifications = parseNotifications(prefs.getString("notifications", "[]").orEmpty()),
      supportTickets = parseTickets(prefs.getString("supportTickets", "[]").orEmpty())
    )
  }

  private fun persistState(s: LivoGamingUiState) {
    prefs.edit()
      .putBoolean("initialized", true)
      .putLong("balance", s.balance)
      .putInt("totalGamesPlayed", s.totalGamesPlayed)
      .putInt("totalWins", s.totalWins)
      .putLong("totalWagered", s.totalWagered)
      .putLong("totalWon", s.totalWon)
      .putLong("biggestWin", s.biggestWin)
      .putInt("dailyBonusStreak", s.dailyBonusStreak)
      .putLong("lastDailyBonusMillis", s.lastDailyBonusMillis)
      .putBoolean("soundEnabled", s.soundEnabled)
      .putBoolean("animationsEnabled", s.animationsEnabled)
      .putString("transactions", serializeTransactions(s.transactions))
      .putString("history", serializeHistory(s.history))
      .putString("notifications", serializeNotifications(s.notifications))
      .putString("supportTickets", serializeTickets(s.supportTickets))
      .apply()
  }

  private fun update(transform: (LivoGamingUiState) -> LivoGamingUiState): LivoGamingUiState {
    val next = transform(_state.value)
    _state.value = next
    persistState(next)
    return next
  }

  @Synchronized
  fun placeBet(gameName: String, amount: Long, note: String): Boolean {
    if (amount <= 0L) return false
    val current = _state.value
    if (current.balance < amount) return false
    val nextBalance = current.balance - amount
    val tx = DemoCoinTransaction(
      id = "tx_${System.nanoTime()}",
      gameOrSource = gameName,
      amountDelta = -amount,
      balanceAfter = nextBalance,
      note = note,
      timestampMillis = System.currentTimeMillis()
    )
    update {
      it.copy(
        balance = nextBalance,
        totalWagered = it.totalWagered + amount,
        transactions = (listOf(tx) + it.transactions).take(80)
      )
    }
    return true
  }

  @Synchronized
  fun creditWin(gameName: String, amount: Long, note: String) {
    if (amount <= 0L) return
    val nextBalance = _state.value.balance + amount
    val tx = DemoCoinTransaction(
      id = "tx_${System.nanoTime()}",
      gameOrSource = gameName,
      amountDelta = amount,
      balanceAfter = nextBalance,
      note = note,
      timestampMillis = System.currentTimeMillis()
    )
    update {
      it.copy(
        balance = nextBalance,
        totalWon = it.totalWon + amount,
        biggestWin = maxOf(it.biggestWin, amount),
        transactions = (listOf(tx) + it.transactions).take(80)
      )
    }
  }

  @Synchronized
  fun recordGameResult(
    gameName: String,
    betAmount: Long,
    winAmount: Long,
    summary: String
  ) {
    val entry = GameHistoryEntry(
      id = "gh_${System.nanoTime()}",
      gameName = gameName,
      betAmount = betAmount,
      winAmount = winAmount,
      summary = summary,
      isWin = winAmount > betAmount || (betAmount == 0L && winAmount > 0L),
      timestampMillis = System.currentTimeMillis()
    )
    update {
      it.copy(
        totalGamesPlayed = it.totalGamesPlayed + 1,
        totalWins = it.totalWins + if (entry.isWin) 1 else 0,
        history = (listOf(entry) + it.history).take(80)
      )
    }
  }

  @Synchronized
  fun addDemoCoins(amount: Long, label: String = "Demo Refill"): Long {
    val safeAmt = amount.coerceIn(100L, 1_000_000L)
    val nextBalance = _state.value.balance + safeAmt
    val tx = DemoCoinTransaction(
      id = "tx_${System.nanoTime()}",
      gameOrSource = label,
      amountDelta = safeAmt,
      balanceAfter = nextBalance,
      note = "Virtual demo coins added (no real money)",
      timestampMillis = System.currentTimeMillis()
    )
    update {
      it.copy(
        balance = nextBalance,
        transactions = (listOf(tx) + it.transactions).take(80)
      )
    }
    return nextBalance
  }

  @Synchronized
  fun claimDailyBonus(): Result<Long> {
    val current = _state.value
    if (!current.canClaimDailyBonus) {
      val remainingMs = (LivoGamingUiState.DAILY_BONUS_COOLDOWN_MS - (System.currentTimeMillis() - current.lastDailyBonusMillis)).coerceAtLeast(0L)
      val hrs = (remainingMs / 3_600_000L)
      val mins = (remainingMs % 3_600_000L) / 60_000L
      return Result.failure(IllegalStateException("Next bonus available in ${hrs}h ${mins}m"))
    }
    val reward = current.nextDailyBonusAmount
    val dayNumber = (current.dailyBonusStreak % LivoGamingUiState.DAILY_BONUS_REWARDS.size) + 1
    val nextBalance = current.balance + reward
    val now = System.currentTimeMillis()
    val tx = DemoCoinTransaction(
      id = "tx_bonus_$now",
      gameOrSource = "Daily Bonus (Day $dayNumber)",
      amountDelta = reward,
      balanceAfter = nextBalance,
      note = "Daily login virtual coin bonus",
      timestampMillis = now
    )
    val notif = GamingNotification(
      id = "n_bonus_$now",
      title = "Daily Bonus Claimed!",
      message = "You claimed +${formatDemoCoins(reward)} virtual coins for Day $dayNumber streak.",
      isRead = false,
      timestampMillis = now
    )
    update {
      it.copy(
        balance = nextBalance,
        dailyBonusStreak = it.dailyBonusStreak + 1,
        lastDailyBonusMillis = now,
        transactions = (listOf(tx) + it.transactions).take(80),
        notifications = (listOf(notif) + it.notifications).take(40)
      )
    }
    return Result.success(reward)
  }

  @Synchronized
  fun submitSupportTicket(subject: String, message: String): Result<SupportTicketEntry> {
    val cleanSub = subject.trim()
    val cleanMsg = message.trim()
    if (cleanSub.isBlank() || cleanMsg.isBlank()) {
      return Result.failure(IllegalArgumentException("Please enter both a subject and message."))
    }
    val ticket = SupportTicketEntry(
      id = "SUP-${(1000..9999).random()}",
      subject = cleanSub,
      message = cleanMsg,
      status = "Received",
      timestampMillis = System.currentTimeMillis()
    )
    update {
      it.copy(supportTickets = (listOf(ticket) + it.supportTickets).take(30))
    }
    return Result.success(ticket)
  }

  @Synchronized
  fun markNotificationsRead() {
    update { s -> s.copy(notifications = s.notifications.map { it.copy(isRead = true) }) }
  }

  @Synchronized
  fun toggleSound() {
    update { it.copy(soundEnabled = !it.soundEnabled) }
  }

  @Synchronized
  fun toggleAnimations() {
    update { it.copy(animationsEnabled = !it.animationsEnabled) }
  }

  @Synchronized
  fun resetDemoAccount() {
    prefs.edit().clear().apply()
    _state.value = loadState()
  }

  fun buildLeaderboard(playerName: String): List<GamingLeaderboardEntry> {
    val s = _state.value
    val peers = listOf(
      Triple("Aarav Royal", 485_000L, 142) to "VIP Grand",
      Triple("Elena Vance", 362_500L, 118) to "Dragon Master",
      Triple("Tariq King", 298_400L, 96) to "Patti Pro",
      Triple("Maya Chen", 214_900L, 74) to "High Roller",
      Triple("Vikram S.", 165_200L, 61) to "Lucky Star",
      Triple("Zara Noir", 128_750L, 48) to "Diamond Club",
      Triple("Omar R.", 92_300L, 35) to "Rising Ace"
    )
    val combined = peers.map { (data, badge) ->
      GamingLeaderboardEntry(0, data.first, data.second, data.third, badge, false)
    } + GamingLeaderboardEntry(
      rank = 0,
      name = playerName.ifBlank { "You" },
      coins = s.balance,
      totalWins = s.totalWins,
      badge = "Player",
      isCurrentPlayer = true
    )
    return combined
      .sortedWith(compareByDescending<GamingLeaderboardEntry> { it.coins }.thenByDescending { it.totalWins })
      .mapIndexed { idx, entry -> entry.copy(rank = idx + 1) }
  }

  private fun serializeTransactions(list: List<DemoCoinTransaction>): String =
    JSONArray().apply {
      list.forEach { tx ->
        put(
          JSONObject().apply {
            put("id", tx.id)
            put("src", tx.gameOrSource)
            put("delta", tx.amountDelta)
            put("bal", tx.balanceAfter)
            put("note", tx.note)
            put("ts", tx.timestampMillis)
          }
        )
      }
    }.toString()

  private fun parseTransactions(raw: String): List<DemoCoinTransaction> = runCatching {
    val arr = JSONArray(raw)
    List(arr.length()) { i ->
      val o = arr.getJSONObject(i)
      DemoCoinTransaction(
        id = o.optString("id"),
        gameOrSource = o.optString("src"),
        amountDelta = o.optLong("delta"),
        balanceAfter = o.optLong("bal"),
        note = o.optString("note"),
        timestampMillis = o.optLong("ts")
      )
    }
  }.getOrDefault(emptyList())

  private fun serializeHistory(list: List<GameHistoryEntry>): String =
    JSONArray().apply {
      list.forEach { h ->
        put(
          JSONObject().apply {
            put("id", h.id)
            put("game", h.gameName)
            put("bet", h.betAmount)
            put("win", h.winAmount)
            put("sum", h.summary)
            put("isWin", h.isWin)
            put("ts", h.timestampMillis)
          }
        )
      }
    }.toString()

  private fun parseHistory(raw: String): List<GameHistoryEntry> = runCatching {
    val arr = JSONArray(raw)
    List(arr.length()) { i ->
      val o = arr.getJSONObject(i)
      GameHistoryEntry(
        id = o.optString("id"),
        gameName = o.optString("game"),
        betAmount = o.optLong("bet"),
        winAmount = o.optLong("win"),
        summary = o.optString("sum"),
        isWin = o.optBoolean("isWin"),
        timestampMillis = o.optLong("ts")
      )
    }
  }.getOrDefault(emptyList())

  private fun serializeNotifications(list: List<GamingNotification>): String =
    JSONArray().apply {
      list.forEach { n ->
        put(
          JSONObject().apply {
            put("id", n.id)
            put("title", n.title)
            put("msg", n.message)
            put("read", n.isRead)
            put("ts", n.timestampMillis)
          }
        )
      }
    }.toString()

  private fun parseNotifications(raw: String): List<GamingNotification> = runCatching {
    val arr = JSONArray(raw)
    List(arr.length()) { i ->
      val o = arr.getJSONObject(i)
      GamingNotification(
        id = o.optString("id"),
        title = o.optString("title"),
        message = o.optString("msg"),
        isRead = o.optBoolean("read"),
        timestampMillis = o.optLong("ts")
      )
    }
  }.getOrDefault(emptyList())

  private fun serializeTickets(list: List<SupportTicketEntry>): String =
    JSONArray().apply {
      list.forEach { t ->
        put(
          JSONObject().apply {
            put("id", t.id)
            put("sub", t.subject)
            put("msg", t.message)
            put("status", t.status)
            put("ts", t.timestampMillis)
          }
        )
      }
    }.toString()

  private fun parseTickets(raw: String): List<SupportTicketEntry> = runCatching {
    val arr = JSONArray(raw)
    List(arr.length()) { i ->
      val o = arr.getJSONObject(i)
      SupportTicketEntry(
        id = o.optString("id"),
        subject = o.optString("sub"),
        message = o.optString("msg"),
        status = o.optString("status"),
        timestampMillis = o.optLong("ts")
      )
    }
  }.getOrDefault(emptyList())

  companion object {
    @Volatile
    private var instances: MutableMap<String, LivoGamingStore> = mutableMapOf()

    fun get(context: Context, userId: String?): LivoGamingStore {
      val key = userId?.takeIf { it.isNotBlank() } ?: "guest"
      return instances[key] ?: synchronized(this) {
        instances.getOrPut(key) { LivoGamingStore(context.applicationContext, key) }
      }
    }
  }
}

fun formatDemoCoins(amount: Long): String {
  val sign = if (amount < 0) "-" else ""
  val abs = kotlin.math.abs(amount)
  return "$sign${String.format(java.util.Locale.US, "%,d", abs)}"
}
