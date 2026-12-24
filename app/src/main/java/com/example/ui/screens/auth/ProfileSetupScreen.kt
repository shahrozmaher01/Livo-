package com.example.ui.screens.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.LivoCountries
import com.example.data.model.LivoCountry
import com.example.data.model.UserEntity
import com.example.data.remote.cloud.FirestoreAuthManager
import com.example.data.repository.LivoRepository
import com.example.ui.components.CountryPickerDialog
import com.example.ui.components.ImageCropDialog
import com.example.ui.components.LivoButton
import com.example.ui.components.LivoMediaImage
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.util.Locale

private tailrec fun Context.findSetupActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findSetupActivity()
  else -> null
}

@Composable
fun ProfileSetupScreen(
  user: UserEntity,
  repository: LivoRepository,
  onCompleted: () -> Unit = {}
) {
  val context = LocalContext.current
  val activity = remember(context) { context.findSetupActivity() }
  val coroutineScope = rememberCoroutineScope()
  val themeState = LocalLivoThemeState.current
  val onSurface = MaterialTheme.colorScheme.onSurface
  val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

  val fbUser = remember(user.id) { FirestoreAuthManager.currentFirebaseUserOrNull(context) }

  var fullName by remember(user.id) {
    mutableStateOf(
      user.nickname.takeIf { it.isNotBlank() && it != "LivoUser" && !it.startsWith("User ") }
        ?: fbUser?.displayName?.takeIf { it.isNotBlank() }
        ?: ""
    )
  }
  var selectedCountry by remember(user.id) {
    mutableStateOf<LivoCountry?>(
      LivoCountries.findByCodeOrName(user.countryCode.ifBlank { user.countryName })
    )
  }
  var uploadedAvatarUrl by remember(user.id) {
    mutableStateOf(
      user.avatarUrl.ifBlank { fbUser?.photoUrl?.toString().orEmpty() }
    )
  }
  var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
  var isUploadingAvatar by remember { mutableStateOf(false) }
  var isSaving by remember { mutableStateOf(false) }
  var showCountryPicker by remember { mutableStateOf(false) }
  var errorText by remember { mutableStateOf<String?>(null) }

  // Optional Phone Linking & OTP Verification (for Google/Email sign-ups)
  val defaultPhoneCountry = remember(user.id) {
    LivoCountries.findByCodeOrName(user.phoneCountryCode.ifBlank { user.countryCode })
      ?: LivoCountries.findByCodeOrName(Locale.getDefault().country)
      ?: LivoCountries.findByCodeOrName("PK")
      ?: LivoCountries.ALL.first()
  }
  var phoneCountry by remember(user.id) { mutableStateOf(defaultPhoneCountry) }
  var showPhoneCountryPicker by remember { mutableStateOf(false) }
  var optionalPhoneInput by remember { mutableStateOf("") }
  var phoneOtpCode by remember { mutableStateOf("") }
  var phoneOtpSent by remember { mutableStateOf(false) }
  var isPhoneBusy by remember { mutableStateOf(false) }
  var verifiedPhone by remember(user.id, user.phoneNumber) {
    mutableStateOf(user.phoneNumber.ifBlank { fbUser?.phoneNumber.orEmpty() })
  }

  // Optional Password Setup (hidden by default with eye toggles)
  var newPassword by remember { mutableStateOf("") }
  var confirmPassword by remember { mutableStateOf("") }
  var showNewPassword by remember { mutableStateOf(false) }
  var showConfirmPassword by remember { mutableStateOf(false) }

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
      .imePadding()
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
      text = "Required before entering MILO",
      color = onSurfaceVariant,
      fontSize = 13.sp
    )

    Spacer(modifier = Modifier.height(22.dp))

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

    Spacer(modifier = Modifier.height(14.dp))

    // 2. Full Name & Mandatory Country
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
          label = { Text("Display Name *") },
          leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("setup_full_name_input")
        )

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

    Spacer(modifier = Modifier.height(14.dp))

    // 3. Optional Phone Linking & Password Creation
    Card(
      shape = RoundedCornerShape(18.dp),
      colors = CardDefaults.cardColors(containerColor = themeState.cardColor),
      border = BorderStroke(0.8.dp, themeState.borderColor),
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(18.dp)
      ) {
        Text(
          text = "Phone & Password (Optional)",
          color = onSurface,
          fontWeight = FontWeight.Bold,
          fontSize = 14.sp
        )

        if (verifiedPhone.isNotBlank()) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = SpeakingGreen.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, SpeakingGreen.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
              Icon(Icons.Default.Check, contentDescription = null, tint = SpeakingGreen, modifier = Modifier.size(18.dp))
              Text("Verified Phone: $verifiedPhone", color = SpeakingGreen, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
          }
        } else {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = themeState.elevatedCardColor,
              border = BorderStroke(1.dp, themeState.borderColor),
              modifier = Modifier
                .heightIn(min = 56.dp)
                .clickable { showPhoneCountryPicker = true }
                .testTag("setup_phone_country_button")
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 10.dp)
              ) {
                Text(phoneCountry.flag, fontSize = 18.sp)
                Text(phoneCountry.dialCode, color = onSurface, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Icon(Icons.Default.ArrowDropDown, contentDescription = "Select dial code", tint = onSurfaceVariant, modifier = Modifier.size(16.dp))
              }
            }

            OutlinedTextField(
              value = optionalPhoneInput,
              onValueChange = { ch -> optionalPhoneInput = ch.filter { it.isDigit() }.take(15) },
              label = { Text("Phone Number (optional)") },
              leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("setup_phone_input")
            )
          }

          if (optionalPhoneInput.isNotBlank()) {
            if (phoneOtpSent) {
              OutlinedTextField(
                value = phoneOtpCode,
                onValueChange = { ch -> phoneOtpCode = ch.filter { it.isDigit() }.take(6) },
                label = { Text("6-Digit OTP") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("setup_phone_otp_input")
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              OutlinedButton(
                onClick = {
                  val e164 = LivoCountries.normalizeE164(phoneCountry.dialCode, optionalPhoneInput)
                  val host = activity
                  if (host == null) {
                    errorText = "Unable to start SMS verification."
                    return@OutlinedButton
                  }
                  coroutineScope.launch {
                    if (repository.multiAuth.isPhoneAlreadyRegistered(e164, user.id)) {
                      errorText = "This phone number is already registered to another account."
                      return@launch
                    }
                    isPhoneBusy = true
                    errorText = null
                    repository.multiAuth.startFirebasePhoneOtp(
                      activity = host,
                      phoneNumberE164 = e164,
                      linkMode = true,
                      onCodeSent = {
                        isPhoneBusy = false
                        phoneOtpSent = true
                        Toast.makeText(context, "OTP sent to $e164", Toast.LENGTH_SHORT).show()
                      },
                      onAutoVerified = {
                        isPhoneBusy = false
                        verifiedPhone = e164
                      },
                      onError = { err ->
                        isPhoneBusy = false
                        errorText = err
                      }
                    )
                  }
                },
                enabled = !isPhoneBusy,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
              ) {
                Text(if (phoneOtpSent) "Resend OTP" else "Send OTP", fontSize = 12.sp)
              }

              if (phoneOtpSent) {
                Button(
                  onClick = {
                    coroutineScope.launch {
                      isPhoneBusy = true
                      errorText = null
                      val res = repository.multiAuth.verifyAndLinkPhoneToCurrentAccount(
                        code = phoneOtpCode,
                        country = phoneCountry,
                        nationalPhone = optionalPhoneInput
                      )
                      isPhoneBusy = false
                      res.onSuccess { msg ->
                        verifiedPhone = LivoCountries.normalizeE164(phoneCountry.dialCode, optionalPhoneInput)
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                      }.onFailure { err ->
                        errorText = err.message
                      }
                    }
                  },
                  enabled = !isPhoneBusy,
                  colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                  Text("Verify Phone", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
              }
            }
          }
        }

        if (!repository.multiAuth.hasFirebasePasswordProvider()) {
          OutlinedTextField(
            value = newPassword,
            onValueChange = { newPassword = it },
            label = { Text("Create Password (optional, 8+ chars)") },
            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
            trailingIcon = {
              IconButton(
                onClick = { showNewPassword = !showNewPassword },
                modifier = Modifier.size(48.dp).testTag("setup_password_eye")
              ) {
                Icon(
                  imageVector = if (showNewPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                  contentDescription = if (showNewPassword) "Hide password" else "Show password"
                )
              }
            },
            visualTransformation = if (showNewPassword) VisualTransformation.None else PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("setup_password_input")
          )

          if (newPassword.isNotEmpty()) {
            OutlinedTextField(
              value = confirmPassword,
              onValueChange = { confirmPassword = it },
              label = { Text("Confirm Password") },
              leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
              trailingIcon = {
                IconButton(
                  onClick = { showConfirmPassword = !showConfirmPassword },
                  modifier = Modifier.size(48.dp).testTag("setup_confirm_password_eye")
                ) {
                  Icon(
                    imageVector = if (showConfirmPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = if (showConfirmPassword) "Hide password" else "Show password"
                  )
                }
              },
              visualTransformation = if (showConfirmPassword) VisualTransformation.None else PasswordVisualTransformation(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("setup_confirm_password_input")
            )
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
      enabled = !isUploadingAvatar && !isSaving && !isPhoneBusy,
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
          newPassword.isNotEmpty() && newPassword != confirmPassword -> {
            errorText = "Passwords do not match."
          }
          else -> {
            coroutineScope.launch {
              isSaving = true
              errorText = null
              if (uploadedAvatarUrl != user.avatarUrl && uploadedAvatarUrl.startsWith("https://")) {
                repository.updateUserProfile(
                  nickname = cleanName,
                  bio = user.bio,
                  avatarUrl = uploadedAvatarUrl,
                  countryCode = country.code,
                  countryName = country.name,
                  countryFlag = country.flag
                )
              }
              val res = repository.completeInitialProfileSetup(
                fullName = cleanName,
                country = country,
                avatarUri = null,
                phoneCountry = if (verifiedPhone.isNotBlank()) phoneCountry else null,
                verifiedPhoneE164 = verifiedPhone.ifBlank { null },
                initialPassword = newPassword.ifBlank { null }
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

  if (showPhoneCountryPicker) {
    CountryPickerDialog(
      selectedCountryCode = phoneCountry.code,
      showDialCode = true,
      onSelectCountry = { country ->
        phoneCountry = country
        showPhoneCountryPicker = false
      },
      onDismiss = { showPhoneCountryPicker = false }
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
