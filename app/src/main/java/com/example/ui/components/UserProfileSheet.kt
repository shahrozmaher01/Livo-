package com.example.ui.components

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.model.AdminBadgeConfigEntity
import com.example.data.model.AgencyMemberEntity
import com.example.data.model.RoomEntity
import com.example.data.model.UserEntity
import com.example.data.model.UserLevelProgressEntity
import com.example.data.model.ProfileCardEntity
import com.example.data.model.RoleAssetType
import com.example.data.repository.LivoRepository
import com.example.data.repository.observeAdminBadgeConfig
import com.example.data.repository.observeAllProfileCards
import com.example.ui.screens.reels.LivoMediaThumbnailImage
import com.example.ui.screens.reels.StoryViewerDialog
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserProfileSheet(
  user: UserEntity,
  repository: LivoRepository,
  activeRoom: RoomEntity? = null,
  showProfileCard: Boolean = false,
  canInviteToSeat: Boolean = false,
  onInviteToSeat: (() -> Unit)? = null,
  onDismiss: () -> Unit,
  onOpenChat: (String) -> Unit,
  onOpenRoom: ((String) -> Unit)? = null
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  var isFollowing by remember { mutableStateOf(false) }
  var showReportDialog by remember { mutableStateOf(false) }
  var showGiftModal by remember { mutableStateOf(false) }
  var showCpRequestDialog by remember { mutableStateOf(false) }
  var activeSocialListType by remember { mutableStateOf<SocialListType?>(null) }
  var selectedNestedUser by remember { mutableStateOf<UserEntity?>(null) }

  val liveUser by repository.observeUserById(user.id).collectAsState(initial = user)
  val targetUser = liveUser ?: user
  val targetVipLevel by repository.vip.observeActiveVipLevel(targetUser.id).collectAsState(initial = 0)
  val targetCpProfile by repository.cp.observeCpProfile(targetUser.id).collectAsState(initial = null)
  val targetStories by repository.observeUserStories(targetUser.id).collectAsState(initial = emptyList())
  val targetLevelProgress by repository.charmWealthLevels
    .observeUserProgress(targetUser.id)
    .collectAsState(initial = UserLevelProgressEntity(userId = targetUser.id))
  val targetCouple by repository.coupleAndMentions
    .observeActiveCoupleForUser(targetUser.id)
    .collectAsState(initial = null)
  val cpLevelDesign by remember(targetCouple?.coupleLevel) {
    repository.cp.observeCpLevelDesign(targetCouple?.coupleLevel ?: 1)
  }.collectAsState(initial = null)
  val allCpHearts by repository.cp.observeAllCpHearts().collectAsState(initial = emptyList())
  val adminBadgeCfg by repository.managerAssets
    .observeAdminBadgeConfig()
    .collectAsState(initial = AdminBadgeConfigEntity())
  val targetCpHeart = remember(allCpHearts, cpLevelDesign, targetCouple?.coupleLevel) {
    val level = targetCouple?.coupleLevel ?: 1
    val designHeartId = cpLevelDesign?.heartId.orEmpty()
    if (designHeartId.isNotBlank()) allCpHearts.firstOrNull { it.heartId == designHeartId }
    else allCpHearts.firstOrNull { h ->
      h.isEnabled && h.assignedLevelsCsv.split(",").any { it.trim().toIntOrNull() == level }
    }
  }
  val targetBadges by repository.managerAssets
    .observeUserBadges(targetUser.id)
    .collectAsState(initial = emptyList())
  val targetDecorations by repository.managerAssets
    .observeUserDecorations(targetUser.id)
    .collectAsState(initial = emptyList())
  val allProfileCards by repository.managerAssets
    .observeAllProfileCards()
    .collectAsState(initial = emptyList())
  val allRoleAssets by repository.roleAssets
    .observeAllRoleAssets()
    .collectAsState(initial = emptyList())
  val targetRoleInventory by repository.roleAssets
    .observeInventoryForUser(targetUser.id)
    .collectAsState(initial = emptyList())
  val targetVipExtras by repository.vip.entitlements
    .observeExtras(targetUser.id)
    .collectAsState(initial = com.example.data.repository.UserVipExtras())
  val equippedProfileCard = remember(targetUser.equippedProfileCardId, allProfileCards, targetDecorations, allRoleAssets, targetRoleInventory) {
    val cardId = targetUser.equippedProfileCardId.trim()
    if (cardId.isBlank()) return@remember null
    val now = System.currentTimeMillis()
    val decorRecord = targetDecorations.firstOrNull { it.assetType == "PROFILE_CARD" && it.assetId == cardId }
    if (decorRecord != null && decorRecord.expiresAt in 1..now) return@remember null
    val invRecord = targetRoleInventory.firstOrNull { it.assetType == RoleAssetType.PROFILE_CARD && it.assetId == cardId }
    if (invRecord != null && (invRecord.status != "ACTIVE" || invRecord.expiresAt in 1..now)) return@remember null
    allProfileCards.firstOrNull { it.cardId == cardId }
      ?: allRoleAssets.firstOrNull { it.assetId == cardId && it.assetType == RoleAssetType.PROFILE_CARD }?.let { ra ->
        ProfileCardEntity(
          cardId = ra.assetId,
          name = ra.assetName,
          description = ra.description,
          mediaUrl = ra.imageUrl
        )
      }
      ?: if (cardId.startsWith("vip_profile_card_")) {
        val lvl = cardId.removePrefix("vip_profile_card_").toIntOrNull()?.coerceIn(1, 7) ?: 1
        ProfileCardEntity(
          cardId = cardId,
          name = "VIP $lvl Royal Profile Card",
          description = "Exclusive VIP $lvl Dragon Profile Card",
          mediaUrl = ""
        )
      } else null
  }
  val allCustomBadges by repository.managerAssets.observeAllBadges().collectAsState(initial = emptyList())
  val agencies by repository.observeAgencies().collectAsState(initial = emptyList())
  var targetAgencyMembership by remember(targetUser.id) { mutableStateOf<AgencyMemberEntity?>(null) }
  LaunchedEffect(targetUser.id, agencies) {
    targetAgencyMembership = repository.getUserAgencyMembership(targetUser.id)
  }
  val targetAgency = remember(agencies, targetAgencyMembership, targetUser.id) {
    agencies.firstOrNull { it.ownerId == targetUser.id || it.id == targetAgencyMembership?.agencyId }
  }
  val allReels by repository.reels.collectAsState()
  val targetLivoPosts = remember(allReels, targetUser.id) {
    allReels.filter { it.creatorId == targetUser.id }
  }
  var showTargetStoryViewer by remember { mutableStateOf(false) }
  val cpPartner = remember(targetUser.id) { repository.getCpPartner(targetUser.id) }

  val mutualFriends by repository.observeMutualFriends().collectAsState(initial = emptyList())
  var isMutualFriend by remember(user.id) { mutableStateOf(false) }

  LaunchedEffect(user.id, mutualFriends, isFollowing) {
    isFollowing = repository.isFollowing(user.id)
    isMutualFriend = mutualFriends.any { it.id == user.id } || repository.isMutualFriend(user.id)
    if (currentUser?.id != user.id) {
      repository.recordProfileVisit(user.id)
    }
  }

  val isMe = currentUser?.id == user.id

  val themeState = LocalLivoThemeState.current
  val hasStory = targetStories.isNotEmpty()
  val hasEquippedCard = showProfileCard && equippedProfileCard != null
  val softGold = Color(0xFFFFE082)
  val warmWhite = if (hasEquippedCard) Color(0xFFFFF5EA) else MaterialTheme.colorScheme.onSurfaceVariant
  val primaryTextColor = if (hasEquippedCard) Color.White else MaterialTheme.colorScheme.onSurface
  val pinkGlass = if (hasEquippedCard) Color(0xFF0F172A).copy(alpha = 0.56f) else themeState.cardColor
  val pinkGlassSoft = if (hasEquippedCard) Color(0xFF0F172A).copy(alpha = 0.40f) else themeState.cardColor.copy(alpha = 0.85f)
  val goldBorder = if (hasEquippedCard) softGold.copy(alpha = 0.42f) else themeState.borderColor

  val targetRoom by remember(targetUser.id) {
    repository.observeMyRoom(targetUser.id)
  }.collectAsState(initial = null)
  val wallpaperUrl = remember(targetRoom) {
    targetRoom?.backgroundUrl?.takeIf { it.isNotBlank() }
      ?: targetRoom?.coverBase64?.takeIf { it.isNotBlank() }
      ?: targetRoom?.coverUrl?.takeIf { it.isNotBlank() }
      ?: ""
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(
      usePlatformDefaultWidth = false,
      decorFitsSystemWindows = false
    )
  ) {
    BackHandler(onBack = onDismiss)
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(themeState.screenContainerColor)
        .testTag("full_screen_user_profile")
    ) {
      // Top Profile Wallpaper Backdrop (never forces automatic red profile card)
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(230.dp)
          .align(Alignment.TopCenter)
      ) {
        if (wallpaperUrl.isNotBlank()) {
          LivoMediaImage(
            model = wallpaperUrl,
            contentDescription = "${targetUser.nickname} Wallpaper",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
          )
        } else {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(
                Brush.verticalGradient(
                  listOf(
                    LivoViolet.copy(alpha = 0.45f),
                    Color(0xFF141B38),
                    themeState.screenContainerColor
                  )
                )
              )
          )
        }
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                listOf(
                  Color(0x99050712),
                  Color(0x66050712),
                  themeState.screenContainerColor
                )
              )
            )
        )
      }

      Column(
        modifier = Modifier
          .fillMaxSize()
          .statusBarsPadding()
          .navigationBarsPadding()
      ) {
        // Full-screen Top Bar with Back Button
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
          IconButton(
            onClick = onDismiss,
            modifier = Modifier
              .clip(CircleShape)
              .background(Color(0x66000000))
              .testTag("full_screen_profile_back_button")
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Back",
              tint = Color.White
            )
          }
          Text(
            text = "Profile",
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
          )
          Spacer(modifier = Modifier.size(48.dp))
        }

        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
          ProfileCardDecorationOverlay(
            card = equippedProfileCard,
            showFrame = hasEquippedCard,
            modifier = Modifier
              .fillMaxWidth()
              .widthIn(max = 520.dp)
              .testTag(if (hasEquippedCard) "profile_card_equipped_root" else "profile_card_plain_root")
          ) {
            Surface(
              shape = RoundedCornerShape(18.dp),
              color = if (hasEquippedCard) Color.Transparent else themeState.cardColor.copy(alpha = 0.94f),
              border = if (hasEquippedCard) null else BorderStroke(0.8.dp, themeState.borderColor),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 16.dp)
              ) {
                // Circular user DP with optional equipped avatar frame & story ring (no default red profile card).
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier
                    .size(if (!targetUser.activeFrameUrl.isNullOrBlank() || (!targetUser.equippedFrameId.isNullOrBlank() && targetUser.equippedFrameId != "frame_none")) 108.dp else 92.dp)
                    .then(
                      if (hasStory) {
                        Modifier
                          .clip(CircleShape)
                          .border(
                            width = 2.5.dp,
                            brush = Brush.sweepGradient(listOf(LivoGold, LivoRose, Color(0xFFFFE082), LivoGold)),
                            shape = CircleShape
                          )
                          .clickable { showTargetStoryViewer = true }
                          .testTag("user_sheet_story_ring")
                      } else Modifier
                    )
                ) {
                  UserAvatar(
                    photoUrl = targetUser.avatarUrl,
                    frameUrl = targetUser.activeFrameUrl,
                    equippedFrameId = targetUser.equippedFrameId,
                    size = 82.dp,
                    frameScale = 1.45f,
                    modifier = Modifier.testTag("profile_sheet_avatar")
                  )
                }

                Spacer(modifier = Modifier.height(10.dp))

          // Name + Admin badge + Level badge + CP level badge
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth()
          ) {
            val targetHighlightLvl = com.example.ui.screens.vip.VipTierThemes.levelFromVipItemId(
              targetVipExtras.equippedHighlightNameId,
              "vip_highlight_name"
            )
            val resolvedNameColor = targetHighlightLvl?.let {
              com.example.ui.screens.vip.VipTierThemes.forLevel(it).accentBright
            } ?: vipNameColor(targetVipLevel, primaryTextColor)
            Text(
              text = targetUser.nickname,
              color = resolvedNameColor,
              fontWeight = FontWeight.Bold,
              fontSize = 16.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false)
            )
            if (adminBadgeCfg.showInProfile) {
              Spacer(modifier = Modifier.width(5.dp))
              AdminBadge(
                role = targetUser.role,
                badgeConfig = adminBadgeCfg,
                size = 18.dp
              )
            }
            Spacer(modifier = Modifier.width(5.dp))
            LevelBadge(level = targetUser.level)
            if (targetCouple != null) {
              Spacer(modifier = Modifier.width(4.dp))
              CpLevelBadge(cpLevel = targetCouple!!.coupleLevel, compact = true)
            }
          }

          val targetVipBadgeLvl = com.example.ui.screens.vip.VipTierThemes.levelFromVipItemId(
            targetVipExtras.equippedBadgeId,
            "vip_badge"
          )
          val targetVipTagLvl = com.example.ui.screens.vip.VipTierThemes.levelFromVipItemId(
            targetVipExtras.equippedTagId,
            "vip_tag"
          )
          if (targetVipLevel > 0 || targetVipBadgeLvl != null || targetVipTagLvl != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              if (targetVipLevel > 0) {
                VipBadgePill(vipLevel = targetVipLevel, compact = true)
              }
              targetVipBadgeLvl?.let { lvl ->
                val tTheme = com.example.ui.screens.vip.VipTierThemes.forLevel(lvl)
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color = tTheme.pillBg,
                  border = BorderStroke(0.8.dp, tTheme.accentBright)
                ) {
                  Text(
                    text = "🏅 VIP$lvl Crest",
                    color = tTheme.accentBright,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                  )
                }
              }
              targetVipTagLvl?.let { lvl ->
                val tTheme = com.example.ui.screens.vip.VipTierThemes.forLevel(lvl)
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color = tTheme.cardTop,
                  border = BorderStroke(0.8.dp, tTheme.accentPrimary)
                ) {
                  Text(
                    text = "👑 VIP $lvl",
                    color = tTheme.accentBright,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                  )
                }
              }
            }
          }

          // Wealth Shield & Charm Heart Level Badges (live central progress)
          Spacer(modifier = Modifier.height(6.dp))
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            WealthLevelBadge(level = targetLevelProgress.wealthLevel)
            CharmLevelBadge(level = targetLevelProgress.charmLevel)
          }

          // Custom Assigned Badges (sharp icons ONLY)
          if (targetBadges.isNotEmpty()) {
            val badgeMap = allCustomBadges.associateBy { it.badgeId }
            Spacer(modifier = Modifier.height(5.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(targetBadges, key = { it.badgeId }) { assign ->
                val b = badgeMap[assign.badgeId]
                if (b != null) {
                  Surface(
                    shape = CircleShape,
                    color = pinkGlass,
                    border = BorderStroke(0.9.dp, softGold.copy(alpha = 0.8f)),
                    modifier = Modifier.size(26.dp)
                  ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                      if (b.imageUrl.isNotBlank()) {
                        LivoMediaImage(model = b.imageUrl, contentDescription = b.name, modifier = Modifier.size(18.dp).clip(CircleShape))
                      } else {
                        Text(b.iconEmoji, fontSize = 13.sp)
                      }
                    }
                  }
                }
              }
            }
          }

          // Role badge & Online status
          Spacer(modifier = Modifier.height(5.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            RoleBadge(role = targetUser.role)
            val onlineColor = if (targetUser.isOnline) Color(0xFF69F0AE) else Color.White.copy(alpha = 0.72f)
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = pinkGlassSoft
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
              ) {
                Box(
                  modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(onlineColor)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = if (targetUser.isOnline) "Online" else "Offline",
                  color = onlineColor,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.SemiBold
                )
              }
            }
          }

          // ID & Country
          val resolvedCountry = com.example.data.model.LivoCountries.findByCodeOrName(
            targetUser.countryCode.ifBlank { targetUser.countryName }
          )
          val cFlag = targetUser.countryFlag.ifBlank { resolvedCountry?.flag.orEmpty() }
          val cName = targetUser.countryName.ifBlank { resolvedCountry?.name ?: targetUser.countryCode }
          val countryLabel = listOf(cFlag, cName).filter { it.isNotBlank() }.joinToString(" ")
          Spacer(modifier = Modifier.height(4.dp))
          AnimatedUserIdBanner(
            userId = targetUser.id,
            fallbackNumericId = targetUser.livoId,
            bannerWidth = 196.dp,
            minFontSizeSp = 6.5f,
            maxFontSizeSp = 20f,
            testTagValue = "user_profile_sheet_id_banner"
          )
          if (countryLabel.isNotBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = countryLabel,
              color = softGold,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              textAlign = TextAlign.Center,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }

          // Bio
          if (targetUser.bio.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = targetUser.bio,
              color = warmWhite,
              fontSize = 11.5.sp,
              lineHeight = 15.sp,
              textAlign = TextAlign.Center
            )
          }

          // Follow, Enter Room & Chat buttons
          if (!isMe) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              Button(
                onClick = {
                  coroutineScope.launch {
                    repository.toggleFollow(user.id)
                    isFollowing = !isFollowing
                  }
                },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                border = BorderStroke(0.9.dp, softGold.copy(alpha = if (isFollowing) 0.5f else 0.85f)),
                colors = ButtonDefaults.buttonColors(
                  containerColor = if (isFollowing) pinkGlass else LivoViolet,
                  contentColor = Color.White
                ),
                modifier = Modifier
                  .weight(1f)
                  .heightIn(min = 48.dp)
                  .testTag("profile_follow_button")
              ) {
                Icon(
                  imageVector = if (isFollowing) Icons.Default.PersonRemove else Icons.Default.PersonAdd,
                  contentDescription = null,
                  modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                  text = if (isFollowing) "Following" else "Follow",
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  softWrap = false,
                  overflow = TextOverflow.Ellipsis
                )
              }

              Button(
                onClick = {
                  coroutineScope.launch {
                    val room = targetRoom ?: repository.getRoomForUser(targetUser)
                    if (room != null && onOpenRoom != null) {
                      onDismiss()
                      onOpenRoom(room.id)
                    } else if (room == null) {
                      Toast.makeText(
                        context,
                        "${targetUser.nickname} hasn't opened a room yet.",
                        Toast.LENGTH_SHORT
                      ).show()
                    } else {
                      Toast.makeText(
                        context,
                        "Room ID: ${targetUser.livoId}",
                        Toast.LENGTH_SHORT
                      ).show()
                    }
                  }
                },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                border = BorderStroke(0.9.dp, SpeakingGreen.copy(alpha = 0.65f)),
                colors = ButtonDefaults.buttonColors(
                  containerColor = Color(0xFF065F46),
                  contentColor = Color.White
                ),
                modifier = Modifier
                  .weight(1.1f)
                  .heightIn(min = 48.dp)
                  .testTag("profile_enter_room_button")
              ) {
                Icon(
                  imageVector = Icons.Default.MeetingRoom,
                  contentDescription = "Enter Room",
                  tint = SpeakingGreen,
                  modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                  text = "Enter Room",
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  softWrap = false,
                  overflow = TextOverflow.Ellipsis
                )
              }

              Button(
                onClick = {
                  if (isMutualFriend) {
                    onDismiss()
                    onOpenChat(user.id)
                  } else {
                    Toast.makeText(
                      context,
                      "Mutual follow required to send private messages.",
                      Toast.LENGTH_SHORT
                    ).show()
                  }
                },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                border = BorderStroke(0.9.dp, if (isMutualFriend) Color.White.copy(alpha = 0.7f) else softGold.copy(alpha = 0.45f)),
                colors = ButtonDefaults.buttonColors(
                  containerColor = if (isMutualFriend) LivoCyan else pinkGlass,
                  contentColor = if (isMutualFriend) Color.Black else warmWhite
                ),
                modifier = Modifier
                  .weight(0.95f)
                  .heightIn(min = 48.dp)
                  .testTag("profile_message_button")
              ) {
                Icon(
                  Icons.Default.Chat,
                  contentDescription = "Chat",
                  tint = if (isMutualFriend) Color.Black else warmWhite,
                  modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                  text = "Chat",
                  color = if (isMutualFriend) Color.Black else warmWhite,
                  fontWeight = FontWeight.Bold,
                  fontSize = 11.5.sp,
                  maxLines = 1,
                  softWrap = false,
                  overflow = TextOverflow.Ellipsis
                )
              }
            }
          } else if (onOpenRoom != null) {
            Spacer(modifier = Modifier.height(12.dp))
            Button(
              onClick = {
                coroutineScope.launch {
                  val res = repository.openOrCreateMyRoom()
                  res.onSuccess { room ->
                    onDismiss()
                    onOpenRoom(room.id)
                  }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Room unavailable", Toast.LENGTH_SHORT).show()
                  }
                }
              },
              shape = RoundedCornerShape(12.dp),
              colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF065F46)),
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("profile_enter_room_button")
            ) {
              Icon(Icons.Default.MeetingRoom, contentDescription = null, tint = SpeakingGreen, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Enter My Room (ID: ${targetUser.livoId})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
            }
          }

          // Active CP Relationship Card / legacy CP badge
          if (targetCouple != null && targetCouple!!.status.equals("ACTIVE", true)) {
            Spacer(modifier = Modifier.height(10.dp))
            FullCpRelationshipCard(
              relationship = targetCouple,
              levelDesign = cpLevelDesign,
              customHeart = targetCpHeart
            )
          } else if (cpPartner != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = pinkGlass,
              border = BorderStroke(0.7.dp, softGold.copy(alpha = 0.5f))
            ) {
              Text(
                text = "${cpPartner.relationshipType} with ${cpPartner.partnerName}",
                color = warmWhite,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
              )
            }
          }

          // Extra metadata tags (Gender/Age, Mutual Friend, Agency, Decorations)
          val nowMillis = System.currentTimeMillis()
          val activeDecorationsCount = remember(targetDecorations, nowMillis) {
            targetDecorations.count { it.expiresAt <= 0L || it.expiresAt > nowMillis }
          }
          val hasGenderOrAge = (!targetUser.gender.isBlank() && !targetUser.gender.equals("unspecified", true)) ||
            computeAgeFromDob(targetUser.dateOfBirth) != null
          if (hasGenderOrAge || (!isMe && isMutualFriend) || targetAgency != null || activeDecorationsCount > 0) {
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              if (hasGenderOrAge) {
                item {
                  GenderAgeCompactBadge(
                    gender = targetUser.gender,
                    dateOfBirth = targetUser.dateOfBirth
                  )
                }
              }
              if (!isMe && isMutualFriend) {
                item {
                  Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = pinkGlass,
                    border = BorderStroke(0.7.dp, Color(0xFF69F0AE).copy(alpha = 0.7f))
                  ) {
                    Text(
                      "Mutual Friend",
                      color = Color(0xFF69F0AE),
                      fontSize = 10.sp,
                      fontWeight = FontWeight.SemiBold,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                  }
                }
              }
              if (targetAgency != null) {
                item {
                  Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = pinkGlass,
                    border = BorderStroke(0.7.dp, softGold.copy(alpha = 0.6f))
                  ) {
                    Text(
                      "Agency: ${targetAgency.name} (#${targetAgency.agencyCode})",
                      color = softGold,
                      fontSize = 10.sp,
                      fontWeight = FontWeight.SemiBold,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                  }
                }
              }
              if (activeDecorationsCount > 0) {
                item {
                  Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = pinkGlass,
                    border = BorderStroke(0.7.dp, Color(0xFFE9D5FF).copy(alpha = 0.65f))
                  ) {
                    Text(
                      "✨ $activeDecorationsCount Decorations",
                      color = warmWhite,
                      fontSize = 10.sp,
                      fontWeight = FontWeight.SemiBold,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                  }
                }
              }
            }
          }

          // Stats row
          Spacer(modifier = Modifier.height(10.dp))
          HorizontalDivider(color = softGold.copy(alpha = 0.30f))
          Spacer(modifier = Modifier.height(8.dp))
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = pinkGlassSoft,
            border = BorderStroke(0.7.dp, goldBorder),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              horizontalArrangement = Arrangement.SpaceEvenly,
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp, horizontal = 4.dp)
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                  .minimumInteractiveComponentSize()
                  .clickable { activeSocialListType = SocialListType.FOLLOWERS }
                  .testTag("user_sheet_followers_stat")
              ) {
                Text(text = "${targetUser.followersCount}", color = primaryTextColor, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(text = "Followers", color = warmWhite.copy(alpha = 0.85f), fontSize = 10.sp)
              }
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                  .minimumInteractiveComponentSize()
                  .clickable { activeSocialListType = SocialListType.FOLLOWING }
                  .testTag("user_sheet_following_stat")
              ) {
                Text(text = "${targetUser.followingCount}", color = primaryTextColor, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(text = "Following", color = warmWhite.copy(alpha = 0.85f), fontSize = 10.sp)
              }
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = String.format("%,d", targetLevelProgress.wealthPoints), color = softGold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(text = "Wealth 🪙", color = warmWhite.copy(alpha = 0.85f), fontSize = 10.sp)
              }
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = String.format("%,d", targetLevelProgress.charmPoints), color = Color(0xFFFFB4C8), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(text = "Charm ✨", color = warmWhite.copy(alpha = 0.85f), fontSize = 10.sp)
              }
            }
          }

          // LIVO Posts
          if (targetLivoPosts.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = "MILO Posts (${targetLivoPosts.size})",
              color = softGold,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.align(Alignment.Start)
            )
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              items(targetLivoPosts, key = { it.id }) { post ->
                Box(
                  modifier = Modifier
                    .width(68.dp)
                    .height(92.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(pinkGlass)
                ) {
                  LivoMediaThumbnailImage(
                    thumbnailUrl = post.thumbnailUrl.ifBlank { post.videoUri },
                    fallbackDrawableName = post.coverDrawableName,
                    contentDescription = post.caption,
                    modifier = Modifier.fillMaxSize()
                  )
                }
              }
            }
          }

          // Secondary actions (Gift, Send CP, @Mention, Invite to Seat, Report, Block)
          if (!isMe) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              Button(
                onClick = { showGiftModal = true },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                border = BorderStroke(0.9.dp, softGold.copy(alpha = 0.7f)),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB91C63)),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
              ) {
                Text("🎁", fontSize = 13.sp)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Gift", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false)
              }

              OutlinedButton(
                onClick = { showCpRequestDialog = true },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                  containerColor = pinkGlassSoft,
                  contentColor = warmWhite
                ),
                border = BorderStroke(1.dp, softGold.copy(alpha = 0.65f)),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("profile_send_cp_request_button")
              ) {
                Icon(Icons.Default.Favorite, contentDescription = "Send CP Request", tint = Color(0xFFFFB4C8), modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Send CP", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
              }
            }

            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
              onClick = {
                coroutineScope.launch {
                  val res = repository.coupleAndMentions.recordMention(
                    roomId = activeRoom?.id.orEmpty(),
                    targetUser = targetUser,
                    messagePreview = "@${targetUser.nickname} was mentioned by ${currentUser?.nickname ?: "User"}"
                  )
                  Toast.makeText(
                    context,
                    res.fold({ "Mentioned @${targetUser.nickname}" }, { it.message ?: "Cannot mention" }),
                    Toast.LENGTH_SHORT
                  ).show()
                }
              },
              shape = RoundedCornerShape(12.dp),
              colors = ButtonDefaults.outlinedButtonColors(
                containerColor = pinkGlassSoft,
                contentColor = LivoCyanLight
              ),
              border = BorderStroke(1.dp, LivoCyanLight.copy(alpha = 0.65f)),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("profile_mention_button")
            ) {
              Icon(Icons.Default.AlternateEmail, contentDescription = "Mention User", modifier = Modifier.size(15.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("@Mention", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            if (activeRoom != null && canInviteToSeat && onInviteToSeat != null) {
              Spacer(modifier = Modifier.height(8.dp))
              OutlinedButton(
                onClick = onInviteToSeat,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                  containerColor = pinkGlassSoft,
                  contentColor = Color(0xFF69F0AE)
                ),
                border = BorderStroke(1.dp, Color(0xFF69F0AE).copy(alpha = 0.65f)),
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .testTag("profile_invite_to_seat_button")
              ) {
                Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = "Invite to Seat in ${activeRoom.title}",
                  fontWeight = FontWeight.SemiBold,
                  fontSize = 11.5.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
              horizontalArrangement = Arrangement.Center,
              modifier = Modifier.fillMaxWidth()
            ) {
              TextButton(
                onClick = { showReportDialog = true },
                modifier = Modifier.heightIn(min = 48.dp)
              ) {
                Icon(Icons.Default.Flag, contentDescription = null, tint = warmWhite.copy(alpha = 0.85f), modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Report User", color = warmWhite.copy(alpha = 0.85f), fontSize = 11.sp)
              }

              Spacer(modifier = Modifier.width(12.dp))

              TextButton(
                onClick = {
                  coroutineScope.launch {
                    repository.blockUser(user.id, user.nickname)
                    Toast.makeText(context, "User blocked", Toast.LENGTH_SHORT).show()
                    onDismiss()
                  }
                },
                modifier = Modifier.heightIn(min = 48.dp)
              ) {
                Icon(Icons.Default.Block, contentDescription = null, tint = softGold, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Block User", color = softGold, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
              }
            }
          }
          Spacer(modifier = Modifier.height(16.dp))
        }
      }
      }
    }
    }
  }
  }

  if (showCpRequestDialog) {
    var relTitle by remember { mutableStateOf("Soulmate") }
    var cpNote by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showCpRequestDialog = false },
      containerColor = themeState.elevatedCardColor,
      title = { Text("CP Bind Request • ${targetUser.nickname}", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("CP Bind costs 50,000 Coins once ${targetUser.nickname} accepts.", color = LivoGold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
          Text("Choose relationship title:", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf("Soulmate", "Partner", "Bestie", "Sweetheart")) { title ->
              FilterChip(
                selected = relTitle == title,
                onClick = { relTitle = title },
                label = { Text(title, fontSize = 11.sp) }
              )
            }
          }
          OutlinedTextField(
            value = cpNote,
            onValueChange = { cpNote = it },
            label = { Text("Personal message (optional)") },
            maxLines = 2,
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            coroutineScope.launch {
              val res = repository.coupleAndMentions.sendCoupleRequest(targetUser.id, relTitle, cpNote)
              showCpRequestDialog = false
              Toast.makeText(context, res.fold({ it }, { it.message ?: "Failed" }), Toast.LENGTH_SHORT).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = LivoRose)
        ) {
          Text("Send Request", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showCpRequestDialog = false }) { Text("Cancel", color = TextSecondary) }
      }
    )
  }

  // Report Dialog
  if (showReportDialog) {
    var reason by remember { mutableStateOf("Harassment / Inappropriate behavior") }
    var details by remember { mutableStateOf("") }

    AlertDialog(
      onDismissRequest = { showReportDialog = false },
      containerColor = DarkSurfaceElevated,
      title = { Text("Report ${user.nickname}", color = TextPrimary, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Select violation reason:", color = TextSecondary, fontSize = 12.sp)
          listOf(
            "Harassment / Inappropriate behavior",
            "Coin scam / Fraud",
            "Impersonation",
            "Spam"
          ).forEach { r ->
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .fillMaxWidth()
                .clickable { reason = r }
                .padding(vertical = 4.dp)
            ) {
              RadioButton(selected = reason == r, onClick = { reason = r })
              Spacer(modifier = Modifier.width(6.dp))
              Text(r, color = TextPrimary, fontSize = 12.sp)
            }
          }
          OutlinedTextField(
            value = details,
            onValueChange = { details = it },
            placeholder = { Text("Additional details...") },
            maxLines = 2,
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            coroutineScope.launch {
              repository.report(
                targetType = "USER",
                targetId = user.id,
                targetName = user.nickname,
                reason = reason,
                details = details
              )
              showReportDialog = false
              Toast.makeText(context, "Report submitted for admin review", Toast.LENGTH_SHORT).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = LivoRose)
        ) {
          Text("Submit Report")
        }
      },
      dismissButton = {
        TextButton(onClick = { showReportDialog = false }) { Text("Cancel", color = TextSecondary) }
      }
    )
  }

  // Virtual Gift Modal for Private Profile
  if (showGiftModal) {
    GiftSendingModalSheet(
      targetUser = user,
      repository = repository,
      onDismiss = { showGiftModal = false },
      onGiftSent = { giftName, count, _ ->
        Toast.makeText(context, "Successfully sent ${count}x $giftName to ${user.nickname}!", Toast.LENGTH_LONG).show()
      }
    )
  }

  if (showTargetStoryViewer && targetStories.isNotEmpty()) {
    StoryViewerDialog(
      stories = targetStories,
      initialStoryId = targetStories.first().id,
      repository = repository,
      onDismiss = { showTargetStoryViewer = false }
    )
  }

  activeSocialListType?.let { listType ->
    SocialListSheet(
      profileUserId = targetUser.id,
      listType = listType,
      repository = repository,
      onUserClick = { clicked ->
        activeSocialListType = null
        if (clicked.id != targetUser.id) {
          selectedNestedUser = clicked
        }
      },
      onDismiss = { activeSocialListType = null }
    )
  }

  selectedNestedUser?.let { nested ->
    UserProfileSheet(
      user = nested,
      repository = repository,
      activeRoom = activeRoom,
      showProfileCard = showProfileCard,
      onDismiss = { selectedNestedUser = null },
      onOpenChat = { peerId ->
        selectedNestedUser = null
        onDismiss()
        onOpenChat(peerId)
      },
      onOpenRoom = onOpenRoom?.let { openFn ->
        { rid ->
          selectedNestedUser = null
          onDismiss()
          openFn(rid)
        }
      }
    )
  }
}
