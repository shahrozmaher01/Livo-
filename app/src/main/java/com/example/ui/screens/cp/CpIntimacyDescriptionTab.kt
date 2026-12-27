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
import com.example.data.model.CpHistoryEntity
import com.example.data.model.CpLevelConfigEntity
import com.example.data.model.UserEntity
import com.example.ui.components.UserAvatar
import java.text.SimpleDateFormat
import java.util.*

private val CpBlushTop = Color(0xFFFCE7EC)
private val CpBlushMid = Color(0xFFF8D0DA)
private val CpBlushBottom = Color(0xFFFFF3F5)
private val CpCrimsonTitle = Color(0xFFBE3455)
private val CpRibbonStart = Color(0xFFD94A70)
private val CpRibbonEnd = Color(0xFFE86C8E)
private val CpBodyMuted = Color(0xFF8C6B74)
private val CpGoldBright = Color(0xFFFFE58A)
private val CpGoldRich = Color(0xFFD4A036)
private val CpCardBorder = Color(0xFFF4C6D2)

@Composable
fun CpIntimacyDescriptionContent(
  currentUser: UserEntity?,
  activeCouple: CoupleRelationshipEntity?,
  totalCp: Long,
  currentLevel: Int,
  levelConfigs: List<CpLevelConfigEntity>,
  history: List<CpHistoryEntity>,
  contentPadding: PaddingValues,
  onOpenBindRequests: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  val clampedLevel = currentLevel.coerceIn(1, CpCatalog.MAX_LEVEL)
  val partnerOneName = activeCouple?.partnerOneName?.ifBlank { "username" }
    ?: currentUser?.nickname?.ifBlank { "username" }
    ?: "username"
  val partnerTwoName = activeCouple?.partnerTwoName?.ifBlank { "username" } ?: "username"
  val partnerOneAvatar = activeCouple?.partnerOneAvatar ?: currentUser?.avatarUrl.orEmpty()
  val partnerTwoAvatar = activeCouple?.partnerTwoAvatar.orEmpty()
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
          listOf(CpBlushTop, CpBlushMid, CpBlushBottom, CpBlushTop)
        )
      )
      .testTag("cp_intimacy_description_root")
  ) {
    // Soft pastel heart-arch & golden bokeh background matching the reference video
    Canvas(modifier = Modifier.fillMaxSize()) {
      val w = size.width
      val h = size.height
      drawCircle(
        color = Color.White.copy(alpha = 0.45f),
        radius = w * 0.46f,
        center = Offset(w * 0.5f, 110.dp.toPx()),
        style = Stroke(width = 16.dp.toPx())
      )
      drawCircle(
        color = Color(0xFFFFD1DC).copy(alpha = 0.4f),
        radius = w * 0.34f,
        center = Offset(w * 0.5f, 100.dp.toPx())
      )
      // Subtle floating bokeh dots
      val sparkles = listOf(
        Offset(w * 0.14f, h * 0.08f) to 10f,
        Offset(w * 0.86f, h * 0.06f) to 12f,
        Offset(w * 0.24f, h * 0.16f) to 7f,
        Offset(w * 0.78f, h * 0.19f) to 9f,
        Offset(w * 0.08f, h * 0.38f) to 11f,
        Offset(w * 0.92f, h * 0.44f) to 10f,
        Offset(w * 0.12f, h * 0.72f) to 9f,
        Offset(w * 0.88f, h * 0.78f) to 12f
      )
      sparkles.forEach { (pt, r) ->
        drawCircle(color = Color.White.copy(alpha = 0.55f), radius = r, center = pt)
      }
    }

    LazyColumn(
      contentPadding = PaddingValues(
        top = contentPadding.calculateTopPadding() + 8.dp,
        bottom = contentPadding.calculateBottomPadding() + 28.dp,
        start = 14.dp,
        end = 14.dp
      ),
      verticalArrangement = Arrangement.spacedBy(16.dp),
      modifier = Modifier.fillMaxSize()
    ) {
      // Hero Banner: Ribbon + Twin Golden-Winged Heart Crests + Rings
      item(key = "cp_hero") {
        CpIntimacyHeroHeader()
      }

      if (onOpenBindRequests != null) {
        item(key = "cp_bind_request_shortcut") {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color.White.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, CpCardBorder),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("cp_level_bind_request_card")
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = if (activeCouple != null) "CP Bound • ${activeCouple.partnerTwoName.ifBlank { "Partner" }}" else "No CP Partner Bound",
                  color = CpCrimsonTitle,
                  fontSize = 13.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Text(
                  text = if (activeCouple != null) "Manage partner status or unbind" else "Search User ID to send a Bind Request",
                  color = CpBodyMuted,
                  fontSize = 11.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
              Spacer(modifier = Modifier.width(8.dp))
              Button(
                onClick = onOpenBindRequests,
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CpRibbonStart),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("cp_level_open_bind_requests_button")
              ) {
                Text(
                  text = if (activeCouple != null) "Manage" else "Bind Request",
                  color = Color.White,
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Bold
                )
              }
            }
          }
        }
      }

      // Q1: How to become CP?
      item(key = "cp_q1") {
        CpWhiteInfoCard(testTag = "cp_q1_card") {
          CpQuestionHeader("How to become CP?")
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "A: When you send CP gifts worth more than 10,000 in total to someone you crush on, you two will become CP automatically and it will be shown on your homepage.",
            color = CpBodyMuted,
            fontSize = 12.sp,
            lineHeight = 17.sp
          )
          Spacer(modifier = Modifier.height(12.dp))
          CpWideAnnouncementBanner(
            level = 3,
            leftName = partnerOneName,
            rightName = partnerTwoName,
            leftAvatar = partnerOneAvatar,
            rightAvatar = partnerTwoAvatar,
            caption = "$partnerOneName and $partnerTwoName Become Torrid Love CP"
          )
        }
      }

      // Q2: How to upgrade the CP level? (STRICTLY Levels 1 to 3!)
      item(key = "cp_q2") {
        CpWhiteInfoCard(testTag = "cp_q2_card") {
          CpQuestionHeader("How to upgrade the CP level?")
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "A: The CP level is based on the Intimacy value.",
            color = CpBodyMuted,
            fontSize = 12.sp
          )
          Spacer(modifier = Modifier.height(10.dp))

          // Real live intimacy status chip
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFFFFF0F4),
            border = BorderStroke(0.9.dp, CpCardBorder),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
              Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
              ) {
                Text(
                  text = "Your CP: Lv.$clampedLevel • ${CpCatalog.styleFor(clampedLevel).title}",
                  color = CpCrimsonTitle,
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.ExtraBold
                )
                Text(
                  text = "${String.format("%,d", totalCp)} Intimacy",
                  color = Color(0xFFB45309),
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Bold
                )
              }
              Spacer(modifier = Modifier.height(6.dp))
              LinearProgressIndicator(
                progress = { progress },
                color = CpRibbonStart,
                trackColor = Color(0xFFFAD1DC),
                modifier = Modifier
                  .fillMaxWidth()
                  .height(7.dp)
                  .clip(RoundedCornerShape(4.dp))
              )
              if (nextThreshold != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = "Next tier: Lv.${clampedLevel + 1} (${String.format("%,d", nextThreshold)} Intimacy)",
                  color = CpBodyMuted,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Medium
                )
              } else {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = "Max CP Level (${CpCatalog.MAX_LEVEL}) Reached",
                  color = Color(0xFFB45309),
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(14.dp))

          // Exact 3 tiers from the reference video (Levels 1, 2, 3 ONLY)
          effectiveConfigs.forEach { cfg ->
            val rangeText = CpCatalog.thresholdRangeLabel(cfg.level)
            val displayName = cfg.title.ifBlank { CpCatalog.styleFor(cfg.level).title }
            Row(
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.fillMaxWidth()
            ) {
              Text(
                text = "Level ${cfg.level}: $rangeText",
                color = CpBodyMuted,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold
              )
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text("CP name: ", color = CpBodyMuted, fontSize = 11.5.sp)
                Text(
                  text = displayName,
                  color = CpCrimsonTitle,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.ExtraBold
                )
              }
            }
            Spacer(modifier = Modifier.height(6.dp))
            CpWideAnnouncementBanner(
              level = cfg.level,
              leftName = "username",
              rightName = "username",
              leftAvatar = if (activeCouple != null && clampedLevel == cfg.level) partnerOneAvatar else "",
              rightAvatar = if (activeCouple != null && clampedLevel == cfg.level) partnerTwoAvatar else "",
              caption = "username and username Become $displayName CP"
            )
            if (cfg.level < 3) Spacer(modifier = Modifier.height(14.dp))
          }
        }
      }

      // Q3: What can I get from becoming CP? (Both frame styles per level!)
      item(key = "cp_q3") {
        CpWhiteInfoCard(testTag = "cp_q3_card") {
          CpQuestionHeader("What can I get from becoming CP?")
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "A: The reward is corresponding to CP level.",
            color = CpBodyMuted,
            fontSize = 12.sp
          )
          Spacer(modifier = Modifier.height(12.dp))

          effectiveConfigs.forEach { cfg ->
            val name = cfg.title.ifBlank { CpCatalog.styleFor(cfg.level).title }
            Text(
              text = "Level ${cfg.level}:",
              color = CpCrimsonTitle,
              fontSize = 13.5.sp,
              fontWeight = FontWeight.ExtraBold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text("CP title ($name CP)", color = CpBodyMuted, fontSize = 11.5.sp)
            Text("CP Frame ($name CP)", color = CpBodyMuted, fontSize = 11.5.sp)
            Spacer(modifier = Modifier.height(8.dp))

            // Style A: Wide Couple Frame with ECG heartbeat wave
            CpRewardWideCoupleFrame(
              level = cfg.level,
              leftAvatar = if (clampedLevel == cfg.level) partnerOneAvatar else "",
              rightAvatar = if (clampedLevel == cfg.level) partnerTwoAvatar else "",
              leftName = "Username",
              rightName = "Username"
            )
            Spacer(modifier = Modifier.height(8.dp))

            // Style B: Dual Avatar Frame (Lv1 Sky Blue, Lv2 Purple, Lv3 Orange-Gold)
            CpRewardDualAvatarBackdrop(
              level = cfg.level,
              leftAvatar = if (clampedLevel == cfg.level) partnerOneAvatar else "",
              rightAvatar = if (clampedLevel == cfg.level) partnerTwoAvatar else ""
            )

            if (cfg.level < 3) Spacer(modifier = Modifier.height(18.dp))
          }
        }
      }

      // Real CP Intimacy History (if any)
      if (history.isNotEmpty()) {
        item(key = "cp_history_card") {
          CpWhiteInfoCard(testTag = "cp_history_card") {
            CpQuestionHeader("Recent Intimacy History")
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              history.take(15).forEach { entry ->
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = Color(0xFFFFF5F7),
                  border = BorderStroke(0.7.dp, CpCardBorder),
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
                        color = Color(0xFF5A2D38),
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                      Text(
                        text = "${entry.sourceType} • ${dateFmt.format(Date(entry.timestamp))}",
                        color = CpBodyMuted,
                        fontSize = 10.sp
                      )
                    }
                    Text(
                      text = "${if (entry.cpEarned >= 0) "+" else ""}${String.format("%,d", entry.cpEarned)}",
                      color = if (entry.cpEarned >= 0) Color(0xFF059669) else CpCrimsonTitle,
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
private fun CpIntimacyHeroHeader() {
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
      .padding(top = 8.dp, bottom = 4.dp)
  ) {
    // Flowing crimson-pink ribbon banner
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
      Canvas(modifier = Modifier.fillMaxWidth(0.92f).height(46.dp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
          moveTo(0f, h * 0.16f)
          quadraticTo(w * 0.5f, -h * 0.12f, w, h * 0.16f)
          lineTo(w * 0.95f, h * 0.50f)
          lineTo(w, h * 0.84f)
          quadraticTo(w * 0.5f, h * 0.56f, 0f, h * 0.84f)
          lineTo(w * 0.05f, h * 0.50f)
          close()
        }
        drawPath(
          path = path,
          brush = Brush.horizontalGradient(listOf(CpRibbonStart, CpRibbonEnd, CpRibbonStart))
        )
        drawPath(
          path = path,
          color = CpGoldBright.copy(alpha = 0.65f),
          style = Stroke(width = 1.5.dp.toPx())
        )
      }
      Text(
        text = "Intimacy Level Description",
        color = Color.White,
        fontSize = 18.sp,
        fontWeight = FontWeight.ExtraBold,
        fontStyle = FontStyle.Italic,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(bottom = 4.dp)
      )
    }

    Spacer(modifier = Modifier.height(10.dp))

    // Twin golden-winged heart medallions linked by floating hearts
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
      modifier = Modifier.fillMaxWidth()
    ) {
      CpWingedHeartCrest(modifier = Modifier.size(92.dp))
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 4.dp).scale(heartBeat)
      ) {
        Text("💕", fontSize = 26.sp)
        Text("💍", fontSize = 18.sp)
      }
      CpWingedHeartCrest(modifier = Modifier.size(92.dp))
    }
  }
}

