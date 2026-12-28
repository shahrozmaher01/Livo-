package com.example.data.repository

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.util.Log
import com.example.R
import com.example.data.remote.cloud.FirestoreAuthManager
import com.example.data.remote.cloud.LivoCloudMediaManager
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

/**
 * The 8 independent customizable VIP assets per level (VIP 1..VIP 7).
 */
enum class VipStudioAssetType(
  val key: String,
  val label: String,
  val emoji: String,
  val supportsAudio: Boolean,
  val acceptsVideo: Boolean,
  val backpackCategory: String
) {
  VIP_BADGE("vip_badge", "VIP Badge", "🏅", supportsAudio = true, acceptsVideo = false, backpackCategory = "VIP_BADGE"),
  AVATAR_FRAME("avatar_frame", "VIP Avatar Frame", "🖼️", supportsAudio = false, acceptsVideo = false, backpackCategory = "VIP_FRAME"),
  PROFILE_CARD("profile_card", "VIP Profile Card", "🪪", supportsAudio = true, acceptsVideo = false, backpackCategory = "VIP_PROFILE_CARD"),
  CHAT_BUBBLE("chat_bubble", "VIP Chat Bubble", "💬", supportsAudio = true, acceptsVideo = false, backpackCategory = "VIP_CHAT_BUBBLE"),
  VIP_TAG("vip_tag", "VIP Tag", "🏷️", supportsAudio = false, acceptsVideo = false, backpackCategory = "VIP_TAG"),
  ENTRY_EFFECT("entry_effect", "VIP Entry Effect", "✨", supportsAudio = true, acceptsVideo = true, backpackCategory = "VIP_ENTRANCE"),
  SOUND_WAVE("sound_wave", "VIP Sound Wave", "🔊", supportsAudio = true, acceptsVideo = false, backpackCategory = "VIP_VOICE_WAVE"),
  VIP_RIDE("vip_ride", "VIP Ride", "🐎", supportsAudio = true, acceptsVideo = true, backpackCategory = "VIP_RIDE");

  companion object {
    val ALL: List<VipStudioAssetType> = entries.toList()
    fun fromKey(key: String?): VipStudioAssetType? = entries.firstOrNull { it.key == key }
  }
}

/**
 * Full configuration for one VIP asset slot belonging to a single VIP level (1..7).
 * Every level owns completely independent instances — changing VIP 1 never alters VIP 2..7.
 */
