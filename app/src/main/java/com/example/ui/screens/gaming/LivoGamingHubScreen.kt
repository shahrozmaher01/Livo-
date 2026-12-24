package com.example.ui.screens.gaming

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.arcade.ArcadeGameConfig
import com.example.data.arcade.ArcadeGameId
import com.example.data.arcade.LivoArcadeGamesRepository
import com.example.data.gaming.*
import com.example.data.repository.LivoRepository
import com.example.ui.components.UserAvatar
import com.example.ui.screens.arcade.arcadeDrawableRes
import java.text.SimpleDateFormat
import java.util.*

private enum class GamingTab(val label: String, val icon: ImageVector) {
  HOME("Home", Icons.Default.Home),
  LEADERBOARD("Leaderboard", Icons.Default.EmojiEvents),
  WALLET("Wallet", Icons.Default.AccountBalanceWallet),
  SUPPORT("Support", Icons.Default.SupportAgent),
  PROFILE("Profile", Icons.Default.Person)
}

@Composable
fun LivoGamingHubScreen(
  repository: LivoRepository,
  onOpenDragonTiger: () -> Unit,
  onOpenTeenPatti: () -> Unit,
  onOpenCasinoHub: () -> Unit,
  onOpenArcadeGame: (ArcadeGameId) -> Unit = {},
  onBackToSocialHome: () -> Unit
) {
  val context = LocalContext.current
  val currentUser by repository.currentUser.collectAsState()
  val store = remember(currentUser?.id) { LivoGamingStore.get(context, currentUser?.id) }
  val state by store.state.collectAsState()
  val arcadeRepo = remember(context) { LivoArcadeGamesRepository.get(context) }
  val arcadeConfigs by arcadeRepo.configs.collectAsState()

  var selectedTab by rememberSaveable { mutableStateOf(GamingTab.HOME) }
  var showDailyBonusDialog by remember { mutableStateOf(false) }
  var showNotificationsDialog by remember { mutableStateOf(false) }
  var showSettingsDialog by remember { mutableStateOf(false) }
  var showAddCoinsDialog by remember { mutableStateOf(false) }

  BackHandler(enabled = selectedTab != GamingTab.HOME) {
    selectedTab = GamingTab.HOME
  }

  CasinoTableBackdrop {
    Scaffold(
      containerColor = Color.Transparent,
      bottomBar = {
        Surface(
          color = Color(0xF00B0418),
          border = BorderStroke(0.9.dp, CasinoColors.GoldPrimary.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .windowInsetsPadding(WindowInsets.navigationBars)
              .height(62.dp)
          ) {
            GamingTab.entries.forEach { tab ->
              val isSelected = selectedTab == tab
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                  .weight(1f)
                  .fillMaxHeight()
                  .clickable { selectedTab = tab }
                  .testTag("gaming_nav_${tab.name.lowercase()}")
              ) {
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isSelected) CasinoColors.GoldPrimary.copy(alpha = 0.22f) else Color.Transparent)
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                  Icon(
                    imageVector = tab.icon,
                    contentDescription = tab.label,
                    tint = if (isSelected) CasinoColors.GoldBright else CasinoColors.MutedText,
                    modifier = Modifier.size(21.dp)
                  )
                }
                Text(
                  text = tab.label,
                  color = if (isSelected) CasinoColors.GoldBright else CasinoColors.MutedText,
                  fontSize = 10.sp,
                  fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                  maxLines = 1
                )
              }
            }
          }
        }
      }
    ) { innerPadding ->
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
      ) {
        when (selectedTab) {
          GamingTab.HOME -> GamingHomeTabContent(
            playerName = currentUser?.nickname ?: "Royal Player",
            avatarUrl = currentUser?.avatarUrl.orEmpty(),
            state = state,
            arcadeConfigs = arcadeConfigs,
            onAddCoins = { showAddCoinsDialog = true },
            onDailyBonus = { showDailyBonusDialog = true },
            onNotifications = {
              store.markNotificationsRead()
              showNotificationsDialog = true
            },
            onSettings = { showSettingsDialog = true },
            onProfileClick = { selectedTab = GamingTab.PROFILE },
            onOpenDragonTiger = onOpenDragonTiger,
            onOpenTeenPatti = onOpenTeenPatti,
            onOpenCasinoHub = onOpenCasinoHub,
            onOpenArcadeGame = onOpenArcadeGame,
            onBackToVoiceRooms = onBackToSocialHome
          )
          GamingTab.LEADERBOARD -> GamingLeaderboardTabContent(
            entries = remember(state.balance, state.totalWins, currentUser?.nickname) {
              store.buildLeaderboard(currentUser?.nickname ?: "You")
            }
          )
          GamingTab.WALLET -> GamingWalletTabContent(
            state = state,
            onClaimDailyBonus = {
              val res = store.claimDailyBonus()
              res.onSuccess { reward ->
                Toast.makeText(context, "Claimed +${formatDemoCoins(reward)} virtual coins!", Toast.LENGTH_SHORT).show()
              }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Already claimed today", Toast.LENGTH_SHORT).show()
              }
            },
            onAddDemoCoins = { amount, label ->
              store.addDemoCoins(amount, label)
              Toast.makeText(context, "+${formatDemoCoins(amount)} virtual demo coins added", Toast.LENGTH_SHORT).show()
            }
          )
          GamingTab.SUPPORT -> GamingSupportTabContent(
            state = state,
            onSubmitTicket = { sub, msg ->
              val res = store.submitSupportTicket(sub, msg)
              res.onSuccess {
                Toast.makeText(context, "Ticket ${it.id} submitted!", Toast.LENGTH_SHORT).show()
              }.onFailure {
                Toast.makeText(context, it.message ?: "Please fill all fields", Toast.LENGTH_SHORT).show()
              }
              res.isSuccess
            }
          )
          GamingTab.PROFILE -> GamingProfileTabContent(
            playerName = currentUser?.nickname ?: "Royal Player",
            playerId = currentUser?.livoId?.takeIf { it > 0L }?.toString() ?: "DEMO",
            avatarUrl = currentUser?.avatarUrl.orEmpty(),
            state = state,
            onToggleSound = { store.toggleSound() },
            onToggleAnimations = { store.toggleAnimations() },
            onResetDemo = {
              store.resetDemoAccount()
              Toast.makeText(context, "Demo coins reset to 50,000", Toast.LENGTH_SHORT).show()
            },
            onBackToVoiceRooms = onBackToSocialHome
          )
        }
      }
    }
  }

  if (showDailyBonusDialog) {
    AlertDialog(
      onDismissRequest = { showDailyBonusDialog = false },
      containerColor = CasinoColors.VelvetCard,
      title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.CardGiftcard, contentDescription = null, tint = CasinoColors.GoldBright)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Daily Bonus", fontFamily = CinzelDisplayFont, color = CasinoColors.GoldBright, fontWeight = FontWeight.Bold)
        }
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "Login every day to collect progressive virtual demo coins!",
            color = CasinoColors.MutedText,
            fontSize = 12.5.sp
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(LivoGamingUiState.DAILY_BONUS_REWARDS.indices.toList()) { idx ->
              val currentDayIdx = state.dailyBonusStreak % LivoGamingUiState.DAILY_BONUS_REWARDS.size
              val isToday = idx == currentDayIdx
              val reward = LivoGamingUiState.DAILY_BONUS_REWARDS[idx]
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isToday) CasinoColors.CrimsonRed.copy(alpha = 0.35f) else Color(0xFF140726),
                border = BorderStroke(1.dp, if (isToday) CasinoColors.GoldBright else CasinoColors.GoldPrimary.copy(alpha = 0.35f))
              ) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                  Text("Day ${idx + 1}", color = CasinoColors.MutedText, fontSize = 10.sp)
                  Text(formatDemoCoins(reward), color = CasinoColors.GoldBright, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
              }
            }
          }
          DemoCoinsBadge()
        }
      },
      confirmButton = {
        GlossyGoldButton(
          text = if (state.canClaimDailyBonus) "Claim +${formatDemoCoins(state.nextDailyBonusAmount)}" else "Claimed Today",
          enabled = state.canClaimDailyBonus,
          onClick = {
            store.claimDailyBonus()
              .onSuccess {
                Toast.makeText(context, "Claimed +${formatDemoCoins(it)} demo coins!", Toast.LENGTH_SHORT).show()
                showDailyBonusDialog = false
              }
              .onFailure {
                Toast.makeText(context, it.message ?: "Already claimed", Toast.LENGTH_SHORT).show()
              }
          }
        )
      },
      dismissButton = {
        TextButton(onClick = { showDailyBonusDialog = false }) {
          Text("Close", color = CasinoColors.MutedText)
        }
      }
    )
  }

  if (showAddCoinsDialog) {
    AlertDialog(
      onDismissRequest = { showAddCoinsDialog = false },
      containerColor = CasinoColors.VelvetCard,
      title = {
        Text("Add Demo Coins", fontFamily = CinzelDisplayFont, color = CasinoColors.GoldBright, fontWeight = FontWeight.Bold)
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          DemoCoinsBadge()
          Text(
            text = "Virtual coins for entertainment only. No real money, no deposits, no withdrawals.",
            color = CasinoColors.MutedText,
            fontSize = 12.sp
          )
          listOf(10_000L, 25_000L, 50_000L, 100_000L).forEach { pack ->
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = Color(0xFF140726),
              border = BorderStroke(1.dp, CasinoColors.GoldPrimary.copy(alpha = 0.55f)),
              modifier = Modifier
                .fillMaxWidth()
                .clickable {
                  store.addDemoCoins(pack, "Demo Refill")
                  Toast.makeText(context, "+${formatDemoCoins(pack)} virtual coins added!", Toast.LENGTH_SHORT).show()
                  showAddCoinsDialog = false
                }
                .testTag("demo_pack_$pack")
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
              ) {
                Text("₵ ${formatDemoCoins(pack)}", color = CasinoColors.GoldBright, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                Text("FREE DEMO", color = CasinoColors.EmeraldWin, fontWeight = FontWeight.Bold, fontSize = 11.sp)
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showAddCoinsDialog = false }) {
          Text("Done", color = CasinoColors.GoldBright)
        }
      }
    )
  }

  if (showNotificationsDialog) {
    AlertDialog(
      onDismissRequest = { showNotificationsDialog = false },
      containerColor = CasinoColors.VelvetCard,
      title = {
        Text("Notifications", fontFamily = CinzelDisplayFont, color = CasinoColors.GoldBright, fontWeight = FontWeight.Bold)
      },
      text = {
        Column(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())
        ) {
          state.notifications.forEach { n ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = Color(0xFF140726),
              border = BorderStroke(0.7.dp, CasinoColors.GoldPrimary.copy(alpha = 0.35f)),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text(n.title, color = CasinoColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                Spacer(modifier = Modifier.height(2.dp))
                Text(n.message, color = CasinoColors.MutedText, fontSize = 11.5.sp)
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showNotificationsDialog = false }) {
          Text("Close", color = CasinoColors.GoldBright)
        }
      }
    )
  }

  if (showSettingsDialog) {
    AlertDialog(
      onDismissRequest = { showSettingsDialog = false },
      containerColor = CasinoColors.VelvetCard,
      title = {
        Text("Gaming Settings", fontFamily = CinzelDisplayFont, color = CasinoColors.GoldBright, fontWeight = FontWeight.Bold)
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
          ) {
            Text("Sound Effects", color = CasinoColors.IvoryText, fontSize = 13.5.sp)
            Switch(checked = state.soundEnabled, onCheckedChange = { store.toggleSound() })
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
          ) {
            Text("Card & Wheel Animations", color = CasinoColors.IvoryText, fontSize = 13.5.sp)
            Switch(checked = state.animationsEnabled, onCheckedChange = { store.toggleAnimations() })
          }
          HorizontalDivider(color = CasinoColors.GoldPrimary.copy(alpha = 0.25f))
          OutlinedButton(
            onClick = {
              store.resetDemoAccount()
              showSettingsDialog = false
              Toast.makeText(context, "Demo progress reset to 50,000 coins", Toast.LENGTH_SHORT).show()
            },
            border = BorderStroke(1.dp, CasinoColors.CrimsonRed),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
          ) {
            Text("Reset Demo Balance (50,000)", color = CasinoColors.RubyGlow, fontWeight = FontWeight.Bold)
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showSettingsDialog = false }) {
          Text("Done", color = CasinoColors.GoldBright)
        }
      }
    )
  }
}

