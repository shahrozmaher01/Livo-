package com.example.data.arcade

import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ArcadeGameId(
  val id: String,
  val defaultTitle: String,
  val subtitle: String,
  val category: String,
  val emoji: String,
  val defaultCountdownSec: Int,
  val defaultRoundSec: Int,
  val defaultBasePoints: Int,
  val isWheelGame: Boolean,
  val accentHex: Long,
  val secondaryHex: Long
) {
  ROULETTE(
    id = "livo_roulette",
    defaultTitle = "LIVO ROULETTE",
    subtitle = "3D European Wheel (0–36)",
    category = "Table Prediction",
    emoji = "🎡",
    defaultCountdownSec = 15,
    defaultRoundSec = 24,
    defaultBasePoints = 100,
    isWheelGame = true,
    accentHex = 0xFFD4AF37,
    secondaryHex = 0xFF0A4D3C
  ),
  ROCKET_FLIGHT(
    id = "livo_rocket_flight",
    defaultTitle = "LIVO ROCKET FLIGHT",
    subtitle = "Deep-Space Dodge Arcade",
    category = "Skill Arcade",
    emoji = "🚀",
    defaultCountdownSec = 3,
    defaultRoundSec = 60,
    defaultBasePoints = 120,
    isWheelGame = false,
    accentHex = 0xFF00E5FF,
    secondaryHex = 0xFF7C3AED
  ),
  OCEAN_HUNT(
    id = "livo_ocean_hunt",
    defaultTitle = "LIVO OCEAN HUNT",
    subtitle = "Underwater Net Capture",
    category = "Skill Arcade",
    emoji = "🐠",
    defaultCountdownSec = 3,
    defaultRoundSec = 45,
    defaultBasePoints = 80,
    isWheelGame = false,
    accentHex = 0xFF38BDF8,
    secondaryHex = 0xFF0C4A6E
  ),
  GLORY_CUP(
    id = "livo_glory_cup",
    defaultTitle = "LIVO GLORY CUP",
    subtitle = "International Football Pick",
    category = "Sports Prediction",
    emoji = "🏆",
    defaultCountdownSec = 15,
    defaultRoundSec = 22,
    defaultBasePoints = 150,
    isWheelGame = false,
    accentHex = 0xFFFACC15,
    secondaryHex = 0xFF14532D
  ),
  ANIMAL_WHEEL(
    id = "livo_animal_wheel",
    defaultTitle = "LIVO ANIMAL WHEEL",
    subtitle = "8-Animal Wooden Wheel",
    category = "Wheel Prediction",
    emoji = "🦊",
    defaultCountdownSec = 15,
    defaultRoundSec = 22,
    defaultBasePoints = 100,
    isWheelGame = true,
    accentHex = 0xFFF59E0B,
    secondaryHex = 0xFF451A03
  ),
  FRUIT_WHEEL(
    id = "livo_fruit_wheel",
    defaultTitle = "LIVO FRUIT WHEEL",
    subtitle = "Watermelon • Plum • 77",
    category = "Wheel Prediction",
    emoji = "🍉",
    defaultCountdownSec = 12,
    defaultRoundSec = 20,
    defaultBasePoints = 100,
    isWheelGame = true,
    accentHex = 0xFFA855F7,
    secondaryHex = 0xFF1E3A8A
  ),
  ROYAL_SPIN(
    id = "livo_royal_spin",
    defaultTitle = "LIVO ROYAL SPIN",
    subtitle = "8-Icon Star Wheel",
    category = "Wheel Prediction",
    emoji = "✨",
    defaultCountdownSec = 15,
    defaultRoundSec = 22,
    defaultBasePoints = 120,
    isWheelGame = true,
    accentHex = 0xFFF472B6,
    secondaryHex = 0xFF312E81
  );

  companion object {
    fun fromId(raw: String?): ArcadeGameId? = entries.firstOrNull { it.id == raw }
  }
}

enum class ArcadeRoundPhase(val key: String) {
  WAITING("WAITING"),
  PREPARING("PREPARING"),
  LOCKED("LOCKED"),
  SPINNING("SPINNING"),
  RESULT("RESULT");

