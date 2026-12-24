package com.example.data.repository

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.example.R
import com.example.data.model.AgencyEntity
import com.example.data.model.AgencyMemberEntity
import com.example.data.model.AuditLogEntity
import com.example.data.model.NotificationEntity
import com.example.data.model.RoomEntity
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.data.model.isSuperOfficialAdmin
import com.example.data.remote.cloud.FirestoreAuthManager
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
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
import java.util.Date
import java.util.Locale
import java.util.UUID

data class AgencyLevelConfig(
  val level: Int,
  val name: String,
  val requiredExp: Long,
  val badgeIcon: String = "🏅",
  val benefits: String = "",
  val enabled: Boolean = true,
  val notifyOnUpgrade: Boolean = true
)

data class AgencyProgress(
  val agencyId: String,
  val currentExp: Long = 0L,
  val currentLevel: Int = 1,
  val updatedAt: Long = System.currentTimeMillis()
)

data class AgencyExpTransaction(
  val txId: String,
  val agencyId: String,
  val source: String, // GIFT_RECEIVED, OWNER_ACTIVITY, ADMIN_ADJUST
  val expDelta: Long,
  val coinAmount: Long = 0L,
  val actorUserId: String = "",
  val actorName: String = "",
  val referenceTxId: String = "",
  val note: String = "",
  val timestamp: Long = System.currentTimeMillis()
)

data class AgencyLevelHistoryEntry(
  val historyId: String,
  val agencyId: String,
  val agencyName: String,
  val fromLevel: Int,
  val toLevel: Int,
  val totalExpAtUpgrade: Long,
  val timestamp: Long = System.currentTimeMillis()
)

data class AgencyExpSettings(
  val autoExpEnabled: Boolean = true,
  val expPerCoinReceived: Double = 1.0,
  val expSourceLabel: String = "Verified Room & Host Gifts",
  val hostsContributeExp: Boolean = true,
  val ownerContributesExp: Boolean = true,
  val dailyExpLimitPerAgency: Long = 5_000_000L,
  val maxAgencyMembers: Int = 100,
  val maxAgencyHosts: Int = 50,
  val allowMultiAgencyMembership: Boolean = false,
  val minUserLevelToJoin: Int = 1,
  val minUserLevelToHost: Int = 1,
  val requireApprovalToJoin: Boolean = false,
  val ownersCanInviteMembers: Boolean = true
)

data class AgencyRoomItem(
  val room: RoomEntity,
  val hostUser: UserEntity?,
  val isOwnerRoom: Boolean,
  val liveParticipantCount: Int,
  val isLive: Boolean
)

