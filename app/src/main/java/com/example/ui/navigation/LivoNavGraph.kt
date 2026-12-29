package com.example.ui.navigation

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import com.example.R
import com.example.data.model.RoomPermission
import com.example.data.model.UserEntity
import com.example.data.model.isSuperOfficialAdmin
import com.example.data.remote.cloud.AccountSyncState
import com.example.data.remote.cloud.FirestoreAuthManager
import com.example.data.repository.LivoRepository
import com.example.ui.components.LivoMediaImage
import com.example.ui.components.UserProfileSheet
import com.example.ui.screens.admin.AdminPanelScreen
import com.example.ui.screens.agency.AgencyScreen
import com.example.ui.screens.auth.LoginScreen
import com.example.ui.screens.auth.ProfileSetupScreen
import com.example.ui.screens.cp.CpOverviewAndHistoryScreen
import com.example.ui.screens.events.EventsScreen
import com.example.ui.screens.games.GreedyCatLobbyScreen
import com.example.ui.screens.games.GreedyCatPlayableView
import com.example.ui.screens.gaming.DragonTigerScreen
import com.example.ui.screens.gaming.LivoGamingHubScreen
import com.example.data.arcade.ArcadeGameId
import com.example.ui.screens.arcade.LivoArcadeGameOverlay
import com.example.ui.screens.gaming.TeenPattiScreen
import com.example.ui.screens.home.HomeScreen
import com.example.ui.screens.home.RoomsHubScreen
import com.example.ui.screens.home.SearchScreen
import com.example.ui.screens.messages.ChatDetailScreen
import com.example.ui.screens.messages.MessagesScreen
import com.example.ui.screens.notifications.NotificationsScreen
import com.example.ui.screens.profile.BackpackScreen
import com.example.ui.screens.profile.ProfileScreen
import com.example.ui.screens.rankings.RankingsScreen
import com.example.ui.screens.reels.ReelsScreen
import com.example.ui.localization.livoStr
import com.example.ui.screens.room.VoiceRoomScreen
import com.example.ui.screens.settings.AccountSecurityScreen
import com.example.ui.screens.settings.LanguageSettingsScreen
import com.example.ui.screens.settings.ThemeCustomizationScreen
import com.example.ui.screens.vip.VipCenterScreen
import com.example.ui.screens.wallet.WalletScreen
import com.example.ui.theme.*
import kotlinx.coroutines.launch

private fun NavHostController.navigateSingleTop(route: String) {
  navigate(route) {
    launchSingleTop = true
  }
}