  companion object {
    fun fromKey(raw: String?): ArcadeRoundPhase =
      entries.firstOrNull { it.key == raw } ?: PREPARING
  }
}

/**
 * Official Panel configuration persisted in Firestore (`arcade_game_configs/{gameId}`).
 */
data class ArcadeGameConfig(
  val gameId: String,
  val displayName: String,
  val isEnabled: Boolean = true,
  val isRoomAccessEnabled: Boolean = true,
  val iconEmoji: String = "🎮",
  val iconUrl: String = "",
  val backgroundUrl: String = "",
  val soundEnabled: Boolean = true,
  val musicEnabled: Boolean = true,
  val animationsEnabled: Boolean = true,
  val leaderboardEnabled: Boolean = true,
  val maintenanceMode: Boolean = false,
  val countdownSeconds: Int = 15,
  val roundDurationSeconds: Int = 24,
  val baseFreePoints: Int = 100,
  val availableModesCsv: String = "SOLO,VOICE_ROOM",
  val customItemsJson: String = "",
  val updatedBy: String = "OFFICIAL",
  val updatedAtMs: Long = System.currentTimeMillis()
)

data class ArcadeParticipant(
  val userId: String,
  val livoId: Long,
  val nickname: String,
  val avatarUrl: String,
  val countryCode: String = "",
  val predictions: List<String> = emptyList(),
  val lastScore: Int = 0,
  val lastSeenMs: Long = System.currentTimeMillis()
)

/**
 * Server-authoritative synchronized round state per `(roomScopeId, gameId)`.
 */
data class ArcadeRoundState(
  val docId: String,
  val gameId: String,
  val roomScopeId: String, // room.id or "global_lobby"
  val roundId: String,
  val roundNumber: Long,
  val phase: ArcadeRoundPhase,
  val phaseStartedAtMs: Long,
  val phaseEndsAtMs: Long,
  val countdownSeconds: Int,
  val resultIndex: Int = -1,
  val resultKey: String = "",
  val resultLabel: String = "",
  val resultMeta: String = "",
  val participants: Map<String, ArcadeParticipant> = emptyMap(),
  val updatedAtMs: Long = System.currentTimeMillis(),
  val isOnlineSynced: Boolean = true
)

data class ArcadeRoundHistory(
  val roundId: String,
  val gameId: String,
  val roomScopeId: String,
  val roundNumber: Long,
  val resultIndex: Int,
  val resultKey: String,
  val resultLabel: String,
  val resultColor: String, // RED, BLACK, GREEN, GOLD, etc.
  val resultParity: String, // EVEN, ODD, ZERO, N/A
  val participantCount: Int,
  val timestampMs: Long
)

data class ArcadePlayerHistoryEntry(
  val entryId: String,
  val gameId: String,
  val userId: String,
  val roundId: String,
  val roundNumber: Long,
  val selectionSummary: String,
  val winningResult: String,
  val pointsEarned: Int,
  val distanceMeters: Int = 0,
  val multiplier: Float = 1f,
  val status: String, // HIT, MISS, COMPLETED, CRASHED
  val timestampMs: Long
)

data class ArcadeLeaderboardEntry(
  val gameId: String,
  val userId: String,
  val livoId: Long,
  val nickname: String,
  val avatarUrl: String,
  val countryCode: String = "",
  val totalPoints: Long = 0L,
  val bestScore: Long = 0L,
  val bestMultiplier: Float = 1f,
  val completedRounds: Int = 0,
  val correctPredictions: Int = 0,
  val dailyPoints: Long = 0L,
  val weeklyPoints: Long = 0L,
  val monthlyPoints: Long = 0L,
  val dayKey: String = "",
  val weekKey: String = "",
  val monthKey: String = "",
  val unlockedCosmeticsCsv: String = "",
  val lastPlayedAtMs: Long = 0L
)

// ============================================================================
// 1. EUROPEAN ROULETTE ENGINE (0–36, single zero, exact pocket order)
// ============================================================================
object LivoRouletteRules {
  private val secureRandom = SecureRandom()

  // Authentic single-zero European wheel clockwise sequence
  val WHEEL_ORDER: List<Int> = listOf(
    0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10,
    5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26
  )

  val RED_NUMBERS: Set<Int> = setOf(
    1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36
  )

