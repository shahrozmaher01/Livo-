package com.example.ui.screens.auth

import android.app.DatePickerDialog
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Female
import androidx.compose.material.icons.filled.Male
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.LivoCountries
import com.example.data.model.LivoCountry
import com.example.data.model.UserEntity
import com.example.data.remote.cloud.FirestoreAuthManager
import com.example.data.repository.LivoRepository
import com.example.ui.components.CountryPickerDialog
import com.example.ui.components.ImageCropDialog
import com.example.ui.components.LivoMediaImage
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

/**
 * Mandatory post-Google-Sign-In royal purple & gold onboarding screen matching
 * the official reference artwork: DP upload, Gender, Name, Birthday, mandatory
 * Country/Region, optional Invite code, and Continue button.
 */
@Composable
fun ProfileSetupScreen(
  user: UserEntity,
  repository: LivoRepository,
  onCompleted: () -> Unit = {}
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val fbUser = remember(user.id) { FirestoreAuthManager.currentFirebaseUserOrNull(context) }

  var uploadedAvatarUrl by remember(user.id) {
    mutableStateOf(
      user.avatarUrl.ifBlank { fbUser?.photoUrl?.toString().orEmpty() }
    )
  }
  var selectedGender by remember(user.id) {
    mutableStateOf(
      when (user.gender.lowercase(Locale.ROOT)) {
        "male" -> "male"
        "female" -> "female"
        else -> ""
      }
    )
  }
  var fullName by remember(user.id) {
    mutableStateOf(
      user.nickname.takeIf { it.isNotBlank() && it != "LivoUser" && !it.startsWith("User ") }
        ?: fbUser?.displayName?.takeIf { it.isNotBlank() }
        ?: ""
    )
  }
  var birthday by remember(user.id) {
    mutableStateOf(user.dateOfBirth.trim())
  }
  var selectedCountry by remember(user.id) {
    mutableStateOf<LivoCountry?>(
      if (user.countryName.isNotBlank() || user.countryCode.isNotBlank()) {
        LivoCountries.findByCodeOrName(user.countryCode.ifBlank { user.countryName })
      } else null
    )
  }
  var inviteCode by remember(user.id) { mutableStateOf("") }

  var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
  var isUploadingAvatar by remember { mutableStateOf(false) }
  var isSaving by remember { mutableStateOf(false) }
  var showCountryPicker by remember { mutableStateOf(false) }
  var errorText by remember { mutableStateOf<String?>(null) }

  val photoPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) pendingCropUri = uri
  }

  val openBirthdayPicker: () -> Unit = {
    val cal = Calendar.getInstance()
    if (birthday.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) {
      val parts = birthday.split("-")
      cal.set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt())
    } else {
      cal.add(Calendar.YEAR, -20)
    }
    val dialog = DatePickerDialog(
      context,
      { _, year, month, dayOfMonth ->
        birthday = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth)
      },
      cal.get(Calendar.YEAR),
      cal.get(Calendar.MONTH),
      cal.get(Calendar.DAY_OF_MONTH)
    )
    dialog.datePicker.maxDate = System.currentTimeMillis()
    dialog.show()
  }

  val canProceed = fullName.trim().length >= 2 && selectedCountry != null && !isUploadingAvatar && !isSaving

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xFF04000C))
  ) {
    // Exact matching neon royal purple cosmic background
    Image(
      painter = painterResource(id = R.drawable.bg_login_neon_purple),
      contentDescription = null,
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize()
    )

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier
        .fillMaxSize()
        .align(Alignment.TopCenter)
        .statusBarsPadding()
        .navigationBarsPadding()
        .imePadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 18.dp)
        .widthIn(max = 460.dp)
    ) {
      Spacer(modifier = Modifier.height(6.dp))

      // 1. Golden-Crowned Winged Profile Picture (DP)
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(width = 216.dp, height = 182.dp)
          .clickable(enabled = !isUploadingAvatar && !isSaving) {
            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
          }
          .testTag("setup_avatar_picker")
      ) {
        // User DP (or sleek grey silhouette placeholder) centered inside transparent crown wreath
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .offset(y = 11.dp)
            .size(116.dp)
            .clip(CircleShape)
            .background(Color(0xFF0E021D))
        ) {
          if (uploadedAvatarUrl.isNotBlank()) {
            LivoMediaImage(
              model = uploadedAvatarUrl,
              contentDescription = "Profile picture",
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize()
            )
          } else {
            Icon(
              imageVector = Icons.Default.Person,
              contentDescription = "Add profile photo",
              tint = Color(0xFF9CA3AF),
              modifier = Modifier.size(72.dp)
            )
          }
          if (isUploadingAvatar) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
            ) {
              CircularProgressIndicator(
                color = Color(0xFFFDE047),
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(28.dp)
              )
            }
          }
        }

        // Exact golden-crowned winged avatar wreath overlay
        Image(
          painter = painterResource(id = R.drawable.frame_royal_avatar_crown),
          contentDescription = null,
          contentScale = ContentScale.Fit,
          modifier = Modifier.fillMaxSize()
        )

        // Crisp clickable golden camera badge matching Image 2 bottom-right spot
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .offset(x = (-34).dp, y = (-20).dp)
            .size(48.dp)
            .clip(CircleShape)
            .clickable(enabled = !isUploadingAvatar && !isSaving) {
              photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            .testTag("setup_avatar_camera_button")
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(36.dp)
              .clip(CircleShape)
              .background(Color(0xFFF7C948))
              .border(1.5.dp, Color(0xFFFFF3C4), CircleShape)
          ) {
            Icon(
              imageVector = Icons.Default.PhotoCamera,
              contentDescription = "Upload photo",
              tint = Color(0xFF1A0E02),
              modifier = Modifier.size(19.dp)
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(2.dp))

      // 2. Male / Female Golden-Crowned Winged Gender Pills
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        RoyalGenderPill(
          label = "Male",
          isMale = true,
          selected = selectedGender == "male",
          onClick = { selectedGender = "male" },
          modifier = Modifier
            .weight(1f)
            .testTag("setup_gender_male")
        )
        RoyalGenderPill(
          label = "Female",
          isMale = false,
          selected = selectedGender == "female",
          onClick = { selectedGender = "female" },
          modifier = Modifier
            .weight(1f)
            .testTag("setup_gender_female")
        )
      }

      // 3. Name Winged Pill
      RoyalInputPillBox(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("setup_full_name_container")
      ) {
        BasicTextField(
          value = fullName,
          onValueChange = {
            fullName = it.take(40)
            if (errorText != null) errorText = null
          },
          singleLine = true,
          cursorBrush = SolidColor(Color(0xFFFDE047)),
          textStyle = TextStyle(
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center
          ),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 36.dp)
            .testTag("setup_full_name_input"),
          decorationBox = { innerTextField ->
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
              if (fullName.isEmpty()) {
                Text(
                  text = "Enter your name",
                  color = Color(0xFFD8B4FE).copy(alpha = 0.72f),
                  fontSize = 16.sp,
                  fontWeight = FontWeight.SemiBold,
                  textAlign = TextAlign.Center
                )
              }
              innerTextField()
            }
          }
        )
      }

      // 4. Birthday Winged Pill (opens Android DatePickerDialog)
      RoyalInputPillBox(
        modifier = Modifier
          .fillMaxWidth()
          .clickable(onClick = openBirthdayPicker)
          .testTag("setup_birthday_selector")
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 42.dp)
        ) {
          Icon(
            imageVector = Icons.Default.CalendarMonth,
            contentDescription = "Birthday",
            tint = Color(0xFFD1D5DB),
            modifier = Modifier.size(22.dp)
          )
          Text(
            text = birthday.ifBlank { "Birthday" },
            color = if (birthday.isNotBlank()) Color.White else Color(0xFFD1D5DB),
            fontSize = 16.sp,
            fontWeight = if (birthday.isNotBlank()) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).padding(end = 22.dp)
          )
        }
      }

      // 5. Country/Region Winged Pill — MANDATORY!
      RoyalInputPillBox(
        modifier = Modifier
          .fillMaxWidth()
          .clickable {
            showCountryPicker = true
            if (errorText != null) errorText = null
          }
          .testTag("setup_country_selector")
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 42.dp)
        ) {
          if (selectedCountry != null) {
            Text(selectedCountry!!.flag, fontSize = 20.sp)
          } else {
            Icon(
              imageVector = Icons.Default.Public,
              contentDescription = "Country or Region",
              tint = Color(0xFFD1D5DB),
              modifier = Modifier.size(22.dp)
            )
          }
          Text(
            text = selectedCountry?.name ?: "Country/Region *",
            color = if (selectedCountry != null) Color.White else Color(0xFFE9D5FF),
            fontSize = 16.sp,
            fontWeight = if (selectedCountry != null) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 22.dp)
          )
        }
      }

      // 6. Invite Code (optional) Winged Pill
      RoyalInputPillBox(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("setup_invite_code_container")
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 42.dp)
        ) {
          Icon(
            imageVector = Icons.Default.CardGiftcard,
            contentDescription = "Invite code",
            tint = Color(0xFFD1D5DB),
            modifier = Modifier.size(22.dp)
          )
          Spacer(modifier = Modifier.width(10.dp))
          BasicTextField(
            value = inviteCode,
            onValueChange = { inviteCode = it.trim().take(24) },
            singleLine = true,
            cursorBrush = SolidColor(Color(0xFFFDE047)),
            textStyle = TextStyle(
              color = Color.White,
              fontSize = 15.5.sp,
              fontWeight = FontWeight.SemiBold,
              textAlign = TextAlign.Center
            ),
            modifier = Modifier
              .weight(1f)
              .padding(end = 22.dp)
              .testTag("setup_invite_code_input"),
            decorationBox = { innerTextField ->
              Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                if (inviteCode.isEmpty()) {
                  Text(
                    text = "Invite code (optional)",
                    color = Color(0xFFD1D5DB),
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }
                innerTextField()
              }
            }
          )
        }
      }

      if (!errorText.isNullOrBlank()) {
        Text(
          text = errorText.orEmpty(),
          color = Color(0xFFFDA4AF),
          fontSize = 12.5.sp,
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
        )
      }

      Spacer(modifier = Modifier.height(6.dp))

      // 7. Golden-Crowned Winged Continue Button
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .fillMaxWidth()
          .height(94.dp)
          .alpha(if (canProceed || !isSaving) 1f else 0.7f)
          .clickable(enabled = !isUploadingAvatar && !isSaving) {
            val cleanName = fullName.trim()
            val country = selectedCountry
            when {
              cleanName.length < 2 -> {
                errorText = "Please enter your name (at least 2 characters)."
                Toast.makeText(context, "Please enter your name", Toast.LENGTH_SHORT).show()
              }
              country == null -> {
                errorText = "Country/Region is required before entering the app."
                Toast.makeText(context, "Please select your Country/Region first", Toast.LENGTH_SHORT).show()
              }
              else -> {
                coroutineScope.launch {
                  isSaving = true
                  errorText = null
                  val res = repository.completeInitialProfileSetup(
                    fullName = cleanName,
                    country = country,
                    avatarUri = null,
                    gender = selectedGender.ifBlank { "unspecified" },
                    dateOfBirth = birthday,
                    inviteCode = inviteCode,
                    allowEmptyAvatar = true
                  )
                  isSaving = false
                  res.onSuccess {
                    Toast.makeText(context, "Welcome to MILO!", Toast.LENGTH_SHORT).show()
                    onCompleted()
                  }.onFailure { err ->
                    errorText = err.message ?: "Failed to save profile. Please try again."
                  }
                }
              }
            }
          }
          .testTag("setup_save_button")
      ) {
        Image(
          painter = painterResource(id = R.drawable.btn_royal_continue_pill),
          contentDescription = null,
          contentScale = ContentScale.FillBounds,
          modifier = Modifier.fillMaxSize()
        )
        if (isSaving) {
          CircularProgressIndicator(
            color = Color(0xFF1A0E02),
            strokeWidth = 2.6.dp,
            modifier = Modifier
              .offset(y = 9.dp)
              .size(26.dp)
          )
        } else {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
              .fillMaxWidth()
              .offset(y = 9.dp)
              .padding(horizontal = 48.dp)
          ) {
            Text(
              text = "Continue",
              color = Color(0xFF140C02),
              fontSize = 20.sp,
              fontWeight = FontWeight.Black,
              textAlign = TextAlign.Center,
              modifier = Modifier.weight(1f)
            )
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
              contentDescription = null,
              tint = Color(0xFF140C02),
              modifier = Modifier.size(28.dp)
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(10.dp))
    }
  }

  if (showCountryPicker) {
    CountryPickerDialog(
      selectedCountryCode = selectedCountry?.code,
      onSelectCountry = { country ->
        selectedCountry = country
        showCountryPicker = false
        if (errorText != null) errorText = null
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
            Toast.makeText(context, "Profile photo saved", Toast.LENGTH_SHORT).show()
          }.onFailure { err ->
            errorText = err.message ?: "Image upload failed. Please try again."
          }
        }
      }
    )
  }
}

