package com.example.data.ai

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.ByteArrayOutputStream

data class AiAssetSpec(
  val name: String,
  val description: String,
  val category: String,
  val animationStyle: String,
  val primaryColorHex: Long,
  val secondaryColorHex: Long,
  val durationSec: Int,
  val recommendedCoins: Long,
  val visualPrompt: String,
  val analysisNotes: String
)

data class AiEmojiSpec(
  val name: String,
  val category: String,
  val fallbackUnicode: String,
  val accessType: String,
  val recommendedCoins: Long,
  val visualPrompt: String,
  val animationNotes: String
)

data class AiAssetAnalysisReport(
  val summary: String,
  val recommendedCategory: String,
  val recommendedStyle: String,
  val primaryColorHex: Long,
  val secondaryColorHex: Long,
  val recommendedDurationSec: Int,
  val improvementPrompt: String
)

data class AiCpDesignInstructions(
  val name: String,
  val levelTitle: String,
  val primaryColorHex: Long,
  val secondaryColorHex: Long,
  val borderColorHex: Long,
  val heartColorHex: Long,
  val glowColorHex: Long,
  val textColorHex: Long,
  val backgroundColorHex: Long,
  val gradientStartHex: Long,
  val gradientEndHex: Long,
  val animationStyle: String,
  val heartStyleNotes: String,
  val summary: String
)

class OfficialAiAssetStudioService {
  companion object {
    private const val TAG = "OfficialAiStudio"
    private const val PRIMARY_MODEL = "gemini-4-hydrogen"
    private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
    private const val IMAGE_MODEL = "gemini-nano-banana-2.1"
    private const val PRIMARY_TIMEOUT_MS = 25_000L
    private const val FALLBACK_TIMEOUT_MS = 35_000L
    private const val IMAGE_TIMEOUT_MS = 60_000L

    private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
    private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
    private val TRANSIENT_PHRASES = listOf(
      "unavailable",
      "overloaded",
      "high demand",
      "resource exhausted",
      "resource_exhausted",
      "quota",
      "rate limit",
      "too many requests",
      "deadline exceeded"
    )
  }

  private val assetSpecSchema by lazy {
    Schema.obj(
      properties = mapOf(
        "name" to Schema.string(description = "Short polished asset name, 2-4 words"),
        "description" to Schema.string(description = "Concise marketplace description"),
        "category" to Schema.string(description = "Asset tier or category tag such as VIP, ROYAL, EVENT, GENERAL"),
        "animationStyle" to Schema.enumeration(
          values = listOf("ROYAL_ARRIVAL", "NEON_STREAK", "PHOENIX_FLAME", "STAR_PORTAL", "NEON_PULSE", "RIPPLE_GOLD", "AURORA_RING"),
          description = "Animation preset identifier"
        ),
        "primaryColorHex" to Schema.string(description = "6-digit hex color with # prefix e.g. #8B5CF6"),
        "secondaryColorHex" to Schema.string(description = "6-digit accent hex color with # prefix e.g. #22D3EE"),
        "durationSec" to Schema.integer(description = "Effect duration in seconds from 2 to 8"),
        "recommendedCoins" to Schema.integer(description = "Suggested coin price (0 for free)"),
        "visualPrompt" to Schema.string(description = "Detailed art direction prompt for rendering the asset"),
        "analysisNotes" to Schema.string(description = "Short studio optimization note")
      )
    )
  }

  private val emojiSpecSchema by lazy {
    Schema.obj(
      properties = mapOf(
        "name" to Schema.string(description = "Short expressive emoji name, 1-3 words"),
        "category" to Schema.enumeration(
          values = listOf("LOVE", "FUNNY", "HAPPY", "SAD", "ANGRY", "ANIMALS", "SPECIAL", "VIP", "CUSTOM"),
          description = "Emoji picker category"
        ),
        "fallbackUnicode" to Schema.string(description = "Single matching Unicode emoji"),
        "accessType" to Schema.enumeration(
          values = listOf("FREE", "VIP", "PAID"),
          description = "Emoji tier"
        ),
        "recommendedCoins" to Schema.integer(description = "Recommended coin cost if PAID, else 0"),
        "visualPrompt" to Schema.string(description = "Detailed sticker illustration prompt on clean solid dark navy #090D1F background"),
        "animationNotes" to Schema.string(description = "Expressive motion note for room seat overlay")
      )
    )
  }

