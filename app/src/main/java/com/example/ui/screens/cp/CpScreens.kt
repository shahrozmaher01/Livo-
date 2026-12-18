package com.example.ui.screens.cp

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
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
import com.example.data.model.*
import com.example.data.repository.CoupleAndMentionEngine
import com.example.data.repository.LivoRepository
import com.example.ui.components.CpLevelBadge
import com.example.ui.components.FullCpRelationshipCard
import com.example.ui.components.LivoTopBar
import com.example.ui.components.UserAvatar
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
  val themeState = LocalLivoThemeState.current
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
    val lvl = activeCouple?.coupleLevel ?: 1
    val hid = cpLevelDesign?.heartId.orEmpty()
    if (hid.isNotBlank()) allCpHearts.firstOrNull { it.heartId == hid }
    else allCpHearts.firstOrNull { h ->
      h.isEnabled && h.assignedLevelsCsv.split(",").any { it.trim().toIntOrNull() == lvl }
    }
  }
  val cpRequests by repository.coupleAndMentions.observeRequestsForUser(userId).collectAsState(initial = emptyList())
  val topCouples by repository.coupleAndMentions.observeTopCouples().collectAsState(initial = emptyList())
  val privacy by repository.coupleAndMentions.observePrivacy(userId).collectAsState(initial = CouplePrivacyEntity(userId = userId))
  val coupleHistory by repository.coupleAndMentions
    .observeCoupleHistory(activeCouple?.relationshipId.orEmpty())
    .collectAsState(initial = emptyList())

  // Ensure any accepted outgoing CP request settles the 50,000 coins cleanly on sender device
  LaunchedEffect(cpRequests, userId) {
    cpRequests
      .filter { it.status == "ACCEPTED" && !it.coinSettled && it.senderId == userId }
      .forEach { pendingSettlement ->
        repository.coupleAndMentions.settleAcceptedOutgoingCoupleRequest(pendingSettlement)
      }
  }

  var selectedTab by remember { mutableStateOf(0) } // 0=Partner & Bind, 1=CP Lv.1-10, 2=Top & Privacy
  var confirmEndCouple by remember { mutableStateOf(false) }

  // Livo ID Search State (NO fake or preloaded candidate lists)
  var searchLivoIdInput by remember { mutableStateOf("") }
  var isSearchingPartner by remember { mutableStateOf(false) }
  var searchedUser by remember { mutableStateOf<UserEntity?>(null) }
  var hasSearched by remember { mutableStateOf(false) }
  var relationTitleInput by remember { mutableStateOf("Soulmate") }
  var isSendingBindRequest by remember { mutableStateOf(false) }

  val totalCp = cpProfile?.totalCpPoints ?: 0L
  val currentLevel = activeCouple?.coupleLevel ?: cpProfile?.cpLevel ?: 1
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
          title = "CP List & Couple Space",
          onBackClick = onBackClick,
          actions = {
            TextButton(onClick = onOpenCpRankings) {
              Text("Leaderboard", color = LivoCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
          }
        )
        TabRow(
          selectedTabIndex = selectedTab,
          containerColor = themeState.topBarContainerColor,
          contentColor = LivoRose
        ) {
          Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("CP Bind & Requests", fontSize = 11.5.sp) }, modifier = Modifier.testTag("cp_tab_partner"))
          Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("CP Lv.1–10", fontSize = 11.5.sp) }, modifier = Modifier.testTag("cp_tab_levels"))
          Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Top & Privacy", fontSize = 11.5.sp) }, modifier = Modifier.testTag("cp_tab_privacy"))
        }
      }
    },
    containerColor = themeState.screenContainerColor
  ) { innerPadding ->
    when (selectedTab) {
      0 -> {
        LazyColumn(
          contentPadding = PaddingValues(14.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
        ) {
          item {
            val rel = activeCouple
            if (rel != null) {
              val isP1 = rel.partnerOneId == userId
              val partnerName = if (isP1) rel.partnerTwoName else rel.partnerOneName
              val partnerAvatar = if (isP1) rel.partnerTwoAvatar else rel.partnerOneAvatar
              val partnerLivoId = if (isP1) rel.partnerTwoLivoId else rel.partnerOneLivoId
              val daysTogether = TimeUnit.MILLISECONDS.toDays((System.currentTimeMillis() - rel.anniversaryAt).coerceAtLeast(0L)) + 1
              FullCpRelationshipCard(
                relationship = rel,
                levelDesign = cpLevelDesign,
                customHeart = activeCpHeart
              )
              Spacer(modifier = Modifier.height(10.dp))
              Card(
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.2.dp, LivoRose),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF281224)),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(16.dp)) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    UserAvatar(photoUrl = partnerAvatar, size = 56.dp)
                    Column {
                      Text("💞 ${rel.relationshipTitle} Partner", color = LivoGoldLight, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                      Text(partnerName, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                      Text("Livo ID: $partnerLivoId • Day $daysTogether Together", color = Color(0xFFFDA4AF), fontSize = 12.sp)
                    }
                  }
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CpLevelBadge(cpLevel = rel.coupleLevel)
                    Text("${String.format("%,d", rel.couplePoints)} Shared Gift Points", color = LivoGold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                  }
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
              // Search by Exact Livo ID + 50,000 Coins CP Bind Card
              Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
                border = BorderStroke(1.dp, themeState.borderColor),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                  modifier = Modifier.padding(16.dp)
                ) {
                  Text(
                    text = "Search Partner by Livo ID",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                  )
                  Text(
                    text = "Binding a Couple costs ${String.format("%,d", CoupleAndMentionEngine.CP_BIND_COST_COINS)} Coins, charged only when accepted.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                  )

                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    OutlinedTextField(
                      value = searchLivoIdInput,
                      onValueChange = {
                        searchLivoIdInput = it.filter { c -> c.isDigit() }
                        hasSearched = false
                      },
                      label = { Text("Search Livo ID") },
                      placeholder = { Text("Enter Livo ID") },
                      singleLine = true,
                      modifier = Modifier
                        .weight(1f)
                        .testTag("cp_search_livo_id_input")
                    )
                    Button(
                      onClick = {
                        val idNum = searchLivoIdInput.toLongOrNull() ?: return@Button
                        isSearchingPartner = true
                        hasSearched = false
                        scope.launch {
                          searchedUser = repository.searchUserByLivoIdOnline(idNum)
                          isSearchingPartner = false
                          hasSearched = true
                        }
                      },
                      enabled = !isSearchingPartner && searchLivoIdInput.isNotBlank(),
                      colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
                      modifier = Modifier
                        .height(52.dp)
                        .testTag("cp_search_livo_id_button")
                    ) {
                      if (isSearchingPartner) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                      } else {
                        Icon(Icons.Default.Search, contentDescription = "Search", tint = Color.White)
                      }
                    }
                  }

                  if (hasSearched && searchedUser == null) {
                    Text(
                      text = "User not found.",
                      color = LivoRose,
                      fontWeight = FontWeight.SemiBold,
                      fontSize = 13.sp,
                      modifier = Modifier.testTag("cp_user_not_found")
                    )
                  }

                  if (searchedUser != null) {
                    val target = searchedUser!!
                    val countryInfo = LivoCountries.findByCode(target.countryCode)
                    val countryDisplay = when {
                      target.countryFlag.isNotBlank() && target.countryName.isNotBlank() -> "${target.countryFlag} ${target.countryName}"
                      countryInfo != null -> "${countryInfo.flag} ${countryInfo.name}"
                      else -> target.countryCode
                    }

                    Surface(
                      shape = RoundedCornerShape(14.dp),
                      color = themeState.elevatedCardColor,
                      border = BorderStroke(1.dp, LivoRose.copy(alpha = 0.5f)),
                      modifier = Modifier.fillMaxWidth()
                    ) {
                      Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(12.dp)
                      ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                          UserAvatar(photoUrl = target.avatarUrl, frameUrl = target.activeFrameUrl, equippedFrameId = target.equippedFrameId, size = 48.dp)
                          Column(modifier = Modifier.weight(1f)) {
                            Text(
                              text = target.nickname,
                              color = MaterialTheme.colorScheme.onSurface,
                              fontWeight = FontWeight.Bold,
                              fontSize = 14.sp
                            )
                            Text(
                              text = "Livo ID: ${target.livoId}" + if (countryDisplay.isNotBlank()) " • $countryDisplay" else "",
                              color = MaterialTheme.colorScheme.onSurfaceVariant,
                              fontSize = 11.5.sp
                            )
                          }
                        }

                        OutlinedTextField(
                          value = relationTitleInput,
                          onValueChange = { relationTitleInput = it },
                          label = { Text("Relationship Title") },
                          singleLine = true,
                          modifier = Modifier.fillMaxWidth()
                        )

                        Button(
                          onClick = {
                            isSendingBindRequest = true
                            scope.launch {
                              val res = repository.coupleAndMentions.sendCoupleRequest(
                                targetUserId = target.id,
                                relationshipTitle = relationTitleInput.trim().ifBlank { "Soulmate" }
                              )
                              isSendingBindRequest = false
                              Toast.makeText(
                                context,
                                res.fold({ it }, { it.message ?: "Failed" }),
                                Toast.LENGTH_LONG
                              ).show()
                            }
                          },
                          enabled = !isSendingBindRequest && target.id != userId,
                          colors = ButtonDefaults.buttonColors(containerColor = LivoRose),
                          modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("cp_bind_button")
                        ) {
                          if (isSendingBindRequest) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                          } else {
                            Text(
                              text = if (target.id == userId) "Cannot Bind Yourself" else "CP Bind (50,000 Coins)",
                              color = Color.White,
                              fontWeight = FontWeight.Bold,
                              fontSize = 13.sp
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

          item {
            Text(
              text = "Incoming & Outgoing CP Requests",
              color = MaterialTheme.colorScheme.onBackground,
              fontWeight = FontWeight.Bold,
              fontSize = 15.sp
            )
          }

          if (cpRequests.isEmpty()) {
            item {
              Text("No CP requests yet.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }
          } else {
            items(cpRequests, key = { it.requestId }) { req ->
              val isIncoming = req.receiverId == userId
              val peerName = if (isIncoming) req.senderName else req.receiverName
              val peerAvatar = if (isIncoming) req.senderAvatar else req.receiverAvatar
              val peerId = if (isIncoming) req.senderLivoId else req.receiverLivoId
              Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
                border = BorderStroke(0.8.dp, themeState.borderColor),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(12.dp)) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                      UserAvatar(photoUrl = peerAvatar, size = 40.dp)
                      Spacer(modifier = Modifier.width(10.dp))
                      Column {
                        Text(
                          text = if (isIncoming) "From $peerName" else "To $peerName",
                          color = MaterialTheme.colorScheme.onSurface,
                          fontWeight = FontWeight.Bold,
                          fontSize = 13.5.sp
                        )
                        Text(
                          text = "Livo ID: $peerId • ${req.relationshipTitle} • ${String.format("%,d", req.bindCostCoins)} Coins",
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                          fontSize = 11.sp
                        )
                      }
                    }
                    Text(
                      text = req.status,
                      color = if (req.status == "ACCEPTED") SpeakingGreen else LivoGold,
                      fontSize = 11.sp,
                      fontWeight = FontWeight.Bold
                    )
                  }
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
                        ) { Text("Cancel Request", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                      }
                    }
                  }
                }
              }
            }
          }

          if (coupleHistory.isNotEmpty()) {
            item {
              Text(
                text = "Couple Milestone History",
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
              )
            }
            items(coupleHistory, key = { it.id }) { h ->
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = themeState.cardColor,
                border = BorderStroke(0.6.dp, themeState.borderColor),
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                  modifier = Modifier.padding(10.dp)
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(h.details, color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("${h.eventType} • ${dateFmt.format(Date(h.timestamp))}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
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
                    Text("${String.format("%,d", totalCp)} CP Points", color = LivoGoldLight, fontWeight = FontWeight.Bold, fontSize = 14.sp)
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
            Text("CP Level 1–10 Progression", color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold, fontSize = 15.sp)
          }
          items(sortedConfigs, key = { it.level }) { cfg ->
            val unlocked = currentLevel >= cfg.level
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
              border = BorderStroke(if (unlocked) 1.2.dp else 0.6.dp, if (unlocked) Color(cfg.badgeColorHex) else themeState.borderColor),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                Text(cfg.badgeEmoji, fontSize = 22.sp)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text("Lv.${cfg.level} • ${cfg.title}", color = if (cfg.level == 10) LivoGold else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                  Text("Threshold: ${String.format("%,d", cfg.minCpThreshold)} CP", color = LivoCyan, fontSize = 11.sp)
                  Text(cfg.perksDescription, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                }
              }
            }
          }

          if (history.isNotEmpty()) {
            item {
              Text("CP History", color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            items(history, key = { it.id }) { entry ->
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = themeState.cardColor,
                border = BorderStroke(0.6.dp, themeState.borderColor),
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                  modifier = Modifier.padding(10.dp)
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text("${entry.giftName} from ${entry.senderName}", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    Text("${entry.sourceType} • ${dateFmt.format(Date(entry.timestamp))}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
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

      else -> {
        LazyColumn(
          contentPadding = PaddingValues(14.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.fillMaxSize().padding(innerPadding)
        ) {
          item {
            Card(
              shape = RoundedCornerShape(16.dp),
              colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
              border = BorderStroke(0.8.dp, themeState.borderColor),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                Text("CP & @Mention Privacy", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Text("Allow Incoming CP Requests", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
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
                  Text("Show Couple Publicly on Profile", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                  Switch(
                    checked = privacy.showCpPublicly,
                    onCheckedChange = { checked ->
                      scope.launch {
                        repository.coupleAndMentions.updatePrivacy(privacy.allowCpRequests, checked, privacy.allowMentionsFrom)
                      }
                    }
                  )
                }
                Text("Who Can @Mention You:", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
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
            Text("Top Couples Leaderboard", color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold, fontSize = 15.sp)
          }
          if (topCouples.isEmpty()) {
            item {
              Text("No active couples ranked yet.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }
          } else {
            items(topCouples, key = { it.relationshipId }) { rel ->
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = themeState.cardColor,
                border = BorderStroke(0.8.dp, themeState.borderColor),
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                  modifier = Modifier.padding(12.dp)
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text("${rel.partnerOneName} & ${rel.partnerTwoName}", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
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
      containerColor = themeState.elevatedCardColor,
      title = { Text("End CP Relationship?", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
      text = { Text("Ending this relationship preserves history but unbinds both partners.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp) },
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
        TextButton(onClick = { confirmEndCouple = false }) { Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant) }
      }
    )
  }
}
