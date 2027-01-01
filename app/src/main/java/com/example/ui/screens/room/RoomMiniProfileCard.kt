package com.example.ui.screens.room

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Female
import androidx.compose.material.icons.filled.Male
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AgencyMemberEntity
import com.example.data.model.ProfileCardEntity
import com.example.data.model.RoleAssetType
import com.example.data.model.UserEntity
import com.example.data.model.UserLevelProgressEntity
import com.example.data.repository.LivoRepository
import com.example.data.repository.UserVipExtras
import com.example.data.repository.observeAllProfileCards
import com.example.ui.components.CharmLevelBadge
import com.example.ui.components.LivoMediaImage
import com.example.ui.components.UserAvatar
import com.example.ui.components.VipBadgePill
import com.example.ui.components.WealthLevelBadge
import com.example.ui.screens.vip.VipTierThemes
import com.example.ui.screens.vip.vipTierMediaFor
import com.example.ui.theme.LivoGold
import kotlinx.coroutines.launch

/**
 * Compact bottom-anchored mini profile card shown whenever tapping a user
 * (including yourself) inside a Voice Room. Displays the user's equipped
 * Profile Card exclusively here, with protruding unboxed avatar frame.
 * Tapping the DP/avatar opens the full-screen UserProfileSheet.
 */
