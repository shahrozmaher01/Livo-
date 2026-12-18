package com.example.ui.screens.admin

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.example.data.media.CloudinaryUploader
import com.example.data.media.LivoImageProcessor
import com.example.data.model.AdminBadgeConfigEntity
import com.example.data.model.ChatBubbleEntity
import com.example.data.model.UserRole
import com.example.data.repository.LivoRepository
import com.example.data.repository.assignCosmeticToUserByLivoId
import com.example.data.repository.observeAdminBadgeConfig
import com.example.data.repository.removeCosmeticFromUserByLivoId
import com.example.data.repository.saveAdminBadgeConfig
import com.example.ui.components.AdminBadge
import com.example.ui.components.NinePatchChatBubble
import com.example.ui.screens.enterprise.EnterpriseColors
import com.example.ui.screens.enterprise.enterpriseTextFieldColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BubbleNinePatchStudioControls(
  stretchLeft: Float,
  stretchTop: Float,
  stretchRight: Float,
  stretchBottom: Float,
  textTheme: String,
  mediaUrl: String,
  primaryColorHex: Long,
  secondaryColorHex: Long,
  onStretchChange: (left: Float, top: Float, right: Float, bottom: Float) -> Unit,
  onTextThemeChange: (String) -> Unit
) {
  val previewBubble = remember(stretchLeft, stretchTop, stretchRight, stretchBottom, textTheme, mediaUrl, primaryColorHex, secondaryColorHex) {
    ChatBubbleEntity(
      name = "Preview",
      mediaUrl = mediaUrl,
      bgColorHex = secondaryColorHex,
      borderColorHex = primaryColorHex,
      stretchLeft = stretchLeft,
      stretchTop = stretchTop,
      stretchRight = stretchRight,
      stretchBottom = stretchBottom,
      textTheme = textTheme
    )
  }
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text("9-Patch Bubble Stretch & Text Contrast", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      FilterChip(selected = textTheme == "LIGHT", onClick = { onTextThemeChange("LIGHT") }, label = { Text("LIGHT Text", fontSize = 11.sp) })
      FilterChip(selected = textTheme == "DARK", onClick = { onTextThemeChange("DARK") }, label = { Text("DARK Text", fontSize = 11.sp) })
    }
    Text("Left ${String.format("%.2f", stretchLeft)} • Right ${String.format("%.2f", stretchRight)}", color = EnterpriseColors.TextMuted, fontSize = 10.5.sp)
    Slider(value = stretchLeft.coerceIn(0.05f, 0.45f), onValueChange = { onStretchChange(it, stretchTop, stretchRight, stretchBottom) }, valueRange = 0.05f..0.45f)
    Slider(value = stretchRight.coerceIn(0.55f, 0.95f), onValueChange = { onStretchChange(stretchLeft, stretchTop, it, stretchBottom) }, valueRange = 0.55f..0.95f)
    Text("Top ${String.format("%.2f", stretchTop)} • Bottom ${String.format("%.2f", stretchBottom)}", color = EnterpriseColors.TextMuted, fontSize = 10.5.sp)
    Slider(value = stretchTop.coerceIn(0.05f, 0.45f), onValueChange = { onStretchChange(stretchLeft, it, stretchRight, stretchBottom) }, valueRange = 0.05f..0.45f)
    Slider(value = stretchBottom.coerceIn(0.55f, 0.95f), onValueChange = { onStretchChange(stretchLeft, stretchTop, stretchRight, it) }, valueRange = 0.55f..0.95f)
    NinePatchChatBubble(bubble = previewBubble) { textColor ->
      Text("Hello Livo! Sample 9-patch chat message preview.", color = textColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
  }
}

@Composable
fun CloudinaryEntryVideoControls(
  entryBannerUrl: String,
  entryEffectVideoUrl: String,
  onBannerUrlChange: (String) -> Unit,
  onVideoUrlChange: (String) -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val storedCfg = remember(context) { CloudinaryUploader.getConfig(context) }
  var cloudName by remember { mutableStateOf(storedCfg.cloudName) }
  var uploadPreset by remember { mutableStateOf(storedCfg.uploadPreset) }
  var isUploading by remember { mutableStateOf(false) }

  val bannerPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    scope.launch {
      isUploading = true
      val res = withContext(Dispatchers.IO) {
        LivoImageProcessor.processTransparentAssetToBase64(context, uri, 720, 220, 380_000, true)
      }
      isUploading = false
      res.onSuccess { onBannerUrlChange(it.dataUri) }
        .onFailure { Toast.makeText(context, it.message ?: "Banner upload failed", Toast.LENGTH_SHORT).show() }
    }
  }

  val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    scope.launch {
      isUploading = true
      val res = CloudinaryUploader.uploadVideoFromUri(
        context = context,
        uri = uri,
        cloudNameOverride = cloudName,
        uploadPresetOverride = uploadPreset,
        enforceDuration = true
      )
      isUploading = false
      res.onSuccess {
        onVideoUrlChange(it.secureUrl)
        Toast.makeText(context, "Cloudinary video uploaded (${it.bytes / 1024} KB)", Toast.LENGTH_SHORT).show()
      }.onFailure { Toast.makeText(context, it.message ?: "Cloudinary upload failed", Toast.LENGTH_LONG).show() }
    }
  }

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("Cloudinary Entry Video (<=2MB, 2-6s MP4/WebM) & Banner", color = EnterpriseColors.Sky, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedTextField(value = cloudName, onValueChange = { cloudName = it }, label = { Text("Cloud Name") }, colors = enterpriseTextFieldColors(), singleLine = true, modifier = Modifier.weight(1f))
      OutlinedTextField(value = uploadPreset, onValueChange = { uploadPreset = it }, label = { Text("Unsigned Preset") }, colors = enterpriseTextFieldColors(), singleLine = true, modifier = Modifier.weight(1f))
    }
    OutlinedButton(
      onClick = {
        CloudinaryUploader.saveConfig(context, cloudName, uploadPreset)
        Toast.makeText(context, "Cloudinary credentials saved on device", Toast.LENGTH_SHORT).show()
      },
      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) { Text("Save Cloudinary Config", fontSize = 11.5.sp) }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Button(
        onClick = { bannerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        enabled = !isUploading,
        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
      ) { Text(if (entryBannerUrl.isNotBlank()) "Banner Attached" else "Upload Entry Banner", fontSize = 11.sp) }

      Button(
        onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
        enabled = !isUploading,
        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
      ) { Text(if (isUploading) "Uploading..." else if (entryEffectVideoUrl.isNotBlank()) "Video Attached" else "Upload MP4/WebM", fontSize = 11.sp) }
    }
  }
}

