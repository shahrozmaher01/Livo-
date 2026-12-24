package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AgencyEntity
import com.example.data.model.AgencyMemberEntity
import com.example.data.model.GiftTransactionEntity
import com.example.data.model.RoomEntity
import com.example.data.model.UserEntity
import com.example.data.repository.AgencyLevelRepository
import com.example.data.repository.RocketLaunchRepository
import com.example.data.repository.TopRoomCategory
import com.example.data.repository.TopRoomLeaderboardRepository
import com.example.data.repository.TopRoomPeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MiloAgencyRocketLeaderboardTest {

  private lateinit var ctx: Context
  private lateinit var agencyLevels: AgencyLevelRepository
  private lateinit var rocketLaunch: RocketLaunchRepository
  private lateinit var topRoom: TopRoomLeaderboardRepository

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    agencyLevels = AgencyLevelRepository.get(ctx)
    rocketLaunch = RocketLaunchRepository.get(ctx)
    topRoom = TopRoomLeaderboardRepository.get(ctx)
  }

  private fun user(id: String, livoId: Long, name: String) = UserEntity(
    id = id,
    livoId = livoId,
    email = "$id@milo.test",
    nickname = name,
    avatarUrl = "",
    countryFlag = "🇺🇸"
  )

  private fun room(
    id: String,
    ownerId: String,
    ownerName: String,
    listeners: Int,
    isActive: Boolean,
    status: String = "ACTIVE",
    heartbeat: Long = 1000L
  ) = RoomEntity(
    id = id,
    roomNumber = 100000L + id.hashCode().coerceAtLeast(1),
    title = "Room $id",
    ownerId = ownerId,
    ownerLivoId = 10000000L,
    ownerName = ownerName,
    ownerAvatar = "",
    coverUrl = "",
    backgroundUrl = "",
    isActive = isActive,
    status = status,
    listenersCount = listeners,
    lastHeartbeatAt = heartbeat,
    createdAt = 1000L
  )

  @Test
  fun agencyRooms_ownerPinnedFirst_othersSortedByLiveCountThenActivity() {
    val owner = user("u_owner", 10000001L, "Owner")
    val h1 = user("u_h1", 10000002L, "Host1")
    val h2 = user("u_h2", 10000003L, "Host2")
    val h3 = user("u_h3", 10000004L, "Host3")
    val h4 = user("u_h4", 10000005L, "Host4")
    val outsider = user("u_out", 10000006L, "Outsider")

    val agency = AgencyEntity(
      id = "ag_1",
      agencyCode = "15850",
      name = "MILO Royal",
      ownerId = owner.id,
      ownerName = owner.nickname,
      description = "Top agency"
    )
    val members = listOf(h1, h2, h3, h4).map {
      AgencyMemberEntity(
        agencyId = agency.id,
        userId = it.id,
        userLivoId = it.livoId,
        userName = it.nickname,
        userAvatar = "",
        roleInAgency = "Host",
        status = "ACTIVE"
      )
    }

    val rooms = listOf(
      room("r_owner_offline", owner.id, "Owner", listeners = 0, isActive = false, status = "INACTIVE", heartbeat = 100L),
      room("r_h1_busy", h1.id, "Host1", listeners = 45, isActive = true, heartbeat = 200L),
      room("r_h2_tie_older", h2.id, "Host2", listeners = 12, isActive = true, heartbeat = 300L),
      room("r_h3_tie_newer", h3.id, "Host3", listeners = 12, isActive = true, heartbeat = 900L),
      room("r_h4_offline", h4.id, "Host4", listeners = 0, isActive = false, status = "INACTIVE", heartbeat = 500L),
      room("r_h1_closed", h1.id, "Host1", listeners = 99, isActive = false, status = "CLOSED", heartbeat = 999L),
      room("r_outsider", outsider.id, "Outsider", listeners = 500, isActive = true, heartbeat = 9999L)
    )

    val sorted = agencyLevels.buildSortedAgencyRooms(agency, members, rooms, listOf(owner, h1, h2, h3, h4, outsider))
    assertEquals(
      listOf("r_owner_offline", "r_h1_busy", "r_h3_tie_newer", "r_h2_tie_older", "r_h4_offline"),
      sorted.map { it.room.id }
    )
    assertTrue(sorted.first().isOwnerRoom)
  }

  @Test
  fun agencyLevels_calculatesExpectedTierThresholds() {
    assertEquals(1, agencyLevels.calculateLevelForExp(0L))
    assertEquals(1, agencyLevels.calculateLevelForExp(9_999L))
    assertEquals(2, agencyLevels.calculateLevelForExp(10_000L))
    assertEquals(5, agencyLevels.calculateLevelForExp(100_000L))
    assertEquals(10, agencyLevels.calculateLevelForExp(5_000_000L))
  }

  @Test
  fun rocketLaunch_defaultsCoverLevelsOneThroughSeven() {
    assertEquals(7, RocketLaunchRepository.DEFAULT_LEVELS.size)
    assertEquals(10_000L, RocketLaunchRepository.DEFAULT_LEVELS.first().requiredCoins)
    assertEquals(800_000L, RocketLaunchRepository.DEFAULT_LEVELS.last().requiredCoins)
    assertEquals(1, rocketLaunch.progressForRoom("room_fresh_test").currentLevel)
    assertEquals(0L, rocketLaunch.progressForRoom("room_fresh_test").currentCoins)
  }

  @Test
  fun topRoomLeaderboard_separatesWealthAndCharmAndFiltersCompletedByRoomAndPeriod() {
    val now = System.currentTimeMillis()
    val u1 = user("u1", 11111111L, "Alice")
    val u2 = user("u2", 22222222L, "Bob")
    val u3 = user("u3", 33333333L, "Carol")
    val usersById = mapOf(u1.id to u1, u2.id to u2, u3.id to u3)

    val txs = listOf(
      GiftTransactionEntity(
        senderId = u1.id, senderName = u1.nickname, receiverId = u2.id, receiverName = u2.nickname,
        roomId = "room_A", giftId = "g1", giftName = "Crown", count = 1, totalCoins = 5000L,
        status = "COMPLETED", timestamp = now
      ),
      GiftTransactionEntity(
        senderId = u3.id, senderName = u3.nickname, receiverId = u2.id, receiverName = u2.nickname,
        roomId = "room_A", giftId = "g2", giftName = "Rose", count = 1, totalCoins = 2000L,
        status = "COMPLETED", timestamp = now
      ),
      GiftTransactionEntity(
        senderId = u3.id, senderName = u3.nickname, receiverId = u1.id, receiverName = u1.nickname,
        roomId = "room_A", giftId = "g3", giftName = "Failed", count = 1, totalCoins = 99999L,
        status = "FAILED", timestamp = now
      ),
      GiftTransactionEntity(
        senderId = u3.id, senderName = u3.nickname, receiverId = u1.id, receiverName = u1.nickname,
        roomId = "room_B", giftId = "g4", giftName = "OtherRoom", count = 1, totalCoins = 50000L,
        status = "COMPLETED", timestamp = now
      ),
      GiftTransactionEntity(
        senderId = u2.id, senderName = u2.nickname, receiverId = u3.id, receiverName = u3.nickname,
        roomId = "room_A", giftId = "g5", giftName = "OldGift", count = 1, totalCoins = 8000L,
        status = "COMPLETED", timestamp = now - (10L * 24L * 60L * 60L * 1000L)
      )
    )

    val wealthDaily = topRoom.computeRoomLeaderboard("room_A", TopRoomPeriod.DAILY, TopRoomCategory.WEALTH, txs, usersById, emptyMap())
    assertEquals(listOf("u1", "u3"), wealthDaily.map { it.userId })
    assertEquals(listOf(5000L, 2000L), wealthDaily.map { it.totalValue })

    val charmDaily = topRoom.computeRoomLeaderboard("room_A", TopRoomPeriod.DAILY, TopRoomCategory.CHARM, txs, usersById, emptyMap())
    assertEquals(listOf("u2"), charmDaily.map { it.userId })
    assertEquals(7000L, charmDaily.first().totalValue)

    val wealthMonthly = topRoom.computeRoomLeaderboard("room_A", TopRoomPeriod.MONTHLY, TopRoomCategory.WEALTH, txs, usersById, emptyMap())
    assertEquals("u2", wealthMonthly.first().userId)
    assertEquals(8000L, wealthMonthly.first().totalValue)
  }
}
