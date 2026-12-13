package com.example.data.remote.cloud

import com.example.data.model.*
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

// ============================================================================
// Cloud Writers & Real-Time Listeners for:
// - Followed Rooms & Recently Visited Rooms (users/{uid}/followedRooms|recentRooms)
// - Synchronized Voice Room Music Player (rooms/{roomId}/music/state)
// - Enterprise Panel Invitations, 5-Digit Agency Codes, Admin Targets,
//   Reels Moderation Logs & VIP Ceiling Overrides
// ============================================================================

suspend fun LivoCloudWriters.syncFollowedRoom(followed: FollowedRoomEntity): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  val uid = authUidPublic() ?: return Result.success(Unit)
  val cleanUid = cleanIdPublic(followed.userId)
  if (uid != cleanUid && !isOfficialAuthEmail()) return Result.success(Unit)
  val cleanRoomId = cleanIdPublic(followed.roomId)
  val ref = firestore.collection("users").document(cleanUid)
    .collection("followedRooms").document(cleanRoomId)
  return try {
    ref.set(
      mapOf(
        "userId" to cleanUid,
        "roomId" to cleanRoomId,
        "roomName" to followed.roomName.take(120),
        "roomImage" to followed.roomImage.take(300_000),
        "ownerUid" to cleanIdPublic(followed.ownerUid),
        "followedAtMillis" to followed.followedAt,
        "updatedAt" to FieldValue.serverTimestamp()
      )
    ).await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.WRITE, ref.path)
    Result.failure(e)
  }
}

suspend fun LivoCloudWriters.deleteFollowedRoom(userId: String, roomId: String): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  val uid = authUidPublic() ?: return Result.success(Unit)
  val cleanUid = cleanIdPublic(userId)
  if (uid != cleanUid && !isOfficialAuthEmail()) return Result.success(Unit)
  val ref = firestore.collection("users").document(cleanUid)
    .collection("followedRooms").document(cleanIdPublic(roomId))
  return try {
    ref.delete().await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.DELETE, ref.path)
    Result.failure(e)
  }
}

suspend fun LivoCloudWriters.syncRecentRoom(recent: RecentRoomEntity): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  val uid = authUidPublic() ?: return Result.success(Unit)
  val cleanUid = cleanIdPublic(recent.userId)
  if (uid != cleanUid && !isOfficialAuthEmail()) return Result.success(Unit)
  val cleanRoomId = cleanIdPublic(recent.roomId)
  val ref = firestore.collection("users").document(cleanUid)
    .collection("recentRooms").document(cleanRoomId)
  return try {
    ref.set(
      mapOf(
        "userId" to cleanUid,
        "roomId" to cleanRoomId,
        "roomName" to recent.roomName.take(120),
        "roomImage" to recent.roomImage.take(300_000),
        "ownerUid" to cleanIdPublic(recent.ownerUid),
        "lastVisitedAtMillis" to recent.lastVisitedAt,
        "updatedAt" to FieldValue.serverTimestamp()
      )
    ).await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.WRITE, ref.path)
    Result.failure(e)
  }
}

suspend fun LivoCloudWriters.deleteRecentRoom(userId: String, roomId: String): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  val uid = authUidPublic() ?: return Result.success(Unit)
  val cleanUid = cleanIdPublic(userId)
  if (uid != cleanUid && !isOfficialAuthEmail()) return Result.success(Unit)
  val ref = firestore.collection("users").document(cleanUid)
    .collection("recentRooms").document(cleanIdPublic(roomId))
  return try {
    ref.delete().await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.DELETE, ref.path)
    Result.failure(e)
  }
}

suspend fun LivoCloudWriters.clearRecentRoomsInCloud(userId: String): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  val uid = authUidPublic() ?: return Result.success(Unit)
  val cleanUid = cleanIdPublic(userId)
  if (uid != cleanUid && !isOfficialAuthEmail()) return Result.success(Unit)
  val col = firestore.collection("users").document(cleanUid).collection("recentRooms")
  return try {
    val snaps = col.get().await()
    val batch = firestore.batch()
    snaps.documents.forEach { batch.delete(it.reference) }
    batch.commit().await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.DELETE, col.path)
    Result.failure(e)
  }
}