@Composable
private fun CpWingedHeartCrest(modifier: Modifier = Modifier) {
  Box(contentAlignment = Alignment.Center, modifier = modifier) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val cx = size.width / 2f
      val cy = size.height / 2f
      // Golden wings left & right
      drawOval(
        brush = Brush.linearGradient(listOf(CpGoldBright, CpGoldRich)),
        topLeft = Offset(cx - size.width * 0.48f, cy - size.height * 0.24f),
        size = androidx.compose.ui.geometry.Size(size.width * 0.34f, size.height * 0.42f)
      )
      drawOval(
        brush = Brush.linearGradient(listOf(CpGoldRich, CpGoldBright)),
        topLeft = Offset(cx + size.width * 0.14f, cy - size.height * 0.24f),
        size = androidx.compose.ui.geometry.Size(size.width * 0.34f, size.height * 0.42f)
      )
      // Central jeweled heart medallion ring
      drawCircle(
        brush = Brush.radialGradient(listOf(Color(0xFFFFB4C6), Color(0xFFE11D48))),
        radius = size.minDimension * 0.30f,
        center = Offset(cx, cy)
      )
      drawCircle(
        brush = Brush.sweepGradient(listOf(CpGoldBright, CpGoldRich, CpGoldBright)),
        radius = size.minDimension * 0.31f,
        center = Offset(cx, cy),
        style = Stroke(width = 3.dp.toPx())
      )
    }
    Text("?", color = CpGoldBright, fontSize = 22.sp, fontWeight = FontWeight.Black)
  }
}

