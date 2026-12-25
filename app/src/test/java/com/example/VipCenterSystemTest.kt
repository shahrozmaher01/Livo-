package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LivoDatabase
import com.example.data.model.CoinWalletEntity
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.data.repository.VipEngine
import com.example.data.repository.VipEntitlementRepository
import com.example.data.repository.VipOutfitCategory
import com.example.data.repository.VipPrivilegeCatalog
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VipCenterSystemTest {

  private lateinit var db: LivoDatabase
  private lateinit var entitlements: VipEntitlementRepository
  private lateinit var engine: VipEngine
  private var activeUser: UserEntity? = null

  private val sender = UserEntity(
    id = "u_sender",
    livoId = 100001L,
    nickname = "RoyalSender",
    email = "sender@example.com",
    avatarUrl = "",
    role = UserRole.USER
  )
  private val recipient = UserEntity(
    id = "u_recipient",
    livoId = 200002L,
    nickname = "LuckyFriend",
    email = "recipient@example.com",
    avatarUrl = "",
    role = UserRole.USER
  )

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    db = Room.inMemoryDatabaseBuilder(context, LivoDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    entitlements = VipEntitlementRepository(context = null)
    activeUser = sender
    engine = VipEngine(
      database = db,
      getCurrentUser = { activeUser },
      onUserMutated = { id ->
        if (activeUser?.id == id) activeUser = db.userDao().getUserById(id)
      },
      cloudWriters = { null },
      entitlements = entitlements
    )
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun purchaseVip_deductsOnceAndUnlocksAll9BackpackItems() = runTest {
    db.userDao().insertUser(sender)
    db.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = sender.id, balance = 1_000_000L))
    engine.ensureDefaultsSeeded()

    val res = engine.purchaseOrUpgradeVip(targetLevel = 2, durationDays = 30)
    assertTrue(res.isSuccess)
    assertEquals(2, engine.getActiveVipLevel(sender.id))

    // Single coin deduction check (VIP2 30d = 120,000 coins)
    val walletAfter = db.walletDao().getWallet(sender.id)!!
    assertEquals(880_000L, walletAfter.balance)
    assertEquals(120_000L, walletAfter.totalSpent)

    // All 9 outfit categories unlocked in Backpack
    val inv = db.growthAndBannerDao().getVipInventory(sender.id)
    assertEquals(9, inv.size)
    val unlockedCategories = inv.map { it.itemCategory }.toSet()
    VipOutfitCategory.ordered.forEach { cat ->
      assertTrue("Missing VIP category ${cat.itemCategory}", cat.itemCategory in unlockedCategories)
    }
  }

  @Test
  fun purchaseVip_rejectsInsufficientBalanceWithoutUnlocking() = runTest {
    db.userDao().insertUser(sender)
    db.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = sender.id, balance = 5_000L))
    engine.ensureDefaultsSeeded()

    val res = engine.purchaseOrUpgradeVip(targetLevel = 3, durationDays = 30)
    assertTrue(res.isFailure)
    assertEquals(5_000L, db.walletDao().getWallet(sender.id)!!.balance)
    assertTrue(db.growthAndBannerDao().getVipInventory(sender.id).isEmpty())
  }

  @Test
  fun giftVip_deductsSenderOnceAndActivatesOnlyOnRecipientWithAll9Items() = runTest {
    db.userDao().insertUser(sender)
    db.userDao().insertUser(recipient)
    db.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = sender.id, balance = 500_000L))
    db.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = recipient.id, balance = 10_000L))
    engine.ensureDefaultsSeeded()

    // Self-gift must fail
    val selfRes = engine.giftVipToUser(sender.livoId, 1, 30)
    assertTrue(selfRes.isFailure)

    // Gift VIP 1 (30d = 50,000) to recipient
    val giftRes = engine.giftVipToUser(recipient.livoId, 1, 30)
    assertTrue(giftRes.isSuccess)

    // Sender charged once, recipient untouched
    assertEquals(450_000L, db.walletDao().getWallet(sender.id)!!.balance)
    assertEquals(10_000L, db.walletDao().getWallet(recipient.id)!!.balance)

    // Recipient active & has all 9 items; sender has NONE
    assertEquals(0, engine.getActiveVipLevel(sender.id))
    assertEquals(1, engine.getActiveVipLevel(recipient.id))
    assertTrue(db.growthAndBannerDao().getVipInventory(sender.id).isEmpty())
    assertEquals(9, db.growthAndBannerDao().getVipInventory(recipient.id).size)

    // Lower-tier gift cannot downgrade recipient
    val lowerRes = engine.giftVipToUser(recipient.livoId, 1, 7) // same tier extends OK
    assertTrue(lowerRes.isSuccess)
    val upgradeRes = engine.giftVipToUser(recipient.livoId, 3, 30)
    assertTrue(upgradeRes.isSuccess)
    val downgradeRes = engine.giftVipToUser(recipient.livoId, 2, 30)
    assertTrue(downgradeRes.isFailure)
  }

  @Test
  fun equipAndExpire_preservesNonVipPermanentItems() = runTest {
    val userWithPermFrame = sender.copy(equippedFrameId = "vip_frame_1")
    db.userDao().insertUser(userWithPermFrame)
    db.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = sender.id, balance = 500_000L))
    engine.ensureDefaultsSeeded()
    activeUser = userWithPermFrame

    assertTrue(engine.purchaseOrUpgradeVip(1, 30).isSuccess)
    assertTrue(engine.equipVipInventoryItem("vip_frame_1").isSuccess)
    assertTrue(engine.equipVipInventoryItem("vip_ride_1").isSuccess)
    assertEquals("vip_frame_1", db.userDao().getUserById(sender.id)!!.equippedFrameId)
    assertEquals("vip_ride_1", entitlements.getExtras(sender.id).equippedRideId)

    // Simulate expiration after 31 days
    val future = System.currentTimeMillis() + 31L * 86_400_000L
    engine.evaluateExpirations(now = future)
    assertEquals("frame_none", db.userDao().getUserById(sender.id)!!.equippedFrameId)
    assertEquals("", entitlements.getExtras(sender.id).equippedRideId)

    // Non-VIP frame is untouched when VIP expires
    val permUser = db.userDao().getUserById(sender.id)!!.copy(equippedFrameId = "perm_gold_frame")
    db.userDao().updateUser(permUser)
    engine.evaluateExpirations(now = future + 1000L)
    assertEquals("perm_gold_frame", db.userDao().getUserById(sender.id)!!.equippedFrameId)
  }

  @Test
  fun privilegesAndDailyCoins_enforceTierGatesAnd24hCooldown() = runTest {
    db.userDao().insertUser(sender)
    db.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = sender.id, balance = 500_000L))
    engine.ensureDefaultsSeeded()

    // Non-VIP cannot toggle Anti-Invite or claim daily coins
    assertTrue(entitlements.setPrivilegeToggle(sender.id, "ANTI_INVITE", true, activeVipLevel = 0).isFailure)
    assertTrue(engine.claimDailyVipCoins().isFailure)

    // Purchase VIP 3 -> Anti-Invite unlocks, Anti-Kick (VIP 5) stays locked
    assertTrue(engine.purchaseOrUpgradeVip(3, 30).isSuccess)
    assertTrue(entitlements.setPrivilegeToggle(sender.id, "ANTI_INVITE", true, activeVipLevel = 3).isSuccess)
    assertTrue(entitlements.setPrivilegeToggle(sender.id, "ANTI_KICK", true, activeVipLevel = 3).isFailure)

    // Daily Coins idempotency within 24 hours
    val t0 = System.currentTimeMillis()
    val balanceBeforeClaim = db.walletDao().getWallet(sender.id)!!.balance
    val firstClaim = engine.claimDailyVipCoins(now = t0)
    assertTrue(firstClaim.isSuccess)
    assertEquals(VipPrivilegeCatalog.dailyCoinsForLevel(3), firstClaim.getOrNull())
    assertEquals(balanceBeforeClaim + 5_000L, db.walletDao().getWallet(sender.id)!!.balance)

    val secondClaim = engine.claimDailyVipCoins(now = t0 + 3_600_000L)
    assertTrue(secondClaim.isFailure)
    assertFalse(entitlements.getExtras(sender.id).canClaimDailyCoins(3, t0 + 3_600_000L))

    val nextDayClaim = engine.claimDailyVipCoins(now = t0 + 86_400_000L)
    assertTrue(nextDayClaim.isSuccess)
  }

  @Test
  fun roleCeilings_areStrictlyPreserved() = runTest {
    assertEquals(7, engine.getMaxVipLevelAllowedForActor(sender.copy(role = UserRole.OFFICIAL)))
    assertEquals(5, engine.getMaxVipLevelAllowedForActor(sender.copy(role = UserRole.MANAGER)))
    assertEquals(4, engine.getMaxVipLevelAllowedForActor(sender.copy(role = UserRole.SUPER_ADMIN)))
    assertEquals(3, engine.getMaxVipLevelAllowedForActor(sender.copy(role = UserRole.BD)))
  }

  @Test
  fun permanentCustomItem_survivesVipExpirationAndCanUnequipAndReEquip() = runTest {
    val officialAdmin = sender.copy(id = "u_admin", livoId = 999999L, role = UserRole.OFFICIAL)
    db.userDao().insertUser(officialAdmin)
    db.userDao().insertUser(recipient)
    db.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = recipient.id, balance = 500_000L))
    engine.ensureDefaultsSeeded()

    // Official grants a permanent custom VIP 2 Ice Dragon frame to recipient
    activeUser = officialAdmin
    val permCfg = com.example.data.repository.VipCustomItemConfig(
      itemId = "vip_perm_ice_frame",
      name = "Eternal Ice Dragon Frame",
      category = VipOutfitCategory.AVATAR_FRAME.itemCategory,
      vipLevel = 2,
      isPermanent = true,
      priceCoins = 0L
    )
    assertTrue(engine.adminGrantCustomItemToUser(recipient.livoId, permCfg).isSuccess)

    // Switch to recipient: wear -> unequip -> item stays in Backpack -> wear again
    activeUser = recipient
    assertTrue(engine.equipVipInventoryItem("vip_perm_ice_frame").isSuccess)
    assertEquals("vip_perm_ice_frame", db.userDao().getUserById(recipient.id)!!.equippedFrameId)

    assertTrue(engine.unequipVipInventoryItem("vip_perm_ice_frame").isSuccess)
    assertTrue(db.growthAndBannerDao().getVipInventory(recipient.id).any { it.itemId == "vip_perm_ice_frame" })
    assertTrue(engine.equipVipInventoryItem("vip_perm_ice_frame").isSuccess)

    // Even after 10 years, permanent item remains equippable
    val farFuture = System.currentTimeMillis() + 3650L * 86_400_000L
    engine.evaluateExpirations(now = farFuture)
    val stored = db.growthAndBannerDao().getVipInventory(recipient.id).first { it.itemId == "vip_perm_ice_frame" }
    assertEquals(VipEntitlementRepository.PERMANENT_EXPIRES_AT, stored.expiresAt)

    // Admin can revoke individual item when necessary
    activeUser = officialAdmin
    assertTrue(engine.adminRevokeVipItem(recipient.livoId, "vip_perm_ice_frame", "Policy test").isSuccess)
    activeUser = recipient
    assertTrue(engine.equipVipInventoryItem("vip_perm_ice_frame").isFailure)
  }

  @Test
  fun vipTierThemes_haveUniqueAccentsAcrossAll7Tiers() {
    val accents = (1..7).map { com.example.ui.screens.vip.VipTierThemes.forLevel(it).accentPrimary }.toSet()
    assertEquals(7, accents.size)
  }

  @Test
  fun vip4AndVip5PrivilegeThresholds_matchReferenceProgression() = runTest {
    db.userDao().insertUser(sender)
    db.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = sender.id, balance = 10_000_000L))
    engine.ensureDefaultsSeeded()

    // VIP 4: Invisible unlocked; Anonymous Rank and Store Discount still locked
    assertTrue(entitlements.setPrivilegeToggle(sender.id, "INVISIBLE", true, activeVipLevel = 4).isSuccess)
    assertTrue(entitlements.setPrivilegeToggle(sender.id, "ANONYMOUS_RANK", true, activeVipLevel = 4).isFailure)
    assertEquals(0, VipPrivilegeCatalog.storeDiscountPercentForLevel(4))

    // VIP 5: Anonymous Rank and Store Discount (10%) unlocked
    assertTrue(entitlements.setPrivilegeToggle(sender.id, "ANONYMOUS_RANK", true, activeVipLevel = 5).isSuccess)
    assertEquals(10, VipPrivilegeCatalog.storeDiscountPercentForLevel(5))
    assertEquals(15, VipPrivilegeCatalog.storeDiscountPercentForLevel(6))
    assertEquals(20, VipPrivilegeCatalog.storeDiscountPercentForLevel(7))

    // Synthetic bubble and voice wave resolve strictly for valid VIP prefixes
    val bubble4 = com.example.ui.screens.vip.VipTierThemes.syntheticChatBubble("vip_bubble_4")
    val wave5 = com.example.ui.screens.vip.VipTierThemes.syntheticSoundWave("vip_voice_wave_5")
    assertTrue(bubble4 != null && bubble4.isVipOnly && bubble4.name.contains("VIP 4"))
    assertTrue(wave5 != null && wave5.name.contains("VIP 5"))
    assertEquals(null, com.example.ui.screens.vip.VipTierThemes.syntheticChatBubble("regular_bubble_1"))
    assertEquals(null, com.example.ui.screens.vip.VipTierThemes.syntheticSoundWave("regular_wave_1"))
  }

  @Test
  fun vipThemeTitles_matchVip4SapphireAndVip5MoltenFire() {
    val vip4 = com.example.ui.screens.vip.VipTierThemes.forLevel(4)
    val vip5 = com.example.ui.screens.vip.VipTierThemes.forLevel(5)
    assertEquals("Royal Sapphire Dragon", vip4.title)
    assertEquals("Molten Fire Dragon", vip5.title)
    assertTrue(vip4.buttonMid != vip5.buttonMid)
  }

  @Test
  fun vip6AndVip7_themesPricingPrivilegesAndFullLifecycle() = runTest {
    db.userDao().insertUser(sender)
    db.userDao().insertUser(recipient)
    db.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = sender.id, balance = 30_000_000L))
    db.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = recipient.id, balance = 0L))
    engine.ensureDefaultsSeeded()

    // VIP6 = Crimson Red-Gold, VIP7 = Imperial Purple-Gold
    val vip6Theme = com.example.ui.screens.vip.VipTierThemes.forLevel(6)
    val vip7Theme = com.example.ui.screens.vip.VipTierThemes.forLevel(7)
    assertEquals("Crimson Flame Dragon", vip6Theme.title)
    assertEquals("Imperial Violet Dragon", vip7Theme.title)

    // Exact renewal discount ratios matching reference videos
    assertEquals(3_450_000L, engine.calculateRenewalPrice(6, 4_025_000L))
    assertEquals(5_175_000L, engine.calculateRenewalPrice(7, 5_750_000L))

    // All 17 privileges unlocked at VIP6 and VIP7
    VipPrivilegeCatalog.all.forEach { spec ->
      assertTrue("VIP6 should unlock ${spec.key}", 6 >= spec.minVipLevel)
      assertTrue("VIP7 should unlock ${spec.key}", 7 >= spec.minVipLevel)
    }

    // Purchase VIP6 (4,025,000) -> all 9 items in Backpack
    assertTrue(engine.purchaseOrUpgradeVip(6, 30).isSuccess)
    assertEquals(6, engine.getActiveVipLevel(sender.id))
    assertEquals(9, db.growthAndBannerDao().getVipInventory(sender.id).size)
    assertEquals(25_975_000L, db.walletDao().getWallet(sender.id)!!.balance)

    // Renew VIP6 -> charges discounted renewal price (3,450,000), extends expiry
    val expBeforeRenew = db.growthAndBannerDao().getUserVip(sender.id)!!.expiresAt
    assertTrue(engine.purchaseOrUpgradeVip(6, 30).isSuccess)
    val expAfterRenew = db.growthAndBannerDao().getUserVip(sender.id)!!.expiresAt
    assertTrue(expAfterRenew > expBeforeRenew)
    assertEquals(22_525_000L, db.walletDao().getWallet(sender.id)!!.balance)

    // Gift VIP7 to recipient -> sender charged full 5,750,000 (no renewal discount!)
    assertTrue(engine.giftVipToUser(recipient.livoId, 7, 30).isSuccess)
    assertEquals(16_775_000L, db.walletDao().getWallet(sender.id)!!.balance)
    assertEquals(7, engine.getActiveVipLevel(recipient.id))
    assertEquals(9, db.growthAndBannerDao().getVipInventory(recipient.id).size)

    // Recipient equips and unequips VIP7 frame, badge, profile card, bubble, entrance, voice wave safely
    activeUser = recipient
    val vip7Ids = listOf(
      "vip_frame_7", "vip_badge_7", "vip_profile_card_7",
      "vip_bubble_7", "vip_entrance_7", "vip_voice_wave_7"
    )
    vip7Ids.forEach { itemId ->
      assertTrue("Equip failed for $itemId", engine.equipVipInventoryItem(itemId).isSuccess)
      assertTrue("Unequip failed for $itemId", engine.unequipVipInventoryItem(itemId).isSuccess)
    }
    // All 9 items remain owned after unequipping
    assertEquals(9, db.growthAndBannerDao().getVipInventory(recipient.id).size)

    // Custom VIP item preserves isGiftable flag
    val customItem = com.example.data.repository.VipCustomItemConfig(
      itemId = "vip7_custom_aura",
      name = "Twin Dragon Aura",
      category = VipOutfitCategory.RIDE.itemCategory,
      vipLevel = 7,
      isPermanent = true,
      isGiftable = false
    )
    entitlements.saveCustomItem(customItem)
    assertFalse(entitlements.getCustomItems().first { it.itemId == "vip7_custom_aura" }.isGiftable)
  }
}
