package com.example.ui.screens.games

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.data.arcade.LivoCentralGameId
import com.example.data.arcade.LivoGameBettingChips
import com.example.data.model.UserEntity
import com.example.data.repository.LivoRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.random.Random

private data class ClubBetSlot(
  val key: String,
  val name: String,
  val badge: String,
  val multiplier: Long,
  val color: Color
)

// Exact 10 multipliers matching Pics 7-8
private val BOUNTY_CLUBS: List<ClubBetSlot> = listOf(
  ClubBetSlot("psg", "PSG", "🔵", 2L, Color(0xFF1D4ED8)),
  ClubBetSlot("bayern", "Bayern", "🔴", 5L, Color(0xFFDC2626)),
  ClubBetSlot("man_utd", "Man Utd", "🟡", 8L, Color(0xFFB91C1C)),
  ClubBetSlot("eagle_18", "Al-Ahli", "🟢", 18L, Color(0xFF15803D)),
  ClubBetSlot("falcon_66", "Falcon", "🩵", 66L, Color(0xFF0E7490)),
  ClubBetSlot("gulf_50", "Gulf FC", "🟣", 50L, Color(0xFF4F46E5)),
  ClubBetSlot("ahly_100", "Al Ahly", "🦅", 100L, Color(0xFF991B1B)),
  ClubBetSlot("raja_88", "Raja", "💚", 88L, Color(0xFF166534)),
  ClubBetSlot("tigers_30", "Qadsia", "🖤", 30L, Color(0xFFA16207)),
  ClubBetSlot("hilal_20", "Al Hilal", "🔷", 20L, Color(0xFF1E40AF))
)

/**
 * Bounty Football (Pics 5-9):
 * - Pic 6: Stadium pitch splash with golden striped progress bar
 * - Pics 7-8: Stadium backdrop, golden marquee ring around 10 club bet cells (X2..X100),
 *             alarm countdown, REPEAT, Total/My invest, history strip with new, 50K..20M chips
 * - Pic 9: Green result card with purple round banner & current-round-only victors
 */
