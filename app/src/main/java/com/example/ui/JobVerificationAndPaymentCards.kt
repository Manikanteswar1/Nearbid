package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Bounty
import com.example.data.PaymentMethod
import com.example.data.PaymentStatus
import com.example.data.WorkPhase
import com.example.data.formatCurrency
import com.example.ui.theme.TrustHighBg
import com.example.ui.theme.TrustHighGreen
import com.example.ui.theme.TrustMidAmber
import com.example.ui.theme.TrustMidBg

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
                // WORKER VIEW: Enter 4-digit Start OTP, then Finish OTP
                when {
                    bounty.finishOtpVerified || phase == WorkPhase.FINISHED -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = TrustHighBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.Verified,
                                    contentDescription = null,
                                    tint = TrustHighGreen,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Start & Finish OTP Verified!",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TrustHighGreen,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Attendance and completion are recorded. Check payment status below.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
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
                            color = TrustHighBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = TrustHighGreen, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Start Code Verified • Work is In Progress",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TrustHighGreen,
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
                            colors = ButtonDefaults.buttonColors(containerColor = TrustHighGreen),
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
    val bg = when {
        completed -> TrustHighBg
        active -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    }
    val fg = when {
        completed -> TrustHighGreen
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
    val bg = when {
        verified -> TrustHighBg.copy(alpha = 0.7f)
        locked -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        else -> TrustMidBg.copy(alpha = 0.65f)
    }
    val accent = when {
        verified -> TrustHighGreen
        locked -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> TrustMidAmber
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
                    Surface(shape = CircleShape, color = TrustHighGreen) {
                        Text(
                            text = "VERIFIED ✓",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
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
 * Milestone & Escrow Payment Tracking Card.
 * Tracks agreed deal amount, payment method (UPI/Cash/Bank), Escrow Lock, Advance Milestone,
 * Full Payment Release (with UPI/Receipt Ref), and Worker Receipt Confirmation.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MilestoneEscrowCard(
    bounty: Bounty,
    isRequester: Boolean,
    isAcceptedWorker: Boolean,
    isBusy: Boolean,
    onUpdateMilestone: (
        method: PaymentMethod,
        nextStatus: PaymentStatus,
        advanceAmount: Long,
        reference: String
    ) -> Unit,
    onConfirmReceipt: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!isRequester && !isAcceptedWorker) return
    if (bounty.acceptedBidderIds.isEmpty()) return

    val context = LocalContext.current
    val agreedTotal = bounty.effectiveAgreedAmount
    val currentStatus = bounty.paymentStatusEnum

    var selectedMethod by remember(bounty.paymentMethod) { mutableStateOf(bounty.paymentMethodEnum) }
    val defaultAdvance = remember(agreedTotal, bounty.advanceAmount) {
        if (bounty.advanceAmount > 0L) bounty.advanceAmount.toString()
        else ((agreedTotal * 30L) / 100L).coerceAtLeast(0L).toString()
    }
    var advanceText by remember(defaultAdvance) { mutableStateOf(defaultAdvance) }
    var refText by remember(bounty.paymentReference) { mutableStateOf(bounty.paymentReference) }

    val remainingAfterAdvance = (agreedTotal - bounty.advanceAmount).coerceAtLeast(0L)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.5.dp,
            color = if (currentStatus == PaymentStatus.CONFIRMED) TrustHighGreen else MaterialTheme.colorScheme.outlineVariant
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
                            .background(TrustHighBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = TrustHighGreen,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Milestone & Escrow Tracker",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = currentStatus.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (currentStatus.stepIndex >= 1) TrustHighGreen else TrustMidAmber,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "AGREED DEAL",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatCurrency(agreedTotal),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            // 4-Step Visual Progress Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val milestones = listOf(
                    "Escrow" to 1,
                    "Advance" to 2,
                    "Released" to 3,
                    "Confirmed" to 4
                )
                milestones.forEach { (label, stepIdx) ->
                    val reached = currentStatus.stepIndex >= stepIdx
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (reached) TrustHighGreen
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (reached) FontWeight.Bold else FontWeight.Normal,
                            color = if (reached) TrustHighGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }

            // Summary Strip (Method, Advance, Remaining, Reference)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Payment Mode", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(bounty.paymentMethodEnum.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    if (bounty.advanceAmount > 0L) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Start Milestone Advance", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${formatCurrency(bounty.advanceAmount)} (Bal: ${formatCurrency(remainingAfterAdvance)})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    if (bounty.paymentReference.isNotBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Receipt / Ref ID", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = bounty.paymentReference,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Confirmed Digital Receipt Banner (Both Requester & Worker)
            if (currentStatus == PaymentStatus.CONFIRMED) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = TrustHighBg,
                    border = BorderStroke(1.dp, TrustHighGreen.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.ReceiptLong,
                            contentDescription = null,
                            tint = TrustHighGreen,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Verified Digital Receipt ✓",
                                style = MaterialTheme.typography.titleSmall,
                                color = TrustHighGreen,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${formatCurrency(agreedTotal)} paid via ${bounty.paymentMethodEnum.shortLabel} and confirmed by helper.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            } else if (isRequester) {
                // REQUESTER CONTROLS
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = "Choose Payment Mode",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PaymentMethod.entries.forEach { method ->
                        val icon = when (method) {
                            PaymentMethod.UPI -> Icons.Rounded.Payments
                            PaymentMethod.CASH -> Icons.Rounded.AccountBalanceWallet
                            PaymentMethod.BANK_TRANSFER -> Icons.Rounded.AccountBalance
                        }
                        FilterChip(
                            selected = selectedMethod == method,
                            onClick = { selectedMethod = method },
                            leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(method.shortLabel) },
                            modifier = Modifier.testTag("pay_method_${method.name.lowercase()}")
                        )
                    }
                }

                if (currentStatus == PaymentStatus.UNFUNDED) {
                    OutlinedTextField(
                        value = advanceText,
                        onValueChange = { advanceText = it.filter { ch -> ch.isDigit() }.take(7) },
                        label = { Text("Optional Start Milestone Advance (₹)") },
                        prefix = { Text("₹ ") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            val adv = (advanceText.toLongOrNull() ?: 0L).coerceIn(0L, agreedTotal)
                            onUpdateMilestone(
                                selectedMethod,
                                PaymentStatus.ESCROW_HELD,
                                adv,
                                "ESCROW-${bounty.id.take(6).uppercase()}"
                            )
                        },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("lock_escrow_button")
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Lock ${formatCurrency(agreedTotal)} Escrow Commitment", fontWeight = FontWeight.Bold)
                    }
                } else {
                    OutlinedTextField(
                        value = refText,
                        onValueChange = { refText = it.take(80) },
                        label = { Text("UPI Ref ID / Cash Receipt Note (optional)") },
                        placeholder = { Text("e.g. UPI-438912 or Cash handed over") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("payment_ref_input")
                    )

                    // Optional 1-tap UPI app launcher when paying via UPI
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
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open UPI App to Pay ${formatCurrency(agreedTotal)}")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (currentStatus == PaymentStatus.ESCROW_HELD && bounty.advanceAmount > 0L) {
                            OutlinedButton(
                                onClick = {
                                    onUpdateMilestone(
                                        selectedMethod,
                                        PaymentStatus.ADVANCE_PAID,
                                        bounty.advanceAmount,
                                        refText.ifBlank { "ADV-${selectedMethod.shortLabel}" }
                                    )
                                },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("pay_advance_button")
                            ) {
                                Text("Pay Advance", fontWeight = FontWeight.SemiBold)
                            }
                        }

                        if (currentStatus != PaymentStatus.RELEASED) {
                            Button(
                                onClick = {
                                    onUpdateMilestone(
                                        selectedMethod,
                                        PaymentStatus.RELEASED,
                                        bounty.advanceAmount,
                                        refText.ifBlank { "PAID-${selectedMethod.shortLabel}" }
                                    )
                                },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = TrustHighGreen),
                                modifier = Modifier
                                    .weight(1.2f)
                                    .height(48.dp)
                                    .testTag("release_payment_button")
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Release Full Payment", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (currentStatus == PaymentStatus.RELEASED) {
                        Text(
                            text = "Payment released! Waiting for your helper to confirm receipt.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TrustHighGreen,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else if (isAcceptedWorker) {
                // WORKER CONTROLS
                when (currentStatus) {
                    PaymentStatus.UNFUNDED -> {
                        Text(
                            text = "Waiting for ${bounty.requesterName} to lock the ${formatCurrency(agreedTotal)} escrow commitment.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    PaymentStatus.ESCROW_HELD -> {
                        Text(
                            text = "${bounty.requesterName} locked ${formatCurrency(agreedTotal)} via ${bounty.paymentMethodEnum.shortLabel}. Complete the work using the 4-digit OTP codes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TrustHighGreen
                        )
                    }
                    PaymentStatus.ADVANCE_PAID -> {
                        Text(
                            text = "Advance milestone of ${formatCurrency(bounty.advanceAmount)} recorded! Remaining balance: ${formatCurrency(remainingAfterAdvance)}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TrustHighGreen,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    PaymentStatus.RELEASED -> {
                        Text(
                            text = "${bounty.requesterName} released full payment of ${formatCurrency(agreedTotal)} via ${bounty.paymentMethodEnum.shortLabel}. Tap below once you receive the money.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Button(
                            onClick = onConfirmReceipt,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = TrustHighGreen),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("confirm_payment_received_button")
                        ) {
                            Icon(Icons.Rounded.Verified, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Confirm ${formatCurrency(agreedTotal)} Received", fontWeight = FontWeight.Bold)
                        }
                    }
                    PaymentStatus.CONFIRMED -> Unit
                }
            }
        }
    }
}