data class VipStudioAssetConfig(
  val vipLevel: Int,
  val type: VipStudioAssetType,
  val displayName: String = "VIP $vipLevel ${type.label}",
  val mediaUrl: String = "",
  val mediaMimeType: String = "",
  val isAnimatedGif: Boolean = false,
  val enabled: Boolean = true,
  val visible: Boolean = true,
  val position: String = "DEFAULT", // DEFAULT, LEFT, RIGHT, TOP, CENTER
  val animationStyle: String = "PULSE", // NONE, PULSE, GLOW, FLOAT, ROYAL_ARRIVAL
  val sizeDp: Int = 56,
  val durationSec: Int = 4,
  val bgColorHex: String = "#1F1135",
  val borderColorHex: String = "#FACC15",
  val textColorHex: String = "#FFFFFF",
  val sampleText: String = "Welcome to VIP $vipLevel!",
  // Independent Audio Configuration
  val audioUrl: String = "",
  val audioFileName: String = "",
  val audioDurationSec: Int = 4,
  val audioVolume: Float = 0.85f,
  val audioAutoPlay: Boolean = true,
  val audioLoop: Boolean = false,
  val updatedAt: Long = 0L
) {
  val isConfigured: Boolean get() = mediaUrl.isNotBlank()
  val hasAudio: Boolean get() = audioUrl.isNotBlank()

  fun toJson(): JSONObject = JSONObject().apply {
    put("vipLevel", vipLevel)
    put("type", type.key)
    put("displayName", displayName)
    put("mediaUrl", mediaUrl)
    put("mediaMimeType", mediaMimeType)
    put("isAnimatedGif", isAnimatedGif)
    put("enabled", enabled)
    put("visible", visible)
    put("position", position)
    put("animationStyle", animationStyle)
    put("sizeDp", sizeDp)
    put("durationSec", durationSec)
    put("bgColorHex", bgColorHex)
    put("borderColorHex", borderColorHex)
    put("textColorHex", textColorHex)
    put("sampleText", sampleText)
    put("audioUrl", audioUrl)
    put("audioFileName", audioFileName)
    put("audioDurationSec", audioDurationSec)
    put("audioVolume", audioVolume.toDouble())
    put("audioAutoPlay", audioAutoPlay)
    put("audioLoop", audioLoop)
    put("updatedAt", updatedAt)
  }

  fun toMap(): Map<String, Any> = mapOf(
    "vipLevel" to vipLevel,
    "type" to type.key,
    "displayName" to displayName,
    "mediaUrl" to mediaUrl,
    "mediaMimeType" to mediaMimeType,
    "isAnimatedGif" to isAnimatedGif,
    "enabled" to enabled,
    "visible" to visible,
    "position" to position,
    "animationStyle" to animationStyle,
    "sizeDp" to sizeDp,
    "durationSec" to durationSec,
    "bgColorHex" to bgColorHex,
    "borderColorHex" to borderColorHex,
    "textColorHex" to textColorHex,
    "sampleText" to sampleText,
    "audioUrl" to audioUrl,
    "audioFileName" to audioFileName,
    "audioDurationSec" to audioDurationSec,
    "audioVolume" to audioVolume.toDouble(),
    "audioAutoPlay" to audioAutoPlay,
    "audioLoop" to audioLoop,
    "updatedAt" to updatedAt
  )

  companion object {
    fun defaultFor(level: Int, type: VipStudioAssetType): VipStudioAssetConfig {
      val (bg, border) = when (level) {
        1 -> "#1E293B" to "#94A3B8"
        2 -> "#0F2F2E" to "#2DD4BF"
        3 -> "#2E1F05" to "#FACC15"
        4 -> "#2A1244" to "#C084FC"
        5 -> "#0B2447" to "#38BDF8"
        6 -> "#450A0A" to "#F59E0B"
        else -> "#2E1065" to "#FDE047"
      }
      return VipStudioAssetConfig(
        vipLevel = level.coerceIn(1, 7),
        type = type,
        displayName = "VIP $level ${type.label}",
        bgColorHex = bg,
        borderColorHex = border,
        sizeDp = when (type) {
          VipStudioAssetType.VIP_BADGE -> 24
          VipStudioAssetType.VIP_TAG -> 22
          VipStudioAssetType.AVATAR_FRAME -> 64
          VipStudioAssetType.SOUND_WAVE -> 72
          else -> 120
        },
        durationSec = if (type == VipStudioAssetType.ENTRY_EFFECT || type == VipStudioAssetType.VIP_RIDE) 5 else 3
      )
    }

    fun fromJson(obj: JSONObject, level: Int): VipStudioAssetConfig? {
      val type = VipStudioAssetType.fromKey(obj.optString("type")) ?: return null
      val def = defaultFor(level, type)
      return VipStudioAssetConfig(
        vipLevel = level.coerceIn(1, 7),
        type = type,
        displayName = obj.optString("displayName", def.displayName),
        mediaUrl = obj.optString("mediaUrl", ""),
        mediaMimeType = obj.optString("mediaMimeType", ""),
        isAnimatedGif = obj.optBoolean("isAnimatedGif", false),
        enabled = obj.optBoolean("enabled", true),
        visible = obj.optBoolean("visible", true),
        position = obj.optString("position", "DEFAULT"),
        animationStyle = obj.optString("animationStyle", "PULSE"),
        sizeDp = obj.optInt("sizeDp", def.sizeDp),
        durationSec = obj.optInt("durationSec", def.durationSec),
        bgColorHex = obj.optString("bgColorHex", def.bgColorHex),
        borderColorHex = obj.optString("borderColorHex", def.borderColorHex),
        textColorHex = obj.optString("textColorHex", "#FFFFFF"),
        sampleText = obj.optString("sampleText", def.sampleText),
        audioUrl = obj.optString("audioUrl", ""),
        audioFileName = obj.optString("audioFileName", ""),
        audioDurationSec = obj.optInt("audioDurationSec", 4),
        audioVolume = obj.optDouble("audioVolume", 0.85).toFloat().coerceIn(0f, 1f),
        audioAutoPlay = obj.optBoolean("audioAutoPlay", true),
        audioLoop = obj.optBoolean("audioLoop", false),
        updatedAt = obj.optLong("updatedAt", 0L)
      )
    }

    @Suppress("UNCHECKED_CAST")
    fun fromMap(map: Map<String, Any?>, level: Int): VipStudioAssetConfig? {
      val type = VipStudioAssetType.fromKey(map["type"] as? String) ?: return null
      val def = defaultFor(level, type)
      return VipStudioAssetConfig(
        vipLevel = level.coerceIn(1, 7),
        type = type,
        displayName = (map["displayName"] as? String).orEmpty().ifBlank { def.displayName },
        mediaUrl = (map["mediaUrl"] as? String).orEmpty(),
        mediaMimeType = (map["mediaMimeType"] as? String).orEmpty(),
        isAnimatedGif = (map["isAnimatedGif"] as? Boolean) ?: false,
        enabled = (map["enabled"] as? Boolean) ?: true,
        visible = (map["visible"] as? Boolean) ?: true,
        position = (map["position"] as? String).orEmpty().ifBlank { "DEFAULT" },
        animationStyle = (map["animationStyle"] as? String).orEmpty().ifBlank { "PULSE" },
        sizeDp = (map["sizeDp"] as? Number)?.toInt() ?: def.sizeDp,
        durationSec = (map["durationSec"] as? Number)?.toInt() ?: def.durationSec,
        bgColorHex = (map["bgColorHex"] as? String).orEmpty().ifBlank { def.bgColorHex },
        borderColorHex = (map["borderColorHex"] as? String).orEmpty().ifBlank { def.borderColorHex },
        textColorHex = (map["textColorHex"] as? String).orEmpty().ifBlank { "#FFFFFF" },
        sampleText = (map["sampleText"] as? String).orEmpty().ifBlank { def.sampleText },
        audioUrl = (map["audioUrl"] as? String).orEmpty(),
        audioFileName = (map["audioFileName"] as? String).orEmpty(),
        audioDurationSec = (map["audioDurationSec"] as? Number)?.toInt() ?: 4,
        audioVolume = ((map["audioVolume"] as? Number)?.toFloat() ?: 0.85f).coerceIn(0f, 1f),
        audioAutoPlay = (map["audioAutoPlay"] as? Boolean) ?: true,
        audioLoop = (map["audioLoop"] as? Boolean) ?: false,
        updatedAt = (map["updatedAt"] as? Number)?.toLong() ?: 0L
      )
    }
  }
}

