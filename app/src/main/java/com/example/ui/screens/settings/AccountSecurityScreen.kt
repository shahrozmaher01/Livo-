package com.example.ui.screens.settings

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.data.model.LivoCountries
import com.example.data.repository.LivoRepository
import com.example.ui.components.CountryPickerDialog
import com.example.ui.localization.livoStr
import com.example.ui.theme.LivoCyan
import com.example.ui.theme.LivoRose
import com.example.ui.theme.LivoViolet
import com.example.ui.theme.SpeakingGreen
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private tailrec fun Context.findSecurityActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findSecurityActivity()
  else -> null
}

private fun maskEmailForSecurity(raw: String): String {
  val trimmed = raw.trim()
  val at = trimmed.indexOf('@')
  if (at <= 0) return if (trimmed.isBlank()) "Linked" else "***"
  val local = trimmed.substring(0, at)
  val domain = trimmed.substring(at)
  val visible = local.take(2)
  return "$visible***$domain"
}

private fun maskPhoneForSecurity(raw: String): String {
  val digits = raw.filter { it.isDigit() }
  if (digits.length <= 4) return "****"
  val prefix = if (raw.trim().startsWith("+")) "+${digits.take(2)}" else digits.take(2)
  val suffix = digits.takeLast(2)
  return "$prefix${"*".repeat((digits.length - 4).coerceAtLeast(4))}$suffix"
}

