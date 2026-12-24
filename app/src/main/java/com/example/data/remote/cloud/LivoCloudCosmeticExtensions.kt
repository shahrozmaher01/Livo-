package com.example.data.remote.cloud

import com.example.data.model.*
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private suspend fun LivoCloudWriters.writeCosmeticDoc(
  collection: String,
  docId: String,
  payload: Map<String, Any?>
): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  authUidPublic() ?: return Result.success(Unit)
  val id = cleanIdPublic(docId)
  val ref = firestore.collection(collection).document(id)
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

suspend fun LivoCloudWriters.syncCpLevelDesign(d: CpLevelDesignEntity): Result<Unit> =
  writeCosmeticDoc(
    "cp_level_designs",
    "lv_${d.level.coerceIn(1, 10)}",
    mapOf(
      "level" to d.level.coerceIn(1, 10),
      "levelTitle" to d.levelTitle.take(100),
      "primaryColorHex" to d.primaryColorHex,
      "secondaryColorHex" to d.secondaryColorHex,
      "borderColorHex" to d.borderColorHex,
      "heartColorHex" to d.heartColorHex,
      "glowColorHex" to d.glowColorHex,
      "textColorHex" to d.textColorHex,
      "backgroundColorHex" to d.backgroundColorHex,
      "gradientStartHex" to d.gradientStartHex,
      "gradientEndHex" to d.gradientEndHex,
      "backgroundImageUrl" to d.backgroundImageUrl.take(450_000),
      "frameImageUrl" to d.frameImageUrl.take(450_000),
      "leftFrameUrl" to d.leftFrameUrl.take(450_000),
      "rightFrameUrl" to d.rightFrameUrl.take(450_000),
      "heartId" to d.heartId.take(128),
      "heartScale" to d.heartScale.coerceIn(0.4f, 2.2f),
      "heartOffsetY" to d.heartOffsetY.coerceIn(-80f, 80f),
      "heartGlowEnabled" to d.heartGlowEnabled,
      "animationStyle" to d.animationStyle.take(40),
      "sparkleEnabled" to d.sparkleEnabled,
      "showDurationBadge" to d.showDurationBadge,
      "durationLabelPrefix" to d.durationLabelPrefix.take(40),
      "durationLabelSuffix" to d.durationLabelSuffix.take(40),
      "compactBadgeEnabled" to d.compactBadgeEnabled,
      "compactBadgeStyle" to d.compactBadgeStyle.take(40),
      "badgeIconUrl" to d.badgeIconUrl.take(450_000),
      "updatedAt" to FieldValue.serverTimestamp()
    )
  )

suspend fun LivoCloudWriters.syncCpHeart(h: CpHeartEntity): Result<Unit> =
  writeCosmeticDoc(
    "cp_hearts",
    h.heartId,
    mapOf(
      "heartId" to cleanIdPublic(h.heartId),
      "name" to h.name.take(100).ifBlank { "CP Heart" },
      "description" to h.description.take(300),
      "mediaUrl" to h.mediaUrl.take(740_000),
      "mimeType" to h.mimeType.take(48),
      "isAnimated" to h.isAnimated,
      "defaultScale" to h.defaultScale.coerceIn(0.4f, 2.2f),
      "defaultOffsetY" to h.defaultOffsetY.coerceIn(-80f, 80f),
      "glowColorHex" to h.glowColorHex,
      "glowEnabled" to h.glowEnabled,
      "animationStyle" to h.animationStyle.take(48),
      "assignedLevelsCsv" to h.assignedLevelsCsv.take(120),
      "isEnabled" to h.isEnabled,
      "createdBy" to h.createdBy.take(80),
      "updatedAt" to FieldValue.serverTimestamp()
    )
  )

suspend fun LivoCloudWriters.syncCpCardDesign(c: CpCardDesignEntity): Result<Unit> =
  writeCosmeticDoc(
    "cp_card_designs",
    c.designId,
    mapOf(
      "designId" to cleanIdPublic(c.designId),
      "name" to c.name.take(100).ifBlank { "CP Design" },
      "targetLevel" to c.targetLevel.coerceIn(1, 10),
      "status" to if (c.status == "PUBLISHED") "PUBLISHED" else "DRAFT",
      "primaryColorHex" to c.primaryColorHex,
      "secondaryColorHex" to c.secondaryColorHex,
      "borderColorHex" to c.borderColorHex,
      "heartColorHex" to c.heartColorHex,
      "glowColorHex" to c.glowColorHex,
      "textColorHex" to c.textColorHex,
      "backgroundColorHex" to c.backgroundColorHex,
      "gradientStartHex" to c.gradientStartHex,
      "gradientEndHex" to c.gradientEndHex,
      "backgroundImageUrl" to c.backgroundImageUrl.take(450_000),
      "frameImageUrl" to c.frameImageUrl.take(450_000),
      "heartId" to c.heartId.take(128),
      "animationStyle" to c.animationStyle.take(40),
      "aiPrompt" to c.aiPrompt.take(1000),
      "aiSummary" to c.aiSummary.take(600),
      "createdBy" to c.createdBy.take(80),
      "updatedAt" to FieldValue.serverTimestamp()
    )
  )

