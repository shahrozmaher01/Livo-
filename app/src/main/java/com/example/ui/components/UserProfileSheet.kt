package com.example.ui.components

import android.widget.Toast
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
import com.example.R
import com.example.data.model.AdminBadgeConfigEntity
import com.example.data.model.AgencyMemberEntity
import com.example.data.model.RoomEntity
import com.example.data.model.UserEntity
import com.example.data.model.UserLevelProgressEntity
import com.example.data.repository.LivoRepository
import com.example.data.repository.observeAdminBadgeConfig
import com.example.ui.screens.reels.LivoMediaThumbnailImage
import com.example.ui.screens.reels.StoryViewerDialog
import com.example.ui.theme.*
import kotlinx.coroutines.launch

private const val PROFILE_CARD_FRAME_ASPECT_RATIO = 330f / 364f
private const val PROFILE_CARD_AVATAR_CENTER_X_FRAC = 0.5015f
private const val PROFILE_CARD_AVATAR_CENTER_Y_FRAC = 0.2005f
// Slightly wider than the 19.4% transparent cutout so the DP tucks cleanly behind the solid gold ring.
private const val PROFILE_CARD_AVATAR_DIAMETER_FRAC = 0.210f
private const val PROFILE_CARD_CONTENT_START_FRAC = 0.10f
private const val PROFILE_CARD_CONTENT_END_FRAC = 0.09f
private const val PROFILE_CARD_CONTENT_TOP_FRAC = 0.30f
private const val PROFILE_CARD_CONTENT_BOTTOM_FRAC = 0.04f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserProfileSheet(
  user: UserEntity,
  repository: LivoRepository,
  activeRoom: RoomEntity? = null,
  canInviteToSeat: Boolean = false,
  onInviteToSeat: (() -> Unit)? = null,
  onDismiss: () -> Unit,
  onOpenChat: (String) -> Unit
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
  val softGold = Color(0xFFFFE082)
  val warmWhite = Color(0xFFFFF5EA)
  val pinkGlass = Color(0xFF2B0619).copy(alpha = 0.56f)
  val pinkGlassSoft = Color(0xFF2B0619).copy(alpha = 0.40f)
  val goldBorder = softGold.copy(alpha = 0.42f)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = themeState.elevatedCardColor
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 18.dp)
    ) {
      BoxWithConstraints(
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 460.dp)
          .aspectRatio(PROFILE_CARD_FRAME_ASPECT_RATIO)
          .testTag("profile_card_frame_root")
      ) {
        val frameWidth = maxWidth
        val frameHeight = maxHeight
        val avatarDiameter = frameWidth * PROFILE_CARD_AVATAR_DIAMETER_FRAC
        val avatarOffsetX = frameWidth * PROFILE_CARD_AVATAR_CENTER_X_FRAC - avatarDiameter / 2f
        val avatarOffsetY = frameHeight * PROFILE_CARD_AVATAR_CENTER_Y_FRAC - avatarDiameter / 2f
        val contentStart = frameWidth * PROFILE_CARD_CONTENT_START_FRAC
        val contentEnd = frameWidth * PROFILE_CARD_CONTENT_END_FRAC
        val contentTop = frameHeight * PROFILE_CARD_CONTENT_TOP_FRAC
        val contentBottom = frameHeight * PROFILE_CARD_CONTENT_BOTTOM_FRAC

        // Layer 1: Circular user DP positioned behind the frame cutout (no old avatar/role frame).
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .offset(x = avatarOffsetX, y = avatarOffsetY)
            .size(avatarDiameter)
            .clip(CircleShape)
            .background(
              Brush.linearGradient(
                listOf(Color(0xFF4C0D2E), Color(0xFF831843))
              )
            )
            .testTag("profile_card_frame_avatar")
        ) {
          if (targetUser.avatarUrl.isNotBlank()) {
            LivoMediaImage(
              model = targetUser.avatarUrl,
              contentDescription = "${targetUser.nickname} profile picture",
              contentScale = ContentScale.Crop,
              placeholderIcon = Icons.Default.Person,
              modifier = Modifier.fillMaxSize()
            )
          } else {
            Icon(
              imageVector = Icons.Default.Person,
              contentDescription = "Default profile picture",
              tint = Color.White.copy(alpha = 0.92f),
              modifier = Modifier.fillMaxSize(0.58f)
            )
          }
        }

        // Layer 2: Decorative frame image on top so crown, gems, and wings overlap the DP cleanly.
        Image(
          painter = painterResource(id = R.drawable.profile_card_frame),
          contentDescription = null,
          contentScale = ContentScale.FillBounds,
          modifier = Modifier
            .fillMaxSize()
            .testTag("profile_card_frame_image")
        )

        // Optional story ring & tap target inside the circular cutout when user has active stories.
        if (hasStory) {
          val holeSize = frameWidth * 0.194f
          Box(
            modifier = Modifier
              .offset(
                x = frameWidth * PROFILE_CARD_AVATAR_CENTER_X_FRAC - holeSize / 2f,
                y = frameHeight * PROFILE_CARD_AVATAR_CENTER_Y_FRAC - holeSize / 2f
              )
              .size(holeSize)
              .clip(CircleShape)
              .border(
                width = 2.dp,
                brush = Brush.sweepGradient(listOf(LivoGold, LivoRose, Color(0xFFFFE082), LivoGold)),
                shape = CircleShape
              )
              .clickable { showTargetStoryViewer = true }
              .testTag("user_sheet_story_ring")
          )
        }

        // Layer 3: Scrollable profile content strictly inside the pink frame area.
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier
            .fillMaxSize()
            .padding(start = contentStart, end = contentEnd, top = contentTop, bottom = contentBottom)
            .clip(RoundedCornerShape(4.dp))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
          // Name + Admin badge + Level badge + CP level badge
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              text = targetUser.nickname,
              color = vipNameColor(targetVipLevel, Color.White),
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

          if (targetVipLevel > 0) {
            Spacer(modifier = Modifier.height(4.dp))
            VipBadgePill(vipLevel = targetVipLevel, compact = true)
          }

          // Charm & Wealth pills
          Spacer(modifier = Modifier.height(5.dp))
          val charmSpec = repository.charmWealthLevels.tierPaletteForLevel(targetLevelProgress.charmLevel, "CHARM")
          val wealthSpec = repository.charmWealthLevels.tierPaletteForLevel(targetLevelProgress.wealthLevel, "WEALTH")
          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = pinkGlass,
              border = BorderStroke(0.8.dp, Color(charmSpec.secondaryColorHex).copy(alpha = 0.9f))
            ) {
              Text(
                text = "${charmSpec.badgeIcon} Charm Lv.${targetLevelProgress.charmLevel}",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
              )
            }
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = pinkGlass,
              border = BorderStroke(0.8.dp, Color(wealthSpec.secondaryColorHex).copy(alpha = 0.9f))
            ) {
              Text(
                text = "${wealthSpec.badgeIcon} Wealth Lv.${targetLevelProgress.wealthLevel}",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
              )
            }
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
          Spacer(modifier = Modifier.height(5.dp))
          Text(
            text = if (countryLabel.isNotBlank()) "ID: ${targetUser.livoId} • $countryLabel" else "ID: ${targetUser.livoId}",
            color = softGold,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )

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

          // Follow & Message buttons right inside the pink frame
          if (!isMe) {
            Spacer(modifier = Modifier.height(8.dp))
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
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                border = BorderStroke(0.9.dp, softGold.copy(alpha = if (isFollowing) 0.5f else 0.85f)),
                colors = ButtonDefaults.buttonColors(
                  containerColor = if (isFollowing) pinkGlass else LivoViolet,
                  contentColor = Color.White
                ),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
              ) {
                Icon(
                  imageVector = if (isFollowing) Icons.Default.PersonRemove else Icons.Default.PersonAdd,
                  contentDescription = null,
                  modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = if (isFollowing) "Following" else "Follow",
                  fontSize = 12.sp,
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
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                border = BorderStroke(0.9.dp, if (isMutualFriend) Color.White.copy(alpha = 0.7f) else softGold.copy(alpha = 0.45f)),
                colors = ButtonDefaults.buttonColors(
                  containerColor = if (isMutualFriend) LivoCyan else pinkGlass,
                  contentColor = if (isMutualFriend) Color.Black else warmWhite
                ),
                modifier = Modifier
                  .weight(1f)
                  .heightIn(min = 48.dp)
                  .testTag("profile_message_button")
              ) {
                Icon(
                  Icons.Default.Chat,
                  contentDescription = "Message",
                  tint = if (isMutualFriend) Color.Black else warmWhite,
                  modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = if (isMutualFriend) "Message" else "Friends Only",
                  color = if (isMutualFriend) Color.Black else warmWhite,
                  fontWeight = FontWeight.Bold,
                  fontSize = 11.sp,
                  maxLines = 1,
                  softWrap = false,
                  overflow = TextOverflow.Ellipsis
                )
              }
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
                Text(text = "${targetUser.followersCount}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(text = "Followers", color = warmWhite.copy(alpha = 0.85f), fontSize = 10.sp)
              }
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                  .minimumInteractiveComponentSize()
                  .clickable { activeSocialListType = SocialListType.FOLLOWING }
                  .testTag("user_sheet_following_stat")
              ) {
                Text(text = "${targetUser.followingCount}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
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
              text = "LIVO Posts (${targetLivoPosts.size})",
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
      onDismiss = { selectedNestedUser = null },
      onOpenChat = { peerId ->
        selectedNestedUser = null
        onDismiss()
        onOpenChat(peerId)
      }
    )
  }
}
