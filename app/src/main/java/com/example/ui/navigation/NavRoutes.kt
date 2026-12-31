package com.example.ui.navigation

sealed class Screen(val route: String) {
  object Login : Screen("login")
  object Main : Screen("main")
  object Search : Screen("search")
  object VoiceRoom : Screen("voice_room/{roomId}") {
    fun createRoute(roomId: String) = "voice_room/${android.net.Uri.encode(roomId)}"
  }
  object ChatDetail : Screen("chat/{userId}") {
    fun createRoute(userId: String) = "chat/$userId"
  }
  object Wallet : Screen("wallet")
  object Backpack : Screen("backpack")
  object Agency : Screen("agency?agencyId={agencyId}") {
    fun createRoute(agencyId: String = "") = if (agencyId.isBlank()) "agency" else "agency?agencyId=${android.net.Uri.encode(agencyId)}"
  }
  object AdminPanel : Screen("admin_panel?panelId={panelId}") {
    fun createRoute(panelId: String = "") = if (panelId.isBlank()) "admin_panel" else "admin_panel?panelId=$panelId"
  }
  object Events : Screen("events")
  object Notifications : Screen("notifications")
  object EditProfile : Screen("edit_profile")
  object Rankings : Screen("rankings")
  object Reels : Screen("reels?reelId={reelId}&openComments={openComments}&storyId={storyId}") {
    fun createRoute(
      reelId: String = "",
      openComments: Boolean = false,
      storyId: String = ""
    ): String {
      val parts = buildList {
        if (reelId.isNotBlank()) add("reelId=$reelId")
        if (openComments) add("openComments=true")
        if (storyId.isNotBlank()) add("storyId=$storyId")
      }
      return if (parts.isEmpty()) "reels" else "reels?${parts.joinToString("&")}"
    }
  }
  object VipCenter : Screen("vip_center")
  object CpDetails : Screen("cp_details")
  object ThemeSettings : Screen("theme_settings")
  object LanguageSettings : Screen("language_settings")
  object AccountSecurity : Screen("account_security")
  object GreedyCatLobby : Screen("greedy_cat_lobby")
  object GreedyCatPlay : Screen("greedy_cat_play")
  object RoomsHub : Screen("rooms_hub")
  object GamesHub : Screen("games_hub")
  object DragonTiger : Screen("game_dragon_tiger")
  object TeenPatti : Screen("game_teen_patti")
  object ArcadeGame : Screen("arcade_game/{gameId}") {
    fun createRoute(gameId: String) = "arcade_game/${android.net.Uri.encode(gameId)}"
  }
  object RegionCenter : Screen("region_center")
}

enum class BottomTab(val title: String) {
  HOME("Home"),
  MOMENT("MILO"),
  CHAT("Chat"),
  ME("Me");

  companion object {
    val REEL get() = MOMENT
    val PROFILE get() = ME
  }
}
