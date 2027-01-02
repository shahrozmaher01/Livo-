package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import coil.compose.AsyncImage
import com.example.R
import com.example.data.media.LivoImageProcessor
import com.example.data.model.*
import com.example.data.remote.cloud.LivoCloudMediaManager
import com.example.data.repository.LivoRepository
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LivoMediaImage(
  model: String?,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  contentScale: ContentScale = ContentScale.Crop,
  alpha: Float = 1f,
  placeholderIcon: ImageVector? = null
) {
  val context = LocalContext.current
  val source = model?.trim().orEmpty()
  val isBase64 = remember(source) { LivoImageProcessor.isBase64ImageSource(source) }

  if (source.isBlank()) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = modifier.background(DarkSurfaceElevated)
    ) {
      if (placeholderIcon != null) {
        Icon(
          imageVector = placeholderIcon,
          contentDescription = contentDescription,
          tint = Color.White.copy(alpha = 0.7f),
          modifier = Modifier.fillMaxSize(0.5f)
        )
      }
    }
    return
  }

  if (isBase64) {
    val isBase64Animated = remember(source) {
      source.startsWith("data:image/gif", ignoreCase = true) ||
        source.startsWith("data:image/webp", ignoreCase = true)
    }
    if (isBase64Animated && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
      val animatedDrawable by produceState<android.graphics.drawable.Drawable?>(initialValue = null, key1 = source) {
        value = withContext(Dispatchers.IO) {
          runCatching {
            val comma = source.indexOf(',')
            val raw = if (comma > 0) android.util.Base64.decode(source.substring(comma + 1), android.util.Base64.DEFAULT) else ByteArray(0)
            if (raw.isEmpty()) null
            else android.graphics.ImageDecoder.decodeDrawable(android.graphics.ImageDecoder.createSource(java.nio.ByteBuffer.wrap(raw)))
          }.getOrNull()
        }
      }
      val drw = animatedDrawable
      if (drw != null) {
        androidx.compose.ui.viewinterop.AndroidView(
          factory = { ctx ->
            android.widget.ImageView(ctx).apply {
              setBackgroundColor(android.graphics.Color.TRANSPARENT)
              scaleType = if (contentScale == ContentScale.Fit) {
                android.widget.ImageView.ScaleType.FIT_CENTER
              } else {
                android.widget.ImageView.ScaleType.CENTER_CROP
              }
            }
          },
          update = { iv ->
            iv.setImageDrawable(drw)
            (drw as? android.graphics.drawable.Animatable)?.start()
          },
          modifier = modifier
        )
        return
      }
    }

    val cached = remember(source) { LivoImageProcessor.peekCachedBase64Bitmap(source) }
    val bitmap by produceState<Bitmap?>(initialValue = cached, key1 = source) {
      if (value == null) {
        value = withContext(Dispatchers.Default) {
          LivoImageProcessor.decodeBase64Bitmap(source)
        }
      }
    }
    val imgBitmap = bitmap
    if (imgBitmap != null) {
      Image(
        bitmap = imgBitmap.asImageBitmap(),
        contentDescription = contentDescription,
        contentScale = contentScale,
        alpha = alpha,
        modifier = modifier
      )
    } else {
      Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.background(DarkSurfaceElevated)
      ) {
        if (placeholderIcon != null) {
          Icon(
            imageVector = placeholderIcon,
            contentDescription = contentDescription,
            tint = Color.White.copy(alpha = 0.6f),
            modifier = Modifier.fillMaxSize(0.5f)
          )
        }
      }
    }
  } else {
    val isLocalAssetAnim = remember(source) {
      (source.startsWith("asset://", ignoreCase = true) || source.startsWith("file:///android_asset/", ignoreCase = true)) &&
        (source.endsWith(".webp", ignoreCase = true) || source.endsWith(".gif", ignoreCase = true))
    }
    if (isLocalAssetAnim && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
      val assetDrw by produceState<android.graphics.drawable.Drawable?>(initialValue = null, key1 = source) {
        value = withContext(Dispatchers.IO) {
          runCatching {
            val path = source.removePrefix("asset://").removePrefix("file:///android_asset/")
            android.graphics.ImageDecoder.decodeDrawable(android.graphics.ImageDecoder.createSource(context.assets, path))
          }.getOrNull()
        }
      }
      val drw = assetDrw
      if (drw != null) {
        androidx.compose.ui.viewinterop.AndroidView(
          factory = { ctx ->
            android.widget.ImageView(ctx).apply {
              setBackgroundColor(android.graphics.Color.TRANSPARENT)
              scaleType = if (contentScale == ContentScale.Fit) {
                android.widget.ImageView.ScaleType.FIT_CENTER
              } else {
                android.widget.ImageView.ScaleType.CENTER_CROP
              }
            }
          },
          update = { iv ->
            iv.setImageDrawable(drw)
            (drw as? android.graphics.drawable.Animatable)?.start()
          },
          modifier = modifier
        )
        return
      }
    }

    val isLivoMedia = remember(source) { source.startsWith("livo-media://", ignoreCase = true) }
    val cachedLocalFile = remember(source, context) {
      if (isLivoMedia) {
        val assetId = source.removePrefix("livo-media://").trim()
        val mediaCacheDir = java.io.File(context.cacheDir, "livo_media")
        listOf("gif", "webp", "png", "jpg", "mp4")
          .map { ext -> java.io.File(mediaCacheDir, "$assetId.$ext") }
          .firstOrNull { it.exists() && it.length() > 0L }
      } else null
    }
    val downloadedFile by produceState<java.io.File?>(initialValue = cachedLocalFile, key1 = source) {
      if (value == null && isLivoMedia) {
        value = LivoCloudMediaManager.resolveCachedOrDownloadMediaFile(context, source)
      }
    }

    val activeFile = downloadedFile ?: cachedLocalFile
    val isAnimatedFile = remember(activeFile) {
      val n = activeFile?.name?.lowercase().orEmpty()
      n.endsWith(".gif") || n.endsWith(".webp")
    }
    if (activeFile != null && isAnimatedFile && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
      val animDrawable by produceState<android.graphics.drawable.Drawable?>(initialValue = null, key1 = activeFile) {
        value = withContext(Dispatchers.IO) {
          runCatching {
            android.graphics.ImageDecoder.decodeDrawable(android.graphics.ImageDecoder.createSource(activeFile))
          }.getOrNull()
        }
      }
      val drw = animDrawable
      if (drw != null) {
        androidx.compose.ui.viewinterop.AndroidView(
          factory = { ctx ->
            android.widget.ImageView(ctx).apply {
              setBackgroundColor(android.graphics.Color.TRANSPARENT)
              scaleType = if (contentScale == ContentScale.Fit) {
                android.widget.ImageView.ScaleType.FIT_CENTER
              } else {
                android.widget.ImageView.ScaleType.CENTER_CROP
              }
            }
          },
          update = { iv ->
            iv.setImageDrawable(drw)
            (drw as? android.graphics.drawable.Animatable)?.start()
          },
          modifier = modifier
        )
        return
      }
    }

    val resolvedModel: Any = activeFile ?: source
    AsyncImage(
      model = resolvedModel,
      contentDescription = contentDescription,
      contentScale = contentScale,
      alpha = alpha,
      modifier = modifier
    )
  }
}

