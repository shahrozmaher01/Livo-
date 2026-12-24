package com.example.ui.screens.room

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.components.LivoMediaImage
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomOwnerControlPanelSheet(
  room: RoomEntity,
  isOwner: Boolean,
  repository: LivoRepository,
  onPickRoomAvatar: () -> Unit,
  onPickRoomWallpaper: () -> Unit,
  onOpenAnnouncements: () -> Unit,
  onOpenThemes: () -> Unit,
  onOpenStaffRoles: () -> Unit,
  onOpenStatistics: () -> Unit,
  onRoomClosedOrDeleted: () -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface
  val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant

  var title by remember(room.id) { mutableStateOf(room.title) }
  var announcement by remember(room.id) { mutableStateOf(room.announcement) }
  var selectedCategory by remember(room.id) { mutableStateOf(room.category) }
  var selectedLayout by remember(room.id) { mutableStateOf(room.seatCount) }
  var selectedAccess by remember(room.id) {
    mutableStateOf(runCatching { RoomAccessType.valueOf(room.accessType) }.getOrDefault(RoomAccessType.PUBLIC))
  }
  var newPassword by remember { mutableStateOf("") }
  var clearPassword by remember { mutableStateOf(false) }
  var isRoomLocked by remember(room.id) { mutableStateOf(room.isLocked) }

  var confirmCloseDialog by remember { mutableStateOf(false) }
  var confirmDeleteDialog by remember { mutableStateOf(false) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = themeState.elevatedCardColor
  ) {
    LazyColumn(
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 600.dp)
        .testTag("room_owner_control_sheet")
    ) {
      item {
        Text("Room Control Panel", color = primaryText, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text("Room ID: ${room.roomNumber} • Owner: ${room.ownerName}", color = LivoCyan, fontSize = 11.sp)
      }

      item {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("Room Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
      }
      item {
        OutlinedTextField(
          value = announcement,
          onValueChange = { announcement = it },
          label = { Text("Primary Announcement") },
          maxLines = 2,
          modifier = Modifier.fillMaxWidth()
        )
      }

      item {
        Text("Seat Layout (8 / 12 / 16 / 20 Seats)", color = secondaryText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          listOf(8, 12, 16, 20).forEach { count ->
            FilterChip(
              selected = selectedLayout == count,
              onClick = { selectedLayout = count },
              label = { Text("$count Seats", fontSize = 11.sp) },
              modifier = Modifier.testTag("seat_layout_chip_$count")
            )
          }
        }
      }

      item {
        Text("Entry Privacy & Access Mode", color = secondaryText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(RoomAccessType.entries) { mode ->
            FilterChip(
              selected = selectedAccess == mode,
              onClick = { selectedAccess = mode },
              label = { Text(mode.displayName, fontSize = 11.sp) }
            )
          }
        }
      }

      if (selectedAccess == RoomAccessType.PASSWORD) {
        item {
          OutlinedTextField(
            value = newPassword,
            onValueChange = {
              newPassword = it
              clearPassword = false
            },
            label = { Text(if (room.passwordHash.isNullOrBlank()) "Set Room Password" else "Change Password (optional)") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          if (!room.passwordHash.isNullOrBlank()) {
            TextButton(onClick = {
              clearPassword = true
              selectedAccess = RoomAccessType.PUBLIC
              newPassword = ""
            }) {
              Text("Remove Password & Make Public", color = LivoGold, fontSize = 11.sp)
            }
          }
        }
      }

      item {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Lock Room Entry", color = primaryText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text("Require approval before new users enter", color = secondaryText, fontSize = 11.sp)
          }
          Switch(checked = isRoomLocked, onCheckedChange = { isRoomLocked = it })
        }
      }

      if (isOwner) {
        item {
          var areGamesEnabled by remember(room.id, room.areGamesEnabled) { mutableStateOf(room.areGamesEnabled) }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Enable Room Games", color = primaryText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
              Text("Allow members to launch interactive games in this room", color = secondaryText, fontSize = 11.sp)
            }
            Switch(
              checked = areGamesEnabled,
              onCheckedChange = { checked ->
                areGamesEnabled = checked
                scope.launch {
                  val res = repository.gamesEngine.setRoomGamesEnabled(room.id, checked)
                  if (res.isFailure) {
                    areGamesEnabled = !checked
                    Toast.makeText(context, res.exceptionOrNull()?.message ?: "Failed", Toast.LENGTH_SHORT).show()
                  }
                }
              },
              modifier = Modifier.testTag("room_games_owner_toggle")
            )
          }
        }
      }

      // Media Upload Buttons (PickVisualMedia) — strictly Room Owner or Platform Admin
      if (isOwner) {
        item {
          val activeWallpaper = room.backgroundUrl.ifBlank { room.coverBase64 }
          Text("Room Avatar & Background Wallpaper", color = secondaryText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
          Spacer(modifier = Modifier.height(6.dp))
          if (activeWallpaper.isNotBlank()) {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, LivoCyan.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            ) {
              LivoMediaImage(
                model = activeWallpaper,
                contentDescription = "Current Room Wallpaper",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
              )
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xBB090D1F),
                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
              ) {
                Text(
                  text = "Active Room Wallpaper",
                  color = LivoCyanLight,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
              }
            }
            Spacer(modifier = Modifier.height(8.dp))
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
              onClick = onPickRoomAvatar,
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("room_dp_upload_button")
            ) {
              Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Room DP (1:1)", fontSize = 11.sp)
            }
            OutlinedButton(
              onClick = onPickRoomWallpaper,
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("room_wallpaper_upload_button")
            ) {
              Icon(Icons.Default.Wallpaper, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(if (activeWallpaper.isNotBlank()) "Change Wallpaper" else "Set Wallpaper", fontSize = 11.sp)
            }
          }
          if (activeWallpaper.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(
              onClick = {
                scope.launch {
                  val res = repository.removeRoomWallpaper(room.id)
                  Toast.makeText(context, res.fold({ "Wallpaper removed" }, { it.message ?: "Failed" }), Toast.LENGTH_SHORT).show()
                }
              },
              border = BorderStroke(1.dp, LivoRose.copy(alpha = 0.6f)),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("remove_room_wallpaper_button")
            ) {
              Icon(Icons.Default.HideImage, contentDescription = "Remove Wallpaper", tint = LivoRose, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Remove Wallpaper", color = LivoRose, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
      }

      // Quick Management Sub-Panels
      item {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          FilledTonalButton(onClick = onOpenThemes, modifier = Modifier.weight(1f)) {
            Text("Themes", fontSize = 11.sp)
          }
          FilledTonalButton(onClick = onOpenAnnouncements, modifier = Modifier.weight(1f)) {
            Text("Notices", fontSize = 11.sp)
          }
          if (isOwner) {
            FilledTonalButton(onClick = onOpenStaffRoles, modifier = Modifier.weight(1f)) {
              Text("Admins", fontSize = 11.sp)
            }
            FilledTonalButton(onClick = onOpenStatistics, modifier = Modifier.weight(1f)) {
              Text("Stats", fontSize = 11.sp)
            }
          }
        }
      }

      item {
        Button(
          onClick = {
            scope.launch {
              if (selectedLayout != room.seatCount) {
                repository.roomEngine.setSeatLayout(room.id, selectedLayout)
              }
              val res = repository.roomEngine.updateRoomCustomization(
                roomId = room.id,
                title = title,
                announcement = announcement,
                category = selectedCategory,
                accessType = selectedAccess,
                rawPassword = newPassword.ifBlank { null },
                clearPassword = clearPassword,
                isLocked = isRoomLocked
              )
              Toast.makeText(
                context,
                res.fold({ "Room settings saved" }, { it.message ?: "Update failed" }),
                Toast.LENGTH_SHORT
              ).show()
              if (res.isSuccess) onDismiss()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("save_room_settings_button")
        ) {
          Text("Save Room Settings", fontWeight = FontWeight.Bold)
        }
      }

      if (isOwner) {
        item {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
              onClick = { confirmCloseDialog = true },
              border = BorderStroke(1.dp, LivoGold),
              modifier = Modifier.weight(1f)
            ) {
              Text("Close Room", color = LivoGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            OutlinedButton(
              onClick = { confirmDeleteDialog = true },
              border = BorderStroke(1.dp, LivoRose),
              modifier = Modifier.weight(1f)
            ) {
              Text("Delete Room", color = LivoRose, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
          }
          Spacer(modifier = Modifier.height(14.dp))
        }
      }
    }
  }

  if (confirmCloseDialog) {
    AlertDialog(
      onDismissRequest = { confirmCloseDialog = false },
      containerColor = themeState.elevatedCardColor,
      title = { Text("Close Voice Room?", color = primaryText, fontWeight = FontWeight.Bold) },
      text = { Text("Active listeners will be disconnected. You can reopen the room later from your room history.", color = secondaryText, fontSize = 13.sp) },
      confirmButton = {
        Button(
          onClick = {
            confirmCloseDialog = false
            scope.launch {
              repository.closeRoom(room.id)
              onDismiss()
              onRoomClosedOrDeleted()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = LivoGold)
        ) { Text("Close Room", color = Color.Black, fontWeight = FontWeight.Bold) }
      },
      dismissButton = {
        TextButton(onClick = { confirmCloseDialog = false }) { Text("Cancel") }
      }
    )
  }

  if (confirmDeleteDialog) {
    AlertDialog(
      onDismissRequest = { confirmDeleteDialog = false },
      containerColor = themeState.elevatedCardColor,
      title = { Text("Permanently Delete Room?", color = LivoRose, fontWeight = FontWeight.Bold) },
      text = { Text("This action permanently removes the room and cannot be undone.", color = secondaryText, fontSize = 13.sp) },
      confirmButton = {
        Button(
          onClick = {
            confirmDeleteDialog = false
            scope.launch {
              repository.deleteRoom(room.id)
              onDismiss()
              onRoomClosedOrDeleted()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = LivoRose)
        ) { Text("Delete Permanently", color = Color.White, fontWeight = FontWeight.Bold) }
      },
      dismissButton = {
        TextButton(onClick = { confirmDeleteDialog = false }) { Text("Cancel") }
      }
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomAdminRolesSheet(
  room: RoomEntity,
  staffMembers: List<RoomMemberPermissionEntity>,
  participants: List<RoomParticipantEntity>,
  repository: LivoRepository,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface
  val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant

  var livoIdInput by remember { mutableStateOf("") }
  var selectedRole by remember { mutableStateOf(RoomRoleType.MODERATOR) }
  var selectedPerms by remember {
    mutableStateOf(
      setOf(
        RoomPermission.MUTE_USERS,
        RoomPermission.REMOVE_FROM_SEAT,
        RoomPermission.DELETE_MESSAGES,
        RoomPermission.INVITE_USERS
      )
    )
  }

  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = themeState.elevatedCardColor) {
    LazyColumn(
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 580.dp)
        .testTag("room_admin_roles_sheet")
    ) {
      item {
        Text("Admin & Moderator Permissions", color = primaryText, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Text("Assign granular permissions to trusted room members", color = secondaryText, fontSize = 11.sp)
      }

      if (participants.any { it.userId != room.ownerId }) {
        item {
          Text("Quick Pick from Room Audience", color = LivoCyanLight, fontSize = 11.sp, fontWeight = FontWeight.Bold)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(participants.filter { it.userId != room.ownerId }, key = { it.userId }) { p ->
              FilterChip(
                selected = livoIdInput == p.userLivoId.toString(),
                onClick = { livoIdInput = p.userLivoId.toString() },
                label = { Text("${p.userName} (${p.userLivoId})", fontSize = 11.sp) }
              )
            }
          }
        }
      }

      item {
        OutlinedTextField(
          value = livoIdInput,
          onValueChange = { livoIdInput = it },
          label = { Text("Target User MILO ID") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
      }

      item {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf(RoomRoleType.SUPER_ADMIN, RoomRoleType.ADMIN, RoomRoleType.MODERATOR).forEach { r ->
            FilterChip(
              selected = selectedRole == r,
              onClick = {
                selectedRole = r
                if (r == RoomRoleType.SUPER_ADMIN) {
                  selectedPerms = RoomPermission.entries.toSet()
                }
              },
              label = { Text(r.displayName, fontSize = 11.sp) }
            )
          }
        }
      }

      items(RoomPermission.entries) { perm ->
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .clickable {
              selectedPerms = if (perm in selectedPerms) selectedPerms - perm else selectedPerms + perm
            }
        ) {
          Checkbox(
            checked = perm in selectedPerms || selectedRole == RoomRoleType.SUPER_ADMIN,
            onCheckedChange = { checked ->
              selectedPerms = if (checked) selectedPerms + perm else selectedPerms - perm
            }
          )
          Text(perm.displayName, color = primaryText, fontSize = 13.sp)
        }
      }

      item {
        Button(
          onClick = {
            val livoId = livoIdInput.trim().toLongOrNull()
            if (livoId == null) {
              Toast.makeText(context, "Enter a valid numeric MILO ID", Toast.LENGTH_SHORT).show()
              return@Button
            }
            scope.launch {
              val targetUser = repository.getUserByLivoId(livoId)
              if (targetUser == null) {
                Toast.makeText(context, "User ID not found", Toast.LENGTH_SHORT).show()
                return@launch
              }
              val res = repository.roomEngine.assignRoomMemberRole(room.id, targetUser.id, selectedRole, selectedPerms)
              Toast.makeText(context, res.fold({ it }, { it.message ?: "Failed" }), Toast.LENGTH_SHORT).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
          modifier = Modifier.fillMaxWidth().height(46.dp)
        ) {
          Text("Assign Role & Permissions", color = Color.White, fontWeight = FontWeight.Bold)
        }
      }

      item {
        Text("Current Room Staff (${staffMembers.size})", color = LivoGold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
      }
      items(staffMembers, key = { it.userId }) { staff ->
        Surface(shape = RoundedCornerShape(12.dp), color = themeState.cardColor, modifier = Modifier.fillMaxWidth()) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(10.dp)
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("${staff.userName} (${staff.roomRole})", color = primaryText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
              Text("ID: ${staff.userLivoId}", color = secondaryText, fontSize = 11.sp)
            }
            TextButton(onClick = {
              scope.launch { repository.roomEngine.revokeRoomMemberRole(room.id, staff.userId) }
            }) {
              Text("Revoke", color = LivoRose, fontSize = 11.sp)
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomAnnouncementsSheet(
  room: RoomEntity,
  announcements: List<RoomAnnouncementEntity>,
  canManage: Boolean,
  repository: LivoRepository,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface
  val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant

  var title by remember { mutableStateOf("") }
  var content by remember { mutableStateOf("") }
  var isPinned by remember { mutableStateOf(true) }
  var isVisibleToAll by remember { mutableStateOf(true) }
  var editingId by remember { mutableStateOf<String?>(null) }

  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = themeState.elevatedCardColor) {
    LazyColumn(
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 560.dp)
    ) {
      item {
        Text("Room Announcements", color = primaryText, fontWeight = FontWeight.Bold, fontSize = 17.sp)
      }
      if (canManage) {
        item {
          OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Announcement Title") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
        }
        item {
          OutlinedTextField(
            value = content,
            onValueChange = { content = it },
            label = { Text("Announcement Details") },
            maxLines = 3,
            modifier = Modifier.fillMaxWidth()
          )
        }
        item {
          Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Checkbox(checked = isPinned, onCheckedChange = { isPinned = it })
              Text("Pin to Banner", color = primaryText, fontSize = 12.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              Checkbox(checked = isVisibleToAll, onCheckedChange = { isVisibleToAll = it })
              Text("Visible to All", color = primaryText, fontSize = 12.sp)
            }
          }
          Button(
            onClick = {
              scope.launch {
                val res = repository.roomEngine.saveAnnouncement(
                  roomId = room.id,
                  title = title,
                  content = content,
                  isPinned = isPinned,
                  isVisibleToAll = isVisibleToAll,
                  existingId = editingId
                )
                if (res.isSuccess) {
                  title = ""
                  content = ""
                  editingId = null
                  Toast.makeText(context, "Announcement saved", Toast.LENGTH_SHORT).show()
                }
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(if (editingId != null) "Update Announcement" else "Publish Announcement", color = Color.White)
          }
        }
      }

      if (announcements.isEmpty()) {
        item {
          Surface(shape = RoundedCornerShape(12.dp), color = themeState.cardColor, modifier = Modifier.fillMaxWidth()) {
            Text(room.announcement.ifBlank { "Welcome to My Room" }, color = secondaryText, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
          }
        }
      } else {
        items(announcements, key = { it.id }) { ann ->
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = themeState.cardColor,
            border = if (ann.isPinned) BorderStroke(1.dp, LivoGold.copy(alpha = 0.5f)) else null,
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(12.dp)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
              ) {
                Text(ann.title, color = LivoGold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                if (canManage) {
                  Row {
                    TextButton(onClick = {
                      editingId = ann.id
                      title = ann.title
                      content = ann.content
                      isPinned = ann.isPinned
                      isVisibleToAll = ann.isVisibleToAll
                    }) { Text("Edit", fontSize = 11.sp) }
                    TextButton(onClick = {
                      scope.launch { repository.roomEngine.toggleAnnouncementPin(room.id, ann) }
                    }) { Text(if (ann.isPinned) "Unpin" else "Pin", fontSize = 11.sp) }
                    TextButton(onClick = {
                      scope.launch { repository.roomEngine.deleteAnnouncement(room.id, ann.id) }
                    }) { Text("Delete", color = LivoRose, fontSize = 11.sp) }
                  }
                }
              }
              Text(ann.content, color = primaryText, fontSize = 12.sp)
              Text("By ${ann.authorName}", color = secondaryText, fontSize = 10.sp)
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomThemesSheet(
  room: RoomEntity,
  repository: LivoRepository,
  onPickCustomWallpaper: () -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val themeState = LocalLivoThemeState.current
  val primaryText = MaterialTheme.colorScheme.onSurface

  var selectedTheme by remember(room.id) { mutableStateOf(room.themeId) }
  var selectedEffect by remember(room.id) { mutableStateOf(room.wallpaperEffect) }
  var selectedSeatStyle by remember(room.id) { mutableStateOf(room.seatStyle) }

  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = themeState.elevatedCardColor) {
    LazyColumn(
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 560.dp)
        .testTag("room_themes_sheet")
    ) {
      item {
        Text("Room Wallpaper, Themes & Seat Style", color = primaryText, fontWeight = FontWeight.Bold, fontSize = 17.sp)
      }
      item {
        Text("Room Theme", color = LivoCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(RoomThemePreset.entries) { preset ->
            FilterChip(
              selected = selectedTheme == preset.id,
              onClick = {
                selectedTheme = preset.id
                if (preset == RoomThemePreset.CUSTOM) {
                  onPickCustomWallpaper()
                }
              },
              label = { Text(preset.displayName, fontSize = 11.sp) }
            )
          }
        }
      }
      item {
        Text("Background Effect", color = LivoCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(RoomBackgroundEffect.entries) { fx ->
            FilterChip(
              selected = selectedEffect == fx.name,
              onClick = { selectedEffect = fx.name },
              label = { Text(fx.displayName, fontSize = 11.sp) }
            )
          }
        }
      }
      item {
        Text("Seat Appearance & Glow", color = LivoCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(RoomSeatStyle.entries) { style ->
            FilterChip(
              selected = selectedSeatStyle == style.name,
              onClick = { selectedSeatStyle = style.name },
              label = { Text(style.displayName, fontSize = 11.sp) }
            )
          }
        }
      }
      if (room.backgroundUrl.isNotBlank() || room.coverBase64.isNotBlank()) {
        item {
          OutlinedButton(
            onClick = {
              scope.launch {
                val res = repository.removeRoomWallpaper(room.id)
                Toast.makeText(context, res.fold({ "Wallpaper removed" }, { it.message ?: "Failed" }), Toast.LENGTH_SHORT).show()
              }
            },
            border = BorderStroke(1.dp, LivoRose.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().height(48.dp)
          ) {
            Icon(Icons.Default.HideImage, contentDescription = "Remove Wallpaper", tint = LivoRose, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Remove Custom Wallpaper", color = LivoRose, fontWeight = FontWeight.Bold)
          }
        }
      }
      item {
        Button(
          onClick = {
            scope.launch {
              repository.roomEngine.updateRoomCustomization(
                roomId = room.id,
                themeId = selectedTheme,
                wallpaperEffect = selectedEffect,
                seatStyle = selectedSeatStyle
              )
              Toast.makeText(context, "Theme applied", Toast.LENGTH_SHORT).show()
              onDismiss()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
          modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
          Text("Apply Room Appearance", color = Color.White, fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}
