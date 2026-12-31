package com.example.data.repository

import android.content.Context
import com.example.data.local.LivoDatabase
import com.example.data.model.AgencyEntity
import com.example.data.model.MiloRegion
import com.example.data.model.NotificationEntity
import com.example.data.model.RegionChangeHistoryEntity
import com.example.data.model.RegionCountry
import com.example.data.model.RegionCountryCatalog
import com.example.data.model.RoomEntity
import com.example.data.model.RoomEventEntity
import com.example.data.model.UserEntity
import com.example.data.model.isSuperOfficialAdmin
import com.example.data.remote.cloud.LivoCloudWriters
import com.example.data.remote.cloud.writeRegionChangeHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Authoritative Region & Country Engine inside Milo.
 * - First-time users pick 1 valid Region + 1 Country belonging strictly to that Region.
 * - Selection is permanently locked after confirmation.
 * - Only the main Official Owner (isSuperOfficialAdmin()) can reassign a locked user's region/country,
 *   always requiring a reason and appending an immutable audit entry.
 */
class RegionRepository(
  private val context: Context?,
  private val database: LivoDatabase,
  private val getCurrentUser: () -> UserEntity?,
  private val onUserMutated: suspend (String) -> Unit,
  private val cloudWriters: () -> LivoCloudWriters? = { null },
  private val onLookupRemoteUserByLivoId: (suspend (Long) -> UserEntity?)? = null
) {
  private val regionDao = database.regionDao()
  private val userDao = database.userDao()
  private val socialDao = database.socialDao()

  // ── First-Time User Lock ───────────────────────────────────────────────────
  suspend fun confirmInitialRegionAndCountry(
    regionCode: String,
    countryCode: String
  ): Result<UserEntity> = withContext(Dispatchers.IO) {
    val current = getCurrentUser()
      ?: return@withContext Result.failure(IllegalStateException("Please sign in first."))
    // Always re-read freshest row from DB to avoid stale memory bypass
    val fresh = userDao.getUserById(current.id) ?: current

    if (fresh.regionLocked) {
      return@withContext Result.failure(
        IllegalStateException("Your region and country are permanently locked. Contact Official support to request a change.")
      )
    }

    val region = RegionCountryCatalog.findRegion(regionCode)
      ?: return@withContext Result.failure(IllegalArgumentException("Please select a valid region."))
    val country = RegionCountryCatalog.findCountry(countryCode)
      ?: return@withContext Result.failure(IllegalArgumentException("Please select a valid country."))

    if (!RegionCountryCatalog.isValidRegionCountryPair(region.code, country.code)) {
      return@withContext Result.failure(
        IllegalArgumentException("${country.name} does not belong to ${region.displayName}.")
      )
    }

    val now = System.currentTimeMillis()
    val previousRegion = RegionCountryCatalog.findRegion(fresh.regionCode)
    val previousCountry = RegionCountryCatalog.findCountry(fresh.countryCode)

    val lockedUser = fresh.copy(
      regionCode = region.code,
      regionName = region.displayName,
      countryCode = country.code,
      countryName = country.name,
      countryFlag = country.flag,
      regionLocked = true,
      regionLockedAt = now,
      regionUpdatedBy = fresh.id,
      regionUpdatedAt = now
    )

    userDao.updateUser(lockedUser)
    regionDao.backfillOwnerRoomsRegionIfBlank(fresh.id, region.code, country.code, country.flag)
    regionDao.backfillOwnerAgenciesRegionIfBlank(fresh.id, region.code, country.code, country.name, country.flag)
    regionDao.backfillCreatorEventsRegionIfBlank(fresh.id, region.code, country.code, country.flag)

    val history = RegionChangeHistoryEntity(
      id = "RCH-${UUID.randomUUID().toString().take(12).uppercase()}",
      targetUserId = lockedUser.id,
      targetLivoId = lockedUser.livoId,
      targetUserName = lockedUser.nickname,
      previousRegionCode = previousRegion?.code ?: fresh.regionCode,
      previousRegionName = previousRegion?.displayName ?: fresh.regionName,
      previousCountryCode = previousCountry?.code ?: fresh.countryCode,
      previousCountryName = previousCountry?.name ?: fresh.countryName,
      newRegionCode = region.code,
      newRegionName = region.displayName,
      newCountryCode = country.code,
      newCountryName = country.name,
      changedByUserId = lockedUser.id,
      changedByLivoId = lockedUser.livoId,
      changedByName = lockedUser.nickname,
      changedByRole = lockedUser.role.name,
      reason = "First-time region and country selection locked by user.",
      actionType = RegionChangeHistoryEntity.ACTION_INITIAL_LOCK,
      timestamp = now
    )
    regionDao.insertHistory(history)
    onUserMutated(lockedUser.id)

    // Sync to Firestore (best-effort when offline/test, enforced by Firestore rules in prod)
    val writers = cloudWriters()
    if (writers != null) {
      val syncRes = writers.updateUserProfiles(lockedUser)
      if (syncRes.isSuccess) {
        writers.writeRegionChangeHistory(history)
      }
    }

    Result.success(lockedUser)
  }

  // ── Official-Only Reassignment ─────────────────────────────────────────────
  suspend fun findTargetUserByLivoId(livoId: Long): UserEntity? = withContext(Dispatchers.IO) {
    userDao.getUserByLivoId(livoId) ?: onLookupRemoteUserByLivoId?.invoke(livoId)
  }

  suspend fun officialReassignUserRegion(
    targetLivoId: Long,
    newRegionCode: String,
    newCountryCode: String,
    reason: String
  ): Result<RegionChangeHistoryEntity> = withContext(Dispatchers.IO) {
    val actorSession = getCurrentUser()
      ?: return@withContext Result.failure(IllegalStateException("Not authenticated."))
    val actor = userDao.getUserById(actorSession.id) ?: actorSession

    // STRICT: Only main Official/Owner may reassign a locked region/country.
    // Manager, Super Admin, Admin, BD, Assistant Official, and all other roles are denied.
    if (!actor.isSuperOfficialAdmin()) {
      return@withContext Result.failure(
        SecurityException("Access denied. Only the main Official Owner can reassign a user's region and country.")
      )
    }

    val cleanReason = reason.trim()
    if (cleanReason.length < 3) {
      return@withContext Result.failure(
        IllegalArgumentException("Please enter a valid reason (at least 3 characters).")
      )
    }

    val region = RegionCountryCatalog.findRegion(newRegionCode)
      ?: return@withContext Result.failure(IllegalArgumentException("Invalid target region."))
    val country = RegionCountryCatalog.findCountry(newCountryCode)
      ?: return@withContext Result.failure(IllegalArgumentException("Invalid target country."))

    if (!RegionCountryCatalog.isValidRegionCountryPair(region.code, country.code)) {
      return@withContext Result.failure(
        IllegalArgumentException("${country.name} does not belong to ${region.displayName}.")
      )
    }

    val target = findTargetUserByLivoId(targetLivoId)
      ?: return@withContext Result.failure(IllegalArgumentException("User ID $targetLivoId not found."))

    if (target.regionLocked &&
      target.regionCode.equals(region.code, ignoreCase = true) &&
      target.countryCode.equals(country.code, ignoreCase = true)
    ) {
      return@withContext Result.failure(
        IllegalArgumentException("User is already assigned to ${country.flag} ${country.name} (${region.displayName}).")
      )
    }

    val now = System.currentTimeMillis()
    val lockedAt = if (target.regionLockedAt > 0L) target.regionLockedAt else now

    val updatedTarget = target.copy(
      regionCode = region.code,
      regionName = region.displayName,
      countryCode = country.code,
      countryName = country.name,
      countryFlag = country.flag,
      regionLocked = true,
      regionLockedAt = lockedAt,
      regionUpdatedBy = actor.id,
      regionUpdatedAt = now
    )

    userDao.updateUser(updatedTarget)
    regionDao.updateOwnerRoomsRegion(updatedTarget.id, region.code, country.code, country.flag)

    val history = RegionChangeHistoryEntity(
      id = "RCH-${UUID.randomUUID().toString().take(12).uppercase()}",
      targetUserId = updatedTarget.id,
      targetLivoId = updatedTarget.livoId,
      targetUserName = updatedTarget.nickname,
      previousRegionCode = target.regionCode,
      previousRegionName = target.regionName.ifBlank { RegionCountryCatalog.findRegion(target.regionCode)?.displayName.orEmpty() },
      previousCountryCode = target.countryCode,
      previousCountryName = target.countryName.ifBlank { RegionCountryCatalog.findCountry(target.countryCode)?.name.orEmpty() },
      newRegionCode = region.code,
      newRegionName = region.displayName,
      newCountryCode = country.code,
      newCountryName = country.name,
      changedByUserId = actor.id,
      changedByLivoId = actor.livoId,
      changedByName = actor.nickname,
      changedByRole = actor.role.name,
      reason = cleanReason.take(300),
      actionType = RegionChangeHistoryEntity.ACTION_OFFICIAL_REASSIGN,
      timestamp = now
    )
    regionDao.insertHistory(history)

    // Notify target user
    socialDao.insertNotification(
      NotificationEntity(
        userId = updatedTarget.id,
        title = "Region Updated by Official",
        content = "Your region/country was updated to ${country.flag} ${country.name} (${region.displayName}). Reason: ${cleanReason.take(160)}",
        type = "SYSTEM",
        targetType = "REGION_CENTER",
        targetId = region.code,
        secondaryId = country.code,
        timestamp = now
      )
    )

    onUserMutated(updatedTarget.id)

    val writers = cloudWriters()
    if (writers != null) {
      writers.updateUserProfiles(updatedTarget)
      writers.writeRegionChangeHistory(history)
    }

    Result.success(history)
  }

  // ── Community Filtering Flows ──────────────────────────────────────────────
  fun observeUsers(regionCode: String?, countryCode: String?): Flow<List<UserEntity>> =
    regionDao.observeUsersByRegionCountry(regionCode.orEmpty().trim(), countryCode.orEmpty().trim())

  fun observeRooms(regionCode: String?, countryCode: String?): Flow<List<RoomEntity>> =
    regionDao.observeRoomsByRegionCountry(regionCode.orEmpty().trim(), countryCode.orEmpty().trim())

  fun observeAgencies(regionCode: String?, countryCode: String?): Flow<List<AgencyEntity>> =
    regionDao.observeAgenciesByRegionCountry(regionCode.orEmpty().trim(), countryCode.orEmpty().trim())

  fun observeWealthRankings(regionCode: String?, countryCode: String?, limit: Int = 100): Flow<List<UserEntity>> =
    regionDao.observeWealthRankingsByRegionCountry(regionCode.orEmpty().trim(), countryCode.orEmpty().trim(), limit)

  fun observeCharmRankings(regionCode: String?, countryCode: String?, limit: Int = 100): Flow<List<UserEntity>> =
    regionDao.observeCharmRankingsByRegionCountry(regionCode.orEmpty().trim(), countryCode.orEmpty().trim(), limit)

  fun observeEvents(regionCode: String?, countryCode: String?): Flow<List<RoomEventEntity>> =
    regionDao.observeEventsByRegionCountry(regionCode.orEmpty().trim(), countryCode.orEmpty().trim())

  fun observeAllHistory(limit: Int = 200): Flow<List<RegionChangeHistoryEntity>> =
    regionDao.observeAllHistory(limit)

  fun observeHistoryForLivoId(livoId: Long): Flow<List<RegionChangeHistoryEntity>> =
    regionDao.observeHistoryForLivoId(livoId)

  suspend fun getRegionCounts(region: MiloRegion): RegionStats = withContext(Dispatchers.IO) {
    RegionStats(
      region = region,
      userCount = regionDao.countUsersInRegion(region.code),
      roomCount = regionDao.countRoomsInRegion(region.code),
      agencyCount = regionDao.countAgenciesInRegion(region.code),
      countryCount = RegionCountryCatalog.countriesInRegion(region.code).size
    )
  }

  /** Helper for callers that need a validated pair with safe fallback display. */
  fun resolveDisplayRegion(user: UserEntity?): Pair<MiloRegion?, RegionCountry?> {
    if (user == null) return null to null
    val country = RegionCountryCatalog.findCountry(user.countryCode)
    val region = RegionCountryCatalog.findRegion(user.regionCode) ?: country?.region
    return region to country
  }
}

data class RegionStats(
  val region: MiloRegion,
  val userCount: Int = 0,
  val roomCount: Int = 0,
  val agencyCount: Int = 0,
  val countryCount: Int = 0
)
