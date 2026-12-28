package com.example.data.remote.cloud

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Base64
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import com.example.data.media.EncodedImageResult
import com.example.data.media.LivoImagePreset
import com.example.data.media.LivoImageProcessor
import com.example.data.model.MediaUploadProgress
import com.example.data.model.StorySystemConfigEntity
import com.example.data.model.UploadedMediaResult
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlin.math.max

data class MediaInspection(
  val uri: Uri,
  val mediaType: String, // IMAGE or VIDEO
  val mimeType: String,
  val displayName: String,
  val byteSize: Long,
  val durationSec: Int,
  val width: Int,
  val height: Int
)

class LivoCloudMediaManager(
  private val context: Context,
  private val firestoreProvider: () -> FirebaseFirestore?,
  private val authUidProvider: () -> String?
) {
  companion object {
    private const val TAG = "LivoMediaManager"
    private const val CHUNK_RAW_BYTES = 420 * 1024 // ~560 KB Base64 (< 750 KB security rule ceiling)
    private const val MAX_CHUNKS = 55 // ~23 MB max encoded
    private val ALLOWED_IMAGE_MIME = setOf(
      "image/jpeg", "image/jpg", "image/png", "image/webp", "image/heic", "image/heif", "image/gif"
    )
    private val ALLOWED_VIDEO_MIME = setOf(
      "video/mp4", "video/3gpp", "video/webm", "video/quicktime", "video/x-matroska", "video/mpeg"
    )
    const val GIFT_ICON_MAX_BYTES = 700_000
    const val GIFT_VIDEO_MAX_BYTES = 5L * 1024L * 1024L
    private val ALLOWED_GIFT_ICON_MIME = setOf("image/png", "image/webp", "image/gif")
    private val sharedResolveMutex = Mutex()

    fun validateGiftIconFile(mimeType: String?, displayName: String?, byteSize: Long): String? {
      if (byteSize <= 0L) return "Selected gift icon file is empty."
      if (byteSize >= GIFT_ICON_MAX_BYTES) {
        return "Gift icon must be smaller than 700 KB (selected ${byteSize / 1024} KB)."
      }
      val mime = mimeType?.trim()?.lowercase().orEmpty()
      val name = displayName?.trim()?.lowercase().orEmpty()
      val okMime = mime in ALLOWED_GIFT_ICON_MIME ||
        name.endsWith(".png") || name.endsWith(".webp") || name.endsWith(".gif")
      if (!okMime) {
        return "Only PNG, WebP, or GIF images are allowed for gift icons."
      }
      return null
    }

    fun validateGiftVideoFile(mimeType: String?, displayName: String?, byteSize: Long): String? {
      if (byteSize <= 0L) return "Selected gift video file is empty."
      if (byteSize > GIFT_VIDEO_MAX_BYTES) {
        val mb = String.format(java.util.Locale.US, "%.1f", byteSize / (1024.0 * 1024.0))
        return "Gift video must be 5 MB or smaller (selected ${mb} MB)."
      }
      val mime = mimeType?.trim()?.lowercase().orEmpty()
      val name = displayName?.trim()?.lowercase().orEmpty()
      val isMp4 = mime == "video/mp4" || name.endsWith(".mp4")
      if (!isMp4) {
        return "Only MP4 video files are supported for full-screen gift animations."
      }
      return null
    }

    suspend fun resolveCachedOrDownloadMediaFile(context: Context, mediaUrl: String): File? =
      withContext(Dispatchers.IO) {
        if (!mediaUrl.startsWith("livo-media://", ignoreCase = true)) return@withContext null
        val assetId = mediaUrl.removePrefix("livo-media://").trim()
        if (assetId.isBlank()) return@withContext null
        val dir = File(context.cacheDir, "livo_media").apply { mkdirs() }
        val exts = listOf("gif", "webp", "png", "jpg", "mp4", "mp3", "wav", "m4a", "aac", "ogg")
        for (ext in exts) {
          val f = File(dir, "$assetId.$ext")
          if (f.exists() && f.length() > 0L) return@withContext f
        }
        val firestore = runCatching {
          if (!FirestoreAuthManager.isFirebaseInitialized(context)) return@runCatching null
          val dbId = runCatching { context.getString(com.example.R.string.firestore_database_id).trim() }.getOrDefault("")
          val projId = runCatching { com.google.firebase.FirebaseApp.getInstance().options.projectId.orEmpty() }.getOrDefault("")
          val useDefault = dbId.isBlank() || dbId.equals("(default)", ignoreCase = true) ||
            (projId == "livo-d83b1" && dbId.startsWith("ai-studio-"))
          if (useDefault) FirebaseFirestore.getInstance() else FirebaseFirestore.getInstance(dbId)
        }.getOrNull() ?: return@withContext null

        sharedResolveMutex.lock()
        try {
          for (ext in exts) {
            val f = File(dir, "$assetId.$ext")
            if (f.exists() && f.length() > 0L) return@withContext f
          }
          val assetSnap = firestore.collection("media_assets").document(assetId).get().await()
          if (!assetSnap.exists()) return@withContext null
          val assetType = assetSnap.getString("mediaType").orEmpty()
          val assetMime = assetSnap.getString("mimeType").orEmpty().lowercase()
          val resolvedExt = when {
            assetType.equals("AUDIO", ignoreCase = true) -> when {
              assetMime.contains("wav") -> "wav"
              assetMime.contains("ogg") -> "ogg"
              assetMime.contains("aac") -> "aac"
              assetMime.contains("m4a") || assetMime.contains("mp4") -> "m4a"
              else -> "mp3"
            }
            assetType.equals("VIDEO", ignoreCase = true) -> "mp4"
            assetMime == "image/gif" -> "gif"
            assetMime == "image/webp" -> "webp"
            assetMime == "image/png" -> "png"
            else -> "jpg"
          }
          val finalTarget = File(dir, "$assetId.$resolvedExt")
          if (finalTarget.exists() && finalTarget.length() > 0L) return@withContext finalTarget

          val chunksSnap = firestore.collection("media_assets").document(assetId)
            .collection("chunks")
            .whereEqualTo("assetId", assetId)
            .get()
            .await()
          val ordered = chunksSnap.documents.mapNotNull { doc ->
            val idx = (doc.get("index") as? Number)?.toInt() ?: doc.id.toIntOrNull() ?: return@mapNotNull null
            val b64 = doc.getString("data") ?: return@mapNotNull null
            idx to b64
          }.sortedBy { it.first }
          if (ordered.isEmpty()) return@withContext null

          val tmpFile = File(dir, "$assetId.$resolvedExt.tmp")
          FileOutputStream(tmpFile).use { fos ->
            ordered.forEach { (_, b64) -> fos.write(Base64.decode(b64, Base64.DEFAULT)) }
          }
          tmpFile.renameTo(finalTarget)
          finalTarget
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.w(TAG, "resolveCachedOrDownloadMediaFile($assetId) failed: ${e.message}")
          null
        } finally {
          sharedResolveMutex.unlock()
        }
      }
  }

  private val _uploadProgress = MutableStateFlow<Map<String, MediaUploadProgress>>(emptyMap())
  val uploadProgress: StateFlow<Map<String, MediaUploadProgress>> = _uploadProgress.asStateFlow()

  private val inFlightKeys = ConcurrentHashMap.newKeySet<String>()
  private val uploadMutex = Mutex()
  private val cacheDir: File by lazy {
    File(context.cacheDir, "livo_media").apply { mkdirs() }
  }

  fun clearProgress(uploadId: String) {
    _uploadProgress.update { it - uploadId }
  }

  private fun emitProgress(progress: MediaUploadProgress) {
    _uploadProgress.update { it + (progress.uploadId to progress) }
  }

  suspend fun inspectUri(uri: Uri, preferredTypeHint: String? = null): Result<MediaInspection> =
    withContext(Dispatchers.IO) {
      try {
        val resolver = context.contentResolver
        var mimeType = resolver.getType(uri)?.lowercase().orEmpty()
        var displayName = "media_${System.currentTimeMillis()}"
        var size = -1L

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
          ?.use { cursor ->
            if (cursor.moveToFirst()) {
              val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
              val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
              if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
              if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
          }

        if (size <= 0L) {
          runCatching {
            resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
              if (afd.length > 0) size = afd.length
            }
          }
        }

        val lowerName = displayName.lowercase()
        val isVideo = when {
          mimeType.startsWith("video/") -> true
          mimeType.startsWith("image/") -> false
          lowerName.endsWith(".mp4") || lowerName.endsWith(".mov") || lowerName.endsWith(".webm") || lowerName.endsWith(".3gp") || lowerName.endsWith(".mkv") -> true
          lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") || lowerName.endsWith(".png") || lowerName.endsWith(".webp") || lowerName.endsWith(".heic") || lowerName.endsWith(".heif") -> false
          preferredTypeHint == "VIDEO" -> true
          else -> false
        }

        if (mimeType.isBlank()) {
          mimeType = if (isVideo) "video/mp4" else "image/jpeg"
        }

        val mediaType = if (isVideo) "VIDEO" else "IMAGE"
        if (mediaType == "IMAGE" && mimeType !in ALLOWED_IMAGE_MIME && !mimeType.startsWith("image/")) {
          return@withContext Result.failure(IllegalArgumentException("Unsupported image format: $mimeType"))
        }
        if (mediaType == "VIDEO" && mimeType !in ALLOWED_VIDEO_MIME && !mimeType.startsWith("video/")) {
          return@withContext Result.failure(IllegalArgumentException("Unsupported video format: $mimeType"))
        }

        var durationSec = if (mediaType == "VIDEO") 0 else 5
        var width = 0
        var height = 0

        if (mediaType == "VIDEO") {
          val retriever = MediaMetadataRetriever()
          try {
            retriever.setDataSource(context, uri)
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            durationSec = ((durMs + 500L) / 1000L).toInt().coerceAtLeast(1)
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
          } catch (e: Exception) {
            Log.w(TAG, "Video metadata inspection fallback: ${e.message}")
            if (durationSec <= 0) durationSec = 10
          } finally {
            runCatching { retriever.release() }
          }
        } else {
          val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
          resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
          width = opts.outWidth
          height = opts.outHeight
          if (size <= 0L) {
            resolver.openInputStream(uri)?.use { stream ->
              val buffer = ByteArray(8192)
              var total = 0L
              while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                total += read
              }
              size = total
            }
          }
        }

        if (size <= 0L) {
          return@withContext Result.failure(IllegalArgumentException("Selected file is empty or unreadable."))
        }

        Result.success(
          MediaInspection(
            uri = uri,
            mediaType = mediaType,
            mimeType = mimeType,
            displayName = displayName,
            byteSize = size,
            durationSec = durationSec,
            width = width,
            height = height
          )
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Unable to inspect media uri=$uri (${e::class.java.simpleName}: ${e.message})", e)
        Result.failure(IllegalStateException("Unable to inspect media file (${e::class.java.simpleName}): ${e.message ?: "Unknown error"}", e))
      }
    }

  suspend fun uploadMedia(
    uploadId: String,
    uri: Uri,
    config: StorySystemConfigEntity = StorySystemConfigEntity(),
    preferredTypeHint: String? = null
  ): Result<UploadedMediaResult> = withContext(Dispatchers.IO) {
    val dedupeKey = "${uploadId}_${uri}"
    if (!inFlightKeys.add(dedupeKey)) {
      return@withContext Result.failure(IllegalStateException("Upload already in progress."))
    }

    try {
      emitProgress(
        MediaUploadProgress(
          uploadId = uploadId,
          progress = 0.04f,
          stage = "VALIDATING"
        )
      )

      val inspection = inspectUri(uri, preferredTypeHint).getOrElse { err ->
        emitProgress(
          MediaUploadProgress(
            uploadId = uploadId,
            progress = 0f,
            stage = "FAILED",
            errorMessage = err.message ?: "Validation failed"
          )
        )
        return@withContext Result.failure(err)
      }

      val maxBytes = if (inspection.mediaType == "VIDEO") {
        config.maxVideoSizeMb.coerceIn(1, 14) * 1024L * 1024L
      } else {
        config.maxImageSizeMb.coerceIn(1, 14) * 1024L * 1024L
      }

      if (inspection.mediaType == "VIDEO" && inspection.byteSize > maxBytes) {
        val mb = inspection.byteSize / (1024.0 * 1024.0)
        val msg = "Video is ${String.format("%.1f", mb)} MB (max ${config.maxVideoSizeMb.coerceIn(1, 14)} MB). Please trim or choose a shorter clip."
        emitProgress(MediaUploadProgress(uploadId, 0f, "FAILED", errorMessage = msg))
        return@withContext Result.failure(IllegalArgumentException(msg))
      }

      if (inspection.mediaType == "VIDEO" && inspection.durationSec > config.maxVideoSeconds) {
        val msg = "Video duration ${inspection.durationSec}s exceeds ${config.maxVideoSeconds}s limit."
        emitProgress(MediaUploadProgress(uploadId, 0f, "FAILED", errorMessage = msg))
        return@withContext Result.failure(IllegalArgumentException(msg))
      }

      emitProgress(
        MediaUploadProgress(
          uploadId = uploadId,
          progress = 0.12f,
          stage = "OPTIMIZING"
        )
      )

      val (payloadBytes, finalMime, thumbBase64) = if (inspection.mediaType == "IMAGE") {
        prepareImagePayload(uri, inspection.mimeType)
      } else {
        prepareVideoPayload(uri, inspection)
      }

      if (payloadBytes.isEmpty()) {
        val msg = "Failed to read media bytes from selected file."
        emitProgress(MediaUploadProgress(uploadId, 0f, "FAILED", errorMessage = msg))
        return@withContext Result.failure(IllegalStateException(msg))
      }

      val assetId = "asset_${UUID.randomUUID().toString().replace("-", "").take(20)}"
      val ext = when {
        inspection.mediaType == "VIDEO" -> "mp4"
        finalMime == "image/gif" -> "gif"
        finalMime == "image/webp" -> "webp"
        finalMime == "image/png" -> "png"
        else -> "jpg"
      }
      // Persist locally in cache immediately so local creator playback is instant
      val cachedFile = File(cacheDir, "$assetId.$ext")
      FileOutputStream(cachedFile).use { it.write(payloadBytes) }

      val firestore = firestoreProvider()
      val uid = authUidProvider()

      if (firestore == null || uid == null) {
        val msg = "Cloud authentication is required to upload media. Please sign in and retry."
        emitProgress(MediaUploadProgress(uploadId, 0f, "FAILED", errorMessage = msg))
        return@withContext Result.failure(IllegalStateException(msg))
      }

      val totalBytes = payloadBytes.size.toLong()
      val totalChunks = max(1, ceil(payloadBytes.size / CHUNK_RAW_BYTES.toDouble()).toInt())
      if (totalChunks > MAX_CHUNKS) {
        val msg = "Processed media exceeds cloud chunk limit ($totalChunks/$MAX_CHUNKS)."
        emitProgress(MediaUploadProgress(uploadId, 0f, "FAILED", errorMessage = msg))
        return@withContext Result.failure(IllegalArgumentException(msg))
      }

      val assetRef = firestore.collection("media_assets").document(assetId)
      val thumbDataUri = if (thumbBase64.isNotBlank()) "data:image/jpeg;base64,$thumbBase64" else ""

      // Create uploading header
      assetRef.set(
        mapOf(
          "assetId" to assetId,
          "ownerId" to uid,
          "mediaType" to inspection.mediaType,
          "mimeType" to finalMime,
          "totalChunks" to totalChunks,
          "totalBytes" to totalBytes,
          "durationSec" to inspection.durationSec,
          "thumbnailBase64" to thumbDataUri.take(280000),
          "status" to "UPLOADING",
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp()
        )
      ).await()

      var uploadedBytes = 0L
      for (chunkIndex in 0 until totalChunks) {
        val start = chunkIndex * CHUNK_RAW_BYTES
        val end = minOf(payloadBytes.size, start + CHUNK_RAW_BYTES)
        val slice = payloadBytes.copyOfRange(start, end)
        val encoded = Base64.encodeToString(slice, Base64.NO_WRAP)

        var lastError: Exception? = null
        var uploadedChunk = false
        for (attempt in 1..3) {
          try {
            assetRef.collection("chunks").document(chunkIndex.toString())
              .set(
                mapOf(
                  "assetId" to assetId,
                  "index" to chunkIndex,
                  "data" to encoded
                )
              ).await()
            uploadedChunk = true
            break
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            lastError = e
            delay(350L * attempt)
          }
        }
        if (!uploadedChunk) {
          val msg = lastError?.message ?: "Network interrupted during chunk $chunkIndex"
          emitProgress(
            MediaUploadProgress(
              uploadId = uploadId,
              progress = (uploadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0.15f, 0.9f),
              stage = "FAILED",
              bytesUploaded = uploadedBytes,
              totalBytes = totalBytes,
              errorMessage = "Upload interrupted: $msg"
            )
          )
          return@withContext Result.failure(lastError ?: IllegalStateException(msg))
        }

        uploadedBytes += slice.size
        val pct = 0.15f + 0.80f * (uploadedBytes.toFloat() / totalBytes.toFloat())
        emitProgress(
          MediaUploadProgress(
            uploadId = uploadId,
            progress = pct.coerceIn(0.15f, 0.95f),
            stage = "UPLOADING",
            bytesUploaded = uploadedBytes,
            totalBytes = totalBytes
          )
        )
      }

      emitProgress(
        MediaUploadProgress(
          uploadId = uploadId,
          progress = 0.97f,
          stage = "COMMITTING",
          bytesUploaded = totalBytes,
          totalBytes = totalBytes
        )
      )

      assetRef.update(
        mapOf(
          "status" to "READY",
          "updatedAt" to FieldValue.serverTimestamp()
        )
      ).await()

      val result = UploadedMediaResult(
        assetId = assetId,
        mediaUrl = "livo-media://$assetId",
        thumbnailUrl = thumbDataUri,
        mediaType = inspection.mediaType,
        mimeType = finalMime,
        byteSize = totalBytes,
        durationSec = inspection.durationSec
      )

      emitProgress(
        MediaUploadProgress(
          uploadId = uploadId,
          progress = 1f,
          stage = "COMPLETED",
          bytesUploaded = totalBytes,
          totalBytes = totalBytes
        )
      )
      Result.success(result)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Media upload failed: ${e.message}", e)
      emitProgress(
        MediaUploadProgress(
          uploadId = uploadId,
          progress = 0f,
          stage = "FAILED",
          errorMessage = e.message ?: "Upload failed. Please retry."
        )
      )
      Result.failure(e)
    } finally {
      inFlightKeys.remove(dedupeKey)
    }
  }

  /**
   * Processes and compresses a selected/cropped image via EXIF rotation, downscaling, and iterative
   * JPEG compression into a Firestore-safe Base64 data URI strictly under each preset's byte limit.
   */
  suspend fun encodeImageWithPreset(
    uri: Uri,
    preset: LivoImagePreset
  ): Result<EncodedImageResult> = withContext(Dispatchers.IO) {
    authUidProvider()
      ?: return@withContext Result.failure(IllegalStateException("Authentication required before uploading media."))

    val inspection = inspectUri(uri, preferredTypeHint = "IMAGE").getOrElse { err ->
      return@withContext Result.failure(err)
    }
    if (inspection.mediaType != "IMAGE") {
      return@withContext Result.failure(IllegalArgumentException("Please select an image file."))
    }

    LivoImageProcessor.processUriToBase64(context, uri, preset)
  }

  suspend fun uploadImageToCloudStorage(
    uri: Uri,
    folder: String,
    prefix: String = "img"
  ): Result<String> = withContext(Dispatchers.IO) {
    val f = folder.lowercase()
    val p = prefix.lowercase()
    val preset = when {
      f.contains("avatar") || f.contains("profile") || p == "dp" && !f.contains("room") -> LivoImagePreset.PROFILE_PHOTO
      f.contains("room") && (p.contains("wallpaper") || p.contains("bg")) -> com.example.data.media.LivoImagePreset.ROOM_WALLPAPER
      f.contains("room") && (p.contains("cover") || p.contains("banner")) -> LivoImagePreset.ROOM_COVER
      f.contains("room") -> LivoImagePreset.ROOM_DP
      f.contains("theme") || f.contains("background") || p.contains("bg") -> LivoImagePreset.APP_BACKGROUND
      f.contains("agenc") || p.contains("logo") -> LivoImagePreset.AGENCY_LOGO
      else -> LivoImagePreset.CHAT_IMAGE
    }
    encodeImageWithPreset(uri, preset).map { it.dataUri }
  }

  private fun prepareImagePayload(uri: Uri, originalMime: String): Triple<ByteArray, String, String> {
    val resolver = context.contentResolver
    val tempSourceFile = File(cacheDir, "tmp_img_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}")
    try {
      val inputStream = resolver.openInputStream(uri)
        ?: throw IllegalStateException("ContentResolver.openInputStream returned null for uri=$uri")
      val copiedBytes = inputStream.use { input ->
        FileOutputStream(tempSourceFile).use { output ->
          input.copyTo(output, bufferSize = 16 * 1024)
        }
      }
      if (copiedBytes <= 0L || !tempSourceFile.exists()) {
        throw IllegalStateException("Copied 0 bytes from uri=$uri")
      }

      // Preserve raw animated GIF / WEBP / transparent PNG when compact enough
      if (originalMime in setOf("image/gif", "image/webp", "image/png") && tempSourceFile.length() <= 3_000_000L) {
        val rawBytes = tempSourceFile.readBytes()
        if (rawBytes.isNotEmpty()) {
          val thumbB64 = runCatching {
            val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
            if (bmp != null) {
              val scale = 220f / max(bmp.width, bmp.height).coerceAtLeast(1).toFloat()
              val tb = Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1), true)
              val baos = ByteArrayOutputStream()
              tb.compress(Bitmap.CompressFormat.PNG, 85, baos)
              if (tb != bmp) tb.recycle()
              bmp.recycle()
              Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            } else ""
          }.getOrDefault("")
          return Triple(rawBytes, originalMime, thumbB64)
        }
      }

      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeFile(tempSourceFile.absolutePath, bounds)

      val maxDecodeDim = 2048
      var sampleSize = 1
      if (bounds.outWidth > 0 && bounds.outHeight > 0) {
        while ((bounds.outWidth / sampleSize) > maxDecodeDim || (bounds.outHeight / sampleSize) > maxDecodeDim) {
          sampleSize *= 2
        }
      }

      val decodeOpts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }
      var bitmap: Bitmap? = if (bounds.outWidth > 0 && bounds.outHeight > 0) {
        BitmapFactory.decodeFile(tempSourceFile.absolutePath, decodeOpts)
      } else {
        null
      }

      if (bitmap != null) {
        val orientation = runCatching {
          ExifInterface(tempSourceFile).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
          )
        }.onFailure { err ->
          Log.w(TAG, "EXIF read failed for ${tempSourceFile.name}: ${err::class.java.simpleName}: ${err.message}", err)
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
          val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
          if (rotated != bitmap) bitmap.recycle()
          bitmap = rotated
        }
      } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        // Fallback for HEIC / HEIF / WebP variants via Android 9+ ImageDecoder (EXIF auto-applied)
        val source = ImageDecoder.createSource(tempSourceFile)
        bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
          decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
          val srcW = info.size.width.coerceAtLeast(1)
          val srcH = info.size.height.coerceAtLeast(1)
          val longest = max(srcW, srcH)
          if (longest > maxDecodeDim) {
            val scale = maxDecodeDim.toFloat() / longest.toFloat()
            decoder.setTargetSize(
              (srcW * scale).toInt().coerceAtLeast(1),
              (srcH * scale).toInt().coerceAtLeast(1)
            )
          }
        }
      }

      val resolvedBitmap = bitmap ?: return Triple(ByteArray(0), "image/jpeg", "")
      var workingBitmap = resolvedBitmap

      val maxUploadDim = 1440
      val longest = max(workingBitmap.width, workingBitmap.height)
      if (longest > maxUploadDim) {
        val scale = maxUploadDim.toFloat() / longest.toFloat()
        val targetW = (workingBitmap.width * scale).toInt().coerceAtLeast(1)
        val targetH = (workingBitmap.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(workingBitmap, targetW, targetH, true)
        if (scaled != workingBitmap) workingBitmap.recycle()
        workingBitmap = scaled
      }

      val preservePng = originalMime == "image/png"
      var quality = 86
      var outBytes: ByteArray
      do {
        val baos = ByteArrayOutputStream()
        if (preservePng) {
          workingBitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
          outBytes = baos.toByteArray()
          break
        } else {
          workingBitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
          outBytes = baos.toByteArray()
          quality -= 8
        }
      } while (outBytes.size > 1_800_000 && quality >= 50)

      // Generate compact 260px thumbnail
      val thumbScale = 260f / max(workingBitmap.width, workingBitmap.height).coerceAtLeast(1).toFloat()
      val tw = (workingBitmap.width * thumbScale).toInt().coerceAtLeast(1)
      val th = (workingBitmap.height * thumbScale).toInt().coerceAtLeast(1)
      val thumbBmp = Bitmap.createScaledBitmap(workingBitmap, tw, th, true)
      val thumbOut = ByteArrayOutputStream()
      thumbBmp.compress(if (preservePng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 72, thumbOut)
      val thumbBase64 = Base64.encodeToString(thumbOut.toByteArray(), Base64.NO_WRAP)

      if (thumbBmp != workingBitmap) thumbBmp.recycle()
      workingBitmap.recycle()

      return Triple(outBytes, if (preservePng) "image/png" else "image/jpeg", thumbBase64)
    } catch (t: Throwable) {
      Log.e(TAG, "prepareImagePayload failed for uri=$uri mime=$originalMime (${t::class.java.simpleName}: ${t.message})", t)
      throw t
    } finally {
      runCatching { tempSourceFile.delete() }
    }
  }

  private fun prepareVideoPayload(uri: Uri, inspection: MediaInspection): Triple<ByteArray, String, String> {
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
    var thumbBase64 = ""
    val retriever = MediaMetadataRetriever()
    try {
      retriever.setDataSource(context, uri)
      val frame = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        ?: retriever.getFrameAtTime(0L)
      if (frame != null) {
        val longest = max(frame.width, frame.height).coerceAtLeast(1)
        val scale = (320f / longest.toFloat()).coerceAtMost(1f)
        val thumbBmp = Bitmap.createScaledBitmap(
          frame,
          (frame.width * scale).toInt().coerceAtLeast(1),
          (frame.height * scale).toInt().coerceAtLeast(1),
          true
        )
        val baos = ByteArrayOutputStream()
        thumbBmp.compress(Bitmap.CompressFormat.JPEG, 76, baos)
        thumbBase64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        if (thumbBmp != frame) thumbBmp.recycle()
        frame.recycle()
      }
    } catch (e: Exception) {
      Log.w(TAG, "Video thumbnail extraction warning: ${e.message}")
    } finally {
      runCatching { retriever.release() }
    }
    return Triple(bytes, inspection.mimeType, thumbBase64)
  }

  suspend fun resolvePlayableFile(mediaUrl: String, mediaTypeHint: String = "VIDEO"): File? =
    withContext(Dispatchers.IO) {
      if (mediaUrl.isBlank()) return@withContext null
      if (mediaUrl.startsWith("file://")) {
        val f = File(Uri.parse(mediaUrl).path.orEmpty())
        return@withContext if (f.exists()) f else null
      }
      if (!mediaUrl.startsWith("livo-media://")) {
        return@withContext null
      }
      val assetId = mediaUrl.removePrefix("livo-media://").trim()
      if (assetId.isBlank()) return@withContext null

      val candidateExts = if (mediaTypeHint.equals("IMAGE", ignoreCase = true)) {
        listOf("gif", "webp", "png", "jpg", "mp4")
      } else {
        listOf("mp4", "gif", "webp", "png", "jpg")
      }
      for (candidateExt in candidateExts) {
        val candidateFile = File(cacheDir, "$assetId.$candidateExt")
        if (candidateFile.exists() && candidateFile.length() > 0L) {
          return@withContext candidateFile
        }
      }

      val firestore = firestoreProvider() ?: return@withContext null
      try {
        uploadMutex.lock()
        // Re-check cache after lock
        for (candidateExt in candidateExts) {
          val candidateFile = File(cacheDir, "$assetId.$candidateExt")
          if (candidateFile.exists() && candidateFile.length() > 0L) {
            return@withContext candidateFile
          }
        }

        val assetSnap = firestore.collection("media_assets").document(assetId).get().await()
        if (!assetSnap.exists()) return@withContext null
        val assetType = assetSnap.getString("mediaType") ?: mediaTypeHint
        val assetMime = assetSnap.getString("mimeType").orEmpty().lowercase()
        val resolvedExt = when {
          assetType.equals("VIDEO", ignoreCase = true) -> "mp4"
          assetMime == "image/gif" -> "gif"
          assetMime == "image/webp" -> "webp"
          assetMime == "image/png" -> "png"
          assetType.equals("IMAGE", ignoreCase = true) -> "jpg"
          else -> "mp4"
        }
        val finalTarget = File(cacheDir, "$assetId.$resolvedExt")
        if (finalTarget.exists() && finalTarget.length() > 0L) return@withContext finalTarget

        val chunksSnap = firestore.collection("media_assets").document(assetId)
          .collection("chunks")
          .whereEqualTo("assetId", assetId)
          .get()
          .await()

        val ordered = chunksSnap.documents
          .mapNotNull { doc ->
            val idx = (doc.get("index") as? Number)?.toInt() ?: doc.id.toIntOrNull() ?: return@mapNotNull null
            val b64 = doc.getString("data") ?: return@mapNotNull null
            idx to b64
          }
          .sortedBy { it.first }

        if (ordered.isEmpty()) return@withContext null

        val tmpFile = File(cacheDir, "$assetId.$resolvedExt.tmp")
        FileOutputStream(tmpFile).use { fos ->
          ordered.forEach { (_, b64) ->
            val decoded = Base64.decode(b64, Base64.DEFAULT)
            fos.write(decoded)
          }
        }
        tmpFile.renameTo(finalTarget)
        finalTarget
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Failed to reassemble media $assetId: ${e.message}", e)
        null
      } finally {
        if (uploadMutex.isLocked) uploadMutex.unlock()
      }
    }

  suspend fun inspectGiftIconUri(uri: Uri): Result<MediaInspection> = withContext(Dispatchers.IO) {
    val info = inspectUri(uri, preferredTypeHint = "IMAGE").getOrElse { return@withContext Result.failure(it) }
    val error = validateGiftIconFile(info.mimeType, info.displayName, info.byteSize)
    if (error != null) return@withContext Result.failure(IllegalArgumentException(error))
    Result.success(info)
  }

  suspend fun inspectGiftVideoUri(uri: Uri): Result<MediaInspection> = withContext(Dispatchers.IO) {
    val info = inspectUri(uri, preferredTypeHint = "VIDEO").getOrElse { return@withContext Result.failure(it) }
    val error = validateGiftVideoFile(info.mimeType, info.displayName, info.byteSize)
    if (error != null) return@withContext Result.failure(IllegalArgumentException(error))
    Result.success(info)
  }

  suspend fun uploadGiftIcon(uri: Uri): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
    try {
      val info = inspectGiftIconUri(uri).getOrElse { return@withContext Result.failure(it) }
      val resolver = context.contentResolver
      val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
        ?: return@withContext Result.failure(IllegalStateException("Unable to read selected icon file."))
      val err = validateGiftIconFile(info.mimeType, info.displayName, rawBytes.size.toLong())
      if (err != null) return@withContext Result.failure(IllegalArgumentException(err))

      val ext = when {
        info.mimeType.contains("gif") || info.displayName.endsWith(".gif", true) -> "gif"
        info.mimeType.contains("webp") || info.displayName.endsWith(".webp", true) -> "webp"
        else -> "png"
      }
      val resolvedMime = when (ext) {
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        else -> "image/png"
      }

      // Prefer Firebase Storage when signed in; fall back to inline base64 data URI (< 700 KB)
      val uid = authUidProvider()
      if (!uid.isNullOrBlank() && FirestoreAuthManager.isFirebaseInitialized(context)) {
        val storageUpload = runCatching {
          val path = "gifts/$uid/icon_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.$ext"
          val ref = FirebaseStorage.getInstance().reference.child(path)
          val metadata = StorageMetadata.Builder().setContentType(resolvedMime).build()
          ref.putBytes(rawBytes, metadata).await()
          ref.downloadUrl.await().toString()
        }
        storageUpload.getOrNull()?.takeIf { it.isNotBlank() }?.let { url ->
          return@withContext Result.success(url to resolvedMime)
        }
      }

      val b64 = Base64.encodeToString(rawBytes, Base64.NO_WRAP)
      Result.success("data:$resolvedMime;base64,$b64" to resolvedMime)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "uploadGiftIcon failed: ${e.message}", e)
      Result.failure(e)
    }
  }

  suspend fun uploadGiftVideoToStorage(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
    try {
      val info = inspectGiftVideoUri(uri).getOrElse { return@withContext Result.failure(it) }
      val uid = authUidProvider()
      if (uid.isNullOrBlank() || !FirestoreAuthManager.isFirebaseInitialized(context)) {
        return@withContext Result.failure(
          IllegalStateException("Sign in to Firebase to upload gift videos to Firebase Storage.")
        )
      }
      val resolver = context.contentResolver
      val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
        ?: return@withContext Result.failure(IllegalStateException("Unable to read selected MP4 video."))
      val sizeErr = validateGiftVideoFile("video/mp4", info.displayName, rawBytes.size.toLong())
      if (sizeErr != null) return@withContext Result.failure(IllegalArgumentException(sizeErr))

      val path = "gifts/$uid/video_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.mp4"
      val ref = FirebaseStorage.getInstance().reference.child(path)
      val metadata = StorageMetadata.Builder().setContentType("video/mp4").build()
      ref.putBytes(rawBytes, metadata).await()
      val downloadUrl = ref.downloadUrl.await().toString()
      if (downloadUrl.isBlank()) {
        return@withContext Result.failure(IllegalStateException("Firebase Storage did not return a download URL."))
      }
      Result.success(downloadUrl)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "uploadGiftVideoToStorage failed: ${e.message}", e)
      Result.failure(IllegalStateException("Gift video upload failed: ${e.message ?: "Storage error"}"))
    }
  }

  suspend fun uploadEntryVideoToStorage(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
    try {
      val info = inspectGiftVideoUri(uri).getOrElse { return@withContext Result.failure(it) }
      val uid = authUidProvider()
      if (uid.isNullOrBlank() || !FirestoreAuthManager.isFirebaseInitialized(context)) {
        return@withContext Result.failure(
          IllegalStateException("Sign in to Firebase to upload entry videos to Firebase Storage.")
        )
      }
      val resolver = context.contentResolver
      val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
        ?: return@withContext Result.failure(IllegalStateException("Unable to read selected MP4 video."))
      val sizeErr = validateGiftVideoFile("video/mp4", info.displayName, rawBytes.size.toLong())
      if (sizeErr != null) return@withContext Result.failure(IllegalArgumentException(sizeErr))

      val path = "entries/$uid/entry_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.mp4"
      val ref = FirebaseStorage.getInstance().reference.child(path)
      val metadata = StorageMetadata.Builder().setContentType("video/mp4").build()
      ref.putBytes(rawBytes, metadata).await()
      val downloadUrl = ref.downloadUrl.await().toString()
      if (downloadUrl.isBlank()) {
        return@withContext Result.failure(IllegalStateException("Firebase Storage did not return a download URL."))
      }
      Result.success(downloadUrl)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "uploadEntryVideoToStorage failed: ${e.message}", e)
      Result.failure(IllegalStateException("Entry video upload failed: ${e.message ?: "Storage error"}"))
    }
  }
}
