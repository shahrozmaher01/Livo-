package com.example.data.remote.cloud

import com.example.data.model.*
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

// ============================================================================
// Cloud Writers & Real-Time Listeners for Platform Upgrade Collections
// ============================================================================

private suspend fun LivoCloudWriters.writeDoc(collection: String, docId: String, payload: Map<String, Any?>): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  authUidPublic() ?: return Result.success(Unit)
  val id = cleanIdPublic(docId)
  val ref = firestore.collection(collection).document(id)
  return try {
    @Suppress("UNCHECKED_CAST")
    ref.set(payload.filterValues { it != null } as Map<String, Any>).await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.WRITE, ref.path)
    Result.failure(e)
  }
}

suspend fun LivoCloudWriters.deleteAssetDoc(collection: String, docId: String): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  authUidPublic() ?: return Result.success(Unit)
  val ref = firestore.collection(collection).document(cleanIdPublic(docId))
  return try {
    ref.delete().await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.DELETE, ref.path)
    Result.failure(e)
  }
}

suspend fun LivoCloudWriters.syncCustomFrame(f: CustomFrameEntity): Result<Unit> =
  writeDoc("custom_frames", f.frameId, mapOf(
    "frameId" to f.frameId, "name" to f.name, "description" to f.description,
    "category" to f.category, "mediaUrl" to f.mediaUrl, "thumbnailUrl" to f.thumbnailUrl,
    "mimeType" to f.mimeType, "isAnimated" to f.isAnimated, "coinPrice" to f.coinPrice,
    "isFree" to f.isFree, "isVipOnly" to f.isVipOnly, "minVipLevel" to f.minVipLevel,
    "durationDays" to f.durationDays, "isEnabled" to f.isEnabled, "sortOrder" to f.sortOrder,
    "availableFromMillis" to f.availableFromMillis, "availableUntilMillis" to f.availableUntilMillis,
    "status" to f.status, "parentAssetId" to f.parentAssetId, "aiPrompt" to f.aiPrompt,
    "createdBy" to f.createdBy, "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.syncChatBubble(b: ChatBubbleEntity): Result<Unit> =
  writeDoc("chat_bubbles", b.bubbleId, mapOf(
    "bubbleId" to b.bubbleId, "name" to b.name, "description" to b.description,
    "mediaUrl" to b.mediaUrl, "thumbnailUrl" to b.thumbnailUrl, "mimeType" to b.mimeType,
    "isAnimated" to b.isAnimated, "bgColorHex" to b.bgColorHex, "borderColorHex" to b.borderColorHex,
    "textColorHex" to b.textColorHex, "coinPrice" to b.coinPrice, "isFree" to b.isFree,
    "isVipOnly" to b.isVipOnly, "durationDays" to b.durationDays, "isEnabled" to b.isEnabled,
    "sortOrder" to b.sortOrder, "status" to b.status, "parentAssetId" to b.parentAssetId,
    "aiPrompt" to b.aiPrompt,
    "stretchLeft" to b.stretchLeft.coerceIn(0.05f, 0.45f),
    "stretchTop" to b.stretchTop.coerceIn(0.05f, 0.45f),
    "stretchRight" to b.stretchRight.coerceIn(0.55f, 0.95f),
    "stretchBottom" to b.stretchBottom.coerceIn(0.55f, 0.95f),
    "textTheme" to if (b.textTheme.equals("DARK", ignoreCase = true)) "DARK" else "LIGHT",
    "createdBy" to b.createdBy, "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.syncSoundWave(w: SoundWaveEntity): Result<Unit> =
  writeDoc("sound_waves", w.waveId, mapOf(
    "waveId" to w.waveId, "name" to w.name, "description" to w.description,
    "mediaUrl" to w.mediaUrl, "animationPattern" to w.animationPattern,
    "primaryColorHex" to w.primaryColorHex, "secondaryColorHex" to w.secondaryColorHex,
    "coinPrice" to w.coinPrice, "isFree" to w.isFree, "durationDays" to w.durationDays,
    "isEnabled" to w.isEnabled, "sortOrder" to w.sortOrder,
    "status" to w.status, "parentAssetId" to w.parentAssetId, "aiPrompt" to w.aiPrompt,
    "createdBy" to w.createdBy, "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.syncCustomBadge(b: CustomBadgeEntity): Result<Unit> =
  writeDoc("custom_badges", b.badgeId, mapOf(
    "badgeId" to b.badgeId, "name" to b.name, "description" to b.description,
    "imageUrl" to b.imageUrl, "iconEmoji" to b.iconEmoji, "badgeLevel" to b.badgeLevel,
    "rarity" to b.rarity, "badgeTierType" to b.badgeTierType, "coinPrice" to b.coinPrice,
    "isFree" to b.isFree, "durationDays" to b.durationDays, "isEnabled" to b.isEnabled,
    "sortOrder" to b.sortOrder, "status" to b.status, "parentAssetId" to b.parentAssetId,
    "aiPrompt" to b.aiPrompt, "createdBy" to b.createdBy, "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.syncEntryEffect(e: EntryEffectEntity): Result<Unit> =
  writeDoc("entry_effects", e.effectId, mapOf(
    "effectId" to e.effectId, "name" to e.name, "description" to e.description,
    "mediaUrl" to e.mediaUrl, "videoUrl" to e.videoUrl, "soundUrl" to e.soundUrl,
    "backgroundUrl" to e.backgroundUrl,
    "entryBannerImageUrl" to e.entryBannerImageUrl.take(440_000),
    "entryEffectVideoUrl" to e.entryEffectVideoUrl.take(1950),
    "animationStyle" to e.animationStyle,
    "speedMultiplier" to e.speedMultiplier, "displayPosition" to e.displayPosition,
    "category" to e.category, "isVipOnly" to e.isVipOnly, "minVipLevel" to e.minVipLevel,
    "durationDays" to e.durationDays, "primaryColorHex" to e.primaryColorHex,
    "secondaryColorHex" to e.secondaryColorHex, "durationSec" to e.durationSec, "durationSeconds" to e.durationSec,
    "coinPrice" to e.coinPrice, "isFree" to e.isFree, "isEnabled" to e.isEnabled,
    "sortOrder" to e.sortOrder, "status" to e.status, "parentAssetId" to e.parentAssetId,
    "aiPrompt" to e.aiPrompt, "aiAnalysis" to e.aiAnalysis,
    "targetType" to EntryEffectTargetType.normalize(e.targetType),
    "targetValue" to e.targetValue.trim().take(128),
    "createdBy" to e.createdBy, "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.syncUserBadgeAssignment(a: UserBadgeAssignmentEntity): Result<Unit> =
  writeDoc("user_badge_assignments", "${a.userId}_${a.badgeId}", mapOf(
    "userId" to a.userId, "badgeId" to a.badgeId, "isEquipped" to a.isEquipped,
    "assignedBy" to a.assignedBy, "assignedAt" to a.assignedAt, "expiresAt" to a.expiresAt,
    "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.deleteUserBadgeAssignment(userId: String, badgeId: String): Result<Unit> =
  deleteAssetDoc("user_badge_assignments", "${userId}_${badgeId}")

suspend fun LivoCloudWriters.syncUserDecorationOwnership(o: UserDecorationOwnershipEntity): Result<Unit> =
  writeDoc("user_decorations", "${o.userId}_${o.assetType}_${o.assetId}", mapOf(
    "userId" to o.userId, "assetType" to o.assetType, "assetId" to o.assetId,
    "assetName" to o.assetName, "isEquipped" to o.isEquipped, "assignedBy" to o.assignedBy,
    "acquiredAt" to o.acquiredAt, "expiresAt" to o.expiresAt, "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.deleteUserDecorationOwnership(userId: String, assetType: String, assetId: String): Result<Unit> =
  deleteAssetDoc("user_decorations", "${userId}_${assetType}_${assetId}")

suspend fun LivoCloudWriters.syncManagedMedia(m: ManagedMediaEntity): Result<Unit> =
  writeDoc("managed_media", m.mediaId, mapOf(
    "mediaId" to m.mediaId, "title" to m.title, "description" to m.description,
    "category" to m.category, "mediaUrl" to m.mediaUrl, "thumbnailUrl" to m.thumbnailUrl,
    "mimeType" to m.mimeType, "byteSize" to m.byteSize, "isEnabled" to m.isEnabled,
    "displayOrder" to m.displayOrder, "uploadedBy" to m.uploadedBy,
    "uploadedByName" to m.uploadedByName, "status" to m.status,
    "parentAssetId" to m.parentAssetId, "aiPrompt" to m.aiPrompt,
    "createdAt" to m.createdAt, "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.syncGameModule(g: GameModuleEntity): Result<Unit> =
  writeDoc("game_modules", g.gameId, mapOf(
    "gameId" to g.gameId, "name" to g.name, "description" to g.description,
    "category" to g.category, "iconUrl" to g.iconUrl, "bannerUrl" to g.bannerUrl,
    "iconEmoji" to g.iconEmoji, "gameTypeKey" to g.gameTypeKey,
    "html5PackageUrl" to g.html5PackageUrl, "entryFeeCoins" to g.entryFeeCoins,
    "rewardCoins" to g.rewardCoins, "minPlayers" to g.minPlayers, "maxPlayers" to g.maxPlayers,
    "isFeatured" to g.isFeatured, "isEnabled" to g.isEnabled, "displayOrder" to g.displayOrder,
    "totalPlays" to g.totalPlays, "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.syncCustomEmoji(e: CustomEmojiEntity): Result<Unit> =
  writeDoc("custom_emojis", e.emojiId, mapOf(
    "emojiId" to e.emojiId, "name" to e.name, "category" to e.category,
    "mediaUrl" to e.mediaUrl, "fallbackUnicode" to e.fallbackUnicode, "mimeType" to e.mimeType,
    "isAnimated" to e.isAnimated, "accessType" to e.accessType, "coinPrice" to e.coinPrice,
    "minVipLevel" to e.minVipLevel, "isEnabled" to e.isEnabled, "sortOrder" to e.sortOrder,
    "status" to e.status, "parentAssetId" to e.parentAssetId, "aiPrompt" to e.aiPrompt,
    "createdBy" to e.createdBy, "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.syncVipLevelConfig(v: VipLevelConfigEntity): Result<Unit> =
  writeDoc("vip_levels", "vip_${v.level}", mapOf(
    "level" to v.level, "name" to v.name, "tagLabel" to v.tagLabel,
    "subtitle" to v.subtitle, "base30DayCoins" to v.base30DayCoins,
    "primaryColorHex" to v.primaryColorHex, "secondaryColorHex" to v.secondaryColorHex,
    "glowColorHex" to v.glowColorHex, "nameColorHex" to v.nameColorHex,
    "badgeIcon" to v.badgeIcon, "frameName" to v.frameName,
    "entranceStyle" to v.entranceStyle, "benefitsSummary" to v.benefitsSummary,
    "isEnabled" to v.isEnabled,
    "hasAvatarFrame" to v.hasAvatarFrame,
    "hasEntryEffect" to v.hasEntryEffect,
    "hasChatBubble" to v.hasChatBubble,
    "hasSoundWaveRing" to v.hasSoundWaveRing,
    "hasProfileCard" to v.hasProfileCard,
    "hasVipBadge" to v.hasVipBadge,
    "hasNameColor" to v.hasNameColor,
    "hasExclusiveEmojis" to v.hasExclusiveEmojis,
    "hasExclusiveGifts" to v.hasExclusiveGifts,
    "avatarFrameId" to v.avatarFrameId,
    "entryEffectId" to v.entryEffectId,
    "chatBubbleId" to v.chatBubbleId,
    "soundWaveId" to v.soundWaveId,
    "profileCardId" to v.profileCardId,
    "badgeIconUrl" to v.badgeIconUrl,
    "nameColorEndHex" to v.nameColorEndHex,
    "sampleBubbleText" to v.sampleBubbleText,
    "minSpendCoins" to v.minSpendCoins,
    "durationDaysDefault" to v.durationDaysDefault,
    "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.syncLevelTierConfig(t: LevelTierConfigEntity): Result<Unit> =
  writeDoc("level_tier_configs", t.configId, mapOf(
    "configId" to t.configId, "systemType" to t.systemType, "level" to t.level,
    "requiredPoints" to t.requiredPoints, "tierName" to t.tierName,
    "badgeIcon" to t.badgeIcon, "primaryColorHex" to t.primaryColorHex,
    "secondaryColorHex" to t.secondaryColorHex, "rewardFrameId" to t.rewardFrameId,
    "rewardBubbleId" to t.rewardBubbleId, "rewardWaveId" to t.rewardWaveId,
    "rewardBadgeId" to t.rewardBadgeId, "rewardSummary" to t.rewardSummary,
    "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.sendRoomEmojiEvent(ev: RoomEmojiEventEntity): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  authUidPublic() ?: return Result.success(Unit)
  val roomId = cleanIdPublic(ev.roomId)
  val eventId = cleanIdPublic(ev.eventId)
  val safeDuration = ev.durationMs.coerceIn(1000L, 5000L)
  val resolvedAnimUrl = ev.animationUrl.ifBlank { ev.mediaUrl }.take(200_000)
  val ref = firestore.collection("rooms").document(roomId)
    .collection("emoji_events").document(eventId)
  return try {
    ref.set(
      mapOf(
        "eventId" to ev.eventId,
        "roomId" to roomId,
        "userId" to ev.userId,
        "senderUid" to ev.userId,
        "userName" to ev.userName.take(80),
        "userAvatar" to ev.userAvatar.take(240_000),
        "seatIndex" to ev.seatIndex,
        "seatId" to ev.seatIndex.toString(),
        "emojiId" to ev.emojiId.take(128),
        "emojiSymbol" to ev.emojiSymbol.take(32),
        "emojiName" to ev.emojiName.take(80),
        "mediaUrl" to ev.mediaUrl.take(200_000),
        "animationUrl" to resolvedAnimUrl,
        "mimeType" to ev.mimeType.take(40),
        "isAnimated" to ev.isAnimated,
        "animationStyle" to ev.animationStyle.take(40),
        "eventType" to ev.eventType.take(40),
        "eventStatus" to ev.eventStatus.ifBlank { "ACTIVE" }.take(24),
        "timestampMillis" to ev.timestamp,
        "durationMs" to safeDuration,
        "duration" to safeDuration,
        "createdAt" to FieldValue.serverTimestamp()
      )
    ).await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.CREATE, ref.path)
    Result.failure(e)
  }
}

suspend fun LivoCloudWriters.syncManagerPermission(p: ManagerRolePermissionEntity): Result<Unit> =
  writeDoc("manager_role_permissions", p.userId, mapOf(
    "userId" to p.userId, "userLivoId" to p.userLivoId, "userName" to p.userName,
    "managerRole" to p.managerRole, "canManageFrames" to p.canManageFrames,
    "canManageBubbles" to p.canManageBubbles, "canManageSoundWaves" to p.canManageSoundWaves,
    "canManageBadges" to p.canManageBadges, "canManageMedia" to p.canManageMedia,
    "canManageGames" to p.canManageGames, "canManageEmojis" to p.canManageEmojis,
    "canManageLevels" to p.canManageLevels, "canManageThemes" to p.canManageThemes,
    "canManageLanguages" to p.canManageLanguages, "canManageAuth" to p.canManageAuth,
    "isEnabled" to p.isEnabled, "grantedBy" to p.grantedBy,
    "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.syncUserLevelProgress(p: UserLevelProgressEntity): Result<Unit> =
  writeDoc("level_progress", p.userId, mapOf(
    "userId" to p.userId, "userLivoId" to p.userLivoId, "userName" to p.userName,
    "userAvatar" to p.userAvatar,
    "charmPoints" to p.charmPoints, "charmExp" to p.charmPoints, "charmLevel" to p.charmLevel,
    "charmDailyPoints" to p.charmDailyPoints, "charmWeeklyPoints" to p.charmWeeklyPoints,
    "charmMonthlyPoints" to p.charmMonthlyPoints, "charmYearlyPoints" to p.charmYearlyPoints,
    "wealthPoints" to p.wealthPoints, "wealthExp" to p.wealthPoints, "wealthLevel" to p.wealthLevel,
    "wealthDailyPoints" to p.wealthDailyPoints, "wealthWeeklyPoints" to p.wealthWeeklyPoints,
    "wealthMonthlyPoints" to p.wealthMonthlyPoints, "wealthYearlyPoints" to p.wealthYearlyPoints,
    "lastUpdatedMillis" to p.lastUpdatedMillis, "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.syncCoupleRequest(r: CoupleRequestEntity): Result<Unit> =
  writeDoc("couple_requests", r.requestId, mapOf(
    "requestId" to r.requestId, "senderId" to r.senderId, "senderLivoId" to r.senderLivoId,
    "senderName" to r.senderName, "senderAvatar" to r.senderAvatar, "receiverId" to r.receiverId,
    "receiverLivoId" to r.receiverLivoId, "receiverName" to r.receiverName,
    "receiverAvatar" to r.receiverAvatar, "relationshipTitle" to r.relationshipTitle,
    "message" to r.message, "bindCostCoins" to r.bindCostCoins, "coinSettled" to r.coinSettled,
    "status" to r.status, "createdAt" to r.createdAt,
    "respondedAt" to r.respondedAt, "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.syncCoupleRelationship(c: CoupleRelationshipEntity): Result<Unit> =
  writeDoc("couple_relationships", c.relationshipId, mapOf(
    "relationshipId" to c.relationshipId, "partnerOneId" to c.partnerOneId,
    "partnerOneLivoId" to c.partnerOneLivoId, "partnerOneName" to c.partnerOneName,
    "partnerOneAvatar" to c.partnerOneAvatar, "partnerTwoId" to c.partnerTwoId,
    "partnerTwoLivoId" to c.partnerTwoLivoId, "partnerTwoName" to c.partnerTwoName,
    "partnerTwoAvatar" to c.partnerTwoAvatar, "relationshipTitle" to c.relationshipTitle,
    "status" to c.status, "couplePoints" to c.couplePoints, "coupleLevel" to c.coupleLevel,
    "isPublicOnProfile" to c.isPublicOnProfile, "connectedAt" to c.connectedAt,
    "anniversaryAt" to c.anniversaryAt, "endedAt" to c.endedAt, "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.syncAppLanguage(l: AppLanguageEntity): Result<Unit> =
  writeDoc("app_languages", l.languageCode, mapOf(
    "languageCode" to l.languageCode, "englishName" to l.englishName, "nativeName" to l.nativeName,
    "isRtl" to l.isRtl, "isEnabled" to l.isEnabled, "sortOrder" to l.sortOrder,
    "completionPercent" to l.completionPercent, "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.syncTranslationEntry(t: TranslationEntryEntity): Result<Unit> =
  writeDoc("translation_entries", "${t.languageCode}_${t.stringKey}", mapOf(
    "languageCode" to t.languageCode, "stringKey" to t.stringKey, "translatedText" to t.translatedText,
    "updatedBy" to t.updatedBy, "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.syncThemePreset(t: AppThemePresetEntity): Result<Unit> =
  writeDoc("app_theme_presets", t.themeId, mapOf(
    "themeId" to t.themeId, "name" to t.name, "category" to t.category, "baseMode" to t.baseMode,
    "primaryColorHex" to t.primaryColorHex, "secondaryColorHex" to t.secondaryColorHex,
    "backgroundStartHex" to t.backgroundStartHex, "backgroundEndHex" to t.backgroundEndHex,
    "cardSurfaceHex" to t.cardSurfaceHex, "backgroundImageUrl" to t.backgroundImageUrl,
    "coinPrice" to t.coinPrice, "isFree" to t.isFree, "isVipOnly" to t.isVipOnly,
    "isEnabled" to t.isEnabled, "sortOrder" to t.sortOrder, "createdBy" to t.createdBy,
    "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.deleteThemePreset(themeId: String): Result<Unit> =
  deleteAssetDoc("app_theme_presets", themeId)

suspend fun LivoCloudWriters.syncUserThemePrefs(p: UserThemePreferencesEntity): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  val uid = authUidPublic() ?: return Result.success(Unit)
  val targetId = cleanIdPublic(p.userId)
  if (uid != targetId) return Result.success(Unit)
  val settingsRef = firestore.collection("users").document(targetId).collection("settings").document("theme")
  val legacyRef = firestore.collection("users").document(targetId).collection("theme_prefs").document("current")
  val effectiveBgB64 = p.bgBase64.ifBlank {
    if (p.customBackgroundUrl.startsWith("data:image/", ignoreCase = true)) p.customBackgroundUrl else ""
  }.take(580_000)
  val payload = mapOf(
    "userId" to targetId,
    "themeMode" to p.themeMode,
    "activePresetId" to p.activePresetId,
    "customBackgroundUrl" to p.customBackgroundUrl.take(580_000),
    "customBgType" to p.customBgType,
    "customBgPrimaryHex" to p.customBgPrimaryHex,
    "customBgSecondaryHex" to p.customBgSecondaryHex,
    "backgroundBrightness" to p.backgroundBrightness,
    "overlayAlpha" to p.overlayAlpha,
    "blurIntensity" to p.blurIntensity,
    "imageFitMode" to p.imageFitMode,
    "applyScope" to p.applyScope,
    "bgBase64" to effectiveBgB64,
    "bgHash" to p.bgHash.take(128),
    "updatedAt" to FieldValue.serverTimestamp(),
    "updatedAtMillis" to p.updatedAt
  )
  return try {
    settingsRef.set(payload).await()
    runCatching { legacyRef.set(payload).await() }
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.WRITE, settingsRef.path)
    Result.failure(e)
  }
}

suspend fun LivoCloudWriters.syncAuthSettings(s: AuthSystemSettingsEntity): Result<Unit> =
  writeDoc("auth_system_settings", "current", mapOf(
    "id" to "current", "enableGoogleSignIn" to s.enableGoogleSignIn,
    "enableGmailPassword" to s.enableGmailPassword, "enableGmailCode" to s.enableGmailCode,
    "enableMobilePassword" to s.enableMobilePassword, "enableMobileOtp" to s.enableMobileOtp,
    "enableWhatsAppOtp" to s.enableWhatsAppOtp, "enableLivoIdPassword" to s.enableLivoIdPassword,
    "otpExpirySeconds" to s.otpExpirySeconds, "otpCooldownSeconds" to s.otpCooldownSeconds,
    "maxLoginAttempts" to s.maxLoginAttempts, "lockoutMinutes" to s.lockoutMinutes,
    "otpWebhookUrl" to s.otpWebhookUrl, "isWhatsAppProviderConfigured" to s.isWhatsAppProviderConfigured,
    "updatedBy" to s.updatedBy, "updatedAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.syncUserAuthMethod(m: UserAuthMethodEntity): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  val uid = authUidPublic() ?: return Result.success(Unit)
  val targetId = cleanIdPublic(m.userId)
  if (uid != targetId) return Result.success(Unit)
  val ref = firestore.collection("users").document(targetId).collection("auth_methods").document(cleanIdPublic(m.methodId))
  return try {
    // Store salted PBKDF2 hash metadata strictly under owner-isolated /users/{uid}/auth_methods
    ref.set(mapOf(
      "methodId" to m.methodId, "userId" to targetId, "livoId" to m.livoId,
      "methodType" to m.methodType, "identifier" to m.identifier,
      "passwordSalt" to m.passwordSalt, "passwordHash" to m.passwordHash,
      "isVerified" to m.isVerified, "isEnabled" to m.isEnabled,
      "updatedAt" to FieldValue.serverTimestamp()
    )).await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.WRITE, ref.path)
    Result.failure(e)
  }
}

suspend fun LivoCloudWriters.syncUserAuthSession(s: UserAuthSessionEntity): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  val uid = authUidPublic() ?: return Result.success(Unit)
  val targetId = cleanIdPublic(s.userId)
  if (uid != targetId) return Result.success(Unit)
  val ref = firestore.collection("users").document(targetId).collection("auth_sessions").document(cleanIdPublic(s.sessionId))
  return try {
    ref.set(mapOf(
      "sessionId" to s.sessionId, "userId" to targetId, "deviceLabel" to s.deviceLabel,
      "authMethod" to s.authMethod, "isActive" to s.isActive,
      "createdAt" to s.createdAt, "lastSeenAt" to s.lastSeenAt, "revokedAt" to s.revokedAt,
      "updatedAt" to FieldValue.serverTimestamp()
    )).await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.WRITE, ref.path)
    Result.failure(e)
  }
}

suspend fun LivoCloudWriters.publishLoginAuditLog(l: LoginAuditLogEntity): Result<Unit> =
  writeDoc("login_audit_logs", l.id, mapOf(
    "id" to l.id, "userId" to l.userId, "identifier" to l.identifier,
    "authMethod" to l.authMethod, "status" to l.status, "detail" to l.detail,
    "timestamp" to l.timestamp, "createdAt" to FieldValue.serverTimestamp()
  ))

suspend fun LivoCloudWriters.syncPanelConfig(cfg: PanelConfigEntity): Result<Unit> =
  writeDoc("panel_configs", cfg.panelType, mapOf(
    "id" to cfg.id,
    "panelType" to cfg.panelType,
    "displayName" to cfg.displayName,
    "isEnabled" to cfg.isEnabled,
    "modulesJson" to cfg.modulesJson,
    "isPublished" to cfg.isPublished,
    "version" to cfg.version,
    "lastUpdatedBy" to cfg.lastUpdatedBy,
    "lastUpdatedAt" to cfg.lastUpdatedAt,
    "updatedAt" to FieldValue.serverTimestamp()
  ))

// Real-time cloud listeners attached from LivoCloudSyncEngine.startCloudSync
fun LivoCloudSyncEngine.attachPlatformUpgradeListeners(uid: String) {
  val firestore = firestoreOrNull() ?: return
  val dao = upgradeDatabase.platformUpgradeDao()

  fun DocumentSnapshot.str(k: String, d: String = ""): String = getString(k) ?: d
  fun DocumentSnapshot.lng(k: String, d: Long = 0L): Long = (get(k) as? Number)?.toLong() ?: d
  fun DocumentSnapshot.intVal(k: String, d: Int = 0): Int = (get(k) as? Number)?.toInt() ?: d
  fun DocumentSnapshot.boolVal(k: String, d: Boolean = false): Boolean = getBoolean(k) ?: d

  addUpgradeRegistration(firestore.collection("custom_frames").addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documents.forEach { d ->
        val id = d.str("frameId", d.id)
        if (d.str("name").isNotBlank()) {
          dao.upsertFrame(CustomFrameEntity(
            frameId = id, name = d.str("name"), description = d.str("description"),
            category = d.str("category", "GENERAL"), mediaUrl = d.str("mediaUrl"),
            thumbnailUrl = d.str("thumbnailUrl"), mimeType = d.str("mimeType", "image/png"),
            isAnimated = d.boolVal("isAnimated"), coinPrice = d.lng("coinPrice"),
            isFree = d.boolVal("isFree", true), isVipOnly = d.boolVal("isVipOnly"),
            minVipLevel = d.intVal("minVipLevel"), durationDays = d.intVal("durationDays", -1),
            isEnabled = d.boolVal("isEnabled", true), sortOrder = d.intVal("sortOrder", 1),
            availableFromMillis = d.lng("availableFromMillis"), availableUntilMillis = d.lng("availableUntilMillis"),
            status = d.str("status", "PUBLISHED"), parentAssetId = d.str("parentAssetId"),
            aiPrompt = d.str("aiPrompt"), createdBy = d.str("createdBy", "OFFICIAL")
          ))
        }
      }
    }
  })

  addUpgradeRegistration(firestore.collection("chat_bubbles").addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documents.forEach { d ->
        if (d.str("name").isNotBlank()) {
          dao.upsertBubble(ChatBubbleEntity(
            bubbleId = d.str("bubbleId", d.id), name = d.str("name"), description = d.str("description"),
            mediaUrl = d.str("mediaUrl"), thumbnailUrl = d.str("thumbnailUrl"), mimeType = d.str("mimeType", "image/png"),
            isAnimated = d.boolVal("isAnimated"), bgColorHex = d.lng("bgColorHex", 0xFF1F2347),
            borderColorHex = d.lng("borderColorHex", 0xFF8B5CF6), textColorHex = d.lng("textColorHex", 0xFFFFFFFF),
            coinPrice = d.lng("coinPrice"), isFree = d.boolVal("isFree", true), isVipOnly = d.boolVal("isVipOnly"),
            durationDays = d.intVal("durationDays", -1), isEnabled = d.boolVal("isEnabled", true),
            sortOrder = d.intVal("sortOrder", 1), status = d.str("status", "PUBLISHED"),
            parentAssetId = d.str("parentAssetId"), aiPrompt = d.str("aiPrompt"),
            createdBy = d.str("createdBy", "OFFICIAL"),
            stretchLeft = ((d.get("stretchLeft") as? Number)?.toFloat() ?: 0.25f),
            stretchTop = ((d.get("stretchTop") as? Number)?.toFloat() ?: 0.25f),
            stretchRight = ((d.get("stretchRight") as? Number)?.toFloat() ?: 0.75f),
            stretchBottom = ((d.get("stretchBottom") as? Number)?.toFloat() ?: 0.75f),
            textTheme = d.str("textTheme", "LIGHT")
          ))
        }
      }
    }
  })

  addUpgradeRegistration(firestore.collection("sound_waves").addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documents.forEach { d ->
        if (d.str("name").isNotBlank()) {
          dao.upsertSoundWave(SoundWaveEntity(
            waveId = d.str("waveId", d.id), name = d.str("name"), description = d.str("description"),
            mediaUrl = d.str("mediaUrl"), animationPattern = d.str("animationPattern", "NEON_PULSE"),
            primaryColorHex = d.lng("primaryColorHex", 0xFF22D3EE), secondaryColorHex = d.lng("secondaryColorHex", 0xFF8B5CF6),
            coinPrice = d.lng("coinPrice"), isFree = d.boolVal("isFree", true), durationDays = d.intVal("durationDays", -1),
            isEnabled = d.boolVal("isEnabled", true), sortOrder = d.intVal("sortOrder", 1),
            status = d.str("status", "PUBLISHED"), parentAssetId = d.str("parentAssetId"),
            aiPrompt = d.str("aiPrompt"), createdBy = d.str("createdBy", "OFFICIAL")
          ))
        }
      }
    }
  })

  addUpgradeRegistration(firestore.collection("custom_badges").addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documents.forEach { d ->
        if (d.str("name").isNotBlank()) {
          dao.upsertBadge(CustomBadgeEntity(
            badgeId = d.str("badgeId", d.id), name = d.str("name"), description = d.str("description"),
            imageUrl = d.str("imageUrl"), iconEmoji = d.str("iconEmoji", "🏅"), badgeLevel = d.intVal("badgeLevel", 1),
            rarity = d.str("rarity", "COMMON"), badgeTierType = d.str("badgeTierType", "SPECIAL"),
            coinPrice = d.lng("coinPrice"), isFree = d.boolVal("isFree"), durationDays = d.intVal("durationDays", -1),
            isEnabled = d.boolVal("isEnabled", true), sortOrder = d.intVal("sortOrder", 1),
            status = d.str("status", "PUBLISHED"), parentAssetId = d.str("parentAssetId"),
            aiPrompt = d.str("aiPrompt"), createdBy = d.str("createdBy", "OFFICIAL")
          ))
        }
      }
    }
  })

  addUpgradeRegistration(firestore.collection("custom_emojis").addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documents.forEach { d ->
        if (d.str("name").isNotBlank()) {
          dao.upsertCustomEmoji(CustomEmojiEntity(
            emojiId = d.str("emojiId", d.id), name = d.str("name"), category = d.str("category", "LOVE"),
            mediaUrl = d.str("mediaUrl"), fallbackUnicode = d.str("fallbackUnicode", "✨"),
            mimeType = d.str("mimeType", "image/png"), isAnimated = d.boolVal("isAnimated"),
            accessType = d.str("accessType", "FREE"), coinPrice = d.lng("coinPrice"),
            minVipLevel = d.intVal("minVipLevel"), isEnabled = d.boolVal("isEnabled", true),
            sortOrder = d.intVal("sortOrder", 1), status = d.str("status", "PUBLISHED"),
            parentAssetId = d.str("parentAssetId"), aiPrompt = d.str("aiPrompt"),
            createdBy = d.str("createdBy", "OFFICIAL")
          ))
        }
      }
    }
  })

  addUpgradeRegistration(firestore.collection("managed_media").addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documents.forEach { d ->
        if (d.str("title").isNotBlank()) {
          dao.upsertManagedMedia(ManagedMediaEntity(
            mediaId = d.str("mediaId", d.id), title = d.str("title"), description = d.str("description"),
            category = d.str("category", "IMAGE"), mediaUrl = d.str("mediaUrl"),
            thumbnailUrl = d.str("thumbnailUrl"), mimeType = d.str("mimeType", "image/jpeg"),
            byteSize = d.lng("byteSize"), isEnabled = d.boolVal("isEnabled", true),
            displayOrder = d.intVal("displayOrder", 1), uploadedBy = d.str("uploadedBy", "OFFICIAL"),
            uploadedByName = d.str("uploadedByName"), createdAt = d.lng("createdAt"),
            status = d.str("status", "PUBLISHED"), parentAssetId = d.str("parentAssetId"),
            aiPrompt = d.str("aiPrompt")
          ))
        }
      }
    }
  })

  addUpgradeRegistration(firestore.collection("vip_levels").addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documents.forEach { d ->
        val lvl = d.intVal("level", d.id.removePrefix("vip_").toIntOrNull() ?: 0)
        if (lvl in 1..7 && d.str("name").isNotBlank()) {
          upgradeDatabase.growthAndBannerDao().upsertVipLevel(VipLevelConfigEntity(
            level = lvl, name = d.str("name"), tagLabel = d.str("tagLabel", "VIP $lvl"),
            subtitle = d.str("subtitle"), base30DayCoins = d.lng("base30DayCoins"),
            primaryColorHex = d.lng("primaryColorHex", 0xFF8B5CF6),
            secondaryColorHex = d.lng("secondaryColorHex", 0xFF22D3EE),
            glowColorHex = d.lng("glowColorHex", 0xFF8B5CF6),
            nameColorHex = d.lng("nameColorHex", 0xFFFFFFFF),
            badgeIcon = d.str("badgeIcon", "👑"), frameName = d.str("frameName"),
            entranceStyle = d.str("entranceStyle", "ROYAL_ARRIVAL"),
            benefitsSummary = d.str("benefitsSummary"),
            isEnabled = d.boolVal("isEnabled", true),
            hasAvatarFrame = d.boolVal("hasAvatarFrame", true),
            hasEntryEffect = d.boolVal("hasEntryEffect", true),
            hasChatBubble = d.boolVal("hasChatBubble", true),
            hasSoundWaveRing = d.boolVal("hasSoundWaveRing", true),
            hasProfileCard = d.boolVal("hasProfileCard", true),
            hasVipBadge = d.boolVal("hasVipBadge", true),
            hasNameColor = d.boolVal("hasNameColor", true),
            hasExclusiveEmojis = d.boolVal("hasExclusiveEmojis", false),
            hasExclusiveGifts = d.boolVal("hasExclusiveGifts", false),
            avatarFrameId = d.str("avatarFrameId"),
            entryEffectId = d.str("entryEffectId"),
            chatBubbleId = d.str("chatBubbleId"),
            soundWaveId = d.str("soundWaveId"),
            profileCardId = d.str("profileCardId"),
            badgeIconUrl = d.str("badgeIconUrl"),
            nameColorEndHex = d.lng("nameColorEndHex", 0L),
            sampleBubbleText = d.str("sampleBubbleText", "Welcome to MILO VIP!"),
            minSpendCoins = d.lng("minSpendCoins", 0L),
            durationDaysDefault = d.intVal("durationDaysDefault", 30)
          ))
        }
      }
    }
  })

  addUpgradeRegistration(firestore.collection("level_tier_configs").addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documents.forEach { d ->
        val cid = d.str("configId", d.id)
        val sysType = d.str("systemType")
        val lvl = d.intVal("level")
        if (cid.isNotBlank() && sysType.isNotBlank() && lvl in 1..100) {
          dao.upsertLevelTierConfig(LevelTierConfigEntity(
            configId = cid, systemType = sysType, level = lvl,
            requiredPoints = d.lng("requiredPoints"), tierName = d.str("tierName", "Tier $lvl"),
            badgeIcon = d.str("badgeIcon", "⭐"),
            primaryColorHex = d.lng("primaryColorHex", 0xFF8B5CF6),
            secondaryColorHex = d.lng("secondaryColorHex", 0xFF22D3EE),
            rewardFrameId = d.str("rewardFrameId"), rewardBubbleId = d.str("rewardBubbleId"),
            rewardWaveId = d.str("rewardWaveId"), rewardBadgeId = d.str("rewardBadgeId"),
            rewardSummary = d.str("rewardSummary")
          ))
        }
      }
    }
  })

  addUpgradeRegistration(firestore.collection("game_modules").addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documents.forEach { d ->
        if (d.str("name").isNotBlank()) {
          dao.upsertGameModule(GameModuleEntity(
            gameId = d.str("gameId", d.id), name = d.str("name"), description = d.str("description"),
            category = d.str("category", "CASUAL"), iconUrl = d.str("iconUrl"), bannerUrl = d.str("bannerUrl"),
            iconEmoji = d.str("iconEmoji", "🎮"), gameTypeKey = d.str("gameTypeKey", "LUDO_ARENA"),
            html5PackageUrl = d.str("html5PackageUrl"), entryFeeCoins = d.lng("entryFeeCoins"),
            rewardCoins = d.lng("rewardCoins", 200L), minPlayers = d.intVal("minPlayers", 1),
            maxPlayers = d.intVal("maxPlayers", 8), isFeatured = d.boolVal("isFeatured"),
            isEnabled = d.boolVal("isEnabled", true), displayOrder = d.intVal("displayOrder", 1),
            totalPlays = d.lng("totalPlays")
          ))
        }
      }
    }
  })

  addUpgradeRegistration(firestore.collection("level_progress").addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documents.forEach { d ->
        val pUid = d.str("userId", d.id)
        if (pUid.isNotBlank()) {
          val resolvedCharmExp = d.lng("charmExp").takeIf { it > 0L } ?: d.lng("charmPoints")
          val resolvedWealthExp = d.lng("wealthExp").takeIf { it > 0L } ?: d.lng("wealthPoints")
          dao.upsertUserLevelProgress(UserLevelProgressEntity(
            userId = pUid, userLivoId = d.lng("userLivoId"), userName = d.str("userName"),
            userAvatar = d.str("userAvatar"), charmPoints = resolvedCharmExp,
            charmLevel = d.intVal("charmLevel", 1).coerceIn(1, 100), charmDailyPoints = d.lng("charmDailyPoints"),
            charmWeeklyPoints = d.lng("charmWeeklyPoints"), charmMonthlyPoints = d.lng("charmMonthlyPoints"),
            charmYearlyPoints = d.lng("charmYearlyPoints"), wealthPoints = resolvedWealthExp,
            wealthLevel = d.intVal("wealthLevel", 1).coerceIn(1, 100), wealthDailyPoints = d.lng("wealthDailyPoints"),
            wealthWeeklyPoints = d.lng("wealthWeeklyPoints"), wealthMonthlyPoints = d.lng("wealthMonthlyPoints"),
            wealthYearlyPoints = d.lng("wealthYearlyPoints"), lastUpdatedMillis = d.lng("lastUpdatedMillis")
          ))
        }
      }
    }
  })

  addUpgradeRegistration(firestore.collection("couple_relationships").addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documents.forEach { d ->
        if (d.str("partnerOneId").isNotBlank()) {
          dao.upsertCoupleRelationship(CoupleRelationshipEntity(
            relationshipId = d.str("relationshipId", d.id),
            partnerOneId = d.str("partnerOneId"), partnerOneLivoId = d.lng("partnerOneLivoId"),
            partnerOneName = d.str("partnerOneName"), partnerOneAvatar = d.str("partnerOneAvatar"),
            partnerTwoId = d.str("partnerTwoId"), partnerTwoLivoId = d.lng("partnerTwoLivoId"),
            partnerTwoName = d.str("partnerTwoName"), partnerTwoAvatar = d.str("partnerTwoAvatar"),
            relationshipTitle = d.str("relationshipTitle", "Soulmate"), status = d.str("status", "ACTIVE"),
            couplePoints = d.lng("couplePoints"), coupleLevel = d.intVal("coupleLevel", 1),
            isPublicOnProfile = d.boolVal("isPublicOnProfile", true),
            connectedAt = d.lng("connectedAt"), anniversaryAt = d.lng("anniversaryAt"), endedAt = d.lng("endedAt")
          ))
        }
      }
    }
  })

  addUpgradeRegistration(firestore.collection("entry_effects").addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documents.forEach { d ->
        if (d.str("name").isNotBlank()) {
          dao.upsertEntryEffect(EntryEffectEntity(
            effectId = d.str("effectId", d.id),
            name = d.str("name"),
            description = d.str("description"),
            mediaUrl = d.str("mediaUrl"),
            animationStyle = d.str("animationStyle", "ROYAL_ARRIVAL"),
            primaryColorHex = d.lng("primaryColorHex", d.lng("accentColorHex", 0xFF8B5CF6)),
            secondaryColorHex = d.lng("secondaryColorHex", 0xFF22D3EE),
            durationSec = d.intVal("durationSec", d.intVal("durationSeconds", 4)),
            coinPrice = d.lng("coinPrice"),
            isFree = d.boolVal("isFree"),
            isEnabled = d.boolVal("isEnabled", true),
            sortOrder = d.intVal("sortOrder", 1),
            createdBy = d.str("createdBy", "OFFICIAL"),
            category = d.str("category", "GENERAL"),
            videoUrl = d.str("videoUrl"),
            soundUrl = d.str("soundUrl"),
            backgroundUrl = d.str("backgroundUrl"),
            speedMultiplier = ((d.get("speedMultiplier") as? Number)?.toFloat() ?: 1.0f),
            displayPosition = d.str("displayPosition", "BELOW_SEATS"),
            isVipOnly = d.boolVal("isVipOnly"),
            minVipLevel = d.intVal("minVipLevel"),
            durationDays = d.intVal("durationDays", -1),
            availableFromMillis = d.lng("availableFromMillis"),
            availableUntilMillis = d.lng("availableUntilMillis"),
            status = d.str("status", "PUBLISHED"),
            parentAssetId = d.str("parentAssetId"),
            aiPrompt = d.str("aiPrompt"),
            aiAnalysis = d.str("aiAnalysis"),
            entryBannerImageUrl = d.str("entryBannerImageUrl"),
            entryEffectVideoUrl = d.str("entryEffectVideoUrl"),
            targetType = EntryEffectTargetType.normalize(d.str("targetType", EntryEffectTargetType.EQUIPPED)),
            targetValue = d.str("targetValue")
          ))
        }
      }
    }
  })

  addUpgradeRegistration(firestore.collection("user_decorations").whereEqualTo("userId", uid).addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documents.forEach { d ->
        val aType = d.str("assetType")
        val aId = d.str("assetId")
        if (aType.isNotBlank() && aId.isNotBlank()) {
          dao.upsertUserDecoration(UserDecorationOwnershipEntity(
            userId = d.str("userId", uid), assetType = aType, assetId = aId,
            assetName = d.str("assetName", aId), isEquipped = d.boolVal("isEquipped"),
            assignedBy = d.str("assignedBy", "STORE"), acquiredAt = d.lng("acquiredAt"),
            expiresAt = d.lng("expiresAt", -1L)
          ))
        }
      }
    }
  })

  fun parseCoupleRequest(d: DocumentSnapshot): CoupleRequestEntity = CoupleRequestEntity(
    requestId = d.str("requestId", d.id), senderId = d.str("senderId"),
    senderLivoId = d.lng("senderLivoId"), senderName = d.str("senderName"),
    senderAvatar = d.str("senderAvatar"), receiverId = d.str("receiverId"),
    receiverLivoId = d.lng("receiverLivoId"), receiverName = d.str("receiverName"),
    receiverAvatar = d.str("receiverAvatar"), relationshipTitle = d.str("relationshipTitle", "Soulmate"),
    message = d.str("message"), bindCostCoins = d.lng("bindCostCoins", 50_000L),
    coinSettled = d.boolVal("coinSettled"), status = d.str("status", "PENDING"),
    createdAt = d.lng("createdAt"), respondedAt = d.lng("respondedAt")
  )

  addUpgradeRegistration(
    firestore.collection("couple_requests").whereEqualTo("receiverId", uid).addSnapshotListener { snaps, err ->
      if (err != null || snaps == null) return@addSnapshotListener
      upgradeSyncScope.launch {
        snaps.documents.forEach { d -> dao.upsertCoupleRequest(parseCoupleRequest(d)) }
      }
    }
  )

  addUpgradeRegistration(
    firestore.collection("couple_requests").whereEqualTo("senderId", uid).addSnapshotListener { snaps, err ->
      if (err != null || snaps == null) return@addSnapshotListener
      upgradeSyncScope.launch {
        snaps.documents.forEach { d ->
          val req = parseCoupleRequest(d)
          dao.upsertCoupleRequest(req)
          if (req.status == "ACCEPTED" && !req.coinSettled) {
            onOutgoingCoupleRequestAccepted(req)
          }
        }
      }
    }
  )

  addUpgradeRegistration(firestore.collection("app_theme_presets").addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documents.forEach { d ->
        if (d.str("name").isNotBlank()) {
          dao.upsertThemePreset(AppThemePresetEntity(
            themeId = d.str("themeId", d.id), name = d.str("name"), category = d.str("category", "DARK"),
            baseMode = d.str("baseMode", "BLACK"), primaryColorHex = d.lng("primaryColorHex", 0xFF8B5CF6),
            secondaryColorHex = d.lng("secondaryColorHex", 0xFF22D3EE),
            backgroundStartHex = d.lng("backgroundStartHex", 0xFF060714),
            backgroundEndHex = d.lng("backgroundEndHex", 0xFF14102C),
            cardSurfaceHex = d.lng("cardSurfaceHex", 0xFF13152A),
            backgroundImageUrl = d.str("backgroundImageUrl"), coinPrice = d.lng("coinPrice"),
            isFree = d.boolVal("isFree", true), isVipOnly = d.boolVal("isVipOnly"),
            isEnabled = d.boolVal("isEnabled", true), sortOrder = d.intVal("sortOrder", 1),
            createdBy = d.str("createdBy", "OFFICIAL")
          ))
        }
      }
    }
  })

  // Own custom app background & theme preferences (users/{uid}/settings/theme)
  addUpgradeRegistration(
    firestore.collection("users").document(uid).collection("settings").document("theme")
      .addSnapshotListener { d, err ->
        if (err != null || d == null || !d.exists()) return@addSnapshotListener
        upgradeSyncScope.launch {
          val bgB64 = d.str("bgBase64").ifBlank {
            d.str("customBackgroundUrl").takeIf { it.startsWith("data:image/", ignoreCase = true) }.orEmpty()
          }
          val bgHash = d.str("bgHash")
          val customUrl = d.str("customBackgroundUrl").ifBlank { bgB64 }
          val prefs = UserThemePreferencesEntity(
            userId = uid,
            themeMode = d.str("themeMode", if (bgB64.isNotBlank()) "CUSTOM" else "BLACK"),
            activePresetId = d.str("activePresetId", "preset_livo_night"),
            customBackgroundUrl = customUrl,
            customBgType = d.str("customBgType", if (bgB64.isNotBlank()) "IMAGE" else "SOLID"),
            customBgPrimaryHex = d.lng("customBgPrimaryHex", 0xFF0A0D1C),
            customBgSecondaryHex = d.lng("customBgSecondaryHex", 0xFF1F1638),
            backgroundBrightness = ((d.get("backgroundBrightness") as? Number)?.toFloat() ?: 0.72f),
            overlayAlpha = ((d.get("overlayAlpha") as? Number)?.toFloat() ?: 0.40f),
            blurIntensity = ((d.get("blurIntensity") as? Number)?.toFloat() ?: 0f),
            imageFitMode = d.str("imageFitMode", "CROP"),
            applyScope = d.str("applyScope", "WHOLE_APP"),
            updatedAt = d.lng("updatedAtMillis", d.timestampMillis("updatedAt")),
            bgBase64 = bgB64,
            bgHash = bgHash
          )
          if (bgB64.isNotBlank()) {
            com.example.data.media.LivoImageProcessor.saveThemeWallpaperCache(upgradeContext, uid, bgHash, bgB64)
          } else {
            com.example.data.media.LivoImageProcessor.clearThemeWallpaperCache(upgradeContext, uid)
          }
          dao.upsertUserThemePrefs(prefs)
        }
      }
  )

  addUpgradeRegistration(firestore.collection("auth_system_settings").document("current").addSnapshotListener { d, err ->
    if (err != null || d == null || !d.exists()) return@addSnapshotListener
    upgradeSyncScope.launch {
      dao.upsertAuthSettings(AuthSystemSettingsEntity(
        id = "current",
        enableGoogleSignIn = d.boolVal("enableGoogleSignIn", true),
        enableGmailPassword = d.boolVal("enableGmailPassword", true),
        enableGmailCode = d.boolVal("enableGmailCode", true),
        enableMobilePassword = d.boolVal("enableMobilePassword", true),
        enableMobileOtp = d.boolVal("enableMobileOtp", true),
        enableWhatsAppOtp = d.boolVal("enableWhatsAppOtp", true),
        enableLivoIdPassword = d.boolVal("enableLivoIdPassword", true),
        otpExpirySeconds = d.intVal("otpExpirySeconds", 300),
        otpCooldownSeconds = d.intVal("otpCooldownSeconds", 60),
        maxLoginAttempts = d.intVal("maxLoginAttempts", 5),
        lockoutMinutes = d.intVal("lockoutMinutes", 15),
        otpWebhookUrl = d.str("otpWebhookUrl"),
        isWhatsAppProviderConfigured = d.boolVal("isWhatsAppProviderConfigured"),
        updatedBy = d.str("updatedBy", "OFFICIAL")
      ))
    }
  })
  addUpgradeRegistration(firestore.collection("panel_configs").addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documents.forEach { d ->
        val pType = d.str("panelType", d.id)
        if (pType.isNotBlank()) {
          upgradeDatabase.panelDao().insertPanelConfig(
            PanelConfigEntity(
              id = d.str("id", pType),
              panelType = pType,
              displayName = d.str("displayName", pType),
              isEnabled = d.boolVal("isEnabled", true),
              modulesJson = d.str("modulesJson", "[]"),
              isPublished = d.boolVal("isPublished", true),
              version = d.intVal("version", 1).coerceAtLeast(1),
              lastUpdatedBy = d.str("lastUpdatedBy", "Official"),
              lastUpdatedAt = d.lng("lastUpdatedAt", d.timestampMillis("updatedAt"))
            )
          )
        }
      }
    }
  })
  attachCosmeticAndCpStudioListeners()
  attachRoleAssetListeners(uid)
}
