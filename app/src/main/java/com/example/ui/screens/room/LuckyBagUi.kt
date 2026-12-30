package com.example.ui.screens.room

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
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
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.arcade.LivoGameBettingChips
import com.example.data.repository.LuckyBagEngine
import com.example.data.repository.LuckyBagEvent
import com.example.ui.components.UserAvatar
import kotlinx.coroutines.delay
import java.util.Locale

private val LuckyPinkTop = Color(0xFFFF4D8D)
private val LuckyRedBottom = Color(0xFFB31243)
private val LuckyGoldOuter = Color(0xFFFFD666)
private val LuckyGoldInner = Color(0xFFB87400)

private fun formatCountdown(remainingMs: Long): String {
  val totalSec = (remainingMs / 1000L).coerceAtLeast(0L)
  val mins = totalSec / 60L
  val secs = totalSec % 60L
  return if (mins > 0L) String.format(Locale.US, "%d:%02d", mins, secs) else "${secs}s"
}

/**
 * Global 5-second LP (Lucky Bag) announcement strip ("pati") shown across ALL rooms
 * and ALL pages whenever a new Lucky Bag is launched, then automatically dismissed.
 */
@Composable
fun LuckyBagGlobalTopBanner(
  luckyBagEngine: LuckyBagEngine,
  onClickEvent: (LuckyBagEvent) -> Unit,
  modifier: Modifier = Modifier
) {
  val bannerEvent by luckyBagEngine.globalBannerEvent.collectAsState()
  var activeBanner by remember { mutableStateOf<LuckyBagEvent?>(null) }

  LaunchedEffect(bannerEvent?.eventId) {
    val ev = bannerEvent
    if (ev != null) {
      activeBanner = ev
      delay(5_000L)
      if (activeBanner?.eventId == ev.eventId) {
        activeBanner = null
      }
      luckyBagEngine.dismissGlobalBanner(ev.eventId)
    } else {
      activeBanner = null
    }
  }

  AnimatedVisibility(
    visible = activeBanner != null,
    enter = fadeIn(tween(220)) + slideInVertically { -it },
    exit = fadeOut(tween(280)),
    modifier = modifier
  ) {
    activeBanner?.let { event ->
      val isInstantOpen = event.endTimeMs <= System.currentTimeMillis()
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
          .padding(horizontal = 12.dp, vertical = 6.dp)
          .testTag("lucky_bag_global_banner")
      ) {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = Color.Transparent,
          border = BorderStroke(
            width = 1.6.dp,
            brush = Brush.horizontalGradient(listOf(LuckyGoldOuter, Color(0xFFFFF3B0), LuckyGoldInner))
          ),
          shadowElevation = 10.dp,
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
              Brush.horizontalGradient(listOf(Color(0xEE7A0D32), Color(0xEEC81D5A), Color(0xEE6D1030)))
            )
            .clickable {
              activeBanner = null
              luckyBagEngine.dismissGlobalBanner(event.eventId)
              onClickEvent(event)
            }
            .testTag("lucky_bag_banner_item_${event.eventId}")
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
          ) {
            UserAvatar(
              photoUrl = event.senderAvatar,
              size = 38.dp
            )
            Column(modifier = Modifier.weight(1f)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
              ) {
                Surface(
                  shape = RoundedCornerShape(6.dp),
                  color = LuckyGoldOuter
                ) {
                  Text(
                    text = "LP",
                    color = Color(0xFF4A1200),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                  )
                }
                Text(
                  text = event.senderName,
                  color = Color.White,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.ExtraBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
              Text(
                text = "${event.eventTitle} • Room: ${event.roomName}",
                color = Color(0xFFFFE4EC),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
            Column(horizontalAlignment = Alignment.End) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Icon(
                  imageVector = Icons.Default.MonetizationOn,
                  contentDescription = "Coins",
                  tint = LuckyGoldOuter,
                  modifier = Modifier.size(14.dp)
                )
                Text(
                  text = LivoGameBettingChips.formatShort(event.totalAmount),
                  color = LuckyGoldOuter,
                  fontSize = 13.sp,
                  fontWeight = FontWeight.Black
                )
              }
              Spacer(modifier = Modifier.height(2.dp))
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isInstantOpen) LuckyGoldOuter else Color(0x99000000),
                border = BorderStroke(0.6.dp, LuckyGoldOuter.copy(alpha = 0.75f))
              ) {
                Text(
                  text = if (isInstantOpen) "OPEN" else "TAP TO GO",
                  color = if (isInstantOpen) Color(0xFF4A1200) else Color.White,
                  fontSize = 9.sp,
                  fontWeight = FontWeight.Black,
                  modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
              }
            }
          }
        }
      }
    }
  }
}

