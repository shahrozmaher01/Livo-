package com.example.data.remote.cloud

import com.example.data.model.*
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlin.math.max

// ============================================================================
// Super Official Admin (ID: 10001001) Cloud Writers, Transactions & Listeners
// ============================================================================

private suspend fun LivoCloudWriters.writeAdminDoc(
  collection: String,
  docId: String,
  payload: Map<String, Any?>
): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  authUidPublic() ?: return Result.success(Unit)
  val ref = firestore.collection(collection).document(cleanIdPublic(docId))
  return try {
    @Suppress("UNCHECKED_CAST")
    ref.set(payload.filterValues { it != null } as Map<String, Any>).await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.WRITE, ref.path)
    Result.failure(e)
  }
}

suspend fun LivoCloudWriters.syncAdminAccount(
  panel: EnterprisePanelEntity,
  user: UserEntity,
  perms: Set<EnterprisePermission>
): Result<Unit> {
  val isPrimarySuperOfficial = user.livoId == SUPER_OFFICIAL_ADMIN_LIVO_ID ||
    panel.userLivoId == SUPER_OFFICIAL_ADMIN_LIVO_ID
  return writeAdminDoc(
    "admin_accounts",
    user.id,
    mapOf(
      "userId" to cleanIdPublic(user.id),
      "livoId" to user.livoId,
      "accountId" to panel.accountId.ifBlank { "ADM-${user.livoId}" },
      "panelId" to panel.panelId,
      "userName" to user.nickname.take(80),
      "email" to user.email.take(160),
      "role" to panel.panelType,
      "hierarchyLevel" to panel.hierarchyLevel.coerceIn(1, 12),
      "permissionsCsv" to perms.joinToString(",") { it.name },
      "status" to panel.status,
      "isPrimarySuperOfficial" to isPrimarySuperOfficial,
      "coinInventoryLimit" to panel.coinInventoryLimit.coerceAtLeast(0L),
      "expiresAtMillis" to panel.expiresAt,
      "createdBy" to panel.createdBy.take(128),
      "updatedAt" to FieldValue.serverTimestamp()
    )
  )
}

suspend fun LivoCloudWriters.deleteAdminAccount(userId: String): Result<Unit> =
  deleteAssetDoc("admin_accounts", userId)

suspend fun LivoCloudWriters.syncAdminRole(
  panelType: PanelType,
  perms: Set<EnterprisePermission>,
  actorId: String
): Result<Unit> = writeAdminDoc(
  "admin_roles",
  panelType.name,
  mapOf(
    "roleKey" to panelType.name,
    "displayName" to panelType.displayName,
    "hierarchyLevel" to panelType.hierarchyLevel,
    "defaultPermissionsCsv" to perms.joinToString(",") { it.name },
    "isImmutableMaster" to (panelType == PanelType.OFFICIAL),
    "updatedBy" to actorId.take(128),
    "updatedAt" to FieldValue.serverTimestamp()
  )
)

suspend fun LivoCloudWriters.syncAdminPermission(
  targetId: String,
  userId: String,
  role: String,
  perms: Set<EnterprisePermission>,
  actorId: String
): Result<Unit> = writeAdminDoc(
  "admin_permissions",
  targetId,
  mapOf(
    "targetId" to cleanIdPublic(targetId),
    "userId" to cleanIdPublic(userId),
    "role" to role.take(40),
    "permissionsCsv" to perms.joinToString(",") { it.name },
    "viewEnabled" to (EnterprisePermission.VIEW in perms),
    "createEnabled" to (EnterprisePermission.CREATE in perms),
    "editEnabled" to (EnterprisePermission.EDIT in perms),
    "deleteEnabled" to (EnterprisePermission.DELETE in perms),
    "approveEnabled" to (EnterprisePermission.APPROVE in perms),
    "rejectEnabled" to (EnterprisePermission.REJECT in perms),
    "assignEnabled" to (EnterprisePermission.ASSIGN in perms),
    "transferEnabled" to (EnterprisePermission.TRANSFER in perms),
    "manageEnabled" to (EnterprisePermission.MANAGE in perms),
    "exportEnabled" to (EnterprisePermission.EXPORT in perms),
    "viewHistoryEnabled" to (EnterprisePermission.VIEW_HISTORY in perms),
    "updatedBy" to actorId.take(128),
    "updatedAt" to FieldValue.serverTimestamp()
  )
)

