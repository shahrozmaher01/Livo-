package com.example.ui.screens.room

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.DynamicGiftEntity
import com.example.data.model.GiftLocation
import com.example.data.model.RoomEntity
import com.example.data.model.UserEntity
import com.example.data.repository.GiftAnimPosition
import com.example.data.repository.GiftDisplayMode
import com.example.data.repository.LivoRepository
import com.example.data.repository.LuckyGiftConfig
import com.example.ui.components.AnimatedCosmeticImage
import com.example.ui.components.Media3VideoOverlay
import com.example.ui.components.UserAvatar
import com.example.ui.theme.LivoGold
import com.example.ui.theme.LivoGoldLight
import com.example.ui.theme.LivoRose
import com.example.ui.theme.SpeakingGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin

/**
 * Dedicated Lucky Gift Play Interface supporting:
 * - Full Screen or Half Screen mode controlled by Official Panel [LuckyGiftConfig.displayMode]
 * - Live real Firebase/Room wallet balance strictly via [LivoRepository.observeWallet]
 * - Repeat sending (toggle + repeatable Send taps + configurable quantity selector)
 * - Idempotent duplicate-prevention key per send (never double-deducts)
 * - Manual Back/Close control (never auto-closes while manualCloseRequired is true)
 * - Keeps Voice Room, mic, and seat connected throughout
 */
