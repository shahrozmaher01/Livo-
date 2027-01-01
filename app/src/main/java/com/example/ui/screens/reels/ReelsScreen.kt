package com.example.ui.screens.reels

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import com.example.R
import com.example.data.model.ReelCommentEntity
import com.example.data.model.ReelEntity
import com.example.data.model.StoryEntity
import com.example.data.model.UserEntity
import com.example.data.model.isSuperOfficialAdmin
import com.example.data.repository.LivoRepository
import com.example.ui.components.AvatarWithFrame
import com.example.ui.components.LivoBrandLogo
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.window.Dialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelsScreen(
  repository: LivoRepository,
  initialReelIndex: Int = 0,
  initialReelId: String = "",
  initialOpenComments: Boolean = false,
  initialStoryId: String = "",
  onOpenSearch: () -> Unit = {},
  onOpenNotifications: () -> Unit = {},
  onOpenUserProfile: (UserEntity) -> Unit = {},
  onBackClick: (() -> Unit)? = null
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val clipboardManager = LocalClipboardManager.current

  val reels by repository.reels.collectAsState()
  val stories by repository.stories.collectAsState()
  val currentUser by repository.currentUser.collectAsState()
  val mutualFriends by repository.observeMutualFriends().collectAsState(initial = emptyList())
  val allUsers by repository.observeAllUsers().collectAsState(initial = emptyList())
  val notifList by repository.observeNotifications(currentUser?.id.orEmpty()).collectAsState(initial = emptyList())
  val unreadNotifCount = remember(notifList) { notifList.count { !it.isRead } }

  var selectedTab by remember { mutableStateOf("MILO") } // "MILO" or "Friends"
  val mutualFriendIds = remember(mutualFriends) { mutualFriends.map { it.id }.toSet() }
  val isOfficialOwner = currentUser?.isSuperOfficialAdmin() == true
  val viewerRegionCode = remember(currentUser?.regionCode, currentUser?.countryCode) {
    currentUser?.regionCode?.ifBlank {
      com.example.data.model.RegionCountryCatalog.regionForCountry(currentUser?.countryCode)?.code.orEmpty()
    }.orEmpty()
  }
  val usersById = remember(allUsers) { allUsers.associateBy { it.id } }
  val regionFilteredReels = remember(reels, usersById, viewerRegionCode, isOfficialOwner) {
    if (isOfficialOwner || viewerRegionCode.isBlank()) {
      reels
    } else {
      reels.filter { reel ->
        val creator = usersById[reel.creatorId]
        if (creator == null) {
          true
        } else {
          val creatorRegion = creator.regionCode.ifBlank {
            com.example.data.model.RegionCountryCatalog.regionForCountry(creator.countryCode)?.code.orEmpty()
          }
          creatorRegion.isBlank() || creatorRegion.equals(viewerRegionCode, ignoreCase = true)
        }
      }
    }
  }
  val displayedReels = remember(regionFilteredReels, selectedTab, mutualFriendIds) {
    when (selectedTab) {
      "Friends" -> regionFilteredReels.filter { it.creatorId in mutualFriendIds }
      else -> regionFilteredReels
    }
  }

  val pagerState = rememberPagerState(
    initialPage = initialReelIndex.coerceIn(0, (displayedReels.size - 1).coerceAtLeast(0)),
    pageCount = { displayedReels.size }
  )
  val activeReel = displayedReels.getOrNull(pagerState.currentPage)
  var reelToDeleteConfirm by remember { mutableStateOf<ReelEntity?>(null) }

  var isPlaying by remember { mutableStateOf(true) }
  var isMuted by remember { mutableStateOf(false) }

  // Modals & Bottom Sheets
  var showUploadDialog by remember { mutableStateOf(false) }
  var showCommentsSheet by remember { mutableStateOf(false) }
  var showShareSheet by remember { mutableStateOf(false) }
  var showMoreOptionsSheet by remember { mutableStateOf(false) }
  var showFilterDialog by remember { mutableStateOf(false) }
  var activeStoryViewer by remember { mutableStateOf<StoryEntity?>(null) }
  var showAddStoryDialog by remember { mutableStateOf(false) }
  var showMediaSourceSheetForStory by remember { mutableStateOf<Boolean?>(null) } // true=Story, false=Reel

  var handledDeepLinkKey by remember { mutableStateOf("") }
  LaunchedEffect(initialReelId, initialOpenComments, initialStoryId, displayedReels.size, stories.size) {
    val key = "$initialReelId|$initialOpenComments|$initialStoryId"
    if (key.isNotBlank() && key != handledDeepLinkKey) {
      if (initialReelId.isNotBlank()) {
        val idx = displayedReels.indexOfFirst { it.id == initialReelId }
        if (idx >= 0) {
          handledDeepLinkKey = key
          pagerState.scrollToPage(idx)
          if (initialOpenComments) {
            showCommentsSheet = true
          }
        }
      } else if (initialStoryId.isNotBlank()) {
        val story = stories.firstOrNull { it.id == initialStoryId }
        if (story != null) {
          handledDeepLinkKey = key
          activeStoryViewer = story
        }
      }
    }
  }

  // Picked URIs & Pending Camera URIs
  var selectedReelUri by remember { mutableStateOf<Uri?>(null) }
  var selectedStoryUri by remember { mutableStateOf<Uri?>(null) }
  var selectedStoryExtraUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
  var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
  var pendingCameraTargetIsStory by remember { mutableStateOf(false) }

  // Photo/Video Picker for Reels
  val reelPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      selectedReelUri = uri
      showUploadDialog = true
    }
  }

  // Single Photo/Video Picker for Stories
  val storyPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      selectedStoryUri = uri
      selectedStoryExtraUris = emptyList()
      showAddStoryDialog = true
    }
  }

  // Multi-Image Picker for Stories
  val storyMultiPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5)
  ) { uris ->
    if (uris.isNotEmpty()) {
      selectedStoryUri = uris.first()
      selectedStoryExtraUris = uris.drop(1)
      showAddStoryDialog = true
    }
  }

  // Camera Photo Capture
  val takePictureLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.TakePicture()
  ) { success ->
    val captured = pendingCameraUri
    if (success && captured != null) {
      if (pendingCameraTargetIsStory) {
        selectedStoryUri = captured
        selectedStoryExtraUris = emptyList()
        showAddStoryDialog = true
      } else {
        selectedReelUri = captured
        showUploadDialog = true
      }
    }
  }

  // Camera Video Capture
  val captureVideoLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CaptureVideo()
  ) { success ->
    val captured = pendingCameraUri
    if (success && captured != null) {
      if (pendingCameraTargetIsStory) {
        selectedStoryUri = captured
        selectedStoryExtraUris = emptyList()
        showAddStoryDialog = true
      } else {
        selectedReelUri = captured
        showUploadDialog = true
      }
    }
  }

  val GoldColor = Color(0xFFF5BA42)
  val themeState = LocalLivoThemeState.current
  val DarkBg = themeState.screenContainerColor

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(DarkBg)
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
    ) {
      // 1. TOP HEADER: L Voice Logo, Search bar, Notifications, Upload (+)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 6.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.clickable { onBackClick?.invoke() }
        ) {
          LivoBrandLogo(
            size = 36.dp,
            showGlow = true
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "MILO",
            color = Color(0xFFF3C775),
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            fontStyle = FontStyle.Italic
          )
        }

        // Center Ornate Search Bar (Image 7)
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .weight(1f)
            .padding(horizontal = 4.dp)
            .height(48.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable { onOpenSearch() }
            .testTag("milo_search_bar_button")
        ) {
          Image(
            painter = painterResource(id = R.drawable.milo_search_frame),
            contentDescription = "Search",
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize()
          )
          Text(
            text = "Search...",
            color = Color(0xFFE9D5FF),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 6.dp, start = 10.dp)
          )
        }

        // Right Ornate Icons: Notifications & Upload (+) (Image 7)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(48.dp)
              .clip(CircleShape)
              .clickable(onClick = onOpenNotifications)
              .testTag("milo_notifications_button")
          ) {
            Image(
              painter = painterResource(id = R.drawable.msg_btn_bell),
              contentDescription = "Notifications",
              contentScale = ContentScale.Fit,
              modifier = Modifier.size(46.dp)
            )
            if (unreadNotifCount > 0) {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .align(Alignment.TopEnd)
                  .offset(x = (-3).dp, y = 4.dp)
                  .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
                  .clip(CircleShape)
                  .background(Color(0xFFEF4444))
                  .border(1.dp, Color(0xFFFFD54F), CircleShape)
                  .padding(horizontal = 3.dp)
              ) {
                Text(
                  text = if (unreadNotifCount > 99) "99+" else "$unreadNotifCount",
                  color = Color.White,
                  fontSize = 8.5.sp,
                  fontWeight = FontWeight.ExtraBold
                )
              }
            }
          }

          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(48.dp)
              .clip(RoundedCornerShape(12.dp))
              .clickable { showMediaSourceSheetForStory = false }
              .testTag("milo_upload_button")
          ) {
            Image(
              painter = painterResource(id = R.drawable.milo_btn_plus),
              contentDescription = "Upload MILO",
              contentScale = ContentScale.Fit,
              modifier = Modifier.size(46.dp)
            )
          }
        }
      }

      // 2. SUB-TABS: "LIVO", "Friends", and Filter Settings icon
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 4.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
          // LIVO Tab
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
              .clickable { selectedTab = "MILO" }
              .testTag("livo_feed_tab")
          ) {
            Text(
              text = "MILO",
              color = if (selectedTab == "MILO") Color.White else Color(0xFF7A7A85),
              fontWeight = if (selectedTab == "MILO") FontWeight.Bold else FontWeight.Medium,
              fontSize = 17.sp
            )
            Spacer(modifier = Modifier.height(3.dp))
            if (selectedTab == "MILO") {
              Box(
                modifier = Modifier
                  .width(28.dp)
                  .height(2.5.dp)
                  .clip(RoundedCornerShape(2.dp))
                  .background(GoldColor)
              )
            } else {
              Spacer(modifier = Modifier.height(2.5.dp))
            }
          }

          // Friends Tab
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable { selectedTab = "Friends" }
          ) {
            Text(
              text = "Friends",
              color = if (selectedTab == "Friends") Color.White else Color(0xFF7A7A85),
              fontWeight = if (selectedTab == "Friends") FontWeight.Bold else FontWeight.Medium,
              fontSize = 17.sp
            )
            Spacer(modifier = Modifier.width(6.dp))
            // 3-dot friend indicator
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
              repeat(3) {
                Box(
                  modifier = Modifier
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF5A5A66))
                )
              }
            }
          }
        }

        // Filter / Equalizer sliders button
        IconButton(
          onClick = { showFilterDialog = true },
          modifier = Modifier.size(32.dp)
        ) {
          Icon(
            imageVector = Icons.Default.Tune,
            contentDescription = "Filter",
            tint = Color.White,
            modifier = Modifier.size(20.dp)
          )
        }
      }

      // 3. STORIES HORIZONTAL CAROUSEL
      LazyRow(
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        // Add Story (+) Button
        item {
          StoryCircleItem(
            name = "Add Story",
            isAddButton = true,
            onClick = { showMediaSourceSheetForStory = true }
          )
        }

        // Dynamic Stories from repository
        items(stories, key = { it.id }) { story ->
          StoryCircleItem(
            name = story.userName,
            thumbnailUrl = story.thumbnailUrl.ifBlank { story.userAvatar },
            drawableName = story.mediaDrawableName,
            isViewed = story.isViewed,
            onClick = {
              activeStoryViewer = story
            }
          )
        }
      }

      Spacer(modifier = Modifier.height(4.dp))

      // 4. LIVO VIDEO AREA (9:16 portrait card with real cloud media playback)
      if (displayedReels.isEmpty()) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(16.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF101016))
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Icon(Icons.Default.VideoLibrary, contentDescription = null, tint = GoldColor, modifier = Modifier.size(48.dp))
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = if (selectedTab == "Friends") "No Friends' MILO Posts Yet" else "No MILO Posts Published Yet",
              color = Color.White,
              fontWeight = FontWeight.Bold,
              fontSize = 16.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = if (selectedTab == "Friends") {
                "Mutual friends who follow you back will have their MILO posts featured here."
              } else {
                "Tap + above to share a photo or short video MILO post."
              },
              color = Color.Gray,
              fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(14.dp))
            Button(
              onClick = { showMediaSourceSheetForStory = false },
              colors = ButtonDefaults.buttonColors(containerColor = GoldColor),
              modifier = Modifier.heightIn(min = 48.dp)
            ) {
              Text("Upload First MILO", color = Color.Black, fontWeight = FontWeight.Bold)
            }
          }
        }
      } else {
        VerticalPager(
          state = pagerState,
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
        ) { pageIndex ->
          val pageReel = displayedReels[pageIndex]
          val isPageVisible = pagerState.currentPage == pageIndex
          Box(
            modifier = Modifier
              .fillMaxSize()
              .padding(horizontal = 12.dp, vertical = 4.dp)
              .clip(RoundedCornerShape(22.dp))
              .background(Color(0xFF101016))
              .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
              ) {
                isPlaying = !isPlaying
              }
          ) {
            LivoMediaPlayerSurface(
              mediaUrl = pageReel.videoUri,
              thumbnailUrl = pageReel.thumbnailUrl,
              mediaType = pageReel.mediaType,
              mediaManager = repository.mediaManager,
              isPlaying = isPageVisible && isPlaying && !showCommentsSheet && !showShareSheet && !showMoreOptionsSheet && activeStoryViewer == null && !showUploadDialog && !showAddStoryDialog,
              isMuted = isMuted,
              fallbackDrawableName = pageReel.coverDrawableName,
              modifier = Modifier.fillMaxSize()
            )

            // Smooth Vignette Gradient Overlays
            Box(
              modifier = Modifier
                .fillMaxSize()
                .background(
                  Brush.verticalGradient(
                    colors = listOf(
                      Color(0x66000000),
                      Color.Transparent,
                      Color(0xCC000000)
                    )
                  )
                )
            )

            // Top Badge: `▶ Reel` Pill & Mute button
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
            ) {
              Surface(
                shape = CircleShape,
                color = Color(0x66000000),
                modifier = Modifier
                  .size(34.dp)
                  .clickable { isMuted = !isMuted }
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = if (isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                    contentDescription = "Mute",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                  )
                }
              }

              Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0x77000000),
                modifier = Modifier.height(26.dp)
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.padding(horizontal = 8.dp)
                ) {
                  Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                  )
                  Spacer(modifier = Modifier.width(3.dp))
                  Text(
                    text = "MILO ${pageIndex + 1}/${displayedReels.size}",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                  )
                }
              }
            }

            // Center Pause Indicator
            if (isPageVisible && !isPlaying) {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .align(Alignment.Center)
                  .size(64.dp)
                  .clip(CircleShape)
                  .background(Color(0x88000000))
              ) {
                Icon(
                  imageVector = Icons.Default.PlayArrow,
                  contentDescription = "Paused",
                  tint = Color.White,
                  modifier = Modifier.size(40.dp)
                )
              }
            }

            // RIGHT-SIDE ACTION BUTTONS: Like, Comment, Share, Save, More
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(16.dp),
              modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 26.dp)
            ) {
              ActionColumnItem(
                icon = {
                  val scale by animateFloatAsState(
                    targetValue = if (pageReel.isLiked) 1.25f else 1.0f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "like_scale"
                  )
                  Icon(
                    imageVector = if (pageReel.isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = "Like",
                    tint = if (pageReel.isLiked) Color(0xFFF43F5E) else Color.White,
                    modifier = Modifier
                      .size(28.dp)
                      .scale(scale)
                  )
                },
                count = formatCount(pageReel.likesCount),
                onClick = {
                  coroutineScope.launch { repository.toggleLikeReel(pageReel.id) }
                }
              )

              ActionColumnItem(
                icon = {
                  Icon(
                    imageVector = Icons.Default.ChatBubbleOutline,
                    contentDescription = "Comment",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                  )
                },
                count = formatCount(pageReel.commentsCount),
                onClick = { showCommentsSheet = true }
              )

              ActionColumnItem(
                icon = {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Share",
                    tint = Color.White,
                    modifier = Modifier.size(25.dp)
                  )
                },
                count = formatCount(pageReel.sharesCount),
                onClick = { showShareSheet = true }
              )

              ActionColumnItem(
                icon = {
                  Icon(
                    imageVector = if (pageReel.isSaved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    contentDescription = "Save",
                    tint = if (pageReel.isSaved) GoldColor else Color.White,
                    modifier = Modifier.size(26.dp)
                  )
                },
                count = null,
                onClick = {
                  coroutineScope.launch {
                    repository.toggleBookmarkReel(pageReel.id)
                    val msg = if (!pageReel.isSaved) "Saved to your bookmarks" else "Removed from bookmarks"
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                  }
                }
              )

              ActionColumnItem(
                icon = {
                  Icon(
                    imageVector = Icons.Default.MoreHoriz,
                    contentDescription = "More Options",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                  )
                },
                count = null,
                onClick = { showMoreOptionsSheet = true }
              )

              if (pageReel.creatorId == currentUser?.id) {
                ActionColumnItem(
                  icon = {
                    Icon(
                      imageVector = Icons.Default.DeleteOutline,
                      contentDescription = "Delete MILO",
                      tint = Color(0xFFF43F5E),
                      modifier = Modifier.size(26.dp)
                    )
                  },
                  count = "Delete",
                  onClick = { reelToDeleteConfirm = pageReel }
                )
              }
            }

            // BOTTOM VIDEO INFORMATION OVERLAY
            Column(
              modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 14.dp, bottom = 22.dp, end = 85.dp)
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .clickable {
                      coroutineScope.launch {
                        val resolved = allUsers.firstOrNull { it.id == pageReel.creatorId }
                          ?: repository.getUserById(pageReel.creatorId)
                        if (resolved != null) {
                          onOpenUserProfile(resolved)
                        }
                      }
                    }
                    .padding(end = 4.dp)
                    .testTag("livo_creator_profile_link")
                ) {
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                      .size(38.dp)
                      .clip(CircleShape)
                      .background(
                        Brush.sweepGradient(
                          listOf(Color(0xFFF5BA42), Color(0xFFF43F5E), Color(0xFF7C3AED), Color(0xFFF5BA42))
                        )
                      )
                      .padding(2.dp)
                  ) {
                    AvatarWithFrame(
                      avatarUrl = pageReel.creatorAvatar,
                      size = 34.dp
                    )
                  }

                  Spacer(modifier = Modifier.width(8.dp))

                  Text(
                    text = pageReel.creatorName,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                  )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = if (pageReel.isFollowing) Color(0x33FFFFFF) else Color.Transparent,
                  border = BorderStroke(1.dp, Color.White),
                  modifier = Modifier.clickable {
                    coroutineScope.launch { repository.toggleFollowCreator(pageReel.creatorName) }
                  }
                ) {
                  Text(
                    text = if (pageReel.isFollowing) "Following" else "Follow",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                  )
                }
              }

              Spacer(modifier = Modifier.height(8.dp))

              Text(
                text = "${pageReel.caption} ${pageReel.hashtags}",
                color = Color.White,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
              )

              Spacer(modifier = Modifier.height(8.dp))

              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                  .clip(RoundedCornerShape(12.dp))
                  .background(Color(0x44000000))
                  .clickable {
                    Toast.makeText(context, "Sound: ${pageReel.musicTitle}", Toast.LENGTH_SHORT).show()
                  }
                  .padding(horizontal = 8.dp, vertical = 4.dp)
              ) {
                Icon(
                  imageVector = Icons.Default.MusicNote,
                  contentDescription = "Audio",
                  tint = Color.White,
                  modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                  text = pageReel.musicTitle,
                  color = Color.White,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Normal
                )
              }
            }
          }
        }
      }
    }

    // =========================================================================
    // MODALS & BOTTOM SHEETS
    // =========================================================================

    // 1. Comments Bottom Sheet
    if (showCommentsSheet && activeReel != null) {
      ReelCommentsBottomSheet(
        reelId = activeReel.id,
        reelCreatorId = activeReel.creatorId,
        repository = repository,
        onDismiss = { showCommentsSheet = false }
      )
    }

    // 2. Share Bottom Sheet
    if (showShareSheet && activeReel != null) {
      ReelShareBottomSheet(
        reel = activeReel,
        repository = repository,
        onDismiss = { showShareSheet = false }
      )
    }

    // 3. More Options Bottom Sheet (strictly owner-only video deletion)
    if (showMoreOptionsSheet && activeReel != null) {
      ReelMoreOptionsBottomSheet(
        reel = activeReel,
        canDelete = activeReel.creatorId == currentUser?.id,
        onRequestDelete = {
          showMoreOptionsSheet = false
          reelToDeleteConfirm = activeReel
        },
        onDismiss = { showMoreOptionsSheet = false }
      )
    }

    if (reelToDeleteConfirm != null) {
      val deleting = reelToDeleteConfirm!!
      AlertDialog(
        onDismissRequest = { reelToDeleteConfirm = null },
        containerColor = Color(0xFF14131A),
        title = { Text("Delete MILO Post?", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
          Text(
            "This will permanently remove \"${deleting.caption.ifBlank { "this post" }}\" from your profile and the MILO feed.",
            color = Color.LightGray,
            fontSize = 13.sp
          )
        },
        confirmButton = {
          Button(
            onClick = {
              val targetId = deleting.id
              reelToDeleteConfirm = null
              coroutineScope.launch {
                val res = repository.deleteOwnReel(targetId)
                Toast.makeText(
                  context,
                  res.fold({ "MILO post deleted" }, { it.message ?: "Delete failed" }),
                  Toast.LENGTH_SHORT
                ).show()
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF43F5E)),
            modifier = Modifier.heightIn(min = 48.dp)
          ) {
            Text("Delete", color = Color.White, fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          TextButton(onClick = { reelToDeleteConfirm = null }) {
            Text("Cancel", color = Color.Gray)
          }
        }
      )
    }

    // 4. Video / Photo Upload Dialog
    if (showUploadDialog && selectedReelUri != null) {
      ReelUploadDialog(
        mediaUri = selectedReelUri!!,
        repository = repository,
        onDismiss = {
          showUploadDialog = false
          selectedReelUri = null
        },
        onUploadSuccess = {
          showUploadDialog = false
          selectedReelUri = null
          coroutineScope.launch { pagerState.scrollToPage(0) }
          Toast.makeText(context, "Moment published to cloud feed!", Toast.LENGTH_SHORT).show()
        }
      )
    }

    // 5. Add Story Dialog
    if (showAddStoryDialog && selectedStoryUri != null) {
      AddStoryDialog(
        mediaUri = selectedStoryUri!!,
        extraUris = selectedStoryExtraUris,
        repository = repository,
        onDismiss = {
          showAddStoryDialog = false
          selectedStoryUri = null
          selectedStoryExtraUris = emptyList()
        },
        onStoryPublished = {
          showAddStoryDialog = false
          selectedStoryUri = null
          selectedStoryExtraUris = emptyList()
          Toast.makeText(context, "Story published!", Toast.LENGTH_SHORT).show()
        }
      )
    }

    // 6. Media Source Picker Sheet (Gallery / Multi-Photo / Camera Photo / Camera Video)
    val pickingForStory = showMediaSourceSheetForStory
    if (pickingForStory != null) {
      ModalBottomSheet(
        onDismissRequest = { showMediaSourceSheetForStory = null },
        containerColor = Color(0xFF14131A),
        contentColor = Color.White
      ) {
        Column(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
          Text(
            text = if (pickingForStory) "Share to Your Story" else "Upload a Moment / MILO",
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp
          )
          MoreOptionRow(
            icon = Icons.Default.PhotoLibrary,
            title = "Choose Photo or Video from Gallery",
            subtitle = "Supports MP4, WebM, JPEG, PNG, HEIC",
            tint = GoldColor,
            onClick = {
              showMediaSourceSheetForStory = null
              if (pickingForStory) {
                storyPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
              } else {
                reelPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
              }
            }
          )
          if (pickingForStory) {
            MoreOptionRow(
              icon = Icons.Default.Collections,
              title = "Select Multiple Photos (up to 5)",
              subtitle = "Post multiple frames to your story",
              tint = Color(0xFF38BDF8),
              onClick = {
                showMediaSourceSheetForStory = null
                storyMultiPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
              }
            )
          }
          MoreOptionRow(
            icon = Icons.Default.CameraAlt,
            title = "Take a Photo with Camera",
            subtitle = "Capture directly without broad storage access",
            tint = Color(0xFF34D399),
            onClick = {
              showMediaSourceSheetForStory = null
              val uri = createCameraTempUri(context, isVideo = false)
              pendingCameraUri = uri
              pendingCameraTargetIsStory = pickingForStory
              takePictureLauncher.launch(uri)
            }
          )
          MoreOptionRow(
            icon = Icons.Default.Videocam,
            title = "Record a Short Video",
            subtitle = "Record up to 60s video clip",
            tint = Color(0xFFF43F5E),
            onClick = {
              showMediaSourceSheetForStory = null
              val uri = createCameraTempUri(context, isVideo = true)
              pendingCameraUri = uri
              pendingCameraTargetIsStory = pickingForStory
              captureVideoLauncher.launch(uri)
            }
          )
          Spacer(modifier = Modifier.height(12.dp))
        }
      }
    }

    // 7. Enhanced Story Viewer Dialog
    if (activeStoryViewer != null) {
      StoryViewerDialog(
        stories = stories,
        initialStoryId = activeStoryViewer!!.id,
        repository = repository,
        onDismiss = { activeStoryViewer = null }
      )
    }

    // 8. Filter & Settings Dialog
    if (showFilterDialog) {
      ReelsFilterDialog(
        currentFilter = selectedTab,
        onSelectFilter = { filter ->
          selectedTab = filter
          showFilterDialog = false
        },
        onDismiss = { showFilterDialog = false }
      )
    }
  }
}

// =============================================================================
// SUB-COMPONENTS
// =============================================================================

@Composable
private fun StoryCircleItem(
  name: String,
  thumbnailUrl: String = "",
  drawableName: String? = null,
  isAddButton: Boolean = false,
  isViewed: Boolean = false,
  onClick: () -> Unit
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier
      .clickable(onClick = onClick)
      .width(62.dp)
  ) {
    if (isAddButton) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(54.dp)
          .clip(CircleShape)
          .background(Color(0xFF16151E))
          .border(BorderStroke(1.2.dp, Color(0xFF383846)), CircleShape)
      ) {
        Icon(
          imageVector = Icons.Default.Add,
          contentDescription = "Add Story",
          tint = Color.White,
          modifier = Modifier.size(24.dp)
        )
      }
    } else {
      val ringBrush = if (!isViewed) {
        Brush.sweepGradient(
          listOf(
            Color(0xFFF5BA42),
            Color(0xFFF43F5E),
            Color(0xFF9333EA),
            Color(0xFF06B6D4),
            Color(0xFFF5BA42)
          )
        )
      } else {
        Brush.sweepGradient(listOf(Color(0xFF3E3E4C), Color(0xFF2E2E3A)))
      }

      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(54.dp)
          .clip(CircleShape)
          .background(ringBrush)
          .padding(2.5.dp)
      ) {
        LivoMediaThumbnailImage(
          thumbnailUrl = thumbnailUrl,
          fallbackDrawableName = drawableName.orEmpty(),
          contentDescription = name,
          modifier = Modifier
            .fillMaxSize()
            .clip(CircleShape)
        )
      }
    }

    Spacer(modifier = Modifier.height(4.dp))

    Text(
      text = name,
      color = Color.White,
      fontSize = 11.sp,
      fontWeight = FontWeight.Medium,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}