suspend fun LivoCloudWriters.syncAdminAuditLog(log: AuditLogEntity): Result<Unit> =
  writeAdminDoc(
    "admin_audit_logs",
    log.id,
    mapOf(
      "id" to log.id,
      "actorId" to log.actorId,
      "actorName" to log.actorName.take(80),
      "actorRole" to log.actorRole.take(40),
      "action" to log.action.take(64),
      "targetType" to log.targetType.take(48),
      "targetId" to log.targetId.take(128),
      "relatedAccountId" to log.relatedAccountId?.take(128),
      "previousValue" to log.previousValue.take(200),
      "newValue" to log.newValue.take(200),
      "reason" to log.reason.take(300),
      "details" to log.details.take(500),
      "timestampMillis" to log.timestamp,
      "createdAt" to FieldValue.serverTimestamp()
    )
  )

suspend fun LivoCloudWriters.syncAdminSession(session: UserAuthSessionEntity): Result<Unit> =
  writeAdminDoc(
    "admin_sessions",
    session.sessionId,
    mapOf(
      "sessionId" to session.sessionId,
      "userId" to cleanIdPublic(session.userId),
      "deviceLabel" to session.deviceLabel.take(120),
      "authMethod" to session.authMethod.take(40),
      "isActive" to session.isActive,
      "createdAtMillis" to session.createdAt,
      "lastSeenAtMillis" to session.lastSeenAt,
      "revokedAtMillis" to session.revokedAt,
      "updatedAt" to FieldValue.serverTimestamp()
    )
  )

suspend fun LivoCloudWriters.syncFinancialTransaction(
  txId: String,
  userId: String,
  currency: String,
  amount: Long,
  before: Long,
  after: Long,
  type: String,
  actorId: String,
  reason: String
): Result<Unit> = writeAdminDoc(
  "financial_transactions",
  txId,
  mapOf(
    "transactionId" to cleanIdPublic(txId),
    "userId" to cleanIdPublic(userId),
    "currency" to currency.take(24),
    "amount" to amount,
    "balanceBefore" to before,
    "balanceAfter" to after,
    "type" to type.take(48),
    "actorId" to actorId.take(128),
    "reason" to reason.take(300),
    "status" to "COMPLETED",
    "createdAt" to FieldValue.serverTimestamp()
  )
)

suspend fun LivoCloudWriters.syncUserWalletMirror(wallet: CoinWalletEntity): Result<Unit> {
  val targetId = cleanIdPublic(wallet.userId)
  return writeAdminDoc(
    "user_wallets",
    targetId,
    mapOf(
      "userId" to targetId,
      "balance" to wallet.balance.coerceAtLeast(0L),
      "diamondBalance" to wallet.diamondBalance.coerceAtLeast(0L),
      "totalRecharged" to wallet.totalRecharged.coerceAtLeast(0L),
      "totalSpent" to wallet.totalSpent.coerceAtLeast(0L),
      "updatedAt" to FieldValue.serverTimestamp()
    )
  )
}

suspend fun LivoCloudWriters.syncSystemSettings(settings: SystemSettingsEntity): Result<Unit> =
  writeAdminDoc(
    "system_settings",
    "current",
    mapOf(
      "id" to "current",
      "appName" to settings.appName.take(64).ifBlank { "Livo" },
      "maintenanceMode" to settings.maintenanceMode,
      "maintenanceMessage" to settings.maintenanceMessage.take(300),
      "minSupportedVersionCode" to settings.minSupportedVersionCode.coerceAtLeast(1),
      "forceUpdateEnabled" to settings.forceUpdateEnabled,
      "forceUpdateMessage" to settings.forceUpdateMessage.take(300),
      "registrationEnabled" to settings.registrationEnabled,
      "roomCreationEnabled" to settings.roomCreationEnabled,
      "minLevelForRoomCreation" to settings.minLevelForRoomCreation.coerceIn(1, 200),
      "globalChatEnabled" to settings.globalChatEnabled,
      "giftSendingEnabled" to settings.giftSendingEnabled,
      "vipStoreEnabled" to settings.vipStoreEnabled,
      "vipPurchaseEnabled" to settings.vipPurchaseEnabled,
      "promotionalNotice" to settings.promotionalNotice.take(300),
      "announcementBannerText" to settings.announcementBannerText.take(300),
      "updatedBy" to settings.updatedBy.take(128),
      "updatedAt" to FieldValue.serverTimestamp()
    )
  )

