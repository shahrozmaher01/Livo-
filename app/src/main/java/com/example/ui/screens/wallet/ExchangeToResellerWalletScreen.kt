package com.example.ui.screens.wallet

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.PayoutRequestEntity
import com.example.data.model.ResellerProfileEntity
import com.example.data.model.UserRole
import com.example.data.model.isSuperOfficialAdmin
import com.example.data.repository.LivoRepository
import com.example.ui.components.EmptyStateView
import com.example.ui.components.LivoMediaImage
import com.example.ui.theme.LivoGold
import com.example.ui.theme.SpeakingGreen
import kotlinx.coroutines.launch
import java.util.Locale

private const val MIN_WITHDRAWAL_DIAMONDS = 5_000_000L
private const val MAX_WITHDRAWAL_DIAMONDS = 100_000_000L

@Composable
fun ExchangeToResellerWalletScreen(
  repository: LivoRepository,
  availableDiamonds: Long,
  activeResellers: List<ResellerProfileEntity>,
  userAvatarById: Map<String, String>,
  myWithdrawals: List<PayoutRequestEntity>,
  incomingResellerOrders: List<PayoutRequestEntity>,
  myResellerProfile: ResellerProfileEntity?,
  isOfficial: Boolean,
  feePercent: Int,
  diamondsPerUsd: Long,
  onBackClick: () -> Unit,
  onOpenResellerSettings: () -> Unit,
  onRefreshBalance: () -> Unit,
  onSubmitWithdrawal: suspend (
    reseller: ResellerProfileEntity,
    diamondsAmount: Long,
    receivingAccount: String,
    recipientName: String,
    bankName: String
  ) -> Result<PayoutRequestEntity>,
  onCancelWithdrawal: (PayoutRequestEntity) -> Unit,
  onUpdateOrderStatus: (PayoutRequestEntity, String, String, String?, String?) -> Unit
) {
  BackHandler { onBackClick() }

  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val userId = currentUser?.id.orEmpty()

  var selectedReseller by remember { mutableStateOf<ResellerProfileEntity?>(null) }
  var diamondsInput by remember { mutableStateOf("") }
  var receivingAccount by remember { mutableStateOf("") }
  var recipientName by remember { mutableStateOf("") }
  var bankName by remember { mutableStateOf("") }
  var isSubmitting by remember { mutableStateOf(false) }

  var showResellerPickerSheet by remember { mutableStateOf(false) }
  var showHistoryDialog by remember { mutableStateOf(false) }
  var showMinDiamondDialog by remember { mutableStateOf(false) }
  var refreshSpinCount by remember { mutableIntStateOf(0) }
  val refreshRotation by animateFloatAsState(
    targetValue = refreshSpinCount * 360f,
    animationSpec = tween(durationMillis = 550, easing = LinearEasing),
    label = "refresh_spin"
  )

  val diamondsValue = diamondsInput.toLongOrNull() ?: 0L
  val effectiveFee = feePercent.coerceIn(0, 99)
  val resellerCoinsPreview = if (diamondsValue > 0L) {
    (diamondsValue.toDouble() * ((100 - effectiveFee) / 100.0)).toLong()
  } else {
    0L
  }

  val estUsdPayout = remember(diamondsValue, selectedReseller, diamondsPerUsd) {
    if (diamondsValue <= 0L) {
      0.0
    } else if (selectedReseller != null && selectedReseller!!.currencyCode.equals("USD", ignoreCase = true)) {
      (diamondsValue.toDouble() / 10_000.0) * selectedReseller!!.exchangeRatePer10kDiamonds.coerceAtLeast(0.0001)
    } else {
      diamondsValue.toDouble() / diamondsPerUsd.coerceAtLeast(1L).toDouble()
    }
  }

  val hasEnoughForResellers = availableDiamonds >= MIN_WITHDRAWAL_DIAMONDS
  val formError = when {
    diamondsInput.isNotBlank() && diamondsValue < MIN_WITHDRAWAL_DIAMONDS ->
      "Minimum withdrawal is 5,000,000 (5M) Diamonds"
    diamondsValue > MAX_WITHDRAWAL_DIAMONDS ->
      "Maximum withdrawal is 100,000,000 (100M) Diamonds"
    diamondsValue > availableDiamonds ->
      "Amount exceeds your available diamond balance"
    else -> null
  }

  val isFormReady =
    !isSubmitting &&
      hasEnoughForResellers &&
      selectedReseller != null &&
      diamondsValue in MIN_WITHDRAWAL_DIAMONDS..MAX_WITHDRAWAL_DIAMONDS &&
      diamondsValue <= availableDiamonds &&
      receivingAccount.trim().length >= 4 &&
      recipientName.trim().length >= 2 &&
      bankName.trim().length >= 2

  val isOfficialUser = currentUser?.isSuperOfficialAdmin() == true || currentUser?.role == UserRole.OFFICIAL
  val selectableResellers = remember(activeResellers, userId, isOfficialUser) {
    activeResellers.filter { it.userId != userId || isOfficialUser }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          listOf(Color(0xFF0A0218), Color(0xFF170533), Color(0xFF100323), Color(0xFF080113))
        )
      )
      .testTag("exchange_reseller_wallet_screen")
  ) {
    // Decorative bottom glowing purple waves matching reference
    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(140.dp)
        .align(Alignment.BottomCenter)
    ) {
      val w = size.width
      val h = size.height
      val wave1 = Path().apply {
        moveTo(0f, h * 0.72f)
        cubicTo(w * 0.28f, h * 0.30f, w * 0.62f, h * 1.05f, w, h * 0.45f)
      }
      drawPath(
        wave1,
        brush = Brush.horizontalGradient(
          listOf(Color(0x00A855F7), Color(0x88C084FC), Color(0xAA9333EA), Color(0x007E22CE))
        ),
        style = Stroke(width = 18f, cap = StrokeCap.Round)
      )
      drawPath(
        wave1,
        brush = Brush.horizontalGradient(
          listOf(Color(0x00F5D0FE), Color(0xCCF5D0FE), Color(0xCCE879F9), Color(0x00A855F7))
        ),
        style = Stroke(width = 4f, cap = StrokeCap.Round)
      )
      val wave2 = Path().apply {
        moveTo(0f, h * 0.88f)
        cubicTo(w * 0.35f, h * 1.08f, w * 0.68f, h * 0.28f, w, h * 0.70f)
      }
      drawPath(
        wave2,
        brush = Brush.horizontalGradient(
          listOf(Color(0x006B21A8), Color(0x66A855F7), Color(0x88E879F9), Color(0x007E22CE))
        ),
        style = Stroke(width = 10f, cap = StrokeCap.Round)
      )
      drawCircle(Color(0x66E879F9), radius = 14f, center = Offset(w * 0.14f, h * 0.82f))
      drawCircle(Color(0x55F5D0FE), radius = 6f, center = Offset(w * 0.86f, h * 0.44f))
    }

    Column(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding()
    ) {
      // Top Bar
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 10.dp)
      ) {
        GlowCircleIconButton(
          icon = Icons.AutoMirrored.Filled.ArrowBack,
          contentDescription = "Back",
          onClick = onBackClick,
          testTag = "reseller_wallet_back_btn"
        )
        Text(
          text = buildAnnotatedString {
            withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.ExtraBold)) {
              append("Exchange ")
            }
            withStyle(SpanStyle(color = Color(0xFFC084FC), fontWeight = FontWeight.ExtraBold)) {
              append("to ")
            }
            withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.ExtraBold)) {
              append("Reseller Wallet")
            }
          },
          fontSize = 18.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          textAlign = TextAlign.Center,
          modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
        )
        GlowCircleIconButton(
          icon = Icons.Default.History,
          contentDescription = "Withdrawal History",
          onClick = { showHistoryDialog = true },
          testTag = "reseller_wallet_history_btn"
        )
      }

      Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 6.dp)
      ) {
        // 1. My Balance Glowing Hero Card
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
              Brush.linearGradient(
                listOf(Color(0xFF4A1996), Color(0xFF280A59), Color(0xFF1A053A))
              )
            )
            .border(
              BorderStroke(
                1.4.dp,
                Brush.linearGradient(
                  listOf(Color(0xFFD8B4FE), Color(0xFF9333EA), Color(0xFF581C87), Color(0xFFC084FC))
                )
              ),
              RoundedCornerShape(24.dp)
            )
            .padding(horizontal = 18.dp, vertical = 18.dp)
            .testTag("reseller_wallet_balance_card")
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Purple3DDiamondIcon(size = 54.dp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = "My Balance",
                color = Color(0xFFE9D5FF),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold
              )
              Text(
                text = String.format(Locale.US, "%,d", availableDiamonds),
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("reseller_wallet_diamond_balance")
              )
              Text(
                text = if (hasEnoughForResellers) "Eligible • Min 5M / Max 100M" else "Min 5,000,000 (5M) Diamonds required",
                color = if (hasEnoughForResellers) Color(0xFF86EFAC) else Color(0xFFFCA5A5),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium
              )
            }
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = Color(0xAA2E1065),
              border = BorderStroke(1.2.dp, Color(0xFFC084FC).copy(alpha = 0.85f)),
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .clickable {
                  refreshSpinCount += 1
                  onRefreshBalance()
                }
                .testTag("reseller_wallet_refresh_btn")
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp)
              ) {
                Icon(
                  imageVector = Icons.Default.Refresh,
                  contentDescription = "Refresh balance",
                  tint = Color.White,
                  modifier = Modifier.size(16.dp).rotate(refreshRotation)
                )
                Text(
                  text = "Refresh",
                  color = Color.White,
                  fontSize = 12.5.sp,
                  fontWeight = FontWeight.Bold
                )
              }
            }
          }
        }

        // 2. Reseller Selector Pill Row (5M Gate!)
        GlowInputContainer(
          modifier = Modifier
            .clickable {
              if (!hasEnoughForResellers) {
                showMinDiamondDialog = true
                Toast.makeText(
                  context,
                  "Your diamonds are not complete. Minimum 5M diamonds required.",
                  Toast.LENGTH_LONG
                ).show()
              } else {
                showResellerPickerSheet = true
              }
            }
            .testTag("reseller_wallet_picker_row")
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 52.dp)
              .padding(horizontal = 16.dp, vertical = 10.dp)
          ) {
            Icon(
              imageVector = Icons.Default.Person,
              contentDescription = null,
              tint = Color(0xFFA855F7),
              modifier = Modifier.size(22.dp)
            )
            if (selectedReseller == null) {
              Text(
                text = "Reseller",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
              )
            } else {
              val r = selectedReseller!!
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = r.name,
                  color = Color.White,
                  fontSize = 14.5.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Text(
                  text = "ID: ${r.userLivoId} • ${r.resellerId}${if (r.contactInfo.isNotBlank()) " • ${r.contactInfo}" else ""}",
                  color = Color(0xFFD8B4FE),
                  fontSize = 11.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
            }
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
              contentDescription = "Choose Reseller",
              tint = Color(0xFFD8B4FE),
              modifier = Modifier.size(22.dp)
            )
          }
        }

        // 3. Diamonds Input Pill Row
        GlowInputContainer {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 54.dp)
              .padding(horizontal = 16.dp, vertical = 8.dp)
          ) {
            Purple3DDiamondIcon(size = 24.dp)
            Text(
              text = "Diamonds",
              color = Color.White,
              fontSize = 14.5.sp,
              fontWeight = FontWeight.Bold
            )
            Box(
              modifier = Modifier
                .width(1.dp)
                .height(22.dp)
                .background(Color(0x55C084FC))
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
              if (diamondsInput.isEmpty()) {
                Text(
                  text = "Enter Number of Diamonds",
                  color = Color(0xFF9C8FB8),
                  fontSize = 14.sp
                )
              }
              BasicTextField(
                value = diamondsInput,
                onValueChange = { raw ->
                  val digits = raw.filter(Char::isDigit).take(10)
                  diamondsInput = digits
                },
                singleLine = true,
                textStyle = TextStyle(
                  color = Color.White,
                  fontSize = 15.sp,
                  fontWeight = FontWeight.Bold
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                cursorBrush = SolidColor(Color(0xFFC084FC)),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("reseller_wallet_diamonds_input")
              )
            }
            if (availableDiamonds >= MIN_WITHDRAWAL_DIAMONDS) {
              TextButton(
                onClick = {
                  diamondsInput = availableDiamonds.coerceAtMost(MAX_WITHDRAWAL_DIAMONDS).toString()
                },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                modifier = Modifier.minimumInteractiveComponentSize()
              ) {
                Text("MAX", color = Color(0xFFE879F9), fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
              }
            }
          }
        }

        if (formError != null) {
          Text(
            text = formError,
            color = Color(0xFFFCA5A5),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 6.dp)
          )
        }

        // 4. Reseller Coins Output Pill Row (after 30% deduction!)
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
              Brush.horizontalGradient(
                listOf(Color(0xFF311068), Color(0xFF1F0845), Color(0xFF2B0E5B))
              )
            )
            .border(1.2.dp, Color(0xFFA855F7).copy(alpha = 0.8f), RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(
                  Brush.radialGradient(listOf(Color(0xFFFFF099), Color(0xFFF59E0B), Color(0xFFB45309)))
                )
            ) {
              Icon(
                imageVector = Icons.Default.MonetizationOn,
                contentDescription = null,
                tint = Color(0xFF78350F),
                modifier = Modifier.size(18.dp)
              )
            }
            Text(
              text = "Reseller Coins",
              color = Color.White,
              fontSize = 14.5.sp,
              fontWeight = FontWeight.Bold
            )
            Box(
              modifier = Modifier
                .width(1.dp)
                .height(22.dp)
                .background(Color(0x55C084FC))
            )
            Text(
              text = String.format(Locale.US, "%,d", resellerCoinsPreview),
              color = Color(0xFFFFE082),
              fontSize = 17.sp,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier.weight(1f).testTag("reseller_wallet_coins_preview")
            )
            Text(
              text = "-$effectiveFee%",
              color = Color(0xFFD8B4FE),
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold
            )
          }
        }

        // Strict USD ($) Payout Indicator for ALL countries
        Row(
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
        ) {
          Text(
            text = "Min: 5M • Max: 100M Diamonds",
            color = Color(0xFFB8A7D9),
            fontSize = 11.sp
          )
          Text(
            text = "Payment: $${String.format(Locale.US, "%.2f", estUsdPayout)} USD",
            color = Color(0xFF86EFAC),
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.testTag("reseller_wallet_usd_payout")
          )
        }

        // 5. Payment Information Header Banner
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
              Brush.horizontalGradient(
                listOf(Color(0xFF2E1065), Color(0xFF1E0842), Color(0xFF3B1275))
              )
            )
            .border(1.1.dp, Color(0xFFA855F7).copy(alpha = 0.65f), RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                  Brush.linearGradient(listOf(Color(0xFF9333EA), Color(0xFF5B21B6)))
                )
            ) {
              Icon(
                imageVector = Icons.Default.AccountBalanceWallet,
                contentDescription = null,
                tint = Color(0xFFF5D0FE),
                modifier = Modifier.size(22.dp)
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Please enter your payment information.",
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.ExtraBold
              )
              Text(
                text = "We will send your reseller coins to this account.",
                color = Color(0xFFD6C7F7),
                fontSize = 11.5.sp
              )
            }
          }
        }

        // 6. Required Payment Inputs (ALL 3 MANDATORY)
        RequiredGlowField(
          value = receivingAccount,
          onValueChange = { receivingAccount = it },
          placeholder = "Receiving account",
          icon = Icons.Default.CreditCard,
          testTag = "reseller_wallet_receiving_account_input"
        )
        RequiredGlowField(
          value = recipientName,
          onValueChange = { recipientName = it },
          placeholder = "Recipient's Name",
          icon = Icons.Default.Person,
          testTag = "reseller_wallet_recipient_name_input"
        )
        RequiredGlowField(
          value = bankName,
          onValueChange = { bankName = it },
          placeholder = "Bank Name",
          icon = Icons.Default.AccountBalance,
          testTag = "reseller_wallet_bank_name_input"
        )

        Spacer(modifier = Modifier.height(6.dp))

        // 7. Confirm Glowing Gradient Button
        val confirmBrush = if (isFormReady) {
          Brush.horizontalGradient(listOf(Color(0xFF7C3AED), Color(0xFFA855F7), Color(0xFF6D28D9)))
        } else {
          Brush.horizontalGradient(listOf(Color(0xFF4C1D95).copy(alpha = 0.72f), Color(0xFF5B21B6).copy(alpha = 0.72f)))
        }
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(confirmBrush)
            .border(
              1.4.dp,
              if (isFormReady) Color(0xFFE9D5FF) else Color(0xFF9333EA).copy(alpha = 0.55f),
              RoundedCornerShape(999.dp)
            )
            .clickable(enabled = !isSubmitting) {
              when {
                !hasEnoughForResellers -> {
                  showMinDiamondDialog = true
                  Toast.makeText(context, "Your diamonds are not complete (min 5M required).", Toast.LENGTH_LONG).show()
                }
                selectedReseller == null -> {
                  Toast.makeText(context, "Please select a reseller first.", Toast.LENGTH_SHORT).show()
                  showResellerPickerSheet = true
                }
                diamondsValue < MIN_WITHDRAWAL_DIAMONDS -> {
                  Toast.makeText(context, "Minimum withdrawal is 5,000,000 (5M) Diamonds.", Toast.LENGTH_SHORT).show()
                }
                diamondsValue > MAX_WITHDRAWAL_DIAMONDS -> {
                  Toast.makeText(context, "Maximum withdrawal is 100,000,000 (100M) Diamonds.", Toast.LENGTH_SHORT).show()
                }
                diamondsValue > availableDiamonds -> {
                  Toast.makeText(context, "Insufficient diamond balance.", Toast.LENGTH_SHORT).show()
                }
                receivingAccount.trim().length < 4 || recipientName.trim().length < 2 || bankName.trim().length < 2 -> {
                  Toast.makeText(context, "Please fill Receiving account, Recipient's Name, and Bank Name.", Toast.LENGTH_LONG).show()
                }
                else -> {
                  val targetReseller = selectedReseller!!
                  isSubmitting = true
                  scope.launch {
                    val res = onSubmitWithdrawal(
                      targetReseller,
                      diamondsValue,
                      receivingAccount.trim(),
                      recipientName.trim(),
                      bankName.trim()
                    )
                    isSubmitting = false
                    res.onSuccess {
                      diamondsInput = ""
                      receivingAccount = ""
                      recipientName = ""
                      bankName = ""
                      selectedReseller = null
                      Toast.makeText(context, "Withdrawal ${it.requestId} submitted! ($${String.format(Locale.US, "%.2f", it.payoutUsdAmount)} USD)", Toast.LENGTH_LONG).show()
                      showHistoryDialog = true
                    }.onFailure { err ->
                      Toast.makeText(context, err.message ?: "Withdrawal failed", Toast.LENGTH_LONG).show()
                    }
                  }
                }
              }
            }
            .testTag("reseller_wallet_confirm_btn")
        ) {
          if (isSubmitting) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.4.dp, modifier = Modifier.size(22.dp))
          } else {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp)
              )
              Text(
                text = "Confirm",
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  // Min 5M Diamonds Gate Dialog
  if (showMinDiamondDialog) {
    AlertDialog(
      onDismissRequest = { showMinDiamondDialog = false },
      containerColor = Color(0xFF1A0838),
      title = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Purple3DDiamondIcon(size = 24.dp)
          Text("Diamonds Not Complete", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
        }
      },
      text = {
        Text(
          text = "Your diamonds are not complete yet.\n\nYou need at least 5,000,000 (5M) Diamonds to view resellers and submit a withdrawal.\n\nCurrent balance: ${String.format(Locale.US, "%,d", availableDiamonds)} Diamonds",
          color = Color(0xFFE9D5FF),
          fontSize = 13.sp,
          lineHeight = 18.sp
        )
      },
      confirmButton = {
        Button(
          onClick = { showMinDiamondDialog = false },
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF9333EA)),
          modifier = Modifier.heightIn(min = 48.dp)
        ) {
          Text("OK", color = Color.White, fontWeight = FontWeight.Bold)
        }
      }
    )
  }

  // Searchable Reseller Picker Dialog (Only reachable when balance >= 5M!)
  if (showResellerPickerSheet && hasEnoughForResellers) {
    var searchQuery by remember { mutableStateOf("") }
    var resellerTypeFilter by remember { mutableIntStateOf(0) } // 0: All, 1: Coin Reseller, 2: Super Reseller
    val filtered = remember(selectableResellers, searchQuery, resellerTypeFilter) {
      val q = searchQuery.trim()
      selectableResellers.filter { r ->
        val matchesType = when (resellerTypeFilter) {
          1 -> !r.isSuperReseller
          2 -> r.isSuperReseller
          else -> true
        }
        val matchesQuery = q.isBlank() ||
          r.name.contains(q, ignoreCase = true) ||
          r.resellerId.contains(q, ignoreCase = true) ||
          r.userLivoId.toString().contains(q) ||
          r.contactInfo.contains(q, ignoreCase = true)
        matchesType && matchesQuery
      }
    }
    Dialog(
      onDismissRequest = { showResellerPickerSheet = false },
      properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color(0xFF0E0222))
          .statusBarsPadding()
          .navigationBarsPadding()
          .testTag("reseller_picker_dialog")
      ) {
        Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            GlowCircleIconButton(
              icon = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Close reseller list",
              onClick = { showResellerPickerSheet = false }
            )
            Text(
              text = "Select Reseller (${filtered.size})",
              color = Color.White,
              fontSize = 17.sp,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier.weight(1f)
            )
          }
          Spacer(modifier = Modifier.height(10.dp))
          GlowInputContainer {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
              Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFFC084FC), modifier = Modifier.size(20.dp))
              Box(modifier = Modifier.weight(1f)) {
                if (searchQuery.isEmpty()) {
                  Text("Search by Phone, ID, or Name", color = Color(0xFF9C8FB8), fontSize = 13.5.sp)
                }
                BasicTextField(
                  value = searchQuery,
                  onValueChange = { searchQuery = it },
                  singleLine = true,
                  textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                  cursorBrush = SolidColor(Color(0xFFC084FC)),
                  modifier = Modifier.fillMaxWidth().testTag("reseller_picker_search_input")
                )
              }
              if (searchQuery.isNotEmpty()) {
                IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(48.dp)) {
                  Icon(Icons.Default.Close, contentDescription = "Clear", tint = Color(0xFFD8B4FE), modifier = Modifier.size(18.dp))
                }
              }
            }
          }
          Spacer(modifier = Modifier.height(10.dp))
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            listOf(
              0 to "All (${selectableResellers.size})",
              1 to "Coin (${selectableResellers.count { !it.isSuperReseller }})",
              2 to "Super (${selectableResellers.count { it.isSuperReseller }})"
            ).forEach { (idx, label) ->
              val selected = resellerTypeFilter == idx
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (selected) Color(0xFF9333EA) else Color(0xFF1F0A42),
                border = BorderStroke(
                  1.dp,
                  if (selected) Color(0xFFE879F9) else Color(0x559333EA)
                ),
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .clip(RoundedCornerShape(999.dp))
                  .clickable { resellerTypeFilter = idx }
                  .testTag("reseller_filter_chip_$idx")
              ) {
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                  Text(
                    text = label,
                    color = if (selected) Color.White else Color(0xFFD8B4FE),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                  )
                }
              }
            }
          }
          Spacer(modifier = Modifier.height(10.dp))
          if (filtered.isEmpty()) {
            EmptyStateView(
              icon = Icons.Default.Storefront,
              title = "No resellers found",
              description = "Try searching with a different phone number, MILO ID, or Reseller ID."
            )
          } else {
            LazyColumn(
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.weight(1f)
            ) {
              items(filtered, key = { it.resellerId }) { r ->
                val avatar = r.avatarUrl.ifBlank { userAvatarById[r.userId].orEmpty() }
                val usdRate = if (r.currencyCode.equals("USD", true)) {
                  r.exchangeRatePer10kDiamonds
                } else {
                  10_000.0 / diamondsPerUsd.coerceAtLeast(1L).toDouble()
                }
                Surface(
                  shape = RoundedCornerShape(16.dp),
                  color = Color(0xFF1D0840),
                  border = BorderStroke(
                    1.dp,
                    if (selectedReseller?.resellerId == r.resellerId) Color(0xFFE879F9) else Color(0x559333EA)
                  ),
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                      selectedReseller = r
                      showResellerPickerSheet = false
                    }
                    .testTag("pick_reseller_${r.resellerId}")
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(12.dp)
                  ) {
                    Box(
                      contentAlignment = Alignment.BottomEnd,
                      modifier = Modifier.size(46.dp)
                    ) {
                      Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(46.dp).clip(CircleShape).background(Color(0xFF331168))
                      ) {
                        if (avatar.isNotBlank()) {
                          LivoMediaImage(model = avatar, contentDescription = r.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        } else {
                          Icon(Icons.Default.Person, contentDescription = null, tint = Color(0xFFD8B4FE), modifier = Modifier.size(24.dp))
                        }
                      }
                      Box(
                        modifier = Modifier
                          .size(11.dp)
                          .clip(CircleShape)
                          .background(if (r.isOnline) SpeakingGreen else Color(0xFF64748B))
                      )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(r.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Surface(
                          shape = RoundedCornerShape(6.dp),
                          color = if (r.isSuperReseller) LivoGold.copy(alpha = 0.24f) else Color(0xFF0EA5E9).copy(alpha = 0.22f)
                        ) {
                          Text(
                            text = if (r.isSuperReseller) "SUPER RESELLER" else "COIN RESELLER",
                            color = if (r.isSuperReseller) LivoGold else Color(0xFF7DD3FC),
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                          )
                        }
                      }
                      Text(
                        text = "ID: ${r.userLivoId} • ${r.resellerId}",
                        color = Color(0xFFD8B4FE),
                        fontSize = 11.sp
                      )
                      if (r.contactInfo.isNotBlank()) {
                        Text(
                          text = "Phone: ${r.contactInfo}",
                          color = Color(0xFFB8A7D9),
                          fontSize = 11.sp
                        )
                      }
                      Text(
                        text = "$${String.format(Locale.US, "%.4f", usdRate).trimEnd('0').trimEnd('.')} USD / 10K 💎 • Orders: ${r.successfulOrders}",
                        color = Color(0xFF86EFAC),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                      )
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Color(0xFFC084FC))
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  // Withdrawal History (and Reseller Orders Desk if reseller/official)
  if (showHistoryDialog) {
    var historyTab by remember { mutableIntStateOf(0) }
    val showDeskTab = myResellerProfile != null || isOfficial
    Dialog(
      onDismissRequest = { showHistoryDialog = false },
      properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color(0xFF0E0222))
          .statusBarsPadding()
          .navigationBarsPadding()
          .testTag("reseller_wallet_history_dialog")
      ) {
        Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            GlowCircleIconButton(
              icon = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Close history",
              onClick = { showHistoryDialog = false }
            )
            Text(
              text = "Withdrawal History",
              color = Color.White,
              fontSize = 17.sp,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier.weight(1f)
            )
            if (myResellerProfile != null) {
              TextButton(
                onClick = {
                  showHistoryDialog = false
                  onOpenResellerSettings()
                },
                modifier = Modifier.heightIn(min = 48.dp)
              ) {
                Text("Desk", color = LivoGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              }
            }
          }
          if (showDeskTab) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              listOf("My Requests (${myWithdrawals.size})", "Incoming (${incomingResellerOrders.size})").forEachIndexed { idx, label ->
                val sel = historyTab == idx
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color = if (sel) Color(0xFF7C3AED) else Color(0xFF210948),
                  border = BorderStroke(1.dp, if (sel) Color(0xFFE9D5FF) else Color(0x44A855F7)),
                  modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clickable { historyTab = idx }
                ) {
                  Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
                    Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                  }
                }
              }
            }
          }
          Spacer(modifier = Modifier.height(10.dp))
          if (historyTab == 0) {
            if (myWithdrawals.isEmpty()) {
              EmptyStateView(
                icon = Icons.Default.History,
                title = "No withdrawal history yet",
                description = "Your submitted reseller withdrawal requests will appear here with USD amounts."
              )
            } else {
              LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                items(myWithdrawals, key = { it.requestId }) { req ->
                  UserWithdrawalHistoryCard(
                    req = req,
                    onCancel = { onCancelWithdrawal(req) }
                  )
                }
              }
            }
          } else {
            if (incomingResellerOrders.isEmpty()) {
              EmptyStateView(
                icon = Icons.Default.ReceiptLong,
                title = "No incoming orders",
                description = "Incoming withdrawal requests assigned to your reseller account appear here."
              )
            } else {
              LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                items(incomingResellerOrders, key = { it.requestId }) { order ->
                  ResellerOrderActionCard(
                    order = order,
                    onUploadProof = { uri -> repository.uploadPaymentProofImage(uri) },
                    onUpdateStatus = { status, note, proofUrl, txId ->
                      onUpdateOrderStatus(order, status, note ?: "", proofUrl, txId)
                    }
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

@Composable
private fun GlowCircleIconButton(
  icon: ImageVector,
  contentDescription: String,
  onClick: () -> Unit,
  testTag: String? = null
) {
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .size(48.dp)
      .clip(CircleShape)
      .background(Color(0x882E1065))
      .border(1.2.dp, Color(0xFFC084FC).copy(alpha = 0.78f), CircleShape)
      .clickable(onClick = onClick)
      .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
  ) {
    Icon(imageVector = icon, contentDescription = contentDescription, tint = Color.White, modifier = Modifier.size(22.dp))
  }
}

@Composable
private fun GlowInputContainer(
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit
) {
  Box(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(18.dp))
      .background(Color(0xCC16072F))
      .border(1.1.dp, Color(0xFFA855F7).copy(alpha = 0.58f), RoundedCornerShape(18.dp))
  ) {
    content()
  }
}

@Composable
private fun RequiredGlowField(
  value: String,
  onValueChange: (String) -> Unit,
  placeholder: String,
  icon: ImageVector,
  testTag: String
) {
  GlowInputContainer {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 52.dp)
        .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = Color(0xFFA855F7),
        modifier = Modifier.size(21.dp)
      )
      Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text = placeholder, color = Color(0xFFB5A9CE), fontSize = 14.sp)
            Text(text = "*", color = Color(0xFFEF4444), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
          }
        }
        BasicTextField(
          value = value,
          onValueChange = onValueChange,
          singleLine = true,
          textStyle = TextStyle(color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold),
          cursorBrush = SolidColor(Color(0xFFC084FC)),
          modifier = Modifier.fillMaxWidth().testTag(testTag)
        )
      }
      if (value.isNotBlank()) {
        Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF86EFAC), modifier = Modifier.size(16.dp))
      }
    }
  }
}

