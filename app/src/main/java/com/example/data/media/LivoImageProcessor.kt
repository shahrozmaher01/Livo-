package com.example.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.Log
import android.util.LruCache
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class LivoImagePreset(
  val maxWidth: Int,
  val maxHeight: Int,
  val cropAspectRatio: Float?,
  val maxBase64Bytes: Int
) {
  PROFILE_PHOTO(256, 256, 1f, 150_000),
  ROOM_DP(256, 256, 1f, 150_000),
  ROOM_COVER(512, 288, 16f / 9f, 250_000),
  ROOM_WALLPAPER(720, 1280, null, 450_000),
  APP_BACKGROUND(720, 1280, 9f / 16f, 400_000),
  CHAT_IMAGE(800, 800, null, 250_000),
  AGENCY_LOGO(256, 256, 1f, 150_000)
}

data class EncodedImageResult(
  val dataUri: String,
  val rawBase64: String,
  val hash: String,
  val width: Int,
  val height: Int,
  val base64ByteSize: Int
)

object LivoImageProcessor {
  private const val TAG = "LivoImageProcessor"
  private const val MAX_DECODE_SIDE = 2048

  private val bitmapCache: LruCache<String, Bitmap> = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount.coerceAtLeast(1)
  }

  private val cacheLock = Any()

  fun sha256Hex(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    return digest.joinToString("") { "%02x".format(it) }
  }

  fun sha256Hex(text: String): String = sha256Hex(text.toByteArray(Charsets.UTF_8))

  fun isBase64ImageSource(source: String?): Boolean {
    if (source.isNullOrBlank()) return false
    val s = source.trim()
    if (s.startsWith("data:image/", ignoreCase = true) && s.contains(";base64,", ignoreCase = true)) {
      return true
    }
    if (s.startsWith("http://", ignoreCase = true) ||
      s.startsWith("https://", ignoreCase = true) ||
      s.startsWith("content://", ignoreCase = true) ||
      s.startsWith("file://", ignoreCase = true) ||
      s.startsWith("livo-media://", ignoreCase = true)
    ) {
      return false
    }
    // Heuristic for raw Base64 image payloads stored without data-URI prefix
    return s.length > 64 && (s.startsWith("/9j/") || s.startsWith("iVBOR") || s.startsWith("UklGR") || s.startsWith("R0lGO"))
  }

  fun extractRawBase64(source: String): String {
    val trimmed = source.trim()
    val marker = ";base64,"
    val idx = trimmed.indexOf(marker, ignoreCase = true)
    return if (idx >= 0) trimmed.substring(idx + marker.length).trim() else trimmed
  }

  fun peekCachedBase64Bitmap(source: String?): Bitmap? {
    if (source.isNullOrBlank()) return null
    val raw = extractRawBase64(source)
    if (raw.length < 16) return null
    val cacheKey = "${raw.length}_${raw.take(24)}_${raw.takeLast(16)}_${raw.hashCode()}"
    synchronized(cacheLock) {
      val cached = bitmapCache.get(cacheKey)
      if (cached != null && !cached.isRecycled) return cached
    }
    return null
  }

  fun decodeBase64Bitmap(source: String?): Bitmap? {
    if (source.isNullOrBlank()) return null
    val raw = extractRawBase64(source)
    if (raw.length < 16) return null
    val cacheKey = "${raw.length}_${raw.take(24)}_${raw.takeLast(16)}_${raw.hashCode()}"
    synchronized(cacheLock) {
      bitmapCache.get(cacheKey)?.let { cached ->
        if (!cached.isRecycled) return cached
      }
    }
    return try {
      val bytes = Base64.decode(raw, Base64.DEFAULT)
      if (bytes.isEmpty()) return null
      val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
      synchronized(cacheLock) {
        bitmapCache.put(cacheKey, decoded)
      }
      decoded
    } catch (t: Throwable) {
      Log.w(TAG, "Failed to decode Base64 bitmap (${t::class.java.simpleName}: ${t.message})")
      null
    }
  }

  fun processUriToBase64(
    context: Context,
    uri: Uri,
    preset: LivoImagePreset
  ): Result<EncodedImageResult> {
    val tempFile = File(context.cacheDir, "livo_proc_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}")
    return try {
      val resolver = context.contentResolver
      val inputStream = resolver.openInputStream(uri)
        ?: return Result.failure(IllegalStateException("Unable to open image stream for uri=$uri"))

      val copiedBytes = inputStream.use { input ->
        FileOutputStream(tempFile).use { output ->
          input.copyTo(output, bufferSize = 16 * 1024)
        }
      }
      if (copiedBytes <= 0L || !tempFile.exists() || tempFile.length() <= 0L) {
        return Result.failure(IllegalStateException("Selected image file is empty."))
      }

      var decoded = decodeDownsampledWithExif(tempFile)
        ?: return Result.failure(IllegalStateException("Unsupported or corrupted image file."))

      preset.cropAspectRatio?.let { ratio ->
        val cropped = centerCropAspect(decoded, ratio)
        if (cropped !== decoded) {
          decoded.recycle()
          decoded = cropped
        }
      }

      var working = scaleToFit(decoded, preset.maxWidth, preset.maxHeight)
      if (working !== decoded) {
        decoded.recycle()
      }

      var finalRawBase64 = ""
      var finalDataUri = ""
      var finalBytes = ByteArray(0)
      var currentBitmap = working
      var scaleAttempt = 0

      while (scaleAttempt < 4) {
        var quality = 90
        var fitSuccess = false
        while (quality >= 40) {
          val baos = ByteArrayOutputStream()
          currentBitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
          val candidateBytes = baos.toByteArray()
          val b64 = Base64.encodeToString(candidateBytes, Base64.NO_WRAP)
          val dataUri = "data:image/jpeg;base64,$b64"
          val utf8Size = dataUri.toByteArray(Charsets.UTF_8).size
          finalRawBase64 = b64
          finalDataUri = dataUri
          finalBytes = candidateBytes
          if (utf8Size < preset.maxBase64Bytes) {
            fitSuccess = true
            break
          }
          quality -= 8
        }
        if (fitSuccess) break
        // Downscale by 80% and try another compression pass so it stays under preset.maxBase64Bytes
        val nextW = (currentBitmap.width * 0.80f).roundToInt().coerceAtLeast(32)
        val nextH = (currentBitmap.height * 0.80f).roundToInt().coerceAtLeast(32)
        val smaller = Bitmap.createScaledBitmap(currentBitmap, nextW, nextH, true)
        if (smaller !== currentBitmap) currentBitmap.recycle()
        currentBitmap = smaller
        scaleAttempt++
      }

      val outW = currentBitmap.width
      val outH = currentBitmap.height
      currentBitmap.recycle()

      if (finalBytes.isEmpty() || finalDataUri.isBlank()) {
        return Result.failure(IllegalStateException("Failed to compress image."))
      }

      val dataSize = finalDataUri.toByteArray(Charsets.UTF_8).size
      if (dataSize >= preset.maxBase64Bytes) {
        return Result.failure(IllegalStateException("Image exceeds ${preset.maxBase64Bytes / 1024} KB limit after compression."))
      }

      val hash = sha256Hex(finalBytes)
      Result.success(
        EncodedImageResult(
          dataUri = finalDataUri,
          rawBase64 = finalRawBase64,
          hash = hash,
          width = outW,
          height = outH,
          base64ByteSize = dataSize
        )
      )
    } catch (t: Throwable) {
      Log.e(TAG, "processUriToBase64 failed (${t::class.java.simpleName}: ${t.message})", t)
      Result.failure(IllegalStateException("Image processing failed (${t::class.java.simpleName}): ${t.message ?: "Unknown error"}", t))
    } finally {
      runCatching { tempFile.delete() }
    }
  }

  private fun decodeDownsampledWithExif(file: File): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)

    if (bounds.outWidth > 0 && bounds.outHeight > 0) {
      var sampleSize = 1
      while ((bounds.outWidth / sampleSize) > MAX_DECODE_SIDE || (bounds.outHeight / sampleSize) > MAX_DECODE_SIDE) {
        sampleSize *= 2
      }
      val opts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }
      var bmp = BitmapFactory.decodeFile(file.absolutePath, opts)
      if (bmp != null) {
        val orientation = runCatching {
          ExifInterface(file).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
          )
        }.onFailure {
          Log.w(TAG, "EXIF read error (${it::class.java.simpleName}: ${it.message})")
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
          ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
          ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
          ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
          ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(90f)
            matrix.postScale(-1f, 1f)
          }
          ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
          ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postRotate(270f)
            matrix.postScale(-1f, 1f)
          }
          ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        }
        if (!matrix.isIdentity) {
          val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
          if (rotated !== bmp) bmp.recycle()
          bmp = rotated
        }
        return bmp
      }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      return runCatching {
        val src = ImageDecoder.createSource(file)
        ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
          decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
          val w = info.size.width.coerceAtLeast(1)
          val h = info.size.height.coerceAtLeast(1)
          val longest = max(w, h)
          if (longest > MAX_DECODE_SIDE) {
            val scale = MAX_DECODE_SIDE.toFloat() / longest.toFloat()
            decoder.setTargetSize(
              (w * scale).roundToInt().coerceAtLeast(1),
              (h * scale).roundToInt().coerceAtLeast(1)
            )
          }
        }
      }.onFailure { err ->
        Log.e(TAG, "ImageDecoder fallback failed (${err::class.java.simpleName}: ${err.message})", err)
      }.getOrNull()
    }
    return null
  }

  private fun centerCropAspect(source: Bitmap, targetAspect: Float): Bitmap {
    val w = source.width
    val h = source.height
    if (w <= 0 || h <= 0 || targetAspect <= 0f) return source
    val currentAspect = w.toFloat() / h.toFloat()
    if (abs(currentAspect - targetAspect) < 0.01f) return source

    val cropW: Int
    val cropH: Int
    if (currentAspect > targetAspect) {
      cropH = h
      cropW = (h * targetAspect).roundToInt().coerceIn(1, w)
    } else {
      cropW = w
      cropH = (w / targetAspect).roundToInt().coerceIn(1, h)
    }
    val x = ((w - cropW) / 2).coerceAtLeast(0)
    val y = ((h - cropH) / 2).coerceAtLeast(0)
    return Bitmap.createBitmap(source, x, y, cropW, cropH)
  }

  private fun scaleToFit(source: Bitmap, maxW: Int, maxH: Int): Bitmap {
    val w = source.width.coerceAtLeast(1)
    val h = source.height.coerceAtLeast(1)
    if (w <= maxW && h <= maxH) return source
    val ratio = min(maxW.toFloat() / w.toFloat(), maxH.toFloat() / h.toFloat())
    val targetW = (w * ratio).roundToInt().coerceAtLeast(1)
    val targetH = (h * ratio).roundToInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(source, targetW, targetH, true)
  }

  // =========================================================================
  // Audio Base64 helpers for Mutual-Friend Voice Messages
  // =========================================================================
  fun encodeAudioFileToBase64(file: File, maxBase64Bytes: Int = 350_000): Result<String> {
    return try {
      if (!file.exists() || file.length() <= 0L) {
        return Result.failure(IllegalArgumentException("Recorded voice message is empty."))
      }
      val bytes = file.readBytes()
      val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
      val dataUri = "data:audio/mp4;base64,$b64"
      if (dataUri.toByteArray(Charsets.UTF_8).size > maxBase64Bytes) {
        return Result.failure(IllegalArgumentException("Voice note is too long. Please keep voice notes under 20 seconds."))
      }
      Result.success(dataUri)
    } catch (t: Throwable) {
      Log.e(TAG, "Audio Base64 encode failed: ${t.message}", t)
      Result.failure(t)
    }
  }

  fun decodeBase64AudioToFile(context: Context, source: String, msgId: String): File? {
    if (source.isBlank()) return null
    val safeId = msgId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(64).ifBlank { "voice" }
    val dir = File(context.cacheDir, "voice_notes").apply { mkdirs() }
    val outFile = File(dir, "$safeId.m4a")
    if (outFile.exists() && outFile.length() > 0L) return outFile
    return try {
      val raw = extractRawBase64(source)
      val bytes = Base64.decode(raw, Base64.DEFAULT)
      if (bytes.isEmpty()) return null
      FileOutputStream(outFile).use { it.write(bytes) }
      outFile
    } catch (t: Throwable) {
      Log.e(TAG, "Audio Base64 decode failed: ${t.message}", t)
      null
    }
  }

  // =========================================================================
  // Custom App Background Disk Cache
  // =========================================================================
  private fun safeUidKey(uid: String): String = uid.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "default" }

  fun themeCacheDir(context: Context): File = File(context.filesDir, "theme_cache").apply { mkdirs() }

  fun saveThemeWallpaperCache(context: Context, uid: String, hash: String, base64OrDataUri: String): File? {
    if (base64OrDataUri.isBlank()) return null
    return try {
      val raw = extractRawBase64(base64OrDataUri)
      val bytes = Base64.decode(raw, Base64.DEFAULT)
      if (bytes.isEmpty()) return null
      val key = safeUidKey(uid)
      val dir = themeCacheDir(context)
      val imgFile = File(dir, "${key}_bg.jpg")
      val hashFile = File(dir, "${key}_bg.hash")
      FileOutputStream(imgFile).use { it.write(bytes) }
      hashFile.writeText(hash.ifBlank { sha256Hex(bytes) })
      imgFile
    } catch (t: Throwable) {
      Log.w(TAG, "saveThemeWallpaperCache failed: ${t.message}")
      null
    }
  }

  fun loadThemeWallpaperCache(context: Context, uid: String, expectedHash: String): Bitmap? {
    return try {
      val key = safeUidKey(uid)
      val dir = themeCacheDir(context)
      val imgFile = File(dir, "${key}_bg.jpg")
      val hashFile = File(dir, "${key}_bg.hash")
      if (!imgFile.exists() || imgFile.length() <= 0L) return null
      if (expectedHash.isNotBlank() && (!hashFile.exists() || hashFile.readText().trim() != expectedHash)) {
        return null
      }
      BitmapFactory.decodeFile(imgFile.absolutePath)
    } catch (t: Throwable) {
      Log.w(TAG, "loadThemeWallpaperCache failed: ${t.message}")
      null
    }
  }

  fun clearThemeWallpaperCache(context: Context, uid: String) {
    runCatching {
      val key = safeUidKey(uid)
      val dir = themeCacheDir(context)
      File(dir, "${key}_bg.jpg").delete()
      File(dir, "${key}_bg.hash").delete()
    }
  }

  // =========================================================================
  // Transparent PNG/GIF/WebP & Video Gift Animation Base64 Helpers
  // =========================================================================
  data class EncodedMediaAsset(
    val dataUri: String,
    val rawBase64: String,
    val mimeType: String,
    val rawByteSize: Int,
    val isAnimated: Boolean,
    val hash: String
  )

  fun encodeGiftAnimationFileToBase64(
    context: Context,
    uri: Uri,
    maxRawBytes: Int = 700_000
  ): Result<EncodedMediaAsset> {
    return try {
      val resolver = context.contentResolver
      val detectedMime = resolver.getType(uri)?.lowercase().orEmpty()
      val input = resolver.openInputStream(uri)
        ?: return Result.failure(IllegalStateException("Unable to open selected animation file."))
      val bytes = input.use { it.readBytes() }
      if (bytes.isEmpty()) {
        return Result.failure(IllegalStateException("Selected animation file is empty."))
      }
      if (bytes.size > maxRawBytes) {
        return Result.failure(
          IllegalArgumentException(
            "Gift animation exceeds ${maxRawBytes / 1024} KB limit (${bytes.size / 1024} KB selected)."
          )
        )
      }
      val mimeType = when {
        detectedMime.contains("mp4") -> "video/mp4"
        detectedMime.contains("webm") -> "video/webm"
        detectedMime.contains("gif") -> "image/gif"
        detectedMime.contains("webp") -> "image/webp"
        bytes.size >= 3 && bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte() -> "image/gif"
        bytes.size >= 12 && String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" && String(bytes, 8, 4, Charsets.US_ASCII) == "WEBP" -> "image/webp"
        else -> "video/mp4"
      }
      val rawB64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
      val dataUri = "data:$mimeType;base64,$rawB64"
      Result.success(
        EncodedMediaAsset(
          dataUri = dataUri,
          rawBase64 = rawB64,
          mimeType = mimeType,
          rawByteSize = bytes.size,
          isAnimated = true,
          hash = sha256Hex(bytes)
        )
      )
    } catch (t: Throwable) {
      Log.e(TAG, "encodeGiftAnimationFileToBase64 failed: ${t.message}", t)
      Result.failure(t)
    }
  }

  fun processTransparentAssetToBase64(
    context: Context,
    uri: Uri,
    maxWidth: Int = 512,
    maxHeight: Int = 512,
    maxRawBytes: Int = 550_000,
    preserveAnimatedIfUnderCap: Boolean = true
  ): Result<EncodedMediaAsset> {
    return try {
      val resolver = context.contentResolver
      val detectedMime = resolver.getType(uri)?.lowercase().orEmpty()
      val input = resolver.openInputStream(uri)
        ?: return Result.failure(IllegalStateException("Unable to open image file."))
      val rawBytes = input.use { it.readBytes() }
      if (rawBytes.isEmpty()) {
        return Result.failure(IllegalStateException("Selected image file is empty."))
      }

      val isGif = detectedMime.contains("gif") ||
        (rawBytes.size >= 3 && rawBytes[0] == 'G'.code.toByte() && rawBytes[1] == 'I'.code.toByte() && rawBytes[2] == 'F'.code.toByte())
      val isWebp = detectedMime.contains("webp") ||
        (rawBytes.size >= 12 && String(rawBytes, 0, 4, Charsets.US_ASCII) == "RIFF" && String(rawBytes, 8, 4, Charsets.US_ASCII) == "WEBP")

      if (preserveAnimatedIfUnderCap && (isGif || isWebp) && rawBytes.size <= maxRawBytes) {
        val mime = if (isGif) "image/gif" else "image/webp"
        val rawB64 = Base64.encodeToString(rawBytes, Base64.NO_WRAP)
        return Result.success(
          EncodedMediaAsset(
            dataUri = "data:$mime;base64,$rawB64",
            rawBase64 = rawB64,
            mimeType = mime,
            rawByteSize = rawBytes.size,
            isAnimated = isGif || isWebp,
            hash = sha256Hex(rawBytes)
          )
        )
      }

      val tempFile = File(context.cacheDir, "livo_alpha_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}")
      try {
        FileOutputStream(tempFile).use { it.write(rawBytes) }
        val decoded = decodeDownsampledWithExif(tempFile)
          ?: return Result.failure(IllegalStateException("Unsupported or corrupted transparent asset."))
        var current = scaleToFit(decoded, maxWidth, maxHeight)
        if (current !== decoded) decoded.recycle()

        var outBytes = ByteArray(0)
        var attempt = 0
        while (attempt < 5) {
          val baos = ByteArrayOutputStream()
          current.compress(Bitmap.CompressFormat.PNG, 100, baos)
          outBytes = baos.toByteArray()
          if (outBytes.size <= maxRawBytes) break
          val nextW = (current.width * 0.78f).roundToInt().coerceAtLeast(48)
          val nextH = (current.height * 0.78f).roundToInt().coerceAtLeast(48)
          val smaller = Bitmap.createScaledBitmap(current, nextW, nextH, true)
          if (smaller !== current) current.recycle()
          current = smaller
          attempt++
        }
        current.recycle()

        if (outBytes.isEmpty() || outBytes.size > maxRawBytes) {
          return Result.failure(
            IllegalArgumentException("Transparent asset exceeds ${maxRawBytes / 1024} KB limit even after scaling.")
          )
        }
        val rawB64 = Base64.encodeToString(outBytes, Base64.NO_WRAP)
        Result.success(
          EncodedMediaAsset(
            dataUri = "data:image/png;base64,$rawB64",
            rawBase64 = rawB64,
            mimeType = "image/png",
            rawByteSize = outBytes.size,
            isAnimated = false,
            hash = sha256Hex(outBytes)
          )
        )
      } finally {
        runCatching { tempFile.delete() }
      }
    } catch (t: Throwable) {
      Log.e(TAG, "processTransparentAssetToBase64 failed: ${t.message}", t)
      Result.failure(t)
    }
  }

  fun decodeDataUriToCacheFile(
    context: Context,
    dataUriOrBase64: String,
    fileKey: String,
    fallbackExtension: String = "mp4"
  ): File? {
    if (dataUriOrBase64.isBlank()) return null
    val lower = dataUriOrBase64.lowercase()
    val ext = when {
      lower.contains("video/webm") -> "webm"
      lower.contains("video/mp4") -> "mp4"
      lower.contains("image/gif") -> "gif"
      lower.contains("image/webp") -> "webp"
      lower.contains("image/png") -> "png"
      else -> fallbackExtension
    }
    val safeKey = fileKey.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(64).ifBlank { "asset" }
    val dir = File(context.cacheDir, "decoded_media").apply { mkdirs() }
    val outFile = File(dir, "$safeKey.$ext")
    if (outFile.exists() && outFile.length() > 0L) return outFile
    return try {
      val raw = extractRawBase64(dataUriOrBase64)
      val bytes = Base64.decode(raw, Base64.DEFAULT)
      if (bytes.isEmpty()) return null
      FileOutputStream(outFile).use { it.write(bytes) }
      outFile
    } catch (t: Throwable) {
      Log.w(TAG, "decodeDataUriToCacheFile failed: ${t.message}")
      null
    }
  }
}
