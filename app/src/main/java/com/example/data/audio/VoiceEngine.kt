package com.example.data.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.util.Log
import com.example.data.model.RoomAudioSettingsEntity
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.sqrt

enum class VoiceConnectionState {
  DISCONNECTED,
  CONNECTING,
  CONNECTED,
  RECONNECTING,
  ERROR
}

data class AudioDeviceOption(
  val id: Int,
  val label: String,
  val typeName: String,
  val isInput: Boolean
)

data class VoiceAudioConfig(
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
  val audioOutputDeviceId: Int = -1
)

class VoiceEngine(private val context: Context) {

  private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  private val prefs = context.getSharedPreferences("livo_voice_audio_prefs", Context.MODE_PRIVATE)
  private val engineScope = CoroutineScope(Dispatchers.Default + SupervisorJob())

  private val _connectionState = MutableStateFlow(VoiceConnectionState.DISCONNECTED)
  val connectionState: StateFlow<VoiceConnectionState> = _connectionState.asStateFlow()

  private val _isMuted = MutableStateFlow(true)
  val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

  private val _isSpeakerOn = MutableStateFlow(prefs.getBoolean("speaker_on", true))
  val isSpeakerOn: StateFlow<Boolean> = _isSpeakerOn.asStateFlow()

  private val _isSpeakerMuted = MutableStateFlow(false)
  val isSpeakerMuted: StateFlow<Boolean> = _isSpeakerMuted.asStateFlow()

  private val _speakingLevel = MutableStateFlow(0f)
  val speakingLevel: StateFlow<Float> = _speakingLevel.asStateFlow()

  private val _audioConfig = MutableStateFlow(loadConfigFromPrefs())
  val audioConfig: StateFlow<VoiceAudioConfig> = _audioConfig.asStateFlow()

  private var audioRecord: AudioRecord? = null
  private var audioTrack: AudioTrack? = null
  private var noiseSuppressor: NoiseSuppressor? = null
  private var echoCanceler: AcousticEchoCanceler? = null
  private var recordingJob: Job? = null
  private var connectJob: Job? = null
  private val toneInFlight = java.util.concurrent.atomic.AtomicBoolean(false)

  private val sampleRate = 16000
  private val channelInConfig = AudioFormat.CHANNEL_IN_MONO
  private val channelOutConfig = AudioFormat.CHANNEL_OUT_MONO
  private val audioEncoding = AudioFormat.ENCODING_PCM_16BIT

  private var currentRoomId: String? = null

  private fun loadConfigFromPrefs(): VoiceAudioConfig = VoiceAudioConfig(
    isSpeakerOn = prefs.getBoolean("speaker_on", true),
    masterVolume = prefs.getInt("master_vol", 85).coerceIn(0, 100),
    voiceVolume = prefs.getInt("voice_vol", 90).coerceIn(0, 100),
    bgmVolume = prefs.getInt("bgm_vol", 50).coerceIn(0, 100),
    soundEffectsEnabled = prefs.getBoolean("sfx_enabled", true),
    giftSoundEnabled = prefs.getBoolean("gift_sound_enabled", true),
    joinSoundEnabled = prefs.getBoolean("join_sound_enabled", true),
    noiseSuppressionEnabled = prefs.getBoolean("ns_enabled", true),
    echoCancellationEnabled = prefs.getBoolean("aec_enabled", true),
    micInputDeviceId = prefs.getInt("mic_device_id", -1),
    audioOutputDeviceId = prefs.getInt("output_device_id", -1)
  )

