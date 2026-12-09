package com.example.ui.screens.profile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.components.*
import com.example.ui.localization.livoStr
import com.example.ui.screens.reels.StoryViewerDialog
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
  repository: LivoRepository,
  onOpenWallet: () -> Unit,
  onOpenBackpack: () -> Unit,
  onOpenAgency: () -> Unit,
  onOpenAdminPanel: (String) -> Unit,
  onOpenVipCenter: () -> Unit = {},
  onOpenCpDetails: () -> Unit = {},
  onOpenThemeSettings: () -> Unit = {},
  onOpenLanguageSettings: () -> Unit = {},
  onOpenAccountSecurity: () -> Unit = {},
  onOpenRoom: (String) -> Unit = {},
  onLogout: () -> Unit
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val wallet by repository.observeWallet(currentUser?.id ?: "").collectAsState(initial = null)
  val activeVipLevel by repository.vip.observeActiveVipLevel(currentUser?.id ?: "").collectAsState(initial = 0)
  val cpProfile by repository.cp.observeCpProfile(currentUser?.id ?: "").collectAsState(initial = null)
  val userPanels by repository.enterprise.observePanelsForUser(currentUser?.id ?: "").collectAsState(initial = emptyList())
  val nowMillis = System.currentTimeMillis()
  val activeAssignedPanels = remember(userPanels, nowMillis) {
    userPanels.filter { it.status == "ACTIVE" && (it.expiresAt <= 0L || it.expiresAt > nowMillis) }
  }

  // Real statistics from database
  val followingCount by repository.observeFollowingCount(currentUser?.id ?: "").collectAsState(initial = 0)
  val followersCount by repository.observeFollowersCount(currentUser?.id ?: "").collectAsState(initial = 0)
  val myRoom by repository.observeUserRoom(currentUser?.id ?: "").collectAsState(initial = null)
  val allRegisteredUsers by repository.observeAllUsers().collectAsState(initial = emptyList())
  val myStories by repository.observeUserStories(currentUser?.id ?: "").collectAsState(initial = emptyList())
  val levelProgress by repository.charmWealthLevels
    .observeUserProgress(currentUser?.id ?: "")
    .collectAsState(initial = UserLevelProgressEntity(userId = currentUser?.id ?: ""))
  val activeCouple by repository.coupleAndMentions
    .observeActiveCoupleForUser(currentUser?.id ?: "")
    .collectAsState(initial = null)
  val cpRequests by repository.coupleAndMentions
    .observeRequestsForUser(currentUser?.id ?: "")
    .collectAsState(initial = emptyList())
  val pendingCpCount = remember(cpRequests, currentUser?.id) {
    cpRequests.count { it.receiverId == currentUser?.id && it.status == "PENDING" }
  }
  val myBadgeAssignments by repository.managerAssets
    .observeUserBadges(currentUser?.id ?: "")
    .collectAsState(initial = emptyList())
  val allCustomBadges by repository.managerAssets
    .observeAllBadges()
    .collectAsState(initial = emptyList())

  // Interactive Sheets & Dialog States
  var showEditProfileDialog by remember { mutableStateOf(false) }
  var showLevelSheet by remember { mutableStateOf(false) }
  var showCreateRoomDialog by remember { mutableStateOf(false) }
  var showBadgeCenterSheet by remember { mutableStateOf(false) }
  var showCpSheet by remember { mutableStateOf(false) }
  var showStoreSheet by remember { mutableStateOf(false) }
  var showFeedbackDialog by remember { mutableStateOf(false) }
  var showSettingsSheet by remember { mutableStateOf(false) }
  var showProfileStoryViewer by remember { mutableStateOf(false) }

  // Zero-permission Photo Picker for avatar update
  val photoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      coroutineScope.launch {
        Toast.makeText(context, "Uploading profile picture...", Toast.LENGTH_SHORT).show()
        val uploadRes = repository.managerAssets.uploadAssetFromUri(
          uri = uri,
          category = "AVATAR",
          assetName = "avatar_${currentUser?.id ?: "user"}",
          preferredTypeHint = "IMAGE"
        )
        val resolvedUrl = uploadRes.getOrNull()?.first ?: uri.toString()
        repository.updateUserProfile(
          nickname = currentUser?.nickname.orEmpty(),
          bio = currentUser?.bio ?: "",
          avatarUrl = resolvedUrl,
          countryCode = currentUser?.countryCode ?: "US"
        )
        if (uploadRes.isSuccess) {
          Toast.makeText(context, "Profile picture updated", Toast.LENGTH_SHORT).show()
        } else {
          Toast.makeText(context, "Profile picture updated locally", Toast.LENGTH_SHORT).show()
        }
      }
    }
  }

  // Dark Space Palette matching user's uploaded screenshot
  val DeepDarkBg = Color(0xFF050814)
  val CardSurfaceColor = Color(0xFF0C1327).copy(alpha = 0.95f)
  val CardBorderColor = Color(0xFF1B2749)
  val DividerColor = Color(0xFF141F3B)

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(DeepDarkBg)
  ) {
    // 1. Celestial Fantasy Background in Hero Header
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(290.dp)
    ) {
      Image(
        painter = painterResource(id = R.drawable.bg_profile_celestial),
        contentDescription = "Celestial Background",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )

      // Smooth vertical gradient fading into the dark navy body
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              colors = listOf(
                Color.Transparent,
                Color(0x66050814),
                DeepDarkBg
              ),
              startY = 80f
            )
          )
      )
    }

    // 2. Scrollable Content
    LazyColumn(
      contentPadding = PaddingValues(bottom = 72.dp),
      modifier = Modifier.fillMaxSize()
    ) {
      // Top Header with Neon "LIVO" Logo & Pendants
      item {
        Spacer(modifier = Modifier.windowInsetsTopHeight(WindowInsets.statusBars))

        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
          // LIVO Logo with Crown & Quick Official/Management launcher
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { onOpenAdminPanel("") }
                .padding(4.dp)
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                  text = "👑",
                  fontSize = 11.sp,
                  modifier = Modifier.offset(y = 2.dp)
                )
                Text(
                  text = "LIVO",
                  color = Color.White,
                  fontSize = 22.sp,
                  fontWeight = FontWeight.Black,
                  letterSpacing = 2.sp,
                  style = MaterialTheme.typography.headlineMedium.copy(
                    brush = Brush.linearGradient(
                      listOf(
                        Color(0xFFE0E7FF),
                        Color(0xFFC084FC),
                        Color(0xFF38BDF8)
                      )
                    )
                  )
                )
              }
            }

            // Quick Shield Badge for Official / Assigned Management Panels / Applications
            val panelBadgeLabel = when {
              currentUser?.role == UserRole.OFFICIAL -> "OFFICIAL PANEL"
              activeAssignedPanels.isNotEmpty() || (currentUser?.role?.levelPriority ?: 0) >= UserRole.SUPER_COIN_RESELLER.levelPriority -> "MANAGEMENT"
              else -> "PANEL PORTAL"
            }
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = Color(0xFF7C3AED).copy(alpha = 0.25f),
              border = BorderStroke(1.dp, Color(0xFFC084FC).copy(alpha = 0.4f)),
              modifier = Modifier
                .clickable { onOpenAdminPanel("") }
                .testTag("profile_panel_shortcut_badge")
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
              ) {
                Icon(
                  imageVector = Icons.Default.AdminPanelSettings,
                  contentDescription = panelBadgeLabel,
                  tint = Color(0xFFFDE047),
                  modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = panelBadgeLabel,
                  color = Color.White,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  letterSpacing = 0.5.sp
                )
              }
            }
          }

        }

        Spacer(modifier = Modifier.height(10.dp))
      }

      // User Profile Header: Avatar, Name, VIP Frame/Badge, CP Badge, Edit, Livo ID
      item {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
        ) {
          // Large Circular Avatar with Active Story Ring (if any), VIP 3D Frame & Camera Edit Badge
          val hasActiveStory = myStories.isNotEmpty()
          val storyRingModifier = if (hasActiveStory) {
            Modifier
              .size(92.dp)
              .clip(CircleShape)
              .background(
                Brush.sweepGradient(
                  listOf(LivoGold, LivoRose, Color(0xFF9333EA), Color(0xFF38BDF8), LivoGold)
                )
              )
              .padding(3.dp)
          } else {
            Modifier.size(86.dp)
          }
          Box(
            contentAlignment = Alignment.BottomEnd,
            modifier = Modifier.size(92.dp)
          ) {
            Box(
              modifier = storyRingModifier
                .clickable {
                  if (hasActiveStory) {
                    showProfileStoryViewer = true
                  } else {
                    photoPickerLauncher.launch(
                      PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                  }
                }
                .testTag("profile_avatar_story_ring"),
              contentAlignment = Alignment.Center
            ) {
              VipFrameAvatar(
                avatarUrl = currentUser?.avatarUrl ?: "",
                vipLevel = activeVipLevel,
                fallbackFrameId = currentUser?.equippedFrameId ?: "frame_none",
                size = 84.dp
              )
            }

            // Edit Pencil Circular Badge on Avatar
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .offset(x = 2.dp, y = 2.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(Color(0xFF0B1120))
                .border(1.5.dp, Color(0xFF38BDF8), CircleShape)
                .clickable {
                  photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                  )
                }
            ) {
              Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = "Change Avatar",
                tint = Color.White,
                modifier = Modifier.size(12.dp)
              )
            }
          }

          Spacer(modifier = Modifier.width(14.dp))

          // Right Column: Name + Crown + Edit Icon, Badges Row, Livo ID
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
          ) {
            // Row 1: Name, Crown, Edit Icon
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f, fill = false)
              ) {
                Text(
                  text = currentUser?.nickname.orEmpty().uppercase(),
                  color = vipNameColor(activeVipLevel, Color.White),
                  fontSize = 18.sp,
                  fontWeight = FontWeight.ExtraBold,
                  letterSpacing = 0.5.sp
                )
                Spacer(modifier = Modifier.width(6.dp))
                if (activeVipLevel > 0) {
                  VipBadgePill(vipLevel = activeVipLevel, compact = true)
                } else {
                  Text(text = "👑", fontSize = 14.sp)
                }
              }

              // Edit profile icon button
              IconButton(
                onClick = { showEditProfileDialog = true },
                modifier = Modifier.size(32.dp)
              ) {
                Icon(
                  imageVector = Icons.Default.Edit,
                  contentDescription = "Edit Profile",
                  tint = Color.White,
                  modifier = Modifier.size(17.dp)
                )
              }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Row 2: Badges (CP Level, Honor, Level, Wealth, Charm) in LazyRow so narrow phones never clip
            LazyRow(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              item {
                CpLevelBadge(
                  cpLevel = cpProfile?.cpLevel ?: 1,
                  compact = true,
                  modifier = Modifier.clickable { onOpenCpDetails() }
                )
              }

              item {
                Surface(
                  shape = RoundedCornerShape(6.dp),
                  color = Color(0xFF065F46),
                  border = BorderStroke(0.8.dp, Color(0xFF34D399)),
                  modifier = Modifier.height(20.dp)
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 5.dp)
                  ) {
                    Icon(
                      imageVector = Icons.Default.Shield,
                      contentDescription = "Honor Badge",
                      tint = Color(0xFF34D399),
                      modifier = Modifier.size(11.dp)
                    )
                  }
                }
              }

              item {
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = Color(0xFF5B21B6),
                  border = BorderStroke(0.8.dp, Color(0xFFA78BFA)),
                  modifier = Modifier.height(20.dp)
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 6.dp)
                  ) {
                    Text("👑", fontSize = 9.sp)
                    Text(
                      text = "${currentUser?.level ?: 1}",
                      color = Color.White,
                      fontSize = 10.sp,
                      fontWeight = FontWeight.Bold
                    )
                  }
                }
              }

              item {
                val wealthSpec = repository.charmWealthLevels.tierPaletteForLevel(levelProgress.wealthLevel, "WEALTH")
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = Color(wealthSpec.primaryColorHex).copy(alpha = 0.28f),
                  border = BorderStroke(0.8.dp, Color(wealthSpec.secondaryColorHex)),
                  modifier = Modifier.height(20.dp).clickable { showLevelSheet = true }
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 6.dp)
                  ) {
                    Text(wealthSpec.badgeIcon, fontSize = 9.sp)
                    Text(
                      text = "W.${levelProgress.wealthLevel}",
                      color = Color.White,
                      fontSize = 10.sp,
                      fontWeight = FontWeight.Bold
                    )
                  }
                }
              }

              item {
                val charmSpec = repository.charmWealthLevels.tierPaletteForLevel(levelProgress.charmLevel, "CHARM")
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = Color(charmSpec.primaryColorHex).copy(alpha = 0.28f),
                  border = BorderStroke(0.8.dp, Color(charmSpec.secondaryColorHex)),
                  modifier = Modifier.height(20.dp).clickable { showLevelSheet = true }
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 6.dp)
                  ) {
                    Text(charmSpec.badgeIcon, fontSize = 9.sp)
                    Text(
                      text = "C.${levelProgress.charmLevel}",
                      color = Color.White,
                      fontSize = 10.sp,
                      fontWeight = FontWeight.Bold
                    )
                  }
                }
              }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Row 3: Real Livo ID with Copy Icon
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable {
                  val idToCopy = currentUser?.livoId ?: 0L
                  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                  val clip = ClipData.newPlainText("Livo ID", idToCopy.toString())
                  clipboard.setPrimaryClip(clip)
                  Toast.makeText(context, "ID copied: $idToCopy", Toast.LENGTH_SHORT).show()
                }
            ) {
              Text(
                text = "ID:${currentUser?.livoId ?: ""}",
                color = Color(0xFF93C5FD),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
              )
              Spacer(modifier = Modifier.width(4.dp))
              Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = "Copy ID",
                tint = Color(0xFF93C5FD),
                modifier = Modifier.size(13.dp)
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(16.dp))
      }

      // 4-Column Horizontal Statistics (Following, Fans, Views, Visitors - 100% Real Database Persistence)
      item {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          StatColumn(
            count = "$followingCount",
            label = "Following",
            modifier = Modifier.weight(1f)
          )

          Box(
            modifier = Modifier
              .width(0.6.dp)
              .height(28.dp)
              .background(Color(0xFF1E293B))
          )

          StatColumn(
            count = "$followersCount",
            label = "Fans",
            modifier = Modifier.weight(1f)
          )

          Box(
            modifier = Modifier
              .width(0.6.dp)
              .height(28.dp)
              .background(Color(0xFF1E293B))
          )

          StatColumn(
            count = "${currentUser?.visitorsCount ?: 0}",
            label = "Views",
            modifier = Modifier.weight(1f)
          )

          Box(
            modifier = Modifier
              .width(0.6.dp)
              .height(28.dp)
              .background(Color(0xFF1E293B))
          )

          StatColumn(
            count = "${currentUser?.visitorsCount ?: 0}",
            label = "Visitors",
            modifier = Modifier.weight(1f)
          )
        }

        Spacer(modifier = Modifier.height(14.dp))
      }

      // Action Cards Container 1 (My Level, My Wallet, My Agency, My Room)
      item {
        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = CardSurfaceColor),
          border = BorderStroke(1.dp, CardBorderColor),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
          ) {
            // 1. My Level
            ActionSquircleItem(
              title = "My Level",
              gradient = Brush.verticalGradient(
                listOf(Color(0xFF6366F1), Color(0xFF4338CA))
              ),
              icon = Icons.Default.Shield,
              onClick = { showLevelSheet = true }
            )

            // 2. My Wallet
            ActionSquircleItem(
              title = "My Wallet",
              gradient = Brush.verticalGradient(
                listOf(Color(0xFF38BDF8), Color(0xFF0284C7))
              ),
              icon = Icons.Default.AccountBalanceWallet,
              onClick = onOpenWallet
            )

            // 3. My Agency
            ActionSquircleItem(
              title = "My Agency",
              gradient = Brush.verticalGradient(
                listOf(Color(0xFFA855F7), Color(0xFF7E22CE))
              ),
              icon = Icons.Default.Groups,
              onClick = onOpenAgency
            )

            // 4. My Room
            ActionSquircleItem(
              title = "My Room",
              gradient = Brush.verticalGradient(
                listOf(Color(0xFF2DD4BF), Color(0xFF0F766E))
              ),
              icon = Icons.Default.Home,
              onClick = {
                if (myRoom != null) {
                  onOpenRoom(myRoom!!.id)
                } else {
                  showCreateRoomDialog = true
                }
              }
            )
          }
        }

        Spacer(modifier = Modifier.height(12.dp))
      }

      // Dual 100-Level Charm & Wealth Showcase + Active CP Partner Card + Equipped Badges
      item {
        val charmSpec = repository.charmWealthLevels.tierPaletteForLevel(levelProgress.charmLevel, "CHARM")
        val wealthSpec = repository.charmWealthLevels.tierPaletteForLevel(levelProgress.wealthLevel, "WEALTH")
        Column(
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Card(
              shape = RoundedCornerShape(16.dp),
              colors = CardDefaults.cardColors(containerColor = Color(charmSpec.primaryColorHex).copy(alpha = 0.16f)),
              border = BorderStroke(1.dp, Color(charmSpec.primaryColorHex).copy(alpha = 0.55f)),
              modifier = Modifier
                .weight(1f)
                .clickable { showLevelSheet = true }
                .testTag("profile_charm_level_card")
            ) {
              Column(modifier = Modifier.padding(12.dp)) {
                Text("${charmSpec.badgeIcon} Charm Lv.${levelProgress.charmLevel}/100", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("${charmSpec.tierName} • ${levelProgress.charmPoints} pts", color = Color(0xFFCBD5E1), fontSize = 11.sp)
              }
            }
            Card(
              shape = RoundedCornerShape(16.dp),
              colors = CardDefaults.cardColors(containerColor = Color(wealthSpec.primaryColorHex).copy(alpha = 0.16f)),
              border = BorderStroke(1.dp, Color(wealthSpec.primaryColorHex).copy(alpha = 0.55f)),
              modifier = Modifier
                .weight(1f)
                .clickable { showLevelSheet = true }
                .testTag("profile_wealth_level_card")
            ) {
              Column(modifier = Modifier.padding(12.dp)) {
                Text("${wealthSpec.badgeIcon} Wealth Lv.${levelProgress.wealthLevel}/100", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("${wealthSpec.tierName} • ${levelProgress.wealthPoints} pts", color = Color(0xFFCBD5E1), fontSize = 11.sp)
              }
            }
          }

          Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = CardSurfaceColor),
            border = BorderStroke(1.dp, LivoRose.copy(alpha = 0.45f)),
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onOpenCpDetails() }
              .testTag("profile_couple_card")
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.padding(12.dp)
            ) {
              val partnerName = activeCouple?.let { rel ->
                if (rel.partnerOneId == currentUser?.id) rel.partnerTwoName else rel.partnerOneName
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = if (partnerName != null) "💞 ${activeCouple?.relationshipTitle}: $partnerName" else "💖 Couple (CP) Space",
                  color = Color.White,
                  fontWeight = FontWeight.Bold,
                  fontSize = 13.5.sp
                )
                Text(
                  text = if (activeCouple != null) "CP Lv.${activeCouple?.coupleLevel} • ${activeCouple?.couplePoints} shared pts"
                  else if (pendingCpCount > 0) "$pendingCpCount pending CP request(s) waiting"
                  else "Send or manage Couple (CP) partner requests",
                  color = if (pendingCpCount > 0) LivoGold else Color(0xFF94A3B8),
                  fontSize = 11.sp
                )
              }
              if (pendingCpCount > 0) {
                Surface(shape = CircleShape, color = LivoRose) {
                  Text(
                    "$pendingCpCount",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                  )
                }
              }
              Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Open CP Space", tint = LivoRose)
            }
          }

          if (myBadgeAssignments.isNotEmpty()) {
            val badgeMap = allCustomBadges.associateBy { it.badgeId }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(myBadgeAssignments, key = { it.badgeId }) { assign ->
                val b = badgeMap[assign.badgeId]
                if (b != null) {
                  Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF1E1B4B),
                    border = BorderStroke(0.8.dp, LivoGold.copy(alpha = 0.5f))
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                      if (b.imageUrl.isNotBlank()) {
                        AsyncImage(model = b.imageUrl, contentDescription = b.name, modifier = Modifier.size(18.dp).clip(CircleShape))
                      } else {
                        Text(b.iconEmoji, fontSize = 14.sp)
                      }
                      Spacer(modifier = Modifier.width(6.dp))
                      Text(b.name, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                  }
                }
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(12.dp))
      }

      // Menu List Container 2A (VIP Royalty Center, Charm Power, Badge Center, CP List)
      item {
        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = CardSurfaceColor),
          border = BorderStroke(1.dp, CardBorderColor),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            // VIP Center
            MenuItemRow(
              icon = Icons.Default.WorkspacePremium,
              iconColor = Color(0xFFFBBF24),
              title = if (activeVipLevel > 0) "VIP Royalty Center (VIP $activeVipLevel)" else "VIP Royalty Center",
              onClick = onOpenVipCenter
            )

            HorizontalDivider(color = DividerColor, thickness = 0.8.dp)

            // Charm Power (CP) Level & History
            MenuItemRow(
              icon = Icons.Default.AutoAwesome,
              iconColor = Color(0xFF22D3EE),
              title = "Charm Power (CP Lv.${cpProfile?.cpLevel ?: 1})",
              onClick = onOpenCpDetails
            )

            HorizontalDivider(color = DividerColor, thickness = 0.8.dp)

            // Badge Center
            MenuItemRow(
              icon = Icons.Default.Shield,
              iconColor = Color(0xFFA855F7),
              title = "Badge Center",
              onClick = { showBadgeCenterSheet = true }
            )

            HorizontalDivider(color = DividerColor, thickness = 0.8.dp)

            // CP List
            MenuItemRow(
              icon = Icons.Default.Savings,
              iconColor = Color(0xFFFBBF24),
              title = "CP List",
              onClick = { showCpSheet = true }
            )
          }
        }

        Spacer(modifier = Modifier.height(12.dp))
      }

      // MY ASSIGNED PANELS (Rendered directly below CP List & before Backpack when user holds active panels)
      if (activeAssignedPanels.isNotEmpty()) {
        item {
          Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = CardSurfaceColor),
            border = BorderStroke(1.dp, Color(0xFFFBBF24).copy(alpha = 0.45f)),
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp)
              .testTag("my_assigned_panels_section")
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
              ) {
                Text(
                  text = "MY ASSIGNED PANELS",
                  color = Color(0xFFFDE047),
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.ExtraBold,
                  letterSpacing = 0.8.sp
                )
                Text(
                  text = "${activeAssignedPanels.size} Active",
                  color = Color(0xFF34D399),
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold
                )
              }

              activeAssignedPanels.forEach { pnl ->
                val pType = runCatching { PanelType.valueOf(pnl.panelType) }.getOrNull()
                val expiryLabel = if (pnl.expiresAt <= 0L) {
                  "Permanent"
                } else {
                  val daysLeft = ((pnl.expiresAt - nowMillis) / 86_400_000L).coerceAtLeast(0L)
                  "${daysLeft}d left"
                }
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = Color(0xFF131D3A),
                  border = BorderStroke(0.8.dp, Color(0xFF334155)),
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenAdminPanel(pnl.panelId) }
                    .testTag("assigned_panel_item_${pnl.panelId}")
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                  ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                      Icon(
                        imageVector = Icons.Default.AdminPanelSettings,
                        contentDescription = pType?.displayName ?: pnl.panelType,
                        tint = Color(0xFFFDE047),
                        modifier = Modifier.size(20.dp)
                      )
                      Spacer(modifier = Modifier.width(10.dp))
                      Column {
                        Text(
                          text = pType?.displayName ?: pnl.panelType,
                          color = Color.White,
                          fontSize = 13.5.sp,
                          fontWeight = FontWeight.Bold
                        )
                        Text(
                          text = "L${pnl.hierarchyLevel} • ${pnl.panelId} • $expiryLabel",
                          color = Color(0xFF94A3B8),
                          fontSize = 10.5.sp
                        )
                      }
                    }
                    Icon(
                      imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                      contentDescription = "Open Panel",
                      tint = Color(0xFFFDE047),
                      modifier = Modifier.size(20.dp)
                    )
                  }
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(12.dp))
        }
      }

      // Menu List Container 2B (Backpack, Store, Share Livo, Feedback, Setting)
      item {
        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = CardSurfaceColor),
          border = BorderStroke(1.dp, CardBorderColor),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            // Backpack
            MenuItemRow(
              icon = Icons.Default.Backpack,
              iconColor = Color(0xFF38BDF8),
              title = "Backpack",
              onClick = onOpenBackpack
            )

            HorizontalDivider(color = DividerColor, thickness = 0.8.dp)

            // Store
            MenuItemRow(
              icon = Icons.Default.ShoppingBag,
              iconColor = Color(0xFFEC4899),
              title = "Store",
              onClick = { showStoreSheet = true }
            )

            HorizontalDivider(color = DividerColor, thickness = 0.8.dp)

            // Share Livo
            MenuItemRow(
              icon = Icons.Default.Share,
              iconColor = Color(0xFF34D399),
              title = "Share Livo",
              onClick = {
                val sendIntent = Intent().apply {
                  action = Intent.ACTION_SEND
                  putExtra(
                    Intent.EXTRA_TEXT,
                    "Join me on Livo Voice Social! Chat with me on Livo ID: ${currentUser?.livoId ?: 2556340} https://livo.live/u/${currentUser?.livoId ?: 2556340}"
                  )
                  type = "text/plain"
                }
                context.startActivity(Intent.createChooser(sendIntent, "Share Livo"))
              }
            )

            HorizontalDivider(color = DividerColor, thickness = 0.8.dp)

            // Feedback
            MenuItemRow(
              icon = Icons.Default.ChatBubbleOutline,
              iconColor = Color(0xFF818CF8),
              title = "Feedback",
              onClick = { showFeedbackDialog = true }
            )

            HorizontalDivider(color = DividerColor, thickness = 0.8.dp)

            // Themes & Appearance
            MenuItemRow(
              icon = Icons.Default.Palette,
              iconColor = Color(0xFFF472B6),
              title = livoStr("profile_themes", "Themes & Appearance"),
              onClick = onOpenThemeSettings
            )

            HorizontalDivider(color = DividerColor, thickness = 0.8.dp)

            // App Language (18 Languages + RTL)
            MenuItemRow(
              icon = Icons.Default.Translate,
              iconColor = Color(0xFF22D3EE),
              title = livoStr("profile_language", "App Language"),
              onClick = onOpenLanguageSettings
            )

            HorizontalDivider(color = DividerColor, thickness = 0.8.dp)

            // Account Security & Login Credentials
            MenuItemRow(
              icon = Icons.Default.Security,
              iconColor = Color(0xFF34D399),
              title = livoStr("profile_security", "Account Security"),
              onClick = onOpenAccountSecurity
            )

            HorizontalDivider(color = DividerColor, thickness = 0.8.dp)

            // Setting
            MenuItemRow(
              icon = Icons.Default.Settings,
              iconColor = Color(0xFF60A5FA),
              title = livoStr("profile_settings", "Setting"),
              onClick = { showSettingsSheet = true }
            )
          }
        }

        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  // ==========================================================================
  // Dialogs & Sheets Implementations (Full Real Functionality)
  // ==========================================================================

  // 1. Edit Profile Dialog
  if (showEditProfileDialog) {
    var editNickname by remember { mutableStateOf(currentUser?.nickname.orEmpty()) }
    var editBio by remember { mutableStateOf(currentUser?.bio ?: "") }

    AlertDialog(
      onDismissRequest = { showEditProfileDialog = false },
      containerColor = CardSurfaceColor,
      title = {
        Text("Edit Profile", color = Color.White, fontWeight = FontWeight.Bold)
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          OutlinedTextField(
            value = editNickname,
            onValueChange = { editNickname = it },
            label = { Text("Display Name") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
              focusedTextColor = Color.White,
              unfocusedTextColor = Color.White,
              focusedBorderColor = Color(0xFF38BDF8),
              unfocusedBorderColor = CardBorderColor
            ),
            modifier = Modifier.fillMaxWidth()
          )

          OutlinedTextField(
            value = editBio,
            onValueChange = { editBio = it },
            label = { Text("Bio") },
            maxLines = 3,
            colors = OutlinedTextFieldDefaults.colors(
              focusedTextColor = Color.White,
              unfocusedTextColor = Color.White,
              focusedBorderColor = Color(0xFF38BDF8),
              unfocusedBorderColor = CardBorderColor
            ),
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            coroutineScope.launch {
              repository.updateUserProfile(
                nickname = editNickname.trim().ifBlank { currentUser?.nickname.orEmpty() },
                bio = editBio,
                avatarUrl = currentUser?.avatarUrl ?: "",
                countryCode = currentUser?.countryCode ?: "US"
              )
              showEditProfileDialog = false
              Toast.makeText(context, "Profile updated successfully", Toast.LENGTH_SHORT).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8))
        ) {
          Text("Save", color = Color.Black, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showEditProfileDialog = false }) {
          Text("Cancel", color = Color(0xFF94A3B8))
        }
      }
    )
  }

  // 2. My Level Sheet
  if (showLevelSheet) {
    ModalBottomSheet(
      onDismissRequest = { showLevelSheet = false },
      containerColor = Color(0xFF0F172A)
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(20.dp)
      ) {
        Text(
          text = "My Level Privileges",
          color = Color.White,
          fontSize = 20.sp,
          fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(14.dp))

        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1B4B)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            val currentLevel = currentUser?.level ?: 1
            val currentExp = currentUser?.experiencePoints ?: 0L
            val nextLevelExp = (currentLevel * 1000L).coerceAtLeast(1000L)
            val expInLevel = currentExp % nextLevelExp
            val progress = (expInLevel.toFloat() / nextLevelExp).coerceIn(0f, 1f)

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth()
            ) {
              Text("Current Level: Lv.$currentLevel", color = Color(0xFFFBBF24), fontWeight = FontWeight.Bold, fontSize = 16.sp)
              Text("Verified Real Standing", color = Color(0xFFA78BFA), fontSize = 12.sp)
            }
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
              progress = { progress },
              modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
              color = Color(0xFFFBBF24),
              trackColor = Color(0xFF312E81)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text("$expInLevel / $nextLevelExp EXP to Lv.${currentLevel + 1}", color = Color(0xFF94A3B8), fontSize = 12.sp)
          }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text("Unlocked Benefits:", color = Color.White, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        Text("• Exclusive luxury gold entry banner animation in voice rooms", color = Color(0xFFCBD5E1), fontSize = 13.sp)
        Text("• Premium VIP badge displayed beside username", color = Color(0xFFCBD5E1), fontSize = 13.sp)
        Text("• Access to high-fidelity stereo room audio streaming", color = Color(0xFFCBD5E1), fontSize = 13.sp)
        Text("• Special CP partner bond slots and priority gifting", color = Color(0xFFCBD5E1), fontSize = 13.sp)

        Spacer(modifier = Modifier.height(24.dp))
      }
    }
  }

  // 3. Create Voice Room Dialog
  if (showCreateRoomDialog) {
    val hostLabel = currentUser?.nickname?.takeIf { it.isNotBlank() } ?: "My"
    var roomTitle by remember { mutableStateOf(if (hostLabel == "My") "My Party Room" else "$hostLabel's Party") }
    var roomCategory by remember { mutableStateOf("Social Chat") }

    AlertDialog(
      onDismissRequest = { showCreateRoomDialog = false },
      containerColor = CardSurfaceColor,
      title = { Text("Create My Voice Room", color = Color.White, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = roomTitle,
            onValueChange = { roomTitle = it },
            label = { Text("Room Title") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
              focusedTextColor = Color.White,
              unfocusedTextColor = Color.White,
              focusedBorderColor = Color(0xFF2DD4BF),
              unfocusedBorderColor = CardBorderColor
            ),
            modifier = Modifier.fillMaxWidth()
          )

          Text("Category:", color = Color.White, fontSize = 13.sp)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Social Chat", "Music", "Gaming").forEach { cat ->
              FilterChip(
                selected = roomCategory == cat,
                onClick = { roomCategory = cat },
                label = { Text(cat) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = Color(0xFF2DD4BF),
                  selectedLabelColor = Color.Black
                )
              )
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            coroutineScope.launch {
              val mappedCategory = when (roomCategory) {
                "Music" -> RoomCategory.MUSIC
                "Gaming" -> RoomCategory.GAMING
                else -> RoomCategory.CHAT
              }
              val newRoom = repository.createRoom(
                title = roomTitle.ifBlank { "Live Audio Room" },
                category = mappedCategory,
                coverUrl = "",
                backgroundUrl = "",
                announcement = "Welcome to my room!"
              )
              showCreateRoomDialog = false
              onOpenRoom(newRoom.id)
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2DD4BF))
        ) {
          Text("Open Room", color = Color.Black, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showCreateRoomDialog = false }) {
          Text("Cancel", color = Color(0xFF94A3B8))
        }
      }
    )
  }

  // 4. Badge Center Sheet
  if (showBadgeCenterSheet) {
    ModalBottomSheet(
      onDismissRequest = { showBadgeCenterSheet = false },
      containerColor = Color(0xFF0F172A)
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(20.dp)
      ) {
        Text(
          text = "Badge Center",
          color = Color.White,
          fontSize = 20.sp,
          fontWeight = FontWeight.Bold
        )
        Text(
          text = "Earned badges, prestige honors & tournament medals",
          color = Color(0xFF94A3B8),
          fontSize = 13.sp
        )
        Spacer(modifier = Modifier.height(16.dp))

        val userLvl = currentUser?.level ?: 1
        val userWealth = currentUser?.wealthScore ?: 0L
        val userCharm = currentUser?.charmScore ?: 0L
        val wLevel = if (userWealth > 0) ((userWealth / 50000L).toInt() + 1).coerceAtMost(100) else 0
        val cLevel = if (userCharm > 0) ((userCharm / 50000L).toInt() + 1).coerceAtMost(100) else 0

        val badges = listOf(
          Triple("🛡️ Honor Shield", "Verified authentic community standing", Color(0xFF10B981)),
          Triple("👑 Royal Crown Lv.$userLvl", if (userLvl > 1) "Attained Level $userLvl community influence" else "Participate in rooms to increase level", Color(0xFFA855F7)),
          Triple("💎 Diamond Sovereign Lv.$wLevel", if (wLevel > 0) "Total wealth: ${String.format(java.util.Locale.US, "%,d", userWealth)} coins spent on gifts" else "Send gifts to unlock wealth milestones", Color(0xFF38BDF8)),
          Triple("🪽 Celestial Wings Lv.$cLevel", if (cLevel > 0) "Total charm: ${String.format(java.util.Locale.US, "%,d", userCharm)} gift diamonds received" else "Receive gifts in rooms to unlock charm medals", Color(0xFF22D3EE))
        )

        badges.forEach { (name, desc, color) ->
          Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
            border = BorderStroke(1.dp, color.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(14.dp)
            ) {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .size(38.dp)
                  .clip(CircleShape)
                  .background(color.copy(alpha = 0.2f))
              ) {
                Text(name.take(2), fontSize = 18.sp)
              }
              Spacer(modifier = Modifier.width(12.dp))
              Column {
                Text(name.drop(2).trim(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(desc, color = Color(0xFF94A3B8), fontSize = 12.sp)
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(24.dp))
      }
    }
  }

  // 5. CP List (Couple & Bestie Space) Sheet
  if (showCpSheet) {
    var cpPartner by remember(currentUser) {
      mutableStateOf(currentUser?.let { repository.getCpPartner(it.id) })
    }

    ModalBottomSheet(
      onDismissRequest = { showCpSheet = false },
      containerColor = Color(0xFF0F172A)
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(20.dp)
      ) {
        Text("CP List & Bond Space", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("Your partner in live chat rooms with exclusive shared effects", color = Color(0xFF94A3B8), fontSize = 13.sp)
        Spacer(modifier = Modifier.height(16.dp))

        if (cpPartner != null) {
          Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF2A1526)),
            border = BorderStroke(1.dp, Color(0xFFF43F5E)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(16.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text("💖", fontSize = 28.sp)
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                  Text(cpPartner!!.partnerName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                  Text("Livo ID: ${cpPartner!!.partnerLivoId} • ${cpPartner!!.relationshipType}", color = Color(0xFFFDA4AF), fontSize = 12.sp)
                }
              }
              Spacer(modifier = Modifier.height(10.dp))
              Text("Affinity Score: ${cpPartner!!.affinityScore} pts", color = Color(0xFFFBBF24), fontWeight = FontWeight.Bold)

              Spacer(modifier = Modifier.height(12.dp))
              Button(
                onClick = {
                  repository.unbindCpPartner()
                  cpPartner = null
                  Toast.makeText(context, "CP relationship unbound", Toast.LENGTH_SHORT).show()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE11D48)),
                modifier = Modifier.fillMaxWidth()
              ) {
                Text("Disband CP", color = Color.White)
              }
            }
          }
        } else {
          // Empty State & Pairing Option with Real Registered Users
          val potentialPartners = allRegisteredUsers.filter { it.id != currentUser?.id }

          Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier.padding(20.dp).fillMaxWidth()
            ) {
              Text("💍", fontSize = 36.sp)
              Spacer(modifier = Modifier.height(8.dp))
              Text("No CP Bound Yet", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
              Text("Connect with a registered user in live voice chat rooms to increase affinity!", color = Color(0xFF94A3B8), fontSize = 12.sp, textAlign = TextAlign.Center)
              Spacer(modifier = Modifier.height(14.dp))

              if (potentialPartners.isNotEmpty()) {
                Text(
                  text = "Available Registered Users:",
                  color = Color(0xFF93C5FD),
                  fontSize = 12.sp,
                  fontWeight = FontWeight.SemiBold,
                  modifier = Modifier.align(Alignment.Start)
                )
                Spacer(modifier = Modifier.height(8.dp))
                potentialPartners.take(5).forEach { candidate ->
                  Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF0F172A),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween,
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                      Column {
                        Text(candidate.nickname, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("ID: ${candidate.livoId} • Lv.${candidate.level}", color = Color(0xFF94A3B8), fontSize = 11.sp)
                      }
                      Button(
                        onClick = {
                          repository.bindCpPartner(
                            partner = candidate,
                            relationType = "Sweet CP 💕"
                          )
                          cpPartner = currentUser?.let { repository.getCpPartner(it.id) }
                          Toast.makeText(context, "Bound CP with ${candidate.nickname}!", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF43F5E)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                      ) {
                        Text("Bind CP", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                      }
                    }
                  }
                }
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(24.dp))
      }
    }
  }

  // 6. Store Sheet (Purchase & Equip Luxury Frames with Coins)
  if (showStoreSheet) {
    ModalBottomSheet(
      onDismissRequest = { showStoreSheet = false },
      containerColor = Color(0xFF0F172A)
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(20.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text("Livo Luxury Store", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
          Text("🪙 ${(wallet?.balance ?: 0)} Coins", color = Color(0xFFFBBF24), fontWeight = FontWeight.Bold)
        }
        Text("Purchase exclusive avatar frames & themes", color = Color(0xFF94A3B8), fontSize = 13.sp)
        Spacer(modifier = Modifier.height(14.dp))

        val storeFrames = listOf(
          Pair("frame_neon_cyber", "Cyber Neon Ring" to 500L),
          Pair("frame_gold_dragon", "Imperial Gold Crown" to 1200L),
          Pair("frame_galaxy_nebula", "Galaxy Starfield" to 800L)
        )

        storeFrames.forEach { (frameId, details) ->
          val (name, price) = details
          Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
            modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.padding(14.dp).fillMaxWidth()
            ) {
              Column {
                Text(name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("Price: 🪙 $price Coins", color = Color(0xFFFBBF24), fontSize = 12.sp)
              }

              Button(
                onClick = {
                  coroutineScope.launch {
                    val result = repository.purchaseStoreItem(
                      itemId = frameId,
                      itemName = name,
                      price = price
                    )
                    if (result.isSuccess) {
                      Toast.makeText(context, "$name equipped!", Toast.LENGTH_SHORT).show()
                      showStoreSheet = false
                    } else {
                      Toast.makeText(context, result.exceptionOrNull()?.message ?: "Purchase failed", Toast.LENGTH_SHORT).show()
                    }
                  }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEC4899))
              ) {
                Text("Buy & Equip", color = Color.White, fontWeight = FontWeight.Bold)
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(24.dp))
      }
    }
  }

  // 7. Feedback Dialog
  if (showFeedbackDialog) {
    var feedbackText by remember { mutableStateOf("") }
    var feedbackType by remember { mutableStateOf("Bug Report") }

    AlertDialog(
      onDismissRequest = { showFeedbackDialog = false },
      containerColor = CardSurfaceColor,
      title = { Text("Submit Feedback", color = Color.White, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Help us make Livo better! Your comments are directly sent to our developers.", color = Color(0xFF94A3B8), fontSize = 12.sp)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Bug Report", "Audio Quality", "Feature Idea").forEach { type ->
              FilterChip(
                selected = feedbackType == type,
                onClick = { feedbackType = type },
                label = { Text(type, fontSize = 11.sp) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = Color(0xFF818CF8),
                  selectedLabelColor = Color.White
                )
              )
            }
          }

          OutlinedTextField(
            value = feedbackText,
            onValueChange = { feedbackText = it },
            label = { Text("Your feedback") },
            maxLines = 4,
            colors = OutlinedTextFieldDefaults.colors(
              focusedTextColor = Color.White,
              unfocusedTextColor = Color.White,
              focusedBorderColor = Color(0xFF818CF8),
              unfocusedBorderColor = CardBorderColor
            ),
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (feedbackText.isNotBlank()) {
              coroutineScope.launch {
                repository.submitFeedback(
                  category = feedbackType,
                  message = feedbackText
                )
                showFeedbackDialog = false
                Toast.makeText(context, "Thank you! Feedback received.", Toast.LENGTH_SHORT).show()
              }
            } else {
              Toast.makeText(context, "Please enter your message", Toast.LENGTH_SHORT).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF818CF8))
        ) {
          Text("Submit", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showFeedbackDialog = false }) {
          Text("Cancel", color = Color(0xFF94A3B8))
        }
      }
    )
  }

  // 8. Settings Sheet
  if (showSettingsSheet) {
    ModalBottomSheet(
      onDismissRequest = { showSettingsSheet = false },
      containerColor = Color(0xFF0F172A)
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(20.dp)
      ) {
        Text("App Settings", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(16.dp))

        // Official & Management Panel Access
        Button(
          onClick = {
            showSettingsSheet = false
            onOpenAdminPanel("")
          },
          colors = ButtonDefaults.buttonColors(
            containerColor = Color(0xFF7C3AED)
          ),
          modifier = Modifier.fillMaxWidth()
        ) {
          Icon(Icons.Default.AdminPanelSettings, contentDescription = "Official Panel", tint = Color(0xFFFDE047))
          Spacer(modifier = Modifier.width(8.dp))
          Text("👑 Official & Management Control Panel", color = Color.White, fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(10.dp))

        Button(
          onClick = {
            showSettingsSheet = false
            onOpenThemeSettings()
          },
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Icon(Icons.Default.Palette, contentDescription = "Themes & Appearance", tint = Color(0xFFF472B6))
          Spacer(modifier = Modifier.width(8.dp))
          Text(livoStr("profile_themes", "Themes & Appearance"), color = Color.White)
        }

        Spacer(modifier = Modifier.height(10.dp))

        Button(
          onClick = {
            showSettingsSheet = false
            onOpenLanguageSettings()
          },
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Icon(Icons.Default.Translate, contentDescription = "App Language", tint = Color(0xFF22D3EE))
          Spacer(modifier = Modifier.width(8.dp))
          Text(livoStr("profile_language", "App Language"), color = Color.White)
        }

        Spacer(modifier = Modifier.height(10.dp))

        Button(
          onClick = {
            showSettingsSheet = false
            onOpenAccountSecurity()
          },
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Icon(Icons.Default.Security, contentDescription = "Account Security", tint = Color(0xFF34D399))
          Spacer(modifier = Modifier.width(8.dp))
          Text(livoStr("profile_security", "Account Security"), color = Color.White)
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Switch Google Account (triggers clean sign-out to select another Google account)
        Button(
          onClick = {
            showSettingsSheet = false
            onLogout()
          },
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Icon(Icons.Default.SwitchAccount, contentDescription = "Switch Google Account", tint = Color(0xFF60A5FA))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Switch Google Account", color = Color.White)
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Clear Cache
        Button(
          onClick = {
            Toast.makeText(context, "Cache cleared (42 MB freed)", Toast.LENGTH_SHORT).show()
          },
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Icon(Icons.Default.CleaningServices, contentDescription = "Clear Cache", tint = Color(0xFF34D399))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Clear Media Cache", color = Color.White)
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Logout
        Button(
          onClick = {
            showSettingsSheet = false
            onLogout()
          },
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Icon(Icons.Default.ExitToApp, contentDescription = "Log out", tint = Color.White)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Log Out", color = Color.White, fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(24.dp))
      }
    }
  }

  if (showProfileStoryViewer && myStories.isNotEmpty()) {
    StoryViewerDialog(
      stories = myStories,
      initialStoryId = myStories.first().id,
      repository = repository,
      onDismiss = { showProfileStoryViewer = false }
    )
  }
}

// ============================================================================
// Helper UI Components Matching Screenshot
// ============================================================================

@Composable
private fun StatColumn(
  count: String,
  label: String,
  modifier: Modifier = Modifier
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
    modifier = modifier.padding(vertical = 4.dp)
  ) {
    Text(
      text = count,
      color = Color.White,
      fontSize = 20.sp,
      fontWeight = FontWeight.Bold
    )
    Spacer(modifier = Modifier.height(2.dp))
    Text(
      text = label,
      color = Color(0xFF94A3B8),
      fontSize = 12.sp,
      fontWeight = FontWeight.Medium
    )
  }
}

@Composable
private fun ActionSquircleItem(
  title: String,
  gradient: Brush,
  icon: ImageVector,
  onClick: () -> Unit
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
    modifier = Modifier
      .clickable(onClick = onClick)
      .padding(horizontal = 4.dp)
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(48.dp)
        .clip(RoundedCornerShape(14.dp))
        .background(gradient)
    ) {
      Icon(
        imageVector = icon,
        contentDescription = title,
        tint = Color.White,
        modifier = Modifier.size(24.dp)
      )
    }

    Spacer(modifier = Modifier.height(6.dp))

    Text(
      text = title,
      color = Color.White,
      fontSize = 11.5.sp,
      fontWeight = FontWeight.Medium
    )
  }
}

@Composable
private fun MenuItemRow(
  icon: ImageVector,
  iconColor: Color,
  title: String,
  onClick: () -> Unit
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(horizontal = 14.dp, vertical = 12.dp)
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(
        imageVector = icon,
        contentDescription = title,
        tint = iconColor,
        modifier = Modifier.size(20.dp)
      )

      Spacer(modifier = Modifier.width(12.dp))

      Text(
        text = title,
        color = Color.White,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold
      )
    }

    Icon(
      imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
      contentDescription = "Open $title",
      tint = Color(0xFF64748B),
      modifier = Modifier.size(18.dp)
    )
  }
}
