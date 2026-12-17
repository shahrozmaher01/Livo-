package com.example.ui.screens.room

import android.content.Context
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import com.example.data.model.EmojiCharacterType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ============================================================================
// Lightweight In-Memory Cached Lottie JSON Vector Overlay (100% Transparent)
// ============================================================================

private data class LottieKeyframedLayer(
  val name: String,
  val shapeType: String, // "el" | "sr"
  val color: Color,
  val startPos: Offset,
  val endPos: Offset,
  val startScale: Float,
  val endScale: Float,
  val startRotation: Float,
  val endRotation: Float,
  val radiusPx: Float
)

private data class CachedLottieVector(
  val width: Float,
  val height: Float,
  val layers: List<LottieKeyframedLayer>
)

private object LottieAssetCache {
  private val cache = ConcurrentHashMap<String, CachedLottieVector>()

  fun loadCachedOrParse(context: Context, assetUri: String): CachedLottieVector? {
    cache[assetUri]?.let { return it }
    val assetPath = assetUri.removePrefix("asset://").removePrefix("file:///android_asset/")
    if (assetPath.isBlank() || !assetPath.endsWith(".json", ignoreCase = true)) return null
    val parsed = runCatching {
      val jsonText = context.assets.open(assetPath).bufferedReader().use { it.readText() }
      parseLottieVector(jsonText)
    }.getOrNull() ?: return null
    cache[assetUri] = parsed
    return parsed
  }

  private fun parseLottieVector(rawJson: String): CachedLottieVector {
    val root = JSONObject(rawJson)
    val w = root.optDouble("w", 120.0).toFloat().coerceAtLeast(1f)
    val h = root.optDouble("h", 120.0).toFloat().coerceAtLeast(1f)
    val layersArr = root.optJSONArray("layers")
    val layers = mutableListOf<LottieKeyframedLayer>()
    if (layersArr != null) {
      for (i in 0 until layersArr.length()) {
        val layer = layersArr.optJSONObject(i) ?: continue
        val ks = layer.optJSONObject("ks") ?: continue
        val shapes = layer.optJSONArray("shapes") ?: continue
        var shapeType = "el"
        var radius = 12f
        var color = Color(0xFFF43F5E)
        for (sIdx in 0 until shapes.length()) {
          val sh = shapes.optJSONObject(sIdx) ?: continue
          when (sh.optString("ty")) {
            "el" -> {
              shapeType = "el"
              val sObj = sh.optJSONObject("s")?.optJSONArray("k")
              if (sObj != null && sObj.length() > 0) {
                radius = (sObj.optDouble(0, 14.0).toFloat() / 2f).coerceAtLeast(4f)
              }
            }
            "sr" -> {
              shapeType = "sr"
              radius = sh.optJSONObject("or")?.optDouble("k", 13.0)?.toFloat() ?: 13f
            }
            "fl" -> {
              val cArr = sh.optJSONObject("c")?.optJSONArray("k")
              if (cArr != null && cArr.length() >= 3) {
                color = Color(
                  red = cArr.optDouble(0, 1.0).toFloat().coerceIn(0f, 1f),
                  green = cArr.optDouble(1, 0.5).toFloat().coerceIn(0f, 1f),
                  blue = cArr.optDouble(2, 0.7).toFloat().coerceIn(0f, 1f),
                  alpha = cArr.optDouble(3, 0.9).toFloat().coerceIn(0.15f, 1f)
                )
              }
            }
          }
        }
        val (pStart, pEnd) = parseVec2Endpoints(ks.optJSONObject("p"), w / 2f, h / 2f)
        val (sStart, sEnd) = parseScaleEndpoints(ks.optJSONObject("s"))
        val (rStart, rEnd) = parseScalarEndpoints(ks.optJSONObject("r"), 0f)
        layers += LottieKeyframedLayer(
          name = layer.optString("nm", "layer_$i"),
          shapeType = shapeType,
          color = color,
          startPos = pStart,
          endPos = pEnd,
          startScale = sStart,
          endScale = sEnd,
          startRotation = rStart,
          endRotation = rEnd,
          radiusPx = radius
        )
      }
    }
    return CachedLottieVector(w, h, layers)
  }

  private fun parseVec2Endpoints(obj: JSONObject?, defX: Float, defY: Float): Pair<Offset, Offset> {
    if (obj == null) return Offset(defX, defY) to Offset(defX, defY)
    val animated = obj.optInt("a", 0) == 1
    val k = obj.optJSONArray("k") ?: return Offset(defX, defY) to Offset(defX, defY)
    if (!animated) {
      val pt = Offset(k.optDouble(0, defX.toDouble()).toFloat(), k.optDouble(1, defY.toDouble()).toFloat())
      return pt to pt
    }
    val first = k.optJSONObject(0)?.optJSONArray("s")
    val last = k.optJSONObject(k.length() - 1)?.optJSONArray("s")
    val p0 = if (first != null) Offset(first.optDouble(0, defX.toDouble()).toFloat(), first.optDouble(1, defY.toDouble()).toFloat()) else Offset(defX, defY)
    val p1 = if (last != null) Offset(last.optDouble(0, p0.x.toDouble()).toFloat(), last.optDouble(1, p0.y.toDouble()).toFloat()) else p0
    return p0 to p1
  }

