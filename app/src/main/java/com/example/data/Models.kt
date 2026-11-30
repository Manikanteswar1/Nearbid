package com.example.data

import androidx.annotation.Keep
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Fastfood
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.ui.graphics.vector.ImageVector
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class ServiceCategory(
    val displayName: String,
    val shortLabel: String,
    val hintTitle: String,
    val icon: ImageVector
) {
    CATERING(
        displayName = "Catering & Events",
        shortLabel = "Catering",
        hintTitle = "Need 2 servers for catering event",
        icon = Icons.Rounded.Restaurant
    ),
    CLEANING(
        displayName = "House Cleaning",
        shortLabel = "Cleaning",
        hintTitle = "2BHK deep cleaning & kitchen wash",
        icon = Icons.Rounded.CleaningServices
    ),
    FOOD(
        displayName = "Food & Cooking",
        shortLabel = "Food",
        hintTitle = "Home-style dinner cook or pickup",
        icon = Icons.Rounded.Fastfood
    ),
    RIDE(
        displayName = "Ride & Drop-off",
        shortLabel = "Rides",
        hintTitle = "Airport pickup or local drop-off",
        icon = Icons.Rounded.DirectionsCar
    ),
    REPAIR(
        displayName = "Home Repairs",
        shortLabel = "Repairs",
        hintTitle = "Fix leaking tap & ceiling fan",
        icon = Icons.Rounded.Build
    ),
    ERRANDS(
        displayName = "Delivery & Errands",
        shortLabel = "Errands",
        hintTitle = "Pick up groceries & pharmacy items",
        icon = Icons.Rounded.LocalShipping
    ),
    TUTORING(
        displayName = "Tutoring & Tech",
        shortLabel = "Tutoring",
        hintTitle = "Laptop setup or math tutoring hour",
        icon = Icons.Rounded.School
    ),
    CUSTOM(
        displayName = "Anything Else",
        shortLabel = "Custom",
        hintTitle = "Help moving sofa or garden trim",
        icon = Icons.Rounded.AutoAwesome
    );

    companion object {
        fun fromRaw(raw: String): ServiceCategory =
            entries.firstOrNull { it.name == raw } ?: CUSTOM
    }
}

enum class BountyStatus(val label: String) {
    OPEN("Open for Bids"),
    ASSIGNED("Slot Booked"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled");

    companion object {
        fun fromRaw(raw: String): BountyStatus =
            entries.firstOrNull { it.name == raw } ?: OPEN
    }
}

enum class BidStatus(val label: String) {
    PENDING("Pending Review"),
    ACCEPTED("Selected"),
    REJECTED("Not Selected"),
    WITHDRAWN("Withdrawn");

