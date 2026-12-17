package com.example.data.repository

import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.remote.cloud.LivoCloudWriters
import com.example.data.remote.cloud.sendRoomEmojiEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

class EmojiReactionEngine(
  private val database: LivoDatabase,
  private val getCurrentUser: () -> UserEntity?,
  private val roomEngineProvider: () -> RoomRepositoryEngine,
  private val cloudWriters: () -> LivoCloudWriters? = { null }
) {
  private val dao = database.emojiDao()
  private val engineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
  private val processedEventIds = LinkedHashSet<String>()

  private val _activeReactionsByRoom = MutableStateFlow<Map<String, List<RoomEmojiEventEntity>>>(emptyMap())
  val activeReactionsByRoom: StateFlow<Map<String, List<RoomEmojiEventEntity>>> = _activeReactionsByRoom.asStateFlow()

  private val expiryJobsByUser = mutableMapOf<String, Job>()

  fun observeRecentEmojiStats(userId: String): Flow<List<EmojiUsageStatEntity>> =
    dao.observeRecentEmojiStats(userId)

  fun observeFrequentEmojiStats(userId: String): Flow<List<EmojiUsageStatEntity>> =
    dao.observeFrequentEmojiStats(userId)

  /**
   * Authoritative sender-UID keyed reactions for voice room DP overlays.
   * Ensures an emoji animation ALWAYS stays attached exclusively to the sender's DP,
   * never migrating to another user if seats are swapped.
   */
  fun observeActiveUserReactions(roomId: String): Flow<Map<String, RoomEmojiEventEntity>> =
    activeReactionsByRoom.map { map ->
      val list = map[roomId].orEmpty()
      val byUser = linkedMapOf<String, RoomEmojiEventEntity>()
      list.filter { it.eventStatus == "ACTIVE" && it.userId.isNotBlank() }.forEach { ev ->
        byUser[ev.userId] = ev
      }
      byUser
    }

  fun observePlayingUsers(roomId: String): Flow<Set<String>> =
    observeActiveUserReactions(roomId).map { it.keys }

  fun observeActiveSeatReactions(roomId: String): Flow<Map<Int, RoomEmojiEventEntity>> =
    activeReactionsByRoom.map { map ->
      val list = map[roomId].orEmpty()
      val bySeat = linkedMapOf<Int, RoomEmojiEventEntity>()
      list.filter { it.eventStatus == "ACTIVE" && it.seatIndex >= 0 }.forEach { ev ->
        bySeat[ev.seatIndex] = ev
      }
      bySeat
    }

  fun observeActiveAudienceReactions(roomId: String): Flow<List<RoomEmojiEventEntity>> =
    activeReactionsByRoom.map { map ->
      map[roomId].orEmpty()
        .filter { it.eventStatus == "ACTIVE" && it.seatIndex < 0 }
        .distinctBy { it.userId }
        .takeLast(4)
    }

  suspend fun sendBuiltInEmoji(
    roomId: String,
    item: LivoBuiltInEmojiItem,
    emitLargeReaction: Boolean = item.isLargeReactionSupported
  ): Result<RoomEmojiEventEntity> = sendEmojiInternal(
    roomId = roomId,
    emojiId = item.emojiId,
    emojiSymbol = item.symbol,
    emojiName = item.name,
    category = item.category.key,
    mediaUrl = "",
    animationUrl = item.animationUrl,
    mimeType = if (item.animationUrl.endsWith(".json", ignoreCase = true)) "application/json" else "image/png",
    isAnimated = emitLargeReaction,
    animationStyle = item.animationStyle.name,
    emitLargeReaction = emitLargeReaction
  )

  suspend fun sendCustomEmoji(
    roomId: String,
    custom: CustomEmojiEntity,
    activeVipLevel: Int
  ): Result<RoomEmojiEventEntity> = withContext(Dispatchers.IO) {
    if (!custom.isEnabled) {
      return@withContext Result.failure(IllegalStateException("This emoji is currently disabled"))
    }
    if (custom.accessType == "VIP" && activeVipLevel < custom.minVipLevel.coerceAtLeast(1)) {
      return@withContext Result.failure(IllegalStateException("Requires VIP ${custom.minVipLevel.coerceAtLeast(1)}"))
    }
    if (custom.accessType == "PAID" && custom.coinPrice > 0L) {
      val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      val wallet = database.walletDao().getWallet(actor.id)
        ?: return@withContext Result.failure(IllegalStateException("Wallet not found"))
      if (wallet.balance < custom.coinPrice) {
        return@withContext Result.failure(IllegalStateException("Insufficient coins (${custom.coinPrice} required)"))
      }
      val now = System.currentTimeMillis()
      val updatedWallet = wallet.copy(
        balance = wallet.balance - custom.coinPrice,
        totalSpent = wallet.totalSpent + custom.coinPrice,
        updatedAt = now
      )
      database.walletDao().insertOrUpdateWallet(updatedWallet)
      val tx = CoinTransactionEntity(
        transactionId = "tx_emo_${UUID.randomUUID().toString().take(12)}",
        userId = actor.id,
        amount = -custom.coinPrice,
        balanceBefore = wallet.balance,
        balanceAfter = updatedWallet.balance,
        type = "EMOJI_SEND",
        referenceId = custom.emojiId,
        description = "Sent custom emoji ${custom.name}",
        timestamp = now
      )
      database.walletDao().insertTransaction(tx)
      cloudWriters()?.syncWallet(updatedWallet)
      cloudWriters()?.syncCoinTransaction(tx)
    }

    val style = LivoEmojiCatalog.inferAnimationStyle(
      symbol = custom.fallbackUnicode,
      category = custom.category,
      isAnimated = custom.isAnimated
    )
    sendEmojiInternal(
      roomId = roomId,
      emojiId = custom.emojiId,
      emojiSymbol = custom.fallbackUnicode.ifBlank { "✨" },
      emojiName = custom.name,
      category = custom.category,
      mediaUrl = custom.mediaUrl,
      animationUrl = custom.mediaUrl,
      mimeType = custom.mimeType,
      isAnimated = custom.isAnimated || true,
      animationStyle = style.name,
      emitLargeReaction = true
    )
  }

  suspend fun recordQuickEmojiUsage(
    userId: String,
    emojiId: String,
    emojiSymbol: String,
    emojiName: String,
    category: String = EmojiCategory.SMILEYS.key
  ) = withContext(Dispatchers.IO) {
    if (userId.isBlank()) return@withContext
    val now = System.currentTimeMillis()
    val existing = dao.getEmojiUsageStat(userId, emojiId)
    val updated = if (existing != null) {
      existing.copy(
        emojiSymbol = emojiSymbol,
        emojiName = emojiName,
        category = category,
        useCount = existing.useCount + 1,
        lastUsedAt = now
      )
    } else {
      EmojiUsageStatEntity(
        userId = userId,
        emojiId = emojiId,
        emojiSymbol = emojiSymbol,
        emojiName = emojiName,
        category = category,
        useCount = 1,
        lastUsedAt = now
      )
    }
    dao.upsertEmojiUsageStat(updated)
  }

  private suspend fun sendEmojiInternal(
    roomId: String,
    emojiId: String,
    emojiSymbol: String,
    emojiName: String,
    category: String,
    mediaUrl: String,
    animationUrl: String,
    mimeType: String,
    isAnimated: Boolean,
    animationStyle: String,
    emitLargeReaction: Boolean
  ): Result<RoomEmojiEventEntity> = withContext(Dispatchers.IO) {
    val user = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val chatRes = roomEngineProvider().sendRoomChatMessage(
      roomId = roomId,
      content = emojiSymbol.ifBlank { emojiName },
      messageType = "EMOJI",
      stickerCode = emojiId
    )
    if (chatRes.isFailure) {
      return@withContext Result.failure(chatRes.exceptionOrNull() ?: IllegalStateException("Unable to send emoji"))
    }

    recordQuickEmojiUsage(
      userId = user.id,
      emojiId = emojiId,
      emojiSymbol = emojiSymbol,
      emojiName = emojiName,
      category = category
    )

    val seats = database.roomDao().getSeatsForRoom(roomId)
    val mySeatIndex = seats.firstOrNull { it.userId == user.id }?.seatIndex ?: -1
    val now = System.currentTimeMillis()
    val resolvedEventType = when {
      !emitLargeReaction -> "CHAT_EMOJI"
      mySeatIndex >= 0 -> "SEAT_REACTION"
      else -> "ROOM_REACTION"
    }

    val event = RoomEmojiEventEntity(
      eventId = "ee_${UUID.randomUUID().toString().replace("-", "").take(16)}",
      roomId = roomId,
      userId = user.id,
      userName = user.nickname.ifBlank { "Member" },
      userAvatar = user.avatarUrl,
      seatIndex = mySeatIndex,
      emojiId = emojiId,
      emojiSymbol = emojiSymbol.ifBlank { "✨" },
      emojiName = emojiName.ifBlank { "Emoji" },
      mediaUrl = mediaUrl,
      animationUrl = animationUrl.ifBlank { mediaUrl },
      mimeType = mimeType,
      isAnimated = isAnimated,
      animationStyle = animationStyle,
      eventType = resolvedEventType,
      eventStatus = "ACTIVE",
      timestamp = now,
      durationMs = 2400L
    )

    dao.insertRoomEmojiEvent(event)
    if (emitLargeReaction) {
      dispatchReactionLocally(event)
    }
    cloudWriters()?.sendRoomEmojiEvent(event)
    Result.success(event)
  }

  fun onIncomingCloudEmojiEvent(event: RoomEmojiEventEntity) {
    if (event.eventType == "CHAT_EMOJI" || event.eventStatus != "ACTIVE") return
    engineScope.launch {
      dao.insertRoomEmojiEvent(event)
    }
    dispatchReactionLocally(event)
  }

  private fun dispatchReactionLocally(event: RoomEmojiEventEntity) {
    synchronized(processedEventIds) {
      if (!processedEventIds.add(event.eventId)) return
      if (processedEventIds.size > 300) {
        val it = processedEventIds.iterator()
        if (it.hasNext()) {
          it.next()
          it.remove()
        }
      }
    }

    // Replace strictly by sender userId (never by seatIndex alone) so User A's animation
    // stays attached exclusively to User A's DP and never hijacks User B's DP.
    _activeReactionsByRoom.update { current ->
      val roomList = current[event.roomId].orEmpty()
        .filterNot { it.eventId == event.eventId || it.userId == event.userId }
        .takeLast(16) + event
      current + (event.roomId to roomList)
    }

    val duration = event.durationMs.coerceIn(1200L, 4500L)
    val jobKey = "${event.roomId}::${event.userId}"
    synchronized(expiryJobsByUser) {
      expiryJobsByUser.remove(jobKey)?.cancel()
      expiryJobsByUser[jobKey] = engineScope.launch {
        delay(duration)
        expireReaction(event.roomId, event.eventId)
      }
    }
  }

  fun expireReaction(roomId: String, eventId: String) {
    var removedUserKey: String? = null
    _activeReactionsByRoom.update { current ->
      val currentList = current[roomId].orEmpty()
      val target = currentList.firstOrNull { it.eventId == eventId }
      if (target != null) {
        removedUserKey = "${target.roomId}::${target.userId}"
      }
      val list = currentList.filterNot { it.eventId == eventId }
      if (list.isEmpty()) current - roomId else current + (roomId to list)
    }
    removedUserKey?.let { key ->
      synchronized(expiryJobsByUser) {
        expiryJobsByUser.remove(key)?.cancel()
      }
    }
  }

  fun clearUserReactions(roomId: String, userId: String) {
    val jobKey = "$roomId::$userId"
    synchronized(expiryJobsByUser) {
      expiryJobsByUser.remove(jobKey)?.cancel()
    }
    _activeReactionsByRoom.update { current ->
      val list = current[roomId].orEmpty().filterNot { it.userId == userId }
      if (list.isEmpty()) current - roomId else current + (roomId to list)
    }
  }

  fun clearRoomState(roomId: String) {
    synchronized(expiryJobsByUser) {
      val keys = expiryJobsByUser.keys.filter { it.startsWith("$roomId::") }
      keys.forEach { expiryJobsByUser.remove(it)?.cancel() }
    }
    _activeReactionsByRoom.update { it - roomId }
  }
}
