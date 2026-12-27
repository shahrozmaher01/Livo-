package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.LivoCustomIdDisplayCache
import com.example.data.remote.cloud.FirestoreAuthManager
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlin.math.floor

/**
 * Exact measured geometry of the uploaded 800×340 animated GIF (`res/raw/milo_custom_id_banner.gif`):
 * - Aspect ratio: 800 / 340 ≈ 2.3529
 * - Safe inner glowing red capsule (excluding golden crown above & curved side borders):
 *   x ∈ [0.178, 0.798] (width = 0.620, centered at 0.488)
 *   y ∈ [0.388, 0.630] (height = 0.242, centered at 0.509)
 */
object MiloCustomIdBannerSpec {
  const val ASPECT_RATIO: Float = 800f / 340f
  const val RED_BOX_LEFT_FRACTION: Float = 0.178f
  const val RED_BOX_WIDTH_FRACTION: Float = 0.620f
  const val RED_BOX_TOP_FRACTION: Float = 0.388f
  const val RED_BOX_HEIGHT_FRACTION: Float = 0.242f

  const val DEFAULT_MIN_FONT_SP: Float = 6f
  const val DEFAULT_MAX_FONT_SP: Float = 26f
}

/**
 * Pure deterministic auto-sizing estimate (used both as fallback & for unit testing).
 * Guarantees monotonic decrease as ID length grows while respecting [minFontSizeSp]..[maxFontSizeSp].
 */
fun estimateAutoIdFontSizeSp(
  idText: String,
  boxWidthDp: Float,
  boxHeightDp: Float,
  minFontSizeSp: Float = MiloCustomIdBannerSpec.DEFAULT_MIN_FONT_SP,
  maxFontSizeSp: Float = MiloCustomIdBannerSpec.DEFAULT_MAX_FONT_SP
): Float {
  val safeMin = minFontSizeSp.coerceAtLeast(4f)
  val safeMax = maxFontSizeSp.coerceAtLeast(safeMin)
  val len = idText.trim().length.coerceAtLeast(1)
  // Smooth length-based visual tier so short IDs look bold/large, medium IDs medium, long IDs smaller
  val tierFactor = when {
    len <= 5 -> 1.00f
    len <= 8 -> 0.86f
    len <= 12 -> 0.72f
    else -> 0.60f
  }
  // Vertical height cap (bold numerals stay crisp inside ~78% of red capsule height)
  val heightCap = (boxHeightDp * 0.78f * tierFactor).coerceIn(safeMin, safeMax)
  // Horizontal width cap (average bold digit glyph width ≈ 0.62em + slight tracking)
  val avgGlyphFactor = when {
    len <= 5 -> 0.68f
    len <= 8 -> 0.64f
    len <= 12 -> 0.61f
    else -> 0.58f
  }
  val widthCap = (boxWidthDp * 0.94f) / (len * avgGlyphFactor)
  val fitted = minOf(heightCap, widthCap)
  return (floor(fitted * 2f) / 2f).coerceIn(safeMin, safeMax)
}

/**
 * Lightweight single-document Firestore listener registry that keeps [LivoCustomIdDisplayCache]
 * synchronized in real time for any displayed user without restarting or reinstalling the app.
 * Uses reference counting so duplicate banners for the same user share one listener.
 */
private object LiveUserIdListenerRegistry {
  private data class Entry(var refCount: Int, val registration: ListenerRegistration)

  private val lock = Any()
  private val active = mutableMapOf<String, Entry>()

  private fun firestoreOrNull(context: Context): FirebaseFirestore? {
    if (!FirestoreAuthManager.isFirebaseInitialized(context)) return null
    if (runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull() == null) return null
    val dbId = runCatching { context.getString(R.string.firestore_database_id).trim() }.getOrDefault("")
    val projId = runCatching { FirebaseApp.getInstance().options.projectId.orEmpty() }.getOrDefault("")
    val useDefault = dbId.isBlank() ||
      dbId.equals("(default)", ignoreCase = true) ||
      (projId == "livo-d83b1" && dbId.startsWith("ai-studio-"))
    return runCatching {
      if (useDefault) FirebaseFirestore.getInstance() else FirebaseFirestore.getInstance(dbId)
    }.getOrNull()
  }

