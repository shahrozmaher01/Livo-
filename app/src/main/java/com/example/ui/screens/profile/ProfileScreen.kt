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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import kotlinx.coroutines.delay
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
  val activeAssignedPanels = remember(userPanels, userId, nowMillis) {
    if (userId.isBlank()) {
      emptyList()
    } else {
      userPanels
        .filter { it.userId == userId && it.status == "ACTIVE" && (it.expiresAt <= 0L || it.expiresAt > nowMillis) }
        .distinctBy { it.panelId }
    }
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
  val uniqueVisitorsCount by repository.observeUniqueVisitorsCount(userId).collectAsState(initial = 0)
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
  val cpLevelDesign by remember(activeCouple?.coupleLevel) {
    repository.cp.observeCpLevelDesign(activeCouple?.coupleLevel ?: 1)
  }.collectAsState(initial = null)
  val allCpHearts by repository.cp.observeAllCpHearts().collectAsState(initial = emptyList())

  val allRoleAssets by repository.roleAssets
    .observeAllRoleAssets()
    .collectAsState(initial = emptyList())
  val myRoleInventory by repository.roleAssets
    .observeInventoryForUser(userId)
    .collectAsState(initial = emptyList())
  val vipExtras by repository.vip.entitlements
    .observeExtras(userId)
    .collectAsState(initial = com.example.data.repository.UserVipExtras())
  val equippedProfileCard = remember(allProfileCards, currentUser?.equippedProfileCardId, userDecorations, allRoleAssets, myRoleInventory) {
    val cardId = currentUser?.equippedProfileCardId.orEmpty().trim()
    if (cardId.isBlank()) return@remember null
    val now = System.currentTimeMillis()
    val decorRecord = userDecorations.firstOrNull { it.assetType == "PROFILE_CARD" && it.assetId == cardId }
    if (decorRecord != null && decorRecord.expiresAt in 1..now) return@remember null
    val invRecord = myRoleInventory.firstOrNull { it.assetType == com.example.data.model.RoleAssetType.PROFILE_CARD && it.assetId == cardId }
    if (invRecord != null && (invRecord.status != "ACTIVE" || invRecord.expiresAt in 1..now)) return@remember null
    allProfileCards.firstOrNull { it.cardId == cardId }
      ?: allRoleAssets.firstOrNull { it.assetId == cardId && it.assetType == com.example.data.model.RoleAssetType.PROFILE_CARD }?.let { ra ->
        com.example.data.model.ProfileCardEntity(
          cardId = ra.assetId,
          name = ra.assetName,
          description = ra.description,
          mediaUrl = ra.imageUrl
        )
      }
      ?: if (cardId.startsWith("vip_profile_card_")) {
        val lvl = cardId.removePrefix("vip_profile_card_").toIntOrNull()?.coerceIn(1, 7) ?: 1
        com.example.data.model.ProfileCardEntity(
          cardId = cardId,
          name = "VIP $lvl Royal Profile Card",
          description = "Exclusive VIP $lvl Dragon Profile Card",
          mediaUrl = ""
        )
      } else null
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
  var showLevelInitialSystem by remember { mutableStateOf(LevelBadgeSystem.WEALTH) }
  var showStoreSheet by remember { mutableStateOf(false) }
  var showFeedbackDialog by remember { mutableStateOf(false) }
  var showSettingsSheet by remember { mutableStateOf(false) }
  var showEffectAudioDialog by remember { mutableStateOf(false) }
  var showProfileStoryViewer by remember { mutableStateOf(false) }
  var isRefreshing by remember { mutableStateOf(false) }
  var activeSocialListType by remember { mutableStateOf<SocialListType?>(null) }
  var selectedSocialUser by remember { mutableStateOf<UserEntity?>(null) }
  val agencies by repository.observeAgencies().collectAsState(initial = emptyList())
  var myAgencyMembership by remember(userId) { mutableStateOf<AgencyMemberEntity?>(null) }
  LaunchedEffect(userId, agencies) {
    myAgencyMembership = if (userId.isNotBlank()) repository.getUserAgencyMembership(userId) else null
  }
  val myAgency = remember(agencies, myAgencyMembership, userId) {
    agencies.firstOrNull { it.ownerId == userId || it.id == myAgencyMembership?.agencyId }
  }
  val mutualFriends by repository.observeMutualFriends().collectAsState(initial = emptyList())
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

    PullToRefreshBox(
      isRefreshing = isRefreshing,
      onRefresh = {
        if (!isRefreshing) {
          isRefreshing = true
          coroutineScope.launch {
            runCatching { repository.refreshHomeRooms() }
            delay(350)
            isRefreshing = false
          }
        }
      },
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .testTag("profile_pull_refresh")
    ) {
    LazyColumn(
      contentPadding = PaddingValues(top = 12.dp, bottom = 68.dp),
      modifier = Modifier.fillMaxSize()
    ) {
      // Real Authenticated User Header (DP, Nickname, Livo ID, Country, Equipped Badges — NO default red Profile Card)
      item {
        val u = currentUser
        val now = System.currentTimeMillis()
        val equippedFrameUrl = remember(u?.equippedFrameId, storeCatalog, allRoleAssets, userDecorations, myRoleInventory) {
          val fid = u?.equippedFrameId.orEmpty().trim()
          if (fid.isBlank()) return@remember null
          val decorRec = userDecorations.firstOrNull { it.assetType == "FRAME" && it.assetId == fid }
          if (decorRec != null && decorRec.expiresAt in 1..now) return@remember null
          val invRec = myRoleInventory.firstOrNull { it.assetType == com.example.data.model.RoleAssetType.FRAME && it.assetId == fid }
          if (invRec != null && (invRec.status != "ACTIVE" || invRec.expiresAt in 1..now)) return@remember null
          storeCatalog.firstOrNull { it.id == fid }?.mediaUrl?.takeIf { it.isNotBlank() }
            ?: allRoleAssets.firstOrNull { it.assetId == fid }?.imageUrl?.takeIf { it.isNotBlank() }
        }
        val equippedBadges = remember(myBadgeAssignments, allCustomBadges, allRoleAssets, myRoleInventory) {
          val customMap = allCustomBadges.associateBy { it.badgeId }
          val fromCustom = myBadgeAssignments
            .filter { it.isEquipped && (it.expiresAt <= 0L || it.expiresAt > now) }
            .mapNotNull { assign -> customMap[assign.badgeId]?.let { it.name to it.imageUrl } }
          val fromRole = myRoleInventory
            .filter { it.assetType == com.example.data.model.RoleAssetType.BADGE && it.isEquipped && it.status == "ACTIVE" && (it.expiresAt <= 0L || it.expiresAt > now) }
            .mapNotNull { inv -> allRoleAssets.firstOrNull { it.assetId == inv.assetId }?.let { it.assetName to it.imageUrl } }
          (fromCustom + fromRole).distinctBy { it.first }.take(4)
        }
        val visibleLivoId = rememberLiveMiloDisplayId(
          userId = u?.id,
          fallbackNumericId = u?.livoId
        )

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 6.dp)
            .testTag("profile_top_identity_header")
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(72.dp)
                .clickable {
                  photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                  )
                }
                .testTag("profile_top_avatar_button")
            ) {
              UserAvatar(
                photoUrl = u?.avatarUrl.orEmpty(),
                size = 64.dp,
                frameUrl = equippedFrameUrl
              )
              if (isUploadingAvatar) {
                CircularProgressIndicator(
                  color = LivoGold,
                  strokeWidth = 2.dp,
                  modifier = Modifier.size(24.dp)
                )
              }
            }

            Column(
              verticalArrangement = Arrangement.spacedBy(3.dp),
              modifier = Modifier.weight(1f)
            ) {
              val vipHighlightLvl = com.example.ui.screens.vip.VipTierThemes.levelFromVipItemId(
                vipExtras.equippedHighlightNameId,
                "vip_highlight_name"
              )
              val vipNameColor = vipHighlightLvl?.let {
                com.example.ui.screens.vip.VipTierThemes.forLevel(it).accentBright
              } ?: textPrimaryColor
              Text(
                text = u?.nickname?.ifBlank { "MILO User" } ?: "MILO User",
                color = vipNameColor,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("profile_top_nickname")
              )
              Column(
                verticalArrangement = Arrangement.spacedBy(2.dp)
              ) {
                AnimatedUserIdBanner(
                  userId = u?.id,
                  fallbackNumericId = u?.livoId,
                  bannerWidth = 176.dp,
                  minFontSizeSp = 6f,
                  maxFontSizeSp = 18f,
                  testTagValue = "profile_top_livo_id"
                )
                if (countryDisplay.isNotBlank()) {
                  Text(
                    text = countryDisplay,
                    color = textSecondaryColor,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }
              }
              val vipBadgeLvl = com.example.ui.screens.vip.VipTierThemes.levelFromVipItemId(
                vipExtras.equippedBadgeId,
                "vip_badge"
              )
              val vipTagLvl = com.example.ui.screens.vip.VipTierThemes.levelFromVipItemId(
                vipExtras.equippedTagId,
                "vip_tag"
              )
              if (vipBadgeLvl != null || vipTagLvl != null) {
                Row(
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.padding(top = 2.dp)
                ) {
                  vipBadgeLvl?.let { lvl ->
                    val tierTheme = com.example.ui.screens.vip.VipTierThemes.forLevel(lvl)
                    Surface(
                      shape = RoundedCornerShape(999.dp),
                      color = tierTheme.pillBg,
                      border = BorderStroke(0.8.dp, tierTheme.accentBright)
                    ) {
                      Text(
                        text = "🏅 VIP$lvl Crest",
                        color = tierTheme.accentBright,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                      )
                    }
                  }
                  vipTagLvl?.let { lvl ->
                    val tierTheme = com.example.ui.screens.vip.VipTierThemes.forLevel(lvl)
                    Surface(
                      shape = RoundedCornerShape(999.dp),
                      color = tierTheme.cardTop,
                      border = BorderStroke(0.8.dp, tierTheme.accentPrimary)
                    ) {
                      Text(
                        text = "👑 VIP $lvl",
                        color = tierTheme.accentBright,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                      )
                    }
                  }
                }
              }
              if (equippedBadges.isNotEmpty()) {
                LazyRow(
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  modifier = Modifier.padding(top = 2.dp)
                ) {
                  items(equippedBadges, key = { it.first }) { (bName, bUrl) ->
                    Surface(
                      shape = RoundedCornerShape(999.dp),
                      color = LivoGold.copy(alpha = 0.16f),
                      border = BorderStroke(0.7.dp, LivoGold.copy(alpha = 0.65f))
                    ) {
                      Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                      ) {
                        if (bUrl.isNotBlank()) {
                          LivoMediaImage(
                            model = bUrl,
                            contentDescription = bName,
                            modifier = Modifier.size(13.dp)
                          )
                        }
                        Text(
                          text = bName,
                          color = LivoGold,
                          fontSize = 9.5.sp,
                          fontWeight = FontWeight.Bold,
                          maxLines = 1
                        )
                      }
                    }
                  }
                }
              }
            }

            IconButton(
              onClick = { showEditProfileDialog = true },
              modifier = Modifier.size(48.dp).testTag("profile_top_edit_button")
            ) {
              Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = "Edit Profile",
                tint = textSecondaryColor
              )
            }
          }
        }
        Spacer(modifier = Modifier.height(6.dp))
      }

      // 4-Column Horizontal Statistics
      item {
        val displayVisitorsCount = maxOf(uniqueVisitorsCount, currentUser?.visitorsCount ?: 0)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          StatColumn(
            count = "$followingCount",
            label = "Following",
            modifier = Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
              .clickable { activeSocialListType = SocialListType.FOLLOWING }
              .testTag("profile_following_stat")
          )
          Box(modifier = Modifier.width(0.8.dp).height(26.dp).background(borderColor))
          StatColumn(
            count = "$followersCount",
            label = "Fans",
            modifier = Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
              .clickable { activeSocialListType = SocialListType.FOLLOWERS }
              .testTag("profile_fans_stat")
          )
          Box(modifier = Modifier.width(0.8.dp).height(26.dp).background(borderColor))
          StatColumn(count = "${mutualFriends.size}", label = "Friends", modifier = Modifier.weight(1f))
          Box(modifier = Modifier.width(0.8.dp).height(26.dp).background(borderColor))
          StatColumn(
            count = "$displayVisitorsCount",
            label = "Visitors",
            modifier = Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
              .clickable { activeSocialListType = SocialListType.VISITORS }
              .testTag("profile_visitors_stat")
          )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Live Wealth Shield & Charm Heart Level Badges (tap either to open My Level tier showcase)
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(999.dp))
              .clickable {
                showLevelInitialSystem = LevelBadgeSystem.WEALTH
                showLevelSheet = true
              }
              .padding(horizontal = 6.dp, vertical = 4.dp)
              .testTag("profile_wealth_badge_button")
          ) {
            WealthLevelBadge(level = levelProgress.wealthLevel)
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(999.dp))
              .clickable {
                showLevelInitialSystem = LevelBadgeSystem.CHARM
                showLevelSheet = true
              }
              .padding(horizontal = 6.dp, vertical = 4.dp)
              .testTag("profile_charm_badge_button")
          ) {
            CharmLevelBadge(level = levelProgress.charmLevel)
          }
        }

        Spacer(modifier = Modifier.height(6.dp))
      }

      // Action Cards (My Level, My Wallet, My Agency, My Room) - Compact
      item {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = cardBg),
          border = BorderStroke(0.9.dp, borderColor),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 8.dp, horizontal = 6.dp),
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

        Spacer(modifier = Modifier.height(8.dp))
      }

      // Active Couple Card only (compact height on Profile)
      if (activeCouple != null && activeCouple!!.status.equals("ACTIVE", true)) {
        item {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp)
          ) {
            FullCpRelationshipCard(
              relationship = activeCouple,
              levelDesign = cpLevelDesign,
              customHeart = selectedCpHeart,
              compact = true,
              onClick = onOpenCpDetails
            )
          }

          Spacer(modifier = Modifier.height(8.dp))
        }
      }

      // Menu List Container 2A (VIP Center, CP List)
      item {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = cardBg),
          border = BorderStroke(0.9.dp, borderColor),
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
              icon = Icons.Default.Favorite,
              iconColor = LivoRose,
              title = "CP List",
              onClick = onOpenCpDetails
            )
          }
        }

        Spacer(modifier = Modifier.height(8.dp))
      }

      // MY ASSIGNED PANELS (Compact — strictly panels assigned to this user)
      if (activeAssignedPanels.isNotEmpty()) {
        item {
          Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = cardBg),
            border = BorderStroke(0.9.dp, Color(0xFFFBBF24).copy(alpha = 0.45f)),
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp)
              .testTag("my_assigned_panels_section")
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
              verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
              Text(
                text = "MY ASSIGNED PANELS",
                color = LivoGold,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.7.sp
              )

              activeAssignedPanels.forEach { pnl ->
                val pType = runCatching { PanelType.valueOf(pnl.panelType) }.getOrNull()
                val expiryLabel = if (pnl.expiresAt <= 0L) {
                  "Permanent"
                } else {
                  val daysLeft = ((pnl.expiresAt - nowMillis) / 86_400_000L).coerceAtLeast(0L)
                  "${daysLeft}d left"
                }
                Surface(
                  shape = RoundedCornerShape(9.dp),
                  color = elevatedBg,
                  border = BorderStroke(0.7.dp, borderColor),
                  modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 38.dp)
                    .clickable { onOpenAdminPanel(pnl.panelId) }
                    .testTag("assigned_panel_item_${pnl.panelId}")
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      modifier = Modifier.weight(1f)
                    ) {
                      Icon(
                        imageVector = Icons.Default.AdminPanelSettings,
                        contentDescription = pType?.displayName ?: pnl.panelType,
                        tint = LivoGold,
                        modifier = Modifier.size(16.dp)
                      )
                      Spacer(modifier = Modifier.width(8.dp))
                      Text(
                        text = pType?.displayName ?: pnl.panelType,
                        color = textPrimaryColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                      )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                      text = expiryLabel,
                      color = SpeakingGreen,
                      fontSize = 10.sp,
                      fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                      imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                      contentDescription = "Open Panel",
                      tint = LivoGold,
                      modifier = Modifier.size(16.dp)
                    )
                  }
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(8.dp))
        }
      }

      // Menu List Container 2B (Backpack, Store, Share Livo, Feedback, Setting)
      item {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = cardBg),
          border = BorderStroke(0.9.dp, borderColor),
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
              icon = Icons.Default.ShoppingBag,
              iconColor = Color(0xFFEC4899),
              title = "Store",
              onClick = { showStoreSheet = true }
            )

            HorizontalDivider(color = borderColor, thickness = 0.7.dp)

            MenuItemRow(
              icon = Icons.Default.Share,
              iconColor = Color(0xFF34D399),
              title = "Share MILO",
              onClick = {
                val sendIntent = Intent().apply {
                  action = Intent.ACTION_SEND
                  putExtra(
                    Intent.EXTRA_TEXT,
                    "Join me on MILO Voice Chat! MILO ID: ${currentUser?.livoId ?: ""} https://livo.live/u/${currentUser?.livoId ?: ""}"
                  )
                  type = "text/plain"
                }
                context.startActivity(Intent.createChooser(sendIntent, "Share MILO"))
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
                text = "My MILO Posts (${myLivoPosts.size})",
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
                          contentDescription = "Delete MILO",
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
  }

  if (myReelToDelete != null) {
    val deletingPost = myReelToDelete!!
    AlertDialog(
      onDismissRequest = { myReelToDelete = null },
      containerColor = elevatedBg,
      title = { Text("Delete MILO Post?", color = textPrimaryColor, fontWeight = FontWeight.Bold) },
      text = {
        Text(
          "This will permanently remove \"${deletingPost.caption.ifBlank { "this post" }}\" from your profile and the MILO feed.",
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
              Toast.makeText(context, res.fold({ "MILO post deleted" }, { it.message ?: "Delete failed" }), Toast.LENGTH_SHORT).show()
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

  // 2. My Level Sheet (Reference-styled Wealth Level & Charm Level Showcase with all 11 badge tiers)
  if (showLevelSheet) {
    MyLevelShowcaseSheet(
      levelProgress = levelProgress,
      repository = repository,
      initialSystem = showLevelInitialSystem,
      onDismiss = { showLevelSheet = false }
    )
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

  // 5. Unified Store Sheet
  if (showStoreSheet) {
    var selectedCategory by remember { mutableStateOf(StoreCategory.ENTRY_EFFECT) }
    var isPurchasingId by remember { mutableStateOf<String?>(null) }
    val storeRoleAssets by repository.roleAssets.observePublishedStoreRoleAssets().collectAsState(initial = emptyList())
    val userRoleInv by repository.roleAssets.observeInventoryForUser(currentUser?.id.orEmpty()).collectAsState(initial = emptyList())
    val ownedRoleAssetIds = remember(userRoleInv, nowMillis) {
      userRoleInv.filter { it.status == "ACTIVE" && (it.expiresAt <= 0L || it.expiresAt > nowMillis) }
        .map { it.assetId }.toSet()
    }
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
          Text("MILO Store", color = textPrimaryColor, fontSize = 20.sp, fontWeight = FontWeight.Bold)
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
          items(StoreCategory.values().filterNot { it == StoreCategory.AVATAR_DECORATION }) { cat ->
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

        if (categoryItems.isEmpty() && storeRoleAssets.isEmpty()) {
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
            if (storeRoleAssets.isNotEmpty()) {
              item(key = "role_store_header") {
                Text(
                  text = "MILO Store Exclusives",
                  color = LivoGold,
                  fontWeight = FontWeight.Bold,
                  fontSize = 13.sp,
                  modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                )
              }
              items(storeRoleAssets, key = { "store_role_${it.assetId}" }) { rAsset ->
                val isOwnedRole = rAsset.assetId in ownedRoleAssetIds
                val isBuyingRole = isPurchasingId == rAsset.assetId
                Card(
                  shape = RoundedCornerShape(14.dp),
                  colors = CardDefaults.cardColors(containerColor = cardBg),
                  border = BorderStroke(0.8.dp, if (isOwnedRole) SpeakingGreen else LivoGold.copy(alpha = 0.5f)),
                  modifier = Modifier.fillMaxWidth().testTag("store_role_item_${rAsset.assetId}")
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(12.dp)
                  ) {
                    Box(
                      contentAlignment = Alignment.Center,
                      modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(LivoViolet.copy(alpha = 0.25f))
                    ) {
                      if (rAsset.imageUrl.isNotBlank()) {
                        LivoMediaImage(
                          model = rAsset.imageUrl,
                          contentDescription = rAsset.assetName,
                          contentScale = ContentScale.Crop,
                          modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp))
                        )
                      } else {
                        Text("🎁", fontSize = 20.sp)
                      }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Text(rAsset.assetName, color = textPrimaryColor, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                      if (rAsset.description.isNotBlank()) {
                        Text(rAsset.description, color = textSecondaryColor, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                      }
                      Text(
                        text = if (rAsset.coinPrice <= 0L) "Free • Permanent" else "🪙 ${String.format("%,d", rAsset.coinPrice)} Coins" + if (rAsset.durationDays > 0) " • ${rAsset.durationDays}d" else " • Permanent",
                        color = LivoGold,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                      )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                      onClick = {
                        if (isOwnedRole) {
                          showStoreSheet = false
                          onOpenBackpack()
                        } else {
                          isPurchasingId = rAsset.assetId
                          coroutineScope.launch {
                            val res = repository.roleAssets.purchaseStoreRoleAsset(rAsset.assetId)
                            isPurchasingId = null
                            res.onSuccess {
                              Toast.makeText(context, "Purchased ${rAsset.assetName}!", Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                              Toast.makeText(context, err.message ?: "Purchase failed", Toast.LENGTH_LONG).show()
                            }
                          }
                        }
                      },
                      enabled = !isBuyingRole,
                      colors = ButtonDefaults.buttonColors(
                        containerColor = if (isOwnedRole) SpeakingGreen else Color(0xFFEC4899)
                      ),
                      modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                      Text(
                        text = if (isOwnedRole) "Owned" else if (rAsset.coinPrice <= 0L) "Claim" else "Buy",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                      )
                    }
                  }
                }
              }
            }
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
          Text("Help us make MILO better! Your feedback goes directly to our team.", color = textSecondaryColor, fontSize = 12.sp)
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
            showEffectAudioDialog = true
          },
          border = BorderStroke(1.dp, borderColor),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("profile_effect_audio_settings_btn")
        ) {
          Icon(Icons.Default.VolumeUp, contentDescription = "Effect Sound Settings", tint = Color(0xFFFBBF24))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Effect Sound Settings", color = textPrimaryColor)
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

  if (showEffectAudioDialog) {
    com.example.ui.components.EffectAudioSettingsDialog(
      userId = currentUser?.id.orEmpty(),
      onDismiss = { showEffectAudioDialog = false }
    )
  }

  if (showProfileStoryViewer && myStories.isNotEmpty()) {
    StoryViewerDialog(
      stories = myStories,
      initialStoryId = myStories.first().id,
      repository = repository,
      onDismiss = { showProfileStoryViewer = false }
    )
  }

  activeSocialListType?.let { listType ->
    if (userId.isNotBlank()) {
      SocialListSheet(
        profileUserId = userId,
        listType = listType,
        repository = repository,
        onUserClick = { clicked ->
          activeSocialListType = null
          selectedSocialUser = clicked
        },
        onDismiss = { activeSocialListType = null }
      )
    }
  }

  selectedSocialUser?.let { target ->
    UserProfileSheet(
      user = target,
      repository = repository,
      onDismiss = { selectedSocialUser = null },
      onOpenChat = { _ -> selectedSocialUser = null }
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
        .size(38.dp)
        .clip(RoundedCornerShape(11.dp))
        .background(gradient)
    ) {
      Icon(
        imageVector = icon,
        contentDescription = title,
        tint = Color.White,
        modifier = Modifier.size(19.dp)
      )
    }

    Spacer(modifier = Modifier.height(4.dp))

    Text(
      text = title,
      color = MaterialTheme.colorScheme.onSurface,
      fontSize = 10.5.sp,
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
      .padding(horizontal = 14.dp, vertical = 9.dp)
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
