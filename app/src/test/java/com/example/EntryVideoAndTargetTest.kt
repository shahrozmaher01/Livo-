package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LivoDatabase
import com.example.data.model.EntryEffectEntity
import com.example.data.model.EntryEffectTargetType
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
class EntryVideoAndTargetTest {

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
  fun entryEffectTargetType_normalizeAndRoleMatches_workForAllSupportedTargets() {
    assertEquals(EntryEffectTargetType.EQUIPPED, EntryEffectTargetType.normalize(null))
    assertEquals(EntryEffectTargetType.EQUIPPED, EntryEffectTargetType.normalize(""))
    assertEquals(EntryEffectTargetType.EQUIPPED, EntryEffectTargetType.normalize("unknown"))
    assertEquals(EntryEffectTargetType.USER_ID, EntryEffectTargetType.normalize("user_id"))
    assertEquals(EntryEffectTargetType.LEVEL, EntryEffectTargetType.normalize(" LEVEL "))
    assertEquals(EntryEffectTargetType.VIP, EntryEffectTargetType.normalize("vip"))
    assertEquals(EntryEffectTargetType.ROLE, EntryEffectTargetType.normalize("Role"))

    assertTrue(EntryEffectTargetType.roleMatches("MANAGER", "MANAGER"))
    assertTrue(EntryEffectTargetType.roleMatches("SUPER_ADMIN", "SUPER_ADMIN"))
    assertTrue(EntryEffectTargetType.roleMatches("SUPER_ADMIN", "OFFICIAL"))
    assertTrue(EntryEffectTargetType.roleMatches("ADMIN", "ADMIN"))
    assertTrue(EntryEffectTargetType.roleMatches("ADMIN", "ADMIN_LEADER"))
    assertTrue(EntryEffectTargetType.roleMatches("BD", "BD"))
    assertTrue(EntryEffectTargetType.roleMatches("BD", "BD_LEADER"))
    assertTrue(EntryEffectTargetType.roleMatches("CS", "CS"))
    assertTrue(EntryEffectTargetType.roleMatches("CS", "CS_LEADER"))
    assertTrue(EntryEffectTargetType.roleMatches("AGENT", "AGENCY"))
    assertTrue(EntryEffectTargetType.roleMatches("AGENT", "AGENCY_LEADER"))
    assertTrue(EntryEffectTargetType.roleMatches("AGENT", "AGENT"))

    assertFalse(EntryEffectTargetType.roleMatches("ADMIN", "BD"))
    assertFalse(EntryEffectTargetType.roleMatches("MANAGER", "USER"))
    assertFalse(EntryEffectTargetType.roleMatches("", "ADMIN"))
    assertFalse(EntryEffectTargetType.roleMatches("ADMIN", ""))
  }

  @Test
  fun entryEffectEntity_matchesUserTarget_respectsAllTypesAndStatus() {
    val userEffect = EntryEffectEntity(
      effectId = "eff_uid",
      name = "UID Entry",
      targetType = EntryEffectTargetType.USER_ID,
      targetValue = "uid_abc"
    )
    assertTrue(userEffect.matchesUserTarget("uid_abc", 10000001L, 1, 0, "USER"))
    assertTrue(userEffect.matchesUserTarget("UID_ABC", 10000001L, 1, 0, "USER"))
    assertFalse(userEffect.matchesUserTarget("uid_other", 10000001L, 1, 0, "USER"))

    val livoIdEffect = userEffect.copy(effectId = "eff_livo", targetValue = "88881234")
    assertTrue(livoIdEffect.matchesUserTarget("uid_x", 88881234L, 1, 0, "USER"))
    assertFalse(livoIdEffect.matchesUserTarget("uid_x", 12345678L, 1, 0, "USER"))

    val levelEffect = EntryEffectEntity(
      effectId = "eff_lvl",
      name = "Level 20 Entry",
      targetType = EntryEffectTargetType.LEVEL,
      targetValue = "20"
    )
    assertTrue(levelEffect.matchesUserTarget("u1", 1L, 20, 0, "USER"))
    assertTrue(levelEffect.matchesUserTarget("u1", 1L, 35, 0, "USER"))
    assertFalse(levelEffect.matchesUserTarget("u1", 1L, 19, 0, "USER"))

    val vipEffect = EntryEffectEntity(
      effectId = "eff_vip",
      name = "VIP 3 Entry",
      targetType = EntryEffectTargetType.VIP,
      targetValue = "3"
    )
    assertTrue(vipEffect.matchesUserTarget("u1", 1L, 1, 3, "USER"))
    assertTrue(vipEffect.matchesUserTarget("u1", 1L, 1, 7, "USER"))
    assertFalse(vipEffect.matchesUserTarget("u1", 1L, 1, 2, "USER"))
    val zeroVipEffect = vipEffect.copy(targetValue = "0")
    assertFalse(zeroVipEffect.matchesUserTarget("u1", 1L, 1, 0, "USER"))

    val roleEffect = EntryEffectEntity(
      effectId = "eff_role",
      name = "Super Admin Entry",
      targetType = EntryEffectTargetType.ROLE,
      targetValue = "SUPER_ADMIN"
    )
    assertTrue(roleEffect.matchesUserTarget("u1", 1L, 1, 0, "OFFICIAL"))
    assertTrue(roleEffect.matchesUserTarget("u1", 1L, 1, 0, "SUPER_ADMIN"))
    assertFalse(roleEffect.matchesUserTarget("u1", 1L, 1, 0, "USER"))

    val equippedEffect = EntryEffectEntity(
      effectId = "eff_eq",
      name = "Legacy Equipped",
      targetType = EntryEffectTargetType.EQUIPPED,
      targetValue = "uid_abc"
    )
    assertFalse(equippedEffect.matchesUserTarget("uid_abc", 10000001L, 99, 7, "SUPER_ADMIN"))

    val disabledEffect = userEffect.copy(isEnabled = false)
    assertFalse(disabledEffect.matchesUserTarget("uid_abc", 10000001L, 1, 0, "USER"))
    val draftEffect = userEffect.copy(status = "DRAFT")
    assertFalse(draftEffect.matchesUserTarget("uid_abc", 10000001L, 1, 0, "USER"))
  }

