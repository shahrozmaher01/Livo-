package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.arcade.LivoGameBettingChips
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

data class GlobalGameWinBannerEvent(
  val eventId: String = UUID.randomUUID().toString(),
  val userId: String,
  val userName: String,
  val userAvatar: String,
  val wonCoins: Long,
  val gameId: String,
  val gameName: String,
  val roomId: String = "",
  val timestampMs: Long = System.currentTimeMillis()
)

data class GlobalLuckyGiftBannerEvent(
  val eventId: String = UUID.randomUUID().toString(),
  val senderId: String,
  val senderName: String,
  val senderAvatar: String,
  val giftName: String,
  val multiplier: Int,
  val backCoins: Long,
  val roomId: String = "",
  val timestampMs: Long = System.currentTimeMillis()
)

data class GlobalBigGiftBannerEvent(
  val eventId: String = UUID.randomUUID().toString(),
  val senderId: String,
  val senderName: String,
  val senderAvatar: String,
  val receiverName: String,
  val giftName: String,
  val count: Int,
  val totalCoins: Long,
  val roomId: String = "",
  val timestampMs: Long = System.currentTimeMillis()
)

object GlobalAnnouncementBus {
  const val MIN_GAME_WIN_BANNER_COINS = 5_000_000L
  const val MIN_LUCKY_GIFT_BANNER_MULTIPLIER = 20
  const val MIN_BIG_GIFT_BANNER_COINS = 1_000_000L

  const val GAME_WIN_BANNER_DURATION_MS = 2_000L
  const val LUCKY_GIFT_BANNER_DURATION_MS = 2_000L
  const val BIG_GIFT_BANNER_DURATION_MS = 3_000L

  private val _gameWinBanner = MutableStateFlow<GlobalGameWinBannerEvent?>(null)
  val gameWinBanner: StateFlow<GlobalGameWinBannerEvent?> = _gameWinBanner.asStateFlow()

  private val _luckyGiftBanner = MutableStateFlow<GlobalLuckyGiftBannerEvent?>(null)
  val luckyGiftBanner: StateFlow<GlobalLuckyGiftBannerEvent?> = _luckyGiftBanner.asStateFlow()

  private val _bigGiftBanner = MutableStateFlow<GlobalBigGiftBannerEvent?>(null)
  val bigGiftBanner: StateFlow<GlobalBigGiftBannerEvent?> = _bigGiftBanner.asStateFlow()

  fun emitGameWinIfBig(
    userId: String,
    userName: String,
    userAvatar: String,
    wonCoins: Long,
    gameId: String,
    gameName: String,
    roomId: String = ""
  ) {
    if (wonCoins < MIN_GAME_WIN_BANNER_COINS) return
    _gameWinBanner.value = GlobalGameWinBannerEvent(
      userId = userId,
      userName = userName.ifBlank { "Player" },
      userAvatar = userAvatar,
      wonCoins = wonCoins,
      gameId = gameId,
      gameName = gameName,
      roomId = roomId
    )
  }

  fun emitLuckyGiftWinIfEligible(
    senderId: String,
    senderName: String,
    senderAvatar: String,
    giftName: String,
    multiplier: Int,
    backCoins: Long,
    roomId: String = ""
  ) {
    if (multiplier < MIN_LUCKY_GIFT_BANNER_MULTIPLIER || backCoins <= 0L) return
    _luckyGiftBanner.value = GlobalLuckyGiftBannerEvent(
      senderId = senderId,
      senderName = senderName.ifBlank { "VIP User" },
      senderAvatar = senderAvatar,
      giftName = giftName.ifBlank { "Lucky Gift" },
      multiplier = multiplier,
      backCoins = backCoins,
      roomId = roomId
    )
  }

  fun emitBigGiftIfEligible(
    senderId: String,
    senderName: String,
    senderAvatar: String,
    receiverName: String,
    giftName: String,
    count: Int,
    totalCoins: Long,
    roomId: String = ""
  ) {
    if (totalCoins < MIN_BIG_GIFT_BANNER_COINS) return
    _bigGiftBanner.value = GlobalBigGiftBannerEvent(
      senderId = senderId,
      senderName = senderName.ifBlank { "VIP User" },
      senderAvatar = senderAvatar,
      receiverName = receiverName.ifBlank { "Host" },
      giftName = giftName.ifBlank { "Grand Gift" },
      count = count.coerceAtLeast(1),
      totalCoins = totalCoins,
      roomId = roomId
    )
  }

