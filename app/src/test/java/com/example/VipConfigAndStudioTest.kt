package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LivoDatabase
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.data.model.VipCatalog
import com.example.data.model.VipLevelConfigEntity
import com.example.data.repository.VipEngine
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
@Config(sdk = [36])
class VipConfigAndStudioTest {

  private lateinit var context: Context
  private lateinit var database: LivoDatabase
  private var actor: UserEntity? = null
  private lateinit var vipEngine: VipEngine

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    database = Room.inMemoryDatabaseBuilder(context, LivoDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    actor = UserEntity(
      id = "official_owner_1",
      livoId = 10000001L,
      email = "official@livo.app",
      nickname = "Official Owner",
      avatarUrl = "",
      role = UserRole.OFFICIAL
    )
    vipEngine = VipEngine(
      database = database,
      getCurrentUser = { actor },
      onUserMutated = {}
    )
  }

  @After
  fun tearDown() {
    database.close()
  }

  @Test
  fun saveAndResetVipLevelDesign_persistsPerksAssetsAndRestoresDefaults() = runBlocking {
    vipEngine.ensureDefaultsSeeded()
    val initial = database.growthAndBannerDao().getVipLevel(3)
    assertNotNull(initial)

    val customized = initial!!.copy(
      name = "VIP 3 • Imperial Gold",
      base30DayCoins = 350_000L,
      hasAvatarFrame = true,
      hasEntryEffect = false,
      hasChatBubble = true,
      hasSoundWaveRing = false,
      hasProfileCard = true,
      hasVipBadge = true,
      hasNameColor = true,
      hasExclusiveEmojis = true,
      hasExclusiveGifts = true,
      avatarFrameId = "frm_vip3",
      chatBubbleId = "bbl_vip3",
      profileCardId = "pcard_vip3",
      nameColorEndHex = 0xFFEC4899L,
      sampleBubbleText = "Hello Royals!",
      minSpendCoins = 100_000L,
      durationDaysDefault = 90
    )

    val saveRes = vipEngine.adminSaveVipLevelDesign(customized)
    assertTrue(saveRes.isSuccess)

    val reloaded = database.growthAndBannerDao().getVipLevel(3)
    assertNotNull(reloaded)
    assertEquals("VIP 3 • Imperial Gold", reloaded!!.name)
    assertEquals(350_000L, reloaded.base30DayCoins)
    assertFalse(reloaded.hasEntryEffect)
    assertFalse(reloaded.hasSoundWaveRing)
    assertTrue(reloaded.hasExclusiveEmojis)
    assertTrue(reloaded.hasExclusiveGifts)
    assertEquals("frm_vip3", reloaded.avatarFrameId)
    assertEquals("bbl_vip3", reloaded.chatBubbleId)
    assertEquals("pcard_vip3", reloaded.profileCardId)
    assertEquals(0xFFEC4899L, reloaded.nameColorEndHex)
    assertEquals("Hello Royals!", reloaded.sampleBubbleText)
    assertEquals(100_000L, reloaded.minSpendCoins)
    assertEquals(90, reloaded.durationDaysDefault)

    val packages = database.growthAndBannerDao().getAllVipPackages().filter { it.vipLevel == 3 && it.durationDays == 30 }
    assertEquals(350_000L, packages.first().coinPrice)

    // Non-official cannot modify VIP Card Studio
    actor = UserEntity(id = "u2", livoId = 20000002L, email = "u2@livo.app", nickname = "Regular User", avatarUrl = "", role = UserRole.USER)
    assertTrue(vipEngine.adminSaveVipLevelDesign(customized.copy(name = "Hacked")).isFailure)

    // Restore Official & Reset
    actor = UserEntity(id = "official_owner_1", livoId = 10000001L, email = "official@livo.app", nickname = "Official Owner", avatarUrl = "", role = UserRole.OFFICIAL)
    val resetRes = vipEngine.adminResetVipLevelDesign(3)
    assertTrue(resetRes.isSuccess)

    val afterReset = database.growthAndBannerDao().getVipLevel(3)!!
    val defaultStyle = VipCatalog.styleFor(3)
    assertEquals(defaultStyle.name, afterReset.name)
    assertEquals(defaultStyle.base30dCoins, afterReset.base30DayCoins)
    assertTrue(afterReset.hasEntryEffect)
    assertTrue(afterReset.hasSoundWaveRing)
    assertFalse(afterReset.hasExclusiveEmojis)
    assertEquals("", afterReset.avatarFrameId)
    assertEquals(0L, afterReset.nameColorEndHex)
  }

  @Test
  fun migration22To23_addsAllVipStudioColumnsWithDefaults() {
    val helper: SupportSQLiteOpenHelper = FrameworkSQLiteOpenHelperFactory().create(
      SupportSQLiteOpenHelper.Configuration.builder(context)
        .name(null)
        .callback(object : SupportSQLiteOpenHelper.Callback(22) {
          override fun onCreate(db: SupportSQLiteDatabase) {
            db.execSQL(
              "CREATE TABLE IF NOT EXISTS vip_levels (" +
                "level INTEGER NOT NULL PRIMARY KEY, " +
                "name TEXT NOT NULL)"
            )
            db.execSQL("INSERT INTO vip_levels (level, name) VALUES (1, 'VIP 1 • Bronze Noble')")
          }

          override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        })
        .build()
    )
    val db = helper.writableDatabase
    LivoDatabase.MIGRATION_22_23.migrate(db)

    val cursor = db.query(
      "SELECT hasAvatarFrame, hasEntryEffect, hasChatBubble, hasSoundWaveRing, " +
        "hasProfileCard, hasVipBadge, hasNameColor, hasExclusiveEmojis, hasExclusiveGifts, " +
        "avatarFrameId, entryEffectId, chatBubbleId, soundWaveId, profileCardId, badgeIconUrl, " +
        "nameColorEndHex, sampleBubbleText, minSpendCoins, durationDaysDefault " +
        "FROM vip_levels WHERE level = 1"
    )
    assertTrue(cursor.moveToFirst())
    assertEquals(1, cursor.getInt(0))
    assertEquals(1, cursor.getInt(1))
    assertEquals(1, cursor.getInt(2))
    assertEquals(1, cursor.getInt(3))
    assertEquals(1, cursor.getInt(4))
    assertEquals(1, cursor.getInt(5))
    assertEquals(1, cursor.getInt(6))
    assertEquals(0, cursor.getInt(7))
    assertEquals(0, cursor.getInt(8))
    assertEquals("", cursor.getString(9))
    assertEquals("", cursor.getString(10))
    assertEquals("", cursor.getString(11))
    assertEquals("", cursor.getString(12))
    assertEquals("", cursor.getString(13))
    assertEquals("", cursor.getString(14))
    assertEquals(0L, cursor.getLong(15))
    assertEquals("Welcome to MILO VIP!", cursor.getString(16))
    assertEquals(0L, cursor.getLong(17))
    assertEquals(30, cursor.getInt(18))
    cursor.close()
    helper.close()
  }
}