  fun colorOf(number: Int): String = when {
    number == 0 -> "GREEN"
    number in RED_NUMBERS -> "RED"
    else -> "BLACK"
  }

  fun parityOf(number: Int): String = when {
    number == 0 -> "ZERO"
    number % 2 == 0 -> "EVEN"
    else -> "ODD"
  }

  fun indexInWheel(number: Int): Int = WHEEL_ORDER.indexOf(number).coerceAtLeast(0)

  fun drawWinningNumber(): Int = secureRandom.nextInt(37)

  fun matchesSelection(selection: String, number: Int): Boolean {
    return when (selection) {
      "RED" -> colorOf(number) == "RED"
      "BLACK" -> colorOf(number) == "BLACK"
      "EVEN" -> number != 0 && number % 2 == 0
      "ODD" -> number != 0 && number % 2 == 1
      "LOW_1_18" -> number in 1..18
      "HIGH_19_36" -> number in 19..36
      "DOZEN_1" -> number in 1..12
      "DOZEN_2" -> number in 13..24
      "DOZEN_3" -> number in 25..36
      else -> selection.startsWith("NUM_") && selection.removePrefix("NUM_").toIntOrNull() == number
    }
  }

  fun pointsForSelection(selection: String, basePoints: Int): Int {
    return when {
      selection.startsWith("NUM_") -> basePoints * 12
      selection.startsWith("DOZEN_") -> basePoints * 3
      else -> basePoints * 2
    }
  }

  fun labelForSelection(selection: String): String = when (selection) {
    "RED" -> "Red"
    "BLACK" -> "Black"
    "EVEN" -> "Even"
    "ODD" -> "Odd"
    "LOW_1_18" -> "1–18"
    "HIGH_19_36" -> "19–36"
    "DOZEN_1" -> "1st Dozen"
    "DOZEN_2" -> "2nd Dozen"
    "DOZEN_3" -> "3rd Dozen"
    else -> if (selection.startsWith("NUM_")) "#${selection.removePrefix("NUM_")}" else selection
  }

  fun evaluatePredictions(predictions: List<String>, winningNumber: Int, basePoints: Int): Pair<Int, List<String>> {
    val matched = predictions.distinct().filter { matchesSelection(it, winningNumber) }
    val earned = matched.sumOf { pointsForSelection(it, basePoints) }
    return earned to matched
  }
}

// ============================================================================
// 2. OCEAN HUNT FISH CATALOG (6 distinct original categories)
// ============================================================================
data class OceanFishSpec(
  val typeId: String,
  val name: String,
  val category: String,
  val emoji: String,
  val scoreValue: Int,
  val speedPxPerSec: Float,
  val radiusDp: Float,
  val spawnWeight: Int,
  val bodyHex: Long,
  val accentHex: Long
)

object LivoOceanHuntCatalog {
  val SPECIES: List<OceanFishSpec> = listOf(
    OceanFishSpec("tropical_small", "Coral Dart", "Small Tropical", "🐠", 15, 118f, 18f, 34, 0xFFFF9F43, 0xFFFFE066),
    OceanFishSpec("blue_ocean", "Azure Runner", "Blue Ocean", "🐟", 25, 132f, 22f, 26, 0xFF0EA5E9, 0xFFBAE6FD),
    OceanFishSpec("golden_fish", "Sovereign Koi", "Golden Fish", "🐡", 60, 150f, 24f, 16, 0xFFFACC15, 0xFFFFF7ED),
    OceanFishSpec("rare_exotic", "Prism Jelly", "Rare Exotic", "🪼", 110, 92f, 26f, 11, 0xFFE879F9, 0xFF67E8F9),
    OceanFishSpec("large_creature", "Tide Manta", "Large Creature", "🦈", 180, 74f, 36f, 8, 0xFF334155, 0xFF38BDF8),
    OceanFishSpec("special_event", "Starlight Leviathan", "Special Event", "🐋", 320, 62f, 42f, 5, 0xFF6366F1, 0xFFFDE047)
  )

  fun pickRandom(rng: SecureRandom = SecureRandom()): OceanFishSpec {
    val totalWeight = SPECIES.sumOf { it.spawnWeight }
    var roll = rng.nextInt(totalWeight)
    for (spec in SPECIES) {
      roll -= spec.spawnWeight
      if (roll < 0) return spec
    }
    return SPECIES.first()
  }
}

