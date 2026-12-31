package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.offset
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.ui.screens.vip.vipTierMediaFor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.imageLoader
import coil.request.ImageRequest
import com.example.data.media.CloudinaryUploader
import com.example.data.media.LivoImageProcessor
import com.example.data.model.AdminBadgeConfigEntity
import com.example.data.model.ChatBubbleEntity
import com.example.data.model.CustomEmojiEntity
import com.example.data.model.ProfileCardEntity
import com.example.data.model.RoomEntryEvent
import com.example.data.model.UserRole
import com.example.data.remote.cloud.LivoCloudMediaManager
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.LivoCyan
import com.example.ui.theme.LivoGold
import com.example.ui.theme.LivoViolet
import com.example.ui.theme.SpeakingGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

private val OFFICIAL_ADMIN_BADGE_ROLES = setOf(
  UserRole.ADMIN,
  UserRole.ADMIN_LEADER,
  UserRole.SUPER_ADMIN,
  UserRole.OFFICIAL
)

fun isAdminBadgeEligible(role: UserRole): Boolean = role in OFFICIAL_ADMIN_BADGE_ROLES

fun resolveBubbleTextColor(bubble: ChatBubbleEntity?): Color {
  if (bubble == null) return Color.White
  return when (bubble.textTheme.trim().uppercase()) {
    "DARK" -> Color(0xFF111827)
    "LIGHT" -> Color.White
    else -> Color(bubble.textColorHex)
  }
}

@Composable
fun rememberAnimatedImageLoader(): ImageLoader {
  val context = LocalContext.current
  return remember(context.applicationContext) {
    context.applicationContext.imageLoader
  }
}

private val resolvedCosmeticFileCache = ConcurrentHashMap<String, File>()
private val emojiAnimatedFlagCache = ConcurrentHashMap<String, Boolean>()
private val emojiNativeTransparentCache = ConcurrentHashMap<String, Boolean>()
private val emojiTransparentBitmapCache = object : android.util.LruCache<String, Bitmap>(96) {}

private fun emojiCleanCacheFile(context: Context, cacheKey: String): File {
  val dir = File(context.cacheDir, "emoji_clean")
  if (!dir.exists()) dir.mkdirs()
  return File(dir, "$cacheKey.png")
}

private suspend fun resolveCosmeticSourceFile(
  context: Context,
  source: String,
  cacheKeyPrefix: String = "cos_"
): File? {
  resolvedCosmeticFileCache[source]?.takeIf { it.exists() && it.length() > 0L }?.let { return it }
  val isBase64 = LivoImageProcessor.isBase64ImageSource(source)
  val isLivoMedia = source.startsWith("livo-media://", ignoreCase = true)
  val resolved = when {
    isLivoMedia -> LivoCloudMediaManager.resolveCachedOrDownloadMediaFile(context, source)
    isBase64 -> LivoImageProcessor.decodeDataUriToCacheFile(
      context = context,
      dataUriOrBase64 = source,
      fileKey = "$cacheKeyPrefix${LivoImageProcessor.sha256Hex(source).take(20)}",
      fallbackExtension = if (source.contains("image/gif", ignoreCase = true)) "gif"
      else if (source.contains("image/webp", ignoreCase = true)) "webp"
      else "png"
    )
    else -> null
  }
  if (resolved != null && resolved.exists() && resolved.length() > 0L) {
    resolvedCosmeticFileCache[source] = resolved
  }
  return resolved
}

/**
 * Inspects file magic bytes to detect both animated GIF (GIF87a/GIF89a) and
 * animated WebP (RIFF/WEBP with VP8X animation flag bit 0x02 or ANIM/ANMF chunk).
 */
fun isAnimatedImageFile(file: File): Boolean {
  return runCatching {
    if (!file.exists() || file.length() < 12L) return@runCatching false
    file.inputStream().use { input ->
      val header = ByteArray(12)
      val read = input.read(header)
      if (read < 6) return@use false
      val magic6 = String(header, 0, 6, Charsets.US_ASCII)
      if (magic6.startsWith("GIF8")) return@use true
      if (read < 12) return@use false
      val riff = String(header, 0, 4, Charsets.US_ASCII)
      val webp = String(header, 8, 4, Charsets.US_ASCII)
      if (riff == "RIFF" && webp == "WEBP") {
        val chunkHeader = ByteArray(8)
        var inspected = 0
        while (inspected < 8) {
          val n = input.read(chunkHeader)
          if (n < 8) break
          inspected++
          val fourCc = String(chunkHeader, 0, 4, Charsets.US_ASCII)
          val chunkSize = (chunkHeader[4].toInt() and 0xFF) or
            ((chunkHeader[5].toInt() and 0xFF) shl 8) or
            ((chunkHeader[6].toInt() and 0xFF) shl 16) or
            ((chunkHeader[7].toInt() and 0xFF) shl 24)
          if (fourCc == "ANIM" || fourCc == "ANMF") return@use true
          if (fourCc == "VP8X" && chunkSize >= 1) {
            val flags = input.read()
            if (flags >= 0 && (flags and 0x02) != 0) return@use true
            val remaining = (chunkSize - 1).coerceAtLeast(0).toLong() + (chunkSize and 1).toLong()
            if (remaining > 0L) input.skip(remaining)
          } else {
            val toSkip = chunkSize.coerceAtLeast(0).toLong() + (chunkSize and 1).toLong()
            if (toSkip > 0L && toSkip < 4_000_000L) {
              input.skip(toSkip)
            } else {
              break
            }
          }
        }
      }
      false
    }
  }.getOrDefault(false)
}

