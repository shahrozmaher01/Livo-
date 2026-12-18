package com.example.data.media

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit

data class CloudinaryConfig(
  val cloudName: String,
  val uploadPreset: String
)

data class CloudinaryUploadResult(
  val secureUrl: String,
  val publicId: String,
  val bytes: Long,
  val durationMs: Long,
  val mimeType: String
)

object CloudinaryUploader {
  private const val TAG = "CloudinaryUploader"
  private const val PREFS_NAME = "livo_cloudinary_prefs"
  private const val KEY_CLOUD_NAME = "cloud_name"
  private const val KEY_UPLOAD_PRESET = "upload_preset"
  private const val MAX_VIDEO_BYTES = 2 * 1024 * 1024L // 2 MB
  private const val MIN_DURATION_MS = 1_500L
  private const val MAX_DURATION_MS = 6_500L

  private val client: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(25, TimeUnit.SECONDS)
      .writeTimeout(60, TimeUnit.SECONDS)
      .readTimeout(45, TimeUnit.SECONDS)
      .build()
  }

  fun getConfig(context: Context): CloudinaryConfig {
    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    return CloudinaryConfig(
      cloudName = prefs.getString(KEY_CLOUD_NAME, "")?.trim().orEmpty(),
      uploadPreset = prefs.getString(KEY_UPLOAD_PRESET, "")?.trim().orEmpty()
    )
  }

  fun saveConfig(context: Context, cloudName: String, uploadPreset: String) {
    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    prefs.edit()
      .putString(KEY_CLOUD_NAME, cloudName.trim())
      .putString(KEY_UPLOAD_PRESET, uploadPreset.trim())
      .apply()
  }

  suspend fun uploadVideoFromUri(
    context: Context,
    uri: Uri,
    cloudNameOverride: String = "",
    uploadPresetOverride: String = "",
    folder: String = "livo_entry_videos",
    enforceDuration: Boolean = true
  ): Result<CloudinaryUploadResult> = withContext(Dispatchers.IO) {
    val stored = getConfig(context)
    val cloudName = cloudNameOverride.trim().ifBlank { stored.cloudName }
    val uploadPreset = uploadPresetOverride.trim().ifBlank { stored.uploadPreset }
    if (cloudName.isBlank() || uploadPreset.isBlank()) {
      return@withContext Result.failure(
        IllegalStateException("Configure your Cloudinary Cloud Name and Unsigned Upload Preset first.")
      )
    }

    val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
    val allowedVideo = mime.isBlank() || mime == "video/mp4" || mime == "video/webm" || mime.startsWith("video/")
    if (!allowedVideo) {
      return@withContext Result.failure(IllegalArgumentException("Only MP4 or WebM videos are supported."))
    }

    val ext = if (mime.contains("webm")) "webm" else "mp4"
    val tempFile = File(context.cacheDir, "cld_vid_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.$ext")
    try {
      val input = context.contentResolver.openInputStream(uri)
        ?: return@withContext Result.failure(IllegalStateException("Unable to read selected video file."))
      val copied = input.use { src ->
        FileOutputStream(tempFile).use { dst -> src.copyTo(dst) }
      }
      if (copied <= 0L || !tempFile.exists()) {
        return@withContext Result.failure(IllegalStateException("Selected video file is empty."))
      }
      if (copied > MAX_VIDEO_BYTES) {
        return@withContext Result.failure(IllegalArgumentException("Video must be 2 MB or smaller (selected ${(copied / 1024)} KB)."))
      }

      var durationMs = 0L
      if (enforceDuration) {
        val retriever = MediaMetadataRetriever()
        try {
          retriever.setDataSource(tempFile.absolutePath)
          durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (t: Throwable) {
          Log.w(TAG, "Duration read warning: ${t.message}")
        } finally {
          runCatching { retriever.release() }
        }
        if (durationMs > 0L && (durationMs < MIN_DURATION_MS || durationMs > MAX_DURATION_MS)) {
          return@withContext Result.failure(
            IllegalArgumentException("Entry video duration must be between 2 and 6 seconds (selected ${durationMs / 1000.0}s).")
          )
        }
      }

      val mediaType = (mime.ifBlank { "video/$ext" }).toMediaTypeOrNull()
      val requestBody = MultipartBody.Builder()
        .setType(MultipartBody.FORM)
        .addFormDataPart("upload_preset", uploadPreset)
        .addFormDataPart("folder", folder)
        .addFormDataPart("file", tempFile.name, tempFile.asRequestBody(mediaType))
        .build()

      val endpoint = "https://api.cloudinary.com/v1_1/$cloudName/video/upload"
      val request = Request.Builder().url(endpoint).post(requestBody).build()
      client.newCall(request).execute().use { response ->
        val rawBody = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
          val errMsg = runCatching {
            JSONObject(rawBody).optJSONObject("error")?.optString("message")
          }.getOrNull().orEmpty().ifBlank { "HTTP ${response.code}" }
          return@withContext Result.failure(IllegalStateException("Cloudinary upload failed: $errMsg"))
        }
        val json = JSONObject(rawBody)
        val secureUrl = json.optString("secure_url").ifBlank { json.optString("url") }
        if (secureUrl.isBlank()) {
          return@withContext Result.failure(IllegalStateException("Cloudinary response missing secure_url."))
        }
        Result.success(
          CloudinaryUploadResult(
            secureUrl = secureUrl,
            publicId = json.optString("public_id"),
            bytes = json.optLong("bytes", copied),
            durationMs = durationMs.coerceAtLeast((json.optDouble("duration", 0.0) * 1000.0).toLong()),
            mimeType = mime.ifBlank { "video/$ext" }
          )
        )
      }
    } catch (t: Throwable) {
      Log.e(TAG, "uploadVideoFromUri failed: ${t.message}", t)
      Result.failure(t)
    } finally {
      runCatching { tempFile.delete() }
    }
  }

  suspend fun uploadImageFromUri(
    context: Context,
    uri: Uri,
    cloudNameOverride: String = "",
    uploadPresetOverride: String = "",
    folder: String = "livo_assets"
  ): Result<CloudinaryUploadResult> = withContext(Dispatchers.IO) {
    val stored = getConfig(context)
    val cloudName = cloudNameOverride.trim().ifBlank { stored.cloudName }
    val uploadPreset = uploadPresetOverride.trim().ifBlank { stored.uploadPreset }
    if (cloudName.isBlank() || uploadPreset.isBlank()) {
      return@withContext Result.failure(
        IllegalStateException("Configure your Cloudinary Cloud Name and Unsigned Upload Preset first.")
      )
    }
    val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty().ifBlank { "image/png" }
    val ext = when {
      mime.contains("gif") -> "gif"
      mime.contains("webp") -> "webp"
      mime.contains("jpeg") || mime.contains("jpg") -> "jpg"
      else -> "png"
    }
    val tempFile = File(context.cacheDir, "cld_img_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.$ext")
    try {
      val input = context.contentResolver.openInputStream(uri)
        ?: return@withContext Result.failure(IllegalStateException("Unable to read image file."))
      val copied = input.use { src -> FileOutputStream(tempFile).use { dst -> src.copyTo(dst) } }
      if (copied <= 0L) return@withContext Result.failure(IllegalStateException("Selected image file is empty."))

      val requestBody = MultipartBody.Builder()
        .setType(MultipartBody.FORM)
        .addFormDataPart("upload_preset", uploadPreset)
        .addFormDataPart("folder", folder)
        .addFormDataPart("file", tempFile.name, tempFile.asRequestBody(mime.toMediaTypeOrNull()))
        .build()

      val endpoint = "https://api.cloudinary.com/v1_1/$cloudName/image/upload"
      val request = Request.Builder().url(endpoint).post(requestBody).build()
      client.newCall(request).execute().use { response ->
        val rawBody = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
          val errMsg = runCatching {
            JSONObject(rawBody).optJSONObject("error")?.optString("message")
          }.getOrNull().orEmpty().ifBlank { "HTTP ${response.code}" }
          return@withContext Result.failure(IllegalStateException("Cloudinary upload failed: $errMsg"))
        }
        val json = JSONObject(rawBody)
        val secureUrl = json.optString("secure_url").ifBlank { json.optString("url") }
        if (secureUrl.isBlank()) {
          return@withContext Result.failure(IllegalStateException("Cloudinary response missing secure_url."))
        }
        Result.success(
          CloudinaryUploadResult(
            secureUrl = secureUrl,
            publicId = json.optString("public_id"),
            bytes = json.optLong("bytes", copied),
            durationMs = 0L,
            mimeType = mime
          )
        )
      }
    } catch (t: Throwable) {
      Log.e(TAG, "uploadImageFromUri failed: ${t.message}", t)
      Result.failure(t)
    } finally {
      runCatching { tempFile.delete() }
    }
  }

  suspend fun downloadFileToCache(
    context: Context,
    url: String,
    subDir: String = "video_cache"
  ): File? = withContext(Dispatchers.IO) {
    val cleanUrl = url.trim()
    if (!cleanUrl.startsWith("http://", ignoreCase = true) && !cleanUrl.startsWith("https://", ignoreCase = true)) {
      return@withContext null
    }
    val dir = File(context.cacheDir, subDir).apply { mkdirs() }
    val ext = when {
      cleanUrl.contains(".webm", ignoreCase = true) -> "webm"
      cleanUrl.contains(".gif", ignoreCase = true) -> "gif"
      cleanUrl.contains(".webp", ignoreCase = true) -> "webp"
      else -> "mp4"
    }
    val hashKey = LivoImageProcessor.sha256Hex(cleanUrl).take(24)
    val cachedFile = File(dir, "$hashKey.$ext")
    if (cachedFile.exists() && cachedFile.length() > 0L) {
      return@withContext cachedFile
    }
    val tempFile = File(dir, "$hashKey.tmp")
    return@withContext try {
      val req = Request.Builder().url(cleanUrl).get().build()
      client.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return@withContext null
        val body = resp.body ?: return@withContext null
        body.byteStream().use { input ->
          FileOutputStream(tempFile).use { output -> input.copyTo(output) }
        }
      }
      if (tempFile.exists() && tempFile.length() > 0L) {
        tempFile.renameTo(cachedFile)
        cachedFile
      } else {
        runCatching { tempFile.delete() }
        null
      }
    } catch (t: Throwable) {
      Log.w(TAG, "downloadFileToCache failed ($cleanUrl): ${t.message}")
      runCatching { tempFile.delete() }
      null
    }
  }
}