  fun dismissGameWin(eventId: String) {
    if (_gameWinBanner.value?.eventId == eventId) {
      _gameWinBanner.value = null
    }
  }

  fun dismissLuckyGift(eventId: String) {
    if (_luckyGiftBanner.value?.eventId == eventId) {
      _luckyGiftBanner.value = null
    }
  }

  fun dismissBigGift(eventId: String) {
    if (_bigGiftBanner.value?.eventId == eventId) {
      _bigGiftBanner.value = null
    }
  }
}

@DrawableRes
private fun gameWinBannerIconRes(gameId: String): Int {
  val key = gameId.lowercase()
  return when {
    key.contains("fruit_jackpot") || key.contains("fruit jackpot") -> R.drawable.game_logo_fruit_jackpot
    key.contains("bounty") -> R.drawable.game_logo_bounty_football
    key.contains("cleopatra") -> R.drawable.game_logo_cleopatra
    key.contains("rich") -> R.drawable.game_logo_mr_rich
    key.contains("eater") -> R.drawable.game_logo_big_eater
    key.contains("olympus") -> R.drawable.game_logo_olympus
    key.contains("farris") || key.contains("ferris") -> R.drawable.game_logo_farris_wheel
    key.contains("dragon") || key.contains("tiger") -> R.drawable.game_icon_dragon_tiger
    key.contains("patti") -> R.drawable.game_icon_teen_patti
    key.contains("glory") || key.contains("football") || key.contains("fifa") -> R.drawable.game_icon_football
    key.contains("fruit") -> R.drawable.game_icon_fruit_wheel
    key.contains("royal") -> R.drawable.game_icon_royal_spin
    key.contains("animal") -> R.drawable.game_icon_animal_wheel
    else -> R.drawable.game_logo_fruit_jackpot
  }
}

/**
 * Global cross-room announcement host mounted once in LivoNavGraph:
 * - Game Win (5M+ coins): floats for 2 seconds, tap joins that room
 * - Lucky Gift Win (20x+ / 50x / 100x / 500x / 1000x): floats for 2 seconds, tap joins that room
 * - Big Gift Sent (1M+ coins): floats for 3 seconds, tap joins that room
 */
