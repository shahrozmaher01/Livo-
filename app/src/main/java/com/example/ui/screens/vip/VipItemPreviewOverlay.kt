package com.example.ui.screens.vip

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.ShoppingCart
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.UserEntity
import com.example.data.model.VipInventoryEntity
import com.example.data.model.VipLevelConfigEntity
import com.example.data.repository.UserVipExtras
import com.example.data.repository.VipEntitlementRepository
import com.example.data.repository.VipOutfitCategory
import com.example.ui.components.LivoMediaImage
import com.example.ui.components.UserAvatar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VipItemPreviewOverlay(
  initialCategory: VipOutfitCategory,
  selectedLevel: Int,
  levelConfig: VipLevelConfigEntity?,
  currentUser: UserEntity?,
  vipInventory: List<VipInventoryEntity> = emptyList(),
  vipExtras: UserVipExtras = UserVipExtras(),
  onWearItem: (VipInventoryEntity) -> Unit = {},
  onUnequipItem: (VipInventoryEntity) -> Unit = {},
  onPurchaseClick: () -> Unit = {},
  onDismiss: () -> Unit
) {
  val categories = VipOutfitCategory.ordered
  val initialPage = categories.indexOf(initialCategory).coerceAtLeast(0)
  val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { categories.size })
  val coroutineScope = rememberCoroutineScope()
  val tierTheme = remember(selectedLevel) { VipTierThemes.forLevel(selectedLevel) }
  val tierMedia = remember(selectedLevel) { vipTierMediaFor(selectedLevel) }
  val artworkFilter = remember(selectedLevel, tierMedia.applyColorTint) {
    if (tierMedia.applyColorTint) tierTheme.artworkColorFilter() else null
  }
  var showRideTheater by remember { mutableStateOf(false) }

  BackHandler(enabled = showRideTheater) {
    showRideTheater = false
  }

  val now = System.currentTimeMillis()
  val currentCategory = categories[pagerState.currentPage]
  val currentItemId = currentCategory.itemIdForLevel(selectedLevel)
  val ownedItem = vipInventory.firstOrNull { inv ->
    inv.itemId == currentItemId && (
      inv.expiresAt == VipEntitlementRepository.PERMANENT_EXPIRES_AT ||
        inv.expiresAt <= 0L ||
        inv.expiresAt > now
      )
  }
  val isEquipped = ownedItem != null && when (currentCategory) {
    VipOutfitCategory.AVATAR_FRAME -> currentUser?.equippedFrameId == ownedItem.itemId
    VipOutfitCategory.ENTRANCE -> currentUser?.equippedEntryEffectId == ownedItem.itemId
    VipOutfitCategory.CHAT_BUBBLE -> currentUser?.chatBubbleId == ownedItem.itemId
    VipOutfitCategory.PROFILE_CARD -> currentUser?.equippedProfileCardId == ownedItem.itemId
    else -> vipExtras.equippedIdFor(currentCategory) == ownedItem.itemId
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black.copy(alpha = 0.86f))
      .clickable(onClick = onDismiss)
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding()
    ) {
      // Exact video mini thumbnail strip above the swipeable preview card
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 24.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 14.dp)
      ) {
        itemsIndexed(categories, key = { _, c -> c.name }) { idx, cat ->
          val active = idx == pagerState.currentPage
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (active) tierTheme.cardTop else tierTheme.cardBottom.copy(alpha = 0.8f),
            border = BorderStroke(
              width = if (active) 1.6.dp else 0.8.dp,
              color = if (active) tierTheme.accentBright else tierTheme.accentDeep.copy(alpha = 0.55f)
            ),
            modifier = Modifier
              .size(48.dp)
              .clip(RoundedCornerShape(10.dp))
              .clickable {
                coroutineScope.launch { pagerState.animateScrollToPage(idx) }
              }
              .testTag("vip_preview_thumb_${cat.name.lowercase()}")
          ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(4.dp)) {
              when (cat) {
                VipOutfitCategory.BADGE -> Image(painterResource(tierMedia.badgeRes), null, contentScale = ContentScale.Fit, colorFilter = artworkFilter, modifier = Modifier.fillMaxSize())
                VipOutfitCategory.AVATAR_FRAME -> Image(painterResource(tierMedia.avatarFrameRes), null, contentScale = ContentScale.Fit, colorFilter = artworkFilter, modifier = Modifier.fillMaxSize())
                VipOutfitCategory.PROFILE_CARD -> Image(painterResource(tierMedia.profileCardRes), null, contentScale = ContentScale.Fit, colorFilter = artworkFilter, modifier = Modifier.fillMaxSize())
                VipOutfitCategory.CHAT_BUBBLE -> Image(painterResource(tierMedia.chatBubbleRes), null, contentScale = ContentScale.Fit, colorFilter = artworkFilter, modifier = Modifier.fillMaxSize())
                VipOutfitCategory.TAG -> Image(painterResource(tierMedia.tagRes), null, contentScale = ContentScale.Fit, colorFilter = artworkFilter, modifier = Modifier.fillMaxSize())
                VipOutfitCategory.VOICE_WAVE -> Image(painterResource(tierMedia.voiceWaveRes), null, contentScale = ContentScale.Fit, colorFilter = artworkFilter, modifier = Modifier.fillMaxSize())
                VipOutfitCategory.RIDE -> Image(painterResource(tierMedia.rideThumbRes), null, contentScale = ContentScale.Crop, colorFilter = artworkFilter, modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)))
                else -> Text(cat.previewEmoji, fontSize = if (active) 20.sp else 16.sp)
              }
            }
          }
        }
      }

      HorizontalPager(
        state = pagerState,
        contentPadding = PaddingValues(horizontal = 34.dp),
        pageSpacing = 14.dp,
        modifier = Modifier
          .fillMaxWidth()
          .height(392.dp)
      ) { page ->
        val category = categories[page]
        val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).let { abs(it) }
        val scale = (1f - pageOffset * 0.08f).coerceIn(0.88f, 1f)
        val alphaVal = (1f - pageOffset * 0.35f).coerceIn(0.58f, 1f)

        Surface(
          shape = RoundedCornerShape(22.dp),
          color = Color.Transparent,
          border = BorderStroke(
            1.6.dp,
            Brush.verticalGradient(listOf(tierTheme.accentBright, tierTheme.accentDeep))
          ),
          modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
              scaleX = scale
              scaleY = scale
              alpha = alphaVal
            }
            .clickable(enabled = category == VipOutfitCategory.RIDE) {
              showRideTheater = true
            }
            .testTag("vip_preview_card_${category.name.lowercase()}")
        ) {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(
                Brush.verticalGradient(
                  listOf(tierTheme.cardTop, tierTheme.cardMid, tierTheme.cardBottom)
                )
              )
              .padding(20.dp)
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxSize()
            ) {
              val pageItemId = category.itemIdForLevel(selectedLevel)
              val pageOwned = vipInventory.firstOrNull { inv ->
                inv.itemId == pageItemId && (
                  inv.expiresAt == VipEntitlementRepository.PERMANENT_EXPIRES_AT ||
                    inv.expiresAt <= 0L ||
                    inv.expiresAt > now
                  )
              }
              val pageStatusLabel = when {
                pageOwned == null -> "Requires VIP $selectedLevel"
                pageOwned.expiresAt == VipEntitlementRepository.PERMANENT_EXPIRES_AT || pageOwned.expiresAt <= 0L -> "Owned • Permanent"
                else -> {
                  val fmt = SimpleDateFormat("MMM dd", Locale.getDefault())
                  "Owned • Exp ${fmt.format(Date(pageOwned.expiresAt))}"
                }
              }
              val pageStatusBg = when {
                pageOwned == null -> Color(0xFF1F2430)
                pageOwned.expiresAt == VipEntitlementRepository.PERMANENT_EXPIRES_AT || pageOwned.expiresAt <= 0L -> Color(0xFF14532D)
                else -> tierTheme.pillBg
              }
              val pageStatusTextColor = when {
                pageOwned == null -> Color(0xFFCBD5E1)
                pageOwned.expiresAt == VipEntitlementRepository.PERMANENT_EXPIRES_AT || pageOwned.expiresAt <= 0L -> Color(0xFF86EFAC)
                else -> tierTheme.accentBright
              }

              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tierTheme.pillBg,
                    border = BorderStroke(0.9.dp, tierTheme.accentPrimary)
                  ) {
                    Text(
                      text = "VIP $selectedLevel",
                      color = tierTheme.accentBright,
                      fontSize = 11.sp,
                      fontWeight = FontWeight.ExtraBold,
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                  }
                  Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = pageStatusBg,
                    border = BorderStroke(0.7.dp, pageStatusTextColor.copy(alpha = 0.55f)),
                    modifier = Modifier.testTag("vip_preview_status_${category.name.lowercase()}")
                  ) {
                    Text(
                      text = pageStatusLabel,
                      color = pageStatusTextColor,
                      fontSize = 10.sp,
                      fontWeight = FontWeight.Bold,
                      maxLines = 1,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                  }
                }
                if (category.isAnimated) {
                  Surface(
                    shape = CircleShape,
                    color = tierTheme.accentPrimary.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, tierTheme.accentBright)
                  ) {
                    Icon(
                      imageVector = Icons.Filled.PlayArrow,
                      contentDescription = "Animated preview",
                      tint = tierTheme.accentBright,
                      modifier = Modifier
                        .padding(5.dp)
                        .size(16.dp)
                    )
                  }
                }
              }

              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .fillMaxWidth()
                  .weight(1f)
              ) {
                VipCategoryPreviewStage(
                  category = category,
                  selectedLevel = selectedLevel,
                  levelConfig = levelConfig,
                  currentUser = currentUser,
                  tierTheme = tierTheme,
                  tierMedia = tierMedia,
                  onOpenRideFullscreen = { showRideTheater = true }
                )
              }

              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
              ) {
                Text(
                  text = category.displayName,
                  color = tierTheme.accentBright,
                  fontSize = 19.sp,
                  fontWeight = FontWeight.ExtraBold,
                  textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = category.shortDescription,
                  color = tierTheme.textSoft,
                  fontSize = 12.sp,
                  lineHeight = 16.sp,
                  textAlign = TextAlign.Center,
                  maxLines = 3,
                  overflow = TextOverflow.Ellipsis
                )
                if (category == VipOutfitCategory.RIDE) {
                  Spacer(modifier = Modifier.height(8.dp))
                  OutlinedButton(
                    onClick = { showRideTheater = true },
                    border = BorderStroke(1.dp, tierTheme.accentBright),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = tierTheme.accentBright),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                  ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Play Full-Screen Ride", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                  }
                }
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Ownership-aware Wear / Unequip / Purchase + Close Preview action row
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 24.dp)
      ) {
        Surface(
          shape = RoundedCornerShape(26.dp),
          color = Color(0xFF191919).copy(alpha = 0.94f),
          border = BorderStroke(1.1.dp, tierTheme.accentPrimary),
          modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(26.dp))
            .clickable(onClick = onDismiss)
            .testTag("vip_close_preview_button")
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
          ) {
            Icon(Icons.Filled.Close, contentDescription = "Close Preview", tint = tierTheme.accentBright, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Close Preview", color = tierTheme.accentBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
          }
        }

        // Wear / Unequip / Purchase based strictly on real ownership
        Surface(
          shape = RoundedCornerShape(26.dp),
          color = Color.Transparent,
          border = BorderStroke(1.1.dp, tierTheme.accentBright),
          modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(
              Brush.horizontalGradient(listOf(tierTheme.buttonStart, tierTheme.buttonMid, tierTheme.buttonEnd))
            )
            .clickable {
              when {
                ownedItem != null && isEquipped -> onUnequipItem(ownedItem)
                ownedItem != null -> onWearItem(ownedItem)
                else -> {
                  onDismiss()
                  onPurchaseClick()
                }
              }
            }
            .testTag("vip_preview_action_button")
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
          ) {
            val (icon, label) = when {
              ownedItem != null && isEquipped -> Icons.Filled.RemoveCircleOutline to "Unequip"
              ownedItem != null -> Icons.Filled.Checkroom to "Wear"
              else -> Icons.Filled.ShoppingCart to "Purchase"
            }
            Icon(icon, contentDescription = label, tint = tierTheme.buttonText, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(label, color = tierTheme.buttonText, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
          }
        }
      }
    }

    AnimatedVisibility(
      visible = showRideTheater,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.fillMaxSize()
    ) {
      VipRideFullscreenTheater(
        selectedLevel = selectedLevel,
        tierTheme = tierTheme,
        tierMedia = tierMedia,
        onClose = { showRideTheater = false }
      )
    }
  }
}

