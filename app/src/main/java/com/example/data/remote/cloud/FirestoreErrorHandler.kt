package com.example.data.remote.cloud

import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
  CREATE("create"),
  UPDATE("update"),
  DELETE("delete"),
  LIST("list"),
  GET("get"),
  WRITE("write")
}

sealed class UiState<out T> {
  data object Loading : UiState<Nothing>()
  data class Success<T>(val data: T) : UiState<T>()
  data class Error(val message: String) : UiState<Nothing>()
}

sealed class AccountSyncState {
  data object Idle : AccountSyncState()
  data class Syncing(val stage: String = "Connecting to Livo cloud...") : AccountSyncState()
  data class Error(
    val stage: String,
    val errorCode: String,
    val message: String,
    val isTimeout: Boolean = false
  ) : AccountSyncState()
  data object Success : AccountSyncState()
}

class CloudSyncStageException(
  val stage: String,
  val errorCode: String,
  val isTimeout: Boolean,
  cause: Throwable
) : Exception(cause.message ?: cause::class.java.simpleName, cause)

fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? {
  return generateSequence(error) { it.cause }
    .filterIsInstance<FirebaseFirestoreException>()
    .firstOrNull()
}

fun buildSyncError(defaultStage: String, throwable: Throwable): AccountSyncState.Error {
  if (throwable is CloudSyncStageException) {
    val root = throwable.cause ?: throwable
    val fsEx = unwrapFirestoreException(root)
    val detail = fsEx?.localizedMessage
      ?: root.localizedMessage
      ?: root.message
      ?: throwable.errorCode
    return AccountSyncState.Error(
      stage = throwable.stage,
      errorCode = throwable.errorCode,
      message = detail,
      isTimeout = throwable.isTimeout
    )
  }

  val causes = generateSequence(throwable) { it.cause }.toList()
  val isTimeout = causes.any { it is kotlinx.coroutines.TimeoutCancellationException }
  val fsEx = unwrapFirestoreException(throwable)
  val root = fsEx ?: causes.firstOrNull { it !is CancellationException } ?: throwable
  val errorCode = when {
    isTimeout -> "DEADLINE_EXCEEDED (TIMEOUT)"
    fsEx != null -> fsEx.code.name
    else -> root::class.java.simpleName.ifBlank { "SYNC_ERROR" }
  }
  val message = when {
    isTimeout ->
      "Firestore sync timed out waiting for server response at '$defaultStage'. " +
        "Check your internet connection, Firebase Firestore database setup, and Firestore security rules."
    fsEx != null ->
      fsEx.localizedMessage ?: fsEx.message ?: "Firestore error: ${fsEx.code.name}"
    else ->
      root.localizedMessage ?: root.message ?: root.toString()
  }
  return AccountSyncState.Error(
    stage = defaultStage,
    errorCode = errorCode,
    message = message,
    isTimeout = isTimeout
  )
}

fun handleFirestoreError(
  exception: Throwable,
  operationType: OperationType,
  path: String?
): String {
  val causes = generateSequence(exception) { it.cause }
  val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
    ?: causes.firstOrNull { it !is CancellationException }
    ?: exception

  val currentUser = try {
    FirebaseAuth.getInstance().currentUser
  } catch (_: Exception) {
    null
  }

  val providerInfoList = currentUser?.providerData?.map { provider ->
    JSONObject().apply {
      put("providerId", provider.providerId)
      put("email", provider.email)
    }
  } ?: emptyList()

  val authInfoJson = JSONObject().apply {
    put("userId", currentUser?.uid)
    put("email", currentUser?.email)
    put("emailVerified", currentUser?.isEmailVerified)
    put("tenantId", currentUser?.tenantId)
    put("providerInfo", JSONArray(providerInfoList))
  }

  val errorInfoJson = JSONObject().apply {
    put("error", rootError.message ?: rootError.toString())
    put("operationType", operationType.value)
    put("path", path)
    put("authInfo", authInfoJson)
  }

  val jsonString = errorInfoJson.toString()
  runCatching { Log.e("FirestoreError", "Firestore Error: $jsonString") }
  return jsonString
}
