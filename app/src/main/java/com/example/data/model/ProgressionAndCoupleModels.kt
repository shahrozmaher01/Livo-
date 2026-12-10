package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

// ============================================================================
// 100-Level Charm & Wealth System + Couple (CP) Requests + Room Mutes/Mentions
// ============================================================================

@Entity(tableName = "level_tier_configs")
data class LevelTierConfigEntity(
  @PrimaryKey val configId: String, // e.g. "CHARM_1" .. "CHARM_100", "WEALTH_1" .. "WEALTH_100"
  val systemType: String, // CHARM or WEALTH
  val level: Int, // 1..100
  val requiredPoints: Long,
  val tierName: String, // Bronze, Silver, Gold, Platinum, Diamond, Royal, Legendary
  val badgeIcon: String,
  val primaryColorHex: Long,
  val secondaryColorHex: Long,
  val rewardFrameId: String = "",
  val rewardBubbleId: String = "",
  val rewardWaveId: String = "",
  val rewardBadgeId: String = "",
  val rewardSummary: String = ""
)

@Entity(tableName = "level_system_settings")
data class LevelSystemSettingsEntity(
  @PrimaryKey val id: String = "current",
  val charmPointsPerCoinReceived: Double = 1.0,
  val wealthPointsPerCoinSpent: Double = 1.0,
  val excludeRefundedGifts: Boolean = true,
  val maxLevel: Int = 100,
  val levelUpSoundEnabled: Boolean = true,
  val levelUpAnimationEnabled: Boolean = true,
  val updatedBy: String = "SYSTEM",
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "user_level_progress")
data class UserLevelProgressEntity(
  @PrimaryKey val userId: String,
  val userLivoId: Long = 0L,
  val userName: String = "",
  val userAvatar: String = "",
  val charmPoints: Long = 0L,
  val charmLevel: Int = 1,
  val charmDailyPoints: Long = 0L,
  val charmWeeklyPoints: Long = 0L,
  val charmMonthlyPoints: Long = 0L,
  val charmYearlyPoints: Long = 0L,
  val wealthPoints: Long = 0L,
  val wealthLevel: Int = 1,
  val wealthDailyPoints: Long = 0L,
  val wealthWeeklyPoints: Long = 0L,
  val wealthMonthlyPoints: Long = 0L,
  val wealthYearlyPoints: Long = 0L,
  val lastUpdatedMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "level_history_entries")
data class LevelHistoryEntryEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val userId: String,
  val systemType: String, // CHARM or WEALTH
  val pointsDelta: Long,
  val totalPointsAfter: Long,
  val levelBefore: Int,
  val levelAfter: Int,
  val sourceType: String, // GIFT_SENT, GIFT_RECEIVED, ADMIN_ADJUST, SEASON_RESET
  val referenceId: String = "",
  val note: String = "",
  val actorId: String = "SYSTEM",
  val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "level_rewards")
data class LevelRewardEntity(
  @PrimaryKey val rewardId: String,
  val systemType: String, // CHARM or WEALTH
  val unlockLevel: Int,
  val rewardType: String, // FRAME, BUBBLE, SOUND_WAVE, BADGE, VIP_BADGE, PROFILE_EFFECT
  val assetId: String,
  val rewardTitle: String,
  val description: String = "",
  val isEnabled: Boolean = true
)

@Entity(tableName = "user_level_reward_unlocks", primaryKeys = ["userId", "rewardId"])
data class UserLevelRewardUnlockEntity(
  val userId: String,
  val rewardId: String,
  val systemType: String,
  val unlockedLevel: Int,
  val unlockedAt: Long = System.currentTimeMillis()
)

data class DualLevelUpEvent(
  val userId: String,
  val systemType: String, // CHARM or WEALTH
  val newLevel: Int,
  val tierName: String,
  val badgeIcon: String,
  val rewardUnlockedTitle: String = "",
  val timestamp: Long = System.currentTimeMillis()
)

// ============================================================================
// Couple (CP) Request & Relationship System (distinct from Charm Power Lv 1-10)
// ============================================================================

@Entity(tableName = "couple_requests")
data class CoupleRequestEntity(
  @PrimaryKey val requestId: String = "cp_req_${UUID.randomUUID().toString().take(12)}",
  val senderId: String,
  val senderLivoId: Long,
  val senderName: String,
  val senderAvatar: String = "",
  val receiverId: String,
  val receiverLivoId: Long,
  val receiverName: String,
  val receiverAvatar: String = "",
  val relationshipTitle: String = "Soulmate", // Partner, Bestie, Soulmate, Sweetheart
  val message: String = "",
  val status: String = "PENDING", // PENDING, ACCEPTED, REJECTED, CANCELLED
  val bindCostCoins: Long = 50_000L,
  val coinSettled: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
  val respondedAt: Long = 0L
)

@Entity(tableName = "couple_relationships")
data class CoupleRelationshipEntity(
  @PrimaryKey val relationshipId: String = "cp_rel_${UUID.randomUUID().toString().take(12)}",
  val partnerOneId: String,
  val partnerOneLivoId: Long,
  val partnerOneName: String,
  val partnerOneAvatar: String = "",
  val partnerTwoId: String,
  val partnerTwoLivoId: Long,
  val partnerTwoName: String,
  val partnerTwoAvatar: String = "",
  val relationshipTitle: String = "Soulmate",
  val status: String = "ACTIVE", // ACTIVE, ENDED
  val couplePoints: Long = 0L,
  val coupleLevel: Int = 1,
  val isPublicOnProfile: Boolean = true,
  val connectedAt: Long = System.currentTimeMillis(),
  val anniversaryAt: Long = System.currentTimeMillis(),
  val endedAt: Long = 0L
)

@Entity(tableName = "couple_history")
data class CoupleHistoryEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val relationshipId: String,
  val senderId: String,
  val receiverId: String,
  val eventType: String, // FORMED, GIFT_SHARED, MILESTONE, ENDED
  val pointsAdded: Long = 0L,
  val details: String,
  val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "couple_privacy_settings")
data class CouplePrivacyEntity(
  @PrimaryKey val userId: String,
  val allowCpRequests: Boolean = true,
  val showCpPublicly: Boolean = true,
  val allowMentionsFrom: String = "EVERYONE", // EVERYONE, FOLLOWERS, NONE
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "user_mentions")
data class MentionEntity(
  @PrimaryKey val mentionId: String = UUID.randomUUID().toString(),
  val roomId: String = "",
  val senderId: String,
  val senderName: String,
  val mentionedUserId: String,
  val mentionedUserName: String,
  val messagePreview: String,
  val isRead: Boolean = false,
  val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "room_mute_states", primaryKeys = ["roomId", "userId"])
data class RoomMuteStateEntity(
  val roomId: String,
  val userId: String,
  val isMicMuted: Boolean = true,
  val isSpeakerMuted: Boolean = false,
  val isModMuted: Boolean = false,
  val mutedBy: String = "",
  val updatedAt: Long = System.currentTimeMillis()
)
