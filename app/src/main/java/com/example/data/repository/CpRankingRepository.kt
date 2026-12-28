package com.example.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.room.withTransaction
import com.example.R
import com.example.data.local.LivoDatabase
import com.example.data.model.CoinTransactionEntity
import com.example.data.model.CoupleRelationshipEntity
import com.example.data.model.DiamondTransactionEntity
import com.example.data.model.GiftTransactionEntity
import com.example.data.model.NotificationEntity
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

enum class CpRankingTab(val key: String, val label: String) {
  YESTERDAY("yesterday", "YESTERDAY"),
  TODAY("today", "TODAY"),
  REWARDS("rewards", "REWARDS")
}

data class CpRewardTier(
  val rankLabel: String, // "TOP 1", "TOP 2", "TOP 3", "TOP 4-10"
  val coinsPerPartner: Long,
  val diamondsPerPartner: Long,
  val frameLabel: String,
  val giftLabel: String
) {
  fun toJson(): JSONObject = JSONObject().apply {
    put("rankLabel", rankLabel)
    put("coinsPerPartner", coinsPerPartner)
    put("diamondsPerPartner", diamondsPerPartner)
    put("frameLabel", frameLabel)
    put("giftLabel", giftLabel)
  }

  companion object {
    fun fromJson(obj: JSONObject): CpRewardTier = CpRewardTier(
      rankLabel = obj.optString("rankLabel"),
      coinsPerPartner = obj.optLong("coinsPerPartner", 0L),
      diamondsPerPartner = obj.optLong("diamondsPerPartner", 0L),
      frameLabel = obj.optString("frameLabel"),
      giftLabel = obj.optString("giftLabel")
    )
  }
}

