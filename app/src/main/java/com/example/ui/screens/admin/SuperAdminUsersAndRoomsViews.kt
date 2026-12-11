package com.example.ui.screens.admin

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.components.LivoMediaImage
import com.example.ui.screens.enterprise.*
import kotlinx.coroutines.launch

@Composable
fun SuperAdminUserManagementView(
  repository: LivoRepository,
  onOpenWalletForUser: (UserEntity) -> Unit = {}
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val allUsers by repository.superAdmin.observeAllUsers().collectAsState(initial = emptyList())

  var searchQuery by remember { mutableStateOf("") }
  var editingUser by remember { mutableStateOf<UserEntity?>(null) }
  var suspendingUser by remember { mutableStateOf<UserEntity?>(null) }
  var confirmBanUser by remember { mutableStateOf<UserEntity?>(null) }
  var socialInspectUser by remember { mutableStateOf<UserEntity?>(null) }

  val filtered = remember(searchQuery, allUsers) {
    val q = searchQuery.trim()
    if (q.isBlank()) allUsers
    else allUsers.filter {
      it.livoId.toString().contains(q) ||
        it.nickname.contains(q, ignoreCase = true) ||
        it.email.contains(q, ignoreCase = true)
    }
  }

  LazyColumn(
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier.fillMaxSize().testTag("super_admin_users_list")
  ) {
    item {
      EnterpriseSectionBanner(
        title = "Module 2 — User Management",
        subtitle = "Search by Livo ID, name, or email. Edit profiles, verify badges, assign levels/roles, ban/suspend/restore, and manage social connections.",
        badgeText = "${allUsers.size} USERS",
        icon = Icons.Default.People
      )
    }

    item {
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        label = { Text("Search LIVO ID, Name, or Email") },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search users") },
        singleLine = true,
        colors = enterpriseTextFieldColors(),
        modifier = Modifier.fillMaxWidth().testTag("sa_user_search_input")
      )
    }

    if (filtered.isEmpty()) {
      item {
        Card(colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard), modifier = Modifier.fillMaxWidth()) {
          Text("No registered users matched your search.", color = EnterpriseColors.TextMuted, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
        }
      }
    } else {
      items(filtered, key = { it.id }) { u ->
        val now = System.currentTimeMillis()
        val isSuspended = u.isCurrentlySuspended(now)
        val isMaster = u.isPrimarySuperOfficialId()
        Card(
          shape = RoundedCornerShape(12.dp),
          colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
          border = BorderStroke(
            0.8.dp,
            when {
              u.isBanned -> EnterpriseColors.Crimson.copy(alpha = 0.6f)
              isSuspended -> EnterpriseColors.GoldPrimary.copy(alpha = 0.6f)
              isMaster -> EnterpriseColors.GoldBorder
              else -> EnterpriseColors.BorderSubtle
            }
          ),
          modifier = Modifier.fillMaxWidth().testTag("sa_user_card_${u.livoId}")
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
              Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                LivoMediaImage(
                  model = u.avatarUrl,
                  contentDescription = u.nickname,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.size(44.dp).clip(CircleShape)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(u.nickname, color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (u.isVerified) {
                      Spacer(modifier = Modifier.width(4.dp))
                      Icon(Icons.Default.Verified, contentDescription = "Verified", tint = EnterpriseColors.Sky, modifier = Modifier.size(15.dp))
                    }
                  }
                  Text("LIVO ${u.livoId} • Lv.${u.level} • ${u.role.displayName}", color = EnterpriseColors.GoldBright, fontSize = 11.sp)
                  Text("${u.countryFlag} ${u.email.ifBlank { "No email" }}", color = EnterpriseColors.TextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
              Column(horizontalAlignment = Alignment.End) {
                when {
                  u.isBanned -> EnterpriseStatusPill("BANNED", EnterpriseColors.Crimson)
                  isSuspended -> EnterpriseStatusPill("SUSPENDED", EnterpriseColors.GoldPrimary)
                  isMaster -> EnterpriseStatusPill("SUPER OFFICIAL", EnterpriseColors.GoldBright)
                  else -> EnterpriseStatusPill("ACTIVE", EnterpriseColors.Emerald)
                }
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
              OutlinedButton(
                onClick = { editingUser = u },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("sa_edit_user_${u.livoId}")
              ) { Text("Edit", fontSize = 11.sp, color = EnterpriseColors.Sky) }

              OutlinedButton(
                onClick = { socialInspectUser = u },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
              ) { Text("Social (${u.followersCount}/${u.followingCount})", fontSize = 10.sp, color = EnterpriseColors.TextMain) }

              OutlinedButton(
                onClick = { onOpenWalletForUser(u) },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                modifier = Modifier.weight(0.9f).heightIn(min = 48.dp)
              ) { Text("Wallet", fontSize = 11.sp, color = EnterpriseColors.GoldBright) }
            }

            if (!isMaster) {
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                  onClick = { confirmBanUser = u },
                  colors = ButtonDefaults.buttonColors(
                    containerColor = if (u.isBanned) EnterpriseColors.Emerald else EnterpriseColors.Crimson
                  ),
                  contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("sa_ban_user_${u.livoId}")
                ) { Text(if (u.isBanned) "Unban" else "Ban", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold) }

                Button(
                  onClick = { suspendingUser = u },
                  colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
                  contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("sa_suspend_user_${u.livoId}")
                ) { Text("Suspend", fontSize = 11.sp, fontWeight = FontWeight.Bold) }

                if (u.isBanned || isSuspended) {
                  Button(
                    onClick = {
                      scope.launch {
                        val res = repository.superAdmin.restoreUser(u.id, "Restored by Super Official 10001001")
                        Toast.makeText(context, res.fold({ "Restored ${it.nickname}" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                      }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Emerald, contentColor = Color.Black),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                  ) { Text("Restore", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                }
              }
            }
          }
        }
      }
    }
  }

  editingUser?.let { target ->
    EditUserByAdminDialog(
      target = target,
      onDismiss = { editingUser = null },
      onSave = { nick, avatar, bio, country, lv, role, verified, reason ->
        scope.launch {
          val res = repository.superAdmin.updateUserByAdmin(target.id, nick, avatar, bio, country, lv, role, verified, reason)
          Toast.makeText(context, res.fold({ "Updated ${it.nickname}" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
          if (res.isSuccess) editingUser = null
        }
      }
    )
  }

  confirmBanUser?.let { target ->
    var reason by remember(target) { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { confirmBanUser = null },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text(if (target.isBanned) "Unban ${target.nickname}?" else "Ban ${target.nickname}?", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Target LIVO ID: ${target.livoId}", color = EnterpriseColors.TextMuted, fontSize = 12.sp)
          OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason (Audit Logged)") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
        }
      },
      confirmButton = {
        Button(
          onClick = {
            scope.launch {
              val res = repository.superAdmin.setBanStatus(target.id, !target.isBanned, reason)
              Toast.makeText(context, res.fold({ if (target.isBanned) "User unbanned" else "User banned" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              confirmBanUser = null
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = if (target.isBanned) EnterpriseColors.Emerald else EnterpriseColors.Crimson)
        ) { Text("Confirm") }
      },
      dismissButton = { TextButton(onClick = { confirmBanUser = null }) { Text("Cancel", color = EnterpriseColors.TextMuted) } }
    )
  }

  suspendingUser?.let { target ->
    var hours by remember { mutableStateOf(24) }
    var reason by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { suspendingUser = null },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Suspend ${target.nickname}", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Select suspension duration:", color = EnterpriseColors.TextMuted, fontSize = 12.sp)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf(1, 6, 24, 72, 168, 720)) { h ->
              FilterChip(selected = hours == h, onClick = { hours = h }, label = { Text("${h}h", fontSize = 11.sp) })
            }
          }
          OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Suspension Reason") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
        }
      },
      confirmButton = {
        Button(
          onClick = {
            scope.launch {
              val res = repository.superAdmin.suspendUserTemporarily(target.id, hours, reason)
              Toast.makeText(context, res.fold({ "Suspended for ${hours}h" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              suspendingUser = null
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black)
        ) { Text("Suspend User") }
      },
      dismissButton = { TextButton(onClick = { suspendingUser = null }) { Text("Cancel", color = EnterpriseColors.TextMuted) } }
    )
  }

  socialInspectUser?.let { target ->
    SocialConnectionsAdminDialog(
      target = target,
      repository = repository,
      onDismiss = { socialInspectUser = null }
    )
  }
}

@Composable
private fun EditUserByAdminDialog(
  target: UserEntity,
  onDismiss: () -> Unit,
  onSave: (String, String, String, String, Int, UserRole, Boolean, String) -> Unit
) {
  var nickname by remember(target) { mutableStateOf(target.nickname) }
  var avatarUrl by remember(target) { mutableStateOf(target.avatarUrl) }
  var bio by remember(target) { mutableStateOf(target.bio) }
  var countryCode by remember(target) { mutableStateOf(target.countryCode) }
  var levelText by remember(target) { mutableStateOf(target.level.toString()) }
  var selectedRole by remember(target) { mutableStateOf(target.role) }
  var isVerified by remember(target) { mutableStateOf(target.isVerified) }
  var reason by remember { mutableStateOf("Super Official profile update") }
  val isMaster = target.isPrimarySuperOfficialId()

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = EnterpriseColors.SurfaceCard,
    title = { Text("Edit User: ${target.nickname} (${target.livoId})", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
    text = {
      LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 420.dp)) {
        item {
          OutlinedTextField(value = nickname, onValueChange = { nickname = it }, label = { Text("Nickname") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
          Spacer(modifier = Modifier.height(6.dp))
          OutlinedTextField(value = avatarUrl, onValueChange = { avatarUrl = it }, label = { Text("Profile Picture URL") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
          Spacer(modifier = Modifier.height(6.dp))
          OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("Bio") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
          Spacer(modifier = Modifier.height(6.dp))
          OutlinedTextField(value = levelText, onValueChange = { levelText = it.filter(Char::isDigit) }, label = { Text("User Level (1–200)") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
        }
        item {
          Text("Country", color = EnterpriseColors.GoldBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(LivoCountries.ALL.take(16)) { c ->
              FilterChip(selected = countryCode.equals(c.code, true), onClick = { countryCode = c.code }, label = { Text("${c.flag} ${c.code}", fontSize = 10.sp) })
            }
          }
        }
        item {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Verified Badge", color = EnterpriseColors.TextMain, fontSize = 13.sp)
            Switch(checked = isVerified, onCheckedChange = { isVerified = it })
          }
        }
        item {
          Text(if (isMaster) "Role (Protected ID 10001001)" else "Account Role", color = EnterpriseColors.GoldBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(UserRole.values()) { r ->
              FilterChip(
                selected = selectedRole == r,
                enabled = !isMaster || r == UserRole.OFFICIAL,
                onClick = { if (!isMaster || r == UserRole.OFFICIAL) selectedRole = r },
                label = { Text(r.displayName, fontSize = 10.sp) }
              )
            }
          }
        }
        item {
          OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Audit Reason") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(nickname, avatarUrl, bio, countryCode, levelText.toIntOrNull() ?: target.level, selectedRole, isVerified, reason) },
        colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black)
      ) { Text("Save User", fontWeight = FontWeight.Bold) }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = EnterpriseColors.TextMuted) } }
  )
}

@Composable
private fun SocialConnectionsAdminDialog(target: UserEntity, repository: LivoRepository, onDismiss: () -> Unit) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var followers by remember { mutableStateOf<List<UserEntity>>(emptyList()) }
  var following by remember { mutableStateOf<List<UserEntity>>(emptyList()) }
  var tab by remember { mutableIntStateOf(0) }
  var reloadTick by remember { mutableIntStateOf(0) }

  LaunchedEffect(target.id, reloadTick) {
    val pair = repository.superAdmin.getFollowersAndFollowing(target.id)
    followers = pair.first
    following = pair.second
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = EnterpriseColors.SurfaceCard,
    title = { Text("Social Graph: ${target.nickname}", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 360.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("Followers (${followers.size})", fontSize = 11.sp) })
          FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("Following (${following.size})", fontSize = 11.sp) })
        }
        val list = if (tab == 0) followers else following
        if (list.isEmpty()) {
          Text("No records found.", color = EnterpriseColors.TextMuted, fontSize = 12.sp)
        } else {
          LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(list, key = { it.id }) { peer ->
              Surface(shape = RoundedCornerShape(8.dp), color = EnterpriseColors.SurfaceElevated, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.padding(8.dp)) {
                  Text("${peer.nickname} (${peer.livoId})", color = EnterpriseColors.TextMain, fontSize = 12.sp, modifier = Modifier.weight(1f))
                  TextButton(
                    onClick = {
                      scope.launch {
                        val fId = if (tab == 0) peer.id else target.id
                        val tId = if (tab == 0) target.id else peer.id
                        val res = repository.superAdmin.adminRemoveFollow(fId, tId, "Super Official social cleanup")
                        Toast.makeText(context, res.fold({ "Removed" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                        reloadTick++
                      }
                    }
                  ) { Text("Remove", color = EnterpriseColors.Crimson, fontSize = 11.sp) }
                }
              }
            }
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = EnterpriseColors.GoldBright) } }
  )
}

@Composable
fun SuperAdminRoomManagementView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val allRooms by repository.superAdmin.observeAllRooms().collectAsState(initial = emptyList())

  var searchQuery by remember { mutableStateOf("") }
  var showCreateDialog by remember { mutableStateOf(false) }
  var editingRoom by remember { mutableStateOf<RoomEntity?>(null) }
  var reassignRoom by remember { mutableStateOf<RoomEntity?>(null) }
  var inspectRoom by remember { mutableStateOf<RoomEntity?>(null) }
  var confirmDeleteRoom by remember { mutableStateOf<RoomEntity?>(null) }
  var confirmCloseRoom by remember { mutableStateOf<RoomEntity?>(null) }

  val filtered = remember(searchQuery, allRooms) {
    val q = searchQuery.trim()
    if (q.isBlank()) allRooms
    else allRooms.filter {
      it.roomNumber.toString().contains(q) || it.title.contains(q, true) || it.ownerName.contains(q, true)
    }
  }

  LazyColumn(
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier.fillMaxSize().testTag("super_admin_rooms_list")
  ) {
    item {
      EnterpriseSectionBanner(
        title = "Module 3 — Room Management",
        subtitle = "Create, edit, lock, close/reopen, delete rooms, reassign owners, manage moderators, seats, and room chat.",
        badgeText = "${allRooms.size} ROOMS",
        icon = Icons.Default.MeetingRoom
      )
    }

    item {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          label = { Text("Search Room #, Title, Owner") },
          singleLine = true,
          colors = enterpriseTextFieldColors(),
          modifier = Modifier.weight(1f)
        )
        Button(
          onClick = { showCreateDialog = true },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
          modifier = Modifier.heightIn(min = 48.dp).testTag("sa_create_room_btn")
        ) {
          Icon(Icons.Default.Add, contentDescription = "Create room", modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Create", fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
      }
    }

    items(filtered, key = { it.id }) { room ->
      Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(0.8.dp, if (room.isActive && room.status == "ACTIVE") EnterpriseColors.Emerald.copy(alpha = 0.45f) else EnterpriseColors.BorderSubtle),
        modifier = Modifier.fillMaxWidth().testTag("sa_room_card_${room.roomNumber}")
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
              Text("${room.title} (#${room.roomNumber})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
              Text("Owner: ${room.ownerName} (${room.ownerLivoId}) • ${room.category.displayName} • ${room.seatCount} seats", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
            }
            EnterpriseStatusPill(
              text = if (room.isActive && room.status == "ACTIVE") (if (room.isLocked) "LOCKED" else "ACTIVE") else "CLOSED",
              color = if (room.isActive && room.status == "ACTIVE") EnterpriseColors.Emerald else EnterpriseColors.Crimson
            )
          }

          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { editingRoom = room }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), contentPadding = PaddingValues(4.dp)) {
              Text("Edit", fontSize = 10.5.sp, color = EnterpriseColors.Sky)
            }
            OutlinedButton(onClick = { reassignRoom = room }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), contentPadding = PaddingValues(4.dp)) {
              Text("Owner", fontSize = 10.5.sp, color = EnterpriseColors.GoldBright)
            }
            OutlinedButton(onClick = { inspectRoom = room }, modifier = Modifier.weight(1.2f).heightIn(min = 48.dp), contentPadding = PaddingValues(4.dp)) {
              Text("Seats/Chat", fontSize = 10.5.sp, color = EnterpriseColors.TextMain)
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
              onClick = {
                scope.launch {
                  val res = repository.superAdmin.adminSetRoomLock(room.id, !room.isLocked)
                  Toast.makeText(context, res.fold({ if (room.isLocked) "Unlocked" else "Locked" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                }
              },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp),
              contentPadding = PaddingValues(4.dp)
            ) { Text(if (room.isLocked) "Unlock" else "Lock", fontSize = 10.5.sp, color = EnterpriseColors.GoldPrimary) }

            Button(
              onClick = {
                if (room.isActive && room.status == "ACTIVE") {
                  confirmCloseRoom = room
                } else {
                  scope.launch {
                    val res = repository.superAdmin.adminCloseOrReopenRoom(room.id, close = false, reason = "Reopened by Super Official")
                    Toast.makeText(context, res.fold({ "Reopened room" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                  }
                }
              },
              colors = ButtonDefaults.buttonColors(
                containerColor = if (room.isActive && room.status == "ACTIVE") EnterpriseColors.GoldPrimary else EnterpriseColors.Emerald,
                contentColor = Color.Black
              ),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp),
              contentPadding = PaddingValues(4.dp)
            ) { Text(if (room.isActive && room.status == "ACTIVE") "Close" else "Reopen", fontSize = 10.5.sp, fontWeight = FontWeight.Bold) }

            Button(
              onClick = { confirmDeleteRoom = room },
              colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Crimson),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp),
              contentPadding = PaddingValues(4.dp)
            ) { Text("Delete", fontSize = 10.5.sp, color = Color.White, fontWeight = FontWeight.Bold) }
          }
        }
      }
    }
  }

  if (showCreateDialog) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(RoomCategory.CHAT) }
    var seatCount by remember { mutableIntStateOf(8) }
    var ownerIdText by remember { mutableStateOf("") }
    var announcement by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showCreateDialog = false },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Create Room (Super Official)", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold) },
      text = {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 380.dp)) {
          item {
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Room Title") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(value = ownerIdText, onValueChange = { ownerIdText = it.filter(Char::isDigit) }, label = { Text("Owner LIVO ID (Optional)") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(value = announcement, onValueChange = { announcement = it }, label = { Text("Announcement") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
          }
          item {
            Text("Category", color = EnterpriseColors.GoldBright, fontSize = 11.sp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(RoomCategory.values()) { c -> FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c.displayName, fontSize = 10.sp) }) }
            }
            Text("Seats", color = EnterpriseColors.GoldBright, fontSize = 11.sp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(listOf(8, 9, 10, 12, 16, 20)) { s -> FilterChip(selected = seatCount == s, onClick = { seatCount = s }, label = { Text("$s", fontSize = 10.sp) }) }
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            scope.launch {
              val res = repository.superAdmin.adminCreateRoom(title, category, seatCount, announcement, ownerIdText.toLongOrNull())
              Toast.makeText(context, res.fold({ "Created #${it.roomNumber}" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              if (res.isSuccess) showCreateDialog = false
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black)
        ) { Text("Create Room") }
      },
      dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancel", color = EnterpriseColors.TextMuted) } }
    )
  }

  editingRoom?.let { room ->
    var title by remember(room) { mutableStateOf(room.title) }
    var category by remember(room) { mutableStateOf(room.category) }
    var announcement by remember(room) { mutableStateOf(room.announcement) }
    var accessType by remember(room) { mutableStateOf(room.accessType) }
    AlertDialog(
      onDismissRequest = { editingRoom = null },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Edit Room #${room.roomNumber}", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold) },
      text = {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 360.dp)) {
          item {
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Room Title") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(value = announcement, onValueChange = { announcement = it }, label = { Text("Announcement") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
          }
          item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(RoomCategory.values()) { c -> FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c.displayName, fontSize = 10.sp) }) }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(listOf("PUBLIC", "PASSWORD", "PRIVATE", "INVITE_ONLY")) { a -> FilterChip(selected = accessType == a, onClick = { accessType = a }, label = { Text(a, fontSize = 10.sp) }) }
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            scope.launch {
              val res = repository.superAdmin.adminEditRoom(room.id, title, category, announcement, accessType)
              Toast.makeText(context, res.fold({ "Room updated" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              editingRoom = null
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black)
        ) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { editingRoom = null }) { Text("Cancel", color = EnterpriseColors.TextMuted) } }
    )
  }

  reassignRoom?.let { room ->
    var newOwnerText by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { reassignRoom = null },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Reassign Owner (#${room.roomNumber})", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = newOwnerText, onValueChange = { newOwnerText = it.filter(Char::isDigit) }, label = { Text("New Owner LIVO ID") }, colors = enterpriseTextFieldColors())
          OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason") }, colors = enterpriseTextFieldColors())
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val livoId = newOwnerText.toLongOrNull() ?: return@Button
            scope.launch {
              val res = repository.superAdmin.adminReassignRoomOwner(room.id, livoId, reason)
              Toast.makeText(context, res.fold({ "Owner reassigned" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              if (res.isSuccess) reassignRoom = null
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black)
        ) { Text("Reassign") }
      },
      dismissButton = { TextButton(onClick = { reassignRoom = null }) { Text("Cancel", color = EnterpriseColors.TextMuted) } }
    )
  }

  confirmCloseRoom?.let { room ->
    AlertDialog(
      onDismissRequest = { confirmCloseRoom = null },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Close Room #${room.roomNumber}?", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold) },
      text = { Text("Closing '${room.title}' disconnects all active participants immediately.", color = EnterpriseColors.TextMuted, fontSize = 12.sp) },
      confirmButton = {
        Button(
          onClick = {
            scope.launch {
              val res = repository.superAdmin.adminCloseOrReopenRoom(room.id, close = true, reason = "Closed by Super Official")
              Toast.makeText(context, res.fold({ "Room closed" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              confirmCloseRoom = null
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Crimson)
        ) { Text("Close Room") }
      },
      dismissButton = { TextButton(onClick = { confirmCloseRoom = null }) { Text("Cancel", color = EnterpriseColors.TextMuted) } }
    )
  }

  confirmDeleteRoom?.let { room ->
    AlertDialog(
      onDismissRequest = { confirmDeleteRoom = null },
      containerColor = EnterpriseColors.SurfaceCard,
      title = { Text("Permanently Delete Room?", color = EnterpriseColors.Crimson, fontWeight = FontWeight.Bold) },
      text = { Text("Delete '${room.title}' (#${room.roomNumber}) and all seats?", color = EnterpriseColors.TextMuted, fontSize = 12.sp) },
      confirmButton = {
        Button(
          onClick = {
            scope.launch {
              val res = repository.superAdmin.adminDeleteRoom(room.id, "Deleted by Super Official")
              Toast.makeText(context, res.fold({ "Room deleted" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              confirmDeleteRoom = null
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Crimson)
        ) { Text("Delete Permanently") }
      },
      dismissButton = { TextButton(onClick = { confirmDeleteRoom = null }) { Text("Cancel", color = EnterpriseColors.TextMuted) } }
    )
  }

  inspectRoom?.let { room ->
    RoomSeatsAndChatDialog(room = room, repository = repository, onDismiss = { inspectRoom = null })
  }
}

@Composable
private fun RoomSeatsAndChatDialog(room: RoomEntity, repository: LivoRepository, onDismiss: () -> Unit) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val seats by repository.observeSeatsForRoom(room.id).collectAsState(initial = emptyList())
  val messages by repository.observeMessagesForRoom(room.id).collectAsState(initial = emptyList())
  val mods by repository.superAdmin.observeRoomModerators(room.id).collectAsState(initial = emptyList())
  var tab by remember { mutableIntStateOf(0) }
  var modLivoInput by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = EnterpriseColors.SurfaceCard,
    title = { Text("Room #${room.roomNumber} Control", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 400.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          item { FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("Seats (${seats.size})", fontSize = 10.sp) }) }
          item { FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("Mods (${mods.size})", fontSize = 10.sp) }) }
          item { FilterChip(selected = tab == 2, onClick = { tab = 2 }, label = { Text("Chat (${messages.size})", fontSize = 10.sp) }) }
        }
        when (tab) {
          0 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(seats, key = { it.seatIndex }) { s ->
              Surface(shape = RoundedCornerShape(8.dp), color = EnterpriseColors.SurfaceElevated, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(8.dp)) {
                  Text("Seat #${s.seatIndex + 1}: ${s.userName ?: "Empty"} • ${if (s.isLocked) "Locked" else "Open"}", color = EnterpriseColors.TextMain, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                  Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { scope.launch { repository.superAdmin.adminModerateSeat(room.id, s.seatIndex, lock = !s.isLocked) } }) {
                      Text(if (s.isLocked) "Unlock" else "Lock", fontSize = 10.sp, color = EnterpriseColors.GoldBright)
                    }
                    TextButton(onClick = { scope.launch { repository.superAdmin.adminModerateSeat(room.id, s.seatIndex, mute = !s.isMuted) } }) {
                      Text(if (s.isMuted) "Unmute" else "Mute", fontSize = 10.sp, color = EnterpriseColors.Sky)
                    }
                    if (s.userId != null) {
                      TextButton(onClick = { scope.launch { repository.superAdmin.adminModerateSeat(room.id, s.seatIndex, kick = true) } }) {
                        Text("Kick", fontSize = 10.sp, color = EnterpriseColors.Crimson)
                      }
                    }
                  }
                }
              }
            }
          }
          1 -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
              OutlinedTextField(value = modLivoInput, onValueChange = { modLivoInput = it.filter(Char::isDigit) }, label = { Text("User LIVO ID") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
              Button(
                onClick = {
                  val id = modLivoInput.toLongOrNull() ?: return@Button
                  scope.launch {
                    val res = repository.superAdmin.adminSetRoomModerator(room.id, id, true, "Assigned by Super Official")
                    Toast.makeText(context, res.fold({ "Moderator added" }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                    modLivoInput = ""
                  }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black)
              ) { Text("Add", fontSize = 11.sp) }
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              items(mods, key = { it.userId }) { m ->
                Surface(shape = RoundedCornerShape(8.dp), color = EnterpriseColors.SurfaceElevated, modifier = Modifier.fillMaxWidth()) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.padding(8.dp)) {
                    Text("${m.userName} (${m.userLivoId}) • ${m.roomRole}", color = EnterpriseColors.TextMain, fontSize = 11.5.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { scope.launch { repository.superAdmin.adminSetRoomModerator(room.id, m.userLivoId, false, "Removed by Super Official") } }) {
                      Text("Remove", color = EnterpriseColors.Crimson, fontSize = 10.sp)
                    }
                  }
                }
              }
            }
          }
          else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(messages.filter { !it.isDeleted }.take(30), key = { it.id }) { msg ->
              Surface(shape = RoundedCornerShape(8.dp), color = EnterpriseColors.SurfaceElevated, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(8.dp)) {
                  Text("${msg.senderName}: ${msg.content}", color = EnterpriseColors.TextMain, fontSize = 11.5.sp)
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { scope.launch { repository.superAdmin.adminPinRoomMessage(room.id, msg.id, !msg.isPinned) } }) {
                      Text(if (msg.isPinned) "Unpin" else "Pin", color = EnterpriseColors.GoldBright, fontSize = 10.sp)
                    }
                    TextButton(onClick = { scope.launch { repository.superAdmin.adminDeleteRoomMessage(room.id, msg.id, "Moderated by Super Official") } }) {
                      Text("Delete", color = EnterpriseColors.Crimson, fontSize = 10.sp)
                    }
                  }
                }
              }
            }
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = EnterpriseColors.GoldBright) } }
  )
}
