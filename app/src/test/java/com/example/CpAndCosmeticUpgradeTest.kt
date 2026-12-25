package com.example

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.audio.VoiceEngine
import com.example.data.local.LivoDatabase
import com.example.data.model.AdminBadgeConfigEntity
import com.example.data.model.ChatBubbleEntity
import com.example.data.model.CoinWalletEntity
import com.example.data.model.CoupleRelationshipEntity
import com.example.data.model.CpCardDesignEntity
import com.example.data.model.CpLevelDesignEntity
import com.example.data.model.DynamicGiftEntity
import com.example.data.model.EntryEffectEntity
import com.example.data.model.FloatingScreenEntity
import com.example.data.model.ProfileCardEntity
import com.example.data.model.RoomCategory
import com.example.data.model.RoomEntryEvent
import com.example.data.model.RoomGiftAnimationEvent
import com.example.data.model.SUPER_OFFICIAL_ADMIN_LIVO_ID
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.data.repository.LivoRepository
import com.example.data.repository.assignCosmeticToUserByLivoId
import com.example.data.repository.equipChatBubble
import com.example.data.repository.equipFloatingScreen
import com.example.data.repository.equipProfileCard
import com.example.data.repository.removeCosmeticFromUserByLivoId
import com.example.data.repository.saveFloatingScreen
import com.example.data.repository.saveProfileCard
import com.example.ui.components.AdminBadge
import com.example.ui.components.CompactCpProfileBadge
import com.example.ui.components.FullCpRelationshipCard
import com.example.ui.components.resolveBubbleTextColor
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
class CpAndCosmeticUpgradeTest {

