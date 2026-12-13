package com.example.ui.screens.agency

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun AgencyScreen(
  repository: LivoRepository,
  onBackClick: () -> Unit
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val themeState = LocalLivoThemeState.current
  val currentUser by repository.currentUser.collectAsState()
  val userId = currentUser?.id.orEmpty()

  val agencies by repository.observeAgencies().collectAsState(initial = emptyList())
  var myMembership by remember(userId) { mutableStateOf<AgencyMemberEntity?>(null) }

  LaunchedEffect(userId, agencies) {
    if (userId.isNotBlank()) {
      myMembership = repository.getUserAgencyMembership(userId)
    }
  }

  val myAgency = remember(agencies, myMembership, userId) {
    agencies.firstOrNull {
      it.ownerId == userId || it.id == myMembership?.agencyId
    }
  }
  val isAgencyOwner = myAgency != null && myAgency.ownerId == userId

  val myAgencyMembers by remember(myAgency?.id) {
    if (myAgency != null) {
      repository.enterprise.observeAgencyMembers(myAgency.id)
    } else {
      kotlinx.coroutines.flow.flowOf(emptyList())
    }
  }.collectAsState(initial = emptyList())

  var showJoinAgencyDialog by remember { mutableStateOf(false) }
  var showCreateAgencyDialog by remember { mutableStateOf(false) }
  var showAddHostDialog by remember { mutableStateOf(false) }
  var showEditAgencyDialog by remember { mutableStateOf(false) }
  var showLeaveAgencyConfirm by remember { mutableStateOf(false) }

  Scaffold(
    topBar = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
      ) {
        LivoTopBar(
          title = "My Agency",
          onBackClick = onBackClick,
          actions = {
            if (myAgency == null) {
              TextButton(
                onClick = { showCreateAgencyDialog = true },
                modifier = Modifier.testTag("agency_top_create_button")
              ) {
                Icon(Icons.Default.AddBusiness, contentDescription = "Create Agency", tint = LivoGold, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Create", color = LivoGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              }
            }
            LivoBrandLogo(size = 30.dp, showGlow = false)
            Spacer(modifier = Modifier.width(12.dp))
          }
        )
      }
    },
    containerColor = themeState.screenContainerColor
  ) { innerPadding ->
    LazyColumn(
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
    ) {
      // Top Actions Banner when user is not yet in any agency
      if (myAgency == null) {
        item {
          Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = themeState.elevatedCardColor),
            border = BorderStroke(1.dp, LivoGold.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              verticalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.padding(16.dp)
            ) {
              Text(
                text = "Create or Join an Official Livo Agency",
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
              )
              Text(
                text = "Register your own verified agency with a unique name, DP, Country, and valid BD ID, or join an existing agency with its invite code.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                lineHeight = 17.sp
              )
              Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                Button(
                  onClick = { showCreateAgencyDialog = true },
                  colors = ButtonDefaults.buttonColors(containerColor = LivoGold),
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("agency_create_button")
                ) {
                  Icon(Icons.Default.AddBusiness, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Create Agency", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                OutlinedButton(
                  onClick = { showJoinAgencyDialog = true },
                  border = BorderStroke(1.dp, LivoCyan),
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("agency_join_button")
                ) {
                  Icon(Icons.Default.GroupAdd, contentDescription = null, tint = LivoCyan, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Join by Code", color = LivoCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
              }
            }
          }
        }
      } else {
        // My Active Agency Workspace (Owner & Hosts sync cleanly; NO Delete Agency option)
        item {
          Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = themeState.elevatedCardColor),
            border = BorderStroke(1.2.dp, LivoCyan.copy(alpha = 0.55f)),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("my_agency_card")
          ) {
            Column(
              verticalArrangement = Arrangement.spacedBy(12.dp),
              modifier = Modifier.padding(16.dp)
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier
                    .size(60.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(themeState.cardColor)
                    .border(1.dp, LivoGold.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                ) {
                  val agencyLogoSrc = myAgency.logoBase64.ifBlank { myAgency.logoUrl }
                  if (agencyLogoSrc.isNotBlank()) {
                    LivoMediaImage(
                      model = agencyLogoSrc,
                      contentDescription = myAgency.name,
                      contentScale = ContentScale.Crop,
                      modifier = Modifier.fillMaxSize()
                    )
                  } else {
                    Icon(Icons.Default.Groups, contentDescription = myAgency.name, tint = LivoCyan, modifier = Modifier.size(30.dp))
                  }
                }
                Column(modifier = Modifier.weight(1f)) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                      text = myAgency.name,
                      color = MaterialTheme.colorScheme.onSurface,
                      fontWeight = FontWeight.ExtraBold,
                      fontSize = 17.sp
                    )
                    if (myAgency.countryFlag.isNotBlank()) {
                      Spacer(modifier = Modifier.width(6.dp))
                      Text(myAgency.countryFlag, fontSize = 16.sp)
                    }
                  }
                  Text(
                    text = "Code: ${myAgency.agencyCode} • ${if (isAgencyOwner) "Owner" else "Host Member"}",
                    color = LivoCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                  )
                  val countryText = listOfNotNull(
                    myAgency.countryName.takeIf { it.isNotBlank() },
                    myAgency.bdId?.takeIf { it.isNotBlank() }?.let { "BD: $it" }
                  ).joinToString(" • ")
                  if (countryText.isNotBlank()) {
                    Text(
                      text = countryText,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      fontSize = 11.sp
                    )
                  }
                }
                IconButton(
                  onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Agency Code", myAgency.agencyCode))
                    Toast.makeText(context, "Agency Code copied: ${myAgency.agencyCode}", Toast.LENGTH_SHORT).show()
                  }
                ) {
                  Icon(Icons.Default.ContentCopy, contentDescription = "Copy Agency Code", tint = LivoGold)
                }
              }

              if (myAgency.description.isNotBlank()) {
                Text(
                  text = myAgency.description,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  fontSize = 12.sp
                )
              }

              HorizontalDivider(color = themeState.borderColor)

              Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
              ) {
                Column {
                  Text("Total Hosts", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                  Text(
                    text = "${myAgencyMembers.size.coerceAtLeast(myAgency.totalMembers)}",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                  )
                }
                Column(horizontalAlignment = Alignment.End) {
                  Text("Monthly Diamonds", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                  Text(
                    text = "💎 ${String.format("%,d", myAgency.totalMonthlyDiamonds)}",
                    color = LivoCyan,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                  )
                }
              }

              if (isAgencyOwner) {
                Row(
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Button(
                    onClick = { showAddHostDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = LivoCyan),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                      .weight(1f)
                      .heightIn(min = 48.dp)
                  ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Invite Host", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                  }
                  OutlinedButton(
                    onClick = { showEditAgencyDialog = true },
                    border = BorderStroke(1.dp, LivoGold),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                      .weight(1f)
                      .heightIn(min = 48.dp)
                      .testTag("agency_edit_button")
                  ) {
                    Icon(Icons.Default.Edit, contentDescription = null, tint = LivoGold, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Edit Agency", color = LivoGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                  }
                }
              } else {
                OutlinedButton(
                  onClick = { showLeaveAgencyConfirm = true },
                  border = BorderStroke(1.dp, LivoRose),
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("agency_leave_button")
                ) {
                  Icon(Icons.Default.ExitToApp, contentDescription = null, tint = LivoRose, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Leave Agency", color = LivoRose, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
              }
            }
          }
        }

        if (myAgencyMembers.isNotEmpty()) {
          item {
            Text(
              text = "Agency Hosts & Members (${myAgencyMembers.size})",
              color = MaterialTheme.colorScheme.onBackground,
              fontWeight = FontWeight.Bold,
              fontSize = 14.sp
            )
          }
          items(myAgencyMembers, key = { "${it.agencyId}:${it.userId}" }) { member ->
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
              border = BorderStroke(0.8.dp, themeState.borderColor),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(12.dp)
              ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                  AvatarWithFrame(avatarUrl = member.userAvatar, frameId = null, size = 40.dp)
                  Spacer(modifier = Modifier.width(10.dp))
                  Column {
                    Text(
                      text = member.userName,
                      color = MaterialTheme.colorScheme.onSurface,
                      fontWeight = FontWeight.Bold,
                      fontSize = 13.5.sp
                    )
                    Text(
                      text = "ID: ${member.userLivoId} • ${member.roleInAgency}",
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      fontSize = 11.sp
                    )
                  }
                }
                if (isAgencyOwner && member.userId != myAgency.ownerId) {
                  TextButton(
                    onClick = {
                      coroutineScope.launch {
                        val res = repository.enterprise.removeHostFromAgency(
                          agencyId = myAgency.id,
                          hostUserId = member.userId,
                          reason = "Removed by agency owner"
                        )
                        Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                      }
                    }
                  ) {
                    Text("Remove", color = LivoRose, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                  }
                }
              }
            }
          }
        }
      }

      // Directory of Registered Agencies
      item {
        Text(
          text = "Verified Agencies (${agencies.size})",
          color = MaterialTheme.colorScheme.onBackground,
          fontWeight = FontWeight.Bold,
          fontSize = 15.sp
        )
      }

      if (agencies.isEmpty()) {
        item {
          EmptyStateView(
            icon = Icons.Default.Groups,
            title = "No registered agencies yet",
            description = "Create the first verified Livo agency using a valid BD ID."
          )
        }
      } else {
        items(agencies, key = { it.id }) { agency ->
          AgencyCard(agency = agency)
        }
      }
    }
  }

  // Create Agency Dialog (Unique Name, Cropped Uploaded DP, Description, Mandatory Verified BD ID, Mandatory Country)
  if (showCreateAgencyDialog) {
    CreateUserAgencyModal(
      repository = repository,
      onDismiss = { showCreateAgencyDialog = false },
      onCreated = { created ->
        showCreateAgencyDialog = false
        Toast.makeText(context, "Agency '${created.name}' created! Code: ${created.agencyCode}", Toast.LENGTH_LONG).show()
      }
    )
  }

  // Add Host Dialog (for Agency Owner)
  if (showAddHostDialog && myAgency != null) {
    var hostLivoText by remember { mutableStateOf("") }
    var isAdding by remember { mutableStateOf(false) }

    AlertDialog(
      onDismissRequest = { if (!isAdding) showAddHostDialog = false },
      containerColor = themeState.elevatedCardColor,
      title = { Text("Add Host to ${myAgency.name}", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
      text = {
        OutlinedTextField(
          value = hostLivoText,
          onValueChange = { hostLivoText = it.filter { c -> c.isDigit() } },
          label = { Text("Host Registered Livo ID") },
          singleLine = true,
          enabled = !isAdding,
          modifier = Modifier.fillMaxWidth()
        )
      },
      confirmButton = {
        Button(
          onClick = {
            val livoId = hostLivoText.toLongOrNull() ?: return@Button
            isAdding = true
            coroutineScope.launch {
              val res = repository.enterprise.addHostToAgency(myAgency.id, livoId)
              isAdding = false
              res.onSuccess { msg ->
                showAddHostDialog = false
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
              }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Failed to add host", Toast.LENGTH_LONG).show()
              }
            }
          },
          enabled = !isAdding && hostLivoText.isNotBlank(),
          colors = ButtonDefaults.buttonColors(containerColor = LivoCyan)
        ) {
          Text(if (isAdding) "Adding..." else "Add Host", color = Color.Black, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        if (!isAdding) {
          TextButton(onClick = { showAddHostDialog = false }) {
            Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    )
  }

  // Join Agency Dialog
  if (showJoinAgencyDialog) {
    var agencyCodeInput by remember { mutableStateOf("") }
    var isJoining by remember { mutableStateOf(false) }

    AlertDialog(
      onDismissRequest = { if (!isJoining) showJoinAgencyDialog = false },
      containerColor = themeState.elevatedCardColor,
      title = { Text("Join Host Agency", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "Enter the 5-digit Agency Code provided by your agency owner (e.g. 48291).",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp
          )
          OutlinedTextField(
            value = agencyCodeInput,
            onValueChange = { agencyCodeInput = it.uppercase() },
            label = { Text("Agency Code") },
            placeholder = { Text("e.g. 48291") },
            singleLine = true,
            enabled = !isJoining,
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (agencyCodeInput.isNotBlank()) {
              isJoining = true
              coroutineScope.launch {
                val res = repository.joinAgency(agencyCodeInput.trim())
                isJoining = false
                res.onSuccess { msg ->
                  Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                  showJoinAgencyDialog = false
                }.onFailure { err ->
                  Toast.makeText(context, err.message ?: "Failed to join", Toast.LENGTH_SHORT).show()
                }
              }
            }
          },
          enabled = !isJoining,
          colors = ButtonDefaults.buttonColors(containerColor = LivoCyan)
        ) {
          Text(if (isJoining) "Joining..." else "Join Agency", color = Color.Black, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        if (!isJoining) {
          TextButton(onClick = { showJoinAgencyDialog = false }) {
            Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    )
  }

  // Edit Agency Modal (Owner edits Agency Name, Description, & Cropped DP)
  if (showEditAgencyDialog && myAgency != null && isAgencyOwner) {
    EditUserAgencyModal(
      agency = myAgency,
      repository = repository,
      onDismiss = { showEditAgencyDialog = false },
      onSaved = { updated ->
        showEditAgencyDialog = false
        Toast.makeText(context, "Agency '${updated.name}' updated!", Toast.LENGTH_SHORT).show()
      }
    )
  }

  // Leave Agency Confirmation (Non-owner Host members)
  if (showLeaveAgencyConfirm && myAgency != null && !isAgencyOwner) {
    var isLeaving by remember { mutableStateOf(false) }
    AlertDialog(
      onDismissRequest = { if (!isLeaving) showLeaveAgencyConfirm = false },
      containerColor = themeState.elevatedCardColor,
      title = {
        Text("Leave ${myAgency.name}?", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
      },
      text = {
        Text(
          "You will lose your host membership in ${myAgency.name} (Code: ${myAgency.agencyCode}). You can rejoin later with an agency code.",
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontSize = 13.sp
        )
      },
      confirmButton = {
        Button(
          onClick = {
            isLeaving = true
            coroutineScope.launch {
              val res = repository.enterprise.leaveAgencyAsHost(myAgency.id)
              isLeaving = false
              res.onSuccess { msg ->
                showLeaveAgencyConfirm = false
                myMembership = null
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
              }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Failed to leave agency", Toast.LENGTH_LONG).show()
              }
            }
          },
          enabled = !isLeaving,
          colors = ButtonDefaults.buttonColors(containerColor = LivoRose),
          modifier = Modifier.heightIn(min = 48.dp)
        ) {
          Text(if (isLeaving) "Leaving..." else "Leave Agency", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        if (!isLeaving) {
          TextButton(onClick = { showLeaveAgencyConfirm = false }) {
            Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    )
  }
}

@Composable
private fun EditUserAgencyModal(
  agency: AgencyEntity,
  repository: LivoRepository,
  onDismiss: () -> Unit,
  onSaved: (AgencyEntity) -> Unit
) {
  val scope = rememberCoroutineScope()
  val themeState = LocalLivoThemeState.current
  var agencyName by remember(agency.id) { mutableStateOf(agency.name) }
  var description by remember(agency.id) { mutableStateOf(agency.description) }
  var rawImageUri by remember { mutableStateOf<Uri?>(null) }
  var croppedDpUri by remember { mutableStateOf<Uri?>(null) }
  var isSubmitting by remember { mutableStateOf(false) }
  var formError by remember { mutableStateOf<String?>(null) }

  val dpPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      rawImageUri = uri
      formError = null
    }
  }

  AlertDialog(
    onDismissRequest = { if (!isSubmitting) onDismiss() },
    containerColor = themeState.elevatedCardColor,
    title = {
      Text(
        text = "Edit Agency Profile",
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.Bold
      )
    },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(themeState.cardColor)
            .border(BorderStroke(1.dp, LivoGold.copy(alpha = 0.6f)), RoundedCornerShape(14.dp))
            .clickable(enabled = !isSubmitting) {
              dpPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            .padding(10.dp)
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(54.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(themeState.elevatedCardColor)
          ) {
            val previewModel = croppedDpUri?.toString() ?: agency.logoBase64.ifBlank { agency.logoUrl }
            if (previewModel.isNotBlank()) {
              LivoMediaImage(
                model = previewModel,
                contentDescription = "Agency DP",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
              )
            } else {
              Icon(Icons.Default.AddAPhoto, contentDescription = "Change Agency DP", tint = LivoGold)
            }
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Agency DP",
              color = MaterialTheme.colorScheme.onSurface,
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp
            )
            Text(
              text = if (croppedDpUri != null) "New DP ready" else "Tap to pick & crop new DP",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontSize = 11.sp
            )
          }
        }

        OutlinedTextField(
          value = agencyName,
          onValueChange = {
            agencyName = it
            formError = null
          },
          label = { Text("Agency Name *") },
          singleLine = true,
          enabled = !isSubmitting,
          modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text("Agency Description") },
          maxLines = 3,
          enabled = !isSubmitting,
          modifier = Modifier.fillMaxWidth()
        )

        if (!formError.isNullOrBlank()) {
          Text(formError!!, color = LivoRose, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (agencyName.trim().length < 2) {
            formError = "Agency name must be at least 2 characters."
            return@Button
          }
          isSubmitting = true
          formError = null
          scope.launch {
            val newLogoUrl = if (croppedDpUri != null) {
              val uploadRes = repository.uploadImageToCloudStorage(croppedDpUri!!, "agencies", "logo")
              if (uploadRes.isFailure) {
                isSubmitting = false
                formError = uploadRes.exceptionOrNull()?.message ?: "Failed to upload Agency DP."
                return@launch
              }
              uploadRes.getOrThrow()
            } else {
              agency.logoUrl
            }
            val editRes = repository.enterprise.editAgencyProfile(
              agencyId = agency.id,
              newName = agencyName.trim(),
              newLogoUrl = newLogoUrl,
              newDescription = description.trim()
            )
            isSubmitting = false
            editRes.onSuccess(onSaved)
              .onFailure { formError = it.message ?: "Failed to update agency." }
          }
        },
        enabled = !isSubmitting,
        colors = ButtonDefaults.buttonColors(containerColor = LivoGold),
        modifier = Modifier.heightIn(min = 48.dp)
      ) {
        Text(if (isSubmitting) "Saving..." else "Save Changes", color = Color.Black, fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      if (!isSubmitting) {
        TextButton(onClick = onDismiss) {
          Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    }
  )

  if (rawImageUri != null) {
    ImageCropDialog(
      sourceUri = rawImageUri!!,
      title = "Crop Agency DP",
      isCircularPreview = false,
      aspectRatio = 1f,
      onCropped = { cropped ->
        croppedDpUri = cropped
        rawImageUri = null
      },
      onDismiss = { rawImageUri = null }
    )
  }
}

@Composable
private fun CreateUserAgencyModal(
  repository: LivoRepository,
  onDismiss: () -> Unit,
  onCreated: (AgencyEntity) -> Unit
) {
  val scope = rememberCoroutineScope()
  val themeState = LocalLivoThemeState.current
  var agencyName by remember { mutableStateOf("") }
  var description by remember { mutableStateOf("") }
  var bdIdInput by remember { mutableStateOf("") }
  var verifiedBd by remember { mutableStateOf<BdProfileEntity?>(null) }
  var isVerifyingBd by remember { mutableStateOf(false) }
  var bdVerifyError by remember { mutableStateOf<String?>(null) }

  var selectedCountry by remember { mutableStateOf<LivoCountry?>(null) }
  var showCountryPicker by remember { mutableStateOf(false) }

  var rawImageUri by remember { mutableStateOf<Uri?>(null) }
  var croppedDpUri by remember { mutableStateOf<Uri?>(null) }

  var isSubmitting by remember { mutableStateOf(false) }
  var formError by remember { mutableStateOf<String?>(null) }

  val dpPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      rawImageUri = uri
      formError = null
    }
  }

  AlertDialog(
    onDismissRequest = { if (!isSubmitting) onDismiss() },
    containerColor = themeState.elevatedCardColor,
    title = {
      Text(
        text = "Create Agency",
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.Bold
      )
    },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
      ) {
        // Mandatory Agency DP Picker + Crop
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(themeState.cardColor)
            .border(
              BorderStroke(1.dp, if (croppedDpUri != null) LivoGold else themeState.borderColor),
              RoundedCornerShape(14.dp)
            )
            .clickable(enabled = !isSubmitting) {
              dpPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            .padding(10.dp)
            .testTag("create_agency_dp_picker")
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(54.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(themeState.elevatedCardColor)
          ) {
            if (croppedDpUri != null) {
              LivoMediaImage(
                model = croppedDpUri.toString(),
                contentDescription = "Agency DP Preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
              )
            } else {
              Icon(Icons.Default.AddAPhoto, contentDescription = "Select Agency DP", tint = LivoGold)
            }
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = if (croppedDpUri != null) "Agency DP Selected" else "Agency Profile Picture *",
              color = MaterialTheme.colorScheme.onSurface,
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp
            )
            Text(
              text = if (croppedDpUri != null) "Tap to change & crop" else "Required: select & crop logo",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontSize = 11.sp
            )
          }
        }

        OutlinedTextField(
          value = agencyName,
          onValueChange = {
            agencyName = it
            formError = null
          },
          label = { Text("Unique Agency Name *") },
          singleLine = true,
          enabled = !isSubmitting,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("create_agency_name_input")
        )

        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text("Agency Description") },
          maxLines = 2,
          enabled = !isSubmitting,
          modifier = Modifier.fillMaxWidth()
        )

        // Mandatory BD ID + Verify
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          OutlinedTextField(
            value = bdIdInput,
            onValueChange = {
              bdIdInput = it.uppercase()
              verifiedBd = null
              bdVerifyError = null
              formError = null
            },
            label = { Text("BD ID *") },
            placeholder = { Text("e.g. BD-12345678") },
            singleLine = true,
            enabled = !isSubmitting,
            modifier = Modifier
              .weight(1f)
              .testTag("create_agency_bd_input")
          )
          Button(
            onClick = {
              if (bdIdInput.isBlank()) return@Button
              isVerifyingBd = true
              bdVerifyError = null
              scope.launch {
                val found = repository.enterprise.lookupActiveBdByIdOrLivoId(bdIdInput.trim())
                isVerifyingBd = false
                if (found != null) {
                  verifiedBd = found
                } else {
                  verifiedBd = null
                  bdVerifyError = "BD ID not found or inactive."
                }
              }
            },
            enabled = !isSubmitting && !isVerifyingBd && bdIdInput.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = LivoCyan),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
          ) {
            Text(if (isVerifyingBd) "..." else "Verify", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
          }
        }

        if (verifiedBd != null) {
          Text(
            text = "Verified BD: ${verifiedBd!!.name} (${verifiedBd!!.bdId})",
            color = SpeakingGreen,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold
          )
        } else if (!bdVerifyError.isNullOrBlank()) {
          Text(
            text = bdVerifyError!!,
            color = LivoRose,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold
          )
        }

        // Mandatory Searchable Country Selector
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = themeState.cardColor,
          border = BorderStroke(1.dp, if (selectedCountry != null) LivoGold else themeState.borderColor),
          modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isSubmitting) { showCountryPicker = true }
            .testTag("create_agency_country_picker")
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(14.dp)
          ) {
            Text(
              text = selectedCountry?.let { "${it.flag} ${it.name}" } ?: "Select Country *",
              color = if (selectedCountry != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
              fontSize = 13.5.sp,
              fontWeight = FontWeight.Medium
            )
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }

        if (!formError.isNullOrBlank()) {
          Text(
            text = formError!!,
            color = LivoRose,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          when {
            croppedDpUri == null -> formError = "Please select and crop an Agency DP."
            agencyName.trim().length < 2 -> formError = "Agency name must be at least 2 characters."
            bdIdInput.isBlank() -> formError = "Please enter and verify a valid BD ID."
            selectedCountry == null -> formError = "Please select your agency country."
            else -> {
              formError = null
              isSubmitting = true
              scope.launch {
                val uploadRes = repository.uploadImageToCloudStorage(croppedDpUri!!, "agencies", "logo")
                if (uploadRes.isFailure) {
                  isSubmitting = false
                  formError = uploadRes.exceptionOrNull()?.message ?: "Failed to upload Agency DP."
                  return@launch
                }
                val createRes = repository.enterprise.createUserAgency(
                  name = agencyName.trim(),
                  logoUrl = uploadRes.getOrThrow(),
                  description = description.trim(),
                  bdIdInput = verifiedBd?.bdId ?: bdIdInput.trim(),
                  country = selectedCountry!!
                )
                isSubmitting = false
                createRes.onSuccess(onCreated)
                  .onFailure { formError = it.message ?: "Failed to create agency." }
              }
            }
          }
        },
        enabled = !isSubmitting,
        colors = ButtonDefaults.buttonColors(containerColor = LivoGold),
        modifier = Modifier.testTag("confirm_create_agency_button")
      ) {
        if (isSubmitting) {
          CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Creating...", color = Color.Black, fontWeight = FontWeight.Bold)
        } else {
          Text("Create Agency", color = Color.Black, fontWeight = FontWeight.Bold)
        }
      }
    },
    dismissButton = {
      if (!isSubmitting) {
        TextButton(onClick = onDismiss) {
          Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    }
  )

  if (rawImageUri != null) {
    ImageCropDialog(
      sourceUri = rawImageUri!!,
      title = "Crop Agency DP",
      isCircularPreview = false,
      aspectRatio = 1f,
      onCropped = { cropped ->
        croppedDpUri = cropped
        rawImageUri = null
      },
      onDismiss = { rawImageUri = null }
    )
  }

  if (showCountryPicker) {
    CountryPickerDialog(
      selectedCountryCode = selectedCountry?.code,
      onSelectCountry = {
        selectedCountry = it
        showCountryPicker = false
        formError = null
      },
      onDismiss = { showCountryPicker = false }
    )
  }
}

@Composable
fun AgencyCard(agency: AgencyEntity) {
  val themeState = LocalLivoThemeState.current
  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
    border = BorderStroke(1.dp, themeState.borderColor),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(themeState.elevatedCardColor)
        ) {
          val cardLogoSrc = agency.logoBase64.ifBlank { agency.logoUrl }
          if (cardLogoSrc.isNotBlank()) {
            LivoMediaImage(
              model = cardLogoSrc,
              contentDescription = agency.name,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize()
            )
          } else {
            Icon(Icons.Default.Groups, contentDescription = null, tint = LivoCyan)
          }
        }
        Column(modifier = Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = agency.name,
              color = MaterialTheme.colorScheme.onSurface,
              fontWeight = FontWeight.Bold,
              fontSize = 15.sp
            )
            if (agency.countryFlag.isNotBlank()) {
              Spacer(modifier = Modifier.width(6.dp))
              Text(agency.countryFlag, fontSize = 14.sp)
            }
          }
          Text(
            text = "Code: ${agency.agencyCode} • Owner: ${agency.ownerName}",
            color = LivoCyan,
            fontSize = 12.sp
          )
          if (!agency.bdId.isNullOrBlank()) {
            Text(
              text = "BD ID: ${agency.bdId}",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontSize = 11.sp
            )
          }
        }
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = LivoCyan.copy(alpha = 0.16f)
        ) {
          Text(
            text = agency.status,
            color = LivoCyan,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
          )
        }
      }

      if (agency.description.isNotBlank()) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = agency.description,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontSize = 12.sp
        )
      }

      Spacer(modifier = Modifier.height(10.dp))
      HorizontalDivider(color = themeState.borderColor)
      Spacer(modifier = Modifier.height(8.dp))

      Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Text(
          text = "Hosts: ${agency.totalMembers}",
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontSize = 11.sp
        )
        Text(
          text = "Monthly: 💎 ${String.format("%,d", agency.totalMonthlyDiamonds)}",
          color = LivoCyan,
          fontWeight = FontWeight.Bold,
          fontSize = 11.sp
        )
      }
    }
  }
}