suspend fun LivoCloudWriters.syncReportResolution(report: ReportEntity): Result<Unit> =
  writeAdminDoc(
    "reports",
    report.id,
    mapOf(
      "id" to report.id,
      "reporterId" to cleanIdPublic(report.reporterId),
      "targetId" to cleanIdPublic(report.targetId),
      "targetType" to report.targetType.take(32),
      "reason" to report.reason.take(500),
      "status" to report.status.take(32),
      "resolvedAtMillis" to report.resolvedAt,
      "createdAtMillis" to report.timestamp,
      "updatedAt" to FieldValue.serverTimestamp()
    )
  )

suspend fun LivoCloudWriters.atomicAdminAdjustWallet(
  targetUserId: String,
  coinDelta: Long,
  diamondDelta: Long,
  txId: String,
  actorId: String,
  reason: String
): Result<CoinWalletEntity> {
  val firestore = dbPublic() ?: return Result.failure(IllegalStateException("Cloud database unavailable"))
  authUidPublic() ?: return Result.failure(IllegalStateException("Authentication required"))
  val cleanUid = cleanIdPublic(targetUserId)
  val walletRef = firestore.collection("users").document(cleanUid).collection("wallet").document("primary")
  val mirrorRef = firestore.collection("user_wallets").document(cleanUid)
  val txRef = firestore.collection("financial_transactions").document(cleanIdPublic(txId))

  return try {
    val updated = firestore.runTransaction { txn ->
      val snap = txn.get(walletRef)
      val currentCoins = if (snap.exists()) (snap.getLong("balance") ?: 0L) else 0L
      val currentDiamonds = if (snap.exists()) (snap.getLong("diamondBalance") ?: 0L) else 0L
      val totalRecharged = if (snap.exists()) (snap.getLong("totalRecharged") ?: 0L) else 0L
      val totalSpent = if (snap.exists()) (snap.getLong("totalSpent") ?: 0L) else 0L

      val newCoins = max(0L, currentCoins + coinDelta)
      val newDiamonds = max(0L, currentDiamonds + diamondDelta)
      val newRecharged = if (coinDelta > 0L) totalRecharged + coinDelta else totalRecharged
      val newSpent = if (coinDelta < 0L) totalSpent + (-coinDelta) else totalSpent

      val walletPayload = mapOf(
        "userId" to cleanUid,
        "balance" to newCoins,
        "diamondBalance" to newDiamonds,
        "totalRecharged" to newRecharged,
        "totalSpent" to newSpent,
        "updatedAt" to FieldValue.serverTimestamp()
      )
      if (!snap.exists()) {
        txn.set(walletRef, walletPayload + ("createdAt" to FieldValue.serverTimestamp()))
      } else {
        txn.update(walletRef, walletPayload)
      }
      txn.set(mirrorRef, walletPayload)
      txn.set(
        txRef,
        mapOf(
          "transactionId" to cleanIdPublic(txId),
          "userId" to cleanUid,
          "currency" to if (coinDelta != 0L && diamondDelta != 0L) "COINS_AND_DIAMONDS" else if (diamondDelta != 0L) "DIAMONDS" else "COINS",
          "amount" to if (coinDelta != 0L) coinDelta else diamondDelta,
          "balanceBefore" to if (coinDelta != 0L) currentCoins else currentDiamonds,
          "balanceAfter" to if (coinDelta != 0L) newCoins else newDiamonds,
          "type" to if (coinDelta >= 0L && diamondDelta >= 0L) "ADMIN_CREDIT" else "ADMIN_DEBIT",
          "actorId" to actorId.take(128),
          "reason" to reason.take(300),
          "status" to "COMPLETED",
          "createdAt" to FieldValue.serverTimestamp()
        )
      )
      CoinWalletEntity(
        userId = cleanUid,
        balance = newCoins,
        diamondBalance = newDiamonds,
        totalRecharged = newRecharged,
        totalSpent = newSpent,
        updatedAt = System.currentTimeMillis()
      )
    }.await()
    Result.success(updated)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.WRITE, walletRef.path)
    Result.failure(e)
  }
}

