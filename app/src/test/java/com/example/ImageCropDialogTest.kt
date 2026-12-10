package com.example

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import com.example.ui.components.ImageCropDialog
import com.example.ui.components.computeInSampleSize
import com.example.ui.components.copyUriStreamToCacheTempFile
import com.example.ui.components.decodeAndOrientTempImageFile
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import org.robolectric.shadows.ShadowLog
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class ImageCropDialogTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private class InMemoryMediaProvider(private val backingDir: File) : ContentProvider() {
    private val files = mutableMapOf<String, Pair<File, String>>()

    fun putBytes(uri: Uri, bytes: ByteArray, mimeType: String) {
      backingDir.mkdirs()
      val outFile = File(backingDir, "provider_${files.size}_${System.nanoTime()}")
      outFile.writeBytes(bytes)
      files[uri.toString()] = outFile to mimeType
    }

    override fun onCreate(): Boolean = true
    override fun query(uri: Uri, p: Array<out String>?, s: String?, sa: Array<out String>?, so: String?): Cursor? = null
    override fun getType(uri: Uri): String? = files[uri.toString()]?.second
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, sa: Array<out String>?): Int = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, sa: Array<out String>?): Int = 0

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
      val entry = files[uri.toString()] ?: throw FileNotFoundException("No media registered for $uri")
      return ParcelFileDescriptor.open(entry.first, ParcelFileDescriptor.MODE_READ_ONLY)
    }
  }

  @Test
  fun computeInSampleSizeCapsLongestSideAt2048() {
    assertEquals(1, computeInSampleSize(1920, 1080, 2048))
    assertEquals(1, computeInSampleSize(2048, 1536, 2048))
    assertEquals(2, computeInSampleSize(4000, 3000, 2048))
    assertEquals(4, computeInSampleSize(5000, 2000, 2048))
  }

  @Test
  fun copiesContentUriViaOpenInputStreamToCacheDirAndAppliesExifAndFormats() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val providerDir = File(context.cacheDir, "test_provider_1").apply { deleteRecursively(); mkdirs() }
    val provider = InMemoryMediaProvider(providerDir).apply {
      attachInfo(context, ProviderInfo().apply { authority = "media" })
    }
    ShadowContentResolver.registerProviderInternal("media", provider)

    // Test JPG + EXIF 90 degree rotation + PNG + WEBP decoding via ContentResolver stream only
    val jpgRaw = Bitmap.createBitmap(160, 80, Bitmap.Config.ARGB_8888)
    val tempExifFile = File(context.cacheDir, "exif_test_source.jpg")
    tempExifFile.outputStream().use { out ->
      jpgRaw.compress(Bitmap.CompressFormat.JPEG, 95, out)
    }
    jpgRaw.recycle()
    ExifInterface(tempExifFile).apply {
      setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
      saveAttributes()
    }
    val jpgExifBytes = tempExifFile.readBytes()
    tempExifFile.delete()

    val contentUri = Uri.parse("content://media/picker/0/com.android.providers.media.photopicker/media/99999")
    provider.putBytes(contentUri, jpgExifBytes, "image/jpeg")

    val copiedFile = copyUriStreamToCacheTempFile(context, contentUri)
    assertTrue("Copied file must live inside cacheDir", copiedFile.absolutePath.startsWith(context.cacheDir.absolutePath))
    assertTrue("Copied file must be non-empty", copiedFile.length() > 0L)

    val oriented = decodeAndOrientTempImageFile(copiedFile, mimeHint = "image/jpeg", maxDimensionPx = 2048)
    assertEquals("EXIF 90deg rotation turns 160x80 into 80x160", 80, oriented.width)
    assertEquals("EXIF 90deg rotation turns 160x80 into 80x160", 160, oriented.height)
    oriented.recycle()
    copiedFile.delete()

    // Verify PNG & WEBP formats decode cleanly from cacheDir temp files
    val formats = mutableListOf(Bitmap.CompressFormat.PNG to "image/png")
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      formats.add(Bitmap.CompressFormat.WEBP_LOSSY to "image/webp")
    } else {
      @Suppress("DEPRECATION")
      formats.add(Bitmap.CompressFormat.WEBP to "image/webp")
    }
    formats.forEachIndexed { idx, (fmt, mime) ->
      val bmp = Bitmap.createBitmap(3000, 1500, Bitmap.Config.ARGB_8888)
      val outBytes = ByteArrayOutputStream().also { bmp.compress(fmt, 90, it) }.toByteArray()
      bmp.recycle()
      val fmtUri = Uri.parse("content://media/picker/0/test_format_$idx")
      provider.putBytes(fmtUri, outBytes, mime)
      val fmtFile = copyUriStreamToCacheTempFile(context, fmtUri)
      val decoded = decodeAndOrientTempImageFile(fmtFile, mimeHint = mime, maxDimensionPx = 2048)
      assertTrue(
        "Longest side must be downscaled <= 2048px (got ${decoded.width}x${decoded.height})",
        maxOf(decoded.width, decoded.height) <= 2048
      )
      decoded.recycle()
      fmtFile.delete()
    }
    providerDir.deleteRecursively()
  }

  @Test
  fun cropRoomDpDialogLoadsPickerContentUriAndCropsWithoutError(): Unit = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val providerDir = File(context.cacheDir, "test_provider_2").apply { deleteRecursively(); mkdirs() }
    val provider = InMemoryMediaProvider(providerDir).apply {
      attachInfo(context, ProviderInfo().apply { authority = "media" })
    }
    ShadowContentResolver.registerProviderInternal("media", provider)

    val bmp = Bitmap.createBitmap(640, 640, Bitmap.Config.ARGB_8888)
    val bytes = ByteArrayOutputStream().also {
      bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
    }.toByteArray()
    bmp.recycle()

    val pickerUri = Uri.parse("content://media/picker/0/com.android.providers.media.photopicker/media/42")
    provider.putBytes(pickerUri, bytes, "image/png")

    var croppedResult: Uri? = null
    val showUi = mutableStateOf(true)

    composeTestRule.setContent {
      MyApplicationTheme {
        if (showUi.value) {
          ImageCropDialog(
            sourceUri = pickerUri,
            title = "Crop Room DP",
            isCircularPreview = false,
            aspectRatio = 1f,
            onCropped = { uri ->
              croppedResult = uri
              showUi.value = false
            },
            onDismiss = { showUi.value = false }
          )
        }
      }
    }

    try {
      var tries = 0
      while (composeTestRule.onAllNodes(hasTestTag("confirm_crop_button")).fetchSemanticsNodes().isEmpty() && tries < 40) {
        delay(50)
        composeTestRule.waitForIdle()
        tries++
      }
      composeTestRule.onNodeWithText("Crop Room DP").assertIsDisplayed()
      composeTestRule.onNodeWithTag("confirm_crop_button").assertIsDisplayed()

      // Wait until bitmap finishes loading on IO so Use Photo is enabled
      var enableTries = 0
      while (enableTries < 40) {
        val errorNodes = composeTestRule.onAllNodes(hasTestTag("crop_error_text")).fetchSemanticsNodes()
        if (errorNodes.isNotEmpty()) {
          val logDump = ShadowLog.getLogsForTag("ImageCropDialog")
            .joinToString(" | ") { "${it.msg} (${it.throwable})" }
          fail("Crop Room DP failed to open selected image: $logDump")
        }
        val canClick = runCatching {
          composeTestRule.onNodeWithTag("confirm_crop_button").assertIsEnabled()
          true
        }.getOrDefault(false)
        if (canClick) break
        delay(50)
        composeTestRule.waitForIdle()
        enableTries++
      }

      composeTestRule.onNodeWithTag("confirm_crop_button").assertIsEnabled().performClick()
      var cropTries = 0
      while (croppedResult == null && cropTries < 40) {
        delay(50)
        composeTestRule.waitForIdle()
        cropTries++
      }
      assertNotNull("Expected cropped image Uri", croppedResult)
      val decodedCropped = context.contentResolver.openInputStream(croppedResult!!)?.use {
        BitmapFactory.decodeStream(it)
      }
      assertNotNull("Cropped JPEG must decode via ContentResolver", decodedCropped)
      decodedCropped?.recycle()
    } finally {
      showUi.value = false
      composeTestRule.waitForIdle()
      delay(100)
      providerDir.deleteRecursively()
    }
  }

  @Test
  fun cropDialogLogsRealExceptionToLogcatWhenContentStreamUnavailable(): Unit = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val providerDir = File(context.cacheDir, "test_provider_3").apply { deleteRecursively(); mkdirs() }
    val provider = InMemoryMediaProvider(providerDir).apply {
      attachInfo(context, ProviderInfo().apply { authority = "media" })
    }
    ShadowContentResolver.registerProviderInternal("media", provider)

    ShadowLog.clear()
    val missingUri = Uri.parse("content://media/picker/0/nonexistent/999999")
    val showUi = mutableStateOf(true)

    composeTestRule.setContent {
      MyApplicationTheme {
        if (showUi.value) {
          ImageCropDialog(
            sourceUri = missingUri,
            title = "Crop Room DP",
            onCropped = {},
            onDismiss = { showUi.value = false }
          )
        }
      }
    }

    try {
      var tries = 0
      while (composeTestRule.onAllNodes(hasTestTag("crop_error_text")).fetchSemanticsNodes().isEmpty() && tries < 100) {
        delay(50)
        composeTestRule.waitForIdle()
        tries++
      }
      assertTrue(
        "Expected crop_error_text to appear; logs=${ShadowLog.getLogsForTag("ImageCropDialog").map { it.msg }}",
        composeTestRule.onAllNodes(hasTestTag("crop_error_text")).fetchSemanticsNodes().isNotEmpty()
      )
      composeTestRule.onNodeWithTag("crop_error_text").assertIsDisplayed()
      val logs = ShadowLog.getLogsForTag("ImageCropDialog")
      assertTrue(
        "Real exception must be logged to Logcat under ImageCropDialog",
        logs.any { it.throwable is FileNotFoundException || it.msg.contains("FileNotFoundException") }
      )
    } finally {
      showUi.value = false
      composeTestRule.waitForIdle()
      delay(100)
      providerDir.deleteRecursively()
    }
  }
}