  private fun parseScaleEndpoints(obj: JSONObject?): Pair<Float, Float> {
    if (obj == null) return 0.9f to 1.0f
    val animated = obj.optInt("a", 0) == 1
    val k = obj.optJSONArray("k") ?: return 0.9f to 1.0f
    if (!animated) {
      val s = (k.optDouble(0, 100.0).toFloat() / 100f).coerceIn(0.2f, 1.8f)
      return s to s
    }
    val first = k.optJSONObject(0)?.optJSONArray("s")
    val mid = k.optJSONObject(k.length() / 2)?.optJSONArray("s")
    val s0 = ((first?.optDouble(0, 80.0) ?: 80.0).toFloat() / 100f).coerceIn(0.2f, 1.8f)
    val s1 = ((mid?.optDouble(0, 105.0) ?: 105.0).toFloat() / 100f).coerceIn(0.2f, 1.8f)
    return s0 to s1
  }

  private fun parseScalarEndpoints(obj: JSONObject?, defVal: Float): Pair<Float, Float> {
    if (obj == null) return defVal to defVal
    val animated = obj.optInt("a", 0) == 1
    if (!animated) {
      val v = obj.optDouble("k", defVal.toDouble()).toFloat()
      return v to v
    }
    val k = obj.optJSONArray("k") ?: return defVal to defVal
    val first = k.optJSONObject(0)?.optJSONArray("s")?.optDouble(0, defVal.toDouble())?.toFloat() ?: defVal
    val last = k.optJSONObject(k.length() - 1)?.optJSONArray("s")?.optDouble(0, first.toDouble())?.toFloat() ?: first
    return first to last
  }
}

@Composable
fun LottieAssetStickerOverlay(
  assetUri: String,
  modifier: Modifier = Modifier
) {
  if (assetUri.isBlank() || !assetUri.endsWith(".json", ignoreCase = true)) return
  val context = LocalContext.current
  val vector by produceState<CachedLottieVector?>(initialValue = null, key1 = assetUri) {
    value = withContext(Dispatchers.IO) {
      LottieAssetCache.loadCachedOrParse(context, assetUri)
    }
  }
  val v = vector ?: return
  val inf = rememberInfiniteTransition(label = "lottie_overlay_$assetUri")
  val t by inf.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(1400, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Restart
    ),
    label = "lottie_progress"
  )

  Canvas(modifier = modifier) {
    val sx = size.width / v.width
    val sy = size.height / v.height
    val fade = when {
      t < 0.15f -> t / 0.15f
      t > 0.85f -> (1f - t) / 0.15f
      else -> 1f
    }.coerceIn(0f, 1f)

    v.layers.forEach { layer ->
      val x = (layer.startPos.x + (layer.endPos.x - layer.startPos.x) * t) * sx
      val y = (layer.startPos.y + (layer.endPos.y - layer.startPos.y) * t) * sy
      val sc = layer.startScale + (layer.endScale - layer.startScale) * kotlin.math.sin(t * PI).toFloat()
      val rot = layer.startRotation + (layer.endRotation - layer.startRotation) * t
      val r = layer.radiusPx * sc * kotlin.math.min(sx, sy)
      val c = layer.color.copy(alpha = layer.color.alpha * fade)

      rotate(degrees = rot, pivot = Offset(x, y)) {
        if (layer.shapeType == "sr") {
          drawStar(center = Offset(x, y), outerR = r, innerR = r * 0.45f, color = c)
        } else {
          drawCircle(color = c, radius = r, center = Offset(x, y))
        }
      }
    }
  }
}

// ============================================================================
// Video-Inspired Transparent-Background Cute Kawaii Character Canvas Renderer
// ============================================================================

