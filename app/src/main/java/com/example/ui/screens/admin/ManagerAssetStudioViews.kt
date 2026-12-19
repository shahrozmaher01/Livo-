package com.example.ui.screens.admin

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.data.repository.ManagerAssetsEngine
import com.example.data.repository.ManagerAssetsEngine.OfficialStudioCategory
import com.example.data.repository.deleteFloatingScreen
import com.example.data.repository.deleteProfileCard
import com.example.data.repository.observeAllFloatingScreens
import com.example.data.repository.observeAllProfileCards
import com.example.data.repository.saveFloatingScreen
import com.example.data.repository.saveProfileCard
import com.example.ui.components.LivoMediaImage
import com.example.ui.screens.enterprise.*
import kotlinx.coroutines.launch

private data class UnifiedStudioRow(
  val id: String,
  val title: String,
  val subtitle: String,
  val mediaUrl: String,
  val fallback: String,
  val status: String,
  val isEnabled: Boolean,
  val parentAssetId: String = "",
  val durationDays: Int = -1,
  val animationStyle: String = "ROYAL_ARRIVAL",
  val primaryColorHex: Long = 0xFF8B5CF6L,
  val secondaryColorHex: Long = 0xFF22D3EEL,
  val durationSec: Int = 4,
  val videoUrl: String = "",
  val soundUrl: String = "",
  val backgroundUrl: String = "",
  val assignType: String? = null
)

