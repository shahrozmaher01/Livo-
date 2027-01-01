package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.CoinEconomyRules
import com.example.data.model.LevelTierConfigEntity
import com.example.data.model.UserLevelProgressEntity
import com.example.data.repository.LivoRepository

enum class LevelBadgeSystem(val key: String) {
  WEALTH("WEALTH"),
  CHARM("CHARM")
}

data class LevelBadgeTierSpec(
  val system: LevelBadgeSystem,
  val tierIndex: Int, // 1..11
  val minLevel: Int,
  val maxLevel: Int,
  val rangeLabel: String,
  val tierName: String,
  @DrawableRes val emblemRes: Int,
  val pillStartHex: Long,
  val pillEndHex: Long,
  val pillBorderHex: Long,
  val primaryHex: Long,
  val secondaryHex: Long,
  val legacyEmoji: String
)

/**
 * Single source of truth for all 11 Wealth (shield) & 11 Charm (heart) badge tiers.
 * Exact colors & tier ranges mirror the official Wealth & Charm level reference sheets.
 */
object WealthCharmBadgeCatalog {

  val WEALTH_TIERS: List<LevelBadgeTierSpec> = listOf(
    LevelBadgeTierSpec(LevelBadgeSystem.WEALTH, 1, 1, 9, "1 – 9", "Gold / Bronze", R.drawable.ic_wealth_badge_t1, 0xFFC69353, 0xFF7B5020, 0xFFFFE4B5, 0xFFC68B3C, 0xFFFFE4A3, "🛡️"),
    LevelBadgeTierSpec(LevelBadgeSystem.WEALTH, 2, 10, 19, "10 – 19", "Pink", R.drawable.ic_wealth_badge_t2, 0xFFF472B6, 0xFFBE185D, 0xFFFCE7F3, 0xFFEC4899, 0xFFFBCFE8, "🛡️"),
    LevelBadgeTierSpec(LevelBadgeSystem.WEALTH, 3, 20, 29, "20 – 29", "Blue / Purple", R.drawable.ic_wealth_badge_t3, 0xFF818CF8, 0xFF3B82F6, 0xFFE0E7FF, 0xFF6366F1, 0xFFC7D2FE, "🛡️"),
    LevelBadgeTierSpec(LevelBadgeSystem.WEALTH, 4, 30, 39, "30 – 39", "Turquoise / Green", R.drawable.ic_wealth_badge_t4, 0xFF2DD4BF, 0xFF0D9488, 0xFFCCFBF1, 0xFF14B8A6, 0xFF99F6E4, "🛡️"),
    LevelBadgeTierSpec(LevelBadgeSystem.WEALTH, 5, 40, 49, "40 – 49", "Orange / Gold", R.drawable.ic_wealth_badge_t5, 0xFFFBBF24, 0xFFD97706, 0xFFFEF3C7, 0xFFF59E0B, 0xFFFEF08A, "🛡️"),
    LevelBadgeTierSpec(LevelBadgeSystem.WEALTH, 6, 50, 59, "50 – 59", "Purple", R.drawable.ic_wealth_badge_t6, 0xFFC084FC, 0xFF7E22CE, 0xFFF3E8FF, 0xFF9333EA, 0xFFE9D5FF, "🛡️"),
    LevelBadgeTierSpec(LevelBadgeSystem.WEALTH, 7, 60, 69, "60 – 69", "Green", R.drawable.ic_wealth_badge_t7, 0xFF4ADE80, 0xFF15803D, 0xFFDCFCE7, 0xFF22C55E, 0xFFBBF7D0, "🛡️"),
    LevelBadgeTierSpec(LevelBadgeSystem.WEALTH, 8, 70, 79, "70 – 79", "Blue / Cyan", R.drawable.ic_wealth_badge_t8, 0xFF38BDF8, 0xFF0369A1, 0xFFE0F2FE, 0xFF0EA5E9, 0xFFBAE6FD, "🛡️"),
    LevelBadgeTierSpec(LevelBadgeSystem.WEALTH, 9, 80, 89, "80 – 89", "Pink / Purple", R.drawable.ic_wealth_badge_t9, 0xFFE879F9, 0xFF9333EA, 0xFFF5D0FE, 0xFFD946EF, 0xFFFBCFE8, "🛡️"),
    LevelBadgeTierSpec(LevelBadgeSystem.WEALTH, 10, 90, 99, "90 – 99", "Orange / Gold", R.drawable.ic_wealth_badge_t10, 0xFFFB923C, 0xFFB45309, 0xFFFEF08A, 0xFFF97316, 0xFFFDE68A, "👑"),
    LevelBadgeTierSpec(LevelBadgeSystem.WEALTH, 11, 100, 100, "100", "Red / Gold", R.drawable.ic_wealth_badge_t11, 0xFFEF4444, 0xFF991B1B, 0xFFFDE047, 0xFFDC2626, 0xFFFEF08A, "🐉")
  )