suspend fun LivoCloudWriters.syncProfileCard(card: ProfileCardEntity): Result<Unit> =
  writeCosmeticDoc(
    "profile_cards",
    card.cardId,
    mapOf(
      "cardId" to cleanIdPublic(card.cardId),
      "name" to card.name.take(100).ifBlank { "Profile Card" },
      "description" to card.description.take(300),
      "mediaUrl" to card.mediaUrl.take(540_000),
      "primaryColorHex" to card.primaryColorHex,
      "secondaryColorHex" to card.secondaryColorHex,
      "borderColorHex" to card.borderColorHex,
      "textColorHex" to card.textColorHex,
      "isAnimated" to card.isAnimated,
      "coinPrice" to card.coinPrice.coerceAtLeast(0L),
      "isFree" to card.isFree,
      "isVipOnly" to card.isVipOnly,
      "minVipLevel" to card.minVipLevel.coerceIn(0, 7),
      "durationDays" to card.durationDays,
      "isEnabled" to card.isEnabled,
      "sortOrder" to card.sortOrder,
      "status" to card.status.take(24),
      "createdBy" to card.createdBy.take(80),
      "updatedAt" to FieldValue.serverTimestamp()
    )
  )

suspend fun LivoCloudWriters.syncFloatingScreen(screen: FloatingScreenEntity): Result<Unit> =
  writeCosmeticDoc(
    "floating_screens",
    screen.screenId,
    mapOf(
      "screenId" to cleanIdPublic(screen.screenId),
      "name" to screen.name.take(100).ifBlank { "Floating Screen" },
      "description" to screen.description.take(300),
      "mediaUrl" to screen.mediaUrl.take(540_000),
      "videoUrl" to screen.videoUrl.take(1950),
      "animationStyle" to screen.animationStyle.take(40),
      "primaryColorHex" to screen.primaryColorHex,
      "secondaryColorHex" to screen.secondaryColorHex,
      "durationSec" to screen.durationSec.coerceIn(2, 10),
      "coinPrice" to screen.coinPrice.coerceAtLeast(0L),
      "isFree" to screen.isFree,
      "isVipOnly" to screen.isVipOnly,
      "minVipLevel" to screen.minVipLevel.coerceIn(0, 7),
      "durationDays" to screen.durationDays,
      "isEnabled" to screen.isEnabled,
      "sortOrder" to screen.sortOrder,
      "status" to screen.status.take(24),
      "createdBy" to screen.createdBy.take(80),
      "updatedAt" to FieldValue.serverTimestamp()
    )
  )

suspend fun LivoCloudWriters.syncAdminBadgeConfig(cfg: AdminBadgeConfigEntity): Result<Unit> =
  writeCosmeticDoc(
    "admin_badge_config",
    cfg.id,
    mapOf(
      "id" to cleanIdPublic(cfg.id),
      "badgeName" to cfg.badgeName.take(80),
      "badgeIconUrl" to cfg.badgeIconUrl.take(440_000),
      "adminCrownColorHex" to cfg.adminCrownColorHex,
      "leaderCrownColorHex" to cfg.leaderCrownColorHex,
      "superAdminColorHex" to cfg.superAdminColorHex,
      "officialColorHex" to cfg.officialColorHex,
      "showInRooms" to cfg.showInRooms,
      "showInChat" to cfg.showInChat,
      "showInProfile" to cfg.showInProfile,
      "showInLeaderboards" to cfg.showInLeaderboards,
      "isEnabled" to cfg.isEnabled,
      "updatedBy" to cfg.updatedBy.take(80),
      "updatedAt" to FieldValue.serverTimestamp()
    )
  )

