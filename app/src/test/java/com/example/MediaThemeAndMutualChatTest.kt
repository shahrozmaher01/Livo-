package com.example

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.audio.VoiceEngine
import com.example.data.local.LivoDatabase
import com.example.data.media.LivoImagePreset
import com.example.data.media.LivoImageProcessor
import com.example.data.model.CoinWalletEntity
import com.example.data.model.RechargePackage
import com.example.data.model.UserThemePreferencesEntity
import com.example.data.repository.LivoRepository
import com.example.ui.screens.wallet.WalletScreen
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
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class MediaThemeAndMutualChatTest {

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
  fun newUserStartsWithZeroCoinsAndZeroDiamonds() = runBlocking {
    val user = repository.loginWithGoogle("fresh_zero@livo.test", "FreshUser", "")
    val wallet = repository.observeWallet(user.id).first()
    assertNotNull(wallet)
    assertEquals(0L, wallet!!.balance)
    assertEquals(0L, wallet.diamondBalance)
  }

  @Test
  fun mutualFollowStrictlyGatesTextImageAndVoiceChat() = runBlocking {
    val alice = repository.loginWithGoogle("alice_chat@livo.test", "AliceChat", "")
    val bob = repository.loginWithGoogle("bob_chat@livo.test", "BobChat", "")

    // Neither follows the other -> blocked
    repository.switchAccount(alice.id)
    assertFalse(repository.isMutualFriend(bob.id))
    assertTrue(repository.observeMutualFriends().first().isEmpty())
    val noFollowSend = repository.sendPrivateMessage(bob.id, "Hello!")
    assertTrue(noFollowSend.isFailure)

    // One-way follow (Alice -> Bob only) -> still blocked
    repository.toggleFollow(bob.id)
    assertFalse(repository.isMutualFriend(bob.id))
    assertTrue(repository.observeMutualFriends().first().isEmpty())
    val oneWaySend = repository.sendPrivateMessage(bob.id, "One way hello!")
    assertTrue(oneWaySend.isFailure)

    // Bob follows Alice back -> mutual friends -> TEXT, IMAGE, and VOICE succeed
    repository.switchAccount(bob.id)
    repository.toggleFollow(alice.id)
    assertTrue(repository.isMutualFriend(alice.id))
    val bobFriends = repository.observeMutualFriends().first()
    assertEquals(1, bobFriends.size)
    assertEquals(alice.id, bobFriends.first().id)

    assertTrue(repository.sendPrivateMessage(alice.id, "Hey mutual friend!").isSuccess)

    // Create sample image & audio files and send via repository
    val sampleBitmap = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)
    val imgFile = File(context.cacheDir, "test_chat_img.jpg")
    imgFile.outputStream().use { sampleBitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    sampleBitmap.recycle()

    val encodedChatImg = LivoImageProcessor.processUriToBase64(
      context,
      Uri.fromFile(imgFile),
      LivoImagePreset.CHAT_IMAGE
    ).getOrThrow()
    val imgSend = repository.sendPrivateMessage(
      peerUserId = alice.id,
      text = "Check photo",
      mediaType = "IMAGE",
      mediaData = encodedChatImg.dataUri
    )
    assertTrue(imgSend.isSuccess)

    val audioFile = File(context.cacheDir, "test_voice.m4a").apply { writeBytes(ByteArray(128) { 0x1A }) }
    val voiceSend = repository.sendPrivateVoiceMessage(alice.id, audioFile, durationSec = 5)
    assertTrue(voiceSend.isSuccess)

    val messages = repository.observePrivateMessages(alice.id).first()
    assertTrue(messages.any { it.mediaType == "TEXT" && it.content == "Hey mutual friend!" })
    assertTrue(messages.any { it.mediaType == "IMAGE" && it.mediaData.startsWith("data:image/jpeg;base64,") })
    assertTrue(messages.any { it.mediaType == "VOICE" && it.durationSec == 5 && it.mediaData.startsWith("data:audio/mp4;base64,") })

    // Bob unfollows Alice -> immediately removed from mutual friends and future messages blocked
    repository.toggleFollow(alice.id)
    assertFalse(repository.isMutualFriend(alice.id))
    assertTrue(repository.observeMutualFriends().first().isEmpty())
    val afterUnfollowSend = repository.sendPrivateMessage(alice.id, "Should fail now")
    assertTrue(afterUnfollowSend.isFailure)
  }

  @Test
  fun imageProcessorCompressesRespectsLimitsEncodesAudioAndCachesThemeWallpaper() {
    // 1. Test Base64 image compression under preset cap
    val srcBmp = Bitmap.createBitmap(1600, 1200, Bitmap.Config.ARGB_8888)
    val srcFile = File(context.cacheDir, "test_big_source.png")
    srcFile.outputStream().use { srcBmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    srcBmp.recycle()

    val encodedCover = LivoImageProcessor.processUriToBase64(
      context = context,
      uri = Uri.fromFile(srcFile),
      preset = LivoImagePreset.ROOM_COVER
    ).getOrThrow()

    assertTrue(encodedCover.dataUri.startsWith("data:image/jpeg;base64,"))
    assertTrue(encodedCover.base64ByteSize < LivoImagePreset.ROOM_COVER.maxBase64Bytes)
    assertEquals(encodedCover.rawBase64, LivoImageProcessor.extractRawBase64(encodedCover.dataUri))
    assertTrue(LivoImageProcessor.isBase64ImageSource(encodedCover.dataUri))

    // Decode & LruCache fast lookup
    assertNull(LivoImageProcessor.peekCachedBase64Bitmap(encodedCover.dataUri))
    val decoded = LivoImageProcessor.decodeBase64Bitmap(encodedCover.dataUri)
    assertNotNull(decoded)
    assertNotNull(LivoImageProcessor.peekCachedBase64Bitmap(encodedCover.dataUri))

    // 2. Test Theme wallpaper disk cache write/read/clear
    val savedFile = LivoImageProcessor.saveThemeWallpaperCache(
      context = context,
      uid = "uid_theme_1",
      hash = encodedCover.hash,
      base64OrDataUri = encodedCover.dataUri
    )
    assertNotNull(savedFile)
    assertNotNull(LivoImageProcessor.loadThemeWallpaperCache(context, "uid_theme_1", encodedCover.hash))
    assertNull(LivoImageProcessor.loadThemeWallpaperCache(context, "uid_theme_1", "wrong_hash"))
    LivoImageProcessor.clearThemeWallpaperCache(context, "uid_theme_1")
    assertNull(LivoImageProcessor.loadThemeWallpaperCache(context, "uid_theme_1", encodedCover.hash))

    // 3. Test Audio Base64 encode/decode & limit guard
    val validAudio = File(context.cacheDir, "valid_note.m4a").apply { writeBytes(ByteArray(256) { 0x22 }) }
    val audioUri = LivoImageProcessor.encodeAudioFileToBase64(validAudio).getOrThrow()
    assertTrue(audioUri.startsWith("data:audio/mp4;base64,"))
    val decodedAudio = LivoImageProcessor.decodeBase64AudioToFile(context, audioUri, "msg_audio_1")
    assertNotNull(decodedAudio)
    assertEquals(256L, decodedAudio!!.length())

    val hugeAudio = File(context.cacheDir, "huge_note.m4a").apply { writeBytes(ByteArray(300_000) { 0x33 }) }
    assertTrue(LivoImageProcessor.encodeAudioFileToBase64(hugeAudio, maxBase64Bytes = 350_000).isFailure)
  }

  @Test
  fun themePrefsPersistCustomBgAndResetClearsIt() = runBlocking {
    val user = repository.loginWithGoogle("theme_user@livo.test", "ThemeUser", "")
    val bmp = Bitmap.createBitmap(240, 420, Bitmap.Config.ARGB_8888)
    val baos = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.JPEG, 80, baos)
    bmp.recycle()
    val b64 = "data:image/jpeg;base64," + Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)

    val prefs = UserThemePreferencesEntity(
      userId = user.id,
      themeMode = "CUSTOM",
      activePresetId = "preset_custom_photo",
      customBackgroundUrl = b64,
      bgBase64 = b64,
      bgHash = "test_hash_123",
      overlayAlpha = 0.45f
    )
    assertTrue(repository.themeAndLanguage.saveUserThemePrefs(prefs).isSuccess)
    val saved = repository.themeAndLanguage.observeUserThemePreferences(user.id).first()
    assertEquals("CUSTOM", saved.themeMode)
    assertEquals(b64, saved.bgBase64)

    assertTrue(repository.themeAndLanguage.resetThemeToDefault().isSuccess)
    val reset = repository.themeAndLanguage.observeUserThemePreferences(user.id).first()
    assertEquals("", reset.bgBase64)
    assertEquals("", reset.customBackgroundUrl)
  }

  @Test
  fun walletScreenHidesFeeTextWhilePreservingDiamondToCoinExchangeMath() = runBlocking {
    val user = repository.loginWithGoogle("wallet_ui@livo.test", "WalletTester", "")
    database.walletDao().insertOrUpdateWallet(
      CoinWalletEntity(
        userId = user.id,
        balance = 0L,
        diamondBalance = 2000L,
        totalRecharged = 0L,
        totalSpent = 0L
      )
    )

    // Backend exchange math remains unchanged: 1000 diamonds -> 700 coins (30% fee internal)
    val tx = repository.exchangeDiamondsToCoins(1000L).getOrThrow()
    assertEquals(700L, tx.coinsCredited)
    assertEquals(30, tx.feePercentage)

    val walletAfter = repository.observeWallet(user.id).first()!!
    assertEquals(700L, walletAfter.balance)
    assertEquals(1000L, walletAfter.diamondBalance)

    // Wallet UI must NOT display fee percentage strings
    composeTestRule.setContent {
      MyApplicationTheme {
        WalletScreen(
          repository = repository,
          onBackClick = {}
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Platform Fee", substring = true).assertDoesNotExist()
    composeTestRule.onNodeWithText("30%", substring = true).assertDoesNotExist()
    composeTestRule.onNodeWithText("Exchange Rate:", substring = true).assertDoesNotExist()
  }
}
