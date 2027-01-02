package com.example.data.remote.cloud

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.UUID
import kotlin.math.abs

class LivoCloudSyncEngine(
  private val context: Context,
  private val database: LivoDatabase,
  private val syncScope: CoroutineScope,
  private val onCurrentUserSynced: suspend (UserEntity) -> Unit,
  private val onReelsSynced: (List<ReelEntity>) -> Unit,
  private val onIncomingGiftClaimed: suspend (GiftTransactionEntity) -> Unit = {},
  private val onActiveRoomSynced: (RoomEntity) -> Unit = {},
  private val onRoomGiftEventReceived: (RoomGiftAnimationEvent) -> Unit = {},
  private val onRoomEmojiEventReceived: (RoomEmojiEventEntity) -> Unit = {},
  private val onRoomEntryEventReceived: (RoomEntryEvent) -> Unit = {},
  private val onParticipantLeftRoom: (String, String) -> Unit = { _, _ -> },
  internal val onOutgoingCoupleRequestAccepted: suspend (CoupleRequestEntity) -> Unit = {}
) {
  companion object {
    const val OFFICIAL_OWNER_EMAIL = SUPER_OFFICIAL_ADMIN_EMAIL
    const val OFFICIAL_OWNER_LIVO_ID = SUPER_OFFICIAL_ADMIN_LIVO_ID
    const val LEGACY_OWNER_LIVO_ID = LEGACY_OFFICIAL_OWNER_LIVO_ID
    private const val TAG = "LivoCloudSync"
    const val ACCOUNT_SYNC_TIMEOUT_MS = 15_000L
  }

  val writers: LivoCloudWriters = LivoCloudWriters(this)

  private val listenerLock = Any()
  private val activeRegistrations = mutableListOf<ListenerRegistration>()
  private val roomDetailRegistrations = mutableListOf<ListenerRegistration>()
  private val conversationMessageRegistrations = mutableMapOf<String, ListenerRegistration>()

  @Volatile
  private var activeSyncUid: String? = null

  @Volatile
  private var activeRoomSyncId: String? = null

  fun firestoreOrNull(): FirebaseFirestore? {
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
    // User's own Firebase Console project (e.g. livo-d83b1) uses the standard (default) Firestore database
    val useDefaultDatabase = databaseId.isBlank() ||
      databaseId.equals("(default)", ignoreCase = true) ||
      (projectId == "livo-d83b1" && databaseId.startsWith("ai-studio-"))

    return try {
      if (useDefaultDatabase) {
        FirebaseFirestore.getInstance()
      } else {
        FirebaseFirestore.getInstance(databaseId)
      }
    } catch (e: Exception) {
      Log.w(TAG, "Unable to obtain FirebaseFirestore(${if (useDefaultDatabase) "(default)" else databaseId}): ${e.message}")
      null
    }
  }

  fun authenticatedUidOrNull(): String? =
    FirestoreAuthManager.currentFirebaseUserOrNull(context)?.uid

  private fun isOfficialVerified(email: String?, isEmailVerified: Boolean): Boolean =
    email.equals(OFFICIAL_OWNER_EMAIL, ignoreCase = true) && isEmailVerified

  private fun isOfficialSession(): Boolean {
    val authUser = FirestoreAuthManager.currentFirebaseUserOrNull(context) ?: return false
    return isOfficialVerified(authUser.email, authUser.isEmailVerified)
  }

  private suspend fun checkIsOfficialAccount(
    firestore: FirebaseFirestore,
    uid: String,
    email: String?,
    isEmailVerified: Boolean,
    parsedLivoId: Long?
  ): Boolean {
    if (isOfficialVerified(email, isEmailVerified)) return true
    if (parsedLivoId == OFFICIAL_OWNER_LIVO_ID || parsedLivoId == LEGACY_OWNER_LIVO_ID) {
      val docId = parsedLivoId.toString()
      val officialIdSnap = runCatching {
        firestore.collection("official_livo_ids").document(docId).get().await()
      }.getOrNull()
      if (officialIdSnap != null && officialIdSnap.exists() && officialIdSnap.getString("userId") == uid) {
        return true
      }
    }
    val adminSnap = runCatching {
      firestore.collection("admins").document(uid).get().await()
    }.getOrNull()
    return adminSnap != null && adminSnap.exists() && adminSnap.getString("role") == "OFFICIAL"
  }

  suspend fun fetchOrCreateCloudUser(
    firebaseUser: FirebaseUser,
    onStageUpdate: (String) -> Unit = {}
  ): UserEntity? = withContext(Dispatchers.IO) {
    val uid = firebaseUser.uid
    val email = firebaseUser.email?.trim().orEmpty().ifBlank { "$uid@livo.user" }
    val emailOfficial = isOfficialVerified(firebaseUser.email, firebaseUser.isEmailVerified)
    val firestore = firestoreOrNull()

    // Locate any previously seeded/local account for migration into uid-keyed record
    val existingByUid = database.userDao().getUserById(uid)
    val existingBySub = database.userDao().getUserByGoogleSubId(uid)
    val existingByEmail = database.userDao().getUserByEmail(email)
    val legacyLocal = existingByUid ?: existingBySub ?: existingByEmail
    val legacyWallet = legacyLocal?.let { database.walletDao().getWallet(it.id) }

    if (firestore == null) {
      val localUser = buildMergedUser(uid, email, firebaseUser, legacyLocal, emailOfficial, isBrandNewCloudUser = false)
      database.userDao().insertUser(localUser)
      if (legacyLocal != null && legacyLocal.id != uid) {
        database.userDao().deleteUser(legacyLocal.id)
      }
      ensureLocalWallet(uid, legacyWallet)
      return@withContext localUser
    }

    var currentStage = "Connecting to Firestore"
    fun setStage(stage: String) {
      currentStage = stage
      onStageUpdate(stage)
    }

    try {
      withTimeout(ACCOUNT_SYNC_TIMEOUT_MS) {
        // 1. Read private user doc & public profile doc first so we know user's verified Livo ID
        setStage("Reading user profile (users/$uid)")
        val privateRef = firestore.collection("users").document(uid)
        val publicRef = firestore.collection("public_profiles").document(uid)
        val privateSnap = privateRef.get().await()
        setStage("Reading public profile (public_profiles/$uid)")
        val publicSnap = publicRef.get().await()

        val parsedExisting = if (privateSnap.exists()) {
          FirestoreMappers.userFromDoc(privateSnap, fallbackEmail = email)
        } else null

        setStage("Verifying authority (admins/$uid)")
        val isOfficial = checkIsOfficialAccount(
          firestore = firestore,
          uid = uid,
          email = firebaseUser.email,
          isEmailVerified = firebaseUser.isEmailVerified,
          parsedLivoId = parsedExisting?.livoId ?: legacyLocal?.livoId
        )

        if (isOfficial) {
          writers.registerOfficialUid(uid)
          val adminRef = firestore.collection("admins").document(uid)
          val adminSnap = adminRef.get().await()
          if (!adminSnap.exists()) {
            adminRef.set(
              mapOf(
                "userId" to uid,
                "role" to "OFFICIAL",
                "hierarchyLevel" to 1,
                "email" to email,
                "livoId" to (parsedExisting?.livoId ?: OFFICIAL_OWNER_LIVO_ID),
                "grantedBy" to "SYSTEM",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
              )
            ).await()
          } else {
            adminRef.update(
              mapOf(
                "role" to "OFFICIAL",
                "hierarchyLevel" to 1,
                "email" to email,
                "updatedAt" to FieldValue.serverTimestamp()
              )
            ).await()
          }
          if (emailOfficial || parsedExisting?.livoId == OFFICIAL_OWNER_LIVO_ID || parsedExisting?.livoId == LEGACY_OWNER_LIVO_ID) {
            val officialDocId = (parsedExisting?.livoId ?: OFFICIAL_OWNER_LIVO_ID).toString()
            runCatching {
              firestore.collection("official_livo_ids")
                .document(officialDocId)
                .set(
                  mapOf(
                    "livoId" to (parsedExisting?.livoId ?: OFFICIAL_OWNER_LIVO_ID),
                    "userId" to uid,
                    "email" to email,
                    "role" to "OFFICIAL",
                    "updatedAt" to FieldValue.serverTimestamp()
                  )
                ).await()
            }
          }
          runCatching {
            val allPerms = EnterprisePermission.entries.toSet()
            writers.syncAdminRole(PanelType.OFFICIAL, allPerms, uid)
            writers.syncAdminPermission(
              targetId = uid,
              userId = uid,
              role = PanelType.OFFICIAL.name,
              perms = allPerms,
              actorId = uid
            )
            firestore.collection("admin_accounts").document(uid).set(
              mapOf(
                "userId" to uid,
                "livoId" to (parsedExisting?.livoId ?: OFFICIAL_OWNER_LIVO_ID),
                "accountId" to "SUPER-OFFICIAL-${parsedExisting?.livoId ?: OFFICIAL_OWNER_LIVO_ID}",
                "panelId" to "panel_super_official_${parsedExisting?.livoId ?: OFFICIAL_OWNER_LIVO_ID}",
                "userName" to (parsedExisting?.nickname ?: "Super Official"),
                "email" to email,
                "role" to PanelType.OFFICIAL.name,
                "hierarchyLevel" to 1,
                "permissionsCsv" to allPerms.joinToString(",") { it.name },
                "status" to "ACTIVE",
                "isPrimarySuperOfficial" to true,
                "coinInventoryLimit" to 999999999L,
                "expiresAtMillis" to -1L,
                "createdBy" to "SYSTEM",
                "updatedAt" to FieldValue.serverTimestamp()
              )
            ).await()
          }
        }

        val resolvedUser: UserEntity = if (privateSnap.exists()) {
          val parsed = parsedExisting
            ?: buildMergedUser(uid, email, firebaseUser, legacyLocal, isOfficial, isBrandNewCloudUser = false)
          val effectiveRole = if (isOfficial) UserRole.OFFICIAL else parsed.role
          val resolvedName = resolveRealDisplayName(
            firebaseUser = firebaseUser,
            existingNickname = parsed.nickname,
            email = email,
            isOfficial = isOfficial
          )
          val updated = parsed.copy(
            id = uid,
            email = email,
            nickname = resolvedName,
            avatarUrl = parsed.avatarUrl.ifBlank { firebaseUser.photoUrl?.toString().orEmpty() },
            role = effectiveRole,
            isVerified = parsed.isVerified || isOfficial,
            profileCompleted = parsed.profileCompleted || isOfficial,
            isOnline = true,
            googleSubId = if (firebaseUser.providerData.any { it.providerId == "google.com" }) uid else parsed.googleSubId,
            phoneNumber = parsed.phoneNumber.ifBlank { firebaseUser.phoneNumber.orEmpty() },
            phoneCountryCode = parsed.phoneCountryCode
          )
          database.userDao().insertUser(updated)
          if (!publicSnap.exists()) {
            setStage("Creating public profile (public_profiles/$uid)")
            publicRef.set(FirestoreMappers.userToPublicCreateMap(updated)).await()
          }
          setStage("Updating user profile (users/$uid)")
          val updateRes = writers.updateUserProfiles(updated)
          if (updateRes.isFailure) {
            throw updateRes.exceptionOrNull() ?: IllegalStateException("Failed to update user profile")
          }
          updated
        } else {
          val newUser = buildMergedUser(
            uid = uid,
            email = email,
            firebaseUser = firebaseUser,
            legacyLocal = legacyLocal,
            isOfficial = isOfficial,
            isBrandNewCloudUser = legacyLocal == null
          )
          setStage("Creating user profile (users/$uid)")
          privateRef.set(FirestoreMappers.userToPrivateCreateMap(newUser)).await()
          if (!publicSnap.exists()) {
            setStage("Creating public profile (public_profiles/$uid)")
            publicRef.set(FirestoreMappers.userToPublicCreateMap(newUser)).await()
          } else {
            setStage("Updating public profile (public_profiles/$uid)")
            val updateRes = writers.updateUserProfiles(newUser)
            if (updateRes.isFailure) {
              throw updateRes.exceptionOrNull() ?: IllegalStateException("Failed to update public profile")
            }
          }
          writers.syncLivoIdAuthLookup(newUser.livoId, uid, email)
          database.userDao().insertUser(newUser)
          newUser
        }

        // Clean up legacy UUID row if migrated to uid
        if (legacyLocal != null && legacyLocal.id != uid) {
          database.userDao().deleteUser(legacyLocal.id)
        }

        // 3. Ensure primary wallet exists in cloud and Room
        setStage("Syncing wallet (users/$uid/wallet/primary)")
        val walletRef = privateRef.collection("wallet").document("primary")
        val walletSnap = walletRef.get().await()
        if (walletSnap.exists()) {
          val cloudWallet = FirestoreMappers.walletFromDoc(walletSnap)
          if (cloudWallet != null) {
            database.walletDao().insertOrUpdateWallet(cloudWallet)
          } else {
            val w = ensureLocalWallet(uid, legacyWallet)
            walletRef.set(FirestoreMappers.walletToCreateMap(w)).await()
          }
        } else {
          val w = ensureLocalWallet(uid, legacyWallet)
          walletRef.set(FirestoreMappers.walletToCreateMap(w)).await()
        }

        resolvedUser
      }
    } catch (e: TimeoutCancellationException) {
      handleFirestoreError(e, OperationType.GET, "users/$uid [$currentStage]")
      throw CloudSyncStageException(
        stage = currentStage,
        errorCode = "DEADLINE_EXCEEDED (TIMEOUT)",
        isTimeout = true,
        cause = e
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, "users/$uid [$currentStage]")
      val fsEx = unwrapFirestoreException(e)
      val code = fsEx?.code?.name ?: e::class.java.simpleName.ifBlank { "SYNC_ERROR" }
      throw CloudSyncStageException(
        stage = currentStage,
        errorCode = code,
        isTimeout = false,
        cause = fsEx ?: e
      )
    }
  }

  private fun String.isPlaceholderNickname(): Boolean {
    val trimmed = trim()
    return trimmed.isBlank() ||
      trimmed == "LivoUser" ||
      trimmed == "User" ||
      trimmed == "Guest" ||
      trimmed.matches(Regex("^LivoUser_\\d+$"))
  }

  private fun resolveRealDisplayName(
    firebaseUser: FirebaseUser,
    existingNickname: String?,
    email: String,
    isOfficial: Boolean
  ): String {
    val existingReal = existingNickname?.trim()?.takeIf { !it.isPlaceholderNickname() }
    val firebaseName = firebaseUser.displayName?.trim()?.takeIf { !it.isPlaceholderNickname() }
    val emailHandle = email.substringBefore("@").trim()
      .takeIf {
        it.isNotBlank() &&
          !email.endsWith("@livo.user", ignoreCase = true) &&
          !email.endsWith("@auth.livo.internal", ignoreCase = true)
      }
    val phoneLabel = firebaseUser.phoneNumber?.trim()?.takeIf { it.isNotBlank() }
    return existingReal
      ?: firebaseName
      ?: (if (isOfficial) "Shahroz Maher" else null)
      ?: emailHandle
      ?: phoneLabel
      ?: "User ${firebaseUser.uid.take(6)}"
  }

  private fun buildMergedUser(
    uid: String,
    email: String,
    firebaseUser: FirebaseUser,
    legacyLocal: UserEntity?,
    isOfficial: Boolean,
    isBrandNewCloudUser: Boolean
  ): UserEntity {
    val rawDerived = 10000000L + (abs(uid.hashCode().toLong()) % 89999999L)
    val safeRandomLivoId = if (rawDerived == OFFICIAL_OWNER_LIVO_ID || rawDerived == LEGACY_OWNER_LIVO_ID) {
      rawDerived + 2L
    } else {
      rawDerived
    }
    val derivedLivoId = if (isOfficial) {
      legacyLocal?.livoId?.takeIf { it == OFFICIAL_OWNER_LIVO_ID || it == LEGACY_OWNER_LIVO_ID }
        ?: OFFICIAL_OWNER_LIVO_ID
    } else {
      legacyLocal?.livoId?.takeIf { it >= 1000000L && it != OFFICIAL_OWNER_LIVO_ID && it != LEGACY_OWNER_LIVO_ID }
        ?: safeRandomLivoId
    }
    val displayName = resolveRealDisplayName(
      firebaseUser = firebaseUser,
      existingNickname = legacyLocal?.nickname,
      email = email,
      isOfficial = isOfficial
    )
    val avatar = firebaseUser.photoUrl?.toString()?.takeIf { it.isNotBlank() }
      ?: legacyLocal?.avatarUrl
      ?: ""

    val existingCountryCode = legacyLocal?.countryCode.orEmpty()
    val resolvedCountry = LivoCountries.findByCodeOrName(existingCountryCode)

    return UserEntity(
      id = uid,
      livoId = derivedLivoId,
      email = email,
      nickname = displayName,
      avatarUrl = avatar,
      bio = legacyLocal?.bio ?: if (isOfficial) "Founder & Official Owner of MILO Enterprise Voice Platform." else "",
      gender = legacyLocal?.gender ?: "unspecified",
      countryCode = resolvedCountry?.code ?: existingCountryCode,
      countryName = legacyLocal?.countryName?.ifBlank { resolvedCountry?.name.orEmpty() }
        ?: resolvedCountry?.name.orEmpty(),
      countryFlag = legacyLocal?.countryFlag?.ifBlank { resolvedCountry?.flag.orEmpty() }
        ?: resolvedCountry?.flag.orEmpty(),
      profileCompleted = if (isOfficial) true else if (isBrandNewCloudUser) false else (legacyLocal?.profileCompleted ?: true),
      role = if (isOfficial) UserRole.OFFICIAL else (legacyLocal?.role ?: UserRole.USER),
      level = (legacyLocal?.level ?: 1).coerceIn(1, 200),
      experiencePoints = legacyLocal?.experiencePoints ?: 0L,
      wealthScore = legacyLocal?.wealthScore ?: 0L,
      charmScore = legacyLocal?.charmScore ?: 0L,
      followersCount = legacyLocal?.followersCount ?: 0,
      followingCount = legacyLocal?.followingCount ?: 0,
      visitorsCount = legacyLocal?.visitorsCount ?: 0,
      equippedFrameId = legacyLocal?.equippedFrameId?.takeIf { it.isNotBlank() },
      equippedEntryEffectId = legacyLocal?.equippedEntryEffectId?.takeIf { it.isNotBlank() },
      isOnline = true,
      isBanned = legacyLocal?.isBanned ?: false,
      isVerified = isOfficial || (legacyLocal?.isVerified ?: false),
      suspendedUntilMillis = legacyLocal?.suspendedUntilMillis ?: 0L,
      banReason = legacyLocal?.banReason,
      googleSubId = if (firebaseUser.providerData.any { it.providerId == "google.com" }) uid else legacyLocal?.googleSubId,
      createdAt = legacyLocal?.createdAt ?: System.currentTimeMillis(),
      phoneNumber = firebaseUser.phoneNumber?.takeIf { it.isNotBlank() } ?: legacyLocal?.phoneNumber.orEmpty(),
      phoneCountryCode = legacyLocal?.phoneCountryCode.orEmpty()
    )
  }

  private suspend fun ensureLocalWallet(uid: String, migratedWallet: CoinWalletEntity?): CoinWalletEntity {
    val existing = database.walletDao().getWallet(uid)
    if (existing != null) return existing
    val initial = migratedWallet?.copy(userId = uid, updatedAt = System.currentTimeMillis())
      ?: CoinWalletEntity(
        userId = uid,
        balance = 0L,
        diamondBalance = 0L,
        totalRecharged = 0L,
        totalSpent = 0L
      )
    database.walletDao().insertOrUpdateWallet(initial)
    return initial
  }

  fun startCloudSync(uid: String, email: String?) {
    val firestore = firestoreOrNull() ?: return
    val isOfficial = writers.isOfficialAuthEmail() ||
      isOfficialSession() ||
      (email.equals(OFFICIAL_OWNER_EMAIL, ignoreCase = true) &&
        (FirestoreAuthManager.currentFirebaseUserOrNull(context)?.isEmailVerified == true))

    synchronized(listenerLock) {
      if (activeSyncUid == uid && activeRegistrations.isNotEmpty()) return
      detachGlobalListenersLocked()
      activeSyncUid = uid
      attachPlatformUpgradeListeners(uid)
      attachSuperAdminListeners(uid, isOfficial)
      attachGreedyCatListeners(uid)
      attachUpgradeFeatureListeners(uid, isOfficial)

      // Lazy expiry check for temporary cute Livo IDs (no Cloud Functions required)
      syncScope.launch {
        com.example.data.repository.LivoCustomIdRepository(context).checkAndRevertExpiredTempId(uid)
      }

      // 1. Own private user profile
      activeRegistrations += firestore.collection("users").document(uid)
        .addSnapshotListener { snap, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.GET, "users/$uid")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snap == null || !snap.exists()) return@addSnapshotListener
          val parsed = FirestoreMappers.userFromDoc(snap, fallbackEmail = email.orEmpty()) ?: return@addSnapshotListener
          syncScope.launch {
            database.userDao().insertUser(parsed)
            onCurrentUserSynced(parsed)
          }
        }

      // 2. Active public profiles directory (merges without overwriting private PII)
      activeRegistrations += firestore.collection("public_profiles")
        .whereEqualTo("status", "ACTIVE")
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "public_profiles")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            snaps.documents.forEach { doc ->
              val pub = FirestoreMappers.userFromDoc(doc) ?: return@forEach
              val existing = database.userDao().getUserById(pub.id)
              val merged = if (existing != null) {
                existing.copy(
                  livoId = pub.livoId,
                  nickname = pub.nickname,
                  avatarUrl = pub.avatarUrl,
                  bio = pub.bio,
                  countryCode = pub.countryCode,
                  countryName = pub.countryName,
                  countryFlag = pub.countryFlag,
                  regionCode = pub.regionCode.ifBlank { existing.regionCode },
                  regionName = pub.regionName.ifBlank { existing.regionName },
                  regionLocked = pub.regionLocked || existing.regionLocked,
                  regionLockedAt = if (pub.regionLockedAt > 0L) pub.regionLockedAt else existing.regionLockedAt,
                  regionUpdatedBy = pub.regionUpdatedBy.ifBlank { existing.regionUpdatedBy },
                  regionUpdatedAt = maxOf(pub.regionUpdatedAt, existing.regionUpdatedAt),
                  profileCompleted = existing.profileCompleted || pub.profileCompleted,
                  role = pub.role,
                  level = pub.level,
                  experiencePoints = pub.experiencePoints,
                  wealthScore = pub.wealthScore,
                  charmScore = pub.charmScore,
                  followersCount = pub.followersCount,
                  followingCount = pub.followingCount,
                  visitorsCount = pub.visitorsCount,
                  equippedFrameId = pub.equippedFrameId?.takeIf { it.isNotBlank() },
                  equippedEntryEffectId = pub.equippedEntryEffectId?.takeIf { it.isNotBlank() },
                  activeFrameUrl = pub.activeFrameUrl,
                  chatBubbleId = pub.chatBubbleId,
                  equippedProfileCardId = pub.equippedProfileCardId,
                  equippedFloatingScreenId = pub.equippedFloatingScreenId,
                  isOnline = pub.isOnline,
                  isBanned = pub.isBanned,
                  photoBase64 = pub.photoBase64.ifBlank { existing.photoBase64 },
                  ownedRoomId = pub.ownedRoomId ?: existing.ownedRoomId,
                  dateOfBirth = if (pub.showDobPublicly) pub.dateOfBirth else existing.dateOfBirth,
                  showDobPublicly = pub.showDobPublicly
                )
              } else {
                pub
              }
              database.userDao().insertUser(merged)
              database.roomDao().updateSeatProfileForUser(
                userId = merged.id,
                userName = merged.nickname,
                userAvatar = merged.avatarUrl,
                equippedFrameId = merged.equippedFrameId
              )
              database.roomDao().updateParticipantProfileForUser(
                userId = merged.id,
                userName = merged.nickname,
                userAvatar = merged.avatarUrl
              )
              database.roomDao().updateOwnerProfileForRooms(
                ownerId = merged.id,
                ownerName = merged.nickname,
                ownerAvatar = merged.avatarUrl
              )
              if (merged.id == uid) {
                onCurrentUserSynced(merged)
              }
            }
          }
        }

      // 2b. Real-time Follows synchronization (both following and followers for mutual-friend chat)
      activeRegistrations += firestore.collection("follows")
        .whereEqualTo("followerId", uid)
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "follows(following)")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            val cloudTargets = snaps.documents.mapNotNull { doc ->
              val fId = doc.getString("followerId") ?: return@mapNotNull null
              val tId = doc.getString("followingId") ?: return@mapNotNull null
              val createdAt = doc.timestampMillis("createdAt")
              FollowEntity(followerId = fId, followingId = tId, createdAt = createdAt)
            }
            val cloudKeys = cloudTargets.map { it.followerId to it.followingId }.toSet()
            cloudTargets.forEach { database.userDao().insertFollow(it) }
            database.userDao().getFollowingRows(uid).forEach { local ->
              if ((local.followerId to local.followingId) !in cloudKeys) {
                database.userDao().deleteFollow(local.followerId, local.followingId)
              }
            }
          }
        }

      activeRegistrations += firestore.collection("follows")
        .whereEqualTo("followingId", uid)
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "follows(followers)")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            val cloudFollowers = snaps.documents.mapNotNull { doc ->
              val fId = doc.getString("followerId") ?: return@mapNotNull null
              val tId = doc.getString("followingId") ?: return@mapNotNull null
              val createdAt = doc.timestampMillis("createdAt")
              FollowEntity(followerId = fId, followingId = tId, createdAt = createdAt)
            }
            val cloudKeys = cloudFollowers.map { it.followerId to it.followingId }.toSet()
            cloudFollowers.forEach { database.userDao().insertFollow(it) }
            database.userDao().getFollowerRows(uid).forEach { local ->
              if ((local.followerId to local.followingId) !in cloudKeys) {
                database.userDao().deleteFollow(local.followerId, local.followingId)
              }
            }
          }
        }

      // 2c. Profile Visitors subcollection (deduplicated per visitor UID)
      activeRegistrations += firestore.collection("public_profiles").document(uid)
        .collection("visitors")
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "public_profiles/$uid/visitors")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            snaps.documents.forEach { doc ->
              FirestoreMappers.profileVisitFromDoc(doc)?.let { visit ->
                database.userDao().upsertProfileVisit(visit)
              }
            }
          }
        }

      // 3. Own wallet
      val userRef = firestore.collection("users").document(uid)
      activeRegistrations += userRef.collection("wallet").document("primary")
        .addSnapshotListener { snap, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.GET, "users/$uid/wallet/primary")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snap == null || !snap.exists()) return@addSnapshotListener
          val wallet = FirestoreMappers.walletFromDoc(snap) ?: return@addSnapshotListener
          syncScope.launch {
            database.walletDao().insertOrUpdateWallet(wallet)
          }
        }

      // 4. Own coin transactions
      activeRegistrations += userRef.collection("coin_transactions")
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "users/$uid/coin_transactions")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            snaps.documents.forEach { doc ->
              val d = doc.data ?: return@forEach
              val txId = d["transactionId"].asStr(doc.id)
              val existing = database.walletDao().getTransactionById(txId)
              database.walletDao().insertTransaction(
                CoinTransactionEntity(
                  id = existing?.id ?: doc.id,
                  transactionId = txId,
                  userId = d["userId"].asStr(uid),
                  amount = d["amount"].asLong(0L),
                  balanceBefore = d["balanceBefore"].asLong(0L),
                  balanceAfter = d["balanceAfter"].asLong(0L),
                  type = d["type"].asStr("RECHARGE"),
                  referenceId = d["referenceId"].asNullableStr(),
                  description = d["description"].asStr(""),
                  status = d["status"].asStr("COMPLETED"),
                  timestamp = doc.timestampMillis("createdAt")
                )
              )
            }
          }
        }

      // 5. Own diamond transactions
      activeRegistrations += userRef.collection("diamond_transactions")
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "users/$uid/diamond_transactions")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            snaps.documents.forEach { doc ->
              val d = doc.data ?: return@forEach
              val txId = d["transactionId"].asStr(doc.id)
              database.walletDao().insertDiamondTransaction(
                DiamondTransactionEntity(
                  id = doc.id,
                  transactionId = txId,
                  userId = d["userId"].asStr(uid),
                  amount = d["amount"].asLong(0L),
                  balanceBefore = d["balanceBefore"].asLong(0L),
                  balanceAfter = d["balanceAfter"].asLong(0L),
                  type = d["type"].asStr("GIFT_REWARD"),
                  referenceId = d["referenceId"].asNullableStr(),
                  description = d["description"].asStr(""),
                  timestamp = doc.timestampMillis("createdAt")
                )
              )
            }
          }
        }

      // 6. Own notifications
      activeRegistrations += userRef.collection("notifications")
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "users/$uid/notifications")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            snaps.documents.forEach { doc ->
              val d = doc.data ?: return@forEach
              database.socialDao().insertNotification(
                NotificationEntity(
                  id = doc.id,
                  userId = d["userId"].asStr(uid),
                  title = d["title"].asStr("Notice"),
                  content = d["content"].asStr(""),
                  type = d["type"].asStr("SYSTEM"),
                  targetType = d["targetType"].asStr(""),
                  targetId = d["targetId"].asStr(""),
                  secondaryId = d["secondaryId"].asStr(""),
                  isRead = d["isRead"].asBool(false),
                  timestamp = doc.timestampMillis("createdAt")
                )
              )
            }
          }
        }

      // 7. Own inventory items
      activeRegistrations += userRef.collection("inventory")
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "users/$uid/inventory")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            snaps.documents.forEach { doc ->
              val d = doc.data ?: return@forEach
              database.socialDao().insertInventoryItem(
                UserInventoryEntity(
                  userId = d["userId"].asStr(uid),
                  itemId = d["itemId"].asStr(doc.id),
                  itemName = d["itemName"].asStr("Item"),
                  itemType = d["itemType"].asStr("AVATAR_FRAME"),
                  isEquipped = d["isEquipped"].asBool(false),
                  acquiredAt = doc.timestampMillis("createdAt")
                )
              )
            }
          }
        }

      // 8. Global ACTIVE Voice Rooms
      activeRegistrations += firestore.collection("rooms")
        .whereEqualTo("status", "ACTIVE")
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "rooms")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            val cloudRooms = snaps.documents.mapNotNull { FirestoreMappers.roomFromDoc(it) }
            val cloudIds = cloudRooms.map { it.id }.toSet()
            cloudRooms.forEach { room ->
              database.roomDao().insertRoom(room)
              if (activeRoomSyncId == room.id) {
                onActiveRoomSynced(room)
              }
            }
            val localActive = database.roomDao().getActiveRoomsSnapshot()
            localActive.forEach { localRoom ->
              if (localRoom.id !in cloudIds) {
                database.roomDao().closeRoom(localRoom.id)
              }
            }
          }
        }

      // 9. Global COMPLETED Gift Transactions + Cross-Device Receiver Settlement
      activeRegistrations += firestore.collection("gift_transactions")
        .whereEqualTo("status", "COMPLETED")
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "gift_transactions")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            snaps.documents.forEach { doc ->
              val tx = FirestoreMappers.giftTxFromDoc(doc) ?: return@forEach
              val alreadyLocal = database.walletDao().getGiftTransactionByTxId(tx.transactionId) != null
              database.walletDao().insertGiftTransaction(tx)
              if (tx.receiverId == uid && tx.senderId != uid && !alreadyLocal) {
                claimIncomingGiftIfUnclaimed(firestore, uid, tx)
              }
            }
          }
        }

      // 10. Verified Room Activity Logs (Host/Room Rankings)
      activeRegistrations += firestore.collection("room_activity_logs")
        .whereEqualTo("isVerified", true)
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "room_activity_logs")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            snaps.documents.forEach { doc ->
              val log = FirestoreMappers.activityLogFromDoc(doc) ?: return@forEach
              database.roomDao().insertActivityLog(log)
            }
          }
        }

      // 11. VIP Memberships (active list + own doc for expiration/revocation sync)
      activeRegistrations += firestore.collection("vip_memberships")
        .whereEqualTo("status", "ACTIVE")
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "vip_memberships")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            snaps.documents.forEach { doc ->
              val vip = FirestoreMappers.vipFromDoc(doc) ?: return@forEach
              database.growthAndBannerDao().upsertUserVip(vip)
            }
          }
        }

      activeRegistrations += firestore.collection("vip_memberships").document(uid)
        .addSnapshotListener { snap, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.GET, "vip_memberships/$uid")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snap == null || !snap.exists()) return@addSnapshotListener
          val vip = FirestoreMappers.vipFromDoc(snap) ?: return@addSnapshotListener
          syncScope.launch {
            database.growthAndBannerDao().upsertUserVip(vip)
          }
        }

      // 12. CP Profiles
      activeRegistrations += firestore.collection("cp_profiles")
        .whereGreaterThanOrEqualTo("totalCpPoints", 0L)
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "cp_profiles")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            snaps.documents.forEach { doc ->
              val cp = FirestoreMappers.cpFromDoc(doc) ?: return@forEach
              database.growthAndBannerDao().upsertCpProfile(cp)
            }
          }
        }

      // 13. Home Banners
      val bannerQuery = if (isOfficial) {
        firestore.collection("home_banners")
      } else {
        firestore.collection("home_banners").whereEqualTo("isEnabled", true)
      }
      activeRegistrations += bannerQuery.addSnapshotListener { snaps, err ->
        if (err != null) {
          handleFirestoreError(err, OperationType.LIST, "home_banners")
          return@addSnapshotListener
        }
        if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
        syncScope.launch {
          val cloudBanners = snaps.documents.mapNotNull { FirestoreMappers.bannerFromDoc(it) }
          val cloudIds = cloudBanners.map { it.id }.toSet()
          cloudBanners.forEach { database.growthAndBannerDao().upsertBanner(it) }
          val localBanners = database.growthAndBannerDao().getAllBanners()
          localBanners.forEach { local ->
            if (local.id !in cloudIds) {
              if (isOfficial) {
                database.growthAndBannerDao().deleteBanner(local.id)
              } else if (local.isEnabled) {
                database.growthAndBannerDao().upsertBanner(local.copy(isEnabled = false))
              }
            }
          }
        }
      }

      // 14. Public Reels / Moments + Own Private Reels
      activeRegistrations += firestore.collection("reels")
        .whereEqualTo("privacy", "PUBLIC")
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "reels")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
          val reels = snaps.documents
            .mapNotNull { FirestoreMappers.reelFromDoc(it) }
            .sortedByDescending { it.createdAt }
          syncScope.launch {
            reels.forEach { database.mediaStoriesDao().upsertReel(it) }
          }
          onReelsSynced(reels)
        }

      activeRegistrations += firestore.collection("reels")
        .whereEqualTo("creatorId", uid)
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "reels(own)")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            snaps.documents.mapNotNull { FirestoreMappers.reelFromDoc(it) }.forEach {
              database.mediaStoriesDao().upsertReel(it)
            }
          }
        }

      // 15. Direct Conversations & Messages
      activeRegistrations += firestore.collection("conversations")
        .whereArrayContains("participantIds", uid)
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "conversations")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            snaps.documents.forEach { doc ->
              val d = doc.data ?: return@forEach
              val participants = (d["participantIds"] as? List<*>)?.mapNotNull { it as? String }.orEmpty()
              val peerId = participants.firstOrNull { it != uid } ?: doc.id
              val senderId = d["senderId"].asStr()
              val peerNameFromDoc = if (senderId == peerId) d["senderName"].asStr("User") else d["receiverName"].asStr("User")
              val peerAvatarFromDoc = if (senderId == peerId) d["senderAvatar"].asStr("") else d["receiverAvatar"].asStr("")
              val peerUser = database.userDao().getUserById(peerId)
              database.messageDao().insertConversation(
                ConversationEntity(
                  id = peerId,
                  peerUserId = peerId,
                  peerLivoId = peerUser?.livoId ?: 0L,
                  peerName = peerUser?.nickname?.ifBlank { peerNameFromDoc } ?: peerNameFromDoc,
                  peerAvatar = peerUser?.avatarUrl?.ifBlank { peerAvatarFromDoc } ?: peerAvatarFromDoc,
                  peerRole = peerUser?.role ?: UserRole.USER,
                  lastMessage = d["lastMessage"].asStr(""),
                  lastTimestamp = d["lastTimestampMillis"].asLong(doc.timestampMillis("updatedAt")),
                  unreadCount = 0
                )
              )
              attachConversationMessagesListener(firestore, doc.id, peerId, uid)
            }
          }
        }

      // 16. Active Agencies & BD Profiles
      activeRegistrations += firestore.collection("agencies")
        .whereEqualTo("status", "ACTIVE")
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "agencies")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            snaps.documents.forEach { doc ->
              val agency = FirestoreMappers.agencyFromDoc(doc) ?: return@forEach
              database.socialDao().insertAgency(agency)
            }
          }
        }

      activeRegistrations += firestore.collection("bd_profiles")
        .whereEqualTo("status", "ACTIVE")
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "bd_profiles")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            snaps.documents.forEach { doc ->
              val d = doc.data ?: return@forEach
              val bdId = d["bdId"].asStr(doc.id)
              val bdUid = d["userId"].asStr()
              if (bdId.isNotBlank() && bdUid.isNotBlank()) {
                database.enterpriseDao().upsertBdProfile(
                  BdProfileEntity(
                    bdId = bdId,
                    userId = bdUid,
                    userLivoId = d["userLivoId"].asLong(0L),
                    name = d["name"].asStr("BD"),
                    panelId = d["panelId"].asStr(),
                    isLeader = d["isLeader"].asBool(false),
                    assignedAdminUserId = d["assignedAdminUserId"].asNullableStr(),
                    departmentId = d["departmentId"].asStr("GLOBAL"),
                    status = d["status"].asStr("ACTIVE")
                  )
                )
              }
            }
          }
        }

      // 17. Enterprise Panels
      if (isOfficial) {
        activeRegistrations += firestore.collection("enterprise_panels")
          .addSnapshotListener { snaps, err ->
            if (err != null) {
              handleFirestoreError(err, OperationType.LIST, "enterprise_panels")
              return@addSnapshotListener
            }
            if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
            syncScope.launch {
              snaps.documents.forEach { doc ->
                FirestoreMappers.panelFromDoc(doc)?.let { database.enterpriseDao().upsertPanel(it) }
              }
            }
          }
      } else {
        activeRegistrations += firestore.collection("enterprise_panels")
          .whereEqualTo("userId", uid)
          .addSnapshotListener { snaps, err ->
            if (err != null) {
              handleFirestoreError(err, OperationType.LIST, "enterprise_panels(userId)")
              return@addSnapshotListener
            }
            if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
            syncScope.launch {
              snaps.documents.forEach { doc ->
                FirestoreMappers.panelFromDoc(doc)?.let { database.enterpriseDao().upsertPanel(it) }
              }
            }
          }
        activeRegistrations += firestore.collection("enterprise_panels")
          .whereEqualTo("parentUserId", uid)
          .addSnapshotListener { snaps, err ->
            if (err != null) {
              handleFirestoreError(err, OperationType.LIST, "enterprise_panels(parentUserId)")
              return@addSnapshotListener
            }
            if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
            syncScope.launch {
              snaps.documents.forEach { doc ->
                FirestoreMappers.panelFromDoc(doc)?.let { database.enterpriseDao().upsertPanel(it) }
              }
            }
          }
      }

      // 17b. Reseller Profiles (Directory & Live Rates)
      activeRegistrations += firestore.collection("reseller_profiles")
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "reseller_profiles")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            snaps.documents.forEach { doc ->
              FirestoreMappers.resellerFromDoc(doc)?.let { database.enterpriseDao().upsertResellerProfile(it) }
            }
          }
        }

      // 18. Payout Requests (Own + Reseller-targeted)
      val payoutQuery = if (isOfficial) {
        firestore.collection("payout_requests")
      } else {
        firestore.collection("payout_requests").whereEqualTo("userId", uid)
      }
      activeRegistrations += payoutQuery.addSnapshotListener { snaps, err ->
        if (err != null) {
          handleFirestoreError(err, OperationType.LIST, "payout_requests")
          return@addSnapshotListener
        }
        if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
        syncScope.launch {
          snaps.documents.forEach { doc ->
            FirestoreMappers.payoutFromDoc(doc)?.let { database.walletDao().insertPayoutRequest(it) }
          }
        }
      }
      if (!isOfficial) {
        activeRegistrations += firestore.collection("payout_requests")
          .whereEqualTo("resellerUserId", uid)
          .addSnapshotListener { snaps, err ->
            if (err != null) {
              handleFirestoreError(err, OperationType.LIST, "payout_requests(reseller)")
              return@addSnapshotListener
            }
            if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
            syncScope.launch {
              snaps.documents.forEach { doc ->
                FirestoreMappers.payoutFromDoc(doc)?.let { database.walletDao().insertPayoutRequest(it) }
              }
            }
          }
      }
      // 19. Stories (Public/Friends active stories + Own stories + Story Config)
      activeRegistrations += firestore.collection("stories")
        .whereEqualTo("isDeleted", false)
        .whereIn("privacy", listOf("PUBLIC", "FRIENDS"))
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "stories")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            snaps.documents.mapNotNull { FirestoreMappers.storyFromDoc(it) }.forEach { story ->
              database.mediaStoriesDao().upsertStory(story.copy(isMine = story.userId == uid))
            }
          }
        }

      activeRegistrations += firestore.collection("stories")
        .whereEqualTo("userId", uid)
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "stories(own)")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            snaps.documents.mapNotNull { FirestoreMappers.storyFromDoc(it) }.forEach { story ->
              if (story.isDeleted) {
                database.mediaStoriesDao().softDeleteStory(story.id)
              } else {
                database.mediaStoriesDao().upsertStory(story.copy(isMine = true))
              }
            }
          }
        }

      activeRegistrations += firestore.collection("story_config").document("current")
        .addSnapshotListener { snap, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.GET, "story_config/current")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snap == null || !snap.exists()) return@addSnapshotListener
          val d = snap.data ?: return@addSnapshotListener
          syncScope.launch {
            database.mediaStoriesDao().upsertStoryConfig(
              StorySystemConfigEntity(
                id = "current",
                isStoriesEnabled = d["isStoriesEnabled"].asBool(true),
                defaultExpiryHours = d["defaultExpiryHours"].asInt(24),
                maxVideoSeconds = d["maxVideoSeconds"].asInt(60),
                maxImageSizeMb = d["maxImageSizeMb"].asInt(10),
                maxVideoSizeMb = d["maxVideoSizeMb"].asInt(12),
                updatedBy = d["updatedBy"].asStr("OFFICIAL"),
                updatedAt = snap.timestampMillis("updatedAt")
              )
            )
          }
        }

      // 20. Dynamic Gift Catalog, Categories, Settings, Permissions & Pending Admin Grants
      val giftsQuery = if (isOfficial) {
        firestore.collection("gifts")
      } else {
        firestore.collection("gifts").whereEqualTo("status", "PUBLISHED")
      }
      activeRegistrations += giftsQuery.addSnapshotListener { snaps, err ->
        if (err != null) {
          handleFirestoreError(err, OperationType.LIST, "gifts")
          return@addSnapshotListener
        }
        if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
        syncScope.launch {
          val cloudGifts = snaps.documents.mapNotNull { FirestoreMappers.dynamicGiftFromDoc(it) }
          if (cloudGifts.isNotEmpty()) {
            database.giftSystemDao().insertGifts(cloudGifts)
            val cloudIds = cloudGifts.map { it.id }.toSet()
            database.giftSystemDao().getAllGifts().forEach { local ->
              val isBundledVideoGift = local.id.startsWith("gift_cp_") || local.id.startsWith("gift_nm_")
              if (local.id !in cloudIds && !isBundledVideoGift && isOfficial) {
                database.giftSystemDao().deleteGift(local.id)
              } else if (local.id !in cloudIds && !isBundledVideoGift && !isOfficial && local.status == "PUBLISHED") {
                database.giftSystemDao().upsertGift(local.copy(status = "DISABLED", isAvailable = false))
              }
            }
          }
        }
      }

      val catQuery = if (isOfficial) {
        firestore.collection("gift_categories")
      } else {
        firestore.collection("gift_categories").whereEqualTo("isEnabled", true)
      }
      activeRegistrations += catQuery.addSnapshotListener { snaps, err ->
        if (err != null) {
          handleFirestoreError(err, OperationType.LIST, "gift_categories")
          return@addSnapshotListener
        }
        if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
        syncScope.launch {
          val cats = snaps.documents.mapNotNull { doc ->
            val d = doc.data ?: return@mapNotNull null
            val name = d["name"].asStr()
            if (name.isBlank()) return@mapNotNull null
            GiftCategoryEntity(
              id = d["id"].asStr(doc.id),
              name = name,
              iconEmoji = d["iconEmoji"].asStr("🎁"),
              sortOrder = d["sortOrder"].asInt(1),
              isEnabled = d["isEnabled"].asBool(true),
              updatedAt = doc.timestampMillis("updatedAt")
            )
          }
          if (cats.isNotEmpty()) database.giftSystemDao().insertCategories(cats)
        }
      }

      activeRegistrations += firestore.collection("gift_settings").document("current")
        .addSnapshotListener { snap, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.GET, "gift_settings/current")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snap == null || !snap.exists()) return@addSnapshotListener
          val d = snap.data ?: return@addSnapshotListener
          syncScope.launch {
            database.giftSystemDao().upsertGiftSettings(
              GiftSystemSettingsEntity(
                id = "current",
                isStoreEnabled = d["isStoreEnabled"].asBool(true),
                isGiftSendingEnabled = d["isGiftSendingEnabled"].asBool(true),
                isGiftAnimationsEnabled = d["isGiftAnimationsEnabled"].asBool(true),
                isFreeGiftDistributionEnabled = d["isFreeGiftDistributionEnabled"].asBool(true),
                globalRoomGiftEnabled = d["globalRoomGiftEnabled"].asBool(true),
                globalChatGiftEnabled = d["globalChatGiftEnabled"].asBool(true),
                globalProfileGiftEnabled = d["globalProfileGiftEnabled"].asBool(true),
                globalMomentsGiftEnabled = d["globalMomentsGiftEnabled"].asBool(true),
                globalLiveGiftEnabled = d["globalLiveGiftEnabled"].asBool(true),
                updatedBy = d["updatedBy"].asStr("OFFICIAL"),
                updatedAt = snap.timestampMillis("updatedAt")
              )
            )
          }
        }

      val giftPermQuery = if (isOfficial) {
        firestore.collection("gift_permissions")
      } else {
        firestore.collection("gift_permissions").whereNotEqualTo("panelType", null)
      }
      activeRegistrations += giftPermQuery.addSnapshotListener { snaps, err ->
        if (err != null) {
          handleFirestoreError(err, OperationType.LIST, "gift_permissions")
          return@addSnapshotListener
        }
        if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
        syncScope.launch {
          val perms = snaps.documents.mapNotNull { doc ->
            val d = doc.data ?: return@mapNotNull null
            val pt = d["panelType"].asStr(doc.id)
            if (pt.isBlank()) return@mapNotNull null
            GiftPanelPermissionEntity(
              panelType = pt,
              canViewAnalytics = d["canViewAnalytics"].asBool(false),
              canCreateGift = d["canCreateGift"].asBool(false),
              canEditPrice = d["canEditPrice"].asBool(false),
              canPublishOrDisable = d["canPublishOrDisable"].asBool(false),
              canDeleteGift = d["canDeleteGift"].asBool(false),
              canManageCategories = d["canManageCategories"].asBool(false),
              canSendFreeGifts = d["canSendFreeGifts"].asBool(false),
              canSendEventGifts = d["canSendEventGifts"].asBool(false),
              canToggleLocations = d["canToggleLocations"].asBool(false),
              maxDailyFreeCoinsLimit = d["maxDailyFreeCoinsLimit"].asLong(0L),
              updatedBy = d["updatedBy"].asStr("OFFICIAL"),
              updatedAt = doc.timestampMillis("updatedAt")
            )
          }
          if (perms.isNotEmpty()) database.giftSystemDao().insertPanelPermissions(perms)
        }
      }

      activeRegistrations += userRef.collection("pending_admin_gifts")
        .whereEqualTo("status", "PENDING")
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "users/$uid/pending_admin_gifts")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            snaps.documents.forEach { doc ->
              val d = doc.data ?: return@forEach
              val giftId = d["giftId"].asStr()
              val giftName = d["giftName"].asStr("Official Gift")
              val qty = d["quantity"].asInt(1).coerceAtLeast(1)
              val reason = d["reason"].asStr("Official Gift Reward")
              if (giftId.isNotBlank()) {
                val invItem = UserInventoryEntity(
                  userId = uid,
                  itemId = "gift_pack_${giftId}_${doc.id.take(6)}",
                  itemName = "$giftName x$qty",
                  itemType = "GIFT_VOUCHER",
                  isEquipped = false
                )
                database.socialDao().insertInventoryItem(invItem)
                writers.syncInventoryItem(invItem)
                runCatching {
                  doc.reference.update(
                    mapOf("status" to "CLAIMED", "claimedAt" to FieldValue.serverTimestamp())
                  ).await()
                }
                val notif = NotificationEntity(
                  userId = uid,
                  title = "🎁 Official Gift Credited",
                  content = "Claimed ${qty}x $giftName in your Backpack ($reason)",
                  type = "GIFT"
                )
                database.socialDao().insertNotification(notif)
              }
            }
          }
        }

      // 21. Room Games Catalog, Settings, Permissions & History
      activeRegistrations += firestore.collection("games")
        .whereGreaterThanOrEqualTo("sortOrder", 0)
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "games")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            val games = snaps.documents.mapNotNull { doc ->
              val d = doc.data ?: return@mapNotNull null
              val gameId = d["gameId"].asStr(doc.id)
              if (gameId.isBlank()) return@mapNotNull null
              RoomGameCatalogEntity(
                gameId = gameId,
                name = d["name"].asStr("Game"),
                description = d["description"].asStr(""),
                category = d["category"].asStr("POPULAR"),
                iconEmoji = d["iconEmoji"].asStr("🎮"),
                minPlayers = d["minPlayers"].asInt(1),
                maxPlayers = d["maxPlayers"].asInt(8),
                isEnabledByOfficial = d["isEnabledByOfficial"].asBool(true),
                isFreePlay = d["isFreePlay"].asBool(true),
                entryCostCoins = d["entryCostCoins"].asLong(0L),
                rewardEnabled = d["rewardEnabled"].asBool(true),
                rewardCoinsPerWin = d["rewardCoinsPerWin"].asLong(200L),
                rewardXpPerPlay = d["rewardXpPerPlay"].asLong(15L),
                dailyPlayLimit = d["dailyPlayLimit"].asInt(50),
                sortOrder = d["sortOrder"].asInt(1),
                updatedAt = doc.timestampMillis("updatedAt"),
                iconUrl = d["iconUrl"].asStr(""),
                bannerUrl = d["bannerUrl"].asStr(""),
                isAvailableInLobby = d["isAvailableInLobby"].asBool(true),
                isAvailableInVoiceRoom = d["isAvailableInVoiceRoom"].asBool(true),
                freeRewardLabel = d["freeRewardLabel"].asStr("")
              )
            }
            if (games.isNotEmpty()) database.roomGamesDao().insertGames(games)
          }
        }

      activeRegistrations += firestore.collection("game_settings").document("current")
        .addSnapshotListener { snap, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.GET, "game_settings/current")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snap == null || !snap.exists()) return@addSnapshotListener
          val d = snap.data ?: return@addSnapshotListener
          syncScope.launch {
            database.roomGamesDao().upsertGameSettings(
              GameSystemSettingsEntity(
                id = "current",
                isGamesMasterEnabled = d["isGamesMasterEnabled"].asBool(true),
                allowRoomOwnersEnableDisable = d["allowRoomOwnersEnableDisable"].asBool(true),
                isRewardsEnabled = d["isRewardsEnabled"].asBool(true),
                maxDailyRewardCoinsPerUser = d["maxDailyRewardCoinsPerUser"].asLong(10_000L),
                maxDailyGamesPerRoom = d["maxDailyGamesPerRoom"].asInt(200),
                updatedBy = d["updatedBy"].asStr("OFFICIAL"),
                updatedAt = snap.timestampMillis("updatedAt")
              )
            )
          }
        }

      val gamePermQuery = if (isOfficial) {
        firestore.collection("game_permissions")
      } else {
        firestore.collection("game_permissions").whereNotEqualTo("panelType", null)
      }
      activeRegistrations += gamePermQuery.addSnapshotListener { snaps, err ->
        if (err != null) {
          handleFirestoreError(err, OperationType.LIST, "game_permissions")
          return@addSnapshotListener
        }
        if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
        syncScope.launch {
          val perms = snaps.documents.mapNotNull { doc ->
            val d = doc.data ?: return@mapNotNull null
            val pt = d["panelType"].asStr(doc.id)
            if (pt.isBlank()) return@mapNotNull null
            GamePanelPermissionEntity(
              panelType = pt,
              canViewGamesAdmin = d["canViewGamesAdmin"].asBool(false),
              canToggleGames = d["canToggleGames"].asBool(false),
              canEditGameConfig = d["canEditGameConfig"].asBool(false),
              canGrantGameRewards = d["canGrantGameRewards"].asBool(false),
              canModerateRoomGames = d["canModerateRoomGames"].asBool(false),
              updatedBy = d["updatedBy"].asStr("OFFICIAL"),
              updatedAt = doc.timestampMillis("updatedAt")
            )
          }
          if (perms.isNotEmpty()) database.roomGamesDao().insertGamePanelPermissions(perms)
        }
      }

      activeRegistrations += firestore.collection("game_history")
        .whereGreaterThanOrEqualTo("timestampMillis", 0L)
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "game_history")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            snaps.documents.forEach { doc ->
              val d = doc.data ?: return@forEach
              database.roomGamesDao().insertHistory(
                GameHistoryEntity(
                  id = doc.id,
                  sessionId = d["sessionId"].asStr(doc.id),
                  roomId = d["roomId"].asStr(),
                  roomTitle = d["roomTitle"].asStr("Room"),
                  gameId = d["gameId"].asStr(),
                  gameName = d["gameName"].asStr("Game"),
                  participantIdsCsv = d["participantIdsCsv"].asStr(),
                  winnerId = d["winnerId"].asStr(),
                  winnerName = d["winnerName"].asStr("Winner"),
                  rewardCoinsAwarded = d["rewardCoinsAwarded"].asLong(0L),
                  summaryText = d["summaryText"].asStr(),
                  timestamp = d["timestampMillis"].asLong(doc.timestampMillis("createdAt"))
                )
              )
            }
          }
        }

      // 22. CP System Config & Own User CP Subcollection
      activeRegistrations += firestore.collection("cpConfiguration").document("current")
        .addSnapshotListener { snap, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.GET, "cpConfiguration/current")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snap == null || !snap.exists()) return@addSnapshotListener
          val d = snap.data ?: return@addSnapshotListener
          syncScope.launch {
            database.growthAndBannerDao().upsertCpSystemConfig(
              CpSystemConfigEntity(
                id = "current",
                isCpEnabled = d["isCpEnabled"].asBool(true),
                maximumLevel = d["maximumLevel"].asInt(10).coerceIn(1, 10),
                coinsPerCpPoint = d["coinsPerCpPoint"].asLong(1L).coerceAtLeast(1L),
                luckyGiftCpMultiplier = d["luckyGiftCpMultiplier"].asDouble(1.0),
                countSelfGifts = d["countSelfGifts"].asBool(true),
                reverseCpOnRefund = d["reverseCpOnRefund"].asBool(true),
                level10FrameEnabled = d["level10FrameEnabled"].asBool(true),
                level10EntranceEffectEnabled = d["level10EntranceEffectEnabled"].asBool(true),
                level10BenefitsSummary = d["level10BenefitsSummary"].asStr("Supreme Monarch Frame + Room Entrance Effect + Top Charm Crest"),
                updatedBy = d["updatedBy"].asStr("OFFICIAL"),
                updatedAt = snap.timestampMillis("updatedAt")
              )
            )
          }
        }

      activeRegistrations += userRef.collection("cp").document("profile")
        .addSnapshotListener { snap, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.GET, "users/$uid/cp/profile")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snap == null || !snap.exists()) return@addSnapshotListener
          val cp = FirestoreMappers.cpFromDoc(snap) ?: return@addSnapshotListener
          syncScope.launch { database.growthAndBannerDao().upsertCpProfile(cp) }
        }

      activeRegistrations += userRef.collection("cp_history")
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "users/$uid/cp_history")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            snaps.documents.forEach { doc ->
              val d = doc.data ?: return@forEach
              database.growthAndBannerDao().insertCpHistory(
                CpHistoryEntity(
                  id = doc.id,
                  receiverUserId = d["receiverUserId"].asStr(uid),
                  receiverLivoId = d["receiverLivoId"].asLong(0L),
                  senderUserId = d["senderUserId"].asStr(),
                  senderName = d["senderName"].asStr("Sender"),
                  giftTransactionId = d["giftTransactionId"].asStr(doc.id),
                  giftId = d["giftId"].asStr(),
                  giftName = d["giftName"].asStr("Gift"),
                  giftCoinValue = d["giftCoinValue"].asLong(0L),
                  cpEarned = d["cpEarned"].asLong(0L),
                  levelBefore = d["levelBefore"].asInt(1),
                  levelAfter = d["levelAfter"].asInt(1),
                  sourceType = d["sourceType"].asStr("GIFT"),
                  timestamp = doc.timestampMillis("createdAt")
                )
              )
            }
          }
        }
    }
  }

  suspend fun fetchReelCommentsFromCloud(reelId: String) = withContext(Dispatchers.IO) {
    val firestore = firestoreOrNull() ?: return@withContext
    FirestoreAuthManager.currentFirebaseUserOrNull(context)?.uid ?: return@withContext
    try {
      val snaps = firestore.collection("reels").document(reelId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128))
        .collection("comments")
        .whereEqualTo("reelId", reelId)
        .get()
        .await()
      snaps.documents.forEach { doc ->
        val d = doc.data ?: return@forEach
        database.mediaStoriesDao().insertReelComment(
          ReelCommentEntity(
            id = doc.id,
            reelId = d["reelId"].asStr(reelId),
            userId = d["userId"].asStr(),
            userName = d["userName"].asStr("User"),
            userAvatar = d["userAvatar"].asStr(""),
            content = d["content"].asStr(""),
            parentCommentId = d["parentCommentId"].asStr(""),
            replyToUserId = d["replyToUserId"].asStr(""),
            replyToUserName = d["replyToUserName"].asStr(""),
            replyCount = d["replyCount"].asInt(0),
            likesCount = d["likesCount"].asInt(0),
            timestamp = doc.timestampMillis("createdAt")
          )
        )
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.LIST, "reels/$reelId/comments")
    }
  }

  suspend fun fetchStoryInteractionsFromCloud(storyId: String) = withContext(Dispatchers.IO) {
    val firestore = firestoreOrNull() ?: return@withContext
    FirestoreAuthManager.currentFirebaseUserOrNull(context)?.uid ?: return@withContext
    try {
      val snaps = firestore.collection("stories").document(storyId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128))
        .collection("interactions")
        .whereEqualTo("storyId", storyId)
        .get()
        .await()
      snaps.documents.forEach { doc ->
        val d = doc.data ?: return@forEach
        database.mediaStoriesDao().insertStoryInteraction(
          StoryInteractionEntity(
            id = doc.id,
            storyId = d["storyId"].asStr(storyId),
            storyOwnerId = d["storyOwnerId"].asStr(),
            actorId = d["actorId"].asStr(),
            actorName = d["actorName"].asStr("User"),
            actorAvatar = d["actorAvatar"].asStr(""),
            interactionType = d["interactionType"].asStr("VIEW"),
            payload = d["payload"].asStr(""),
            createdAt = doc.timestampMillis("createdAt")
          )
        )
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.LIST, "stories/$storyId/interactions")
    }
  }

  private fun attachConversationMessagesListener(
    firestore: FirebaseFirestore,
    convDocId: String,
    peerId: String,
    uid: String
  ) {
    synchronized(listenerLock) {
      if (activeSyncUid != uid) return
      if (conversationMessageRegistrations.containsKey(convDocId)) return
      val reg = firestore.collection("conversations").document(convDocId)
        .collection("messages")
        .whereArrayContains("participantIds", uid)
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "conversations/$convDocId/messages")
            return@addSnapshotListener
          }
          if (activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            snaps.documents.forEach { doc ->
              val d = doc.data ?: return@forEach
              database.messageDao().insertPrivateMessage(
                PrivateMessageEntity(
                  id = doc.id,
                  conversationId = peerId,
                  senderId = d["senderId"].asStr(),
                  receiverId = d["receiverId"].asStr(),
                  content = d["content"].asStr(""),
                  isRead = d["isRead"].asBool(false),
                  timestamp = doc.timestampMillis("createdAt"),
                  mediaType = d["mediaType"].asStr("TEXT"),
                  mediaData = d["mediaData"].asStr(""),
                  durationSec = d["durationSec"].asInt(0)
                )
              )
            }
          }
        }
      conversationMessageRegistrations[convDocId] = reg
    }
  }

  private suspend fun claimIncomingGiftIfUnclaimed(
    firestore: FirebaseFirestore,
    uid: String,
    tx: GiftTransactionEntity
  ) {
    val claimId = tx.transactionId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128).ifBlank { tx.id }
    val claimRef = firestore.collection("users").document(uid)
      .collection("claimed_gifts").document(claimId)
    try {
      val claimSnap = claimRef.get().await()
      if (claimSnap.exists()) return

      claimRef.set(
        mapOf(
          "userId" to uid,
          "transactionId" to tx.transactionId.take(128),
          "claimedAt" to FieldValue.serverTimestamp()
        )
      ).await()

      if (tx.diamondReward > 0L) {
        val wallet = database.walletDao().getWallet(uid) ?: CoinWalletEntity(userId = uid)
        val newDiamondBalance = wallet.diamondBalance + tx.diamondReward
        val updatedWallet = wallet.copy(
          diamondBalance = newDiamondBalance,
          updatedAt = System.currentTimeMillis()
        )
        database.walletDao().insertOrUpdateWallet(updatedWallet)
        writers.syncWallet(updatedWallet)

        val diaTx = DiamondTransactionEntity(
          transactionId = "TX-DIA-${claimId.take(40)}",
          userId = uid,
          amount = tx.diamondReward,
          balanceBefore = wallet.diamondBalance,
          balanceAfter = newDiamondBalance,
          type = "GIFT_REWARD",
          referenceId = tx.giftId,
          description = "Received ${tx.count}x ${tx.giftName} from ${tx.senderName}"
        )
        database.walletDao().insertDiamondTransaction(diaTx)
        writers.syncDiamondTransaction(diaTx)
      }

      onIncomingGiftClaimed(tx)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, claimRef.path)
    }
  }

  fun startRoomDetailSync(roomId: String) {
    val firestore = firestoreOrNull() ?: return
    val uid = authenticatedUidOrNull() ?: return
    synchronized(listenerLock) {
      if (activeRoomSyncId == roomId && roomDetailRegistrations.isNotEmpty()) return
      detachRoomDetailListenersLocked()
      activeRoomSyncId = roomId
      val roomRef = firestore.collection("rooms").document(roomId)

      // 1. Room metadata
      roomDetailRegistrations += roomRef.addSnapshotListener { snap, err ->
        if (err != null) {
          handleFirestoreError(err, OperationType.GET, roomRef.path)
          return@addSnapshotListener
        }
        if (activeRoomSyncId != roomId || activeSyncUid != uid || snap == null) return@addSnapshotListener
        if (!snap.exists()) {
          syncScope.launch {
            val existing = database.roomDao().getRoomById(roomId)
            database.roomDao().closeRoom(roomId)
            if (existing != null) {
              onActiveRoomSynced(existing.copy(isActive = false, status = "CLOSED"))
            }
          }
          return@addSnapshotListener
        }
        val room = FirestoreMappers.roomFromDoc(snap) ?: return@addSnapshotListener
        syncScope.launch {
          database.roomDao().insertRoom(room)
          onActiveRoomSynced(room)
        }
      }

      // 2. Seats
      roomDetailRegistrations += roomRef.collection("seats")
        .whereEqualTo("roomId", roomId)
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "${roomRef.path}/seats")
            return@addSnapshotListener
          }
          if (activeRoomSyncId != roomId || activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            val cloudSeats = snaps.documents.mapNotNull { FirestoreMappers.seatFromDoc(it) }
            if (cloudSeats.isNotEmpty()) {
              database.roomDao().insertSeats(cloudSeats)
              val maxIdx = cloudSeats.maxOfOrNull { it.seatIndex } ?: 7
              database.roomAdvancedDao().deleteSeatsFromIndex(roomId, maxIdx + 1)
            }
          }
        }

      // 3. Connected Participants
      roomDetailRegistrations += roomRef.collection("participants")
        .whereEqualTo("roomId", roomId)
        .whereEqualTo("isConnected", true)
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "${roomRef.path}/participants")
            return@addSnapshotListener
          }
          if (activeRoomSyncId != roomId || activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            val cloudParticipants = snaps.documents.mapNotNull { FirestoreMappers.participantFromDoc(it) }
            val cloudUserIds = cloudParticipants.map { it.userId }.toSet()
            cloudParticipants.forEach { database.roomDao().upsertParticipant(it) }
            val localParticipants = database.roomDao().observeConnectedParticipants(roomId).firstOrNull().orEmpty()
            localParticipants.forEach { local ->
              if (local.userId !in cloudUserIds) {
                database.roomDao().removeParticipant(roomId, local.userId)
                onParticipantLeftRoom(roomId, local.userId)
              }
            }
          }
        }

      // 4. Room Messages + Clear State Sync
      val clearedAtTracker = java.util.concurrent.atomic.AtomicLong(0L)
      roomDetailRegistrations += roomRef.collection("messages_meta").document("clear_state")
        .addSnapshotListener { snap, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.GET, "${roomRef.path}/messages_meta/clear_state")
            return@addSnapshotListener
          }
          if (activeRoomSyncId != roomId || activeSyncUid != uid || snap == null || !snap.exists()) return@addSnapshotListener
          val clearedAt = snap.data?.get("clearedAtMillis").asLong(0L)
          if (clearedAt > clearedAtTracker.get()) {
            clearedAtTracker.set(clearedAt)
            syncScope.launch { database.roomDao().clearAllRoomMessages(roomId) }
          }
        }

      roomDetailRegistrations += roomRef.collection("messages")
        .whereEqualTo("roomId", roomId)
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "${roomRef.path}/messages")
            return@addSnapshotListener
          }
          if (activeRoomSyncId != roomId || activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            val minClearedAt = clearedAtTracker.get()
            snaps.documentChanges.forEach { change ->
              if (change.type == com.google.firebase.firestore.DocumentChange.Type.REMOVED) {
                database.roomAdvancedDao().softDeleteMessage(change.document.id)
              }
            }
            snaps.documents.forEach { doc ->
              FirestoreMappers.roomMessageFromDoc(doc)?.let { msg ->
                if (minClearedAt <= 0L || msg.timestamp > minClearedAt) {
                  database.roomDao().insertRoomMessage(msg)
                }
              }
            }
          }
        }

      // 4b. Room Staff Roles & Permissions
      roomDetailRegistrations += roomRef.collection("role_permissions")
        .whereEqualTo("roomId", roomId)
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "${roomRef.path}/role_permissions")
            return@addSnapshotListener
          }
          if (activeRoomSyncId != roomId || activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            val cloudIds = mutableSetOf<String>()
            snaps.documents.forEach { doc ->
              val d = doc.data ?: return@forEach
              val targetUid = d["userId"].asStr(doc.id)
              if (targetUid.isBlank()) return@forEach
              cloudIds += targetUid
              database.roomAdvancedDao().upsertMemberPermission(
                RoomMemberPermissionEntity(
                  roomId = d["roomId"].asStr(roomId),
                  userId = targetUid,
                  userLivoId = d["userLivoId"].asLong(0L),
                  userName = d["userName"].asStr(""),
                  userAvatar = d["userAvatar"].asStr(""),
                  roomRole = d["roomRole"].asStr(RoomRoleType.MODERATOR.name),
                  permissionsCsv = d["permissionsCsv"].asStr(""),
                  assignedById = d["assignedById"].asStr(""),
                  assignedAt = d["assignedAt"].asLong(System.currentTimeMillis())
                )
              )
            }
            val localPerms = database.roomAdvancedDao().getRoomMemberPermissions(roomId)
            localPerms.forEach { lp ->
              if (lp.userId !in cloudIds) {
                database.roomAdvancedDao().deleteMemberPermission(roomId, lp.userId)
              }
            }
          }
        }

      // 5. Room Game Sessions
      roomDetailRegistrations += roomRef.collection("game_sessions")
        .whereEqualTo("roomId", roomId)
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "${roomRef.path}/game_sessions")
            return@addSnapshotListener
          }
          if (activeRoomSyncId != roomId || activeSyncUid != uid || snaps == null) return@addSnapshotListener
          syncScope.launch {
            snaps.documents.forEach { doc ->
              FirestoreMappers.gameSessionFromDoc(doc)?.let { database.roomGamesDao().upsertSession(it) }
            }
          }
        }

      // 6. Synchronized Room Gift Animation Events (ignore stale backlog > 15s on join)
      val joinWindowStart = System.currentTimeMillis() - 15_000L
      roomDetailRegistrations += roomRef.collection("gift_events")
        .whereEqualTo("roomId", roomId)
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "${roomRef.path}/gift_events")
            return@addSnapshotListener
          }
          if (activeRoomSyncId != roomId || activeSyncUid != uid || snaps == null) return@addSnapshotListener
          snaps.documentChanges.forEach { change ->
            if (change.type == com.google.firebase.firestore.DocumentChange.Type.ADDED) {
              val ev = FirestoreMappers.roomGiftEventFromDoc(change.document) ?: return@forEach
              if (ev.timestamp >= joinWindowStart) {
                onRoomGiftEventReceived(ev)
              }
            }
          }
        }

      // 7. Synchronized Room Music Player State
      attachRoomMusicListenerLocked(roomRef, roomId)

      // 8. Synchronized Room Emoji Reaction Events
      roomDetailRegistrations += roomRef.collection("emoji_events")
        .whereEqualTo("roomId", roomId)
        .addSnapshotListener { snaps, err ->
          if (err != null) {
            handleFirestoreError(err, OperationType.LIST, "${roomRef.path}/emoji_events")
            return@addSnapshotListener
          }
          if (activeRoomSyncId != roomId || activeSyncUid != uid || snaps == null) return@addSnapshotListener
          val nowMs = System.currentTimeMillis()
          snaps.documentChanges.forEach { change ->
            if (change.type == com.google.firebase.firestore.DocumentChange.Type.ADDED) {
              val ev = FirestoreMappers.roomEmojiEventFromDoc(change.document) ?: return@forEach
              val isRecentEnough = ev.timestamp >= joinWindowStart || (nowMs - ev.timestamp) <= (ev.durationMs + 8_000L)
              if (ev.eventStatus == "ACTIVE" && isRecentEnough) {
                onRoomEmojiEventReceived(ev)
              }
            }
          }
        }

      // 9. Synchronized Room Entry Banner & Video Events
      attachRoomEntryListener(roomRef, roomId, joinWindowStart) { ev ->
        onRoomEntryEventReceived(ev)
      }
    }
  }

  suspend fun fetchRoomSnapshotFromCloud(
    roomId: String,
    timeoutMs: Long = 10_000L
  ): Result<RoomEntity> = withContext(Dispatchers.IO) {
    val cleanId = roomId.trim()
    if (cleanId.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("Invalid room ID."))
    }
    val firestore = firestoreOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Unable to reach server. Please check your connection and try again."))
    val roomRef = firestore.collection("rooms").document(cleanId)
    try {
      val snap = withTimeout(timeoutMs) {
        roomRef.get().await()
      }
      if (!snap.exists()) {
        database.roomDao().closeRoom(cleanId)
        return@withContext Result.failure(NoSuchElementException("This room does not exist or has been deleted."))
      }
      val room = FirestoreMappers.roomFromDoc(snap)
        ?: return@withContext Result.failure(IllegalStateException("Room data is unavailable or corrupted."))
      database.roomDao().insertRoom(room)
      if (activeRoomSyncId == cleanId) {
        onActiveRoomSynced(room)
      }
      if (!room.isActive || room.status != "ACTIVE") {
        return@withContext Result.failure(IllegalStateException("This room has been closed."))
      }
      // Best-effort preload of owner profile, seats, and participants so room UI opens populated
      runCatching {
        if (room.ownerId.isNotBlank() && database.userDao().getUserById(room.ownerId) == null) {
          val ownerDoc = withTimeout(5_000L) {
            firestore.collection("public_profiles").document(room.ownerId).get().await()
          }
          FirestoreMappers.userFromDoc(ownerDoc)?.let { owner ->
            database.userDao().insertUser(owner)
          }
        }
      }
      runCatching {
        val seatSnaps = withTimeout(5_000L) {
          roomRef.collection("seats").whereEqualTo("roomId", cleanId).get().await()
        }
        val cloudSeats = seatSnaps.documents.mapNotNull { FirestoreMappers.seatFromDoc(it) }
        if (cloudSeats.isNotEmpty()) {
          database.roomDao().insertSeats(cloudSeats)
        }
      }
      runCatching {
        val partSnaps = withTimeout(5_000L) {
          roomRef.collection("participants")
            .whereEqualTo("roomId", cleanId)
            .whereEqualTo("isConnected", true)
            .get()
            .await()
        }
        val cloudParts = partSnaps.documents.mapNotNull { FirestoreMappers.participantFromDoc(it) }
        cloudParts.forEach { database.roomDao().upsertParticipant(it) }
      }
      Result.success(room)
    } catch (e: CancellationException) {
      if (e is TimeoutCancellationException) {
        Result.failure(IllegalStateException("Connection timed out while opening the room. Please try again."))
      } else {
        throw e
      }
    } catch (e: com.google.firebase.firestore.FirebaseFirestoreException) {
      val msg = when (e.code) {
        com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED ->
          "You don't have permission to open this room. Please sign in and try again."
        com.google.firebase.firestore.FirebaseFirestoreException.Code.NOT_FOUND ->
          "This room does not exist or has been deleted."
        com.google.firebase.firestore.FirebaseFirestoreException.Code.UNAVAILABLE,
        com.google.firebase.firestore.FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
          "Network unavailable. Please check your connection and try again."
        else -> e.message?.takeIf { it.isNotBlank() } ?: "Unable to open this room."
      }
      Log.w(TAG, "fetchRoomSnapshotFromCloud($cleanId) failed: ${e.code} ${e.message}")
      Result.failure(IllegalStateException(msg, e))
    } catch (e: Exception) {
      Log.w(TAG, "fetchRoomSnapshotFromCloud($cleanId) error: ${e.message}")
      Result.failure(IllegalStateException(e.message ?: "Unable to open this room.", e))
    }
  }

  suspend fun refreshActiveRoomsFromCloud(): Boolean = withContext(Dispatchers.IO) {
    val firestore = firestoreOrNull() ?: return@withContext false
    val snaps = try {
      firestore.collection("rooms")
        .whereEqualTo("status", "ACTIVE")
        .get()
        .await()
    } catch (e: Exception) {
      Log.w(TAG, "refreshActiveRoomsFromCloud error: ${e.message}")
      return@withContext false
    }
    val cloudRooms = snaps.documents.mapNotNull { FirestoreMappers.roomFromDoc(it) }
    val cloudIds = cloudRooms.map { it.id }.toSet()
    cloudRooms.forEach { room ->
      database.roomDao().insertRoom(room)
      if (activeRoomSyncId == room.id) {
        onActiveRoomSynced(room)
      }
    }
    val localActive = database.roomDao().getActiveRoomsSnapshot()
    localActive.forEach { localRoom ->
      if (localRoom.id !in cloudIds) {
        database.roomDao().closeRoom(localRoom.id)
      }
    }
    true
  }

  fun stopRoomDetailSync() {
    synchronized(listenerLock) {
      detachRoomDetailListenersLocked()
    }
  }

  fun stopCloudSync() {
    synchronized(listenerLock) {
      detachRoomDetailListenersLocked()
      detachGlobalListenersLocked()
    }
  }

  private fun detachRoomDetailListenersLocked() {
    activeRoomSyncId = null
    roomDetailRegistrations.forEach { runCatching { it.remove() } }
    roomDetailRegistrations.clear()
  }

  private fun detachGlobalListenersLocked() {
    activeSyncUid = null
    activeRegistrations.forEach { runCatching { it.remove() } }
    activeRegistrations.clear()
    conversationMessageRegistrations.values.forEach { runCatching { it.remove() } }
    conversationMessageRegistrations.clear()
  }

  suspend fun queryUserByLivoIdFromCloud(livoId: Long): UserEntity? = withContext(Dispatchers.IO) {
    val firestore = firestoreOrNull() ?: return@withContext null
    return@withContext try {
      val snaps = firestore.collection("public_profiles")
        .whereEqualTo("livoId", livoId)
        .limit(1)
        .get()
        .await()
      val doc = snaps.documents.firstOrNull() ?: return@withContext null
      val parsed = FirestoreMappers.userFromDoc(doc) ?: return@withContext null
      val existing = database.userDao().getUserById(parsed.id)
      val merged = if (existing != null) {
        existing.copy(
          livoId = parsed.livoId,
          nickname = parsed.nickname,
          avatarUrl = parsed.avatarUrl,
          countryCode = parsed.countryCode,
          countryName = parsed.countryName,
          countryFlag = parsed.countryFlag,
          regionCode = parsed.regionCode.ifBlank { existing.regionCode },
          regionName = parsed.regionName.ifBlank { existing.regionName },
          regionLocked = parsed.regionLocked || existing.regionLocked,
          regionLockedAt = if (parsed.regionLockedAt > 0L) parsed.regionLockedAt else existing.regionLockedAt,
          regionUpdatedBy = parsed.regionUpdatedBy.ifBlank { existing.regionUpdatedBy },
          regionUpdatedAt = maxOf(parsed.regionUpdatedAt, existing.regionUpdatedAt),
          equippedFrameId = parsed.equippedFrameId,
          equippedEntryEffectId = parsed.equippedEntryEffectId,
          level = parsed.level
        )
      } else parsed
      database.userDao().insertUser(merged)
      merged
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(TAG, "queryUserByLivoIdFromCloud($livoId) failed: ${e.message}")
      null
    }
  }

  internal val upgradeContext: Context get() = context
  internal val upgradeDatabase: LivoDatabase get() = database
  internal val upgradeSyncScope: CoroutineScope get() = syncScope
  internal fun addUpgradeRegistration(reg: ListenerRegistration) {
    synchronized(listenerLock) {
      activeRegistrations += reg
    }
  }
  internal fun addRoomDetailRegistration(reg: ListenerRegistration) {
    synchronized(listenerLock) {
      roomDetailRegistrations += reg
    }
  }
}
