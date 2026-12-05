package com.example.data.local

import androidx.room.*
import com.example.data.model.*
import kotlinx.coroutines.flow.Flow

@Dao
interface RoomAdvancedDao {
  // Room Member Roles & Granular Permissions
  @Query("SELECT * FROM room_role_permissions WHERE roomId = :roomId ORDER BY assignedAt DESC")
  fun observeRoomMemberPermissions(roomId: String): Flow<List<RoomMemberPermissionEntity>>

  @Query("SELECT * FROM room_role_permissions WHERE roomId = :roomId")
  suspend fun getRoomMemberPermissions(roomId: String): List<RoomMemberPermissionEntity>

  @Query("SELECT * FROM room_role_permissions WHERE roomId = :roomId AND userId = :userId LIMIT 1")
  suspend fun getMemberPermission(roomId: String, userId: String): RoomMemberPermissionEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertMemberPermission(entity: RoomMemberPermissionEntity)

  @Query("DELETE FROM room_role_permissions WHERE roomId = :roomId AND userId = :userId")
  suspend fun deleteMemberPermission(roomId: String, userId: String)

  // Seat Invitations
  @Query("SELECT * FROM room_seat_invitations WHERE roomId = :roomId AND inviteeId = :userId AND status = 'PENDING' ORDER BY createdAt DESC LIMIT 1")
  fun observePendingInvitationForUser(roomId: String, userId: String): Flow<RoomSeatInvitationEntity?>

  @Query("SELECT * FROM room_seat_invitations WHERE roomId = :roomId AND status = 'PENDING' ORDER BY createdAt DESC")
  fun observePendingInvitationsForRoom(roomId: String): Flow<List<RoomSeatInvitationEntity>>

  @Query("SELECT * FROM room_seat_invitations WHERE id = :id LIMIT 1")
  suspend fun getSeatInvitationById(id: String): RoomSeatInvitationEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSeatInvitation(invitation: RoomSeatInvitationEntity)

  @Query("UPDATE room_seat_invitations SET status = :status WHERE id = :id")
  suspend fun updateSeatInvitationStatus(id: String, status: String)

  @Query("UPDATE room_seat_invitations SET status = 'CANCELLED' WHERE roomId = :roomId AND inviteeId = :userId AND status = 'PENDING'")
  suspend fun cancelPendingInvitationsForUser(roomId: String, userId: String)

  // Seat Requests
  @Query("SELECT * FROM room_seat_requests WHERE roomId = :roomId AND status = 'PENDING' ORDER BY createdAt ASC")
  fun observePendingSeatRequests(roomId: String): Flow<List<RoomSeatRequestEntity>>

  @Query("SELECT * FROM room_seat_requests WHERE roomId = :roomId AND status = 'PENDING'")
  suspend fun getPendingSeatRequests(roomId: String): List<RoomSeatRequestEntity>

  @Query("SELECT * FROM room_seat_requests WHERE id = :id LIMIT 1")
  suspend fun getSeatRequestById(id: String): RoomSeatRequestEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSeatRequest(request: RoomSeatRequestEntity)

  @Query("UPDATE room_seat_requests SET status = :status WHERE id = :id")
  suspend fun updateSeatRequestStatus(id: String, status: String)

  @Query("UPDATE room_seat_requests SET status = 'REJECTED' WHERE roomId = :roomId AND requesterId = :userId AND status = 'PENDING'")
  suspend fun clearPendingSeatRequestsForUser(roomId: String, userId: String)

  // Room Announcements
  @Query("SELECT * FROM room_announcements WHERE roomId = :roomId ORDER BY isPinned DESC, updatedAt DESC")
  fun observeAnnouncements(roomId: String): Flow<List<RoomAnnouncementEntity>>

  @Query("SELECT * FROM room_announcements WHERE roomId = :roomId ORDER BY isPinned DESC, updatedAt DESC")
  suspend fun getAnnouncements(roomId: String): List<RoomAnnouncementEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAnnouncement(announcement: RoomAnnouncementEntity)

  @Query("DELETE FROM room_announcements WHERE id = :id")
  suspend fun deleteAnnouncement(id: String)

  @Query("UPDATE room_announcements SET isPinned = :pinned, updatedAt = :updatedAt WHERE id = :id")
  suspend fun setAnnouncementPinned(id: String, pinned: Boolean, updatedAt: Long)

  // Room Events
  @Query("SELECT * FROM room_events WHERE roomId = :roomId ORDER BY scheduledAt ASC")
  fun observeRoomEvents(roomId: String): Flow<List<RoomEventEntity>>

  @Query("SELECT * FROM room_events WHERE status != 'CANCELLED' AND status != 'ENDED' ORDER BY scheduledAt ASC")
  fun observeAllActiveRoomEvents(): Flow<List<RoomEventEntity>>

  @Query("SELECT * FROM room_events WHERE id = :eventId LIMIT 1")
  suspend fun getRoomEventById(eventId: String): RoomEventEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertRoomEvent(event: RoomEventEntity)

  @Query("SELECT * FROM room_event_participants WHERE eventId = :eventId")
  fun observeEventParticipants(eventId: String): Flow<List<RoomEventParticipantEntity>>

  @Query("SELECT * FROM room_event_participants WHERE eventId = :eventId AND userId = :userId LIMIT 1")
  suspend fun getEventParticipant(eventId: String, userId: String): RoomEventParticipantEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertEventParticipant(participant: RoomEventParticipantEntity)