@Composable
private fun GamingHomeTabContent(
  playerName: String,
  avatarUrl: String,
  state: LivoGamingUiState,
  arcadeConfigs: Map<String, ArcadeGameConfig>,
  onAddCoins: () -> Unit,
  onDailyBonus: () -> Unit,
  onNotifications: () -> Unit,
  onSettings: () -> Unit,
  onProfileClick: () -> Unit,
  onOpenDragonTiger: () -> Unit,
  onOpenTeenPatti: () -> Unit,
  onOpenCasinoHub: () -> Unit,
  onOpenArcadeGame: (ArcadeGameId) -> Unit,
  onBackToVoiceRooms: () -> Unit
) {
  LazyColumn(
    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
    modifier = Modifier
      .fillMaxSize()
      .statusBarsPadding()
      .testTag("gaming_home_screen")
  ) {
    // Top Royal Header
    item {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onBackToVoiceRooms,
            modifier = Modifier
              .clip(CircleShape)
              .background(Color(0x991A0B31))
              .border(0.9.dp, CasinoColors.GoldPrimary.copy(alpha = 0.5f), CircleShape)
              .testTag("gaming_back_to_social")
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Back to LIVO Voice Rooms",
              tint = CasinoColors.GoldBright,
              modifier = Modifier.size(18.dp)
            )
          }
          Spacer(modifier = Modifier.width(6.dp))
          LivoCrownBrandLogo()
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          Box {
            IconButton(
              onClick = onNotifications,
              modifier = Modifier.testTag("gaming_notifications_button")
            ) {
              Icon(
                imageVector = Icons.Default.Notifications,
                contentDescription = "Notifications",
                tint = CasinoColors.GoldBright
              )
            }
            if (state.unreadNotificationsCount > 0) {
              Box(
                modifier = Modifier
                  .align(Alignment.TopEnd)
                  .padding(top = 10.dp, end = 10.dp)
                  .size(8.dp)
                  .clip(CircleShape)
                  .background(CasinoColors.RubyGlow)
              )
            }
          }
          IconButton(
            onClick = onSettings,
            modifier = Modifier.testTag("gaming_settings_button")
          ) {
            Icon(
              imageVector = Icons.Default.Settings,
              contentDescription = "Settings",
              tint = CasinoColors.MutedText
            )
          }
        }
      }
    }

    // Profile + Coin Balance + Daily Bonus Strip
    item {
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xCC18082E),
        border = BorderStroke(1.2.dp, CasinoColors.GoldPrimary.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.padding(12.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .weight(1f)
                .clickable(onClick = onProfileClick)
            ) {
              UserAvatar(photoUrl = avatarUrl, size = 40.dp)
              Spacer(modifier = Modifier.width(10.dp))
              Column {
                Text(
                  text = playerName,
                  color = CasinoColors.IvoryText,
                  fontWeight = FontWeight.Bold,
                  fontSize = 14.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                DemoCoinsBadge()
              }
            }
            Spacer(modifier = Modifier.width(8.dp))
            CasinoCoinPill(balance = state.balance, onAddCoinsClick = onAddCoins)
          }

          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            GlossyGoldButton(
              text = if (state.canClaimDailyBonus) "Daily Bonus" else "Bonus Ready Soon",
              onClick = onDailyBonus,
              height = 44.dp,
              leadingIcon = {
                Icon(Icons.Default.CardGiftcard, contentDescription = null, tint = Color(0xFF251200), modifier = Modifier.size(16.dp))
              },
              modifier = Modifier.weight(1f).testTag("gaming_daily_bonus_button")
            )
            GlossyGoldButton(
              text = "+ Demo Coins",
              onClick = onAddCoins,
              isCrimson = true,
              height = 44.dp,
              modifier = Modifier.weight(1f).testTag("gaming_home_add_coins_cta")
            )
          }
        }
      }
    }

    // Section Title
    item {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp)
      ) {
        Text(
          text = "FEATURED GAMES",
          fontFamily = CinzelDisplayFont,
          color = CasinoColors.GoldBright,
          fontSize = 15.sp,
          fontWeight = FontWeight.Bold,
          letterSpacing = 1.5.sp
        )
        Text(
          text = "6 Playable Modes",
          color = CasinoColors.MutedText,
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold
        )
      }
    }

    // 1. DRAGON TIGER Card
    item {
      FeaturedGameBannerCard(
        title = "DRAGON TIGER",
        subtitle = "Red Dragon vs Blue Tiger • High Card Wins",
        tag = "HOT • 8:1 TIE",
        accentColor = CasinoColors.RubyGlow,
        imageRes = R.drawable.img_game_dragon_tiger,
        testTag = "game_card_dragon_tiger",
        onClick = onOpenDragonTiger
      )
    }

    // 2. TEEN PATTI Card
    item {
      FeaturedGameBannerCard(
        title = "TEEN PATTI",
        subtitle = "Classic 3-Card Table • Call, Raise & Show",
        tag = "ROYAL TABLE",
        accentColor = CasinoColors.GoldPrimary,
        imageRes = R.drawable.img_game_teen_patti,
        testTag = "game_card_teen_patti",
        onClick = onOpenTeenPatti
      )
    }

    // 3. CASINO GAMES Card
    item {
      FeaturedGameBannerCard(
        title = "CASINO GAMES",
        subtitle = "Slots • Lucky Wheel • Roulette • Blackjack",
        tag = "4 VIP GAMES",
        accentColor = CasinoColors.NeonPurple,
        imageRes = R.drawable.img_game_casino_suite,
        testTag = "game_card_casino_games",
        onClick = onOpenCasinoHub
      )
    }

    // 4. LIVO FREE-PLAY ARCADE (7 ORIGINAL GAMES)
    item {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, start = 2.dp, end = 2.dp)
      ) {
        Text(
          text = "FREE-PLAY ARCADE",
          fontFamily = CinzelDisplayFont,
          color = CasinoColors.GoldBright,
          fontSize = 15.sp,
          fontWeight = FontWeight.Bold,
          letterSpacing = 1.4.sp
        )
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = Color(0x3310B981),
          border = BorderStroke(0.8.dp, CasinoColors.EmeraldWin.copy(alpha = 0.65f))
        ) {
          Text(
            text = "7 GAMES • NO WAGERING",
            color = CasinoColors.EmeraldWin,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
          )
        }
      }
    }

    items(ArcadeGameId.entries, key = { "arcade_${it.id}" }) { gameId ->
      val cfg = arcadeConfigs[gameId.id]
      val enabled = cfg?.isEnabled ?: true
      val maint = cfg?.maintenanceMode ?: false
      val playable = enabled && !maint
      val title = cfg?.displayName?.ifBlank { gameId.defaultTitle } ?: gameId.defaultTitle
      val badgeText = when {
        maint -> "MAINTENANCE"
        !enabled -> "OFF"
        else -> "LIVE • FREE"
      }
      val badgeColor = when {
        maint -> CasinoColors.GoldBright
        !enabled -> CasinoColors.RubyGlow
        else -> CasinoColors.EmeraldWin
      }
      ArcadeHubGameCard(
        gameId = gameId,
        title = title,
        badgeText = badgeText,
        badgeColor = badgeColor,
        enabled = playable,
        onClick = { onOpenArcadeGame(gameId) }
      )
    }
  }
}

