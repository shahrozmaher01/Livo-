package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.audio.VoiceEngine
import com.example.data.local.LivoDatabase
import com.example.data.model.ChatBubbleEntity
import com.example.data.model.UserDecorationOwnershipEntity
import com.example.data.repository.LivoRepository
import com.example.data.repository.ManagerAssetsEngine
import kotlinx.coroutines.delay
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
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class DecorationsAndMyBubblesTest {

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
    repository.shutdown()
    database.close()
  }

  @Test
  fun removedCategoriesAreAbsentFromDecorationsEnum() {
    val names = ManagerAssetsEngine.OfficialStudioCategory.entries.map { it.name }.toSet()
    assertFalse("ENTRY_BANNER must be removed", "ENTRY_BANNER" in names)
    assertFalse("CARD_DECORATION must be removed", "CARD_DECORATION" in names)
    assertFalse("BANNER must be removed", "BANNER" in names)
    // Core decoration categories remain present
    assertTrue("FRAME" in names)
    assertTrue("ENTRY_EFFECT" in names)
    assertTrue("BUBBLE" in names)
    assertTrue("PROFILE_CARD" in names)
    assertTrue("FLOATING_SCREEN" in names)
    assertTrue("SOUND_WAVE" in names)
    assertTrue("BADGE" in names)
  }

  @Test
  fun bubbleEquipSwitchRemoveAndPersistencePreserveOwnership() = runBlocking {
    val user = repository.loginWithGoogle("bubble_tester@livo.test", "Bubble User", "")
    val futureExp = System.currentTimeMillis() + 30L * 86_400_000L

    val bubbleA = ChatBubbleEntity(bubbleId = "bub_a", name = "Neon Pulse", mediaUrl = "", isEnabled = true)
    val bubbleB = ChatBubbleEntity(bubbleId = "bub_b", name = "Golden Wing", mediaUrl = "", isEnabled = true)
    database.platformUpgradeDao().upsertBubble(bubbleA)
    database.platformUpgradeDao().upsertBubble(bubbleB)

    database.platformUpgradeDao().upsertUserDecoration(
      UserDecorationOwnershipEntity(
        userId = user.id,
        assetType = "BUBBLE",
        assetId = bubbleA.bubbleId,
        assetName = bubbleA.name,
        isEquipped = false,
        expiresAt = futureExp
      )
    )
    database.platformUpgradeDao().upsertUserDecoration(
      UserDecorationOwnershipEntity(
        userId = user.id,
        assetType = "BUBBLE",
        assetId = bubbleB.bubbleId,
        assetName = bubbleB.name,
        isEquipped = false,
        expiresAt = futureExp
      )
    )

    // 1. Equip Bubble A
    assertTrue(repository.managerAssets.toggleEquipBackpackItem("BUBBLE", "bub_a", "Neon Pulse", equip = true).isSuccess)
    assertEquals("bub_a", database.userDao().getUserById(user.id)?.chatBubbleId)

    // 2. Switch to Bubble B (A stays owned, marked unequipped)
    assertTrue(repository.managerAssets.toggleEquipBackpackItem("BUBBLE", "bub_b", "Golden Wing", equip = true).isSuccess)
    assertEquals("bub_b", database.userDao().getUserById(user.id)?.chatBubbleId)
    val ownA = database.platformUpgradeDao().getUserDecoration(user.id, "BUBBLE", "bub_a")
    val ownB = database.platformUpgradeDao().getUserDecoration(user.id, "BUBBLE", "bub_b")
    assertNotNull(ownA)
    assertNotNull(ownB)
    assertFalse(ownA!!.isEquipped)
    assertTrue(ownB!!.isEquipped)

    // 3. Persistence across re-login
    val relogged = repository.loginWithGoogle("bubble_tester@livo.test", "Bubble User", "")
    assertEquals("bub_b", relogged.chatBubbleId)

    // 4. Remove Bubble B -> restores default ("") while keeping ownership intact!
    assertTrue(repository.managerAssets.toggleEquipBackpackItem("BUBBLE", "bub_b", "Golden Wing", equip = false).isSuccess)
    assertEquals("", database.userDao().getUserById(user.id)?.chatBubbleId)
    val ownBAfter = database.platformUpgradeDao().getUserDecoration(user.id, "BUBBLE", "bub_b")
    assertNotNull(ownBAfter)
    assertFalse(ownBAfter!!.isEquipped)
    assertEquals(futureExp, ownBAfter.expiresAt)
  }

  @Test
  fun expiredBubbleCannotBeEquippedAndAutoCleanupClearsActiveUse() = runBlocking {
    val user = repository.loginWithGoogle("expired_bub@livo.test", "Expired User", "")
    val pastExp = System.currentTimeMillis() - 60_000L

    database.platformUpgradeDao().upsertUserDecoration(
      UserDecorationOwnershipEntity(
        userId = user.id,
        assetType = "BUBBLE",
        assetId = "bub_old",
        assetName = "Expired Bubble",
        isEquipped = true,
        expiresAt = pastExp
      )
    )
    val withOld = database.userDao().getUserById(user.id)!!.copy(chatBubbleId = "bub_old")
    database.userDao().updateUser(withOld)

    // Attempt to equip expired bubble -> rejected
    val equipRes = repository.managerAssets.toggleEquipBackpackItem("BUBBLE", "bub_old", "Expired Bubble", equip = true)
    assertTrue(equipRes.isFailure)

    // Auto-cleanup clears active use while keeping ownership record intact
    val cleaned = repository.managerAssets.cleanupExpiredEquippedBubbles(user.id)
    assertTrue(cleaned > 0)
    assertEquals("", database.userDao().getUserById(user.id)?.chatBubbleId)
    val ownedStill = database.platformUpgradeDao().getUserDecoration(user.id, "BUBBLE", "bub_old")
    assertNotNull("Ownership record must be preserved", ownedStill)
    assertFalse(ownedStill!!.isEquipped)
  }
}