  val CHARM_TIERS: List<LevelBadgeTierSpec> = listOf(
    LevelBadgeTierSpec(LevelBadgeSystem.CHARM, 1, 1, 9, "1 – 9", "Cyan", R.drawable.ic_charm_badge_t1, 0xFF22D3EE, 0xFF0284C7, 0xFFE0F7FA, 0xFF06B6D4, 0xFFA5F3FC, "💙"),
    LevelBadgeTierSpec(LevelBadgeSystem.CHARM, 2, 10, 19, "10 – 19", "Green", R.drawable.ic_charm_badge_t2, 0xFF4ADE80, 0xFF059669, 0xFFDCFCE7, 0xFF22C55E, 0xFFBBF7D0, "💚"),
    LevelBadgeTierSpec(LevelBadgeSystem.CHARM, 3, 20, 29, "20 – 29", "Blue", R.drawable.ic_charm_badge_t3, 0xFF60A5FA, 0xFF1D4ED8, 0xFFDBEAFE, 0xFF3B82F6, 0xFFBFDBFE, "💙"),
    LevelBadgeTierSpec(LevelBadgeSystem.CHARM, 4, 30, 39, "30 – 39", "Purple", R.drawable.ic_charm_badge_t4, 0xFFC084FC, 0xFF6D28D9, 0xFFF3E8FF, 0xFF9333EA, 0xFFE9D5FF, "💜"),
    LevelBadgeTierSpec(LevelBadgeSystem.CHARM, 5, 40, 49, "40 – 49", "Pink", R.drawable.ic_charm_badge_t5, 0xFFF472B6, 0xFFDB2777, 0xFFFCE7F3, 0xFFEC4899, 0xFFFBCFE8, "💗"),
    LevelBadgeTierSpec(LevelBadgeSystem.CHARM, 6, 50, 59, "50 – 59", "Orange / Pink", R.drawable.ic_charm_badge_t6, 0xFFFB923C, 0xFFE11D48, 0xFFFED7AA, 0xFFFB7185, 0xFFFDE68A, "💖"),
    LevelBadgeTierSpec(LevelBadgeSystem.CHARM, 7, 60, 69, "60 – 69", "Purple / Pink", R.drawable.ic_charm_badge_t7, 0xFFE879F9, 0xFFA21CAF, 0xFFF5D0FE, 0xFFD946EF, 0xFFFBCFE8, "💜"),
    LevelBadgeTierSpec(LevelBadgeSystem.CHARM, 8, 70, 79, "70 – 79", "Blue / Purple", R.drawable.ic_charm_badge_t8, 0xFF818CF8, 0xFF4F46E5, 0xFFE0E7FF, 0xFF6366F1, 0xFFBAE6FD, "💎"),
    LevelBadgeTierSpec(LevelBadgeSystem.CHARM, 9, 80, 89, "80 – 89", "Red", R.drawable.ic_charm_badge_t9, 0xFFF87171, 0xFFB91C1C, 0xFFFDE68A, 0xFFEF4444, 0xFFFECACA, "❤️"),
    LevelBadgeTierSpec(LevelBadgeSystem.CHARM, 10, 90, 99, "90 – 99", "Orange / Gold", R.drawable.ic_charm_badge_t10, 0xFFFBBF24, 0xFFEA580C, 0xFFFEF08A, 0xFFF97316, 0xFFFEF08A, "🧡"),
    LevelBadgeTierSpec(LevelBadgeSystem.CHARM, 11, 100, 100, "100", "Purple / Gold", R.drawable.ic_charm_badge_t11, 0xFFD946EF, 0xFF7E22CE, 0xFFFDE047, 0xFFD946EF, 0xFFFEF08A, "👑")
  )

