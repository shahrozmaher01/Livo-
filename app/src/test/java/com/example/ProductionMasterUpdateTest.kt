package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.audio.VoiceEngine
import com.example.data.local.LivoDatabase
import com.example.data.model.CoinWalletEntity
import com.example.data.model.LivoEmojiCatalog
import com.example.data.model.ResellerProfileEntity
import com.example.data.model.RoomCategory
import com.example.data.model.RoomEntity
import com.example.data.model.UserEntity
import com.example.data.model.UserInventoryEntity
import com.example.data.model.UserRole
import com.example.data.model.RoomMemberPermissionEntity
import com.example.data.model.RoomRoleType
import com.example.data.repository.LivoRepository
import com.example.ui.components.AVATAR_FRAME_SCALE_FACTOR
import com.example.ui.components.computeAgeFromDob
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
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProductionMasterUpdateTest {

  private lateinit var context: Context
  private lateinit var database: LivoDatabase
  private lateinit var voiceEngine: VoiceEngine
  private lateinit var repository: LivoRepository

  private lateinit var ownerUser: UserEntity
  private lateinit var adminUser: UserEntity
  private lateinit var memberUser: UserEntity
  private lateinit var resellerUser: UserEntity
  private lateinit var resellerProfile: ResellerProfileEntity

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

      ownerUser = UserEntity(
        id = "uid_pm_owner",
        livoId = 20001001L,
        email = "owner@livo.test",
        nickname = "JUTT",
        avatarUrl = "https://example.com/owner.png",
        role = UserRole.USER,
        profileCompleted = true,
        level = 12
      )
      adminUser = UserEntity(
        id = "uid_pm_admin",
        livoId = 20001002L,
        email = "admin@livo.test",
        nickname = "RoomMod",
        avatarUrl = "",
        role = UserRole.USER,
        profileCompleted = true,
        level = 8
      )
      memberUser = UserEntity(
        id = "uid_pm_member",
        livoId = 20001003L,
        email = "member@livo.test",
        nickname = "GuestOne",
        avatarUrl = "",
        role = UserRole.USER,
        profileCompleted = true,
        level = 3
      )
      resellerUser = UserEntity(
        id = "uid_pm_reseller",
        livoId = 20001004L,
        email = "reseller@livo.test",
        nickname = "OfficialPay",
        avatarUrl = "",
        role = UserRole.USER,
        profileCompleted = true,
        level = 15
      )
      database.userDao().insertUser(ownerUser)
      database.userDao().insertUser(adminUser)
      database.userDao().insertUser(memberUser)
      database.userDao().insertUser(resellerUser)
      database.walletDao().insertOrUpdateWallet(
        CoinWalletEntity(userId = ownerUser.id, balance = 100_000L, diamondBalance = 1_000_000L)
      )
      database.walletDao().insertOrUpdateWallet(
        CoinWalletEntity(userId = memberUser.id, balance = 10_000L, diamondBalance = 600_000L)
      )
      database.walletDao().insertOrUpdateWallet(
        CoinWalletEntity(userId = resellerUser.id, balance = 500_000L, diamondBalance = 0L)
      )

      resellerProfile = ResellerProfileEntity(
        resellerId = "RSL-PM001",
        userId = resellerUser.id,
        userLivoId = resellerUser.livoId,
        name = "FastCash Reseller",
        panelId = "panel_reseller",
        status = "ACTIVE",
        minWithdrawalDiamonds = 50_000L,
        maxWithdrawalDiamonds = 5_000_000L,
        exchangeRatePer10kDiamonds = 0.02,
        currencyCode = "USD"
      )
      database.enterpriseDao().upsertResellerProfile(resellerProfile)
      repository.switchAccount(ownerUser.id)
    }
  }

  @After
  fun tearDown() {
    runBlocking {
      runCatching { repository.leaveCurrentRoomSuspending() }
    }
    repository.shutdown()
    Thread.sleep(80)
    database.close()
  }

  @Test
  fun testComputeAgeFromDobEdgeCases() {
    val today = Calendar.getInstance()
    val yearNow = today.get(Calendar.YEAR)
    val monthNow = today.get(Calendar.MONTH) + 1
    val dayNow = today.get(Calendar.DAY_OF_MONTH)

    val pastDob = String.format("%04d-01-01", yearNow - 25)
    assertEquals(25, computeAgeFromDob(pastDob))

    // Birthday tomorrow -> still 24 years old
    val tomorrow = Calendar.getInstance().apply {
      set(yearNow - 25, today.get(Calendar.MONTH), dayNow)
      add(Calendar.DAY_OF_MONTH, 1)
    }
    val futureBirthdayDob = String.format(
      "%04d-%02d-%02d",
      tomorrow.get(Calendar.YEAR),
      tomorrow.get(Calendar.MONTH) + 1,
      tomorrow.get(Calendar.DAY_OF_MONTH)
    )
    assertEquals(24, computeAgeFromDob(futureBirthdayDob))

    // Under 13 returns null
    val childDob = String.format("%04d-%02d-%02d", yearNow - 10, monthNow, dayNow)
    assertNull(computeAgeFromDob(childDob))

    // Invalid / blank formats return null
    assertNull(computeAgeFromDob(""))
    assertNull(computeAgeFromDob(null))
    assertNull(computeAgeFromDob("not-a-date"))
    assertNull(computeAgeFromDob("1800-01-01"))
    assertNull(computeAgeFromDob("2000-13-45"))
  }

  @Test
  fun testRecordProfileVisitSkipsSelfAndDeduplicatesUniqueVisitor() = runBlocking {
    repository.switchAccount(ownerUser.id)
    repository.recordProfileVisit(ownerUser.id)
    assertEquals(0, database.userDao().getUserById(ownerUser.id)!!.visitorsCount)
    assertTrue(repository.getProfileVisitsPaged(ownerUser.id).isEmpty())

    repository.switchAccount(memberUser.id)
    repository.recordProfileVisit(ownerUser.id)
    val afterFirst = database.userDao().getUserById(ownerUser.id)!!
    assertEquals(1, afterFirst.visitorsCount)
    val visitsFirst = repository.getProfileVisitsPaged(ownerUser.id)
    assertEquals(1, visitsFirst.size)
    val firstTimestamp = visitsFirst.first().visitedAt
    assertEquals(1, visitsFirst.first().visitCount)
    assertEquals(memberUser.nickname, visitsFirst.first().visitorName)

    delay(15)
    repository.recordProfileVisit(ownerUser.id)
    val afterSecond = database.userDao().getUserById(ownerUser.id)!!
    assertEquals("Repeat visit by same user must NOT increment unique visitorsCount", 1, afterSecond.visitorsCount)
    val visitsSecond = repository.getProfileVisitsPaged(ownerUser.id)
    assertEquals(1, visitsSecond.size)
    assertEquals(2, visitsSecond.first().visitCount)
    assertTrue("Repeat visit must update visitedAt timestamp", visitsSecond.first().visitedAt >= firstTimestamp)
  }

  @Test
  fun testToggleFollowBlocksSelfAndMaintainsExactCounts() = runBlocking {
    repository.switchAccount(memberUser.id)
    repository.toggleFollow(memberUser.id)
    assertEquals(0, database.userDao().getFollowingCount(memberUser.id))
    assertEquals(0, database.userDao().getFollowersCount(memberUser.id))

    repository.toggleFollow(ownerUser.id)
    assertEquals(1, database.userDao().getFollowingCount(memberUser.id))
    assertEquals(1, database.userDao().getFollowersCount(ownerUser.id))
    assertEquals(1, database.userDao().getUserById(memberUser.id)!!.followingCount)
    assertEquals(1, database.userDao().getUserById(ownerUser.id)!!.followersCount)

    // Unfollow
    repository.toggleFollow(ownerUser.id)
    assertEquals(0, database.userDao().getFollowingCount(memberUser.id))
    assertEquals(0, database.userDao().getFollowersCount(ownerUser.id))
    assertEquals(0, database.userDao().getUserById(memberUser.id)!!.followingCount)
    assertEquals(0, database.userDao().getUserById(ownerUser.id)!!.followersCount)
  }

  @Test
  fun testEquipFrameNoneClearsStateWithoutDeletingOwnership() = runBlocking {
    repository.switchAccount(ownerUser.id)
    database.socialDao().insertInventoryItem(
      UserInventoryEntity(
        userId = ownerUser.id,
        itemId = "frame_royal_gold",
        itemType = "FRAME",
        itemName = "Royal Gold",
        isEquipped = true
      )
    )
    val withFrame = ownerUser.copy(
      equippedFrameId = "frame_royal_gold",
      activeFrameUrl = "https://example.com/frame.png"
    )
    database.userDao().updateUser(withFrame)
    repository.switchAccount(ownerUser.id)

    repository.equipFrame("frame_none")
    val afterUnequip = database.userDao().getUserById(ownerUser.id)!!
    assertNull(afterUnequip.equippedFrameId)
    assertEquals("", afterUnequip.activeFrameUrl)

    val inventory = repository.observeUserInventory(ownerUser.id).first()
    assertEquals("Ownership must remain after unequip", 1, inventory.size)
    assertFalse(inventory.first().isEquipped)
  }

  @Test
  fun testResellerWithdrawalProofRequiredAndSingleRefundGuard() = runBlocking {
    // 1. Submit withdrawal by memberUser -> holds diamonds & masks account
    repository.switchAccount(memberUser.id)
    val submitRes = repository.submitResellerDiamondWithdrawal(
      resellerId = resellerProfile.resellerId,
      diamondsAmount = 100_000L,
      paymentMethod = "JazzCash",
      accountDetails = "03001234567",
      accountHolderName = "Ali Raza"
    )
    assertTrue("Withdrawal should succeed: ${submitRes.exceptionOrNull()}", submitRes.isSuccess)
    val req = submitRes.getOrThrow()
    assertEquals("Ali Raza", req.accountHolderName)
    assertEquals("****4567", req.maskedAccountDetails)
    assertFalse(req.diamondRefunded)
    assertEquals(500_000L, database.walletDao().getWallet(memberUser.id)!!.diamondBalance)

    // 2. Reseller CANNOT mark PAID/COMPLETED without proof screenshot URL
    repository.switchAccount(resellerUser.id)
    val blockedPaid = repository.updateResellerWithdrawalStatus(
      requestId = req.requestId,
      newStatus = "PAID",
      note = "Trying without proof"
    )
    assertTrue("PAID without proof must fail", blockedPaid.isFailure)

    // 3. Reseller CAN mark PAID with proof URL + transactionId
    val paidRes = repository.updateResellerWithdrawalStatus(
      requestId = req.requestId,
      newStatus = "PAID",
      note = "Transferred",
      paymentProofUrl = "data:image/jpeg;base64,abc123",
      paymentTransactionId = "JC-998877"
    )
    assertTrue("PAID with proof must succeed: ${paidRes.exceptionOrNull()}", paidRes.isSuccess)
    val completed = database.walletDao().getPayoutRequestById(req.requestId)!!
    assertEquals("COMPLETED", completed.status)
    assertEquals("data:image/jpeg;base64,abc123", completed.paymentProofUrl)
    assertEquals("JC-998877", completed.paymentTransactionId)

    // 4. Submit second withdrawal and reject -> refunds ONCE and guards against double-refund
    repository.switchAccount(memberUser.id)
    val secondReq = repository.submitResellerDiamondWithdrawal(
      resellerId = resellerProfile.resellerId,
      diamondsAmount = 100_000L,
      paymentMethod = "EasyPaisa",
      accountDetails = "03129876543",
      accountHolderName = "Ali Raza"
    ).getOrThrow()
    assertEquals(400_000L, database.walletDao().getWallet(memberUser.id)!!.diamondBalance)

    repository.switchAccount(resellerUser.id)
    val rejectRes = repository.updateResellerWithdrawalStatus(
      requestId = secondReq.requestId,
      newStatus = "REJECTED",
      note = "Account mismatch"
    )
    assertTrue(rejectRes.isSuccess)
    assertEquals(500_000L, database.walletDao().getWallet(memberUser.id)!!.diamondBalance)
    assertTrue(database.walletDao().getPayoutRequestById(secondReq.requestId)!!.diamondRefunded)

    // Second rejection attempt must be rejected because request is finalized
    val doubleReject = repository.updateResellerWithdrawalStatus(
      requestId = secondReq.requestId,
      newStatus = "REJECTED",
      note = "Retry"
    )
    assertTrue(doubleReject.isFailure)
    assertEquals("Diamonds must never be refunded twice", 500_000L, database.walletDao().getWallet(memberUser.id)!!.diamondBalance)
  }

  @Test
  fun testGreedyCatStartNotificationDeduplication() = runBlocking {
    val room = RoomEntity(
      id = "room_gc_dedup",
      roomNumber = 880011L,
      title = "Greedy Room",
      ownerId = ownerUser.id,
      ownerLivoId = ownerUser.livoId,
      ownerName = ownerUser.nickname,
      ownerAvatar = ownerUser.avatarUrl,
      coverUrl = "",
      backgroundUrl = "",
      category = RoomCategory.GAMING,
      isActive = true,
      status = "ACTIVE"
    )
    database.roomDao().insertRoom(room)
    repository.switchAccount(ownerUser.id)

    val first = repository.greedyCat.notifyGreedyCatStarted(room.id, "session_abc")
    val duplicate = repository.greedyCat.notifyGreedyCatStarted(room.id, "session_abc")
    assertTrue(first)
    assertFalse("Duplicate Greedy Cat start notification must be suppressed", duplicate)

    val messages = database.roomDao().observeMessagesForRoom(room.id).first()
    val systemMsgs = messages.filter { it.messageType == "SYSTEM" && it.content.contains("started Greedy Cat!") }
    assertEquals(1, systemMsgs.size)
    assertEquals("🐱 JUTT started Greedy Cat!", systemMsgs.first().content)
  }

  @Test
  fun testRoomMusicAllowsNonOwnerParticipantsInActiveRoom() {
    val activeRoom = RoomEntity(
      id = "room_music_open",
      roomNumber = 880022L,
      title = "Open Music",
      ownerId = ownerUser.id,
      ownerLivoId = ownerUser.livoId,
      ownerName = ownerUser.nickname,
      ownerAvatar = "",
      coverUrl = "",
      backgroundUrl = "",
      category = RoomCategory.MUSIC,
      isActive = true,
      status = "ACTIVE"
    )
    val closedRoom = activeRoom.copy(isActive = false, status = "CLOSED")

    assertTrue(repository.roomMusic.canControlMusic(activeRoom, null, memberUser))
    assertTrue(repository.roomMusic.canControlMusic(activeRoom, null, ownerUser))
    assertFalse(repository.roomMusic.canControlMusic(closedRoom, null, memberUser))
    assertFalse(repository.roomMusic.canControlMusic(activeRoom, null, memberUser.copy(isBanned = true)))
  }

  @Test
  fun testRoomAdminBlockedFromOwnerOnlySettingsWhileOwnerAllowed() = runBlocking {
    val room = RoomEntity(
      id = "room_perm_check",
      roomNumber = 880033L,
      title = "Owner Room",
      ownerId = ownerUser.id,
      ownerLivoId = ownerUser.livoId,
      ownerName = ownerUser.nickname,
      ownerAvatar = "",
      coverUrl = "",
      backgroundUrl = "",
      category = RoomCategory.CHAT,
      seatCount = 8,
      isActive = true,
      status = "ACTIVE"
    )
    database.roomDao().insertRoom(room)
    database.roomAdvancedDao().upsertMemberPermission(
      RoomMemberPermissionEntity(
        roomId = room.id,
        userId = adminUser.id,
        userLivoId = adminUser.livoId,
        userName = adminUser.nickname,
        roomRole = RoomRoleType.ADMIN.name,
        assignedById = ownerUser.id
      )
    )

    // Room Admin is BLOCKED from seat layout & room customization
    repository.switchAccount(adminUser.id)
    assertTrue(repository.roomEngine.setSeatLayout(room.id, 12).isFailure)
    assertTrue(
      repository.roomEngine.updateRoomCustomization(roomId = room.id, title = "Hijacked").isFailure
    )

    // Owner is ALLOWED
    repository.switchAccount(ownerUser.id)
    assertTrue(repository.roomEngine.setSeatLayout(room.id, 12).isSuccess)
    val updated = repository.roomEngine.updateRoomCustomization(roomId = room.id, title = "Updated Title")
    assertTrue(updated.isSuccess)
    assertEquals("Updated Title", updated.getOrThrow().title)
  }

  @Test
  fun testEmojiEventDoesNotInsertEmojiChatMessage() = runBlocking {
    val room = RoomEntity(
      id = "room_emoji_clean",
      roomNumber = 880044L,
      title = "Emoji Clean Room",
      ownerId = ownerUser.id,
      ownerLivoId = ownerUser.livoId,
      ownerName = ownerUser.nickname,
      ownerAvatar = "",
      coverUrl = "",
      backgroundUrl = "",
      category = RoomCategory.CHAT,
      isActive = true,
      status = "ACTIVE"
    )
    database.roomDao().insertRoom(room)
    repository.switchAccount(ownerUser.id)

    val sampleEmoji = LivoEmojiCatalog.cuteAnimatedShowcase.first()
    val res = repository.emojiEngine.sendBuiltInEmoji(room.id, sampleEmoji)
    assertTrue(res.isSuccess)
    assertNotNull(res.getOrThrow().eventId)

    val messages = database.roomDao().observeMessagesForRoom(room.id).first()
    assertTrue(
      "Played emojis must never insert EMOJI chat bubbles",
      messages.none { it.messageType.equals("EMOJI", ignoreCase = true) }
    )
  }

  @Test
  fun testAvatarFrameScaleFactorInExpectedRange() {
    assertTrue(
      "AVATAR_FRAME_SCALE_FACTOR ($AVATAR_FRAME_SCALE_FACTOR) must be in [1.95f, 2.0f]",
      AVATAR_FRAME_SCALE_FACTOR in 1.95f..2.0f
    )
  }
}