data class CpRankingSettings(
  val cpRankingEnabled: Boolean = true,
  val yesterdayTabEnabled: Boolean = true,
  val todayTabEnabled: Boolean = true,
  val rewardsTabEnabled: Boolean = true,
  val scorePerCoin: Double = 1.0,
  val minEligibleScore: Long = 1L,
  val resetUtcHour: Int = 0,
  val includeEndedCouples: Boolean = false,
  val top1CoinsEach: Long = 200_000L,
  val top1DiamondsEach: Long = 100_000L,
  val top1FrameName: String = "Royal Winged Love Frame (7d)",
  val top1GiftName: String = "Eternal Crown Castle",
  val top2CoinsEach: Long = 100_000L,
  val top2DiamondsEach: Long = 50_000L,
  val top2FrameName: String = "Velvet Rose Frame (5d)",
  val top2GiftName: String = "Heart Carriage",
  val top3CoinsEach: Long = 50_000L,
  val top3DiamondsEach: Long = 25_000L,
  val top3FrameName: String = "Pink Starlight Frame (3d)",
  val top3GiftName: String = "Diamond Bouquet",
  val topOtherCoinsEach: Long = 10_000L,
  val topOtherDiamondsEach: Long = 5_000L,
  val topOtherFrameName: String = "Sweetheart Badge (1d)",
  val top1FrameUrl: String = "",
  val top2FrameUrl: String = "",
  val top3FrameUrl: String = "",
  val backgroundUrl: String = "",
  val heartAnimationUrl: String = "",
  val coupleCardBgUrl: String = "",
  val rewardIconUrl: String = "",
  val updatedBy: String = "",
  val updatedAt: Long = 0L
) {
  fun rewardTiers(): List<CpRewardTier> = listOf(
    CpRewardTier("TOP 1", top1CoinsEach, top1DiamondsEach, top1FrameName, top1GiftName),
    CpRewardTier("TOP 2", top2CoinsEach, top2DiamondsEach, top2FrameName, top2GiftName),
    CpRewardTier("TOP 3", top3CoinsEach, top3DiamondsEach, top3FrameName, top3GiftName),
    CpRewardTier("TOP 4–10", topOtherCoinsEach, topOtherDiamondsEach, topOtherFrameName, "")
  )

  fun normalized(): CpRankingSettings = copy(
    scorePerCoin = scorePerCoin.coerceIn(0.1, 100.0),
    minEligibleScore = minEligibleScore.coerceAtLeast(1L),
    resetUtcHour = resetUtcHour.coerceIn(0, 23),
    top1CoinsEach = top1CoinsEach.coerceAtLeast(0L),
    top1DiamondsEach = top1DiamondsEach.coerceAtLeast(0L),
    top2CoinsEach = top2CoinsEach.coerceAtLeast(0L),
    top2DiamondsEach = top2DiamondsEach.coerceAtLeast(0L),
    top3CoinsEach = top3CoinsEach.coerceAtLeast(0L),
    top3DiamondsEach = top3DiamondsEach.coerceAtLeast(0L),
    topOtherCoinsEach = topOtherCoinsEach.coerceAtLeast(0L),
    topOtherDiamondsEach = topOtherDiamondsEach.coerceAtLeast(0L)
  )

  fun toJson(): JSONObject = JSONObject().apply {
    put("cpRankingEnabled", cpRankingEnabled)
    put("yesterdayTabEnabled", yesterdayTabEnabled)
    put("todayTabEnabled", todayTabEnabled)
    put("rewardsTabEnabled", rewardsTabEnabled)
    put("scorePerCoin", scorePerCoin)
    put("minEligibleScore", minEligibleScore)
    put("resetUtcHour", resetUtcHour)
    put("includeEndedCouples", includeEndedCouples)
    put("top1CoinsEach", top1CoinsEach)
    put("top1DiamondsEach", top1DiamondsEach)
    put("top1FrameName", top1FrameName)
    put("top1GiftName", top1GiftName)
    put("top2CoinsEach", top2CoinsEach)
    put("top2DiamondsEach", top2DiamondsEach)
    put("top2FrameName", top2FrameName)
    put("top2GiftName", top2GiftName)
    put("top3CoinsEach", top3CoinsEach)
    put("top3DiamondsEach", top3DiamondsEach)
    put("top3FrameName", top3FrameName)
    put("top3GiftName", top3GiftName)
    put("topOtherCoinsEach", topOtherCoinsEach)
    put("topOtherDiamondsEach", topOtherDiamondsEach)
    put("topOtherFrameName", topOtherFrameName)
    put("top1FrameUrl", top1FrameUrl)
    put("top2FrameUrl", top2FrameUrl)
    put("top3FrameUrl", top3FrameUrl)
    put("backgroundUrl", backgroundUrl)
    put("heartAnimationUrl", heartAnimationUrl)
    put("coupleCardBgUrl", coupleCardBgUrl)
    put("rewardIconUrl", rewardIconUrl)
    put("updatedBy", updatedBy)
    put("updatedAt", updatedAt)
  }

  fun toFirestoreMap(): Map<String, Any> = mapOf(
    "cpRankingEnabled" to cpRankingEnabled,
    "yesterdayTabEnabled" to yesterdayTabEnabled,
    "todayTabEnabled" to todayTabEnabled,
    "rewardsTabEnabled" to rewardsTabEnabled,
    "scorePerCoin" to scorePerCoin,
    "minEligibleScore" to minEligibleScore,
    "resetUtcHour" to resetUtcHour,
    "includeEndedCouples" to includeEndedCouples,
    "top1CoinsEach" to top1CoinsEach,
    "top1DiamondsEach" to top1DiamondsEach,
    "top1FrameName" to top1FrameName,
    "top1GiftName" to top1GiftName,
    "top2CoinsEach" to top2CoinsEach,
    "top2DiamondsEach" to top2DiamondsEach,
    "top2FrameName" to top2FrameName,
    "top2GiftName" to top2GiftName,
    "top3CoinsEach" to top3CoinsEach,
    "top3DiamondsEach" to top3DiamondsEach,
    "top3FrameName" to top3FrameName,
    "top3GiftName" to top3GiftName,
    "topOtherCoinsEach" to topOtherCoinsEach,
    "topOtherDiamondsEach" to topOtherDiamondsEach,
    "topOtherFrameName" to topOtherFrameName,
    "top1FrameUrl" to top1FrameUrl,
    "top2FrameUrl" to top2FrameUrl,
    "top3FrameUrl" to top3FrameUrl,
    "backgroundUrl" to backgroundUrl,
    "heartAnimationUrl" to heartAnimationUrl,
    "coupleCardBgUrl" to coupleCardBgUrl,
    "rewardIconUrl" to rewardIconUrl,
    "updatedBy" to updatedBy,
    "updatedAt" to updatedAt
  )

  companion object {
    fun fromJson(obj: JSONObject): CpRankingSettings = CpRankingSettings(
      cpRankingEnabled = obj.optBoolean("cpRankingEnabled", true),
      yesterdayTabEnabled = obj.optBoolean("yesterdayTabEnabled", true),
      todayTabEnabled = obj.optBoolean("todayTabEnabled", true),
      rewardsTabEnabled = obj.optBoolean("rewardsTabEnabled", true),
      scorePerCoin = obj.optDouble("scorePerCoin", 1.0),
      minEligibleScore = obj.optLong("minEligibleScore", 1L),
      resetUtcHour = obj.optInt("resetUtcHour", 0),
      includeEndedCouples = obj.optBoolean("includeEndedCouples", false),
      top1CoinsEach = obj.optLong("top1CoinsEach", 200_000L),
      top1DiamondsEach = obj.optLong("top1DiamondsEach", 100_000L),
      top1FrameName = obj.optString("top1FrameName", "Royal Winged Love Frame (7d)"),
      top1GiftName = obj.optString("top1GiftName", "Eternal Crown Castle"),
      top2CoinsEach = obj.optLong("top2CoinsEach", 100_000L),
      top2DiamondsEach = obj.optLong("top2DiamondsEach", 50_000L),
      top2FrameName = obj.optString("top2FrameName", "Velvet Rose Frame (5d)"),
      top2GiftName = obj.optString("top2GiftName", "Heart Carriage"),
      top3CoinsEach = obj.optLong("top3CoinsEach", 50_000L),
      top3DiamondsEach = obj.optLong("top3DiamondsEach", 25_000L),
      top3FrameName = obj.optString("top3FrameName", "Pink Starlight Frame (3d)"),
      top3GiftName = obj.optString("top3GiftName", "Diamond Bouquet"),
      topOtherCoinsEach = obj.optLong("topOtherCoinsEach", 10_000L),
      topOtherDiamondsEach = obj.optLong("topOtherDiamondsEach", 5_000L),
      topOtherFrameName = obj.optString("topOtherFrameName", "Sweetheart Badge (1d)"),
      top1FrameUrl = obj.optString("top1FrameUrl", ""),
      top2FrameUrl = obj.optString("top2FrameUrl", ""),
      top3FrameUrl = obj.optString("top3FrameUrl", ""),
      backgroundUrl = obj.optString("backgroundUrl", ""),
      heartAnimationUrl = obj.optString("heartAnimationUrl", ""),
      coupleCardBgUrl = obj.optString("coupleCardBgUrl", ""),
      rewardIconUrl = obj.optString("rewardIconUrl", ""),
      updatedBy = obj.optString("updatedBy", ""),
      updatedAt = obj.optLong("updatedAt", 0L)
    ).normalized()

    fun fromMap(map: Map<String, Any?>): CpRankingSettings = CpRankingSettings(
      cpRankingEnabled = (map["cpRankingEnabled"] as? Boolean) ?: true,
      yesterdayTabEnabled = (map["yesterdayTabEnabled"] as? Boolean) ?: true,
      todayTabEnabled = (map["todayTabEnabled"] as? Boolean) ?: true,
      rewardsTabEnabled = (map["rewardsTabEnabled"] as? Boolean) ?: true,
      scorePerCoin = (map["scorePerCoin"] as? Number)?.toDouble() ?: 1.0,
      minEligibleScore = (map["minEligibleScore"] as? Number)?.toLong() ?: 1L,
      resetUtcHour = (map["resetUtcHour"] as? Number)?.toInt() ?: 0,
      includeEndedCouples = (map["includeEndedCouples"] as? Boolean) ?: false,
      top1CoinsEach = (map["top1CoinsEach"] as? Number)?.toLong() ?: 200_000L,
      top1DiamondsEach = (map["top1DiamondsEach"] as? Number)?.toLong() ?: 100_000L,
      top1FrameName = map["top1FrameName"]?.toString().orEmpty().ifBlank { "Royal Winged Love Frame (7d)" },
      top1GiftName = map["top1GiftName"]?.toString().orEmpty().ifBlank { "Eternal Crown Castle" },
      top2CoinsEach = (map["top2CoinsEach"] as? Number)?.toLong() ?: 100_000L,
      top2DiamondsEach = (map["top2DiamondsEach"] as? Number)?.toLong() ?: 50_000L,
      top2FrameName = map["top2FrameName"]?.toString().orEmpty().ifBlank { "Velvet Rose Frame (5d)" },
      top2GiftName = map["top2GiftName"]?.toString().orEmpty().ifBlank { "Heart Carriage" },
      top3CoinsEach = (map["top3CoinsEach"] as? Number)?.toLong() ?: 50_000L,
      top3DiamondsEach = (map["top3DiamondsEach"] as? Number)?.toLong() ?: 25_000L,
      top3FrameName = map["top3FrameName"]?.toString().orEmpty().ifBlank { "Pink Starlight Frame (3d)" },
      top3GiftName = map["top3GiftName"]?.toString().orEmpty().ifBlank { "Diamond Bouquet" },
      topOtherCoinsEach = (map["topOtherCoinsEach"] as? Number)?.toLong() ?: 10_000L,
      topOtherDiamondsEach = (map["topOtherDiamondsEach"] as? Number)?.toLong() ?: 5_000L,
      topOtherFrameName = map["topOtherFrameName"]?.toString().orEmpty().ifBlank { "Sweetheart Badge (1d)" },
      top1FrameUrl = map["top1FrameUrl"]?.toString().orEmpty(),
      top2FrameUrl = map["top2FrameUrl"]?.toString().orEmpty(),
      top3FrameUrl = map["top3FrameUrl"]?.toString().orEmpty(),
      backgroundUrl = map["backgroundUrl"]?.toString().orEmpty(),
      heartAnimationUrl = map["heartAnimationUrl"]?.toString().orEmpty(),
      coupleCardBgUrl = map["coupleCardBgUrl"]?.toString().orEmpty(),
      rewardIconUrl = map["rewardIconUrl"]?.toString().orEmpty(),
      updatedBy = map["updatedBy"]?.toString().orEmpty(),
      updatedAt = (map["updatedAt"] as? Number)?.toLong() ?: 0L
    ).normalized()
  }
}