  @Query("DELETE FROM room_event_participants WHERE eventId = :eventId AND userId = :userId")
  suspend fun deleteEventParticipant(eventId: String, userId: String)

  @Query("SELECT COUNT(*) FROM room_event_participants WHERE eventId = :eventId")
  suspend fun getEventParticipantCount(eventId: String): Int

  // Room Bans & Restrictions
  @Query("SELECT * FROM room_bans WHERE roomId = :roomId ORDER BY createdAt DESC")
  fun observeRoomBans(roomId: String): Flow<List<RoomBanRestrictionEntity>>

  @Query("SELECT * FROM room_bans WHERE roomId = :roomId AND userId = :userId LIMIT 1")
  suspend fun getUserRestriction(roomId: String, userId: String): RoomBanRestrictionEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertRoomBan(ban: RoomBanRestrictionEntity)

  @Query("DELETE FROM room_bans WHERE roomId = :roomId AND userId = :userId")
  suspend fun removeRoomBan(roomId: String, userId: String)

  // Private / Approval-Only Join Requests
  @Query("SELECT * FROM room_join_requests WHERE roomId = :roomId ORDER BY createdAt DESC")
  fun observeJoinRequests(roomId: String): Flow<List<RoomJoinRequestEntity>>

  @Query("SELECT * FROM room_join_requests WHERE roomId = :roomId AND userId = :userId LIMIT 1")
  suspend fun getJoinRequest(roomId: String, userId: String): RoomJoinRequestEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertJoinRequest(request: RoomJoinRequestEntity)

  // Room Audio Settings
  @Query("SELECT * FROM room_audio_settings WHERE userId = :userId LIMIT 1")
  fun observeAudioSettings(userId: String): Flow<RoomAudioSettingsEntity?>

  @Query("SELECT * FROM room_audio_settings WHERE userId = :userId LIMIT 1")
  suspend fun getAudioSettings(userId: String): RoomAudioSettingsEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAudioSettings(settings: RoomAudioSettingsEntity)

  // Room Appeals
  @Query("SELECT * FROM room_appeals WHERE roomId = :roomId ORDER BY createdAt DESC")
  fun observeAppealsForRoom(roomId: String): Flow<List<RoomAppealEntity>>

  @Query("SELECT * FROM room_appeals WHERE id = :id LIMIT 1")
  suspend fun getAppealById(id: String): RoomAppealEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAppeal(appeal: RoomAppealEntity)

  // Room Moderation Audit Logs & Statistics Queries
  @Query("SELECT * FROM audit_logs WHERE relatedAccountId = :roomId OR targetId = :roomId ORDER BY timestamp DESC LIMIT 100")
  fun observeRoomAuditLogs(roomId: String): Flow<List<AuditLogEntity>>

  @Query("SELECT * FROM gift_transactions WHERE roomId = :roomId AND status = 'COMPLETED' ORDER BY timestamp DESC LIMIT 100")
  fun observeRoomGiftHistory(roomId: String): Flow<List<GiftTransactionEntity>>

  @Query("SELECT * FROM gift_transactions WHERE roomId = :roomId AND status = 'COMPLETED'")
  suspend fun getRoomGifts(roomId: String): List<GiftTransactionEntity>

  @Query("SELECT * FROM room_activity_logs WHERE roomId = :roomId AND isVerified = 1")
  suspend fun getRoomActivityLogs(roomId: String): List<RoomActivityLogEntity>

  @Query("SELECT COUNT(*) FROM room_messages WHERE roomId = :roomId AND isDeleted = 0")
  suspend fun getRoomMessageCount(roomId: String): Int

  @Query("DELETE FROM room_seats WHERE roomId = :roomId AND seatIndex >= :maxSeatCount")
  suspend fun deleteSeatsFromIndex(roomId: String, maxSeatCount: Int)

  @Query("UPDATE room_messages SET isDeleted = 1, content = '[Message removed by moderator]' WHERE id = :messageId")
  suspend fun softDeleteMessage(messageId: String)

  @Query("UPDATE room_messages SET isPinned = :pinned WHERE id = :messageId")
  suspend fun setMessagePinned(messageId: String, pinned: Boolean)

  @Query("SELECT * FROM room_messages WHERE id = :messageId LIMIT 1")
  suspend fun getMessageById(messageId: String): RoomMessageEntity?

  @Query("SELECT * FROM room_messages WHERE roomId = :roomId AND isPinned = 1 AND isDeleted = 0 ORDER BY timestamp DESC")
  fun observePinnedMessages(roomId: String): Flow<List<RoomMessageEntity>>

  @Query("SELECT * FROM room_messages WHERE roomId = :roomId AND isDeleted = 0 ORDER BY timestamp ASC LIMIT 200")
  fun observeVisibleRoomMessages(roomId: String): Flow<List<RoomMessageEntity>>

  @Query("SELECT * FROM reports WHERE id = :reportId LIMIT 1")
  suspend fun getReportById(reportId: String): ReportEntity?

  @Query("SELECT * FROM reports WHERE targetId = :roomId OR targetType = 'MESSAGE' ORDER BY timestamp DESC LIMIT 100")
  fun observeRoomRelatedReports(roomId: String): Flow<List<ReportEntity>>
}