class AgencyLevelRepository private constructor(
  private val appContext: Context
) {
  companion object {
    private const val TAG = "AgencyLevelRepo"
    private const val PREFS_NAME = "milo_agency_level_prefs"
    private const val KEY_LEVELS = "levels_json"
    private const val KEY_PROGRESS = "progress_json"
    private const val KEY_SETTINGS = "settings_json"
    private const val KEY_EXP_TX = "exp_tx_json"
    private const val KEY_HISTORY = "history_json"
    private const val KEY_PROCESSED_GIFT_TX = "processed_gift_tx_json"

    @Volatile private var instance: AgencyLevelRepository? = null

    fun get(context: Context): AgencyLevelRepository {
      return instance ?: synchronized(this) {
        instance ?: AgencyLevelRepository(context.applicationContext).also { instance = it }
      }
    }

    val DEFAULT_LEVELS: List<AgencyLevelConfig> = listOf(
      AgencyLevelConfig(1, "Starter", 0L, "🌱", "Agency profile & room directory", true, true),
      AgencyLevelConfig(2, "Rising", 10_000L, "⭐", "Priority host discovery badge", true, true),
      AgencyLevelConfig(3, "Bronze", 25_000L, "🥉", "Up to +5% featured room boost", true, true),
      AgencyLevelConfig(4, "Silver", 50_000L, "🥈", "Silver Agency emblem & analytics", true, true),
      AgencyLevelConfig(5, "Gold", 100_000L, "🥇", "Golden Agency frame & priority support", true, true),
      AgencyLevelConfig(6, "Platinum", 200_000L, "💎", "Platinum showcase slot", true, true),
      AgencyLevelConfig(7, "Sapphire", 400_000L, "🔷", "Sapphire agency banner privilege", true, true),
      AgencyLevelConfig(8, "Royal", 800_000L, "👑", "Royal agency crown badge", true, true),
      AgencyLevelConfig(9, "Imperial", 1_500_000L, "🔥", "Imperial event eligibility", true, true),
      AgencyLevelConfig(10, "Legend", 3_000_000L, "🏆", "Supreme Legend agency tier", true, true)
    )
  }

  private val prefs: SharedPreferences = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  private val lock = Any()
  private val listeners = mutableListOf<ListenerRegistration>()
  private var boundUid: String? = null

  private val _levelConfigs = MutableStateFlow(loadLevels())
  val levelConfigs: StateFlow<List<AgencyLevelConfig>> = _levelConfigs.asStateFlow()

  private val _progressMap = MutableStateFlow(loadProgressMap())
  val progressMap: StateFlow<Map<String, AgencyProgress>> = _progressMap.asStateFlow()

  private val _settings = MutableStateFlow(loadSettings())
  val settings: StateFlow<AgencyExpSettings> = _settings.asStateFlow()

  private val _expTransactions = MutableStateFlow(loadExpTransactions())
  val expTransactions: StateFlow<List<AgencyExpTransaction>> = _expTransactions.asStateFlow()

  private val _levelHistory = MutableStateFlow(loadLevelHistory())
  val levelHistory: StateFlow<List<AgencyLevelHistoryEntry>> = _levelHistory.asStateFlow()

  private val processedGiftTxIds: MutableSet<String> = loadProcessedTxIds()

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

  fun bindAndStartSync(userId: String?) {
    val cleanUid = userId?.takeIf { it.isNotBlank() }
    if (boundUid == cleanUid && listeners.isNotEmpty()) return
    boundUid = cleanUid
    val fs = firestoreOrNull() ?: return
    if (runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull() == null) return

    synchronized(lock) {
      listeners.forEach { runCatching { it.remove() } }
      listeners.clear()

      listeners += fs.collection("agencyLevelConfig").addSnapshotListener { snap, err ->
        if (err != null || snap == null || snap.isEmpty) return@addSnapshotListener
        val loaded = snap.documents.mapNotNull { d ->
          val lvl = d.getLong("level")?.toInt() ?: return@mapNotNull null
          AgencyLevelConfig(
            level = lvl,
            name = d.getString("name").orEmpty().ifBlank { "Lv.$lvl" },
            requiredExp = d.getLong("requiredExp") ?: 0L,
            badgeIcon = d.getString("badgeIcon").orEmpty().ifBlank { "🏅" },
            benefits = d.getString("benefits").orEmpty(),
            enabled = d.getBoolean("enabled") ?: true,
            notifyOnUpgrade = d.getBoolean("notifyOnUpgrade") ?: true
          )
        }.sortedBy { it.level }
        if (loaded.isNotEmpty()) {
          _levelConfigs.value = loaded
          saveLevels(loaded)
        }
      }

      listeners += fs.collection("agencyExpSettings").document("global").addSnapshotListener { doc, err ->
        if (err != null || doc == null || !doc.exists()) return@addSnapshotListener
        val s = AgencyExpSettings(
          autoExpEnabled = doc.getBoolean("autoExpEnabled") ?: true,
          expPerCoinReceived = doc.getDouble("expPerCoinReceived") ?: 1.0,
          expSourceLabel = doc.getString("expSourceLabel").orEmpty().ifBlank { "Verified Room & Host Gifts" },
          hostsContributeExp = doc.getBoolean("hostsContributeExp") ?: true,
          ownerContributesExp = doc.getBoolean("ownerContributesExp") ?: true,
          dailyExpLimitPerAgency = doc.getLong("dailyExpLimitPerAgency") ?: 5_000_000L,
          maxAgencyMembers = (doc.getLong("maxAgencyMembers") ?: 100L).toInt().coerceIn(1, 5000),
          maxAgencyHosts = (doc.getLong("maxAgencyHosts") ?: 50L).toInt().coerceIn(1, 2000),
          allowMultiAgencyMembership = doc.getBoolean("allowMultiAgencyMembership") ?: false,
          minUserLevelToJoin = (doc.getLong("minUserLevelToJoin") ?: 1L).toInt().coerceIn(1, 100),
          minUserLevelToHost = (doc.getLong("minUserLevelToHost") ?: 1L).toInt().coerceIn(1, 100),
          requireApprovalToJoin = doc.getBoolean("requireApprovalToJoin") ?: false,
          ownersCanInviteMembers = doc.getBoolean("ownersCanInviteMembers") ?: true
        )
        _settings.value = s
        saveSettings(s)
      }

      listeners += fs.collection("agencyProgress").addSnapshotListener { snap, err ->
        if (err != null || snap == null) return@addSnapshotListener
        val merged = _progressMap.value.toMutableMap()
        snap.documents.forEach { d ->
          val aid = d.getString("agencyId").orEmpty().ifBlank { d.id }
          val exp = d.getLong("currentExp") ?: 0L
          val lvl = (d.getLong("currentLevel") ?: calculateLevelForExp(exp).toLong()).toInt()
          merged[aid] = AgencyProgress(
            agencyId = aid,
            currentExp = exp,
            currentLevel = lvl,
            updatedAt = d.getLong("updatedAt") ?: System.currentTimeMillis()
          )
        }
        _progressMap.value = merged
        saveProgressMap(merged)
      }
    }
  }

  fun calculateLevelForExp(exp: Long, levels: List<AgencyLevelConfig> = _levelConfigs.value): Int {
    val active = levels.filter { it.enabled }.sortedBy { it.requiredExp }
    if (active.isEmpty()) return 1
    return active.lastOrNull { exp >= it.requiredExp }?.level ?: active.first().level
  }

  fun getProgressForAgency(agencyId: String): AgencyProgress {
    return _progressMap.value[agencyId] ?: AgencyProgress(agencyId = agencyId, currentExp = 0L, currentLevel = 1)
  }

  fun nextLevelConfig(currentLevel: Int, levels: List<AgencyLevelConfig> = _levelConfigs.value): AgencyLevelConfig? {
    val active = levels.filter { it.enabled }.sortedBy { it.level }
    return active.firstOrNull { it.level > currentLevel }
  }

  fun currentLevelConfig(currentLevel: Int, levels: List<AgencyLevelConfig> = _levelConfigs.value): AgencyLevelConfig {
    return levels.firstOrNull { it.level == currentLevel }
      ?: levels.filter { it.enabled }.minByOrNull { kotlin.math.abs(it.level - currentLevel) }
      ?: DEFAULT_LEVELS.first()
  }

  /**
   * Builds and sorts Agency Rooms using exact business rules:
   * 1. Agency Owner's room is ALWAYS pinned at position 1 regardless of participant count.
   * 2. Other Agency Hosts' rooms sorted by highest live participant count descending.
   * 3. Equal counts broken by recent room activity timestamp descending.
   * 4. Offline or zero-participant rooms appear after active rooms.
   */
  fun buildSortedAgencyRooms(
    agency: AgencyEntity,
    members: List<AgencyMemberEntity>,
    allRooms: List<RoomEntity>,
    allUsers: List<UserEntity>
  ): List<AgencyRoomItem> {
    val usersById = allUsers.associateBy { it.id }
    val hostIds = members
      .filter { it.status == "ACTIVE" && (it.roleInAgency.equals("Host", true) || it.roleInAgency.equals("Owner", true) || it.roleInAgency.equals("Leader", true) || it.userId == agency.ownerId) }
      .map { it.userId }
      .toSet() + agency.ownerId

    val matched = allRooms.filter { room ->
      room.ownerId in hostIds && !room.status.equals("CLOSED", true)
    }.map { room ->
      val isOwnerRoom = room.ownerId == agency.ownerId
      val isLive = room.isActive && room.status.equals("ACTIVE", true)
      val liveCount = if (isLive) room.listenersCount.coerceAtLeast(0) else 0
      AgencyRoomItem(
        room = room,
        hostUser = usersById[room.ownerId],
        isOwnerRoom = isOwnerRoom,
        liveParticipantCount = liveCount,
        isLive = isLive
      )
    }

    return matched.sortedWith(
      compareByDescending<AgencyRoomItem> { it.isOwnerRoom }
        .thenByDescending { it.isLive && it.liveParticipantCount > 0 }
        .thenByDescending { it.isLive }
        .thenByDescending { it.liveParticipantCount }
        .thenByDescending { it.room.lastHeartbeatAt }
        .thenByDescending { it.room.createdAt }
    )
  }

  /**
   * Records EXP strictly from a verified completed gift transaction (idempotent).
   */
  suspend fun recordVerifiedGiftExp(
    repository: LivoRepository,
    receiverId: String,
    giftCoins: Long,
    giftTxId: String,
    giftStatus: String,
    senderName: String
  ) = withContext(Dispatchers.IO) {
    if (!giftStatus.equals("COMPLETED", true) || giftCoins <= 0L || giftTxId.isBlank()) return@withContext
    val cfg = _settings.value
    if (!cfg.autoExpEnabled) return@withContext
    synchronized(lock) {
      if (processedGiftTxIds.contains(giftTxId)) return@withContext
    }

    val agencies = repository.database.enterpriseDao().getAllAgenciesSnapshot()
    val membership = repository.getUserAgencyMembership(receiverId)
    val agency = agencies.firstOrNull {
      it.status.equals("ACTIVE", true) && (it.ownerId == receiverId || it.id == membership?.agencyId)
    } ?: return@withContext

    val isOwner = agency.ownerId == receiverId
    if (isOwner && !cfg.ownerContributesExp) return@withContext
    if (!isOwner && !cfg.hostsContributeExp) return@withContext

    val rawExp = (giftCoins * cfg.expPerCoinReceived).toLong().coerceAtLeast(0L)
    if (rawExp <= 0L) return@withContext

    val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    val todayUsed = _expTransactions.value
      .filter { it.agencyId == agency.id && it.source != "ADMIN_ADJUST" && SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(it.timestamp)) == todayKey }
      .sumOf { it.expDelta.coerceAtLeast(0L) }
    val remainingDaily = (cfg.dailyExpLimitPerAgency - todayUsed).coerceAtLeast(0L)
    val awardedExp = rawExp.coerceAtMost(remainingDaily)
    if (awardedExp <= 0L) return@withContext

    synchronized(lock) {
      if (!processedGiftTxIds.add(giftTxId)) return@withContext
      saveProcessedTxIds()
    }

    applyExpDeltaInternal(
      repository = repository,
      agency = agency,
      expDelta = awardedExp,
      coinAmount = giftCoins,
      source = if (isOwner) "OWNER_ACTIVITY" else "GIFT_RECEIVED",
      actorUserId = receiverId,
      actorName = senderName,
      referenceTxId = giftTxId,
      note = "Gift worth $giftCoins coins"
    )
  }

  suspend fun adminAdjustExp(
    repository: LivoRepository,
    actor: UserEntity,
    agency: AgencyEntity,
    expDelta: Long,
    reason: String
  ): Result<AgencyProgress> = withContext(Dispatchers.IO) {
    if (!actor.isSuperOfficialAdmin() && actor.role != UserRole.MANAGER && actor.role != UserRole.SUPER_ADMIN) {
      return@withContext Result.failure(SecurityException("Only authorized administrators can adjust agency EXP."))
    }
    if (expDelta == 0L) return@withContext Result.failure(IllegalArgumentException("EXP adjustment cannot be 0."))
    val updated = applyExpDeltaInternal(
      repository = repository,
      agency = agency,
      expDelta = expDelta,
      coinAmount = 0L,
      source = "ADMIN_ADJUST",
      actorUserId = actor.id,
      actorName = actor.nickname,
      referenceTxId = "ADJ-${UUID.randomUUID().toString().take(8)}",
      note = reason.ifBlank { "Manual admin adjustment" }
    )
    repository.database.socialDao().insertAuditLog(
      AuditLogEntity(
        actorId = actor.id,
        actorName = actor.nickname,
        actorRole = actor.role.name,
        action = "AGENCY_EXP_ADJUST",
        targetType = "AGENCY",
        targetId = agency.id,
        newValue = "delta=$expDelta, total=${updated.currentExp}, lv=${updated.currentLevel}",
        details = "Agency ${agency.name} EXP adjusted by ${actor.nickname}: $reason"
      )
    )
    Result.success(updated)
  }

  private suspend fun applyExpDeltaInternal(
    repository: LivoRepository,
    agency: AgencyEntity,
    expDelta: Long,
    coinAmount: Long,
    source: String,
    actorUserId: String,
    actorName: String,
    referenceTxId: String,
    note: String
  ): AgencyProgress {
    val prev = getProgressForAgency(agency.id)
    val newExp = (prev.currentExp + expDelta).coerceAtLeast(0L)
    val newLevel = calculateLevelForExp(newExp)
    val now = System.currentTimeMillis()
    val updated = AgencyProgress(
      agencyId = agency.id,
      currentExp = newExp,
      currentLevel = newLevel,
      updatedAt = now
    )
    val newMap = _progressMap.value.toMutableMap().apply { put(agency.id, updated) }
    _progressMap.value = newMap
    saveProgressMap(newMap)

    val tx = AgencyExpTransaction(
      txId = "aexp_${UUID.randomUUID().toString().take(12)}",
      agencyId = agency.id,
      source = source,
      expDelta = expDelta,
      coinAmount = coinAmount,
      actorUserId = actorUserId,
      actorName = actorName,
      referenceTxId = referenceTxId,
      note = note,
      timestamp = now
    )
    val txList = (listOf(tx) + _expTransactions.value).take(250)
    _expTransactions.value = txList
    saveExpTransactions(txList)

    if (newLevel > prev.currentLevel) {
      val hist = AgencyLevelHistoryEntry(
        historyId = "alh_${UUID.randomUUID().toString().take(12)}",
        agencyId = agency.id,
        agencyName = agency.name,
        fromLevel = prev.currentLevel,
        toLevel = newLevel,
        totalExpAtUpgrade = newExp,
        timestamp = now
      )
      val histList = (listOf(hist) + _levelHistory.value).take(150)
      _levelHistory.value = histList
      saveLevelHistory(histList)

      val levelCfg = currentLevelConfig(newLevel)
      if (levelCfg.notifyOnUpgrade) {
        repository.database.socialDao().insertNotification(
          NotificationEntity(
            userId = agency.ownerId,
            title = "Agency Level Up! Lv.$newLevel ${levelCfg.badgeIcon}",
            content = "${agency.name} reached Agency Level $newLevel (${levelCfg.name}) with $newExp EXP!",
            type = "SYSTEM",
            targetId = agency.id,
            targetType = "AGENCY",
            timestamp = now
          )
        )
      }
      firestoreOrNull()?.collection("agencyLevelHistory")?.document(hist.historyId)?.set(
        mapOf(
          "historyId" to hist.historyId,
          "agencyId" to hist.agencyId,
          "agencyName" to hist.agencyName,
          "fromLevel" to hist.fromLevel,
          "toLevel" to hist.toLevel,
          "totalExpAtUpgrade" to hist.totalExpAtUpgrade,
          "timestamp" to hist.timestamp
        )
      )
    }

    firestoreOrNull()?.let { fs ->
      runCatching {
        fs.collection("agencyProgress").document(agency.id).set(
          mapOf(
            "agencyId" to agency.id,
            "currentExp" to updated.currentExp,
            "currentLevel" to updated.currentLevel,
            "updatedAt" to updated.updatedAt
          ),
          SetOptions.merge()
        )
        fs.collection("agencyExpTransactions").document(tx.txId).set(
          mapOf(
            "txId" to tx.txId,
            "agencyId" to tx.agencyId,
            "source" to tx.source,
            "expDelta" to tx.expDelta,
            "coinAmount" to tx.coinAmount,
            "actorUserId" to tx.actorUserId,
            "actorName" to tx.actorName,
            "referenceTxId" to tx.referenceTxId,
            "note" to tx.note,
            "timestamp" to tx.timestamp
          )
        )
      }
    }
    return updated
  }

  suspend fun saveLevelConfig(actor: UserEntity, config: AgencyLevelConfig): Result<String> = withContext(Dispatchers.IO) {
    if (!actor.isSuperOfficialAdmin()) {
      return@withContext Result.failure(SecurityException("Only Official Panel administrators can configure agency levels."))
    }
    if (config.level < 1) return@withContext Result.failure(IllegalArgumentException("Level must be >= 1"))
    if (config.requiredExp < 0L) return@withContext Result.failure(IllegalArgumentException("Required EXP cannot be negative"))
    val updated = (_levelConfigs.value.filterNot { it.level == config.level } + config).sortedBy { it.level }
    _levelConfigs.value = updated
    saveLevels(updated)
    firestoreOrNull()?.collection("agencyLevelConfig")?.document("lv_${config.level}")?.set(
      mapOf(
        "level" to config.level,
        "name" to config.name.trim(),
        "requiredExp" to config.requiredExp,
        "badgeIcon" to config.badgeIcon.ifBlank { "🏅" },
        "benefits" to config.benefits.trim(),
        "enabled" to config.enabled,
        "notifyOnUpgrade" to config.notifyOnUpgrade
      )
    )
    Result.success("Agency Level ${config.level} saved.")
  }

  suspend fun deleteLevelConfig(actor: UserEntity, level: Int): Result<String> = withContext(Dispatchers.IO) {
    if (!actor.isSuperOfficialAdmin()) {
      return@withContext Result.failure(SecurityException("Only Official Panel administrators can delete agency levels."))
    }
    if (level == 1) return@withContext Result.failure(IllegalArgumentException("Level 1 cannot be deleted."))
    val updated = _levelConfigs.value.filterNot { it.level == level }.sortedBy { it.level }
    _levelConfigs.value = updated
    saveLevels(updated)
    runCatching { firestoreOrNull()?.collection("agencyLevelConfig")?.document("lv_$level")?.delete() }
    Result.success("Agency Level $level removed.")
  }

  suspend fun saveSettings(actor: UserEntity, newSettings: AgencyExpSettings): Result<String> = withContext(Dispatchers.IO) {
    if (!actor.isSuperOfficialAdmin()) {
      return@withContext Result.failure(SecurityException("Only Official Panel administrators can update agency settings."))
    }
    val clean = newSettings.copy(
      expPerCoinReceived = newSettings.expPerCoinReceived.coerceIn(0.01, 100.0),
      dailyExpLimitPerAgency = newSettings.dailyExpLimitPerAgency.coerceAtLeast(1000L),
      maxAgencyMembers = newSettings.maxAgencyMembers.coerceIn(1, 5000),
      maxAgencyHosts = newSettings.maxAgencyHosts.coerceIn(1, 2000),
      minUserLevelToJoin = newSettings.minUserLevelToJoin.coerceIn(1, 100),
      minUserLevelToHost = newSettings.minUserLevelToHost.coerceIn(1, 100)
    )
    _settings.value = clean
    saveSettings(clean)
    firestoreOrNull()?.collection("agencyExpSettings")?.document("global")?.set(
      mapOf(
        "autoExpEnabled" to clean.autoExpEnabled,
        "expPerCoinReceived" to clean.expPerCoinReceived,
        "expSourceLabel" to clean.expSourceLabel,
        "hostsContributeExp" to clean.hostsContributeExp,
        "ownerContributesExp" to clean.ownerContributesExp,
        "dailyExpLimitPerAgency" to clean.dailyExpLimitPerAgency,
        "maxAgencyMembers" to clean.maxAgencyMembers,
        "maxAgencyHosts" to clean.maxAgencyHosts,
        "allowMultiAgencyMembership" to clean.allowMultiAgencyMembership,
        "minUserLevelToJoin" to clean.minUserLevelToJoin,
        "minUserLevelToHost" to clean.minUserLevelToHost,
        "requireApprovalToJoin" to clean.requireApprovalToJoin,
        "ownersCanInviteMembers" to clean.ownersCanInviteMembers
      )
    )
    Result.success("Agency settings saved & published.")
  }

  private fun loadLevels(): List<AgencyLevelConfig> {
    val raw = prefs.getString(KEY_LEVELS, null) ?: return DEFAULT_LEVELS
    return runCatching {
      val arr = JSONArray(raw)
      (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        AgencyLevelConfig(
          level = o.getInt("level"),
          name = o.optString("name", "Lv.${o.getInt("level")}"),
          requiredExp = o.optLong("requiredExp", 0L),
          badgeIcon = o.optString("badgeIcon", "🏅"),
          benefits = o.optString("benefits", ""),
          enabled = o.optBoolean("enabled", true),
          notifyOnUpgrade = o.optBoolean("notifyOnUpgrade", true)
        )
      }.sortedBy { it.level }.ifEmpty { DEFAULT_LEVELS }
    }.getOrDefault(DEFAULT_LEVELS)
  }

  private fun saveLevels(list: List<AgencyLevelConfig>) {
    val arr = JSONArray()
    list.forEach {
      arr.put(JSONObject().apply {
        put("level", it.level)
        put("name", it.name)
        put("requiredExp", it.requiredExp)
        put("badgeIcon", it.badgeIcon)
        put("benefits", it.benefits)
        put("enabled", it.enabled)
        put("notifyOnUpgrade", it.notifyOnUpgrade)
      })
    }
    prefs.edit().putString(KEY_LEVELS, arr.toString()).apply()
  }

  private fun loadProgressMap(): Map<String, AgencyProgress> {
    val raw = prefs.getString(KEY_PROGRESS, null) ?: return emptyMap()
    return runCatching {
      val obj = JSONObject(raw)
      val out = mutableMapOf<String, AgencyProgress>()
      obj.keys().forEach { k ->
        val o = obj.getJSONObject(k)
        out[k] = AgencyProgress(
          agencyId = k,
          currentExp = o.optLong("currentExp", 0L),
          currentLevel = o.optInt("currentLevel", 1),
          updatedAt = o.optLong("updatedAt", 0L)
        )
      }
      out
    }.getOrDefault(emptyMap())
  }

  private fun saveProgressMap(map: Map<String, AgencyProgress>) {
    val obj = JSONObject()
    map.forEach { (k, v) ->
      obj.put(k, JSONObject().apply {
        put("currentExp", v.currentExp)
        put("currentLevel", v.currentLevel)
        put("updatedAt", v.updatedAt)
      })
    }
    prefs.edit().putString(KEY_PROGRESS, obj.toString()).apply()
  }

  private fun loadSettings(): AgencyExpSettings {
    val raw = prefs.getString(KEY_SETTINGS, null) ?: return AgencyExpSettings()
    return runCatching {
      val o = JSONObject(raw)
      AgencyExpSettings(
        autoExpEnabled = o.optBoolean("autoExpEnabled", true),
        expPerCoinReceived = o.optDouble("expPerCoinReceived", 1.0),
        expSourceLabel = o.optString("expSourceLabel", "Verified Room & Host Gifts"),
        hostsContributeExp = o.optBoolean("hostsContributeExp", true),
        ownerContributesExp = o.optBoolean("ownerContributesExp", true),
        dailyExpLimitPerAgency = o.optLong("dailyExpLimitPerAgency", 5_000_000L),
        maxAgencyMembers = o.optInt("maxAgencyMembers", 100),
        maxAgencyHosts = o.optInt("maxAgencyHosts", 50),
        allowMultiAgencyMembership = o.optBoolean("allowMultiAgencyMembership", false),
        minUserLevelToJoin = o.optInt("minUserLevelToJoin", 1),
        minUserLevelToHost = o.optInt("minUserLevelToHost", 1),
        requireApprovalToJoin = o.optBoolean("requireApprovalToJoin", false),
        ownersCanInviteMembers = o.optBoolean("ownersCanInviteMembers", true)
      )
    }.getOrDefault(AgencyExpSettings())
  }

  private fun saveSettings(s: AgencyExpSettings) {
    prefs.edit().putString(KEY_SETTINGS, JSONObject().apply {
      put("autoExpEnabled", s.autoExpEnabled)
      put("expPerCoinReceived", s.expPerCoinReceived)
      put("expSourceLabel", s.expSourceLabel)
      put("hostsContributeExp", s.hostsContributeExp)
      put("ownerContributesExp", s.ownerContributesExp)
      put("dailyExpLimitPerAgency", s.dailyExpLimitPerAgency)
      put("maxAgencyMembers", s.maxAgencyMembers)
      put("maxAgencyHosts", s.maxAgencyHosts)
      put("allowMultiAgencyMembership", s.allowMultiAgencyMembership)
      put("minUserLevelToJoin", s.minUserLevelToJoin)
      put("minUserLevelToHost", s.minUserLevelToHost)
      put("requireApprovalToJoin", s.requireApprovalToJoin)
      put("ownersCanInviteMembers", s.ownersCanInviteMembers)
    }.toString()).apply()
  }

  private fun loadExpTransactions(): List<AgencyExpTransaction> {
    val raw = prefs.getString(KEY_EXP_TX, null) ?: return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        AgencyExpTransaction(
          txId = o.getString("txId"),
          agencyId = o.getString("agencyId"),
          source = o.optString("source", "GIFT_RECEIVED"),
          expDelta = o.optLong("expDelta", 0L),
          coinAmount = o.optLong("coinAmount", 0L),
          actorUserId = o.optString("actorUserId", ""),
          actorName = o.optString("actorName", ""),
          referenceTxId = o.optString("referenceTxId", ""),
          note = o.optString("note", ""),
          timestamp = o.optLong("timestamp", 0L)
        )
      }
    }.getOrDefault(emptyList())
  }

  private fun saveExpTransactions(list: List<AgencyExpTransaction>) {
    val arr = JSONArray()
    list.forEach {
      arr.put(JSONObject().apply {
        put("txId", it.txId)
        put("agencyId", it.agencyId)
        put("source", it.source)
        put("expDelta", it.expDelta)
        put("coinAmount", it.coinAmount)
        put("actorUserId", it.actorUserId)
        put("actorName", it.actorName)
        put("referenceTxId", it.referenceTxId)
        put("note", it.note)
        put("timestamp", it.timestamp)
      })
    }
    prefs.edit().putString(KEY_EXP_TX, arr.toString()).apply()
  }

  private fun loadLevelHistory(): List<AgencyLevelHistoryEntry> {
    val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        AgencyLevelHistoryEntry(
          historyId = o.getString("historyId"),
          agencyId = o.getString("agencyId"),
          agencyName = o.optString("agencyName", ""),
          fromLevel = o.optInt("fromLevel", 1),
          toLevel = o.optInt("toLevel", 2),
          totalExpAtUpgrade = o.optLong("totalExpAtUpgrade", 0L),
          timestamp = o.optLong("timestamp", 0L)
        )
      }
    }.getOrDefault(emptyList())
  }

  private fun saveLevelHistory(list: List<AgencyLevelHistoryEntry>) {
    val arr = JSONArray()
    list.forEach {
      arr.put(JSONObject().apply {
        put("historyId", it.historyId)
        put("agencyId", it.agencyId)
        put("agencyName", it.agencyName)
        put("fromLevel", it.fromLevel)
        put("toLevel", it.toLevel)
        put("totalExpAtUpgrade", it.totalExpAtUpgrade)
        put("timestamp", it.timestamp)
      })
    }
    prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
  }

  private fun loadProcessedTxIds(): MutableSet<String> {
    val raw = prefs.getString(KEY_PROCESSED_GIFT_TX, null) ?: return mutableSetOf()
    return runCatching {
      val arr = JSONArray(raw)
      (0 until arr.length()).map { arr.getString(it) }.toMutableSet()
    }.getOrDefault(mutableSetOf())
  }

  private fun saveProcessedTxIds() {
    val arr = JSONArray()
    processedGiftTxIds.toList().takeLast(800).forEach { arr.put(it) }
    prefs.edit().putString(KEY_PROCESSED_GIFT_TX, arr.toString()).apply()
  }
}