  fun tierIndexForLevel(level: Int): Int {
    val safe = level.coerceIn(1, 100)
    return if (safe >= 100) 11 else (safe / 10) + 1
  }

  fun wealthTierFor(level: Int): LevelBadgeTierSpec =
    WEALTH_TIERS[tierIndexForLevel(level) - 1]

  fun charmTierFor(level: Int): LevelBadgeTierSpec =
    CHARM_TIERS[tierIndexForLevel(level) - 1]

  fun tierFor(level: Int, systemType: String): LevelBadgeTierSpec =
    if (systemType.equals("CHARM", ignoreCase = true)) charmTierFor(level) else wealthTierFor(level)

  fun tiersFor(system: LevelBadgeSystem): List<LevelBadgeTierSpec> =
    if (system == LevelBadgeSystem.CHARM) CHARM_TIERS else WEALTH_TIERS

  fun requiredExpForLevel(level: Int): Long =
    CoinEconomyRules.cumulativeCoinsForLevel(level)
}

/**
 * Renders the Wealth Level Shield Badge with the user's ACTUAL dynamic level number (1–100).
 */
@Composable
fun WealthLevelBadge(
  level: Int,
  compact: Boolean = false,
  modifier: Modifier = Modifier
) {
  val safeLevel = level.coerceIn(1, 100)
  val spec = WealthCharmBadgeCatalog.wealthTierFor(safeLevel)
  LevelTierBadgeContent(
    spec = spec,
    displayLevel = safeLevel,
    compact = compact,
    contentDescription = "Wealth Level $safeLevel (${spec.tierName})",
    modifier = modifier.testTag("wealth_badge_lv_$safeLevel")
  )
}

/**
 * Renders the Charm Level Heart Badge with the user's ACTUAL dynamic level number (1–100).
 */
@Composable
fun CharmLevelBadge(
  level: Int,
  compact: Boolean = false,
  modifier: Modifier = Modifier
) {
  val safeLevel = level.coerceIn(1, 100)
  val spec = WealthCharmBadgeCatalog.charmTierFor(safeLevel)
  LevelTierBadgeContent(
    spec = spec,
    displayLevel = safeLevel,
    compact = compact,
    contentDescription = "Charm Level $safeLevel (${spec.tierName})",
    modifier = modifier.testTag("charm_badge_lv_$safeLevel")
  )
}

