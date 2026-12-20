package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.exifinterface.media.ExifInterface
import com.example.ui.theme.LivoViolet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

private const val TAG = "ImageCropDialog"
private const val MAX_DECODE_DIMENSION_PX = 2048

/**
 * In-app interactive image cropper with pinch-zoom, pan, rotate, and square/circle frame overlay.
 * Immediately copies the Photo Picker URI via ContentResolver.openInputStream(uri) into cacheDir,
 * downscales via inSampleSize to <= 2048px, applies EXIF orientation, and writes a compressed JPEG to cacheDir.
 */
@Composable
fun ImageCropDialog(
  sourceUri: Uri,
  title: String = "Crop Image",
  isCircularPreview: Boolean = true,
  aspectRatio: Float = 1f, // width / height
  outputMaxPx: Int = 1080,
  fullScreenPreview: Boolean = false,
  onCropped: (Uri) -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var cachedSourceFile by remember(sourceUri) { mutableStateOf<File?>(null) }
  var baseOrientedBitmap by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
  var loadedBitmap by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
  var loadError by remember(sourceUri) { mutableStateOf<String?>(null) }
  var isSaving by remember { mutableStateOf(false) }

  var scale by remember { mutableStateOf(1f) }
  var offsetX by remember { mutableStateOf(0f) }
  var offsetY by remember { mutableStateOf(0f) }
  var extraRotation by remember { mutableStateOf(0f) }
  var boxSize by remember { mutableStateOf(IntSize.Zero) }

  DisposableEffect(sourceUri) {
    onDispose {
      cachedSourceFile?.let { file ->
        runCatching { file.delete() }
      }
    }
  }

  LaunchedEffect(sourceUri) {
    loadError = null
    baseOrientedBitmap = null
    loadedBitmap = null
    extraRotation = 0f
    try {
      val (tempFile, orientedBitmap) = withContext(Dispatchers.IO) {
        val copiedFile = copyUriStreamToCacheTempFile(context, sourceUri)
        val bitmap = decodeAndOrientTempImageFile(
          tempFile = copiedFile,
          mimeHint = context.contentResolver.getType(sourceUri),
          maxDimensionPx = MAX_DECODE_DIMENSION_PX
        )
        copiedFile to bitmap
      }
      cachedSourceFile = tempFile
      baseOrientedBitmap = orientedBitmap
      loadedBitmap = orientedBitmap
      scale = 1f
      offsetX = 0f
      offsetY = 0f
    } catch (ce: CancellationException) {
      throw ce
    } catch (err: Throwable) {
      Log.e(
        TAG,
        "Failed to load image for cropping: uri=$sourceUri (${err::class.java.simpleName}: ${err.message})",
        err
      )
      loadError = "${err::class.java.simpleName}: ${err.message ?: "Unable to decode selected image"}"
    }
  }

  LaunchedEffect(baseOrientedBitmap, extraRotation) {
    val base = baseOrientedBitmap ?: return@LaunchedEffect
    val normalizedDeg = ((extraRotation % 360f) + 360f) % 360f
    if (normalizedDeg == 0f) {
      loadedBitmap = base
      scale = 1f
      offsetX = 0f
      offsetY = 0f
      return@LaunchedEffect
    }
    try {
      val rotated = withContext(Dispatchers.Default) {
        val matrix = Matrix().apply { postRotate(normalizedDeg) }
        Bitmap.createBitmap(base, 0, 0, base.width, base.height, matrix, true)
      }
      loadedBitmap = rotated
      scale = 1f
      offsetX = 0f
      offsetY = 0f
    } catch (ce: CancellationException) {
      throw ce
    } catch (err: Throwable) {
      Log.e(
        TAG,
        "Failed to rotate preview bitmap by $normalizedDeg deg (${err::class.java.simpleName}: ${err.message})",
        err
      )
      loadError = "${err::class.java.simpleName}: ${err.message ?: "Rotate failed"}"
    }
  }

  Dialog(
    onDismissRequest = { if (!isSaving) onDismiss() },
    properties = DialogProperties(
      usePlatformDefaultWidth = false,
      decorFitsSystemWindows = !fullScreenPreview
    )
  ) {
    if (fullScreenPreview) {
      val effectiveAspect = if (boxSize.width > 0 && boxSize.height > 0) {
        boxSize.width.toFloat() / boxSize.height.toFloat()
      } else aspectRatio

      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color.Black)
          .onSizeChanged { boxSize = it }
          .pointerInput(loadedBitmap) {
            detectTransformGestures { _, pan, zoom, _ ->
              val newScale = (scale * zoom).coerceIn(1f, 4.5f)
              val maxOffsetX = boxSize.width * 0.5f * (newScale - 1f).coerceAtLeast(0.35f)
              val maxOffsetY = boxSize.height * 0.5f * (newScale - 1f).coerceAtLeast(0.35f)
              scale = newScale
              offsetX = (offsetX + pan.x).coerceIn(-maxOffsetX, maxOffsetX)
              offsetY = (offsetY + pan.y).coerceIn(-maxOffsetY, maxOffsetY)
            }
          }
          .testTag("image_crop_dialog")
      ) {
        val bmp = loadedBitmap
        when {
          loadError != null -> Text(
            text = loadError!!,
            color = Color(0xFFFF6B6B),
            fontSize = 13.sp,
            modifier = Modifier
              .align(Alignment.Center)
              .padding(24.dp)
              .testTag("crop_error_text")
          )
          bmp == null -> CircularProgressIndicator(
            color = LivoViolet,
            modifier = Modifier.align(Alignment.Center)
          )
          else -> Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = "Full-screen wallpaper preview",
            contentScale = ContentScale.Crop,
            modifier = Modifier
              .fillMaxSize()
              .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offsetX
                translationY = offsetY
              }
          )
        }

        // Top overlay toolbar
        Surface(
          color = Color(0xAA070A16),
          modifier = Modifier
            .fillMaxWidth()
            .align(Alignment.TopCenter)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
              .fillMaxWidth()
              .statusBarsPadding()
              .padding(horizontal = 8.dp, vertical = 6.dp)
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(onClick = onDismiss, enabled = !isSaving) {
                Icon(Icons.Default.Close, contentDescription = "Cancel", tint = Color.White)
              }
              Column {
                Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                  "Pinch to zoom • Drag to reposition",
                  color = Color.White.copy(alpha = 0.72f),
                  fontSize = 11.sp
                )
              }
            }
            IconButton(
              onClick = { extraRotation = (extraRotation + 90f) % 360f },
              enabled = !isSaving && baseOrientedBitmap != null
            ) {
              Icon(Icons.Default.RotateRight, contentDescription = "Rotate", tint = Color.White)
            }
          }
        }

        // Bottom overlay controls
        Surface(
          color = Color(0xB8070A16),
          modifier = Modifier
            .fillMaxWidth()
            .align(Alignment.BottomCenter)
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .navigationBarsPadding()
              .padding(horizontal = 16.dp, vertical = 12.dp)
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
              Text("Zoom", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
              Slider(
                value = scale,
                onValueChange = { scale = it },
                valueRange = 1f..4f,
                modifier = Modifier
                  .weight(1f)
                  .padding(horizontal = 8.dp)
              )
              Text("${String.format("%.1fx", scale)}", color = Color.White, fontSize = 11.sp)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
              OutlinedButton(
                onClick = onDismiss,
                enabled = !isSaving,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
              ) {
                Text("Cancel", color = Color.White)
              }
              Button(
                onClick = {
                  val activeBmp = loadedBitmap ?: return@Button
                  isSaving = true
                  scope.launch {
                    val res = withContext(Dispatchers.IO) {
                      renderCroppedBitmapToFile(
                        context = context,
                        source = activeBmp,
                        boxSize = boxSize,
                        scale = scale,
                        offsetX = offsetX,
                        offsetY = offsetY,
                        aspectRatio = effectiveAspect,
                        outputMaxPx = outputMaxPx,
                        fillFullBox = true
                      )
                    }
                    isSaving = false
                    res.onSuccess { uri -> onCropped(uri) }
                      .onFailure { err ->
                        Log.e(
                          TAG,
                          "Failed to save full-screen wallpaper (${err::class.java.simpleName}: ${err.message})",
                          err
                        )
                        loadError = "${err::class.java.simpleName}: ${err.message ?: "Save failed"}"
                      }
                  }
                },
                enabled = !isSaving && loadedBitmap != null,
                colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
                modifier = Modifier
                  .weight(1f)
                  .heightIn(min = 48.dp)
                  .testTag("confirm_crop_button")
              ) {
                if (isSaving) {
                  CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                } else {
                  Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Apply Wallpaper", fontWeight = FontWeight.Bold)
                }
              }
            }
          }
        }
      }
      return@Dialog
    }

    Surface(
      shape = RoundedCornerShape(22.dp),
      color = Color(0xFF0E101E),
      border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
      modifier = Modifier
        .fillMaxWidth(0.95f)
        .wrapContentHeight()
        .testTag("image_crop_dialog")
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(16.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
          Row {
            IconButton(
              onClick = { extraRotation = (extraRotation + 90f) % 360f },
              enabled = !isSaving && baseOrientedBitmap != null
            ) {
              Icon(Icons.Default.RotateRight, contentDescription = "Rotate", tint = Color.White)
            }
            IconButton(onClick = onDismiss, enabled = !isSaving) {
              Icon(Icons.Default.Close, contentDescription = "Cancel", tint = Color.White.copy(alpha = 0.7f))
            }
          }
        }

        Text(
          "Drag to position • Pinch to zoom",
          color = Color.White.copy(alpha = 0.65f),
          fontSize = 12.sp
        )
        Spacer(modifier = Modifier.height(10.dp))

        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clipToBounds()
            .background(Color.Black, RoundedCornerShape(14.dp))
            .onSizeChanged { boxSize = it }
            .pointerInput(loadedBitmap) {
              detectTransformGestures { _, pan, zoom, _ ->
                val newScale = (scale * zoom).coerceIn(1f, 4.5f)
                val maxOffset = boxSize.width * 0.45f * newScale
                scale = newScale
                offsetX = (offsetX + pan.x).coerceIn(-maxOffset, maxOffset)
                offsetY = (offsetY + pan.y).coerceIn(-maxOffset, maxOffset)
              }
            }
        ) {
          val bmp = loadedBitmap
          if (loadError != null) {
            Text(
              text = loadError!!,
              color = Color(0xFFFF6B6B),
              fontSize = 13.sp,
              modifier = Modifier
                .padding(16.dp)
                .testTag("crop_error_text")
            )
          } else if (bmp == null) {
            CircularProgressIndicator(color = LivoViolet)
          } else {
            Image(
              bitmap = bmp.asImageBitmap(),
              contentDescription = "Crop preview",
              contentScale = ContentScale.Crop,
              modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                  scaleX = scale
                  scaleY = scale
                  translationX = offsetX
                  translationY = offsetY
                }
            )
            // Overlay guide frame
            Canvas(
              modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            ) {
              drawRect(Color.Black.copy(alpha = 0.55f))
              val frameW = if (aspectRatio >= 1f) size.width * 0.84f else size.height * 0.84f * aspectRatio
              val frameH = (frameW / aspectRatio).coerceAtMost(size.height * 0.84f)
              val left = (size.width - frameW) / 2f
              val top = (size.height - frameH) / 2f
              if (isCircularPreview && aspectRatio == 1f) {
                val radius = min(frameW, frameH) / 2f
                drawCircle(
                  color = Color.Transparent,
                  radius = radius,
                  center = center,
                  blendMode = BlendMode.Clear
                )
                drawCircle(
                  color = Color.White.copy(alpha = 0.85f),
                  radius = radius,
                  center = center,
                  style = Stroke(width = 2.dp.toPx())
                )
              } else {
                drawRect(
                  color = Color.Transparent,
                  topLeft = Offset(left, top),
                  size = Size(frameW, frameH),
                  blendMode = BlendMode.Clear
                )
                drawRect(
                  color = Color.White.copy(alpha = 0.85f),
                  topLeft = Offset(left, top),
                  size = Size(frameW, frameH),
                  style = Stroke(width = 2.dp.toPx())
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text("Zoom", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
          Slider(
            value = scale,
            onValueChange = { scale = it },
            valueRange = 1f..4f,
            modifier = Modifier
              .weight(1f)
              .padding(horizontal = 8.dp)
          )
        }

        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          OutlinedButton(
            onClick = onDismiss,
            enabled = !isSaving,
            modifier = Modifier.weight(1f)
          ) {
            Text("Cancel", color = Color.White)
          }
          Button(
            onClick = {
              val bmp = loadedBitmap ?: return@Button
              isSaving = true
              scope.launch {
                val res = withContext(Dispatchers.IO) {
                  renderCroppedBitmapToFile(
                    context = context,
                    source = bmp,
                    boxSize = boxSize,
                    scale = scale,
                    offsetX = offsetX,
                    offsetY = offsetY,
                    aspectRatio = aspectRatio,
                    outputMaxPx = outputMaxPx
                  )
                }
                isSaving = false
                res.onSuccess { uri -> onCropped(uri) }
                  .onFailure { err ->
                    Log.e(
                      TAG,
                      "Failed to save cropped image (${err::class.java.simpleName}: ${err.message})",
                      err
                    )
                    loadError = "${err::class.java.simpleName}: ${err.message ?: "Crop failed"}"
                  }
              }
            },
            enabled = !isSaving && loadedBitmap != null,
            colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
            modifier = Modifier
              .weight(1f)
              .testTag("confirm_crop_button")
          ) {
            if (isSaving) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
            } else {
              Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Use Photo", fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }
  }
}

/**
 * Copies the selected image stream strictly via [android.content.ContentResolver.openInputStream]
 * (never reading raw file paths) into a temporary file inside [Context.getCacheDir].
 */
internal fun copyUriStreamToCacheTempFile(context: Context, uri: Uri): File {
  val resolver = context.contentResolver
  val mimeType = runCatching { resolver.getType(uri)?.lowercase() }.getOrNull().orEmpty()
  val ext = when {
    mimeType.contains("png") -> "png"
    mimeType.contains("webp") -> "webp"
    mimeType.contains("heic") -> "heic"
    mimeType.contains("heif") -> "heif"
    mimeType.contains("jpeg") || mimeType.contains("jpg") -> "jpg"
    else -> "img"
  }

  val tempDir = File(context.cacheDir, "crop_source").apply { mkdirs() }
  val tempFile = File(tempDir, "src_${System.currentTimeMillis()}_${UUID.randomUUID()}.$ext")

  val inputStream = resolver.openInputStream(uri)
    ?: throw FileNotFoundException("ContentResolver.openInputStream returned null for uri=$uri (mime=${mimeType.ifBlank { "unknown" }})")

  try {
    val copiedBytes = inputStream.use { input ->
      FileOutputStream(tempFile).use { output ->
        input.copyTo(output, bufferSize = 16 * 1024)
      }
    }
    if (copiedBytes <= 0L || !tempFile.exists() || tempFile.length() <= 0L) {
      throw IOException("Selected image stream is empty (0 bytes) for uri=$uri")
    }
    return tempFile
  } catch (t: Throwable) {
    runCatching { tempFile.delete() }
    throw t
  }
}

/**
 * Decodes JPG, PNG, WEBP, and HEIC from a cached temp file, computes power-of-two inSampleSize
 * so the longest side is at most [maxDimensionPx] (default 2048px), applies EXIF orientation,
 * and falls back to ImageDecoder on Android 9+ for HEIC/WebP variants if needed.
 */
internal fun decodeAndOrientTempImageFile(
  tempFile: File,
  mimeHint: String? = null,
  maxDimensionPx: Int = MAX_DECODE_DIMENSION_PX
): Bitmap {
  if (!tempFile.exists() || tempFile.length() <= 0L) {
    throw FileNotFoundException("Cached temp image file missing or empty: ${tempFile.absolutePath}")
  }

  // Note: BitmapFactory.decodeFile(..., inJustDecodeBounds = true) always returns null;
  // inspect bounds.outWidth / bounds.outHeight instead of checking return value.
  val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
  FileInputStream(tempFile).use { stream ->
    BitmapFactory.decodeStream(stream, null, bounds)
  }

  val decodedByBitmapFactory: Bitmap? = if (bounds.outWidth > 0 && bounds.outHeight > 0) {
    val sampleSize = computeInSampleSize(
      width = bounds.outWidth,
      height = bounds.outHeight,
      maxDimensionPx = maxDimensionPx
    )
    val decodeOpts = BitmapFactory.Options().apply {
      inSampleSize = sampleSize
      inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    FileInputStream(tempFile).use { stream ->
      BitmapFactory.decodeStream(stream, null, decodeOpts)
    }
  } else {
    null
  }

  val orientedBitmap = if (decodedByBitmapFactory != null) {
    applyExifOrientationFromFile(decodedByBitmapFactory, tempFile)
  } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
    // Fallback for HEIC / HEIF / animated WebP variants via Android 9+ ImageDecoder
    // (ImageDecoder automatically applies EXIF orientation).
    val source = ImageDecoder.createSource(tempFile)
    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
      decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
      val srcW = info.size.width.coerceAtLeast(1)
      val srcH = info.size.height.coerceAtLeast(1)
      val sampleSize = computeInSampleSize(srcW, srcH, maxDimensionPx)
      if (sampleSize > 1) {
        decoder.setTargetSampleSize(sampleSize)
      } else if (max(srcW, srcH) > maxDimensionPx) {
        val scale = maxDimensionPx.toFloat() / max(srcW, srcH).toFloat()
        decoder.setTargetSize(
          (srcW * scale).toInt().coerceAtLeast(1),
          (srcH * scale).toInt().coerceAtLeast(1)
        )
      }
    }
  } else {
    null
  }

  if (orientedBitmap == null) {
    throw IllegalStateException(
      "Unable to decode image file (${tempFile.length()} bytes, mime=${bounds.outMimeType ?: mimeHint ?: "unknown"}, bounds=${bounds.outWidth}x${bounds.outHeight})"
    )
  }

  return clampMaxDimension(orientedBitmap, maxDimensionPx)
}

internal fun computeInSampleSize(width: Int, height: Int, maxDimensionPx: Int = MAX_DECODE_DIMENSION_PX): Int {
  if (width <= 0 || height <= 0 || maxDimensionPx <= 0) return 1
  var sample = 1
  while ((width / sample) > maxDimensionPx || (height / sample) > maxDimensionPx) {
    sample *= 2
  }
  return sample
}

internal fun applyExifOrientationFromFile(bitmap: Bitmap, imageFile: File): Bitmap {
  val orientation = try {
    ExifInterface(imageFile).getAttributeInt(
      ExifInterface.TAG_ORIENTATION,
      ExifInterface.ORIENTATION_NORMAL
    )
  } catch (err: Throwable) {
    Log.w(TAG, "Failed to read EXIF orientation from ${imageFile.name}: ${err::class.java.simpleName}: ${err.message}", err)
    ExifInterface.ORIENTATION_NORMAL
  }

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
    else -> return bitmap
  }

  if (matrix.isIdentity) return bitmap
  return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also { transformed ->
    if (transformed != bitmap) bitmap.recycle()
  }
}

private fun clampMaxDimension(bitmap: Bitmap, maxDimensionPx: Int): Bitmap {
  val longest = max(bitmap.width, bitmap.height)
  if (longest <= maxDimensionPx || longest <= 0) return bitmap
  val scale = maxDimensionPx.toFloat() / longest.toFloat()
  val targetW = (bitmap.width * scale).toInt().coerceAtLeast(1)
  val targetH = (bitmap.height * scale).toInt().coerceAtLeast(1)
  return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true).also { scaled ->
    if (scaled != bitmap) bitmap.recycle()
  }
}

