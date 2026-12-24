package com.example.data.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Single source of truth enforcing the strict 30-day maximum panel duration limit
 * for Manager, Assistant Official, Super Admin, and BD (and all other non-Official roles).
 *
 * Only the Main Official (UserRole.OFFICIAL / PanelType.OFFICIAL / Super Official Admin)
 * retains full authority to authorize exceptions or assign Permanent (-1) access.
 */
object PanelDurationPolicy {
  const val MAX_RESTRICTED_DAYS = 30
  const val DAY_MILLIS = 86_400_000L

  val RESTRICTED_DURATION_OPTIONS: List<Pair<Int, String>> = listOf(
    1 to "1 Day",
    3 to "3 Days",
    7 to "7 Days",
    15 to "15 Days",
    30 to "30 Days"
  )

  val OFFICIAL_DURATION_OPTIONS: List<Pair<Int, String>> = listOf(
    1 to "1 Day",
    3 to "3 Days",
    7 to "7 Days",
    15 to "15 Days",
    30 to "30 Days",
    90 to "90 Days",
    180 to "180 Days",
    365 to "365 Days",
    -1 to "Permanent"
  )

  val RESTRICTED_PANEL_TYPES: Set<PanelType> = setOf(
    PanelType.MANAGER,
    PanelType.ASSISTANT_OFFICIAL,
    PanelType.SUPER_ADMIN,
    PanelType.BD,
    PanelType.BD_LEADER
  )

  val RESTRICTED_ROLES: Set<UserRole> = setOf(
    UserRole.MANAGER,
    UserRole.ASSISTANT_OFFICIAL,
    UserRole.SUPER_ADMIN,
    UserRole.BD
  )

  fun isOfficialAuthority(actor: UserEntity?, actorPanel: EnterprisePanelEntity? = null): Boolean {
    if (actor == null) return false
    if (actor.isSuperOfficialAdmin() || actor.role == UserRole.OFFICIAL) return true
    return actorPanel?.panelType == PanelType.OFFICIAL.name && actor.role == UserRole.OFFICIAL
  }

  fun isRestrictedSender(actor: UserEntity?, actorPanel: EnterprisePanelEntity? = null): Boolean {
    return !isOfficialAuthority(actor, actorPanel)
  }

  fun allowedDurationOptions(isOfficialOwner: Boolean): List<Pair<Int, String>> {
    return if (isOfficialOwner) OFFICIAL_DURATION_OPTIONS else RESTRICTED_DURATION_OPTIONS
  }

  fun validateDuration(
    actor: UserEntity?,
    actorPanel: EnterprisePanelEntity? = null,
    durationDays: Int
  ): Result<Int> {
    if (isOfficialAuthority(actor, actorPanel)) {
      return if (durationDays == -1 || durationDays > 0) {
        Result.success(durationDays)
      } else {
        Result.failure(IllegalArgumentException("Duration must be positive days or -1 for Permanent."))
      }
    }
    if (durationDays <= 0) {
      return Result.failure(
        SecurityException("Restricted role policy: Permanent panel access can only be assigned by the Main Official Panel.")
      )
    }
    if (durationDays > MAX_RESTRICTED_DAYS) {
      return Result.failure(
        SecurityException("Restricted role policy: Maximum allowed duration is $MAX_RESTRICTED_DAYS days (requested $durationDays days).")
      )
    }
    return Result.success(durationDays)
  }

  fun validateExtension(
    actor: UserEntity?,
    actorPanel: EnterprisePanelEntity? = null,
    existingExpiresAt: Long,
    additionalDays: Int,
    nowMillis: Long = System.currentTimeMillis()
  ): Result<Long> {
    if (additionalDays <= 0) {
      return Result.failure(IllegalArgumentException("Extension days must be greater than 0."))
    }
    val base = if (existingExpiresAt > nowMillis) existingExpiresAt else nowMillis
    val newExpiry = base + additionalDays.toLong() * DAY_MILLIS

    if (isOfficialAuthority(actor, actorPanel)) {
      return Result.success(newExpiry)
    }
    if (existingExpiresAt <= 0L) {
      return Result.failure(
        SecurityException("Restricted role policy: Cannot modify a Permanent panel assignment.")
      )
    }
    val maxAllowedExpiry = nowMillis + MAX_RESTRICTED_DAYS.toLong() * DAY_MILLIS
    if (newExpiry > maxAllowedExpiry) {
      return Result.failure(
        SecurityException("Restricted role policy: Cannot extend panel validity beyond $MAX_RESTRICTED_DAYS days from today.")
      )
    }
    return Result.success(newExpiry)
  }

  fun computeExpiryMillis(startMillis: Long, durationDays: Int): Long {
    return if (durationDays > 0) startMillis + durationDays.toLong() * DAY_MILLIS else -1L
  }

  fun formatDate(millis: Long): String {
    if (millis <= 0L) return "Permanent"
    return SimpleDateFormat("MMM dd, yyyy", Locale.US).format(Date(millis))
  }

  fun formatDurationLabel(durationDays: Int): String {
    return when {
      durationDays <= 0 -> "Permanent"
      durationDays == 1 -> "1 Day"
      else -> "$durationDays Days"
    }
  }
}
