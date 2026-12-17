package com.example

import android.content.Context
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.audio.VoiceEngine
import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import org.robolectric.Shadows
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SuiteACFeaturesTest {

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
      while (!repository.roomsInitialized.value && attempts < 60) {
        delay(25)
        attempts++
      }
    }
  }

  @After
  fun tearDown() {
    runBlocking { repository.leaveCurrentRoomSuspending() }
    Shadows.shadowOf(Looper.getMainLooper()).idle()
    database.close()
  }

  private suspend fun createSeededUser(id: String, livoId: Long, nickname: String, coins: Long = 0L, role: UserRole = UserRole.USER): UserEntity {
    val user = UserEntity(
      id = id,
      livoId = livoId,
      email = "$id@livo.test",
      nickname = nickname,
      avatarUrl = "",
      role = role,
      profileCompleted = true,
      level = 10
    )
    database.userDao().insertUser(user)
    database.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = id, balance = coins))
    return user
  }

  @Test
  fun roomMusicEngine_permissionsQueueRemovalAndVolumeClamping() = runBlocking {
    val owner = createSeededUser("music_owner", 10003001L, "MusicOwner")
    val dj = createSeededUser("music_dj", 10003002L, "MusicDJ")
    val guest = createSeededUser("music_guest", 10003003L, "MusicGuest")
    val admin = createSeededUser("music_admin", SUPER_OFFICIAL_ADMIN_LIVO_ID, "SuperOfficial", role = UserRole.OFFICIAL)

    repository.switchAccount(owner.id)
    val room = repository.createRoom("DJ Stage", RoomCategory.MUSIC, "", "", "Music queue")

    repository.roomMusic.ensureMusicCatalogSeeded()
    val catalog = repository.roomMusic.observeCatalog().first()
    assertTrue("Seeded catalog must have at least 2 tracks", catalog.size >= 2)
    val track1 = catalog[0]
    val track2 = catalog[1]

    // 1. Permission checks: owner & admin yes; guest no until granted
    assertTrue(repository.roomMusic.canControlMusic(room, null, owner))
    assertTrue(repository.roomMusic.canControlMusic(room, null, admin))
    assertFalse(repository.roomMusic.canControlMusic(room, null, dj))
    assertFalse(repository.roomMusic.canControlMusic(room, null, guest))

    // Owner grants DJ music control
    assertTrue(repository.roomMusic.grantMusicControl(room, dj.id).isSuccess)
    val afterGrant = database.roomMusicDao().getMusicState(room.id)
    assertTrue(repository.roomMusic.canControlMusic(room, afterGrant, dj))
    assertFalse(repository.roomMusic.canControlMusic(room, afterGrant, guest))

    // Unauthorized guest cannot play or remove tracks
    repository.switchAccount(guest.id)
    assertTrue(repository.roomMusic.playTrack(room, track1).isFailure)
    assertTrue(repository.roomMusic.removeTrack(room, track1.songId).isFailure)

    // Authorized DJ plays track1 and queues track2
    repository.switchAccount(dj.id)
    assertTrue(repository.roomMusic.playTrack(room, track1).isSuccess)
    assertTrue(repository.roomMusic.addTrackToQueue(room, track2).isSuccess)
    val playingBoth = database.roomMusicDao().getMusicState(room.id)!!
    assertEquals(track1.songId, playingBoth.songId)
    assertEquals("PLAYING", playingBoth.playbackStatus)
    assertEquals(listOf(track1.songId, track2.songId), repository.roomMusic.parseQueueSongIds(playingBoth))

    // Removing currently playing track1 must advance cleanly to track2
    assertTrue(repository.roomMusic.removeTrack(room, track1.songId).isSuccess)
    val afterRemoveActive = database.roomMusicDao().getMusicState(room.id)!!
    assertEquals(track2.songId, afterRemoveActive.songId)
    assertEquals("PLAYING", afterRemoveActive.playbackStatus)
    assertEquals(listOf(track2.songId), repository.roomMusic.parseQueueSongIds(afterRemoveActive))

    // Removing final track2 must transition playback to STOPPED and clear songId
    assertTrue(repository.roomMusic.removeTrack(room, track2.songId).isSuccess)
    val afterRemoveLast = database.roomMusicDao().getMusicState(room.id)!!
    assertEquals("", afterRemoveLast.songId)
    assertEquals("STOPPED", afterRemoveLast.playbackStatus)
    assertTrue(repository.roomMusic.parseQueueSongIds(afterRemoveLast).isEmpty())

    // Volume clamping 0f..1f
    repository.roomMusic.setLocalVolume(1.75f)
    assertEquals(1.0f, repository.roomMusic.localVolume.value, 0.001f)
    repository.roomMusic.setLocalVolume(-0.4f)
    assertEquals(0.0f, repository.roomMusic.localVolume.value, 0.001f)
  }

  @Test
  fun clearAllRoomChat_enforcesOwnerAndDeleteMessagesModeratorRbac() = runBlocking {
    val owner = createSeededUser("clr_owner", 10003101L, "ClearOwner")
    val modWithPerm = createSeededUser("clr_mod_yes", 10003102L, "ModCanDelete")
    val modWithoutPerm = createSeededUser("clr_mod_no", 10003103L, "ModNoDelete")
    val visitor = createSeededUser("clr_visitor", 10003104L, "Visitor")

    repository.switchAccount(owner.id)
    val room = repository.createRoom("Clean Chat Lounge", RoomCategory.CHAT, "", "", "Rules")

    repository.roomEngine.assignRoomMemberRole(
      roomId = room.id,
      targetUserId = modWithPerm.id,
      roomRole = RoomRoleType.MODERATOR,
      permissions = setOf(RoomPermission.DELETE_MESSAGES)
    ).getOrThrow()
    repository.roomEngine.assignRoomMemberRole(
      roomId = room.id,
      targetUserId = modWithoutPerm.id,
      roomRole = RoomRoleType.MODERATOR,
      permissions = setOf(RoomPermission.MUTE_USERS)
    ).getOrThrow()

    // Seed two messages
    repository.switchAccount(visitor.id)
    assertTrue(repository.joinRoom(room.id))
    repository.roomEngine.sendRoomChatMessage(room.id, "Message 1").getOrThrow()
    repository.roomEngine.sendRoomChatMessage(room.id, "Message 2").getOrThrow()
    val visibleBefore = repository.roomEngine.observeVisibleMessages(room.id).first()
    assertTrue(visibleBefore.any { it.content == "Message 1" && it.senderId == visitor.id })
    assertTrue(visibleBefore.any { it.content == "Message 2" && it.senderId == visitor.id })

    // Visitor and moderator without DELETE_MESSAGES must be rejected
    assertTrue("Visitor must not clear all chat", repository.roomEngine.clearAllRoomChat(room.id).isFailure)
    repository.switchAccount(modWithoutPerm.id)
    assertTrue("Moderator lacking DELETE_MESSAGES must be rejected", repository.roomEngine.clearAllRoomChat(room.id).isFailure)

    // Moderator WITH DELETE_MESSAGES succeeds and clears visible messages
    repository.switchAccount(modWithPerm.id)
    assertTrue(repository.roomEngine.clearAllRoomChat(room.id).isSuccess)
    assertTrue(repository.roomEngine.observeVisibleMessages(room.id).first().isEmpty())

    // Owner also succeeds after another message arrives
    repository.switchAccount(visitor.id)
    repository.roomEngine.sendRoomChatMessage(room.id, "Message 3").getOrThrow()
    assertTrue(repository.roomEngine.observeVisibleMessages(room.id).first().any { it.content == "Message 3" })
    repository.switchAccount(owner.id)
    assertTrue(repository.roomEngine.clearAllRoomChat(room.id).isSuccess)
    assertTrue(repository.roomEngine.observeVisibleMessages(room.id).first().isEmpty())
  }

  @Test
  fun giftAllSeated_executesAtomicallyAndRejectsInsufficientTotalBalance() = runBlocking {
    val sender = createSeededUser("gifter_1", 10003201L, "RichGifter", coins = 50L)
    val seat1User = createSeededUser("seated_1", 10003202L, "SingerOne", coins = 0L)
    val seat2User = createSeededUser("seated_2", 10003203L, "SingerTwo", coins = 0L)

    repository.switchAccount(seat1User.id)
    val room = repository.createRoom("Gift Stage", RoomCategory.MUSIC, "", "", "Send gifts!")
    assertTrue(repository.roomEngine.takeSeat(room.id, 0).isSuccess)

    repository.switchAccount(seat2User.id)
    assertTrue(repository.joinRoom(room.id))
    assertTrue(repository.roomEngine.takeSeat(room.id, 1).isSuccess)

    // Rose costs 10 coins; 2 recipients * 3 quantity = 60 coins > 50 available -> must fail atomically
    repository.switchAccount(sender.id)
    assertTrue(repository.joinRoom(room.id))
    val failRes = repository.sendDynamicGiftToRecipients(
      receiverIds = listOf(seat1User.id, seat2User.id),
      giftId = "gift_rose",
      count = 3,
      location = GiftLocation.ROOM,
      idempotencyKey = "idem_all_seated_fail"
    )
    assertTrue("Insufficient balance for multi-recipient gift must fail", failRes.isFailure)
    assertEquals(50L, database.walletDao().getWallet(sender.id)!!.balance)
    assertEquals(0L, database.walletDao().getWallet(seat1User.id)!!.diamondBalance)
    assertEquals(0L, database.walletDao().getWallet(seat2User.id)!!.diamondBalance)

    // 2 recipients * 2 quantity * 10 coins = 40 coins <= 50 available -> succeeds atomically
    val okRes = repository.sendDynamicGiftToRecipients(
      receiverIds = listOf(seat1User.id, seat2User.id),
      giftId = "gift_rose",
      count = 2,
      location = GiftLocation.ROOM,
      idempotencyKey = "idem_all_seated_ok"
    )
    assertTrue("Valid multi-recipient gift must succeed", okRes.isSuccess)
    assertEquals(10L, database.walletDao().getWallet(sender.id)!!.balance)
    assertEquals(20L, database.walletDao().getWallet(seat1User.id)!!.diamondBalance)
    assertEquals(20L, database.walletDao().getWallet(seat2User.id)!!.diamondBalance)
  }

  @Test
  fun officialAiAssetStudio_draftToPublishedAndParentAssetLineagePersist() = runBlocking {
    val official = createSeededUser("studio_official", SUPER_OFFICIAL_ADMIN_LIVO_ID, "StudioAdmin", role = UserRole.OFFICIAL)
    repository.switchAccount(official.id)
    repository.managerAssets.ensureSeeded()

    // 1. Draft CustomFrame with parentAssetId and aiPrompt stays hidden from enabled catalog
    val draftFrame = CustomFrameEntity(
      frameId = "frm_ai_draft_1",
      name = "Celestial Remix",
      description = "AI enhanced halo",
      category = "VIP",
      mediaUrl = "data:image/webp;base64,UklGRh4AAABXRUJQVlA4TBEAAAAvAAAAAAfQ//73v/+BiOh/AAA=",
      coinPrice = 1200L,
      isFree = false,
      isEnabled = false,
      status = "DRAFT",
      parentAssetId = "frm_aurora_crown",
      aiPrompt = "Add golden nebula glow",
      sortOrder = 99
    )
    assertTrue(repository.managerAssets.saveFrame(draftFrame).isSuccess)
    assertTrue(repository.managerAssets.observeAllFrames().first().any { it.frameId == "frm_ai_draft_1" && it.status == "DRAFT" })
    assertFalse("Draft frame must not appear in enabled store catalog",
      repository.managerAssets.observeEnabledFrames().first().any { it.frameId == "frm_ai_draft_1" })

    // 2. Publish the draft -> appears in enabled frames & unified store catalog with parent lineage intact
    val publishedFrame = draftFrame.copy(status = "PUBLISHED", isEnabled = true)
    assertTrue(repository.managerAssets.saveFrame(publishedFrame).isSuccess)
    val enabledFrame = repository.managerAssets.observeEnabledFrames().first().firstOrNull { it.frameId == "frm_ai_draft_1" }
    assertNotNull(enabledFrame)
    assertEquals("PUBLISHED", enabledFrame!!.status)
    assertEquals("frm_aurora_crown", enabledFrame.parentAssetId)
    assertEquals("Add golden nebula glow", enabledFrame.aiPrompt)
    assertTrue(repository.managerAssets.observeUnifiedStoreCatalog().first().any { it.id == "frm_ai_draft_1" })

    // 3. Same Draft -> Published workflow for AI Emoji & Entry Effect
    val draftEmoji = CustomEmojiEntity(
      emojiId = "emo_ai_draft_1",
      name = "Cosmic Cat Wink",
      category = "ANIMALS",
      fallbackUnicode = "🐱",
      accessType = "FREE",
      isEnabled = false,
      status = "DRAFT",
      parentAssetId = "emo_panda_wave",
      aiPrompt = "Cute chubby cosmic cat winking"
    )
    assertTrue(repository.managerAssets.saveCustomEmoji(draftEmoji).isSuccess)
    assertFalse(repository.managerAssets.observeEnabledCustomEmojis().first().any { it.emojiId == "emo_ai_draft_1" })

    assertTrue(repository.managerAssets.saveCustomEmoji(draftEmoji.copy(status = "PUBLISHED", isEnabled = true)).isSuccess)
    val savedEmoji = repository.managerAssets.observeEnabledCustomEmojis().first().first { it.emojiId == "emo_ai_draft_1" }
    assertEquals("PUBLISHED", savedEmoji.status)
    assertEquals("emo_panda_wave", savedEmoji.parentAssetId)
  }
}