@Composable
fun LuckyGiftPlayDialog(
  room: RoomEntity,
  gift: DynamicGiftEntity,
  recipientIds: List<String>,
  recipientName: String,
  recipientAvatar: String,
  repository: LivoRepository,
  onOpenWallet: () -> Unit,
  onGiftSentSuccess: (bannerText: String) -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val senderId = currentUser?.id.orEmpty()
  val wallet by remember(senderId) {
    repository.observeWallet(senderId)
  }.collectAsState(initial = null)
  val liveBalance = wallet?.balance ?: 0L

  val configsMap by repository.luckyGiftConfig.configs.collectAsState()
  val cfg = remember(configsMap, gift.id) { repository.luckyGiftConfig.getConfig(gift.id) }
  val isFullScreen = cfg.displayMode == GiftDisplayMode.FULL_SCREEN

  val allowedQtys = remember(cfg) { cfg.allowedQuantities() }
  var selectedQty by remember(cfg, allowedQtys) { mutableStateOf(allowedQtys.firstOrNull() ?: 1) }
  var repeatEnabled by remember(cfg) { mutableStateOf(cfg.repeatSendEnabled) }
  var isSending by remember { mutableStateOf(false) }
  var totalSentCount by remember { mutableStateOf(0) }
  var burstTrigger by remember { mutableStateOf(0) }
  var statusBanner by remember { mutableStateOf<String?>(null) }
  var errorText by remember { mutableStateOf<String?>(null) }
  var lastSendTxId by remember { mutableStateOf("") }
  var showBurstOverlay by remember { mutableStateOf(false) }

  val targetCount = recipientIds.distinct().size.coerceAtLeast(1)
  val totalCost = gift.coinPrice * selectedQty * targetCount
  val canAfford = liveBalance >= totalCost

  val animSource = remember(cfg.animationUrl, gift.videoUrl, gift.animationBase64, gift.animationMimeType) {
    when {
      cfg.animationUrl.isNotBlank() -> cfg.animationUrl
      gift.videoUrl.isNotBlank() -> gift.videoUrl
      gift.animationBase64.isNotBlank() -> {
        val raw = gift.animationBase64.trim()
        if (raw.startsWith("data:", true) || raw.startsWith("http", true) || raw.startsWith("livo-media://", true)) {
          raw
        } else {
          "data:${gift.animationMimeType.ifBlank { "image/gif" }};base64,$raw"
        }
      }
      gift.iconUrl.isNotBlank() -> gift.iconUrl
      else -> ""
    }
  }
  val isVideo = animSource.endsWith(".mp4", ignoreCase = true) ||
    animSource.startsWith("data:video/", ignoreCase = true) ||
    gift.videoUrl.isNotBlank()

  // Optional auto-close ONLY if Official Panel explicitly turned off manualCloseRequired AND turned on autoClose.
  LaunchedEffect(burstTrigger, cfg.manualCloseRequired, cfg.autoClose) {
    if (burstTrigger > 0) {
      showBurstOverlay = true
      delay(cfg.animationDurationMs.coerceIn(1500L, 12_000L))
      showBurstOverlay = false
      if (!cfg.manualCloseRequired && cfg.autoClose) {
        onDismiss()
      }
    }
  }

  val infinite = rememberInfiniteTransition(label = "lucky_gift_fx")
  val orbitPhase by infinite.animateFloat(
    initialValue = 0f,
    targetValue = (2f * Math.PI).toFloat(),
    animationSpec = infiniteRepeatable(tween(6000, easing = LinearEasing)),
    label = "lucky_orbit"
  )
  val pulse by infinite.animateFloat(
    initialValue = 0.94f,
    targetValue = 1.07f,
    animationSpec = infiniteRepeatable(tween(750, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "lucky_pulse"
  )

  fun triggerSend() {
    if (isSending) return
    if (!canAfford) {
      errorText = "Insufficient coins! Need ${String.format("%,d", totalCost)}, available ${String.format("%,d", liveBalance)}."
      return
    }
    if (totalSentCount > 0 && !repeatEnabled && !cfg.allowRepeatedTaps) {
      errorText = "Enable Repeat Send to send again."
      return
    }
    isSending = true
    errorText = null
    val txKey = "LUCKY-${gift.id.take(8)}-${UUID.randomUUID().toString().replace("-", "").take(14)}"
    scope.launch {
      val res = repository.sendDynamicGiftToRecipients(
        receiverIds = recipientIds.ifEmpty { listOf(room.ownerId) },
        giftId = gift.id,
        count = selectedQty,
        location = GiftLocation.ROOM,
        idempotencyKey = txKey
      )
      isSending = false
      res.onSuccess { resp ->
        lastSendTxId = resp.transactionId
        totalSentCount += selectedQty * targetCount
        burstTrigger++
        val msg = "${currentUser?.nickname ?: "You"} sent ${selectedQty}x ${gift.name} to $recipientName!"
        statusBanner = "Sent ${selectedQty}x • Combo #$burstTrigger"
        onGiftSentSuccess(msg)
      }.onFailure { err ->
        val errMsg = err.message ?: "Gift send failed"
        errorText = errMsg
        Toast.makeText(context, errMsg, Toast.LENGTH_SHORT).show()
      }
    }
  }

  val stageAlignment = when (cfg.animationPosition) {
    GiftAnimPosition.TOP -> Alignment.TopCenter
    GiftAnimPosition.BOTTOM -> Alignment.BottomCenter
    GiftAnimPosition.CENTER -> Alignment.Center
  }

  Dialog(
    onDismissRequest = {
      if (!cfg.manualCloseRequired) onDismiss()
    },
    properties = DialogProperties(
      usePlatformDefaultWidth = false,
      decorFitsSystemWindows = !isFullScreen,
      dismissOnBackPress = !cfg.manualCloseRequired,
      dismissOnClickOutside = !cfg.manualCloseRequired
    )
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(if (isFullScreen) Color(0xF50B0418) else Color(0x66000000))
        .testTag(if (isFullScreen) "lucky_gift_fullscreen_dialog" else "lucky_gift_halfscreen_dialog")
    ) {
      // Optional full-screen decorative particle background effect
      if (isFullScreen && cfg.fullScreenBgEffect != "NONE") {
        Canvas(modifier = Modifier.fillMaxSize()) {
          val cx = size.width / 2f
          val cy = size.height * 0.44f
          val baseColor = when (cfg.fullScreenBgEffect) {
            "SPARKLE_BURST" -> Color(0xFF10B981)
            "AURORA" -> Color(0xFF8B5CF6)
            else -> Color(0xFFF59E0B)
          }
          drawCircle(
            brush = Brush.radialGradient(
              colors = listOf(baseColor.copy(alpha = 0.28f), Color.Transparent),
              center = Offset(cx, cy),
              radius = size.minDimension * 0.65f
            ),
            radius = size.minDimension * 0.65f,
            center = Offset(cx, cy)
          )
          for (i in 0 until 14) {
            val angle = orbitPhase + i * (2f * Math.PI.toFloat() / 14f)
            val rad = size.minDimension * (0.30f + (i % 3) * 0.08f)
            val px = cx + cos(angle) * rad
            val py = cy + sin(angle) * rad * 0.72f
            drawCircle(
              color = if (i % 2 == 0) LivoGoldLight.copy(alpha = 0.55f) else baseColor.copy(alpha = 0.55f),
              radius = if (i % 3 == 0) 6f else 3.5f,
              center = Offset(px, py)
            )
          }
        }
      }

      val containerModifier = if (isFullScreen) {
        Modifier
          .fillMaxSize()
          .systemBarsPadding()
      } else {
        Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .fillMaxHeight(0.60f)
          .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
          .background(
            Brush.verticalGradient(listOf(Color(0xFF1F0C36), Color(0xFF0E051E)))
          )
          .border(1.dp, LivoGold.copy(alpha = 0.45f), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
          .navigationBarsPadding()
      }

      Column(
        modifier = containerModifier.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween
      ) {
        // TOP BAR: Back/Close button + Live Available Coin Balance
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Surface(
            shape = CircleShape,
            color = Color(0x66000000),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
            modifier = Modifier
              .size(48.dp)
              .clip(CircleShape)
              .clickable(onClick = onDismiss)
              .testTag("lucky_gift_close_button")
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = if (isFullScreen) Icons.AutoMirrored.Filled.ArrowBack else Icons.Default.Close,
                contentDescription = "Close Lucky Gift",
                tint = Color.White,
                modifier = Modifier.size(22.dp)
              )
            }
          }

          if (cfg.showSenderBalance) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = Color(0x991A0D2E),
              border = BorderStroke(1.dp, LivoGold.copy(alpha = 0.7f)),
              modifier = Modifier
                .heightIn(min = 48.dp)
                .clickable(onClick = onOpenWallet)
                .testTag("lucky_gift_balance_pill")
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
              ) {
                Icon(
                  imageVector = Icons.Default.AccountBalanceWallet,
                  contentDescription = "Available Coins",
                  tint = LivoGold,
                  modifier = Modifier.size(18.dp)
                )
                Column {
                  Text("Available Coins", color = Color(0xFFE9D5FF), fontSize = 9.sp, lineHeight = 10.sp)
                  Text(
                    text = String.format("%,d", liveBalance),
                    color = LivoGoldLight,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.5.sp,
                    maxLines = 1
                  )
                }
              }
            }
          }

          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (isFullScreen) LivoGold.copy(alpha = 0.22f) else SpeakingGreen.copy(alpha = 0.22f),
            border = BorderStroke(1.dp, if (isFullScreen) LivoGold else SpeakingGreen)
          ) {
            Text(
              text = if (isFullScreen) "FULL" else "HALF",
              color = if (isFullScreen) LivoGoldLight else SpeakingGreen,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 10.sp,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
          }
        }

        // CENTER STAGE: Sender & Receiver Profiles + Full-Aspect Gift Animation + Multi-Gift Combo Badge
        Box(
          contentAlignment = stageAlignment,
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(vertical = 8.dp)
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            if (cfg.showSenderProfile || cfg.showReceiverProfile) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 8.dp)
              ) {
                if (cfg.showSenderProfile) {
                  ProfileParticipantChip(
                    avatarUrl = currentUser?.photoBase64?.ifBlank { currentUser?.avatarUrl.orEmpty() }.orEmpty(),
                    name = currentUser?.nickname ?: "You",
                    roleLabel = "Sender",
                    accent = LivoGold
                  )
                }
                if (cfg.showSenderProfile && cfg.showReceiverProfile) {
                  Text(
                    " ➜ ",
                    color = LivoRose,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                    modifier = Modifier.padding(horizontal = 6.dp)
                  )
                }
                if (cfg.showReceiverProfile) {
                  ProfileParticipantChip(
                    avatarUrl = recipientAvatar,
                    name = recipientName,
                    roleLabel = if (targetCount > 1) "$targetCount Recipients" else "Receiver",
                    accent = SpeakingGreen
                  )
                }
              }
            }

            // Main Gift Animation (ContentScale.Fit so nothing ever crops!)
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .heightIn(min = if (isFullScreen) 240.dp else 120.dp, max = if (isFullScreen) 390.dp else 180.dp)
                .scale(cfg.animationScale.coerceIn(0.6f, 1.6f) * if (showBurstOverlay) pulse else 1f)
            ) {
              when {
                isVideo && animSource.isNotBlank() -> {
                  Media3VideoOverlay(
                    videoSourceUrl = animSource,
                    cacheKey = "lucky_play_${gift.id}_$burstTrigger",
                    mutedByDefault = false,
                    showMuteToggle = false,
                    showOverlayControls = false,
                    useCoverResize = false,
                    maxDurationMs = cfg.animationDurationMs,
                    modifier = Modifier.fillMaxSize(),
                    onFinished = {
                      if (cfg.repeatAnimationEnabled) {
                        showBurstOverlay = false
                      }
                    }
                  )
                }
                animSource.isNotBlank() -> {
                  AnimatedCosmeticImage(
                    mediaUrl = animSource,
                    contentDescription = gift.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                  )
                }
                else -> {
                  Text(
                    text = gift.iconEmoji.ifBlank { "🎁" },
                    fontSize = if (isFullScreen) 128.sp else 76.sp,
                    modifier = Modifier.scale(if (showBurstOverlay) pulse else 1f)
                  )
                }
              }
            }

            if (cfg.showGiftNameAndValue) {
              Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xB3160A2B),
                border = BorderStroke(1.dp, LivoGold.copy(alpha = 0.55f))
              ) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                  Text(
                    text = "${gift.name}  •  Qty ${selectedQty}x",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  Text(
                    text = "Total: ${String.format("%,d", totalCost)} Coins" +
                      if (targetCount > 1) " ($targetCount × $selectedQty × ${String.format("%,d", gift.coinPrice)})" else "",
                    color = LivoGoldLight,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                  )
                }
              }
            }

            AnimatedVisibility(
              visible = statusBanner != null && burstTrigger > 0,
              enter = fadeIn() + scaleIn(),
              exit = fadeOut()
            ) {
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = SpeakingGreen.copy(alpha = 0.25f),
                border = BorderStroke(1.dp, SpeakingGreen)
              ) {
                Text(
                  text = "✨ ${statusBanner.orEmpty()} (Total Sent: $totalSentCount)",
                  color = Color(0xFFD1FAE5),
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 12.sp,
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
              }
            }

            errorText?.let { err ->
              Text(
                text = err,
                color = Color(0xFFFCA5A5),
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
              )
            }
            if (cfg.sendRestrictionNote.isNotBlank()) {
              Text(
                text = cfg.sendRestrictionNote,
                color = Color(0xFFE9D5FF),
                fontSize = 10.5.sp,
                textAlign = TextAlign.Center
              )
            }
          }
        }

        // BOTTOM CONTROLS: Quantity selector + Repeat Toggle + Repeatable Send Button
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          if (cfg.multiQtyEnabled && allowedQtys.size > 1) {
            LazyRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              items(allowedQtys, key = { it }) { qty ->
                val sel = selectedQty == qty
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = if (sel) LivoRose else Color(0x661C1036),
                  border = BorderStroke(1.dp, if (sel) LivoGoldLight else Color.White.copy(alpha = 0.2f)),
                  modifier = Modifier
                    .heightIn(min = 48.dp)
                    .widthIn(min = 56.dp)
                    .clickable { selectedQty = qty }
                    .testTag("lucky_gift_qty_$qty")
                ) {
                  Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                    Text(
                      text = "${qty}x",
                      color = Color.White,
                      fontWeight = FontWeight.ExtraBold,
                      fontSize = 13.sp
                    )
                  }
                }
              }
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            if (cfg.repeatSendEnabled) {
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (repeatEnabled) SpeakingGreen.copy(alpha = 0.22f) else Color(0x661C1036),
                border = BorderStroke(1.dp, if (repeatEnabled) SpeakingGreen else Color.White.copy(alpha = 0.25f)),
                modifier = Modifier
                  .heightIn(min = 52.dp)
                  .clickable { repeatEnabled = !repeatEnabled }
                  .testTag("lucky_gift_repeat_toggle")
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(5.dp),
                  modifier = Modifier.padding(horizontal = 12.dp)
                ) {
                  Icon(
                    imageVector = Icons.Default.Repeat,
                    contentDescription = "Repeat Send",
                    tint = if (repeatEnabled) SpeakingGreen else Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(18.dp)
                  )
                  Text(
                    text = if (repeatEnabled) "Repeat ON" else "Repeat OFF",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp
                  )
                }
              }
            }

            Button(
              onClick = { triggerSend() },
              enabled = !isSending,
              colors = ButtonDefaults.buttonColors(
                containerColor = if (canAfford) LivoRose else Color(0xFF475569),
                contentColor = Color.White
              ),
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 52.dp)
                .testTag("lucky_gift_send_button")
            ) {
              Text(
                text = when {
                  isSending -> "Sending..."
                  !canAfford -> "Insufficient Coins (${String.format("%,d", totalCost)})"
                  totalSentCount > 0 -> "Send Again (${selectedQty}x • ${String.format("%,d", totalCost)} 🪙)"
                  else -> "Send Lucky Gift (${selectedQty}x • ${String.format("%,d", totalCost)} 🪙)"
                },
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }

          if (cfg.manualCloseRequired) {
            Text(
              text = "Stays open for repeat sending • Tap Back to return to ${room.title}",
              color = Color(0xFFC4B5FD),
              fontSize = 10.sp,
              textAlign = TextAlign.Center,
              modifier = Modifier.fillMaxWidth()
            )
          }
          if (lastSendTxId.isNotBlank()) {
            Text(
              text = "Last Tx: ${lastSendTxId.take(20)}",
              color = Color(0xFF94A3B8),
              fontSize = 9.sp,
              textAlign = TextAlign.Center,
              modifier = Modifier.fillMaxWidth()
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ProfileParticipantChip(
  avatarUrl: String,
  name: String,
  roleLabel: String,
  accent: Color
) {
  Surface(
    shape = RoundedCornerShape(999.dp),
    color = Color(0xAA170B2D),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.65f))
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp)
    ) {
      UserAvatar(photoUrl = avatarUrl, size = 34.dp)
      Column {
        Text(
          text = roleLabel,
          color = accent,
          fontSize = 8.5.sp,
          fontWeight = FontWeight.ExtraBold,
          lineHeight = 9.sp
        )
        Text(
          text = name,
          color = Color.White,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.widthIn(max = 96.dp)
        )
      }
    }
  }
}
