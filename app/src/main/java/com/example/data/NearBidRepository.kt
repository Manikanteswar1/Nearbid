package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.tasks.await

class NearBidRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun isActiveSession(expectedUid: String): Boolean {
        return expectedUid.isNotBlank() && auth.currentUser?.uid == expectedUid
    }

    private fun <T> Flow<T>.logFirestoreErrors(
        operationType: OperationType,
        path: String,
        expectedUid: String
    ): Flow<T> = retryWhen { cause, attempt ->
        val firestoreError = generateSequence(cause) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        val isPermissionDenied = firestoreError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
        val activeUser = auth.currentUser
        // Right after rapid logout/login or account switching, Firestore's gRPC auth token
        // provider can transiently emit PERMISSION_DENIED before the new token propagates.
        if (isPermissionDenied && activeUser != null && activeUser.uid == expectedUid && attempt < 2L) {
            runCatching { activeUser.getIdToken(true).await() }
            delay(350L * (attempt + 1L))
            true
        } else {
            false
        }
    }.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        // If user already signed out or switched accounts during teardown, end cleanly
        // instead of emitting a stale PERMISSION_DENIED into UI state.
        if (!isActiveSession(expectedUid)) {
            return@catch
        }
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    // --- REALTIME OBSERVATION STREAMS (Matched 1:1 with firestore.rules allow list/get) ---

    fun observeOpenBounties(currentUserId: String): Flow<List<Bounty>> = flow {
        if (!isActiveSession(currentUserId)) return@flow
        val path = "bounties"
        emitAll(
            db.collection("bounties")
                .whereEqualTo("status", BountyStatus.OPEN.name)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Bounty::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(OperationType.LIST, path, currentUserId)
        )
    }

    fun observeMyPostedBounties(currentUserId: String): Flow<List<Bounty>> = flow {
        if (!isActiveSession(currentUserId)) return@flow
        val path = "bounties"
        emitAll(
            db.collection("bounties")
                .whereEqualTo("requesterId", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Bounty::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(OperationType.LIST, path, currentUserId)
        )
    }

    fun observeMyAssignedBounties(currentUserId: String): Flow<List<Bounty>> = flow {
        if (!isActiveSession(currentUserId)) return@flow
        val path = "bounties"
        emitAll(
            db.collection("bounties")
                .whereArrayContains("acceptedBidderIds", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Bounty::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(OperationType.LIST, path, currentUserId)
        )
    }

    fun observeMyBids(currentUserId: String): Flow<List<Bid>> = flow {
        if (!isActiveSession(currentUserId)) return@flow
        val path = "bids"
        emitAll(
            db.collection("bids")
                .whereEqualTo("bidderId", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Bid::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(OperationType.LIST, path, currentUserId)
        )
    }

    fun observeIncomingBids(currentUserId: String): Flow<List<Bid>> = flow {
        if (!isActiveSession(currentUserId)) return@flow
        val path = "bids"
        emitAll(
            db.collection("bids")
                .whereEqualTo("requesterId", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Bid::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(OperationType.LIST, path, currentUserId)
        )
    }

    fun observeMyPublicProfile(currentUserId: String): Flow<PublicProfile?> = flow {
        if (!isActiveSession(currentUserId)) return@flow
        val path = "publicProfiles/$currentUserId"
        emitAll(
            db.collection("publicProfiles").document(currentUserId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .logFirestoreErrors(OperationType.GET, path, currentUserId)
        )
    }

    fun observeReceivedReviews(currentUserId: String): Flow<List<Review>> = flow {
        if (!isActiveSession(currentUserId)) return@flow
        val path = "reviews"
        emitAll(
            db.collection("reviews")
                .whereEqualTo("workerId", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Review::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(OperationType.LIST, path, currentUserId)
        )
    }

    fun observeGivenReviews(currentUserId: String): Flow<List<Review>> = flow {
        if (!isActiveSession(currentUserId)) return@flow
        val path = "reviews"
        emitAll(
            db.collection("reviews")
                .whereEqualTo("reviewerId", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Review::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(OperationType.LIST, path, currentUserId)
        )
    }

    fun observeNotifications(currentUserId: String): Flow<List<AppNotification>> = flow {
        if (!isActiveSession(currentUserId)) return@flow
        val path = "notifications"
        emitAll(
            db.collection("notifications")
                .whereEqualTo("recipientId", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(OperationType.LIST, path, currentUserId)
        )
    }

    fun observeMyMessages(currentUserId: String): Flow<List<ChatMessage>> = flow {
        if (!isActiveSession(currentUserId)) return@flow
        val path = "messages"
        emitAll(
            db.collection("messages")
                .whereArrayContains("participants", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(OperationType.LIST, path, currentUserId)
        )
    }

    fun observeAppUpdateConfig(currentUserId: String): Flow<AppUpdateConfig?> = flow {
        if (!isActiveSession(currentUserId)) return@flow
        emitAll(
            db.collection("appConfig").document("android")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(AppUpdateConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    // Non-fatal: missing or unreachable update config should never disrupt core app flows
                    emit(null)
                }
        )
    }

    private fun buildNotificationPayload(
        recipientId: String,
        senderId: String,
        senderName: String,
        type: NotificationType,
        title: String,
        body: String,
        bountyId: String
    ): Map<String, Any> = mapOf(
        "recipientId" to recipientId,
        "senderId" to senderId,
        "senderName" to senderName.trim().ifBlank { "Member" }.take(60),
        "type" to type.name,
        "title" to title.trim().take(100),
        "body" to body.trim().take(240),
        "bountyId" to bountyId,
        "read" to false,
        "createdAt" to FieldValue.serverTimestamp()
    )

    // --- PROFILE INITIALIZATION & UPDATES ---

    suspend fun ensureUserProfiles(
        displayName: String,
        email: String?,
        initialArea: String
    ): Result<Unit> {
        var docPath = "publicProfiles"
        return try {
            val uid = requireUserId()
            // Ensure fresh auth token is ready right after sign-in/account switch before first Firestore call
            runCatching { auth.currentUser?.getIdToken(false)?.await() }
            val safeName = displayName.trim().ifBlank { "Community Member" }.take(60)
            val safeArea = initialArea.trim().take(80)

            val publicRef = db.collection("publicProfiles").document(uid)
            docPath = publicRef.path
            val publicSnap = publicRef.get().await()
            if (!publicSnap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "bio" to "Verified local neighbor ready to help with tasks and services.",
                    "skills" to listOf("Catering", "Cleaning", "Errands"),
                    "cityArea" to safeArea,
                    "trustScore" to 75.0,
                    "ratingSum" to 0.0,
                    "reviewCount" to 0L,
                    "completedJobs" to 0L,
                    "postedJobs" to 0L,
                    "verifiedGoogle" to true,
                    "creatorRatingSum" to 0.0,
                    "creatorReviewCount" to 0L,
                    "creatorTrustScore" to 75.0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                publicRef.set(payload).await()
            }

            val privateRef = db.collection("users").document(uid)
            docPath = privateRef.path
            val privateSnap = privateRef.get().await()
            if (!privateSnap.exists()) {
                val privatePayload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "preferredRadiusKm" to 15L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!email.isNullOrBlank()) {
                    privatePayload["email"] = email.trim().take(160)
                }
                if (safeArea.isNotBlank()) {
                    privatePayload["lastAreaName"] = safeArea
                }
                privateRef.set(privatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateMyProfile(
        displayName: String,
        bio: String,
        skills: List<String>,
        cityArea: String
    ): Result<Unit> {
        var docPath = "publicProfiles"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().take(60)
            require(cleanName.isNotEmpty()) { "Display name cannot be empty." }
            val cleanBio = bio.trim().take(240)
            val cleanArea = cityArea.trim().take(80)
            val cleanSkills = skills.map { it.trim().take(32) }.filter { it.isNotEmpty() }.distinct().take(8)

            val docRef = db.collection("publicProfiles").document(uid)
            docPath = docRef.path
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "displayName" to cleanName,
                        "bio" to cleanBio,
                        "skills" to cleanSkills,
                        "cityArea" to cleanArea,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to cleanName,
                        "bio" to cleanBio,
                        "skills" to cleanSkills,
                        "cityArea" to cleanArea,
                        "trustScore" to 75.0,
                        "ratingSum" to 0.0,
                        "reviewCount" to 0L,
                        "completedJobs" to 0L,
                        "postedJobs" to 0L,
                        "verifiedGoogle" to true,
                        "creatorRatingSum" to 0.0,
                        "creatorReviewCount" to 0L,
                        "creatorTrustScore" to 75.0,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- BOUNTY OPERATIONS ---

    suspend fun createBounty(
        requesterProfile: PublicProfile?,
        fallbackName: String,
        title: String,
        description: String,
        category: ServiceCategory,
        budgetAmount: Long,
        slotsTotal: Long,
        scheduledSlot: String,
        areaName: String,
        latitude: Double,
        longitude: Double
    ): Result<String> {
        var docPath = "bounties"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(100)
            val cleanDesc = description.trim().take(600)
            val cleanSlot = scheduledSlot.trim().take(80)
            val cleanArea = areaName.trim().take(100)

            require(cleanTitle.length >= 3) { "Title must be at least 3 characters." }
            require(cleanDesc.length >= 5) { "Please describe your requirement in at least 5 characters." }
            require(budgetAmount in 10L..1_000_000L) { "Budget must be between ₹10 and ₹10,00,000." }
            require(slotsTotal in 1L..10L) { "Slots needed must be between 1 and 10." }
            require(cleanSlot.length >= 2) { "Please provide a time slot." }
            require(cleanArea.length >= 2) { "Please provide a neighborhood or area name." }

            val safeLat = latitude.coerceIn(-90.0, 90.0)
            val safeLng = longitude.coerceIn(-180.0, 180.0)
            val requesterName = (requesterProfile?.displayName?.ifBlank { null } ?: fallbackName.ifBlank { "Member" }).take(60)
            val requesterTrust = (requesterProfile?.creatorTrustScore ?: 75.0).coerceIn(0.0, 100.0)
            val requesterRatingAvg = (requesterProfile?.creatorAverageRating ?: 0.0).coerceIn(0.0, 5.0)
            val requesterReviewCount = (requesterProfile?.creatorReviewCount ?: 0L).coerceAtLeast(0L)

            val bountyRef = db.collection("bounties").document()
            docPath = bountyRef.path
            val bountyPayload = mapOf(
                "requesterId" to uid,
                "requesterName" to requesterName,
                "requesterTrustScore" to requesterTrust,
                "requesterRatingAvg" to requesterRatingAvg,
                "requesterReviewCount" to requesterReviewCount,
                "title" to cleanTitle,
                "description" to cleanDesc,
                "category" to category.name,
                "budgetAmount" to budgetAmount,
                "slotsTotal" to slotsTotal,
                "slotsFilled" to 0L,
                "scheduledSlot" to cleanSlot,
                "areaName" to cleanArea,
                "latitude" to safeLat,
                "longitude" to safeLng,
                "status" to BountyStatus.OPEN.name,
                "bidCount" to 0L,
                "lowestBidAmount" to 0L,
                "acceptedBidderIds" to emptyList<String>(),
                "acceptedBidIds" to emptyList<String>(),
                "startOtp" to "",
                "finishOtp" to "",
                "workPhase" to WorkPhase.NOT_STARTED.name,
                "startOtpVerified" to false,
                "finishOtpVerified" to false,
                "agreedAmount" to 0L,
                "paymentMethod" to PaymentMethod.UPI.name,
                "paymentStatus" to PaymentStatus.UNFUNDED.name,
                "advanceAmount" to 0L,
                "paymentReference" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.set(bountyRef, bountyPayload)
            if (requesterProfile != null) {
                val profileRef = db.collection("publicProfiles").document(uid)
                batch.update(
                    profileRef,
                    mapOf(
                        "postedJobs" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(bountyRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun completeBounty(bounty: Bounty, requesterName: String): Result<Unit> {
        val docPath = "bounties/${bounty.id}"
        return try {
            val uid = requireUserId()
            require(bounty.id.isNotBlank()) { "Bounty ID is missing." }
            val batch = db.batch()
            batch.update(
                db.collection("bounties").document(bounty.id),
                mapOf(
                    "status" to BountyStatus.COMPLETED.name,
                    "workPhase" to WorkPhase.FINISHED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            bounty.acceptedBidderIds.filter { it != uid }.forEach { workerId ->
                val notifRef = db.collection("notifications").document()
                batch.set(
                    notifRef,
                    buildNotificationPayload(
                        recipientId = workerId,
                        senderId = uid,
                        senderName = requesterName,
                        type = NotificationType.TASK_COMPLETED,
                        title = "Work Marked Completed!",
                        body = "$requesterName marked \"${bounty.title.take(60)}\" as completed.",
                        bountyId = bounty.id
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun cancelBounty(bountyId: String): Result<Unit> {
        val docPath = "bounties/$bountyId"
        return try {
            requireUserId()
            require(bountyId.isNotBlank()) { "Bounty ID is missing." }
            db.collection("bounties").document(bountyId)
                .update(
                    mapOf(
                        "status" to BountyStatus.CANCELLED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- COMPETITIVE BIDDING OPERATIONS ---

    suspend fun placeBid(
        bounty: Bounty,
        bidderProfile: PublicProfile?,
        fallbackName: String,
        bidAmount: Long,
        pitch: String,
        availabilityNote: String,
        bidderArea: String,
        bidderLat: Double,
        bidderLng: Double
    ): Result<Unit> {
        var docPath = "bids/${bounty.id}"
        return try {
            val uid = requireUserId()
            require(bounty.id.isNotBlank()) { "Invalid bounty." }
            require(bounty.requesterId != uid) { "You cannot bid on your own bounty." }
            require(bounty.statusEnum == BountyStatus.OPEN) { "This bounty is no longer accepting bids." }
            require(bidAmount in 1L..bounty.budgetAmount) {
                "Your bid must be between ₹1 and ${formatCurrency(bounty.budgetAmount)}."
            }
            val cleanPitch = pitch.trim().take(300)
            val cleanAvail = availabilityNote.trim().take(100)
            require(cleanPitch.length >= 3) { "Please add a short pitch (at least 3 characters)." }
            require(cleanAvail.length >= 2) { "Please specify when you can arrive or serve." }

            val bidId = "${bounty.id}_$uid"
            val bidRef = db.collection("bids").document(bidId)
            val bountyRef = db.collection("bounties").document(bounty.id)
            docPath = bidRef.path

            val existingBid = bidRef.get().await()
            require(!existingBid.exists()) { "You already placed a bid on this request. Edit your existing bid instead." }

            // Read fresh server state for the bounty so lowestBidAmount & status are never stale
            val freshBountySnap = bountyRef.get().await()
            require(freshBountySnap.exists()) { "This request is no longer available." }
            val freshBounty = freshBountySnap.toObject(
                Bounty::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: bounty
            require(freshBounty.statusEnum == BountyStatus.OPEN) { "This bounty is no longer accepting bids." }
            require(freshBounty.requesterId != uid) { "You cannot bid on your own bounty." }
            require(bidAmount in 1L..freshBounty.budgetAmount) {
                "Your bid must be between ₹1 and ${formatCurrency(freshBounty.budgetAmount)}."
            }

            val bidderName = (bidderProfile?.displayName?.ifBlank { null } ?: fallbackName.ifBlank { "Helper" }).take(60)
            val bidderTrust = (bidderProfile?.trustScore ?: 75.0).coerceIn(0.0, 100.0)
            val bidderCompleted = (bidderProfile?.completedJobs ?: 0L).coerceAtLeast(0L)
            val bidderRating = (bidderProfile?.averageRating ?: 0.0).coerceIn(0.0, 5.0)
            val safeArea = bidderArea.trim().ifBlank { bidderProfile?.cityArea ?: "" }.take(100)
            val safeTitle = freshBounty.title.trim().ifBlank { "Task" }.take(100)

            val bidPayload = mapOf(
                "bountyId" to freshBounty.id.ifBlank { bounty.id },
                "bountyTitle" to safeTitle,
                "bountyCategory" to freshBounty.categoryEnum.name,
                "bountyBudget" to freshBounty.budgetAmount,
                "requesterId" to freshBounty.requesterId,
                "bidderId" to uid,
                "bidderName" to bidderName,
                "bidderTrustScore" to bidderTrust,
                "bidderCompletedJobs" to bidderCompleted,
                "bidderRatingAvg" to bidderRating,
                "bidderArea" to safeArea,
                "bidderLatitude" to bidderLat.coerceIn(-90.0, 90.0),
                "bidderLongitude" to bidderLng.coerceIn(-180.0, 180.0),
                "bidAmount" to bidAmount,
                "pitch" to cleanPitch,
                "availabilityNote" to cleanAvail,
                "status" to BidStatus.PENDING.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val serverLowest = freshBounty.lowestBidAmount
            val newLowest = if (serverLowest == 0L || bidAmount < serverLowest) {
                bidAmount
            } else {
                serverLowest
            }

            val bountyUpdate = mapOf<String, Any>(
                "bidCount" to FieldValue.increment(1L),
                "lowestBidAmount" to newLowest,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.set(bidRef, bidPayload)
            batch.update(bountyRef, bountyUpdate)
            val notifRef = db.collection("notifications").document()
            batch.set(
                notifRef,
                buildNotificationPayload(
                    recipientId = freshBounty.requesterId,
                    senderId = uid,
                    senderName = bidderName,
                    type = NotificationType.NEW_BID,
                    title = "New Bid ${formatCurrency(bidAmount)}",
                    body = "$bidderName (Trust ${bidderTrust.toInt()}) bid ${formatCurrency(bidAmount)} for \"${safeTitle.take(50)}\".",
                    bountyId = freshBounty.id.ifBlank { bounty.id }
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun reviseBid(
        bounty: Bounty,
        existingBid: Bid,
        newBidAmount: Long,
        newPitch: String,
        newAvailability: String
    ): Result<Unit> {
        val docPath = "bids/${existingBid.id}"
        return try {
            val uid = requireUserId()
            require(existingBid.bidderId == uid) { "Only the bidder can revise this bid." }
            require(existingBid.statusEnum == BidStatus.PENDING) { "Only pending bids can be edited." }
            val cleanPitch = newPitch.trim().take(300)
            val cleanAvail = newAvailability.trim().take(100)
            require(cleanPitch.length >= 3) { "Pitch must be at least 3 characters." }
            require(cleanAvail.length >= 2) { "Availability note must be at least 2 characters." }

            val bidRef = db.collection("bids").document(existingBid.id)
            val bountyRef = db.collection("bounties").document(bounty.id)
            val freshBidSnap = bidRef.get().await()
            val serverBidAmount = freshBidSnap.toObject(
                Bid::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )?.bidAmount ?: existingBid.bidAmount

            val freshBountySnap = bountyRef.get().await()
            val freshBounty = if (freshBountySnap.exists()) {
                freshBountySnap.toObject(
                    Bounty::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: bounty
            } else {
                bounty
            }
            require(newBidAmount in 1L..freshBounty.budgetAmount) {
                "Bid must be between ₹1 and ${formatCurrency(freshBounty.budgetAmount)}."
            }

            val updatedLowestBid = if (freshBounty.statusEnum == BountyStatus.OPEN) {
                LowestBidCalculator.computeLowestAfterRevision(
                    serverLowest = freshBounty.lowestBidAmount,
                    previousBidAmount = serverBidAmount,
                    newBidAmount = newBidAmount
                )
            } else {
                null
            }

            val batch = db.batch()
            batch.update(
                bidRef,
                mapOf(
                    "bidAmount" to newBidAmount,
                    "pitch" to cleanPitch,
                    "availabilityNote" to cleanAvail,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (updatedLowestBid != null) {
                batch.update(
                    bountyRef,
                    mapOf(
                        "lowestBidAmount" to updatedLowestBid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncBountyLowestBid(bountyId: String, lowestBidAmount: Long): Result<Unit> {
        val docPath = "bounties/$bountyId"
        return try {
            requireUserId()
            if (bountyId.isBlank() || lowestBidAmount < 0L) return Result.success(Unit)
            db.collection("bounties").document(bountyId)
                .update(
                    mapOf(
                        "lowestBidAmount" to lowestBidAmount,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Silent reconciliation failure (e.g. concurrent bid change) is non-fatal
            Result.failure(e)
        }
    }

    suspend fun withdrawBid(bidId: String): Result<Unit> {
        val docPath = "bids/$bidId"
        return try {
            requireUserId()
            db.collection("bids").document(bidId)
                .update(
                    mapOf(
                        "status" to BidStatus.WITHDRAWN.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun acceptBid(bounty: Bounty, bid: Bid, requesterName: String): Result<Unit> {
        val docPath = "bounties/${bounty.id}"
        return try {
            val uid = requireUserId()
            require(bounty.requesterId == uid) { "Only the requester can select a bidder." }
            require(bounty.statusEnum == BountyStatus.OPEN) { "Bounty is not open for selection." }
            require(bounty.slotsFilled < bounty.slotsTotal) { "All slots are already filled." }
            require(bid.statusEnum == BidStatus.PENDING) { "Only pending bids can be accepted." }
            require(!bounty.acceptedBidderIds.contains(bid.bidderId)) { "This bidder is already selected." }

            val updatedBidderIds = bounty.acceptedBidderIds + bid.bidderId
            val updatedBidIds = bounty.acceptedBidIds + bid.id
            val newSlotsFilled = bounty.slotsFilled + 1L
            val newStatus = if (newSlotsFilled >= bounty.slotsTotal) {
                BountyStatus.ASSIGNED.name
            } else {
                BountyStatus.OPEN.name
            }

            val startOtp = bounty.startOtp.takeIf { it.length == 4 }
                ?: (1000..9999).random().toString()
            var finishOtp = bounty.finishOtp.takeIf { it.length == 4 }
                ?: (1000..9999).random().toString()
            if (finishOtp == startOtp) {
                finishOtp = (((startOtp.toIntOrNull() ?: 1234) + 1379) % 9000 + 1000).toString()
            }
            val newAgreedAmount = (bounty.agreedAmount + bid.bidAmount).coerceAtMost(10_000_000L)

            val batch = db.batch()
            batch.update(
                db.collection("bids").document(bid.id),
                mapOf(
                    "status" to BidStatus.ACCEPTED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("bounties").document(bounty.id),
                mapOf(
                    "acceptedBidderIds" to updatedBidderIds,
                    "acceptedBidIds" to updatedBidIds,
                    "slotsFilled" to newSlotsFilled,
                    "status" to newStatus,
                    "startOtp" to startOtp,
                    "finishOtp" to finishOtp,
                    "workPhase" to bounty.workPhaseEnum.name,
                    "startOtpVerified" to bounty.startOtpVerified,
                    "finishOtpVerified" to bounty.finishOtpVerified,
                    "agreedAmount" to newAgreedAmount,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val notifRef = db.collection("notifications").document()
            batch.set(
                notifRef,
                buildNotificationPayload(
                    recipientId = bid.bidderId,
                    senderId = uid,
                    senderName = requesterName,
                    type = NotificationType.BID_ACCEPTED,
                    title = "You Got the Slot! (${formatCurrency(bid.bidAmount)})",
                    body = "$requesterName selected your bid for \"${bounty.title.take(50)}\". Ask for the 4-digit Start Code on arrival!",
                    bountyId = bounty.id
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun rejectBid(bounty: Bounty, bid: Bid, requesterName: String): Result<Unit> {
        val docPath = "bids/${bid.id}"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            batch.update(
                db.collection("bids").document(bid.id),
                mapOf(
                    "status" to BidStatus.REJECTED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val notifRef = db.collection("notifications").document()
            batch.set(
                notifRef,
                buildNotificationPayload(
                    recipientId = bid.bidderId,
                    senderId = uid,
                    senderName = requesterName,
                    type = NotificationType.BID_REJECTED,
                    title = "Bid Not Selected",
                    body = "Your bid for \"${bounty.title.take(55)}\" was not chosen. Check other nearby tasks!",
                    bountyId = bounty.id
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- 4-DIGIT OTP JOB START & FINISH HANDSHAKE ---

    suspend fun verifyStartOtp(
        bounty: Bounty,
        workerName: String,
        enteredCode: String
    ): Result<Unit> {
        val docPath = "bounties/${bounty.id}"
        return try {
            val uid = requireUserId()
            require(uid in bounty.acceptedBidderIds) { "Only the selected helper can verify the Start Code." }
            require(bounty.startOtp.length == 4) { "Start Code has not been generated yet." }
            require(!bounty.startOtpVerified) { "Start Code is already verified." }
            val cleanCode = enteredCode.filter { it.isDigit() }.take(4)
            require(cleanCode.length == 4) { "Please enter all 4 digits of the Start Code." }
            require(cleanCode == bounty.startOtp) { "Wrong 4-digit Start Code. Ask ${bounty.requesterName} for the code." }

            val batch = db.batch()
            batch.update(
                db.collection("bounties").document(bounty.id),
                mapOf(
                    "workPhase" to WorkPhase.IN_PROGRESS.name,
                    "startOtpVerified" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val notifRef = db.collection("notifications").document()
            batch.set(
                notifRef,
                buildNotificationPayload(
                    recipientId = bounty.requesterId,
                    senderId = uid,
                    senderName = workerName,
                    type = NotificationType.JOB_STARTED,
                    title = "Work Started (OTP Verified)",
                    body = "$workerName entered the 4-digit Start Code and started \"${bounty.title.take(50)}\".",
                    bountyId = bounty.id
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun verifyFinishOtp(
        bounty: Bounty,
        workerName: String,
        enteredCode: String
    ): Result<Unit> {
        val docPath = "bounties/${bounty.id}"
        return try {
            val uid = requireUserId()
            require(uid in bounty.acceptedBidderIds) { "Only the selected helper can verify the Finish Code." }
            require(bounty.startOtpVerified) { "Please verify the Start Code before finishing." }
            require(bounty.finishOtp.length == 4) { "Finish Code has not been generated yet." }
            require(!bounty.finishOtpVerified) { "Finish Code is already verified." }
            val cleanCode = enteredCode.filter { it.isDigit() }.take(4)
            require(cleanCode.length == 4) { "Please enter all 4 digits of the Finish Code." }
            require(cleanCode == bounty.finishOtp) { "Wrong 4-digit Finish Code. Ask ${bounty.requesterName} for the Finish Code." }

            val nextStatus = if (bounty.statusEnum == BountyStatus.ASSIGNED) {
                BountyStatus.COMPLETED.name
            } else {
                bounty.status
            }

            val batch = db.batch()
            batch.update(
                db.collection("bounties").document(bounty.id),
                mapOf(
                    "workPhase" to WorkPhase.FINISHED.name,
                    "finishOtpVerified" to true,
                    "status" to nextStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val notifRef = db.collection("notifications").document()
            batch.set(
                notifRef,
                buildNotificationPayload(
                    recipientId = bounty.requesterId,
                    senderId = uid,
                    senderName = workerName,
                    type = NotificationType.TASK_COMPLETED,
                    title = "Work Finished (OTP Verified!)",
                    body = "$workerName verified the Finish Code for \"${bounty.title.take(50)}\". Release payment & leave a trust review!",
                    bountyId = bounty.id
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- SIMPLE PAYMENT TRACKING ---

    suspend fun updatePaymentMilestone(
        bounty: Bounty,
        requesterName: String,
        method: PaymentMethod,
        nextStatus: PaymentStatus,
        advanceAmount: Long,
        reference: String
    ): Result<Unit> {
        val docPath = "bounties/${bounty.id}"
        return try {
            val uid = requireUserId()
            require(bounty.requesterId == uid) { "Only the task poster can update payment." }
            require(bounty.slotsFilled > 0L) { "Select a helper before making a payment." }
            require(bounty.paymentStatusEnum != PaymentStatus.CONFIRMED) { "Payment has already been confirmed by the helper." }
            require(nextStatus in listOf(PaymentStatus.ESCROW_HELD, PaymentStatus.ADVANCE_PAID, PaymentStatus.RELEASED)) {
                "Unsupported payment state."
            }
            val safeAdvance = advanceAmount.coerceIn(0L, 10_000_000L)
            val safeRef = reference.trim().take(80)

            val batch = db.batch()
            batch.update(
                db.collection("bounties").document(bounty.id),
                mapOf(
                    "paymentMethod" to method.name,
                    "paymentStatus" to nextStatus.name,
                    "advanceAmount" to safeAdvance,
                    "paymentReference" to safeRef,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val (notifTitle, notifBody) = when (nextStatus) {
                PaymentStatus.RELEASED ->
                    "Payment Marked Paid (${formatCurrency(bounty.effectiveAgreedAmount)})" to
                        "$requesterName marked ${formatCurrency(bounty.effectiveAgreedAmount)} paid via ${method.shortLabel}. Tap to confirm receipt!"
                else ->
                    "Payment Updated (${formatCurrency(bounty.effectiveAgreedAmount)})" to
                        "$requesterName updated payment via ${method.shortLabel} for \"${bounty.title.take(45)}\"."
            }

            bounty.acceptedBidderIds.filter { it != uid }.forEach { workerId ->
                val notifRef = db.collection("notifications").document()
                batch.set(
                    notifRef,
                    buildNotificationPayload(
                        recipientId = workerId,
                        senderId = uid,
                        senderName = requesterName,
                        type = NotificationType.PAYMENT_UPDATE,
                        title = notifTitle,
                        body = notifBody,
                        bountyId = bounty.id
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun confirmPaymentReceived(
        bounty: Bounty,
        workerName: String
    ): Result<Unit> {
        val docPath = "bounties/${bounty.id}"
        return try {
            val uid = requireUserId()
            require(uid in bounty.acceptedBidderIds) { "Only the selected helper can confirm payment receipt." }
            require(bounty.paymentStatusEnum == PaymentStatus.RELEASED) { "Waiting for task poster to mark payment as paid first." }

            val batch = db.batch()
            batch.update(
                db.collection("bounties").document(bounty.id),
                mapOf(
                    "paymentStatus" to PaymentStatus.CONFIRMED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val notifRef = db.collection("notifications").document()
            batch.set(
                notifRef,
                buildNotificationPayload(
                    recipientId = bounty.requesterId,
                    senderId = uid,
                    senderName = workerName,
                    type = NotificationType.PAYMENT_UPDATE,
                    title = "Payment Receipt Confirmed ✓",
                    body = "$workerName confirmed receiving ${formatCurrency(bounty.effectiveAgreedAmount)} for \"${bounty.title.take(45)}\".",
                    bountyId = bounty.id
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- VERIFIED REVIEW & TRUST SCORE BOOST ---

    suspend fun submitReviewAndBoostTrust(
        bounty: Bounty,
        workerId: String,
        reviewerName: String,
        rating: Long,
        comment: String,
        tags: List<String>
    ): Result<Unit> {
        val reviewId = "${bounty.id}_$workerId"
        val docPath = "reviews/$reviewId"
        return try {
            val uid = requireUserId()
            require(bounty.requesterId == uid) { "Only the requester can review this worker." }
            require(bounty.statusEnum == BountyStatus.COMPLETED) { "Mark the task completed before rating." }
            require(workerId in bounty.acceptedBidderIds) { "Worker was not assigned to this bounty." }
            require(rating in 1L..5L) { "Rating must be between 1 and 5 stars." }

            val cleanComment = comment.trim().take(400)
            val cleanTags = tags.map { it.trim().take(32) }.filter { it.isNotEmpty() }.distinct().take(5)

            val workerProfileRef = db.collection("publicProfiles").document(workerId)
            val workerSnap = workerProfileRef.get().await()
            val workerProfile = workerSnap.toObject(
                PublicProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )

            val reviewRef = db.collection("reviews").document(reviewId)
            val reviewPayload = mapOf(
                "bountyId" to bounty.id,
                "bountyTitle" to bounty.title.take(100),
                "reviewerId" to uid,
                "reviewerName" to "Anonymous",
                "workerId" to workerId,
                "reviewRole" to ReviewRole.WORKER.name,
                "rating" to rating,
                "comment" to cleanComment,
                "tags" to cleanTags,
                "createdAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.set(reviewRef, reviewPayload)

            if (workerProfile != null) {
                val newRatingSum = workerProfile.ratingSum + rating.toDouble()
                val newReviewCount = workerProfile.reviewCount + 1L
                val newCompleted = workerProfile.completedJobs + 1L
                val newTrust = TrustScoreCalculator.compute(
                    ratingSum = newRatingSum,
                    reviewCount = newReviewCount,
                    completedJobs = newCompleted
                )
                batch.update(
                    workerProfileRef,
                    mapOf(
                        "ratingSum" to newRatingSum,
                        "reviewCount" to newReviewCount,
                        "completedJobs" to newCompleted,
                        "trustScore" to newTrust,
                        "lastReviewId" to reviewId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val notifRef = db.collection("notifications").document()
            batch.set(
                notifRef,
                buildNotificationPayload(
                    recipientId = workerId,
                    senderId = uid,
                    senderName = "Verified Member",
                    type = NotificationType.NEW_REVIEW,
                    title = "You Got a $rating★ Work Review!",
                    body = "A verified work review was added for \"${bounty.title.take(50)}\". Your Work Rating is updated!",
                    bountyId = bounty.id
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun submitCreatorReview(
        bounty: Bounty,
        rating: Long,
        comment: String,
        tags: List<String>
    ): Result<Unit> {
        var docPath = "reviews"
        return try {
            val uid = requireUserId()
            require(uid in bounty.acceptedBidderIds) { "Only an accepted worker can rate the task creator." }
            require(bounty.requesterId != uid) { "You cannot review yourself." }
            require(bounty.statusEnum == BountyStatus.COMPLETED) { "Task must be completed before rating the creator." }
            require(rating in 1L..5L) { "Rating must be between 1 and 5 stars." }

            val reviewId = "${bounty.id}_creator_$uid"
            docPath = "reviews/$reviewId"
            val cleanComment = comment.trim().take(400)
            val cleanTags = tags.map { it.trim().take(32) }.filter { it.isNotEmpty() }.distinct().take(5)

            val creatorProfileRef = db.collection("publicProfiles").document(bounty.requesterId)
            val creatorSnap = creatorProfileRef.get().await()
            val creatorProfile = creatorSnap.toObject(
                PublicProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )

            val reviewRef = db.collection("reviews").document(reviewId)
            val reviewPayload = mapOf(
                "bountyId" to bounty.id,
                "bountyTitle" to bounty.title.take(100),
                "reviewerId" to uid,
                "reviewerName" to "Anonymous",
                "workerId" to bounty.requesterId,
                "reviewRole" to ReviewRole.CREATOR.name,
                "rating" to rating,
                "comment" to cleanComment,
                "tags" to cleanTags,
                "createdAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.set(reviewRef, reviewPayload)

            if (creatorProfile != null) {
                val newCreatorRatingSum = creatorProfile.creatorRatingSum + rating.toDouble()
                val newCreatorReviewCount = creatorProfile.creatorReviewCount + 1L
                val newCreatorTrust = TrustScoreCalculator.compute(
                    ratingSum = newCreatorRatingSum,
                    reviewCount = newCreatorReviewCount,
                    completedJobs = creatorProfile.postedJobs.coerceAtLeast(newCreatorReviewCount)
                )
                batch.update(
                    creatorProfileRef,
                    mapOf(
                        "creatorRatingSum" to newCreatorRatingSum,
                        "creatorReviewCount" to newCreatorReviewCount,
                        "creatorTrustScore" to newCreatorTrust,
                        "lastReviewId" to reviewId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val notifRef = db.collection("notifications").document()
            batch.set(
                notifRef,
                buildNotificationPayload(
                    recipientId = bounty.requesterId,
                    senderId = uid,
                    senderName = "Verified Member",
                    type = NotificationType.NEW_REVIEW,
                    title = "You Got a $rating★ Task Creator Review!",
                    body = "A verified review was added for \"${bounty.title.take(50)}\". Your Task Creator Rating is updated!",
                    bountyId = bounty.id
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    // --- NOTIFICATIONS & QUICK CHAT OPERATIONS ---

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        val docPath = "notifications/$notificationId"
        return try {
            requireUserId()
            db.collection("notifications").document(notificationId)
                .update(mapOf("read" to true))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markAllNotificationsRead(unreadIds: List<String>): Result<Unit> {
        val docPath = "notifications"
        return try {
            requireUserId()
            if (unreadIds.isEmpty()) return Result.success(Unit)
            val batch = db.batch()
            unreadIds.take(400).forEach { id ->
                batch.update(db.collection("notifications").document(id), mapOf("read" to true))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun sendQuickMessage(
        bountyId: String,
        bountyTitle: String,
        requesterId: String,
        bidderId: String,
        senderName: String,
        text: String
    ): Result<Unit> {
        var docPath = "messages"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim().take(400)
            require(cleanText.isNotEmpty()) { "Message cannot be empty." }
            require(uid == requesterId || uid == bidderId) { "You are not part of this chat." }
            require(requesterId != bidderId) { "Cannot chat with yourself." }

            val recipientId = if (uid == requesterId) bidderId else requesterId
            val safeSender = senderName.trim().ifBlank { "Member" }.take(60)
            val threadKey = "${bountyId}_$bidderId"
            val msgRef = db.collection("messages").document()
            docPath = msgRef.path

            val msgPayload = mapOf(
                "threadKey" to threadKey,
                "bountyId" to bountyId,
                "bountyTitle" to bountyTitle.trim().ifBlank { "Task" }.take(100),
                "requesterId" to requesterId,
                "bidderId" to bidderId,
                "participants" to listOf(requesterId, bidderId),
                "senderId" to uid,
                "senderName" to safeSender,
                "text" to cleanText,
                "createdAt" to FieldValue.serverTimestamp()
            )

            val notifRef = db.collection("notifications").document()
            val batch = db.batch()
            batch.set(msgRef, msgPayload)
            batch.set(
                notifRef,
                buildNotificationPayload(
                    recipientId = recipientId,
                    senderId = uid,
                    senderName = safeSender,
                    type = NotificationType.NEW_MESSAGE,
                    title = "Message from $safeSender",
                    body = cleanText.take(180),
                    bountyId = bountyId
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }
}
