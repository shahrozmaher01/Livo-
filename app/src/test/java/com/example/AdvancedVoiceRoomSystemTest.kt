package com.example

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.audio.VoiceAudioConfig
import com.example.data.audio.VoiceEngine
import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.screens.room.VoiceRoomScreen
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
class AdvancedVoiceRoomSystemTest {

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

  private suspend fun seatAt(roomId: String, index: Int): RoomSeatEntity? =
    database.roomDao().getSeatsForRoom(roomId).find { it.seatIndex == index }

  @Test
  fun seatLayoutsAndAllTwelveSeatActionsEnforceRbacAndPersistInDatabase() = runBlocking {
    val owner = repository.loginWithGoogle("owner@livo.test", "RoomOwner", "")
    val room = repository.createRoom(
      title = "Sherry",
      category = RoomCategory.MUSIC,
      coverUrl = "",
      backgroundUrl = "",
      announcement = "Welcome speakers"
    )

    // Switch layout 8 -> 12 -> 16 -> 20 -> 8
    assertEquals(8, database.roomDao().getSeatsForRoom(room.id).size)
    assertTrue(repository.roomEngine.setSeatLayout(room.id, 12).isSuccess)
    assertEquals(12, database.roomDao().getSeatsForRoom(room.id).size)
    assertTrue(repository.roomEngine.setSeatLayout(room.id, 16).isSuccess)
    assertEquals(16, database.roomDao().getSeatsForRoom(room.id).size)
    assertTrue(repository.roomEngine.setSeatLayout(room.id, 20).isSuccess)
    assertEquals(20, database.roomDao().getSeatsForRoom(room.id).size)
    assertTrue(repository.roomEngine.setSeatLayout(room.id, 8).isSuccess)
    assertEquals(8, database.roomDao().getSeatsForRoom(room.id).size)

    // Non-owner cannot change seat layout
    val guest = repository.loginWithGoogle("guest@livo.test", "SpeakerGuest", "")
    assertTrue(repository.joinRoom(room.id))
    assertTrue(repository.roomEngine.setSeatLayout(room.id, 16).isFailure)

    // 1. Take Seat (#1 -> index 1) & 2. Leave Seat
    assertTrue(repository.roomEngine.takeSeat(room.id, 1).isSuccess)
    assertEquals(guest.id, seatAt(room.id, 1)?.userId)
    assertTrue(repository.roomEngine.leaveSeat(room.id, 1).isSuccess)
    assertNull(seatAt(room.id, 1)?.userId)

    // 3. Invite User to Seat + 4. Reject Invite + 5. Accept Invite
    repository.switchAccount(owner.id)
    val rejectedInv = repository.roomEngine.inviteUserToSeat(room.id, guest.id, preferredSeatIndex = 2).getOrThrow()
    repository.switchAccount(guest.id)
    assertTrue(repository.roomEngine.respondToSeatInvitation(rejectedInv.id, accept = false).isSuccess)
    assertNull(seatAt(room.id, 2)?.userId)

    repository.switchAccount(owner.id)
    val acceptedInv = repository.roomEngine.inviteUserToSeat(room.id, guest.id, preferredSeatIndex = 2).getOrThrow()
    repository.switchAccount(guest.id)
    assertTrue(repository.roomEngine.respondToSeatInvitation(acceptedInv.id, accept = true).isSuccess)
    assertEquals(guest.id, seatAt(room.id, 2)?.userId)

    // 6. Mute Seat & 7. Unmute Seat
    repository.switchAccount(owner.id)
    assertTrue(repository.roomEngine.setSeatMuted(room.id, 2, muted = true).isSuccess)
    assertTrue(seatAt(room.id, 2)!!.isMuted)
    assertTrue(repository.roomEngine.setSeatMuted(room.id, 2, muted = false).isSuccess)
    assertFalse(seatAt(room.id, 2)!!.isMuted)

    // 8. Transfer Seat (2 -> 3)
    assertTrue(repository.roomEngine.transferSeat(room.id, 2, 3).isSuccess)
    assertNull(seatAt(room.id, 2)?.userId)
    assertEquals(guest.id, seatAt(room.id, 3)?.userId)

    // 9. Remove User from Seat to Audience & 10. Return User to Seat
    assertTrue(repository.roomEngine.removeUserFromSeat(room.id, 3).isSuccess)
    assertNull(seatAt(room.id, 3)?.userId)
    assertTrue(repository.roomEngine.returnUserToSeat(room.id, guest.id).isSuccess)
    assertEquals(guest.id, seatAt(room.id, 3)?.userId)

    // Leave seat so we can lock it
    repository.switchAccount(guest.id)
    assertTrue(repository.roomEngine.leaveSeat(room.id, 3).isSuccess)

    // 11. Lock Seat & 12. Unlock Seat
    repository.switchAccount(owner.id)
    assertTrue(repository.roomEngine.setSeatLocked(room.id, 4, locked = true).isSuccess)
    assertTrue(seatAt(room.id, 4)!!.isLocked)

    repository.switchAccount(guest.id)
    assertTrue("Locked seat must reject normal user", repository.roomEngine.takeSeat(room.id, 4).isFailure)

    // Seat request queue flow
    val seatReq = repository.roomEngine.requestSeat(room.id, 5).getOrThrow()
    repository.switchAccount(owner.id)
    assertTrue(repository.roomEngine.setSeatLocked(room.id, 4, locked = false).isSuccess)
    assertFalse(seatAt(room.id, 4)!!.isLocked)
    assertTrue(repository.roomEngine.processSeatRequest(seatReq.id, approve = true).isSuccess)
    assertEquals(guest.id, seatAt(room.id, 5)?.userId)
  }