/**
 * Verified metadata returned after uploading an audio track for a VIP asset slot.
 */
data class UploadedVipAudio(
  val url: String,
  val fileName: String,
  val mimeType: String,
  val durationSec: Int
)

/**
 * Singleton audio preview & room entry audio engine enforcing zero overlapping/duplicate playback.
 * Supports HTTP(S) Firebase Storage URLs and permanent `livo-media://` Firestore cloud assets.
 */
object VipAudioPreviewPlayer {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val requestToken = AtomicLong(0L)
  private var player: MediaPlayer? = null
  private val _playingKey = MutableStateFlow<String?>(null)
  val playingKey: StateFlow<String?> = _playingKey.asStateFlow()

  fun play(
    context: Context,
    url: String,
    key: String,
    volume: Float = 0.85f,
    loop: Boolean = false,
    onError: (String) -> Unit = {}
  ) {
    val cleanUrl = url.trim()
    if (cleanUrl.isBlank()) {
      onError("No audio uploaded for this asset yet.")
      return
    }
    if (_playingKey.value == key && player?.isPlaying == true) {
      stop()
      return
    }
    stop()
    val myToken = requestToken.incrementAndGet()
    val appContext = context.applicationContext ?: context
    scope.launch {
      try {
        val localFilePath: String? = if (cleanUrl.startsWith("livo-media://", ignoreCase = true)) {
          val resolved = LivoCloudMediaManager.resolveCachedOrDownloadMediaFile(appContext, cleanUrl)
          if (resolved == null || !resolved.exists() || resolved.length() <= 0L) {
            if (requestToken.get() == myToken) {
              onError("Uploaded audio could not be retrieved from cloud storage.")
            }
            return@launch
          }
          resolved.absolutePath
        } else {
          null
        }
        if (requestToken.get() != myToken) return@launch

        val mp = MediaPlayer().apply {
          setAudioAttributes(
            AudioAttributes.Builder()
              .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .build()
          )
          setVolume(volume.coerceIn(0f, 1f), volume.coerceIn(0f, 1f))
          isLooping = loop
          if (localFilePath != null) {
            setDataSource(localFilePath)
          } else {
            setDataSource(appContext, Uri.parse(cleanUrl))
          }
          setOnPreparedListener {
            if (requestToken.get() != myToken) {
              runCatching { it.release() }
              return@setOnPreparedListener
            }
            _playingKey.value = key
            it.start()
          }
          setOnCompletionListener {
            if (requestToken.get() == myToken && !isLooping) stop()
          }
          setOnErrorListener { _, _, _ ->
            if (requestToken.get() == myToken) {
              stop()
              onError("Unable to play uploaded audio.")
            }
            true
          }
          prepareAsync()
        }
        player = mp
      } catch (e: CancellationException) {
        throw e
      } catch (err: Exception) {
        if (requestToken.get() == myToken) {
          stop()
          onError(err.message ?: "Audio playback failed.")
        }
      }
    }
  }

