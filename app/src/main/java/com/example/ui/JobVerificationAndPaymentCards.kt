package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Bounty
import com.example.data.PaymentStatus
import com.example.data.WorkPhase
import com.example.data.formatCurrency
import com.example.ui.theme.NearBidThemeTokens

/**
 * 4-Digit OTP Job Start & Finish Handshake Card.
 * - Requester sees giant 4-digit Start & Finish codes to read aloud to the helper.
 * - Accepted Worker enters the 4-digit Start Code on arrival and Finish Code on completion.
 */
@Composable
fun OtpHandshakeCard(
    bounty: Bounty,
    isRequester: Boolean,
    isAcceptedWorker: Boolean,
    isBusy: Boolean,
    onVerifyStartOtp: (String) -> Unit,
    onVerifyFinishOtp: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!isRequester && !isAcceptedWorker) return
    if (bounty.acceptedBidderIds.isEmpty()) return

    var enteredStartCode by remember(bounty.id, bounty.startOtpVerified) { mutableStateOf("") }
    var enteredFinishCode by remember(bounty.id, bounty.finishOtpVerified) { mutableStateOf("") }
    var otpError by remember(bounty.startOtpVerified, bounty.finishOtpVerified) { mutableStateOf<String?>(null) }

    val phase = bounty.workPhaseEnum

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("otp_handshake_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Key,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "4-Digit Job OTP Handshake",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Safe attendance & work completion proof",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Visual 2-Step Phase Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StepStatusChip(
                    stepNumber = "1",
                    label = if (bounty.startOtpVerified) "Started ✓" else "Start OTP",
                    completed = bounty.startOtpVerified,
                    active = !bounty.startOtpVerified,
                    modifier = Modifier.weight(1f)
                )
                StepStatusChip(
                    stepNumber = "2",
                    label = if (bounty.finishOtpVerified || phase == WorkPhase.FINISHED) "Finished ✓" else "Finish OTP",
                    completed = bounty.finishOtpVerified || phase == WorkPhase.FINISHED,
                    active = bounty.startOtpVerified && !bounty.finishOtpVerified && phase != WorkPhase.FINISHED,
                    modifier = Modifier.weight(1f)
                )
            }

            if (isRequester) {
                // REQUESTER VIEW: Show big 4-digit codes to share verbally
                if (bounty.startOtp.length == 4) {
                    OtpCodeDisplayBox(
                        title = "STEP 1 • JOB START CODE",
                        subtitle = if (bounty.startOtpVerified) {
                            "Helper verified arrival & started work!"
                        } else {
                            "Share this 4-digit code when your helper arrives on site."
                        },
                        code = bounty.startOtp,
                        verified = bounty.startOtpVerified,
                        locked = false
                    )
                    OtpCodeDisplayBox(
                        title = "STEP 2 • JOB FINISH CODE",
                        subtitle = when {
                            bounty.finishOtpVerified || phase == WorkPhase.FINISHED ->
                                "Work completion verified via 4-digit Finish Code!"
                            !bounty.startOtpVerified ->
                                "Unlocks once the helper verifies the Start Code."
                            else ->
                                "Share this code ONLY when the job is completely finished."
                        },
                        code = bounty.finishOtp,
                        verified = bounty.finishOtpVerified || phase == WorkPhase.FINISHED,
                        locked = !bounty.startOtpVerified && !bounty.finishOtpVerified
                    )
                } else {
                    Text(
                        text = "4-digit Start & Finish OTP codes are automatically generated when you book a helper.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (isAcceptedWorker) {
                val statusColors = NearBidThemeTokens.statusColors
                // WORKER VIEW: Enter 4-digit Start OTP, then Finish OTP
                when {
                    bounty.finishOtpVerified || phase == WorkPhase.FINISHED -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = statusColors.successContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.Verified,
                                    contentDescription = null,
                                    tint = statusColors.onSuccessContainer,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Start & Finish OTP Verified!",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = statusColors.onSuccessContainer,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Attendance and completion are recorded. Check payment status below.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = statusColors.onSuccessContainer.copy(alpha = 0.88f)
                                    )
                                }
                            }
                        }
                    }

                    !bounty.startOtpVerified -> {
                        Text(
                            text = "Arrived at ${bounty.areaName}? Ask ${bounty.requesterName} for the 4-digit Start Code to begin work.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = enteredStartCode,
                            onValueChange = { raw ->
                                enteredStartCode = raw.filter { it.isDigit() }.take(4)
                                otpError = null
                            },
                            label = { Text("Enter 4-Digit Start Code") },
                            placeholder = { Text("e.g. 4829") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("start_otp_input")
                        )
                        if (otpError != null) {
                            Text(
                                text = otpError ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Button(
                            onClick = {
                                if (enteredStartCode.length != 4) {
                                    otpError = "Please type all 4 digits."
                                } else {
                                    otpError = null
                                    onVerifyStartOtp(enteredStartCode)
                                }
                            },
                            enabled = !isBusy && enteredStartCode.length == 4,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("verify_start_otp_button")
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Verify Start Code & Begin Work", fontWeight = FontWeight.Bold)
                        }
                    }

                    else -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = statusColors.successContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = statusColors.onSuccessContainer, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Start Code Verified • Work is In Progress",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = statusColors.onSuccessContainer,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Text(
                            text = "Done with the task? Ask ${bounty.requesterName} for the 4-digit Finish Code to complete the job.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = enteredFinishCode,
                            onValueChange = { raw ->
                                enteredFinishCode = raw.filter { it.isDigit() }.take(4)
                                otpError = null
                            },
                            label = { Text("Enter 4-Digit Finish Code") },
                            placeholder = { Text("e.g. 7315") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("finish_otp_input")
                        )
                        if (otpError != null) {
                            Text(
                                text = otpError ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Button(
                            onClick = {
                                if (enteredFinishCode.length != 4) {
                                    otpError = "Please type all 4 digits."
                                } else {
                                    otpError = null
                                    onVerifyFinishOtp(enteredFinishCode)
                                }
                            },
                            enabled = !isBusy && enteredFinishCode.length == 4,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = statusColors.successButton,
                                contentColor = statusColors.onSuccessButton
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("verify_finish_otp_button")
                        ) {
                            Icon(Icons.Rounded.Verified, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Verify Finish Code & Complete", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepStatusChip(
    stepNumber: String,
    label: String,
    completed: Boolean,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val statusColors = NearBidThemeTokens.statusColors
    val bg = when {
        completed -> statusColors.successContainer
        active -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    }
    val fg = when {
        completed -> statusColors.onSuccessContainer
        active -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(fg.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stepNumber,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = fg
                )
            }
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = fg
            )
        }
    }
}

@Composable
private fun OtpCodeDisplayBox(
    title: String,
    subtitle: String,
    code: String,
    verified: Boolean,
    locked: Boolean
) {
    val statusColors = NearBidThemeTokens.statusColors
    val bg = when {
        verified -> statusColors.successContainer.copy(alpha = 0.75f)
        locked -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        else -> statusColors.warningContainer.copy(alpha = 0.7f)
    }
    val accent = when {
        verified -> statusColors.onSuccessContainer
        locked -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> statusColors.onWarningContainer
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
                if (verified) {
                    Surface(shape = CircleShape, color = statusColors.successButton) {
                        Text(
                            text = "VERIFIED ✓",
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColors.onSuccessButton,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                } else if (locked) {
                    Icon(Icons.Rounded.Lock, contentDescription = "Locked", tint = accent, modifier = Modifier.size(16.dp))
                }
            }

            // 4 Giant Digit Boxes
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
            ) {
                val chars = if (locked) listOf("•", "•", "•", "•") else code.padEnd(4, '-').map { it.toString() }
                chars.forEach { digit ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.5f)),
                        modifier = Modifier.size(width = 52.dp, height = 52.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = digit,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (locked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Compact, clutter-free Payment Summary Card shown on BountyDetailScreen.
 * Opens the dedicated SimplePaymentScreen for paying or confirming payment receipt.
 */
@Composable
fun SimplePaymentSummaryCard(
    bounty: Bounty,
    isRequester: Boolean,
    isAcceptedWorker: Boolean,
    onOpenPaymentPage: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!isRequester && !isAcceptedWorker) return
    if (bounty.acceptedBidderIds.isEmpty()) return

    val statusColors = NearBidThemeTokens.statusColors
    val agreedTotal = bounty.effectiveAgreedAmount
    val currentStatus = bounty.paymentStatusEnum
    val isConfirmed = currentStatus == PaymentStatus.CONFIRMED
    val isWaitingConfirm = currentStatus == PaymentStatus.RELEASED

    val badgeBg = when {
        isConfirmed -> statusColors.successContainer
        isWaitingConfirm -> statusColors.warningContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val badgeFg = when {
        isConfirmed -> statusColors.onSuccessContainer
        isWaitingConfirm -> statusColors.onWarningContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val badgeLabel = when {
        isConfirmed -> "Paid ✓"
        isWaitingConfirm -> if (isAcceptedWorker) "Confirm Receipt" else "Waiting Confirmation"
        else -> "Pending"
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.5.dp,
            color = if (isConfirmed) statusColors.success.copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("milestone_escrow_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isConfirmed) statusColors.successContainer else MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isConfirmed) Icons.Rounded.ReceiptLong else Icons.Rounded.Payments,
                            contentDescription = null,
                            tint = if (isConfirmed) statusColors.onSuccessContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Payment",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = badgeBg
                        ) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeFg,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatCurrency(agreedTotal),
                        style = MaterialTheme.typography.titleLarge,
                        color = if (isConfirmed) statusColors.success else MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.ExtraBold
                    )
                    if (isWaitingConfirm || isConfirmed) {
                        Text(
                            text = "via ${bounty.paymentMethodEnum.shortLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            val showPrimaryAction = (isRequester && !isWaitingConfirm && !isConfirmed) ||
                (isAcceptedWorker && isWaitingConfirm)

            if (showPrimaryAction) {
                Button(
                    onClick = onOpenPaymentPage,
                    shape = RoundedCornerShape(14.dp),
                    colors = if (isAcceptedWorker) {
                        ButtonDefaults.buttonColors(
                            containerColor = statusColors.successButton,
                            contentColor = statusColors.onSuccessButton
                        )
                    } else {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("open_payment_page_button")
                ) {
                    Icon(
                        imageVector = if (isAcceptedWorker) Icons.Rounded.Verified else Icons.Rounded.Payments,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isAcceptedWorker) {
                            "Confirm ${formatCurrency(agreedTotal)} Received"
                        } else {
                            "Pay ${formatCurrency(agreedTotal)}"
                        },
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                OutlinedButton(
                    onClick = onOpenPaymentPage,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("open_payment_page_button")
                ) {
                    Text(
                        text = when {
                            isConfirmed -> "View Payment Receipt"
                            isWaitingConfirm -> "View Payment Status"
                            else -> "Open Payment Page"
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
