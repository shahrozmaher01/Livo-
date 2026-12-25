package com.example.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.example.data.local.LivoDatabase
import com.example.data.model.CoinTransactionEntity
import com.example.data.model.CoinWalletEntity
import com.example.data.remote.cloud.LivoCloudWriters
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * The 9 exclusive VIP outfit item categories shown in the VIP Center 3×3 grid
 * and synced directly into the user's Backpack (vip_inventory).
 */
enum class VipOutfitCategory(
  val itemCategory: String,
  val displayName: String,
  val itemPrefix: String,
  val previewEmoji: String,
  val shortDescription: String,
  val isAnimated: Boolean,
  val sortOrder: Int
) {
  HIGHLIGHT_NAME(
    itemCategory = "VIP_HIGHLIGHT_NAME",
    displayName = "Highlight Name",
    itemPrefix = "vip_highlight_name",
    previewEmoji = "✨",
    shortDescription = "Glowing royal gold gradient nickname visible across rooms, chat, and rankings.",
    isAnimated = true,
    sortOrder = 0
  ),
  BADGE(
    itemCategory = "VIP_BADGE",
    displayName = "Badge",
    itemPrefix = "vip_badge",
    previewEmoji = "🏅",
    shortDescription = "Exclusive sculpted VIP dragon crest emblem displayed beside your name.",
    isAnimated = true,
    sortOrder = 1
  ),
  AVATAR_FRAME(
    itemCategory = "VIP_FRAME",
    displayName = "Avatar Frame",
    itemPrefix = "vip_frame",
    previewEmoji = "🖼️",
    shortDescription = "Ornate metallic gold halo frame circling your profile picture everywhere.",
    isAnimated = true,
    sortOrder = 2
  ),
  PROFILE_CARD(
    itemCategory = "VIP_PROFILE_CARD",
    displayName = "Profile Card",
    itemPrefix = "vip_profile_card",
    previewEmoji = "🪪",
    shortDescription = "Royal dark-gold dragon profile header banner shown whenever someone taps your profile.",
    isAnimated = false,
    sortOrder = 3
  ),
  CHAT_BUBBLE(
    itemCategory = "VIP_CHAT_BUBBLE",
    displayName = "Chat Bubble",
    itemPrefix = "vip_bubble",
    previewEmoji = "💬",
    shortDescription = "Gilded obsidian message bubble frame for room chat and private messages.",
    isAnimated = false,
    sortOrder = 4
  ),
  TAG(
    itemCategory = "VIP_TAG",
    displayName = "Tag",
    itemPrefix = "vip_tag",
    previewEmoji = "🏷️",
    shortDescription = "Signature noble rank tag displayed on your room seat and member cards.",
    isAnimated = false,
    sortOrder = 5
  ),
  ENTRANCE(
    itemCategory = "VIP_ENTRANCE",
    displayName = "Entrance",
    itemPrefix = "vip_entrance",
    previewEmoji = "🚪",
    shortDescription = "Grand golden entrance announcement banner whenever you enter a live voice room.",
    isAnimated = true,
    sortOrder = 6
  ),
  VOICE_WAVE(
    itemCategory = "VIP_VOICE_WAVE",
    displayName = "Voice Wave",
    itemPrefix = "vip_voice_wave",
    previewEmoji = "〰️",
    shortDescription = "Pulsing molten-gold acoustic ripple rings radiating around your mic seat when speaking.",
    isAnimated = true,
    sortOrder = 7
  ),
  RIDE(
    itemCategory = "VIP_RIDE",
    displayName = "Ride",
    itemPrefix = "vip_ride",
    previewEmoji = "🐉",
    shortDescription = "Cinematic full-screen golden dragon mount effect when arriving in style.",
    isAnimated = true,
    sortOrder = 8
  );

  fun itemIdForLevel(level: Int): String = "${itemPrefix}_$level"

  companion object {
    val ordered: List<VipOutfitCategory> = entries.sortedBy { it.sortOrder }

    fun fromInventoryCategory(category: String): VipOutfitCategory? =
      entries.firstOrNull { it.itemCategory == category }
  }
}

/**
 * The 17 VIP privileges displayed in the 3-column circular dragon-emblem grid.
 * Unlocked privileges render metallic gold; locked privileges render metallic silver.
 */
