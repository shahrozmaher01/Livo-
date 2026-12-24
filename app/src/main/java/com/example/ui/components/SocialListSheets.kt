package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Female
import androidx.compose.material.icons.filled.Male
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Transgender
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ProfileVisitEntity
import com.example.data.model.UserEntity
import com.example.data.repository.LivoRepository
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class SocialListType(val title: String) {
  FOLLOWING("Following"),
  FOLLOWERS("Fans / Followers"),
  VISITORS("Profile Visitors")
}

fun computeAgeFromDob(dob: String?): Int? {
  val raw = dob?.trim().orEmpty()
  if (raw.isBlank()) return null
  val parts = raw.split("-", "/", ".")
  if (parts.size < 3) return null
  val year = parts[0].toIntOrNull() ?: return null
  val month = parts[1].toIntOrNull() ?: return null
  val day = parts[2].toIntOrNull() ?: return null
  if (year < 1900 || month !in 1..12 || day !in 1..31) return null
  val today = Calendar.getInstance()
  val birthYear = today.get(Calendar.YEAR)
  val birthMonth = today.get(Calendar.MONTH) + 1
  val birthDay = today.get(Calendar.DAY_OF_MONTH)
  var age = birthYear - year
  if (birthMonth < month || (birthMonth == month && birthDay < day)) {
    age -= 1
  }
  return age.takeIf { it in 13..120 }
}

@Composable
fun GenderAgeCompactBadge(
  gender: String?,
  dateOfBirth: String?,
  modifier: Modifier = Modifier
) {
  val cleanGender = gender?.trim()?.lowercase(Locale.US).orEmpty()
  val hasGender = cleanGender.isNotBlank() && cleanGender != "unspecified"
  val age = remember(dateOfBirth) { computeAgeFromDob(dateOfBirth) }
  if (!hasGender && age == null) return

  val (icon, tint) = when (cleanGender) {
    "male", "m" -> Icons.Default.Male to Color(0xFF38BDF8)
    "female", "f" -> Icons.Default.Female to Color(0xFFF472B6)
    else -> Icons.Default.Transgender to Color(0xFFC084FC)
  }

  Surface(
    shape = RoundedCornerShape(10.dp),
    color = tint.copy(alpha = 0.16f),
    border = BorderStroke(0.7.dp, tint.copy(alpha = 0.5f)),
    modifier = modifier.testTag("profile_gender_age_badge")
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(3.dp),
      modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
      if (hasGender) {
        Icon(
          imageVector = icon,
          contentDescription = cleanGender.replaceFirstChar { it.uppercaseChar() },
          tint = tint,
          modifier = Modifier.size(13.dp)
        )
      }
      if (age != null) {
        Text(
          text = "$age",
          color = tint,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold
        )
      }
    }
  }
}