  private val analysisSchema by lazy {
    Schema.obj(
      properties = mapOf(
        "summary" to Schema.string(description = "Quality, contrast, framing, and legibility evaluation"),
        "recommendedCategory" to Schema.string(description = "Best matching category"),
        "recommendedStyle" to Schema.enumeration(
          values = listOf("ROYAL_ARRIVAL", "NEON_STREAK", "PHOENIX_FLAME", "STAR_PORTAL", "NEON_PULSE", "RIPPLE_GOLD", "AURORA_RING"),
          description = "Best animation style"
        ),
        "primaryColorHex" to Schema.string(description = "Harmonized primary #RRGGBB hex"),
        "secondaryColorHex" to Schema.string(description = "Harmonized secondary #RRGGBB hex"),
        "recommendedDurationSec" to Schema.integer(description = "Optimal duration seconds 2-8"),
        "improvementPrompt" to Schema.string(description = "Concrete visual refinement instruction to improve the asset")
      )
    )
  }

  private val cpDesignSchema by lazy {
    Schema.obj(
      properties = mapOf(
        "name" to Schema.string(description = "Short CP card theme title, 2-4 words"),
        "levelTitle" to Schema.string(description = "Level title label e.g. Eternal Flame Lv.2"),
        "primaryColorHex" to Schema.string(description = "#RRGGBB primary accent hex"),
        "secondaryColorHex" to Schema.string(description = "#RRGGBB secondary accent hex"),
        "borderColorHex" to Schema.string(description = "#RRGGBB golden or metallic border hex"),
        "heartColorHex" to Schema.string(description = "#RRGGBB center heart hex"),
        "glowColorHex" to Schema.string(description = "#RRGGBB halo glow hex"),
        "textColorHex" to Schema.string(description = "#RRGGBB readable foreground text hex"),
        "backgroundColorHex" to Schema.string(description = "#RRGGBB card base fill hex"),
        "gradientStartHex" to Schema.string(description = "#RRGGBB gradient start hex"),
        "gradientEndHex" to Schema.string(description = "#RRGGBB gradient end hex"),
        "animationStyle" to Schema.enumeration(
          values = listOf("NONE", "SPARKLE_GLOW", "PULSE_AURA", "GOLDEN_SHIMMER", "FLOATING_HEARTS"),
          description = "CP card animation style"
        ),
        "heartStyleNotes" to Schema.string(description = "Visual note for the center heart emblem"),
        "summary" to Schema.string(description = "Brief explanation of design choices")
      )
    )
  }