data class VipPrivilegeSpec(
  val key: String,
  val title: String,
  val minVipLevel: Int,
  val iconEmoji: String,
  val description: String,
  val isToggleable: Boolean = false
)

object VipPrivilegeCatalog {
  val all: List<VipPrivilegeSpec> = listOf(
    VipPrivilegeSpec("EXCLUSIVE_GIFT", "Exclusive Gift", 1, "🎁", "Unlock VIP-only luxury room gifts with bespoke golden effects."),
    VipPrivilegeSpec("MIC_EMOJI", "Mic Emoji", 1, "😎", "Send animated royal VIP emojis directly from your voice mic seat."),
    VipPrivilegeSpec("PRIORITY_ROOM", "Priority in Room", 1, "⚡", "Appear higher in the room audience list with a gilded VIP border."),
    VipPrivilegeSpec("COLOR_NAME", "Color Name", 1, "🌈", "Highlight your username in tier-exclusive metallic gold gradient ink."),
    VipPrivilegeSpec("ANIMATED_AVATAR", "Animated Avatar", 2, "🎞️", "Upload and display animated GIF avatars across profiles and seats."),
    VipPrivilegeSpec("CUSTOM_BG", "Custom Background", 2, "🌌", "Unlock royal dark-gold backdrop themes for your personal profile card."),
    VipPrivilegeSpec("BULLET_CHAT", "Bullet Chat", 3, "💫", "Pin floating barrage messages across the top of any live voice room."),
    VipPrivilegeSpec("VIEW_VISITORS", "View Visitors", 3, "👁️", "See the full history of recent guests who viewed your MILO profile."),
    VipPrivilegeSpec("ANTI_INVITE", "Anti-Invite", 3, "🚫", "Block unsolicited room and mic invitations when you want quiet time.", isToggleable = true),
    VipPrivilegeSpec("INVISIBLE", "Invisible", 4, "👻", "Browse live rooms incognito without broadcasting an entry notice.", isToggleable = true),
    VipPrivilegeSpec("ANONYMOUS_RANK", "Anonymous Rank", 5, "🎭", "Mask your identity as Mysterious VIP on public leaderboards.", isToggleable = true),
    VipPrivilegeSpec("STORE_DISCOUNT", "Store Discount", 5, "🏷️", "Save up to 20% on eligible decoration store purchases based on VIP tier."),
    VipPrivilegeSpec("ANTI_KICK", "Anti-Kick", 5, "🛡️", "Protect yourself from non-owner kicks inside participating voice rooms.", isToggleable = true),
    VipPrivilegeSpec("ANTI_FOLLOW", "Anti-Follow", 5, "🔒", "Prevent strangers from following your room status without approval.", isToggleable = true),
    VipPrivilegeSpec("ANTI_MUTE", "Anti-Mute", 6, "🎙️", "Shield your active mic seat against unauthorized moderator mutes.", isToggleable = true),
    VipPrivilegeSpec("MIC_PROTECT", "Mic Protect", 6, "👑", "Lock your occupied voice seat so others cannot displace you.", isToggleable = true),
    VipPrivilegeSpec("DAILY_COINS", "Daily Coins", 1, "🪙", "Claim free bonus coins once every 24 hours scaled to your VIP tier.")
  )

  fun dailyCoinsForLevel(vipLevel: Int): Long = when (vipLevel) {
    1 -> 1_000L
    2 -> 2_500L
    3 -> 5_000L
    4 -> 10_000L
    5 -> 20_000L
    6 -> 40_000L
    7 -> 100_000L
    else -> 0L
  }

  fun storeDiscountPercentForLevel(vipLevel: Int): Int = when {
    vipLevel >= 7 -> 20
    vipLevel == 6 -> 15
    vipLevel == 5 -> 10
    else -> 0
  }
}

