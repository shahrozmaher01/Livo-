package com.example.data.repository

import android.content.Context
import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.remote.cloud.LivoCloudWriters
import com.example.data.remote.cloud.*
import com.example.ui.localization.LivoLanguageRegistry
import com.example.ui.localization.LivoStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class ThemeAndLanguageEngine(
  private val context: Context,
  private val database: LivoDatabase,
  private val getCurrentUser: () -> UserEntity?,
  private val cloudWriters: () -> LivoCloudWriters
) {
  private val dao = database.platformUpgradeDao()
  private val prefs = context.getSharedPreferences("livo_locale_theme_prefs", Context.MODE_PRIVATE)

  private val _activeLanguageCode = MutableStateFlow(
    prefs.getString("active_language_code", null) ?: LivoLanguageRegistry.detectDeviceLanguageCode()
  )
  val activeLanguageCode: StateFlow<String> = _activeLanguageCode.asStateFlow()

  fun observeAllThemes(): Flow<List<AppThemePresetEntity>> = dao.observeAllThemePresets()
  fun observeEnabledThemes(): Flow<List<AppThemePresetEntity>> = dao.observeEnabledThemePresets()

  fun observeUserThemePreferences(userId: String): Flow<UserThemePreferencesEntity> =
    dao.observeUserThemePrefs(userId).map { it ?: UserThemePreferencesEntity(userId = userId) }

  fun observeAllLanguages(): Flow<List<AppLanguageEntity>> = dao.observeAllLanguages()
  fun observeEnabledLanguages(): Flow<List<AppLanguageEntity>> = dao.observeEnabledLanguages()
  fun observeTranslations(code: String): Flow<List<TranslationEntryEntity>> = dao.observeTranslationsForLanguage(code)

  fun observeActiveStrings(): Flow<LivoStrings> = combine(
    _activeLanguageCode,
    dao.observeAllLanguages(),
    dao.observeAllTranslations()
  ) { code, langs, entries ->
    val resolvedCode = if (langs.any { it.languageCode == code && it.isEnabled }) code else "en"
    LivoLanguageRegistry.buildStrings(resolvedCode, entries, langs)
  }

  suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
    val existingLangs = dao.observeAllLanguages().firstOrNull().orEmpty()
    if (existingLangs.size < LivoLanguageRegistry.supportedLanguages.size) {
      val existingCodes = existingLangs.map { it.languageCode }.toSet()
      val missing = LivoLanguageRegistry.toSeedEntities().filter { it.languageCode !in existingCodes }
      if (missing.isNotEmpty()) dao.upsertLanguages(missing)
    }

    val existingThemes = dao.observeAllThemePresets().firstOrNull().orEmpty()
    if (existingThemes.isEmpty()) {
      dao.upsertThemePresets(defaultThemePresets())
    }
  }

  private fun defaultThemePresets(): List<AppThemePresetEntity> = listOf(
    AppThemePresetEntity(
      themeId = "preset_livo_night",
      name = "Midnight Violet (Black Mode)",
      category = "BLACK",
      baseMode = "BLACK",
      primaryColorHex = 0xFF8B5CF6,
      secondaryColorHex = 0xFF22D3EE,
      backgroundStartHex = 0xFF060714,
      backgroundEndHex = 0xFF14102C,
      cardSurfaceHex = 0xFF13152A,
      isFree = true,
      sortOrder = 1
    ),
    AppThemePresetEntity(
      themeId = "preset_pure_white",
      name = "Crisp Daylight (White Mode)",
      category = "WHITE",
      baseMode = "WHITE",
      primaryColorHex = 0xFF6D28D9,
      secondaryColorHex = 0xFF0891B2,
      backgroundStartHex = 0xFFF8FAFC,
      backgroundEndHex = 0xFFEFF6FF,
      cardSurfaceHex = 0xFFFFFFFF,
      isFree = true,
      sortOrder = 2
    ),
    AppThemePresetEntity(
      themeId = "preset_royal_gold",
      name = "Royal Sovereign Gold",
      category = "VIP",
      baseMode = "BLACK",
      primaryColorHex = 0xFFF59E0B,
      secondaryColorHex = 0xFFEC4899,
      backgroundStartHex = 0xFF0B0714,
      backgroundEndHex = 0xFF2A180D,
      cardSurfaceHex = 0xFF1B1410,
      coinPrice = 0L,
      isFree = true,
      sortOrder = 3
    ),
    AppThemePresetEntity(
      themeId = "preset_sakura_white",
      name = "Pearl Blossom White",
      category = "WHITE",
      baseMode = "WHITE",
      primaryColorHex = 0xFFDB2777,
      secondaryColorHex = 0xFF7C3AED,
      backgroundStartHex = 0xFFFFF1F2,
      backgroundEndHex = 0xFFFDF2F8,
      cardSurfaceHex = 0xFFFFFFFF,
      coinPrice = 500L,
      isFree = false,
      sortOrder = 4
    ),
    AppThemePresetEntity(
      themeId = "preset_cyber_aurora",
      name = "Cyber Aurora Gradient",
      category = "GRADIENT",
      baseMode = "BLACK",
      primaryColorHex = 0xFF06B6D4,
      secondaryColorHex = 0xFFA855F7,
      backgroundStartHex = 0xFF041C2C,
      backgroundEndHex = 0xFF26093A,
      cardSurfaceHex = 0xFF0E1B30,
      coinPrice = 800L,
      isFree = false,
      sortOrder = 5
    )
  )

  suspend fun switchLanguage(languageCode: String): Result<String> = withContext(Dispatchers.IO) {
    ensureSeeded()
    val lang = dao.getLanguageByCode(languageCode)
      ?: return@withContext Result.failure(IllegalArgumentException("Language not found"))
    if (!lang.isEnabled) {
      return@withContext Result.failure(IllegalStateException("${lang.englishName} is currently disabled by Official"))
    }
    prefs.edit().putString("active_language_code", languageCode).apply()
    _activeLanguageCode.value = languageCode
    Result.success("Switched language to ${lang.nativeName}")
  }

  suspend fun useDeviceDefaultLanguage(): Result<String> {
    val detected = LivoLanguageRegistry.detectDeviceLanguageCode()
    return switchLanguage(detected)
  }

  suspend fun toggleLanguageEnabled(languageCode: String, enabled: Boolean): Result<String> =
    withContext(Dispatchers.IO) {
      if (languageCode == "en" && !enabled) {
        return@withContext Result.failure(IllegalArgumentException("English fallback language cannot be disabled."))
      }
      val lang = dao.getLanguageByCode(languageCode)
        ?: return@withContext Result.failure(IllegalArgumentException("Language not found"))
      val updated = lang.copy(isEnabled = enabled, updatedAt = System.currentTimeMillis())
      dao.upsertLanguage(updated)
      cloudWriters().syncAppLanguage(updated)
      if (!enabled && _activeLanguageCode.value == languageCode) {
        switchLanguage("en")
      }
      Result.success("${lang.englishName} ${if (enabled) "enabled" else "disabled"}")
    }

  suspend fun upsertTranslationKey(languageCode: String, key: String, value: String): Result<String> =
    withContext(Dispatchers.IO) {
      val actor = getCurrentUser()
      val cleanKey = key.trim()
      if (cleanKey.isBlank()) return@withContext Result.failure(IllegalArgumentException("Translation key cannot be empty"))
      val entry = TranslationEntryEntity(
        languageCode = languageCode,
        stringKey = cleanKey,
        translatedText = value.trim(),
        updatedBy = actor?.nickname ?: "OFFICIAL",
        updatedAt = System.currentTimeMillis()
      )
      dao.upsertTranslation(entry)
      recalcLanguageCompletion(languageCode)
      cloudWriters().syncTranslationEntry(entry)
      Result.success("Updated '$cleanKey' for $languageCode")
    }

  private suspend fun recalcLanguageCompletion(languageCode: String) {
    val lang = dao.getLanguageByCode(languageCode) ?: return
    val baseCount = LivoLanguageRegistry.baseStringsFor(languageCode).size
    val totalKeys = LivoLanguageRegistry.defaultEnglish.size.coerceAtLeast(1)
    val pct = ((baseCount * 100) / totalKeys).coerceIn(0, 100)
    dao.upsertLanguage(lang.copy(completionPercent = pct, updatedAt = System.currentTimeMillis()))
  }

  suspend fun exportTranslationsJson(languageCode: String): String = withContext(Dispatchers.IO) {
    val map = LivoLanguageRegistry.baseStringsFor(languageCode).toMutableMap()
    dao.observeTranslationsForLanguage(languageCode).firstOrNull().orEmpty().forEach {
      map[it.stringKey] = it.translatedText
    }
    val json = JSONObject()
    json.put("languageCode", languageCode)
    val entries = JSONObject()
    map.forEach { (k, v) -> entries.put(k, v) }
    json.put("translations", entries)
    json.toString(2)
  }

  suspend fun importTranslationsJson(languageCode: String, rawJson: String): Result<Int> =
    withContext(Dispatchers.IO) {
      runCatching {
        val obj = JSONObject(rawJson)
        val translations = obj.optJSONObject("translations") ?: obj
        val actor = getCurrentUser()?.nickname ?: "OFFICIAL"
        val now = System.currentTimeMillis()
        val list = mutableListOf<TranslationEntryEntity>()
        val keys = translations.keys()
        while (keys.hasNext()) {
          val k = keys.next()
          if (k == "languageCode") continue
          val v = translations.optString(k, "").trim()
          if (v.isNotBlank()) {
            list += TranslationEntryEntity(languageCode, k, v, actor, now)
          }
        }
        dao.upsertTranslations(list)
        recalcLanguageCompletion(languageCode)
        list.size
      }
    }

  // ---- Themes ----
  suspend fun applyThemeMode(
    mode: String, // WHITE, BLACK, CUSTOM
    presetId: String? = null,
    customBackgroundUrl: String? = null,
    customBgType: String? = null,
    customBgPrimaryHex: Long? = null,
    customBgSecondaryHex: Long? = null,
    brightness: Float? = null,
    overlayAlpha: Float? = null,
    blurIntensity: Float? = null,
    imageFitMode: String? = null,
    applyScope: String? = null,
    screenSlot: String? = null // HOME, ROOM, PROFILE, CHAT
  ): Result<String> = withContext(Dispatchers.IO) {
    val user = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val current = dao.getUserThemePrefs(user.id) ?: UserThemePreferencesEntity(userId = user.id)

    if (presetId != null) {
      val preset = dao.getThemePresetById(presetId)
      if (preset != null && !preset.isFree && preset.coinPrice > 0L) {
        val owned = dao.getUserDecoration(user.id, "THEME", presetId)
        if (owned == null) {
          val wallet = database.walletDao().getWallet(user.id)
          if (wallet == null || wallet.balance < preset.coinPrice) {
            return@withContext Result.failure(IllegalStateException("Need ${preset.coinPrice} coins to unlock ${preset.name}"))
          }
          val now = System.currentTimeMillis()
          database.walletDao().insertOrUpdateWallet(
            wallet.copy(balance = wallet.balance - preset.coinPrice, totalSpent = wallet.totalSpent + preset.coinPrice, updatedAt = now)
          )
          database.walletDao().insertTransaction(
            CoinTransactionEntity(
              transactionId = "tx_thm_${UUID.randomUUID().toString().take(12)}",
              userId = user.id,
              amount = -preset.coinPrice,
              balanceBefore = wallet.balance,
              balanceAfter = wallet.balance - preset.coinPrice,
              type = "THEME_PURCHASE",
              referenceId = presetId,
              description = "Unlocked theme: ${preset.name}",
              timestamp = now
            )
          )
          dao.upsertUserDecoration(
            UserDecorationOwnershipEntity(
              userId = user.id,
              assetType = "THEME",
              assetId = presetId,
              assetName = preset.name,
              isEquipped = true,
              assignedBy = "STORE"
            )
          )
        }
      }
    }

    val effectiveBgB64 = customBackgroundUrl?.takeIf { it.startsWith("data:image/", ignoreCase = true) }
      ?: current.bgBase64
    val effectiveHash = if (!effectiveBgB64.isNullOrBlank()) {
      com.example.data.media.LivoImageProcessor.sha256Hex(effectiveBgB64)
    } else current.bgHash

    val updated = current.copy(
      themeMode = mode,
      activePresetId = presetId ?: current.activePresetId,
      customBackgroundUrl = customBackgroundUrl ?: current.customBackgroundUrl,
      customBgType = customBgType ?: current.customBgType,
      customBgPrimaryHex = customBgPrimaryHex ?: current.customBgPrimaryHex,
      customBgSecondaryHex = customBgSecondaryHex ?: current.customBgSecondaryHex,
      backgroundBrightness = (brightness ?: current.backgroundBrightness).coerceIn(0.2f, 1.0f),
      overlayAlpha = (overlayAlpha ?: current.overlayAlpha).coerceIn(0.25f, 0.96f),
      blurIntensity = (blurIntensity ?: current.blurIntensity).coerceIn(0f, 24f),
      imageFitMode = imageFitMode ?: current.imageFitMode,
      applyScope = applyScope ?: current.applyScope,
      homeOverridePresetId = if (screenSlot == "HOME") (presetId ?: "") else current.homeOverridePresetId,
      roomOverridePresetId = if (screenSlot == "ROOM") (presetId ?: "") else current.roomOverridePresetId,
      profileOverridePresetId = if (screenSlot == "PROFILE") (presetId ?: "") else current.profileOverridePresetId,
      chatOverridePresetId = if (screenSlot == "CHAT") (presetId ?: "") else current.chatOverridePresetId,
      updatedAt = System.currentTimeMillis(),
      bgBase64 = effectiveBgB64,
      bgHash = effectiveHash
    )
    if (updated.bgBase64.isNotBlank()) {
      com.example.data.media.LivoImageProcessor.saveThemeWallpaperCache(context, user.id, updated.bgHash, updated.bgBase64)
    }
    dao.upsertUserThemePrefs(updated)
    cloudWriters().syncUserThemePrefs(updated)
    Result.success("Theme updated")
  }

  suspend fun applyCustomWallpaperBase64(
    bgBase64DataUri: String,
    bgHash: String = "",
    brightness: Float = 0.72f,
    overlayAlpha: Float = 0.40f,
    blurIntensity: Float = 0f,
    imageFitMode: String = "CROP",
    applyScope: String = "WHOLE_APP"
  ): Result<String> = withContext(Dispatchers.IO) {
    val user = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    if (bgBase64DataUri.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("No wallpaper image selected."))
    }
    val current = dao.getUserThemePrefs(user.id) ?: UserThemePreferencesEntity(userId = user.id)
    val resolvedHash = bgHash.ifBlank { com.example.data.media.LivoImageProcessor.sha256Hex(bgBase64DataUri) }
    com.example.data.media.LivoImageProcessor.saveThemeWallpaperCache(context, user.id, resolvedHash, bgBase64DataUri)
    val updated = current.copy(
      themeMode = "CUSTOM",
      customBackgroundUrl = bgBase64DataUri,
      customBgType = "IMAGE",
      backgroundBrightness = brightness.coerceIn(0.2f, 1.0f),
      overlayAlpha = overlayAlpha.coerceIn(0.25f, 0.96f),
      blurIntensity = blurIntensity.coerceIn(0f, 24f),
      imageFitMode = imageFitMode,
      applyScope = applyScope,
      updatedAt = System.currentTimeMillis(),
      bgBase64 = bgBase64DataUri,
      bgHash = resolvedHash
    )
    dao.upsertUserThemePrefs(updated)
    val syncRes = cloudWriters().syncUserThemePrefs(updated)
    if (syncRes.isFailure) {
      return@withContext Result.failure(syncRes.exceptionOrNull() ?: IllegalStateException("Failed to sync wallpaper to cloud."))
    }
    Result.success("Custom background applied")
  }

  suspend fun resetThemeToDefault(): Result<String> = withContext(Dispatchers.IO) {
    val user = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    com.example.data.media.LivoImageProcessor.clearThemeWallpaperCache(context, user.id)
    val reset = UserThemePreferencesEntity(
      userId = user.id,
      themeMode = "BLACK",
      activePresetId = "preset_livo_night",
      customBackgroundUrl = "",
      customBgType = "SOLID",
      backgroundBrightness = 0.72f,
      overlayAlpha = 0.85f,
      blurIntensity = 0f,
      imageFitMode = "CROP",
      applyScope = "WHOLE_APP",
      updatedAt = System.currentTimeMillis(),
      bgBase64 = "",
      bgHash = ""
    )
    dao.upsertUserThemePrefs(reset)
    cloudWriters().syncUserThemePrefs(reset)
    Result.success("Theme reset to default")
  }

  suspend fun saveUserThemePrefs(prefs: UserThemePreferencesEntity): Result<String> = withContext(Dispatchers.IO) {
    val clean = prefs.copy(updatedAt = System.currentTimeMillis())
    if (clean.bgBase64.isNotBlank()) {
      com.example.data.media.LivoImageProcessor.saveThemeWallpaperCache(context, clean.userId, clean.bgHash, clean.bgBase64)
    } else if (clean.customBgType != "IMAGE") {
      com.example.data.media.LivoImageProcessor.clearThemeWallpaperCache(context, clean.userId)
    }
    dao.upsertUserThemePrefs(clean)
    cloudWriters().syncUserThemePrefs(clean)
    Result.success("Theme updated")
  }

  suspend fun applyPreset(presetId: String): Result<String> {
    val preset = dao.getThemePresetById(presetId)
      ?: return Result.failure(IllegalArgumentException("Theme preset not found"))
    return applyThemeMode(
      mode = preset.baseMode,
      presetId = preset.themeId,
      customBackgroundUrl = "",
      customBgType = "SOLID"
    )
  }

  suspend fun saveThemePreset(preset: AppThemePresetEntity): Result<String> = withContext(Dispatchers.IO) {
    val clean = preset.copy(updatedAt = System.currentTimeMillis())
    dao.upsertThemePreset(clean)
    cloudWriters().syncThemePreset(clean)
    Result.success("Theme preset '${clean.name}' saved")
  }

  suspend fun deleteThemePreset(themeId: String): Result<String> = withContext(Dispatchers.IO) {
    dao.deleteThemePreset(themeId)
    cloudWriters().deleteThemePreset(themeId)
    Result.success("Theme removed")
  }
}
