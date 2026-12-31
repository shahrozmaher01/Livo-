package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.example.data.update.PlayUpdateUiState
import com.example.ui.theme.LivoCyan
import com.example.ui.theme.LivoGold
import com.example.ui.theme.LivoRose
import com.example.ui.theme.LivoViolet
import com.example.ui.theme.LivoVioletLight
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Overlay host for Google Play Store in-app updates:
 * - Mandatory update renders a full-screen blocking UI that cannot be bypassed.
 * - Optional update renders a non-blocking M3 dialog with Update Now & Later.
 * - Downloaded flexible update shows a floating restart banner.
 */
@Composable
fun PlayUpdateHost(
  uiState: PlayUpdateUiState,
  onUpdateNow: () -> Unit,
  onLater: () -> Unit,
  onRestartToInstall: () -> Unit
) {
  when (uiState) {
    PlayUpdateUiState.None -> Unit
    is PlayUpdateUiState.Mandatory -> {
      MandatoryUpdateFullScreen(
        state = uiState,
        onUpdateNow = onUpdateNow
      )
    }
    is PlayUpdateUiState.Optional -> {
      OptionalUpdateDialog(
        state = uiState,
        onUpdateNow = onUpdateNow,
        onLater = onLater
      )
    }
    is PlayUpdateUiState.DownloadedReady -> {
      Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = Modifier
          .fillMaxSize()
          .navigationBarsPadding()
          .padding(horizontal = 16.dp, vertical = 20.dp)
      ) {
        UpdateDownloadedBanner(onRestartToInstall = onRestartToInstall)
      }
    }
  }
}

@Composable
private fun MandatoryUpdateFullScreen(
  state: PlayUpdateUiState.Mandatory,
  onUpdateNow: () -> Unit
) {
  // Block hardware/gesture back while a mandatory update is required
  BackHandler(enabled = true) {}

  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          listOf(Color(0xFF190634), Color(0xFF0A0124), Color(0xFF050111))
        )
      )
      .statusBarsPadding()
      .navigationBarsPadding()
      .padding(horizontal = 24.dp)
      .testTag("mandatory_update_screen")
  ) {
    Card(
      shape = RoundedCornerShape(26.dp),
      colors = CardDefaults.cardColors(containerColor = Color(0xFF130B2E)),
      border = BorderStroke(1.2.dp, LivoGold.copy(alpha = 0.5f)),
      modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp)
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 30.dp)
      ) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(
              Brush.linearGradient(listOf(LivoViolet, LivoCyan))
            )
        ) {
          Icon(
            imageVector = Icons.Default.SystemUpdate,
            contentDescription = "Update required",
            tint = Color.White,
            modifier = Modifier.size(36.dp)
          )
        }

        Text(
          text = "Update Required",
          color = TextPrimary,
          fontSize = 22.sp,
          fontWeight = FontWeight.ExtraBold,
          textAlign = TextAlign.Center
        )

        Text(
          text = "A newer version of Milo is available on Google Play Store. Please update now to keep enjoying voice rooms, gifts, and all new features safely.",
          color = TextSecondary,
          fontSize = 14.sp,
          lineHeight = 20.sp,
          textAlign = TextAlign.Center
        )

        if (!state.errorMessage.isNullOrBlank()) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = LivoRose.copy(alpha = 0.16f),
            border = BorderStroke(0.8.dp, LivoRose.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              text = state.errorMessage,
              color = Color(0xFFFDA4AF),
              fontSize = 12.sp,
              textAlign = TextAlign.Center,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
          }
        }

        Button(
          onClick = onUpdateNow,
          enabled = !state.isInProgress,
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = LivoGold,
            contentColor = Color(0xFF1A1000)
          ),
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .testTag("mandatory_update_now_btn")
        ) {
          if (state.isInProgress) {
            CircularProgressIndicator(
              color = Color(0xFF1A1000),
              strokeWidth = 2.5.dp,
              modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text("Opening Play Store...", fontWeight = FontWeight.Bold, fontSize = 15.sp)
          } else {
            Icon(
              imageVector = Icons.Default.CloudDownload,
              contentDescription = "Update Now",
              modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Update Now", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
          }
        }

        Text(
          text = "Verified update via Google Play Store",
          color = TextSecondary.copy(alpha = 0.72f),
          fontSize = 11.sp,
          textAlign = TextAlign.Center
        )
      }
    }
  }
}

@Composable
private fun OptionalUpdateDialog(
  state: PlayUpdateUiState.Optional,
  onUpdateNow: () -> Unit,
  onLater: () -> Unit
) {
  AlertDialog(
    onDismissRequest = { if (!state.isDownloading) onLater() },
    properties = DialogProperties(dismissOnBackPress = !state.isDownloading, dismissOnClickOutside = !state.isDownloading),
    containerColor = Color(0xFF160E34),
    icon = {
      Icon(
        imageVector = Icons.Default.SystemUpdate,
        contentDescription = "New update available",
        tint = LivoGold,
        modifier = Modifier.size(32.dp)
      )
    },
    title = {
      Text(
        text = "New Version Available",
        color = TextPrimary,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp
      )
    },
    text = {
      Text(
        text = if (state.isDownloading) {
          "Downloading the latest Milo update from Google Play Store in the background..."
        } else {
          "A new update for Milo is ready on Google Play Store with performance improvements and bug fixes."
        },
        color = TextSecondary,
        fontSize = 13.5.sp,
        lineHeight = 19.sp
      )
    },
    confirmButton = {
      Button(
        onClick = onUpdateNow,
        enabled = !state.isDownloading,
        colors = ButtonDefaults.buttonColors(
          containerColor = LivoVioletLight,
          contentColor = Color.White
        ),
        modifier = Modifier
          .defaultMinSize(minHeight = 48.dp)
          .testTag("optional_update_now_btn")
      ) {
        Text(
          text = if (state.isDownloading) "Downloading..." else "Update Now",
          fontWeight = FontWeight.Bold
        )
      }
    },
    dismissButton = {
      TextButton(
        onClick = onLater,
        enabled = !state.isDownloading,
        modifier = Modifier
          .defaultMinSize(minHeight = 48.dp)
          .testTag("optional_update_later_btn")
      ) {
        Text("Later", color = TextSecondary, fontWeight = FontWeight.SemiBold)
      }
    }
  )
}

@Composable
private fun UpdateDownloadedBanner(onRestartToInstall: () -> Unit) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = Color(0xFF181038),
    border = BorderStroke(1.dp, LivoCyan.copy(alpha = 0.6f)),
    shadowElevation = 8.dp,
    modifier = Modifier
      .fillMaxWidth()
      .widthIn(max = 520.dp)
      .testTag("update_downloaded_banner")
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
      Icon(
        imageVector = Icons.Default.RestartAlt,
        contentDescription = "Update ready",
        tint = LivoCyan,
        modifier = Modifier.size(24.dp)
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Update Downloaded",
          color = TextPrimary,
          fontWeight = FontWeight.Bold,
          fontSize = 13.5.sp
        )
        Text(
          text = "Restart Milo to finish installing the latest version.",
          color = TextSecondary,
          fontSize = 11.5.sp
        )
      }
      Button(
        onClick = onRestartToInstall,
        colors = ButtonDefaults.buttonColors(
          containerColor = LivoCyan,
          contentColor = Color(0xFF061622)
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        modifier = Modifier
          .defaultMinSize(minHeight = 48.dp)
          .testTag("update_restart_btn")
      ) {
        Text("Restart", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
      }
    }
  }
}
