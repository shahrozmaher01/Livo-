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
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class RoleBasedAssetStudioTest {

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
      repository.roleAssets.ensureDefaultsSeeded()
    }
  }

  @After
  fun tearDown() {
    repository.shutdown()
    database.close()
  }

  private suspend fun signInAsOfficial(): UserEntity {
    val official = repository.loginWithGoogle("official@livo.test", "Super Official", "")
    val elevated = official.copy(role = UserRole.OFFICIAL, livoId = SUPER_OFFICIAL_ADMIN_LIVO_ID)
    database.userDao().updateUser(elevated)
    return repository.loginWithGoogle("official@livo.test", "Super Official", "")
  }

  private suspend fun createUserWithRole(email: String, name: String, livoId: Long, role: UserRole, balance: Long = 10_000L): UserEntity {
    val user = UserEntity(
      id = "uid_$livoId",
      livoId = livoId,
      email = email,
      nickname = name,
      avatarUrl = "",
      role = role
    )
    database.userDao().insertUser(user)
    database.walletDao().insertOrUpdateWallet(
      CoinWalletEntity(userId = user.id, balance = balance, totalRecharged = balance)
    )
    return user
  }

  @Test
  fun roleAssetsStayStrictlyIsolatedAcrossAllFiveTargets() = runBlocking {
    signInAsOfficial()

    val aoAsset = repository.roleAssets.saveRoleAsset(
      RoleAssetEntity(
        assetId = "asset_ao_frame",
        assetName = "Assistant Crown Frame",
        assetType = RoleAssetType.FRAME,
        targetRole = RoleAssetTarget.ASSISTANT_OFFICIAL.key,
        coinPrice = 0L,
        durationDays = 30
      ),
      publishNow = true
    ).getOrThrow()

    val mgrAsset = repository.roleAssets.saveRoleAsset(
      RoleAssetEntity(
        assetId = "asset_mgr_frame",
        assetName = "Manager Sapphire Frame",
        assetType = RoleAssetType.FRAME,
        targetRole = RoleAssetTarget.MANAGER.key,
        coinPrice = 0L,
        durationDays = 30
      ),
      publishNow = true
    ).getOrThrow()

    val saAsset = repository.roleAssets.saveRoleAsset(
      RoleAssetEntity(
        assetId = "asset_sa_frame",
        assetName = "Super Admin Flame Frame",
        assetType = RoleAssetType.FRAME,
        targetRole = RoleAssetTarget.SUPER_ADMIN.key,
        coinPrice = 0L,
        durationDays = 30
      ),
      publishNow = true
    ).getOrThrow()

    val bdAsset = repository.roleAssets.saveRoleAsset(
      RoleAssetEntity(
        assetId = "asset_bd_frame",
        assetName = "BD Emerald Frame",
        assetType = RoleAssetType.FRAME,
        targetRole = RoleAssetTarget.BD.key,
        coinPrice = 0L,
        durationDays = 30
      ),
      publishNow = true
    ).getOrThrow()

    val storeAsset = repository.roleAssets.saveRoleAsset(
      RoleAssetEntity(
        assetId = "asset_store_frame",
        assetName = "Golden Galaxy Frame",
        assetType = RoleAssetType.FRAME,
        targetRole = RoleAssetTarget.STORE.key,
        coinPrice = 500L,
        durationDays = 30
      ),
      publishNow = true
    ).getOrThrow()

    assertEquals(listOf(aoAsset.assetId), repository.roleAssets.observeRoleAssets("ASSISTANT_OFFICIAL").first().map { it.assetId })
    assertEquals(listOf(mgrAsset.assetId), repository.roleAssets.observeRoleAssets("MANAGER").first().map { it.assetId })
    assertEquals(listOf(saAsset.assetId), repository.roleAssets.observeRoleAssets("SUPER_ADMIN").first().map { it.assetId })
    assertEquals(listOf(bdAsset.assetId), repository.roleAssets.observeRoleAssets("BD").first().map { it.assetId })
    assertEquals(listOf(storeAsset.assetId), repository.roleAssets.observePublishedStoreRoleAssets().first().map { it.assetId })
  }

  @Test
  fun deliveryAllowsMatchingRoleAndBlocksMismatchedRoles() = runBlocking {
    signInAsOfficial()

    val assistantUser = createUserWithRole("ao@livo.test", "AO Hero", 2001L, UserRole.USER)
    val managerUser = createUserWithRole("mgr@livo.test", "Manager One", 2002L, UserRole.MANAGER)
    val bdUser = createUserWithRole("bd@livo.test", "BD One", 2003L, UserRole.BD)

    val assignRes = repository.roleAssets.assignAssistantOfficialByLivoId(
      livoId = assistantUser.livoId,
      dailySendLimit = 5,
      maxVipLevel = 3,
      durationDays = 30
    )
    assertTrue(assignRes.isSuccess)

    val aoFrame = repository.roleAssets.saveRoleAsset(
      RoleAssetEntity(
        assetId = "ao_exclusive_frame",
        assetName = "AO Wing Frame",
        assetType = RoleAssetType.FRAME,
        targetRole = RoleAssetTarget.ASSISTANT_OFFICIAL.key,
        coinPrice = 0L,
        durationDays = 30
      ),
      publishNow = true
    ).getOrThrow()

    // Allowed for Assistant Official
    val okSend = repository.roleAssets.sendRoleAssetToUser(assistantUser.livoId, aoFrame.assetId)
    assertTrue(okSend.isSuccess)
    val aoInv = repository.roleAssets.observeInventoryForUser(assistantUser.id).first()
    assertEquals(1, aoInv.size)
    assertEquals(aoFrame.assetId, aoInv.first().assetId)

    // Blocked for Manager & BD
    val mgrBlocked = repository.roleAssets.sendRoleAssetToUser(managerUser.livoId, aoFrame.assetId)
    assertTrue(mgrBlocked.isFailure)
    assertTrue(mgrBlocked.exceptionOrNull() is SecurityException)

    val bdBlocked = repository.roleAssets.sendRoleAssetToUser(bdUser.livoId, aoFrame.assetId)
    assertTrue(bdBlocked.isFailure)
    assertTrue(bdBlocked.exceptionOrNull() is SecurityException)

    // History records ONLY the valid delivery
    val history = repository.roleAssets.observeDeliveryHistoryForRole("ASSISTANT_OFFICIAL").first()
    assertEquals(1, history.size)
    assertEquals(assistantUser.id, history.first().recipientUserId)
  }

  @Test
  fun storePurchaseAcceptsOnlyStoreAssetsAndDeductsCoinsAtomically() = runBlocking {
    signInAsOfficial()

    val adminFrame = repository.roleAssets.saveRoleAsset(
      RoleAssetEntity(
        assetId = "admin_only_frame",
        assetName = "Secret AO Frame",
        assetType = RoleAssetType.FRAME,
        targetRole = RoleAssetTarget.ASSISTANT_OFFICIAL.key,
        coinPrice = 100L,
        durationDays = 30
      ),
      publishNow = true
    ).getOrThrow()

    val storeFrame = repository.roleAssets.saveRoleAsset(
      RoleAssetEntity(
        assetId = "public_store_frame",
        assetName = "Starlight Store Frame",
        assetType = RoleAssetType.FRAME,
        targetRole = RoleAssetTarget.STORE.key,
        coinPrice = 350L,
        durationDays = 30
      ),
      publishNow = true
    ).getOrThrow()

    // Sign in as normal buyer
    val buyer = repository.loginWithGoogle("buyer@livo.test", "Normal Buyer", "")
    database.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = buyer.id, balance = 1_000L, totalRecharged = 1_000L))

    // Store purchase on Assistant Official frame MUST fail
    val blockedBuy = repository.roleAssets.purchaseStoreRoleAsset(adminFrame.assetId)
    assertTrue(blockedBuy.isFailure)
    assertTrue(blockedBuy.exceptionOrNull() is SecurityException)
    assertEquals(1_000L, database.walletDao().getWallet(buyer.id)?.balance)

    // Store purchase on STORE frame succeeds & deducts coins
    val okBuy = repository.roleAssets.purchaseStoreRoleAsset(storeFrame.assetId)
    assertTrue(okBuy.isSuccess)
    assertEquals(650L, database.walletDao().getWallet(buyer.id)?.balance)

    // Buyer can equip Store frame
    val equipRes = repository.roleAssets.toggleEquipRoleAsset("${buyer.id}__${storeFrame.assetId}", true)
    assertTrue(equipRes.isSuccess)
    assertEquals(storeFrame.assetId, database.userDao().getUserById(buyer.id)?.equippedFrameId)
  }

  @Test
  fun permissionsAndEquipReverifyRoleAfterRevocation() = runBlocking {
    signInAsOfficial()

    val aoUser = createUserWithRole("ao2@livo.test", "AO Two", 3001L, UserRole.USER)
    repository.roleAssets.assignAssistantOfficialByLivoId(aoUser.livoId, dailySendLimit = 10, maxVipLevel = 2)

    val aoFrame = repository.roleAssets.saveRoleAsset(
      RoleAssetEntity(
        assetId = "ao_equip_test",
        assetName = "AO Crest",
        assetType = RoleAssetType.FRAME,
        targetRole = RoleAssetTarget.ASSISTANT_OFFICIAL.key
      ),
      publishNow = true
    ).getOrThrow()
    repository.roleAssets.sendRoleAssetToUser(aoUser.livoId, aoFrame.assetId)

    // Disable canSendGifts & enable canSendVip for ASSISTANT_OFFICIAL
    val permUpdate = repository.roleAssets.updateRolePermissions(
      RolePermissionConfigEntity(
        roleKey = RoleAssetTarget.ASSISTANT_OFFICIAL.key,
        canCreateAssets = true,
        canPublishAssets = false,
        canSendAssets = true,
        canSendGifts = false,
        canSendVip = true,
        canViewReports = true,
        maxVipGiftLevel = 2,
        maxDailyAssetSends = 10
      )
    )
    assertTrue(permUpdate.isSuccess)

    // Sign in as the Assistant Official
    val aoSignedIn = repository.loginWithGoogle("ao2@livo.test", "AO Two", "")
    assertEquals(UserRole.ASSISTANT_OFFICIAL, aoSignedIn.role)

    // Equip succeeds while role is active
    val equipOk = repository.roleAssets.toggleEquipRoleAsset("${aoSignedIn.id}__${aoFrame.assetId}", true)
    assertTrue(equipOk.isSuccess)

    // Assistant Official cannot escalate own permissions or appoint others
    assertTrue(repository.roleAssets.updateRolePermissions(RolePermissionConfigEntity(roleKey = "MANAGER", canSendAssets = true)).isFailure)
    assertTrue(repository.roleAssets.assignAssistantOfficialByLivoId(9999L).isFailure)

    // Disabled gift permission blocks sending gifts
    val giftBlocked = repository.roleAssets.sendAuthorizedGift(aoSignedIn.id, "g1", "Rose", "🌹")
    assertTrue(giftBlocked.isFailure)

    // VIP ceiling follows Assistant Official account maxVipLevel (2)
    assertEquals(2, repository.vip.getMaxVipLevelAllowedForActor(aoSignedIn))

    // Super Official suspends Assistant Official -> equipping restricted frame must now be blocked
    signInAsOfficial()
    assertTrue(repository.roleAssets.updateAssistantOfficialStatus(aoUser.id, "SUSPENDED").isSuccess)
    assertFalse(repository.roleAssets.isActiveAssistantOfficial(aoUser.id))

    val revokedAo = repository.loginWithGoogle("ao2@livo.test", "AO Two", "")
    val equipAfterRevoke = repository.roleAssets.toggleEquipRoleAsset("${revokedAo.id}__${aoFrame.assetId}", true)
    assertTrue(equipAfterRevoke.isFailure)
    assertTrue(equipAfterRevoke.exceptionOrNull() is SecurityException)
    assertEquals(0, repository.vip.getMaxVipLevelAllowedForActor(revokedAo))
  }
}
