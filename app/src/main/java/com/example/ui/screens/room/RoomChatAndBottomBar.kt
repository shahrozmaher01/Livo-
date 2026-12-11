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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.ui.components.CpLevelBadge
import com.example.ui.components.LivoMediaImage
import com.example.ui.components.VipBadgePill
import com.example.ui.components.vipNameColor
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RoomChatStream(
  messages: List<RoomMessageEntity>,
  listState: LazyListState,
  vipLevelsById: Map<String, Int> = emptyMap(),
  activeCpLevelsByUserId: Map<String, Int> = emptyMap(),
  usersById: Map<String, UserEntity> = emptyMap(),
  bubblesByUser: Map<String, ChatBubbleEntity> = emptyMap(),
  badgesByUser: Map<String, List<CustomBadgeEntity>> = emptyMap(),
  modifier: Modifier = Modifier,
  onMessageClick: (RoomMessageEntity) -> Unit,
  onSenderClick: (String) -> Unit,
  onMentionClick: (String) -> Unit = {}
) {
  val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
  var pageSize by remember { mutableStateOf(50) }
  val visibleMessages = remember(messages, pageSize) {
    if (messages.size > pageSize) messages.takeLast(pageSize) else messages
  }
  val hasEarlier = messages.size > visibleMessages.size

  LazyColumn(
    state = listState,
    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("room_chat_list")
  ) {
    if (messages.isEmpty()) {
      item(key = "chat_empty_state") {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = Color(0x660B0E1E),
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
        ) {
          Text(
            text = "No messages yet. Say hello to start chatting!",
            color = Color(0xFFCBD5E1),
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
          )
        }
      }
    } else {
      if (hasEarlier) {
        item(key = "load_earlier_chat") {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
          ) {
            TextButton(onClick = { pageSize += 50 }) {
              Text(
                text = "Load earlier messages (${messages.size - visibleMessages.size} more)",
                color = LivoCyanLight,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
              )
            }
          }
        }
      }
      items(visibleMessages, key = { it.id }) { msg ->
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
          val senderBubble = msg.senderId?.let { bubblesByUser[it] }
          val senderBadges = msg.senderId?.let { badgesByUser[it] }.orEmpty()
          val senderLivoId = msg.senderLivoId ?: msg.senderId?.let { usersById[it]?.livoId }
          val bubbleBg = when {
            msg.isPinned -> Color(0x88241C4A)
            senderBubble != null -> Color(senderBubble.bgColorHex)
            else -> Color(0x880B0E1E)
          }
          val bubbleBorder = when {
            msg.isPinned -> BorderStroke(0.7.dp, LivoVioletLight)
            senderBubble != null -> BorderStroke(0.8.dp, Color(senderBubble.borderColorHex).copy(alpha = 0.7f))
            else -> null
          }
          val textTint = senderBubble?.let { Color(it.textColorHex) } ?: Color.White

          Surface(
            shape = RoundedCornerShape(14.dp),
            color = bubbleBg,
            border = bubbleBorder,
            modifier = Modifier
              .fillMaxWidth(0.95f)
              .clickable { onMessageClick(msg) }
          ) {
            Row(
              verticalAlignment = Alignment.Top,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
              val avatarSrc = msg.senderAvatar.orEmpty().ifBlank {
                msg.senderId?.let { usersById[it]?.avatarUrl }.orEmpty()
              }
              if (avatarSrc.isNotBlank()) {
                LivoMediaImage(
                  model = avatarSrc,
                  contentDescription = msg.senderName,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable { msg.senderId?.let(onSenderClick) }
                )
              } else {
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(LivoViolet.copy(alpha = 0.35f))
                    .clickable { msg.senderId?.let(onSenderClick) }
                ) {
                  Text(
                    text = msg.senderName.take(1).uppercase(),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                  )
                }
              }

              Spacer(modifier = Modifier.width(8.dp))

              Column(modifier = Modifier.weight(1f)) {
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
                val senderCpLevel = msg.senderId?.let { activeCpLevelsByUserId[it] }
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                  if (msg.isPinned) {
                    Icon(Icons.Default.PushPin, contentDescription = null, tint = LivoGold, modifier = Modifier.size(11.dp))
                  }
                  if (senderVipLevel > 0) {
                    VipBadgePill(vipLevel = senderVipLevel, compact = true)
                  }
                  if (senderCpLevel != null && senderCpLevel >= 1) {
                    CpLevelBadge(cpLevel = senderCpLevel, compact = true)
                  }
                  senderBadges.take(2).forEach { b ->
                    Text(b.iconEmoji, fontSize = 10.sp)
                  }
                  Text(
                    text = msg.senderName,
                    color = vipNameColor(senderVipLevel, LivoGoldLight),
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { msg.senderId?.let(onSenderClick) }
                  )
                  if (senderLivoId != null && senderLivoId > 0L) {
                    Text(
                      text = "ID:$senderLivoId",
                      color = LivoCyanLight.copy(alpha = 0.78f),
                      fontSize = 9.sp,
                      maxLines = 1
                    )
                  }
                  Spacer(modifier = Modifier.weight(1f))
                  Text(
                    text = timeFmt.format(Date(msg.timestamp)),
                    color = TextTertiary,
                    fontSize = 9.sp
                  )
                }

                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = msg.content,
                  color = textTint,
                  fontSize = 12.sp,
                  lineHeight = 16.sp
                )
                val mentions = remember(msg.content) {
                  Regex("@([A-Za-z0-9_]+)").findAll(msg.content).map { it.groupValues[1] }.toList()
                }
                if (mentions.isNotEmpty()) {
                  Spacer(modifier = Modifier.height(4.dp))
                  LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(mentions.distinct()) { mentionHandle ->
                      Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = LivoCyan.copy(alpha = 0.2f),
                        modifier = Modifier.clickable { onMentionClick(mentionHandle) }
                      ) {
                        Text(
                          text = "@$mentionHandle",
                          color = LivoCyanLight,
                          fontSize = 10.sp,
                          fontWeight = FontWeight.Bold,
                          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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
  isSpeakerMuted: Boolean = false,
  canChat: Boolean,
  chatDisabledHint: String?,
  customEmojis: List<CustomEmojiEntity> = emptyList(),
  userVipLevel: Int = 0,
  onToggleMic: () -> Unit,
  onToggleSpeakerMute: () -> Unit = {},
  onSendMessage: () -> Unit,
  onSendEmojiOrSticker: (emoji: String, isSticker: Boolean, stickerCode: String?) -> Unit,
  onSelectCustomEmoji: (CustomEmojiEntity) -> Unit = {},
  onOpenGiftSheet: () -> Unit,
  onOpenGamesSheet: () -> Unit = {}
) {
  var showEmojiTray by remember { mutableStateOf(false) }
  var selectedEmojiCat by remember { mutableStateOf("ALL") }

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

    // Emoji & Sticker Picker Tray (including Custom Manager Emojis)
    AnimatedVisibility(visible = showEmojiTray) {
      val emojiCategories = remember {
        listOf("ALL", "LOVE", "FUNNY", "HAPPY", "SAD", "ANGRY", "ANIMALS", "SPECIAL", "VIP", "ANIMATED")
      }
      val visibleCustomEmojis = remember(customEmojis, selectedEmojiCat) {
        customEmojis.filter { e ->
          e.isEnabled && (selectedEmojiCat == "ALL" || e.category.equals(selectedEmojiCat, ignoreCase = true))
        }
      }
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .background(Color(0xFF0E1225))
          .padding(horizontal = 12.dp, vertical = 8.dp)
      ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(emojiCategories) { cat ->
            FilterChip(
              selected = selectedEmojiCat == cat,
              onClick = { selectedEmojiCat = cat },
              label = { Text(cat, fontSize = 10.sp) }
            )
          }
        }
        Spacer(modifier = Modifier.height(6.dp))
        if (visibleCustomEmojis.isNotEmpty()) {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(visibleCustomEmojis, key = { it.emojiId }) { em ->
              val lockedByVip = em.accessType == "VIP" && userVipLevel < em.minVipLevel.coerceAtLeast(1)
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (lockedByVip) Color(0xFF1E1B2E) else DarkSurfaceCard,
                border = if (em.accessType != "FREE") BorderStroke(0.7.dp, LivoGold.copy(alpha = 0.6f)) else null,
                modifier = Modifier.clickable {
                  onSelectCustomEmoji(em)
                  if (!lockedByVip) showEmojiTray = false
                }
              ) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                  if (em.mediaUrl.isNotBlank()) {
                    LivoMediaImage(
                      model = em.mediaUrl,
                      contentDescription = em.name,
                      modifier = Modifier.size(26.dp)
                    )
                  } else {
                    Text(em.fallbackUnicode, fontSize = 22.sp)
                  }
                  if (em.accessType != "FREE") {
                    Text(
                      text = if (em.accessType == "VIP") "VIP" else "${em.coinPrice}🪙",
                      color = LivoGoldLight,
                      fontSize = 8.sp,
                      fontWeight = FontWeight.Bold
                    )
                  }
                }
              }
            }
          }
        } else {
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

    // Bottom Control Row (Mic, Speaker, Chat, Emoji/Sticker, Gift, Games, More)
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp, vertical = 8.dp)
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

      // Speaker Mute Toggle (Double Mute system - independent from Mic)
      IconButton(
        onClick = onToggleSpeakerMute,
        modifier = Modifier
          .size(48.dp)
          .clip(CircleShape)
          .background(if (isSpeakerMuted) LivoRose.copy(alpha = 0.85f) else DarkSurfaceElevated)
          .testTag("room_speaker_button")
      ) {
        Icon(
          imageVector = if (isSpeakerMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
          contentDescription = if (isSpeakerMuted) "Unmute Speaker" else "Mute Speaker",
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
  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = themeState.elevatedCardColor
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
      Text(
        text = "${message.senderName}: ${message.content}",
        color = primaryText,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )
      HorizontalDivider(color = themeState.borderColor)

      ChatMenuRow("Reply to Message", Icons.Default.Reply, LivoCyan) {
        onReply(message)
        onDismiss()
      }
      ChatMenuRow("Mention @${message.senderName}", Icons.Default.AlternateEmail, LivoVioletLight) {
        onMention(message.senderName)
        onDismiss()
      }
      ChatMenuRow("Copy Text", Icons.Default.ContentCopy, primaryText) {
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
    Text(label, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium, fontSize = 14.sp)
  }
}