  fun stop() {
    requestToken.incrementAndGet()
    runCatching {
      player?.let {
        if (it.isPlaying) it.stop()
        it.release()
      }
    }
    player = null
    _playingKey.value = null
  }
}

/**
 * Cloud-backed repository for all VIP 1–7 independent assets (8 assets × 7 levels = 56 slots).
 * Stores media/GIF/audio files permanently in Firebase Storage and syncs metadata in real time
 * via Firestore collection `vip_level_assets/vip_{level}` with local mirror cache.
 */
class VipStudioAssetsRepository private constructor(private val context: Context) {
  companion object {
    private const val TAG = "VipStudioAssetsRepo"
    private const val PREFS_NAME = "livo_vip_studio_assets_cache"
    private const val COLLECTION = "vip_level_assets"
    private const val MAX_MEDIA_BYTES = 18L * 1024L * 1024L
    private const val MAX_AUDIO_BYTES = 12L * 1024L * 1024L
    private const val CHUNK_RAW_BYTES = 420 * 1024
    private const val MAX_CHUNKS = 45

    @Volatile
    private var instance: VipStudioAssetsRepository? = null

    fun get(context: Context): VipStudioAssetsRepository =
      instance ?: synchronized(this) {
        instance ?: VipStudioAssetsRepository(context.applicationContext ?: context).also { instance = it }
      }
  }

  private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  private val _allAssets = MutableStateFlow<Map<Int, Map<VipStudioAssetType, VipStudioAssetConfig>>>(loadCachedDefaults())
  val allAssets: StateFlow<Map<Int, Map<VipStudioAssetType, VipStudioAssetConfig>>> = _allAssets.asStateFlow()
  private var listenerReg: ListenerRegistration? = null

  init {
    startRealtimeListener()
  }