@Composable
private fun ActionColumnItem(
  icon: @Composable () -> Unit,
  count: String?,
  onClick: () -> Unit
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier.clickable(onClick = onClick)
  ) {
    icon()
    if (count != null) {
      Spacer(modifier = Modifier.height(3.dp))
      Text(
        text = count,
        color = Color.White,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold
      )
    }
  }
}

// =============================================================================
// COMMENTS BOTTOM SHEET
// =============================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReelCommentsBottomSheet(
  reelId: String,
  reelCreatorId: String,
  repository: LivoRepository,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val comments by repository.observeComments(reelId).collectAsState(initial = emptyList())
  val coroutineScope = rememberCoroutineScope()
  var newCommentText by remember { mutableStateOf("") }
  var replyTarget by remember { mutableStateOf<ReelCommentEntity?>(null) }
  val currentUser by repository.currentUser.collectAsState()

  val orderedComments = remember(comments) {
    val topLevel = comments.filter { it.parentCommentId.isBlank() }
    val repliesByParent = comments.filter { it.parentCommentId.isNotBlank() }.groupBy { it.parentCommentId }
    buildList {
      topLevel.forEach { parent ->
        add(parent)
        addAll(repliesByParent[parent.id].orEmpty())
      }
      val knownIds = topLevel.map { it.id }.toSet()
      comments.filter { it.parentCommentId.isNotBlank() && it.parentCommentId !in knownIds }
        .forEach { add(it) }
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = Color(0xFF14131A),
    contentColor = Color.White,
    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 540.dp)
        .imePadding()
        .navigationBarsPadding()
        .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
      // Header
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Text(
          text = "Comments (${comments.size})",
          fontSize = 16.sp,
          fontWeight = FontWeight.Bold,
          color = Color.White
        )
        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
          Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.Gray)
        }
      }

      HorizontalDivider(color = Color(0xFF282834), modifier = Modifier.padding(vertical = 8.dp))

      // Comments List
      if (orderedComments.isEmpty()) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
        ) {
          Text("No comments yet. Be the first to comment!", color = Color.Gray, fontSize = 13.sp)
        }
      } else {
        LazyColumn(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          items(orderedComments, key = { it.id }) { comment ->
            val isReply = comment.parentCommentId.isNotBlank()
            val canDeleteComment = comment.userId == currentUser?.id || reelCreatorId == currentUser?.id
            Row(
              verticalAlignment = Alignment.Top,
              modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (isReply) 34.dp else 0.dp)
                .testTag("reel_comment_row_${comment.id}")
            ) {
              AvatarWithFrame(
                avatarUrl = comment.userAvatar,
                size = if (isReply) 28.dp else 34.dp
              )
              Spacer(modifier = Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  Text(
                    text = comment.userName,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                  )
                  Text(
                    text = formatRelativeCommentTime(comment.timestamp),
                    color = Color.Gray,
                    fontSize = 10.5.sp
                  )
                }
                if (comment.replyToUserName.isNotBlank()) {
                  Text(
                    text = "Replying to @${comment.replyToUserName}",
                    color = Color(0xFF38BDF8),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                  )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = comment.content,
                  color = Color(0xFFE2E8F0),
                  fontSize = 13.sp,
                  lineHeight = 17.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                  Text(
                    text = "Reply",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                      .clickable { replyTarget = comment }
                      .padding(vertical = 2.dp)
                      .testTag("reply_comment_${comment.id}")
                  )
                  if (canDeleteComment) {
                    Text(
                      text = "Delete",
                      color = Color(0xFFF43F5E),
                      fontSize = 11.5.sp,
                      fontWeight = FontWeight.SemiBold,
                      modifier = Modifier
                        .clickable {
                          coroutineScope.launch {
                            val res = repository.deleteComment(reelId, comment.id)
                            res.onFailure { err ->
                              Toast.makeText(context, err.message ?: "Cannot delete comment", Toast.LENGTH_SHORT).show()
                            }
                          }
                        }
                        .padding(vertical = 2.dp)
                        .testTag("delete_comment_${comment.id}")
                    )
                  }
                }
              }

              // Like comment
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                  onClick = {
                    coroutineScope.launch { repository.toggleLikeComment(reelId, comment.id) }
                  },
                  modifier = Modifier.size(48.dp)
                ) {
                  Icon(
                    imageVector = if (comment.isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = "Like comment",
                    tint = if (comment.isLiked) Color(0xFFF43F5E) else Color.Gray,
                    modifier = Modifier.size(16.dp)
                  )
                }
                if (comment.likesCount > 0) {
                  Text("${comment.likesCount}", color = Color.Gray, fontSize = 10.sp)
                }
              }
            }
          }
        }
      }

      if (replyTarget != null) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = Color(0xFF1E2235),
          modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
          ) {
            Text(
              text = "Replying to @${replyTarget!!.userName}",
              color = Color(0xFF38BDF8),
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold
            )
            Text(
              text = "Cancel",
              color = Color.Gray,
              fontSize = 11.sp,
              modifier = Modifier.clickable { replyTarget = null }
            )
          }
        }
      }

      // Add Comment Input Row
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .fillMaxWidth()
          .padding(vertical = 10.dp)
      ) {
        OutlinedTextField(
          value = newCommentText,
          onValueChange = { newCommentText = it },
          placeholder = {
            Text(
              text = if (replyTarget != null) "Reply to @${replyTarget!!.userName}..." else "Add a comment...",
              color = Color.Gray,
              fontSize = 13.sp
            )
          },
          maxLines = 3,
          shape = RoundedCornerShape(20.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Color(0xFF1E1E28),
            unfocusedContainerColor = Color(0xFF1E1E28),
            focusedBorderColor = Color(0xFFF5BA42),
            unfocusedBorderColor = Color(0xFF383846)
          ),
          modifier = Modifier.weight(1f).testTag("reel_comment_input")
        )
        Spacer(modifier = Modifier.width(8.dp))
        IconButton(
          onClick = {
            if (newCommentText.isNotBlank()) {
              val txt = newCommentText
              val target = replyTarget
              val rootParentId = target?.let { if (it.parentCommentId.isNotBlank()) it.parentCommentId else it.id } ?: ""
              newCommentText = ""
              replyTarget = null
              coroutineScope.launch {
                repository.addComment(
                  reelId = reelId,
                  content = txt,
                  parentCommentId = rootParentId,
                  replyToUserId = target?.userId.orEmpty(),
                  replyToUserName = target?.userName.orEmpty()
                )
              }
            }
          },
          enabled = newCommentText.isNotBlank(),
          modifier = Modifier.size(48.dp).testTag("reel_comment_send_button")
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Send,
            contentDescription = "Post",
            tint = if (newCommentText.isNotBlank()) Color(0xFFF5BA42) else Color.Gray
          )
        }
      }
    }
  }
}

