package com.example.ui.screens.arcade

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.arcade.ArcadeRoundHistory
import com.example.data.arcade.GloryCupTeam
import com.example.data.arcade.LivoGameBettingChips
import com.example.ui.components.UserAvatar
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal enum class GloryCupStage {
  TROPHY_INTRO,
  LOADING,
  GAME
}

internal data class GloryCupChipSpec(
  val amount: Long,
  val label: String,
  val outerColor: Color,
  val rimColor: Color,
  val glowColor: Color
)

internal val GLORY_CUP_CHIPS: List<GloryCupChipSpec> = listOf(
  GloryCupChipSpec(50_000L, "50K", Color(0xFF1E6CF5), Color(0xFF8CC8FF), Color(0xFF3FA0FF)),
  GloryCupChipSpec(100_000L, "100K", Color(0xFF1FA63B), Color(0xFF9DF29B), Color(0xFF4ADE64)),
  GloryCupChipSpec(500_000L, "500K", Color(0xFFE09114), Color(0xFFFFE590), Color(0xFFFBBF24)),
  GloryCupChipSpec(1_000_000L, "1M", Color(0xFF9333EA), Color(0xFFE9D5FF), Color(0xFFC084FC)),
  GloryCupChipSpec(5_000_000L, "5M", Color(0xFFD62828), Color(0xFFFFA5A5), Color(0xFFEF4444)),
  GloryCupChipSpec(20_000_000L, "20M", Color(0xFFB45309), Color(0xFFFDE68A), Color(0xFFF59E0B))
)

internal fun gloryCupMultiplier(code: String): Long = when (code.uppercase(Locale.US)) {
  "ES", "FR" -> 4L
  "BR", "AR" -> 6L
  "PT", "DE" -> 12L
  "TR", "SA" -> 40L
  else -> 4L
}

private val GoldRimLight = Color(0xFFF7DC7A)
private val GoldRimDeep = Color(0xFFB38620)
private val ButtonGreenTop = Color(0xFF2B6F3E)
private val ButtonGreenBottom = Color(0xFF0E3820)
private val HudDarkGreen = Color(0xFF0A2D19)
private val HudGoldText = Color(0xFFFFE175)

/**
 * STAGE 1: Exact pure-black splash screen displaying the golden football trophy first.
 */
@Composable
internal fun GloryCupStageOneTrophySplash(
  onComplete: () -> Unit
) {
  val alphaAnim by animateFloatAsState(
    targetValue = 1f,
    animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
    label = "stage1_alpha"
  )
  LaunchedEffect(Unit) {
    delay(1250L)
    onComplete()
  }
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black)
      .clickable { onComplete() }
      .testTag("glory_cup_stage_one")
  ) {
    Image(
      painter = painterResource(id = R.drawable.glory_cup_trophy_black),
      contentDescription = "FIFA Trophy",
      contentScale = ContentScale.Fit,
      modifier = Modifier
        .fillMaxSize()
        .alpha(alphaAnim)
    )
  }
}

/**
 * STAGE 2: Exact GLORY CUP night stadium loading screen with live green-to-yellow progress bar.
 */
