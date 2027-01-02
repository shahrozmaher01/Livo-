package com.example.data.arcade

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.example.data.local.LivoDatabase
import com.example.data.model.CoinTransactionEntity
import com.example.data.model.CoinWalletEntity
import com.example.data.remote.cloud.FirestoreAuthManager
import com.example.data.repository.LivoRepository
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

/**
 * Shared real-coin chip denominations required across Roulette and all 8 LIVO games.
 */
object LivoGameBettingChips {
  val AMOUNTS: List<Long> = listOf(50_000L, 100_000L, 500_000L, 1_000_000L, 5_000_000L, 20_000_000L)
  val SPIN_AMOUNTS: List<Long> = listOf(10_000L, 50_000L, 100_000L, 500_000L, 1_000_000L, 5_000_000L, 20_000_000L)

  fun formatShort(amount: Long): String = when {
    amount >= 1_000_000L && amount % 1_000_000L == 0L -> "${amount / 1_000_000L}M"
    amount >= 1_000_000L -> String.format(Locale.US, "%.1fM", amount / 1_000_000.0)
    amount >= 1_000L && amount % 1_000L == 0L -> "${amount / 1_000L}K"
    amount >= 1_000L -> String.format(Locale.US, "%.1fK", amount / 1_000.0)
    else -> amount.toString()
  }

  fun formatFull(amount: Long): String = String.format(Locale.US, "%,d", amount)
}

/**
 * Single source of truth for the 8 LIVO voice-room & lobby games in exact required order:
 * 1. Tiger Dragon, 2. Teen Patti, 3. Roulette Wheel, 4. Rocket,
 * 5. Football, 6. Animal, 7. Fruit Wheel, 8. Royal Spin.
 */
enum class LivoCentralGameId(
  val orderIndex: Int,
  val key: String,
  val displayName: String,
  val subtitle: String,
  val arcadeGameId: ArcadeGameId? = null
) {
  TIGER_DRAGON(1, "tiger_dragon", "Dragon Tight", "Live Card Duel", null),
  TEEN_PATTI(2, "teen_patti", "Teen Patti", "Classic 3-Card Table", null),
  ROULETTE(3, "livo_roulette", "Roulette Wheel", "European 3D Wheel", ArcadeGameId.ROULETTE),
  ROCKET(4, "livo_rocket_flight", "Rocket", "Flight Multiplier", ArcadeGameId.ROCKET_FLIGHT),
  FOOTBALL(5, "livo_glory_cup", "FIFA", "FIFA Match Pick", ArcadeGameId.GLORY_CUP),
  ANIMAL(6, "livo_animal_wheel", "Greedy cat", "8-Animal Wheel", ArcadeGameId.ANIMAL_WHEEL),
  FRUIT_WHEEL(7, "livo_fruit_wheel", "Lukey 77", "Classic Luck Spin", ArcadeGameId.FRUIT_WHEEL),
  ROYAL_SPIN(8, "livo_royal_spin", "Lion greedy", "Royal Lion Wheel", ArcadeGameId.ROYAL_SPIN),
  FRUIT_JACKPOT(9, "fruit_jackpot", "Fruit Jackpot", "3x3 Fruit Party", null),
  BOUNTY_FOOTBALL(10, "bounty_football", "Bounty football", "Club Wheel Pick", null),
  CLEOPATRA(11, "cleopatra_slot", "Cleopatra", "5x4 Egypt Spin", null),
  MR_RICH(12, "mr_rich_slot", "Mr Rich", "5x3 Vault Spin", null),
  BIG_EATER(13, "big_eater", "Big Eater", "8-Food Board", null),
  OLYMPUS(14, "olympus_slot", "Olympus", "6x5 Zeus Tumble", null),
  FARRIS_WHEEL(15, "farris_wheel", "Farris wheel", "8-Cabin Night Wheel", null);

  companion object {
    val ORDERED: List<LivoCentralGameId> = listOf(
      FRUIT_JACKPOT,
      BOUNTY_FOOTBALL,
      CLEOPATRA,
      MR_RICH,
      BIG_EATER,
      OLYMPUS,
      FARRIS_WHEEL,
      FOOTBALL,
      FRUIT_WHEEL,
      ROYAL_SPIN,
      TIGER_DRAGON,
      TEEN_PATTI,
      ANIMAL
    )
    fun fromKey(key: String?): LivoCentralGameId? = entries.firstOrNull { it.key == key }
  }
}

