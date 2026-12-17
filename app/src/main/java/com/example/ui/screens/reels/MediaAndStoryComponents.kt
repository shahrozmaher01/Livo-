package com.example.ui.screens.reels

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.net.Uri
import android.util.Base64
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.model.StoryEntity
import com.example.data.model.UserRole
import com.example.data.remote.cloud.LivoCloudMediaManager
import com.example.data.repository.LivoRepository
import com.example.ui.components.AvatarWithFrame
import com.example.ui.components.LivoMediaImage
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun createCameraTempUri(context: Context, isVideo: Boolean): Uri {
  val ext = if (isVideo) "mp4" else "jpg"
  val file = File(context.cacheDir, "livo_capture_${System.currentTimeMillis()}.$ext")
  return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

@Composable
fun rememberDecodedDataBitmap(dataUriOrBase64: String?): Bitmap? {
  val state by produceState<Bitmap?>(initialValue = null, key1 = dataUriOrBase64) {
    value = withContext(Dispatchers.IO) {
      if (dataUriOrBase64.isNullOrBlank()) return@withContext null
      runCatching {
        val raw = if (dataUriOrBase64.contains("base64,")) {
          dataUriOrBase64.substringAfter("base64,")
        } else {
          dataUriOrBase64
        }
        val bytes = Base64.decode(raw, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
      }.getOrNull()
    }
  }
  return state
}

@Composable
fun LivoMediaThumbnailImage(
  thumbnailUrl: String,
  fallbackDrawableName: String = "",
  contentDescription: String?,
  modifier: Modifier = Modifier,
  contentScale: ContentScale = ContentScale.Crop
) {
  val decodedBmp = rememberDecodedDataBitmap(
    if (thumbnailUrl.startsWith("data:image") || thumbnailUrl.length > 100 && !thumbnailUrl.startsWith("http") && !thumbnailUrl.startsWith("content://")) {
      thumbnailUrl
    } else null
  )

  when {
    decodedBmp != null -> {
      Image(
        bitmap = decodedBmp.asImageBitmap(),
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier
      )
    }
    thumbnailUrl.startsWith("http") || thumbnailUrl.startsWith("content://") || thumbnailUrl.startsWith("file://") || thumbnailUrl.startsWith("livo-media://") -> {
      LivoMediaImage(
        model = thumbnailUrl,
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier
      )
    }
    fallbackDrawableName.isNotBlank() -> {
      val resId = when (fallbackDrawableName) {
        "story_avatar_daisy" -> R.drawable.story_avatar_daisy
        "story_avatar_butterfly" -> R.drawable.story_avatar_butterfly
        "reel_thumb_silence" -> R.drawable.reel_thumb_silence
        "reel_thumb_music" -> R.drawable.reel_thumb_music
        "reel_thumb_friendship" -> R.drawable.reel_thumb_friendship
        "reel_thumb_dreams" -> R.drawable.reel_thumb_dreams
        else -> R.drawable.reel_bg_dreamer_girl
      }
      Image(
        painter = painterResource(id = resId),
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier
      )
    }
    else -> {
      Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.background(
          Brush.linearGradient(listOf(Color(0xFF131936), Color(0xFF1F1135)))
        )
      ) {
        Icon(
          imageVector = Icons.Default.Movie,
          contentDescription = contentDescription,
          tint = LivoGold.copy(alpha = 0.7f),
          modifier = Modifier.size(34.dp)
        )
      }
    }
  }
}

@Composable
fun LivoMediaPlayerSurface(
  mediaUrl: String,
  thumbnailUrl: String,
  mediaType: String,
  mediaManager: LivoCloudMediaManager,
  isPlaying: Boolean,
  isMuted: Boolean,
  fallbackDrawableName: String = "",
  modifier: Modifier = Modifier
) {
  var playableFile by remember(mediaUrl) { mutableStateOf<File?>(null) }
  var isResolving by remember(mediaUrl) { mutableStateOf(mediaUrl.startsWith("livo-media://")) }
  var playerRef by remember { mutableStateOf<MediaPlayer?>(null) }

  LaunchedEffect(mediaUrl, mediaType) {
    if (mediaUrl.startsWith("livo-media://") || mediaUrl.startsWith("file://")) {
      isResolving = true
      playableFile = mediaManager.resolvePlayableFile(mediaUrl, mediaType)
      isResolving = false
    } else {
      playableFile = null
      isResolving = false
    }
  }

  LaunchedEffect(isMuted, playerRef) {
    val vol = if (isMuted) 0f else 1f
    runCatching { playerRef?.setVolume(vol, vol) }
  }

  Box(modifier = modifier.background(Color.Black)) {
    LivoMediaThumbnailImage(
      thumbnailUrl = thumbnailUrl,
      fallbackDrawableName = fallbackDrawableName,
      contentDescription = null,
      modifier = Modifier.fillMaxSize()
    )

    val resolvedUri: Uri? = remember(playableFile, mediaUrl) {
      when {
        playableFile != null -> Uri.fromFile(playableFile)
        mediaUrl.startsWith("content://") || mediaUrl.startsWith("http") -> Uri.parse(mediaUrl)
        else -> null
      }
    }

    if (mediaType.equals("VIDEO", ignoreCase = true) && resolvedUri != null) {
      AndroidView(
        factory = { ctx ->
          VideoView(ctx).apply {
            setVideoURI(resolvedUri)
            setOnPreparedListener { mp ->
              mp.isLooping = true
              val vol = if (isMuted) 0f else 1f
              mp.setVolume(vol, vol)
              playerRef = mp
              if (isPlaying) start()
            }
            setOnErrorListener { _, _, _ -> true }
          }
        },
        update = { view ->
          val currentTag = view.tag as? String
          val uriStr = resolvedUri.toString()
          if (currentTag != uriStr) {
            view.tag = uriStr
            view.setVideoURI(resolvedUri)
          }
          if (isPlaying && !view.isPlaying) {
            runCatching { view.start() }
          } else if (!isPlaying && view.isPlaying) {
            runCatching { view.pause() }
          }
        },
        modifier = Modifier.fillMaxSize()
      )
    } else if (resolvedUri != null || mediaUrl.startsWith("data:image/")) {
      LivoMediaImage(
        model = resolvedUri?.toString() ?: mediaUrl,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )
    }

    if (isResolving) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .fillMaxSize()
          .background(Color.Black.copy(alpha = 0.28f))
      ) {
        CircularProgressIndicator(
          color = LivoGold,
          strokeWidth = 2.5.dp,
          modifier = Modifier.size(32.dp)
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryViewerDialog(
  stories: List<StoryEntity>,
  initialStoryId: String,
  repository: LivoRepository,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val startIdx = remember(stories, initialStoryId) {
    stories.indexOfFirst { it.id == initialStoryId }.coerceAtLeast(0)
  }
  var currentIndex by remember { mutableStateOf(startIdx) }
  val activeStory = stories.getOrNull(currentIndex)
  if (activeStory == null) {
    LaunchedEffect(Unit) { onDismiss() }
    return
  }

  var isPaused by remember { mutableStateOf(false) }
  var isMuted by remember { mutableStateOf(false) }
  var progress by remember(activeStory.id) { mutableStateOf(0f) }
  var replyText by remember { mutableStateOf("") }
  var showInteractionsSheet by remember { mutableStateOf(false) }
  val interactions by repository.observeStoryInteractions(activeStory.id).collectAsState(initial = emptyList())
  val likedStoryIds by repository.observeLikedStoryIds().collectAsState(initial = emptySet())
  val isStoryLiked = activeStory.id in likedStoryIds

  LaunchedEffect(activeStory.id) {
    repository.markStoryViewed(activeStory.id)
  }

  LaunchedEffect(activeStory.id, isPaused, showInteractionsSheet) {
    val durationMs = (activeStory.durationSec.coerceIn(5, 60) * 1000L)
    val stepMs = 50L
    val increment = stepMs.toFloat() / durationMs.toFloat()
    while (progress < 1f) {
      delay(stepMs)
      if (!isPaused && !showInteractionsSheet) {
        progress += increment
      }
    }
    if (currentIndex < stories.lastIndex) {
      currentIndex++
    } else {
      onDismiss()
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color.Black)
        .systemBarsPadding()
        .imePadding()
    ) {
      // Tap / Hold navigation overlay
      LivoMediaPlayerSurface(
        mediaUrl = activeStory.mediaUrl,
        thumbnailUrl = activeStory.thumbnailUrl,
        mediaType = activeStory.mediaType,
        mediaManager = repository.mediaManager,
        isPlaying = !isPaused && !showInteractionsSheet,
        isMuted = isMuted,
        fallbackDrawableName = activeStory.mediaDrawableName,
        modifier = Modifier
          .fillMaxSize()
          .pointerInput(activeStory.id, currentIndex, stories.size) {
            detectTapGestures(
              onPress = {
                isPaused = true
                tryAwaitRelease()
                isPaused = false
              },
              onTap = { offset ->
                if (offset.x < size.width * 0.30f) {
                  if (currentIndex > 0) currentIndex-- else progress = 0f
                } else {
                  if (currentIndex < stories.lastIndex) currentIndex++ else onDismiss()
                }
              }
            )
          }
      )

      // Top & Bottom Scrim
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(140.dp)
          .align(Alignment.TopCenter)
          .background(Brush.verticalGradient(listOf(Color(0xBB000000), Color.Transparent)))
      )
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(230.dp)
          .align(Alignment.BottomCenter)
          .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xDD000000))))
      )

      // Top Segment Progress Bars + Author Header
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .align(Alignment.TopCenter)
          .padding(horizontal = 12.dp, vertical = 10.dp)
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          stories.forEachIndexed { idx, _ ->
            val segProg = when {
              idx < currentIndex -> 1f
              idx == currentIndex -> progress.coerceIn(0f, 1f)
              else -> 0f
            }
            LinearProgressIndicator(
              progress = { segProg },
              color = Color.White,
              trackColor = Color.White.copy(alpha = 0.30f),
              modifier = Modifier
                .weight(1f)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
            )
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            AvatarWithFrame(avatarUrl = activeStory.userAvatar, size = 36.dp)
            Spacer(modifier = Modifier.width(8.dp))
            Column {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                  text = activeStory.userName,
                  color = Color.White,
                  fontWeight = FontWeight.Bold,
                  fontSize = 14.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                  shape = RoundedCornerShape(6.dp),
                  color = Color.White.copy(alpha = 0.16f)
                ) {
                  Text(
                    text = activeStory.privacy,
                    color = LivoGold,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                  )
                }
              }
              val timeStr = remember(activeStory.createdAt) {
                SimpleDateFormat("h:mm a", Locale.US).format(Date(activeStory.createdAt))
              }
              Text(text = timeStr, color = Color.LightGray, fontSize = 11.sp)
            }
          }

          Row(verticalAlignment = Alignment.CenterVertically) {
            if (activeStory.mediaType.equals("VIDEO", ignoreCase = true)) {
              IconButton(
                onClick = { isMuted = !isMuted },
                modifier = Modifier.size(48.dp).testTag("story_mute_button")
              ) {
                Icon(
                  imageVector = if (isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                  contentDescription = "Toggle Sound",
                  tint = Color.White
                )
              }
            }
            val canDelete = activeStory.userId == currentUser?.id ||
              currentUser?.role == UserRole.OFFICIAL ||
              currentUser?.role == UserRole.SUPER_ADMIN
            if (canDelete) {
              IconButton(
                onClick = {
                  scope.launch {
                    val res = repository.deleteStory(activeStory.id)
                    if (res.isSuccess) {
                      Toast.makeText(context, "Story deleted", Toast.LENGTH_SHORT).show()
                      onDismiss()
                    } else {
                      Toast.makeText(context, res.exceptionOrNull()?.message ?: "Delete failed", Toast.LENGTH_SHORT).show()
                    }
                  }
                },
                modifier = Modifier.size(48.dp).testTag("story_delete_button")
              ) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Story", tint = LivoRose)
              }
            }
            IconButton(
              onClick = onDismiss,
              modifier = Modifier.size(48.dp).testTag("story_close_button")
            ) {
              Icon(Icons.Default.Close, contentDescription = "Close Story", tint = Color.White)
            }
          }
        }
      }

      // Bottom Caption, Reactions, Like, Activity Pill & Comment Bar
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .align(Alignment.BottomCenter)
          .padding(horizontal = 14.dp, vertical = 14.dp)
      ) {
        if (activeStory.caption.isNotBlank()) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color.Black.copy(alpha = 0.6f)
          ) {
            Text(
              text = activeStory.caption,
              color = Color.White,
              fontSize = 13.sp,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
              shape = RoundedCornerShape(20.dp),
              color = Color.White.copy(alpha = 0.14f),
              modifier = Modifier
                .clickable { showInteractionsSheet = true }
                .testTag("story_viewers_pill")
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
              ) {
                Icon(Icons.Default.Visibility, contentDescription = "Viewers", tint = Color.White, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                  text = "${maxOf(activeStory.viewsCount, interactions.count { it.interactionType == "VIEW" })} views",
                  color = Color.White,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.SemiBold
                )
              }
            }

            Surface(
              shape = RoundedCornerShape(20.dp),
              color = Color.White.copy(alpha = 0.14f),
              modifier = Modifier
                .clickable { showInteractionsSheet = true }
                .testTag("story_comments_pill")
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
              ) {
                Icon(Icons.Default.ChatBubbleOutline, contentDescription = "Comments", tint = Color.White, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                val cCount = maxOf(activeStory.commentsCount, interactions.count { it.interactionType == "COMMENT" || it.interactionType == "REPLY" })
                Text(
                  text = "$cCount",
                  color = Color.White,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.SemiBold
                )
              }
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
              shape = RoundedCornerShape(20.dp),
              color = if (isStoryLiked) Color(0xFFF43F5E).copy(alpha = 0.25f) else Color.White.copy(alpha = 0.14f),
              border = if (isStoryLiked) BorderStroke(1.dp, Color(0xFFF43F5E)) else null,
              modifier = Modifier
                .clickable {
                  scope.launch { repository.toggleLikeStory(activeStory.id) }
                }
                .testTag("story_like_button")
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
              ) {
                Icon(
                  imageVector = if (isStoryLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                  contentDescription = "Like Story",
                  tint = if (isStoryLiked) Color(0xFFF43F5E) else Color.White,
                  modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = "${activeStory.reactionsCount}",
                  color = Color.White,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold
                )
              }
            }

            listOf("🔥", "👏", "😍").forEach { emoji ->
              Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.14f),
                modifier = Modifier
                  .size(36.dp)
                  .clickable {
                    scope.launch {
                      repository.recordStoryInteraction(activeStory.id, "REACTION", emoji)
                      Toast.makeText(context, "Reacted $emoji", Toast.LENGTH_SHORT).show()
                    }
                  }
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Text(emoji, fontSize = 16.sp)
                }
              }
            }
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth()
        ) {
          OutlinedTextField(
            value = replyText,
            onValueChange = { replyText = it },
            placeholder = { Text("Comment on ${activeStory.userName}'s story...", color = Color.LightGray, fontSize = 13.sp) },
            singleLine = true,
            shape = RoundedCornerShape(22.dp),
            colors = OutlinedTextFieldDefaults.colors(
              focusedContainerColor = Color.White.copy(alpha = 0.12f),
              unfocusedContainerColor = Color.White.copy(alpha = 0.10f),
              focusedBorderColor = LivoGold,
              unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
              focusedTextColor = Color.White,
              unfocusedTextColor = Color.White
            ),
            modifier = Modifier.weight(1f).testTag("story_comment_input")
          )
          Spacer(modifier = Modifier.width(8.dp))
          IconButton(
            onClick = {
              if (replyText.isNotBlank()) {
                val txt = replyText.trim()
                replyText = ""
                scope.launch {
                  repository.recordStoryInteraction(activeStory.id, "COMMENT", txt)
                  Toast.makeText(context, "Comment posted!", Toast.LENGTH_SHORT).show()
                }
              }
            },
            enabled = replyText.isNotBlank(),
            modifier = Modifier
              .size(48.dp)
              .clip(CircleShape)
              .background(if (replyText.isNotBlank()) LivoGold else Color.White.copy(alpha = 0.15f))
              .testTag("story_reply_send_button")
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Send,
              contentDescription = "Post Comment",
              tint = if (replyText.isNotBlank()) Color.Black else Color.Gray
            )
          }
        }
      }
    }

    if (showInteractionsSheet) {
      var sheetComment by remember { mutableStateOf("") }
      ModalBottomSheet(
        onDismissRequest = { showInteractionsSheet = false },
        containerColor = DarkSurfaceElevated,
        contentColor = Color.White
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 240.dp, max = 460.dp)
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
          Text(
            text = "Story Likes, Comments & Views (${interactions.size})",
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp
          )
          Spacer(modifier = Modifier.height(10.dp))
          if (interactions.isEmpty()) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f).fillMaxWidth()) {
              Text("No activity recorded yet.", color = TextTertiary, fontSize = 13.sp)
            }
          } else {
            LazyColumn(
              verticalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.weight(1f)
            ) {
              items(interactions, key = { it.id }) { item ->
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.fillMaxWidth()
                ) {
                  AvatarWithFrame(avatarUrl = item.actorAvatar, size = 34.dp)
                  Spacer(modifier = Modifier.width(10.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(item.actorName, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    val label = when (item.interactionType) {
                      "LIKE" -> "Liked story ❤️"
                      "REACTION" -> "Reacted ${item.payload}"
                      "COMMENT" -> item.payload
                      "REPLY" -> "Reply: ${item.payload}"
                      else -> "Viewed story"
                    }
                    Text(
                      text = label,
                      color = when (item.interactionType) {
                        "VIEW" -> TextTertiary
                        "COMMENT", "REPLY" -> Color.White
                        else -> LivoGold
                      },
                      fontSize = 12.sp
                    )
                  }
                  if (item.interactionType == "COMMENT" || item.interactionType == "REPLY") {
                    TextButton(onClick = { sheetComment = "@${item.actorName} " }) {
                      Text("Reply", color = LivoCyan, fontSize = 11.sp)
                    }
                  }
                }
              }
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
              value = sheetComment,
              onValueChange = { sheetComment = it },
              placeholder = { Text("Write a comment or reply...", fontSize = 12.sp) },
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(
              onClick = {
                val txt = sheetComment.trim()
                if (txt.isNotBlank()) {
                  val type = if (txt.startsWith("@")) "REPLY" else "COMMENT"
                  sheetComment = ""
                  scope.launch { repository.recordStoryInteraction(activeStory.id, type, txt) }
                }
              },
              enabled = sheetComment.isNotBlank(),
              modifier = Modifier.size(48.dp)
            ) {
              Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = LivoGold)
            }
          }
        }
      }
    }
  }
}
