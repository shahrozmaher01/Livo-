package com.example.ui.screens.enterprise

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.*

object EnterpriseColors {
  val BgDark = Color(0xFF050814)
  val SurfaceSidebar = Color(0xFF0A1020)
  val SurfaceCard = Color(0xFF0F172A)
  val SurfaceElevated = Color(0xFF162038)
  val BorderSubtle = Color(0xFF1F2D4D)
  val GoldPrimary = Color(0xFFF5BA42)
  val GoldBright = Color(0xFFFDE047)
  val GoldBorder = Color(0x66F5BA42)
  val Emerald = Color(0xFF10B981)
  val Crimson = Color(0xFFEF4444)
  val Sky = Color(0xFF38BDF8)
  val Violet = Color(0xFF8B5CF6)
  val TextMain = Color(0xFFF8FAFC)
  val TextMuted = Color(0xFF94A3B8)
}

fun formatEnterpriseDate(ts: Long): String {
  if (ts <= 0L) return "Permanent"
  return SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.US).format(Date(ts))
}

fun formatCompactNumber(value: Long): String {
  return String.format(Locale.US, "%,d", value)
}

@Composable
fun EnterpriseSectionBanner(
  title: String,
  subtitle: String,
  badgeText: String,
  icon: ImageVector
) {
  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceElevated),
    border = BorderStroke(1.dp, EnterpriseColors.GoldBorder),
    modifier = Modifier.fillMaxWidth()
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier
        .fillMaxWidth()
        .background(
          Brush.horizontalGradient(
            listOf(
              EnterpriseColors.GoldPrimary.copy(alpha = 0.14f),
              EnterpriseColors.Violet.copy(alpha = 0.12f),
              Color.Transparent
            )
          )
        )
        .padding(16.dp)
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = EnterpriseColors.GoldPrimary.copy(alpha = 0.2f),
        border = BorderStroke(1.dp, EnterpriseColors.GoldPrimary.copy(alpha = 0.5f)),
        modifier = Modifier.size(44.dp)
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = icon,
            contentDescription = title,
            tint = EnterpriseColors.GoldBright,
            modifier = Modifier.size(24.dp)
          )
        }
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          color = EnterpriseColors.TextMain,
          fontWeight = FontWeight.Bold,
          fontSize = 16.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = subtitle,
          color = EnterpriseColors.TextMuted,
          fontSize = 12.sp,
          lineHeight = 16.sp
        )
      }
      Spacer(modifier = Modifier.width(8.dp))
      EnterpriseStatusPill(text = badgeText, color = EnterpriseColors.GoldPrimary)
    }
  }
}

@Composable
fun EnterpriseStatusPill(text: String, color: Color) {
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = color.copy(alpha = 0.18f),
    border = BorderStroke(0.8.dp, color.copy(alpha = 0.5f))
  ) {
    Text(
      text = text,
      color = color,
      fontSize = 10.sp,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
    )
  }
}

@Composable
fun EnterpriseMetricCard(
  label: String,
  value: String,
  accent: Color = EnterpriseColors.GoldPrimary,
  modifier: Modifier = Modifier
) {
  Card(
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
    border = BorderStroke(0.8.dp, EnterpriseColors.BorderSubtle),
    modifier = modifier
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Text(
        text = label,
        color = EnterpriseColors.TextMuted,
        fontSize = 11.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = value,
        color = accent,
        fontSize = 17.sp,
        fontWeight = FontWeight.ExtraBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

@Composable
fun enterpriseTextFieldColors() = OutlinedTextFieldDefaults.colors(
  focusedTextColor = EnterpriseColors.TextMain,
  unfocusedTextColor = EnterpriseColors.TextMain,
  focusedBorderColor = EnterpriseColors.GoldPrimary,
  unfocusedBorderColor = EnterpriseColors.BorderSubtle,
  focusedLabelColor = EnterpriseColors.GoldBright,
  unfocusedLabelColor = EnterpriseColors.TextMuted,
  cursorColor = EnterpriseColors.GoldBright
)