/**
 * Full-screen Lucky Bag Event Popup displayed inside the Voice Room:
 * - Dark transparent overlay
 * - Centered pink/red rounded card with thick golden metallic border & decorative inner rings
 * - Circular sender DP at top center
 * - Sender username + event title
 * - Large diamond/coin icon + reward amount
 * - Large circular countdown timer at bottom center
 * - White close (X) button underneath
 * - Tapping the Join button records real single-entry participation.
 */
@Composable
fun LuckyBagRoomPopup(
  event: LuckyBagEvent,
  currentUserId: String,
  isJoining: Boolean,
  statusMessage: String?,
  onParticipate: () -> Unit,
  onDismiss: () -> Unit
) {
  var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
  val expireAtMs = event.endTimeMs + LuckyBagEngine.OPEN_WINDOW_MS
  LaunchedEffect(event.eventId, event.endTimeMs) {
    while (System.currentTimeMillis() < expireAtMs) {
      nowMs = System.currentTimeMillis()
      delay(250L)
    }
    nowMs = System.currentTimeMillis()
    onDismiss()
  }

  val totalDurationMs = (event.endTimeMs - event.startTimeMs).coerceAtLeast(1_000L)
  val remainingMs = event.remainingMillis(nowMs)
  val isTimerDone = remainingMs <= 0L
  val isExpired = nowMs >= expireAtMs
  val openLeftSec = event.openWindowRemainingSec(nowMs)
  val progress = if (isTimerDone) 1f else (remainingMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
  val alreadyOpened = event.hasUserJoined(currentUserId)
  val isFull = event.participantCount >= event.participantLimit
  val isCompleted = event.status != com.example.data.repository.LuckyBagStatus.ACTIVE || isFull || isExpired
  val canOpenNow = isTimerDone && !isExpired && !alreadyOpened && !isCompleted && !isJoining

  val pulse = rememberInfiniteTransition(label = "lp_glow")
  val glowAlpha by pulse.animateFloat(
    initialValue = 0.45f,
    targetValue = 0.9f,
    animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
    label = "glow"
  )

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true)
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .fillMaxSize()
        .background(Color(0xB8000000))
        .padding(horizontal = 24.dp)
        .testTag("lucky_bag_popup_overlay")
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
      ) {
        Box(
          contentAlignment = Alignment.TopCenter,
          modifier = Modifier.fillMaxWidth()
        ) {
          // Pink/Red Card with thick Golden Border & inner decorative ring
          Surface(
            shape = RoundedCornerShape(30.dp),
            color = Color.Transparent,
            border = BorderStroke(
              width = 4.dp,
              brush = Brush.verticalGradient(listOf(Color(0xFFFFF0A6), LuckyGoldOuter, LuckyGoldInner, LuckyGoldOuter))
            ),
            shadowElevation = 20.dp,
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 42.dp)
              .clip(RoundedCornerShape(30.dp))
              .background(
                Brush.verticalGradient(listOf(LuckyPinkTop, Color(0xFFE11D62), LuckyRedBottom))
              )
          ) {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
                .border(
                  width = 1.2.dp,
                  color = Color(0xFFFFE599).copy(alpha = 0.6f),
                  shape = RoundedCornerShape(24.dp)
                )
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(top = 46.dp, bottom = 22.dp, start = 18.dp, end = 18.dp)
              ) {
                Text(
                  text = event.senderName,
                  color = Color(0xFFFFF5CC),
                  fontSize = 16.sp,
                  fontWeight = FontWeight.ExtraBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = event.eventTitle,
                  color = Color.White,
                  fontSize = 19.sp,
                  fontWeight = FontWeight.Black,
                  textAlign = TextAlign.Center,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(14.dp))

                // Coin Reward Prize Block (Coins only — Diamonds removed)
                Surface(
                  shape = RoundedCornerShape(18.dp),
                  color = Color(0x554A041E),
                  border = BorderStroke(1.2.dp, LuckyGoldOuter.copy(alpha = 0.8f)),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 14.dp)
                  ) {
                    Icon(
                      imageVector = Icons.Default.MonetizationOn,
                      contentDescription = "Coins",
                      tint = LuckyGoldOuter,
                      modifier = Modifier.size(34.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                      Text(
                        text = LivoGameBettingChips.formatFull(event.totalAmount),
                        color = LuckyGoldOuter,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Black
                      )
                      Text(
                        text = "${event.participantCount}/${event.participantLimit} opened • Equal Split",
                        color = Color(0xFFFFE4EC),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                      )
                    }
                  }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Circular Countdown Timer / Golden OPEN Orb (NO Join button while counting down!)
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .clickable(enabled = canOpenNow) { onParticipate() }
                    .testTag("lucky_bag_countdown_circle")
                ) {
                  Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 7.dp.toPx()
                    drawCircle(
                      color = if (canOpenNow) Color(0xCCFFB300) else Color(0x663B0018),
                      radius = (size.minDimension - stroke) / 2f
                    )
                    drawArc(
                      color = Color(0x44FFFFFF),
                      startAngle = 0f,
                      sweepAngle = 360f,
                      useCenter = false,
                      topLeft = Offset(stroke / 2f, stroke / 2f),
                      size = Size(size.width - stroke, size.height - stroke),
                      style = Stroke(width = stroke)
                    )
                    drawArc(
                      color = LuckyGoldOuter.copy(alpha = glowAlpha),
                      startAngle = -90f,
                      sweepAngle = 360f * progress,
                      useCenter = false,
                      topLeft = Offset(stroke / 2f, stroke / 2f),
                      size = Size(size.width - stroke, size.height - stroke),
                      style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                  }
                  Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                      text = when {
                        alreadyOpened -> "DONE"
                        isCompleted -> "FULL"
                        isTimerDone -> "OPEN"
                        else -> formatCountdown(remainingMs)
                      },
                      color = if (canOpenNow) Color(0xFF4A1200) else Color.White,
                      fontSize = if (canOpenNow) 22.sp else 19.sp,
                      fontWeight = FontWeight.Black
                    )
                    if (!isTimerDone) {
                      Text(
                        text = "LEFT",
                        color = LuckyGoldOuter,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold
                      )
                    }
                  }
                }

                // Show OPEN button ONLY when timer has ended (no JOIN LUCKY BAG button!)
                if (isTimerDone) {
                  Spacer(modifier = Modifier.height(14.dp))
                  Button(
                    onClick = onParticipate,
                    enabled = canOpenNow,
                    colors = ButtonDefaults.buttonColors(
                      containerColor = LuckyGoldOuter,
                      disabledContainerColor = Color(0x66FFFFFF)
                    ),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                      .fillMaxWidth()
                      .heightIn(min = 50.dp)
                      .testTag("lucky_bag_open_button")
                  ) {
                    Text(
                      text = when {
                        isJoining -> "OPENING..."
                        alreadyOpened -> "ALREADY OPENED"
                        isExpired -> "EXPIRED"
                        isCompleted -> "ALL SHARES CLAIMED"
                        else -> "OPEN (${openLeftSec}s)"
                      },
                      color = Color(0xFF4A1200),
                      fontWeight = FontWeight.Black,
                      fontSize = 15.sp
                    )
                  }
                }

                if (!statusMessage.isNullOrBlank()) {
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = statusMessage,
                    color = Color(0xFFFFF3B0),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                  )
                }
              }
            }
          }

          // Sender Circular DP floating at top center overlapping border
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(84.dp)
              .shadow(12.dp, CircleShape)
              .clip(CircleShape)
              .background(LuckyGoldOuter)
              .border(3.5.dp, Color(0xFFFFF5CC), CircleShape)
          ) {
            UserAvatar(
              photoUrl = event.senderAvatar,
              size = 76.dp
            )
          }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // White Close Button underneath the card
        Surface(
          shape = CircleShape,
          color = Color.White,
          shadowElevation = 6.dp,
          modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onDismiss)
            .testTag("lucky_bag_popup_close_button")
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = "Close Lucky Bag",
              tint = Color(0xFF4A1200),
              modifier = Modifier.size(26.dp)
            )
          }
        }
      }
    }
  }
}

