package com.example.ui.screens.profile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Female
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Male
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.LivoCountries
import com.example.data.model.UserEntity
import com.example.data.repository.CuteIdFrameOwnershipStore
import com.example.ui.components.AnimatedUserIdBanner
import com.example.ui.components.CharmLevelBadge
import com.example.ui.components.LivoMediaImage
import com.example.ui.components.UserAvatar
import com.example.ui.components.WealthLevelBadge
import com.example.ui.components.rememberLiveMiloDisplayId
import com.example.ui.theme.LivoGold
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class OwnedProfileBadgeInfo(
  val id: String,
  val name: String,
  val imageUrl: String,
  val categoryLabel: String,
  val statusLabel: String,
  val description: String
)

/**
 * Calculates real age from YYYY-MM-DD (or similar) date of birth string; returns null when missing.
 */
fun computeRealAgeFromDob(dob: String): Int? {
  val clean = dob.trim()
  if (clean.isBlank()) return null
  val formats = listOf("yyyy-MM-dd", "dd/MM/yyyy", "MM/dd/yyyy", "yyyy/MM/dd")
  val parsed = formats.firstNotNullOfOrNull { pattern ->
    runCatching {
      SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse(clean)
    }.getOrNull()
  } ?: return null

  val birth = Calendar.getInstance().apply { time = parsed }
  val now = Calendar.getInstance()
  var age = now.get(Calendar.YEAR) - birth.get(Calendar.YEAR)
  if (now.get(Calendar.DAY_OF_YEAR) < birth.get(Calendar.DAY_OF_YEAR)) age--
  return age.takeIf { it in 13..120 }
}

/**
 * Clean, compact, premium Profile Identity Header matching exact requested hierarchy:
 * 1. DP & Username side-by-side in one horizontal row
 * 2. Country Flag + Gender Icon + Real Age directly below username
 * 3. Wealth Level Badge & Charm Level Badge directly below Country/Gender/Age
 * 4. Owned/Equipped Badges row (tap any badge for details)
 * 5. Permanent Normal User ID + compact Cute ID Frame (ONLY if this user owns & equipped it)
 */