suspend fun LivoCloudWriters.sendRoomEntryEvent(ev: RoomEntryEvent): Result<Unit> {
  val firestore = dbPublic() ?: return Result.success(Unit)
  val uid = authUidPublic() ?: return Result.success(Unit)
  val roomId = cleanIdPublic(ev.roomId)
  val eventId = cleanIdPublic(ev.eventId)
  val ref = firestore.collection("rooms").document(roomId)
    .collection("entry_events").document(eventId)
  return try {
    ref.set(
      mapOf(
        "eventId" to eventId,
        "roomId" to roomId,
        "userId" to uid,
        "userLivoId" to ev.userLivoId,
        "userName" to ev.userName.take(80),
        "userAvatar" to ev.userAvatar.take(240_000),
        "frameUrl" to ev.frameUrl.take(440_000),
        "effectId" to ev.effectId.take(128),
        "effectName" to ev.effectName.take(100),
        "bannerImageUrl" to ev.bannerImageUrl.take(440_000),
        "videoUrl" to ev.videoUrl.take(1950),
        "animationStyle" to ev.animationStyle.take(40),
        "primaryColorHex" to ev.primaryColorHex,
        "secondaryColorHex" to ev.secondaryColorHex,
        "durationSec" to ev.durationSec.coerceIn(2, 15),
        "soundUrl" to ev.soundUrl.take(2048),
        "soundVolume" to ev.soundVolume.coerceIn(0f, 1f).toDouble(),
        "soundEnabled" to ev.soundEnabled,
        "animationEnabled" to ev.animationEnabled,
        "priority" to ev.priority.coerceIn(1, 10),
        "timestampMillis" to ev.timestamp,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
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

fun LivoCloudSyncEngine.attachCosmeticAndCpStudioListeners() {
  val firestore = firestoreOrNull() ?: return
  val growthDao = upgradeDatabase.growthAndBannerDao()
  val platformDao = upgradeDatabase.platformUpgradeDao()

  fun DocumentSnapshot.str(k: String, d: String = ""): String = getString(k) ?: d
  fun DocumentSnapshot.lng(k: String, d: Long = 0L): Long = (get(k) as? Number)?.toLong() ?: d
  fun DocumentSnapshot.intVal(k: String, d: Int = 0): Int = (get(k) as? Number)?.toInt() ?: d
  fun DocumentSnapshot.flt(k: String, d: Float = 0f): Float = (get(k) as? Number)?.toFloat() ?: d
  fun DocumentSnapshot.boolVal(k: String, d: Boolean = false): Boolean = getBoolean(k) ?: d

  addUpgradeRegistration(firestore.collection("cp_level_designs").addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documents.forEach { d ->
        val lvl = d.intVal("level", d.id.removePrefix("lv_").toIntOrNull() ?: 0)
        if (lvl in 1..10) {
          growthDao.upsertCpLevelDesign(
            CpLevelDesignEntity(
              level = lvl,
              levelTitle = d.str("levelTitle", "Soulmates Lv.$lvl"),
              primaryColorHex = d.lng("primaryColorHex", 0xFFD97706L),
              secondaryColorHex = d.lng("secondaryColorHex", 0xFF7C3AEDL),
              borderColorHex = d.lng("borderColorHex", 0xFFFACC15L),
              heartColorHex = d.lng("heartColorHex", 0xFFF43F5EL),
              glowColorHex = d.lng("glowColorHex", 0xFFFDE68AL),
              textColorHex = d.lng("textColorHex", 0xFFFFFFFFL),
              backgroundColorHex = d.lng("backgroundColorHex", 0xFF1F1638L),
              gradientStartHex = d.lng("gradientStartHex", 0xFF2D1B4EL),
              gradientEndHex = d.lng("gradientEndHex", 0xFF1A1030L),
              backgroundImageUrl = d.str("backgroundImageUrl"),
              frameImageUrl = d.str("frameImageUrl"),
              leftFrameUrl = d.str("leftFrameUrl"),
              rightFrameUrl = d.str("rightFrameUrl"),
              heartId = d.str("heartId"),
              heartScale = d.flt("heartScale", 1.0f),
              heartOffsetY = d.flt("heartOffsetY", 0f),
              heartGlowEnabled = d.boolVal("heartGlowEnabled", true),
              animationStyle = d.str("animationStyle", "SPARKLE_GLOW"),
              sparkleEnabled = d.boolVal("sparkleEnabled", true),
              showDurationBadge = d.boolVal("showDurationBadge", true),
              durationLabelPrefix = d.str("durationLabelPrefix"),
              durationLabelSuffix = d.str("durationLabelSuffix", "Days"),
              compactBadgeEnabled = d.boolVal("compactBadgeEnabled", true),
              compactBadgeStyle = d.str("compactBadgeStyle", "GOLD_PILL"),
              badgeIconUrl = d.str("badgeIconUrl"),
              updatedAt = d.timestampMillis("updatedAt")
            )
          )
        }
      }
    }
  })

  addUpgradeRegistration(firestore.collection("cp_hearts").addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documentChanges.forEach { change ->
        if (change.type == DocumentChange.Type.REMOVED) {
          growthDao.deleteCpHeart(change.document.id)
        }
      }
      snaps.documents.forEach { d ->
        if (d.str("name").isNotBlank()) {
          growthDao.upsertCpHeart(
            CpHeartEntity(
              heartId = d.str("heartId", d.id),
              name = d.str("name"),
              description = d.str("description"),
              mediaUrl = d.str("mediaUrl"),
              mimeType = d.str("mimeType", "image/png"),
              isAnimated = d.boolVal("isAnimated"),
              defaultScale = d.flt("defaultScale", 1.0f),
              defaultOffsetY = d.flt("defaultOffsetY", 0f),
              glowColorHex = d.lng("glowColorHex", 0xFFF43F5EL),
              glowEnabled = d.boolVal("glowEnabled", true),
              animationStyle = d.str("animationStyle", "HEARTBEAT_GLOW"),
              assignedLevelsCsv = d.str("assignedLevelsCsv"),
              isEnabled = d.boolVal("isEnabled", true),
              createdBy = d.str("createdBy", "OFFICIAL"),
              updatedAt = d.timestampMillis("updatedAt")
            )
          )
        }
      }
    }
  })

  addUpgradeRegistration(firestore.collection("cp_card_designs").addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documentChanges.forEach { change ->
        if (change.type == DocumentChange.Type.REMOVED) {
          growthDao.deleteCpCardDesign(change.document.id)
        }
      }
      snaps.documents.forEach { d ->
        if (d.str("name").isNotBlank()) {
          growthDao.upsertCpCardDesign(
            CpCardDesignEntity(
              designId = d.str("designId", d.id),
              name = d.str("name"),
              targetLevel = d.intVal("targetLevel", 1).coerceIn(1, 10),
              status = d.str("status", "DRAFT"),
              primaryColorHex = d.lng("primaryColorHex", 0xFFD97706L),
              secondaryColorHex = d.lng("secondaryColorHex", 0xFF7C3AEDL),
              borderColorHex = d.lng("borderColorHex", 0xFFFACC15L),
              heartColorHex = d.lng("heartColorHex", 0xFFF43F5EL),
              glowColorHex = d.lng("glowColorHex", 0xFFFDE68AL),
              textColorHex = d.lng("textColorHex", 0xFFFFFFFFL),
              backgroundColorHex = d.lng("backgroundColorHex", 0xFF1F1638L),
              gradientStartHex = d.lng("gradientStartHex", 0xFF2D1B4EL),
              gradientEndHex = d.lng("gradientEndHex", 0xFF1A1030L),
              backgroundImageUrl = d.str("backgroundImageUrl"),
              frameImageUrl = d.str("frameImageUrl"),
              heartId = d.str("heartId"),
              animationStyle = d.str("animationStyle", "SPARKLE_GLOW"),
              aiPrompt = d.str("aiPrompt"),
              aiSummary = d.str("aiSummary"),
              createdBy = d.str("createdBy", "OFFICIAL"),
              updatedAt = d.timestampMillis("updatedAt")
            )
          )
        }
      }
    }
  })

  addUpgradeRegistration(firestore.collection("profile_cards").addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documentChanges.forEach { change ->
        if (change.type == DocumentChange.Type.REMOVED) {
          platformDao.deleteProfileCard(change.document.id)
        }
      }
      snaps.documents.forEach { d ->
        if (d.str("name").isNotBlank()) {
          platformDao.upsertProfileCard(
            ProfileCardEntity(
              cardId = d.str("cardId", d.id),
              name = d.str("name"),
              description = d.str("description"),
              mediaUrl = d.str("mediaUrl"),
              primaryColorHex = d.lng("primaryColorHex", 0xFF4C1D95),
              secondaryColorHex = d.lng("secondaryColorHex", 0xFFEC4899),
              borderColorHex = d.lng("borderColorHex", 0xFFF59E0B),
              textColorHex = d.lng("textColorHex", 0xFFFFFFFF),
              isAnimated = d.boolVal("isAnimated"),
              coinPrice = d.lng("coinPrice"),
              isFree = d.boolVal("isFree"),
              isVipOnly = d.boolVal("isVipOnly"),
              minVipLevel = d.intVal("minVipLevel"),
              durationDays = d.intVal("durationDays", -1),
              isEnabled = d.boolVal("isEnabled", true),
              sortOrder = d.intVal("sortOrder", 1),
              status = d.str("status", "PUBLISHED"),
              createdBy = d.str("createdBy", "OFFICIAL"),
              updatedAt = d.timestampMillis("updatedAt")
            )
          )
        }
      }
    }
  })

  addUpgradeRegistration(firestore.collection("floating_screens").addSnapshotListener { snaps, err ->
    if (err != null || snaps == null) return@addSnapshotListener
    upgradeSyncScope.launch {
      snaps.documentChanges.forEach { change ->
        if (change.type == DocumentChange.Type.REMOVED) {
          platformDao.deleteFloatingScreen(change.document.id)
        }
      }
      snaps.documents.forEach { d ->
        if (d.str("name").isNotBlank()) {
          platformDao.upsertFloatingScreen(
            FloatingScreenEntity(
              screenId = d.str("screenId", d.id),
              name = d.str("name"),
              description = d.str("description"),
              mediaUrl = d.str("mediaUrl"),
              videoUrl = d.str("videoUrl"),
              animationStyle = d.str("animationStyle", "SPARKLE_STREAM"),
              primaryColorHex = d.lng("primaryColorHex", 0xFF8B5CF6),
              secondaryColorHex = d.lng("secondaryColorHex", 0xFF22D3EE),
              durationSec = d.intVal("durationSec", 4),
              coinPrice = d.lng("coinPrice"),
              isFree = d.boolVal("isFree"),
              isVipOnly = d.boolVal("isVipOnly"),
              minVipLevel = d.intVal("minVipLevel"),
              durationDays = d.intVal("durationDays", -1),
              isEnabled = d.boolVal("isEnabled", true),
              sortOrder = d.intVal("sortOrder", 1),
              status = d.str("status", "PUBLISHED"),
              createdBy = d.str("createdBy", "OFFICIAL"),
              updatedAt = d.timestampMillis("updatedAt")
            )
          )
        }
      }
    }
  })

  addUpgradeRegistration(firestore.collection("admin_badge_config").document("current").addSnapshotListener { d, err ->
    if (err != null || d == null || !d.exists()) return@addSnapshotListener
    upgradeSyncScope.launch {
      platformDao.upsertAdminBadgeConfig(
        AdminBadgeConfigEntity(
          id = "current",
          badgeName = d.str("badgeName", "Official Admin"),
          badgeIconUrl = d.str("badgeIconUrl"),
          adminCrownColorHex = d.lng("adminCrownColorHex", 0xFFFACC15),
          leaderCrownColorHex = d.lng("leaderCrownColorHex", 0xFFF59E0B),
          superAdminColorHex = d.lng("superAdminColorHex", 0xFFEC4899),
          officialColorHex = d.lng("officialColorHex", 0xFF22D3EE),
          showInRooms = d.boolVal("showInRooms", true),
          showInChat = d.boolVal("showInChat", true),
          showInProfile = d.boolVal("showInProfile", true),
          showInLeaderboards = d.boolVal("showInLeaderboards", true),
          isEnabled = d.boolVal("isEnabled", true),
          updatedBy = d.str("updatedBy", "OFFICIAL"),
          updatedAt = d.timestampMillis("updatedAt")
        )
      )
    }
  })
}

fun LivoCloudSyncEngine.attachRoomEntryListener(
  roomRef: DocumentReference,
  roomId: String,
  joinWindowStart: Long,
  onEntryEvent: (RoomEntryEvent) -> Unit
) {
  addRoomDetailRegistration(
    roomRef.collection("entry_events")
      .whereEqualTo("roomId", roomId)
      .addSnapshotListener { snaps, err ->
        if (err != null || snaps == null) return@addSnapshotListener
        snaps.documentChanges.forEach { change ->
          if (change.type == DocumentChange.Type.ADDED) {
            val ev = FirestoreMappers.roomEntryEventFromDoc(change.document) ?: return@forEach
            if (ev.timestamp >= joinWindowStart) {
              onEntryEvent(ev)
            }
          }
        }
      }
  )
}
