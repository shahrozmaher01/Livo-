package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.audio.VoiceEngine
import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.screens.home.HomeScreen
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class RealRoomAndRankingSystemTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var database: LivoDatabase
  private lateinit var voiceEngine: VoiceEngine
  private lateinit var repository: LivoRepository

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    database = Room.inMemoryDatabaseBuilder(context, LivoDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    voiceEngine = VoiceEngine(context)
    repository = LivoRepository(context, database, voiceEngine)

    // Wait briefly for repository bootstrap to finish
    runBlocking {
      var attempts = 0
      while (!repository.roomsInitialized.value && attempts < 50) {
        delay(25)
        attempts++
      }
    }
  }

  @After
  fun tearDown() {
    repository.leaveCurrentRoom()
    database.close()
  }

  @Test
  fun noFakeRoomsOrFakeUsersOrFakeReelsExistOnStartup() = runBlocking {
    val activeRooms = repository.activeRooms.first()
    assertTrue("No pre-created rooms should exist at startup", activeRooms.isEmpty())

    val users = repository.observeAllUsers().first()
    assertFalse(
      "Elena Voice Star must not exist",
      users.any { it.nickname.contains("Elena", ignoreCase = true) || it.livoId == 10842918L }
    )

    assertTrue("No hardcoded fake reels should exist", repository.reels.value.isEmpty())

    val wealth = repository.getRankings(RankingType.WEALTH, RankingPeriod.ALL_TIME)
    val charm = repository.getRankings(RankingType.CHARM, RankingPeriod.ALL_TIME)
    val rooms = repository.getRankings(RankingType.ROOM, RankingPeriod.ALL_TIME)
    val host = repository.getRankings(RankingType.HOST, RankingPeriod.ALL_TIME)

    assertTrue(wealth.isEmpty())
    assertTrue(charm.isEmpty())
    assertTrue(rooms.isEmpty())
    assertTrue(host.isEmpty())
  }

  @Test
  fun legacyDemoRoomsAndFakeUsersAreCleanedUpAutomatically() = runBlocking {
    database.userDao().insertUser(
      UserEntity(
        id = "fake_elena",
        livoId = 10842918L,
        email = "livo.vip.host@livo.live",
        nickname = "Elena Voice Star",
        avatarUrl = ""
      )
    )
    database.roomDao().insertRoom(
      RoomEntity(
        id = "legacy_room_1",
        roomNumber = 889210L,
        title = "Global Acoustic Lounge",
        ownerId = "fake_elena",
        ownerLivoId = 10842918L,
        ownerName = "Elena Voice Star",
        ownerAvatar = "",
        coverUrl = "",
        backgroundUrl = "",
        listenersCount = 142
      )
    )
    database.roomDao().insertRoom(
      RoomEntity(
        id = "legacy_room_2",
        roomNumber = 554320L,
        title = "Livo Official Community (389)",
        ownerId = "fake_elena",
        ownerLivoId = 10842918L,
        ownerName = "Elena Voice Star",
        ownerAvatar = "",
        coverUrl = "",
        backgroundUrl = "",
        listenersCount = 389,
        isActive = false
      )
    )

    repository.cleanUpLegacyDemoData()

    val remainingRooms = database.roomDao().getAllRooms()
    assertTrue("All legacy demo rooms must be removed", remainingRooms.isEmpty())
    assertNull(database.userDao().getUserById("fake_elena"))
  }

  @Test
  fun roomCreationJoiningLeavingDuplicatePreventionAndDeletionWorkRealTime() = runBlocking {
    val host = repository.loginWithGoogle("host1@livo.test", "Host Alpha", "https://avatar/1")

    // Create room -> immediately shows up with 1 real listener & 1 occupied seat
    val created = repository.createRoom(
      title = "Real Lounge",
      category = RoomCategory.MUSIC,
      coverUrl = "",
      backgroundUrl = "",
      announcement = "Real users only"
    )
    assertEquals(1, created.listenersCount)
    assertEquals(1, created.occupiedSeatsCount)
    assertEquals("ACTIVE", created.status)

    var active = repository.activeRooms.first()
    assertEquals(1, active.size)
    assertEquals(created.id, active.first().id)

    // Same user joining again does NOT increment online count twice
    assertTrue(repository.joinRoom(created.id))
    val afterDuplicateJoin = database.roomDao().getRoomById(created.id)!!
    assertEquals(1, afterDuplicateJoin.listenersCount)

    // Second real user logs in and joins -> count becomes 2
    val guest = repository.loginWithGoogle("guest1@livo.test", "Guest Beta", "https://avatar/2")
    assertTrue(repository.joinRoom(created.id))
    val afterGuestJoin = database.roomDao().getRoomById(created.id)!!
    assertEquals(2, afterGuestJoin.listenersCount)

    // Guest leaves -> count decreases to 1
    repository.leaveCurrentRoomSuspending()
    val afterGuestLeave = database.roomDao().getRoomById(created.id)!!
    assertEquals(1, afterGuestLeave.listenersCount)

    // Switch back to host and delete room -> removed immediately from activeRooms
    repository.switchAccount(host.id)
    repository.deleteRoom(created.id)
    active = repository.activeRooms.first()
    assertTrue("Deleted room must immediately vanish from activeRooms", active.isEmpty())
    assertNull(database.roomDao().getRoomById(created.id))
  }

  @Test
  fun giftTransactionsUpdateWealthCharmRoomAndHostRankingsAndRespectPeriods() = runBlocking {
    val sender = repository.loginWithGoogle("sender@livo.test", "RichSender", "https://avatar/sender")
    val receiver = repository.loginWithGoogle("receiver@livo.test", "StarHost", "https://avatar/receiver")

    // Receiver creates and hosts a real voice room
    val room = repository.createRoom(
      title = "StarHost Party",
      category = RoomCategory.CHAT,
      coverUrl = "",
      backgroundUrl = "",
      announcement = "Party"
    )

    // Insert a verified host session duration (120 seconds)
    val now = System.currentTimeMillis()
    val hostLog = database.roomDao().getLatestHostSession(room.id, receiver.id)!!
    database.roomDao().updateActivityLog(
      hostLog.copy(durationSeconds = 120L, endedAt = now)
    )

    // Sender recharges coins, joins room & sends real 2000-coin gift to receiver
    repository.switchAccount(sender.id)
    assertTrue(repository.rechargeCoins(RechargePackage("pkg_test", 2.00, 800000)).isSuccess)
    assertTrue(repository.joinRoom(room.id))
    val giftRes = repository.sendGift(receiver.id, "gift_car", 1, idempotencyKey = "TX-TEST-UNIQUE-1")
    assertTrue(giftRes.isSuccess)

    // Duplicate idempotencyKey must be rejected cleanly
    val dupRes = repository.sendGift(receiver.id, "gift_car", 1, idempotencyKey = "TX-TEST-UNIQUE-1")
    assertTrue("Duplicate gift transaction must fail", dupRes.isFailure)

    // Cancelled / Failed transactions stored in ledger must NOT affect rankings
    database.walletDao().insertGiftTransaction(
      GiftTransactionEntity(
        transactionId = "TX-CANCELLED-1",
        senderId = sender.id,
        senderName = sender.nickname,
        receiverId = receiver.id,
        receiverName = receiver.nickname,
        roomId = room.id,
        giftId = "gift_rocket",
        giftName = "Space Rocket",
        count = 10,
        totalCoins = 280000L,
        diamondReward = 0L,
        status = "CANCELLED",
        timestamp = now
      )
    )

    val wealthRank = repository.getRankings(RankingType.WEALTH, RankingPeriod.DAILY)
    assertEquals(1, wealthRank.size)
    assertEquals(sender.id, wealthRank[0].entityId)
    assertEquals(2000L, wealthRank[0].score)

    val charmRank = repository.getRankings(RankingType.CHARM, RankingPeriod.DAILY)
    assertEquals(1, charmRank.size)
    assertEquals(receiver.id, charmRank[0].entityId)
    assertEquals(2000L, charmRank[0].score)

    val roomRank = repository.getRankings(RankingType.ROOM, RankingPeriod.DAILY)
    assertEquals(1, roomRank.size)
    assertEquals(room.id, roomRank[0].entityId)
    assertTrue(roomRank[0].score >= 2000L)

    val hostRank = repository.getRankings(RankingType.HOST, RankingPeriod.DAILY)
    assertEquals(1, hostRank.size)
    assertEquals(receiver.id, hostRank[0].entityId)
    assertTrue(hostRank[0].score >= 2240L) // 120s*2 + 2000 coins

    // Verify historical transaction from 40 days ago appears in ALL_TIME but NOT DAILY/WEEKLY/MONTHLY
    val fortyDaysAgo = now - (40L * 86_400_000L)
    database.walletDao().insertGiftTransaction(
      GiftTransactionEntity(
        transactionId = "TX-OLD-1",
        senderId = receiver.id,
        senderName = receiver.nickname,
        receiverId = sender.id,
        receiverName = sender.nickname,
        roomId = room.id,
        giftId = "gift_crown",
        giftName = "Royal Crown",
        count = 1,
        totalCoins = 10000L,
        diamondReward = 10000L,
        status = "COMPLETED",
        timestamp = fortyDaysAgo
      )
    )

    val dailyWealth = repository.getRankings(RankingType.WEALTH, RankingPeriod.DAILY, nowMillis = now)
    assertEquals(sender.id, dailyWealth[0].entityId)
    assertEquals(2000L, dailyWealth[0].score)

    val allTimeWealth = repository.getRankings(RankingType.WEALTH, RankingPeriod.ALL_TIME, nowMillis = now)
    assertEquals(2, allTimeWealth.size)
    assertEquals(receiver.id, allTimeWealth[0].entityId)
    assertEquals(10000L, allTimeWealth[0].score)
  }

  @Test
  fun detectAndCleanupInactiveRoomsRemovesStaleParticipantsAndMarksAbandonedRoomsInactive() = runBlocking {
    val host = repository.loginWithGoogle("abandoned@livo.test", "CrashHost", "")
    val staleTime = System.currentTimeMillis() - (20L * 60_000L)
    val room = RoomEntity(
      id = "abandoned_room",
      roomNumber = 777123L,
      title = "Crashed Session Room",
      ownerId = host.id,
      ownerLivoId = host.livoId,
      ownerName = host.nickname,
      ownerAvatar = host.avatarUrl,
      coverUrl = "",
      backgroundUrl = "",
      isActive = true,
      status = "ACTIVE",
      listenersCount = 1,
      lastHeartbeatAt = staleTime,
      createdAt = staleTime
    )
    database.roomDao().insertRoom(room)
    database.roomDao().upsertParticipant(
      RoomParticipantEntity(
        roomId = room.id,
        userId = host.id,
        userLivoId = host.livoId,
        userName = host.nickname,
        userAvatar = host.avatarUrl,
        joinedAt = staleTime,
        lastHeartbeatAt = staleTime,
        isConnected = true
      )
    )

    repository.detectAndCleanupInactiveRooms()

    val updated = database.roomDao().getRoomById(room.id)!!
    assertFalse(updated.isActive)
    assertEquals("INACTIVE", updated.status)
    assertEquals(0, updated.listenersCount)
  }

  @Test
  fun homeScreenShowsEmptyRoomsAndEmptyRankingsMessagesWhenNoRealDataExists() = runBlocking {
    val showUi = androidx.compose.runtime.mutableStateOf(true)
    composeTestRule.setContent {
      MyApplicationTheme {
        if (showUi.value) {
          HomeScreen(
            repository = repository,
            onOpenRoom = {},
            onOpenSearch = {},
            onOpenWallet = {},
            onOpenRankings = {},
            onOpenNotifications = {},
            onOpenEvents = {},
            onOpenAgency = {}
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("No Live Rooms Available").assertIsDisplayed()
    composeTestRule.onNodeWithText("+ Create Room").assertDoesNotExist()
    composeTestRule.onNodeWithText("Ranking data will appear when users become active.").assertIsDisplayed()

    showUi.value = false
    composeTestRule.waitForIdle()
    delay(150)
  }
}