@Composable
private fun ArcadeHubGameCard(
  gameId: ArcadeGameId,
  title: String,
  badgeText: String,
  badgeColor: Color,
  enabled: Boolean,
  onClick: () -> Unit
) {
  Card(
    shape = RoundedCornerShape(18.dp),
    border = BorderStroke(1.2.dp, if (enabled) CasinoColors.GoldPrimary.copy(alpha = 0.7f) else Color(0x5594A3B8)),
    colors = CardDefaults.cardColors(containerColor = Color(0xD9120822)),
    modifier = Modifier
      .fillMaxWidth()
      .height(106.dp)
      .clickable(enabled = enabled, onClick = onClick)
      .testTag("arcade_hub_card_${gameId.id}")
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxSize()
    ) {
      Box(
        modifier = Modifier
          .width(126.dp)
          .fillMaxHeight()
      ) {
        Image(
          painter = painterResource(arcadeDrawableRes(gameId)),
          contentDescription = title,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize()
        )
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.horizontalGradient(
                listOf(Color.Transparent, Color(0xCC120822))
              )
            )
        )
      }
      Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
          .weight(1f)
          .padding(horizontal = 10.dp, vertical = 10.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = badgeColor.copy(alpha = 0.18f),
            border = BorderStroke(0.7.dp, badgeColor.copy(alpha = 0.65f))
          ) {
            Text(
              text = badgeText,
              color = badgeColor,
              fontSize = 8.5.sp,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
          }
          Text(
            text = if (gameId.category == "Skill Arcade") "SKILL" else "SYNCED",
            color = CasinoColors.MutedText,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold
          )
        }
        Text(
          text = title,
          fontFamily = CinzelDisplayFont,
          color = CasinoColors.GoldBright,
          fontWeight = FontWeight.Bold,
          fontSize = 14.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = gameId.subtitle,
          color = CasinoColors.IvoryText.copy(alpha = 0.8f),
          fontSize = 10.5.sp,
          maxLines = 2,
          lineHeight = 13.sp,
          overflow = TextOverflow.Ellipsis
        )
      }
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.padding(end = 12.dp)
      ) {
        Button(
          onClick = onClick,
          enabled = enabled,
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = CasinoColors.GoldPrimary,
            contentColor = Color(0xFF1F0F00),
            disabledContainerColor = Color(0x3364748B),
            disabledContentColor = Color(0xFF94A3B8)
          ),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
          modifier = Modifier
            .height(48.dp)
            .widthIn(min = 66.dp)
            .testTag("arcade_hub_play_${gameId.id}")
        ) {
          Text(if (enabled) "PLAY" else "OFF", fontWeight = FontWeight.ExtraBold, fontSize = 11.5.sp)
        }
      }
    }
  }
}

