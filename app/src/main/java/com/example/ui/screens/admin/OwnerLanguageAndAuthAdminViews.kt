package com.example.ui.screens.admin

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AuthSystemSettingsEntity
import com.example.data.repository.LivoRepository
import com.example.ui.screens.enterprise.EnterpriseColors
import com.example.ui.screens.enterprise.EnterpriseSectionBanner
import com.example.ui.screens.enterprise.enterpriseTextFieldColors
import kotlinx.coroutines.launch

@Composable
fun OwnerLanguageAdminView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val languages by repository.themeAndLanguage.observeAllLanguages().collectAsState(initial = emptyList())

  var selectedLangCode by remember { mutableStateOf("en") }
  var editKey by remember { mutableStateOf("home_live_rooms") }
  var editValue by remember { mutableStateOf("") }
  var importJsonInput by remember { mutableStateOf("") }

  LazyColumn(
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    item {
      EnterpriseSectionBanner(
        title = "18-Language Global Localization",
        subtitle = "Enable or disable any language, override translation keys live, or export/import JSON language packs.",
        badgeText = "${languages.count { it.isEnabled }}/18 ACTIVE",
        icon = Icons.Default.Translate
      )
    }

    item {
      Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
          Text("Edit / Override Translation Key ($selectedLangCode)", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold)
          OutlinedTextField(value = editKey, onValueChange = { editKey = it }, label = { Text("String Key (e.g. nav_home)") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = editValue, onValueChange = { editValue = it }, label = { Text("Translated Text") }, colors = enterpriseTextFieldColors(), modifier = Modifier.fillMaxWidth())
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
              onClick = {
                scope.launch {
                  val res = repository.themeAndLanguage.upsertTranslationKey(selectedLangCode, editKey, editValue)
                  Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
                }
              },
              colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) { Text("Save Translation", fontWeight = FontWeight.Bold) }

            OutlinedButton(
              onClick = {
                scope.launch {
                  val json = repository.themeAndLanguage.exportTranslationsJson(selectedLangCode)
                  val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Livo_$selectedLangCode.json")
                    putExtra(Intent.EXTRA_TEXT, json)
                  }
                  context.startActivity(Intent.createChooser(send, "Export Language Pack"))
                }
              },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) { Text("Export JSON", fontSize = 12.sp) }
          }

          OutlinedTextField(
            value = importJsonInput,
            onValueChange = { importJsonInput = it },
            label = { Text("Paste JSON Language Pack to Import") },
            colors = enterpriseTextFieldColors(),
            maxLines = 3,
            modifier = Modifier.fillMaxWidth()
          )
          OutlinedButton(
            onClick = {
              if (importJsonInput.isBlank()) return@OutlinedButton
              scope.launch {
                val res = repository.themeAndLanguage.importTranslationsJson(selectedLangCode, importJsonInput)
                Toast.makeText(context, res.fold({ "Imported $it keys" }, { it.message ?: "Invalid JSON" }), Toast.LENGTH_SHORT).show()
                if (res.isSuccess) importJsonInput = ""
              }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
          ) { Text("Import JSON into $selectedLangCode") }
        }
      }
    }

    items(languages, key = { it.languageCode }) { lang ->
      Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth().padding(10.dp)
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("${lang.nativeName} (${lang.englishName})", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text(
              text = "${lang.languageCode.uppercase()} • ${if (lang.isRtl) "RTL" else "LTR"} • ${lang.completionPercent}%",
              color = EnterpriseColors.TextMuted,
              fontSize = 11.sp
            )
          }
          TextButton(onClick = { selectedLangCode = lang.languageCode }) {
            Text(if (selectedLangCode == lang.languageCode) "Editing" else "Edit", color = EnterpriseColors.Sky, fontSize = 11.sp)
          }
          Switch(
            checked = lang.isEnabled,
            onCheckedChange = { enabled ->
              scope.launch {
                val res = repository.themeAndLanguage.toggleLanguageEnabled(lang.languageCode, enabled)
                res.onFailure { Toast.makeText(context, it.message ?: "Error", Toast.LENGTH_SHORT).show() }
              }
            }
          )
        }
      }
    }
  }
}

