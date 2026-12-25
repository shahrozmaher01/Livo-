package com.example.ui.screens.admin

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.CpRankingRepository
import com.example.data.repository.LivoRepository
import com.example.ui.screens.enterprise.EnterpriseColors
import com.example.ui.screens.enterprise.enterpriseTextFieldColors
import kotlinx.coroutines.launch

@Composable
fun OfficialCpRankingAdminView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentActor by repository.currentUser.collectAsState()
  val saved by repository.cpRanking.settings.collectAsState()
  val history by repository.cpRanking.rewardHistory.collectAsState()
  val couples by repository.coupleAndMentions.observeTopCouples().collectAsState(initial = emptyList())
  val allUsers by repository.observeAllUsers().collectAsState(initial = emptyList())
  val allGiftTxs by repository.observeAllGiftTransactions().collectAsState(initial = emptyList())

  var draft by remember(saved) { mutableStateOf(saved) }
  var scorePerCoinStr by remember(saved) { mutableStateOf(saved.scorePerCoin.toString()) }
  var minScoreStr by remember(saved) { mutableStateOf(saved.minEligibleScore.toString()) }
  var resetHourStr by remember(saved) { mutableStateOf(saved.resetUtcHour.toString()) }

  val yesterdayPairs = remember(couples, allUsers, allGiftTxs, saved) {
    CpRankingRepository.computePairedRankings(
      couples = couples,
      giftTransactions = allGiftTxs,
      usersById = allUsers.associateBy { it.id },
      settings = saved,
      isYesterday = true
    )
  }

  LazyColumn(
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier.fillMaxSize().testTag("cp_ranking_admin_view")
  ) {
    item {
      Text("CP Couple Ranking Management", color = Color(0xFFF9A8D4), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
      Text("Manage YESTERDAY/TODAY/REWARDS tabs, scoring rules, dual-partner rewards, and royal pink/gold assets.", color = EnterpriseColors.TextMuted, fontSize = 11.5.sp)
    }

    // 1. Visibility Toggles
    item {
      Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(0.8.dp, Color(0x66F472B6)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp)) {
          Text("1. Tabs & Policy", color = Color(0xFFFDE047), fontWeight = FontWeight.Bold, fontSize = 13.sp)
          CpRankingAdminSwitchRow("Enable CP Ranking", draft.cpRankingEnabled) { draft = draft.copy(cpRankingEnabled = it) }
          CpRankingAdminSwitchRow("Show YESTERDAY Tab", draft.yesterdayTabEnabled) { draft = draft.copy(yesterdayTabEnabled = it) }
          CpRankingAdminSwitchRow("Show TODAY Tab", draft.todayTabEnabled) { draft = draft.copy(todayTabEnabled = it) }
          CpRankingAdminSwitchRow("Show REWARDS Tab", draft.rewardsTabEnabled) { draft = draft.copy(rewardsTabEnabled = it) }
          CpRankingAdminSwitchRow("Include Ended Couples in Ranking", draft.includeEndedCouples) { draft = draft.copy(includeEndedCouples = it) }
        }
      }
    }

    // 2. Calculation & Reset
    item {
      Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("2. Scoring & Reset Schedule", color = EnterpriseColors.Sky, fontWeight = FontWeight.Bold, fontSize = 13.sp)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = scorePerCoinStr,
              onValueChange = {
                scorePerCoinStr = it.filter { c -> c.isDigit() || c == '.' }
                draft = draft.copy(scorePerCoin = scorePerCoinStr.toDoubleOrNull() ?: 1.0)
              },
              label = { Text("Score / Coin") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = minScoreStr,
              onValueChange = {
                minScoreStr = it.filter(Char::isDigit)
                draft = draft.copy(minEligibleScore = (minScoreStr.toLongOrNull() ?: 1L).coerceAtLeast(1L))
              },
              label = { Text("Min Score") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = resetHourStr,
              onValueChange = {
                resetHourStr = it.filter(Char::isDigit)
                draft = draft.copy(resetUtcHour = (resetHourStr.toIntOrNull() ?: 0).coerceIn(0, 23))
              },
              label = { Text("Reset UTC Hr") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
          }
        }
      }
    }

    // 3. Daily Rewards (Credited to BOTH partners)
    item {
      Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("3. Daily Rewards (Per Partner)", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
          CpRewardEditFields("TOP 1", draft.top1CoinsEach, draft.top1DiamondsEach, draft.top1FrameName) { c, d, f ->
            draft = draft.copy(top1CoinsEach = c, top1DiamondsEach = d, top1FrameName = f)
          }
          CpRewardEditFields("TOP 2", draft.top2CoinsEach, draft.top2DiamondsEach, draft.top2FrameName) { c, d, f ->
            draft = draft.copy(top2CoinsEach = c, top2DiamondsEach = d, top2FrameName = f)
          }
          CpRewardEditFields("TOP 3", draft.top3CoinsEach, draft.top3DiamondsEach, draft.top3FrameName) { c, d, f ->
            draft = draft.copy(top3CoinsEach = c, top3DiamondsEach = d, top3FrameName = f)
          }
          CpRewardEditFields("TOP 4–10", draft.topOtherCoinsEach, draft.topOtherDiamondsEach, draft.topOtherFrameName) { c, d, f ->
            draft = draft.copy(topOtherCoinsEach = c, topOtherDiamondsEach = d, topOtherFrameName = f)
          }
        }
      }
    }

    // 4. Visual Asset URLs
    item {
      Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("4. Couple Frames & Royal Theme Assets", color = Color(0xFFF9A8D4), fontWeight = FontWeight.Bold, fontSize = 13.sp)
          OutlinedTextField(value = draft.top1FrameUrl, onValueChange = { draft = draft.copy(top1FrameUrl = it) }, label = { Text("TOP 1 Couple Frame URL") }, colors = enterpriseTextFieldColors(), singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = draft.top2FrameUrl, onValueChange = { draft = draft.copy(top2FrameUrl = it) }, label = { Text("TOP 2 Couple Frame URL") }, colors = enterpriseTextFieldColors(), singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = draft.top3FrameUrl, onValueChange = { draft = draft.copy(top3FrameUrl = it) }, label = { Text("TOP 3 Couple Frame URL") }, colors = enterpriseTextFieldColors(), singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = draft.backgroundUrl, onValueChange = { draft = draft.copy(backgroundUrl = it) }, label = { Text("Royal Background URL") }, colors = enterpriseTextFieldColors(), singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = draft.heartAnimationUrl, onValueChange = { draft = draft.copy(heartAnimationUrl = it) }, label = { Text("Heart Animation URL") }, colors = enterpriseTextFieldColors(), singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = draft.coupleCardBgUrl, onValueChange = { draft = draft.copy(coupleCardBgUrl = it) }, label = { Text("Couple Card Background URL") }, colors = enterpriseTextFieldColors(), singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = draft.rewardIconUrl, onValueChange = { draft = draft.copy(rewardIconUrl = it) }, label = { Text("Reward Icon URL") }, colors = enterpriseTextFieldColors(), singleLine = true, modifier = Modifier.fillMaxWidth())

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
              onClick = {
                scope.launch {
                  val res = repository.cpRanking.saveSettings(currentActor, draft)
                  Toast.makeText(context, res.fold({ "CP Ranking settings saved!" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                }
              },
              colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("cp_ranking_save_btn")
            ) {
              Text("Save Settings", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
            }
            Button(
              onClick = {
                val pKey = CpRankingRepository.periodKeyFor(true, saved.resetUtcHour)
                scope.launch {
                  val res = repository.distributeYesterdayCpRewards(yesterdayPairs, pKey)
                  Toast.makeText(context, res.fold({ "Paid $it couple(s) for $pKey" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                }
              },
              colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEC4899), contentColor = Color.White),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("cp_ranking_payout_btn")
            ) {
              Text("Pay Yesterday (${yesterdayPairs.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
          }
        }
      }
    }

    // 5. Reward History
    item {
      Text("Reward Payout History (${history.size})", color = Color(0xFFFDE047), fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
    if (history.isEmpty()) {
      item { Text("No payouts logged yet.", color = EnterpriseColors.TextMuted, fontSize = 12.sp) }
    } else {
      items(history.take(20), key = { it.payoutKey }) { entry ->
        Surface(shape = RoundedCornerShape(10.dp), color = EnterpriseColors.SurfaceCard, modifier = Modifier.fillMaxWidth()) {
          Column(modifier = Modifier.padding(10.dp)) {
            Text("TOP #${entry.rank} • ${entry.partner1Name} & ${entry.partner2Name} (${entry.periodKey})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Text("Each: ${String.format("%,d", entry.coinsEach)} Coins, ${String.format("%,d", entry.diamondsEach)} Diamonds • By ${entry.distributedBy}", color = EnterpriseColors.GoldBright, fontSize = 10.5.sp)
          }
        }
      }
    }
  }
}

@Composable
private fun CpRewardEditFields(
  label: String,
  coins: Long,
  diamonds: Long,
  frameName: String,
  onChange: (Long, Long, String) -> Unit
) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(label, color = Color(0xFFF9A8D4), fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      OutlinedTextField(
        value = coins.toString(),
        onValueChange = { onChange(it.filter(Char::isDigit).toLongOrNull() ?: 0L, diamonds, frameName) },
        label = { Text("Coins") },
        colors = enterpriseTextFieldColors(),
        singleLine = true,
        modifier = Modifier.weight(1f)
      )
      OutlinedTextField(
        value = diamonds.toString(),
        onValueChange = { onChange(coins, it.filter(Char::isDigit).toLongOrNull() ?: 0L, frameName) },
        label = { Text("Diamonds") },
        colors = enterpriseTextFieldColors(),
        singleLine = true,
        modifier = Modifier.weight(1f)
      )
    }
    OutlinedTextField(
      value = frameName,
      onValueChange = { onChange(coins, diamonds, it) },
      label = { Text("$label Frame / Badge Reward") },
      colors = enterpriseTextFieldColors(),
      singleLine = true,
      modifier = Modifier.fillMaxWidth()
    )
  }
}

@Composable
private fun CpRankingAdminSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp)
  ) {
    Text(label, color = EnterpriseColors.TextMain, fontSize = 12.sp, modifier = Modifier.weight(1f))
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
