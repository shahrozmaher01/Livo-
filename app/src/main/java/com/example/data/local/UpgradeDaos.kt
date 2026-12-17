package com.example.data.local

import androidx.room.*
import com.example.data.model.*
import kotlinx.coroutines.flow.Flow

@Dao
interface FollowedRecentRoomDao {
  // Followed Rooms
  @Query("SELECT * FROM followed_rooms WHERE userId = :userId ORDER BY followedAt DESC")
  fun observeFollowedRooms(userId: String): Flow<List<FollowedRoomEntity>>

  @Query("SELECT * FROM followed_rooms WHERE userId = :userId ORDER BY followedAt DESC")
  suspend fun getFollowedRooms(userId: String): List<FollowedRoomEntity>

  suspend fun getFollowedRoomsSnapshot(userId: String): List<FollowedRoomEntity> = getFollowedRooms(userId)

  @Query("SELECT COUNT(*) FROM followed_rooms WHERE userId = :userId AND roomId = :roomId")
  suspend fun isFollowingRoom(userId: String, roomId: String): Int

  @Query("SELECT COUNT(*) FROM followed_rooms WHERE userId = :userId AND roomId = :roomId")
  fun observeIsFollowingRoom(userId: String, roomId: String): Flow<Int>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertFollowedRoom(item: FollowedRoomEntity)

  @Query("DELETE FROM followed_rooms WHERE userId = :userId AND roomId = :roomId")
  suspend fun deleteFollowedRoom(userId: String, roomId: String)

  @Query("DELETE FROM followed_rooms WHERE roomId = :roomId")
  suspend fun deleteFollowedRoomAllUsers(roomId: String)

  // Recently Visited Rooms (max 20)
  @Query("SELECT * FROM recent_rooms WHERE userId = :userId ORDER BY lastVisitedAt DESC LIMIT 20")
  fun observeRecentRooms(userId: String): Flow<List<RecentRoomEntity>>

  @Query("SELECT * FROM recent_rooms WHERE userId = :userId ORDER BY lastVisitedAt DESC")
  suspend fun getRecentRooms(userId: String): List<RecentRoomEntity>

  suspend fun getRecentRoomsSnapshot(userId: String): List<RecentRoomEntity> = getRecentRooms(userId)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertRecentRoom(item: RecentRoomEntity)

  @Query("DELETE FROM recent_rooms WHERE userId = :userId AND roomId = :roomId")
  suspend fun deleteRecentRoom(userId: String, roomId: String)

  @Query("DELETE FROM recent_rooms WHERE roomId = :roomId")
  suspend fun deleteRecentRoomAllUsers(roomId: String)

  @Query("DELETE FROM recent_rooms WHERE userId = :userId")
  suspend fun clearRecentRooms(userId: String)

  @Query(
    """
    DELETE FROM recent_rooms WHERE userId = :userId AND roomId NOT IN (
      SELECT roomId FROM recent_rooms WHERE userId = :userId ORDER BY lastVisitedAt DESC LIMIT :keepCount
    )
    """
  )
  suspend fun pruneOldRecentRooms(userId: String, keepCount: Int = 20)
}

@Dao
interface RoomMusicDao {
  @Query("SELECT * FROM room_music_states WHERE roomId = :roomId LIMIT 1")
  fun observeMusicState(roomId: String): Flow<RoomMusicStateEntity?>

  @Query("SELECT * FROM room_music_states WHERE roomId = :roomId LIMIT 1")
  suspend fun getMusicState(roomId: String): RoomMusicStateEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertMusicState(state: RoomMusicStateEntity)

  @Query("DELETE FROM room_music_states WHERE roomId = :roomId")
  suspend fun deleteMusicState(roomId: String)

  @Query("SELECT * FROM room_music_catalog ORDER BY isUserUploaded DESC, category ASC, title ASC")
  fun observeCatalog(): Flow<List<RoomMusicTrackEntity>>

  @Query("SELECT * FROM room_music_catalog ORDER BY isUserUploaded DESC, category ASC, title ASC")
  suspend fun getCatalog(): List<RoomMusicTrackEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertTrack(track: RoomMusicTrackEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertTracks(tracks: List<RoomMusicTrackEntity>)

  @Query("DELETE FROM room_music_catalog WHERE songId = :songId")
  suspend fun deleteTrack(songId: String)
}

@Dao
interface EnterpriseUpgradeDao {
  // Panel Invitations
  @Query("SELECT * FROM panel_invitations WHERE targetUserId = :userId ORDER BY createdAt DESC")
  fun observeInvitationsForTarget(userId: String): Flow<List<PanelInvitationEntity>>

