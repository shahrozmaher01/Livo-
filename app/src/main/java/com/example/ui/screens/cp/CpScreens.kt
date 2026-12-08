package com.example.ui.screens.cp

import android.widget.Toast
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CouplePrivacyEntity
import com.example.data.model.CpCatalog
import com.example.data.model.CpLevelConfigEntity
import com.example.data.repository.LivoRepository
import com.example.ui.components.CpLevelBadge
import com.example.ui.components.LivoTopBar
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

@Composable
fun CpOverviewAndHistoryScreen(
  repository: LivoRepository,
  onBackClick: () -> Unit,
  onOpenCpRankings: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val userId = currentUser?.id ?: ""
  val cpProfile by repository.cp.observeCpProfile(userId).collectAsState(initial = null)
  val levelConfigs by repository.cp.observeCpLevelConfigs().collectAsState(initial = emptyList())
  val history by repository.cp.observeCpHistory(userId).collectAsState(initial = emptyList())

  val activeCouple by repository.coupleAndMentions.observeActiveCoupleForUser(userId).collectAsState(initial = null)
  val cpRequests by repository.coupleAndMentions.observeRequestsForUser(userId).collectAsState(initial = emptyList())
  val topCouples by repository.coupleAndMentions.observeTopCouples().collectAsState(initial = emptyList())
  val privacy by repository.coupleAndMentions.observePrivacy(userId).collectAsState(initial = CouplePrivacyEntity(userId = userId))
  val coupleHistory by repository.coupleAndMentions
    .observeCoupleHistory(activeCouple?.relationshipId.orEmpty())
    .collectAsState(initial = emptyList())

  var selectedTab by remember { mutableStateOf(0) } // 0=Partner & Requests, 1=Charm Power Lv.1-10, 2=Top Couples & Privacy
  var confirmEndCouple by remember { mutableStateOf(false) }

  val totalCp = cpProfile?.totalCpPoints ?: 0L
  val currentLevel = cpProfile?.cpLevel ?: 1
  val style = CpCatalog.styleFor(currentLevel)

  val sortedConfigs = if (levelConfigs.isNotEmpty()) levelConfigs.sortedBy { it.level } else {
    CpCatalog.tiers.map {
      CpLevelConfigEntity(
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
          title = "CP Space & Charm Power",
          onBackClick = onBackClick,
          actions = {
            TextButton(onClick = onOpenCpRankings) {
              Text("Leaderboard", color = LivoCyanLight, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
          }
        )
        TabRow(
          selectedTabIndex = selectedTab,
          containerColor = DarkBackground,
          contentColor = LivoRose
        ) {
          Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Partner & Requests", fontSize = 11.5.sp) }, modifier = Modifier.testTag("cp_tab_partner"))
          Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("CP Lv.1–10", fontSize = 11.5.sp) }, modifier = Modifier.testTag("cp_tab_levels"))
          Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Top & Privacy", fontSize = 11.5.sp) }, modifier = Modifier.testTag("cp_tab_privacy"))
        }
      }
    },
    containerColor = DarkBackground
  ) { innerPadding ->
    when (selectedTab) {
      0 -> {
        LazyColumn(
          contentPadding = PaddingValues(14.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.fillMaxSize().padding(innerPadding)
        ) {
          item {
            val rel = activeCouple
            if (rel != null) {
              val isP1 = rel.partnerOneId == userId
              val partnerName = if (isP1) rel.partnerTwoName else rel.partnerOneName
              val partnerLivoId = if (isP1) rel.partnerTwoLivoId else rel.partnerOneLivoId
              val daysTogether = TimeUnit.MILLISECONDS.toDays((System.currentTimeMillis() - rel.anniversaryAt).coerceAtLeast(0L)) + 1
              Card(
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.2.dp, LivoRose),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF281224)),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(16.dp)) {
                  Text("💞 ${rel.relationshipTitle} Partner", color = LivoGoldLight, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                  Text(partnerName, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                  Text("Partner Livo ID: $partnerLivoId • Day $daysTogether Together", color = Color(0xFFFDA4AF), fontSize = 12.sp)
                  Text("Couple Lv.${rel.coupleLevel} • ${String.format("%,d", rel.couplePoints)} Shared Gift Points", color = LivoGold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                  Spacer(modifier = Modifier.height(4.dp))
                  OutlinedButton(
                    onClick = { confirmEndCouple = true },
                    border = BorderStroke(1.dp, LivoRose),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = LivoRose),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                  ) {
                    Text("End CP Relationship", fontWeight = FontWeight.Bold)
                  }
                }
              }
            } else {
              Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSurfaceCard),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(18.dp)) {
                  Text("💍", fontSize = 32.sp)
                  Spacer(modifier = Modifier.height(6.dp))
                  Text("No Active CP Partner", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                  Text("Tap any user's profile in rooms or rankings and choose Send CP to send a request.", color = TextSecondary, fontSize = 12.sp)
                }
              }
            }
          }

          item {
            Text("Incoming & Sent CP Requests", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
          }

          if (cpRequests.isEmpty()) {
            item {
              Text("No CP requests yet.", color = TextTertiary, fontSize = 12.sp)
            }
          } else {
            items(cpRequests, key = { it.requestId }) { req ->
              val isIncoming = req.receiverId == userId
              val peerName = if (isIncoming) req.senderName else req.receiverName
              val peerId = if (isIncoming) req.senderLivoId else req.receiverLivoId
              Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSurfaceCard),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(12.dp)) {
                  Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(
                      text = if (isIncoming) "From $peerName ($peerId)" else "To $peerName ($peerId)",
                      color = TextPrimary,
                      fontWeight = FontWeight.Bold,
                      fontSize = 13.5.sp
                    )
                    Text(req.status, color = if (req.status == "ACCEPTED") SpeakingGreen else LivoGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                  }
                  Text("Title: ${req.relationshipTitle}" + if (req.message.isNotBlank()) " • \"${req.message}\"" else "", color = TextSecondary, fontSize = 12.sp)
                  if (req.status == "PENDING") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                      if (isIncoming) {
                        Button(
                          onClick = {
                            scope.launch {
                              val res = repository.coupleAndMentions.respondToCoupleRequest(req.requestId, accept = true)
                              Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                            }
                          },
                          colors = ButtonDefaults.buttonColors(containerColor = SpeakingGreen),
                          modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                        ) { Text("Accept", color = Color.Black, fontWeight = FontWeight.Bold) }
                        OutlinedButton(
                          onClick = {
                            scope.launch {
                              val res = repository.coupleAndMentions.respondToCoupleRequest(req.requestId, accept = false)
                              Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                            }
                          },
                          modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                        ) { Text("Reject", color = LivoRose) }
                      } else {
                        OutlinedButton(
                          onClick = {
                            scope.launch {
                              val res = repository.coupleAndMentions.respondToCoupleRequest(req.requestId, accept = false)
                              Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                            }
                          },
                          modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                        ) { Text("Cancel Request", color = TextSecondary) }
                      }
                    }
                  }
                }
              }
            }
          }

          if (coupleHistory.isNotEmpty()) {
            item {
              Text("Couple Milestone History", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            items(coupleHistory, key = { it.id }) { h ->
              Surface(shape = RoundedCornerShape(12.dp), color = DarkSurfaceCard, modifier = Modifier.fillMaxWidth()) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                  modifier = Modifier.padding(10.dp)
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(h.details, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("${h.eventType} • ${dateFmt.format(Date(h.timestamp))}", color = TextTertiary, fontSize = 10.sp)
                  }
                  if (h.pointsAdded > 0) {
                    Text("+${h.pointsAdded} pts", color = LivoRose, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                  }
                }
              }
            }
          }
        }
      }

      1 -> {
        LazyColumn(
          contentPadding = PaddingValues(14.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.fillMaxSize().padding(innerPadding)
        ) {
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
                    Text("${style.title} (Lv.$currentLevel / 10)", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                    Text("${String.format("%,d", totalCp)} Charm Power", color = LivoGoldLight, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                  }
                  Text(style.badgeEmoji, fontSize = 38.sp)
                }
                Spacer(modifier = Modifier.height(12.dp))
                LinearProgressIndicator(
                  progress = { progress },
                  color = LivoGold,
                  trackColor = Color.White.copy(alpha = 0.2f),
                  modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = if (nextConfig != null) {
                    "${String.format("%,d", (nextConfig.minCpThreshold - totalCp).coerceAtLeast(0L))} CP needed for Lv.${nextConfig.level} (${nextConfig.title})"
                  } else {
                    "Maximum CP Level 10 Reached!"
                  },
                  color = Color.White.copy(alpha = 0.9f),
                  fontSize = 11.sp
                )
              }
            }
          }

          item {
            Text("CP Level 1–10 Progression", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
          }
          items(sortedConfigs, key = { it.level }) { cfg ->
            val unlocked = currentLevel >= cfg.level
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = if (cfg.level == 10) Color(0xFF1F1733) else DarkSurfaceCard),
              border = if (unlocked) BorderStroke(1.dp, Color(cfg.badgeColorHex)) else null,
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                Text(cfg.badgeEmoji, fontSize = 22.sp)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text("Lv.${cfg.level} • ${cfg.title}", color = if (cfg.level == 10) LivoGold else TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                  Text("Threshold: ${String.format("%,d", cfg.minCpThreshold)} CP", color = LivoCyanLight, fontSize = 11.sp)
                  Text(cfg.perksDescription, color = TextSecondary, fontSize = 10.sp)
                }
              }
            }
          }

          item {
            Text("Verified CP History", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
          }
          items(history, key = { it.id }) { entry ->
            Surface(shape = RoundedCornerShape(12.dp), color = DarkSurfaceCard, modifier = Modifier.fillMaxWidth()) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.padding(10.dp)
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("${entry.giftName} from ${entry.senderName}", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                  Text("${entry.sourceType} • ${dateFmt.format(Date(entry.timestamp))}", color = TextTertiary, fontSize = 10.sp)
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

      else -> {
        LazyColumn(
          contentPadding = PaddingValues(14.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.fillMaxSize().padding(innerPadding)
        ) {
          item {
            Card(
              shape = RoundedCornerShape(16.dp),
              colors = CardDefaults.cardColors(containerColor = DarkSurfaceCard),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                Text("CP & @Mention Privacy", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Text("Allow Incoming CP Requests", color = TextSecondary, fontSize = 13.sp)
                  Switch(
                    checked = privacy.allowCpRequests,
                    onCheckedChange = { checked ->
                      scope.launch {
                        repository.coupleAndMentions.updatePrivacy(checked, privacy.showCpPublicly, privacy.allowMentionsFrom)
                      }
                    }
                  )
                }
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Text("Show Couple Publicly on Profile", color = TextSecondary, fontSize = 13.sp)
                  Switch(
                    checked = privacy.showCpPublicly,
                    onCheckedChange = { checked ->
                      scope.launch {
                        repository.coupleAndMentions.updatePrivacy(privacy.allowCpRequests, checked, privacy.allowMentionsFrom)
                      }
                    }
                  )
                }
                Text("Who Can @Mention You:", color = TextSecondary, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  listOf("EVERYONE", "FOLLOWERS", "NONE").forEach { opt ->
                    FilterChip(
                      selected = privacy.allowMentionsFrom == opt,
                      onClick = {
                        scope.launch {
                          repository.coupleAndMentions.updatePrivacy(privacy.allowCpRequests, privacy.showCpPublicly, opt)
                        }
                      },
                      label = { Text(opt, fontSize = 11.sp) }
                    )
                  }
                }
              }
            }
          }

          item {
            Text("Top Couples Leaderboard", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
          }
          if (topCouples.isEmpty()) {
            item {
              Text("No active couples ranked yet.", color = TextTertiary, fontSize = 12.sp)
            }
          } else {
            items(topCouples, key = { it.relationshipId }) { rel ->
              Surface(shape = RoundedCornerShape(14.dp), color = DarkSurfaceCard, modifier = Modifier.fillMaxWidth()) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                  modifier = Modifier.padding(12.dp)
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text("${rel.partnerOneName} & ${rel.partnerTwoName}", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                    Text("${rel.relationshipTitle} • Couple Lv.${rel.coupleLevel}", color = LivoRose, fontSize = 11.sp)
                  }
                  Text("💞 ${String.format("%,d", rel.couplePoints)}", color = LivoGold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
              }
            }
          }
        }
      }
    }
  }

  if (confirmEndCouple && activeCouple != null) {
    AlertDialog(
      onDismissRequest = { confirmEndCouple = false },
      containerColor = DarkSurfaceElevated,
      title = { Text("End CP Relationship?", color = TextPrimary, fontWeight = FontWeight.Bold) },
      text = { Text("Ending this relationship preserves history but unbinds both partners.", color = TextSecondary, fontSize = 13.sp) },
      confirmButton = {
        Button(
          onClick = {
            scope.launch {
              val res = repository.coupleAndMentions.endRelationship(activeCouple!!.relationshipId)
              confirmEndCouple = false
              Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = LivoRose)
        ) { Text("End Relationship", color = Color.White) }
      },
      dismissButton = {
        TextButton(onClick = { confirmEndCouple = false }) { Text("Cancel", color = TextSecondary) }
      }
    )
  }
}