@Composable
private fun FeaturedGameBannerCard(
  title: String,
  subtitle: String,
  tag: String,
  accentColor: Color,
  @DrawableRes imageRes: Int,
  testTag: String,
  onClick: () -> Unit
) {
  val pulse = rememberInfiniteTransition(label = "card_pulse_$title")
  val scale by pulse.animateFloat(
    initialValue = 1f,
    targetValue = 1.035f,
    animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "btn_scale"
  )

  Card(
    shape = RoundedCornerShape(22.dp),
    border = BorderStroke(1.6.dp, Brush.horizontalGradient(listOf(CasinoColors.GoldPrimary, accentColor, CasinoColors.GoldBright))),
    elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
    colors = CardDefaults.cardColors(containerColor = CasinoColors.VelvetCard),
    modifier = Modifier
      .fillMaxWidth()
      .height(198.dp)
      .clickable(onClick = onClick)
      .testTag(testTag)
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      Image(
        painter = painterResource(id = imageRes),
        contentDescription = title,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )
      // Dramatic gradient scrim for crystal-clear typography
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              listOf(
                Color(0x4407040E),
                Color(0x660B0418),
                Color(0xEE090312)
              )
            )
          )
      )

      // Top-left neon pill badge
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = accentColor.copy(alpha = 0.88f),
        border = BorderStroke(0.9.dp, CasinoColors.GoldBright.copy(alpha = 0.8f)),
        modifier = Modifier
          .align(Alignment.TopStart)
          .padding(12.dp)
      ) {
        Text(
          text = tag,
          color = Color.White,
          fontSize = 10.sp,
          fontWeight = FontWeight.ExtraBold,
          letterSpacing = 0.9.sp,
          modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
      }

      // Bottom Title + Subtitle + Glossy Play Now button
      Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
          .align(Alignment.BottomStart)
          .fillMaxWidth()
          .padding(14.dp)
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
          Text(
            text = title,
            fontFamily = CinzelDisplayFont,
            color = CasinoColors.GoldBright,
            fontSize = 21.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.4.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = subtitle,
            fontFamily = JakartaSansFont,
            color = Color(0xFFF3E8FF),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        GlossyGoldButton(
          text = "PLAY NOW",
          onClick = onClick,
          height = 42.dp,
          modifier = Modifier.scale(scale)
        )
      }
    }
  }
}

