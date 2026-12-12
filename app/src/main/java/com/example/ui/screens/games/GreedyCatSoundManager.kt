package com.example.ui.screens.games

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
 * Lightweight, lifecycle-safe procedural audio controller for Greedy Cat SFX and background music.
 * Fully guarded against headless/Robolectric environments where audio hardware is unavailable.
 */
class GreedyCatSoundManager {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  private val _isSfxEnabled = MutableStateFlow(true)
  val isSfxEnabled: StateFlow<Boolean> = _isSfxEnabled.asStateFlow()

  private val _isMusicEnabled = MutableStateFlow(false)
  val isMusicEnabled: StateFlow<Boolean> = _isMusicEnabled.asStateFlow()

  private var toneGenerator: ToneGenerator? = null
  private var bgmJob: Job? = null

  private fun ensureToneGenerator(): ToneGenerator? {
    if (toneGenerator == null) {
      toneGenerator = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 42) }.getOrNull()
    }
    return toneGenerator
  }

  fun toggleSfx() {
    _isSfxEnabled.value = !_isSfxEnabled.value
  }

  fun setSfxEnabled(enabled: Boolean) {
    _isSfxEnabled.value = enabled
  }

  fun toggleMusic() {
    setMusicEnabled(!_isMusicEnabled.value)
  }

  fun setMusicEnabled(enabled: Boolean) {
    _isMusicEnabled.value = enabled
    if (enabled) {
      startMusicLoop()
    } else {
      bgmJob?.cancel()
      bgmJob = null
    }
  }

  fun playSelect() {
    if (!_isSfxEnabled.value) return
    scope.launch {
      runCatching { ensureToneGenerator()?.startTone(ToneGenerator.TONE_PROP_BEEP, 70) }
    }
  }

  fun playSuccess() {
    if (!_isSfxEnabled.value) return
    scope.launch {
      runCatching {
        playSynthNotes(doubleArrayOf(523.25, 659.25, 783.99), noteMs = 75, volume = 0.25f)
      }
    }
  }

  fun playMiss() {
    if (!_isSfxEnabled.value) return
    scope.launch {
      runCatching {
        playSynthNotes(doubleArrayOf(280.0, 210.0), noteMs = 95, volume = 0.22f)
      }
    }
  }

  fun playVictory() {
    if (!_isSfxEnabled.value) return
    scope.launch {
      runCatching {
        playSynthNotes(doubleArrayOf(523.25, 659.25, 783.99, 1046.5), noteMs = 110, volume = 0.28f)
      }
    }
  }

  private fun startMusicLoop() {
    bgmJob?.cancel()
    bgmJob = scope.launch {
      val melody = doubleArrayOf(523.25, 659.25, 587.33, 783.99, 659.25, 523.25, 440.0, 587.33)
      var idx = 0
      while (isActive && _isMusicEnabled.value) {
        runCatching {
          playSynthNotes(doubleArrayOf(melody[idx % melody.size]), noteMs = 180, volume = 0.09f)
        }
        idx++
        delay(320)
      }
    }
  }

  private fun playSynthNotes(freqs: DoubleArray, noteMs: Int, volume: Float) {
    val sampleRate = 22050
    val samplesPerNote = (sampleRate * noteMs) / 1000
    val totalSamples = samplesPerNote * freqs.size
    if (totalSamples <= 0) return

    val pcm = ShortArray(totalSamples)
    freqs.forEachIndexed { nIdx, freq ->
      val offset = nIdx * samplesPerNote
      for (i in 0 until samplesPerNote) {
        val env = when {
          i < 220 -> i / 220f
          i > samplesPerNote - 320 -> (samplesPerNote - i).coerceAtLeast(0) / 320f
          else -> 1f
        }
        val sample = sin(2.0 * PI * i * freq / sampleRate) * env * volume
        pcm[offset + i] = (sample * Short.MAX_VALUE).toInt().toShort()
      }
    }

    val minBuf = AudioTrack.getMinBufferSize(
      sampleRate,
      AudioFormat.CHANNEL_OUT_MONO,
      AudioFormat.ENCODING_PCM_16BIT
    ).coerceAtLeast(totalSamples * 2)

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
      .setBufferSizeInBytes(maxOf(minBuf, totalSamples * 2))
      .build()

    try {
      track.write(pcm, 0, pcm.size)
      track.play()
      Thread.sleep((noteMs * freqs.size + 40).toLong())
    } finally {
      runCatching { track.stop() }
      runCatching { track.release() }
    }
  }

  fun release() {
    bgmJob?.cancel()
    bgmJob = null
    runCatching { toneGenerator?.release() }
    toneGenerator = null
    scope.cancel()
  }
}
