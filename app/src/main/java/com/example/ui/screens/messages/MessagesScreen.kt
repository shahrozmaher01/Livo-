package com.example.ui.screens.messages

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.media.LivoImageProcessor
import com.example.data.model.AdminBadgeConfigEntity
import com.example.data.model.ChatBubbleEntity
import com.example.data.model.ConversationEntity
import com.example.data.model.NotificationEntity
import com.example.data.model.PanelInvitationEntity
import com.example.data.model.PanelType
import com.example.data.model.PrivateMessageEntity
import com.example.data.model.UserEntity
import com.example.data.repository.LivoRepository
import com.example.data.repository.observeAdminBadgeConfig
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessagesScreen(
  repository: LivoRepository,
  onOpenChat: (String) -> Unit,
  onNotificationClick: (NotificationEntity) -> Unit = {}
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val userId = currentUser?.id.orEmpty()
  val conversations by repository.observeConversations().collectAsState(initial = emptyList())
  val mutualFriends by repository.observeMutualFriends().collectAsState(initial = emptyList())
  val allUsers by repository.observeAllUsers().collectAsState(initial = emptyList())
  val notifications by repository.observeNotifications(userId).collectAsState(initial = emptyList())
  val incomingInvitations by repository.enterprise.observeIncomingInvitations(userId)
    .collectAsState(initial = emptyList())
  val pendingInvitations = remember(incomingInvitations) {
    incomingInvitations.filter { it.status == "PENDING" }
  }
  val adminBadgeCfg by repository.managerAssets.observeAdminBadgeConfig().collectAsState(initial = AdminBadgeConfigEntity())
  val unreadNotifCount = remember(notifications, pendingInvitations) {
    notifications.count { !it.isRead } + pendingInvitations.size
  }

  var searchQuery by remember { mutableStateOf("") }
  var showNewMessageDialog by remember { mutableStateOf(false) }
  var showNotificationsDialog by remember { mutableStateOf(false) }
  var filterUnreadOnly by remember { mutableStateOf(false) }
  var isRefreshing by remember { mutableStateOf(false) }

  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface
  val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant
  val AccentPurple = MaterialTheme.colorScheme.primary
  val AccentPink = Color(0xFFEC4899)

  val mutualFriendIds = remember(mutualFriends) { mutualFriends.map { it.id }.toSet() }
  val mutualFriendMap = remember(mutualFriends) { mutualFriends.associateBy { it.id } }

  // Only show conversations with mutual friends
  val filteredConversations = remember(conversations, mutualFriendIds, searchQuery, filterUnreadOnly) {
    conversations.filter { conv ->
      val isMutual = conv.peerUserId in mutualFriendIds
      val matchesSearch = searchQuery.isBlank() ||
        conv.peerName.contains(searchQuery, ignoreCase = true) ||
        conv.lastMessage.contains(searchQuery, ignoreCase = true) ||
        conv.peerLivoId.toString().contains(searchQuery)
      val matchesUnread = !filterUnreadOnly || conv.unreadCount > 0
      isMutual && matchesSearch && matchesUnread
    }
  }

  // Search only matches mutual friends
  val matchingFriends = remember(mutualFriends, searchQuery, currentUser) {
    if (searchQuery.isBlank()) emptyList()
    else {
      mutualFriends.filter { user ->
        user.id != currentUser?.id &&
          (user.nickname.contains(searchQuery, ignoreCase = true) ||
            user.livoId.toString().contains(searchQuery))
      }
    }
  }

  Scaffold(
    topBar = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .background(themeState.topBarContainerColor)
          .statusBarsPadding()
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            LivoBrandLogo(size = 34.dp, showGlow = false)

            Column {
              Text(
                text = "Chats",
                color = primaryText,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp
              )
              Text(
                text = "Mutual Friends (${mutualFriends.size})",
                color = secondaryText,
                fontSize = 11.sp
              )
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            // Clean Royal Purple & Gold Unread button (no baked fake "1" badge)
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = if (filterUnreadOnly) Color(0xFF5B21B6) else Color(0xFF280B4D),
              border = BorderStroke(
                width = if (filterUnreadOnly) 1.6.dp else 1.1.dp,
                color = if (filterUnreadOnly) Color(0xFFFDE047) else Color(0xFFD4A036)
              ),
              modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(999.dp))
                .clickable { filterUnreadOnly = !filterUnreadOnly }
                .testTag("messages_unread_filter_button")
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
              ) {
                Icon(
                  imageVector = Icons.Default.MarkEmailUnread,
                  contentDescription = if (filterUnreadOnly) "Show All Messages" else "Filter Unread Messages",
                  tint = Color(0xFFFDE047),
                  modifier = Modifier.size(16.dp)
                )
                Text(
                  text = "Unread",
                  color = Color.White,
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.ExtraBold
                )
              }
            }

            // Ornate Crowned Bell button (Image 6) with live unread badge
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable { showNotificationsDialog = true }
                .testTag("chat_notifications_button")
            ) {
              Image(
                painter = painterResource(id = R.drawable.msg_btn_bell),
                contentDescription = "System Notifications & Invitations",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(46.dp)
              )
              if (unreadNotifCount > 0) {
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-2).dp, y = 4.dp)
                    .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFEF4444))
                    .border(1.dp, Color(0xFFFFD54F), CircleShape)
                    .padding(horizontal = 4.dp)
                ) {
                  Text(
                    text = if (unreadNotifCount > 99) "99+" else "$unreadNotifCount",
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold
                  )
                }
              }
            }

            // Ornate Crowned Edit / New Chat button (Image 6)
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable { showNewMessageDialog = true }
                .testTag("messages_new_chat_button")
            ) {
              Image(
                painter = painterResource(id = R.drawable.msg_btn_edit),
                contentDescription = "New Friend Chat",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(46.dp)
              )
            }
          }
        }

        Box(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
              Text(
                text = "Search mutual friends by name or MILO ID",
                color = secondaryText,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            },
            leadingIcon = {
              Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "Search",
                tint = AccentPurple,
                modifier = Modifier.size(20.dp)
              )
            },
            trailingIcon = {
              if (searchQuery.isNotEmpty()) {
                IconButton(onClick = { searchQuery = "" }) {
                  Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Clear Search",
                    tint = secondaryText,
                    modifier = Modifier.size(18.dp)
                  )
                }
              }
            },
            singleLine = true,
            shape = RoundedCornerShape(26.dp),
            colors = OutlinedTextFieldDefaults.colors(
              focusedContainerColor = themeState.cardColor,
              unfocusedContainerColor = themeState.cardColor,
              focusedBorderColor = AccentPurple,
              unfocusedBorderColor = themeState.borderColor,
              focusedTextColor = primaryText,
              unfocusedTextColor = primaryText
            ),
            modifier = Modifier
              .fillMaxWidth()
              .height(50.dp)
          )
        }

        Spacer(modifier = Modifier.height(6.dp))
      }
    },
    containerColor = themeState.screenContainerColor
  ) { innerPadding ->
    MiloPullToRefreshBox(
      isRefreshing = isRefreshing,
      onRefresh = {
        if (!isRefreshing) {
          isRefreshing = true
          coroutineScope.launch {
            runCatching { repository.refreshHomeRooms() }
            delay(350)
            isRefreshing = false
          }
        }
      },
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .testTag("messages_pull_refresh")
    ) {
    LazyColumn(
      contentPadding = PaddingValues(top = 6.dp, bottom = 90.dp),
      modifier = Modifier.fillMaxSize()
    ) {
      if (searchQuery.isNotBlank() && matchingFriends.isNotEmpty()) {
        item {
          Text(
            text = "Mutual Friends",
            color = AccentPurple,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
          )
        }

        items(matchingFriends, key = { it.id }) { user ->
          FriendSearchResultRow(
            user = user,
            onClick = { onOpenChat(user.id) }
          )
        }

        item {
          Spacer(modifier = Modifier.height(10.dp))
          HorizontalDivider(
            color = themeState.borderColor,
            thickness = 0.8.dp,
            modifier = Modifier.padding(horizontal = 16.dp)
          )
          Spacer(modifier = Modifier.height(8.dp))
        }
      }

      if (filteredConversations.isEmpty() && matchingFriends.isEmpty()) {
        item {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 56.dp, bottom = 40.dp, start = 24.dp, end = 24.dp)
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .size(72.dp)
                  .clip(CircleShape)
                  .background(themeState.elevatedCardColor)
                  .border(1.dp, themeState.borderColor, CircleShape)
              ) {
                Icon(
                  imageVector = Icons.Default.ChatBubbleOutline,
                  contentDescription = "No Friend Chats",
                  tint = AccentPurple,
                  modifier = Modifier.size(34.dp)
                )
              }

              Text(
                text = when {
                  searchQuery.isNotBlank() -> "No matching friends found"
                  mutualFriends.isEmpty() -> "No mutual friends yet"
                  else -> "No messages yet"
                },
                color = primaryText,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
              )

              Text(
                text = when {
                  searchQuery.isNotBlank() -> "You can only search and chat with users who follow you back."
                  mutualFriends.isEmpty() -> "Follow users back (mutual follow) in MILO rooms or profiles to unlock private text, image, and voice chats."
                  else -> "Pick one of your mutual friends to send a text, photo, or voice note."
                },
                color = secondaryText,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
              )

              Spacer(modifier = Modifier.height(6.dp))

              if (mutualFriends.isNotEmpty()) {
                Button(
                  onClick = { showNewMessageDialog = true },
                  colors = ButtonDefaults.buttonColors(containerColor = AccentPurple),
                  shape = RoundedCornerShape(20.dp),
                  modifier = Modifier.heightIn(min = 48.dp)
                ) {
                  Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Message a Friend", color = Color.White)
                }
              }
            }
          }
        }
      } else {
        items(filteredConversations, key = { it.id }) { conv ->
          val peer = mutualFriendMap[conv.peerUserId]
          val isOnline = peer?.isOnline ?: false
          val resolvedAvatar = peer?.photoBase64?.ifBlank { peer.avatarUrl } ?: conv.peerAvatar

          ConversationItemRow(
            conversation = conv.copy(peerAvatar = resolvedAvatar),
            peerUser = peer,
            adminBadgeConfig = adminBadgeCfg,
            isOnline = isOnline,
            onClick = { onOpenChat(conv.peerUserId) }
          )
        }
      }
    }
    }
  }

  if (showNewMessageDialog) {
    var userSearchText by remember { mutableStateOf("") }
    val selectableFriends = remember(mutualFriends, userSearchText, currentUser) {
      mutualFriends.filter { user ->
        user.id != currentUser?.id &&
          (userSearchText.isBlank() ||
            user.nickname.contains(userSearchText, ignoreCase = true) ||
            user.livoId.toString().contains(userSearchText))
      }
    }

    AlertDialog(
      onDismissRequest = { showNewMessageDialog = false },
      containerColor = themeState.cardColor,
      title = {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = "Mutual Friends",
            color = primaryText,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp
          )
          IconButton(
            onClick = { showNewMessageDialog = false },
            modifier = Modifier.size(36.dp)
          ) {
            Icon(Icons.Default.Close, contentDescription = "Close", tint = primaryText)
          }
        }
      },
      text = {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
        ) {
          OutlinedTextField(
            value = userSearchText,
            onValueChange = { userSearchText = it },
            placeholder = { Text("Search friends by name or MILO ID...", fontSize = 13.sp, color = secondaryText) },
            leadingIcon = {
              Icon(Icons.Default.Search, contentDescription = null, tint = AccentPurple)
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
              focusedContainerColor = themeState.elevatedCardColor,
              unfocusedContainerColor = themeState.elevatedCardColor,
              focusedBorderColor = AccentPurple,
              unfocusedBorderColor = themeState.borderColor,
              focusedTextColor = primaryText,
              unfocusedTextColor = primaryText
            ),
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = 12.dp)
          )

          if (selectableFriends.isEmpty()) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 28.dp)
            ) {
              Text(
                text = if (mutualFriends.isEmpty())
                  "No mutual friends yet. Follow someone who follows you back to start chatting."
                else "No matching friends found",
                color = secondaryText,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
              )
            }
          } else {
            LazyColumn(
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              items(selectableFriends, key = { it.id }) { user ->
                val avatarSrc = user.photoBase64.ifBlank { user.avatarUrl }
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(themeState.elevatedCardColor)
                    .clickable {
                      showNewMessageDialog = false
                      onOpenChat(user.id)
                    }
                    .padding(10.dp)
                ) {
                  Box(
                    contentAlignment = Alignment.BottomEnd,
                    modifier = Modifier.size(42.dp)
                  ) {
                    Box(
                      contentAlignment = Alignment.Center,
                      modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(themeState.cardColor)
                    ) {
                      if (!avatarSrc.isNullOrBlank()) {
                        LivoMediaImage(
                          model = avatarSrc,
                          contentDescription = user.nickname,
                          contentScale = ContentScale.Crop,
                          modifier = Modifier.fillMaxSize()
                        )
                      } else {
                        Icon(
                          imageVector = Icons.Default.Person,
                          contentDescription = null,
                          tint = primaryText,
                          modifier = Modifier.size(24.dp)
                        )
                      }
                    }

                    if (user.isOnline) {
                      Box(
                        modifier = Modifier
                          .size(11.dp)
                          .clip(CircleShape)
                          .background(Color(0xFF10B981))
                          .border(1.5.dp, themeState.elevatedCardColor, CircleShape)
                      )
                    }
                  }

                  Spacer(modifier = Modifier.width(12.dp))

                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = user.nickname,
                      color = primaryText,
                      fontSize = 14.sp,
                      fontWeight = FontWeight.Bold
                    )
                    Text(
                      text = "ID: ${user.livoId} • Lv.${user.level}",
                      color = secondaryText,
                      fontSize = 11.sp
                    )
                  }

                  Button(
                    onClick = {
                      showNewMessageDialog = false
                      onOpenChat(user.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPurple),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.heightIn(min = 36.dp)
                  ) {
                    Text("Chat", fontSize = 12.sp, color = Color.White)
                  }
                }
              }
            }
          }
        }
      },
      confirmButton = {}
    )
  }

  if (showNotificationsDialog) {
    val userById = remember(allUsers) { allUsers.associateBy { it.id } }
    val dateFormat = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
    var processingInviteIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(showNotificationsDialog, userId) {
      if (userId.isNotBlank()) {
        repository.markNotificationsRead(userId)
      }
    }

    Dialog(onDismissRequest = { showNotificationsDialog = false }) {
      Surface(
        shape = RoundedCornerShape(22.dp),
        color = themeState.cardColor,
        border = BorderStroke(1.dp, themeState.borderColor),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 280.dp, max = 560.dp)
          .testTag("chat_notifications_sheet")
      ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Notifications & Invites",
                color = primaryText,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 18.sp
              )
              Text(
                text = "${pendingInvitations.size} pending invitations • ${notifications.size} alerts",
                color = secondaryText,
                fontSize = 11.sp
              )
            }
            if (notifications.any { !it.isRead }) {
              TextButton(
                onClick = {
                  if (userId.isNotBlank()) {
                    coroutineScope.launch { repository.markNotificationsRead(userId) }
                  }
                },
                modifier = Modifier.heightIn(min = 48.dp)
              ) {
                Text("Mark read", color = LivoCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
              }
            }
            IconButton(
              onClick = { showNotificationsDialog = false },
              modifier = Modifier.size(48.dp)
            ) {
              Icon(Icons.Default.Close, contentDescription = "Close notifications", tint = primaryText)
            }
          }

          HorizontalDivider(color = themeState.borderColor, modifier = Modifier.padding(vertical = 8.dp))

          if (pendingInvitations.isEmpty() && notifications.isEmpty()) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier.fillMaxWidth().weight(1f, fill = false).padding(vertical = 40.dp)
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.NotificationsNone, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(40.dp))
                Text("No system notifications yet", color = primaryText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                  "Agency & BD invitations, gift/coin updates, frames, and official notices will appear here.",
                  color = secondaryText,
                  fontSize = 12.sp,
                  textAlign = TextAlign.Center
                )
              }
            }
          } else {
            LazyColumn(
              verticalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.fillMaxWidth().weight(1f, fill = false)
            ) {
              if (pendingInvitations.isNotEmpty()) {
                item {
                  Text(
                    text = "Agency & BD Invitations (${pendingInvitations.size})",
                    color = LivoGold,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp
                  )
                }
                items(pendingInvitations, key = { "inv_${it.invitationId}" }) { inv ->
                  val sender = userById[inv.senderUserId]
                  val senderAvatar = sender?.photoBase64?.ifBlank { sender.avatarUrl }.orEmpty()
                  val panelTitle = remember(inv.panelType) {
                    runCatching { PanelType.valueOf(inv.panelType).displayName }.getOrElse { inv.panelType }
                  }
                  val isBusy = inv.invitationId in processingInviteIds

                  Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = themeState.elevatedCardColor),
                    border = BorderStroke(1.dp, LivoGold.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth().testTag("chat_invite_card_${inv.invitationId}")
                  ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(12.dp)) {
                      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                          contentAlignment = Alignment.Center,
                          modifier = Modifier.size(42.dp).clip(CircleShape).background(themeState.cardColor)
                        ) {
                          if (senderAvatar.isNotBlank()) {
                            LivoMediaImage(
                              model = senderAvatar,
                              contentDescription = inv.senderName,
                              contentScale = ContentScale.Crop,
                              modifier = Modifier.fillMaxSize()
                            )
                          } else {
                            Icon(Icons.Default.Person, contentDescription = null, tint = LivoGold, modifier = Modifier.size(22.dp))
                          }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                          Text(
                            text = "$panelTitle Invitation",
                            color = primaryText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                          )
                          Text(
                            text = "From: ${inv.senderName} (ID: ${inv.senderLivoId})",
                            color = LivoCyan,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                          )
                          if (inv.agencyName.isNotBlank()) {
                            Text(
                              text = "Agency: ${inv.agencyName}${if (inv.agencyCode.isNotBlank()) " (#${inv.agencyCode})" else ""}",
                              color = LivoGold,
                              fontSize = 11.sp
                            )
                          }
                        }
                      }

                      if (inv.note.isNotBlank()) {
                        Text(inv.note, color = secondaryText, fontSize = 12.sp)
                      }

                      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                          enabled = !isBusy,
                          onClick = {
                            processingInviteIds = processingInviteIds + inv.invitationId
                            coroutineScope.launch {
                              val res = repository.enterprise.respondToPanelInvitation(inv.invitationId, accept = false)
                              processingInviteIds = processingInviteIds - inv.invitationId
                              Toast.makeText(context, res.fold({ it }, { it.message ?: "Failed" }), Toast.LENGTH_SHORT).show()
                            }
                          },
                          border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.65f)),
                          modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                          Text("Reject", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Button(
                          enabled = !isBusy,
                          onClick = {
                            processingInviteIds = processingInviteIds + inv.invitationId
                            coroutineScope.launch {
                              val res = repository.enterprise.respondToPanelInvitation(inv.invitationId, accept = true)
                              processingInviteIds = processingInviteIds - inv.invitationId
                              Toast.makeText(context, res.fold({ it }, { it.message ?: "Failed" }), Toast.LENGTH_LONG).show()
                            }
                          },
                          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                          modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                          Text(if (isBusy) "..." else "Accept", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                      }
                    }
                  }
                }
              }

              if (notifications.isNotEmpty()) {
                item {
                  Text(
                    text = "System Notifications (${notifications.size})",
                    color = LivoCyan,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp)
                  )
                }
                items(notifications.take(40), key = { "notif_${it.id}" }) { notif ->
                  val hasLink = notif.targetType.isNotBlank() && notif.targetId.isNotBlank()
                  Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = themeState.elevatedCardColor),
                    border = BorderStroke(0.7.dp, if (!notif.isRead) LivoCyan.copy(alpha = 0.5f) else themeState.borderColor),
                    modifier = Modifier
                      .fillMaxWidth()
                      .then(
                        if (hasLink) {
                          Modifier.clickable {
                            showNotificationsDialog = false
                            onNotificationClick(notif)
                          }
                        } else Modifier
                      )
                  ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(12.dp)) {
                      Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                      ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                          Surface(shape = RoundedCornerShape(6.dp), color = AccentPurple.copy(alpha = 0.18f)) {
                            Text(
                              text = notif.type.ifBlank { "SYSTEM" },
                              color = AccentPurple,
                              fontSize = 9.sp,
                              fontWeight = FontWeight.Bold,
                              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                          }
                          Spacer(modifier = Modifier.width(6.dp))
                          Text(
                            text = notif.title,
                            color = primaryText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                          )
                        }
                        Text(
                          text = dateFormat.format(Date(notif.timestamp)),
                          color = secondaryText,
                          fontSize = 10.sp
                        )
                      }
                      Text(notif.content, color = secondaryText, fontSize = 12.sp)
                    }
                  }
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
private fun FriendSearchResultRow(
  user: UserEntity,
  onClick: () -> Unit
) {
  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface
  val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant
  val avatarSrc = user.photoBase64.ifBlank { user.avatarUrl }

  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(horizontal = 16.dp, vertical = 8.dp)
  ) {
    Box(
      contentAlignment = Alignment.BottomEnd,
      modifier = Modifier.size(46.dp)
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(46.dp)
          .clip(CircleShape)
          .background(themeState.elevatedCardColor)
      ) {
        if (!avatarSrc.isNullOrBlank()) {
          LivoMediaImage(
            model = avatarSrc,
            contentDescription = user.nickname,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
          )
        } else {
          Icon(
            imageVector = Icons.Default.Person,
            contentDescription = null,
            tint = secondaryText,
            modifier = Modifier.size(24.dp)
          )
        }
      }

      if (user.isOnline) {
        Box(
          modifier = Modifier
            .size(11.dp)
            .clip(CircleShape)
            .background(Color(0xFF10B981))
            .border(1.5.dp, themeState.screenContainerColor, CircleShape)
        )
      }
    }

    Spacer(modifier = Modifier.width(12.dp))

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = user.nickname,
        color = primaryText,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
      )
      Text(
        text = "MILO ID: ${user.livoId} • Lv.${user.level}",
        color = secondaryText,
        fontSize = 12.sp
      )
    }

    Button(
      onClick = onClick,
      colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
      shape = RoundedCornerShape(16.dp),
      modifier = Modifier.heightIn(min = 36.dp)
    ) {
      Text("Message", fontSize = 12.sp, color = Color.White)
    }
  }
}

