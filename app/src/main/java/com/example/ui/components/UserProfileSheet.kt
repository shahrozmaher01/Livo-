package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AdminBadgeConfigEntity
import com.example.data.model.AgencyMemberEntity
import com.example.data.model.RoomEntity
import com.example.data.model.UserEntity
import com.example.data.model.UserLevelProgressEntity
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
  val allProfileCards by repository.managerAssets
    .observeAllProfileCards()
    .collectAsState(initial = emptyList())
  val equippedProfileCard = remember(allProfileCards, targetUser.equippedProfileCardId) {
    val cardId = targetUser.equippedProfileCardId
    if (cardId.isBlank()) null else allProfileCards.firstOrNull { it.cardId == cardId }
  }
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
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = themeState.elevatedCardColor
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
      ProfileCardDecorationOverlay(card = equippedProfileCard) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (equippedProfileCard != null) 12.dp else 0.dp, vertical = if (equippedProfileCard != null) 12.dp else 0.dp)
        ) {
          val hasStory = targetStories.isNotEmpty()
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(if (hasStory) 90.dp else 84.dp)
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = if (hasStory) {
                Modifier
                  .size(86.dp)
                  .clip(CircleShape)
                  .background(
                    Brush.sweepGradient(listOf(LivoGold, LivoRose, Color(0xFF9333EA), Color(0xFF38BDF8), LivoGold))
                  )
                  .padding(3.dp)
                  .clickable { showTargetStoryViewer = true }
                  .testTag("user_sheet_story_ring")
              } else {
                Modifier.size(80.dp)
              }
            ) {
              UserAvatar(
                photoUrl = targetUser.avatarUrl,
                frameUrl = targetUser.activeFrameUrl,
                equippedFrameId = targetUser.equippedFrameId,
                size = 62.dp
              )
            }
            if (targetCouple != null && targetCouple!!.status.equals("ACTIVE", true)) {
              CompactCpProfileBadge(
                relationship = targetCouple,
                levelDesign = cpLevelDesign,
                modifier = Modifier
                  .align(Alignment.BottomCenter)
                  .offset(y = 6.dp)
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))

          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = targetUser.nickname,
              color = vipNameColor(targetVipLevel, MaterialTheme.colorScheme.onSurface),
              fontWeight = FontWeight.Bold,
              fontSize = 17.sp
            )
            if (adminBadgeCfg.showInProfile) {
              Spacer(modifier = Modifier.width(6.dp))
              AdminBadge(
                role = targetUser.role,
                badgeConfig = adminBadgeCfg,
                size = 20.dp
              )
            }
            Spacer(modifier = Modifier.width(6.dp))
            LevelBadge(level = targetUser.level)
            if (targetCouple != null) {
              Spacer(modifier = Modifier.width(4.dp))
              CpLevelBadge(cpLevel = targetCouple!!.coupleLevel, compact = true)
            }
          }
        }
      }

      if (targetVipLevel > 0) {
        Spacer(modifier = Modifier.height(4.dp))
        VipBadgePill(vipLevel = targetVipLevel)
      }

      // 100-Level Charm & Wealth Pills
      Spacer(modifier = Modifier.height(6.dp))
      val charmSpec = repository.charmWealthLevels.tierPaletteForLevel(targetLevelProgress.charmLevel, "CHARM")
      val wealthSpec = repository.charmWealthLevels.tierPaletteForLevel(targetLevelProgress.wealthLevel, "WEALTH")
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = Color(charmSpec.primaryColorHex).copy(alpha = 0.22f),
          border = BorderStroke(0.8.dp, Color(charmSpec.secondaryColorHex))
        ) {
          Text(
            text = "${charmSpec.badgeIcon} Charm Lv.${targetLevelProgress.charmLevel}",
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
          )
        }
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = Color(wealthSpec.primaryColorHex).copy(alpha = 0.22f),
          border = BorderStroke(0.8.dp, Color(wealthSpec.secondaryColorHex))
        ) {
          Text(
            text = "${wealthSpec.badgeIcon} Wealth Lv.${targetLevelProgress.wealthLevel}",
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
          )
        }
      }

      // Custom Assigned Badges (sharp icons ONLY — zero text labels)
      if (targetBadges.isNotEmpty()) {
        val badgeMap = allCustomBadges.associateBy { it.badgeId }
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(targetBadges, key = { it.badgeId }) { assign ->
            val b = badgeMap[assign.badgeId]
            if (b != null) {
              Surface(
                shape = CircleShape,
                color = DarkSurfaceCard,
                border = BorderStroke(0.9.dp, LivoGold.copy(alpha = 0.65f)),
                modifier = Modifier.size(28.dp)
              ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                  if (b.imageUrl.isNotBlank()) {
                    LivoMediaImage(model = b.imageUrl, contentDescription = b.name, modifier = Modifier.size(20.dp).clip(CircleShape))
                  } else {
                    Text(b.iconEmoji, fontSize = 14.sp)
                  }
                }
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(6.dp))
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        RoleBadge(role = targetUser.role)
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(
            modifier = Modifier
              .size(7.dp)
              .clip(CircleShape)
              .background(if (targetUser.isOnline) SpeakingGreen else TextTertiary)
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = if (targetUser.isOnline) "Online" else "Offline",
            color = if (targetUser.isOnline) SpeakingGreen else TextTertiary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
          )
        }
      }

      val resolvedCountry = com.example.data.model.LivoCountries.findByCodeOrName(
        targetUser.countryCode.ifBlank { targetUser.countryName }
      )
      val cFlag = targetUser.countryFlag.ifBlank { resolvedCountry?.flag.orEmpty() }
      val cName = targetUser.countryName.ifBlank { resolvedCountry?.name ?: targetUser.countryCode }
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "Livo ID: ${targetUser.livoId} • ${listOf(cFlag, cName).filter { it.isNotBlank() }.joinToString(" ")}",
        color = if (themeState.isLightMode) LivoViolet else LivoCyanLight,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold
      )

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
          color = LivoRose.copy(alpha = 0.18f)
        ) {
          Text(
            text = "${cpPartner.relationshipType} with ${cpPartner.partnerName}",
            color = LivoRose,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
          )
        }
      }

      if (targetUser.bio.isNotBlank()) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = targetUser.bio,
          color = TextSecondary,
          fontSize = 12.sp,
          textAlign = TextAlign.Center
        )
      }

      val nowMillis = System.currentTimeMillis()
      val activeDecorationsCount = remember(targetDecorations, nowMillis) {
        targetDecorations.count { it.expiresAt <= 0L || it.expiresAt > nowMillis }
      }
      val hasGenderOrAge = (!targetUser.gender.isBlank() && !targetUser.gender.equals("unspecified", true)) ||
        computeAgeFromDob(targetUser.dateOfBirth) != null
      if (hasGenderOrAge || isMutualFriend || targetAgency != null || activeDecorationsCount > 0) {
        Spacer(modifier = Modifier.height(10.dp))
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
              Surface(shape = RoundedCornerShape(8.dp), color = SpeakingGreen.copy(alpha = 0.16f), border = BorderStroke(0.7.dp, SpeakingGreen.copy(alpha = 0.5f))) {
                Text("Mutual Friend", color = SpeakingGreen, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
              }
            }
          }
          if (targetAgency != null) {
            item {
              Surface(shape = RoundedCornerShape(8.dp), color = DarkSurfaceCard, border = BorderStroke(0.7.dp, LivoGold.copy(alpha = 0.45f))) {
                Text("Agency: ${targetAgency.name} (#${targetAgency.agencyCode})", color = LivoGold, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
              }
            }
          }
          if (activeDecorationsCount > 0) {
            item {
              Surface(shape = RoundedCornerShape(8.dp), color = DarkSurfaceCard, border = BorderStroke(0.7.dp, Color(0xFFA855F7).copy(alpha = 0.5f))) {
                Text("✨ $activeDecorationsCount Decorations", color = Color(0xFFC084FC), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
              }
            }
          }
        }
      }

      if (targetLivoPosts.isNotEmpty()) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = "LIVO Posts (${targetLivoPosts.size})",
          color = MaterialTheme.colorScheme.onSurface,
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.align(Alignment.Start)
        )
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          items(targetLivoPosts, key = { it.id }) { post ->
            Box(
              modifier = Modifier
                .width(72.dp)
                .height(98.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(DarkSurfaceCard)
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

      Spacer(modifier = Modifier.height(14.dp))
      HorizontalDivider(color = DarkSurfaceBorder)
      Spacer(modifier = Modifier.height(12.dp))

      // Stats row
      Row(
        horizontalArrangement = Arrangement.SpaceEvenly,
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable { activeSocialListType = SocialListType.FOLLOWERS }
            .testTag("user_sheet_followers_stat")
        ) {
          Text(text = "${targetUser.followersCount}", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          Text(text = "Followers", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        }
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable { activeSocialListType = SocialListType.FOLLOWING }
            .testTag("user_sheet_following_stat")
        ) {
          Text(text = "${targetUser.followingCount}", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          Text(text = "Following", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(text = String.format("%,d", targetLevelProgress.wealthPoints), color = LivoGold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          Text(text = "Wealth 🪙", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(text = String.format("%,d", targetLevelProgress.charmPoints), color = LivoRose, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          Text(text = "Charm ✨", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      // Actions
      if (!isMe) {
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
            colors = ButtonDefaults.buttonColors(
              containerColor = if (isFollowing) DarkSurfaceBorder else LivoViolet
            ),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
          ) {
            Icon(
              imageVector = if (isFollowing) Icons.Default.PersonRemove else Icons.Default.PersonAdd,
              contentDescription = null,
              modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(if (isFollowing) "Following" else "Follow", fontSize = 12.sp)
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
            colors = ButtonDefaults.buttonColors(
              containerColor = if (isMutualFriend) LivoCyan else DarkSurfaceBorder
            ),
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("profile_message_button")
          ) {
            Icon(
              Icons.Default.Chat,
              contentDescription = "Message",
              tint = if (isMutualFriend) Color.Black else Color.White.copy(alpha = 0.7f),
              modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = if (isMutualFriend) "Message" else "Friends Only",
              color = if (isMutualFriend) Color.Black else Color.White.copy(alpha = 0.7f),
              fontWeight = FontWeight.Bold,
              fontSize = 11.sp
            )
          }

          Button(
            onClick = { showGiftModal = true },
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = LivoRose),
            modifier = Modifier.weight(1.1f).heightIn(min = 48.dp)
          ) {
            Text("🎁", fontSize = 14.sp)
            Spacer(modifier = Modifier.width(4.dp))
            Text("Gift", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
          }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedButton(
            onClick = { showCpRequestDialog = true },
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = LivoRose),
            border = BorderStroke(1.dp, LivoRose.copy(alpha = 0.55f)),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("profile_send_cp_request_button")
          ) {
            Icon(Icons.Default.Favorite, contentDescription = "Send CP Request", modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Send CP", fontSize = 12.sp, fontWeight = FontWeight.Bold)
          }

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
            colors = ButtonDefaults.outlinedButtonColors(contentColor = LivoCyanLight),
            border = BorderStroke(1.dp, LivoCyan.copy(alpha = 0.55f)),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("profile_mention_button")
          ) {
            Icon(Icons.Default.AlternateEmail, contentDescription = "Mention User", modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("@Mention", fontSize = 12.sp, fontWeight = FontWeight.Bold)
          }
        }

        if (activeRoom != null && canInviteToSeat && onInviteToSeat != null) {
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedButton(
            onClick = onInviteToSeat,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = SpeakingGreen),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("profile_invite_to_seat_button")
          ) {
            Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "Invite to Seat in ${activeRoom.title}",
              fontWeight = FontWeight.SemiBold,
              fontSize = 12.sp
            )
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Moderation / Safety: Report & Block
        Row(
          horizontalArrangement = Arrangement.Center,
          modifier = Modifier.fillMaxWidth()
        ) {
          TextButton(onClick = { showReportDialog = true }) {
            Icon(Icons.Default.Flag, contentDescription = null, tint = TextTertiary, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Report User", color = TextTertiary, fontSize = 11.sp)
          }

          Spacer(modifier = Modifier.width(16.dp))

          TextButton(
            onClick = {
              coroutineScope.launch {
                repository.blockUser(user.id, user.nickname)
                Toast.makeText(context, "User blocked", Toast.LENGTH_SHORT).show()
                onDismiss()
              }
            }
          ) {
            Icon(Icons.Default.Block, contentDescription = null, tint = LivoRose, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Block User", color = LivoRose, fontSize = 11.sp)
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