@Composable
private fun VipCategoryPreviewStage(
  category: VipOutfitCategory,
  selectedLevel: Int,
  levelConfig: VipLevelConfigEntity?,
  currentUser: UserEntity?,
  tierTheme: VipTierVisualTheme,
  tierMedia: VipTierMedia,
  onOpenRideFullscreen: () -> Unit
) {
  val inf = rememberInfiniteTransition(label = "vip_preview_${category.name}")
  val pulse by inf.animateFloat(
    initialValue = 0.90f,
    targetValue = 1.08f,
    animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "pulse"
  )
  val spin by inf.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec = infiniteRepeatable(tween(7500, easing = LinearEasing)),
    label = "spin"
  )
  val userName = currentUser?.nickname?.ifBlank { "MILO VIP" } ?: "MILO VIP"
  val userMiloId = currentUser?.livoId?.takeIf { it > 0L }?.toString() ?: "—"
  val colorFilter = remember(tierTheme.level, tierMedia.applyColorTint) {
    if (tierMedia.applyColorTint) tierTheme.artworkColorFilter() else null
  }

  when (category) {
    VipOutfitCategory.HIGHLIGHT_NAME -> {
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = tierTheme.bgDark.copy(alpha = 0.92f),
        border = BorderStroke(1.6.dp, Brush.horizontalGradient(listOf(tierTheme.accentBright, tierTheme.accentPrimary, tierTheme.accentBright))),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp)
        ) {
          Text(
            text = "VIP $selectedLevel • $userName",
            color = tierTheme.accentBright,
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.scale(0.96f + (pulse - 0.90f) * 0.25f)
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text("${tierTheme.title} nickname glow", color = tierTheme.textSoft, fontSize = 11.sp)
        }
      }
    }

    VipOutfitCategory.BADGE -> {
      Box(contentAlignment = Alignment.Center, modifier = Modifier.size(182.dp)) {
        Canvas(modifier = Modifier.fillMaxSize().rotate(spin)) {
          drawCircle(
            brush = Brush.sweepGradient(listOf(Color.Transparent, tierTheme.accentBright, tierTheme.accentPrimary, Color.Transparent)),
            style = Stroke(width = 2.6.dp.toPx())
          )
        }
        val customBadgeUrl = levelConfig?.badgeIconUrl.orEmpty()
        if (customBadgeUrl.isNotBlank()) {
          LivoMediaImage(
            model = customBadgeUrl,
            contentDescription = "VIP $selectedLevel badge",
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(144.dp)
          )
        } else {
          Image(
            painter = painterResource(id = tierMedia.badgeRes),
            contentDescription = "VIP $selectedLevel dragon badge",
            contentScale = ContentScale.Fit,
            colorFilter = colorFilter,
            modifier = Modifier
              .size(152.dp)
              .scale(pulse * 0.97f)
          )
        }
      }
    }

    VipOutfitCategory.AVATAR_FRAME -> {
      Box(contentAlignment = Alignment.Center, modifier = Modifier.size(196.dp)) {
        // Real user DP centered directly inside the transparent dragon wreath opening
        UserAvatar(
          photoUrl = currentUser?.avatarUrl,
          equippedFrameId = null,
          size = 112.dp
        )
        Image(
          painter = painterResource(id = tierMedia.avatarFrameRes),
          contentDescription = "VIP $selectedLevel avatar frame",
          contentScale = ContentScale.Fit,
          colorFilter = colorFilter,
          modifier = Modifier
            .fillMaxSize()
            .scale(0.98f + (pulse - 0.90f) * 0.14f)
        )
      }
    }

    VipOutfitCategory.PROFILE_CARD -> {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .fillMaxWidth()
          .height(178.dp)
      ) {
        // Real user avatar centered right behind the transparent winged crest opening
        UserAvatar(
          photoUrl = currentUser?.avatarUrl,
          equippedFrameId = null,
          size = 64.dp,
          modifier = Modifier.offset(y = (-4).dp)
        )
        Image(
          painter = painterResource(id = tierMedia.profileCardRes),
          contentDescription = "VIP $selectedLevel profile card",
          contentScale = ContentScale.Fit,
          colorFilter = colorFilter,
          modifier = Modifier.fillMaxSize()
        )
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 2.dp)
        ) {
          Text(
            text = userName,
            color = tierTheme.accentBright,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = "ID: $userMiloId",
            color = tierTheme.textSoft,
            fontSize = 10.5.sp
          )
        }
      }
    }

    VipOutfitCategory.CHAT_BUBBLE -> {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .fillMaxWidth()
          .height(142.dp)
      ) {
        Image(
          painter = painterResource(id = tierMedia.chatBubbleRes),
          contentDescription = "VIP $selectedLevel chat bubble",
          contentScale = ContentScale.Fit,
          colorFilter = colorFilter,
          modifier = Modifier.fillMaxSize()
        )
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.padding(horizontal = 42.dp, vertical = 12.dp)
        ) {
          Text(
            text = levelConfig?.sampleBubbleText?.ifBlank { "Welcome to MILO VIP!" } ?: "Welcome to MILO VIP!",
            color = Color.White,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }

    VipOutfitCategory.TAG -> {
      Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(92.dp)) {
        Image(
          painter = painterResource(id = tierMedia.tagRes),
          contentDescription = "VIP $selectedLevel tag",
          contentScale = ContentScale.Fit,
          colorFilter = colorFilter,
          modifier = Modifier
            .fillMaxWidth(0.88f)
            .fillMaxHeight()
            .scale(pulse * 0.96f)
        )
      }
    }

    VipOutfitCategory.ENTRANCE -> {
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        border = BorderStroke(1.5.dp, tierTheme.accentBright),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .background(Brush.horizontalGradient(listOf(tierTheme.accentDeep, tierTheme.cardMid, Color.Black.copy(alpha = 0.88f))))
            .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
          Box(contentAlignment = Alignment.Center, modifier = Modifier.size(58.dp)) {
            UserAvatar(photoUrl = currentUser?.avatarUrl, equippedFrameId = null, size = 34.dp)
            Image(
              painter = painterResource(id = tierMedia.avatarFrameRes),
              contentDescription = null,
              contentScale = ContentScale.Fit,
              colorFilter = colorFilter,
              modifier = Modifier.fillMaxSize()
            )
          }
          Spacer(modifier = Modifier.width(8.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "$userName entered",
              color = tierTheme.accentBright,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 13.5.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Text("Welcome to the live stream...", color = tierTheme.textSoft, fontSize = 11.sp, maxLines = 1)
          }
          Image(
            painter = painterResource(id = tierMedia.badgeRes),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            colorFilter = colorFilter,
            modifier = Modifier.size(36.dp)
          )
        }
      }
    }

    VipOutfitCategory.VOICE_WAVE -> {
      Box(contentAlignment = Alignment.Center, modifier = Modifier.size(196.dp)) {
        val ring1 by inf.animateFloat(0.68f, 1.04f, infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Restart), "r1")
        val ring2 by inf.animateFloat(0.50f, 1.0f, infiniteRepeatable(tween(1500, delayMillis = 420, easing = FastOutSlowInEasing), RepeatMode.Restart), "r2")
        Canvas(modifier = Modifier.fillMaxSize()) {
          val maxR = size.minDimension / 2f
          drawCircle(
            color = tierTheme.accentBright.copy(alpha = (1.04f - ring1).coerceIn(0f, 0.72f)),
            radius = maxR * ring1,
            style = Stroke(width = 2.8.dp.toPx())
          )
          drawCircle(
            color = tierTheme.accentPrimary.copy(alpha = (1f - ring2).coerceIn(0f, 0.72f)),
            radius = maxR * ring2,
            style = Stroke(width = 2.2.dp.toPx())
          )
        }
        Image(
          painter = painterResource(id = tierMedia.voiceWaveRes),
          contentDescription = "VIP $selectedLevel voice wave",
          contentScale = ContentScale.Fit,
          colorFilter = colorFilter,
          modifier = Modifier
            .size(172.dp)
            .scale(0.95f + (pulse - 0.90f) * 0.45f)
        )
        UserAvatar(photoUrl = currentUser?.avatarUrl, equippedFrameId = null, size = 76.dp)
      }
    }

    VipOutfitCategory.RIDE -> {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .fillMaxWidth()
          .height(182.dp)
          .clip(RoundedCornerShape(16.dp))
          .border(1.3.dp, tierTheme.accentBright, RoundedCornerShape(16.dp))
          .clickable(onClick = onOpenRideFullscreen)
      ) {
        Image(
          painter = painterResource(id = tierMedia.rideThumbRes),
          contentDescription = "VIP $selectedLevel dragon ride preview",
          contentScale = ContentScale.Crop,
          colorFilter = colorFilter,
          modifier = Modifier.fillMaxSize()
        )
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.22f))
        )
        Surface(
          shape = CircleShape,
          color = Color.Black.copy(alpha = 0.62f),
          border = BorderStroke(1.6.dp, tierTheme.accentBright),
          modifier = Modifier.size(56.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.PlayArrow, contentDescription = "Play Ride with Sound", tint = tierTheme.accentBright, modifier = Modifier.size(32.dp))
          }
        }
      }
    }
  }
}