@Composable
fun AdminBadgeConfigStudioSection(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val badgeCfg by repository.managerAssets.observeAdminBadgeConfig().collectAsState(initial = AdminBadgeConfigEntity())
  var editor by remember(badgeCfg) { mutableStateOf(badgeCfg) }

  val iconPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    scope.launch {
      val res = withContext(Dispatchers.IO) {
        LivoImageProcessor.processTransparentAssetToBase64(context, uri, 160, 160, 200_000, true)
      }
      res.onSuccess { editor = editor.copy(badgeIconUrl = it.dataUri) }
        .onFailure { Toast.makeText(context, it.message ?: "Upload failed", Toast.LENGTH_SHORT).show() }
    }
  }

  Card(
    colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
    border = BorderStroke(0.9.dp, EnterpriseColors.GoldBorder),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Official Admin Badge Config", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
        AdminBadge(role = UserRole.ADMIN, badgeConfig = editor, size = 24.dp)
        AdminBadge(role = UserRole.OFFICIAL, badgeConfig = editor, size = 24.dp)
      }
      OutlinedTextField(
        value = editor.badgeName,
        onValueChange = { editor = editor.copy(badgeName = it) },
        label = { Text("Badge Display Name") },
        colors = enterpriseTextFieldColors(),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
      )
      AdminSwitchRow("Enable Admin Badges Globally", editor.isEnabled) { editor = editor.copy(isEnabled = it) }
      AdminSwitchRow("Show in Rooms", editor.showInRooms) { editor = editor.copy(showInRooms = it) }
      AdminSwitchRow("Show in Chat", editor.showInChat) { editor = editor.copy(showInChat = it) }
      AdminSwitchRow("Show on Profile", editor.showInProfile) { editor = editor.copy(showInProfile = it) }
      AdminSwitchRow("Show in Leaderboards", editor.showInLeaderboards) { editor = editor.copy(showInLeaderboards = it) }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = { iconPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
          modifier = Modifier.weight(1f).heightIn(min = 48.dp)
        ) { Text("Upload Icon PNG/GIF", fontSize = 11.sp) }
        Button(
          onClick = {
            scope.launch {
              val res = repository.managerAssets.saveAdminBadgeConfig(editor)
              Toast.makeText(context, res.getOrDefault("Saved"), Toast.LENGTH_SHORT).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("admin_badge_config_save_button")
        ) { Text("Save Badge Config", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
      }
    }
  }
}