  private fun rawToId(raw: Any?): String = when (raw) {
    is String -> raw.trim()
    is Number -> raw.toLong().takeIf { it > 0L }?.toString().orEmpty()
    else -> ""
  }

  private fun rawToMillis(raw: Any?): Long? = when (raw) {
    is Timestamp -> raw.toDate().time
    is Number -> raw.toLong().takeIf { it > 0L }
    else -> null
  }

  fun retain(context: Context, userId: String) {
    if (userId.isBlank()) return
    synchronized(lock) {
      val existing = active[userId]
      if (existing != null) {
        existing.refCount++
        return
      }
      val db = firestoreOrNull(context.applicationContext ?: context) ?: return
      val reg = db.collection("users").document(userId).addSnapshotListener { snap, err ->
        if (err != null || snap == null || !snap.exists()) return@addSnapshotListener
        val data = snap.data ?: return@addSnapshotListener
        val currentId = rawToId(data["livoId"])
        if (currentId.isNotBlank()) {
          val permId = rawToId(data["permanentLivoId"]).ifBlank { currentId }
          val tempId = rawToId(data["tempLivoId"])
          val tempExp = rawToMillis(data["tempExpiresAt"])
          LivoCustomIdDisplayCache.put(
            uid = userId,
            currentId = currentId,
            permanentId = permId,
            tempId = tempId,
            tempExpiresAtMillis = tempExp
          )
        }
      }
      active[userId] = Entry(refCount = 1, registration = reg)
    }
  }

  fun release(userId: String) {
    if (userId.isBlank()) return
    synchronized(lock) {
      val entry = active[userId] ?: return
      entry.refCount--
      if (entry.refCount <= 0) {
        runCatching { entry.registration.remove() }
        active.remove(userId)
      }
    }
  }
}

/**
 * Observes the latest live MILO ID for [userId] directly from Firebase (via
 * [LivoCustomIdDisplayCache] + single-doc snapshot listener), falling back to [fallbackNumericId].
 * Never mutates the permanent Firebase Auth UID.
 */
@Composable
fun rememberLiveMiloDisplayId(
  userId: String?,
  fallbackNumericId: Long?
): String {
  val context = LocalContext.current
  val cleanUid = userId.orEmpty().trim()
  val cacheEntries by LivoCustomIdDisplayCache.entries.collectAsState()

  DisposableEffect(cleanUid) {
    if (cleanUid.isNotBlank()) {
      LiveUserIdListenerRegistry.retain(context, cleanUid)
    }
    onDispose {
      if (cleanUid.isNotBlank()) {
        LiveUserIdListenerRegistry.release(cleanUid)
      }
    }
  }

  return remember(cleanUid, fallbackNumericId, cacheEntries) {
    val cached = if (cleanUid.isNotBlank()) cacheEntries[cleanUid]?.currentId else null
    if (!cached.isNullOrBlank()) {
      cached
    } else {
      fallbackNumericId?.takeIf { it > 0L }?.toString().orEmpty()
    }
  }
}

/**
 * Live Firebase-synced Animated Custom User ID Banner for a MILO user.
 * Renders the exact uploaded animated GIF (`milo_custom_id_banner.gif`) with real-time
 * auto-sized ID text centered cleanly inside the red glowing banner area.
 */
