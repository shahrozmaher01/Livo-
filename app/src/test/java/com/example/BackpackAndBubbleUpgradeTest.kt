package com.example

import android.content.Context
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.sp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.audio.VoiceEngine
import com.example.data.local.LivoDatabase
import com.example.data.model.ChatBubbleEntity
import com.example.data.model.ProfileCardEntity
import com.example.data.model.RoleAssetInventoryEntity
import com.example.data.model.RoleAssetTarget
import com.example.data.model.RoleAssetType
import com.example.data.model.UserDecorationOwnershipEntity
import com.example.data.model.VipInventoryEntity
import com.example.data.repository.LivoRepository
import com.example.ui.components.NinePatchChatBubble
import com.example.ui.components.ProfileCardDecorationOverlay
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class BackpackAndBubbleUpgradeTest {

  @get:Rule
  val composeRule = createComposeRule()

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
  fun newUserHasNoDefaultProfileCardOrFrame() = runBlocking {
    val user = repository.loginWithGoogle("plain_user@livo.test", "Plain User", "")
    assertEquals("", user.equippedProfileCardId)
    assertNull(user.equippedFrameId)

    composeRule.setContent {
      ProfileCardDecorationOverlay(
        card = ProfileCardEntity(cardId = "pc_red", name = "Red Card"),
        showFrame = false
      ) {
        Text("Plain Profile Content")
      }
    }
    composeRule.onNodeWithText("Plain Profile Content").assertExists()
    composeRule.onNodeWithTag("profile_card_decoration_overlay").assertDoesNotExist()
  }

  @Test
  fun profileCardEquipUnequipReplaceAndCoinsUnchanged() = runBlocking {
    val user = repository.loginWithGoogle("card_tester@livo.test", "Card User", "")
    val futureExp = System.currentTimeMillis() + 30L * 86_400_000L
    val initialBalance = database.walletDao().getWallet(user.id)?.balance ?: 0L

    database.platformUpgradeDao().upsertProfileCard(ProfileCardEntity(cardId = "pc_a", name = "Royal Card A", isEnabled = true))
    database.platformUpgradeDao().upsertProfileCard(ProfileCardEntity(cardId = "pc_b", name = "Velvet Card B", isEnabled = true))
    database.platformUpgradeDao().upsertUserDecoration(
      UserDecorationOwnershipEntity(user.id, "PROFILE_CARD", "pc_a", "Royal Card A", isEquipped = false, expiresAt = futureExp)
    )
    database.platformUpgradeDao().upsertUserDecoration(
      UserDecorationOwnershipEntity(user.id, "PROFILE_CARD", "pc_b", "Velvet Card B", isEquipped = false, expiresAt = futureExp)
    )

    // 1. Equip A
    assertTrue(repository.managerAssets.toggleEquipBackpackItem("PROFILE_CARD", "pc_a", "Royal Card A", equip = true).isSuccess)
    assertEquals("pc_a", database.userDao().getUserById(user.id)?.equippedProfileCardId)

    // 2. Unequip A (slot becomes empty, ownership preserved!)
    assertTrue(repository.managerAssets.toggleEquipBackpackItem("PROFILE_CARD", "pc_a", "Royal Card A", equip = false).isSuccess)
    assertEquals("", database.userDao().getUserById(user.id)?.equippedProfileCardId)
    val ownedAAfterUnequip = database.platformUpgradeDao().getUserDecoration(user.id, "PROFILE_CARD", "pc_a")
    assertNotNull(ownedAAfterUnequip)
    assertFalse(ownedAAfterUnequip!!.isEquipped)

    // 3. Equip B
    assertTrue(repository.managerAssets.toggleEquipBackpackItem("PROFILE_CARD", "pc_b", "Velvet Card B", equip = true).isSuccess)
    assertEquals("pc_b", database.userDao().getUserById(user.id)?.equippedProfileCardId)
    assertTrue(database.platformUpgradeDao().getUserDecoration(user.id, "PROFILE_CARD", "pc_b")!!.isEquipped)
    assertFalse(database.platformUpgradeDao().getUserDecoration(user.id, "PROFILE_CARD", "pc_a")!!.isEquipped)

    // 4. Delete B permanently (slot clears, B removed, A stays owned!)
    assertTrue(repository.managerAssets.deleteBackpackItem("PROFILE_CARD", "pc_b").isSuccess)
    assertEquals("", database.userDao().getUserById(user.id)?.equippedProfileCardId)
    assertNull(database.platformUpgradeDao().getUserDecoration(user.id, "PROFILE_CARD", "pc_b"))
    assertNotNull(database.platformUpgradeDao().getUserDecoration(user.id, "PROFILE_CARD", "pc_a"))

    // 5. Coin balance unchanged
    val finalBalance = database.walletDao().getWallet(user.id)?.balance ?: 0L
    assertEquals(initialBalance, finalBalance)
  }

  @Test
  fun crossTableSlotReplacementAndMultiUserIsolationWork() = runBlocking {
    val userA = repository.loginWithGoogle("user_a@livo.test", "User A", "")
    val userB = repository.loginWithGoogle("user_b@livo.test", "User B", "")
    val futureExp = System.currentTimeMillis() + 30L * 86_400_000L

    // Re-login as User A for mutations
    repository.loginWithGoogle("user_a@livo.test", "User A", "")

    // Seed User A with regular frame, role/store frame, and VIP frame
    database.platformUpgradeDao().upsertUserDecoration(
      UserDecorationOwnershipEntity(userA.id, "FRAME", "frm_reg", "Regular Frame", isEquipped = true, expiresAt = futureExp)
    )
    database.roleBasedAssetDao().upsertInventoryItem(
      RoleAssetInventoryEntity(
        inventoryId = "${userA.id}__frm_store",
        userId = userA.id,
        userLivoId = userA.livoId,
        userName = userA.nickname,
        assetId = "frm_store",
        assetName = "Store Frame",
        assetType = RoleAssetType.FRAME,
        targetRole = RoleAssetTarget.STORE.key,
        imageUrl = "",
        animationUrl = "",
        isEquipped = false,
        assignedBy = "STORE",
        assignedByUid = userA.id,
        acquiredAt = System.currentTimeMillis(),
        expiresAt = futureExp,
        status = "ACTIVE"
      )
    )
    database.growthAndBannerDao().upsertVipInventoryItem(
      VipInventoryEntity(userA.id, "vip_frame_1", 1, "VIP 1 Frame", "VIP_FRAME", "👑", isEquipped = true, expiresAt = futureExp)
    )

    // Seed User B with an equipped frame that must remain untouched
    database.platformUpgradeDao().upsertUserDecoration(
      UserDecorationOwnershipEntity(userB.id, "FRAME", "frm_b", "User B Frame", isEquipped = true, expiresAt = futureExp)
    )
    database.userDao().updateUser(database.userDao().getUserById(userB.id)!!.copy(equippedFrameId = "frm_b"))

    // Equip Store role frame on User A -> must clear regular frame AND VIP frame for User A ONLY
    assertTrue(repository.roleAssets.toggleEquipRoleAsset("${userA.id}__frm_store", equip = true).isSuccess)
    assertEquals("frm_store", database.userDao().getUserById(userA.id)?.equippedFrameId)
    assertFalse(database.platformUpgradeDao().getUserDecoration(userA.id, "FRAME", "frm_reg")!!.isEquipped)
    assertFalse(database.growthAndBannerDao().getVipInventory(userA.id).first { it.itemId == "vip_frame_1" }.isEquipped)
    assertTrue(database.roleBasedAssetDao().getInventoryItem("${userA.id}__frm_store")!!.isEquipped)

    // Verify User B is completely unaffected
    assertEquals("frm_b", database.userDao().getUserById(userB.id)?.equippedFrameId)
    assertTrue(database.platformUpgradeDao().getUserDecoration(userB.id, "FRAME", "frm_b")!!.isEquipped)

    // Delete Store role frame from User A -> clears slot and deletes row
    assertTrue(repository.roleAssets.deleteRoleInventoryItem("${userA.id}__frm_store").isSuccess)
    assertNull(database.userDao().getUserById(userA.id)?.equippedFrameId)
    assertNull(database.roleBasedAssetDao().getInventoryItem("${userA.id}__frm_store"))
    assertEquals("frm_b", database.userDao().getUserById(userB.id)?.equippedFrameId)
  }

  @Test
  fun cleanupExpiredDecorationsClearsActiveProfileSlotsWithoutDeletingOwnership() = runBlocking {
    val user = repository.loginWithGoogle("expire_all@livo.test", "Expire User", "")
    val expired = System.currentTimeMillis() - 60_000L

    database.platformUpgradeDao().upsertUserDecoration(
      UserDecorationOwnershipEntity(user.id, "PROFILE_CARD", "pc_exp", "Expired Card", isEquipped = true, expiresAt = expired)
    )
    database.platformUpgradeDao().upsertUserDecoration(
      UserDecorationOwnershipEntity(user.id, "FRAME", "frm_exp", "Expired Frame", isEquipped = true, expiresAt = expired)
    )
    database.platformUpgradeDao().upsertUserDecoration(
      UserDecorationOwnershipEntity(user.id, "BUBBLE", "bub_exp", "Expired Bubble", isEquipped = true, expiresAt = expired)
    )
    database.userDao().updateUser(
      database.userDao().getUserById(user.id)!!.copy(
        equippedProfileCardId = "pc_exp",
        equippedFrameId = "frm_exp",
        chatBubbleId = "bub_exp"
      )
    )

    val cleaned = repository.managerAssets.cleanupExpiredEquippedDecorations(user.id)
    assertTrue(cleaned > 0)

    val updated = database.userDao().getUserById(user.id)!!
    assertEquals("", updated.equippedProfileCardId)
    assertNull(updated.equippedFrameId)
    assertEquals("", updated.chatBubbleId)

    // Ownership records stay intact in Backpack!
    assertNotNull(database.platformUpgradeDao().getUserDecoration(user.id, "PROFILE_CARD", "pc_exp"))
    assertNotNull(database.platformUpgradeDao().getUserDecoration(user.id, "FRAME", "frm_exp"))
    assertNotNull(database.platformUpgradeDao().getUserDecoration(user.id, "BUBBLE", "bub_exp"))
    assertFalse(database.platformUpgradeDao().observeUserDecorations(user.id).first().any { it.isEquipped })
  }

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun chatBubbleAutoResizesMonotonicallyAndDisplaysCompleteText() {
    val bubble = ChatBubbleEntity(bubbleId = "bub_resize", name = "Neon Royal", mediaUrl = "", isEnabled = true)
    val msg5 = "Hi! 😊"
    val msg50 = "Hello Livo voice room friends, enjoying the music! 🎵"
    val msg200 = "This is a medium-long message designed to verify automatic vertical expansion without clipping or ellipsis across emojis 🚀✨ and punctuation: (hello, world!) " + "A".repeat(45)
    val msg500 = "Long chat message test: " + "Lorem ipsum dolor sit amet, consectetur adipiscing elit. 💎 ".repeat(8)
    val msg1000 = "1000PlusCharNoSpaces_" + "X".repeat(1020)

    val layouts = mutableMapOf<String, androidx.compose.ui.text.TextLayoutResult>()

    composeRule.setContent {
      Column(modifier = Modifier.width(260.dp).verticalScroll(rememberScrollState())) {
        listOf(
          "m5" to msg5,
          "m50" to msg50,
          "m200" to msg200,
          "m500" to msg500,
          "m1000" to msg1000
        ).forEach { (tag, text) ->
          BoxWithConstraints(modifier = Modifier.width(260.dp)) {
            NinePatchChatBubble(
              bubble = bubble,
              contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
              modifier = Modifier
                .widthIn(min = 64.dp, max = maxWidth)
                .testTag(tag)
            ) { txtCol ->
              Text(
                text = text,
                color = txtCol,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                softWrap = true,
                onTextLayout = { layouts[tag] = it }
              )
            }
          }
        }
      }
    }

    composeRule.waitForIdle()

    // All full message texts must exist intact without truncation or visual overflow
    listOf("m5" to msg5, "m50" to msg50, "m200" to msg200, "m500" to msg500, "m1000" to msg1000).forEach { (tag, text) ->
      composeRule.onNodeWithText(text, useUnmergedTree = true).assertExists()
      val layout = layouts[tag]
      assertNotNull("Missing TextLayoutResult for $tag", layout)
      assertFalse("$tag must not overflow width", layout!!.didOverflowWidth)
      assertFalse("$tag must not overflow height", layout.didOverflowHeight)
      assertEquals("$tag text must not be ellipsized", text.length, layout.layoutInput.text.length)
    }

    val b5 = composeRule.onNodeWithTag("m5").getUnclippedBoundsInRoot()
    val b50 = composeRule.onNodeWithTag("m50").getUnclippedBoundsInRoot()
    val b200 = composeRule.onNodeWithTag("m200").getUnclippedBoundsInRoot()
    val b500 = composeRule.onNodeWithTag("m500").getUnclippedBoundsInRoot()
    val b1000 = composeRule.onNodeWithTag("m1000").getUnclippedBoundsInRoot()
    val h5 = b5.height
    val h50 = b50.height
    val h200 = b200.height
    val h500 = b500.height
    val h1000 = b1000.height
    val lines = listOf("m5", "m50", "m200", "m500", "m1000").joinToString { "$it=${layouts[it]?.lineCount}L" }

    assertTrue("50-char bubble ($h50, $lines) must be >= 5-char bubble ($h5)", h50 >= h5)
    assertTrue("200-char bubble ($h200, $lines) must be taller than 50-char bubble ($h50)", h200 > h50)
    assertTrue("500-char bubble ($h500, $lines) must be taller than 200-char bubble ($h200)", h500 > h200)
    assertTrue("1000+-char bubble ($h1000, $lines) must be taller than 500-char bubble ($h500)", h1000 > h500)
  }
}
