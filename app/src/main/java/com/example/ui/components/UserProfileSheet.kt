package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
  val allGiftTxs by repository.observeAllGiftTransactions().collectAsState(initial = emptyList())
  val giftWallItems = remember(allGiftTxs, targetUser.id) {
    val catalogEmojiById = repository.giftCatalog.associate { it.id to it.iconEmoji }
    allGiftTxs
      .filter { it.receiverId == targetUser.id && it.status.equals("COMPLETED", true) && it.count > 0 }
      .groupBy { it.giftId.ifBlank { it.giftName } }
      .map { (_, txs) ->
        val first = txs.first()
        val emoji = catalogEmojiById[first.giftId].orEmpty().ifBlank { "🎁" }
        Triple(first.giftName.ifBlank { "Gift" }, emoji, txs.sumOf { it.count })
      }
      .sortedByDescending { it.third }
  }
  var selectedProfileTab by remember(targetUser.id) { mutableIntStateOf(0) } // 0 = Information, 1 = Moments
  var showMoreActionsSheet by remember { mutableStateOf(false) }

  val wallpaperUrl = remember(targetRoom, targetUser) {
    targetRoom?.backgroundUrl?.takeIf { it.isNotBlank() }
      ?: targetRoom?.coverBase64?.takeIf { it.isNotBlank() }
      ?: targetRoom?.coverUrl?.takeIf { it.isNotBlank() }
      ?: targetUser.photoBase64.ifBlank { targetUser.avatarUrl }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(
      usePlatformDefaultWidth = false,
      decorFitsSystemWindows = false
    )
  ) {
    BackHandler(onBack = onDismiss)
    val resolvedCountry = com.example.data.model.LivoCountries.findByCodeOrName(
      targetUser.countryCode.ifBlank { targetUser.countryName }
    )
    val cFlag = targetUser.countryFlag.ifBlank { resolvedCountry?.flag.orEmpty() }
    val cName = targetUser.countryName.ifBlank { resolvedCountry?.name ?: targetUser.countryCode }
    val displayId = if (targetUser.livoId > 0L) targetUser.livoId.toString() else targetUser.id.take(8)
    val targetHighlightLvl = com.example.ui.screens.vip.VipTierThemes.levelFromVipItemId(
      targetVipExtras.equippedHighlightNameId,
      "vip_highlight_name"
    )
    val resolvedNameColor = targetHighlightLvl?.let {
      com.example.ui.screens.vip.VipTierThemes.forLevel(it).accentBright
    } ?: vipNameColor(targetVipLevel, Color.White)
    val badgeMap = remember(allCustomBadges) { allCustomBadges.associateBy { it.badgeId } }
    val darkBg = Color(0xFF0E0E14)
    val cardBg = Color(0xFF1A1923)
    val subtleBorder = Color(0x28FFFFFF)

    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(darkBg)
        .testTag("full_screen_user_profile")
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(bottom = 86.dp)
      ) {
        // Video 3: Large Full-Bleed Cover Banner Photo at Top
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(240.dp)
        ) {
          if (wallpaperUrl.isNotBlank()) {
            LivoMediaImage(
              model = wallpaperUrl,
              contentDescription = "${targetUser.nickname} Cover",
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize()
            )
          } else {
            Box(
              modifier = Modifier
                .fillMaxSize()
                .background(
                  Brush.verticalGradient(listOf(Color(0xFF3B0764), Color(0xFF1E1B4B), darkBg))
                )
            )
          }
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(
                Brush.verticalGradient(
                  listOf(Color(0x55000000), Color.Transparent, Color(0xAA0E0E14), darkBg)
                )
              )
          )
        }

        // Overlapping Identity Header (DP + Name + Flag/Level/VIP + Image-only Badges + Copyable ID)
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .offset(y = (-28).dp)
            .padding(horizontal = 16.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(84.dp)
                .then(
                  if (hasStory) {
                    Modifier
                      .clip(RoundedCornerShape(18.dp))
                      .border(2.dp, Brush.sweepGradient(listOf(LivoGold, LivoRose, LivoGold)), RoundedCornerShape(18.dp))
                      .clickable { showTargetStoryViewer = true }
                  } else {
                    Modifier
                      .clip(RoundedCornerShape(18.dp))
                      .border(1.5.dp, Color(0x55FFFFFF), RoundedCornerShape(18.dp))
                  }
                )
            ) {
              UserAvatar(
                photoUrl = targetUser.photoBase64.ifBlank { targetUser.avatarUrl },
                frameUrl = targetUser.activeFrameUrl,
                equippedFrameId = targetUser.equippedFrameId,
                size = 76.dp,
                frameScale = 1.38f,
                modifier = Modifier.testTag("profile_sheet_avatar")
              )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                  text = targetUser.nickname,
                  color = resolvedNameColor,
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 18.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f, fill = false)
                )
                if (adminBadgeCfg.showInProfile) {
                  AdminBadge(role = targetUser.role, badgeConfig = adminBadgeCfg, size = 18.dp)
                }
              }
              Spacer(modifier = Modifier.height(4.dp))
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                if (cFlag.isNotBlank()) {
                  Text(text = cFlag, fontSize = 14.sp)
                }
                WealthLevelBadge(level = targetLevelProgress.wealthLevel)
                CharmLevelBadge(level = targetLevelProgress.charmLevel)
                if (targetVipLevel > 0) {
                  VipBadgePill(vipLevel = targetVipLevel, compact = true)
                }
              }
              Spacer(modifier = Modifier.height(5.dp))
              // Copyable ID Row
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                  .clip(RoundedCornerShape(6.dp))
                  .clickable {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("MILO ID", displayId))
                    Toast.makeText(context, "ID copied: $displayId", Toast.LENGTH_SHORT).show()
                  }
                  .padding(vertical = 2.dp)
                  .testTag("user_profile_copy_id")
              ) {
                Text(
                  text = "ID:$displayId",
                  color = Color(0xFFB4B4C2),
                  fontSize = 12.sp,
                  fontWeight = FontWeight.SemiBold
                )
                Icon(
                  imageVector = Icons.Default.ContentCopy,
                  contentDescription = "Copy ID",
                  tint = Color(0xFFB4B4C2),
                  modifier = Modifier.size(13.dp)
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(14.dp))

          // Video 3: 3-Column Stats (Fans | Following | Visitors)
          Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 6.dp)
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .clickable { activeSocialListType = SocialListType.FOLLOWERS }
                .testTag("user_sheet_followers_stat")
            ) {
              Text("${targetUser.followersCount}", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
              Text("Fans", color = Color(0xFF9C9CAD), fontSize = 11.5.sp)
            }
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .clickable { activeSocialListType = SocialListType.FOLLOWING }
                .testTag("user_sheet_following_stat")
            ) {
              Text("${targetUser.followingCount}", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
              Text("Following", color = Color(0xFF9C9CAD), fontSize = 11.5.sp)
            }
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier.weight(1f)
            ) {
              Text("${targetUser.visitorsCount}", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
              Text("Visitors", color = Color(0xFF9C9CAD), fontSize = 11.5.sp)
            }
          }

          Spacer(modifier = Modifier.height(10.dp))

          // Video 3: Information | Moments Tabs
          Row(
            horizontalArrangement = Arrangement.spacedBy(22.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
          ) {
            listOf("Information", "Moments").forEachIndexed { idx, label ->
              val selected = selectedProfileTab == idx
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                  .minimumInteractiveComponentSize()
                  .clickable { selectedProfileTab = idx }
                  .padding(vertical = 4.dp)
                  .testTag("profile_tab_${label.lowercase()}")
              ) {
                Text(
                  text = label,
                  color = if (selected) Color.White else Color(0xFF8B8B9E),
                  fontSize = 16.sp,
                  fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                  modifier = Modifier
                    .width(if (selected) 26.dp else 0.dp)
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (selected) Color(0xFFA855F7) else Color.Transparent)
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(12.dp))

          if (selectedProfileTab == 0) {
            // Personal Card
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = cardBg,
              border = BorderStroke(0.7.dp, subtleBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(14.dp)
              ) {
                Text("Personal", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Cake, contentDescription = null, tint = Color(0xFFE9D5FF), modifier = Modifier.size(16.dp))
                    Text(
                      text = "Birth: ${targetUser.dateOfBirth.ifBlank { "Not set" }}",
                      color = Color(0xFFD4D4E0),
                      fontSize = 12.sp,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                  }
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Public, contentDescription = null, tint = Color(0xFF4ADE80), modifier = Modifier.size(16.dp))
                    Text(
                      text = "Country: ${cName.ifBlank { "Global" }}",
                      color = Color(0xFFD4D4E0),
                      fontSize = 12.sp,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                  }
                }
              }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // About Me Card
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = cardBg,
              border = BorderStroke(0.7.dp, subtleBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(14.dp)
              ) {
                Text("About Me", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(
                  text = targetUser.bio.ifBlank { "No bio added yet." },
                  color = Color(0xFFF3E8FF),
                  fontSize = 12.5.sp,
                  lineHeight = 18.sp
                )
              }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Badge Wall (large icon-only badges!)
            if (targetBadges.isNotEmpty() || targetVipLevel > 0) {
              Text("Badge Wall", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
              Spacer(modifier = Modifier.height(8.dp))
              LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (targetVipLevel > 0) {
                  item {
                    Box(
                      contentAlignment = Alignment.Center,
                      modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF4C1D95), Color(0xFF1E1B4B))))
                        .border(1.2.dp, Color(0xFFFDE047), RoundedCornerShape(14.dp))
                    ) {
                      Icon(Icons.Default.WorkspacePremium, contentDescription = "VIP Badge", tint = Color(0xFFFDE047), modifier = Modifier.size(34.dp))
                    }
                  }
                }
                items(targetBadges, key = { it.badgeId }) { assign ->
                  val b = badgeMap[assign.badgeId]
                  if (b != null) {
                    Box(
                      contentAlignment = Alignment.Center,
                      modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(cardBg)
                        .border(1.dp, LivoGold.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                    ) {
                      if (b.imageUrl.isNotBlank()) {
                        LivoMediaImage(
                          model = b.imageUrl,
                          contentDescription = b.name,
                          contentScale = ContentScale.Fit,
                          modifier = Modifier.size(46.dp)
                        )
                      } else {
                        Text(b.iconEmoji, fontSize = 26.sp)
                      }
                    }
                  }
                }
              }
              Spacer(modifier = Modifier.height(14.dp))
            }

            // CP Card (Video 3 royal purple & gold banner with target DP + heart + partner/Nobody)
            val activeRel = targetCouple?.takeIf { it.status.equals("ACTIVE", true) }
            val partnerName = when {
              activeRel == null -> cpPartner?.partnerName ?: "Nobody"
              activeRel.partnerOneId == targetUser.id -> activeRel.partnerTwoName
              else -> activeRel.partnerOneName
            }
            val partnerAvatar = when {
              activeRel == null -> ""
              activeRel.partnerOneId == targetUser.id -> activeRel.partnerTwoAvatar
              else -> activeRel.partnerOneAvatar
            }
            Text("CP", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = Color.Transparent,
              border = BorderStroke(1.2.dp, Color(0xAAFFD54F)),
              modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                  Brush.horizontalGradient(
                    listOf(Color(0xFF4C1D95), Color(0xFF6D28D9), Color(0xFF3B0764))
                  )
                )
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)
              ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                  UserAvatar(
                    photoUrl = targetUser.photoBase64.ifBlank { targetUser.avatarUrl },
                    size = 54.dp
                  )
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(targetUser.nickname, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(
                  imageVector = Icons.Default.Favorite,
                  contentDescription = "CP",
                  tint = Color(0xFFFF4D6D),
                  modifier = Modifier.size(34.dp)
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                  if (partnerAvatar.isNotBlank()) {
                    UserAvatar(photoUrl = partnerAvatar, size = 54.dp)
                  } else {
                    Box(
                      contentAlignment = Alignment.Center,
                      modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(Color(0x44FFFFFF))
                        .border(1.2.dp, Color(0x88FFFFFF), CircleShape)
                    ) {
                      Icon(Icons.Default.Person, contentDescription = null, tint = Color(0xCCFFFFFF), modifier = Modifier.size(30.dp))
                    }
                  }
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(partnerName, color = Color(0xFFE9D5FF), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Gift Wall (Video 3 4-column grid with xCount)
            Text("Gift Wall", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(8.dp))
            if (giftWallItems.isEmpty()) {
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = cardBg,
                border = BorderStroke(0.6.dp, subtleBorder),
                modifier = Modifier.fillMaxWidth()
              ) {
                Text(
                  text = "No gifts received yet.",
                  color = Color(0xFF9C9CAD),
                  fontSize = 12.sp,
                  textAlign = TextAlign.Center,
                  modifier = Modifier.padding(18.dp)
                )
              }
            } else {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                giftWallItems.chunked(4).forEach { rowItems ->
                  Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    rowItems.forEach { (gName, gEmoji, gCount) ->
                      Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cardBg,
                        border = BorderStroke(0.6.dp, subtleBorder),
                        modifier = Modifier.weight(1f)
                      ) {
                        Column(
                          horizontalAlignment = Alignment.CenterHorizontally,
                          modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp)
                        ) {
                          Text(gEmoji, fontSize = 26.sp)
                          Spacer(modifier = Modifier.height(4.dp))
                          Text("x$gCount", color = Color(0xFFE5E5F0), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                          Text(gName, color = Color(0xFF9C9CAD), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                      }
                    }
                    repeat(4 - rowItems.size) {
                      Spacer(modifier = Modifier.weight(1f))
                    }
                  }
                }
              }
            }
          } else {
            // Moments Tab
            if (targetLivoPosts.isEmpty()) {
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = cardBg,
                border = BorderStroke(0.6.dp, subtleBorder),
                modifier = Modifier.fillMaxWidth()
              ) {
                Text(
                  text = "No moments posted yet.",
                  color = Color(0xFF9C9CAD),
                  fontSize = 12.5.sp,
                  textAlign = TextAlign.Center,
                  modifier = Modifier.padding(24.dp)
                )
              }
            } else {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                targetLivoPosts.chunked(3).forEach { rowPosts ->
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    rowPosts.forEach { post ->
                      Box(
                        modifier = Modifier
                          .weight(1f)
                          .aspectRatio(0.76f)
                          .clip(RoundedCornerShape(10.dp))
                          .background(cardBg)
                      ) {
                        LivoMediaThumbnailImage(
                          thumbnailUrl = post.thumbnailUrl.ifBlank { post.videoUri },
                          fallbackDrawableName = post.coverDrawableName,
                          contentDescription = post.caption,
                          modifier = Modifier.fillMaxSize()
                        )
                      }
                    }
                    repeat(3 - rowPosts.size) {
                      Spacer(modifier = Modifier.weight(1f))
                    }
                  }
                }
              }
            }
          }
        }
      }

      // Floating Top Bar (Back + More) over cover banner
      Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
          .padding(horizontal = 10.dp, vertical = 8.dp)
          .align(Alignment.TopCenter)
      ) {
        IconButton(
          onClick = onDismiss,
          modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(Color(0x77000000))
            .testTag("full_screen_profile_back_button")
        ) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
        }
        if (!isMe) {
          IconButton(
            onClick = { showMoreActionsSheet = true },
            modifier = Modifier
              .size(48.dp)
              .clip(CircleShape)
              .background(Color(0x77000000))
              .testTag("full_screen_profile_more_button")
          ) {
            Icon(Icons.Default.MoreHoriz, contentDescription = "More Actions", tint = Color.White)
          }
        }
      }

      // Pinned Bottom Action Bar (Video 3: Follow / Enter room / Chat)
      Surface(
        color = Color(0xF514141D),
        border = BorderStroke(0.8.dp, subtleBorder),
        modifier = Modifier
          .fillMaxWidth()
          .align(Alignment.BottomCenter)
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
          if (!isMe) {
            Button(
              onClick = {
                coroutineScope.launch {
                  repository.toggleFollow(user.id)
                  isFollowing = !isFollowing
                }
              },
              shape = RoundedCornerShape(999.dp),
              colors = ButtonDefaults.buttonColors(
                containerColor = if (isFollowing) Color(0xFF2B2B39) else Color(0xFF7C3AED),
                contentColor = Color.White
              ),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("profile_follow_button")
            ) {
              Icon(
                imageVector = if (isFollowing) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                contentDescription = null,
                tint = if (isFollowing) Color(0xFFFB7185) else Color.White,
                modifier = Modifier.size(16.dp)
              )
              Spacer(modifier = Modifier.width(5.dp))
              Text(if (isFollowing) "Unfollow" else "Follow", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }

            Button(
              onClick = {
                coroutineScope.launch {
                  val room = targetRoom ?: repository.getRoomForUser(targetUser)
                  if (room != null && onOpenRoom != null) {
                    onDismiss()
                    onOpenRoom(room.id)
                  } else {
                    Toast.makeText(context, "${targetUser.nickname} hasn't opened a room yet.", Toast.LENGTH_SHORT).show()
                  }
                }
              },
              shape = RoundedCornerShape(999.dp),
              colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E7490), contentColor = Color.White),
              modifier = Modifier
                .weight(1.1f)
                .heightIn(min = 48.dp)
                .testTag("profile_enter_room_button")
            ) {
              Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(5.dp))
              Text("Enter room", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }

            Button(
              onClick = {
                if (isMutualFriend) {
                  onDismiss()
                  onOpenChat(user.id)
                } else {
                  Toast.makeText(context, "Mutual follow required to send private messages.", Toast.LENGTH_SHORT).show()
                }
              },
              shape = RoundedCornerShape(999.dp),
              colors = ButtonDefaults.buttonColors(
                containerColor = if (isMutualFriend) Color(0xFF22C55E) else Color(0xFF2B2B39),
                contentColor = Color.White
              ),
              modifier = Modifier
                .weight(0.95f)
                .heightIn(min = 48.dp)
                .testTag("profile_message_button")
            ) {
              Icon(Icons.Default.ChatBubble, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(modifier = Modifier.width(5.dp))
              Text("Chat", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
          } else if (onOpenRoom != null) {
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
              shape = RoundedCornerShape(999.dp),
              colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E7490), contentColor = Color.White),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("profile_enter_room_button")
            ) {
              Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Enter My Room (ID: $displayId)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
          }
        }
      }
    }
  }

  if (showMoreActionsSheet) {
    ModalBottomSheet(onDismissRequest = { showMoreActionsSheet = false }, containerColor = Color(0xFF1A1923)) {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(20.dp)) {
        Text(targetUser.nickname, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        OutlinedButton(
          onClick = { showMoreActionsSheet = false; showGiftModal = true },
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) { Text("Send Gift", color = Color(0xFFFDE047), fontWeight = FontWeight.Bold) }
        OutlinedButton(
          onClick = { showMoreActionsSheet = false; showCpRequestDialog = true },
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) { Text("Send CP Request", color = Color(0xFFFFB4C8), fontWeight = FontWeight.Bold) }
        OutlinedButton(
          onClick = {
            showMoreActionsSheet = false
            coroutineScope.launch {
              val res = repository.coupleAndMentions.recordMention(
                roomId = activeRoom?.id.orEmpty(),
                targetUser = targetUser,
                messagePreview = "@${targetUser.nickname} was mentioned by ${currentUser?.nickname ?: "User"}"
              )
              Toast.makeText(context, res.fold({ "Mentioned @${targetUser.nickname}" }, { it.message ?: "Cannot mention" }), Toast.LENGTH_SHORT).show()
            }
          },
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) { Text("@Mention", color = LivoCyanLight, fontWeight = FontWeight.Bold) }
        if (activeRoom != null && canInviteToSeat && onInviteToSeat != null) {
          OutlinedButton(
            onClick = { showMoreActionsSheet = false; onInviteToSeat() },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
          ) { Text("Invite to Seat in ${activeRoom.title}", color = Color(0xFF69F0AE), fontWeight = FontWeight.Bold) }
        }
        OutlinedButton(
          onClick = { showMoreActionsSheet = false; showReportDialog = true },
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) { Text("Report User", color = Color(0xFFFCA5A5)) }
        OutlinedButton(
          onClick = {
            showMoreActionsSheet = false
            coroutineScope.launch {
              repository.blockUser(user.id, user.nickname)
              Toast.makeText(context, "User blocked", Toast.LENGTH_SHORT).show()
              onDismiss()
            }
          },
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) { Text("Block User", color = LivoGold) }
        Spacer(modifier = Modifier.height(8.dp))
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
