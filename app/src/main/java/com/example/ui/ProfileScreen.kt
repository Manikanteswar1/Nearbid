package com.example.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.PublicProfile
import com.example.data.Review
import com.example.data.ReviewRole
import com.example.data.ServiceCategory
import com.example.data.TrustScoreCalculator
import com.example.ui.theme.CyanAuroraGlow
import com.example.ui.theme.DarkTrustHighGreen
import com.example.ui.theme.NearBidThemeTokens
import com.example.viewmodel.UiState
import kotlin.math.roundToInt

private enum class ReviewFilterTab(val label: String) {
    ALL("All"),
    WORKER("Work Reviews"),
    CREATOR("Creator Reviews")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    profileState: UiState<PublicProfile?>,
    reviewsState: UiState<List<Review>>,
    fallbackName: String,
    fallbackEmail: String?,
    isBusy: Boolean,
    updateAvailableVersion: String? = null,
    onCheckForUpdates: () -> Unit = {},
    onUpdateProfile: (name: String, bio: String, skills: List<String>, area: String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val profile = (profileState as? UiState.Success)?.data
    val reviews = (reviewsState as? UiState.Success)?.data.orEmpty()
    var showEditDialog by remember { mutableStateOf(false) }
    var selectedReviewFilter by remember { mutableStateOf(ReviewFilterTab.ALL) }

    val displayName = profile?.displayName?.ifBlank { null } ?: fallbackName.ifBlank { "Community Member" }
    val trustScore = profile?.trustScore ?: 75.0
    val creatorTrustScore = profile?.creatorTrustScore ?: 75.0
    val completedJobs = profile?.completedJobs ?: 0L
    val postedJobs = profile?.postedJobs ?: 0L
    val workAvgRating = profile?.workerAverageRating ?: 0.0
    val workReviewCount = profile?.reviewCount ?: 0L
    val creatorAvgRating = profile?.creatorAverageRating ?: 0.0
    val creatorReviewCount = profile?.creatorReviewCount ?: 0L
    val skills = profile?.skills.orEmpty()

    val workReviewsCount = remember(reviews) { reviews.count { it.reviewRoleEnum == ReviewRole.WORKER } }
    val creatorReviewsCount = remember(reviews) { reviews.count { it.reviewRoleEnum == ReviewRole.CREATOR } }
    val filteredReviews = remember(reviews, selectedReviewFilter) {
        when (selectedReviewFilter) {
            ReviewFilterTab.ALL -> reviews
            ReviewFilterTab.WORKER -> reviews.filter { it.reviewRoleEnum == ReviewRole.WORKER }
            ReviewFilterTab.CREATOR -> reviews.filter { it.reviewRoleEnum == ReviewRole.CREATOR }
        }
    }

    // Smooth animated Trust Score progress & counter on first appear
    var animateMeter by remember { mutableStateOf(false) }
    LaunchedEffect(trustScore) { animateMeter = true }
    val animatedProgress by animateFloatAsState(
        targetValue = if (animateMeter) (trustScore.toFloat() / 100f).coerceIn(0f, 1f) else 0f,
        animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
        label = "trustMeterProgress"
    )
    val animatedScoreInt by animateIntAsState(
        targetValue = if (animateMeter) trustScore.roundToInt() else 0,
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "trustScoreCounter"
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Animated Aurora Mesh Trust Score Hero Card
            item(key = "profile_hero") {
                AnimatedEntrance {
                    AnimatedAuroraHero(
                        shape = RoundedCornerShape(26.dp),
                        shadowElevation = 8.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = displayName,
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    if (!fallbackEmail.isNullOrBlank()) {
                                        Text(
                                            text = fallbackEmail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.8f)
                                        )
                                    }
                                    if (!profile?.cityArea.isNullOrBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Rounded.LocationOn,
                                                contentDescription = null,
                                                tint = CyanAuroraGlow,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = profile?.cityArea ?: "",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Rounded.VerifiedUser,
                                            contentDescription = "Verified account",
                                            tint = DarkTrustHighGreen,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "Verified",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                }
                            }

                            // Frosted Glass Trust Score Meter
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = Color.White.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Bottom
                                    ) {
                                        Column {
                                            Text(
                                                text = "COMMUNITY TRUST SCORE",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White.copy(alpha = 0.78f)
                                            )
                                            Text(
                                                text = TrustScoreCalculator.tierLabel(trustScore),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                        Text(
                                            text = "$animatedScoreInt / 100",
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { animatedProgress },
                                        color = MaterialTheme.colorScheme.secondary,
                                        trackColor = Color.White.copy(alpha = 0.22f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(9.dp)
                                            .clip(CircleShape)
                                    )
                                }
                            }

                            // Frosted Stats Row — Separate Work Rating vs Task Creator Rating
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StatPill(
                                    "Work Rating",
                                    if (workAvgRating > 0.0) String.format("%.1f ★", workAvgRating) else "New",
                                    Modifier.weight(1f)
                                )
                                StatPill(
                                    "Creator Rating",
                                    if (creatorAvgRating > 0.0) String.format("%.1f ★", creatorAvgRating) else "New",
                                    Modifier.weight(1f)
                                )
                                StatPill("Jobs Done", completedJobs.toString(), Modifier.weight(0.9f))
                            }
                        }
                    }
                }
            }

            // Separate Work Rating & Task Creator Rating Breakdown Cards
            item(key = "ratings_breakdown") {
                AnimatedEntrance(delayMillis = 45) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("separate_ratings_section"),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        RatingRoleCard(
                            title = "Work Rating",
                            subtitle = "As a helper",
                            averageRating = workAvgRating,
                            reviewCount = workReviewCount,
                            statLine = "$completedJobs completed • Trust ${trustScore.roundToInt()}",
                            accentContainer = MaterialTheme.colorScheme.primaryContainer,
                            accentOnContainer = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("work_rating_card")
                        )
                        RatingRoleCard(
                            title = "Creator Rating",
                            subtitle = "As a task poster",
                            averageRating = creatorAvgRating,
                            reviewCount = creatorReviewCount,
                            statLine = "$postedJobs posted • Trust ${creatorTrustScore.roundToInt()}",
                            accentContainer = MaterialTheme.colorScheme.secondaryContainer,
                            accentOnContainer = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("creator_rating_card")
                        )
                    }
                }
            }

            // Bio & Service Skills Card
            item(key = "profile_skills") {
                AnimatedEntrance(delayMillis = 70) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "About & Service Skills",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                TextButton(
                                    onClick = { showEditDialog = true },
                                    modifier = Modifier.testTag("edit_profile_button")
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Edit", fontWeight = FontWeight.Bold)
                                }
                            }
                            Text(
                                text = profile?.bio?.ifBlank { null }
                                    ?: "Add your experience so requesters trust your bids even more.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (skills.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    skills.forEach { skill ->
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Text(
                                                text = skill,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Received Reviews Header & Role Filter Chips (Reviewer details are always hidden)
            item(key = "reviews_header") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Reviews (${reviews.size})",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedReviewFilter == ReviewFilterTab.ALL,
                            onClick = { selectedReviewFilter = ReviewFilterTab.ALL },
                            label = { Text("All (${reviews.size})") },
                            modifier = Modifier.testTag("reviews_filter_all")
                        )
                        FilterChip(
                            selected = selectedReviewFilter == ReviewFilterTab.WORKER,
                            onClick = { selectedReviewFilter = ReviewFilterTab.WORKER },
                            label = { Text("Work ($workReviewsCount)") },
                            modifier = Modifier.testTag("reviews_filter_worker")
                        )
                        FilterChip(
                            selected = selectedReviewFilter == ReviewFilterTab.CREATOR,
                            onClick = { selectedReviewFilter = ReviewFilterTab.CREATOR },
                            label = { Text("Task Creator ($creatorReviewsCount)") },
                            modifier = Modifier.testTag("reviews_filter_creator")
                        )
                    }
                }
            }

            if (filteredReviews.isEmpty()) {
                item(key = "reviews_empty") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = when (selectedReviewFilter) {
                                ReviewFilterTab.ALL -> "Complete tasks or post tasks to receive anonymous verified ratings for both your Work Rating and Task Creator Rating."
                                ReviewFilterTab.WORKER -> "No Work Reviews yet. Complete a booked task to earn anonymous work feedback."
                                ReviewFilterTab.CREATOR -> "No Task Creator Reviews yet. When a helper completes your task, they can rate their experience."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(filteredReviews, key = { it.id }) { review ->
                    val isCreatorReview = review.reviewRoleEnum == ReviewRole.CREATOR
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shadowElevation = 1.dp,
                        modifier = Modifier
                            .animateItem()
                            .fillMaxWidth()
                            .testTag("review_card_${review.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Show ONLY role badge + star rating (NO reviewer name or reviewer details)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isCreatorReview) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    }
                                ) {
                                    Text(
                                        text = review.reviewRoleEnum.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isCreatorReview) {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        },
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.Star,
                                        contentDescription = "Rating ${review.rating} out of 5",
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = "${review.rating}.0",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            Text(
                                text = review.bountyTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (review.comment.isNotBlank()) {
                                Text(
                                    text = review.comment,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (review.tags.isNotEmpty()) {
                                val statusColors = NearBidThemeTokens.statusColors
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    review.tags.forEach { tag ->
                                        Surface(shape = CircleShape, color = statusColors.successContainer) {
                                            Text(
                                                text = tag,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = statusColors.onSuccessContainer,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // App Version & Check for Updates Card
            item(key = "app_updates") {
                val statusColors = NearBidThemeTokens.statusColors
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (updateAvailableVersion != null) {
                                    statusColors.successContainer
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.SystemUpdate,
                                        contentDescription = "App updates",
                                        tint = if (updateAvailableVersion != null) {
                                            statusColors.onSuccessContainer
                                        } else {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "NearBid v${BuildConfig.VERSION_NAME}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (updateAvailableVersion != null) {
                                        "New version $updateAvailableVersion available"
                                    } else {
                                        "Build ${BuildConfig.VERSION_CODE} • Check for app updates"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (updateAvailableVersion != null) {
                                        statusColors.success
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        TextButton(
                            onClick = onCheckForUpdates,
                            modifier = Modifier.testTag("check_updates_button")
                        ) {
                            Text(
                                text = if (updateAvailableVersion != null) "Update" else "Check",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Sign Out Action
            item(key = "sign_out") {
                OutlinedButton(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Sign Out", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showEditDialog) {
        EditProfileDialog(
            initialName = displayName,
            initialBio = profile?.bio ?: "",
            initialArea = profile?.cityArea ?: "",
            initialSkills = skills,
            isBusy = isBusy,
            onDismiss = { showEditDialog = false },
            onSave = { name, bio, updatedSkills, area ->
                onUpdateProfile(name, bio, updatedSkills, area)
                showEditDialog = false
            }
        )
    }
}

@Composable
private fun StatPill(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.13f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 9.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.8f)
            )
        }
    }
}

@Composable
private fun RatingRoleCard(
    title: String,
    subtitle: String,
    averageRating: Double,
    reviewCount: Long,
    statLine: String,
    accentContainer: Color,
    accentOnContainer: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 2.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = accentContainer
            ) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = accentOnContainer,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (averageRating > 0.0) String.format("%.1f", averageRating) else "New",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "($reviewCount)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = statLine,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

internal data class SkillUpdateResult(
    val skills: List<String>,
    val error: String? = null
)

internal object ProfileSkillHelper {
    const val MAX_SKILLS = 8
    const val MAX_SKILL_LENGTH = 32

    val presetSkills: List<String> = ServiceCategory.entries
        .filter { it != ServiceCategory.CUSTOM }
        .map { it.shortLabel }

    fun sanitizeInitialSkills(skills: List<String>): List<String> {
        val seen = mutableSetOf<String>()
        val result = mutableListOf<String>()
        for (raw in skills) {
            val cleaned = raw.trim().take(MAX_SKILL_LENGTH)
            if (cleaned.isEmpty()) continue
            if (cleaned.equals(ServiceCategory.CUSTOM.shortLabel, ignoreCase = true)) continue
            val key = cleaned.lowercase()
            if (seen.add(key)) {
                result.add(cleaned)
                if (result.size >= MAX_SKILLS) break
            }
        }
        return result
    }

    fun isPresetSkill(skill: String): Boolean =
        presetSkills.any { it.equals(skill.trim(), ignoreCase = true) }

    fun togglePresetSkill(current: List<String>, skill: String): SkillUpdateResult {
        val existingIdx = current.indexOfFirst { it.equals(skill, ignoreCase = true) }
        if (existingIdx >= 0) {
            return SkillUpdateResult(current.filterIndexed { idx, _ -> idx != existingIdx })
        }
        if (current.size >= MAX_SKILLS) {
            return SkillUpdateResult(current, "Maximum $MAX_SKILLS skills allowed")
        }
        return SkillUpdateResult(current + skill)
    }

    fun addCustomSkill(current: List<String>, rawInput: String): SkillUpdateResult {
        val cleaned = rawInput.trim().replace(Regex("\\s+"), " ").take(MAX_SKILL_LENGTH)
        if (cleaned.isEmpty()) {
            return SkillUpdateResult(current, "Type a skill name (e.g. Plumbing, Mehendi)")
        }
        if (cleaned.equals(ServiceCategory.CUSTOM.shortLabel, ignoreCase = true)) {
            return SkillUpdateResult(current, "Enter your specific skill instead of 'Custom'")
        }
        if (current.any { it.equals(cleaned, ignoreCase = true) }) {
            return SkillUpdateResult(current, "'$cleaned' is already added")
        }
        if (current.size >= MAX_SKILLS) {
            return SkillUpdateResult(current, "Maximum $MAX_SKILLS skills allowed")
        }
        return SkillUpdateResult(current + cleaned)
    }

    fun removeSkill(current: List<String>, skill: String): List<String> =
        current.filterNot { it.equals(skill, ignoreCase = true) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditProfileDialog(
    initialName: String,
    initialBio: String,
    initialArea: String,
    initialSkills: List<String>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, bio: String, skills: List<String>, area: String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var bio by remember { mutableStateOf(initialBio) }
    var area by remember { mutableStateOf(initialArea) }
    var selectedSkills by remember { mutableStateOf(ProfileSkillHelper.sanitizeInitialSkills(initialSkills)) }
    var showCustomSkillInput by remember { mutableStateOf(false) }
    var customSkillDraft by remember { mutableStateOf("") }
    var skillError by remember { mutableStateOf<String?>(null) }

    val customSkillFocusRequester = remember { FocusRequester() }
    val presetSkills = remember { ProfileSkillHelper.presetSkills }
    val customSkills = remember(selectedSkills) {
        selectedSkills.filterNot { ProfileSkillHelper.isPresetSkill(it) }
    }

    LaunchedEffect(showCustomSkillInput) {
        if (showCustomSkillInput) {
            runCatching { customSkillFocusRequester.requestFocus() }
        }
    }

    val submitCustomSkill: () -> Unit = {
        val result = ProfileSkillHelper.addCustomSkill(selectedSkills, customSkillDraft)
        selectedSkills = result.skills
        skillError = result.error
        if (result.error == null) {
            customSkillDraft = ""
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Public Profile") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text("Display Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = area,
                    onValueChange = { area = it.take(80) },
                    label = { Text("Neighborhood / Area") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it.take(240) },
                    label = { Text("Service Experience Bio") },
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Services You Can Bid On", style = MaterialTheme.typography.labelMedium)
                    Text(
                        text = "${selectedSkills.size}/${ProfileSkillHelper.MAX_SKILLS}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selectedSkills.size >= ProfileSkillHelper.MAX_SKILLS) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    presetSkills.forEach { skill ->
                        val active = selectedSkills.any { it.equals(skill, ignoreCase = true) }
                        FilterChip(
                            selected = active,
                            onClick = {
                                val res = ProfileSkillHelper.togglePresetSkill(selectedSkills, skill)
                                selectedSkills = res.skills
                                skillError = res.error
                            },
                            label = { Text(skill, style = MaterialTheme.typography.labelSmall) }
                        )
                    }

                    // Show user's added custom skills with a quick-remove (X) icon
                    customSkills.forEach { customSkill ->
                        InputChip(
                            selected = true,
                            onClick = {
                                selectedSkills = ProfileSkillHelper.removeSkill(selectedSkills, customSkill)
                                skillError = null
                            },
                            label = { Text(customSkill, style = MaterialTheme.typography.labelSmall) },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove $customSkill",
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("custom_skill_chip_${customSkill.lowercase().replace(' ', '_')}")
                        )
                    }

                    // Interactive "+ Custom Skill" toggle chip
                    FilterChip(
                        selected = showCustomSkillInput,
                        onClick = {
                            showCustomSkillInput = !showCustomSkillInput
                            skillError = null
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("Custom Skill", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("add_custom_skill_chip")
                    )
                }

                if (showCustomSkillInput) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        OutlinedTextField(
                            value = customSkillDraft,
                            onValueChange = {
                                customSkillDraft = it.take(ProfileSkillHelper.MAX_SKILL_LENGTH)
                                if (skillError != null) skillError = null
                            },
                            label = { Text("Add your skill") },
                            placeholder = { Text("e.g. Plumbing, Mehendi, Driving") },
                            singleLine = true,
                            isError = skillError != null,
                            supportingText = {
                                Text(
                                    text = skillError ?: "Press Add or Done (max ${ProfileSkillHelper.MAX_SKILL_LENGTH} chars)"
                                )
                            },
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { submitCustomSkill() }
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(customSkillFocusRequester)
                                .testTag("custom_skill_input")
                        )
                        FilledTonalIconButton(
                            onClick = submitCustomSkill,
                            enabled = customSkillDraft.trim().isNotEmpty() && selectedSkills.size < ProfileSkillHelper.MAX_SKILLS,
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .size(48.dp)
                                .testTag("confirm_custom_skill_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add custom skill"
                            )
                        }
                    }
                } else if (skillError != null) {
                    Text(
                        text = skillError ?: "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.trim().isNotEmpty()) {
                        val finalSkills = if (customSkillDraft.trim().isNotEmpty()) {
                            val res = ProfileSkillHelper.addCustomSkill(selectedSkills, customSkillDraft)
                            if (res.error == null) res.skills else selectedSkills
                        } else {
                            selectedSkills
                        }
                        onSave(name.trim(), bio.trim(), finalSkills, area.trim())
                    }
                },
                enabled = !isBusy && name.trim().isNotEmpty(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("save_profile_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