private fun renderCroppedBitmapToFile(
  context: Context,
  source: Bitmap,
  boxSize: IntSize,
  scale: Float,
  offsetX: Float,
  offsetY: Float,
  aspectRatio: Float,
  outputMaxPx: Int,
  fillFullBox: Boolean = false
): Result<Uri> = runCatching {
  val bw = boxSize.width.coerceAtLeast(300).toFloat()
  val bh = boxSize.height.coerceAtLeast(300).toFloat()
  val frameW = if (fillFullBox) bw else if (aspectRatio >= 1f) bw * 0.84f else bh * 0.84f * aspectRatio
  val frameH = if (fillFullBox) bh else (frameW / aspectRatio).coerceAtMost(bh * 0.84f)
  val frameLeft = if (fillFullBox) 0f else (bw - frameW) / 2f
  val frameTop = if (fillFullBox) 0f else (bh - frameH) / 2f

  // How ContentScale.Crop maps source bitmap into the box (bw x bh) at scale=1
  val baseScale = max(bw / source.width.toFloat(), bh / source.height.toFloat())
  val totalScale = baseScale * scale

  // Center of box after translation
  val drawCenterX = bw / 2f + offsetX
  val drawCenterY = bh / 2f + offsetY

  val outW: Int
  val outH: Int
  if (aspectRatio >= 1f) {
    outW = outputMaxPx
    outH = (outW / aspectRatio).toInt().coerceAtLeast(256)
  } else {
    outH = outputMaxPx
    outW = (outH * aspectRatio).toInt().coerceAtLeast(256)
  }
  val outScale = outW.toFloat() / frameW

  val outBmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
  val canvas = AndroidCanvas(outBmp)
  val matrix = Matrix().apply {
    postTranslate(-source.width / 2f, -source.height / 2f)
    postScale(totalScale, totalScale)
    postTranslate(drawCenterX - frameLeft, drawCenterY - frameTop)
    postScale(outScale, outScale)
  }
  canvas.drawColor(android.graphics.Color.BLACK)
  canvas.drawBitmap(source, matrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))

  val outDir = File(context.cacheDir, "cropped_media").apply { mkdirs() }
  val outFile = File(outDir, "crop_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.jpg")
  FileOutputStream(outFile).use { fos ->
    outBmp.compress(Bitmap.CompressFormat.JPEG, 90, fos)
  }
  outBmp.recycle()
  Uri.fromFile(outFile)
}
