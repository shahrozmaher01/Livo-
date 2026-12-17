package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.audio.VoiceEngine
import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.repository.LivoRepository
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
class EmojiReactionSystemTest {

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
      val official = UserEntity(
        id = "uid_official_master",
        livoId = SUPER_OFFICIAL_ADMIN_LIVO_ID,
        email = "official@livo.app",
        nickname = "Official Master",
        avatarUrl = "",
        role = UserRole.OFFICIAL,
        isVerified = true,
        profileCompleted = true,
        level = 100
      )
      database.userDao().insertUser(official)
      database.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = official.id, balance = 500_000L))
      repository.switchAccount(official.id)
    }
  }

  @After
  fun tearDown() {
    repository.leaveCurrentRoom()
    database.close()
  }

  @Test
  fun testCatalogCategoriesAndRequiredLargeReactions() {
    val requiredTabs = listOf(
      EmojiCategory.RECENT,
      EmojiCategory.FREQUENT,
      EmojiCategory.SMILEYS,
      EmojiCategory.HEARTS,
      EmojiCategory.LOVE,
      EmojiCategory.HANDS,
      EmojiCategory.ANIMALS,
      EmojiCategory.FOOD,
      EmojiCategory.CELEBRATION,
      EmojiCategory.FLOWERS,
      EmojiCategory.SPECIAL,
      EmojiCategory.CUSTOM
    )
    assertEquals(requiredTabs, EmojiCategory.pickerTabs)

    val symbols = LivoEmojiCatalog.builtInEmojis.map { it.symbol }.toSet()
    listOf("❤️", "😂", "😍", "🥰", "👍", "👏", "😘").forEach { sym ->
      val item = LivoEmojiCatalog.findByIdOrSymbol(null, sym)
      assertNotNull("Expected built-in reaction $sym", item)
      assertTrue(item!!.isLargeReactionSupported)
    }
    assertTrue(symbols.contains("🌹"))
    assertTrue(symbols.contains("🥳"))
    assertTrue(symbols.contains("🍓"))
    assertTrue(symbols.contains("🐼"))
  }

  @Test
  fun testSeatedEmojiSendsChatUpdatesRecentFrequentAndSeatAnimation() = runBlocking {
    val host = UserEntity(
      id = "uid_emoji_host",
      livoId = 20002001L,
      email = "host@livo.test",
      nickname = "EmojiHost",
      avatarUrl = "",
      profileCompleted = true,
      level = 20
    )
    database.userDao().insertUser(host)
    database.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = host.id, balance = 10_000L))
    repository.switchAccount(host.id)

    val room = repository.openOrCreateMyRoom(fallbackTitle = "Emoji Room", category = RoomCategory.CHAT).getOrThrow()
    assertTrue(repository.joinRoom(room.id))
    assertTrue(repository.takeSeat(2))

    val heart = LivoEmojiCatalog.findByIdOrSymbol("emoji_heart")!!
    val clap = LivoEmojiCatalog.findByIdOrSymbol("emoji_clap")!!

    val ev1 = repository.emojiEngine.sendBuiltInEmoji(room.id, heart).getOrThrow()
    assertEquals(room.id, ev1.roomId)
    assertEquals(host.id, ev1.userId)
    assertEquals("emoji_heart", ev1.emojiId)
    assertEquals("SEAT_REACTION", ev1.eventType)
    assertEquals(2, ev1.seatIndex)
    assertTrue(ev1.timestamp > 0L)

    // Repeat clap twice so clap leads frequent stats while heart or clap leads recent
    repository.emojiEngine.sendBuiltInEmoji(room.id, clap).getOrThrow()
    val ev3 = repository.emojiEngine.sendBuiltInEmoji(room.id, clap).getOrThrow()

    val messages = database.roomDao().observeMessagesForRoom(room.id).first()
    val emojiMessages = messages.filter { it.messageType == "EMOJI" }
    assertEquals(3, emojiMessages.size)
    assertEquals("emoji_clap", emojiMessages.last().stickerCode)

    val seatReactions = repository.emojiEngine.observeActiveSeatReactions(room.id).first()
    assertEquals(ev3.eventId, seatReactions[2]?.eventId)
    assertEquals("👏", seatReactions[2]?.emojiSymbol)

    val frequent = repository.emojiEngine.observeFrequentEmojiStats(host.id).first()
    assertEquals("emoji_clap", frequent.first().emojiId)
    assertEquals(2, frequent.first().useCount)

    val recent = repository.emojiEngine.observeRecentEmojiStats(host.id).first()
    assertEquals("emoji_clap", recent.first().emojiId)

    // Multi-emoji text message from keyboard
    val multiTextRes = repository.roomEngine.sendRoomChatMessage(
      roomId = room.id,
      content = "Welcome everyone! ❤️😂😍🥰👍👏😘"
    )
    assertTrue(multiTextRes.isSuccess)
    assertEquals("Welcome everyone! ❤️😂😍🥰👍👏😘", multiTextRes.getOrThrow().content)
  }

  @Test
  fun testAudienceReactionDedupeAndExpiryAndCloudSync() = runBlocking {
    val host = UserEntity(
      id = "uid_emoji_host_2",
      livoId = 20002003L,
      email = "host2@livo.test",
      nickname = "RoomOwner",
      avatarUrl = "",
      profileCompleted = true,
      level = 15
    )
    val guest = UserEntity(
      id = "uid_emoji_guest",
      livoId = 20002002L,
      email = "guest@livo.test",
      nickname = "GuestUser",
      avatarUrl = "",
      profileCompleted = true,
      level = 8
    )
    database.userDao().insertUser(host)
    database.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = host.id, balance = 1_000L))
    database.userDao().insertUser(guest)
    database.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = guest.id, balance = 1_000L))

    repository.switchAccount(host.id)
    val room = repository.openOrCreateMyRoom(fallbackTitle = "Audience Reaction Room").getOrThrow()

    repository.switchAccount(guest.id)
    assertTrue(repository.joinRoom(room.id))

    val kiss = LivoEmojiCatalog.findByIdOrSymbol("emoji_kiss")!!
    val audienceEv = repository.emojiEngine.sendBuiltInEmoji(room.id, kiss).getOrThrow()
    assertEquals(-1, audienceEv.seatIndex)
    assertEquals("ROOM_REACTION", audienceEv.eventType)

    val activeAudience = repository.emojiEngine.observeActiveAudienceReactions(room.id).first()
    assertTrue(activeAudience.any { it.eventId == audienceEv.eventId })

    // Duplicate eventId from remote listener must not duplicate active reaction
    repository.emojiEngine.onIncomingCloudEmojiEvent(audienceEv)
    val afterDuplicate = repository.emojiEngine.observeActiveAudienceReactions(room.id).first()
    assertEquals(1, afterDuplicate.count { it.eventId == audienceEv.eventId })

    // Expire cleanly removes it
    repository.emojiEngine.expireReaction(room.id, audienceEv.eventId)
    val afterExpire = repository.emojiEngine.observeActiveAudienceReactions(room.id).first()
    assertFalse(afterExpire.any { it.eventId == audienceEv.eventId })
  }

  @Test
  fun testOfficialAdminCustomEmojiCrudAndVipCoinGating() = runBlocking {
    val custom = CustomEmojiEntity(
      emojiId = "emo_test_crown_gif",
      name = "Golden Party",
      category = "CELEBRATION",
      mediaUrl = "livo-media://asset_demo_gif",
      fallbackUnicode = "👑",
      mimeType = "image/gif",
      isAnimated = true,
      accessType = "PAID",
      coinPrice = 250L,
      minVipLevel = 0,
      isEnabled = true
    )
    repository.managerAssets.saveCustomEmoji(custom).getOrThrow()

    // Edit existing custom emoji
    val edited = custom.copy(name = "Royal Crown Spin", accessType = "VIP", coinPrice = 0L, minVipLevel = 3)
    repository.managerAssets.saveCustomEmoji(edited).getOrThrow()

    val saved = database.emojiDao().getCustomEmojiById("emo_test_crown_gif")
    assertNotNull(saved)
    assertEquals("Royal Crown Spin", saved!!.name)
    assertTrue(saved.isAnimated)
    assertEquals("image/gif", saved.mimeType)
    assertEquals(3, saved.minVipLevel)

    val room = repository.openOrCreateMyRoom(fallbackTitle = "VIP Emoji Room").getOrThrow()
    assertTrue(repository.joinRoom(room.id))

    // VIP level 1 should be blocked
    val blocked = repository.emojiEngine.sendCustomEmoji(room.id, saved, activeVipLevel = 1)
    assertTrue(blocked.isFailure)

    // VIP level 3 succeeds and emits seat/room reaction
    val allowed = repository.emojiEngine.sendCustomEmoji(room.id, saved, activeVipLevel = 3)
    assertTrue(allowed.isSuccess)
    assertEquals("emo_test_crown_gif", allowed.getOrThrow().emojiId)

    // Disable prevents sending
    repository.managerAssets.saveCustomEmoji(saved.copy(isEnabled = false)).getOrThrow()
    val disabledRes = repository.emojiEngine.sendCustomEmoji(room.id, saved.copy(isEnabled = false), activeVipLevel = 5)
    assertTrue(disabledRes.isFailure)

    // Delete custom emoji
    repository.managerAssets.deleteCustomEmoji("emo_test_crown_gif").getOrThrow()
    assertNull(database.emojiDao().getCustomEmojiById("emo_test_crown_gif"))
  }

  @Test
  fun testCuteCharacterCatalogAndLottieAssetFilesExist() {
    assertTrue(LivoEmojiCatalog.cuteAnimatedShowcase.size >= 14)
    val types = LivoEmojiCatalog.cuteAnimatedShowcase.mapNotNull { it.characterType }.toSet()
    assertTrue(EmojiCharacterType.BLOSSOM_CAT_CLAP in types)
    assertTrue(EmojiCharacterType.CRYING_MOUSE in types)
    assertTrue(EmojiCharacterType.DJ_BEAR_HEADPHONES in types)
    assertTrue(EmojiCharacterType.PUPPY_HEART in types)
    assertTrue(EmojiCharacterType.PANDA_WAVE in types)

    val lottieFiles = listOf(
      "emojis/heart_burst.json",
      "emojis/celebration_stars.json",
      "emojis/love_float.json",
      "emojis/laugh_bounce.json",
      "emojis/cry_tears.json"
    )
    lottieFiles.forEach { assetPath ->
      val text = context.assets.open(assetPath).bufferedReader().use { it.readText() }
      assertTrue("Expected valid Lottie layers in $assetPath", text.contains("\"layers\""))
    }
  }

  @Test
  fun testMultiUserDpIsolationSimultaneousPlaybackAndSeatSwapSafety() = runBlocking {
    val userA = UserEntity(
      id = "uid_multi_a",
      livoId = 30001001L,
      email = "usera@livo.test",
      nickname = "UserA",
      avatarUrl = "https://example.com/a.png",
      profileCompleted = true,
      level = 12
    )
    val userB = UserEntity(
      id = "uid_multi_b",
      livoId = 30001002L,
      email = "userb@livo.test",
      nickname = "UserB",
      avatarUrl = "https://example.com/b.png",
      profileCompleted = true,
      level = 14
    )
    database.userDao().insertUser(userA)
    database.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = userA.id, balance = 5_000L))
    database.userDao().insertUser(userB)
    database.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = userB.id, balance = 5_000L))

    repository.switchAccount(userA.id)
    val room = repository.openOrCreateMyRoom(fallbackTitle = "Multi Emoji Room").getOrThrow()
    assertTrue(repository.joinRoom(room.id))
    assertTrue(repository.takeSeat(1))

    repository.switchAccount(userB.id)
    assertTrue(repository.joinRoom(room.id))
    assertTrue(repository.takeSeat(2))

    // User A plays animated heart -> attaches ONLY to User A, User B remains unaffected
    repository.switchAccount(userA.id)
    val heart = LivoEmojiCatalog.findByIdOrSymbol("emoji_heart")!!
    val evA = repository.emojiEngine.sendBuiltInEmoji(room.id, heart).getOrThrow()
    assertEquals("ACTIVE", evA.eventStatus)
    assertTrue(evA.animationUrl.isNotBlank())

    val activeAfterA = repository.emojiEngine.observeActiveUserReactions(room.id).first()
    assertEquals(evA.eventId, activeAfterA[userA.id]?.eventId)
    assertNull(activeAfterA[userB.id])

    // User B simultaneously plays DJ Bear from remote/local -> both stay attached to their own DPs
    val remoteB = RoomEmojiEventEntity(
      eventId = "ee_remote_user_b",
      roomId = room.id,
      userId = userB.id,
      userName = userB.nickname,
      userAvatar = userB.avatarUrl,
      seatIndex = 2,
      emojiId = "cute_dj_bear",
      emojiSymbol = "🎧",
      emojiName = "DJ Bear",
      animationUrl = "asset://emojis/celebration_stars.json",
      eventType = "SEAT_REACTION",
      eventStatus = "ACTIVE",
      timestamp = System.currentTimeMillis(),
      durationMs = 2400L
    )
    repository.emojiEngine.onIncomingCloudEmojiEvent(remoteB)

    val simultaneous = repository.emojiEngine.observeActiveUserReactions(room.id).first()
    assertEquals(2, simultaneous.size)
    assertEquals("emoji_heart", simultaneous[userA.id]?.emojiId)
    assertEquals("cute_dj_bear", simultaneous[userB.id]?.emojiId)

    // User A leaves Seat 1 and User B takes Seat 1 -> User A's animation NEVER attaches to User B
    repository.switchAccount(userA.id)
    assertTrue(repository.roomEngine.leaveSeat(room.id, 1).getOrDefault(false))
    repository.switchAccount(userB.id)
    assertTrue(repository.roomEngine.leaveSeat(room.id, 2).getOrDefault(false))
    assertTrue(repository.takeSeat(1))

    val afterSwap = repository.emojiEngine.observeActiveUserReactions(room.id).first()
    assertEquals("cute_dj_bear", afterSwap[userB.id]?.emojiId)
    assertNotEquals(evA.eventId, afterSwap[userB.id]?.eventId)

    // Disconnect cleanup removes User A's reaction cleanly without touching User B
    repository.emojiEngine.clearUserReactions(room.id, userA.id)
    val afterDisconnectA = repository.emojiEngine.observeActiveUserReactions(room.id).first()
    assertNull(afterDisconnectA[userA.id])
    assertEquals("cute_dj_bear", afterDisconnectA[userB.id]?.emojiId)

    // Inactive/EXPIRED cloud event is ignored
    repository.emojiEngine.onIncomingCloudEmojiEvent(
      remoteB.copy(eventId = "ee_expired_ignored", eventStatus = "EXPIRED")
    )
    val afterIgnoredExpired = repository.emojiEngine.observeActiveUserReactions(room.id).first()
    assertEquals("cute_dj_bear", afterIgnoredExpired[userB.id]?.emojiId)
  }
}
