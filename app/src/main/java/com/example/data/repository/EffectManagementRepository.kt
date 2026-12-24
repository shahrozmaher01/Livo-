package com.example.data.repository

import android.content.Context
import android.content.SharedPreferences
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.util.Log
import com.example.R
import com.example.data.model.*
import com.example.data.remote.cloud.FirestoreAuthManager
import com.example.data.remote.cloud.OperationType
import com.example.data.remote.cloud.handleFirestoreError
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Unified backend repository for Official Panel Gift Effects, Entry Effects metadata,
 * Audio Sound Library, VIP (0 = Normal, 1..7 = VIP 1..7) entry assignments, and
 * per-user Effect Audio preferences.
 *
 * Syncs in real time with Cloud Firestore and persists locally via SharedPreferences
 * so configurations survive app restarts, offline states, logouts, and updates.
 */
class EffectManagementRepository private constructor(
  private val appContext: Context
) {
  companion object {
    private const val TAG = "EffectMgmtRepo"
    private const val PREFS_GLOBAL = "livo_effect_management_global"
    private const val PREFS_USER_AUDIO_PREFIX = "livo_effect_user_audio_"
    const val MAX_AUDIO_BYTES = 15L * 1024L * 1024L
    const val MAX_ANIM_IMAGE_BYTES = 5L * 1024L * 1024L
    const val MAX_ANIM_VIDEO_BYTES = 12L * 1024L * 1024L
    private const val CHUNK_RAW_BYTES = 420 * 1024
    private const val MAX_CHUNKS = 45

    private val ALLOWED_AUDIO_EXTS = setOf("mp3", "wav", "aac", "m4a", "ogg", "flac", "opus")
    private val ALLOWED_ANIM_EXTS = setOf("mp4", "webm", "gif", "webp", "png", "jpg", "jpeg")

    @Volatile
    private var INSTANCE: EffectManagementRepository? = null

    fun get(context: Context): EffectManagementRepository {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: EffectManagementRepository(context.applicationContext).also { INSTANCE = it }
      }
    }

    fun isOfficialAuthorized(user: UserEntity?): Boolean {
      if (user == null) return false
      return user.role == UserRole.OFFICIAL ||
        user.role == UserRole.SUPER_ADMIN ||
        user.isSuperOfficialAdmin()
    }

    fun validateAudioFile(displayName: String, mimeType: String, byteSize: Long): String? {
      if (byteSize <= 0L) return "Selected audio file is empty."
      if (byteSize > MAX_AUDIO_BYTES) {
        val mb = String.format(java.util.Locale.US, "%.1f", byteSize / (1024.0 * 1024.0))
        return "Audio file must be 15 MB or smaller (selected $mb MB)."
      }
      val ext = displayName.substringAfterLast('.', "").lowercase()
      val mime = mimeType.lowercase()
      val valid = mime.startsWith("audio/") || ext in ALLOWED_AUDIO_EXTS
      if (!valid) {
        return "Unsupported audio format. Please pick MP3, WAV, AAC, M4A, OGG, or FLAC."
      }
      return null
    }

    fun validateAnimationFile(displayName: String, mimeType: String, byteSize: Long): String? {
      if (byteSize <= 0L) return "Selected animation file is empty."
      val ext = displayName.substringAfterLast('.', "").lowercase()
      val mime = mimeType.lowercase()
      val isVideo = mime.startsWith("video/") || ext in setOf("mp4", "webm")
      val isImage = mime.startsWith("image/") || ext in setOf("gif", "webp", "png", "jpg", "jpeg")
      if (!isVideo && !isImage && ext !in ALLOWED_ANIM_EXTS) {
        return "Unsupported animation format. Pick MP4, WebM, GIF, WebP, or PNG."
      }
      val limit = if (isVideo) MAX_ANIM_VIDEO_BYTES else MAX_ANIM_IMAGE_BYTES
      if (byteSize > limit) {
        val maxMb = limit / (1024 * 1024)
        return "Selected file exceeds $maxMb MB limit."
      }
      return null
    }
  }

  private val globalPrefs: SharedPreferences =
    appContext.getSharedPreferences(PREFS_GLOBAL, Context.MODE_PRIVATE)

  private val _audioLibrary = MutableStateFlow(loadAudioLibrary())
  val audioLibrary: StateFlow<List<AudioSoundLibraryItem>> = _audioLibrary.asStateFlow()

  private val _giftConfigs = MutableStateFlow(loadGiftConfigs())
  val giftConfigs: StateFlow<Map<String, GiftEffectConfig>> = _giftConfigs.asStateFlow()

  private val _entryMetas = MutableStateFlow(loadEntryMetas())
  val entryMetas: StateFlow<Map<String, EntryEffectConfigMeta>> = _entryMetas.asStateFlow()

  private val _vipAssignments = MutableStateFlow(loadVipAssignments())
  val vipAssignments: StateFlow<Map<Int, VipEntryEffectAssignment>> = _vipAssignments.asStateFlow()

  private val _userAudioSettings = MutableStateFlow(UserEffectAudioSettings())
  val userAudioSettings: StateFlow<UserEffectAudioSettings> = _userAudioSettings.asStateFlow()

  private val listenerLock = Any()
  private val cloudListeners = mutableListOf<ListenerRegistration>()
  private var userPrefsListener: ListenerRegistration? = null
  private var boundUid: String? = null

  private fun firestoreOrNull(): FirebaseFirestore? {
    if (!FirestoreAuthManager.isFirebaseInitialized(appContext)) return null
    val dbId = runCatching { appContext.getString(R.string.firestore_database_id).trim() }.getOrDefault("")
    val projId = runCatching { FirebaseApp.getInstance().options.projectId.orEmpty() }.getOrDefault("")
    val useDefault = dbId.isBlank() || dbId.equals("(default)", ignoreCase = true) ||
      (projId == "livo-d83b1" && dbId.startsWith("ai-studio-"))
    return runCatching {
      if (useDefault) FirebaseFirestore.getInstance() else FirebaseFirestore.getInstance(dbId)
    }.getOrNull()
  }

  private fun authUidOrNull(): String? =
    runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()

  fun bindAndStartSync(userId: String?) {
    val cleanUid = userId?.takeIf { it.isNotBlank() }
    if (cleanUid != null) {
      _userAudioSettings.value = loadUserAudioSettings(cleanUid)
    }
    if (boundUid == cleanUid && cloudListeners.isNotEmpty()) return
    boundUid = cleanUid

    val fs = firestoreOrNull() ?: return
    val authUid = authUidOrNull() ?: return

    synchronized(listenerLock) {
      cloudListeners.forEach { it.remove() }
      cloudListeners.clear()
      userPrefsListener?.remove()
      userPrefsListener = null

      cloudListeners += fs.collection("effect_audio_library")
        .addSnapshotListener { snap, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "effect_audio_library")
            return@addSnapshotListener
          }
          if (snap != null) {
            val list = snap.documents.mapNotNull { doc ->
              val d = doc.data ?: return@mapNotNull null
              AudioSoundLibraryItem(
                soundId = d["soundId"] as? String ?: doc.id,
                name = (d["name"] as? String).orEmpty(),
                description = (d["description"] as? String).orEmpty(),
                audioUrl = (d["audioUrl"] as? String).orEmpty(),
                mimeType = (d["mimeType"] as? String).orEmpty().ifBlank { "audio/mpeg" },
                fileExtension = (d["fileExtension"] as? String).orEmpty().ifBlank { "mp3" },
                fileSizeBytes = (d["fileSizeBytes"] as? Number)?.toLong() ?: 0L,
                durationMs = (d["durationMs"] as? Number)?.toLong() ?: 0L,
                defaultVolume = ((d["defaultVolume"] as? Number)?.toFloat() ?: 0.85f).coerceIn(0f, 1f),
                usageType = (d["usageType"] as? String).orEmpty().ifBlank { EffectAudioUsage.BOTH },
                isEnabled = d["isEnabled"] as? Boolean ?: true,
                createdBy = (d["createdBy"] as? String).orEmpty().ifBlank { "OFFICIAL" },
                updatedAt = (d["updatedAtMillis"] as? Number)?.toLong() ?: System.currentTimeMillis()
              )
            }.sortedByDescending { it.updatedAt }
            _audioLibrary.value = list
            persistAudioLibrary(list)
          }
        }

      cloudListeners += fs.collection("gift_effect_configs")
        .addSnapshotListener { snap, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "gift_effect_configs")
            return@addSnapshotListener
          }
          if (snap != null) {
            val map = snap.documents.mapNotNull { doc ->
              val d = doc.data ?: return@mapNotNull null
              val gid = (d["giftId"] as? String).orEmpty().ifBlank { doc.id }
              gid to GiftEffectConfig(
                giftId = gid,
                giftName = (d["giftName"] as? String).orEmpty(),
                iconEmoji = (d["iconEmoji"] as? String).orEmpty().ifBlank { "🎁" },
                animationUrl = (d["animationUrl"] as? String).orEmpty(),
                animationMimeType = (d["animationMimeType"] as? String).orEmpty(),
                animationEnabled = d["animationEnabled"] as? Boolean ?: true,
                durationSec = ((d["durationSec"] as? Number)?.toInt() ?: 3).coerceIn(1, 20),
                audioSoundId = (d["audioSoundId"] as? String).orEmpty(),
                audioUrl = (d["audioUrl"] as? String).orEmpty(),
                audioName = (d["audioName"] as? String).orEmpty(),
                audioEnabled = d["audioEnabled"] as? Boolean ?: true,
                volume = ((d["volume"] as? Number)?.toFloat() ?: 0.85f).coerceIn(0f, 1f),
                priority = ((d["priority"] as? Number)?.toInt() ?: 5).coerceIn(1, 10),
                updatedBy = (d["updatedBy"] as? String).orEmpty().ifBlank { "OFFICIAL" },
                updatedAt = (d["updatedAtMillis"] as? Number)?.toLong() ?: System.currentTimeMillis()
              )
            }.toMap()
            _giftConfigs.value = map
            persistGiftConfigs(map)
          }
        }

      cloudListeners += fs.collection("entry_effect_configs")
        .addSnapshotListener { snap, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "entry_effect_configs")
            return@addSnapshotListener
          }
          if (snap != null) {
            val map = snap.documents.mapNotNull { doc ->
              val d = doc.data ?: return@mapNotNull null
              val eid = (d["effectId"] as? String).orEmpty().ifBlank { doc.id }
              val rawVips = (d["targetVipLevels"] as? List<*>)
                ?.mapNotNull { (it as? Number)?.toInt() }
                ?.filter { it in 0..7 }
                .orEmpty()
              eid to EntryEffectConfigMeta(
                effectId = eid,
                animationEnabled = d["animationEnabled"] as? Boolean ?: true,
                audioSoundId = (d["audioSoundId"] as? String).orEmpty(),
                audioUrl = (d["audioUrl"] as? String).orEmpty(),
                audioName = (d["audioName"] as? String).orEmpty(),
                audioEnabled = d["audioEnabled"] as? Boolean ?: true,
                volume = ((d["volume"] as? Number)?.toFloat() ?: 0.85f).coerceIn(0f, 1f),
                priority = ((d["priority"] as? Number)?.toInt() ?: 5).coerceIn(1, 10),
                targetVipLevels = rawVips,
                updatedBy = (d["updatedBy"] as? String).orEmpty().ifBlank { "OFFICIAL" },
                updatedAt = (d["updatedAtMillis"] as? Number)?.toLong() ?: System.currentTimeMillis()
              )
            }.toMap()
            _entryMetas.value = map
            persistEntryMetas(map)
          }
        }

      cloudListeners += fs.collection("vip_entry_assignments")
        .addSnapshotListener { snap, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "vip_entry_assignments")
            return@addSnapshotListener
          }
          if (snap != null) {
            val map = snap.documents.mapNotNull { doc ->
              val d = doc.data ?: return@mapNotNull null
              val lvl = (d["vipLevel"] as? Number)?.toInt() ?: doc.id.toIntOrNull() ?: return@mapNotNull null
              if (lvl !in 0..7) return@mapNotNull null
              lvl to VipEntryEffectAssignment(
                vipLevel = lvl,
                effectId = (d["effectId"] as? String).orEmpty(),
                effectName = (d["effectName"] as? String).orEmpty(),
                isEnabled = d["isEnabled"] as? Boolean ?: true,
                updatedBy = (d["updatedBy"] as? String).orEmpty().ifBlank { "OFFICIAL" },
                updatedAt = (d["updatedAtMillis"] as? Number)?.toLong() ?: System.currentTimeMillis()
              )
            }.toMap()
            _vipAssignments.value = map
            persistVipAssignments(map)
          }
        }

      val targetUid = cleanUid ?: authUid
      userPrefsListener = fs.collection("users").document(targetUid)
        .collection("effect_audio_settings").document("prefs")
        .addSnapshotListener { doc, err ->
          if (err != null) {
            Log.w(TAG, "User audio settings listener: ${err.message}")
            return@addSnapshotListener
          }
          val d = doc?.data ?: return@addSnapshotListener
          val loaded = UserEffectAudioSettings(
            masterSoundEnabled = d["masterSoundEnabled"] as? Boolean ?: true,
            giftSoundEnabled = d["giftSoundEnabled"] as? Boolean ?: true,
            entrySoundEnabled = d["entrySoundEnabled"] as? Boolean ?: true,
            masterVolume = ((d["masterVolume"] as? Number)?.toFloat() ?: 1.0f).coerceIn(0f, 1f),
            giftVolume = ((d["giftVolume"] as? Number)?.toFloat() ?: 0.85f).coerceIn(0f, 1f),
            entryVolume = ((d["entryVolume"] as? Number)?.toFloat() ?: 0.85f).coerceIn(0f, 1f),
            updatedAt = (d["updatedAtMillis"] as? Number)?.toLong() ?: System.currentTimeMillis()
          )
          _userAudioSettings.value = loaded
          persistUserAudioSettings(targetUid, loaded)
        }
    }
  }

  fun stopListeners() {
    synchronized(listenerLock) {
      cloudListeners.forEach { it.remove() }
      cloudListeners.clear()
      userPrefsListener?.remove()
      userPrefsListener = null
      boundUid = null
    }
  }

  // =========================================================================
  // USER EFFECT AUDIO SETTINGS (Persists across logout/login/restart)
  // =========================================================================
  fun getUserAudioSettingsFor(userId: String?): UserEffectAudioSettings {
    if (userId.isNullOrBlank()) return _userAudioSettings.value
    return loadUserAudioSettings(userId)
  }

  suspend fun saveUserAudioSettings(
    userId: String,
    settings: UserEffectAudioSettings
  ): Result<UserEffectAudioSettings> = withContext(Dispatchers.IO) {
    val cleanUid = userId.trim()
    if (cleanUid.isBlank()) return@withContext Result.failure(IllegalArgumentException("User ID required."))
    val normalized = settings.copy(
      masterVolume = settings.masterVolume.coerceIn(0f, 1f),
      giftVolume = settings.giftVolume.coerceIn(0f, 1f),
      entryVolume = settings.entryVolume.coerceIn(0f, 1f),
      updatedAt = System.currentTimeMillis()
    )
    _userAudioSettings.value = normalized
    persistUserAudioSettings(cleanUid, normalized)

    val fs = firestoreOrNull()
    val authUid = authUidOrNull()
    if (fs != null && !authUid.isNullOrBlank()) {
      try {
        fs.collection("users").document(authUid)
          .collection("effect_audio_settings").document("prefs")
          .set(
            mapOf(
              "userId" to authUid,
              "masterSoundEnabled" to normalized.masterSoundEnabled,
              "giftSoundEnabled" to normalized.giftSoundEnabled,
              "entrySoundEnabled" to normalized.entrySoundEnabled,
              "masterVolume" to normalized.masterVolume.toDouble(),
              "giftVolume" to normalized.giftVolume.toDouble(),
              "entryVolume" to normalized.entryVolume.toDouble(),
              "updatedAtMillis" to normalized.updatedAt,
              "updatedAt" to FieldValue.serverTimestamp()
            )
          ).await()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.w(TAG, "Cloud saveUserAudioSettings fallback to local: ${e.message}")
      }
    }
    Result.success(normalized)
  }

  // =========================================================================
  // AUDIO SOUND LIBRARY (Upload, Replace, Rename, Volume, Toggle, Delete)
  // =========================================================================
  suspend fun uploadAudioToCloud(
    context: Context,
    actor: UserEntity?,
    uri: Uri,
    name: String,
    description: String = "",
    usageType: String = EffectAudioUsage.BOTH,
    defaultVolume: Float = 0.85f
  ): Result<AudioSoundLibraryItem> = withContext(Dispatchers.IO) {
    if (!isOfficialAuthorized(actor)) {
      return@withContext Result.failure(SecurityException("Only Official Panel administrators can upload audio."))
    }
    val inspected = inspectAndCopyUri(context, uri, isAudio = true)
      .getOrElse { return@withContext Result.failure(it) }
    val (tempFile, displayName, mimeType, durationMs) = inspected

    val err = validateAudioFile(displayName, mimeType, tempFile.length())
    if (err != null) {
      tempFile.delete()
      return@withContext Result.failure(IllegalArgumentException(err))
    }

    val ext = displayName.substringAfterLast('.', "").lowercase().take(6)
      .takeIf { it in ALLOWED_AUDIO_EXTS }
      ?: when {
        mimeType.contains("wav") -> "wav"
        mimeType.contains("aac") -> "aac"
        mimeType.contains("m4a") || mimeType.contains("mp4") -> "m4a"
        mimeType.contains("ogg") -> "ogg"
        mimeType.contains("flac") -> "flac"
        else -> "mp3"
      }

    val soundId = "snd_${UUID.randomUUID().toString().replace("-", "").take(12)}"
    val persistentUrl = uploadBinaryToPermanentCloud(tempFile, "effect_audio", soundId, ext, mimeType, "AUDIO")
      .getOrElse {
        tempFile.delete()
        return@withContext Result.failure(it)
      }
    tempFile.delete()

    val item = AudioSoundLibraryItem(
      soundId = soundId,
      name = name.trim().ifBlank { displayName.substringBeforeLast('.').ifBlank { "Custom Audio" } },
      description = description.trim(),
      audioUrl = persistentUrl,
      mimeType = mimeType,
      fileExtension = ext,
      fileSizeBytes = inspected.byteSize,
      durationMs = durationMs,
      defaultVolume = defaultVolume.coerceIn(0f, 1f),
      usageType = usageType.takeIf { it in EffectAudioUsage.ALL } ?: EffectAudioUsage.BOTH,
      isEnabled = true,
      createdBy = actor?.nickname?.ifBlank { actor.id } ?: "OFFICIAL",
      updatedAt = System.currentTimeMillis()
    )
    saveAudioLibraryItem(actor, item)
  }

  suspend fun replaceAudioFile(
    context: Context,
    actor: UserEntity?,
    soundId: String,
    uri: Uri
  ): Result<AudioSoundLibraryItem> = withContext(Dispatchers.IO) {
    if (!isOfficialAuthorized(actor)) {
      return@withContext Result.failure(SecurityException("Only Official Panel administrators can replace audio."))
    }
    val existing = _audioLibrary.value.firstOrNull { it.soundId == soundId }
      ?: return@withContext Result.failure(IllegalArgumentException("Audio item not found."))

    val inspected = inspectAndCopyUri(context, uri, isAudio = true)
      .getOrElse { return@withContext Result.failure(it) }
    val (tempFile, displayName, mimeType, durationMs) = inspected

    val err = validateAudioFile(displayName, mimeType, tempFile.length())
    if (err != null) {
      tempFile.delete()
      return@withContext Result.failure(IllegalArgumentException(err))
    }

    val ext = displayName.substringAfterLast('.', "").lowercase().take(6)
      .takeIf { it in ALLOWED_AUDIO_EXTS } ?: "mp3"
    val assetKey = "${soundId}_${System.currentTimeMillis().toString().takeLast(5)}"
    val persistentUrl = uploadBinaryToPermanentCloud(tempFile, "effect_audio", assetKey, ext, mimeType, "AUDIO")
      .getOrElse {
        tempFile.delete()
        return@withContext Result.failure(it)
      }
    tempFile.delete()

    val updated = existing.copy(
      audioUrl = persistentUrl,
      mimeType = mimeType,
      fileExtension = ext,
      fileSizeBytes = inspected.byteSize,
      durationMs = durationMs,
      updatedAt = System.currentTimeMillis()
    )
    val saved = saveAudioLibraryItem(actor, updated).getOrElse { return@withContext Result.failure(it) }

    // Propagate new audio URL to every connected Gift & Entry effect automatically
    _giftConfigs.value.values.filter { it.audioSoundId == soundId }.forEach { cfg ->
      saveGiftEffectConfig(actor, cfg.copy(audioUrl = saved.audioUrl, updatedAt = System.currentTimeMillis()))
    }
    _entryMetas.value.values.filter { it.audioSoundId == soundId }.forEach { meta ->
      saveEntryEffectMeta(actor, meta.copy(audioUrl = saved.audioUrl, updatedAt = System.currentTimeMillis()))
    }
    Result.success(saved)
  }

  suspend fun saveAudioLibraryItem(
    actor: UserEntity?,
    item: AudioSoundLibraryItem
  ): Result<AudioSoundLibraryItem> = withContext(Dispatchers.IO) {
    if (!isOfficialAuthorized(actor)) {
      return@withContext Result.failure(SecurityException("Official Panel permission required."))
    }
    val updated = item.copy(
      name = item.name.trim().ifBlank { "Effect Audio" }.take(80),
      description = item.description.trim().take(240),
      defaultVolume = item.defaultVolume.coerceIn(0f, 1f),
      updatedAt = System.currentTimeMillis()
    )
    val next = (listOf(updated) + _audioLibrary.value.filterNot { it.soundId == updated.soundId })
      .sortedByDescending { it.updatedAt }
    _audioLibrary.value = next
    persistAudioLibrary(next)

    val fs = firestoreOrNull()
    if (fs != null && authUidOrNull() != null) {
      try {
        fs.collection("effect_audio_library").document(updated.soundId)
          .set(
            mapOf(
              "soundId" to updated.soundId,
              "name" to updated.name,
              "description" to updated.description,
              "audioUrl" to updated.audioUrl.take(2048),
              "mimeType" to updated.mimeType.take(64),
              "fileExtension" to updated.fileExtension.take(10),
              "fileSizeBytes" to updated.fileSizeBytes,
              "durationMs" to updated.durationMs,
              "defaultVolume" to updated.defaultVolume.toDouble(),
              "usageType" to updated.usageType,
              "isEnabled" to updated.isEnabled,
              "createdBy" to updated.createdBy.take(80),
              "updatedAtMillis" to updated.updatedAt,
              "updatedAt" to FieldValue.serverTimestamp()
            )
          ).await()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "effect_audio_library/${updated.soundId}")
      }
    }
    Result.success(updated)
  }

  suspend fun deleteAudioLibraryItem(
    actor: UserEntity?,
    soundId: String
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isOfficialAuthorized(actor)) {
      return@withContext Result.failure(SecurityException("Official Panel permission required."))
    }
    val next = _audioLibrary.value.filterNot { it.soundId == soundId }
    _audioLibrary.value = next
    persistAudioLibrary(next)

    val fs = firestoreOrNull()
    if (fs != null && authUidOrNull() != null) {
      runCatching {
        fs.collection("effect_audio_library").document(soundId).delete().await()
      }.onFailure {
        handleFirestoreError(it, OperationType.DELETE, "effect_audio_library/$soundId")
      }
    }
    Result.success(Unit)
  }

  // =========================================================================
  // EFFECT ANIMATION CLOUD UPLOAD (MP4 / WebM / GIF / WebP / PNG)
  // =========================================================================
  suspend fun uploadEffectAnimationToCloud(
    context: Context,
    actor: UserEntity?,
    uri: Uri,
    folder: String
  ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
    if (!isOfficialAuthorized(actor)) {
      return@withContext Result.failure(SecurityException("Only Official Panel administrators can upload animations."))
    }
    val inspected = inspectAndCopyUri(context, uri, isAudio = false)
      .getOrElse { return@withContext Result.failure(it) }
    val (tempFile, displayName, mimeType, _) = inspected
    val err = validateAnimationFile(displayName, mimeType, tempFile.length())
    if (err != null) {
      tempFile.delete()
      return@withContext Result.failure(IllegalArgumentException(err))
    }
    val ext = displayName.substringAfterLast('.', "").lowercase().take(6)
      .takeIf { it in ALLOWED_ANIM_EXTS }
      ?: when {
        mimeType.contains("mp4") -> "mp4"
        mimeType.contains("webm") -> "webm"
        mimeType.contains("gif") -> "gif"
        mimeType.contains("webp") -> "webp"
        else -> "png"
      }
    val mediaType = if (mimeType.startsWith("video/") || ext in setOf("mp4", "webm")) "VIDEO" else "IMAGE"
    val assetId = "fx_${UUID.randomUUID().toString().replace("-", "").take(12)}"
    val url = uploadBinaryToPermanentCloud(tempFile, folder, assetId, ext, mimeType, mediaType)
      .getOrElse {
        tempFile.delete()
        return@withContext Result.failure(it)
      }
    tempFile.delete()
    Result.success(url to mimeType)
  }

  // =========================================================================
  // GIFT EFFECT CONFIGS
  // =========================================================================
  suspend fun saveGiftEffectConfig(
    actor: UserEntity?,
    config: GiftEffectConfig
  ): Result<GiftEffectConfig> = withContext(Dispatchers.IO) {
    if (!isOfficialAuthorized(actor)) {
      return@withContext Result.failure(SecurityException("Official Panel permission required."))
    }
    val cleanId = config.giftId.trim()
    if (cleanId.isBlank()) return@withContext Result.failure(IllegalArgumentException("Gift ID is required."))
    val normalized = config.copy(
      giftId = cleanId,
      durationSec = config.durationSec.coerceIn(1, 20),
      volume = config.volume.coerceIn(0f, 1f),
      priority = config.priority.coerceIn(1, 10),
      updatedBy = actor?.nickname?.ifBlank { actor.id } ?: "OFFICIAL",
      updatedAt = System.currentTimeMillis()
    )
    val next = _giftConfigs.value + (cleanId to normalized)
    _giftConfigs.value = next
    persistGiftConfigs(next)

    val fs = firestoreOrNull()
    if (fs != null && authUidOrNull() != null) {
      try {
        fs.collection("gift_effect_configs").document(cleanId)
          .set(
            mapOf(
              "giftId" to normalized.giftId,
              "giftName" to normalized.giftName.take(80),
              "iconEmoji" to normalized.iconEmoji.take(16),
              "animationUrl" to normalized.animationUrl.take(2048),
              "animationMimeType" to normalized.animationMimeType.take(64),
              "animationEnabled" to normalized.animationEnabled,
              "durationSec" to normalized.durationSec,
              "audioSoundId" to normalized.audioSoundId.take(128),
              "audioUrl" to normalized.audioUrl.take(2048),
              "audioName" to normalized.audioName.take(80),
              "audioEnabled" to normalized.audioEnabled,
              "volume" to normalized.volume.toDouble(),
              "priority" to normalized.priority,
              "updatedBy" to normalized.updatedBy.take(80),
              "updatedAtMillis" to normalized.updatedAt,
              "updatedAt" to FieldValue.serverTimestamp()
            )
          ).await()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "gift_effect_configs/$cleanId")
      }
    }
    Result.success(normalized)
  }

  suspend fun deleteGiftEffectConfig(
    actor: UserEntity?,
    giftId: String
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isOfficialAuthorized(actor)) {
      return@withContext Result.failure(SecurityException("Official Panel permission required."))
    }
    val next = _giftConfigs.value - giftId
    _giftConfigs.value = next
    persistGiftConfigs(next)

    val fs = firestoreOrNull()
    if (fs != null && authUidOrNull() != null) {
      runCatching {
        fs.collection("gift_effect_configs").document(giftId).delete().await()
      }.onFailure {
        handleFirestoreError(it, OperationType.DELETE, "gift_effect_configs/$giftId")
      }
    }
    Result.success(Unit)
  }

  // =========================================================================
  // ENTRY EFFECT META & VIP 0–7 ASSIGNMENTS
  // =========================================================================
  suspend fun saveEntryEffectMeta(
    actor: UserEntity?,
    meta: EntryEffectConfigMeta
  ): Result<EntryEffectConfigMeta> = withContext(Dispatchers.IO) {
    if (!isOfficialAuthorized(actor)) {
      return@withContext Result.failure(SecurityException("Official Panel permission required."))
    }
    val cleanId = meta.effectId.trim()
    if (cleanId.isBlank()) return@withContext Result.failure(IllegalArgumentException("Effect ID is required."))
    val normalized = meta.copy(
      effectId = cleanId,
      volume = meta.volume.coerceIn(0f, 1f),
      priority = meta.priority.coerceIn(1, 10),
      targetVipLevels = meta.targetVipLevels.filter { it in 0..7 }.distinct().sorted(),
      updatedBy = actor?.nickname?.ifBlank { actor.id } ?: "OFFICIAL",
      updatedAt = System.currentTimeMillis()
    )
    val next = _entryMetas.value + (cleanId to normalized)
    _entryMetas.value = next
    persistEntryMetas(next)

    val fs = firestoreOrNull()
    if (fs != null && authUidOrNull() != null) {
      try {
        fs.collection("entry_effect_configs").document(cleanId)
          .set(
            mapOf(
              "effectId" to normalized.effectId,
              "animationEnabled" to normalized.animationEnabled,
              "audioSoundId" to normalized.audioSoundId.take(128),
              "audioUrl" to normalized.audioUrl.take(2048),
              "audioName" to normalized.audioName.take(80),
              "audioEnabled" to normalized.audioEnabled,
              "volume" to normalized.volume.toDouble(),
              "priority" to normalized.priority,
              "targetVipLevels" to normalized.targetVipLevels,
              "updatedBy" to normalized.updatedBy.take(80),
              "updatedAtMillis" to normalized.updatedAt,
              "updatedAt" to FieldValue.serverTimestamp()
            )
          ).await()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "entry_effect_configs/$cleanId")
      }
    }
    Result.success(normalized)
  }

  suspend fun assignEntryEffectToVipTier(
    actor: UserEntity?,
    vipLevel: Int,
    effectId: String,
    effectName: String,
    isEnabled: Boolean = true
  ): Result<VipEntryEffectAssignment> = withContext(Dispatchers.IO) {
    if (!isOfficialAuthorized(actor)) {
      return@withContext Result.failure(SecurityException("Official Panel permission required."))
    }
    val safeVip = vipLevel.coerceIn(0, 7)
    val assignment = VipEntryEffectAssignment(
      vipLevel = safeVip,
      effectId = effectId.trim(),
      effectName = effectName.trim(),
      isEnabled = isEnabled && effectId.isNotBlank(),
      updatedBy = actor?.nickname?.ifBlank { actor.id } ?: "OFFICIAL",
      updatedAt = System.currentTimeMillis()
    )
    val next = _vipAssignments.value + (safeVip to assignment)
    _vipAssignments.value = next
    persistVipAssignments(next)

    val fs = firestoreOrNull()
    if (fs != null && authUidOrNull() != null) {
      try {
        fs.collection("vip_entry_assignments").document(safeVip.toString())
          .set(
            mapOf(
              "vipLevel" to assignment.vipLevel,
              "effectId" to assignment.effectId.take(128),
              "effectName" to assignment.effectName.take(100),
              "isEnabled" to assignment.isEnabled,
              "updatedBy" to assignment.updatedBy.take(80),
              "updatedAtMillis" to assignment.updatedAt,
              "updatedAt" to FieldValue.serverTimestamp()
            )
          ).await()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "vip_entry_assignments/$safeVip")
      }
    }
    Result.success(assignment)
  }

  fun resolveGiftEffectFor(giftId: String): GiftEffectConfig? = _giftConfigs.value[giftId]

  fun resolveEntryMetaFor(effectId: String): EntryEffectConfigMeta? = _entryMetas.value[effectId]

  fun resolveVipAssignedEntryEffectId(vipLevel: Int): String? {
    val exact = _vipAssignments.value[vipLevel.coerceIn(0, 7)]
    return exact?.takeIf { it.isEnabled && it.effectId.isNotBlank() }?.effectId
  }

  // =========================================================================
  // CLOUD BINARY UPLOAD (Firebase Storage -> Persistent Chunked Firestore Fallback)
  // =========================================================================
  private suspend fun uploadBinaryToPermanentCloud(
    file: File,
    folder: String,
    assetId: String,
    ext: String,
    mimeType: String,
    mediaType: String
  ): Result<String> {
    val uid = authUidOrNull()
    // 1. Save a permanent local copy in filesDir so admin preview works immediately
    val localStoreDir = File(appContext.filesDir, "effect_assets_cache").apply { mkdirs() }
    val localCopy = File(localStoreDir, "$assetId.$ext")
    runCatching { file.copyTo(localCopy, overwrite = true) }

    if (uid.isNullOrBlank() || !FirestoreAuthManager.isFirebaseInitialized(appContext)) {
      return Result.success(Uri.fromFile(localCopy).toString())
    }

    // 2. Try Firebase Storage first (best for streaming audio/video across all devices)
    val storageResult = runCatching {
      val path = "$folder/$uid/${assetId}.$ext"
      val ref = FirebaseStorage.getInstance().reference.child(path)
      val metadata = StorageMetadata.Builder().setContentType(mimeType).build()
      ref.putBytes(file.readBytes(), metadata).await()
      ref.downloadUrl.await().toString()
    }.getOrNull()
    if (!storageResult.isNullOrBlank()) {
      return Result.success(storageResult)
    }

    // 3. Fallback: Persistent chunked cloud storage via Firestore `media_assets/{assetId}/chunks/{i}`
    val fs = firestoreOrNull() ?: return Result.success(Uri.fromFile(localCopy).toString())
    return try {
      val bytes = file.readBytes()
      val totalChunks = ((bytes.size + CHUNK_RAW_BYTES - 1) / CHUNK_RAW_BYTES).coerceAtLeast(1)
      if (totalChunks > MAX_CHUNKS) {
        return Result.failure(IllegalArgumentException("File too large for cloud chunk upload ($totalChunks/$MAX_CHUNKS chunks)."))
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
          "durationSec" to 0,
          "thumbnailBase64" to "",
          "status" to "UPLOADING",
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp()
        )
      ).await()

      for (chunkIndex in 0 until totalChunks) {
        val start = chunkIndex * CHUNK_RAW_BYTES
        val end = minOf(bytes.size, start + CHUNK_RAW_BYTES)
        val slice = bytes.copyOfRange(start, end)
        val encoded = Base64.encodeToString(slice, Base64.NO_WRAP)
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

      // Seed local LivoCloudMediaManager cache directory too
      val cacheDir = File(appContext.cacheDir, "livo_media").apply { mkdirs() }
      runCatching { file.copyTo(File(cacheDir, "$assetId.$ext"), overwrite = true) }

      Result.success("livo-media://$assetId")
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(TAG, "Cloud chunk upload failed, falling back to local copy: ${e.message}")
      Result.success(Uri.fromFile(localCopy).toString())
    }
  }

  private data class CopiedMediaInfo(
    val file: File,
    val displayName: String,
    val mimeType: String,
    val durationMs: Long,
    val byteSize: Long
  )

  private fun inspectAndCopyUri(context: Context, uri: Uri, isAudio: Boolean): Result<CopiedMediaInfo> {
    return try {
      val resolver = context.contentResolver
      var displayName = if (isAudio) "audio_${System.currentTimeMillis()}.mp3" else "effect_${System.currentTimeMillis()}.mp4"
      resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
          val n = c.getString(0)
          if (!n.isNullOrBlank()) displayName = n
        }
      }
      var mimeType = resolver.getType(uri).orEmpty().lowercase()
      if (mimeType.isBlank()) {
        mimeType = if (isAudio) "audio/mpeg" else "video/mp4"
      }
      val tempDir = File(context.cacheDir, "effect_upload_tmp").apply { mkdirs() }
      val tempFile = File(tempDir, "tmp_${UUID.randomUUID().toString().take(8)}")
      val input = resolver.openInputStream(uri)
        ?: return Result.failure(IllegalStateException("Unable to open selected file."))
      var total = 0L
      input.use { stream ->
        FileOutputStream(tempFile).use { out ->
          val buf = ByteArray(16 * 1024)
          while (true) {
            val read = stream.read(buf)
            if (read <= 0) break
            total += read
            out.write(buf, 0, read)
          }
        }
      }
      var durationMs = 0L
      if (isAudio || mimeType.startsWith("video/")) {
        val retriever = MediaMetadataRetriever()
        runCatching {
          retriever.setDataSource(tempFile.absolutePath)
          durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        }
        runCatching { retriever.release() }
      }
      Result.success(CopiedMediaInfo(tempFile, displayName, mimeType, durationMs, total))
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  // =========================================================================
  // LOCAL PERSISTENCE (SharedPreferences JSON)
  // =========================================================================
  private fun persistAudioLibrary(list: List<AudioSoundLibraryItem>) {
    val arr = JSONArray()
    list.forEach { s ->
      arr.put(JSONObject().apply {
        put("soundId", s.soundId)
        put("name", s.name)
        put("description", s.description)
        put("audioUrl", s.audioUrl)
        put("mimeType", s.mimeType)
        put("fileExtension", s.fileExtension)
        put("fileSizeBytes", s.fileSizeBytes)
        put("durationMs", s.durationMs)
        put("defaultVolume", s.defaultVolume.toDouble())
        put("usageType", s.usageType)
        put("isEnabled", s.isEnabled)
        put("createdBy", s.createdBy)
        put("updatedAt", s.updatedAt)
      })
    }
    globalPrefs.edit().putString("audio_library", arr.toString()).apply()
  }

  private fun loadAudioLibrary(): List<AudioSoundLibraryItem> = runCatching {
    val arr = JSONArray(globalPrefs.getString("audio_library", "[]").orEmpty())
    List(arr.length()) { i ->
      val o = arr.getJSONObject(i)
      AudioSoundLibraryItem(
        soundId = o.optString("soundId"),
        name = o.optString("name"),
        description = o.optString("description"),
        audioUrl = o.optString("audioUrl"),
        mimeType = o.optString("mimeType", "audio/mpeg"),
        fileExtension = o.optString("fileExtension", "mp3"),
        fileSizeBytes = o.optLong("fileSizeBytes"),
        durationMs = o.optLong("durationMs"),
        defaultVolume = o.optDouble("defaultVolume", 0.85).toFloat().coerceIn(0f, 1f),
        usageType = o.optString("usageType", EffectAudioUsage.BOTH),
        isEnabled = o.optBoolean("isEnabled", true),
        createdBy = o.optString("createdBy", "OFFICIAL"),
        updatedAt = o.optLong("updatedAt")
      )
    }
  }.getOrDefault(emptyList())

  private fun persistGiftConfigs(map: Map<String, GiftEffectConfig>) {
    val arr = JSONArray()
    map.values.forEach { g ->
      arr.put(JSONObject().apply {
        put("giftId", g.giftId)
        put("giftName", g.giftName)
        put("iconEmoji", g.iconEmoji)
        put("animationUrl", g.animationUrl)
        put("animationMimeType", g.animationMimeType)
        put("animationEnabled", g.animationEnabled)
        put("durationSec", g.durationSec)
        put("audioSoundId", g.audioSoundId)
        put("audioUrl", g.audioUrl)
        put("audioName", g.audioName)
        put("audioEnabled", g.audioEnabled)
        put("volume", g.volume.toDouble())
        put("priority", g.priority)
        put("updatedBy", g.updatedBy)
        put("updatedAt", g.updatedAt)
      })
    }
    globalPrefs.edit().putString("gift_configs", arr.toString()).apply()
  }

  private fun loadGiftConfigs(): Map<String, GiftEffectConfig> = runCatching {
    val arr = JSONArray(globalPrefs.getString("gift_configs", "[]").orEmpty())
    val out = mutableMapOf<String, GiftEffectConfig>()
    for (i in 0 until arr.length()) {
      val o = arr.getJSONObject(i)
      val id = o.optString("giftId")
      if (id.isNotBlank()) {
        out[id] = GiftEffectConfig(
          giftId = id,
          giftName = o.optString("giftName"),
          iconEmoji = o.optString("iconEmoji", "🎁"),
          animationUrl = o.optString("animationUrl"),
          animationMimeType = o.optString("animationMimeType"),
          animationEnabled = o.optBoolean("animationEnabled", true),
          durationSec = o.optInt("durationSec", 3),
          audioSoundId = o.optString("audioSoundId"),
          audioUrl = o.optString("audioUrl"),
          audioName = o.optString("audioName"),
          audioEnabled = o.optBoolean("audioEnabled", true),
          volume = o.optDouble("volume", 0.85).toFloat().coerceIn(0f, 1f),
          priority = o.optInt("priority", 5),
          updatedBy = o.optString("updatedBy", "OFFICIAL"),
          updatedAt = o.optLong("updatedAt")
        )
      }
    }
    out
  }.getOrDefault(emptyMap())

  private fun persistEntryMetas(map: Map<String, EntryEffectConfigMeta>) {
    val arr = JSONArray()
    map.values.forEach { m ->
      arr.put(JSONObject().apply {
        put("effectId", m.effectId)
        put("animationEnabled", m.animationEnabled)
        put("audioSoundId", m.audioSoundId)
        put("audioUrl", m.audioUrl)
        put("audioName", m.audioName)
        put("audioEnabled", m.audioEnabled)
        put("volume", m.volume.toDouble())
        put("priority", m.priority)
        put("targetVipLevels", JSONArray(m.targetVipLevels))
        put("updatedBy", m.updatedBy)
        put("updatedAt", m.updatedAt)
      })
    }
    globalPrefs.edit().putString("entry_metas", arr.toString()).apply()
  }

  private fun loadEntryMetas(): Map<String, EntryEffectConfigMeta> = runCatching {
    val arr = JSONArray(globalPrefs.getString("entry_metas", "[]").orEmpty())
    val out = mutableMapOf<String, EntryEffectConfigMeta>()
    for (i in 0 until arr.length()) {
      val o = arr.getJSONObject(i)
      val id = o.optString("effectId")
      val vArr = o.optJSONArray("targetVipLevels")
      val vips = if (vArr != null) List(vArr.length()) { vArr.optInt(it) }.filter { it in 0..7 } else emptyList()
      if (id.isNotBlank()) {
        out[id] = EntryEffectConfigMeta(
          effectId = id,
          animationEnabled = o.optBoolean("animationEnabled", true),
          audioSoundId = o.optString("audioSoundId"),
          audioUrl = o.optString("audioUrl"),
          audioName = o.optString("audioName"),
          audioEnabled = o.optBoolean("audioEnabled", true),
          volume = o.optDouble("volume", 0.85).toFloat().coerceIn(0f, 1f),
          priority = o.optInt("priority", 5),
          targetVipLevels = vips,
          updatedBy = o.optString("updatedBy", "OFFICIAL"),
          updatedAt = o.optLong("updatedAt")
        )
      }
    }
    out
  }.getOrDefault(emptyMap())

  private fun persistVipAssignments(map: Map<Int, VipEntryEffectAssignment>) {
    val arr = JSONArray()
    map.values.forEach { v ->
      arr.put(JSONObject().apply {
        put("vipLevel", v.vipLevel)
        put("effectId", v.effectId)
        put("effectName", v.effectName)
        put("isEnabled", v.isEnabled)
        put("updatedBy", v.updatedBy)
        put("updatedAt", v.updatedAt)
      })
    }
    globalPrefs.edit().putString("vip_assignments", arr.toString()).apply()
  }

  private fun loadVipAssignments(): Map<Int, VipEntryEffectAssignment> = runCatching {
    val arr = JSONArray(globalPrefs.getString("vip_assignments", "[]").orEmpty())
    val out = mutableMapOf<Int, VipEntryEffectAssignment>()
    for (i in 0 until arr.length()) {
      val o = arr.getJSONObject(i)
      val lvl = o.optInt("vipLevel", -1)
      if (lvl in 0..7) {
        out[lvl] = VipEntryEffectAssignment(
          vipLevel = lvl,
          effectId = o.optString("effectId"),
          effectName = o.optString("effectName"),
          isEnabled = o.optBoolean("isEnabled", true),
          updatedBy = o.optString("updatedBy", "OFFICIAL"),
          updatedAt = o.optLong("updatedAt")
        )
      }
    }
    out
  }.getOrDefault(emptyMap())

  private fun userPrefs(uid: String): SharedPreferences =
    appContext.getSharedPreferences("${PREFS_USER_AUDIO_PREFIX}${uid.ifBlank { "guest" }}", Context.MODE_PRIVATE)

  private fun persistUserAudioSettings(uid: String, s: UserEffectAudioSettings) {
    userPrefs(uid).edit()
      .putBoolean("masterSoundEnabled", s.masterSoundEnabled)
      .putBoolean("giftSoundEnabled", s.giftSoundEnabled)
      .putBoolean("entrySoundEnabled", s.entrySoundEnabled)
      .putFloat("masterVolume", s.masterVolume)
      .putFloat("giftVolume", s.giftVolume)
      .putFloat("entryVolume", s.entryVolume)
      .putLong("updatedAt", s.updatedAt)
      .apply()
  }

  private fun loadUserAudioSettings(uid: String): UserEffectAudioSettings {
    val p = userPrefs(uid)
    return UserEffectAudioSettings(
      masterSoundEnabled = p.getBoolean("masterSoundEnabled", true),
      giftSoundEnabled = p.getBoolean("giftSoundEnabled", true),
      entrySoundEnabled = p.getBoolean("entrySoundEnabled", true),
      masterVolume = p.getFloat("masterVolume", 1.0f).coerceIn(0f, 1f),
      giftVolume = p.getFloat("giftVolume", 0.85f).coerceIn(0f, 1f),
      entryVolume = p.getFloat("entryVolume", 0.85f).coerceIn(0f, 1f),
      updatedAt = p.getLong("updatedAt", 0L)
    )
  }
}
