package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.firestore.IgnoreExtraProperties
import java.util.UUID

/**
 * Audio usage tags inside Official Panel -> Effect Management -> Audio Sound Library.
 */
object EffectAudioUsage {
  const val GIFT = "GIFT"
  const val ENTRY = "ENTRY"
  const val BOTH = "BOTH"

  val ALL = listOf(GIFT, ENTRY, BOTH)

  fun label(usage: String): String = when (usage.trim().uppercase()) {
    GIFT -> "Gift"
    ENTRY -> "Entry"
    else -> "Gift & Entry"
  }
}

/**
 * Persistent cloud Audio Sound Library entry (metadata + permanent storage/media URL only).
 * Large audio files are stored in Firebase Storage or chunked `media_assets` (`livo-media://`),
 * never inline inside database config documents.
 */
@Keep
@IgnoreExtraProperties
data class AudioSoundLibraryItem(
  val soundId: String = "snd_${UUID.randomUUID().toString().replace("-", "").take(12)}",
  val name: String = "",
  val description: String = "",
  val audioUrl: String = "",
  val mimeType: String = "audio/mpeg",
  val fileExtension: String = "mp3",
  val fileSizeBytes: Long = 0L,
  val durationMs: Long = 0L,
  val defaultVolume: Float = 0.85f,
  val usageType: String = EffectAudioUsage.BOTH,
  val isEnabled: Boolean = true,
  val createdBy: String = "OFFICIAL",
  val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Official Panel Gift Effect configuration connected to an existing [DynamicGiftEntity] by [giftId].
 */
@Keep
@IgnoreExtraProperties
data class GiftEffectConfig(
  val giftId: String = "",
  val giftName: String = "",
  val iconEmoji: String = "🎁",
  val animationUrl: String = "",
  val animationMimeType: String = "",
  val animationEnabled: Boolean = true,
  val durationSec: Int = 3,
  val audioSoundId: String = "",
  val audioUrl: String = "",
  val audioName: String = "",
  val audioEnabled: Boolean = true,
  val volume: Float = 0.85f,
  val priority: Int = 5,
  val updatedBy: String = "OFFICIAL",
  val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Official Panel metadata extending an existing [EntryEffectEntity] by [effectId].
 * Avoids destructive Room migrations while giving Official Panel complete audio, volume,
 * animation toggle, and priority control synced in real time through Firestore.
 */
@Keep
@IgnoreExtraProperties
data class EntryEffectConfigMeta(
  val effectId: String = "",
  val animationEnabled: Boolean = true,
  val audioSoundId: String = "",
  val audioUrl: String = "",
  val audioName: String = "",
  val audioEnabled: Boolean = true,
  val volume: Float = 0.85f,
  val priority: Int = 5,
  val targetVipLevels: List<Int> = emptyList(), // 0 = Normal, 1..7 = VIP 1..7
  val updatedBy: String = "OFFICIAL",
  val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Direct VIP Tier (0 = Normal, 1..7 = VIP 1..7) -> Entry Effect assignment.
 * Reuses the existing LIVO VIP system (VIP 0..7) without creating a duplicate VIP tier table.
 */
@Keep
@IgnoreExtraProperties
data class VipEntryEffectAssignment(
  val vipLevel: Int = 0, // 0 = Normal User, 1..7 = VIP 1..7
  val effectId: String = "",
  val effectName: String = "",
  val isEnabled: Boolean = true,
  val updatedBy: String = "OFFICIAL",
  val updatedAt: Long = System.currentTimeMillis()
) {
  val tierLabel: String
    get() = if (vipLevel <= 0) "Normal Users" else "VIP $vipLevel"
}

/**
 * Per-user persisted effect audio settings.
 * Saved to both Firestore (`users/{uid}/effect_audio_settings/prefs`) and local SharedPreferences
 * so preferences survive logout, login, restarts, and app updates.
 * NOTE: Turning off any sound switch NEVER disables visual animations.
 */
@Keep
@IgnoreExtraProperties
data class UserEffectAudioSettings(
  val masterSoundEnabled: Boolean = true,
  val giftSoundEnabled: Boolean = true,
  val entrySoundEnabled: Boolean = true,
  val masterVolume: Float = 1.0f,
  val giftVolume: Float = 0.85f,
  val entryVolume: Float = 0.85f,
  val updatedAt: Long = System.currentTimeMillis()
) {
  fun effectiveGiftVolume(effectVolume: Float): Float {
    if (!masterSoundEnabled || !giftSoundEnabled) return 0f
    return (effectVolume * giftVolume * masterVolume).coerceIn(0f, 1f)
  }

  fun effectiveEntryVolume(effectVolume: Float): Float {
    if (!masterSoundEnabled || !entrySoundEnabled) return 0f
    return (effectVolume * entryVolume * masterVolume).coerceIn(0f, 1f)
  }
}

/**
 * Audio playback channel classification for concurrency limiting.
 */
enum class EffectAudioChannel {
  GIFT,
  ENTRY,
  PREVIEW
}