    companion object {
        fun fromRaw(raw: String): BidStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class WorkPhase(val label: String) {
    NOT_STARTED("Waiting for Arrival"),
    IN_PROGRESS("Work In Progress"),
    FINISHED("Work Finished");

    companion object {
        fun fromRaw(raw: String): WorkPhase =
            entries.firstOrNull { it.name == raw } ?: NOT_STARTED
    }
}

enum class PaymentMethod(val label: String, val shortLabel: String) {
    UPI("UPI / GPay / PhonePe", "UPI"),
    CASH("Cash on Completion", "Cash"),
    BANK_TRANSFER("Bank / Wallet Transfer", "Bank");

    companion object {
        fun fromRaw(raw: String): PaymentMethod =
            entries.firstOrNull { it.name == raw } ?: UPI
    }
}

enum class PaymentStatus(val label: String, val stepIndex: Int) {
    UNFUNDED("Payment Pending", 0),
    ESCROW_HELD("Payment Pending", 1),
    ADVANCE_PAID("Payment Pending", 2),
    RELEASED("Paid • Waiting Confirmation", 3),
    CONFIRMED("Paid & Confirmed", 4);

    companion object {
        fun fromRaw(raw: String): PaymentStatus =
            entries.firstOrNull { it.name == raw } ?: UNFUNDED
    }
}

@Keep
@IgnoreExtraProperties
data class PublicProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val bio: String = "",
    val skills: List<String> = emptyList(),
    val cityArea: String = "",
    val trustScore: Double = 75.0,
    val ratingSum: Double = 0.0,
    val reviewCount: Long = 0L,
    val completedJobs: Long = 0L,
    val postedJobs: Long = 0L,
    val verifiedGoogle: Boolean = true,
    val lastReviewId: String? = null,
    val creatorRatingSum: Double = 0.0,
    val creatorReviewCount: Long = 0L,
    val creatorTrustScore: Double = 75.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val workerAverageRating: Double
        get() = if (reviewCount > 0L) ratingSum / reviewCount.toDouble() else 0.0

    val averageRating: Double
        get() = workerAverageRating

    val creatorAverageRating: Double
        get() = if (creatorReviewCount > 0L) creatorRatingSum / creatorReviewCount.toDouble() else 0.0
}

@Keep
@IgnoreExtraProperties
data class UserAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val preferredRadiusKm: Long = 15L,
    val lastAreaName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Bounty(
    @DocumentId val id: String = "",
    val requesterId: String = "",
    val requesterName: String = "",
    val requesterTrustScore: Double = 75.0,
    val requesterRatingAvg: Double = 0.0,
    val requesterReviewCount: Long = 0L,
    val title: String = "",
    val description: String = "",
    val category: String = ServiceCategory.CUSTOM.name,
    val budgetAmount: Long = 0L,
    val slotsTotal: Long = 1L,
    val slotsFilled: Long = 0L,
    val scheduledSlot: String = "",
    val areaName: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val status: String = BountyStatus.OPEN.name,
    val bidCount: Long = 0L,
    val lowestBidAmount: Long = 0L,
    val acceptedBidderIds: List<String> = emptyList(),
    val acceptedBidIds: List<String> = emptyList(),
    val startOtp: String = "",
    val finishOtp: String = "",
    val workPhase: String = WorkPhase.NOT_STARTED.name,
    val startOtpVerified: Boolean = false,
    val finishOtpVerified: Boolean = false,
    val agreedAmount: Long = 0L,
    val paymentMethod: String = PaymentMethod.UPI.name,
    val paymentStatus: String = PaymentStatus.UNFUNDED.name,
    val advanceAmount: Long = 0L,
    val paymentReference: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val categoryEnum: ServiceCategory get() = ServiceCategory.fromRaw(category)
    val statusEnum: BountyStatus get() = BountyStatus.fromRaw(status)
    val workPhaseEnum: WorkPhase get() = WorkPhase.fromRaw(workPhase)
    val paymentMethodEnum: PaymentMethod get() = PaymentMethod.fromRaw(paymentMethod)
    val paymentStatusEnum: PaymentStatus get() = PaymentStatus.fromRaw(paymentStatus)
    val remainingSlots: Long get() = (slotsTotal - slotsFilled).coerceAtLeast(0L)
    val effectiveAgreedAmount: Long
        get() = if (agreedAmount > 0L) agreedAmount else if (lowestBidAmount > 0L) lowestBidAmount else budgetAmount
}

@Keep
@IgnoreExtraProperties
data class Bid(
    @DocumentId val id: String = "",
    val bountyId: String = "",
    val bountyTitle: String = "",
    val bountyCategory: String = ServiceCategory.CUSTOM.name,
    val bountyBudget: Long = 0L,
    val requesterId: String = "",
    val bidderId: String = "",
    val bidderName: String = "",
    val bidderTrustScore: Double = 75.0,
    val bidderCompletedJobs: Long = 0L,
    val bidderRatingAvg: Double = 0.0,
    val bidderArea: String = "",
    val bidderLatitude: Double = 0.0,
    val bidderLongitude: Double = 0.0,
    val bidAmount: Long = 0L,
    val pitch: String = "",
    val availabilityNote: String = "",
    val status: String = BidStatus.PENDING.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: BidStatus get() = BidStatus.fromRaw(status)
    val categoryEnum: ServiceCategory get() = ServiceCategory.fromRaw(bountyCategory)
    val savingsAmount: Long get() = (bountyBudget - bidAmount).coerceAtLeast(0L)
}

enum class ReviewRole(val label: String) {
    WORKER("Work Review"),
    CREATOR("Task Creator Review");

    companion object {
        fun fromRaw(raw: String): ReviewRole =
            entries.firstOrNull { it.name == raw } ?: WORKER
    }
}

@Keep
@IgnoreExtraProperties
data class Review(
    @DocumentId val id: String = "",
    val bountyId: String = "",
    val bountyTitle: String = "",
    val reviewerId: String = "",
    val reviewerName: String = "",
    val workerId: String = "",
    val reviewRole: String = ReviewRole.WORKER.name,
    val rating: Long = 5L,
    val comment: String = "",
    val tags: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val reviewRoleEnum: ReviewRole get() = ReviewRole.fromRaw(reviewRole)
    val reviewedUserId: String get() = workerId
}

enum class NotificationType(val label: String) {
    NEW_BID("New Bid"),
    BID_ACCEPTED("Slot Booked"),
    BID_REJECTED("Bid Update"),
    JOB_STARTED("Work Started"),
    TASK_COMPLETED("Work Done"),
    PAYMENT_UPDATE("Payment Update"),
    NEW_MESSAGE("New Message"),
    NEW_REVIEW("New Review");

