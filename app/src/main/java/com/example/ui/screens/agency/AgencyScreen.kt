package com.example.ui.screens.agency

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.AgencyRoomItem
import com.example.data.repository.LivoRepository
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AgencyScreen(
  repository: LivoRepository,
  targetAgencyId: String? = null,
  onBackClick: () -> Unit,
  onOpenRoom: (String) -> Unit = {},
  onOpenUserProfile: (UserEntity) -> Unit = {}
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val themeState = LocalLivoThemeState.current
  val currentUser by repository.currentUser.collectAsState()
  val userId = currentUser?.id.orEmpty()

  val agencies by repository.observeAgencies().collectAsState(initial = emptyList())
  val allUsers by repository.observeAllUsers().collectAsState(initial = emptyList())
  val allRooms by remember { repository.database.roomDao().observeAllRooms() }.collectAsState(initial = emptyList())
  val allUserVips by repository.vip.observeAllUserVips().collectAsState(initial = emptyList())
  val levelConfigs by repository.agencyLevels.levelConfigs.collectAsState()
  val progressMap by repository.agencyLevels.progressMap.collectAsState()
  val expTransactions by repository.agencyLevels.expTransactions.collectAsState()
  val levelHistory by repository.agencyLevels.levelHistory.collectAsState()

  var myMembership by remember(userId) { mutableStateOf<AgencyMemberEntity?>(null) }

  LaunchedEffect(userId) {
    if (userId.isNotBlank()) {
      repository.agencyLevels.bindAndStartSync(userId)
    }
  }

  LaunchedEffect(userId, agencies) {
    if (userId.isNotBlank()) {
      myMembership = repository.getUserAgencyMembership(userId)
    }
  }

  val ownAgency = remember(agencies, myMembership, userId) {
    agencies.firstOrNull {
      it.ownerId == userId || it.id == myMembership?.agencyId
    }
  }
  val myAgency = remember(agencies, ownAgency, targetAgencyId) {
    if (!targetAgencyId.isNullOrBlank()) {
      agencies.firstOrNull { it.id == targetAgencyId } ?: ownAgency
    } else {
      ownAgency
    }
  }
  val isAgencyOwner = myAgency != null && myAgency.ownerId == userId
  val isMemberOfDisplayedAgency = myAgency != null && (
    myAgency.ownerId == userId || myMembership?.agencyId == myAgency.id
  )

  val myAgencyMembers by remember(myAgency?.id) {
    if (myAgency != null) {
      repository.enterprise.observeAgencyMembers(myAgency.id)
    } else {
      kotlinx.coroutines.flow.flowOf(emptyList())
    }
  }.collectAsState(initial = emptyList())

  val agencyOwnerUser = remember(myAgency?.ownerId, allUsers) {
    myAgency?.ownerId?.let { oid -> allUsers.firstOrNull { it.id == oid } }
  }
  val ownerVipLevel = remember(agencyOwnerUser?.id, allUserVips) {
    val oid = agencyOwnerUser?.id ?: return@remember 0
    val now = System.currentTimeMillis()
    allUserVips.firstOrNull { it.userId == oid && it.status == "ACTIVE" && it.expiresAt > now }?.vipLevel ?: 0
  }

  val agencyRooms = remember(myAgency, myAgencyMembers, allRooms, allUsers) {
    if (myAgency == null) emptyList()
    else repository.agencyLevels.buildSortedAgencyRooms(myAgency, myAgencyMembers, allRooms, allUsers)
  }

  val myAgencyProgress = remember(myAgency?.id, progressMap) {
    myAgency?.id?.let { progressMap[it] ?: repository.agencyLevels.getProgressForAgency(it) }
  }
  val currentLvCfg = remember(myAgencyProgress?.currentLevel, levelConfigs) {
    repository.agencyLevels.currentLevelConfig(myAgencyProgress?.currentLevel ?: 1, levelConfigs)
  }
  val nextLvCfg = remember(myAgencyProgress?.currentLevel, levelConfigs) {
    repository.agencyLevels.nextLevelConfig(myAgencyProgress?.currentLevel ?: 1, levelConfigs)
  }

  var showJoinAgencyDialog by remember { mutableStateOf(false) }
  var showCreateAgencyDialog by remember { mutableStateOf(false) }
  var showAddHostDialog by remember { mutableStateOf(false) }
  var showEditAgencyDialog by remember { mutableStateOf(false) }
  var showLeaveAgencyConfirm by remember { mutableStateOf(false) }
  var showMyDataDialog by remember { mutableStateOf(false) }

  Scaffold(
    topBar = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
      ) {
        LivoTopBar(
          title = if (myAgency != null && !isMemberOfDisplayedAgency) myAgency.name else "My Agency",
          onBackClick = onBackClick,
          actions = {
            if (myAgency == null) {
              TextButton(
                onClick = { showCreateAgencyDialog = true },
                modifier = Modifier.heightIn(min = 48.dp).testTag("agency_top_create_button")
              ) {
                Icon(Icons.Default.AddBusiness, contentDescription = "Create Agency", tint = LivoGold, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Create", color = LivoGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              }
            }
            LivoBrandLogo(size = 30.dp, showGlow = false)
            Spacer(modifier = Modifier.width(12.dp))
          }
        )
      }
    },
    bottomBar = {
      if (myAgency != null) {
        Surface(
          color = Color(0xEE140829),
          border = BorderStroke(1.dp, LivoGold.copy(alpha = 0.28f)),
          modifier = Modifier.fillMaxWidth().navigationBarsPadding()
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 6.dp)
          ) {
            OutlinedButton(
              onClick = onBackClick,
              border = BorderStroke(1.dp, Color(0xFFC4B5FD).copy(alpha = 0.55f)),
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("agency_bottom_exit_button")
            ) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color(0xFFE9D5FF), modifier = Modifier.size(15.dp))
              Spacer(modifier = Modifier.width(5.dp))
              Text("Exit", color = Color(0xFFE9D5FF), fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
            }
            Button(
              onClick = { showMyDataDialog = true },
              colors = ButtonDefaults.buttonColors(containerColor = LivoGold),
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("agency_bottom_my_data_button")
            ) {
              Icon(Icons.Default.Analytics, contentDescription = null, tint = Color.Black, modifier = Modifier.size(15.dp))
              Spacer(modifier = Modifier.width(5.dp))
              Text("My Data", color = Color.Black, fontWeight = FontWeight.ExtraBold, fontSize = 11.5.sp)
            }
          }
        }
      }
    },
    containerColor = themeState.screenContainerColor
  ) { innerPadding ->
    LazyColumn(
      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
    ) {
      // Top Actions Banner when user is not yet in any agency
      if (myAgency == null) {
        item {
          Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = themeState.elevatedCardColor),
            border = BorderStroke(0.9.dp, LivoGold.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.padding(11.dp)
            ) {
              Text(
                text = "Create or Join an Official MILO Agency",
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp
              )
              Text(
                text = "Register your own verified agency with a unique name, DP, Country, and valid BD ID, or join an existing agency with its invite code.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                lineHeight = 14.5.sp
              )
              Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                Button(
                  onClick = { showCreateAgencyDialog = true },
                  colors = ButtonDefaults.buttonColors(containerColor = LivoGold),
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("agency_create_button")
                ) {
                  Icon(Icons.Default.AddBusiness, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Create Agency", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                OutlinedButton(
                  onClick = { showJoinAgencyDialog = true },
                  border = BorderStroke(1.dp, LivoCyan),
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("agency_join_button")
                ) {
                  Icon(Icons.Default.GroupAdd, contentDescription = null, tint = LivoCyan, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Join by Code", color = LivoCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
              }
            }
          }
        }
      } else {
        // 1. Premium Agency Profile & Agency Level Hero Card
        val currentExp = myAgencyProgress?.currentExp ?: 0L
        val currentLv = myAgencyProgress?.currentLevel ?: 1
        val prevThreshold = currentLvCfg.requiredExp
        val nextThreshold = nextLvCfg?.requiredExp ?: currentExp.coerceAtLeast(prevThreshold.coerceAtLeast(1L))
        val span = (nextThreshold - prevThreshold).coerceAtLeast(1L)
        val expProgress = if (nextLvCfg == null) 1f else ((currentExp - prevThreshold).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        val totalMembersCount = myAgencyMembers.size.coerceAtLeast(myAgency.totalMembers).coerceAtLeast(1)

        item {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(15.dp))
              .background(
                Brush.verticalGradient(
                  listOf(Color(0xFF43167D), Color(0xFF230A49), Color(0xFF130529))
                )
              )
              .border(BorderStroke(1.1.dp, LivoGold.copy(alpha = 0.65f)), RoundedCornerShape(15.dp))
              .testTag("my_agency_card")
          ) {
            Column(
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.padding(10.dp)
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF2D105A))
                    .border(1.4.dp, LivoGold.copy(alpha = 0.8f), RoundedCornerShape(12.dp))
                ) {
                  val agencyLogoSrc = myAgency.logoBase64.ifBlank { myAgency.logoUrl }
                  if (agencyLogoSrc.isNotBlank()) {
                    LivoMediaImage(
                      model = agencyLogoSrc,
                      contentDescription = myAgency.name,
                      contentScale = ContentScale.Crop,
                      modifier = Modifier.fillMaxSize()
                    )
                  } else {
                    Icon(Icons.Default.Groups, contentDescription = myAgency.name, tint = LivoGold, modifier = Modifier.size(24.dp))
                  }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                      text = myAgency.name,
                      color = Color.White,
                      fontWeight = FontWeight.ExtraBold,
                      fontSize = 14.5.sp,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f, fill = false)
                    )
                    if (myAgency.countryFlag.isNotBlank()) {
                      Spacer(modifier = Modifier.width(4.dp))
                      Text(myAgency.countryFlag, fontSize = 13.sp)
                    }
                  }
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                  ) {
                    Surface(
                      shape = RoundedCornerShape(999.dp),
                      color = Color(0x33FFD54F),
                      border = BorderStroke(0.7.dp, LivoGold.copy(alpha = 0.6f))
                    ) {
                      Text(
                        text = "Code: ${myAgency.agencyCode}",
                        color = Color(0xFFFFE082),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                      )
                    }
                  }
                  Text(
                    text = "Members: $totalMembersCount" +
                      (myAgency.countryName.takeIf { it.isNotBlank() }?.let { " • $it" } ?: "") +
                      (myAgency.bdId?.takeIf { it.isNotBlank() }?.let { " • BD: $it" } ?: ""),
                    color = Color(0xFFD6C7F7),
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }
                IconButton(
                  onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Agency Code", myAgency.agencyCode))
                    Toast.makeText(context, "Agency Code copied: ${myAgency.agencyCode}", Toast.LENGTH_SHORT).show()
                  }
                ) {
                  Icon(Icons.Default.ContentCopy, contentDescription = "Copy Agency Code", tint = LivoGold, modifier = Modifier.size(18.dp))
                }
              }

              if (myAgency.description.isNotBlank()) {
                Text(
                  text = myAgency.description,
                  color = Color(0xFFE9D5FF),
                  fontSize = 10.5.sp,
                  lineHeight = 14.sp,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis
                )
              }

              // Compact Agency Level & EXP Progress Card
              Surface(
                shape = RoundedCornerShape(11.dp),
                color = Color(0x9916072E),
                border = BorderStroke(0.8.dp, LivoGold.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth().testTag("agency_level_card")
              ) {
                Column(
                  verticalArrangement = Arrangement.spacedBy(5.dp),
                  modifier = Modifier.padding(8.dp)
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                          .size(26.dp)
                          .clip(CircleShape)
                          .background(Brush.radialGradient(listOf(Color(0xFFFFD54F), Color(0xFF92400E))))
                      ) {
                        Text(currentLvCfg.badgeIcon, fontSize = 13.sp)
                      }
                      Column {
                        Text(
                          text = "Agency Level: Lv.$currentLv",
                          color = Color(0xFFFFE082),
                          fontWeight = FontWeight.ExtraBold,
                          fontSize = 11.5.sp
                        )
                        Text(
                          text = currentLvCfg.name + if (currentLvCfg.benefits.isNotBlank()) " • ${currentLvCfg.benefits}" else "",
                          color = Color(0xFFD6C7F7),
                          fontSize = 9.5.sp,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis
                        )
                      }
                    }
                    Surface(shape = RoundedCornerShape(7.dp), color = Color(0x3338BDF8)) {
                      Text(
                        text = if (nextLvCfg != null) "Next: Lv.${nextLvCfg.level}" else "MAX",
                        color = LivoCyanLight,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.5.sp,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                      )
                    }
                  }

                  LinearProgressIndicator(
                    progress = { expProgress },
                    color = LivoGold,
                    trackColor = Color(0x44FFFFFF),
                    modifier = Modifier
                      .fillMaxWidth()
                      .height(6.dp)
                      .clip(RoundedCornerShape(999.dp))
                  )

                  Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Text(
                      text = "EXP: ${String.format("%,d", currentExp)} / ${if (nextLvCfg != null) String.format("%,d", nextLvCfg.requiredExp) else "MAX"}",
                      color = Color.White,
                      fontWeight = FontWeight.Bold,
                      fontSize = 10.sp
                    )
                    Text(
                      text = "💎 ${String.format("%,d", myAgency.totalMonthlyDiamonds)}",
                      color = LivoCyanLight,
                      fontWeight = FontWeight.Bold,
                      fontSize = 10.sp
                    )
                  }
                }
              }

              if (isAgencyOwner) {
                Row(
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Button(
                    onClick = { showAddHostDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = LivoCyan),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                  ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Invite Host", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                  }
                  OutlinedButton(
                    onClick = { showEditAgencyDialog = true },
                    border = BorderStroke(1.dp, LivoGold),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("agency_edit_button")
                  ) {
                    Icon(Icons.Default.Edit, contentDescription = null, tint = LivoGold, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Edit Agency", color = LivoGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                  }
                }
              } else if (isMemberOfDisplayedAgency) {
                OutlinedButton(
                  onClick = { showLeaveAgencyConfirm = true },
                  border = BorderStroke(1.dp, LivoRose),
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("agency_leave_button")
                ) {
                  Icon(Icons.Default.ExitToApp, contentDescription = null, tint = LivoRose, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Leave Agency", color = LivoRose, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
              } else {
                Button(
                  onClick = {
                    coroutineScope.launch {
                      val res = repository.joinAgency(myAgency.agencyCode)
                      res.onSuccess {
                        myMembership = repository.getUserAgencyMembership(userId)
                        Toast.makeText(context, "Joined ${myAgency.name}!", Toast.LENGTH_SHORT).show()
                      }.onFailure { err ->
                        Toast.makeText(context, err.message ?: "Unable to join agency", Toast.LENGTH_LONG).show()
                      }
                    }
                  },
                  colors = ButtonDefaults.buttonColors(containerColor = LivoCyan),
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("agency_join_target_button")
                ) {
                  Icon(Icons.Default.GroupAdd, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Join Agency", color = Color.Black, fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp)
                }
              }
            }
          }
        }

        // Commission & Auto-Payout Rules Card
        item {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            border = BorderStroke(0.9.dp, LivoGold.copy(alpha = 0.45f)),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("agency_commission_rules_card")
          ) {
            Column(
              verticalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.padding(12.dp)
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                Icon(
                  imageVector = Icons.Default.MonetizationOn,
                  contentDescription = null,
                  tint = LivoGold,
                  modifier = Modifier.size(16.dp)
                )
                Text(
                  text = "Agency & Room Payout Rules",
                  color = LivoGold,
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 12.5.sp
                )
              }
              Text(
                text = "10% Diamonds: Instantly sent to the Agency Owner whenever a joined member receives a gift.",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 11.sp,
                lineHeight = 15.sp
              )
              Text(
                text = "2% Daily Coins (12:00 AM): Auto-sent every 24h after midnight from room sending (Official Profit).",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 11.sp,
                lineHeight = 15.sp
              )
              Text(
                text = "1% Weekly Coins (Saturday 12:00 AM): Auto-sent to the Room Owner from weekly room sending.",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 11.sp,
                lineHeight = 15.sp
              )
            }
          }
        }

        // 2. Compact Agency Leader Card
        item {
          Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
              text = "Agency Leader",
              color = MaterialTheme.colorScheme.onBackground,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 12.5.sp
            )
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(containerColor = Color(0xFF1F0C3E)),
              border = BorderStroke(0.9.dp, LivoGold.copy(alpha = 0.65f)),
              modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = agencyOwnerUser != null) {
                  agencyOwnerUser?.let(onOpenUserProfile)
                }
                .testTag("agency_leader_card")
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                modifier = Modifier.fillMaxWidth().padding(9.dp)
              ) {
                UserAvatar(
                  photoUrl = agencyOwnerUser?.avatarUrl.orEmpty(),
                  size = 38.dp
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                      text = agencyOwnerUser?.nickname?.ifBlank { myAgency.ownerName } ?: myAgency.ownerName,
                      color = Color.White,
                      fontWeight = FontWeight.ExtraBold,
                      fontSize = 13.sp,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f, fill = false)
                    )
                    val flag = agencyOwnerUser?.countryFlag.orEmpty().ifBlank { myAgency.countryFlag }
                    if (flag.isNotBlank()) {
                      Text(flag, fontSize = 12.sp)
                    }
                  }
                  AnimatedUserIdBanner(
                    userId = agencyOwnerUser?.id ?: myAgency.ownerId,
                    fallbackNumericId = agencyOwnerUser?.livoId,
                    bannerWidth = 112.dp,
                    minFontSizeSp = 5.5f,
                    maxFontSizeSp = 12f,
                    testTagValue = "agency_leader_id_banner"
                  )
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                  ) {
                    Surface(
                      shape = RoundedCornerShape(6.dp),
                      color = Color(0x33FFD54F),
                      border = BorderStroke(0.7.dp, LivoGold.copy(alpha = 0.7f))
                    ) {
                      Text(
                        text = "Leader",
                        color = Color(0xFFFFE082),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                      )
                    }
                    Surface(shape = RoundedCornerShape(6.dp), color = Color(0x3338BDF8)) {
                      Text(
                        text = "Lv.${agencyOwnerUser?.level ?: 1}",
                        color = LivoCyanLight,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                      )
                    }
                    if (ownerVipLevel > 0) {
                      Surface(shape = RoundedCornerShape(6.dp), color = Color(0x44A855F7)) {
                        Text(
                          text = "VIP $ownerVipLevel",
                          color = Color(0xFFE9D5FF),
                          fontSize = 9.sp,
                          fontWeight = FontWeight.Bold,
                          modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                      }
                    }
                  }
                }
                Icon(
                  Icons.AutoMirrored.Filled.KeyboardArrowRight,
                  contentDescription = "Open Agency Leader Profile",
                  tint = LivoGold,
                  modifier = Modifier.size(18.dp)
                )
              }
            }
          }
        }

        // 3. Agency Rooms (Owner room ALWAYS pinned #1; others descending by live count)
        item {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              text = "Agency Rooms (${agencyRooms.size})",
              color = MaterialTheme.colorScheme.onBackground,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 12.5.sp
            )
            Text(
              text = "Owner pinned #1",
              color = LivoGold,
              fontSize = 10.sp,
              fontWeight = FontWeight.SemiBold
            )
          }
        }

        if (agencyRooms.isEmpty()) {
          item {
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
              border = BorderStroke(0.8.dp, themeState.borderColor),
              modifier = Modifier.fillMaxWidth()
            ) {
              Text(
                text = "No agency host rooms created yet. Rooms belonging to your Agency Leader and hosts appear here automatically.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                modifier = Modifier.padding(14.dp)
              )
            }
          }
        } else {
          items(agencyRooms, key = { "agency_room_${it.room.id}" }) { item ->
            AgencyRoomRowCard(
              item = item,
              onClick = { onOpenRoom(item.room.id) }
            )
          }
        }

        // 4. Compact Agency Hosts & Members
        if (myAgencyMembers.isNotEmpty()) {
          item {
            Text(
              text = "Hosts & Members (${myAgencyMembers.size})",
              color = MaterialTheme.colorScheme.onBackground,
              fontWeight = FontWeight.Bold,
              fontSize = 12.5.sp
            )
          }
          items(myAgencyMembers, key = { "${it.agencyId}:${it.userId}" }) { member ->
            val memberUser = allUsers.firstOrNull { it.id == member.userId }
            Card(
              shape = RoundedCornerShape(11.dp),
              colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
              border = BorderStroke(0.7.dp, themeState.borderColor),
              modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = memberUser != null) { memberUser?.let(onOpenUserProfile) }
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 9.dp, vertical = 7.dp)
              ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                  AvatarWithFrame(avatarUrl = member.userAvatar, frameId = null, size = 32.dp)
                  Spacer(modifier = Modifier.width(8.dp))
                  Column {
                    Text(
                      text = member.userName,
                      color = MaterialTheme.colorScheme.onSurface,
                      fontWeight = FontWeight.Bold,
                      fontSize = 12.sp
                    )
                    Text(
                      text = "ID: ${member.userLivoId} • ${member.roleInAgency}",
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      fontSize = 10.sp
                    )
                  }
                }
                if (isAgencyOwner && member.userId != myAgency.ownerId) {
                  TextButton(
                    onClick = {
                      coroutineScope.launch {
                        val res = repository.enterprise.removeHostFromAgency(
                          agencyId = myAgency.id,
                          hostUserId = member.userId,
                          reason = "Removed by agency owner"
                        )
                        Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                      }
                    }
                  ) {
                    Text("Remove", color = LivoRose, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                  }
                }
              }
            }
          }
        }
      }

      // Directory of Registered Agencies
      item {
        Text(
          text = "Verified Agencies (${agencies.size})",
          color = MaterialTheme.colorScheme.onBackground,
          fontWeight = FontWeight.Bold,
          fontSize = 12.5.sp
        )
      }

      if (agencies.isEmpty()) {
        item {
          EmptyStateView(
            icon = Icons.Default.Groups,
            title = "No registered agencies yet",
            description = "Create the first verified MILO agency using a valid BD ID."
          )
        }
      } else {
        items(agencies, key = { it.id }) { agency ->
          AgencyCard(agency = agency)
        }
      }
    }
  }

  // My Data Modal (Agency EXP, Level History & Stats)
  if (showMyDataDialog && myAgency != null) {
    val myExpHistory = remember(expTransactions, myAgency.id) {
      expTransactions.filter { it.agencyId == myAgency.id }.take(20)
    }
    val myLevelUpHistory = remember(levelHistory, myAgency.id) {
      levelHistory.filter { it.agencyId == myAgency.id }.take(10)
    }
    val fmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }
    AlertDialog(
      onDismissRequest = { showMyDataDialog = false },
      containerColor = Color(0xFF1A0933),
      title = {
        Text("${myAgency.name} — My Data", color = Color(0xFFFFE082), fontWeight = FontWeight.ExtraBold)
      },
      text = {
        Column(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(rememberScrollState())
        ) {
          Text(
            "Agency Code: ${myAgency.agencyCode}  •  Level: Lv.${myAgencyProgress?.currentLevel ?: 1}",
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
          )
          Text(
            "Total EXP: ${String.format("%,d", myAgencyProgress?.currentExp ?: 0L)}  •  Monthly Diamonds: ${String.format("%,d", myAgency.totalMonthlyDiamonds)}",
            color = LivoCyanLight,
            fontSize = 12.sp
          )
          Text(
            "Members: ${myAgencyMembers.size.coerceAtLeast(myAgency.totalMembers)}  •  Rooms: ${agencyRooms.size}",
            color = Color(0xFFD6C7F7),
            fontSize = 12.sp
          )
          HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
          Text("Level-Up History", color = LivoGold, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
          if (myLevelUpHistory.isEmpty()) {
            Text("No level-up events recorded yet.", color = Color(0xFF9CA3AF), fontSize = 11.5.sp)
          } else {
            myLevelUpHistory.forEach { entry ->
              Text(
                "• Lv.${entry.fromLevel} → Lv.${entry.toLevel} (${String.format("%,d", entry.totalExpAtUpgrade)} EXP) • ${fmt.format(Date(entry.timestamp))}",
                color = Color.White,
                fontSize = 11.sp
              )
            }
          }
          HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
          Text("Recent EXP Activity", color = LivoGold, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
          if (myExpHistory.isEmpty()) {
            Text("Verified gift EXP records will appear here automatically.", color = Color(0xFF9CA3AF), fontSize = 11.5.sp)
          } else {
            myExpHistory.forEach { tx ->
              Text(
                "• ${if (tx.expDelta >= 0) "+" else ""}${String.format("%,d", tx.expDelta)} EXP (${tx.source}) — ${tx.note}",
                color = Color(0xFFE9D5FF),
                fontSize = 11.sp
              )
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = { showMyDataDialog = false },
          colors = ButtonDefaults.buttonColors(containerColor = LivoGold),
          modifier = Modifier.heightIn(min = 48.dp)
        ) {
          Text("Close", color = Color.Black, fontWeight = FontWeight.Bold)
        }
      }
    )
  }

  // Create Agency Dialog (Unique Name, Cropped Uploaded DP, Description, Mandatory Verified BD ID, Mandatory Country)
  if (showCreateAgencyDialog) {
    CreateUserAgencyModal(
      repository = repository,
      onDismiss = { showCreateAgencyDialog = false },
      onCreated = { created ->
        showCreateAgencyDialog = false
        Toast.makeText(context, "Agency '${created.name}' created! Code: ${created.agencyCode}", Toast.LENGTH_LONG).show()
      }
    )
  }

  // Add Host Dialog (for Agency Owner)
  if (showAddHostDialog && myAgency != null) {
    var hostLivoText by remember { mutableStateOf("") }
    var isAdding by remember { mutableStateOf(false) }

    AlertDialog(
      onDismissRequest = { if (!isAdding) showAddHostDialog = false },
      containerColor = themeState.elevatedCardColor,
      title = { Text("Add Host to ${myAgency.name}", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
      text = {
        OutlinedTextField(
          value = hostLivoText,
          onValueChange = { hostLivoText = it.filter { c -> c.isDigit() } },
          label = { Text("Host Registered MILO ID") },
          singleLine = true,
          enabled = !isAdding,
          modifier = Modifier.fillMaxWidth()
        )
      },
      confirmButton = {
        Button(
          onClick = {
            val livoId = hostLivoText.toLongOrNull() ?: return@Button
            isAdding = true
            coroutineScope.launch {
              val res = repository.enterprise.addHostToAgency(myAgency.id, livoId)
              isAdding = false
              res.onSuccess { msg ->
                showAddHostDialog = false
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
              }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Failed to add host", Toast.LENGTH_LONG).show()
              }
            }
          },
          enabled = !isAdding && hostLivoText.isNotBlank(),
          colors = ButtonDefaults.buttonColors(containerColor = LivoCyan)
        ) {
          Text(if (isAdding) "Adding..." else "Add Host", color = Color.Black, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        if (!isAdding) {
          TextButton(onClick = { showAddHostDialog = false }) {
            Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    )
  }

  // Join Agency Dialog
  if (showJoinAgencyDialog) {
    var agencyCodeInput by remember { mutableStateOf("") }
    var isJoining by remember { mutableStateOf(false) }

    AlertDialog(
      onDismissRequest = { if (!isJoining) showJoinAgencyDialog = false },
      containerColor = themeState.elevatedCardColor,
      title = { Text("Join Host Agency", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "Enter the 5-digit Agency Code provided by your agency owner (e.g. 48291).",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp
          )
          OutlinedTextField(
            value = agencyCodeInput,
            onValueChange = { agencyCodeInput = it.uppercase() },
            label = { Text("Agency Code") },
            placeholder = { Text("e.g. 48291") },
            singleLine = true,
            enabled = !isJoining,
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (agencyCodeInput.isNotBlank()) {
              isJoining = true
              coroutineScope.launch {
                val res = repository.joinAgency(agencyCodeInput.trim())
                isJoining = false
                res.onSuccess { msg ->
                  Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                  showJoinAgencyDialog = false
                }.onFailure { err ->
                  Toast.makeText(context, err.message ?: "Failed to join", Toast.LENGTH_SHORT).show()
                }
              }
            }
          },
          enabled = !isJoining,
          colors = ButtonDefaults.buttonColors(containerColor = LivoCyan)
        ) {
          Text(if (isJoining) "Joining..." else "Join Agency", color = Color.Black, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        if (!isJoining) {
          TextButton(onClick = { showJoinAgencyDialog = false }) {
            Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    )
  }

  // Edit Agency Modal (Owner edits Agency Name, Description, & Cropped DP)
  if (showEditAgencyDialog && myAgency != null && isAgencyOwner) {
    EditUserAgencyModal(
      agency = myAgency,
      repository = repository,
      onDismiss = { showEditAgencyDialog = false },
      onSaved = { updated ->
        showEditAgencyDialog = false
        Toast.makeText(context, "Agency '${updated.name}' updated!", Toast.LENGTH_SHORT).show()
      }
    )
  }

  // Leave Agency Confirmation (Non-owner Host members)
  if (showLeaveAgencyConfirm && myAgency != null && !isAgencyOwner) {
    var isLeaving by remember { mutableStateOf(false) }
    AlertDialog(
      onDismissRequest = { if (!isLeaving) showLeaveAgencyConfirm = false },
      containerColor = themeState.elevatedCardColor,
      title = {
        Text("Leave ${myAgency.name}?", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
      },
      text = {
        Text(
          "You will lose your host membership in ${myAgency.name} (Code: ${myAgency.agencyCode}). You can rejoin later with an agency code.",
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontSize = 13.sp
        )
      },
      confirmButton = {
        Button(
          onClick = {
            isLeaving = true
            coroutineScope.launch {
              val res = repository.enterprise.leaveAgencyAsHost(myAgency.id)
              isLeaving = false
              res.onSuccess { msg ->
                showLeaveAgencyConfirm = false
                myMembership = null
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
              }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Failed to leave agency", Toast.LENGTH_LONG).show()
              }
            }
          },
          enabled = !isLeaving,
          colors = ButtonDefaults.buttonColors(containerColor = LivoRose),
          modifier = Modifier.heightIn(min = 48.dp)
        ) {
          Text(if (isLeaving) "Leaving..." else "Leave Agency", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        if (!isLeaving) {
          TextButton(onClick = { showLeaveAgencyConfirm = false }) {
            Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    )
  }
}

@Composable
private fun EditUserAgencyModal(
  agency: AgencyEntity,
  repository: LivoRepository,
  onDismiss: () -> Unit,
  onSaved: (AgencyEntity) -> Unit
) {
  val scope = rememberCoroutineScope()
  val themeState = LocalLivoThemeState.current
  var agencyName by remember(agency.id) { mutableStateOf(agency.name) }
  var description by remember(agency.id) { mutableStateOf(agency.description) }
  var rawImageUri by remember { mutableStateOf<Uri?>(null) }
  var croppedDpUri by remember { mutableStateOf<Uri?>(null) }
  var isSubmitting by remember { mutableStateOf(false) }
  var formError by remember { mutableStateOf<String?>(null) }

  val dpPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      rawImageUri = uri
      formError = null
    }
  }

  AlertDialog(
    onDismissRequest = { if (!isSubmitting) onDismiss() },
    containerColor = themeState.elevatedCardColor,
    title = {
      Text(
        text = "Edit Agency Profile",
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.Bold
      )
    },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(themeState.cardColor)
            .border(BorderStroke(1.dp, LivoGold.copy(alpha = 0.6f)), RoundedCornerShape(14.dp))
            .clickable(enabled = !isSubmitting) {
              dpPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            .padding(10.dp)
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(54.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(themeState.elevatedCardColor)
          ) {
            val previewModel = croppedDpUri?.toString() ?: agency.logoBase64.ifBlank { agency.logoUrl }
            if (previewModel.isNotBlank()) {
              LivoMediaImage(
                model = previewModel,
                contentDescription = "Agency DP",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
              )
            } else {
              Icon(Icons.Default.AddAPhoto, contentDescription = "Change Agency DP", tint = LivoGold)
            }
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Agency DP",
              color = MaterialTheme.colorScheme.onSurface,
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp
            )
            Text(
              text = if (croppedDpUri != null) "New DP ready" else "Tap to pick & crop new DP",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontSize = 11.sp
            )
          }
        }

        OutlinedTextField(
          value = agencyName,
          onValueChange = {
            agencyName = it
            formError = null
          },
          label = { Text("Agency Name *") },
          singleLine = true,
          enabled = !isSubmitting,
          modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text("Agency Description") },
          maxLines = 3,
          enabled = !isSubmitting,
          modifier = Modifier.fillMaxWidth()
        )

        if (!formError.isNullOrBlank()) {
          Text(formError!!, color = LivoRose, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (agencyName.trim().length < 2) {
            formError = "Agency name must be at least 2 characters."
            return@Button
          }
          isSubmitting = true
          formError = null
          scope.launch {
            val newLogoUrl = if (croppedDpUri != null) {
              val uploadRes = repository.uploadImageToCloudStorage(croppedDpUri!!, "agencies", "logo")
              if (uploadRes.isFailure) {
                isSubmitting = false
                formError = uploadRes.exceptionOrNull()?.message ?: "Failed to upload Agency DP."
                return@launch
              }
              uploadRes.getOrThrow()
            } else {
              agency.logoUrl
            }
            val editRes = repository.enterprise.editAgencyProfile(
              agencyId = agency.id,
              newName = agencyName.trim(),
              newLogoUrl = newLogoUrl,
              newDescription = description.trim()
            )
            isSubmitting = false
            editRes.onSuccess(onSaved)
              .onFailure { formError = it.message ?: "Failed to update agency." }
          }
        },
        enabled = !isSubmitting,
        colors = ButtonDefaults.buttonColors(containerColor = LivoGold),
        modifier = Modifier.heightIn(min = 48.dp)
      ) {
        Text(if (isSubmitting) "Saving..." else "Save Changes", color = Color.Black, fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      if (!isSubmitting) {
        TextButton(onClick = onDismiss) {
          Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    }
  )

  if (rawImageUri != null) {
    ImageCropDialog(
      sourceUri = rawImageUri!!,
      title = "Crop Agency DP",
      isCircularPreview = false,
      aspectRatio = 1f,
      onCropped = { cropped ->
        croppedDpUri = cropped
        rawImageUri = null
      },
      onDismiss = { rawImageUri = null }
    )
  }
}

@Composable
private fun CreateUserAgencyModal(
  repository: LivoRepository,
  onDismiss: () -> Unit,
  onCreated: (AgencyEntity) -> Unit
) {
  val scope = rememberCoroutineScope()
  val themeState = LocalLivoThemeState.current
  var agencyName by remember { mutableStateOf("") }
  var description by remember { mutableStateOf("") }
  var bdIdInput by remember { mutableStateOf("") }
  var verifiedBd by remember { mutableStateOf<BdProfileEntity?>(null) }
  var isVerifyingBd by remember { mutableStateOf(false) }
  var bdVerifyError by remember { mutableStateOf<String?>(null) }

  var selectedCountry by remember { mutableStateOf<LivoCountry?>(null) }
  var showCountryPicker by remember { mutableStateOf(false) }

  var rawImageUri by remember { mutableStateOf<Uri?>(null) }
  var croppedDpUri by remember { mutableStateOf<Uri?>(null) }

  var isSubmitting by remember { mutableStateOf(false) }
  var formError by remember { mutableStateOf<String?>(null) }

  val dpPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      rawImageUri = uri
      formError = null
    }
  }

  AlertDialog(
    onDismissRequest = { if (!isSubmitting) onDismiss() },
    containerColor = themeState.elevatedCardColor,
    title = {
      Text(
        text = "Create Agency",
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.Bold
      )
    },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
      ) {
        // Mandatory Agency DP Picker + Crop
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(themeState.cardColor)
            .border(
              BorderStroke(1.dp, if (croppedDpUri != null) LivoGold else themeState.borderColor),
              RoundedCornerShape(14.dp)
            )
            .clickable(enabled = !isSubmitting) {
              dpPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            .padding(10.dp)
            .testTag("create_agency_dp_picker")
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(54.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(themeState.elevatedCardColor)
          ) {
            if (croppedDpUri != null) {
              LivoMediaImage(
                model = croppedDpUri.toString(),
                contentDescription = "Agency DP Preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
              )
            } else {
              Icon(Icons.Default.AddAPhoto, contentDescription = "Select Agency DP", tint = LivoGold)
            }
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = if (croppedDpUri != null) "Agency DP Selected" else "Agency Profile Picture *",
              color = MaterialTheme.colorScheme.onSurface,
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp
            )
            Text(
              text = if (croppedDpUri != null) "Tap to change & crop" else "Required: select & crop logo",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontSize = 11.sp
            )
          }
        }

        OutlinedTextField(
          value = agencyName,
          onValueChange = {
            agencyName = it
            formError = null
          },
          label = { Text("Unique Agency Name *") },
          singleLine = true,
          enabled = !isSubmitting,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("create_agency_name_input")
        )

        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text("Agency Description") },
          maxLines = 2,
          enabled = !isSubmitting,
          modifier = Modifier.fillMaxWidth()
        )

        // Mandatory BD ID + Verify
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          OutlinedTextField(
            value = bdIdInput,
            onValueChange = {
              bdIdInput = it.uppercase()
              verifiedBd = null
              bdVerifyError = null
              formError = null
            },
            label = { Text("BD ID *") },
            placeholder = { Text("e.g. BD-12345678") },
            singleLine = true,
            enabled = !isSubmitting,
            modifier = Modifier
              .weight(1f)
              .testTag("create_agency_bd_input")
          )
          Button(
            onClick = {
              if (bdIdInput.isBlank()) return@Button
              isVerifyingBd = true
              bdVerifyError = null
              scope.launch {
                val found = repository.enterprise.lookupActiveBdByIdOrLivoId(bdIdInput.trim())
                isVerifyingBd = false
                if (found != null) {
                  verifiedBd = found
                } else {
                  verifiedBd = null
                  bdVerifyError = "BD ID not found or inactive."
                }
              }
            },
            enabled = !isSubmitting && !isVerifyingBd && bdIdInput.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = LivoCyan),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
          ) {
            Text(if (isVerifyingBd) "..." else "Verify", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
          }
        }

        if (verifiedBd != null) {
          Text(
            text = "Verified BD: ${verifiedBd!!.name} (${verifiedBd!!.bdId})",
            color = SpeakingGreen,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold
          )
        } else if (!bdVerifyError.isNullOrBlank()) {
          Text(
            text = bdVerifyError!!,
            color = LivoRose,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold
          )
        }

        // Mandatory Searchable Country Selector
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = themeState.cardColor,
          border = BorderStroke(1.dp, if (selectedCountry != null) LivoGold else themeState.borderColor),
          modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isSubmitting) { showCountryPicker = true }
            .testTag("create_agency_country_picker")
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(14.dp)
          ) {
            Text(
              text = selectedCountry?.let { "${it.flag} ${it.name}" } ?: "Select Country *",
              color = if (selectedCountry != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
              fontSize = 13.5.sp,
              fontWeight = FontWeight.Medium
            )
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }

        if (!formError.isNullOrBlank()) {
          Text(
            text = formError!!,
            color = LivoRose,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          when {
            croppedDpUri == null -> formError = "Please select and crop an Agency DP."
            agencyName.trim().length < 2 -> formError = "Agency name must be at least 2 characters."
            bdIdInput.isBlank() -> formError = "Please enter and verify a valid BD ID."
            selectedCountry == null -> formError = "Please select your agency country."
            else -> {
              formError = null
              isSubmitting = true
              scope.launch {
                val uploadRes = repository.uploadImageToCloudStorage(croppedDpUri!!, "agencies", "logo")
                if (uploadRes.isFailure) {
                  isSubmitting = false
                  formError = uploadRes.exceptionOrNull()?.message ?: "Failed to upload Agency DP."
                  return@launch
                }
                val createRes = repository.enterprise.createUserAgency(
                  name = agencyName.trim(),
                  logoUrl = uploadRes.getOrThrow(),
                  description = description.trim(),
                  bdIdInput = verifiedBd?.bdId ?: bdIdInput.trim(),
                  country = selectedCountry!!
                )
                isSubmitting = false
                createRes.onSuccess(onCreated)
                  .onFailure { formError = it.message ?: "Failed to create agency." }
              }
            }
          }
        },
        enabled = !isSubmitting,
        colors = ButtonDefaults.buttonColors(containerColor = LivoGold),
        modifier = Modifier.testTag("confirm_create_agency_button")
      ) {
        if (isSubmitting) {
          CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Creating...", color = Color.Black, fontWeight = FontWeight.Bold)
        } else {
          Text("Create Agency", color = Color.Black, fontWeight = FontWeight.Bold)
        }
      }
    },
    dismissButton = {
      if (!isSubmitting) {
        TextButton(onClick = onDismiss) {
          Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    }
  )

  if (rawImageUri != null) {
    ImageCropDialog(
      sourceUri = rawImageUri!!,
      title = "Crop Agency DP",
      isCircularPreview = false,
      aspectRatio = 1f,
      onCropped = { cropped ->
        croppedDpUri = cropped
        rawImageUri = null
      },
      onDismiss = { rawImageUri = null }
    )
  }

  if (showCountryPicker) {
    CountryPickerDialog(
      selectedCountryCode = selectedCountry?.code,
      onSelectCountry = {
        selectedCountry = it
        showCountryPicker = false
        formError = null
      },
      onDismiss = { showCountryPicker = false }
    )
  }
}

@Composable
fun AgencyCard(agency: AgencyEntity) {
  val themeState = LocalLivoThemeState.current
  Card(
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
    border = BorderStroke(0.8.dp, themeState.borderColor),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(9.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(themeState.elevatedCardColor)
        ) {
          val cardLogoSrc = agency.logoBase64.ifBlank { agency.logoUrl }
          if (cardLogoSrc.isNotBlank()) {
            LivoMediaImage(
              model = cardLogoSrc,
              contentDescription = agency.name,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize()
            )
          } else {
            Icon(Icons.Default.Groups, contentDescription = null, tint = LivoCyan, modifier = Modifier.size(18.dp))
          }
        }
        Column(modifier = Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = agency.name,
              color = MaterialTheme.colorScheme.onSurface,
              fontWeight = FontWeight.Bold,
              fontSize = 12.5.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false)
            )
            if (agency.countryFlag.isNotBlank()) {
              Spacer(modifier = Modifier.width(4.dp))
              Text(agency.countryFlag, fontSize = 12.sp)
            }
          }
          Text(
            text = "Code: ${agency.agencyCode} • Owner: ${agency.ownerName}",
            color = LivoCyan,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          if (!agency.bdId.isNullOrBlank()) {
            Text(
              text = "BD ID: ${agency.bdId}",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontSize = 9.5.sp
            )
          }
        }
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = LivoCyan.copy(alpha = 0.16f)
        ) {
          Text(
            text = agency.status,
            color = LivoCyan,
            fontWeight = FontWeight.Bold,
            fontSize = 9.sp,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
          )
        }
      }

      if (agency.description.isNotBlank()) {
        Spacer(modifier = Modifier.height(5.dp))
        Text(
          text = agency.description,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontSize = 10.5.sp,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
      }

      Spacer(modifier = Modifier.height(6.dp))
      HorizontalDivider(color = themeState.borderColor)
      Spacer(modifier = Modifier.height(5.dp))

      Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Text(
          text = "Hosts: ${agency.totalMembers}",
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontSize = 10.sp
        )
        Text(
          text = "Monthly: 💎 ${String.format("%,d", agency.totalMonthlyDiamonds)}",
          color = LivoCyan,
          fontWeight = FontWeight.Bold,
          fontSize = 10.sp
        )
      }
    }
  }
}

@Composable
private fun AgencyRoomRowCard(
  item: AgencyRoomItem,
  onClick: () -> Unit
) {
  val room = item.room
  val coverSrc = room.dpBase64.ifBlank { room.coverUrl }.ifBlank { room.ownerAvatar }
  val hostFlag = item.hostUser?.countryFlag.orEmpty().ifBlank { room.ownerCountryFlag }
  val borderColor = if (item.isOwnerRoom) LivoGold else if (item.isLive) LivoCyan.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.14f)
  val bgBrush = if (item.isOwnerRoom) {
    Brush.horizontalGradient(listOf(Color(0xFF33185E), Color(0xFF1F0C3E)))
  } else {
    Brush.horizontalGradient(listOf(Color(0xFF1E1038), Color(0xFF140928)))
  }

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .background(bgBrush)
      .border(BorderStroke(if (item.isOwnerRoom) 1.2.dp else 0.8.dp, borderColor), RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
      .padding(8.dp)
      .testTag(if (item.isOwnerRoom) "agency_room_owner_${room.id}" else "agency_room_${room.id}")
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(9.dp),
      modifier = Modifier.fillMaxWidth()
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(42.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(Color(0xFF2D105A))
          .border(0.9.dp, if (item.isOwnerRoom) LivoGold else Color.White.copy(alpha = 0.18f), RoundedCornerShape(10.dp))
      ) {
        if (coverSrc.isNotBlank()) {
          LivoMediaImage(
            model = coverSrc,
            contentDescription = room.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
          )
        } else {
          Icon(Icons.Default.Mic, contentDescription = room.title, tint = if (item.isOwnerRoom) LivoGold else LivoCyan, modifier = Modifier.size(20.dp))
        }
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
          if (item.isOwnerRoom) {
            Surface(
              shape = RoundedCornerShape(5.dp),
              color = LivoGold
            ) {
              Text(
                text = "OWNER",
                color = Color.Black,
                fontSize = 8.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
              )
            }
          }
          Text(
            text = room.title.ifBlank { "MILO Voice Room" },
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
          )
          if (hostFlag.isNotBlank()) {
            Text(hostFlag, fontSize = 11.5.sp)
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          UserAvatar(photoUrl = item.hostUser?.avatarUrl.orEmpty().ifBlank { room.ownerAvatar }, size = 14.dp)
          Text(
            text = "${item.hostUser?.nickname?.ifBlank { room.ownerName } ?: room.ownerName} • ID: ${room.roomNumber}",
            color = Color(0xFFD6C7F7),
            fontSize = 9.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (item.isLive) Color(0x3310B981) else Color(0x339CA3AF)
          ) {
            Text(
              text = if (item.isLive) "● LIVE" else "Offline",
              color = if (item.isLive) Color(0xFF6EE7B7) else Color(0xFFCBD5E1),
              fontSize = 8.5.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
            )
          }
          Text(
            text = "👥 ${item.liveParticipantCount} live",
            color = if (item.liveParticipantCount > 0) Color(0xFFFFE082) else Color(0xFF9CA3AF),
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold
          )
        }
      }

      Icon(
        Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = "Enter ${room.title}",
        tint = if (item.isOwnerRoom) LivoGold else LivoCyanLight,
        modifier = Modifier.size(18.dp)
      )
    }
  }
}