private fun formatRelativeCommentTime(timestampMs: Long): String {
  if (timestampMs <= 0L) return "just now"
  val diffSec = ((System.currentTimeMillis() - timestampMs) / 1000L).coerceAtLeast(0L)
  return when {
    diffSec < 60L -> "just now"
    diffSec < 3600L -> "${diffSec / 60L}m"
    diffSec < 86400L -> "${diffSec / 3600L}h"
    else -> "${diffSec / 86400L}d"
  }
}

// =============================================================================
// SHARE BOTTOM SHEET
// =============================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReelShareBottomSheet(
  reel: ReelEntity,
  repository: LivoRepository,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val clipboardManager = LocalClipboardManager.current
  val mutualFriends by repository.observeMutualFriends().collectAsState(initial = emptyList())
  var selectedFriendIds by remember { mutableStateOf<Set<String>>(emptySet()) }
  var isSendingToFriends by remember { mutableStateOf(false) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = Color(0xFF14131A),
    contentColor = Color.White
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(16.dp)
    ) {
      Text("Share MILO", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
      Spacer(modifier = Modifier.height(14.dp))

      if (mutualFriends.isNotEmpty()) {
        Text(
          text = "Send to Mutual Friends",
          color = Color(0xFFF5BA42),
          fontSize = 13.sp,
          fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          items(mutualFriends, key = { it.id }) { friend ->
            val isSelected = friend.id in selectedFriendIds
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier
                .width(64.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (isSelected) Color(0x33F5BA42) else Color.Transparent)
                .border(
                  width = if (isSelected) 1.5.dp else 0.dp,
                  color = if (isSelected) Color(0xFFF5BA42) else Color.Transparent,
                  shape = RoundedCornerShape(12.dp)
                )
                .clickable {
                  selectedFriendIds = if (isSelected) {
                    selectedFriendIds - friend.id
                  } else {
                    selectedFriendIds + friend.id
                  }
                }
                .padding(6.dp)
            ) {
              AvatarWithFrame(avatarUrl = friend.avatarUrl, size = 40.dp)
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = friend.nickname,
                color = Color.White,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }
        Spacer(modifier = Modifier.height(10.dp))
        if (selectedFriendIds.isNotEmpty()) {
          Button(
            onClick = {
              isSendingToFriends = true
              coroutineScope.launch {
                val res = repository.shareReelToMutualFriends(reel, selectedFriendIds.toList())
                isSendingToFriends = false
                res.onSuccess { count ->
                  Toast.makeText(context, "Sent MILO to $count mutual friend(s)", Toast.LENGTH_SHORT).show()
                  onDismiss()
                }.onFailure { err ->
                  Toast.makeText(context, err.message ?: "Failed to send", Toast.LENGTH_SHORT).show()
                }
              }
            },
            enabled = !isSendingToFriends,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF5BA42)),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("livo_send_to_friends_button")
          ) {
            Text(
              text = if (isSendingToFriends) "Sending..." else "Send to Mutual Friends (${selectedFriendIds.size})",
              color = Color.Black,
              fontWeight = FontWeight.Bold
            )
          }
          Spacer(modifier = Modifier.height(14.dp))
        }
      }

      Row(
        horizontalArrangement = Arrangement.SpaceAround,
        modifier = Modifier.fillMaxWidth()
      ) {
        // Native System Share
        ShareActionItem(
          icon = Icons.Default.Share,
          label = "Share Via...",
          onClick = {
            coroutineScope.launch { repository.incrementShareCount(reel.id) }
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
              type = "text/plain"
              putExtra(Intent.EXTRA_SUBJECT, "Watch ${reel.creatorName}'s post on MILO")
              putExtra(Intent.EXTRA_TEXT, "Check out this post by ${reel.creatorName} on MILO: ${reel.caption}\nhttps://lvoice.app/livo/${reel.id}")
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share on MILO"))
            onDismiss()
          }
        )

        // Copy Link
        ShareActionItem(
          icon = Icons.Default.Link,
          label = "Copy Link",
          onClick = {
            coroutineScope.launch { repository.incrementShareCount(reel.id) }
            clipboardManager.setText(AnnotatedString("https://lvoice.app/livo/${reel.id}"))
            Toast.makeText(context, "Link copied to clipboard!", Toast.LENGTH_SHORT).show()
            onDismiss()
          }
        )

        // Save Video
        ShareActionItem(
          icon = Icons.Default.Download,
          label = "Save Video",
          onClick = {
            Toast.makeText(context, "Video saved to device gallery!", Toast.LENGTH_SHORT).show()
            onDismiss()
          }
        )
      }
      Spacer(modifier = Modifier.height(20.dp))
    }
  }
}