@Composable
fun GlobalAnnouncementBannerHost(
  onOpenUserById: (String) -> Unit = {},
  onOpenRoomById: (String) -> Unit = {},
  modifier: Modifier = Modifier
) {
  val gameEvent by GlobalAnnouncementBus.gameWinBanner.collectAsState()
  val luckyEvent by GlobalAnnouncementBus.luckyGiftBanner.collectAsState()
  val bigGiftEvent by GlobalAnnouncementBus.bigGiftBanner.collectAsState()

  var activeGame by remember { mutableStateOf<GlobalGameWinBannerEvent?>(null) }
  var activeLucky by remember { mutableStateOf<GlobalLuckyGiftBannerEvent?>(null) }
  var activeBigGift by remember { mutableStateOf<GlobalBigGiftBannerEvent?>(null) }

  LaunchedEffect(gameEvent?.eventId) {
    val ev = gameEvent
    if (ev != null) {
      activeGame = ev
      delay(GlobalAnnouncementBus.GAME_WIN_BANNER_DURATION_MS)
      if (activeGame?.eventId == ev.eventId) activeGame = null
      GlobalAnnouncementBus.dismissGameWin(ev.eventId)
    } else {
      activeGame = null
    }
  }

  LaunchedEffect(luckyEvent?.eventId) {
    val ev = luckyEvent
    if (ev != null) {
      activeLucky = ev
      delay(GlobalAnnouncementBus.LUCKY_GIFT_BANNER_DURATION_MS)
      if (activeLucky?.eventId == ev.eventId) activeLucky = null
      GlobalAnnouncementBus.dismissLuckyGift(ev.eventId)
    } else {
      activeLucky = null
    }
  }

  LaunchedEffect(bigGiftEvent?.eventId) {
    val ev = bigGiftEvent
    if (ev != null) {
      activeBigGift = ev
      delay(GlobalAnnouncementBus.BIG_GIFT_BANNER_DURATION_MS)
      if (activeBigGift?.eventId == ev.eventId) activeBigGift = null
      GlobalAnnouncementBus.dismissBigGift(ev.eventId)
    } else {
      activeBigGift = null
    }
  }

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier = modifier
      .fillMaxWidth()
      .statusBarsPadding()
      .padding(horizontal = 10.dp, vertical = 6.dp)
  ) {
    AnimatedVisibility(
      visible = activeBigGift != null,
      enter = fadeIn(tween(200)) + slideInVertically { -it },
      exit = fadeOut(tween(240)) + slideOutVertically { -it }
    ) {
      activeBigGift?.let { ev ->
        BigGiftGlobalBannerCard(
          event = ev,
          onClick = {
            if (ev.roomId.isNotBlank()) onOpenRoomById(ev.roomId) else onOpenUserById(ev.senderId)
            activeBigGift = null
            GlobalAnnouncementBus.dismissBigGift(ev.eventId)
          }
        )
      }
    }

    AnimatedVisibility(
      visible = activeGame != null,
      enter = fadeIn(tween(200)) + slideInVertically { -it },
      exit = fadeOut(tween(240)) + slideOutVertically { -it }
    ) {
      activeGame?.let { ev ->
        GameWinGlobalBannerCard(
          event = ev,
          onClick = {
            if (ev.roomId.isNotBlank()) onOpenRoomById(ev.roomId) else onOpenUserById(ev.userId)
            activeGame = null
            GlobalAnnouncementBus.dismissGameWin(ev.eventId)
          }
        )
      }
    }

    AnimatedVisibility(
      visible = activeLucky != null,
      enter = fadeIn(tween(200)) + slideInVertically { -it },
      exit = fadeOut(tween(240)) + slideOutVertically { -it }
    ) {
      activeLucky?.let { ev ->
        LuckyGiftGlobalBannerCard(
          event = ev,
          onClick = {
            if (ev.roomId.isNotBlank()) onOpenRoomById(ev.roomId) else onOpenUserById(ev.senderId)
            activeLucky = null
            GlobalAnnouncementBus.dismissLuckyGift(ev.eventId)
          }
        )
      }
    }
  }
}

/**
 * 1M+ Big Gift Banner (3s) — Royal violet-gold banner with crisp vector icons
 */
@Composable
private fun BigGiftGlobalBannerCard(
  event: GlobalBigGiftBannerEvent,
  onClick: () -> Unit
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
      .fillMaxWidth()
      .height(50.dp)
      .shadow(10.dp, RoundedCornerShape(25.dp))
      .clip(RoundedCornerShape(25.dp))
      .background(
        Brush.horizontalGradient(
          listOf(Color(0xF53B1668), Color(0xF56B21A8), Color(0xF5831843), Color(0xF54C1D95))
        )
      )
      .border(
        width = 1.6.dp,
        brush = Brush.horizontalGradient(
          listOf(Color(0xFFFFE57F), Color(0xFFF59E0B), Color(0xFFFDE68A))
        ),
        shape = RoundedCornerShape(25.dp)
      )
      .clickable(onClick = onClick)
      .padding(horizontal = 8.dp)
      .testTag("global_big_gift_banner")
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(34.dp)
        .clip(CircleShape)
        .background(Color(0x33FFD54F))
        .border(1.4.dp, Color(0xFFFFD54F), CircleShape)
    ) {
      UserAvatar(
        photoUrl = event.senderAvatar,
        size = 34.dp
      )
    }
    Spacer(modifier = Modifier.width(8.dp))
    Text(
      text = buildAnnotatedString {
        withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.ExtraBold)) {
          append(event.senderName)
        }
        withStyle(SpanStyle(color = Color(0xFFF3E8FF), fontWeight = FontWeight.Medium)) {
          append(" sent ")
        }
        withStyle(SpanStyle(color = Color(0xFFFFE082), fontWeight = FontWeight.ExtraBold)) {
          append("${event.count}x ${event.giftName}")
        }
        withStyle(SpanStyle(color = Color(0xFFF3E8FF), fontWeight = FontWeight.Medium)) {
          append(" to ")
        }
        withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Bold)) {
          append(event.receiverName)
        }
      },
      fontSize = 11.2.sp,
      lineHeight = 14.sp,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f)
    )
    Spacer(modifier = Modifier.width(6.dp))
    Surface(
      shape = RoundedCornerShape(999.dp),
      color = Color(0x44000000),
      border = BorderStroke(1.dp, Color(0xFFFFD54F))
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
      ) {
        Icon(
          imageVector = Icons.Default.CardGiftcard,
          contentDescription = null,
          tint = Color(0xFFFFD54F),
          modifier = Modifier.size(13.dp)
        )
        Text(
          text = LivoGameBettingChips.formatShort(event.totalCoins),
          color = Color(0xFFFFE57F),
          fontSize = 10.5.sp,
          fontWeight = FontWeight.Black,
          maxLines = 1
        )
      }
    }
  }
}

