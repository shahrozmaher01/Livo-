package com.example.data.remote.cloud

import com.example.data.model.*
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue

internal fun Any?.asLong(default: Long = 0L): Long = (this as? Number)?.toLong() ?: default
internal fun Any?.asInt(default: Int = 0): Int = (this as? Number)?.toInt() ?: default
internal fun Any?.asDouble(default: Double = 0.0): Double = (this as? Number)?.toDouble() ?: default
internal fun Any?.asBool(default: Boolean = false): Boolean = (this as? Boolean) ?: default
internal fun Any?.asStr(default: String = ""): String = (this as? String) ?: default
internal fun Any?.asNullableStr(): String? = this as? String

internal fun DocumentSnapshot.timestampMillis(field: String, fallback: Long = System.currentTimeMillis()): Long {
  val raw = get(field, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
  return when (raw) {
    is Timestamp -> raw.toDate().time
    is Number -> raw.toLong()
    else -> fallback
  }
}

internal inline fun <reified T : Enum<T>> safeEnum(raw: String?, default: T): T {
  if (raw.isNullOrBlank()) return default
  return enumValues<T>().firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: default
}

object FirestoreMappers {

  fun userToPrivateCreateMap(user: UserEntity): Map<String, Any> {
    val map = mutableMapOf<String, Any?>(
      "userId" to user.id,
      "livoId" to user.livoId,
      "email" to user.email,
      "nickname" to user.nickname.take(80).ifBlank { "LivoUser" },
      "avatarUrl" to user.avatarUrl.take(1000),
      "bio" to user.bio.take(300),
      "gender" to user.gender.take(32),
      "countryCode" to user.countryCode.take(16),
      "role" to user.role.name,
      "level" to user.level.coerceIn(1, 200),
      "experiencePoints" to user.experiencePoints.coerceAtLeast(0L),
      "wealthScore" to user.wealthScore.coerceAtLeast(0L),
      "charmScore" to user.charmScore.coerceAtLeast(0L),
      "followersCount" to user.followersCount.coerceAtLeast(0),
      "followingCount" to user.followingCount.coerceAtLeast(0),
      "visitorsCount" to user.visitorsCount.coerceAtLeast(0),
      "equippedFrameId" to user.equippedFrameId?.take(80),
      "isOnline" to user.isOnline,
      "isBanned" to user.isBanned,
      "banReason" to user.banReason?.take(300),
      "googleSubId" to user.googleSubId?.take(200),
      "createdAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp()
    )
    @Suppress("UNCHECKED_CAST")
    return map.filterValues { it != null } as Map<String, Any>
  }

  fun userToPublicCreateMap(user: UserEntity): Map<String, Any> {
    val map = mutableMapOf<String, Any?>(
      "userId" to user.id,
      "livoId" to user.livoId,
      "nickname" to user.nickname.take(80).ifBlank { "LivoUser" },
      "avatarUrl" to user.avatarUrl.take(1000),
      "bio" to user.bio.take(300),
      "countryCode" to user.countryCode.take(16),
      "role" to user.role.name,
      "level" to user.level.coerceIn(1, 200),
      "experiencePoints" to user.experiencePoints.coerceAtLeast(0L),
      "wealthScore" to user.wealthScore.coerceAtLeast(0L),
      "charmScore" to user.charmScore.coerceAtLeast(0L),
      "followersCount" to user.followersCount.coerceAtLeast(0),
      "followingCount" to user.followingCount.coerceAtLeast(0),
      "visitorsCount" to user.visitorsCount.coerceAtLeast(0),
      "equippedFrameId" to user.equippedFrameId?.take(80),
      "isOnline" to user.isOnline,
      "isBanned" to user.isBanned,
      "status" to if (user.isBanned) "BANNED" else "ACTIVE",
      "createdAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp()
    )
    @Suppress("UNCHECKED_CAST")
    return map.filterValues { it != null } as Map<String, Any>
  }

  fun userFromDoc(doc: DocumentSnapshot, fallbackEmail: String = ""): UserEntity? {
    val d = doc.data ?: return null
    val userId = d["userId"].asStr(doc.id)
    if (userId.isBlank()) return null
    val livoId = d["livoId"].asLong(10000000L).coerceAtLeast(1000000L)
    return UserEntity(
      id = userId,
      livoId = livoId,
      email = d["email"].asStr(fallbackEmail),
      nickname = d["nickname"].asStr("LivoUser"),
      avatarUrl = d["avatarUrl"].asStr(""),
      bio = d["bio"].asStr(""),
      gender = d["gender"].asStr("unspecified"),
      countryCode = d["countryCode"].asStr("US"),
      role = safeEnum(d["role"].asNullableStr(), UserRole.USER),
      level = d["level"].asInt(1).coerceIn(1, 200),
      experiencePoints = d["experiencePoints"].asLong(0L),
      wealthScore = d["wealthScore"].asLong(0L),
      charmScore = d["charmScore"].asLong(0L),
      followersCount = d["followersCount"].asInt(0),
      followingCount = d["followingCount"].asInt(0),
      visitorsCount = d["visitorsCount"].asInt(0),
      equippedFrameId = d["equippedFrameId"].asNullableStr(),
      isOnline = d["isOnline"].asBool(false),
      isBanned = d["isBanned"].asBool(false),
      banReason = d["banReason"].asNullableStr(),
      googleSubId = d["googleSubId"].asNullableStr(),
      createdAt = doc.timestampMillis("createdAt")
    )
  }

  fun walletToCreateMap(wallet: CoinWalletEntity): Map<String, Any> = mapOf(
    "userId" to wallet.userId,
    "balance" to wallet.balance.coerceAtLeast(0L),
    "diamondBalance" to wallet.diamondBalance.coerceAtLeast(0L),
    "totalRecharged" to wallet.totalRecharged.coerceAtLeast(0L),
    "totalSpent" to wallet.totalSpent.coerceAtLeast(0L),
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
  )

  fun walletToUpdateMap(wallet: CoinWalletEntity): Map<String, Any> = mapOf(
    "balance" to wallet.balance.coerceAtLeast(0L),
    "diamondBalance" to wallet.diamondBalance.coerceAtLeast(0L),
    "totalRecharged" to wallet.totalRecharged.coerceAtLeast(0L),
    "totalSpent" to wallet.totalSpent.coerceAtLeast(0L),
    "updatedAt" to FieldValue.serverTimestamp()
  )

  fun walletFromDoc(doc: DocumentSnapshot): CoinWalletEntity? {
    val d = doc.data ?: return null
    val userId = d["userId"].asStr()
    if (userId.isBlank()) return null
    return CoinWalletEntity(
      userId = userId,
      balance = d["balance"].asLong(0L).coerceAtLeast(0L),
      diamondBalance = d["diamondBalance"].asLong(0L).coerceAtLeast(0L),
      totalRecharged = d["totalRecharged"].asLong(0L).coerceAtLeast(0L),
      totalSpent = d["totalSpent"].asLong(0L).coerceAtLeast(0L),
      updatedAt = doc.timestampMillis("updatedAt")
    )
  }

  fun roomToCreateMap(room: RoomEntity): Map<String, Any> {
    val seatCount = if (room.seatCount in listOf(8, 9, 10, 12, 16, 20)) room.seatCount else 8
    val status = if (room.status in listOf("ACTIVE", "CLOSED", "INACTIVE")) room.status else "ACTIVE"
    return mapOf(
      "roomNumber" to room.roomNumber.coerceIn(100000L, 9999999L),
      "title" to room.title.take(100).ifBlank { "Voice Room" },
      "ownerId" to room.ownerId,
      "ownerLivoId" to room.ownerLivoId.coerceAtLeast(1000000L),
      "ownerName" to room.ownerName.take(80).ifBlank { "Host" },
      "ownerAvatar" to room.ownerAvatar.take(1000),
      "coverUrl" to room.coverUrl.take(1000),
      "backgroundUrl" to room.backgroundUrl.take(1000),
      "announcement" to room.announcement.take(500),
      "category" to room.category.name,
      "seatCount" to seatCount,
      "isLocked" to room.isLocked,
      "isActive" to room.isActive,
      "status" to status,
      "listenersCount" to room.listenersCount.coerceAtLeast(0),
      "occupiedSeatsCount" to room.occupiedSeatsCount.coerceAtLeast(0),
      "popularityScore" to room.popularityScore,
      "roomLevel" to room.roomLevel.coerceAtLeast(1),
      "themeId" to room.themeId.take(40),
      "wallpaperEffect" to room.wallpaperEffect.take(40),
      "seatStyle" to room.seatStyle.take(40),
      "accessType" to room.accessType.take(32),
      "isChatEnabled" to room.isChatEnabled,
      "slowModeSeconds" to room.slowModeSeconds.coerceAtLeast(0),
      "chatRestriction" to room.chatRestriction.take(32),
      "lastHeartbeatAt" to room.lastHeartbeatAt,
      "createdAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp()
    )
  }

  fun roomFromDoc(doc: DocumentSnapshot): RoomEntity? {
    val d = doc.data ?: return null
    val ownerId = d["ownerId"].asStr()
    if (ownerId.isBlank()) return null
    return RoomEntity(
      id = doc.id,
      roomNumber = d["roomNumber"].asLong(100000L),
      title = d["title"].asStr("Voice Room"),
      ownerId = ownerId,
      ownerLivoId = d["ownerLivoId"].asLong(10000000L),
      ownerName = d["ownerName"].asStr("Host"),
      ownerAvatar = d["ownerAvatar"].asStr(""),
      coverUrl = d["coverUrl"].asStr(""),
      backgroundUrl = d["backgroundUrl"].asStr(""),
      announcement = d["announcement"].asStr(""),
      category = safeEnum(d["category"].asNullableStr(), RoomCategory.CHAT),
      seatCount = d["seatCount"].asInt(8),
      isLocked = d["isLocked"].asBool(false),
      isActive = d["isActive"].asBool(true),
      status = d["status"].asStr("ACTIVE"),
      listenersCount = d["listenersCount"].asInt(0),
      occupiedSeatsCount = d["occupiedSeatsCount"].asInt(0),
      lastHeartbeatAt = d["lastHeartbeatAt"].asLong(System.currentTimeMillis()),
      createdAt = doc.timestampMillis("createdAt"),
      popularityScore = d["popularityScore"].asLong(0L),
      roomLevel = d["roomLevel"].asInt(1),
      themeId = d["themeId"].asStr("SPACE"),
      wallpaperEffect = d["wallpaperEffect"].asStr("STARFIELD"),
      seatStyle = d["seatStyle"].asStr("CIRCLE_NEON"),
      accessType = d["accessType"].asStr("PUBLIC"),
      isChatEnabled = d["isChatEnabled"].asBool(true),
      slowModeSeconds = d["slowModeSeconds"].asInt(0),
      chatRestriction = d["chatRestriction"].asStr("ALL")
    )
  }

  fun participantToCreateMap(p: RoomParticipantEntity): Map<String, Any> = mapOf(
    "roomId" to p.roomId,
    "userId" to p.userId,
    "userLivoId" to p.userLivoId.coerceAtLeast(1000000L),
    "userName" to p.userName.take(80).ifBlank { "Guest" },
    "userAvatar" to p.userAvatar.take(1000),
    "isConnected" to p.isConnected,
    "lastHeartbeatAt" to p.lastHeartbeatAt,
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
  )

  fun participantFromDoc(doc: DocumentSnapshot): RoomParticipantEntity? {
    val d = doc.data ?: return null
    val roomId = d["roomId"].asStr()
    val userId = d["userId"].asStr()
    if (roomId.isBlank() || userId.isBlank()) return null
    return RoomParticipantEntity(
      roomId = roomId,
      userId = userId,
      userLivoId = d["userLivoId"].asLong(10000000L),
      userName = d["userName"].asStr("Guest"),
      userAvatar = d["userAvatar"].asStr(""),
      joinedAt = doc.timestampMillis("createdAt"),
      lastHeartbeatAt = d["lastHeartbeatAt"].asLong(System.currentTimeMillis()),
      isConnected = d["isConnected"].asBool(true)
    )
  }

  fun seatToCreateMap(seat: RoomSeatEntity): Map<String, Any> {
    val map = mutableMapOf<String, Any?>(
      "roomId" to seat.roomId,
      "seatIndex" to seat.seatIndex,
      "userId" to seat.userId,
      "userLivoId" to seat.userLivoId,
      "userName" to seat.userName?.take(80),
      "userAvatar" to seat.userAvatar?.take(1000),
      "userRole" to seat.userRole?.name,
      "equippedFrameId" to seat.equippedFrameId?.take(80),
      "isLocked" to seat.isLocked,
      "isMuted" to seat.isMuted,
      "isSpeaking" to seat.isSpeaking,
      "isHostOrModMuted" to seat.isHostOrModMuted,
      "lastSpokeAt" to seat.lastSpokeAt,
      "createdAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp()
    )
    @Suppress("UNCHECKED_CAST")
    return map.filterValues { it != null } as Map<String, Any>
  }

  fun seatToUpdateMap(seat: RoomSeatEntity): Map<String, Any?> = mapOf(
    "userId" to seat.userId,
    "userLivoId" to seat.userLivoId,
    "userName" to seat.userName?.take(80),
    "userAvatar" to seat.userAvatar?.take(1000),
    "userRole" to seat.userRole?.name,
    "equippedFrameId" to seat.equippedFrameId?.take(80),
    "isLocked" to seat.isLocked,
    "isMuted" to seat.isMuted,
    "isSpeaking" to seat.isSpeaking,
    "isHostOrModMuted" to seat.isHostOrModMuted,
    "lastSpokeAt" to seat.lastSpokeAt,
    "updatedAt" to FieldValue.serverTimestamp()
  )

  fun seatFromDoc(doc: DocumentSnapshot): RoomSeatEntity? {
    val d = doc.data ?: return null
    val roomId = d["roomId"].asStr()
    if (roomId.isBlank()) return null
    return RoomSeatEntity(
      roomId = roomId,
      seatIndex = d["seatIndex"].asInt(0),
      userId = d["userId"].asNullableStr(),
      userLivoId = (d["userLivoId"] as? Number)?.toLong(),
      userName = d["userName"].asNullableStr(),
      userAvatar = d["userAvatar"].asNullableStr(),
      userRole = d["userRole"].asNullableStr()?.let { safeEnum(it, UserRole.USER) },
      equippedFrameId = d["equippedFrameId"].asNullableStr(),
      isLocked = d["isLocked"].asBool(false),
      isMuted = d["isMuted"].asBool(false),
      isSpeaking = d["isSpeaking"].asBool(false),
      isHostOrModMuted = d["isHostOrModMuted"].asBool(false),
      lastSpokeAt = d["lastSpokeAt"].asLong(0L)
    )
  }

  fun roomMessageToCreateMap(msg: RoomMessageEntity, fallbackSenderId: String): Map<String, Any> {
    val map = mutableMapOf<String, Any?>(
      "roomId" to msg.roomId,
      "senderId" to (msg.senderId ?: fallbackSenderId),
      "senderName" to msg.senderName.take(80).ifBlank { "System" },
      "senderAvatar" to msg.senderAvatar.take(1000),
      "senderLivoId" to msg.senderLivoId,
      "messageType" to msg.messageType.take(32),
      "content" to msg.content.take(1000).ifBlank { " " },
      "giftIcon" to msg.giftIcon?.take(32),
      "giftQuantity" to msg.giftQuantity.coerceAtLeast(0),
      "isPinned" to msg.isPinned,
      "isDeleted" to msg.isDeleted,
      "createdAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp()
    )
    @Suppress("UNCHECKED_CAST")
    return map.filterValues { it != null } as Map<String, Any>
  }

  fun roomMessageFromDoc(doc: DocumentSnapshot): RoomMessageEntity? {
    val d = doc.data ?: return null
    val roomId = d["roomId"].asStr()
    if (roomId.isBlank()) return null
    return RoomMessageEntity(
      id = doc.id,
      roomId = roomId,
      senderId = d["senderId"].asNullableStr(),
      senderName = d["senderName"].asStr("User"),
      senderAvatar = d["senderAvatar"].asStr(""),
      senderLivoId = d["senderLivoId"].asLong(0L),
      messageType = d["messageType"].asStr("TEXT"),
      content = d["content"].asStr(""),
      giftIcon = d["giftIcon"].asNullableStr(),
      giftQuantity = d["giftQuantity"].asInt(0),
      timestamp = doc.timestampMillis("createdAt"),
      isPinned = d["isPinned"].asBool(false),
      isDeleted = d["isDeleted"].asBool(false)
    )
  }

  fun giftTxToCreateMap(tx: GiftTransactionEntity): Map<String, Any> {
    val map = mutableMapOf<String, Any?>(
      "transactionId" to tx.transactionId.take(128),
      "senderId" to tx.senderId,
      "senderName" to tx.senderName.take(80),
      "receiverId" to tx.receiverId,
      "receiverName" to tx.receiverName.take(80),
      "roomId" to tx.roomId,
      "giftId" to tx.giftId.take(80),
      "giftName" to tx.giftName.take(80),
      "count" to tx.count.coerceAtLeast(1),
      "totalCoins" to tx.totalCoins.coerceAtLeast(1L),
      "diamondReward" to tx.diamondReward.coerceAtLeast(0L),
      "status" to tx.status,
      "timestampMillis" to tx.timestamp,
      "createdAt" to FieldValue.serverTimestamp()
    )
    @Suppress("UNCHECKED_CAST")
    return map.filterValues { it != null } as Map<String, Any>
  }

  fun giftTxFromDoc(doc: DocumentSnapshot): GiftTransactionEntity? {
    val d = doc.data ?: return null
    val txId = d["transactionId"].asStr(doc.id)
    val senderId = d["senderId"].asStr()
    val receiverId = d["receiverId"].asStr()
    if (senderId.isBlank() || receiverId.isBlank()) return null
    return GiftTransactionEntity(
      id = doc.id,
      transactionId = txId,
      senderId = senderId,
      senderName = d["senderName"].asStr(""),
      receiverId = receiverId,
      receiverName = d["receiverName"].asStr(""),
      roomId = d["roomId"].asNullableStr(),
      giftId = d["giftId"].asStr(""),
      giftName = d["giftName"].asStr(""),
      count = d["count"].asInt(1),
      totalCoins = d["totalCoins"].asLong(0L),
      diamondReward = d["diamondReward"].asLong(0L),
      status = d["status"].asStr("COMPLETED"),
      timestamp = d["timestampMillis"].asLong(doc.timestampMillis("createdAt"))
    )
  }

  fun activityLogToCreateMap(log: RoomActivityLogEntity): Map<String, Any> = mapOf(
    "roomId" to log.roomId,
    "roomNumber" to log.roomNumber,
    "roomTitle" to log.roomTitle.take(100),
    "hostUserId" to log.hostUserId,
    "participantUserId" to log.participantUserId,
    "activityType" to log.activityType.take(40),
    "durationSeconds" to log.durationSeconds.coerceAtLeast(0L),
    "points" to log.points.coerceAtLeast(0L),
    "startedAtMillis" to log.startedAt,
    "endedAtMillis" to log.endedAt,
    "isVerified" to log.isVerified,
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
  )

  fun activityLogFromDoc(doc: DocumentSnapshot): RoomActivityLogEntity? {
    val d = doc.data ?: return null
    val roomId = d["roomId"].asStr()
    if (roomId.isBlank()) return null
    return RoomActivityLogEntity(
      id = doc.id,
      roomId = roomId,
      roomNumber = d["roomNumber"].asLong(0L),
      roomTitle = d["roomTitle"].asStr(""),
      hostUserId = d["hostUserId"].asStr(""),
      participantUserId = d["participantUserId"].asStr(""),
      activityType = d["activityType"].asStr("PARTICIPANT_JOIN"),
      durationSeconds = d["durationSeconds"].asLong(0L),
      points = d["points"].asLong(0L),
      startedAt = d["startedAtMillis"].asLong(doc.timestampMillis("createdAt")),
      endedAt = d["endedAtMillis"].asLong(doc.timestampMillis("updatedAt")),
      isVerified = d["isVerified"].asBool(true)
    )
  }

  fun vipToCreateMap(vip: UserVipMembershipEntity): Map<String, Any> {
    val map = mutableMapOf<String, Any?>(
      "userId" to vip.userId,
      "userLivoId" to vip.userLivoId,
      "vipLevel" to vip.vipLevel.coerceIn(0, 7),
      "status" to vip.status,
      "startedAtMillis" to vip.startedAt,
      "expiresAtMillis" to vip.expiresAt,
      "lastPackageDurationDays" to vip.lastPackageDurationDays,
      "lastPaidCoins" to vip.lastPaidCoins.coerceAtLeast(0L),
      "showEntryAnimation" to vip.showEntryAnimation,
      "showBadgeInRooms" to vip.showBadgeInRooms,
      "grantedByAdminId" to vip.grantedByAdminId,
      "createdAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp()
    )
    @Suppress("UNCHECKED_CAST")
    return map.filterValues { it != null } as Map<String, Any>
  }

  fun vipFromDoc(doc: DocumentSnapshot): UserVipMembershipEntity? {
    val d = doc.data ?: return null
    val userId = d["userId"].asStr(doc.id)
    if (userId.isBlank()) return null
    return UserVipMembershipEntity(
      userId = userId,
      userLivoId = d["userLivoId"].asLong(10000000L),
      vipLevel = d["vipLevel"].asInt(0).coerceIn(0, 7),
      status = d["status"].asStr("ACTIVE"),
      startedAt = d["startedAtMillis"].asLong(System.currentTimeMillis()),
      expiresAt = d["expiresAtMillis"].asLong(System.currentTimeMillis()),
      lastPackageDurationDays = d["lastPackageDurationDays"].asInt(30),
      lastPaidCoins = d["lastPaidCoins"].asLong(0L),
      showEntryAnimation = d["showEntryAnimation"].asBool(true),
      showBadgeInRooms = d["showBadgeInRooms"].asBool(true),
      grantedByAdminId = d["grantedByAdminId"].asNullableStr(),
      updatedAt = doc.timestampMillis("updatedAt")
    )
  }

  fun cpToCreateMap(cp: CpProfileEntity): Map<String, Any> = mapOf(
    "userId" to cp.userId,
    "userLivoId" to cp.userLivoId,
    "userName" to cp.userName.take(80),
    "userAvatar" to cp.userAvatar.take(1000),
    "totalCpPoints" to cp.totalCpPoints.coerceAtLeast(0L),
    "cpLevel" to cp.cpLevel.coerceIn(1, 10),
    "giftCpPoints" to cp.giftCpPoints.coerceAtLeast(0L),
    "luckyGiftCpPoints" to cp.luckyGiftCpPoints.coerceAtLeast(0L),
    "adminAdjustmentPoints" to cp.adminAdjustmentPoints,
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
  )

  fun cpFromDoc(doc: DocumentSnapshot): CpProfileEntity? {
    val d = doc.data ?: return null
    val userId = d["userId"].asStr(doc.id)
    if (userId.isBlank()) return null
    return CpProfileEntity(
      userId = userId,
      userLivoId = d["userLivoId"].asLong(10000000L),
      userName = d["userName"].asStr(""),
      userAvatar = d["userAvatar"].asStr(""),
      totalCpPoints = d["totalCpPoints"].asLong(0L),
      cpLevel = d["cpLevel"].asInt(1).coerceIn(1, 10),
      giftCpPoints = d["giftCpPoints"].asLong(0L),
      luckyGiftCpPoints = d["luckyGiftCpPoints"].asLong(0L),
      adminAdjustmentPoints = d["adminAdjustmentPoints"].asLong(0L),
      updatedAt = doc.timestampMillis("updatedAt")
    )
  }

  fun bannerToCreateMap(banner: HomeBannerEntity, creatorUid: String): Map<String, Any> = mapOf(
    "title" to banner.title.take(120).ifBlank { "Featured" },
    "subtitle" to banner.subtitle.take(240),
    "badgeText" to banner.badgeText.take(40).ifBlank { "FEATURED" },
    "imageUrl" to banner.imageUrl.take(1000),
    "primaryColorHex" to banner.primaryColorHex,
    "secondaryColorHex" to banner.secondaryColorHex,
    "actionType" to banner.actionType.take(40).ifBlank { "DETAILS" },
    "targetValue" to banner.targetValue.take(400),
    "priorityOrder" to banner.priorityOrder.coerceAtLeast(1),
    "isEnabled" to banner.isEnabled,
    "startTimeMillis" to banner.startTime,
    "endTimeMillis" to banner.endTime,
    "clickCount" to banner.clickCount.coerceAtLeast(0L),
    "impressionCount" to banner.impressionCount.coerceAtLeast(0L),
    "createdByUserId" to banner.createdByUserId.ifBlank { creatorUid },
    "createdByName" to banner.createdByName.take(80).ifBlank { "Official" },
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
  )

  fun bannerFromDoc(doc: DocumentSnapshot): HomeBannerEntity? {
    val d = doc.data ?: return null
    val title = d["title"].asStr()
    if (title.isBlank()) return null
    return HomeBannerEntity(
      id = doc.id,
      title = title,
      subtitle = d["subtitle"].asStr(""),
      badgeText = d["badgeText"].asStr("FEATURED"),
      imageUrl = d["imageUrl"].asStr(""),
      primaryColorHex = d["primaryColorHex"].asLong(0xFF4C1D95L),
      secondaryColorHex = d["secondaryColorHex"].asLong(0xFFEC4899L),
      actionType = d["actionType"].asStr("DETAILS"),
      targetValue = d["targetValue"].asStr(""),
      priorityOrder = d["priorityOrder"].asInt(1),
      isEnabled = d["isEnabled"].asBool(true),
      startTime = d["startTimeMillis"].asLong(0L),
      endTime = d["endTimeMillis"].asLong(Long.MAX_VALUE),
      clickCount = d["clickCount"].asLong(0L),
      impressionCount = d["impressionCount"].asLong(0L),
      createdByUserId = d["createdByUserId"].asStr(""),
      createdByName = d["createdByName"].asStr("Official"),
      createdAt = doc.timestampMillis("createdAt"),
      updatedAt = doc.timestampMillis("updatedAt")
    )
  }

  fun reelToCreateMap(reel: ReelEntity): Map<String, Any> = mapOf(
    "creatorId" to reel.creatorId,
    "creatorName" to reel.creatorName.take(80).ifBlank { "Creator" },
    "creatorAvatar" to reel.creatorAvatar.take(1000),
    "coverDrawableName" to reel.coverDrawableName.take(120),
    "videoUri" to reel.videoUri.take(1000),
    "caption" to reel.caption.take(500).ifBlank { "Livo Moment" },
    "hashtags" to reel.hashtags.take(200),
    "musicTitle" to reel.musicTitle.take(120),
    "durationSec" to reel.durationSec.coerceAtLeast(1),
    "viewsCount" to reel.viewsCount.coerceAtLeast(0L),
    "likesCount" to reel.likesCount.coerceAtLeast(0L),
    "commentsCount" to reel.commentsCount.coerceAtLeast(0L),
    "sharesCount" to reel.sharesCount.coerceAtLeast(0L),
    "privacy" to if (reel.privacy in listOf("PUBLIC", "FRIENDS", "PRIVATE")) reel.privacy else "PUBLIC",
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
  )

  fun reelFromDoc(doc: DocumentSnapshot): ReelEntity? {
    val d = doc.data ?: return null
    val creatorId = d["creatorId"].asStr()
    if (creatorId.isBlank()) return null
    return ReelEntity(
      id = doc.id,
      creatorId = creatorId,
      creatorName = d["creatorName"].asStr("Creator"),
      creatorAvatar = d["creatorAvatar"].asStr(""),
      coverDrawableName = d["coverDrawableName"].asStr("reel_bg_dreamer_girl"),
      videoUri = d["videoUri"].asStr(""),
      caption = d["caption"].asStr(""),
      hashtags = d["hashtags"].asStr(""),
      musicTitle = d["musicTitle"].asStr("Original Audio"),
      durationSec = d["durationSec"].asInt(15),
      viewsCount = d["viewsCount"].asLong(0L),
      likesCount = d["likesCount"].asLong(0L),
      commentsCount = d["commentsCount"].asLong(0L),
      sharesCount = d["sharesCount"].asLong(0L),
      privacy = d["privacy"].asStr("PUBLIC"),
      createdAt = doc.timestampMillis("createdAt")
    )
  }

  fun agencyFromDoc(doc: DocumentSnapshot): AgencyEntity? {
    val d = doc.data ?: return null
    val ownerId = d["ownerId"].asStr()
    if (ownerId.isBlank()) return null
    return AgencyEntity(
      id = doc.id,
      agencyCode = d["agencyCode"].asStr(""),
      name = d["name"].asStr(""),
      ownerId = ownerId,
      ownerLivoId = d["ownerLivoId"].asLong(0L),
      ownerName = d["ownerName"].asStr(""),
      description = d["description"].asStr(""),
      commissionRate = d["commissionRate"].asDouble(0.0),
      status = d["status"].asStr("ACTIVE"),
      totalMembers = d["totalMembers"].asInt(0),
      totalMonthlyDiamonds = d["totalMonthlyDiamonds"].asLong(0L),
      createdAt = doc.timestampMillis("createdAt")
    )
  }

  fun panelToCreateMap(panel: EnterprisePanelEntity): Map<String, Any> {
    val map = mutableMapOf<String, Any?>(
      "panelId" to panel.panelId,
      "accountId" to panel.accountId.take(80),
      "userId" to panel.userId,
      "userLivoId" to panel.userLivoId,
      "userName" to panel.userName.take(80),
      "parentUserId" to panel.parentUserId,
      "departmentId" to panel.departmentId.take(80),
      "panelType" to panel.panelType.take(40),
      "hierarchyLevel" to panel.hierarchyLevel.coerceIn(1, 12),
      "permissionsCsv" to panel.permissionsCsv.take(1000),
      "status" to panel.status,
      "coinInventoryLimit" to panel.coinInventoryLimit.coerceAtLeast(0L),
      "expiresAtMillis" to panel.expiresAt,
      "createdBy" to panel.createdBy.take(128),
      "createdAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp()
    )
    @Suppress("UNCHECKED_CAST")
    return map.filterValues { it != null } as Map<String, Any>
  }

  fun panelFromDoc(doc: DocumentSnapshot): EnterprisePanelEntity? {
    val d = doc.data ?: return null
    val panelId = d["panelId"].asStr(doc.id)
    val userId = d["userId"].asStr()
    if (panelId.isBlank() || userId.isBlank()) return null
    return EnterprisePanelEntity(
      panelId = panelId,
      accountId = d["accountId"].asStr(""),
      userId = userId,
      userLivoId = d["userLivoId"].asLong(0L),
      userName = d["userName"].asStr(""),
      parentUserId = d["parentUserId"].asNullableStr(),
      departmentId = d["departmentId"].asStr("GLOBAL"),
      panelType = d["panelType"].asStr(PanelType.HOSTING.name),
      hierarchyLevel = d["hierarchyLevel"].asInt(10),
      permissionsCsv = d["permissionsCsv"].asStr("VIEW"),
      createdAt = doc.timestampMillis("createdAt"),
      expiresAt = d["expiresAtMillis"].asLong(-1L),
      status = d["status"].asStr("ACTIVE"),
      coinInventoryLimit = d["coinInventoryLimit"].asLong(0L),
      createdBy = d["createdBy"].asStr("SYSTEM")
    )
  }

  fun payoutToCreateMap(req: PayoutRequestEntity): Map<String, Any> {
    val map = mutableMapOf<String, Any?>(
      "requestId" to req.requestId.take(80),
      "userId" to req.userId,
      "userLivoId" to req.userLivoId,
      "userName" to req.userName.take(80),
      "diamondsAmount" to req.diamondsAmount.coerceAtLeast(1L),
      "payoutUsdAmount" to req.payoutUsdAmount,
      "paymentMethod" to req.paymentMethod.take(60),
      "accountDetails" to req.accountDetails.take(240),
      "status" to req.status,
      "adminNote" to req.adminNote?.take(300),
      "createdAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp()
    )
    @Suppress("UNCHECKED_CAST")
    return map.filterValues { it != null } as Map<String, Any>
  }

  fun payoutFromDoc(doc: DocumentSnapshot): PayoutRequestEntity? {
    val d = doc.data ?: return null
    val userId = d["userId"].asStr()
    if (userId.isBlank()) return null
    return PayoutRequestEntity(
      id = doc.id,
      requestId = d["requestId"].asStr(doc.id),
      userId = userId,
      userLivoId = d["userLivoId"].asLong(0L),
      userName = d["userName"].asStr(""),
      diamondsAmount = d["diamondsAmount"].asLong(0L),
      payoutUsdAmount = d["payoutUsdAmount"].asDouble(0.0),
      paymentMethod = d["paymentMethod"].asStr(""),
      accountDetails = d["accountDetails"].asStr(""),
      status = d["status"].asStr("PENDING"),
      adminNote = d["adminNote"].asNullableStr(),
      createdAt = doc.timestampMillis("createdAt")
    )
  }
}