@Composable
internal fun GloryCupStageTwoLoading(
  onComplete: () -> Unit
) {
  var targetProgress by remember { mutableFloatStateOf(0f) }
  val progress by animateFloatAsState(
    targetValue = targetProgress,
    animationSpec = tween(durationMillis = 1650, easing = FastOutSlowInEasing),
    label = "glory_cup_loading_progress"
  )
  LaunchedEffect(Unit) {
    targetProgress = 1f
    delay(1850L)
    onComplete()
  }
  val pct = (progress * 100f).toInt().coerceIn(0, 100)

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          listOf(Color(0xFF04140B), Color(0xFF072312), Color(0xFF031108))
        )
      )
      .testTag("glory_cup_stage_two")
  ) {
    Image(
      painter = painterResource(id = R.drawable.glory_cup_loading_bg),
      contentDescription = "FIFA Loading",
      contentScale = ContentScale.Crop,
      alignment = Alignment.TopCenter,
      modifier = Modifier
        .fillMaxWidth()
        .fillMaxHeight(0.9f)
        .align(Alignment.TopCenter)
    )

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 24.dp)
        .padding(bottom = 34.dp)
    ) {
      Text(
        text = "$pct%",
        color = Color.White,
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center
      )
      Spacer(modifier = Modifier.height(6.dp))
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(14.dp)
          .clip(RoundedCornerShape(3.dp))
          .background(Color(0xDD041009))
          .border(1.dp, Color(0xFF5D7A4E), RoundedCornerShape(3.dp))
      ) {
        Box(
          modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth(progress.coerceIn(0.02f, 1f))
            .background(
              Brush.horizontalGradient(
                listOf(
                  Color(0xFF1E6E32),
                  Color(0xFF47B33D),
                  Color(0xFFC8CE27)
                )
              )
            )
        )
      }
      Spacer(modifier = Modifier.height(18.dp))
    }

    Text(
      text = "version:923eaa3",
      color = Color(0xFF22D35A),
      fontSize = 11.sp,
      fontWeight = FontWeight.Medium,
      modifier = Modifier
        .align(Alignment.BottomEnd)
        .navigationBarsPadding()
        .padding(end = 10.dp, bottom = 6.dp)
    )
  }
}

/**
 * STAGE 3 Top HUD: Back button, Wi-Fi latency, centered digital flip COUNT DOWN, 4 gold-green action buttons.
 */
@Composable
internal fun GloryCupTopHudBar(
  remainingSec: Int,
  isConnected: Boolean,
  soundEnabled: Boolean,
  onBack: () -> Unit,
  onToggleSound: () -> Unit,
  onShowLeaderboard: (() -> Unit)?,
  onShowHelp: () -> Unit,
  onShowHistory: () -> Unit
) {
  val mm = (remainingSec / 60).coerceIn(0, 99)
  val ss = (remainingSec % 60).coerceIn(0, 59)
  val clockText = String.format(Locale.US, "%02d:%02d", mm, ss)

  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
      .fillMaxWidth()
      .statusBarsPadding()
      .padding(horizontal = 4.dp, vertical = 4.dp)
  ) {
    GloryCupRoundIconButton(
      icon = Icons.AutoMirrored.Filled.Reply,
      contentDescription = "Back",
      tint = Color(0xFFFFD84D),
      isWarmBrown = true,
      testTag = "glory_cup_back_button",
      onClick = onBack
    )
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.width(34.dp)
    ) {
      Icon(
        imageVector = Icons.Default.Wifi,
        contentDescription = if (isConnected) "Connected" else "Offline",
        tint = if (isConnected) Color(0xFF4ADE55) else Color(0xFFF87171),
        modifier = Modifier.size(20.dp)
      )
      Text(
        text = if (isConnected) "42ms" else "OFF",
        color = if (isConnected) Color(0xFF4ADE55) else Color(0xFFF87171),
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1
      )
    }

    Spacer(modifier = Modifier.weight(1f))

    // Centered digital COUNT DOWN box
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        text = "COUNT DOWN",
        color = Color(0xFFDDE7EE),
        fontSize = 8.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.6.sp,
        maxLines = 1
      )
      Spacer(modifier = Modifier.height(2.dp))
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .width(74.dp)
          .height(30.dp)
          .clip(RoundedCornerShape(6.dp))
          .background(
            Brush.verticalGradient(
              listOf(Color(0xFF1A2836), Color(0xFF0A1118), Color(0xFF213447))
            )
          )
          .border(1.4.dp, Color(0xFFCBD5E1), RoundedCornerShape(6.dp))
      ) {
        Text(
          text = clockText,
          color = Color.White,
          fontSize = 17.sp,
          fontWeight = FontWeight.Black,
          fontFamily = FontFamily.Monospace,
          letterSpacing = 0.8.sp
        )
      }
    }

    Spacer(modifier = Modifier.weight(1f))

    GloryCupRoundIconButton(
      icon = if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
      contentDescription = if (soundEnabled) "Mute sound" else "Enable sound",
      tint = Color(0xFFFFD84D),
      testTag = "glory_cup_sound_button",
      onClick = onToggleSound
    )
    if (onShowLeaderboard != null) {
      GloryCupRoundIconButton(
        icon = Icons.Default.EmojiEvents,
        contentDescription = "Leaderboard",
        tint = Color(0xFFFFD84D),
        testTag = "glory_cup_leaderboard_button",
        onClick = onShowLeaderboard
      )
    }
    GloryCupRoundIconButton(
      icon = Icons.Default.QuestionMark,
      contentDescription = "Help",
      tint = Color(0xFFFFD84D),
      testTag = "glory_cup_help_button",
      onClick = onShowHelp
    )
    GloryCupRoundIconButton(
      icon = Icons.Default.History,
      contentDescription = "History",
      tint = Color(0xFFFFD84D),
      testTag = "glory_cup_history_button",
      onClick = onShowHistory
    )
  }
}

