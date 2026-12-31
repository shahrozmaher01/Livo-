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

  private const val MAX_MEDIA_STR_LEN = 580_000

  fun userToPrivateCreateMap(user: UserEntity): Map<String, Any> {
    val effectivePhotoB64 = user.photoBase64.ifBlank {
      if (user.avatarUrl.startsWith("data:image/", ignoreCase = true)) user.avatarUrl else ""
    }
    val map = mutableMapOf<String, Any?>(
      "userId" to user.id,
      "livoId" to user.livoId,
      "email" to user.email,
      "nickname" to user.nickname.take(80).ifBlank { "LivoUser" },
      "avatarUrl" to user.avatarUrl.take(MAX_MEDIA_STR_LEN),
      "photoBase64" to effectivePhotoB64.take(MAX_MEDIA_STR_LEN),
      "bio" to user.bio.take(300),
      "gender" to user.gender.take(32),
      "countryCode" to user.countryCode.take(16),
      "countryName" to user.countryName.take(80),
      "countryFlag" to user.countryFlag.take(16),
      "regionCode" to user.regionCode.take(32),
      "regionName" to user.regionName.take(80),
      "regionLocked" to user.regionLocked,
      "regionLockedAt" to user.regionLockedAt.coerceAtLeast(0L),
      "regionUpdatedBy" to user.regionUpdatedBy.take(128),
      "regionUpdatedAt" to user.regionUpdatedAt.coerceAtLeast(0L),
      "profileCompleted" to user.profileCompleted,
      "role" to user.role.name,
      "level" to user.level.coerceIn(1, 200),
      "experiencePoints" to user.experiencePoints.coerceAtLeast(0L),
      "wealthScore" to user.wealthScore.coerceAtLeast(0L),
      "charmScore" to user.charmScore.coerceAtLeast(0L),
      "followersCount" to user.followersCount.coerceAtLeast(0),
      "followingCount" to user.followingCount.coerceAtLeast(0),
      "visitorsCount" to user.visitorsCount.coerceAtLeast(0),
      "equippedFrameId" to user.equippedFrameId?.take(80),
      "equippedEntryEffectId" to user.equippedEntryEffectId?.take(80),
      "isOnline" to user.isOnline,
      "isBanned" to user.isBanned,
      "isVerified" to user.isVerified,
      "suspendedUntilMillis" to user.suspendedUntilMillis.coerceAtLeast(0L),
      "banReason" to user.banReason?.take(300),
      "googleSubId" to user.googleSubId?.take(200),
      "ownedRoomId" to user.ownedRoomId?.take(128),
      "dateOfBirth" to user.dateOfBirth.take(32),
      "showDobPublicly" to user.showDobPublicly,
      "phoneNumber" to user.phoneNumber.take(32),
      "phoneCountryCode" to user.phoneCountryCode.take(16),
      "activeFrameUrl" to user.activeFrameUrl.take(450_000),
      "chatBubbleId" to user.chatBubbleId.take(128),
      "equippedProfileCardId" to user.equippedProfileCardId.take(128),
      "equippedFloatingScreenId" to user.equippedFloatingScreenId.take(128),
      "createdAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp()
    )
    @Suppress("UNCHECKED_CAST")
    return map.filterValues { it != null } as Map<String, Any>
  }

  fun userToPublicCreateMap(user: UserEntity): Map<String, Any> {
    val effectivePhotoB64 = user.photoBase64.ifBlank {
      if (user.avatarUrl.startsWith("data:image/", ignoreCase = true)) user.avatarUrl else ""
    }
    val map = mutableMapOf<String, Any?>(
      "userId" to user.id,
      "livoId" to user.livoId,
      "nickname" to user.nickname.take(80).ifBlank { "LivoUser" },
      "avatarUrl" to user.avatarUrl.take(MAX_MEDIA_STR_LEN),
      "photoBase64" to effectivePhotoB64.take(MAX_MEDIA_STR_LEN),
      "bio" to user.bio.take(300),
      "gender" to user.gender.take(32),
      "countryCode" to user.countryCode.take(16),
      "countryName" to user.countryName.take(80),
      "countryFlag" to user.countryFlag.take(16),
      "regionCode" to user.regionCode.take(32),
      "regionName" to user.regionName.take(80),
      "regionLocked" to user.regionLocked,
      "regionLockedAt" to user.regionLockedAt.coerceAtLeast(0L),
      "regionUpdatedBy" to user.regionUpdatedBy.take(128),
      "regionUpdatedAt" to user.regionUpdatedAt.coerceAtLeast(0L),
      "profileCompleted" to user.profileCompleted,
      "role" to user.role.name,
      "level" to user.level.coerceIn(1, 200),
      "experiencePoints" to user.experiencePoints.coerceAtLeast(0L),
      "wealthScore" to user.wealthScore.coerceAtLeast(0L),
      "charmScore" to user.charmScore.coerceAtLeast(0L),
      "followersCount" to user.followersCount.coerceAtLeast(0),
      "followingCount" to user.followingCount.coerceAtLeast(0),
      "visitorsCount" to user.visitorsCount.coerceAtLeast(0),
      "equippedFrameId" to user.equippedFrameId?.take(80),
      "equippedEntryEffectId" to user.equippedEntryEffectId?.take(80),
      "isOnline" to user.isOnline,
      "isBanned" to user.isBanned,
      "isVerified" to user.isVerified,
      "suspendedUntilMillis" to user.suspendedUntilMillis.coerceAtLeast(0L),
      "ownedRoomId" to user.ownedRoomId?.take(128),
      "dateOfBirth" to if (user.showDobPublicly) user.dateOfBirth.take(32) else "",
      "showDobPublicly" to user.showDobPublicly,
      "activeFrameUrl" to user.activeFrameUrl.take(450_000),
      "chatBubbleId" to user.chatBubbleId.take(128),
      "equippedProfileCardId" to user.equippedProfileCardId.take(128),
      "equippedFloatingScreenId" to user.equippedFloatingScreenId.take(128),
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
    val rawLivoId = d["livoId"]
    val livoIdStr = when (rawLivoId) {
      is String -> rawLivoId.trim()
      is Number -> rawLivoId.toLong().toString()
      else -> "10000000"
    }
    val livoId = livoIdStr.toLongOrNull()?.coerceAtLeast(0L) ?: 10000000L
    val permIdStr = when (val rawPerm = d["permanentLivoId"]) {
      is String -> rawPerm.trim()
      is Number -> rawPerm.toLong().toString()
      else -> ""
    }
    val tempIdStr = (d["tempLivoId"] as? String)?.trim().orEmpty()
    val tempExpMillis = when (val rawExp = d["tempExpiresAt"]) {
      is Timestamp -> rawExp.toDate().time
      is Number -> rawExp.toLong().takeIf { it > 0L }
      else -> null
    }
    LivoCustomIdDisplayCache.put(
      uid = userId,
      currentId = livoIdStr,
      permanentId = permIdStr,
      tempId = tempIdStr,
      tempExpiresAtMillis = tempExpMillis
    )
    val rawCountryCode = d["countryCode"].asStr("US")
    val resolvedCountry = LivoCountries.findByCodeOrName(rawCountryCode)
    val countryName = d["countryName"].asStr("").ifBlank { resolvedCountry?.name.orEmpty() }
    val countryFlag = d["countryFlag"].asStr("").ifBlank { resolvedCountry?.flag.orEmpty() }
    val hasExplicitCompleted = d.containsKey("profileCompleted")
    val nickname = d["nickname"].asStr("LivoUser")
    val inferredCompleted = if (hasExplicitCompleted) d["profileCompleted"].asBool(true) else nickname.isNotBlank()
    val photoBase64 = d["photoBase64"].asStr("")
    val avatarUrl = d["avatarUrl"].asStr("").ifBlank { photoBase64 }
    return UserEntity(
      id = userId,
      livoId = livoId,
      email = d["email"].asStr(fallbackEmail),
      nickname = nickname,
      avatarUrl = avatarUrl,
      bio = d["bio"].asStr(""),
      gender = d["gender"].asStr("unspecified"),
      countryCode = rawCountryCode,
      countryName = countryName,
      countryFlag = countryFlag,
      profileCompleted = inferredCompleted,
      role = safeEnum(d["role"].asNullableStr(), UserRole.USER),
      level = d["level"].asInt(1).coerceIn(1, 200),
      experiencePoints = d["experiencePoints"].asLong(0L),
      wealthScore = d["wealthScore"].asLong(0L),
      charmScore = d["charmScore"].asLong(0L),
      followersCount = d["followersCount"].asInt(0),
      followingCount = d["followingCount"].asInt(0),
      visitorsCount = d["visitorsCount"].asInt(0),
      equippedFrameId = d["equippedFrameId"].asNullableStr()?.takeIf { it.isNotBlank() },
      equippedEntryEffectId = d["equippedEntryEffectId"].asNullableStr()?.takeIf { it.isNotBlank() },
      isOnline = d["isOnline"].asBool(false),
      isBanned = d["isBanned"].asBool(false),
      isVerified = d["isVerified"].asBool(false),
      suspendedUntilMillis = d["suspendedUntilMillis"].asLong(0L),
      banReason = d["banReason"].asNullableStr(),
      googleSubId = d["googleSubId"].asNullableStr(),
      createdAt = doc.timestampMillis("createdAt"),
      photoBase64 = photoBase64,
      ownedRoomId = d["ownedRoomId"].asNullableStr(),
      dateOfBirth = d["dateOfBirth"].asStr(""),
      showDobPublicly = d["showDobPublicly"].asBool(false),
      phoneNumber = d["phoneNumber"].asStr(""),
      phoneCountryCode = d["phoneCountryCode"].asStr(""),
      activeFrameUrl = d["activeFrameUrl"].asStr(""),
      chatBubbleId = d["chatBubbleId"].asStr(""),
      equippedProfileCardId = d["equippedProfileCardId"].asStr(""),
      equippedFloatingScreenId = d["equippedFloatingScreenId"].asStr(""),
      regionCode = d["regionCode"].asStr(""),
      regionName = d["regionName"].asStr(""),
      regionLocked = d["regionLocked"].asBool(false),
      regionLockedAt = d["regionLockedAt"].asLong(0L),
      regionUpdatedBy = d["regionUpdatedBy"].asStr(""),
      regionUpdatedAt = d["regionUpdatedAt"].asLong(0L)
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
    val effectiveDpB64 = room.dpBase64.ifBlank {
      if (room.coverUrl.startsWith("data:image/", ignoreCase = true)) room.coverUrl else ""
    }
    val effectiveCoverB64 = room.coverBase64.ifBlank {
      if (room.backgroundUrl.startsWith("data:image/", ignoreCase = true)) room.backgroundUrl else ""
    }
    return mapOf(
      "roomNumber" to (if (room.ownerLivoId > 0L) room.ownerLivoId else room.roomNumber.coerceAtLeast(1L)),
      "title" to room.title.take(100).ifBlank { "Voice Room" },
      "ownerId" to room.ownerId,
      "ownerLivoId" to room.ownerLivoId.coerceAtLeast(1L),
      "ownerName" to room.ownerName.take(80).ifBlank { "Host" },
      "ownerAvatar" to room.ownerAvatar.take(MAX_MEDIA_STR_LEN),
      "coverUrl" to room.coverUrl.take(MAX_MEDIA_STR_LEN),
      "backgroundUrl" to room.backgroundUrl.take(MAX_MEDIA_STR_LEN),
      "dpBase64" to effectiveDpB64.take(MAX_MEDIA_STR_LEN),
      "coverBase64" to effectiveCoverB64.take(MAX_MEDIA_STR_LEN),
      "ownerCountryFlag" to room.ownerCountryFlag.take(16),
      "regionCode" to room.regionCode.take(32),
      "countryCode" to room.countryCode.take(16),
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
      "areGamesEnabled" to room.areGamesEnabled,
      "lastHeartbeatAt" to room.lastHeartbeatAt,
      "createdAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp()
    )
  }

  fun roomFromDoc(doc: DocumentSnapshot): RoomEntity? {
    val d = doc.data ?: return null
    val ownerId = d["ownerId"].asStr()
    if (ownerId.isBlank()) return null
    val dpB64 = d["dpBase64"].asStr("")
    val coverB64 = d["coverBase64"].asStr("")
    val coverUrl = d["coverUrl"].asStr("").ifBlank { dpB64 }
    val backgroundUrl = d["backgroundUrl"].asStr("").ifBlank { coverB64 }
    return RoomEntity(
      id = doc.id,
      roomNumber = d["ownerLivoId"].asLong(0L).takeIf { it > 0L } ?: d["roomNumber"].asLong(100000L),
      title = d["title"].asStr("Voice Room"),
      ownerId = ownerId,
      ownerLivoId = d["ownerLivoId"].asLong(10000000L),
      ownerName = d["ownerName"].asStr("Host"),
      ownerAvatar = d["ownerAvatar"].asStr(""),
      coverUrl = coverUrl,
      backgroundUrl = backgroundUrl,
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
      chatRestriction = d["chatRestriction"].asStr("ALL"),
      areGamesEnabled = d["areGamesEnabled"].asBool(true),
      dpBase64 = dpB64,
      coverBase64 = coverB64,
      ownerCountryFlag = d["ownerCountryFlag"].asStr(""),
      regionCode = d["regionCode"].asStr(""),
      countryCode = d["countryCode"].asStr("")
    )
  }

  fun participantToCreateMap(p: RoomParticipantEntity): Map<String, Any> = mapOf(
    "roomId" to p.roomId,
    "userId" to p.userId,
    "userLivoId" to p.userLivoId.coerceAtLeast(1000000L),
    "userName" to p.userName.take(80).ifBlank { "Guest" },
    "userAvatar" to p.userAvatar.take(MAX_MEDIA_STR_LEN),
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
      "userAvatar" to seat.userAvatar?.take(MAX_MEDIA_STR_LEN),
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
    "userAvatar" to seat.userAvatar?.take(MAX_MEDIA_STR_LEN),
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
      "senderAvatar" to msg.senderAvatar.take(MAX_MEDIA_STR_LEN),
      "senderLivoId" to msg.senderLivoId,
      "messageType" to msg.messageType.take(32),
      "content" to msg.content.take(1000).ifBlank { " " },
      "giftIcon" to msg.giftIcon?.take(32),
      "giftQuantity" to msg.giftQuantity.coerceAtLeast(0),
      "replyToMessageId" to msg.replyToMessageId?.take(128),
      "replyToSenderName" to msg.replyToSenderName?.take(80),
      "replyToPreview" to msg.replyToPreview?.take(120),
      "mentionedUserId" to msg.mentionedUserId?.take(128),
      "stickerCode" to msg.stickerCode?.take(128),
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
      replyToMessageId = d["replyToMessageId"].asNullableStr(),
      replyToSenderName = d["replyToSenderName"].asNullableStr(),
      replyToPreview = d["replyToPreview"].asNullableStr(),
      mentionedUserId = d["mentionedUserId"].asNullableStr(),
      stickerCode = d["stickerCode"].asNullableStr(),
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
    "userAvatar" to cp.userAvatar.take(MAX_MEDIA_STR_LEN),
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
    "imageUrl" to banner.imageUrl.take(MAX_MEDIA_STR_LEN),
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
    "creatorAvatar" to reel.creatorAvatar.take(MAX_MEDIA_STR_LEN),
    "coverDrawableName" to reel.coverDrawableName.take(120),
    "videoUri" to reel.videoUri.take(1000),
    "mediaAssetId" to reel.mediaAssetId.take(128),
    "thumbnailUrl" to reel.thumbnailUrl.take(280000),
    "mediaType" to reel.mediaType.take(32),
    "aspectRatio" to reel.aspectRatio.toDouble(),
    "caption" to reel.caption.take(500).ifBlank { "MILO Moment" },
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
      coverDrawableName = d["coverDrawableName"].asStr(""),
      videoUri = d["videoUri"].asStr(""),
      mediaAssetId = d["mediaAssetId"].asStr(""),
      thumbnailUrl = d["thumbnailUrl"].asStr(""),
      mediaType = d["mediaType"].asStr("VIDEO"),
      aspectRatio = d["aspectRatio"].asDouble(0.5625).toFloat(),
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
    val logoB64 = d["logoBase64"].asStr("")
    val logoUrl = d["logoUrl"].asStr("").ifBlank { logoB64 }
    return AgencyEntity(
      id = doc.id,
      agencyCode = d["agencyCode"].asStr(""),
      name = d["name"].asStr(""),
      ownerId = ownerId,
      ownerLivoId = d["ownerLivoId"].asLong(0L),
      ownerName = d["ownerName"].asStr(""),
      bdId = d["bdId"].asNullableStr(),
      logoUrl = logoUrl,
      countryCode = d["countryCode"].asStr(""),
      countryName = d["countryName"].asStr(""),
      countryFlag = d["countryFlag"].asStr(""),
      regionCode = d["regionCode"].asStr(""),
      regionName = d["regionName"].asStr(""),
      description = d["description"].asStr(""),
      commissionRate = d["commissionRate"].asDouble(0.0),
      status = d["status"].asStr("ACTIVE"),
      totalMembers = d["totalMembers"].asInt(0),
      totalMonthlyDiamonds = d["totalMonthlyDiamonds"].asLong(0L),
      createdAt = doc.timestampMillis("createdAt"),
      logoBase64 = logoB64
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
      "userAvatar" to req.userAvatar.take(MAX_MEDIA_STR_LEN),
      "diamondsAmount" to req.diamondsAmount.coerceAtLeast(1L),
      "payoutUsdAmount" to req.payoutUsdAmount,
      "paymentMethod" to req.paymentMethod.take(60),
      "accountDetails" to req.accountDetails.take(240),
      "status" to req.status,
      "adminNote" to req.adminNote?.take(300),
      "processedAt" to req.processedAt,
      "resellerId" to req.resellerId.take(80),
      "resellerUserId" to req.resellerUserId.take(128),
      "resellerLivoId" to req.resellerLivoId,
      "resellerName" to req.resellerName.take(80),
      "exchangeRate" to req.exchangeRate,
      "estimatedCashAmount" to req.estimatedCashAmount,
      "currencyCode" to req.currencyCode.take(16).ifBlank { "USD" },
      "paymentProofUrl" to req.paymentProofUrl.take(450_000),
      "paymentTransactionId" to req.paymentTransactionId.take(128),
      "accountHolderName" to req.accountHolderName.take(120),
      "maskedAccountDetails" to req.maskedAccountDetails.take(240),
      "settlementUpdatedAt" to req.settlementUpdatedAt,
      "diamondRefunded" to req.diamondRefunded,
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
      userAvatar = d["userAvatar"].asStr(""),
      diamondsAmount = d["diamondsAmount"].asLong(0L),
      payoutUsdAmount = d["payoutUsdAmount"].asDouble(0.0),
      paymentMethod = d["paymentMethod"].asStr(""),
      accountDetails = d["accountDetails"].asStr(""),
      status = d["status"].asStr("PENDING"),
      adminNote = d["adminNote"].asNullableStr(),
      processedAt = (d["processedAt"] as? Number)?.toLong(),
      createdAt = doc.timestampMillis("createdAt"),
      resellerId = d["resellerId"].asStr(""),
      resellerUserId = d["resellerUserId"].asStr(""),
      resellerLivoId = d["resellerLivoId"].asLong(0L),
      resellerName = d["resellerName"].asStr(""),
      exchangeRate = d["exchangeRate"].asDouble(0.0),
      estimatedCashAmount = d["estimatedCashAmount"].asDouble(0.0),
      currencyCode = d["currencyCode"].asStr("USD"),
      paymentProofUrl = d["paymentProofUrl"].asStr(""),
      paymentTransactionId = d["paymentTransactionId"].asStr(""),
      accountHolderName = d["accountHolderName"].asStr(""),
      maskedAccountDetails = d["maskedAccountDetails"].asStr(""),
      settlementUpdatedAt = d["settlementUpdatedAt"].asLong(0L),
      diamondRefunded = d["diamondRefunded"].asBool(false)
    )
  }

  fun profileVisitToMap(visit: ProfileVisitEntity): Map<String, Any> = mapOf(
    "profileUserId" to visit.profileUserId,
    "visitorUserId" to visit.visitorUserId,
    "visitorLivoId" to visit.visitorLivoId,
    "visitorName" to visit.visitorName.take(80).ifBlank { "Member" },
    "visitorAvatar" to visit.visitorAvatar.take(MAX_MEDIA_STR_LEN),
    "visitedAt" to visit.visitedAt,
    "visitCount" to visit.visitCount.coerceAtLeast(1),
    "updatedAt" to FieldValue.serverTimestamp()
  )

  fun profileVisitFromDoc(doc: DocumentSnapshot): ProfileVisitEntity? {
    val d = doc.data ?: return null
    val profileUserId = d["profileUserId"].asStr()
    val visitorUserId = d["visitorUserId"].asStr(doc.id)
    if (profileUserId.isBlank() || visitorUserId.isBlank()) return null
    return ProfileVisitEntity(
      id = "${profileUserId}__${visitorUserId}",
      profileUserId = profileUserId,
      visitorUserId = visitorUserId,
      visitorLivoId = d["visitorLivoId"].asLong(0L),
      visitorName = d["visitorName"].asStr("Member"),
      visitorAvatar = d["visitorAvatar"].asStr(""),
      visitedAt = d["visitedAt"].asLong(doc.timestampMillis("updatedAt")),
      visitCount = d["visitCount"].asInt(1).coerceAtLeast(1)
    )
  }

  fun resellerToMap(r: ResellerProfileEntity): Map<String, Any> {
    val map = mutableMapOf<String, Any?>(
      "resellerId" to r.resellerId,
      "userId" to r.userId,
      "userLivoId" to r.userLivoId,
      "name" to r.name.take(80),
      "panelId" to r.panelId.take(128),
      "isSuperReseller" to r.isSuperReseller,
      "parentResellerUserId" to r.parentResellerUserId,
      "assignedAdminUserId" to r.assignedAdminUserId,
      "status" to r.status,
      "assignedCoinLimit" to r.assignedCoinLimit.coerceAtLeast(0L),
      "availableCoinInventory" to r.availableCoinInventory.coerceAtLeast(0L),
      "totalDistributedCoins" to r.totalDistributedCoins.coerceAtLeast(0L),
      "successfulOrders" to r.successfulOrders.coerceAtLeast(0),
      "pendingOrders" to r.pendingOrders.coerceAtLeast(0),
      "failedOrders" to r.failedOrders.coerceAtLeast(0),
      "reversedOrders" to r.reversedOrders.coerceAtLeast(0),
      "avatarUrl" to r.avatarUrl.take(MAX_MEDIA_STR_LEN),
      "contactInfo" to r.contactInfo.take(200),
      "paymentMethods" to r.paymentMethods.take(240),
      "exchangeRatePer10kDiamonds" to r.exchangeRatePer10kDiamonds.coerceAtLeast(0.0),
      "currencyCode" to r.currencyCode.take(16).ifBlank { "USD" },
      "minWithdrawalDiamonds" to r.minWithdrawalDiamonds.coerceAtLeast(1000L),
      "maxWithdrawalDiamonds" to r.maxWithdrawalDiamonds.coerceAtLeast(1000L),
      "isOnline" to r.isOnline,
      "createdAt" to r.createdAt,
      "updatedAt" to FieldValue.serverTimestamp()
    )
    @Suppress("UNCHECKED_CAST")
    return map.filterValues { it != null } as Map<String, Any>
  }

  fun resellerFromDoc(doc: DocumentSnapshot): ResellerProfileEntity? {
    val d = doc.data ?: return null
    val resellerId = d["resellerId"].asStr(doc.id)
    val userId = d["userId"].asStr()
    if (resellerId.isBlank() || userId.isBlank()) return null
    return ResellerProfileEntity(
      resellerId = resellerId,
      userId = userId,
      userLivoId = d["userLivoId"].asLong(0L),
      name = d["name"].asStr("Reseller"),
      panelId = d["panelId"].asStr(""),
      isSuperReseller = d["isSuperReseller"].asBool(false),
      parentResellerUserId = d["parentResellerUserId"].asNullableStr(),
      assignedAdminUserId = d["assignedAdminUserId"].asNullableStr(),
      status = d["status"].asStr("ACTIVE"),
      assignedCoinLimit = d["assignedCoinLimit"].asLong(0L),
      availableCoinInventory = d["availableCoinInventory"].asLong(0L),
      totalDistributedCoins = d["totalDistributedCoins"].asLong(0L),
      successfulOrders = d["successfulOrders"].asInt(0),
      pendingOrders = d["pendingOrders"].asInt(0),
      failedOrders = d["failedOrders"].asInt(0),
      reversedOrders = d["reversedOrders"].asInt(0),
      createdAt = d["createdAt"].asLong(doc.timestampMillis("createdAt")),
      avatarUrl = d["avatarUrl"].asStr(""),
      contactInfo = d["contactInfo"].asStr(""),
      paymentMethods = d["paymentMethods"].asStr(""),
      exchangeRatePer10kDiamonds = d["exchangeRatePer10kDiamonds"].asDouble(0.02),
      currencyCode = d["currencyCode"].asStr("USD"),
      minWithdrawalDiamonds = d["minWithdrawalDiamonds"].asLong(50000L),
      maxWithdrawalDiamonds = d["maxWithdrawalDiamonds"].asLong(10000000L),
      isOnline = d["isOnline"].asBool(true)
    )
  }

  // =========================================================================
  // Stories, Dynamic Gifts, Room Games & CP System Configuration
  // =========================================================================
  fun storyToCreateMap(story: StoryEntity): Map<String, Any> = mapOf(
    "userId" to story.userId,
    "userName" to story.userName.take(80).ifBlank { "User" },
    "userAvatar" to story.userAvatar.take(MAX_MEDIA_STR_LEN),
    "mediaUrl" to story.mediaUrl.take(MAX_MEDIA_STR_LEN).ifBlank { story.mediaDrawableName },
    "mediaAssetId" to story.mediaAssetId.take(128),
    "thumbnailUrl" to story.thumbnailUrl.take(280000),
    "mediaType" to if (story.mediaType == "VIDEO") "VIDEO" else "IMAGE",
    "extraMediaJson" to story.extraMediaJson.take(8000),
    "durationSec" to story.durationSec.coerceAtLeast(1),
    "caption" to story.caption.take(500),
    "privacy" to if (story.privacy in listOf("PUBLIC", "FRIENDS", "PRIVATE")) story.privacy else "PUBLIC",
    "viewsCount" to story.viewsCount.coerceAtLeast(0),
    "reactionsCount" to story.reactionsCount.coerceAtLeast(0),
    "commentsCount" to story.commentsCount.coerceAtLeast(0),
    "isDeleted" to story.isDeleted,
    "expiresAtMillis" to story.expiresAt,
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
  )

  fun storyFromDoc(doc: DocumentSnapshot): StoryEntity? {
    val d = doc.data ?: return null
    val uid = d["userId"].asStr()
    val mediaUrl = d["mediaUrl"].asStr()
    if (uid.isBlank() || mediaUrl.isBlank()) return null
    return StoryEntity(
      id = doc.id,
      userId = uid,
      userName = d["userName"].asStr("User"),
      userAvatar = d["userAvatar"].asStr(""),
      mediaDrawableName = "",
      mediaUrl = mediaUrl,
      mediaAssetId = d["mediaAssetId"].asStr(""),
      thumbnailUrl = d["thumbnailUrl"].asStr(""),
      mediaType = d["mediaType"].asStr("IMAGE"),
      extraMediaJson = d["extraMediaJson"].asStr("[]"),
      durationSec = d["durationSec"].asInt(5),
      caption = d["caption"].asStr(""),
      privacy = d["privacy"].asStr("PUBLIC"),
      viewsCount = d["viewsCount"].asInt(0),
      reactionsCount = d["reactionsCount"].asInt(0),
      commentsCount = d["commentsCount"].asInt(0),
      isViewed = false,
      isMine = false,
      isDeleted = d["isDeleted"].asBool(false),
      expiresAt = d["expiresAtMillis"].asLong(0L),
      createdAt = doc.timestampMillis("createdAt")
    )
  }

  fun dynamicGiftToCreateMap(gift: DynamicGiftEntity): Map<String, Any> {
    val safeIconUrl = gift.iconUrl.take(940_000)
    val safeThumbUrl = gift.thumbnailUrl.take((940_000 - safeIconUrl.length).coerceAtLeast(0).coerceAtMost(180_000))
    val remainingAnimBudget = (940_000 - safeIconUrl.length - safeThumbUrl.length).coerceAtLeast(0)
    val normalizedSection = GiftSection.normalize(gift.section)
    return mapOf(
      "id" to gift.id,
      "name" to gift.name.take(80),
      "description" to gift.description.take(300),
      "categoryId" to gift.categoryId.take(80),
      "categoryName" to gift.categoryName.take(80),
      "giftType" to gift.giftType.take(40),
      "coinPrice" to gift.coinPrice.coerceAtLeast(1L),
      "receiverDiamondReward" to gift.receiverDiamondReward,
      "platformCommissionCoins" to gift.platformCommissionCoins,
      "promotionalPoolAllocationCoins" to gift.promotionalPoolAllocationCoins,
      "senderXpReward" to gift.senderXpReward,
      "charmPoints" to gift.charmPoints,
      "wealthPoints" to gift.wealthPoints,
      "iconEmoji" to gift.iconEmoji.take(16),
      "iconUrl" to safeIconUrl,
      "thumbnailUrl" to safeThumbUrl,
      "videoUrl" to gift.videoUrl.take(2048),
      "section" to normalizedSection,
      "animationBase64" to gift.animationBase64.take(remainingAnimBudget),
      "animationMimeType" to gift.animationMimeType.take(64),
      "animationType" to gift.animationType.take(40),
      "animationDurationSec" to gift.animationDurationSec,
      "hasSoundEffect" to gift.hasSoundEffect,
      "sortOrder" to gift.sortOrder,
      "status" to gift.status,
      "isAvailable" to gift.isAvailable,
      "showInStore" to gift.showInStore,
      "allowSendingInRooms" to gift.allowSendingInRooms,
      "allowSendingInChat" to gift.allowSendingInChat,
      "allowSendingInProfile" to gift.allowSendingInProfile,
      "allowSendingInMoments" to gift.allowSendingInMoments,
      "allowSendingInLive" to gift.allowSendingInLive,
      "isSeasonalEvent" to gift.isSeasonalEvent,
      "requiredVipLevel" to gift.requiredVipLevel,
      "updatedBy" to gift.updatedBy.take(80),
      "createdAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp()
    )
  }

  fun dynamicGiftFromDoc(doc: DocumentSnapshot): DynamicGiftEntity? {
    val d = doc.data ?: return null
    val name = d["name"].asStr()
    if (name.isBlank()) return null
    return DynamicGiftEntity(
      id = d["id"].asStr(doc.id),
      name = name,
      description = d["description"].asStr(""),
      categoryId = d["categoryId"].asStr("cat_popular"),
      categoryName = d["categoryName"].asStr("Popular"),
      giftType = d["giftType"].asStr("NORMAL"),
      coinPrice = d["coinPrice"].asLong(10L),
      receiverDiamondReward = d["receiverDiamondReward"].asLong(-1L),
      platformCommissionCoins = d["platformCommissionCoins"].asLong(0L),
      promotionalPoolAllocationCoins = d["promotionalPoolAllocationCoins"].asLong(0L),
      senderXpReward = d["senderXpReward"].asLong(10L),
      charmPoints = d["charmPoints"].asLong(10L),
      wealthPoints = d["wealthPoints"].asLong(10L),
      iconEmoji = d["iconEmoji"].asStr("🎁"),
      iconUrl = d["iconUrl"].asStr(""),
      thumbnailUrl = d["thumbnailUrl"].asStr(""),
      videoUrl = d["videoUrl"].asStr(""),
      section = GiftSection.normalize(d["section"].asStr(GiftSection.NORMAL)),
      animationBase64 = d["animationBase64"].asStr(""),
      animationMimeType = d["animationMimeType"].asStr(""),
      animationType = d["animationType"].asStr("SPARKLE"),
      animationDurationSec = d["animationDurationSec"].asInt(3),
      hasSoundEffect = d["hasSoundEffect"].asBool(true),
      sortOrder = d["sortOrder"].asInt(10),
      status = d["status"].asStr("PUBLISHED"),
      isAvailable = d["isAvailable"].asBool(true),
      showInStore = d["showInStore"].asBool(true),
      allowSendingInRooms = d["allowSendingInRooms"].asBool(true),
      allowSendingInChat = d["allowSendingInChat"].asBool(true),
      allowSendingInProfile = d["allowSendingInProfile"].asBool(true),
      allowSendingInMoments = d["allowSendingInMoments"].asBool(true),
      allowSendingInLive = d["allowSendingInLive"].asBool(true),
      isSeasonalEvent = d["isSeasonalEvent"].asBool(false),
      requiredVipLevel = d["requiredVipLevel"].asInt(0),
      updatedBy = d["updatedBy"].asStr("OFFICIAL"),
      updatedAt = doc.timestampMillis("updatedAt"),
      createdAt = doc.timestampMillis("createdAt")
    )
  }

  fun gameSessionToCreateMap(s: RoomGameSessionEntity): Map<String, Any> = mapOf(
    "sessionId" to s.sessionId,
    "roomId" to s.roomId,
    "gameId" to s.gameId,
    "gameName" to s.gameName.take(80),
    "hostUserId" to s.hostUserId,
    "hostUserName" to s.hostUserName.take(80),
    "status" to s.status,
    "playersJson" to s.playersJson.take(30000),
    "boardStateJson" to s.boardStateJson.take(30000),
    "entryCostCoins" to s.entryCostCoins,
    "rewardPoolCoins" to s.rewardPoolCoins,
    "winnerIdsCsv" to s.winnerIdsCsv.take(1000),
    "winnerSummary" to s.winnerSummary.take(400),
    "rewardsDistributed" to s.rewardsDistributed,
    "roundNumber" to s.roundNumber,
    "turnDeadlineAt" to s.turnDeadlineAt,
    "endedAtMillis" to s.endedAt,
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
  )

  fun gameSessionFromDoc(doc: DocumentSnapshot): RoomGameSessionEntity? {
    val d = doc.data ?: return null
    val sessionId = d["sessionId"].asStr(doc.id)
    val roomId = d["roomId"].asStr()
    if (sessionId.isBlank() || roomId.isBlank()) return null
    return RoomGameSessionEntity(
      sessionId = sessionId,
      roomId = roomId,
      gameId = d["gameId"].asStr(),
      gameName = d["gameName"].asStr("Game"),
      hostUserId = d["hostUserId"].asStr(),
      hostUserName = d["hostUserName"].asStr("Host"),
      status = d["status"].asStr("ACTIVE"),
      playersJson = d["playersJson"].asStr("[]"),
      boardStateJson = d["boardStateJson"].asStr("{}"),
      entryCostCoins = d["entryCostCoins"].asLong(0L),
      rewardPoolCoins = d["rewardPoolCoins"].asLong(0L),
      winnerIdsCsv = d["winnerIdsCsv"].asStr(""),
      winnerSummary = d["winnerSummary"].asStr(""),
      rewardsDistributed = d["rewardsDistributed"].asBool(false),
      roundNumber = d["roundNumber"].asInt(1),
      turnDeadlineAt = d["turnDeadlineAt"].asLong(0L),
      startedAt = doc.timestampMillis("createdAt"),
      endedAt = d["endedAtMillis"].asLong(0L),
      updatedAt = doc.timestampMillis("updatedAt")
    )
  }

  fun roomGiftEventFromDoc(doc: DocumentSnapshot): RoomGiftAnimationEvent? {
    val d = doc.data ?: return null
    val roomId = d["roomId"].asStr()
    if (roomId.isBlank()) return null
    return RoomGiftAnimationEvent(
      eventId = doc.id,
      roomId = roomId,
      senderId = d["senderId"].asStr(),
      senderName = d["senderName"].asStr("Sender"),
      receiverName = d["receiverName"].asStr("Host"),
      giftId = d["giftId"].asStr(),
      giftName = d["giftName"].asStr("Gift"),
      iconEmoji = d["iconEmoji"].asStr("🎁"),
      iconUrl = d["iconUrl"].asStr(""),
      videoUrl = d["videoUrl"].asStr(""),
      animationBase64 = d["animationBase64"].asStr(""),
      animationMimeType = d["animationMimeType"].asStr(""),
      count = d["count"].asInt(1),
      totalCoins = d["totalCoins"].asLong(0L),
      animationType = d["animationType"].asStr("SPARKLE"),
      durationSec = d["durationSec"].asInt(3),
      isLucky = d["isLucky"].asBool(false),
      timestamp = doc.timestampMillis("createdAt"),
      soundUrl = d["soundUrl"].asStr(""),
      soundVolume = ((d["soundVolume"] as? Number)?.toFloat() ?: 0.85f).coerceIn(0f, 1f),
      soundEnabled = d["soundEnabled"].asBool(true),
      animationEnabled = d["animationEnabled"].asBool(true)
    )
  }

  fun roomEntryEventFromDoc(doc: DocumentSnapshot): RoomEntryEvent? {
    val d = doc.data ?: return null
    val roomId = d["roomId"].asStr()
    val userId = d["userId"].asStr()
    if (roomId.isBlank() || userId.isBlank()) return null
    return RoomEntryEvent(
      eventId = d["eventId"].asStr(doc.id),
      roomId = roomId,
      userId = userId,
      userLivoId = d["userLivoId"].asLong(0L),
      userName = d["userName"].asStr("Member"),
      userAvatar = d["userAvatar"].asStr(""),
      frameUrl = d["frameUrl"].asStr(""),
      effectId = d["effectId"].asStr(""),
      effectName = d["effectName"].asStr(""),
      bannerImageUrl = d["bannerImageUrl"].asStr(""),
      videoUrl = d["videoUrl"].asStr(""),
      animationStyle = d["animationStyle"].asStr("ROYAL_ARRIVAL"),
      primaryColorHex = d["primaryColorHex"].asLong(0xFF8B5CF6L),
      secondaryColorHex = d["secondaryColorHex"].asLong(0xFF22D3EEL),
      durationSec = d["durationSec"].asInt(4).coerceIn(2, 15),
      timestamp = doc.timestampMillis("createdAt", d["timestampMillis"].asLong(System.currentTimeMillis())),
      soundUrl = d["soundUrl"].asStr(""),
      soundVolume = ((d["soundVolume"] as? Number)?.toFloat() ?: 0.85f).coerceIn(0f, 1f),
      soundEnabled = d["soundEnabled"].asBool(true),
      animationEnabled = d["animationEnabled"].asBool(true),
      priority = d["priority"].asInt(5).coerceIn(1, 10)
    )
  }

  fun roomEmojiEventFromDoc(doc: DocumentSnapshot): RoomEmojiEventEntity? {
    val d = doc.data ?: return null
    val roomId = d["roomId"].asStr()
    val userId = d["senderUid"].asStr("").ifBlank { d["userId"].asStr() }
    val emojiId = d["emojiId"].asStr()
    if (roomId.isBlank() || userId.isBlank() || emojiId.isBlank()) return null
    val mediaUrl = d["mediaUrl"].asStr("")
    val animationUrl = d["animationUrl"].asStr("").ifBlank { mediaUrl }
    val seatIdx = d["seatIndex"].asInt(d["seatId"].asStr("-1").toIntOrNull() ?: -1)
    val duration = d["durationMs"].asLong(d["duration"].asLong(2400L))
    val serverCreatedAt = doc.timestampMillis("createdAt", 0L)
    val resolvedTimestamp = if (serverCreatedAt > 0L) serverCreatedAt else d["timestampMillis"].asLong(System.currentTimeMillis())
    return RoomEmojiEventEntity(
      eventId = d["eventId"].asStr(doc.id),
      roomId = roomId,
      userId = userId,
      userName = d["userName"].asStr("Member"),
      userAvatar = d["userAvatar"].asStr(""),
      seatIndex = seatIdx,
      emojiId = emojiId,
      emojiSymbol = d["emojiSymbol"].asStr("✨"),
      emojiName = d["emojiName"].asStr("Emoji"),
      mediaUrl = mediaUrl,
      animationUrl = animationUrl,
      mimeType = d["mimeType"].asStr("image/png"),
      isAnimated = d["isAnimated"].asBool(true),
      animationStyle = d["animationStyle"].asStr(EmojiAnimationStyle.SPRING_POP.name),
      eventType = d["eventType"].asStr("ROOM_REACTION"),
      eventStatus = d["eventStatus"].asStr("ACTIVE"),
      timestamp = resolvedTimestamp,
      durationMs = duration
    )
  }
}