@Composable
private fun LevelTierBadgeContent(
  spec: LevelBadgeTierSpec,
  displayLevel: Int,
  compact: Boolean,
  contentDescription: String,
  modifier: Modifier = Modifier
) {
  val emblemSize: Dp = if (compact) 20.dp else 30.dp
  val pillHeight: Dp = if (compact) 15.dp else 21.dp
  val pillStartPad: Dp = if (compact) 14.dp else 22.dp
  val pillEndPad: Dp = if (compact) 6.dp else 9.dp
  val minPillWidth: Dp = if (compact) 34.dp else 54.dp
  val fontSize = if (compact) 9.sp else 12.sp
  val pillStartOffset: Dp = if (compact) 5.dp else 8.dp

  Box(
    contentAlignment = Alignment.CenterStart,
    modifier = modifier.wrapContentSize()
  ) {
    // Gradient pill capsule behind right half of emblem (matches Reference Images 1 & 2)
    Box(
      contentAlignment = Alignment.CenterEnd,
      modifier = Modifier
        .padding(start = pillStartOffset)
        .widthIn(min = minPillWidth)
        .height(pillHeight)
        .shadow(elevation = if (compact) 1.dp else 3.dp, shape = RoundedCornerShape(999.dp))
        .clip(RoundedCornerShape(999.dp))
        .background(
          Brush.horizontalGradient(
            listOf(Color(spec.pillStartHex), Color(spec.pillEndHex))
          )
        )
        .border(
          width = if (compact) 0.9.dp else 1.2.dp,
          color = Color(spec.pillBorderHex).copy(alpha = 0.92f),
          shape = RoundedCornerShape(999.dp)
        )
        .padding(start = pillStartPad, end = pillEndPad)
    ) {
      Text(
        text = displayLevel.toString(),
        color = Color.White,
        fontSize = fontSize,
        fontWeight = FontWeight.ExtraBold,
        lineHeight = fontSize,
        maxLines = 1,
        softWrap = false,
        textAlign = TextAlign.Center
      )
    }

    // Crisp transparent VectorDrawable Shield (Wealth) or Heart (Charm) emblem on left
    Image(
      painter = painterResource(spec.emblemRes),
      contentDescription = contentDescription,
      contentScale = ContentScale.Fit,
      modifier = Modifier.size(emblemSize)
    )
  }
}