@Composable
private fun GloryCupRoundIconButton(
  icon: ImageVector,
  contentDescription: String,
  tint: Color,
  isWarmBrown: Boolean = false,
  testTag: String,
  onClick: () -> Unit
) {
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .minimumInteractiveComponentSize()
      .size(38.dp)
      .clip(CircleShape)
      .background(
        Brush.verticalGradient(
          if (isWarmBrown) listOf(Color(0xFF7B4E20), Color(0xFF3E2209))
          else listOf(ButtonGreenTop, ButtonGreenBottom)
        )
      )
      .border(1.5.dp, Brush.verticalGradient(listOf(GoldRimLight, GoldRimDeep)), CircleShape)
      .clickable(onClick = onClick)
      .testTag(testTag)
  ) {
    Icon(
      imageVector = icon,
      contentDescription = contentDescription,
      tint = tint,
      modifier = Modifier.size(19.dp)
    )
  }
}

/**
 * STAGE 3 Jackpot Row: Players button on left + dark green/gold 9-digit J·A·C·K·P·O·T odometer.
 */
@Composable
internal fun GloryCupJackpotRow(
  jackpotValue: Long,
  playerCount: Int,
  onPlayersClick: () -> Unit
) {
  val digits = jackpotValue.coerceAtLeast(0L).toString().padStart(9, '0').takeLast(9)

  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 24.dp)
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .minimumInteractiveComponentSize()
        .size(40.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(
          Brush.verticalGradient(listOf(Color(0xFF1F4C4F), Color(0xFF0C2629)))
        )
        .border(1.2.dp, Color(0xFF6DD4C5), RoundedCornerShape(10.dp))
        .clickable(onClick = onPlayersClick)
        .testTag("glory_cup_players_button")
    ) {
      Icon(
        imageVector = Icons.Default.Group,
        contentDescription = "$playerCount players",
        tint = Color(0xFF9DF86F),
        modifier = Modifier.size(21.dp)
      )
    }

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.weight(1f)
    ) {
      Text(
        text = "· J · A · C · K · P · O · T ·",
        color = Color(0xFFFFF2B2),
        fontSize = 13.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = 1.4.sp
      )
      Spacer(modifier = Modifier.height(2.dp))
      Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(6.dp))
          .background(Color(0xFF062119))
          .border(1.5.dp, Brush.horizontalGradient(listOf(GoldRimDeep, GoldRimLight, GoldRimDeep)), RoundedCornerShape(6.dp))
          .padding(horizontal = 4.dp, vertical = 3.dp)
      ) {
        digits.forEach { ch ->
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .weight(1f)
              .height(26.dp)
              .clip(RoundedCornerShape(3.dp))
              .background(
                Brush.verticalGradient(
                  listOf(Color(0xFF0A4A3E), Color(0xFF04221C), Color(0xFF0D594B))
                )
              )
              .border(0.6.dp, Color(0xFF2FA88F).copy(alpha = 0.5f), RoundedCornerShape(3.dp))
          ) {
            Text(
              text = ch.toString(),
              color = Color(0xFFFFFFB8),
              fontSize = 16.sp,
              fontWeight = FontWeight.Black,
              fontFamily = FontFamily.Monospace
            )
          }
        }
      }
    }
  }
}

/**
 * STAGE 3 2×4 International Flag Betting Grid matching the exact dark-emerald card with dividers.
 */
