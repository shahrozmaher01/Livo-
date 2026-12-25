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

data class RankingChangeLogEntry(
  val id: String,
  val actorName: String,
  val summary: String,
  val timestampMs: Long
) {
  fun toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("actorName", actorName)
    put("summary", summary)
    put("timestampMs", timestampMs)
  }

  companion object {
    fun fromJson(obj: JSONObject): RankingChangeLogEntry = RankingChangeLogEntry(
      id = obj.optString("id"),
      actorName = obj.optString("actorName"),
      summary = obj.optString("summary"),
      timestampMs = obj.optLong("timestampMs", 0L)
    )
  }
}

data class RankingSystemConfig(
  val wealthEnabled: Boolean = true,
  val charmEnabled: Boolean = true,
  val roomEnabled: Boolean = true,
  val dailyEnabled: Boolean = true,
  val weeklyEnabled: Boolean = true,
  val monthlyEnabled: Boolean = true,
  val showCountryFlag: Boolean = true,
  val showVipBadge: Boolean = true,
  val showLevelBadge: Boolean = true,
  val glowEffectsEnabled: Boolean = true,
  val wealthCalcRule: String = "1 coin sent in completed gifts = 1 Wealth score",
  val charmCalcRule: String = "1 coin received in completed gifts = 1 Charm score",
  val roomCalcRule: String = "Completed gift value inside room + live audience activity",
  val resetUtcHour: Int = 0,
  val top1RewardLabel: String = "Royal Golden Throne Frame + 500K Coins",
  val top2RewardLabel: String = "Silver Winged Frame + 250K Coins",
  val top3RewardLabel: String = "Bronze Champion Frame + 100K Coins",
  val top1FrameUrl: String = "",
  val top2FrameUrl: String = "",
  val top3FrameUrl: String = "",
  val podiumBgUrl: String = "",
  val podiumAnimationUrl: String = "",
  val rankCardBgUrl: String = "",
  val wealthIconUrl: String = "",
  val charmIconUrl: String = "",
  val roomIconUrl: String = "",
  val updatedBy: String = "",
  val updatedAt: Long = 0L
) {
  fun normalized(): RankingSystemConfig = copy(
    resetUtcHour = resetUtcHour.coerceIn(0, 23)
  )

  fun toJson(): JSONObject = JSONObject().apply {
    put("wealthEnabled", wealthEnabled)
    put("charmEnabled", charmEnabled)
    put("roomEnabled", roomEnabled)
    put("dailyEnabled", dailyEnabled)
    put("weeklyEnabled", weeklyEnabled)
    put("monthlyEnabled", monthlyEnabled)
    put("showCountryFlag", showCountryFlag)
    put("showVipBadge", showVipBadge)
    put("showLevelBadge", showLevelBadge)
    put("glowEffectsEnabled", glowEffectsEnabled)
    put("wealthCalcRule", wealthCalcRule)
    put("charmCalcRule", charmCalcRule)
    put("roomCalcRule", roomCalcRule)
    put("resetUtcHour", resetUtcHour)
    put("top1RewardLabel", top1RewardLabel)
    put("top2RewardLabel", top2RewardLabel)
    put("top3RewardLabel", top3RewardLabel)
    put("top1FrameUrl", top1FrameUrl)
    put("top2FrameUrl", top2FrameUrl)
    put("top3FrameUrl", top3FrameUrl)
    put("podiumBgUrl", podiumBgUrl)
    put("podiumAnimationUrl", podiumAnimationUrl)
    put("rankCardBgUrl", rankCardBgUrl)
    put("wealthIconUrl", wealthIconUrl)
    put("charmIconUrl", charmIconUrl)
    put("roomIconUrl", roomIconUrl)
    put("updatedBy", updatedBy)
    put("updatedAt", updatedAt)
  }

  fun toFirestoreMap(): Map<String, Any> = mapOf(
    "wealthEnabled" to wealthEnabled,
    "charmEnabled" to charmEnabled,
    "roomEnabled" to roomEnabled,
    "dailyEnabled" to dailyEnabled,
    "weeklyEnabled" to weeklyEnabled,
    "monthlyEnabled" to monthlyEnabled,
    "showCountryFlag" to showCountryFlag,
    "showVipBadge" to showVipBadge,
    "showLevelBadge" to showLevelBadge,
    "glowEffectsEnabled" to glowEffectsEnabled,
    "wealthCalcRule" to wealthCalcRule,
    "charmCalcRule" to charmCalcRule,
    "roomCalcRule" to roomCalcRule,
    "resetUtcHour" to resetUtcHour,
    "top1RewardLabel" to top1RewardLabel,
    "top2RewardLabel" to top2RewardLabel,
    "top3RewardLabel" to top3RewardLabel,
    "top1FrameUrl" to top1FrameUrl,
    "top2FrameUrl" to top2FrameUrl,
    "top3FrameUrl" to top3FrameUrl,
    "podiumBgUrl" to podiumBgUrl,
    "podiumAnimationUrl" to podiumAnimationUrl,
    "rankCardBgUrl" to rankCardBgUrl,
    "wealthIconUrl" to wealthIconUrl,
    "charmIconUrl" to charmIconUrl,
    "roomIconUrl" to roomIconUrl,
    "updatedBy" to updatedBy,
    "updatedAt" to updatedAt
  )

  companion object {
    fun fromJson(obj: JSONObject): RankingSystemConfig = RankingSystemConfig(
      wealthEnabled = obj.optBoolean("wealthEnabled", true),
      charmEnabled = obj.optBoolean("charmEnabled", true),
      roomEnabled = obj.optBoolean("roomEnabled", true),
      dailyEnabled = obj.optBoolean("dailyEnabled", true),
      weeklyEnabled = obj.optBoolean("weeklyEnabled", true),
      monthlyEnabled = obj.optBoolean("monthlyEnabled", true),
      showCountryFlag = obj.optBoolean("showCountryFlag", true),
      showVipBadge = obj.optBoolean("showVipBadge", true),
      showLevelBadge = obj.optBoolean("showLevelBadge", true),
      glowEffectsEnabled = obj.optBoolean("glowEffectsEnabled", true),
      wealthCalcRule = obj.optString("wealthCalcRule", "1 coin sent in completed gifts = 1 Wealth score"),
      charmCalcRule = obj.optString("charmCalcRule", "1 coin received in completed gifts = 1 Charm score"),
      roomCalcRule = obj.optString("roomCalcRule", "Completed gift value inside room + live audience activity"),
      resetUtcHour = obj.optInt("resetUtcHour", 0),
      top1RewardLabel = obj.optString("top1RewardLabel", "Royal Golden Throne Frame + 500K Coins"),
      top2RewardLabel = obj.optString("top2RewardLabel", "Silver Winged Frame + 250K Coins"),
      top3RewardLabel = obj.optString("top3RewardLabel", "Bronze Champion Frame + 100K Coins"),
      top1FrameUrl = obj.optString("top1FrameUrl", ""),
      top2FrameUrl = obj.optString("top2FrameUrl", ""),
      top3FrameUrl = obj.optString("top3FrameUrl", ""),
      podiumBgUrl = obj.optString("podiumBgUrl", ""),
      podiumAnimationUrl = obj.optString("podiumAnimationUrl", ""),
      rankCardBgUrl = obj.optString("rankCardBgUrl", ""),
      wealthIconUrl = obj.optString("wealthIconUrl", ""),
      charmIconUrl = obj.optString("charmIconUrl", ""),
      roomIconUrl = obj.optString("roomIconUrl", ""),
      updatedBy = obj.optString("updatedBy", ""),
      updatedAt = obj.optLong("updatedAt", 0L)
    ).normalized()

    fun fromMap(map: Map<String, Any?>): RankingSystemConfig = RankingSystemConfig(
      wealthEnabled = (map["wealthEnabled"] as? Boolean) ?: true,
      charmEnabled = (map["charmEnabled"] as? Boolean) ?: true,
      roomEnabled = (map["roomEnabled"] as? Boolean) ?: true,
      dailyEnabled = (map["dailyEnabled"] as? Boolean) ?: true,
      weeklyEnabled = (map["weeklyEnabled"] as? Boolean) ?: true,
      monthlyEnabled = (map["monthlyEnabled"] as? Boolean) ?: true,
      showCountryFlag = (map["showCountryFlag"] as? Boolean) ?: true,
      showVipBadge = (map["showVipBadge"] as? Boolean) ?: true,
      showLevelBadge = (map["showLevelBadge"] as? Boolean) ?: true,
      glowEffectsEnabled = (map["glowEffectsEnabled"] as? Boolean) ?: true,
      wealthCalcRule = map["wealthCalcRule"]?.toString().orEmpty().ifBlank { "1 coin sent in completed gifts = 1 Wealth score" },
      charmCalcRule = map["charmCalcRule"]?.toString().orEmpty().ifBlank { "1 coin received in completed gifts = 1 Charm score" },
      roomCalcRule = map["roomCalcRule"]?.toString().orEmpty().ifBlank { "Completed gift value inside room + live audience activity" },
      resetUtcHour = (map["resetUtcHour"] as? Number)?.toInt() ?: 0,
      top1RewardLabel = map["top1RewardLabel"]?.toString().orEmpty(),
      top2RewardLabel = map["top2RewardLabel"]?.toString().orEmpty(),
      top3RewardLabel = map["top3RewardLabel"]?.toString().orEmpty(),
      top1FrameUrl = map["top1FrameUrl"]?.toString().orEmpty(),
      top2FrameUrl = map["top2FrameUrl"]?.toString().orEmpty(),
      top3FrameUrl = map["top3FrameUrl"]?.toString().orEmpty(),
      podiumBgUrl = map["podiumBgUrl"]?.toString().orEmpty(),
      podiumAnimationUrl = map["podiumAnimationUrl"]?.toString().orEmpty(),
      rankCardBgUrl = map["rankCardBgUrl"]?.toString().orEmpty(),
      wealthIconUrl = map["wealthIconUrl"]?.toString().orEmpty(),
      charmIconUrl = map["charmIconUrl"]?.toString().orEmpty(),
      roomIconUrl = map["roomIconUrl"]?.toString().orEmpty(),
      updatedBy = map["updatedBy"]?.toString().orEmpty(),
      updatedAt = (map["updatedAt"] as? Number)?.toLong() ?: 0L
    ).normalized()
  }
}

