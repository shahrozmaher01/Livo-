package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LivoDatabase
import com.example.data.model.AgencyEntity
import com.example.data.model.MiloRegion
import com.example.data.model.RegionChangeHistoryEntity
import com.example.data.model.RegionCountryCatalog
import com.example.data.model.RoomEntity
import com.example.data.model.RoomEventEntity
import com.example.data.model.SUPER_OFFICIAL_ADMIN_EMAIL
import com.example.data.model.SUPER_OFFICIAL_ADMIN_LIVO_ID
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.data.repository.RegionRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RegionSystemTest {

  private lateinit var db: LivoDatabase
  private var activeUser: UserEntity? = null
  private lateinit var repo: RegionRepository

  @Before
  fun setUp() {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    db = Room.inMemoryDatabaseBuilder(ctx, LivoDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    repo = RegionRepository(
      context = ctx,
      database = db,
      getCurrentUser = { activeUser },
      onUserMutated = { uid ->
        if (activeUser?.id == uid) {
          activeUser = db.userDao().getUserById(uid)
        }
      }
    )
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun catalog_has8Regions_turkeyInEurope_noDuplicateCountries() {
    assertEquals(8, RegionCountryCatalog.REGIONS.size)
    val expectedCodes = setOf(
      "SOUTH_ASIA", "GULF", "EUROPE", "EAST_ASIA",
      "SOUTHEAST_ASIA", "NORTH_AMERICA", "AFRICA", "SOUTH_AMERICA"
    )
    assertEquals(expectedCodes, RegionCountryCatalog.REGIONS.map { it.code }.toSet())

    // Turkey must be strictly inside EUROPE
    val turkey = RegionCountryCatalog.findCountry("TR")
    assertNotNull(turkey)
    assertEquals(MiloRegion.EUROPE.code, turkey!!.regionCode)
    assertTrue(RegionCountryCatalog.isValidRegionCountryPair("EUROPE", "TR"))
    assertFalse(RegionCountryCatalog.isValidRegionCountryPair("GULF", "TR"))
    assertFalse(RegionCountryCatalog.isValidRegionCountryPair("SOUTH_ASIA", "TR"))

    // Every country code belongs to strictly one region
    val codes = RegionCountryCatalog.COUNTRIES.map { it.code.uppercase() }
    assertEquals("Duplicate country code detected!", codes.size, codes.toSet().size)
  }

  @Test
  fun firstTimeUser_lockSucceedsOnce_andCannotChangeAgain() = runBlocking {
    val user = UserEntity(
      id = "u-1",
      livoId = 20001001L,
      email = "u1@test.com",
      nickname = "Ayesha",
      avatarUrl = "",
      role = UserRole.USER
    )
    db.userDao().insertUser(user)
    activeUser = user

    // Mismatched pair rejected
    val bad = repo.confirmInitialRegionAndCountry("EUROPE", "PK")
    assertTrue(bad.isFailure)

    // Valid pair locks permanently
    val ok = repo.confirmInitialRegionAndCountry("SOUTH_ASIA", "PK")
    assertTrue(ok.isSuccess)
    val locked = ok.getOrThrow()
    assertTrue(locked.regionLocked)
    assertEquals("SOUTH_ASIA", locked.regionCode)
    assertEquals("PK", locked.countryCode)

    // Attempting to change again fails
    val retry = repo.confirmInitialRegionAndCountry("GULF", "AE")
    assertTrue(retry.isFailure)

    // Immutable history recorded
    val history = db.regionDao().getAllHistoryOnce()
    assertEquals(1, history.size)
    assertEquals(RegionChangeHistoryEntity.ACTION_INITIAL_LOCK, history[0].actionType)
  }

  @Test
  fun onlyMainOfficialOwner_canReassignLockedRegion() = runBlocking {
    val target = UserEntity(
      id = "target-1",
      livoId = 30001001L,
      email = "target@test.com",
      nickname = "Bilal",
      avatarUrl = "",
      role = UserRole.USER,
      regionCode = "SOUTH_ASIA",
      regionName = "South Asia",
      countryCode = "PK",
      countryName = "Pakistan",
      countryFlag = "🇵🇰",
      regionLocked = true,
      regionLockedAt = 1000L
    )
    db.userDao().insertUser(target)

    val unauthorizedRoles = listOf(
      UserRole.MANAGER,
      UserRole.SUPER_ADMIN,
      UserRole.ADMIN,
      UserRole.BD,
      UserRole.BD_LEADER,
      UserRole.ASSISTANT_OFFICIAL,
      UserRole.USER
    )
    unauthorizedRoles.forEachIndexed { i, role ->
      val actor = UserEntity(
        id = "actor-$i",
        livoId = 40000000L + i,
        email = "actor$i@test.com",
        nickname = role.displayName,
        avatarUrl = "",
        role = role
      )
      db.userDao().insertUser(actor)
      activeUser = actor
      val res = repo.officialReassignUserRegion(
        targetLivoId = target.livoId,
        newRegionCode = "EUROPE",
        newCountryCode = "TR",
        reason = "Unauthorized attempt"
      )
      assertTrue("Role $role MUST be denied!", res.isFailure)
    }

    // Main Official Owner succeeds with valid reason
    val official = UserEntity(
      id = "official-root",
      livoId = SUPER_OFFICIAL_ADMIN_LIVO_ID,
      email = SUPER_OFFICIAL_ADMIN_EMAIL,
      nickname = "Official Owner",
      avatarUrl = "",
      role = UserRole.OFFICIAL
    )
    db.userDao().insertUser(official)
    activeUser = official

    // Blank reason must fail
    val noReason = repo.officialReassignUserRegion(target.livoId, "EUROPE", "TR", "")
    assertTrue(noReason.isFailure)

    val ok = repo.officialReassignUserRegion(target.livoId, "EUROPE", "TR", "Verified relocation request #77")
    assertTrue(ok.isSuccess)
    val updated = db.userDao().getUserById(target.id)!!
    assertEquals("EUROPE", updated.regionCode)
    assertEquals("TR", updated.countryCode)
    assertTrue(updated.regionLocked)

    val history = db.regionDao().getAllHistoryOnce()
    assertEquals(1, history.size)
    assertEquals(RegionChangeHistoryEntity.ACTION_OFFICIAL_REASSIGN, history[0].actionType)
    assertEquals("SOUTH_ASIA", history[0].previousRegionCode)
    assertEquals("EUROPE", history[0].newRegionCode)
    assertEquals("Verified relocation request #77", history[0].reason)
  }

  @Test
  fun filtering_separatesUsersRoomsAgenciesRankingsAndEvents() = runBlocking {
    val pkUser = UserEntity(
      id = "pk-u", livoId = 50001L, email = "pk@t.com", nickname = "PKUser", avatarUrl = "",
      regionCode = "SOUTH_ASIA", regionName = "South Asia", countryCode = "PK", countryName = "Pakistan", countryFlag = "🇵🇰",
      wealthScore = 500, charmScore = 300, regionLocked = true
    )
    val trUser = UserEntity(
      id = "tr-u", livoId = 50002L, email = "tr@t.com", nickname = "TRUser", avatarUrl = "",
      regionCode = "EUROPE", regionName = "Europe", countryCode = "TR", countryName = "Turkey", countryFlag = "🇹🇷",
      wealthScore = 900, charmScore = 800, regionLocked = true
    )
    db.userDao().insertUser(pkUser)
    db.userDao().insertUser(trUser)

    db.roomDao().insertRoom(
      RoomEntity(
        id = "r-pk", roomNumber = 50001L, title = "Lahore Voice", ownerId = "pk-u", ownerLivoId = 50001L,
        ownerName = "PKUser", ownerAvatar = "", coverUrl = "", backgroundUrl = "",
        regionCode = "SOUTH_ASIA", countryCode = "PK", ownerCountryFlag = "🇵🇰"
      )
    )
    db.roomDao().insertRoom(
      RoomEntity(
        id = "r-tr", roomNumber = 50002L, title = "Istanbul Live", ownerId = "tr-u", ownerLivoId = 50002L,
        ownerName = "TRUser", ownerAvatar = "", coverUrl = "", backgroundUrl = "",
        regionCode = "EUROPE", countryCode = "TR", ownerCountryFlag = "🇹🇷"
      )
    )

    db.socialDao().insertAgency(
      AgencyEntity(
        id = "ag-pk", agencyCode = "11111", name = "Pak Stars", ownerId = "pk-u", ownerName = "PKUser",
        description = "", regionCode = "SOUTH_ASIA", regionName = "South Asia", countryCode = "PK", countryName = "Pakistan", countryFlag = "🇵🇰"
      )
    )
    db.roomAdvancedDao().insertRoomEvent(
      RoomEventEntity(
        id = "ev-tr", roomId = "r-tr", roomTitle = "Istanbul Live", title = "Night Party", description = "",
        scheduledAt = 9999999999999L, creatorId = "tr-u", creatorName = "TRUser",
        status = "LIVE", regionCode = "EUROPE", countryCode = "TR", countryFlag = "🇹🇷"
      )
    )

    assertEquals(listOf("pk-u"), repo.observeUsers("SOUTH_ASIA", "PK").first().map { it.id })
    assertEquals(listOf("tr-u"), repo.observeUsers("EUROPE", "TR").first().map { it.id })
    assertEquals(listOf("r-pk"), repo.observeRooms("SOUTH_ASIA", "").first().map { it.id })
    assertEquals(listOf("r-tr"), repo.observeRooms("EUROPE", "TR").first().map { it.id })
    assertEquals(listOf("ag-pk"), repo.observeAgencies("SOUTH_ASIA", "PK").first().map { it.id })
    assertEquals(emptyList<String>(), repo.observeAgencies("EUROPE", "TR").first().map { it.id })
    assertEquals(listOf("tr-u"), repo.observeWealthRankings("EUROPE", "").first().map { it.id })
    assertEquals(listOf("ev-tr"), repo.observeEvents("EUROPE", "TR").first().map { it.id })
    assertEquals(emptyList<String>(), repo.observeEvents("SOUTH_ASIA", "PK").first().map { it.id })
  }
}
