package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.AgencyEntity
import com.example.data.model.RegionChangeHistoryEntity
import com.example.data.model.RoomEntity
import com.example.data.model.RoomEventEntity
import com.example.data.model.UserEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RegionDao {
  // ── Audit History ──────────────────────────────────────────────────────────
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertHistory(entry: RegionChangeHistoryEntity)

  @Query("SELECT * FROM region_change_history ORDER BY timestamp DESC LIMIT :limit")
  fun observeAllHistory(limit: Int = 200): Flow<List<RegionChangeHistoryEntity>>

  @Query("SELECT * FROM region_change_history WHERE targetUserId = :userId ORDER BY timestamp DESC")
  fun observeHistoryForUser(userId: String): Flow<List<RegionChangeHistoryEntity>>

  @Query("SELECT * FROM region_change_history WHERE targetLivoId = :livoId ORDER BY timestamp DESC")
  fun observeHistoryForLivoId(livoId: Long): Flow<List<RegionChangeHistoryEntity>>

  @Query("SELECT * FROM region_change_history ORDER BY timestamp DESC LIMIT :limit")
  suspend fun getAllHistoryOnce(limit: Int = 200): List<RegionChangeHistoryEntity>

  // ── Filtered Users ─────────────────────────────────────────────────────────
  @Query(
    """
    SELECT * FROM users
    WHERE isBanned = 0
      AND (:regionCode = '' OR UPPER(regionCode) = UPPER(:regionCode))
      AND (:countryCode = '' OR UPPER(countryCode) = UPPER(:countryCode))
    ORDER BY wealthScore DESC, level DESC
    """
  )
  fun observeUsersByRegionCountry(regionCode: String, countryCode: String): Flow<List<UserEntity>>

  @Query(
    """
    SELECT * FROM users
    WHERE isBanned = 0
      AND (:regionCode = '' OR UPPER(regionCode) = UPPER(:regionCode))
      AND (:countryCode = '' OR UPPER(countryCode) = UPPER(:countryCode))
    ORDER BY wealthScore DESC, charmScore DESC
    LIMIT :limit
    """
  )
  fun observeWealthRankingsByRegionCountry(
    regionCode: String,
    countryCode: String,
    limit: Int = 100
  ): Flow<List<UserEntity>>

  @Query(
    """
    SELECT * FROM users
    WHERE isBanned = 0
      AND (:regionCode = '' OR UPPER(regionCode) = UPPER(:regionCode))
      AND (:countryCode = '' OR UPPER(countryCode) = UPPER(:countryCode))
    ORDER BY charmScore DESC, wealthScore DESC
    LIMIT :limit
    """
  )
  fun observeCharmRankingsByRegionCountry(
    regionCode: String,
    countryCode: String,
    limit: Int = 100
  ): Flow<List<UserEntity>>

  // ── Filtered Rooms ─────────────────────────────────────────────────────────
  @Query(
    """
    SELECT * FROM rooms
    WHERE isActive = 1 AND status != 'CLOSED'
      AND (:regionCode = '' OR UPPER(regionCode) = UPPER(:regionCode))
      AND (:countryCode = '' OR UPPER(countryCode) = UPPER(:countryCode))
    ORDER BY occupiedSeatsCount DESC, listenersCount DESC, popularityScore DESC
    """
  )
  fun observeRoomsByRegionCountry(regionCode: String, countryCode: String): Flow<List<RoomEntity>>

  @Query("UPDATE rooms SET regionCode = :regionCode, countryCode = :countryCode, ownerCountryFlag = :countryFlag WHERE ownerId = :ownerId")
  suspend fun updateOwnerRoomsRegion(
    ownerId: String,
    regionCode: String,
    countryCode: String,
    countryFlag: String
  )

  @Query("UPDATE rooms SET regionCode = :regionCode, countryCode = :countryCode, ownerCountryFlag = :countryFlag WHERE ownerId = :ownerId AND (regionCode = '' OR countryCode = '')")
  suspend fun backfillOwnerRoomsRegionIfBlank(
    ownerId: String,
    regionCode: String,
    countryCode: String,
    countryFlag: String
  )

  // ── Filtered Agencies ──────────────────────────────────────────────────────
  @Query(
    """
    SELECT * FROM agencies
    WHERE status IN ('ACTIVE', 'APPROVED')
      AND (:regionCode = '' OR UPPER(regionCode) = UPPER(:regionCode))
      AND (:countryCode = '' OR UPPER(countryCode) = UPPER(:countryCode))
    ORDER BY totalMonthlyDiamonds DESC, totalMembers DESC
    """
  )
  fun observeAgenciesByRegionCountry(regionCode: String, countryCode: String): Flow<List<AgencyEntity>>

  @Query("UPDATE agencies SET regionCode = :regionCode, countryCode = :countryCode, countryName = :countryName, countryFlag = :countryFlag WHERE ownerId = :ownerId AND (regionCode = '' OR countryCode = '')")
  suspend fun backfillOwnerAgenciesRegionIfBlank(
    ownerId: String,
    regionCode: String,
    countryCode: String,
    countryName: String,
    countryFlag: String
  )

  // ── Filtered Events ────────────────────────────────────────────────────────
  @Query(
    """
    SELECT * FROM room_events
    WHERE status IN ('SCHEDULED', 'LIVE')
      AND (:regionCode = '' OR UPPER(regionCode) = UPPER(:regionCode))
      AND (:countryCode = '' OR UPPER(countryCode) = UPPER(:countryCode))
    ORDER BY scheduledAt ASC
    """
  )
  fun observeEventsByRegionCountry(regionCode: String, countryCode: String): Flow<List<RoomEventEntity>>

  @Query("UPDATE room_events SET regionCode = :regionCode, countryCode = :countryCode, countryFlag = :countryFlag WHERE creatorId = :creatorId AND (regionCode = '' OR countryCode = '')")
  suspend fun backfillCreatorEventsRegionIfBlank(
    creatorId: String,
    regionCode: String,
    countryCode: String,
    countryFlag: String
  )

  // ── Direct user region update helper ───────────────────────────────────────
  @Query(
    """
    UPDATE users
    SET regionCode = :regionCode,
        regionName = :regionName,
        countryCode = :countryCode,
        countryName = :countryName,
        countryFlag = :countryFlag,
        regionLocked = 1,
        regionLockedAt = :lockedAt,
        regionUpdatedBy = :updatedBy,
        regionUpdatedAt = :updatedAt
    WHERE id = :userId
    """
  )
  suspend fun updateUserRegionLocked(
    userId: String,
    regionCode: String,
    regionName: String,
    countryCode: String,
    countryName: String,
    countryFlag: String,
    lockedAt: Long,
    updatedBy: String,
    updatedAt: Long
  )

  @Query("SELECT COUNT(*) FROM users WHERE isBanned = 0 AND UPPER(regionCode) = UPPER(:regionCode)")
  suspend fun countUsersInRegion(regionCode: String): Int

  @Query("SELECT COUNT(*) FROM rooms WHERE isActive = 1 AND status != 'CLOSED' AND UPPER(regionCode) = UPPER(:regionCode)")
  suspend fun countRoomsInRegion(regionCode: String): Int

  @Query("SELECT COUNT(*) FROM agencies WHERE status IN ('ACTIVE', 'APPROVED') AND UPPER(regionCode) = UPPER(:regionCode)")
  suspend fun countAgenciesInRegion(regionCode: String): Int
}
