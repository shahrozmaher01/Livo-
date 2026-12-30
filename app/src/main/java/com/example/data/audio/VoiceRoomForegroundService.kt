package com.example.data.audio

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.LivoApplication
import com.example.MainActivity
import com.example.R

class VoiceRoomForegroundService : Service() {

  companion object {
    const val CHANNEL_ID = "livo_voice_room_bg"
    const val NOTIFICATION_ID = 4108
    const val ACTION_START_OR_UPDATE = "com.example.action.START_OR_UPDATE_VOICE_ROOM"
    const val ACTION_LEAVE_ROOM = "com.example.action.LEAVE_VOICE_ROOM"
    const val EXTRA_ROOM_TITLE = "extra_room_title"
    const val EXTRA_ROOM_NUMBER = "extra_room_number"

    fun startOrUpdate(context: Context, roomTitle: String, roomNumber: Long) {
      val intent = Intent(context, VoiceRoomForegroundService::class.java).apply {
        action = ACTION_START_OR_UPDATE
        putExtra(EXTRA_ROOM_TITLE, roomTitle)
        putExtra(EXTRA_ROOM_NUMBER, roomNumber)
      }
      runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          context.startForegroundService(intent)
        } else {
          context.startService(intent)
        }
      }
    }

    fun stop(context: Context) {
      val intent = Intent(context, VoiceRoomForegroundService::class.java)
      runCatching { context.stopService(intent) }
    }
  }

  override fun onCreate() {
    super.onCreate()
    ensureNotificationChannel()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_LEAVE_ROOM) {
      val repo = (application as? LivoApplication)?.repository
      repo?.leaveCurrentRoom()
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        stopForeground(STOP_FOREGROUND_REMOVE)
      } else {
        @Suppress("DEPRECATION")
        stopForeground(true)
      }
      stopSelf()
      return START_NOT_STICKY
    }

    val title = intent?.getStringExtra(EXTRA_ROOM_TITLE)?.takeIf { it.isNotBlank() } ?: "MILO Voice Room"
    val roomNum = intent?.getLongExtra(EXTRA_ROOM_NUMBER, 0L) ?: 0L
    val notification = buildNotification(title, roomNum)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val hasMic = ContextCompat.checkSelfPermission(
        this,
        Manifest.permission.RECORD_AUDIO
      ) == PackageManager.PERMISSION_GRANTED
      val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        if (hasMic) {
          ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
          ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        }
      } else {
        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
      }
      runCatching {
        startForeground(NOTIFICATION_ID, notification, fgsType)
      }.onFailure {
        startForeground(NOTIFICATION_ID, notification)
      }
    } else {
      startForeground(NOTIFICATION_ID, notification)
    }

    return START_NOT_STICKY
  }

  override fun onTaskRemoved(rootIntent: Intent?) {
    super.onTaskRemoved(rootIntent)
    val repo = (application as? LivoApplication)?.repository
    repo?.leaveCurrentRoomOnTaskRemoved()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
      stopForeground(STOP_FOREGROUND_REMOVE)
    } else {
      @Suppress("DEPRECATION")
      stopForeground(true)
    }
    stopSelf()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  private fun ensureNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
      if (manager.getNotificationChannel(CHANNEL_ID) == null) {
        val channel = NotificationChannel(
          CHANNEL_ID,
          "Live Voice Room",
          NotificationManager.IMPORTANCE_LOW
        ).apply {
          description = "Keeps your active MILO voice room connected in the background"
          setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
      }
    }
  }

  private fun buildNotification(roomTitle: String, roomNumber: Long): Notification {
    val openIntent = Intent(this, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val openPending = PendingIntent.getActivity(
      this,
      1001,
      openIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val leaveIntent = Intent(this, VoiceRoomForegroundService::class.java).apply {
      action = ACTION_LEAVE_ROOM
    }
    val leavePending = PendingIntent.getService(
      this,
      1002,
      leaveIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val subText = if (roomNumber > 0L) "ID: $roomNumber • Tap to return to room" else "Tap to return to room"
    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle("Live: $roomTitle")
      .setContentText(subText)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setContentIntent(openPending)
      .addAction(0, "Leave Room", leavePending)
      .setCategory(NotificationCompat.CATEGORY_CALL)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .build()
  }
}
