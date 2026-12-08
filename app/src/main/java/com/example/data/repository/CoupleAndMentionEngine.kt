package com.example.data.repository

import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.remote.cloud.LivoCloudWriters
import com.example.data.remote.cloud.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class CoupleAndMentionEngine(
  private val database: LivoDatabase,
  private val getCurrentUser: () -> UserEntity?,
  private val cloudWriters: () -> LivoCloudWriters
) {
  private val dao = database.platformUpgradeDao()

  fun observeRequestsForUser(userId: String): Flow<List<CoupleRequestEntity>> = dao.observeCoupleRequestsForUser(userId)
  fun observeActiveCoupleForUser(userId: String): Flow<CoupleRelationshipEntity?> = dao.observeActiveCoupleForUser(userId)
  fun observeTopCouples(): Flow<List<CoupleRelationshipEntity>> = dao.observeTopCoupleRelationships()
  fun observeCoupleHistory(relationshipId: String): Flow<List<CoupleHistoryEntity>> = dao.observeCoupleHistory(relationshipId)
  fun observePrivacy(userId: String): Flow<CouplePrivacyEntity> =
    dao.observeCouplePrivacy(userId).map { it ?: CouplePrivacyEntity(userId = userId) }
  fun observeMentionsForUser(userId: String): Flow<List<MentionEntity>> = dao.observeMentionsForUser(userId)

  suspend fun sendCoupleRequest(
    targetUserId: String,
    relationshipTitle: String,
    message: String = ""
  ): Result<String> = withContext(Dispatchers.IO) {
    val sender = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (sender.id == targetUserId) {
      return@withContext Result.failure(IllegalArgumentException("You cannot send a CP request to yourself."))
    }
    val receiver = database.userDao().getUserById(targetUserId)
      ?: return@withContext Result.failure(IllegalArgumentException("User not found"))

    val senderActive = dao.getActiveCoupleForUser(sender.id)
    if (senderActive != null) {
      return@withContext Result.failure(IllegalStateException("You already have an active CP partner. End that relationship first."))
    }
    val receiverActive = dao.getActiveCoupleForUser(targetUserId)
    if (receiverActive != null) {
      return@withContext Result.failure(IllegalStateException("${receiver.nickname} already has an active CP partner."))
    }

    val privacy = dao.getCouplePrivacy(targetUserId)
    if (privacy != null && !privacy.allowCpRequests) {
      return@withContext Result.failure(IllegalStateException("${receiver.nickname} has disabled incoming CP requests."))
    }

    val req = CoupleRequestEntity(
      senderId = sender.id,
      senderLivoId = sender.livoId,
      senderName = sender.nickname,
      senderAvatar = sender.avatarUrl,
      receiverId = receiver.id,
      receiverLivoId = receiver.livoId,
      receiverName = receiver.nickname,
      receiverAvatar = receiver.avatarUrl,
      relationshipTitle = relationshipTitle.ifBlank { "Soulmate" },
      message = message.trim().take(200),
      status = "PENDING"
    )
    dao.upsertCoupleRequest(req)
    cloudWriters().syncCoupleRequest(req)

    database.socialDao().insertNotification(
      NotificationEntity(
        userId = receiver.id,
        title = "New CP Request 💖",
        content = "${sender.nickname} sent you a $relationshipTitle CP request!",
        type = "CP_REQUEST"
      )
    )
    Result.success("CP request sent to ${receiver.nickname}")
  }

  suspend fun respondToCoupleRequest(requestId: String, accept: Boolean): Result<String> = withContext(Dispatchers.IO) {
    val current = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val req = dao.getCoupleRequestById(requestId)
      ?: return@withContext Result.failure(IllegalArgumentException("CP request not found"))

    if (req.status != "PENDING") {
      return@withContext Result.failure(IllegalStateException("This request has already been ${req.status.lowercase()}."))
    }
    val now = System.currentTimeMillis()
    if (!accept) {
      val updatedStatus = if (current.id == req.senderId) "CANCELLED" else "REJECTED"
      val updated = req.copy(status = updatedStatus, respondedAt = now)
      dao.upsertCoupleRequest(updated)
      cloudWriters().syncCoupleRequest(updated)
      return@withContext Result.success("CP request $updatedStatus")
    }

    if (current.id != req.receiverId) {
      return@withContext Result.failure(IllegalStateException("Only the recipient can accept a CP request."))
    }

    if (dao.getActiveCoupleForUser(req.senderId) != null || dao.getActiveCoupleForUser(req.receiverId) != null) {
      val cancelled = req.copy(status = "CANCELLED", respondedAt = now)
      dao.upsertCoupleRequest(cancelled)
      return@withContext Result.failure(IllegalStateException("One of the users already has an active CP partner."))
    }

    val accepted = req.copy(status = "ACCEPTED", respondedAt = now)
    dao.upsertCoupleRequest(accepted)
    cloudWriters().syncCoupleRequest(accepted)

    val rel = CoupleRelationshipEntity(
      partnerOneId = req.senderId,
      partnerOneLivoId = req.senderLivoId,
      partnerOneName = req.senderName,
      partnerOneAvatar = req.senderAvatar,
      partnerTwoId = req.receiverId,
      partnerTwoLivoId = req.receiverLivoId,
      partnerTwoName = req.receiverName,
      partnerTwoAvatar = req.receiverAvatar,
      relationshipTitle = req.relationshipTitle,
      status = "ACTIVE",
      couplePoints = 100L,
      coupleLevel = 1,
      connectedAt = now,
      anniversaryAt = now
    )
    dao.upsertCoupleRelationship(rel)
    dao.insertCoupleHistory(
      CoupleHistoryEntity(
        relationshipId = rel.relationshipId,
        senderId = req.senderId,
        receiverId = req.receiverId,
        eventType = "FORMED",
        pointsAdded = 100L,
        details = "${req.senderName} & ${req.receiverName} became ${req.relationshipTitle} partners!"
      )
    )
    cloudWriters().syncCoupleRelationship(rel)

    database.socialDao().insertNotification(
      NotificationEntity(
        userId = req.senderId,
        title = "CP Request Accepted 💞",
        content = "${req.receiverName} accepted your ${req.relationshipTitle} CP request!",
        type = "CP_ACCEPTED"
      )
    )
    Result.success("You and ${req.senderName} are now ${req.relationshipTitle} partners!")
  }

  suspend fun endRelationship(relationshipId: String): Result<String> = withContext(Dispatchers.IO) {
    val current = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val rel = dao.getActiveCoupleForUser(current.id)
      ?: return@withContext Result.failure(IllegalStateException("No active CP relationship found"))
    if (rel.relationshipId != relationshipId) {
      return@withContext Result.failure(IllegalStateException("Relationship mismatch"))
    }
    val now = System.currentTimeMillis()
    val ended = rel.copy(status = "ENDED", endedAt = now)
    dao.upsertCoupleRelationship(ended)
    dao.insertCoupleHistory(
      CoupleHistoryEntity(
        relationshipId = rel.relationshipId,
        senderId = current.id,
        receiverId = if (rel.partnerOneId == current.id) rel.partnerTwoId else rel.partnerOneId,
        eventType = "ENDED",
        pointsAdded = 0L,
        details = "${current.nickname} ended the CP relationship"
      )
    )
    cloudWriters().syncCoupleRelationship(ended)
    Result.success("CP relationship ended")
  }

  suspend fun recordPartnerGiftPoints(senderId: String, receiverId: String, coins: Long, giftName: String) =
    withContext(Dispatchers.IO) {
      val rel = dao.getActiveCoupleForUser(senderId) ?: return@withContext
      val isBetweenPartners =
        (rel.partnerOneId == senderId && rel.partnerTwoId == receiverId) ||
          (rel.partnerTwoId == senderId && rel.partnerOneId == receiverId)
      if (!isBetweenPartners || coins <= 0L) return@withContext

      val newPts = rel.couplePoints + coins
      val newLevel = (1 + (newPts / 2_000L).toInt()).coerceIn(1, 50)
      val updated = rel.copy(couplePoints = newPts, coupleLevel = newLevel)
      dao.upsertCoupleRelationship(updated)
      dao.insertCoupleHistory(
        CoupleHistoryEntity(
          relationshipId = rel.relationshipId,
          senderId = senderId,
          receiverId = receiverId,
          eventType = "GIFT_SHARED",
          pointsAdded = coins,
          details = "Shared $giftName (+$coins CP)"
        )
      )
      cloudWriters().syncCoupleRelationship(updated)
    }

  suspend fun updatePrivacy(allowCpRequests: Boolean, showCpPublicly: Boolean, allowMentionsFrom: String): Result<String> =
    withContext(Dispatchers.IO) {
      val current = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      val priv = CouplePrivacyEntity(
        userId = current.id,
        allowCpRequests = allowCpRequests,
        showCpPublicly = showCpPublicly,
        allowMentionsFrom = allowMentionsFrom,
        updatedAt = System.currentTimeMillis()
      )
      dao.upsertCouplePrivacy(priv)
      Result.success("Privacy preferences updated")
    }

  suspend fun recordMention(roomId: String, targetUser: UserEntity, messagePreview: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      val sender = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      val privacy = dao.getCouplePrivacy(targetUser.id)
      when (privacy?.allowMentionsFrom) {
        "NONE" -> return@withContext Result.failure(IllegalStateException("${targetUser.nickname} disabled mentions."))
        "FOLLOWERS" -> {
          val follows = database.userDao().isFollowing(sender.id, targetUser.id) > 0
          if (!follows && sender.role != UserRole.OFFICIAL) {
            return@withContext Result.failure(IllegalStateException("Only followers can mention ${targetUser.nickname}."))
          }
        }
      }
      val mention = MentionEntity(
        roomId = roomId,
        senderId = sender.id,
        senderName = sender.nickname,
        mentionedUserId = targetUser.id,
        mentionedUserName = targetUser.nickname,
        messagePreview = messagePreview.take(180)
      )
      dao.insertMention(mention)
      database.socialDao().insertNotification(
        NotificationEntity(
          userId = targetUser.id,
          title = "${sender.nickname} mentioned you",
          content = messagePreview.take(140),
          type = "MENTION"
        )
      )
      Result.success(Unit)
    }
}