// ============================================================================
// 3. GLORY FOOTBALL CUP TEAMS (manageable via Official Panel JSON override)
// ============================================================================
data class GloryCupTeam(
  val code: String,
  val name: String,
  val flagEmoji: String,
  val primaryHex: Long,
  val accentHex: Long,
  val scoreWeight: Int = 100
)

object LivoGloryCupCatalog {
  val DEFAULT_TEAMS: List<GloryCupTeam> = listOf(
    GloryCupTeam("ES", "Spain", "🇪🇸", 0xFFDC2626, 0xFFFACC15, 100),
    GloryCupTeam("BR", "Brazil", "🇧🇷", 0xFF16A34A, 0xFFFDE047, 100),
    GloryCupTeam("PT", "Portugal", "🇵🇹", 0xFFB91C1C, 0xFF15803D, 105),
    GloryCupTeam("TR", "Turkey", "🇹🇷", 0xFFE11D48, 0xFFFFFFFF, 110),
    GloryCupTeam("FR", "France", "🇫🇷", 0xFF1D4ED8, 0xFFF8FAFC, 100),
    GloryCupTeam("AR", "Argentina", "🇦🇷", 0xFF38BDF8, 0xFFFFFFFF, 100),
    GloryCupTeam("DE", "Germany", "🇩🇪", 0xFF1F2937, 0xFFFBBF24, 105),
    GloryCupTeam("SA", "Saudi Arabia", "🇸🇦", 0xFF15803D, 0xFFFFFFFF, 115)
  )
}

// ============================================================================
// 4. ANIMAL WHEEL (8 original characters)
// ============================================================================
data class WheelItemSpec(
  val key: String,
  val name: String,
  val emoji: String,
  val multiplierLabel: String,
  val pointsMultiplier: Int,
  val colorHex: Long
)

object LivoAnimalWheelCatalog {
  val ITEMS: List<WheelItemSpec> = listOf(
    WheelItemSpec("chicken", "Chicken", "🐓", "2x", 2, 0xFFF59E0B),
    WheelItemSpec("bull", "Bull", "🐂", "5x", 5, 0xFFB91C1C),
    WheelItemSpec("crab", "Crab", "🦀", "3x", 3, 0xFFEA580C),
    WheelItemSpec("fish", "Fish", "🐟", "3x", 3, 0xFF0284C7),
    WheelItemSpec("rabbit", "Rabbit", "🐇", "2x", 2, 0xFFA855F7),
    WheelItemSpec("cat", "Cat", "🐈", "4x", 4, 0xFF14B8A6),
    WheelItemSpec("fox", "Fox", "🦊", "4x", 4, 0xFFD97706),
    WheelItemSpec("bird", "Bird", "🦅", "6x", 6, 0xFF2563EB)
  )
}

// ============================================================================
// 5. FRUIT WHEEL (Watermelon, Purple Plum, Royal 77)
// ============================================================================
object LivoFruitWheelCatalog {
  // 12-segment balanced wheel layout
  val SEGMENTS: List<WheelItemSpec> = listOf(
    WheelItemSpec("watermelon", "Watermelon", "🍉", "2x", 2, 0xFF059669),
    WheelItemSpec("plum", "Purple Plum", "🍇", "2x", 2, 0xFF7E22CE),
    WheelItemSpec("watermelon", "Watermelon", "🍉", "2x", 2, 0xFF047857),
    WheelItemSpec("royal_77", "Royal 77", "77", "8x", 8, 0xFFD4AF37),
    WheelItemSpec("plum", "Purple Plum", "🍇", "2x", 2, 0xFF6B21A8),
    WheelItemSpec("watermelon", "Watermelon", "🍉", "2x", 2, 0xFF059669),
    WheelItemSpec("plum", "Purple Plum", "🍇", "2x", 2, 0xFF7E22CE),
    WheelItemSpec("watermelon", "Watermelon", "🍉", "2x", 2, 0xFF047857),
    WheelItemSpec("plum", "Purple Plum", "🍇", "2x", 2, 0xFF6B21A8),
    WheelItemSpec("royal_77", "Royal 77", "77", "8x", 8, 0xFFD4AF37),
    WheelItemSpec("watermelon", "Watermelon", "🍉", "2x", 2, 0xFF059669),
    WheelItemSpec("plum", "Purple Plum", "🍇", "2x", 2, 0xFF7E22CE)
  )