  private fun saveConfigToPrefs(cfg: VoiceAudioConfig) {
    prefs.edit()
      .putBoolean("speaker_on", cfg.isSpeakerOn)
      .putInt("master_vol", cfg.masterVolume)
      .putInt("voice_vol", cfg.voiceVolume)
      .putInt("bgm_vol", cfg.bgmVolume)
      .putBoolean("sfx_enabled", cfg.soundEffectsEnabled)
      .putBoolean("gift_sound_enabled", cfg.giftSoundEnabled)
      .putBoolean("join_sound_enabled", cfg.joinSoundEnabled)
      .putBoolean("ns_enabled", cfg.noiseSuppressionEnabled)
      .putBoolean("aec_enabled", cfg.echoCancellationEnabled)
      .putInt("mic_device_id", cfg.micInputDeviceId)
      .putInt("output_device_id", cfg.audioOutputDeviceId)
      .apply()
  }

  fun applyStoredEntityConfig(entity: RoomAudioSettingsEntity) {
    val cfg = VoiceAudioConfig(
      isSpeakerOn = entity.isSpeakerOn,
      masterVolume = entity.masterVolume.coerceIn(0, 100),
      voiceVolume = entity.voiceVolume.coerceIn(0, 100),
      bgmVolume = entity.bgmVolume.coerceIn(0, 100),
      soundEffectsEnabled = entity.soundEffectsEnabled,
      giftSoundEnabled = entity.giftSoundEnabled,
      joinSoundEnabled = entity.joinSoundEnabled,
      noiseSuppressionEnabled = entity.noiseSuppressionEnabled,
      echoCancellationEnabled = entity.echoCancellationEnabled,
      micInputDeviceId = entity.micInputDeviceId,
      audioOutputDeviceId = entity.audioOutputDeviceId
    )
    updateAudioConfig(cfg)
  }

  fun updateAudioConfig(cfg: VoiceAudioConfig) {
    val normalized = cfg.copy(
      masterVolume = cfg.masterVolume.coerceIn(0, 100),
      voiceVolume = cfg.voiceVolume.coerceIn(0, 100),
      bgmVolume = cfg.bgmVolume.coerceIn(0, 100)
    )
    _audioConfig.value = normalized
    _isSpeakerOn.value = normalized.isSpeakerOn
    saveConfigToPrefs(normalized)

    try {
      @Suppress("DEPRECATION")
      audioManager.isSpeakerphoneOn = normalized.isSpeakerOn
      applyAudioTrackGain(normalized)
      applyAudioEffectsState(normalized)
      applyPreferredDevices(normalized)
    } catch (e: Exception) {
      Log.w("VoiceEngine", "Apply audio config error: ${e.message}")
    }
  }

  private fun applyAudioTrackGain(cfg: VoiceAudioConfig) {
    try {
      if (_isSpeakerMuted.value) {
        audioTrack?.setVolume(0f)
        return
      }
      val combined = (cfg.masterVolume / 100f) * (cfg.voiceVolume / 100f)
      audioTrack?.setVolume(combined.coerceIn(0f, 1f))
    } catch (_: Exception) {
    }
  }

  private fun applyAudioEffectsState(cfg: VoiceAudioConfig) {
    try {
      noiseSuppressor?.enabled = cfg.noiseSuppressionEnabled
    } catch (_: Exception) {
    }
    try {
      echoCanceler?.enabled = cfg.echoCancellationEnabled
    } catch (_: Exception) {
    }
  }