private fun formatVisitTimestamp(millis: Long): String {
  if (millis <= 0L) return ""
  val diff = (System.currentTimeMillis() - millis).coerceAtLeast(0L)
  val mins = diff / 60_000L
  val hours = mins / 60L
  val days = hours / 24L
  return when {
    mins < 1L -> "Just now"
    mins < 60L -> "${mins}m ago"
    hours < 24L -> "${hours}h ago"
    days < 7L -> "${days}d ago"
    else -> SimpleDateFormat("MMM d", Locale.US).format(Date(millis))
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SocialListSheet(
  profileUserId: String,
  listType: SocialListType,
  repository: LivoRepository,
  onUserClick: (UserEntity) -> Unit,
  onDismiss: () -> Unit
) {
  val themeState = LocalLivoThemeState.current
  val coroutineScope = rememberCoroutineScope()
  val pageSize = 25

  var users by remember(profileUserId, listType) { mutableStateOf<List<UserEntity>>(emptyList()) }
  var visits by remember(profileUserId, listType) { mutableStateOf<List<ProfileVisitEntity>>(emptyList()) }
  var isLoading by remember(profileUserId, listType) { mutableStateOf(true) }
  var hasMore by remember(profileUserId, listType) { mutableStateOf(false) }

  suspend fun loadPage(offset: Int) {
    isLoading = true
    when (listType) {
      SocialListType.FOLLOWERS -> {
        val batch = repository.getFollowersPaged(profileUserId, limit = pageSize, offset = offset)
        users = if (offset == 0) batch.distinctBy { it.id } else (users + batch).distinctBy { it.id }
        hasMore = batch.size >= pageSize
      }
      SocialListType.FOLLOWING -> {
        val batch = repository.getFollowingPaged(profileUserId, limit = pageSize, offset = offset)
        users = if (offset == 0) batch.distinctBy { it.id } else (users + batch).distinctBy { it.id }
        hasMore = batch.size >= pageSize
      }
      SocialListType.VISITORS -> {
        val batch = repository.getProfileVisitsPaged(profileUserId, limit = pageSize, offset = offset)
        visits = if (offset == 0) batch.distinctBy { it.visitorUserId } else (visits + batch).distinctBy { it.visitorUserId }
        hasMore = batch.size >= pageSize
      }
    }
    isLoading = false
  }

  LaunchedEffect(profileUserId, listType) {
    loadPage(0)
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = themeState.elevatedCardColor
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 240.dp, max = 520.dp)
        .padding(horizontal = 16.dp)
        .padding(bottom = 16.dp)
        .testTag("social_list_sheet_${listType.name.lowercase(Locale.US)}")
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Text(
          text = listType.title,
          color = themeState.textPrimary,
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold
        )
        IconButton(onClick = onDismiss) {
          Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "Close",
            tint = themeState.textSecondary
          )
        }
      }

      HorizontalDivider(color = themeState.borderColor)
      Spacer(modifier = Modifier.height(8.dp))

      val isEmpty = if (listType == SocialListType.VISITORS) visits.isEmpty() else users.isEmpty()
      if (isLoading && isEmpty) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier.fillMaxWidth().height(160.dp)
        ) {
          CircularProgressIndicator(color = LivoCyan)
        }
      } else if (isEmpty) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier.fillMaxWidth().height(160.dp)
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
              imageVector = Icons.Default.Person,
              contentDescription = null,
              tint = themeState.textSecondary.copy(alpha = 0.6f),
              modifier = Modifier.size(36.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = when (listType) {
                SocialListType.FOLLOWERS -> "No followers yet"
                SocialListType.FOLLOWING -> "Not following anyone yet"
                SocialListType.VISITORS -> "No profile visitors yet"
              },
              color = themeState.textSecondary,
              fontSize = 13.sp
            )
          }
        }
      } else {
        val levelProgressMap by repository.charmWealthLevels.observeAllProgressMap().collectAsState(initial = emptyMap())
        LazyColumn(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          if (listType == SocialListType.VISITORS) {
            items(visits, key = { it.id }) { visit ->
              val vProg = levelProgressMap[visit.visitorUserId]
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = themeState.cardColor,
                border = BorderStroke(0.7.dp, themeState.borderColor),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable {
                    coroutineScope.launch {
                      val loaded = repository.getUserById(visit.visitorUserId)
                        ?: UserEntity(
                          id = visit.visitorUserId,
                          livoId = visit.visitorLivoId,
                          email = "",
                          nickname = visit.visitorName,
                          avatarUrl = visit.visitorAvatar
                        )
                      onUserClick(loaded)
                    }
                  }
                  .testTag("visitor_row_${visit.visitorUserId}")
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                  UserAvatar(
                    photoUrl = visit.visitorAvatar,
                    size = 40.dp
                  )
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = visit.visitorName.ifBlank { "MILO User" },
                      color = themeState.textPrimary,
                      fontSize = 14.sp,
                      fontWeight = FontWeight.SemiBold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                    if (visit.visitorLivoId > 0L) {
                      Text(
                        text = "ID: ${visit.visitorLivoId}",
                        color = themeState.textSecondary,
                        fontSize = 11.sp
                      )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                      WealthLevelBadge(level = vProg?.wealthLevel ?: 1, compact = true)
                      CharmLevelBadge(level = vProg?.charmLevel ?: 1, compact = true)
                    }
                  }
                  Text(
                    text = formatVisitTimestamp(visit.visitedAt),
                    color = LivoCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                  )
                }
              }
            }
          } else {
            items(users, key = { it.id }) { entry ->
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = themeState.cardColor,
                border = BorderStroke(0.7.dp, themeState.borderColor),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { onUserClick(entry) }
                  .testTag("social_user_row_${entry.id}")
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                  UserAvatar(
                    photoUrl = entry.avatarUrl,
                    frameUrl = entry.activeFrameUrl,
                    equippedFrameId = entry.equippedFrameId,
                    size = 40.dp
                  )
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = entry.nickname.ifBlank { "MILO User" },
                      color = themeState.textPrimary,
                      fontSize = 14.sp,
                      fontWeight = FontWeight.SemiBold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                    Text(
                      text = "ID: ${entry.livoId}",
                      color = themeState.textSecondary,
                      fontSize = 11.sp
                    )
                  }
                  val entryProg = levelProgressMap[entry.id]
                  Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                      WealthLevelBadge(level = entryProg?.wealthLevel ?: 1, compact = true)
                      CharmLevelBadge(level = entryProg?.charmLevel ?: 1, compact = true)
                    }
                  }
                }
              }
            }
          }

          if (hasMore) {
            item {
              TextButton(
                onClick = {
                  val nextOffset = if (listType == SocialListType.VISITORS) visits.size else users.size
                  coroutineScope.launch { loadPage(nextOffset) }
                },
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
              ) {
                Text(
                  text = if (isLoading) "Loading..." else "Load more",
                  color = LivoCyan,
                  fontWeight = FontWeight.Bold
                )
              }
            }
          }
        }
      }
    }
  }
}
