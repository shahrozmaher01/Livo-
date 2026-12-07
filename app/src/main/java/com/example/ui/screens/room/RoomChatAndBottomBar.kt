package com.example.ui.screens.room

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.ui.components.CpLevelBadge
import com.example.ui.components.VipBadgePill
import com.example.ui.components.vipNameColor
import com.example.ui.theme.*

@Composable
fun RoomChatStream(
  messages: List<RoomMessageEntity>,
  listState: LazyListState,
  vipLevelsById: Map<String, Int> = emptyMap(),
  cpLevelsById: Map<String, Int> = emptyMap(),
  modifier: Modifier = Modifier,
  onMessageClick: (RoomMessageEntity) -> Unit,
  onSenderClick: (String) -> Unit
) {
  LazyColumn(
    state = listState,
    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("room_chat_list")
  ) {
    items(messages, key = { it.id }) { msg ->
      when (msg.messageType) {
        "GIFT" -> {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color.Transparent,
            modifier = Modifier
              .background(
                Brush.horizontalGradient(listOf(Color(0x997C3AED), Color(0x99F43F5E))),
                RoundedCornerShape(12.dp)
              )
              .clickable { onMessageClick(msg) }
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
              Text(text = msg.giftIcon ?: "🎁", fontSize = 16.sp)
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "${msg.senderName} ${msg.content}",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }
        }
        "JOIN", "LEAVE", "SYSTEM" -> {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0x6612152A)
          ) {
            Text(
              text = if (msg.messageType == "SYSTEM") msg.content else "${msg.senderName} ${msg.content}",
              color = if (msg.messageType == "JOIN") LivoCyanLight else TextTertiary,
              fontSize = 11.sp,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
          }
        }
        "ANNOUNCEMENT" -> {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0x44F59E0B),
            border = BorderStroke(0.7.dp, LivoGold.copy(alpha = 0.5f)),
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onMessageClick(msg) }
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
              Icon(Icons.Default.Campaign, contentDescription = null, tint = LivoGold, modifier = Modifier.size(14.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = msg.content,
                color = LivoGoldLight,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }
        }
        "STICKER" -> {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0x88141830),
            modifier = Modifier.clickable { onMessageClick(msg) }
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
              Text(
                text = "${msg.senderName}:",
                color = LivoCyanLight,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                modifier = Modifier.clickable {
                  msg.senderId?.let(onSenderClick)
                }
              )
              Spacer(modifier = Modifier.width(8.dp))
              val stickerEmoji = RoomStickersCatalog.stickers.find { it.code == msg.stickerCode }?.emoji ?: msg.content
              Text(text = stickerEmoji, fontSize = 28.sp)
              Spacer(modifier = Modifier.width(6.dp))
              val label = RoomStickersCatalog.stickers.find { it.code == msg.stickerCode }?.label.orEmpty()
              if (label.isNotBlank()) {
                Text(label, color = TextSecondary, fontSize = 11.sp)
              }
            }
          }
        }
        else -> {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (msg.isPinned) Color(0x88241C4A) else Color(0x880B0E1E),
            border = if (msg.isPinned) BorderStroke(0.7.dp, LivoVioletLight) else null,
            modifier = Modifier.clickable { onMessageClick(msg) }
          ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
              if (!msg.replyToSenderName.isNullOrBlank()) {
                Surface(
                  shape = RoundedCornerShape(6.dp),
                  color = Color(0x551F2937),
                  modifier = Modifier.padding(bottom = 4.dp)
                ) {
                  Text(
                    text = "Reply @${msg.replyToSenderName}: ${msg.replyToPreview.orEmpty()}",
                    color = TextTertiary,
                    fontSize = 10.sp,
                    fontStyle = FontStyle.Italic,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                  )
                }
              }
              val senderVipLevel = msg.senderId?.let { vipLevelsById[it] } ?: 0
              val senderCpLevel = msg.senderId?.let { cpLevelsById[it] } ?: 1
              Row(verticalAlignment = Alignment.CenterVertically) {
                if (msg.isPinned) {
                  Icon(Icons.Default.PushPin, contentDescription = null, tint = LivoGold, modifier = Modifier.size(11.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                }
                if (senderVipLevel > 0) {
                  VipBadgePill(vipLevel = senderVipLevel, compact = true)
                  Spacer(modifier = Modifier.width(4.dp))
                }
                if (senderCpLevel >= 2) {
                  CpLevelBadge(cpLevel = senderCpLevel, compact = true)
                  Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                  text = "${msg.senderName}: ",
                  color = vipNameColor(senderVipLevel, LivoGoldLight),
                  fontWeight = FontWeight.Bold,
                  fontSize = 12.sp,
                  modifier = Modifier.clickable { msg.senderId?.let(onSenderClick) }
                )
                Text(
                  text = msg.content,
                  color = Color.White,
                  fontSize = 12.sp
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun RoomBottomControlBar(
  messageInput: String,
  onMessageInputChange: (String) -> Unit,
  replyTarget: RoomMessageEntity?,
  onClearReply: () -> Unit,
  audienceForMention: List<RoomParticipantEntity>,
  isMuted: Boolean,
  canChat: Boolean,
  chatDisabledHint: String?,
  onToggleMic: () -> Unit,
  onSendMessage: () -> Unit,
  onSendEmojiOrSticker: (emoji: String, isSticker: Boolean, stickerCode: String?) -> Unit,
  onOpenGiftSheet: () -> Unit,
  onOpenGamesSheet: () -> Unit = {},
  onOpenMoreOptions: () -> Unit
) {
  var showEmojiTray by remember { mutableStateOf(false) }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .background(Color(0xDD060813))
      .navigationBarsPadding()
      .imePadding()
  ) {
    // @Mention helper when user types "@"
    val showMentionStrip = messageInput.endsWith("@") && audienceForMention.isNotEmpty()
    AnimatedVisibility(visible = showMentionStrip) {
      LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        items(audienceForMention, key = { it.userId }) { p ->
          AssistChip(
            onClick = { onMessageInputChange("$messageInput${p.userName} ") },
            label = { Text("@${p.userName}", color = LivoCyanLight, fontSize = 11.sp) }
          )
        }
      }
    }

    // Active Reply Preview
    if (replyTarget != null) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
          .fillMaxWidth()
          .background(Color(0xFF151932))
          .padding(horizontal = 14.dp, vertical = 5.dp)
      ) {
        Text(
          text = "Replying to ${replyTarget.senderName}: ${replyTarget.content}",
          color = LivoCyanLight,
          fontSize = 11.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onClearReply, modifier = Modifier.size(28.dp)) {
          Icon(Icons.Default.Close, contentDescription = "Cancel Reply", tint = TextSecondary, modifier = Modifier.size(16.dp))
        }
      }
    }

    // Emoji & Sticker Picker Tray
    AnimatedVisibility(visible = showEmojiTray) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .background(Color(0xFF0E1225))
          .padding(horizontal = 12.dp, vertical = 8.dp)
      ) {
        Text("Quick Emojis", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(4.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          val quickEmojis = listOf("❤️", "🔥", "👏", "😂", "🥳", "👑", "🎶", "✨", "🙌", "😍")
          items(quickEmojis) { em ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = DarkSurfaceCard,
              modifier = Modifier.clickable {
                onSendEmojiOrSticker(em, false, null)
                showEmojiTray = false
              }
            ) {
              Text(em, fontSize = 22.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
            }
          }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text("Room Stickers", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(4.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(RoomStickersCatalog.stickers, key = { it.code }) { st ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = LivoViolet.copy(alpha = 0.22f),
              border = BorderStroke(0.7.dp, LivoViolet.copy(alpha = 0.5f)),
              modifier = Modifier.clickable {
                onSendEmojiOrSticker(st.emoji, true, st.code)
                showEmojiTray = false
              }
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
              ) {
                Text(st.emoji, fontSize = 22.sp)
                Text(st.label, color = Color.White, fontSize = 9.sp)
              }
            }
          }
        }
      }
    }

    // Bottom Control Row (Mic, Chat, Emoji/Sticker, Gift, More Options)
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
      // Mic Toggle (48dp touch target)
      IconButton(
        onClick = onToggleMic,
        modifier = Modifier
          .size(48.dp)
          .clip(CircleShape)
          .background(if (isMuted) DarkSurfaceElevated else SpeakingGreen)
          .testTag("room_mic_button")
      ) {
        Icon(
          imageVector = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
          contentDescription = if (isMuted) "Unmute Mic" else "Mute Mic",
          tint = Color.White
        )
      }

      // Chat Input Field + Send
      OutlinedTextField(
        value = messageInput,
        onValueChange = onMessageInputChange,
        enabled = canChat,
        placeholder = {
          Text(
            text = if (canChat) "Say something..." else (chatDisabledHint ?: "Chat restricted"),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        },
        singleLine = true,
        shape = RoundedCornerShape(24.dp),
        trailingIcon = {
          if (messageInput.isNotBlank() && canChat) {
            IconButton(
              onClick = onSendMessage,
              modifier = Modifier.testTag("room_send_button")
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.Send,
                contentDescription = "Send Message",
                tint = LivoCyan
              )
            }
          }
        },
        colors = OutlinedTextFieldDefaults.colors(
          focusedContainerColor = DarkSurfaceElevated,
          unfocusedContainerColor = DarkSurfaceElevated,
          disabledContainerColor = DarkSurfaceCard,
          focusedBorderColor = LivoViolet,
          unfocusedBorderColor = Color.Transparent
        ),
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 48.dp)
          .testTag("room_chat_input")
      )

      // Emoji & Sticker Button
      IconButton(
        onClick = { showEmojiTray = !showEmojiTray },
        modifier = Modifier
          .size(48.dp)
          .clip(CircleShape)
          .background(if (showEmojiTray) LivoViolet else DarkSurfaceElevated)
          .testTag("room_emoji_sticker_button")
      ) {
        Icon(
          imageVector = Icons.Default.EmojiEmotions,
          contentDescription = "Emojis and Stickers",
          tint = if (showEmojiTray) Color.White else LivoGoldLight
        )
      }

      // Virtual Gift Button
      IconButton(
        onClick = onOpenGiftSheet,
        modifier = Modifier
          .size(48.dp)
          .clip(CircleShape)
          .background(LivoRose)
          .testTag("room_gift_button")
      ) {
        Text("🎁", fontSize = 19.sp)
      }

      // Room Games Button
      IconButton(
        onClick = onOpenGamesSheet,
        modifier = Modifier
          .size(48.dp)
          .clip(CircleShape)
          .background(Color(0xFF1A2246))
          .testTag("room_games_button")
      ) {
        Icon(
          imageVector = Icons.Default.SportsEsports,
          contentDescription = "Room Games",
          tint = LivoGold
        )
      }

      // More Options Button
      IconButton(
        onClick = onOpenMoreOptions,
        modifier = Modifier
          .size(48.dp)
          .clip(CircleShape)
          .background(DarkSurfaceElevated)
          .testTag("room_bottom_more_button")
      ) {
        Icon(
          imageVector = Icons.Default.GridView,
          contentDescription = "More Room Options",
          tint = Color.White
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatMessageOptionsSheet(
  message: RoomMessageEntity,
  currentUserId: String?,
  canDeleteOthers: Boolean,
  canPin: Boolean,
  onDismiss: () -> Unit,
  onReply: (RoomMessageEntity) -> Unit,
  onMention: (String) -> Unit,
  onCopy: (String) -> Unit,
  onDelete: (String) -> Unit,
  onTogglePin: (String) -> Unit,
  onReportMessage: (RoomMessageEntity) -> Unit
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = DarkSurfaceElevated
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
      Text(
        text = "${message.senderName}: ${message.content}",
        color = Color.White,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )
      HorizontalDivider(color = DarkSurfaceBorder)

      ChatMenuRow("Reply to Message", Icons.Default.Reply, LivoCyanLight) {
        onReply(message)
        onDismiss()
      }
      ChatMenuRow("Mention @${message.senderName}", Icons.Default.AlternateEmail, LivoVioletLight) {
        onMention(message.senderName)
        onDismiss()
      }
      ChatMenuRow("Copy Text", Icons.Default.ContentCopy, Color.White) {
        onCopy(message.content)
        onDismiss()
      }
      if (canPin) {
        ChatMenuRow(
          label = if (message.isPinned) "Unpin Message" else "Pin Message",
          icon = Icons.Default.PushPin,
          tint = LivoGold
        ) {
          onTogglePin(message.id)
          onDismiss()
        }
      }
      if (message.senderId == currentUserId || canDeleteOthers) {
        ChatMenuRow("Delete Message", Icons.Default.Delete, LivoRose) {
          onDelete(message.id)
          onDismiss()
        }
      }
      if (message.senderId != currentUserId) {
        ChatMenuRow("Report Message", Icons.Default.Flag, LivoRose) {
          onReportMessage(message)
          onDismiss()
        }
      }
      Spacer(modifier = Modifier.height(10.dp))
    }
  }
}

@Composable
private fun ChatMenuRow(
  label: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  tint: Color,
  onClick: () -> Unit
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 10.dp, vertical = 10.dp)
  ) {
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    Spacer(modifier = Modifier.width(12.dp))
    Text(label, color = Color.White, fontWeight = FontWeight.Medium, fontSize = 14.sp)
  }
}
