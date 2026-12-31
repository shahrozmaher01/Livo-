package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.local.LivoDatabase
import com.example.data.model.CoinTransactionEntity
import com.example.data.model.UserEntity
import com.example.data.remote.cloud.FirestoreAuthManager
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.UUID

enum class LuckyBagStatus {
  ACTIVE,
  COMPLETED,
  EXPIRED,
  CANCELLED;

  companion object {
    fun fromString(raw: String?): LuckyBagStatus =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ACTIVE
  }
}

data class LuckyBagParticipant(
  val userId: String,
  val livoId: Long,
  val userName: String,
  val avatarUrl: String,
  val joinedAtMs: Long,
  val rewardAmount: Long = 0L
)

data class LuckyBagEvent(
  val eventId: String,
  val roomId: String,
  val roomName: String,
  val senderUid: String,
  val senderName: String,
  val senderAvatar: String,
  val eventTitle: String,
  val totalAmount: Long,
  val currencyType: String = "COINS", // COINS or DIAMONDS
  val participantLimit: Int = 20,
  val participantCount: Int = 0,
  val startTimeMs: Long,
  val endTimeMs: Long,
  val status: LuckyBagStatus = LuckyBagStatus.ACTIVE,
  val rewardDistribution: String = "RANDOM", // RANDOM | EQUAL
  val participants: Map<String, LuckyBagParticipant> = emptyMap()
) {
  fun remainingMillis(nowMs: Long = System.currentTimeMillis()): Long =
    (endTimeMs - nowMs).coerceAtLeast(0L)

  fun isCurrentlyActive(nowMs: Long = System.currentTimeMillis()): Boolean =
    status == LuckyBagStatus.ACTIVE && endTimeMs > nowMs

  fun isOpenReady(nowMs: Long = System.currentTimeMillis()): Boolean =
    status == LuckyBagStatus.ACTIVE &&
      nowMs >= endTimeMs &&
      nowMs < endTimeMs + LuckyBagEngine.OPEN_WINDOW_MS &&
      participantCount < participantLimit

  fun isExpiredAfterOpenWindow(nowMs: Long = System.currentTimeMillis()): Boolean =
    nowMs >= endTimeMs + LuckyBagEngine.OPEN_WINDOW_MS

  fun isVisibleInRoom(nowMs: Long = System.currentTimeMillis()): Boolean =
    status == LuckyBagStatus.ACTIVE &&
      nowMs < endTimeMs + LuckyBagEngine.OPEN_WINDOW_MS &&
      participantCount < participantLimit

  fun openWindowRemainingSec(nowMs: Long = System.currentTimeMillis()): Int {
    if (nowMs < endTimeMs) return 0
    val leftMs = (endTimeMs + LuckyBagEngine.OPEN_WINDOW_MS - nowMs).coerceAtLeast(0L)
    return ((leftMs + 999L) / 1000L).toInt()
  }

  fun unclaimedAmount(): Long {
    val claimed = participants.values.sumOf { it.rewardAmount }
    return (totalAmount - claimed).coerceAtLeast(0L)
  }

  fun hasUserJoined(userId: String): Boolean =
    userId.isNotBlank() && participants.containsKey(userId)
}

/**
 * Real-time Global Room Lucky Bag (LP) Event Engine.
 * - Creates Lucky Bags deducted atomically from real `CoinWalletEntity` (idempotent txId).
 * - Syncs active events in real time across Home, Rooms Hub, and Voice Rooms via Firestore `lucky_bags`.
 * - Enforces single participation per user per event.
 * - Distributes rewards idempotently when countdown finishes or room completes the event.
 */