@Composable
private fun CpWhiteInfoCard(
  testTag: String,
  content: @Composable ColumnScope.() -> Unit
) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = Color.White.copy(alpha = 0.96f),
    border = BorderStroke(1.dp, CpCardBorder),
    shadowElevation = 3.dp,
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
private fun CpQuestionHeader(title: String) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    Text("❤️", fontSize = 15.sp)
    Text(
      text = "Q: $title",
      color = CpCrimsonTitle,
      fontSize = 14.5.sp,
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

  val (bgStart, bgMid, bgEnd, borderColor, heartEmoji) = when (level) {
    1 -> listOf(Color(0xFF831843), Color(0xFFDB2777), Color(0xFF6B21A8), Color(0xFFFFE082), "💚")
    2 -> listOf(Color(0xFF581C87), Color(0xFFC026D3), Color(0xFFBE185D), Color(0xFFFDE68A), "🩵")
    else -> listOf(Color(0xFF7F1D1D), Color(0xFFE11D48), Color(0xFFB45309), Color(0xFFFFF0A6), "💖")
  }

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = Color.Transparent,
    border = BorderStroke(if (level >= 3) 2.dp else 1.4.dp, borderColor as Color),
    modifier = Modifier
      .fillMaxWidth()
      .height(104.dp)
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.horizontalGradient(
            listOf(bgStart as Color, bgMid as Color, bgEnd as Color)
          )
        )
    ) {
      // Decorative crown apex for high-tier CP levels
      if (level >= 3) {
        Text(
          text = "👑",
          fontSize = 18.sp,
          modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = 2.dp)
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
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(44.dp)
              .clip(CircleShape)
              .border(2.dp, CpGoldBright, CircleShape)
          ) {
            UserAvatar(photoUrl = leftAvatar, size = 40.dp)
          }
          Spacer(modifier = Modifier.width(12.dp))
          Box(contentAlignment = Alignment.Center, modifier = Modifier.width(68.dp).height(34.dp)) {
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
                color = when (level) {
                  1 -> Color(0xFF6EE7B7)
                  2 -> Color(0xFF7DD3FC)
                  else -> CpGoldBright
                },
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
              )
            }
            Text(heartEmoji as String, fontSize = 20.sp, modifier = Modifier.scale(pulse))
          }
          Spacer(modifier = Modifier.width(12.dp))
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(44.dp)
              .clip(CircleShape)
              .border(2.dp, CpGoldBright, CircleShape)
          ) {
            UserAvatar(photoUrl = rightAvatar, size = 40.dp)
          }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = Color(0xFF3B0820).copy(alpha = 0.68f),
          border = BorderStroke(0.7.dp, CpGoldBright.copy(alpha = 0.7f))
        ) {
          Text(
            text = caption,
            color = CpGoldBright,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
          )
        }
      }
    }
  }
}