  private fun structuredModel(modelName: String, level: ThinkingLevel, schema: Schema): GenerativeModel =
    Firebase.ai.generativeModel(
      modelName = modelName,
      generationConfig = generationConfig {
        responseMimeType = "application/json"
        responseSchema = schema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
          thinkingLevel = level
        }
      }
    )

  private val primaryAssetModel by lazy { structuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, assetSpecSchema) }
  private val fallbackAssetModel by lazy { structuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, assetSpecSchema) }

  private val primaryEmojiModel by lazy { structuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, emojiSpecSchema) }
  private val fallbackEmojiModel by lazy { structuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, emojiSpecSchema) }

  private val primaryAnalysisModel by lazy { structuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, analysisSchema) }
  private val fallbackAnalysisModel by lazy { structuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, analysisSchema) }

  private val primaryCpModel by lazy { structuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, cpDesignSchema) }
  private val fallbackCpModel by lazy { structuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, cpDesignSchema) }

  private val imageGenerationModel by lazy {
    Firebase.ai.generativeModel(
      modelName = IMAGE_MODEL,
      generationConfig = generationConfig {
        responseModalities = listOf(ResponseModality.IMAGE)
      }
    )
  }

  private fun isTransientFailure(e: Exception): Boolean {
    if (e is RequestTimeoutException || e is QuotaExceededException) return true
    if (e is ServerException) {
      val msg = e.message.orEmpty().lowercase()
      if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
      return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
    }
    return false
  }

  private suspend fun <T> runWithFallback(
    primary: GenerativeModel,
    fallback: GenerativeModel,
    block: suspend (GenerativeModel) -> T
  ): T {
    try {
      return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
    } catch (e: TimeoutCancellationException) {
      currentCoroutineContext().ensureActive()
      Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; switching to fallback", e)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (!isTransientFailure(e)) throw e
      Log.w(TAG, "Primary model hit transient error; switching to fallback", e)
    }
    return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
  }

  suspend fun generateAssetSpec(
    assetCategory: String,
    userPrompt: String,
    existingContext: String = ""
  ): Result<AiAssetSpec> = withContext(Dispatchers.IO) {
    try {
      val prompt = buildString {
        appendLine("You are the creative director for MILO, a luxury dark-navy voice chat mobile app.")
        appendLine("Design a production-ready digital cosmetic asset specification.")
        appendLine("Target Asset Category: $assetCategory")
        appendLine("User Prompt: ${userPrompt.trim()}")
        if (existingContext.isNotBlank()) {
          appendLine("Existing Asset Context: $existingContext")
        }
        appendLine("Return concise JSON matching the schema.")
      }
      val rawJson = runWithFallback(primaryAssetModel, fallbackAssetModel) { model ->
        val sb = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
          sb.append(chunk.text.orEmpty())
        }
        sb.toString()
      }
      if (rawJson.isBlank()) {
        return@withContext Result.failure(IllegalStateException("AI returned an empty asset specification."))
      }
      val json = JSONObject(rawJson)
      Result.success(
        AiAssetSpec(
          name = json.optString("name").trim().ifBlank { "AI Studio Asset" }.take(48),
          description = json.optString("description").trim(),
          category = json.optString("category").trim().ifBlank { "VIP" },
          animationStyle = json.optString("animationStyle").trim().ifBlank { "ROYAL_ARRIVAL" },
          primaryColorHex = parseHexColor(json.optString("primaryColorHex"), 0xFF8B5CF6L),
          secondaryColorHex = parseHexColor(json.optString("secondaryColorHex"), 0xFF22D3EEL),
          durationSec = json.optInt("durationSec", 4).coerceIn(2, 8),
          recommendedCoins = json.optLong("recommendedCoins", 0L).coerceAtLeast(0L),
          visualPrompt = json.optString("visualPrompt").trim().ifBlank { userPrompt.trim() },
          analysisNotes = json.optString("analysisNotes").trim()
        )
      )
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Asset spec generation timed out", e)
      Result.failure(IllegalStateException("AI asset spec generation timed out. Please try again."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Asset spec generation failed", e)
      Result.failure(IllegalStateException(e.localizedMessage ?: "AI asset spec generation failed."))
    }
  }

  suspend fun generateEmojiSpec(
    userPrompt: String,
    preferredCategory: String,
    preferredAccess: String
  ): Result<AiEmojiSpec> = withContext(Dispatchers.IO) {
    try {
      val prompt = buildString {
        appendLine("You are designing a cute expressive animated-style voice room reaction emoji sticker for the MILO app.")
        appendLine("Requested Category: $preferredCategory, Access Tier: $preferredAccess")
        appendLine("Prompt: ${userPrompt.trim()}")
        appendLine("Provide crisp JSON matching the schema with an image prompt suitable for a centered sticker icon.")
      }
      val rawJson = runWithFallback(primaryEmojiModel, fallbackEmojiModel) { model ->
        val sb = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
          sb.append(chunk.text.orEmpty())
        }
        sb.toString()
      }
      if (rawJson.isBlank()) {
        return@withContext Result.failure(IllegalStateException("AI returned an empty emoji specification."))
      }
      val json = JSONObject(rawJson)
      Result.success(
        AiEmojiSpec(
          name = json.optString("name").trim().ifBlank { "MILO Sticker" }.take(36),
          category = json.optString("category").trim().ifBlank { preferredCategory },
          fallbackUnicode = json.optString("fallbackUnicode").trim().ifBlank { "✨" }.take(4),
          accessType = json.optString("accessType").trim().ifBlank { preferredAccess },
          recommendedCoins = json.optLong("recommendedCoins", 0L).coerceAtLeast(0L),
          visualPrompt = json.optString("visualPrompt").trim().ifBlank { userPrompt.trim() },
          animationNotes = json.optString("animationNotes").trim()
        )
      )
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Emoji spec generation timed out", e)
      Result.failure(IllegalStateException("AI emoji generation timed out. Please try again."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Emoji spec generation failed", e)
      Result.failure(IllegalStateException(e.localizedMessage ?: "AI emoji generation failed."))
    }
  }

  suspend fun analyzeAsset(
    assetCategory: String,
    name: String,
    description: String,
    currentStyle: String,
    bitmap: Bitmap?
  ): Result<AiAssetAnalysisReport> = withContext(Dispatchers.IO) {
    try {
      val promptContent = content {
        if (bitmap != null) {
          image(bitmap)
        }
        text(
          buildString {
            appendLine("Analyze this MILO voice-chat cosmetic asset for dark-navy mobile UI legibility, glow harmony, and polish.")
            appendLine("Category: $assetCategory | Name: $name | Style: $currentStyle")
            if (description.isNotBlank()) appendLine("Description: $description")
            appendLine("Return concrete feedback, matching animation preset, harmonized colors, duration, and a visual improvement prompt.")
          }
        )
      }
      val rawJson = runWithFallback(primaryAnalysisModel, fallbackAnalysisModel) { model ->
        val sb = StringBuilder()
        model.generateContentStream(promptContent).collect { chunk ->
          sb.append(chunk.text.orEmpty())
        }
        sb.toString()
      }
      if (rawJson.isBlank()) {
        return@withContext Result.failure(IllegalStateException("AI returned an empty analysis report."))
      }
      val json = JSONObject(rawJson)
      Result.success(
        AiAssetAnalysisReport(
          summary = json.optString("summary").trim().ifBlank { "Analysis complete." },
          recommendedCategory = json.optString("recommendedCategory").trim().ifBlank { assetCategory },
          recommendedStyle = json.optString("recommendedStyle").trim().ifBlank { currentStyle.ifBlank { "ROYAL_ARRIVAL" } },
          primaryColorHex = parseHexColor(json.optString("primaryColorHex"), 0xFF8B5CF6L),
          secondaryColorHex = parseHexColor(json.optString("secondaryColorHex"), 0xFF22D3EEL),
          recommendedDurationSec = json.optInt("recommendedDurationSec", 4).coerceIn(2, 8),
          improvementPrompt = json.optString("improvementPrompt").trim()
        )
      )
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Asset analysis timed out", e)
      Result.failure(IllegalStateException("AI asset analysis timed out. Please try again."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Asset analysis failed", e)
      Result.failure(IllegalStateException(e.localizedMessage ?: "AI asset analysis failed."))
    }
  }

  suspend fun generateOrEditVisual(
    promptText: String,
    inputBitmap: Bitmap? = null
  ): Result<Bitmap> = withContext(Dispatchers.IO) {
    try {
      val bitmap = withTimeout(IMAGE_TIMEOUT_MS) {
        val response = if (inputBitmap != null) {
          imageGenerationModel.generateContent(
            content {
              image(inputBitmap)
              text(promptText)
            }
          )
        } else {
          imageGenerationModel.generateContent(promptText)
        }
        response.candidates.firstOrNull()
          ?.content?.parts?.filterIsInstance<ImagePart>()
          ?.firstOrNull()
          ?.image
      }
      if (bitmap != null) {
        Result.success(bitmap)
      } else {
        Result.failure(IllegalStateException("No visual image was returned by Gemini image generation."))
      }
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Image generation timed out after 60s", e)
      Result.failure(IllegalStateException("Image generation timed out after 60 seconds. Please retry."))
    } catch (e: QuotaExceededException) {
      Log.e(TAG, "Image generation quota exceeded", e)
      Result.failure(IllegalStateException("AI image generation quota exceeded. Please check Blaze billing/quota."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Image generation failed", e)
      Result.failure(IllegalStateException(e.localizedMessage ?: "AI image generation failed."))
    }
  }

  fun encodeBitmapForCatalog(bitmap: Bitmap, maxDimPx: Int = 512): String {
    val scale = maxDimPx.toFloat() / maxOf(bitmap.width, bitmap.height).coerceAtLeast(1).toFloat()
    val scaled = if (scale < 1f) {
      Bitmap.createScaledBitmap(
        bitmap,
        (bitmap.width * scale).toInt().coerceAtLeast(1),
        (bitmap.height * scale).toInt().coerceAtLeast(1),
        true
      )
    } else {
      bitmap
    }
    var quality = 86
    var outBytes: ByteArray
    val format = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
      Bitmap.CompressFormat.WEBP_LOSSY
    } else {
      @Suppress("DEPRECATION")
      Bitmap.CompressFormat.WEBP
    }
    do {
      val baos = ByteArrayOutputStream()
      scaled.compress(format, quality, baos)
      outBytes = baos.toByteArray()
      quality -= 10
    } while (outBytes.size > 170_000 && quality >= 40)
    if (scaled !== bitmap) scaled.recycle()
    val b64 = Base64.encodeToString(outBytes, Base64.NO_WRAP)
    return "data:image/webp;base64,$b64"
  }

  suspend fun analyzeCpReferenceImage(bitmap: Bitmap): Result<AiCpDesignInstructions> = withContext(Dispatchers.IO) {
    try {
      val promptContent = content {
        image(bitmap)
        text(
          "Analyze this CP Relationship Card reference image for MILO Voice Chat. " +
            "Extract a harmonious royal color palette (primary, secondary, golden border, heart, glow, text, background, gradientStart, gradientEnd), " +
            "a matching animationStyle, and crisp styling summary."
        )
      }
      val rawJson = runWithFallback(primaryCpModel, fallbackCpModel) { model ->
        val sb = StringBuilder()
        model.generateContentStream(promptContent).collect { chunk -> sb.append(chunk.text.orEmpty()) }
        sb.toString()
      }
      if (rawJson.isBlank()) {
        return@withContext Result.failure(IllegalStateException("AI returned an empty CP reference analysis."))
      }
      val json = JSONObject(rawJson)
      Result.success(
        AiCpDesignInstructions(
          name = json.optString("name").trim().ifBlank { "Royal CP Palette" }.take(64),
          levelTitle = json.optString("levelTitle").trim().ifBlank { "Royal Soulmates" }.take(64),
          primaryColorHex = parseHexColor(json.optString("primaryColorHex"), 0xFFD97706L),
          secondaryColorHex = parseHexColor(json.optString("secondaryColorHex"), 0xFF7C3AEDL),
          borderColorHex = parseHexColor(json.optString("borderColorHex"), 0xFFFACC15L),
          heartColorHex = parseHexColor(json.optString("heartColorHex"), 0xFFF43F5EL),
          glowColorHex = parseHexColor(json.optString("glowColorHex"), 0xFFFDE68AL),
          textColorHex = parseHexColor(json.optString("textColorHex"), 0xFFFFFFFFL),
          backgroundColorHex = parseHexColor(json.optString("backgroundColorHex"), 0xFF1F1638L),
          gradientStartHex = parseHexColor(json.optString("gradientStartHex"), 0xFF2D1B4EL),
          gradientEndHex = parseHexColor(json.optString("gradientEndHex"), 0xFF1A1030L),
          animationStyle = json.optString("animationStyle").trim().ifBlank { "SPARKLE_GLOW" },
          heartStyleNotes = json.optString("heartStyleNotes").trim(),
          summary = json.optString("summary").trim().ifBlank { "Analyzed CP reference design." }
        )
      )
    } catch (e: TimeoutCancellationException) {
      Result.failure(IllegalStateException("CP reference analysis timed out."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(IllegalStateException(e.localizedMessage ?: "CP reference analysis failed."))
    }
  }

  suspend fun generateCpDesignInstructions(
    prompt: String,
    targetLevel: Int,
    currentDesign: com.example.data.model.CpLevelDesignEntity,
    updateColors: Boolean = true,
    updateAnimation: Boolean = true,
    updateHeartStyle: Boolean = true
  ): Result<AiCpDesignInstructions> = withContext(Dispatchers.IO) {
    if (prompt.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("Enter a CP design prompt first."))
    }
    try {
      val sysPrompt = buildString {
        appendLine("You are designing a DRAFT CP Relationship Card configuration for MILO Lv.$targetLevel.")
        appendLine("User Instruction: ${prompt.trim()}")
        appendLine("Modify ONLY requested aspects:")
        appendLine("- updateColors=$updateColors")
        appendLine("- updateAnimation=$updateAnimation")
        appendLine("- updateHeartStyle=$updateHeartStyle")
        appendLine("Keep existing palette values intact when updateColors=false.")
      }
      val rawJson = runWithFallback(primaryCpModel, fallbackCpModel) { model ->
        val sb = StringBuilder()
        model.generateContentStream(sysPrompt).collect { chunk -> sb.append(chunk.text.orEmpty()) }
        sb.toString()
      }
      if (rawJson.isBlank()) {
        return@withContext Result.failure(IllegalStateException("AI returned an empty CP design draft."))
      }
      val json = JSONObject(rawJson)
      Result.success(
        AiCpDesignInstructions(
          name = json.optString("name").trim().ifBlank { "AI Lv.$targetLevel Draft" }.take(64),
          levelTitle = json.optString("levelTitle").trim().ifBlank { currentDesign.levelTitle }.take(64),
          primaryColorHex = if (updateColors) parseHexColor(json.optString("primaryColorHex"), currentDesign.primaryColorHex) else currentDesign.primaryColorHex,
          secondaryColorHex = if (updateColors) parseHexColor(json.optString("secondaryColorHex"), currentDesign.secondaryColorHex) else currentDesign.secondaryColorHex,
          borderColorHex = if (updateColors) parseHexColor(json.optString("borderColorHex"), currentDesign.borderColorHex) else currentDesign.borderColorHex,
          heartColorHex = if (updateColors || updateHeartStyle) parseHexColor(json.optString("heartColorHex"), currentDesign.heartColorHex) else currentDesign.heartColorHex,
          glowColorHex = if (updateColors) parseHexColor(json.optString("glowColorHex"), currentDesign.glowColorHex) else currentDesign.glowColorHex,
          textColorHex = if (updateColors) parseHexColor(json.optString("textColorHex"), currentDesign.textColorHex) else currentDesign.textColorHex,
          backgroundColorHex = if (updateColors) parseHexColor(json.optString("backgroundColorHex"), currentDesign.backgroundColorHex) else currentDesign.backgroundColorHex,
          gradientStartHex = if (updateColors) parseHexColor(json.optString("gradientStartHex"), currentDesign.gradientStartHex) else currentDesign.gradientStartHex,
          gradientEndHex = if (updateColors) parseHexColor(json.optString("gradientEndHex"), currentDesign.gradientEndHex) else currentDesign.gradientEndHex,
          animationStyle = if (updateAnimation) json.optString("animationStyle").trim().ifBlank { currentDesign.animationStyle } else currentDesign.animationStyle,
          heartStyleNotes = if (updateHeartStyle) json.optString("heartStyleNotes").trim() else "",
          summary = json.optString("summary").trim().ifBlank { "Draft generated for Lv.$targetLevel (unpublished)." }
        )
      )
    } catch (e: TimeoutCancellationException) {
      Result.failure(IllegalStateException("AI CP design generation timed out."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(IllegalStateException(e.localizedMessage ?: "AI CP design generation failed."))
    }
  }

  private fun parseHexColor(raw: String?, fallback: Long): Long {
    val cleaned = raw.orEmpty().trim().removePrefix("#").removePrefix("0x").removePrefix("0X")
    if (cleaned.length == 6) {
      val parsed = cleaned.toLongOrNull(16)
      if (parsed != null) return 0xFF000000L or parsed
    } else if (cleaned.length == 8) {
      val parsed = cleaned.toLongOrNull(16)
      if (parsed != null) return parsed
    }
    return fallback
  }
}