@Composable
fun AnimatedCosmeticImage(
  mediaUrl: String?,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  contentScale: ContentScale = ContentScale.Fit,
  placeholderIcon: ImageVector? = null
) {
  val context = LocalContext.current
  val source = mediaUrl?.trim().orEmpty()
  if (source.isBlank()) {
    if (placeholderIcon != null) {
      Box(contentAlignment = Alignment.Center, modifier = modifier) {
        Icon(
          imageVector = placeholderIcon,
          contentDescription = contentDescription,
          tint = Color.White.copy(alpha = 0.7f),
          modifier = Modifier.fillMaxSize(0.5f)
        )
      }
    }
    return
  }

  val isBase64 = remember(source) { LivoImageProcessor.isBase64ImageSource(source) }
  val isLivoMedia = remember(source) { source.startsWith("livo-media://", ignoreCase = true) }
  val cachedFile = remember(source) { resolvedCosmeticFileCache[source]?.takeIf { it.exists() && it.length() > 0L } }

  val resolvedFile by produceState<File?>(initialValue = cachedFile, key1 = source) {
    if (value != null && value!!.exists()) return@produceState
    if (!isBase64 && !isLivoMedia) return@produceState
    value = withContext(Dispatchers.IO) {
      resolveCosmeticSourceFile(context, source, "cos_")
    }
  }

  val modelData: Any? = resolvedFile ?: if (!isBase64 && !isLivoMedia) source else null
  if (modelData != null) {
    val loader = rememberAnimatedImageLoader()
    AsyncImage(
      model = ImageRequest.Builder(context)
        .data(modelData)
        .allowHardware(false)
        .build(),
      imageLoader = loader,
      contentDescription = contentDescription,
      contentScale = contentScale,
      modifier = modifier
    )
  } else if (isBase64) {
    LivoMediaImage(
      model = source,
      contentDescription = contentDescription,
      contentScale = contentScale,
      placeholderIcon = placeholderIcon,
      modifier = modifier
    )
  }
}

/**
 * Strips a solid opaque outer background (white, black, or uniform corner color) from
 * static custom emoji bitmaps using edge-connected flood fill so interior eyes, outlines,
 * and highlights remain untouched. Returns null if the bitmap already has transparent corners.
 */
private fun removeSolidEmojiBackgroundIfNeeded(src: Bitmap): Bitmap? {
  val w = src.width
  val h = src.height
  if (w <= 2 || h <= 2) return null
  val pixels = IntArray(w * h)
  src.getPixels(pixels, 0, w, 0, 0, w, h)

  val cornerCoords = intArrayOf(0, w - 1, (h - 1) * w, (h - 1) * w + (w - 1))
  // If any corner is already mostly transparent, keep original untouched.
  var opaqueCorners = 0
  var sumR = 0
  var sumG = 0
  var sumB = 0
  for (idx in cornerCoords) {
    val c = pixels[idx]
    val a = (c ushr 24) and 0xFF
    if (a > 210) {
      opaqueCorners++
      sumR += (c ushr 16) and 0xFF
      sumG += (c ushr 8) and 0xFF
      sumB += c and 0xFF
    }
  }
  if (opaqueCorners < 3) return null
  val bgR = sumR / opaqueCorners
  val bgG = sumG / opaqueCorners
  val bgB = sumB / opaqueCorners

  // Ensure corners are reasonably similar to one another (uniform solid backdrop)
  fun colorDist(c: Int): Int {
    val r = (c ushr 16) and 0xFF
    val g = (c ushr 8) and 0xFF
    val b = c and 0xFF
    val dr = r - bgR
    val dg = g - bgG
    val db = b - bgB
    return kotlin.math.sqrt((dr * dr + dg * dg + db * db).toDouble()).toInt()
  }
  if (cornerCoords.count { colorDist(pixels[it]) <= 46 } < 3) return null

  val total = w * h
  val visited = BooleanArray(total)
  val queue = IntArray(total)
  var head = 0
  var tail = 0

  fun enqueueIfBg(x: Int, y: Int) {
    if (x < 0 || x >= w || y < 0 || y >= h) return
    val p = y * w + x
    if (visited[p]) return
    val c = pixels[p]
    val a = (c ushr 24) and 0xFF
    if (a > 10 && colorDist(c) <= 46) {
      visited[p] = true
      queue[tail++] = p
    }
  }

  for (x in 0 until w) {
    enqueueIfBg(x, 0)
    enqueueIfBg(x, h - 1)
  }
  for (y in 0 until h) {
    enqueueIfBg(0, y)
    enqueueIfBg(w - 1, y)
  }

  if (tail == 0) return null
  // Safety: never erase > 92% of the image in case of a solid square emoji
  val maxClear = (total * 0.92f).toInt()
  while (head < tail) {
    val p = queue[head++]
    pixels[p] = 0x00000000
    val x = p % w
    val y = p / w
    enqueueIfBg(x - 1, y)
    enqueueIfBg(x + 1, y)
    enqueueIfBg(x, y - 1)
    enqueueIfBg(x, y + 1)
  }
  if (tail > maxClear) return null

  val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
  out.setPixels(pixels, 0, w, 0, 0, w, h)
  return out
}

/**
 * Renders an emoji image with automatic transparent background cleanup for static
 * opaque-background assets while strictly preserving animated GIF/WebP playback
 * and caching cleaned bitmaps in memory + disk for instant picker opening.
 */