@Composable
fun CuteAnimatedCharacterSticker(
  characterType: EmojiCharacterType,
  animationUrl: String = "",
  isCompactPreview: Boolean = false,
  modifier: Modifier = Modifier
) {
  val inf = rememberInfiniteTransition(label = "cute_char_${characterType.name}")
  val phase by inf.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = if (isCompactPreview) 1100 else 860, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse
    ),
    label = "phase"
  )
  val cycle by inf.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1500, easing = LinearEasing),
      repeatMode = RepeatMode.Restart
    ),
    label = "cycle"
  )

  Box(modifier = modifier) {
    if (!isCompactPreview && animationUrl.endsWith(".json", ignoreCase = true)) {
      LottieAssetStickerOverlay(
        assetUri = animationUrl,
        modifier = Modifier.fillMaxSize()
      )
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
      val s = kotlin.math.min(size.width, size.height)
      val cx = size.width * 0.5f
      val cy = size.height * 0.54f
      val outline = Color(0xFF231F29)
      val stickerWhite = Color(0xFFFFFFFF)
      val mochiBody = Color(0xFFFFFDF9)
      val blushPink = Color(0xFFFF9DB8)
      val heartRed = Color(0xFFF43F5E)
      val strokeW = (s * 0.038f).coerceAtLeast(1.8f)

      when (characterType) {
        EmojiCharacterType.BLOSSOM_CAT_CLAP -> {
          val bounceY = -s * 0.04f * phase
          // Pink sakura blossoms swirling on top corners
          drawBlossomFlower(Offset(cx - s * 0.30f, cy - s * 0.28f - s * 0.04f * phase), s * 0.11f, Color(0xFFF9A8D4))
          drawBlossomFlower(Offset(cx + s * 0.31f, cy - s * 0.26f - s * 0.03f * (1f - phase)), s * 0.10f, Color(0xFFF472B6))
          drawTinyHeart(Offset(cx + s * 0.24f, cy - s * 0.38f - s * 0.05f * cycle), s * 0.09f, heartRed)
          // Chubby white cat body with white sticker border
          drawMochiCatHeadAndBody(cx, cy + bounceY, s * 0.33f, mochiBody, stickerWhite, outline, strokeW, earTilt = phase * 5f)
          // Rosy cheeks & happy curved "^ ^" eyes
          drawBlushCheeks(cx, cy + bounceY + s * 0.04f, s * 0.14f, s * 0.055f, blushPink)
          drawHappyArcEyes(cx, cy + bounceY - s * 0.02f, s * 0.095f, outline, strokeW)
          drawHappyOpenMouth(Offset(cx, cy + bounceY + s * 0.06f), s * 0.065f, outline, Color(0xFFFB7185))
          // Clapping paws
          val pawOffset = s * 0.035f * kotlin.math.sin(cycle * 2f * PI).toFloat()
          drawCircle(mochiBody, s * 0.065f, Offset(cx - s * 0.075f + pawOffset, cy + bounceY + s * 0.18f))
          drawCircle(outline, s * 0.065f, Offset(cx - s * 0.075f + pawOffset, cy + bounceY + s * 0.18f), style = Stroke(strokeW * 0.85f))
          drawCircle(mochiBody, s * 0.065f, Offset(cx + s * 0.075f - pawOffset, cy + bounceY + s * 0.18f))
          drawCircle(outline, s * 0.065f, Offset(cx + s * 0.075f - pawOffset, cy + bounceY + s * 0.18f), style = Stroke(strokeW * 0.85f))
        }

        EmojiCharacterType.IDEA_MOCHI -> {
          val bounceY = -s * 0.035f * phase
          // Glowing lightbulb above head
          val bulbCenter = Offset(cx + s * 0.16f, cy - s * 0.34f + bounceY * 0.6f)
          drawCircle(Color(0xFFFDE047).copy(alpha = 0.45f + 0.35f * phase), s * 0.15f, bulbCenter)
          drawCircle(Color(0xFFFEF08A), s * 0.085f, bulbCenter)
          drawCircle(outline, s * 0.085f, bulbCenter, style = Stroke(strokeW * 0.75f))
          for (a in 0..4) {
            val ang = (-140 + a * 35) * PI / 180.0
            val r1 = s * 0.11f
            val r2 = s * (0.16f + 0.03f * phase)
            drawLine(
              color = Color(0xFFFACC15),
              start = Offset(bulbCenter.x + (cos(ang) * r1).toFloat(), bulbCenter.y + (sin(ang) * r1).toFloat()),
              end = Offset(bulbCenter.x + (cos(ang) * r2).toFloat(), bulbCenter.y + (sin(ang) * r2).toFloat()),
              strokeWidth = strokeW * 0.75f,
              cap = StrokeCap.Round
            )
          }
          drawMochiRoundBody(cx, cy + bounceY + s * 0.03f, s * 0.32f, mochiBody, stickerWhite, outline, strokeW)
          drawBlushCheeks(cx, cy + bounceY + s * 0.05f, s * 0.14f, s * 0.05f, blushPink)
          drawDotEyes(cx, cy + bounceY - s * 0.01f, s * 0.095f, s * 0.028f, outline)
          drawSmallCatSmile(Offset(cx, cy + bounceY + s * 0.04f), s * 0.04f, outline, strokeW)
        }

        EmojiCharacterType.CONFUSED_MOCHI -> {
          val tilt = -8f + 16f * phase
          // Floating question marks above
          drawQuestionMark(Offset(cx - s * 0.18f, cy - s * 0.36f - s * 0.04f * phase), s * 0.10f, Color(0xFFF472B6), strokeW)
          drawQuestionMark(Offset(cx + s * 0.20f, cy - s * 0.34f - s * 0.04f * (1f - phase)), s * 0.09f, Color(0xFF38BDF8), strokeW)
          rotate(degrees = tilt, pivot = Offset(cx, cy)) {
            drawMochiRoundBody(cx, cy + s * 0.04f, s * 0.31f, mochiBody, stickerWhite, outline, strokeW)
            drawBlushCheeks(cx, cy + s * 0.07f, s * 0.13f, s * 0.05f, blushPink)
            drawDotEyes(cx, cy + s * 0.01f, s * 0.09f, s * 0.026f, outline)
            // Tiny confused wavy mouth
            drawLine(outline, Offset(cx - s * 0.03f, cy + s * 0.07f), Offset(cx + s * 0.03f, cy + s * 0.06f), strokeWidth = strokeW * 0.8f, cap = StrokeCap.Round)
          }
        }

        EmojiCharacterType.COUPLE_HUG -> {
          val sway = s * 0.025f * phase
          drawTinyHeart(Offset(cx, cy - s * 0.36f - s * 0.04f * cycle), s * 0.11f, heartRed)
          drawTinyHeart(Offset(cx - s * 0.24f, cy - s * 0.28f - s * 0.03f * phase), s * 0.075f, Color(0xFFF472B6))
          // Left white mochi + Right cream-gold mochi
          drawMochiRoundBody(cx - s * 0.15f + sway, cy + s * 0.04f, s * 0.22f, mochiBody, stickerWhite, outline, strokeW * 0.9f)
          drawMochiRoundBody(cx + s * 0.15f - sway, cy + s * 0.03f, s * 0.22f, Color(0xFFFEF08A), stickerWhite, outline, strokeW * 0.9f)
          drawHappyArcEyes(cx - s * 0.15f + sway, cy + s * 0.01f, s * 0.06f, outline, strokeW * 0.85f)
          drawHappyArcEyes(cx + s * 0.15f - sway, cy, s * 0.06f, outline, strokeW * 0.85f)
          drawBlushCheeks(cx - s * 0.15f + sway, cy + s * 0.06f, s * 0.08f, s * 0.038f, blushPink)
          drawBlushCheeks(cx + s * 0.15f - sway, cy + s * 0.05f, s * 0.08f, s * 0.038f, blushPink)
        }

        EmojiCharacterType.PUPPY_HEART -> {
          val hopY = -s * 0.04f * phase
          // Floppy white puppy ears
          val earFlap = phase * 10f
          rotate(degrees = -18f - earFlap, pivot = Offset(cx - s * 0.22f, cy + hopY - s * 0.12f)) {
            drawOval(stickerWhite, Offset(cx - s * 0.34f, cy + hopY - s * 0.14f), Size(s * 0.16f, s * 0.26f))
            drawOval(mochiBody, Offset(cx - s * 0.32f, cy + hopY - s * 0.12f), Size(s * 0.13f, s * 0.22f))
            drawOval(outline, Offset(cx - s * 0.32f, cy + hopY - s * 0.12f), Size(s * 0.13f, s * 0.22f), style = Stroke(strokeW * 0.9f))
          }
          rotate(degrees = 18f + earFlap, pivot = Offset(cx + s * 0.22f, cy + hopY - s * 0.12f)) {
            drawOval(stickerWhite, Offset(cx + s * 0.18f, cy + hopY - s * 0.14f), Size(s * 0.16f, s * 0.26f))
            drawOval(mochiBody, Offset(cx + s * 0.19f, cy + hopY - s * 0.12f), Size(s * 0.13f, s * 0.22f))
            drawOval(outline, Offset(cx + s * 0.19f, cy + hopY - s * 0.12f), Size(s * 0.13f, s * 0.22f), style = Stroke(strokeW * 0.9f))
          }
          drawMochiRoundBody(cx, cy + hopY, s * 0.28f, mochiBody, stickerWhite, outline, strokeW)
          drawDotEyes(cx, cy + hopY - s * 0.04f, s * 0.085f, s * 0.025f, outline)
          drawBlushCheeks(cx, cy + hopY + s * 0.02f, s * 0.12f, s * 0.045f, blushPink)
          // Big red heart held in front
          drawTinyHeart(Offset(cx, cy + hopY + s * 0.16f), s * (0.17f + 0.03f * phase), heartRed)
        }

        EmojiCharacterType.KITTY_PEW_HEARTS -> {
          val bounceY = -s * 0.03f * phase
          drawMochiCatHeadAndBody(cx - s * 0.05f, cy + bounceY, s * 0.30f, mochiBody, stickerWhite, outline, strokeW)
          // Shooting heart projectiles to top-right
          val hScale = 0.09f + 0.03f * phase
          drawTinyHeart(Offset(cx + s * (0.20f + 0.08f * cycle), cy - s * (0.10f + 0.12f * cycle)), s * hScale, heartRed)
          drawTinyHeart(Offset(cx + s * (0.28f + 0.06f * cycle), cy - s * (0.26f + 0.08f * cycle)), s * (hScale * 0.8f), Color(0xFFF472B6))
          drawBlushCheeks(cx - s * 0.05f, cy + bounceY + s * 0.04f, s * 0.12f, s * 0.048f, blushPink)
          // One open dot eye, one winking '>' eye
          drawCircle(outline, s * 0.026f, Offset(cx - s * 0.14f, cy + bounceY - s * 0.02f))
          drawLine(outline, Offset(cx + s * 0.02f, cy + bounceY - s * 0.04f), Offset(cx + s * 0.06f, cy + bounceY - s * 0.02f), strokeW * 0.9f, StrokeCap.Round)
          drawLine(outline, Offset(cx + s * 0.02f, cy + bounceY), Offset(cx + s * 0.06f, cy + bounceY - s * 0.02f), strokeW * 0.9f, StrokeCap.Round)
          drawSmallCatSmile(Offset(cx - s * 0.05f, cy + bounceY + s * 0.04f), s * 0.04f, outline, strokeW)
        }

        EmojiCharacterType.CRYING_MOUSE -> {
          val shakeX = s * 0.02f * kotlin.math.sin(cycle * 4f * PI).toFloat()
          val mouseGrey = Color(0xFF9CA3AF)
          val earPink = Color(0xFFF9A8D4)
          val tearBlue = Color(0xFF38BDF8)
          // Big round mouse ears
          for (side in listOf(-1f, 1f)) {
            val ex = cx + shakeX + side * s * 0.22f
            val ey = cy - s * 0.22f
            drawCircle(stickerWhite, s * 0.135f, Offset(ex, ey))
            drawCircle(mouseGrey, s * 0.11f, Offset(ex, ey))
            drawCircle(outline, s * 0.11f, Offset(ex, ey), style = Stroke(strokeW * 0.9f))
            drawCircle(earPink, s * 0.06f, Offset(ex, ey))
          }
          drawMochiRoundBody(cx + shakeX, cy + s * 0.02f, s * 0.27f, mouseGrey, stickerWhite, outline, strokeW)
          // Waterfall crying streams!
          val tearDrop = s * 0.06f * cycle
          for (side in listOf(-1f, 1f)) {
            val tx = cx + shakeX + side * s * 0.10f
            drawOval(tearBlue, Offset(tx - s * 0.035f, cy - s * 0.03f), Size(s * 0.07f, s * 0.22f))
            drawCircle(Color(0xFF7DD3FC), s * 0.042f, Offset(tx + side * s * 0.05f, cy + s * 0.16f + tearDrop))
          }
          // Wide open sobbing mouth
          drawOval(Color(0xFFFB7185), Offset(cx + shakeX - s * 0.06f, cy + s * 0.06f), Size(s * 0.12f, s * 0.09f))
          drawOval(outline, Offset(cx + shakeX - s * 0.06f, cy + s * 0.06f), Size(s * 0.12f, s * 0.09f), style = Stroke(strokeW * 0.8f))
        }

        EmojiCharacterType.PANDA_WAVE -> {
          val bounceY = -s * 0.035f * phase
          val darkPanda = Color(0xFF1F2937)
          // Panda round dark ears
          for (side in listOf(-1f, 1f)) {
            drawCircle(stickerWhite, s * 0.11f, Offset(cx + side * s * 0.21f, cy + bounceY - s * 0.21f))
            drawCircle(darkPanda, s * 0.085f, Offset(cx + side * s * 0.21f, cy + bounceY - s * 0.21f))
          }
          drawMochiRoundBody(cx, cy + bounceY + s * 0.02f, s * 0.29f, mochiBody, stickerWhite, outline, strokeW)
          // Panda eye patches
          for (side in listOf(-1f, 1f)) {
            drawOval(darkPanda, Offset(cx + side * s * 0.10f - s * 0.06f, cy + bounceY - s * 0.07f), Size(s * 0.12f, s * 0.095f))
            drawCircle(Color.White, s * 0.018f, Offset(cx + side * s * 0.09f, cy + bounceY - s * 0.03f))
          }
          drawBlushCheeks(cx, cy + bounceY + s * 0.05f, s * 0.14f, s * 0.045f, blushPink)
          drawHappyOpenMouth(Offset(cx, cy + bounceY + s * 0.06f), s * 0.055f, outline, Color(0xFFFB7185))
          // Waving panda paw
          val waveAngle = -20f + 40f * phase
          rotate(degrees = waveAngle, pivot = Offset(cx + s * 0.25f, cy + bounceY + s * 0.10f)) {
            drawOval(darkPanda, Offset(cx + s * 0.23f, cy + bounceY - s * 0.08f), Size(s * 0.11f, s * 0.18f))
          }
        }

        EmojiCharacterType.DJ_BEAR_HEADPHONES -> {
          val grooveTilt = -7f + 14f * phase
          val bearBrown = Color(0xFFA66E4E)
          val hpDark = Color(0xFF334155)
          // Floating musical notes
          drawMusicNote(Offset(cx - s * 0.30f, cy - s * 0.30f - s * 0.05f * cycle), s * 0.11f, Color(0xFF22D3EE), strokeW)
          drawMusicNote(Offset(cx + s * 0.30f, cy - s * 0.28f - s * 0.05f * ((cycle + 0.5f) % 1f)), s * 0.10f, Color(0xFFF472B6), strokeW)
          rotate(degrees = grooveTilt, pivot = Offset(cx, cy)) {
            // Bear ears
            for (side in listOf(-1f, 1f)) {
              drawCircle(stickerWhite, s * 0.10f, Offset(cx + side * s * 0.20f, cy - s * 0.21f))
              drawCircle(bearBrown, s * 0.08f, Offset(cx + side * s * 0.20f, cy - s * 0.21f))
              drawCircle(outline, s * 0.08f, Offset(cx + side * s * 0.20f, cy - s * 0.21f), style = Stroke(strokeW * 0.85f))
            }
            // Headphone band
            drawArc(
              color = hpDark,
              startAngle = 195f,
              sweepAngle = 150f,
              useCenter = false,
              topLeft = Offset(cx - s * 0.31f, cy - s * 0.31f),
              size = Size(s * 0.62f, s * 0.56f),
              style = Stroke(strokeW * 1.5f, cap = StrokeCap.Round)
            )
            drawMochiRoundBody(cx, cy + s * 0.02f, s * 0.28f, bearBrown, stickerWhite, outline, strokeW)
            // Headphone cups
            for (side in listOf(-1f, 1f)) {
              drawRoundRect(hpDark, Offset(cx + side * s * 0.26f - s * 0.055f, cy - s * 0.09f), Size(s * 0.11f, s * 0.18f), CornerRadius(s * 0.05f))
            }
            drawHappyArcEyes(cx, cy - s * 0.02f, s * 0.085f, Color(0xFF1F1714), strokeW)
            drawBlushCheeks(cx, cy + s * 0.04f, s * 0.13f, s * 0.045f, Color(0xFFFDA4AF))
            drawSmallCatSmile(Offset(cx, cy + s * 0.05f), s * 0.04f, outline, strokeW)
          }
        }

        EmojiCharacterType.BLOW_KISS_MOCHI -> {
          val bounceY = -s * 0.03f * phase
          drawMochiRoundBody(cx - s * 0.03f, cy + bounceY + s * 0.02f, s * 0.29f, mochiBody, stickerWhite, outline, strokeW)
          drawBlushCheeks(cx - s * 0.03f, cy + bounceY + s * 0.05f, s * 0.12f, s * 0.05f, blushPink)
          drawHappyArcEyes(cx - s * 0.03f, cy + bounceY - s * 0.02f, s * 0.085f, outline, strokeW)
          // Pucker '3' kiss mouth
          drawCircle(Color(0xFFF43F5E), s * 0.03f, Offset(cx + s * 0.04f, cy + bounceY + s * 0.06f))
          // Floating heart kiss drifting out
          drawTinyHeart(Offset(cx + s * (0.22f + 0.08f * cycle), cy - s * (0.04f + 0.16f * cycle)), s * (0.10f + 0.03f * phase), heartRed)
          drawTinyHeart(Offset(cx + s * (0.31f + 0.05f * cycle), cy - s * (0.20f + 0.10f * cycle)), s * 0.07f, Color(0xFFF472B6))
        }

        EmojiCharacterType.POUT_STEAM_MOCHI -> {
          val shake = s * 0.018f * kotlin.math.sin(cycle * 5f * PI).toFloat()
          // Puffy cartoon steam clouds above head
          drawCircle(Color.White.copy(alpha = 0.9f), s * (0.06f + 0.02f * phase), Offset(cx + s * 0.22f, cy - s * 0.32f - s * 0.04f * phase))
          drawCircle(Color.White.copy(alpha = 0.85f), s * 0.045f, Offset(cx + s * 0.28f, cy - s * 0.24f))
          drawMochiRoundBody(cx + shake, cy + s * 0.03f, s * 0.30f, mochiBody, stickerWhite, outline, strokeW)
          drawBlushCheeks(cx + shake, cy + s * 0.06f, s * 0.14f, s * 0.065f, Color(0xFFFDA4AF))
          // Cute angled furrowed eyes
          drawDotEyes(cx + shake, cy, s * 0.09f, s * 0.025f, outline)
          drawLine(outline, Offset(cx + shake - s * 0.13f, cy - s * 0.06f), Offset(cx + shake - s * 0.04f, cy - s * 0.02f), strokeW * 0.85f, StrokeCap.Round)
          drawLine(outline, Offset(cx + shake + s * 0.13f, cy - s * 0.06f), Offset(cx + shake + s * 0.04f, cy - s * 0.02f), strokeW * 0.85f, StrokeCap.Round)
        }

        EmojiCharacterType.PARTY_SKIRT_KITTY -> {
          val sway = -10f + 20f * phase
          drawStar(Offset(cx - s * 0.30f, cy - s * 0.28f), s * 0.075f, s * 0.035f, Color(0xFFFACC15))
          drawStar(Offset(cx + s * 0.30f, cy - s * 0.24f), s * 0.07f, s * 0.03f, Color(0xFF38BDF8))
          rotate(degrees = sway, pivot = Offset(cx, cy + s * 0.12f)) {
            drawMochiCatHeadAndBody(cx, cy - s * 0.04f, s * 0.26f, mochiBody, stickerWhite, outline, strokeW)
            // Pink ruffled party skirt below
            val skirtPath = Path().apply {
              moveTo(cx - s * 0.14f, cy + s * 0.13f)
              lineTo(cx + s * 0.14f, cy + s * 0.13f)
              lineTo(cx + s * 0.24f, cy + s * 0.33f)
              lineTo(cx - s * 0.24f, cy + s * 0.33f)
              close()
            }
            drawPath(skirtPath, Color(0xFFF9A8D4))
            drawPath(skirtPath, outline, style = Stroke(strokeW * 0.85f, join = StrokeJoin.Round))
            drawHappyArcEyes(cx, cy - s * 0.06f, s * 0.075f, outline, strokeW)
            drawBlushCheeks(cx, cy, s * 0.11f, s * 0.045f, blushPink)
          }
        }

        EmojiCharacterType.GOLDEN_PUPPY_BOUNCE -> {
          val hopY = -s * 0.07f * phase
          val creamGold = Color(0xFFFDE68A)
          val earGold = Color(0xFFFCD34D)
          for (side in listOf(-1f, 1f)) {
            val ang = side * (22f + 16f * phase)
            rotate(degrees = ang, pivot = Offset(cx + side * s * 0.20f, cy + hopY - s * 0.08f)) {
              drawOval(stickerWhite, Offset(cx + side * s * 0.20f - s * 0.08f, cy + hopY - s * 0.10f), Size(s * 0.16f, s * 0.25f))
              drawOval(earGold, Offset(cx + side * s * 0.20f - s * 0.065f, cy + hopY - s * 0.08f), Size(s * 0.13f, s * 0.22f))
              drawOval(outline, Offset(cx + side * s * 0.20f - s * 0.065f, cy + hopY - s * 0.08f), Size(s * 0.13f, s * 0.22f), style = Stroke(strokeW * 0.85f))
            }
          }
          drawMochiRoundBody(cx, cy + hopY + s * 0.02f, s * 0.28f, creamGold, stickerWhite, outline, strokeW)
          drawHappyArcEyes(cx, cy + hopY - s * 0.03f, s * 0.085f, outline, strokeW)
          drawBlushCheeks(cx, cy + hopY + s * 0.04f, s * 0.12f, s * 0.045f, blushPink)
          drawHappyOpenMouth(Offset(cx, cy + hopY + s * 0.06f), s * 0.055f, outline, Color(0xFFFB7185))
        }

        EmojiCharacterType.SWEAT_AWKWARD_MOCHI -> {
          val bounceY = -s * 0.025f * phase
          // Sweat drop & tiny grey puff cloud
          drawOval(Color(0xFF38BDF8), Offset(cx + s * 0.22f, cy - s * 0.20f + s * 0.04f * phase), Size(s * 0.065f, s * 0.10f))
          drawCircle(Color(0xFFCBD5E1), s * 0.06f, Offset(cx - s * 0.20f, cy - s * 0.34f))
          drawMochiRoundBody(cx, cy + bounceY + s * 0.03f, s * 0.30f, mochiBody, stickerWhite, outline, strokeW)
          drawDotEyes(cx, cy + bounceY, s * 0.10f, s * 0.025f, outline)
          drawBlushCheeks(cx, cy + bounceY + s * 0.06f, s * 0.13f, s * 0.045f, blushPink)
          drawLine(outline, Offset(cx - s * 0.04f, cy + bounceY + s * 0.07f), Offset(cx + s * 0.04f, cy + bounceY + s * 0.07f), strokeW * 0.85f, StrokeCap.Round)
        }

        EmojiCharacterType.CHEER_JUMP_MOCHI -> {
          val jumpY = -s * 0.08f * phase
          drawStar(Offset(cx - s * 0.28f, cy - s * 0.30f), s * 0.08f, s * 0.036f, Color(0xFFFACC15))
          drawStar(Offset(cx + s * 0.29f, cy - s * 0.26f), s * 0.075f, s * 0.034f, Color(0xFFEC4899))
          drawMochiRoundBody(cx, cy + jumpY + s * 0.03f, s * 0.29f, mochiBody, stickerWhite, outline, strokeW)
          drawHappyArcEyes(cx, cy + jumpY - s * 0.01f, s * 0.09f, outline, strokeW)
          drawBlushCheeks(cx, cy + jumpY + s * 0.05f, s * 0.13f, s * 0.05f, blushPink)
          drawHappyOpenMouth(Offset(cx, cy + jumpY + s * 0.07f), s * 0.06f, outline, Color(0xFFFB7185))
          // Tiny pink neck bow
          drawCircle(Color(0xFFF472B6), s * 0.04f, Offset(cx - s * 0.04f, cy + jumpY + s * 0.20f))
          drawCircle(Color(0xFFF472B6), s * 0.04f, Offset(cx + s * 0.04f, cy + jumpY + s * 0.20f))
        }

        EmojiCharacterType.PINK_HEADPHONE_KITTY -> {
          val bop = -4f + 8f * phase
          val hpPink = Color(0xFFF9A8D4)
          drawMusicNote(Offset(cx + s * 0.30f, cy - s * 0.30f - s * 0.05f * cycle), s * 0.10f, Color(0xFFF472B6), strokeW)
          rotate(degrees = bop, pivot = Offset(cx, cy)) {
            drawArc(
              color = hpPink,
              startAngle = 195f,
              sweepAngle = 150f,
              useCenter = false,
              topLeft = Offset(cx - s * 0.32f, cy - s * 0.32f),
              size = Size(s * 0.64f, s * 0.58f),
              style = Stroke(strokeW * 1.5f, cap = StrokeCap.Round)
            )
            drawMochiCatHeadAndBody(cx, cy + s * 0.02f, s * 0.29f, mochiBody, stickerWhite, outline, strokeW)
            for (side in listOf(-1f, 1f)) {
              drawRoundRect(hpPink, Offset(cx + side * s * 0.26f - s * 0.055f, cy - s * 0.09f), Size(s * 0.11f, s * 0.18f), CornerRadius(s * 0.05f))
            }
            drawHappyArcEyes(cx, cy - s * 0.02f, s * 0.085f, outline, strokeW)
            drawBlushCheeks(cx, cy + s * 0.04f, s * 0.12f, s * 0.048f, blushPink)
            drawSmallCatSmile(Offset(cx, cy + s * 0.05f), s * 0.04f, outline, strokeW)
          }
        }
      }
    }
  }
}

