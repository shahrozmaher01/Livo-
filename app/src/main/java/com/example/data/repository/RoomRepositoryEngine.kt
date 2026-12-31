package com.example.data.repository

import android.content.Context
import com.example.data.audio.VoiceAudioConfig
import com.example.data.audio.VoiceEngine
import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.remote.cloud.LivoCloudWriters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.sqrt

class RoomRepositoryEngine(
  private val context: Context,
  private val database: LivoDatabase,
  private val voiceEngine: VoiceEngine,
  private val getCurrentUser: () -> UserEntity?,
  private val getCurrentRoom: () -> RoomEntity?,
  private val setCurrentRoom: (RoomEntity?) -> Unit,
  private val getPeriodStartMillis: (RankingPeriod, Long) -> Long,
  private val cloudWriters: () -> LivoCloudWriters? = { null }
) {
  private val roomDao = database.roomDao()
  private val advDao = database.roomAdvancedDao()
  private val userDao = database.userDao()
  private val socialDao = database.socialDao()
  private val walletDao = database.walletDao()

  // Session caches (non-sensitive operational state)
  private val unlockedPasswordRooms = ConcurrentHashMap.newKeySet<String>()
  private val lastUserSeatIndex = ConcurrentHashMap<String, Int>() // "roomId:userId" -> seatIndex
  private val lastUserChatAt = ConcurrentHashMap<String, Long>()   // "roomId:userId" -> timestamp
  private val recentJoinBroadcastAt = ConcurrentHashMap<String, Long>() // "roomId:userId" -> timestamp

  // ==========================================================================
  // Observation Flows
  // ==========================================================================
  fun observeRoomMemberPermissions(roomId: String): Flow<List<RoomMemberPermissionEntity>> =
    advDao.observeRoomMemberPermissions(roomId)

  fun observePendingInvitationForUser(roomId: String, userId: String): Flow<RoomSeatInvitationEntity?> =
    advDao.observePendingInvitationForUser(roomId, userId)

  fun observePendingSeatRequests(roomId: String): Flow<List<RoomSeatRequestEntity>> =
    advDao.observePendingSeatRequests(roomId)

  fun observeAnnouncements(roomId: String): Flow<List<RoomAnnouncementEntity>> =
    advDao.observeAnnouncements(roomId)

  fun observeRoomEvents(roomId: String): Flow<List<RoomEventEntity>> =
    advDao.observeRoomEvents(roomId)

  fun observeAllActiveRoomEvents(): Flow<List<RoomEventEntity>> =
    advDao.observeAllActiveRoomEvents()

  fun observeEventParticipants(eventId: String): Flow<List<RoomEventParticipantEntity>> =
    advDao.observeEventParticipants(eventId)

  fun observeRoomBans(roomId: String): Flow<List<RoomBanRestrictionEntity>> =
    advDao.observeRoomBans(roomId)

  fun observeJoinRequests(roomId: String): Flow<List<RoomJoinRequestEntity>> =
    advDao.observeJoinRequests(roomId)

  fun observeVisibleMessages(roomId: String): Flow<List<RoomMessageEntity>> =
    advDao.observeVisibleRoomMessages(roomId)

  fun observePinnedMessages(roomId: String): Flow<List<RoomMessageEntity>> =
    advDao.observePinnedMessages(roomId)

  fun observeRoomGiftHistory(roomId: String): Flow<List<GiftTransactionEntity>> =
    advDao.observeRoomGiftHistory(roomId)

  fun observeRoomAuditLogs(roomId: String): Flow<List<AuditLogEntity>> =
    advDao.observeRoomAuditLogs(roomId)

  fun observeAppealsForRoom(roomId: String): Flow<List<RoomAppealEntity>> =
    advDao.observeAppealsForRoom(roomId)

  fun observeAudioSettings(userId: String): Flow<RoomAudioSettingsEntity?> =
    advDao.observeAudioSettings(userId)

  // ==========================================================================
  // Role Hierarchy & Granular Permission Checks
  // ==========================================================================
  suspend fun resolveUserRoomRole(roomId: String, userId: String): RoomRoleType {
    val room = roomDao.getRoomById(roomId) ?: return RoomRoleType.USER
    if (room.ownerId == userId) return RoomRoleType.ROOM_OWNER
    val assigned = advDao.getMemberPermission(roomId, userId)
    if (assigned != null) {
      return runCatching { RoomRoleType.valueOf(assigned.roomRole) }.getOrDefault(RoomRoleType.MODERATOR)
    }
    val globalUser = userDao.getUserById(userId)
    if (globalUser != null && (globalUser.role == UserRole.OFFICIAL || globalUser.role == UserRole.SUPER_ADMIN)) {
      return RoomRoleType.SUPER_ADMIN
    }
    return RoomRoleType.USER
  }

  suspend fun hasPermission(roomId: String, userId: String, permission: RoomPermission): Boolean {
    val room = roomDao.getRoomById(roomId) ?: return false
    if (room.ownerId == userId) return true
    val globalUser = userDao.getUserById(userId)
    if (globalUser != null && (globalUser.role == UserRole.OFFICIAL || globalUser.role == UserRole.SUPER_ADMIN)) {
      return true
    }
    val assigned = advDao.getMemberPermission(roomId, userId) ?: return false
    val role = runCatching { RoomRoleType.valueOf(assigned.roomRole) }.getOrDefault(RoomRoleType.MODERATOR)
    if (role == RoomRoleType.ROOM_OWNER || role == RoomRoleType.SUPER_ADMIN) return true
    return assigned.permissionsCsv.split(",").any { it.trim() == permission.name }
  }

  suspend fun assignRoomMemberRole(
    roomId: String,
    targetUserId: String,
    roomRole: RoomRoleType,
    permissions: Set<RoomPermission>
  ): Result<String> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val room = roomDao.getRoomById(roomId) ?: return@withContext Result.failure(IllegalArgumentException("Room not found"))
    if (room.ownerId != actor.id && actor.role != UserRole.OFFICIAL && actor.role != UserRole.SUPER_ADMIN) {
      return@withContext Result.failure(IllegalStateException("Only the room owner can manage room admins and moderators"))
    }
    if (targetUserId == room.ownerId) {
      return@withContext Result.failure(IllegalArgumentException("Cannot reassign the room owner"))
    }
    val target = userDao.getUserById(targetUserId) ?: return@withContext Result.failure(IllegalArgumentException("User not found"))

    val csv = if (roomRole == RoomRoleType.SUPER_ADMIN) {
      RoomPermission.allCsv
    } else {
      permissions.joinToString(",") { it.name }
    }

    val entity = RoomMemberPermissionEntity(
      roomId = roomId,
      userId = target.id,
      userLivoId = target.livoId,
      userName = target.nickname,
      userAvatar = target.avatarUrl,
      roomRole = roomRole.name,
      permissionsCsv = csv,
      assignedById = actor.id
    )
    advDao.upsertMemberPermission(entity)
    cloudWriters()?.syncRoomMemberPermission(entity)

    writeAudit(
      actor = actor,
      action = "ROOM_ASSIGN_ROLE",
      targetId = target.id,
      roomId = roomId,
      newValue = "${roomRole.name} [$csv]",
      details = "Assigned ${roomRole.displayName} in room ${room.title} (${room.roomNumber}) to ${target.nickname}"
    )
    Result.success("Updated ${target.nickname} to ${roomRole.displayName}")
  }

  suspend fun revokeRoomMemberRole(roomId: String, targetUserId: String): Result<String> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val room = roomDao.getRoomById(roomId) ?: return@withContext Result.failure(IllegalArgumentException("Room not found"))
    if (room.ownerId != actor.id && actor.role != UserRole.OFFICIAL && actor.role != UserRole.SUPER_ADMIN) {
      return@withContext Result.failure(IllegalStateException("Only room owner can revoke admin/moderator roles"))
    }
    advDao.deleteMemberPermission(roomId, targetUserId)
    cloudWriters()?.deleteRoomMemberPermission(roomId, targetUserId)
    writeAudit(
      actor = actor,
      action = "ROOM_REVOKE_ROLE",
      targetId = targetUserId,
      roomId = roomId,
      details = "Revoked room staff role for user $targetUserId in ${room.title}"
    )
    Result.success("Room staff role removed")
  }

  // ==========================================================================
  // Seat Layout (8 / 12 / 16 / 20) & All 12 Seat Actions
  // ==========================================================================
  suspend fun setSeatLayout(roomId: String, newSeatCount: Int): Result<Int> = withContext(Dispatchers.IO) {
    if (newSeatCount !in listOf(8, 12, 16, 20)) {
      return@withContext Result.failure(IllegalArgumentException("Supported seat layouts are 8, 12, 16, or 20"))
    }
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val room = roomDao.getRoomById(roomId) ?: return@withContext Result.failure(IllegalArgumentException("Room not found"))
    if (room.ownerId != actor.id && actor.role != UserRole.OFFICIAL && actor.role != UserRole.SUPER_ADMIN) {
      return@withContext Result.failure(IllegalStateException("Only the room owner can change seat layout"))
    }

    val existingSeats = roomDao.getSeatsForRoom(roomId)
    val existingIndices = existingSeats.map { it.seatIndex }.toSet()
    val toInsert = (0 until newSeatCount)
      .filter { it !in existingIndices }
      .map { idx -> RoomSeatEntity(roomId = roomId, seatIndex = idx) }
    if (toInsert.isNotEmpty()) {
      roomDao.insertSeats(toInsert)
    }
    advDao.deleteSeatsFromIndex(roomId, newSeatCount)

    val finalSeats = roomDao.getSeatsForRoom(roomId)
    val occupiedCount = finalSeats.count { it.userId != null }
    val updated = room.copy(seatCount = newSeatCount, occupiedSeatsCount = occupiedCount)
    roomDao.updateRoom(updated)
    if (getCurrentRoom()?.id == roomId) setCurrentRoom(updated)
    cloudWriters()?.syncSeatLayout(roomId, newSeatCount, finalSeats)

    writeAudit(
      actor = actor,
      action = "ROOM_LAYOUT_CHANGE",
      targetId = roomId,
      roomId = roomId,
      previousValue = "${room.seatCount}",
      newValue = "$newSeatCount",
      details = "Changed seat layout from ${room.seatCount} to $newSeatCount seats"
    )
    Result.success(newSeatCount)
  }

  suspend fun takeSeat(roomId: String, seatIndex: Int): Result<Boolean> = withContext(Dispatchers.IO) {
    val rawUser = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val user = userDao.getUserById(rawUser.id) ?: rawUser
    val room = roomDao.getRoomById(roomId) ?: return@withContext Result.failure(IllegalArgumentException("Room not found"))

    val restriction = getActiveRestriction(roomId, user.id)
    if (restriction != null && restriction.restrictionType in listOf("KICKED", "BANNED")) {
      return@withContext Result.failure(IllegalStateException("You are restricted from this room"))
    }

    val seats = roomDao.getSeatsForRoom(roomId)
    val targetSeat = seats.find { it.seatIndex == seatIndex }
      ?: return@withContext Result.failure(IllegalArgumentException("Seat #${seatIndex + 1} unavailable"))

    if (targetSeat.isLocked && room.ownerId != user.id) {
      return@withContext Result.failure(IllegalStateException("Seat #${seatIndex + 1} is locked"))
    }
    if (targetSeat.userId != null && targetSeat.userId != user.id) {
      return@withContext Result.failure(IllegalStateException("Seat #${seatIndex + 1} is already occupied"))
    }

    val isOwnerOrAdmin = room.ownerId == user.id || user.role == UserRole.OFFICIAL || user.role == UserRole.SUPER_ADMIN
    // Clear user's previous seat in this room if moving
    seats.find { it.userId == user.id && it.seatIndex != seatIndex }?.let { prev ->
      val clearedPrev = clearSeatData(prev)
      roomDao.insertOrUpdateSeat(clearedPrev)
      cloudWriters()?.upsertRoomSeat(clearedPrev, isOwnerOrAdmin = isOwnerOrAdmin)
    }

    val updatedTarget = targetSeat.copy(
      userId = user.id,
      userLivoId = user.livoId,
      userName = user.nickname,
      userAvatar = user.avatarUrl,
      userRole = user.role,
      equippedFrameId = user.equippedFrameId,
      isMuted = voiceEngine.isMuted.value,
      isHostOrModMuted = false
    )
    roomDao.insertOrUpdateSeat(updatedTarget)
    cloudWriters()?.upsertRoomSeat(updatedTarget, isOwnerOrAdmin = isOwnerOrAdmin)
    lastUserSeatIndex["$roomId:${user.id}"] = seatIndex
    advDao.cancelPendingInvitationsForUser(roomId, user.id)
    advDao.clearPendingSeatRequestsForUser(roomId, user.id)
    syncRoomCounts(roomId)
    Result.success(true)
  }

  suspend fun leaveSeat(roomId: String, seatIndex: Int): Result<Boolean> = withContext(Dispatchers.IO) {
    val user = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val room = roomDao.getRoomById(roomId)
    val seats = roomDao.getSeatsForRoom(roomId)
    val seat = seats.find { it.seatIndex == seatIndex }
      ?: return@withContext Result.failure(IllegalArgumentException("Seat not found"))
    if (seat.userId != user.id && !hasPermission(roomId, user.id, RoomPermission.REMOVE_FROM_SEAT)) {
      return@withContext Result.failure(IllegalStateException("Cannot vacate another user's seat"))
    }
    seat.userId?.let { uid ->
      lastUserSeatIndex["$roomId:$uid"] = seatIndex
    }
    if (seat.userId == user.id) {
      voiceEngine.setMuted(true)
    }
    val cleared = clearSeatData(seat)
    roomDao.insertOrUpdateSeat(cleared)
    val isOwnerOrAdmin = room?.ownerId == user.id || user.role == UserRole.OFFICIAL || user.role == UserRole.SUPER_ADMIN
    cloudWriters()?.upsertRoomSeat(cleared, isOwnerOrAdmin = isOwnerOrAdmin)
    syncRoomCounts(roomId)
    Result.success(true)
  }

  suspend fun requestSeat(roomId: String, seatIndex: Int): Result<RoomSeatRequestEntity> = withContext(Dispatchers.IO) {
    val user = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val seats = roomDao.getSeatsForRoom(roomId)
    val seat = seats.find { it.seatIndex == seatIndex }
      ?: return@withContext Result.failure(IllegalArgumentException("Seat not found"))

    if (seat.isLocked) {
      return@withContext Result.failure(IllegalStateException("This seat is locked by the room owner/moderator"))
    }

    val req = RoomSeatRequestEntity(
      roomId = roomId,
      seatIndex = seatIndex,
      requesterId = user.id,
      requesterLivoId = user.livoId,
      requesterName = user.nickname,
      requesterAvatar = user.avatarUrl
    )
    advDao.insertSeatRequest(req)
    Result.success(req)
  }

  suspend fun processSeatRequest(requestId: String, approve: Boolean): Result<String> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val req = advDao.getSeatRequestById(requestId)
      ?: return@withContext Result.failure(IllegalArgumentException("Seat request not found"))

    if (!hasPermission(req.roomId, actor.id, RoomPermission.INVITE_USERS)) {
      return@withContext Result.failure(IllegalStateException("No permission to approve seat requests"))
    }

    if (!approve) {
      advDao.updateSeatRequestStatus(requestId, "REJECTED")
      return@withContext Result.success("Seat request rejected")
    }

    val requester = userDao.getUserById(req.requesterId)
      ?: return@withContext Result.failure(IllegalArgumentException("Requester not found"))
    val seats = roomDao.getSeatsForRoom(req.roomId)
    val preferred = seats.find { it.seatIndex == req.seatIndex && !it.isLocked && it.userId == null }
      ?: seats.firstOrNull { !it.isLocked && it.userId == null }
      ?: return@withContext Result.failure(IllegalStateException("No unlocked empty seats available"))

    val room = roomDao.getRoomById(req.roomId)
    val isOwnerOrAdmin = room?.ownerId == actor.id || actor.role == UserRole.OFFICIAL || actor.role == UserRole.SUPER_ADMIN
    seats.find { it.userId == requester.id }?.let { prev ->
      val clearedPrev = clearSeatData(prev)
      roomDao.insertOrUpdateSeat(clearedPrev)
      cloudWriters()?.upsertRoomSeat(clearedPrev, isOwnerOrAdmin = isOwnerOrAdmin)
    }
    val updatedPreferred = preferred.copy(
      userId = requester.id,
      userLivoId = requester.livoId,
      userName = requester.nickname,
      userAvatar = requester.avatarUrl,
      userRole = requester.role,
      equippedFrameId = requester.equippedFrameId,
      isMuted = true,
      isHostOrModMuted = false
    )
    roomDao.insertOrUpdateSeat(updatedPreferred)
    cloudWriters()?.upsertRoomSeat(updatedPreferred, isOwnerOrAdmin = isOwnerOrAdmin)
    advDao.updateSeatRequestStatus(requestId, "APPROVED")
    syncRoomCounts(req.roomId)
    Result.success("${requester.nickname} placed on seat #${preferred.seatIndex + 1}")
  }

  suspend fun inviteUserToSeat(
    roomId: String,
    targetUserId: String,
    preferredSeatIndex: Int? = null
  ): Result<RoomSeatInvitationEntity> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (!hasPermission(roomId, actor.id, RoomPermission.INVITE_USERS)) {
      return@withContext Result.failure(IllegalStateException("You do not have permission to invite users to seats"))
    }
    val target = userDao.getUserById(targetUserId) ?: return@withContext Result.failure(IllegalArgumentException("User not found"))
    val room = roomDao.getRoomById(roomId) ?: return@withContext Result.failure(IllegalArgumentException("Room not found"))
    val seats = roomDao.getSeatsForRoom(roomId)
    val chosenSeat = if (preferredSeatIndex != null) {
      seats.find { it.seatIndex == preferredSeatIndex && !it.isLocked && it.userId == null }
    } else {
      seats.firstOrNull { !it.isLocked && it.userId == null }
    } ?: return@withContext Result.failure(IllegalStateException("No unlocked empty seat available"))

    val invitation = RoomSeatInvitationEntity(
      roomId = roomId,
      seatIndex = chosenSeat.seatIndex,
      inviterId = actor.id,
      inviterName = actor.nickname,
      inviteeId = target.id,
      inviteeName = target.nickname
    )
    advDao.insertSeatInvitation(invitation)
    socialDao.insertNotification(
      NotificationEntity(
        userId = target.id,
        title = "Voice Seat Invitation",
        content = "${actor.nickname} invited you to speak on Seat #${chosenSeat.seatIndex + 1} in ${room.title}",
        type = "INVITE"
      )
    )
    writeAudit(
      actor = actor,
      action = "SEAT_INVITE",
      targetId = target.id,
      roomId = roomId,
      newValue = "Seat #${chosenSeat.seatIndex + 1}",
      details = "Invited ${target.nickname} to Seat #${chosenSeat.seatIndex + 1}"
    )
    Result.success(invitation)
  }

  suspend fun respondToSeatInvitation(invitationId: String, accept: Boolean): Result<String> = withContext(Dispatchers.IO) {
    val user = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val inv = advDao.getSeatInvitationById(invitationId)
      ?: return@withContext Result.failure(IllegalArgumentException("Invitation not found"))
    if (inv.inviteeId != user.id) {
      return@withContext Result.failure(IllegalStateException("This invitation belongs to another user"))
    }
    if (inv.status != "PENDING") {
      return@withContext Result.failure(IllegalStateException("Invitation already ${inv.status.lowercase()}"))
    }

    if (!accept) {
      advDao.updateSeatInvitationStatus(invitationId, "REJECTED")
      return@withContext Result.success("Seat invitation declined")
    }

    val seats = roomDao.getSeatsForRoom(inv.roomId)
    val seat = seats.find { it.seatIndex == inv.seatIndex && !it.isLocked && it.userId == null }
      ?: seats.firstOrNull { !it.isLocked && it.userId == null }
      ?: return@withContext Result.failure(IllegalStateException("Seat is no longer available"))

    val room = roomDao.getRoomById(inv.roomId)
    val isOwnerOrAdmin = room?.ownerId == user.id || user.role == UserRole.OFFICIAL || user.role == UserRole.SUPER_ADMIN
    seats.find { it.userId == user.id }?.let { prev ->
      val clearedPrev = clearSeatData(prev)
      roomDao.insertOrUpdateSeat(clearedPrev)
      cloudWriters()?.upsertRoomSeat(clearedPrev, isOwnerOrAdmin = isOwnerOrAdmin)
    }
    val updatedSeat = seat.copy(
      userId = user.id,
      userLivoId = user.livoId,
      userName = user.nickname,
      userAvatar = user.avatarUrl,
      userRole = user.role,
      equippedFrameId = user.equippedFrameId,
      isMuted = voiceEngine.isMuted.value,
      isHostOrModMuted = false
    )
    roomDao.insertOrUpdateSeat(updatedSeat)
    cloudWriters()?.upsertRoomSeat(updatedSeat, isOwnerOrAdmin = isOwnerOrAdmin)
    lastUserSeatIndex["${inv.roomId}:${user.id}"] = seat.seatIndex
    advDao.updateSeatInvitationStatus(invitationId, "ACCEPTED")
    syncRoomCounts(inv.roomId)
    Result.success("Joined Seat #${seat.seatIndex + 1}")
  }

  suspend fun removeUserFromSeat(roomId: String, seatIndex: Int): Result<String> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (!hasPermission(roomId, actor.id, RoomPermission.REMOVE_FROM_SEAT)) {
      return@withContext Result.failure(IllegalStateException("No permission to remove users from seats"))
    }
    val room = roomDao.getRoomById(roomId)
    val seat = roomDao.getSeatsForRoom(roomId).find { it.seatIndex == seatIndex }
      ?: return@withContext Result.failure(IllegalArgumentException("Seat not found"))
    val removedName = seat.userName ?: return@withContext Result.success("Seat is already empty")
    val removedId = seat.userId!!
    lastUserSeatIndex["$roomId:$removedId"] = seatIndex
    val cleared = clearSeatData(seat)
    roomDao.insertOrUpdateSeat(cleared)
    val isOwnerOrAdmin = room?.ownerId == actor.id || actor.role == UserRole.OFFICIAL || actor.role == UserRole.SUPER_ADMIN
    cloudWriters()?.upsertRoomSeat(cleared, isOwnerOrAdmin = isOwnerOrAdmin)
    if (removedId == actor.id) {
      voiceEngine.setMuted(true)
    }
    syncRoomCounts(roomId)
    writeAudit(
      actor = actor,
      action = "SEAT_REMOVE_USER",
      targetId = removedId,
      roomId = roomId,
      previousValue = "Seat #${seatIndex + 1}",
      details = "Removed $removedName from Seat #${seatIndex + 1} back to audience"
    )
    Result.success("Removed $removedName to audience")
  }

  suspend fun setSeatLocked(roomId: String, seatIndex: Int, locked: Boolean): Result<Boolean> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val requiredPerm = if (locked) RoomPermission.LOCK_SEATS else RoomPermission.UNLOCK_SEATS
    if (!hasPermission(roomId, actor.id, requiredPerm)) {
      return@withContext Result.failure(IllegalStateException("Missing permission: ${requiredPerm.displayName}"))
    }
    val room = roomDao.getRoomById(roomId)
    val seat = roomDao.getSeatsForRoom(roomId).find { it.seatIndex == seatIndex }
      ?: return@withContext Result.failure(IllegalArgumentException("Seat not found"))
    val updated = seat.copy(isLocked = locked)
    roomDao.insertOrUpdateSeat(updated)
    val isOwnerOrAdmin = room?.ownerId == actor.id || actor.role == UserRole.OFFICIAL || actor.role == UserRole.SUPER_ADMIN
    if (isOwnerOrAdmin) {
      cloudWriters()?.upsertRoomSeat(updated, isOwnerOrAdmin = true)
    }
    writeAudit(
      actor = actor,
      action = if (locked) "SEAT_LOCK" else "SEAT_UNLOCK",
      targetId = "$roomId:$seatIndex",
      roomId = roomId,
      newValue = if (locked) "LOCKED" else "UNLOCKED",
      details = "${if (locked) "Locked" else "Unlocked"} Seat #${seatIndex + 1}"
    )
    Result.success(locked)
  }

  suspend fun setSeatMuted(roomId: String, seatIndex: Int, muted: Boolean): Result<Boolean> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val seat = roomDao.getSeatsForRoom(roomId).find { it.seatIndex == seatIndex }
      ?: return@withContext Result.failure(IllegalArgumentException("Seat not found"))

    val isSelf = seat.userId == actor.id
    if (!isSelf && !hasPermission(roomId, actor.id, RoomPermission.MUTE_USERS)) {
      return@withContext Result.failure(IllegalStateException("No permission to mute other users"))
    }
    if (isSelf && !muted && seat.isHostOrModMuted && !hasPermission(roomId, actor.id, RoomPermission.MUTE_USERS)) {
      return@withContext Result.failure(IllegalStateException("You were muted by a room moderator"))
    }

    val modFlag = if (!isSelf) muted else false
    val updatedSeat = seat.copy(
      isMuted = muted,
      isHostOrModMuted = modFlag,
      isSpeaking = if (muted) false else seat.isSpeaking
    )
    roomDao.insertOrUpdateSeat(updatedSeat)
    val room = roomDao.getRoomById(roomId)
    val isOwnerOrAdmin = room?.ownerId == actor.id || actor.role == UserRole.OFFICIAL || actor.role == UserRole.SUPER_ADMIN
    cloudWriters()?.upsertRoomSeat(updatedSeat, isOwnerOrAdmin = isOwnerOrAdmin)
    if (isSelf) {
      voiceEngine.setMuted(muted)
    }
    if (!isSelf && seat.userId != null) {
      writeAudit(
        actor = actor,
        action = if (muted) "SEAT_MUTE_USER" else "SEAT_UNMUTE_USER",
        targetId = seat.userId,
        roomId = roomId,
        newValue = if (muted) "MUTED" else "UNMUTED",
        details = "${if (muted) "Muted" else "Unmuted"} ${seat.userName} on Seat #${seatIndex + 1}"
      )
    }
    Result.success(muted)
  }

  suspend fun transferSeat(roomId: String, fromSeatIndex: Int, toSeatIndex: Int): Result<String> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val room = roomDao.getRoomById(roomId)
    val seats = roomDao.getSeatsForRoom(roomId)
    val fromSeat = seats.find { it.seatIndex == fromSeatIndex }
      ?: return@withContext Result.failure(IllegalArgumentException("Source seat not found"))
    val toSeat = seats.find { it.seatIndex == toSeatIndex }
      ?: return@withContext Result.failure(IllegalArgumentException("Destination seat not found"))

    val occupantId = fromSeat.userId ?: return@withContext Result.failure(IllegalStateException("Source seat is empty"))
    val isSelf = occupantId == actor.id
    if (!isSelf && !hasPermission(roomId, actor.id, RoomPermission.REMOVE_FROM_SEAT)) {
      return@withContext Result.failure(IllegalStateException("No permission to transfer another user's seat"))
    }
    if (toSeat.userId != null) {
      return@withContext Result.failure(IllegalStateException("Destination seat #${toSeatIndex + 1} is already occupied"))
    }
    if (toSeat.isLocked && !hasPermission(roomId, actor.id, RoomPermission.UNLOCK_SEATS)) {
      return@withContext Result.failure(IllegalStateException("Destination seat #${toSeatIndex + 1} is locked"))
    }

    val clearedFrom = clearSeatData(fromSeat)
    val updatedTo = toSeat.copy(
      userId = fromSeat.userId,
      userLivoId = fromSeat.userLivoId,
      userName = fromSeat.userName,
      userAvatar = fromSeat.userAvatar,
      userRole = fromSeat.userRole,
      equippedFrameId = fromSeat.equippedFrameId,
      isMuted = fromSeat.isMuted,
      isHostOrModMuted = fromSeat.isHostOrModMuted,
      isSpeaking = fromSeat.isSpeaking
    )
    roomDao.insertOrUpdateSeat(clearedFrom)
    roomDao.insertOrUpdateSeat(updatedTo)
    val isOwnerOrAdmin = room?.ownerId == actor.id || actor.role == UserRole.OFFICIAL || actor.role == UserRole.SUPER_ADMIN
    cloudWriters()?.upsertRoomSeat(clearedFrom, isOwnerOrAdmin = isOwnerOrAdmin)
    cloudWriters()?.upsertRoomSeat(updatedTo, isOwnerOrAdmin = isOwnerOrAdmin)
    lastUserSeatIndex["$roomId:$occupantId"] = toSeatIndex
    syncRoomCounts(roomId)
    writeAudit(
      actor = actor,
      action = "SEAT_TRANSFER",
      targetId = occupantId,
      roomId = roomId,
      previousValue = "Seat #${fromSeatIndex + 1}",
      newValue = "Seat #${toSeatIndex + 1}",
      details = "Transferred ${fromSeat.userName} from Seat #${fromSeatIndex + 1} to Seat #${toSeatIndex + 1}"
    )
    Result.success("Moved ${fromSeat.userName} to Seat #${toSeatIndex + 1}")
  }

  suspend fun returnUserToSeat(roomId: String, targetUserId: String): Result<String> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (targetUserId != actor.id && !hasPermission(roomId, actor.id, RoomPermission.INVITE_USERS)) {
      return@withContext Result.failure(IllegalStateException("No permission to return user to seat"))
    }
    val room = roomDao.getRoomById(roomId)
    val target = userDao.getUserById(targetUserId) ?: return@withContext Result.failure(IllegalArgumentException("User not found"))
    val seats = roomDao.getSeatsForRoom(roomId)
    if (seats.any { it.userId == targetUserId }) {
      return@withContext Result.success("${target.nickname} is already seated")
    }
    val preferredIdx = lastUserSeatIndex["$roomId:$targetUserId"]
    val dest = preferredIdx?.let { idx -> seats.find { it.seatIndex == idx && !it.isLocked && it.userId == null } }
      ?: seats.firstOrNull { !it.isLocked && it.userId == null }
      ?: return@withContext Result.failure(IllegalStateException("No unlocked empty seat available"))

    val updatedDest = dest.copy(
      userId = target.id,
      userLivoId = target.livoId,
      userName = target.nickname,
      userAvatar = target.avatarUrl,
      userRole = target.role,
      equippedFrameId = target.equippedFrameId,
      isMuted = true,
      isHostOrModMuted = false
    )
    roomDao.insertOrUpdateSeat(updatedDest)
    val isOwnerOrAdmin = room?.ownerId == actor.id || actor.role == UserRole.OFFICIAL || actor.role == UserRole.SUPER_ADMIN
    cloudWriters()?.upsertRoomSeat(updatedDest, isOwnerOrAdmin = isOwnerOrAdmin)
    syncRoomCounts(roomId)
    Result.success("${target.nickname} returned to Seat #${dest.seatIndex + 1}")
  }

  suspend fun setAllSpeakersMuted(roomId: String, muteAll: Boolean): Result<Int> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (!hasPermission(roomId, actor.id, RoomPermission.MUTE_USERS)) {
      return@withContext Result.failure(IllegalStateException("Missing permission: Mute Users"))
    }
    val room = roomDao.getRoomById(roomId) ?: return@withContext Result.failure(IllegalArgumentException("Room not found"))
    val isOwnerOrAdmin = room.ownerId == actor.id || actor.role == UserRole.OFFICIAL || actor.role == UserRole.SUPER_ADMIN
    val seats = roomDao.getSeatsForRoom(roomId)
    var count = 0
    seats.forEach { seat ->
      if (seat.userId != null && seat.userId != room.ownerId) {
        val updatedSeat = seat.copy(
          isMuted = muteAll,
          isHostOrModMuted = muteAll,
          isSpeaking = if (muteAll) false else seat.isSpeaking
        )
        roomDao.insertOrUpdateSeat(updatedSeat)
        cloudWriters()?.upsertRoomSeat(updatedSeat, isOwnerOrAdmin = isOwnerOrAdmin)
        if (seat.userId == actor.id) {
          voiceEngine.setMuted(muteAll)
        }
        count++
      }
    }
    writeAudit(
      actor = actor,
      action = if (muteAll) "MUTE_ALL_SPEAKERS" else "UNMUTE_ALL_SPEAKERS",
      targetId = roomId,
      roomId = roomId,
      details = "${if (muteAll) "Muted" else "Unmuted"} $count speaker(s) in ${room.title}"
    )
    Result.success(count)
  }

  suspend fun syncCurrentUserMicState(roomId: String, isMuted: Boolean, speakingLevel: Float) = withContext(Dispatchers.IO) {
    val user = getCurrentUser() ?: return@withContext
    val seats = roomDao.getSeatsForRoom(roomId)
    val mySeat = seats.find { it.userId == user.id } ?: return@withContext
    val isSpeakingNow = !isMuted && speakingLevel > 0.035f
    val now = System.currentTimeMillis()
    if (mySeat.isMuted != isMuted || mySeat.isSpeaking != isSpeakingNow) {
      val updatedSeat = mySeat.copy(
        isMuted = isMuted,
        isSpeaking = isSpeakingNow,
        lastSpokeAt = if (isSpeakingNow) now else mySeat.lastSpokeAt
      )
      roomDao.insertOrUpdateSeat(updatedSeat)
      val room = roomDao.getRoomById(roomId)
      val isOwnerOrAdmin = room?.ownerId == user.id || user.role == UserRole.OFFICIAL || user.role == UserRole.SUPER_ADMIN
      cloudWriters()?.upsertRoomSeat(updatedSeat, isOwnerOrAdmin = isOwnerOrAdmin)
    }
  }

  // ==========================================================================
  // Room Access Security (Public, Password, Private, Invite Only, Approved Only)
  // ==========================================================================
  fun hashPassword(raw: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
  }

  suspend fun checkRoomEntryAccess(roomId: String): RoomEntryCheckResult = withContext(Dispatchers.IO) {
    val user = getCurrentUser() ?: return@withContext RoomEntryCheckResult(false, "Sign in required")
    val room = roomDao.getRoomById(roomId) ?: return@withContext RoomEntryCheckResult(false, "Room not found")
    if (!room.isActive || room.status != "ACTIVE") {
      return@withContext RoomEntryCheckResult(false, "This room is closed")
    }

    val restriction = getActiveRestriction(roomId, user.id)
    if (restriction != null && restriction.restrictionType in listOf("BANNED", "KICKED")) {
      return@withContext RoomEntryCheckResult(
        allowed = false,
        reason = "Restricted from room (${restriction.restrictionType}): ${restriction.reason}",
        isRestricted = true
      )
    }

    val accessType = runCatching { RoomAccessType.valueOf(room.accessType) }.getOrDefault(RoomAccessType.PUBLIC)
    if (room.ownerId == user.id || user.role == UserRole.OFFICIAL || user.role == UserRole.SUPER_ADMIN || advDao.getMemberPermission(roomId, user.id) != null) {
      return@withContext RoomEntryCheckResult(true, "Authorized access", accessType)
    }

    if (room.isLocked) {
      val req = advDao.getJoinRequest(roomId, user.id)
      if (req?.status == "APPROVED") {
        return@withContext RoomEntryCheckResult(true, "Approved access", accessType)
      }
      return@withContext RoomEntryCheckResult(
        allowed = false,
        reason = "Room is currently locked by host",
        accessType = accessType,
        requiresApproval = true,
        hasPendingApproval = req?.status == "PENDING"
      )
    }

    when (accessType) {
      RoomAccessType.PUBLIC -> RoomEntryCheckResult(true, "Open room", accessType)
      RoomAccessType.PASSWORD -> {
        if (unlockedPasswordRooms.contains("$roomId:${user.id}")) {
          RoomEntryCheckResult(true, "Password verified", accessType)
        } else {
          RoomEntryCheckResult(
            allowed = false,
            reason = "Enter room password to join",
            accessType = accessType,
            requiresPassword = true
          )
        }
      }
      RoomAccessType.PRIVATE, RoomAccessType.APPROVED_ONLY -> {
        val req = advDao.getJoinRequest(roomId, user.id)
        if (req?.status == "APPROVED") {
          RoomEntryCheckResult(true, "Approved", accessType)
        } else {
          RoomEntryCheckResult(
            allowed = false,
            reason = if (req?.status == "PENDING") "Join request pending host approval" else "Private room requires host approval",
            accessType = accessType,
            requiresApproval = true,
            hasPendingApproval = req?.status == "PENDING"
          )
        }
      }
      RoomAccessType.INVITE_ONLY -> {
        val req = advDao.getJoinRequest(roomId, user.id)
        val hasInvite = advDao.observePendingInvitationForUser(roomId, user.id).firstOrNull() != null
        if (hasInvite || req?.status == "APPROVED") {
          RoomEntryCheckResult(true, "Invited", accessType)
        } else {
          RoomEntryCheckResult(
            allowed = false,
            reason = "Invite-only room. Request an invite from the host.",
            accessType = accessType,
            requiresApproval = true,
            hasPendingApproval = req?.status == "PENDING"
          )
        }
      }
    }
  }

  suspend fun verifyRoomPassword(roomId: String, rawPassword: String): Result<Boolean> = withContext(Dispatchers.IO) {
    val user = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val room = roomDao.getRoomById(roomId) ?: return@withContext Result.failure(IllegalArgumentException("Room not found"))
    val expected = room.passwordHash
    if (expected.isNullOrBlank()) {
      unlockedPasswordRooms.add("$roomId:${user.id}")
      return@withContext Result.success(true)
    }
    if (hashPassword(rawPassword.trim()) == expected) {
      unlockedPasswordRooms.add("$roomId:${user.id}")
      Result.success(true)
    } else {
      Result.failure(IllegalArgumentException("Incorrect room password"))
    }
  }

  suspend fun submitJoinRequest(roomId: String, message: String): Result<RoomJoinRequestEntity> = withContext(Dispatchers.IO) {
    val user = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val room = roomDao.getRoomById(roomId) ?: return@withContext Result.failure(IllegalArgumentException("Room not found"))
    val req = RoomJoinRequestEntity(
      roomId = roomId,
      userId = user.id,
      userLivoId = user.livoId,
      userName = user.nickname,
      userAvatar = user.avatarUrl,
      message = message.trim().ifBlank { "Requesting to join ${room.title}" },
      status = "PENDING"
    )
    advDao.insertJoinRequest(req)
    socialDao.insertNotification(
      NotificationEntity(
        userId = room.ownerId,
        title = "Room Entry Request",
        content = "${user.nickname} requested to join ${room.title}",
        type = "INVITE"
      )
    )
    Result.success(req)
  }

  suspend fun processJoinRequest(roomId: String, requesterId: String, approve: Boolean): Result<String> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (!hasPermission(roomId, actor.id, RoomPermission.MANAGE_AUDIENCE)) {
      return@withContext Result.failure(IllegalStateException("Missing permission to approve entry requests"))
    }
    val existing = advDao.getJoinRequest(roomId, requesterId)
      ?: return@withContext Result.failure(IllegalArgumentException("Join request not found"))
    val newStatus = if (approve) "APPROVED" else "REJECTED"
    advDao.insertJoinRequest(existing.copy(status = newStatus, reviewedById = actor.id))
    socialDao.insertNotification(
      NotificationEntity(
        userId = requesterId,
        title = if (approve) "Room Request Approved" else "Room Request Declined",
        content = if (approve) "You have been approved to enter the voice room." else "Your request to enter the room was declined.",
        type = "SYSTEM"
      )
    )
    Result.success("Entry request $newStatus")
  }

  // ==========================================================================
  // Room Chat (Text, Emoji, Sticker, Mention, Reply, Slow Mode, Restrict, Pin, Delete)
  // ==========================================================================
  suspend fun sendRoomChatMessage(
    roomId: String,
    content: String,
    messageType: String = "TEXT",
    replyToMessageId: String? = null,
    mentionedUserId: String? = null,
    stickerCode: String? = null
  ): Result<RoomMessageEntity> = withContext(Dispatchers.IO) {
    val user = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val room = roomDao.getRoomById(roomId) ?: return@withContext Result.failure(IllegalArgumentException("Room not found"))
    val sysSettings = database.panelDao().getSystemSettings()
    if (sysSettings != null && !sysSettings.globalChatEnabled && !user.isSuperOfficialAdmin()) {
      return@withContext Result.failure(IllegalStateException("Global chat is currently disabled by Super Official Admin."))
    }

    val isStaff = hasPermission(roomId, user.id, RoomPermission.RESTRICT_CHAT)
    val restriction = getActiveRestriction(roomId, user.id)
    if (!isStaff && restriction != null && restriction.restrictionType in listOf("CHAT_MUTED", "BANNED", "KICKED")) {
      return@withContext Result.failure(IllegalStateException("You are muted from chatting in this room"))
    }
    if (!isStaff && !room.isChatEnabled) {
      return@withContext Result.failure(IllegalStateException("Room chat is currently disabled by management"))
    }
    if (!isStaff && room.chatRestriction == "SEATED_ONLY") {
      val seats = roomDao.getSeatsForRoom(roomId)
      if (seats.none { it.userId == user.id }) {
        return@withContext Result.failure(IllegalStateException("Only seated speakers can chat right now"))
      }
    }

    val now = System.currentTimeMillis()
    if (!isStaff && room.slowModeSeconds > 0) {
      val lastAt = lastUserChatAt["$roomId:${user.id}"] ?: 0L
      val waitSec = ((room.slowModeSeconds * 1000L) - (now - lastAt)) / 1000L
      if (now - lastAt < room.slowModeSeconds * 1000L) {
        return@withContext Result.failure(IllegalStateException("Slow mode active. Wait ${waitSec.coerceAtLeast(1L)}s before sending another message."))
      }
    }

    val trimmed = content.trim()
    if (trimmed.isBlank() && stickerCode.isNullOrBlank()) {
      return@withContext Result.failure(IllegalArgumentException("Message cannot be empty"))
    }

    val replyTarget = if (!replyToMessageId.isNullOrBlank()) advDao.getMessageById(replyToMessageId) else null

    val msg = RoomMessageEntity(
      roomId = roomId,
      senderId = user.id,
      senderName = user.nickname,
      senderAvatar = user.avatarUrl,
      senderLivoId = user.livoId,
      messageType = messageType,
      content = trimmed,
      timestamp = now,
      replyToMessageId = replyTarget?.id,
      replyToSenderName = replyTarget?.senderName,
      replyToPreview = replyTarget?.content?.take(60),
      mentionedUserId = mentionedUserId,
      stickerCode = stickerCode
    )
    roomDao.insertRoomMessage(msg)
    lastUserChatAt["$roomId:${user.id}"] = now
    cloudWriters()?.sendRoomMessage(msg)
    Result.success(msg)
  }

  suspend fun deleteRoomMessage(roomId: String, messageId: String): Result<String> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val msg = advDao.getMessageById(messageId) ?: return@withContext Result.failure(IllegalArgumentException("Message not found"))
    val isAuthor = msg.senderId == actor.id
    if (!isAuthor && !hasPermission(roomId, actor.id, RoomPermission.DELETE_MESSAGES)) {
      return@withContext Result.failure(IllegalStateException("No permission to delete messages"))
    }
    advDao.softDeleteMessage(messageId)
    cloudWriters()?.updateRoomMessageFlags(roomId, messageId, isDeleted = true)
    if (!isAuthor) {
      writeAudit(
        actor = actor,
        action = "DELETE_MESSAGE",
        targetId = messageId,
        roomId = roomId,
        previousValue = msg.content.take(80),
        details = "Deleted message from ${msg.senderName}"
      )
    }
    Result.success("Message removed")
  }

  suspend fun clearAllRoomChat(roomId: String): Result<Unit> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val room = roomDao.getRoomById(roomId) ?: return@withContext Result.failure(IllegalArgumentException("Room not found"))
    val isAuthorized = room.ownerId == actor.id ||
      actor.role == UserRole.OFFICIAL ||
      actor.role == UserRole.SUPER_ADMIN ||
      hasPermission(roomId, actor.id, RoomPermission.DELETE_MESSAGES)
    if (!isAuthorized) {
      return@withContext Result.failure(IllegalStateException("No permission to delete all room chat messages"))
    }
    val clearedAt = System.currentTimeMillis()
    roomDao.clearAllRoomMessages(roomId)
    val cloudRes = cloudWriters()?.clearAllRoomMessages(roomId, actor.id, clearedAt) ?: Result.success(Unit)
    writeAudit(
      actor = actor,
      action = "DELETE_ALL_ROOM_CHAT",
      targetId = roomId,
      roomId = roomId,
      details = "Cleared all chat messages in ${room.title} (#${room.roomNumber})"
    )
    cloudRes.map { Unit }
  }

  suspend fun togglePinRoomMessage(roomId: String, messageId: String): Result<Boolean> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (!hasPermission(roomId, actor.id, RoomPermission.RESTRICT_CHAT) && !hasPermission(roomId, actor.id, RoomPermission.MANAGE_ANNOUNCEMENTS)) {
      return@withContext Result.failure(IllegalStateException("No permission to pin messages"))
    }
    val msg = advDao.getMessageById(messageId) ?: return@withContext Result.failure(IllegalArgumentException("Message not found"))
    val nextPinned = !msg.isPinned
    advDao.setMessagePinned(messageId, nextPinned)
    cloudWriters()?.updateRoomMessageFlags(roomId, messageId, isPinned = nextPinned)
    Result.success(nextPinned)
  }

  suspend fun updateChatControls(
    roomId: String,
    isChatEnabled: Boolean,
    slowModeSeconds: Int,
    chatRestriction: String
  ): Result<RoomEntity> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (!hasPermission(roomId, actor.id, RoomPermission.RESTRICT_CHAT)) {
      return@withContext Result.failure(IllegalStateException("No permission to manage chat settings"))
    }
    val room = roomDao.getRoomById(roomId) ?: return@withContext Result.failure(IllegalArgumentException("Room not found"))
    val updated = room.copy(
      isChatEnabled = isChatEnabled,
      slowModeSeconds = slowModeSeconds.coerceIn(0, 60),
      chatRestriction = chatRestriction
    )
    roomDao.updateRoom(updated)
    if (getCurrentRoom()?.id == roomId) setCurrentRoom(updated)
    if (room.ownerId == actor.id || actor.role == UserRole.OFFICIAL || actor.role == UserRole.SUPER_ADMIN) {
      cloudWriters()?.updateRoomFields(
        roomId,
        mapOf(
          "isChatEnabled" to updated.isChatEnabled,
          "slowModeSeconds" to updated.slowModeSeconds,
          "chatRestriction" to updated.chatRestriction
        )
      )
    }
    writeAudit(
      actor = actor,
      action = "UPDATE_CHAT_CONTROLS",
      targetId = roomId,
      roomId = roomId,
      newValue = "enabled=$isChatEnabled, slow=${slowModeSeconds}s, mode=$chatRestriction",
      details = "Updated room chat rules"
    )
    Result.success(updated)
  }

  // ==========================================================================
  // Owner Customization, Themes, Announcements, Events, Reopen
  // ==========================================================================
  suspend fun updateRoomCustomization(
    roomId: String,
    title: String? = null,
    announcement: String? = null,
    category: RoomCategory? = null,
    coverUrl: String? = null,
    backgroundUrl: String? = null,
    dpBase64: String? = null,
    coverBase64: String? = null,
    themeId: String? = null,
    wallpaperEffect: String? = null,
    seatStyle: String? = null,
    accessType: RoomAccessType? = null,
    rawPassword: String? = null,
    clearPassword: Boolean = false,
    isLocked: Boolean? = null
  ): Result<RoomEntity> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val room = roomDao.getRoomById(roomId) ?: return@withContext Result.failure(IllegalArgumentException("Room not found"))
    val isOwnerOrPlatformAdmin = room.ownerId == actor.id || actor.role == UserRole.OFFICIAL || actor.role == UserRole.SUPER_ADMIN
    if (!isOwnerOrPlatformAdmin) {
      return@withContext Result.failure(IllegalStateException("Only the room owner can edit room identity, wallpaper, or settings"))
    }

    val nextPasswordHash = when {
      clearPassword -> null
      !rawPassword.isNullOrBlank() -> hashPassword(rawPassword.trim())
      else -> room.passwordHash
    }
    val nextCoverUrl = coverUrl ?: room.coverUrl
    val nextBgUrl = backgroundUrl ?: room.backgroundUrl
    val nextDpB64 = dpBase64 ?: if (coverUrl != null && coverUrl.startsWith("data:image/", ignoreCase = true)) coverUrl else room.dpBase64
    val nextCoverB64 = coverBase64 ?: if (backgroundUrl != null && backgroundUrl.startsWith("data:image/", ignoreCase = true)) backgroundUrl else room.coverBase64
    val updated = room.copy(
      title = title?.trim()?.ifBlank { room.title } ?: room.title,
      announcement = announcement?.trim() ?: room.announcement,
      category = category ?: room.category,
      coverUrl = nextCoverUrl,
      backgroundUrl = nextBgUrl,
      dpBase64 = nextDpB64,
      coverBase64 = nextCoverB64,
      themeId = themeId ?: room.themeId,
      wallpaperEffect = wallpaperEffect ?: room.wallpaperEffect,
      seatStyle = seatStyle ?: room.seatStyle,
      accessType = accessType?.name ?: room.accessType,
      passwordHash = nextPasswordHash,
      isLocked = isLocked ?: room.isLocked
    )
    roomDao.updateRoom(updated)
    if (getCurrentRoom()?.id == roomId) setCurrentRoom(updated)
    if (room.ownerId == actor.id || actor.role == UserRole.OFFICIAL || actor.role == UserRole.SUPER_ADMIN) {
      cloudWriters()?.updateRoomFields(
        roomId,
        mapOf(
          "title" to updated.title,
          "announcement" to updated.announcement,
          "category" to updated.category.name,
          "coverUrl" to updated.coverUrl.take(580_000),
          "backgroundUrl" to updated.backgroundUrl.take(580_000),
          "dpBase64" to updated.dpBase64.take(580_000),
          "coverBase64" to updated.coverBase64.take(580_000),
          "themeId" to updated.themeId,
          "wallpaperEffect" to updated.wallpaperEffect,
          "seatStyle" to updated.seatStyle,
          "accessType" to updated.accessType,
          "isLocked" to updated.isLocked
        )
      )
    }
    writeAudit(
      actor = actor,
      action = "ROOM_CUSTOMIZE",
      targetId = roomId,
      roomId = roomId,
      details = "Updated customization/privacy for ${updated.title}"
    )
    Result.success(updated)
  }

  suspend fun reopenRoom(roomId: String): Result<RoomEntity> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val room = roomDao.getRoomById(roomId) ?: return@withContext Result.failure(IllegalArgumentException("Room not found"))
    if (room.ownerId != actor.id && actor.role != UserRole.OFFICIAL) {
      return@withContext Result.failure(IllegalStateException("Only room owner can reopen the room"))
    }
    val now = System.currentTimeMillis()
    val updated = room.copy(isActive = true, status = "ACTIVE", reopenedAt = now, lastHeartbeatAt = now)
    roomDao.updateRoom(updated)
    cloudWriters()?.updateRoomFields(
      roomId,
      mapOf(
        "isActive" to true,
        "status" to "ACTIVE",
        "lastHeartbeatAt" to now
      )
    )
    Result.success(updated)
  }

  // Announcements
  suspend fun saveAnnouncement(
    roomId: String,
    title: String,
    content: String,
    isPinned: Boolean,
    isVisibleToAll: Boolean,
    existingId: String? = null
  ): Result<RoomAnnouncementEntity> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (!hasPermission(roomId, actor.id, RoomPermission.MANAGE_ANNOUNCEMENTS)) {
      return@withContext Result.failure(IllegalStateException("Missing permission: Manage Announcements"))
    }
    val cleanContent = content.trim()
    if (cleanContent.isBlank()) return@withContext Result.failure(IllegalArgumentException("Announcement cannot be empty"))
    val now = System.currentTimeMillis()
    val item = RoomAnnouncementEntity(
      id = existingId ?: UUID.randomUUID().toString(),
      roomId = roomId,
      title = title.trim().ifBlank { "Room Notice" },
      content = cleanContent,
      authorId = actor.id,
      authorName = actor.nickname,
      isPinned = isPinned,
      isVisibleToAll = isVisibleToAll,
      createdAt = now,
      updatedAt = now
    )
    advDao.insertAnnouncement(item)
    if (isPinned) {
      val room = roomDao.getRoomById(roomId)
      if (room != null) {
        val updatedRoom = room.copy(announcement = cleanContent)
        roomDao.updateRoom(updatedRoom)
        if (getCurrentRoom()?.id == roomId) setCurrentRoom(updatedRoom)
        if (room.ownerId == actor.id || actor.role == UserRole.OFFICIAL || actor.role == UserRole.SUPER_ADMIN) {
          cloudWriters()?.updateRoomFields(roomId, mapOf("announcement" to cleanContent))
        }
      }
      val annMsg = RoomMessageEntity(
        roomId = roomId,
        senderId = actor.id,
        senderName = actor.nickname,
        senderLivoId = actor.livoId,
        messageType = "ANNOUNCEMENT",
        content = "${item.title}: $cleanContent"
      )
      roomDao.insertRoomMessage(annMsg)
      cloudWriters()?.sendRoomMessage(annMsg)
    }
    Result.success(item)
  }

  suspend fun deleteAnnouncement(roomId: String, announcementId: String): Result<Unit> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (!hasPermission(roomId, actor.id, RoomPermission.MANAGE_ANNOUNCEMENTS)) {
      return@withContext Result.failure(IllegalStateException("Missing permission"))
    }
    advDao.deleteAnnouncement(announcementId)
    Result.success(Unit)
  }

  suspend fun toggleAnnouncementPin(roomId: String, announcement: RoomAnnouncementEntity): Result<Unit> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (!hasPermission(roomId, actor.id, RoomPermission.MANAGE_ANNOUNCEMENTS)) {
      return@withContext Result.failure(IllegalStateException("Missing permission"))
    }
    advDao.setAnnouncementPinned(announcement.id, !announcement.isPinned, System.currentTimeMillis())
    Result.success(Unit)
  }

  // Room Events
  suspend fun createRoomEvent(
    roomId: String,
    title: String,
    description: String,
    scheduledAtMillis: Long
  ): Result<RoomEventEntity> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (!hasPermission(roomId, actor.id, RoomPermission.MANAGE_ANNOUNCEMENTS)) {
      return@withContext Result.failure(IllegalStateException("Only owner/authorized staff can schedule room events"))
    }
    val room = roomDao.getRoomById(roomId) ?: return@withContext Result.failure(IllegalArgumentException("Room not found"))
    if (title.isBlank()) return@withContext Result.failure(IllegalArgumentException("Event title required"))

    val event = RoomEventEntity(
      roomId = roomId,
      roomTitle = room.title,
      title = title.trim(),
      description = description.trim(),
      scheduledAt = scheduledAtMillis,
      creatorId = actor.id,
      creatorName = actor.nickname,
      status = if (scheduledAtMillis <= System.currentTimeMillis()) "LIVE" else "SCHEDULED",
      regionCode = room.regionCode.ifBlank { actor.regionCode },
      countryCode = room.countryCode.ifBlank { actor.countryCode },
      countryFlag = room.ownerCountryFlag.ifBlank { actor.countryFlag }
    )
    advDao.insertRoomEvent(event)
    roomDao.insertRoomMessage(
      RoomMessageEntity(
        roomId = roomId,
        senderId = actor.id,
        senderName = actor.nickname,
        senderLivoId = actor.livoId,
        messageType = "ANNOUNCEMENT",
        content = "Scheduled Event: ${event.title}"
      )
    )
    Result.success(event)
  }

  suspend fun cancelRoomEvent(roomId: String, eventId: String): Result<Unit> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (!hasPermission(roomId, actor.id, RoomPermission.MANAGE_ANNOUNCEMENTS)) {
      return@withContext Result.failure(IllegalStateException("Missing permission"))
    }
    val event = advDao.getRoomEventById(eventId) ?: return@withContext Result.failure(IllegalArgumentException("Event not found"))
    advDao.insertRoomEvent(event.copy(status = "CANCELLED"))
    Result.success(Unit)
  }

  suspend fun toggleEventRsvp(eventId: String): Result<Boolean> = withContext(Dispatchers.IO) {
    val user = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val event = advDao.getRoomEventById(eventId) ?: return@withContext Result.failure(IllegalArgumentException("Event not found"))
    val existing = advDao.getEventParticipant(eventId, user.id)
    val joined: Boolean
    if (existing != null) {
      advDao.deleteEventParticipant(eventId, user.id)
      joined = false
    } else {
      advDao.insertEventParticipant(
        RoomEventParticipantEntity(
          eventId = eventId,
          roomId = event.roomId,
          userId = user.id,
          userName = user.nickname
        )
      )
      joined = true
      socialDao.insertNotification(
        NotificationEntity(
          userId = user.id,
          title = "Event Reminder Set",
          content = "You joined ${event.title} in ${event.roomTitle}",
          type = "SYSTEM"
        )
      )
    }
    val newCount = advDao.getEventParticipantCount(eventId)
    advDao.insertRoomEvent(event.copy(rsvpCount = newCount))
    Result.success(joined)
  }

  // ==========================================================================
  // Room Moderation: Kick, Ban, Chat Mute, Report & Appeals
  // ==========================================================================
  suspend fun restrictUserInRoom(
    roomId: String,
    targetUserId: String,
    restrictionType: String, // KICKED, BANNED, CHAT_MUTED
    reason: String,
    durationMinutes: Long = -1L
  ): Result<String> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val room = roomDao.getRoomById(roomId) ?: return@withContext Result.failure(IllegalArgumentException("Room not found"))
    if (targetUserId == room.ownerId) {
      return@withContext Result.failure(IllegalArgumentException("Cannot restrict the room owner"))
    }
    val requiredPerm = if (restrictionType == "CHAT_MUTED") RoomPermission.RESTRICT_CHAT else RoomPermission.KICK_USER
    if (!hasPermission(roomId, actor.id, requiredPerm)) {
      return@withContext Result.failure(IllegalStateException("Missing permission: ${requiredPerm.displayName}"))
    }
    val target = userDao.getUserById(targetUserId) ?: return@withContext Result.failure(IllegalArgumentException("User not found"))
    val now = System.currentTimeMillis()
    val expiresAt = if (durationMinutes > 0) now + (durationMinutes * 60_000L) else -1L

    advDao.insertRoomBan(
      RoomBanRestrictionEntity(
        roomId = roomId,
        userId = target.id,
        userLivoId = target.livoId,
        userName = target.nickname,
        restrictionType = restrictionType,
        reason = reason.ifBlank { "Violation of room rules" },
        restrictedById = actor.id,
        restrictedByName = actor.nickname,
        expiresAt = expiresAt,
        createdAt = now
      )
    )

    if (restrictionType in listOf("KICKED", "BANNED")) {
      val isOwnerOrAdmin = room.ownerId == actor.id || actor.role == UserRole.OFFICIAL || actor.role == UserRole.SUPER_ADMIN
      roomDao.getSeatsForRoom(roomId).find { it.userId == targetUserId }?.let { seat ->
        val cleared = clearSeatData(seat)
        roomDao.insertOrUpdateSeat(cleared)
        cloudWriters()?.upsertRoomSeat(cleared, isOwnerOrAdmin = isOwnerOrAdmin)
      }
      roomDao.removeParticipant(roomId, targetUserId)
      cloudWriters()?.removeRoomParticipant(roomId, targetUserId)
      syncRoomCounts(roomId)
    }

    writeAudit(
      actor = actor,
      action = "ROOM_$restrictionType",
      targetId = target.id,
      roomId = roomId,
      newValue = restrictionType,
      reason = reason,
      details = "$restrictionType ${target.nickname} (ID ${target.livoId}) from ${room.title}: $reason"
    )
    Result.success("${target.nickname} ($restrictionType)")
  }

  suspend fun removeUserRestriction(roomId: String, targetUserId: String): Result<Unit> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (!hasPermission(roomId, actor.id, RoomPermission.KICK_USER) && !hasPermission(roomId, actor.id, RoomPermission.MANAGE_AUDIENCE)) {
      return@withContext Result.failure(IllegalStateException("Missing permission"))
    }
    advDao.removeRoomBan(roomId, targetUserId)
    writeAudit(
      actor = actor,
      action = "ROOM_UNBAN",
      targetId = targetUserId,
      roomId = roomId,
      details = "Removed restriction for user $targetUserId"
    )
    Result.success(Unit)
  }

  suspend fun submitRoomAppeal(roomId: String, restrictionType: String, reason: String): Result<RoomAppealEntity> =
    withContext(Dispatchers.IO) {
      val user = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      if (reason.isBlank()) return@withContext Result.failure(IllegalArgumentException("Appeal reason required"))
      val appeal = RoomAppealEntity(
        roomId = roomId,
        userId = user.id,
        userName = user.nickname,
        restrictionType = restrictionType,
        appealReason = reason.trim()
      )
      advDao.insertAppeal(appeal)
      Result.success(appeal)
    }

  suspend fun resolveRoomAppeal(appealId: String, approve: Boolean, note: String): Result<String> =
    withContext(Dispatchers.IO) {
      val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      val appeal = advDao.getAppealById(appealId) ?: return@withContext Result.failure(IllegalArgumentException("Appeal not found"))
      if (!hasPermission(appeal.roomId, actor.id, RoomPermission.KICK_USER)) {
        return@withContext Result.failure(IllegalStateException("Missing permission to review appeals"))
      }
      val status = if (approve) "APPROVED" else "REJECTED"
      advDao.insertAppeal(
        appeal.copy(
          status = status,
          reviewedById = actor.id,
          resolutionNote = note.trim(),
          resolvedAt = System.currentTimeMillis()
        )
      )
      if (approve) {
        advDao.removeRoomBan(appeal.roomId, appeal.userId)
      }
      writeAudit(
        actor = actor,
        action = "APPEAL_$status",
        targetId = appeal.userId,
        roomId = appeal.roomId,
        reason = note,
        details = "Appeal by ${appeal.userName} $status"
      )
      Result.success("Appeal $status")
    }

  // ==========================================================================
  // Real Statistics, Popularity/Level, Rankings & Entry/Exit Broadcasts
  // ==========================================================================
  suspend fun calculateRoomStatistics(roomId: String): RoomStatisticsSnapshot = withContext(Dispatchers.IO) {
    val now = System.currentTimeMillis()
    val dayAgo = now - 86_400_000L
    val weekAgo = now - 7L * 86_400_000L
    val monthAgo = now - 30L * 86_400_000L

    val logs = advDao.getRoomActivityLogs(roomId)
    val joinLogs = logs.filter { it.activityType == "PARTICIPANT_JOIN" }
    val totalVisitors = joinLogs.map { it.participantUserId }.distinct().size
    val dailyVisitors = joinLogs.filter { it.startedAt >= dayAgo }.map { it.participantUserId }.distinct().size
    val weeklyVisitors = joinLogs.filter { it.startedAt >= weekAgo }.map { it.participantUserId }.distinct().size
    val monthlyVisitors = joinLogs.filter { it.startedAt >= monthAgo }.map { it.participantUserId }.distinct().size

    val currentOnline = roomDao.getConnectedParticipantCount(roomId)
    val gifts = advDao.getRoomGifts(roomId)
    val totalGiftsCoins = gifts.sumOf { it.totalCoins }
    val hostSeconds = logs.filter { it.activityType == "HOST_SESSION" }.sumOf { it.durationSeconds }
    val totalMinutes = (hostSeconds / 60L).coerceAtLeast(if (logs.isNotEmpty()) 1L else 0L)
    val sessionsCount = logs.count { it.activityType == "HOST_SESSION" }.coerceAtLeast(1)
    val avgMinutes = totalMinutes / sessionsCount
    val activeSpeakers = roomDao.getSeatsForRoom(roomId).count { it.userId != null }
    val messageCount = advDao.getRoomMessageCount(roomId)

    RoomStatisticsSnapshot(
      totalVisitors = totalVisitors.coerceAtLeast(currentOnline),
      currentOnlineUsers = currentOnline,
      dailyVisitors = dailyVisitors.coerceAtLeast(currentOnline),
      weeklyVisitors = weeklyVisitors.coerceAtLeast(currentOnline),
      monthlyVisitors = monthlyVisitors.coerceAtLeast(currentOnline),
      totalGiftsReceivedCoins = totalGiftsCoins,
      totalGiftCount = gifts.sumOf { it.count },
      totalActivityMinutes = totalMinutes,
      averageActivityMinutes = avgMinutes,
      activeSpeakersCount = activeSpeakers,
      totalMessagesCount = messageCount
    )
  }

  suspend fun getFilteredRoomRankings(
    filter: RoomRankingFilter,
    period: RankingPeriod
  ): List<RankingItem> = withContext(Dispatchers.IO) {
    val since = getPeriodStartMillis(period, System.currentTimeMillis())
    val activeRooms = roomDao.getActiveRoomsSnapshot()
    val allRooms = roomDao.getAllRooms()
    val users = userDao.observeAllUsers().firstOrNull().orEmpty().filter { !it.isBanned }.associateBy { it.id }
    val gifts = walletDao.getCompletedGiftTransactionsSince(since)
    val logs = roomDao.getActivityLogsSince(since)

    when (filter) {
      RoomRankingFilter.POPULAR_ROOMS -> {
        val giftsByRoom = gifts.filter { !it.roomId.isNullOrBlank() }.groupBy { it.roomId!! }
          .mapValues { (_, list) -> list.sumOf { it.totalCoins } }
        activeRooms.mapNotNull { r ->
          val g = giftsByRoom[r.id] ?: 0L
          val score = g + (r.listenersCount * 15L) + r.popularityScore
          if (score <= 0L) null else Triple(r, score, g)
        }.sortedByDescending { it.second }.take(25).mapIndexed { i, (r, s, g) ->
          RankingItem(
            rank = i + 1,
            entityId = r.id,
            numericId = r.roomNumber,
            name = r.title,
            avatarUrl = r.coverUrl.ifBlank { r.ownerAvatar },
            score = s,
            level = r.roomLevel,
            subtitle = "${r.listenersCount} online • ${String.format("%,d", g)} gift pts",
            secondaryMetric = g
          )
        }
      }
      RoomRankingFilter.MOST_ACTIVE -> {
        val logsByRoom = logs.groupBy { it.roomId }
        activeRooms.mapNotNull { r ->
          val rLogs = logsByRoom[r.id].orEmpty()
          val durPts = rLogs.sumOf { it.durationSeconds / 10L } + (r.listenersCount * 10L)
          if (durPts <= 0L) null else r to durPts
        }.sortedByDescending { it.second }.take(25).mapIndexed { i, (r, s) ->
          RankingItem(
            rank = i + 1,
            entityId = r.id,
            numericId = r.roomNumber,
            name = r.title,
            avatarUrl = r.coverUrl.ifBlank { r.ownerAvatar },
            score = s,
            level = r.roomLevel,
            subtitle = "${r.occupiedSeatsCount}/${r.seatCount} speakers • ${r.listenersCount} online"
          )
        }
      }
      RoomRankingFilter.MOST_GIFTED -> {
        val giftsByRoom = gifts.filter { !it.roomId.isNullOrBlank() }.groupBy { it.roomId!! }
          .mapValues { (_, list) -> list.sumOf { it.totalCoins } }
        val roomMap = allRooms.associateBy { it.id }
        giftsByRoom.entries.mapNotNull { (rId, coins) ->
          val r = roomMap[rId] ?: return@mapNotNull null
          if (coins <= 0L) null else r to coins
        }.sortedByDescending { it.second }.take(25).mapIndexed { i, (r, coins) ->
          RankingItem(
            rank = i + 1,
            entityId = r.id,
            numericId = r.roomNumber,
            name = r.title,
            avatarUrl = r.coverUrl.ifBlank { r.ownerAvatar },
            score = coins,
            level = r.roomLevel,
            subtitle = "Host: ${r.ownerName}"
          )
        }
      }
      RoomRankingFilter.MOST_ACTIVE_HOSTS -> {
        val durByHost = logs.filter { it.activityType == "HOST_SESSION" }
          .groupBy { it.hostUserId }
          .mapValues { (_, list) -> list.sumOf { it.durationSeconds.coerceAtLeast(1L) } }
        durByHost.entries.mapNotNull { (hostId, sec) ->
          val u = users[hostId] ?: return@mapNotNull null
          if (sec <= 0L) null else u to sec
        }.sortedByDescending { it.second }.take(25).mapIndexed { i, (u, sec) ->
          RankingItem(
            rank = i + 1,
            entityId = u.id,
            numericId = u.livoId,
            name = u.nickname,
            avatarUrl = u.avatarUrl,
            score = sec,
            level = u.level,
            role = u.role,
            frameId = u.equippedFrameId,
            subtitle = "${sec / 60}m ${sec % 60}s hosted"
          )
        }
      }
    }
  }

  suspend fun recordNonSpamJoinMessage(roomId: String, user: UserEntity) {
    val now = System.currentTimeMillis()
    val key = "$roomId:${user.id}"
    val last = recentJoinBroadcastAt[key] ?: 0L
    if (now - last < 45_000L) return // Prevent duplicate spam on quick reconnect
    recentJoinBroadcastAt[key] = now

    val roomRole = resolveUserRoomRole(roomId, user.id)
    val badgePrefix = when (roomRole) {
      RoomRoleType.ROOM_OWNER -> "[Owner] "
      RoomRoleType.SUPER_ADMIN -> "[Super Admin] "
      RoomRoleType.ADMIN -> "[Admin] "
      RoomRoleType.MODERATOR -> "[Mod] "
      RoomRoleType.USER -> ""
    }
    val joinMsg = RoomMessageEntity(
      roomId = roomId,
      senderId = user.id,
      senderName = "$badgePrefix${user.nickname}",
      senderAvatar = user.avatarUrl,
      senderLivoId = user.livoId,
      messageType = "JOIN",
      content = "joined the room (ID: ${user.livoId})"
    )
    roomDao.insertRoomMessage(joinMsg)
    cloudWriters()?.sendRoomMessage(joinMsg)
    voiceEngine.playJoinSound()
  }

  suspend fun recordLeaveMessage(roomId: String, user: UserEntity) {
    val now = System.currentTimeMillis()
    val key = "leave:$roomId:${user.id}"
    val last = recentJoinBroadcastAt[key] ?: 0L
    if (now - last < 45_000L) return
    recentJoinBroadcastAt[key] = now

    val leaveMsg = RoomMessageEntity(
      roomId = roomId,
      senderId = user.id,
      senderName = user.nickname,
      senderAvatar = user.avatarUrl,
      senderLivoId = user.livoId,
      messageType = "LEAVE",
      content = "left the room"
    )
    roomDao.insertRoomMessage(leaveMsg)
    cloudWriters()?.sendRoomMessage(leaveMsg)
  }

  suspend fun syncRoomCounts(roomId: String) {
    val room = roomDao.getRoomById(roomId) ?: return
    val online = roomDao.getConnectedParticipantCount(roomId)
    val occupied = roomDao.getSeatsForRoom(roomId).count { it.userId != null }
    val giftCoins = advDao.getRoomGifts(roomId).sumOf { it.totalCoins }
    val activityPts = advDao.getRoomActivityLogs(roomId).sumOf { it.points + (it.durationSeconds / 15L) }
    val popularity = (giftCoins / 10L) + (online * 25L) + activityPts
    val level = (1 + sqrt((popularity.coerceAtLeast(0L) / 500.0)).toInt()).coerceIn(1, 99)

    val updated = room.copy(
      listenersCount = online,
      occupiedSeatsCount = occupied,
      popularityScore = popularity,
      roomLevel = level
    )
    roomDao.updateRoom(updated)
    if (getCurrentRoom()?.id == roomId) setCurrentRoom(updated)
    if (room.isActive && room.status == "ACTIVE") {
      val actor = getCurrentUser()
      val isOwnerOrAdmin = actor != null && (actor.id == room.ownerId || actor.role == UserRole.OFFICIAL || actor.role == UserRole.SUPER_ADMIN)
      val payload = mutableMapOf<String, Any?>(
        "listenersCount" to online,
        "occupiedSeatsCount" to occupied,
        "popularityScore" to popularity
      )
      if (isOwnerOrAdmin) {
        payload["roomLevel"] = level
      }
      cloudWriters()?.updateRoomFields(roomId, payload)
    }
  }

  // ==========================================================================
  // Audio Settings Persistence
  // ==========================================================================
  suspend fun syncAudioSettingsOnLogin(userId: String) = withContext(Dispatchers.IO) {
    val stored = advDao.getAudioSettings(userId)
    if (stored != null) {
      voiceEngine.applyStoredEntityConfig(stored)
    }
  }

  suspend fun saveAudioSettings(config: VoiceAudioConfig) = withContext(Dispatchers.IO) {
    voiceEngine.updateAudioConfig(config)
    val user = getCurrentUser() ?: return@withContext
    advDao.upsertAudioSettings(
      RoomAudioSettingsEntity(
        userId = user.id,
        isSpeakerOn = config.isSpeakerOn,
        masterVolume = config.masterVolume,
        voiceVolume = config.voiceVolume,
        bgmVolume = config.bgmVolume,
        soundEffectsEnabled = config.soundEffectsEnabled,
        giftSoundEnabled = config.giftSoundEnabled,
        joinSoundEnabled = config.joinSoundEnabled,
        noiseSuppressionEnabled = config.noiseSuppressionEnabled,
        echoCancellationEnabled = config.echoCancellationEnabled,
        micInputDeviceId = config.micInputDeviceId,
        audioOutputDeviceId = config.audioOutputDeviceId,
        updatedAt = System.currentTimeMillis()
      )
    )
  }

  // ==========================================================================
  // Share Helper
  // ==========================================================================
  fun buildShareRoomPayload(room: RoomEntity): String {
    val deepLink = "livo://room/${room.roomNumber}"
    return "Join \"${room.title}\" on MILO Voice Chat!\nRoom ID: ${room.roomNumber}\nOpen directly: $deepLink"
  }

  // ==========================================================================
  // Internal Helpers
  // ==========================================================================
  private suspend fun getActiveRestriction(roomId: String, userId: String): RoomBanRestrictionEntity? {
    val item = advDao.getUserRestriction(roomId, userId) ?: return null
    val now = System.currentTimeMillis()
    if (item.expiresAt != -1L && item.expiresAt <= now) {
      advDao.removeRoomBan(roomId, userId)
      return null
    }
    return item
  }

  private fun clearSeatData(seat: RoomSeatEntity): RoomSeatEntity = seat.copy(
    userId = null,
    userLivoId = null,
    userName = null,
    userAvatar = null,
    userRole = null,
    equippedFrameId = null,
    isMuted = false,
    isSpeaking = false,
    isHostOrModMuted = false
  )

  private suspend fun writeAudit(
    actor: UserEntity,
    action: String,
    targetId: String,
    roomId: String,
    previousValue: String = "",
    newValue: String = "",
    reason: String = "",
    details: String
  ) {
    socialDao.insertAuditLog(
      AuditLogEntity(
        actorId = actor.id,
        actorName = actor.nickname,
        actorRole = actor.role.name,
        action = action,
        targetType = "VOICE_ROOM",
        targetId = targetId,
        relatedAccountId = roomId,
        previousValue = previousValue,
        newValue = newValue,
        reason = reason,
        details = details
      )
    )
  }
}