  private fun applyPreferredDevices(cfg: VoiceAudioConfig) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
    try {
      if (cfg.micInputDeviceId != -1) {
        audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
          .firstOrNull { it.id == cfg.micInputDeviceId }
          ?.let { dev -> audioRecord?.preferredDevice = dev }
      }
      if (cfg.audioOutputDeviceId != -1) {
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
          .firstOrNull { it.id == cfg.audioOutputDeviceId }
          ?.let { dev -> audioTrack?.preferredDevice = dev }
      }
    } catch (_: Exception) {
    }
  }

  fun getAvailableInputDevices(): List<AudioDeviceOption> {
    val defaultList = mutableListOf(AudioDeviceOption(-1, "System Default Mic", "DEFAULT", true))
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return defaultList
    return try {
      val devices = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
      devices.forEach { d ->
        defaultList.add(
          AudioDeviceOption(
            id = d.id,
            label = d.productName?.toString()?.ifBlank { deviceTypeName(d.type) } ?: deviceTypeName(d.type),
            typeName = deviceTypeName(d.type),
            isInput = true
          )
        )
      }
      defaultList.distinctBy { it.id }
    } catch (_: Exception) {
      defaultList
    }
  }

  fun getAvailableOutputDevices(): List<AudioDeviceOption> {
    val defaultList = mutableListOf(AudioDeviceOption(-1, "Auto / Speakerphone", "DEFAULT", false))
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return defaultList
    return try {
      val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
      devices.forEach { d ->
        defaultList.add(
          AudioDeviceOption(
            id = d.id,
            label = d.productName?.toString()?.ifBlank { deviceTypeName(d.type) } ?: deviceTypeName(d.type),
            typeName = deviceTypeName(d.type),
            isInput = false
          )
        )
      }
      defaultList.distinctBy { it.id }
    } catch (_: Exception) {
      defaultList
    }
  }

  private fun deviceTypeName(type: Int): String = when (type) {
    AudioDeviceInfo.TYPE_BUILTIN_MIC -> "Built-in Microphone"
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Device Speaker"
    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Earpiece"
    AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired Headset"
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth Audio"
    AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> "USB Audio"
    else -> "Audio Device"
  }

  @SuppressLint("MissingPermission")
  fun joinRoomVoice(roomId: String) {
    if (currentRoomId == roomId && _connectionState.value == VoiceConnectionState.CONNECTED) {
      return
    }
    leaveRoomVoice()
    currentRoomId = roomId
    _connectionState.value = VoiceConnectionState.CONNECTING

    connectJob = engineScope.launch {
      try {
        setupAudioRouting()
        if (!isActive || currentRoomId != roomId) return@launch
        initAudioTrack()
        delay(220)
        if (!isActive || currentRoomId != roomId) return@launch
        _connectionState.value = VoiceConnectionState.CONNECTED
        Log.i("VoiceEngine", "Joined voice room $roomId successfully")
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e("VoiceEngine", "Failed to join voice room: ${e.message}", e)
        _connectionState.value = VoiceConnectionState.ERROR
      }
    }
  }

  fun reconnectVoice(roomId: String? = currentRoomId) {
    val targetRoom = roomId ?: return
    connectJob?.cancel()
    currentRoomId = targetRoom
    _connectionState.value = VoiceConnectionState.RECONNECTING
    val wasMuted = _isMuted.value
    stopRecording()
    stopPlayback()
    connectJob = engineScope.launch {
      try {
        delay(250)
        if (!isActive || currentRoomId != targetRoom) return@launch
        setupAudioRouting()
        initAudioTrack()
        _connectionState.value = VoiceConnectionState.CONNECTED
        if (!wasMuted) {
          startRecording()
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e("VoiceEngine", "Reconnect error: ${e.message}", e)
        _connectionState.value = VoiceConnectionState.ERROR
      }
    }
  }

  fun leaveRoomVoice() {
    connectJob?.cancel()
    connectJob = null
    stopRecording()
    stopPlayback()
    restoreAudioRouting()
    currentRoomId = null
    _isMuted.value = true
    _isSpeakerMuted.value = false
    _speakingLevel.value = 0f
    _connectionState.value = VoiceConnectionState.DISCONNECTED
  }

  fun release() {
    leaveRoomVoice()
    engineScope.cancel()
  }

  fun setMuted(muted: Boolean) {
    _isMuted.value = muted
    if (muted) {
      stopRecording()
      _speakingLevel.value = 0f
      if (currentRoomId != null) {
        setupAudioRouting()
      }
    } else {
      if (currentRoomId != null) {
        setupAudioRouting()
      }
      startRecording()
    }
  }

  fun setSpeakerMuted(muted: Boolean) {
    _isSpeakerMuted.value = muted
    applyAudioTrackGain(_audioConfig.value)
  }

  fun toggleSpeakerMute() {
    setSpeakerMuted(!_isSpeakerMuted.value)
  }

  fun toggleSpeaker() {
    val newState = !_isSpeakerOn.value
    updateAudioConfig(_audioConfig.value.copy(isSpeakerOn = newState))
  }

  fun playGiftSound() {
    if (_isSpeakerMuted.value) return
    val cfg = _audioConfig.value
    if (!cfg.soundEffectsEnabled || !cfg.giftSoundEnabled || cfg.masterVolume <= 0) return
    playToneSafe(ToneGenerator.TONE_PROP_ACK, 160, ((cfg.masterVolume * cfg.bgmVolume) / 100).coerceIn(10, 100))
  }

  fun playJoinSound() {
    if (_isSpeakerMuted.value) return
    val cfg = _audioConfig.value
    if (!cfg.soundEffectsEnabled || !cfg.joinSoundEnabled || cfg.masterVolume <= 0) return
    playToneSafe(ToneGenerator.TONE_PROP_BEEP, 90, (cfg.masterVolume / 2).coerceIn(10, 80))
  }

  private fun playToneSafe(tone: Int, durationMs: Int, volume: Int) {
    if (!toneInFlight.compareAndSet(false, true)) return
    engineScope.launch {
      var tg: ToneGenerator? = null
      try {
        tg = ToneGenerator(AudioManager.STREAM_VOICE_CALL, volume)
        tg.startTone(tone, durationMs)
        delay(durationMs.toLong() + 30L)
      } catch (e: CancellationException) {
        throw e
      } catch (t: Throwable) {
        Log.w("VoiceEngine", "ToneGenerator playback skipped: ${t.message}")
      } finally {
        runCatching { tg?.release() }
        toneInFlight.set(false)
      }
    }
  }

  @SuppressLint("MissingPermission")
  private fun startRecording() {
    if (recordingJob?.isActive == true) return
    stopRecording()

    val minBufSize = AudioRecord.getMinBufferSize(sampleRate, channelInConfig, audioEncoding)
    if (minBufSize <= 0) {
      Log.e("VoiceEngine", "Invalid AudioRecord minBufferSize=$minBufSize")
      _connectionState.value = VoiceConnectionState.ERROR
      return
    }
    val bufferSize = (minBufSize * 2).coerceAtLeast(1024)

    try {
      val record = AudioRecord(
        MediaRecorder.AudioSource.VOICE_COMMUNICATION,
        sampleRate,
        channelInConfig,
        audioEncoding,
        bufferSize
      )

      if (record.state != AudioRecord.STATE_INITIALIZED) {
        Log.e("VoiceEngine", "AudioRecord initialization failed (state=${record.state})")
        runCatching { record.release() }
        audioRecord = null
        _connectionState.value = VoiceConnectionState.ERROR
        return
      }

      audioRecord = record
      val sessionId = record.audioSessionId
      attachAudioEffects(sessionId)
      applyPreferredDevices(_audioConfig.value)

      record.startRecording()

      recordingJob = engineScope.launch(Dispatchers.IO) {
        val buffer = ShortArray(512)
        var consecutiveErrors = 0
        while (isActive && !_isMuted.value) {
          val activeRecord = audioRecord ?: break
          val readCount = activeRecord.read(buffer, 0, buffer.size)
          if (readCount > 0) {
            consecutiveErrors = 0
            var sumSquares = 0.0
            for (i in 0 until readCount) {
              val sample = buffer[i]
              sumSquares += (sample * sample).toDouble()
            }
            val rms = sqrt(sumSquares / readCount)
            val gainFactor = (_audioConfig.value.voiceVolume / 100f).coerceIn(0.2f, 1.5f)
            val normalizedLevel = ((rms / 32768.0).toFloat() * 3.5f * gainFactor).coerceIn(0f, 1f)
            _speakingLevel.value = normalizedLevel
          } else if (readCount < 0) {
            consecutiveErrors++
            Log.w("VoiceEngine", "AudioRecord read error code=$readCount (#$consecutiveErrors)")
            if (consecutiveErrors >= 5) {
              _speakingLevel.value = 0f
              break
            }
          }
          delay(40)
        }
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e("VoiceEngine", "Error starting recording: ${e.message}", e)
      stopRecording()
    }
  }

  private fun attachAudioEffects(audioSessionId: Int) {
    releaseAudioEffects()
    val cfg = _audioConfig.value
    try {
      if (NoiseSuppressor.isAvailable()) {
        noiseSuppressor = NoiseSuppressor.create(audioSessionId)?.apply {
          enabled = cfg.noiseSuppressionEnabled
        }
      }
    } catch (_: Throwable) {
    }
    try {
      if (AcousticEchoCanceler.isAvailable()) {
        echoCanceler = AcousticEchoCanceler.create(audioSessionId)?.apply {
          enabled = cfg.echoCancellationEnabled
        }
      }
    } catch (_: Throwable) {
    }
  }

  private fun releaseAudioEffects() {
    try {
      noiseSuppressor?.release()
    } catch (_: Throwable) {
    }
    try {
      echoCanceler?.release()
    } catch (_: Throwable) {
    }
    noiseSuppressor = null
    echoCanceler = null
  }

  private fun stopRecording() {
    recordingJob?.cancel()
    recordingJob = null
    releaseAudioEffects()
    try {
      audioRecord?.stop()
      audioRecord?.release()
    } catch (_: Exception) {
    }
    audioRecord = null
    _speakingLevel.value = 0f
  }

  private fun initAudioTrack() {
    stopPlayback()
    val minBufSize = AudioTrack.getMinBufferSize(sampleRate, channelOutConfig, audioEncoding)
    if (minBufSize <= 0) {
      Log.e("VoiceEngine", "Invalid AudioTrack minBufferSize=$minBufSize")
      _connectionState.value = VoiceConnectionState.ERROR
      return
    }
    val bufferSize = (minBufSize * 2).coerceAtLeast(1024)

    val audioAttributes = AudioAttributes.Builder()
      .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
      .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
      .build()

    val audioFormat = AudioFormat.Builder()
      .setEncoding(audioEncoding)
      .setSampleRate(sampleRate)
      .setChannelMask(channelOutConfig)
      .build()

    val track = AudioTrack(
      audioAttributes,
      audioFormat,
      bufferSize,
      AudioTrack.MODE_STREAM,
      AudioManager.AUDIO_SESSION_ID_GENERATE
    )

    if (track.state == AudioTrack.STATE_INITIALIZED) {
      audioTrack = track
      applyAudioTrackGain(_audioConfig.value)
      applyPreferredDevices(_audioConfig.value)
      runCatching { track.play() }
        .onFailure { Log.w("VoiceEngine", "AudioTrack play failed: ${it.message}") }
    } else {
      Log.e("VoiceEngine", "AudioTrack initialization failed (state=${track.state})")
      runCatching { track.release() }
      audioTrack = null
    }
  }

  private fun stopPlayback() {
    try {
      audioTrack?.stop()
      audioTrack?.release()
    } catch (_: Exception) {
    }
    audioTrack = null
  }

  private fun setupAudioRouting() {
    try {
      audioManager.mode = if (_isMuted.value) AudioManager.MODE_NORMAL else AudioManager.MODE_IN_COMMUNICATION
      @Suppress("DEPRECATION")
      audioManager.isSpeakerphoneOn = _isSpeakerOn.value
    } catch (e: Exception) {
      Log.w("VoiceEngine", "Setup audio routing error: ${e.message}")
    }
  }

  private fun restoreAudioRouting() {
    try {
      audioManager.mode = AudioManager.MODE_NORMAL
      @Suppress("DEPRECATION")
      audioManager.isSpeakerphoneOn = false
    } catch (e: Exception) {
      Log.w("VoiceEngine", "Restore audio routing error: ${e.message}")
    }
  }
}