data class GameBetReceipt(
  val txId: String,
  val gameId: String,
  val roundId: String,
  val totalAmount: Long,
  val balanceAfter: Long,
  val selectionsSummary: String,
  val timestampMs: Long
)

data class GameSettlementReceipt(
  val txId: String,
  val betTxId: String,
  val gameId: String,
  val roundId: String,
  val stakeAmount: Long,
  val wonAmount: Long,
  val isWin: Boolean,
  val balanceAfter: Long,
  val summary: String
)

data class GameBetHistoryRecord(
  val txId: String,
  val gameId: String,
  val roundId: String,
  val selectionsSummary: String,
  val stakeAmount: Long,
  val wonAmount: Long,
  val status: String, // PENDING, WIN, LOSE, REFUNDED
  val timestampMs: Long
)

/**
 * Universal real-wallet transaction engine shared by ALL 8 LIVO games.
 * - Uses the existing `CoinWalletEntity` and `CoinTransactionEntity` inside `LivoDatabase.walletDao()`.
 * - Zero fake balances, zero demo coin stores, zero separate game wallets.
 * - Atomic mutex + idempotency `txId` checks prevent double-debits or duplicate payouts.
 * - Records pending bets locally so unexpected disconnects safely reconcile (never stuck or double-charged).
 * - Mirrors confirmed ledger entries and wallet balances to Firestore when Firebase is initialized.
 */
