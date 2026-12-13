package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.local.LivoDatabase
import com.example.data.media.LivoImagePreset
import com.example.data.media.LivoImageProcessor
import com.example.data.model.*
import com.example.data.remote.cloud.LivoCloudMediaManager
import com.example.data.remote.cloud.LivoCloudWriters
import com.example.data.remote.cloud.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

class ManagerAssetsEngine(
  private val database: LivoDatabase,
  private val mediaManager: LivoCloudMediaManager,
  private val getCurrentUser: () -> UserEntity?,
  private val onUserMutated: suspend (String) -> Unit,
  private val cloudWriters: () -> LivoCloudWriters
) {
  private val dao = database.platformUpgradeDao()

  // Live reactive streams
  fun observeAllFrames(): Flow<List<CustomFrameEntity>> = dao.observeAllFrames()
  fun observeEnabledFrames(): Flow<List<CustomFrameEntity>> = dao.observeEnabledFrames()
  fun observeAllBubbles(): Flow<List<ChatBubbleEntity>> = dao.observeAllBubbles()
  fun observeEnabledBubbles(): Flow<List<ChatBubbleEntity>> = dao.observeEnabledBubbles()
  fun observeAllSoundWaves(): Flow<List<SoundWaveEntity>> = dao.observeAllSoundWaves()
  fun observeEnabledSoundWaves(): Flow<List<SoundWaveEntity>> = dao.observeEnabledSoundWaves()
  fun observeAllBadges(): Flow<List<CustomBadgeEntity>> = dao.observeAllBadges()
  fun observeEnabledBadges(): Flow<List<CustomBadgeEntity>> = dao.observeEnabledBadges()
  fun observeAllEntryEffects(): Flow<List<EntryEffectEntity>> = dao.observeAllEntryEffects()
  fun observeEnabledEntryEffects(): Flow<List<EntryEffectEntity>> = dao.observeEnabledEntryEffects()
  fun observeUserBadges(userId: String): Flow<List<UserBadgeAssignmentEntity>> = dao.observeUserBadges(userId)
  fun observeAllBadgeAssignments(): Flow<List<UserBadgeAssignmentEntity>> = dao.observeAllBadgeAssignments()
  fun observeUserDecorations(userId: String): Flow<List<UserDecorationOwnershipEntity>> = dao.observeUserDecorations(userId)
  fun observeAllEquippedDecorations(): Flow<List<UserDecorationOwnershipEntity>> = dao.observeAllEquippedDecorations()
  fun observeAllManagedMedia(): Flow<List<ManagedMediaEntity>> = dao.observeAllManagedMedia()
  fun observeEnabledManagedMedia(): Flow<List<ManagedMediaEntity>> = dao.observeEnabledManagedMedia()
  fun observeAllGameModules(): Flow<List<GameModuleEntity>> = dao.observeAllGameModules()
  fun observeEnabledGameModules(): Flow<List<GameModuleEntity>> = dao.observeEnabledGameModules()
  fun observeAllCustomEmojis(): Flow<List<CustomEmojiEntity>> = dao.observeAllCustomEmojis()
  fun observeEnabledCustomEmojis(): Flow<List<CustomEmojiEntity>> = dao.observeEnabledCustomEmojis()
  fun observeAllManagerPermissions(): Flow<List<ManagerRolePermissionEntity>> = dao.observeAllManagerPermissions()
  fun observeManagerPermission(userId: String): Flow<ManagerRolePermissionEntity?> = dao.observeManagerPermissionForUser(userId)
  fun observeUploadLogs(): Flow<List<UploadLogEntity>> = dao.observeUploadLogs()

  fun observeEquippedDecorationMap(assetType: String): Flow<Map<String, String>> =
    dao.observeAllEquippedDecorations().map { list ->
      val now = System.currentTimeMillis()
      list.filter { it.assetType == assetType && it.isEquipped && (it.expiresAt <= 0L || it.expiresAt > now) }
        .associate { it.userId to it.assetId }
    }

  enum class StoreCategory(val label: String, val assetType: String) {
    ENTRY_EFFECT("Entry Effects", "ENTRY_EFFECT"),
    FRAME("Profile Frames", "FRAME"),
    AVATAR_DECORATION("Avatar Decorations", "AVATAR_DECORATION"),
    BADGE("Badges", "BADGE"),
    BUBBLE("Chat Bubbles", "BUBBLE"),
    SOUND_WAVE("Sound Waves", "SOUND_WAVE"),
    THEME("Themes", "THEME")
  }

  data class LivoStoreCatalogItem(
    val id: String,
    val category: StoreCategory,
    val name: String,
    val description: String,
    val previewEmoji: String,
    val mediaUrl: String,
    val primaryColorHex: Long,
    val secondaryColorHex: Long,
    val coinPrice: Long,
    val isFree: Boolean,
    val isVipOnly: Boolean,
    val minVipLevel: Int,
    val durationDays: Int
  )

  fun observeUnifiedStoreCatalog(): Flow<List<LivoStoreCatalogItem>> {
    val firstFive = kotlinx.coroutines.flow.combine(
      dao.observeEnabledEntryEffects(),
      dao.observeEnabledFrames(),
      dao.observeEnabledBadges(),
      dao.observeEnabledBubbles(),
      dao.observeEnabledSoundWaves()
    ) { effects, frames, badges, bubbles, waves ->
      val list = mutableListOf<LivoStoreCatalogItem>()
      effects.forEach { eff ->
        val emoji = when (eff.animationStyle) {
          "PHOENIX_FLAME" -> "🔥"
          "NEON_STREAK" -> "⚡"
          "STAR_PORTAL" -> "🌌"
          else -> "👑"
        }
        list += LivoStoreCatalogItem(
          id = eff.effectId,
          category = StoreCategory.ENTRY_EFFECT,
          name = eff.name,
          description = eff.description.ifBlank { "${eff.durationSec}s room entrance animation" },
          previewEmoji = emoji,
          mediaUrl = eff.mediaUrl,
          primaryColorHex = eff.primaryColorHex,
          secondaryColorHex = eff.secondaryColorHex,
          coinPrice = eff.coinPrice,
          isFree = eff.isFree || eff.coinPrice <= 0L,
          isVipOnly = false,
          minVipLevel = 0,
          durationDays = -1
        )
      }
      frames.forEach { frm ->
        val cat = if (frm.category.equals("AVATAR_DECORATION", ignoreCase = true)) {
          StoreCategory.AVATAR_DECORATION
        } else {
          StoreCategory.FRAME
        }
        list += LivoStoreCatalogItem(
          id = frm.frameId,
          category = cat,
          name = frm.name,
          description = frm.description,
          previewEmoji = if (cat == StoreCategory.AVATAR_DECORATION) "✨" else "🖼️",
          mediaUrl = frm.mediaUrl,
          primaryColorHex = when {
            frm.category == "VIP" || frm.category == "ROYAL" -> 0xFFF59E0BL
            cat == StoreCategory.AVATAR_DECORATION -> 0xFFEC4899L
            else -> 0xFF8B5CF6L
          },
          secondaryColorHex = 0xFF22D3EEL,
          coinPrice = frm.coinPrice,
          isFree = frm.isFree || frm.coinPrice <= 0L,
          isVipOnly = frm.isVipOnly,
          minVipLevel = frm.minVipLevel,
          durationDays = frm.durationDays
        )
      }
      badges.forEach { bdg ->
        list += LivoStoreCatalogItem(
          id = bdg.badgeId,
          category = StoreCategory.BADGE,
          name = bdg.name,
          description = "${bdg.rarity} • ${bdg.description}".trim(' ', '•'),
          previewEmoji = bdg.iconEmoji,
          mediaUrl = bdg.imageUrl,
          primaryColorHex = 0xFFF59E0BL,
          secondaryColorHex = 0xFFEC4899L,
          coinPrice = bdg.coinPrice,
          isFree = bdg.isFree || bdg.coinPrice <= 0L,
          isVipOnly = bdg.badgeTierType.equals("VIP", ignoreCase = true),
          minVipLevel = if (bdg.badgeTierType.equals("VIP", ignoreCase = true)) 1 else 0,
          durationDays = bdg.durationDays
        )
      }
      bubbles.forEach { bbl ->
        list += LivoStoreCatalogItem(
          id = bbl.bubbleId,
          category = StoreCategory.BUBBLE,
          name = bbl.name,
          description = bbl.description,
          previewEmoji = "💬",
          mediaUrl = bbl.mediaUrl,
          primaryColorHex = bbl.borderColorHex,
          secondaryColorHex = bbl.bgColorHex,
          coinPrice = bbl.coinPrice,
          isFree = bbl.isFree || bbl.coinPrice <= 0L,
          isVipOnly = bbl.isVipOnly,
          minVipLevel = if (bbl.isVipOnly) 1 else 0,
          durationDays = bbl.durationDays
        )
      }
      waves.forEach { wav ->
        list += LivoStoreCatalogItem(
          id = wav.waveId,
          category = StoreCategory.SOUND_WAVE,
          name = wav.name,
          description = wav.description.ifBlank { wav.animationPattern },
          previewEmoji = "〰️",
          mediaUrl = wav.mediaUrl,
          primaryColorHex = wav.primaryColorHex,
          secondaryColorHex = wav.secondaryColorHex,
          coinPrice = wav.coinPrice,
          isFree = wav.isFree || wav.coinPrice <= 0L,
          isVipOnly = false,
          minVipLevel = 0,
          durationDays = wav.durationDays
        )
      }
      list
    }
    return kotlinx.coroutines.flow.combine(firstFive, dao.observeEnabledThemePresets()) { base, themes ->
      val themeItems = themes.map { thm ->
        LivoStoreCatalogItem(
          id = thm.themeId,
          category = StoreCategory.THEME,
          name = thm.name,
          description = "${thm.baseMode} theme preset",
          previewEmoji = "🎨",
          mediaUrl = thm.backgroundImageUrl,
          primaryColorHex = thm.primaryColorHex,
          secondaryColorHex = thm.secondaryColorHex,
          coinPrice = thm.coinPrice,
          isFree = thm.isFree || thm.coinPrice <= 0L,
          isVipOnly = thm.isVipOnly,
          minVipLevel = if (thm.isVipOnly) 1 else 0,
          durationDays = -1
        )
      }
      base + themeItems
    }
  }

  suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
    val existingFrames = dao.observeAllFrames().firstOrNull().orEmpty()
    if (existingFrames.isEmpty()) {
      listOf(
        CustomFrameEntity("frm_aurora_crown", "Aurora Crown", "Shimmering cosmic halo", "VIP", "", "", "image/png", false, 0L, true, false, 0, -1, true, 1),
        CustomFrameEntity("frm_royal_gold", "Royal Sovereign", "Official gold filigree border", "ROYAL", "", "", "image/png", false, 800L, false, false, 0, 30, true, 2),
        CustomFrameEntity("frm_neon_cyber", "Cyber Neon Ring", "Electric cyan neon ring", "GENERAL", "", "", "image/png", false, 400L, false, false, 0, 15, true, 3),
        CustomFrameEntity("dec_celestial_halo", "Celestial Star Halo", "Floating starlight avatar decoration", "AVATAR_DECORATION", "", "", "image/png", false, 650L, false, false, 0, 30, true, 4),
        CustomFrameEntity("dec_sakura_petals", "Sakura Glow Ring", "Blossom pink avatar aura decoration", "AVATAR_DECORATION", "", "", "image/png", false, 450L, false, false, 0, 30, true, 5)
      ).forEach { dao.upsertFrame(it) }
    } else if (existingFrames.none { it.category.equals("AVATAR_DECORATION", ignoreCase = true) }) {
      listOf(
        CustomFrameEntity("dec_celestial_halo", "Celestial Star Halo", "Floating starlight avatar decoration", "AVATAR_DECORATION", "", "", "image/png", false, 650L, false, false, 0, 30, true, 4),
        CustomFrameEntity("dec_sakura_petals", "Sakura Glow Ring", "Blossom pink avatar aura decoration", "AVATAR_DECORATION", "", "", "image/png", false, 450L, false, false, 0, 30, true, 5)
      ).forEach { dao.upsertFrame(it) }
    }
    if (dao.observeAllEntryEffects().firstOrNull().isNullOrEmpty()) {
      listOf(
        EntryEffectEntity("eff_galaxy_arrival", "Galaxy Arrival", "Luminous violet nebula entrance swirl", "", "STAR_PORTAL", 0xFF8B5CF6, 0xFF22D3EE, 4, 1200L, false, true, 1),
        EntryEffectEntity("eff_golden_chariot", "Golden Chariot", "Royal gold crest spotlight on room join", "", "ROYAL_ARRIVAL", 0xFFF59E0B, 0xFFFDE047, 5, 3500L, false, true, 2),
        EntryEffectEntity("eff_phoenix_wings", "Phoenix Wings", "Fiery crimson-gold wing reveal", "", "PHOENIX_FLAME", 0xFFEF4444, 0xFFF97316, 5, 5000L, false, true, 3),
        EntryEffectEntity("eff_cyber_pulse", "Cyber Neon Pulse", "Electric cyan holographic ring entrance", "", "NEON_STREAK", 0xFF06B6D4, 0xFF3B82F6, 4, 900L, false, true, 4)
      ).forEach { dao.upsertEntryEffect(it) }
    }
    if (dao.observeAllBubbles().firstOrNull().isNullOrEmpty()) {
      listOf(
        ChatBubbleEntity("bbl_midnight_velvet", "Midnight Velvet", "Default deep violet bubble", "", "", "image/png", false, 0xCC1B1F3B, 0xFF8B5CF6, 0xFFFFFFFF, 0L, true, false, -1, true, 1),
        ChatBubbleEntity("bbl_golden_star", "Golden Starlight", "Warm golden trim bubble", "", "", "image/png", false, 0xCC2C1E0B, 0xFFF59E0B, 0xFFFEF3C7, 300L, false, false, 30, true, 2),
        ChatBubbleEntity("bbl_rose_silk", "Rose Velvet", "Romantic pink chat bubble", "", "", "image/png", false, 0xCC341127, 0xFFF43F5E, 0xFFFFE4E6, 250L, false, false, 30, true, 3)
      ).forEach { dao.upsertBubble(it) }
    }
    if (dao.observeAllSoundWaves().firstOrNull().isNullOrEmpty()) {
      listOf(
        SoundWaveEntity("wave_neon_pulse", "Neon Pulse", "Emerald & cyan acoustic halo", "", "NEON_PULSE", 0xFF10B981, 0xFF22D3EE, 0L, true, -1, true, 1),
        SoundWaveEntity("wave_royal_gold", "Golden Ripple", "Royal double gold audio ring", "", "RIPPLE_GOLD", 0xFFF59E0B, 0xFFFDE047, 500L, false, 30, true, 2),
        SoundWaveEntity("wave_aurora_eq", "Aurora Equalizer", "Animated violet-cyan equalizer aura", "", "AURORA_RING", 0xFF8B5CF6, 0xFFEC4899, 600L, false, 30, true, 3)
      ).forEach { dao.upsertSoundWave(it) }
    }
    if (dao.observeAllBadges().firstOrNull().isNullOrEmpty()) {
      listOf(
        CustomBadgeEntity("bdg_founder_star", "Founder's Crest", "Livo founding star medal", "", "🌟", 5, "LEGENDARY", "ROYAL", 0L, true, -1, true, 1),
        CustomBadgeEntity("bdg_voice_champ", "Voice Champion", "Top active room speaker", "", "🎙️", 3, "EPIC", "PREMIUM", 450L, false, 30, true, 2),
        CustomBadgeEntity("bdg_vip_diamond", "Diamond Patron", "Elite VIP collector badge", "", "💎", 4, "ROYAL", "VIP", 1000L, false, 30, true, 3)
      ).forEach { dao.upsertBadge(it) }
    }
    if (dao.observeAllGameModules().firstOrNull().isNullOrEmpty()) {
      listOf(
        GameModuleEntity("gm_ludo", "Ludo Arena", "4-player classic race board", "BOARD", "", "", "🎲", "LUDO_ARENA", "", 0L, 300L, 1, 4, true, true, 1),
        GameModuleEntity("gm_2048", "2048 Tile Clash", "Slide & merge puzzle challenge", "PUZZLE", "", "", "🧩", "PUZZLE_2048", "", 0L, 250L, 1, 8, true, true, 2),
        GameModuleEntity("gm_memory", "Memory Flip", "Fast visual pair matching board", "CASUAL", "", "", "🃏", "MEMORY_MATCH", "", 0L, 200L, 1, 8, false, true, 3),
        GameModuleEntity("gm_reaction", "Neon Reflex Tap", "Timed arcade speed challenge", "ARCADE", "", "", "⚡", "REACTION_TAP", "", 0L, 200L, 1, 8, false, true, 4),
        GameModuleEntity("gm_lucky_dice", "Royal Dice Roll", "Multi-seat lucky dice duel", "MULTIPLAYER", "", "", "🎯", "LUCKY_DICE", "", 0L, 250L, 1, 8, false, true, 5),
        GameModuleEntity("gm_trivia", "Livo Trivia Rush", "Live room quiz challenge", "ROOM", "", "", "🧠", "QUIZ_DUEL", "", 0L, 220L, 1, 8, false, true, 6)
      ).forEach { dao.upsertGameModule(it) }
    }
    if (dao.observeAllCustomEmojis().firstOrNull().isNullOrEmpty()) {
      listOf(
        CustomEmojiEntity("emo_heart_spark", "Heart Spark", "LOVE", "", "💖", "image/png", false, "FREE", 0L, 0, true, 1),
        CustomEmojiEntity("emo_laugh_joy", "Joy Burst", "FUNNY", "", "😂", "image/png", false, "FREE", 0L, 0, true, 2),
        CustomEmojiEntity("emo_party_happy", "Party Vibe", "HAPPY", "", "🥳", "image/png", false, "FREE", 0L, 0, true, 3),
        CustomEmojiEntity("emo_cry_sad", "Teary Eyes", "SAD", "", "🥹", "image/png", false, "FREE", 0L, 0, true, 4),
        CustomEmojiEntity("emo_rage_fire", "Fire Hype", "ANGRY", "", "🔥", "image/png", false, "FREE", 0L, 0, true, 5),
        CustomEmojiEntity("emo_panda_wave", "Panda Hi", "ANIMALS", "", "🐼", "image/png", false, "FREE", 0L, 0, true, 6),
        CustomEmojiEntity("emo_crown_royal", "Royal Crown", "VIP", "", "👑", "image/png", true, "VIP", 0L, 1, true, 7),
        CustomEmojiEntity("emo_diamond_vip", "Diamond Flex", "SPECIAL", "", "💎", "image/png", true, "PAID", 100L, 0, true, 8)
      ).forEach { dao.upsertCustomEmoji(it) }
    }
  }

  suspend fun canManageCapability(userId: String, capability: String): Boolean {
    val user = database.userDao().getUserById(userId) ?: return false
    if (user.role == UserRole.OFFICIAL || user.role == UserRole.SUPER_ADMIN || user.role == UserRole.MANAGER) {
      return true
    }
    val perm = dao.getManagerPermissionForUser(userId) ?: return false
    if (!perm.isEnabled) return false
    return when (capability) {
      "FRAMES" -> perm.canManageFrames
      "BUBBLES" -> perm.canManageBubbles
      "SOUND_WAVES" -> perm.canManageSoundWaves
      "BADGES" -> perm.canManageBadges
      "MEDIA" -> perm.canManageMedia
      "GAMES" -> perm.canManageGames
      "EMOJIS" -> perm.canManageEmojis
      "LEVELS" -> perm.canManageLevels
      "THEMES" -> perm.canManageThemes
      "LANGUAGES" -> perm.canManageLanguages
      "AUTH" -> perm.canManageAuth
      else -> false
    }
  }

  suspend fun uploadAssetFromUri(
    uri: Uri,
    category: String,
    assetName: String,
    preferredTypeHint: String = "IMAGE"
  ): Result<Pair<String, String>> {
    val uploadId = "mgr_${UUID.randomUUID().toString().take(8)}"
    val res = mediaManager.uploadMedia(uploadId = uploadId, uri = uri, preferredTypeHint = preferredTypeHint)
    return res.map { uploaded ->
      val actor = getCurrentUser()
      dao.insertUploadLog(
        UploadLogEntity(
          actorId = actor?.id.orEmpty(),
          actorName = actor?.nickname ?: "Manager",
          assetCategory = category,
          assetId = uploaded.assetId,
          assetName = assetName.ifBlank { uploaded.assetId },
          mediaUrl = uploaded.mediaUrl,
          byteSize = uploaded.byteSize
        )
      )
      uploaded.mediaUrl to uploaded.thumbnailUrl
    }
  }

  suspend fun saveFrame(frame: CustomFrameEntity): Result<String> = withContext(Dispatchers.IO) {
    val clean = frame.copy(updatedAt = System.currentTimeMillis())
    dao.upsertFrame(clean)
    cloudWriters().syncCustomFrame(clean)
    Result.success("Frame '${clean.name}' saved")
  }

  suspend fun deleteFrame(frameId: String): Result<String> = withContext(Dispatchers.IO) {
    dao.deleteFrame(frameId)
    dao.deleteOwnershipForAsset("FRAME", frameId)
    dao.deleteOwnershipForAsset("AVATAR_DECORATION", frameId)
    cloudWriters().deleteAssetDoc("custom_frames", frameId)
    Result.success("Frame deleted")
  }

  suspend fun saveEntryEffect(effect: EntryEffectEntity): Result<String> = withContext(Dispatchers.IO) {
    val clean = effect.copy(updatedAt = System.currentTimeMillis())
    dao.upsertEntryEffect(clean)
    cloudWriters().syncEntryEffect(clean)
    Result.success("Entry effect '${clean.name}' saved")
  }

  suspend fun deleteEntryEffect(effectId: String): Result<String> = withContext(Dispatchers.IO) {
    dao.deleteEntryEffect(effectId)
    dao.deleteOwnershipForAsset("ENTRY_EFFECT", effectId)
    cloudWriters().deleteAssetDoc("entry_effects", effectId)
    Result.success("Entry effect deleted")
  }

  suspend fun saveBubble(bubble: ChatBubbleEntity): Result<String> = withContext(Dispatchers.IO) {
    val clean = bubble.copy(updatedAt = System.currentTimeMillis())
    dao.upsertBubble(clean)
    cloudWriters().syncChatBubble(clean)
    Result.success("Chat bubble '${clean.name}' saved")
  }

  suspend fun deleteBubble(bubbleId: String): Result<String> = withContext(Dispatchers.IO) {
    dao.deleteBubble(bubbleId)
    dao.deleteOwnershipForAsset("BUBBLE", bubbleId)
    cloudWriters().deleteAssetDoc("chat_bubbles", bubbleId)
    Result.success("Chat bubble deleted")
  }

  suspend fun saveSoundWave(wave: SoundWaveEntity): Result<String> = withContext(Dispatchers.IO) {
    val clean = wave.copy(updatedAt = System.currentTimeMillis())
    dao.upsertSoundWave(clean)
    cloudWriters().syncSoundWave(clean)
    Result.success("Sound wave '${clean.name}' saved")
  }

  suspend fun deleteSoundWave(waveId: String): Result<String> = withContext(Dispatchers.IO) {
    dao.deleteSoundWave(waveId)
    dao.deleteOwnershipForAsset("SOUND_WAVE", waveId)
    cloudWriters().deleteAssetDoc("sound_waves", waveId)
    Result.success("Sound wave deleted")
  }

  suspend fun saveBadge(badge: CustomBadgeEntity): Result<String> = withContext(Dispatchers.IO) {
    val clean = badge.copy(updatedAt = System.currentTimeMillis())
    dao.upsertBadge(clean)
    cloudWriters().syncCustomBadge(clean)
    Result.success("Badge '${clean.name}' saved")
  }

  suspend fun deleteBadge(badgeId: String): Result<String> = withContext(Dispatchers.IO) {
    dao.deleteBadge(badgeId)
    dao.deleteOwnershipForAsset("BADGE", badgeId)
    cloudWriters().deleteAssetDoc("custom_badges", badgeId)
    Result.success("Badge deleted")
  }

  suspend fun assignDecorationToUser(
    targetUserId: String,
    assetType: String, // FRAME, AVATAR_DECORATION, ENTRY_EFFECT, BUBBLE, SOUND_WAVE, BADGE, THEME
    assetId: String,
    assetName: String,
    durationDays: Int = -1
  ): Result<String> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser()?.nickname ?: "OFFICIAL"
    val now = System.currentTimeMillis()
    val exp = if (durationDays > 0) now + durationDays.toLong() * 86_400_000L else -1L
    val ownership = UserDecorationOwnershipEntity(
      userId = targetUserId,
      assetType = assetType,
      assetId = assetId,
      assetName = assetName,
      isEquipped = true,
      assignedBy = actor,
      acquiredAt = now,
      expiresAt = exp
    )
    val existingTypeItems = dao.observeUserDecorations(targetUserId).firstOrNull().orEmpty()
      .filter { it.assetType == assetType && it.isEquipped && it.assetId != assetId }
    dao.unequipDecorationType(targetUserId, assetType)
    existingTypeItems.forEach { prev ->
      cloudWriters().syncUserDecorationOwnership(prev.copy(isEquipped = false))
    }
    dao.upsertUserDecoration(ownership)
    if (assetType == "BADGE") {
      val badgeAssign = UserBadgeAssignmentEntity(
        userId = targetUserId,
        badgeId = assetId,
        isEquipped = true,
        assignedBy = actor,
        assignedAt = now,
        expiresAt = exp
      )
      dao.upsertUserBadgeAssignment(badgeAssign)
      cloudWriters().syncUserBadgeAssignment(badgeAssign)
    } else if (assetType == "FRAME" || assetType == "AVATAR_DECORATION") {
      database.userDao().getUserById(targetUserId)?.let { u ->
        val updated = u.copy(equippedFrameId = assetId)
        database.userDao().updateUser(updated)
        database.roomDao().updateSeatProfileForUser(u.id, u.nickname, u.avatarUrl, assetId)
        onUserMutated(targetUserId)
        cloudWriters().updateUserProfiles(updated)
      }
    } else if (assetType == "ENTRY_EFFECT") {
      database.userDao().getUserById(targetUserId)?.let { u ->
        val updated = u.copy(equippedEntryEffectId = assetId)
        database.userDao().updateUser(updated)
        onUserMutated(targetUserId)
        cloudWriters().updateUserProfiles(updated)
      }
    }
    cloudWriters().syncUserDecorationOwnership(ownership)
    Result.success("Equipped $assetName")
  }

  suspend fun removeUserBadge(targetUserId: String, badgeId: String): Result<String> = withContext(Dispatchers.IO) {
    dao.removeUserBadgeAssignment(targetUserId, badgeId)
    cloudWriters().deleteUserBadgeAssignment(targetUserId, badgeId)
    Result.success("Badge removed from user")
  }

  suspend fun purchaseStoreItemAtomic(item: LivoStoreCatalogItem): Result<String> = withContext(Dispatchers.IO) {
    val user = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val now = System.currentTimeMillis()
    val existing = dao.getUserDecoration(user.id, item.category.assetType, item.id)
    val validExisting = existing != null && (existing.expiresAt <= 0L || existing.expiresAt > now)
    if (validExisting) {
      return@withContext Result.failure(IllegalStateException("You already own ${item.name}. Open Backpack to equip it."))
    }
    if (item.isVipOnly && item.minVipLevel > 0) {
      val vip = database.growthAndBannerDao().getUserVip(user.id)
      val vipActive = vip != null && vip.vipLevel >= item.minVipLevel && (vip.expiresAt <= 0L || vip.expiresAt > now)
      if (!vipActive) {
        return@withContext Result.failure(IllegalStateException("Requires VIP ${item.minVipLevel} to unlock ${item.name}."))
      }
    }
    if (!item.isFree && item.coinPrice > 0L) {
      val wallet = database.walletDao().getWallet(user.id)
        ?: return@withContext Result.failure(IllegalStateException("Wallet not initialized"))
      if (wallet.balance < item.coinPrice) {
        return@withContext Result.failure(IllegalStateException("Insufficient coins (${item.coinPrice} Coins required)."))
      }
      val updatedWallet = wallet.copy(
        balance = wallet.balance - item.coinPrice,
        totalSpent = wallet.totalSpent + item.coinPrice,
        updatedAt = now
      )
      database.walletDao().insertOrUpdateWallet(updatedWallet)
      val tx = CoinTransactionEntity(
        transactionId = "tx_store_${UUID.randomUUID().toString().take(12)}",
        userId = user.id,
        amount = -item.coinPrice,
        balanceBefore = wallet.balance,
        balanceAfter = updatedWallet.balance,
        type = "STORE_PURCHASE",
        referenceId = item.id,
        description = "Store purchase (${item.category.label}): ${item.name}",
        timestamp = now
      )
      database.walletDao().insertTransaction(tx)
      cloudWriters().syncWallet(updatedWallet)
      cloudWriters().syncCoinTransaction(tx)
    }
    assignDecorationToUser(
      targetUserId = user.id,
      assetType = item.category.assetType,
      assetId = item.id,
      assetName = item.name,
      durationDays = item.durationDays
    ).map {
      "Purchased and equipped ${item.name}"
    }
  }

  suspend fun toggleEquipBackpackItem(
    assetType: String,
    assetId: String,
    assetName: String,
    equip: Boolean
  ): Result<String> = withContext(Dispatchers.IO) {
    val user = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val now = System.currentTimeMillis()
    val owned = dao.getUserDecoration(user.id, assetType, assetId)
      ?: return@withContext Result.failure(IllegalStateException("Item is not owned in your Backpack."))
    if (owned.expiresAt in 1..now) {
      return@withContext Result.failure(IllegalStateException("This item has expired."))
    }

    if (equip) {
      assignDecorationToUser(
        targetUserId = user.id,
        assetType = assetType,
        assetId = assetId,
        assetName = assetName.ifBlank { owned.assetName },
        durationDays = if (owned.expiresAt > 0L) ((owned.expiresAt - now) / 86_400_000L).toInt().coerceAtLeast(1) else -1
      ).map { "Equipped ${owned.assetName}" }
    } else {
      val updatedOwned = owned.copy(isEquipped = false)
      dao.upsertUserDecoration(updatedOwned)
      cloudWriters().syncUserDecorationOwnership(updatedOwned)
      if (assetType == "BADGE") {
        dao.removeUserBadgeAssignment(user.id, assetId)
        cloudWriters().deleteUserBadgeAssignment(user.id, assetId)
      } else if ((assetType == "FRAME" || assetType == "AVATAR_DECORATION") && user.equippedFrameId == assetId) {
        val updatedUser = user.copy(equippedFrameId = null)
        database.userDao().updateUser(updatedUser)
        database.roomDao().updateSeatProfileForUser(user.id, user.nickname, user.avatarUrl, null)
        onUserMutated(user.id)
        cloudWriters().updateUserProfiles(updatedUser)
      } else if (assetType == "ENTRY_EFFECT" && user.equippedEntryEffectId == assetId) {
        val updatedUser = user.copy(equippedEntryEffectId = null)
        database.userDao().updateUser(updatedUser)
        onUserMutated(user.id)
        cloudWriters().updateUserProfiles(updatedUser)
      }
      Result.success("Unequipped ${owned.assetName}")
    }
  }

  suspend fun acquireAndEquipDecoration(
    assetType: String,
    assetId: String,
    assetName: String,
    coinPrice: Long,
    isFree: Boolean,
    durationDays: Int
  ): Result<String> = withContext(Dispatchers.IO) {
    val user = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val existing = dao.getUserDecoration(user.id, assetType, assetId)
    val now = System.currentTimeMillis()
    val validExisting = existing != null && (existing.expiresAt <= 0L || existing.expiresAt > now)
    if (!validExisting && !isFree && coinPrice > 0L) {
      val wallet = database.walletDao().getWallet(user.id)
        ?: return@withContext Result.failure(IllegalStateException("Wallet not found"))
      if (wallet.balance < coinPrice) {
        return@withContext Result.failure(IllegalStateException("Insufficient coins ($coinPrice required)"))
      }
      val updatedWallet = wallet.copy(
        balance = wallet.balance - coinPrice,
        totalSpent = wallet.totalSpent + coinPrice,
        updatedAt = now
      )
      database.walletDao().insertOrUpdateWallet(updatedWallet)
      val tx = CoinTransactionEntity(
        transactionId = "tx_dec_${UUID.randomUUID().toString().take(12)}",
        userId = user.id,
        amount = -coinPrice,
        balanceBefore = wallet.balance,
        balanceAfter = updatedWallet.balance,
        type = "DECORATION_PURCHASE",
        referenceId = assetId,
        description = "Purchased $assetType: $assetName",
        timestamp = now
      )
      database.walletDao().insertTransaction(tx)
      cloudWriters().syncWallet(updatedWallet)
      cloudWriters().syncCoinTransaction(tx)
    }
    assignDecorationToUser(user.id, assetType, assetId, assetName, durationDays)
  }

  suspend fun saveManagedMedia(media: ManagedMediaEntity): Result<String> = withContext(Dispatchers.IO) {
    val clean = media.copy(updatedAt = System.currentTimeMillis())
    dao.upsertManagedMedia(clean)
    cloudWriters().syncManagedMedia(clean)
    Result.success("Media '${clean.title}' published")
  }

  suspend fun deleteManagedMedia(mediaId: String): Result<String> = withContext(Dispatchers.IO) {
    dao.deleteManagedMedia(mediaId)
    cloudWriters().deleteAssetDoc("managed_media", mediaId)
    Result.success("Media deleted")
  }

  suspend fun saveGameModule(game: GameModuleEntity): Result<String> = withContext(Dispatchers.IO) {
    val url = game.html5PackageUrl.trim()
    if (url.isNotBlank() && !url.startsWith("https://")) {
      return@withContext Result.failure(IllegalArgumentException("HTML5 game URL must start with https://"))
    }
    val clean = game.copy(html5PackageUrl = url, updatedAt = System.currentTimeMillis())
    dao.upsertGameModule(clean)
    cloudWriters().syncGameModule(clean)
    Result.success("Game '${clean.name}' saved")
  }

  suspend fun deleteGameModule(gameId: String): Result<String> = withContext(Dispatchers.IO) {
    dao.deleteGameModule(gameId)
    cloudWriters().deleteAssetDoc("game_modules", gameId)
    Result.success("Game removed")
  }

  suspend fun incrementGamePlays(gameId: String) = withContext(Dispatchers.IO) {
    val existing = dao.getGameModuleById(gameId) ?: return@withContext
    val updated = existing.copy(totalPlays = existing.totalPlays + 1L, updatedAt = System.currentTimeMillis())
    dao.upsertGameModule(updated)
    cloudWriters().syncGameModule(updated)
  }

  suspend fun saveCustomEmoji(emoji: CustomEmojiEntity): Result<String> = withContext(Dispatchers.IO) {
    val clean = emoji.copy(updatedAt = System.currentTimeMillis())
    dao.upsertCustomEmoji(clean)
    cloudWriters().syncCustomEmoji(clean)
    Result.success("Emoji '${clean.name}' saved")
  }

  suspend fun bulkImportEmojis(uris: List<Uri>, category: String, accessType: String, coinPrice: Long): Result<Int> =
    withContext(Dispatchers.IO) {
      val actor = getCurrentUser()
      var count = 0
      uris.forEachIndexed { idx, uri ->
        val uploaded = uploadAssetFromUri(uri, "EMOJI", "emoji_${idx + 1}", "IMAGE").getOrNull()
        if (uploaded != null) {
          val emo = CustomEmojiEntity(
            name = "Sticker ${idx + 1}",
            category = category,
            mediaUrl = uploaded.first,
            fallbackUnicode = "✨",
            mimeType = "image/png",
            isAnimated = false,
            accessType = accessType,
            coinPrice = coinPrice,
            isEnabled = true,
            sortOrder = idx + 1,
            createdBy = actor?.nickname ?: "OFFICIAL"
          )
          dao.upsertCustomEmoji(emo)
          cloudWriters().syncCustomEmoji(emo)
          count++
        }
      }
      Result.success(count)
    }

  suspend fun deleteCustomEmoji(emojiId: String): Result<String> = withContext(Dispatchers.IO) {
    dao.deleteCustomEmoji(emojiId)
    cloudWriters().deleteAssetDoc("custom_emojis", emojiId)
    Result.success("Emoji removed")
  }

  suspend fun saveManagerPermission(perm: ManagerRolePermissionEntity): Result<String> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (actor.role != UserRole.OFFICIAL && actor.role != UserRole.SUPER_ADMIN) {
      return@withContext Result.failure(IllegalStateException("Only Main Owner or Super Admin can assign manager roles."))
    }
    val clean = perm.copy(grantedBy = actor.nickname, updatedAt = System.currentTimeMillis())
    dao.upsertManagerPermission(clean)
    cloudWriters().syncManagerPermission(clean)
    Result.success("Manager permissions saved for ${clean.userName}")
  }

  suspend fun deleteManagerPermission(userId: String): Result<String> = withContext(Dispatchers.IO) {
    dao.deleteManagerPermission(userId)
    cloudWriters().deleteAssetDoc("manager_role_permissions", userId)
    Result.success("Manager role revoked")
  }

  // ==========================================================================
  // On-Device AI Media Assistant (Dimensions, Category Suggestion & SHA-256 Duplicate Check)
  // ==========================================================================
  data class AssetAiSuggestion(
    val suggestedTitle: String,
    val suggestedCategory: String,
    val suggestedDescription: String,
    val widthPx: Int,
    val heightPx: Int,
    val base64Kb: Int,
    val sha256Hash: String,
    val isDuplicate: Boolean,
    val duplicateAssetName: String?
  )

  suspend fun analyzeDecorationAsset(
    context: Context,
    uri: Uri,
    titleHint: String = ""
  ): Result<AssetAiSuggestion> = withContext(Dispatchers.IO) {
    val encoded = LivoImageProcessor.processUriToBase64(context, uri, LivoImagePreset.CHAT_IMAGE)
      .getOrElse { return@withContext Result.failure(it) }

    val w = encoded.width.coerceAtLeast(1)
    val h = encoded.height.coerceAtLeast(1)
    val aspect = w.toFloat() / h.toFloat()
    val sizeKb = (encoded.base64ByteSize / 1024).coerceAtLeast(1)

    val rawFileName = uri.lastPathSegment
      ?.substringAfterLast('/')
      ?.substringBeforeLast('.')
      ?.replace(Regex("[_-]+"), " ")
      ?.trim()
      .orEmpty()
    val cleanTitle = titleHint.trim().ifBlank { rawFileName }.ifBlank { "Custom Livo Asset" }
      .split(" ")
      .filter { it.isNotBlank() }
      .joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }
      .take(48)

    val suggestedCategory = when {
      aspect >= 1.45f -> "BUBBLE"
      aspect <= 0.72f -> "THEME_WALLPAPER"
      w <= 256 && h <= 256 -> "BADGE"
      else -> "FRAME"
    }

    val suggestedDescription = when (suggestedCategory) {
      "BUBBLE" -> "Wide $w×$h banner/chat-bubble layout ($sizeKb KB compressed). Recommended for Chat Bubbles or Home Promos."
      "THEME_WALLPAPER" -> "Vertical $w×$h background asset ($sizeKb KB). Optimized for Voice Room Wallpapers & App Themes."
      "BADGE" -> "Compact $w×$h crest icon ($sizeKb KB). Ideal for Honor Badges & Custom Reactions."
      else -> "Balanced ${w}×${h} square asset ($sizeKb KB). Ideal for Avatar Frames, Entry Effects & Medals."
    }

    // Compare SHA-256 of raw decoded image payload against existing catalog media URLs
    val existingPairs = buildList {
      dao.observeAllFrames().firstOrNull().orEmpty().forEach { add(it.name to it.mediaUrl) }
      dao.observeAllBubbles().firstOrNull().orEmpty().forEach { add(it.name to it.mediaUrl) }
      dao.observeAllEntryEffects().firstOrNull().orEmpty().forEach { add(it.name to it.mediaUrl) }
      dao.observeAllBadges().firstOrNull().orEmpty().forEach { add(it.name to it.imageUrl) }
      dao.observeAllSoundWaves().firstOrNull().orEmpty().forEach { add(it.name to it.mediaUrl) }
      dao.observeAllManagedMedia().firstOrNull().orEmpty().forEach { add(it.title to it.mediaUrl) }
      dao.observeAllCustomEmojis().firstOrNull().orEmpty().forEach { add(it.name to it.mediaUrl) }
    }
    val matchingDuplicate = existingPairs.firstOrNull { (_, url) ->
      if (url.isBlank()) false
      else {
        val existingBytes = runCatching {
          val rawB64 = LivoImageProcessor.extractRawBase64(url)
          android.util.Base64.decode(rawB64, android.util.Base64.DEFAULT)
        }.getOrNull()
        if (existingBytes != null && existingBytes.isNotEmpty()) {
          LivoImageProcessor.sha256Hex(existingBytes) == encoded.hash
        } else {
          LivoImageProcessor.sha256Hex(url) == encoded.hash
        }
      }
    }

    Result.success(
      AssetAiSuggestion(
        suggestedTitle = cleanTitle,
        suggestedCategory = suggestedCategory,
        suggestedDescription = suggestedDescription,
        widthPx = w,
        heightPx = h,
        base64Kb = sizeKb,
        sha256Hash = encoded.hash,
        isDuplicate = matchingDuplicate != null,
        duplicateAssetName = matchingDuplicate?.first
      )
    )
  }
}