@Composable
fun BountyFootballGameScreen(
  currentUser: UserEntity?,
  repository: LivoRepository?,
  onBack: () -> Unit
) {
  val scope = rememberCoroutineScope()
  val userId = currentUser?.id.orEmpty()
  val (walletBalance, walletEngine) = rememberGameWalletBalance(userId, repository)
  val gameKey = LivoCentralGameId.BOUNTY_FOOTBALL.key

  var showSplash by remember { mutableStateOf(true) }
  var isMuted by remember { mutableStateOf(false) }
  var selectedChip by remember { mutableLongStateOf(50_000L) }
  var roundNumber by remember { mutableIntStateOf(101000098) }
  var phase by remember { mutableStateOf("BETTING") }
  var countdown by remember { mutableIntStateOf(15) }
  var highlightKey by remember { mutableStateOf<String?>(null) }

  var currentBets by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
  var lastBets by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
  var betTxIds by remember { mutableStateOf<List<Pair<String, Long>>>(emptyList()) }
  var winnerClub by remember { mutableStateOf(BOUNTY_CLUBS[1]) }
  var lastRoundStake by remember { mutableLongStateOf(0L) }
  var lastRoundWin by remember { mutableLongStateOf(0L) }
  var history by remember { mutableStateOf(listOf(BOUNTY_CLUBS[0], BOUNTY_CLUBS[0], BOUNTY_CLUBS[8], BOUNTY_CLUBS[1], BOUNTY_CLUBS[5])) }
  var toastMsg by remember { mutableStateOf<String?>(null) }

  fun placeClubBet(club: ClubBetSlot, amount: Long = selectedChip) {
    if (phase != "BETTING") {
      toastMsg = "Round closed!"
      return
    }
    if (walletEngine == null || userId.isBlank()) {
      toastMsg = "Sign in to place bets"
      return
    }
    if (walletBalance < amount) {
      toastMsg = "Insufficient coins"
      return
    }
    val txId = "BF-${UUID.randomUUID().toString().replace("-", "").take(12)}"
    scope.launch {
      val res = walletEngine.placeGameBet(
        userId = userId,
        gameId = gameKey,
        roundId = "NO.$roundNumber",
        selections = mapOf(club.key to amount),
        txId = txId
      )
      res.fold(
        onSuccess = {
          currentBets = currentBets.toMutableMap().apply {
            this[club.key] = (this[club.key] ?: 0L) + amount
          }
          betTxIds = betTxIds + (txId to amount)
        },
        onFailure = { toastMsg = it.message ?: "Bet failed" }
      )
    }
  }

  LaunchedEffect(showSplash, roundNumber) {
    if (showSplash) return@LaunchedEffect
    phase = "BETTING"
    countdown = 15
    highlightKey = null
    while (countdown > 0) {
      delay(1000L)
      countdown -= 1
    }
    phase = "SPINNING"
    val picked = BOUNTY_CLUBS[Random.nextInt(BOUNTY_CLUBS.size)]
    repeat(16) { i ->
      highlightKey = BOUNTY_CLUBS[i % BOUNTY_CLUBS.size].key
      delay(90L + i * 7L)
    }
    highlightKey = picked.key
    winnerClub = picked
    val myStake = currentBets.values.sum()
    val winningStake = currentBets[picked.key] ?: 0L
    val payout = winningStake * picked.multiplier
    lastRoundStake = myStake
    lastRoundWin = payout

    if (walletEngine != null && betTxIds.isNotEmpty() && userId.isNotBlank()) {
      var remaining = payout
      betTxIds.forEachIndexed { idx, (txId, stake) ->
        val share = if (idx == betTxIds.lastIndex) remaining else 0L
        remaining -= share
        walletEngine.settleGamePayout(
          userId = userId,
          betTxId = txId,
          gameId = gameKey,
          roundId = "NO.$roundNumber",
          stakeAmount = stake,
          wonAmount = share,
          isWin = share > 0L,
          summary = if (share > 0L) "${picked.name} X${picked.multiplier} (+$share)" else "${picked.name} missed"
        )
      }
    }

    if (currentBets.isNotEmpty()) lastBets = currentBets
    history = (listOf(picked) + history).take(12)
    phase = "RESULT"
    delay(3200L)
    currentBets = emptyMap()
    betTxIds = emptyList()
    roundNumber += 1
  }

  Box(modifier = Modifier.fillMaxSize().testTag("bounty_football_game_screen")) {
    Image(
      painter = painterResource(R.drawable.bg_bounty_stadium),
      contentDescription = null,
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize()
    )
    Box(modifier = Modifier.fillMaxSize().background(Color(0x55002B14)))

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
      // Top Green Balance Bar (Pic 7)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = Color(0xFF22C55E),
          border = BorderStroke(1.5.dp, Color(0xFFBBF7D0))
        ) {
          Text(
            text = "Balance  🪙 ${LivoGameBettingChips.formatShort(walletBalance)}",
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
          )
        }
        IconButton(onClick = { isMuted = !isMuted }, modifier = Modifier.size(48.dp)) {
          Icon(if (isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp, contentDescription = "Sound", tint = Color.White)
        }
      }

      // Timer badge
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp)
      ) {
        Text("NO.$roundNumber", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Surface(
          shape = CircleShape,
          color = Color(0xFFEA580C),
          border = BorderStroke(2.dp, Color(0xFFFDE047))
        ) {
          Text(
            text = "${countdown}s",
            color = Color(0xFFFEF08A),
            fontSize = 12.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
          )
        }
      }

      Spacer(modifier = Modifier.height(4.dp))

      // Golden Ring Green Betting Pitch (Pics 7-8)
      Surface(
        shape = CircleShape,
        color = Color(0xFF14532D),
        border = BorderStroke(5.dp, Color(0xFFFBBF24)),
        modifier = Modifier
          .fillMaxWidth(0.95f)
          .weight(1f)
      ) {
        Column(
          verticalArrangement = Arrangement.spacedBy(3.dp),
          modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 18.dp)
        ) {
          for (row in 0 until 5) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth().weight(1f)) {
              for (col in 0 until 2) {
                val club = BOUNTY_CLUBS[row * 2 + col]
                val myBet = currentBets[club.key] ?: 0L
                val isLit = highlightKey == club.key
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = if (isLit) Color(0xFF22C55E) else Color(0xFF166534),
                  border = BorderStroke(if (isLit) 2.2.dp else 1.dp, if (isLit) Color(0xFFFDE047) else Color(0xFF4ADE80).copy(alpha = 0.55f)),
                  modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { placeClubBet(club) }
                    .testTag("bounty_club_${club.key}")
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)
                  ) {
                    Text(club.badge, fontSize = 16.sp)
                    Column(horizontalAlignment = Alignment.End) {
                      Text("X${club.multiplier}", color = Color(0xFFDCFCE7), fontSize = 13.sp, fontWeight = FontWeight.Black)
                      if (myBet > 0L) {
                        Text(LivoGameBettingChips.formatShort(myBet), color = Color(0xFFFDE047), fontSize = 9.sp, fontWeight = FontWeight.Black)
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(4.dp))

      // Total Invest / My Invest / Repeat Row
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
      ) {
        Text(
          "My invest: ${LivoGameBettingChips.formatShort(currentBets.values.sum())}",
          color = Color.White,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold
        )
        Surface(
          shape = CircleShape,
          color = if (lastBets.isNotEmpty() && phase == "BETTING") Color(0xFFF59E0B) else Color(0xFF6B7280),
          border = BorderStroke(1.5.dp, Color.White),
          modifier = Modifier
            .heightIn(min = 42.dp)
            .clip(CircleShape)
            .clickable(enabled = lastBets.isNotEmpty() && phase == "BETTING") {
              lastBets.forEach { (k, amt) ->
                BOUNTY_CLUBS.firstOrNull { it.key == k }?.let { placeClubBet(it, amt) }
              }
            }
            .testTag("bounty_repeat_btn")
        ) {
          Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            Text("REPEAT", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
          }
        }
      }

      Spacer(modifier = Modifier.height(4.dp))

      // History Strip (Pic 7)
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xAA064E3B),
        border = BorderStroke(1.2.dp, Color(0xFFFBBF24)),
        modifier = Modifier.fillMaxWidth()
      ) {
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
        ) {
          itemsIndexed(history) { idx, c ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text(c.badge, fontSize = 16.sp)
              if (idx == 0) Text("new", color = Color(0xFF38BDF8), fontSize = 7.sp, fontWeight = FontWeight.Black)
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      // 6 Chip Buttons (50K, 100K, 500K, 1M, 5M, 20M)
      StandardSixChipRow(
        selectedChip = selectedChip,
        onSelectChip = { selectedChip = it },
        tagPrefix = "bounty_football",
        chipSize = 42.dp
      )
    }

    // Pic 9: Green Result Sheet (Current Round Winners Only)
    AnimatedVisibility(
      visible = phase == "RESULT",
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.align(Alignment.BottomCenter).zIndex(20f)
    ) {
      val winners = currentRoundWinnerList(currentUser, lastRoundStake, lastRoundWin)
      Surface(
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        color = Color(0xEE14532D),
        border = BorderStroke(2.dp, Color(0xFFFBBF24)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.padding(16.dp)
        ) {
          Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFF831843), border = BorderStroke(1.dp, Color(0xFFFBBF24))) {
            Text("NO. $roundNumber", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
          }
          Text(winnerClub.badge, fontSize = 36.sp)
          Text("X${winnerClub.multiplier}", color = Color(0xFFFDE047), fontSize = 22.sp, fontWeight = FontWeight.Black)
          Text(
            text = when {
              lastRoundStake <= 0L -> "You have selected nothing this round"
              lastRoundWin > 0L -> "Won +${LivoGameBettingChips.formatFull(lastRoundWin)} Coins!"
              else -> "Missed this round — try again!"
            },
            color = Color.White,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold
          )
          Text("— The top victors of this round —", color = Color(0xFFDCFCE7), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
          if (winners.isEmpty()) {
            Text("No winners in this round yet", color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp)
          } else {
            winners.forEach { w ->
              Text("#${w.rank} ${w.nickname}  +${LivoGameBettingChips.formatShort(w.amountWon)}", color = Color(0xFFFDE047), fontSize = 12.sp, fontWeight = FontWeight.Black)
            }
          }
        }
      }
    }

    CompactGameStatusToast(
      message = toastMsg,
      onClear = { toastMsg = null },
      modifier = Modifier.align(Alignment.TopCenter).padding(top = 52.dp).zIndex(30f)
    )

    if (showSplash) {
      NewGameSplashOverlay(
        splashResId = R.drawable.splash_bounty_football,
        barColors = listOf(Color(0xFFF97316), Color(0xFFFDE047), Color(0xFFF59E0B)),
        onFinished = { showSplash = false }
      )
    }
  }
}
