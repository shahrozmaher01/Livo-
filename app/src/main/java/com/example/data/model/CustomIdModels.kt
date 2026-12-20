package com.example.data.model

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.ceil

/**
 * Shared validation, role-range helpers, and Firestore DTOs for the
 * Livo Custom ID Management System (Spark-plan compatible, 1-8 digits, leading zeros preserved).
 */
object LivoCustomIdRules {
  val ID_REGEX = Regex("^[0-9]{1,8}$")
  const val MAX_HISTORY_ENTRIES = 25

  fun isValidFormat(raw: String): Boolean = ID_REGEX.matches(raw)

  /**
   * Returns the inclusive (minDigits, maxDigits) range allowed for a given server-side role,
   * or null if the role cannot assign custom IDs.
   */
  fun allowedDigitRange(roleName: String): IntRange? = when (roleName.uppercase()) {
    "OFFICIAL" -> 1..3
    "MANAGER" -> 4..5
    "SUPER_ADMIN" -> 6..8
    else -> null
  }

  fun allowedRangeLabel(roleName: String): String = when (roleName.uppercase()) {
    "OFFICIAL" -> "1–3 digits"
    "MANAGER" -> "4–5 digits"
    "SUPER_ADMIN" -> "6–8 digits"
    else -> "Not allowed"
  }

  fun isAllowedForRole(livoId: String, roleName: String): Boolean {
    if (!isValidFormat(livoId)) return false
    val range = allowedDigitRange(roleName) ?: return false
    return livoId.length in range
  }

  fun remainingDaysCount(expiresAtMillis: Long?, nowMillis: Long = System.currentTimeMillis()): Int? {
    if (expiresAtMillis == null || expiresAtMillis <= 0L) return null
    val diff = expiresAtMillis - nowMillis
    if (diff <= 0L) return 0
    return ceil(diff / 86_400_000.0).toInt().coerceAtLeast(1)
  }

  fun remainingDaysLabel(expiresAtMillis: Long?, nowMillis: Long = System.currentTimeMillis()): String {
    if (expiresAtMillis == null || expiresAtMillis <= 0L) return ""
    val diff = expiresAtMillis - nowMillis
    if (diff <= 0L) return "Expired"
    val days = diff / 86_400_000L
    val hours = (diff % 86_400_000L) / 3_600_000L
    return when {
      days >= 1L -> "${days}d ${hours}h left"
      hours >= 1L -> "${hours}h left"
      else -> "<1h left"
    }
  }
}

/**
 * Keeps exact string representations of custom/temporary Livo IDs (preserving leading zeros)
 * mirrored from Firestore snapshots so existing Room-backed UI screens render exact digits
 * without modifying the legacy Long column schema.
 */
object LivoCustomIdDisplayCache {
  data class DisplayEntry(
    val currentId: String,
    val permanentId: String = "",
    val tempId: String = "",
    val tempExpiresAtMillis: Long? = null
  )

  private val _entries = MutableStateFlow<Map<String, DisplayEntry>>(emptyMap())
  val entries: StateFlow<Map<String, DisplayEntry>> = _entries.asStateFlow()

  fun put(
    uid: String,
    currentId: String,
    permanentId: String = "",
    tempId: String = "",
    tempExpiresAtMillis: Long? = null
  ) {
    if (uid.isBlank() || currentId.isBlank()) return
    _entries.value = _entries.value + (
      uid to DisplayEntry(
        currentId = currentId,
        permanentId = permanentId,
        tempId = tempId,
        tempExpiresAtMillis = tempExpiresAtMillis
      )
    )
  }

  fun get(uid: String?): DisplayEntry? = if (uid.isNullOrBlank()) null else _entries.value[uid]

  fun displayId(uid: String?, fallbackNumericId: Long?): String {
    val cached = get(uid)?.currentId
    if (!cached.isNullOrBlank()) return cached
    return fallbackNumericId?.takeIf { it > 0L }?.toString().orEmpty()
  }

  fun clear() {
    _entries.value = emptyMap()
  }
}

data class LivoIdRegistryRecord(
  val livoId: String = "",
  val ownerUid: String = "",
  val assignedByUid: String = "",
  val assignedByRole: String = "",
  val assignedAtMillis: Long = 0L,
  val status: String = "active", // active | reserved | temp_active | temp_expired
  val previousId: String = "",
  val isTemporary: Boolean = false,
  val expiresAtMillis: Long? = null
)

data class LivoIdHistoryEntry(
  val livoId: String = "",
  val previousId: String = "",
  val byUid: String = "",
  val byRole: String = "",
  val atMillis: Long = 0L,
  val isTemporary: Boolean = false,
  val expiresAtMillis: Long? = null,
  val action: String = "ASSIGN"
)

data class CustomIdUserProfile(
  val uid: String = "",
  val username: String = "",
  val avatarUrl: String = "",
  val role: String = "USER",
  val livoId: String = "",
  val permanentLivoId: String = "",
  val tempLivoId: String = "",
  val tempExpiresAtMillis: Long? = null,
  val livoIdUpdatedAtMillis: Long = 0L,
  val livoIdAssignedBy: String = "",
  val history: List<LivoIdHistoryEntry> = emptyList()
)

data class LivoIdAuditRecord(
  val id: String = "",
  val action: String = "",
  val livoId: String = "",
  val targetUid: String = "",
  val byUid: String = "",
  val byRole: String = "",
  val atMillis: Long = 0L,
  val details: String = ""
)

data class FlaggedDuplicateRecord(
  val id: String = "",
  val livoId: String = "",
  val ownerUids: List<String> = emptyList(),
  val status: String = "OPEN", // OPEN | RESOLVED
  val detectedAtMillis: Long = 0L,
  val resolvedByUid: String = "",
  val notes: String = ""
)

sealed class CustomIdAvailability {
  data object Empty : CustomIdAvailability()
  data object InvalidFormat : CustomIdAvailability()
  data class NotAllowedForRole(val allowedLabel: String) : CustomIdAvailability()
  data class AlreadyTaken(val status: String, val ownerUid: String) : CustomIdAvailability()
  data object Available : CustomIdAvailability()
}

data class CustomIdMigrationReport(
  val scannedUsers: Int = 0,
  val registryCreated: Int = 0,
  val alreadyRegistered: Int = 0,
  val duplicatesFlagged: Int = 0
)

data class CustomIdActionResult(
  val newLivoId: String,
  val previousId: String,
  val isTemporary: Boolean,
  val expiresAtMillis: Long?
)
