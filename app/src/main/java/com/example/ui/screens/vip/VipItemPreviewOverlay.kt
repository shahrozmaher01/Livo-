package com.example.ui.screens.vip

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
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
  var showRideTheater by remember { mutableStateOf(false) }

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
            Box(contentAlignment = Alignment.Center) {
              Text(cat.previewEmoji, fontSize = if (active) 20.sp else 16.sp)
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
  onOpenRideFullscreen: () -> Unit
) {
  val inf = rememberInfiniteTransition(label = "vip_preview_${category.name}")
  val pulse by inf.animateFloat(
    initialValue = 0.85f,
    targetValue = 1.15f,
    animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "pulse"
  )
  val spin by inf.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec = infiniteRepeatable(tween(7000, easing = LinearEasing)),
    label = "spin"
  )
  val userName = currentUser?.nickname?.ifBlank { "MILO VIP" } ?: "MILO VIP"
  val userMiloId = currentUser?.livoId?.takeIf { it > 0L }?.toString() ?: "—"
  val colorFilter = remember(tierTheme.level) { tierTheme.artworkColorFilter() }
  val previewCrest = if (LocalInspectionMode.current) painterResource(R.drawable.img_vip_crest_medallion_1798206156095) else null
  val previewDragonBg = if (LocalInspectionMode.current) painterResource(R.drawable.img_vip_dragon_bg_1798206154796) else null
  val previewRide = if (LocalInspectionMode.current) painterResource(R.drawable.img_vip_ride_dragon_1798206155660) else null

  when (category) {
    VipOutfitCategory.HIGHLIGHT_NAME -> {
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = tierTheme.bgDark,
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
            modifier = Modifier.scale(0.96f + (pulse - 0.85f) * 0.14f)
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text("${tierTheme.title} nickname glow", color = tierTheme.textSoft, fontSize = 11.sp)
        }
      }
    }

    VipOutfitCategory.BADGE -> {
      Box(contentAlignment = Alignment.Center, modifier = Modifier.size(168.dp)) {
        Canvas(modifier = Modifier.fillMaxSize().rotate(spin)) {
          drawCircle(
            brush = Brush.sweepGradient(listOf(Color.Transparent, tierTheme.accentBright, tierTheme.accentPrimary, Color.Transparent)),
            style = Stroke(width = 3.dp.toPx())
          )
        }
        val customBadgeUrl = levelConfig?.badgeIconUrl.orEmpty()
        if (customBadgeUrl.isNotBlank()) {
          LivoMediaImage(
            model = customBadgeUrl,
            contentDescription = "VIP $selectedLevel badge",
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(126.dp).clip(CircleShape)
          )
        } else {
          AsyncImage(
            model = R.drawable.img_vip_crest_medallion_1798206156095,
            contentDescription = "VIP $selectedLevel dragon crest badge",
            placeholder = previewCrest,
            error = previewCrest,
            contentScale = ContentScale.Crop,
            colorFilter = colorFilter,
            modifier = Modifier
              .size(134.dp)
              .clip(CircleShape)
              .border(2.dp, tierTheme.accentBright, CircleShape)
          )
        }
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = tierTheme.pillBg,
          border = BorderStroke(1.dp, tierTheme.accentBright),
          modifier = Modifier.align(Alignment.BottomCenter)
        ) {
          Text(
            text = "VIP $selectedLevel",
            color = tierTheme.accentBright,
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
          )
        }
      }
    }

    VipOutfitCategory.AVATAR_FRAME -> {
      Box(contentAlignment = Alignment.Center, modifier = Modifier.size(166.dp)) {
        Canvas(modifier = Modifier.fillMaxSize().rotate(-spin)) {
          drawCircle(
            brush = Brush.sweepGradient(listOf(tierTheme.accentBright, tierTheme.accentPrimary, tierTheme.accentDeep, tierTheme.accentBright)),
            style = Stroke(width = 5.dp.toPx())
          )
        }
        Canvas(modifier = Modifier.size(144.dp).scale(pulse * 0.94f)) {
          drawCircle(color = tierTheme.accentBright.copy(alpha = 0.28f), style = Stroke(width = 2.dp.toPx()))
        }
        UserAvatar(
          photoUrl = currentUser?.avatarUrl,
          equippedFrameId = "vip_frame_$selectedLevel",
          size = 110.dp
        )
      }
    }

    VipOutfitCategory.PROFILE_CARD -> {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = tierTheme.bgDark,
        border = BorderStroke(1.4.dp, tierTheme.accentBright),
        modifier = Modifier
          .fillMaxWidth()
          .height(148.dp)
      ) {
        Box(modifier = Modifier.fillMaxSize()) {
          AsyncImage(
            model = R.drawable.img_vip_dragon_bg_1798206154796,
            contentDescription = "VIP profile card banner",
            placeholder = previewDragonBg,
            error = previewDragonBg,
            contentScale = ContentScale.Crop,
            colorFilter = colorFilter,
            modifier = Modifier.fillMaxSize().alpha(0.68f)
          )
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.78f), Color.Black.copy(alpha = 0.26f))))
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxSize()
              .padding(14.dp)
          ) {
            UserAvatar(photoUrl = currentUser?.avatarUrl, size = 60.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column {
              Text(userName, color = tierTheme.accentBright, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
              Text("ID: $userMiloId", color = tierTheme.textSoft, fontSize = 11.sp)
              Spacer(modifier = Modifier.height(6.dp))
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = tierTheme.accentPrimary.copy(alpha = 0.26f),
                border = BorderStroke(0.8.dp, tierTheme.accentBright)
              ) {
                Text(
                  text = "VIP $selectedLevel • ${tierTheme.title}",
                  color = tierTheme.accentBright,
                  fontSize = 9.5.sp,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
              }
            }
          }
        }
      }
    }

    VipOutfitCategory.CHAT_BUBBLE -> {
      Surface(
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 6.dp),
        color = tierTheme.cardTop.copy(alpha = 0.9f),
        border = BorderStroke(1.6.dp, Brush.horizontalGradient(listOf(tierTheme.accentBright, tierTheme.accentDeep, tierTheme.accentBright))),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
          Text("VIP $selectedLevel • $userName", color = tierTheme.accentBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = levelConfig?.sampleBubbleText?.ifBlank { "Welcome to MILO VIP!" } ?: "Welcome to MILO VIP!",
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
          )
        }
      }
    }

    VipOutfitCategory.TAG -> {
      Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent,
        border = BorderStroke(1.5.dp, tierTheme.accentBright)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .background(Brush.horizontalGradient(listOf(tierTheme.accentDeep, tierTheme.cardMid, tierTheme.accentDeep)))
            .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
          Text("👑", fontSize = 18.sp)
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = levelConfig?.tagLabel?.ifBlank { "VIP $selectedLevel" } ?: "VIP $selectedLevel",
            color = tierTheme.accentBright,
            fontWeight = FontWeight.Black,
            fontSize = 15.sp,
            letterSpacing = 1.sp
          )
        }
      }
    }

    VipOutfitCategory.ENTRANCE -> {
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        border = BorderStroke(1.4.dp, tierTheme.accentBright),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .background(Brush.horizontalGradient(listOf(tierTheme.accentDeep, tierTheme.cardMid, Color.Black.copy(alpha = 0.85f))))
            .padding(12.dp)
        ) {
          UserAvatar(photoUrl = currentUser?.avatarUrl, size = 46.dp)
          Spacer(modifier = Modifier.width(10.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "$userName entered",
              color = tierTheme.accentBright,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 13.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Text("Welcome to the live stream...", color = tierTheme.textSoft, fontSize = 11.sp, maxLines = 1)
          }
          Text("✨", fontSize = 20.sp)
        }
      }
    }

    VipOutfitCategory.VOICE_WAVE -> {
      Box(contentAlignment = Alignment.Center, modifier = Modifier.size(182.dp)) {
        val ring1 by inf.animateFloat(0.6f, 1.0f, infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Restart), "r1")
        val ring2 by inf.animateFloat(0.4f, 1.0f, infiniteRepeatable(tween(1500, delayMillis = 450, easing = FastOutSlowInEasing), RepeatMode.Restart), "r2")
        Canvas(modifier = Modifier.fillMaxSize()) {
          val maxR = size.minDimension / 2f
          drawCircle(
            color = tierTheme.accentBright.copy(alpha = (1f - ring1).coerceIn(0f, 0.85f)),
            radius = maxR * ring1,
            style = Stroke(width = 3.2.dp.toPx())
          )
          drawCircle(
            color = tierTheme.accentPrimary.copy(alpha = (1f - ring2).coerceIn(0f, 0.85f)),
            radius = maxR * ring2,
            style = Stroke(width = 2.6.dp.toPx())
          )
        }
        UserAvatar(photoUrl = currentUser?.avatarUrl, size = 86.dp)
      }
    }

    VipOutfitCategory.RIDE -> {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .fillMaxWidth()
          .height(176.dp)
          .clip(RoundedCornerShape(16.dp))
          .border(1.2.dp, tierTheme.accentBright, RoundedCornerShape(16.dp))
          .clickable(onClick = onOpenRideFullscreen)
      ) {
        AsyncImage(
          model = R.drawable.img_vip_ride_dragon_1798206155660,
          contentDescription = "VIP $selectedLevel dragon ride preview",
          placeholder = previewRide,
          error = previewRide,
          contentScale = ContentScale.Crop,
          colorFilter = colorFilter,
          modifier = Modifier.fillMaxSize()
        )
        Surface(
          shape = CircleShape,
          color = Color.Black.copy(alpha = 0.58f),
          border = BorderStroke(1.5.dp, tierTheme.accentBright),
          modifier = Modifier.size(52.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.PlayArrow, contentDescription = "Play Ride", tint = tierTheme.accentBright, modifier = Modifier.size(30.dp))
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
  onClose: () -> Unit
) {
  var isLoading by remember { mutableStateOf(true) }
  LaunchedEffect(Unit) {
    delay(800L)
    isLoading = false
  }
  val inf = rememberInfiniteTransition(label = "ride_theater")
  val dragonScale by inf.animateFloat(
    initialValue = 1.0f,
    targetValue = 1.1f,
    animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "dragonScale"
  )
  val hourglassAngle by inf.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing)),
    label = "hourglass"
  )
  val colorFilter = remember(tierTheme.level) { tierTheme.artworkColorFilter() }
  val previewRide = if (LocalInspectionMode.current) painterResource(R.drawable.img_vip_ride_dragon_1798206155660) else null

  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black)
      .clickable(onClick = onClose)
  ) {
    if (isLoading) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
          imageVector = Icons.Filled.HourglassTop,
          contentDescription = "Loading ride effect",
          tint = VipTierThemes.PrivilegeGoldBright,
          modifier = Modifier
            .size(48.dp)
            .rotate(hourglassAngle)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text("Loading...", color = VipTierThemes.PrivilegeGoldBright, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
      }
    } else {
      AsyncImage(
        model = R.drawable.img_vip_ride_dragon_1798206155660,
        contentDescription = "VIP $selectedLevel dragon ride",
        placeholder = previewRide,
        error = previewRide,
        contentScale = ContentScale.Crop,
        colorFilter = colorFilter,
        modifier = Modifier
          .fillMaxSize()
          .scale(dragonScale)
      )
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              listOf(Color.Black.copy(alpha = 0.4f), Color.Transparent, Color.Black.copy(alpha = 0.72f))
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
        Text("VIP $selectedLevel • ${tierTheme.title} Ride", color = tierTheme.accentBright, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(modifier = Modifier.height(10.dp))
        Surface(
          shape = RoundedCornerShape(24.dp),
          color = Color.Black.copy(alpha = 0.65f),
          border = BorderStroke(1.dp, tierTheme.accentBright),
          modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClose)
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