data class UserVipExtras(
  val equippedBadgeId: String = "",
  val equippedHighlightNameId: String = "",
  val equippedTagId: String = "",
  val equippedVoiceWaveId: String = "",
  val equippedRideId: String = "",
  val privilegeToggles: Map<String, Boolean> = emptyMap(),
  val dailyCoinsLastClaimedAt: Long = 0L
) {
  fun equippedIdFor(category: VipOutfitCategory): String = when (category) {
    VipOutfitCategory.BADGE -> equippedBadgeId
    VipOutfitCategory.HIGHLIGHT_NAME -> equippedHighlightNameId
    VipOutfitCategory.TAG -> equippedTagId
    VipOutfitCategory.VOICE_WAVE -> equippedVoiceWaveId
    VipOutfitCategory.RIDE -> equippedRideId
    else -> ""
  }

  fun isPrivilegeEnabled(key: String, activeVipLevel: Int, spec: VipPrivilegeSpec? = null): Boolean {
    val resolved = spec ?: VipPrivilegeCatalog.all.firstOrNull { it.key == key } ?: return false
    if (activeVipLevel < resolved.minVipLevel) return false
    return if (resolved.isToggleable) privilegeToggles[key] ?: false else true
  }

  fun canClaimDailyCoins(activeVipLevel: Int, now: Long = System.currentTimeMillis()): Boolean {
    if (activeVipLevel !in 1..7) return false
    return (now - dailyCoinsLastClaimedAt) >= DAILY_CLAIM_INTERVAL_MS
  }

  fun nextDailyClaimRemainingMs(now: Long = System.currentTimeMillis()): Long {
    val elapsed = now - dailyCoinsLastClaimedAt
    return (DAILY_CLAIM_INTERVAL_MS - elapsed).coerceAtLeast(0L)
  }

  companion object {
    const val DAILY_CLAIM_INTERVAL_MS = 86_400_000L
  }
}

