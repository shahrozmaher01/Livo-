package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * Interactive foods and fruits placed on the Greedy Cat circular wheel board.
 * Strictly casual skill-based gameplay — zero wagering, zero coin staking, zero gambling.
 */
enum class GreedyCatFood(
  val id: String,
  val displayName: String,
  val emoji: String,
  val basePoints: Int,
  val accentColorHex: Long,
  val plateBgHex: Long
) {
  STRAWBERRY("STRAWBERRY", "Strawberry", "🍓", 120, 0xFFF43F5E, 0xFFFFE4E6),
  WATERMELON("WATERMELON", "Melon", "🍉", 140, 0xFF10B981, 0xFFD1FAE5),
  BANANA("BANANA", "Banana", "🍌", 110, 0xFFF59E0B, 0xFFFEF3C7),
  GRAPE("GRAPE", "Grape", "🍇", 130, 0xFF8B5CF6, 0xFFEDE9FE),
  SUSHI_FISH("SUSHI_FISH", "Tuna Fish", "🐟", 180, 0xFF06B6D4, 0xFFCFFAFE),
  MILK("MILK", "Fresh Milk", "🥛", 150, 0xFF38BDF8, 0xFFE0F2FE),
  BURGER("BURGER", "Mini Burger", "🍔", 160, 0xFFEA580C, 0xFFFFEDD5),
  PIZZA("PIZZA", "Cheese Pizza", "🍕", 170, 0xFFEF4444, 0xFFFEE2E2),
  GOLDEN_SALAD("GOLDEN_SALAD", "Royal Bowl", "🥗", 220, 0xFFEAB308, 0xFFFEF9C3)
}

enum class GreedyCatMood {
  IDLE,
  THINKING,
  EXCITED,
  EATING,
  CELEBRATING,
  OOPS
}

enum class GreedyCatRankingPeriod(val key: String, val label: String) {
  DAILY("DAILY", "Daily"),
  WEEKLY("WEEKLY", "Weekly"),
  MONTHLY("MONTHLY", "Monthly"),
  ALL_TIME("ALL_TIME", "All-Time")
}

enum class GreedyCatAchievementTarget(val label: String) {
  GAMES_PLAYED("Matches Played"),
  BEST_SCORE("Best Match Score"),
  TOTAL_POINTS("Total Cumulative Points"),
  ROUNDS_CLEARED("Rounds Cleared"),
  COMBO_STREAK("Max Combo Streak")
}

@Entity(tableName = "greedy_cat_stats")
data class GreedyCatPlayerStatsEntity(
  @PrimaryKey val userId: String,
  val userLivoId: Long = 0L,
  val userName: String = "",
  val userAvatar: String = "",
  val gamesPlayed: Int = 0,
  val gamesWon: Int = 0,
  val bestScore: Int = 0,
  val totalPoints: Long = 0L,
  val roundsCompleted: Int = 0,
  val maxComboAchieved: Int = 0,
  val unlockedAchievementsCsv: String = "",
  val freeRewardsClaimedCount: Int = 0,
  val dailyPoints: Long = 0L,
  val weeklyPoints: Long = 0L,
  val monthlyPoints: Long = 0L,
  val dailyKey: String = "",
  val weeklyKey: String = "",
  val monthlyKey: String = "",
  val lastPlayedAt: Long = 0L,
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "greedy_cat_scores")
data class GreedyCatScoreRecordEntity(
  @PrimaryKey val recordId: String = "gc_${UUID.randomUUID().toString().replace("-", "").take(16)}",
  val sessionId: String,
  val roomId: String = "",
  val userId: String,
  val userLivoId: Long = 0L,
  val userName: String = "",
  val userAvatar: String = "",
  val gameId: String = "greedy_cat",
  val score: Int = 0,
  val pointsEarned: Int = 0,
  val roundsCleared: Int = 0,
  val accuracyPercent: Int = 0,
  val maxCombo: Int = 0,
  val periodDayKey: String = "",
  val periodWeekKey: String = "",
  val periodMonthKey: String = "",
  val freeRewardGranted: String = "",
  val summaryText: String = "",
  val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "greedy_cat_achievements")
data class GreedyCatAchievementEntity(
  @PrimaryKey val achievementId: String,
  val title: String,
  val description: String,
  val iconEmoji: String = "🏆",
  val targetType: String = GreedyCatAchievementTarget.GAMES_PLAYED.name,
  val targetValue: Int = 1,
  val freeRewardLabel: String = "Meow Star Title",
  val freeRewardPoints: Int = 50,
  val isEnabled: Boolean = true,
  val sortOrder: Int = 1,
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "greedy_cat_user_achievements")
data class GreedyCatUserAchievementEntity(
  @PrimaryKey val id: String, // "${userId}__${achievementId}"
  val userId: String,
  val achievementId: String,
  val progressValue: Int = 0,
  val isUnlocked: Boolean = false,
  val isRewardClaimed: Boolean = false,
  val unlockedAt: Long = 0L,
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "greedy_cat_active_runs")
data class GreedyCatActiveRunEntity(
  @PrimaryKey val runId: String,
  val userId: String,
  val roomId: String = "",
  val currentRound: Int = 1,
  val totalRounds: Int = 5,
  val totalScore: Int = 0,
  val comboStreak: Int = 0,
  val maxCombo: Int = 0,
  val hitsCount: Int = 0,
  val attemptsCount: Int = 0,
  val targetFoodsCsv: String = "",
  val selectedFoodsCsv: String = "",
  val roundSecondsRemaining: Int = 20,
  val status: String = "ACTIVE", // ACTIVE, COMPLETED
  val updatedAt: Long = System.currentTimeMillis()
)

data class GreedyCatRoundEvaluation(
  val roundNumber: Int,
  val isSuccess: Boolean,
  val isExactOrder: Boolean,
  val isBonusDish: Boolean,
  val basePoints: Int,
  val comboBonus: Int,
  val speedBonus: Int,
  val multiplierBonus: Int,
  val totalRoundPoints: Int,
  val feedbackTitle: String,
  val feedbackDetail: String
)

data class GreedyCatMatchSummary(
  val record: GreedyCatScoreRecordEntity,
  val updatedStats: GreedyCatPlayerStatsEntity,
  val newlyUnlockedAchievements: List<GreedyCatAchievementEntity>,
  val xpAwarded: Long,
  val freeRewardSummary: String
)

data class GreedyCatLeaderboardEntry(
  val rank: Int,
  val userId: String,
  val livoId: Long,
  val name: String,
  val avatar: String,
  val score: Long,
  val bestMatchScore: Int,
  val gamesPlayed: Int
)