suspend fun LivoCloudWriters.syncRoomMusicState(state: RoomMusicStateEntity): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  authUidPublic() ?: return Result.success(Unit)
  val cleanRoomId = cleanIdPublic(state.roomId)
  val ref = firestore.collection("rooms").document(cleanRoomId)
    .collection("music").document("state")
  return try {
    ref.set(
      mapOf(
        "roomId" to cleanRoomId,
        "songId" to state.songId.take(128),
        "songTitle" to state.songTitle.take(160),
        "artistName" to state.artistName.take(120),
        "audioUrl" to state.audioUrl.take(1024),
        "coverImage" to state.coverImage.take(300_000),
        "durationMs" to state.durationMs.coerceAtLeast(0L),
        "playbackStatus" to state.playbackStatus.take(16),
        "playbackPositionMs" to state.playbackPositionMs.coerceAtLeast(0L),
        "startedAtMs" to state.startedAtMs.coerceAtLeast(0L),
        "updatedAtMs" to state.updatedAtMs.coerceAtLeast(0L),
        "currentControllerUid" to state.currentControllerUid.take(128),
        "queueJson" to state.queueJson.take(4000),
        "authorizedControllerUidsCsv" to state.authorizedControllerUidsCsv.take(2000),
        "isRepeat" to state.isRepeat,
        "isShuffle" to state.isShuffle,
        "updatedAt" to FieldValue.serverTimestamp()
      )
    ).await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.WRITE, ref.path)
    Result.failure(e)
  }
}

suspend fun LivoCloudWriters.syncPanelInvitation(inv: PanelInvitationEntity): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  authUidPublic() ?: return Result.success(Unit)
  val id = cleanIdPublic(inv.invitationId)
  val ref = firestore.collection("panel_invitations").document(id)
  return try {
    val existingSnap = ref.get().await()
    val payload = mutableMapOf<String, Any>(
      "invitationId" to id,
      "senderUserId" to cleanIdPublic(inv.senderUserId),
      "senderLivoId" to inv.senderLivoId,
      "senderName" to inv.senderName.take(80),
      "targetUserId" to cleanIdPublic(inv.targetUserId),
      "targetLivoId" to inv.targetLivoId,
      "targetName" to inv.targetName.take(80),
      "targetAvatar" to inv.targetAvatar.take(200_000),
      "panelType" to inv.panelType.take(40),
      "hierarchyLevel" to inv.hierarchyLevel.coerceIn(1, 12),
      "permissionsCsv" to inv.permissionsCsv.take(1200),
      "durationDays" to inv.durationDays.coerceAtLeast(-1),
      "coinAllocationLimit" to inv.coinAllocationLimit.coerceAtLeast(0L),
      "vipMaxLevelAllowed" to inv.vipMaxLevelAllowed.coerceIn(0, 7),
      "agencyName" to inv.agencyName.take(100),
      "agencyCode" to inv.agencyCode.take(16),
      "regionCountryCode" to inv.regionCountryCode.take(16),
      "note" to inv.note.take(400),
      "status" to inv.status.take(24),
      "createdAtMillis" to inv.createdAt,
      "respondedAtMillis" to inv.respondedAt,
      "expiresAtMillis" to inv.expiresAt,
      "updatedAt" to FieldValue.serverTimestamp()
    )
    if (!existingSnap.exists()) {
      payload["createdAt"] = FieldValue.serverTimestamp()
      ref.set(payload).await()
    } else {
      ref.update(payload).await()
    }
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.WRITE, ref.path)
    Result.failure(e)
  }
}

