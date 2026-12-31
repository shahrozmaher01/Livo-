package com.example.data.update

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class PlayUpdateDecision {
  NONE,
  OPTIONAL_FLEXIBLE,
  MANDATORY_IMMEDIATE
}

sealed interface PlayUpdateUiState {
  data object None : PlayUpdateUiState
  data class Mandatory(
    val availableVersionCode: Int,
    val isInProgress: Boolean = false,
    val errorMessage: String? = null
  ) : PlayUpdateUiState
  data class Optional(
    val availableVersionCode: Int,
    val isDownloading: Boolean = false
  ) : PlayUpdateUiState
  data class DownloadedReady(val availableVersionCode: Int) : PlayUpdateUiState
}

/**
 * Pure policy helpers for Google Play In-App Updates (kept Android-framework-free for unit tests).
 */
object PlayUpdatePolicy {
  const val CHECK_COOLDOWN_MS = 60_000L
  const val OPTIONAL_DISMISS_COOLDOWN_MS = 12L * 60L * 60L * 1000L
  const val MANDATORY_PRIORITY_THRESHOLD = 4
  const val MANDATORY_STALENESS_DAYS = 7

  fun shouldRunCheck(
    lastCheckMs: Long,
    nowMs: Long,
    inFlight: Boolean,
    cooldownMs: Long = CHECK_COOLDOWN_MS
  ): Boolean {
    if (inFlight) return false
    if (lastCheckMs <= 0L) return true
    return nowMs - lastCheckMs >= cooldownMs
  }

  fun shouldShowOptionalPrompt(
    lastDismissedMs: Long,
    nowMs: Long,
    dismissedVersionCode: Int,
    availableVersionCode: Int,
    cooldownMs: Long = OPTIONAL_DISMISS_COOLDOWN_MS
  ): Boolean {
    if (dismissedVersionCode != availableVersionCode) return true
    if (lastDismissedMs <= 0L) return true
    return nowMs - lastDismissedMs >= cooldownMs
  }

  fun decideUpdateMode(
    updateAvailable: Boolean,
    updatePriority: Int,
    clientStalenessDays: Int?,
    immediateAllowed: Boolean,
    flexibleAllowed: Boolean,
    forcedByRemoteConfig: Boolean = false
  ): PlayUpdateDecision {
    if (!updateAvailable) return PlayUpdateDecision.NONE

    val isMandatory = forcedByRemoteConfig ||
      updatePriority >= MANDATORY_PRIORITY_THRESHOLD ||
      (clientStalenessDays != null && clientStalenessDays >= MANDATORY_STALENESS_DAYS)

    return when {
      isMandatory && immediateAllowed -> PlayUpdateDecision.MANDATORY_IMMEDIATE
      isMandatory -> PlayUpdateDecision.MANDATORY_IMMEDIATE
      flexibleAllowed -> PlayUpdateDecision.OPTIONAL_FLEXIBLE
      immediateAllowed -> PlayUpdateDecision.MANDATORY_IMMEDIATE
      else -> PlayUpdateDecision.NONE
    }
  }

  fun officialPlayStoreMarketUri(packageName: String): String =
    "market://details?id=$packageName"

  fun officialPlayStoreWebUri(packageName: String): String =
    "https://play.google.com/store/apps/details?id=$packageName"
}

/**
 * Production Google Play Store In-App Update Manager for Milo.
 * - Uses official `com.google.android.play:app-update` API exclusively (no external APK downloads).
 * - Checks on launch and foreground return (`ON_RESUME`) with cooldown & in-flight guards.
 * - Supports Immediate (mandatory, blocking) and Flexible (optional, background download + restart banner).
 * - Falls back strictly to the official Google Play Store listing for `com.aistudio.livo.app`.
 */
