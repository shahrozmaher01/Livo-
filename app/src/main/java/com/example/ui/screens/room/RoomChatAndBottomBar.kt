package com.example.ui.screens.room

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.*
import com.example.ui.components.AdminBadge
import com.example.ui.components.CpLevelBadge
import com.example.ui.components.LivoMediaImage
import com.example.ui.components.CharmLevelBadge
import com.example.ui.components.NinePatchChatBubble
import com.example.ui.components.UserAvatar
import com.example.ui.components.VipBadgePill
import com.example.ui.components.WealthLevelBadge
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
  levelProgressByUserId: Map<String, UserLevelProgressEntity> = emptyMap(),
  bubblesByUser: Map<String, ChatBubbleEntity> = emptyMap(),
  badgesByUser: Map<String, List<CustomBadgeEntity>> = emptyMap(),
  customEmojisById: Map<String, CustomEmojiEntity> = emptyMap(),
  giftIconUrlsByName: Map<String, String> = emptyMap(),
  adminBadgeConfig: AdminBadgeConfigEntity? = null,
  modifier: Modifier = Modifier,
  onMessageClick: (RoomMessageEntity) -> Unit,
  onSenderClick: (String) -> Unit,
  onMentionClick: (String) -> Unit = {}
) {
  val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
  var pageSize by remember { mutableStateOf(50) }
  val chatMessages = remember(messages) {
    messages.filterNot { it.messageType == "EMOJI" }
  }
  val visibleMessages = remember(chatMessages, pageSize) {
    if (chatMessages.size > pageSize) chatMessages.takeLast(pageSize) else chatMessages
  }
  val hasEarlier = chatMessages.size > visibleMessages.size

  LazyColumn(
    state = listState,
    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 2.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom),
    modifier = modifier
      .fillMaxWidth()
      .testTag("room_chat_list")
  ) {
    if (chatMessages.isEmpty()) {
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
                text = "Load earlier messages (${chatMessages.size - visibleMessages.size} more)",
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
              val matchedGiftIconUrl = remember(msg.content, giftIconUrlsByName) {
                if (giftIconUrlsByName.isEmpty()) ""
                else {
                  giftIconUrlsByName.entries.firstOrNull { (gName, url) ->
                    url.isNotBlank() && gName.isNotBlank() && msg.content.contains(gName, ignoreCase = true)
                  }?.value.orEmpty()
                }
              }
              if (matchedGiftIconUrl.isNotBlank()) {
                com.example.ui.components.AnimatedCosmeticImage(
                  mediaUrl = matchedGiftIconUrl,
                  contentDescription = "Gift icon",
                  contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                  modifier = Modifier.size(22.dp)
                )
              } else {
                Text(text = msg.giftIcon ?: "🎁", fontSize = 16.sp)
              }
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
          val sysSenderUser = msg.senderId?.let { usersById[it] }
          val sysAvatar = msg.senderAvatar.orEmpty().ifBlank { sysSenderUser?.avatarUrl.orEmpty() }
          val isActivityWithUser = msg.messageType == "SYSTEM" && (!msg.senderId.isNullOrBlank() || sysAvatar.isNotBlank()) && msg.senderName != "MILO Games"
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (isActivityWithUser && msg.content.contains("Greedy Cat", ignoreCase = true)) Color(0x99281D4D) else Color(0x6612152A),
            border = if (isActivityWithUser && msg.content.contains("Greedy Cat", ignoreCase = true)) BorderStroke(0.6.dp, LivoGold.copy(alpha = 0.55f)) else null
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
              if (isActivityWithUser) {
                UserAvatar(
                  photoUrl = sysAvatar,
                  frameUrl = sysSenderUser?.activeFrameUrl,
                  equippedFrameId = sysSenderUser?.equippedFrameId,
                  size = 22.dp,
                  onClick = { msg.senderId?.let(onSenderClick) }
                )
              }
              Text(
                text = if (msg.messageType == "SYSTEM") msg.content else "${msg.senderName} ${msg.content}",
                color = when {
                  isActivityWithUser && msg.content.contains("Greedy Cat", ignoreCase = true) -> LivoGoldLight
                  msg.messageType == "JOIN" -> LivoCyanLight
                  else -> TextTertiary
                },
                fontSize = 11.sp,
                fontWeight = if (isActivityWithUser && msg.content.contains("Greedy Cat", ignoreCase = true)) FontWeight.SemiBold else FontWeight.Normal
              )
            }
          }
        }
        "LUCKY_WIN" -> {
          val senderUser = msg.senderId?.let { usersById[it] }
          val avatarSrc = msg.senderAvatar.orEmpty().ifBlank { senderUser?.avatarUrl.orEmpty() }
          val multTag = msg.giftIcon.orEmpty().ifBlank { "x2" }
          val multValue = multTag.removePrefix("x").removePrefix("×").toIntOrNull() ?: 2
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color.Transparent,
            border = BorderStroke(
              1.2.dp,
              Brush.horizontalGradient(
                if (multValue >= 50) listOf(Color(0xFFFFD54F), Color(0xFFFF6E40), Color(0xFFFFF59D))
                else listOf(Color(0xFFC084FC), Color(0xFFFFD54F))
              )
            ),
            modifier = Modifier
              .fillMaxWidth(0.96f)
              .clip(RoundedCornerShape(14.dp))
              .background(
                Brush.horizontalGradient(
                  if (multValue >= 50) listOf(Color(0xD94A1942), Color(0xD98B1E3F), Color(0xD96D2E00))
                  else listOf(Color(0xD93B1D6E), Color(0xD9581C87), Color(0xD93B1460))
                )
              )
              .clickable { onMessageClick(msg) }
              .testTag("room_chat_lucky_win_card")
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
              UserAvatar(
                photoUrl = avatarSrc,
                frameUrl = senderUser?.activeFrameUrl,
                equippedFrameId = senderUser?.equippedFrameId,
                size = 34.dp,
                onClick = { msg.senderId?.let(onSenderClick) }
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = msg.senderName,
                  color = Color.White,
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 12.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Text(
                  text = msg.content,
                  color = Color(0xFFFFE082),
                  fontWeight = FontWeight.SemiBold,
                  fontSize = 10.5.sp,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis
                )
              }
              Column(horizontalAlignment = Alignment.End) {
                Text(
                  text = "×$multValue",
                  color = Color(0xFFFFF59D),
                  fontWeight = FontWeight.Black,
                  fontSize = 19.sp,
                  fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                  lineHeight = 19.sp
                )
                Text(
                  text = "Times",
                  color = Color(0xFFFFE4B5),
                  fontWeight = FontWeight.Bold,
                  fontSize = 9.sp,
                  lineHeight = 10.sp
                )
                if (multValue >= 50) {
                  Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xFFE65100)
                  ) {
                    Text(
                      text = "Highest",
                      color = Color(0xFFFFF8E1),
                      fontSize = 8.sp,
                      fontWeight = FontWeight.Black,
                      modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                  }
                }
              }
            }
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
        "EMOJI", "STICKER" -> {
          val senderBubble = msg.senderId?.let { bubblesByUser[it] }
          val senderBadges = msg.senderId?.let { badgesByUser[it] }.orEmpty()
          val senderLivoId = msg.senderLivoId ?: msg.senderId?.let { usersById[it]?.livoId }
          val senderVipLevel = msg.senderId?.let { vipLevelsById[it] } ?: 0
          val senderCpLevel = msg.senderId?.let { activeCpLevelsByUserId[it] }
          val customEmoji = msg.stickerCode?.let { customEmojisById[it] }
          val stickerItem = if (msg.messageType == "STICKER") {
            RoomStickersCatalog.stickers.find { it.code == msg.stickerCode }
          } else null
          val resolvedSymbol = when {
            customEmoji != null -> customEmoji.fallbackUnicode.ifBlank { msg.content }
            stickerItem != null -> stickerItem.emoji
            else -> msg.content
          }

          Surface(
            shape = RoundedCornerShape(14.dp),
            color = senderBubble?.let { Color(it.bgColorHex) } ?: Color(0x88101428),
            border = senderBubble?.let { BorderStroke(0.8.dp, Color(it.borderColorHex).copy(alpha = 0.7f)) },
            modifier = Modifier
              .fillMaxWidth(0.92f)
              .clickable { onMessageClick(msg) }
              .testTag("room_chat_emoji_msg_${msg.id}")
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
              val senderUser = msg.senderId?.let { usersById[it] }
              val avatarSrc = msg.senderAvatar.orEmpty().ifBlank { senderUser?.avatarUrl.orEmpty() }
              UserAvatar(
                photoUrl = avatarSrc,
                frameUrl = senderUser?.activeFrameUrl,
                equippedFrameId = senderUser?.equippedFrameId,
                size = 28.dp,
                onClick = { msg.senderId?.let(onSenderClick) }
              )

              Spacer(modifier = Modifier.width(8.dp))

              Column(modifier = Modifier.weight(1f)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                  val senderProg = msg.senderId?.let { levelProgressByUserId[it] }
                  if (senderVipLevel > 0) VipBadgePill(vipLevel = senderVipLevel, compact = true)
                  if (senderProg != null && (senderProg.wealthLevel > 1 || senderProg.wealthPoints > 0L)) {
                    WealthLevelBadge(level = senderProg.wealthLevel, compact = true)
                  }
                  if (senderProg != null && (senderProg.charmLevel > 1 || senderProg.charmPoints > 0L)) {
                    CharmLevelBadge(level = senderProg.charmLevel, compact = true)
                  }
                  if (senderCpLevel != null && senderCpLevel >= 1) CpLevelBadge(cpLevel = senderCpLevel, compact = true)
                  senderBadges.take(2).forEach { b ->
                    if (b.imageUrl.isNotBlank()) {
                      LivoMediaImage(
                        model = b.imageUrl,
                        contentDescription = b.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(16.dp)
                      )
                    } else {
                      Text(b.iconEmoji, fontSize = 10.sp)
                    }
                  }
                  if (adminBadgeConfig?.showInChat != false && senderUser != null) {
                    AdminBadge(role = senderUser.role, badgeConfig = adminBadgeConfig, size = 15.dp)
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
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0x661E2442)
                  ) {
                    Box(
                      contentAlignment = Alignment.Center,
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                      if (customEmoji != null && customEmoji.mediaUrl.isNotBlank()) {
                        LivoMediaImage(
                          model = customEmoji.mediaUrl,
                          contentDescription = customEmoji.name,
                          contentScale = ContentScale.Fit,
                          modifier = Modifier.size(40.dp)
                        )
                      } else {
                        Text(text = resolvedSymbol, fontSize = 32.sp)
                      }
                    }
                  }
                  val label = customEmoji?.name ?: stickerItem?.label.orEmpty()
                  if (label.isNotBlank()) {
                    Text(text = label, color = TextSecondary, fontSize = 11.sp)
                  }
                }
              }
            }
          }
        }
        else -> {
          val senderUser = msg.senderId?.let { usersById[it] }
          val senderBubble = msg.senderId?.let { bubblesByUser[it] }
          val senderBadges = msg.senderId?.let { badgesByUser[it] }.orEmpty()
          val senderLivoId = msg.senderLivoId ?: senderUser?.livoId
          val avatarSrc = msg.senderAvatar.orEmpty().ifBlank { senderUser?.avatarUrl.orEmpty() }
          val senderVipLevel = msg.senderId?.let { vipLevelsById[it] } ?: 0
          val senderCpLevel = msg.senderId?.let { activeCpLevelsByUserId[it] }

          val hasCustomBubble = !msg.isPinned && senderBubble != null
          val bubbleContentPadding = if (hasCustomBubble) {
            PaddingValues(horizontal = 16.dp, vertical = 10.dp)
          } else {
            PaddingValues(horizontal = 13.dp, vertical = 8.dp)
          }

          Column(
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onMessageClick(msg) }
          ) {
            // Part 1: Sender metadata row strictly OUTSIDE and ABOVE the chat bubble.
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              UserAvatar(
                photoUrl = avatarSrc,
                frameUrl = senderUser?.activeFrameUrl,
                equippedFrameId = senderUser?.equippedFrameId,
                size = 24.dp,
                frameScale = 1.45f,
                onClick = { msg.senderId?.let(onSenderClick) }
              )
              Spacer(modifier = Modifier.width(5.dp))
              if (msg.isPinned) {
                Icon(Icons.Default.PushPin, contentDescription = null, tint = LivoGold, modifier = Modifier.size(11.dp))
              }
              val senderProg = msg.senderId?.let { levelProgressByUserId[it] }
              if (senderVipLevel > 0) {
                VipBadgePill(vipLevel = senderVipLevel, compact = true)
              }
              if (senderProg != null && (senderProg.wealthLevel > 1 || senderProg.wealthPoints > 0L)) {
                WealthLevelBadge(level = senderProg.wealthLevel, compact = true)
              }
              if (senderProg != null && (senderProg.charmLevel > 1 || senderProg.charmPoints > 0L)) {
                CharmLevelBadge(level = senderProg.charmLevel, compact = true)
              }
              if (senderCpLevel != null && senderCpLevel >= 1) {
                CpLevelBadge(cpLevel = senderCpLevel, compact = true)
              }
              senderBadges.take(2).forEach { b ->
                if (b.imageUrl.isNotBlank()) {
                  LivoMediaImage(
                    model = b.imageUrl,
                    contentDescription = b.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(16.dp)
                  )
                } else {
                  Text(b.iconEmoji, fontSize = 10.sp)
                }
              }
              if (adminBadgeConfig?.showInChat != false && senderUser != null) {
                AdminBadge(role = senderUser.role, badgeConfig = adminBadgeConfig, size = 14.dp)
              }
              Text(
                text = msg.senderName,
                color = vipNameColor(senderVipLevel, LivoGoldLight),
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                  .weight(1f, fill = false)
                  .clickable { msg.senderId?.let(onSenderClick) }
              )
              if (senderLivoId != null && senderLivoId > 0L) {
                Text(
                  text = "ID:$senderLivoId",
                  color = LivoCyanLight.copy(alpha = 0.85f),
                  fontSize = 9.sp,
                  maxLines = 1
                )
              }
              Spacer(modifier = Modifier.weight(1f))
              Text(
                text = timeFmt.format(Date(msg.timestamp)),
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 9.sp,
                maxLines = 1
              )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Reply preview (kept cleanly above/outside the decorative bubble)
            if (!msg.replyToSenderName.isNullOrBlank()) {
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color(0x661F2937),
                modifier = Modifier.padding(start = 30.dp, bottom = 4.dp)
              ) {
                Text(
                  text = "Reply @${msg.replyToSenderName}: ${msg.replyToPreview.orEmpty()}",
                  color = Color.White.copy(alpha = 0.78f),
                  fontSize = 10.sp,
                  fontStyle = FontStyle.Italic,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
              }
            }

            // Part 2: Dynamically auto-resizing bubble containing the FULL message text.
            BoxWithConstraints(
              modifier = Modifier
                .fillMaxWidth()
                .padding(start = 30.dp, end = 6.dp)
            ) {
              val responsiveMaxWidth = maxWidth.coerceAtLeast(140.dp)
              NinePatchChatBubble(
                bubble = if (msg.isPinned) null else senderBubble,
                fallbackBgColor = if (msg.isPinned) Color(0x99241C4A) else Color(0x990B0E1E),
                contentPadding = bubbleContentPadding,
                modifier = Modifier
                  .wrapContentWidth()
                  .wrapContentHeight()
                  .widthIn(min = 56.dp, max = responsiveMaxWidth)
                  .testTag("room_chat_bubble_${msg.id}")
              ) { resolvedTextTint ->
                val isLightText = resolvedTextTint == Color.White ||
                  (resolvedTextTint.red * 0.299f + resolvedTextTint.green * 0.587f + resolvedTextTint.blue * 0.114f) > 0.6f
                Text(
                  text = msg.content,
                  color = resolvedTextTint,
                  fontSize = 13.sp,
                  fontWeight = if (hasCustomBubble) FontWeight.SemiBold else FontWeight.Normal,
                  lineHeight = 18.sp,
                  softWrap = true,
                  modifier = Modifier.wrapContentWidth().wrapContentHeight(),
                  style = if (hasCustomBubble && isLightText) {
                    TextStyle(
                      shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.55f),
                        offset = Offset(0f, 1f),
                        blurRadius = 3f
                      )
                    )
                  } else {
                    TextStyle.Default
                  }
                )
              }
            }

            val mentions = remember(msg.content) {
              Regex("@([A-Za-z0-9_]+)").findAll(msg.content).map { it.groupValues[1] }.toList()
            }
            if (mentions.isNotEmpty()) {
              Spacer(modifier = Modifier.height(4.dp))
              LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(start = 30.dp)
              ) {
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
  recentEmojiStats: List<EmojiUsageStatEntity> = emptyList(),
  frequentEmojiStats: List<EmojiUsageStatEntity> = emptyList(),
  userVipLevel: Int = 0,
  isMyReactionPlaying: Boolean = false,
  onToggleMic: () -> Unit,
  onToggleSpeakerMute: () -> Unit = {},
  onSendMessage: () -> Unit,
  onSendEmojiOrSticker: (emoji: String, isSticker: Boolean, stickerCode: String?) -> Unit,
  onSelectBuiltInEmoji: (LivoBuiltInEmojiItem) -> Unit = {},
  onSelectCustomEmoji: (CustomEmojiEntity) -> Unit = {},
  onOpenGiftSheet: () -> Unit,
  onOpenGamesSheet: () -> Unit = {},
  showLpBagButton: Boolean = false,
  onOpenLpBag: () -> Unit = {},
  showRocketButton: Boolean = true,
  rocketLevel: Int = 1,
  rocketProgress: Float = 0f,
  onOpenRocket: () -> Unit = {}
) {
  var showEmojiTray by remember { mutableStateOf(false) }
  var openCuteShowcaseOnOpen by remember { mutableStateOf(false) }
  var isInputFocused by remember { mutableStateOf(false) }
  val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .background(Color(0x66060813))
      // union() takes max(ime, navigationBars) so there is zero empty gap above the keyboard.
      .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
  ) {
    // Floating icon-only room action stack: Rocket, LP, Emoji (no text labels)
    if (!showEmojiTray && !isImeVisible) {
      Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 8.dp, vertical = 4.dp)
      ) {
        if (showRocketButton) {
          val clampedProgress = rocketProgress.coerceIn(0f, 1f)
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(48.dp)
              .clip(CircleShape)
              .clickable(onClick = onOpenRocket)
              .testTag("room_rocket_button")
          ) {
            CircularProgressIndicator(
              progress = { clampedProgress },
              color = if (clampedProgress >= 1f) Color(0xFFFFD54F) else Color(0xFFF59E0B),
              trackColor = Color(0x33FFFFFF),
              strokeWidth = 2.5.dp,
              modifier = Modifier.fillMaxSize().padding(2.dp)
            )
            Image(
              painter = painterResource(id = R.drawable.ic_room_action_rocket),
              contentDescription = "Rocket",
              contentScale = ContentScale.Fit,
              modifier = Modifier.size(40.dp)
            )
          }
        }

        if (showLpBagButton) {
          IconButton(
            onClick = onOpenLpBag,
            modifier = Modifier
              .size(48.dp)
              .testTag("room_lp_bag_button")
          ) {
            Image(
              painter = painterResource(id = R.drawable.ic_room_action_lp),
              contentDescription = "LP",
              contentScale = ContentScale.Fit,
              modifier = Modifier.size(44.dp)
            )
          }
        }

        IconButton(
          onClick = {
            openCuteShowcaseOnOpen = false
            showEmojiTray = true
          },
          modifier = Modifier
            .size(48.dp)
            .testTag("room_animated_emoji_button")
        ) {
          Image(
            painter = painterResource(id = R.drawable.ic_room_action_emoji),
            contentDescription = "Emoji",
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(44.dp)
          )
        }
      }
    }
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

    // Dark Animated Emoji & Reaction Picker Panel
    RoomEmojiPickerPanel(
      visible = showEmojiTray,
      customEmojis = customEmojis,
      recentStats = recentEmojiStats,
      frequentStats = frequentEmojiStats,
      userVipLevel = userVipLevel,
      isMyReactionPlaying = isMyReactionPlaying,
      initialCuteOnly = openCuteShowcaseOnOpen,
      onSelectBuiltInEmoji = { item ->
        onSelectBuiltInEmoji(item)
        showEmojiTray = false
      },
      onSelectCustomEmoji = { ce ->
        val lockedVip = ce.accessType == "VIP" && userVipLevel < ce.minVipLevel.coerceAtLeast(1)
        onSelectCustomEmoji(ce)
        if (!lockedVip) showEmojiTray = false
      },
      onSelectSticker = { st ->
        onSendEmojiOrSticker(st.emoji, true, st.code)
        showEmojiTray = false
      },
      onDismiss = { showEmojiTray = false }
    )

    // Bottom Control Row (Royal Crowned Mic, Speaker, "Say some..." Chat Pill + Send, Gift, Games)
    Row(
      verticalAlignment = Alignment.Bottom,
      horizontalArrangement = Arrangement.spacedBy(2.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 6.dp)
    ) {
      // Custom Winged Crowned Mic Orb Toggle (unmuted: full glow; muted: dimmed + bold crimson slash)
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(width = 58.dp, height = 64.dp)
          .clip(RoundedCornerShape(16.dp))
          .clickable(onClick = onToggleMic)
          .testTag("room_mic_button")
      ) {
        Image(
          painter = painterResource(id = R.drawable.ic_room_mic_orb),
          contentDescription = if (isMuted) "Unmute Mic" else "Mute Mic",
          contentScale = ContentScale.Fit,
          modifier = Modifier
            .fillMaxSize()
            .alpha(if (isMuted) 0.56f else 1f)
        )
        if (isMuted) {
          Canvas(modifier = Modifier.fillMaxSize().padding(13.dp)) {
            drawLine(
              color = Color(0xFF000000).copy(alpha = 0.55f),
              start = Offset(size.width * 0.22f, size.height * 0.28f),
              end = Offset(size.width * 0.78f, size.height * 0.80f),
              strokeWidth = 7f,
              cap = StrokeCap.Round
            )
            drawLine(
              color = Color(0xFFEF4444),
              start = Offset(size.width * 0.22f, size.height * 0.28f),
              end = Offset(size.width * 0.78f, size.height * 0.80f),
              strokeWidth = 4.2f,
              cap = StrokeCap.Round
            )
          }
        }
      }

      // Custom Winged Crowned Speaker Orb Toggle (on: full glow; off: dimmed + bold crimson slash)
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(width = 58.dp, height = 64.dp)
          .clip(RoundedCornerShape(16.dp))
          .clickable(onClick = onToggleSpeakerMute)
          .testTag("room_speaker_button")
      ) {
        Image(
          painter = painterResource(id = R.drawable.ic_room_speaker_orb),
          contentDescription = if (isSpeakerMuted) "Unmute Speaker" else "Mute Speaker",
          contentScale = ContentScale.Fit,
          modifier = Modifier
            .fillMaxSize()
            .alpha(if (isSpeakerMuted) 0.56f else 1f)
        )
        if (isSpeakerMuted) {
          Canvas(modifier = Modifier.fillMaxSize().padding(13.dp)) {
            drawLine(
              color = Color(0xFF000000).copy(alpha = 0.55f),
              start = Offset(size.width * 0.22f, size.height * 0.28f),
              end = Offset(size.width * 0.78f, size.height * 0.80f),
              strokeWidth = 7f,
              cap = StrokeCap.Round
            )
            drawLine(
              color = Color(0xFFEF4444),
              start = Offset(size.width * 0.22f, size.height * 0.28f),
              end = Offset(size.width * 0.78f, size.height * 0.80f),
              strokeWidth = 4.2f,
              cap = StrokeCap.Round
            )
          }
        }
      }

      // Royal Crowned Winged "Say some..." Chat Input Pill with Golden Send Arrow
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .weight(1f)
          .height(74.dp)
      ) {
        Image(
          painter = painterResource(id = R.drawable.bg_room_royal_chat_pill),
          contentDescription = null,
          contentScale = ContentScale.FillBounds,
          modifier = Modifier.fillMaxSize()
        )

        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 6.dp, top = 16.dp, bottom = 6.dp)
        ) {
          BasicTextField(
            value = messageInput,
            onValueChange = onMessageInputChange,
            enabled = canChat,
            singleLine = true,
            cursorBrush = SolidColor(Color(0xFFFDE047)),
            textStyle = TextStyle(
              color = if (canChat) Color.White else TextSecondary,
              fontSize = 13.sp,
              lineHeight = 16.sp
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(
              onSend = {
                if (messageInput.isNotBlank() && canChat) {
                  onSendMessage()
                }
              }
            ),
            modifier = Modifier
              .weight(1f)
              .onFocusChanged { isInputFocused = it.isFocused }
              .testTag("room_chat_input"),
            decorationBox = { innerTextField ->
              Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier.fillMaxWidth()
              ) {
                if (messageInput.isEmpty()) {
                  Text(
                    text = if (canChat) "Say some..." else (chatDisabledHint ?: "Chat restricted"),
                    color = Color(0xFFE9D5FF).copy(alpha = 0.85f),
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }
                innerTextField()
              }
            }
          )

          // Invisible accessible hit target aligned over the baked golden Send arrow
          Box(
            modifier = Modifier
              .size(width = 48.dp, height = 48.dp)
              .clip(CircleShape)
              .clickable(enabled = messageInput.isNotBlank() && canChat) {
                if (messageInput.isNotBlank() && canChat) onSendMessage()
              }
              .testTag("room_send_button")
          )
        }
      }

      // Virtual Gift Button (icon-only transparent artwork)
      IconButton(
        onClick = onOpenGiftSheet,
        modifier = Modifier
          .padding(bottom = 12.dp)
          .size(48.dp)
          .testTag("room_gift_button")
      ) {
        Image(
          painter = painterResource(id = R.drawable.ic_room_action_gift),
          contentDescription = "Gift",
          contentScale = ContentScale.Fit,
          modifier = Modifier.size(42.dp)
        )
      }

      // Room Games Button (icon-only transparent artwork)
      IconButton(
        onClick = onOpenGamesSheet,
        modifier = Modifier
          .padding(bottom = 12.dp)
          .size(48.dp)
          .testTag("room_games_button")
      ) {
        Image(
          painter = painterResource(id = R.drawable.ic_room_action_game),
          contentDescription = "Game",
          contentScale = ContentScale.Fit,
          modifier = Modifier.size(42.dp)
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