  private fun firestoreOrNull(): FirebaseFirestore? {
    if (!FirestoreAuthManager.isFirebaseInitialized(context)) return null
    val dbId = runCatching { context.getString(R.string.firestore_database_id).trim() }.getOrDefault("")
    val projId = runCatching { FirebaseApp.getInstance().options.projectId.orEmpty() }.getOrDefault("")
    val useDefault = dbId.isBlank() ||
      dbId.equals("(default)", ignoreCase = true) ||
      (projId == "livo-d83b1" && dbId.startsWith("ai-studio-"))
    return runCatching {
      if (useDefault) FirebaseFirestore.getInstance() else FirebaseFirestore.getInstance(dbId)
    }.getOrNull()
  }

  private fun defaultMapForLevel(level: Int): Map<VipStudioAssetType, VipStudioAssetConfig> =
    VipStudioAssetType.ALL.associateWith { VipStudioAssetConfig.defaultFor(level, it) }

  private fun loadCachedDefaults(): Map<Int, Map<VipStudioAssetType, VipStudioAssetConfig>> {
    val result = mutableMapOf<Int, Map<VipStudioAssetType, VipStudioAssetConfig>>()
    for (lvl in 1..7) {
      val base = defaultMapForLevel(lvl).toMutableMap()
      val raw = prefs.getString("level_$lvl", null)
      if (!raw.isNullOrBlank()) {
        runCatching {
          val arr = JSONArray(raw)
          for (i in 0 until arr.length()) {
            val parsed = VipStudioAssetConfig.fromJson(arr.getJSONObject(i), lvl)
            if (parsed != null) base[parsed.type] = parsed
          }
        }
      }
      result[lvl] = base
    }
    return result
  }

  private fun persistCache(level: Int, assets: Map<VipStudioAssetType, VipStudioAssetConfig>) {
    val arr = JSONArray()
    assets.values.forEach { arr.put(it.toJson()) }
    prefs.edit().putString("level_$level", arr.toString()).apply()
  }

  fun startRealtimeListener() {
    if (listenerReg != null) return
    val db = firestoreOrNull() ?: return
    listenerReg = runCatching {
      db.collection(COLLECTION).addSnapshotListener { snapshot, error ->
        if (error != null || snapshot == null) return@addSnapshotListener
        val updated = _allAssets.value.toMutableMap()
        snapshot.documents.forEach { doc ->
          val level = (doc.getLong("level") ?: doc.id.removePrefix("vip_").toLongOrNull() ?: return@forEach).toInt()
          if (level !in 1..7) return@forEach
          val base = defaultMapForLevel(level).toMutableMap()
          @Suppress("UNCHECKED_CAST")
          val assetsMap = doc.get("assets") as? Map<String, Any?>
          assetsMap?.forEach { (_, rawCfg) ->
            val cfgMap = rawCfg as? Map<String, Any?> ?: return@forEach
            val parsed = VipStudioAssetConfig.fromMap(cfgMap, level)
            if (parsed != null) base[parsed.type] = parsed
          }
          updated[level] = base
          persistCache(level, base)
        }
        _allAssets.value = updated
      }
    }.getOrNull()
  }

  fun assetsForLevel(level: Int): Map<VipStudioAssetType, VipStudioAssetConfig> =
    _allAssets.value[level.coerceIn(1, 7)] ?: defaultMapForLevel(level.coerceIn(1, 7))

  fun assetFor(level: Int, type: VipStudioAssetType): VipStudioAssetConfig =
    assetsForLevel(level)[type] ?: VipStudioAssetConfig.defaultFor(level, type)