  @Test
  fun roomAudioControlsMuteAllSpeakersAndPersistAudioSettings() = runBlocking {
    val owner = repository.loginWithGoogle("audio_owner@livo.test", "AudioHost", "")
    val room = repository.createRoom("Audio Lab", RoomCategory.CHAT, "", "", "Test")
    repository.loginWithGoogle("audio_spk@livo.test", "Speaker", "")
    assertTrue(repository.joinRoom(room.id))
    assertTrue(repository.roomEngine.takeSeat(room.id, 1).isSuccess)

    repository.switchAccount(owner.id)
    val mutedCount = repository.roomEngine.setAllSpeakersMuted(room.id, muteAll = true).getOrThrow()
    assertTrue(mutedCount >= 1)
    assertTrue(seatAt(room.id, 1)!!.isMuted)

    val unmutedCount = repository.roomEngine.setAllSpeakersMuted(room.id, muteAll = false).getOrThrow()
    assertTrue(unmutedCount >= 1)
    assertFalse(seatAt(room.id, 1)!!.isMuted)

    val customAudio = VoiceAudioConfig(
      isSpeakerOn = true,
      masterVolume = 72,
      voiceVolume = 85,
      bgmVolume = 40,
      soundEffectsEnabled = true,
      giftSoundEnabled = false,
      joinSoundEnabled = false,
      noiseSuppressionEnabled = false,
      echoCancellationEnabled = true,
      micInputDeviceId = 101,
      audioOutputDeviceId = 202
    )
    repository.roomEngine.saveAudioSettings(customAudio)
    val persisted = database.roomAdvancedDao().getAudioSettings(owner.id)!!
    assertFalse(persisted.noiseSuppressionEnabled)
    assertEquals(72, persisted.masterVolume)
    assertFalse(persisted.giftSoundEnabled)
    assertEquals(101, persisted.micInputDeviceId)
    assertEquals(202, persisted.audioOutputDeviceId)

    voiceEngine.reconnectVoice(room.id)
    assertTrue(voiceEngine.connectionState.value != com.example.data.audio.VoiceConnectionState.DISCONNECTED)
  }

