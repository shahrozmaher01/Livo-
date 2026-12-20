package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.audio.VoiceEngine
import com.example.data.local.LivoDatabase
import com.example.data.model.CoinWalletEntity
import com.example.data.model.DynamicGiftEntity
import com.example.data.model.PanelModuleConfig
import com.example.data.model.PanelType
import com.example.data.model.SUPER_OFFICIAL_ADMIN_LIVO_ID
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.data.repository.LivoRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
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
class UnifiedSystemUpgradeTest {

  private lateinit var context: Context
  private lateinit var database: LivoDatabase
  private lateinit var voiceEngine: VoiceEngine
  private lateinit var repository: LivoRepository
  private lateinit var officialUser: UserEntity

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
      officialUser = UserEntity(
        id = "uid_official_upgrade_test",
        livoId = SUPER_OFFICIAL_ADMIN_LIVO_ID,
        email = "official_upgrade@livo.app",
        nickname = "Official Owner",
        avatarUrl = "",
        role = UserRole.OFFICIAL,
        isVerified = true,
        profileCompleted = true,
        level = 100
      )
      database.userDao().insertUser(officialUser)
      database.walletDao().insertOrUpdateWallet(
        CoinWalletEntity(userId = officialUser.id, balance = 500_000L, diamondBalance = 0L)
      )
      repository.switchAccount(officialUser.id)
    }
  }

  @After
  fun tearDown() {
    repository.shutdown()
    Thread.sleep(100)
    database.close()
  }

  @Test
  fun vipCeilings_matchExactAdminHierarchyRules() = runBlocking {
    val manager = UserEntity(
      id = "uid_mgr_test", livoId = 200001L, email = "mgr@livo.app",
      nickname = "Manager", avatarUrl = "", role = UserRole.MANAGER
    )
    val superAdmin = UserEntity(
      id = "uid_sa_test", livoId = 200002L, email = "sa@livo.app",
      nickname = "Super Admin", avatarUrl = "", role = UserRole.SUPER_ADMIN
    )
    val bd = UserEntity(
      id = "uid_bd_test", livoId = 200003L, email = "bd@livo.app",
      nickname = "BD", avatarUrl = "", role = UserRole.BD
    )
    val regular = UserEntity(
      id = "uid_usr_test", livoId = 200004L, email = "user@livo.app",
      nickname = "User", avatarUrl = "", role = UserRole.USER
    )

    assertEquals(7, repository.vip.getMaxVipLevelAllowedForActor(officialUser))
    assertEquals(5, repository.vip.getMaxVipLevelAllowedForActor(manager))
    assertEquals(4, repository.vip.getMaxVipLevelAllowedForActor(superAdmin))
    assertEquals(3, repository.vip.getMaxVipLevelAllowedForActor(bd))
    assertEquals(0, repository.vip.getMaxVipLevelAllowedForActor(regular))
  }

  @Test
  fun savePanelConfig_persistsModuleToggleAndIncrementsVersion() = runBlocking {
    val modules = listOf(
      PanelModuleConfig(moduleId = "dashboard", moduleName = "Dashboard", isEnabled = true),
      PanelModuleConfig(moduleId = "coin_reports", moduleName = "Coin & Diamond Reports", isEnabled = false)
    )
    val firstSave = repository.savePanelConfig(
      panelType = PanelType.MANAGER.name,
      displayName = PanelType.MANAGER.displayName,
      modules = modules,
      isPublished = true
    )
    assertTrue(firstSave.isSuccess)

    val saved = database.panelDao().getPanelConfigByType(PanelType.MANAGER.name)
    assertNotNull(saved)
    val parsed = JSONArray(saved!!.modulesJson)
    assertEquals(2, parsed.length())
    assertTrue(parsed.getJSONObject(0).getBoolean("isEnabled"))
    assertFalse(parsed.getJSONObject(1).getBoolean("isEnabled"))

    val v1 = saved.version
    val secondSave = repository.savePanelConfig(
      panelType = PanelType.MANAGER.name,
      displayName = PanelType.MANAGER.displayName,
      modules = modules.map { if (it.moduleId == "coin_reports") it.copy(isEnabled = true) else it },
      isPublished = true
    )
    assertTrue(secondSave.isSuccess)
    val updated = database.panelDao().getPanelConfigByType(PanelType.MANAGER.name)
    assertEquals(v1 + 1, updated!!.version)
    assertTrue(JSONArray(updated.modulesJson).getJSONObject(1).getBoolean("isEnabled"))
  }

  @Test
  fun sendDynamicGift_suppressesGiftNotificationWhilePreservingTransactionAndBalances() = runBlocking {
    val receiver = UserEntity(
      id = "uid_rcvr_gift_test",
      livoId = 300001L,
      email = "rcvr@livo.app",
      nickname = "Receiver",
      avatarUrl = "",
      role = UserRole.USER,
      charmScore = 0L
    )
    database.userDao().insertUser(receiver)
    database.walletDao().insertOrUpdateWallet(
      CoinWalletEntity(userId = receiver.id, balance = 0L, diamondBalance = 0L)
    )
    val gift = DynamicGiftEntity(
      id = "gift_test_crown",
      name = "Crown",
      categoryId = "cat_normal",
      categoryName = "Gifts",
      iconEmoji = "👑",
      coinPrice = 1000L,
      receiverDiamondReward = 1000L,
      charmPoints = 50L,
      isAvailable = true
    )
    database.giftSystemDao().upsertGift(gift)

    val txId = "TX-GIFT-UPGRADE-TEST-1"
    val sendRes = repository.sendDynamicGiftToRecipients(
      receiverIds = listOf(receiver.id),
      giftId = gift.id,
      count = 2,
      idempotencyKey = txId
    )
    assertTrue("Expected gift send to succeed, got: ${sendRes.exceptionOrNull()}", sendRes.isSuccess)

    val senderWallet = database.walletDao().getWallet(officialUser.id)!!
    val receiverWallet = database.walletDao().getWallet(receiver.id)!!
    val updatedReceiver = database.userDao().getUserById(receiver.id)!!
    val tx = database.walletDao().getGiftTransactionByTxId(txId)
    val receiverNotifications = database.socialDao().observeNotifications(receiver.id).first()

    assertEquals(498_000L, senderWallet.balance)
    assertEquals(2_000L, receiverWallet.diamondBalance)
    assertEquals(100L, updatedReceiver.charmScore)
    assertNotNull(tx)
    assertTrue(
      "Expected no GIFT notification for receiver, got: $receiverNotifications",
      receiverNotifications.none { it.type.equals("GIFT", ignoreCase = true) }
    )
  }

  @Test
  fun managerAssetsEnsureSeeded_doesNotSeedObsoleteAvatarDecorations() = runBlocking {
    repository.managerAssets.ensureSeeded()
    val frames = database.platformUpgradeDao().observeAllFrames().first()
    assertTrue(frames.isNotEmpty())
    assertTrue(frames.none { it.category.equals("AVATAR_DECORATION", ignoreCase = true) })
  }
}