@Composable
fun AnimatedUserIdBanner(
  userId: String?,
  fallbackNumericId: Long?,
  modifier: Modifier = Modifier,
  bannerWidth: Dp? = null,
  minFontSizeSp: Float = MiloCustomIdBannerSpec.DEFAULT_MIN_FONT_SP,
  maxFontSizeSp: Float = MiloCustomIdBannerSpec.DEFAULT_MAX_FONT_SP,
  textColor: Color = Color(0xFFFFF8DC),
  enableCopyOnTap: Boolean = true,
  requireOwnership: Boolean = true,
  onComputedFontSize: ((Float) -> Unit)? = null,
  testTagValue: String = "animated_custom_id_banner"
) {
  val context = LocalContext.current
  val cleanUid = userId.orEmpty().trim()
  val liveId = rememberLiveMiloDisplayId(userId = userId, fallbackNumericId = fallbackNumericId)

  DisposableEffect(cleanUid, requireOwnership) {
    if (requireOwnership && cleanUid.isNotBlank()) {
      com.example.data.repository.CuteIdFrameOwnershipStore.retainListener(context, cleanUid)
    }
    onDispose {
      if (requireOwnership && cleanUid.isNotBlank()) {
        com.example.data.repository.CuteIdFrameOwnershipStore.releaseListener(cleanUid)
      }
    }
  }
  val cuteStates by com.example.data.repository.CuteIdFrameOwnershipStore.states.collectAsState()
  val hasCuteFrame = !requireOwnership || (
    cleanUid.isNotBlank() && (
      cuteStates[cleanUid]?.shouldDisplayCuteFrame
        ?: com.example.data.repository.CuteIdFrameOwnershipStore.currentState(context, cleanUid).shouldDisplayCuteFrame
      )
    )

  val clickableMod = if (enableCopyOnTap && liveId.isNotBlank()) {
    Modifier.clickable {
      val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
      cm?.setPrimaryClip(ClipData.newPlainText("MILO ID", liveId))
      Toast.makeText(context, "MILO ID copied: $liveId", Toast.LENGTH_SHORT).show()
    }
  } else {
    Modifier
  }

  if (!hasCuteFrame) {
    Text(
      text = "ID: ${liveId.ifBlank { "—" }}",
      color = Color(0xFFE2E8F0),
      fontSize = 11.5.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      modifier = modifier.then(clickableMod).testTag(testTagValue)
    )
    return
  }

  AnimatedCustomIdBanner(
    displayId = liveId.ifBlank { "—" },
    modifier = modifier.then(clickableMod),
    bannerWidth = bannerWidth,
    minFontSizeSp = minFontSizeSp,
    maxFontSizeSp = maxFontSizeSp,
    textColor = textColor,
    onComputedFontSize = onComputedFontSize,
    testTagValue = testTagValue
  )
}

/**
 * Core Animated Custom User ID Banner displaying [displayId] inside the exact uploaded animated GIF.
 * Uses [rememberTextMeasurer] to dynamically shrink/grow font size between [minFontSizeSp] and
 * [maxFontSizeSp] so every digit fits horizontally & vertically centered with zero cropping/overflow.
 */