class LuckyBagEngine(
  private val context: Context,
  private val database: LivoDatabase
) {
  companion object {
    private const val TAG = "LuckyBagEngine"
    const val COL_LUCKY_BAGS = "lucky_bags"
    const val COL_PARTICIPANTS = "participants"
    val PRESET_AMOUNTS = listOf(100_000L, 200_000L, 500_000L, 1_000_000L, 2_000_000L)
    val PRESET_DURATIONS_SEC = listOf(0, 15, 30, 60, 120, 180, 300)
    val PRESET_PARTICIPANTS = listOf(5, 10, 20, 50)
    const val MIN_AMOUNT_COINS = 100_000L
    const val OPEN_WINDOW_MS = 5_000L
    private val bagMutex = Mutex()

    /**
     * Computes a random Lucky Bag (LP) payout for the next opener/participant using
     * the double-average method so payouts vary across users, never go negative,
     * never exceed [remainingPool], and conserve the exact pool sum across all slots.
     */
    fun computeRandomLuckyBagShare(
      remainingPool: Long,
      remainingSlots: Int,
      random: kotlin.random.Random = kotlin.random.Random.Default
    ): Long {
      val safePool = remainingPool.coerceAtLeast(0L)
      if (safePool == 0L) return 0L
      if (remainingSlots <= 1) return safePool

      val minShare = if (safePool >= remainingSlots.toLong()) 1L else 0L
      val maxAllowedByReserve = safePool - minShare * (remainingSlots - 1).toLong()
      val average = safePool / remainingSlots.toLong()
      val upperBound = (average * 2L - minShare)
        .coerceAtMost(maxAllowedByReserve)
        .coerceAtLeast(minShare)
      return if (upperBound <= minShare) {
        minShare
      } else {
        random.nextLong(minShare, upperBound + 1L)
      }
    }
  }

  private val _allEvents = MutableStateFlow<List<LuckyBagEvent>>(emptyList())
  val allEvents: StateFlow<List<LuckyBagEvent>> = _allEvents.asStateFlow()

  private val _activeEvents = MutableStateFlow<List<LuckyBagEvent>>(emptyList())
  val activeEvents: StateFlow<List<LuckyBagEvent>> = _activeEvents.asStateFlow()

  private val _globalBannerEvent = MutableStateFlow<LuckyBagEvent?>(null)
  val globalBannerEvent: StateFlow<LuckyBagEvent?> = _globalBannerEvent.asStateFlow()
  private val announcedBannerIds = mutableSetOf<String>()

  private var listenerReg: ListenerRegistration? = null

  private val firestore: FirebaseFirestore?
    get() = runCatching {
      if (FirebaseApp.getApps(context).isNotEmpty()) FirebaseFirestore.getInstance() else null
    }.getOrNull()

  init {
    attachGlobalListener()
  }

  fun attachGlobalListener() {
    val db = firestore ?: return
    if (listenerReg != null) return
    listenerReg = runCatching {
      db.collection(COL_LUCKY_BAGS)
        .orderBy("startTime", Query.Direction.DESCENDING)
        .limit(40)
        .addSnapshotListener { snap, err ->
          if (err != null) {
            Log.w(TAG, "LuckyBag listener error: ${err.message}")
            return@addSnapshotListener
          }
          if (snap == null) return@addSnapshotListener
          val parsed = snap.documents.mapNotNull { doc -> parseEventDoc(doc.id, doc.data.orEmpty()) }
          mergeEvents(parsed)
        }
    }.getOrNull()
  }

  private fun mergeEvents(incoming: List<LuckyBagEvent>) {
    val now = System.currentTimeMillis()
    val byId = _allEvents.value.associateBy { it.eventId }.toMutableMap()
    var newestFresh: LuckyBagEvent? = null
    incoming.forEach { ev ->
      val isNew = !byId.containsKey(ev.eventId)
      byId[ev.eventId] = ev
      if (isNew && ev.status == LuckyBagStatus.ACTIVE && (now - ev.startTimeMs) in -2_000L..15_000L) {
        if (announcedBannerIds.add(ev.eventId)) {
          if (newestFresh == null || ev.startTimeMs > newestFresh!!.startTimeMs) {
            newestFresh = ev
          }
        }
      }
    }
    val sorted = byId.values.sortedByDescending { it.startTimeMs }
    _allEvents.value = sorted
    _activeEvents.value = sorted.filter { it.isVisibleInRoom(now) }
    newestFresh?.let { _globalBannerEvent.value = it }
  }

  fun dismissGlobalBanner(eventId: String) {
    if (_globalBannerEvent.value?.eventId == eventId) {
      _globalBannerEvent.value = null
    }
  }

  fun pruneExpiredEvents() {
    val now = System.currentTimeMillis()
    _activeEvents.value = _allEvents.value.filter { it.isVisibleInRoom(now) }
  }

  /**
   * Automatically removes Lucky Bags whose 5-second post-countdown OPEN window has elapsed
   * and credits any unclaimed leftover coins into Official Panel -> Coin Profit (idempotent).
   */
  suspend fun expireAndSettleUnclaimedBags(
    coinEconomy: CoinEconomyEngine
  ) = withContext(Dispatchers.IO) {
    bagMutex.withLock {
      val now = System.currentTimeMillis()
      val toExpire = _allEvents.value.filter {
        it.status == LuckyBagStatus.ACTIVE && it.isExpiredAfterOpenWindow(now)
      }
      if (toExpire.isEmpty()) {
        _activeEvents.value = _allEvents.value.filter { it.isVisibleInRoom(now) }
        return@withContext
      }
      val updatedList = mutableListOf<LuckyBagEvent>()
      toExpire.forEach { ev ->
        val claimed = ev.participants.values.sumOf { it.rewardAmount }
        val unclaimed = (ev.totalAmount - claimed).coerceAtLeast(0L)
        if (unclaimed > 0L) {
          val senderUser = database.userDao().getUserById(ev.senderUid)
          coinEconomy.recordUnclaimedLuckyBagProfit(
            eventId = ev.eventId,
            senderUserId = ev.senderUid,
            senderLivoId = senderUser?.livoId ?: 0L,
            senderName = senderUser?.nickname?.ifBlank { ev.senderName } ?: ev.senderName,
            eventTitle = ev.eventTitle,
            totalAmount = ev.totalAmount,
            claimedAmount = claimed,
            unclaimedAmount = unclaimed,
            timestamp = now
          )
        }
        val expired = ev.copy(status = LuckyBagStatus.EXPIRED)
        updatedList.add(expired)
        pushStatusToFirestore(ev.eventId, LuckyBagStatus.EXPIRED)
      }
      if (updatedList.isNotEmpty()) {
        mergeEvents(updatedList)
      }
    }
  }

  fun activeEventsForRoom(roomId: String): List<LuckyBagEvent> {
    val now = System.currentTimeMillis()
    return _allEvents.value.filter { it.roomId == roomId && it.isVisibleInRoom(now) }
  }

  fun latestEventForId(eventId: String): LuckyBagEvent? =
    _allEvents.value.firstOrNull { it.eventId == eventId }

  private val _pendingPopupEventId = MutableStateFlow<String?>(null)
  val pendingPopupEventId: StateFlow<String?> = _pendingPopupEventId.asStateFlow()

  fun requestOpenPopup(eventId: String) {
    _pendingPopupEventId.value = eventId
  }

  fun consumePendingPopup(roomId: String): LuckyBagEvent? {
    val id = _pendingPopupEventId.value ?: return null
    val ev = _allEvents.value.firstOrNull { it.eventId == id && it.roomId == roomId }
    if (ev != null) _pendingPopupEventId.value = null
    return ev
  }

  /**
   * Creates a new Room Lucky Bag event after atomically debiting the creator's real LIVO wallet.
   */
  suspend fun createLuckyBag(
    sender: UserEntity,
    roomId: String,
    roomName: String,
    eventTitle: String,
    totalAmount: Long,
    participantLimit: Int,
    durationSec: Int,
    currencyType: String = "COINS",
    rewardDistribution: String = "RANDOM",
    txId: String = "LP-${UUID.randomUUID().toString().replace("-", "").take(12).uppercase()}"
  ): Result<LuckyBagEvent> = withContext(Dispatchers.IO) {
    val safeTitle = eventTitle.trim().ifBlank { "${sender.nickname.ifBlank { "Host" }}'s Lucky Bag" }
    val safeLimit = participantLimit.coerceIn(2, 50)
    val safeDurSec = durationSec.coerceIn(0, 3600)
    if (totalAmount < MIN_AMOUNT_COINS) {
      return@withContext Result.failure(IllegalArgumentException("Lucky Bag starts from 100,000 coins."))
    }
    if (roomId.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("A valid voice room is required."))
    }

    bagMutex.withLock {
      val existingTx = database.walletDao().getTransactionById(txId)
      if (existingTx != null) {
        return@withContext Result.failure(IllegalStateException("Duplicate Lucky Bag transaction prevented."))
      }

      val wallet = database.walletDao().getWallet(sender.id)
        ?: return@withContext Result.failure(IllegalStateException("Wallet not found. Please open Wallet first."))

      if (wallet.balance < totalAmount) {
        return@withContext Result.failure(
          IllegalStateException("Insufficient Coins balance to create Lucky Bag.")
        )
      }

      val now = System.currentTimeMillis()
      val updatedWallet = wallet.copy(
        balance = wallet.balance - totalAmount,
        totalSpent = wallet.totalSpent + totalAmount
      )

      val debitTx = CoinTransactionEntity(
        transactionId = txId,
        userId = sender.id,
        amount = -totalAmount,
        balanceBefore = wallet.balance,
        balanceAfter = updatedWallet.balance,
        type = "LUCKY_BAG_CREATE",
        description = "Lucky Bag in $roomName • $safeTitle",
        timestamp = now
      )
      database.walletDao().insertOrUpdateWallet(updatedWallet)
      database.walletDao().insertTransaction(debitTx)

      val eventId = "lp_${txId.lowercase()}"
      val event = LuckyBagEvent(
        eventId = eventId,
        roomId = roomId,
        roomName = roomName.ifBlank { "Voice Room" },
        senderUid = sender.id,
        senderName = sender.nickname.ifBlank { "MILO Host" },
        senderAvatar = sender.avatarUrl,
        eventTitle = safeTitle,
        totalAmount = totalAmount,
        currencyType = "COINS",
        participantLimit = safeLimit,
        participantCount = 0,
        startTimeMs = now,
        endTimeMs = now + safeDurSec * 1000L,
        status = LuckyBagStatus.ACTIVE,
        rewardDistribution = rewardDistribution
      )
      announcedBannerIds.add(eventId)
      mergeEvents(listOf(event))
      _globalBannerEvent.value = event
      pushEventToFirestore(event)
      Result.success(event)
    }
  }

  /**
   * Opens a finished Lucky Bag (endTimeMs <= now) when the user explicitly taps OPEN.
   * Coins are credited ONLY when the user taps OPEN, never automatically.
   */
  suspend fun openAndClaimLuckyBag(
    eventId: String,
    user: UserEntity
  ): Result<Pair<LuckyBagEvent, Long>> = withContext(Dispatchers.IO) {
    bagMutex.withLock {
      val current = _allEvents.value.firstOrNull { it.eventId == eventId }
        ?: return@withContext Result.failure(IllegalStateException("Lucky Bag not found."))
      val now = System.currentTimeMillis()
      if (current.endTimeMs > now) {
        return@withContext Result.failure(IllegalStateException("Please wait until the countdown reaches 0s."))
      }
      if (current.isExpiredAfterOpenWindow(now)) {
        return@withContext Result.failure(IllegalStateException("This Lucky Bag expired after 5 seconds."))
      }
      val existingEntry = current.participants[user.id]
      if (existingEntry != null) {
        return@withContext Result.failure(IllegalStateException("You already opened this bag (+${existingEntry.rewardAmount} coins)."))
      }
      if (current.status != LuckyBagStatus.ACTIVE || current.participants.size >= current.participantLimit) {
        return@withContext Result.failure(IllegalStateException("All Lucky Bag shares have been opened."))
      }

      val alreadyClaimed = current.participants.values.sumOf { it.rewardAmount }
      val remainingPool = (current.totalAmount - alreadyClaimed).coerceAtLeast(0L)
      val remainingSlots = (current.participantLimit - current.participants.size).coerceAtLeast(1)
      val share = if (current.rewardDistribution.equals("EQUAL", ignoreCase = true)) {
        val equalShare = (remainingPool / remainingSlots).coerceAtLeast(if (remainingPool > 0L) 1L else 0L)
        if (remainingSlots == 1) remainingPool else equalShare.coerceAtMost(remainingPool)
      } else {
        computeRandomLuckyBagShare(remainingPool, remainingSlots)
      }

      val rwdTxId = "LPRWD-$eventId-${user.id}"
      if (database.walletDao().getTransactionById(rwdTxId) == null) {
        val w = database.walletDao().getWallet(user.id)
          ?: return@withContext Result.failure(IllegalStateException("Wallet not found."))
        val nw = w.copy(balance = w.balance + share)
        database.walletDao().insertOrUpdateWallet(nw)
        database.walletDao().insertTransaction(
          CoinTransactionEntity(
            transactionId = rwdTxId,
            userId = user.id,
            amount = share,
            balanceBefore = w.balance,
            balanceAfter = nw.balance,
            type = "LUCKY_BAG_REWARD",
            description = "Opened Lucky Bag • ${current.eventTitle}",
            timestamp = now
          )
        )
      }

      val entry = LuckyBagParticipant(
        userId = user.id,
        livoId = user.livoId,
        userName = user.nickname.ifBlank { "Player" },
        avatarUrl = user.avatarUrl,
        joinedAtMs = now,
        rewardAmount = share
      )
      val updatedParticipants = current.participants + (user.id to entry)
      val nextStatus = if (updatedParticipants.size >= current.participantLimit) {
        LuckyBagStatus.COMPLETED
      } else {
        LuckyBagStatus.ACTIVE
      }
      val updated = current.copy(
        participants = updatedParticipants,
        participantCount = updatedParticipants.size,
        status = nextStatus
      )
      mergeEvents(listOf(updated))

      firestore?.let { db ->
        runCatching {
          val ref = db.collection(COL_LUCKY_BAGS).document(eventId)
          ref.collection(COL_PARTICIPANTS).document(user.id).set(
            hashMapOf(
              "userId" to entry.userId,
              "livoId" to entry.livoId,
              "userName" to entry.userName,
              "avatarUrl" to entry.avatarUrl,
              "joinedAtMs" to entry.joinedAtMs,
              "rewardAmount" to share
            )
          ).await()
          ref.update(
            mapOf(
              "participantCount" to updated.participantCount,
              "status" to updated.status.name,
              "participants.${user.id}" to hashMapOf(
                "userId" to entry.userId,
                "livoId" to entry.livoId,
                "userName" to entry.userName,
                "avatarUrl" to entry.avatarUrl,
                "joinedAtMs" to entry.joinedAtMs,
                "rewardAmount" to share
              )
            )
          ).await()
        }.onFailure {
          Log.w(TAG, "LuckyBag open sync deferred: ${it.message}")
        }
      }
      Result.success(updated to share)
    }
  }

  /**
   * Registers the authenticated user once inside the active Lucky Bag event.
   */
  suspend fun participateInLuckyBag(
    eventId: String,
    user: UserEntity
  ): Result<LuckyBagEvent> = withContext(Dispatchers.IO) {
    bagMutex.withLock {
      val current = _allEvents.value.firstOrNull { it.eventId == eventId }
        ?: return@withContext Result.failure(IllegalStateException("Lucky Bag event not found."))
      val now = System.currentTimeMillis()
      if (!current.isCurrentlyActive(now)) {
        return@withContext Result.failure(IllegalStateException("This Lucky Bag event has already ended."))
      }
      if (current.hasUserJoined(user.id)) {
        return@withContext Result.failure(IllegalStateException("You have already joined this Lucky Bag."))
      }
      if (current.participants.size >= current.participantLimit) {
        return@withContext Result.failure(IllegalStateException("This Lucky Bag is already full."))
      }

      val entry = LuckyBagParticipant(
        userId = user.id,
        livoId = user.livoId,
        userName = user.nickname.ifBlank { "Player" },
        avatarUrl = user.avatarUrl,
        joinedAtMs = now
      )
      val updatedParticipants = current.participants + (user.id to entry)
      val updated = current.copy(
        participants = updatedParticipants,
        participantCount = updatedParticipants.size
      )
      mergeEvents(listOf(updated))

      firestore?.let { db ->
        runCatching {
          val ref = db.collection(COL_LUCKY_BAGS).document(eventId)
          ref.collection(COL_PARTICIPANTS).document(user.id).set(
            hashMapOf(
              "userId" to entry.userId,
              "livoId" to entry.livoId,
              "userName" to entry.userName,
              "avatarUrl" to entry.avatarUrl,
              "joinedAtMs" to entry.joinedAtMs,
              "rewardAmount" to 0L
            )
          ).await()
          ref.update(
            mapOf(
              "participantCount" to updated.participantCount,
              "participants.${user.id}" to hashMapOf(
                "userId" to entry.userId,
                "livoId" to entry.livoId,
                "userName" to entry.userName,
                "avatarUrl" to entry.avatarUrl,
                "joinedAtMs" to entry.joinedAtMs,
                "rewardAmount" to 0L
              )
            )
          ).await()
        }.onFailure {
          Log.w(TAG, "LuckyBag participation sync deferred: ${it.message}")
        }
      }
      Result.success(updated)
    }
  }

  /**
   * Distributes rewards when an event finishes.
   * Uses idempotent `LPRWD-{eventId}-{userId}` transaction IDs so rewards can never be credited twice.
   */
  suspend fun finalizeAndDistributeRewards(
    eventId: String,
    currentUserId: String
  ): Result<Long> = withContext(Dispatchers.IO) {
    bagMutex.withLock {
      val current = _allEvents.value.firstOrNull { it.eventId == eventId }
        ?: return@withContext Result.failure(IllegalStateException("Lucky Bag not found."))
      if (current.status == LuckyBagStatus.COMPLETED || current.status == LuckyBagStatus.CANCELLED) {
        val existingShare = current.participants[currentUserId]?.rewardAmount ?: 0L
        return@withContext Result.success(existingShare)
      }

      val now = System.currentTimeMillis()
      if (current.endTimeMs > now) {
        return@withContext Result.failure(IllegalStateException("Event countdown is still running."))
      }

      val participantsList = current.participants.values.toList()
      if (participantsList.isEmpty()) {
        // Auto-refund creator if zero participants joined
        val refundTxId = "LPREF-$eventId"
        if (currentUserId == current.senderUid && database.walletDao().getTransactionById(refundTxId) == null) {
          val w = database.walletDao().getWallet(current.senderUid)
          if (w != null) {
            val isDiamonds = current.currencyType.equals("DIAMONDS", ignoreCase = true)
            val nw = if (isDiamonds) w.copy(diamondBalance = w.diamondBalance + current.totalAmount)
            else w.copy(balance = w.balance + current.totalAmount)
            database.walletDao().insertOrUpdateWallet(nw)
            database.walletDao().insertTransaction(
              CoinTransactionEntity(
                transactionId = refundTxId,
                userId = current.senderUid,
                amount = current.totalAmount,
                balanceBefore = w.balance,
                balanceAfter = nw.balance,
                type = "LUCKY_BAG_REFUND",
                description = "Unclaimed Lucky Bag refund: ${current.eventTitle}",
                timestamp = now
              )
            )
          }
        }
        val expired = current.copy(status = LuckyBagStatus.EXPIRED)
        mergeEvents(listOf(expired))
        pushStatusToFirestore(eventId, LuckyBagStatus.EXPIRED)
        return@withContext Result.success(0L)
      }

      val rewardedMap = mutableMapOf<String, LuckyBagParticipant>()
      var remainingPool = current.totalAmount.coerceAtLeast(0L)
      var remainingSlots = participantsList.size
      var myReward = 0L

      participantsList.forEach { p ->
        val share = if (current.rewardDistribution.equals("EQUAL", ignoreCase = true)) {
          val equalShare = (remainingPool / remainingSlots.coerceAtLeast(1)).coerceAtLeast(if (remainingPool > 0L) 1L else 0L)
          if (remainingSlots <= 1) remainingPool else equalShare.coerceAtMost(remainingPool)
        } else {
          computeRandomLuckyBagShare(remainingPool, remainingSlots)
        }
        remainingPool = (remainingPool - share).coerceAtLeast(0L)
        remainingSlots = (remainingSlots - 1).coerceAtLeast(0)
        rewardedMap[p.userId] = p.copy(rewardAmount = share)
        if (p.userId == currentUserId) {
          myReward = share
          val rwdTxId = "LPRWD-$eventId-$currentUserId"
          if (database.walletDao().getTransactionById(rwdTxId) == null) {
            val w = database.walletDao().getWallet(currentUserId)
            if (w != null) {
              val isDiamonds = current.currencyType.equals("DIAMONDS", ignoreCase = true)
              val nw = if (isDiamonds) w.copy(diamondBalance = w.diamondBalance + share)
              else w.copy(balance = w.balance + share)
              database.walletDao().insertOrUpdateWallet(nw)
              database.walletDao().insertTransaction(
                CoinTransactionEntity(
                  transactionId = rwdTxId,
                  userId = currentUserId,
                  amount = share,
                  balanceBefore = w.balance,
                  balanceAfter = nw.balance,
                  type = "LUCKY_BAG_REWARD",
                  description = "Lucky Bag Reward • ${current.eventTitle}",
                  timestamp = now
                )
              )
            }
          }
        }
      }

      val completed = current.copy(
        status = LuckyBagStatus.COMPLETED,
        participants = rewardedMap,
        participantCount = rewardedMap.size
      )
      mergeEvents(listOf(completed))
      pushStatusToFirestore(eventId, LuckyBagStatus.COMPLETED)
      Result.success(myReward)
    }
  }

  private fun pushEventToFirestore(ev: LuckyBagEvent) {
    val db = firestore ?: return
    val authUid = FirestoreAuthManager.currentFirebaseUserOrNull(context)?.uid ?: ev.senderUid
    runCatching {
      db.collection(COL_LUCKY_BAGS).document(ev.eventId).set(
        hashMapOf(
          "eventId" to ev.eventId,
          "roomId" to ev.roomId,
          "roomName" to ev.roomName,
          "senderUid" to ev.senderUid,
          "authUid" to authUid,
          "senderName" to ev.senderName,
          "senderAvatar" to ev.senderAvatar,
          "eventTitle" to ev.eventTitle,
          "totalAmount" to ev.totalAmount,
          "currencyType" to ev.currencyType,
          "participantLimit" to ev.participantLimit,
          "participantCount" to ev.participantCount,
          "startTime" to ev.startTimeMs,
          "endTime" to ev.endTimeMs,
          "status" to ev.status.name,
          "rewardDistribution" to ev.rewardDistribution,
          "participants" to emptyMap<String, Any>(),
          "serverTimestamp" to FieldValue.serverTimestamp()
        )
      )
    }.onFailure {
      Log.w(TAG, "LuckyBag cloud create deferred: ${it.message}")
    }
  }

  private fun pushStatusToFirestore(eventId: String, status: LuckyBagStatus) {
    val db = firestore ?: return
    runCatching {
      db.collection(COL_LUCKY_BAGS).document(eventId).update("status", status.name)
    }
  }

  @Suppress("UNCHECKED_CAST")
  private fun parseEventDoc(docId: String, data: Map<String, Any>): LuckyBagEvent? {
    val roomId = (data["roomId"] as? String).orEmpty()
    if (roomId.isBlank()) return null
    val rawParts = data["participants"] as? Map<String, Any> ?: emptyMap()
    val parsedParts = mutableMapOf<String, LuckyBagParticipant>()
    rawParts.forEach { (uid, raw) ->
      val m = raw as? Map<String, Any> ?: return@forEach
      parsedParts[uid] = LuckyBagParticipant(
        userId = (m["userId"] as? String) ?: uid,
        livoId = (m["livoId"] as? Number)?.toLong() ?: 0L,
        userName = (m["userName"] as? String).orEmpty(),
        avatarUrl = (m["avatarUrl"] as? String).orEmpty(),
        joinedAtMs = (m["joinedAtMs"] as? Number)?.toLong() ?: 0L,
        rewardAmount = (m["rewardAmount"] as? Number)?.toLong() ?: 0L
      )
    }
    return LuckyBagEvent(
      eventId = (data["eventId"] as? String) ?: docId,
      roomId = roomId,
      roomName = (data["roomName"] as? String).orEmpty().ifBlank { "Voice Room" },
      senderUid = (data["senderUid"] as? String).orEmpty(),
      senderName = (data["senderName"] as? String).orEmpty().ifBlank { "Host" },
      senderAvatar = (data["senderAvatar"] as? String).orEmpty(),
      eventTitle = (data["eventTitle"] as? String).orEmpty().ifBlank { "Lucky Bag" },
      totalAmount = (data["totalAmount"] as? Number)?.toLong() ?: 0L,
      currencyType = (data["currencyType"] as? String).orEmpty().ifBlank { "COINS" },
      participantLimit = (data["participantLimit"] as? Number)?.toInt() ?: 20,
      participantCount = (data["participantCount"] as? Number)?.toInt() ?: parsedParts.size,
      startTimeMs = (data["startTime"] as? Number)?.toLong() ?: 0L,
      endTimeMs = (data["endTime"] as? Number)?.toLong() ?: 0L,
      status = LuckyBagStatus.fromString(data["status"] as? String),
      rewardDistribution = (data["rewardDistribution"] as? String).orEmpty().ifBlank { "RANDOM" },
      participants = parsedParts
    )
  }

  fun dispose() {
    listenerReg?.remove()
    listenerReg = null
  }
}