private fun maskAuthIdentifier(methodType: String, identifier: String): String {
  return when {
    identifier.contains("@") -> maskEmailForSecurity(identifier)
    methodType.contains("PHONE", ignoreCase = true) || identifier.count { it.isDigit() } >= 7 -> maskPhoneForSecurity(identifier)
    else -> identifier
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSecurityScreen(
  repository: LivoRepository,
  onBackClick: () -> Unit,
  onLoggedOutAll: () -> Unit
) {
  val context = LocalContext.current
  val activity = remember(context) { context.findSecurityActivity() }
  val credentialManager = remember(context) { CredentialManager.create(context) }
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val userId = currentUser?.id.orEmpty()
  val methods by repository.multiAuth.observeUserAuthMethods(userId).collectAsState(initial = emptyList())
  val sessions by repository.multiAuth.observeUserSessions(userId).collectAsState(initial = emptyList())

  var hasPasswordProvider by remember(userId) { mutableStateOf(repository.multiAuth.hasFirebasePasswordProvider()) }
  var hasGoogleProvider by remember(userId) { mutableStateOf(repository.multiAuth.hasFirebaseGoogleProvider()) }
  var hasPhoneProvider by remember(userId, currentUser?.phoneNumber) {
    mutableStateOf(repository.multiAuth.hasFirebasePhoneProvider() || !currentUser?.phoneNumber.isNullOrBlank())
  }

  var currentPasswordInput by remember { mutableStateOf("") }
  var newPasswordInput by remember { mutableStateOf("") }
  var confirmPasswordInput by remember { mutableStateOf("") }
  var showCurrentPassword by remember { mutableStateOf(false) }
  var showNewPassword by remember { mutableStateOf(false) }
  var showConfirmPassword by remember { mutableStateOf(false) }
  var isSavingPassword by remember { mutableStateOf(false) }

  // Account linking state (Phone & Google)
  val defaultCountry = remember(currentUser?.countryCode) {
    LivoCountries.findByCodeOrName(currentUser?.phoneCountryCode.orEmpty().ifBlank { currentUser?.countryCode.orEmpty() })
      ?: LivoCountries.findByCodeOrName("PK")
      ?: LivoCountries.ALL.first()
  }
  var linkPhoneCountry by remember(currentUser?.id) { mutableStateOf(defaultCountry) }
  var showCountryPicker by remember { mutableStateOf(false) }
  var showLinkPhoneForm by remember { mutableStateOf(false) }
  var linkPhoneNumber by remember { mutableStateOf("") }
  var linkOtpCode by remember { mutableStateOf("") }
  var linkOtpSent by remember { mutableStateOf(false) }
  var isLinkingAccount by remember { mutableStateOf(false) }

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
        .imePadding()
    ) {
      // 1. Account Password Management
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline)
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
            Text(
              text = if (hasPasswordProvider) "Change Account Password" else "Set Account Password",
              fontWeight = FontWeight.Bold,
              fontSize = 15.sp
            )
            Text(
              text = "Use your password with MILO ID (${currentUser?.livoId ?: 0}), Email, or verified Phone Number. Passwords require 8+ chars with a letter and number/symbol.",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontSize = 12.sp
            )

            if (hasPasswordProvider) {
              OutlinedTextField(
                value = currentPasswordInput,
                onValueChange = { currentPasswordInput = it },
                label = { Text("Current Password") },
                trailingIcon = {
                  IconButton(
                    onClick = { showCurrentPassword = !showCurrentPassword },
                    modifier = Modifier.size(48.dp).testTag("security_current_password_eye")
                  ) {
                    Icon(
                      imageVector = if (showCurrentPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                      contentDescription = if (showCurrentPassword) "Hide password" else "Show password"
                    )
                  }
                },
                visualTransformation = if (showCurrentPassword) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("security_current_password_input")
              )
            }

            OutlinedTextField(
              value = newPasswordInput,
              onValueChange = { newPasswordInput = it },
              label = { Text("New Password") },
              trailingIcon = {
                IconButton(
                  onClick = { showNewPassword = !showNewPassword },
                  modifier = Modifier.size(48.dp).testTag("security_new_password_eye")
                ) {
                  Icon(
                    imageVector = if (showNewPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = if (showNewPassword) "Hide password" else "Show password"
                  )
                }
              },
              visualTransformation = if (showNewPassword) VisualTransformation.None else PasswordVisualTransformation(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("security_password_input")
            )

            OutlinedTextField(
              value = confirmPasswordInput,
              onValueChange = { confirmPasswordInput = it },
              label = { Text("Confirm New Password") },
              trailingIcon = {
                IconButton(
                  onClick = { showConfirmPassword = !showConfirmPassword },
                  modifier = Modifier.size(48.dp).testTag("security_confirm_password_eye")
                ) {
                  Icon(
                    imageVector = if (showConfirmPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = if (showConfirmPassword) "Hide password" else "Show password"
                  )
                }
              },
              visualTransformation = if (showConfirmPassword) VisualTransformation.None else PasswordVisualTransformation(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("security_confirm_password_input")
            )

            Button(
              onClick = {
                scope.launch {
                  isSavingPassword = true
                  val res = repository.multiAuth.changeOrSetFirebasePassword(
                    currentPassword = currentPasswordInput.takeIf { hasPasswordProvider },
                    newPassword = newPasswordInput,
                    confirmPassword = confirmPasswordInput
                  )
                  isSavingPassword = false
                  Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_LONG).show()
                  if (res.isSuccess) {
                    currentPasswordInput = ""
                    newPasswordInput = ""
                    confirmPasswordInput = ""
                    hasPasswordProvider = repository.multiAuth.hasFirebasePasswordProvider()
                  }
                }
              },
              enabled = !isSavingPassword,
              colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("save_password_credential_button")
            ) {
              if (isSavingPassword) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
              } else {
                Text(
                  text = if (hasPasswordProvider) "Update Password" else "Set Password",
                  fontWeight = FontWeight.Bold
                )
              }
            }
          }
        }
      }

      // 2. Account Linking (Same Firebase UID — Never Merges Accounts)
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline)
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
            Text("Linked Accounts (UID Preserved)", fontWeight = FontWeight.Bold, fontSize = 15.sp)

            // Google Link Row
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Google Account", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                Text(
                  text = if (hasGoogleProvider) maskEmailForSecurity(currentUser?.email.orEmpty()) else "Not linked",
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  fontSize = 11.5.sp
                )
              }
              if (hasGoogleProvider) {
                Text("Linked", color = SpeakingGreen, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              } else {
                OutlinedButton(
                  onClick = {
                    scope.launch {
                      isLinkingAccount = true
                      val res = repository.multiAuth.linkGoogleToCurrentAccount(credentialManager)
                      isLinkingAccount = false
                      Toast.makeText(context, res.fold({ it }, { it.message ?: "Link failed" }), Toast.LENGTH_LONG).show()
                      if (res.isSuccess) {
                        hasGoogleProvider = repository.multiAuth.hasFirebaseGoogleProvider()
                      }
                    }
                  },
                  enabled = !isLinkingAccount,
                  modifier = Modifier.heightIn(min = 48.dp).testTag("link_google_account_button")
                ) {
                  Text("Link Google", color = LivoCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
              }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            // Phone Link Row
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Phone Number", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                Text(
                  text = currentUser?.phoneNumber?.takeIf { it.isNotBlank() }?.let { maskPhoneForSecurity(it) } ?: "Not linked",
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  fontSize = 11.5.sp
                )
              }
              if (hasPhoneProvider && !currentUser?.phoneNumber.isNullOrBlank()) {
                Text("Verified", color = SpeakingGreen, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              } else {
                OutlinedButton(
                  onClick = { showLinkPhoneForm = !showLinkPhoneForm },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("link_phone_toggle_button")
                ) {
                  Text(if (showLinkPhoneForm) "Close" else "Link Phone", color = LivoCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
              }
            }

            if (showLinkPhoneForm && (!hasPhoneProvider || currentUser?.phoneNumber.isNullOrBlank())) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                OutlinedButton(
                  onClick = { showCountryPicker = true },
                  contentPadding = PaddingValues(horizontal = 8.dp),
                  modifier = Modifier.heightIn(min = 48.dp)
                ) {
                  Text("${linkPhoneCountry.flag} ${linkPhoneCountry.dialCode}", fontSize = 12.sp)
                }
                OutlinedTextField(
                  value = linkPhoneNumber,
                  onValueChange = { ch -> linkPhoneNumber = ch.filter { it.isDigit() }.take(15) },
                  label = { Text("Phone Number") },
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                  singleLine = true,
                  modifier = Modifier.weight(1f).testTag("link_phone_input")
                )
              }
              if (linkOtpSent) {
                OutlinedTextField(
                  value = linkOtpCode,
                  onValueChange = { ch -> linkOtpCode = ch.filter { it.isDigit() }.take(6) },
                  label = { Text("6-Digit OTP") },
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth().testTag("link_phone_otp_input")
                )
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                  onClick = {
                    val host = activity
                    if (host == null) {
                      Toast.makeText(context, "Unable to open verification.", Toast.LENGTH_SHORT).show()
                      return@OutlinedButton
                    }
                    val e164 = LivoCountries.normalizeE164(linkPhoneCountry.dialCode, linkPhoneNumber)
                    scope.launch {
                      if (repository.multiAuth.isPhoneAlreadyRegistered(e164, userId)) {
                        Toast.makeText(context, "Phone number already belongs to another account.", Toast.LENGTH_LONG).show()
                        return@launch
                      }
                      isLinkingAccount = true
                      repository.multiAuth.startFirebasePhoneOtp(
                        activity = host,
                        phoneNumberE164 = e164,
                        linkMode = true,
                        onCodeSent = {
                          isLinkingAccount = false
                          linkOtpSent = true
                          Toast.makeText(context, "OTP sent to $e164", Toast.LENGTH_SHORT).show()
                        },
                        onAutoVerified = {
                          isLinkingAccount = false
                          hasPhoneProvider = true
                          showLinkPhoneForm = false
                        },
                        onError = { err ->
                          isLinkingAccount = false
                          Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                        }
                      )
                    }
                  },
                  enabled = !isLinkingAccount,
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                  Text(if (linkOtpSent) "Resend OTP" else "Send OTP", fontSize = 12.sp)
                }

                if (linkOtpSent) {
                  Button(
                    onClick = {
                      scope.launch {
                        isLinkingAccount = true
                        val res = repository.multiAuth.verifyAndLinkPhoneToCurrentAccount(
                          code = linkOtpCode,
                          country = linkPhoneCountry,
                          nationalPhone = linkPhoneNumber
                        )
                        isLinkingAccount = false
                        Toast.makeText(context, res.fold({ it }, { it.message ?: "Link failed" }), Toast.LENGTH_LONG).show()
                        if (res.isSuccess) {
                          hasPhoneProvider = true
                          showLinkPhoneForm = false
                          linkOtpSent = false
                          linkOtpCode = ""
                          linkPhoneNumber = ""
                        }
                      }
                    },
                    enabled = !isLinkingAccount,
                    colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                  ) {
                    Text("Verify & Link", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                  }
                }
              }
            }
          }
        }
      }

      item {
        Text("Linked Sign-In Methods", fontWeight = FontWeight.Bold, fontSize = 15.sp)
      }
      if (methods.isEmpty()) {
        item {
          Text(
            "Link Google, Phone, or Password above to enable multi-method sign-in.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp
          )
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
                Text(maskAuthIdentifier(m.methodType, m.identifier), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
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

  if (showCountryPicker) {
    CountryPickerDialog(
      selectedCountryCode = linkPhoneCountry.code,
      showDialCode = true,
      onSelectCountry = {
        linkPhoneCountry = it
        showCountryPicker = false
      },
      onDismiss = { showCountryPicker = false }
    )
  }
}