  val UNIQUE_CHOICES: List<WheelItemSpec> = listOf(
    WheelItemSpec("watermelon", "Watermelon", "🍉", "2x", 2, 0xFF059669),
    WheelItemSpec("plum", "Purple Plum", "🍇", "2x", 2, 0xFF7E22CE),
    WheelItemSpec("royal_77", "Royal 77", "77", "8x", 8, 0xFFD4AF37)
  )
}

// ============================================================================
// 6. ROYAL SPIN WHEEL (8 original luxury arcade categories + achievements)
// ============================================================================
object LivoRoyalSpinCatalog {
  val ITEMS: List<WheelItemSpec> = listOf(
    WheelItemSpec("crown", "Golden Crown", "👑", "8x", 8, 0xFFD4AF37),
    WheelItemSpec("gem", "Star Sapphire", "💎", "5x", 5, 0xFF38BDF8),
    WheelItemSpec("chalice", "Velvet Chalice", "🍷", "3x", 3, 0xFFEC4899),
    WheelItemSpec("harp", "Astral Harp", "🎶", "4x", 4, 0xFF8B5CF6),
    WheelItemSpec("compass", "Nova Compass", "🧭", "2x", 2, 0xFF14B8A6),
    WheelItemSpec("lantern", "Sky Lantern", "🏮", "3x", 3, 0xFFF97316),
    WheelItemSpec("feather", "Phoenix Plume", "🪶", "6x", 6, 0xFFA855F7),
    WheelItemSpec("shield", "Royal Crest", "🛡️", "2x", 2, 0xFF3B82F6)
  )

  val ACHIEVEMENTS: List<Pair<String, String>> = listOf(
    "first_spin" to "First Spin — Complete 1 round",
    "wheel_adept" to "Wheel Adept — Complete 10 rounds",
    "lucky_star" to "Lucky Star — Earn 500 free points",
    "royal_master" to "Royal Master — Earn 2,000 free points"
  )
}

// ============================================================================
// 7. SHARED ANTI-CHEAT & DATE KEY HELPERS
// ============================================================================
object ArcadeValidation {
  const val MAX_ROCKET_POINTS_PER_SECOND = 180
  const val MAX_ROCKET_MULTIPLIER = 12f
  const val MAX_OCEAN_POINTS_PER_SECOND = 240

  fun validateRocketScore(score: Int, durationSec: Int, maxMultiplier: Float): Result<Int> {
    if (score < 0) return Result.failure(IllegalArgumentException("Score cannot be negative."))
    if (maxMultiplier < 1f || maxMultiplier > MAX_ROCKET_MULTIPLIER) {
      return Result.failure(SecurityException("Invalid flight multiplier."))
    }
    val safeSec = durationSec.coerceIn(1, 180)
    val ceiling = safeSec * MAX_ROCKET_POINTS_PER_SECOND
    return Result.success(score.coerceAtMost(ceiling))
  }

  fun validateOceanScore(score: Int, durationSec: Int): Result<Int> {
    if (score < 0) return Result.failure(IllegalArgumentException("Score cannot be negative."))
    val safeSec = durationSec.coerceIn(1, 180)
    val ceiling = safeSec * MAX_OCEAN_POINTS_PER_SECOND
    return Result.success(score.coerceAtMost(ceiling))
  }

  fun dayKey(ms: Long = System.currentTimeMillis()): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ms))

  fun weekKey(ms: Long = System.currentTimeMillis()): String =
    SimpleDateFormat("YYYY-'W'ww", Locale.US).format(Date(ms))

  fun monthKey(ms: Long = System.currentTimeMillis()): String =
    SimpleDateFormat("yyyy-MM", Locale.US).format(Date(ms))

  fun formatTime(ms: Long): String =
    SimpleDateFormat("MMM dd, HH:mm:ss", Locale.US).format(Date(ms))
}