private fun DrawScope.drawMochiRoundBody(
  cx: Float,
  cy: Float,
  radius: Float,
  fill: Color,
  stickerBorder: Color,
  outline: Color,
  strokeW: Float
) {
  drawOval(
    color = stickerBorder,
    topLeft = Offset(cx - radius * 1.15f, cy - radius * 1.05f),
    size = Size(radius * 2.30f, radius * 2.10f)
  )
  drawOval(
    color = fill,
    topLeft = Offset(cx - radius * 1.04f, cy - radius * 0.94f),
    size = Size(radius * 2.08f, radius * 1.88f)
  )
  drawOval(
    color = outline,
    topLeft = Offset(cx - radius * 1.04f, cy - radius * 0.94f),
    size = Size(radius * 2.08f, radius * 1.88f),
    style = Stroke(strokeW)
  )
}

private fun DrawScope.drawMochiCatHeadAndBody(
  cx: Float,
  cy: Float,
  radius: Float,
  fill: Color,
  stickerBorder: Color,
  outline: Color,
  strokeW: Float,
  earTilt: Float = 0f
) {
  for (side in listOf(-1f, 1f)) {
    val ex = cx + side * radius * 0.62f
    val ey = cy - radius * 0.85f
    val earPath = Path().apply {
      moveTo(ex - side * radius * 0.30f, ey + radius * 0.34f)
      lineTo(ex + side * radius * 0.06f, ey - radius * 0.38f + earTilt * 0.1f)
      lineTo(ex + side * radius * 0.32f, ey + radius * 0.38f)
      close()
    }
    drawPath(earPath, stickerBorder, style = Stroke(strokeW * 2.4f, join = StrokeJoin.Round))
    drawPath(earPath, fill)
    drawPath(earPath, outline, style = Stroke(strokeW, join = StrokeJoin.Round))
  }
  drawMochiRoundBody(cx, cy, radius, fill, stickerBorder, outline, strokeW)
}