  @get:Rule
  val composeTestRule = createComposeRule()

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
      val master = UserEntity(
        id = "uid_official_cp_test",
        livoId = SUPER_OFFICIAL_ADMIN_LIVO_ID,
        email = "official_cp@livo.app",
        nickname = "Official Master",
        avatarUrl = "",
        role = UserRole.OFFICIAL,
        isVerified = true,
        profileCompleted = true,
        level = 100
      )
      database.userDao().insertUser(master)
      database.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = master.id, balance = 10_000_000L))
      repository.switchAccount(master.id)
      officialUser = master
    }
  }

  @After
  fun tearDown() {
    repository.shutdown()
    Thread.sleep(100)
    database.close()
  }

  private suspend fun createUser(name: String, livoId: Long, role: UserRole = UserRole.USER): UserEntity {
    val user = UserEntity(
      id = "usr_$livoId",
      livoId = livoId,
      email = "${name.lowercase().replace(" ", "_")}@livo.test",
      nickname = name,
      avatarUrl = "",
      role = role,
      profileCompleted = true,
      level = 12
    )
    database.userDao().insertUser(user)
    database.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = user.id, balance = 500_000L))
    return user
  }

  @Test
  fun testCpPerLevelDesignIsolation() = runBlocking {
    repository.cp.ensureDefaultsSeeded()
    val lvl1Before = repository.cp.observeCpLevelDesign(1).first()!!
    val lvl3Before = repository.cp.observeCpLevelDesign(3).first()!!

    val customLv2 = CpLevelDesignEntity(
      level = 2,
      levelTitle = "Crimson Bond Lv.2",
      borderColorHex = 0xFFFF0000L,
      primaryColorHex = 0xFFDC2626L,
      heartColorHex = 0xFFF43F5EL,
      animationStyle = "GOLDEN_SHIMMER"
    )
    repository.cp.saveCpLevelDesign(customLv2).getOrThrow()

    val lvl1After = repository.cp.observeCpLevelDesign(1).first()!!
    val lvl2After = repository.cp.observeCpLevelDesign(2).first()!!
    val lvl3After = repository.cp.observeCpLevelDesign(3).first()!!

    assertEquals("Crimson Bond Lv.2", lvl2After.levelTitle)
    assertEquals(0xFFFF0000L, lvl2After.borderColorHex)
    assertEquals(lvl1Before.borderColorHex, lvl1After.borderColorHex)
    assertEquals(lvl1Before.levelTitle, lvl1After.levelTitle)
    assertEquals(lvl3Before.borderColorHex, lvl3After.borderColorHex)
    assertEquals(lvl3Before.levelTitle, lvl3After.levelTitle)
  }

  @Test
  fun testAiDraftIsolationUntilExplicitPublish() = runBlocking {
    repository.cp.ensureDefaultsSeeded()
    val lvl4Original = repository.cp.observeCpLevelDesign(4).first()!!

    // Even if caller passes status = "PUBLISHED", saveCpCardDesignDraft must enforce "DRAFT"
    val aiDraft = CpCardDesignEntity(
      designId = "cp_des_ai_test_1",
      name = "AI Aurora Gold Lv.4",
      targetLevel = 4,
      status = "PUBLISHED",
      borderColorHex = 0xFF00FFAAAL,
      primaryColorHex = 0xFF14B8A6L,
      aiPrompt = "Emerald aurora couple frame"
    )
    repository.cp.saveCpCardDesignDraft(aiDraft).getOrThrow()

    val savedDraft = repository.cp.observeAllCpCardDesigns().first().first { it.designId == aiDraft.designId }
    assertEquals("DRAFT", savedDraft.status)

    // Active Lv.4 design must remain untouched while draft is unpublished
    val lvl4StillOriginal = repository.cp.observeCpLevelDesign(4).first()!!
    assertEquals(lvl4Original.levelTitle, lvl4StillOriginal.levelTitle)
    assertEquals(lvl4Original.borderColorHex, lvl4StillOriginal.borderColorHex)

    // Explicit publish copies design to cp_level_designs[4]
    repository.cp.publishCpDesignToLevel(aiDraft.designId, 4).getOrThrow()
    val publishedDraft = repository.cp.observeAllCpCardDesigns().first().first { it.designId == aiDraft.designId }
    val lvl4Published = repository.cp.observeCpLevelDesign(4).first()!!
    assertEquals("PUBLISHED", publishedDraft.status)
    assertEquals("AI Aurora Gold Lv.4", lvl4Published.levelTitle)
    assertEquals(0xFF00FFAAAL, lvl4Published.borderColorHex)
  }

  @Test
  fun testActiveOnlyCpCardAndCompactBadgeUiGating() {
    val activeCp = CoupleRelationshipEntity(
      relationshipId = "cp_rel_active_ui",
      partnerOneId = "u1",
      partnerOneLivoId = 1001L,
      partnerOneName = "Aria",
      partnerTwoId = "u2",
      partnerTwoLivoId = 1002L,
      partnerTwoName = "Zane",
      relationshipTitle = "Eternal CP",
      status = "ACTIVE",
      coupleLevel = 2,
      anniversaryAt = System.currentTimeMillis() - (166L * 86_400_000L)
    )
    val endedCp = activeCp.copy(relationshipId = "cp_rel_ended_ui", status = "ENDED")
    val showActiveState = androidx.compose.runtime.mutableStateOf(false)

    composeTestRule.setContent {
      MyApplicationTheme {
        Column {
          if (!showActiveState.value) {
            // Null and ENDED must render nothing
            FullCpRelationshipCard(relationship = null)
            CompactCpProfileBadge(relationship = null)
            FullCpRelationshipCard(relationship = endedCp)
            CompactCpProfileBadge(relationship = endedCp)
          } else {
            FullCpRelationshipCard(
              relationship = activeCp,
              levelDesign = CpLevelDesignEntity(level = 2, levelTitle = "Sweethearts Lv.2")
            )
            CompactCpProfileBadge(relationship = activeCp)
          }
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("full_cp_relationship_card").assertDoesNotExist()
    composeTestRule.onNodeWithTag("compact_cp_profile_badge").assertDoesNotExist()

    // Toggle to ACTIVE relationship
    composeTestRule.runOnUiThread { showActiveState.value = true }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("full_cp_relationship_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("full_cp_card_level_badge").assertIsDisplayed()
    composeTestRule.onNodeWithTag("full_cp_card_duration").assertIsDisplayed()
    composeTestRule.onNodeWithTag("compact_cp_profile_badge").assertIsDisplayed()
    composeTestRule.onNodeWithText("166 Days", useUnmergedTree = true).assertIsDisplayed()
  }

  @Test
  fun testAdminBadgeStrictRoleGating() {
    val cfg = AdminBadgeConfigEntity(isEnabled = true)

    composeTestRule.setContent {
      MyApplicationTheme {
        Column {
          AdminBadge(role = UserRole.USER, badgeConfig = cfg, testTag = "badge_user")
          AdminBadge(role = UserRole.HOST, badgeConfig = cfg, testTag = "badge_host")
          AdminBadge(role = UserRole.ADMIN, badgeConfig = cfg, testTag = "badge_admin")
          AdminBadge(role = UserRole.ADMIN_LEADER, badgeConfig = cfg, testTag = "badge_leader")
          AdminBadge(role = UserRole.SUPER_ADMIN, badgeConfig = cfg, testTag = "badge_super")
          AdminBadge(role = UserRole.OFFICIAL, badgeConfig = cfg, testTag = "badge_official")
        }
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("badge_user").assertDoesNotExist()
    composeTestRule.onNodeWithTag("badge_host").assertDoesNotExist()
    composeTestRule.onNodeWithTag("badge_admin").assertIsDisplayed()
    composeTestRule.onNodeWithTag("badge_leader").assertIsDisplayed()
    composeTestRule.onNodeWithTag("badge_super").assertIsDisplayed()
    composeTestRule.onNodeWithTag("badge_official").assertIsDisplayed()
  }

  @Test
  fun testNinePatchBubbleTextContrastResolution() {
    val darkThemeBubble = ChatBubbleEntity(
      bubbleId = "bbl_light_bg",
      name = "Snow Cloud",
      mediaUrl = "",
      textTheme = "DARK",
      textColorHex = 0xFFFFFFFFL
    )
    val lightThemeBubble = ChatBubbleEntity(
      bubbleId = "bbl_dark_bg",
      name = "Obsidian Neon",
      mediaUrl = "",
      textTheme = "LIGHT",
      textColorHex = 0xFF000000L
    )
    val customThemeBubble = ChatBubbleEntity(
      bubbleId = "bbl_custom",
      name = "Gold Text",
      mediaUrl = "",
      textTheme = "CUSTOM",
      textColorHex = 0xFFFACC15L
    )

    assertEquals(Color(0xFF111827), resolveBubbleTextColor(darkThemeBubble))
    assertEquals(Color.White, resolveBubbleTextColor(lightThemeBubble))
    assertEquals(Color(0xFFFACC15L), resolveBubbleTextColor(customThemeBubble))
    assertEquals(Color.White, resolveBubbleTextColor(null))
  }

  @Test
  fun testCosmeticStoreEquipAndRemoveByLivoId() = runBlocking {
    val member = createUser("CosmeticTester", 40001001L)

    val profileCard = ProfileCardEntity(
      cardId = "pcard_royal_aurora",
      name = "Royal Aurora Card",
      isFree = true
    )
    val floatingScreen = FloatingScreenEntity(
      screenId = "flt_starlight_banner",
      name = "Starlight Float",
      isFree = true
    )
    val bubble = ChatBubbleEntity(
      bubbleId = "bbl_jade_whisper",
      name = "Jade Whisper",
      mediaUrl = "",
      textTheme = "DARK",
      isFree = true
    )
    repository.managerAssets.saveProfileCard(profileCard).getOrThrow()
    repository.managerAssets.saveFloatingScreen(floatingScreen).getOrThrow()
    repository.managerAssets.saveBubble(bubble).getOrThrow()

    repository.switchAccount(member.id)
    repository.managerAssets.equipProfileCard(profileCard.cardId).getOrThrow()
    repository.managerAssets.equipFloatingScreen(floatingScreen.screenId).getOrThrow()
    repository.managerAssets.equipChatBubble(bubble.bubbleId).getOrThrow()

    val equipped = database.userDao().getUserById(member.id)!!
    assertEquals(profileCard.cardId, equipped.equippedProfileCardId)
    assertEquals(floatingScreen.screenId, equipped.equippedFloatingScreenId)
    assertEquals(bubble.bubbleId, equipped.chatBubbleId)

    // Assign and remove cleanly by Livo ID
    repository.switchAccount(officialUser.id)
    repository.managerAssets.removeCosmeticFromUserByLivoId(member.livoId, "PROFILE_CARD", profileCard.cardId).getOrThrow()
    repository.managerAssets.removeCosmeticFromUserByLivoId(member.livoId, "FLOATING_SCREEN", floatingScreen.screenId).getOrThrow()
    repository.managerAssets.removeCosmeticFromUserByLivoId(member.livoId, "BUBBLE", bubble.bubbleId).getOrThrow()

    val cleared = database.userDao().getUserById(member.id)!!
    assertEquals("", cleared.equippedProfileCardId)
    assertEquals("", cleared.equippedFloatingScreenId)
    assertEquals("", cleared.chatBubbleId)

    // Re-assign by Livo ID works as well
    repository.managerAssets.assignCosmeticToUserByLivoId(member.livoId, "PROFILE_CARD", profileCard.cardId).getOrThrow()
    assertEquals(profileCard.cardId, database.userDao().getUserById(member.id)!!.equippedProfileCardId)
  }

  @Test
  fun testRoomEntryCooldownAndGiftAnimationPropagation() = runBlocking {
    val entrant = createUser("RoyalEntrant", 40002001L)
    val recipient = createUser("GiftReceiver", 40002002L)

    val entryEffect = EntryEffectEntity(
      effectId = "eff_phoenix_test",
      name = "Phoenix Flame",
      entryBannerImageUrl = "https://cdn.livo.app/phoenix.gif",
      entryEffectVideoUrl = "https://cdn.livo.app/phoenix.mp4",
      isFree = true,
      durationSec = 5
    )
    repository.managerAssets.saveEntryEffect(entryEffect).getOrThrow()
    repository.switchAccount(entrant.id)
    repository.managerAssets.assignDecorationToUser(
      targetUserId = entrant.id,
      assetType = "ENTRY_EFFECT",
      assetId = entryEffect.effectId,
      assetName = entryEffect.name,
      durationDays = -1
    ).getOrThrow()

    val capturedEntryEvents = mutableListOf<RoomEntryEvent>()
    val entryJob = launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
      repository.roomEntryEvents.collect { capturedEntryEvents += it }
    }

    val room = repository.openOrCreateMyRoom("Entry & Gift Stage", RoomCategory.MUSIC).getOrThrow()
    // Join room (or trigger entry check) -> first entry emits 1 event
    repository.joinRoom(room.id)
    repository.publishRoomEntryEventIfEligible(room.id)
    delay(40)
    val countAfterFirst = capturedEntryEvents.count { it.roomId == room.id && it.userId == entrant.id }
    assertEquals(1, countAfterFirst)

    // Second trigger within 30s cooldown is suppressed
    val secondAllowed = repository.publishRoomEntryEventIfEligible(room.id)
    delay(40)
    assertFalse(secondAllowed)
    assertEquals(1, capturedEntryEvents.count { it.roomId == room.id && it.userId == entrant.id })
    entryJob.cancel()

    // Seed animated gift and verify iconUrl + animationBase64 + animationMimeType propagate
    val animGift = DynamicGiftEntity(
      id = "gift_anim_dragon",
      name = "Golden Dragon",
      categoryId = "cat_special",
      categoryName = "Special",
      giftType = "ANIMATED",
      coinPrice = 1_000L,
      iconEmoji = "🐉",
      iconUrl = "https://cdn.livo.app/dragon_icon.gif",
      animationBase64 = "data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7",
      animationMimeType = "image/gif",
      animationType = "FULLSCREEN_SHOW",
      animationDurationSec = 4
    )
    database.giftSystemDao().upsertGift(animGift)

    val capturedGiftEvents = mutableListOf<RoomGiftAnimationEvent>()
    val giftJob = launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
      repository.giftEngine.roomGiftAnimations.collect { capturedGiftEvents += it }
    }

    repository.sendGift(
      receiverId = recipient.id,
      giftId = animGift.id,
      count = 1,
      idempotencyKey = "TX-ANIM-DRAGON-1"
    ).getOrThrow()
    delay(50)

    val emitted = capturedGiftEvents.firstOrNull { it.giftId == animGift.id }
    assertNotNull(emitted)
    assertEquals("https://cdn.livo.app/dragon_icon.gif", emitted!!.iconUrl)
    assertEquals(animGift.animationBase64, emitted.animationBase64)
    assertEquals("image/gif", emitted.animationMimeType)
    assertEquals(room.id, emitted.roomId)
    giftJob.cancel()
  }

  @Test
  fun testCpLevelsOneToThreeStrictlyEnforced() = runBlocking {
    repository.cp.ensureDefaultsSeeded()

    // Strictly 3 tiers matching the reference video
    assertEquals(3, com.example.data.model.CpCatalog.MAX_LEVEL)
    assertEquals(3, com.example.data.model.CpCatalog.tiers.size)
    assertEquals(listOf("Simple Love", "Sweet Love", "Torrid Love"), com.example.data.model.CpCatalog.tiers.map { it.title })
    assertEquals(listOf(10_000L, 200_000L, 1_000_000L), com.example.data.model.CpCatalog.tiers.map { it.minThreshold })
    assertEquals("10,000–199,999", com.example.data.model.CpCatalog.thresholdRangeLabel(1))
    assertEquals("200,000–999,999", com.example.data.model.CpCatalog.thresholdRangeLabel(2))
    assertEquals("1,000,000–9,999,999", com.example.data.model.CpCatalog.thresholdRangeLabel(3))

    val configs = repository.cp.observeCpLevelConfigs().first()
    assertEquals(1, repository.cp.computeLevel(0L, configs))
    assertEquals(1, repository.cp.computeLevel(10_000L, configs))
    assertEquals(1, repository.cp.computeLevel(199_999L, configs))
    assertEquals(2, repository.cp.computeLevel(200_000L, configs))
    assertEquals(2, repository.cp.computeLevel(999_999L, configs))
    assertEquals(3, repository.cp.computeLevel(1_000_000L, configs))
    // Must cap strictly at Level 3 even for huge intimacy values
    assertEquals(3, repository.cp.computeLevel(50_000_000L, configs))

    // Admin cannot update removed levels (4..10)
    val rejectLv4 = repository.cp.adminUpdateCpConfig(
      level = 4,
      title = "Invalid Tier",
      minThreshold = 20_000_000L,
      perksDescription = "Should fail"
    )
    assertTrue(rejectLv4.isFailure)

    // Admin can still update Level 1 threshold without it being reset to 0
    val updatedLv1 = repository.cp.adminUpdateCpConfig(
      level = 1,
      title = "Simple Love",
      minThreshold = 10_000L,
      perksDescription = "Simple Love CP Title & Frame"
    ).getOrThrow()
    assertEquals(10_000L, updatedLv1.minCpThreshold)
  }

  @Test
  fun testCpIntimacyDescriptionUiRendersLevelsOneToThree() {
    val activeCp = CoupleRelationshipEntity(
      relationshipId = "cp_ui_desc_rel",
      partnerOneId = "u1",
      partnerOneLivoId = 1001L,
      partnerOneName = "Ayesha",
      partnerTwoId = "u2",
      partnerTwoLivoId = 1002L,
      partnerTwoName = "Bilal",
      relationshipTitle = "Sweet Love CP",
      status = "ACTIVE",
      coupleLevel = 2,
      couplePoints = 350_000L
    )

    composeTestRule.setContent {
      MyApplicationTheme {
        com.example.ui.screens.cp.CpIntimacyDescriptionContent(
          currentUser = officialUser,
          activeCouple = activeCp,
          totalCp = 350_000L,
          currentLevel = 2,
          levelConfigs = emptyList(),
          history = emptyList(),
          contentPadding = androidx.compose.foundation.layout.PaddingValues()
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("cp_intimacy_description_root").assertIsDisplayed()
    composeTestRule.onNodeWithText("Intimacy Level Description", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag("cp_q1_card").assertIsDisplayed()
  }
}