@Composable
private fun ConversationItemRow(
  conversation: ConversationEntity,
  peerUser: UserEntity? = null,
  adminBadgeConfig: AdminBadgeConfigEntity? = null,
  isOnline: Boolean,
  onClick: () -> Unit
) {
  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface
  val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant
  val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(horizontal = 16.dp, vertical = 10.dp)
  ) {
    Box(
      contentAlignment = Alignment.BottomEnd,
      modifier = Modifier.size(56.dp)
    ) {
      UserAvatar(
        photoUrl = conversation.peerAvatar,
        frameUrl = peerUser?.activeFrameUrl,
        equippedFrameId = peerUser?.equippedFrameId,
        size = 52.dp
      )

      if (isOnline) {
        Box(
          modifier = Modifier
            .size(13.dp)
            .clip(CircleShape)
            .background(Color(0xFF10B981))
            .border(2.dp, themeState.screenContainerColor, CircleShape)
        )
      }
    }

    Spacer(modifier = Modifier.width(14.dp))

    Column(modifier = Modifier.weight(1f)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.weight(1f, fill = false)
        ) {
          Text(
            text = conversation.peerName,
            color = primaryText,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Spacer(modifier = Modifier.width(6.dp))
          AdminBadge(role = conversation.peerRole, badgeConfig = adminBadgeConfig, size = 16.dp)
          Spacer(modifier = Modifier.width(4.dp))
          RoleBadge(role = conversation.peerRole)
        }

        Text(
          text = timeFormat.format(Date(conversation.lastTimestamp)),
          color = secondaryText,
          fontSize = 11.sp,
          fontWeight = FontWeight.Medium
        )
      }

      Spacer(modifier = Modifier.height(4.dp))

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Text(
          text = conversation.lastMessage,
          color = if (conversation.unreadCount > 0) primaryText else secondaryText,
          fontSize = 13.sp,
          fontWeight = if (conversation.unreadCount > 0) FontWeight.SemiBold else FontWeight.Normal,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f)
        )

        if (conversation.unreadCount > 0) {
          Spacer(modifier = Modifier.width(8.dp))
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .defaultMinSize(minWidth = 19.dp, minHeight = 19.dp)
              .clip(CircleShape)
              .background(
                Brush.linearGradient(
                  listOf(
                    Color(0xFFEC4899),
                    Color(0xFFA855F7)
                  )
                )
              )
              .padding(horizontal = 5.dp)
          ) {
            Text(
              text = "${conversation.unreadCount}",
              color = Color.White,
              fontSize = 10.sp,
              fontWeight = FontWeight.Bold
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
  peerUserId: String,
  repository: LivoRepository,
  onOpenUserProfile: (UserEntity) -> Unit = {},
  onBackClick: () -> Unit
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  var peerUser by remember { mutableStateOf<UserEntity?>(null) }
  val messages by repository.observePrivateMessages(peerUserId).collectAsState(initial = emptyList())
  val currentUser by repository.currentUser.collectAsState()
  val mutualFriends by repository.observeMutualFriends().collectAsState(initial = null)
  val allBubbles by repository.managerAssets.observeAllBubbles().collectAsState(initial = emptyList())
  val adminBadgeCfg by repository.managerAssets.observeAdminBadgeConfig().collectAsState(initial = AdminBadgeConfigEntity())
  val bubblesById = remember(allBubbles) { allBubbles.associateBy { it.bubbleId } }
  var initialMutualCheck by remember(peerUserId) { mutableStateOf<Boolean?>(null) }

  var textInput by remember { mutableStateOf("") }
  var showGiftModal by remember { mutableStateOf(false) }
  var isSendingMedia by remember { mutableStateOf(false) }
  var fullscreenImageSource by remember { mutableStateOf<String?>(null) }

  // Voice recording state
  var isRecording by remember { mutableStateOf(false) }
  var recordingSeconds by remember { mutableStateOf(0) }
  var activeRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
  var activeRecordingFile by remember { mutableStateOf<File?>(null) }

  // Voice playback state
  var playingMessageId by remember { mutableStateOf<String?>(null) }
  var activePlayer by remember { mutableStateOf<MediaPlayer?>(null) }

  val listState = rememberLazyListState()
  val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface
  val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant
  val AccentPurple = MaterialTheme.colorScheme.primary

  LaunchedEffect(peerUserId) {
    peerUser = repository.getUserById(peerUserId)
    initialMutualCheck = repository.isMutualFriend(peerUserId)
    repository.markConversationRead(peerUserId)
  }

  LaunchedEffect(messages.size) {
    if (messages.isNotEmpty()) {
      listState.animateScrollToItem(messages.lastIndex)
    }
  }

  val isMutualFriend = remember(mutualFriends, initialMutualCheck, peerUserId) {
    mutualFriends?.any { it.id == peerUserId } ?: (initialMutualCheck ?: false)
  }
  val isCheckingMutual = mutualFriends == null && initialMutualCheck == null

  fun releaseRecorder(deleteFile: Boolean) {
    runCatching { activeRecorder?.stop() }
    runCatching { activeRecorder?.reset() }
    runCatching { activeRecorder?.release() }
    activeRecorder = null
    if (deleteFile) {
      runCatching { activeRecordingFile?.delete() }
      activeRecordingFile = null
    }
    isRecording = false
    recordingSeconds = 0
  }

  fun stopPlayback() {
    runCatching { activePlayer?.stop() }
    runCatching { activePlayer?.release() }
    activePlayer = null
    playingMessageId = null
  }

  fun finishAndSendVoice() {
    val file = activeRecordingFile
    val duration = recordingSeconds.coerceAtLeast(1)
    runCatching { activeRecorder?.stop() }
    runCatching { activeRecorder?.reset() }
    runCatching { activeRecorder?.release() }
    activeRecorder = null
    activeRecordingFile = null
    isRecording = false
    recordingSeconds = 0

    if (file != null && file.exists() && file.length() > 0L && isMutualFriend) {
      coroutineScope.launch {
        isSendingMedia = true
        val res = repository.sendPrivateVoiceMessage(peerUserId, file, duration)
        isSendingMedia = false
        runCatching { file.delete() }
        res.onFailure { err ->
          Toast.makeText(context, err.message ?: "Failed to send voice note", Toast.LENGTH_LONG).show()
        }
      }
    } else {
      runCatching { file?.delete() }
    }
  }

  fun startVoiceRecording() {
    if (!isMutualFriend || isSendingMedia) return
    stopPlayback()
    val outFile = File(context.cacheDir, "livo_voice_${System.currentTimeMillis()}.m4a")
    try {
      val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        MediaRecorder(context)
      } else {
        @Suppress("DEPRECATION")
        MediaRecorder()
      }
      recorder.apply {
        setAudioSource(MediaRecorder.AudioSource.MIC)
        setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        setAudioEncodingBitRate(32_000)
        setAudioSamplingRate(22_050)
        setOutputFile(outFile.absolutePath)
        prepare()
        start()
      }
      activeRecordingFile = outFile
      activeRecorder = recorder
      recordingSeconds = 0
      isRecording = true
    } catch (t: Throwable) {
      runCatching { outFile.delete() }
      Toast.makeText(context, "Unable to start microphone: ${t.message ?: "Error"}", Toast.LENGTH_SHORT).show()
    }
  }

  LaunchedEffect(isRecording) {
    if (isRecording) {
      while (isRecording && recordingSeconds < 20) {
        delay(1000L)
        recordingSeconds += 1
      }
      if (isRecording && recordingSeconds >= 20) {
        finishAndSendVoice()
      }
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      releaseRecorder(deleteFile = true)
      stopPlayback()
    }
  }

  val photoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null && isMutualFriend) {
      coroutineScope.launch {
        isSendingMedia = true
        val res = repository.sendPrivateImageMessage(peerUserId, uri)
        isSendingMedia = false
        res.onFailure { err ->
          Toast.makeText(context, err.message ?: "Failed to send photo", Toast.LENGTH_LONG).show()
        }
      }
    }
  }

  val audioPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    if (granted) {
      startVoiceRecording()
    } else {
      Toast.makeText(context, "Microphone permission is required for voice notes", Toast.LENGTH_SHORT).show()
    }
  }

  val peerAvatarSrc = peerUser?.photoBase64?.ifBlank { peerUser?.avatarUrl }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .clickable(enabled = peerUser != null) {
                peerUser?.let(onOpenUserProfile)
              }
              .testTag("chat_detail_peer_header")
          ) {
            Box(
              contentAlignment = Alignment.BottomEnd,
              modifier = Modifier.size(44.dp)
            ) {
              UserAvatar(
                photoUrl = peerAvatarSrc,
                frameUrl = peerUser?.activeFrameUrl,
                equippedFrameId = peerUser?.equippedFrameId,
                size = 40.dp
              )

              if (peerUser?.isOnline == true) {
                Box(
                  modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF10B981))
                    .border(1.5.dp, themeState.topBarContainerColor, CircleShape)
                )
              }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                  text = peerUser?.nickname ?: "Chat",
                  color = primaryText,
                  fontWeight = FontWeight.Bold,
                  fontSize = 15.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                peerUser?.let { p ->
                  AdminBadge(role = p.role, badgeConfig = adminBadgeCfg, size = 16.dp)
                }
              }
              Text(
                text = if (peerUser?.isOnline == true) "Online • ID: ${peerUser?.livoId ?: 0}"
                else "Offline • ID: ${peerUser?.livoId ?: 0}",
                color = if (peerUser?.isOnline == true) Color(0xFF10B981) else secondaryText,
                fontSize = 11.sp
              )
            }
          }
        },
        navigationIcon = {
          IconButton(onClick = onBackClick) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = primaryText)
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = themeState.topBarContainerColor)
      )
    },
    bottomBar = {
      Surface(
        color = themeState.bottomBarColor,
        border = BorderStroke(0.6.dp, themeState.borderColor),
        modifier = Modifier.fillMaxWidth()
      ) {
        if (!isCheckingMutual && !isMutualFriend) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
              .fillMaxWidth()
              .navigationBarsPadding()
              .padding(horizontal = 16.dp, vertical = 14.dp)
              .testTag("chat_mutual_follow_blocked_banner")
          ) {
            Icon(
              imageVector = Icons.Default.Lock,
              contentDescription = null,
              tint = LivoRose,
              modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Messaging is only available while you follow each other.",
              color = LivoRose,
              fontSize = 13.sp,
              fontWeight = FontWeight.SemiBold,
              textAlign = TextAlign.Center
            )
          }
        } else if (isRecording) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
              .fillMaxWidth()
              .navigationBarsPadding()
              .padding(horizontal = 12.dp, vertical = 10.dp)
          ) {
            IconButton(
              onClick = { releaseRecorder(deleteFile = true) },
              modifier = Modifier.size(48.dp)
            ) {
              Icon(Icons.Default.Delete, contentDescription = "Cancel Voice Note", tint = LivoRose)
            }

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Box(
                modifier = Modifier
                  .size(10.dp)
                  .clip(CircleShape)
                  .background(Color(0xFFEF4444))
              )
              Text(
                text = "Recording voice... ${recordingSeconds}s / 20s",
                color = primaryText,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp
              )
            }

            Button(
              onClick = { finishAndSendVoice() },
              shape = RoundedCornerShape(22.dp),
              colors = ButtonDefaults.buttonColors(containerColor = AccentPurple),
              modifier = Modifier.heightIn(min = 48.dp)
            ) {
              Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send Voice Note", tint = Color.White, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Send", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
          }
        } else {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .navigationBarsPadding()
              .padding(horizontal = 8.dp, vertical = 8.dp)
          ) {
            IconButton(
              enabled = isMutualFriend && !isSendingMedia,
              onClick = {
                photoPickerLauncher.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
              },
              modifier = Modifier
                .size(48.dp)
                .testTag("chat_pick_image_button")
            ) {
              Icon(
                imageVector = Icons.Default.Image,
                contentDescription = "Send Photo",
                tint = AccentPurple,
                modifier = Modifier.size(22.dp)
              )
            }

            IconButton(
              enabled = isMutualFriend && !isSendingMedia,
              onClick = {
                val hasMic = ContextCompat.checkSelfPermission(
                  context,
                  Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (hasMic) {
                  startVoiceRecording()
                } else {
                  audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
              },
              modifier = Modifier
                .size(48.dp)
                .testTag("chat_record_voice_button")
            ) {
              Icon(
                imageVector = Icons.Default.Mic,
                contentDescription = "Record Voice Note",
                tint = Color(0xFFEC4899),
                modifier = Modifier.size(22.dp)
              )
            }

            OutlinedTextField(
              value = textInput,
              onValueChange = { textInput = it },
              enabled = isMutualFriend,
              placeholder = { Text("Message friend...", color = secondaryText, fontSize = 13.sp) },
              singleLine = true,
              shape = RoundedCornerShape(22.dp),
              colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = themeState.elevatedCardColor,
                unfocusedContainerColor = themeState.elevatedCardColor,
                focusedBorderColor = AccentPurple,
                unfocusedBorderColor = themeState.borderColor,
                focusedTextColor = primaryText,
                unfocusedTextColor = primaryText
              ),
              modifier = Modifier.weight(1f)
            )

            Spacer(modifier = Modifier.width(4.dp))

            IconButton(
              enabled = isMutualFriend && !isSendingMedia,
              onClick = { showGiftModal = true },
              modifier = Modifier.size(48.dp)
            ) {
              Text("🎁", fontSize = 20.sp)
            }

            IconButton(
              enabled = isMutualFriend && !isSendingMedia,
              onClick = {
                if (textInput.isNotBlank()) {
                  val textToSend = textInput
                  textInput = ""
                  coroutineScope.launch {
                    val res = repository.sendPrivateMessage(peerUserId, textToSend)
                    res.onFailure { err ->
                      Toast.makeText(context, err.message ?: "Unable to send message", Toast.LENGTH_SHORT).show()
                    }
                  }
                }
              },
              modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(
                  Brush.linearGradient(
                    listOf(
                      Color(0xFF9333EA),
                      Color(0xFFEC4899)
                    )
                  )
                )
                .testTag("chat_send_text_button")
            ) {
              if (isSendingMedia) {
                CircularProgressIndicator(
                  color = Color.White,
                  strokeWidth = 2.dp,
                  modifier = Modifier.size(18.dp)
                )
              } else {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.Send,
                  contentDescription = "Send",
                  tint = Color.White,
                  modifier = Modifier.size(20.dp)
                )
              }
            }
          }
        }
      }
    },
    containerColor = themeState.screenContainerColor
  ) { innerPadding ->
    LazyColumn(
      state = listState,
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
    ) {
      items(messages, key = { it.id }) { msg ->
        val isMe = msg.senderId == currentUser?.id
        val isPlayingThis = playingMessageId == msg.id
        val senderBubble = if (isMe) {
          currentUser?.chatBubbleId?.takeIf { it.isNotBlank() }?.let {
            bubblesById[it] ?: com.example.ui.screens.vip.VipTierThemes.syntheticChatBubble(it)
          }
        } else {
          peerUser?.chatBubbleId?.takeIf { it.isNotBlank() }?.let {
            bubblesById[it] ?: com.example.ui.screens.vip.VipTierThemes.syntheticChatBubble(it)
          }
        }
        PrivateMessageBubble(
          msg = msg,
          isMe = isMe,
          customBubble = senderBubble,
          isPlayingVoice = isPlayingThis,
          timeText = timeFormat.format(Date(msg.timestamp)),
          onImageClick = { imgSrc -> fullscreenImageSource = imgSrc },
          onVoiceToggle = {
            if (isPlayingThis) {
              stopPlayback()
            } else {
              stopPlayback()
              coroutineScope.launch {
                val audioFile = withContext(Dispatchers.IO) {
                  LivoImageProcessor.decodeBase64AudioToFile(context, msg.mediaData, msg.id)
                }
                if (audioFile == null || !audioFile.exists()) {
                  Toast.makeText(context, "Unable to play voice note", Toast.LENGTH_SHORT).show()
                } else {
                  try {
                    val player = MediaPlayer().apply {
                      setDataSource(audioFile.absolutePath)
                      prepare()
                      setOnCompletionListener {
                        stopPlayback()
                      }
                      start()
                    }
                    activePlayer = player
                    playingMessageId = msg.id
                  } catch (t: Throwable) {
                    stopPlayback()
                    Toast.makeText(context, "Audio playback error: ${t.message}", Toast.LENGTH_SHORT).show()
                  }
                }
              }
            }
          }
        )
      }
    }
  }

  if (fullscreenImageSource != null) {
    Dialog(onDismissRequest = { fullscreenImageSource = null }) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(16.dp))
          .background(Color.Black)
      ) {
        LivoMediaImage(
          model = fullscreenImageSource,
          contentDescription = "Full image preview",
          contentScale = ContentScale.Fit,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 240.dp, max = 520.dp)
        )
        IconButton(
          onClick = { fullscreenImageSource = null },
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(8.dp)
            .size(48.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.6f))
        ) {
          Icon(Icons.Default.Close, contentDescription = "Close Preview", tint = Color.White)
        }
      }
    }
  }

  if (showGiftModal && peerUser != null && isMutualFriend) {
    GiftSendingModalSheet(
      targetUser = peerUser!!,
      repository = repository,
      onDismiss = { showGiftModal = false },
      onGiftSent = { name, count, cost ->
        coroutineScope.launch {
          repository.sendPrivateMessage(peerUserId, "Sent ${count}x $name (${String.format("%,d", cost)} 🪙)! 🎁")
        }
      }
    )
  }
}