@Composable
private fun GamingLeaderboardTabContent(entries: List<GamingLeaderboardEntry>) {
  val top3 = entries.take(3)
  LazyColumn(
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier
      .fillMaxSize()
      .statusBarsPadding()
      .testTag("gaming_leaderboard_screen")
  ) {
    item {
      Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text(
          text = "ROYAL LEADERBOARD",
          fontFamily = CinzelDisplayFont,
          color = CasinoColors.GoldBright,
          fontSize = 20.sp,
          fontWeight = FontWeight.ExtraBold,
          letterSpacing = 1.6.sp
        )
        Text("Top virtual coin players (demo rankings)", color = CasinoColors.MutedText, fontSize = 11.5.sp)
      }
    }

    if (top3.size >= 3) {
      item {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.Bottom,
          modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
        ) {
          PodiumCard(top3[1], Color(0xFFE2E8F0), 118, Modifier.weight(1f))
          PodiumCard(top3[0], CasinoColors.GoldBright, 140, Modifier.weight(1.1f))
          PodiumCard(top3[2], Color(0xFFCD7F32), 110, Modifier.weight(1f))
        }
      }
    }

    items(entries, key = { "${it.rank}_${it.name}" }) { entry ->
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (entry.isCurrentPlayer) CasinoColors.CrimsonRed.copy(alpha = 0.28f) else Color(0xCC18082E),
        border = BorderStroke(
          1.dp,
          if (entry.isCurrentPlayer) CasinoColors.GoldBright else CasinoColors.GoldPrimary.copy(alpha = 0.35f)
        ),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
          Text(
            text = "#${entry.rank}",
            fontFamily = CinzelDisplayFont,
            color = if (entry.rank <= 3) CasinoColors.GoldBright else CasinoColors.MutedText,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 15.sp,
            modifier = Modifier.width(36.dp)
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = if (entry.isCurrentPlayer) "${entry.name} (You)" else entry.name,
              color = CasinoColors.IvoryText,
              fontWeight = FontWeight.Bold,
              fontSize = 13.5.sp
            )
            Text(
              text = "${entry.badge} • ${entry.totalWins} wins",
              color = CasinoColors.MutedText,
              fontSize = 11.sp
            )
          }
          Text(
            text = "₵ ${formatDemoCoins(entry.coins)}",
            color = CasinoColors.GoldBright,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 13.sp
          )
        }
      }
    }
  }
}