  /**
   * Uploads PNG, WebP, GIF, or MP4 permanently to Firebase Storage (3-segment rule-compliant path)
   * with object verification, and automatically falls back to permanent chunked Firestore cloud
   * storage (`livo-media://`) if the Storage bucket is unavailable.
   */
  suspend fun uploadAssetMedia(
    uri: Uri,
    vipLevel: Int,
    type: VipStudioAssetType
  ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
    try {
      val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
      if (!FirestoreAuthManager.isFirebaseInitialized(context) || uid.isNullOrBlank()) {
        return@withContext Result.failure(IllegalStateException("Sign in to Firebase to upload permanent VIP assets."))
      }
      val resolver = context.contentResolver
      val rawMime = resolver.getType(uri).orEmpty().lowercase()
      val fileName = resolveFileName(uri).lowercase()
      val (ext, normalizedMime) = when {
        rawMime.contains("gif") || fileName.endsWith(".gif") -> "gif" to "image/gif"
        rawMime.contains("webp") || fileName.endsWith(".webp") -> "webp" to "image/webp"
        rawMime.contains("mp4") || fileName.endsWith(".mp4") -> "mp4" to "video/mp4"
        rawMime.contains("jpeg") || rawMime.contains("jpg") || fileName.endsWith(".jpg") || fileName.endsWith(".jpeg") -> "jpg" to "image/jpeg"
        else -> "png" to "image/png"
      }
      val mediaType = if (ext == "mp4") "VIDEO" else "IMAGE"
      val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
        ?: return@withContext Result.failure(IllegalStateException("Could not read selected file."))
      if (rawBytes.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Selected file is empty."))
      if (rawBytes.size > MAX_MEDIA_BYTES) {
        return@withContext Result.failure(IllegalArgumentException("Asset exceeds 18 MB limit."))
      }
      val assetId = "vip_l${vipLevel}_${type.key}_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"
      val permanentUrl = uploadAndVerifyCloudBytes(
        uid = uid,
        assetId = assetId,
        ext = ext,
        mimeType = normalizedMime,
        mediaType = mediaType,
        bytes = rawBytes,
        durationSec = 0
      ).getOrElse { return@withContext Result.failure(it) }
      Result.success(permanentUrl to normalizedMime)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "uploadAssetMedia failed: ${e.message}", e)
      Result.failure(IllegalStateException("Upload failed: ${e.message ?: "Storage error"}"))
    }
  }

  /**
   * Uploads MP3, WAV, AAC, M4A, or OGG audio permanently to cloud storage, verifies object existence,
   * and returns the real audio playback duration extracted from the media header.
   */
  suspend fun uploadAssetAudio(
    uri: Uri,
    vipLevel: Int,
    type: VipStudioAssetType
  ): Result<UploadedVipAudio> = withContext(Dispatchers.IO) {
    try {
      val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
      if (!FirestoreAuthManager.isFirebaseInitialized(context) || uid.isNullOrBlank()) {
        return@withContext Result.failure(IllegalStateException("Sign in to Firebase to upload VIP audio."))
      }
      val resolver = context.contentResolver
      val rawMime = resolver.getType(uri).orEmpty().lowercase()
      val displayName = resolveFileName(uri).ifBlank { "vip_${vipLevel}_${type.key}.mp3" }
      val lowerName = displayName.lowercase()
      val (ext, normalizedMime) = when {
        rawMime.contains("wav") || lowerName.endsWith(".wav") -> "wav" to "audio/wav"
        rawMime.contains("ogg") || lowerName.endsWith(".ogg") -> "ogg" to "audio/ogg"
        rawMime.contains("aac") || lowerName.endsWith(".aac") -> "aac" to "audio/aac"
        rawMime.contains("m4a") || rawMime.contains("mp4") || lowerName.endsWith(".m4a") -> "m4a" to "audio/mp4"
        else -> "mp3" to "audio/mpeg"
      }
      val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
        ?: return@withContext Result.failure(IllegalStateException("Could not read selected audio file."))
      if (rawBytes.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Audio file is empty."))
      if (rawBytes.size > MAX_AUDIO_BYTES) {
        return@withContext Result.failure(IllegalArgumentException("Audio exceeds 12 MB limit."))
      }
      val durationSec = extractAudioDurationSec(rawBytes, ext)
      val assetId = "vip_aud_l${vipLevel}_${type.key}_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"
      val permanentUrl = uploadAndVerifyCloudBytes(
        uid = uid,
        assetId = assetId,
        ext = ext,
        mimeType = normalizedMime,
        mediaType = "AUDIO",
        bytes = rawBytes,
        durationSec = durationSec
      ).getOrElse { return@withContext Result.failure(it) }
      Result.success(UploadedVipAudio(permanentUrl, displayName, normalizedMime, durationSec))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "uploadAssetAudio failed: ${e.message}", e)
      Result.failure(IllegalStateException("Audio upload failed: ${e.message ?: "Storage error"}"))
    }
  }

