package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.AppNotification
import com.example.data.AppUpdateChecker
import com.example.data.AppUpdateConfig
import com.example.data.Bid
import com.example.data.BidStatus
import com.example.data.Bounty
import com.example.data.BountyStatus
import com.example.data.ChatMessage
import com.example.data.ChatThreadSummary
import com.example.data.GeoUtils
import com.example.data.GitHubReleaseUpdater
import com.example.data.LowestBidCalculator
import com.example.data.NearBidRepository
import com.example.data.NearbyRadiusFilter
import com.example.data.NotificationType
import com.example.data.PaymentMethod
import com.example.data.PaymentStatus
import com.example.data.PublicProfile
import com.example.data.ResolvedLocation
import com.example.data.Review
import com.example.data.ServiceCategory
import com.example.data.UpdateStatus
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class FeedSortMode(val label: String) {
    NEAREST("Nearest First"),
    HIGHEST_BUDGET("Highest Offer"),
    LOWEST_BID("Best Bids"),
    NEWEST("Newest")
}

enum class BidSortMode(val label: String) {
    SMART_MATCH("Best Value"),
    HIGHEST_TRUST("Highest Trust"),
    LOWEST_PRICE("Lowest Price")
}

data class UserLocationState(
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val areaName: String = "",
    val fullAddress: String = "",
    val city: String = "",
    val postalCode: String = "",
    val accuracyMeters: Float? = null,
    val sourceLabel: String = "",
    val hasGpsFix: Boolean = false,
    val isLocating: Boolean = false,
    val permissionGranted: Boolean = false,
    val isDeviceLocationOff: Boolean = false
)

data class ExploreFilterState(
    val searchQuery: String = "",
    val selectedCategory: ServiceCategory? = null,
    val sortMode: FeedSortMode = FeedSortMode.NEAREST,
    val radiusFilter: NearbyRadiusFilter = NearbyRadiusFilter.ALL
)

