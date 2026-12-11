package com.example.ui.screens.auth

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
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
import com.example.data.model.LivoCountries
import com.example.data.model.LivoCountry
import com.example.data.model.UserEntity
import com.example.data.repository.LivoRepository
import com.example.ui.components.CountryPickerDialog
import com.example.ui.components.ImageCropDialog
import com.example.ui.components.LivoButton
import com.example.ui.components.LivoMediaImage
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun ProfileSetupScreen(
  user: UserEntity,
  repository: LivoRepository,
  onCompleted: () -> Unit = {}
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val themeState = LocalLivoThemeState.current
  val onSurface = MaterialTheme.colorScheme.onSurface
  val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

  var fullName by remember(user.id) {
    mutableStateOf(
      user.nickname.takeIf { it.isNotBlank() && it != "LivoUser" && !it.startsWith("User ") } ?: ""
    )
  }
  var selectedCountry by remember(user.id) {
    mutableStateOf<LivoCountry?>(
      LivoCountries.findByCodeOrName(user.countryCode.ifBlank { user.countryName })
    )
  }
  var uploadedAvatarUrl by remember(user.id) { mutableStateOf(user.avatarUrl) }
  var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
  var isUploadingAvatar by remember { mutableStateOf(false) }
  var isSaving by remember { mutableStateOf(false) }
  var showCountryPicker by remember { mutableStateOf(false) }
  var errorText by remember { mutableStateOf<String?>(null) }

  val photoPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      pendingCropUri = uri
    }
  }

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier
      .fillMaxSize()
      .background(themeState.screenContainerColor)
      .statusBarsPadding()
      .navigationBarsPadding()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 24.dp, vertical = 28.dp)
      .widthIn(max = 520.dp)
  ) {
    Text(
      text = "Complete Your Profile",
      color = onSurface,
      fontSize = 24.sp,
      fontWeight = FontWeight.ExtraBold
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = "Required before entering Livo",
      color = onSurfaceVariant,
      fontSize = 13.sp
    )

    Spacer(modifier = Modifier.height(24.dp))

    // 1. Profile Picture (DP)
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(116.dp)
        .clip(CircleShape)
        .background(themeState.elevatedCardColor)
        .border(2.dp, if (uploadedAvatarUrl.isNotBlank()) SpeakingGreen else LivoViolet, CircleShape)
        .clickable(enabled = !isUploadingAvatar && !isSaving) {
          photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        .testTag("setup_avatar_picker")
    ) {
      if (uploadedAvatarUrl.isNotBlank()) {
        LivoMediaImage(
          model = uploadedAvatarUrl,
          contentDescription = "Profile picture",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize()
        )
      } else {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(
            imageVector = Icons.Default.AddAPhoto,
            contentDescription = "Select profile picture",
            tint = LivoVioletLight,
            modifier = Modifier.size(30.dp)
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text("Add Photo", color = LivoVioletLight, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
      }
      if (isUploadingAvatar) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
        ) {
          CircularProgressIndicator(color = Color.White, modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
        }
      }
    }

    Spacer(modifier = Modifier.height(8.dp))
    TextButton(
      onClick = {
        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
      },
      enabled = !isUploadingAvatar && !isSaving
    ) {
      Text(
        text = if (uploadedAvatarUrl.isBlank()) "Select & Crop Profile Picture *" else "Change Profile Picture",
        color = LivoCyan,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp
      )
    }

    Spacer(modifier = Modifier.height(16.dp))

    // 2. Full Name
    Card(
      shape = RoundedCornerShape(18.dp),
      colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
      border = BorderStroke(0.8.dp, themeState.borderColor),
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.padding(18.dp)
      ) {
        OutlinedTextField(
          value = fullName,
          onValueChange = { fullName = it.take(40) },
          label = { Text("Full Name *") },
          leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("setup_full_name_input")
        )

        // 3. Mandatory Country Picker
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = themeState.elevatedCardColor,
          border = BorderStroke(1.dp, if (selectedCountry != null) LivoViolet.copy(alpha = 0.6f) else themeState.borderColor),
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable { showCountryPicker = true }
            .testTag("setup_country_selector")
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              if (selectedCountry != null) {
                Text(selectedCountry!!.flag, fontSize = 22.sp)
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                  Text(selectedCountry!!.name, color = onSurface, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                  Text("Country (${selectedCountry!!.code})", color = onSurfaceVariant, fontSize = 11.sp)
                }
              } else {
                Icon(Icons.Default.Public, contentDescription = null, tint = LivoVioletLight)
                Spacer(modifier = Modifier.width(10.dp))
                Text("Select Your Country *", color = onSurfaceVariant, fontSize = 14.sp)
              }
            }
            if (selectedCountry != null) {
              Icon(Icons.Default.Check, contentDescription = "Selected", tint = SpeakingGreen)
            }
          }
        }
      }
    }

    if (!errorText.isNullOrBlank()) {
      Spacer(modifier = Modifier.height(12.dp))
      Text(
        text = errorText.orEmpty(),
        color = LivoRose,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold
      )
    }

    Spacer(modifier = Modifier.height(22.dp))

    LivoButton(
      text = "Save & Continue",
      isLoading = isSaving,
      enabled = !isUploadingAvatar && !isSaving,
      onClick = {
        val cleanName = fullName.trim()
        val country = selectedCountry
        val dpUrl = uploadedAvatarUrl.trim()
        when {
          cleanName.isBlank() -> {
            errorText = "Full Name is required."
          }
          country == null -> {
            errorText = "Country selection is mandatory."
          }
          dpUrl.isBlank() -> {
            errorText = "Profile Picture (DP) is required."
          }
          else -> {
            coroutineScope.launch {
              isSaving = true
              errorText = null
              val res = repository.completeInitialProfileSetup(
                fullName = cleanName,
                country = country,
                avatarUri = null
              )
              isSaving = false
              res.onSuccess {
                Toast.makeText(context, "Profile saved!", Toast.LENGTH_SHORT).show()
                onCompleted()
              }.onFailure { err ->
                errorText = err.message ?: "Failed to save profile."
              }
            }
          }
        }
      },
      modifier = Modifier.testTag("setup_save_button")
    )
  }

  if (showCountryPicker) {
    CountryPickerDialog(
      selectedCountryCode = selectedCountry?.code,
      onSelectCountry = { country ->
        selectedCountry = country
        showCountryPicker = false
      },
      onDismiss = { showCountryPicker = false }
    )
  }

  pendingCropUri?.let { uri ->
    ImageCropDialog(
      sourceUri = uri,
      onDismiss = { pendingCropUri = null },
      onCropped = { croppedUri ->
        pendingCropUri = null
        coroutineScope.launch {
          isUploadingAvatar = true
          errorText = null
          val res = repository.uploadAndSaveProfileAvatar(croppedUri)
          isUploadingAvatar = false
          res.onSuccess { downloadUrl ->
            uploadedAvatarUrl = downloadUrl
            Toast.makeText(context, "Profile photo uploaded", Toast.LENGTH_SHORT).show()
          }.onFailure { err ->
            errorText = err.message ?: "Image upload failed. Please try again."
          }
        }
      }
    )
  }
}