private fun DrawScope.drawBlushCheeks(
  cx: Float,
  cy: Float,
  dx: Float,
  radius: Float,
  color: Color
) {
  drawOval(color.copy(alpha = 0.72f), Offset(cx - dx - radius, cy - radius * 0.65f), Size(radius * 2f, radius * 1.3f))
  drawOval(color.copy(alpha = 0.72f), Offset(cx + dx - radius, cy - radius * 0.65f), Size(radius * 2f, radius * 1.3f))
}

private fun DrawScope.drawDotEyes(
  cx: Float,
  cy: Float,
  dx: Float,
  r: Float,
  color: Color
) {
  drawCircle(color, r, Offset(cx - dx, cy))
  drawCircle(color, r, Offset(cx + dx, cy))
}

private fun DrawScope.drawHappyArcEyes(
  cx: Float,
  cy: Float,
  dx: Float,
  color: Color,
  strokeW: Float
) {
  val ew = dx * 0.72f
  drawArc(
    color = color,
    startAngle = 190f,
    sweepAngle = 160f,
    useCenter = false,
    topLeft = Offset(cx - dx - ew * 0.5f, cy - ew * 0.35f),
    size = Size(ew, ew * 0.7f),
    style = Stroke(strokeW, cap = StrokeCap.Round)
  )
  drawArc(
    color = color,
    startAngle = 190f,
    sweepAngle = 160f,
    useCenter = false,
    topLeft = Offset(cx + dx - ew * 0.5f, cy - ew * 0.35f),
    size = Size(ew, ew * 0.7f),
    style = Stroke(strokeW, cap = StrokeCap.Round)
  )
}

