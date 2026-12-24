package com.example

import android.content.Context
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.audio.VoiceEngine
import com.example.data.local.LivoDatabase
import com.example.data.model.UserEntity
import com.example.data.model.UserLevelProgressEntity
import com.example.data.model.UserRole
import com.example.data.repository.CharmWealthLevelEngine
import com.example.data.repository.LivoRepository
import com.example.ui.components.CharmLevelBadge
import com.example.ui.components.MyLevelShowcaseSheet
import com.example.ui.components.WealthCharmBadgeCatalog
import com.example.ui.components.WealthLevelBadge
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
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
@Config(sdk = [34])
class LivoWealthCharmBadgesTest {

  @get:Rule
  val composeRule = createComposeRule()

  private lateinit var db: LivoDatabase
  private lateinit var repo: LivoRepository
  private lateinit var engine: CharmWealthLevelEngine

  @Before
  fun setUp() {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    db = Room.inMemoryDatabaseBuilder(ctx, LivoDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    repo = LivoRepository(ctx, db, VoiceEngine(ctx))
    engine = repo.charmWealthLevels
  }

  @After
  fun tearDown() {
    // Allow LivoRepository background seed coroutine to settle cleanly without IllegalStateException
  }

  @Test
  fun testAllElevenTiersAndBoundaryLevelsForBothSystems() {
    assertEquals(11, WealthCharmBadgeCatalog.WEALTH_TIERS.size)
    assertEquals(11, WealthCharmBadgeCatalog.CHARM_TIERS.size)

    // Ensure all 22 vector assets are distinct resource IDs
    val wealthResIds = WealthCharmBadgeCatalog.WEALTH_TIERS.map { it.emblemRes }.toSet()
    val charmResIds = WealthCharmBadgeCatalog.CHARM_TIERS.map { it.emblemRes }.toSet()
    assertEquals(11, wealthResIds.size)
    assertEquals(11, charmResIds.size)
    assertTrue((wealthResIds intersect charmResIds).isEmpty())

    val expectedBoundaries = listOf(
      1 to 1, 5 to 1, 9 to 1,
      10 to 2, 15 to 2, 19 to 2,
      20 to 3, 25 to 3, 29 to 3,
      30 to 4, 39 to 4,
      40 to 5, 49 to 5,
      50 to 6, 59 to 6,
      60 to 7, 69 to 7,
      70 to 8, 79 to 8,
      80 to 9, 89 to 9,
      90 to 10, 99 to 10,
      100 to 11
    )
    expectedBoundaries.forEach { (level, expectedTier) ->
      assertEquals("Wealth Lv.$level tier", expectedTier, WealthCharmBadgeCatalog.wealthTierFor(level).tierIndex)
      assertEquals("Charm Lv.$level tier", expectedTier, WealthCharmBadgeCatalog.charmTierFor(level).tierIndex)
    }

    // Verify tier names match spec
    assertEquals("Gold / Bronze", WealthCharmBadgeCatalog.wealthTierFor(1).tierName)
    assertEquals("Pink", WealthCharmBadgeCatalog.wealthTierFor(15).tierName)
    assertEquals("Red / Gold", WealthCharmBadgeCatalog.wealthTierFor(100).tierName)
    assertEquals("Cyan", WealthCharmBadgeCatalog.charmTierFor(1).tierName)
    assertEquals("Green", WealthCharmBadgeCatalog.charmTierFor(15).tierName)
    assertEquals("Purple / Gold", WealthCharmBadgeCatalog.charmTierFor(100).tierName)
  }

  @Test
  fun testDynamicLevelNumbersRenderActualLevelsNotRangeEnd() {
    composeRule.setContent {
      androidx.compose.foundation.layout.Column {
        Row {
          WealthLevelBadge(level = 5)
          WealthLevelBadge(level = 15)
          WealthLevelBadge(level = 25)
          WealthLevelBadge(level = 99)
        }
        Row {
          WealthLevelBadge(level = 100)
          CharmLevelBadge(level = 7)
          CharmLevelBadge(level = 18)
          CharmLevelBadge(level = 92)
        }
      }
    }
    listOf("5", "15", "25", "99", "100", "7", "18", "92").forEach { num ->
      composeRule.onNodeWithText(num).assertIsDisplayed()
    }
    composeRule.onNodeWithContentDescription("Wealth Level 5 (Gold / Bronze)").assertIsDisplayed()
    composeRule.onNodeWithContentDescription("Wealth Level 15 (Pink)").assertIsDisplayed()
    composeRule.onNodeWithContentDescription("Wealth Level 25 (Blue / Purple)").assertIsDisplayed()
    composeRule.onNodeWithContentDescription("Wealth Level 100 (Red / Gold)").assertIsDisplayed()
    composeRule.onNodeWithContentDescription("Charm Level 7 (Cyan)").assertIsDisplayed()
    composeRule.onNodeWithContentDescription("Charm Level 18 (Green)").assertIsDisplayed()
    composeRule.onNodeWithContentDescription("Charm Level 92 (Orange / Gold)").assertIsDisplayed()
  }

  @Test
  fun testIndependentWealthAndCharmProgressionAndAntiTamper() = runBlocking {
    val sender = UserEntity(
      id = "uid_sender",
      livoId = 500001L,
      email = "sender@livo.app",
      nickname = "Sender",
      avatarUrl = "",
      role = UserRole.USER
    )
    val receiver = UserEntity(
      id = "uid_receiver",
      livoId = 500002L,
      email = "receiver@livo.app",
      nickname = "Receiver",
      avatarUrl = "",
      role = UserRole.USER
    )
    db.userDao().insertUser(sender)
    db.userDao().insertUser(receiver)
    engine.ensureSeeded()

    // Regular user cannot manually adjust levels/points
    assertTrue(engine.adminAdjustPoints(sender.id, "WEALTH", 999999L, "cheat").isFailure)
    assertTrue(
      engine.applyPointsToUser(sender, "WEALTH", -50L, "GIFT_SENT", "ref_neg", "bad", sender.id).isFailure
    )

    // Gift of 5000 coins upgrades ONLY sender Wealth and ONLY receiver Charm
    engine.recordValidGiftProgression(sender, receiver, 5000L, "tx_1", "COMPLETED")
    val map = engine.observeAllProgressMap().first()
    val sProg = map[sender.id]!!
    val rProg = map[receiver.id]!!

    assertEquals(5000L, sProg.wealthPoints)
    assertTrue("Sender wealth level should be > 1", sProg.wealthLevel > 1)
    assertEquals(0L, sProg.charmPoints)
    assertEquals(1, sProg.charmLevel)

    assertEquals(5000L, rProg.charmPoints)
    assertTrue("Receiver charm level should be > 1", rProg.charmLevel > 1)
    assertEquals(0L, rProg.wealthPoints)
    assertEquals(1, rProg.wealthLevel)

    // Verify exact boundary progression up to Lv 100
    val configs = db.platformUpgradeDao().getLevelTierConfigs("WEALTH")
    listOf(1, 9, 10, 19, 20, 99, 100).forEach { lvl ->
      val req = configs.first { it.level == lvl }.requiredPoints
      assertEquals("EXP $req should resolve to Lv.$lvl", lvl, engine.calculateLevelFromExp(req, configs))
    }
  }

  @Test
  fun testMyLevelShowcaseSheetSwitchesWealthAndCharmTabs() {
    val progress = UserLevelProgressEntity(
      userId = "uid_showcase",
      wealthLevel = 15,
      wealthPoints = 8200L,
      charmLevel = 25,
      charmPoints = 19500L
    )
    composeRule.setContent {
      MaterialTheme {
        MyLevelShowcaseSheet(
          levelProgress = progress,
          repository = repo,
          onDismiss = {}
        )
      }
    }
    composeRule.waitForIdle()
    // Wealth tab active by default
    composeRule.onNodeWithTag("my_level_showcase_sheet").assertIsDisplayed()
    composeRule.onNodeWithTag("wealth_tier_table").assertExists()
    composeRule.onNodeWithText("Lv.15 / 100").assertIsDisplayed()

    // Switch to Charm tab and verify independent level 25
    composeRule.onNodeWithTag("my_level_tab_charm").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("charm_tier_table").assertExists()
    composeRule.onNodeWithText("Lv.25 / 100").assertIsDisplayed()
  }
}