@Composable
fun AnimatedCustomIdBanner(
  displayId: String,
  modifier: Modifier = Modifier,
  bannerWidth: Dp? = null,
  minFontSizeSp: Float = MiloCustomIdBannerSpec.DEFAULT_MIN_FONT_SP,
  maxFontSizeSp: Float = MiloCustomIdBannerSpec.DEFAULT_MAX_FONT_SP,
  textColor: Color = Color(0xFFFFF8DC),
  onComputedFontSize: ((Float) -> Unit)? = null,
  testTagValue: String = "animated_custom_id_banner"
) {
  val context = LocalContext.current
  val density = LocalDensity.current
  val textMeasurer = rememberTextMeasurer()
  val cleanId = displayId.trim().ifBlank { "—" }

  val imageRequest = remember(context) {
    ImageRequest.Builder(context)
      .data(R.raw.milo_custom_id_banner)
      .crossfade(false)
      .allowHardware(false)
      .build()
  }

  val sizingMod = if (bannerWidth != null) {
    modifier.width(bannerWidth).aspectRatio(MiloCustomIdBannerSpec.ASPECT_RATIO)
  } else {
    modifier.aspectRatio(MiloCustomIdBannerSpec.ASPECT_RATIO)
  }

  BoxWithConstraints(
    modifier = sizingMod
      .semantics { contentDescription = "MILO ID $cleanId" }
      .testTag(testTagValue)
  ) {
    // 1. Exact uploaded animated GIF (golden wings, crown, ID medallion, glowing red bar, transparent bg)
    AsyncImage(
      model = imageRequest,
      contentDescription = "Animated MILO ID Banner",
      contentScale = ContentScale.Fit,
      modifier = Modifier.fillMaxSize()
    )

    // 2. Precisely aligned red glowing banner interior overlay
    val boxLeft = maxWidth * MiloCustomIdBannerSpec.RED_BOX_LEFT_FRACTION
    val boxWidth = maxWidth * MiloCustomIdBannerSpec.RED_BOX_WIDTH_FRACTION
    val boxTop = maxHeight * MiloCustomIdBannerSpec.RED_BOX_TOP_FRACTION
    val boxHeight = maxHeight * MiloCustomIdBannerSpec.RED_BOX_HEIGHT_FRACTION

    val maxAvailWidthPx = with(density) { (boxWidth * 0.93f).toPx().coerceAtLeast(1f) }
    val maxAvailHeightPx = with(density) { (boxHeight * 0.88f).toPx().coerceAtLeast(1f) }

    val letterSpacingEm: TextUnit = remember(cleanId.length) {
      when {
        cleanId.length <= 5 -> 1.4.sp
        cleanId.length <= 8 -> 0.8.sp
        cleanId.length <= 12 -> 0.35.sp
        else -> 0.sp
      }
    }

    val safeMinSp = minFontSizeSp.coerceAtLeast(4f)
    val safeMaxSp = maxFontSizeSp.coerceAtLeast(safeMinSp)

    // Measure exact rendered text bounds and shrink in 0.5sp steps until complete ID fits cleanly
    val fittedFontSizeSp = remember(cleanId, maxAvailWidthPx, maxAvailHeightPx, safeMinSp, safeMaxSp, letterSpacingEm) {
      val heuristic = estimateAutoIdFontSizeSp(
        idText = cleanId,
        boxWidthDp = boxWidth.value,
        boxHeightDp = boxHeight.value,
        minFontSizeSp = safeMinSp,
        maxFontSizeSp = safeMaxSp
      )
      var candidate = heuristic.coerceIn(safeMinSp, safeMaxSp)
      var chosen = safeMinSp
      var found = false
      while (candidate >= safeMinSp) {
        val style = TextStyle(
          fontSize = candidate.sp,
          fontWeight = FontWeight.ExtraBold,
          letterSpacing = letterSpacingEm,
          textAlign = TextAlign.Center
        )
        val measured = textMeasurer.measure(
          text = cleanId,
          style = style,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Clip
        )
        if (!measured.didOverflowWidth &&
          measured.size.width <= maxAvailWidthPx &&
          measured.size.height <= maxAvailHeightPx
        ) {
          chosen = candidate
          found = true
          break
        }
        candidate -= 0.5f
      }
      if (!found) safeMinSp else chosen
    }

    LaunchedEffect(fittedFontSizeSp) {
      onComputedFontSize?.invoke(fittedFontSizeSp)
    }

    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .offset(x = boxLeft, y = boxTop)
        .width(boxWidth)
        .height(boxHeight)
    ) {
      Text(
        text = cleanId,
        color = textColor,
        fontSize = fittedFontSizeSp.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = letterSpacingEm,
        textAlign = TextAlign.Center,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        style = TextStyle(
          shadow = Shadow(
            color = Color(0xE630000A),
            offset = Offset(0f, 1.5f),
            blurRadius = 4f
          )
        ),
        modifier = Modifier.testTag("${testTagValue}_text")
      )
    }
  }
}