private fun DrawScope.drawSmallCatSmile(
  center: Offset,
  r: Float,
  color: Color,
  strokeW: Float
) {
  drawArc(color, 15f, 150f, false, Offset(center.x - r, center.y - r * 0.5f), Size(r, r), style = Stroke(strokeW * 0.85f, cap = StrokeCap.Round))
  drawArc(color, 15f, 150f, false, Offset(center.x, center.y - r * 0.5f), Size(r, r), style = Stroke(strokeW * 0.85f, cap = StrokeCap.Round))
}

private fun DrawScope.drawHappyOpenMouth(
  center: Offset,
  r: Float,
  outline: Color,
  tongueColor: Color
) {
  drawArc(
    color = tongueColor,
    startAngle = 0f,
    sweepAngle = 180f,
    useCenter = true,
    topLeft = Offset(center.x - r, center.y - r * 0.45f),
    size = Size(r * 2f, r * 1.7f)
  )
  drawArc(
    color = outline,
    startAngle = 0f,
    sweepAngle = 180f,
    useCenter = true,
    topLeft = Offset(center.x - r, center.y - r * 0.45f),
    size = Size(r * 2f, r * 1.7f),
    style = Stroke((r * 0.24f).coerceAtLeast(1.5f), join = StrokeJoin.Round)
  )
}

