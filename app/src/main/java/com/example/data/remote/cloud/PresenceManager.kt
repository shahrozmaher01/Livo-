package com.example.data.remote.cloud

import android.content.Context
import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.example.data.audio.VoiceRoomForegroundService
import com.google.firebase.FirebaseApp
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Manages app foreground/background lifecycle (`ProcessLifecycleOwner`) and real-time
 * presence without disconnecting active voice rooms or occupying seats when the app
 * is minimized or switched to background.
 */
class PresenceManager(
  private val context: Context,
  private val firestoreProvider: () -> FirebaseFirestore?,
  private val authUidProvider: () -> String?,
  private val getCurrentRoomInfo: () -> Pair<String, Long>?,
  private val getCurrentRoomId: () -> String?
) : DefaultLifecycleObserver {

  companion object {
    private const val TAG = "LivoPresence"
  }

  private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
  private val _isAppInForeground = MutableStateFlow(true)
  val isAppInForeground: StateFlow<Boolean> = _isAppInForeground.asStateFlow()

  @Volatile
  private var isRegistered = false

  @Volatile
  private var rtdbListener: ValueEventListener? = null

  fun register() {
    if (isRegistered) return
    isRegistered = true
    runCatching {
      ProcessLifecycleOwner.get().lifecycle.addObserver(this)
    }.onFailure {
      Log.w(TAG, "ProcessLifecycleOwner attach deferred: ${it.message}")
    }
  }

  fun unregister() {
    if (!isRegistered) return
    isRegistered = false
    runCatching {
      ProcessLifecycleOwner.get().lifecycle.removeObserver(this)
    }
    val rtdb = safeRtdbInstance()
    rtdbListener?.let { listener ->
      runCatching { rtdb?.getReference(".info/connected")?.removeEventListener(listener) }
    }
    rtdbListener = null
    scope.cancel()
  }

  override fun onStart(owner: LifecycleOwner) {
    _isAppInForeground.value = true
    setOnlineStatus(isOnline = true, activeRoomId = getCurrentRoomId())
  }

  override fun onStop(owner: LifecycleOwner) {
    _isAppInForeground.value = false
    // Backgrounding or minimizing MUST keep active voice room, seat occupation,
    // mic/speaker stream, and foreground service alive! Only update presence state.
    val roomInfo = getCurrentRoomInfo()
    if (roomInfo != null) {
      VoiceRoomForegroundService.startOrUpdate(context, roomInfo.first, roomInfo.second)
      setOnlineStatus(isOnline = true, activeRoomId = getCurrentRoomId())
    } else {
      setOnlineStatus(isOnline = true, activeRoomId = null)
    }
  }

  fun onUserSignedIn(uid: String) {
    if (uid.isBlank()) return
    setOnlineStatus(isOnline = true, activeRoomId = getCurrentRoomId(), overrideUid = uid)
    attachSafeRtdbDisconnectHook(uid)
  }

  fun onUserExplicitSignOut(uid: String?) {
    val cleanUid = uid?.takeIf { it.isNotBlank() } ?: return
    detachSafeRtdbHook(cleanUid)
    setOnlineStatus(isOnline = false, activeRoomId = null, overrideUid = cleanUid)
  }

  fun onRoomStateChanged(roomId: String?) {
    setOnlineStatus(isOnline = true, activeRoomId = roomId)
  }

  private fun setOnlineStatus(
    isOnline: Boolean,
    activeRoomId: String?,
    overrideUid: String? = null
  ) {
    val uid = overrideUid ?: authUidProvider() ?: return
    val firestore = firestoreProvider() ?: return
    scope.launch {
      val now = System.currentTimeMillis()
      val updates = mutableMapOf<String, Any>(
        "isOnline" to isOnline,
        "updatedAt" to FieldValue.serverTimestamp()
      )
      runCatching {
        firestore.collection("users").document(uid).update(updates)
      }
      runCatching {
        firestore.collection("public_profiles").document(uid).update(updates)
      }
      // Also push lightweight RTDB status if firebase_url is configured
      safeRtdbInstance()?.let { rtdb ->
        runCatching {
          val ref = rtdb.getReference("presence").child(uid)
          val payload = mutableMapOf<String, Any>(
            "online" to isOnline,
            "lastSeen" to now,
            "foreground" to _isAppInForeground.value
          )
          if (!activeRoomId.isNullOrBlank()) {
            payload["activeRoomId"] = activeRoomId
          }
          ref.updateChildren(payload)
        }
      }
    }
  }

  private fun safeRtdbInstance(): FirebaseDatabase? {
    return try {
      val app = FirebaseApp.getInstance()
      val dbUrl = app.options.databaseUrl
      if (dbUrl.isNullOrBlank()) {
        // Realtime Database URL not configured in google-services.json; Firestore heartbeats stay active.
        null
      } else {
        FirebaseDatabase.getInstance(app, dbUrl)
      }
    } catch (_: Exception) {
      null
    }
  }

  private fun attachSafeRtdbDisconnectHook(uid: String) {
    val rtdb = safeRtdbInstance() ?: return
    runCatching {
      val connectedRef = rtdb.getReference(".info/connected")
      val userStatusRef = rtdb.getReference("presence").child(uid)
      val listener = object : ValueEventListener {
        override fun onDataChange(snapshot: DataSnapshot) {
          val connected = snapshot.getValue(Boolean::class.java) ?: false
          if (connected) {
            userStatusRef.onDisconnect().updateChildren(
              mapOf(
                "online" to false,
                "lastSeen" to System.currentTimeMillis()
              )
            )
            userStatusRef.updateChildren(
              mapOf(
                "online" to true,
                "lastSeen" to System.currentTimeMillis()
              )
            )
          }
        }

        override fun onCancelled(error: DatabaseError) {
          Log.w(TAG, "RTDB presence cancelled: ${error.message}")
        }
      }
      rtdbListener?.let { prev -> runCatching { connectedRef.removeEventListener(prev) } }
      rtdbListener = listener
      connectedRef.addValueEventListener(listener)
    }
  }

  private fun detachSafeRtdbHook(uid: String) {
    val rtdb = safeRtdbInstance() ?: return
    runCatching {
      rtdbListener?.let { listener ->
        rtdb.getReference(".info/connected").removeEventListener(listener)
      }
      rtdbListener = null
      rtdb.getReference("presence").child(uid).updateChildren(
        mapOf(
          "online" to false,
          "lastSeen" to System.currentTimeMillis()
        )
      )
    }
  }
}