enum class MiloLogoVariant {
  FULL,
  MASCOT,
  COMPACT,
  MONOCHROME
}

@Composable
fun LivoBrandLogo(
  modifier: Modifier = Modifier,
  size: Dp = 48.dp,
  showGlow: Boolean = true,
  shape: Shape = RoundedCornerShape(size * 0.22f),
  contentScale: ContentScale = ContentScale.Fit,
  variant: MiloLogoVariant = if (size <= 36.dp) MiloLogoVariant.COMPACT else MiloLogoVariant.FULL,
  onClick: (() -> Unit)? = null
) {
  val logoRes = when (variant) {
    MiloLogoVariant.FULL -> R.drawable.ic_milo_logo_full
    MiloLogoVariant.MASCOT -> R.drawable.ic_milo_mascot
    MiloLogoVariant.COMPACT -> R.drawable.ic_milo_logo_compact
    MiloLogoVariant.MONOCHROME -> R.drawable.ic_milo_logo_mono
  }
  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .size(size)
      .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
  ) {
    if (showGlow) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .scale(1.16f)
          .clip(shape)
          .background(
            Brush.radialGradient(
              listOf(
                Color(0xFFA855F7).copy(alpha = 0.44f),
                Color(0xFF4C1D95).copy(alpha = 0.28f),
                Color(0xFFF5C451).copy(alpha = 0.08f),
                Color.Transparent
              )
            )
          )
      )
    }
    Image(
      painter = painterResource(id = logoRes),
      contentDescription = "MILO Brand Logo",
      contentScale = contentScale,
      modifier = Modifier
        .fillMaxSize()
        .clip(shape)
    )
  }
}