@Composable
fun TransparentEmojiImage(
  mediaUrl: String?,
  contentDescription: String?,
  isAnimatedHint: Boolean = false,
  modifier: Modifier = Modifier,
  contentScale: ContentScale = ContentScale.Fit
) {
  val context = LocalContext.current
  val source = mediaUrl?.trim().orEmpty()
  if (source.isBlank()) return

  val lower = source.lowercase()
  val cacheKey = remember(source) { "emo_${LivoImageProcessor.sha256Hex(source).take(20)}" }
  val isBase64 = remember(source) { LivoImageProcessor.isBase64ImageSource(source) }
  val isLivoMedia = remember(source) { source.startsWith("livo-media://", ignoreCase = true) }

  // Remote URLs (http/https), hinted animations, GIFs, and previously detected animations
  // always render straight through Coil's GIF/ImageDecoder animated pipeline.
  val routeDirectlyToAnimated = isAnimatedHint ||
    lower.endsWith(".gif") ||
    lower.contains("image/gif") ||
    lower.contains(".gif?") ||
    emojiAnimatedFlagCache[cacheKey] == true ||
    emojiNativeTransparentCache[cacheKey] == true ||
    (!isBase64 && !isLivoMedia)

  if (routeDirectlyToAnimated) {
    AnimatedCosmeticImage(
      mediaUrl = source,
      contentDescription = contentDescription,
      contentScale = contentScale,
      modifier = modifier
    )
    return
  }

  val processedBitmap by produceState<Bitmap?>(initialValue = emojiTransparentBitmapCache.get(cacheKey), key1 = cacheKey) {
    if (value != null) return@produceState
    value = withContext(Dispatchers.IO) {
      runCatching {
        // Fast path: disk-cached cleaned transparent PNG
        val cleanFile = emojiCleanCacheFile(context, cacheKey)
        if (cleanFile.exists() && cleanFile.length() > 0L) {
          val cached = BitmapFactory.decodeFile(cleanFile.absolutePath)
          if (cached != null) {
            emojiTransparentBitmapCache.put(cacheKey, cached)
            return@withContext cached
          }
        }

        val file = resolveCosmeticSourceFile(context, source, "emo_") ?: return@withContext null
        // Never flatten animated GIF or animated WebP files to static Bitmap
        if (isAnimatedImageFile(file)) {
          emojiAnimatedFlagCache[cacheKey] = true
          return@withContext null
        }

        val decoded = BitmapFactory.decodeFile(file.absolutePath) ?: return@withContext null
        val cleaned = removeSolidEmojiBackgroundIfNeeded(decoded)
        if (cleaned == null) {
          // Already transparent (or unsuitable for floodfill) -> serve natively via Coil
          emojiNativeTransparentCache[cacheKey] = true
          emojiTransparentBitmapCache.put(cacheKey, decoded)
          decoded
        } else {
          // Persist cleaned transparent PNG so floodfill runs at most once ever per emoji
          runCatching {
            cleanFile.outputStream().use { out ->
              cleaned.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
          }
          emojiTransparentBitmapCache.put(cacheKey, cleaned)
          cleaned
        }
      }.getOrNull()
    }
  }

  val bmp = processedBitmap
  if (bmp != null) {
    Image(
      bitmap = bmp.asImageBitmap(),
      contentDescription = contentDescription,
      contentScale = contentScale,
      modifier = modifier
    )
  } else {
    AnimatedCosmeticImage(
      mediaUrl = source,
      contentDescription = contentDescription,
      contentScale = contentScale,
      modifier = modifier
    )
  }
}

/**
 * Preloads enabled custom emoji assets into memory/disk caches and Coil's animated
 * image loader in the background so opening the room emoji picker is near-instant.
 */
suspend fun prewarmRoomEmojiAssets(context: Context, emojis: List<CustomEmojiEntity>) = withContext(Dispatchers.IO) {
  val appCtx = context.applicationContext
  val loader = appCtx.imageLoader
  val targets = emojis
    .filter { it.isEnabled && it.mediaUrl.isNotBlank() }
    .sortedBy { it.sortOrder }
    .take(48)
  if (targets.isEmpty()) return@withContext

  coroutineScope {
    targets.chunked(6).forEach { batch ->
      batch.map { entity ->
        async {
          runCatching {
            val source = entity.mediaUrl.trim()
            val cacheKey = "emo_${LivoImageProcessor.sha256Hex(source).take(20)}"
            val isBase64 = LivoImageProcessor.isBase64ImageSource(source)
            val isLivoMedia = source.startsWith("livo-media://", ignoreCase = true)
            val lower = source.lowercase()
            val isHintedAnim = entity.isAnimated ||
              entity.mimeType.contains("gif", ignoreCase = true) ||
              lower.endsWith(".gif") ||
              lower.contains("image/gif")

            if (!isBase64 && !isLivoMedia) {
              loader.enqueue(
                ImageRequest.Builder(appCtx)
                  .data(source)
                  .allowHardware(false)
                  .build()
              )
              return@runCatching
            }

            val file = resolveCosmeticSourceFile(appCtx, source, "emo_") ?: return@runCatching
            val animated = isHintedAnim || isAnimatedImageFile(file)
            if (animated) {
              emojiAnimatedFlagCache[cacheKey] = true
              loader.enqueue(
                ImageRequest.Builder(appCtx)
                  .data(file)
                  .allowHardware(false)
                  .build()
              )
              return@runCatching
            }

            if (emojiTransparentBitmapCache.get(cacheKey) != null) return@runCatching
            val cleanFile = emojiCleanCacheFile(appCtx, cacheKey)
            if (cleanFile.exists() && cleanFile.length() > 0L) {
              BitmapFactory.decodeFile(cleanFile.absolutePath)?.let {
                emojiTransparentBitmapCache.put(cacheKey, it)
              }
              return@runCatching
            }

            val decoded = BitmapFactory.decodeFile(file.absolutePath) ?: return@runCatching
            val cleaned = removeSolidEmojiBackgroundIfNeeded(decoded)
            if (cleaned == null) {
              emojiNativeTransparentCache[cacheKey] = true
              emojiTransparentBitmapCache.put(cacheKey, decoded)
            } else {
              runCatching {
                cleanFile.outputStream().use { out ->
                  cleaned.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
              }
              emojiTransparentBitmapCache.put(cacheKey, cleaned)
            }
          }
        }
      }.awaitAll()
    }
  }
}

const val AVATAR_FRAME_SCALE_FACTOR = 1.95f

@Composable
fun UserAvatar(
  photoUrl: String?,
  frameUrl: String? = null,
  size: Dp = 56.dp,
  isSpeaking: Boolean = false,
  equippedFrameId: String? = null,
  frameScale: Float = AVATAR_FRAME_SCALE_FACTOR,
  fallbackIcon: ImageVector = Icons.Default.Person,
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null
) {
  val cleanFrameUrl = frameUrl?.trim().orEmpty()
  val cleanPhotoUrl = photoUrl?.trim().orEmpty()
  val cleanFrameId = equippedFrameId?.trim().orEmpty()
  val hasBuiltInFrame = cleanFrameId.isNotBlank() && cleanFrameId != "frame_none"
  val hasFrame = cleanFrameUrl.isNotBlank() || hasBuiltInFrame

  val infiniteTransition = rememberInfiniteTransition(label = "user_avatar_pulse")
  val pulseScale by infiniteTransition.animateFloat(
    initialValue = 1f,
    targetValue = if (isSpeaking) 1.12f else 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(420, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse
    ),
    label = "speaking_pulse"
  )

  val outerFrameSize = if (hasFrame) size * frameScale else size
  val interactiveMod = if (onClick != null) {
    Modifier
      .minimumInteractiveComponentSize()
      .clickable(onClick = onClick)
  } else {
    Modifier
  }

  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .then(interactiveMod)
      .size(size)
  ) {
    if (isSpeaking) {
      Box(
        modifier = Modifier
          .size(size)
          .scale(pulseScale)
          .clip(CircleShape)
          .border(2.5.dp, SpeakingGreen, CircleShape)
      )
    }

    if (cleanFrameUrl.isNotBlank()) {
      if (cleanPhotoUrl.isNotBlank()) {
        LivoMediaImage(
          model = cleanPhotoUrl,
          contentDescription = "User Profile Picture",
          contentScale = ContentScale.Crop,
          placeholderIcon = fallbackIcon,
          modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(DarkSurfaceElevated)
        )
      } else {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(
              Brush.linearGradient(
                listOf(LivoViolet.copy(alpha = 0.65f), LivoCyan.copy(alpha = 0.55f))
              )
            )
        ) {
          Icon(
            imageVector = fallbackIcon,
            contentDescription = "User Profile Picture",
            tint = Color.White.copy(alpha = 0.9f),
            modifier = Modifier.size(size * 0.55f)
          )
        }
      }
      AnimatedCosmeticImage(
        mediaUrl = cleanFrameUrl,
        contentDescription = "Avatar Frame",
        contentScale = ContentScale.Fit,
        modifier = Modifier
          .requiredSize(outerFrameSize)
          .testTag("user_avatar_frame_overlay")
      )
    } else {
      AvatarWithFrame(
        avatarUrl = cleanPhotoUrl,
        frameId = equippedFrameId,
        size = size,
        frameScale = frameScale,
        isSpeaking = isSpeaking,
        onClick = null
      )
    }
  }
}

