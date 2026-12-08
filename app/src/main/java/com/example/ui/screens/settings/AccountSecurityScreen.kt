package com.example.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.LivoRepository
import com.example.ui.localization.livoStr
import com.example.ui.theme.LivoRose
import com.example.ui.theme.SpeakingGreen
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSecurityScreen(
  repository: LivoRepository,
  onBackClick: () -> Unit,
  onLoggedOutAll: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val userId = currentUser?.id.orEmpty()
  val methods by repository.multiAuth.observeUserAuthMethods(userId).collectAsState(initial = emptyList())
  val sessions by repository.multiAuth.observeUserSessions(userId).collectAsState(initial = emptyList())

  var selectedMethod by remember { mutableStateOf("LIVO_ID_PASSWORD") }
  var identifierInput by remember(currentUser?.email) { mutableStateOf(currentUser?.email.orEmpty()) }
  var passwordInput by remember { mutableStateOf("") }
  val dateFmt = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()) }

  Scaffold(
    containerColor = Color.Transparent,
    topBar = {
      TopAppBar(
        title = { Text(livoStr("profile_security", "Account Security"), fontWeight = FontWeight.Bold) },
        navigationIcon = {
          IconButton(onClick = onBackClick, modifier = Modifier.size(48.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
      )
    }
  ) { padding ->
    LazyColumn(
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
    ) {
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline)
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
            Text("Set / Update Login Password", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(
              text = "Link Livo ID (${currentUser?.livoId ?: 0}), Gmail, or Mobile credentials for fast multi-method sign-in.",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontSize = 12.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              listOf(
                "LIVO_ID_PASSWORD" to "Livo ID",
                "GMAIL_PASSWORD" to "Gmail",
                "MOBILE_PASSWORD" to "Mobile"
              ).forEach { (key, label) ->
                FilterChip(
                  selected = selectedMethod == key,
                  onClick = { selectedMethod = key },
                  label = { Text(label, fontSize = 11.sp) }
                )
              }
            }
            if (selectedMethod != "LIVO_ID_PASSWORD") {
              OutlinedTextField(
                value = identifierInput,
                onValueChange = { identifierInput = it },
                label = { Text(if (selectedMethod == "MOBILE_PASSWORD") "Mobile (+92...)" else "Gmail Address") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
              )
            }
            OutlinedTextField(
              value = passwordInput,
              onValueChange = { passwordInput = it },
              label = { Text("New Password (min 8 chars)") },
              visualTransformation = PasswordVisualTransformation(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("security_password_input")
            )
            Button(
              onClick = {
                scope.launch {
                  val res = repository.multiAuth.setOrUpdatePasswordCredential(
                    methodType = selectedMethod,
                    identifier = identifierInput,
                    newPassword = passwordInput
                  )
                  Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                  if (res.isSuccess) passwordInput = ""
                }
              },
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("save_password_credential_button")
            ) {
              Text("Save Password Credential", fontWeight = FontWeight.Bold)
            }
          }
        }
      }

      item {
        Text("Linked Sign-In Methods", fontWeight = FontWeight.Bold, fontSize = 15.sp)
      }
      if (methods.isEmpty()) {
        item {
          Text("Signed in via Google. Configure extra login credentials above.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        }
      } else {
        items(methods, key = { it.methodId }) { m ->
          Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth().padding(12.dp)
            ) {
              Column {
                Text(m.methodType, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(m.identifier, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
              }
              Text(
                text = if (m.isVerified) "Verified" else "Unverified",
                color = if (m.isVerified) SpeakingGreen else LivoRose,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
              )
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
          Text("Active Device Sessions", fontWeight = FontWeight.Bold, fontSize = 15.sp)
          TextButton(onClick = {
            scope.launch {
              val res = repository.multiAuth.logoutAllDevices(userId)
              Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              repository.logoutWithFirebaseAuth(context)
              onLoggedOutAll()
            }
          }) {
            Text("Logout All Devices", color = LivoRose, fontWeight = FontWeight.Bold)
          }
        }
      }

      items(sessions, key = { it.sessionId }) { s ->
        Card(
          shape = RoundedCornerShape(12.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().padding(12.dp)
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("${s.deviceLabel} • ${s.authMethod}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
              Text(
                text = "Active ${dateFmt.format(Date(s.lastSeenAt))} • ${if (s.isActive) "Active" else "Revoked"}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp
              )
            }
            if (s.isActive) {
              TextButton(onClick = {
                scope.launch { repository.multiAuth.revokeSession(s.sessionId) }
              }) {
                Text("Revoke", color = LivoRose, fontSize = 12.sp)
              }
            }
          }
        }
      }
    }
  }
}
