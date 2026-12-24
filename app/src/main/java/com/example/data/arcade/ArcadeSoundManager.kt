package com.example.data.arcade

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.ToneGenerator
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.sin

/**
 * Original procedural audio engine for all 7 Livo free-play arcade games.
 * Zero copyrighted audio files; fully guarded against headless/Robolectric environments.
 * Provides independent SFX and Music toggles.
 */
class ArcadeSoundManager {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  private val _sfxEnabled = MutableStateFlow(true)
  val sfxEnabled: StateFlow<Boolean> = _sfxEnabled.asStateFlow()

  private val _musicEnabled = MutableStateFlow(false)
  val musicEnabled: StateFlow<Boolean> = _musicEnabled.asStateFlow()

  private var toneGenerator: ToneGenerator? = null
  private var bgmJob: Job? = null

  private fun ensureTone(): ToneGenerator? {
    if (toneGenerator == null) {
      toneGenerator = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 38) }.getOrNull()
    }
    return toneGenerator
  }

  fun setSfxEnabled(enabled: Boolean) { _sfxEnabled.value = enabled }
  fun toggleSfx() { _sfxEnabled.value = !_sfxEnabled.value }

  fun setMusicEnabled(enabled: Boolean) {
    _musicEnabled.value = enabled
    if (enabled) startMusicLoop() else stopMusicLoop()
  }
  fun toggleMusic() = setMusicEnabled(!_musicEnabled.value)

  fun playClick() {
    if (!_sfxEnabled.value) return
    scope.launch { runCatching { ensureTone()?.startTone(ToneGenerator.TONE_PROP_BEEP, 45) } }
  }

  fun playCountdownTick() {
    if (!_sfxEnabled.value) return
    scope.launch { runCatching { synthNotes(doubleArrayOf(680.0), 40, 0.14f) } }
  }

  fun playRoundStart() {
    if (!_sfxEnabled.value) return
    scope.launch { runCatching { synthNotes(doubleArrayOf(440.0, 554.37, 659.25), 65, 0.20f) } }
  }

  fun playWheelTick() {
    if (!_sfxEnabled.value) return
    scope.launch { runCatching { synthNotes(doubleArrayOf(920.0), 22, 0.11f) } }
  }

  fun playBallStop() {
    if (!_sfxEnabled.value) return
    scope.launch { runCatching { synthNotes(doubleArrayOf(1180.0, 880.0), 45, 0.18f) } }
  }

  fun playRoundEnd() {
    if (!_sfxEnabled.value) return
    scope.launch { runCatching { synthNotes(doubleArrayOf(587.33, 440.0), 80, 0.18f) } }
  }

  fun playWinFanfare() {
    if (!_sfxEnabled.value) return
    scope.launch {
      runCatching {
        synthNotes(doubleArrayOf(523.25, 659.25, 783.99, 1046.5), 85, 0.26f)
      }
    }
  }

  fun playRocketLaunch() {
    if (!_sfxEnabled.value) return
    scope.launch {
      runCatching {
        synthNotes(doubleArrayOf(140.0, 196.0, 261.63, 392.0, 523.25), 60, 0.24f)
      }
    }
  }

  fun playWarning() {
    if (!_sfxEnabled.value) return
    scope.launch { runCatching { synthNotes(doubleArrayOf(340.0, 240.0), 65, 0.22f) } }
  }

  fun playSplashCapture() {
    if (!_sfxEnabled.value) return
    scope.launch { runCatching { synthNotes(doubleArrayOf(620.0, 930.0, 1240.0), 45, 0.22f) } }
  }

  fun playMilestone() {
    if (!_sfxEnabled.value) return
    scope.launch { runCatching { synthNotes(doubleArrayOf(783.99, 987.77, 1174.66), 60, 0.22f) } }
  }

  private fun startMusicLoop() {
    if (bgmJob?.isActive == true) return
    bgmJob = scope.launch {
      val chords = listOf(
        doubleArrayOf(261.63, 329.63, 392.0),
        doubleArrayOf(220.0, 261.63, 329.63),
        doubleArrayOf(246.94, 293.66, 392.0),
        doubleArrayOf(196.0, 246.94, 293.66)
      )
      var idx = 0
      while (isActive && _musicEnabled.value) {
        val chord = chords[idx % chords.size]
        idx++
        runCatching { synthNotes(chord, 260, 0.06f) }
        delay(220)
      }
    }
  }

  private fun stopMusicLoop() {
    bgmJob?.cancel()
    bgmJob = null
  }

  private fun synthNotes(freqs: DoubleArray, noteMs: Int, volume: Float) {
    val sampleRate = 16_000
    val samplesPerNote = (sampleRate * noteMs) / 1000
    val totalSamples = samplesPerNote * freqs.size
    val pcm = ShortArray(totalSamples)
    var offset = 0
    for (freq in freqs) {
      for (i in 0 until samplesPerNote) {
        val env = when {
          i < samplesPerNote * 0.1 -> i / (samplesPerNote * 0.1)
          i > samplesPerNote * 0.7 -> (samplesPerNote - i) / (samplesPerNote * 0.3)
          else -> 1.0
        }.coerceIn(0.0, 1.0)
        val s = sin(2.0 * PI * freq * i / sampleRate) * env * volume
        pcm[offset++] = (s * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
      }
    }
    val bufBytes = pcm.size * 2
    val track = AudioTrack.Builder()
      .setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_GAME)
          .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
          .build()
      )
      .setAudioFormat(
        AudioFormat.Builder()
          .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
          .setSampleRate(sampleRate)
          .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
          .build()
      )
      .setTransferMode(AudioTrack.MODE_STATIC)
      .setBufferSizeInBytes(bufBytes)
      .build()
    try {
      track.write(pcm, 0, pcm.size)
      track.play()
      Thread.sleep((noteMs * freqs.size + 25).toLong())
    } finally {
      runCatching { track.stop() }
      runCatching { track.release() }
    }
  }

  fun release() {
    stopMusicLoop()
    scope.cancel()
    runCatching { toneGenerator?.release() }
    toneGenerator = null
  }
}