fun LivoCloudSyncEngine.attachSuperAdminListeners(uid: String, isOfficial: Boolean) {
  val firestore = firestoreOrNull() ?: return

  fun DocumentSnapshot.str(k: String, d: String = ""): String = getString(k) ?: d
  fun DocumentSnapshot.lng(k: String, d: Long = 0L): Long = (get(k) as? Number)?.toLong() ?: d
  fun DocumentSnapshot.intVal(k: String, d: Int = 0): Int = (get(k) as? Number)?.toInt() ?: d
  fun DocumentSnapshot.boolVal(k: String, d: Boolean = false): Boolean = getBoolean(k) ?: d

  // Global app configuration (readable by all signed-in users so maintenance/feature toggles enforce in real time)
  addUpgradeRegistration(
    firestore.collection("system_settings").document("current")
      .addSnapshotListener { snap, err ->
        if (err != null) {
          handleFirestoreError(err, OperationType.GET, "system_settings/current")
          return@addSnapshotListener
        }
        if (snap == null || !snap.exists()) return@addSnapshotListener
        upgradeSyncScope.launch {
          upgradeDatabase.panelDao().upsertSystemSettings(
            SystemSettingsEntity(
              id = "current",
              appName = snap.str("appName", "Livo"),
              maintenanceMode = snap.boolVal("maintenanceMode", false),
              maintenanceMessage = snap.str(
                "maintenanceMessage",
                "Livo is currently undergoing scheduled maintenance. Please check back shortly."
              ),
              minSupportedVersionCode = snap.intVal("minSupportedVersionCode", 1).coerceAtLeast(1),
              forceUpdateEnabled = snap.boolVal("forceUpdateEnabled", false),
              forceUpdateMessage = snap.str(
                "forceUpdateMessage",
                "A newer version of Livo is required to continue."
              ),
              registrationEnabled = snap.boolVal("registrationEnabled", true),
              roomCreationEnabled = snap.boolVal("roomCreationEnabled", true),
              minLevelForRoomCreation = snap.intVal("minLevelForRoomCreation", 1).coerceIn(1, 200),
              globalChatEnabled = snap.boolVal("globalChatEnabled", true),
              giftSendingEnabled = snap.boolVal("giftSendingEnabled", true),
              vipStoreEnabled = snap.boolVal("vipStoreEnabled", true),
              vipPurchaseEnabled = snap.boolVal("vipPurchaseEnabled", true),
              promotionalNotice = snap.str("promotionalNotice", ""),
              announcementBannerText = snap.str("announcementBannerText", ""),
              updatedBy = snap.str("updatedBy", "10001001"),
              updatedAt = snap.timestampMillis("updatedAt")
            )
          )
        }
      }
  )

  if (!isOfficial) return

  // Full User Directory (includes banned/suspended users for Super Official Admin 10001001)
  addUpgradeRegistration(
    firestore.collection("users").addSnapshotListener { snaps, err ->
      if (err != null) {
        handleFirestoreError(err, OperationType.LIST, "users")
        return@addSnapshotListener
      }
      if (snaps == null) return@addSnapshotListener
      upgradeSyncScope.launch {
        snaps.documents.forEach { doc ->
          FirestoreMappers.userFromDoc(doc)?.let { upgradeDatabase.userDao().insertUser(it) }
        }
      }
    }
  )

  // All Rooms (Active + Closed) for full moderation
  addUpgradeRegistration(
    firestore.collection("rooms").addSnapshotListener { snaps, err ->
      if (err != null) {
        handleFirestoreError(err, OperationType.LIST, "rooms")
        return@addSnapshotListener
      }
      if (snaps == null) return@addSnapshotListener
      upgradeSyncScope.launch {
        snaps.documents.forEach { doc ->
          FirestoreMappers.roomFromDoc(doc)?.let { upgradeDatabase.roomDao().insertRoom(it) }
        }
      }
    }
  )

  // Reports & Complaints queue
  addUpgradeRegistration(
    firestore.collection("reports").addSnapshotListener { snaps, err ->
      if (err != null) {
        handleFirestoreError(err, OperationType.LIST, "reports")
        return@addSnapshotListener
      }
      if (snaps == null) return@addSnapshotListener
      upgradeSyncScope.launch {
        snaps.documents.forEach { doc ->
          val targetId = doc.str("targetId")
          if (targetId.isNotBlank()) {
            upgradeDatabase.socialDao().insertReport(
              ReportEntity(
                id = doc.str("id", doc.id),
                reporterId = doc.str("reporterId"),
                reporterName = doc.str("reporterName", "User"),
                targetType = doc.str("targetType", "USER"),
                targetId = targetId,
                targetName = doc.str("targetName", targetId),
                reason = doc.str("reason"),
                details = doc.str("details", doc.str("reason")),
                status = doc.str("status", "PENDING"),
                reviewedById = doc.getString("reviewedById"),
                resolutionNote = doc.getString("resolutionNote"),
                resolvedAt = doc.lng("resolvedAtMillis", 0L),
                timestamp = doc.lng("createdAtMillis", doc.timestampMillis("createdAt"))
              )
            )
          }
        }
      }
    }
  )

  // All VIP Memberships (active, expired, revoked)
  addUpgradeRegistration(
    firestore.collection("vip_memberships").addSnapshotListener { snaps, err ->
      if (err != null) {
        handleFirestoreError(err, OperationType.LIST, "vip_memberships")
        return@addSnapshotListener
      }
      if (snaps == null) return@addSnapshotListener
      upgradeSyncScope.launch {
        snaps.documents.forEach { doc ->
          FirestoreMappers.vipFromDoc(doc)?.let { upgradeDatabase.growthAndBannerDao().upsertUserVip(it) }
        }
      }
    }
  )

  // Admin Audit Logs
  addUpgradeRegistration(
    firestore.collection("admin_audit_logs").addSnapshotListener { snaps, err ->
      if (err != null) {
        handleFirestoreError(err, OperationType.LIST, "admin_audit_logs")
        return@addSnapshotListener
      }
      if (snaps == null) return@addSnapshotListener
      upgradeSyncScope.launch {
        snaps.documents.forEach { doc ->
          val actorId = doc.str("actorId").ifBlank { doc.str("actorUserId") }
          if (actorId.isNotBlank()) {
            upgradeDatabase.socialDao().insertAuditLog(
              AuditLogEntity(
                id = doc.str("id", doc.id),
                actorId = actorId,
                actorName = doc.str("actorName", "Super Official"),
                actorRole = doc.str("actorRole", "Official"),
                action = doc.str("action").ifBlank { doc.str("actionType") },
                targetType = doc.str("targetType", "SYSTEM"),
                targetId = doc.str("targetId"),
                relatedAccountId = doc.getString("relatedAccountId"),
                previousValue = doc.str("previousValue"),
                newValue = doc.str("newValue"),
                reason = doc.str("reason"),
                details = doc.str("details"),
                timestamp = doc.lng("timestampMillis", doc.timestampMillis("createdAt"))
              )
            )
          }
        }
      }
    }
  )

  // All User Wallet Mirrors (for instant financial analytics across users)
  addUpgradeRegistration(
    firestore.collection("user_wallets").addSnapshotListener { snaps, err ->
      if (err != null) {
        handleFirestoreError(err, OperationType.LIST, "user_wallets")
        return@addSnapshotListener
      }
      if (snaps == null) return@addSnapshotListener
      upgradeSyncScope.launch {
        snaps.documents.forEach { doc ->
          val wUid = doc.str("userId", doc.id)
          if (wUid.isNotBlank()) {
            upgradeDatabase.walletDao().insertOrUpdateWallet(
              CoinWalletEntity(
                userId = wUid,
                balance = doc.lng("balance", 0L).coerceAtLeast(0L),
                diamondBalance = doc.lng("diamondBalance", 0L).coerceAtLeast(0L),
                totalRecharged = doc.lng("totalRecharged", 0L).coerceAtLeast(0L),
                totalSpent = doc.lng("totalSpent", 0L).coerceAtLeast(0L),
                updatedAt = doc.timestampMillis("updatedAt")
              )
            )
          }
        }
      }
    }
  )
}
