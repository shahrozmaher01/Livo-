package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

// ============================================================================
// Advanced Manager Panel Models:
// Frames, Chat Bubbles, Sound Waves, Badges, Media Center, Games, Emojis, RBAC
// ============================================================================

@Entity(tableName = "custom_frames")
data class CustomFrameEntity(
  @PrimaryKey val frameId: String = "frm_${UUID.randomUUID().toString().take(10)}",
  val name: String,
  val description: String = "",
  val category: String = "GENERAL", // GENERAL, VIP, ROYAL, EVENT, SPECIAL
  val mediaUrl: String, // livo-media:// or https://
  val thumbnailUrl: String = "",
  val mimeType: String = "image/png",
  val isAnimated: Boolean = false,
  val coinPrice: Long = 0L,
  val isFree: Boolean = true,
  val isVipOnly: Boolean = false,
  val minVipLevel: Int = 0,
  val durationDays: Int = -1, // -1 permanent
  val isEnabled: Boolean = true,
  val sortOrder: Int = 1,
  val availableFromMillis: Long = 0L,
  val availableUntilMillis: Long = 0L,
  val createdBy: String = "OFFICIAL",
  val updatedAt: Long = System.currentTimeMillis(),
  val status: String = "PUBLISHED",
  val parentAssetId: String = "",
  val aiPrompt: String = ""
)

@Entity(tableName = "chat_bubbles")
data class ChatBubbleEntity(
  @PrimaryKey val bubbleId: String = "bbl_${UUID.randomUUID().toString().take(10)}",
  val name: String,
  val description: String = "",
  val mediaUrl: String,
  val thumbnailUrl: String = "",
  val mimeType: String = "image/png",
  val isAnimated: Boolean = false,
  val bgColorHex: Long = 0xFF1F2347,
  val borderColorHex: Long = 0xFF8B5CF6,
  val textColorHex: Long = 0xFFFFFFFF,
  val coinPrice: Long = 0L,
  val isFree: Boolean = true,
  val isVipOnly: Boolean = false,
  val durationDays: Int = -1,
  val isEnabled: Boolean = true,
  val sortOrder: Int = 1,
  val createdBy: String = "OFFICIAL",
  val updatedAt: Long = System.currentTimeMillis(),
  val status: String = "PUBLISHED",
  val parentAssetId: String = "",
  val aiPrompt: String = ""
)

@Entity(tableName = "sound_waves")
data class SoundWaveEntity(
  @PrimaryKey val waveId: String = "wave_${UUID.randomUUID().toString().take(10)}",
  val name: String,
  val description: String = "",
  val mediaUrl: String = "",
  val animationPattern: String = "NEON_PULSE", // NEON_PULSE, RIPPLE_GOLD, AURORA_RING, HEARTBEAT, CYBER_EQ
  val primaryColorHex: Long = 0xFF22D3EE,
  val secondaryColorHex: Long = 0xFF8B5CF6,
  val coinPrice: Long = 0L,
  val isFree: Boolean = true,
  val durationDays: Int = -1,
  val isEnabled: Boolean = true,
  val sortOrder: Int = 1,
  val createdBy: String = "OFFICIAL",
  val updatedAt: Long = System.currentTimeMillis(),
  val status: String = "PUBLISHED",
  val parentAssetId: String = "",
  val aiPrompt: String = ""
)

@Entity(tableName = "custom_badges")
data class CustomBadgeEntity(
  @PrimaryKey val badgeId: String = "bdg_${UUID.randomUUID().toString().take(10)}",
  val name: String,
  val description: String = "",
  val imageUrl: String = "",
  val iconEmoji: String = "🏅",
  val badgeLevel: Int = 1,
  val rarity: String = "COMMON", // COMMON, RARE, EPIC, ROYAL, LEGENDARY
  val badgeTierType: String = "SPECIAL", // VIP, ROYAL, PREMIUM, SPECIAL
  val coinPrice: Long = 0L,
  val isFree: Boolean = false,
  val durationDays: Int = -1,
  val isEnabled: Boolean = true,
  val sortOrder: Int = 1,
  val createdBy: String = "OFFICIAL",
  val updatedAt: Long = System.currentTimeMillis(),
  val status: String = "PUBLISHED",
  val parentAssetId: String = "",
  val aiPrompt: String = ""
)

@Entity(tableName = "user_badge_assignments", primaryKeys = ["userId", "badgeId"])
data class UserBadgeAssignmentEntity(
  val userId: String,
  val badgeId: String,
  val isEquipped: Boolean = true,
  val assignedBy: String = "OFFICIAL",
  val assignedAt: Long = System.currentTimeMillis(),
  val expiresAt: Long = -1L
)

@Entity(tableName = "user_decoration_ownership", primaryKeys = ["userId", "assetType", "assetId"])
data class UserDecorationOwnershipEntity(
  val userId: String,
  val assetType: String, // FRAME, BUBBLE, SOUND_WAVE, BADGE
  val assetId: String,
  val assetName: String,
  val isEquipped: Boolean = false,
  val assignedBy: String = "SYSTEM",
  val acquiredAt: Long = System.currentTimeMillis(),
  val expiresAt: Long = -1L
)

