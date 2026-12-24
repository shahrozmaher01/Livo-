package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.audio.VoiceEngine
import com.example.data.local.LivoDatabase
import com.example.data.repository.LivoRepository
import com.example.ui.navigation.BottomTab
import com.example.ui.navigation.MainTabContainer
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class BottomNavigationTest {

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
  fun bottomNavigationContainsOnlyFourTabsAndDefaultsToHome() = runBlocking {
    assertEquals(listOf(BottomTab.HOME, BottomTab.MOMENT, BottomTab.CHAT, BottomTab.ME), BottomTab.values().toList())
    val showUi = androidx.compose.runtime.mutableStateOf(true)

    composeTestRule.setContent {
      MyApplicationTheme {
        if (showUi.value) {
          MainTabContainer(
            repository = repository,
            onOpenRoom = {},
            onOpenSearch = {},
            onOpenWallet = {},
            onOpenRankings = {},
            onOpenNotifications = {},
            onOpenEvents = {},
            onOpenAgency = {},
            onOpenBackpack = {},
            onOpenAdminPanel = {},
            onOpenVipCenter = {},
            onOpenCpDetails = {},
            onOpenUserProfile = {},
            onOpenChat = {},
            onLogout = {}
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Home").assertIsDisplayed()
    composeTestRule.onAllNodesWithText("MILO").onFirst().assertIsDisplayed()
    composeTestRule.onNodeWithText("Chat").assertIsDisplayed()
    composeTestRule.onNodeWithText("Me").assertIsDisplayed()
    composeTestRule.onNodeWithText("Explore").assertDoesNotExist()

    // Switch across remaining tabs cleanly
    composeTestRule.onNodeWithText("Chat").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Me").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Home").performClick()
    composeTestRule.waitForIdle()

    showUi.value = false
    composeTestRule.waitForIdle()
    delay(100)
  }
}