@Composable
private fun Purple3DDiamondIcon(size: Dp) {
  Canvas(modifier = Modifier.size(size)) {
    val w = this.size.width
    val h = this.size.height
    val topLeft = Offset(w * 0.24f, h * 0.14f)
    val topRight = Offset(w * 0.76f, h * 0.14f)
    val midLeft = Offset(w * 0.06f, h * 0.40f)
    val midRight = Offset(w * 0.94f, h * 0.40f)
    val bottom = Offset(w * 0.50f, h * 0.92f)
    val centerTop = Offset(w * 0.50f, h * 0.14f)
    val centerMidLeft = Offset(w * 0.34f, h * 0.40f)
    val centerMidRight = Offset(w * 0.66f, h * 0.40f)

    // Base glow shadow
    drawCircle(
      brush = Brush.radialGradient(listOf(Color(0x88C084FC), Color.Transparent)),
      radius = w * 0.55f,
      center = Offset(w * 0.5f, h * 0.48f)
    )
    // Crown facets
    drawPath(Path().apply { moveTo(topLeft.x, topLeft.y); lineTo(midLeft.x, midLeft.y); lineTo(centerMidLeft.x, centerMidLeft.y); close() }, Color(0xFFDDD6FE))
    drawPath(Path().apply { moveTo(topLeft.x, topLeft.y); lineTo(centerMidLeft.x, centerMidLeft.y); lineTo(centerTop.x, centerTop.y); close() }, Color(0xFFF5D0FE))
    drawPath(Path().apply { moveTo(centerTop.x, centerTop.y); lineTo(centerMidLeft.x, centerMidLeft.y); lineTo(centerMidRight.x, centerMidRight.y); close() }, Color(0xFFFFFFFF))
    drawPath(Path().apply { moveTo(centerTop.x, centerTop.y); lineTo(centerMidRight.x, centerMidRight.y); lineTo(topRight.x, topRight.y); close() }, Color(0xFFC084FC))
    drawPath(Path().apply { moveTo(topRight.x, topRight.y); lineTo(centerMidRight.x, centerMidRight.y); lineTo(midRight.x, midRight.y); close() }, Color(0xFFA855F7))
    // Lower pavilion facets
    drawPath(Path().apply { moveTo(midLeft.x, midLeft.y); lineTo(centerMidLeft.x, centerMidLeft.y); lineTo(bottom.x, bottom.y); close() }, Color(0xFF9333EA))
    drawPath(Path().apply { moveTo(centerMidLeft.x, centerMidLeft.y); lineTo(centerMidRight.x, centerMidRight.y); lineTo(bottom.x, bottom.y); close() }, Color(0xFF7E22CE))
    drawPath(Path().apply { moveTo(centerMidRight.x, centerMidRight.y); lineTo(midRight.x, midRight.y); lineTo(bottom.x, bottom.y); close() }, Color(0xFF581C87))
  }
}