class PlayInAppUpdateManager(
  private val activity: ComponentActivity
) {
  companion object {
    private const val TAG = "PlayInAppUpdate"
    private const val PREFS_NAME = "milo_play_update_prefs"
    private const val KEY_DISMISSED_VERSION = "dismissed_version_code"
    private const val KEY_DISMISSED_AT_MS = "dismissed_at_ms"
  }

  private val prefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  private val appUpdateManager: AppUpdateManager = AppUpdateManagerFactory.create(activity)

  private val _uiState = MutableStateFlow<PlayUpdateUiState>(PlayUpdateUiState.None)
  val uiState: StateFlow<PlayUpdateUiState> = _uiState.asStateFlow()

  private var cachedUpdateInfo: AppUpdateInfo? = null
  private var activeUpdateType: Int = AppUpdateType.FLEXIBLE
  private var checkInFlight = false
  private var lastCheckMs = 0L
  private var listenerRegistered = false

  private val updateFlowLauncher = activity.registerForActivityResult(
    ActivityResultContracts.StartIntentSenderForResult()
  ) { result ->
    val current = _uiState.value
    if (result.resultCode != Activity.RESULT_OK) {
      if (activeUpdateType == AppUpdateType.IMMEDIATE || current is PlayUpdateUiState.Mandatory) {
        val ver = (current as? PlayUpdateUiState.Mandatory)?.availableVersionCode
          ?: cachedUpdateInfo?.availableVersionCode()
          ?: 0
        _uiState.value = PlayUpdateUiState.Mandatory(
          availableVersionCode = ver,
          isInProgress = false,
          errorMessage = "Please update Milo from Google Play Store to continue."
        )
      } else if (current is PlayUpdateUiState.Optional) {
        _uiState.value = current.copy(isDownloading = false)
      }
    }
  }

  private val installStateListener = InstallStateUpdatedListener { state ->
    val versionCode = cachedUpdateInfo?.availableVersionCode() ?: 0
    when (state.installStatus()) {
      InstallStatus.DOWNLOADING,
      InstallStatus.PENDING,
      InstallStatus.INSTALLING -> {
        if (_uiState.value is PlayUpdateUiState.Optional) {
          _uiState.value = PlayUpdateUiState.Optional(
            availableVersionCode = versionCode,
            isDownloading = true
          )
        }
      }
      InstallStatus.DOWNLOADED -> {
        _uiState.value = PlayUpdateUiState.DownloadedReady(availableVersionCode = versionCode)
      }
      InstallStatus.CANCELED,
      InstallStatus.FAILED -> {
        if (activeUpdateType == AppUpdateType.IMMEDIATE) {
          _uiState.value = PlayUpdateUiState.Mandatory(
            availableVersionCode = versionCode,
            isInProgress = false,
            errorMessage = "Update could not finish. Tap Update Now to open Google Play Store."
          )
        } else if (_uiState.value is PlayUpdateUiState.Optional) {
          _uiState.value = PlayUpdateUiState.Optional(
            availableVersionCode = versionCode,
            isDownloading = false
          )
        }
      }
      InstallStatus.INSTALLED -> {
        _uiState.value = PlayUpdateUiState.None
      }
      else -> Unit
    }
  }

  fun startObserving() {
    if (!listenerRegistered) {
      runCatching {
        appUpdateManager.registerListener(installStateListener)
        listenerRegistered = true
      }.onFailure {
        Log.w(TAG, "Unable to register Play install listener: ${it.message}")
      }
    }
  }

  fun stopObserving() {
    if (listenerRegistered) {
      runCatching {
        appUpdateManager.unregisterListener(installStateListener)
      }
      listenerRegistered = false
    }
  }

  fun checkForUpdates(force: Boolean = false) {
    val now = System.currentTimeMillis()
    if (!force && !PlayUpdatePolicy.shouldRunCheck(lastCheckMs, now, checkInFlight)) {
      return
    }
    checkInFlight = true
    lastCheckMs = now

    runCatching {
      appUpdateManager.appUpdateInfo
        .addOnSuccessListener { info ->
          checkInFlight = false
          cachedUpdateInfo = info
          handleAppUpdateInfo(info, now)
        }
        .addOnFailureListener { err ->
          checkInFlight = false
          // Safe no-op when app is sideloaded, offline, or Play Store is unavailable
          Log.d(TAG, "Play update check skipped: ${err.message}")
        }
    }.onFailure { err ->
      checkInFlight = false
      Log.d(TAG, "Play update API unavailable: ${err.message}")
    }
  }

  private fun handleAppUpdateInfo(info: AppUpdateInfo, nowMs: Long) {
    if (info.installStatus() == InstallStatus.DOWNLOADED) {
      _uiState.value = PlayUpdateUiState.DownloadedReady(info.availableVersionCode())
      return
    }

    if (info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS) {
      activeUpdateType = AppUpdateType.IMMEDIATE
      _uiState.value = PlayUpdateUiState.Mandatory(
        availableVersionCode = info.availableVersionCode(),
        isInProgress = true
      )
      launchPlayUpdateFlow(info, AppUpdateType.IMMEDIATE)
      return
    }

    val isAvailable = info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE
    val decision = PlayUpdatePolicy.decideUpdateMode(
      updateAvailable = isAvailable,
      updatePriority = info.updatePriority(),
      clientStalenessDays = info.clientVersionStalenessDays(),
      immediateAllowed = info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE),
      flexibleAllowed = info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)
    )

    when (decision) {
      PlayUpdateDecision.MANDATORY_IMMEDIATE -> {
        activeUpdateType = AppUpdateType.IMMEDIATE
        _uiState.value = PlayUpdateUiState.Mandatory(
          availableVersionCode = info.availableVersionCode(),
          isInProgress = false
        )
      }
      PlayUpdateDecision.OPTIONAL_FLEXIBLE -> {
        val dismissedVersion = prefs.getInt(KEY_DISMISSED_VERSION, -1)
        val dismissedAtMs = prefs.getLong(KEY_DISMISSED_AT_MS, 0L)
        if (PlayUpdatePolicy.shouldShowOptionalPrompt(
            lastDismissedMs = dismissedAtMs,
            nowMs = nowMs,
            dismissedVersionCode = dismissedVersion,
            availableVersionCode = info.availableVersionCode()
          )
        ) {
          activeUpdateType = AppUpdateType.FLEXIBLE
          _uiState.value = PlayUpdateUiState.Optional(
            availableVersionCode = info.availableVersionCode(),
            isDownloading = false
          )
        }
      }
      PlayUpdateDecision.NONE -> {
        if (_uiState.value !is PlayUpdateUiState.DownloadedReady) {
          _uiState.value = PlayUpdateUiState.None
        }
      }
    }
  }

  fun onUpdateNowClicked() {
    val info = cachedUpdateInfo
    val current = _uiState.value
    val isMandatory = current is PlayUpdateUiState.Mandatory

    if (info != null) {
      val targetType = if (isMandatory) AppUpdateType.IMMEDIATE else AppUpdateType.FLEXIBLE
      if (info.isUpdateTypeAllowed(targetType)) {
        activeUpdateType = targetType
        if (isMandatory) {
          _uiState.value = (current as PlayUpdateUiState.Mandatory).copy(
            isInProgress = true,
            errorMessage = null
          )
        } else if (current is PlayUpdateUiState.Optional) {
          _uiState.value = current.copy(isDownloading = true)
        }
        val started = launchPlayUpdateFlow(info, targetType)
        if (started) return
      }
    }

    openOfficialPlayStoreListing(activity)
  }

  private fun launchPlayUpdateFlow(info: AppUpdateInfo, updateType: Int): Boolean {
    return runCatching {
      val options = AppUpdateOptions.newBuilder(updateType).build()
      appUpdateManager.startUpdateFlowForResult(info, updateFlowLauncher, options)
    }.onFailure { err ->
      Log.w(TAG, "Unable to launch Play update flow: ${err.message}")
    }.getOrDefault(false)
  }

  fun dismissOptionalUpdate() {
    val current = _uiState.value
    if (current is PlayUpdateUiState.Optional) {
      prefs.edit()
        .putInt(KEY_DISMISSED_VERSION, current.availableVersionCode)
        .putLong(KEY_DISMISSED_AT_MS, System.currentTimeMillis())
        .apply()
      _uiState.value = PlayUpdateUiState.None
    }
  }

  fun completeDownloadedUpdate() {
    runCatching {
      appUpdateManager.completeUpdate()
    }.onFailure {
      Log.w(TAG, "completeUpdate failed: ${it.message}")
      openOfficialPlayStoreListing(activity)
    }
  }

  fun openOfficialPlayStoreListing(context: Context) {
    val packageName = context.packageName
    val marketIntent = Intent(
      Intent.ACTION_VIEW,
      Uri.parse(PlayUpdatePolicy.officialPlayStoreMarketUri(packageName))
    ).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
      context.startActivity(marketIntent)
    } catch (_: ActivityNotFoundException) {
      runCatching {
        context.startActivity(
          Intent(
            Intent.ACTION_VIEW,
            Uri.parse(PlayUpdatePolicy.officialPlayStoreWebUri(packageName))
          ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          }
        )
      }.onFailure { err ->
        Log.e(TAG, "Failed to open Play Store listing: ${err.message}")
      }
    }
  }
}
