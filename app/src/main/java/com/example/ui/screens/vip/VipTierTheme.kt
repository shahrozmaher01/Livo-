package com.example.ui.screens.vip

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.toArgb
import com.example.data.model.ChatBubbleEntity
import com.example.data.model.SoundWaveEntity

/**
 * Distinct per-VIP-level luxury dragon visual palettes matching the reference videos:
 * - VIP1: Obsidian & Royal Amber Gold
 * - VIP2: Frost Ice-Blue & Silver Dragon
 * - VIP3: Emerald Jade & Molten Gold Dragon
 * - VIP4: Royal Amethyst & Platinum
 * - VIP5: Diamond Sapphire & Cyan
 * - VIP6: Celestial Crimson-Rose & Gold
 * - VIP7: Imperial Sovereign Gold & Crimson
 */
data class VipTierVisualTheme(
  val level: Int,
  val title: String,
  val bgDark: Color,
  val cardTop: Color,
  val cardMid: Color,
  val cardBottom: Color,
  val accentBright: Color,
  val accentPrimary: Color,
  val accentDeep: Color,
  val textSoft: Color,
  val pillBg: Color,
  val pillText: Color,
  val buttonStart: Color,
  val buttonMid: Color,
  val buttonEnd: Color,
  val buttonText: Color,
  val rgbScale: Triple<Float, Float, Float>
) {
  /**
   * Subtle channel grading tint that shifts the dragon hero/crest/ride artworks
   * cleanly into each tier's signature elemental palette without distorting contrast.
   */
  fun artworkColorFilter(): ColorFilter? = if (level == 1) {
    null
  } else {
    val (r, g, b) = rgbScale
    ColorFilter.colorMatrix(
      ColorMatrix(
        floatArrayOf(
          r, 0.08f, 0.06f, 0f, 0f,
          0.06f, g, 0.08f, 0f, 0f,
          0.05f, 0.08f, b, 0f, 0f,
          0f, 0f, 0f, 1f, 0f
        )
      )
    )
  }
}

object VipTierThemes {
  // Unlocked privileges ALWAYS glow warm metallic gold; locked ones render sleek silver (matching both reference videos).
  val PrivilegeGoldBright = Color(0xFFFFE58A)
  val PrivilegeGoldRich = Color(0xFFD8A43B)
  val PrivilegeSilverBright = Color(0xFFD0D5DD)
  val PrivilegeSilverMuted = Color(0xFF5D6570)
  val PrivilegeSilverBg = Color(0xFF1B1E24)

