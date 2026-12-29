package com.example.ui.screens.vip

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.DrawableRes
import androidx.annotation.OptIn
import androidx.annotation.RawRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.RawResourceDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R

/**
 * Per-VIP-tier bundled visual & audio/video media resources extracted from the
 * official reference reels for all 7 tiers:
 * VIP 1 (Fire Gold Dragon), VIP 2 (Frost Ice Dragon), VIP 3 (Emerald Jade
 * Dragon), VIP 4 (Royal Lightning Dragon), VIP 5 (Molten Fire Dragon),
 * VIP 6 (Crimson Flame Dragon), and VIP 7 (Imperial Violet Hydra Dragon).
 */
data class VipTierMedia(
  val level: Int,
  val hasDedicatedAssets: Boolean,
  val applyColorTint: Boolean,
  @DrawableRes val heroBgRes: Int,
  @RawRes val rideVideoRes: Int,
  @DrawableRes val rideThumbRes: Int,
  @DrawableRes val badgeRes: Int,
  @DrawableRes val avatarFrameRes: Int,
  @DrawableRes val profileCardRes: Int,
  @DrawableRes val chatBubbleRes: Int,
  @DrawableRes val tagRes: Int,
  @DrawableRes val voiceWaveRes: Int
)

fun vipTierMediaFor(level: Int): VipTierMedia = when (level.coerceIn(1, 7)) {
  7 -> VipTierMedia(
    level = 7,
    hasDedicatedAssets = true,
    applyColorTint = false,
    heroBgRes = R.drawable.vip7_hero_bg,
    rideVideoRes = R.raw.vip7_ride,
    rideThumbRes = R.drawable.vip7_ride_thumb,
    badgeRes = R.drawable.vip7_badge,
    avatarFrameRes = R.drawable.vip7_avatar_frame,
    profileCardRes = R.drawable.vip7_profile_card,
    chatBubbleRes = R.drawable.vip7_chat_bubble,
    tagRes = R.drawable.vip7_tag,
    voiceWaveRes = R.drawable.vip7_voice_wave
  )
  6 -> VipTierMedia(
    level = 6,
    hasDedicatedAssets = true,
    applyColorTint = false,
    heroBgRes = R.drawable.vip6_hero_bg,
    rideVideoRes = R.raw.vip6_ride,
    rideThumbRes = R.drawable.vip6_ride_thumb,
    badgeRes = R.drawable.vip6_badge,
    avatarFrameRes = R.drawable.vip6_avatar_frame,
    profileCardRes = R.drawable.vip6_profile_card,
    chatBubbleRes = R.drawable.vip6_chat_bubble,
    tagRes = R.drawable.vip6_tag,
    voiceWaveRes = R.drawable.vip6_voice_wave
  )
  5 -> VipTierMedia(
    level = 5,
    hasDedicatedAssets = true,
    applyColorTint = false,
    heroBgRes = R.drawable.vip5_hero_bg,
    rideVideoRes = R.raw.vip5_ride,
    rideThumbRes = R.drawable.vip5_ride_thumb,
    badgeRes = R.drawable.vip5_badge,
    avatarFrameRes = R.drawable.vip5_avatar_frame,
    profileCardRes = R.drawable.vip5_profile_card,
    chatBubbleRes = R.drawable.vip5_chat_bubble,
    tagRes = R.drawable.vip5_tag,
    voiceWaveRes = R.drawable.vip5_voice_wave
  )
  4 -> VipTierMedia(
    level = 4,
    hasDedicatedAssets = true,
    applyColorTint = false,
    heroBgRes = R.drawable.vip4_hero_bg,
    rideVideoRes = R.raw.vip4_ride,
    rideThumbRes = R.drawable.vip4_ride_thumb,
    badgeRes = R.drawable.vip4_badge,
    avatarFrameRes = R.drawable.vip4_avatar_frame,
    profileCardRes = R.drawable.vip4_profile_card,
    chatBubbleRes = R.drawable.vip4_chat_bubble,
    tagRes = R.drawable.vip4_tag,
    voiceWaveRes = R.drawable.vip4_voice_wave
  )
  3 -> VipTierMedia(
    level = 3,
    hasDedicatedAssets = true,
    applyColorTint = false,
    heroBgRes = R.drawable.vip3_hero_bg,
    rideVideoRes = R.raw.vip3_ride,
    rideThumbRes = R.drawable.vip3_ride_thumb,
    badgeRes = R.drawable.vip3_badge,
    avatarFrameRes = R.drawable.vip3_avatar_frame,
    profileCardRes = R.drawable.vip3_profile_card,
    chatBubbleRes = R.drawable.vip3_chat_bubble,
    tagRes = R.drawable.vip3_tag,
    voiceWaveRes = R.drawable.vip3_voice_wave
  )
  2 -> VipTierMedia(
    level = 2,
    hasDedicatedAssets = true,
    applyColorTint = false,
    heroBgRes = R.drawable.vip2_hero_bg,
    rideVideoRes = R.raw.vip2_ride,
    rideThumbRes = R.drawable.vip2_ride_thumb,
    badgeRes = R.drawable.vip2_badge,
    avatarFrameRes = R.drawable.vip2_avatar_frame,
    profileCardRes = R.drawable.vip2_profile_card,
    chatBubbleRes = R.drawable.vip2_chat_bubble,
    tagRes = R.drawable.vip2_tag,
    voiceWaveRes = R.drawable.vip2_voice_wave
  )
  1 -> VipTierMedia(
    level = 1,
    hasDedicatedAssets = true,
    applyColorTint = false,
    heroBgRes = R.drawable.vip1_hero_bg,
    rideVideoRes = R.raw.vip1_ride,
    rideThumbRes = R.drawable.vip1_ride_thumb,
    badgeRes = R.drawable.vip1_badge,
    avatarFrameRes = R.drawable.vip1_avatar_frame,
    profileCardRes = R.drawable.vip1_profile_card,
    chatBubbleRes = R.drawable.vip1_chat_bubble,
    tagRes = R.drawable.vip1_tag,
    voiceWaveRes = R.drawable.vip1_voice_wave
  )
  else -> VipTierMedia(
    level = level.coerceIn(1, 7),
    hasDedicatedAssets = false,
    applyColorTint = true,
    heroBgRes = R.drawable.vip1_hero_bg,
    rideVideoRes = R.raw.vip1_ride,
    rideThumbRes = R.drawable.vip1_ride_thumb,
    badgeRes = R.drawable.vip1_badge,
    avatarFrameRes = R.drawable.vip1_avatar_frame,
    profileCardRes = R.drawable.vip1_profile_card,
    chatBubbleRes = R.drawable.vip1_chat_bubble,
    tagRes = R.drawable.vip1_tag,
    voiceWaveRes = R.drawable.vip1_voice_wave
  )
}