  /**
   * 1) Attempts Firebase Storage using a valid 3-segment path (`assets/{uid}/{assetId}.{ext}`),
   *    verifying both object metadata existence and download URL.
   * 2) Falls back to permanent Firestore chunked storage (`media_assets/{assetId}/chunks/{i}`),
   *    verifying the document reads back `status == "READY"` before returning `livo-media://{assetId}`.
   * Never returns a temporary device URI or fake success.
   */
  private suspend fun uploadAndVerifyCloudBytes(
    uid: String,
    assetId: String,
    ext: String,
    mimeType: String,
    mediaType: String,
    bytes: ByteArray,
    durationSec: Int
  ): Result<String> {
    var storageError: String? = null
    val storageUrl = runCatching {
      val path = "vip_assets/$uid/$assetId.$ext"
      val ref = FirebaseStorage.getInstance().reference.child(path)
      val meta = StorageMetadata.Builder().setContentType(mimeType).build()
      ref.putBytes(bytes, meta).await()
      // Verify the object truly exists in the bucket before obtaining its download URL
      val verifiedMeta = ref.metadata.await()
      if (verifiedMeta.sizeBytes <= 0L) {
        throw IllegalStateException("Uploaded file size verified as 0 bytes.")
      }
      ref.downloadUrl.await().toString()
    }.onFailure { err ->
      storageError = err.message
      Log.w(TAG, "Firebase Storage upload failed (${pathOrHint(ext)}): ${err.message}; trying Firestore cloud storage.")
    }.getOrNull()

    if (!storageUrl.isNullOrBlank()) {
      seedLocalMediaCache(assetId, ext, bytes)
      return Result.success(storageUrl)
    }

    val fs = firestoreOrNull()
      ?: return Result.failure(IllegalStateException("Cloud upload failed: ${storageError ?: "Database unavailable"}"))

    return try {
      val totalChunks = ((bytes.size + CHUNK_RAW_BYTES - 1) / CHUNK_RAW_BYTES).coerceAtLeast(1)
      if (totalChunks > MAX_CHUNKS) {
        return Result.failure(IllegalArgumentException("File exceeds cloud upload limit ($totalChunks/$MAX_CHUNKS chunks)."))
      }
      val assetRef = fs.collection("media_assets").document(assetId)
      assetRef.set(
        mapOf(
          "assetId" to assetId,
          "ownerId" to uid,
          "mediaType" to mediaType,
          "mimeType" to mimeType,
          "totalChunks" to totalChunks,
          "totalBytes" to bytes.size.toLong(),
          "durationSec" to durationSec,
          "thumbnailBase64" to "",
          "status" to "UPLOADING",
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp()
        )
      ).await()

      for (chunkIndex in 0 until totalChunks) {
        val start = chunkIndex * CHUNK_RAW_BYTES
        val end = minOf(bytes.size, start + CHUNK_RAW_BYTES)
        val encoded = Base64.encodeToString(bytes.copyOfRange(start, end), Base64.NO_WRAP)
        assetRef.collection("chunks").document(chunkIndex.toString())
          .set(
            mapOf(
              "assetId" to assetId,
              "index" to chunkIndex,
              "data" to encoded
            )
          ).await()
      }

      assetRef.update(
        mapOf(
          "status" to "READY",
          "updatedAt" to FieldValue.serverTimestamp()
        )
      ).await()

      // Verify uploaded record actually exists and is marked READY before returning success
      val verifySnap = assetRef.get().await()
      if (!verifySnap.exists() || verifySnap.getString("status") != "READY") {
        return Result.failure(IllegalStateException("Cloud upload verification failed. Please retry."))
      }

      seedLocalMediaCache(assetId, ext, bytes)
      Result.success("livo-media://$assetId")
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Firestore chunked cloud upload failed: ${e.message}", e)
      Result.failure(
        IllegalStateException(
          "Upload failed: ${e.message ?: storageError ?: "Unable to persist asset to cloud storage."}"
        )
      )
    }
  }