    companion object {
        fun fromRaw(raw: String): NotificationType =
            entries.firstOrNull { it.name == raw } ?: NEW_BID
    }
}

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val recipientId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val type: String = NotificationType.NEW_BID.name,
    val title: String = "",
    val body: String = "",
    val bountyId: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val typeEnum: NotificationType get() = NotificationType.fromRaw(type)
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val threadKey: String = "",
    val bountyId: String = "",
    val bountyTitle: String = "",
    val requesterId: String = "",
    val bidderId: String = "",
    val participants: List<String> = emptyList(),
    val senderId: String = "",
    val senderName: String = "",
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class ChatThreadSummary(
    val threadKey: String,
    val bountyId: String,
    val bountyTitle: String,
    val requesterId: String,
    val bidderId: String,
    val otherPersonName: String,
    val lastMessage: String,
    val lastMessageTime: Timestamp?
)

@Keep
@IgnoreExtraProperties
data class AppUpdateConfig(
    @DocumentId val id: String = "",
    val latestVersionCode: Long = 1L,
    val latestVersionName: String = "1.0",
    val minSupportedVersionCode: Long = 1L,
    val forceUpdate: Boolean = false,
    val title: String = "Update Available",
    val releaseNotes: String = "",
    val downloadUrl: String = ""
)

enum class UpdateStatus {
    UP_TO_DATE,
    OPTIONAL_UPDATE,
    FORCE_UPDATE
}

object AppUpdateChecker {
    fun evaluate(currentVersionCode: Int, config: AppUpdateConfig?): UpdateStatus {
        if (config == null) return UpdateStatus.UP_TO_DATE
        val current = currentVersionCode.toLong()
        val hasNewerVersion = config.latestVersionCode > current || config.minSupportedVersionCode > current
        if (!hasNewerVersion) return UpdateStatus.UP_TO_DATE
        return if (config.forceUpdate || current < config.minSupportedVersionCode) {
            UpdateStatus.FORCE_UPDATE
        } else {
            UpdateStatus.OPTIONAL_UPDATE
        }
    }

    fun isSafeDownloadUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.startsWith("https://") || trimmed.startsWith("market://")
    }
}

enum class NearbyRadiusFilter(val label: String, val maxKm: Double?) {
    ALL("All Nearby", null),
    KM_2("Within 2 km", 2.0),
    KM_5("Within 5 km", 5.0),
    KM_15("Within 15 km", 15.0)
}

object TrustScoreCalculator {
    /**
     * Computes a 0..100 Trust Score:
     * - Verified Google baseline: 75.0
     * - Rating quality impact: shifts score based on average stars vs 3.5 baseline
     * - Experience reliability bonus: up to +12 points for completed jobs
     */
    fun compute(ratingSum: Double, reviewCount: Long, completedJobs: Long): Double {
        if (reviewCount <= 0L) return 75.0
        val avg = (ratingSum / reviewCount.toDouble()).coerceIn(1.0, 5.0)
        val qualityDelta = (avg - 3.5) * 10.0 // -25 to +15
        val experienceBonus = (completedJobs.coerceAtMost(12L) * 1.0) // 0 to +12
        val raw = 75.0 + qualityDelta + experienceBonus
        return ((raw.coerceIn(20.0, 100.0)) * 10.0).roundToInt() / 10.0
    }

    fun tierLabel(score: Double): String = when {
        score >= 92.0 -> "Elite Trusted"
        score >= 84.0 -> "Top Rated Pro"
        score >= 75.0 -> "Verified Member"
        else -> "Building Trust"
    }
}

object LowestBidCalculator {
    /**
     * Determines what `bounty.lowestBidAmount` should be updated to when a bidder edits their bid,
     * or returns `null` if `lowestBidAmount` does not need to change.
     */
    fun computeLowestAfterRevision(
        serverLowest: Long,
        previousBidAmount: Long,
        newBidAmount: Long
    ): Long? {
        if (newBidAmount <= 0L) return null
        if (serverLowest == 0L || newBidAmount < serverLowest) return newBidAmount
        val wasLowestBidder = previousBidAmount > 0L && previousBidAmount <= serverLowest
        return if (wasLowestBidder && newBidAmount > serverLowest) newBidAmount else null
    }