  private val themes: Map<Int, VipTierVisualTheme> = mapOf(
    1 to VipTierVisualTheme(
      level = 1,
      title = "Royal Obsidian Gold",
      bgDark = Color(0xFF0B0805),
      cardTop = Color(0xFF4A310B),
      cardMid = Color(0xFF211507),
      cardBottom = Color(0xFF120C04),
      accentBright = Color(0xFFFFE58A),
      accentPrimary = Color(0xFFD8A43B),
      accentDeep = Color(0xFF8C6622),
      textSoft = Color(0xFFEBDAB8),
      pillBg = Color(0xFF281B08),
      pillText = Color(0xFFFFE58A),
      buttonStart = Color(0xFFE7B64C),
      buttonMid = Color(0xFFFFE58A),
      buttonEnd = Color(0xFFC89128),
      buttonText = Color(0xFF261603),
      rgbScale = Triple(1.0f, 1.0f, 1.0f)
    ),
    2 to VipTierVisualTheme(
      level = 2,
      title = "Frost Ice Dragon",
      bgDark = Color(0xFF040F17),
      cardTop = Color(0xFF0D445E),
      cardMid = Color(0xFF072332),
      cardBottom = Color(0xFF04131C),
      accentBright = Color(0xFFA5F3FC),
      accentPrimary = Color(0xFF38BDF8),
      accentDeep = Color(0xFF0E7490),
      textSoft = Color(0xFFCDEEFB),
      pillBg = Color(0xFF072736),
      pillText = Color(0xFFA5F3FC),
      buttonStart = Color(0xFF67E8F9),
      buttonMid = Color(0xFFBAE6FD),
      buttonEnd = Color(0xFF38BDF8),
      buttonText = Color(0xFF052436),
      rgbScale = Triple(0.55f, 1.05f, 1.55f)
    ),
    3 to VipTierVisualTheme(
      level = 3,
      title = "Emerald Jade Dragon",
      bgDark = Color(0xFF04120A),
      cardTop = Color(0xFF0D522E),
      cardMid = Color(0xFF072A18),
      cardBottom = Color(0xFF04160D),
      accentBright = Color(0xFFA7F3D0),
      accentPrimary = Color(0xFF10B981),
      accentDeep = Color(0xFF047857),
      textSoft = Color(0xFFCFFCE6),
      pillBg = Color(0xFF072E19),
      pillText = Color(0xFFA7F3D0),
      buttonStart = Color(0xFF4ADE80),
      buttonMid = Color(0xFFBBF7D0),
      buttonEnd = Color(0xFF10B981),
      buttonText = Color(0xFF052B17),
      rgbScale = Triple(0.52f, 1.38f, 0.78f)
    ),
    4 to VipTierVisualTheme(
      level = 4,
      title = "Royal Sapphire Dragon",
      bgDark = Color(0xFF070B1E),
      cardTop = Color(0xFF1E2759),
      cardMid = Color(0xFF0F1433),
      cardBottom = Color(0xFF070A1C),
      accentBright = Color(0xFFC4B5FD),
      accentPrimary = Color(0xFF6366F1),
      accentDeep = Color(0xFF3730A3),
      textSoft = Color(0xFFDDE3FF),
      pillBg = Color(0xFF141B40),
      pillText = Color(0xFFC4B5FD),
      buttonStart = Color(0xFFE0E7FF),
      buttonMid = Color(0xFFF8FAFC),
      buttonEnd = Color(0xFF93C5FD),
      buttonText = Color(0xFF0F172A),
      rgbScale = Triple(0.84f, 0.78f, 1.56f)
    ),
    5 to VipTierVisualTheme(
      level = 5,
      title = "Molten Fire Dragon",
      bgDark = Color(0xFF160803),
      cardTop = Color(0xFF7C2D12),
      cardMid = Color(0xFF3B1206),
      cardBottom = Color(0xFF1A0803),
      accentBright = Color(0xFFFDE68A),
      accentPrimary = Color(0xFFF97316),
      accentDeep = Color(0xFFC2410C),
      textSoft = Color(0xFFFFE4C7),
      pillBg = Color(0xFF421608),
      pillText = Color(0xFFFDE68A),
      buttonStart = Color(0xFFFED7AA),
      buttonMid = Color(0xFFFEF3C7),
      buttonEnd = Color(0xFFF59E0B),
      buttonText = Color(0xFF291003),
      rgbScale = Triple(1.48f, 0.84f, 0.42f)
    ),
    6 to VipTierVisualTheme(
      level = 6,
      title = "Crimson Flame Dragon",
      bgDark = Color(0xFF150404),
      cardTop = Color(0xFF7F1D1D),
      cardMid = Color(0xFF3B0B0B),
      cardBottom = Color(0xFF180404),
      accentBright = Color(0xFFFDE68A),
      accentPrimary = Color(0xFFEF4444),
      accentDeep = Color(0xFF991B1B),
      textSoft = Color(0xFFFEE2E2),
      pillBg = Color(0xFF450A0A),
      pillText = Color(0xFFFDE68A),
      buttonStart = Color(0xFFFEE2E2),
      buttonMid = Color(0xFFFFF7ED),
      buttonEnd = Color(0xFFFCA5A5),
      buttonText = Color(0xFF3B0909),
      rgbScale = Triple(1.56f, 0.56f, 0.44f)
    ),
    7 to VipTierVisualTheme(
      level = 7,
      title = "Imperial Violet Dragon",
      bgDark = Color(0xFF10041C),
      cardTop = Color(0xFF581C87),
      cardMid = Color(0xFF2E0C4F),
      cardBottom = Color(0xFF140524),
      accentBright = Color(0xFFFDE68A),
      accentPrimary = Color(0xFFA855F7),
      accentDeep = Color(0xFF6B21A8),
      textSoft = Color(0xFFF3E8FF),
      pillBg = Color(0xFF2E1065),
      pillText = Color(0xFFFDE68A),
      buttonStart = Color(0xFFF3E8FF),
      buttonMid = Color(0xFFFAF5FF),
      buttonEnd = Color(0xFFD8B4FE),
      buttonText = Color(0xFF290742),
      rgbScale = Triple(1.18f, 0.58f, 1.62f)
    )
  )

  fun forLevel(level: Int): VipTierVisualTheme = themes[level.coerceIn(1, 7)] ?: themes.getValue(1)

  fun levelFromVipItemId(itemId: String, prefix: String): Int? {
    val clean = itemId.trim()
    if (!clean.startsWith("${prefix}_")) return null
    return clean.removePrefix("${prefix}_").substringBefore("_").toIntOrNull()?.coerceIn(1, 7)
  }

  fun syntheticChatBubble(itemId: String): ChatBubbleEntity? {
    val lvl = levelFromVipItemId(itemId, "vip_bubble") ?: return null
    val theme = forLevel(lvl)
    return ChatBubbleEntity(
      bubbleId = itemId,
      name = "VIP $lvl ${theme.title} Bubble",
      description = "Exclusive VIP $lvl chat bubble",
      mediaUrl = "",
      bgColorHex = theme.cardTop.toArgb().toLong() and 0xFFFFFFFFL,
      borderColorHex = theme.accentBright.toArgb().toLong() and 0xFFFFFFFFL,
      textColorHex = theme.textSoft.toArgb().toLong() and 0xFFFFFFFFL,
      isFree = false,
      isVipOnly = true
    )
  }

  fun syntheticSoundWave(itemId: String): SoundWaveEntity? {
    val lvl = levelFromVipItemId(itemId, "vip_voice_wave") ?: return null
    val theme = forLevel(lvl)
    return SoundWaveEntity(
      waveId = itemId,
      name = "VIP $lvl ${theme.title} Voice Wave",
      description = "Exclusive VIP $lvl acoustic speaking ring",
      mediaUrl = "",
      animationPattern = "RIPPLE_GOLD",
      primaryColorHex = theme.accentBright.toArgb().toLong() and 0xFFFFFFFFL,
      secondaryColorHex = theme.accentPrimary.toArgb().toLong() and 0xFFFFFFFFL,
      isFree = false
    )
  }
}