@Entity(tableName = "managed_media")
data class ManagedMediaEntity(
  @PrimaryKey val mediaId: String = "med_${UUID.randomUUID().toString().take(10)}",
  val title: String,
  val description: String = "",
  val category: String, // IMAGE, PROFILE_FRAME, ANIMATED_GIF, VIDEO, GAME_BANNER, ROOM_BACKGROUND, EVENT_POSTER, GIFT_IMAGE, DECORATION, PROMOTIONAL
  val mediaUrl: String,
  val thumbnailUrl: String = "",
  val mimeType: String = "image/jpeg",
  val byteSize: Long = 0L,
  val isEnabled: Boolean = true,
  val displayOrder: Int = 1,
  val uploadedBy: String,
  val uploadedByName: String = "",
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
  val status: String = "PUBLISHED",
  val parentAssetId: String = "",
  val aiPrompt: String = ""
)

@Entity(tableName = "game_modules")
data class GameModuleEntity(
  @PrimaryKey val gameId: String = "gm_${UUID.randomUUID().toString().take(10)}",
  val name: String,
  val description: String = "",
  val category: String = "CASUAL", // CASUAL, PUZZLE, MULTIPLAYER, BOARD, ARCADE, ROOM
  val iconUrl: String = "",
  val bannerUrl: String = "",
  val iconEmoji: String = "🎮",
  val gameTypeKey: String = "LUDO_ARENA", // Built-in interactive or HTML5_WEB
  val html5PackageUrl: String = "", // Validated https:// HTML5 game URL if external
  val entryFeeCoins: Long = 0L,
  val rewardCoins: Long = 200L,
  val minPlayers: Int = 1,
  val maxPlayers: Int = 8,
  val isFeatured: Boolean = false,
  val isEnabled: Boolean = true,
  val displayOrder: Int = 1,
  val totalPlays: Long = 0L,
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "custom_emojis")
data class CustomEmojiEntity(
  @PrimaryKey val emojiId: String = "emo_${UUID.randomUUID().toString().take(10)}",
  val name: String,
  val category: String = "LOVE", // LOVE, FUNNY, HAPPY, SAD, ANGRY, ANIMALS, SPECIAL, VIP, ANIMATED
  val mediaUrl: String = "",
  val fallbackUnicode: String = "✨",
  val mimeType: String = "image/png",
  val isAnimated: Boolean = false,
  val accessType: String = "FREE", // FREE, VIP, PAID
  val coinPrice: Long = 0L,
  val minVipLevel: Int = 0,
  val isEnabled: Boolean = true,
  val sortOrder: Int = 1,
  val createdBy: String = "OFFICIAL",
  val updatedAt: Long = System.currentTimeMillis(),
  val status: String = "PUBLISHED",
  val parentAssetId: String = "",
  val aiPrompt: String = ""
)

@Entity(tableName = "manager_role_permissions")
data class ManagerRolePermissionEntity(
  @PrimaryKey val userId: String,
  val userLivoId: Long,
  val userName: String,
  val managerRole: String, // MAIN_OWNER, SUPER_ADMIN, MANAGER, DECORATION_MANAGER, GAME_MANAGER, MEDIA_MANAGER, EMOJI_MANAGER
  val canManageFrames: Boolean = false,
  val canManageBubbles: Boolean = false,
  val canManageSoundWaves: Boolean = false,
  val canManageBadges: Boolean = false,
  val canManageMedia: Boolean = false,
  val canManageGames: Boolean = false,
  val canManageEmojis: Boolean = false,
  val canManageLevels: Boolean = false,
  val canManageThemes: Boolean = false,
  val canManageLanguages: Boolean = false,
  val canManageAuth: Boolean = false,
  val isEnabled: Boolean = true,
  val grantedBy: String = "OFFICIAL",
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "upload_logs")
data class UploadLogEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val actorId: String,
  val actorName: String,
  val assetCategory: String,
  val assetId: String,
  val assetName: String,
  val mediaUrl: String,
  val byteSize: Long,
  val status: String = "COMPLETED",
  val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "entry_effects")
data class EntryEffectEntity(
  @PrimaryKey val effectId: String = "eff_${UUID.randomUUID().toString().take(10)}",
  val name: String,
  val description: String = "",
  val mediaUrl: String = "",
  val animationStyle: String = "ROYAL_ARRIVAL", // ROYAL_ARRIVAL, NEON_STREAK, PHOENIX_FLAME, STAR_PORTAL
  val primaryColorHex: Long = 0xFF8B5CF6,
  val secondaryColorHex: Long = 0xFF22D3EE,
  val durationSec: Int = 4,
  val coinPrice: Long = 0L,
  val isFree: Boolean = false,
  val isEnabled: Boolean = true,
  val sortOrder: Int = 1,
  val createdBy: String = "OFFICIAL",
  val updatedAt: Long = System.currentTimeMillis(),
  val category: String = "GENERAL",
  val videoUrl: String = "",
  val soundUrl: String = "",
  val backgroundUrl: String = "",
  val speedMultiplier: Float = 1.0f,
  val displayPosition: String = "BELOW_SEATS",
  val isVipOnly: Boolean = false,
  val minVipLevel: Int = 0,
  val durationDays: Int = -1,
  val availableFromMillis: Long = 0L,
  val availableUntilMillis: Long = 0L,
  val status: String = "PUBLISHED",
  val parentAssetId: String = "",
  val aiPrompt: String = "",
  val aiAnalysis: String = ""
)