@Composable
fun LivoNavGraph(
  navController: NavHostController,
  repository: LivoRepository,
  deepLinkRoomNumber: Long? = null,
  onClearDeepLink: () -> Unit = {},
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val isFirebaseActive = remember(context) { FirestoreAuthManager.isFirebaseInitialized(context) }
  val firebaseUser by remember(context, isFirebaseActive) {
    FirestoreAuthManager.authStateFlow(context)
  }.collectAsState(initial = FirestoreAuthManager.currentFirebaseUserOrNull(context))

  val currentUser by repository.currentUser.collectAsState()
  val accountSyncState by repository.accountSyncState.collectAsState()
  val currentRoom by repository.currentRoom.collectAsState()
  val localMultiAuthId by repository.multiAuth.activeLocalSessionUserId.collectAsState()
  var inspectedUser by remember { mutableStateOf<UserEntity?>(null) }
  var syncRetryAttempt by remember { mutableIntStateOf(0) }

  // Gate root navigation on Firebase Auth or linked Multi-Auth credential session
  if (isFirebaseActive) {
    val activeAuthUser = firebaseUser
    if (activeAuthUser == null && localMultiAuthId.isNullOrBlank()) {
      LoginScreen(
        repository = repository,
        onLoginSuccess = {}
      )
      return
    }

    if (activeAuthUser != null) {
      LaunchedEffect(activeAuthUser.uid, syncRetryAttempt) {
        repository.bindAuthenticatedFirebaseUser(
          firebaseUser = activeAuthUser,
          forceRetry = syncRetryAttempt > 0
        )
      }

      if (currentUser?.id != activeAuthUser.uid) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .padding(24.dp)
        ) {
          when (val syncState = accountSyncState) {
            is AccountSyncState.Error -> {
              Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF191926)),
                border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.55f)),
                modifier = Modifier
                  .fillMaxWidth()
                  .widthIn(max = 460.dp)
              ) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
                ) {
                  Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = "Account sync error",
                    tint = Color(0xFFEF4444),
                    modifier = Modifier.size(44.dp)
                  )
                  Spacer(modifier = Modifier.height(12.dp))
                  Text(
                    text = if (syncState.isTimeout) "Account Sync Timed Out" else "Account Sync Failed",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                  )
                  Spacer(modifier = Modifier.height(8.dp))
                  Surface(
                    color = Color(0xFFEF4444).copy(alpha = 0.16f),
                    shape = RoundedCornerShape(8.dp)
                  ) {
                    Text(
                      text = "Code: ${syncState.errorCode}",
                      color = Color(0xFFFCA5A5),
                      fontSize = 12.sp,
                      fontWeight = FontWeight.SemiBold,
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                  }
                  Spacer(modifier = Modifier.height(8.dp))
                  Text(
                    text = "Stage: ${syncState.stage}",
                    color = TextSecondary,
                    fontSize = 12.sp
                  )
                  Spacer(modifier = Modifier.height(12.dp))
                  Surface(
                    color = Color(0xFF11111B),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Text(
                      text = syncState.message,
                      color = Color(0xFFE2E8F0),
                      fontSize = 12.sp,
                      lineHeight = 17.sp,
                      modifier = Modifier.padding(12.dp)
                    )
                  }
                  Spacer(modifier = Modifier.height(18.dp))
                  Button(
                    onClick = { syncRetryAttempt++ },
                    colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                      .fillMaxWidth()
                      .heightIn(min = 48.dp)
                      .testTag("retry_sync_button")
                  ) {
                    Icon(
                      imageVector = Icons.Default.Refresh,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Retry", fontWeight = FontWeight.SemiBold)
                  }
                  Spacer(modifier = Modifier.height(10.dp))
                  OutlinedButton(
                    onClick = {
                      coroutineScope.launch {
                        repository.logoutWithFirebaseAuth(context)
                      }
                    },
                    border = BorderStroke(1.dp, TextSecondary.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                      .fillMaxWidth()
                      .heightIn(min = 48.dp)
                      .testTag("sync_sign_out_button")
                  ) {
                    Text("Back to Login (Sign Out)", color = TextPrimary)
                  }
                }
              }
            }

            else -> {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.widthIn(max = 360.dp)
              ) {
                CircularProgressIndicator(color = LivoVioletLight)
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                  text = "Syncing...",
                  color = MaterialTheme.colorScheme.onSurface,
                  fontSize = 15.sp,
                  fontWeight = FontWeight.Medium
                )
              }
            }
          }
        }
        return
      }
    } else if (!localMultiAuthId.isNullOrBlank()) {
      LaunchedEffect(localMultiAuthId) {
        if (currentUser?.id != localMultiAuthId) {
          repository.restoreLatestSession()
        }
      }
      if (currentUser?.id != localMultiAuthId) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = LivoVioletLight)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
              text = "Syncing...",
              color = MaterialTheme.colorScheme.onSurface,
              fontSize = 15.sp,
              fontWeight = FontWeight.Medium
            )
          }
        }
        return
      }
    }
  }

  // Mandatory first-time Profile Setup Gate (Full Name + Country + Profile Picture DP)
  val signedInUser = currentUser
  if (signedInUser != null && !signedInUser.profileCompleted) {
    ProfileSetupScreen(
      user = signedInUser,
      repository = repository
    )
    return
  }

  val sysSettings by repository.superAdmin.observeSystemSettings()
    .collectAsState(initial = com.example.data.model.SystemSettingsEntity())

  if (signedInUser != null && sysSettings.maintenanceMode && !signedInUser.isSuperOfficialAdmin()) {
    SystemGateScreen(
      icon = Icons.Default.Build,
      title = "${sysSettings.appName} Maintenance Mode",
      message = sysSettings.maintenanceMessage.ifBlank {
        "MILO is currently undergoing scheduled maintenance. Please check back shortly."
      },
      badge = "MAINTENANCE",
      onSignOut = {
        coroutineScope.launch { repository.logoutWithFirebaseAuth(context) }
      }
    )
    return
  }

  if (
    signedInUser != null &&
    sysSettings.forceUpdateEnabled &&
    com.example.BuildConfig.VERSION_CODE < sysSettings.minSupportedVersionCode &&
    !signedInUser.isSuperOfficialAdmin()
  ) {
    SystemGateScreen(
      icon = Icons.Default.SystemUpdate,
      title = "Update Required (v${sysSettings.minSupportedVersionCode}+)",
      message = sysSettings.forceUpdateMessage.ifBlank {
        "A newer version of ${sysSettings.appName} is required to continue."
      },
      badge = "UPDATE REQUIRED",
      onSignOut = {
        coroutineScope.launch { repository.logoutWithFirebaseAuth(context) }
      }
    )
    return
  }

  LaunchedEffect(deepLinkRoomNumber, currentUser?.id) {
    val roomNum = deepLinkRoomNumber
    if (roomNum != null && currentUser != null) {
      val room = repository.getRoomByNumber(roomNum)
      onClearDeepLink()
      if (room != null) {
        navController.navigateSingleTop(Screen.VoiceRoom.createRoute(room.id))
      } else {
        Toast.makeText(context, "Room ID $roomNum not found or closed", Toast.LENGTH_SHORT).show()
      }
    }
  }

  val startDestination = if (currentUser != null) Screen.Main.route else Screen.Login.route

  LaunchedEffect(currentUser?.id) {
    val activeRoomId = repository.currentRoom.value?.id
    if (currentUser != null && !activeRoomId.isNullOrBlank()) {
      val curRoute = navController.currentDestination?.route
      if (curRoute == null || curRoute == Screen.Main.route) {
        navController.navigateSingleTop(Screen.VoiceRoom.createRoute(activeRoomId))
      }
    }
  }

  key(firebaseUser?.uid ?: localMultiAuthId ?: currentUser?.id ?: "unauthenticated") {
  Box(modifier = modifier.fillMaxSize()) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    NavHost(
      navController = navController,
      startDestination = startDestination
    ) {
      // 1. Authentication
      composable(Screen.Login.route) {
        LoginScreen(
          repository = repository,
          onLoginSuccess = {
            navController.navigate(Screen.Main.route) {
              popUpTo(Screen.Login.route) { inclusive = true }
            }
          }
        )
      }

      // 2. Main Tabs Container
      composable(Screen.Main.route) {
        MainTabContainer(
          repository = repository,
          onOpenRoom = { roomId -> navController.navigateSingleTop(Screen.VoiceRoom.createRoute(roomId)) },
          onOpenRoomsHub = { navController.navigateSingleTop(Screen.RoomsHub.route) },
          onOpenSearch = { navController.navigateSingleTop(Screen.Search.route) },
          onOpenWallet = { navController.navigateSingleTop(Screen.Wallet.route) },
          onOpenRankings = { navController.navigateSingleTop(Screen.Rankings.route) },
          onOpenNotifications = { navController.navigateSingleTop(Screen.Notifications.route) },
          onOpenEvents = { navController.navigateSingleTop(Screen.Events.route) },
          onOpenAgency = { navController.navigateSingleTop(Screen.Agency.route) },
          onOpenBackpack = { navController.navigateSingleTop(Screen.Backpack.route) },
          onOpenAdminPanel = { panelId -> navController.navigateSingleTop(Screen.AdminPanel.createRoute(panelId)) },
          onOpenVipCenter = { navController.navigateSingleTop(Screen.VipCenter.route) },
          onOpenCpDetails = { navController.navigateSingleTop(Screen.CpDetails.route) },
          onOpenThemeSettings = { navController.navigateSingleTop(Screen.ThemeSettings.route) },
          onOpenLanguageSettings = { navController.navigateSingleTop(Screen.LanguageSettings.route) },
          onOpenAccountSecurity = { navController.navigateSingleTop(Screen.AccountSecurity.route) },
          onOpenGreedyCat = { navController.navigateSingleTop(Screen.GreedyCatLobby.route) },
          onOpenGamesHub = { navController.navigateSingleTop(Screen.GamesHub.route) },
          onOpenUserProfile = { user -> inspectedUser = user },
          onOpenChat = { peerId -> navController.navigateSingleTop(Screen.ChatDetail.createRoute(peerId)) },
          onNotificationClick = { notif ->
            when (notif.targetType) {
              "REEL" -> navController.navigateSingleTop(Screen.Reels.createRoute(reelId = notif.targetId))
              "REEL_COMMENT" -> navController.navigateSingleTop(Screen.Reels.createRoute(reelId = notif.targetId, openComments = true))
              "STORY" -> navController.navigateSingleTop(Screen.Reels.createRoute(storyId = notif.targetId))
              "WITHDRAWAL" -> navController.navigateSingleTop(Screen.Wallet.route)
              "ROOM" -> if (notif.targetId.isNotBlank()) navController.navigateSingleTop(Screen.VoiceRoom.createRoute(notif.targetId))
              "AGENCY", "PANEL_INVITATION" -> navController.navigateSingleTop(Screen.Agency.route)
              "SECURITY" -> navController.navigateSingleTop(Screen.AccountSecurity.route)
            }
          },
          onLogout = {
            coroutineScope.launch {
              inspectedUser = null
              repository.logoutWithFirebaseAuth(context)
              if (!isFirebaseActive) {
                navController.navigate(Screen.Login.route) {
                  popUpTo(Screen.Main.route) { inclusive = true }
                }
              }
            }
          }
        )
      }

      // 2b. My Room / Recent / Followed Hub Screen
      composable(Screen.RoomsHub.route) {
        RoomsHubScreen(
          repository = repository,
          onOpenRoom = { roomId -> navController.navigateSingleTop(Screen.VoiceRoom.createRoute(roomId)) },
          onBackClick = { navController.popBackStack() }
        )
      }

      // 3. Search Screen
      composable(Screen.Search.route) {
        SearchScreen(
          repository = repository,
          onOpenRoom = { roomId -> navController.navigateSingleTop(Screen.VoiceRoom.createRoute(roomId)) },
          onOpenUserProfile = { user -> inspectedUser = user },
          onBackClick = { navController.popBackStack() }
        )
      }

      // 4. Voice Room Screen
      composable(
        route = Screen.VoiceRoom.route,
        arguments = listOf(navArgument("roomId") { type = NavType.StringType })
      ) { backStackEntry ->
        val rawRoomId = backStackEntry.arguments?.getString("roomId") ?: ""
        val roomId = runCatching { android.net.Uri.decode(rawRoomId) }.getOrDefault(rawRoomId)
        VoiceRoomScreen(
          roomId = roomId,
          repository = repository,
          onLeaveRoom = { navController.popBackStack() },
          onOpenWallet = { navController.navigateSingleTop(Screen.Wallet.route) },
          onOpenUserProfile = { user -> inspectedUser = user }
        )
      }

      // 5. 1-to-1 Chat Detail Screen
      composable(
        route = Screen.ChatDetail.route,
        arguments = listOf(navArgument("userId") { type = NavType.StringType })
      ) { backStackEntry ->
        val peerUserId = backStackEntry.arguments?.getString("userId") ?: ""
        ChatDetailScreen(
          peerUserId = peerUserId,
          repository = repository,
          onOpenUserProfile = { user -> inspectedUser = user },
          onBackClick = { navController.popBackStack() }
        )
      }

      // 6. Wallet Screen
      composable(Screen.Wallet.route) {
        WalletScreen(
          repository = repository,
          onBackClick = { navController.popBackStack() }
        )
      }

      // 7. Backpack Screen
      composable(Screen.Backpack.route) {
        BackpackScreen(
          repository = repository,
          onBackClick = { navController.popBackStack() }
        )
      }

      // 8. Agency Screen
      composable(Screen.Agency.route) {
        AgencyScreen(
          repository = repository,
          onBackClick = { navController.popBackStack() },
          onOpenRoom = { roomId ->
            navController.navigateSingleTop(Screen.VoiceRoom.createRoute(roomId))
          },
          onOpenUserProfile = { user ->
            inspectedUser = user
          }
        )
      }

      // 9. Admin Panel Screen (supports optional direct panelId)
      composable(
        route = Screen.AdminPanel.route,
        arguments = listOf(navArgument("panelId") { type = NavType.StringType; defaultValue = "" })
      ) { backStackEntry ->
        val panelId = backStackEntry.arguments?.getString("panelId")?.takeIf { it.isNotBlank() }
        AdminPanelScreen(
          repository = repository,
          initialPanelId = panelId,
          onBackClick = { navController.popBackStack() }
        )
      }

      // 10. Events Screen
      composable(Screen.Events.route) {
        EventsScreen(
          repository = repository,
          onBackClick = { navController.popBackStack() }
        )
      }

      // 11. Notifications Screen
      composable(Screen.Notifications.route) {
        NotificationsScreen(
          repository = repository,
          onNotificationClick = { notif ->
            when (notif.targetType) {
              "REEL" -> navController.navigateSingleTop(Screen.Reels.createRoute(reelId = notif.targetId))
              "REEL_COMMENT" -> navController.navigateSingleTop(Screen.Reels.createRoute(reelId = notif.targetId, openComments = true))
              "STORY" -> navController.navigateSingleTop(Screen.Reels.createRoute(storyId = notif.targetId))
              "WITHDRAWAL" -> navController.navigateSingleTop(Screen.Wallet.route)
              "ROOM" -> if (notif.targetId.isNotBlank()) navController.navigateSingleTop(Screen.VoiceRoom.createRoute(notif.targetId))
              "AGENCY", "PANEL_INVITATION" -> navController.navigateSingleTop(Screen.Agency.route)
              "SECURITY" -> navController.navigateSingleTop(Screen.AccountSecurity.route)
            }
          },
          onBackClick = { navController.popBackStack() }
        )
      }

      // 12. Rankings Screen
      composable(Screen.Rankings.route) {
        RankingsScreen(
          repository = repository,
          onOpenUserProfile = { user -> inspectedUser = user },
          onOpenRoom = { roomId -> navController.navigateSingleTop(Screen.VoiceRoom.createRoute(roomId)) }
        )
      }

      // 13. LIVO Video Feed Screen
      composable(
        route = Screen.Reels.route,
        arguments = listOf(
          navArgument("reelId") { type = NavType.StringType; defaultValue = "" },
          navArgument("openComments") { type = NavType.BoolType; defaultValue = false },
          navArgument("storyId") { type = NavType.StringType; defaultValue = "" }
        )
      ) { backStackEntry ->
        val reelIdArg = backStackEntry.arguments?.getString("reelId").orEmpty()
        val openCommentsArg = backStackEntry.arguments?.getBoolean("openComments") ?: false
        val storyIdArg = backStackEntry.arguments?.getString("storyId").orEmpty()
        ReelsScreen(
          repository = repository,
          initialReelId = reelIdArg,
          initialOpenComments = openCommentsArg,
          initialStoryId = storyIdArg,
          onOpenSearch = { navController.navigateSingleTop(Screen.Search.route) },
          onOpenNotifications = { navController.navigateSingleTop(Screen.Notifications.route) },
          onOpenUserProfile = { user -> inspectedUser = user },
          onBackClick = { navController.popBackStack() }
        )
      }

      // 14. VIP Center Screen
      composable(Screen.VipCenter.route) {
        VipCenterScreen(
          repository = repository,
          onBackClick = { navController.popBackStack() },
          onNavigateToWallet = { navController.navigateSingleTop(Screen.Wallet.route) },
          onNavigateToBackpack = { navController.navigateSingleTop(Screen.Backpack.route) }
        )
      }

      // 15. CP Overview & History Screen
      composable(Screen.CpDetails.route) {
        CpOverviewAndHistoryScreen(
          repository = repository,
          onBackClick = { navController.popBackStack() },
          onOpenCpRankings = { navController.navigateSingleTop(Screen.Rankings.route) }
        )
      }

      // 16. Theme Customization Screen
      composable(Screen.ThemeSettings.route) {
        ThemeCustomizationScreen(
          repository = repository,
          onBackClick = { navController.popBackStack() }
        )
      }

      // 17. App Language (18 Languages + RTL) Screen
      composable(Screen.LanguageSettings.route) {
        LanguageSettingsScreen(
          repository = repository,
          onBackClick = { navController.popBackStack() }
        )
      }

      // 18. Account Security & Multi-Login Credentials Screen
      composable(Screen.AccountSecurity.route) {
        AccountSecurityScreen(
          repository = repository,
          onBackClick = { navController.popBackStack() },
          onLoggedOutAll = {
            navController.navigate(Screen.Login.route) {
              popUpTo(0) { inclusive = true }
            }
          }
        )
      }

      // 19. Greedy Cat Mini-Game Lobby & Interactive Play Screen
      composable(Screen.GreedyCatLobby.route) {
        GreedyCatLobbyScreen(
          repository = repository,
          onStartPlay = { navController.navigateSingleTop(Screen.GreedyCatPlay.route) },
          onBackClick = { navController.popBackStack() }
        )
      }
      composable(Screen.GreedyCatPlay.route) {
        GreedyCatPlayableView(
          repository = repository,
          room = null,
          roomSessionId = null,
          onClose = { navController.popBackStack() },
          onOpenRankings = { navController.popBackStack() }
        )
      }

      // 20. LIVO Royal Gaming Hub & Playable Casino Games
      composable(Screen.GamesHub.route) {
        LivoGamingHubScreen(
          repository = repository,
          onOpenDragonTiger = { navController.navigateSingleTop(Screen.DragonTiger.route) },
          onOpenTeenPatti = { navController.navigateSingleTop(Screen.TeenPatti.route) },
          onOpenArcadeGame = { gameId -> navController.navigateSingleTop(Screen.ArcadeGame.createRoute(gameId.id)) },
          onBackToSocialHome = { navController.popBackStack() }
        )
      }
      composable(Screen.ArcadeGame.route) { backStackEntry ->
        val rawId = backStackEntry.arguments?.getString("gameId")
        val resolvedId = ArcadeGameId.fromId(rawId) ?: ArcadeGameId.ROULETTE
        LivoArcadeGameOverlay(
          gameId = resolvedId,
          currentUser = currentUser,
          roomId = null,
          repository = repository,
          onBack = { navController.popBackStack() }
        )
      }
      composable(Screen.DragonTiger.route) {
        DragonTigerScreen(
          userId = currentUser?.id,
          repository = repository,
          onBackClick = { navController.popBackStack() }
        )
      }
      composable(Screen.TeenPatti.route) {
        TeenPattiScreen(
          userId = currentUser?.id,
          repository = repository,
          onBackClick = { navController.popBackStack() }
        )
      }
    }

    // Persistent Compact Draggable Floating Room DP Bubble when user minimizes an active voice room
    var miniBubbleOffsetX by remember { mutableStateOf<Float?>(null) }
    var miniBubbleOffsetY by remember { mutableStateOf<Float?>(null) }
    val activeMiniRoom = currentRoom
    if (activeMiniRoom != null && currentRoute?.startsWith("voice_room") != true) {
      val isMicMuted by repository.voiceEngine.isMuted.collectAsState()
      val miniCoverSrc = activeMiniRoom.dpBase64.ifBlank { activeMiniRoom.coverBase64 }.ifBlank { activeMiniRoom.coverUrl }
      val bubbleTransition = rememberInfiniteTransition(label = "mini_bubble_pulse")
      val pulseScale by bubbleTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (!isMicMuted) 1.09f else 1.03f,
        animationSpec = infiniteRepeatable(
          animation = tween(900, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse
        ),
        label = "mini_pulse"
      )
      val density = LocalDensity.current
      val bubbleContainerSize = 72.dp
      val bubblePx = with(density) { bubbleContainerSize.toPx() }
      val edgePaddingPx = with(density) { 12.dp.toPx() }
      val bottomReservePx = with(density) { (if (currentRoute == Screen.Main.route) 82.dp else 24.dp).toPx() }
      val topReservePx = with(density) { 48.dp.toPx() }

      BoxWithConstraints(
        modifier = Modifier
          .fillMaxSize()
          .navigationBarsPadding()
      ) {
        val maxXPx = (constraints.maxWidth.toFloat() - bubblePx - edgePaddingPx).coerceAtLeast(edgePaddingPx)
        val maxYPx = (constraints.maxHeight.toFloat() - bubblePx - bottomReservePx).coerceAtLeast(topReservePx)

        val currentX = (miniBubbleOffsetX ?: maxXPx).coerceIn(edgePaddingPx, maxXPx)
        val currentY = (miniBubbleOffsetY ?: maxYPx).coerceIn(topReservePx, maxYPx)

        Box(
          modifier = Modifier
            .offset { IntOffset(currentX.roundToInt(), currentY.roundToInt()) }
            .size(bubbleContainerSize)
            .pointerInput(maxXPx, maxYPx) {
              detectDragGestures { change, dragAmount ->
                change.consume()
                val nextX = ((miniBubbleOffsetX ?: maxXPx) + dragAmount.x).coerceIn(edgePaddingPx, maxXPx)
                val nextY = ((miniBubbleOffsetY ?: maxYPx) + dragAmount.y).coerceIn(topReservePx, maxYPx)
                miniBubbleOffsetX = nextX
                miniBubbleOffsetY = nextY
              }
            }
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .align(Alignment.BottomStart)
              .size(60.dp)
              .scale(pulseScale)
              .clip(CircleShape)
              .background(Color(0xEE111827))
              .border(
                width = 2.dp,
                color = if (!isMicMuted) SpeakingGreen else LivoCyan,
                shape = CircleShape
              )
              .clickable { navController.navigateSingleTop(Screen.VoiceRoom.createRoute(activeMiniRoom.id)) }
              .testTag("floating_mini_room_player")
          ) {
            if (miniCoverSrc.isNotBlank()) {
              LivoMediaImage(
                model = miniCoverSrc,
                contentDescription = "Return to ${activeMiniRoom.title}",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                  .fillMaxSize()
                  .clip(CircleShape)
              )
            } else {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .fillMaxSize()
                  .background(Brush.linearGradient(listOf(LivoViolet, LivoCyan)))
              ) {
                Icon(
                  imageVector = Icons.Default.GraphicEq,
                  contentDescription = "Return to ${activeMiniRoom.title}",
                  tint = Color.White,
                  modifier = Modifier.size(26.dp)
                )
              }
            }
          }

          // Compact Exit Badge with minimum touch clearance
          Surface(
            shape = CircleShape,
            color = Color(0xFFDC2626),
            border = BorderStroke(1.dp, Color.White),
            modifier = Modifier
              .align(Alignment.TopEnd)
              .minimumInteractiveComponentSize()
              .size(26.dp)
              .clip(CircleShape)
              .clickable {
                miniBubbleOffsetX = null
                miniBubbleOffsetY = null
                repository.leaveCurrentRoom()
              }
              .testTag("mini_player_leave_room")
          ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
              Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Leave Voice Room",
                tint = Color.White,
                modifier = Modifier.size(14.dp)
              )
            }
          }
        }
      }
    }

    BackHandler(enabled = inspectedUser != null) {
      inspectedUser = null
    }

    // Modal user profile sheet
    if (inspectedUser != null) {
      val target = inspectedUser!!
      val activeRoom = currentRoom
      var canInviteInRoom by remember(target.id, activeRoom?.id, currentUser?.id) {
        mutableStateOf(false)
      }
      LaunchedEffect(target.id, activeRoom?.id, currentUser?.id) {
        val viewerId = currentUser?.id
        canInviteInRoom = if (activeRoom != null && viewerId != null && target.id != viewerId) {
          repository.roomEngine.hasPermission(activeRoom.id, viewerId, RoomPermission.INVITE_USERS)
        } else {
          false
        }
      }

      UserProfileSheet(
        user = target,
        repository = repository,
        activeRoom = activeRoom,
        showProfileCard = activeRoom != null,
        canInviteToSeat = canInviteInRoom,
        onInviteToSeat = if (activeRoom != null && canInviteInRoom) {
          {
            coroutineScope.launch {
              val res = repository.roomEngine.inviteUserToSeat(activeRoom.id, target.id)
              val msg = res.fold(
                onSuccess = { inv -> "Invited ${target.nickname} to Seat #${inv.seatIndex + 1}" },
                onFailure = { it.message ?: "Unable to invite user to seat" }
              )
              Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
          }
        } else {
          null
        },
        onDismiss = { inspectedUser = null },
        onOpenChat = { peerId ->
          inspectedUser = null
          navController.navigateSingleTop(Screen.ChatDetail.createRoute(peerId))
        },
        onOpenRoom = { roomId ->
          inspectedUser = null
          navController.navigateSingleTop(Screen.VoiceRoom.createRoute(roomId))
        }
      )
    }

    // Global 5-second announcement strips ("pati") shown over ALL rooms and ALL pages
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier
        .fillMaxWidth()
        .align(Alignment.TopCenter)
    ) {
      com.example.ui.components.GlobalAnnouncementBannerHost(
        onOpenUserById = { uid ->
          coroutineScope.launch {
            repository.getUserById(uid)?.let { inspectedUser = it }
          }
        },
        onOpenRoomById = { rid ->
          if (rid.isNotBlank()) {
            navController.navigateSingleTop(Screen.VoiceRoom.createRoute(rid))
          }
        }
      )
      com.example.ui.screens.room.LuckyBagGlobalTopBanner(
        luckyBagEngine = repository.luckyBagEngine,
        onClickEvent = { ev ->
          repository.luckyBagEngine.requestOpenPopup(ev.eventId)
          navController.navigateSingleTop(Screen.VoiceRoom.createRoute(ev.roomId))
        }
      )
    }
  }
  }
}