suspend fun LivoCloudWriters.reserveUniqueAgencyCodeInCloud(
  code: String,
  agencyId: String,
  agencyName: String,
  ownerUid: String
): Result<Boolean> {
  val firestore = dbPublic() ?: return Result.success(true)
  val uid = authUidPublic() ?: return Result.success(true)
  if (!code.matches(Regex("^[0-9]{5}$"))) return Result.success(false)
  val ref = firestore.collection("agency_codes").document(code)
  return try {
    val existing = ref.get().await()
    if (existing.exists()) {
      val existingAgencyId = existing.getString("agencyId").orEmpty()
      Result.success(existingAgencyId == agencyId)
    } else {
      ref.set(
        mapOf(
          "code" to code,
          "agencyId" to cleanIdPublic(agencyId),
          "agencyName" to agencyName.take(100),
          "ownerId" to cleanIdPublic(ownerUid.ifBlank { uid }),
          "createdAt" to FieldValue.serverTimestamp()
        )
      ).await()
      Result.success(true)
    }
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.CREATE, ref.path)
    Result.success(false)
  }
}

suspend fun LivoCloudWriters.syncAdminTarget(target: AdminTargetEntity): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  authUidPublic() ?: return Result.success(Unit)
  val id = cleanIdPublic(target.targetId)
  val ref = firestore.collection("admin_targets").document(id)
  return try {
    ref.set(
      mapOf(
        "targetId" to id,
        "assigneeUserId" to cleanIdPublic(target.assigneeUserId),
        "assigneeLivoId" to target.assigneeLivoId,
        "assigneeName" to target.assigneeName.take(80),
        "panelType" to target.panelType.take(40),
        "periodKey" to target.periodKey.take(24),
        "targetUsdCents" to target.targetUsdCents.coerceAtLeast(0L),
        "achievedUsdCents" to target.achievedUsdCents.coerceAtLeast(0L),
        "targetDiamonds" to target.targetDiamonds.coerceAtLeast(0L),
        "achievedDiamonds" to target.achievedDiamonds.coerceAtLeast(0L),
        "assignedByUid" to cleanIdPublic(target.assignedByUid),
        "status" to target.status.take(24),
        "updatedAtMillis" to target.updatedAt,
        "updatedAt" to FieldValue.serverTimestamp()
      )
    ).await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.WRITE, ref.path)
    Result.failure(e)
  }
}