  @Test
  fun roomChatSupportsStickersRepliesMentionsPinDeleteSlowModeAndSeatedOnly() = runBlocking {
    val owner = repository.loginWithGoogle("chat_owner@livo.test", "ChatOwner", "")
    val room = repository.createRoom("Chat Room", RoomCategory.CHAT, "", "", "Chat rules")
    val guest = repository.loginWithGoogle("chat_guest@livo.test", "ChatGuest", "")
    assertTrue(repository.joinRoom(room.id))

    // Normal text + sticker + reply + mention
    val first = repository.roomEngine.sendRoomChatMessage(room.id, "Hello everyone").getOrThrow()
    val sticker = repository.roomEngine.sendRoomChatMessage(
      roomId = room.id,
      content = "🎉 Applause",
      messageType = "STICKER",
      stickerCode = "sticker_clap"
    ).getOrThrow()
    assertEquals("STICKER", sticker.messageType)

    val reply = repository.roomEngine.sendRoomChatMessage(
      roomId = room.id,
      content = "@ChatOwner welcome!",
      replyToMessageId = first.id,
      mentionedUserId = owner.id
    ).getOrThrow()
    assertEquals(first.id, reply.replyToMessageId)
    assertEquals("Hello everyone", reply.replyToPreview)
    assertEquals(owner.id, reply.mentionedUserId)

    // Pin & Soft Delete by Owner
    repository.switchAccount(owner.id)
    assertTrue(repository.roomEngine.togglePinRoomMessage(room.id, reply.id).getOrThrow())
    val pinned = repository.roomEngine.observePinnedMessages(room.id).first()
    assertEquals(1, pinned.size)
    assertTrue(repository.roomEngine.deleteRoomMessage(room.id, first.id).isSuccess)
    val visible = repository.roomEngine.observeVisibleMessages(room.id).first()
    assertFalse(visible.any { it.id == first.id })

    // Enable 10s slow mode + SEATED_ONLY
    assertTrue(
      repository.roomEngine.updateChatControls(
        roomId = room.id,
        isChatEnabled = true,
        slowModeSeconds = 10,
        chatRestriction = "SEATED_ONLY"
      ).isSuccess
    )

    repository.switchAccount(guest.id)
    val seatedFail = repository.roomEngine.sendRoomChatMessage(room.id, "Can I talk?")
    assertTrue("Unseated user must be blocked in SEATED_ONLY mode", seatedFail.isFailure)

    // Take seat -> still hits slow mode because guest just sent 'reply' < 10s ago
    assertTrue(repository.roomEngine.takeSeat(room.id, 1).isSuccess)
    val slowModeFail = repository.roomEngine.sendRoomChatMessage(room.id, "Too fast")
    assertTrue("Slow mode must block rapid chat", slowModeFail.isFailure)

    // Disable chat completely
    repository.switchAccount(owner.id)
    assertTrue(
      repository.roomEngine.updateChatControls(
        roomId = room.id,
        isChatEnabled = false,
        slowModeSeconds = 0,
        chatRestriction = "ALL"
      ).isSuccess
    )
    repository.switchAccount(guest.id)
    assertTrue(repository.roomEngine.sendRoomChatMessage(room.id, "Blocked now").isFailure)
  }

  @Test
  fun privacyModesPasswordGateApprovalFlowAndShareLinkWorkEndToEnd() = runBlocking {
    val owner = repository.loginWithGoogle("priv_owner@livo.test", "PrivateHost", "")
    val room = repository.createRoom("VIP Vault", RoomCategory.KARAOKE, "", "", "Invite only")

    // Share link must carry real room number deep link
    val shareText = repository.roomEngine.buildShareRoomPayload(room)
    assertTrue(shareText.contains("livo://room/${room.roomNumber}"))

    // Set Password protection
    assertTrue(
      repository.roomEngine.updateRoomCustomization(
        roomId = room.id,
        accessType = RoomAccessType.PASSWORD,
        rawPassword = "7788"
      ).isSuccess
    )

    val guest = repository.loginWithGoogle("priv_guest@livo.test", "GateGuest", "")
    val check1 = repository.roomEngine.checkRoomEntryAccess(room.id)
    assertFalse(check1.allowed)
    assertTrue(check1.requiresPassword)

    assertTrue(repository.roomEngine.verifyRoomPassword(room.id, "0000").isFailure)
    assertTrue(repository.roomEngine.verifyRoomPassword(room.id, "7788").isSuccess)
    assertTrue(repository.roomEngine.checkRoomEntryAccess(room.id).allowed)

    // Switch to APPROVED_ONLY for a third user
    repository.switchAccount(owner.id)
    assertTrue(
      repository.roomEngine.updateRoomCustomization(
        roomId = room.id,
        accessType = RoomAccessType.APPROVED_ONLY,
        clearPassword = true
      ).isSuccess
    )
    val applicant = repository.loginWithGoogle("applicant@livo.test", "Applicant", "")
    val checkApp1 = repository.roomEngine.checkRoomEntryAccess(room.id)
    assertFalse(checkApp1.allowed)
    assertTrue(checkApp1.requiresApproval)

    assertTrue(repository.roomEngine.submitJoinRequest(room.id, "Please let me in!").isSuccess)
    repository.switchAccount(owner.id)
    assertTrue(repository.roomEngine.processJoinRequest(room.id, applicant.id, approve = true).isSuccess)

    repository.switchAccount(applicant.id)
    assertTrue(repository.roomEngine.checkRoomEntryAccess(room.id).allowed)
    assertTrue(repository.joinRoom(room.id))

    // Close & Reopen room
    repository.switchAccount(owner.id)
    repository.closeRoom(room.id)
    assertFalse(database.roomDao().getRoomById(room.id)!!.isActive)
    assertTrue(repository.roomEngine.reopenRoom(room.id).isSuccess)
    assertTrue(database.roomDao().getRoomById(room.id)!!.isActive)
  }