class RankingConfigRepository private constructor(
  private val appContext: Context
) {
  companion object {
    private const val PREFS_NAME = "milo_ranking_config_prefs"
    private const val KEY_CONFIG_JSON = "config_json"
    private const val KEY_HISTORY_JSON = "history_json"
    private const val COLLECTION_NAME = "rankingSystemConfig"
    private const val DOC_ID = "global"

    @Volatile private var instance: RankingConfigRepository? = null

    fun get(context: Context): RankingConfigRepository =
      instance ?: synchronized(this) {
        instance ?: RankingConfigRepository(context.applicationContext).also { instance = it }
      }
  }

  private val prefs: SharedPreferences = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  private val _config = MutableStateFlow(loadCachedConfig())
  val config: StateFlow<RankingSystemConfig> = _config.asStateFlow()

  private val _history = MutableStateFlow(loadCachedHistory())
  val history: StateFlow<List<RankingChangeLogEntry>> = _history.asStateFlow()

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

  private fun loadCachedConfig(): RankingSystemConfig {
    val raw = prefs.getString(KEY_CONFIG_JSON, null) ?: return RankingSystemConfig()
    return runCatching { RankingSystemConfig.fromJson(JSONObject(raw)) }.getOrDefault(RankingSystemConfig())
  }

  private fun loadCachedHistory(): List<RankingChangeLogEntry> {
    val raw = prefs.getString(KEY_HISTORY_JSON, null) ?: return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          arr.optJSONObject(i)?.let { add(RankingChangeLogEntry.fromJson(it)) }
        }
      }
    }.getOrDefault(emptyList())
  }

  private fun persist(cfg: RankingSystemConfig, logs: List<RankingChangeLogEntry>) {
    val arr = JSONArray()
    logs.take(50).forEach { arr.put(it.toJson()) }
    prefs.edit()
      .putString(KEY_CONFIG_JSON, cfg.toJson().toString())
      .putString(KEY_HISTORY_JSON, arr.toString())
      .apply()
  }

  private fun startCloudListenerIfReady() {
    if (listenerRegistration != null) return
    val fs = firestoreOrNull() ?: return
    runCatching {
      listenerRegistration = fs.collection(COLLECTION_NAME)
        .document(DOC_ID)
        .addSnapshotListener { snap, err ->
          if (err != null || snap == null || !snap.exists()) return@addSnapshotListener
          val data = snap.data ?: return@addSnapshotListener
          val parsed = RankingSystemConfig.fromMap(data)
          _config.value = parsed
          persist(parsed, _history.value)
        }
    }
  }

  fun canEdit(actor: UserEntity?): Boolean {
    if (actor == null) return false
    return actor.isSuperOfficialAdmin() ||
      actor.role == UserRole.OFFICIAL ||
      actor.role == UserRole.ASSISTANT_OFFICIAL ||
      actor.role == UserRole.SUPER_ADMIN ||
      actor.role == UserRole.MANAGER
  }

  suspend fun saveConfig(
    actor: UserEntity?,
    newConfig: RankingSystemConfig,
    summary: String = "Updated ranking settings"
  ): Result<RankingSystemConfig> = withContext(Dispatchers.IO) {
    if (actor != null && !canEdit(actor)) {
      return@withContext Result.failure(SecurityException("Official permission required."))
    }
    val now = System.currentTimeMillis()
    val clean = newConfig.copy(
      updatedBy = actor?.nickname ?: actor?.id.orEmpty(),
      updatedAt = now
    ).normalized()
    val entry = RankingChangeLogEntry(
      id = "rk_log_$now",
      actorName = actor?.nickname ?: "Official",
      summary = summary,
      timestampMs = now
    )
    val nextHistory = (listOf(entry) + _history.value).take(50)
    _config.value = clean
    _history.value = nextHistory
    persist(clean, nextHistory)

    startCloudListenerIfReady()
    firestoreOrNull()?.let { fs ->
      runCatching {
        fs.collection(COLLECTION_NAME)
          .document(DOC_ID)
          .set(clean.toFirestoreMap(), SetOptions.merge())
      }
    }
    Result.success(clean)
  }
}