suspend fun LivoCloudWriters.syncReelModerationLog(log: ReelModerationLogEntity): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  authUidPublic() ?: return Result.success(Unit)
  val id = cleanIdPublic(log.logId)
  val ref = firestore.collection("reel_moderation_logs").document(id)
  return try {
    ref.set(
      mapOf(
        "logId" to id,
        "reelId" to cleanIdPublic(log.reelId),
        "creatorId" to cleanIdPublic(log.creatorId),
        "creatorLivoId" to log.creatorLivoId,
        "creatorName" to log.creatorName.take(80),
        "actorUserId" to cleanIdPublic(log.actorUserId),
        "actorRole" to log.actorRole.take(40),
        "action" to log.action.take(32),
        "reason" to log.reason.take(400),
        "timestampMillis" to log.timestamp,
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

suspend fun LivoCloudWriters.syncVipCeilingOverride(overrideEntity: VipCeilingOverrideEntity): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  authUidPublic() ?: return Result.success(Unit)
  val uid = cleanIdPublic(overrideEntity.userId)
  val ref = firestore.collection("vip_ceiling_overrides").document(uid)
  return try {
    ref.set(
      mapOf(
        "userId" to uid,
        "panelType" to overrideEntity.panelType.take(40),
        "maxVipLevel" to overrideEntity.maxVipLevel.coerceIn(1, 7),
        "grantedByOfficialUid" to cleanIdPublic(overrideEntity.grantedByOfficialUid),
        "updatedAtMillis" to overrideEntity.updatedAt,
        "updatedAt" to FieldValue.serverTimestamp()
      )
    ).await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.WRITE, ref.path)
    Result.failure(e)
  }
}

fun LivoCloudSyncEngine.attachUpgradeFeatureListeners(uid: String, isOfficial: Boolean) {
  val firestore = firestoreOrNull() ?: return
  val roomHistDao = upgradeDatabase.followedRecentRoomDao()
  val enterpriseUpDao = upgradeDatabase.enterpriseUpgradeDao()

  fun DocumentSnapshot.str(k: String, d: String = ""): String = getString(k) ?: d
  fun DocumentSnapshot.lng(k: String, d: Long = 0L): Long = (get(k) as? Number)?.toLong() ?: d
  fun DocumentSnapshot.intVal(k: String, d: Int = 0): Int = (get(k) as? Number)?.toInt() ?: d

  // 1. User Followed Rooms
  addUpgradeRegistration(
    firestore.collection("users").document(uid).collection("followedRooms")
      .addSnapshotListener { snaps, err ->
        if (err != null) {
          handleFirestoreError(err, OperationType.LIST, "users/$uid/followedRooms")
          return@addSnapshotListener
        }
        if (snaps == null) return@addSnapshotListener
        upgradeSyncScope.launch {
          val cloudRoomIds = mutableSetOf<String>()
          snaps.documents.forEach { d ->
            val rId = d.str("roomId", d.id)
            if (rId.isNotBlank()) {
              cloudRoomIds += rId
              roomHistDao.upsertFollowedRoom(
                FollowedRoomEntity(
                  userId = uid,
                  roomId = rId,
                  roomName = d.str("roomName", "Voice Room"),
                  roomImage = d.str("roomImage", d.str("roomDpUrl")),
                  ownerUid = d.str("ownerUid", d.str("ownerId")),
                  followedAt = d.lng("followedAtMillis", d.timestampMillis("updatedAt"))
                )
              )
            }
          }
          roomHistDao.getFollowedRoomsSnapshot(uid).forEach { local ->
            if (local.roomId !in cloudRoomIds) {
              roomHistDao.deleteFollowedRoom(uid, local.roomId)
            }
          }
        }
      }
  )

  // 2. User Recently Visited Rooms
  addUpgradeRegistration(
    firestore.collection("users").document(uid).collection("recentRooms")
      .addSnapshotListener { snaps, err ->
        if (err != null) {
          handleFirestoreError(err, OperationType.LIST, "users/$uid/recentRooms")
          return@addSnapshotListener
        }
        if (snaps == null) return@addSnapshotListener
        upgradeSyncScope.launch {
          val cloudRoomIds = mutableSetOf<String>()
          snaps.documents.forEach { d ->
            val rId = d.str("roomId", d.id)
            if (rId.isNotBlank()) {
              cloudRoomIds += rId
              roomHistDao.upsertRecentRoom(
                RecentRoomEntity(
                  userId = uid,
                  roomId = rId,
                  roomName = d.str("roomName", "Voice Room"),
                  roomImage = d.str("roomImage", d.str("roomDpUrl")),
                  ownerUid = d.str("ownerUid", d.str("ownerId")),
                  lastVisitedAt = d.lng("lastVisitedAtMillis", d.timestampMillis("updatedAt"))
                )
              )
            }
          }
          roomHistDao.getRecentRoomsSnapshot(uid).forEach { local ->
            if (local.roomId !in cloudRoomIds) {
              roomHistDao.deleteRecentRoom(uid, local.roomId)
            }
          }
        }
      }
  )

  // 3. Panel Invitations (incoming for user, outgoing sent by user, or all for Official)
  fun handleInvDocs(docs: List<DocumentSnapshot>) {
    upgradeSyncScope.launch {
      docs.forEach { d ->
        val invId = d.str("invitationId", d.id)
        if (invId.isNotBlank()) {
          enterpriseUpDao.upsertPanelInvitation(
            PanelInvitationEntity(
              invitationId = invId,
              senderUserId = d.str("senderUserId"),
              senderLivoId = d.lng("senderLivoId"),
              senderName = d.str("senderName"),
              targetUserId = d.str("targetUserId"),
              targetLivoId = d.lng("targetLivoId"),
              targetName = d.str("targetName"),
              targetAvatar = d.str("targetAvatar"),
              panelType = d.str("panelType", PanelType.AGENCY.name),
              hierarchyLevel = d.intVal("hierarchyLevel", 7),
              permissionsCsv = d.str("permissionsCsv"),
              durationDays = d.intVal("durationDays", 30),
              coinAllocationLimit = d.lng("coinAllocationLimit", 0L),
              vipMaxLevelAllowed = d.intVal("vipMaxLevelAllowed", 0),
              agencyName = d.str("agencyName"),
              agencyCode = d.str("agencyCode"),
              regionCountryCode = d.str("regionCountryCode"),
              note = d.str("note"),
              status = d.str("status", "PENDING"),
              createdAt = d.lng("createdAtMillis", d.timestampMillis("createdAt")),
              respondedAt = d.lng("respondedAtMillis", 0L),
              expiresAt = d.lng("expiresAtMillis", 0L)
            )
          )
        }
      }
    }
  }

  if (isOfficial) {
    addUpgradeRegistration(
      firestore.collection("panel_invitations").addSnapshotListener { snaps, err ->
        if (err != null) {
          handleFirestoreError(err, OperationType.LIST, "panel_invitations")
          return@addSnapshotListener
        }
        if (snaps != null) handleInvDocs(snaps.documents)
      }
    )
  } else {
    addUpgradeRegistration(
      firestore.collection("panel_invitations")
        .whereEqualTo("targetUserId", uid)
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "panel_invitations(incoming)")
            return@addSnapshotListener
          }
          if (snaps != null) handleInvDocs(snaps.documents)
        }
    )
    addUpgradeRegistration(
      firestore.collection("panel_invitations")
        .whereEqualTo("senderUserId", uid)
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "panel_invitations(outgoing)")
            return@addSnapshotListener
          }
          if (snaps != null) handleInvDocs(snaps.documents)
        }
    )
  }

  // 4. Admin Targets
  val targetQuery = if (isOfficial) {
    firestore.collection("admin_targets")
  } else {
    firestore.collection("admin_targets").whereEqualTo("assigneeUserId", uid)
  }
  addUpgradeRegistration(
    targetQuery.addSnapshotListener { snaps, err ->
      if (err != null) {
        handleFirestoreError(err, OperationType.LIST, "admin_targets")
        return@addSnapshotListener
      }
      if (snaps == null) return@addSnapshotListener
      upgradeSyncScope.launch {
        snaps.documents.forEach { d ->
          val tId = d.str("targetId", d.id)
          if (tId.isNotBlank()) {
            enterpriseUpDao.upsertAdminTarget(
              AdminTargetEntity(
                targetId = tId,
                assigneeUserId = d.str("assigneeUserId"),
                assigneeLivoId = d.lng("assigneeLivoId"),
                assigneeName = d.str("assigneeName"),
                panelType = d.str("panelType"),
                periodKey = d.str("periodKey"),
                targetUsdCents = d.lng("targetUsdCents"),
                achievedUsdCents = d.lng("achievedUsdCents"),
                targetDiamonds = d.lng("targetDiamonds"),
                achievedDiamonds = d.lng("achievedDiamonds"),
                assignedByUid = d.str("assignedByUid"),
                status = d.str("status", "ACTIVE"),
                updatedAt = d.lng("updatedAtMillis", d.timestampMillis("updatedAt"))
              )
            )
          }
        }
      }
    }
  )

  // 5. VIP Ceiling Overrides
  val vipOverrideQuery = if (isOfficial) {
    firestore.collection("vip_ceiling_overrides")
  } else {
    firestore.collection("vip_ceiling_overrides").whereEqualTo("userId", uid)
  }
  addUpgradeRegistration(
    vipOverrideQuery.addSnapshotListener { snaps, err ->
      if (err != null) {
        handleFirestoreError(err, OperationType.LIST, "vip_ceiling_overrides")
        return@addSnapshotListener
      }
      if (snaps == null) return@addSnapshotListener
      upgradeSyncScope.launch {
        snaps.documents.forEach { d ->
          val uId = d.str("userId", d.id)
          if (uId.isNotBlank()) {
            enterpriseUpDao.upsertVipCeilingOverride(
              VipCeilingOverrideEntity(
                userId = uId,
                panelType = d.str("panelType"),
                maxVipLevel = d.intVal("maxVipLevel", 4).coerceIn(1, 7),
                grantedByOfficialUid = d.str("grantedByOfficialUid"),
                updatedAt = d.lng("updatedAtMillis", d.timestampMillis("updatedAt"))
              )
            )
          }
        }
      }
    }
  )

  // 6. Reel Moderation Logs (visible to admins/managers/official)
  addUpgradeRegistration(
    firestore.collection("reel_moderation_logs").addSnapshotListener { snaps, err ->
      if (err != null) {
        // Non-admin accounts may be denied list access; handle gracefully
        return@addSnapshotListener
      }
      if (snaps == null) return@addSnapshotListener
      upgradeSyncScope.launch {
        snaps.documents.forEach { d ->
          val lId = d.str("logId", d.id)
          if (lId.isNotBlank()) {
            enterpriseUpDao.insertReelModerationLog(
              ReelModerationLogEntity(
                logId = lId,
                reelId = d.str("reelId"),
                creatorId = d.str("creatorId"),
                creatorLivoId = d.lng("creatorLivoId"),
                creatorName = d.str("creatorName"),
                actorUserId = d.str("actorUserId"),
                actorRole = d.str("actorRole"),
                action = d.str("action", "DELETE"),
                reason = d.str("reason"),
                timestamp = d.lng("timestampMillis", d.timestampMillis("createdAt"))
              )
            )
          }
        }
      }
    }
  )
}

