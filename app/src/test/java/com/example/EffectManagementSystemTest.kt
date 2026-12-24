package com.example

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.audio.EffectAudioPlayerManager
import com.example.data.audio.VoiceEngine
import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.repository.EffectManagementRepository
import com.example.data.repository.LivoRepository
import com.example.ui.components.EffectAudioSettingsDialog
import com.example.ui.screens.enterprise.OfficialEffectManagementView
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class EffectManagementSystemTest {

  @get:Rule
  val composeRule = createComposeRule()

  private lateinit var ctx: Context
  private lateinit var effectRepo: EffectManagementRepository

  private val officialActor = UserEntity(
    id = "uid_official_1",
    livoId = 10000001L,
    email = "official@livo.app",
    nickname = "Official Admin",
    avatarUrl = "",
    role = UserRole.OFFICIAL
  )

  private val regularUser = UserEntity(
    id = "uid_regular_1",
    livoId = 10000099L,
    email = "user@livo.app",
    nickname = "Regular Member",
    avatarUrl = "",
    role = UserRole.USER
  )

  @Before
  fun setUp() {
    ctx = ApplicationProvider.getApplicationContext()
    effectRepo = EffectManagementRepository.get(ctx)
  }

  @Test
  fun testAudioAndAnimationValidation() {
    assertNull(EffectManagementRepository.validateAudioFile("chime.mp3", "audio/mpeg", 120_000L))
    assertNull(EffectManagementRepository.validateAudioFile("fanfare.wav", "audio/wav", 2_000_000L))
    assertNotNull(EffectManagementRepository.validateAudioFile("empty.mp3", "audio/mpeg", 0L))
    assertNotNull(EffectManagementRepository.validateAudioFile("huge.mp3", "audio/mpeg", EffectManagementRepository.MAX_AUDIO_BYTES + 1L))
    assertNotNull(EffectManagementRepository.validateAudioFile("script.exe", "application/octet-stream", 1024L))

    assertNull(EffectManagementRepository.validateAnimationFile("dragon.mp4", "video/mp4", 4_000_000L))
    assertNull(EffectManagementRepository.validateAnimationFile("sparkle.webp", "image/webp", 1_000_000L))
    assertNotNull(EffectManagementRepository.validateAnimationFile("big.gif", "image/gif", EffectManagementRepository.MAX_ANIM_IMAGE_BYTES + 10L))
    assertNotNull(EffectManagementRepository.validateAnimationFile("bad.txt", "text/plain", 512L))
  }

  @Test
  fun testAudioVolumeAndTimestampFreshness() {
    val prefs = UserEffectAudioSettings(
      masterSoundEnabled = true,
      giftSoundEnabled = true,
      entrySoundEnabled = false,
      masterVolume = 0.8f,
      giftVolume = 0.5f,
      entryVolume = 1.0f
    )
    assertEquals(0.4f, prefs.effectiveGiftVolume(1.0f), 0.001f)
    assertEquals(0f, prefs.effectiveEntryVolume(1.0f), 0.001f)

    val mutedMaster = prefs.copy(masterSoundEnabled = false)
    assertEquals(0f, mutedMaster.effectiveGiftVolume(1.0f), 0.001f)

    val now = 100_000L
    assertTrue(EffectAudioPlayerManager.shouldPlayTimestamp(now - 5_000L, now))
    assertTrue(EffectAudioPlayerManager.shouldPlayTimestamp(now - EffectAudioPlayerManager.STALE_EVENT_WINDOW_MS, now))
    assertFalse(EffectAudioPlayerManager.shouldPlayTimestamp(now - EffectAudioPlayerManager.STALE_EVENT_WINDOW_MS - 1_000L, now))
  }

  @Test
  fun testRbacGuardsAndCrudPersistence() {
    runBlocking {
    assertTrue(EffectManagementRepository.isOfficialAuthorized(officialActor))
    assertFalse(EffectManagementRepository.isOfficialAuthorized(regularUser))

    // Unauthorized write must be rejected
    val deniedSound = effectRepo.saveAudioLibraryItem(
      regularUser,
      AudioSoundLibraryItem(soundId = "snd_denied", name = "Hack", audioUrl = "https://example.com/a.mp3")
    )
    assertTrue(deniedSound.isFailure)

    // Authorized audio CRUD
    val savedSound = effectRepo.saveAudioLibraryItem(
      officialActor,
      AudioSoundLibraryItem(
        soundId = "snd_royal_1",
        name = "Royal Fanfare",
        audioUrl = "https://example.com/royal.mp3",
        defaultVolume = 0.9f,
        usageType = EffectAudioUsage.BOTH
      )
    )
    assertTrue(savedSound.isSuccess)
    assertTrue(effectRepo.audioLibrary.value.any { it.soundId == "snd_royal_1" })

    // Authorized gift effect config CRUD
    val savedGiftCfg = effectRepo.saveGiftEffectConfig(
      officialActor,
      GiftEffectConfig(
        giftId = "gift_rose_fx",
        giftName = "Royal Rose",
        animationUrl = "https://example.com/rose.mp4",
        animationEnabled = true,
        durationSec = 6,
        audioSoundId = "snd_royal_1",
        audioUrl = "https://example.com/royal.mp3",
        audioEnabled = true,
        volume = 0.75f
      )
    )
    assertTrue(savedGiftCfg.isSuccess)
    assertEquals(6, effectRepo.resolveGiftEffectFor("gift_rose_fx")?.durationSec)

    // Entry effect meta & Normal (0) + VIP 1..7 assignment matrix
    val savedMeta = effectRepo.saveEntryEffectMeta(
      officialActor,
      EntryEffectConfigMeta(
        effectId = "eff_vip7_dragon",
        animationEnabled = true,
        audioSoundId = "snd_royal_1",
        audioUrl = "https://example.com/royal.mp3",
        audioEnabled = true,
        volume = 0.8f,
        priority = 9
      )
    )
    assertTrue(savedMeta.isSuccess)
    assertEquals(9, effectRepo.resolveEntryMetaFor("eff_vip7_dragon")?.priority)

    val normalAssign = effectRepo.assignEntryEffectToVipTier(officialActor, 0, "eff_normal_welcome", "Welcome Sparkle")
    val vip7Assign = effectRepo.assignEntryEffectToVipTier(officialActor, 7, "eff_vip7_dragon", "Dragon Arrival")
    assertTrue(normalAssign.isSuccess)
    assertTrue(vip7Assign.isSuccess)
    assertEquals("eff_normal_welcome", effectRepo.resolveVipAssignedEntryEffectId(0))
    assertEquals("eff_vip7_dragon", effectRepo.resolveVipAssignedEntryEffectId(7))

    // User audio settings persistence
    val savedPrefs = effectRepo.saveUserAudioSettings(
      "uid_test_persist",
      UserEffectAudioSettings(
        masterSoundEnabled = true,
        giftSoundEnabled = false,
        entrySoundEnabled = true,
        masterVolume = 0.65f,
        giftVolume = 0.4f,
        entryVolume = 0.9f
      )
    )
    assertTrue(savedPrefs.isSuccess)
    val reloaded = effectRepo.getUserAudioSettingsFor("uid_test_persist")
    assertFalse(reloaded.giftSoundEnabled)
    assertTrue(reloaded.entrySoundEnabled)
    assertEquals(0.65f, reloaded.masterVolume, 0.01f)

    // Cleanup test records
    effectRepo.deleteGiftEffectConfig(officialActor, "gift_rose_fx")
    effectRepo.deleteAudioLibraryItem(officialActor, "snd_royal_1")
    }
  }

  @Test
  fun testEffectAudioSettingsDialogRendersControls() {
    composeRule.setContent {
      MaterialTheme {
        EffectAudioSettingsDialog(userId = "uid_dialog_test", onDismiss = {})
      }
    }
    composeRule.onNodeWithTag("effect_audio_settings_dialog").assertIsDisplayed()
    composeRule.onNodeWithTag("effect_audio_master_toggle").assertIsDisplayed()
    composeRule.onNodeWithTag("effect_audio_gift_toggle").assertIsDisplayed()
    composeRule.onNodeWithTag("effect_audio_entry_toggle").assertIsDisplayed()
    composeRule.onNodeWithText("Turning off any sound switch keeps all visual gift and entry animations active.")
      .assertIsDisplayed()
  }

  @Test
  fun testOfficialEffectManagementViewBlocksNonOfficialUser() {
    val db = Room.inMemoryDatabaseBuilder(ctx, LivoDatabase::class.java).allowMainThreadQueries().build()
    val repo = LivoRepository(ctx, db, VoiceEngine(ctx))
    composeRule.setContent {
      MaterialTheme {
        OfficialEffectManagementView(repository = repo)
      }
    }
    composeRule.onNodeWithTag("effect_mgmt_access_denied").assertIsDisplayed()
    composeRule.onNodeWithText("Official Panel Access Only").assertIsDisplayed()
    composeRule.waitForIdle()
  }
}