@Composable
private fun RoyalGenderPill(
  label: String,
  isMale: Boolean,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .height(78.dp)
      .alpha(if (selected) 1f else 0.72f)
      .clickable(onClick = onClick)
  ) {
    Image(
      painter = painterResource(
        id = if (isMale) R.drawable.btn_royal_gender_pill else R.drawable.btn_royal_gender_right
      ),
      contentDescription = null,
      contentScale = ContentScale.FillBounds,
      modifier = Modifier.fillMaxSize()
    )
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
      modifier = Modifier
        .offset(y = 8.dp)
        .padding(horizontal = 24.dp)
    ) {
      Icon(
        imageVector = if (isMale) Icons.Default.Male else Icons.Default.Female,
        contentDescription = label,
        tint = if (selected) Color(0xFFFDE047) else Color(0xFFE5E7EB),
        modifier = Modifier.size(24.dp)
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = label,
        color = if (selected) Color(0xFFFDE047) else Color.White,
        fontSize = 15.5.sp,
        fontWeight = FontWeight.ExtraBold
      )
    }
  }
}

@Composable
private fun RoyalInputPillBox(
  modifier: Modifier = Modifier,
  content: @Composable BoxScope.() -> Unit
) {
  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier.height(70.dp)
  ) {
    Image(
      painter = painterResource(id = R.drawable.bg_royal_input_pill),
      contentDescription = null,
      contentScale = ContentScale.FillBounds,
      modifier = Modifier.fillMaxSize()
    )
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .fillMaxSize()
        .padding(bottom = 8.dp),
      content = content
    )
  }
}