  @Test
  fun entryEffectEntity_resolvedVideoUrl_prefersEntryEffectVideoUrl() {
    val both = EntryEffectEntity(
      effectId = "eff_both",
      name = "Both",
      videoUrl = "https://example.com/fallback.mp4",
      entryEffectVideoUrl = "  https://example.com/primary.mp4  "
    )
    assertEquals("https://example.com/primary.mp4", both.resolvedVideoUrl())

    val fallbackOnly = both.copy(entryEffectVideoUrl = "   ")
    assertEquals("https://example.com/fallback.mp4", fallbackOnly.resolvedVideoUrl())

    val none = both.copy(entryEffectVideoUrl = "", videoUrl = "")
    assertEquals("", none.resolvedVideoUrl())
  }

  @Test
  fun entryEffectEntity_persistsTargetTypeAndTargetValueInRoom() = runBlocking {
    val effect = EntryEffectEntity(
      effectId = "eff_vip5",
      name = "Royal Phoenix",
      entryEffectVideoUrl = "https://firebasestorage.googleapis.com/v0/b/test/o/entries%2Fphoenix.mp4",
      videoUrl = "https://firebasestorage.googleapis.com/v0/b/test/o/entries%2Fphoenix.mp4",
      targetType = EntryEffectTargetType.VIP,
      targetValue = "5",
      durationSec = 6
    )
    database.platformUpgradeDao().upsertEntryEffect(effect)

    val loaded = database.platformUpgradeDao().getEntryEffectById("eff_vip5")
    assertNotNull(loaded)
    assertEquals(EntryEffectTargetType.VIP, loaded!!.targetType)
    assertEquals("5", loaded.targetValue)
    assertEquals(effect.entryEffectVideoUrl, loaded.resolvedVideoUrl())
    assertEquals(6, loaded.durationSec)
  }

  @Test
  fun migration21To22_addsTargetColumnsWithSafeDefaults() {
    val helper: SupportSQLiteOpenHelper = FrameworkSQLiteOpenHelperFactory().create(
      SupportSQLiteOpenHelper.Configuration.builder(context)
        .name(null)
        .callback(object : SupportSQLiteOpenHelper.Callback(21) {
          override fun onCreate(db: SupportSQLiteDatabase) {
            db.execSQL(
              "CREATE TABLE IF NOT EXISTS entry_effects (" +
                "effectId TEXT NOT NULL PRIMARY KEY, " +
                "name TEXT NOT NULL)"
            )
            db.execSQL("INSERT INTO entry_effects (effectId, name) VALUES ('legacy_eff', 'Gold Horse')")
          }

          override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        })
        .build()
    )
    val db = helper.writableDatabase
    LivoDatabase.MIGRATION_21_22.migrate(db)

    val cursor = db.query("SELECT effectId, targetType, targetValue FROM entry_effects WHERE effectId = 'legacy_eff'")
    assertTrue(cursor.moveToFirst())
    assertEquals("EQUIPPED", cursor.getString(1))
    assertEquals("", cursor.getString(2))
    cursor.close()
    helper.close()
  }
}