/**
 * 5M+ Game Win Banner (2s) — [Game Icon] [User DP] [Sparkle] [User Name] won [Coin Icon] [Amount] in [Game Name]
 */
@Composable
private fun GameWinGlobalBannerCard(
  event: GlobalGameWinBannerEvent,
  onClick: () -> Unit
) {
  Box(
    contentAlignment = Alignment.CenterStart,
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 6.dp)
      .clickable(onClick = onClick)
      .testTag("global_game_win_banner")
  ) {
    Surface(
      shape = RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp, topEnd = 24.dp, bottomEnd = 24.dp),
      color = Color.Transparent,
      border = BorderStroke(
        width = 1.6.dp,
        brush = Brush.horizontalGradient(
          listOf(Color(0xFFFFD885), Color(0xFFFFB74D), Color(0xFFEA8A3C), Color(0xFFFFE5A0))
        )
      ),
      shadowElevation = 10.dp,
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 26.dp)
        .height(44.dp)
        .clip(RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp, topEnd = 24.dp, bottomEnd = 24.dp))
        .background(
          Brush.horizontalGradient(
            listOf(Color(0xF57A2512), Color(0xF5A8381A), Color(0xF58F2816), Color(0xF55E170C))
          )
        )
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .fillMaxSize()
          .padding(start = 28.dp, end = 14.dp)
      ) {
        Box(
          modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .border(1.4.dp, Color(0xFFFFD666), CircleShape)
            .background(Color(0xFF2B100A))
        ) {
          UserAvatar(
            photoUrl = event.userAvatar,
            size = 30.dp
          )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
          imageVector = Icons.Default.AutoAwesome,
          contentDescription = null,
          tint = Color(0xFFFFE082),
          modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
          text = event.userName,
          color = Color.White,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 12.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(0.9f, fill = false)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
          text = "won",
          color = Color(0xFFFED7AA),
          fontSize = 11.5.sp,
          fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
          imageVector = Icons.Default.MonetizationOn,
          contentDescription = null,
          tint = Color(0xFFFFD54F),
          modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(2.dp))
        Text(
          text = LivoGameBettingChips.formatShort(event.wonCoins),
          color = Color(0xFFFFE57F),
          fontWeight = FontWeight.Black,
          fontSize = 12.5.sp,
          maxLines = 1
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
          text = "in ${event.gameName}",
          color = Color.White,
          fontWeight = FontWeight.SemiBold,
          fontSize = 11.5.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false)
        )
      }
    }

    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .align(Alignment.TopCenter)
        .offset(x = 12.dp, y = (-8).dp)
        .size(16.dp)
        .shadow(4.dp, CircleShape)
        .clip(RoundedCornerShape(4.dp))
        .background(Brush.linearGradient(listOf(Color(0xFFFFE57F), Color(0xFFD97706))))
        .border(1.dp, Color(0xFFFFF8E1), RoundedCornerShape(4.dp))
    ) {
      Icon(
        imageVector = Icons.Default.Diamond,
        contentDescription = null,
        tint = Color.White,
        modifier = Modifier.size(10.dp)
      )
    }

    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(50.dp)
        .shadow(8.dp, RoundedCornerShape(12.dp))
        .clip(RoundedCornerShape(12.dp))
        .background(Color(0xFF3E180B))
        .border(
          width = 2.dp,
          brush = Brush.verticalGradient(listOf(Color(0xFFFFE59A), Color(0xFFC27222))),
          shape = RoundedCornerShape(12.dp)
        )
    ) {
      Image(
        painter = painterResource(gameWinBannerIconRes(event.gameId)),
        contentDescription = event.gameName,
        contentScale = ContentScale.Crop,
        modifier = Modifier
          .fillMaxSize()
          .padding(2.dp)
          .clip(RoundedCornerShape(10.dp))
      )
    }
  }
}

