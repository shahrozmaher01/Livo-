package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "room_games")
data class RoomGameCatalogEntity(
  @PrimaryKey val gameId: String,
  val name: String,
  val description: String,
  val category: String, // POPULAR, MULTIPLAYER, TEAM, TWO_PLAYER, ROOM_CHALLENGES
  val iconEmoji: String,
  val minPlayers: Int = 1,
  val maxPlayers: Int = 8,
  val isEnabledByOfficial: Boolean = true,
  val isFreePlay: Boolean = true,
  val entryCostCoins: Long = 0L,
  val rewardEnabled: Boolean = true,
  val rewardCoinsPerWin: Long = 200L,
  val rewardXpPerPlay: Long = 15L,
  val dailyPlayLimit: Int = 50,
  val sortOrder: Int = 1,
  val updatedAt: Long = System.currentTimeMillis(),
  val iconUrl: String = "",
  val bannerUrl: String = "",
  val isAvailableInLobby: Boolean = true,
  val isAvailableInVoiceRoom: Boolean = true,
  val freeRewardLabel: String = ""
)

@Entity(tableName = "game_settings")
data class GameSystemSettingsEntity(
  @PrimaryKey val id: String = "current",
  val isGamesMasterEnabled: Boolean = true,
  val allowRoomOwnersEnableDisable: Boolean = true,
  val isRewardsEnabled: Boolean = true,
  val maxDailyRewardCoinsPerUser: Long = 10_000L,
  val maxDailyGamesPerRoom: Int = 200,
  val updatedBy: String = "SYSTEM",
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "game_permissions")
data class GamePanelPermissionEntity(
  @PrimaryKey val panelType: String,
  val canViewGamesAdmin: Boolean = false,
  val canToggleGames: Boolean = false,
  val canEditGameConfig: Boolean = false,
  val canGrantGameRewards: Boolean = false,
  val canModerateRoomGames: Boolean = false,
  val updatedBy: String = "SYSTEM",
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "room_game_sessions")
data class RoomGameSessionEntity(
  @PrimaryKey val sessionId: String = "game_${UUID.randomUUID().toString().take(12)}",
  val roomId: String,
  val gameId: String,
  val gameName: String,
  val hostUserId: String,
  val hostUserName: String,
  val status: String = "WAITING", // WAITING, ACTIVE, COMPLETED, CANCELLED
  val playersJson: String = "[]",
  val boardStateJson: String = "{}",
  val entryCostCoins: Long = 0L,
  val rewardPoolCoins: Long = 0L,
  val winnerIdsCsv: String = "",
  val winnerSummary: String = "",
  val rewardsDistributed: Boolean = false,
  val roundNumber: Int = 1,
  val turnDeadlineAt: Long = 0L,
  val startedAt: Long = System.currentTimeMillis(),
  val endedAt: Long = 0L,
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "game_history")
data class GameHistoryEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val sessionId: String,
  val roomId: String,
  val roomTitle: String,
  val gameId: String,
  val gameName: String,
  val participantIdsCsv: String,
  val winnerId: String,
  val winnerName: String,
  val rewardCoinsAwarded: Long,
  val summaryText: String,
  val timestamp: Long = System.currentTimeMillis()
)

data class GamePlayerEntry(
  val userId: String,
  val livoId: Long,
  val name: String,
  val avatar: String = "",
  val team: String = "A", // A or B (for Team Challenge), or P1..P4 (for Ludo / TicTacToe)
  val score: Int = 0,
  val selection: String = "", // Chosen number, quiz answer index, dice roll, etc.
  val isReady: Boolean = true
)