@Composable
internal fun GloryCupTeamGrid(
  teams: List<GloryCupTeam>,
  placedBets: Map<String, Long>,
  winningTeamCode: String?,
  enabled: Boolean,
  onTapTeam: (GloryCupTeam) -> Unit
) {
  val row1 = teams.take(4)
  val row2 = teams.drop(4).take(4)

  val pulseInf = rememberInfiniteTransition(label = "winner_cell_pulse")
  val winnerGlow by pulseInf.animateFloat(
    initialValue = 0.45f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "winner_cell_glow"
  )

  Surface(
    shape = RoundedCornerShape(10.dp),
    color = Color(0xCC0A2E1A),
    border = BorderStroke(1.2.dp, Color(0xB891D4A5)),
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 20.dp)
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      GloryCupTeamRow(
        rowTeams = row1,
        placedBets = placedBets,
        winningTeamCode = winningTeamCode,
        winnerGlow = winnerGlow,
        enabled = enabled,
        onTapTeam = onTapTeam
      )
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(0.8.dp)
          .background(Color(0x5584C89A))
      )
      GloryCupTeamRow(
        rowTeams = row2,
        placedBets = placedBets,
        winningTeamCode = winningTeamCode,
        winnerGlow = winnerGlow,
        enabled = enabled,
        onTapTeam = onTapTeam
      )
    }
  }
}

@Composable
private fun GloryCupTeamRow(
  rowTeams: List<GloryCupTeam>,
  placedBets: Map<String, Long>,
  winningTeamCode: String?,
  winnerGlow: Float,
  enabled: Boolean,
  onTapTeam: (GloryCupTeam) -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .height(106.dp)
  ) {
    rowTeams.forEachIndexed { idx, team ->
      val stake = placedBets[team.code] ?: 0L
      val isWinner = winningTeamCode == team.code
      val mult = gloryCupMultiplier(team.code)

      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .weight(1f)
          .fillMaxHeight()
          .background(
            when {
              isWinner -> Color(0xFF22C55E).copy(alpha = 0.28f * winnerGlow)
              stake > 0L -> Color(0xFF155E34).copy(alpha = 0.45f)
              else -> Color.Transparent
            }
          )
          .then(
            if (isWinner) Modifier.border(1.8.dp, GoldRimLight.copy(alpha = winnerGlow))
            else Modifier
          )
          .clickable(enabled = enabled) { onTapTeam(team) }
          .testTag("glory_team_${team.code}")
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
          modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
        ) {
          CountryFlagArt(
            code = team.code,
            modifier = Modifier
              .width(54.dp)
              .height(36.dp)
              .shadow(3.dp, RoundedCornerShape(3.dp))
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "X$mult",
            color = if (isWinner) GoldRimLight else Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Black,
            fontStyle = FontStyle.Italic
          )
          Spacer(modifier = Modifier.height(3.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
              .fillMaxWidth(0.92f)
              .height(20.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(Color(0x99062413))
              .border(
                width = 0.6.dp,
                color = if (stake > 0L) GoldRimLight.copy(alpha = 0.8f) else Color(0x3376B88C),
                shape = RoundedCornerShape(4.dp)
              )
              .padding(horizontal = 4.dp)
          ) {
            GoldCoinDot(size = 12.dp)
            Spacer(modifier = Modifier.width(3.dp))
            Text(
              text = if (stake > 0L) LivoGameBettingChips.formatShort(stake) else "0",
              color = if (stake > 0L) HudGoldText else Color(0xFFE2E8F0),
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
      }

      if (idx < rowTeams.lastIndex) {
        Box(
          modifier = Modifier
            .width(0.8.dp)
            .fillMaxHeight()
            .background(Color(0x5584C89A))
        )
      }
    }
  }
}

/**
 * STAGE 3 Record Strip: Gold-outlined Record ribbon arrow + circular winning flag badges.
 */
@Composable
internal fun GloryCupRecordStrip(
  history: List<ArcadeRoundHistory>,
  teams: List<GloryCupTeam>,
  onClickRecord: () -> Unit
) {
  val arrowShape = remember {
    GenericShape { size, _ ->
      val tip = size.width * 0.16f
      moveTo(0f, 0f)
      lineTo(size.width - tip, 0f)
      lineTo(size.width, size.height / 2f)
      lineTo(size.width - tip, size.height)
      lineTo(0f, size.height)
      close()
    }
  }

  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp)
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .minimumInteractiveComponentSize()
        .height(28.dp)
        .width(82.dp)
        .clip(arrowShape)
        .background(
          Brush.horizontalGradient(listOf(Color(0xFF3E2610), Color(0xFF6B3E14)))
        )
        .border(1.dp, GoldRimLight, arrowShape)
        .clickable(onClick = onClickRecord)
        .padding(end = 10.dp)
        .testTag("glory_cup_record_button")
    ) {
      Text(
        text = "Record",
        color = Color(0xFFFFD885),
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold
      )
    }

    Spacer(modifier = Modifier.width(6.dp))

    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(5.dp),
      contentPadding = PaddingValues(end = 6.dp),
      modifier = Modifier.weight(1f)
    ) {
      items(history.take(12), key = { it.roundId }) { item ->
        val code = teams.firstOrNull { it.code == item.resultKey }?.code ?: item.resultKey
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(Color.White)
            .border(1.2.dp, Color(0xFFE2E8F0), CircleShape)
        ) {
          CountryFlagArt(
            code = code,
            modifier = Modifier
              .size(24.dp)
              .clip(CircleShape)
          )
        }
      }
    }
  }
}

