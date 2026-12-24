package com.example.ui.screens.arcade

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.arcade.LivoGameBettingChips

/**
 * Shared real-wallet balance badge displayed inside all 8 LIVO games.
 * Reads strictly from the authenticated user's real `CoinWalletEntity`.
 */
@Composable
fun RealWalletBalancePill(
  balance: Long,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(999.dp),
    color = Color(0xE6140D04),
    border = BorderStroke(1.dp, ArcadePalette.GoldBright.copy(alpha = 0.85f)),
    modifier = modifier.testTag("game_real_wallet_balance")
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
      Icon(
        imageVector = Icons.Default.AccountBalanceWallet,
        contentDescription = "Real Wallet Balance",
        tint = ArcadePalette.GoldBright,
        modifier = Modifier.size(14.dp)
      )
      Text(
        text = "${LivoGameBettingChips.formatFull(balance)} Coins",
        color = ArcadePalette.GoldBright,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 11.5.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

/**
 * Luxury dark-gold chip selector supporting the 5 exact coin denominations:
 * 10K, 50K, 100K, 500K, 1M.
 */
@Composable
fun CoinChipSelectorBar(
  selectedChip: Long,
  onSelectChip: (Long) -> Unit,
  modifier: Modifier = Modifier
) {
  Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = modifier.fillMaxWidth()) {
    Text(
      text = "SELECT COIN CHIP",
      color = ArcadePalette.GoldBright,
      fontSize = 10.sp,
      fontWeight = FontWeight.Bold,
      letterSpacing = 0.9.sp
    )
    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.fillMaxWidth()
    ) {
      items(LivoGameBettingChips.AMOUNTS, key = { it }) { amount ->
        val isSelected = selectedChip == amount
        val chipBrush = when (amount) {
          10_000L -> Brush.verticalGradient(listOf(Color(0xFF0E7490), Color(0xFF164E63)))
          50_000L -> Brush.verticalGradient(listOf(Color(0xFF047857), Color(0xFF064E3B)))
          100_000L -> Brush.verticalGradient(listOf(Color(0xFF7C3AED), Color(0xFF4C1D95)))
          500_000L -> Brush.verticalGradient(listOf(Color(0xFFB91C1C), Color(0xFF7F1D1D)))
          else -> Brush.verticalGradient(listOf(Color(0xFFF59E0B), Color(0xFF92400E)))
        }
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(width = 62.dp, height = 46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(chipBrush)
            .clickable { onSelectChip(amount) }
            .testTag("chip_${LivoGameBettingChips.formatShort(amount)}")
        ) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color.Transparent,
            border = BorderStroke(
              width = if (isSelected) 2.2.dp else 1.dp,
              color = if (isSelected) Color(0xFFFFF3B0) else Color.White.copy(alpha = 0.35f)
            ),
            modifier = Modifier.fillMaxSize()
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.Center,
              modifier = Modifier.padding(horizontal = 4.dp)
            ) {
              Box(
                modifier = Modifier
                  .size(7.dp)
                  .clip(CircleShape)
                  .background(if (isSelected) Color(0xFFFFF3B0) else Color.White.copy(alpha = 0.6f))
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = LivoGameBettingChips.formatShort(amount),
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 12.sp
              )
            }
          }
        }
      }
    }
  }
}

/**
 * Displays active multi-bet slip, total stake, CLEAR button, and explicit BET confirmation CTA.
 * Enforces real-balance guard visually & functionally.
 */