@Composable
fun OwnerAuthSecurityAdminView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val settings by repository.multiAuth.observeAuthSettings().collectAsState(initial = AuthSystemSettingsEntity())
  val sessions by repository.multiAuth.observeAllSessions().collectAsState(initial = emptyList())
  val auditLogs by repository.multiAuth.observeLoginAuditLogs().collectAsState(initial = emptyList())

  var otpExpiry by remember(settings) { mutableStateOf(settings.otpExpirySeconds.toString()) }
  var maxAttempts by remember(settings) { mutableStateOf(settings.maxLoginAttempts.toString()) }
  var lockoutMins by remember(settings) { mutableStateOf(settings.lockoutMinutes.toString()) }
  var webhookUrl by remember(settings) { mutableStateOf(settings.otpWebhookUrl) }

  LazyColumn(
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    item {
      EnterpriseSectionBanner(
        title = "Auth & Session Security Control",
        subtitle = "Toggle login methods, configure OTP & lockout policy, manage webhook gateways, and revoke sessions.",
        badgeText = "7 METHODS",
        icon = Icons.Default.Security
      )
    }

    item {
      Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(14.dp)) {
          Text("Enabled Authentication Methods", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold)
          AuthMethodToggleRow("Google Sign-In", settings.enableGoogleSignIn) { v ->
            scope.launch { repository.multiAuth.saveAuthSettings(settings.copy(enableGoogleSignIn = v)) }
          }
          AuthMethodToggleRow("Gmail + Password", settings.enableGmailPassword) { v ->
            scope.launch { repository.multiAuth.saveAuthSettings(settings.copy(enableGmailPassword = v)) }
          }
          AuthMethodToggleRow("Gmail Verification Code", settings.enableGmailCode) { v ->
            scope.launch { repository.multiAuth.saveAuthSettings(settings.copy(enableGmailCode = v)) }
          }
          AuthMethodToggleRow("Mobile + Password", settings.enableMobilePassword) { v ->
            scope.launch { repository.multiAuth.saveAuthSettings(settings.copy(enableMobilePassword = v)) }
          }
          AuthMethodToggleRow("Mobile SMS OTP", settings.enableMobileOtp) { v ->
            scope.launch { repository.multiAuth.saveAuthSettings(settings.copy(enableMobileOtp = v)) }
          }
          AuthMethodToggleRow("WhatsApp OTP", settings.enableWhatsAppOtp) { v ->
            scope.launch { repository.multiAuth.saveAuthSettings(settings.copy(enableWhatsAppOtp = v)) }
          }
          AuthMethodToggleRow("Livo ID + Password", settings.enableLivoIdPassword) { v ->
            scope.launch { repository.multiAuth.saveAuthSettings(settings.copy(enableLivoIdPassword = v)) }
          }

          Spacer(modifier = Modifier.height(6.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = otpExpiry, onValueChange = { otpExpiry = it }, label = { Text("OTP Exp (s)") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
            OutlinedTextField(value = maxAttempts, onValueChange = { maxAttempts = it }, label = { Text("Max Tries") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
            OutlinedTextField(value = lockoutMins, onValueChange = { lockoutMins = it }, label = { Text("Lock (m)") }, colors = enterpriseTextFieldColors(), modifier = Modifier.weight(1f))
          }
          OutlinedTextField(
            value = webhookUrl,
            onValueChange = { webhookUrl = it },
            label = { Text("HTTPS OTP Gateway Webhook (WhatsApp/Mail)") },
            colors = enterpriseTextFieldColors(),
            modifier = Modifier.fillMaxWidth()
          )
          Button(
            onClick = {
              scope.launch {
                val cleanUrl = webhookUrl.trim()
                if (cleanUrl.isNotBlank() && !cleanUrl.startsWith("https://")) {
                  Toast.makeText(context, "Webhook URL must start with https://", Toast.LENGTH_SHORT).show()
                  return@launch
                }
                val res = repository.multiAuth.saveAuthSettings(
                  settings.copy(
                    otpExpirySeconds = otpExpiry.toIntOrNull() ?: 300,
                    maxLoginAttempts = maxAttempts.toIntOrNull() ?: 5,
                    lockoutMinutes = lockoutMins.toIntOrNull() ?: 15,
                    otpWebhookUrl = cleanUrl,
                    isWhatsAppProviderConfigured = cleanUrl.startsWith("https://")
                  )
                )
                Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
          ) { Text("Save Security Policy", fontWeight = FontWeight.Bold) }
        }
      }
    }

    item {
      Text("Active Device Sessions (${sessions.count { it.isActive }})", color = EnterpriseColors.Sky, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
    }
    items(sessions.take(25), key = { it.sessionId }) { s ->
      Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth().padding(10.dp)
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("${s.deviceLabel} • ${s.authMethod}", color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
            Text("UID: ${s.userId.take(10)} • Active: ${s.isActive}", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
          }
          if (s.isActive) {
            TextButton(onClick = { scope.launch { repository.multiAuth.revokeSession(s.sessionId) } }) {
              Text("Force Logout", color = EnterpriseColors.Crimson, fontSize = 11.sp)
            }
          }
        }
      }
    }

    item {
      Text("Recent Login Audit Logs (${auditLogs.size})", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
    }
    items(auditLogs.take(25), key = { it.id }) { log ->
      Surface(shape = RoundedCornerShape(10.dp), color = EnterpriseColors.SurfaceCard, modifier = Modifier.fillMaxWidth()) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.padding(10.dp)
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("${log.authMethod} • ${log.identifier}", color = EnterpriseColors.TextMain, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(log.detail, color = EnterpriseColors.TextMuted, fontSize = 10.5.sp)
          }
          Text(log.status, color = if (log.status == "SUCCESS") EnterpriseColors.Emerald else EnterpriseColors.Crimson, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

@Composable
private fun AuthMethodToggleRow(label: String, checked: Boolean, onChanged: (Boolean) -> Unit) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
    modifier = Modifier.fillMaxWidth()
  ) {
    Text(label, color = EnterpriseColors.TextMain, fontSize = 13.sp)
    Switch(checked = checked, onCheckedChange = onChanged)
  }
}
