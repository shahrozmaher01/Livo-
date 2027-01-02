package com.example.ui.screens.cp

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CoupleRelationshipEntity
import com.example.data.model.CpCatalog
import com.example.data.model.CpHeartEntity
import com.example.data.model.CpHistoryEntity
import com.example.data.model.CpLevelConfigEntity
import com.example.data.model.CpLevelDesignEntity
import com.example.data.model.UserEntity
import com.example.ui.components.CpLevelArtworkCard
import com.example.ui.components.FullCpRelationshipCard
import com.example.ui.components.UserAvatar
import com.example.ui.theme.LivoRose
import java.text.SimpleDateFormat
import java.util.*

private val CpPurpleTop = Color(0xFF16052D)
private val CpPurpleMid = Color(0xFF280B4D)
private val CpPurpleBot = Color(0xFF120424)
private val CpCardSurface = Color(0xFF230A44)
private val CpGoldBright = Color(0xFFFDE047)
private val CpGoldRich = Color(0xFFD4A036)
private val CpTextMuted = Color(0xFFD2C4F6)
private val CpCardBorder = Color(0xFFD4A036)

@Composable
fun CpIntimacyDescriptionContent(
  currentUser: UserEntity?,
  activeCouple: CoupleRelationshipEntity?,
  levelDesign: CpLevelDesignEntity? = null,
  activeCpHeart: CpHeartEntity? = null,
  totalCp: Long,
  currentLevel: Int,
  levelConfigs: List<CpLevelConfigEntity>,
  history: List<CpHistoryEntity>,
  contentPadding: PaddingValues,
  onUnbindCouple: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  val clampedLevel = currentLevel.coerceIn(1, CpCatalog.MAX_LEVEL)
  val userId = currentUser?.id.orEmpty()
  val isP1Me = activeCouple != null && activeCouple.partnerOneId == userId
  val partnerOneName = when {
    activeCouple == null -> currentUser?.nickname?.takeIf { it.isNotBlank() } ?: "You"
    isP1Me -> activeCouple.partnerTwoName.ifBlank { "Partner" }
    else -> activeCouple.partnerOneName.ifBlank { "Partner" }
  }
  val partnerTwoName = when {
    activeCouple == null -> "Partner"
    isP1Me -> currentUser?.nickname?.takeIf { it.isNotBlank() } ?: activeCouple.partnerOneName.ifBlank { "You" }
    else -> currentUser?.nickname?.takeIf { it.isNotBlank() } ?: activeCouple.partnerTwoName.ifBlank { "You" }
  }
  val partnerOneAvatar = when {
    activeCouple == null -> currentUser?.avatarUrl.orEmpty()
    isP1Me -> activeCouple.partnerTwoAvatar
    else -> activeCouple.partnerOneAvatar
  }
  val partnerTwoAvatar = when {
    activeCouple == null -> ""
    isP1Me -> currentUser?.avatarUrl?.takeIf { it.isNotBlank() } ?: activeCouple.partnerOneAvatar
    else -> currentUser?.avatarUrl?.takeIf { it.isNotBlank() } ?: activeCouple.partnerTwoAvatar
  }

  val dateFmt = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()) }

  val effectiveConfigs = remember(levelConfigs) {
    (1..CpCatalog.MAX_LEVEL).map { lv ->
      levelConfigs.firstOrNull { it.level == lv } ?: CpCatalog.styleFor(lv).let { s ->
        CpLevelConfigEntity(
          level = s.level,
          title = s.title,
          minCpThreshold = s.minThreshold,
          badgeColorHex = s.primaryHex,
          accentColorHex = s.secondaryHex,
          badgeEmoji = s.badgeEmoji,
          perksDescription = s.perksSummary
        )
      }
    }
  }

  val currentThreshold = effectiveConfigs.firstOrNull { it.level == clampedLevel }?.minCpThreshold ?: 10_000L
  val nextThreshold = effectiveConfigs.firstOrNull { it.level == clampedLevel + 1 }?.minCpThreshold
  val progress = if (clampedLevel >= CpCatalog.MAX_LEVEL || nextThreshold == null) {
    1f
  } else {
    ((totalCp - currentThreshold).toFloat() / (nextThreshold - currentThreshold).coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          listOf(CpPurpleTop, CpPurpleMid, CpPurpleBot, CpPurpleTop)
        )
      )
      .testTag("cp_intimacy_description_root")
  ) {
    // Subtle royal golden bokeh aura matching MILO theme
    Canvas(modifier = Modifier.fillMaxSize()) {
      val w = size.width
      val h = size.height
      drawCircle(
        color = CpGoldRich.copy(alpha = 0.08f),
        radius = w * 0.48f,
        center = Offset(w * 0.5f, 100.dp.toPx()),
        style = Stroke(width = 18.dp.toPx())
      )
      val sparkles = listOf(
        Offset(w * 0.14f, h * 0.08f) to 6f,
        Offset(w * 0.86f, h * 0.06f) to 8f,
        Offset(w * 0.24f, h * 0.18f) to 5f,
        Offset(w * 0.78f, h * 0.21f) to 6f,
        Offset(w * 0.08f, h * 0.42f) to 7f,
        Offset(w * 0.92f, h * 0.48f) to 7f
      )
      sparkles.forEach { (pt, r) ->
        drawCircle(color = CpGoldBright.copy(alpha = 0.25f), radius = r, center = pt)
      }
    }

    LazyColumn(
      contentPadding = PaddingValues(
        top = contentPadding.calculateTopPadding() + 8.dp,
        bottom = contentPadding.calculateBottomPadding() + 28.dp,
        start = 14.dp,
        end = 14.dp
      ),
      verticalArrangement = Arrangement.spacedBy(14.dp),
      modifier = Modifier.fillMaxSize()
    ) {
      // Hero Banner
      item(key = "cp_hero") {
        CpRoyalHeroHeader()
      }

      // Live full-width CP Couple Card (NO black box around frame) when actively bound
      if (activeCouple != null) {
        item(key = "cp_active_card") {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            FullCpRelationshipCard(
              relationship = activeCouple,
              levelDesign = levelDesign,
              customHeart = activeCpHeart,
              currentUserId = userId,
              currentUserName = currentUser?.nickname,
              currentUserAvatar = currentUser?.avatarUrl,
              modifier = Modifier.fillMaxWidth()
            )
            if (onUnbindCouple != null) {
              OutlinedButton(
                onClick = onUnbindCouple,
                border = BorderStroke(1.dp, LivoRose),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = LivoRose),
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .testTag("cp_unbind_button")
              ) {
                Text("Unbind CP Partner", fontWeight = FontWeight.Bold)
              }
            }
          }
        }
      }

      // Q1: How to become CP?
      item(key = "cp_q1") {
        CpRoyalInfoCard(testTag = "cp_q1_card") {
          CpRoyalQuestionHeader("How to become CP?")
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "A: When you send CP gifts worth more than 10,000 in total to someone you crush on, you two will become CP automatically and it will be shown on your homepage.",
            color = CpTextMuted,
            fontSize = 12.sp,
            lineHeight = 17.sp
          )
          Spacer(modifier = Modifier.height(10.dp))
          CpLevelArtworkCard(
            level = 1,
            leftName = partnerOneName,
            rightName = partnerTwoName,
            leftAvatar = partnerOneAvatar,
            rightAvatar = partnerTwoAvatar,
            customHeartUrl = activeCpHeart?.mediaUrl?.trim().orEmpty(),
            showCenterLevelPill = false,
            compact = true,
            modifier = Modifier.fillMaxWidth()
          )
        }
      }

      // Q2: How to upgrade the CP level? (STRICTLY Levels 1 to 3!)
      item(key = "cp_q2") {
        CpRoyalInfoCard(testTag = "cp_q2_card") {
          CpRoyalQuestionHeader("How to upgrade the CP level?")
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "A: The CP level is based on your shared Intimacy value (Levels 1–3).",
            color = CpTextMuted,
            fontSize = 12.sp
          )
          Spacer(modifier = Modifier.height(10.dp))

          // Real live intimacy progress
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF33115E),
            border = BorderStroke(0.9.dp, CpCardBorder.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
              Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
              ) {
                Text(
                  text = "Your CP: Lv.$clampedLevel • ${CpCatalog.styleFor(clampedLevel).title}",
                  color = CpGoldBright,
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.ExtraBold
                )
                Text(
                  text = "${String.format("%,d", totalCp)} Intimacy",
                  color = Color.White,
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Bold
                )
              }
              Spacer(modifier = Modifier.height(6.dp))
              LinearProgressIndicator(
                progress = { progress },
                color = CpGoldBright,
                trackColor = Color.White.copy(alpha = 0.16f),
                modifier = Modifier
                  .fillMaxWidth()
                  .height(7.dp)
                  .clip(RoundedCornerShape(4.dp))
              )
              Spacer(modifier = Modifier.height(5.dp))
              if (nextThreshold != null) {
                Text(
                  text = "Next tier: Lv.${clampedLevel + 1} (${String.format("%,d", nextThreshold)} Intimacy)",
                  color = CpTextMuted,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Medium
                )
              } else {
                Text(
                  text = "Max CP Level (${CpCatalog.MAX_LEVEL}) Reached",
                  color = CpGoldBright,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(14.dp))

          // Strictly 3 levels: Lv.1 Simple Love, Lv.2 Sweet Love, Lv.3 Torrid Love
          effectiveConfigs.forEach { cfg ->
            val rangeText = CpCatalog.thresholdRangeLabel(cfg.level)
            val displayName = cfg.title.ifBlank { CpCatalog.styleFor(cfg.level).title }
            val isUnlockedLevel = activeCouple != null && clampedLevel >= cfg.level
            val isThisLevelActive = activeCouple != null && clampedLevel == cfg.level
            Row(
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.fillMaxWidth()
            ) {
              Text(
                text = "Level ${cfg.level}: $rangeText",
                color = CpTextMuted,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold
              )
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text("CP name: ", color = CpTextMuted, fontSize = 11.5.sp)
                Text(
                  text = displayName,
                  color = CpGoldBright,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.ExtraBold
                )
              }
            }
            Spacer(modifier = Modifier.height(6.dp))
            CpLevelArtworkCard(
              level = cfg.level,
              leftName = if (isUnlockedLevel) partnerOneName else "Nobody",
              rightName = if (isUnlockedLevel) partnerTwoName else "Nobody",
              leftAvatar = if (isUnlockedLevel) partnerOneAvatar else "",
              rightAvatar = if (isUnlockedLevel) partnerTwoAvatar else "",
              customHeartUrl = if (isThisLevelActive) activeCpHeart?.mediaUrl?.trim().orEmpty() else "",
              showCenterLevelPill = false,
              compact = true,
              modifier = Modifier.fillMaxWidth()
            )
            if (cfg.level < CpCatalog.MAX_LEVEL) Spacer(modifier = Modifier.height(14.dp))
          }
        }
      }

      // Real CP Intimacy History (if any) — Q3 ("What can I get from becoming CP?") completely removed!
      if (history.isNotEmpty()) {
        item(key = "cp_history_card") {
          CpRoyalInfoCard(testTag = "cp_history_card") {
            CpRoyalQuestionHeader("Recent Intimacy History")
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              history.take(15).forEach { entry ->
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = Color(0xFF33115E),
                  border = BorderStroke(0.8.dp, CpCardBorder.copy(alpha = 0.35f)),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(10.dp)
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = "${entry.giftName} from ${entry.senderName}",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                      Text(
                        text = "${entry.sourceType} • ${dateFmt.format(Date(entry.timestamp))}",
                        color = CpTextMuted,
                        fontSize = 10.sp
                      )
                    }
                    Text(
                      text = "${if (entry.cpEarned >= 0) "+" else ""}${String.format("%,d", entry.cpEarned)}",
                      color = if (entry.cpEarned >= 0) Color(0xFF4ADE80) else LivoRose,
                      fontWeight = FontWeight.ExtraBold,
                      fontSize = 12.sp
                    )
                  }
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
private fun CpRoyalHeroHeader() {
  val inf = rememberInfiniteTransition(label = "cp_hero")
  val heartBeat by inf.animateFloat(
    initialValue = 0.94f,
    targetValue = 1.07f,
    animationSpec = infiniteRepeatable(tween(950, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "beat"
  )

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 6.dp, bottom = 2.dp)
  ) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
      Canvas(modifier = Modifier.fillMaxWidth(0.92f).height(46.dp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
          moveTo(0f, h * 0.16f)
          quadraticTo(w * 0.5f, -h * 0.10f, w, h * 0.16f)
          lineTo(w * 0.95f, h * 0.50f)
          lineTo(w, h * 0.84f)
          quadraticTo(w * 0.5f, h * 0.58f, 0f, h * 0.84f)
          lineTo(w * 0.05f, h * 0.50f)
          close()
        }
        drawPath(
          path = path,
          brush = Brush.horizontalGradient(listOf(Color(0xFF4C1D95), Color(0xFF7E22CE), Color(0xFF4C1D95)))
        )
        drawPath(
          path = path,
          color = CpGoldBright.copy(alpha = 0.85f),
          style = Stroke(width = 1.6.dp.toPx())
        )
      }
      Text(
        text = "CP Levels 1–3",
        color = CpGoldBright,
        fontSize = 17.sp,
        fontWeight = FontWeight.ExtraBold,
        fontStyle = FontStyle.Italic,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(bottom = 2.dp)
      )
    }

    Spacer(modifier = Modifier.height(6.dp))
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
      modifier = Modifier.scale(heartBeat)
    ) {
      Icon(
        imageVector = Icons.Rounded.Favorite,
        contentDescription = null,
        tint = Color(0xFFF472B6),
        modifier = Modifier.size(22.dp)
      )
      Icon(
        imageVector = Icons.Rounded.Diamond,
        contentDescription = null,
        tint = CpGoldBright,
        modifier = Modifier.size(18.dp)
      )
    }
  }
}

