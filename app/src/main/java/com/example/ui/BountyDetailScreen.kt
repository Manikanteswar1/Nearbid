package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.Bid
import com.example.data.BidStatus
import com.example.data.Bounty
import com.example.data.BountyRules
import com.example.data.BountyStatus
import com.example.data.GeoUtils
import com.example.data.Review
import com.example.data.ReviewRole
import com.example.data.formatCurrency
import com.example.ui.theme.NearBidThemeTokens
import com.example.viewmodel.BidSortMode
import com.example.viewmodel.UserLocationState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BountyDetailScreen(
    bounty: Bounty,
    currentUserId: String,
    locationState: UserLocationState,
    incomingBids: List<Bid>,
    myBid: Bid?,
    givenReviews: List<Review>,
    hasRequesterStartedChat: Boolean,
    bidSortMode: BidSortMode,
    isBusy: Boolean,
    onSelectBidSort: (BidSortMode) -> Unit,
    onPlaceBid: (amount: Long, pitch: String, availability: String) -> Unit,
    onReviseBid: (existingBid: Bid, amount: Long, pitch: String, availability: String) -> Unit,
    onWithdrawBid: (bidId: String) -> Unit,
    onAcceptBid: (bid: Bid) -> Unit,
    onRejectBid: (bid: Bid) -> Unit,
    onOpenChatWithUser: (otherUserId: String, otherUserName: String) -> Unit,
    onVerifyStartOtp: (code: String) -> Unit,
    onVerifyFinishOtp: (code: String) -> Unit,
    onOpenPaymentPage: () -> Unit,
    onCompleteBounty: () -> Unit,
    onCancelBounty: () -> Unit,
    onSubmitReview: (workerId: String, rating: Long, comment: String, tags: List<String>) -> Unit,
    onSubmitCreatorReview: (rating: Long, comment: String, tags: List<String>) -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val isRequester = bounty.requesterId == currentUserId
    val isAcceptedWorker = currentUserId in bounty.acceptedBidderIds
    val canCancel = BountyRules.canCancelBounty(bounty)
    val canBidderChat = BountyRules.canBidderChat(
        isAcceptedWorker = isAcceptedWorker,
        myBidStatus = myBid?.statusEnum,
        hasRequesterStartedChat = hasRequesterStartedChat
    )
    val hasTaskCoords = GeoUtils.hasValidCoordinates(bounty.latitude, bounty.longitude)
    val distanceKm = GeoUtils.distanceKm(
        locationState.latitude,
        locationState.longitude,
        bounty.latitude,
        bounty.longitude
    )
    val travelEstimate = GeoUtils.formatTravelEstimate(distanceKm)

    var reviewTargetWorkerId by remember { mutableStateOf<String?>(null) }
    var reviewTargetWorkerName by remember { mutableStateOf("") }
    var showRateCreatorDialog by remember { mutableStateOf(false) }
    var showEditBidForm by remember { mutableStateOf(false) }
    var showCancelConfirmDialog by remember { mutableStateOf(false) }

    val activeIncomingBids = remember(incomingBids) {
        incomingBids.filter { it.statusEnum != BidStatus.WITHDRAWN }
    }
    val effectiveLowestBid = remember(isRequester, incomingBids, myBid, bounty.lowestBidAmount) {
        if (isRequester) {
            com.example.data.LowestBidCalculator.computeTrueLowestFromBids(incomingBids)
        } else if (myBid?.statusEnum == BidStatus.PENDING &&
            myBid.bidAmount > 0L &&
            (bounty.lowestBidAmount == 0L || myBid.bidAmount < bounty.lowestBidAmount)
        ) {
            myBid.bidAmount
        } else {
            bounty.lowestBidAmount
        }
    }
    val maxTrustAmongBids = remember(activeIncomingBids) {
        activeIncomingBids.maxOfOrNull { it.bidderTrustScore } ?: -1.0
    }
    val minPriceAmongBids = remember(activeIncomingBids) {
        activeIncomingBids.minOfOrNull { it.bidAmount } ?: Long.MAX_VALUE
    }
    val reviewedWorkerIds = remember(givenReviews, bounty.id) {
        givenReviews
            .filter { it.bountyId == bounty.id && it.reviewRoleEnum == ReviewRole.WORKER }
            .map { it.workerId }
            .toSet()
    }
    val hasReviewedCreator = remember(givenReviews, bounty.id, bounty.requesterId) {
        givenReviews.any {
            it.bountyId == bounty.id &&
                it.reviewRoleEnum == ReviewRole.CREATOR &&
                it.workerId == bounty.requesterId
        }
    }

    val statusColors = NearBidThemeTokens.statusColors

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Bounty Details") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_button")) {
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
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .imePadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Hero Summary Card
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = bounty.categoryEnum.icon,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = bounty.categoryEnum.displayName,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                                BountyStatusPill(bounty.statusEnum)
                            }

                            Spacer(Modifier.height(12.dp))

                            Text(
                                text = bounty.title,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = bounty.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Spacer(Modifier.height(16.dp))

                            // Price & Slot Metrics Strip
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                MetricBox(
                                    label = "MAX OFFER",
                                    value = formatCurrency(bounty.budgetAmount),
                                    highlight = true,
                                    modifier = Modifier.weight(1f)
                                )
                                MetricBox(
                                    label = "LOWEST BID",
                                    value = if (effectiveLowestBid > 0L) formatCurrency(effectiveLowestBid) else "No bids yet",
                                    highlight = false,
                                    modifier = Modifier.weight(1f)
                                )
                                MetricBox(
                                    label = "SLOTS",
                                    value = "${bounty.slotsFilled} / ${bounty.slotsTotal}",
                                    highlight = false,
                                    modifier = Modifier.weight(0.8f)
                                )
                            }

                            Spacer(Modifier.height(14.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Spacer(Modifier.height(12.dp))

                            // Location, Distance, Directions, Time & Requester info
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.LocationOn,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = bounty.areaName.ifBlank { "Local Area" },
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                            if (hasTaskCoords) {
                                                TextButton(
                                                    onClick = {
                                                        val geoUri = Uri.parse(
                                                            "geo:${bounty.latitude},${bounty.longitude}?q=${bounty.latitude},${bounty.longitude}(${Uri.encode(bounty.title)})"
                                                        )
                                                        try {
                                                            context.startActivity(Intent(Intent.ACTION_VIEW, geoUri))
                                                        } catch (_: Exception) {
                                                        }
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                    modifier = Modifier.testTag("detail_directions_button")
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Directions,
                                                        contentDescription = "Open Directions",
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Directions", style = MaterialTheme.typography.labelMedium)
                                                }
                                            }
                                        }
                                        if (distanceKm != null) {
                                            val fromLabel = locationState.areaName.ifBlank { "your location" }
                                            Text(
                                                text = buildString {
                                                    append(GeoUtils.formatDistance(distanceKm))
                                                    if (travelEstimate != null) append(" • $travelEstimate")
                                                    append(" from $fromLabel")
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        } else if (!locationState.hasGpsFix) {
                                            Text(
                                                text = "Enable GPS or set your area on Near Me to see live distance",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (hasTaskCoords) {
                                            Text(
                                                text = "Task GPS: ${GeoUtils.formatCoordinates(bounty.latitude, bounty.longitude)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.AccessTime,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = bounty.scheduledSlot,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Groups,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Posted by ${bounty.requesterName}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (bounty.requesterReviewCount > 0L && bounty.requesterRatingAvg > 0.0) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.secondaryContainer
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Star,
                                                        contentDescription = "Task Creator Rating",
                                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                    Spacer(Modifier.width(3.dp))
                                                    Text(
                                                        text = "${String.format("%.1f", bounty.requesterRatingAvg)} Creator",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                                    )
                                                }
                                            }
                                        }
                                        TrustScorePill(score = bounty.requesterTrustScore)
                                    }
                                }
                            }
                        }
                    }
                }

                // --- 4-DIGIT OTP HANDSHAKE & SIMPLE PAYMENT CARD (FOR BOOKED TASKS) ---
                if ((isRequester || isAcceptedWorker) && bounty.acceptedBidderIds.isNotEmpty()) {
                    item(key = "otp_handshake") {
                        OtpHandshakeCard(
                            bounty = bounty,
                            isRequester = isRequester,
                            isAcceptedWorker = isAcceptedWorker,
                            isBusy = isBusy,
                            onVerifyStartOtp = onVerifyStartOtp,
                            onVerifyFinishOtp = onVerifyFinishOtp
                        )
                    }
                    item(key = "simple_payment") {
                        SimplePaymentSummaryCard(
                            bounty = bounty,
                            isRequester = isRequester,
                            isAcceptedWorker = isAcceptedWorker,
                            onOpenPaymentPage = onOpenPaymentPage
                        )
                    }
                }

                // --- REQUESTER VIEW: COMPARE BIDS BY TRUST SCORE & PRICE ---
                if (isRequester) {
                    if (bounty.statusEnum == BountyStatus.CANCELLED) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = statusColors.dangerContainer,
                                border = BorderStroke(1.dp, statusColors.danger.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.Cancel,
                                        contentDescription = null,
                                        tint = statusColors.onDangerContainer,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "Request Cancelled",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = statusColors.onDangerContainer,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "This request is closed and removed from the Nearby feed. No new bids can be placed.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = statusColors.onDangerContainer.copy(alpha = 0.88f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Completion / Cancellation Controls (Cancel is hidden once work has started)
                    val canMarkComplete = bounty.statusEnum == BountyStatus.ASSIGNED
                    if (canMarkComplete || canCancel) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (canMarkComplete) {
                                    Button(
                                        onClick = onCompleteBounty,
                                        enabled = !isBusy,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(50.dp)
                                            .testTag("mark_completed_button")
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Mark Completed", fontWeight = FontWeight.Bold)
                                    }
                                }
                                if (canCancel) {
                                    OutlinedButton(
                                        onClick = { showCancelConfirmDialog = true },
                                        enabled = !isBusy,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .height(50.dp)
                                            .testTag("cancel_bounty_button")
                                    ) {
                                        Icon(Icons.Rounded.Cancel, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Cancel")
                                    }
                                }
                            }
                        }
                    }

                    // Completed -> Rate Accepted Workers
                    if (bounty.statusEnum == BountyStatus.COMPLETED) {
                        val acceptedBids = activeIncomingBids.filter { it.statusEnum == BidStatus.ACCEPTED }
                        if (acceptedBids.isNotEmpty()) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = statusColors.successContainer.copy(alpha = 0.72f),
                                    border = BorderStroke(1.dp, statusColors.success.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "Task Completed — Rate Your Helper",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = statusColors.onSuccessContainer,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Your review is shown anonymously and updates their Work Rating.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = statusColors.onSuccessContainer.copy(alpha = 0.88f)
                                        )
                                        acceptedBids.forEach { accepted ->
                                            val alreadyReviewed = reviewedWorkerIds.contains(accepted.bidderId)
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column {
                                                    Text(
                                                        text = accepted.bidderName,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        color = statusColors.onSuccessContainer
                                                    )
                                                    Text(
                                                        text = "Booked at ${formatCurrency(accepted.bidAmount)}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = statusColors.onSuccessContainer.copy(alpha = 0.8f)
                                                    )
                                                }
                                                if (alreadyReviewed) {
                                                    Surface(shape = RoundedCornerShape(10.dp), color = statusColors.successButton) {
                                                        Text(
                                                            text = "Reviewed ✓",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = statusColors.onSuccessButton,
                                                            fontWeight = FontWeight.Bold,
                                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                                        )
                                                    }
                                                } else {
                                                    Button(
                                                        onClick = {
                                                            reviewTargetWorkerId = accepted.bidderId
                                                            reviewTargetWorkerName = accepted.bidderName
                                                        },
                                                        shape = RoundedCornerShape(12.dp),
                                                        modifier = Modifier.testTag("rate_worker_${accepted.bidderId}")
                                                    ) {
                                                        Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text("Rate & Boost Trust")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Incoming Bids Header & Sort Bar
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Incoming Bids (${activeIncomingBids.size})",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Compare Trust Scores alongside lower offers to select the most dependable person.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                BidSortMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = bidSortMode == mode,
                                        onClick = { onSelectBidSort(mode) },
                                        label = { Text(mode.label) },
                                        modifier = Modifier.testTag("bid_sort_${mode.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }

                    if (activeIncomingBids.isEmpty() && bounty.statusEnum == BountyStatus.OPEN) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        Icons.Rounded.Gavel,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = "Waiting for nearby bids",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "Your bounty is live in the Nearby Feed. Interested people will submit lower offers with their Trust Score right here.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else if (activeIncomingBids.isNotEmpty()) {
                        items(activeIncomingBids, key = { it.id }) { bid ->
                            BidComparisonCard(
                                bid = bid,
                                bounty = bounty,
                                isHighestTrust = activeIncomingBids.size > 1 && bid.bidderTrustScore == maxTrustAmongBids,
                                isLowestPrice = activeIncomingBids.size > 1 && bid.bidAmount == minPriceAmongBids,
                                canAccept = bounty.statusEnum == BountyStatus.OPEN && bounty.remainingSlots > 0L,
                                isBusy = isBusy,
                                onAccept = { onAcceptBid(bid) },
                                onReject = { onRejectBid(bid) },
                                onChat = { onOpenChatWithUser(bid.bidderId, bid.bidderName) }
                            )
                        }
                    }
                } else {
                    // --- WORKER / BIDDER VIEW ---
                    item {
                        if (canBidderChat) {
                            OutlinedButton(
                                onClick = { onOpenChatWithUser(bounty.requesterId, bounty.requesterName) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("chat_with_poster_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Quick Chat with ${bounty.requesterName}",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("chat_locked_notice")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = "Chat unlocks once you're selected or ${bounty.requesterName} messages you first.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    // Accepted Worker -> Rate Task Creator once task is completed
                    if (isAcceptedWorker && bounty.statusEnum == BountyStatus.COMPLETED) {
                        item(key = "rate_creator_card") {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = statusColors.successContainer.copy(alpha = 0.72f),
                                border = BorderStroke(1.dp, statusColors.success.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Task Completed — Rate Task Creator",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = statusColors.onSuccessContainer,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Share anonymous feedback on working with ${bounty.requesterName}. This updates their Task Creator Rating separately from Work Rating.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = statusColors.onSuccessContainer.copy(alpha = 0.88f)
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = bounty.requesterName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = statusColors.onSuccessContainer
                                        )
                                        if (hasReviewedCreator) {
                                            Surface(shape = RoundedCornerShape(10.dp), color = statusColors.successButton) {
                                                Text(
                                                    text = "Creator Reviewed ✓",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = statusColors.onSuccessButton,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier
                                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                                        .testTag("creator_reviewed_badge")
                                                )
                                            }
                                        } else {
                                            Button(
                                                onClick = { showRateCreatorDialog = true },
                                                enabled = !isBusy,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.testTag("rate_creator_button")
                                            ) {
                                                Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Rate Task Creator")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        if (myBid != null && !showEditBidForm) {
                            MyBidStatusCard(
                                bid = myBid,
                                bounty = bounty,
                                isBusy = isBusy,
                                onEditClick = { showEditBidForm = true },
                                onWithdrawClick = { onWithdrawBid(myBid.id) }
                            )
                        } else if (bounty.statusEnum == BountyStatus.OPEN) {
                            PlaceOrEditBidCard(
                                bounty = bounty,
                                existingBid = myBid,
                                isBusy = isBusy,
                                onCancelEdit = if (myBid != null) {
                                    { showEditBidForm = false }
                                } else null,
                                onSubmit = { amount, pitch, availability ->
                                    if (myBid != null) {
                                        onReviseBid(myBid, amount, pitch, availability)
                                        showEditBidForm = false
                                    } else {
                                        onPlaceBid(amount, pitch, availability)
                                    }
                                }
                            )
                        } else {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "This bounty is currently ${bounty.statusEnum.label} and no longer accepting new bids.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Review Dialog for Completed Bounty (Requester -> Worker)
    val targetWorker = reviewTargetWorkerId
    if (targetWorker != null) {
        RateWorkerDialog(
            workerName = reviewTargetWorkerName,
            isBusy = isBusy,
            onDismiss = { reviewTargetWorkerId = null },
            onSubmit = { rating, comment, tags ->
                onSubmitReview(targetWorker, rating, comment, tags)
                reviewTargetWorkerId = null
            }
        )
    }

    // Review Dialog for Completed Bounty (Accepted Worker -> Task Creator)
    if (showRateCreatorDialog) {
        RateCreatorDialog(
            creatorName = bounty.requesterName,
            isBusy = isBusy,
            onDismiss = { showRateCreatorDialog = false },
            onSubmit = { rating, comment, tags ->
                onSubmitCreatorReview(rating, comment, tags)
                showRateCreatorDialog = false
            }
        )
    }

    if (showCancelConfirmDialog && canCancel) {
        AlertDialog(
            onDismissRequest = { showCancelConfirmDialog = false },
            title = { Text("Cancel This Request?") },
            text = {
                Text("This will mark \"${bounty.title}\" as Cancelled and remove it from the Nearby feed. This cannot be undone.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCancelConfirmDialog = false
                        onCancelBounty()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = statusColors.dangerButton,
                        contentColor = statusColors.onDangerButton
                    ),
                    modifier = Modifier.testTag("confirm_cancel_bounty_button")
                ) {
                    Text("Yes, Cancel Request")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelConfirmDialog = false }) {
                    Text("Keep Active")
                }
            }
        )
    }
}

@Composable
private fun MetricBox(
    label: String,
    value: String,
    highlight: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (highlight) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun MyBidStatusCard(
    bid: Bid,
    bounty: Bounty,
    isBusy: Boolean,
    onEditClick: () -> Unit,
    onWithdrawClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Your Bid Submitted",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                BidStatusPill(bid.statusEnum)
            }
            Text(
                text = formatCurrency(bid.bidAmount),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (bid.savingsAmount > 0L) {
                Text(
                    text = "You offered ${formatCurrency(bid.savingsAmount)} below max budget",
                    style = MaterialTheme.typography.labelMedium,
                    color = NearBidThemeTokens.statusColors.success
                )
            }
            Text(
                text = bid.pitch,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Availability: ${bid.availabilityNote}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (bid.statusEnum == BidStatus.PENDING && bounty.statusEnum == BountyStatus.OPEN) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onWithdrawClick,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(0.45f)
                            .height(48.dp)
                            .testTag("withdraw_bid_button")
                    ) {
                        Text("Withdraw")
                    }
                    Button(
                        onClick = onEditClick,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(0.55f)
                            .height(48.dp)
                            .testTag("edit_bid_button")
                    ) {
                        Text("Lower / Edit Bid")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaceOrEditBidCard(
    bounty: Bounty,
    existingBid: Bid?,
    isBusy: Boolean,
    onCancelEdit: (() -> Unit)?,
    onSubmit: (amount: Long, pitch: String, availability: String) -> Unit
) {
    val suggestedDefault = remember(bounty.id, existingBid?.bidAmount) {
        existingBid?.bidAmount
            ?: ((bounty.budgetAmount * 90) / 100).coerceAtLeast(1L)
    }
    var amountText by remember(suggestedDefault) { mutableStateOf(suggestedDefault.toString()) }
    var pitch by remember(existingBid?.pitch) { mutableStateOf(existingBid?.pitch ?: "") }
    var availability by remember(existingBid?.availabilityNote) {
        mutableStateOf(existingBid?.availabilityNote ?: "Available on time for this slot")
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val quickOffers = remember(bounty.budgetAmount) {
        listOf(
            bounty.budgetAmount,
            (bounty.budgetAmount - 100L).coerceAtLeast(1L),
            (bounty.budgetAmount - 200L).coerceAtLeast(1L),
            ((bounty.budgetAmount * 80) / 100).coerceAtLeast(1L)
        ).distinct().filter { it in 1L..bounty.budgetAmount }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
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
                Text(
                    text = if (existingBid != null) "Revise Your Bid" else "Place a Competitive Bid",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                if (onCancelEdit != null) {
                    TextButton(onClick = onCancelEdit) { Text("Cancel") }
                }
            }

            Text(
                text = "Offer a competitive price up to ${formatCurrency(bounty.budgetAmount)}. Your Trust Score & completed jobs are automatically shared with ${bounty.requesterName}.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Quick Undercut Chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                quickOffers.forEach { offer ->
                    val savings = bounty.budgetAmount - offer
                    FilterChip(
                        selected = amountText == offer.toString(),
                        onClick = { amountText = offer.toString(); errorMsg = null },
                        label = {
                            Text(
                                if (savings > 0L) "${formatCurrency(offer)} (-₹$savings)"
                                else "${formatCurrency(offer)} (Match)"
                            )
                        }
                    )
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { raw ->
                    amountText = raw.filter { it.isDigit() }.take(7)
                    errorMsg = null
                },
                label = { Text("Your Bid Price (₹)") },
                prefix = { Text("₹ ") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bid_amount_input")
            )

            OutlinedTextField(
                value = pitch,
                onValueChange = { pitch = it.take(300); errorMsg = null },
                label = { Text("Why should they pick you?") },
                placeholder = { Text("e.g. Served 20+ events, punctual, bring own tools/vehicle") },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bid_pitch_input")
            )

            OutlinedTextField(
                value = availability,
                onValueChange = { availability = it.take(100); errorMsg = null },
                label = { Text("Arrival / Slot Availability") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bid_availability_input")
            )

            if (errorMsg != null) {
                Text(
                    text = errorMsg ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    val amount = amountText.toLongOrNull() ?: 0L
                    when {
                        amount !in 1L..bounty.budgetAmount ->
                            errorMsg = "Bid must be between ₹1 and ${formatCurrency(bounty.budgetAmount)}."
                        pitch.trim().length < 3 ->
                            errorMsg = "Please write a short pitch (at least 3 characters)."
                        availability.trim().length < 2 ->
                            errorMsg = "Please mention your availability."
                        else -> {
                            errorMsg = null
                            onSubmit(amount, pitch.trim(), availability.trim())
                        }
                    }
                },
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("submit_bid_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Rounded.Gavel, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (existingBid != null) "Update My Bid" else "Submit Competitive Bid",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RateWorkerDialog(
    workerName: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (rating: Long, comment: String, tags: List<String>) -> Unit
) {
    var rating by remember { mutableLongStateOf(5L) }
    var comment by remember { mutableStateOf("") }
    var selectedTags by remember { mutableStateOf(setOf("Punctual", "Reliable")) }
    val allTags = listOf("Punctual", "Reliable", "Skilled", "Polite", "Great Value")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rate Work by $workerName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Reviews are shown anonymously without reviewer details and update $workerName's Work Rating.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    for (star in 1L..5L) {
                        IconButton(onClick = { rating = star }) {
                            Icon(
                                imageVector = if (star <= rating) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = "$star stars",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    allTags.forEach { tag ->
                        val active = selectedTags.contains(tag)
                        FilterChip(
                            selected = active,
                            onClick = {
                                selectedTags = if (active) selectedTags - tag else selectedTags + tag
                            },
                            label = { Text(tag, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it.take(400) },
                    label = { Text("Feedback (optional)") },
                    placeholder = { Text("e.g. Arrived early and finished neatly!") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(rating, comment.trim(), selectedTags.toList()) },
                enabled = !isBusy,
                modifier = Modifier.testTag("confirm_review_button")
            ) {
                Text("Submit Review")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RateCreatorDialog(
    creatorName: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (rating: Long, comment: String, tags: List<String>) -> Unit
) {
    var rating by remember { mutableLongStateOf(5L) }
    var comment by remember { mutableStateOf("") }
    var selectedTags by remember { mutableStateOf(setOf("Clear Instructions", "Prompt Payment")) }
    val allTags = listOf("Clear Instructions", "Prompt Payment", "Respectful", "Fair Budget", "Good Communication")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rate Task Creator") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "How was working for $creatorName? Reviews are shown anonymously without reviewer details and update their Task Creator Rating.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    for (star in 1L..5L) {
                        IconButton(onClick = { rating = star }) {
                            Icon(
                                imageVector = if (star <= rating) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = "$star stars",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    allTags.forEach { tag ->
                        val active = selectedTags.contains(tag)
                        FilterChip(
                            selected = active,
                            onClick = {
                                selectedTags = if (active) selectedTags - tag else selectedTags + tag
                            },
                            label = { Text(tag, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it.take(400) },
                    label = { Text("Feedback (optional)") },
                    placeholder = { Text("e.g. Clear task details and smooth payment!") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(rating, comment.trim(), selectedTags.toList()) },
                enabled = !isBusy,
                modifier = Modifier.testTag("confirm_creator_review_button")
            ) {
                Text("Submit Review")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
