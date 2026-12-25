package com.example.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.example.R
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.data.model.isSuperOfficialAdmin
import com.example.data.remote.cloud.FirestoreAuthManager
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class GiftDisplayMode(val key: String, val label: String) {
  FULL_SCREEN("FULL_SCREEN", "Full Screen"),
  HALF_SCREEN("HALF_SCREEN", "Half Screen");

  companion object {
    fun fromKey(raw: String?): GiftDisplayMode =
      entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: FULL_SCREEN
  }
}

enum class GiftAnimPosition(val key: String, val label: String) {
  CENTER("CENTER", "Center"),
  TOP("TOP", "Top"),
  BOTTOM("BOTTOM", "Bottom");

  companion object {
    fun fromKey(raw: String?): GiftAnimPosition =
      entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: CENTER
  }
}

data class LuckyGiftConfig(
  val giftId: String,
  val displayMode: GiftDisplayMode = GiftDisplayMode.FULL_SCREEN,
  val isLuckyGift: Boolean = true,
  val animationUrl: String = "",
  val animationDurationMs: Long = 4000L,
  val animationScale: Float = 1.0f,
  val animationPosition: GiftAnimPosition = GiftAnimPosition.CENTER,
  val soundUrl: String = "",
  val fullScreenBgEffect: String = "ROYAL_GLOW", // ROYAL_GLOW, SPARKLE_BURST, AURORA, NONE
  val repeatAnimationEnabled: Boolean = true,
  val repeatSendEnabled: Boolean = true,
  val multiQtyEnabled: Boolean = true,
  val minQty: Int = 1,
  val maxQty: Int = 520,
  val allowRepeatedTaps: Boolean = true,
  val sendRestrictionNote: String = "",
  val manualCloseRequired: Boolean = true,
  val autoClose: Boolean = false,
  val showSenderBalance: Boolean = true,
  val showSenderProfile: Boolean = true,
  val showReceiverProfile: Boolean = true,
  val showGiftNameAndValue: Boolean = true,
  val updatedBy: String = "",
  val updatedAt: Long = 0L
) {
  fun normalized(): LuckyGiftConfig {
    val safeMin = minQty.coerceIn(1, 999)
    val safeMax = maxQty.coerceIn(safeMin, 9999)
    val safeDuration = animationDurationMs.coerceIn(1000L, 20_000L)
    val safeScale = animationScale.coerceIn(0.5f, 2.0f)
    val finalAutoClose = if (manualCloseRequired) false else autoClose
    return copy(
      minQty = safeMin,
      maxQty = safeMax,
      animationDurationMs = safeDuration,
      animationScale = safeScale,
      autoClose = finalAutoClose
    )
  }

  fun allowedQuantities(): List<Int> {
    if (!multiQtyEnabled) return listOf(minQty.coerceAtLeast(1))
    val presets = listOf(1, 10, 66, 99, 520, 999).filter { it in minQty..maxQty }
    return if (presets.isNotEmpty()) presets else listOf(minQty.coerceAtLeast(1))
  }

  fun toJson(): JSONObject = JSONObject().apply {
    put("giftId", giftId)
    put("displayMode", displayMode.key)
    put("isLuckyGift", isLuckyGift)
    put("animationUrl", animationUrl)
    put("animationDurationMs", animationDurationMs)
    put("animationScale", animationScale.toDouble())
    put("animationPosition", animationPosition.key)
    put("soundUrl", soundUrl)
    put("fullScreenBgEffect", fullScreenBgEffect)
    put("repeatAnimationEnabled", repeatAnimationEnabled)
    put("repeatSendEnabled", repeatSendEnabled)
    put("multiQtyEnabled", multiQtyEnabled)
    put("minQty", minQty)
    put("maxQty", maxQty)
    put("allowRepeatedTaps", allowRepeatedTaps)
    put("sendRestrictionNote", sendRestrictionNote)
    put("manualCloseRequired", manualCloseRequired)
    put("autoClose", autoClose)
    put("showSenderBalance", showSenderBalance)
    put("showSenderProfile", showSenderProfile)
    put("showReceiverProfile", showReceiverProfile)
    put("showGiftNameAndValue", showGiftNameAndValue)
    put("updatedBy", updatedBy)
    put("updatedAt", updatedAt)
  }

  fun toFirestoreMap(): Map<String, Any> = mapOf(
    "giftId" to giftId,
    "displayMode" to displayMode.key,
    "isLuckyGift" to isLuckyGift,
    "animationUrl" to animationUrl,
    "animationDurationMs" to animationDurationMs,
    "animationScale" to animationScale.toDouble(),
    "animationPosition" to animationPosition.key,
    "soundUrl" to soundUrl,
    "fullScreenBgEffect" to fullScreenBgEffect,
    "repeatAnimationEnabled" to repeatAnimationEnabled,
    "repeatSendEnabled" to repeatSendEnabled,
    "multiQtyEnabled" to multiQtyEnabled,
    "minQty" to minQty,
    "maxQty" to maxQty,
    "allowRepeatedTaps" to allowRepeatedTaps,
    "sendRestrictionNote" to sendRestrictionNote,
    "manualCloseRequired" to manualCloseRequired,
    "autoClose" to autoClose,
    "showSenderBalance" to showSenderBalance,
    "showSenderProfile" to showSenderProfile,
    "showReceiverProfile" to showReceiverProfile,
    "showGiftNameAndValue" to showGiftNameAndValue,
    "updatedBy" to updatedBy,
    "updatedAt" to updatedAt
  )

  companion object {
    const val DEFAULT_KEY = "_default_lucky_"

    fun defaultFor(giftId: String): LuckyGiftConfig = LuckyGiftConfig(giftId = giftId)

    fun fromJson(obj: JSONObject): LuckyGiftConfig = LuckyGiftConfig(
      giftId = obj.optString("giftId", ""),
      displayMode = GiftDisplayMode.fromKey(obj.optString("displayMode")),
      isLuckyGift = obj.optBoolean("isLuckyGift", true),
      animationUrl = obj.optString("animationUrl", ""),
      animationDurationMs = obj.optLong("animationDurationMs", 4000L),
      animationScale = obj.optDouble("animationScale", 1.0).toFloat(),
      animationPosition = GiftAnimPosition.fromKey(obj.optString("animationPosition")),
      soundUrl = obj.optString("soundUrl", ""),
      fullScreenBgEffect = obj.optString("fullScreenBgEffect", "ROYAL_GLOW"),
      repeatAnimationEnabled = obj.optBoolean("repeatAnimationEnabled", true),
      repeatSendEnabled = obj.optBoolean("repeatSendEnabled", true),
      multiQtyEnabled = obj.optBoolean("multiQtyEnabled", true),
      minQty = obj.optInt("minQty", 1),
      maxQty = obj.optInt("maxQty", 520),
      allowRepeatedTaps = obj.optBoolean("allowRepeatedTaps", true),
      sendRestrictionNote = obj.optString("sendRestrictionNote", ""),
      manualCloseRequired = obj.optBoolean("manualCloseRequired", true),
      autoClose = obj.optBoolean("autoClose", false),
      showSenderBalance = obj.optBoolean("showSenderBalance", true),
      showSenderProfile = obj.optBoolean("showSenderProfile", true),
      showReceiverProfile = obj.optBoolean("showReceiverProfile", true),
      showGiftNameAndValue = obj.optBoolean("showGiftNameAndValue", true),
      updatedBy = obj.optString("updatedBy", ""),
      updatedAt = obj.optLong("updatedAt", 0L)
    ).normalized()

    fun fromMap(map: Map<String, Any?>): LuckyGiftConfig = LuckyGiftConfig(
      giftId = map["giftId"]?.toString().orEmpty(),
      displayMode = GiftDisplayMode.fromKey(map["displayMode"]?.toString()),
      isLuckyGift = (map["isLuckyGift"] as? Boolean) ?: true,
      animationUrl = map["animationUrl"]?.toString().orEmpty(),
      animationDurationMs = (map["animationDurationMs"] as? Number)?.toLong() ?: 4000L,
      animationScale = (map["animationScale"] as? Number)?.toFloat() ?: 1.0f,
      animationPosition = GiftAnimPosition.fromKey(map["animationPosition"]?.toString()),
      soundUrl = map["soundUrl"]?.toString().orEmpty(),
      fullScreenBgEffect = map["fullScreenBgEffect"]?.toString().orEmpty().ifBlank { "ROYAL_GLOW" },
      repeatAnimationEnabled = (map["repeatAnimationEnabled"] as? Boolean) ?: true,
      repeatSendEnabled = (map["repeatSendEnabled"] as? Boolean) ?: true,
      multiQtyEnabled = (map["multiQtyEnabled"] as? Boolean) ?: true,
      minQty = (map["minQty"] as? Number)?.toInt() ?: 1,
      maxQty = (map["maxQty"] as? Number)?.toInt() ?: 520,
      allowRepeatedTaps = (map["allowRepeatedTaps"] as? Boolean) ?: true,
      sendRestrictionNote = map["sendRestrictionNote"]?.toString().orEmpty(),
      manualCloseRequired = (map["manualCloseRequired"] as? Boolean) ?: true,
      autoClose = (map["autoClose"] as? Boolean) ?: false,
      showSenderBalance = (map["showSenderBalance"] as? Boolean) ?: true,
      showSenderProfile = (map["showSenderProfile"] as? Boolean) ?: true,
      showReceiverProfile = (map["showReceiverProfile"] as? Boolean) ?: true,
      showGiftNameAndValue = (map["showGiftNameAndValue"] as? Boolean) ?: true,
      updatedBy = map["updatedBy"]?.toString().orEmpty(),
      updatedAt = (map["updatedAt"] as? Number)?.toLong() ?: 0L
    ).normalized()
  }
}