/**
 * Full-featured My Level showcase sheet faithfully recreating Reference Images 1 & 2:
 * - Wealth level | Charm level tabs with crisp underline
 * - Explanatory description
 * - Live user level card showing actual badge, EXP, progress bar & tier
 * - Complete 11-tier dark-navy reference table (Level | Icon) highlighting the user's current tier
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyLevelShowcaseSheet(
  levelProgress: UserLevelProgressEntity,
  repository: LivoRepository,
  initialSystem: LevelBadgeSystem = LevelBadgeSystem.WEALTH,
  onDismiss: () -> Unit
) {
  var selectedSystem by remember { mutableStateOf(initialSystem) }
  val isWealth = selectedSystem == LevelBadgeSystem.WEALTH
  val activeLevel = (if (isWealth) levelProgress.wealthLevel else levelProgress.charmLevel).coerceIn(1, 100)
  val activeExp = (if (isWealth) levelProgress.wealthPoints else levelProgress.charmPoints).coerceAtLeast(0L)
  val activeTier = if (isWealth) {
    WealthCharmBadgeCatalog.wealthTierFor(activeLevel)
  } else {
    WealthCharmBadgeCatalog.charmTierFor(activeLevel)
  }
  val tierConfigs by repository.charmWealthLevels
    .observeTierConfigs(selectedSystem.key)
    .collectAsState(initial = emptyList())

  val curReq = remember(tierConfigs, activeLevel) {
    tierConfigs.firstOrNull { it.level == activeLevel }?.requiredPoints
      ?: WealthCharmBadgeCatalog.requiredExpForLevel(activeLevel)
  }
  val nextReq = remember(tierConfigs, activeLevel) {
    if (activeLevel >= 100) curReq
    else tierConfigs.firstOrNull { it.level == activeLevel + 1 }?.requiredPoints
      ?: WealthCharmBadgeCatalog.requiredExpForLevel(activeLevel + 1)
  }
  val progressFraction = if (activeLevel >= 100) 1f else {
    val span = (nextReq - curReq).coerceAtLeast(1L)
    ((activeExp - curReq).coerceAtLeast(0L).toFloat() / span.toFloat()).coerceIn(0f, 1f)
  }

  val sheetBg = Color(0xFF10132C)
  val tableCardBg = Color(0xFF1A1E3D)
  val dividerColor = Color(0xFF2B315A)
  val tiers = WealthCharmBadgeCatalog.tiersFor(selectedSystem)
  val stepList = remember(selectedSystem, tierConfigs) {
    (1..99).map { lv ->
      val reqCur = tierConfigs.firstOrNull { it.level == lv }?.requiredPoints
        ?: WealthCharmBadgeCatalog.requiredExpForLevel(lv)
      val reqNext = tierConfigs.firstOrNull { it.level == lv + 1 }?.requiredPoints
        ?: WealthCharmBadgeCatalog.requiredExpForLevel(lv + 1)
      Triple(lv, lv + 1, (reqNext - reqCur).coerceAtLeast(1L))
    }
  }
  val stepListState = androidx.compose.foundation.lazy.rememberLazyListState()
  LaunchedEffect(activeLevel) {
    // Items before stepList: 0 = description, 1 = current card, 2 = table header, 3+ = step (lv -> lv+1)
    val stepIdx = (activeLevel - 1).coerceIn(0, (stepList.size - 1).coerceAtLeast(0))
    val targetIdx = if (activeLevel <= 1) 0 else (stepIdx + 3).coerceIn(0, stepList.size + 2)
    stepListState.scrollToItem(targetIdx)
  }

  androidx.compose.ui.window.Dialog(
    onDismissRequest = onDismiss,
    properties = androidx.compose.ui.window.DialogProperties(
      usePlatformDefaultWidth = false,
      decorFitsSystemWindows = false
    )
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(sheetBg)
        .statusBarsPadding()
        .navigationBarsPadding()
        .testTag("my_level_showcase_sheet")
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 16.dp, vertical = 8.dp)
      ) {
      // Top Tabs Row matching Reference Images 1 & 2
      Box(modifier = Modifier.fillMaxWidth()) {
        Row(
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .padding(end = 36.dp)
        ) {
          LevelSystemTabButton(
            label = "Wealth level",
            selected = isWealth,
            onClick = { selectedSystem = LevelBadgeSystem.WEALTH },
            modifier = Modifier.testTag("my_level_tab_wealth")
          )
          Spacer(modifier = Modifier.width(26.dp))
          LevelSystemTabButton(
            label = "Charm level",
            selected = !isWealth,
            onClick = { selectedSystem = LevelBadgeSystem.CHARM },
            modifier = Modifier.testTag("my_level_tab_charm")
          )
        }
        IconButton(
          onClick = onDismiss,
          modifier = Modifier
            .align(Alignment.CenterEnd)
            .testTag("my_level_close_button")
        ) {
          Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "Close My Level",
            tint = Color(0xFFCBD5E1),
            modifier = Modifier.size(20.dp)
          )
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      // Scrollable body
      LazyColumn(
        state = stepListState,
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
      ) {
        // Explanatory text matching reference screenshot wording
        item {
          Text(
            text = if (isWealth) {
              "Send gifts to earn wealth experience points. Level up step-by-step from Lv.1 → Lv.2 up to Lv.100."
            } else {
              "Receive gifts to earn charm experience points. Level up step-by-step from Lv.1 → Lv.2 up to Lv.100."
            },
            color = Color(0xFFE2E8F0),
            fontSize = 13.5.sp,
            lineHeight = 19.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 4.dp)
          )
        }

        // Current Live Level & Progress Card (with actual dynamic badge & EXP)
        item {
          Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(activeTier.primaryHex).copy(alpha = 0.14f),
            border = BorderStroke(1.2.dp, Color(activeTier.pillBorderHex).copy(alpha = 0.65f)),
            modifier = Modifier
              .fillMaxWidth()
              .testTag(if (isWealth) "profile_wealth_level_card" else "profile_charm_level_card")
          ) {
            Column(
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.padding(14.dp)
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = if (isWealth) "My Wealth Level" else "My Charm Level",
                    color = Color(0xFFCBD5E1),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium
                  )
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                      text = if (activeLevel >= 100) "Lv.100 MAX" else "Lv.$activeLevel → Lv.${activeLevel + 1}",
                      color = Color.White,
                      fontSize = 18.sp,
                      fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                      text = activeTier.tierName,
                      color = Color(activeTier.secondaryHex),
                      fontSize = 12.sp,
                      fontWeight = FontWeight.SemiBold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                  }
                }
                if (isWealth) {
                  WealthLevelBadge(level = activeLevel)
                } else {
                  CharmLevelBadge(level = activeLevel)
                }
              }

              LinearProgressIndicator(
                progress = { progressFraction },
                color = Color(activeTier.pillStartHex),
                trackColor = Color(0xFF0F172A),
                modifier = Modifier
                  .fillMaxWidth()
                  .height(8.dp)
                  .clip(RoundedCornerShape(4.dp))
              )

              Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
              ) {
                Text(
                  text = if (isWealth) "Wealth EXP: $activeExp" else "Charm EXP: $activeExp",
                  color = Color(0xFFE2E8F0),
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.SemiBold
                )
                Text(
                  text = if (activeLevel >= 100) "MAX LEVEL REACHED" else "${(nextReq - activeExp).coerceAtLeast(0L)} EXP to Lv.${activeLevel + 1}",
                  color = Color(0xFF94A3B8),
                  fontSize = 11.sp
                )
              }
            }
          }
        }

        // Step-by-Step Header (1 -> 2, 2 -> 3 ... 99 -> 100)
        item {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
              .background(tableCardBg)
              .padding(horizontal = 16.dp, vertical = 12.dp)
          ) {
            Text("Step", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.2f))
            Text("EXP Needed", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Text("Badge", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
          }
        }

        items(stepList.size, key = { idx -> "${selectedSystem.key}_step_$idx" }) { idx ->
          val (fromLv, toLv, expDelta) = stepList[idx]
          val isCurrentStep = activeLevel == fromLv
          val isCompleted = activeLevel >= toLv
          val stepTier = if (isWealth) WealthCharmBadgeCatalog.wealthTierFor(toLv) else WealthCharmBadgeCatalog.charmTierFor(toLv)
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = when {
              isCurrentStep -> Color(stepTier.primaryHex).copy(alpha = 0.24f)
              isCompleted -> Color(0xFF15293A).copy(alpha = 0.72f)
              else -> tableCardBg
            },
            border = BorderStroke(
              width = if (isCurrentStep) 1.4.dp else 0.7.dp,
              color = if (isCurrentStep) Color(stepTier.pillBorderHex) else dividerColor
            ),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("level_step_${selectedSystem.key.lowercase()}_${fromLv}_$toLv")
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
              Column(modifier = Modifier.weight(1.2f)) {
                Text(
                  text = "Lv.$fromLv  →  Lv.$toLv",
                  color = if (isCurrentStep) Color.White else if (isCompleted) Color(0xFF86EFAC) else Color(0xFFE2E8F0),
                  fontSize = 14.sp,
                  fontWeight = if (isCurrentStep) FontWeight.ExtraBold else FontWeight.SemiBold
                )
                Text(
                  text = when {
                    isCurrentStep -> "Current Step"
                    isCompleted -> "Unlocked"
                    else -> "Locked"
                  },
                  color = when {
                    isCurrentStep -> Color(stepTier.secondaryHex)
                    isCompleted -> Color(0xFF4ADE80)
                    else -> Color(0xFF94A3B8)
                  },
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold
                )
              }
              Text(
                text = String.format("%,d", expDelta),
                color = Color(0xFFFDE68A),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
              )
              Box(contentAlignment = Alignment.CenterEnd, modifier = Modifier.weight(0.9f)) {
                if (isWealth) WealthLevelBadge(level = toLv, compact = true) else CharmLevelBadge(level = toLv, compact = true)
              }
            }
          }
        }
      }
      }
    }
  }
}

@Composable
private fun LevelSystemTabButton(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val textColor by animateColorAsState(
    targetValue = if (selected) Color.White else Color(0xFF94A3B8),
    label = "level_tab_color"
  )
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = modifier
      .minimumInteractiveComponentSize()
      .clickable(onClick = onClick)
      .padding(horizontal = 8.dp, vertical = 6.dp)
  ) {
    Text(
      text = label,
      color = textColor,
      fontSize = 17.sp,
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      maxLines = 1
    )
    Spacer(modifier = Modifier.height(5.dp))
    Box(
      modifier = Modifier
        .width(28.dp)
        .height(3.dp)
        .clip(RoundedCornerShape(2.dp))
        .background(if (selected) Color.White else Color.Transparent)
    )
  }
}
