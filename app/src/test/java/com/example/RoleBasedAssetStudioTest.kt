package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.audio.VoiceEngine
import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.screens.admin.RoleBasedAssetStudioView
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class RoleBasedAssetStudioTest {

  @get:Rule
  val composeRule = createComposeRule()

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

  @Test
  fun multiRoleDecorationVisibilityAndSendEnforcement() = runBlocking {
    signInAsOfficial()

    val aoUser = createUserWithRole("mao@livo.test", "Multi AO", 4001L, UserRole.USER)
    repository.roleAssets.assignAssistantOfficialByLivoId(aoUser.livoId, dailySendLimit = 20, maxVipLevel = 3)
    val mgrUser = createUserWithRole("mmgr@livo.test", "Multi Mgr", 4002L, UserRole.MANAGER)
    val saUser = createUserWithRole("msa@livo.test", "Multi SA", 4003L, UserRole.SUPER_ADMIN)
    val bdUser = createUserWithRole("mbd@livo.test", "Multi BD", 4004L, UserRole.BD)
    val normalUser = createUserWithRole("muser@livo.test", "Multi User", 4005L, UserRole.USER)

    // Create a multi-role decoration ONLY for ASSISTANT_OFFICIAL and MANAGER
    val sharedTargets = RoleAssetTarget.encodeTargetRoles(
      listOf(RoleAssetTarget.ASSISTANT_OFFICIAL, RoleAssetTarget.MANAGER)
    )
    assertEquals("ASSISTANT_OFFICIAL,MANAGER", sharedTargets)

    val sharedFrame = repository.roleAssets.saveRoleAsset(
      RoleAssetEntity(
        assetId = "multi_ao_mgr_frame",
        assetName = "Shared Command Frame",
        assetType = RoleAssetType.FRAME,
        targetRole = sharedTargets,
        coinPrice = 200L,
        durationDays = 30
      ),
      publishNow = true
    ).getOrThrow()

    // Visible ONLY in ASSISTANT_OFFICIAL and MANAGER queries, NOT SUPER_ADMIN, BD, or STORE
    assertEquals(listOf(sharedFrame.assetId), repository.roleAssets.observeRoleAssets("ASSISTANT_OFFICIAL").first().map { it.assetId })
    assertEquals(listOf(sharedFrame.assetId), repository.roleAssets.observeRoleAssets("MANAGER").first().map { it.assetId })
    assertTrue(repository.roleAssets.observeRoleAssets("SUPER_ADMIN").first().isEmpty())
    assertTrue(repository.roleAssets.observeRoleAssets("BD").first().isEmpty())
    assertTrue(repository.roleAssets.observePublishedStoreRoleAssets().first().isEmpty())

    // Create a MANAGER + STORE decoration
    val mgrStoreFrame = repository.roleAssets.saveRoleAsset(
      RoleAssetEntity(
        assetId = "multi_mgr_store_frame",
        assetName = "Manager Store Frame",
        assetType = RoleAssetType.FRAME,
        targetRole = RoleAssetTarget.encodeTargetRoles(listOf(RoleAssetTarget.MANAGER, RoleAssetTarget.STORE)),
        coinPrice = 150L,
        durationDays = 30
      ),
      publishNow = true
    ).getOrThrow()

    assertTrue(repository.roleAssets.observePublishedStoreRoleAssets().first().any { it.assetId == mgrStoreFrame.assetId })
    assertTrue(repository.roleAssets.observeRoleAssets("MANAGER").first().any { it.assetId == mgrStoreFrame.assetId })
    assertFalse(repository.roleAssets.observeRoleAssets("ASSISTANT_OFFICIAL").first().any { it.assetId == mgrStoreFrame.assetId })
    assertFalse(repository.roleAssets.observeRoleAssets("BD").first().any { it.assetId == mgrStoreFrame.assetId })

    // Ensure Super Admin has canSendAssets so sender check isolates targetRoles membership
    signInAsOfficial()
    repository.roleAssets.updateRolePermissions(
      RolePermissionConfigEntity(roleKey = "SUPER_ADMIN", canCreateAssets = true, canPublishAssets = true, canSendAssets = true)
    )
    repository.roleAssets.updateRolePermissions(
      RolePermissionConfigEntity(roleKey = "BD", canCreateAssets = false, canPublishAssets = false, canSendAssets = true)
    )

    // 1. Assistant Official CAN send sharedFrame to Manager & AO, CANNOT send to SA/BD/User, CANNOT send mgrStoreFrame
    repository.loginWithGoogle("mao@livo.test", "Multi AO", "")
    assertTrue(repository.roleAssets.sendRoleAssetToUser(mgrUser.livoId, sharedFrame.assetId).isSuccess)
    assertTrue(repository.roleAssets.sendRoleAssetToUser(aoUser.livoId, sharedFrame.assetId).isSuccess)
    assertTrue(repository.roleAssets.sendRoleAssetToUser(saUser.livoId, sharedFrame.assetId).exceptionOrNull() is SecurityException)
    assertTrue(repository.roleAssets.sendRoleAssetToUser(bdUser.livoId, sharedFrame.assetId).exceptionOrNull() is SecurityException)
    assertTrue(repository.roleAssets.sendRoleAssetToUser(normalUser.livoId, sharedFrame.assetId).exceptionOrNull() is SecurityException)
    assertTrue(repository.roleAssets.sendRoleAssetToUser(mgrUser.livoId, mgrStoreFrame.assetId).exceptionOrNull() is SecurityException)

    // 2. Manager CAN send both sharedFrame and mgrStoreFrame
    repository.loginWithGoogle("mmgr@livo.test", "Multi Mgr", "")
    assertTrue(repository.roleAssets.sendRoleAssetToUser(aoUser.livoId, sharedFrame.assetId).isSuccess)
    assertTrue(repository.roleAssets.sendRoleAssetToUser(normalUser.livoId, mgrStoreFrame.assetId).isSuccess)

    // 3. Super Admin and BD CANNOT send sharedFrame (even with canSendAssets = true) because they were NOT selected
    repository.loginWithGoogle("msa@livo.test", "Multi SA", "")
    assertTrue(repository.roleAssets.sendRoleAssetToUser(aoUser.livoId, sharedFrame.assetId).exceptionOrNull() is SecurityException)
    repository.loginWithGoogle("mbd@livo.test", "Multi BD", "")
    assertTrue(repository.roleAssets.sendRoleAssetToUser(mgrUser.livoId, sharedFrame.assetId).exceptionOrNull() is SecurityException)

    // 4. Normal user CAN buy mgrStoreFrame from Store, CANNOT buy sharedFrame
    repository.loginWithGoogle("muser@livo.test", "Multi User", "")
    assertTrue(repository.roleAssets.purchaseStoreRoleAsset(sharedFrame.assetId).exceptionOrNull() is SecurityException)
    assertTrue(repository.roleAssets.purchaseStoreRoleAsset(mgrStoreFrame.assetId).isSuccess)
  }

  @Test
  fun multiSelectRolePickerKeepsPreviousSelections() {
    runBlocking { signInAsOfficial() }

    composeRule.setContent {
      RoleBasedAssetStudioView(repository = repository, lockedTargetRole = null)
    }

    // Default starts with 1 role selected (Assistant Official)
    composeRule.onNodeWithText("1. Select Target Roles (1 selected)").assertIsDisplayed()

    // Select Manager and BD without deselecting Assistant Official
    composeRule.onNodeWithTag("role_tab_MANAGER").performClick()
    composeRule.onNodeWithText("1. Select Target Roles (2 selected)").assertIsDisplayed()

    composeRule.onNodeWithTag("role_tab_BD").performClick()
    composeRule.onNodeWithText("1. Select Target Roles (3 selected)").assertIsDisplayed()
    composeRule.onNodeWithText("Target Roles (3): Assistant Official, Manager, BD").assertIsDisplayed()

    // Typing an asset name and selecting another role must NOT wipe the form
    composeRule.onNodeWithTag("role_asset_name_input").performTextInput("Royal Multi Frame")
    composeRule.onNodeWithTag("role_tab_STORE").performClick()
    composeRule.onNodeWithText("1. Select Target Roles (4 selected)").assertIsDisplayed()
    composeRule.onNodeWithText("Royal Multi Frame").assertIsDisplayed()

    // Select All picks all 5 roles
    composeRule.onNodeWithTag("role_select_all_btn").performClick()
    composeRule.onNodeWithText("1. Select Target Roles (5 selected)").assertIsDisplayed()

    // Deselecting one role reduces count cleanly while keeping the other 4
    composeRule.onNodeWithTag("role_tab_SUPER_ADMIN").performClick()
    composeRule.onNodeWithText("1. Select Target Roles (4 selected)").assertIsDisplayed()
  }
}
