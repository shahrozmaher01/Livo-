package com.example.ui.screens.cp

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.components.LivoTopBar
import com.example.ui.components.UserAvatar
import com.example.ui.theme.*
import kotlinx.coroutines.launch

private val CpRoyalBgTop = Color(0xFF16052D)
private val CpRoyalBgMid = Color(0xFF240944)
private val CpRoyalBgBot = Color(0xFF120424)
private val CpRoyalCard = Color(0xFF250B47)
private val CpRoyalGold = Color(0xFFFDE047)
private val CpRoyalGoldBorder = Color(0xFFD4A036)
private val CpRoyalMuted = Color(0xFFC4B5FD)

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
  val cpLevelDesign by remember(activeCouple?.coupleLevel) {
    repository.cp.observeCpLevelDesign(activeCouple?.coupleLevel ?: 1)
  }.collectAsState(initial = null)
  val allCpHearts by repository.cp.observeAllCpHearts().collectAsState(initial = emptyList())
  val activeCpHeart = remember(allCpHearts, cpLevelDesign, activeCouple?.coupleLevel) {
    val lvl = (activeCouple?.coupleLevel ?: 1).coerceIn(1, CpCatalog.MAX_LEVEL)
    val hid = cpLevelDesign?.heartId.orEmpty()
    if (hid.isNotBlank()) allCpHearts.firstOrNull { it.heartId == hid }
    else allCpHearts.firstOrNull { h ->
      h.isEnabled && h.assignedLevelsCsv.split(",").any { it.trim().toIntOrNull() == lvl }
    }
  }
  val cpRequests by repository.coupleAndMentions.observeRequestsForUser(userId).collectAsState(initial = emptyList())
  val topCouples by repository.coupleAndMentions.observeTopCouples().collectAsState(initial = emptyList())
  val privacy by repository.coupleAndMentions.observePrivacy(userId).collectAsState(initial = CouplePrivacyEntity(userId = userId))

  // Keep outgoing accepted request coin settlement running automatically
  LaunchedEffect(cpRequests, userId) {
    cpRequests
      .filter { it.status == "ACCEPTED" && !it.coinSettled && it.senderId == userId }
      .forEach { pendingSettlement ->
        repository.coupleAndMentions.settleAcceptedOutgoingCoupleRequest(pendingSettlement)
      }
  }

  // Strictly 2 tabs: 0 = CP Lv.1–3, 1 = Top & Privacy (Bind Requests tab removed)
  var selectedTab by remember { mutableIntStateOf(0) }
  var confirmEndCouple by remember { mutableStateOf(false) }

  val totalCp = activeCouple?.couplePoints ?: cpProfile?.totalCpPoints ?: 0L
  val currentLevel = (activeCouple?.coupleLevel ?: cpProfile?.cpLevel ?: 1).coerceIn(1, CpCatalog.MAX_LEVEL)

  val sortedConfigs = remember(levelConfigs) {
    (1..CpCatalog.MAX_LEVEL).map { lv ->
      levelConfigs.firstOrNull { it.level == lv } ?: CpCatalog.styleFor(lv).let { s ->
        CpLevelConfigEntity(
          level = s.level,
          title = s.title,
          minCpThreshold = s.minThreshold,
          badgeColorHex = s.primaryHex,
          accentColorHex = s.secondaryHex,
          badgeEmoji = s.badgeEmoji,
          perksDescription = s.perksSummary
        )
      }
    }
  }

  Scaffold(
    topBar = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .background(CpRoyalBgTop)
          .statusBarsPadding()
      ) {
        LivoTopBar(
          title = "CP Couple Space",
          onBackClick = onBackClick,
          actions = {
            TextButton(onClick = onOpenCpRankings) {
              Text("Leaderboard", color = CpRoyalGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
          }
        )
        TabRow(
          selectedTabIndex = selectedTab,
          containerColor = CpRoyalBgMid,
          contentColor = CpRoyalGold,
          indicator = { tabPositions ->
            if (selectedTab in tabPositions.indices) {
              TabRowDefaults.SecondaryIndicator(
                color = CpRoyalGold,
                height = 3.dp,
                modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab])
              )
            }
          },
          divider = {
            HorizontalDivider(color = CpRoyalGoldBorder.copy(alpha = 0.45f), thickness = 1.dp)
          }
        ) {
          Tab(
            selected = selectedTab == 0,
            onClick = { selectedTab = 0 },
            text = {
              Text(
                text = "CP Lv.1–3",
                fontWeight = if (selectedTab == 0) FontWeight.ExtraBold else FontWeight.SemiBold,
                fontSize = 13.sp,
                color = if (selectedTab == 0) CpRoyalGold else CpRoyalMuted
              )
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("cp_tab_levels")
          )
          Tab(
            selected = selectedTab == 1,
            onClick = { selectedTab = 1 },
            text = {
              Text(
                text = "Top & Privacy",
                fontWeight = if (selectedTab == 1) FontWeight.ExtraBold else FontWeight.SemiBold,
                fontSize = 13.sp,
                color = if (selectedTab == 1) CpRoyalGold else CpRoyalMuted
              )
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("cp_tab_privacy")
          )
        }
      }
    },
    containerColor = CpRoyalBgBot
  ) { innerPadding ->
    when (selectedTab) {
      0 -> {
        CpIntimacyDescriptionContent(
          currentUser = currentUser,
          activeCouple = activeCouple,
          levelDesign = cpLevelDesign,
          activeCpHeart = activeCpHeart,
          totalCp = totalCp,
          currentLevel = currentLevel,
          levelConfigs = sortedConfigs,
          history = history,
          contentPadding = innerPadding,
          onUnbindCouple = if (activeCouple != null) { { confirmEndCouple = true } } else null
        )
      }

      else -> {
        // Unified Royal Purple & Gold Top & Privacy screen matching CP Lv.1–3
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(listOf(CpRoyalBgTop, CpRoyalBgMid, CpRoyalBgBot))
            )
            .padding(innerPadding)
        ) {
          LazyColumn(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
          ) {
            item(key = "cp_privacy_card") {
              Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = CpRoyalCard),
                border = BorderStroke(1.2.dp, CpRoyalGoldBorder.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth().testTag("cp_privacy_settings_card")
              ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(16.dp)) {
                  Text(
                    text = "CP & @Mention Privacy",
                    color = CpRoyalGold,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp
                  )
                  HorizontalDivider(color = CpRoyalGoldBorder.copy(alpha = 0.25f))

                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Text(
                      text = "Allow Incoming CP Requests",
                      color = Color.White,
                      fontSize = 13.sp,
                      fontWeight = FontWeight.Medium,
                      modifier = Modifier.weight(1f)
                    )
                    Switch(
                      checked = privacy.allowCpRequests,
                      colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF1A0533),
                        checkedTrackColor = CpRoyalGold,
                        uncheckedThumbColor = CpRoyalMuted,
                        uncheckedTrackColor = Color(0xFF3E186A)
                      ),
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
                    Text(
                      text = "Show Couple Publicly on Profile",
                      color = Color.White,
                      fontSize = 13.sp,
                      fontWeight = FontWeight.Medium,
                      modifier = Modifier.weight(1f)
                    )
                    Switch(
                      checked = privacy.showCpPublicly,
                      colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF1A0533),
                        checkedTrackColor = CpRoyalGold,
                        uncheckedThumbColor = CpRoyalMuted,
                        uncheckedTrackColor = Color(0xFF3E186A)
                      ),
                      onCheckedChange = { checked ->
                        scope.launch {
                          repository.coupleAndMentions.updatePrivacy(privacy.allowCpRequests, checked, privacy.allowMentionsFrom)
                        }
                      }
                    )
                  }

                  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                      text = "Who Can @Mention You",
                      color = CpRoyalMuted,
                      fontSize = 12.sp,
                      fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      listOf("EVERYONE", "FOLLOWERS", "NONE").forEach { opt ->
                        val selected = privacy.allowMentionsFrom == opt
                        FilterChip(
                          selected = selected,
                          onClick = {
                            scope.launch {
                              repository.coupleAndMentions.updatePrivacy(privacy.allowCpRequests, privacy.showCpPublicly, opt)
                            }
                          },
                          colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CpRoyalGold,
                            selectedLabelColor = Color(0xFF1A0533),
                            containerColor = Color(0xFF35135C),
                            labelColor = CpRoyalMuted
                          ),
                          border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = CpRoyalGoldBorder.copy(alpha = 0.5f),
                            selectedBorderColor = CpRoyalGold
                          ),
                          label = { Text(opt, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                          modifier = Modifier.heightIn(min = 48.dp)
                        )
                      }
                    }
                  }
                }
              }
            }

            item(key = "cp_top_header") {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
              ) {
                Text(
                  text = "Top Couples Leaderboard",
                  color = CpRoyalGold,
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 15.sp
                )
                TextButton(onClick = onOpenCpRankings) {
                  Text("View All", color = CpRoyalMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
              }
            }

            if (topCouples.isEmpty()) {
              item(key = "cp_top_empty") {
                Surface(
                  shape = RoundedCornerShape(16.dp),
                  color = CpRoyalCard.copy(alpha = 0.78f),
                  border = BorderStroke(0.9.dp, CpRoyalGoldBorder.copy(alpha = 0.35f)),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Text(
                    text = "No active couples ranked yet.",
                    color = CpRoyalMuted,
                    fontSize = 12.5.sp,
                    modifier = Modifier.padding(18.dp)
                  )
                }
              }
            } else {
              items(topCouples, key = { it.relationshipId }) { rel ->
                val safeLvl = rel.coupleLevel.coerceIn(1, CpCatalog.MAX_LEVEL)
                Surface(
                  shape = RoundedCornerShape(16.dp),
                  color = CpRoyalCard,
                  border = BorderStroke(1.dp, CpRoyalGoldBorder.copy(alpha = 0.55f)),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(12.dp)
                  ) {
                    Row(horizontalArrangement = Arrangement.spacedBy((-10).dp), verticalAlignment = Alignment.CenterVertically) {
                      UserAvatar(photoUrl = rel.partnerOneAvatar, size = 38.dp)
                      UserAvatar(photoUrl = rel.partnerTwoAvatar, size = 38.dp)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = "${rel.partnerOneName} & ${rel.partnerTwoName}",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                      Text(
                        text = "${rel.relationshipTitle} • Lv.$safeLvl ${CpCatalog.styleFor(safeLvl).title}",
                        color = CpRoyalMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                    }
                    Surface(
                      shape = RoundedCornerShape(999.dp),
                      color = Color(0xFF3E186A),
                      border = BorderStroke(0.8.dp, CpRoyalGold)
                    ) {
                      Text(
                        text = "💞 ${String.format("%,d", rel.couplePoints)}",
                        color = CpRoyalGold,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.5.sp,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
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
  }

  if (confirmEndCouple && activeCouple != null) {
    AlertDialog(
      onDismissRequest = { confirmEndCouple = false },
      containerColor = CpRoyalCard,
      title = { Text("Unbind CP Partner?", color = CpRoyalGold, fontWeight = FontWeight.Bold) },
      text = {
        Text(
          "Confirming unbind deactivates your active CP relationship and notifies your partner. All past relationship history stays safely saved.",
          color = Color.White.copy(alpha = 0.88f),
          fontSize = 13.sp
        )
      },
      confirmButton = {
        Button(
          onClick = {
            scope.launch {
              val res = repository.coupleAndMentions.endRelationship(activeCouple!!.relationshipId)
              confirmEndCouple = false
              Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = LivoRose),
          modifier = Modifier.heightIn(min = 48.dp)
        ) { Text("Confirm Unbind", color = Color.White, fontWeight = FontWeight.Bold) }
      },
      dismissButton = {
        TextButton(
          onClick = { confirmEndCouple = false },
          modifier = Modifier.heightIn(min = 48.dp)
        ) { Text("Cancel", color = CpRoyalMuted) }
      }
    )
  }
}
