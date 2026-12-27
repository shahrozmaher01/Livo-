package com.example.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.example.R
import com.example.data.remote.cloud.FirestoreAuthManager
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

data class CuteIdFrameOwnershipState(
  val userId: String,
  val owned: Boolean = false,
  val equipped: Boolean = false,
  val frameId: String = ""
) {
  /** Cute ID Frame is rendered ONLY when this specific user both owns and equipped it. */
  val shouldDisplayCuteFrame: Boolean get() = owned && equipped
}

/**
 * Strict per-user Cute ID Frame ownership & equipped state backed by Firestore (`users/{uid}`).
 * Guarantees zero leakage between users — users who never purchased/received/equipped a Cute ID
 * frame always see only their plain normal ID.
 */
object CuteIdFrameOwnershipStore {
  private const val PREFS_NAME = "livo_cute_id_frame_ownership"
  private val lock = Any()
  private val listeners = mutableMapOf<String, Pair<Int, ListenerRegistration>>()
  private val stateMap = MutableStateFlow<Map<String, CuteIdFrameOwnershipState>>(emptyMap())
  val states: StateFlow<Map<String, CuteIdFrameOwnershipState>> = stateMap.asStateFlow()

  private fun prefs(context: Context): SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private fun firestoreOrNull(context: Context): FirebaseFirestore? {
    if (!FirestoreAuthManager.isFirebaseInitialized(context)) return null
    val dbId = runCatching { context.getString(R.string.firestore_database_id).trim() }.getOrDefault("")
    val projId = runCatching { FirebaseApp.getInstance().options.projectId.orEmpty() }.getOrDefault("")
    val useDefault = dbId.isBlank() ||
      dbId.equals("(default)", ignoreCase = true) ||
      (projId == "livo-d83b1" && dbId.startsWith("ai-studio-"))
    return runCatching {
      if (useDefault) FirebaseFirestore.getInstance() else FirebaseFirestore.getInstance(dbId)
    }.getOrNull()
  }

  private fun loadLocal(context: Context, userId: String): CuteIdFrameOwnershipState {
    val p = prefs(context)
    return CuteIdFrameOwnershipState(
      userId = userId,
      owned = p.getBoolean("owned_$userId", false),
      equipped = p.getBoolean("equipped_$userId", false),
      frameId = p.getString("frameId_$userId", "").orEmpty()
    )
  }

  private fun saveLocal(context: Context, state: CuteIdFrameOwnershipState) {
    prefs(context).edit()
      .putBoolean("owned_${state.userId}", state.owned)
      .putBoolean("equipped_${state.userId}", state.equipped)
      .putString("frameId_${state.userId}", state.frameId)
      .apply()
  }

  fun retainListener(context: Context, userId: String) {
    if (userId.isBlank()) return
    val appCtx = context.applicationContext ?: context
    synchronized(lock) {
      val current = stateMap.value
      if (userId !in current) {
        stateMap.value = current + (userId to loadLocal(appCtx, userId))
      }
      val existing = listeners[userId]
      if (existing != null) {
        listeners[userId] = existing.first + 1 to existing.second
        return
      }
      val db = firestoreOrNull(appCtx) ?: return
      val reg = runCatching {
        db.collection("users").document(userId).addSnapshotListener { snap, err ->
          if (err != null || snap == null || !snap.exists()) return@addSnapshotListener
          val owned = snap.getBoolean("cuteIdFrameOwned") ?: false
          val equipped = snap.getBoolean("cuteIdFrameEquipped") ?: false
          val frameId = snap.getString("cuteIdFrameId").orEmpty()
          val fresh = CuteIdFrameOwnershipState(userId, owned, equipped, frameId)
          saveLocal(appCtx, fresh)
          stateMap.value = stateMap.value + (userId to fresh)
        }
      }.getOrNull() ?: return
      listeners[userId] = 1 to reg
    }
  }

  fun releaseListener(userId: String) {
    if (userId.isBlank()) return
    synchronized(lock) {
      val existing = listeners[userId] ?: return
      val nextCount = existing.first - 1
      if (nextCount <= 0) {
        runCatching { existing.second.remove() }
        listeners.remove(userId)
      } else {
        listeners[userId] = nextCount to existing.second
      }
    }
  }

  fun currentState(context: Context, userId: String): CuteIdFrameOwnershipState {
    if (userId.isBlank()) return CuteIdFrameOwnershipState(userId = "")
    return stateMap.value[userId] ?: loadLocal(context, userId)
  }

  suspend fun grantOwnership(context: Context, userId: String, frameId: String, autoEquip: Boolean = false) {
    if (userId.isBlank()) return
    val next = CuteIdFrameOwnershipState(userId, owned = true, equipped = autoEquip, frameId = frameId)
    saveLocal(context, next)
    stateMap.value = stateMap.value + (userId to next)
    firestoreOrNull(context)?.collection("users")?.document(userId)?.set(
      mapOf(
        "cuteIdFrameOwned" to true,
        "cuteIdFrameEquipped" to autoEquip,
        "cuteIdFrameId" to frameId
      ),
      SetOptions.merge()
    )?.await()
  }

  suspend fun setEquipped(context: Context, userId: String, equipped: Boolean) {
    if (userId.isBlank()) return
    val curr = currentState(context, userId)
    if (!curr.owned && equipped) return
    val next = curr.copy(equipped = equipped)
    saveLocal(context, next)
    stateMap.value = stateMap.value + (userId to next)
    firestoreOrNull(context)?.collection("users")?.document(userId)?.set(
      mapOf("cuteIdFrameEquipped" to equipped),
      SetOptions.merge()
    )?.await()
  }
}
