package com.example.ui.screens.room

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.*
import com.example.ui.components.LivoMediaImage
import com.example.ui.theme.*

@Composable
fun RoomThemeBackground(
  room: RoomEntity?,
  modifier: Modifier = Modifier
) {
  val theme = RoomThemePreset.fromId(room?.themeId)
  val effect = runCatching {
    RoomBackgroundEffect.valueOf(room?.wallpaperEffect ?: "STARFIELD")
  }.getOrDefault(RoomBackgroundEffect.STARFIELD)

  val baseColors = listOf(
    Color(theme.bgStartArgb),
    Color(theme.bgMidArgb),
    Color(theme.bgEndArgb)
  )

  Box(modifier = modifier.fillMaxSize()) {
    // 1. Custom wallpaper whenever set, or Space/Galaxy/theme default artwork
    val customBg = room?.backgroundUrl.orEmpty().ifBlank { room?.coverBase64.orEmpty() }
    if (customBg.isNotBlank()) {
      LivoMediaImage(
        model = customBg,
        contentDescription = "Custom Room Wallpaper",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )
    } else if (theme == RoomThemePreset.SPACE) {
      Image(
        painter = painterResource(id = R.drawable.bg_room_cyber_lounge),
        contentDescription = "Space Room Wallpaper",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )
    } else if (theme == RoomThemePreset.GALAXY) {
      Image(
        painter = painterResource(id = R.drawable.bg_profile_celestial),
        contentDescription = "Galaxy Room Wallpaper",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )
    } else {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Brush.verticalGradient(baseColors))
      )
    }

    // 2. Contrast & Theme Scrim (subtle when custom wallpaper is active so artwork shows clearly)
    val startAlpha = if (customBg.isNotBlank()) 0.18f else 0.78f
    val midAlpha = if (customBg.isNotBlank()) 0.12f else 0.62f
    val endAlpha = if (customBg.isNotBlank()) 0.28f else 0.92f
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            listOf(
              Color(theme.bgStartArgb).copy(alpha = startAlpha),
              Color(theme.bgMidArgb).copy(alpha = midAlpha),
              Color(theme.bgEndArgb).copy(alpha = endAlpha)
            )
          )
        )
    )

    // 3. Optional animated ambient background effect
    if (effect != RoomBackgroundEffect.NONE) {
      RoomAmbientEffectLayer(
        effect = effect,
        accentColor = Color(theme.accentArgb)
      )
    }
  }
}

@Composable
private fun RoomAmbientEffectLayer(
  effect: RoomBackgroundEffect,
  accentColor: Color
) {
  val transition = rememberInfiniteTransition(label = "room_ambient")
  val phase by transition.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 4800, easing = LinearEasing),
      repeatMode = RepeatMode.Reverse
    ),
    label = "ambient_phase"
  )

  Canvas(modifier = Modifier.fillMaxSize()) {
    val w = size.width
    val h = size.height
    when (effect) {
      RoomBackgroundEffect.STARFIELD -> {
        val starCoords = listOf(
          0.12f to 0.14f, 0.28f to 0.08f, 0.48f to 0.22f, 0.74f to 0.11f, 0.89f to 0.26f,
          0.16f to 0.39f, 0.61f to 0.44f, 0.82f to 0.56f, 0.34f to 0.63f, 0.08f to 0.78f
        )
        starCoords.forEachIndexed { idx, (rx, ry) ->
          val alpha = if (idx % 2 == 0) 0.25f + phase * 0.45f else 0.7f - phase * 0.4f
          drawCircle(
            color = Color.White.copy(alpha = alpha.coerceIn(0.15f, 0.8f)),
            radius = if (idx % 3 == 0) 3.5f else 2f,
            center = Offset(w * rx, h * ry)
          )
        }
      }
      RoomBackgroundEffect.NEBULA -> {
        drawCircle(
          color = accentColor.copy(alpha = 0.12f + phase * 0.06f),
          radius = w * 0.42f,
          center = Offset(w * 0.2f, h * 0.25f)
        )
        drawCircle(
          color = LivoCyan.copy(alpha = 0.08f + (1f - phase) * 0.05f),
          radius = w * 0.35f,
          center = Offset(w * 0.85f, h * 0.45f)
        )
      }
      RoomBackgroundEffect.AURORA -> {
        drawRect(
          brush = Brush.horizontalGradient(
            listOf(
              Color.Transparent,
              accentColor.copy(alpha = 0.12f + phase * 0.08f),
              LivoCyan.copy(alpha = 0.08f),
              Color.Transparent
            )
          )
        )
      }
      RoomBackgroundEffect.NONE -> Unit
    }
  }
}

