package com.example.data.remote.cloud

import com.example.data.model.RegionChangeHistoryEntity
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Firestore extensions for Region & Country lock audit history synchronization.
 */
suspend fun LivoCloudWriters.writeRegionChangeHistory(
  entry: RegionChangeHistoryEntity
): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  authUidPublic() ?: return Result.success(Unit)
  val safeId = cleanIdPublic(entry.id)
  if (safeId.isBlank()) return Result.failure(IllegalArgumentException("Invalid history ID"))
  val ref = firestore.collection("region_change_history").document(safeId)
  return try {
    ref.set(
      mapOf(
        "id" to safeId,
        "targetUserId" to entry.targetUserId,
        "targetLivoId" to entry.targetLivoId,
        "targetUserName" to entry.targetUserName.take(80),
        "previousRegionCode" to entry.previousRegionCode.take(32),
        "previousRegionName" to entry.previousRegionName.take(80),
        "previousCountryCode" to entry.previousCountryCode.take(16),
        "previousCountryName" to entry.previousCountryName.take(80),
        "newRegionCode" to entry.newRegionCode.take(32),
        "newRegionName" to entry.newRegionName.take(80),
        "newCountryCode" to entry.newCountryCode.take(16),
        "newCountryName" to entry.newCountryName.take(80),
        "changedByUserId" to entry.changedByUserId,
        "changedByLivoId" to entry.changedByLivoId,
        "changedByName" to entry.changedByName.take(80),
        "changedByRole" to entry.changedByRole.take(40),
        "reason" to entry.reason.take(300),
        "actionType" to entry.actionType.take(40),
        "timestamp" to entry.timestamp,
        "createdAt" to FieldValue.serverTimestamp()
      )
    ).await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.CREATE, ref.path)
    Result.failure(e)
  }
}

fun LivoCloudSyncEngine.regionHistoryFromDoc(doc: DocumentSnapshot): RegionChangeHistoryEntity? {
  val d = doc.data ?: return null
  val targetUserId = d["targetUserId"] as? String ?: return null
  val newRegionCode = d["newRegionCode"] as? String ?: return null
  val newCountryCode = d["newCountryCode"] as? String ?: return null
  return RegionChangeHistoryEntity(
    id = (d["id"] as? String)?.ifBlank { doc.id } ?: doc.id,
    targetUserId = targetUserId,
    targetLivoId = (d["targetLivoId"] as? Number)?.toLong() ?: 0L,
    targetUserName = d["targetUserName"] as? String ?: "",
    previousRegionCode = d["previousRegionCode"] as? String ?: "",
    previousRegionName = d["previousRegionName"] as? String ?: "",
    previousCountryCode = d["previousCountryCode"] as? String ?: "",
    previousCountryName = d["previousCountryName"] as? String ?: "",
    newRegionCode = newRegionCode,
    newRegionName = d["newRegionName"] as? String ?: "",
    newCountryCode = newCountryCode,
    newCountryName = d["newCountryName"] as? String ?: "",
    changedByUserId = d["changedByUserId"] as? String ?: "",
    changedByLivoId = (d["changedByLivoId"] as? Number)?.toLong() ?: 0L,
    changedByName = d["changedByName"] as? String ?: "",
    changedByRole = d["changedByRole"] as? String ?: "",
    reason = d["reason"] as? String ?: "",
    actionType = d["actionType"] as? String ?: RegionChangeHistoryEntity.ACTION_INITIAL_LOCK,
    timestamp = (d["timestamp"] as? Number)?.toLong() ?: System.currentTimeMillis()
  )
}

fun LivoCloudSyncEngine.startRegionHistoryListener(isOfficialOwner: Boolean): ListenerRegistration? {
  val firestore = firestoreOrNull() ?: return null
  if (!isOfficialOwner) return null
  return firestore.collection("region_change_history")
    .orderBy("timestamp", Query.Direction.DESCENDING)
    .limit(200)
    .addSnapshotListener { snaps, err ->
      if (err != null) {
        handleFirestoreError(err, OperationType.LIST, "region_change_history")
        return@addSnapshotListener
      }
      if (snaps == null) return@addSnapshotListener
      upgradeSyncScope.launch {
        snaps.documents.forEach { doc ->
          val entry = regionHistoryFromDoc(doc) ?: return@forEach
          upgradeDatabase.regionDao().insertHistory(entry)
        }
      }
    }.also { addUpgradeRegistration(it) }
}