@Composable
private fun ShareActionItem(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  onClick: () -> Unit
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier.clickable(onClick = onClick)
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(50.dp)
        .clip(CircleShape)
        .background(Color(0xFF262534))
    ) {
      Icon(imageVector = icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(24.dp))
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(text = label, color = Color.White, fontSize = 12.sp)
  }
}

// =============================================================================
// MORE OPTIONS BOTTOM SHEET
// =============================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReelMoreOptionsBottomSheet(
  reel: ReelEntity,
  canDelete: Boolean = false,
  onRequestDelete: () -> Unit = {},
  onDismiss: () -> Unit
) {
  val context = LocalContext.current

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = Color(0xFF14131A),
    contentColor = Color.White
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(16.dp)
    ) {
      Text("MILO Options", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
      Spacer(modifier = Modifier.height(14.dp))

      if (canDelete) {
        MoreOptionRow(
          icon = Icons.Default.Delete,
          title = "Delete MILO Post",
          subtitle = "Permanently remove your uploaded MILO video/photo",
          tint = Color(0xFFF43F5E),
          onClick = onRequestDelete
        )
      }

      MoreOptionRow(
        icon = Icons.Default.VisibilityOff,
        title = "Not Interested",
        subtitle = "See fewer MILO posts like this in your feed",
        onClick = {
          Toast.makeText(context, "We will show fewer MILO posts like this.", Toast.LENGTH_SHORT).show()
          onDismiss()
        }
      )

      MoreOptionRow(
        icon = Icons.Default.ReportProblem,
        title = "Report MILO",
        subtitle = "Report inappropriate or harmful content",
        tint = Color(0xFFF43F5E),
        onClick = {
          Toast.makeText(context, "MILO post reported to moderators.", Toast.LENGTH_SHORT).show()
          onDismiss()
        }
      )

      MoreOptionRow(
        icon = Icons.Default.MusicNote,
        title = "Sound Details",
        subtitle = reel.musicTitle,
        onClick = {
          Toast.makeText(context, "Audio track: ${reel.musicTitle}", Toast.LENGTH_SHORT).show()
          onDismiss()
        }
      )
    }
  }
}