@Composable
fun AdminBadge(
  role: UserRole,
  badgeConfig: AdminBadgeConfigEntity? = null,
  size: Dp = 18.dp,
  modifier: Modifier = Modifier,
  testTag: String = "admin_crown_badge"
) {
  if (!isAdminBadgeEligible(role)) return
  if (badgeConfig?.isEnabled == false) return

  val customIconUrl = badgeConfig?.badgeIconUrl?.trim().orEmpty()
  val accentColor = when (role) {
    UserRole.OFFICIAL -> Color(badgeConfig?.officialColorHex ?: 0xFF22D3EE)
    UserRole.SUPER_ADMIN -> Color(badgeConfig?.superAdminColorHex ?: 0xFFEC4899)
    UserRole.ADMIN_LEADER -> Color(badgeConfig?.leaderCrownColorHex ?: 0xFFF59E0B)
    UserRole.ADMIN -> Color(badgeConfig?.adminCrownColorHex ?: 0xFFFACC15)
    else -> LivoGold
  }

  if (customIconUrl.isNotBlank()) {
    AnimatedCosmeticImage(
      mediaUrl = customIconUrl,
      contentDescription = badgeConfig?.badgeName?.ifBlank { role.displayName } ?: role.displayName,
      contentScale = ContentScale.Fit,
      modifier = modifier
        .size(size)
        .testTag(testTag)
    )
  } else {
    Surface(
      shape = CircleShape,
      color = accentColor.copy(alpha = 0.22f),
      border = BorderStroke(1.dp, accentColor),
      modifier = modifier
        .size(size)
        .testTag(testTag)
    ) {
      Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
        if (role == UserRole.OFFICIAL || role == UserRole.SUPER_ADMIN) {
          Icon(
            imageVector = Icons.Default.Verified,
            contentDescription = role.displayName,
            tint = accentColor,
            modifier = Modifier.size(size * 0.68f)
          )
        } else {
          Canvas(modifier = Modifier.size(size * 0.65f)) {
            val w = this.size.width
            val h = this.size.height
            val crown = Path().apply {
              moveTo(w * 0.08f, h * 0.85f)
              lineTo(w * 0.08f, h * 0.34f)
              lineTo(w * 0.32f, h * 0.56f)
              lineTo(w * 0.5f, h * 0.14f)
              lineTo(w * 0.68f, h * 0.56f)
              lineTo(w * 0.92f, h * 0.34f)
              lineTo(w * 0.92f, h * 0.85f)
              close()
            }
            drawPath(crown, color = accentColor)
          }
        }
      }
    }
  }
}

