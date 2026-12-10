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
import com.example.data.model.MediaUploadProgress
import com.example.data.model.StorySystemConfigEntity
import com.example.data.model.UploadedMediaResult
import com.google.firebase.Firebase
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.storage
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
    private const val MAX_CHUNKS = 36 // ~15 MB max encoded
    private val ALLOWED_IMAGE_MIME = setOf(
      "image/jpeg", "image/jpg", "image/png", "image/webp", "image/heic", "image/heif", "image/gif"
    )
    private val ALLOWED_VIDEO_MIME = setOf(
      "video/mp4", "video/3gpp", "video/webm", "video/quicktime", "video/x-matroska", "video/mpeg"
    )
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
              size = stream.readBytes().size.toLong()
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
   * Uploads a cropped/selected image to Firebase Cloud Storage and returns its verified HTTPS download URL.
   * Never falls back to local file/content/Base64 URIs so cross-device images always load consistently.
   */
  suspend fun uploadImageToCloudStorage(
    uri: Uri,
    folder: String,
    prefix: String = "img"
  ): Result<String> = withContext(Dispatchers.IO) {
    val uid = authUidProvider()
      ?: return@withContext Result.failure(IllegalStateException("Authentication required before uploading media."))

    val inspection = inspectUri(uri, preferredTypeHint = "IMAGE").getOrElse { err ->
      return@withContext Result.failure(err)
    }
    if (inspection.mediaType != "IMAGE") {
      return@withContext Result.failure(IllegalArgumentException("Please select an image file."))
    }

    val (payloadBytes, finalMime, _) = prepareImagePayload(uri, inspection.mimeType)
    if (payloadBytes.isEmpty()) {
      return@withContext Result.failure(IllegalStateException("Unable to read selected image bytes."))
    }
    if (payloadBytes.size > 10 * 1024 * 1024) {
      return@withContext Result.failure(IllegalArgumentException("Image exceeds 10 MB upload limit."))
    }

    val safeFolder = folder.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "media" }
    val safePrefix = prefix.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "img" }
    val ext = when (finalMime) {
      "image/png" -> "png"
      "image/webp" -> "webp"
      "image/gif" -> "gif"
      else -> "jpg"
    }
    val objectPath = "$safeFolder/$uid/${safePrefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}.$ext"

    return@withContext try {
      val storageRef = Firebase.storage.reference.child(objectPath)
      val metadata = StorageMetadata.Builder()
        .setContentType(finalMime)
        .setCustomMetadata("ownerUid", uid)
        .build()
      storageRef.putBytes(payloadBytes, metadata).await()
      val downloadUrl = storageRef.downloadUrl.await().toString()
      if (!downloadUrl.startsWith("https://", ignoreCase = true)) {
        return@withContext Result.failure(IllegalStateException("Storage did not return a valid HTTPS URL."))
      }
      Result.success(downloadUrl)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Cloud Storage upload failed at $objectPath: ${e.message}", e)
      Result.failure(IllegalStateException("Cloud upload failed: ${e.message ?: e::class.java.simpleName}", e))
    }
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

      val ext = if (mediaTypeHint.equals("IMAGE", ignoreCase = true)) "jpg" else "mp4"
      val localTarget = File(cacheDir, "$assetId.$ext")
      if (localTarget.exists() && localTarget.length() > 0L) {
        return@withContext localTarget
      }

      // Check alternate extension in cache
      val altExt = if (ext == "mp4") "jpg" else "mp4"
      val altTarget = File(cacheDir, "$assetId.$altExt")
      if (altTarget.exists() && altTarget.length() > 0L) {
        return@withContext altTarget
      }

      val firestore = firestoreProvider() ?: return@withContext null
      try {
        uploadMutex.lock()
        // Re-check cache after lock
        if (localTarget.exists() && localTarget.length() > 0L) return@withContext localTarget

        val assetSnap = firestore.collection("media_assets").document(assetId).get().await()
        if (!assetSnap.exists()) return@withContext null
        val assetType = assetSnap.getString("mediaType") ?: mediaTypeHint
        val resolvedExt = if (assetType.equals("IMAGE", ignoreCase = true)) "jpg" else "mp4"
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
}