@Composable
private fun CpRewardWideCoupleFrame(
  level: Int,
  leftAvatar: String,
  rightAvatar: String,
  leftName: String,
  rightName: String
) {
  val inf = rememberInfiniteTransition(label = "cp_reward_wide_$level")
  val beat by inf.animateFloat(
    initialValue = 0.9f,
    targetValue = 1.12f,
    animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "beat"
  )

  val gradientColors = when (level) {
    1 -> listOf(Color(0xFFBE185D), Color(0xFFEC4899), Color(0xFFDB2777))
    2 -> listOf(Color(0xFF9333EA), Color(0xFFEC4899), Color(0xFF7E22CE))
    else -> listOf(Color(0xFFC2410C), Color(0xFFE11D48), Color(0xFFD97706))
  }
  val pulseColor = when (level) {
    1 -> Color(0xFF6EE7B7)
    2 -> Color(0xFF67E8F9)
    else -> CpGoldBright
  }
  val heartEmoji = when (level) {
    1 -> "💚"
    2 -> "🩵"
    else -> "💖"
  }

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = Color.Transparent,
    border = BorderStroke(1.8.dp, Brush.horizontalGradient(listOf(CpGoldBright, Color.White, CpGoldBright))),
    modifier = Modifier
      .fillMaxWidth()
      .height(106.dp)
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .fillMaxSize()
        .background(Brush.horizontalGradient(gradientColors))
        .padding(horizontal = 16.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(54.dp)
              .clip(CircleShape)
              .border(2.2.dp, CpGoldBright, CircleShape)
          ) {
            UserAvatar(photoUrl = leftAvatar, size = 48.dp)
          }
          Spacer(modifier = Modifier.height(4.dp))
          Text(leftName, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }

        Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f).height(54.dp)) {
          Canvas(modifier = Modifier.fillMaxSize()) {
            val h = size.height
            val w = size.width
            val ecg = Path().apply {
              moveTo(0f, h * 0.5f)
              lineTo(w * 0.22f, h * 0.5f)
              lineTo(w * 0.30f, h * 0.22f)
              lineTo(w * 0.38f, h * 0.80f)
              lineTo(w * 0.48f, h * 0.16f)
              lineTo(w * 0.58f, h * 0.82f)
              lineTo(w * 0.68f, h * 0.36f)
              lineTo(w * 0.78f, h * 0.5f)
              lineTo(w, h * 0.5f)
            }
            drawPath(
              path = ecg,
              color = pulseColor.copy(alpha = 0.85f),
              style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )
          }
          Text(heartEmoji, fontSize = 26.sp, modifier = Modifier.scale(beat))
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(54.dp)
              .clip(CircleShape)
              .border(2.2.dp, CpGoldBright, CircleShape)
          ) {
            UserAvatar(photoUrl = rightAvatar, size = 48.dp)
          }
          Spacer(modifier = Modifier.height(4.dp))
          Text(rightName, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

@Composable
private fun CpRewardDualAvatarBackdrop(
  level: Int,
  leftAvatar: String,
  rightAvatar: String
) {
  // Exact colors matching video: Lv1 Sky Blue, Lv2 Purple-Lavender, Lv3 Warm Orange-Gold
  val backdropColors = when (level) {
    1 -> listOf(Color(0xFF0EA5E9), Color(0xFF38BDF8), Color(0xFF2563EB))
    2 -> listOf(Color(0xFF7E22CE), Color(0xFFA855F7), Color(0xFF6D28D9))
    else -> listOf(Color(0xFFD97706), Color(0xFFF59E0B), Color(0xFFEA580C))
  }
  val ringColor = when (level) {
    1 -> Color(0xFFE0F2FE)
    2 -> Color(0xFFF5D0FE)
    else -> CpGoldBright
  }
  val accentBadge = when (level) {
    1 -> "Simple Love"
    2 -> "Sweet Love"
    else -> "Torrid Love"
  }

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = Color.Transparent,
    border = BorderStroke(1.4.dp, ringColor),
    modifier = Modifier
      .fillMaxWidth()
      .height(92.dp)
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .fillMaxSize()
        .background(Brush.horizontalGradient(backdropColors))
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        drawCircle(color = Color.White.copy(alpha = 0.14f), radius = size.height * 0.65f, center = Offset(size.width * 0.15f, size.height * 0.2f))
        drawCircle(color = Color.White.copy(alpha = 0.12f), radius = size.height * 0.55f, center = Offset(size.width * 0.85f, size.height * 0.8f))
      }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(22.dp)
      ) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(62.dp)
            .clip(CircleShape)
            .border(3.dp, ringColor, CircleShape)
        ) {
          UserAvatar(photoUrl = leftAvatar, size = 54.dp)
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = Color.Black.copy(alpha = 0.26f),
          border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.7f))
        ) {
          Text(
            text = accentBadge,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
          )
        }
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(62.dp)
            .clip(CircleShape)
            .border(3.dp, ringColor, CircleShape)
        ) {
          UserAvatar(photoUrl = rightAvatar, size = 54.dp)
        }
      }
    }
  }
}