@Composable
fun NinePatchChatBubble(
  bubble: ChatBubbleEntity?,
  fallbackBgColor: Color = Color(0xFF1F2347),
  contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
  modifier: Modifier = Modifier,
  content: @Composable (textColor: Color) -> Unit
) {
  val context = LocalContext.current
  val resolvedTextColor = resolveBubbleTextColor(bubble)
  val mediaUrl = bubble?.mediaUrl?.trim().orEmpty()
  val isAnimatedMedia = remember(mediaUrl) {
    val lower = mediaUrl.lowercase()
    lower.endsWith(".gif") || lower.endsWith(".webp") || lower.contains("image/gif") || lower.contains("image/webp")
  }

  val bubbleBitmap by produceState<Bitmap?>(initialValue = null, key1 = mediaUrl) {
    if (mediaUrl.isBlank() || isAnimatedMedia) {
      value = null
      return@produceState
    }
    value = withContext(Dispatchers.IO) {
      when {
        LivoImageProcessor.isBase64ImageSource(mediaUrl) -> LivoImageProcessor.decodeBase64Bitmap(mediaUrl)
        mediaUrl.startsWith("livo-media://", ignoreCase = true) -> {
          val file = LivoCloudMediaManager.resolveCachedOrDownloadMediaFile(context, mediaUrl)
          if (file != null) android.graphics.BitmapFactory.decodeFile(file.absolutePath) else null
        }
        mediaUrl.startsWith("http://", ignoreCase = true) || mediaUrl.startsWith("https://", ignoreCase = true) -> {
          val file = CloudinaryUploader.downloadFileToCache(context, mediaUrl, "bubble_cache")
          if (file != null) android.graphics.BitmapFactory.decodeFile(file.absolutePath) else null
        }
        else -> null
      }
    }
  }

  val bgBrush = if (bubble != null) {
    Brush.horizontalGradient(
      listOf(
        Color(bubble.bgColorHex),
        Color(bubble.borderColorHex).copy(alpha = 0.55f)
      )
    )
  } else {
    Brush.horizontalGradient(listOf(fallbackBgColor, fallbackBgColor))
  }

  val vipBubbleRes = remember(bubble?.bubbleId, mediaUrl) {
    val id = bubble?.bubbleId.orEmpty()
    if (mediaUrl.isBlank() && id.startsWith("vip_bubble_")) {
      val lvl = id.removePrefix("vip_bubble_").toIntOrNull()?.coerceIn(1, 7) ?: 1
      vipTierMediaFor(lvl).chatBubbleRes
    } else null
  }

  val bmp = bubbleBitmap
  val useAnimatedFallback = mediaUrl.isNotBlank() && (isAnimatedMedia || bmp == null)
  val useVipDrawable = vipBubbleRes != null && bmp == null && !useAnimatedFallback
  Box(
    contentAlignment = Alignment.CenterStart,
    propagateMinConstraints = false,
    modifier = modifier
      .wrapContentSize()
      .defaultMinSize(minWidth = 56.dp, minHeight = 36.dp)
      .then(
        if (bmp == null && !useAnimatedFallback && !useVipDrawable) {
          Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bgBrush)
            .then(
              if (bubble != null) {
                Modifier.border(1.2.dp, Color(bubble.borderColorHex).copy(alpha = 0.78f), RoundedCornerShape(16.dp))
              } else Modifier
            )
        } else if (useAnimatedFallback) {
          Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bgBrush)
            .border(1.dp, Color(bubble?.borderColorHex ?: 0xFF64748B).copy(alpha = 0.55f), RoundedCornerShape(16.dp))
        } else Modifier
      )
  ) {
    if (bmp != null) {
      val imageBmp = remember(bmp) { bmp.asImageBitmap() }
      val sLeft = (bubble?.stretchLeft ?: 0.25f).coerceIn(0.05f, 0.42f)
      val sTop = (bubble?.stretchTop ?: 0.25f).coerceIn(0.05f, 0.42f)
      val sRight = (bubble?.stretchRight ?: 0.75f).coerceIn(0.58f, 0.95f)
      val sBottom = (bubble?.stretchBottom ?: 0.75f).coerceIn(0.58f, 0.95f)
      Canvas(modifier = Modifier.matchParentSize()) {
        val bw = imageBmp.width.coerceAtLeast(3)
        val bh = imageBmp.height.coerceAtLeast(3)
        val sx1 = (bw * sLeft).roundToInt().coerceIn(1, bw - 2)
        val sx2 = (bw * sRight).roundToInt().coerceIn(sx1 + 1, bw - 1)
        val sy1 = (bh * sTop).roundToInt().coerceIn(1, bh - 2)
        val sy2 = (bh * sBottom).roundToInt().coerceIn(sy1 + 1, bh - 1)

        val dw = size.width.roundToInt().coerceAtLeast(3)
        val dh = size.height.roundToInt().coerceAtLeast(3)
        // Scale decorative corner/wing caps smoothly so tall or wide messages expand the center cleanly.
        val capScale = minOf(dw / bw.toFloat(), dh / bh.toFloat(), 1f).coerceAtLeast(0.15f)
        val rawDx1 = (sx1 * capScale).roundToInt().coerceAtLeast(1)
        val rawRightCap = ((bw - sx2) * capScale).roundToInt().coerceAtLeast(1)
        val maxTotalHoriz = (dw * 0.34f).roundToInt().coerceAtLeast(2)
        val horizScale = if (rawDx1 + rawRightCap > maxTotalHoriz) {
          maxTotalHoriz.toFloat() / (rawDx1 + rawRightCap)
        } else 1f
        val dx1 = (rawDx1 * horizScale).roundToInt().coerceIn(1, dw - 2)
        val dx2 = (dw - (rawRightCap * horizScale).roundToInt().coerceAtLeast(1)).coerceIn(dx1 + 1, dw - 1)

        val rawDy1 = (sy1 * capScale).roundToInt().coerceAtLeast(1)
        val rawBottomCap = ((bh - sy2) * capScale).roundToInt().coerceAtLeast(1)
        val maxTotalVert = (dh * 0.34f).roundToInt().coerceAtLeast(2)
        val vertScale = if (rawDy1 + rawBottomCap > maxTotalVert) {
          maxTotalVert.toFloat() / (rawDy1 + rawBottomCap)
        } else 1f
        val dy1 = (rawDy1 * vertScale).roundToInt().coerceIn(1, dh - 2)
        val dy2 = (dh - (rawBottomCap * vertScale).roundToInt().coerceAtLeast(1)).coerceIn(dy1 + 1, dh - 1)

        val srcCols = intArrayOf(0, sx1, sx2, bw)
        val srcRows = intArrayOf(0, sy1, sy2, bh)
        val dstCols = intArrayOf(0, dx1, dx2, dw)
        val dstRows = intArrayOf(0, dy1, dy2, dh)

        for (row in 0..2) {
          for (col in 0..2) {
            val sw = srcCols[col + 1] - srcCols[col]
            val sh = srcRows[row + 1] - srcRows[row]
            val tw = dstCols[col + 1] - dstCols[col]
            val th = dstRows[row + 1] - dstRows[row]
            if (sw > 0 && sh > 0 && tw > 0 && th > 0) {
              drawImage(
                image = imageBmp,
                srcOffset = IntOffset(srcCols[col], srcRows[row]),
                srcSize = IntSize(sw, sh),
                dstOffset = IntOffset(dstCols[col], dstRows[row]),
                dstSize = IntSize(tw, th)
              )
            }
          }
        }
      }
    } else if (useVipDrawable && vipBubbleRes != null) {
      Image(
        painter = painterResource(vipBubbleRes),
        contentDescription = bubble?.name ?: "VIP Chat Bubble",
        contentScale = ContentScale.FillBounds,
        modifier = Modifier
          .matchParentSize()
          .clip(RoundedCornerShape(16.dp))
      )
      Box(
        modifier = Modifier
          .matchParentSize()
          .clip(RoundedCornerShape(16.dp))
          .background(Color.Black.copy(alpha = 0.28f))
      )
    } else if (useAnimatedFallback) {
      AnimatedCosmeticImage(
        mediaUrl = mediaUrl,
        contentDescription = bubble?.name,
        contentScale = ContentScale.FillBounds,
        modifier = Modifier.matchParentSize()
      )
      Box(
        modifier = Modifier
          .matchParentSize()
          .background(Color.Black.copy(alpha = 0.26f))
      )
    }
    Box(
      modifier = Modifier
        .wrapContentSize()
        .padding(contentPadding)
    ) {
      content(if (useVipDrawable) Color.White else resolvedTextColor)
    }
  }
}