    /**
     * Computes the true lowest active (PENDING or ACCEPTED) bid amount from all bids on a bounty.
     * Returns 0L when there are no active bids.
     */
    fun computeTrueLowestFromBids(bids: List<Bid>): Long {
        return bids
            .filter {
                (it.statusEnum == BidStatus.PENDING || it.statusEnum == BidStatus.ACCEPTED) &&
                    it.bidAmount > 0L
            }
            .minOfOrNull { it.bidAmount } ?: 0L
    }
}

object BountyRules {
    /**
     * Returns true once work has begun on a task (either Start OTP verified, Finish OTP verified,
     * or workPhase moved beyond NOT_STARTED).
     */
    fun hasWorkStarted(bounty: Bounty): Boolean {
        return bounty.startOtpVerified ||
            bounty.finishOtpVerified ||
            bounty.workPhaseEnum != WorkPhase.NOT_STARTED
    }

    /**
     * A task can be cancelled only while it is OPEN or ASSIGNED and work has NOT started yet.
     */
    fun canCancelBounty(bounty: Bounty): Boolean {
        return (bounty.statusEnum == BountyStatus.OPEN || bounty.statusEnum == BountyStatus.ASSIGNED) &&
            !hasWorkStarted(bounty)
    }

    /**
     * Returns true if the task poster (requester) has already sent at least one message
     * to this specific bidder in this bounty's thread.
     */
    fun hasRequesterStartedChat(
        messages: List<ChatMessage>,
        bountyId: String,
        requesterId: String,
        bidderId: String
    ): Boolean {
        if (bountyId.isBlank() || requesterId.isBlank() || bidderId.isBlank()) return false
        return messages.any { msg ->
            msg.bountyId == bountyId &&
                msg.bidderId == bidderId &&
                msg.senderId == requesterId
        }
    }

    /**
     * A bidder can open or send messages in chat only after they are selected/accepted
     * OR after the task poster has initiated the chat.
     */
    fun canBidderChat(
        isAcceptedWorker: Boolean,
        myBidStatus: BidStatus?,
        hasRequesterStartedChat: Boolean
    ): Boolean {
        return isAcceptedWorker || myBidStatus == BidStatus.ACCEPTED || hasRequesterStartedChat
    }
}

object GeoUtils {
    private const val EARTH_RADIUS_KM = 6371.0

    fun hasValidCoordinates(lat: Double, lng: Double): Boolean {
        return !(lat == 0.0 && lng == 0.0) && lat in -90.0..90.0 && lng in -180.0..180.0
    }

    fun distanceKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double? {
        if (!hasValidCoordinates(lat1, lng1) || !hasValidCoordinates(lat2, lng2)) return null
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2) * sin(dLng / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_KM * c
    }

    /** Returns compass bearing in degrees [0, 360) from point 1 to point 2 (0 = North, 90 = East). */
    fun bearingDegrees(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dLambda = Math.toRadians(lng2 - lng1)
        val y = sin(dLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    fun formatDistance(distanceKm: Double?): String {
        if (distanceKm == null) return "Local area"
        return when {
            distanceKm < 0.05 -> "Right nearby (<50 m)"
            distanceKm < 1.0 -> "${(distanceKm * 1000).roundToInt()} m away"
            distanceKm < 10.0 -> String.format(java.util.Locale.US, "%.1f km away", distanceKm)
            else -> "${distanceKm.roundToInt()} km away"
        }
    }

    fun formatTravelEstimate(distanceKm: Double?): String? {
        if (distanceKm == null) return null
        return when {
            distanceKm < 0.8 -> {
                val mins = (distanceKm / 0.075).roundToInt().coerceAtLeast(1)
                "~$mins min walk"
            }
            else -> {
                val mins = (distanceKm / 0.42).roundToInt().coerceAtLeast(3)
                "~$mins min ride"
            }
        }
    }

    fun formatCoordinates(lat: Double, lng: Double): String {
        if (!hasValidCoordinates(lat, lng)) return "No GPS coordinates"
        val latDir = if (lat >= 0) "N" else "S"
        val lngDir = if (lng >= 0) "E" else "W"
        return String.format(
            java.util.Locale.US,
            "%.4f° %s, %.4f° %s",
            kotlin.math.abs(lat),
            latDir,
            kotlin.math.abs(lng),
            lngDir
        )
    }
}

fun formatCurrency(amount: Long): String {
    val str = amount.toString()
    if (str.length <= 3) return "₹$str"
    val lastThree = str.takeLast(3)
    val rest = str.dropLast(3)
    val grouped = rest.reversed().chunked(2).joinToString(",").reversed()
    return "₹$grouped,$lastThree"
}
