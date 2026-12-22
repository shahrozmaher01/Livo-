package com.example

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.audio.VoiceEngine
import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.remote.cloud.FirestoreMappers
import com.example.data.repository.LivoRepository
import com.example.ui.components.UserProfileSheet
import com.example.ui.screens.home.HomeScreen
import com.example.ui.screens.home.RoomsHubScreen
import com.example.ui.screens.profile.ProfileScreen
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
class RoomsAndProfileUpgradeTest {

  @get:Rule
  val composeRule = createComposeRule()

  private lateinit var ctx: Context
  private lateinit var db: LivoDatabase
  private lateinit var voiceEngine: VoiceEngine
  private lateinit var repo: LivoRepository

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(ctx, LivoDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    voiceEngine = VoiceEngine(ctx)
    repo = LivoRepository(ctx, db, voiceEngine)

    runBlocking {
      var attempts = 0
      while (!repo.roomsInitialized.value && attempts < 50) {
        delay(25)
        attempts++
      }
    }
  }

  @After
  fun tearDown() {
    runCatching { db.close() }
  }

  @Test
  fun testRoomIdMatchesOwnerLivoIdOnCreateAndMigrationAndMapper() = runBlocking {
    val baseUser = repo.loginWithGoogle("owner91@livo.test", "Owner 91", "")
    val owner = baseUser.copy(livoId = 91223864L, countryFlag = "🇵🇰")
    db.userDao().updateUser(owner)
    repo.loginWithGoogle("owner91@livo.test", "Owner 91", "")

    val created = repo.createRoom(
      title = "Synced Room",
      category = RoomCategory.CHAT,
      coverUrl = "",
      backgroundUrl = "",
      announcement = "Hello Synced"
    )
    assertEquals(91223864L, created.roomNumber)
    assertEquals(91223864L, created.ownerLivoId)

    val mapperMap = FirestoreMappers.roomToCreateMap(created)
    assertEquals(91223864L, mapperMap["roomNumber"])
    assertEquals(91223864L, mapperMap["ownerLivoId"])

    // Simulate legacy room with mismatched random roomNumber
    val legacyRoom = created.copy(roomNumber = 555123L, ownerLivoId = 555123L)
    db.roomDao().updateRoom(legacyRoom)
    val migrated = repo.syncRoomNumbersWithOwnerLivoIds()
    assertTrue(migrated >= 1)

    val afterMigration = db.roomDao().getRoomById(created.id)
    assertNotNull(afterMigration)
    assertEquals("Synced Room", afterMigration!!.title)
    assertEquals(91223864L, afterMigration.roomNumber)
    assertEquals(91223864L, afterMigration.ownerLivoId)

    val foundByNumber = repo.getRoomByNumber(91223864L)
    assertNotNull(foundByNumber)
    assertEquals(created.id, foundByNumber!!.id)
  }

  @Test
  fun testFollowedAndRecentRoomsReflectUserFollowsAndVisitOrder() = runBlocking {
    val viewerBase = repo.loginWithGoogle("viewer@livo.test", "Viewer", "")
    val hostA = UserEntity(id = "host_a", livoId = 88112233L, nickname = "Host A", email = "a@livo.test", avatarUrl = "", countryFlag = "🇺🇸")
    val hostB = UserEntity(id = "host_b", livoId = 77112233L, nickname = "Host B", email = "b@livo.test", avatarUrl = "", countryFlag = "🇬🇧")
    db.userDao().insertUser(hostA)
    db.userDao().insertUser(hostB)

    val roomA = RoomEntity(
      id = "room_a",
      roomNumber = hostA.livoId,
      title = "Room Alpha",
      ownerId = hostA.id,
      ownerLivoId = hostA.livoId,
      ownerName = hostA.nickname,
      ownerAvatar = "",
      coverUrl = "",
      backgroundUrl = "",
      announcement = "Alpha lounge",
      ownerCountryFlag = "🇺🇸",
      listenersCount = 5,
      isActive = true,
      status = "ACTIVE"
    )
    val roomB = RoomEntity(
      id = "room_b",
      roomNumber = hostB.livoId,
      title = "Room Beta",
      ownerId = hostB.id,
      ownerLivoId = hostB.livoId,
      ownerName = hostB.nickname,
      ownerAvatar = "",
      coverUrl = "",
      backgroundUrl = "",
      announcement = "Beta lounge",
      ownerCountryFlag = "🇬🇧",
      listenersCount = 2,
      isActive = true,
      status = "ACTIVE"
    )
    db.roomDao().insertRoom(roomA)
    db.roomDao().insertRoom(roomB)

    // Follow only Host A
    repo.toggleFollow(hostA.id)
    val followed = repo.observeFollowedRoomsWithDetails(viewerBase.id).first()
    assertEquals(1, followed.size)
    assertEquals("room_a", followed.first().roomId)
    assertEquals("Alpha lounge", followed.first().description)
    assertEquals("🇺🇸", followed.first().countryFlag)

    // Unfollow Host A -> disappears immediately
    repo.toggleFollow(hostA.id)
    val afterUnfollow = repo.observeFollowedRoomsWithDetails(viewerBase.id).first()
    assertTrue(afterUnfollow.isEmpty())

    // Record visits (Beta then Alpha -> Alpha must appear first)
    repo.recordRecentRoomVisit(roomB)
    delay(20)
    repo.recordRecentRoomVisit(roomA)
    val recents = repo.observeRecentRoomsWithDetails(viewerBase.id).first()
    assertEquals(2, recents.size)
    assertEquals("room_a", recents[0].roomId)
    assertEquals("room_b", recents[1].roomId)
  }

