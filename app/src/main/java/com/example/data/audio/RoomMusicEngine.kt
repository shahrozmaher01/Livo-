package com.example.data.audio

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log
import com.example.data.local.LivoDatabase
import com.example.data.model.RoomEntity
import com.example.data.model.RoomMusicStateEntity
import com.example.data.model.RoomMusicTrackEntity
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.data.remote.cloud.LivoCloudWriters
import com.example.data.remote.cloud.syncRoomMusicState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.util.UUID
import kotlin.math.abs

class RoomMusicEngine(
  private val context: Context,
  private val database: LivoDatabase,
  private val getCurrentUser: () -> UserEntity?,
  private val cloudWriters: () -> LivoCloudWriters? = { null }
) {
  companion object {
    private const val TAG = "RoomMusicEngine"
    private const val DRIFT_TOLERANCE_MS = 1800L
  }

  private val dao = database.roomMusicDao()
  private val engineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

  private val _localVolume = MutableStateFlow(0.65f)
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

  private val playerLock = Any()
  private var mediaPlayer: MediaPlayer? = null
  private var preparedAudioUrl: String = ""
  private var isPlayerPrepared: Boolean = false
  private var isPlayerPreparing: Boolean = false
  private var latestSyncedState: RoomMusicStateEntity? = null

  fun observeCatalog(): Flow<List<RoomMusicTrackEntity>> = dao.observeCatalog()

  fun observeRoomMusicState(roomId: String): Flow<RoomMusicStateEntity?> = dao.observeMusicState(roomId)

  suspend fun ensureMusicCatalogSeeded() = withContext(Dispatchers.IO) {
    val existing = dao.getCatalog()
    val seedIds = defaultPublicCatalog.map { it.songId }.toSet()
    if (existing.none { it.songId in seedIds }) {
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
    _activeRoomId.value = null
    latestSyncedState = null
    _currentPositionMs.value = 0L
    _isBuffering.value = false
    _playbackError.value = null
    releaseMediaPlayer()
  }

  fun canControlMusic(room: RoomEntity?, state: RoomMusicStateEntity?, user: UserEntity?): Boolean {
    if (room == null || user == null) return false
    if (room.ownerId == user.id) return true
    if (user.role in setOf(UserRole.OFFICIAL, UserRole.SUPER_ADMIN, UserRole.MANAGER, UserRole.ADMIN)) {
      return true
    }
    val csv = state?.authorizedControllerUidsCsv.orEmpty()
    if (csv.isBlank()) return false
    return csv.split(',').map { it.trim() }.filter { it.isNotEmpty() }.contains(user.id)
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

  fun setLocalVolume(volume: Float) {
    val clamped = volume.coerceIn(0f, 1f)
    _localVolume.value = clamped
    synchronized(playerLock) {
      runCatching { mediaPlayer?.setVolume(clamped, clamped) }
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
      persistAndBroadcastState(nextState)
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
      var title = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')?.trim().orEmpty()
      var artist = actor.nickname
      var durationMs = 180_000L

      val retriever = MediaMetadataRetriever()
      runCatching {
        retriever.setDataSource(context, uri)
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

      val track = RoomMusicTrackEntity(
        songId = "local_${UUID.randomUUID().toString().take(10)}",
        title = title.ifBlank { "Uploaded Audio" }.take(80),
        artistName = artist.ifBlank { actor.nickname }.take(60),
        audioUrl = uri.toString(),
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

    val url = state.audioUrl.trim()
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
      preparePlayerForState(state)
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
      val vol = _localVolume.value
      runCatching { player.setVolume(vol, vol) }

      if (state.playbackStatus == "PLAYING") {
        if (!runCatching { player.isPlaying }.getOrDefault(false)) {
          runCatching { player.start() }
        }
      } else {
        if (runCatching { player.isPlaying }.getOrDefault(false)) {
          runCatching { player.pause() }
        }
      }
    }
  }

  private fun preparePlayerForState(state: RoomMusicStateEntity) {
    releaseMediaPlayer()
    _playbackError.value = null
    _isBuffering.value = true

    val url = state.audioUrl.trim()
    val player = MediaPlayer().apply {
      // Mix smoothly with VoiceEngine (USAGE_VOICE_COMMUNICATION) and external apps (NO exclusive audio focus!)
      setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
          .build()
      )
      val vol = _localVolume.value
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
      if (latest == null || latest.audioUrl.trim() != url || latest.playbackStatus == "STOPPED") return@setOnPreparedListener
      val realDuration = runCatching { mp.duration.toLong() }.getOrDefault(0L)
      val targetPos = computeExpectedPlaybackPosition(latest).let {
        if (realDuration > 0L) it.coerceIn(0L, realDuration) else it
      }
      runCatching {
        if (targetPos > 250L) mp.seekTo(targetPos.toInt())
        val vol = _localVolume.value
        mp.setVolume(vol, vol)
        if (latest.playbackStatus == "PLAYING") {
          mp.start()
        }
      }
    }

    player.setOnCompletionListener { mp ->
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

    player.setOnErrorListener { _, what, extra ->
      Log.w(TAG, "MediaPlayer error what=$what extra=$extra for $url")
      _isBuffering.value = false
      _playbackError.value = "Unable to stream track (code $what). Try another track or upload a local audio file."
      synchronized(playerLock) {
        isPlayerPreparing = false
        isPlayerPrepared = false
      }
      true
    }

    try {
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
  }

  private val defaultPublicCatalog = listOf(
    RoomMusicTrackEntity(
      songId = "cat_gymnopedie_1",
      title = "Gymnopédie No. 1",
      artistName = "Erik Satie (Public Domain)",
      audioUrl = "https://upload.wikimedia.org/wikipedia/commons/3/34/Erik_Satie_-_Gymnop%C3%A9die_No._1_%28Kevin_MacLeod%29.ogg",
      durationMs = 186_000L,
      category = "Chill Piano"
    ),
    RoomMusicTrackEntity(
      songId = "cat_clair_de_lune",
      title = "Clair de Lune",
      artistName = "Claude Debussy (Public Domain)",
      audioUrl = "https://upload.wikimedia.org/wikipedia/commons/b/be/Clair_de_lune_%28Claude_Debussy%29_Suite_bergamasque.ogg",
      durationMs = 304_000L,
      category = "Ambient"
    ),
    RoomMusicTrackEntity(
      songId = "cat_nocturne_op9_2",
      title = "Nocturne Op. 9 No. 2",
      artistName = "Frédéric Chopin (Public Domain)",
      audioUrl = "https://upload.wikimedia.org/wikipedia/commons/e/e1/Chopin_-_Nocturne_Op._9_No._2.ogg",
      durationMs = 268_000L,
      category = "Night Lounge"
    ),
    RoomMusicTrackEntity(
      songId = "cat_bach_cello_1",
      title = "Cello Suite No. 1 Prelude",
      artistName = "J.S. Bach (Public Domain)",
      audioUrl = "https://upload.wikimedia.org/wikipedia/commons/d/d0/Johann_Sebastian_Bach_-_Cello_Suite_No._1_in_G_major%2C_BWV_1007_-_I._Pr%C3%A9lude.ogg",
      durationMs = 152_000L,
      category = "Acoustic"
    ),
    RoomMusicTrackEntity(
      songId = "cat_moonlight_1",
      title = "Moonlight Sonata (1st Mov)",
      artistName = "L. van Beethoven (Public Domain)",
      audioUrl = "https://upload.wikimedia.org/wikipedia/commons/e/eb/Beethoven_Moonlight_1st_movement.ogg",
      durationMs = 345_000L,
      category = "Focus"
    ),
    RoomMusicTrackEntity(
      songId = "cat_eine_kleine",
      title = "Eine Kleine Nachtmusik",
      artistName = "W.A. Mozart (Public Domain)",
      audioUrl = "https://upload.wikimedia.org/wikipedia/commons/2/26/Mozart_-_Eine_kleine_Nachtmusik_-_1._Allegro.ogg",
      durationMs = 356_000L,
      category = "Party Upbeat"
    )
  )
}