@Composable
private fun CpRoyalInfoCard(
  testTag: String,
  content: @Composable ColumnScope.() -> Unit
) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = CpCardSurface.copy(alpha = 0.96f),
    border = BorderStroke(1.1.dp, CpCardBorder.copy(alpha = 0.65f)),
    shadowElevation = 4.dp,
    modifier = Modifier
      .fillMaxWidth()
      .testTag(testTag)
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      content = content
    )
  }
}

@Composable
private fun CpRoyalQuestionHeader(title: String) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    Icon(
      imageVector = Icons.Rounded.Favorite,
      contentDescription = null,
      tint = Color(0xFFF472B6),
      modifier = Modifier.size(15.dp)
    )
    Text(
      text = "Q: $title",
      color = CpGoldBright,
      fontSize = 14.sp,
      fontWeight = FontWeight.ExtraBold
    )
  }
}

@Composable
private fun CpWideAnnouncementBanner(
  level: Int,
  leftName: String,
  rightName: String,
  leftAvatar: String,
  rightAvatar: String,
  caption: String
) {
  val inf = rememberInfiniteTransition(label = "cp_banner_$level")
  val pulse by inf.animateFloat(
    initialValue = 0.92f,
    targetValue = 1.12f,
    animationSpec = infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "pulse"
  )

  val (bgStart, bgMid, bgEnd, borderColor, heartTint) = when (level) {
    1 -> listOf(Color(0xFF4C1D95), Color(0xFFDB2777), Color(0xFF3B0764), Color(0xFFFFE082), Color(0xFFF9A8D4))
    2 -> listOf(Color(0xFF581C87), Color(0xFFC026D3), Color(0xFF6D28D9), Color(0xFFFDE68A), Color(0xFFF0ABFC))
    else -> listOf(Color(0xFF3B0764), Color(0xFFB45309), Color(0xFF7E22CE), CpGoldBright, CpGoldBright)
  }

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = Color.Transparent,
    border = BorderStroke(if (level >= 3) 1.8.dp else 1.3.dp, borderColor),
    modifier = Modifier
      .fillMaxWidth()
      .height(106.dp)
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.horizontalGradient(
            listOf(bgStart, bgMid, bgEnd)
          )
        )
    ) {
      if (level >= 3) {
        Icon(
          imageVector = Icons.Rounded.WorkspacePremium,
          contentDescription = null,
          tint = CpGoldBright,
          modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = 3.dp)
            .size(16.dp)
        )
      }
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 12.dp, vertical = 6.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Center,
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(68.dp)) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .border(1.8.dp, CpGoldBright, CircleShape)
            ) {
              UserAvatar(photoUrl = leftAvatar, size = 36.dp)
            }
            Text(
              text = leftName,
              color = Color.White,
              fontSize = 9.5.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }

          Spacer(modifier = Modifier.width(8.dp))
          Box(contentAlignment = Alignment.Center, modifier = Modifier.width(60.dp).height(34.dp)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
              val h = size.height
              val w = size.width
              val wave = Path().apply {
                moveTo(0f, h * 0.5f)
                lineTo(w * 0.25f, h * 0.5f)
                lineTo(w * 0.36f, h * 0.2f)
                lineTo(w * 0.48f, h * 0.8f)
                lineTo(w * 0.62f, h * 0.32f)
                lineTo(w * 0.72f, h * 0.5f)
                lineTo(w, h * 0.5f)
              }
              drawPath(
                path = wave,
                color = CpGoldBright.copy(alpha = 0.85f),
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
              )
            }
            Icon(
              imageVector = Icons.Rounded.Favorite,
              contentDescription = null,
              tint = heartTint,
              modifier = Modifier.size(20.dp).scale(pulse)
            )
          }
          Spacer(modifier = Modifier.width(8.dp))

          Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(68.dp)) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .border(1.8.dp, CpGoldBright, CircleShape)
            ) {
              UserAvatar(photoUrl = rightAvatar, size = 36.dp)
            }
            Text(
              text = rightName,
              color = Color.White,
              fontSize = 9.5.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = Color(0xFF1A0533).copy(alpha = 0.72f),
          border = BorderStroke(0.7.dp, CpGoldBright.copy(alpha = 0.75f))
        ) {
          Text(
            text = caption,
            color = CpGoldBright,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
          )
        }
      }
    }
  }
}