/**
 * Creation sheet inside Voice Room for launching a real-wallet Lucky Bag (LP) Event.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LuckyBagCreateSheet(
  roomName: String,
  coinBalance: Long,
  diamondBalance: Long,
  isSubmitting: Boolean,
  errorText: String?,
  onSubmit: (title: String, amount: Long, currency: String, participantLimit: Int, durationSec: Int) -> Unit,
  onDismiss: () -> Unit
) {
  var title by remember { mutableStateOf("Lucky Bag Drop in $roomName") }
  var selectedAmount by remember { mutableLongStateOf(LuckyBagEngine.PRESET_AMOUNTS.first()) }
  var selectedParticipants by remember { mutableIntStateOf(20) }
  var selectedDurationSec by remember { mutableIntStateOf(0) }

  val hasEnough = coinBalance >= selectedAmount

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = Color(0xFF1A0A22)
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 18.dp, vertical = 8.dp)
        .navigationBarsPadding()
        .testTag("lucky_bag_create_sheet")
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Icon(Icons.Default.CardGiftcard, contentDescription = null, tint = LuckyGoldOuter, modifier = Modifier.size(24.dp))
        Column {
          Text("Send Lucky Bag (LP)", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
          Text(
            text = "Available: ${LivoGameBettingChips.formatFull(coinBalance)} Coins",
            color = LuckyGoldOuter,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }

      OutlinedTextField(
        value = title,
        onValueChange = { if (it.length <= 48) title = it },
        label = { Text("Event Title") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("lucky_bag_title_input")
      )

      Text("Total Reward Amount (Starts at 100K Coins)", color = Color(0xFFFFE4EC), fontSize = 12.sp, fontWeight = FontWeight.Bold)
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(LuckyBagEngine.PRESET_AMOUNTS) { amt ->
          FilterChip(
            selected = selectedAmount == amt,
            onClick = { selectedAmount = amt },
            label = { Text(LivoGameBettingChips.formatShort(amt), fontWeight = FontWeight.Bold) },
            modifier = Modifier.testTag("lucky_bag_amount_${LivoGameBettingChips.formatShort(amt)}")
          )
        }
      }

      Text("Participant Limit", color = Color(0xFFFFE4EC), fontSize = 12.sp, fontWeight = FontWeight.Bold)
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(LuckyBagEngine.PRESET_PARTICIPANTS) { cnt ->
          FilterChip(
            selected = selectedParticipants == cnt,
            onClick = { selectedParticipants = cnt },
            label = { Text("$cnt users") }
          )
        }
      }

      Text("Countdown Duration", color = Color(0xFFFFE4EC), fontSize = 12.sp, fontWeight = FontWeight.Bold)
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(LuckyBagEngine.PRESET_DURATIONS_SEC) { sec ->
          FilterChip(
            selected = selectedDurationSec == sec,
            onClick = { selectedDurationSec = sec },
            label = {
              Text(
                when {
                  sec == 0 -> "0s (Open)"
                  sec >= 60 -> "${sec / 60}m"
                  else -> "${sec}s"
                }
              )
            }
          )
        }
      }

      if (!errorText.isNullOrBlank()) {
        Text(errorText, color = Color(0xFFFF8080), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
      }

      Button(
        onClick = {
          onSubmit(title, selectedAmount, "COINS", selectedParticipants, selectedDurationSec)
        },
        enabled = !isSubmitting && hasEnough,
        colors = ButtonDefaults.buttonColors(
          containerColor = LuckyPinkTop,
          disabledContainerColor = Color(0xFF475569)
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 52.dp)
          .testTag("lucky_bag_send_button")
      ) {
        Text(
          text = when {
            isSubmitting -> "SENDING..."
            !hasEnough -> "INSUFFICIENT COINS"
            else -> "SEND LUCKY BAG (${LivoGameBettingChips.formatShort(selectedAmount)})"
          },
          color = Color.White,
          fontWeight = FontWeight.Black,
          fontSize = 14.sp
        )
      }
      Spacer(modifier = Modifier.height(8.dp))
    }
  }
}