@Composable
fun LivoBrandHeader(
  modifier: Modifier = Modifier,
  logoSize: Dp = 38.dp,
  title: String = "MILO",
  subtitle: String? = "Live Audio Social",
  onClick: (() -> Unit)? = null
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
  ) {
    LivoBrandLogo(size = logoSize, showGlow = true)
    Spacer(modifier = Modifier.width(10.dp))
    Column {
      Text(
        text = title,
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 17.sp,
        letterSpacing = 0.8.sp
      )
      if (subtitle != null) {
        Text(
          text = subtitle,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontSize = 11.sp
        )
      }
    }
  }
}

@Composable
fun AvatarWithFrame(
  avatarUrl: String,
  frameId: String? = null,
  size: Dp = 56.dp,
  frameScale: Float = AVATAR_FRAME_SCALE_FACTOR,
  isSpeaking: Boolean = false,
  speakingLevel: Float = 0f,
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null
) {
  val infiniteTransition = rememberInfiniteTransition(label = "pulse")
  val pulseScale by infiniteTransition.animateFloat(
    initialValue = 1f,
    targetValue = if (isSpeaking) 1.15f else 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(400, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse
    ),
    label = "scale"
  )

  val isVipFrame = frameId?.startsWith("vip_frame_") == true || frameId?.startsWith("vip_avatar_frame_") == true
  val vipLevelFromFrame = frameId
    ?.removePrefix("vip_avatar_frame_")
    ?.removePrefix("vip_frame_")
    ?.substringBefore("_")
    ?.toIntOrNull()
    ?.coerceIn(1, 7) ?: 0
  val frameBorderColor = when (frameId) {
    "frame_super_admin" -> Brush.sweepGradient(listOf(Color(0xFFEF4444), Color(0xFFF59E0B), Color(0xFFEC4899), Color(0xFFEF4444)))
    "frame_royal_crystal" -> Brush.sweepGradient(listOf(LivoViolet, LivoRose, LivoCyan, LivoViolet))
    "frame_neon_cyber" -> Brush.sweepGradient(listOf(LivoCyan, Color(0xFF3B82F6), LivoCyan))
    "frame_vip_gold" -> Brush.sweepGradient(listOf(LivoGold, LivoGoldLight, LivoGold))
    else -> null
  }
  val hasAnyFrame = (isVipFrame && vipLevelFromFrame in 1..7) || frameBorderColor != null
  val outerFrameSize = if (hasAnyFrame) size * frameScale else size

  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .size(size)
      .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
  ) {
    // Speaking wave ring
    if (isSpeaking) {
      Box(
        modifier = Modifier
          .size(size)
          .scale(pulseScale)
          .clip(CircleShape)
          .border(2.5.dp, SpeakingGreen, CircleShape)
      )
    }

    // Avatar image (circular, center always transparent/open for avatar)
    if (avatarUrl.isNotBlank()) {
      LivoMediaImage(
        model = avatarUrl,
        contentDescription = "User Avatar",
        contentScale = ContentScale.Crop,
        placeholderIcon = Icons.Default.Person,
        modifier = Modifier
          .size(size)
          .clip(CircleShape)
          .background(DarkSurfaceElevated)
      )
    } else {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(size)
          .clip(CircleShape)
          .background(Brush.linearGradient(listOf(LivoViolet.copy(alpha = 0.65f), LivoCyan.copy(alpha = 0.55f))))
      ) {
        Icon(
          imageVector = Icons.Default.Person,
          contentDescription = "User Avatar",
          tint = Color.White.copy(alpha = 0.9f),
          modifier = Modifier.size(size * 0.56f)
        )
      }
    }

    // Render EXACT bundled VIP Avatar Frame drawable for vip_frame_1..7 sized precisely to its inner DP cutout!
    if (isVipFrame && vipLevelFromFrame in 1..7) {
      val vipMedia = com.example.ui.screens.vip.vipTierMediaFor(vipLevelFromFrame)
      val exactVipFrameScale = when (vipLevelFromFrame) {
        1 -> 1.84f
        2 -> 1.80f
        3 -> 1.96f
        4 -> 2.00f
        5 -> 1.73f
        6 -> 1.75f
        7 -> 1.84f
        else -> 1.84f
      }
      androidx.compose.foundation.Image(
        painter = androidx.compose.ui.res.painterResource(id = vipMedia.avatarFrameRes),
        contentDescription = "VIP $vipLevelFromFrame Avatar Frame",
        contentScale = ContentScale.Fit,
        modifier = Modifier
          .requiredSize(size * exactVipFrameScale)
          .testTag("vip_avatar_frame_drawable_$vipLevelFromFrame")
      )
    } else if (frameBorderColor != null) {
      Box(
        modifier = Modifier
          .requiredSize(outerFrameSize)
          .clip(CircleShape)
          .border(width = 2.5.dp, brush = frameBorderColor, shape = CircleShape)
      )
      Box(
        modifier = Modifier
          .size(size + 4.dp)
          .clip(CircleShape)
          .border(1.5.dp, frameBorderColor, CircleShape)
      )
    }
  }
}