internal fun LivoCloudSyncEngine.attachRoomMusicListenerLocked(
  roomRef: DocumentReference,
  roomId: String
) {
  addRoomDetailRegistration(
    roomRef.collection("music").document("state").addSnapshotListener { snap, err ->
      if (err != null) {
        handleFirestoreError(err, OperationType.GET, "${roomRef.path}/music/state")
        return@addSnapshotListener
      }
      if (snap == null || !snap.exists()) return@addSnapshotListener
      val data = snap.data ?: return@addSnapshotListener
      upgradeSyncScope.launch {
        val dao = upgradeDatabase.roomMusicDao()
        dao.upsertMusicState(
          RoomMusicStateEntity(
            roomId = data["roomId"].asStr(roomId),
            songId = data["songId"].asStr(data["trackId"].asStr("")),
            songTitle = data["songTitle"].asStr(data["trackTitle"].asStr("")),
            artistName = data["artistName"].asStr(""),
            audioUrl = data["audioUrl"].asStr(data["streamUrl"].asStr("")),
            coverImage = data["coverImage"].asStr(data["coverUrl"].asStr("")),
            durationMs = data["durationMs"].asLong(0L),
            playbackStatus = data["playbackStatus"].asStr(
              if (data["isPlaying"].asBool(false)) "PLAYING" else "PAUSED"
            ),
            playbackPositionMs = data["playbackPositionMs"].asLong(data["positionMs"].asLong(0L)),
            startedAtMs = data["startedAtMs"].asLong(0L),
            updatedAtMs = data["updatedAtMs"].asLong(data["updatedAtMillis"].asLong(snap.timestampMillis("updatedAt"))),
            currentControllerUid = data["currentControllerUid"].asStr(data["updatedByUid"].asStr("")),
            queueJson = data["queueJson"].asStr(data["queueCsv"].asStr("[]")),
            authorizedControllerUidsCsv = data["authorizedControllerUidsCsv"].asStr(""),
            isRepeat = data["isRepeat"].asBool(false),
            isShuffle = data["isShuffle"].asBool(data["shuffleEnabled"].asBool(false))
          )
        )
      }
    }
  )
}
