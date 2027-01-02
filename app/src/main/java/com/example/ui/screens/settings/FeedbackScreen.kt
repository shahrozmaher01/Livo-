package com.example.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ReportEntity
import com.example.data.repository.LivoRepository
import com.example.ui.theme.LivoCyan
import com.example.ui.theme.LivoGold
import com.example.ui.theme.LivoRose
import com.example.ui.theme.LivoViolet
import com.example.ui.theme.LocalLivoThemeState
import com.example.ui.theme.SpeakingGreen
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val SUPPORT_EMAIL = "miloviocechat@gmail.com"

private data class FeedbackCategoryOption(
  val key: String,
  val label: String,
  val icon: ImageVector
)

private val FEEDBACK_CATEGORIES = listOf(
  FeedbackCategoryOption("Bug Report", "Bug Report", Icons.Rounded.BugReport),
  FeedbackCategoryOption("Audio Quality", "Audio", Icons.Rounded.GraphicEq),
  FeedbackCategoryOption("Coins & Gifts", "Coins & Gifts", Icons.Rounded.MonetizationOn),
  FeedbackCategoryOption("Feature Idea", "Idea", Icons.Rounded.Lightbulb),
  FeedbackCategoryOption("Other", "Other", Icons.Rounded.HelpOutline)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedbackFullScreenDialog(
  repository: LivoRepository,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val themeState = LocalLivoThemeState.current
  val currentUser by repository.currentUser.collectAsState()
  val allReports by repository.observeReports().collectAsState(initial = emptyList())

  val myFeedbackTickets = remember(allReports, currentUser?.id) {
    val uid = currentUser?.id.orEmpty()
    allReports
      .filter { it.targetType.equals("FEEDBACK", ignoreCase = true) && it.reporterId == uid }
      .sortedByDescending { it.timestamp }
  }

  var selectedCategory by remember { mutableStateOf(FEEDBACK_CATEGORIES.first().key) }
  var messageText by remember { mutableStateOf("") }
  var isSubmitting by remember { mutableStateOf(false) }
  val dateFmt = remember { SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.getDefault()) }

  Scaffold(
    containerColor = themeState.screenContainerColor,
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(
              text = "Feedback & Support",
              color = MaterialTheme.colorScheme.onSurface,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 18.sp
            )
            Text(
              text = "Direct line to MILO Official Team",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontSize = 11.sp
            )
          }
        },
        navigationIcon = {
          IconButton(
            onClick = onDismiss,
            modifier = Modifier
              .size(48.dp)
              .testTag("feedback_back_button")
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Back",
              tint = MaterialTheme.colorScheme.onSurface
            )
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = themeState.cardColor)
      )
    }
  ) { innerPadding ->
    LazyColumn(
      contentPadding = PaddingValues(
        start = 16.dp,
        end = 16.dp,
        top = innerPadding.calculateTopPadding() + 14.dp,
        bottom = innerPadding.calculateBottomPadding() + 28.dp
      ),
      verticalArrangement = Arrangement.spacedBy(14.dp),
      modifier = Modifier
        .fillMaxSize()
        .imePadding()
        .testTag("feedback_fullscreen_root")
    ) {
      // Contact & Other Issues Banner
      item {
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = Color.Transparent,
          border = BorderStroke(1.dp, LivoCyan.copy(alpha = 0.55f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
              .background(
                Brush.horizontalGradient(
                  listOf(LivoViolet.copy(alpha = 0.30f), LivoCyan.copy(alpha = 0.18f))
                )
              )
              .padding(14.dp)
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(LivoCyan.copy(alpha = 0.22f))
            ) {
              Icon(
                imageVector = Icons.Rounded.SupportAgent,
                contentDescription = "Support",
                tint = LivoCyan,
                modifier = Modifier.size(24.dp)
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Contact & Other Issues",
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp
              )
              Text(
                text = SUPPORT_EMAIL,
                color = LivoGold,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("feedback_contact_email_text")
              )
            }
            IconButton(
              onClick = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("MILO Support Email", SUPPORT_EMAIL))
                Toast.makeText(context, "Copied $SUPPORT_EMAIL", Toast.LENGTH_SHORT).show()
              },
              modifier = Modifier.testTag("feedback_copy_email_button")
            ) {
              Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy support email", tint = LivoCyan, modifier = Modifier.size(18.dp))
            }
            IconButton(
              onClick = {
                val intent = Intent(Intent.ACTION_SENDTO).apply {
                  data = Uri.parse("mailto:$SUPPORT_EMAIL")
                  putExtra(Intent.EXTRA_SUBJECT, "MILO Support Request")
                }
                runCatching { context.startActivity(intent) }.onFailure {
                  Toast.makeText(context, "Email us at $SUPPORT_EMAIL", Toast.LENGTH_SHORT).show()
                }
              },
              modifier = Modifier.testTag("feedback_open_email_button")
            ) {
              Icon(Icons.Rounded.MailOutline, contentDescription = "Send email", tint = LivoGold, modifier = Modifier.size(20.dp))
            }
          }
        }
      }

      // Compose Feedback Card
      item {
        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = themeState.elevatedCardColor),
          border = BorderStroke(0.9.dp, themeState.borderColor),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp)
          ) {
            Text(
              text = "Send Feedback to Official Team",
              color = MaterialTheme.colorScheme.onSurface,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 15.sp
            )
            Text(
              text = "Your report goes directly to the Official Panel. You will receive an in-app notification as soon as our team replies.",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontSize = 12.sp,
              lineHeight = 16.sp
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(FEEDBACK_CATEGORIES, key = { it.key }) { option ->
                val selected = selectedCategory == option.key
                FilterChip(
                  selected = selected,
                  onClick = { selectedCategory = option.key },
                  leadingIcon = {
                    Icon(
                      imageVector = option.icon,
                      contentDescription = null,
                      tint = if (selected) Color.White else LivoCyan,
                      modifier = Modifier.size(16.dp)
                    )
                  },
                  label = {
                    Text(
                      text = option.label,
                      fontSize = 11.5.sp,
                      fontWeight = FontWeight.SemiBold,
                      maxLines = 1
                    )
                  },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = LivoViolet,
                    selectedLabelColor = Color.White,
                    containerColor = themeState.cardColor,
                    labelColor = MaterialTheme.colorScheme.onSurface
                  ),
                  modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("feedback_cat_${option.key}")
                )
              }
            }

            OutlinedTextField(
              value = messageText,
              onValueChange = { if (it.length <= 1000) messageText = it },
              label = { Text("Describe your issue or suggestion") },
              placeholder = { Text("Write clear details so Official Team can resolve it quickly...") },
              minLines = 5,
              maxLines = 8,
              supportingText = {
                Text("${messageText.length}/1000", fontSize = 11.sp)
              },
              colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                focusedBorderColor = LivoViolet,
                unfocusedBorderColor = themeState.borderColor
              ),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("feedback_message_input")
            )

            Button(
              onClick = {
                val clean = messageText.trim()
                if (clean.length < 5) {
                  Toast.makeText(context, "Please enter at least 5 characters", Toast.LENGTH_SHORT).show()
                  return@Button
                }
                isSubmitting = true
                scope.launch {
                  val res = repository.submitFeedback(category = selectedCategory, message = clean)
                  isSubmitting = false
                  res.onSuccess {
                    messageText = ""
                    Toast.makeText(context, "Feedback sent to Official Panel!", Toast.LENGTH_SHORT).show()
                  }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Failed to submit feedback", Toast.LENGTH_SHORT).show()
                  }
                }
              },
              enabled = !isSubmitting,
              colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .testTag("feedback_submit_button")
            ) {
              if (isSubmitting) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
              } else {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Submit Feedback", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
              }
            }
          }
        }
      }

      // User's Submitted Feedback & Official Replies History
      item {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = "My Feedback & Replies (${myFeedbackTickets.size})",
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 15.sp
          )
        }
      }

      if (myFeedbackTickets.isEmpty()) {
        item {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = themeState.cardColor,
            border = BorderStroke(0.7.dp, themeState.borderColor),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.padding(24.dp)
            ) {
              Icon(
                imageVector = Icons.Rounded.MarkEmailRead,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(34.dp)
              )
              Text(
                text = "No feedback submitted yet",
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp
              )
              Text(
                text = "Replies from the MILO Official Panel will appear right here and in your Notifications.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.5.sp
              )
            }
          }
        }
      } else {
        items(myFeedbackTickets, key = { it.id }) { ticket ->
          FeedbackTicketCard(ticket = ticket, dateFmt = dateFmt)
        }
      }
    }
  }
}