/**
 * STAGE 3 Bottom Control Dock: User avatar + balance, 4 soccer betting chips (200/1K/10K/500K), Repeat pill.
 */
@Composable
internal fun GloryCupBottomDock(
  photoUrl: String?,
  walletBalance: Long,
  selectedChip: Long,
  repeatAmount: Long,
  canRepeat: Boolean,
  onSelectChip: (Long) -> Unit,
  onRepeat: () -> Unit,
  onOpenBalance: () -> Unit
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 8.dp)
  ) {
    // Avatar + coin balance
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.width(62.dp)
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(48.dp)
          .clip(RoundedCornerShape(6.dp))
          .background(Color(0xFF0A2D19))
          .border(2.dp, Brush.verticalGradient(listOf(GoldRimLight, GoldRimDeep)), RoundedCornerShape(6.dp))
          .clickable(onClick = onOpenBalance)
      ) {
        UserAvatar(
          photoUrl = photoUrl,
          size = 44.dp
        )
      }
      Spacer(modifier = Modifier.height(3.dp))
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
          .clickable(onClick = onOpenBalance)
          .testTag("glory_cup_balance_row")
      ) {
        GoldCoinDot(size = 12.dp)
        Spacer(modifier = Modifier.width(2.dp))
        Text(
          text = LivoGameBettingChips.formatShort(walletBalance),
          color = HudGoldText,
          fontSize = 11.sp,
          fontWeight = FontWeight.Black,
          maxLines = 1
        )
        Spacer(modifier = Modifier.width(2.dp))
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(13.dp)
            .clip(CircleShape)
            .background(Color(0xFFF5B71A))
        ) {
          Icon(
            imageVector = Icons.Default.Add,
            contentDescription = "Balance details",
            tint = Color(0xFF2E1A00),
            modifier = Modifier.size(10.dp)
          )
        }
      }
    }

    // 4 soccer-ball betting chips
    Row(
      horizontalArrangement = Arrangement.SpaceEvenly,
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.weight(1f)
    ) {
      GLORY_CUP_CHIPS.forEach { spec ->
        GloryCupSoccerChip(
          spec = spec,
          selected = selectedChip == spec.amount,
          onClick = { onSelectChip(spec.amount) }
        )
      }
    }

    // Glossy Repeat pill button
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .minimumInteractiveComponentSize()
        .width(96.dp)
        .height(50.dp)
        .clip(RoundedCornerShape(25.dp))
        .background(
          Brush.verticalGradient(
            if (canRepeat) listOf(Color(0xFF81D8FF), Color(0xFF238BE6), Color(0xFF155AA8))
            else listOf(Color(0xFF6A8396), Color(0xFF3E5668), Color(0xFF293B49))
          )
        )
        .border(
          width = 1.6.dp,
          brush = Brush.verticalGradient(listOf(Color.White, Color(0xFF7BB8E8))),
          shape = RoundedCornerShape(25.dp)
        )
        .clickable(enabled = canRepeat, onClick = onRepeat)
        .testTag("glory_cup_repeat_button")
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          GoldCoinDot(size = 11.dp)
          Spacer(modifier = Modifier.width(3.dp))
          Text(
            text = if (repeatAmount > 0L) LivoGameBettingChips.formatShort(repeatAmount) else "0",
            color = HudGoldText,
            fontSize = 11.sp,
            fontWeight = FontWeight.Black
          )
        }
        Text(
          text = "Repeat",
          color = Color.White,
          fontSize = 15.sp,
          fontWeight = FontWeight.Black,
          letterSpacing = 0.3.sp
        )
      }
    }
  }
}

