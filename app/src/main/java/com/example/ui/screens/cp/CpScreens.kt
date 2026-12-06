package com.example.ui.screens.cp

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CpCatalog
import com.example.data.repository.LivoRepository
import com.example.ui.components.CpLevelBadge
import com.example.ui.components.LivoTopBar
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun CpOverviewAndHistoryScreen(
  repository: LivoRepository,
  onBackClick: () -> Unit,
  onOpenCpRankings: () -> Unit
) {
  val currentUser by repository.currentUser.collectAsState()
  val userId = currentUser?.id ?: ""
  val cpProfile by repository.cp.observeCpProfile(userId).collectAsState(initial = null)
  val levelConfigs by repository.cp.observeCpLevelConfigs().collectAsState(initial = emptyList())
  val history by repository.cp.observeCpHistory(userId).collectAsState(initial = emptyList())

  val totalCp = cpProfile?.totalCpPoints ?: 0L
  val currentLevel = cpProfile?.cpLevel ?: 1
  val style = CpCatalog.styleFor(currentLevel)

  val sortedConfigs = if (levelConfigs.isNotEmpty()) levelConfigs.sortedBy { it.level } else {
    CpCatalog.tiers.map {
      com.example.data.model.CpLevelConfigEntity(
        level = it.level,
        title = it.title,
        minCpThreshold = it.minThreshold,
        badgeColorHex = it.primaryHex,
        accentColorHex = it.secondaryHex,
        badgeEmoji = it.badgeEmoji,
        perksDescription = it.perksSummary
      )
    }
  }

  val nextConfig = sortedConfigs.firstOrNull { it.level == currentLevel + 1 }
  val currentMin = sortedConfigs.firstOrNull { it.level == currentLevel }?.minCpThreshold ?: 0L
  val progress = if (nextConfig != null && nextConfig.minCpThreshold > currentMin) {
    ((totalCp - currentMin).toFloat() / (nextConfig.minCpThreshold - currentMin).toFloat()).coerceIn(0f, 1f)
  } else {
    1f
  }
  val dateFmt = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()) }

  Scaffold(
    topBar = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
      ) {
        LivoTopBar(
          title = "CP Level & History",
          onBackClick = onBackClick,
          actions = {
            TextButton(onClick = onOpenCpRankings) {
              Text("Leaderboard", color = LivoCyanLight, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
          }
        )
      }
    },
    containerColor = DarkBackground
  ) { innerPadding ->
    LazyColumn(
      contentPadding = PaddingValues(14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
    ) {
      // Hero CP Progress Card
      item {
        Card(
          shape = RoundedCornerShape(20.dp),
          border = BorderStroke(1.2.dp, Color(style.primaryHex)),
          colors = CardDefaults.cardColors(containerColor = Color.Transparent),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier
              .background(Brush.linearGradient(listOf(Color(style.secondaryHex), Color(style.primaryHex), Color(0xFF0F172A))))
              .padding(16.dp)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth()
            ) {
              Column {
                CpLevelBadge(cpLevel = currentLevel)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = "${style.title} (Lv.$currentLevel / 10)",
                  color = Color.White,
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 17.sp
                )
                Text(
                  text = "${String.format("%,d", totalCp)} Charm Power",
                  color = LivoGoldLight,
                  fontWeight = FontWeight.Bold,
                  fontSize = 14.sp
                )
              }
              Text(style.badgeEmoji, fontSize = 38.sp)
            }

            Spacer(modifier = Modifier.height(12.dp))
            LinearProgressIndicator(
              progress = { progress },
              color = LivoGold,
              trackColor = Color.White.copy(alpha = 0.2f),
              modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = if (nextConfig != null) {
                "${String.format("%,d", (nextConfig.minCpThreshold - totalCp).coerceAtLeast(0L))} CP needed for Lv.${nextConfig.level} (${nextConfig.title})"
              } else {
                "Maximum CP Level 10 Reached! Supreme CP Monarch perks unlocked."
              },
              color = Color.White.copy(alpha = 0.9f),
              fontSize = 11.sp
            )

            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color.Black.copy(alpha = 0.25f),
                modifier = Modifier.weight(1f)
              ) {
                Column(modifier = Modifier.padding(8.dp)) {
                  Text("Gifts Received", color = TextTertiary, fontSize = 10.sp)
                  Text(String.format("%,d", cpProfile?.giftCpPoints ?: 0L), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
              }
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color.Black.copy(alpha = 0.25f),
                modifier = Modifier.weight(1f)
              ) {
                Column(modifier = Modifier.padding(8.dp)) {
                  Text("Lucky Gifts", color = TextTertiary, fontSize = 10.sp)
                  Text(String.format("%,d", cpProfile?.luckyGiftCpPoints ?: 0L), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
              }
            }
          }
        }
      }

      // Level 1 - 10 Progression Matrix
      item {
        Text("CP Level 1–10 Progression", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
      }
      items(sortedConfigs, key = { it.level }) { cfg ->
        val unlocked = currentLevel >= cfg.level
        val isLv10 = cfg.level == 10
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(
            containerColor = if (isLv10) Color(0xFF1F1733) else DarkSurfaceCard
          ),
          border = if (unlocked) BorderStroke(1.dp, Color(cfg.badgeColorHex)) else null,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp)
          ) {
            Text(cfg.badgeEmoji, fontSize = 22.sp)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                  text = "Lv.${cfg.level} • ${cfg.title}",
                  color = if (isLv10) LivoGold else TextPrimary,
                  fontWeight = FontWeight.Bold,
                  fontSize = 13.sp
                )
                if (unlocked) {
                  Spacer(modifier = Modifier.width(6.dp))
                  Surface(shape = RoundedCornerShape(6.dp), color = SpeakingGreen.copy(alpha = 0.2f)) {
                    Text(
                      text = "UNLOCKED",
                      color = SpeakingGreen,
                      fontSize = 9.sp,
                      fontWeight = FontWeight.ExtraBold,
                      modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                  }
                }
              }
              Text(
                text = "Threshold: ${String.format("%,d", cfg.minCpThreshold)} CP",
                color = LivoCyanLight,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
              )
              Text(cfg.perksDescription, color = TextSecondary, fontSize = 10.sp)
            }
          }
        }
      }

      // CP Source History
      item {
        Spacer(modifier = Modifier.height(4.dp))
        Text("Verified CP History", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
      }
      if (history.isEmpty()) {
        item {
          Surface(shape = RoundedCornerShape(14.dp), color = DarkSurfaceCard, modifier = Modifier.fillMaxWidth()) {
            Text(
              text = "Receive verified gifts in Voice Rooms or Profile to start earning Charm Power!",
              color = TextSecondary,
              fontSize = 12.sp,
              modifier = Modifier.padding(14.dp)
            )
          }
        }
      } else {
        items(history, key = { it.id }) { entry ->
          Surface(shape = RoundedCornerShape(12.dp), color = DarkSurfaceCard, modifier = Modifier.fillMaxWidth()) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.padding(10.dp)
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "${entry.giftName} from ${entry.senderName}",
                  color = TextPrimary,
                  fontWeight = FontWeight.SemiBold,
                  fontSize = 12.sp
                )
                Text(
                  text = "${entry.sourceType} • ${dateFmt.format(Date(entry.timestamp))}" +
                    if (entry.levelAfter > entry.levelBefore) " • Lv.${entry.levelBefore}→Lv.${entry.levelAfter}" else "",
                  color = TextTertiary,
                  fontSize = 10.sp
                )
              }
              Text(
                text = "${if (entry.cpEarned >= 0) "+" else ""}${String.format("%,d", entry.cpEarned)} CP",
                color = if (entry.cpEarned >= 0) SpeakingGreen else LivoRose,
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