@Composable
fun UserCosmeticAssignByLivoSection(
  repository: LivoRepository,
  livoIdInput: String,
  onLivoIdChange: (String) -> Unit,
  selectedType: String,
  selectedAssetId: String,
  durationDays: Int
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val supportedTypes = listOf("FRAME", "BUBBLE", "ENTRY_EFFECT", "PROFILE_CARD", "FLOATING_SCREEN", "BADGE")
  var assignType by remember(selectedType) { mutableStateOf(if (selectedType in supportedTypes) selectedType else "FRAME") }
  var assetIdText by remember(selectedAssetId) { mutableStateOf(selectedAssetId) }

  Card(
    colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
    border = BorderStroke(0.8.dp, EnterpriseColors.Sky.copy(alpha = 0.55f)),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("Assign / Remove Cosmetic by User Livo ID", color = EnterpriseColors.Sky, fontWeight = FontWeight.Bold, fontSize = 13.sp)
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(supportedTypes) { t ->
          FilterChip(selected = assignType == t, onClick = { assignType = t }, label = { Text(t, fontSize = 9.5.sp) })
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = livoIdInput,
          onValueChange = { onLivoIdChange(it.filter(Char::isDigit)) },
          label = { Text("Livo ID") },
          colors = enterpriseTextFieldColors(),
          singleLine = true,
          modifier = Modifier.weight(0.75f)
        )
        OutlinedTextField(
          value = assetIdText,
          onValueChange = { assetIdText = it },
          label = { Text("Asset ID") },
          colors = enterpriseTextFieldColors(),
          singleLine = true,
          modifier = Modifier.weight(1f)
        )
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Button(
          onClick = {
            val livoId = livoIdInput.toLongOrNull() ?: return@Button
            if (assetIdText.isBlank()) return@Button
            scope.launch {
              val res = repository.managerAssets.assignCosmeticToUserByLivoId(livoId, assignType, assetIdText.trim(), durationDays)
              Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.Sky, contentColor = Color.Black),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp)
        ) { Text("Assign to User", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }

        OutlinedButton(
          onClick = {
            val livoId = livoIdInput.toLongOrNull() ?: return@OutlinedButton
            if (assetIdText.isBlank()) return@OutlinedButton
            scope.launch {
              val res = repository.managerAssets.removeCosmeticFromUserByLivoId(livoId, assignType, assetIdText.trim())
              Toast.makeText(context, res.fold({ it }, { it.message ?: "Error" }), Toast.LENGTH_SHORT).show()
            }
          },
          modifier = Modifier.weight(0.9f).heightIn(min = 48.dp)
        ) { Text("Remove", fontSize = 11.5.sp, color = EnterpriseColors.Crimson) }
      }
    }
  }
}