  @Test
  fun testHomeShowsMineButtonAndOpensMineHubWithTabs() {
    var openedHub = false
    runBlocking {
      val base = repo.loginWithGoogle("homeuser@livo.test", "Home User", "")
      val updated = base.copy(livoId = 91223864L)
      db.userDao().updateUser(updated)
      repo.loginWithGoogle("homeuser@livo.test", "Home User", "")
      repo.createRoom("My Chill Room", RoomCategory.CHAT, "", "", "Chill vibes")
    }

    composeRule.setContent {
      MaterialTheme {
        HomeScreen(
          repository = repo,
          onOpenRoom = {},
          onOpenRoomsHub = { openedHub = true },
          onOpenSearch = {},
          onOpenWallet = {},
          onOpenRankings = {},
          onOpenNotifications = {},
          onOpenEvents = {},
          onOpenAgency = {}
        )
      }
    }

    composeRule.onNodeWithTag("home_mine_rooms_button").assertExists().performClick()
    assertTrue(openedHub)
  }

  @Test
  fun testRoomsHubShowsMyRoomWithUserIdAndRecentlyFollowedTabs() {
    runBlocking {
      val base = repo.loginWithGoogle("hubuser@livo.test", "Hub User", "")
      db.userDao().updateUser(base.copy(livoId = 91223864L))
      repo.loginWithGoogle("hubuser@livo.test", "Hub User", "")
      repo.createRoom("Hub Personal Room", RoomCategory.CHAT, "", "", "Welcome")
    }

    composeRule.setContent {
      MaterialTheme {
        RoomsHubScreen(
          repository = repo,
          onOpenRoom = {},
          onBackClick = {}
        )
      }
    }

    composeRule.waitUntil(timeoutMillis = 3_000) {
      composeRule.onAllNodesWithTag("rooms_hub_my_room_card").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("rooms_hub_my_room_card").assertExists()
    composeRule.onNodeWithTag("rooms_hub_my_room_id", useUnmergedTree = true).assertTextEquals("ID: 91223864")
    composeRule.onNodeWithTag("rooms_hub_tab_recently").assertExists()
    composeRule.onNodeWithTag("rooms_hub_tab_followed").assertExists().performClick()
    composeRule.waitUntil(timeoutMillis = 3_000) {
      composeRule.onAllNodesWithTag("rooms_hub_followed_empty").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("rooms_hub_followed_empty").assertExists()
  }

  @Test
  fun testProfileHidesExtraCpStripAndShowsOnlyAssignedPanelCompactly() {
    runBlocking {
      val u = repo.loginWithGoogle("prof@livo.test", "Prof User", "")
      db.enterpriseDao().upsertPanel(
        EnterprisePanelEntity(
          panelId = "PNL-MGR-1",
          panelType = PanelType.MANAGER.name,
          hierarchyLevel = PanelType.MANAGER.hierarchyLevel,
          accountId = "ACC-1",
          userId = u.id,
          userLivoId = u.livoId,
          userName = u.nickname,
          status = "ACTIVE",
          permissionsCsv = "",
          expiresAt = System.currentTimeMillis() + 10L * 86_400_000L
        )
      )
      // Panel belonging to ANOTHER user must NOT appear
      db.enterpriseDao().upsertPanel(
        EnterprisePanelEntity(
          panelId = "PNL-OTHER-2",
          panelType = PanelType.BD.name,
          hierarchyLevel = PanelType.BD.hierarchyLevel,
          accountId = "ACC-2",
          userId = "other_user_id",
          userLivoId = 55566677L,
          userName = "Other User",
          status = "ACTIVE",
          permissionsCsv = "",
          expiresAt = System.currentTimeMillis() + 10L * 86_400_000L
        )
      )
    }

    composeRule.setContent {
      MaterialTheme {
        ProfileScreen(
          repository = repo,
          onOpenWallet = {},
          onOpenBackpack = {},
          onOpenAgency = {},
          onOpenAdminPanel = {},
          onLogout = {}
        )
      }
    }

    composeRule.onNodeWithTag("profile_cp_strip_row").assertDoesNotExist()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithTag("my_assigned_panels_section").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("my_assigned_panels_section").assertExists()
    composeRule.onNodeWithTag("assigned_panel_item_PNL-MGR-1").assertExists()
    composeRule.onNodeWithTag("assigned_panel_item_PNL-OTHER-2").assertDoesNotExist()
    composeRule.waitForIdle()
  }

  @Test
  fun testFullScreenUserProfileDisplaysBackFollowEnterRoomAndChat() {
    val target = UserEntity(
      id = "target_u1",
      livoId = 44556677L,
      nickname = "Target Star",
      email = "target@livo.test",
      avatarUrl = "",
      bio = "Hello world",
      countryFlag = "🇵🇰",
      countryName = "Pakistan"
    )
    runBlocking {
      repo.loginWithGoogle("me@livo.test", "Me", "")
      db.userDao().insertUser(target)
    }

    var dismissed = false
    composeRule.setContent {
      MaterialTheme {
        UserProfileSheet(
          user = target,
          repository = repo,
          onDismiss = { dismissed = true },
          onOpenChat = {},
          onOpenRoom = {}
        )
      }
    }

    composeRule.onNodeWithTag("full_screen_user_profile").assertExists()
    composeRule.onNodeWithTag("profile_follow_button").assertExists()
    composeRule.onNodeWithTag("profile_enter_room_button").assertExists()
    composeRule.onNodeWithTag("profile_message_button").assertExists()
    composeRule.onNodeWithTag("full_screen_profile_back_button").assertExists().performClick()
    assertTrue(dismissed)
  }
}