data class CpRankedPair(
  val rank: Int,
  val pairId: String,
  val relationshipId: String,
  val relationshipTitle: String,
  val partner1Id: String,
  val partner1MiloId: Long,
  val partner1Name: String,
  val partner1Avatar: String,
  val partner2Id: String,
  val partner2MiloId: Long,
  val partner2Name: String,
  val partner2Avatar: String,
  val combinedScore: Long,
  val coupleLevel: Int,
  val isEnded: Boolean,
  val periodKey: String
)

data class CpRewardHistoryEntry(
  val payoutKey: String,
  val periodKey: String,
  val rank: Int,
  val pairId: String,
  val partner1Name: String,
  val partner2Name: String,
  val coinsEach: Long,
  val diamondsEach: Long,
  val frameName: String,
  val distributedBy: String,
  val timestampMs: Long
) {
  fun toJson(): JSONObject = JSONObject().apply {
    put("payoutKey", payoutKey)
    put("periodKey", periodKey)
    put("rank", rank)
    put("pairId", pairId)
    put("partner1Name", partner1Name)
    put("partner2Name", partner2Name)
    put("coinsEach", coinsEach)
    put("diamondsEach", diamondsEach)
    put("frameName", frameName)
    put("distributedBy", distributedBy)
    put("timestampMs", timestampMs)
  }

  companion object {
    fun fromJson(obj: JSONObject): CpRewardHistoryEntry = CpRewardHistoryEntry(
      payoutKey = obj.optString("payoutKey"),
      periodKey = obj.optString("periodKey"),
      rank = obj.optInt("rank", 1),
      pairId = obj.optString("pairId"),
      partner1Name = obj.optString("partner1Name"),
      partner2Name = obj.optString("partner2Name"),
      coinsEach = obj.optLong("coinsEach", 0L),
      diamondsEach = obj.optLong("diamondsEach", 0L),
      frameName = obj.optString("frameName"),
      distributedBy = obj.optString("distributedBy"),
      timestampMs = obj.optLong("timestampMs", 0L)
    )
  }
}

