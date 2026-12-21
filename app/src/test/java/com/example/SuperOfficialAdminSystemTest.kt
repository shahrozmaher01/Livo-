package com.example

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.audio.VoiceEngine
import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.screens.enterprise.EnterpriseHubScreen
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
class SuperOfficialAdminSystemTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var database: LivoDatabase
  private lateinit var voiceEngine: VoiceEngine
  private lateinit var repository: LivoRepository
  private lateinit var superOfficialUser: UserEntity

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    database = Room.inMemoryDatabaseBuilder(context, LivoDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    voiceEngine = VoiceEngine(context)
    repository = LivoRepository(context, database, voiceEngine)

    runBlocking {
      var attempts = 0
      while (!repository.roomsInitialized.value && attempts < 60) {
        delay(25)
        attempts++
      }
      val primary = UserEntity(
        id = "uid_super_official_10001001",
        livoId = SUPER_OFFICIAL_ADMIN_LIVO_ID,
        email = "superofficial10001001@livo.app",
        nickname = "Super Official Master",
        avatarUrl = "",
        role = UserRole.OFFICIAL,
        isVerified = true,
        profileCompleted = true,
        level = 100
      )
      database.userDao().insertUser(primary)
      database.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = primary.id, balance = 10_000_000L))
      repository.switchAccount(primary.id)
      superOfficialUser = primary
    }
  }

  @After
  fun tearDown() {
    repository.leaveCurrentRoom()
    database.close()
  }

  private suspend fun createRegularUser(name: String, livoId: Long, coins: Long = 10_000L): UserEntity {
    val user = UserEntity(
      id = "usr_$livoId",
      livoId = livoId,
      email = "${name.lowercase().replace(" ", "_")}@livo.test",
      nickname = name,
      avatarUrl = "",
      role = UserRole.USER,
      profileCompleted = true,
      level = 5
    )
    database.userDao().insertUser(user)
    database.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = user.id, balance = coins))
    return user
  }

  @Test
  fun testSuperOfficialAdmin10001001AuthorityAndProtection() = runBlocking {
    assertTrue(superOfficialUser.isSuperOfficialAdmin())
    assertTrue(repository.superAdmin.isAuthorizedSuperOfficial(superOfficialUser))

    val normal = createRegularUser("Regular User", 10002010L)
    assertFalse(normal.isSuperOfficialAdmin())

    // Legacy ID fallback still recognized
    val legacy = UserEntity(
      id = "uid_legacy",
      livoId = LEGACY_OFFICIAL_OWNER_LIVO_ID,
      email = "legacy@livo.app",
      nickname = "Legacy Owner",
      avatarUrl = "",
      role = UserRole.OFFICIAL
    )
    assertTrue(legacy.isSuperOfficialAdmin())

    // Non-authorized user cannot invoke Super Official Admin engine methods
    repository.switchAccount(normal.id)
    val unauthAdjust = repository.superAdmin.adjustUserWalletAtomically(normal.id, 1000L, 0L, "Hack")
    assertTrue(unauthAdjust.isFailure)
    assertTrue(unauthAdjust.exceptionOrNull()?.message?.contains("10001001") == true)

    // Delegated Level-2 Manager cannot downgrade, ban, or suspend 10001001
    repository.switchAccount(superOfficialUser.id)
    val mgr = createRegularUser("Sub Manager", 10002011L)
    repository.enterprise.createOrAssignPanel(
      targetLivoId = mgr.livoId,
      panelType = PanelType.MANAGER,
      durationDays = 30,
      requestedPermissions = EnterprisePermission.defaultCeilingFor(PanelType.MANAGER)
    ).getOrThrow()

    val downgradeAttempt = repository.superAdmin.updateUserByAdmin(
      targetUserId = superOfficialUser.id,
      nickname = superOfficialUser.nickname,
      avatarUrl = "",
      bio = "",
      countryCode = "US",
      level = 1,
      role = UserRole.USER,
      isVerified = true,
      reason = "Downgrade test"
    )
    assertTrue("Super Official 10001001 must never be downgraded", downgradeAttempt.isFailure)

    val banAttempt = repository.superAdmin.setBanStatus(superOfficialUser.id, ban = true, reason = "Ban test")
    assertTrue("Super Official 10001001 must never be banned", banAttempt.isFailure)

    val suspendAttempt = repository.superAdmin.suspendUserTemporarily(superOfficialUser.id, 24, "Suspend test")
    assertTrue("Super Official 10001001 must never be suspended", suspendAttempt.isFailure)

    // Verify all 19 EnterprisePermission entries exist and PanelType has 13 tiers (incl. ASSISTANT_OFFICIAL)
    assertEquals(19, EnterprisePermission.entries.size)
    assertEquals(13, PanelType.entries.size)
  }

  @Test
  fun testUserManagementVerificationSuspendBanRestoreAndSocialGraph() = runBlocking {
    val target = createRegularUser("Ali Host", 10002020L)
    val follower = createRegularUser("Sara Fan", 10002021L)

    // Follow relationship
    database.userDao().insertFollow(FollowEntity(followerId = follower.id, followingId = target.id))
    assertEquals(1, database.userDao().getFollowersCount(target.id))

    // Search by ID and name
    val byId = repository.superAdmin.searchUsers("10002020")
    assertTrue(byId.any { it.id == target.id })
    val byName = repository.superAdmin.searchUsers("Ali Host")
    assertTrue(byName.any { it.id == target.id })

    // Edit user & toggle Verified badge
    val edited = repository.superAdmin.updateUserByAdmin(
      targetUserId = target.id,
      nickname = "Ali Star",
      avatarUrl = "https://example.com/ali.png",
      bio = "Official Verified Host",
      countryCode = "PK",
      level = 42,
      role = UserRole.HOST,
      isVerified = true,
      reason = "Verified top host"
    ).getOrThrow()
    assertTrue(edited.isVerified)
    assertEquals("Ali Star", edited.nickname)
    assertEquals("PK", edited.countryCode)
    assertEquals(42, edited.level)
    assertEquals(UserRole.HOST, edited.role)

    // Timed suspension
    val suspended = repository.superAdmin.suspendUserTemporarily(target.id, 12, "Cooldown").getOrThrow()
    assertTrue(suspended.suspendedUntilMillis > System.currentTimeMillis())

    // Ban & restore
    val banned = repository.superAdmin.setBanStatus(target.id, ban = true, reason = "Violation").getOrThrow()
    assertTrue(banned.isBanned)
    val restored = repository.superAdmin.restoreUser(target.id, "Appeal approved").getOrThrow()
    assertFalse(restored.isBanned)
    assertEquals(0L, restored.suspendedUntilMillis)

    // Remove follow
    assertTrue(repository.superAdmin.adminRemoveFollow(follower.id, target.id, "Spam").isSuccess)
    assertEquals(0, database.userDao().getFollowersCount(target.id))
  }

  @Test
  fun testAtomicWalletAdjustmentsRefundsAndAnalytics() = runBlocking {
    val user = createRegularUser("Wallet User", 10002030L, coins = 5_000L)

    // Credit 25,000 coins + 1,500 diamonds
    val credited = repository.superAdmin.adjustUserWalletAtomically(
      targetUserId = user.id,
      coinDelta = 25_000L,
      diamondDelta = 1_500L,
      reason = "Campaign reward"
    ).getOrThrow()
    assertEquals(30_000L, credited.balance)
    assertEquals(1_500L, credited.diamondBalance)

    val txs = database.walletDao().observeTransactions(user.id).first()
    val creditTx = txs.firstOrNull { it.amount == 25_000L }
    assertNotNull(creditTx)

    // Refund that transaction -> balance drops back to 5,000
    val refundedWallet = repository.superAdmin.refundCoinTransaction(creditTx!!.transactionId, "Duplicate credit").getOrThrow()
    assertEquals(5_000L, refundedWallet.balance)

    // Second refund on same tx must fail
    val doubleRefund = repository.superAdmin.refundCoinTransaction(creditTx.transactionId, "Duplicate attempt")
    assertTrue(doubleRefund.isFailure)

    // Financial summary aggregates real wallet balances
    val analytics = repository.superAdmin.getFinancialAnalyticsSummary()
    assertTrue(analytics.totalCoinsInWallets >= 10_005_000L)
    assertTrue(analytics.totalDiamondsInWallets >= 1_500L)
    assertTrue(analytics.totalCoinTransactions >= 2)
  }

  @Test
  fun testRoomFullControlAndVipOverrides() = runBlocking {
    val hostA = createRegularUser("Host Alpha", 10002040L)
    val hostB = createRegularUser("Host Beta", 10002041L)

    val room = repository.superAdmin.adminCreateRoom(
      title = "Super Official Gala",
      category = RoomCategory.MUSIC,
      seatCount = 8,
      announcement = "Welcome!",
      ownerLivoId = hostA.livoId
    ).getOrThrow()
    assertEquals(hostA.id, room.ownerId)

    // Edit, Lock, Reassign owner
    val edited = repository.superAdmin.adminEditRoom(room.id, "VIP Lounge", RoomCategory.KARAOKE, "Updated notice", "PUBLIC").getOrThrow()
    assertEquals("VIP Lounge", edited.title)
    assertTrue(repository.superAdmin.adminSetRoomLock(room.id, true).isSuccess)
    assertTrue(database.roomDao().getRoomById(room.id)?.isLocked == true)

    assertTrue(repository.superAdmin.adminReassignRoomOwner(room.id, hostB.livoId, "Owner handover").isSuccess)
    assertEquals(hostB.id, database.roomDao().getRoomById(room.id)?.ownerId)

    // Assign & remove room moderator
    assertTrue(repository.superAdmin.adminSetRoomModerator(room.id, hostA.livoId, grant = true, reason = "Co-host").isSuccess)
    val mods = repository.superAdmin.observeRoomModerators(room.id).first()
    assertTrue(mods.any { it.userId == hostA.id })

    // Moderate seat (lock + mute + kick)
    val seatsBefore = database.roomDao().getSeatsForRoom(room.id)
    assertEquals(8, seatsBefore.size)
    database.roomDao().insertOrUpdateSeat(seatsBefore[1].copy(userId = hostA.id, userName = hostA.nickname))
    assertTrue(repository.superAdmin.adminModerateSeat(room.id, 1, lock = true, mute = true, kick = false).isSuccess)
    val lockedSeat = database.roomDao().getSeatsForRoom(room.id).first { it.seatIndex == 1 }
    assertTrue(lockedSeat.isLocked && lockedSeat.isMuted)
    assertTrue(repository.superAdmin.adminModerateSeat(room.id, 1, kick = true).isSuccess)
    val kickedSeat = database.roomDao().getSeatsForRoom(room.id).first { it.seatIndex == 1 }
    assertNull(kickedSeat.userId)

    // Pin & soft-delete room message
    val msg = RoomMessageEntity(id = "msg_admin_1", roomId = room.id, senderId = hostB.id, senderName = hostB.nickname, content = "Hello room")
    database.roomDao().insertRoomMessage(msg)
    assertTrue(repository.superAdmin.adminPinRoomMessage(room.id, msg.id, true).isSuccess)
    assertTrue(database.roomDao().observeMessagesForRoom(room.id).first().first { it.id == msg.id }.isPinned)
    assertTrue(repository.superAdmin.adminDeleteRoomMessage(room.id, msg.id, "Policy").isSuccess)
    assertTrue(database.roomDao().observeMessagesForRoom(room.id).first().first { it.id == msg.id }.isDeleted)

    // Close, reopen, and delete room
    assertTrue(repository.superAdmin.adminCloseOrReopenRoom(room.id, close = true, reason = "Maintenance").isSuccess)
    assertEquals("CLOSED", database.roomDao().getRoomById(room.id)?.status)
    assertTrue(repository.superAdmin.adminCloseOrReopenRoom(room.id, close = false, reason = "Restored").isSuccess)
    assertEquals("ACTIVE", database.roomDao().getRoomById(room.id)?.status)
    assertTrue(repository.superAdmin.adminDeleteRoom(room.id, "Cleanup").isSuccess)
    assertNull(database.roomDao().getRoomById(room.id))

    // VIP 1-7 Direct Override & Tier Toggle
    assertTrue(repository.vip.adminToggleVipTierEnabled(5, enabled = false).isSuccess)
    val tier5Pkgs = database.growthAndBannerDao().getAllVipPackages().filter { it.vipLevel == 5 }
    assertTrue(tier5Pkgs.isNotEmpty() && tier5Pkgs.all { !it.isEnabled })
    val vip6 = repository.vip.adminSetVipLevelOverride(hostA.livoId, vipLevel = 6, durationDays = 30, reason = "Award").getOrThrow()
    assertEquals(6, vip6.vipLevel)
    assertEquals("ACTIVE", vip6.status)
    val revoked = repository.vip.adminSetVipLevelOverride(hostA.livoId, vipLevel = 0, durationDays = 0, reason = "Revoke").getOrThrow()
    assertEquals("REVOKED", revoked.status)
  }

  @Test
  fun testReportsNotificationsSystemSettingsEnforcementAndMonitoring() = runBlocking {
    val badUser = createRegularUser("Abuse User", 10002050L)
    val reporter = createRegularUser("Reporter", 10002051L)
    val report = ReportEntity(
      id = "rep_test_1",
      reporterId = reporter.id,
      reporterName = reporter.nickname,
      targetType = "USER",
      targetId = badUser.id,
      targetName = badUser.nickname,
      reason = "Harassment",
      details = "Harassment report details"
    )
    database.socialDao().insertReport(report)

    // Resolve report + auto-ban user
    val resolved = repository.superAdmin.resolveReport(
      reportId = report.id,
      status = "RESOLVED",
      resolutionNote = "Confirmed harassment",
      banTargetUser = true
    ).getOrThrow()
    assertEquals("RESOLVED", resolved.status)
    assertTrue(database.userDao().getUserById(badUser.id)?.isBanned == true)

    // Broadcast notification to ALL
    val sentCount = repository.superAdmin.broadcastNotification(
      targetMode = "ALL",
      title = "System Update",
      content = "New VIP season starts tonight!"
    ).getOrThrow()
    assertTrue(sentCount >= 2)
    assertTrue(database.socialDao().observeNotifications(reporter.id).first().any { it.title == "System Update" })

    // System Settings update & enforcement across repositories
    val updatedSettings = repository.superAdmin.updateSystemSettings(
      SystemSettingsEntity(
        appName = "Livo",
        maintenanceMode = true,
        maintenanceMessage = "Upgrading voice servers",
        registrationEnabled = false,
        roomCreationEnabled = false,
        globalChatEnabled = false,
        giftSendingEnabled = false,
        vipStoreEnabled = false,
        vipPurchaseEnabled = false,
        promotionalNotice = "Double XP Weekend"
      ),
      reason = "Testing enforcement"
    ).getOrThrow()
    assertTrue(updatedSettings.maintenanceMode)

    // Regular user room creation, chat, and registration blocked when disabled
    repository.switchAccount(reporter.id)
    val regBlocked = repository.multiAuth.registerWithEmailPassword("newuser@livo.test", "Pass1234!")
    assertTrue(regBlocked.isFailure)
    val roomBlocked = runCatching {
      repository.createRoom("Blocked Room", RoomCategory.CHAT, "", "", "Welcome", 8)
    }
    assertTrue(roomBlocked.isFailure)

    // Monitoring snapshot reflects maintenance & banned counts
    repository.switchAccount(superOfficialUser.id)
    val snap = repository.superAdmin.getSystemMonitoringSnapshot()
    assertTrue(snap.maintenanceMode)
    assertFalse(snap.registrationEnabled)
    assertTrue(snap.bannedUsers >= 1)
    assertTrue(snap.totalUsers >= 3)
  }

  @Test
  fun testOfficialPanel20ModulesComposeUiSmoke() = runBlocking {
    val showUi = mutableStateOf(true)
    composeTestRule.setContent {
      MyApplicationTheme {
        if (showUi.value) {
          EnterpriseHubScreen(repository = repository, onBackClick = {})
        }
      }
    }
    composeTestRule.waitForIdle()

    // Level 1 Official banner card removed; 20-Module Control Center displayed
    composeTestRule.onNodeWithText("Level 1 — Official Panel Master Control").assertDoesNotExist()
    composeTestRule.onNodeWithText("Super Official Control Center (20 Modules)").assertIsDisplayed()
    composeTestRule.onNodeWithText("SUPER OFFICIAL ADMIN ID: 10001001").assertIsDisplayed()

    // Navigate into Module 2 (Users), Module 4 (Wallets), Module 16 (App Config), and Module 20 (Monitoring)
    composeTestRule.onNodeWithTag("official_module_2").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Module 2 — User Management").assertIsDisplayed()
    composeTestRule.onNodeWithTag("official_module_back_btn").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("official_module_4").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Module 4 — Wallet Management").assertIsDisplayed()
    composeTestRule.onNodeWithTag("official_module_back_btn").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("official_module_16").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Module 16 — App Configuration").assertIsDisplayed()
    composeTestRule.onNodeWithTag("official_module_back_btn").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("official_module_20").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Module 20 — System Monitoring").assertIsDisplayed()

    showUi.value = false
    composeTestRule.waitForIdle()
    delay(200)
  }
}