@Composable
private fun FeedbackTicketCard(
  ticket: ReportEntity,
  dateFmt: SimpleDateFormat
) {
  val themeState = LocalLivoThemeState.current
  val hasReply = !ticket.resolutionNote.isNullOrBlank()
  val statusColor = when (ticket.status.uppercase(Locale.US)) {
    "RESOLVED" -> SpeakingGreen
    "DISMISSED" -> LivoRose
    else -> LivoGold
  }
  val statusIcon = when (ticket.status.uppercase(Locale.US)) {
    "RESOLVED" -> Icons.Rounded.CheckCircle
    "DISMISSED" -> Icons.Rounded.HelpOutline
    else -> Icons.Rounded.Schedule
  }

  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = themeState.elevatedCardColor),
    border = BorderStroke(0.9.dp, if (hasReply) SpeakingGreen.copy(alpha = 0.55f) else themeState.borderColor),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("feedback_ticket_${ticket.id}")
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
        Text(
          text = ticket.reason.ifBlank { "Feedback" },
          color = LivoCyan,
          fontWeight = FontWeight.Bold,
          fontSize = 12.5.sp
        )
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = statusColor.copy(alpha = 0.16f),
          border = BorderStroke(0.7.dp, statusColor.copy(alpha = 0.65f))
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
          ) {
            Icon(statusIcon, contentDescription = null, tint = statusColor, modifier = Modifier.size(12.dp))
            Text(ticket.status, color = statusColor, fontWeight = FontWeight.Bold, fontSize = 10.sp)
          }
        }
      }

      Text(
        text = ticket.details,
        color = MaterialTheme.colorScheme.onSurface,
        fontSize = 13.sp,
        lineHeight = 18.sp
      )
      Text(
        text = dateFmt.format(Date(ticket.timestamp)),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 10.5.sp
      )

      if (hasReply) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = SpeakingGreen.copy(alpha = 0.12f),
          border = BorderStroke(0.8.dp, SpeakingGreen.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(10.dp)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
              Icon(Icons.Rounded.SupportAgent, contentDescription = null, tint = SpeakingGreen, modifier = Modifier.size(15.dp))
              Text(
                text = "MILO Official Reply",
                color = SpeakingGreen,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 11.5.sp
              )
            }
            Text(
              text = ticket.resolutionNote.orEmpty(),
              color = MaterialTheme.colorScheme.onSurface,
              fontSize = 12.5.sp,
              lineHeight = 17.sp
            )
            if (ticket.resolvedAt > 0L) {
              Text(
                text = "Replied ${dateFmt.format(Date(ticket.resolvedAt))}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp
              )
            }
          }
        }
      }
    }
  }
}
