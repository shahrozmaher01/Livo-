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
import com.example.data.repository.LivoRepository
import com.example.ui.components.UserProfileSheet
import com.example.ui.screens.admin.AssistantOfficialPanelScreen
import com.example.ui.screens.profile.ProfileScreen
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class LivoPanelAndProfileRulesTest {

  @get:Rule
  val composeRule = createComposeRule()

  private lateinit var ctx: Context

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
  }

  private fun actorWithRole(id: String, livoId: Long, role: UserRole): UserEntity {
    return UserEntity(
      id = id,
      livoId = livoId,
      email = "$id@livo.app",
      nickname = role.displayName,
      avatarUrl = "",
      role = role
    )
  }

  @Test
  fun testStrict30DayDurationPolicyForRestrictedRoles() {
    val restrictedActors = listOf(
      actorWithRole("mgr", 100010L, UserRole.MANAGER),
      actorWithRole("ao", 100011L, UserRole.ASSISTANT_OFFICIAL),
      actorWithRole("sa", 100012L, UserRole.SUPER_ADMIN),
      actorWithRole("bd", 100013L, UserRole.BD)
    )
    val allowedDays = listOf(1, 3, 7, 15, 30)
    val blockedDays = listOf(0, -1, 31, 90, 180, 365)

    restrictedActors.forEach { actor ->
      assertTrue("${actor.role} must be restricted", PanelDurationPolicy.isRestrictedSender(actor))
      allowedDays.forEach { d ->
        assertTrue("${actor.role} should allow $d days", PanelDurationPolicy.validateDuration(actor, null, d).isSuccess)
      }
      blockedDays.forEach { d ->
        assertTrue("${actor.role} must reject $d days", PanelDurationPolicy.validateDuration(actor, null, d).isFailure)
      }
    }

    val official = actorWithRole("official", SUPER_OFFICIAL_ADMIN_LIVO_ID, UserRole.OFFICIAL)
    assertTrue(PanelDurationPolicy.isOfficialAuthority(official))
    assertTrue(PanelDurationPolicy.validateDuration(official, null, -1).isSuccess)
    assertTrue(PanelDurationPolicy.validateDuration(official, null, 90).isSuccess)
    assertTrue(PanelDurationPolicy.validateDuration(official, null, 365).isSuccess)

    assertEquals(listOf(1, 3, 7, 15, 30), PanelDurationPolicy.allowedDurationOptions(false).map { it.first })
    assertTrue(PanelDurationPolicy.allowedDurationOptions(true).any { it.first == -1 })
  }

  @Test
  fun testExtensionPolicyBlocksRestrictedOver30DaysAndPermanent() {
    val now = 1_700_000_000_000L
    val manager = actorWithRole("mgr2", 100020L, UserRole.MANAGER)
    val official = actorWithRole("off2", SUPER_OFFICIAL_ADMIN_LIVO_ID, UserRole.OFFICIAL)

    // Cannot touch Permanent panel
    assertTrue(PanelDurationPolicy.validateExtension(manager, null, -1L, 7, now).isFailure)
    // Cannot push active 20-day panel + 15 days = 35 days (> 30)
    val twentyDaysOut = now + 20L * PanelDurationPolicy.DAY_MILLIS
    assertTrue(PanelDurationPolicy.validateExtension(manager, null, twentyDaysOut, 15, now).isFailure)
    // Can extend active 10-day panel by 15 days = 25 days (<= 30)
    val tenDaysOut = now + 10L * PanelDurationPolicy.DAY_MILLIS
    assertTrue(PanelDurationPolicy.validateExtension(manager, null, tenDaysOut, 15, now).isSuccess)
    // Official retains full authority
    assertTrue(PanelDurationPolicy.validateExtension(official, null, twentyDaysOut, 90, now).isSuccess)
  }

  @Test
  fun testEvaluatePanelExpirationsPreservesRecordAndAccount() {
    runBlocking {
      val db = Room.inMemoryDatabaseBuilder(ctx, LivoDatabase::class.java).allowMainThreadQueries().build()
      val repo = LivoRepository(ctx, db, VoiceEngine(ctx))
      val pastExpiry = System.currentTimeMillis() - 60_000L

      val user = actorWithRole("uid_exp_mgr", 100555L, UserRole.MANAGER)
      db.userDao().insertUser(user)
      db.enterpriseDao().upsertPanel(
        EnterprisePanelEntity(
          panelId = "PNL-EXP-1",
          accountId = "ACC-100555",
          userId = user.id,
          userLivoId = user.livoId,
          userName = user.nickname,
          userAvatar = "",
          panelType = PanelType.MANAGER.name,
          hierarchyLevel = PanelType.MANAGER.hierarchyLevel,
          permissionsCsv = EnterprisePermission.toCsv(EnterprisePermission.defaultCeilingFor(PanelType.MANAGER)),
          status = "ACTIVE",
          expiresAt = pastExpiry
        )
      )

      repo.enterprise.evaluatePanelExpirations()

      val updatedPanel = db.enterpriseDao().getPanelById("PNL-EXP-1")
      assertNotNull("Historical panel record must be preserved", updatedPanel)
      assertEquals("EXPIRED", updatedPanel?.status)

      val updatedUser = db.userDao().getUserById(user.id)
      assertNotNull("User account must never be deleted on panel expiry", updatedUser)
      assertEquals(UserRole.USER, updatedUser?.role)
    }
  }

  @Test
  fun testProfileScreenRemovesTopProfileCard() {
    val db = Room.inMemoryDatabaseBuilder(ctx, LivoDatabase::class.java).allowMainThreadQueries().build()
    val repo = LivoRepository(ctx, db, VoiceEngine(ctx))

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
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("profile_following_stat").assertIsDisplayed()
    composeRule.onNodeWithTag("profile_fans_stat").assertIsDisplayed()
    composeRule.onNodeWithTag("profile_visitors_stat").assertIsDisplayed()
    composeRule.onNodeWithTag("profile_avatar_story_ring").assertDoesNotExist()
  }

  @Test
  fun testUserProfileSheetShowsCardOnlyWhenAllowedByVoiceRoom() {
    val db = Room.inMemoryDatabaseBuilder(ctx, LivoDatabase::class.java).allowMainThreadQueries().build()
    val repo = LivoRepository(ctx, db, VoiceEngine(ctx))
    val targetUser = UserEntity(
      id = "uid_card_holder",
      livoId = 200001L,
      email = "card@livo.app",
      nickname = "Card Holder",
      avatarUrl = "",
      role = UserRole.USER,
      equippedProfileCardId = "card_royal_1"
    )
    runBlocking {
      db.userDao().insertUser(targetUser)
      db.platformUpgradeDao().upsertProfileCard(
        ProfileCardEntity(
          cardId = "card_royal_1",
          name = "Royal Card",
          description = "Test equipped profile card",
          mediaUrl = "https://example.com/card.png"
        )
      )
    }

    composeRule.setContent {
      MaterialTheme {
        UserProfileSheet(
          user = targetUser,
          repository = repo,
          showProfileCard = false,
          onDismiss = {},
          onOpenChat = {}
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("profile_card_plain_root").assertExists()
    composeRule.onNodeWithTag("profile_card_equipped_root").assertDoesNotExist()
  }

  @Test
  fun testAssistantOfficialPanelOpensWithActivePanelAndBlocksUnauthorized() {
    val db = Room.inMemoryDatabaseBuilder(ctx, LivoDatabase::class.java).allowMainThreadQueries().build()
    val repo = LivoRepository(ctx, db, VoiceEngine(ctx))
    val activeAoPanel = EnterprisePanelEntity(
      panelId = "PNL-AO-TEST",
      accountId = "ACC-300001",
      userId = "uid_ao_test",
      userLivoId = 300001L,
      userName = "Assistant Test",
      userAvatar = "",
      panelType = PanelType.ASSISTANT_OFFICIAL.name,
      hierarchyLevel = PanelType.ASSISTANT_OFFICIAL.hierarchyLevel,
      permissionsCsv = EnterprisePermission.toCsv(EnterprisePermission.defaultCeilingFor(PanelType.ASSISTANT_OFFICIAL)),
      status = "ACTIVE",
      expiresAt = System.currentTimeMillis() + 7L * PanelDurationPolicy.DAY_MILLIS
    )

    composeRule.setContent {
      MaterialTheme {
        AssistantOfficialPanelScreen(repository = repo, activePanel = activeAoPanel)
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("assistant_official_panel").assertIsDisplayed()
    composeRule.onNodeWithTag("assistant_panel_tab_dashboard").assertIsDisplayed()
    composeRule.onNodeWithTag("assistant_panel_tab_panels").assertIsDisplayed()
  }

  @Test
  fun testAssistantOfficialPanelBlocksUnauthorizedWithoutPanel() {
    val db = Room.inMemoryDatabaseBuilder(ctx, LivoDatabase::class.java).allowMainThreadQueries().build()
    val repo = LivoRepository(ctx, db, VoiceEngine(ctx))

    composeRule.setContent {
      MaterialTheme {
        AssistantOfficialPanelScreen(repository = repo, activePanel = null)
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("assistant_official_access_denied").assertIsDisplayed()
  }
}