  @Test
  fun rbacPermissionsEventsBansAppealsGiftCategoriesAndRealStatisticsWork() = runBlocking {
    val owner = repository.loginWithGoogle("stat_owner@livo.test", "StatOwner", "")
    val mod = repository.loginWithGoogle("stat_mod@livo.test", "ModUser", "")
    val trouble = repository.loginWithGoogle("trouble@livo.test", "Troublemaker", "")

    repository.switchAccount(owner.id)
    val room = repository.createRoom("Galaxy Arena", RoomCategory.GAMING, "", "", "Big event")

    // Verify removed categories (Popular, Love, Premium) are gone and 4 active categories remain
    val expectedCategories = setOf("Luxury", "Special", "Event", "Exclusive")
    assertEquals(expectedCategories, repository.giftCatalog.map { it.category }.toSet())

    // Assign MODERATOR with specific granular permissions
    assertTrue(
      repository.roomEngine.assignRoomMemberRole(
        roomId = room.id,
        targetUserId = mod.id,
        roomRole = RoomRoleType.MODERATOR,
        permissions = setOf(RoomPermission.KICK_USER, RoomPermission.MANAGE_ANNOUNCEMENTS)
      ).isSuccess
    )

    // Mod can schedule event & announcement & kick trouble user, but CANNOT lock seats (not granted)
    repository.switchAccount(mod.id)
    assertTrue(repository.joinRoom(room.id))
    assertTrue("Mod without LOCK_SEAT must be rejected", repository.roomEngine.setSeatLocked(room.id, 2, true).isFailure)

    val event = repository.roomEngine.createRoomEvent(
      roomId = room.id,
      title = "Friday Singing Show",
      description = "Live showcase",
      scheduledAtMillis = System.currentTimeMillis() + 3_600_000L
    ).getOrThrow()
    assertTrue(repository.roomEngine.toggleEventRsvp(event.id).getOrThrow())

    val ann = repository.roomEngine.saveAnnouncement(
      roomId = room.id,
      title = "Rules",
      content = "Be respectful",
      isPinned = true,
      isVisibleToAll = true
    ).getOrThrow()
    assertEquals("Rules", ann.title)

    repository.switchAccount(trouble.id)
    assertTrue(repository.joinRoom(room.id))

    // Mod bans trouble user -> participant removed + ban active
    repository.switchAccount(mod.id)
    assertTrue(repository.roomEngine.restrictUserInRoom(room.id, trouble.id, "BANNED", "Spamming", 60L).isSuccess)
    assertFalse(repository.roomEngine.checkRoomEntryAccess(room.id).let {
      repository.switchAccount(trouble.id)
      repository.roomEngine.checkRoomEntryAccess(room.id).allowed
    })

    // Trouble user submits appeal -> Mod approves -> ban removed
    val appeal = repository.roomEngine.submitRoomAppeal(room.id, "BANNED", "Sorry, won't repeat").getOrThrow()
    repository.switchAccount(mod.id)
    assertTrue(repository.roomEngine.resolveRoomAppeal(appeal.id, approve = true, note = "Second chance").isSuccess)
    repository.switchAccount(trouble.id)
    assertTrue(repository.roomEngine.checkRoomEntryAccess(room.id).allowed)

    // Recharge coins, send a gift & verify RoomStatistics + Filtered Room Rankings
    assertTrue(repository.rechargeCoins(RechargePackage("pkg_test", 2.00, 800000)).isSuccess)
    assertTrue(repository.sendGift(owner.id, "gift_rose", 2).isSuccess)
    val stats = repository.roomEngine.calculateRoomStatistics(room.id)
    assertTrue(stats.totalVisitors >= 2)
    assertTrue(stats.totalGiftsReceivedCoins >= 20L)
    assertEquals(2, stats.totalGiftCount)

    val mostGifted = repository.roomEngine.getFilteredRoomRankings(
      filter = RoomRankingFilter.MOST_GIFTED,
      period = RankingPeriod.DAILY
    )
    assertEquals(1, mostGifted.size)
    assertEquals(room.id, mostGifted.first().entityId)

    // Verify audit logs recorded role assignment, ban, and appeal
    val audits = repository.roomEngine.observeRoomAuditLogs(room.id).first()
    assertTrue(audits.any { it.action == "ROOM_ASSIGN_ROLE" })
    assertTrue(audits.any { it.action == "ROOM_BANNED" })
    assertTrue(audits.any { it.action == "APPEAL_APPROVED" })
  }