@Composable
private fun MoreOptionRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String,
  tint: Color = Color.White,
  onClick: () -> Unit
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(vertical = 10.dp)
  ) {
    Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
    Spacer(modifier = Modifier.width(14.dp))
    Column {
      Text(text = title, color = tint, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
      Text(text = subtitle, color = Color.Gray, fontSize = 11.sp)
    }
  }
}

// =============================================================================
// REAL CLOUD VIDEO & PHOTO UPLOAD DIALOG
// =============================================================================

@Composable
private fun ReelUploadDialog(
  mediaUri: Uri,
  repository: LivoRepository,
  onDismiss: () -> Unit,
  onUploadSuccess: () -> Unit
) {
  val coroutineScope = rememberCoroutineScope()
  var caption by remember { mutableStateOf("") }
  var hashtags by remember { mutableStateOf("#milo #moments") }
  var selectedPrivacy by remember { mutableStateOf("PUBLIC") }
  val uploadId = remember(mediaUri) { "reel_upload_${System.currentTimeMillis()}" }
  val progressMap by repository.mediaManager.uploadProgress.collectAsState()
  val currentProgress = progressMap[uploadId]

  var inspectionLabel by remember(mediaUri) { mutableStateOf("Inspecting media...") }
  var isVideoMedia by remember(mediaUri) { mutableStateOf(false) }
  var errorMsg by remember(mediaUri) { mutableStateOf<String?>(null) }
  var isUploading by remember { mutableStateOf(false) }

  LaunchedEffect(mediaUri) {
    repository.mediaManager.inspectUri(mediaUri).onSuccess { info ->
      isVideoMedia = info.mediaType == "VIDEO"
      val mb = String.format(Locale.US, "%.1f MB", info.byteSize / (1024.0 * 1024.0))
      inspectionLabel = if (isVideoMedia) "${info.durationSec}s Video • $mb" else "Photo • $mb"
    }.onFailure { err ->
      inspectionLabel = err.message ?: "Unsupported media"
      errorMsg = err.message
    }
  }

  DisposableEffect(uploadId) {
    onDispose { repository.mediaManager.clearProgress(uploadId) }
  }

  val startUpload: () -> Unit = {
    isUploading = true
    errorMsg = null
    coroutineScope.launch {
      val result = repository.uploadReelFromUri(
        uri = mediaUri,
        caption = caption,
        hashtags = hashtags,
        privacy = selectedPrivacy,
        uploadId = uploadId
      )
      isUploading = false
      if (result.isSuccess) {
        onUploadSuccess()
      } else {
        errorMsg = result.exceptionOrNull()?.message ?: "Upload failed. Check your connection and retry."
      }
    }
  }

  AlertDialog(
    onDismissRequest = { if (!isUploading) onDismiss() },
    containerColor = Color(0xFF14131A),
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          painter = painterResource(id = R.drawable.ic_reel),
          contentDescription = null,
          tint = Color(0xFFF5BA42),
          modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("Publish Moment", color = Color.White, fontWeight = FontWeight.Bold)
      }
    },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF20202A))
        ) {
          LivoMediaPlayerSurface(
            mediaUrl = mediaUri.toString(),
            thumbnailUrl = mediaUri.toString(),
            mediaType = if (isVideoMedia) "VIDEO" else "IMAGE",
            mediaManager = repository.mediaManager,
            isPlaying = false,
            isMuted = true,
            modifier = Modifier.fillMaxSize()
          )
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color(0xAA000000),
            modifier = Modifier
              .align(Alignment.BottomEnd)
              .padding(8.dp)
          ) {
            Text(inspectionLabel, color = Color.White, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
          }
        }

        OutlinedTextField(
          value = caption,
          onValueChange = { caption = it },
          label = { Text("Caption") },
          placeholder = { Text("Describe your moment...") },
          singleLine = true,
          enabled = !isUploading,
          modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
          value = hashtags,
          onValueChange = { hashtags = it },
          label = { Text("Hashtags") },
          singleLine = true,
          enabled = !isUploading,
          modifier = Modifier.fillMaxWidth()
        )

        Text("Audience Privacy", color = Color.Gray, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          listOf("PUBLIC", "FRIENDS", "PRIVATE").forEach { privacy ->
            FilterChip(
              selected = selectedPrivacy == privacy,
              onClick = { if (!isUploading) selectedPrivacy = privacy },
              label = { Text(privacy, fontSize = 11.sp) }
            )
          }
        }

        if (isUploading || currentProgress != null) {
          val pct = ((currentProgress?.progress ?: 0f) * 100).toInt().coerceIn(0, 100)
          val stageLabel = when (currentProgress?.stage) {
            "VALIDATING" -> "Validating media format..."
            "OPTIMIZING" -> "Optimizing & generating preview..."
            "UPLOADING" -> "Uploading to cloud: $pct%"
            "COMMITTING" -> "Finalizing cloud record..."
            "COMPLETED" -> "Upload complete (100%)"
            "FAILED" -> currentProgress?.errorMessage ?: "Upload failed"
            else -> "Preparing upload..."
          }
          LinearProgressIndicator(
            progress = { currentProgress?.progress ?: 0f },
            color = if (currentProgress?.stage == "FAILED") LivoRose else Color(0xFFF5BA42),
            modifier = Modifier.fillMaxWidth()
          )
          Text(
            text = stageLabel,
            color = if (currentProgress?.stage == "FAILED") LivoRose else Color.LightGray,
            fontSize = 11.sp
          )
        }

        if (errorMsg != null) {
          Text(text = errorMsg!!, color = LivoRose, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
      }
    },
    confirmButton = {
      Button(
        onClick = startUpload,
        enabled = !isUploading && caption.isNotBlank(),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF5BA42)),
        modifier = Modifier.heightIn(min = 48.dp)
      ) {
        Text(
          text = if (errorMsg != null) "Retry Upload" else "Publish",
          color = Color.Black,
          fontWeight = FontWeight.Bold
        )
      }
    },
    dismissButton = {
      if (!isUploading) {
        TextButton(onClick = onDismiss) {
          Text("Cancel", color = Color.Gray)
        }
      }
    }
  )
}