  private fun pathOrHint(ext: String): String = "vip_assets.$ext"

  private fun seedLocalMediaCache(assetId: String, ext: String, bytes: ByteArray) {
    runCatching {
      val dir = File(context.cacheDir, "livo_media").apply { mkdirs() }
      val target = File(dir, "$assetId.$ext")
      FileOutputStream(target).use { it.write(bytes) }
    }
  }

  private fun extractAudioDurationSec(bytes: ByteArray, ext: String): Int {
    val tmp = File(context.cacheDir, "vip_aud_probe_${System.currentTimeMillis()}.$ext")
    return try {
      FileOutputStream(tmp).use { it.write(bytes) }
      val mmr = MediaMetadataRetriever()
      mmr.setDataSource(tmp.absolutePath)
      val ms = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
      runCatching { mmr.release() }
      if (ms > 0L) ((ms + 500L) / 1000L).toInt().coerceIn(1, 600) else 4
    } catch (_: Exception) {
      4
    } finally {
      runCatching { tmp.delete() }
    }
  }

  /**
   * Saves a single asset slot independently for [vipLevel] without touching any other VIP level.
   * Only commits the local cache after verifying cloud save when Firebase is active.
   */
  suspend fun saveSingleAsset(config: VipStudioAssetConfig): Result<VipStudioAssetConfig> = withContext(Dispatchers.IO) {
    val level = config.vipLevel.coerceIn(1, 7)
    val stamped = config.copy(updatedAt = System.currentTimeMillis())

    val db = firestoreOrNull()
    if (db != null) {
      runCatching {
        val payload = mapOf(
          "level" to level,
          "updatedAt" to stamped.updatedAt,
          "assets" to mapOf(stamped.type.key to stamped.toMap())
        )
        db.collection(COLLECTION).document("vip_$level").set(payload, SetOptions.merge()).await()
      }.onFailure { err ->
        return@withContext Result.failure(IllegalStateException("Cloud sync failed: ${err.message}"))
      }
    }

    val levelMap = assetsForLevel(level).toMutableMap()
    levelMap[stamped.type] = stamped
    persistCache(level, levelMap)
    _allAssets.value = _allAssets.value.toMutableMap().apply { put(level, levelMap) }
    Result.success(stamped)
  }

  suspend fun saveLevelAssets(level: Int, map: Map<VipStudioAssetType, VipStudioAssetConfig>): Result<Unit> =
    withContext(Dispatchers.IO) {
      val safeLevel = level.coerceIn(1, 7)
      val now = System.currentTimeMillis()
      val stampedMap = map.mapValues { (_, v) -> v.copy(vipLevel = safeLevel, updatedAt = now) }

      val db = firestoreOrNull()
      if (db != null) {
        runCatching {
          val payload = mapOf(
            "level" to safeLevel,
            "updatedAt" to now,
            "assets" to stampedMap.entries.associate { (k, v) -> k.key to v.toMap() }
          )
          db.collection(COLLECTION).document("vip_$safeLevel").set(payload, SetOptions.merge()).await()
        }.onFailure { err ->
          return@withContext Result.failure(IllegalStateException("Cloud sync failed: ${err.message}"))
        }
      }

      persistCache(safeLevel, stampedMap)
      _allAssets.value = _allAssets.value.toMutableMap().apply { put(safeLevel, stampedMap) }
      Result.success(Unit)
    }

  suspend fun resetLevelToDefault(level: Int): Result<Map<VipStudioAssetType, VipStudioAssetConfig>> =
    withContext(Dispatchers.IO) {
      val defaults = defaultMapForLevel(level.coerceIn(1, 7))
      saveLevelAssets(level, defaults).getOrElse { return@withContext Result.failure(it) }
      Result.success(defaults)
    }

  private fun resolveFileName(uri: Uri): String = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
      if (c.moveToFirst()) c.getString(0) else null
    }.orEmpty()
  }.getOrDefault("")
}
