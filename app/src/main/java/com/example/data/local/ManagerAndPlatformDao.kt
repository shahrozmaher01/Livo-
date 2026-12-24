package com.example.data.local

import androidx.room.*
import com.example.data.model.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ManagerAndPlatformDao {
  // ---- Frames ----
  @Query("SELECT * FROM custom_frames ORDER BY sortOrder ASC, updatedAt DESC")
  fun observeAllFrames(): Flow<List<CustomFrameEntity>>

  @Query("SELECT * FROM custom_frames WHERE isEnabled = 1 ORDER BY sortOrder ASC")
  fun observeEnabledFrames(): Flow<List<CustomFrameEntity>>

  @Query("SELECT * FROM custom_frames WHERE frameId = :frameId LIMIT 1")
  suspend fun getFrameById(frameId: String): CustomFrameEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertFrame(frame: CustomFrameEntity)

  @Query("DELETE FROM custom_frames WHERE frameId = :frameId")
  suspend fun deleteFrame(frameId: String)

  // ---- Chat Bubbles ----
  @Query("SELECT * FROM chat_bubbles ORDER BY sortOrder ASC, updatedAt DESC")
  fun observeAllBubbles(): Flow<List<ChatBubbleEntity>>

  @Query("SELECT * FROM chat_bubbles WHERE isEnabled = 1 ORDER BY sortOrder ASC")
  fun observeEnabledBubbles(): Flow<List<ChatBubbleEntity>>

  @Query("SELECT * FROM chat_bubbles WHERE bubbleId = :bubbleId LIMIT 1")
  suspend fun getBubbleById(bubbleId: String): ChatBubbleEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertBubble(bubble: ChatBubbleEntity)

  @Query("DELETE FROM chat_bubbles WHERE bubbleId = :bubbleId")
  suspend fun deleteBubble(bubbleId: String)

  // ---- Sound Waves ----
  @Query("SELECT * FROM sound_waves ORDER BY sortOrder ASC, updatedAt DESC")
  fun observeAllSoundWaves(): Flow<List<SoundWaveEntity>>

  @Query("SELECT * FROM sound_waves WHERE isEnabled = 1 ORDER BY sortOrder ASC")
  fun observeEnabledSoundWaves(): Flow<List<SoundWaveEntity>>

  @Query("SELECT * FROM sound_waves WHERE waveId = :waveId LIMIT 1")
  suspend fun getSoundWaveById(waveId: String): SoundWaveEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSoundWave(wave: SoundWaveEntity)

  @Query("DELETE FROM sound_waves WHERE waveId = :waveId")
  suspend fun deleteSoundWave(waveId: String)

  // ---- Custom Badges & User Assignments ----
  @Query("SELECT * FROM custom_badges ORDER BY sortOrder ASC, badgeLevel DESC")
  fun observeAllBadges(): Flow<List<CustomBadgeEntity>>

  @Query("SELECT * FROM custom_badges WHERE isEnabled = 1 ORDER BY sortOrder ASC")
  fun observeEnabledBadges(): Flow<List<CustomBadgeEntity>>

  @Query("SELECT * FROM custom_badges WHERE badgeId = :badgeId LIMIT 1")
  suspend fun getBadgeById(badgeId: String): CustomBadgeEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertBadge(badge: CustomBadgeEntity)

  @Query("DELETE FROM custom_badges WHERE badgeId = :badgeId")
  suspend fun deleteBadge(badgeId: String)

  @Query("SELECT * FROM user_badge_assignments WHERE userId = :userId ORDER BY assignedAt DESC")
  fun observeUserBadges(userId: String): Flow<List<UserBadgeAssignmentEntity>>

  @Query("SELECT * FROM user_badge_assignments ORDER BY assignedAt DESC")
  fun observeAllBadgeAssignments(): Flow<List<UserBadgeAssignmentEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertUserBadgeAssignment(entry: UserBadgeAssignmentEntity)

  @Query("DELETE FROM user_badge_assignments WHERE userId = :userId AND badgeId = :badgeId")
  suspend fun removeUserBadgeAssignment(userId: String, badgeId: String)

  // ---- User Decoration Ownership (Frames / Bubbles / Waves / Badges) ----
  @Query("SELECT * FROM user_decoration_ownership WHERE userId = :userId ORDER BY acquiredAt DESC")
  fun observeUserDecorations(userId: String): Flow<List<UserDecorationOwnershipEntity>>

  @Query("SELECT * FROM user_decoration_ownership WHERE isEquipped = 1")
  fun observeAllEquippedDecorations(): Flow<List<UserDecorationOwnershipEntity>>

  @Query("SELECT * FROM user_decoration_ownership WHERE userId = :userId AND assetType = :assetType AND assetId = :assetId LIMIT 1")
  suspend fun getUserDecoration(userId: String, assetType: String, assetId: String): UserDecorationOwnershipEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertUserDecoration(entry: UserDecorationOwnershipEntity)

  @Query("UPDATE user_decoration_ownership SET isEquipped = 0 WHERE userId = :userId AND assetType = :assetType")
  suspend fun unequipDecorationType(userId: String, assetType: String)

  @Query("DELETE FROM user_decoration_ownership WHERE userId = :userId AND assetType = :assetType AND assetId = :assetId")
  suspend fun deleteUserDecoration(userId: String, assetType: String, assetId: String)

  @Query("DELETE FROM user_decoration_ownership WHERE assetType = :assetType AND assetId = :assetId")
  suspend fun deleteOwnershipForAsset(assetType: String, assetId: String)

  // ---- Entry Effects ----
  @Query("SELECT * FROM entry_effects ORDER BY sortOrder ASC, updatedAt DESC")
  fun observeAllEntryEffects(): Flow<List<EntryEffectEntity>>

  @Query("SELECT * FROM entry_effects WHERE isEnabled = 1 ORDER BY sortOrder ASC")
  fun observeEnabledEntryEffects(): Flow<List<EntryEffectEntity>>

  @Query("SELECT * FROM entry_effects WHERE effectId = :effectId LIMIT 1")
  suspend fun getEntryEffectById(effectId: String): EntryEffectEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertEntryEffect(effect: EntryEffectEntity)

  @Query("DELETE FROM entry_effects WHERE effectId = :effectId")
  suspend fun deleteEntryEffect(effectId: String)

  // ---- Profile Cards ----
  @Query("SELECT * FROM profile_cards ORDER BY sortOrder ASC, updatedAt DESC")
  fun observeAllProfileCards(): Flow<List<ProfileCardEntity>>

  @Query("SELECT * FROM profile_cards WHERE isEnabled = 1 ORDER BY sortOrder ASC")
  fun observeEnabledProfileCards(): Flow<List<ProfileCardEntity>>

  @Query("SELECT * FROM profile_cards WHERE cardId = :cardId LIMIT 1")
  suspend fun getProfileCardById(cardId: String): ProfileCardEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertProfileCard(card: ProfileCardEntity)

  @Query("DELETE FROM profile_cards WHERE cardId = :cardId")
  suspend fun deleteProfileCard(cardId: String)

  // ---- Floating Screens ----
  @Query("SELECT * FROM floating_screens ORDER BY sortOrder ASC, updatedAt DESC")
  fun observeAllFloatingScreens(): Flow<List<FloatingScreenEntity>>

  @Query("SELECT * FROM floating_screens WHERE isEnabled = 1 ORDER BY sortOrder ASC")
  fun observeEnabledFloatingScreens(): Flow<List<FloatingScreenEntity>>

  @Query("SELECT * FROM floating_screens WHERE screenId = :screenId LIMIT 1")
  suspend fun getFloatingScreenById(screenId: String): FloatingScreenEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertFloatingScreen(screen: FloatingScreenEntity)

  @Query("DELETE FROM floating_screens WHERE screenId = :screenId")
  suspend fun deleteFloatingScreen(screenId: String)

  // ---- Admin Badge Config ----
  @Query("SELECT * FROM admin_badge_config WHERE id = 'current' LIMIT 1")
  fun observeAdminBadgeConfig(): Flow<AdminBadgeConfigEntity?>

  @Query("SELECT * FROM admin_badge_config WHERE id = 'current' LIMIT 1")
  suspend fun getAdminBadgeConfig(): AdminBadgeConfigEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAdminBadgeConfig(config: AdminBadgeConfigEntity)

  // ---- Media Center ----
  @Query("SELECT * FROM managed_media ORDER BY displayOrder ASC, updatedAt DESC")
  fun observeAllManagedMedia(): Flow<List<ManagedMediaEntity>>

  @Query("SELECT * FROM managed_media WHERE isEnabled = 1 ORDER BY displayOrder ASC, updatedAt DESC")
  fun observeEnabledManagedMedia(): Flow<List<ManagedMediaEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertManagedMedia(media: ManagedMediaEntity)

  @Query("DELETE FROM managed_media WHERE mediaId = :mediaId")
  suspend fun deleteManagedMedia(mediaId: String)

  // ---- Game Modules ----
  @Query("SELECT * FROM game_modules ORDER BY displayOrder ASC, updatedAt DESC")
  fun observeAllGameModules(): Flow<List<GameModuleEntity>>

  @Query("SELECT * FROM game_modules WHERE isEnabled = 1 ORDER BY displayOrder ASC")
  fun observeEnabledGameModules(): Flow<List<GameModuleEntity>>

  @Query("SELECT * FROM game_modules WHERE gameId = :gameId LIMIT 1")
  suspend fun getGameModuleById(gameId: String): GameModuleEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertGameModule(game: GameModuleEntity)

  @Query("DELETE FROM game_modules WHERE gameId = :gameId")
  suspend fun deleteGameModule(gameId: String)

  // ---- Custom Emojis ----
  @Query("SELECT * FROM custom_emojis ORDER BY sortOrder ASC, updatedAt DESC")
  fun observeAllCustomEmojis(): Flow<List<CustomEmojiEntity>>

  @Query("SELECT * FROM custom_emojis WHERE isEnabled = 1 ORDER BY sortOrder ASC")
  fun observeEnabledCustomEmojis(): Flow<List<CustomEmojiEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCustomEmoji(emoji: CustomEmojiEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCustomEmojis(emojis: List<CustomEmojiEntity>)

  @Query("DELETE FROM custom_emojis WHERE emojiId = :emojiId")
  suspend fun deleteCustomEmoji(emojiId: String)

  // ---- Manager Role Permissions & Upload Logs ----
  @Query("SELECT * FROM manager_role_permissions ORDER BY updatedAt DESC")
  fun observeAllManagerPermissions(): Flow<List<ManagerRolePermissionEntity>>

  @Query("SELECT * FROM manager_role_permissions WHERE userId = :userId LIMIT 1")
  fun observeManagerPermissionForUser(userId: String): Flow<ManagerRolePermissionEntity?>

  @Query("SELECT * FROM manager_role_permissions WHERE userId = :userId LIMIT 1")
  suspend fun getManagerPermissionForUser(userId: String): ManagerRolePermissionEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertManagerPermission(perm: ManagerRolePermissionEntity)

  @Query("DELETE FROM manager_role_permissions WHERE userId = :userId")
  suspend fun deleteManagerPermission(userId: String)

  @Query("SELECT * FROM upload_logs ORDER BY timestamp DESC LIMIT 200")
  fun observeUploadLogs(): Flow<List<UploadLogEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertUploadLog(log: UploadLogEntity)

  // ---- 100-Level Charm & Wealth System ----
  @Query("SELECT * FROM level_tier_configs WHERE systemType = :systemType ORDER BY level ASC")
  fun observeLevelTierConfigs(systemType: String): Flow<List<LevelTierConfigEntity>>

  @Query("SELECT * FROM level_tier_configs WHERE systemType = :systemType ORDER BY level ASC")
  suspend fun getLevelTierConfigs(systemType: String): List<LevelTierConfigEntity>

  @Query("SELECT COUNT(*) FROM level_tier_configs WHERE systemType = :systemType")
  suspend fun countLevelTierConfigs(systemType: String): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertLevelTierConfigs(configs: List<LevelTierConfigEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertLevelTierConfig(config: LevelTierConfigEntity)

  @Query("SELECT * FROM level_system_settings WHERE id = 'current' LIMIT 1")
  fun observeLevelSystemSettings(): Flow<LevelSystemSettingsEntity?>

  @Query("SELECT * FROM level_system_settings WHERE id = 'current' LIMIT 1")
  suspend fun getLevelSystemSettings(): LevelSystemSettingsEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertLevelSystemSettings(settings: LevelSystemSettingsEntity)

  @Query("SELECT * FROM user_level_progress WHERE userId = :userId LIMIT 1")
  fun observeUserLevelProgress(userId: String): Flow<UserLevelProgressEntity?>

  @Query("SELECT * FROM user_level_progress WHERE userId = :userId LIMIT 1")
  suspend fun getUserLevelProgress(userId: String): UserLevelProgressEntity?

  @Query("SELECT * FROM user_level_progress ORDER BY charmPoints DESC LIMIT 200")
  fun observeTopCharmProgress(): Flow<List<UserLevelProgressEntity>>

  @Query("SELECT * FROM user_level_progress ORDER BY wealthPoints DESC LIMIT 200")
  fun observeTopWealthProgress(): Flow<List<UserLevelProgressEntity>>

  @Query("SELECT * FROM user_level_progress")
  suspend fun getAllUserLevelProgress(): List<UserLevelProgressEntity>

  @Query("SELECT * FROM user_level_progress")
  fun observeAllUserLevelProgress(): Flow<List<UserLevelProgressEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertUserLevelProgress(progress: UserLevelProgressEntity)

  @Query("SELECT * FROM level_history_entries WHERE userId = :userId ORDER BY timestamp DESC LIMIT 100")
  fun observeUserLevelHistory(userId: String): Flow<List<LevelHistoryEntryEntity>>

  @Query("SELECT * FROM level_history_entries ORDER BY timestamp DESC LIMIT 200")
  fun observeAllLevelHistory(): Flow<List<LevelHistoryEntryEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertLevelHistoryEntry(entry: LevelHistoryEntryEntity)

  @Query("SELECT * FROM level_rewards ORDER BY systemType ASC, unlockLevel ASC")
  fun observeAllLevelRewards(): Flow<List<LevelRewardEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertLevelRewards(rewards: List<LevelRewardEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertLevelReward(reward: LevelRewardEntity)

  @Query("DELETE FROM level_rewards WHERE rewardId = :rewardId")
  suspend fun deleteLevelReward(rewardId: String)

  @Query("SELECT * FROM user_level_reward_unlocks WHERE userId = :userId ORDER BY unlockedAt DESC")
  fun observeUserRewardUnlocks(userId: String): Flow<List<UserLevelRewardUnlockEntity>>

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertUserRewardUnlock(unlock: UserLevelRewardUnlockEntity)

  // ---- Couple (CP) Request & Relationship System ----
  @Query("SELECT * FROM couple_requests WHERE (senderId = :userId OR receiverId = :userId) ORDER BY createdAt DESC")
  fun observeCoupleRequestsForUser(userId: String): Flow<List<CoupleRequestEntity>>

  @Query("SELECT * FROM couple_requests WHERE requestId = :requestId LIMIT 1")
  suspend fun getCoupleRequestById(requestId: String): CoupleRequestEntity?

  @Query("SELECT * FROM couple_requests WHERE status = 'PENDING' AND ((senderId = :userA AND receiverId = :userB) OR (senderId = :userB AND receiverId = :userA)) LIMIT 1")
  suspend fun findPendingCoupleRequestBetween(userA: String, userB: String): CoupleRequestEntity?

  @Query("SELECT COUNT(*) FROM couple_requests WHERE status = 'PENDING' AND senderId = :senderId")
  suspend fun countPendingOutgoingCoupleRequests(senderId: String): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCoupleRequest(request: CoupleRequestEntity)

  @Query("SELECT * FROM couple_relationships WHERE status = 'ACTIVE' AND (partnerOneId = :userId OR partnerTwoId = :userId) LIMIT 1")
  fun observeActiveCoupleForUser(userId: String): Flow<CoupleRelationshipEntity?>

  @Query("SELECT * FROM couple_relationships WHERE status = 'ACTIVE' AND (partnerOneId = :userId OR partnerTwoId = :userId) LIMIT 1")
  suspend fun getActiveCoupleForUser(userId: String): CoupleRelationshipEntity?

  @Query("SELECT * FROM couple_relationships WHERE status = 'ACTIVE' ORDER BY couplePoints DESC LIMIT 100")
  fun observeTopCoupleRelationships(): Flow<List<CoupleRelationshipEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCoupleRelationship(rel: CoupleRelationshipEntity)

  @Query("SELECT * FROM couple_history WHERE relationshipId = :relationshipId ORDER BY timestamp DESC")
  fun observeCoupleHistory(relationshipId: String): Flow<List<CoupleHistoryEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertCoupleHistory(entry: CoupleHistoryEntity)

  @Query("SELECT * FROM couple_privacy_settings WHERE userId = :userId LIMIT 1")
  fun observeCouplePrivacy(userId: String): Flow<CouplePrivacyEntity?>

  @Query("SELECT * FROM couple_privacy_settings WHERE userId = :userId LIMIT 1")
  suspend fun getCouplePrivacy(userId: String): CouplePrivacyEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCouplePrivacy(privacy: CouplePrivacyEntity)

  // ---- Mentions & Double Mute ----
  @Query("SELECT * FROM user_mentions WHERE mentionedUserId = :userId ORDER BY createdAt DESC LIMIT 100")
  fun observeMentionsForUser(userId: String): Flow<List<MentionEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertMention(mention: MentionEntity)

  @Query("UPDATE user_mentions SET isRead = 1 WHERE mentionedUserId = :userId")
  suspend fun markAllMentionsRead(userId: String)

  @Query("SELECT * FROM room_mute_states WHERE roomId = :roomId")
  fun observeRoomMuteStates(roomId: String): Flow<List<RoomMuteStateEntity>>

  @Query("SELECT * FROM room_mute_states WHERE roomId = :roomId AND userId = :userId LIMIT 1")
  suspend fun getRoomMuteState(roomId: String, userId: String): RoomMuteStateEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertRoomMuteState(state: RoomMuteStateEntity)

  // ---- Themes, Languages & Translations ----
  @Query("SELECT * FROM app_theme_presets ORDER BY sortOrder ASC, updatedAt DESC")
  fun observeAllThemePresets(): Flow<List<AppThemePresetEntity>>

  @Query("SELECT * FROM app_theme_presets WHERE isEnabled = 1 ORDER BY sortOrder ASC")
  fun observeEnabledThemePresets(): Flow<List<AppThemePresetEntity>>

  @Query("SELECT * FROM app_theme_presets WHERE themeId = :themeId LIMIT 1")
  suspend fun getThemePresetById(themeId: String): AppThemePresetEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertThemePreset(preset: AppThemePresetEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertThemePresets(presets: List<AppThemePresetEntity>)

  @Query("DELETE FROM app_theme_presets WHERE themeId = :themeId")
  suspend fun deleteThemePreset(themeId: String)

  @Query("SELECT * FROM user_theme_preferences WHERE userId = :userId LIMIT 1")
  fun observeUserThemePrefs(userId: String): Flow<UserThemePreferencesEntity?>

  @Query("SELECT * FROM user_theme_preferences WHERE userId = :userId LIMIT 1")
  suspend fun getUserThemePrefs(userId: String): UserThemePreferencesEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertUserThemePrefs(prefs: UserThemePreferencesEntity)

  @Query("SELECT * FROM app_languages ORDER BY sortOrder ASC")
  fun observeAllLanguages(): Flow<List<AppLanguageEntity>>

  @Query("SELECT * FROM app_languages WHERE isEnabled = 1 ORDER BY sortOrder ASC")
  fun observeEnabledLanguages(): Flow<List<AppLanguageEntity>>

  @Query("SELECT * FROM app_languages WHERE languageCode = :code LIMIT 1")
  suspend fun getLanguageByCode(code: String): AppLanguageEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertLanguages(langs: List<AppLanguageEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertLanguage(lang: AppLanguageEntity)

  @Query("SELECT * FROM translation_entries WHERE languageCode = :code")
  fun observeTranslationsForLanguage(code: String): Flow<List<TranslationEntryEntity>>

  @Query("SELECT * FROM translation_entries")
  fun observeAllTranslations(): Flow<List<TranslationEntryEntity>>

  @Query("SELECT * FROM translation_entries")
  suspend fun getAllTranslations(): List<TranslationEntryEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertTranslation(entry: TranslationEntryEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertTranslations(entries: List<TranslationEntryEntity>)

  // ---- Multi-Method Auth & Sessions ----
  @Query("SELECT * FROM auth_system_settings WHERE id = 'current' LIMIT 1")
  fun observeAuthSettings(): Flow<AuthSystemSettingsEntity?>

  @Query("SELECT * FROM auth_system_settings WHERE id = 'current' LIMIT 1")
  suspend fun getAuthSettings(): AuthSystemSettingsEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAuthSettings(settings: AuthSystemSettingsEntity)

  @Query("SELECT * FROM user_auth_methods WHERE userId = :userId ORDER BY createdAt DESC")
  fun observeAuthMethodsForUser(userId: String): Flow<List<UserAuthMethodEntity>>

  @Query("SELECT * FROM user_auth_methods WHERE methodType = :methodType AND identifier = :identifier LIMIT 1")
  suspend fun findAuthMethod(methodType: String, identifier: String): UserAuthMethodEntity?

  @Query("SELECT * FROM user_auth_methods WHERE livoId = :livoId AND methodType = :methodType LIMIT 1")
  suspend fun findAuthMethodByLivoId(livoId: Long, methodType: String): UserAuthMethodEntity?

  @Query("SELECT * FROM user_auth_methods WHERE userId = :userId")
  suspend fun getAuthMethodsForUser(userId: String): List<UserAuthMethodEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAuthMethod(method: UserAuthMethodEntity)

  @Query("DELETE FROM user_auth_methods WHERE methodId = :methodId")
  suspend fun deleteAuthMethod(methodId: String)

  @Query("SELECT * FROM user_auth_sessions WHERE userId = :userId ORDER BY lastSeenAt DESC")
  fun observeUserAuthSessions(userId: String): Flow<List<UserAuthSessionEntity>>

  @Query("SELECT * FROM user_auth_sessions ORDER BY lastSeenAt DESC LIMIT 200")
  fun observeAllAuthSessions(): Flow<List<UserAuthSessionEntity>>

  @Query("SELECT * FROM user_auth_sessions WHERE sessionId = :sessionId LIMIT 1")
  suspend fun getUserAuthSession(sessionId: String): UserAuthSessionEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertUserAuthSession(session: UserAuthSessionEntity)

  @Query("UPDATE user_auth_sessions SET isActive = 0, revokedAt = :revokedAt WHERE userId = :userId")
  suspend fun revokeAllSessionsForUser(userId: String, revokedAt: Long)

  @Query("UPDATE user_auth_sessions SET isActive = 0, revokedAt = :revokedAt WHERE sessionId = :sessionId")
  suspend fun revokeSessionById(sessionId: String, revokedAt: Long)

  @Query("SELECT * FROM login_audit_logs ORDER BY timestamp DESC LIMIT 200")
  fun observeLoginAuditLogs(): Flow<List<LoginAuditLogEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertLoginAuditLog(log: LoginAuditLogEntity)
}
