package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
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
import com.example.ui.theme.LivoViolet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * In-app interactive image cropper with pinch-zoom, pan, rotate, and square/circle frame overlay.
 * Writes a crisp compressed JPEG to cacheDir and returns its file:// Uri.
 */
@Composable
fun ImageCropDialog(
  sourceUri: Uri,
  title: String = "Crop Image",
  isCircularPreview: Boolean = true,
  aspectRatio: Float = 1f, // width / height
  outputMaxPx: Int = 1080,
  onCropped: (Uri) -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var loadedBitmap by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
  var loadError by remember(sourceUri) { mutableStateOf<String?>(null) }
  var isSaving by remember { mutableStateOf(false) }

  var scale by remember { mutableStateOf(1f) }
  var offsetX by remember { mutableStateOf(0f) }
  var offsetY by remember { mutableStateOf(0f) }
  var extraRotation by remember { mutableStateOf(0f) }
  var boxSize by remember { mutableStateOf(IntSize.Zero) }

  LaunchedEffect(sourceUri, extraRotation) {
    withContext(Dispatchers.IO) {
      loadOrientedBitmap(context, sourceUri, extraRotation.toInt())
    }.onSuccess { bmp ->
      loadedBitmap = bmp
      loadError = null
      scale = 1f
      offsetX = 0f
      offsetY = 0f
    }.onFailure { err ->
      loadError = err.message ?: "Failed to decode selected image"
    }
  }

  Dialog(
    onDismissRequest = { if (!isSaving) onDismiss() },
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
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
              enabled = !isSaving && loadedBitmap != null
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
            Text(loadError!!, color = Color(0xFFFF6B6B), fontSize = 13.sp, modifier = Modifier.padding(16.dp))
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
                  .onFailure { err -> loadError = err.message ?: "Crop failed" }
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

private fun loadOrientedBitmap(context: Context, uri: Uri, extraRotationDeg: Int): Result<Bitmap> = runCatching {
  val resolver = context.contentResolver
  val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
  resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    ?: error("Cannot open selected image")

  var sample = 1
  val maxInitial = 2048
  while (bounds.outWidth / sample > maxInitial || bounds.outHeight / sample > maxInitial) {
    sample *= 2
  }
  val decoded = resolver.openInputStream(uri)?.use {
    BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
  } ?: error("Image decode failed")

  val exifDeg = resolver.openInputStream(uri)?.use { stream ->
    runCatching {
      when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
      }
    }.getOrDefault(0f)
  } ?: 0f

  val totalDeg = (exifDeg + extraRotationDeg) % 360f
  if (totalDeg != 0f) {
    val m = Matrix().apply { postRotate(totalDeg) }
    Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true).also {
      if (it != decoded) decoded.recycle()
    }
  } else {
    decoded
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
  outputMaxPx: Int
): Result<Uri> = runCatching {
  val bw = boxSize.width.coerceAtLeast(300).toFloat()
  val bh = boxSize.height.coerceAtLeast(300).toFloat()
  val frameW = if (aspectRatio >= 1f) bw * 0.84f else bh * 0.84f * aspectRatio
  val frameH = (frameW / aspectRatio).coerceAtMost(bh * 0.84f)
  val frameLeft = (bw - frameW) / 2f
  val frameTop = (bh - frameH) / 2f

  // How ContentScale.Crop maps source bitmap into the box (bw x bh) at scale=1
  val baseScale = max(bw / source.width.toFloat(), bh / source.height.toFloat())
  val totalScale = baseScale * scale

  // Center of box after translation
  val drawCenterX = bw / 2f + offsetX
  val drawCenterY = bh / 2f + offsetY

  val outW = if (aspectRatio >= 1f) outputMaxPx else (outputMaxPx * aspectRatio).toInt().coerceAtLeast(256)
  val outH = (outW / aspectRatio).toInt().coerceAtLeast(256)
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
  val outFile = File(outDir, "crop_${System.currentTimeMillis()}.jpg")
  FileOutputStream(outFile).use { fos ->
    outBmp.compress(Bitmap.CompressFormat.JPEG, 90, fos)
  }
  outBmp.recycle()
  Uri.fromFile(outFile)
}