@Composable
fun LevelBadge(level: Int, modifier: Modifier = Modifier) {
  val gradient = when {
    level >= 20 -> Brush.horizontalGradient(listOf(Color(0xFFDC2626), Color(0xFFF59E0B)))
    level >= 10 -> Brush.horizontalGradient(listOf(LivoViolet, LivoRose))
    level >= 5 -> Brush.horizontalGradient(listOf(LivoCyan, Color(0xFF3B82F6)))
    else -> Brush.horizontalGradient(listOf(Color(0xFF475569), Color(0xFF64748B)))
  }

  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .clip(RoundedCornerShape(12.dp))
      .background(gradient)
      .padding(horizontal = 6.dp, vertical = 2.dp)
  ) {
    Text(
      text = "Lv.$level",
      color = Color.White,
      fontSize = 10.sp,
      fontWeight = FontWeight.Bold
    )
  }
}

@Composable
fun RoleBadge(role: UserRole, modifier: Modifier = Modifier) {
  if (role == UserRole.USER) return

  val (bgColor, textColor) = when (role) {
    UserRole.SUPER_ADMIN, UserRole.OFFICIAL -> Color(0xFFEF4444) to Color.White
    UserRole.ADMIN, UserRole.ADMIN_LEADER -> Color(0xFFF59E0B) to Color.Black
    UserRole.MANAGER -> LivoViolet to Color.White
    UserRole.HOST -> LivoCyan to Color.Black
    UserRole.AGENCY, UserRole.AGENCY_LEADER -> LivoRose to Color.White
    else -> DarkSurfaceBorder to TextPrimary
  }

  Surface(
    shape = RoundedCornerShape(6.dp),
    color = bgColor,
    modifier = modifier
  ) {
    Text(
      text = role.displayName,
      color = textColor,
      fontSize = 9.sp,
      fontWeight = FontWeight.ExtraBold,
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
    )
  }
}

@Composable
fun CoinPill(
  balance: Long,
  onClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  val themeState = LocalLivoThemeState.current
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = themeState.cardColor,
    border = androidx.compose.foundation.BorderStroke(1.dp, LivoGold.copy(alpha = 0.5f)),
    modifier = modifier
      .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
      Text(text = "🪙", fontSize = 13.sp)
      Spacer(modifier = Modifier.width(4.dp))
      Text(
        text = String.format("%,d", balance),
        color = if (themeState.isLightMode) Color(0xFFB45309) else LivoGoldLight,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold
      )
      if (onClick != null) {
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
          imageVector = Icons.Default.Add,
          contentDescription = "Wallet",
          tint = LivoGold,
          modifier = Modifier.size(14.dp)
        )
      }
    }
  }
}

