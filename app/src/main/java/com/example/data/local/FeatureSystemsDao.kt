package com.example.data.local

import androidx.room.*
import com.example.data.model.*
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaStoriesDao {
  // Stories
  @Query("SELECT * FROM stories WHERE isDeleted = 0 AND (expiresAt <= 0 OR expiresAt > :nowMillis) ORDER BY createdAt DESC")
  fun observeActiveStories(nowMillis: Long): Flow<List<StoryEntity>>

  @Query("SELECT * FROM stories WHERE isDeleted = 0 AND userId = :userId ORDER BY createdAt DESC")
  fun observeUserStories(userId: String): Flow<List<StoryEntity>>

  @Query("SELECT * FROM stories WHERE id = :storyId LIMIT 1")
  suspend fun getStoryById(storyId: String): StoryEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertStory(story: StoryEntity)

  @Query("UPDATE stories SET isDeleted = 1 WHERE id = :storyId")
  suspend fun softDeleteStory(storyId: String)

  @Query("DELETE FROM stories WHERE id = :storyId")
  suspend fun deleteStory(storyId: String)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertStoryInteraction(interaction: StoryInteractionEntity)

  @Query("SELECT * FROM story_interactions WHERE storyId = :storyId ORDER BY createdAt DESC")
  fun observeStoryInteractions(storyId: String): Flow<List<StoryInteractionEntity>>

  @Query("SELECT * FROM story_likes WHERE storyId = :storyId AND userId = :userId LIMIT 1")
  suspend fun getStoryLike(storyId: String, userId: String): StoryLikeEntity?

  @Query("SELECT * FROM story_likes WHERE userId = :userId")
  fun observeUserStoryLikes(userId: String): Flow<List<StoryLikeEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertStoryLike(like: StoryLikeEntity)

  @Query("DELETE FROM story_likes WHERE storyId = :storyId AND userId = :userId")
  suspend fun deleteStoryLike(storyId: String, userId: String)

  @Query("SELECT COUNT(*) FROM story_likes WHERE storyId = :storyId")
  suspend fun countStoryLikes(storyId: String): Int

  @Query("SELECT * FROM story_config WHERE id = 'current' LIMIT 1")
  fun observeStoryConfig(): Flow<StorySystemConfigEntity?>

  @Query("SELECT * FROM story_config WHERE id = 'current' LIMIT 1")
  suspend fun getStoryConfig(): StorySystemConfigEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertStoryConfig(config: StorySystemConfigEntity)

  // Reels / Moments
  @Query("SELECT * FROM reels ORDER BY createdAt DESC")
  fun observeReels(): Flow<List<ReelEntity>>

  @Query("SELECT * FROM reels ORDER BY createdAt DESC")
  suspend fun getAllReels(): List<ReelEntity>

  @Query("SELECT * FROM reels WHERE id = :reelId LIMIT 1")
  suspend fun getReelById(reelId: String): ReelEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertReel(reel: ReelEntity)

  @Query("DELETE FROM reels WHERE id = :reelId")
  suspend fun deleteReel(reelId: String)

  @Query("SELECT * FROM reel_likes WHERE reelId = :reelId AND userId = :userId LIMIT 1")
  suspend fun getReelLike(reelId: String, userId: String): ReelLikeEntity?

  @Query("SELECT * FROM reel_likes WHERE userId = :userId")
  fun observeUserReelLikes(userId: String): Flow<List<ReelLikeEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertReelLike(like: ReelLikeEntity)

  @Query("DELETE FROM reel_likes WHERE reelId = :reelId AND userId = :userId")
  suspend fun deleteReelLike(reelId: String, userId: String)

  @Query("SELECT COUNT(*) FROM reel_likes WHERE reelId = :reelId")
  suspend fun countReelLikes(reelId: String): Int

  @Query("SELECT * FROM reel_comments WHERE reelId = :reelId ORDER BY timestamp ASC")
  fun observeReelComments(reelId: String): Flow<List<ReelCommentEntity>>

  @Query("SELECT * FROM reel_comments WHERE reelId = :reelId ORDER BY timestamp ASC")
  suspend fun getReelComments(reelId: String): List<ReelCommentEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertReelComment(comment: ReelCommentEntity)

  @Query("SELECT * FROM reel_comments WHERE id = :commentId LIMIT 1")
  suspend fun getReelCommentById(commentId: String): ReelCommentEntity?

  @Query("DELETE FROM reel_comments WHERE id = :commentId OR parentCommentId = :commentId")
  suspend fun deleteReelCommentAndReplies(commentId: String)

  @Query("DELETE FROM reel_comments WHERE reelId = :reelId")
  suspend fun deleteAllCommentsForReel(reelId: String)

  @Query("DELETE FROM reel_likes WHERE reelId = :reelId")
  suspend fun deleteAllLikesForReel(reelId: String)
}

