package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Bounty
import com.example.data.PaymentMethod
import com.example.data.PaymentStatus
import com.example.data.formatCurrency
import com.example.ui.theme.NearBidThemeTokens

/**
 * Simple, jargon-free 2-step Payment Page (1. Pay -> 2. Confirmed).
 * Replaces the previous multi-stage escrow/advance form with a clean, direct payment experience.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimplePaymentScreen(
    bounty: Bounty,
    isRequester: Boolean,
    isAcceptedWorker: Boolean,
    isBusy: Boolean,
    onMarkPaid: (method: PaymentMethod, reference: String) -> Unit,
    onConfirmReceipt: () -> Unit,
    onShowMessage: (String) -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val statusColors = NearBidThemeTokens.statusColors
    val agreedTotal = bounty.effectiveAgreedAmount
    val currentStatus = bounty.paymentStatusEnum
    val isPaidOrConfirmed = currentStatus == PaymentStatus.RELEASED || currentStatus == PaymentStatus.CONFIRMED
    val isConfirmed = currentStatus == PaymentStatus.CONFIRMED

    var selectedMethod by remember(bounty.paymentMethod) { mutableStateOf(bounty.paymentMethodEnum) }
    var refText by remember(bounty.paymentReference) { mutableStateOf(bounty.paymentReference) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Payment", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("payment_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // 1. Clean Hero Amount Card + 2-Step Status
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = 1.5.dp,
                        color = if (isConfirmed) statusColors.success.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("simple_payment_hero")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        if (isConfirmed) statusColors.successContainer.copy(alpha = 0.55f)
                                        else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.38f),
                                        MaterialTheme.colorScheme.surface
                                    )
                                )
                            )
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = when {
                                isConfirmed -> "AMOUNT PAID & CONFIRMED"
                                isPaidOrConfirmed -> "AMOUNT PAID"
                                isRequester -> "AMOUNT TO PAY"
                                else -> "AMOUNT TO RECEIVE"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Text(
                            text = formatCurrency(agreedTotal),
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isConfirmed) statusColors.success else MaterialTheme.colorScheme.primary
                        )

                        Text(
                            text = bounty.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )

                        Spacer(Modifier.height(4.dp))

                        // Simple 2-step indicator: 1. Pay -> 2. Confirmed
                        SimpleTwoStepIndicator(
                            step1Done = isPaidOrConfirmed,
                            step2Done = isConfirmed
                        )
                    }
                }

                // 2. Role & Status-Specific Simple Action Section
                when {
                    isConfirmed -> {
                        PaymentReceiptCard(
                            amount = agreedTotal,
                            method = bounty.paymentMethodEnum,
                            reference = bounty.paymentReference,
                            subtitle = if (isRequester) {
                                "Your helper confirmed receiving ${formatCurrency(agreedTotal)}."
                            } else {
                                "You confirmed receiving ${formatCurrency(agreedTotal)} from ${bounty.requesterName}."
                            }
                        )
                    }

                    isRequester && currentStatus != PaymentStatus.RELEASED -> {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Text(
                                    text = "How are you paying?",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )

                                // 3 Big Clean Payment Method Cards
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    PaymentMethodOptionTile(
                                        method = PaymentMethod.UPI,
                                        subtitle = "GPay / PhonePe",
                                        icon = Icons.Rounded.Payments,
                                        selected = selectedMethod == PaymentMethod.UPI,
                                        onClick = { selectedMethod = PaymentMethod.UPI },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("pay_method_upi")
                                    )
                                    PaymentMethodOptionTile(
                                        method = PaymentMethod.CASH,
                                        subtitle = "In person",
                                        icon = Icons.Rounded.AccountBalanceWallet,
                                        selected = selectedMethod == PaymentMethod.CASH,
                                        onClick = { selectedMethod = PaymentMethod.CASH },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("pay_method_cash")
                                    )
                                    PaymentMethodOptionTile(
                                        method = PaymentMethod.BANK_TRANSFER,
                                        subtitle = "Transfer",
                                        icon = Icons.Rounded.AccountBalance,
                                        selected = selectedMethod == PaymentMethod.BANK_TRANSFER,
                                        onClick = { selectedMethod = PaymentMethod.BANK_TRANSFER },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("pay_method_bank_transfer")
                                    )
                                }

                                if (selectedMethod == PaymentMethod.UPI) {
                                    OutlinedButton(
                                        onClick = {
                                            val upiUri = Uri.parse(
                                                "upi://pay?am=$agreedTotal&cu=INR&tn=${Uri.encode("NearBid: ${bounty.title.take(35)}")}"
                                            )
                                            val intent = Intent(Intent.ACTION_VIEW, upiUri)
                                            try {
                                                context.startActivity(Intent.createChooser(intent, "Pay via UPI App"))
                                            } catch (_: Exception) {
                                                onShowMessage("No UPI app found. You can pay manually and mark paid below.")
                                            }
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("open_upi_app_button")
                                    ) {
                                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Open UPI App (${formatCurrency(agreedTotal)})", fontWeight = FontWeight.SemiBold)
                                    }
                                }

                                OutlinedTextField(
                                    value = refText,
                                    onValueChange = { refText = it.take(80) },
                                    label = { Text("Note or UPI Ref (optional)") },
                                    placeholder = { Text("e.g. Paid via GPay or Cash handed over") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("payment_ref_input")
                                )

                                Button(
                                    onClick = {
                                        onMarkPaid(
                                            selectedMethod,
                                            refText.trim().ifBlank { "Paid via ${selectedMethod.shortLabel}" }
                                        )
                                    },
                                    enabled = !isBusy,
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = statusColors.successButton,
                                        contentColor = statusColors.onSuccessButton
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                        .testTag("release_payment_button")
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Mark ${formatCurrency(agreedTotal)} as Paid",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Text(
                                    text = "Once you tap Mark as Paid, your helper will get a notification to confirm receipt.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    isRequester && currentStatus == PaymentStatus.RELEASED -> {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = statusColors.warningContainer.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, statusColors.warning.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.Schedule,
                                        contentDescription = null,
                                        tint = statusColors.onWarningContainer,
                                        modifier = Modifier.size(26.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = "Waiting for Helper Confirmation",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = statusColors.onWarningContainer
                                    )
                                }
                                Text(
                                    text = "You marked ${formatCurrency(agreedTotal)} as paid via ${bounty.paymentMethodEnum.shortLabel}. Your helper can now tap Confirm Received.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = statusColors.onWarningContainer.copy(alpha = 0.9f)
                                )
                                if (bounty.paymentReference.isNotBlank()) {
                                    HorizontalDivider(color = statusColors.warning.copy(alpha = 0.25f))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Reference / Note",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = statusColors.onWarningContainer.copy(alpha = 0.8f)
                                        )
                                        Text(
                                            text = bounty.paymentReference,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = statusColors.onWarningContainer
                                        )
                                    }
                                }
                            }
                        }
                    }

                    isAcceptedWorker && currentStatus == PaymentStatus.RELEASED -> {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, statusColors.success.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Text(
                                    text = "${bounty.requesterName} marked payment sent",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                PaymentDetailRow(label = "Amount", value = formatCurrency(agreedTotal))
                                PaymentDetailRow(label = "Method", value = bounty.paymentMethodEnum.shortLabel)
                                if (bounty.paymentReference.isNotBlank()) {
                                    PaymentDetailRow(label = "Note / Ref", value = bounty.paymentReference)
                                }

                                Spacer(Modifier.height(2.dp))

                                Button(
                                    onClick = onConfirmReceipt,
                                    enabled = !isBusy,
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = statusColors.successButton,
                                        contentColor = statusColors.onSuccessButton
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                        .testTag("confirm_payment_received_button")
                                ) {
                                    Icon(Icons.Rounded.Verified, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Confirm ${formatCurrency(agreedTotal)} Received",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    isAcceptedWorker -> {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = "Payment Pending",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Once ${bounty.requesterName} sends ${formatCurrency(agreedTotal)}, you'll be able to confirm receipt right here.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SimpleTwoStepIndicator(
    step1Done: Boolean,
    step2Done: Boolean
) {
    val statusColors = NearBidThemeTokens.statusColors
    val lineColor by animateColorAsState(
        targetValue = if (step2Done) statusColors.success else if (step1Done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = tween(300),
        label = "paymentStepLine"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StepPill(number = "1", label = "Paid", done = step1Done)
        Box(
            modifier = Modifier
                .weight(1f)
                .height(3.dp)
                .padding(horizontal = 8.dp)
                .clip(CircleShape)
                .background(lineColor)
        )
        StepPill(number = "2", label = "Confirmed", done = step2Done)
    }
}

@Composable
private fun StepPill(
    number: String,
    label: String,
    done: Boolean
) {
    val statusColors = NearBidThemeTokens.statusColors
    val bg by animateColorAsState(
        targetValue = if (done) statusColors.successButton else MaterialTheme.colorScheme.surfaceVariant,
        animationSpec = tween(250),
        label = "stepPillBg"
    )
    val contentColor = if (done) statusColors.onSuccessButton else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(bg),
            contentAlignment = Alignment.Center
        ) {
            if (done) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = statusColors.onSuccessButton,
                    modifier = Modifier.size(16.dp)
                )
            } else {
                Text(
                    text = number,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = contentColor
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (done) FontWeight.Bold else FontWeight.Medium,
            color = if (done) statusColors.success else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PaymentMethodOptionTile(
    method: PaymentMethod,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        animationSpec = tween(200),
        label = "methodTileBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = tween(200),
        label = "methodTileBorder"
    )
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = method.shortLabel,
                tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
            Text(
                text = method.shortLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PaymentReceiptCard(
    amount: Long,
    method: PaymentMethod,
    reference: String,
    subtitle: String
) {
    val statusColors = NearBidThemeTokens.statusColors
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = statusColors.successContainer.copy(alpha = 0.8f),
        border = BorderStroke(1.5.dp, statusColors.success.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("payment_receipt_card")
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.ReceiptLong,
                    contentDescription = null,
                    tint = statusColors.onSuccessContainer,
                    modifier = Modifier.size(30.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Payment Complete ✓",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = statusColors.onSuccessContainer
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = statusColors.onSuccessContainer.copy(alpha = 0.88f)
                    )
                }
            }
            HorizontalDivider(color = statusColors.success.copy(alpha = 0.25f))
            PaymentDetailRow(
                label = "Amount Paid",
                value = formatCurrency(amount),
                labelColor = statusColors.onSuccessContainer.copy(alpha = 0.8f),
                valueColor = statusColors.onSuccessContainer
            )
            PaymentDetailRow(
                label = "Payment Method",
                value = method.shortLabel,
                labelColor = statusColors.onSuccessContainer.copy(alpha = 0.8f),
                valueColor = statusColors.onSuccessContainer
            )
            if (reference.isNotBlank()) {
                PaymentDetailRow(
                    label = "Reference / Note",
                    value = reference,
                    labelColor = statusColors.onSuccessContainer.copy(alpha = 0.8f),
                    valueColor = statusColors.onSuccessContainer
                )
            }
        }
    }
}

@Composable
private fun PaymentDetailRow(
    label: String,
    value: String,
    labelColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = labelColor
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = valueColor
        )
    }
}