/**
 * Reusable Media3 ExoPlayer surface for bundled VIP raw MP4 reels (supports both
 * muted background looping on the VIP hero stage and full-screen Ride playback
 * with original roaring dragon audio).
 */
@OptIn(UnstableApi::class)
@Composable
fun VipVideoPlayer(
  @RawRes rawResId: Int,
  muted: Boolean,
  repeat: Boolean,
  modifier: Modifier = Modifier,
  replaySignal: Int = 0,
  onReadyChanged: (Boolean) -> Unit = {},
  onPlaybackEnded: () -> Unit = {}
) {
  if (LocalInspectionMode.current) return

  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val currentOnReady by rememberUpdatedState(onReadyChanged)
  val currentOnEnded by rememberUpdatedState(onPlaybackEnded)

  val exoPlayer = remember(rawResId, muted, repeat) {
    ExoPlayer.Builder(context).build().apply {
      val audioAttrs = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(if (muted) C.AUDIO_CONTENT_TYPE_MOVIE else C.AUDIO_CONTENT_TYPE_SONIFICATION)
        .build()
      setAudioAttributes(audioAttrs, !muted)
      volume = if (muted) 0f else 1f
      repeatMode = if (repeat) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
      val uri = RawResourceDataSource.buildRawResourceUri(rawResId)
      setMediaItem(MediaItem.fromUri(uri))
      playWhenReady = true
      prepare()
    }
  }

  LaunchedEffect(replaySignal) {
    if (replaySignal > 0) {
      exoPlayer.seekTo(0L)
      exoPlayer.playWhenReady = true
      exoPlayer.play()
    }
  }

  DisposableEffect(exoPlayer, lifecycleOwner) {
    val playerListener = object : Player.Listener {
      override fun onPlaybackStateChanged(playbackState: Int) {
        when (playbackState) {
          Player.STATE_READY -> currentOnReady(true)
          Player.STATE_BUFFERING -> currentOnReady(false)
          Player.STATE_ENDED -> {
            currentOnReady(true)
            if (!repeat) currentOnEnded()
          }
          else -> Unit
        }
      }

      override fun onRenderedFirstFrame() {
        currentOnReady(true)
      }
    }
    exoPlayer.addListener(playerListener)

    val lifecycleObserver = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> exoPlayer.pause()
        Lifecycle.Event.ON_RESUME -> {
          if (exoPlayer.playbackState != Player.STATE_ENDED) {
            exoPlayer.play()
          }
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

    onDispose {
      lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
      exoPlayer.removeListener(playerListener)
      exoPlayer.release()
    }
  }

  AndroidView(
    factory = { ctx ->
      PlayerView(ctx).apply {
        useController = false
        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
        setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
        layoutParams = FrameLayout.LayoutParams(
          ViewGroup.LayoutParams.MATCH_PARENT,
          ViewGroup.LayoutParams.MATCH_PARENT
        )
        player = exoPlayer
      }
    },
    update = { playerView ->
      if (playerView.player !== exoPlayer) {
        playerView.player = exoPlayer
      }
      exoPlayer.volume = if (muted) 0f else 1f
      exoPlayer.repeatMode = if (repeat) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
    },
    modifier = modifier
  )
}
