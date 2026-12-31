package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

// ============================================================================
// Advanced Voice Room Models, Themes, Permissions, Events, Safety & Audio
// ============================================================================

enum class RoomAccessType(val displayName: String, val badge: String) {
  PUBLIC("Public Room", "Open"),
  PASSWORD("Password Protected", "Locked"),
  PRIVATE("Private Room", "Private"),
  INVITE_ONLY("Invite Only", "Invite"),
  APPROVED_ONLY("Approved Members Only", "Approval")
}

enum class RoomRoleType(val displayName: String, val priority: Int) {
  ROOM_OWNER("Room Owner", 100),
  SUPER_ADMIN("Super Admin", 80),
  ADMIN("Admin", 60),
  MODERATOR("Moderator", 40),
  USER("User", 0)
}

enum class RoomPermission(val displayName: String) {
  MUTE_USERS("Mute Users"),
  REMOVE_FROM_SEAT("Remove from Seat"),
  LOCK_SEATS("Lock Seats"),
  UNLOCK_SEATS("Unlock Seats"),
  DELETE_MESSAGES("Delete Messages"),
  RESTRICT_CHAT("Restrict Chat"),
  KICK_USER("Kick User"),
  MANAGE_ANNOUNCEMENTS("Manage Announcements"),
  INVITE_USERS("Invite Users"),
  MANAGE_AUDIENCE("Manage Audience"),
  VIEW_MODERATION_HISTORY("View Moderation History");

  companion object {
    val allCsv: String = entries.joinToString(",") { it.name }
    val moderatorDefaultsCsv: String = listOf(
      MUTE_USERS,
      REMOVE_FROM_SEAT,
      DELETE_MESSAGES,
      RESTRICT_CHAT,
      INVITE_USERS,
      VIEW_MODERATION_HISTORY
    ).joinToString(",") { it.name }

    val adminDefaultsCsv: String = entries.joinToString(",") { it.name }
  }
}

enum class RoomBackgroundEffect(val displayName: String) {
  NONE("Clean"),
  STARFIELD("Starfield"),
  NEBULA("Nebula Glow"),
  AURORA("Aurora Pulse")
}

enum class RoomSeatStyle(val displayName: String) {
  CIRCLE_NEON("Neon Ring"),
  ROYAL_GOLD("Royal Gold"),
  HEX_CYBER("Cyber Accent"),
  MINIMAL_GLASS("Minimal Glass")
}

enum class RoomThemePreset(
  val id: String,
  val displayName: String,
  val bgStartArgb: Long,
  val bgMidArgb: Long,
  val bgEndArgb: Long,
  val accentArgb: Long
) {
  SPACE("SPACE", "Space", 0xFF060714, 0xFF0E1230, 0xFF05060F, 0xFF7C3AED),
  GALAXY("GALAXY", "Galaxy", 0xFF0B0724, 0xFF1E1348, 0xFF08091A, 0xFFA855F7),
  LUXURY_BLACK("LUXURY_BLACK", "Luxury Black", 0xFF070709, 0xFF141418, 0xFF030305, 0xFFF5BA42),
  ROYAL_BLUE("ROYAL_BLUE", "Royal Blue", 0xFF050E26, 0xFF0D2152, 0xFF040917, 0xFF38BDF8),
  PURPLE_NEON("PURPLE_NEON", "Purple Neon", 0xFF130624, 0xFF2B0B4E, 0xFF0B0418, 0xFFEC4899),
  GOLDEN("GOLDEN", "Golden", 0xFF181104, 0xFF2B1F0A, 0xFF0E0A03, 0xFFF59E0B),
  OCEAN("OCEAN", "Ocean", 0xFF031521, 0xFF072B3F, 0xFF020C14, 0xFF22D3EE),
  CUSTOM("CUSTOM", "Custom Wallpaper", 0xFF080914, 0xFF111428, 0xFF060710, 0xFF818CF8);

  companion object {
    fun fromId(id: String?): RoomThemePreset =
      entries.find { it.id.equals(id, ignoreCase = true) } ?: SPACE
  }
}