  @Query("SELECT * FROM panel_invitations WHERE senderUserId = :userId ORDER BY createdAt DESC")
  fun observeInvitationsSentBy(userId: String): Flow<List<PanelInvitationEntity>>

  @Query("SELECT * FROM panel_invitations ORDER BY createdAt DESC")
  fun observeAllInvitations(): Flow<List<PanelInvitationEntity>>

  @Query("SELECT * FROM panel_invitations ORDER BY createdAt DESC")
  suspend fun getAllInvitations(): List<PanelInvitationEntity>

  @Query("SELECT * FROM panel_invitations WHERE invitationId = :invitationId LIMIT 1")
  suspend fun getInvitationById(invitationId: String): PanelInvitationEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertInvitation(invitation: PanelInvitationEntity)

  suspend fun upsertPanelInvitation(invitation: PanelInvitationEntity) = upsertInvitation(invitation)

  // Admin Targets
  @Query("SELECT * FROM admin_targets ORDER BY updatedAt DESC")
  fun observeAllTargets(): Flow<List<AdminTargetEntity>>

  @Query("SELECT * FROM admin_targets WHERE assigneeUserId = :userId ORDER BY updatedAt DESC")
  fun observeTargetsForUser(userId: String): Flow<List<AdminTargetEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertTarget(target: AdminTargetEntity)

  suspend fun upsertAdminTarget(target: AdminTargetEntity) = upsertTarget(target)

  @Query("DELETE FROM admin_targets WHERE targetId = :targetId")
  suspend fun deleteTarget(targetId: String)

  // Reel Moderation Logs
  @Query("SELECT * FROM reel_moderation_logs ORDER BY timestamp DESC LIMIT 200")
  fun observeReelModerationLogs(): Flow<List<ReelModerationLogEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertReelModerationLog(log: ReelModerationLogEntity)

  // VIP Ceiling Overrides
  @Query("SELECT * FROM vip_ceiling_overrides WHERE userId = :userId LIMIT 1")
  fun observeVipOverride(userId: String): Flow<VipCeilingOverrideEntity?>

  @Query("SELECT * FROM vip_ceiling_overrides WHERE userId = :userId LIMIT 1")
  suspend fun getVipOverride(userId: String): VipCeilingOverrideEntity?

  @Query("SELECT * FROM vip_ceiling_overrides ORDER BY updatedAt DESC")
  fun observeAllVipOverrides(): Flow<List<VipCeilingOverrideEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertVipOverride(override: VipCeilingOverrideEntity)

  suspend fun upsertVipCeilingOverride(override: VipCeilingOverrideEntity) = upsertVipOverride(override)

  @Query("DELETE FROM vip_ceiling_overrides WHERE userId = :userId")
  suspend fun deleteVipOverride(userId: String)
}

@Dao
interface EmojiDao {
  @Query("SELECT * FROM emoji_usage_stats WHERE userId = :userId ORDER BY lastUsedAt DESC LIMIT 30")
  fun observeRecentEmojiStats(userId: String): Flow<List<EmojiUsageStatEntity>>

  @Query("SELECT * FROM emoji_usage_stats WHERE userId = :userId ORDER BY useCount DESC, lastUsedAt DESC LIMIT 30")
  fun observeFrequentEmojiStats(userId: String): Flow<List<EmojiUsageStatEntity>>

  @Query("SELECT * FROM emoji_usage_stats WHERE userId = :userId AND emojiId = :emojiId LIMIT 1")
  suspend fun getEmojiUsageStat(userId: String, emojiId: String): EmojiUsageStatEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertEmojiUsageStat(stat: EmojiUsageStatEntity)

  @Query("SELECT * FROM custom_emojis WHERE emojiId = :emojiId LIMIT 1")
  suspend fun getCustomEmojiById(emojiId: String): CustomEmojiEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertRoomEmojiEvent(event: RoomEmojiEventEntity)

  @Query("SELECT * FROM room_emoji_events WHERE roomId = :roomId ORDER BY timestamp DESC LIMIT 50")
  fun observeRecentRoomEmojiEvents(roomId: String): Flow<List<RoomEmojiEventEntity>>
}

