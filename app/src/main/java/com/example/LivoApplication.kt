package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import android.os.Build
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.audio.VoiceEngine
import com.example.data.local.LivoDatabase
import com.example.data.repository.LivoRepository

class LivoApplication : Application(), ImageLoaderFactory {
  lateinit var database: LivoDatabase
    private set

  lateinit var voiceEngine: VoiceEngine
    private set

  lateinit var repository: LivoRepository
    private set

  override fun onCreate() {
    super.onCreate()
    database = LivoDatabase.getDatabase(this)
    voiceEngine = VoiceEngine(this)
    repository = LivoRepository(this, database, voiceEngine)
    repository.presenceManager.register()
  }

  override fun onTrimMemory(level: Int) {
    super.onTrimMemory(level)
    if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
      runCatching { Coil.imageLoader(this).memoryCache?.trimMemory(level) }
    }
  }

  override fun newImageLoader(): ImageLoader {
    return ImageLoader.Builder(this)
      .components {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          add(ImageDecoderDecoder.Factory())
        } else {
          add(GifDecoder.Factory())
        }
      }
      .allowRgb565(true)
      .respectCacheHeaders(false)
      .memoryCache {
        MemoryCache.Builder(this)
          .maxSizePercent(0.20)
          .build()
      }
      .diskCache {
        DiskCache.Builder()
          .directory(cacheDir.resolve("coil_image_cache"))
          .maxSizeBytes(64L * 1024L * 1024L)
          .build()
      }
      .crossfade(false)
      .build()
  }
}