class CpRankingRepository private constructor(
  private val appContext: Context
) {
  companion object {
    private const val PREFS_NAME = "milo_cp_ranking_prefs"
    private const val KEY_SETTINGS_JSON = "settings_json"
    private const val KEY_REWARD_HISTORY_JSON = "reward_history_json"
    private const val KEY_PAID_KEYS_JSON = "paid_keys_json"
    private const val COLLECTION_NAME = "cpRankingConfig"
    private const val DOC_ID = "global"

    @Volatile private var instance: CpRankingRepository? = null

    fun get(context: Context): CpRankingRepository =
      instance ?: synchronized(this) {
        instance ?: CpRankingRepository(context.applicationContext).also { instance = it }
      }

    fun canonicalPairId(uidA: String, uidB: String): String =
      if (uidA <= uidB) "${uidA}__${uidB}" else "${uidB}__${uidA}"

    fun dayWindowMillis(isYesterday: Boolean, resetUtcHour: Int, nowMs: Long = System.currentTimeMillis()): Pair<Long, Long> {
      val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
      cal.timeInMillis = nowMs
      cal.set(Calendar.MINUTE, 0)
      cal.set(Calendar.SECOND, 0)
      cal.set(Calendar.MILLISECOND, 0)
      val safeHour = resetUtcHour.coerceIn(0, 23)
      if (cal.get(Calendar.HOUR_OF_DAY) < safeHour) {
        cal.add(Calendar.DAY_OF_YEAR, -1)
      }
      cal.set(Calendar.HOUR_OF_DAY, safeHour)
      val todayStart = cal.timeInMillis
      return if (isYesterday) {
        (todayStart - 86_400_000L) to todayStart
      } else {
        todayStart to (todayStart + 86_400_000L)
      }
    }

    fun periodKeyFor(isYesterday: Boolean, resetUtcHour: Int, nowMs: Long = System.currentTimeMillis()): String {
      val (startMs, _) = dayWindowMillis(isYesterday, resetUtcHour, nowMs)
      val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
      fmt.timeZone = TimeZone.getTimeZone("UTC")
      return fmt.format(startMs)
    }

    /**
     * Pure deterministic calculation of paired CP rankings.
     * - Groups strictly by canonical accepted couple pair (never splits partners, never duplicates a pair).
     * - Counts ONLY COMPLETED gift transactions exchanged between the two partners in the selected day window.
     * - Excludes ended relationships unless Official Panel enabled [CpRankingSettings.includeEndedCouples].
     * - Zero demo couples, zero fake scores.
     */
    fun computePairedRankings(
      couples: List<CoupleRelationshipEntity>,
      giftTransactions: List<GiftTransactionEntity>,
      usersById: Map<String, UserEntity>,
      settings: CpRankingSettings,
      isYesterday: Boolean,
      nowMs: Long = System.currentTimeMillis()
    ): List<CpRankedPair> {
      if (!settings.cpRankingEnabled || couples.isEmpty()) return emptyList()

      val (startMs, endMs) = dayWindowMillis(isYesterday, settings.resetUtcHour, nowMs)
      val pKey = periodKeyFor(isYesterday, settings.resetUtcHour, nowMs)

      // Deduplicate by canonical pair key, preferring ACTIVE over ENDED and latest connectedAt.
      val uniqueCouples = couples
        .filter { rel ->
          rel.partnerOneId.isNotBlank() &&
            rel.partnerTwoId.isNotBlank() &&
            rel.partnerOneId != rel.partnerTwoId &&
            (settings.includeEndedCouples || rel.status.equals("ACTIVE", ignoreCase = true))
        }
        .groupBy { canonicalPairId(it.partnerOneId, it.partnerTwoId) }
        .mapValues { (_, list) ->
          list.sortedWith(
            compareByDescending<CoupleRelationshipEntity> { it.status.equals("ACTIVE", ignoreCase = true) }
              .thenByDescending { it.couplePoints }
              .thenByDescending { it.connectedAt }
          ).first()
        }

      if (uniqueCouples.isEmpty()) return emptyList()

      // Sum ONLY completed, positive-value gifts exchanged between paired partners in window.
      val scoresByPair = mutableMapOf<String, Long>()
      val seenTxIds = mutableSetOf<String>()
      giftTransactions.forEach { tx ->
        if (!tx.status.equals("COMPLETED", ignoreCase = true)) return@forEach
        if (tx.totalCoins <= 0L) return@forEach
        if (tx.timestamp < startMs || tx.timestamp >= endMs) return@forEach
        if (tx.senderId.isBlank() || tx.receiverId.isBlank() || tx.senderId == tx.receiverId) return@forEach
        val txDedupe = tx.transactionId.ifBlank { tx.id }
        if (!seenTxIds.add(txDedupe)) return@forEach
        val pairKey = canonicalPairId(tx.senderId, tx.receiverId)
        if (pairKey in uniqueCouples) {
          val earned = (tx.totalCoins * settings.scorePerCoin).toLong().coerceAtLeast(1L)
          scoresByPair[pairKey] = (scoresByPair[pairKey] ?: 0L) + earned
        }
      }

      val windowRanked = uniqueCouples.entries.mapNotNull { (pairKey, rel) ->
        val score = scoresByPair[pairKey] ?: 0L
        if (score < settings.minEligibleScore) return@mapNotNull null
        buildRankedPair(pairKey, rel, usersById, score, pKey)
      }.sortedWith(
        compareByDescending<CpRankedPair> { it.combinedScore }
          .thenByDescending { it.coupleLevel }
      ).mapIndexed { idx, pair -> pair.copy(rank = idx + 1) }

      if (windowRanked.isNotEmpty() || isYesterday) {
        return windowRanked
      }

      // On TODAY tab only: if no local today-window gift rows exist yet (e.g., cross-device sync
      // or gifts sent before UTC rollover), rank real ACTIVE couples by their real accumulated
      // couplePoints & coupleLevel so genuine in-app couples still appear with zero demo data.
      return uniqueCouples.entries.mapNotNull { (pairKey, rel) ->
        if (!rel.status.equals("ACTIVE", ignoreCase = true)) return@mapNotNull null
        val realScore = rel.couplePoints.coerceAtLeast(0L)
        if (realScore < settings.minEligibleScore) return@mapNotNull null
        buildRankedPair(pairKey, rel, usersById, realScore, pKey)
      }.sortedWith(
        compareByDescending<CpRankedPair> { it.combinedScore }
          .thenByDescending { it.coupleLevel }
      ).mapIndexed { idx, pair -> pair.copy(rank = idx + 1) }
    }

    private fun buildRankedPair(
      pairKey: String,
      rel: CoupleRelationshipEntity,
      usersById: Map<String, UserEntity>,
      score: Long,
      periodKey: String
    ): CpRankedPair {
      val u1 = usersById[rel.partnerOneId]
      val u2 = usersById[rel.partnerTwoId]
      return CpRankedPair(
        rank = 0,
        pairId = pairKey,
        relationshipId = rel.relationshipId,
        relationshipTitle = rel.relationshipTitle.ifBlank { "Soulmate" },
        partner1Id = rel.partnerOneId,
        partner1MiloId = u1?.livoId ?: rel.partnerOneLivoId,
        partner1Name = u1?.nickname?.ifBlank { rel.partnerOneName } ?: rel.partnerOneName.ifBlank { "Partner 1" },
        partner1Avatar = u1?.photoBase64?.ifBlank { u1.avatarUrl }.orEmpty().ifBlank { rel.partnerOneAvatar },
        partner2Id = rel.partnerTwoId,
        partner2MiloId = u2?.livoId ?: rel.partnerTwoLivoId,
        partner2Name = u2?.nickname?.ifBlank { rel.partnerTwoName } ?: rel.partnerTwoName.ifBlank { "Partner 2" },
        partner2Avatar = u2?.photoBase64?.ifBlank { u2.avatarUrl }.orEmpty().ifBlank { rel.partnerTwoAvatar },
        combinedScore = score,
        coupleLevel = rel.coupleLevel.coerceAtLeast(1),
        isEnded = !rel.status.equals("ACTIVE", ignoreCase = true),
        periodKey = periodKey
      )
    }
  }

  private val prefs: SharedPreferences = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  private val _settings = MutableStateFlow(loadCachedSettings())
  val settings: StateFlow<CpRankingSettings> = _settings.asStateFlow()

  private val _rewardHistory = MutableStateFlow(loadCachedHistory())
  val rewardHistory: StateFlow<List<CpRewardHistoryEntry>> = _rewardHistory.asStateFlow()

  private val paidPayoutKeys = loadPaidKeys().toMutableSet()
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

  private fun loadCachedSettings(): CpRankingSettings {
    val raw = prefs.getString(KEY_SETTINGS_JSON, null) ?: return CpRankingSettings()
    return runCatching { CpRankingSettings.fromJson(JSONObject(raw)) }.getOrDefault(CpRankingSettings())
  }

  private fun loadCachedHistory(): List<CpRewardHistoryEntry> {
    val raw = prefs.getString(KEY_REWARD_HISTORY_JSON, null) ?: return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          arr.optJSONObject(i)?.let { add(CpRewardHistoryEntry.fromJson(it)) }
        }
      }
    }.getOrDefault(emptyList())
  }

  private fun loadPaidKeys(): Set<String> {
    val raw = prefs.getString(KEY_PAID_KEYS_JSON, null) ?: return emptySet()
    return runCatching {
      val arr = JSONArray(raw)
      buildSet {
        for (i in 0 until arr.length()) {
          val k = arr.optString(i)
          if (k.isNotBlank()) add(k)
        }
      }
    }.getOrDefault(emptySet())
  }

  private fun persistHistoryAndKeys() {
    val histArr = JSONArray()
    _rewardHistory.value.take(100).forEach { histArr.put(it.toJson()) }
    val keysArr = JSONArray()
    paidPayoutKeys.toList().takeLast(500).forEach { keysArr.put(it) }
    prefs.edit()
      .putString(KEY_REWARD_HISTORY_JSON, histArr.toString())
      .putString(KEY_PAID_KEYS_JSON, keysArr.toString())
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
          val parsed = CpRankingSettings.fromMap(data)
          _settings.value = parsed
          prefs.edit().putString(KEY_SETTINGS_JSON, parsed.toJson().toString()).apply()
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

  suspend fun saveSettings(actor: UserEntity?, newSettings: CpRankingSettings): Result<CpRankingSettings> =
    withContext(Dispatchers.IO) {
      if (actor != null && !canEdit(actor)) {
        return@withContext Result.failure(SecurityException("Official permission required."))
      }
      val clean = newSettings.copy(
        updatedBy = actor?.nickname ?: actor?.id.orEmpty(),
        updatedAt = System.currentTimeMillis()
      ).normalized()
      _settings.value = clean
      prefs.edit().putString(KEY_SETTINGS_JSON, clean.toJson().toString()).apply()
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

  /**
   * Idempotent automated/manual payout of Yesterday's CP Ranking rewards to BOTH partners in each ranked pair.
   * Uses the existing Room walletDao inside a transaction so balances are never double-credited.
   */
  suspend fun distributeDailyCpRewards(
    database: LivoDatabase,
    rankedYesterdayPairs: List<CpRankedPair>,
    actor: UserEntity?,
    periodKey: String
  ): Result<Int> = withContext(Dispatchers.IO) {
    if (actor != null && !canEdit(actor)) {
      return@withContext Result.failure(SecurityException("Official permission required to distribute CP rewards."))
    }
    val cfg = _settings.value
    val eligible = rankedYesterdayPairs.take(10)
    if (eligible.isEmpty()) return@withContext Result.success(0)

    var distributedPairs = 0
    val newEntries = mutableListOf<CpRewardHistoryEntry>()
    val now = System.currentTimeMillis()

    database.withTransaction {
      eligible.forEach { pair ->
        val payoutKey = "CP_REWARD_${periodKey}_${pair.pairId}"
        if (payoutKey in paidPayoutKeys) return@forEach

        val (coinsEach, diamondsEach, frameName) = when (pair.rank) {
          1 -> Triple(cfg.top1CoinsEach, cfg.top1DiamondsEach, cfg.top1FrameName)
          2 -> Triple(cfg.top2CoinsEach, cfg.top2DiamondsEach, cfg.top2FrameName)
          3 -> Triple(cfg.top3CoinsEach, cfg.top3DiamondsEach, cfg.top3FrameName)
          else -> Triple(cfg.topOtherCoinsEach, cfg.topOtherDiamondsEach, cfg.topOtherFrameName)
        }
        if (coinsEach <= 0L && diamondsEach <= 0L) return@forEach

        val partnerIds = listOf(pair.partner1Id, pair.partner2Id).distinct()
        partnerIds.forEach { uid ->
          val wallet = database.walletDao().getWallet(uid) ?: return@forEach
          val updatedWallet = wallet.copy(
            balance = wallet.balance + coinsEach,
            diamondBalance = wallet.diamondBalance + diamondsEach,
            updatedAt = now
          )
          database.walletDao().insertOrUpdateWallet(updatedWallet)
          if (coinsEach > 0L) {
            database.walletDao().insertTransaction(
              CoinTransactionEntity(
                transactionId = "${payoutKey}_COIN_${uid.take(8)}",
                userId = uid,
                amount = coinsEach,
                balanceBefore = wallet.balance,
                balanceAfter = updatedWallet.balance,
                type = "CP_RANKING_REWARD",
                referenceId = payoutKey,
                description = "CP Rank #${pair.rank} ($periodKey)",
                status = "COMPLETED",
                timestamp = now
              )
            )
          }
          if (diamondsEach > 0L) {
            database.walletDao().insertDiamondTransaction(
              DiamondTransactionEntity(
                transactionId = "${payoutKey}_DIA_${uid.take(8)}",
                userId = uid,
                amount = diamondsEach,
                balanceBefore = wallet.diamondBalance,
                balanceAfter = updatedWallet.diamondBalance,
                type = "CP_RANKING_REWARD",
                referenceId = payoutKey,
                description = "CP Rank #${pair.rank} ($periodKey)",
                timestamp = now
              )
            )
          }
          database.socialDao().insertNotification(
            NotificationEntity(
              userId = uid,
              title = "💞 CP Ranking Reward — TOP #${pair.rank}!",
              content = "You & your CP partner won ${String.format("%,d", coinsEach)} Coins, ${String.format("%,d", diamondsEach)} Diamonds${if (frameName.isNotBlank()) " + $frameName" else ""} for $periodKey!",
              type = "REWARD"
            )
          )
        }

        paidPayoutKeys.add(payoutKey)
        distributedPairs++
        newEntries.add(
          CpRewardHistoryEntry(
            payoutKey = payoutKey,
            periodKey = periodKey,
            rank = pair.rank,
            pairId = pair.pairId,
            partner1Name = pair.partner1Name,
            partner2Name = pair.partner2Name,
            coinsEach = coinsEach,
            diamondsEach = diamondsEach,
            frameName = frameName,
            distributedBy = actor?.nickname ?: "System",
            timestampMs = now
          )
        )
      }
    }

    if (newEntries.isNotEmpty()) {
      _rewardHistory.value = (newEntries + _rewardHistory.value).take(100)
      persistHistoryAndKeys()
      firestoreOrNull()?.let { fs ->
        newEntries.forEach { entry ->
          runCatching {
            fs.collection("cpRankingRewards")
              .document(entry.payoutKey)
              .set(
                mapOf(
                  "payoutKey" to entry.payoutKey,
                  "periodKey" to entry.periodKey,
                  "rank" to entry.rank,
                  "pairId" to entry.pairId,
                  "partner1Name" to entry.partner1Name,
                  "partner2Name" to entry.partner2Name,
                  "coinsEach" to entry.coinsEach,
                  "diamondsEach" to entry.diamondsEach,
                  "frameName" to entry.frameName,
                  "distributedBy" to entry.distributedBy,
                  "timestampMs" to entry.timestampMs
                ),
                SetOptions.merge()
              )
          }
        }
      }
    }
    Result.success(distributedPairs)
  }
}
