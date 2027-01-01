package com.example.data.repository

import android.content.Context
import android.os.Build
import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.remote.cloud.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.ConcurrentHashMap

/**
 * Centralized Enterprise Management Engine for the 12-Level LIVO Hierarchy.
 * Enforces RBAC permissions, parent ceilings, department isolation, ledger atomicity,
 * anti-abuse commission evaluation, 13-type workflow requests, and 14-type reporting.
 */
class EnterpriseManagementEngine(
  private val context: Context,
  private val database: LivoDatabase,
  private val getCurrentUser: () -> UserEntity?,
  private val onUserMutated: suspend (String) -> Unit,
  private val cloudWriters: () -> LivoCloudWriters? = { null }
) {
  private val enterpriseDao = database.enterpriseDao()
  private val upgradeDao = database.enterpriseUpgradeDao()
  private val socialDao = database.socialDao()
  private val userDao = database.userDao()
  private val walletDao = database.walletDao()

  // Simple in-memory rate-limiter for sensitive administrative operations
  private val lastSensitiveActionTimestamps = ConcurrentHashMap<String, Long>()

  private fun checkSensitiveRateLimit(actorId: String, actionKey: String, cooldownMs: Long = 800L): Result<Unit> {
    val composite = "$actorId:$actionKey"
    val now = System.currentTimeMillis()
    val prev = lastSensitiveActionTimestamps[composite] ?: 0L
    if (now - prev < cooldownMs) {
      return Result.failure(IllegalStateException("Rate limit triggered. Please wait a moment before repeating $actionKey."))
    }
    lastSensitiveActionTimestamps[composite] = now
    return Result.success(Unit)
  }

  // ==========================================================================
  // Observable Streams
  // ==========================================================================
  fun observeAllPanels(): Flow<List<EnterprisePanelEntity>> = enterpriseDao.observeAllPanels()
  fun observePanelsForUser(userId: String): Flow<List<EnterprisePanelEntity>> = enterpriseDao.observePanelsForUser(userId)
  fun observeDepartments(): Flow<List<DepartmentEntity>> = enterpriseDao.observeDepartments()
  fun observeBdProfiles(): Flow<List<BdProfileEntity>> = enterpriseDao.observeBdProfiles()
  fun observeHostProfiles(): Flow<List<HostProfileEntity>> = enterpriseDao.observeHostProfiles()
  fun observeResellerProfiles(): Flow<List<ResellerProfileEntity>> = enterpriseDao.observeResellerProfiles()
  fun observeFinancialLedger(): Flow<List<FinancialLedgerEntity>> = enterpriseDao.observeLedger()
  fun observeCommissionPlans(): Flow<List<CommissionPlanEntity>> = enterpriseDao.observeCommissionPlans()
  fun observeCommissionRecords(): Flow<List<CommissionRecordEntity>> = enterpriseDao.observeCommissionRecords()
  fun observeWorkflowRequests(): Flow<List<WorkflowRequestEntity>> = enterpriseDao.observeWorkflowRequests()
  fun observeLoginSessions(): Flow<List<LoginSessionEntity>> = enterpriseDao.observeLoginSessions()
  fun observeAnnouncements(): Flow<List<InternalAnnouncementEntity>> = enterpriseDao.observeAnnouncements()
  fun observeAgencyMembers(agencyId: String): Flow<List<AgencyMemberEntity>> = socialDao.observeAgencyMembers(agencyId)
  fun observeIncomingInvitations(userId: String): Flow<List<PanelInvitationEntity>> = upgradeDao.observeInvitationsForTarget(userId)
  fun observeSentInvitations(userId: String): Flow<List<PanelInvitationEntity>> = upgradeDao.observeInvitationsSentBy(userId)
  fun observeAllInvitations(): Flow<List<PanelInvitationEntity>> = upgradeDao.observeAllInvitations()
  fun observeAdminTargets(): Flow<List<AdminTargetEntity>> = upgradeDao.observeAllTargets()
  fun observeTargetsForUser(userId: String): Flow<List<AdminTargetEntity>> = upgradeDao.observeTargetsForUser(userId)
  fun observeReelModerationLogs(): Flow<List<ReelModerationLogEntity>> = upgradeDao.observeReelModerationLogs()
  fun observeAllVipOverrides(): Flow<List<VipCeilingOverrideEntity>> = upgradeDao.observeAllVipOverrides()

  // ==========================================================================
  // Bootstrap & Panel Lifecycle / Expiration
  // ==========================================================================
  suspend fun ensureOwnerPanelBootstrapped(ownerUser: UserEntity) = withContext(Dispatchers.IO) {
    val existing = enterpriseDao.getPanelByUserAndType(ownerUser.id, PanelType.OFFICIAL.name)
    if (existing == null) {
      val ownerPanel = EnterprisePanelEntity(
        panelId = "PNL-L1-OWNER",
        accountId = "ACC-${ownerUser.livoId}",
        userId = ownerUser.id,
        userLivoId = ownerUser.livoId,
        userName = ownerUser.nickname,
        userAvatar = ownerUser.avatarUrl,
        parentPanelId = null,
        parentUserId = null,
        departmentId = "GLOBAL",
        panelType = PanelType.OFFICIAL.name,
        hierarchyLevel = 1,
        permissionsCsv = EnterprisePermission.toCsv(EnterprisePermission.ALL),
        expiresAt = -1L,
        durationDays = -1,
        status = "ACTIVE",
        notes = "Root Official Owner Master Panel",
        createdBy = "SYSTEM"
      )
      enterpriseDao.upsertPanel(ownerPanel)
      cloudWriters()?.syncEnterprisePanel(ownerPanel)
    } else {
      cloudWriters()?.syncEnterprisePanel(existing)
    }
  }

  suspend fun evaluatePanelExpirations(nowMillis: Long = System.currentTimeMillis()): Int = withContext(Dispatchers.IO) {
    val allPanels = enterpriseDao.getAllPanels()
    var expiredCount = 0
    val warningThresholdMs = 72L * 3600_000L

    allPanels.forEach { panel ->
      if (panel.panelType == PanelType.OFFICIAL.name) return@forEach

      if (panel.status == "ACTIVE" && panel.expiresAt > 0L) {
        if (nowMillis >= panel.expiresAt) {
          val updated = panel.copy(status = "EXPIRED")
          enterpriseDao.upsertPanel(updated)
          cloudWriters()?.syncEnterprisePanel(updated)
          expiredCount++

          // Remove expired role permission while keeping user account, profile, and history intact
          val user = userDao.getUserById(panel.userId)
          if (user != null && user.role != UserRole.OFFICIAL && !user.isSuperOfficialAdmin()) {
            val remainingActive = enterpriseDao.getPanelsForUser(panel.userId).filter {
              it.panelId != panel.panelId &&
                it.status == "ACTIVE" &&
                (it.expiresAt <= 0L || it.expiresAt > nowMillis)
            }
            val highestRemainingRole = remainingActive
              .mapNotNull { runCatching { PanelType.valueOf(it.panelType).linkedRole }.getOrNull() }
              .maxByOrNull { it.levelPriority }
              ?: UserRole.USER
            if (highestRemainingRole != user.role && user.role != UserRole.USER) {
              userDao.updateUser(user.copy(role = highestRemainingRole))
              onUserMutated(user.id)
            }
          }

          socialDao.insertNotification(
            NotificationEntity(
              userId = panel.userId,
              title = "Panel Access Expired",
              content = "Your ${panel.panelType} (${panel.panelId}) has expired. Contact your supervisor or submit a Panel Renewal request.",
              type = "ADMIN"
            )
          )
          recordAudit(
            actorId = "SYSTEM",
            actorName = "LifecycleScheduler",
            actorRole = "SYSTEM",
            action = "PANEL_AUTO_EXPIRED",
            targetType = "ENTERPRISE_PANEL",
            targetId = panel.panelId,
            relatedAccountId = panel.accountId,
            previousValue = "ACTIVE",
            newValue = "EXPIRED",
            reason = "Validity duration reached",
            details = "Auto-expired ${panel.panelType} for ${panel.userName} (MILO ID: ${panel.userLivoId}). Historical record preserved."
          )
        } else if (!panel.expiryWarningSent && (panel.expiresAt - nowMillis) <= warningThresholdMs) {
          enterpriseDao.upsertPanel(panel.copy(expiryWarningSent = true))
          val hoursLeft = ((panel.expiresAt - nowMillis) / 3600_000L).coerceAtLeast(1L)
          socialDao.insertNotification(
            NotificationEntity(
              userId = panel.userId,
              title = "Panel Expiring Soon",
              content = "Your ${panel.panelType} (${panel.panelId}) expires in ~$hoursLeft hours. Submit a renewal request if needed.",
              type = "ADMIN"
            )
          )
        }
      }
    }

    // Also auto-expire agencies with fixed validity
    val agencies = enterpriseDao.getAllAgenciesSnapshot()
    agencies.forEach { agency ->
      if (agency.status == "ACTIVE" && agency.expiresAt > 0L && nowMillis >= agency.expiresAt) {
        socialDao.updateAgency(agency.copy(status = "EXPIRED"))
        recordAudit(
          actorId = "SYSTEM",
          actorName = "LifecycleScheduler",
          actorRole = "SYSTEM",
          action = "AGENCY_AUTO_EXPIRED",
          targetType = "AGENCY",
          targetId = agency.id,
          previousValue = "ACTIVE",
          newValue = "EXPIRED",
          reason = "Agency validity expired",
          details = "Agency ${agency.name} (${agency.agencyCode}) marked EXPIRED"
        )
      }
    }
    expiredCount
  }

  // ==========================================================================
  // Authorization & RBAC Verification (Backend-Enforced)
  // ==========================================================================
  suspend fun getActiveAuthorizedPanels(user: UserEntity): List<EnterprisePanelEntity> {
    val now = System.currentTimeMillis()
    val stored = enterpriseDao.getPanelsForUser(user.id).filter {
      it.status == "ACTIVE" && (it.expiresAt <= 0L || it.expiresAt > now)
    }
    if (user.role == UserRole.OFFICIAL && stored.none { it.panelType == PanelType.OFFICIAL.name }) {
      ensureOwnerPanelBootstrapped(user)
      return enterpriseDao.getPanelsForUser(user.id).filter { it.status == "ACTIVE" }
    }
    return stored
  }

  suspend fun hasPermission(
    actor: UserEntity,
    permission: EnterprisePermission,
    targetPanelType: PanelType? = null
  ): Boolean {
    if (actor.role == UserRole.OFFICIAL) return true
    val activePanels = getActiveAuthorizedPanels(actor)
    if (activePanels.isEmpty()) return false
    return activePanels.any { panel ->
      val perms = EnterprisePermission.fromCsv(panel.permissionsCsv)
      val typeMatches = targetPanelType == null || panel.panelType == targetPanelType.name || panel.hierarchyLevel <= targetPanelType.hierarchyLevel
      typeMatches && perms.contains(permission)
    }
  }

  private suspend fun requireActorAndPermission(
    permission: EnterprisePermission,
    minimumLevelAllowed: Int = 12
  ): Result<Pair<UserEntity, EnterprisePanelEntity>> {
    evaluatePanelExpirations()
    val actor = getCurrentUser()
      ?: return Result.failure(IllegalStateException("Authentication required."))
    if (actor.isBanned) {
      return Result.failure(IllegalStateException("Account is suspended/banned."))
    }

    val activePanels = getActiveAuthorizedPanels(actor)
    if (actor.role == UserRole.OFFICIAL) {
      val ownerPanel = activePanels.firstOrNull { it.panelType == PanelType.OFFICIAL.name }
        ?: EnterprisePanelEntity(
          panelId = "PNL-L1-OWNER",
          accountId = "ACC-${actor.livoId}",
          userId = actor.id,
          userLivoId = actor.livoId,
          userName = actor.nickname,
          panelType = PanelType.OFFICIAL.name,
          hierarchyLevel = 1,
          permissionsCsv = EnterprisePermission.toCsv(EnterprisePermission.ALL)
        )
      return Result.success(actor to ownerPanel)
    }

    val matchingPanel = activePanels
      .filter { it.hierarchyLevel <= minimumLevelAllowed }
      .firstOrNull { EnterprisePermission.fromCsv(it.permissionsCsv).contains(permission) }
      ?: return Result.failure(IllegalStateException("Access denied. Missing ${permission.displayName} permission or active panel expired."))

    return Result.success(actor to matchingPanel)
  }

  fun validateChildPermissionsAgainstParent(
    parentPermissions: Set<EnterprisePermission>,
    requestedChildPermissions: Set<EnterprisePermission>
  ): Result<Set<EnterprisePermission>> {
    val exceeded = requestedChildPermissions - parentPermissions
    if (exceeded.isNotEmpty()) {
      return Result.failure(
        IllegalArgumentException(
          "Permission escalation blocked: parent cannot grant [${exceeded.joinToString { it.displayName }}] which parent does not hold."
        )
      )
    }
    return Result.success(requestedChildPermissions)
  }

  // ==========================================================================
  // 12-Level Panel Creation, Lifecycle, Limits & Permissions
  // ==========================================================================
  suspend fun createOrAssignPanel(
    targetLivoId: Long,
    panelType: PanelType,
    durationDays: Int, // 7, 15, 30, 90, 180, 365, -1 (permanent), or custom positive days
    requestedPermissions: Set<EnterprisePermission>,
    departmentId: String = "GLOBAL",
    maxAccountLimit: Int = 0,
    coinInventoryLimit: Long = 0L,
    notes: String = ""
  ): Result<EnterprisePanelEntity> = withContext(Dispatchers.IO) {
    val (actor, actorPanel) = requireActorAndPermission(EnterprisePermission.CREATE).getOrElse {
      return@withContext Result.failure(it)
    }

    // Cannot create Official Owner or higher/equal panel unless Official Owner (Manager may grant Assistant Official)
    val managerGrantingAssistant =
      actorPanel.panelType == PanelType.MANAGER.name && panelType == PanelType.ASSISTANT_OFFICIAL
    if (actor.role != UserRole.OFFICIAL && !managerGrantingAssistant && panelType.hierarchyLevel <= actorPanel.hierarchyLevel) {
      return@withContext Result.failure(
        IllegalStateException("Hierarchy violation: ${actorPanel.panelType} cannot create equal or higher level ${panelType.displayName}.")
      )
    }

    val targetUser = userDao.getUserByLivoId(targetLivoId)
      ?: return@withContext Result.failure(IllegalArgumentException("Registered user with MILO ID $targetLivoId not found."))

    // Super Official Admin 10001001 protection
    if ((targetUser.isPrimarySuperOfficialId() || targetUser.role == UserRole.OFFICIAL) && !actor.isSuperOfficialAdmin()) {
      return@withContext Result.failure(IllegalStateException("Protected Super Official Admin (ID: $SUPER_OFFICIAL_ADMIN_LIVO_ID) cannot be modified or downgraded."))
    }
    if (targetUser.livoId == SUPER_OFFICIAL_ADMIN_LIVO_ID && panelType != PanelType.OFFICIAL) {
      return@withContext Result.failure(IllegalStateException("Super Official Admin (ID: $SUPER_OFFICIAL_ADMIN_LIVO_ID) cannot be downgraded below Official."))
    }

    // Parent permission ceiling enforcement
    val actorPerms = if (actor.role == UserRole.OFFICIAL) {
      EnterprisePermission.ALL
    } else {
      EnterprisePermission.fromCsv(actorPanel.permissionsCsv)
    }
    val validPerms = validateChildPermissionsAgainstParent(actorPerms, requestedPermissions)
      .getOrElse { return@withContext Result.failure(it) }

    // Enforce maxAccountLimit on parent if configured
    if (actor.role != UserRole.OFFICIAL && actorPanel.maxAccountLimit > 0) {
      val currentChildren = enterpriseDao.getChildPanels(actorPanel.panelId).count { it.status == "ACTIVE" }
      if (currentChildren >= actorPanel.maxAccountLimit) {
        return@withContext Result.failure(
          IllegalStateException("Parent panel account limit (${actorPanel.maxAccountLimit}) reached.")
        )
      }
    }

    // Strict 30-day maximum duration enforcement for Manager, Assistant Official, Super Admin, BD
    val validatedDays = PanelDurationPolicy.validateDuration(actor, actorPanel, durationDays)
      .getOrElse { return@withContext Result.failure(it) }

    val now = System.currentTimeMillis()
    val expiresAt = PanelDurationPolicy.computeExpiryMillis(now, validatedDays)
    val existing = enterpriseDao.getPanelByUserAndType(targetUser.id, panelType.name)

    // Prevent restricted roles from extending an existing active assignment to a longer duration
    if (existing != null && PanelDurationPolicy.isRestrictedSender(actor, actorPanel)) {
      if (existing.status == "ACTIVE" && (existing.expiresAt <= 0L || expiresAt > existing.expiresAt)) {
        return@withContext Result.failure(
          SecurityException("Restricted role policy: Cannot extend or replace an active panel assignment with a longer duration.")
        )
      }
    }

    val panelId = existing?.panelId ?: "PNL-L${panelType.hierarchyLevel}-${UUID.randomUUID().toString().take(8).uppercase()}"
    val accountId = existing?.accountId ?: "ACC-${targetUser.livoId}-L${panelType.hierarchyLevel}"

    // Country-scoped role enforcement: non-Official staff with COUNTRY:<code> scope can only assign/manage users in that country
    val actorCountryScope = actorPanel.departmentId
      .takeIf { it.startsWith("COUNTRY:", ignoreCase = true) }
      ?.substringAfter(":")
      ?.trim()
      ?.uppercase()
      ?.takeIf { it.isNotBlank() }
    if (actor.role != UserRole.OFFICIAL && actorCountryScope != null) {
      if (!targetUser.countryCode.equals(actorCountryScope, ignoreCase = true)) {
        val scopedCountryName = com.example.data.model.RegionCountryCatalog.findCountry(actorCountryScope)?.name ?: actorCountryScope
        return@withContext Result.failure(
          IllegalStateException("Out of scope: You can only assign roles to users in $scopedCountryName ($actorCountryScope).")
        )
      }
    }

    val effectiveDepartment = when {
      actor.role != UserRole.OFFICIAL && actorCountryScope != null -> "COUNTRY:$actorCountryScope"
      actorPanel.panelType == PanelType.MANAGER.name && actorPanel.departmentId != "GLOBAL" -> actorPanel.departmentId
      else -> departmentId.ifBlank { "GLOBAL" }
    }

    val newPanel = EnterprisePanelEntity(
      panelId = panelId,
      accountId = accountId,
      userId = targetUser.id,
      userLivoId = targetUser.livoId,
      userName = targetUser.nickname,
      userAvatar = targetUser.avatarUrl,
      parentPanelId = actorPanel.panelId,
      parentUserId = actor.id,
      departmentId = effectiveDepartment,
      panelType = panelType.name,
      hierarchyLevel = panelType.hierarchyLevel,
      permissionsCsv = EnterprisePermission.toCsv(validPerms),
      createdAt = existing?.createdAt ?: now,
      expiresAt = expiresAt,
      durationDays = validatedDays,
      status = "ACTIVE",
      maxAccountLimit = maxAccountLimit,
      coinInventoryLimit = coinInventoryLimit,
      expiryWarningSent = false,
      notes = notes.trim(),
      createdBy = "${actor.nickname} (${actor.livoId})"
    )
    enterpriseDao.upsertPanel(newPanel)

    // Sync primary role on UserEntity if appropriate (never downgrade Official)
    if (targetUser.role != UserRole.OFFICIAL && panelType.linkedRole.levelPriority > targetUser.role.levelPriority) {
      userDao.updateUser(targetUser.copy(role = panelType.linkedRole))
      onUserMutated(targetUser.id)
    }

    // Auto-create specialized operational profile when assigning BD, Host, or Reseller panels
    when (panelType) {
      PanelType.BD, PanelType.BD_LEADER -> {
        val existingBd = enterpriseDao.getBdByUserId(targetUser.id)
        val bdRecord = if (existingBd == null) {
          BdProfileEntity(
            bdId = "BD-${targetUser.livoId}",
            userId = targetUser.id,
            userLivoId = targetUser.livoId,
            name = targetUser.nickname,
            panelId = panelId,
            isLeader = panelType == PanelType.BD_LEADER,
            assignedAdminUserId = actor.id,
            departmentId = effectiveDepartment,
            status = "ACTIVE"
          )
        } else {
          existingBd.copy(
            panelId = panelId,
            isLeader = panelType == PanelType.BD_LEADER,
            departmentId = effectiveDepartment,
            status = "ACTIVE"
          )
        }
        enterpriseDao.upsertBdProfile(bdRecord)
        cloudWriters()?.syncBdProfile(bdRecord)
      }
      PanelType.COIN_RESELLER, PanelType.SUPER_COIN_RESELLER -> {
        val existingReseller = enterpriseDao.getResellerByUserId(targetUser.id)
        val rslRecord = if (existingReseller == null) {
          ResellerProfileEntity(
            resellerId = "RSL-${targetUser.livoId}",
            userId = targetUser.id,
            userLivoId = targetUser.livoId,
            name = targetUser.nickname,
            panelId = panelId,
            isSuperReseller = panelType == PanelType.SUPER_COIN_RESELLER,
            parentResellerUserId = if (actorPanel.panelType == PanelType.SUPER_COIN_RESELLER.name) actor.id else null,
            assignedAdminUserId = actor.id,
            status = "ACTIVE",
            assignedCoinLimit = coinInventoryLimit,
            avatarUrl = targetUser.photoBase64.ifBlank { targetUser.avatarUrl },
            paymentMethods = "Bank Transfer, USDT, Mobile Wallet"
          )
        } else {
          existingReseller.copy(
            isSuperReseller = panelType == PanelType.SUPER_COIN_RESELLER,
            assignedCoinLimit = coinInventoryLimit,
            status = "ACTIVE",
            avatarUrl = existingReseller.avatarUrl.ifBlank { targetUser.photoBase64.ifBlank { targetUser.avatarUrl } },
            paymentMethods = existingReseller.paymentMethods.ifBlank { "Bank Transfer, USDT, Mobile Wallet" }
          )
        }
        enterpriseDao.upsertResellerProfile(rslRecord)
        cloudWriters()?.syncResellerProfile(rslRecord)
      }
      PanelType.HOSTING -> {
        if (enterpriseDao.getHostByUserId(targetUser.id) == null) {
          enterpriseDao.upsertHostProfile(
            HostProfileEntity(
              hostUserId = targetUser.id,
              hostLivoId = targetUser.livoId,
              hostName = targetUser.nickname,
              panelId = panelId,
              status = "ACTIVE"
            )
          )
        }
      }
      else -> {}
    }

    val notif = NotificationEntity(
      userId = targetUser.id,
      title = "${panelType.displayName} Activated",
      content = "Panel ID: $panelId • Validity: ${PanelDurationPolicy.formatDurationLabel(validatedDays)} • Start: ${PanelDurationPolicy.formatDate(now)} • Expiry: ${PanelDurationPolicy.formatDate(expiresAt)}.",
      type = "ADMIN"
    )
    socialDao.insertNotification(notif)
    cloudWriters()?.syncEnterprisePanel(newPanel)
    cloudWriters()?.syncAdminAccount(newPanel, targetUser, validPerms)
    cloudWriters()?.syncAdminPermission(targetUser.id, targetUser.id, panelType.name, validPerms, actor.id)
    cloudWriters()?.syncNotification(notif)

    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = "CREATE_OR_ASSIGN_PANEL",
      targetType = "ENTERPRISE_PANEL",
      targetId = panelId,
      relatedAccountId = accountId,
      previousValue = existing?.status ?: "NONE",
      newValue = "ACTIVE (${panelType.name}, ${PanelDurationPolicy.formatDurationLabel(validatedDays)}, ${validPerms.size} perms)",
      reason = notes.ifBlank { "Panel distribution" },
      details = "Sender=${actor.id} -> Receiver=${targetUser.id} (MILO ${targetUser.livoId}) | Panel=${panelType.displayName} | Duration=${PanelDurationPolicy.formatDurationLabel(validatedDays)} | Start=${PanelDurationPolicy.formatDate(now)} | Expiry=${PanelDurationPolicy.formatDate(expiresAt)}"
    )

    Result.success(newPanel)
  }

  suspend fun updatePanelStatus(panelId: String, newStatus: String, reason: String): Result<String> = withContext(Dispatchers.IO) {
    val perm = if (newStatus == "ACTIVE") EnterprisePermission.RESTORE else EnterprisePermission.SUSPEND
    val (actor, actorPanel) = requireActorAndPermission(perm).getOrElse { return@withContext Result.failure(it) }
    val panel = enterpriseDao.getPanelById(panelId)
      ?: return@withContext Result.failure(IllegalArgumentException("Panel not found"))

    if ((panel.panelType == PanelType.OFFICIAL.name || panel.userLivoId == SUPER_OFFICIAL_ADMIN_LIVO_ID || panel.userLivoId == LEGACY_OFFICIAL_OWNER_LIVO_ID) && !actor.isSuperOfficialAdmin()) {
      return@withContext Result.failure(IllegalStateException("Protected Super Official Admin panel cannot be suspended or altered."))
    }
    if (panel.userLivoId == SUPER_OFFICIAL_ADMIN_LIVO_ID && newStatus != "ACTIVE") {
      return@withContext Result.failure(IllegalStateException("Super Official Admin (ID: $SUPER_OFFICIAL_ADMIN_LIVO_ID) cannot be suspended."))
    }
    if (actor.role != UserRole.OFFICIAL && panel.hierarchyLevel <= actorPanel.hierarchyLevel) {
      return@withContext Result.failure(IllegalStateException("Cannot modify equal or higher authority panel."))
    }
    if (actorPanel.panelType == PanelType.MANAGER.name && actorPanel.departmentId != "GLOBAL" && panel.departmentId != actorPanel.departmentId) {
      return@withContext Result.failure(IllegalStateException("Department isolation: panel belongs to another department."))
    }

    val prev = panel.status
    val updatedPanel = panel.copy(status = newStatus)
    enterpriseDao.upsertPanel(updatedPanel)
    val notif = NotificationEntity(
      userId = panel.userId,
      title = "Panel Status Updated: $newStatus",
      content = "Your ${panel.panelType} ($panelId) status changed from $prev to $newStatus. Reason: $reason",
      type = "ADMIN"
    )
    socialDao.insertNotification(notif)
    cloudWriters()?.syncEnterprisePanel(updatedPanel)
    userDao.getUserById(panel.userId)?.let { u ->
      cloudWriters()?.syncAdminAccount(updatedPanel, u, EnterprisePermission.fromCsv(updatedPanel.permissionsCsv))
    }
    cloudWriters()?.syncNotification(notif)

    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = "UPDATE_PANEL_STATUS",
      targetType = "ENTERPRISE_PANEL",
      targetId = panelId,
      relatedAccountId = panel.accountId,
      previousValue = prev,
      newValue = newStatus,
      reason = reason,
      details = "Updated panel $panelId status to $newStatus"
    )
    Result.success("Panel $panelId is now $newStatus")
  }

  suspend fun extendPanelExpiry(panelId: String, additionalDays: Int): Result<String> = withContext(Dispatchers.IO) {
    val (actor, actorPanel) = requireActorAndPermission(EnterprisePermission.EDIT).getOrElse {
      return@withContext Result.failure(it)
    }
    if (additionalDays <= 0) return@withContext Result.failure(IllegalArgumentException("Days must be positive"))
    val panel = enterpriseDao.getPanelById(panelId)
      ?: return@withContext Result.failure(IllegalArgumentException("Panel not found"))

    if (actor.role != UserRole.OFFICIAL && panel.hierarchyLevel <= actorPanel.hierarchyLevel) {
      return@withContext Result.failure(IllegalStateException("Cannot extend higher or equal hierarchy panel."))
    }

    val now = System.currentTimeMillis()
    val newExpiry = PanelDurationPolicy.validateExtension(
      actor = actor,
      actorPanel = actorPanel,
      existingExpiresAt = panel.expiresAt,
      additionalDays = additionalDays,
      nowMillis = now
    ).getOrElse { return@withContext Result.failure(it) }

    val updatedDays = if (panel.durationDays > 0) panel.durationDays + additionalDays else additionalDays
    val updatedPanel = panel.copy(
      expiresAt = newExpiry,
      durationDays = updatedDays,
      status = "ACTIVE",
      expiryWarningSent = false
    )
    enterpriseDao.upsertPanel(updatedPanel)
    cloudWriters()?.syncEnterprisePanel(updatedPanel)

    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = "EXTEND_PANEL_EXPIRY",
      targetType = "ENTERPRISE_PANEL",
      targetId = panelId,
      relatedAccountId = panel.accountId,
      previousValue = "${panel.expiresAt}",
      newValue = "$newExpiry",
      reason = "Extended +$additionalDays days",
      details = "Extended ${panel.panelType} ($panelId) by $additionalDays days"
    )
    Result.success("Extended panel validity by $additionalDays days")
  }

  suspend fun updatePanelPermissionsAndLimits(
    panelId: String,
    newPermissions: Set<EnterprisePermission>,
    maxAccountLimit: Int,
    coinInventoryLimit: Long
  ): Result<String> = withContext(Dispatchers.IO) {
    val (actor, actorPanel) = requireActorAndPermission(EnterprisePermission.EDIT).getOrElse {
      return@withContext Result.failure(it)
    }
    val panel = enterpriseDao.getPanelById(panelId)
      ?: return@withContext Result.failure(IllegalArgumentException("Panel not found"))
    if ((panel.panelType == PanelType.OFFICIAL.name || panel.userLivoId == SUPER_OFFICIAL_ADMIN_LIVO_ID || panel.userLivoId == LEGACY_OFFICIAL_OWNER_LIVO_ID) && !actor.isSuperOfficialAdmin()) {
      return@withContext Result.failure(IllegalStateException("Protected Super Official panel permissions cannot be modified."))
    }

    val parentPerms = if (actor.role == UserRole.OFFICIAL) EnterprisePermission.ALL else EnterprisePermission.fromCsv(actorPanel.permissionsCsv)
    val validated = validateChildPermissionsAgainstParent(parentPerms, newPermissions)
      .getOrElse { return@withContext Result.failure(it) }

    val prev = "perms=${panel.permissionsCsv};maxAcct=${panel.maxAccountLimit};coinLim=${panel.coinInventoryLimit}"
    val newCsv = EnterprisePermission.toCsv(validated)
    val updatedPanel = panel.copy(
      permissionsCsv = newCsv,
      maxAccountLimit = maxAccountLimit,
      coinInventoryLimit = coinInventoryLimit
    )
    enterpriseDao.upsertPanel(updatedPanel)
    cloudWriters()?.syncEnterprisePanel(updatedPanel)
    userDao.getUserById(panel.userId)?.let { u ->
      cloudWriters()?.syncAdminAccount(updatedPanel, u, validated)
    }
    cloudWriters()?.syncAdminPermission(panel.userId, panel.userId, panel.panelType, validated, actor.id)

    enterpriseDao.getResellerByUserId(panel.userId)?.let { reseller ->
      enterpriseDao.upsertResellerProfile(reseller.copy(assignedCoinLimit = coinInventoryLimit))
    }

    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = "UPDATE_PANEL_PERMISSIONS_LIMITS",
      targetType = "ENTERPRISE_PANEL",
      targetId = panelId,
      relatedAccountId = panel.accountId,
      previousValue = prev,
      newValue = "perms=$newCsv;maxAcct=$maxAccountLimit;coinLim=$coinInventoryLimit",
      reason = "Owner/Supervisor configuration update",
      details = "Updated permissions & limits for $panelId"
    )
    Result.success("Updated permissions and limits for $panelId")
  }

  suspend fun deletePanel(panelId: String, reason: String): Result<String> = withContext(Dispatchers.IO) {
    val (actor, actorPanel) = requireActorAndPermission(EnterprisePermission.DELETE).getOrElse {
      return@withContext Result.failure(it)
    }
    val panel = enterpriseDao.getPanelById(panelId)
      ?: return@withContext Result.failure(IllegalArgumentException("Panel not found"))
    if (panel.panelType == PanelType.OFFICIAL.name || panel.userLivoId == SUPER_OFFICIAL_ADMIN_LIVO_ID || panel.userLivoId == LEGACY_OFFICIAL_OWNER_LIVO_ID) {
      return@withContext Result.failure(IllegalStateException("Super Official Admin panel cannot be deleted."))
    }
    if (actor.role != UserRole.OFFICIAL && panel.hierarchyLevel <= actorPanel.hierarchyLevel) {
      return@withContext Result.failure(IllegalStateException("Cannot delete equal or higher panel."))
    }

    enterpriseDao.deletePanel(panelId)
    cloudWriters()?.deleteEnterprisePanel(panelId)
    cloudWriters()?.deleteAdminAccount(panel.userId)

    val now = System.currentTimeMillis()
    val roleDao = database.roleBasedAssetDao()
    if (panel.panelType == PanelType.ASSISTANT_OFFICIAL.name) {
      roleDao.getAssistantOfficialAccount(panel.userId)?.let { acc ->
        val revokedAcc = acc.copy(status = "REVOKED", updatedAt = now)
        roleDao.upsertAssistantOfficialAccount(revokedAcc)
        cloudWriters()?.syncAssistantOfficialAccount(revokedAcc)
      }
      roleDao.getActiveAssignment(panel.userId, RoleAssetTarget.ASSISTANT_OFFICIAL.key)?.let { assign ->
        val revokedAssign = assign.copy(status = "REVOKED")
        roleDao.upsertRoleAssignment(revokedAssign)
        cloudWriters()?.syncRoleAssignment(revokedAssign)
      }
    }

    val remainingActive = enterpriseDao.getPanelsForUser(panel.userId).filter {
      it.panelId != panelId && it.status == "ACTIVE" && (it.expiresAt <= 0L || it.expiresAt > now)
    }
    userDao.getUserById(panel.userId)?.let { targetUser ->
      if (!targetUser.isPrimarySuperOfficialId() && targetUser.role != UserRole.OFFICIAL) {
        val nextRole = remainingActive
          .minByOrNull { it.hierarchyLevel }
          ?.let { runCatching { PanelType.valueOf(it.panelType).linkedRole }.getOrNull() }
          ?: UserRole.USER
        if (targetUser.role != nextRole) {
          val updatedUser = targetUser.copy(role = nextRole)
          userDao.updateUser(updatedUser)
          cloudWriters()?.updateUserProfiles(updatedUser)
        }
      }
    }
    onUserMutated(panel.userId)
    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = "DELETE_PANEL",
      targetType = "ENTERPRISE_PANEL",
      targetId = panelId,
      relatedAccountId = panel.accountId,
      previousValue = panel.status,
      newValue = "DELETED",
      reason = reason,
      details = "Deleted ${panel.panelType} ($panelId) from ${panel.userName}"
    )
    Result.success("Panel $panelId deleted")
  }

  suspend fun createDepartment(name: String, code: String, managerLivoId: Long?): Result<DepartmentEntity> = withContext(Dispatchers.IO) {
    val (actor, _) = requireActorAndPermission(EnterprisePermission.CREATE, minimumLevelAllowed = 1).getOrElse {
      return@withContext Result.failure(it)
    }
    val mgrUser = managerLivoId?.let { userDao.getUserByLivoId(it) }
    val dept = DepartmentEntity(
      name = name.trim(),
      code = code.trim().uppercase(),
      managerUserId = mgrUser?.id
    )
    enterpriseDao.insertDepartment(dept)
    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = "CREATE_DEPARTMENT",
      targetType = "DEPARTMENT",
      targetId = dept.id,
      newValue = "${dept.name} (${dept.code})",
      reason = "Department setup",
      details = "Created department ${dept.name}"
    )
    Result.success(dept)
  }

  // ==========================================================================
  // Agency & Host Lifecycle (Single Active Agency + Full Historical Preservation)
  // ==========================================================================
  suspend fun createOrApproveAgency(
    agencyName: String,
    agencyCode: String,
    ownerLivoId: Long,
    bdId: String? = null,
    description: String = "",
    validityDays: Int = -1
  ): Result<AgencyEntity> = withContext(Dispatchers.IO) {
    val (actor, actorPanel) = requireActorAndPermission(EnterprisePermission.AGENCY_MANAGEMENT).getOrElse {
      return@withContext Result.failure(it)
    }
    val owner = userDao.getUserByLivoId(ownerLivoId)
      ?: return@withContext Result.failure(IllegalArgumentException("Owner user with MILO ID $ownerLivoId not found"))

    val agencyId = "AGY-${UUID.randomUUID().toString().take(8).uppercase()}"
    val normalizedCode = agencyCode.trim().uppercase().ifBlank {
      generateUnique5DigitAgencyCode(agencyId, agencyName.trim(), owner.id).getOrElse {
        return@withContext Result.failure(it)
      }
    }
    if (socialDao.getAgencyByCode(normalizedCode) != null) {
      return@withContext Result.failure(IllegalArgumentException("Agency code $normalizedCode already exists"))
    }
    if (normalizedCode.matches(Regex("^[0-9]{5}$"))) {
      val reserved = cloudWriters()?.reserveUniqueAgencyCodeInCloud(normalizedCode, agencyId, agencyName.trim(), owner.id)
        ?.getOrDefault(true) ?: true
      if (!reserved) {
        return@withContext Result.failure(IllegalArgumentException("Agency code $normalizedCode is already reserved."))
      }
    }

    val now = System.currentTimeMillis()
    val expiresAt = if (validityDays > 0) now + validityDays.toLong() * 86_400_000L else -1L
    val status = if (actorPanel.hierarchyLevel <= 5 || EnterprisePermission.fromCsv(actorPanel.permissionsCsv).contains(EnterprisePermission.APPROVE)) {
      "ACTIVE"
    } else {
      "PENDING"
    }

    val agency = AgencyEntity(
      id = agencyId,
      agencyCode = normalizedCode,
      name = agencyName.trim(),
      ownerId = owner.id,
      ownerLivoId = owner.livoId,
      ownerName = owner.nickname,
      bdId = bdId,
      description = description.ifBlank { "Verified MILO Partner Agency" },
      commissionRate = 0.0, // Configured via Commission Plans by Owner
      status = status,
      validityDays = validityDays,
      expiresAt = expiresAt,
      totalMembers = 0,
      totalMonthlyDiamonds = 0L,
      createdAt = now
    )
    socialDao.insertAgency(agency)
    cloudWriters()?.syncAgency(agency)

    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = "CREATE_AGENCY",
      targetType = "AGENCY",
      targetId = agency.id,
      relatedAccountId = owner.id,
      newValue = "code=$normalizedCode;status=$status",
      reason = "Agency registration",
      details = "Created agency ${agency.name} ($normalizedCode) for owner ${owner.nickname}"
    )
    Result.success(agency)
  }

  suspend fun lookupActiveBdByIdOrLivoId(query: String): BdProfileEntity? = withContext(Dispatchers.IO) {
    val clean = query.trim()
    if (clean.isBlank()) return@withContext null
    val normalizedUpper = clean.uppercase()
    val numericLivo = clean.removePrefix("BD-").removePrefix("bd-").toLongOrNull()

    // 1. Check local Room cache first
    val localBds = enterpriseDao.getAllBdProfiles()
    localBds.firstOrNull {
      it.status == "ACTIVE" && (
        it.bdId.equals(clean, ignoreCase = true) ||
          (numericLivo != null && it.userLivoId == numericLivo)
      )
    }?.let { return@withContext it }

    // Also synthesize/verify from any active BD / BD_LEADER panel in Room
    val matchingPanel = enterpriseDao.getAllPanels().firstOrNull {
      it.status == "ACTIVE" &&
        (it.panelType == PanelType.BD.name || it.panelType == PanelType.BD_LEADER.name) &&
        (it.panelId.equals(clean, ignoreCase = true) ||
          "BD-${it.userLivoId}".equals(normalizedUpper, ignoreCase = true) ||
          (numericLivo != null && it.userLivoId == numericLivo))
    }
    if (matchingPanel != null) {
      val derived = BdProfileEntity(
        bdId = "BD-${matchingPanel.userLivoId}",
        userId = matchingPanel.userId,
        userLivoId = matchingPanel.userLivoId,
        name = matchingPanel.userName,
        panelId = matchingPanel.panelId,
        isLeader = matchingPanel.panelType == PanelType.BD_LEADER.name,
        assignedAdminUserId = matchingPanel.parentUserId ?: "",
        departmentId = matchingPanel.departmentId,
        status = "ACTIVE"
      )
      enterpriseDao.upsertBdProfile(derived)
      return@withContext derived
    }

    // 2. Query Firestore bd_profiles / enterprise_panels across devices
    val firestore = cloudWriters()?.dbPublic() ?: return@withContext null
    val candidateBdId = if (normalizedUpper.startsWith("BD-")) normalizedUpper else if (numericLivo != null) "BD-$numericLivo" else clean
    val docSnap = runCatching {
      firestore.collection("bd_profiles").document(candidateBdId).get().await()
    }.getOrNull()
    if (docSnap != null && docSnap.exists() && (docSnap.getString("status") ?: "ACTIVE") == "ACTIVE") {
      val bd = BdProfileEntity(
        bdId = docSnap.getString("bdId") ?: candidateBdId,
        userId = docSnap.getString("userId") ?: "",
        userLivoId = (docSnap.get("userLivoId") as? Number)?.toLong() ?: numericLivo ?: 0L,
        name = docSnap.getString("name") ?: "Verified BD",
        panelId = docSnap.getString("panelId") ?: "",
        isLeader = docSnap.getBoolean("isLeader") ?: false,
        assignedAdminUserId = docSnap.getString("assignedAdminUserId") ?: "",
        departmentId = docSnap.getString("departmentId") ?: "GLOBAL",
        status = docSnap.getString("status") ?: "ACTIVE"
      )
      if (bd.userId.isNotBlank()) {
        enterpriseDao.upsertBdProfile(bd)
        return@withContext bd
      }
    }

    if (numericLivo != null) {
      val livoSnaps = runCatching {
        firestore.collection("bd_profiles")
          .whereEqualTo("userLivoId", numericLivo)
          .whereEqualTo("status", "ACTIVE")
          .limit(1)
          .get()
          .await()
      }.getOrNull()
      val livoDoc = livoSnaps?.documents?.firstOrNull()
      if (livoDoc != null) {
        val bd = BdProfileEntity(
          bdId = livoDoc.getString("bdId") ?: "BD-$numericLivo",
          userId = livoDoc.getString("userId") ?: "",
          userLivoId = (livoDoc.get("userLivoId") as? Number)?.toLong() ?: numericLivo,
          name = livoDoc.getString("name") ?: "Verified BD",
          panelId = livoDoc.getString("panelId") ?: "",
          isLeader = livoDoc.getBoolean("isLeader") ?: false,
          assignedAdminUserId = livoDoc.getString("assignedAdminUserId") ?: "",
          departmentId = livoDoc.getString("departmentId") ?: "GLOBAL",
          status = "ACTIVE"
        )
        if (bd.userId.isNotBlank()) {
          enterpriseDao.upsertBdProfile(bd)
          return@withContext bd
        }
      }
    }
    null
  }

  suspend fun createUserAgency(
    name: String,
    logoUrl: String,
    description: String,
    bdIdInput: String,
    country: LivoCountry
  ): Result<AgencyEntity> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Authentication required."))
    checkSensitiveRateLimit(actor.id, "CREATE_USER_AGENCY").getOrElse { return@withContext Result.failure(it) }

    val cleanName = name.trim()
    if (cleanName.length < 2) {
      return@withContext Result.failure(IllegalArgumentException("Agency name must be at least 2 characters."))
    }
    val validLogo = logoUrl.startsWith("https://", ignoreCase = true) ||
      logoUrl.startsWith("data:image/", ignoreCase = true) ||
      logoUrl.startsWith("livo-media://", ignoreCase = true)
    if (!validLogo) {
      return@withContext Result.failure(IllegalArgumentException("Please upload a valid Agency Profile Picture (DP)."))
    }
    if (bdIdInput.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("A valid BD ID is mandatory to create an agency."))
    }
    if (country.code.isBlank() || country.name.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("Please select your agency's country."))
    }

    val existingMembership = socialDao.getUserAgencyMembership(actor.id)
    if (existingMembership != null) {
      return@withContext Result.failure(IllegalStateException("You already belong to an active agency."))
    }
    if (enterpriseDao.getAllAgenciesSnapshot().any { it.ownerId == actor.id && it.status == "ACTIVE" }) {
      return@withContext Result.failure(IllegalStateException("You already own an active agency."))
    }

    // Verify Agency Name uniqueness locally & in Firestore
    if (socialDao.getAgencyByName(cleanName) != null) {
      return@withContext Result.failure(IllegalArgumentException("An agency named '$cleanName' already exists."))
    }
    val firestore = cloudWriters()?.dbPublic()
    if (firestore != null) {
      val duplicateCloud = runCatching {
        firestore.collection("agencies")
          .whereEqualTo("name", cleanName)
          .limit(1)
          .get()
          .await()
      }.getOrNull()
      if (duplicateCloud != null && !duplicateCloud.isEmpty) {
        return@withContext Result.failure(IllegalArgumentException("An agency named '$cleanName' already exists."))
      }
    }

    // Verify mandatory BD ID against registered BD profiles
    val verifiedBd = lookupActiveBdByIdOrLivoId(bdIdInput)
      ?: return@withContext Result.failure(IllegalArgumentException("BD ID '$bdIdInput' not found or not active."))

    val now = System.currentTimeMillis()
    val agencyId = "AGY-${UUID.randomUUID().toString().take(8).uppercase()}"
    val agencyCode = generateUnique5DigitAgencyCode(agencyId, cleanName, actor.id).getOrElse {
      return@withContext Result.failure(it)
    }
    val agency = AgencyEntity(
      id = agencyId,
      agencyCode = agencyCode,
      name = cleanName,
      ownerId = actor.id,
      ownerLivoId = actor.livoId,
      ownerName = actor.nickname,
      bdId = verifiedBd.bdId,
      logoUrl = logoUrl,
      countryCode = country.code,
      countryName = country.name,
      countryFlag = country.flag,
      regionCode = com.example.data.model.RegionCountryCatalog.regionForCountry(country.code)?.code ?: actor.regionCode,
      regionName = com.example.data.model.RegionCountryCatalog.regionForCountry(country.code)?.displayName ?: actor.regionName,
      description = description.trim().ifBlank { "Verified MILO Partner Agency" },
      commissionRate = 0.0,
      status = "ACTIVE",
      validityDays = -1,
      expiresAt = -1L,
      totalMembers = 1,
      totalMonthlyDiamonds = 0L,
      createdAt = now,
      logoBase64 = if (logoUrl.startsWith("data:image/", ignoreCase = true)) logoUrl else ""
    )

    socialDao.insertAgency(agency)
    socialDao.insertAgencyMember(
      AgencyMemberEntity(
        agencyId = agency.id,
        userId = actor.id,
        userLivoId = actor.livoId,
        userName = actor.nickname,
        userAvatar = actor.avatarUrl,
        roleInAgency = "Owner",
        status = "ACTIVE",
        joinedAt = now
      )
    )
    cloudWriters()?.syncAgency(agency)

    val bdNotif = NotificationEntity(
      userId = verifiedBd.userId,
      title = "New Agency Linked to Your BD ID",
      content = "${actor.nickname} (${actor.livoId}) created agency '${agency.name}' under ${verifiedBd.bdId} (${country.flag} ${country.name}).",
      type = "ADMIN"
    )
    socialDao.insertNotification(bdNotif)
    cloudWriters()?.syncNotification(bdNotif)

    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = "USER_CREATE_AGENCY",
      targetType = "AGENCY",
      targetId = agency.id,
      relatedAccountId = verifiedBd.userId,
      newValue = "name=${agency.name};bd=${verifiedBd.bdId};country=${country.code}",
      reason = "Partner agency created by user under verified BD",
      details = "Created agency ${agency.name} (${agency.agencyCode}) under BD ${verifiedBd.bdId}"
    )

    Result.success(agency)
  }

  suspend fun updateAgencyStatus(agencyId: String, newStatus: String, reason: String): Result<String> = withContext(Dispatchers.IO) {
    val perm = if (newStatus == "ACTIVE" || newStatus == "APPROVED") EnterprisePermission.APPROVE else EnterprisePermission.SUSPEND
    val (actor, _) = requireActorAndPermission(perm).getOrElse { return@withContext Result.failure(it) }
    val agency = socialDao.getAgencyById(agencyId)
      ?: return@withContext Result.failure(IllegalArgumentException("Agency not found"))

    val prev = agency.status
    val finalStatus = if (newStatus == "APPROVED") "ACTIVE" else newStatus
    val updatedAgency = agency.copy(status = finalStatus)
    socialDao.updateAgency(updatedAgency)
    cloudWriters()?.syncAgency(updatedAgency)
    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = "UPDATE_AGENCY_STATUS",
      targetType = "AGENCY",
      targetId = agencyId,
      previousValue = prev,
      newValue = finalStatus,
      reason = reason,
      details = "Agency ${agency.name} status updated from $prev to $finalStatus"
    )
    Result.success("Agency status updated to $finalStatus")
  }

  suspend fun addHostToAgency(agencyId: String, hostLivoId: Long): Result<String> = withContext(Dispatchers.IO) {
    val (actor, _) = requireActorAndPermission(EnterprisePermission.HOST_MANAGEMENT).getOrElse {
      return@withContext Result.failure(it)
    }
    val agency = socialDao.getAgencyById(agencyId)
      ?: return@withContext Result.failure(IllegalArgumentException("Agency not found"))
    if (agency.status != "ACTIVE") {
      return@withContext Result.failure(IllegalStateException("Agency is not ACTIVE (current: ${agency.status})"))
    }
    val hostUser = userDao.getUserByLivoId(hostLivoId)
      ?: return@withContext Result.failure(IllegalArgumentException("Host user with MILO ID $hostLivoId not found"))

    val currentActiveMembership = socialDao.getUserAgencyMembership(hostUser.id)
    if (currentActiveMembership != null) {
      if (currentActiveMembership.agencyId == agencyId) {
        return@withContext Result.failure(IllegalStateException("Host is already active in this agency."))
      }
      return@withContext Result.failure(
        IllegalStateException("Host already belongs to active agency ${currentActiveMembership.agencyId}. Use Host Transfer instead.")
      )
    }

    socialDao.insertAgencyMember(
      AgencyMemberEntity(
        agencyId = agency.id,
        userId = hostUser.id,
        userLivoId = hostUser.livoId,
        userName = hostUser.nickname,
        userAvatar = hostUser.avatarUrl,
        roleInAgency = "Host",
        status = "ACTIVE",
        joinedAt = System.currentTimeMillis()
      )
    )
    val count = socialDao.getActiveMemberCount(agency.id)
    val updatedAgency = agency.copy(totalMembers = count)
    socialDao.updateAgency(updatedAgency)
    cloudWriters()?.syncAgency(updatedAgency)

    val existingHost = enterpriseDao.getHostByUserId(hostUser.id)
    enterpriseDao.upsertHostProfile(
      (existingHost ?: HostProfileEntity(hostUserId = hostUser.id, hostLivoId = hostUser.livoId, hostName = hostUser.nickname))
        .copy(agencyId = agency.id, bdId = agency.bdId, status = "ACTIVE")
    )

    if (hostUser.role == UserRole.USER) {
      userDao.updateUser(hostUser.copy(role = UserRole.HOST))
      onUserMutated(hostUser.id)
    }

    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = "ADD_HOST_TO_AGENCY",
      targetType = "AGENCY_MEMBER",
      targetId = "${agency.id}:${hostUser.id}",
      relatedAccountId = hostUser.id,
      newValue = agency.id,
      reason = "Host onboarding",
      details = "Added host ${hostUser.nickname} (MILO ${hostUser.livoId}) to agency ${agency.name}"
    )
    Result.success("Added ${hostUser.nickname} to ${agency.name}")
  }

  suspend fun transferHostToAgency(hostLivoId: Long, targetAgencyId: String, reason: String): Result<String> = withContext(Dispatchers.IO) {
    val (actor, _) = requireActorAndPermission(EnterprisePermission.HOST_MANAGEMENT).getOrElse {
      return@withContext Result.failure(it)
    }
    val hostUser = userDao.getUserByLivoId(hostLivoId)
      ?: return@withContext Result.failure(IllegalArgumentException("Host user $hostLivoId not found"))
    val targetAgency = socialDao.getAgencyById(targetAgencyId)
      ?: return@withContext Result.failure(IllegalArgumentException("Target agency not found"))
    if (targetAgency.status != "ACTIVE") {
      return@withContext Result.failure(IllegalStateException("Target agency is not ACTIVE"))
    }

    val now = System.currentTimeMillis()
    val prevMembership = socialDao.getUserAgencyMembership(hostUser.id)
    if (prevMembership != null && prevMembership.agencyId == targetAgencyId) {
      return@withContext Result.failure(IllegalStateException("Host is already in target agency"))
    }

    val prevAgencyId = prevMembership?.agencyId ?: "NONE"
    if (prevMembership != null) {
      // Preserve historical record while closing active assignment
      socialDao.insertAgencyMember(
        prevMembership.copy(
          status = "TRANSFERRED",
          leftAt = now,
          transferredToAgencyId = targetAgencyId
        )
      )
      socialDao.getAgencyById(prevMembership.agencyId)?.let { prevAgency ->
        val cnt = socialDao.getActiveMemberCount(prevAgency.id)
        val updatedPrev = prevAgency.copy(totalMembers = cnt)
        socialDao.updateAgency(updatedPrev)
        cloudWriters()?.syncAgency(updatedPrev)
      }
    }

    // Insert/Reactivate membership in new agency
    socialDao.insertAgencyMember(
      AgencyMemberEntity(
        agencyId = targetAgency.id,
        userId = hostUser.id,
        userLivoId = hostUser.livoId,
        userName = hostUser.nickname,
        userAvatar = hostUser.avatarUrl,
        roleInAgency = "Host",
        status = "ACTIVE",
        joinedAt = now
      )
    )
    val newCnt = socialDao.getActiveMemberCount(targetAgency.id)
    val updatedTarget = targetAgency.copy(totalMembers = newCnt)
    socialDao.updateAgency(updatedTarget)
    cloudWriters()?.syncAgency(updatedTarget)

    val existingHost = enterpriseDao.getHostByUserId(hostUser.id)
    enterpriseDao.upsertHostProfile(
      (existingHost ?: HostProfileEntity(hostUserId = hostUser.id, hostLivoId = hostUser.livoId, hostName = hostUser.nickname))
        .copy(agencyId = targetAgency.id, bdId = targetAgency.bdId, status = "ACTIVE")
    )

    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = "TRANSFER_HOST_AGENCY",
      targetType = "HOST",
      targetId = hostUser.id,
      relatedAccountId = targetAgency.id,
      previousValue = prevAgencyId,
      newValue = targetAgency.id,
      reason = reason,
      details = "Transferred host ${hostUser.nickname} from $prevAgencyId to ${targetAgency.name} (historical record preserved)"
    )
    Result.success("Transferred ${hostUser.nickname} to ${targetAgency.name}")
  }

  suspend fun removeHostFromAgency(agencyId: String, hostUserId: String, reason: String): Result<String> = withContext(Dispatchers.IO) {
    val (actor, _) = requireActorAndPermission(EnterprisePermission.HOST_MANAGEMENT).getOrElse {
      return@withContext Result.failure(it)
    }
    val member = socialDao.getAgencyMemberRecord(agencyId, hostUserId)
      ?: return@withContext Result.failure(IllegalArgumentException("Host membership not found"))
    socialDao.insertAgencyMember(
      member.copy(status = "REMOVED", leftAt = System.currentTimeMillis())
    )
    socialDao.getAgencyById(agencyId)?.let { ag ->
      val cnt = socialDao.getActiveMemberCount(agencyId)
      val updatedAg = ag.copy(totalMembers = cnt)
      socialDao.updateAgency(updatedAg)
      cloudWriters()?.syncAgency(updatedAg)
    }
    enterpriseDao.getHostByUserId(hostUserId)?.let { hp ->
      enterpriseDao.upsertHostProfile(hp.copy(agencyId = null))
    }
    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = "REMOVE_HOST_FROM_AGENCY",
      targetType = "AGENCY_MEMBER",
      targetId = "$agencyId:$hostUserId",
      previousValue = "ACTIVE",
      newValue = "REMOVED",
      reason = reason,
      details = "Removed host ${member.userName} from agency $agencyId"
    )
    Result.success("Removed ${member.userName} from agency")
  }

  // ==========================================================================
  // Verified Hosting Metrics (Strictly from Verified Activity & Gift Logs)
  // ==========================================================================
  data class HostVerifiedMetrics(
    val dailyMinutes: Long,
    val weeklyMinutes: Long,
    val monthlyMinutes: Long,
    val totalDiamondsEarned: Long,
    val currentWalletDiamonds: Long,
    val validHostingSessions: Int
  )

  suspend fun getVerifiedHostMetrics(hostUserId: String): HostVerifiedMetrics = withContext(Dispatchers.IO) {
    val now = System.currentTimeMillis()
    val dayAgo = now - 86_400_000L
    val weekAgo = now - 7L * 86_400_000L
    val monthAgo = now - 30L * 86_400_000L

    val logs = database.roomDao().getActivityLogsSince(monthAgo)
      .filter { it.isVerified && it.hostUserId == hostUserId && it.activityType == "HOST_SESSION" && it.durationSeconds > 0L }

    val dailySec = logs.filter { it.endedAt >= dayAgo }.sumOf { it.durationSeconds }
    val weeklySec = logs.filter { it.endedAt >= weekAgo }.sumOf { it.durationSeconds }
    val monthlySec = logs.sumOf { it.durationSeconds }

    val gifts = enterpriseDao.getAllGiftTransactionsSnapshot()
      .filter { it.status == "COMPLETED" && it.receiverId == hostUserId }
    val totalDiamonds = gifts.sumOf { it.diamondReward }
    val walletDiamonds = walletDao.getWallet(hostUserId)?.diamondBalance ?: 0L

    HostVerifiedMetrics(
      dailyMinutes = dailySec / 60L,
      weeklyMinutes = weeklySec / 60L,
      monthlyMinutes = monthlySec / 60L,
      totalDiamondsEarned = totalDiamonds,
      currentWalletDiamonds = walletDiamonds,
      validHostingSessions = logs.size
    )
  }

  // ==========================================================================
  // Coin Reseller & Super Coin Reseller Inventory Ledger
  // ==========================================================================
  suspend fun allocateInventoryToReseller(
    resellerUserId: String,
    coinAmount: Long,
    note: String = "Authorized inventory allocation"
  ): Result<String> = withContext(Dispatchers.IO) {
    val (actor, actorPanel) = requireActorAndPermission(EnterprisePermission.COIN_MANAGEMENT).getOrElse {
      return@withContext Result.failure(it)
    }
    if (coinAmount <= 0L) return@withContext Result.failure(IllegalArgumentException("Allocation amount must be positive"))
    checkSensitiveRateLimit(actor.id, "ALLOCATE_INVENTORY").getOrElse { return@withContext Result.failure(it) }

    val reseller = enterpriseDao.getResellerByUserId(resellerUserId)
      ?: return@withContext Result.failure(IllegalArgumentException("Target user does not have an active Reseller profile"))

    if (reseller.status != "ACTIVE") {
      return@withContext Result.failure(IllegalStateException("Reseller account is ${reseller.status}"))
    }

    // Prevent reseller from minting coins for themselves!
    if (actor.id == resellerUserId && actor.role != UserRole.OFFICIAL) {
      return@withContext Result.failure(IllegalStateException("Resellers cannot self-mint coin inventory."))
    }

    // Check assigned coin limit if configured
    if (reseller.assignedCoinLimit > 0L && (reseller.availableCoinInventory + coinAmount) > reseller.assignedCoinLimit) {
      return@withContext Result.failure(
        IllegalStateException("Allocation exceeds reseller's maximum coin inventory limit (${reseller.assignedCoinLimit}).")
      )
    }

    // If actor is Super Coin Reseller allocating to downstream Coin Reseller, deduct from Super Reseller's own inventory!
    val isSuperResellerAllocating = actorPanel.panelType == PanelType.SUPER_COIN_RESELLER.name
    val txId = "LED-ALC-${UUID.randomUUID().toString().take(10).uppercase()}"
    val senderBucket: String

    if (isSuperResellerAllocating) {
      val superProfile = enterpriseDao.getResellerByUserId(actor.id)
        ?: return@withContext Result.failure(IllegalStateException("Super Reseller profile missing"))
      if (superProfile.availableCoinInventory < coinAmount) {
        return@withContext Result.failure(
          IllegalStateException("Insufficient Super Reseller inventory (${superProfile.availableCoinInventory} available).")
        )
      }
      enterpriseDao.upsertResellerProfile(
        superProfile.copy(
          availableCoinInventory = superProfile.availableCoinInventory - coinAmount,
          totalDistributedCoins = superProfile.totalDistributedCoins + coinAmount,
          successfulOrders = superProfile.successfulOrders + 1
        )
      )
      senderBucket = FinancialBucket.RESELLER_INVENTORY.name
    } else {
      // Must have Owner, Manager, or Super Admin authority to mint/allocate platform stock
      if (actor.role != UserRole.OFFICIAL && actorPanel.hierarchyLevel > 3) {
        return@withContext Result.failure(IllegalStateException("Only Official Owner, Manager, Super Admin, or Super Reseller can allocate stock."))
      }
      senderBucket = FinancialBucket.PLATFORM_REVENUE.name
    }

    val prevInv = reseller.availableCoinInventory
    val newInv = prevInv + coinAmount
    enterpriseDao.upsertResellerProfile(reseller.copy(availableCoinInventory = newInv))

    enterpriseDao.insertLedgerEntry(
      FinancialLedgerEntity(
        transactionId = txId,
        senderId = actor.id,
        senderBucket = senderBucket,
        receiverId = resellerUserId,
        receiverBucket = FinancialBucket.RESELLER_INVENTORY.name,
        amount = coinAmount,
        currencyType = "COINS",
        transactionType = "COIN_ALLOCATION",
        status = LedgerTxStatus.COMPLETED.name,
        source = actorPanel.panelType,
        approvedById = actor.id,
        approvalNote = note
      )
    )

    val notif = NotificationEntity(
      userId = resellerUserId,
      title = "Coin Inventory Credited",
      content = "Received ${String.format(Locale.US, "%,d", coinAmount)} Coins into Reseller Inventory. Ref: $txId",
      type = "COIN"
    )
    socialDao.insertNotification(notif)
    cloudWriters()?.syncNotification(notif)

    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = "ALLOCATE_RESELLER_INVENTORY",
      targetType = "RESELLER_INVENTORY",
      targetId = reseller.resellerId,
      relatedAccountId = resellerUserId,
      previousValue = "$prevInv",
      newValue = "$newInv",
      reason = note,
      details = "Allocated $coinAmount coins to reseller ${reseller.name} ($txId)"
    )

    Result.success("Allocated ${String.format(Locale.US, "%,d", coinAmount)} Coins (Ref: $txId)")
  }

  suspend fun resellerDistributeCoinsToUser(
    targetLivoId: Long,
    coinAmount: Long,
    paymentNote: String = "Verified reseller coin order",
    externalReferenceId: String = ""
  ): Result<FinancialLedgerEntity> = withContext(Dispatchers.IO) {
    val (actor, actorPanel) = requireActorAndPermission(EnterprisePermission.COIN_MANAGEMENT).getOrElse {
      return@withContext Result.failure(it)
    }
    if (coinAmount <= 0L) return@withContext Result.failure(IllegalArgumentException("Amount must be positive"))
    checkSensitiveRateLimit(actor.id, "RESELLER_DISTRIBUTE").getOrElse { return@withContext Result.failure(it) }

    val reseller = enterpriseDao.getResellerByUserId(actor.id)
      ?: return@withContext Result.failure(IllegalStateException("Active Reseller profile not found for this account."))
    if (reseller.status != "ACTIVE") {
      return@withContext Result.failure(IllegalStateException("Reseller account is ${reseller.status}"))
    }

    val targetUser = userDao.getUserByLivoId(targetLivoId)
      ?: return@withContext Result.failure(IllegalArgumentException("Target user MILO ID $targetLivoId not found"))

    if (targetUser.id == actor.id && !actor.isSuperOfficialAdmin()) {
      return@withContext Result.failure(IllegalStateException("Resellers cannot distribute coins to their own wallet."))
    }

    val cleanExternalRef = externalReferenceId.trim()
    if (cleanExternalRef.isNotBlank()) {
      val existingByTxId = walletDao.getTransactionById(cleanExternalRef)
      val existingLedger = enterpriseDao.getAllLedgerEntries().firstOrNull {
        it.transactionId == cleanExternalRef || it.approvalNote.contains("Ref:$cleanExternalRef", ignoreCase = true)
      }
      if (existingByTxId != null || existingLedger != null) {
        return@withContext Result.failure(IllegalStateException("Duplicate transaction reference ID '$cleanExternalRef'."))
      }
    }

    if (reseller.availableCoinInventory < coinAmount || reseller.availableCoinInventory <= 0L) {
      enterpriseDao.upsertResellerProfile(reseller.copy(failedOrders = reseller.failedOrders + 1))
      return@withContext Result.failure(
        IllegalStateException("Insufficient reseller inventory. Available: ${reseller.availableCoinInventory}, Requested: $coinAmount")
      )
    }

    val txId = if (cleanExternalRef.isNotBlank()) cleanExternalRef else "RSL-ORD-${UUID.randomUUID().toString().take(10).uppercase()}"
    val now = System.currentTimeMillis()
    val targetWallet = walletDao.getWallet(targetUser.id) ?: CoinWalletEntity(userId = targetUser.id)
    val newBalance = targetWallet.balance + coinAmount

    // Atomic deduction from reseller inventory & credit to user coin wallet
    enterpriseDao.upsertResellerProfile(
      reseller.copy(
        availableCoinInventory = reseller.availableCoinInventory - coinAmount,
        totalDistributedCoins = reseller.totalDistributedCoins + coinAmount,
        successfulOrders = reseller.successfulOrders + 1
      )
    )

    val updatedWallet = targetWallet.copy(
      balance = newBalance,
      totalRecharged = targetWallet.totalRecharged + coinAmount,
      updatedAt = now
    )
    walletDao.insertOrUpdateWallet(updatedWallet)

    val coinTx = CoinTransactionEntity(
      transactionId = txId,
      userId = targetUser.id,
      amount = coinAmount,
      balanceBefore = targetWallet.balance,
      balanceAfter = newBalance,
      type = "RESELLER_TOPUP",
      referenceId = reseller.resellerId,
      description = "Reseller Coin Delivery from ${reseller.name} (${reseller.resellerId}): $paymentNote",
      paymentProvider = "OFFICIAL_RESELLER",
      status = "COMPLETED",
      timestamp = now
    )
    walletDao.insertTransaction(coinTx)

    val ledgerEntry = FinancialLedgerEntity(
      transactionId = txId,
      senderId = actor.id,
      senderBucket = FinancialBucket.RESELLER_INVENTORY.name,
      receiverId = targetUser.id,
      receiverBucket = FinancialBucket.USER_COINS.name,
      amount = coinAmount,
      currencyType = "COINS",
      transactionType = "RESELLER_SALE",
      status = LedgerTxStatus.COMPLETED.name,
      source = actorPanel.panelType,
      approvedById = actor.id,
      approvalNote = paymentNote,
      timestamp = now
    )
    enterpriseDao.insertLedgerEntry(ledgerEntry)

    // Evaluate any owner-configured commission plans for COIN_RESALE
    evaluateAndAccrueCommissions(
      sourceTransactionId = txId,
      activityType = "COIN_RESALE",
      baseAmount = coinAmount,
      sourceActorUserId = targetUser.id,
      beneficiaryCandidates = listOf(actor.id to actorPanel.panelType)
    )

    val notif = NotificationEntity(
      userId = targetUser.id,
      title = "Coins Delivered by Reseller",
      content = "Received ${String.format(Locale.US, "%,d", coinAmount)} Coins from ${reseller.name}. Receipt: $txId",
      type = "COIN"
    )
    socialDao.insertNotification(notif)
    cloudWriters()?.syncWallet(updatedWallet, asAdminAction = true)
    cloudWriters()?.syncCoinTransaction(coinTx, asAdminAction = true)
    cloudWriters()?.syncNotification(notif)

    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = "RESELLER_DISTRIBUTE_COINS",
      targetType = "COIN_WALLET",
      targetId = targetUser.id,
      relatedAccountId = reseller.resellerId,
      previousValue = "${targetWallet.balance}",
      newValue = "$newBalance",
      reason = paymentNote,
      details = "Delivered $coinAmount coins to ${targetUser.nickname} (MILO ${targetUser.livoId}) from inventory $txId"
    )

    Result.success(ledgerEntry)
  }

  // ==========================================================================
  // Authorized Financial Ledger Adjustments & Gift Hook
  // ==========================================================================
  suspend fun recordVerifiedGiftLedgerAndCommissions(
    txId: String,
    senderId: String,
    receiverId: String,
    coinCost: Long,
    diamondReward: Long,
    roomId: String?,
    platformRevenueCoins: Long = 0L
  ) = withContext(Dispatchers.IO) {
    enterpriseDao.insertLedgerEntry(
      FinancialLedgerEntity(
        transactionId = txId,
        senderId = senderId,
        senderBucket = FinancialBucket.USER_COINS.name,
        receiverId = receiverId,
        receiverBucket = FinancialBucket.USER_DIAMONDS.name,
        amount = diamondReward,
        currencyType = "DIAMONDS",
        transactionType = "GIFT_VALUE",
        status = LedgerTxStatus.COMPLETED.name,
        source = "VOICE_ROOM_GIFT",
        relatedRoomId = roomId
      )
    )
    if (platformRevenueCoins > 0L) {
      enterpriseDao.insertLedgerEntry(
        FinancialLedgerEntity(
          transactionId = "$txId-REV",
          senderId = senderId,
          senderBucket = FinancialBucket.USER_COINS.name,
          receiverId = "PLATFORM",
          receiverBucket = FinancialBucket.PLATFORM_REVENUE.name,
          amount = platformRevenueCoins,
          currencyType = "COINS",
          transactionType = "PLATFORM_FEE",
          status = LedgerTxStatus.COMPLETED.name,
          source = "LUCKY_GIFT_COMMISSION",
          relatedRoomId = roomId
        )
      )
    }

    // Lookup host's agency and BD chain for any Owner-configured commissions
    val candidates = mutableListOf<Pair<String, String>>()
    candidates.add(receiverId to PanelType.HOSTING.name)
    val membership = socialDao.getUserAgencyMembership(receiverId)
    if (membership != null) {
      val agency = socialDao.getAgencyById(membership.agencyId)
      if (agency != null && agency.status == "ACTIVE") {
        candidates.add(agency.ownerId to PanelType.AGENCY.name)
        if (!agency.bdId.isNullOrBlank()) {
          enterpriseDao.getBdById(agency.bdId)?.let { bd ->
            if (bd.status == "ACTIVE") {
              candidates.add(bd.userId to if (bd.isLeader) PanelType.BD_LEADER.name else PanelType.BD.name)
            }
          }
        }
      }
    }

    evaluateAndAccrueCommissions(
      sourceTransactionId = txId,
      activityType = "GIFT_VALUE",
      baseAmount = coinCost,
      sourceActorUserId = senderId,
      beneficiaryCandidates = candidates
    )
  }

  suspend fun adminAuthorizedBalanceAdjustment(
    targetLivoId: Long,
    bucket: FinancialBucket,
    deltaAmount: Long,
    reason: String
  ): Result<String> = withContext(Dispatchers.IO) {
    val (actor, actorPanel) = requireActorAndPermission(EnterprisePermission.FINANCIAL_ACCESS, minimumLevelAllowed = 2).getOrElse {
      return@withContext Result.failure(it)
    }
    if (actor.role != UserRole.OFFICIAL && actorPanel.panelType != PanelType.MANAGER.name) {
      return@withContext Result.failure(IllegalStateException("Direct balance adjustments require Official Owner or authorized Manager."))
    }
    if (reason.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("A mandatory reason is required for any financial adjustment."))
    }
    val target = userDao.getUserByLivoId(targetLivoId)
      ?: return@withContext Result.failure(IllegalArgumentException("User $targetLivoId not found"))

    val wallet = walletDao.getWallet(target.id) ?: CoinWalletEntity(userId = target.id)
    val txId = "LED-ADJ-${UUID.randomUUID().toString().take(10).uppercase()}"
    val prevVal: Long
    val newVal: Long

    when (bucket) {
      FinancialBucket.USER_COINS -> {
        prevVal = wallet.balance
        newVal = (prevVal + deltaAmount).coerceAtLeast(0L)
        val updatedWallet = wallet.copy(balance = newVal, updatedAt = System.currentTimeMillis())
        val coinTx = CoinTransactionEntity(
          transactionId = txId,
          userId = target.id,
          amount = deltaAmount,
          balanceBefore = prevVal,
          balanceAfter = newVal,
          type = "ADMIN_ADJUST",
          description = "Authorized Ledger Adjustment (${actor.nickname}): $reason"
        )
        walletDao.insertOrUpdateWallet(updatedWallet)
        walletDao.insertTransaction(coinTx)
        cloudWriters()?.syncWallet(updatedWallet, asAdminAction = true)
        cloudWriters()?.syncCoinTransaction(coinTx, asAdminAction = true)
      }
      FinancialBucket.USER_DIAMONDS -> {
        prevVal = wallet.diamondBalance
        newVal = (prevVal + deltaAmount).coerceAtLeast(0L)
        val updatedWallet = wallet.copy(diamondBalance = newVal, updatedAt = System.currentTimeMillis())
        val diaTx = DiamondTransactionEntity(
          transactionId = txId,
          userId = target.id,
          amount = deltaAmount,
          balanceBefore = prevVal,
          balanceAfter = newVal,
          type = "ADMIN_ADJUST",
          description = "Authorized Diamond Adjustment (${actor.nickname}): $reason"
        )
        walletDao.insertOrUpdateWallet(updatedWallet)
        walletDao.insertDiamondTransaction(diaTx)
        cloudWriters()?.syncWallet(updatedWallet, asAdminAction = true)
        cloudWriters()?.syncDiamondTransaction(diaTx, asAdminAction = true)
      }
      FinancialBucket.RESELLER_INVENTORY -> {
        val reseller = enterpriseDao.getResellerByUserId(target.id)
          ?: return@withContext Result.failure(IllegalArgumentException("Target user has no reseller inventory"))
        prevVal = reseller.availableCoinInventory
        newVal = (prevVal + deltaAmount).coerceAtLeast(0L)
        enterpriseDao.upsertResellerProfile(reseller.copy(availableCoinInventory = newVal))
      }
      else -> return@withContext Result.failure(IllegalArgumentException("Use workflow settlements for $bucket"))
    }

    enterpriseDao.insertLedgerEntry(
      FinancialLedgerEntity(
        transactionId = txId,
        senderId = actor.id,
        senderBucket = FinancialBucket.PLATFORM_REVENUE.name,
        receiverId = target.id,
        receiverBucket = bucket.name,
        amount = kotlin.math.abs(deltaAmount),
        currencyType = if (bucket == FinancialBucket.USER_DIAMONDS) "DIAMONDS" else "COINS",
        transactionType = "ADMIN_ADJUSTMENT",
        status = LedgerTxStatus.COMPLETED.name,
        source = actorPanel.panelType,
        approvedById = actor.id,
        approvalNote = reason
      )
    )

    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = "AUTHORIZED_BALANCE_ADJUSTMENT",
      targetType = bucket.name,
      targetId = target.id,
      relatedAccountId = "LIVO:${target.livoId}",
      previousValue = "$prevVal",
      newValue = "$newVal",
      reason = reason,
      details = "Adjusted ${bucket.label} for ${target.nickname} by $deltaAmount ($txId)"
    )
    Result.success("Adjustment applied ($prevVal -> $newVal)")
  }

  // ==========================================================================
  // Owner-Configured Commission System (Zero Hardcoded Defaults + Anti-Abuse)
  // ==========================================================================
  suspend fun createCommissionPlan(
    planName: String,
    targetRole: PanelType,
    isPercentage: Boolean,
    rateValue: Double,
    applicableActivity: String,
    expiryDays: Int = -1
  ): Result<CommissionPlanEntity> = withContext(Dispatchers.IO) {
    val (actor, _) = requireActorAndPermission(EnterprisePermission.FINANCIAL_ACCESS, minimumLevelAllowed = 1).getOrElse {
      return@withContext Result.failure(it)
    }
    if (actor.role != UserRole.OFFICIAL) {
      return@withContext Result.failure(IllegalStateException("Only Official Owner can define commission structures."))
    }
    if (rateValue < 0.0 || (isPercentage && rateValue > 100.0)) {
      return@withContext Result.failure(IllegalArgumentException("Invalid commission rate: $rateValue"))
    }
    val now = System.currentTimeMillis()
    val plan = CommissionPlanEntity(
      planName = planName.trim(),
      targetRole = targetRole.name,
      isPercentage = isPercentage,
      rateValue = rateValue,
      applicableActivity = applicableActivity,
      effectiveDate = now,
      expiryDate = if (expiryDays > 0) now + expiryDays.toLong() * 86_400_000L else -1L,
      approvalAuthority = PanelType.OFFICIAL.name,
      status = "ACTIVE",
      createdBy = actor.nickname
    )
    enterpriseDao.upsertCommissionPlan(plan)
    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = "CREATE_COMMISSION_PLAN",
      targetType = "COMMISSION_PLAN",
      targetId = plan.id,
      newValue = "${plan.targetRole}:${plan.rateValue}${if (isPercentage) "%" else " fixed"}",
      reason = "Owner commission policy",
      details = "Created commission plan '${plan.planName}' for ${targetRole.displayName}"
    )
    Result.success(plan)
  }

  suspend fun toggleCommissionPlanStatus(planId: String, newStatus: String): Result<String> = withContext(Dispatchers.IO) {
    val (actor, _) = requireActorAndPermission(EnterprisePermission.EDIT, minimumLevelAllowed = 1).getOrElse {
      return@withContext Result.failure(it)
    }
    if (actor.role != UserRole.OFFICIAL) {
      return@withContext Result.failure(IllegalStateException("Only Official Owner can modify commission plans."))
    }
    val plan = enterpriseDao.getCommissionPlanById(planId)
      ?: return@withContext Result.failure(IllegalArgumentException("Commission plan not found"))
    enterpriseDao.upsertCommissionPlan(plan.copy(status = newStatus))
    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = "UPDATE_COMMISSION_PLAN_STATUS",
      targetType = "COMMISSION_PLAN",
      targetId = planId,
      previousValue = plan.status,
      newValue = newStatus,
      reason = "Owner update",
      details = "Set commission plan ${plan.planName} status to $newStatus"
    )
    Result.success("Plan status updated to $newStatus")
  }

  suspend fun evaluateAndAccrueCommissions(
    sourceTransactionId: String,
    activityType: String,
    baseAmount: Long,
    sourceActorUserId: String,
    beneficiaryCandidates: List<Pair<String, String>> // (userId, PanelType.name)
  ): List<CommissionRecordEntity> = withContext(Dispatchers.IO) {
    if (baseAmount <= 0L) return@withContext emptyList()
    val now = System.currentTimeMillis()
    val activePlans = enterpriseDao.getActiveCommissionPlans().filter { plan ->
      plan.applicableActivity == activityType &&
        (plan.expiryDate <= 0L || plan.expiryDate > now) &&
        plan.rateValue > 0.0
    }
    if (activePlans.isEmpty()) return@withContext emptyList()

    val created = mutableListOf<CommissionRecordEntity>()
    val seenBeneficiaries = mutableSetOf<String>()

    for ((beneficiaryId, roleName) in beneficiaryCandidates) {
      // Anti-abuse 1: Prevent self-referral / circular payouts on gifts or circular chains
      if (activityType == "GIFT_VALUE" && beneficiaryId == sourceActorUserId) continue
      if (!seenBeneficiaries.add("$beneficiaryId:$roleName")) continue

      val beneficiaryUser = userDao.getUserById(beneficiaryId) ?: continue
      val matchingPlan = activePlans.firstOrNull { it.targetRole == roleName } ?: continue

      // Anti-abuse 2: Duplicate commission guard for same source tx & plan
      if (enterpriseDao.findDuplicateCommission(sourceTransactionId, beneficiaryId, matchingPlan.id) != null) {
        continue
      }

      val commissionAmt = if (matchingPlan.isPercentage) {
        ((baseAmount.toDouble() * matchingPlan.rateValue) / 100.0).toLong()
      } else {
        matchingPlan.rateValue.toLong()
      }
      if (commissionAmt <= 0L) continue

      val record = CommissionRecordEntity(
        sourceTransactionId = sourceTransactionId,
        beneficiaryUserId = beneficiaryId,
        beneficiaryLivoId = beneficiaryUser.livoId,
        beneficiaryRole = roleName,
        planId = matchingPlan.id,
        planName = matchingPlan.planName,
        baseAmount = baseAmount,
        commissionAmount = commissionAmt,
        status = "PENDING",
        createdAt = now
      )
      enterpriseDao.insertCommissionRecord(record)
      created.add(record)

      // Update pending commission trackers
      if (roleName == PanelType.BD.name || roleName == PanelType.BD_LEADER.name) {
        enterpriseDao.getBdByUserId(beneficiaryId)?.let { bd ->
          enterpriseDao.upsertBdProfile(bd.copy(pendingCommission = bd.pendingCommission + commissionAmt))
        }
      }
      if (roleName == PanelType.HOSTING.name) {
        enterpriseDao.getHostByUserId(beneficiaryId)?.let { hp ->
          enterpriseDao.upsertHostProfile(hp.copy(pendingEarnings = hp.pendingEarnings + commissionAmt))
        }
      }
    }
    created
  }

  suspend fun settleCommissionRecord(recordId: String, approve: Boolean): Result<String> = withContext(Dispatchers.IO) {
    val perm = if (approve) EnterprisePermission.APPROVE else EnterprisePermission.REJECT
    val (actor, _) = requireActorAndPermission(perm, minimumLevelAllowed = 3).getOrElse {
      return@withContext Result.failure(it)
    }
    val record = enterpriseDao.getCommissionRecordById(recordId)
      ?: return@withContext Result.failure(IllegalArgumentException("Commission record not found"))

    // Financial self-approval prohibition
    if (actor.id == record.beneficiaryUserId && actor.role != UserRole.OFFICIAL) {
      return@withContext Result.failure(IllegalStateException("Self-approval of financial commission settlements is prohibited."))
    }
    if (record.status == "SETTLED" || record.status == "REJECTED") {
      return@withContext Result.failure(IllegalStateException("Commission record is already ${record.status}"))
    }

    val now = System.currentTimeMillis()
    val newStatus = if (approve) "SETTLED" else "REJECTED"
    enterpriseDao.insertCommissionRecord(
      record.copy(status = newStatus, approvedById = actor.id, settledAt = now)
    )

    if (approve) {
      val wallet = walletDao.getWallet(record.beneficiaryUserId) ?: CoinWalletEntity(userId = record.beneficiaryUserId)
      val newBal = wallet.balance + record.commissionAmount
      val updatedWallet = wallet.copy(balance = newBal, updatedAt = now)
      walletDao.insertOrUpdateWallet(updatedWallet)
      val txId = "COM-STL-${UUID.randomUUID().toString().take(8).uppercase()}"
      val coinTx = CoinTransactionEntity(
        transactionId = txId,
        userId = record.beneficiaryUserId,
        amount = record.commissionAmount,
        balanceBefore = wallet.balance,
        balanceAfter = newBal,
        type = "COMMISSION_SETTLEMENT",
        referenceId = record.id,
        description = "Commission Settlement (${record.planName}) from ${record.sourceTransactionId}"
      )
      walletDao.insertTransaction(coinTx)
      enterpriseDao.insertLedgerEntry(
        FinancialLedgerEntity(
          transactionId = txId,
          senderId = "PLATFORM",
          senderBucket = FinancialBucket.PLATFORM_REVENUE.name,
          receiverId = record.beneficiaryUserId,
          receiverBucket = when (record.beneficiaryRole) {
            PanelType.BD.name, PanelType.BD_LEADER.name -> FinancialBucket.BD_COMMISSION.name
            PanelType.AGENCY.name, PanelType.AGENCY_LEADER.name -> FinancialBucket.AGENCY_EARNINGS.name
            else -> FinancialBucket.HOST_EARNINGS.name
          },
          amount = record.commissionAmount,
          currencyType = "COMMISSION",
          transactionType = "COMMISSION_SETTLEMENT",
          status = LedgerTxStatus.COMPLETED.name,
          approvedById = actor.id,
          approvalNote = "Settled commission ${record.id}"
        )
      )
      enterpriseDao.getBdByUserId(record.beneficiaryUserId)?.let { bd ->
        enterpriseDao.upsertBdProfile(
          bd.copy(
            pendingCommission = (bd.pendingCommission - record.commissionAmount).coerceAtLeast(0L),
            approvedCommission = bd.approvedCommission + record.commissionAmount,
            totalPaidOut = bd.totalPaidOut + record.commissionAmount
          )
        )
      }
      val notif = NotificationEntity(
        userId = record.beneficiaryUserId,
        title = "Commission Settled",
        content = "Commission of ${record.commissionAmount} settled to your account (${record.planName}).",
        type = "COIN"
      )
      socialDao.insertNotification(notif)
      cloudWriters()?.syncWallet(updatedWallet, asAdminAction = true)
      cloudWriters()?.syncCoinTransaction(coinTx, asAdminAction = true)
      cloudWriters()?.syncNotification(notif)
    }

    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = "COMMISSION_SETTLEMENT_$newStatus",
      targetType = "COMMISSION_RECORD",
      targetId = record.id,
      relatedAccountId = record.beneficiaryUserId,
      previousValue = record.status,
      newValue = newStatus,
      reason = "Settlement review",
      details = "$newStatus commission ${record.id} (${record.commissionAmount})"
    )
    Result.success("Commission $newStatus")
  }

  // ==========================================================================
  // Centralized 13-Type Request & Approval Workflow
  // ==========================================================================
  suspend fun submitWorkflowRequest(
    requestType: WorkflowRequestType,
    targetEntityId: String = "",
    targetLabel: String = "",
    amount: Long = 0L,
    notes: String = "",
    payloadJson: String = "{}"
  ): Result<WorkflowRequestEntity> = withContext(Dispatchers.IO) {
    val requester = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val now = System.currentTimeMillis()
    val code = "REQ-${UUID.randomUUID().toString().take(8).uppercase()}"

    val reviewerRole = when (requestType) {
      WorkflowRequestType.NEW_HOST_APP, WorkflowRequestType.HOST_TRANSFER -> PanelType.AGENCY.name
      WorkflowRequestType.NEW_AGENCY_APP, WorkflowRequestType.AGENCY_TRANSFER -> PanelType.BD.name
      WorkflowRequestType.COIN_ALLOCATION -> PanelType.SUPER_ADMIN.name
      WorkflowRequestType.COMMISSION_SETTLEMENT, WorkflowRequestType.PAYOUT_REQUEST -> PanelType.MANAGER.name
      else -> PanelType.OFFICIAL.name
    }

    val historyArray = JSONArray().apply {
      put(
        JSONObject().apply {
          put("action", "SUBMITTED")
          put("by", "${requester.nickname} (${requester.livoId})")
          put("note", notes)
          put("at", now)
        }
      )
    }.toString()

    val entity = WorkflowRequestEntity(
      requestCode = code,
      requestType = requestType.name,
      requesterId = requester.id,
      requesterLivoId = requester.livoId,
      requesterName = requester.nickname,
      requesterRole = requester.role.displayName,
      reviewerRole = reviewerRole,
      targetEntityId = targetEntityId,
      targetLabel = targetLabel.ifBlank { requestType.displayName },
      amount = amount,
      payloadJson = payloadJson,
      status = "PENDING",
      reviewNotes = notes.trim(),
      approvalHistoryJson = historyArray,
      createdAt = now,
      updatedAt = now
    )
    enterpriseDao.upsertWorkflowRequest(entity)

    recordAudit(
      actorId = requester.id,
      actorName = requester.nickname,
      actorRole = requester.role.displayName,
      action = "SUBMIT_WORKFLOW_REQUEST",
      targetType = requestType.name,
      targetId = code,
      newValue = "PENDING",
      reason = notes.ifBlank { requestType.displayName },
      details = "Submitted ${requestType.displayName} ($code)"
    )

    Result.success(entity)
  }

  suspend fun processWorkflowRequest(
    requestId: String,
    decision: String, // "APPROVED", "REJECTED", "ESCALATED"
    reviewNote: String
  ): Result<String> = withContext(Dispatchers.IO) {
    val neededPerm = when (decision) {
      "APPROVED" -> EnterprisePermission.APPROVE
      "REJECTED" -> EnterprisePermission.REJECT
      else -> EnterprisePermission.EDIT
    }
    val (actor, _) = requireActorAndPermission(neededPerm).getOrElse {
      return@withContext Result.failure(it)
    }
    val req = enterpriseDao.getWorkflowRequestById(requestId)
      ?: return@withContext Result.failure(IllegalArgumentException("Workflow request not found"))

    if (req.status == "APPROVED" || req.status == "REJECTED") {
      return@withContext Result.failure(IllegalStateException("Request already finalized as ${req.status}"))
    }

    val reqType = runCatching { WorkflowRequestType.valueOf(req.requestType) }.getOrNull()
    // Block self-approval on financial requests (even for managers/resellers; only root Owner can override if solo testing/administering, wait: prompt says "no user may approve their own financial request")
    if (reqType?.isFinancial == true && actor.id == req.requesterId) {
      return@withContext Result.failure(IllegalStateException("Security Policy: Users cannot approve their own financial request."))
    }

    val now = System.currentTimeMillis()
    val historyArr = runCatching { JSONArray(req.approvalHistoryJson) }.getOrElse { JSONArray() }
    historyArr.put(
      JSONObject().apply {
        put("action", decision)
        put("by", "${actor.nickname} (${actor.role.displayName})")
        put("note", reviewNote)
        put("at", now)
      }
    )

    val nextReviewerRole = if (decision == "ESCALATED") PanelType.OFFICIAL.name else req.reviewerRole
    enterpriseDao.upsertWorkflowRequest(
      req.copy(
        status = decision,
        reviewerRole = nextReviewerRole,
        assignedReviewerId = actor.id,
        reviewNotes = reviewNote.trim(),
        approvalHistoryJson = historyArr.toString(),
        updatedAt = now
      )
    )

    // Execute automated side effects on APPROVED requests
    if (decision == "APPROVED" && reqType != null) {
      when (reqType) {
        WorkflowRequestType.COIN_ALLOCATION -> {
          if (req.amount > 0L) {
            allocateInventoryToReseller(req.requesterId, req.amount, "Approved request ${req.requestCode}: $reviewNote")
          }
        }
        WorkflowRequestType.PANEL_RENEWAL -> {
          val days = req.amount.toInt().takeIf { it > 0 } ?: 30
          if (req.targetEntityId.isNotBlank()) {
            extendPanelExpiry(req.targetEntityId, days)
          }
        }
        WorkflowRequestType.PANEL_SUSPENSION -> {
          if (req.targetEntityId.isNotBlank()) {
            updatePanelStatus(req.targetEntityId, "SUSPENDED", reviewNote)
          }
        }
        WorkflowRequestType.ACCOUNT_REACTIVATION -> {
          if (req.targetEntityId.isNotBlank()) {
            enterpriseDao.getPanelById(req.targetEntityId)?.let {
              updatePanelStatus(it.panelId, "ACTIVE", reviewNote)
            }
            userDao.getUserById(req.requesterId)?.let { u ->
              if (u.isBanned) {
                userDao.updateUser(u.copy(isBanned = false, banReason = null))
                onUserMutated(u.id)
              }
            }
          }
        }
        WorkflowRequestType.HOST_TRANSFER -> {
          if (req.targetEntityId.isNotBlank()) {
            transferHostToAgency(req.requesterLivoId, req.targetEntityId, reviewNote)
          }
        }
        WorkflowRequestType.NEW_HOST_APP -> {
          if (req.targetEntityId.isNotBlank()) {
            addHostToAgency(req.targetEntityId, req.requesterLivoId)
          }
        }
        WorkflowRequestType.NEW_AGENCY_APP -> {
          if (req.targetEntityId.isNotBlank()) {
            updateAgencyStatus(req.targetEntityId, "ACTIVE", reviewNote)
          }
        }
        WorkflowRequestType.COMMISSION_SETTLEMENT -> {
          if (req.targetEntityId.isNotBlank()) {
            settleCommissionRecord(req.targetEntityId, approve = true)
          }
        }
        else -> {}
      }
    }

    socialDao.insertNotification(
      NotificationEntity(
        userId = req.requesterId,
        title = "Request ${req.requestCode}: $decision",
        content = "${req.targetLabel} has been $decision by ${actor.nickname}. Note: $reviewNote",
        type = "ADMIN"
      )
    )

    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = "PROCESS_WORKFLOW_REQUEST_$decision",
      targetType = req.requestType,
      targetId = req.requestCode,
      relatedAccountId = req.requesterId,
      previousValue = req.status,
      newValue = decision,
      reason = reviewNote,
      details = "$decision request ${req.requestCode} (${req.requestType})"
    )

    Result.success("Request ${req.requestCode} marked as $decision")
  }

  // ==========================================================================
  // User Moderation, Announcements, Sessions & Security
  // ==========================================================================
  suspend fun setUserBanStatus(targetLivoId: Long, ban: Boolean, reason: String): Result<String> = withContext(Dispatchers.IO) {
    val (actor, _) = requireActorAndPermission(EnterprisePermission.USER_MANAGEMENT).getOrElse {
      return@withContext Result.failure(it)
    }
    val target = userDao.getUserByLivoId(targetLivoId)
      ?: return@withContext Result.failure(IllegalArgumentException("User $targetLivoId not found"))
    if (target.role == UserRole.OFFICIAL && actor.role != UserRole.OFFICIAL) {
      return@withContext Result.failure(IllegalStateException("Protected Owner account cannot be banned."))
    }

    val prev = if (target.isBanned) "BANNED" else "ACTIVE"
    val next = if (ban) "BANNED" else "ACTIVE"
    userDao.updateUser(target.copy(isBanned = ban, banReason = if (ban) reason else null))
    onUserMutated(target.id)

    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = if (ban) "BAN_USER" else "UNBAN_USER",
      targetType = "USER",
      targetId = target.id,
      relatedAccountId = "LIVO:${target.livoId}",
      previousValue = prev,
      newValue = next,
      reason = reason,
      details = "${if (ban) "Banned" else "Restored"} user ${target.nickname} (${target.livoId})"
    )
    Result.success("User ${target.nickname} is now $next")
  }

  suspend fun publishInternalAnnouncement(title: String, content: String, targetRole: String = "ALL"): Result<String> =
    withContext(Dispatchers.IO) {
      val (actor, _) = requireActorAndPermission(EnterprisePermission.CREATE).getOrElse {
        return@withContext Result.failure(it)
      }
      val ann = InternalAnnouncementEntity(
        title = title.trim(),
        content = content.trim(),
        targetRole = targetRole,
        senderId = actor.id,
        senderName = actor.nickname
      )
      enterpriseDao.insertAnnouncement(ann)

      // Push internal notification to matching panel holders
      val panels = enterpriseDao.getAllPanels().filter {
        it.status == "ACTIVE" && (targetRole == "ALL" || it.panelType == targetRole)
      }.distinctBy { it.userId }
      panels.forEach { pnl ->
        socialDao.insertNotification(
          NotificationEntity(
            userId = pnl.userId,
            title = "Team Notice: ${ann.title}",
            content = ann.content,
            type = "ADMIN"
          )
        )
      }

      recordAudit(
        actorId = actor.id,
        actorName = actor.nickname,
        actorRole = actor.role.displayName,
        action = "PUBLISH_ANNOUNCEMENT",
        targetType = "ANNOUNCEMENT",
        targetId = ann.id,
        newValue = targetRole,
        reason = title,
        details = "Published announcement to $targetRole"
      )
      Result.success("Announcement published to ${panels.size} active panel members")
    }

  suspend fun recordLoginSession(
    user: UserEntity,
    isSuccess: Boolean = true,
    failureReason: String? = null
  ) = withContext(Dispatchers.IO) {
    if (isSuccess) {
      enterpriseDao.clearCurrentSessionFlag(user.id)
    }
    enterpriseDao.upsertLoginSession(
      LoginSessionEntity(
        userId = user.id,
        userLivoId = user.livoId,
        email = user.email,
        deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "Android Device" },
        clientIp = "local-session",
        isSuccess = isSuccess,
        failureReason = failureReason,
        isCurrent = isSuccess
      )
    )
  }

  // ==========================================================================
  // Owner 18-Metric Dashboard Aggregation (100% Real Database Metrics)
  // ==========================================================================
  suspend fun getOwnerDashboardMetrics(): OwnerDashboardMetrics = withContext(Dispatchers.IO) {
    val users = enterpriseDao.getAllUsersSnapshot()
    val panels = enterpriseDao.getAllPanels()
    val rooms = database.roomDao().getActiveRoomsSnapshot()
    val bds = enterpriseDao.getAllBdProfiles()
    val agencies = enterpriseDao.getAllAgenciesSnapshot()
    val hosts = enterpriseDao.getAllHostProfiles()
    val resellers = enterpriseDao.getAllResellerProfiles()
    val wallets = enterpriseDao.getAllWalletsSnapshot()
    val gifts = enterpriseDao.getAllGiftTransactionsSnapshot().filter { it.status == "COMPLETED" }
    val ledger = enterpriseDao.getAllLedgerEntries()
    val requests = enterpriseDao.getAllWorkflowRequests()
    val commissions = enterpriseDao.getAllCommissionRecords()
    val now = System.currentTimeMillis()
    val expiringThreshold = now + 72L * 3600_000L
    val currentUser = getCurrentUser()
    val unreadNotifs = currentUser?.let {
      enterpriseDao.getNotificationsForUser(it.id).count { n -> !n.isRead }
    } ?: 0

    OwnerDashboardMetrics(
      totalUsers = users.size,
      onlineUsers = users.count { it.isOnline },
      activePanelsCount = panels.count { it.status == "ACTIVE" },
      activeRoomsCount = rooms.size,
      totalBds = bds.size,
      totalAgencies = agencies.size,
      totalHosts = hosts.size,
      totalCoinResellers = resellers.count { !it.isSuperReseller },
      totalSuperResellers = resellers.count { it.isSuperReseller },
      totalUserCoins = wallets.sumOf { it.balance },
      totalResellerInventory = resellers.sumOf { it.availableCoinInventory },
      totalUserDiamonds = wallets.sumOf { it.diamondBalance },
      totalGiftVolumeCoins = gifts.sumOf { it.totalCoins },
      totalPlatformRevenue = ledger.filter { it.receiverBucket == FinancialBucket.PLATFORM_REVENUE.name && it.status == LedgerTxStatus.COMPLETED.name }.sumOf { it.amount },
      pendingRequestsCount = requests.count { it.status == "PENDING" || it.status == "ESCALATED" },
      pendingCommissions = commissions.filter { it.status == "PENDING" }.sumOf { it.commissionAmount },
      expiringPanelsSoonCount = panels.count { it.status == "ACTIVE" && it.expiresAt in (now + 1)..expiringThreshold },
      unreadNotificationsCount = unreadNotifs
    )
  }

  // ==========================================================================
  // 14-Type Filtered Report Generator
  // ==========================================================================
  suspend fun generateReport(query: ReportFilterQuery): GeneratedReportResult = withContext(Dispatchers.IO) {
    val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    val now = System.currentTimeMillis()
    val users = enterpriseDao.getAllUsersSnapshot()
    val userMap = users.associateBy { it.id }
    val panels = enterpriseDao.getAllPanels()
    val agencies = enterpriseDao.getAllAgenciesSnapshot()
    val bds = enterpriseDao.getAllBdProfiles()
    val hosts = enterpriseDao.getAllHostProfiles()
    val resellers = enterpriseDao.getAllResellerProfiles()
    val ledger = enterpriseDao.getAllLedgerEntries()
    val coinTxs = enterpriseDao.getAllCoinTransactionsSnapshot()
    val gifts = enterpriseDao.getAllGiftTransactionsSnapshot()
    val commissions = enterpriseDao.getAllCommissionRecords()
    val requests = enterpriseDao.getAllWorkflowRequests()
    val audits = enterpriseDao.getAllAuditLogsSnapshot()
    val logs = database.roomDao().getActivityLogsSince(0L)

    val dayStart = now - 86_400_000L
    val weekStart = now - 7L * 86_400_000L
    val monthStart = now - 30L * 86_400_000L

    fun inDateRange(ts: Long, minFloor: Long = 0L): Boolean {
      val effectiveFrom = maxOf(query.dateFrom, minFloor)
      return ts in effectiveFrom..query.dateTo
    }

    fun matchesStatus(status: String): Boolean =
      query.statusFilter.isBlank() || status.equals(query.statusFilter.trim(), ignoreCase = true)

    fun matchesUser(userId: String?, livoId: Long? = null): Boolean {
      if (query.userIdFilter.isBlank()) return true
      val f = query.userIdFilter.trim()
      return userId == f || livoId?.toString() == f || userMap[userId]?.livoId?.toString() == f
    }

    val headers: List<String>
    val rows: List<GeneratedReportRow>
    val summary: String

    when (query.reportType) {
      EnterpriseReportType.DAILY_SUMMARY,
      EnterpriseReportType.WEEKLY_PERFORMANCE,
      EnterpriseReportType.MONTHLY_REVENUE -> {
        val floor = when (query.reportType) {
          EnterpriseReportType.DAILY_SUMMARY -> dayStart
          EnterpriseReportType.WEEKLY_PERFORMANCE -> weekStart
          else -> monthStart
        }
        headers = listOf("Tx ID", "Type", "Actor / Bucket", "Amount", "Timestamp")
        val filtered = ledger.filter {
          inDateRange(it.timestamp, floor) &&
            matchesStatus(it.status) &&
            (query.transactionIdFilter.isBlank() || it.transactionId.contains(query.transactionIdFilter.trim(), true)) &&
            (query.userIdFilter.isBlank() || matchesUser(it.senderId) || matchesUser(it.receiverId))
        }
        rows = filtered.map {
          GeneratedReportRow(
            col1 = it.transactionId,
            col2 = it.transactionType,
            col3 = "${it.senderBucket} -> ${it.receiverBucket}",
            col4 = "${it.amount} ${it.currencyType}",
            col5 = "${it.status} • ${df.format(Date(it.timestamp))}"
          )
        }
        summary = "${filtered.size} ledger entries • Total Volume: ${filtered.sumOf { it.amount }}"
      }

      EnterpriseReportType.USER_ACTIVITY -> {
        headers = listOf("MILO ID", "Nickname", "Role", "Wealth / Charm", "Status")
        val filtered = users.filter {
          inDateRange(it.createdAt) &&
            matchesUser(it.id, it.livoId) &&
            matchesStatus(if (it.isBanned) "BANNED" else if (it.isOnline) "ONLINE" else "OFFLINE")
        }
        rows = filtered.map {
          GeneratedReportRow(
            col1 = it.livoId.toString(),
            col2 = it.nickname,
            col3 = it.role.displayName,
            col4 = "W:${it.wealthScore} / C:${it.charmScore}",
            col5 = if (it.isBanned) "BANNED" else if (it.isOnline) "ONLINE" else "OFFLINE"
          )
        }
        summary = "${filtered.size} registered users matched"
      }

      EnterpriseReportType.HOST_PERFORMANCE -> {
        headers = listOf("Host MILO ID", "Host Name", "Agency ID", "Verified Mins / Gifts", "Status")
        val filtered = hosts.filter { h ->
          matchesUser(h.hostUserId, h.hostLivoId) &&
            (query.agencyIdFilter.isBlank() || h.agencyId == query.agencyIdFilter.trim()) &&
            (query.bdIdFilter.isBlank() || h.bdId == query.bdIdFilter.trim()) &&
            matchesStatus(h.status)
        }
        rows = filtered.map { h ->
          val mins = logs.filter { it.isVerified && it.hostUserId == h.hostUserId && it.activityType == "HOST_SESSION" && inDateRange(it.endedAt) }
            .sumOf { it.durationSeconds } / 60L
          val dia = gifts.filter { it.status == "COMPLETED" && it.receiverId == h.hostUserId && inDateRange(it.timestamp) }
            .sumOf { it.diamondReward }
          GeneratedReportRow(
            col1 = h.hostLivoId.toString(),
            col2 = h.hostName,
            col3 = h.agencyId ?: "Unassigned",
            col4 = "${mins}m / ${dia} Diamonds",
            col5 = h.status
          )
        }
        summary = "${filtered.size} hosts analyzed"
      }

      EnterpriseReportType.AGENCY_PERFORMANCE -> {
        headers = listOf("Agency Code", "Name", "BD ID", "Members / Diamonds", "Status")
        val filtered = agencies.filter { a ->
          inDateRange(a.createdAt) &&
            (query.agencyIdFilter.isBlank() || a.id == query.agencyIdFilter.trim() || a.agencyCode.equals(query.agencyIdFilter.trim(), true)) &&
            (query.bdIdFilter.isBlank() || a.bdId == query.bdIdFilter.trim()) &&
            matchesStatus(a.status)
        }
        rows = filtered.map { a ->
          GeneratedReportRow(
            col1 = a.agencyCode,
            col2 = a.name,
            col3 = a.bdId ?: "DIRECT",
            col4 = "${a.totalMembers} Hosts / ${a.totalMonthlyDiamonds} 💎",
            col5 = a.status
          )
        }
        summary = "${filtered.size} agencies • Total Active Hosts: ${filtered.sumOf { it.totalMembers }}"
      }

      EnterpriseReportType.BD_PERFORMANCE -> {
        headers = listOf("BD ID", "Name", "Department", "Pending / Paid Comm", "Status")
        val filtered = bds.filter { b ->
          inDateRange(b.createdAt) &&
            (query.bdIdFilter.isBlank() || b.bdId == query.bdIdFilter.trim()) &&
            matchesUser(b.userId, b.userLivoId) &&
            matchesStatus(b.status)
        }
        rows = filtered.map { b ->
          GeneratedReportRow(
            col1 = b.bdId,
            col2 = b.name + if (b.isLeader) " (Leader)" else "",
            col3 = b.departmentId,
            col4 = "Pend:${b.pendingCommission} / Paid:${b.totalPaidOut}",
            col5 = b.status
          )
        }
        summary = "${filtered.size} BD accounts"
      }

      EnterpriseReportType.COIN_RESELLER_SALES -> {
        headers = listOf("Order Ref", "Reseller -> User", "Coins Delivered", "Status", "Timestamp")
        val sales = ledger.filter {
          it.transactionType == "RESELLER_SALE" &&
            inDateRange(it.timestamp) &&
            matchesStatus(it.status) &&
            (query.transactionIdFilter.isBlank() || it.transactionId.contains(query.transactionIdFilter.trim(), true)) &&
            (query.userIdFilter.isBlank() || matchesUser(it.senderId) || matchesUser(it.receiverId))
        }
        rows = sales.map { s ->
          GeneratedReportRow(
            col1 = s.transactionId,
            col2 = "${userMap[s.senderId]?.livoId ?: s.senderId} -> ${userMap[s.receiverId]?.livoId ?: s.receiverId}",
            col3 = "${s.amount} Coins",
            col4 = s.status,
            col5 = df.format(Date(s.timestamp))
          )
        }
        summary = "${sales.size} reseller deliveries • ${sales.sumOf { it.amount }} Total Coins"
      }

      EnterpriseReportType.SUPER_RESELLER_SUMMARY -> {
        headers = listOf("Reseller ID", "Name (Tier)", "Available Inv", "Distributed", "Orders (Ok/Fail)")
        val filtered = resellers.filter {
          inDateRange(it.createdAt) && matchesUser(it.userId, it.userLivoId) && matchesStatus(it.status)
        }
        rows = filtered.map { r ->
          GeneratedReportRow(
            col1 = r.resellerId,
            col2 = "${r.name} (${if (r.isSuperReseller) "Super" else "Reseller"})",
            col3 = r.availableCoinInventory.toString(),
            col4 = r.totalDistributedCoins.toString(),
            col5 = "${r.successfulOrders} / ${r.failedOrders}"
          )
        }
        summary = "${filtered.size} resellers • Available Inventory: ${filtered.sumOf { it.availableCoinInventory }}"
      }

      EnterpriseReportType.COMMISSION_REPORT -> {
        headers = listOf("Source Tx", "Beneficiary (Role)", "Plan", "Base -> Comm", "Status")
        val filtered = commissions.filter { c ->
          inDateRange(c.createdAt) &&
            matchesUser(c.beneficiaryUserId, c.beneficiaryLivoId) &&
            (query.transactionIdFilter.isBlank() || c.sourceTransactionId.contains(query.transactionIdFilter.trim(), true)) &&
            matchesStatus(c.status)
        }
        rows = filtered.map { c ->
          GeneratedReportRow(
            col1 = c.sourceTransactionId,
            col2 = "ID:${c.beneficiaryLivoId} (${c.beneficiaryRole})",
            col3 = c.planName,
            col4 = "${c.baseAmount} -> ${c.commissionAmount}",
            col5 = c.status
          )
        }
        summary = "${filtered.size} commission records • Total Accrued: ${filtered.sumOf { it.commissionAmount }}"
      }

      EnterpriseReportType.TRANSACTION_LEDGER -> {
        headers = listOf("Tx ID", "Type", "User / Buckets", "Amount", "Status & Date")
        val filtered = coinTxs.filter { t ->
          inDateRange(t.timestamp) &&
            matchesUser(t.userId) &&
            (query.transactionIdFilter.isBlank() || t.transactionId.contains(query.transactionIdFilter.trim(), true)) &&
            matchesStatus(t.status)
        }
        rows = filtered.map { t ->
          GeneratedReportRow(
            col1 = t.transactionId,
            col2 = t.type,
            col3 = userMap[t.userId]?.nickname ?: t.userId,
            col4 = "${t.amount} Coins",
            col5 = "${t.status} • ${df.format(Date(t.timestamp))}"
          )
        }
        summary = "${filtered.size} wallet coin transactions"
      }

      EnterpriseReportType.PANEL_ASSIGNMENT_EXPIRY -> {
        headers = listOf("Panel ID", "User (MILO ID)", "Role Level", "Expiry", "Status")
        val filtered = panels.filter { p ->
          inDateRange(p.createdAt) &&
            (query.panelIdFilter.isBlank() || p.panelId.contains(query.panelIdFilter.trim(), true)) &&
            matchesUser(p.userId, p.userLivoId) &&
            matchesStatus(p.status)
        }
        rows = filtered.map { p ->
          GeneratedReportRow(
            col1 = p.panelId,
            col2 = "${p.userName} (${p.userLivoId})",
            col3 = "L${p.hierarchyLevel} ${p.panelType}",
            col4 = if (p.expiresAt <= 0L) "Permanent" else df.format(Date(p.expiresAt)),
            col5 = p.status
          )
        }
        summary = "${filtered.size} panels (${filtered.count { it.status == "ACTIVE" }} active, ${filtered.count { it.status == "EXPIRED" }} expired)"
      }

      EnterpriseReportType.REQUEST_APPROVAL -> {
        headers = listOf("Req Code", "Type", "Requester", "Target / Amount", "Status")
        val filtered = requests.filter { r ->
          inDateRange(r.createdAt) &&
            matchesUser(r.requesterId, r.requesterLivoId) &&
            matchesStatus(r.status)
        }
        rows = filtered.map { r ->
          GeneratedReportRow(
            col1 = r.requestCode,
            col2 = r.requestType,
            col3 = "${r.requesterName} (${r.requesterLivoId})",
            col4 = "${r.targetLabel} • ${r.amount}",
            col5 = r.status
          )
        }
        summary = "${filtered.size} workflow requests (${filtered.count { it.status == "PENDING" }} pending)"
      }

      EnterpriseReportType.MODERATION_SECURITY_AUDIT -> {
        headers = listOf("Action", "Actor (Role)", "Target", "Prev -> New", "Timestamp")
        val filtered = audits.filter { a ->
          inDateRange(a.timestamp) &&
            matchesUser(a.actorId) &&
            (query.panelIdFilter.isBlank() || a.targetId.contains(query.panelIdFilter.trim(), true)) &&
            matchesStatus(a.action)
        }
        rows = filtered.map { a ->
          GeneratedReportRow(
            col1 = a.action,
            col2 = "${a.actorName} (${a.actorRole})",
            col3 = "${a.targetType}/${a.targetId.take(12)}",
            col4 = if (a.previousValue.isNotBlank() || a.newValue.isNotBlank()) "${a.previousValue} -> ${a.newValue}" else a.details.take(28),
            col5 = df.format(Date(a.timestamp))
          )
        }
        summary = "${filtered.size} immutable audit entries"
      }
    }

    GeneratedReportResult(
      reportType = query.reportType,
      headers = headers,
      rows = rows,
      summaryText = summary
    )
  }

  // ==========================================================================
  // Database Backup Snapshot (Owner Only, Sanitized - No Passwords/Tokens)
  // ==========================================================================
  suspend fun exportSanitizedDatabaseBackupJson(): Result<String> = withContext(Dispatchers.IO) {
    val (actor, _) = requireActorAndPermission(EnterprisePermission.EXPORT, minimumLevelAllowed = 1).getOrElse {
      return@withContext Result.failure(it)
    }
    if (actor.role != UserRole.OFFICIAL) {
      return@withContext Result.failure(IllegalStateException("Only Official Owner can export system backup snapshots."))
    }

    val root = JSONObject().apply {
      put("exportedAt", System.currentTimeMillis())
      put("exportedBy", "${actor.nickname} (${actor.livoId})")
      put("usersCount", enterpriseDao.getAllUsersSnapshot().size)
      put("panelsCount", enterpriseDao.getAllPanels().size)
      put("agenciesCount", enterpriseDao.getAllAgenciesSnapshot().size)
      put("ledgerEntriesCount", enterpriseDao.getAllLedgerEntries().size)
      put("commissionPlansCount", enterpriseDao.observeCommissionPlans().firstOrNull()?.size ?: 0)
      put("workflowRequestsCount", enterpriseDao.getAllWorkflowRequests().size)
      put("auditLogsCount", enterpriseDao.getAllAuditLogsSnapshot().size)

      val panelArr = JSONArray()
      enterpriseDao.getAllPanels().forEach { p ->
        panelArr.put(JSONObject().apply {
          put("panelId", p.panelId)
          put("accountId", p.accountId)
          put("userLivoId", p.userLivoId)
          put("panelType", p.panelType)
          put("status", p.status)
          put("expiresAt", p.expiresAt)
        })
      }
      put("panels", panelArr)
    }

    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = "EXPORT_DATABASE_BACKUP",
      targetType = "SYSTEM_BACKUP",
      targetId = "livo_production.db",
      reason = "Owner disaster recovery snapshot",
      details = "Generated sanitized enterprise JSON backup snapshot"
    )
    Result.success(root.toString(2))
  }

  // ==========================================================================
  // Auto 5-Digit Agency Code, Agency Edit/Leave & Agency Details
  // ==========================================================================
  suspend fun generateUnique5DigitAgencyCode(
    agencyId: String,
    agencyName: String,
    ownerUid: String
  ): Result<String> = withContext(Dispatchers.IO) {
    repeat(30) {
      val candidate = (10000..99999).random().toString()
      val existsLocally = socialDao.getAgencyByCode(candidate) != null
      if (!existsLocally) {
        val reservedCloud = cloudWriters()?.reserveUniqueAgencyCodeInCloud(
          code = candidate,
          agencyId = agencyId,
          agencyName = agencyName.ifBlank { "MILO Partner Agency" },
          ownerUid = ownerUid
        )?.getOrDefault(false) ?: true
        if (reservedCloud) {
          return@withContext Result.success(candidate)
        }
      }
    }
    Result.failure(IllegalStateException("Unable to allocate unique 5-digit agency code. Please try again."))
  }

  suspend fun editAgencyProfile(
    agencyId: String,
    newName: String,
    newLogoUrl: String,
    newDescription: String
  ): Result<AgencyEntity> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Authentication required."))
    val agency = socialDao.getAgencyById(agencyId)
      ?: return@withContext Result.failure(IllegalArgumentException("Agency not found."))
    val isPrivileged = agency.ownerId == actor.id || actor.role in setOf(UserRole.OFFICIAL, UserRole.SUPER_ADMIN, UserRole.MANAGER)
    if (!isPrivileged) {
      return@withContext Result.failure(IllegalStateException("Only the agency owner or an Official admin can edit this agency."))
    }

    val cleanName = newName.trim().ifBlank { agency.name }
    if (cleanName.length < 2) {
      return@withContext Result.failure(IllegalArgumentException("Agency name must be at least 2 characters."))
    }
    if (!cleanName.equals(agency.name, ignoreCase = true) && socialDao.getAgencyByName(cleanName) != null) {
      return@withContext Result.failure(IllegalArgumentException("An agency named '$cleanName' already exists."))
    }

    val finalLogo = newLogoUrl.trim().ifBlank { agency.logoUrl }
    val updated = agency.copy(
      name = cleanName,
      logoUrl = finalLogo,
      logoBase64 = if (finalLogo.startsWith("data:image/", ignoreCase = true)) finalLogo else agency.logoBase64,
      description = newDescription.trim().ifBlank { agency.description }
    )
    socialDao.insertAgency(updated)
    cloudWriters()?.syncAgency(updated)
    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = "EDIT_AGENCY_PROFILE",
      targetType = "AGENCY",
      targetId = agencyId,
      previousValue = agency.name,
      newValue = updated.name,
      reason = "Owner/Admin agency profile update",
      details = "Updated agency ${updated.name} (${updated.agencyCode})"
    )
    Result.success(updated)
  }

  suspend fun leaveAgencyAsHost(agencyId: String): Result<String> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Authentication required."))
    val agency = socialDao.getAgencyById(agencyId)
      ?: return@withContext Result.failure(IllegalArgumentException("Agency not found."))
    if (agency.ownerId == actor.id) {
      return@withContext Result.failure(IllegalStateException("Agency owners cannot leave their own agency. Transfer ownership first."))
    }
    val member = socialDao.getAgencyMemberRecord(agencyId, actor.id)
      ?: return@withContext Result.failure(IllegalArgumentException("You are not a member of this agency."))
    if (member.status != "ACTIVE") {
      return@withContext Result.failure(IllegalStateException("Membership is already ${member.status}."))
    }

    val now = System.currentTimeMillis()
    socialDao.insertAgencyMember(member.copy(status = "LEFT", leftAt = now))
    val activeCnt = socialDao.getActiveMemberCount(agencyId)
    val updatedAgency = agency.copy(totalMembers = activeCnt)
    socialDao.updateAgency(updatedAgency)
    cloudWriters()?.syncAgency(updatedAgency)

    enterpriseDao.getHostByUserId(actor.id)?.let { hp ->
      if (hp.agencyId == agencyId) {
        enterpriseDao.upsertHostProfile(hp.copy(agencyId = null))
      }
    }

    val ownerNotif = NotificationEntity(
      userId = agency.ownerId,
      title = "Host Left Agency",
      content = "${actor.nickname} (MILO ${actor.livoId}) left ${agency.name}.",
      type = "ADMIN"
    )
    socialDao.insertNotification(ownerNotif)
    cloudWriters()?.syncNotification(ownerNotif)

    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = "HOST_LEAVE_AGENCY",
      targetType = "AGENCY_MEMBER",
      targetId = "$agencyId:${actor.id}",
      previousValue = "ACTIVE",
      newValue = "LEFT",
      reason = "Host voluntarily left agency",
      details = "${actor.nickname} left agency ${agency.name}"
    )
    Result.success("You have left ${agency.name}.")
  }

  data class AgencyDetailsSnapshot(
    val agency: AgencyEntity,
    val members: List<AgencyMemberEntity>,
    val liveRoomsSorted: List<RoomEntity>
  )

  suspend fun getAgencyDetailsSnapshot(agencyId: String): AgencyDetailsSnapshot? = withContext(Dispatchers.IO) {
    val agency = socialDao.getAgencyById(agencyId) ?: return@withContext null
    val members = socialDao.observeAgencyMembers(agencyId).firstOrNull().orEmpty()
    val memberIds = (members.map { it.userId } + agency.ownerId).toSet()
    val liveRooms = database.roomDao().getActiveRoomsSnapshot()
      .filter { it.ownerId in memberIds }
      .sortedByDescending { it.listenersCount }
    AgencyDetailsSnapshot(
      agency = agency,
      members = members,
      liveRoomsSorted = liveRooms
    )
  }

  // ==========================================================================
  // Panel Invitation & Acceptance Workflow (SEND MANAGER/SUPER_ADMIN/BD/AGENCY/RESELLER)
  // ==========================================================================
  private suspend fun resolveUserByLivoIdLocalOrCloud(livoId: Long): UserEntity? {
    userDao.getUserByLivoId(livoId)?.let { return it }
    val firestore = cloudWriters()?.dbPublic() ?: return null
    val doc = runCatching {
      firestore.collection("public_profiles")
        .whereEqualTo("livoId", livoId)
        .limit(1)
        .get()
        .await()
        .documents
        .firstOrNull()
    }.getOrNull() ?: return null
    val parsed = com.example.data.remote.cloud.FirestoreMappers.userFromDoc(doc) ?: return null
    userDao.insertUser(parsed)
    return parsed
  }

  suspend fun sendPanelInvitation(
    targetLivoId: Long,
    panelType: PanelType,
    requestedPermissions: Set<EnterprisePermission>,
    durationDays: Int,
    coinAllocationLimit: Long = 0L,
    agencyName: String = "",
    regionCountryCode: String = "",
    note: String = ""
  ): Result<PanelInvitationEntity> = withContext(Dispatchers.IO) {
    val (actor, actorPanel) = requireActorAndPermission(EnterprisePermission.CREATE).getOrElse {
      return@withContext Result.failure(it)
    }
    val managerInvitingAssistant =
      actorPanel.panelType == PanelType.MANAGER.name && panelType == PanelType.ASSISTANT_OFFICIAL
    if (actor.role != UserRole.OFFICIAL && !managerInvitingAssistant && panelType.hierarchyLevel <= actorPanel.hierarchyLevel) {
      return@withContext Result.failure(
        IllegalStateException("Hierarchy violation: ${actorPanel.panelType} cannot invite equal or higher panel ${panelType.displayName}.")
      )
    }
    val targetUser = resolveUserByLivoIdLocalOrCloud(targetLivoId)
      ?: return@withContext Result.failure(IllegalArgumentException("Registered user with MILO ID $targetLivoId not found."))

    if ((targetUser.isPrimarySuperOfficialId() || targetUser.role == UserRole.OFFICIAL) && !actor.isSuperOfficialAdmin()) {
      return@withContext Result.failure(IllegalStateException("Protected Super Official Admin cannot be invited or downgraded."))
    }

    val actorPerms = if (actor.role == UserRole.OFFICIAL) EnterprisePermission.ALL else EnterprisePermission.fromCsv(actorPanel.permissionsCsv)
    val validPerms = validateChildPermissionsAgainstParent(actorPerms, requestedPermissions)
      .getOrElse { return@withContext Result.failure(it) }

    val validatedDays = PanelDurationPolicy.validateDuration(actor, actorPanel, durationDays)
      .getOrElse { return@withContext Result.failure(it) }

    val now = System.currentTimeMillis()
    val invId = "INV-${UUID.randomUUID().toString().take(10).uppercase()}"
    var generatedAgencyCode = ""
    val cleanAgencyName = agencyName.trim()
    if (panelType == PanelType.AGENCY || panelType == PanelType.AGENCY_LEADER) {
      generatedAgencyCode = generateUnique5DigitAgencyCode(
        agencyId = "AGY-$invId",
        agencyName = cleanAgencyName.ifBlank { "${targetUser.nickname}'s Agency" },
        ownerUid = targetUser.id
      ).getOrElse { return@withContext Result.failure(it) }
    }

    val vipCap = when (panelType) {
      PanelType.OFFICIAL -> 7
      PanelType.ASSISTANT_OFFICIAL -> 3
      PanelType.MANAGER -> 5
      PanelType.SUPER_ADMIN -> 4
      PanelType.BD, PanelType.BD_LEADER -> 3
      else -> 0
    }

    val inv = PanelInvitationEntity(
      invitationId = invId,
      senderUserId = actor.id,
      senderLivoId = actor.livoId,
      senderName = actor.nickname,
      targetUserId = targetUser.id,
      targetLivoId = targetUser.livoId,
      targetName = targetUser.nickname,
      targetAvatar = targetUser.avatarUrl,
      panelType = panelType.name,
      hierarchyLevel = panelType.hierarchyLevel,
      permissionsCsv = EnterprisePermission.toCsv(validPerms),
      durationDays = validatedDays,
      coinAllocationLimit = coinAllocationLimit.coerceAtLeast(0L),
      vipMaxLevelAllowed = vipCap,
      agencyName = cleanAgencyName.ifBlank { if (panelType == PanelType.AGENCY) "${targetUser.nickname}'s Agency" else "" },
      agencyCode = generatedAgencyCode,
      regionCountryCode = regionCountryCode.trim(),
      note = note.trim(),
      status = "PENDING",
      createdAt = now,
      respondedAt = 0L,
      expiresAt = now + 7L * 86_400_000L
    )

    upgradeDao.upsertInvitation(inv)
    cloudWriters()?.syncPanelInvitation(inv)

    val notif = NotificationEntity(
      userId = targetUser.id,
      title = "Official Panel Invitation: ${panelType.displayName}",
      content = "${actor.nickname} (MILO ${actor.livoId}) invited you to activate ${panelType.displayName}" +
        (if (generatedAgencyCode.isNotBlank()) " • Agency Code: $generatedAgencyCode" else "") +
        " • Ref: $invId",
      type = "PANEL_INVITATION"
    )
    socialDao.insertNotification(notif)
    cloudWriters()?.syncNotification(notif)

    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = "SEND_PANEL_INVITATION",
      targetType = "PANEL_INVITATION",
      targetId = invId,
      relatedAccountId = targetUser.id,
      newValue = "${panelType.name} -> LIVO:${targetUser.livoId}",
      reason = note.ifBlank { "Panel invitation sent" },
      details = "Sent ${panelType.displayName} invitation ($invId) to ${targetUser.nickname}"
    )
    Result.success(inv)
  }

  suspend fun respondToPanelInvitation(invitationId: String, accept: Boolean): Result<String> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Authentication required."))
    val inv = upgradeDao.getInvitationById(invitationId)
      ?: return@withContext Result.failure(IllegalArgumentException("Invitation not found."))
    if (inv.targetUserId != actor.id && !actor.isSuperOfficialAdmin()) {
      return@withContext Result.failure(IllegalStateException("Only the invited user can respond to this invitation."))
    }
    if (inv.status != "PENDING") {
      return@withContext Result.failure(IllegalStateException("Invitation already ${inv.status}."))
    }
    val now = System.currentTimeMillis()
    if (inv.expiresAt in 1L until now) {
      val expired = inv.copy(status = "EXPIRED", respondedAt = now)
      upgradeDao.upsertInvitation(expired)
      cloudWriters()?.syncPanelInvitation(expired)
      return@withContext Result.failure(IllegalStateException("This panel invitation has expired."))
    }

    if (!accept) {
      val rejected = inv.copy(status = "REJECTED", respondedAt = now)
      upgradeDao.upsertInvitation(rejected)
      cloudWriters()?.syncPanelInvitation(rejected)

      val senderNotif = NotificationEntity(
        userId = inv.senderUserId,
        title = "Panel Invitation Rejected",
        content = "${actor.nickname} (MILO ${actor.livoId}) declined your ${inv.panelType} invitation ($invitationId).",
        type = "ADMIN"
      )
      socialDao.insertNotification(senderNotif)
      cloudWriters()?.syncNotification(senderNotif)

      recordAudit(
        actorId = actor.id,
        actorName = actor.nickname,
        actorRole = actor.role.displayName,
        action = "REJECT_PANEL_INVITATION",
        targetType = "PANEL_INVITATION",
        targetId = invitationId,
        previousValue = "PENDING",
        newValue = "REJECTED",
        details = "Declined invitation $invitationId"
      )
      return@withContext Result.success("Invitation declined.")
    }

    val panelType = runCatching { PanelType.valueOf(inv.panelType) }.getOrElse { PanelType.AGENCY }
    val validPerms = EnterprisePermission.fromCsv(inv.permissionsCsv)

    // Defense-in-depth: clamp non-Official invitations to <= 30 days on acceptance
    val senderUser = userDao.getUserById(inv.senderUserId)
    val effectiveDuration = if (PanelDurationPolicy.isOfficialAuthority(senderUser)) {
      inv.durationDays
    } else {
      inv.durationDays.coerceIn(1, PanelDurationPolicy.MAX_RESTRICTED_DAYS)
    }

    val acceptedInv = inv.copy(status = "ACCEPTED", respondedAt = now)
    upgradeDao.upsertInvitation(acceptedInv)
    cloudWriters()?.syncPanelInvitation(acceptedInv)

    // Activate EnterprisePanelEntity using panelId == inv.invitationId (matches Firestore rule!)
    val panelExp = PanelDurationPolicy.computeExpiryMillis(now, effectiveDuration)
    val activatedPanel = EnterprisePanelEntity(
      panelId = inv.invitationId,
      accountId = "ACC-${actor.livoId}-L${panelType.hierarchyLevel}",
      userId = actor.id,
      userLivoId = actor.livoId,
      userName = actor.nickname,
      userAvatar = actor.avatarUrl,
      parentPanelId = "PNL-INV-${inv.senderLivoId}",
      parentUserId = inv.senderUserId,
      departmentId = "GLOBAL",
      panelType = panelType.name,
      hierarchyLevel = panelType.hierarchyLevel,
      permissionsCsv = inv.permissionsCsv,
      createdAt = now,
      expiresAt = panelExp,
      durationDays = inv.durationDays,
      status = "ACTIVE",
      maxAccountLimit = 0,
      coinInventoryLimit = inv.coinAllocationLimit,
      notes = inv.note,
      createdBy = "${inv.senderName} (${inv.senderLivoId})"
    )
    enterpriseDao.upsertPanel(activatedPanel)
    cloudWriters()?.syncEnterprisePanel(activatedPanel)
    cloudWriters()?.syncAdminAccount(activatedPanel, actor, validPerms)

    if (actor.role != UserRole.OFFICIAL && panelType.linkedRole.levelPriority > actor.role.levelPriority) {
      val updatedActor = actor.copy(role = panelType.linkedRole)
      userDao.updateUser(updatedActor)
      onUserMutated(updatedActor.id)
    }

    when (panelType) {
      PanelType.BD, PanelType.BD_LEADER -> {
        val bd = BdProfileEntity(
          bdId = "BD-${actor.livoId}",
          userId = actor.id,
          userLivoId = actor.livoId,
          name = actor.nickname,
          panelId = activatedPanel.panelId,
          isLeader = panelType == PanelType.BD_LEADER,
          assignedAdminUserId = inv.senderUserId,
          departmentId = "GLOBAL",
          status = "ACTIVE"
        )
        enterpriseDao.upsertBdProfile(bd)
        cloudWriters()?.syncBdProfile(bd)
      }
      PanelType.AGENCY, PanelType.AGENCY_LEADER -> {
        val agencyId = "AGY-${inv.invitationId}"
        val code = inv.agencyCode.ifBlank {
          generateUnique5DigitAgencyCode(agencyId, inv.agencyName.ifBlank { "${actor.nickname}'s Agency" }, actor.id)
            .getOrElse { (10000..99999).random().toString() }
        }
        val ag = AgencyEntity(
          id = agencyId,
          agencyCode = code,
          name = inv.agencyName.ifBlank { "${actor.nickname}'s Agency" },
          ownerId = actor.id,
          ownerLivoId = actor.livoId,
          ownerName = actor.nickname,
          bdId = "BD-${inv.senderLivoId}",
          description = inv.note.ifBlank { "Verified MILO Partner Agency" },
          status = "ACTIVE",
          validityDays = inv.durationDays,
          expiresAt = panelExp,
          totalMembers = 1,
          createdAt = now
        )
        socialDao.insertAgency(ag)
        socialDao.insertAgencyMember(
          AgencyMemberEntity(
            agencyId = ag.id,
            userId = actor.id,
            userLivoId = actor.livoId,
            userName = actor.nickname,
            userAvatar = actor.avatarUrl,
            roleInAgency = "Owner",
            status = "ACTIVE",
            joinedAt = now
          )
        )
        cloudWriters()?.syncAgency(ag)
      }
      PanelType.COIN_RESELLER, PanelType.SUPER_COIN_RESELLER -> {
        val existingReseller = enterpriseDao.getResellerByUserId(actor.id)
        val rsl = (existingReseller ?: ResellerProfileEntity(
          resellerId = "RSL-${actor.livoId}",
          userId = actor.id,
          userLivoId = actor.livoId,
          name = actor.nickname,
          panelId = activatedPanel.panelId,
          assignedAdminUserId = inv.senderUserId,
          avatarUrl = actor.photoBase64.ifBlank { actor.avatarUrl },
          paymentMethods = "Bank Transfer, USDT, Mobile Wallet"
        )).copy(
          panelId = activatedPanel.panelId,
          isSuperReseller = panelType == PanelType.SUPER_COIN_RESELLER,
          assignedCoinLimit = inv.coinAllocationLimit,
          status = "ACTIVE",
          avatarUrl = actor.photoBase64.ifBlank { actor.avatarUrl }
        )
        enterpriseDao.upsertResellerProfile(rsl)
        cloudWriters()?.syncResellerProfile(rsl)
      }
      PanelType.MANAGER -> {
        database.platformUpgradeDao().upsertManagerPermission(
          ManagerRolePermissionEntity(
            userId = actor.id,
            userLivoId = actor.livoId,
            userName = actor.nickname,
            managerRole = "MANAGER",
            canManageFrames = true,
            canManageBubbles = true,
            canManageSoundWaves = true,
            canManageBadges = true,
            canManageMedia = true,
            canManageGames = true,
            canManageEmojis = true,
            canManageLevels = true,
            canManageThemes = true,
            canManageLanguages = true,
            canManageAuth = false,
            isEnabled = true,
            grantedBy = inv.senderName,
            updatedAt = now
          )
        )
      }
      else -> {}
    }

    val senderNotif = NotificationEntity(
      userId = inv.senderUserId,
      title = "Panel Invitation Accepted",
      content = "${actor.nickname} (MILO ${actor.livoId}) accepted and activated ${panelType.displayName}.",
      type = "ADMIN"
    )
    socialDao.insertNotification(senderNotif)
    cloudWriters()?.syncNotification(senderNotif)

    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = "ACCEPT_PANEL_INVITATION",
      targetType = "ENTERPRISE_PANEL",
      targetId = activatedPanel.panelId,
      relatedAccountId = inv.senderUserId,
      previousValue = "PENDING",
      newValue = "ACTIVE (${panelType.name})",
      details = "${actor.nickname} accepted ${panelType.displayName} invitation"
    )
    Result.success("${panelType.displayName} activated!")
  }

  suspend fun cancelPanelInvitation(invitationId: String): Result<String> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val inv = upgradeDao.getInvitationById(invitationId)
      ?: return@withContext Result.failure(IllegalArgumentException("Invitation not found"))
    if (inv.senderUserId != actor.id && !actor.isSuperOfficialAdmin()) {
      return@withContext Result.failure(IllegalStateException("Only the sender or Super Official can cancel this invitation."))
    }
    if (inv.status != "PENDING") {
      return@withContext Result.failure(IllegalStateException("Cannot cancel invitation with status ${inv.status}"))
    }
    val updated = inv.copy(status = "CANCELLED", respondedAt = System.currentTimeMillis())
    upgradeDao.upsertInvitation(updated)
    cloudWriters()?.syncPanelInvitation(updated)
    Result.success("Invitation cancelled.")
  }

  // ==========================================================================
  // Super Official VIP Ceiling Override (1-7)
  // ==========================================================================
  suspend fun setAdminVipCeilingOverride(targetLivoId: Long, maxVipLevel: Int): Result<VipCeilingOverrideEntity> =
    withContext(Dispatchers.IO) {
      val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
      if (!actor.isSuperOfficialAdmin() && actor.role != UserRole.OFFICIAL) {
        return@withContext Result.failure(IllegalStateException("Only Super Official Admin can grant VIP 1–7 overrides."))
      }
      val target = resolveUserByLivoIdLocalOrCloud(targetLivoId)
        ?: return@withContext Result.failure(IllegalArgumentException("User MILO $targetLivoId not found"))
      val safeCap = maxVipLevel.coerceIn(1, 7)
      val entity = VipCeilingOverrideEntity(
        userId = target.id,
        panelType = target.role.name,
        maxVipLevel = safeCap,
        grantedByOfficialUid = actor.id,
        updatedAt = System.currentTimeMillis()
      )
      upgradeDao.upsertVipOverride(entity)
      cloudWriters()?.syncVipCeilingOverride(entity)
      recordAudit(
        actorId = actor.id,
        actorName = actor.nickname,
        actorRole = actor.role.displayName,
        action = "SET_VIP_CEILING_OVERRIDE",
        targetType = "VIP_CEILING",
        targetId = target.id,
        newValue = "VIP 1..$safeCap",
        reason = "Super Official VIP ceiling override",
        details = "Allowed ${target.nickname} (MILO ${target.livoId}) to assign up to VIP $safeCap"
      )
      Result.success(entity)
    }

  // ==========================================================================
  // LIVO Reels Moderation (Official, Manager, Authorized Admin)
  // ==========================================================================
  suspend fun moderateDeleteReel(reelId: String, reason: String): Result<Unit> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
    val isAllowed = actor.isSuperOfficialAdmin() ||
      actor.role == UserRole.OFFICIAL ||
      actor.role == UserRole.MANAGER ||
      actor.role == UserRole.SUPER_ADMIN ||
      database.platformUpgradeDao().getManagerPermissionForUser(actor.id)?.canManageMedia == true
    if (!isAllowed) {
      return@withContext Result.failure(IllegalStateException("Permission denied: Reels moderation requires Official, Manager, or Super Admin."))
    }

    val cleanReason = reason.trim().ifBlank { "Community guidelines moderation" }
    val reel = database.mediaStoriesDao().getReelById(reelId)
      ?: return@withContext Result.failure(IllegalArgumentException("Reel not found"))

    val creator = userDao.getUserById(reel.creatorId)
    database.mediaStoriesDao().deleteReel(reelId)
    cloudWriters()?.deleteReelFromCloud(reelId)

    val modLog = ReelModerationLogEntity(
      reelId = reelId,
      creatorId = reel.creatorId,
      creatorLivoId = creator?.livoId ?: 0L,
      creatorName = reel.creatorName,
      actorUserId = actor.id,
      actorRole = actor.role.displayName,
      action = "DELETE",
      reason = cleanReason
    )
    upgradeDao.insertReelModerationLog(modLog)
    cloudWriters()?.syncReelModerationLog(modLog)

    val notif = NotificationEntity(
      userId = reel.creatorId,
      title = "MILO Moment Removed",
      content = "Your MILO post was removed by moderation (${actor.role.displayName}). Reason: $cleanReason",
      type = "ADMIN"
    )
    socialDao.insertNotification(notif)
    cloudWriters()?.syncNotification(notif)

    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = "MODERATE_DELETE_REEL",
      targetType = "REEL",
      targetId = reelId,
      relatedAccountId = reel.creatorId,
      reason = cleanReason,
      details = "Moderated & deleted reel $reelId from ${reel.creatorName}"
    )
    Result.success(Unit)
  }

  // ==========================================================================
  // Admin Targets & Real USD ($) Analytics
  // ==========================================================================
  suspend fun assignAdminTarget(
    assigneeLivoId: Long,
    panelType: PanelType,
    periodKey: String,
    targetUsdDollars: Double,
    targetDiamonds: Long
  ): Result<AdminTargetEntity> = withContext(Dispatchers.IO) {
    val (actor, actorPanel) = requireActorAndPermission(EnterprisePermission.EDIT).getOrElse {
      return@withContext Result.failure(it)
    }
    if (actor.role != UserRole.OFFICIAL && actorPanel.panelType != PanelType.MANAGER.name) {
      return@withContext Result.failure(IllegalStateException("Only Official or Manager can assign targets."))
    }
    val targetUser = resolveUserByLivoIdLocalOrCloud(assigneeLivoId)
      ?: return@withContext Result.failure(IllegalArgumentException("Assignee MILO $assigneeLivoId not found"))
    val cents = (targetUsdDollars * 100.0).toLong().coerceAtLeast(0L)
    val now = System.currentTimeMillis()
    val entity = AdminTargetEntity(
      targetId = "TGT-${targetUser.livoId}-${periodKey.trim().ifBlank { "MONTHLY" }}",
      assigneeUserId = targetUser.id,
      assigneeLivoId = targetUser.livoId,
      assigneeName = targetUser.nickname,
      panelType = panelType.name,
      periodKey = periodKey.trim().ifBlank { "MONTHLY" },
      targetUsdCents = cents,
      achievedUsdCents = 0L,
      targetDiamonds = targetDiamonds.coerceAtLeast(0L),
      achievedDiamonds = 0L,
      assignedByUid = actor.id,
      status = "ACTIVE",
      updatedAt = now
    )
    upgradeDao.upsertTarget(entity)
    cloudWriters()?.syncAdminTarget(entity)
    recordAudit(
      actorId = actor.id,
      actorName = actor.nickname,
      actorRole = actor.role.displayName,
      action = "ASSIGN_ADMIN_TARGET",
      targetType = "ADMIN_TARGET",
      targetId = entity.targetId,
      newValue = "$$targetUsdDollars / $targetDiamonds Diamonds",
      details = "Assigned target to ${targetUser.nickname} (${targetUser.livoId})"
    )
    Result.success(entity)
  }

  data class UsdAnalyticsSummary(
    val grossRevenueUsd: Double,
    val dailyRevenueUsd: Double,
    val monthlyRevenueUsd: Double,
    val pendingPayoutUsd: Double,
    val totalPaidOutUsd: Double,
    val netMarginUsd: Double,
    val coinsPerUsdRate: Long
  )

  suspend fun getUsdAnalyticsSummary(): UsdAnalyticsSummary = withContext(Dispatchers.IO) {
    val now = System.currentTimeMillis()
    val dayAgo = now - 86_400_000L
    val monthAgo = now - 30L * 86_400_000L
    val currency = database.panelDao().getCurrencySettings()
    val coinsPerUsd = currency?.referenceRateCoinsPerUsd?.coerceAtLeast(1L) ?: 400_000L

    val gifts = enterpriseDao.getAllGiftTransactionsSnapshot().filter { it.status == "COMPLETED" }
    val payouts = walletDao.observeAllPayoutRequests().firstOrNull().orEmpty()
    val wallets = enterpriseDao.getAllWalletsSnapshot()

    val grossCoins = wallets.sumOf { it.totalRecharged }.coerceAtLeast(gifts.sumOf { it.totalCoins })
    val dailyCoins = gifts.filter { it.timestamp >= dayAgo }.sumOf { it.totalCoins }
    val monthlyCoins = gifts.filter { it.timestamp >= monthAgo }.sumOf { it.totalCoins }

    val grossUsd = grossCoins.toDouble() / coinsPerUsd.toDouble()
    val dailyUsd = dailyCoins.toDouble() / coinsPerUsd.toDouble()
    val monthlyUsd = monthlyCoins.toDouble() / coinsPerUsd.toDouble()
    val pendingPayoutUsd = payouts.filter { it.status == "PENDING" }.sumOf { it.payoutUsdAmount }
    val paidPayoutUsd = payouts.filter { it.status == "APPROVED" }.sumOf { it.payoutUsdAmount }

    UsdAnalyticsSummary(
      grossRevenueUsd = grossUsd,
      dailyRevenueUsd = dailyUsd,
      monthlyRevenueUsd = monthlyUsd,
      pendingPayoutUsd = pendingPayoutUsd,
      totalPaidOutUsd = paidPayoutUsd,
      netMarginUsd = (grossUsd - paidPayoutUsd).coerceAtLeast(0.0),
      coinsPerUsdRate = coinsPerUsd
    )
  }

  suspend fun updateResellerWithdrawalConfig(
    resellerId: String,
    contactInfo: String,
    paymentMethods: String,
    exchangeRatePer10kDiamonds: Double,
    currencyCode: String,
    minWithdrawalDiamonds: Long,
    maxWithdrawalDiamonds: Long,
    isOnline: Boolean
  ): Result<ResellerProfileEntity> = withContext(Dispatchers.IO) {
    val actor = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Authentication required."))
    val existing = enterpriseDao.getResellerById(resellerId) ?: enterpriseDao.getResellerByUserId(actor.id)
      ?: return@withContext Result.failure(IllegalArgumentException("Reseller profile not found."))
    if (existing.userId != actor.id && !actor.isSuperOfficialAdmin()) {
      return@withContext Result.failure(IllegalStateException("Not authorized to update this reseller profile."))
    }
    if (exchangeRatePer10kDiamonds <= 0.0) {
      return@withContext Result.failure(IllegalArgumentException("Exchange rate must be greater than zero."))
    }
    if (minWithdrawalDiamonds < 1000L || maxWithdrawalDiamonds < minWithdrawalDiamonds) {
      return@withContext Result.failure(IllegalArgumentException("Minimum must be at least 1,000 diamonds and <= maximum."))
    }
    val updated = existing.copy(
      contactInfo = contactInfo.trim().take(200),
      paymentMethods = paymentMethods.trim().ifBlank { "Bank Transfer, USDT" }.take(240),
      exchangeRatePer10kDiamonds = exchangeRatePer10kDiamonds,
      currencyCode = currencyCode.trim().uppercase().ifBlank { "USD" }.take(8),
      minWithdrawalDiamonds = minWithdrawalDiamonds,
      maxWithdrawalDiamonds = maxWithdrawalDiamonds,
      isOnline = isOnline
    )
    enterpriseDao.upsertResellerProfile(updated)
    cloudWriters()?.syncResellerProfile(updated)
    Result.success(updated)
  }

  private suspend fun recordAudit(
    actorId: String,
    actorName: String,
    actorRole: String,
    action: String,
    targetType: String,
    targetId: String,
    relatedAccountId: String? = null,
    previousValue: String = "",
    newValue: String = "",
    reason: String = "",
    details: String
  ) {
    val log = AuditLogEntity(
      actorId = actorId,
      actorName = actorName,
      actorRole = actorRole,
      action = action,
      targetType = targetType,
      targetId = targetId,
      relatedAccountId = relatedAccountId,
      previousValue = previousValue,
      newValue = newValue,
      reason = reason,
      details = details
    )
    socialDao.insertAuditLog(log)
    cloudWriters()?.syncAdminAuditLog(log)
  }
}
