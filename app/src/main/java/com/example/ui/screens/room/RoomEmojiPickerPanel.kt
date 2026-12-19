package com.example.ui.screens.room

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.model.*
import com.example.ui.components.AnimatedCosmeticImage
import com.example.ui.components.LivoMediaImage
import com.example.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun RoomEmojiPickerPanel(
  visible: Boolean,
  customEmojis: List<CustomEmojiEntity>,
  recentStats: List<EmojiUsageStatEntity>,
  frequentStats: List<EmojiUsageStatEntity>,
  userVipLevel: Int,
  isMyReactionPlaying: Boolean = false,
  initialCuteOnly: Boolean = false,
  onSelectBuiltInEmoji: (LivoBuiltInEmojiItem) -> Unit = {},
  onSelectCustomEmoji: (CustomEmojiEntity) -> Unit,
  onSelectSticker: (RoomSticker) -> Unit = {},
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier
) {
  val enabledPanelEmojis = remember(customEmojis) {
    customEmojis.filter { it.isEnabled }.sortedBy { it.sortOrder }
  }
  val dynamicCategories = remember(enabledPanelEmojis) {
    val cats = enabledPanelEmojis.map { it.category.trim().uppercase() }.filter { it.isNotBlank() }.distinct()
    if (cats.size > 1) listOf("ALL") + cats else cats
  }

  var selectedCategory by remember { mutableStateOf("ALL") }
  var isSearchVisible by remember { mutableStateOf(false) }
  var searchQuery by remember { mutableStateOf("") }

  LaunchedEffect(dynamicCategories) {
    if (selectedCategory != "ALL" && selectedCategory !in dynamicCategories) {
      selectedCategory = dynamicCategories.firstOrNull() ?: "ALL"
    }
  }

  val filteredEmojis = remember(enabledPanelEmojis, selectedCategory, searchQuery) {
    val q = searchQuery.trim().lowercase()
    enabledPanelEmojis.filter { emo ->
      val catMatch = selectedCategory == "ALL" || emo.category.trim().equals(selectedCategory, ignoreCase = true)
      val queryMatch = q.isBlank() ||
        emo.name.lowercase().contains(q) ||
        emo.category.lowercase().contains(q)
      catMatch && queryMatch
    }
  }

  AnimatedVisibility(
    visible = visible,
    enter = expandVertically(spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
    exit = shrinkVertically() + fadeOut(),
    modifier = modifier
  ) {
    Surface(
      shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
      color = Color(0xFF141724),
      border = BorderStroke(0.8.dp, Color(0xFF282E48)),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("room_emoji_picker_panel")
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(top = 10.dp, bottom = 10.dp)
      ) {
        // Header with dynamic panel-only category tabs, search toggle, and Done button
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
        ) {
          if (dynamicCategories.isNotEmpty()) {
            LazyRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.weight(1f)
            ) {
              items(dynamicCategories, key = { it }) { cat ->
                val isSelected = !isSearchVisible && selectedCategory == cat
                val displayLabel = if (cat == "ALL") "All" else cat.lowercase().replaceFirstChar { it.uppercase() }
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = if (isSelected) Color(0xFF2B314E) else Color.Transparent,
                  border = if (isSelected) BorderStroke(1.dp, LivoVioletLight.copy(alpha = 0.65f)) else null,
                  modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable {
                      selectedCategory = cat
                      isSearchVisible = false
                      searchQuery = ""
                    }
                    .testTag("emoji_cat_tab_${cat.lowercase()}")
                ) {
                  Text(
                    text = displayLabel,
                    color = if (isSelected) Color.White else TextTertiary,
                    fontSize = 11.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                  )
                }
              }
            }
          } else {
            Text(
              text = "Emojis",
              color = Color.White,
              fontSize = 13.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.weight(1f)
            )
          }

          if (enabledPanelEmojis.isNotEmpty()) {
            IconButton(
              onClick = {
                isSearchVisible = !isSearchVisible
                if (!isSearchVisible) searchQuery = ""
              },
              modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(if (isSearchVisible) LivoViolet else Color(0xFF21263B))
                .testTag("emoji_search_toggle_button")
            ) {
              Icon(
                imageVector = if (isSearchVisible) Icons.Default.Close else Icons.Default.Search,
                contentDescription = "Search Emojis",
                tint = Color.White,
                modifier = Modifier.size(18.dp)
              )
            }
          }

          TextButton(
            onClick = onDismiss,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            modifier = Modifier.heightIn(min = 48.dp)
          ) {
            Text("Done", color = LivoCyanLight, fontSize = 12.sp, fontWeight = FontWeight.Bold)
          }
        }

        if (isMyReactionPlaying) {
          Row(
            horizontalArrangement = Arrangement.End,
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 2.dp)
          ) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = LivoCyan.copy(alpha = 0.16f),
              border = BorderStroke(0.8.dp, LivoCyan.copy(alpha = 0.45f))
            ) {
              Text(
                text = "Playing on DP...",
                color = LivoCyanLight,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
              )
            }
          }
        }

        AnimatedVisibility(visible = isSearchVisible && enabledPanelEmojis.isNotEmpty()) {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search emojis...", color = TextTertiary, fontSize = 12.sp) },
            leadingIcon = {
              Icon(Icons.Default.Search, contentDescription = null, tint = LivoCyanLight, modifier = Modifier.size(18.dp))
            },
            trailingIcon = {
              if (searchQuery.isNotEmpty()) {
                IconButton(onClick = { searchQuery = "" }) {
                  Icon(Icons.Default.Close, contentDescription = "Clear Search", tint = TextSecondary, modifier = Modifier.size(16.dp))
                }
              }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
              focusedContainerColor = Color(0xFF1C2033),
              unfocusedContainerColor = Color(0xFF1C2033),
              focusedBorderColor = LivoViolet,
              unfocusedBorderColor = Color(0xFF2B314E),
              focusedTextColor = Color.White,
              unfocusedTextColor = Color.White
            ),
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 6.dp)
              .testTag("emoji_search_input")
          )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Panel-only Emoji Grid (no built-in emojis, no GIF/WebP/Video badge overlays)
        if (filteredEmojis.isEmpty()) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .fillMaxWidth()
              .height(168.dp)
              .padding(horizontal = 24.dp)
              .testTag("emoji_picker_empty_state")
          ) {
            Text(
              text = if (searchQuery.isNotBlank()) "No emojis matching \"$searchQuery\"" else "No emojis yet",
              color = TextTertiary,
              fontSize = 13.sp,
              fontWeight = FontWeight.Medium,
              textAlign = TextAlign.Center
            )
          }
        } else {
          LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 160.dp, max = 232.dp)
              .testTag("emoji_picker_grid")
          ) {
            items(filteredEmojis, key = { it.emojiId }) { entity ->
              val lockedVip = entity.accessType == "VIP" &&
                userVipLevel < entity.minVipLevel.coerceAtLeast(1)
              val isPaid = entity.accessType == "PAID" && entity.coinPrice > 0L

              Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (lockedVip) Color(0xFF1D1A30) else Color(0xFF1D2235),
                border = if (lockedVip || isPaid) {
                  BorderStroke(0.8.dp, LivoGold.copy(alpha = 0.6f))
                } else null,
                modifier = Modifier
                  .heightIn(min = 70.dp)
                  .alpha(if (isMyReactionPlaying) 0.55f else 1f)
                  .clickable(enabled = !isMyReactionPlaying) {
                    onSelectCustomEmoji(entity)
                  }
                  .testTag("emoji_cell_ce_${entity.emojiId}")
              ) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.Center,
                  modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                ) {
                  if (entity.mediaUrl.isNotBlank()) {
                    AnimatedCosmeticImage(
                      mediaUrl = entity.mediaUrl,
                      contentDescription = entity.name,
                      contentScale = ContentScale.Fit,
                      modifier = Modifier
                        .size(40.dp)
                        .alpha(if (lockedVip) 0.55f else 1f)
                    )
                  } else if (entity.fallbackUnicode.isNotBlank()) {
                    Text(
                      text = entity.fallbackUnicode,
                      fontSize = 28.sp,
                      modifier = Modifier.alpha(if (lockedVip) 0.55f else 1f)
                    )
                  }
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = entity.name,
                    color = if (lockedVip || isPaid) LivoGoldLight else TextSecondary,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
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

/**
 * Renders a 100%-transparent-background animated emoji reaction directly over a user's DP.
 * Uses unclipped requiredSize so emojis sized > DP diameter overflow cleanly around the DP.
 */
@Composable
fun LargeAnimatedEmojiReactionView(
  event: RoomEmojiEventEntity,
  size: Dp = 60.dp,
  modifier: Modifier = Modifier
) {
  val style = remember(event.animationStyle) { EmojiAnimationStyle.fromRaw(event.animationStyle) }
  val characterType = remember(event.emojiId, event.emojiSymbol, event.mediaUrl) {
    if (event.mediaUrl.isNotBlank()) null
    else LivoEmojiCatalog.characterTypeFor(event.emojiId, event.emojiSymbol)
  }
  val remoteMediaUrl = remember(event.mediaUrl, event.animationUrl) {
    when {
      event.mediaUrl.isNotBlank() -> event.mediaUrl
      event.animationUrl.isNotBlank() && !event.animationUrl.endsWith(".json", ignoreCase = true) -> event.animationUrl
      else -> ""
    }
  }
  val lottieUri = remember(event.animationUrl) {
    event.animationUrl.takeIf { it.endsWith(".json", ignoreCase = true) }.orEmpty()
  }

  var entered by remember(event.eventId) { mutableStateOf(false) }
  var exiting by remember(event.eventId) { mutableStateOf(false) }

  LaunchedEffect(event.eventId) {
    entered = true
    val exitDelay = (event.durationMs - 340L).coerceAtLeast(400L)
    delay(exitDelay)
    exiting = true
  }

  val enterScale by animateFloatAsState(
    targetValue = when {
      exiting -> 0.65f
      entered -> 1.0f
      else -> 0.35f
    },
    animationSpec = spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMediumLow),
    label = "reaction_enter_scale_${event.eventId}"
  )
  val enterAlpha by animateFloatAsState(
    targetValue = when {
      exiting -> 0f
      entered -> 1f
      else -> 0f
    },
    animationSpec = tween(durationMillis = if (exiting) 300 else 160),
    label = "reaction_enter_alpha_${event.eventId}"
  )

  val infiniteTransition = rememberInfiniteTransition(label = "emoji_anim_${event.eventId}")
  val pulse by infiniteTransition.animateFloat(
    initialValue = 0.98f,
    targetValue = if (remoteMediaUrl.isNotBlank()) 1.02f else 1.08f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 420, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse
    ),
    label = "emoji_pulse"
  )
  val wobbleAngle by infiniteTransition.animateFloat(
    initialValue = if (remoteMediaUrl.isNotBlank()) 0f else -4f,
    targetValue = if (remoteMediaUrl.isNotBlank()) 0f else 4f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 280, easing = LinearEasing),
      repeatMode = RepeatMode.Reverse
    ),
    label = "emoji_wobble"
  )

  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .requiredSize(size)
      .scale(enterScale)
      .alpha(enterAlpha)
      .testTag("large_animated_emoji_${event.emojiId}")
  ) {
    if (remoteMediaUrl.isNotBlank()) {
      AnimatedCosmeticImage(
        mediaUrl = remoteMediaUrl,
        contentDescription = event.emojiName,
        contentScale = ContentScale.Fit,
        modifier = Modifier
          .fillMaxSize()
          .scale(pulse)
      )
    } else if (characterType != null) {
      CuteAnimatedCharacterSticker(
        characterType = characterType,
        animationUrl = lottieUri,
        isCompactPreview = false,
        modifier = Modifier
          .fillMaxSize()
          .scale(pulse)
          .rotate(wobbleAngle)
      )
    } else {
      if (lottieUri.isNotBlank()) {
        LottieAssetStickerOverlay(
          assetUri = lottieUri,
          modifier = Modifier.fillMaxSize()
        )
      }
      Text(
        text = event.emojiSymbol,
        fontSize = (size.value * 0.68f).sp,
        modifier = Modifier
          .scale(pulse)
          .rotate(wobbleAngle)
      )
    }
  }
}

