package com.example.ui.screens.arcade

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.arcade.*
import com.example.data.model.UserEntity
import com.example.ui.components.UserAvatar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

private data class ActiveFish(
  val id: Int,
  val spec: OceanFishSpec,
  val xNorm: Float,
  val yNorm: Float,
  val dir: Float, // +1 right, -1 left
  val phase: Float
)

private data class NetEffect(
  val xNorm: Float,
  val yNorm: Float,
  val life: Float, // 1..0
  val hitLabel: String = ""
)

@Composable
fun LivoOceanHuntGameScreen(
  currentUser: UserEntity?,
  roomScopeId: String,
  onBack: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val repo = remember(context) { LivoArcadeGamesRepository.get(context) }
  val sound = remember { ArcadeSoundManager() }
  DisposableEffect(Unit) { onDispose { sound.release() } }

  val configs by repo.configs.collectAsState()
  val config = configs[ArcadeGameId.OCEAN_HUNT.id] ?: repo.configFor(ArcadeGameId.OCEAN_HUNT)
  val isConnected by repo.isConnected.collectAsState()
  val roundHistory by repo.observeHistory(ArcadeGameId.OCEAN_HUNT).collectAsState()
  val leaderboard by repo.observeLeaderboard(ArcadeGameId.OCEAN_HUNT).collectAsState()
  val playerHistory by repo.observePlayerHistory(ArcadeGameId.OCEAN_HUNT, currentUser?.id.orEmpty()).collectAsState()
  val sfxOn by sound.sfxEnabled.collectAsState()
  val musicOn by sound.musicEnabled.collectAsState()

  var isLoaded by remember { mutableStateOf(false) }
  var showHistory by remember { mutableStateOf(false) }
  var showLeaderboard by remember { mutableStateOf(false) }
  var showHelp by remember { mutableStateOf(false) }

  var isPlaying by remember { mutableStateOf(false) }
  var sessionScore by remember { mutableIntStateOf(0) }
  var capturesCount by remember { mutableIntStateOf(0) }
  var timeLeftSec by remember { mutableIntStateOf(config.roundDurationSeconds) }
  var targetLock by remember { mutableStateOf(false) }
  var aimSensitivity by remember { mutableFloatStateOf(0.11f) }
  var animationsEnabled by remember { mutableStateOf(config.animationsEnabled) }
  var fishes by remember { mutableStateOf<List<ActiveFish>>(emptyList()) }
  var netEffects by remember { mutableStateOf<List<NetEffect>>(emptyList()) }
  var waveTick by remember { mutableFloatStateOf(0f) }

  val bubbles = remember { List(24) { Triple(Random.nextFloat(), Random.nextFloat(), 3f + Random.nextFloat() * 7f) } }

  fun spawnFish(id: Int): ActiveFish {
    val spec = LivoOceanHuntCatalog.pickRandom()
    val fromLeft = Random.nextBoolean()
    return ActiveFish(
      id = id,
      spec = spec,
      xNorm = if (fromLeft) -0.08f else 1.08f,
      yNorm = 0.14f + Random.nextFloat() * 0.68f,
      dir = if (fromLeft) 1f else -1f,
      phase = Random.nextFloat() * 6.28f
    )
  }

  fun startHunt() {
    sound.playRoundStart()
    sessionScore = 0
    capturesCount = 0
    timeLeftSec = config.roundDurationSeconds
    netEffects = emptyList()
    fishes = (1..10).map { idx ->
      spawnFish(idx).copy(xNorm = 0.12f + Random.nextFloat() * 0.76f)
    }
    isPlaying = true
  }

  fun castNetAt(tapXNorm: Float, tapYNorm: Float) {
    if (!isPlaying) return
    val hitRadius = aimSensitivity
    val hitFish = fishes
      .filter { f -> hypot(f.xNorm - tapXNorm, f.yNorm - tapYNorm) <= hitRadius }
      .maxByOrNull { it.spec.scoreValue }

    if (hitFish != null) {
      sound.playSplashCapture()
      sessionScore += hitFish.spec.scoreValue
      capturesCount += 1
      fishes = fishes.filterNot { it.id == hitFish.id } + spawnFish(hitFish.id + 100)
      netEffects = netEffects + NetEffect(hitFish.xNorm, hitFish.yNorm, 1f, "+${hitFish.spec.scoreValue}")
    } else {
      sound.playClick()
      netEffects = netEffects + NetEffect(tapXNorm, tapYNorm, 0.85f, "")
    }
  }

  // Continuously moving fish + bubbles + countdown
  LaunchedEffect(isPlaying) {
    if (!isPlaying) return@LaunchedEffect
    var nextId = 500
    val startMs = System.currentTimeMillis()
    while (isPlaying) {
      val elapsed = ((System.currentTimeMillis() - startMs) / 1000L).toInt()
      timeLeftSec = (config.roundDurationSeconds - elapsed).coerceAtLeast(0)
      waveTick += 0.08f

      val updated = fishes.mapNotNull { f ->
        val dx = f.dir * (f.spec.speedPxPerSec / 18_000f)
        val dy = sin(waveTick + f.phase) * 0.0025f
        val nx = f.xNorm + dx
        if (nx < -0.15f || nx > 1.15f) null
        else f.copy(xNorm = nx, yNorm = (f.yNorm + dy).coerceIn(0.12f, 0.84f))
      }.toMutableList()
      while (updated.size < 10) {
        updated.add(spawnFish(nextId++))
      }
      fishes = updated
      netEffects = netEffects.mapNotNull { e ->
        val nl = e.life - 0.08f
        if (nl <= 0f) null else e.copy(life = nl)
      }

      if (timeLeftSec <= 0) {
        isPlaying = false
        sound.playWinFanfare()
        currentUser?.let { me ->
          scope.launch {
            repo.submitSkillGameResult(
              gameId = ArcadeGameId.OCEAN_HUNT,
              user = me,
              rawScore = sessionScore,
              durationSec = config.roundDurationSeconds,
              status = "COMPLETED",
              selectionSummary = "$capturesCount fish captured"
            )
          }
        }
        break
      }
      delay(40L)
    }
  }

  if (!config.isEnabled || config.maintenanceMode) {
    ArcadeMaintenanceView(
      displayName = config.displayName,
      message = if (config.maintenanceMode) "Ocean Hunt is under maintenance." else "This game is currently disabled by Official Panel.",
      onBack = onBack
    )
    return
  }

  if (!isLoaded) {
    ArcadeLoadingScreen(ArcadeGameId.OCEAN_HUNT, config.displayName) { isLoaded = true }
    return
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(Brush.verticalGradient(listOf(Color(0xFF04223B), Color(0xFF031426), Color(0xFF020B17))))
      .navigationBarsPadding()
      .testTag("livo_ocean_hunt_screen")
  ) {
    ArcadeTopBar(
      title = config.displayName,
      roundId = "${timeLeftSec}s LEFT",
      isConnected = isConnected,
      sfxEnabled = sfxOn && config.soundEnabled,
      musicEnabled = musicOn && config.musicEnabled,
      onBack = onBack,
      onToggleSfx = { sound.toggleSfx() },
      onToggleMusic = { sound.toggleMusic() },
      onShowHistory = { showHistory = true },
      onShowLeaderboard = if (config.leaderboardEnabled) ({ showLeaderboard = true }) else null,
      onShowHelp = { showHelp = true }
    )

    // Top Arena Info Strip
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        UserAvatar(photoUrl = currentUser?.avatarUrl.orEmpty(), size = 30.dp)
        Column {
          Text(currentUser?.nickname ?: "Diver", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
          Text("Caught: $capturesCount • ID ${currentUser?.livoId ?: 0}", color = Color(0xFF7DD3FC), fontSize = 9.5.sp)
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        FilterChip(
          selected = targetLock,
          onClick = { targetLock = !targetLock },
          label = { Text(if (targetLock) "Lock ON" else "Lock", fontSize = 10.sp) },
          leadingIcon = { Icon(Icons.Default.GpsFixed, contentDescription = null, modifier = Modifier.size(14.dp)) },
          modifier = Modifier.defaultMinSize(minHeight = 40.dp)
        )
        Text("$sessionScore pts", color = ArcadePalette.GoldBright, fontWeight = FontWeight.Black, fontSize = 15.sp)
      }
    }

    // 3D-Style Underwater Arena
    Box(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .padding(horizontal = 10.dp)
        .clip(RoundedCornerShape(18.dp))
        .border(1.2.dp, Color(0xFF38BDF8).copy(alpha = 0.5f), RoundedCornerShape(18.dp))
        .pointerInput(isPlaying, aimSensitivity) {
          detectTapGestures { offset ->
            if (isPlaying) {
              castNetAt(
                (offset.x / size.width.toFloat()).coerceIn(0f, 1f),
                (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
              )
            }
          }
        }
    ) {
      Canvas(modifier = Modifier.fillMaxSize().testTag("ocean_hunt_canvas")) {
        val w = size.width
        val h = size.height

        drawRect(
          brush = Brush.verticalGradient(
            listOf(Color(0xFF0A4A7A), Color(0xFF062C4E), Color(0xFF03172C))
          )
        )

        // Sunlit caustic rays
        for (i in 0..4) {
          val rx = w * (0.12f + i * 0.2f) + sin(waveTick * 0.5f + i) * 18f
          val ray = Path().apply {
            moveTo(rx - 22f, 0f)
            lineTo(rx + 28f, 0f)
            lineTo(rx + 90f, h * 0.85f)
            lineTo(rx - 60f, h * 0.85f)
            close()
          }
          drawPath(ray, color = Color(0xFF7DD3FC).copy(alpha = 0.08f))
        }

        // Sunken ship silhouette & treasure chest
        drawRect(Color(0xFF020C18), Offset(w * 0.08f, h * 0.80f), Size(w * 0.34f, h * 0.14f))
        drawRect(Color(0xFF78350F), Offset(w * 0.72f, h * 0.84f), Size(w * 0.14f, h * 0.10f))
        drawRect(ArcadePalette.Gold, Offset(w * 0.72f, h * 0.87f), Size(w * 0.14f, h * 0.02f))

        // Rising bubbles
        if (animationsEnabled) {
          bubbles.forEach { (bx, by, br) ->
            val y = ((by - waveTick * 0.06f) % 1f + 1f) % 1f * h
            drawCircle(Color.White.copy(alpha = 0.22f), br, Offset(bx * w, y), style = Stroke(1.3f))
          }
        }

        // Continuously swimming fish
        fishes.forEach { f ->
          val fx = f.xNorm * w
          val fy = f.yNorm * h
          val rad = f.spec.radiusDp * 1.15f
          // Body halo for rare/event creatures
          if (f.spec.scoreValue >= 60) {
            drawCircle(Color(f.spec.accentHex).copy(alpha = 0.22f), rad * 1.35f, Offset(fx, fy))
          }
          drawOval(
            color = Color(f.spec.bodyHex),
            topLeft = Offset(fx - rad, fy - rad * 0.62f),
            size = Size(rad * 2f, rad * 1.24f)
          )
          // Tail fin
          val tail = Path().apply {
            val side = -f.dir
            moveTo(fx + side * rad * 0.85f, fy)
            lineTo(fx + side * rad * 1.45f, fy - rad * 0.55f)
            lineTo(fx + side * rad * 1.45f, fy + rad * 0.55f)
            close()
          }
          drawPath(tail, color = Color(f.spec.accentHex))
          // Score value label
          val paint = android.graphics.Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = 22f
            textAlign = android.graphics.Paint.Align.CENTER
            isFakeBoldText = true
          }
          drawContext.canvas.nativeCanvas.drawText("+${f.spec.scoreValue}", fx, fy - rad * 0.72f, paint)
        }

        // Virtual fishing net splash effects
        netEffects.forEach { eff ->
          val ex = eff.xNorm * w
          val ey = eff.yNorm * h
          val nr = aimSensitivity * w * (1.1f - eff.life * 0.35f)
          drawCircle(
            color = Color(0xFF38BDF8).copy(alpha = eff.life * 0.85f),
            radius = nr,
            center = Offset(ex, ey),
            style = Stroke(width = 3f)
          )
          if (eff.hitLabel.isNotBlank()) {
            val p = android.graphics.Paint().apply {
              color = android.graphics.Color.YELLOW
              textSize = 36f
              textAlign = android.graphics.Paint.Align.CENTER
              isFakeBoldText = true
            }
            drawContext.canvas.nativeCanvas.drawText(eff.hitLabel, ex, ey - 18f, p)
          }
        }
      }

      if (!isPlaying) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.align(Alignment.Center)
        ) {
          if (sessionScore > 0) {
            Text("Final Score: $sessionScore pts", color = ArcadePalette.GoldBright, fontWeight = FontWeight.Black, fontSize = 18.sp)
          }
          Button(
            onClick = { startHunt() },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8), contentColor = Color.Black),
            modifier = Modifier.defaultMinSize(minWidth = 180.dp, minHeight = 52.dp).testTag("ocean_start_button")
          ) {
            Text(if (sessionScore > 0) "Hunt Again" else "Start Ocean Hunt", fontWeight = FontWeight.Black)
          }
        }
      }
    }

    // Bottom Aim Sensitivity & Capture Button
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text("Net Radius", color = ArcadePalette.TextMuted, fontSize = 10.sp)
        Slider(
          value = aimSensitivity,
          onValueChange = { aimSensitivity = it },
          valueRange = 0.07f..0.16f
        )
      }
      Button(
        onClick = {
          if (isPlaying && targetLock) {
            val bestFish = fishes.maxByOrNull { it.spec.scoreValue }
            if (bestFish != null) castNetAt(bestFish.xNorm, bestFish.yNorm)
          } else {
            castNetAt(0.5f, 0.5f)
          }
        },
        enabled = isPlaying,
        colors = ButtonDefaults.buttonColors(containerColor = ArcadePalette.Gold, contentColor = Color.Black),
        modifier = Modifier.defaultMinSize(minWidth = 120.dp, minHeight = 50.dp).testTag("ocean_capture_button")
      ) {
        Text("Cast Net", fontWeight = FontWeight.Black)
      }
    }
  }

  if (showHistory) {
    ArcadeHistoryDialog(config.displayName, roundHistory, playerHistory) { showHistory = false }
  }
  if (showLeaderboard) {
    ArcadeLeaderboardDialog(config.displayName, leaderboard) { showLeaderboard = false }
  }
  if (showHelp) {
    ArcadeHelpDialog(
      title = config.displayName,
      rules = LivoOceanHuntCatalog.SPECIES.map {
        "${it.category} (${it.name}): +${it.scoreValue} pts"
      } + listOf("Tap directly on swimming creatures to throw a virtual net. Skill-based free arcade points only.")
    ) { showHelp = false }
  }
}