class LuckyGiftConfigRepository private constructor(
  private val appContext: Context
) {
  companion object {
    private const val PREFS_NAME = "milo_lucky_gift_config_prefs"
    private const val KEY_CONFIGS_JSON = "configs_json"
    private const val COLLECTION_NAME = "luckyGiftConfig"

    @Volatile private var instance: LuckyGiftConfigRepository? = null

    fun get(context: Context): LuckyGiftConfigRepository =
      instance ?: synchronized(this) {
        instance ?: LuckyGiftConfigRepository(context.applicationContext).also { instance = it }
      }
  }

  private val prefs: SharedPreferences = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  private val _configs = MutableStateFlow<Map<String, LuckyGiftConfig>>(loadCache())
  val configs: StateFlow<Map<String, LuckyGiftConfig>> = _configs.asStateFlow()

  private var listenerRegistration: ListenerRegistration? = null

  init {
    startCloudListenerIfReady()
  }

  private fun firestoreOrNull(): FirebaseFirestore? {
    if (!FirestoreAuthManager.isFirebaseInitialized(appContext)) return null
    val dbId = runCatching { appContext.getString(R.string.firestore_database_id).trim() }.getOrDefault("")
    val projId = runCatching { FirebaseApp.getInstance().options.projectId.orEmpty() }.getOrDefault("")
    val useDefault = dbId.isBlank() || dbId.equals("(default)", ignoreCase = true) ||
      (projId == "livo-d83b1" && dbId.startsWith("ai-studio-"))
    return runCatching {
      if (useDefault) FirebaseFirestore.getInstance() else FirebaseFirestore.getInstance(dbId)
    }.getOrNull()
  }

  private fun loadCache(): Map<String, LuckyGiftConfig> {
    val raw = prefs.getString(KEY_CONFIGS_JSON, null) ?: return emptyMap()
    return runCatching {
      val arr = JSONArray(raw)
      buildMap {
        for (i in 0 until arr.length()) {
          val obj = arr.optJSONObject(i) ?: continue
          val cfg = LuckyGiftConfig.fromJson(obj)
          if (cfg.giftId.isNotBlank()) put(cfg.giftId, cfg)
        }
      }
    }.getOrDefault(emptyMap())
  }

  private fun persistCache(map: Map<String, LuckyGiftConfig>) {
    val arr = JSONArray()
    map.values.forEach { arr.put(it.toJson()) }
    prefs.edit().putString(KEY_CONFIGS_JSON, arr.toString()).apply()
  }

  private fun startCloudListenerIfReady() {
    if (listenerRegistration != null) return
    val fs = firestoreOrNull() ?: return
    runCatching {
      listenerRegistration = fs.collection(COLLECTION_NAME)
        .addSnapshotListener { snap, err ->
          if (err != null || snap == null) return@addSnapshotListener
          val merged = _configs.value.toMutableMap()
          snap.documents.forEach { doc ->
            val data = doc.data ?: return@forEach
            val parsed = LuckyGiftConfig.fromMap(data + ("giftId" to (data["giftId"] ?: doc.id)))
            if (parsed.giftId.isNotBlank()) {
              merged[parsed.giftId] = parsed
            }
          }
          _configs.value = merged
          persistCache(merged)
        }
    }
  }

  fun getConfig(giftId: String): LuckyGiftConfig {
    val current = _configs.value
    if (giftId.isNotBlank()) {
      current[giftId]?.let { return it }
    }
    return current[LuckyGiftConfig.DEFAULT_KEY]?.copy(giftId = giftId)
      ?: LuckyGiftConfig.defaultFor(giftId)
  }

  fun canEdit(actor: UserEntity?): Boolean {
    if (actor == null) return false
    return actor.isSuperOfficialAdmin() ||
      actor.role == UserRole.OFFICIAL ||
      actor.role == UserRole.ASSISTANT_OFFICIAL ||
      actor.role == UserRole.SUPER_ADMIN ||
      actor.role == UserRole.MANAGER
  }

  suspend fun saveConfig(actor: UserEntity?, config: LuckyGiftConfig): Result<LuckyGiftConfig> =
    withContext(Dispatchers.IO) {
      if (actor != null && !canEdit(actor)) {
        return@withContext Result.failure(SecurityException("Official permission required to update gift display settings."))
      }
      val key = config.giftId.trim().ifBlank { LuckyGiftConfig.DEFAULT_KEY }
      val clean = config.copy(
        giftId = key,
        updatedBy = actor?.nickname ?: actor?.id.orEmpty(),
        updatedAt = System.currentTimeMillis()
      ).normalized()

      val next = _configs.value.toMutableMap()
      next[key] = clean
      _configs.value = next
      persistCache(next)

      startCloudListenerIfReady()
      firestoreOrNull()?.let { fs ->
        runCatching {
          fs.collection(COLLECTION_NAME)
            .document(key)
            .set(clean.toFirestoreMap(), SetOptions.merge())
        }
      }
      Result.success(clean)
    }

  suspend fun resetConfig(actor: UserEntity?, giftId: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      if (actor != null && !canEdit(actor)) {
        return@withContext Result.failure(SecurityException("Official permission required."))
      }
      val key = giftId.trim().ifBlank { return@withContext Result.success(Unit) }
      val next = _configs.value.toMutableMap()
      next.remove(key)
      _configs.value = next
      persistCache(next)
      firestoreOrNull()?.let { fs ->
        runCatching { fs.collection(COLLECTION_NAME).document(key).delete() }
      }
      Result.success(Unit)
    }
}
