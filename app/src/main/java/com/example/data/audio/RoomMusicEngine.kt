package com.example.data.audio

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Log
import com.example.data.local.LivoDatabase
import com.example.data.model.RoomEntity
import com.example.data.model.RoomMusicStateEntity
import com.example.data.model.RoomMusicTrackEntity
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.data.remote.cloud.LivoCloudMediaManager
import com.example.data.remote.cloud.LivoCloudWriters
import com.example.data.remote.cloud.syncRoomMusicState
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.abs

class RoomMusicEngine(
  private val context: Context,
  private val database: LivoDatabase,
  private val getCurrentUser: () -> UserEntity?,
  private val cloudWriters: () -> LivoCloudWriters? = { null },
  private val voiceEngine: VoiceEngine? = null
) {
  companion object {
    private const val TAG = "RoomMusicEngine"
    private const val DRIFT_TOLERANCE_MS = 1800L
    private const val MAX_LOCAL_AUDIO_BYTES = 25L * 1024L * 1024L
    private const val MAX_CLOUD_UPLOAD_BYTES = 20L * 1024L * 1024L
  }

  private val dao = database.roomMusicDao()
  private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  private val engineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

  private val _localVolume = MutableStateFlow(0.92f)
  val localVolume: StateFlow<Float> = _localVolume.asStateFlow()

  private val _currentPositionMs = MutableStateFlow(0L)
  val currentPositionMs: StateFlow<Long> = _currentPositionMs.asStateFlow()

  private val _isBuffering = MutableStateFlow(false)
  val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

  private val _playbackError = MutableStateFlow<String?>(null)
  val playbackError: StateFlow<String?> = _playbackError.asStateFlow()

  private val _activeRoomId = MutableStateFlow<String?>(null)
  val activeRoomId: StateFlow<String?> = _activeRoomId.asStateFlow()

  private var stateObserverJob: Job? = null
  private var tickerJob: Job? = null
  private var voiceVolumeJob: Job? = null

  private val playerLock = Any()
  private var mediaPlayer: MediaPlayer? = null
  private var preparedAudioUrl: String = ""
  private var isPlayerPrepared: Boolean = false
  private var isPlayerPreparing: Boolean = false
  private var latestSyncedState: RoomMusicStateEntity? = null
  private var audioFocusRequest: AudioFocusRequest? = null
  @Volatile private var allowPlaybackSessionRoomId: String? = null
  private val _isSessionPlaybackAllowed = MutableStateFlow(false)
  val isSessionPlaybackAllowed: StateFlow<Boolean> = _isSessionPlaybackAllowed.asStateFlow()

  fun observeCatalog(): Flow<List<RoomMusicTrackEntity>> = dao.observeCatalog()

  fun observeRoomMusicState(roomId: String): Flow<RoomMusicStateEntity?> = dao.observeMusicState(roomId)

  suspend fun ensureMusicCatalogSeeded() = withContext(Dispatchers.IO) {
    val existing = dao.getCatalog()
    val seedById = defaultPublicCatalog.associateBy { it.songId }
    val needsRefresh = existing.none { it.songId in seedById.keys } ||
      existing.any { it.songId in seedById.keys && (it.audioUrl.contains("upload.wikimedia.org") || it.audioUrl.endsWith(".ogg", ignoreCase = true)) }
    if (needsRefresh) {
      dao.upsertTracks(defaultPublicCatalog)
    }
  }

  fun attachToRoom(roomId: String) {
    if (_activeRoomId.value == roomId && stateObserverJob?.isActive == true) return
    stopOnRoomExit()
    _activeRoomId.value = roomId
    _playbackError.value = null
    engineScope.launch { ensureMusicCatalogSeeded() }

    stateObserverJob = engineScope.launch {
      dao.observeMusicState(roomId).collect { state ->
        latestSyncedState = state
        withContext(Dispatchers.Main) {
          applySyncedMusicState(state)
        }
      }
    }

    if (voiceEngine != null) {
      voiceVolumeJob = engineScope.launch {
        combine(
          voiceEngine.isSpeakerMuted,
          voiceEngine.audioConfig,
          _localVolume
        ) { _, _, _ -> effectiveVolume() }.collect { eff ->
          synchronized(playerLock) {
            if (isPlayerPrepared) {
              runCatching { mediaPlayer?.setVolume(eff, eff) }
            }
          }
        }
      }
    }

    tickerJob = engineScope.launch {
      while (isActive) {
        delay(500L)
        val st = latestSyncedState
        if (st == null || st.playbackStatus == "STOPPED") {
          _currentPositionMs.value = 0L
          continue
        }
        val expected = computeExpectedPlaybackPosition(st)
        val playerPos = synchronized(playerLock) {
          if (isPlayerPrepared && runCatching { mediaPlayer?.isPlaying }.getOrDefault(false) == true) {
            runCatching { mediaPlayer?.currentPosition?.toLong() }.getOrNull()
          } else null
        }
        _currentPositionMs.value = playerPos ?: expected
      }
    }
  }

  fun stopOnRoomExit() {
    stateObserverJob?.cancel()
    stateObserverJob = null
    tickerJob?.cancel()
    tickerJob = null
    voiceVolumeJob?.cancel()
    voiceVolumeJob = null
    _activeRoomId.value = null
    allowPlaybackSessionRoomId = null
    _isSessionPlaybackAllowed.value = false
    latestSyncedState = null
    _currentPositionMs.value = 0L
    _isBuffering.value = false
    _playbackError.value = null
    releaseMediaPlayer()
  }

  fun release() {
    stopOnRoomExit()
    engineScope.cancel()
  }

  fun canControlMusic(room: RoomEntity?, state: RoomMusicStateEntity?, user: UserEntity?): Boolean {
    if (room == null || user == null) return false
    if (user.isBanned) return false
    return room.isActive && room.status.equals("ACTIVE", ignoreCase = true)
  }

  fun canManageControllers(room: RoomEntity?, user: UserEntity?): Boolean {
    if (room == null || user == null) return false
    return room.ownerId == user.id || user.role == UserRole.OFFICIAL || user.role == UserRole.SUPER_ADMIN
  }

  fun parseAuthorizedControllers(state: RoomMusicStateEntity?): Set<String> =
    state?.authorizedControllerUidsCsv
      .orEmpty()
      .split(',')
      .map { it.trim() }
      .filter { it.isNotEmpty() }
      .toSet()

  fun parseQueueSongIds(state: RoomMusicStateEntity?): List<String> {
    val raw = state?.queueJson.orEmpty()
    if (raw.isBlank()) return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val id = arr.optString(i).trim()
          if (id.isNotEmpty()) add(id)
        }
      }
    }.getOrDefault(emptyList())
  }

  fun computeExpectedPlaybackPosition(
    state: RoomMusicStateEntity,
    nowMs: Long = System.currentTimeMillis()
  ): Long {
    if (state.playbackStatus != "PLAYING") {
      return state.playbackPositionMs.coerceAtLeast(0L)
    }
    val anchor = if (state.startedAtMs > 0L) state.startedAtMs else state.updatedAtMs
    val elapsed = (nowMs - anchor).coerceAtLeast(0L)
    val rawPos = state.playbackPositionMs.coerceAtLeast(0L) + elapsed
    return if (state.durationMs > 0L) rawPos.coerceAtMost(state.durationMs) else rawPos
  }

  private fun effectiveVolume(): Float {
    if (voiceEngine?.isSpeakerMuted?.value == true) return 0f
    return _localVolume.value.coerceIn(0f, 1f)
  }

  fun setLocalVolume(volume: Float) {
    val clamped = volume.coerceIn(0f, 1f)
    _localVolume.value = clamped
    val eff = effectiveVolume()
    synchronized(playerLock) {
      runCatching { mediaPlayer?.setVolume(eff, eff) }
    }
  }

  suspend fun playTrack(room: RoomEntity, track: RoomMusicTrackEntity): Result<Unit> =
    withContext(Dispatchers.IO) {
      val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      val existing = dao.getMusicState(room.id)
      if (!canControlMusic(room, existing, actor)) {
        return@withContext Result.failure(IllegalStateException("Ask the room owner for music control permission."))
      }
      val now = System.currentTimeMillis()
      val currentQueue = parseQueueSongIds(existing).toMutableList()
      if (!currentQueue.contains(track.songId)) {
        currentQueue.add(track.songId)
      }
      val nextState = (existing ?: RoomMusicStateEntity(roomId = room.id)).copy(
        songId = track.songId,
        songTitle = track.title,
        artistName = track.artistName,
        audioUrl = track.audioUrl,
        coverImage = track.coverImage,
        durationMs = track.durationMs,
        playbackStatus = "PLAYING",
        playbackPositionMs = 0L,
        startedAtMs = now,
        updatedAtMs = now,
        currentControllerUid = actor.id,
        queueJson = JSONArray(currentQueue).toString()
      )
      if (_activeRoomId.value != room.id) {
        attachToRoom(room.id)
      }
      allowPlaybackSessionRoomId = room.id
      _isSessionPlaybackAllowed.value = true
      val res = persistAndBroadcastState(nextState)
      if (res.isSuccess) {
        latestSyncedState = nextState
        withContext(Dispatchers.Main) {
          applySyncedMusicState(nextState)
        }
      }
      res
    }

  suspend fun addTrackToQueue(room: RoomEntity, track: RoomMusicTrackEntity): Result<Unit> =
    withContext(Dispatchers.IO) {
      val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      val existing = dao.getMusicState(room.id)
      if (!canControlMusic(room, existing, actor)) {
        return@withContext Result.failure(IllegalStateException("Ask the room owner for music control permission."))
      }
      val queue = parseQueueSongIds(existing).toMutableList()
      if (!queue.contains(track.songId)) {
        queue.add(track.songId)
      }
      val base = existing ?: RoomMusicStateEntity(roomId = room.id)
      if (base.songId.isBlank() || base.playbackStatus == "STOPPED") {
        return@withContext playTrack(room, track)
      }
      val nextState = base.copy(
        queueJson = JSONArray(queue).toString(),
        currentControllerUid = actor.id,
        updatedAtMs = System.currentTimeMillis()
      )
      persistAndBroadcastState(nextState)
    }

  suspend fun togglePlayPause(room: RoomEntity): Result<Unit> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val existing = dao.getMusicState(room.id)
    if (!canControlMusic(room, existing, actor)) {
      return@withContext Result.failure(IllegalStateException("Only authorized room DJs can control playback."))
    }
    if (existing == null || existing.audioUrl.isBlank()) {
      ensureMusicCatalogSeeded()
      val firstTrack = dao.getCatalog().firstOrNull()
        ?: return@withContext Result.failure(IllegalStateException("No track loaded in player."))
      return@withContext playTrack(room, firstTrack)
    }
    val now = System.currentTimeMillis()
    val nextState = if (existing.playbackStatus == "PLAYING") {
      val posNow = computeExpectedPlaybackPosition(existing, now)
      existing.copy(
        playbackStatus = "PAUSED",
        playbackPositionMs = posNow,
        startedAtMs = 0L,
        updatedAtMs = now,
        currentControllerUid = actor.id
      )
    } else {
      allowPlaybackSessionRoomId = room.id
      _isSessionPlaybackAllowed.value = true
      existing.copy(
        playbackStatus = "PLAYING",
        startedAtMs = now,
        updatedAtMs = now,
        currentControllerUid = actor.id
      )
    }
    persistAndBroadcastState(nextState)
  }

  suspend fun seekTo(room: RoomEntity, positionMs: Long): Result<Unit> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val existing = dao.getMusicState(room.id)
      ?: return@withContext Result.failure(IllegalStateException("No track loaded"))
    if (!canControlMusic(room, existing, actor)) {
      return@withContext Result.failure(IllegalStateException("No music control permission."))
    }
    val clamped = if (existing.durationMs > 0L) positionMs.coerceIn(0L, existing.durationMs) else positionMs.coerceAtLeast(0L)
    val now = System.currentTimeMillis()
    val nextState = existing.copy(
      playbackPositionMs = clamped,
      startedAtMs = if (existing.playbackStatus == "PLAYING") now else 0L,
      updatedAtMs = now,
      currentControllerUid = actor.id
    )
    persistAndBroadcastState(nextState)
  }

  suspend fun nextTrack(room: RoomEntity): Result<Unit> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val existing = dao.getMusicState(room.id)
    if (!canControlMusic(room, existing, actor)) {
      return@withContext Result.failure(IllegalStateException("No music control permission."))
    }
    ensureMusicCatalogSeeded()
    val catalog = dao.getCatalog()
    if (catalog.isEmpty()) return@withContext Result.failure(IllegalStateException("Music library is empty."))

    val queueIds = parseQueueSongIds(existing)
    val queueTracks = if (queueIds.isNotEmpty()) {
      queueIds.mapNotNull { id -> catalog.firstOrNull { it.songId == id } }.ifEmpty { catalog }
    } else catalog

    val next = if (existing?.isShuffle == true && queueTracks.size > 1) {
      queueTracks.filter { it.songId != existing.songId }.random()
    } else {
      val idx = queueTracks.indexOfFirst { it.songId == existing?.songId }
      queueTracks[(idx + 1) % queueTracks.size]
    }
    playTrack(room, next)
  }

  suspend fun prevTrack(room: RoomEntity): Result<Unit> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val existing = dao.getMusicState(room.id)
    if (!canControlMusic(room, existing, actor)) {
      return@withContext Result.failure(IllegalStateException("No music control permission."))
    }
    ensureMusicCatalogSeeded()
    val catalog = dao.getCatalog()
    if (catalog.isEmpty()) return@withContext Result.failure(IllegalStateException("Music library is empty."))
    val queueIds = parseQueueSongIds(existing)
    val queueTracks = if (queueIds.isNotEmpty()) {
      queueIds.mapNotNull { id -> catalog.firstOrNull { it.songId == id } }.ifEmpty { catalog }
    } else catalog
    val idx = queueTracks.indexOfFirst { it.songId == existing?.songId }
    val prevIdx = if (idx <= 0) queueTracks.lastIndex else idx - 1
    playTrack(room, queueTracks[prevIdx])
  }

  suspend fun toggleRepeat(room: RoomEntity): Result<Unit> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val existing = dao.getMusicState(room.id) ?: RoomMusicStateEntity(roomId = room.id)
    if (!canControlMusic(room, existing, actor)) {
      return@withContext Result.failure(IllegalStateException("No music control permission."))
    }
    persistAndBroadcastState(
      existing.copy(
        isRepeat = !existing.isRepeat,
        updatedAtMs = System.currentTimeMillis(),
        currentControllerUid = actor.id
      )
    )
  }

  suspend fun toggleShuffle(room: RoomEntity): Result<Unit> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val existing = dao.getMusicState(room.id) ?: RoomMusicStateEntity(roomId = room.id)
    if (!canControlMusic(room, existing, actor)) {
      return@withContext Result.failure(IllegalStateException("No music control permission."))
    }
    persistAndBroadcastState(
      existing.copy(
        isShuffle = !existing.isShuffle,
        updatedAtMs = System.currentTimeMillis(),
        currentControllerUid = actor.id
      )
    )
  }

  suspend fun grantMusicControl(room: RoomEntity, targetUid: String): Result<Unit> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (!canManageControllers(room, actor)) {
      return@withContext Result.failure(IllegalStateException("Only room owner can grant music control."))
    }
    val base = dao.getMusicState(room.id) ?: RoomMusicStateEntity(roomId = room.id)
    val updatedSet = (parseAuthorizedControllers(base) + targetUid.trim()).filter { it.isNotEmpty() }
    persistAndBroadcastState(
      base.copy(
        authorizedControllerUidsCsv = updatedSet.joinToString(","),
        updatedAtMs = System.currentTimeMillis()
      )
    )
  }

  suspend fun revokeMusicControl(room: RoomEntity, targetUid: String): Result<Unit> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (!canManageControllers(room, actor)) {
      return@withContext Result.failure(IllegalStateException("Only room owner can revoke music control."))
    }
    val base = dao.getMusicState(room.id) ?: return@withContext Result.success(Unit)
    val updatedSet = parseAuthorizedControllers(base) - targetUid.trim()
    persistAndBroadcastState(
      base.copy(
        authorizedControllerUidsCsv = updatedSet.joinToString(","),
        updatedAtMs = System.currentTimeMillis()
      )
    )
  }

  suspend fun addLocalAudioTrack(uri: Uri, room: RoomEntity? = null): Result<RoomMusicTrackEntity> =
    withContext(Dispatchers.IO) {
      val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      runCatching {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }

      val songId = "local_${UUID.randomUUID().toString().take(10)}"
      val displayName = queryDisplayName(uri)
      val mimeType = context.contentResolver.getType(uri).orEmpty()
      val ext = when {
        displayName.contains('.') -> displayName.substringAfterLast('.').lowercase().take(6).ifBlank { "mp3" }
        mimeType.contains("mp4") || mimeType.contains("m4a") -> "m4a"
        mimeType.contains("wav") -> "wav"
        mimeType.contains("aac") -> "aac"
        else -> "mp3"
      }

      val musicDir = File(context.filesDir, "room_music").apply { mkdirs() }
      val destFile = File(musicDir, "$songId.$ext")
      var totalCopied = 0L
      val copyRes = runCatching {
        val input = context.contentResolver.openInputStream(uri)
          ?: throw IllegalStateException("Unable to open selected audio file")
        input.use { stream ->
          FileOutputStream(destFile).use { out ->
            val buf = ByteArray(8192)
            while (true) {
              val read = stream.read(buf)
              if (read <= 0) break
              totalCopied += read
              if (totalCopied > MAX_LOCAL_AUDIO_BYTES) {
                throw IllegalStateException("Audio file exceeds 25 MB limit.")
              }
              out.write(buf, 0, read)
            }
          }
        }
      }
      if (copyRes.isFailure) {
        runCatching { destFile.delete() }
        return@withContext Result.failure(copyRes.exceptionOrNull() ?: IllegalStateException("Failed to copy audio file"))
      }

      var title = displayName.substringBeforeLast('.').trim()
        .ifBlank { uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')?.trim().orEmpty() }
      var artist = actor.nickname
      var durationMs = 180_000L

      val retriever = MediaMetadataRetriever()
      runCatching {
        retriever.setDataSource(destFile.absolutePath)
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim()?.takeIf { it.isNotEmpty() }?.let {
          title = it
        }
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim()?.takeIf { it.isNotEmpty() }?.let {
          artist = it
        }
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.takeIf { it > 0L }?.let {
          durationMs = it
        }
      }
      runCatching { retriever.release() }

      val localFileUri = Uri.fromFile(destFile)
      var finalAudioUrl = localFileUri.toString()
      val authUid = FirebaseAuth.getInstance().currentUser?.uid
      if (!authUid.isNullOrBlank() && totalCopied <= MAX_CLOUD_UPLOAD_BYTES) {
        uploadAudioBytesToFirestore(
          assetId = songId,
          ownerUid = authUid,
          file = destFile,
          mimeType = mimeType.ifBlank { "audio/$ext" },
          durationSec = (durationMs / 1000L).toInt().coerceAtLeast(1)
        )?.let { cloudMediaUrl ->
          finalAudioUrl = cloudMediaUrl
        }
      }

      val track = RoomMusicTrackEntity(
        songId = songId,
        title = title.ifBlank { "Uploaded Audio" }.take(80),
        artistName = artist.ifBlank { actor.nickname }.take(60),
        audioUrl = finalAudioUrl,
        coverImage = "",
        durationMs = durationMs,
        category = "Local Upload",
        isUserUploaded = true,
        uploadedByUid = actor.id
      )
      dao.upsertTrack(track)
      if (room != null) {
        val st = dao.getMusicState(room.id)
        if (canControlMusic(room, st, actor)) {
          playTrack(room, track)
        }
      }
      Result.success(track)
    }

  suspend fun removeTrack(room: RoomEntity, songId: String): Result<Unit> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val existing = dao.getMusicState(room.id)
    if (!canControlMusic(room, existing, actor)) {
      return@withContext Result.failure(IllegalStateException("No music control permission."))
    }

    val targetTrack = dao.getCatalog().firstOrNull { it.songId == songId }
    if (targetTrack != null) {
      if (targetTrack.isUserUploaded && targetTrack.audioUrl.startsWith("file://")) {
        runCatching {
          Uri.parse(targetTrack.audioUrl).path?.let { File(it).delete() }
        }
      }
      dao.deleteTrack(songId)
    }

    val remainingQueue = parseQueueSongIds(existing).filterNot { it == songId }
    val updatedCatalog = dao.getCatalog()

    if (existing != null && existing.songId == songId) {
      val nextQueuedTrack = remainingQueue.firstOrNull()?.let { nextId ->
        updatedCatalog.firstOrNull { it.songId == nextId }
      }
      if (nextQueuedTrack != null) {
        val now = System.currentTimeMillis()
        val nextState = existing.copy(
          songId = nextQueuedTrack.songId,
          songTitle = nextQueuedTrack.title,
          artistName = nextQueuedTrack.artistName,
          audioUrl = nextQueuedTrack.audioUrl,
          coverImage = nextQueuedTrack.coverImage,
          durationMs = nextQueuedTrack.durationMs,
          playbackStatus = "PLAYING",
          playbackPositionMs = 0L,
          startedAtMs = now,
          updatedAtMs = now,
          currentControllerUid = actor.id,
          queueJson = JSONArray(remainingQueue).toString()
        )
        return@withContext persistAndBroadcastState(nextState)
      } else {
        val stopped = existing.copy(
          songId = "",
          songTitle = "",
          artistName = "",
          audioUrl = "",
          coverImage = "",
          durationMs = 0L,
          playbackStatus = "STOPPED",
          playbackPositionMs = 0L,
          startedAtMs = 0L,
          updatedAtMs = System.currentTimeMillis(),
          currentControllerUid = actor.id,
          queueJson = JSONArray(remainingQueue).toString()
        )
        if (_activeRoomId.value == room.id) {
          releaseMediaPlayer()
        }
        return@withContext persistAndBroadcastState(stopped)
      }
    } else if (existing != null) {
      val nextState = existing.copy(
        queueJson = JSONArray(remainingQueue).toString(),
        updatedAtMs = System.currentTimeMillis(),
        currentControllerUid = actor.id
      )
      return@withContext persistAndBroadcastState(nextState)
    }

    Result.success(Unit)
  }

  private fun queryDisplayName(uri: Uri): String {
    return runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
          val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (idx >= 0) cursor.getString(idx).orEmpty() else ""
        } else ""
      }.orEmpty()
    }.getOrDefault("")
  }

  suspend fun stopAndClearForRoomClose(roomId: String) = withContext(Dispatchers.IO) {
    val existing = dao.getMusicState(roomId)
    if (existing != null && existing.playbackStatus != "STOPPED") {
      val stopped = existing.copy(
        playbackStatus = "STOPPED",
        playbackPositionMs = 0L,
        startedAtMs = 0L,
        updatedAtMs = System.currentTimeMillis()
      )
      dao.upsertMusicState(stopped)
      cloudWriters()?.syncRoomMusicState(stopped)
    }
    if (_activeRoomId.value == roomId) {
      releaseMediaPlayer()
    }
  }

  private suspend fun persistAndBroadcastState(nextState: RoomMusicStateEntity): Result<Unit> {
    dao.upsertMusicState(nextState)
    val syncRes = cloudWriters()?.syncRoomMusicState(nextState) ?: Result.success(Unit)
    return if (syncRes.isSuccess) {
      Result.success(Unit)
    } else {
      syncRes
    }
  }

  private fun applySyncedMusicState(state: RoomMusicStateEntity?) {
    if (state == null || state.audioUrl.isBlank() || state.playbackStatus == "STOPPED") {
      _currentPositionMs.value = 0L
      releaseMediaPlayer()
      return
    }
    if (state.playbackStatus == "PLAYING" && allowPlaybackSessionRoomId != state.roomId) {
      // Do not auto-play leftover PLAYING room music when entering a room; wait for explicit Play tap.
      releaseMediaPlayer()
      return
    }

    val rawUrl = state.audioUrl.trim()
    val url = if (rawUrl.contains("upload.wikimedia.org") || rawUrl.endsWith(".ogg", ignoreCase = true)) {
      defaultPublicCatalog.firstOrNull { it.songId == state.songId }?.audioUrl ?: rawUrl
    } else {
      rawUrl
    }
    val user = getCurrentUser()
    val isLocalFile = url.startsWith("content://", ignoreCase = true) || url.startsWith("file://", ignoreCase = true)
    if (isLocalFile && state.currentControllerUid.isNotBlank() && user != null && state.currentControllerUid != user.id) {
      // Local device URI cannot be streamed across devices; notify listener clearly without crashing
      _playbackError.value = "DJ is playing a device-local audio file. Select a Cloud Stream track for shared listening."
      releaseMediaPlayer()
      return
    }

    val needsNewSource = synchronized(playerLock) {
      mediaPlayer == null || preparedAudioUrl != url
    }
    if (needsNewSource) {
      preparePlayerForState(state.copy(audioUrl = url))
      return
    }

    synchronized(playerLock) {
      val player = mediaPlayer ?: return
      if (!isPlayerPrepared || isPlayerPreparing) return
      val expectedPos = computeExpectedPlaybackPosition(state)
      val actualPos = runCatching { player.currentPosition.toLong() }.getOrDefault(expectedPos)
      if (abs(actualPos - expectedPos) > DRIFT_TOLERANCE_MS) {
        runCatching { player.seekTo(expectedPos.toInt()) }
      }
      _currentPositionMs.value = expectedPos
      val vol = effectiveVolume()
      runCatching { player.setVolume(vol, vol) }

      if (state.playbackStatus == "PLAYING") {
        requestMusicAudioFocus()
        if (!runCatching { player.isPlaying }.getOrDefault(false)) {
          runCatching { player.start() }
        }
      } else {
        if (runCatching { player.isPlaying }.getOrDefault(false)) {
          runCatching { player.pause() }
        }
        abandonMusicAudioFocus()
      }
    }
  }

  private fun preparePlayerForState(state: RoomMusicStateEntity) {
    releaseMediaPlayer()
    _playbackError.value = null
    _isBuffering.value = true

    val url = state.audioUrl.trim()
    val player = MediaPlayer().apply {
      setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
          .build()
      )
      val vol = effectiveVolume()
      setVolume(vol, vol)
    }

    synchronized(playerLock) {
      mediaPlayer = player
      preparedAudioUrl = url
      isPlayerPrepared = false
      isPlayerPreparing = true
    }

    player.setOnPreparedListener { mp ->
      val latest = latestSyncedState
      synchronized(playerLock) {
        if (mediaPlayer !== mp) return@setOnPreparedListener
        isPlayerPreparing = false
        isPlayerPrepared = true
      }
      _isBuffering.value = false
      if (latest == null || latest.playbackStatus == "STOPPED") return@setOnPreparedListener
      val realDuration = runCatching { mp.duration.toLong() }.getOrDefault(0L)
      if (realDuration > 0L && abs(realDuration - latest.durationMs) > 2000L) {
        engineScope.launch {
          runCatching {
            dao.getMusicState(latest.roomId)?.takeIf { it.songId == latest.songId }?.let { cur ->
              dao.upsertMusicState(cur.copy(durationMs = realDuration))
            }
            dao.getCatalog().firstOrNull { it.songId == latest.songId }?.let { tr ->
              dao.upsertTrack(tr.copy(durationMs = realDuration))
            }
          }
        }
      }
      val targetPos = computeExpectedPlaybackPosition(latest).let {
        if (realDuration > 0L) it.coerceIn(0L, realDuration) else it
      }
      runCatching {
        if (targetPos > 250L) mp.seekTo(targetPos.toInt())
        mp.isLooping = latest.isRepeat
        val vol = effectiveVolume()
        mp.setVolume(vol, vol)
        if (latest.playbackStatus == "PLAYING") {
          requestMusicAudioFocus()
          mp.start()
        }
      }
    }

    player.setOnCompletionListener { _ ->
      val latest = latestSyncedState ?: return@setOnCompletionListener
      val roomId = latest.roomId
      engineScope.launch {
        val room = database.roomDao().getRoomById(roomId) ?: return@launch
        val user = getCurrentUser() ?: return@launch
        if (!canControlMusic(room, latest, user)) return@launch
        if (latest.currentControllerUid.isNotBlank() && latest.currentControllerUid != user.id) return@launch
        if (latest.isRepeat) {
          seekTo(room, 0L)
        } else {
          nextTrack(room)
        }
      }
    }

    player.setOnErrorListener { mp, what, extra ->
      Log.w(TAG, "MediaPlayer error what=$what extra=$extra for $url")
      _isBuffering.value = false
      _playbackError.value = "Unable to stream track (code $what). Try another track or upload a local audio file."
      val isCurrent = synchronized(playerLock) { mediaPlayer === mp }
      if (isCurrent) {
        releaseMediaPlayer()
      } else {
        runCatching { mp.release() }
      }
      true
    }

    try {
      if (url.startsWith("livo-media://", ignoreCase = true)) {
        engineScope.launch {
          val resolved = LivoCloudMediaManager.resolveCachedOrDownloadMediaFile(context, url)
          withContext(Dispatchers.Main) {
            synchronized(playerLock) {
              if (mediaPlayer !== player) return@withContext
            }
            if (resolved != null && resolved.exists()) {
              runCatching {
                player.setDataSource(context, Uri.fromFile(resolved))
                player.prepareAsync()
              }.onFailure { err ->
                _isBuffering.value = false
                _playbackError.value = err.message ?: "Failed to load audio source"
                releaseMediaPlayer()
              }
            } else {
              _isBuffering.value = false
              _playbackError.value = "Unable to download shared audio track."
              releaseMediaPlayer()
            }
          }
        }
        return
      }
      if (url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)) {
        player.setDataSource(
          context,
          Uri.parse(url),
          mapOf("User-Agent" to "LivoVoiceApp/1.0 (Android MediaPlayer)")
        )
      } else {
        player.setDataSource(context, Uri.parse(url))
      }
      player.prepareAsync()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Throwable) {
      Log.e(TAG, "setDataSource failed for $url: ${e.message}", e)
      _isBuffering.value = false
      _playbackError.value = e.message ?: "Failed to load audio source"
      releaseMediaPlayer()
    }
  }

  private suspend fun uploadAudioBytesToFirestore(
    assetId: String,
    ownerUid: String,
    file: File,
    mimeType: String,
    durationSec: Int
  ): String? = runCatching {
    if (FirebaseApp.getApps(context).isEmpty()) return null
    val totalBytes = file.length()
    if (totalBytes <= 0L) return null
    val chunkSize = 420 * 1024
    val totalChunks = ((totalBytes + chunkSize - 1) / chunkSize).toInt().coerceAtLeast(1)
    if (totalChunks > 55) return null
    val dbId = runCatching { context.getString(com.example.R.string.firestore_database_id).trim() }.getOrDefault("")
    val projId = runCatching { FirebaseApp.getInstance().options.projectId.orEmpty() }.getOrDefault("")
    val firestore = if (dbId.isBlank() || dbId.equals("(default)", ignoreCase = true) ||
      (projId == "livo-d83b1" && dbId.startsWith("ai-studio-"))
    ) {
      FirebaseFirestore.getInstance()
    } else {
      FirebaseFirestore.getInstance(dbId)
    }
    val assetRef = firestore.collection("media_assets").document(assetId)
    assetRef.set(
      mapOf(
        "assetId" to assetId,
        "ownerId" to ownerUid,
        "mediaType" to "AUDIO",
        "mimeType" to mimeType,
        "totalChunks" to totalChunks,
        "totalBytes" to totalBytes,
        "durationSec" to durationSec,
        "thumbnailBase64" to "",
        "status" to "UPLOADING",
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
      )
    ).await()
    file.inputStream().use { input ->
      val chunkBuf = ByteArray(chunkSize)
      var idx = 0
      while (idx < totalChunks) {
        var filled = 0
        while (filled < chunkSize) {
          val read = input.read(chunkBuf, filled, chunkSize - filled)
          if (read <= 0) break
          filled += read
        }
        if (filled <= 0) break
        val payload = if (filled == chunkBuf.size) chunkBuf else chunkBuf.copyOf(filled)
        val encoded = android.util.Base64.encodeToString(payload, android.util.Base64.NO_WRAP)
        assetRef.collection("chunks").document(idx.toString()).set(
          mapOf("assetId" to assetId, "index" to idx, "data" to encoded)
        ).await()
        idx++
      }
    }
    assetRef.update(mapOf("status" to "READY", "updatedAt" to FieldValue.serverTimestamp())).await()
    "livo-media://$assetId"
  }.getOrNull()

  private fun requestMusicAudioFocus() {
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val req = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
              .build()
          )
          .setWillPauseWhenDucked(false)
          .build()
          .also { audioFocusRequest = it }
        audioManager.requestAudioFocus(req)
      } else {
        @Suppress("DEPRECATION")
        audioManager.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
      }
    }
  }

  private fun abandonMusicAudioFocus() {
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
      } else {
        @Suppress("DEPRECATION")
        audioManager.abandonAudioFocus(null)
      }
    }
  }

  private fun releaseMediaPlayer() {
    synchronized(playerLock) {
      preparedAudioUrl = ""
      isPlayerPrepared = false
      isPlayerPreparing = false
      val p = mediaPlayer
      mediaPlayer = null
      if (p != null) {
        runCatching { if (p.isPlaying) p.stop() }
        runCatching { p.reset() }
        runCatching { p.release() }
      }
    }
    abandonMusicAudioFocus()
  }

  private val defaultPublicCatalog = listOf(
    RoomMusicTrackEntity(
      songId = "cat_gymnopedie_1",
      title = "Chill Lounge Groove",
      artistName = "SoundHelix Acoustic Mix",
      audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3",
      durationMs = 372_000L,
      category = "Chill Lounge"
    ),
    RoomMusicTrackEntity(
      songId = "cat_clair_de_lune",
      title = "Midnight Ambient Drift",
      artistName = "SoundHelix Electronic",
      audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-2.mp3",
      durationMs = 425_000L,
      category = "Ambient"
    ),
    RoomMusicTrackEntity(
      songId = "cat_nocturne_op9_2",
      title = "Neon Night Vibe",
      artistName = "SoundHelix Studio",
      audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-3.mp3",
      durationMs = 344_000L,
      category = "Night Lounge"
    ),
    RoomMusicTrackEntity(
      songId = "cat_bach_cello_1",
      title = "Warm Acoustic Rhythm",
      artistName = "SoundHelix Sessions",
      audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-4.mp3",
      durationMs = 302_000L,
      category = "Acoustic"
    ),
    RoomMusicTrackEntity(
      songId = "cat_moonlight_1",
      title = "Deep Focus Flow",
      artistName = "SoundHelix Instrumental",
      audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-8.mp3",
      durationMs = 325_000L,
      category = "Focus"
    ),
    RoomMusicTrackEntity(
      songId = "cat_eine_kleine",
      title = "Party Beat Anthem",
      artistName = "SoundHelix Live Mix",
      audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-10.mp3",
      durationMs = 365_000L,
      category = "Party Upbeat"
    )
  )
}