@Composable
fun ManagerAssetStudioView(
  repository: LivoRepository,
  isOwnerOrSuperAdmin: Boolean
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val userId = currentUser?.id.orEmpty()

  var selectedCategory by remember { mutableStateOf(OfficialStudioCategory.ENTRY_EFFECT) }
  val canManageSelected by produceState(initialValue = isOwnerOrSuperAdmin, userId, selectedCategory) {
    value = isOwnerOrSuperAdmin || repository.managerAssets.canManageCapability(userId, selectedCategory.capabilityKey)
  }

  val entryEffects by repository.managerAssets.observeAllEntryEffects().collectAsState(initial = emptyList())
  val allFrames by repository.managerAssets.observeAllFrames().collectAsState(initial = emptyList())
  val frames = remember(allFrames) { allFrames.filterNot { it.category.equals("AVATAR_DECORATION", ignoreCase = true) } }
  val avatarDecors = remember(allFrames) { allFrames.filter { it.category.equals("AVATAR_DECORATION", ignoreCase = true) } }
  val badges by repository.managerAssets.observeAllBadges().collectAsState(initial = emptyList())
  val bubbles by repository.managerAssets.observeAllBubbles().collectAsState(initial = emptyList())
  val waves by repository.managerAssets.observeAllSoundWaves().collectAsState(initial = emptyList())
  val vipLevels by repository.managerAssets.observeStudioVipLevels().collectAsState(initial = emptyList())
  val charmTiers by repository.managerAssets.observeStudioLevelTiers("CHARM").collectAsState(initial = emptyList())
  val managedMedia by repository.managerAssets.observeAllManagedMedia().collectAsState(initial = emptyList())
  val authThemes = remember(managedMedia) { managedMedia.filter { it.category.equals("AUTH_THEME", ignoreCase = true) } }
  val gifts by repository.managerAssets.observeStudioGifts().collectAsState(initial = emptyList())
  val banners by repository.managerAssets.observeStudioBanners().collectAsState(initial = emptyList())
  val profileCards by repository.managerAssets.observeAllProfileCards().collectAsState(initial = emptyList())
  val floatingScreens by repository.managerAssets.observeAllFloatingScreens().collectAsState(initial = emptyList())
  val allUsers by repository.observeAllUsers().collectAsState(initial = emptyList())

  var statusFilter by remember { mutableStateOf("ALL") } // ALL, PUBLISHED, DRAFT, ACTIVE, INACTIVE
  var assignTargetLivoId by remember { mutableStateOf("") }

  // Core studio editor state
  var editingId by remember { mutableStateOf<String?>(null) }
  var parentCopyId by remember { mutableStateOf("") }
  var assetName by remember { mutableStateOf("") }
  var assetDesc by remember { mutableStateOf("") }
  var assetSubCategory by remember { mutableStateOf("GENERAL") }
  var assetPrice by remember { mutableStateOf("0") }
  var assetDurationDays by remember { mutableStateOf("-1") }
  var assetOrder by remember { mutableStateOf("1") }
  var isFree by remember { mutableStateOf(true) }
  var isVipOnly by remember { mutableStateOf(false) }
  var isAnimated by remember { mutableStateOf(false) }
  var isAssetActive by remember { mutableStateOf(true) }
  var assetStatus by remember { mutableStateOf("PUBLISHED") }
  var uploadedMediaUrl by remember { mutableStateOf("") }
  var primaryColorHex by remember { mutableStateOf(0xFF8B5CF6L) }
  var secondaryColorHex by remember { mutableStateOf(0xFF22D3EEL) }

  // Entry effect & category extras
  var effectStyle by remember { mutableStateOf("ROYAL_ARRIVAL") }
  var effectDurationSec by remember { mutableStateOf(4) }
  var effectSpeed by remember { mutableStateOf(1.0f) }
  var effectPosition by remember { mutableStateOf("BELOW_SEATS") }
  var effectVideoUrl by remember { mutableStateOf("") }
  var effectSoundUrl by remember { mutableStateOf("") }
  var effectBgUrl by remember { mutableStateOf("") }
  var entryBannerImgUrl by remember { mutableStateOf("") }
  var entryCloudinaryVideoUrl by remember { mutableStateOf("") }
  var entryTargetType by remember { mutableStateOf(EntryEffectTargetType.EQUIPPED) }
  var entryTargetValue by remember { mutableStateOf("") }
  var pendingEntryVideoUri by remember { mutableStateOf<Uri?>(null) }
  var pendingEntryVideoLabel by remember { mutableStateOf<String?>(null) }
  var entryVideoError by remember { mutableStateOf<String?>(null) }
  var bubbleStretchLeft by remember { mutableStateOf(0.25f) }
  var bubbleStretchTop by remember { mutableStateOf(0.25f) }
  var bubbleStretchRight by remember { mutableStateOf(0.75f) }
  var bubbleStretchBottom by remember { mutableStateOf(0.75f) }
  var bubbleTextTheme by remember { mutableStateOf("LIGHT") }
  var wavePattern by remember { mutableStateOf("NEON_PULSE") }
  var badgeRarity by remember { mutableStateOf("RARE") }
  var badgeTier by remember { mutableStateOf("VIP") }
  var badgeEmoji by remember { mutableStateOf("🏅") }
  var giftIconUrl by remember { mutableStateOf("") }
  var giftSection by remember { mutableStateOf(GiftSection.NORMAL) }
  var giftIconError by remember { mutableStateOf<String?>(null) }
  var isUploadingGiftIcon by remember { mutableStateOf(false) }

  // Upload & AI Studio states
  var isUploading by remember { mutableStateOf(false) }
  var lastPickedAssetUri by remember { mutableStateOf<Uri?>(null) }
  var shaSuggestion by remember { mutableStateOf<ManagerAssetsEngine.AssetAiSuggestion?>(null) }
  var aiPrompt by remember { mutableStateOf("") }
  var isAiWorking by remember { mutableStateOf(false) }
  var aiError by remember { mutableStateOf<String?>(null) }
  var aiDraft by remember { mutableStateOf<ManagerAssetsEngine.AiStudioGeneratedDraft?>(null) }
  var aiAnalysisSummary by remember { mutableStateOf<String?>(null) }
  var previewDialogItem by remember { mutableStateOf<UnifiedStudioRow?>(null) }

  fun resetForm() {
    editingId = null
    parentCopyId = ""
    assetName = ""
    assetDesc = ""
    assetPrice = "0"
    assetDurationDays = "-1"
    assetOrder = "1"
    isFree = true
    isVipOnly = false
    isAnimated = false
    isAssetActive = true
    assetStatus = "PUBLISHED"
    uploadedMediaUrl = ""
    effectVideoUrl = ""
    effectSoundUrl = ""
    effectBgUrl = ""
    entryCloudinaryVideoUrl = ""
    entryBannerImgUrl = ""
    entryTargetType = EntryEffectTargetType.EQUIPPED
    entryTargetValue = ""
    pendingEntryVideoUri = null
    pendingEntryVideoLabel = null
    entryVideoError = null
    giftIconUrl = ""
    giftSection = GiftSection.NORMAL
    giftIconError = null
    aiDraft = null
    aiError = null
    aiAnalysisSummary = null
    shaSuggestion = null
  }

  val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) {
      lastPickedAssetUri = uri
      shaSuggestion = null
      scope.launch {
        isUploading = true
        val res = repository.managerAssets.uploadAssetFromUri(uri, selectedCategory.name, assetName.ifBlank { selectedCategory.label }, "IMAGE")
        isUploading = false
        res.onSuccess { (url, _) ->
          uploadedMediaUrl = url
          Toast.makeText(context, "Visual asset uploaded!", Toast.LENGTH_SHORT).show()
        }.onFailure { Toast.makeText(context, it.message ?: "Upload failed", Toast.LENGTH_SHORT).show() }
      }
    }
  }

  val giftIconPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) {
      scope.launch {
        isUploadingGiftIcon = true
        giftIconError = null
        val res = repository.mediaManager.uploadGiftIcon(uri)
        isUploadingGiftIcon = false
        res.onSuccess { (url, _) ->
          giftIconUrl = url
          Toast.makeText(context, "Gift icon ready!", Toast.LENGTH_SHORT).show()
        }.onFailure { err ->
          giftIconError = err.message ?: "Icon must be PNG, WebP, or GIF smaller than 700 KB."
          Toast.makeText(context, giftIconError, Toast.LENGTH_SHORT).show()
        }
      }
    }
  }

  val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) {
      scope.launch {
        if (selectedCategory == OfficialStudioCategory.ENTRY_EFFECT || selectedCategory == OfficialStudioCategory.ENTRY_BANNER) {
          val inspected = repository.mediaManager.inspectGiftVideoUri(uri)
          inspected.onSuccess { info ->
            pendingEntryVideoUri = uri
            val mb = String.format(java.util.Locale.US, "%.2f", info.byteSize / (1024.0 * 1024.0))
            pendingEntryVideoLabel = "${info.displayName} ($mb MB • ${info.durationSec}s)"
            effectDurationSec = info.durationSec.coerceIn(2, 15)
            entryVideoError = null
          }.onFailure { err ->
            entryVideoError = err.message ?: "Only MP4 videos up to 5 MB are supported."
            Toast.makeText(context, entryVideoError, Toast.LENGTH_SHORT).show()
          }
        } else {
          isUploading = true
          val res = repository.managerAssets.uploadAssetFromUri(uri, "ENTRY_VIDEO", assetName.ifBlank { "Entry Video" }, "VIDEO")
          isUploading = false
          res.onSuccess { (url, _) ->
            effectVideoUrl = url
            Toast.makeText(context, "Entry video attached!", Toast.LENGTH_SHORT).show()
          }.onFailure { Toast.makeText(context, it.message ?: "Video upload failed", Toast.LENGTH_SHORT).show() }
        }
      }
    }
  }

  val bgPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) {
      scope.launch {
        isUploading = true
        val res = repository.managerAssets.uploadAssetFromUri(uri, "ENTRY_BG", assetName.ifBlank { "Entry Background" }, "IMAGE")
        isUploading = false
        res.onSuccess { (url, _) ->
          effectBgUrl = url
          Toast.makeText(context, "Entry background attached!", Toast.LENGTH_SHORT).show()
        }.onFailure { Toast.makeText(context, it.message ?: "Background upload failed", Toast.LENGTH_SHORT).show() }
      }
    }
  }

  val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) {
      scope.launch {
        isUploading = true
        val res = repository.managerAssets.uploadStudioAudioFromUri(context, uri, assetName.ifBlank { "Entry Audio" })
        isUploading = false
        res.onSuccess { url ->
          effectSoundUrl = url
          Toast.makeText(context, "Entry sound effect attached!", Toast.LENGTH_SHORT).show()
        }.onFailure { Toast.makeText(context, it.message ?: "Audio attach failed", Toast.LENGTH_SHORT).show() }
      }
    }
  }

  suspend fun saveCurrentForm(targetStatus: String, forceEnabled: Boolean, overrideParentId: String? = null) {
    if (assetName.isBlank()) {
      Toast.makeText(context, "Enter an asset name", Toast.LENGTH_SHORT).show()
      return
    }
    val price = if (isFree) 0L else (assetPrice.toLongOrNull() ?: 0L)
    val days = assetDurationDays.toIntOrNull() ?: -1
    val order = assetOrder.toIntOrNull() ?: 1
    val effectiveParentId = overrideParentId ?: parentCopyId
    val resolvedId = if (overrideParentId != null) null else editingId
    val actorName = currentUser?.nickname ?: "OFFICIAL"

    val res: Result<String> = when (selectedCategory) {
      OfficialStudioCategory.ENTRY_EFFECT, OfficialStudioCategory.ENTRY_BANNER -> {
        var resolvedStorageVideoUrl = entryCloudinaryVideoUrl.ifBlank { effectVideoUrl }
        val pendingUri = pendingEntryVideoUri
        if (pendingUri != null) {
          isUploading = true
          entryVideoError = null
          val uploadRes = repository.mediaManager.uploadEntryVideoToStorage(pendingUri)
          isUploading = false
          if (uploadRes.isFailure) {
            entryVideoError = uploadRes.exceptionOrNull()?.message ?: "Entry video upload failed."
            Toast.makeText(context, entryVideoError, Toast.LENGTH_SHORT).show()
            return
          }
          resolvedStorageVideoUrl = uploadRes.getOrThrow()
          effectVideoUrl = resolvedStorageVideoUrl
          entryCloudinaryVideoUrl = resolvedStorageVideoUrl
          pendingEntryVideoUri = null
          pendingEntryVideoLabel = null
        }
        repository.managerAssets.saveEntryEffect(
          (resolvedId?.let { id -> entryEffects.firstOrNull { it.effectId == id } } ?: EntryEffectEntity(name = assetName.trim())).copy(
            name = assetName.trim(),
            description = assetDesc.trim(),
            mediaUrl = uploadedMediaUrl,
            videoUrl = resolvedStorageVideoUrl,
            soundUrl = effectSoundUrl,
            backgroundUrl = effectBgUrl,
            entryBannerImageUrl = entryBannerImgUrl,
            entryEffectVideoUrl = resolvedStorageVideoUrl,
            animationStyle = effectStyle,
            speedMultiplier = effectSpeed,
            displayPosition = effectPosition,
            primaryColorHex = primaryColorHex,
            secondaryColorHex = secondaryColorHex,
            durationSec = effectDurationSec.coerceIn(2, 15),
            coinPrice = price,
            isFree = isFree,
            isVipOnly = isVipOnly,
            durationDays = days,
            isEnabled = forceEnabled,
            sortOrder = order,
            status = targetStatus,
            parentAssetId = effectiveParentId,
            aiPrompt = aiPrompt.trim(),
            aiAnalysis = aiAnalysisSummary.orEmpty(),
            targetType = EntryEffectTargetType.normalize(entryTargetType),
            targetValue = entryTargetValue.trim(),
            createdBy = actorName
          )
        )
      }
      OfficialStudioCategory.FRAME -> repository.managerAssets.saveFrame(
        (resolvedId?.let { id -> frames.firstOrNull { it.frameId == id } } ?: CustomFrameEntity(name = assetName.trim(), mediaUrl = uploadedMediaUrl)).copy(
          name = assetName.trim(),
          description = assetDesc.trim(),
          category = assetSubCategory.takeIf { it != "AVATAR_DECORATION" } ?: "GENERAL",
          mediaUrl = uploadedMediaUrl,
          isAnimated = isAnimated,
          coinPrice = price,
          isFree = isFree,
          isVipOnly = isVipOnly,
          durationDays = days,
          isEnabled = forceEnabled,
          sortOrder = order,
          status = targetStatus,
          parentAssetId = effectiveParentId,
          aiPrompt = aiPrompt.trim(),
          createdBy = actorName
        )
      )
      OfficialStudioCategory.AVATAR_DECORATION -> repository.managerAssets.saveFrame(
        (resolvedId?.let { id -> avatarDecors.firstOrNull { it.frameId == id } } ?: CustomFrameEntity(name = assetName.trim(), mediaUrl = uploadedMediaUrl)).copy(
          name = assetName.trim(),
          description = assetDesc.trim(),
          category = "AVATAR_DECORATION",
          mediaUrl = uploadedMediaUrl,
          isAnimated = isAnimated,
          coinPrice = price,
          isFree = isFree,
          isVipOnly = isVipOnly,
          durationDays = days,
          isEnabled = forceEnabled,
          sortOrder = order,
          status = targetStatus,
          parentAssetId = effectiveParentId,
          aiPrompt = aiPrompt.trim(),
          createdBy = actorName
        )
      )
      OfficialStudioCategory.BADGE -> repository.managerAssets.saveBadge(
        (resolvedId?.let { id -> badges.firstOrNull { it.badgeId == id } } ?: CustomBadgeEntity(name = assetName.trim())).copy(
          name = assetName.trim(),
          description = assetDesc.trim(),
          imageUrl = uploadedMediaUrl,
          iconEmoji = badgeEmoji.ifBlank { "🏅" },
          rarity = badgeRarity,
          badgeTierType = badgeTier,
          coinPrice = price,
          isFree = isFree,
          durationDays = days,
          isEnabled = forceEnabled,
          sortOrder = order,
          status = targetStatus,
          parentAssetId = effectiveParentId,
          aiPrompt = aiPrompt.trim(),
          createdBy = actorName
        )
      )
      OfficialStudioCategory.BUBBLE -> repository.managerAssets.saveBubble(
        (resolvedId?.let { id -> bubbles.firstOrNull { it.bubbleId == id } } ?: ChatBubbleEntity(name = assetName.trim(), mediaUrl = uploadedMediaUrl)).copy(
          name = assetName.trim(),
          description = assetDesc.trim(),
          mediaUrl = uploadedMediaUrl,
          isAnimated = isAnimated,
          borderColorHex = primaryColorHex,
          bgColorHex = secondaryColorHex,
          stretchLeft = bubbleStretchLeft,
          stretchTop = bubbleStretchTop,
          stretchRight = bubbleStretchRight,
          stretchBottom = bubbleStretchBottom,
          textTheme = bubbleTextTheme,
          coinPrice = price,
          isFree = isFree,
          isVipOnly = isVipOnly,
          durationDays = days,
          isEnabled = forceEnabled,
          sortOrder = order,
          status = targetStatus,
          parentAssetId = effectiveParentId,
          aiPrompt = aiPrompt.trim(),
          createdBy = actorName
        )
      )
      OfficialStudioCategory.PROFILE_CARD, OfficialStudioCategory.CARD_DECORATION -> repository.managerAssets.saveProfileCard(
        (resolvedId?.let { id -> profileCards.firstOrNull { it.cardId == id } } ?: ProfileCardEntity(name = assetName.trim())).copy(
          name = assetName.trim(),
          description = assetDesc.trim(),
          mediaUrl = uploadedMediaUrl,
          primaryColorHex = primaryColorHex,
          secondaryColorHex = secondaryColorHex,
          borderColorHex = primaryColorHex,
          isAnimated = isAnimated,
          coinPrice = price,
          isFree = isFree,
          isVipOnly = isVipOnly,
          durationDays = days,
          isEnabled = forceEnabled,
          sortOrder = order,
          status = targetStatus,
          createdBy = actorName
        )
      )
      OfficialStudioCategory.FLOATING_SCREEN -> repository.managerAssets.saveFloatingScreen(
        (resolvedId?.let { id -> floatingScreens.firstOrNull { it.screenId == id } } ?: FloatingScreenEntity(name = assetName.trim())).copy(
          name = assetName.trim(),
          description = assetDesc.trim(),
          mediaUrl = uploadedMediaUrl,
          videoUrl = entryCloudinaryVideoUrl.ifBlank { effectVideoUrl },
          animationStyle = effectStyle,
          primaryColorHex = primaryColorHex,
          secondaryColorHex = secondaryColorHex,
          durationSec = effectDurationSec.coerceIn(2, 8),
          coinPrice = price,
          isFree = isFree,
          isVipOnly = isVipOnly,
          durationDays = days,
          isEnabled = forceEnabled,
          sortOrder = order,
          status = targetStatus,
          createdBy = actorName
        )
      )
      OfficialStudioCategory.ADMIN_BADGE -> Result.success("Use Admin Badge Config panel below")
      OfficialStudioCategory.SOUND_WAVE -> repository.managerAssets.saveSoundWave(
        (resolvedId?.let { id -> waves.firstOrNull { it.waveId == id } } ?: SoundWaveEntity(name = assetName.trim())).copy(
          name = assetName.trim(),
          description = assetDesc.trim(),
          mediaUrl = uploadedMediaUrl,
          animationPattern = wavePattern,
          primaryColorHex = primaryColorHex,
          secondaryColorHex = secondaryColorHex,
          coinPrice = price,
          isFree = isFree,
          durationDays = days,
          isEnabled = forceEnabled,
          sortOrder = order,
          status = targetStatus,
          parentAssetId = effectiveParentId,
          aiPrompt = aiPrompt.trim(),
          createdBy = actorName
        )
      )
      OfficialStudioCategory.VIP_RANK -> {
        val lvl = (resolvedId?.removePrefix("vip_")?.toIntOrNull() ?: order.coerceIn(1, 7))
        val existing = vipLevels.firstOrNull { it.level == lvl } ?: VipLevelConfigEntity(
          level = lvl,
          name = assetName.trim(),
          tagLabel = "VIP $lvl",
          subtitle = assetDesc.trim(),
          base30DayCoins = price.coerceAtLeast(500L),
          primaryColorHex = primaryColorHex,
          secondaryColorHex = secondaryColorHex,
          glowColorHex = primaryColorHex,
          nameColorHex = 0xFFFFFFFFL,
          badgeIcon = badgeEmoji.ifBlank { "👑" },
          frameName = assetName.trim(),
          entranceStyle = effectStyle,
          benefitsSummary = assetDesc.trim()
        )
        repository.managerAssets.saveStudioVipLevel(
          existing.copy(
            name = assetName.trim(),
            subtitle = assetDesc.trim(),
            benefitsSummary = assetDesc.trim().ifBlank { existing.benefitsSummary },
            frameName = uploadedMediaUrl.ifBlank { existing.frameName },
            primaryColorHex = primaryColorHex,
            secondaryColorHex = secondaryColorHex,
            isEnabled = forceEnabled
          )
        )
      }
      OfficialStudioCategory.LEVEL_ICON -> {
        val existing = resolvedId?.let { id -> charmTiers.firstOrNull { it.configId == id } } ?: LevelTierConfigEntity(
          configId = "CHARM_${order.coerceIn(1, 100)}",
          systemType = "CHARM",
          level = order.coerceIn(1, 100),
          requiredPoints = (order.coerceIn(1, 100) * 500L),
          tierName = assetName.trim(),
          badgeIcon = uploadedMediaUrl.ifBlank { badgeEmoji.ifBlank { "✨" } },
          primaryColorHex = primaryColorHex,
          secondaryColorHex = secondaryColorHex,
          rewardSummary = assetDesc.trim()
        )
        repository.managerAssets.saveStudioLevelTier(
          existing.copy(
            tierName = assetName.trim(),
            badgeIcon = uploadedMediaUrl.ifBlank { badgeEmoji.ifBlank { existing.badgeIcon } },
            primaryColorHex = primaryColorHex,
            secondaryColorHex = secondaryColorHex,
            rewardSummary = assetDesc.trim()
          )
        )
      }
      OfficialStudioCategory.AUTH_THEME -> repository.managerAssets.saveManagedMedia(
        (resolvedId?.let { id -> authThemes.firstOrNull { it.mediaId == id } }
          ?: ManagedMediaEntity(title = assetName.trim(), category = "AUTH_THEME", mediaUrl = uploadedMediaUrl, uploadedBy = userId)).copy(
          title = assetName.trim(),
          description = assetDesc.trim(),
          category = "AUTH_THEME",
          mediaUrl = uploadedMediaUrl,
          isEnabled = forceEnabled,
          displayOrder = order,
          status = targetStatus,
          parentAssetId = effectiveParentId,
          aiPrompt = aiPrompt.trim()
        )
      )
      OfficialStudioCategory.GIFT -> {
        val existingGift = resolvedId?.let { id -> gifts.firstOrNull { it.id == id } }
        val isMainDataUri = uploadedMediaUrl.startsWith("data:", ignoreCase = true)
        val resolvedAnimB64 = when {
          isMainDataUri -> uploadedMediaUrl
          uploadedMediaUrl.isNotBlank() -> existingGift?.animationBase64.orEmpty()
          else -> ""
        }
        val resolvedAnimMime = when {
          isMainDataUri -> uploadedMediaUrl.substringAfter("data:").substringBefore(";").ifBlank { "image/gif" }
          uploadedMediaUrl.isNotBlank() -> existingGift?.animationMimeType.orEmpty()
          else -> ""
        }
        val resolvedThumb = if (!isMainDataUri) uploadedMediaUrl else existingGift?.thumbnailUrl.orEmpty()
        repository.managerAssets.saveStudioGift(
          (existingGift
            ?: DynamicGiftEntity(
              id = "gft_${java.util.UUID.randomUUID().toString().take(8)}",
              name = assetName.trim(),
              categoryId = "cat_popular",
              categoryName = "Popular",
              coinPrice = price.coerceAtLeast(1L)
            )).copy(
            name = assetName.trim(),
            description = assetDesc.trim(),
            iconUrl = giftIconUrl,
            thumbnailUrl = resolvedThumb,
            videoUrl = effectVideoUrl.ifBlank { existingGift?.videoUrl.orEmpty() },
            section = GiftSection.normalize(giftSection),
            animationBase64 = resolvedAnimB64,
            animationMimeType = resolvedAnimMime,
            iconEmoji = badgeEmoji.ifBlank { "🎁" },
            coinPrice = price.coerceAtLeast(1L),
            animationType = effectStyle,
            animationDurationSec = effectDurationSec,
            isAvailable = forceEnabled,
            status = targetStatus,
            sortOrder = order,
            updatedBy = actorName
          )
        )
      }
      OfficialStudioCategory.BANNER -> repository.managerAssets.saveStudioBanner(
        (resolvedId?.let { id -> banners.firstOrNull { it.id == id } }
          ?: HomeBannerEntity(
            id = "bnr_${java.util.UUID.randomUUID().toString().take(8)}",
            title = assetName.trim(),
            subtitle = assetDesc.trim(),
            badgeText = assetSubCategory,
            imageUrl = uploadedMediaUrl,
            primaryColorHex = primaryColorHex,
            secondaryColorHex = secondaryColorHex,
            actionType = "DETAILS",
            targetValue = "",
            priorityOrder = order,
            isEnabled = forceEnabled,
            startTime = System.currentTimeMillis(),
            endTime = System.currentTimeMillis() + 30L * 86_400_000L
          )).copy(
          title = assetName.trim(),
          subtitle = assetDesc.trim(),
          imageUrl = uploadedMediaUrl,
          primaryColorHex = primaryColorHex,
          secondaryColorHex = secondaryColorHex,
          priorityOrder = order,
          isEnabled = forceEnabled
        )
      )
    }
    Toast.makeText(context, res.fold({ it }, { it.message ?: "Save failed" }), Toast.LENGTH_SHORT).show()
    if (res.isSuccess) resetForm()
  }

  val catalogRows = remember(
    selectedCategory, entryEffects, frames, avatarDecors, badges, bubbles, waves, vipLevels, charmTiers, authThemes, gifts, banners, profileCards, floatingScreens, statusFilter
  ) {
    val raw: List<UnifiedStudioRow> = when (selectedCategory) {
      OfficialStudioCategory.ENTRY_EFFECT, OfficialStudioCategory.ENTRY_BANNER -> entryEffects.map { e ->
        val vidTag = if (e.resolvedVideoUrl().isNotBlank()) "MP4 • " else ""
        val tgt = when (val tt = EntryEffectTargetType.normalize(e.targetType)) {
          EntryEffectTargetType.EQUIPPED -> "Equipped"
          else -> "$tt: ${e.targetValue.ifBlank { "-" }}"
        }
        UnifiedStudioRow(
          id = e.effectId, title = e.name,
          subtitle = "$vidTag$tgt • ${e.durationSec}s • ${if (e.isFree) "Free" else "${e.coinPrice}c"}",
          mediaUrl = e.mediaUrl.ifBlank { e.entryBannerImageUrl }, fallback = "👑", status = e.status, isEnabled = e.isEnabled,
          parentAssetId = e.parentAssetId, durationDays = e.durationDays, animationStyle = e.animationStyle,
          primaryColorHex = e.primaryColorHex, secondaryColorHex = e.secondaryColorHex, durationSec = e.durationSec,
          videoUrl = e.resolvedVideoUrl(), soundUrl = e.soundUrl, backgroundUrl = e.backgroundUrl, assignType = "ENTRY_EFFECT"
        )
      }
      OfficialStudioCategory.FRAME -> frames.map { f ->
        UnifiedStudioRow(f.frameId, f.name, "${f.category} • ${if (f.isFree) "Free" else "${f.coinPrice}c"}", f.mediaUrl, "🖼️", f.status, f.isEnabled, f.parentAssetId, f.durationDays, assignType = "FRAME")
      }
      OfficialStudioCategory.AVATAR_DECORATION -> avatarDecors.map { d ->
        UnifiedStudioRow(d.frameId, d.name, "Avatar Decor • ${if (d.isFree) "Free" else "${d.coinPrice}c"}", d.mediaUrl, "✨", d.status, d.isEnabled, d.parentAssetId, d.durationDays, assignType = "AVATAR_DECORATION")
      }
      OfficialStudioCategory.BADGE -> badges.map { b ->
        UnifiedStudioRow(b.badgeId, "${b.iconEmoji} ${b.name}", "${b.rarity} • ${b.badgeTierType}", b.imageUrl, b.iconEmoji, b.status, b.isEnabled, b.parentAssetId, b.durationDays, assignType = "BADGE")
      }
      OfficialStudioCategory.ADMIN_BADGE -> emptyList()
      OfficialStudioCategory.BUBBLE -> bubbles.map { b ->
        UnifiedStudioRow(b.bubbleId, b.name, "Bubble (${b.textTheme}) • ${if (b.isFree) "Free" else "${b.coinPrice}c"}", b.mediaUrl, "💬", b.status, b.isEnabled, b.parentAssetId, b.durationDays, assignType = "BUBBLE")
      }
      OfficialStudioCategory.PROFILE_CARD, OfficialStudioCategory.CARD_DECORATION -> profileCards.map { c ->
        UnifiedStudioRow(c.cardId, c.name, "Profile Card • ${if (c.isFree) "Free" else "${c.coinPrice}c"}", c.mediaUrl, "🪪", c.status, c.isEnabled, "", c.durationDays, primaryColorHex = c.primaryColorHex, secondaryColorHex = c.secondaryColorHex, assignType = "PROFILE_CARD")
      }
      OfficialStudioCategory.FLOATING_SCREEN -> floatingScreens.map { s ->
        UnifiedStudioRow(s.screenId, s.name, "Floating Screen • ${s.durationSec}s • ${if (s.isFree) "Free" else "${s.coinPrice}c"}", s.mediaUrl, "🎇", s.status, s.isEnabled, "", s.durationDays, animationStyle = s.animationStyle, primaryColorHex = s.primaryColorHex, secondaryColorHex = s.secondaryColorHex, durationSec = s.durationSec, videoUrl = s.videoUrl, assignType = "FLOATING_SCREEN")
      }
      OfficialStudioCategory.SOUND_WAVE -> waves.map { w ->
        UnifiedStudioRow(w.waveId, w.name, "${w.animationPattern} • ${if (w.isFree) "Free" else "${w.coinPrice}c"}", w.mediaUrl, "〰️", w.status, w.isEnabled, w.parentAssetId, w.durationDays, assignType = "SOUND_WAVE")
      }
      OfficialStudioCategory.VIP_RANK -> vipLevels.map { v ->
        UnifiedStudioRow("vip_${v.level}", "VIP ${v.level} • ${v.name}", "${v.base30DayCoins}c / 30d", v.frameName.takeIf { it.startsWith("data:") || it.startsWith("livo-media://") || it.startsWith("http") }.orEmpty(), v.badgeIcon, "PUBLISHED", v.isEnabled)
      }
      OfficialStudioCategory.LEVEL_ICON -> charmTiers.take(25).map { t ->
        UnifiedStudioRow(t.configId, "Lv.${t.level} ${t.tierName}", "Req: ${t.requiredPoints} pts", t.badgeIcon.takeIf { it.startsWith("data:") || it.startsWith("livo-media://") }.orEmpty(), t.badgeIcon.takeIf { it.length <= 4 } ?: "🌟", "PUBLISHED", true)
      }
      OfficialStudioCategory.AUTH_THEME -> authThemes.map { m ->
        UnifiedStudioRow(m.mediaId, m.title, "Auth Theme • Order ${m.displayOrder}", m.mediaUrl, "🔐", m.status, m.isEnabled, m.parentAssetId)
      }
      OfficialStudioCategory.GIFT -> gifts.map { g ->
        UnifiedStudioRow(
          id = g.id,
          title = g.name,
          subtitle = "${GiftSection.shortLabel(g.section)} • ${g.coinPrice}c • ${g.animationType}",
          mediaUrl = g.iconUrl.ifBlank { g.thumbnailUrl },
          fallback = g.iconEmoji.ifBlank { "🎁" },
          status = g.status,
          isEnabled = g.isAvailable,
          videoUrl = g.videoUrl
        )
      }
      OfficialStudioCategory.BANNER -> banners.map { b ->
        UnifiedStudioRow(b.id, b.title, "Banner • Order ${b.priorityOrder}", b.imageUrl, "🎨", "PUBLISHED", b.isEnabled)
      }
    }
    when (statusFilter) {
      "PUBLISHED" -> raw.filter { it.status == "PUBLISHED" }
      "DRAFT" -> raw.filter { it.status == "DRAFT" }
      "ACTIVE" -> raw.filter { it.isEnabled }
      "INACTIVE" -> raw.filter { !it.isEnabled }
      else -> raw
    }
  }

  LazyColumn(
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    item {
      EnterpriseSectionBanner(
        title = "Official AI Asset Studio (11 Categories)",
        subtitle = "Create Drafts, Publish live, run Gemini AI Analysis & Non-Destructive AI Fixes across all Livo asset systems.",
        badgeText = "AI STUDIO",
        icon = Icons.Default.AutoAwesome
      )
    }

    item {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(OfficialStudioCategory.entries) { cat ->
          FilterChip(
            selected = selectedCategory == cat,
            onClick = {
              selectedCategory = cat
              resetForm()
            },
            label = { Text(cat.label, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
            modifier = Modifier.testTag("studio_tab_${cat.name}")
          )
        }
      }
    }

    item {
      if (!canManageSelected) {
        Text("You do not have permission to manage ${selectedCategory.label}.", color = EnterpriseColors.Crimson, fontSize = 13.sp)
      } else {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
          border = BorderStroke(0.8.dp, EnterpriseColors.GoldBorder)
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = if (editingId != null) "Editing ${selectedCategory.label}" else "Create / AI Studio • ${selectedCategory.label}",
                  color = EnterpriseColors.GoldBright,
                  fontWeight = FontWeight.Bold,
                  fontSize = 14.sp
                )
                if (parentCopyId.isNotBlank()) {
                  Text("AI Fix Copy linked to $parentCopyId (Non-Destructive)", color = EnterpriseColors.Sky, fontSize = 11.sp)
                }
              }
              if (editingId != null || parentCopyId.isNotBlank()) {
                TextButton(onClick = { resetForm() }, modifier = Modifier.heightIn(min = 48.dp)) {
                  Text("Reset", color = EnterpriseColors.Crimson, fontSize = 11.5.sp)
                }
              }
            }

            // Pickers + AI Analyze & Non-Destructive AI Fix Copy
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              if (uploadedMediaUrl.isNotBlank()) {
                LivoMediaImage(
                  model = uploadedMediaUrl,
                  contentDescription = "Preview",
                  contentScale = ContentScale.Fit,
                  modifier = Modifier.size(52.dp).clip(CircleShape).background(EnterpriseColors.SurfaceElevated)
                )
              }
              Button(
                onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                enabled = !isUploading,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("studio_pick_image_button")
              ) {
                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (isUploading) "Uploading..." else "Image / GIF", fontSize = 11.sp)
              }
              OutlinedButton(
                onClick = {
                  scope.launch {
                    isAiWorking = true
                    aiError = null
                    lastPickedAssetUri?.let { uri ->
                      repository.managerAssets.analyzeDecorationAsset(context, uri, assetName).onSuccess { shaSuggestion = it }
                    }
                    val res = repository.managerAssets.analyzeAndOptionalFixAsset(
                      context = context,
                      category = selectedCategory,
                      name = assetName.ifBlank { selectedCategory.label },
                      description = assetDesc,
                      currentStyle = effectStyle,
                      currentImageUrl = uploadedMediaUrl,
                      applyAiFix = false
                    )
                    isAiWorking = false
                    res.onSuccess { out ->
                      aiAnalysisSummary = out.report.summary
                      effectStyle = out.report.recommendedStyle
                      primaryColorHex = out.report.primaryColorHex
                      secondaryColorHex = out.report.secondaryColorHex
                      effectDurationSec = out.report.recommendedDurationSec
                      if (aiPrompt.isBlank() && out.report.improvementPrompt.isNotBlank()) {
                        aiPrompt = out.report.improvementPrompt
                      }
                      Toast.makeText(context, "Gemini analysis complete!", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                      aiError = err.message ?: "AI analysis failed"
                    }
                  }
                },
                enabled = !isAiWorking && (uploadedMediaUrl.isNotBlank() || assetName.isNotBlank()),
                border = BorderStroke(1.dp, EnterpriseColors.Sky),
                modifier = Modifier.heightIn(min = 48.dp).testTag("studio_ai_analyze_button")
              ) {
                Text(if (isAiWorking) "..." else "AI Analyze", color = EnterpriseColors.Sky, fontSize = 11.sp, fontWeight = FontWeight.Bold)
              }
            }

            if (selectedCategory == OfficialStudioCategory.GIFT) {
              Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Gift Icon (PNG/WebP/GIF < 700 KB)", color = EnterpriseColors.Sky, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                  if (giftIconUrl.isNotBlank()) {
                    com.example.ui.components.AnimatedCosmeticImage(
                      mediaUrl = giftIconUrl,
                      contentDescription = "Gift icon preview",
                      contentScale = ContentScale.Fit,
                      modifier = Modifier.size(48.dp)
                    )
                  }
                  OutlinedButton(
                    onClick = { giftIconPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    enabled = !isUploadingGiftIcon,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("studio_pick_gift_icon_button")
                  ) {
                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isUploadingGiftIcon) "Uploading..." else "Gift Icon", fontSize = 11.sp)
                  }
                  if (giftIconUrl.isNotBlank()) {
                    TextButton(
                      onClick = {
                        giftIconUrl = ""
                        giftIconError = null
                      },
                      modifier = Modifier.heightIn(min = 48.dp).testTag("studio_remove_gift_icon_button")
                    ) {
                      Text("Remove", color = EnterpriseColors.Crimson, fontSize = 11.sp)
                    }
                  }
                }
                giftIconError?.let {
                  Text(it, color = EnterpriseColors.Crimson, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                }
              }
            }

            if (editingId != null && (selectedCategory == OfficialStudioCategory.ENTRY_EFFECT || selectedCategory == OfficialStudioCategory.FRAME || selectedCategory == OfficialStudioCategory.AVATAR_DECORATION || selectedCategory == OfficialStudioCategory.BADGE || selectedCategory == OfficialStudioCategory.BUBBLE || selectedCategory == OfficialStudioCategory.SOUND_WAVE || selectedCategory == OfficialStudioCategory.AUTH_THEME)) {
              OutlinedButton(
                onClick = {
                  val sourceId = editingId ?: return@OutlinedButton
                  scope.launch {
                    isAiWorking = true
                    aiError = null
                    val res = repository.managerAssets.analyzeAndOptionalFixAsset(
                      context = context,
                      category = selectedCategory,
                      name = assetName.ifBlank { selectedCategory.label },
                      description = assetDesc,
                      currentStyle = effectStyle,
                      currentImageUrl = uploadedMediaUrl,
                      applyAiFix = true
                    )
                    isAiWorking = false
                    res.onSuccess { out ->
                      aiAnalysisSummary = out.report.summary
                      val fixedUri = out.fixedImageDataUri.orEmpty()
                      if (fixedUri.isNotBlank()) {
                        parentCopyId = sourceId
                        assetName = "${assetName.trim()} (AI Fix)"
                        uploadedMediaUrl = fixedUri
                        effectStyle = out.report.recommendedStyle
                        primaryColorHex = out.report.primaryColorHex
                        secondaryColorHex = out.report.secondaryColorHex
                        saveCurrentForm(targetStatus = "DRAFT", forceEnabled = false, overrideParentId = sourceId)
                      }
                    }.onFailure { err ->
                      aiError = err.message ?: "AI Fix failed"
                    }
                  }
                },
                enabled = !isAiWorking,
                border = BorderStroke(1.dp, EnterpriseColors.GoldPrimary),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("studio_ai_fix_button")
              ) {
                Icon(Icons.Default.AutoFixNormal, contentDescription = null, tint = EnterpriseColors.GoldBright, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("AI Fix & Save Non-Destructive Draft Copy", color = EnterpriseColors.GoldBright, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
              }
            }

            if (!aiAnalysisSummary.isNullOrBlank() || shaSuggestion != null) {
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = EnterpriseColors.Sky.copy(alpha = 0.12f),
                border = BorderStroke(0.8.dp, EnterpriseColors.Sky),
                modifier = Modifier.fillMaxWidth().testTag("studio_ai_suggestion_card")
              ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                  aiAnalysisSummary?.let {
                    Text("Gemini Asset Inspector", color = EnterpriseColors.Sky, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    Text(it, color = EnterpriseColors.TextMain, fontSize = 11.sp)
                  }
                  shaSuggestion?.let { sug ->
                    Text("${sug.widthPx}×${sug.heightPx}px • ${sug.base64Kb} KB${if (sug.isDuplicate) " • Duplicate of ${sug.duplicateAssetName}" else ""}", color = if (sug.isDuplicate) EnterpriseColors.Crimson else EnterpriseColors.TextMuted, fontSize = 10.5.sp)
                  }
                }
              }
            }

            OfficialAiPromptEditorCard(
              category = selectedCategory,
              prompt = aiPrompt,
              onPromptChange = { aiPrompt = it },
              currentImageUrl = uploadedMediaUrl,
              isGenerating = isAiWorking,
              aiError = aiError,
              aiDraft = aiDraft,
              onGenerate = {
                scope.launch {
                  isAiWorking = true
                  aiError = null
                  val res = repository.managerAssets.generateAiAssetWithPreview(context, selectedCategory, aiPrompt, uploadedMediaUrl)
                  isAiWorking = false
                  res.onSuccess { aiDraft = it }.onFailure { aiError = it.message ?: "AI generation failed" }
                }
              },
              onIterate = {
                val baseUri = aiDraft?.imageDataUri ?: uploadedMediaUrl
                scope.launch {
                  isAiWorking = true
                  aiError = null
                  val res = repository.managerAssets.generateAiAssetWithPreview(context, selectedCategory, aiPrompt, baseUri)
                  isAiWorking = false
                  res.onSuccess { aiDraft = it }.onFailure { aiError = it.message ?: "AI iteration failed" }
                }
              },
              onAccept = {
                aiDraft?.let { draft ->
                  assetName = draft.spec.name
                  assetDesc = draft.spec.description
                  uploadedMediaUrl = draft.imageDataUri
                  effectStyle = draft.spec.animationStyle
                  primaryColorHex = draft.spec.primaryColorHex
                  secondaryColorHex = draft.spec.secondaryColorHex
                  effectDurationSec = draft.spec.durationSec
                  if (draft.spec.recommendedCoins > 0L) {
                    isFree = false
                    assetPrice = draft.spec.recommendedCoins.toString()
                  }
                  aiAnalysisSummary = draft.spec.analysisNotes.ifBlank { null }
                  aiDraft = null
                  Toast.makeText(context, "AI asset applied to editor!", Toast.LENGTH_SHORT).show()
                }
              },
              onReject = { aiDraft = null }
            )

            OutlinedTextField(
              value = assetName,
              onValueChange = { assetName = it },
              label = { Text("Asset Name") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("studio_asset_name")
            )
            OutlinedTextField(
              value = assetDesc,
              onValueChange = { assetDesc = it },
              label = { Text("Description") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(value = assetPrice, onValueChange = { assetPrice = it }, label = { Text("Coins") }, colors = enterpriseTextFieldColors(), singleLine = true, modifier = Modifier.weight(1f))
              OutlinedTextField(value = assetDurationDays, onValueChange = { assetDurationDays = it }, label = { Text("Days (-1)") }, colors = enterpriseTextFieldColors(), singleLine = true, modifier = Modifier.weight(1f))
              OutlinedTextField(value = assetOrder, onValueChange = { assetOrder = it }, label = { Text("Order/Lv") }, colors = enterpriseTextFieldColors(), singleLine = true, modifier = Modifier.weight(0.8f))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = isFree, onCheckedChange = { isFree = it })
                Text("Free", color = EnterpriseColors.TextMain, fontSize = 11.5.sp)
              }
              Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = isVipOnly, onCheckedChange = { isVipOnly = it })
                Text("VIP", color = EnterpriseColors.TextMain, fontSize = 11.5.sp)
              }
              Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = isAssetActive, onCheckedChange = { isAssetActive = it })
                Text("Active", color = EnterpriseColors.TextMain, fontSize = 11.5.sp)
              }
            }

            if (selectedCategory == OfficialStudioCategory.ENTRY_EFFECT || selectedCategory == OfficialStudioCategory.ENTRY_BANNER || selectedCategory == OfficialStudioCategory.FLOATING_SCREEN) {
              EntryEffectStudioControls(
                animationStyle = effectStyle,
                onStyleChange = { effectStyle = it },
                speedMultiplier = effectSpeed,
                onSpeedChange = { effectSpeed = it },
                displayPosition = effectPosition,
                onPositionChange = { effectPosition = it },
                videoUrl = entryCloudinaryVideoUrl.ifBlank { effectVideoUrl },
                soundUrl = effectSoundUrl,
                backgroundUrl = effectBgUrl,
                isUploading = isUploading,
                onPickVideo = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                onPickAudio = { audioPicker.launch(arrayOf("audio/*")) },
                onPickBackground = { bgPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onClearVideo = {
                  effectVideoUrl = ""
                  entryCloudinaryVideoUrl = ""
                  pendingEntryVideoUri = null
                  pendingEntryVideoLabel = null
                  entryVideoError = null
                },
                onClearAudio = { effectSoundUrl = "" },
                onClearBackground = { effectBgUrl = "" },
                videoPreviewLabel = pendingEntryVideoLabel,
                videoError = entryVideoError,
                showTargetSelector = selectedCategory == OfficialStudioCategory.ENTRY_EFFECT || selectedCategory == OfficialStudioCategory.ENTRY_BANNER,
                targetType = entryTargetType,
                targetValue = entryTargetValue,
                onTargetTypeChange = { next ->
                  entryTargetType = next
                  if (next == EntryEffectTargetType.EQUIPPED) entryTargetValue = ""
                },
                onTargetValueChange = { entryTargetValue = it }
              )
              CloudinaryEntryVideoControls(
                entryBannerUrl = entryBannerImgUrl,
                entryEffectVideoUrl = entryCloudinaryVideoUrl,
                onBannerUrlChange = { entryBannerImgUrl = it },
                onVideoUrlChange = { entryCloudinaryVideoUrl = it }
              )
            } else if (selectedCategory == OfficialStudioCategory.BUBBLE) {
              BubbleNinePatchStudioControls(
                stretchLeft = bubbleStretchLeft,
                stretchTop = bubbleStretchTop,
                stretchRight = bubbleStretchRight,
                stretchBottom = bubbleStretchBottom,
                textTheme = bubbleTextTheme,
                mediaUrl = uploadedMediaUrl,
                primaryColorHex = primaryColorHex,
                secondaryColorHex = secondaryColorHex,
                onStretchChange = { l, t, r, b ->
                  bubbleStretchLeft = l
                  bubbleStretchTop = t
                  bubbleStretchRight = r
                  bubbleStretchBottom = b
                },
                onTextThemeChange = { bubbleTextTheme = it }
              )
            } else if (selectedCategory == OfficialStudioCategory.FRAME) {
              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf("GENERAL", "VIP", "ROYAL", "EVENT", "SPECIAL")) { cat ->
                  FilterChip(selected = assetSubCategory == cat, onClick = { assetSubCategory = cat }, label = { Text(cat, fontSize = 10.sp) })
                }
              }
            } else if (selectedCategory == OfficialStudioCategory.SOUND_WAVE) {
              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf("NEON_PULSE", "RIPPLE_GOLD", "AURORA_RING", "HEARTBEAT", "CYBER_EQ")) { p ->
                  FilterChip(selected = wavePattern == p, onClick = { wavePattern = p }, label = { Text(p, fontSize = 10.sp) })
                }
              }
            } else if (selectedCategory == OfficialStudioCategory.BADGE) {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = badgeEmoji, onValueChange = { badgeEmoji = it }, label = { Text("Emoji") }, colors = enterpriseTextFieldColors(), singleLine = true, modifier = Modifier.weight(0.4f))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                  items(listOf("COMMON", "RARE", "EPIC", "ROYAL", "LEGENDARY")) { r ->
                    FilterChip(selected = badgeRarity == r, onClick = { badgeRarity = r }, label = { Text(r, fontSize = 10.sp) })
                  }
                }
              }
            } else if (selectedCategory == OfficialStudioCategory.GIFT) {
              Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Show In Section", color = EnterpriseColors.GoldBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  items(GiftSection.options, key = { it.first }) { (key, label) ->
                    FilterChip(
                      selected = giftSection == key,
                      onClick = { giftSection = key },
                      label = { Text(label, fontSize = 10.sp) },
                      modifier = Modifier.testTag("studio_gift_section_$key")
                    )
                  }
                }
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              OutlinedButton(
                onClick = { scope.launch { saveCurrentForm(targetStatus = "DRAFT", forceEnabled = false) } },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("studio_save_draft_button")
              ) { Text("Save Draft", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EnterpriseColors.Sky) }

              Button(
                onClick = { scope.launch { saveCurrentForm(targetStatus = "PUBLISHED", forceEnabled = isAssetActive) } },
                colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
                modifier = Modifier.weight(1.2f).heightIn(min = 48.dp).testTag("studio_publish_button")
              ) { Text(if (editingId != null) "Update Live" else "Publish", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }

            OutlinedButton(
              onClick = {
                previewDialogItem = UnifiedStudioRow(
                  id = editingId ?: "preview",
                  title = assetName.ifBlank { selectedCategory.label },
                  subtitle = assetDesc,
                  mediaUrl = uploadedMediaUrl,
                  fallback = badgeEmoji,
                  status = assetStatus,
                  isEnabled = isAssetActive,
                  animationStyle = effectStyle,
                  primaryColorHex = primaryColorHex,
                  secondaryColorHex = secondaryColorHex,
                  durationSec = effectDurationSec,
                  videoUrl = effectVideoUrl,
                  soundUrl = effectSoundUrl,
                  backgroundUrl = effectBgUrl
                )
              },
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("studio_preview_button")
            ) {
              Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Live Preview", fontSize = 12.sp)
            }
          }
        }
      }
    }

    item {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(listOf("ALL", "PUBLISHED", "DRAFT", "ACTIVE", "INACTIVE")) { flt ->
          FilterChip(selected = statusFilter == flt, onClick = { statusFilter = flt }, label = { Text(flt, fontSize = 10.5.sp) })
        }
      }
    }

    item {
      if (selectedCategory == OfficialStudioCategory.ADMIN_BADGE) {
        AdminBadgeConfigStudioSection(repository = repository)
      }
      UserCosmeticAssignByLivoSection(
        repository = repository,
        livoIdInput = assignTargetLivoId,
        onLivoIdChange = { assignTargetLivoId = it },
        selectedType = selectedCategory.name,
        selectedAssetId = editingId.orEmpty(),
        durationDays = assetDurationDays.toIntOrNull() ?: -1
      )
    }

    items(catalogRows, key = { "${selectedCategory.name}_${it.id}" }) { row ->
      Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
        border = BorderStroke(0.7.dp, if (row.status == "DRAFT") EnterpriseColors.Sky else EnterpriseColors.BorderSubtle),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            if (row.mediaUrl.isNotBlank()) {
              if (selectedCategory == OfficialStudioCategory.GIFT) {
                com.example.ui.components.AnimatedCosmeticImage(
                  mediaUrl = row.mediaUrl,
                  contentDescription = row.title,
                  contentScale = ContentScale.Fit,
                  modifier = Modifier.size(42.dp)
                )
              } else {
                LivoMediaImage(model = row.mediaUrl, contentDescription = row.title, contentScale = ContentScale.Fit, modifier = Modifier.size(42.dp).clip(CircleShape))
              }
            } else {
              Text(row.fallback, fontSize = 22.sp)
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(row.title, color = EnterpriseColors.TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (row.status == "DRAFT") {
                  Text("DRAFT", color = EnterpriseColors.Sky, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                }
                if (row.parentAssetId.isNotBlank()) {
                  Text("AI FIX", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                }
              }
              Text(row.subtitle, color = EnterpriseColors.TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Switch(
              checked = row.isEnabled,
              onCheckedChange = { enabled ->
                scope.launch {
                  when (selectedCategory) {
                      OfficialStudioCategory.ENTRY_EFFECT, OfficialStudioCategory.ENTRY_BANNER -> entryEffects.firstOrNull { it.effectId == row.id }?.let { repository.managerAssets.saveEntryEffect(it.copy(isEnabled = enabled, status = if (enabled) "PUBLISHED" else it.status)) }
                      OfficialStudioCategory.FRAME -> frames.firstOrNull { it.frameId == row.id }?.let { repository.managerAssets.saveFrame(it.copy(isEnabled = enabled)) }
                      OfficialStudioCategory.AVATAR_DECORATION -> avatarDecors.firstOrNull { it.frameId == row.id }?.let { repository.managerAssets.saveFrame(it.copy(isEnabled = enabled)) }
                      OfficialStudioCategory.BADGE -> badges.firstOrNull { it.badgeId == row.id }?.let { repository.managerAssets.saveBadge(it.copy(isEnabled = enabled)) }
                      OfficialStudioCategory.BUBBLE -> bubbles.firstOrNull { it.bubbleId == row.id }?.let { repository.managerAssets.saveBubble(it.copy(isEnabled = enabled)) }
                      OfficialStudioCategory.PROFILE_CARD, OfficialStudioCategory.CARD_DECORATION -> profileCards.firstOrNull { it.cardId == row.id }?.let { repository.managerAssets.saveProfileCard(it.copy(isEnabled = enabled)) }
                      OfficialStudioCategory.FLOATING_SCREEN -> floatingScreens.firstOrNull { it.screenId == row.id }?.let { repository.managerAssets.saveFloatingScreen(it.copy(isEnabled = enabled)) }
                      OfficialStudioCategory.SOUND_WAVE -> waves.firstOrNull { it.waveId == row.id }?.let { repository.managerAssets.saveSoundWave(it.copy(isEnabled = enabled)) }
                      OfficialStudioCategory.VIP_RANK -> vipLevels.firstOrNull { "vip_${it.level}" == row.id }?.let { repository.managerAssets.saveStudioVipLevel(it.copy(isEnabled = enabled)) }
                      OfficialStudioCategory.AUTH_THEME -> authThemes.firstOrNull { it.mediaId == row.id }?.let { repository.managerAssets.saveManagedMedia(it.copy(isEnabled = enabled)) }
                      OfficialStudioCategory.GIFT -> gifts.firstOrNull { it.id == row.id }?.let { repository.managerAssets.saveStudioGift(it.copy(isAvailable = enabled)) }
                      OfficialStudioCategory.BANNER -> banners.firstOrNull { it.id == row.id }?.let { repository.managerAssets.saveStudioBanner(it.copy(isEnabled = enabled)) }
                      else -> Unit
                  }
                }
              }
            )
          }

          Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = { previewDialogItem = row }, modifier = Modifier.size(48.dp)) {
              Icon(Icons.Default.Visibility, contentDescription = "Preview", tint = EnterpriseColors.TextMuted)
            }
            IconButton(
              onClick = {
                editingId = row.id
                parentCopyId = row.parentAssetId
                assetName = row.title
                uploadedMediaUrl = row.mediaUrl
                isAssetActive = row.isEnabled
                assetStatus = row.status
                effectStyle = row.animationStyle
                primaryColorHex = row.primaryColorHex
                secondaryColorHex = row.secondaryColorHex
                effectDurationSec = row.durationSec
                effectVideoUrl = row.videoUrl
                effectSoundUrl = row.soundUrl
                effectBgUrl = row.backgroundUrl
                if (selectedCategory == OfficialStudioCategory.ENTRY_EFFECT || selectedCategory == OfficialStudioCategory.ENTRY_BANNER) {
                  entryEffects.firstOrNull { it.effectId == row.id }?.let { e ->
                    assetName = e.name
                    assetDesc = e.description
                    assetPrice = e.coinPrice.toString()
                    isFree = e.isFree
                    isVipOnly = e.isVipOnly
                    entryBannerImgUrl = e.entryBannerImageUrl
                    entryCloudinaryVideoUrl = e.resolvedVideoUrl()
                    effectVideoUrl = e.resolvedVideoUrl()
                    entryTargetType = EntryEffectTargetType.normalize(e.targetType)
                    entryTargetValue = e.targetValue
                    pendingEntryVideoUri = null
                    pendingEntryVideoLabel = null
                    entryVideoError = null
                  }
                }
                if (selectedCategory == OfficialStudioCategory.GIFT) {
                  gifts.firstOrNull { it.id == row.id }?.let { g ->
                    assetName = g.name
                    assetDesc = g.description
                    assetPrice = g.coinPrice.toString()
                    badgeEmoji = g.iconEmoji
                    giftIconUrl = g.iconUrl
                    uploadedMediaUrl = g.thumbnailUrl.ifBlank { g.animationBase64 }
                    giftSection = GiftSection.normalize(g.section)
                    effectVideoUrl = g.videoUrl
                    giftIconError = null
                  }
                }
              },
              modifier = Modifier.size(48.dp)
            ) {
              Icon(Icons.Default.Edit, contentDescription = "Edit Asset", tint = EnterpriseColors.GoldBright)
            }
            if (row.assignType != null) {
              IconButton(
                onClick = {
                  val u = allUsers.firstOrNull { it.livoId.toString() == assignTargetLivoId.trim() }
                  if (u == null) Toast.makeText(context, "Enter a valid user Livo ID above", Toast.LENGTH_SHORT).show()
                  else scope.launch {
                    val res = repository.managerAssets.assignDecorationToUser(u.id, row.assignType, row.id, row.title, row.durationDays)
                    Toast.makeText(context, res.getOrDefault("Assigned"), Toast.LENGTH_SHORT).show()
                  }
                },
                modifier = Modifier.size(48.dp)
              ) {
                Icon(Icons.Default.PersonAdd, contentDescription = "Assign to User", tint = EnterpriseColors.Sky)
              }
            }
            if (selectedCategory != OfficialStudioCategory.VIP_RANK && selectedCategory != OfficialStudioCategory.LEVEL_ICON) {
              IconButton(
                onClick = {
                  scope.launch {
                    when (selectedCategory) {
                      OfficialStudioCategory.ENTRY_EFFECT, OfficialStudioCategory.ENTRY_BANNER -> repository.managerAssets.deleteEntryEffect(row.id)
                      OfficialStudioCategory.FRAME, OfficialStudioCategory.AVATAR_DECORATION -> repository.managerAssets.deleteFrame(row.id)
                      OfficialStudioCategory.BADGE -> repository.managerAssets.deleteBadge(row.id)
                      OfficialStudioCategory.BUBBLE -> repository.managerAssets.deleteBubble(row.id)
                      OfficialStudioCategory.PROFILE_CARD, OfficialStudioCategory.CARD_DECORATION -> repository.managerAssets.deleteProfileCard(row.id)
                      OfficialStudioCategory.FLOATING_SCREEN -> repository.managerAssets.deleteFloatingScreen(row.id)
                      OfficialStudioCategory.SOUND_WAVE -> repository.managerAssets.deleteSoundWave(row.id)
                      OfficialStudioCategory.AUTH_THEME -> repository.managerAssets.deleteManagedMedia(row.id)
                      OfficialStudioCategory.GIFT -> repository.managerAssets.deleteStudioGift(row.id)
                      OfficialStudioCategory.BANNER -> repository.managerAssets.deleteStudioBanner(row.id)
                      else -> Unit
                    }
                  }
                },
                modifier = Modifier.size(48.dp)
              ) {
                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = EnterpriseColors.Crimson)
              }
            }
          }
        }
      }
    }
  }

  previewDialogItem?.let { item ->
    AssetLivePreviewDialog(
      category = selectedCategory,
      title = item.title,
      subtitle = item.subtitle,
      mediaUrl = item.mediaUrl,
      animationStyle = item.animationStyle,
      primaryColorHex = item.primaryColorHex,
      secondaryColorHex = item.secondaryColorHex,
      durationSec = item.durationSec,
      videoUrl = item.videoUrl,
      soundUrl = item.soundUrl,
      backgroundUrl = item.backgroundUrl,
      onDismiss = { previewDialogItem = null }
    )
  }
}