@Composable
private fun VipRideFullscreenTheater(
  selectedLevel: Int,
  tierTheme: VipTierVisualTheme,
  tierMedia: VipTierMedia,
  onClose: () -> Unit
) {
  var isReady by remember(tierMedia.rideVideoRes) { mutableStateOf(false) }
  var isEnded by remember(tierMedia.rideVideoRes) { mutableStateOf(false) }
  var replaySignal by remember(tierMedia.rideVideoRes) { mutableStateOf(0) }

  val inf = rememberInfiniteTransition(label = "ride_theater_wait")
  val hourglassAngle by inf.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing)),
    label = "hourglass"
  )

  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black)
      .clickable(onClick = onClose)
      .testTag("vip_ride_fullscreen_theater")
  ) {
    // Real full-screen VIP 1 (Fire Dragon) / VIP 2 (Ice Dragon) MP4 video WITH original roaring audio!
    VipVideoPlayer(
      rawResId = tierMedia.rideVideoRes,
      muted = false,
      repeat = false,
      replaySignal = replaySignal,
      onReadyChanged = { ready -> isReady = ready },
      onPlaybackEnded = { isEnded = true },
      modifier = Modifier.fillMaxSize()
    )

    if (!isReady) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .fillMaxSize()
          .background(Color.Black.copy(alpha = 0.85f))
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(
            imageVector = Icons.Filled.HourglassTop,
            contentDescription = "Loading ride effect",
            tint = tierTheme.accentBright,
            modifier = Modifier
              .size(48.dp)
              .rotate(hourglassAngle)
          )
          Spacer(modifier = Modifier.height(12.dp))
          Text("Loading VIP $selectedLevel Ride...", color = tierTheme.accentBright, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
      }
    }

    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent, Color.Black.copy(alpha = 0.65f))
          )
        )
    )

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .navigationBarsPadding()
        .padding(bottom = 36.dp)
    ) {
      Text(
        text = "VIP $selectedLevel • ${tierTheme.title} Ride",
        color = tierTheme.accentBright,
        fontSize = 17.sp,
        fontWeight = FontWeight.ExtraBold
      )
      Spacer(modifier = Modifier.height(12.dp))
      Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        if (isEnded) {
          Surface(
            shape = RoundedCornerShape(24.dp),
            color = tierTheme.pillBg.copy(alpha = 0.90f),
            border = BorderStroke(1.dp, tierTheme.accentBright),
            modifier = Modifier
              .defaultMinSize(minHeight = 48.dp)
              .clip(RoundedCornerShape(24.dp))
              .clickable {
                isEnded = false
                replaySignal += 1
              }
              .testTag("vip_ride_replay_button")
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
              Icon(Icons.Filled.Replay, contentDescription = "Replay", tint = tierTheme.accentBright, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Replay", color = tierTheme.accentBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
          }
        }
        Surface(
          shape = RoundedCornerShape(24.dp),
          color = Color.Black.copy(alpha = 0.72f),
          border = BorderStroke(1.dp, tierTheme.accentBright),
          modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClose)
            .testTag("vip_ride_close_button")
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
          ) {
            Icon(Icons.Filled.Close, contentDescription = "Close", tint = tierTheme.accentBright, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Close Preview", color = tierTheme.accentBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
          }
        }
      }
    }
  }
}