@Composable
fun ProfileCardDecorationOverlay(
  card: ProfileCardEntity?,
  showFrame: Boolean = false,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit
) {
  if (!showFrame || card == null) {
    Box(modifier = modifier) { content() }
    return
  }

  val borderColor = Color(card.borderColorHex)
  val bgBrush = Brush.linearGradient(
    listOf(
      Color(card.primaryColorHex).copy(alpha = 0.88f),
      Color(card.secondaryColorHex).copy(alpha = 0.82f)
    )
  )

  Surface(
    shape = RoundedCornerShape(18.dp),
    border = BorderStroke(1.5.dp, borderColor.copy(alpha = 0.85f)),
    color = Color.Transparent,
    modifier = modifier
      .fillMaxWidth()
      .testTag("profile_card_decoration_overlay")
  ) {
    Box(modifier = Modifier.fillMaxWidth().background(bgBrush)) {
      if (card.mediaUrl.isNotBlank()) {
        AnimatedCosmeticImage(
          mediaUrl = card.mediaUrl,
          contentDescription = card.name,
          contentScale = ContentScale.Crop,
          modifier = Modifier.matchParentSize()
        )
        Box(
          modifier = Modifier
            .matchParentSize()
            .background(Color.Black.copy(alpha = 0.25f))
        )
      }
      Box(modifier = Modifier.fillMaxWidth()) {
        content()
      }
    }
  }
}