enum class RoomRankingFilter(val displayName: String) {
  POPULAR_ROOMS("Popular Rooms"),
  MOST_ACTIVE("Most Active Rooms"),
  MOST_GIFTED("Most Gifted Rooms"),
  MOST_ACTIVE_HOSTS("Most Active Hosts")
}

@Entity(tableName = "room_role_permissions", primaryKeys = ["roomId", "userId"])
data class RoomMemberPermissionEntity(
  val roomId: String,
  val userId: String,
  val userLivoId: Long,
  val userName: String,
  val userAvatar: String = "",
  val roomRole: String = RoomRoleType.MODERATOR.name, // SUPER_ADMIN, ADMIN, MODERATOR
  val permissionsCsv: String = RoomPermission.moderatorDefaultsCsv,
  val assignedById: String,
  val assignedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "room_seat_invitations")
data class RoomSeatInvitationEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val roomId: String,
  val seatIndex: Int,
  val inviterId: String,
  val inviterName: String,
  val inviteeId: String,
  val inviteeName: String,
  val status: String = "PENDING", // PENDING, ACCEPTED, REJECTED, CANCELLED
  val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "room_seat_requests")
data class RoomSeatRequestEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val roomId: String,
  val seatIndex: Int,
  val requesterId: String,
  val requesterLivoId: Long,
  val requesterName: String,
  val requesterAvatar: String = "",
  val status: String = "PENDING", // PENDING, APPROVED, REJECTED
  val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "room_announcements")
data class RoomAnnouncementEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val roomId: String,
  val title: String,
  val content: String,
  val authorId: String,
  val authorName: String,
  val isPinned: Boolean = false,
  val isVisibleToAll: Boolean = true,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "room_events")
data class RoomEventEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val roomId: String,
  val roomTitle: String,
  val title: String,
  val description: String,
  val scheduledAt: Long,
  val creatorId: String,
  val creatorName: String,
  val status: String = "SCHEDULED", // SCHEDULED, LIVE, CANCELLED, ENDED
  val rsvpCount: Int = 0,
  val createdAt: Long = System.currentTimeMillis(),
  val regionCode: String = "",
  val countryCode: String = "",
  val countryFlag: String = ""
)

@Entity(tableName = "room_event_participants", primaryKeys = ["eventId", "userId"])
data class RoomEventParticipantEntity(
  val eventId: String,
  val roomId: String,
  val userId: String,
  val userName: String,
  val joinedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "room_bans", primaryKeys = ["roomId", "userId"])
data class RoomBanRestrictionEntity(
  val roomId: String,
  val userId: String,
  val userLivoId: Long,
  val userName: String,
  val restrictionType: String, // KICKED, BANNED, CHAT_MUTED
  val reason: String,
  val restrictedById: String,
  val restrictedByName: String,
  val expiresAt: Long = -1L, // -1 permanent or epoch millis
  val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "room_join_requests", primaryKeys = ["roomId", "userId"])
data class RoomJoinRequestEntity(
  val roomId: String,
  val userId: String,
  val userLivoId: Long,
  val userName: String,
  val userAvatar: String = "",
  val message: String = "",
  val status: String = "PENDING", // PENDING, APPROVED, REJECTED
  val createdAt: Long = System.currentTimeMillis(),
  val reviewedById: String? = null
)

