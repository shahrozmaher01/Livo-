package com.example.data.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log
import com.example.data.model.EffectAudioChannel
import com.example.data.model.UserEffectAudioSettings
import com.example.data.remote.cloud.LivoCloudMediaManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Production-ready audio playback engine for Gift Effects, Entry Effects, and Official Panel previews.
 *
 * Guarantees:
 * - Zero duplicate audio per eventId (LRU dedupe window of 220 IDs)
 * - Anti-overlap concurrency limits (max 2 gift sounds, max 1 entry sound, max 1 preview)
 * - Server-timestamp freshness check (ignores stale replayed events > 18s old on room join)
 * - Automatic caching for `livo-media://` and `https://` audio URLs
 * - Respects master / gift / entry sound toggles and individual volume sliders
 * - Clean MediaPlayer release on completion, error, stop, or room exit
 */
class EffectAudioPlayerManager private constructor(
  private val appContext: Context
) {
  companion object {
    private const val TAG = "EffectAudioPlayer"
    private const val MAX_DEDUPE_IDS = 220
    private const val MAX_CONCURRENT_GIFTS = 2
    private const val MAX_CONCURRENT_ENTRIES = 1
    const val STALE_EVENT_WINDOW_MS = 18_000L

    @Volatile
    private var INSTANCE: EffectAudioPlayerManager? = null

    fun get(context: Context): EffectAudioPlayerManager {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: EffectAudioPlayerManager(context.applicationContext).also { INSTANCE = it }
      }
    }

    fun shouldPlayTimestamp(eventTimestampMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean {
      if (eventTimestampMs <= 0L) return true
      val ageMs = nowMs - eventTimestampMs
      return ageMs <= STALE_EVENT_WINDOW_MS
    }
  }

  private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
  private val lock = Any()

  private val playedEventIds = LinkedHashSet<String>()
  private val activeGiftPlayers = mutableListOf<MediaPlayer>()
  private val activeEntryPlayers = mutableListOf<MediaPlayer>()
  private var previewPlayer: MediaPlayer? = null
  private var previewTimeoutJob: Job? = null
  private val downloadingLocks = ConcurrentHashMap<String, Boolean>()

  private val _previewPlayingId = MutableStateFlow<String?>(null)
  val previewPlayingId: StateFlow<String?> = _previewPlayingId.asStateFlow()

  private val _previewError = MutableStateFlow<String?>(null)
  val previewError: StateFlow<String?> = _previewError.asStateFlow()

  private val cacheDir: File by lazy {
    File(appContext.cacheDir, "effect_audio_cache").apply { mkdirs() }
  }

  fun playGiftEffectSound(
    eventId: String,
    audioUrl: String,
    effectVolume: Float,
    effectSoundEnabled: Boolean,
    userSettings: UserEffectAudioSettings,
    isRoomSpeakerMuted: Boolean,
    eventTimestampMs: Long = System.currentTimeMillis(),
    maxDurationSec: Int = 10
  ): Boolean {
    if (!effectSoundEnabled || isRoomSpeakerMuted || audioUrl.isBlank()) return false
    if (!shouldPlayTimestamp(eventTimestampMs)) return false
    val effectiveVol = userSettings.effectiveGiftVolume(effectVolume)
    if (effectiveVol <= 0.01f) return false
    if (!markEventPlayed("gift_$eventId")) return false

    scope.launch {
      startPlayback(
        channel = EffectAudioChannel.GIFT,
        audioUrl = audioUrl.trim(),
        volume = effectiveVol,
        maxDurationMs = maxDurationSec.coerceIn(1, 20) * 1000L
      )
    }
    return true
  }

  fun playEntryEffectSound(
    eventId: String,
    audioUrl: String,
    effectVolume: Float,
    effectSoundEnabled: Boolean,
    userSettings: UserEffectAudioSettings,
    isRoomSpeakerMuted: Boolean,
    eventTimestampMs: Long = System.currentTimeMillis(),
    maxDurationSec: Int = 10
  ): Boolean {
    if (!effectSoundEnabled || isRoomSpeakerMuted || audioUrl.isBlank()) return false
    if (!shouldPlayTimestamp(eventTimestampMs)) return false
    val effectiveVol = userSettings.effectiveEntryVolume(effectVolume)
    if (effectiveVol <= 0.01f) return false
    if (!markEventPlayed("entry_$eventId")) return false

    scope.launch {
      startPlayback(
        channel = EffectAudioChannel.ENTRY,
        audioUrl = audioUrl.trim(),
        volume = effectiveVol,
        maxDurationMs = maxDurationSec.coerceIn(1, 20) * 1000L
      )
    }
    return true
  }

  /**
   * Manual preview ONLY (triggered explicitly by Official Panel admin pressing Preview / Play).
   * Never invoked automatically during screen navigation.
   */
  fun playPreview(
    previewKey: String,
    audioUrl: String,
    volume: Float = 0.85f,
    maxDurationSec: Int = 15,
    onCompleted: () -> Unit = {}
  ) {
    stopPreview()
    val cleanUrl = audioUrl.trim()
    if (cleanUrl.isBlank()) {
      _previewError.value = "No audio file attached to preview."
      return
    }
    _previewError.value = null
    _previewPlayingId.value = previewKey

    scope.launch {
      val localFile = resolveAudioFile(cleanUrl)
      withContext(Dispatchers.Main) {
        if (_previewPlayingId.value != previewKey) return@withContext
        val mp = MediaPlayer()
        try {
          mp.setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
              .build()
          )
          when {
            localFile != null && localFile.exists() && localFile.length() > 0L ->
              mp.setDataSource(localFile.absolutePath)
            cleanUrl.startsWith("http://", true) || cleanUrl.startsWith("https://", true) ->
              mp.setDataSource(cleanUrl)
            cleanUrl.startsWith("content://", true) || cleanUrl.startsWith("file://", true) ->
              mp.setDataSource(appContext, Uri.parse(cleanUrl))
            else -> throw IllegalStateException("Audio file unavailable or still syncing.")
          }
          val safeVol = volume.coerceIn(0f, 1f)
          mp.setVolume(safeVol, safeVol)
          mp.setOnPreparedListener { player ->
            if (_previewPlayingId.value != previewKey) {
              safeRelease(player)
              return@setOnPreparedListener
            }
            player.start()
            previewTimeoutJob?.cancel()
            previewTimeoutJob = scope.launch {
              delay(maxDurationSec.coerceIn(1, 30) * 1000L)
              withContext(Dispatchers.Main) {
                if (_previewPlayingId.value == previewKey) {
                  stopPreview()
                  onCompleted()
                }
              }
            }
          }
          mp.setOnCompletionListener {
            stopPreview()
            onCompleted()
          }
          mp.setOnErrorListener { _, what, extra ->
            Log.w(TAG, "Preview MediaPlayer error what=$what extra=$extra")
            _previewError.value = "Unable to play audio format ($what)."
            stopPreview()
            onCompleted()
            true
          }
          synchronized(lock) { previewPlayer = mp }
          mp.prepareAsync()
        } catch (e: Exception) {
          Log.w(TAG, "Preview audio failed: ${e.message}")
          _previewError.value = e.message ?: "Unable to play preview audio."
          safeRelease(mp)
          if (_previewPlayingId.value == previewKey) _previewPlayingId.value = null
          onCompleted()
        }
      }
    }
  }

  fun stopPreview() {
    previewTimeoutJob?.cancel()
    previewTimeoutJob = null
    val playerToRelease: MediaPlayer?
    synchronized(lock) {
      playerToRelease = previewPlayer
      previewPlayer = null
    }
    safeRelease(playerToRelease)
    _previewPlayingId.value = null
  }

  /**
   * Release all room effect players immediately when leaving/closing a voice room.
   */
  fun releaseRoomAudio() {
    val toRelease = mutableListOf<MediaPlayer>()
    synchronized(lock) {
      toRelease.addAll(activeGiftPlayers)
      toRelease.addAll(activeEntryPlayers)
      activeGiftPlayers.clear()
      activeEntryPlayers.clear()
    }
    toRelease.forEach { safeRelease(it) }
  }

  fun clearDedupeHistory() {
    synchronized(lock) {
      playedEventIds.clear()
    }
  }

  private fun markEventPlayed(key: String): Boolean = synchronized(lock) {
    if (!playedEventIds.add(key)) return@synchronized false
    while (playedEventIds.size > MAX_DEDUPE_IDS) {
      val it = playedEventIds.iterator()
      if (it.hasNext()) {
        it.next()
        it.remove()
      } else break
    }
    true
  }

  private suspend fun startPlayback(
    channel: EffectAudioChannel,
    audioUrl: String,
    volume: Float,
    maxDurationMs: Long
  ) {
    val localFile = resolveAudioFile(audioUrl)
    withContext(Dispatchers.Main) {
      val mp = MediaPlayer()
      try {
        synchronized(lock) {
          val list = if (channel == EffectAudioChannel.GIFT) activeGiftPlayers else activeEntryPlayers
          val maxAllowed = if (channel == EffectAudioChannel.GIFT) MAX_CONCURRENT_GIFTS else MAX_CONCURRENT_ENTRIES
          while (list.size >= maxAllowed) {
            val oldest = list.removeAt(0)
            safeRelease(oldest)
          }
          list.add(mp)
        }

        mp.setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        )
        when {
          localFile != null && localFile.exists() && localFile.length() > 0L ->
            mp.setDataSource(localFile.absolutePath)
          audioUrl.startsWith("http://", true) || audioUrl.startsWith("https://", true) ->
            mp.setDataSource(audioUrl)
          audioUrl.startsWith("file://", true) || audioUrl.startsWith("content://", true) ->
            mp.setDataSource(appContext, Uri.parse(audioUrl))
          else -> {
            removeAndRelease(channel, mp)
            return@withContext
          }
        }
        val safeVol = volume.coerceIn(0f, 1f)
        mp.setVolume(safeVol, safeVol)
        var timeoutJob: Job? = null
        mp.setOnPreparedListener { player ->
          try {
            player.start()
            timeoutJob = scope.launch {
              delay(maxDurationMs)
              withContext(Dispatchers.Main) {
                removeAndRelease(channel, player)
              }
            }
          } catch (e: Exception) {
            Log.w(TAG, "Effect audio start error: ${e.message}")
            removeAndRelease(channel, player)
          }
        }
        mp.setOnCompletionListener { player ->
          timeoutJob?.cancel()
          removeAndRelease(channel, player)
        }
        mp.setOnErrorListener { player, _, _ ->
          timeoutJob?.cancel()
          removeAndRelease(channel, player)
          true
        }
        mp.prepareAsync()
      } catch (e: Exception) {
        Log.w(TAG, "Effect audio playback failed ($channel): ${e.message}")
        removeAndRelease(channel, mp)
      }
    }
  }

  private fun removeAndRelease(channel: EffectAudioChannel, player: MediaPlayer) {
    synchronized(lock) {
      val list = if (channel == EffectAudioChannel.GIFT) activeGiftPlayers else activeEntryPlayers
      list.remove(player)
    }
    safeRelease(player)
  }

  private fun safeRelease(player: MediaPlayer?) {
    if (player == null) return
    runCatching {
      if (player.isPlaying) player.stop()
    }
    runCatching { player.reset() }
    runCatching { player.release() }
  }

  private suspend fun resolveAudioFile(audioUrl: String): File? = withContext(Dispatchers.IO) {
    if (audioUrl.startsWith("file://", true)) {
      val f = File(Uri.parse(audioUrl).path.orEmpty())
      return@withContext if (f.exists() && f.length() > 0L) f else null
    }
    if (audioUrl.startsWith("livo-media://", true)) {
      return@withContext runCatching {
        LivoCloudMediaManager.resolveCachedOrDownloadMediaFile(appContext, audioUrl)
      }.getOrNull()
    }
    if (audioUrl.startsWith("http://", true) || audioUrl.startsWith("https://", true)) {
      val hash = md5(audioUrl)
      val ext = audioUrl.substringBefore('?').substringAfterLast('.', "mp3").take(5).ifBlank { "mp3" }
      val cached = File(cacheDir, "$hash.$ext")
      if (cached.exists() && cached.length() > 0L) return@withContext cached
      if (downloadingLocks.putIfAbsent(hash, true) != null) return@withContext null
      return@withContext try {
        val conn = (URL(audioUrl).openConnection() as HttpURLConnection).apply {
          connectTimeout = 8_000
          readTimeout = 12_000
          instanceFollowRedirects = true
        }
        conn.connect()
        if (conn.responseCode in 200..299) {
          val tmp = File(cacheDir, "$hash.$ext.tmp")
          conn.inputStream.use { input ->
            FileOutputStream(tmp).use { output ->
              input.copyTo(output)
            }
          }
          if (tmp.length() > 0L) {
            tmp.renameTo(cached)
            cached
          } else {
            tmp.delete()
            null
          }
        } else null
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.w(TAG, "Audio download cache skipped: ${e.message}")
        null
      } finally {
        downloadingLocks.remove(hash)
      }
    }
    null
  }

  private fun md5(raw: String): String =
    MessageDigest.getInstance("MD5").digest(raw.toByteArray())
      .joinToString("") { "%02x".format(it) }
}
