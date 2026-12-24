package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.arcade.*
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LivoArcadeGamesTest {

  private fun makeUser(id: String, role: UserRole, livoId: Long = 100001L): UserEntity {
    return UserEntity(
      id = id,
      livoId = livoId,
      email = "$id@livo.app",
      nickname = role.displayName,
      avatarUrl = "",
      role = role
    )
  }

  @Test
  fun testAllSevenArcadeGamesExistAndResolve() {
    assertEquals(7, ArcadeGameId.entries.size)
    ArcadeGameId.entries.forEach { gid ->
      assertEquals(gid, ArcadeGameId.fromId(gid.id))
      assertTrue(gid.defaultTitle.isNotBlank())
      assertTrue(gid.subtitle.isNotBlank())
      assertTrue(gid.defaultCountdownSec > 0)
      assertTrue(gid.defaultRoundSec > 0)
    }
    assertNull(ArcadeGameId.fromId("unknown_game_xyz"))
  }

  @Test
  fun testRouletteWheelGeometryAndRules() {
    val wheel = LivoRouletteRules.WHEEL_ORDER
    assertEquals(37, wheel.size)
    assertEquals((0..36).toSet(), wheel.toSet())

    // Single zero is strictly GREEN / ZERO and matches no outside/dozen bets
    assertEquals("GREEN", LivoRouletteRules.colorOf(0))
    assertEquals("ZERO", LivoRouletteRules.parityOf(0))
    listOf("RED", "BLACK", "EVEN", "ODD", "LOW_1_18", "HIGH_19_36", "DOZEN_1", "DOZEN_2", "DOZEN_3").forEach { sel ->
      assertFalse("0 should not match $sel", LivoRouletteRules.matchesSelection(sel, 0))
    }
    assertTrue(LivoRouletteRules.matchesSelection("NUM_0", 0))

    // 18 red + 18 black
    assertEquals(18, (1..36).count { LivoRouletteRules.colorOf(it) == "RED" })
    assertEquals(18, (1..36).count { LivoRouletteRules.colorOf(it) == "BLACK" })

    // Evaluate combined predictions on #17 (black, odd, low 1-18, 2nd dozen)
    val (pts, matched) = LivoRouletteRules.evaluatePredictions(
      predictions = listOf("BLACK", "RED", "ODD", "DOZEN_2", "NUM_17", "NUM_17"),
      winningNumber = 17,
      basePoints = 100
    )
    assertEquals(setOf("BLACK", "ODD", "DOZEN_2", "NUM_17"), matched.toSet())
    // BLACK (200) + ODD (200) + DOZEN_2 (300) + NUM_17 (1200) = 1900 (deduped)
    assertEquals(1900, pts)

    repeat(50) {
      val draw = LivoRouletteRules.drawWinningNumber()
      assertTrue(draw in 0..36)
    }
  }

  @Test
  fun testGameCatalogsCompleteness() {
    assertEquals(6, LivoOceanHuntCatalog.SPECIES.size)
    LivoOceanHuntCatalog.SPECIES.forEach {
      assertTrue(it.scoreValue > 0)
      assertTrue(it.spawnWeight > 0)
    }
    assertEquals(8, LivoGloryCupCatalog.DEFAULT_TEAMS.size)
    assertEquals(8, LivoAnimalWheelCatalog.ITEMS.size)
    assertEquals(12, LivoFruitWheelCatalog.SEGMENTS.size)
    assertEquals(3, LivoFruitWheelCatalog.UNIQUE_CHOICES.size)
    assertEquals(8, LivoRoyalSpinCatalog.ITEMS.size)
    assertEquals(4, LivoRoyalSpinCatalog.ACHIEVEMENTS.size)
  }

  @Test
  fun testAntiCheatValidationBounds() {
    // Reject negative scores and illegal multipliers
    assertTrue(ArcadeValidation.validateRocketScore(-5, 10, 2f).isFailure)
    assertTrue(ArcadeValidation.validateRocketScore(500, 10, 99f).isFailure)
    assertTrue(ArcadeValidation.validateOceanScore(-1, 20).isFailure)

    // Clamp extreme scores to server-defined duration ceiling
    val clampedRocket = ArcadeValidation.validateRocketScore(999_999, 10, 4f).getOrThrow()
    assertEquals(10 * ArcadeValidation.MAX_ROCKET_POINTS_PER_SECOND, clampedRocket)

    val clampedOcean = ArcadeValidation.validateOceanScore(999_999, 5).getOrThrow()
    assertEquals(5 * ArcadeValidation.MAX_OCEAN_POINTS_PER_SECOND, clampedOcean)

    // Normal scores pass unchanged
    assertEquals(420, ArcadeValidation.validateRocketScore(420, 10, 2.5f).getOrThrow())
    assertEquals(350, ArcadeValidation.validateOceanScore(350, 10).getOrThrow())
  }

  @Test
  fun testRepositoryRbacAndSkillResultPersistence() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = LivoArcadeGamesRepository.get(context)

    val regularUser = makeUser("uid_player_1", UserRole.USER, 300001L)
    val managerUser = makeUser("uid_mgr_1", UserRole.MANAGER, 300002L)
    val officialUser = makeUser("uid_official_1", UserRole.OFFICIAL, 300003L)

    // Non-official roles cannot modify Official Panel config
    val cfg = repo.configFor(ArcadeGameId.ROULETTE).copy(displayName = "Hacked Title", maintenanceMode = true)
    assertTrue(repo.updateGameConfig(regularUser, cfg).isFailure)
    assertTrue(repo.updateGameConfig(managerUser, cfg).isFailure)
    assertNotEquals("Hacked Title", repo.configFor(ArcadeGameId.ROULETTE).displayName)

    // Official role succeeds and clamps invalid durations
    val officialCfg = repo.configFor(ArcadeGameId.ROULETTE).copy(
      displayName = "LIVO ROULETTE VIP",
      countdownSeconds = 999, // clamped to 60
      maintenanceMode = false
    )
    val saved = repo.updateGameConfig(officialUser, officialCfg).getOrThrow()
    assertEquals("LIVO ROULETTE VIP", saved.displayName)
    assertEquals(60, saved.countdownSeconds)

    // Restore clean default title
    repo.updateGameConfig(officialUser, saved.copy(displayName = ArcadeGameId.ROULETTE.defaultTitle, countdownSeconds = 15))

    // Submit validated Rocket Flight run and verify leaderboard + personal history update
    val submitted = repo.submitSkillGameResult(
      gameId = ArcadeGameId.ROCKET_FLIGHT,
      user = regularUser,
      rawScore = 640,
      durationSec = 12,
      distanceMeters = 480,
      maxMultiplier = 3.2f,
      status = "COMPLETED",
      selectionSummary = "480m • 3.2x"
    ).getOrThrow()
    assertEquals(640, submitted)

    val lb = repo.observeLeaderboard(ArcadeGameId.ROCKET_FLIGHT).value
    assertTrue("Leaderboard should contain submitted user", lb.any { it.userId == regularUser.id && it.bestScore >= 640L })

    val hist = repo.observePlayerHistory(ArcadeGameId.ROCKET_FLIGHT, regularUser.id).value
    assertTrue("Player history should contain 640 pts entry", hist.any { it.pointsEarned == 640 })

    // Synchronized room round initializes cleanly for shared room scope
    val roomRound = repo.observeRound(ArcadeGameId.GLORY_CUP, "room_test_101").value
    assertEquals("room_test_101", roomRound.roomScopeId)
    assertEquals(ArcadeGameId.GLORY_CUP.id, roomRound.gameId)
    assertTrue(roomRound.roundId.isNotBlank())
  }
}