@Composable
fun ProfileIdentityHeader(
  user: UserEntity?,
  equippedFrameUrl: String?,
  isUploadingAvatar: Boolean,
  nameColor: Color,
  wealthLevel: Int,
  charmLevel: Int,
  ownedBadges: List<OwnedProfileBadgeInfo>,
  onAvatarClick: () -> Unit,
  onEditClick: () -> Unit,
  onMyRoomClick: (() -> Unit)? = null,
  onWealthClick: () -> Unit,
  onCharmClick: () -> Unit
) {
  val context = LocalContext.current
  val userId = user?.id.orEmpty().trim()
  var selectedBadge by remember { mutableStateOf<OwnedProfileBadgeInfo?>(null) }

  // Strict individual per-user Cute ID frame ownership listener backed by Firestore
  DisposableEffect(userId) {
    if (userId.isNotBlank()) CuteIdFrameOwnershipStore.retainListener(context, userId)
    onDispose {
      if (userId.isNotBlank()) CuteIdFrameOwnershipStore.releaseListener(userId)
    }
  }
  val allCuteStates by CuteIdFrameOwnershipStore.states.collectAsState()
  val myCuteState = remember(allCuteStates, userId) {
    if (userId.isBlank()) null else allCuteStates[userId] ?: CuteIdFrameOwnershipStore.currentState(context, userId)
  }
  val showCuteFrame = myCuteState?.shouldDisplayCuteFrame == true

  val liveId = rememberLiveMiloDisplayId(userId = user?.id, fallbackNumericId = user?.livoId)
  val countryFlag = remember(user?.countryCode, user?.countryFlag) {
    user?.countryFlag?.takeIf { it.isNotBlank() }
      ?: LivoCountries.findByCode(user?.countryCode.orEmpty())?.flag.orEmpty()
  }
  val realAge = remember(user?.dateOfBirth) { computeRealAgeFromDob(user?.dateOfBirth.orEmpty()) }
  val genderClean = user?.gender.orEmpty().trim().lowercase(Locale.US)
  val hasGenderMeta = genderClean == "male" || genderClean == "female" || genderClean == "m" || genderClean == "f"

  Column(
    verticalArrangement = Arrangement.spacedBy(5.dp),
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 6.dp)
      .testTag("profile_top_identity_header")
  ) {
    // 1. DP & Username side-by-side in one horizontal row (+ Edit button)
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.fillMaxWidth()
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(70.dp)
          .clickable(onClick = onAvatarClick)
          .testTag("profile_top_avatar_button")
      ) {
        UserAvatar(
          photoUrl = user?.photoBase64?.ifBlank { user.avatarUrl }.orEmpty(),
          size = 62.dp,
          frameUrl = equippedFrameUrl
        )
        if (isUploadingAvatar) {
          CircularProgressIndicator(
            color = LivoGold,
            strokeWidth = 2.dp,
            modifier = Modifier.size(22.dp)
          )
        }
      }

      Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.weight(1f)
      ) {
        // 1. Username aligned horizontally with DP
        Text(
          text = user?.nickname?.ifBlank { "MILO User" } ?: "MILO User",
          color = nameColor,
          fontSize = 18.sp,
          fontWeight = FontWeight.ExtraBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.testTag("profile_top_nickname")
        )

        // 2. Country Flag + Gender Icon + Real Age directly below username
        if (countryFlag.isNotBlank() || hasGenderMeta || realAge != null) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.testTag("profile_country_gender_age_row")
          ) {
            if (countryFlag.isNotBlank()) {
              Text(text = countryFlag, fontSize = 14.sp)
            }
            if (hasGenderMeta || realAge != null) {
              val isFemale = genderClean == "female" || genderClean == "f"
              val isMale = genderClean == "male" || genderClean == "m"
              val pillBg = when {
                isFemale -> Color(0xFFEC4899).copy(alpha = 0.2f)
                isMale -> Color(0xFF38BDF8).copy(alpha = 0.2f)
                else -> MaterialTheme.colorScheme.surfaceVariant
              }
              val pillColor = when {
                isFemale -> Color(0xFFF472B6)
                isMale -> Color(0xFF38BDF8)
                else -> MaterialTheme.colorScheme.onSurfaceVariant
              }
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = pillBg,
                border = BorderStroke(0.6.dp, pillColor.copy(alpha = 0.6f))
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(2.dp),
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                ) {
                  Icon(
                    imageVector = when {
                      isFemale -> Icons.Default.Female
                      isMale -> Icons.Default.Male
                      else -> Icons.Default.Person
                    },
                    contentDescription = if (isFemale) "Female" else if (isMale) "Male" else "Gender",
                    tint = pillColor,
                    modifier = Modifier.size(12.dp)
                  )
                  if (realAge != null) {
                    Text(
                      text = realAge.toString(),
                      color = pillColor,
                      fontSize = 10.sp,
                      fontWeight = FontWeight.Bold
                    )
                  }
                }
              }
            }
          }
        }

        // 3. Wealth Level Badge & Charm Level Badge directly below Country/Gender/Age
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.testTag("profile_level_badges_row")
        ) {
          Box(
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .clickable(onClick = onWealthClick)
              .testTag("profile_wealth_badge_button")
          ) {
            WealthLevelBadge(level = wealthLevel)
          }
          Box(
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .clickable(onClick = onCharmClick)
              .testTag("profile_charm_badge_button")
          ) {
            CharmLevelBadge(level = charmLevel)
          }
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(0.dp)
      ) {
        if (onMyRoomClick != null) {
          IconButton(
            onClick = onMyRoomClick,
            modifier = Modifier
              .size(48.dp)
              .testTag("profile_top_my_room_button")
          ) {
            Icon(
              imageVector = Icons.Default.Home,
              contentDescription = "Open My Room",
              tint = LivoGold
            )
          }
        }
        IconButton(
          onClick = onEditClick,
          modifier = Modifier
            .size(48.dp)
            .testTag("profile_top_edit_button")
        ) {
          Icon(
            imageVector = Icons.Default.Edit,
            contentDescription = "Edit Profile",
            tint = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
    }

    // 4. Owned/Equipped User Badges directly below Level Badges (image-only, sized like Level badge)
    if (ownedBadges.isNotEmpty()) {
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 2.dp, top = 2.dp)
          .testTag("profile_owned_badges_row")
      ) {
        items(ownedBadges, key = { it.id }) { badge ->
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .size(40.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(
                if (badge.imageUrl.isBlank()) LivoGold.copy(alpha = 0.16f) else Color.Transparent
              )
              .then(
                if (badge.imageUrl.isBlank()) {
                  Modifier.border(1.dp, LivoGold.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                } else Modifier
              )
              .clickable { selectedBadge = badge }
              .testTag("profile_badge_${badge.id}")
          ) {
            if (badge.imageUrl.isNotBlank()) {
              LivoMediaImage(
                model = badge.imageUrl,
                contentDescription = badge.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(38.dp)
              )
            } else {
              Icon(
                imageVector = if (badge.categoryLabel.contains("Tag", true)) {
                  Icons.Default.WorkspacePremium
                } else {
                  Icons.Default.Verified
                },
                contentDescription = badge.name,
                tint = LivoGold,
                modifier = Modifier.size(28.dp)
              )
            }
          }
        }
      }
    }

    // 5. Permanent Normal User ID + Compact Cute ID Frame ONLY for users who own & equipped it
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 2.dp, top = 2.dp)
        .testTag("profile_id_display_row")
    ) {
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier
          .clip(RoundedCornerShape(8.dp))
          .clickable {
            if (liveId.isNotBlank()) {
              val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
              cm?.setPrimaryClip(ClipData.newPlainText("MILO ID", liveId))
              Toast.makeText(context, "ID copied: $liveId", Toast.LENGTH_SHORT).show()
            }
          }
          .testTag("profile_normal_id_chip")
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
          Text(
            text = "ID: ${liveId.ifBlank { "—" }}",
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold
          )
          Icon(
            imageVector = Icons.Default.ContentCopy,
            contentDescription = "Copy ID",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(12.dp)
          )
        }
      }

      // Strictly gated by individual ownership & equipped state
      if (showCuteFrame) {
        AnimatedUserIdBanner(
          userId = user?.id,
          fallbackNumericId = user?.livoId,
          bannerWidth = 108.dp,
          minFontSizeSp = 6f,
          maxFontSizeSp = 13f,
          testTagValue = "profile_top_livo_id"
        )
      }
    }
  }

  // Clickable Badge Details Dialog
  selectedBadge?.let { badge ->
    AlertDialog(
      onDismissRequest = { selectedBadge = null },
      title = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          if (badge.imageUrl.isNotBlank()) {
            LivoMediaImage(model = badge.imageUrl, contentDescription = badge.name, modifier = Modifier.size(28.dp))
          }
          Text(badge.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text("Category: ${badge.categoryLabel}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
          Text("Status: ${badge.statusLabel}", fontSize = 12.sp, color = Color(0xFF16A34A), fontWeight = FontWeight.Bold)
          Spacer(modifier = Modifier.height(2.dp))
          Text(badge.description.ifBlank { "Owned profile badge displayed on your MILO identity." }, fontSize = 12.5.sp)
        }
      },
      confirmButton = {
        TextButton(onClick = { selectedBadge = null }) { Text("Close") }
      }
    )
  }
}
