package com.example.ui.screens.profile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.data.repository.ManagerAssetsEngine.StoreCategory
import com.example.data.repository.equipChatBubble
import com.example.data.repository.observeAdminBadgeConfig
import com.example.data.repository.observeAllProfileCards
import com.example.ui.screens.reels.LivoMediaThumbnailImage
import com.example.ui.components.*
import com.example.ui.localization.livoStr
import com.example.ui.screens.home.CreateRoomDialog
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
  val themeState = LocalLivoThemeState.current
  val currentUser by repository.currentUser.collectAsState()
  val userId = currentUser?.id.orEmpty()
  val wallet by repository.observeWallet(userId).collectAsState(initial = null)
  val activeVipLevel by repository.vip.observeActiveVipLevel(userId).collectAsState(initial = 0)
  val userPanels by repository.enterprise.observePanelsForUser(userId).collectAsState(initial = emptyList())
  val nowMillis = System.currentTimeMillis()
  val activeAssignedPanels = remember(userPanels, nowMillis) {
    userPanels.filter { it.status == "ACTIVE" && (it.expiresAt <= 0L || it.expiresAt > nowMillis) }
  }
  val canAccessEnterprisePanel = remember(currentUser, activeAssignedPanels) {
    val u = currentUser
    u != null && (
      u.isSuperOfficialAdmin() ||
        u.role == UserRole.OFFICIAL ||
        activeAssignedPanels.isNotEmpty() ||
        u.role.levelPriority >= UserRole.SUPER_COIN_RESELLER.levelPriority
      )
  }

  // Real statistics from database
  val followingCount by repository.observeFollowingCount(userId).collectAsState(initial = 0)
  val followersCount by repository.observeFollowersCount(userId).collectAsState(initial = 0)
  val myRoom by repository.observeUserRoom(userId).collectAsState(initial = null)
  val myStories by repository.observeUserStories(userId).collectAsState(initial = emptyList())
  val levelProgress by repository.charmWealthLevels
    .observeUserProgress(userId)
    .collectAsState(initial = UserLevelProgressEntity(userId = userId))
  val activeCouple by repository.coupleAndMentions
    .observeActiveCoupleForUser(userId)
    .collectAsState(initial = null)
  val cpRequests by repository.coupleAndMentions
    .observeRequestsForUser(userId)
    .collectAsState(initial = emptyList())
  val pendingCpCount = remember(cpRequests, userId) {
    cpRequests.count { it.receiverId == userId && it.status == "PENDING" }
  }
  val myBadgeAssignments by repository.managerAssets
    .observeUserBadges(userId)
    .collectAsState(initial = emptyList())
  val allCustomBadges by repository.managerAssets
    .observeAllBadges()
    .collectAsState(initial = emptyList())
  val storeCatalog by repository.managerAssets
    .observeUnifiedStoreCatalog()
    .collectAsState(initial = emptyList())
  val userDecorations by repository.managerAssets
    .observeUserDecorations(userId)
    .collectAsState(initial = emptyList())
  val adminBadgeCfg by repository.managerAssets
    .observeAdminBadgeConfig()
    .collectAsState(initial = AdminBadgeConfigEntity())
  val allProfileCards by repository.managerAssets
    .observeAllProfileCards()
    .collectAsState(initial = emptyList())
  val allBubbles by repository.managerAssets
    .observeAllBubbles()
    .collectAsState(initial = emptyList())
  val cpLevelDesign by remember(activeCouple?.coupleLevel) {
    repository.cp.observeCpLevelDesign(activeCouple?.coupleLevel ?: 1)
  }.collectAsState(initial = null)
  val allCpHearts by repository.cp.observeAllCpHearts().collectAsState(initial = emptyList())

  val equippedProfileCard = remember(allProfileCards, currentUser?.equippedProfileCardId) {
    val cardId = currentUser?.equippedProfileCardId.orEmpty()
    if (cardId.isBlank()) null else allProfileCards.firstOrNull { it.cardId == cardId }
  }
  val selectedCpHeart = remember(allCpHearts, cpLevelDesign, activeCouple?.coupleLevel) {
    val level = activeCouple?.coupleLevel ?: 1
    val designHeartId = cpLevelDesign?.heartId.orEmpty()
    if (designHeartId.isNotBlank()) allCpHearts.firstOrNull { it.heartId == designHeartId }
    else allCpHearts.firstOrNull { h ->
      h.isEnabled && h.assignedLevelsCsv.split(",").any { it.trim().toIntOrNull() == level }
    }
  }

  // Interactive Sheets & Dialog States
  var showEditProfileDialog by remember { mutableStateOf(false) }
  var showLevelSheet by remember { mutableStateOf(false) }
  var showCreateRoomDialog by remember { mutableStateOf(false) }
  var showBadgeCenterSheet by remember { mutableStateOf(false) }
  var showStoreSheet by remember { mutableStateOf(false) }
  var showMyBubblesSheet by remember { mutableStateOf(false) }
  var showFeedbackDialog by remember { mutableStateOf(false) }
  var showSettingsSheet by remember { mutableStateOf(false) }
  var showProfileStoryViewer by remember { mutableStateOf(false) }
  val mutualFriends by repository.observeMutualFriends().collectAsState(initial = emptyList())
  val agencies by repository.observeAgencies().collectAsState(initial = emptyList())
  var myAgencyMembership by remember(userId) { mutableStateOf<AgencyMemberEntity?>(null) }
  LaunchedEffect(userId, agencies) {
    myAgencyMembership = if (userId.isNotBlank()) repository.getUserAgencyMembership(userId) else null
  }
  val myAgency = remember(agencies, myAgencyMembership, userId) {
    agencies.firstOrNull { it.ownerId == userId || it.id == myAgencyMembership?.agencyId }
  }
  val allReels by repository.reels.collectAsState()
  val myLivoPosts = remember(allReels, userId) {
    allReels.filter { it.creatorId == userId }
  }
  var myReelToDelete by remember { mutableStateOf<ReelEntity?>(null) }
  var pendingAvatarUri by remember { mutableStateOf<Uri?>(null) }
  var isUploadingAvatar by remember { mutableStateOf(false) }

  // Zero-permission Photo Picker for avatar update -> opens ImageCropDialog
  val photoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      pendingAvatarUri = uri
    }
  }

  val cardBg = themeState.cardColor
  val elevatedBg = themeState.elevatedCardColor
  val borderColor = themeState.borderColor
  val textPrimaryColor = MaterialTheme.colorScheme.onSurface
  val textSecondaryColor = MaterialTheme.colorScheme.onSurfaceVariant

  val countryDisplay = remember(currentUser?.countryCode, currentUser?.countryName, currentUser?.countryFlag) {
    val flag = currentUser?.countryFlag?.takeIf { it.isNotBlank() }
    val name = currentUser?.countryName?.takeIf { it.isNotBlank() }
    val fallback = LivoCountries.findByCode(currentUser?.countryCode ?: "")
    when {
      flag != null && name != null -> "$flag $name"
      fallback != null -> "${fallback.flag} ${fallback.name}"
      else -> currentUser?.countryCode.orEmpty()
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(themeState.screenContainerColor)
  ) {
    // Subtle header backdrop only in default Dark mode without custom wallpaper
    if (!themeState.isLightMode && !themeState.hasCustomWallpaper) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(220.dp)
      ) {
        Image(
          painter = painterResource(id = R.drawable.bg_profile_celestial),
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize()
        )
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                colors = listOf(
                  Color.Transparent,
                  Color(0x99060714),
                  themeState.backgroundStart
                ),
                startY = 60f
              )
            )
        )
      }
    }

    LazyColumn(
      contentPadding = PaddingValues(top = 12.dp, bottom = 72.dp),
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
    ) {
      // User Profile Header (wrapped in equipped ProfileCard decoration if active)
      item {
        ProfileCardDecorationOverlay(
          card = equippedProfileCard,
          modifier = Modifier.padding(horizontal = if (equippedProfileCard != null) 14.dp else 0.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = if (equippedProfileCard != null) 14.dp else 0.dp)
          ) {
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
              modifier = Modifier.size(94.dp)
            ) {
              Box(
                modifier = storyRingModifier
                  .align(Alignment.Center)
                  .clickable(enabled = !isUploadingAvatar) {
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
                UserAvatar(
                  photoUrl = currentUser?.avatarUrl,
                  frameUrl = currentUser?.activeFrameUrl,
                  equippedFrameId = currentUser?.equippedFrameId ?: "frame_none",
                  size = 84.dp
                )
                if (isUploadingAvatar) {
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                      .size(84.dp)
                      .clip(CircleShape)
                      .background(Color.Black.copy(alpha = 0.55f))
                  ) {
                    CircularProgressIndicator(color = LivoGold, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                  }
                }
              }

              if (activeCouple != null && activeCouple!!.status.equals("ACTIVE", true)) {
                CompactCpProfileBadge(
                  relationship = activeCouple,
                  levelDesign = cpLevelDesign,
                  onClick = onOpenCpDetails,
                  modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = 6.dp)
                )
              }

              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .offset(x = 2.dp, y = 2.dp)
                  .size(26.dp)
                  .clip(CircleShape)
                  .background(elevatedBg)
                  .border(1.5.dp, Color(0xFF38BDF8), CircleShape)
                  .clickable(enabled = !isUploadingAvatar) {
                    photoPickerLauncher.launch(
                      PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                  }
              ) {
                Icon(
                  imageVector = Icons.Default.Edit,
                  contentDescription = "Change Avatar",
                  tint = textPrimaryColor,
                  modifier = Modifier.size(13.dp)
                )
              }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.Center
            ) {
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
                    text = currentUser?.nickname.orEmpty(),
                    color = vipNameColor(activeVipLevel, textPrimaryColor),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  if (adminBadgeCfg.showInProfile && currentUser != null) {
                    Spacer(modifier = Modifier.width(5.dp))
                    AdminBadge(
                      role = currentUser!!.role,
                      badgeConfig = adminBadgeCfg,
                      size = 20.dp
                    )
                  }
                  if (activeVipLevel > 0) {
                    Spacer(modifier = Modifier.width(6.dp))
                    VipBadgePill(vipLevel = activeVipLevel, compact = true)
                  }
                }

                IconButton(
                  onClick = { showEditProfileDialog = true },
                  modifier = Modifier.size(34.dp)
                ) {
                  Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edit Profile",
                    tint = textPrimaryColor,
                    modifier = Modifier.size(17.dp)
                  )
                }
              }

            if (countryDisplay.isNotBlank()) {
              Spacer(modifier = Modifier.height(3.dp))
              Text(
                text = countryDisplay,
                color = textSecondaryColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
              )
            }

            Spacer(modifier = Modifier.height(5.dp))

            // Badges Row (CP Level shown ONLY if active couple exists)
            LazyRow(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              if (activeCouple != null) {
                item {
                  CpLevelBadge(
                    cpLevel = activeCouple!!.coupleLevel,
                    compact = true,
                    modifier = Modifier.clickable { onOpenCpDetails() }
                  )
                }
              }

              item {
                val wealthSpec = repository.charmWealthLevels.tierPaletteForLevel(levelProgress.wealthLevel, "WEALTH")
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = Color(wealthSpec.primaryColorHex).copy(alpha = 0.22f),
                  border = BorderStroke(0.8.dp, Color(wealthSpec.secondaryColorHex)),
                  modifier = Modifier
                    .height(20.dp)
                    .clickable { showLevelSheet = true }
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 6.dp)
                  ) {
                    Text(wealthSpec.badgeIcon, fontSize = 9.sp)
                    Text(
                      text = "W.${levelProgress.wealthLevel}",
                      color = textPrimaryColor,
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
                  color = Color(charmSpec.primaryColorHex).copy(alpha = 0.22f),
                  border = BorderStroke(0.8.dp, Color(charmSpec.secondaryColorHex)),
                  modifier = Modifier
                    .height(20.dp)
                    .clickable { showLevelSheet = true }
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 6.dp)
                  ) {
                    Text(charmSpec.badgeIcon, fontSize = 9.sp)
                    Text(
                      text = "C.${levelProgress.charmLevel}",
                      color = textPrimaryColor,
                      fontSize = 10.sp,
                      fontWeight = FontWeight.Bold
                    )
                  }
                }
              }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Real Livo ID with Copy Icon
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable {
                  val idToCopy = currentUser?.livoId ?: 0L
                  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                  clipboard.setPrimaryClip(ClipData.newPlainText("Livo ID", idToCopy.toString()))
                  Toast.makeText(context, "ID copied: $idToCopy", Toast.LENGTH_SHORT).show()
                }
            ) {
              Text(
                text = "ID:${currentUser?.livoId ?: ""}",
                color = LivoCyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
              )
              Spacer(modifier = Modifier.width(4.dp))
              Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = "Copy ID",
                tint = LivoCyan,
                modifier = Modifier.size(13.dp)
              )
            }

            if (myBadgeAssignments.isNotEmpty()) {
              Spacer(modifier = Modifier.height(6.dp))
              val badgeMap = remember(allCustomBadges) { allCustomBadges.associateBy { it.badgeId } }
              LazyRow(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("profile_user_id_badges_row")
              ) {
                items(myBadgeAssignments, key = { it.badgeId }) { assign ->
                  val b = badgeMap[assign.badgeId]
                  if (b != null) {
                    Surface(
                      shape = RoundedCornerShape(10.dp),
                      color = elevatedBg,
                      border = BorderStroke(0.8.dp, LivoGold.copy(alpha = 0.55f))
                    ) {
                      Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                      ) {
                        if (b.imageUrl.isNotBlank()) {
                          LivoMediaImage(
                            model = b.imageUrl,
                            contentDescription = b.name,
                            modifier = Modifier
                              .size(16.dp)
                              .clip(CircleShape)
                          )
                        } else {
                          Text(b.iconEmoji, fontSize = 12.sp)
                        }
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                          text = b.name,
                          color = textPrimaryColor,
                          fontSize = 10.5.sp,
                          fontWeight = FontWeight.SemiBold,
                          maxLines = 1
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

        // Gender, DOB, Mutual Friends, Agency & Decorations Strip
        val activeDecorationsCount = remember(userDecorations, nowMillis) {
          userDecorations.count { it.expiresAt <= 0L || it.expiresAt > nowMillis }
        }
        val cleanGender = currentUser?.gender?.takeIf { it.isNotBlank() && !it.equals("unspecified", true) }
        val cleanDob = currentUser?.dateOfBirth?.takeIf { it.isNotBlank() }
        if (cleanGender != null || cleanDob != null || myAgency != null || mutualFriends.isNotEmpty() || activeDecorationsCount > 0) {
          Spacer(modifier = Modifier.height(10.dp))
          LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            if (cleanGender != null) {
              item {
                Surface(shape = RoundedCornerShape(10.dp), color = cardBg, border = BorderStroke(0.7.dp, borderColor)) {
                  Text(
                    text = "Gender: $cleanGender",
                    color = textSecondaryColor,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                  )
                }
              }
            }
            if (cleanDob != null) {
              item {
                val dobVisibility = if (currentUser?.showDobPublicly == true) "Public" else "Private"
                Surface(shape = RoundedCornerShape(10.dp), color = cardBg, border = BorderStroke(0.7.dp, borderColor)) {
                  Text(
                    text = "DOB: $cleanDob ($dobVisibility)",
                    color = textSecondaryColor,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                  )
                }
              }
            }
            item {
              Surface(shape = RoundedCornerShape(10.dp), color = cardBg, border = BorderStroke(0.7.dp, LivoCyan.copy(alpha = 0.4f))) {
                Text(
                  text = "Mutual Friends: ${mutualFriends.size}",
                  color = LivoCyan,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.SemiBold,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
              }
            }
            if (myAgency != null) {
              item {
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = cardBg,
                  border = BorderStroke(0.7.dp, LivoGold.copy(alpha = 0.45f)),
                  modifier = Modifier.clickable { onOpenAgency() }
                ) {
                  Text(
                    text = "Agency: ${myAgency.name} (#${myAgency.agencyCode})",
                    color = LivoGold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                  )
                }
              }
            }
            if (activeDecorationsCount > 0) {
              item {
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = cardBg,
                  border = BorderStroke(0.7.dp, Color(0xFFA855F7).copy(alpha = 0.5f)),
                  modifier = Modifier.clickable { onOpenBackpack() }
                ) {
                  Text(
                    text = "✨ $activeDecorationsCount Decorations",
                    color = Color(0xFFC084FC),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                  )
                }
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(14.dp))
      }

      // 4-Column Horizontal Statistics
      item {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          StatColumn(count = "$followingCount", label = "Following", modifier = Modifier.weight(1f))
          Box(modifier = Modifier.width(0.8.dp).height(26.dp).background(borderColor))
          StatColumn(count = "$followersCount", label = "Fans", modifier = Modifier.weight(1f))
          Box(modifier = Modifier.width(0.8.dp).height(26.dp).background(borderColor))
          StatColumn(count = "${mutualFriends.size}", label = "Friends", modifier = Modifier.weight(1f))
          Box(modifier = Modifier.width(0.8.dp).height(26.dp).background(borderColor))
          StatColumn(count = "${currentUser?.visitorsCount ?: 0}", label = "Visitors", modifier = Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(14.dp))
      }

      // Action Cards (My Level, My Wallet, My Agency, My Room)
      item {
        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = cardBg),
          border = BorderStroke(1.dp, borderColor),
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
            ActionSquircleItem(
              title = "My Level",
              gradient = Brush.verticalGradient(listOf(Color(0xFF6366F1), Color(0xFF4338CA))),
              icon = Icons.Default.Shield,
              onClick = { showLevelSheet = true }
            )
            ActionSquircleItem(
              title = "My Wallet",
              gradient = Brush.verticalGradient(listOf(Color(0xFF38BDF8), Color(0xFF0284C7))),
              icon = Icons.Default.AccountBalanceWallet,
              onClick = onOpenWallet
            )
            ActionSquircleItem(
              title = "My Agency",
              gradient = Brush.verticalGradient(listOf(Color(0xFFA855F7), Color(0xFF7E22CE))),
              icon = Icons.Default.Groups,
              onClick = onOpenAgency
            )
            ActionSquircleItem(
              title = "My Room",
              gradient = Brush.verticalGradient(listOf(Color(0xFF2DD4BF), Color(0xFF0F766E))),
              icon = Icons.Default.Home,
              onClick = {
                coroutineScope.launch {
                  val res = repository.openOrCreateMyRoom()
                  res.onSuccess { room ->
                    onOpenRoom(room.id)
                  }.onFailure { err ->
                    if (err.message == "CREATE_MY_ROOM_REQUIRED") {
                      showCreateRoomDialog = true
                    } else {
                      Toast.makeText(context, err.message ?: "Unable to open My Room", Toast.LENGTH_SHORT).show()
                    }
                  }
                }
              }
            )
          }
        }

        Spacer(modifier = Modifier.height(12.dp))
      }

      // Active Couple Card + Assigned Badges (Charm & Wealth level cards moved inside My Level sheet)
      item {
        Column(
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
        ) {
          if (activeCouple != null && activeCouple!!.status.equals("ACTIVE", true)) {
            FullCpRelationshipCard(
              relationship = activeCouple,
              levelDesign = cpLevelDesign,
              customHeart = selectedCpHeart,
              onClick = onOpenCpDetails
            )
          }
          Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = cardBg),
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
                if (rel.partnerOneId == userId) rel.partnerTwoName else rel.partnerOneName
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = if (partnerName != null) "💞 ${activeCouple?.relationshipTitle}: $partnerName" else "💖 Couple (CP) Space",
                  color = textPrimaryColor,
                  fontWeight = FontWeight.Bold,
                  fontSize = 13.5.sp
                )
                Text(
                  text = if (activeCouple != null) "CP Lv.${activeCouple?.coupleLevel} • ${activeCouple?.couplePoints} shared pts"
                  else if (pendingCpCount > 0) "$pendingCpCount pending CP request(s) waiting"
                  else "Search Livo ID to bind a Couple (50,000 Coins)",
                  color = if (pendingCpCount > 0) LivoGold else textSecondaryColor,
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
        }

        Spacer(modifier = Modifier.height(12.dp))
      }

      // Menu List Container 2A (VIP Center, Badge Center, CP List)
      item {
        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = cardBg),
          border = BorderStroke(1.dp, borderColor),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            MenuItemRow(
              icon = Icons.Default.WorkspacePremium,
              iconColor = Color(0xFFFBBF24),
              title = if (activeVipLevel > 0) "VIP Center (VIP $activeVipLevel)" else "VIP Center",
              onClick = onOpenVipCenter
            )

            HorizontalDivider(color = borderColor, thickness = 0.7.dp)

            MenuItemRow(
              icon = Icons.Default.Shield,
              iconColor = Color(0xFFA855F7),
              title = "Badge Center",
              onClick = { showBadgeCenterSheet = true }
            )

            HorizontalDivider(color = borderColor, thickness = 0.7.dp)

            MenuItemRow(
              icon = Icons.Default.Favorite,
              iconColor = LivoRose,
              title = "CP List",
              onClick = onOpenCpDetails
            )
          }
        }

        Spacer(modifier = Modifier.height(12.dp))
      }

      // MY ASSIGNED PANELS (Only shown when user holds active Enterprise panels)
      if (activeAssignedPanels.isNotEmpty()) {
        item {
          Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = cardBg),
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
                  color = LivoGold,
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.ExtraBold,
                  letterSpacing = 0.8.sp
                )
                Text(
                  text = "${activeAssignedPanels.size} Active",
                  color = SpeakingGreen,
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
                  color = elevatedBg,
                  border = BorderStroke(0.8.dp, borderColor),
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
                        tint = LivoGold,
                        modifier = Modifier.size(20.dp)
                      )
                      Spacer(modifier = Modifier.width(10.dp))
                      Column {
                        Text(
                          text = pType?.displayName ?: pnl.panelType,
                          color = textPrimaryColor,
                          fontSize = 13.5.sp,
                          fontWeight = FontWeight.Bold
                        )
                        Text(
                          text = "L${pnl.hierarchyLevel} • ${pnl.panelId} • $expiryLabel",
                          color = textSecondaryColor,
                          fontSize = 10.5.sp
                        )
                      }
                    }
                    Icon(
                      imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                      contentDescription = "Open Panel",
                      tint = LivoGold,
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
          colors = CardDefaults.cardColors(containerColor = cardBg),
          border = BorderStroke(1.dp, borderColor),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            MenuItemRow(
              icon = Icons.Default.Backpack,
              iconColor = Color(0xFF38BDF8),
              title = "Backpack",
              onClick = onOpenBackpack
            )

            HorizontalDivider(color = borderColor, thickness = 0.7.dp)

            MenuItemRow(
              icon = Icons.Default.ChatBubble,
              iconColor = LivoCyan,
              title = "My Bubbles",
              onClick = { showMyBubblesSheet = true }
            )

            HorizontalDivider(color = borderColor, thickness = 0.7.dp)

            MenuItemRow(
              icon = Icons.Default.ShoppingBag,
              iconColor = Color(0xFFEC4899),
              title = "Store",
              onClick = { showStoreSheet = true }
            )

            HorizontalDivider(color = borderColor, thickness = 0.7.dp)

            MenuItemRow(
              icon = Icons.Default.Share,
              iconColor = Color(0xFF34D399),
              title = "Share Livo",
              onClick = {
                val sendIntent = Intent().apply {
                  action = Intent.ACTION_SEND
                  putExtra(
                    Intent.EXTRA_TEXT,
                    "Join me on Livo Voice Chat! Livo ID: ${currentUser?.livoId ?: ""} https://livo.live/u/${currentUser?.livoId ?: ""}"
                  )
                  type = "text/plain"
                }
                context.startActivity(Intent.createChooser(sendIntent, "Share Livo"))
              }
            )

            HorizontalDivider(color = borderColor, thickness = 0.7.dp)

            MenuItemRow(
              icon = Icons.Default.ChatBubbleOutline,
              iconColor = Color(0xFF818CF8),
              title = "Feedback",
              onClick = { showFeedbackDialog = true }
            )

            HorizontalDivider(color = borderColor, thickness = 0.7.dp)

            MenuItemRow(
              icon = Icons.Default.Settings,
              iconColor = Color(0xFF60A5FA),
              title = livoStr("profile_settings", "Setting"),
              onClick = { showSettingsSheet = true }
            )
          }
        }

        Spacer(modifier = Modifier.height(12.dp))
      }

      // User's Own Uploaded LIVO Posts (with owner-only Delete)
      if (myLivoPosts.isNotEmpty()) {
        item {
          Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = cardBg),
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp)
          ) {
            Column(
              verticalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.padding(14.dp)
            ) {
              Text(
                text = "My LIVO Posts (${myLivoPosts.size})",
                color = textPrimaryColor,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
              )
              LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(myLivoPosts, key = { it.id }) { post ->
                  Box(
                    modifier = Modifier
                      .width(104.dp)
                      .height(144.dp)
                      .clip(RoundedCornerShape(12.dp))
                      .background(elevatedBg)
                  ) {
                    LivoMediaThumbnailImage(
                      thumbnailUrl = post.thumbnailUrl.ifBlank { post.videoUri },
                      fallbackDrawableName = post.coverDrawableName,
                      contentDescription = post.caption,
                      modifier = Modifier.fillMaxSize()
                    )
                    IconButton(
                      onClick = { myReelToDelete = post },
                      modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(34.dp)
                    ) {
                      Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.65f)) {
                        Icon(
                          imageVector = Icons.Default.DeleteOutline,
                          contentDescription = "Delete LIVO",
                          tint = Color(0xFFF43F5E),
                          modifier = Modifier.padding(5.dp).size(16.dp)
                        )
                      }
                    }
                    if (post.caption.isNotBlank()) {
                      Text(
                        text = post.caption,
                        color = Color.White,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                          .align(Alignment.BottomStart)
                          .fillMaxWidth()
                          .background(Color.Black.copy(alpha = 0.55f))
                          .padding(horizontal = 6.dp, vertical = 4.dp)
                      )
                    }
                  }
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(16.dp))
        }
      }
    }
  }

  if (myReelToDelete != null) {
    val deletingPost = myReelToDelete!!
    AlertDialog(
      onDismissRequest = { myReelToDelete = null },
      containerColor = elevatedBg,
      title = { Text("Delete LIVO Post?", color = textPrimaryColor, fontWeight = FontWeight.Bold) },
      text = {
        Text(
          "This will permanently remove \"${deletingPost.caption.ifBlank { "this post" }}\" from your profile and the LIVO feed.",
          color = textSecondaryColor,
          fontSize = 13.sp
        )
      },
      confirmButton = {
        Button(
          onClick = {
            val targetId = deletingPost.id
            myReelToDelete = null
            coroutineScope.launch {
              val res = repository.deleteOwnReel(targetId)
              Toast.makeText(context, res.fold({ "LIVO post deleted" }, { it.message ?: "Delete failed" }), Toast.LENGTH_SHORT).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF43F5E)),
          modifier = Modifier.heightIn(min = 48.dp)
        ) {
          Text("Delete", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { myReelToDelete = null }) {
          Text("Cancel", color = textSecondaryColor)
        }
      }
    )
  }

  // Crop + Upload Avatar Flow
  if (pendingAvatarUri != null) {
    ImageCropDialog(
      sourceUri = pendingAvatarUri!!,
      title = "Crop Profile Picture",
      isCircularPreview = true,
      aspectRatio = 1f,
      onCropped = { croppedUri ->
        pendingAvatarUri = null
        isUploadingAvatar = true
        coroutineScope.launch {
          val res = repository.uploadAndSaveProfileAvatar(croppedUri)
          isUploadingAvatar = false
          res.onSuccess {
            Toast.makeText(context, "Profile picture updated!", Toast.LENGTH_SHORT).show()
          }.onFailure { err ->
            Toast.makeText(context, err.message ?: "Avatar upload failed", Toast.LENGTH_LONG).show()
          }
        }
      },
      onDismiss = { pendingAvatarUri = null }
    )
  }

  // 1. Edit Profile Dialog (Name, Bio, Gender, Date of Birth, Visibility, & Country)
  if (showEditProfileDialog) {
    var editNickname by remember { mutableStateOf(currentUser?.nickname.orEmpty()) }
    var editBio by remember { mutableStateOf(currentUser?.bio ?: "") }
    var editGender by remember { mutableStateOf(currentUser?.gender?.takeIf { it.isNotBlank() } ?: "unspecified") }
    var editDob by remember { mutableStateOf(currentUser?.dateOfBirth ?: "") }
    var editShowDobPublicly by remember { mutableStateOf(currentUser?.showDobPublicly ?: false) }
    var selectedCountry by remember(currentUser) {
      mutableStateOf(
        LivoCountries.findByCode(currentUser?.countryCode ?: "")
          ?: currentUser?.countryName?.takeIf { it.isNotBlank() }?.let {
            LivoCountry(currentUser?.countryCode ?: "", it, currentUser?.countryFlag ?: "")
          }
      )
    }
    var showCountryPicker by remember { mutableStateOf(false) }

    AlertDialog(
      onDismissRequest = { showEditProfileDialog = false },
      containerColor = elevatedBg,
      title = {
        Text("Edit Profile", color = textPrimaryColor, fontWeight = FontWeight.Bold)
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = editNickname,
            onValueChange = { editNickname = it },
            label = { Text("Display Name") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
              focusedTextColor = textPrimaryColor,
              unfocusedTextColor = textPrimaryColor,
              focusedBorderColor = Color(0xFF38BDF8),
              unfocusedBorderColor = borderColor
            ),
            modifier = Modifier.fillMaxWidth()
          )

          OutlinedTextField(
            value = editBio,
            onValueChange = { editBio = it },
            label = { Text("Bio") },
            maxLines = 2,
            colors = OutlinedTextFieldDefaults.colors(
              focusedTextColor = textPrimaryColor,
              unfocusedTextColor = textPrimaryColor,
              focusedBorderColor = Color(0xFF38BDF8),
              unfocusedBorderColor = borderColor
            ),
            modifier = Modifier.fillMaxWidth()
          )

          Text("Gender", color = textSecondaryColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf("Male", "Female", "Other", "unspecified")) { gOpt ->
              FilterChip(
                selected = editGender.equals(gOpt, ignoreCase = true),
                onClick = { editGender = gOpt },
                label = { Text(if (gOpt == "unspecified") "Hidden" else gOpt, fontSize = 11.sp) }
              )
            }
          }

          OutlinedTextField(
            value = editDob,
            onValueChange = { editDob = it },
            label = { Text("Date of Birth (YYYY-MM-DD)") },
            placeholder = { Text("e.g. 2000-05-14") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
              focusedTextColor = textPrimaryColor,
              unfocusedTextColor = textPrimaryColor,
              focusedBorderColor = Color(0xFF38BDF8),
              unfocusedBorderColor = borderColor
            ),
            modifier = Modifier.fillMaxWidth()
          )

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
          ) {
            Text("Show Birthday Publicly", color = textPrimaryColor, fontSize = 12.5.sp)
            Switch(
              checked = editShowDobPublicly,
              onCheckedChange = { editShowDobPublicly = it }
            )
          }

          Surface(
            shape = RoundedCornerShape(12.dp),
            color = cardBg,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier
              .fillMaxWidth()
              .clickable { showCountryPicker = true }
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.padding(14.dp)
            ) {
              Text(
                text = selectedCountry?.let { "${it.flag} ${it.name}" } ?: "Select Country *",
                color = textPrimaryColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
              )
              Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = textSecondaryColor)
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val cleanName = editNickname.trim()
            if (cleanName.isBlank()) {
              Toast.makeText(context, "Name cannot be empty", Toast.LENGTH_SHORT).show()
              return@Button
            }
            val country = selectedCountry
            if (country == null) {
              Toast.makeText(context, "Please select a country", Toast.LENGTH_SHORT).show()
              return@Button
            }
            coroutineScope.launch {
              repository.updateUserProfile(
                nickname = cleanName,
                bio = editBio,
                avatarUrl = currentUser?.avatarUrl ?: "",
                countryCode = country.code,
                countryName = country.name,
                countryFlag = country.flag,
                profileCompleted = true
              )
              repository.updateUserGenderAndDob(
                gender = editGender,
                dateOfBirth = editDob,
                showDobPublicly = editShowDobPublicly
              )
              showEditProfileDialog = false
              Toast.makeText(context, "Profile updated successfully", Toast.LENGTH_SHORT).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8)),
          modifier = Modifier.heightIn(min = 48.dp)
        ) {
          Text("Save", color = Color.Black, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showEditProfileDialog = false }) {
          Text("Cancel", color = textSecondaryColor)
        }
      }
    )

    if (showCountryPicker) {
      CountryPickerDialog(
        selectedCountryCode = selectedCountry?.code,
        onSelectCountry = {
          selectedCountry = it
          showCountryPicker = false
        },
        onDismiss = { showCountryPicker = false }
      )
    }
  }

  // 2. My Level Sheet (Houses Wealth Level, Charm Level & User Level Privileges)
  if (showLevelSheet) {
    val charmSpec = repository.charmWealthLevels.tierPaletteForLevel(levelProgress.charmLevel, "CHARM")
    val wealthSpec = repository.charmWealthLevels.tierPaletteForLevel(levelProgress.wealthLevel, "WEALTH")
    ModalBottomSheet(
      onDismissRequest = { showLevelSheet = false },
      containerColor = elevatedBg
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Text(
          text = "My Level (Wealth & Charm)",
          color = textPrimaryColor,
          fontSize = 20.sp,
          fontWeight = FontWeight.Bold
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
          Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(charmSpec.primaryColorHex).copy(alpha = 0.16f)),
            border = BorderStroke(1.dp, Color(charmSpec.primaryColorHex).copy(alpha = 0.55f)),
            modifier = Modifier
              .weight(1f)
              .testTag("profile_charm_level_card")
          ) {
            Column(modifier = Modifier.padding(12.dp)) {
              Text("${charmSpec.badgeIcon} Charm Lv.${levelProgress.charmLevel}/100", color = textPrimaryColor, fontWeight = FontWeight.Bold, fontSize = 13.sp)
              Text("${charmSpec.tierName} • ${levelProgress.charmPoints} pts", color = textSecondaryColor, fontSize = 11.sp)
            }
          }
          Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(wealthSpec.primaryColorHex).copy(alpha = 0.16f)),
            border = BorderStroke(1.dp, Color(wealthSpec.primaryColorHex).copy(alpha = 0.55f)),
            modifier = Modifier
              .weight(1f)
              .testTag("profile_wealth_level_card")
          ) {
            Column(modifier = Modifier.padding(12.dp)) {
              Text("${wealthSpec.badgeIcon} Wealth Lv.${levelProgress.wealthLevel}/100", color = textPrimaryColor, fontWeight = FontWeight.Bold, fontSize = 13.sp)
              Text("${wealthSpec.tierName} • ${levelProgress.wealthPoints} pts", color = textSecondaryColor, fontSize = 11.sp)
            }
          }
        }

        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = cardBg),
          border = BorderStroke(0.8.dp, borderColor),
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
              Text("Current Level: Lv.$currentLevel", color = LivoGold, fontWeight = FontWeight.Bold, fontSize = 16.sp)
              Text("Verified Standing", color = LivoViolet, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
              progress = { progress },
              modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
              color = LivoGold,
              trackColor = borderColor
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text("$expInLevel / $nextLevelExp EXP to Lv.${currentLevel + 1}", color = textSecondaryColor, fontSize = 12.sp)
          }
        }

        Text("Unlocked Benefits:", color = textPrimaryColor, fontWeight = FontWeight.Bold)
        Text("• Wealth Level progresses with coins sent in voice rooms", color = textSecondaryColor, fontSize = 13.sp)
        Text("• Charm Level progresses with diamonds received from gifts", color = textSecondaryColor, fontSize = 13.sp)
        Text("• Access to high-fidelity stereo room audio streaming", color = textSecondaryColor, fontSize = 13.sp)
        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  // 3. Create Voice Room Dialog (Mandatory Room Name + Cropped Room DP)
  if (showCreateRoomDialog) {
    var isCreating by remember { mutableStateOf(false) }
    var createError by remember { mutableStateOf<String?>(null) }
    CreateRoomDialog(
      isSubmitting = isCreating,
      errorMessage = createError,
      onDismiss = { if (!isCreating) showCreateRoomDialog = false },
      onCreate = { title, announcement, category, croppedUri ->
        isCreating = true
        createError = null
        coroutineScope.launch {
          val res = repository.createRoomWithImageUpload(
            title = title,
            category = category,
            coverImageUri = croppedUri,
            announcement = announcement
          )
          isCreating = false
          res.onSuccess { created ->
            showCreateRoomDialog = false
            onOpenRoom(created.id)
          }.onFailure { err ->
            createError = err.message ?: "Failed to create room"
          }
        }
      }
    )
  }

  // 4. Badge Center Sheet
  if (showBadgeCenterSheet) {
    ModalBottomSheet(
      onDismissRequest = { showBadgeCenterSheet = false },
      containerColor = elevatedBg
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(20.dp)
      ) {
        Text(
          text = "Badge Center",
          color = textPrimaryColor,
          fontSize = 20.sp,
          fontWeight = FontWeight.Bold
        )
        Text(
          text = "Earned badges, prestige honors & community medals",
          color = textSecondaryColor,
          fontSize = 13.sp
        )
        Spacer(modifier = Modifier.height(16.dp))

        val userLvl = currentUser?.level ?: 1
        val userWealth = currentUser?.wealthScore ?: 0L
        val userCharm = currentUser?.charmScore ?: 0L
        val wLevel = levelProgress.wealthLevel
        val cLevel = levelProgress.charmLevel

        val badges = listOf(
          Triple("🛡️ Honor Shield", "Verified authentic community standing", Color(0xFF10B981)),
          Triple("👑 Royal Crown Lv.$userLvl", "Attained Level $userLvl community influence", Color(0xFFA855F7)),
          Triple("💎 Wealth Level $wLevel", "Total wealth: ${String.format(java.util.Locale.US, "%,d", userWealth)} coins spent", Color(0xFF38BDF8)),
          Triple("🪽 Charm Level $cLevel", "Total charm: ${String.format(java.util.Locale.US, "%,d", userCharm)} diamonds received", Color(0xFF22D3EE))
        )

        badges.forEach { (name, desc, color) ->
          Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = cardBg),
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
                Text(name.drop(2).trim(), color = textPrimaryColor, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(desc, color = textSecondaryColor, fontSize = 12.sp)
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(24.dp))
      }
    }
  }

  // 5. Unified 7-Category Store Sheet
  if (showStoreSheet) {
    var selectedCategory by remember { mutableStateOf(StoreCategory.ENTRY_EFFECT) }
    var isPurchasingId by remember { mutableStateOf<String?>(null) }
    val ownedSet = remember(userDecorations, nowMillis) {
      userDecorations
        .filter { it.expiresAt <= 0L || it.expiresAt > nowMillis }
        .map { "${it.assetType}:${it.assetId}" }
        .toSet()
    }
    val categoryItems = remember(storeCatalog, selectedCategory) {
      storeCatalog.filter { it.category == selectedCategory }
    }

    ModalBottomSheet(
      onDismissRequest = { showStoreSheet = false },
      containerColor = elevatedBg
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .fillMaxHeight(0.85f)
          .padding(horizontal = 18.dp, vertical = 10.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text("Livo Store", color = textPrimaryColor, fontSize = 20.sp, fontWeight = FontWeight.Bold)
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = cardBg,
            border = BorderStroke(0.8.dp, LivoGold.copy(alpha = 0.5f))
          ) {
            Text(
              text = "🪙 ${String.format("%,d", wallet?.balance ?: 0L)}",
              color = LivoGold,
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
          }
        }
        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          items(StoreCategory.values()) { cat ->
            val selected = selectedCategory == cat
            FilterChip(
              selected = selected,
              onClick = { selectedCategory = cat },
              label = { Text(cat.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = LivoViolet,
                selectedLabelColor = Color.White,
                containerColor = cardBg,
                labelColor = textPrimaryColor
              ),
              modifier = Modifier.testTag("store_cat_${cat.name}")
            )
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (categoryItems.isEmpty()) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f)
          ) {
            Text(
              text = "No ${selectedCategory.label} available right now.",
              color = textSecondaryColor,
              fontSize = 13.sp
            )
          }
        } else {
          LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
          ) {
            items(categoryItems, key = { "${it.category.assetType}:${it.id}" }) { item ->
              val isOwned = "${item.category.assetType}:${item.id}" in ownedSet
              val isBuying = isPurchasingId == item.id
              Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                border = BorderStroke(0.8.dp, if (isOwned) SpeakingGreen else Color(item.primaryColorHex).copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
                ) {
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                      .size(48.dp)
                      .clip(RoundedCornerShape(12.dp))
                      .background(
                        Brush.linearGradient(
                          listOf(Color(item.primaryColorHex).copy(alpha = 0.35f), Color(item.secondaryColorHex).copy(alpha = 0.35f))
                        )
                      )
                  ) {
                    if (item.mediaUrl.isNotBlank()) {
                      LivoMediaImage(
                        model = item.mediaUrl,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp))
                      )
                    } else {
                      Text(item.previewEmoji, fontSize = 22.sp)
                    }
                  }
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(item.name, color = textPrimaryColor, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    if (item.description.isNotBlank()) {
                      Text(item.description, color = textSecondaryColor, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                      text = if (item.isFree) "Free • Permanent" else "🪙 ${String.format("%,d", item.coinPrice)} Coins" + if (item.durationDays > 0) " • ${item.durationDays}d" else " • Permanent",
                      color = LivoGold,
                      fontSize = 11.sp,
                      fontWeight = FontWeight.SemiBold
                    )
                  }
                  Spacer(modifier = Modifier.width(8.dp))
                  Button(
                    onClick = {
                      if (isOwned) {
                        showStoreSheet = false
                        onOpenBackpack()
                      } else {
                        isPurchasingId = item.id
                        coroutineScope.launch {
                          val res = repository.managerAssets.purchaseStoreItemAtomic(item)
                          isPurchasingId = null
                          res.onSuccess { msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                          }.onFailure { err ->
                            Toast.makeText(context, err.message ?: "Purchase failed", Toast.LENGTH_LONG).show()
                          }
                        }
                      }
                    },
                    enabled = !isBuying,
                    colors = ButtonDefaults.buttonColors(
                      containerColor = if (isOwned) SpeakingGreen else Color(0xFFEC4899)
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                  ) {
                    if (isBuying) {
                      CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    } else {
                      Text(
                        text = if (isOwned) "Owned" else if (item.isFree) "Claim" else "Buy",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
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

  // 6. Feedback Dialog
  if (showFeedbackDialog) {
    var feedbackText by remember { mutableStateOf("") }
    var feedbackType by remember { mutableStateOf("Bug Report") }

    AlertDialog(
      onDismissRequest = { showFeedbackDialog = false },
      containerColor = elevatedBg,
      title = { Text("Submit Feedback", color = textPrimaryColor, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Help us make Livo better! Your feedback goes directly to our team.", color = textSecondaryColor, fontSize = 12.sp)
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
              focusedTextColor = textPrimaryColor,
              unfocusedTextColor = textPrimaryColor,
              focusedBorderColor = Color(0xFF818CF8),
              unfocusedBorderColor = borderColor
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
                repository.submitFeedback(category = feedbackType, message = feedbackText)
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
          Text("Cancel", color = textSecondaryColor)
        }
      }
    )
  }

  // 7. Settings Sheet
  if (showSettingsSheet) {
    ModalBottomSheet(
      onDismissRequest = { showSettingsSheet = false },
      containerColor = elevatedBg
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text("App Settings", color = textPrimaryColor, fontSize = 20.sp, fontWeight = FontWeight.Bold)

        if (canAccessEnterprisePanel) {
          Button(
            onClick = {
              showSettingsSheet = false
              onOpenAdminPanel("")
            },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Icon(Icons.Default.AdminPanelSettings, contentDescription = "Management Panel", tint = Color(0xFFFDE047))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Management Control Panel", color = Color.White, fontWeight = FontWeight.Bold)
          }
        }

        OutlinedButton(
          onClick = {
            showSettingsSheet = false
            onOpenThemeSettings()
          },
          border = BorderStroke(1.dp, borderColor),
          modifier = Modifier.fillMaxWidth()
        ) {
          Icon(Icons.Default.Palette, contentDescription = "Themes & Appearance", tint = Color(0xFFF472B6))
          Spacer(modifier = Modifier.width(8.dp))
          Text(livoStr("profile_themes", "Themes & Appearance"), color = textPrimaryColor)
        }

        OutlinedButton(
          onClick = {
            showSettingsSheet = false
            onOpenLanguageSettings()
          },
          border = BorderStroke(1.dp, borderColor),
          modifier = Modifier.fillMaxWidth()
        ) {
          Icon(Icons.Default.Translate, contentDescription = "App Language", tint = Color(0xFF22D3EE))
          Spacer(modifier = Modifier.width(8.dp))
          Text(livoStr("profile_language", "App Language"), color = textPrimaryColor)
        }

        OutlinedButton(
          onClick = {
            showSettingsSheet = false
            onOpenAccountSecurity()
          },
          border = BorderStroke(1.dp, borderColor),
          modifier = Modifier.fillMaxWidth()
        ) {
          Icon(Icons.Default.Security, contentDescription = "Account Security", tint = Color(0xFF34D399))
          Spacer(modifier = Modifier.width(8.dp))
          Text(livoStr("profile_security", "Account Security"), color = textPrimaryColor)
        }

        OutlinedButton(
          onClick = {
            showSettingsSheet = false
            onLogout()
          },
          border = BorderStroke(1.dp, borderColor),
          modifier = Modifier.fillMaxWidth()
        ) {
          Icon(Icons.Default.SwitchAccount, contentDescription = "Switch Account", tint = Color(0xFF60A5FA))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Switch Account", color = textPrimaryColor)
        }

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

        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  if (showMyBubblesSheet) {
    val ownedBubbleIds = remember(userDecorations, nowMillis) {
      userDecorations.filter { it.assetType == "BUBBLE" && (it.expiresAt <= 0L || it.expiresAt > nowMillis) }
        .map { it.assetId }
        .toSet()
    }
    val availableBubbles = remember(allBubbles, ownedBubbleIds) {
      allBubbles.filter { it.isEnabled && (it.isFree || it.bubbleId in ownedBubbleIds) }
    }
    ModalBottomSheet(
      onDismissRequest = { showMyBubblesSheet = false },
      containerColor = elevatedBg
    ) {
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 520.dp)
          .padding(horizontal = 18.dp, vertical = 12.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text("My Chat Bubbles", color = textPrimaryColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
          TextButton(onClick = {
            coroutineScope.launch {
              repository.managerAssets.equipChatBubble("")
              Toast.makeText(context, "Reset to default bubble", Toast.LENGTH_SHORT).show()
            }
          }) { Text("Reset Default", color = LivoCyan) }
        }
        if (availableBubbles.isEmpty()) {
          Text(
            "No custom bubbles unlocked yet. Claim or buy one from the Livo Store!",
            color = textSecondaryColor,
            fontSize = 12.5.sp
          )
        } else {
          LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(availableBubbles, key = { it.bubbleId }) { bubble ->
              val isEquipped = currentUser?.chatBubbleId == bubble.bubbleId
              Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                border = BorderStroke(if (isEquipped) 1.5.dp else 0.8.dp, if (isEquipped) SpeakingGreen else borderColor),
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                  modifier = Modifier.padding(12.dp)
                ) {
                  Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    Text(bubble.name, color = textPrimaryColor, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                    NinePatchChatBubble(bubble = bubble) { txtCol ->
                      Text("Hello Livo!", color = txtCol, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                  }
                  Spacer(modifier = Modifier.width(10.dp))
                  Button(
                    onClick = {
                      coroutineScope.launch {
                        val res = repository.managerAssets.equipChatBubble(if (isEquipped) "" else bubble.bubbleId)
                        Toast.makeText(context, res.fold({ it }, { it.message ?: "Failed" }), Toast.LENGTH_SHORT).show()
                      }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = if (isEquipped) SpeakingGreen else LivoViolet),
                    modifier = Modifier.heightIn(min = 48.dp)
                  ) {
                    Text(if (isEquipped) "Equipped" else "Equip", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                  }
                }
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(12.dp))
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
      color = MaterialTheme.colorScheme.onBackground,
      fontSize = 20.sp,
      fontWeight = FontWeight.Bold
    )
    Spacer(modifier = Modifier.height(2.dp))
    Text(
      text = label,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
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
      color = MaterialTheme.colorScheme.onSurface,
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
        color = MaterialTheme.colorScheme.onSurface,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold
      )
    }

    Icon(
      imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
      contentDescription = "Open $title",
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(18.dp)
    )
  }
}