/**
 * Audience-only reactions (for users NOT seated on voice seats).
 * Renders each sender's circular DP avatar with the animated reaction directly over their DP.
 */
@Composable
fun FloatingAudienceEmojiReactionsRow(
  reactions: List<RoomEmojiEventEntity>,
  modifier: Modifier = Modifier
) {
  if (reactions.isEmpty()) return
  Row(
    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
    verticalAlignment = Alignment.Bottom,
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 4.dp)
      .testTag("room_audience_emoji_reactions")
  ) {
    reactions.forEach { ev ->
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
          .clip(RoundedCornerShape(14.dp))
          .background(Color(0xAA141728))
          .border(0.8.dp, LivoVioletLight.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
          .padding(horizontal = 8.dp, vertical = 5.dp)
      ) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier.size(38.dp)
        ) {
          if (ev.userAvatar.isNotBlank()) {
            LivoMediaImage(
              model = ev.userAvatar,
              contentDescription = ev.userName,
              contentScale = ContentScale.Crop,
              modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
            )
          } else {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(LivoViolet.copy(alpha = 0.45f))
            ) {
              Text(
                text = ev.userName.take(1).uppercase(),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
              )
            }
          }
          LargeAnimatedEmojiReactionView(
            event = ev,
            size = 45.dp,
            modifier = Modifier
              .align(Alignment.Center)
              .zIndex(20f)
          )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = ev.userName,
          color = Color.White,
          fontSize = 10.sp,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
  }
}