@Dao
interface GiftSystemDao {
  @Query("SELECT * FROM dynamic_gifts ORDER BY sortOrder ASC, coinPrice ASC")
  fun observeAllGifts(): Flow<List<DynamicGiftEntity>>

  @Query("SELECT * FROM dynamic_gifts ORDER BY sortOrder ASC, coinPrice ASC")
  suspend fun getAllGifts(): List<DynamicGiftEntity>

  @Query("SELECT * FROM dynamic_gifts WHERE id = :giftId LIMIT 1")
  suspend fun getGiftById(giftId: String): DynamicGiftEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertGift(gift: DynamicGiftEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertGifts(gifts: List<DynamicGiftEntity>)

  @Query("DELETE FROM dynamic_gifts WHERE id = :giftId")
  suspend fun deleteGift(giftId: String)

  @Query("SELECT * FROM gift_categories ORDER BY sortOrder ASC")
  fun observeGiftCategories(): Flow<List<GiftCategoryEntity>>

  @Query("SELECT * FROM gift_categories ORDER BY sortOrder ASC")
  suspend fun getGiftCategories(): List<GiftCategoryEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCategory(category: GiftCategoryEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertCategories(categories: List<GiftCategoryEntity>)

  @Query("DELETE FROM gift_categories WHERE id = :categoryId")
  suspend fun deleteCategory(categoryId: String)

  @Query("SELECT * FROM gift_system_settings WHERE id = 'current' LIMIT 1")
  fun observeGiftSettings(): Flow<GiftSystemSettingsEntity?>

  @Query("SELECT * FROM gift_system_settings WHERE id = 'current' LIMIT 1")
  suspend fun getGiftSettings(): GiftSystemSettingsEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertGiftSettings(settings: GiftSystemSettingsEntity)

  @Query("SELECT * FROM gift_permissions ORDER BY panelType ASC")
  fun observePanelPermissions(): Flow<List<GiftPanelPermissionEntity>>

  @Query("SELECT * FROM gift_permissions WHERE panelType = :panelType LIMIT 1")
  suspend fun getPanelPermission(panelType: String): GiftPanelPermissionEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertPanelPermission(permission: GiftPanelPermissionEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertPanelPermissions(permissions: List<GiftPanelPermissionEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertPriceLog(log: GiftPriceLogEntity)

  @Query("SELECT * FROM gift_price_logs ORDER BY timestamp DESC LIMIT 200")
  fun observePriceLogs(): Flow<List<GiftPriceLogEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertDistribution(distribution: GiftDistributionEntity)

  @Query("SELECT * FROM gift_distributions ORDER BY timestamp DESC LIMIT 200")
  fun observeDistributions(): Flow<List<GiftDistributionEntity>>
}

@Dao
interface RoomGamesDao {
  @Query("SELECT * FROM room_games ORDER BY sortOrder ASC")
  fun observeGameCatalog(): Flow<List<RoomGameCatalogEntity>>

  @Query("SELECT * FROM room_games ORDER BY sortOrder ASC")
  suspend fun getGameCatalog(): List<RoomGameCatalogEntity>

  @Query("SELECT * FROM room_games WHERE gameId = :gameId LIMIT 1")
  suspend fun getGameById(gameId: String): RoomGameCatalogEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertGame(game: RoomGameCatalogEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertGames(games: List<RoomGameCatalogEntity>)

  @Query("SELECT * FROM game_settings WHERE id = 'current' LIMIT 1")
  fun observeGameSettings(): Flow<GameSystemSettingsEntity?>

  @Query("SELECT * FROM game_settings WHERE id = 'current' LIMIT 1")
  suspend fun getGameSettings(): GameSystemSettingsEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertGameSettings(settings: GameSystemSettingsEntity)

  @Query("SELECT * FROM game_permissions ORDER BY panelType ASC")
  fun observeGamePanelPermissions(): Flow<List<GamePanelPermissionEntity>>

  @Query("SELECT * FROM game_permissions WHERE panelType = :panelType LIMIT 1")
  suspend fun getGamePanelPermission(panelType: String): GamePanelPermissionEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertGamePanelPermissions(permissions: List<GamePanelPermissionEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertGamePanelPermission(permission: GamePanelPermissionEntity)

  @Query("SELECT * FROM room_game_sessions WHERE sessionId = :sessionId LIMIT 1")
  suspend fun getSessionById(sessionId: String): RoomGameSessionEntity?

  @Query("SELECT * FROM room_game_sessions WHERE roomId = :roomId AND status IN ('WAITING', 'ACTIVE') ORDER BY startedAt DESC LIMIT 1")
  suspend fun getActiveSessionForRoom(roomId: String): RoomGameSessionEntity?

  @Query("SELECT * FROM room_game_sessions WHERE roomId = :roomId ORDER BY startedAt DESC LIMIT 30")
  fun observeRoomSessions(roomId: String): Flow<List<RoomGameSessionEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSession(session: RoomGameSessionEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertHistory(history: GameHistoryEntity)

  @Query("SELECT * FROM game_history WHERE roomId = :roomId ORDER BY timestamp DESC LIMIT 100")
  fun observeRoomHistory(roomId: String): Flow<List<GameHistoryEntity>>

  @Query("DELETE FROM room_games WHERE gameId = :gameId")
  suspend fun deleteGame(gameId: String)

  @Query("SELECT * FROM game_history ORDER BY timestamp DESC LIMIT 200")
  fun observeAllGameHistory(): Flow<List<GameHistoryEntity>>
}

@Dao
interface GreedyCatDao {
  @Query("SELECT * FROM greedy_cat_stats ORDER BY totalPoints DESC LIMIT 200")
  fun observeAllPlayerStats(): Flow<List<GreedyCatPlayerStatsEntity>>

  @Query("SELECT * FROM greedy_cat_stats WHERE userId = :userId LIMIT 1")
  fun observePlayerStats(userId: String): Flow<GreedyCatPlayerStatsEntity?>

  @Query("SELECT * FROM greedy_cat_stats WHERE userId = :userId LIMIT 1")
  suspend fun getPlayerStats(userId: String): GreedyCatPlayerStatsEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertPlayerStats(stats: GreedyCatPlayerStatsEntity)

  @Query("SELECT * FROM greedy_cat_scores WHERE recordId = :recordId LIMIT 1")
  suspend fun getScoreRecordById(recordId: String): GreedyCatScoreRecordEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertScoreRecord(record: GreedyCatScoreRecordEntity)

  @Query("SELECT * FROM greedy_cat_scores ORDER BY timestamp DESC LIMIT 500")
  fun observeRecentScores(): Flow<List<GreedyCatScoreRecordEntity>>

  @Query("SELECT * FROM greedy_cat_scores ORDER BY timestamp DESC LIMIT 500")
  suspend fun getRecentScores(): List<GreedyCatScoreRecordEntity>

  @Query("SELECT * FROM greedy_cat_achievements ORDER BY sortOrder ASC")
  fun observeAchievements(): Flow<List<GreedyCatAchievementEntity>>

  @Query("SELECT * FROM greedy_cat_achievements ORDER BY sortOrder ASC")
  suspend fun getAchievements(): List<GreedyCatAchievementEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAchievement(achievement: GreedyCatAchievementEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAchievements(achievements: List<GreedyCatAchievementEntity>)

  @Query("DELETE FROM greedy_cat_achievements WHERE achievementId = :achievementId")
  suspend fun deleteAchievement(achievementId: String)

  @Query("SELECT * FROM greedy_cat_user_achievements WHERE userId = :userId")
  fun observeUserAchievements(userId: String): Flow<List<GreedyCatUserAchievementEntity>>

  @Query("SELECT * FROM greedy_cat_user_achievements WHERE userId = :userId")
  suspend fun getUserAchievements(userId: String): List<GreedyCatUserAchievementEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertUserAchievement(progress: GreedyCatUserAchievementEntity)

  @Query("SELECT * FROM greedy_cat_active_runs WHERE userId = :userId AND roomId = :roomId AND status = 'ACTIVE' ORDER BY updatedAt DESC LIMIT 1")
  suspend fun getActiveRun(userId: String, roomId: String): GreedyCatActiveRunEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertActiveRun(run: GreedyCatActiveRunEntity)

  @Query("DELETE FROM greedy_cat_active_runs WHERE runId = :runId")
  suspend fun deleteActiveRun(runId: String)
}