@Composable
fun AudioWaveVisualizer(
  speakingLevel: Float,
  modifier: Modifier = Modifier,
  barCount: Int = 5,
  color: Color = SpeakingGreen
) {
  val infiniteTransition = rememberInfiniteTransition(label = "wave")

  Row(
    horizontalArrangement = Arrangement.spacedBy(3.dp),
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier
  ) {
    repeat(barCount) { index ->
      val factor = (index + 1) * 0.2f
      val animatedHeight by infiniteTransition.animateFloat(
        initialValue = 4f,
        targetValue = (4f + (speakingLevel * 20f * (1f + factor))).coerceAtMost(26f),
        animationSpec = infiniteRepeatable(
          animation = tween(200 + (index * 60), easing = LinearEasing),
          repeatMode = RepeatMode.Reverse
        ),
        label = "bar_$index"
      )
      Box(
        modifier = Modifier
          .width(3.dp)
          .height(animatedHeight.dp)
          .clip(RoundedCornerShape(2.dp))
          .background(color)
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LivoTopBar(
  title: String,
  onBackClick: (() -> Unit)? = null,
  actions: @Composable RowScope.() -> Unit = {}
) {
  val themeState = LocalLivoThemeState.current
  val onSurface = MaterialTheme.colorScheme.onSurface
  TopAppBar(
    title = {
      Text(
        text = title,
        color = onSurface,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp
      )
    },
    navigationIcon = {
      if (onBackClick != null) {
        IconButton(onClick = onBackClick) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back",
            tint = onSurface
          )
        }
      }
    },
    actions = actions,
    colors = TopAppBarDefaults.topAppBarColors(
      containerColor = themeState.topBarContainerColor,
      titleContentColor = onSurface
    )
  )
}

@Composable
fun LivoButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  icon: ImageVector? = null,
  enabled: Boolean = true,
  isLoading: Boolean = false,
  containerColor: Color = LivoViolet
) {
  Button(
    onClick = onClick,
    enabled = enabled && !isLoading,
    shape = RoundedCornerShape(14.dp),
    colors = ButtonDefaults.buttonColors(
      containerColor = containerColor,
      disabledContainerColor = containerColor.copy(alpha = 0.4f)
    ),
    modifier = modifier
      .fillMaxWidth()
      .height(52.dp)
  ) {
    if (isLoading) {
      CircularProgressIndicator(
        color = Color.White,
        modifier = Modifier.size(22.dp),
        strokeWidth = 2.5.dp
      )
    } else {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
      ) {
        if (icon != null) {
          Icon(imageVector = icon, contentDescription = null, tint = Color.White)
          Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
          text = text,
          color = Color.White,
          fontSize = 15.sp,
          fontWeight = FontWeight.Bold
        )
      }
    }
  }
}

@Composable
fun EmptyStateView(
  icon: ImageVector? = null,
  title: String,
  description: String,
  showBrandLogo: Boolean = false,
  actionButtonText: String? = null,
  onActionClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
    modifier = modifier
      .fillMaxWidth()
      .padding(32.dp)
  ) {
    if (showBrandLogo) {
      LivoBrandLogo(size = 64.dp, showGlow = true)
    } else if (icon != null) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(72.dp)
          .clip(CircleShape)
          .background(LocalLivoThemeState.current.elevatedCardColor)
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = LivoVioletLight,
          modifier = Modifier.size(36.dp)
        )
      }
    }
    Spacer(modifier = Modifier.height(16.dp))
    Text(
      text = title,
      color = MaterialTheme.colorScheme.onSurface,
      fontWeight = FontWeight.Bold,
      fontSize = 17.sp,
      textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = description,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      fontSize = 13.sp,
      textAlign = TextAlign.Center
    )
    if (actionButtonText != null && onActionClick != null) {
      Spacer(modifier = Modifier.height(18.dp))
      OutlinedButton(
        onClick = onActionClick,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = LivoViolet)
      ) {
        Text(actionButtonText, fontWeight = FontWeight.SemiBold)
      }
    }
  }
}