@Composable
private fun GloryCupSoccerChip(
  spec: GloryCupChipSpec,
  selected: Boolean,
  onClick: () -> Unit
) {
  val chipScale by animateFloatAsState(
    targetValue = if (selected) 1.1f else 0.96f,
    animationSpec = tween(160),
    label = "chip_scale"
  )
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier
      .minimumInteractiveComponentSize()
      .clickable(onClick = onClick)
      .testTag("glory_chip_${spec.label}")
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(44.dp)
        .scale(chipScale)
        .shadow(if (selected) 8.dp else 2.dp, CircleShape, ambientColor = spec.glowColor, spotColor = spec.glowColor)
        .clip(CircleShape)
        .background(
          Brush.radialGradient(listOf(spec.rimColor, spec.outerColor, Color(0xFF0A1014)))
        )
        .border(
          width = if (selected) 2.6.dp else 1.2.dp,
          color = if (selected) Color(0xFFBCE6FF) else spec.rimColor.copy(alpha = 0.8f),
          shape = CircleShape
        )
    ) {
      // Stylized soccer ball pattern in center of chip
      Canvas(modifier = Modifier.size(28.dp)) {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        drawCircle(
          brush = Brush.radialGradient(listOf(Color.White, Color(0xFFDDE3EA))),
          radius = r,
          center = c
        )
        // Center pentagon
        val p = Path()
        for (i in 0 until 5) {
          val ang = (i * 72 - 90) * PI / 180.0
          val px = c.x + (r * 0.42f * cos(ang)).toFloat()
          val py = c.y + (r * 0.42f * sin(ang)).toFloat()
          if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
        }
        p.close()
        drawPath(p, color = spec.outerColor.copy(alpha = 0.42f))
        drawPath(p, color = Color.White.copy(alpha = 0.85f), style = Stroke(width = 1.2f))
      }
    }
    Spacer(modifier = Modifier.height(2.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
      GoldCoinDot(size = 9.dp)
      Spacer(modifier = Modifier.width(2.dp))
      Text(
        text = spec.label,
        color = if (selected) Color.White else Color(0xFFD1FAE5),
        fontSize = 10.sp,
        fontWeight = FontWeight.Black
      )
    }
  }
}

@Composable
internal fun GoldCoinDot(size: Dp) {
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .size(size)
      .clip(CircleShape)
      .background(Brush.radialGradient(listOf(Color(0xFFFFF099), Color(0xFFE5A210), Color(0xFF945D00))))
      .border(0.6.dp, Color(0xFFFFF7C2), CircleShape)
  ) {
    Text(
      text = "$",
      color = Color(0xFF6B3D00),
      fontSize = (size.value * 0.62f).sp,
      fontWeight = FontWeight.Black,
      lineHeight = size.value.sp
    )
  }
}

/**
 * Crisp Canvas-drawn international flags matching the exact 8 countries in Pic 3.
 */