data class VipCustomItemConfig(
  val itemId: String = "vip_custom_${UUID.randomUUID().toString().take(8)}",
  val name: String,
  val category: String = VipOutfitCategory.AVATAR_FRAME.itemCategory,
  val vipLevel: Int = 1,
  val mediaUrl: String = "",
  val audioUrl: String = "",
  val description: String = "",
  val isPermanent: Boolean = false,
  val durationDays: Int = 30,
  val priceCoins: Long = 0L,
  val isAvailable: Boolean = true,
  val isGiftable: Boolean = true,
  val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Lightweight, zero-migration persistence store for the 5 extended VIP decoration slots,
 * privilege toggles, 24h daily VIP coin claim timestamps, and Official Admin custom VIP items.
 * Persisted locally via SharedPreferences and mirrored to Firestore when authenticated.
 */
class VipEntitlementRepository(context: Context? = null) {
  private val prefs: SharedPreferences? =
    context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  private val stateFlow = MutableStateFlow<Map<String, UserVipExtras>>(emptyMap())
  private val customItemsFlow = MutableStateFlow<List<VipCustomItemConfig>>(loadCustomItemsFromPrefs())

  fun observeCustomItems(): Flow<List<VipCustomItemConfig>> = customItemsFlow

  fun getCustomItems(): List<VipCustomItemConfig> = customItemsFlow.value

  fun saveCustomItem(item: VipCustomItemConfig) {
    val sanitized = item.copy(
      name = item.name.trim().ifBlank { "VIP Custom Item" },
      vipLevel = item.vipLevel.coerceIn(1, 7),
      durationDays = item.durationDays.coerceAtLeast(1),
      priceCoins = item.priceCoins.coerceAtLeast(0L),
      updatedAt = System.currentTimeMillis()
    )
    val updated = customItemsFlow.value.filterNot { it.itemId == sanitized.itemId } + sanitized
    customItemsFlow.value = updated.sortedWith(compareBy<VipCustomItemConfig> { it.vipLevel }.thenBy { it.name })
    saveCustomItemsToPrefs(customItemsFlow.value)
    mirrorCustomItemToFirestore(sanitized)
  }

  fun deleteCustomItem(itemId: String) {
    val updated = customItemsFlow.value.filterNot { it.itemId == itemId }
    customItemsFlow.value = updated
    saveCustomItemsToPrefs(updated)
    runCatching {
      FirebaseFirestore.getInstance()
        .collection("vip_custom_items")
        .document(itemId)
        .delete()
    }
  }

  fun syncVipInventoryItemToCloud(item: com.example.data.model.VipInventoryEntity) {
    runCatching {
      val authUid = FirebaseAuth.getInstance().currentUser?.uid ?: return
      if (authUid != item.userId) return
      val payload = mapOf(
        "userId" to item.userId,
        "itemId" to item.itemId,
        "vipLevel" to item.vipLevel,
        "itemName" to item.itemName,
        "itemCategory" to item.itemCategory,
        "previewEmoji" to item.previewEmoji,
        "isEquipped" to item.isEquipped,
        "unlockedAt" to item.unlockedAt,
        "expiresAt" to item.expiresAt
      )
      FirebaseFirestore.getInstance()
        .collection("users")
        .document(item.userId)
        .collection("vip_inventory")
        .document(item.itemId)
        .set(payload, SetOptions.merge())
    }
  }

  fun observeExtras(userId: String): Flow<UserVipExtras> {
    ensureLoaded(userId)
    return stateFlow.map { it[userId] ?: UserVipExtras() }
  }

  fun getExtras(userId: String): UserVipExtras {
    if (userId.isBlank()) return UserVipExtras()
    ensureLoaded(userId)
    return stateFlow.value[userId] ?: UserVipExtras()
  }

  fun setEquippedExtraSlot(userId: String, category: VipOutfitCategory, itemId: String) {
    if (userId.isBlank()) return
    val current = getExtras(userId)
    val updated = when (category) {
      VipOutfitCategory.BADGE -> current.copy(equippedBadgeId = itemId)
      VipOutfitCategory.HIGHLIGHT_NAME -> current.copy(equippedHighlightNameId = itemId)
      VipOutfitCategory.TAG -> current.copy(equippedTagId = itemId)
      VipOutfitCategory.VOICE_WAVE -> current.copy(equippedVoiceWaveId = itemId)
      VipOutfitCategory.RIDE -> current.copy(equippedRideId = itemId)
      else -> return
    }
    saveAndPublish(userId, updated)
  }

  fun clearVipEquippedSlots(userId: String) {
    if (userId.isBlank()) return
    val current = getExtras(userId)
    val updated = current.copy(
      equippedBadgeId = current.equippedBadgeId.takeUnless { it.startsWith("vip_") }.orEmpty(),
      equippedHighlightNameId = current.equippedHighlightNameId.takeUnless { it.startsWith("vip_") }.orEmpty(),
      equippedTagId = current.equippedTagId.takeUnless { it.startsWith("vip_") }.orEmpty(),
      equippedVoiceWaveId = current.equippedVoiceWaveId.takeUnless { it.startsWith("vip_") }.orEmpty(),
      equippedRideId = current.equippedRideId.takeUnless { it.startsWith("vip_") }.orEmpty()
    )
    saveAndPublish(userId, updated)
  }

  fun setPrivilegeToggle(userId: String, privilegeKey: String, enabled: Boolean, activeVipLevel: Int): Result<Unit> {
    if (userId.isBlank()) return Result.failure(IllegalStateException("Please sign in first"))
    val spec = VipPrivilegeCatalog.all.firstOrNull { it.key == privilegeKey }
      ?: return Result.failure(IllegalArgumentException("Unknown VIP privilege"))
    if (!spec.isToggleable) {
      return Result.failure(IllegalStateException("${spec.title} is always active for VIP ${spec.minVipLevel}+"))
    }
    if (activeVipLevel < spec.minVipLevel) {
      return Result.failure(IllegalStateException("Upgrade to VIP ${spec.minVipLevel} to unlock ${spec.title}"))
    }
    val current = getExtras(userId)
    val toggles = current.privilegeToggles.toMutableMap().apply { put(privilegeKey, enabled) }
    saveAndPublish(userId, current.copy(privilegeToggles = toggles))
    return Result.success(Unit)
  }

  suspend fun claimDailyVipCoins(
    database: LivoDatabase,
    userId: String,
    activeVipLevel: Int,
    cloudWriters: LivoCloudWriters? = null,
    now: Long = System.currentTimeMillis()
  ): Result<Long> = withContext(Dispatchers.IO) {
    if (userId.isBlank()) return@withContext Result.failure(IllegalStateException("Please sign in first"))
    if (activeVipLevel !in 1..7) {
      return@withContext Result.failure(IllegalStateException("Active VIP membership required to claim Daily Coins"))
    }
    val extras = getExtras(userId)
    if (!extras.canClaimDailyCoins(activeVipLevel, now)) {
      val hoursLeft = ((extras.nextDailyClaimRemainingMs(now) + 3_599_999L) / 3_600_000L).coerceAtLeast(1L)
      return@withContext Result.failure(IllegalStateException("Daily Coins already claimed. Try again in ${hoursLeft}h."))
    }

    val reward = VipPrivilegeCatalog.dailyCoinsForLevel(activeVipLevel)
    if (reward <= 0L) {
      return@withContext Result.failure(IllegalStateException("Daily Coins reward unavailable"))
    }

    val wallet = database.walletDao().getWallet(userId) ?: CoinWalletEntity(userId = userId)
    val newBalance = wallet.balance + reward
    val updatedWallet = wallet.copy(
      balance = newBalance,
      updatedAt = now
    )
    database.walletDao().insertOrUpdateWallet(updatedWallet)
    val tx = CoinTransactionEntity(
      transactionId = "TX-VIPDAY-${UUID.randomUUID().toString().take(10).uppercase()}",
      userId = userId,
      amount = reward,
      balanceBefore = wallet.balance,
      balanceAfter = newBalance,
      type = "VIP_DAILY_COINS",
      referenceId = "vip_daily_lvl_$activeVipLevel",
      description = "VIP $activeVipLevel Daily Bonus Coins",
      timestamp = now
    )
    database.walletDao().insertTransaction(tx)
    saveAndPublish(userId, extras.copy(dailyCoinsLastClaimedAt = now))
    runCatching {
      cloudWriters?.syncWallet(updatedWallet)
      cloudWriters?.syncCoinTransaction(tx)
    }
    Result.success(reward)
  }

  private fun ensureLoaded(userId: String) {
    if (userId.isBlank() || stateFlow.value.containsKey(userId)) return
    val raw = prefs?.getString(keyFor(userId), null)
    val parsed = if (raw.isNullOrBlank()) UserVipExtras() else parseJson(raw)
    stateFlow.value = stateFlow.value + (userId to parsed)
  }

  private fun saveAndPublish(userId: String, extras: UserVipExtras) {
    stateFlow.value = stateFlow.value + (userId to extras)
    val json = toJson(extras)
    prefs?.edit()?.putString(keyFor(userId), json)?.apply()
    mirrorToFirestoreBestEffort(userId, extras)
  }

  private fun mirrorToFirestoreBestEffort(userId: String, extras: UserVipExtras) {
    runCatching {
      val authUid = FirebaseAuth.getInstance().currentUser?.uid ?: return
      if (authUid != userId) return
      val payload = mapOf(
        "equippedBadgeId" to extras.equippedBadgeId.take(80),
        "equippedHighlightNameId" to extras.equippedHighlightNameId.take(80),
        "equippedTagId" to extras.equippedTagId.take(80),
        "equippedVoiceWaveId" to extras.equippedVoiceWaveId.take(80),
        "equippedRideId" to extras.equippedRideId.take(80),
        "vipPrivilegeToggles" to extras.privilegeToggles,
        "vipDailyCoinsLastClaimedAt" to extras.dailyCoinsLastClaimedAt
      )
      FirebaseFirestore.getInstance()
        .collection("users")
        .document(userId)
        .set(payload, SetOptions.merge())
    }
  }

  private fun keyFor(userId: String) = "vip_extras_$userId"

  private fun toJson(extras: UserVipExtras): String {
    val obj = JSONObject()
    obj.put("equippedBadgeId", extras.equippedBadgeId)
    obj.put("equippedHighlightNameId", extras.equippedHighlightNameId)
    obj.put("equippedTagId", extras.equippedTagId)
    obj.put("equippedVoiceWaveId", extras.equippedVoiceWaveId)
    obj.put("equippedRideId", extras.equippedRideId)
    obj.put("dailyCoinsLastClaimedAt", extras.dailyCoinsLastClaimedAt)
    val togglesObj = JSONObject()
    extras.privilegeToggles.forEach { (k, v) -> togglesObj.put(k, v) }
    obj.put("privilegeToggles", togglesObj)
    return obj.toString()
  }

  private fun parseJson(raw: String): UserVipExtras = runCatching {
    val obj = JSONObject(raw)
    val togglesObj = obj.optJSONObject("privilegeToggles")
    val toggles = mutableMapOf<String, Boolean>()
    if (togglesObj != null) {
      val keys = togglesObj.keys()
      while (keys.hasNext()) {
        val k = keys.next()
        toggles[k] = togglesObj.optBoolean(k, false)
      }
    }
    UserVipExtras(
      equippedBadgeId = obj.optString("equippedBadgeId", ""),
      equippedHighlightNameId = obj.optString("equippedHighlightNameId", ""),
      equippedTagId = obj.optString("equippedTagId", ""),
      equippedVoiceWaveId = obj.optString("equippedVoiceWaveId", ""),
      equippedRideId = obj.optString("equippedRideId", ""),
      privilegeToggles = toggles,
      dailyCoinsLastClaimedAt = obj.optLong("dailyCoinsLastClaimedAt", 0L)
    )
  }.getOrDefault(UserVipExtras())

  private fun mirrorCustomItemToFirestore(item: VipCustomItemConfig) {
    runCatching {
      FirebaseAuth.getInstance().currentUser ?: return
      val payload = mapOf(
        "itemId" to item.itemId,
        "name" to item.name,
        "category" to item.category,
        "vipLevel" to item.vipLevel,
        "mediaUrl" to item.mediaUrl,
        "audioUrl" to item.audioUrl,
        "description" to item.description,
        "isPermanent" to item.isPermanent,
        "durationDays" to item.durationDays,
        "priceCoins" to item.priceCoins,
        "isAvailable" to item.isAvailable,
        "isGiftable" to item.isGiftable,
        "updatedAt" to item.updatedAt
      )
      FirebaseFirestore.getInstance()
        .collection("vip_custom_items")
        .document(item.itemId)
        .set(payload, SetOptions.merge())
    }
  }

  private fun saveCustomItemsToPrefs(items: List<VipCustomItemConfig>) {
    val arr = JSONArray()
    items.forEach { item ->
      arr.put(
        JSONObject().apply {
          put("itemId", item.itemId)
          put("name", item.name)
          put("category", item.category)
          put("vipLevel", item.vipLevel)
          put("mediaUrl", item.mediaUrl)
          put("audioUrl", item.audioUrl)
          put("description", item.description)
          put("isPermanent", item.isPermanent)
          put("durationDays", item.durationDays)
          put("priceCoins", item.priceCoins)
          put("isAvailable", item.isAvailable)
          put("isGiftable", item.isGiftable)
          put("updatedAt", item.updatedAt)
        }
      )
    }
    prefs?.edit()?.putString(KEY_CUSTOM_ITEMS, arr.toString())?.apply()
  }

  private fun loadCustomItemsFromPrefs(): List<VipCustomItemConfig> = runCatching {
    val raw = prefs?.getString(KEY_CUSTOM_ITEMS, null) ?: return emptyList()
    val arr = JSONArray(raw)
    buildList {
      for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        add(
          VipCustomItemConfig(
            itemId = o.optString("itemId"),
            name = o.optString("name"),
            category = o.optString("category", VipOutfitCategory.AVATAR_FRAME.itemCategory),
            vipLevel = o.optInt("vipLevel", 1),
            mediaUrl = o.optString("mediaUrl", ""),
            audioUrl = o.optString("audioUrl", ""),
            description = o.optString("description", ""),
            isPermanent = o.optBoolean("isPermanent", false),
            durationDays = o.optInt("durationDays", 30),
            priceCoins = o.optLong("priceCoins", 0L),
            isAvailable = o.optBoolean("isAvailable", true),
            isGiftable = o.optBoolean("isGiftable", true),
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
          )
        )
      }
    }
  }.getOrDefault(emptyList())

  companion object {
    private const val PREFS_NAME = "milo_vip_entitlements"
    private const val KEY_CUSTOM_ITEMS = "vip_custom_items_v1"
    const val PERMANENT_EXPIRES_AT = Long.MAX_VALUE
  }
}
