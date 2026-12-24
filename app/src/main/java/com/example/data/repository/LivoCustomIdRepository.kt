package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.CustomIdActionResult
import com.example.data.model.CustomIdAvailability
import com.example.data.model.CustomIdMigrationReport
import com.example.data.model.CustomIdUserProfile
import com.example.data.model.FlaggedDuplicateRecord
import com.example.data.model.LivoCustomIdDisplayCache
import com.example.data.model.LivoCustomIdRules
import com.example.data.model.LivoIdAuditRecord
import com.example.data.model.LivoIdHistoryEntry
import com.example.data.model.SUPER_OFFICIAL_ADMIN_EMAIL
import com.example.data.remote.cloud.FirestoreAuthManager
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Date

/**
 * Spark-plan-safe Firestore repository for the Livo Custom ID Management System.
 * - Zero Cloud Functions, zero Cloud Scheduler, zero Blaze-only features.
 * - Zero whole-collection snapshot listeners; all reads are single-doc or paginated queries.
 * - Atomic runTransaction writes across livoIdRegistry, users, public_profiles, and livoIdAudit.
 * - Lazy expiry auto-revert runs client-side under Firestore Rules enforcing request.time > tempExpiresAt.
 */
class LivoCustomIdRepository(
  rawContext: Context
) {
  private val context: Context = rawContext.applicationContext ?: rawContext
  companion object {
    private const val TAG = "LivoCustomIdRepo"
    const val COL_REGISTRY = "livoIdRegistry"
    const val COL_USERS = "users"
    const val COL_PUBLIC = "public_profiles"
    const val COL_AUDIT = "livoIdAudit"
    const val COL_ADMINS = "admins"
    const val COL_DUPLICATES = "flaggedDuplicates"
    private const val MS_PER_DAY = 86_400_000L
  }

  data class PagedResult<T>(
    val items: List<T>,
    val lastCursor: DocumentSnapshot?,
    val hasMore: Boolean
  )

  private fun firestoreOrNull(): FirebaseFirestore? {
    if (!FirestoreAuthManager.isFirebaseInitialized(context)) return null
    val databaseId = try {
      context.getString(R.string.firestore_database_id).trim()
    } catch (_: Exception) {
      ""
    }
    val projectId = try {
      FirebaseApp.getInstance().options.projectId.orEmpty()
    } catch (_: Exception) {
      ""
    }
    val useDefault = databaseId.isBlank() ||
      databaseId.equals("(default)", ignoreCase = true) ||
      (projectId == "livo-d83b1" && databaseId.startsWith("ai-studio-"))
    return try {
      if (useDefault) FirebaseFirestore.getInstance()
      else FirebaseFirestore.getInstance(databaseId)
    } catch (e: Exception) {
      Log.w(TAG, "Unable to obtain FirebaseFirestore: ${e.message}")
      null
    }
  }

  private fun currentUidOrNull(): String? =
    FirestoreAuthManager.currentFirebaseUserOrNull(context)?.uid

  private fun rawIdToString(raw: Any?): String = when (raw) {
    is String -> raw.trim()
    is Number -> raw.toLong().toString()
    else -> ""
  }

  private fun parseTimestampMillis(raw: Any?): Long? = when (raw) {
    is Timestamp -> raw.toDate().time
    is Number -> raw.toLong().takeIf { it > 0L }
    else -> null
  }

  private fun parseHistoryList(raw: Any?): List<LivoIdHistoryEntry> {
    val list = raw as? List<*> ?: return emptyList()
    return list.mapNotNull { entry ->
      val m = entry as? Map<*, *> ?: return@mapNotNull null
      LivoIdHistoryEntry(
        livoId = rawIdToString(m["livoId"]),
        previousId = rawIdToString(m["previousId"]),
        byUid = (m["byUid"] as? String).orEmpty(),
        byRole = (m["byRole"] as? String).orEmpty(),
        atMillis = parseTimestampMillis(m["at"]) ?: parseTimestampMillis(m["atMillis"]) ?: 0L,
        isTemporary = (m["isTemporary"] as? Boolean) ?: false,
        expiresAtMillis = parseTimestampMillis(m["expiresAt"]),
        action = (m["action"] as? String).orEmpty().ifBlank { "ASSIGN" }
      )
    }
  }

  private fun profileFromSnapshot(snap: DocumentSnapshot): CustomIdUserProfile? {
    if (!snap.exists()) return null
    val d = snap.data ?: return null
    val uid = (d["uid"] as? String)?.ifBlank { null }
      ?: (d["userId"] as? String)?.ifBlank { null }
      ?: snap.id
    val currentId = rawIdToString(d["livoId"])
    val permId = rawIdToString(d["permanentLivoId"]).ifBlank { currentId }
    val tempId = rawIdToString(d["tempLivoId"])
    val tempExp = parseTimestampMillis(d["tempExpiresAt"])
    if (currentId.isNotBlank()) {
      LivoCustomIdDisplayCache.put(uid, currentId, permId, tempId, tempExp)
    }
    return CustomIdUserProfile(
      uid = uid,
      username = (d["nickname"] as? String).orEmpty().ifBlank { "LivoUser" },
      avatarUrl = (d["avatarUrl"] as? String).orEmpty().ifBlank { (d["photoBase64"] as? String).orEmpty() },
      role = (d["role"] as? String).orEmpty().ifBlank { "USER" },
      livoId = currentId,
      permanentLivoId = permId,
      tempLivoId = tempId,
      tempExpiresAtMillis = tempExp,
      livoIdUpdatedAtMillis = parseTimestampMillis(d["livoIdUpdatedAt"]) ?: parseTimestampMillis(d["updatedAt"]) ?: 0L,
      livoIdAssignedBy = (d["livoIdAssignedBy"] as? String).orEmpty(),
      history = parseHistoryList(d["livoIdAssignmentHistory"])
    )
  }

  /**
   * Resolves the caller's server-side admin role from Firestore (never trusts client UI state).
   * Actual enforcement happens inside Firestore Rules via get().
   */
  suspend fun resolveServerAdminRole(): String = withContext(Dispatchers.IO) {
    val authUser = FirestoreAuthManager.currentFirebaseUserOrNull(context) ?: return@withContext "USER"
    if (authUser.email.equals(SUPER_OFFICIAL_ADMIN_EMAIL, ignoreCase = true) && authUser.isEmailVerified) {
      return@withContext "OFFICIAL"
    }
    val db = firestoreOrNull() ?: return@withContext "USER"
    val adminDoc = runCatching {
      db.collection(COL_ADMINS).document(authUser.uid).get().await()
    }.getOrNull()
    if (adminDoc != null && adminDoc.exists()) {
      val r = adminDoc.getString("role")?.uppercase().orEmpty()
      if (r in setOf("OFFICIAL", "MANAGER", "SUPER_ADMIN")) return@withContext r
    }
    val userDoc = runCatching {
      db.collection(COL_USERS).document(authUser.uid).get().await()
    }.getOrNull()
    val userRole = userDoc?.getString("role")?.uppercase().orEmpty()
    if (userRole in setOf("OFFICIAL", "MANAGER", "SUPER_ADMIN")) userRole else "USER"
  }

  suspend fun fetchUserProfile(uid: String): Result<CustomIdUserProfile?> = withContext(Dispatchers.IO) {
    val db = firestoreOrNull() ?: return@withContext Result.failure(IllegalStateException("Firebase is not initialized."))
    try {
      val privSnap = db.collection(COL_USERS).document(uid).get().await()
      val privProfile = profileFromSnapshot(privSnap)
      if (privProfile != null) return@withContext Result.success(privProfile)
      val pubSnap = db.collection(COL_PUBLIC).document(uid).get().await()
      Result.success(profileFromSnapshot(pubSnap))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  /**
   * Spark-safe paginated user search by UID (1 read), Livo ID (exact string + legacy numeric),
   * or username prefix. Never listens to whole collections.
   */
  suspend fun searchUsersPaginated(
    rawQuery: String,
    pageLimit: Long = 15L,
    lastCursor: DocumentSnapshot? = null
  ): Result<PagedResult<CustomIdUserProfile>> = withContext(Dispatchers.IO) {
    val db = firestoreOrNull() ?: return@withContext Result.failure(IllegalStateException("Firebase is not initialized."))
    val q = rawQuery.trim()
    try {
      if (q.isEmpty()) {
        var query: Query = db.collection(COL_PUBLIC).orderBy("nickname").limit(pageLimit)
        if (lastCursor != null) query = query.startAfter(lastCursor)
        val snap = query.get().await()
        val items = snap.documents.mapNotNull { profileFromSnapshot(it) }
        return@withContext Result.success(
          PagedResult(items, snap.documents.lastOrNull(), snap.documents.size >= pageLimit)
        )
      }

      val results = linkedMapOf<String, CustomIdUserProfile>()

      // 1. Direct UID lookup (1 read) when cursor is null
      if (lastCursor == null && !q.contains(' ')) {
        val byUid = runCatching {
          db.collection(COL_USERS).document(q).get().await()
        }.getOrNull()
        val uidProfile = byUid?.let { profileFromSnapshot(it) }
        if (uidProfile != null) {
          results[uidProfile.uid] = uidProfile
        } else {
          val byPubUid = runCatching {
            db.collection(COL_PUBLIC).document(q).get().await()
          }.getOrNull()
          byPubUid?.let { profileFromSnapshot(it) }?.let { results[it.uid] = it }
        }
      }

      // 2. Exact Livo ID lookup (both String and legacy numeric Long)
      if (lastCursor == null && LivoCustomIdRules.isValidFormat(q)) {
        val byStrId = runCatching {
          db.collection(COL_PUBLIC).whereEqualTo("livoId", q).limit(5).get().await()
        }.getOrNull()
        byStrId?.documents?.mapNotNull { profileFromSnapshot(it) }?.forEach {
          results.putIfAbsent(it.uid, it)
        }
        val numId = q.toLongOrNull()
        if (numId != null) {
          val byNumId = runCatching {
            db.collection(COL_PUBLIC).whereEqualTo("livoId", numId).limit(5).get().await()
          }.getOrNull()
          byNumId?.documents?.mapNotNull { profileFromSnapshot(it) }?.forEach {
            results.putIfAbsent(it.uid, it)
          }
        }
      }

      // 3. Username prefix search (paginated)
      var prefixQuery: Query = db.collection(COL_PUBLIC)
        .orderBy("nickname")
        .startAt(q)
        .endAt(q + "\uf8ff")
        .limit(pageLimit)
      if (lastCursor != null) prefixQuery = prefixQuery.startAfter(lastCursor)
      val prefixSnap = prefixQuery.get().await()
      prefixSnap.documents.mapNotNull { profileFromSnapshot(it) }.forEach {
        results.putIfAbsent(it.uid, it)
      }

      // Hydrate exact history/permanent fields from users/{uid} for small direct results
      val hydrated = if (results.size <= 5) {
        results.values.map { p ->
          val priv = runCatching { db.collection(COL_USERS).document(p.uid).get().await() }.getOrNull()
          priv?.let { profileFromSnapshot(it) } ?: p
        }
      } else {
        results.values.toList()
      }

      Result.success(
        PagedResult(
          items = hydrated,
          lastCursor = prefixSnap.documents.lastOrNull(),
          hasMore = prefixSnap.documents.size >= pageLimit
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  /**
   * Checks format, role digit allowance, and single-doc registry existence (1 read).
   */
  suspend fun checkIdAvailability(rawId: String, actorRole: String): CustomIdAvailability =
    withContext(Dispatchers.IO) {
      if (rawId.isEmpty()) return@withContext CustomIdAvailability.Empty
      if (!LivoCustomIdRules.isValidFormat(rawId)) return@withContext CustomIdAvailability.InvalidFormat
      if (!LivoCustomIdRules.isAllowedForRole(rawId, actorRole)) {
        return@withContext CustomIdAvailability.NotAllowedForRole(
          LivoCustomIdRules.allowedRangeLabel(actorRole)
        )
      }
      val db = firestoreOrNull() ?: return@withContext CustomIdAvailability.InvalidFormat
      try {
        val snap = db.collection(COL_REGISTRY).document(rawId).get().await()
        if (snap.exists()) {
          CustomIdAvailability.AlreadyTaken(
            status = snap.getString("status").orEmpty().ifBlank { "active" },
            ownerUid = snap.getString("ownerUid").orEmpty()
          )
        } else {
          CustomIdAvailability.Available
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.w(TAG, "Availability check error for $rawId: ${e.message}")
        CustomIdAvailability.InvalidFormat
      }
    }

  /**
   * Atomic Firestore transaction assigning a permanent or temporary cute ID.
   * Verifies registry doc does not exist, reserves previous ID (never deletes),
   * updates users/{uid}, public_profiles/{uid}, and writes immutable livoIdAudit entry.
   */
  suspend fun assignCustomIdAtomic(
    targetUid: String,
    newIdRaw: String,
    isTemporary: Boolean,
    durationDays: Int = 7
  ): Result<CustomIdActionResult> = withContext(Dispatchers.IO) {
    val db = firestoreOrNull() ?: return@withContext Result.failure(IllegalStateException("Firebase is not initialized."))
    val actorUid = currentUidOrNull() ?: return@withContext Result.failure(IllegalStateException("Please sign in first."))
    val actorRole = resolveServerAdminRole()

    if (!LivoCustomIdRules.isValidFormat(newIdRaw)) {
      return@withContext Result.failure(IllegalArgumentException("MILO ID must be 1 to 8 digits only."))
    }
    if (!LivoCustomIdRules.isAllowedForRole(newIdRaw, actorRole)) {
      return@withContext Result.failure(
        SecurityException("Your role ($actorRole) can only assign ${LivoCustomIdRules.allowedRangeLabel(actorRole)}.")
      )
    }
    if (isTemporary && durationDays !in 1..3650) {
      return@withContext Result.failure(IllegalArgumentException("Temporary duration must be 1–3650 days."))
    }

    val newRegRef = db.collection(COL_REGISTRY).document(newIdRaw)
    val userRef = db.collection(COL_USERS).document(targetUid)
    val pubRef = db.collection(COL_PUBLIC).document(targetUid)
    val auditRef = db.collection(COL_AUDIT).document()

    val nowMillis = System.currentTimeMillis()
    val expiresAtMillis = if (isTemporary) nowMillis + (durationDays * MS_PER_DAY) else null
    val expiresAtTs = expiresAtMillis?.let { Timestamp(Date(it)) }

    try {
      val result = db.runTransaction { tx ->
        // --- ALL READS FIRST ---
        val newRegSnap = tx.get(newRegRef)
        if (newRegSnap.exists()) {
          throw IllegalStateException("ID '$newIdRaw' is already in registry (status: ${newRegSnap.getString("status") ?: "active"}).")
        }
        val userSnap = tx.get(userRef)
        if (!userSnap.exists()) {
          throw IllegalStateException("Target user record users/$targetUid does not exist.")
        }
        val pubSnap = tx.get(pubRef)
        val currentIdStr = rawIdToString(userSnap.get("livoId"))
        val existingPermStr = rawIdToString(userSnap.get("permanentLivoId")).ifBlank { currentIdStr }

        val prevRegRef = if (currentIdStr.isNotBlank() && LivoCustomIdRules.isValidFormat(currentIdStr) && currentIdStr != newIdRaw) {
          db.collection(COL_REGISTRY).document(currentIdStr)
        } else null
        val prevRegSnap = prevRegRef?.let { tx.get(it) }

        val historyExisting = (userSnap.get("livoIdAssignmentHistory") as? List<*>)
          ?.filterIsInstance<Map<String, Any>>()
          ?.toMutableList() ?: mutableListOf()

        // --- ALL WRITES ---
        val permToStore = if (isTemporary) {
          existingPermStr
        } else {
          // Permanent assignment updates the user's active permanent ID while old ID stays reserved
          newIdRaw
        }

        // 1. Reserve previous ID if valid and distinct (never deleted!)
        if (prevRegRef != null && prevRegSnap != null) {
          if (prevRegSnap.exists()) {
            val prevOwner = prevRegSnap.getString("ownerUid").orEmpty()
            if (prevOwner == targetUid) {
              tx.update(prevRegRef, mapOf("status" to "reserved"))
            }
          } else {
            tx.set(
              prevRegRef,
              mapOf(
                "livoId" to currentIdStr,
                "ownerUid" to targetUid,
                "assignedByUid" to actorUid,
                "assignedByRole" to actorRole,
                "assignedAt" to FieldValue.serverTimestamp(),
                "status" to "reserved",
                "previousId" to "",
                "isTemporary" to false
              )
            )
          }
        }

        // 2. Create new registry doc (never deleted, never reassigned)
        val regData = mutableMapOf<String, Any>(
          "livoId" to newIdRaw,
          "ownerUid" to targetUid,
          "assignedByUid" to actorUid,
          "assignedByRole" to actorRole,
          "assignedAt" to FieldValue.serverTimestamp(),
          "status" to if (isTemporary) "temp_active" else "active",
          "previousId" to currentIdStr,
          "isTemporary" to isTemporary
        )
        if (expiresAtTs != null) regData["expiresAt"] = expiresAtTs
        tx.set(newRegRef, regData)

        // 3. Append assignment history (capped at 25 entries)
        val historyEntry = mutableMapOf<String, Any>(
          "livoId" to newIdRaw,
          "previousId" to currentIdStr,
          "byUid" to actorUid,
          "byRole" to actorRole,
          "atMillis" to nowMillis,
          "isTemporary" to isTemporary,
          "action" to if (isTemporary) "ASSIGN_TEMP" else "ASSIGN_PERMANENT"
        )
        if (expiresAtMillis != null) historyEntry["expiresAt"] = expiresAtTs!!
        historyExisting.add(0, historyEntry)
        val cappedHistory = historyExisting.take(LivoCustomIdRules.MAX_HISTORY_ENTRIES)

        // 4. Update users/{targetUid}
        val userUpdates = mutableMapOf<String, Any>(
          "uid" to targetUid,
          "livoId" to newIdRaw,
          "permanentLivoId" to permToStore,
          "tempLivoId" to if (isTemporary) newIdRaw else "",
          "tempExpiresAt" to (expiresAtTs ?: FieldValue.delete()),
          "livoIdUpdatedAt" to FieldValue.serverTimestamp(),
          "livoIdAssignedBy" to actorUid,
          "livoIdAssignmentHistory" to cappedHistory,
          "updatedAt" to FieldValue.serverTimestamp()
        )
        tx.update(userRef, userUpdates)

        // 5. Update public_profiles/{targetUid}
        if (pubSnap.exists()) {
          val pubUpdates = mutableMapOf<String, Any>(
            "livoId" to newIdRaw,
            "tempLivoId" to if (isTemporary) newIdRaw else "",
            "tempExpiresAt" to (expiresAtTs ?: FieldValue.delete()),
            "updatedAt" to FieldValue.serverTimestamp()
          )
          tx.update(pubRef, pubUpdates)
        }

        // 6. Immutable audit record
        tx.set(
          auditRef,
          mapOf(
            "action" to if (isTemporary) "ASSIGN_TEMP" else "ASSIGN_PERMANENT",
            "livoId" to newIdRaw,
            "targetUid" to targetUid,
            "byUid" to actorUid,
            "byRole" to actorRole,
            "at" to FieldValue.serverTimestamp(),
            "details" to if (isTemporary) {
              "Assigned temp ID $newIdRaw for $durationDays day(s) (previous: $currentIdStr, permanent: $permToStore)"
            } else {
              "Assigned permanent ID $newIdRaw (previous: $currentIdStr)"
            }
          )
        )

        CustomIdActionResult(
          newLivoId = newIdRaw,
          previousId = currentIdStr,
          isTemporary = isTemporary,
          expiresAtMillis = expiresAtMillis
        )
      }.await()

      LivoCustomIdDisplayCache.put(
        uid = targetUid,
        currentId = result.newLivoId,
        permanentId = if (isTemporary) {
          LivoCustomIdDisplayCache.get(targetUid)?.permanentId?.ifBlank { result.previousId } ?: result.previousId
        } else {
          result.newLivoId
        },
        tempId = if (isTemporary) result.newLivoId else "",
        tempExpiresAtMillis = result.expiresAtMillis
      )
      Result.success(result)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  /**
   * Resets a user's display MILO ID back to a newly generated, guaranteed-unique 8-digit system ID
   * (atomic transaction across livoIdRegistry, users, public_profiles, and livoIdAudit).
   * Previous ID stays permanently reserved; permanent Firebase Auth UID is never modified.
   */
  suspend fun resetToSystemGeneratedId(targetUid: String): Result<CustomIdActionResult> = withContext(Dispatchers.IO) {
    val db = firestoreOrNull() ?: return@withContext Result.failure(IllegalStateException("Firebase is not initialized."))
    val actorUid = currentUidOrNull() ?: return@withContext Result.failure(IllegalStateException("Please sign in first."))
    val actorRole = resolveServerAdminRole()
    if (actorRole !in setOf("OFFICIAL", "MANAGER", "SUPER_ADMIN")) {
      return@withContext Result.failure(SecurityException("Only authorized administrators can reset user IDs."))
    }

    // Find a free 8-digit system numeric ID (10000000..99999999)
    var candidateId = ""
    for (attempt in 0 until 20) {
      val rand = (10_000_000L + kotlin.random.Random.nextLong(89_999_999L)).toString()
      val exists = runCatching {
        db.collection(COL_REGISTRY).document(rand).get().await().exists()
      }.getOrDefault(true)
      if (!exists) {
        candidateId = rand
        break
      }
    }
    if (candidateId.isBlank()) {
      return@withContext Result.failure(IllegalStateException("Unable to allocate a unique system ID. Please retry."))
    }

    val newRegRef = db.collection(COL_REGISTRY).document(candidateId)
    val userRef = db.collection(COL_USERS).document(targetUid)
    val pubRef = db.collection(COL_PUBLIC).document(targetUid)
    val auditRef = db.collection(COL_AUDIT).document()
    val nowMillis = System.currentTimeMillis()

    try {
      val result = db.runTransaction { tx ->
        val newRegSnap = tx.get(newRegRef)
        if (newRegSnap.exists()) {
          throw IllegalStateException("System ID collision detected. Please retry.")
        }
        val userSnap = tx.get(userRef)
        if (!userSnap.exists()) {
          throw IllegalStateException("Target user record users/$targetUid does not exist.")
        }
        val pubSnap = tx.get(pubRef)
        val currentIdStr = rawIdToString(userSnap.get("livoId"))

        val prevRegRef = if (currentIdStr.isNotBlank() && LivoCustomIdRules.isValidFormat(currentIdStr) && currentIdStr != candidateId) {
          db.collection(COL_REGISTRY).document(currentIdStr)
        } else null
        val prevRegSnap = prevRegRef?.let { tx.get(it) }

        val historyExisting = (userSnap.get("livoIdAssignmentHistory") as? List<*>)
          ?.filterIsInstance<Map<String, Any>>()
          ?.toMutableList() ?: mutableListOf()

        if (prevRegRef != null && prevRegSnap != null) {
          if (prevRegSnap.exists()) {
            if (prevRegSnap.getString("ownerUid").orEmpty() == targetUid) {
              tx.update(prevRegRef, mapOf("status" to "reserved"))
            }
          } else {
            tx.set(
              prevRegRef,
              mapOf(
                "livoId" to currentIdStr,
                "ownerUid" to targetUid,
                "assignedByUid" to actorUid,
                "assignedByRole" to actorRole,
                "assignedAt" to FieldValue.serverTimestamp(),
                "status" to "reserved",
                "previousId" to "",
                "isTemporary" to false
              )
            )
          }
        }

        tx.set(
          newRegRef,
          mapOf(
            "livoId" to candidateId,
            "ownerUid" to targetUid,
            "assignedByUid" to actorUid,
            "assignedByRole" to actorRole,
            "assignedAt" to FieldValue.serverTimestamp(),
            "status" to "active",
            "previousId" to currentIdStr,
            "isTemporary" to false
          )
        )

        historyExisting.add(
          0,
          mapOf(
            "livoId" to candidateId,
            "previousId" to currentIdStr,
            "byUid" to actorUid,
            "byRole" to actorRole,
            "atMillis" to nowMillis,
            "isTemporary" to false,
            "action" to "RESET_SYSTEM_ID"
          )
        )
        val cappedHistory = historyExisting.take(LivoCustomIdRules.MAX_HISTORY_ENTRIES)

        tx.update(
          userRef,
          mapOf(
            "uid" to targetUid,
            "livoId" to candidateId,
            "permanentLivoId" to candidateId,
            "tempLivoId" to "",
            "tempExpiresAt" to FieldValue.delete(),
            "livoIdUpdatedAt" to FieldValue.serverTimestamp(),
            "livoIdAssignedBy" to actorUid,
            "livoIdAssignmentHistory" to cappedHistory,
            "updatedAt" to FieldValue.serverTimestamp()
          )
        )

        if (pubSnap.exists()) {
          tx.update(
            pubRef,
            mapOf(
              "livoId" to candidateId,
              "tempLivoId" to "",
              "tempExpiresAt" to FieldValue.delete(),
              "updatedAt" to FieldValue.serverTimestamp()
            )
          )
        }

        tx.set(
          auditRef,
          mapOf(
            "action" to "RESET_SYSTEM_ID",
            "livoId" to candidateId,
            "targetUid" to targetUid,
            "byUid" to actorUid,
            "byRole" to actorRole,
            "at" to FieldValue.serverTimestamp(),
            "details" to "Reset user ID to system-generated ID $candidateId (previous: $currentIdStr)"
          )
        )

        CustomIdActionResult(
          newLivoId = candidateId,
          previousId = currentIdStr,
          isTemporary = false,
          expiresAtMillis = null
        )
      }.await()

      LivoCustomIdDisplayCache.put(
        uid = targetUid,
        currentId = result.newLivoId,
        permanentId = result.newLivoId,
        tempId = "",
        tempExpiresAtMillis = null
      )
      Result.success(result)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  /**
   * Extends a currently active temporary ID by additional days (same role digit limits apply).
   */
  suspend fun extendTemporaryId(targetUid: String, addDays: Int): Result<Long> = withContext(Dispatchers.IO) {
    val db = firestoreOrNull() ?: return@withContext Result.failure(IllegalStateException("Firebase is not initialized."))
    val actorUid = currentUidOrNull() ?: return@withContext Result.failure(IllegalStateException("Please sign in first."))
    val actorRole = resolveServerAdminRole()
    if (addDays !in 1..3650) {
      return@withContext Result.failure(IllegalArgumentException("Extension must be 1–3650 days."))
    }

    val userRef = db.collection(COL_USERS).document(targetUid)
    val pubRef = db.collection(COL_PUBLIC).document(targetUid)
    val auditRef = db.collection(COL_AUDIT).document()

    try {
      val newExpiry = db.runTransaction { tx ->
        val userSnap = tx.get(userRef)
        if (!userSnap.exists()) throw IllegalStateException("User not found.")
        val tempId = rawIdToString(userSnap.get("tempLivoId"))
        if (tempId.isBlank()) throw IllegalStateException("User has no active temporary ID.")
        if (!LivoCustomIdRules.isAllowedForRole(tempId, actorRole)) {
          throw SecurityException("Your role ($actorRole) cannot modify $tempId (${LivoCustomIdRules.allowedRangeLabel(actorRole)}).")
        }
        val regRef = db.collection(COL_REGISTRY).document(tempId)
        val regSnap = tx.get(regRef)
        val pubSnap = tx.get(pubRef)

        val currentExp = parseTimestampMillis(userSnap.get("tempExpiresAt")) ?: System.currentTimeMillis()
        val base = maxOf(currentExp, System.currentTimeMillis())
        val updatedExpMillis = base + (addDays * MS_PER_DAY)
        val updatedExpTs = Timestamp(Date(updatedExpMillis))

        tx.update(
          userRef,
          mapOf(
            "tempExpiresAt" to updatedExpTs,
            "livoIdUpdatedAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        )
        if (pubSnap.exists()) {
          tx.update(
            pubRef,
            mapOf(
              "tempExpiresAt" to updatedExpTs,
              "updatedAt" to FieldValue.serverTimestamp()
            )
          )
        }
        if (regSnap.exists()) {
          tx.update(regRef, mapOf("expiresAt" to updatedExpTs, "status" to "temp_active"))
        }
        tx.set(
          auditRef,
          mapOf(
            "action" to "EXTEND_TEMP",
            "livoId" to tempId,
            "targetUid" to targetUid,
            "byUid" to actorUid,
            "byRole" to actorRole,
            "at" to FieldValue.serverTimestamp(),
            "details" to "Extended temp ID $tempId by $addDays day(s)"
          )
        )
        updatedExpMillis
      }.await()

      val cached = LivoCustomIdDisplayCache.get(targetUid)
      if (cached != null) {
        LivoCustomIdDisplayCache.put(targetUid, cached.currentId, cached.permanentId, cached.tempId, newExpiry)
      }
      Result.success(newExpiry)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  /**
   * Cancels an active temporary ID immediately (admin only, same role digit range).
   * Reverts livoId back to permanentLivoId and marks registry status = temp_expired (stays reserved).
   */
  suspend fun cancelTemporaryId(targetUid: String): Result<String> = withContext(Dispatchers.IO) {
    val db = firestoreOrNull() ?: return@withContext Result.failure(IllegalStateException("Firebase is not initialized."))
    val actorUid = currentUidOrNull() ?: return@withContext Result.failure(IllegalStateException("Please sign in first."))
    val actorRole = resolveServerAdminRole()

    val userRef = db.collection(COL_USERS).document(targetUid)
    val pubRef = db.collection(COL_PUBLIC).document(targetUid)
    val auditRef = db.collection(COL_AUDIT).document()

    try {
      val revertedId = db.runTransaction { tx ->
        val userSnap = tx.get(userRef)
        if (!userSnap.exists()) throw IllegalStateException("User not found.")
        val tempId = rawIdToString(userSnap.get("tempLivoId"))
        val permId = rawIdToString(userSnap.get("permanentLivoId"))
        if (tempId.isBlank() || permId.isBlank()) {
          throw IllegalStateException("No active temporary ID to cancel.")
        }
        if (!LivoCustomIdRules.isAllowedForRole(tempId, actorRole)) {
          throw SecurityException("Your role ($actorRole) cannot cancel $tempId (${LivoCustomIdRules.allowedRangeLabel(actorRole)}).")
        }
        val tempRegRef = db.collection(COL_REGISTRY).document(tempId)
        val tempRegSnap = tx.get(tempRegRef)
        val pubSnap = tx.get(pubRef)

        val historyExisting = (userSnap.get("livoIdAssignmentHistory") as? List<*>)
          ?.filterIsInstance<Map<String, Any>>()
          ?.toMutableList() ?: mutableListOf()
        historyExisting.add(
          0,
          mapOf(
            "livoId" to permId,
            "previousId" to tempId,
            "byUid" to actorUid,
            "byRole" to actorRole,
            "atMillis" to System.currentTimeMillis(),
            "isTemporary" to false,
            "action" to "CANCEL_TEMP"
          )
        )

        tx.update(
          userRef,
          mapOf(
            "livoId" to permId,
            "tempLivoId" to "",
            "tempExpiresAt" to FieldValue.delete(),
            "livoIdUpdatedAt" to FieldValue.serverTimestamp(),
            "livoIdAssignmentHistory" to historyExisting.take(LivoCustomIdRules.MAX_HISTORY_ENTRIES),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        )
        if (pubSnap.exists()) {
          tx.update(
            pubRef,
            mapOf(
              "livoId" to permId,
              "tempLivoId" to "",
              "tempExpiresAt" to FieldValue.delete(),
              "updatedAt" to FieldValue.serverTimestamp()
            )
          )
        }
        if (tempRegSnap.exists()) {
          tx.update(tempRegRef, mapOf("status" to "temp_expired"))
        }
        tx.set(
          auditRef,
          mapOf(
            "action" to "CANCEL_TEMP",
            "livoId" to tempId,
            "targetUid" to targetUid,
            "byUid" to actorUid,
            "byRole" to actorRole,
            "at" to FieldValue.serverTimestamp(),
            "details" to "Cancelled temp ID $tempId; reverted to permanent ID $permId (temp ID kept reserved)"
          )
        )
        permId
      }.await()

      LivoCustomIdDisplayCache.put(targetUid, revertedId, revertedId, "", null)
      Result.success(revertedId)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  /**
   * Lazy expiry auto-revert WITHOUT Cloud Functions.
   * Safe to call on app open, profile load, or from the admin panel.
   * Returns the reverted permanent ID if a revert executed, or null if not expired / no temp ID.
   */
  suspend fun checkAndRevertExpiredTempId(targetUid: String): Result<String?> = withContext(Dispatchers.IO) {
    val db = firestoreOrNull() ?: return@withContext Result.success(null)
    val actorUid = currentUidOrNull() ?: return@withContext Result.success(null)
    val userRef = db.collection(COL_USERS).document(targetUid)
    val pubRef = db.collection(COL_PUBLIC).document(targetUid)
    val auditRef = db.collection(COL_AUDIT).document()

    try {
      // Quick pre-check read (Spark-friendly: avoids starting a transaction when nothing is expired)
      val preSnap = userRef.get().await()
      if (!preSnap.exists()) return@withContext Result.success(null)
      val preTempId = rawIdToString(preSnap.get("tempLivoId"))
      val preExpMillis = parseTimestampMillis(preSnap.get("tempExpiresAt"))
      val prePermId = rawIdToString(preSnap.get("permanentLivoId"))
      if (preTempId.isBlank() || preExpMillis == null || prePermId.isBlank()) {
        return@withContext Result.success(null)
      }
      if (System.currentTimeMillis() <= preExpMillis) {
        return@withContext Result.success(null)
      }

      val actorRole = if (actorUid == targetUid) "SELF_EXPIRY" else resolveServerAdminRole()

      val reverted = db.runTransaction { tx ->
        val userSnap = tx.get(userRef)
        val tempId = rawIdToString(userSnap.get("tempLivoId"))
        val permId = rawIdToString(userSnap.get("permanentLivoId"))
        val expMillis = parseTimestampMillis(userSnap.get("tempExpiresAt"))
        if (tempId.isBlank() || permId.isBlank() || expMillis == null || System.currentTimeMillis() <= expMillis) {
          return@runTransaction null
        }
        val tempRegRef = db.collection(COL_REGISTRY).document(tempId)
        val tempRegSnap = tx.get(tempRegRef)
        val pubSnap = tx.get(pubRef)

        val historyExisting = (userSnap.get("livoIdAssignmentHistory") as? List<*>)
          ?.filterIsInstance<Map<String, Any>>()
          ?.toMutableList() ?: mutableListOf()
        historyExisting.add(
          0,
          mapOf(
            "livoId" to permId,
            "previousId" to tempId,
            "byUid" to actorUid,
            "byRole" to actorRole,
            "atMillis" to System.currentTimeMillis(),
            "isTemporary" to false,
            "action" to "AUTO_REVERT_EXPIRED"
          )
        )

        tx.update(
          userRef,
          mapOf(
            "livoId" to permId,
            "tempLivoId" to "",
            "tempExpiresAt" to FieldValue.delete(),
            "livoIdUpdatedAt" to FieldValue.serverTimestamp(),
            "livoIdAssignmentHistory" to historyExisting.take(LivoCustomIdRules.MAX_HISTORY_ENTRIES),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        )
        if (pubSnap.exists()) {
          tx.update(
            pubRef,
            mapOf(
              "livoId" to permId,
              "tempLivoId" to "",
              "tempExpiresAt" to FieldValue.delete(),
              "updatedAt" to FieldValue.serverTimestamp()
            )
          )
        }
        if (tempRegSnap.exists()) {
          tx.update(tempRegRef, mapOf("status" to "temp_expired"))
        }
        tx.set(
          auditRef,
          mapOf(
            "action" to "AUTO_REVERT_EXPIRED",
            "livoId" to tempId,
            "targetUid" to targetUid,
            "byUid" to actorUid,
            "byRole" to actorRole,
            "at" to FieldValue.serverTimestamp(),
            "details" to "Temporary ID $tempId expired; reverted to permanent ID $permId (reserved permanently)"
          )
        )
        permId
      }.await()

      if (reverted != null) {
        LivoCustomIdDisplayCache.put(targetUid, reverted, reverted, "", null)
      }
      Result.success(reverted)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(TAG, "Lazy temp ID expiry check failed for $targetUid: ${e.message}")
      Result.failure(e)
    }
  }

  /**
   * Paginated audit history fetch (low reads, ordered newest first).
   */
  suspend fun fetchAuditHistoryPaginated(
    targetUid: String? = null,
    pageLimit: Long = 20L,
    lastCursor: DocumentSnapshot? = null
  ): Result<PagedResult<LivoIdAuditRecord>> = withContext(Dispatchers.IO) {
    val db = firestoreOrNull() ?: return@withContext Result.failure(IllegalStateException("Firebase is not initialized."))
    try {
      var query: Query = db.collection(COL_AUDIT)
      if (!targetUid.isNullOrBlank()) {
        query = query.whereEqualTo("targetUid", targetUid)
      }
      query = query.orderBy("at", Query.Direction.DESCENDING).limit(pageLimit)
      if (lastCursor != null) query = query.startAfter(lastCursor)
      val snap = query.get().await()
      val items = snap.documents.map { d ->
        LivoIdAuditRecord(
          id = d.id,
          action = d.getString("action").orEmpty(),
          livoId = rawIdToString(d.get("livoId")),
          targetUid = d.getString("targetUid").orEmpty(),
          byUid = d.getString("byUid").orEmpty(),
          byRole = d.getString("byRole").orEmpty(),
          atMillis = parseTimestampMillis(d.get("at")) ?: 0L,
          details = d.getString("details").orEmpty()
        )
      }
      Result.success(PagedResult(items, snap.documents.lastOrNull(), snap.documents.size >= pageLimit))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  /**
   * Safe paginated migration of existing user Livo IDs into livoIdRegistry.
   * NEVER overwrites or transfers ownership; duplicates are recorded in flaggedDuplicates for Super Admin review.
   */
  suspend fun migrateExistingUserIdsInBatches(batchSize: Long = 40L): Result<CustomIdMigrationReport> =
    withContext(Dispatchers.IO) {
      val db = firestoreOrNull() ?: return@withContext Result.failure(IllegalStateException("Firebase is not initialized."))
      val actorUid = currentUidOrNull() ?: return@withContext Result.failure(IllegalStateException("Please sign in first."))
      val actorRole = resolveServerAdminRole()
      if (actorRole !in setOf("SUPER_ADMIN", "OFFICIAL")) {
        return@withContext Result.failure(SecurityException("Only Super Admin / Official can run ID migration."))
      }

      var scanned = 0
      var created = 0
      var alreadyRegistered = 0
      var flagged = 0
      var cursor: DocumentSnapshot? = null

      try {
        while (true) {
          var q: Query = db.collection(COL_PUBLIC).orderBy("userId").limit(batchSize)
          if (cursor != null) q = q.startAfter(cursor)
          val page = q.get().await()
          if (page.isEmpty) break

          for (doc in page.documents) {
            val uid = doc.getString("userId")?.ifBlank { null } ?: doc.id
            val existingId = rawIdToString(doc.get("livoId"))
            if (!LivoCustomIdRules.isValidFormat(existingId)) continue
            scanned++

            val regRef = db.collection(COL_REGISTRY).document(existingId)
            val dupRef = db.collection(COL_DUPLICATES).document(existingId)

            val outcome = db.runTransaction { tx ->
              val regSnap = tx.get(regRef)
              if (!regSnap.exists()) {
                tx.set(
                  regRef,
                  mapOf(
                    "livoId" to existingId,
                    "ownerUid" to uid,
                    "assignedByUid" to actorUid,
                    "assignedByRole" to "MIGRATION",
                    "assignedAt" to FieldValue.serverTimestamp(),
                    "status" to "active",
                    "previousId" to "",
                    "isTemporary" to false
                  )
                )
                "CREATED"
              } else {
                val owner = regSnap.getString("ownerUid").orEmpty()
                if (owner == uid) {
                  "ALREADY"
                } else {
                  val dupSnap = tx.get(dupRef)
                  val uids = ((dupSnap.get("ownerUids") as? List<*>)
                    ?.filterIsInstance<String>()
                    ?.toMutableSet() ?: mutableSetOf()).apply {
                    if (owner.isNotBlank()) add(owner)
                    add(uid)
                  }
                  tx.set(
                    dupRef,
                    mapOf(
                      "livoId" to existingId,
                      "ownerUids" to uids.toList(),
                      "status" to "OPEN",
                      "detectedAt" to FieldValue.serverTimestamp(),
                      "notes" to "Existing ID collision detected during migration; ownership preserved.",
                      "resolvedByUid" to ""
                    )
                  )
                  "FLAGGED"
                }
              }
            }.await()

            when (outcome) {
              "CREATED" -> created++
              "ALREADY" -> alreadyRegistered++
              "FLAGGED" -> flagged++
            }
          }

          cursor = page.documents.lastOrNull()
          if (page.documents.size < batchSize) break
        }
        Result.success(
          CustomIdMigrationReport(
            scannedUsers = scanned,
            registryCreated = created,
            alreadyRegistered = alreadyRegistered,
            duplicatesFlagged = flagged
          )
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  suspend fun fetchFlaggedDuplicates(limit: Long = 20L): Result<List<FlaggedDuplicateRecord>> =
    withContext(Dispatchers.IO) {
      val db = firestoreOrNull() ?: return@withContext Result.failure(IllegalStateException("Firebase is not initialized."))
      try {
        val snap = db.collection(COL_DUPLICATES)
          .orderBy("detectedAt", Query.Direction.DESCENDING)
          .limit(limit)
          .get()
          .await()
        val list = snap.documents.map { d ->
          FlaggedDuplicateRecord(
            id = d.id,
            livoId = rawIdToString(d.get("livoId")).ifBlank { d.id },
            ownerUids = (d.get("ownerUids") as? List<*>)?.filterIsInstance<String>().orEmpty(),
            status = d.getString("status").orEmpty().ifBlank { "OPEN" },
            detectedAtMillis = parseTimestampMillis(d.get("detectedAt")) ?: 0L,
            resolvedByUid = d.getString("resolvedByUid").orEmpty(),
            notes = d.getString("notes").orEmpty()
          )
        }
        Result.success(list)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  suspend fun resolveFlaggedDuplicate(dupId: String, notes: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      val db = firestoreOrNull() ?: return@withContext Result.failure(IllegalStateException("Firebase is not initialized."))
      val actorUid = currentUidOrNull() ?: return@withContext Result.failure(IllegalStateException("Please sign in first."))
      try {
        db.collection(COL_DUPLICATES).document(dupId).update(
          mapOf(
            "status" to "RESOLVED",
            "resolvedByUid" to actorUid,
            "notes" to notes.trim().take(300)
          )
        ).await()
        Result.success(Unit)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      }
    }
}