@Composable
fun EntryBannerOverlay(
  event: RoomEntryEvent,
  modifier: Modifier = Modifier,
  onFinished: () -> Unit
) {
  var visible by remember(event.eventId) { mutableStateOf(true) }
  val durationMs = (event.durationSec.coerceIn(2, 8)) * 1000L

  LaunchedEffect(event.eventId) {
    visible = true
    delay(durationMs)
    visible = false
    delay(250L)
    onFinished()
  }

  var dragOffsetX by remember(event.eventId) { mutableFloatStateOf(0f) }

  AnimatedVisibility(
    visible = visible,
    enter = slideInHorizontally(initialOffsetX = { -it }) + fadeIn(),
    exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
    modifier = modifier
      .offset { IntOffset(dragOffsetX.roundToInt(), 0) }
      .pointerInput(event.eventId) {
        detectHorizontalDragGestures(
          onHorizontalDrag = { _, dragAmount ->
            dragOffsetX += dragAmount
            if (abs(dragOffsetX) > 140f) {
              visible = false
              onFinished()
            }
          },
          onDragEnd = {
            if (abs(dragOffsetX) > 90f) {
              visible = false
              onFinished()
            } else {
              dragOffsetX = 0f
            }
          },
          onDragCancel = { dragOffsetX = 0f }
        )
      }
      .testTag("room_entry_banner_overlay")
  ) {
    val primary = Color(event.primaryColorHex)
    val secondary = Color(event.secondaryColorHex)
    Surface(
      shape = RoundedCornerShape(16.dp),
      border = BorderStroke(1.4.dp, secondary.copy(alpha = 0.85f)),
      color = Color.Transparent,
      shadowElevation = 8.dp,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .background(
            Brush.horizontalGradient(
              listOf(primary.copy(alpha = 0.94f), secondary.copy(alpha = 0.86f), Color(0xFF0F172A).copy(alpha = 0.95f))
            )
          )
      ) {
        if (event.bannerImageUrl.isNotBlank()) {
          AnimatedCosmeticImage(
            mediaUrl = event.bannerImageUrl,
            contentDescription = event.effectName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize()
          )
          Box(
            modifier = Modifier
              .matchParentSize()
              .background(Color.Black.copy(alpha = 0.35f))
          )
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
          UserAvatar(
            photoUrl = event.userAvatar,
            frameUrl = event.frameUrl,
            size = 36.dp
          )
          Spacer(modifier = Modifier.width(10.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = event.userName,
              color = Color.White,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 13.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Text(
              text = "${event.effectName.ifBlank { "Grand Entrance" }} • Entered Room",
              color = Color(0xFFE2E8F0),
              fontSize = 11.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
      }
    }
  }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun Media3VideoOverlay(
  videoSourceUrl: String,
  cacheKey: String = "video_overlay",
  mutedByDefault: Boolean = true,
  showMuteToggle: Boolean = true,
  showOverlayControls: Boolean = true,
  useCoverResize: Boolean = false,
  isMutedExternally: Boolean? = null,
  maxDurationMs: Long = 8_000L,
  modifier: Modifier = Modifier,
  onFinished: () -> Unit
) {
  val isInspection = LocalInspectionMode.current
  val context = LocalContext.current
  var isMuted by remember(videoSourceUrl) { mutableStateOf(mutedByDefault) }
  val effectiveMuted = isMutedExternally ?: isMuted
  var finishedDispatched by remember(videoSourceUrl) { mutableStateOf(false) }
  val latestOnFinished by rememberUpdatedState(onFinished)

  fun dispatchFinishedOnce() {
    if (!finishedDispatched) {
      finishedDispatched = true
      latestOnFinished()
    }
  }

  LaunchedEffect(videoSourceUrl) {
    delay(maxDurationMs.coerceIn(1_500L, 35_000L))
    dispatchFinishedOnce()
  }

  val localMediaFile by produceState<File?>(initialValue = null, key1 = videoSourceUrl) {
    value = withContext(Dispatchers.IO) {
      val clean = videoSourceUrl.trim()
      when {
        clean.startsWith("data:", ignoreCase = true) -> LivoImageProcessor.decodeDataUriToCacheFile(
          context = context,
          dataUriOrBase64 = clean,
          fileKey = cacheKey,
          fallbackExtension = "mp4"
        )
        clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true) ->
          CloudinaryUploader.downloadFileToCache(context, clean, "video_overlay_cache")
        clean.startsWith("livo-media://", ignoreCase = true) ->
          LivoCloudMediaManager.resolveCachedOrDownloadMediaFile(context, clean)
        else -> null
      }
    }
  }

  val playableUri = remember(localMediaFile, videoSourceUrl, context.packageName) {
    val clean = videoSourceUrl.trim()
    when {
      localMediaFile != null -> Uri.fromFile(localMediaFile)
      clean.startsWith("android.resource://", ignoreCase = true) -> {
        val rawMarker = "/raw/"
        val rawIdx = clean.indexOf(rawMarker, ignoreCase = true)
        if (rawIdx >= 0) {
          val resName = clean.substring(rawIdx + rawMarker.length).substringBefore('?').trim()
          if (resName.isNotBlank()) Uri.parse("android.resource://${context.packageName}/raw/$resName")
          else Uri.parse(clean)
        } else {
          Uri.parse(clean)
        }
      }
      clean.startsWith("raw://", ignoreCase = true) -> {
        val resName = clean.removePrefix("raw://").removePrefix("RAW://").substringBefore('.').trim()
        if (resName.isNotBlank()) Uri.parse("android.resource://${context.packageName}/raw/$resName") else null
      }
      clean.startsWith("asset://", ignoreCase = true) && !clean.startsWith("file:///android_asset/", ignoreCase = true) -> {
        val assetPath = clean.removePrefix("asset://").removePrefix("ASSET://").trimStart('/')
        Uri.parse("file:///android_asset/$assetPath")
      }
      clean.startsWith("http://", ignoreCase = true) ||
        clean.startsWith("https://", ignoreCase = true) ||
        clean.startsWith("content://", ignoreCase = true) ||
        clean.startsWith("file://", ignoreCase = true) -> Uri.parse(clean)
      else -> null
    }
  }

  val exoPlayer = remember(playableUri, isInspection) {
    if (playableUri == null || isInspection) null
    else runCatching {
      ExoPlayer.Builder(context).build().apply {
        setMediaItem(MediaItem.fromUri(playableUri))
        volume = if (effectiveMuted) 0f else 1f
        repeatMode = Player.REPEAT_MODE_OFF
        playWhenReady = true
        prepare()
      }
    }.getOrNull()
  }

  LaunchedEffect(exoPlayer, effectiveMuted) {
    exoPlayer?.volume = if (effectiveMuted) 0f else 1f
  }

  DisposableEffect(exoPlayer) {
    val listener = object : Player.Listener {
      override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED) {
          dispatchFinishedOnce()
        }
      }
    }
    exoPlayer?.addListener(listener)
    onDispose {
      exoPlayer?.removeListener(listener)
      runCatching {
        exoPlayer?.stop()
        exoPlayer?.clearMediaItems()
        exoPlayer?.release()
      }
    }
  }

  Box(modifier = modifier.testTag("media3_video_overlay")) {
    if (exoPlayer != null) {
      AndroidView(
        factory = { ctx ->
          PlayerView(ctx).apply {
            useController = false
            useArtwork = false
            isClickable = false
            isFocusable = false
            isFocusableInTouchMode = false
            setOnTouchListener { _, _ -> false }
            resizeMode = if (useCoverResize) {
              AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            } else {
              AspectRatioFrameLayout.RESIZE_MODE_FIT
            }
            layoutParams = ViewGroup.LayoutParams(
              ViewGroup.LayoutParams.MATCH_PARENT,
              ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
            player = exoPlayer
          }
        },
        update = { view ->
          view.resizeMode = if (useCoverResize) {
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
          } else {
            AspectRatioFrameLayout.RESIZE_MODE_FIT
          }
          if (view.player !== exoPlayer) {
            view.player = exoPlayer
          }
        },
        modifier = Modifier.fillMaxSize()
      )
    }

    if (showOverlayControls) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      modifier = Modifier
        .align(Alignment.TopEnd)
        .padding(8.dp)
    ) {
      if (showMuteToggle) {
        Surface(
          shape = CircleShape,
          color = Color.Black.copy(alpha = 0.55f)
        ) {
          IconButton(
            onClick = { isMuted = !isMuted },
            modifier = Modifier.testTag("video_overlay_mute_button")
          ) {
            Icon(
              imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
              contentDescription = if (isMuted) "Unmute animation audio" else "Mute animation audio",
              tint = Color.White,
              modifier = Modifier.size(18.dp)
            )
          }
        }
      }
      Surface(
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.55f)
      ) {
        IconButton(
          onClick = onFinished,
          modifier = Modifier.testTag("video_overlay_close_button")
        ) {
          Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "Skip animation",
            tint = Color.White,
            modifier = Modifier.size(18.dp)
          )
        }
      }
    }
    }
  }
}