@Composable
fun MainTabContainer(
  repository: LivoRepository,
  onOpenRoom: (String) -> Unit,
  onOpenRoomsHub: () -> Unit = {},
  onOpenSearch: () -> Unit,
  onOpenWallet: () -> Unit,
  onOpenRankings: () -> Unit,
  onOpenNotifications: () -> Unit,
  onOpenEvents: () -> Unit,
  onOpenAgency: () -> Unit,
  onOpenBackpack: () -> Unit,
  onOpenAdminPanel: (String) -> Unit,
  onOpenVipCenter: () -> Unit,
  onOpenCpDetails: () -> Unit,
  onOpenThemeSettings: () -> Unit = {},
  onOpenLanguageSettings: () -> Unit = {},
  onOpenAccountSecurity: () -> Unit = {},
  onOpenGreedyCat: () -> Unit = {},
  onOpenGamesHub: () -> Unit = {},
  onNotificationClick: (com.example.data.model.NotificationEntity) -> Unit = {},
  onOpenUserProfile: (UserEntity) -> Unit,
  onOpenChat: (String) -> Unit,
  onLogout: () -> Unit
) {
  var selectedTab by rememberSaveable { mutableStateOf(BottomTab.HOME) }
  BackHandler(enabled = selectedTab != BottomTab.HOME) {
    selectedTab = BottomTab.HOME
  }
  val unreadMessages by repository.totalUnreadMessages.collectAsState(initial = 0)

  val themeState = LocalLivoThemeState.current

  val sysSettings by repository.superAdmin.observeSystemSettings()
    .collectAsState(initial = com.example.data.model.SystemSettingsEntity())

  Scaffold(
    bottomBar = {
      // Pic 8: Ornate Royal Purple & Gold 5-Tab Bottom Navigation Bar
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .background(Color(0xFF0E0220))
          .windowInsetsPadding(WindowInsets.navigationBars)
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          // Subtle upper glow rim with purple crystal accents
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 6.dp)
              .background(
                Brush.verticalGradient(
                  listOf(Color(0xFF320C60), Color(0xFF1B0539), Color(0xFF100224))
                )
              )
              .border(
                width = 1.4.dp,
                brush = Brush.horizontalGradient(
                  listOf(
                    Color(0x99C0842A),
                    Color(0xFFFDE047),
                    Color(0xFFFFF3B0),
                    Color(0xFFFDE047),
                    Color(0x99C0842A)
                  )
                ),
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
              )
              .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .padding(horizontal = 6.dp)
            ) {
              @Composable
              fun RowScope.OrnateNavTab(
                label: String,
                icon: androidx.compose.ui.graphics.vector.ImageVector,
                selected: Boolean,
                testTag: String,
                badgeCount: Int = 0,
                onClick: () -> Unit
              ) {
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(onClick = onClick)
                    .testTag(testTag)
                ) {
                  Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                      .clip(RoundedCornerShape(16.dp))
                      .background(
                        if (selected) {
                          Brush.verticalGradient(
                            listOf(Color(0xFF7E22CE), Color(0xFF4C1D95), Color(0xFF2E1065))
                          )
                        } else {
                          Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                        }
                      )
                      .then(
                        if (selected) {
                          Modifier.border(
                            width = 1.3.dp,
                            brush = Brush.verticalGradient(
                              listOf(Color(0xFFFFF099), Color(0xFFF59E0B), Color(0xFFB45309))
                            ),
                            shape = RoundedCornerShape(16.dp)
                          )
                        } else Modifier
                      )
                      .padding(horizontal = 10.dp, vertical = 5.dp)
                  ) {
                    if (selected) {
                      Icon(
                        imageVector = Icons.Default.WorkspacePremium,
                        contentDescription = null,
                        tint = Color(0xFFFDE047),
                        modifier = Modifier.size(11.dp)
                      )
                    }
                    Icon(
                      imageVector = icon,
                      contentDescription = label,
                      tint = if (selected) Color(0xFFFDE047) else Color(0xFFE9D5FF).copy(alpha = 0.80f),
                      modifier = Modifier.size(if (selected) 21.dp else 22.dp)
                    )
                    Spacer(modifier = Modifier.height(1.dp))
                    Text(
                      text = label,
                      color = if (selected) Color(0xFFFFF099) else Color(0xFFE9D5FF).copy(alpha = 0.84f),
                      fontSize = 9.5.sp,
                      fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                  }
                  if (badgeCount > 0) {
                    Box(
                      contentAlignment = Alignment.Center,
                      modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 6.dp, end = 8.dp)
                        .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFEF4444))
                        .border(1.dp, Color(0xFFFDE047), CircleShape)
                        .padding(horizontal = 4.dp)
                    ) {
                      Text(
                        text = if (badgeCount > 99) "99+" else "$badgeCount",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold
                      )
                    }
                  }
                }
              }

              OrnateNavTab(
                label = "Home",
                icon = Icons.Default.Home,
                selected = selectedTab == BottomTab.HOME,
                testTag = "nav_tab_home",
                onClick = { selectedTab = BottomTab.HOME }
              )
              OrnateNavTab(
                label = "Search",
                icon = Icons.Default.Search,
                selected = false,
                testTag = "nav_tab_search",
                onClick = { onOpenSearch() }
              )
              OrnateNavTab(
                label = "Milo",
                icon = Icons.Default.AutoAwesome,
                selected = selectedTab == BottomTab.MOMENT,
                testTag = "nav_tab_milo",
                onClick = { selectedTab = BottomTab.MOMENT }
              )
              OrnateNavTab(
                label = "Chat",
                icon = Icons.Default.ChatBubble,
                selected = selectedTab == BottomTab.CHAT,
                testTag = "nav_tab_chat",
                badgeCount = unreadMessages,
                onClick = { selectedTab = BottomTab.CHAT }
              )
              OrnateNavTab(
                label = "Me",
                icon = Icons.Default.Person,
                selected = selectedTab == BottomTab.ME,
                testTag = "nav_tab_me",
                onClick = { selectedTab = BottomTab.ME }
              )
            }
          }
        }

        // Corner purple crystals & winged purple heart center gem (Pic 8)
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .align(Alignment.TopCenter)
            .offset(y = (-2).dp)
            .size(width = 46.dp, height = 16.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(
              Brush.horizontalGradient(
                listOf(Color(0x00FDE047), Color(0xFF9333EA), Color(0xFFC084FC), Color(0xFF9333EA), Color(0x00FDE047))
              )
            )
            .border(1.dp, Color(0xFFFDE047).copy(alpha = 0.85f), RoundedCornerShape(999.dp))
        ) {
          Icon(
            imageVector = Icons.Default.Favorite,
            contentDescription = null,
            tint = Color(0xFFF5D0FE),
            modifier = Modifier.size(11.dp)
          )
        }
      }
    },
    containerColor = themeState.screenContainerColor
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
    ) {
      if (sysSettings.promotionalNotice.isNotBlank()) {
        Surface(
          color = Color(0xFF4C1D95),
          modifier = Modifier.fillMaxWidth().testTag("system_promotional_notice")
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
          ) {
            Icon(Icons.Default.Campaign, contentDescription = null, tint = Color(0xFFFDE047), modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = sysSettings.promotionalNotice,
              color = Color.White,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
      }
      Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
      when (selectedTab) {
        BottomTab.HOME -> {
          HomeScreen(
            repository = repository,
            onOpenRoom = onOpenRoom,
            onOpenRoomsHub = onOpenRoomsHub,
            onOpenSearch = onOpenSearch,
            onOpenWallet = onOpenWallet,
            onOpenRankings = onOpenRankings,
            onOpenNotifications = onOpenNotifications,
            onOpenEvents = onOpenEvents,
            onOpenAgency = onOpenAgency,
            onOpenReels = { selectedTab = BottomTab.MOMENT },
            onOpenVipCenter = onOpenVipCenter,
            onOpenCpDetails = onOpenCpDetails,
            onOpenGreedyCat = onOpenGreedyCat,
            onOpenGamesHub = onOpenGamesHub,
            onOpenUserProfile = onOpenUserProfile
          )
        }
        BottomTab.MOMENT -> {
          ReelsScreen(
            repository = repository,
            onOpenSearch = onOpenSearch,
            onOpenNotifications = onOpenNotifications,
            onOpenUserProfile = onOpenUserProfile,
            onBackClick = { selectedTab = BottomTab.HOME }
          )
        }
        BottomTab.CHAT -> {
          MessagesScreen(
            repository = repository,
            onOpenChat = onOpenChat,
            onNotificationClick = onNotificationClick
          )
        }
        BottomTab.ME -> {
          ProfileScreen(
            repository = repository,
            onOpenWallet = onOpenWallet,
            onOpenBackpack = onOpenBackpack,
            onOpenAgency = onOpenAgency,
            onOpenAdminPanel = onOpenAdminPanel,
            onOpenVipCenter = onOpenVipCenter,
            onOpenCpDetails = onOpenCpDetails,
            onOpenThemeSettings = onOpenThemeSettings,
            onOpenLanguageSettings = onOpenLanguageSettings,
            onOpenAccountSecurity = onOpenAccountSecurity,
            onOpenRoom = onOpenRoom,
            onLogout = onLogout
          )
        }
      }
      }
    }
  }
}

