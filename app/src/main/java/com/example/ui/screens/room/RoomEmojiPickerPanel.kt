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
import androidx.compose.material.icons.filled.AutoAwesome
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
import androidx.compose.ui.graphics.Brush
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
import com.example.ui.components.LivoMediaImage
import com.example.ui.theme.*
import kotlinx.coroutines.delay

private sealed interface PickerEmojiCell {
  val key: String
  val displayName: String
  val symbol: String
  val mediaUrl: String
  val isAnimated: Boolean

  data class BuiltIn(val item: LivoBuiltInEmojiItem) : PickerEmojiCell {
    override val key: String = "bi_${item.emojiId}"
    override val displayName: String = item.name
    override val symbol: String = item.symbol
    override val mediaUrl: String = ""
    override val isAnimated: Boolean = item.isLargeReactionSupported
  }

  data class Custom(val entity: CustomEmojiEntity) : PickerEmojiCell {
    override val key: String = "ce_${entity.emojiId}"
    override val displayName: String = entity.name
    override val symbol: String = entity.fallbackUnicode.ifBlank { "✨" }
    override val mediaUrl: String = entity.mediaUrl
    override val isAnimated: Boolean = entity.isAnimated
  }
}

@Composable
fun RoomEmojiPickerPanel(
  visible: Boolean,
  customEmojis: List<CustomEmojiEntity>,
  recentStats: List<EmojiUsageStatEntity>,
  frequentStats: List<EmojiUsageStatEntity>,
  userVipLevel: Int,
  isMyReactionPlaying: Boolean = false,
  initialCuteOnly: Boolean = false,
  onSelectBuiltInEmoji: (LivoBuiltInEmojiItem) -> Unit,
  onSelectCustomEmoji: (CustomEmojiEntity) -> Unit,
  onSelectSticker: (RoomSticker) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier
) {
  var selectedCategory by remember { mutableStateOf(EmojiCategory.SMILEYS) }
  var isSearchVisible by remember { mutableStateOf(false) }
  var searchQuery by remember { mutableStateOf("") }
  var filterCuteOnly by remember { mutableStateOf(initialCuteOnly) }

  LaunchedEffect(visible, initialCuteOnly) {
    if (visible) {
      filterCuteOnly = initialCuteOnly
    }
  }

  val customById = remember(customEmojis) { customEmojis.associateBy { it.emojiId } }

  fun resolveStatToCell(stat: EmojiUsageStatEntity): PickerEmojiCell? {
    customById[stat.emojiId]?.takeIf { it.isEnabled }?.let { return PickerEmojiCell.Custom(it) }
    LivoEmojiCatalog.findByIdOrSymbol(stat.emojiId, stat.emojiSymbol)?.let { return PickerEmojiCell.BuiltIn(it) }
    if (stat.emojiSymbol.isNotBlank()) {
      return PickerEmojiCell.BuiltIn(
        LivoBuiltInEmojiItem(
          emojiId = stat.emojiId,
          symbol = stat.emojiSymbol,
          name = stat.emojiName.ifBlank { "Emoji" },
          category = EmojiCategory.SMILEYS,
          isLargeReactionSupported = true
        )
      )
    }
    return null
  }

  val recentCells = remember(recentStats, customEmojis) {
    recentStats.mapNotNull(::resolveStatToCell)
  }
  val frequentCells = remember(frequentStats, customEmojis) {
    frequentStats.mapNotNull(::resolveStatToCell)
  }

  val gridCells = remember(selectedCategory, searchQuery, filterCuteOnly, customEmojis, recentCells, frequentCells) {
    val enabledCustom = customEmojis.filter { it.isEnabled }
    val q = searchQuery.trim().lowercase()
    if (q.isNotBlank()) {
      val builtInMatches = LivoEmojiCatalog.builtInEmojis.filter { item ->
        item.name.lowercase().contains(q) ||
          item.symbol.contains(q) ||
          item.category.label.lowercase().contains(q) ||
          item.keywords.any { kw -> kw.lowercase().contains(q) }
      }.map { PickerEmojiCell.BuiltIn(it) }
      val customMatches = enabledCustom.filter { ce ->
        ce.name.lowercase().contains(q) ||
          ce.fallbackUnicode.contains(q) ||
          ce.category.lowercase().contains(q)
      }.map { PickerEmojiCell.Custom(it) }
      (customMatches + builtInMatches).distinctBy { it.key }
    } else if (filterCuteOnly) {
      val cuteBuiltIns = LivoEmojiCatalog.cuteAnimatedShowcase.map { PickerEmojiCell.BuiltIn(it) }
      val animCustom = enabledCustom.filter { it.isAnimated }.map { PickerEmojiCell.Custom(it) }
      animCustom + cuteBuiltIns
    } else {
      when (selectedCategory) {
        EmojiCategory.RECENT -> recentCells
        EmojiCategory.FREQUENT -> frequentCells.ifEmpty {
          LivoEmojiCatalog.builtInEmojis
            .filter {
              it.emojiId in setOf(
                "cute_mochi_blossom", "emoji_heart", "emoji_laugh", "emoji_love",
                "emoji_cute", "emoji_like", "emoji_clap", "emoji_kiss",
                "cute_crying_mouse", "cute_dj_bear"
              )
            }
            .map { PickerEmojiCell.BuiltIn(it) }
        }
        EmojiCategory.CUSTOM -> enabledCustom.map { PickerEmojiCell.Custom(it) }
        else -> {
          val builtIns = LivoEmojiCatalog.builtInEmojis
            .filter { it.category == selectedCategory }
            .map { PickerEmojiCell.BuiltIn(it) }
          val matchingCustom = enabledCustom
            .filter { it.category.equals(selectedCategory.key, ignoreCase = true) }
            .map { PickerEmojiCell.Custom(it) }
          matchingCustom + builtIns
        }
      }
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
          .padding(top = 8.dp, bottom = 10.dp)
      ) {
        // Top Navigation Bar (Category Icons + Active Pill Highlight + Search Toggle)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
        ) {
          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
          ) {
            items(EmojiCategory.pickerTabs, key = { it.key }) { cat ->
              val isSelected = !isSearchVisible && !filterCuteOnly && selectedCategory == cat
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .size(width = 48.dp, height = 40.dp)
                  .clip(RoundedCornerShape(14.dp))
                  .background(if (isSelected) Color(0xFF2B314E) else Color.Transparent)
                  .then(
                    if (isSelected) Modifier.border(1.dp, LivoVioletLight.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                    else Modifier
                  )
                  .clickable {
                    selectedCategory = cat
                    filterCuteOnly = false
                    isSearchVisible = false
                    searchQuery = ""
                  }
                  .testTag("emoji_cat_tab_${cat.key}")
              ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                  Text(text = cat.iconEmoji, fontSize = 18.sp)
                  Text(
                    text = cat.label,
                    color = if (isSelected) Color.White else TextTertiary,
                    fontSize = 8.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1
                  )
                }
              }
            }
          }

          Spacer(modifier = Modifier.width(4.dp))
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
              modifier = Modifier.size(20.dp)
            )
          }
        }

        // Cute Animated Showcase Toggle + Playback Cooldown Indicator
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
          FilterChip(
            selected = filterCuteOnly,
            onClick = {
              filterCuteOnly = !filterCuteOnly
              isSearchVisible = false
              searchQuery = ""
            },
            leadingIcon = {
              Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = if (filterCuteOnly) Color.White else LivoCyanLight,
                modifier = Modifier.size(15.dp)
              )
            },
            label = {
              Text(
                text = "Cute Animated (${LivoEmojiCatalog.cuteAnimatedShowcase.size})",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
              )
            },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = LivoViolet,
              selectedLabelColor = Color.White,
              containerColor = Color(0xFF1E2338),
              labelColor = LivoCyanLight
            ),
            modifier = Modifier
              .heightIn(min = 36.dp)
              .testTag("emoji_cute_animated_filter")
          )

          if (isMyReactionPlaying) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = LivoCyan.copy(alpha = 0.16f),
              border = BorderStroke(0.8.dp, LivoCyan.copy(alpha = 0.45f))
            ) {
              Text(
                text = "Playing above DP...",
                color = LivoCyanLight,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
              )
            }
          }
        }

        // Animated Search Bar
        AnimatedVisibility(visible = isSearchVisible) {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search blossom, puppy, panda, heart, cry...", color = TextTertiary, fontSize = 12.sp) },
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

        // Quick Recently Used Strip
        if (!isSearchVisible && !filterCuteOnly && selectedCategory != EmojiCategory.RECENT && recentCells.isNotEmpty()) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 3.dp)
          ) {
            Text(
              text = "Recent",
              color = TextTertiary,
              fontSize = 10.sp,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(end = 8.dp)
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(recentCells.take(10), key = { "strip_${it.key}" }) { cell ->
                val charType = (cell as? PickerEmojiCell.BuiltIn)?.item?.characterType
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = Color(0xFF1E2338),
                  modifier = Modifier
                    .defaultMinSize(minWidth = 40.dp, minHeight = 36.dp)
                    .alpha(if (isMyReactionPlaying) 0.55f else 1f)
                    .clickable(enabled = !isMyReactionPlaying) {
                      when (cell) {
                        is PickerEmojiCell.BuiltIn -> onSelectBuiltInEmoji(cell.item)
                        is PickerEmojiCell.Custom -> onSelectCustomEmoji(cell.entity)
                      }
                    }
                ) {
                  Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                    if (cell.mediaUrl.isNotBlank()) {
                      LivoMediaImage(
                        model = cell.mediaUrl,
                        contentDescription = cell.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(24.dp)
                      )
                    } else if (charType != null) {
                      CuteAnimatedCharacterSticker(
                        characterType = charType,
                        isCompactPreview = true,
                        modifier = Modifier.size(26.dp)
                      )
                    } else {
                      Text(cell.symbol, fontSize = 20.sp)
                    }
                  }
                }
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Scrollable 5-Column Emoji Collection Grid
        if (gridCells.isEmpty()) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .fillMaxWidth()
              .height(172.dp)
              .padding(horizontal = 24.dp)
          ) {
            Text(
              text = when {
                searchQuery.isNotBlank() -> "No emojis matching \"$searchQuery\""
                selectedCategory == EmojiCategory.RECENT -> "Tap any emoji to send — your recently used emojis will appear here."
                selectedCategory == EmojiCategory.CUSTOM -> "No custom emojis added yet. Official admins can upload custom static or animated emojis."
                else -> "No emojis in this category yet."
              },
              color = TextTertiary,
              fontSize = 12.sp,
              textAlign = TextAlign.Center
            )
          }
        } else {
          LazyVerticalGrid(
            columns = GridCells.Fixed(5),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 160.dp, max = 224.dp)
              .testTag("emoji_picker_grid")
          ) {
            items(gridCells, key = { it.key }) { cell ->
              val lockedVip = cell is PickerEmojiCell.Custom &&
                cell.entity.accessType == "VIP" &&
                userVipLevel < cell.entity.minVipLevel.coerceAtLeast(1)
              val isPaid = cell is PickerEmojiCell.Custom &&
                cell.entity.accessType == "PAID" &&
                cell.entity.coinPrice > 0L
              val builtInChar = (cell as? PickerEmojiCell.BuiltIn)?.item?.characterType

              Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (lockedVip) Color(0xFF1D1A30) else Color(0xFF1D2235),
                border = when {
                  lockedVip || isPaid -> BorderStroke(0.8.dp, LivoGold.copy(alpha = 0.6f))
                  builtInChar != null -> BorderStroke(0.7.dp, LivoPinkGlowOrCyan(cell))
                  cell is PickerEmojiCell.Custom && cell.isAnimated -> BorderStroke(0.7.dp, LivoCyan.copy(alpha = 0.5f))
                  else -> null
                },
                modifier = Modifier
                  .heightIn(min = 60.dp)
                  .alpha(if (isMyReactionPlaying) 0.55f else 1f)
                  .clickable(enabled = !isMyReactionPlaying) {
                    when (cell) {
                      is PickerEmojiCell.BuiltIn -> onSelectBuiltInEmoji(cell.item)
                      is PickerEmojiCell.Custom -> onSelectCustomEmoji(cell.entity)
                    }
                  }
                  .testTag("emoji_cell_${cell.key}")
              ) {
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier.padding(4.dp)
                ) {
                  Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (cell.mediaUrl.isNotBlank()) {
                      LivoMediaImage(
                        model = cell.mediaUrl,
                        contentDescription = cell.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(36.dp)
                      )
                    } else if (builtInChar != null) {
                      CuteAnimatedCharacterSticker(
                        characterType = builtInChar,
                        isCompactPreview = true,
                        modifier = Modifier.size(38.dp)
                      )
                    } else {
                      Text(
                        text = cell.symbol,
                        fontSize = 28.sp,
                        modifier = Modifier.alpha(if (lockedVip) 0.55f else 1f)
                      )
                    }
                    if (cell is PickerEmojiCell.Custom) {
                      Text(
                        text = when {
                          cell.entity.accessType == "VIP" -> "VIP${cell.entity.minVipLevel.coerceAtLeast(1)}"
                          cell.entity.accessType == "PAID" -> "${cell.entity.coinPrice}🪙"
                          else -> cell.displayName
                        },
                        color = if (cell.entity.accessType != "FREE") LivoGoldLight else TextTertiary,
                        fontSize = 8.sp,
                        fontWeight = if (cell.entity.accessType != "FREE") FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                    } else if (builtInChar != null) {
                      Text(
                        text = cell.displayName,
                        color = TextSecondary,
                        fontSize = 8.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                    }
                  }
                  if (cell.isAnimated && cell is PickerEmojiCell.Custom) {
                    Text(
                      text = "GIF",
                      color = LivoCyanLight,
                      fontSize = 7.sp,
                      fontWeight = FontWeight.ExtraBold,
                      modifier = Modifier
                        .align(Alignment.TopEnd)
                        .background(Color(0xBB0B0E1E), RoundedCornerShape(4.dp))
                        .padding(horizontal = 3.dp, vertical = 1.dp)
                    )
                  }
                }
              }
            }
          }
        }

        // Quick Room Reaction Stickers Strip
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
          Text(
            text = "Stickers",
            color = LivoCyanLight,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(end = 8.dp)
          )
          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f)
          ) {
            items(RoomStickersCatalog.stickers, key = { it.code }) { st ->
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = LivoViolet.copy(alpha = 0.22f),
                border = BorderStroke(0.6.dp, LivoVioletLight.copy(alpha = 0.45f)),
                modifier = Modifier
                  .heightIn(min = 34.dp)
                  .clickable { onSelectSticker(st) }
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                  Text(st.emoji, fontSize = 17.sp)
                  Text(st.label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                }
              }
            }
          }
          TextButton(
            onClick = onDismiss,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            modifier = Modifier.height(32.dp)
          ) {
            Text("Done", color = LivoCyanLight, fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}

private fun LivoPinkGlowOrCyan(cell: PickerEmojiCell.BuiltIn): Color =
  when (cell.item.category) {
    EmojiCategory.HEARTS, EmojiCategory.LOVE -> Color(0xFFF472B6).copy(alpha = 0.45f)
    else -> LivoVioletLight.copy(alpha = 0.35f)
  }

/**
 * Renders a smooth, 100%-transparent-background animated reaction directly ABOVE a user's DP.
 * Never replaces or obscures the user's profile picture. Supports video-inspired cute animated
 * characters, cached Lottie JSON overlays, and transparent WebP/GIF custom media.
 */
@Composable
fun LargeAnimatedEmojiReactionView(
  event: RoomEmojiEventEntity,
  size: Dp = 56.dp,
  modifier: Modifier = Modifier
) {
  val style = remember(event.animationStyle) { EmojiAnimationStyle.fromRaw(event.animationStyle) }
  val characterType = remember(event.emojiId, event.emojiSymbol) {
    LivoEmojiCatalog.characterTypeFor(event.emojiId, event.emojiSymbol)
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
    val exitDelay = (event.durationMs - 360L).coerceAtLeast(800L)
    delay(exitDelay)
    exiting = true
  }

  val enterScale by animateFloatAsState(
    targetValue = when {
      exiting -> 0.55f
      entered -> 1.0f
      else -> 0.2f
    },
    animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMediumLow),
    label = "reaction_enter_scale_${event.eventId}"
  )
  val enterAlpha by animateFloatAsState(
    targetValue = when {
      exiting -> 0f
      entered -> 1f
      else -> 0f
    },
    animationSpec = tween(durationMillis = if (exiting) 320 else 180),
    label = "reaction_enter_alpha_${event.eventId}"
  )

  val infiniteTransition = rememberInfiniteTransition(label = "emoji_anim_${event.eventId}")
  val pulse by infiniteTransition.animateFloat(
    initialValue = 0.96f,
    targetValue = when (style) {
      EmojiAnimationStyle.HEART_BURST, EmojiAnimationStyle.CUTE_PULSE -> 1.12f
      EmojiAnimationStyle.FIRE_WAVE -> 1.10f
      else -> 1.07f
    },
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 380, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse
    ),
    label = "emoji_pulse"
  )
  val wobbleAngle by infiniteTransition.animateFloat(
    initialValue = when {
      characterType != null -> -3f
      style == EmojiAnimationStyle.LAUGH_BOUNCE || style == EmojiAnimationStyle.CLAP_SHAKE -> -10f
      style == EmojiAnimationStyle.KISS_SPARK || style == EmojiAnimationStyle.LOVE_FLOATING -> -6f
      else -> -3f
    },
    targetValue = when {
      characterType != null -> 3f
      style == EmojiAnimationStyle.LAUGH_BOUNCE || style == EmojiAnimationStyle.CLAP_SHAKE -> 10f
      style == EmojiAnimationStyle.KISS_SPARK || style == EmojiAnimationStyle.LOVE_FLOATING -> 6f
      else -> 3f
    },
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 280, easing = LinearEasing),
      repeatMode = RepeatMode.Reverse
    ),
    label = "emoji_wobble"
  )
  val floatOffsetY by infiniteTransition.animateFloat(
    initialValue = 0f,
    targetValue = -4f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 340, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse
    ),
    label = "emoji_float_y"
  )

  val accentGlow = when (style) {
    EmojiAnimationStyle.HEART_BURST, EmojiAnimationStyle.LOVE_FLOATING, EmojiAnimationStyle.KISS_SPARK -> Color(0xFFF43F5E)
    EmojiAnimationStyle.LAUGH_BOUNCE, EmojiAnimationStyle.CELEBRATION_CONFETTI, EmojiAnimationStyle.FIRE_WAVE -> Color(0xFFF59E0B)
    EmojiAnimationStyle.CUTE_PULSE -> Color(0xFFEC4899)
    EmojiAnimationStyle.LIKE_POP, EmojiAnimationStyle.CLAP_SHAKE -> Color(0xFF22D3EE)
    EmojiAnimationStyle.SPRING_POP -> LivoVioletLight
  }

  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .size(size)
      .offset(y = floatOffsetY.dp)
      .scale(enterScale)
      .alpha(enterAlpha)
      .testTag("large_animated_emoji_${event.emojiId}")
  ) {
    // Subtle transparent radial aura (never an opaque box)
    Box(
      modifier = Modifier
        .size(size * 0.92f)
        .clip(CircleShape)
        .background(
          Brush.radialGradient(
            listOf(
              accentGlow.copy(alpha = 0.24f),
              Color.Transparent
            )
          )
        )
    )

    if (remoteMediaUrl.isNotBlank()) {
      LivoMediaImage(
        model = remoteMediaUrl,
        contentDescription = event.emojiName,
        contentScale = ContentScale.Fit,
        modifier = Modifier
          .size(size * 0.92f)
          .scale(pulse)
          .rotate(wobbleAngle)
      )
    } else if (characterType != null) {
      CuteAnimatedCharacterSticker(
        characterType = characterType,
        animationUrl = lottieUri,
        isCompactPreview = false,
        modifier = Modifier
          .size(size)
          .scale(pulse)
          .rotate(wobbleAngle)
      )
    } else {
      if (lottieUri.isNotBlank()) {
        LottieAssetStickerOverlay(
          assetUri = lottieUri,
          modifier = Modifier.size(size)
        )
      }
      Text(
        text = event.emojiSymbol,
        fontSize = (size.value * 0.62f).sp,
        modifier = Modifier
          .scale(pulse)
          .rotate(wobbleAngle)
      )
    }
  }
}

/**
 * Audience-only reactions (for users NOT seated on voice seats).
 * Renders each sender's circular DP avatar with the animated character attached DIRECTLY ABOVE their DP.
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
      Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = Modifier.padding(top = 40.dp)
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xAA141728))
            .border(0.8.dp, LivoVioletLight.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp)
        ) {
          if (ev.userAvatar.isNotBlank()) {
            LivoMediaImage(
              model = ev.userAvatar,
              contentDescription = ev.userName,
              contentScale = ContentScale.Crop,
              modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
            )
          } else {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(34.dp)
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

        // Animated sticker positioned directly ABOVE the audience user's DP
        LargeAnimatedEmojiReactionView(
          event = ev,
          size = 50.dp,
          modifier = Modifier
            .align(Alignment.TopCenter)
            .offset(y = (-42).dp)
            .zIndex(20f)
        )
      }
    }
  }
}