@Composable
fun ErrorRetryView(
  errorMessage: String,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
    modifier = modifier
      .fillMaxWidth()
      .padding(24.dp)
  ) {
    Icon(
      imageVector = Icons.Default.Warning,
      contentDescription = null,
      tint = LivoRose,
      modifier = Modifier.size(42.dp)
    )
    Spacer(modifier = Modifier.height(12.dp))
    Text(
      text = "Operation Failed",
      color = MaterialTheme.colorScheme.onSurface,
      fontWeight = FontWeight.Bold,
      fontSize = 16.sp
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = errorMessage,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      fontSize = 13.sp,
      textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(16.dp))
    Button(
      onClick = onRetry,
      colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
      shape = RoundedCornerShape(12.dp)
    ) {
      Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
      Spacer(modifier = Modifier.width(6.dp))
      Text("Retry", fontWeight = FontWeight.SemiBold)
    }
  }
}

@Composable
fun RoomCard(
  room: RoomEntity,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val themeState = LocalLivoThemeState.current
  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = themeState.elevatedCardColor),
    border = BorderStroke(1.dp, themeState.borderColor),
    modifier = modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(12.dp)
    ) {
      Box(
        modifier = Modifier
          .size(60.dp)
          .clip(RoundedCornerShape(14.dp))
      ) {
        LivoMediaImage(
          model = room.dpBase64.ifBlank { room.coverUrl }.ifBlank { room.ownerAvatar },
          contentDescription = room.title,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize()
        )
        // Live / Active Status Pill
        Surface(
          shape = RoundedCornerShape(bottomEnd = 8.dp),
          color = Color(0xCC064E3B),
          modifier = Modifier.align(Alignment.TopStart)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
          ) {
            Box(
              modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(SpeakingGreen)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
              text = "LIVE",
              color = SpeakingGreen,
              fontSize = 8.sp,
              fontWeight = FontWeight.ExtraBold
            )
          }
        }
      }

      Spacer(modifier = Modifier.width(12.dp))

      Column(modifier = Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = room.title,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
          )
          if (room.isLocked || room.accessType != RoomAccessType.PUBLIC.name) {
            Spacer(modifier = Modifier.width(5.dp))
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = LivoGold.copy(alpha = 0.18f)
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
              ) {
                Icon(
                  imageVector = Icons.Default.Lock,
                  contentDescription = "Private room",
                  tint = LivoGold,
                  modifier = Modifier.size(10.dp)
                )
                Spacer(modifier = Modifier.width(2.dp))
                val accessLabel = when {
                  room.isLocked -> "Locked"
                  room.accessType == RoomAccessType.PASSWORD.name -> "PIN"
                  room.accessType == RoomAccessType.INVITE_ONLY.name -> "Invite"
                  room.accessType == RoomAccessType.APPROVED_ONLY.name -> "Approval"
                  else -> "Private"
                }
                Text(
                  text = accessLabel,
                  color = LivoGold,
                  fontSize = 9.sp,
                  fontWeight = FontWeight.Bold
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(5.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
          LivoMediaImage(
            model = room.ownerAvatar,
            contentDescription = room.ownerName,
            contentScale = ContentScale.Crop,
            placeholderIcon = Icons.Default.Person,
            modifier = Modifier
              .size(18.dp)
              .clip(CircleShape)
              .border(0.8.dp, LivoGold.copy(alpha = 0.6f), CircleShape)
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "${room.ownerName} • ID: ${room.roomNumber}",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
          text = "🎙️ ${room.occupiedSeatsCount}/${room.seatCount} seats occupied",
          color = TextTertiary,
          fontSize = 11.sp
        )
      }

      Spacer(modifier = Modifier.width(8.dp))

      Surface(
        shape = RoundedCornerShape(10.dp),
        color = SpeakingGreen.copy(alpha = 0.14f),
        border = BorderStroke(0.6.dp, SpeakingGreen.copy(alpha = 0.35f))
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
        ) {
          Icon(
            imageVector = Icons.Default.GraphicEq,
            contentDescription = "Online listeners",
            tint = SpeakingGreen,
            modifier = Modifier.size(14.dp)
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = "${room.listenersCount}",
            color = SpeakingGreen,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GiftSendingModalSheet(
  targetUser: UserEntity,
  repository: LivoRepository,
  onDismiss: () -> Unit,
  onGiftSent: ((giftName: String, count: Int, totalCoins: Long) -> Unit)? = null
) {
  val coroutineScope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val wallet by repository.observeWallet(currentUser?.id ?: "").collectAsState(initial = null)

  val publishedGifts by repository.giftEngine.observePublishedGifts().collectAsState(initial = emptyList())
  val giftSettings by repository.giftEngine.observeGiftSettings().collectAsState(initial = GiftSystemSettingsEntity())
  val allowedGifts = remember(publishedGifts, giftSettings) {
    publishedGifts.filter { repository.giftEngine.isLocationAllowed(it, GiftLocation.PROFILE, giftSettings) }
  }
  val standardGifts = remember(allowedGifts) { allowedGifts.filter { it.giftType != "LUCKY" } }
  val luckyGifts = remember(allowedGifts) { allowedGifts.filter { it.giftType == "LUCKY" } }

  var selectedTab by remember { mutableStateOf(0) } // 0: Standard, 1: Lucky Gifts
  var selectedGiftId by remember(standardGifts) { mutableStateOf(standardGifts.firstOrNull()?.id ?: "") }
  var selectedLuckyGiftId by remember(luckyGifts) { mutableStateOf(luckyGifts.firstOrNull()?.id ?: "") }
  var selectedMultiplier by remember { mutableStateOf(1) }
  var isSending by remember { mutableStateOf(false) }

  val standardGift = standardGifts.find { it.id == selectedGiftId } ?: standardGifts.firstOrNull()
  val luckyGift = luckyGifts.find { it.id == selectedLuckyGiftId } ?: luckyGifts.firstOrNull()

  val activeGift = if (selectedTab == 0) standardGift else luckyGift
  val totalCost = (activeGift?.coinPrice ?: 0L) * selectedMultiplier

  val targetVipLevel by repository.vip.observeActiveVipLevel(targetUser.id).collectAsState(initial = 0)
  val targetCouple by repository.coupleAndMentions.observeActiveCoupleForUser(targetUser.id).collectAsState(initial = null)
  val userBalance = wallet?.balance ?: 0L

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = Color(0xFF0D1326),
    dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0xFF334155)) }
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp)
        .padding(bottom = 28.dp)
    ) {
      // Recipient Header
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          VipFrameAvatar(
            avatarUrl = targetUser.avatarUrl,
            vipLevel = targetVipLevel,
            fallbackFrameId = targetUser.equippedFrameId,
            size = 44.dp
          )
          Spacer(modifier = Modifier.width(10.dp))
          Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = "Send to ${targetUser.nickname}",
                color = vipNameColor(targetVipLevel, Color.White),
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              Spacer(modifier = Modifier.width(4.dp))
              if (targetVipLevel > 0) {
                VipBadgePill(vipLevel = targetVipLevel, compact = true)
                Spacer(modifier = Modifier.width(4.dp))
              }
              if (targetCouple != null) {
                CpLevelBadge(cpLevel = targetCouple!!.coupleLevel, compact = true)
              }
            }
            Text(
              text = "ID: ${targetUser.livoId} • Earns 💎 + Charm Power",
              color = Color(0xFF67E8F9),
              fontSize = 10.sp
            )
          }
        }

        // Sender Balance Pill
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = Color(0xFF1E2845),
          border = BorderStroke(0.8.dp, LivoGold.copy(alpha = 0.5f))
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
          ) {
            Text("🪙", fontSize = 12.sp)
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = String.format("%,d", userBalance),
              color = LivoGoldLight,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Gift Tabs (Standard vs Lucky)
      TabRow(
        selectedTabIndex = selectedTab,
        containerColor = Color(0xFF0B1020),
        contentColor = Color.White
      ) {
        Tab(
          selected = selectedTab == 0,
          onClick = { selectedTab = 0 },
          text = { Text("Standard Gifts (${standardGifts.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
        )
        Tab(
          selected = selectedTab == 1,
          onClick = { selectedTab = 1 },
          text = { Text("🍀 Lucky Rewards (${luckyGifts.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
        )
      }

      Spacer(modifier = Modifier.height(12.dp))

      // Gift Grid / List
      if (selectedTab == 0) {
        androidx.compose.foundation.lazy.LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          items(standardGifts) { gift ->
            val isSelected = selectedGiftId == gift.id
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (isSelected) LivoViolet.copy(alpha = 0.35f) else Color(0xFF16203B),
              border = BorderStroke(1.2.dp, if (isSelected) LivoViolet else Color(0xFF233054)),
              modifier = Modifier
                .width(82.dp)
                .clickable { selectedGiftId = gift.id }
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp)
              ) {
                Text(gift.iconEmoji, fontSize = 28.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = gift.name,
                  color = Color.White,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Text(
                  text = "${String.format("%,d", gift.coinPrice)} 🪙",
                  color = LivoGoldLight,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold
                )
              }
            }
          }
        }
      } else {
        androidx.compose.foundation.lazy.LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          items(luckyGifts) { lucky ->
            val isSelected = selectedLuckyGiftId == lucky.id
            val diaReward = if (lucky.receiverDiamondReward >= 0) lucky.receiverDiamondReward else lucky.coinPrice
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (isSelected) Color(0xFF10B981).copy(alpha = 0.3f) else Color(0xFF16203B),
              border = BorderStroke(1.2.dp, if (isSelected) Color(0xFF10B981) else Color(0xFF233054)),
              modifier = Modifier
                .width(110.dp)
                .clickable { selectedLuckyGiftId = lucky.id }
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(10.dp)
              ) {
                Text(lucky.iconEmoji, fontSize = 28.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = lucky.name,
                  color = Color.White,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Bold
                )
                Text(
                  text = "${lucky.coinPrice} 🪙",
                  color = LivoGoldLight,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold
                )
                Surface(
                  shape = RoundedCornerShape(4.dp),
                  color = Color(0xFF10B981).copy(alpha = 0.2f),
                  modifier = Modifier.padding(top = 4.dp)
                ) {
                  Text(
                    text = "+${diaReward} 💎",
                    color = Color(0xFF34D399),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                  )
                }
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Quantity Multiplier (1x, 10x, 66x, 99x, 520x)
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        listOf(1, 10, 66, 99, 520).forEach { count ->
          val isSelected = selectedMultiplier == count
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (isSelected) LivoRose else Color(0xFF16203B),
            border = BorderStroke(0.8.dp, if (isSelected) LivoRose else Color(0xFF233054)),
            modifier = Modifier
              .weight(1f)
              .clickable { selectedMultiplier = count }
          ) {
            Text(
              text = "${count}x",
              color = Color.White,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              textAlign = TextAlign.Center,
              modifier = Modifier.padding(vertical = 8.dp)
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      // Total & Send Button
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Column {
          Text("Total Cost", color = TextTertiary, fontSize = 11.sp)
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🪙", fontSize = 16.sp)
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = String.format("%,d", totalCost),
              color = LivoGold,
              fontSize = 18.sp,
              fontWeight = FontWeight.ExtraBold
            )
          }
        }

        Button(
          onClick = {
            val g = activeGift ?: return@Button
            if (userBalance < totalCost) return@Button
            isSending = true
            coroutineScope.launch {
              val res = repository.sendDynamicGift(
                receiverId = targetUser.id,
                giftId = g.id,
                count = selectedMultiplier,
                location = GiftLocation.PROFILE
              )
              isSending = false
              res.onSuccess {
                onGiftSent?.invoke(g.name, selectedMultiplier, totalCost)
                onDismiss()
              }
            }
          },
          enabled = !isSending && activeGift != null && userBalance >= totalCost,
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = if (userBalance < totalCost) Color(0xFF334155) else LivoRose
          ),
          modifier = Modifier.height(46.dp)
        ) {
          if (isSending) {
            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp))
          } else {
            Text(
              text = if (userBalance < totalCost) "Insufficient Coins" else "Send Gift 🎁",
              fontWeight = FontWeight.Bold,
              fontSize = 14.sp
            )
          }
        }
      }
    }
  }
}


