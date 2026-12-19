package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LivoDatabase
import com.example.data.model.DynamicGiftEntity
import com.example.data.model.GiftSection
import com.example.data.model.RoomGiftAnimationEvent
import com.example.data.remote.cloud.LivoCloudMediaManager
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GiftOverlayMediaAndSectionTest {

  private lateinit var context: Context
  private lateinit var database: LivoDatabase

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    database = Room.inMemoryDatabaseBuilder(context, LivoDatabase::class.java)
      .allowMainThreadQueries()
      .build()
  }

  @After
  fun tearDown() {
    database.close()
  }

  @Test
  fun giftSection_normalizeAndShortLabel_handleLegacyAndAllValues() {
    assertEquals(GiftSection.NORMAL, GiftSection.normalize(null))
    assertEquals(GiftSection.NORMAL, GiftSection.normalize(""))
    assertEquals(GiftSection.NORMAL, GiftSection.normalize("unknown_section"))
    assertEquals(GiftSection.LUCKY, GiftSection.normalize("LUCKY"))
    assertEquals(GiftSection.LUCKY, GiftSection.normalize("Lucky Gift"))
    assertEquals(GiftSection.CP, GiftSection.normalize("cp"))
    assertEquals(GiftSection.CUSTOM, GiftSection.normalize("Customs"))
    assertEquals(GiftSection.CUSTOM, GiftSection.normalize("custom"))
    assertEquals(GiftSection.FLAG, GiftSection.normalize("Flags"))
    assertEquals(GiftSection.FLAG, GiftSection.normalize("FLAG"))

    assertEquals("Normal", GiftSection.shortLabel(null))
    assertEquals("Lucky", GiftSection.shortLabel("lucky"))
    assertEquals("CP", GiftSection.shortLabel("cp"))
    assertEquals("Customs", GiftSection.shortLabel("custom"))
    assertEquals("Flags", GiftSection.shortLabel("flag"))
  }

  @Test
  fun validateGiftIconFile_acceptsOnlyPngWebpGifUnder700Kb() {
    assertNull(LivoCloudMediaManager.validateGiftIconFile("image/png", "heart.png", 12_000L))
    assertNull(LivoCloudMediaManager.validateGiftIconFile("image/webp", "spark.webp", 699_999L))
    assertNull(LivoCloudMediaManager.validateGiftIconFile("image/gif", "party.gif", 450_000L))
    assertNull(LivoCloudMediaManager.validateGiftIconFile("", "anim.webp", 10_000L))

    assertNotNull(LivoCloudMediaManager.validateGiftIconFile("image/png", "empty.png", 0L))
    assertNotNull(LivoCloudMediaManager.validateGiftIconFile("image/png", "limit.png", 700_000L))
    assertNotNull(LivoCloudMediaManager.validateGiftIconFile("image/gif", "huge.gif", 950_000L))
    assertNotNull(LivoCloudMediaManager.validateGiftIconFile("image/jpeg", "photo.jpg", 20_000L))
    assertNotNull(LivoCloudMediaManager.validateGiftIconFile("video/mp4", "clip.mp4", 20_000L))
  }

  @Test
  fun validateGiftVideoFile_acceptsOnlyMp4UpTo5Mb() {
    val fiveMb = 5L * 1024L * 1024L
    assertNull(LivoCloudMediaManager.validateGiftVideoFile("video/mp4", "crown.mp4", 1_024L))
    assertNull(LivoCloudMediaManager.validateGiftVideoFile("video/mp4", "max.mp4", fiveMb))
    assertNull(LivoCloudMediaManager.validateGiftVideoFile("", "fallback.mp4", 512_000L))

    assertNotNull(LivoCloudMediaManager.validateGiftVideoFile("video/mp4", "empty.mp4", 0L))
    assertNotNull(LivoCloudMediaManager.validateGiftVideoFile("video/mp4", "too_big.mp4", fiveMb + 1L))
    assertNotNull(LivoCloudMediaManager.validateGiftVideoFile("video/webm", "clip.webm", 100_000L))
    assertNotNull(LivoCloudMediaManager.validateGiftVideoFile("video/quicktime", "clip.mov", 100_000L))
    assertNotNull(LivoCloudMediaManager.validateGiftVideoFile("image/gif", "clip.gif", 100_000L))
  }

  @Test
  fun dynamicGiftEntity_persistsVideoUrlAndSection_andAnimationEventCarriesVideoUrl() = runBlocking {
    val gift = DynamicGiftEntity(
      id = "gift_cp_ring",
      name = "Golden CP Ring",
      categoryId = "cat_popular",
      categoryName = "Popular",
      giftType = "SPECIAL",
      coinPrice = 500L,
      iconUrl = "https://firebasestorage.googleapis.com/v0/b/test/o/icon.webp",
      videoUrl = "https://firebasestorage.googleapis.com/v0/b/test/o/ring.mp4",
      section = GiftSection.CP
    )
    database.giftSystemDao().upsertGift(gift)

    val loaded = database.giftSystemDao().getGiftById("gift_cp_ring")
    assertNotNull(loaded)
    assertEquals(gift.videoUrl, loaded!!.videoUrl)
    assertEquals(GiftSection.CP, loaded.section)
    assertEquals(gift.iconUrl, loaded.iconUrl)

    val event = RoomGiftAnimationEvent(
      eventId = "evt_1",
      roomId = "room_1",
      senderId = "u1",
      senderName = "Alice",
      receiverName = "Bob",
      giftId = gift.id,
      giftName = gift.name,
      iconEmoji = gift.iconEmoji,
      iconUrl = gift.iconUrl,
      videoUrl = gift.videoUrl,
      count = 1,
      totalCoins = 500L,
      animationType = gift.animationType,
      durationSec = gift.animationDurationSec
    )
    assertEquals(gift.videoUrl, event.videoUrl)
    assertEquals(gift.iconUrl, event.iconUrl)
  }

  @Test
  fun migration20To21_addsVideoUrlAndSectionColumnsWithSafeDefaults() {
    val helper: SupportSQLiteOpenHelper = FrameworkSQLiteOpenHelperFactory().create(
      SupportSQLiteOpenHelper.Configuration.builder(context)
        .name(null)
        .callback(object : SupportSQLiteOpenHelper.Callback(20) {
          override fun onCreate(db: SupportSQLiteDatabase) {
            db.execSQL(
              "CREATE TABLE IF NOT EXISTS dynamic_gifts (" +
                "id TEXT NOT NULL PRIMARY KEY, " +
                "name TEXT NOT NULL)"
            )
            db.execSQL("INSERT INTO dynamic_gifts (id, name) VALUES ('legacy_1', 'Old Rose')")
          }

          override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        })
        .build()
    )
    val db = helper.writableDatabase
    LivoDatabase.MIGRATION_20_21.migrate(db)

    val cursor = db.query("SELECT id, videoUrl, section FROM dynamic_gifts WHERE id = 'legacy_1'")
    assertTrue(cursor.moveToFirst())
    assertEquals("", cursor.getString(1))
    assertEquals("normal", cursor.getString(2))
    cursor.close()
    helper.close()
  }
}