@Composable
fun RoomMiniProfileCard(
  user: UserEntity,
  repository: LivoRepository,
  onDismiss: () -> Unit,
  onOpenFullProfile: (UserEntity) -> Unit,
  onMentionReminder: (String) -> Unit,
  onOpenChat: (String) -> Unit,
  onSendGift: (String) -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val liveUser by repository.observeUserById(user.id).collectAsState(initial = user)
  val targetUser = liveUser ?: user
  val isMe = currentUser?.id == targetUser.id

  val targetVipLevel by repository.vip.observeActiveVipLevel(targetUser.id).collectAsState(initial = 0)
  val targetVipExtras by repository.vip.entitlements
    .observeExtras(targetUser.id)
    .collectAsState(initial = UserVipExtras())
  val targetLevelProgress by repository.charmWealthLevels
    .observeUserProgress(targetUser.id)
    .collectAsState(initial = UserLevelProgressEntity(userId = targetUser.id))
  val targetBadges by repository.managerAssets
    .observeUserBadges(targetUser.id)
    .collectAsState(initial = emptyList())
  val allCustomBadges by repository.managerAssets
    .observeAllBadges()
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
  val agencies by repository.observeAgencies().collectAsState(initial = emptyList())

  var targetAgencyMembership by remember(targetUser.id) { mutableStateOf<AgencyMemberEntity?>(null) }
  LaunchedEffect(targetUser.id, agencies) {
    targetAgencyMembership = repository.getUserAgencyMembership(targetUser.id)
  }
  val targetAgency = remember(agencies, targetAgencyMembership, targetUser.id) {
    agencies.firstOrNull { it.ownerId == targetUser.id || it.id == targetAgencyMembership?.agencyId }
  }

  val equippedProfileCard = remember(
    targetUser.equippedProfileCardId,
    allProfileCards,
    targetDecorations,
    allRoleAssets,
    targetRoleInventory
  ) {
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
          description = "Exclusive VIP $lvl Profile Card",
          mediaUrl = ""
        )
      } else null
  }

  val vipProfileCardDrawableRes = remember(equippedProfileCard) {
    val id = equippedProfileCard?.cardId.orEmpty()
    if (equippedProfileCard?.mediaUrl.isNullOrBlank() && id.startsWith("vip_profile_card_")) {
      val lvl = id.removePrefix("vip_profile_card_").toIntOrNull()?.coerceIn(1, 7) ?: 1
      vipTierMediaFor(lvl).profileCardRes
    } else null
  }

  val badgeMap = remember(allCustomBadges) { allCustomBadges.associateBy { it.badgeId } }
  val displayId = if (targetUser.livoId > 0L) targetUser.livoId.toString() else targetUser.id.take(8)
  val targetHighlightLvl = VipTierThemes.levelFromVipItemId(
    targetVipExtras.equippedHighlightNameId,
    "vip_highlight_name"
  )
  val resolvedNameColor = targetHighlightLvl?.let {
    VipTierThemes.forLevel(it).accentBright
  } ?: Color(0xFFFFE57F)

  var isFollowing by remember(targetUser.id) { mutableStateOf(false) }
  var showReportDialog by remember { mutableStateOf(false) }
  var reportReason by remember { mutableStateOf("") }

  LaunchedEffect(targetUser.id) {
    if (!isMe) {
      isFollowing = repository.isFollowing(targetUser.id)
    }
  }

  BackHandler(onBack = onDismiss)

  val topShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
  val genderClean = targetUser.gender.trim().lowercase()
  val genderIcon: ImageVector? = when (genderClean) {
    "male", "m" -> Icons.Default.Male
    "female", "f" -> Icons.Default.Female
    else -> null
  }
  val genderColor = when (genderClean) {
    "male", "m" -> Color(0xFF38BDF8)
    "female", "f" -> Color(0xFFF472B6)
    else -> Color.White
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black.copy(alpha = 0.42f))
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = onDismiss
      )
      .testTag("room_mini_profile_backdrop"),
    contentAlignment = Alignment.BottomCenter
  ) {
    AnimatedVisibility(
      visible = true,
      enter = fadeIn() + slideInVertically { it / 2 },
      exit = fadeOut() + slideOutVertically { it / 2 }
    ) {
      // Outer wrapper leaves vertical headroom so avatar frame overflows above card without clipping
      Box(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 520.dp)
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = {}
          )
          .testTag("room_mini_profile_card")
      ) {
        val hasWideVipCard = vipProfileCardDrawableRes != null || !equippedProfileCard?.mediaUrl.isNullOrBlank()
        // Main Card Body positioned cleanly below the winged top crown banner
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (hasWideVipCard) 64.dp else 56.dp)
            .clip(topShape)
            .background(
              Brush.verticalGradient(
                listOf(
                  Color(0xFF31145A),
                  Color(0xFF1A0D32),
                  Color(0xFF0C0716)
                )
              )
            )
            .border(
              BorderStroke(
                1.2.dp,
                Brush.verticalGradient(
                  listOf(Color(0xFFFFD54F).copy(alpha = 0.72f), Color(0x33FFD54F), Color.Transparent)
                )
              ),
              topShape
            )
        ) {
          // Subtle radial ambient glow behind name & badges
          Box(
            modifier = Modifier
              .matchParentSize()
              .background(
                Brush.verticalGradient(
                  0.0f to Color.Black.copy(alpha = 0.08f),
                  0.5f to Color(0xFF120820).copy(alpha = 0.45f),
                  1.0f to Color(0xFF0B0614).copy(alpha = 0.92f)
                )
              )
          )

          // Top-right floating Star (Favorite/Follow) & Report buttons
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
              .align(Alignment.TopEnd)
              .padding(top = 12.dp, end = 12.dp)
          ) {
            if (!isMe) {
              Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.45f),
                border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.25f)),
                modifier = Modifier
                  .size(48.dp)
                  .clip(CircleShape)
                  .clickable {
                    scope.launch {
                      repository.toggleFollow(targetUser.id)
                      isFollowing = !isFollowing
                      val msg = if (isFollowing) "Followed ${targetUser.nickname}" else "Removed from favorites"
                      Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                  }
                  .testTag("mini_profile_favorite_button")
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = if (isFollowing) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = "Favorite user",
                    tint = if (isFollowing) Color(0xFFFFD54F) else Color.White,
                    modifier = Modifier.size(22.dp)
                  )
                }
              }

              Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.45f),
                border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.25f)),
                modifier = Modifier
                  .size(48.dp)
                  .clip(CircleShape)
                  .clickable { showReportDialog = true }
                  .testTag("mini_profile_report_button")
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = "Report user",
                    tint = Color(0xFFFF8A80),
                    modifier = Modifier.size(20.dp)
                  )
                }
              }
            }
          }

          // Foreground Content
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = if (hasWideVipCard) 84.dp else 66.dp, start = 16.dp, end = 16.dp)
              .navigationBarsPadding()
              .padding(bottom = 18.dp)
          ) {
            // Name + Gender Badge
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.Center,
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
            ) {
              Text(
                text = targetUser.nickname,
                style = TextStyle(
                  color = resolvedNameColor,
                  fontSize = 20.sp,
                  fontWeight = FontWeight.ExtraBold,
                  shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.78f),
                    offset = Offset(0f, 2f),
                    blurRadius = 6f
                  )
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
              )
              if (genderIcon != null) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(genderColor)
                ) {
                  Icon(
                    imageVector = genderIcon,
                    contentDescription = genderClean,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp)
                  )
                }
              }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Copyable ID Row with Golden ID Pill
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
              modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(Color.Black.copy(alpha = 0.40f))
                .border(0.7.dp, LivoGold.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                .clickable {
                  val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                  cm?.setPrimaryClip(ClipData.newPlainText("MILO ID", displayId))
                  Toast.makeText(context, "ID copied: $displayId", Toast.LENGTH_SHORT).show()
                }
                .padding(horizontal = 10.dp, vertical = 4.dp)
                .testTag("mini_profile_copy_id")
            ) {
              Surface(
                shape = RoundedCornerShape(4.dp),
                color = LivoGold
              ) {
                Text(
                  text = "ID",
                  color = Color(0xFF1A102E),
                  fontSize = 9.sp,
                  fontWeight = FontWeight.Black,
                  modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
              }
              Text(
                text = displayId,
                color = Color(0xFFFFF3C4),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
              )
              Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = "Copy ID",
                tint = Color(0xFFFFE082),
                modifier = Modifier.size(12.dp)
              )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Wealth, Charm, VIP & Agency Badges Row
            LazyRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.fillMaxWidth()
            ) {
              item { WealthLevelBadge(level = targetLevelProgress.wealthLevel) }
              item { CharmLevelBadge(level = targetLevelProgress.charmLevel) }
              if (targetVipLevel > 0) {
                item { VipBadgePill(vipLevel = targetVipLevel, compact = true) }
              }
              targetAgency?.let { agency ->
                item {
                  Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xFF1D4ED8).copy(alpha = 0.85f),
                    border = BorderStroke(0.8.dp, Color(0xFF93C5FD))
                  ) {
                    Text(
                      text = agency.name.take(12),
                      color = Color.White,
                      fontSize = 10.sp,
                      fontWeight = FontWeight.Bold,
                      maxLines = 1,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                  }
                }
              }
            }

            // Image-Only Earned Badges Row
            val visibleBadges = remember(targetBadges, badgeMap) {
              targetBadges.mapNotNull { badgeMap[it.badgeId] }.take(8)
            }
            if (visibleBadges.isNotEmpty()) {
              Spacer(modifier = Modifier.height(8.dp))
              LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
              ) {
                items(visibleBadges, key = { it.badgeId }) { b ->
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(34.dp)
                  ) {
                    if (b.imageUrl.isNotBlank()) {
                      LivoMediaImage(
                        model = b.imageUrl,
                        contentDescription = b.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(32.dp)
                      )
                    } else {
                      Text(text = b.iconEmoji, fontSize = 22.sp)
                    }
                  }
                }
              }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 4 Bottom Glossy Action Buttons (Follow / @Reminder / Chat / Gift)
            Row(
              horizontalArrangement = Arrangement.SpaceEvenly,
              verticalAlignment = Alignment.Top,
              modifier = Modifier.fillMaxWidth()
            ) {
              MiniCardActionButton(
                label = when {
                  isMe -> "Profile"
                  isFollowing -> "Following"
                  else -> "Follow"
                },
                icon = when {
                  isMe -> Icons.Default.Person
                  isFollowing -> Icons.Default.Favorite
                  else -> Icons.Default.FavoriteBorder
                },
                bgBrush = if (isFollowing && !isMe) {
                  Brush.verticalGradient(listOf(Color(0xFFFB7185), Color(0xFFBE123C)))
                } else {
                  Brush.verticalGradient(listOf(Color(0xFF9F5A6A).copy(alpha = 0.88f), Color(0xFF5D2A38).copy(alpha = 0.90f)))
                },
                testTag = "mini_profile_follow_button",
                onClick = {
                  if (isMe) {
                    onDismiss()
                    onOpenFullProfile(targetUser)
                  } else {
                    scope.launch {
                      repository.toggleFollow(targetUser.id)
                      isFollowing = !isFollowing
                      val msg = if (isFollowing) "Followed ${targetUser.nickname}" else "Unfollowed ${targetUser.nickname}"
                      Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                  }
                }
              )

              MiniCardActionButton(
                label = "@Reminder",
                icon = Icons.Default.AlternateEmail,
                bgBrush = Brush.verticalGradient(
                  listOf(Color(0xFFB59F76).copy(alpha = 0.88f), Color(0xFF6B5836).copy(alpha = 0.90f))
                ),
                testTag = "mini_profile_mention_button",
                onClick = {
                  onDismiss()
                  onMentionReminder(targetUser.nickname)
                }
              )

              MiniCardActionButton(
                label = "Chat",
                icon = Icons.Default.ChatBubble,
                bgBrush = Brush.verticalGradient(
                  listOf(Color(0xFF67C1CE).copy(alpha = 0.90f), Color(0xFF287584).copy(alpha = 0.92f))
                ),
                testTag = "mini_profile_chat_button",
                onClick = {
                  onDismiss()
                  if (isMe) {
                    onOpenFullProfile(targetUser)
                  } else {
                    onOpenChat(targetUser.id)
                  }
                }
              )

              MiniCardActionButton(
                label = "Gift",
                icon = Icons.Default.CardGiftcard,
                bgBrush = Brush.verticalGradient(
                  listOf(Color(0xFF8E90C7).copy(alpha = 0.90f), Color(0xFF4C4E86).copy(alpha = 0.92f))
                ),
                testTag = "mini_profile_gift_button",
                onClick = {
                  onDismiss()
                  onSendGift(targetUser.id)
                }
              )
            }
          }
        }

        // Natural wide winged VIP/Custom Profile Card banner with DP centered cleanly inside cutout
        if (hasWideVipCard) {
          val cardHeight = 136.dp
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .fillMaxWidth()
              .height(cardHeight)
              .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                  onDismiss()
                  onOpenFullProfile(targetUser)
                }
              )
              .testTag("mini_profile_avatar_to_full")
          ) {
            // Circular DP placed strictly BEHIND the transparent cutout of the winged card
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .offset(y = (-6).dp)
                .size(86.dp)
                .clip(CircleShape)
                .background(Color(0xFF140A26))
            ) {
              UserAvatar(
                photoUrl = targetUser.photoBase64.ifBlank { targetUser.avatarUrl },
                frameUrl = null,
                equippedFrameId = null,
                size = 84.dp
              )
            }
            // Wide winged profile card frame drawn naturally over DP cutout (zero zoom/stretch)
            when {
              !equippedProfileCard?.mediaUrl.isNullOrBlank() -> {
                LivoMediaImage(
                  model = equippedProfileCard?.mediaUrl.orEmpty(),
                  contentDescription = equippedProfileCard?.name ?: "Profile Card",
                  contentScale = ContentScale.Fit,
                  modifier = Modifier.fillMaxSize()
                )
              }
              vipProfileCardDrawableRes != null -> {
                Image(
                  painter = painterResource(vipProfileCardDrawableRes),
                  contentDescription = equippedProfileCard?.name ?: "VIP Profile Card",
                  contentScale = ContentScale.Fit,
                  modifier = Modifier.fillMaxSize()
                )
              }
            }
          }
        } else {
          // Protruding UNBOXED Avatar Frame — Tap DP to open FULL-SCREEN UserProfileSheet!
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(120.dp)
              .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                  onDismiss()
                  onOpenFullProfile(targetUser)
                }
              )
              .testTag("mini_profile_avatar_to_full")
          ) {
            UserAvatar(
              photoUrl = targetUser.photoBase64.ifBlank { targetUser.avatarUrl },
              frameUrl = targetUser.activeFrameUrl,
              equippedFrameId = targetUser.equippedFrameId,
              size = 74.dp,
              frameScale = 1.48f
            )
          }
        }
      }
    }
  }

  if (showReportDialog) {
    AlertDialog(
      onDismissRequest = { showReportDialog = false },
      containerColor = Color(0xFF1F1633),
      title = { Text("Report ${targetUser.nickname}", color = Color.White, fontWeight = FontWeight.Bold) },
      text = {
        OutlinedTextField(
          value = reportReason,
          onValueChange = { reportReason = it },
          label = { Text("Reason", color = Color(0xFFD1C4E9)) },
          placeholder = { Text("Describe the issue") },
          colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = LivoGold,
            unfocusedBorderColor = Color.White.copy(alpha = 0.3f)
          ),
          modifier = Modifier.fillMaxWidth()
        )
      },
      confirmButton = {
        Button(
          onClick = {
            val clean = reportReason.trim().ifBlank { "Reported from room profile card" }
            scope.launch {
              repository.report("USER", targetUser.id, targetUser.nickname, clean, "")
              Toast.makeText(context, "Report submitted", Toast.LENGTH_SHORT).show()
              showReportDialog = false
              reportReason = ""
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
          modifier = Modifier.heightIn(min = 48.dp)
        ) {
          Text("Submit", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showReportDialog = false },
          modifier = Modifier.heightIn(min = 48.dp)
        ) {
          Text("Cancel", color = Color(0xFFD1C4E9))
        }
      }
    )
  }
}

@Composable
private fun MiniCardActionButton(
  label: String,
  icon: ImageVector,
  bgBrush: Brush,
  testTag: String,
  onClick: () -> Unit
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier
      .widthIn(min = 66.dp)
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = onClick
      )
      .testTag(testTag)
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(54.dp)
        .clip(CircleShape)
        .background(bgBrush)
        .border(
          BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
          CircleShape
        )
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = Color.White,
        modifier = Modifier.size(24.dp)
      )
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = label,
      color = Color.White.copy(alpha = 0.94f),
      fontSize = 11.5.sp,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}
