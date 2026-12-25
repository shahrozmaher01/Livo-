package com.example.ui.screens.vip

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.UserEntity
import com.example.data.model.VipPackageEntity
import com.example.data.repository.LivoRepository
import com.example.ui.components.UserAvatar
import kotlinx.coroutines.launch

private val GiveGoldBright = Color(0xFFFFE58A)
private val GiveGoldMid = Color(0xFFD4A23A)
private val GiveBgDark = Color(0xFF1A1207)
private val GiveCardDark = Color(0xFF2B1D0A)

@Composable
fun VipGiveDialog(
  repository: LivoRepository,
  initialLevel: Int,
  initialDurationDays: Int,
  vipPackages: List<VipPackageEntity>,
  senderBalance: Long,
  onDismiss: () -> Unit,
  onGiftSuccess: (UserEntity, Int, Int) -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var miloIdInput by remember { mutableStateOf("") }
  var recipient by remember { mutableStateOf<UserEntity?>(null) }
  var lookupError by remember { mutableStateOf<String?>(null) }
  var isLookingUp by remember { mutableStateOf(false) }

  var selectedLevel by remember { mutableStateOf(initialLevel.coerceIn(1, 7)) }
  var selectedDuration by remember { mutableStateOf(initialDurationDays) }
  var showConfirm by remember { mutableStateOf(false) }
  var isSending by remember { mutableStateOf(false) }

  val levelPackages = remember(vipPackages, selectedLevel) {
    vipPackages.filter { it.vipLevel == selectedLevel }.sortedBy { it.durationDays }
  }
  val selectedPkg = levelPackages.firstOrNull { it.durationDays == selectedDuration }
    ?: levelPackages.firstOrNull()
  val chargeCoins = selectedPkg?.coinPrice ?: 0L
  val canAfford = senderBalance >= chargeCoins && chargeCoins > 0L

  Dialog(
    onDismissRequest = { if (!isSending) onDismiss() },
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = GiveBgDark,
      border = BorderStroke(1.5.dp, GiveGoldMid),
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .widthIn(max = 520.dp)
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(18.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Filled.CardGiftcard,
              contentDescription = null,
              tint = GiveGoldBright,
              modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Give VIP",
              color = GiveGoldBright,
              fontSize = 18.sp,
              fontWeight = FontWeight.ExtraBold
            )
          }
          IconButton(
            onClick = onDismiss,
            enabled = !isSending
          ) {
            Icon(Icons.Filled.Close, contentDescription = "Close", tint = GiveGoldBright)
          }
        }

        Text(
          text = "Coins are deducted from your balance once. VIP and all 9 items activate on the recipient's account.",
          color = Color(0xFFD8C59F),
          fontSize = 11.5.sp,
          lineHeight = 15.sp
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Recipient MILO ID lookup
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth()
        ) {
          OutlinedTextField(
            value = miloIdInput,
            onValueChange = { value ->
              miloIdInput = value.filter { it.isDigit() }.take(16)
              lookupError = null
              recipient = null
            },
            label = { Text("Recipient MILO ID", color = GiveGoldMid) },
            placeholder = { Text("Enter ID", color = Color(0xFF8C7A57)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = GiveGoldBright,
              unfocusedBorderColor = GiveGoldMid.copy(alpha = 0.6f),
              focusedTextColor = Color.White,
              unfocusedTextColor = Color.White,
              cursorColor = GiveGoldBright
            ),
            modifier = Modifier
              .weight(1f)
              .testTag("vip_give_milo_id_input")
          )
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              val idLong = miloIdInput.toLongOrNull()
              if (idLong == null || idLong <= 0L) {
                lookupError = "Enter a valid numeric MILO ID"
                return@Button
              }
              isLookingUp = true
              lookupError = null
              scope.launch {
                val found = repository.vip.lookupUserByMiloId(idLong)
                isLookingUp = false
                if (found == null) {
                  lookupError = "No user found with MILO ID $idLong"
                  recipient = null
                } else {
                  recipient = found
                }
              }
            },
            enabled = !isLookingUp && miloIdInput.isNotBlank(),
            colors = ButtonDefaults.buttonColors(
              containerColor = GiveGoldMid,
              contentColor = Color(0xFF1F1303)
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .height(54.dp)
              .testTag("vip_give_lookup_button")
          ) {
            if (isLookingUp) {
              CircularProgressIndicator(strokeWidth = 2.dp, color = Color.Black, modifier = Modifier.size(18.dp))
            } else {
              Icon(Icons.Filled.Search, contentDescription = "Lookup user", modifier = Modifier.size(20.dp))
            }
          }
        }

        if (lookupError != null) {
          Spacer(modifier = Modifier.height(6.dp))
          Text(lookupError!!, color = Color(0xFFFF8A80), fontSize = 11.5.sp)
        }

        val target = recipient
        if (target != null) {
          Spacer(modifier = Modifier.height(10.dp))
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = GiveCardDark,
            border = BorderStroke(1.dp, GiveGoldBright),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(12.dp)
            ) {
              UserAvatar(photoUrl = target.avatarUrl, size = 46.dp)
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = target.nickname.ifBlank { "MILO User" },
                  color = GiveGoldBright,
                  fontWeight = FontWeight.Bold,
                  fontSize = 14.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Text(
                  text = "MILO ID: ${target.livoId}",
                  color = Color(0xFFEBDAB8),
                  fontSize = 11.5.sp
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text("Select VIP Tier", color = GiveGoldBright, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
        Spacer(modifier = Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items((1..7).toList()) { lvl ->
            val selected = selectedLevel == lvl
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (selected) GiveGoldMid else GiveCardDark,
              border = BorderStroke(1.dp, if (selected) GiveGoldBright else GiveGoldMid.copy(alpha = 0.4f)),
              modifier = Modifier
                .defaultMinSize(minWidth = 56.dp, minHeight = 48.dp)
                .clickable { selectedLevel = lvl }
                .testTag("vip_give_tier_$lvl")
            ) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                Text(
                  text = "VIP$lvl",
                  color = if (selected) Color(0xFF1F1303) else GiveGoldBright,
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 12.5.sp
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text("Select Duration", color = GiveGoldBright, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
        Spacer(modifier = Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(levelPackages, key = { it.id }) { pkg ->
            val selected = selectedPkg?.id == pkg.id
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (selected) GiveGoldMid else GiveCardDark,
              border = BorderStroke(1.dp, if (selected) GiveGoldBright else GiveGoldMid.copy(alpha = 0.4f)),
              modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .clickable { selectedDuration = pkg.durationDays }
                .testTag("vip_give_duration_${pkg.durationDays}")
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
              ) {
                Text(
                  text = pkg.label,
                  color = if (selected) Color(0xFF1F1303) else Color.White,
                  fontWeight = FontWeight.Bold,
                  fontSize = 12.sp
                )
                Text(
                  text = "🪙 ${String.format("%,d", pkg.coinPrice)}",
                  color = if (selected) Color(0xFF3E2607) else GiveGoldBright,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.SemiBold
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = Color(0xFF110B03),
          border = BorderStroke(0.8.dp, GiveGoldMid.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(12.dp)) {
            Row(
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth()
            ) {
              Text("Total Gift Cost", color = Color(0xFFD8C59F), fontSize = 12.sp)
              Text(
                text = "🪙 ${String.format("%,d", chargeCoins)}",
                color = GiveGoldBright,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp
              )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth()
            ) {
              Text("Your Balance", color = Color(0xFFD8C59F), fontSize = 12.sp)
              Text(
                text = "🪙 ${String.format("%,d", senderBalance)}",
                color = if (canAfford) Color(0xFF81C784) else Color(0xFFFF8A80),
                fontWeight = FontWeight.Bold,
                fontSize = 12.5.sp
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = "Gifts are not eligible for renewal discount.",
          color = Color(0xFFA08C68),
          fontSize = 10.5.sp
        )

        Spacer(modifier = Modifier.height(14.dp))
        Button(
          onClick = {
            if (recipient == null) {
              lookupError = "Search and verify recipient MILO ID first"
              return@Button
            }
            if (!canAfford) {
              Toast.makeText(context, "Insufficient coin balance", Toast.LENGTH_SHORT).show()
              return@Button
            }
            showConfirm = true
          },
          enabled = !isSending && recipient != null && selectedPkg != null,
          colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
          contentPadding = PaddingValues(0.dp),
          shape = RoundedCornerShape(26.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag("vip_give_submit_button")
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .fillMaxSize()
              .background(
                Brush.horizontalGradient(listOf(Color(0xFFE7B64C), GiveGoldBright, Color(0xFFC89128))),
                RoundedCornerShape(26.dp)
              )
          ) {
            if (isSending) {
              CircularProgressIndicator(strokeWidth = 2.dp, color = Color(0xFF2B1904), modifier = Modifier.size(20.dp))
            } else {
              Text(
                text = "Send VIP $selectedLevel Gift",
                color = Color(0xFF2B1904),
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.5.sp
              )
            }
          }
        }
      }
    }
  }

  val pendingRecipient = recipient
  val pendingPkg = selectedPkg
  if (showConfirm && pendingRecipient != null && pendingPkg != null) {
    AlertDialog(
      onDismissRequest = { if (!isSending) showConfirm = false },
      containerColor = GiveBgDark,
      title = {
        Text("Confirm VIP Gift", color = GiveGoldBright, fontWeight = FontWeight.Bold)
      },
      text = {
        Text(
          text = "Send VIP $selectedLevel (${pendingPkg.label}) to ${pendingRecipient.nickname} (ID ${pendingRecipient.livoId}) for ${String.format("%,d", pendingPkg.coinPrice)} Coins?\n\nCoins will be deducted from your wallet once and cannot be reversed.",
          color = Color(0xFFEBDAB8),
          fontSize = 13.sp
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showConfirm = false
            isSending = true
            scope.launch {
              val res = repository.vip.giftVipToUser(
                recipientLivoId = pendingRecipient.livoId,
                targetLevel = selectedLevel,
                durationDays = pendingPkg.durationDays
              )
              isSending = false
              res.onSuccess {
                onGiftSuccess(pendingRecipient, selectedLevel, pendingPkg.durationDays)
              }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Failed to gift VIP", Toast.LENGTH_LONG).show()
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = GiveGoldBright, contentColor = Color(0xFF241502)),
          modifier = Modifier.testTag("vip_give_confirm_button")
        ) {
          Text("Confirm & Send", fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showConfirm = false }) {
          Text("Cancel", color = Color(0xFFD8C59F))
        }
      }
    )
  }
}