@Entity(tableName = "room_audio_settings")
data class RoomAudioSettingsEntity(
  @PrimaryKey val userId: String,
  val isSpeakerOn: Boolean = true,
  val masterVolume: Int = 85,
  val voiceVolume: Int = 90,
  val bgmVolume: Int = 50,
  val soundEffectsEnabled: Boolean = true,
  val giftSoundEnabled: Boolean = true,
  val joinSoundEnabled: Boolean = true,
  val noiseSuppressionEnabled: Boolean = true,
  val echoCancellationEnabled: Boolean = true,
  val micInputDeviceId: Int = -1,
  val audioOutputDeviceId: Int = -1,
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "room_appeals")
data class RoomAppealEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val roomId: String,
  val userId: String,
  val userName: String,
  val restrictionType: String,
  val appealReason: String,
  val status: String = "PENDING", // PENDING, APPROVED, REJECTED
  val reviewedById: String? = null,
  val resolutionNote: String? = null,
  val createdAt: Long = System.currentTimeMillis(),
  val resolvedAt: Long? = null
)

data class RoomStatisticsSnapshot(
  val totalVisitors: Int = 0,
  val currentOnlineUsers: Int = 0,
  val dailyVisitors: Int = 0,
  val weeklyVisitors: Int = 0,
  val monthlyVisitors: Int = 0,
  val totalGiftsReceivedCoins: Long = 0L,
  val totalGiftCount: Int = 0,
  val totalActivityMinutes: Long = 0L,
  val averageActivityMinutes: Long = 0L,
  val activeSpeakersCount: Int = 0,
  val totalMessagesCount: Int = 0
)

data class RoomEntryCheckResult(
  val allowed: Boolean,
  val reason: String,
  val accessType: RoomAccessType = RoomAccessType.PUBLIC,
  val requiresPassword: Boolean = false,
  val requiresApproval: Boolean = false,
  val hasPendingApproval: Boolean = false,
  val isRestricted: Boolean = false
)

data class RoomSticker(
  val code: String,
  val label: String,
  val emoji: String
)

object RoomStickersCatalog {
  val stickers = listOf(
    RoomSticker("stk_fire", "On Fire", "🔥"),
    RoomSticker("stk_clap", "Applause", "👏"),
    RoomSticker("stk_love", "Heart", "💖"),
    RoomSticker("stk_crown", "King/Queen", "👑"),
    RoomSticker("stk_mic", "Great Voice", "🎤"),
    RoomSticker("stk_lol", "Laugh", "😂"),
    RoomSticker("stk_rocket", "To the Moon", "🚀"),
    RoomSticker("stk_party", "Party Time", "🥳")
  )
}

@Entity(tableName = "followed_rooms", primaryKeys = ["userId", "roomId"])
data class FollowedRoomEntity(
  val userId: String,
  val roomId: String,
  val roomName: String,
  val roomImage: String = "",
  val ownerUid: String = "",
  val followedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "recent_rooms", primaryKeys = ["userId", "roomId"])
data class RecentRoomEntity(
  val userId: String,
  val roomId: String,
  val roomName: String,
  val roomImage: String = "",
  val ownerUid: String = "",
  val lastVisitedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "room_music_states")
data class RoomMusicStateEntity(
  @PrimaryKey val roomId: String,
  val songId: String = "",
  val songTitle: String = "",
  val artistName: String = "",
  val audioUrl: String = "",
  val coverImage: String = "",
  val durationMs: Long = 0L,
  val playbackStatus: String = "STOPPED", // PLAYING, PAUSED, STOPPED
  val playbackPositionMs: Long = 0L,
  val startedAtMs: Long = 0L,
  val updatedAtMs: Long = System.currentTimeMillis(),
  val currentControllerUid: String = "",
  val queueJson: String = "[]",
  val authorizedControllerUidsCsv: String = "",
  val isRepeat: Boolean = false,
  val isShuffle: Boolean = false
)

@Entity(tableName = "room_music_catalog")
data class RoomMusicTrackEntity(
  @PrimaryKey val songId: String,
  val title: String,
  val artistName: String,
  val audioUrl: String,
  val coverImage: String = "",
  val durationMs: Long = 180_000L,
  val category: String = "Ambient",
  val isUserUploaded: Boolean = false,
  val uploadedByUid: String = ""
)