@Composable
fun RoomFullScreenEntryVideoOverlay(
  event: RoomEntryEvent?,
  isSpeakerMuted: Boolean,
  onFinished: () -> Unit
) {
  if (event == null || event.videoUrl.isBlank()) return

  val latestOnFinished by rememberUpdatedState(onFinished)
  var finishedDispatched by remember(event.eventId) { mutableStateOf(false) }
  fun dispatchFinishedOnce() {
    if (!finishedDispatched) {
      finishedDispatched = true
      latestOnFinished()
    }
  }

  var dragOffsetX by remember(event.eventId) { mutableFloatStateOf(0f) }

  // Full-screen (status bar to bottom bar), transparent, non-blocking overlay above entire room.
  // Supports horizontal swipe-to-dismiss.
  Box(
    modifier = Modifier
      .fillMaxSize()
      .offset { IntOffset(dragOffsetX.roundToInt(), 0) }
      .pointerInput(event.eventId) {
        detectHorizontalDragGestures(
          onHorizontalDrag = { _, dragAmount ->
            dragOffsetX += dragAmount
            if (abs(dragOffsetX) > 170f) {
              dispatchFinishedOnce()
            }
          },
          onDragEnd = {
            if (abs(dragOffsetX) > 110f) {
              dispatchFinishedOnce()
            } else {
              dragOffsetX = 0f
            }
          },
          onDragCancel = { dragOffsetX = 0f }
        )
      }
      .testTag("room_entry_fullscreen_video_overlay")
  ) {
    Media3VideoOverlay(
      videoSourceUrl = event.videoUrl,
      cacheKey = "entry_video_${event.userId}_${event.eventId}",
      mutedByDefault = isSpeakerMuted,
      showMuteToggle = false,
      showOverlayControls = false,
      useCoverResize = true,
      isMutedExternally = isSpeakerMuted,
      maxDurationMs = maxOf(event.durationSec.coerceIn(2, 15) * 1000L, 15_000L),
      modifier = Modifier.fillMaxSize(),
      onFinished = { dispatchFinishedOnce() }
    )

    Surface(
      shape = RoundedCornerShape(18.dp),
      color = Color(0xCC11152C),
      border = BorderStroke(1.2.dp, Color(event.secondaryColorHex).copy(alpha = 0.85f)),
      modifier = Modifier
        .align(Alignment.TopCenter)
        .statusBarsPadding()
        .padding(top = 12.dp, start = 16.dp, end = 16.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
      ) {
        UserAvatar(
          photoUrl = event.userAvatar,
          frameUrl = event.frameUrl,
          size = 26.dp
        )
        Text(
          text = "${event.userName} joined the room",
          color = Color.White,
          fontWeight = FontWeight.Bold,
          fontSize = 12.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
  }
}