@Composable
fun BetSlipAndConfirmBar(
  bets: Map<String, Long>,
  labelResolver: (String) -> String,
  walletBalance: Long,
  isConfirmed: Boolean,
  isSubmitting: Boolean,
  enabled: Boolean,
  errorText: String? = null,
  onRemoveBet: (String) -> Unit,
  onClearBets: () -> Unit,
  onConfirmBet: () -> Unit,
  modifier: Modifier = Modifier
) {
  val totalStake = bets.values.sum()
  val hasEnoughBalance = walletBalance >= totalStake
  Column(
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = modifier.fillMaxWidth()
  ) {
    if (bets.isNotEmpty()) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xCC0D1322),
        border = BorderStroke(0.9.dp, ArcadePalette.Gold.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              text = if (isConfirmed) "CONFIRMED BETS (${bets.size})" else "PENDING SLIP (${bets.size})",
              color = if (isConfirmed) ArcadePalette.OnlineGreen else ArcadePalette.GoldBright,
              fontSize = 10.5.sp,
              fontWeight = FontWeight.ExtraBold
            )
            Text(
              text = "Total: ${LivoGameBettingChips.formatFull(totalStake)} Coins",
              color = if (hasEnoughBalance) Color.White else ArcadePalette.DangerRed,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold
            )
          }
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(bets.entries.toList(), key = { it.key }) { (pos, amt) ->
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xFF1F2937),
                border = BorderStroke(0.8.dp, ArcadePalette.Gold.copy(alpha = 0.6f))
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.padding(start = 10.dp, end = if (!isConfirmed) 4.dp else 10.dp, top = 4.dp, bottom = 4.dp)
                ) {
                  Text(
                    text = "${labelResolver(pos)} • ${LivoGameBettingChips.formatShort(amt)}",
                    color = ArcadePalette.GoldBright,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold
                  )
                  if (!isConfirmed && enabled) {
                    IconButton(
                      onClick = { onRemoveBet(pos) },
                      modifier = Modifier.minimumInteractiveComponentSize().size(28.dp)
                    ) {
                      Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = "Remove bet",
                        tint = ArcadePalette.DangerRed,
                        modifier = Modifier.size(14.dp)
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

    AnimatedVisibility(visible = !errorText.isNullOrBlank(), enter = fadeIn(), exit = fadeOut()) {
      Text(
        text = errorText.orEmpty(),
        color = Color(0xFFFF8080),
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(horizontal = 4.dp)
      )
    }

    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxWidth()
    ) {
      if (!isConfirmed && bets.isNotEmpty()) {
        OutlinedButton(
          onClick = onClearBets,
          enabled = enabled && !isSubmitting,
          border = BorderStroke(1.dp, ArcadePalette.DangerRed.copy(alpha = 0.7f)),
          modifier = Modifier.heightIn(min = 48.dp).testTag("game_clear_bets_button")
        ) {
          Text("CLEAR", color = ArcadePalette.DangerRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
      }
      Button(
        onClick = onConfirmBet,
        enabled = enabled && !isConfirmed && !isSubmitting && bets.isNotEmpty() && hasEnoughBalance,
        colors = ButtonDefaults.buttonColors(
          containerColor = if (isConfirmed) Color(0xFF059669) else ArcadePalette.GoldBright,
          disabledContainerColor = Color(0xFF334155)
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 50.dp)
          .testTag("game_confirm_bet_button")
      ) {
        Icon(
          imageVector = Icons.Default.MonetizationOn,
          contentDescription = null,
          tint = if (isConfirmed) Color.White else Color.Black,
          modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = when {
            isSubmitting -> "CONFIRMING..."
            isConfirmed -> "BET LOCKED (${LivoGameBettingChips.formatShort(totalStake)})"
            bets.isEmpty() -> "SELECT POSITION & BET"
            !hasEnoughBalance -> "INSUFFICIENT BALANCE"
            else -> "BET ${LivoGameBettingChips.formatShort(totalStake)} COINS"
          },
          color = if (isConfirmed) Color.White else Color.Black,
          fontWeight = FontWeight.Black,
          fontSize = 13.sp,
          letterSpacing = 0.5.sp
        )
      }
    }
  }
}

/**
 * Reusable clear WIN / LOSE outcome banner shown inside every game round result.
 */
@Composable
fun GameOutcomeBanner(
  isWin: Boolean,
  title: String,
  subtitle: String,
  amountText: String,
  modifier: Modifier = Modifier
) {
  val bg = if (isWin) Color(0xE6052E1E) else Color(0xE62E0A10)
  val border = if (isWin) Color(0xFF34D399) else Color(0xFFF87171)
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = bg,
    border = BorderStroke(1.5.dp, border),
    modifier = modifier.fillMaxWidth()
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(title, color = border, fontWeight = FontWeight.Black, fontSize = 14.sp)
        Text(subtitle, color = Color.White.copy(alpha = 0.9f), fontSize = 11.5.sp)
      }
      Text(
        text = amountText,
        color = if (isWin) ArcadePalette.GoldBright else Color(0xFFFFA5A5),
        fontWeight = FontWeight.Black,
        fontSize = 14.sp
      )
    }
  }
}