/**
 * 20x+ Lucky Gift Win Banner (2s) — [Trophy] [User DP] [User Name] Lucky gift [Gift Name]
 * win [X]x back [Coins] coins!
 */
@Composable
private fun LuckyGiftGlobalBannerCard(
  event: GlobalLuckyGiftBannerEvent,
  onClick: () -> Unit
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .testTag("global_lucky_gift_banner")
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(28.dp)
        .clip(CircleShape)
        .background(Color(0xBB1A050A))
    ) {
      Icon(
        imageVector = Icons.Default.EmojiEvents,
        contentDescription = null,
        tint = Color(0xFFFFC14D),
        modifier = Modifier.size(16.dp)
      )
    }
    Spacer(modifier = Modifier.width(4.dp))

    Box(
      modifier = Modifier
        .weight(1f)
        .height(48.dp)
        .shadow(10.dp, RoundedCornerShape(24.dp))
        .clip(RoundedCornerShape(24.dp))
        .background(
          Brush.horizontalGradient(
            listOf(Color(0xF5991B3A), Color(0xF5C83328), Color(0xF59E1627), Color(0xF573101E))
          )
        )
        .border(
          width = 1.5.dp,
          brush = Brush.horizontalGradient(
            listOf(Color(0xFFFFD54F), Color(0xFFFFAB40), Color(0xFFFFE57F))
          ),
          shape = RoundedCornerShape(24.dp)
        )
        .padding(start = 6.dp, end = 6.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxSize()
      ) {
        Box(
          modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .border(1.5.dp, Color(0xFFFFE066), CircleShape)
        ) {
          UserAvatar(
            photoUrl = event.senderAvatar,
            size = 34.dp
          )
        }
        Spacer(modifier = Modifier.width(8.dp))

        Text(
          text = buildAnnotatedString {
            withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.ExtraBold)) {
              append(event.senderName)
              append(" ")
            }
            withStyle(SpanStyle(color = Color(0xFFFFF3E0), fontWeight = FontWeight.Medium)) {
              append("sent ")
            }
            withStyle(SpanStyle(color = Color(0xFFFFD54F), fontWeight = FontWeight.ExtraBold)) {
              append(event.giftName)
            }
            withStyle(SpanStyle(color = Color(0xFFFFF3E0), fontWeight = FontWeight.Medium)) {
              append(" • won ")
            }
            withStyle(SpanStyle(color = Color(0xFFFFD54F), fontWeight = FontWeight.Black)) {
              append("${event.multiplier}x")
            }
            withStyle(SpanStyle(color = Color(0xFFFFF3E0), fontWeight = FontWeight.Medium)) {
              append("\nback ")
            }
            withStyle(SpanStyle(color = Color(0xFFFFD54F), fontWeight = FontWeight.Black)) {
              append(LivoGameBettingChips.formatFull(event.backCoins))
            }
            withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.SemiBold)) {
              append(" coins!")
            }
          },
          fontSize = 11.sp,
          lineHeight = 14.sp,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(6.dp))

        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(
              Brush.radialGradient(
                listOf(Color(0xFFFF6E27), Color(0xFFD50000), Color(0xFF8E0000))
              )
            )
            .border(1.8.dp, Color(0xFFFFE57F), CircleShape)
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
              text = "${event.multiplier}x",
              color = Color(0xFFFFF176),
              fontSize = 10.5.sp,
              fontWeight = FontWeight.Black,
              lineHeight = 11.sp,
              textAlign = TextAlign.Center
            )
            Text(
              text = "WIN",
              color = Color(0xFFFFE082),
              fontSize = 7.5.sp,
              fontWeight = FontWeight.Bold,
              lineHeight = 8.sp
            )
          }
        }
      }
    }
  }
}