@Composable
private fun PrivateMessageBubble(
  msg: PrivateMessageEntity,
  isMe: Boolean,
  customBubble: ChatBubbleEntity? = null,
  isPlayingVoice: Boolean,
  timeText: String,
  onImageClick: (String) -> Unit,
  onVoiceToggle: () -> Unit
) {
  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface
  val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant
  val isTextMessage = msg.mediaType.uppercase(Locale.US) !in listOf("IMAGE", "VOICE")

  BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
    val responsiveMaxWidth = (maxWidth * 0.84f).coerceAtLeast(180.dp)
    Row(
      horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start,
      modifier = Modifier.fillMaxWidth()
    ) {
      if (isTextMessage && customBubble != null) {
        NinePatchChatBubble(
          bubble = customBubble,
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 11.dp),
          modifier = Modifier.widthIn(min = 64.dp, max = responsiveMaxWidth)
        ) { resolvedTextColor ->
          Column {
            Text(
              text = msg.content,
              color = resolvedTextColor,
              fontSize = 14.sp,
              lineHeight = 20.sp,
              softWrap = true
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.End,
              modifier = Modifier.align(Alignment.End)
            ) {
              Text(
                text = timeText,
                color = resolvedTextColor.copy(alpha = 0.78f),
                fontSize = 10.sp
              )
              if (isMe) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                  imageVector = Icons.Default.DoneAll,
                  contentDescription = "Delivered",
                  tint = resolvedTextColor.copy(alpha = 0.9f),
                  modifier = Modifier.size(13.dp)
                )
              }
            }
          }
        }
        return@Row
      }

      Surface(
        shape = RoundedCornerShape(
          topStart = 16.dp,
          topEnd = 16.dp,
          bottomStart = if (isMe) 16.dp else 2.dp,
          bottomEnd = if (isMe) 2.dp else 16.dp
        ),
        color = if (isMe) Color(0xFF9333EA) else themeState.cardColor,
        border = if (isMe) null else BorderStroke(0.6.dp, themeState.borderColor),
        modifier = Modifier.widthIn(min = 64.dp, max = responsiveMaxWidth)
      ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
        when (msg.mediaType.uppercase(Locale.US)) {
          "IMAGE" -> {
            val imgSrc = msg.mediaData.ifBlank { msg.content }
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 140.dp, max = 230.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black.copy(alpha = 0.25f))
                .clickable { onImageClick(imgSrc) }
            ) {
              LivoMediaImage(
                model = imgSrc,
                contentDescription = "Photo message",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
              )
            }
            if (msg.content.isNotBlank() && !msg.content.startsWith("data:") && msg.content != "📷 Photo") {
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = msg.content,
                color = if (isMe) Color.White else primaryText,
                fontSize = 13.sp
              )
            }
          }

          "VOICE" -> {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onVoiceToggle)
                .padding(vertical = 2.dp)
            ) {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .size(40.dp)
                  .clip(CircleShape)
                  .background(if (isMe) Color.White.copy(alpha = 0.2f) else LivoViolet.copy(alpha = 0.2f))
              ) {
                Icon(
                  imageVector = if (isPlayingVoice) Icons.Default.Pause else Icons.Default.PlayArrow,
                  contentDescription = if (isPlayingVoice) "Pause Voice Note" else "Play Voice Note",
                  tint = if (isMe) Color.White else LivoViolet,
                  modifier = Modifier.size(22.dp)
                )
              }
              Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                  text = if (isPlayingVoice) "Playing voice note..." else "Voice message",
                  color = if (isMe) Color.White else primaryText,
                  fontSize = 13.sp,
                  fontWeight = FontWeight.SemiBold
                )
                Text(
                  text = "${msg.durationSec.coerceAtLeast(1)}s • AAC Audio",
                  color = if (isMe) Color(0xFFE9D5FF) else secondaryText,
                  fontSize = 11.sp
                )
              }
            }
          }

          else -> {
            Text(
              text = msg.content,
              color = if (isMe) Color.White else primaryText,
              fontSize = 14.sp,
              lineHeight = 20.sp,
              softWrap = true
            )
          }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.End,
          modifier = Modifier.align(Alignment.End)
        ) {
          Text(
            text = timeText,
            color = if (isMe) Color(0xFFE9D5FF) else secondaryText,
            fontSize = 10.sp
          )
          if (isMe) {
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
              imageVector = Icons.Default.DoneAll,
              contentDescription = "Delivered",
              tint = if (msg.isRead) Color(0xFF67E8F9) else Color(0xFFE9D5FF),
              modifier = Modifier.size(13.dp)
            )
          }
        }
        }
      }
    }
  }
}