class LivoGameWalletEngine(
  private val context: Context,
  private val database: LivoDatabase,
  private val repositoryProvider: (() -> LivoRepository)? = null
) {
  companion object {
    private const val TAG = "LivoGameWalletEngine"
    private const val PREFS_PENDING = "livo_game_pending_bets"
    private const val KEY_PENDING_JSON = "pending_bets_json"
    private const val KEY_HISTORY_PREFIX = "bet_history_"
    private const val COL_GAME_TX = "game_wallet_transactions"
    private const val COL_WALLETS = "wallets"
    private val ledgerMutex = Mutex()
  }

  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_PENDING, Context.MODE_PRIVATE)

  private val _betHistoryByGame = MutableStateFlow<Map<String, List<GameBetHistoryRecord>>>(emptyMap())
  val betHistoryByGame: StateFlow<Map<String, List<GameBetHistoryRecord>>> = _betHistoryByGame.asStateFlow()

  private val firestore: FirebaseFirestore?
    get() = runCatching {
      if (FirebaseApp.getApps(context).isNotEmpty()) FirebaseFirestore.getInstance() else null
    }.getOrNull()

  fun observeRealWallet(userId: String): Flow<CoinWalletEntity?> {
    if (userId.isBlank()) return flowOf(null)
    return database.walletDao().observeWallet(userId)
  }

  fun getHistory(gameId: String, userId: String): List<GameBetHistoryRecord> {
    val key = "${gameId}__$userId"
    val cached = _betHistoryByGame.value[key]
    if (cached != null) return cached
    val loaded = loadHistoryFromPrefs(key)
    _betHistoryByGame.value = _betHistoryByGame.value + (key to loaded)
    return loaded
  }

  suspend fun getCurrentBalance(userId: String): Long = withContext(Dispatchers.IO) {
    if (userId.isBlank()) return@withContext 0L
    database.walletDao().getWallet(userId)?.balance ?: 0L
  }

  /**
   * Atomically debits the user's real LIVO coin wallet once per `txId`.
   * Rejects insufficient balance, zero/negative amounts, unauthenticated users, and duplicate `txId`s.
   */
  suspend fun placeGameBet(
    userId: String,
    gameId: String,
    roundId: String,
    selections: Map<String, Long>,
    txId: String = "GBET-${gameId.take(8).uppercase()}-${roundId.take(12)}-${UUID.randomUUID().toString().take(8).uppercase()}"
  ): Result<GameBetReceipt> = withContext(Dispatchers.IO) {
    if (userId.isBlank()) {
      return@withContext Result.failure(IllegalStateException("Please sign in to place bets."))
    }
    val validSelections = selections.filterValues { it > 0L }
    if (validSelections.isEmpty()) {
      return@withContext Result.failure(IllegalArgumentException("Select at least one valid bet position."))
    }
    val totalAmount = validSelections.values.sum()
    if (totalAmount <= 0L) {
      return@withContext Result.failure(IllegalArgumentException("Bet amount must be greater than zero."))
    }

    ledgerMutex.withLock {
      // 1. Idempotency check
      val existingTx = database.walletDao().getTransactionById(txId)
      if (existingTx != null) {
        val bal = database.walletDao().getWallet(userId)?.balance ?: 0L
        return@withContext Result.success(
          GameBetReceipt(
            txId = txId,
            gameId = gameId,
            roundId = roundId,
            totalAmount = existingTx.amount,
            balanceAfter = bal,
            selectionsSummary = existingTx.description,
            timestampMs = existingTx.timestamp
          )
        )
      }

      // 2. Balance check against real CoinWalletEntity
      val wallet = database.walletDao().getWallet(userId)
        ?: return@withContext Result.failure(IllegalStateException("Real coin wallet not initialized. Please open Wallet first."))
      if (wallet.balance < totalAmount) {
        return@withContext Result.failure(
          IllegalStateException(
            "Insufficient balance. Need ${LivoGameBettingChips.formatFull(totalAmount)} coins, available ${LivoGameBettingChips.formatFull(wallet.balance)} coins."
          )
        )
      }

      val now = System.currentTimeMillis()
      val summary = validSelections.entries.joinToString(", ") { (pos, amt) ->
        "$pos:${LivoGameBettingChips.formatShort(amt)}"
      }
      val newBalance = wallet.balance - totalAmount
      val updatedWallet = wallet.copy(
        balance = newBalance,
        totalSpent = wallet.totalSpent + totalAmount
      )

      val coinTx = CoinTransactionEntity(
        transactionId = txId,
        userId = userId,
        amount = totalAmount,
        balanceBefore = wallet.balance,
        balanceAfter = newBalance,
        type = "GAME_BET",
        description = "$gameId [$roundId] • $summary",
        timestamp = now
      )

      database.walletDao().insertOrUpdateWallet(updatedWallet)
      database.walletDao().insertTransaction(coinTx)

      // Track pending bet for crash/disconnect reconciliation
      savePendingBet(userId, txId, gameId, roundId, totalAmount, summary, now)
      appendHistory(
        gameId = gameId,
        userId = userId,
        record = GameBetHistoryRecord(
          txId = txId,
          gameId = gameId,
          roundId = roundId,
          selectionsSummary = summary,
          stakeAmount = totalAmount,
          wonAmount = 0L,
          status = "PENDING",
          timestampMs = now
        )
      )

      syncWalletAndTxToFirestore(userId, updatedWallet, coinTx, gameId, roundId, "PENDING", 0L)

      Result.success(
        GameBetReceipt(
          txId = txId,
          gameId = gameId,
          roundId = roundId,
          totalAmount = totalAmount,
          balanceAfter = newBalance,
          selectionsSummary = summary,
          timestampMs = now
        )
      )
    }
  }

  /**
   * Atomically settles a confirmed bet once. Credits real `CoinWalletEntity` when `wonAmount > 0`.
   * Uses `settleTxId = "GWIN-$betTxId"` so the same bet can NEVER be settled twice.
   */
  suspend fun settleGamePayout(
    userId: String,
    betTxId: String,
    gameId: String,
    roundId: String,
    stakeAmount: Long,
    wonAmount: Long,
    isWin: Boolean,
    summary: String,
    isRefund: Boolean = false
  ): Result<GameSettlementReceipt> = withContext(Dispatchers.IO) {
    if (userId.isBlank()) {
      return@withContext Result.failure(IllegalStateException("Authentication required."))
    }
    val settleTxId = if (isRefund) "GREF-$betTxId" else "GWIN-$betTxId"
    val safeWon = wonAmount.coerceAtLeast(0L)

    ledgerMutex.withLock {
      val existingSettle = database.walletDao().getTransactionById(settleTxId)
      if (existingSettle != null) {
        val bal = database.walletDao().getWallet(userId)?.balance ?: 0L
        return@withContext Result.success(
          GameSettlementReceipt(
            txId = settleTxId,
            betTxId = betTxId,
            gameId = gameId,
            roundId = roundId,
            stakeAmount = stakeAmount,
            wonAmount = existingSettle.amount,
            isWin = isWin,
            balanceAfter = bal,
            summary = existingSettle.description
          )
        )
      }

      val wallet = database.walletDao().getWallet(userId)
        ?: return@withContext Result.failure(IllegalStateException("Wallet not found."))
      val now = System.currentTimeMillis()
      val newBalance = wallet.balance + safeWon
      val updatedWallet = if (safeWon > 0L) {
        wallet.copy(balance = newBalance)
      } else {
        wallet
      }

      val txType = when {
        isRefund -> "GAME_REFUND"
        safeWon > 0L -> "GAME_WIN"
        else -> "GAME_LOSE"
      }

      val settleTx = CoinTransactionEntity(
        transactionId = settleTxId,
        userId = userId,
        amount = safeWon,
        balanceBefore = wallet.balance,
        balanceAfter = newBalance,
        type = txType,
        description = "$gameId [$roundId] • $summary",
        timestamp = now
      )

      if (safeWon > 0L) {
        database.walletDao().insertOrUpdateWallet(updatedWallet)
      }
      database.walletDao().insertTransaction(settleTx)
      removePendingBet(betTxId)

      val statusLabel = when {
        isRefund -> "REFUNDED"
        isWin && safeWon > 0L -> "WIN"
        else -> "LOSE"
      }
      updateHistoryStatus(gameId, userId, betTxId, safeWon, statusLabel)

      syncWalletAndTxToFirestore(userId, updatedWallet, settleTx, gameId, roundId, statusLabel, safeWon)

      runCatching {
        repositoryProvider?.invoke()?.coinEconomy?.recordGameSettlementProfit(
          betTxId = betTxId,
          settleTxId = settleTxId,
          gameId = gameId,
          roundId = roundId,
          userId = userId,
          stakeAmount = stakeAmount,
          payoutAmount = safeWon,
          isRefund = isRefund,
          timestamp = now
        )
      }

      if (!isRefund && isWin && safeWon >= com.example.ui.components.GlobalAnnouncementBus.MIN_GAME_WIN_BANNER_COINS) {
        val repo = repositoryProvider?.invoke()
        val winner = repo?.getUserById(userId) ?: repo?.currentUser?.value?.takeIf { it.id == userId }
        val prettyGame = when {
          gameId.contains("fruit_jackpot", true) -> "Fruit Jackpot"
          gameId.contains("bounty_football", true) -> "Bounty football"
          gameId.contains("cleopatra", true) -> "Cleopatra"
          gameId.contains("mr_rich", true) -> "Mr Rich"
          gameId.contains("big_eater", true) -> "Big Eater"
          gameId.contains("olympus", true) -> "Olympus"
          gameId.contains("farris", true) -> "Farris wheel"
          gameId.contains("dragon", true) || gameId.contains("tiger", true) -> "Dragon Tight"
          gameId.contains("patti", true) -> "Teen Patti"
          gameId.contains("glory", true) || gameId.contains("football", true) || gameId.contains("fifa", true) -> "FIFA"
          gameId.contains("fruit", true) || gameId.contains("lukey", true) -> "Lukey 77"
          gameId.contains("royal", true) || gameId.contains("lion", true) -> "Lion greedy"
          gameId.contains("animal", true) || gameId.contains("greedy", true) -> "Greedy cat"
          else -> gameId.replace('_', ' ')
        }
        com.example.ui.components.GlobalAnnouncementBus.emitGameWinIfBig(
          userId = userId,
          userName = winner?.nickname?.ifBlank { "Player" } ?: "Player",
          userAvatar = winner?.photoBase64?.ifBlank { winner.avatarUrl }.orEmpty(),
          wonCoins = safeWon,
          gameId = gameId,
          gameName = prettyGame,
          roomId = repo?.currentRoom?.value?.id.orEmpty()
        )
      }

      Result.success(
        GameSettlementReceipt(
          txId = settleTxId,
          betTxId = betTxId,
          gameId = gameId,
          roundId = roundId,
          stakeAmount = stakeAmount,
          wonAmount = safeWon,
          isWin = isWin,
          balanceAfter = newBalance,
          summary = summary
        )
      )
    }
  }

  /**
   * Disconnect recovery: refunds any stale unresolved bet older than `staleAfterMs`
   * so players never lose coins to an interrupted round or network drop.
   */
  suspend fun reconcilePendingGameBets(
    userId: String,
    staleAfterMs: Long = 120_000L
  ): Int = withContext(Dispatchers.IO) {
    if (userId.isBlank()) return@withContext 0
    val now = System.currentTimeMillis()
    val pending = readPendingBets().filter { it.userId == userId && (now - it.timestampMs) >= staleAfterMs }
    var refundedCount = 0
    pending.forEach { p ->
      val res = settleGamePayout(
        userId = userId,
        betTxId = p.txId,
        gameId = p.gameId,
        roundId = p.roundId,
        stakeAmount = p.amount,
        wonAmount = p.amount,
        isWin = false,
        summary = "Auto-refund (interrupted round)",
        isRefund = true
      )
      if (res.isSuccess) refundedCount++
    }
    refundedCount
  }

  private fun syncWalletAndTxToFirestore(
    userId: String,
    wallet: CoinWalletEntity,
    tx: CoinTransactionEntity,
    gameId: String,
    roundId: String,
    status: String,
    wonAmount: Long
  ) {
    val db = firestore ?: return
    val authUid = FirestoreAuthManager.currentFirebaseUserOrNull(context)?.uid ?: userId
    runCatching {
      db.collection(COL_GAME_TX).document(tx.transactionId).set(
        hashMapOf(
          "transactionId" to tx.transactionId,
          "userId" to userId,
          "authUid" to authUid,
          "gameId" to gameId,
          "roundId" to roundId,
          "type" to tx.type,
          "amount" to tx.amount,
          "wonAmount" to wonAmount,
          "balanceAfter" to tx.balanceAfter,
          "description" to tx.description,
          "status" to status,
          "timestamp" to tx.timestamp,
          "serverTimestamp" to FieldValue.serverTimestamp()
        )
      )
      db.collection(COL_WALLETS).document(userId).set(
        hashMapOf(
          "userId" to userId,
          "balance" to wallet.balance,
          "diamondBalance" to wallet.diamondBalance,
          "totalRecharged" to wallet.totalRecharged,
          "totalSpent" to wallet.totalSpent,
          "updatedAt" to FieldValue.serverTimestamp()
        ),
        com.google.firebase.firestore.SetOptions.merge()
      )
    }.onFailure {
      Log.w(TAG, "Cloud wallet sync deferred: ${it.message}")
    }
  }

  private data class PendingBet(
    val userId: String,
    val txId: String,
    val gameId: String,
    val roundId: String,
    val amount: Long,
    val summary: String,
    val timestampMs: Long
  )

  private fun readPendingBets(): List<PendingBet> {
    val raw = prefs.getString(KEY_PENDING_JSON, null) ?: return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.getJSONObject(i)
          add(
            PendingBet(
              userId = o.getString("userId"),
              txId = o.getString("txId"),
              gameId = o.getString("gameId"),
              roundId = o.getString("roundId"),
              amount = o.getLong("amount"),
              summary = o.optString("summary", ""),
              timestampMs = o.getLong("timestampMs")
            )
          )
        }
      }
    }.getOrDefault(emptyList())
  }

  private fun savePendingBet(
    userId: String,
    txId: String,
    gameId: String,
    roundId: String,
    amount: Long,
    summary: String,
    timestampMs: Long
  ) {
    val updated = readPendingBets().filterNot { it.txId == txId } +
      PendingBet(userId, txId, gameId, roundId, amount, summary, timestampMs)
    writePendingBets(updated)
  }

  private fun removePendingBet(txId: String) {
    writePendingBets(readPendingBets().filterNot { it.txId == txId })
  }

  private fun writePendingBets(list: List<PendingBet>) {
    val arr = JSONArray()
    list.forEach { p ->
      arr.put(
        JSONObject().apply {
          put("userId", p.userId)
          put("txId", p.txId)
          put("gameId", p.gameId)
          put("roundId", p.roundId)
          put("amount", p.amount)
          put("summary", p.summary)
          put("timestampMs", p.timestampMs)
        }
      )
    }
    prefs.edit().putString(KEY_PENDING_JSON, arr.toString()).apply()
  }

  private fun appendHistory(gameId: String, userId: String, record: GameBetHistoryRecord) {
    val key = "${gameId}__$userId"
    val next = (listOf(record) + getHistory(gameId, userId)).distinctBy { it.txId }.take(60)
    _betHistoryByGame.value = _betHistoryByGame.value + (key to next)
    persistHistory(key, next)
  }

  private fun updateHistoryStatus(gameId: String, userId: String, txId: String, wonAmount: Long, status: String) {
    val key = "${gameId}__$userId"
    val current = getHistory(gameId, userId)
    val next = current.map { r ->
      if (r.txId == txId) r.copy(wonAmount = wonAmount, status = status) else r
    }
    _betHistoryByGame.value = _betHistoryByGame.value + (key to next)
    persistHistory(key, next)
  }

  private fun persistHistory(key: String, list: List<GameBetHistoryRecord>) {
    val arr = JSONArray()
    list.forEach { r ->
      arr.put(
        JSONObject().apply {
          put("txId", r.txId)
          put("gameId", r.gameId)
          put("roundId", r.roundId)
          put("selectionsSummary", r.selectionsSummary)
          put("stakeAmount", r.stakeAmount)
          put("wonAmount", r.wonAmount)
          put("status", r.status)
          put("timestampMs", r.timestampMs)
        }
      )
    }
    prefs.edit().putString("$KEY_HISTORY_PREFIX$key", arr.toString()).apply()
  }

  private fun loadHistoryFromPrefs(key: String): List<GameBetHistoryRecord> {
    val raw = prefs.getString("$KEY_HISTORY_PREFIX$key", null) ?: return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.getJSONObject(i)
          add(
            GameBetHistoryRecord(
              txId = o.getString("txId"),
              gameId = o.getString("gameId"),
              roundId = o.getString("roundId"),
              selectionsSummary = o.optString("selectionsSummary", ""),
              stakeAmount = o.getLong("stakeAmount"),
              wonAmount = o.optLong("wonAmount", 0L),
              status = o.optString("status", "PENDING"),
              timestampMs = o.optLong("timestampMs", 0L)
            )
          )
        }
      }
    }.getOrDefault(emptyList())
  }
}