private fun DrawScope.drawTinyHeart(
  center: Offset,
  size: Float,
  color: Color
) {
  val path = Path().apply {
    moveTo(center.x, center.y + size * 0.45f)
    cubicTo(center.x - size * 0.72f, center.y - size * 0.02f, center.x - size * 0.46f, center.y - size * 0.56f, center.x, center.y - size * 0.18f)
    cubicTo(center.x + size * 0.46f, center.y - size * 0.56f, center.x + size * 0.72f, center.y - size * 0.02f, center.x, center.y + size * 0.45f)
    close()
  }
  drawPath(path, Color.White, style = Stroke((size * 0.18f).coerceAtLeast(1.5f), join = StrokeJoin.Round))
  drawPath(path, color)
}

private fun DrawScope.drawBlossomFlower(
  center: Offset,
  radius: Float,
  petalColor: Color
) {
  for (i in 0 until 5) {
    val ang = i * (2.0 * PI / 5.0)
    val px = center.x + (cos(ang) * radius * 0.56f).toFloat()
    val py = center.y + (sin(ang) * radius * 0.56f).toFloat()
    drawCircle(Color.White, radius * 0.44f, Offset(px, py))
    drawCircle(petalColor, radius * 0.36f, Offset(px, py))
  }
  drawCircle(Color(0xFFFDE047), radius * 0.28f, center)
}