  @Test
  @Config(qualifiers = "w360dp-h780dp")
  fun voiceRoomScreenRendersHeaderSeatsAndBottomControlsCleanlyAndUnmountsSafely() = runBlocking {
    val owner = repository.loginWithGoogle("ui_owner@livo.test", "SherryHost", "")
    val room = repository.createRoom(
      title = "Sherry",
      category = RoomCategory.MUSIC,
      coverUrl = "",
      backgroundUrl = "",
      announcement = "Live Jam"
    )
    val showUi = mutableStateOf(true)

    composeTestRule.setContent {
      MyApplicationTheme {
        if (showUi.value) {
          VoiceRoomScreen(
            roomId = room.id,
            repository = repository,
            onLeaveRoom = {},
            onOpenWallet = {},
            onOpenUserProfile = {}
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    var waitTries = 0
    while (!composeTestRule.onAllNodes(androidx.compose.ui.test.hasTestTag("room_mic_button")).fetchSemanticsNodes().isNotEmpty() && waitTries < 20) {
      delay(50)
      composeTestRule.waitForIdle()
      waitTries++
    }

    composeTestRule.onNodeWithTag("room_dp_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("room_more_options_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("room_leave_permanently_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("room_seats_grid").assertIsDisplayed()
    composeTestRule.onNodeWithTag("room_announcement_banner").assertIsDisplayed()
    composeTestRule.onNodeWithTag("room_mic_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("room_chat_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("room_gift_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("room_bottom_more_button").assertDoesNotExist()

    // Unmount active Room Flow collectors before database.close()
    showUi.value = false
    composeTestRule.waitForIdle()
    delay(150)
  }

  @Test
  @Config(qualifiers = "w360dp-h780dp")
  fun privatePasswordRoomShowsGateScreenBeforeJoining() = runBlocking {
    val owner = repository.loginWithGoogle("gate_owner@livo.test", "GateOwner", "")
    val room = repository.createRoom(
      title = "Secret Lounge",
      category = RoomCategory.CHAT,
      coverUrl = "",
      backgroundUrl = "",
      announcement = "Private"
    )
    assertTrue(
      repository.roomEngine.updateRoomCustomization(
        roomId = room.id,
        accessType = RoomAccessType.PASSWORD,
        rawPassword = "1234"
      ).isSuccess
    )

    repository.loginWithGoogle("gate_visitor@livo.test", "Visitor", "")
    val showUi = mutableStateOf(true)

    composeTestRule.setContent {
      MyApplicationTheme {
        if (showUi.value) {
          VoiceRoomScreen(
            roomId = room.id,
            repository = repository,
            onLeaveRoom = {},
            onOpenWallet = {},
            onOpenUserProfile = {}
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    var waitTries = 0
    while (composeTestRule.onAllNodes(androidx.compose.ui.test.hasTestTag("room_password_input")).fetchSemanticsNodes().isEmpty() && waitTries < 20) {
      delay(50)
      composeTestRule.waitForIdle()
      waitTries++
    }

    composeTestRule.onNodeWithTag("room_password_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("room_password_submit").assertIsDisplayed()

    showUi.value = false
    composeTestRule.waitForIdle()
    delay(150)
  }
}