@Composable
private fun PodiumCard(
  entry: GamingLeaderboardEntry,
  accent: Color,
  heightDp: Int,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = Color(0xDD1A0930),
    border = BorderStroke(1.3.dp, accent),
    modifier = modifier.height(heightDp.dp)
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
      modifier = Modifier.padding(8.dp)
    ) {
      Icon(
        painter = painterResource(id = R.drawable.ic_crown),
        contentDescription = null,
        tint = accent,
        modifier = Modifier.size(if (entry.rank == 1) 26.dp else 20.dp)
      )
      Text("#${entry.rank}", fontFamily = CinzelDisplayFont, color = accent, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
      Text(entry.name, color = CasinoColors.IvoryText, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Spacer(modifier = Modifier.height(3.dp))
      Text("₵ ${formatDemoCoins(entry.coins)}", color = CasinoColors.GoldBright, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    }
  }
}

@Composable
private fun GamingWalletTabContent(
  state: LivoGamingUiState,
  onClaimDailyBonus: () -> Unit,
  onAddDemoCoins: (Long, String) -> Unit
) {
  var txFilter by remember { mutableStateOf("ALL") } // ALL, CREDITS, BETS
  val filtered = remember(state.transactions, txFilter) {
    when (txFilter) {
      "CREDITS" -> state.transactions.filter { it.amountDelta > 0 }
      "BETS" -> state.transactions.filter { it.amountDelta < 0 }
      else -> state.transactions
    }
  }
  val sdf = remember { SimpleDateFormat("MMM dd • HH:mm", Locale.getDefault()) }

  LazyColumn(
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier
      .fillMaxSize()
      .statusBarsPadding()
      .testTag("gaming_wallet_screen")
  ) {
    item {
      Card(
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.5.dp, CasinoColors.GoldVerticalGradient),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier
            .fillMaxWidth()
            .background(
              Brush.linearGradient(listOf(Color(0xFF3E1068), Color(0xFF7A0C24), Color(0xFF1A072E)))
            )
            .padding(20.dp)
        ) {
          DemoCoinsBadge()
          Spacer(modifier = Modifier.height(10.dp))
          Text("Available Virtual Coins", color = CasinoColors.MutedText, fontSize = 12.sp)
          Text(
            text = "₵ ${formatDemoCoins(state.balance)}",
            fontFamily = CinzelDisplayFont,
            color = CasinoColors.GoldBright,
            fontSize = 30.sp,
            fontWeight = FontWeight.ExtraBold
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "No real-money deposits, withdrawals, or payment processing.",
            color = Color(0xFFE9D5FF),
            fontSize = 10.5.sp,
            textAlign = TextAlign.Center
          )
        }
      }
    }

    item {
      GlossyGoldButton(
        text = if (state.canClaimDailyBonus) "Claim Daily Bonus (+${formatDemoCoins(state.nextDailyBonusAmount)})" else "Daily Bonus Claimed",
        enabled = state.canClaimDailyBonus,
        onClick = onClaimDailyBonus,
        leadingIcon = { Icon(Icons.Default.CardGiftcard, contentDescription = null, tint = Color(0xFF251200), modifier = Modifier.size(18.dp)) },
        modifier = Modifier.fillMaxWidth().testTag("wallet_daily_bonus_button")
      )
    }

    item {
      Text(
        text = "DEMO COIN REWARDS",
        fontFamily = CinzelDisplayFont,
        color = CasinoColors.GoldBright,
        fontSize = 13.5.sp,
        fontWeight = FontWeight.Bold
      )
      Spacer(modifier = Modifier.height(6.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        listOf(5_000L, 25_000L, 100_000L).forEach { amt ->
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xCC1A0930),
            border = BorderStroke(1.dp, CasinoColors.GoldPrimary.copy(alpha = 0.6f)),
            modifier = Modifier
              .weight(1f)
              .clickable { onAddDemoCoins(amt, "Free Demo Pack") }
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier.padding(vertical = 10.dp)
            ) {
              Text("+${amt / 1_000}K", color = CasinoColors.GoldBright, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
              Text("Demo Free", color = CasinoColors.EmeraldWin, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }

    item {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        listOf("ALL" to "All", "CREDITS" to "Earned / Bonus", "BETS" to "Usage / Bets").forEach { (key, label) ->
          FilterChip(
            selected = txFilter == key,
            onClick = { txFilter = key },
            label = { Text(label, fontSize = 11.sp) }
          )
        }
      }
    }

    items(filtered, key = { it.id }) { tx ->
      val isPositive = tx.amountDelta >= 0L
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xCC160829),
        border = BorderStroke(0.7.dp, CasinoColors.GoldPrimary.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(tx.gameOrSource, color = CasinoColors.IvoryText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text("${tx.note} • ${sdf.format(Date(tx.timestampMillis))}", color = CasinoColors.MutedText, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          Column(horizontalAlignment = Alignment.End) {
            Text(
              text = (if (isPositive) "+" else "") + formatDemoCoins(tx.amountDelta),
              color = if (isPositive) CasinoColors.EmeraldWin else CasinoColors.RubyGlow,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 13.sp
            )
            Text("Bal: ${formatDemoCoins(tx.balanceAfter)}", color = CasinoColors.MutedText, fontSize = 9.5.sp)
          }
        }
      }
    }
  }
}

@Composable
private fun GamingSupportTabContent(
  state: LivoGamingUiState,
  onSubmitTicket: (String, String) -> Boolean
) {
  var subject by remember { mutableStateOf("") }
  var message by remember { mutableStateOf("") }
  var expandedFaq by remember { mutableStateOf<Int?>(0) }

  val faqs = listOf(
    "Are these real-money casino games?" to "No. LIVO Gaming uses virtual demo coins strictly for entertainment. There are no real-money deposits, withdrawals, or payment processing.",
    "How do Dragon Tiger rules work?" to "Two cards are dealt: Dragon (Red) and Tiger (Blue). Ace is lowest (1) and King is highest (13). Higher card wins 1:1. Tie pays 8:1 and refunds 50% of Dragon/Tiger bets.",
    "How do Teen Patti rankings work?" to "From highest to lowest: Trail (Three of a Kind), Pure Sequence (A-K-Q > A-2-3), Sequence, Color (Flush), Pair, and High Card.",
    "How do I get more demo coins?" to "Claim your Daily Bonus every 24 hours, or tap + Demo Coins on the Home screen or Wallet tab anytime for free virtual coins."
  )

  LazyColumn(
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier
      .fillMaxSize()
      .statusBarsPadding()
      .testTag("gaming_support_screen")
  ) {
    item {
      Text(
        text = "HELP & SUPPORT",
        fontFamily = CinzelDisplayFont,
        color = CasinoColors.GoldBright,
        fontSize = 20.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 1.4.sp
      )
    }

    items(faqs.indices.toList()) { idx ->
      val (q, a) = faqs[idx]
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xCC18082E),
        border = BorderStroke(0.9.dp, CasinoColors.GoldPrimary.copy(alpha = 0.35f)),
        modifier = Modifier
          .fillMaxWidth()
          .clickable { expandedFaq = if (expandedFaq == idx) null else idx }
      ) {
        Column(modifier = Modifier.padding(12.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, tint = CasinoColors.GoldBright, modifier = Modifier.size(17.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text(q, color = CasinoColors.IvoryText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            Icon(
              imageVector = if (expandedFaq == idx) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
              contentDescription = null,
              tint = CasinoColors.GoldBright
            )
          }
          AnimatedVisibility(visible = expandedFaq == idx) {
            Text(
              text = a,
              color = CasinoColors.MutedText,
              fontSize = 12.sp,
              lineHeight = 17.sp,
              modifier = Modifier.padding(top = 8.dp)
            )
          }
        }
      }
    }

    item {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xCC18082E),
        border = BorderStroke(1.dp, CasinoColors.GoldPrimary.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(14.dp)) {
          Text("Contact Support", fontFamily = CinzelDisplayFont, color = CasinoColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 15.sp)
          OutlinedTextField(
            value = subject,
            onValueChange = { subject = it },
            label = { Text("Subject") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
              focusedTextColor = Color.White,
              unfocusedTextColor = Color.White,
              focusedBorderColor = CasinoColors.GoldBright,
              unfocusedBorderColor = CasinoColors.GoldPrimary.copy(alpha = 0.4f)
            ),
            modifier = Modifier.fillMaxWidth()
          )
          OutlinedTextField(
            value = message,
            onValueChange = { message = it },
            label = { Text("How can we help?") },
            minLines = 3,
            maxLines = 4,
            colors = OutlinedTextFieldDefaults.colors(
              focusedTextColor = Color.White,
              unfocusedTextColor = Color.White,
              focusedBorderColor = CasinoColors.GoldBright,
              unfocusedBorderColor = CasinoColors.GoldPrimary.copy(alpha = 0.4f)
            ),
            modifier = Modifier.fillMaxWidth()
          )
          GlossyGoldButton(
            text = "Submit Request",
            onClick = {
              if (onSubmitTicket(subject, message)) {
                subject = ""
                message = ""
              }
            },
            modifier = Modifier.fillMaxWidth()
          )
        }
      }
    }

    if (state.supportTickets.isNotEmpty()) {
      item {
        Text("Your Tickets (${state.supportTickets.size})", color = CasinoColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
      }
      items(state.supportTickets, key = { it.id }) { t ->
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = Color(0xCC140726),
          border = BorderStroke(0.7.dp, CasinoColors.GoldPrimary.copy(alpha = 0.3f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(12.dp)) {
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
              Text("${t.id} • ${t.subject}", color = CasinoColors.IvoryText, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
              Text(t.status, color = CasinoColors.EmeraldWin, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            }
            Text(t.message, color = CasinoColors.MutedText, fontSize = 11.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
          }
        }
      }
    }
  }
}

@Composable
private fun GamingProfileTabContent(
  playerName: String,
  playerId: String,
  avatarUrl: String,
  state: LivoGamingUiState,
  onToggleSound: () -> Unit,
  onToggleAnimations: () -> Unit,
  onResetDemo: () -> Unit,
  onBackToVoiceRooms: () -> Unit
) {
  LazyColumn(
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier
      .fillMaxSize()
      .statusBarsPadding()
      .testTag("gaming_profile_screen")
  ) {
    item {
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xCC18082E),
        border = BorderStroke(1.3.dp, CasinoColors.GoldPrimary.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.padding(18.dp)
        ) {
          UserAvatar(photoUrl = avatarUrl, size = 72.dp)
          Spacer(modifier = Modifier.height(8.dp))
          Text(playerName, fontFamily = CinzelDisplayFont, color = CasinoColors.GoldBright, fontSize = 18.sp, fontWeight = FontWeight.Bold)
          Text("Player ID: $playerId", color = CasinoColors.MutedText, fontSize = 12.sp)
          Spacer(modifier = Modifier.height(6.dp))
          DemoCoinsBadge()
        }
      }
    }

    item {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        StatBox("Games", "${state.totalGamesPlayed}", Modifier.weight(1f))
        StatBox("Wins", "${state.totalWins}", Modifier.weight(1f))
        StatBox("Win Rate", "${state.winRatePercent}%", Modifier.weight(1f))
        StatBox("Best Win", formatDemoCoins(state.biggestWin), Modifier.weight(1.2f))
      }
    }

    item {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xCC18082E),
        border = BorderStroke(0.9.dp, CasinoColors.GoldPrimary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(12.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Sound Effects", color = CasinoColors.IvoryText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Switch(checked = state.soundEnabled, onCheckedChange = { onToggleSound() })
          }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Card Animations", color = CasinoColors.IvoryText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Switch(checked = state.animationsEnabled, onCheckedChange = { onToggleAnimations() })
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
              onClick = onBackToVoiceRooms,
              border = BorderStroke(1.dp, CasinoColors.GoldPrimary),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) {
              Text("Voice Rooms", color = CasinoColors.GoldBright, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
              onClick = onResetDemo,
              border = BorderStroke(1.dp, CasinoColors.CrimsonRed),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) {
              Text("Reset Demo", color = CasinoColors.RubyGlow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }

    item {
      Text(
        text = "RECENT GAME HISTORY (${state.history.size})",
        fontFamily = CinzelDisplayFont,
        color = CasinoColors.GoldBright,
        fontSize = 13.5.sp,
        fontWeight = FontWeight.Bold
      )
    }

    if (state.history.isEmpty()) {
      item {
        Text("Play Dragon Tiger, Teen Patti, or Casino Games to record your history.", color = CasinoColors.MutedText, fontSize = 12.sp)
      }
    } else {
      items(state.history.take(20), key = { it.id }) { h ->
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = Color(0xCC140726),
          border = BorderStroke(0.7.dp, if (h.isWin) CasinoColors.EmeraldWin.copy(alpha = 0.5f) else CasinoColors.CrimsonRed.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(h.gameName, color = CasinoColors.IvoryText, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
              Text(h.summary, color = CasinoColors.MutedText, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
              text = if (h.winAmount > 0L) "+${formatDemoCoins(h.winAmount)}" else "-${formatDemoCoins(h.betAmount)}",
              color = if (h.isWin) CasinoColors.EmeraldWin else CasinoColors.RubyGlow,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 12.5.sp
            )
          }
        }
      }
    }
  }
}

@Composable
private fun StatBox(label: String, value: String, modifier: Modifier = Modifier) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = Color(0xCC18082E),
    border = BorderStroke(0.8.dp, CasinoColors.GoldPrimary.copy(alpha = 0.4f)),
    modifier = modifier
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp)
    ) {
      Text(value, color = CasinoColors.GoldBright, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, maxLines = 1)
      Text(label, color = CasinoColors.MutedText, fontSize = 10.sp)
    }
  }
}