private fun DrawScope.drawQuestionMark(
  center: Offset,
  size: Float,
  color: Color,
  strokeW: Float
) {
  drawArc(
    color = color,
    startAngle = 180f,
    sweepAngle = 240f,
    useCenter = false,
    topLeft = Offset(center.x - size * 0.45f, center.y - size * 0.5f),
    size = Size(size * 0.9f, size * 0.75f),
    style = Stroke(strokeW * 1.05f, cap = StrokeCap.Round)
  )
  drawLine(color, Offset(center.x, center.y + size * 0.25f), Offset(center.x, center.y + size * 0.45f), strokeW * 1.05f, StrokeCap.Round)
  drawCircle(color, strokeW * 0.62f, Offset(center.x, center.y + size * 0.70f))
}

private fun DrawScope.drawMusicNote(
  center: Offset,
  size: Float,
  color: Color,
  strokeW: Float
) {
  drawCircle(color, size * 0.30f, Offset(center.x - size * 0.20f, center.y + size * 0.35f))
  drawLine(color, Offset(center.x + size * 0.05f, center.y + size * 0.30f), Offset(center.x + size * 0.05f, center.y - size * 0.45f), strokeW * 0.95f, StrokeCap.Round)
  drawLine(color, Offset(center.x + size * 0.05f, center.y - size * 0.45f), Offset(center.x + size * 0.36f, center.y - size * 0.25f), strokeW * 0.95f, StrokeCap.Round)
}

private fun DrawScope.drawStar(
  center: Offset,
  outerR: Float,
  innerR: Float,
  color: Color
) {
  val path = Path()
  val points = 5
  for (i in 0 until points * 2) {
    val r = if (i % 2 == 0) outerR else innerR
    val ang = -PI / 2.0 + i * PI / points
    val x = center.x + (cos(ang) * r).toFloat()
    val y = center.y + (sin(ang) * r).toFloat()
    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
  }
  path.close()
  drawPath(path, color)
}
