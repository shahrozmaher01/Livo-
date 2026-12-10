package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.audio.VoiceEngine
import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.screens.profile.ProfileScreen
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.async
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
class VipCpBannerResellerTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var database: LivoDatabase
  private lateinit var voiceEngine: VoiceEngine
  private lateinit var repository: LivoRepository
  private lateinit var officialUser: UserEntity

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
      officialUser = repository.loginWithGoogle(
        email = "shahrozmaher01@gmail.com",
        displayName = "SHAHROZ",
        avatarUrl = null,
        googleSubId = "sub_official_vip_cp"
      )
    }
  }

  @After
  fun tearDown() {
    repository.leaveCurrentRoom()
    database.close()
  }

  private suspend fun createUser(name: String, livoId: Long, role: UserRole = UserRole.USER): UserEntity {
    val user = UserEntity(
      id = "usr_$livoId",
      livoId = livoId,
      email = "${name.lowercase().replace(" ", "_")}@livo.test",
      nickname = name,
      avatarUrl = "",
      role = role
    )
    database.userDao().insertUser(user)
    database.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = user.id, balance = 0L))
    return user
  }

  @Test
  fun testVipPurchaseUpgradeProrationExpiryAndAdminControls() = runBlocking {
    val member = createUser("VIP Member", 30000001L)
    database.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = member.id, balance = 500_000L))
    repository.switchAccount(member.id)

    // Purchase VIP 1 (30d = 50,000 Coins)
    val vip1 = repository.vip.purchaseOrUpgradeVip(1, 30).getOrThrow()
    assertEquals(1, vip1.vipLevel)
    assertEquals("ACTIVE", vip1.status)
    assertEquals(450_000L, database.walletDao().getWallet(member.id)?.balance)

    // Check auto-unlocked & equipped VIP 1 Backpack frame
    val inv = database.growthAndBannerDao().getVipInventory(member.id)
    assertTrue(inv.any { it.itemId == "vip_frame_1" && it.isEquipped })
    assertEquals("vip_frame_1", database.userDao().getUserById(member.id)?.equippedFrameId)

    // Upgrade to VIP 3 (30d = 280,000 Coins) -> receives prorated credit from VIP 1
    val vip3 = repository.vip.purchaseOrUpgradeVip(3, 30).getOrThrow()
    assertEquals(3, vip3.vipLevel)
    val balanceAfterUpgrade = database.walletDao().getWallet(member.id)?.balance ?: 0L
    // Without proration, balance would be 450,000 - 280,000 = 170,000
    assertTrue("Expected prorated upgrade credit", balanceAfterUpgrade > 170_000L)

    // Simulate expiry -> frame resets and VIP status becomes EXPIRED
    database.growthAndBannerDao().upsertUserVip(vip3.copy(expiresAt = System.currentTimeMillis() - 5_000L))
    repository.vip.evaluateExpirations()
    assertEquals(0, repository.vip.getActiveVipLevel(member.id))
    assertEquals("frame_none", database.userDao().getUserById(member.id)?.equippedFrameId)

    // Official Admin assign VIP 7 + price update + audit logs
    repository.switchAccount(officialUser.id)
    val granted = repository.vip.adminAssignOrExtendVip(member.livoId, 7, 30, "Top Supporter Award").getOrThrow()
    assertEquals(7, granted.vipLevel)
    assertEquals(7, repository.vip.getActiveVipLevel(member.id))

    val cfgRes = repository.vip.adminUpdateVipConfig(2, "Sapphire Royal", "VIP2", 24_000L, "Updated VIP 2 perks")
    assertTrue(cfgRes.isSuccess)
    assertEquals(24_000L, database.growthAndBannerDao().getVipLevel(2)?.base30DayCoins)

    val logs = repository.vip.observeAdminLogs().first()
    assertTrue(logs.any { it.action == "ASSIGN_VIP" && it.targetLivoId == member.livoId })
    assertTrue(logs.any { it.action == "EDIT_PRICE_PERKS" })
  }

  @Test
  fun testCpSystemGiftRewardsThresholdsAndLeaderboard() = runBlocking {
    val sender = createUser("Generous Sender", 30000010L)
    val host = createUser("Star Broadcaster", 30000011L)
    database.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = sender.id, balance = 5_000_000L))

    repository.switchAccount(sender.id)
    val levelUpFuture = async { repository.cp.levelUpEvents.first() }

    // Sports Car costs 2,000 Coins -> x3 = 6,000 Coins -> pushes CP from Lv.1 (0) to Lv.3 (threshold 5,000)
    val giftRes = repository.sendGift(receiverId = host.id, giftId = "gift_car", count = 3)
    assertTrue(giftRes.isSuccess)

    val hostCp = database.growthAndBannerDao().getCpProfile(host.id)!!
    assertEquals(6_000L, hostCp.totalCpPoints)
    assertEquals(3, hostCp.cpLevel)

    val lvlEvent = levelUpFuture.await()
    assertEquals(3, lvlEvent.newLevel)
    assertFalse(lvlEvent.isLevel10)

    // Verify CP Leaderboard contains host ranked #1
    val cpRankings = repository.observeRankings(RankingType.CP, RankingPeriod.ALL_TIME).first()
    assertTrue(cpRankings.isNotEmpty())
    assertEquals(host.id, cpRankings.first().entityId)

    // Official pushes host over 2,500,000 CP -> Level 10
    repository.switchAccount(officialUser.id)
    val adj = repository.cp.adminAdjustUserCp(host.livoId, 2_500_000L, "Annual Gala Bonus").getOrThrow()
    assertEquals(10, adj.cpLevel)
  }

  @Test
  fun testBannerManagementPermissionsAndAnalytics() = runBlocking {
    val manager = createUser("Ops Manager", 30000020L, UserRole.MANAGER)

    // Initially Manager cannot create banners
    repository.switchAccount(manager.id)
    val blocked = repository.banners.saveBanner(
      existingId = null,
      title = "Blocked Promo",
      subtitle = "No permission",
      badgeText = "EVENT",
      imageUrl = "",
      primaryColorHex = 0xFF4C1D95L,
      secondaryColorHex = 0xFFDB2777L,
      actionType = "DETAILS",
      targetValue = "Info",
      priorityOrder = 1,
      durationDays = 30,
      isEnabled = true
    )
    assertTrue(blocked.isFailure)

    // Official grants banner permission to Manager
    repository.switchAccount(officialUser.id)
    assertTrue(repository.banners.setManagerBannerPermission(manager.livoId, true).isSuccess)

    // Now Manager creates active banner + tracks click & impression
    repository.switchAccount(manager.id)
    val created = repository.banners.saveBanner(
      existingId = null,
      title = "Weekend Voice Gala",
      subtitle = "Join top rooms",
      badgeText = "GALA",
      imageUrl = "",
      primaryColorHex = 0xFF0F172AL,
      secondaryColorHex = 0xFF0891B2L,
      actionType = "INTERNAL_PAGE",
      targetValue = "rankings",
      priorityOrder = 1,
      durationDays = 14,
      isEnabled = true
    ).getOrThrow()

    repository.banners.recordImpression(created.id)
    repository.banners.recordClick(created.id)
    val visible = repository.banners.observeVisibleBanners().first()
    val fetched = visible.first { it.id == created.id }
    assertEquals(1L, fetched.impressionCount)
    assertEquals(1L, fetched.clickCount)
  }

  @Test
  fun testProfileMyAssignedPanelsAndOfficialPanelRenaming(): Unit = runBlocking {
    val resellerUser = createUser("Panel Holder", 30000030L)
    repository.switchAccount(officialUser.id)
    val resellerPanel = repository.enterprise.createOrAssignPanel(
      targetLivoId = resellerUser.livoId,
      panelType = PanelType.COIN_RESELLER,
      durationDays = 30,
      requestedPermissions = EnterprisePermission.defaultCeilingFor(PanelType.COIN_RESELLER)
    ).getOrThrow()

    val showUi = androidx.compose.runtime.mutableStateOf(true)
    repository.switchAccount(resellerUser.id)

    composeTestRule.setContent {
      MyApplicationTheme {
        if (showUi.value) {
          ProfileScreen(
            repository = repository,
            onOpenWallet = {},
            onOpenBackpack = {},
            onOpenAgency = {},
            onOpenAdminPanel = {},
            onOpenVipCenter = {},
            onOpenCpDetails = {},
            onLogout = {}
          )
        }
      }
    }
    try {
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("my_assigned_panels_section").assertIsDisplayed()
      composeTestRule.onNodeWithText("MY ASSIGNED PANELS").assertIsDisplayed()
      composeTestRule.onNodeWithTag("assigned_panel_item_${resellerPanel.panelId}").assertIsDisplayed()

      // Switch to Official -> sees Official Panel under MY ASSIGNED PANELS (top header portal clutter removed)
      repository.switchAccount(officialUser.id)
      composeTestRule.waitForIdle()
      var tries = 0
      while (composeTestRule.onAllNodes(hasTestTag("assigned_panel_item_PNL-L1-OWNER")).fetchSemanticsNodes().isEmpty() && tries < 30) {
        delay(50)
        composeTestRule.waitForIdle()
        tries++
      }
      composeTestRule.onNodeWithTag("assigned_panel_item_PNL-L1-OWNER").performScrollTo().assertIsDisplayed()
      composeTestRule.onNodeWithText("Official Panel").performScrollTo().assertIsDisplayed()
    } finally {
      showUi.value = false
      composeTestRule.waitForIdle()
      delay(150)
    }
  }
}
