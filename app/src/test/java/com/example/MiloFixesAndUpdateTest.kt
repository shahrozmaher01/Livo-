package com.example

import com.example.data.model.EnterprisePanelEntity
import com.example.data.model.PanelType
import com.example.data.repository.LuckyBagEngine
import com.example.data.repository.RocketLaunchRepository
import com.example.data.repository.RocketLevelConfig
import com.example.data.update.PlayUpdateDecision
import com.example.data.update.PlayUpdatePolicy
import com.example.ui.screens.enterprise.allowedSubordinatePanelTypesFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MiloFixesAndUpdateTest {

  private val sampleLevels = listOf(
    RocketLevelConfig(level = 1, name = "Gray", requiredCoins = 10_000_000L, ownerRewardCoins = 50_000L, memberRewardCoinsEach = 5_000L),
    RocketLevelConfig(level = 2, name = "Blue", requiredCoins = 20_000_000L, ownerRewardCoins = 120_000L, memberRewardCoinsEach = 10_000L),
    RocketLevelConfig(level = 3, name = "Purple", requiredCoins = 50_000_000L, ownerRewardCoins = 300_000L, memberRewardCoinsEach = 20_000L)
  )

  @Test
  fun rocketRollover_20mInto10mTarget_launchesLv1AndCarries10mToLv2() {
    val (launched, nextLevel, remaining) = RocketLaunchRepository.computeRocketRollover(
      startLevel = 1,
      existingCoins = 0L,
      incomingCoins = 20_000_000L,
      activeLevels = sampleLevels,
      carryForwardOverflow = true
    )

    assertEquals(listOf(1), launched.map { it.level })
    assertEquals(2, nextLevel)
    assertEquals(10_000_000L, remaining)
  }

  @Test
  fun rocketRollover_35mInto10mTarget_launchesLv1AndLv2AndCarries5mToLv3() {
    val (launched, nextLevel, remaining) = RocketLaunchRepository.computeRocketRollover(
      startLevel = 1,
      existingCoins = 0L,
      incomingCoins = 35_000_000L,
      activeLevels = sampleLevels,
      carryForwardOverflow = true
    )

    assertEquals(listOf(1, 2), launched.map { it.level })
    assertEquals(3, nextLevel)
    assertEquals(5_000_000L, remaining)
  }

  @Test
  fun luckyBagRandomSplit_conservesPoolAndProducesNonUniformPayouts() {
    val totalPool = 1_000_000L
    val slots = 10
    val rng = Random(42L)
    var remainingPool = totalPool
    var remainingSlots = slots
    val payouts = mutableListOf<Long>()

    repeat(slots) {
      val share = LuckyBagEngine.computeRandomLuckyBagShare(remainingPool, remainingSlots, rng)
      assertTrue("Share must be non-negative: $share", share >= 0L)
      assertTrue("Share must not exceed remaining pool: $share > $remainingPool", share <= remainingPool)
      payouts += share
      remainingPool -= share
      remainingSlots -= 1
    }

    assertEquals(0L, remainingPool)
    assertEquals(totalPool, payouts.sum())
    assertTrue("Expected random payouts to vary across slots, got $payouts", payouts.distinct().size > 1)
  }

  @Test
  fun managerCanAssignAssistantOfficialPanel() {
    val managerPanel = EnterprisePanelEntity(
      panelId = "PNL-MGR-TEST",
      accountId = "ACC-TEST",
      userId = "mgr-1",
      userLivoId = 20001L,
      userName = "Manager",
      userAvatar = "",
      panelType = PanelType.MANAGER.name,
      hierarchyLevel = PanelType.MANAGER.hierarchyLevel,
      permissionsCsv = "CREATE",
      status = "ACTIVE"
    )
    val allowed = allowedSubordinatePanelTypesFor(managerPanel)
    assertTrue("Manager should be able to grant Assistant Official panel", PanelType.ASSISTANT_OFFICIAL in allowed)
  }

  @Test
  fun playUpdatePolicy_enforcesMandatoryOptionalCooldownAndOfficialStoreUris() {
    assertEquals(
      PlayUpdateDecision.MANDATORY_IMMEDIATE,
      PlayUpdatePolicy.decideUpdateMode(
        updateAvailable = true,
        updatePriority = 5,
        clientStalenessDays = 1,
        immediateAllowed = true,
        flexibleAllowed = true
      )
    )
    assertEquals(
      PlayUpdateDecision.MANDATORY_IMMEDIATE,
      PlayUpdatePolicy.decideUpdateMode(
        updateAvailable = true,
        updatePriority = 1,
        clientStalenessDays = 10,
        immediateAllowed = false,
        flexibleAllowed = true
      )
    )
    assertEquals(
      PlayUpdateDecision.OPTIONAL_FLEXIBLE,
      PlayUpdatePolicy.decideUpdateMode(
        updateAvailable = true,
        updatePriority = 2,
        clientStalenessDays = 1,
        immediateAllowed = true,
        flexibleAllowed = true
      )
    )
    assertEquals(
      PlayUpdateDecision.NONE,
      PlayUpdatePolicy.decideUpdateMode(
        updateAvailable = false,
        updatePriority = 5,
        clientStalenessDays = 30,
        immediateAllowed = true,
        flexibleAllowed = true
      )
    )

    // Cooldown & in-flight guards
    assertFalse(PlayUpdatePolicy.shouldRunCheck(lastCheckMs = 1_000L, nowMs = 10_000L, inFlight = false))
    assertFalse(PlayUpdatePolicy.shouldRunCheck(lastCheckMs = 0L, nowMs = 10_000L, inFlight = true))
    assertTrue(PlayUpdatePolicy.shouldRunCheck(lastCheckMs = 1_000L, nowMs = 70_000L, inFlight = false))

    // Official Google Play Store URIs only
    assertEquals(
      "market://details?id=com.aistudio.livo.app",
      PlayUpdatePolicy.officialPlayStoreMarketUri("com.aistudio.livo.app")
    )
    assertEquals(
      "https://play.google.com/store/apps/details?id=com.aistudio.livo.app",
      PlayUpdatePolicy.officialPlayStoreWebUri("com.aistudio.livo.app")
    )
  }
}