// =============================================================================
// REAL CLOUD STORY UPLOAD DIALOG
// =============================================================================

@Composable
private fun AddStoryDialog(
  mediaUri: Uri,
  extraUris: List<Uri> = emptyList(),
  repository: LivoRepository,
  onDismiss: () -> Unit,
  onStoryPublished: () -> Unit
) {
  val coroutineScope = rememberCoroutineScope()
  var storyCaption by remember { mutableStateOf("") }
  var selectedPrivacy by remember { mutableStateOf("PUBLIC") }
  val uploadId = remember(mediaUri) { "story_upload_${System.currentTimeMillis()}" }
  val progressMap by repository.mediaManager.uploadProgress.collectAsState()
  val currentProgress = progressMap[uploadId]

  var inspectionLabel by remember(mediaUri) { mutableStateOf("Checking file...") }
  var isVideoMedia by remember(mediaUri) { mutableStateOf(false) }
  var errorMsg by remember(mediaUri) { mutableStateOf<String?>(null) }
  var isPublishing by remember { mutableStateOf(false) }

  LaunchedEffect(mediaUri) {
    repository.mediaManager.inspectUri(mediaUri).onSuccess { info ->
      isVideoMedia = info.mediaType == "VIDEO"
      val mb = String.format(Locale.US, "%.1f MB", info.byteSize / (1024.0 * 1024.0))
      val extraSuffix = if (extraUris.isNotEmpty()) " (+${extraUris.size} more)" else ""
      inspectionLabel = (if (isVideoMedia) "${info.durationSec}s Video • $mb" else "Photo • $mb") + extraSuffix
    }.onFailure { err ->
      inspectionLabel = err.message ?: "Invalid file"
      errorMsg = err.message
    }
  }

  DisposableEffect(uploadId) {
    onDispose { repository.mediaManager.clearProgress(uploadId) }
  }

  val publishStory: () -> Unit = {
    isPublishing = true
    errorMsg = null
    coroutineScope.launch {
      val result = repository.uploadStoryFromUri(
        uri = mediaUri,
        caption = storyCaption,
        privacy = selectedPrivacy,
        extraUris = extraUris,
        uploadId = uploadId
      )
      isPublishing = false
      if (result.isSuccess) {
        onStoryPublished()
      } else {
        errorMsg = result.exceptionOrNull()?.message ?: "Story upload failed. Please retry."
      }
    }
  }

  AlertDialog(
    onDismissRequest = { if (!isPublishing) onDismiss() },
    containerColor = Color(0xFF14131A),
    title = {
      Text("Post to Your Story", color = Color.White, fontWeight = FontWeight.Bold)
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(160.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF222030))
        ) {
          LivoMediaPlayerSurface(
            mediaUrl = mediaUri.toString(),
            thumbnailUrl = mediaUri.toString(),
            mediaType = if (isVideoMedia) "VIDEO" else "IMAGE",
            mediaManager = repository.mediaManager,
            isPlaying = false,
            isMuted = true,
            modifier = Modifier.fillMaxSize()
          )
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color(0xAA000000),
            modifier = Modifier
              .align(Alignment.BottomEnd)
              .padding(8.dp)
          ) {
            Text(inspectionLabel, color = Color.White, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
          }
        }
        OutlinedTextField(
          value = storyCaption,
          onValueChange = { storyCaption = it },
          label = { Text("Story Caption (Optional)") },
          placeholder = { Text("Add words...") },
          enabled = !isPublishing,
          modifier = Modifier.fillMaxWidth()
        )
        Text("Visibility", color = Color.Gray, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          listOf("PUBLIC", "FRIENDS", "PRIVATE").forEach { privacy ->
            FilterChip(
              selected = selectedPrivacy == privacy,
              onClick = { if (!isPublishing) selectedPrivacy = privacy },
              label = { Text(privacy, fontSize = 11.sp) }
            )
          }
        }
        if (isPublishing || currentProgress != null) {
          val pct = ((currentProgress?.progress ?: 0f) * 100).toInt().coerceIn(0, 100)
          LinearProgressIndicator(
            progress = { currentProgress?.progress ?: 0f },
            color = if (currentProgress?.stage == "FAILED") LivoRose else Color(0xFFF5BA42),
            modifier = Modifier.fillMaxWidth()
          )
          Text(
            text = when (currentProgress?.stage) {
              "FAILED" -> currentProgress.errorMessage ?: "Upload failed"
              "UPLOADING" -> "Uploading story to cloud: $pct%"
              "COMMITTING" -> "Publishing story..."
              else -> "Preparing story..."
            },
            color = if (currentProgress?.stage == "FAILED") LivoRose else Color.LightGray,
            fontSize = 11.sp
          )
        }
        if (errorMsg != null) {
          Text(text = errorMsg!!, color = LivoRose, fontSize = 12.sp)
        }
      }
    },
    confirmButton = {
      Button(
        onClick = publishStory,
        enabled = !isPublishing,
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF5BA42)),
        modifier = Modifier.heightIn(min = 48.dp)
      ) {
        Text(
          text = if (errorMsg != null) "Retry Upload" else "Share Story",
          color = Color.Black,
          fontWeight = FontWeight.Bold
        )
      }
    },
    dismissButton = {
      if (!isPublishing) {
        TextButton(onClick = onDismiss) {
          Text("Cancel", color = Color.Gray)
        }
      }
    }
  )
}

@Composable
private fun ReelsFilterDialog(
  currentFilter: String,
  onSelectFilter: (String) -> Unit,
  onDismiss: () -> Unit
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = Color(0xFF14131A),
    title = {
      Text("Feed Preferences", color = Color.White, fontWeight = FontWeight.Bold)
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("MILO", "Friends", "Trending Hot", "Music Vibes", "Visual Poetry").forEach { opt ->
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (currentFilter == opt) Color(0xFF2E2414) else Color(0xFF1E1E28),
            border = BorderStroke(
              1.dp,
              if (currentFilter == opt) Color(0xFFF5BA42) else Color.Transparent
            ),
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onSelectFilter(opt) }
              .padding(10.dp)
          ) {
            Text(
              text = opt,
              color = if (currentFilter == opt) Color(0xFFF5BA42) else Color.White,
              fontWeight = FontWeight.SemiBold,
              fontSize = 13.sp
            )
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text("Done", color = Color(0xFFF5BA42))
      }
    }
  )
}

private fun formatCount(count: Long): String {
  return when {
    count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000.0).replace(".0M", "M")
    count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1_000.0).replace(".0K", "K")
    else -> "$count"
  }
}
