package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Bid
import com.example.data.BidStatus
import com.example.data.Bounty
import com.example.data.BountyStatus
import com.example.data.GeoUtils
import com.example.data.formatCurrency
import com.example.ui.theme.NearBidThemeTokens
import com.example.viewmodel.UiState
import com.example.viewmodel.UserLocationState
import com.google.firebase.Timestamp

@Composable
fun ActivityScreen(
    myPostedBountiesState: UiState<List<Bounty>>,
    myAssignedBountiesState: UiState<List<Bounty>>,
    myBidsState: UiState<List<Bid>>,
    incomingBids: List<Bid>,
    locationState: UserLocationState,
    onOpenBounty: (Bounty) -> Unit,
    onOpenBountyById: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var postStatusFilter by rememberSaveable { mutableStateOf<String?>(null) }
    val pendingCountByBounty = remember(incomingBids) {
        incomingBids
            .filter { it.statusEnum == BidStatus.PENDING }
            .groupingBy { it.bountyId }
            .eachCount()
    }
    val tabOptions = remember {
        listOf(
            SlidingSwitchOption("My Posts", Icons.Rounded.Assignment, "activity_tab_posts"),
            SlidingSwitchOption("My Bids & Jobs", Icons.Rounded.Gavel, "activity_tab_bids")
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(14.dp))
            Text(
                text = "My Activity",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Track requests you raised and bids you placed",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(14.dp))

            ModernSlidingSwitch(
                options = tabOptions,
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it }
            )

            Spacer(Modifier.height(12.dp))

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    val dir = if (targetState >= initialState) 1 else -1
                    (slideInHorizontally(
                        initialOffsetX = { dir * (it / 6) },
                        animationSpec = tween(250, easing = FastOutSlowInEasing)
                    ) + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(
                            targetOffsetX = { -dir * (it / 8) },
                            animationSpec = tween(190)
                        ) + fadeOut(tween(170)))
                },
                label = "activityTabTransition",
                modifier = Modifier.weight(1f)
            ) { tab ->
                if (tab == 0) {
                    when (myPostedBountiesState) {
                        is UiState.Loading -> ActivityShimmerList()
                        is UiState.Error -> ErrorBanner(myPostedBountiesState.message)
                        is UiState.Success -> {
                            val allPosts = remember(myPostedBountiesState.data) {
                                myPostedBountiesState.data.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                            }
                            val filteredPosts = remember(allPosts, postStatusFilter) {
                                if (postStatusFilter == null) allPosts
                                else allPosts.filter { it.status == postStatusFilter }
                            }
                            if (allPosts.isEmpty()) {
                                AnimatedEntrance {
                                    EmptyActivityPlaceholder(
                                        icon = Icons.Rounded.Assignment,
                                        title = "No bounty requests raised yet",
                                        subtitle = "Tap the + Post Work button anytime you need catering servers, house cleaning, food pickup, rides, or repairs."
                                    )
                                }
                            } else {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    // Status filter row showing live counts
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        item {
                                            FilterChip(
                                                selected = postStatusFilter == null,
                                                onClick = { postStatusFilter = null },
                                                label = { Text("All (${allPosts.size})") },
                                                shape = CircleShape,
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                                ),
                                                modifier = Modifier.testTag("posts_filter_all")
                                            )
                                        }
                                        items(BountyStatus.entries) { status ->
                                            val count = allPosts.count { it.statusEnum == status }
                                            val shortTitle = when (status) {
                                                BountyStatus.OPEN -> "Open"
                                                BountyStatus.ASSIGNED -> "Booked"
                                                BountyStatus.COMPLETED -> "Done"
                                                BountyStatus.CANCELLED -> "Cancelled"
                                            }
                                            FilterChip(
                                                selected = postStatusFilter == status.name,
                                                onClick = {
                                                    postStatusFilter = if (postStatusFilter == status.name) null else status.name
                                                },
                                                label = { Text("$shortTitle ($count)") },
                                                shape = CircleShape,
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                                ),
                                                modifier = Modifier.testTag("posts_filter_${status.name.lowercase()}")
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))

                                    if (filteredPosts.isEmpty()) {
                                        AnimatedEntrance {
                                            EmptyActivityPlaceholder(
                                                icon = Icons.Rounded.Assignment,
                                                title = "No requests in this status",
                                                subtitle = "Tap \"All\" above to see all your posted requests."
                                            )
                                        }
                                    } else {
                                        LazyColumn(
                                            contentPadding = PaddingValues(bottom = 96.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            items(filteredPosts, key = { it.id }) { bounty ->
                                                val pendingCount = if (bounty.statusEnum == BountyStatus.OPEN) {
                                                    pendingCountByBounty[bounty.id] ?: 0
                                                } else 0
                                                Column(modifier = Modifier.animateItem()) {
                                                    BountyCard(
                                                        bounty = bounty,
                                                        distanceKm = GeoUtils.distanceKm(
                                                            locationState.latitude,
                                                            locationState.longitude,
                                                            bounty.latitude,
                                                            bounty.longitude
                                                        ),
                                                        isOwnPost = true,
                                                        myBid = null,
                                                        onClick = { onOpenBounty(bounty) }
                                                    )
                                                    if (pendingCount > 0) {
                                                        Surface(
                                                            shape = RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp),
                                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .padding(horizontal = 12.dp)
                                                        ) {
                                                            Text(
                                                                text = "$pendingCount pending bid${if (pendingCount == 1) "" else "s"} waiting for your review — tap to compare Trust Scores",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                                fontWeight = FontWeight.Bold,
                                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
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
                } else {
                    val bids = (myBidsState as? UiState.Success)?.data.orEmpty()
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    val assigned = (myAssignedBountiesState as? UiState.Success)?.data.orEmpty()
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }

                    if (myBidsState is UiState.Loading && myAssignedBountiesState is UiState.Loading) {
                        ActivityShimmerList()
                    } else if (bids.isEmpty() && assigned.isEmpty()) {
                        AnimatedEntrance {
                            EmptyActivityPlaceholder(
                                icon = Icons.Rounded.Gavel,
                                title = "You haven't placed any bids yet",
                                subtitle = "Browse Nearby Bounties, offer a competitive lower price, and earn verified Trust Score points!"
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (assigned.isNotEmpty()) {
                                item(key = "header_booked_slots") {
                                    Text(
                                        text = "Booked Slots (${assigned.size})",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                items(assigned, key = { "assigned_${it.id}" }) { bounty ->
                                    Box(modifier = Modifier.animateItem()) {
                                        BountyCard(
                                            bounty = bounty,
                                            distanceKm = GeoUtils.distanceKm(
                                                locationState.latitude,
                                                locationState.longitude,
                                                bounty.latitude,
                                                bounty.longitude
                                            ),
                                            isOwnPost = false,
                                            myBid = bids.firstOrNull { it.bountyId == bounty.id },
                                            onClick = { onOpenBounty(bounty) }
                                        )
                                    }
                                }
                            }

                            if (bids.isNotEmpty()) {
                                item(key = "header_all_bids") {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "All Bids Placed (${bids.size})",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                                items(bids, key = { "bid_${it.id}" }) { bid ->
                                    Box(modifier = Modifier.animateItem()) {
                                        MyBidSummaryRow(
                                            bid = bid,
                                            onClick = { onOpenBountyById(bid.bountyId) }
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
private fun MyBidSummaryRow(
    bid: Bid,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .bounceClick(scaleDown = 0.978f, onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = bid.categoryEnum.icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = bid.bountyTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                BidStatusPill(bid.statusEnum)
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Your bid: ${formatCurrency(bid.bidAmount)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                if (bid.savingsAmount > 0L) {
                    Text(
                        text = "${formatCurrency(bid.savingsAmount)} under ${formatCurrency(bid.bountyBudget)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = NearBidThemeTokens.statusColors.success
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = bid.pitch,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ActivityShimmerList() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(3) {
            BountyCardSkeleton()
        }
    }
}

@Composable
private fun ErrorBanner(message: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(14.dp)
        )
    }
}

@Composable
private fun EmptyActivityPlaceholder(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
    ) {
        Column(
            modifier = Modifier.padding(26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