@Composable
private fun BottomTabItem(
  label: String,
  isSelected: Boolean,
  activeColor: Color,
  inactiveColor: Color,
  showIndicator: Boolean,
  badgeCount: Int = 0,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  icon: @Composable () -> Unit
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
    modifier = modifier
      .fillMaxHeight()
      .clickable(onClick = onClick)
      .padding(horizontal = 8.dp, vertical = 4.dp)
  ) {
    Box {
      icon()
      if (badgeCount > 0) {
        Box(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .offset(x = 6.dp, y = (-3).dp)
            .size(8.dp)
            .clip(CircleShape)
            .background(Color(0xFFF43F5E))
        )
      }
    }

    Spacer(modifier = Modifier.height(3.dp))

    Text(
      text = label,
      color = if (isSelected) activeColor else inactiveColor,
      fontSize = 11.sp,
      fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
    )

    Spacer(modifier = Modifier.height(2.dp))

    // Golden underline bar when selected and showIndicator is true
    if (isSelected && showIndicator) {
      Box(
        modifier = Modifier
          .width(22.dp)
          .height(2.dp)
          .clip(RoundedCornerShape(1.dp))
          .background(activeColor)
      )
    } else {
      Spacer(modifier = Modifier.height(2.dp))
    }
  }
}

@Composable
private fun SystemGateScreen(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  message: String,
  badge: String,
  onSignOut: () -> Unit
) {
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .systemBarsPadding()
      .padding(24.dp)
  ) {
    Card(
      shape = RoundedCornerShape(22.dp),
      colors = CardDefaults.cardColors(containerColor = Color(0xFF141625)),
      border = BorderStroke(1.dp, LivoGold.copy(alpha = 0.45f)),
      modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp)
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(24.dp)
      ) {
        Icon(imageVector = icon, contentDescription = title, tint = LivoGold, modifier = Modifier.size(48.dp))
        Surface(color = LivoGold.copy(alpha = 0.16f), shape = RoundedCornerShape(8.dp)) {
          Text(badge, color = LivoGold, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
        }
        Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 19.sp)
        Text(message, color = Color(0xFFCBD5E1), fontSize = 13.sp, lineHeight = 19.sp)
        Spacer(modifier = Modifier.height(4.dp))
        OutlinedButton(
          onClick = onSignOut,
          border = BorderStroke(1.dp, Color(0xFF475569)),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) {
          Text("Sign Out", color = Color.White)
        }
      }
    }
  }
}
