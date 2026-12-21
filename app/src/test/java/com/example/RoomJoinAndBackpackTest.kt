package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.audio.VoiceEngine
import com.example.data.local.LivoDatabase
import com.example.data.model.RoomCategory
import com.example.data.model.UserBadgeAssignmentEntity
import com.example.data.model.UserDecorationOwnershipEntity
import com.example.data.model.VipInventoryEntity
import com.example.data.repository.LivoRepository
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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class RoomJoinAndBackpackTest {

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
    repository.shutdown()
    database.close()
  }

  @Test
  fun joinRoomWithResultValidatesBlankMissingClosedAndAuth() = runBlocking {
    // 1. Blank room ID rejected
    val blankRes = repository.joinRoomWithResult("   ")
    assertTrue(blankRes.isFailure)

    // 2. Unauthenticated user rejected
    val noAuthRes = repository.joinRoomWithResult("room_missing_1")
    assertTrue(noAuthRes.isFailure)

    // 3. Sign in and test missing room
    val user = repository.loginWithGoogle("joiner@livo.test", "Joiner", "")
    val missingRes = repository.joinRoomWithResult("room_does_not_exist")
    assertTrue(missingRes.isFailure)

    // 4. Create room, close it, verify join fails clearly
    val room = repository.createRoom(
      title = "Closed Test Room",
      category = RoomCategory.CHAT,
      coverUrl = "",
      backgroundUrl = "",
      announcement = ""
    )
    assertTrue(room.ownerId == user.id)
    repository.closeRoom(room.id)
    val closedRes = repository.joinRoomWithResult(room.id)
    assertTrue(closedRes.isFailure)
    assertTrue(
      closedRes.exceptionOrNull()?.message?.contains("closed", ignoreCase = true) == true
    )
  }

  @Test
  fun joinRoomWithResultPreventsDuplicatesAndLeaveReleasesSession() = runBlocking {
    val user = repository.loginWithGoogle("host@livo.test", "Host", "")
    val room = repository.createRoom(
      title = "Live Voice Room",
      category = RoomCategory.MUSIC,
      coverUrl = "",
      backgroundUrl = "",
      announcement = ""
    )

    // Join again while already inside the same active room session
    val firstJoin = repository.joinRoomWithResult(room.id)
    assertTrue(firstJoin.isSuccess)
    val duplicateJoin = repository.joinRoomWithResult(room.id)
    assertTrue(duplicateJoin.isSuccess)
    assertEquals(1, database.roomDao().getConnectedParticipantCount(room.id))
    assertEquals(room.id, repository.currentRoom.value?.id)

    // Leave releases session & participant
    repository.leaveCurrentRoomSuspending()
    assertNull(repository.currentRoom.value)
    assertFalse(repository.isUserAlreadyInActiveRoomSession(room.id))
    assertEquals(0, database.roomDao().getConnectedParticipantCount(room.id))
    assertEquals(user.id, repository.currentUser.value?.id)
  }

  @Test
  fun unequipBadgePreservesOwnershipAndReEquipPreservesExactExpiry() = runBlocking {
    val user = repository.loginWithGoogle("collector@livo.test", "Collector", "")
    val now = System.currentTimeMillis()
    val exactExpiry = now + 7L * 86_400_000L + 12_345L

    // Seed owned badge + badge assignment
    database.platformUpgradeDao().upsertUserDecoration(
      UserDecorationOwnershipEntity(
        userId = user.id,
        assetType = "BADGE",
        assetId = "badge_crown",
        assetName = "Crown Badge",
        isEquipped = true,
        assignedBy = "OFFICIAL",
        acquiredAt = now - 1000L,
        expiresAt = exactExpiry
      )
    )
    database.platformUpgradeDao().upsertUserBadgeAssignment(
      UserBadgeAssignmentEntity(
        userId = user.id,
        badgeId = "badge_crown",
        isEquipped = true,
        assignedBy = "OFFICIAL",
        assignedAt = now - 1000L,
        expiresAt = exactExpiry
      )
    )

    // Unequip badge — MUST keep ownership row and assignment row with isEquipped = false
    val unequipRes = repository.managerAssets.toggleEquipBackpackItem(
      assetType = "BADGE",
      assetId = "badge_crown",
      assetName = "Crown Badge",
      equip = false
    )
    assertTrue(unequipRes.isSuccess)
    val ownedAfterUnequip = database.platformUpgradeDao().getUserDecoration(user.id, "BADGE", "badge_crown")
    assertNotNull("Badge ownership must NOT be deleted on unequip", ownedAfterUnequip)
    assertFalse(ownedAfterUnequip!!.isEquipped)

    val badgeAssignAfterUnequip = database.platformUpgradeDao()
      .observeUserBadges(user.id)
      .first()
      .firstOrNull { it.badgeId == "badge_crown" }
    assertNotNull("Badge assignment must NOT be deleted on unequip", badgeAssignAfterUnequip)
    assertFalse(badgeAssignAfterUnequip!!.isEquipped)

    // Re-equip badge — MUST preserve exact expiresAt timestamp without drift
    val reEquipRes = repository.managerAssets.toggleEquipBackpackItem(
      assetType = "BADGE",
      assetId = "badge_crown",
      assetName = "Crown Badge",
      equip = true
    )
    assertTrue(reEquipRes.isSuccess)
    val ownedAfterReEquip = database.platformUpgradeDao().getUserDecoration(user.id, "BADGE", "badge_crown")
    assertTrue(ownedAfterReEquip!!.isEquipped)
    assertEquals(exactExpiry, ownedAfterReEquip.expiresAt)
  }

  @Test
  fun directBadgeAssignmentCanBeToggledWithoutOwnershipRow() = runBlocking {
    val user = repository.loginWithGoogle("direct@livo.test", "Direct", "")
    val futureExpiry = System.currentTimeMillis() + 86_400_000L

    database.platformUpgradeDao().upsertUserBadgeAssignment(
      UserBadgeAssignmentEntity(
        userId = user.id,
        badgeId = "badge_direct_only",
        isEquipped = true,
        assignedBy = "OFFICIAL",
        assignedAt = System.currentTimeMillis(),
        expiresAt = futureExpiry
      )
    )

    val offRes = repository.managerAssets.toggleEquipBackpackItem("BADGE", "badge_direct_only", "Direct Badge", false)
    assertTrue(offRes.isSuccess)
    val afterOff = database.platformUpgradeDao().observeUserBadges(user.id).first().first { it.badgeId == "badge_direct_only" }
    assertFalse(afterOff.isEquipped)

    val onRes = repository.managerAssets.toggleEquipBackpackItem("BADGE", "badge_direct_only", "Direct Badge", true)
    assertTrue(onRes.isSuccess)
    val afterOn = database.platformUpgradeDao().observeUserBadges(user.id).first().first { it.badgeId == "badge_direct_only" }
    assertTrue(afterOn.isEquipped)
  }

  @Test
  fun vipInventoryItemUnequipPreservesItemAndClearsOnlyFrameSlot() = runBlocking {
    val user = repository.loginWithGoogle("vip@livo.test", "VipUser", "")
    val futureExpiry = System.currentTimeMillis() + 30L * 86_400_000L
    database.growthAndBannerDao().upsertVipInventoryItem(
      VipInventoryEntity(
        userId = user.id,
        itemId = "vip_frame_1",
        vipLevel = 1,
        itemName = "VIP 1 Crown Frame",
        itemCategory = "VIP_FRAME",
        previewEmoji = "👑",
        isEquipped = false,
        expiresAt = futureExpiry
      )
    )

    // Equip VIP frame
    val eqRes = repository.vip.equipVipInventoryItem("vip_frame_1")
    assertTrue(eqRes.isSuccess)
    assertEquals("vip_frame_1", database.userDao().getUserById(user.id)?.equippedFrameId)

    // Unequip VIP frame — must remain in inventory with isEquipped = false and clear frame slot
    val unRes = repository.vip.unequipVipInventoryItem("vip_frame_1")
    assertTrue(unRes.isSuccess)
    val item = database.growthAndBannerDao().getVipInventory(user.id).first { it.itemId == "vip_frame_1" }
    assertFalse(item.isEquipped)
    assertNull(database.userDao().getUserById(user.id)?.equippedFrameId)
  }
}