class NearBidViewModel(
    private val repository: NearBidRepository,
    val currentUserId: String,
    val currentUserName: String,
    val currentUserEmail: String?
) : ViewModel() {

    private val _locationState = MutableStateFlow(UserLocationState())
    val locationState: StateFlow<UserLocationState> = _locationState.asStateFlow()

    private val _filterState = MutableStateFlow(ExploreFilterState())
    val filterState: StateFlow<ExploreFilterState> = _filterState.asStateFlow()

    private val _bidSortMode = MutableStateFlow(BidSortMode.SMART_MATCH)
    val bidSortMode: StateFlow<BidSortMode> = _bidSortMode.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    // Immediately detaches all Firestore snapshot listeners before Firebase.auth.signOut() runs
    private val _sessionActive = MutableStateFlow(true)
    private val sessionJobs = mutableListOf<Job>()

    // Two-tier Flow error unwrapping: unwraps FirebaseFirestoreException from CancellationException causes
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun <T> Flow<T>.toUiStateFlow(label: String): StateFlow<UiState<T>> =
        _sessionActive
            .flatMapLatest { active ->
                if (!active) emptyFlow() else this@toUiStateFlow
            }
            .map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (!_sessionActive.value) return@catch
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val openBountiesState: StateFlow<UiState<List<Bounty>>> =
        repository.observeOpenBounties(currentUserId).toUiStateFlow("nearby bounties")

    val myPostedBountiesState: StateFlow<UiState<List<Bounty>>> =
        repository.observeMyPostedBounties(currentUserId).toUiStateFlow("posted bounties")

    val myAssignedBountiesState: StateFlow<UiState<List<Bounty>>> =
        repository.observeMyAssignedBounties(currentUserId).toUiStateFlow("assigned jobs")

    val myBidsState: StateFlow<UiState<List<Bid>>> =
        repository.observeMyBids(currentUserId).toUiStateFlow("your bids")

    val incomingBidsState: StateFlow<UiState<List<Bid>>> =
        repository.observeIncomingBids(currentUserId).toUiStateFlow("incoming bids")

    val myProfileState: StateFlow<UiState<PublicProfile?>> =
        repository.observeMyPublicProfile(currentUserId).toUiStateFlow("profile")

    val receivedReviewsState: StateFlow<UiState<List<Review>>> =
        repository.observeReceivedReviews(currentUserId).toUiStateFlow("reviews")

    val givenReviewsState: StateFlow<UiState<List<Review>>> =
        repository.observeGivenReviews(currentUserId).toUiStateFlow("submitted reviews")

    val notificationsState: StateFlow<UiState<List<AppNotification>>> =
        repository.observeNotifications(currentUserId).toUiStateFlow("notifications")

    val messagesState: StateFlow<UiState<List<ChatMessage>>> =
        repository.observeMyMessages(currentUserId).toUiStateFlow("messages")

    private val _githubUpdateConfig = MutableStateFlow<AppUpdateConfig?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val appUpdateConfig: StateFlow<AppUpdateConfig?> =
        combine(
            _sessionActive.flatMapLatest { active ->
                if (!active) emptyFlow() else repository.observeAppUpdateConfig(currentUserId)
            },
            _githubUpdateConfig
        ) { firestoreConfig, githubConfig ->
            GitHubReleaseUpdater.mergeUpdateConfigs(firestoreConfig, githubConfig)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    private val _dismissedUpdateVersion = MutableStateFlow<Long?>(null)
    val dismissedUpdateVersion: StateFlow<Long?> = _dismissedUpdateVersion.asStateFlow()

    private val lastSyncedLowestByBounty = mutableMapOf<String, Long>()

    init {
        sessionJobs += viewModelScope.launch {
            repository.ensureUserProfiles(
                displayName = currentUserName,
                email = currentUserEmail,
                initialArea = _locationState.value.areaName
            )
        }

        // Check GitHub Releases automatically on startup so installed GitHub APKs receive updates
        if (BuildConfig.GITHUB_REPO.isNotBlank()) {
            sessionJobs += viewModelScope.launch {
                val release = GitHubReleaseUpdater.fetchLatestRelease(BuildConfig.GITHUB_REPO)
                if (release != null) {
                    _githubUpdateConfig.value = release
                }
            }
        }

        // Requester-side live reconciliation: keeps bounty.lowestBidAmount exact when any bidder raises, withdraws, or is rejected
        sessionJobs += viewModelScope.launch {
            combine(myPostedBountiesState, incomingBidsState) { postedState, bidsState ->
                val posted = (postedState as? UiState.Success)?.data ?: return@combine emptyList<Pair<String, Long>>()
                val bids = (bidsState as? UiState.Success)?.data ?: return@combine emptyList<Pair<String, Long>>()
                posted.mapNotNull { bounty ->
                    if (bounty.statusEnum != BountyStatus.OPEN || bounty.id.isBlank()) return@mapNotNull null
                    val bountyBids = bids.filter { it.bountyId == bounty.id }
                    val trueLowest = LowestBidCalculator.computeTrueLowestFromBids(bountyBids)
                    if (trueLowest != bounty.lowestBidAmount && trueLowest <= bounty.budgetAmount) {
                        bounty.id to trueLowest
                    } else {
                        null
                    }
                }
            }.collect { updates ->
                updates.forEach { (bountyId, targetLowest) ->
                    if (lastSyncedLowestByBounty[bountyId] != targetLowest) {
                        lastSyncedLowestByBounty[bountyId] = targetLowest
                        repository.syncBountyLowestBid(bountyId, targetLowest)
                    }
                }
            }
        }

        // Bidder-side reconciliation: if another bidder raised the lowest bid above our active pending bid, sync down to ours
        sessionJobs += viewModelScope.launch {
            combine(openBountiesState, myBidsState) { openState, myBidsUi ->
                val openBounties = (openState as? UiState.Success)?.data ?: return@combine emptyList<Pair<String, Long>>()
                val myBids = (myBidsUi as? UiState.Success)?.data ?: return@combine emptyList<Pair<String, Long>>()
                val myPendingByBounty = myBids
                    .filter { it.statusEnum == BidStatus.PENDING && it.bidAmount > 0L }
                    .associateBy { it.bountyId }
                openBounties.mapNotNull { bounty ->
                    val myBid = myPendingByBounty[bounty.id] ?: return@mapNotNull null
                    if (bounty.statusEnum == BountyStatus.OPEN &&
                        bounty.requesterId != currentUserId &&
                        myBid.bidAmount <= bounty.budgetAmount &&
                        (bounty.lowestBidAmount == 0L || myBid.bidAmount < bounty.lowestBidAmount)
                    ) {
                        bounty.id to myBid.bidAmount
                    } else {
                        null
                    }
                }
            }.collect { updates ->
                updates.forEach { (bountyId, targetLowest) ->
                    if (lastSyncedLowestByBounty[bountyId] != targetLowest) {
                        lastSyncedLowestByBounty[bountyId] = targetLowest
                        repository.syncBountyLowestBid(bountyId, targetLowest)
                    }
                }
            }
        }
    }

    /**
     * Detaches all Firestore snapshot listeners and cancels background reconciliation jobs
     * synchronously BEFORE Firebase.auth.signOut() invalidates the auth token.
     */
    fun shutdownSession() {
        _sessionActive.value = false
        sessionJobs.forEach { it.cancel() }
        sessionJobs.clear()
    }

    override fun onCleared() {
        shutdownSession()
        super.onCleared()
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun dismissOptionalUpdate(versionCode: Long) {
        _dismissedUpdateVersion.value = versionCode
    }

    fun checkForUpdateManually(currentVersionCode: Int, currentVersionName: String) {
        viewModelScope.launch {
            val freshGithub = if (BuildConfig.GITHUB_REPO.isNotBlank()) {
                GitHubReleaseUpdater.fetchLatestRelease(BuildConfig.GITHUB_REPO)?.also {
                    _githubUpdateConfig.value = it
                }
            } else {
                null
            }
            val config = GitHubReleaseUpdater.mergeUpdateConfigs(appUpdateConfig.value, freshGithub)
            val status = AppUpdateChecker.evaluate(currentVersionCode, config)
            if (status == UpdateStatus.UP_TO_DATE) {
                _snackbarMessage.value = "You're up to date! (NearBid v$currentVersionName)"
            } else {
                // Re-open the update dialog even if user dismissed it earlier this session
                _dismissedUpdateVersion.value = null
            }
        }
    }

    fun setLocating(locating: Boolean, permissionGranted: Boolean) {
        _locationState.update {
            it.copy(
                isLocating = locating,
                permissionGranted = permissionGranted,
                isDeviceLocationOff = if (locating) false else it.isDeviceLocationOff
            )
        }
    }

    fun setDeviceLocationOff(isOff: Boolean, permissionGranted: Boolean) {
        _locationState.update {
            it.copy(
                isLocating = false,
                permissionGranted = permissionGranted,
                isDeviceLocationOff = isOff
            )
        }
    }

    fun onLocationResolved(resolved: ResolvedLocation?) {
        if (resolved != null) {
            _locationState.update {
                it.copy(
                    latitude = resolved.latitude,
                    longitude = resolved.longitude,
                    areaName = resolved.areaName,
                    fullAddress = resolved.fullAddress,
                    city = resolved.city,
                    postalCode = resolved.postalCode,
                    accuracyMeters = resolved.accuracyMeters,
                    sourceLabel = resolved.sourceLabel,
                    hasGpsFix = GeoUtils.hasValidCoordinates(resolved.latitude, resolved.longitude),
                    isLocating = false,
                    permissionGranted = true,
                    isDeviceLocationOff = false
                )
            }
        } else {
            _locationState.update { it.copy(isLocating = false) }
        }
    }

    fun updateManualArea(area: String, geocoded: ResolvedLocation? = null) {
        if (geocoded != null) {
            _locationState.update {
                it.copy(
                    latitude = geocoded.latitude,
                    longitude = geocoded.longitude,
                    areaName = area.trim().ifBlank { geocoded.areaName }.take(80),
                    fullAddress = geocoded.fullAddress,
                    city = geocoded.city,
                    postalCode = geocoded.postalCode,
                    accuracyMeters = null,
                    sourceLabel = geocoded.sourceLabel,
                    hasGpsFix = GeoUtils.hasValidCoordinates(geocoded.latitude, geocoded.longitude),
                    isLocating = false
                )
            }
        } else {
            _locationState.update {
                it.copy(
                    areaName = area.trim().take(80),
                    fullAddress = if (it.fullAddress.isBlank()) area.trim().take(80) else it.fullAddress,
                    isLocating = false
                )
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _filterState.update { it.copy(searchQuery = query) }
    }

    fun selectCategory(category: ServiceCategory?) {
        _filterState.update { it.copy(selectedCategory = category) }
    }

    fun selectFeedSort(mode: FeedSortMode) {
        _filterState.update { it.copy(sortMode = mode) }
    }

    fun selectRadiusFilter(radius: NearbyRadiusFilter) {
        _filterState.update { it.copy(radiusFilter = radius) }
    }

    fun selectBidSort(mode: BidSortMode) {
        _bidSortMode.value = mode
    }

    fun sortBounties(bounties: List<Bounty>): List<Bounty> {
        val filter = _filterState.value
        val loc = _locationState.value
        val q = filter.searchQuery.trim().lowercase()
        val maxKm = filter.radiusFilter.maxKm

        val filtered = bounties.filter { bounty ->
            val catOk = filter.selectedCategory == null || bounty.categoryEnum == filter.selectedCategory
            val queryOk = q.isBlank() ||
                bounty.title.lowercase().contains(q) ||
                bounty.description.lowercase().contains(q) ||
                bounty.areaName.lowercase().contains(q) ||
                bounty.categoryEnum.displayName.lowercase().contains(q)
            val distKm = GeoUtils.distanceKm(loc.latitude, loc.longitude, bounty.latitude, bounty.longitude)
            val radiusOk = maxKm == null || !loc.hasGpsFix || distKm == null || distKm <= maxKm
            catOk && queryOk && radiusOk
        }

        return when (filter.sortMode) {
            FeedSortMode.NEAREST -> filtered.sortedWith(
                compareBy<Bounty> { bounty ->
                    GeoUtils.distanceKm(loc.latitude, loc.longitude, bounty.latitude, bounty.longitude)
                        ?: Double.MAX_VALUE
                }.thenByDescending { it.createdAt ?: Timestamp(0, 0) }
            )
            FeedSortMode.HIGHEST_BUDGET -> filtered.sortedByDescending { it.budgetAmount }
            FeedSortMode.LOWEST_BID -> filtered.sortedWith(
                compareBy<Bounty> { if (it.lowestBidAmount > 0L) it.lowestBidAmount else it.budgetAmount }
            )
            FeedSortMode.NEWEST -> filtered.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
    }

    fun sortIncomingBids(bids: List<Bid>, bountyBudget: Long): List<Bid> {
        return when (_bidSortMode.value) {
            BidSortMode.HIGHEST_TRUST -> bids.sortedWith(
                compareByDescending<Bid> { it.bidderTrustScore }
                    .thenBy { it.bidAmount }
            )
            BidSortMode.LOWEST_PRICE -> bids.sortedWith(
                compareBy<Bid> { it.bidAmount }
                    .thenByDescending { it.bidderTrustScore }
            )
            BidSortMode.SMART_MATCH -> bids.sortedByDescending { bid ->
                // Weighted smart score: 60% trust score (0..100) + 40% price savings percentage (0..100)
                val savingsPct = if (bountyBudget > 0L) {
                    ((bountyBudget - bid.bidAmount).coerceAtLeast(0L).toDouble() / bountyBudget.toDouble()) * 100.0
                } else 0.0
                (bid.bidderTrustScore * 0.65) + (savingsPct * 0.35)
            }
        }
    }

    fun createBounty(
        title: String,
        description: String,
        category: ServiceCategory,
        budgetAmount: Long,
        slotsTotal: Long,
        scheduledSlot: String,
        areaName: String,
        latitude: Double? = null,
        longitude: Double? = null,
        onSuccess: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val profile = (myProfileState.value as? UiState.Success)?.data
            val loc = _locationState.value
            val taskLat = latitude?.takeIf { GeoUtils.hasValidCoordinates(it, longitude ?: 0.0) } ?: loc.latitude
            val taskLng = longitude?.takeIf { GeoUtils.hasValidCoordinates(taskLat, it) } ?: loc.longitude
            val result = repository.createBounty(
                requesterProfile = profile,
                fallbackName = currentUserName,
                title = title,
                description = description,
                category = category,
                budgetAmount = budgetAmount,
                slotsTotal = slotsTotal,
                scheduledSlot = scheduledSlot,
                areaName = areaName,
                latitude = taskLat,
                longitude = taskLng
            )
            _isBusy.value = false
            result.onSuccess { newId ->
                _snackbarMessage.value = "Bounty posted! Nearby pros can now see distance & bid."
                onSuccess(newId)
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Could not post bounty."
            }
        }
    }

    fun placeBid(
        bounty: Bounty,
        bidAmount: Long,
        pitch: String,
        availabilityNote: String,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val profile = (myProfileState.value as? UiState.Success)?.data
            val loc = _locationState.value
            val result = repository.placeBid(
                bounty = bounty,
                bidderProfile = profile,
                fallbackName = currentUserName,
                bidAmount = bidAmount,
                pitch = pitch,
                availabilityNote = availabilityNote,
                bidderArea = loc.areaName,
                bidderLat = loc.latitude,
                bidderLng = loc.longitude
            )
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Bid submitted! The requester can now see your offer & trust score."
                onSuccess()
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Could not place bid."
            }
        }
    }

    fun reviseBid(
        bounty: Bounty,
        existingBid: Bid,
        newAmount: Long,
        newPitch: String,
        newAvailability: String,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.reviseBid(
                bounty = bounty,
                existingBid = existingBid,
                newBidAmount = newAmount,
                newPitch = newPitch,
                newAvailability = newAvailability
            )
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Bid updated!"
                onSuccess()
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Could not update bid."
            }
        }
    }

    fun withdrawBid(bidId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.withdrawBid(bidId)
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Bid withdrawn."
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Could not withdraw bid."
            }
        }
    }

    fun acceptBid(bounty: Bounty, bid: Bid) {
        viewModelScope.launch {
            _isBusy.value = true
            val myName = (myProfileState.value as? UiState.Success)?.data?.displayName?.ifBlank { null }
                ?: currentUserName
            val result = repository.acceptBid(bounty, bid, myName)
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Slot booked with ${bid.bidderName}! They've been notified."
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Could not accept bid."
            }
        }
    }

    fun rejectBid(bounty: Bounty, bid: Bid) {
        viewModelScope.launch {
            _isBusy.value = true
            val myName = (myProfileState.value as? UiState.Success)?.data?.displayName?.ifBlank { null }
                ?: currentUserName
            val result = repository.rejectBid(bounty, bid, myName)
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Bid declined."
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Could not decline bid."
            }
        }
    }

    fun completeBounty(bounty: Bounty) {
        viewModelScope.launch {
            _isBusy.value = true
            val myName = (myProfileState.value as? UiState.Success)?.data?.displayName?.ifBlank { null }
                ?: currentUserName
            val result = repository.completeBounty(bounty, myName)
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Task marked completed! You can now settle payment & rate your helper."
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Could not complete task."
            }
        }
    }

    fun verifyStartOtp(bounty: Bounty, enteredCode: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val myName = (myProfileState.value as? UiState.Success)?.data?.displayName?.ifBlank { null }
                ?: currentUserName
            val result = repository.verifyStartOtp(bounty, myName, enteredCode)
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Start Code verified! Work is now In Progress."
                onSuccess()
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Could not verify Start Code."
            }
        }
    }

    fun verifyFinishOtp(bounty: Bounty, enteredCode: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val myName = (myProfileState.value as? UiState.Success)?.data?.displayName?.ifBlank { null }
                ?: currentUserName
            val result = repository.verifyFinishOtp(bounty, myName, enteredCode)
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Finish Code verified! Work completed."
                onSuccess()
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Could not verify Finish Code."
            }
        }
    }

    fun updatePaymentMilestone(
        bounty: Bounty,
        method: PaymentMethod,
        nextStatus: PaymentStatus,
        advanceAmount: Long,
        reference: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val myName = (myProfileState.value as? UiState.Success)?.data?.displayName?.ifBlank { null }
                ?: currentUserName
            val result = repository.updatePaymentMilestone(
                bounty = bounty,
                requesterName = myName,
                method = method,
                nextStatus = nextStatus,
                advanceAmount = advanceAmount,
                reference = reference
            )
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = when (nextStatus) {
                    PaymentStatus.RELEASED -> "Payment marked as paid! Waiting for helper to confirm."
                    else -> "Payment updated!"
                }
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Could not update payment status."
            }
        }
    }

    fun confirmPaymentReceived(bounty: Bounty) {
        viewModelScope.launch {
            _isBusy.value = true
            val myName = (myProfileState.value as? UiState.Success)?.data?.displayName?.ifBlank { null }
                ?: currentUserName
            val result = repository.confirmPaymentReceived(bounty, myName)
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Payment confirmed! Receipt saved."
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Could not confirm payment."
            }
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            repository.markNotificationRead(notificationId)
        }
    }

    fun markAllNotificationsRead(notifications: List<AppNotification>) {
        val unreadIds = notifications.filter { !it.read }.map { it.id }
        if (unreadIds.isEmpty()) return
        viewModelScope.launch {
            repository.markAllNotificationsRead(unreadIds)
            _snackbarMessage.value = "All alerts marked read."
        }
    }

    fun markChatNotificationsRead(
        bountyId: String,
        otherUserId: String,
        notifications: List<AppNotification>
    ) {
        val unreadIds = notifications
            .filter { notif ->
                !notif.read &&
                    notif.typeEnum == NotificationType.NEW_MESSAGE &&
                    notif.bountyId == bountyId &&
                    notif.senderId == otherUserId
            }
            .map { it.id }
        if (unreadIds.isEmpty()) return
        viewModelScope.launch {
            repository.markAllNotificationsRead(unreadIds)
        }
    }

    fun unreadChatCountByThread(
        threads: List<ChatThreadSummary>,
        notifications: List<AppNotification>
    ): Map<String, Int> {
        val unreadChatNotifs = notifications.filter {
            !it.read && it.typeEnum == NotificationType.NEW_MESSAGE
        }
        if (unreadChatNotifs.isEmpty()) return emptyMap()
        return threads.associate { thread ->
            val otherUid = if (currentUserId == thread.requesterId) thread.bidderId else thread.requesterId
            val count = unreadChatNotifs.count { notif ->
                notif.bountyId == thread.bountyId && notif.senderId == otherUid
            }
            thread.threadKey to count
        }.filterValues { it > 0 }
    }

    fun sendQuickMessage(
        bountyId: String,
        bountyTitle: String,
        requesterId: String,
        bidderId: String,
        text: String,
        onSent: () -> Unit = {}
    ) {
        if (currentUserId == bidderId && currentUserId != requesterId) {
            val existingMessages = (messagesState.value as? UiState.Success)?.data.orEmpty()
            val assignedBounties = (myAssignedBountiesState.value as? UiState.Success)?.data.orEmpty()
            val myBidsList = (myBidsState.value as? UiState.Success)?.data.orEmpty()
            val isAccepted = assignedBounties.any { it.id == bountyId && currentUserId in it.acceptedBidderIds }
            val myBidStatus = myBidsList.firstOrNull { it.bountyId == bountyId }?.statusEnum
            val requesterStarted = com.example.data.BountyRules.hasRequesterStartedChat(
                messages = existingMessages,
                bountyId = bountyId,
                requesterId = requesterId,
                bidderId = bidderId
            )
            if (!com.example.data.BountyRules.canBidderChat(isAccepted, myBidStatus, requesterStarted)) {
                _snackbarMessage.value = "Chat opens once you're selected or the task poster messages you first."
                return
            }
        }

        viewModelScope.launch {
            _isBusy.value = true
            val myName = (myProfileState.value as? UiState.Success)?.data?.displayName?.ifBlank { null }
                ?: currentUserName
            val result = repository.sendQuickMessage(
                bountyId = bountyId,
                bountyTitle = bountyTitle,
                requesterId = requesterId,
                bidderId = bidderId,
                senderName = myName,
                text = text
            )
            _isBusy.value = false
            result.onSuccess {
                onSent()
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Could not send message."
            }
        }
    }

    fun buildChatThreads(messages: List<ChatMessage>): List<ChatThreadSummary> {
        return messages
            .groupBy { it.threadKey }
            .values
            .mapNotNull { threadMessages ->
                val sorted = threadMessages.sortedBy { it.createdAt ?: Timestamp(0, 0) }
                val latest = sorted.lastOrNull() ?: return@mapNotNull null
                val otherMsg = sorted.lastOrNull { it.senderId != currentUserId }
                val otherName = otherMsg?.senderName?.ifBlank { null }
                    ?: if (currentUserId == latest.requesterId) "Nearby Helper" else "Task Poster"
                ChatThreadSummary(
                    threadKey = latest.threadKey,
                    bountyId = latest.bountyId,
                    bountyTitle = latest.bountyTitle,
                    requesterId = latest.requesterId,
                    bidderId = latest.bidderId,
                    otherPersonName = otherName,
                    lastMessage = latest.text,
                    lastMessageTime = latest.createdAt
                )
            }
            .sortedByDescending { it.lastMessageTime ?: Timestamp(0, 0) }
    }

    fun cancelBounty(bounty: Bounty) {
        if (!com.example.data.BountyRules.canCancelBounty(bounty)) {
            _snackbarMessage.value = "Work has already started, so this task can no longer be cancelled."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.cancelBounty(bounty.id)
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Task cancelled."
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Could not cancel task."
            }
        }
    }

    fun submitReview(
        bounty: Bounty,
        workerId: String,
        rating: Long,
        comment: String,
        tags: List<String>,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val profile = (myProfileState.value as? UiState.Success)?.data
            val reviewerName = profile?.displayName?.ifBlank { null } ?: currentUserName
            val result = repository.submitReviewAndBoostTrust(
                bounty = bounty,
                workerId = workerId,
                reviewerName = reviewerName,
                rating = rating,
                comment = comment,
                tags = tags
            )
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Work review submitted! Helper's work rating updated."
                onSuccess()
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Could not submit review."
            }
        }
    }

    fun submitCreatorReview(
        bounty: Bounty,
        rating: Long,
        comment: String,
        tags: List<String>,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.submitCreatorReview(
                bounty = bounty,
                rating = rating,
                comment = comment,
                tags = tags
            )
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Review submitted! Task creator's rating updated."
                onSuccess()
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Could not submit creator review."
            }
        }
    }

    fun updateMyProfile(
        displayName: String,
        bio: String,
        skills: List<String>,
        cityArea: String,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateMyProfile(displayName, bio, skills, cityArea)
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Profile updated!"
                onSuccess()
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Could not update profile."
            }
        }
    }

    private companion object {
        const val TAG = "NearBidViewModel"
        const val STOP_TIMEOUT_MILLIS = 0L
    }
}