@Composable
internal fun CountryFlagArt(code: String, modifier: Modifier = Modifier) {
  Canvas(
    modifier = modifier
      .clip(RoundedCornerShape(3.dp))
      .border(0.7.dp, Color.White.copy(alpha = 0.65f), RoundedCornerShape(3.dp))
  ) {
    val w = size.width
    val h = size.height
    when (code.uppercase(Locale.US)) {
      "ES" -> {
        drawRect(Color(0xFFC60B1E), Offset.Zero, Size(w, h))
        drawRect(Color(0xFFFFC400), Offset(0f, h * 0.25f), Size(w, h * 0.5f))
        drawRoundRect(
          color = Color(0xFFB45309),
          topLeft = Offset(w * 0.22f, h * 0.34f),
          size = Size(w * 0.14f, h * 0.32f),
          cornerRadius = CornerRadius(3f, 3f)
        )
      }
      "BR" -> {
        drawRect(Color(0xFF009C3B), Offset.Zero, Size(w, h))
        val diamond = Path().apply {
          moveTo(w / 2f, h * 0.12f)
          lineTo(w * 0.9f, h / 2f)
          lineTo(w / 2f, h * 0.88f)
          lineTo(w * 0.1f, h / 2f)
          close()
        }
        drawPath(diamond, Color(0xFFFFDF00))
        drawCircle(Color(0xFF002776), radius = h * 0.24f, center = Offset(w / 2f, h / 2f))
        drawLine(Color.White, Offset(w * 0.34f, h * 0.45f), Offset(w * 0.66f, h * 0.55f), strokeWidth = 2f)
      }
      "PT" -> {
        drawRect(Color(0xFF006600), Offset.Zero, Size(w * 0.4f, h))
        drawRect(Color(0xFFFF0000), Offset(w * 0.4f, 0f), Size(w * 0.6f, h))
        drawCircle(Color(0xFFFFCC00), radius = h * 0.24f, center = Offset(w * 0.4f, h / 2f))
        drawCircle(Color(0xFFB91C1C), radius = h * 0.15f, center = Offset(w * 0.4f, h / 2f))
      }
      "TR" -> {
        drawRect(Color(0xFFE30A17), Offset.Zero, Size(w, h))
        drawCircle(Color.White, radius = h * 0.26f, center = Offset(w * 0.40f, h / 2f))
        drawCircle(Color(0xFFE30A17), radius = h * 0.205f, center = Offset(w * 0.45f, h / 2f))
        drawCircle(Color.White, radius = h * 0.09f, center = Offset(w * 0.64f, h / 2f))
      }
      "FR" -> {
        drawRect(Color(0xFF002395), Offset.Zero, Size(w / 3f, h))
        drawRect(Color.White, Offset(w / 3f, 0f), Size(w / 3f, h))
        drawRect(Color(0xFFED2939), Offset(w * 2f / 3f, 0f), Size(w / 3f, h))
      }
      "AR" -> {
        drawRect(Color(0xFF74ACDF), Offset.Zero, Size(w, h))
        drawRect(Color.White, Offset(0f, h / 3f), Size(w, h / 3f))
        drawCircle(Color(0xFFF6B40E), radius = h * 0.12f, center = Offset(w / 2f, h / 2f))
      }
      "DE" -> {
        drawRect(Color.Black, Offset.Zero, Size(w, h / 3f))
        drawRect(Color(0xFFDD0000), Offset(0f, h / 3f), Size(w, h / 3f))
        drawRect(Color(0xFFFFCE00), Offset(0f, h * 2f / 3f), Size(w, h / 3f))
      }
      "SA" -> {
        drawRect(Color(0xFF006C35), Offset.Zero, Size(w, h))
        // Stylized script bands + saber line
        drawRoundRect(
          color = Color.White,
          topLeft = Offset(w * 0.22f, h * 0.34f),
          size = Size(w * 0.56f, h * 0.11f),
          cornerRadius = CornerRadius(2f, 2f)
        )
        drawLine(Color.White, Offset(w * 0.26f, h * 0.66f), Offset(w * 0.74f, h * 0.66f), strokeWidth = 2.6f)
        drawCircle(Color.White, radius = h * 0.045f, center = Offset(w * 0.71f, h * 0.66f))
      }
      else -> {
        drawRect(Color(0xFF15803D), Offset.Zero, Size(w, h))
        drawCircle(Color(0xFFFACC15), radius = h * 0.22f, center = Offset(w / 2f, h / 2f))
      }
    }
  }
}