@Composable
fun RoomEntryGateScreen(
  roomTitle: String,
  roomNumber: Long,
  entryResult: RoomEntryCheckResult,
  onVerifyPassword: (String) -> Unit,
  onRequestApproval: (String) -> Unit,
  onSubmitAppeal: (String) -> Unit,
  onBack: () -> Unit
) {
  var passwordInput by remember { mutableStateOf("") }
  var requestMessage by remember { mutableStateOf("") }
  var appealText by remember { mutableStateOf("") }

  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(listOf(Color(0xFF060714), Color(0xFF12102C), Color(0xFF05060F)))
      )
      .statusBarsPadding()
      .padding(24.dp)
  ) {
    IconButton(
      onClick = onBack,
      modifier = Modifier
        .align(Alignment.TopStart)
        .size(48.dp)
    ) {
      Icon(
        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
        contentDescription = "Back",
        tint = Color.White
      )
    }

    Card(
      shape = RoundedCornerShape(22.dp),
      colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated),
      border = BorderStroke(1.dp, LivoViolet.copy(alpha = 0.5f)),
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 460.dp)
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(24.dp)
      ) {
        Icon(
          imageVector = if (entryResult.isRestricted) Icons.Default.Shield else Icons.Default.Lock,
          contentDescription = null,
          tint = if (entryResult.isRestricted) LivoRose else LivoGold,
          modifier = Modifier.size(42.dp)
        )
        Text(
          text = roomTitle.ifBlank { "Room #$roomNumber" },
          color = Color.White,
          fontWeight = FontWeight.Bold,
          fontSize = 18.sp,
          textAlign = TextAlign.Center
        )
        Text(
          text = "ID: $roomNumber • ${entryResult.accessType.displayName}",
          color = LivoCyanLight,
          fontSize = 12.sp
        )
        Text(
          text = entryResult.reason,
          color = TextSecondary,
          fontSize = 13.sp,
          textAlign = TextAlign.Center
        )

        if (entryResult.requiresPassword) {
          OutlinedTextField(
            value = passwordInput,
            onValueChange = { passwordInput = it },
            label = { Text("Room Password") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("room_password_input")
          )
          Button(
            onClick = { onVerifyPassword(passwordInput) },
            enabled = passwordInput.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("room_password_submit")
          ) {
            Text("Unlock & Enter", fontWeight = FontWeight.Bold)
          }
        } else if (entryResult.requiresApproval) {
          if (entryResult.hasPendingApproval) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = LivoGold.copy(alpha = 0.16f)
            ) {
              Text(
                text = "Your entry request is pending host approval.",
                color = LivoGoldLight,
                fontSize = 12.sp,
                modifier = Modifier.padding(12.dp)
              )
            }
          } else {
            OutlinedTextField(
              value = requestMessage,
              onValueChange = { requestMessage = it },
              label = { Text("Introduction message (optional)") },
              maxLines = 2,
              modifier = Modifier.fillMaxWidth()
            )
            Button(
              onClick = { onRequestApproval(requestMessage) },
              colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("room_request_entry_button")
            ) {
              Text("Request Entry Approval", fontWeight = FontWeight.Bold)
            }
          }
        } else if (entryResult.isRestricted) {
          OutlinedTextField(
            value = appealText,
            onValueChange = { appealText = it },
            label = { Text("Submit appeal to room owner/admins") },
            maxLines = 3,
            modifier = Modifier.fillMaxWidth()
          )
          Button(
            onClick = { onSubmitAppeal(appealText) },
            enabled = appealText.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = LivoCyan),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
          ) {
            Text("Submit Appeal", color = Color.Black, fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}
