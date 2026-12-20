package com.example.ui.screens.notifications

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import com.example.data.model.NotificationEntity
import com.example.data.model.PanelInvitationEntity
import com.example.data.model.PanelType
import com.example.data.repository.LivoRepository
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun NotificationsScreen(
  repository: LivoRepository,
  onNotificationClick: (NotificationEntity) -> Unit = {},
  onBackClick: () -> Unit
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface
  val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant
  val currentUser by repository.currentUser.collectAsState()
  val userId = currentUser?.id.orEmpty()
  val rawNotifications by repository.observeNotifications(userId).collectAsState(initial = emptyList())
  val notifications = remember(rawNotifications) {
    rawNotifications.filterNot { it.type.equals("GIFT", ignoreCase = true) }
  }
  val incomingInvitations by repository.enterprise.observeIncomingInvitations(userId)
    .collectAsState(initial = emptyList())
  val pendingInvitations = remember(incomingInvitations) {
    incomingInvitations.filter { it.status == "PENDING" }
  }
  val dateFormat = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }

  // Auto mark all read when viewing screen
  LaunchedEffect(currentUser?.id) {
    currentUser?.id?.let {
      repository.markNotificationsRead(it)
    }
  }

  Scaffold(
    topBar = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
      ) {
        LivoTopBar(
          title = "Notifications",
          onBackClick = onBackClick,
          actions = {
            IconButton(
              onClick = {
                currentUser?.id?.let {
                  coroutineScope.launch { repository.markNotificationsRead(it) }
                }
              }
            ) {
              Icon(Icons.Default.DoneAll, contentDescription = "Mark all read", tint = LivoCyan)
            }
            LivoBrandLogo(size = 30.dp, showGlow = false)
            Spacer(modifier = Modifier.width(12.dp))
          }
        )
      }
    },
    containerColor = themeState.screenContainerColor
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
    ) {
      if (pendingInvitations.isEmpty() && notifications.isEmpty()) {
        EmptyStateView(
          icon = Icons.Default.Notifications,
          title = "No notifications",
          description = "You're all caught up! Panel invitations, follows, and room notices will appear here."
        )
      } else {
        LazyColumn(
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxSize()
        ) {
          if (pendingInvitations.isNotEmpty()) {
            item {
              Text(
                text = "Pending Panel Invitations (${pendingInvitations.size})",
                color = LivoGold,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp
              )
            }
            items(pendingInvitations, key = { it.invitationId }) { inv ->
              PanelInvitationCard(
                invitation = inv,
                onRespond = { accept ->
                  coroutineScope.launch {
                    val res = repository.enterprise.respondToPanelInvitation(inv.invitationId, accept)
                    Toast.makeText(
                      context,
                      res.fold({ it }, { it.message ?: "Action failed" }),
                      Toast.LENGTH_LONG
                    ).show()
                  }
                }
              )
            }
          }

          items(notifications, key = { it.id }) { notif ->
            val hasDeepLink = notif.targetType.isNotBlank() && notif.targetId.isNotBlank()
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
              modifier = Modifier
                .fillMaxWidth()
                .then(
                  if (hasDeepLink) {
                    Modifier.clickable { onNotificationClick(notif) }
                  } else {
                    Modifier
                  }
                )
                .testTag("notification_card_${notif.id}")
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(14.dp)
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Text(
                      text = notif.title,
                      color = primaryText,
                      fontWeight = FontWeight.Bold,
                      fontSize = 14.sp,
                      modifier = Modifier.weight(1f)
                    )
                    Text(
                      text = dateFormat.format(Date(notif.timestamp)),
                      color = secondaryText,
                      fontSize = 11.sp
                    )
                  }
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = notif.content,
                    color = secondaryText,
                    fontSize = 13.sp
                  )
                }
                if (hasDeepLink) {
                  Spacer(modifier = Modifier.width(8.dp))
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Open notification target",
                    tint = LivoCyan
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun PanelInvitationCard(
  invitation: PanelInvitationEntity,
  onRespond: (Boolean) -> Unit
) {
  val themeState = LocalLivoThemeState.current
  val panelType = remember(invitation.panelType) {
    runCatching { PanelType.valueOf(invitation.panelType) }.getOrNull()
  }
  var isSubmitting by remember(invitation.invitationId) { mutableStateOf(false) }

  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = themeState.elevatedCardColor),
    border = BorderStroke(1.2.dp, LivoGold.copy(alpha = 0.6f)),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("panel_invitation_card_${invitation.invitationId}")
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.padding(14.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = LivoGold, modifier = Modifier.size(24.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "${panelType?.displayName ?: invitation.panelType} Invitation",
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 15.sp
          )
          Text(
            text = "From: ${invitation.senderName} (ID: ${invitation.senderLivoId})",
            color = LivoCyan,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
          )
        }
        Surface(shape = RoundedCornerShape(8.dp), color = LivoGold.copy(alpha = 0.18f)) {
          Text(
            text = if (invitation.durationDays <= 0) "Permanent" else "${invitation.durationDays}d",
            color = LivoGold,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
          )
        }
      }

      if (invitation.agencyName.isNotBlank()) {
        Text(
          text = "Agency: ${invitation.agencyName}" + if (invitation.agencyCode.isNotBlank()) " (Code: ${invitation.agencyCode})" else "",
          color = MaterialTheme.colorScheme.onSurface,
          fontSize = 12.sp,
          fontWeight = FontWeight.Medium
        )
      }
      if (invitation.coinAllocationLimit > 0L) {
        Text(
          text = "Coin Allocation: ${String.format("%,d", invitation.coinAllocationLimit)} Coins",
          color = LivoGold,
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold
        )
      }
      if (invitation.permissionsCsv.isNotBlank()) {
        val permsCount = invitation.permissionsCsv.split(',').count { it.isNotBlank() }
        Text(
          text = "Includes $permsCount granted capability permissions",
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontSize = 11.5.sp
        )
      }
      if (invitation.note.isNotBlank()) {
        Text(
          text = "\"${invitation.note}\"",
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontSize = 12.sp
        )
      }

      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        Button(
          onClick = {
            isSubmitting = true
            onRespond(true)
          },
          enabled = !isSubmitting,
          colors = ButtonDefaults.buttonColors(containerColor = SpeakingGreen),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .testTag("accept_panel_invitation_${invitation.invitationId}")
        ) {
          Text("ACCEPT", color = Color.Black, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
        }
        OutlinedButton(
          onClick = {
            isSubmitting = true
            onRespond(false)
          },
          enabled = !isSubmitting,
          border = BorderStroke(1.dp, LivoRose),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .testTag("reject_panel_invitation_${invitation.invitationId}")
        ) {
          Text("REJECT", color = LivoRose, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
        }
      }
    }
  }
}
