package com.example

import com.example.data.Bid
import com.example.data.BidStatus
import com.example.data.Bounty
import com.example.data.BountyStatus
import com.example.data.GeoUtils
import com.example.data.NotificationType
import com.example.data.PaymentMethod
import com.example.data.PaymentStatus
import com.example.data.PublicProfile
import com.example.data.ServiceCategory
import com.example.data.TrustScoreCalculator
import com.example.data.WorkPhase
import com.example.data.formatCurrency
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun trustScoreCalculator_baselineAndGrowth() {
        assertEquals(75.0, TrustScoreCalculator.compute(0.0, 0L, 0L), 0.01)
        val afterOneFiveStar = TrustScoreCalculator.compute(5.0, 1L, 1L)
        assertEquals(91.0, afterOneFiveStar, 0.01)
        val elite = TrustScoreCalculator.compute(60.0, 12L, 12L)
        assertEquals(100.0, elite, 0.01)
        assertEquals("Elite Trusted", TrustScoreCalculator.tierLabel(elite))
        assertEquals("Top Rated Pro", TrustScoreCalculator.tierLabel(86.0))
        assertEquals("Verified Member", TrustScoreCalculator.tierLabel(75.0))
        assertEquals("Building Trust", TrustScoreCalculator.tierLabel(62.0))
    }

    @Test
    fun geoUtils_distanceBearingAndValidation() {
        assertFalse(GeoUtils.hasValidCoordinates(0.0, 0.0))
        assertFalse(GeoUtils.hasValidCoordinates(95.0, 77.0))
        assertTrue(GeoUtils.hasValidCoordinates(12.9716, 77.5946))

        assertNull(GeoUtils.distanceKm(0.0, 0.0, 12.9716, 77.5946))
        val km = GeoUtils.distanceKm(12.9716, 77.5946, 12.9352, 77.6245)
        assertNotNull(km)
        assertTrue("Expected distance between 4km and 6km, got $km", km!! in 4.0..6.0)

        val northBearing = GeoUtils.bearingDegrees(12.90, 77.60, 13.00, 77.60)
        assertTrue("Expected ~0 deg bearing north, got $northBearing", northBearing < 1.0 || northBearing > 359.0)

        assertEquals("Right nearby (<50 m)", GeoUtils.formatDistance(0.02))
        assertEquals("450 m away", GeoUtils.formatDistance(0.45))
        assertEquals("2.4 km away", GeoUtils.formatDistance(2.4))
        assertEquals("Local area", GeoUtils.formatDistance(null))
        assertNotNull(GeoUtils.formatTravelEstimate(0.5))
        assertNotNull(GeoUtils.formatTravelEstimate(3.2))
        assertNull(GeoUtils.formatTravelEstimate(null))
        assertEquals("No GPS coordinates", GeoUtils.formatCoordinates(0.0, 0.0))
        assertTrue(GeoUtils.formatCoordinates(12.9716, 77.5946).contains("N"))
    }

    @Test
    fun formatCurrency_indianGrouping() {
        assertEquals("₹900", formatCurrency(900L))
        assertEquals("₹1,200", formatCurrency(1200L))
        assertEquals("₹12,500", formatCurrency(12500L))
        assertEquals("₹1,50,000", formatCurrency(150000L))
    }

    @Test
    fun domainModels_enumsAndComputedProperties() {
        val bounty = Bounty(
            id = "b1",
            budgetAmount = 1200L,
            lowestBidAmount = 1000L,
            agreedAmount = 0L,
            slotsTotal = 3L,
            slotsFilled = 1L,
            status = "CANCELLED",
            category = "CATERING",
            workPhase = "IN_PROGRESS",
            paymentMethod = "UPI",
            paymentStatus = "ESCROW_HELD"
        )
        assertEquals(BountyStatus.CANCELLED, bounty.statusEnum)
        assertEquals(ServiceCategory.CATERING, bounty.categoryEnum)
        assertEquals(WorkPhase.IN_PROGRESS, bounty.workPhaseEnum)
        assertEquals(PaymentMethod.UPI, bounty.paymentMethodEnum)
        assertEquals(PaymentStatus.ESCROW_HELD, bounty.paymentStatusEnum)
        assertEquals(2L, bounty.remainingSlots)
        assertEquals(1000L, bounty.effectiveAgreedAmount)

        val bid = Bid(bountyBudget = 1200L, bidAmount = 950L, status = "ACCEPTED")
        assertEquals(250L, bid.savingsAmount)
        assertEquals(BidStatus.ACCEPTED, bid.statusEnum)

        val profile = PublicProfile(ratingSum = 19.0, reviewCount = 4L)
        assertEquals(4.75, profile.averageRating, 0.001)

        assertEquals(NotificationType.NEW_MESSAGE, NotificationType.fromRaw("NEW_MESSAGE"))
        assertEquals(BountyStatus.OPEN, BountyStatus.fromRaw("UNKNOWN"))
    }

    @Test
    fun osmMapUtils_zoomAndCoordinateDeoverlap() {
        assertTrue(com.example.ui.OsmMapUtils.zoomForRadius(com.example.data.NearbyRadiusFilter.KM_2) >
            com.example.ui.OsmMapUtils.zoomForRadius(com.example.data.NearbyRadiusFilter.KM_15))

        val overlapping = listOf(12.9716 to 77.5946, 12.9716 to 77.5946, 12.9352 to 77.6245)
        val separated = com.example.ui.OsmMapUtils.deoverlapCoordinates(overlapping)
        assertEquals(3, separated.size)
        assertEquals(overlapping[0], separated[0])
        assertTrue("Second identical pin should be offset", separated[1] != separated[0])
        assertEquals(overlapping[2], separated[2])
    }

    @Test
    fun profileSkillHelper_customSkillValidationAndSanitization() {
        val sanitized = com.example.ui.ProfileSkillHelper.sanitizeInitialSkills(
            listOf("Custom", "Tech", "  tech  ", "Plumbing", "")
        )
        assertEquals(listOf("Tech", "Plumbing"), sanitized)

        val rejectLiteralCustom = com.example.ui.ProfileSkillHelper.addCustomSkill(sanitized, "Custom")
        assertNotNull(rejectLiteralCustom.error)
        assertEquals(sanitized, rejectLiteralCustom.skills)

        val added = com.example.ui.ProfileSkillHelper.addCustomSkill(sanitized, "  Mehendi   Artist ")
        assertNull(added.error)
        assertEquals(listOf("Tech", "Plumbing", "Mehendi Artist"), added.skills)

        val duplicate = com.example.ui.ProfileSkillHelper.addCustomSkill(added.skills, "mehendi artist")
        assertNotNull(duplicate.error)

        val full = (1..8).map { "Skill $it" }
        val overLimit = com.example.ui.ProfileSkillHelper.addCustomSkill(full, "Extra Skill")
        assertNotNull(overLimit.error)
        assertEquals(8, overLimit.skills.size)
    }

    @Test
    fun emailAuthValidator_validatesSignInAndSignUpInputs() {
        assertNotNull(com.example.auth.EmailAuthValidator.validateEmail(""))
        assertNotNull(com.example.auth.EmailAuthValidator.validateEmail("not-an-email"))
        assertNull(com.example.auth.EmailAuthValidator.validateEmail("user@example.com"))

        assertNotNull(com.example.auth.EmailAuthValidator.validateSignIn("user@example.com", ""))
        assertNull(com.example.auth.EmailAuthValidator.validateSignIn("user@example.com", "secret123"))

        assertNotNull(com.example.auth.EmailAuthValidator.validateSignUp("A", "user@example.com", "secret123", "secret123"))
        assertNotNull(com.example.auth.EmailAuthValidator.validateSignUp("Ravi", "user@example.com", "12345", "12345"))
        assertNotNull(com.example.auth.EmailAuthValidator.validateSignUp("Ravi", "user@example.com", "secret123", "different"))
        assertNull(com.example.auth.EmailAuthValidator.validateSignUp("Ravi Kumar", "user@example.com", "secret123", "secret123"))
    }

    @Test
    fun lowestBidCalculator_handlesBidRaiseLowerAndIncomingSync() {
        // Lowering below current lowest updates lowestBidAmount
        assertEquals(
            450L,
            com.example.data.LowestBidCalculator.computeLowestAfterRevision(
                serverLowest = 500L,
                previousBidAmount = 600L,
                newBidAmount = 450L
            )
        )
        // Current lowest bidder raising their bid from 500 -> 800 updates lowestBidAmount to 800
        assertEquals(
            800L,
            com.example.data.LowestBidCalculator.computeLowestAfterRevision(
                serverLowest = 500L,
                previousBidAmount = 500L,
                newBidAmount = 800L
            )
        )
        // Non-lowest bidder raising 700 -> 900 does NOT touch lowestBidAmount (500)
        assertNull(
            com.example.data.LowestBidCalculator.computeLowestAfterRevision(
                serverLowest = 500L,
                previousBidAmount = 700L,
                newBidAmount = 900L
            )
        )
        // True lowest from incoming bids ignores WITHDRAWN and REJECTED bids
        val bids = listOf(
            Bid(bidAmount = 400L, status = BidStatus.WITHDRAWN.name),
            Bid(bidAmount = 450L, status = BidStatus.REJECTED.name),
            Bid(bidAmount = 850L, status = BidStatus.PENDING.name),
            Bid(bidAmount = 700L, status = BidStatus.PENDING.name)
        )
        assertEquals(700L, com.example.data.LowestBidCalculator.computeTrueLowestFromBids(bids))
    }

    @Test
    fun bountyRules_gatesBidderChatAndCancelAfterWorkStarts() {
        // Cancel allowed before work starts (OPEN or ASSIGNED with NOT_STARTED)
        val openBounty = Bounty(id = "b1", status = BountyStatus.OPEN.name, workPhase = WorkPhase.NOT_STARTED.name)
        val assignedNotStarted = Bounty(id = "b2", status = BountyStatus.ASSIGNED.name, workPhase = WorkPhase.NOT_STARTED.name)
        assertTrue(com.example.data.BountyRules.canCancelBounty(openBounty))
        assertTrue(com.example.data.BountyRules.canCancelBounty(assignedNotStarted))

        // Cancel hidden/blocked once work starts via Start OTP or IN_PROGRESS / FINISHED
        val startedByOtp = assignedNotStarted.copy(startOtpVerified = true)
        val startedByPhase = assignedNotStarted.copy(workPhase = WorkPhase.IN_PROGRESS.name)
        val completed = assignedNotStarted.copy(status = BountyStatus.COMPLETED.name, workPhase = WorkPhase.FINISHED.name)
        assertFalse(com.example.data.BountyRules.canCancelBounty(startedByOtp))
        assertFalse(com.example.data.BountyRules.canCancelBounty(startedByPhase))
        assertFalse(com.example.data.BountyRules.canCancelBounty(completed))

        // Bidder chat locked when unselected and poster hasn't messaged
        assertFalse(
            com.example.data.BountyRules.canBidderChat(
                isAcceptedWorker = false,
                myBidStatus = BidStatus.PENDING,
                hasRequesterStartedChat = false
            )
        )
        // Unlocked once selected
        assertTrue(
            com.example.data.BountyRules.canBidderChat(
                isAcceptedWorker = true,
                myBidStatus = BidStatus.ACCEPTED,
                hasRequesterStartedChat = false
            )
        )
        // Unlocked once poster starts chat even before selection
        val msgs = listOf(
            com.example.data.ChatMessage(
                bountyId = "b1",
                requesterId = "poster1",
                bidderId = "bidder1",
                senderId = "poster1",
                text = "Hi, can you arrive by 5 PM?"
            )
        )
        val started = com.example.data.BountyRules.hasRequesterStartedChat(
            messages = msgs,
            bountyId = "b1",
            requesterId = "poster1",
            bidderId = "bidder1"
        )
        assertTrue(started)
        assertFalse(
            com.example.data.BountyRules.hasRequesterStartedChat(
                messages = msgs,
                bountyId = "b1",
                requesterId = "poster1",
                bidderId = "otherBidder"
            )
        )
        assertTrue(
            com.example.data.BountyRules.canBidderChat(
                isAcceptedWorker = false,
                myBidStatus = BidStatus.PENDING,
                hasRequesterStartedChat = started
            )
        )
    }

    @Test
    fun appUpdateChecker_evaluatesVersionsAndValidatesUrls() {
        // Null config -> UP_TO_DATE
        assertEquals(
            com.example.data.UpdateStatus.UP_TO_DATE,
            com.example.data.AppUpdateChecker.evaluate(currentVersionCode = 1, config = null)
        )

        // Same or older remote version -> UP_TO_DATE
        val sameVersion = com.example.data.AppUpdateConfig(
            latestVersionCode = 1L,
            latestVersionName = "1.0",
            minSupportedVersionCode = 1L,
            forceUpdate = false
        )
        assertEquals(
            com.example.data.UpdateStatus.UP_TO_DATE,
            com.example.data.AppUpdateChecker.evaluate(currentVersionCode = 1, config = sameVersion)
        )

        // Newer version without force flag -> OPTIONAL_UPDATE
        val optional = com.example.data.AppUpdateConfig(
            latestVersionCode = 2L,
            latestVersionName = "1.1",
            minSupportedVersionCode = 1L,
            forceUpdate = false
        )
        assertEquals(
            com.example.data.UpdateStatus.OPTIONAL_UPDATE,
            com.example.data.AppUpdateChecker.evaluate(currentVersionCode = 1, config = optional)
        )

        // Newer version with forceUpdate = true -> FORCE_UPDATE
        assertEquals(
            com.example.data.UpdateStatus.FORCE_UPDATE,
            com.example.data.AppUpdateChecker.evaluate(
                currentVersionCode = 1,
                config = optional.copy(forceUpdate = true)
            )
        )

        // Below minSupportedVersionCode -> FORCE_UPDATE even if forceUpdate flag is false
        assertEquals(
            com.example.data.UpdateStatus.FORCE_UPDATE,
            com.example.data.AppUpdateChecker.evaluate(
                currentVersionCode = 1,
                config = optional.copy(latestVersionCode = 3L, minSupportedVersionCode = 2L, forceUpdate = false)
            )
        )

        // URL safety validation
        assertTrue(com.example.data.AppUpdateChecker.isSafeDownloadUrl("https://github.com/org/nearbid/releases/latest"))
        assertTrue(com.example.data.AppUpdateChecker.isSafeDownloadUrl("market://details?id=com.aistudio.nearbid.xkqvmz"))
        assertFalse(com.example.data.AppUpdateChecker.isSafeDownloadUrl("http://insecure.example.com/app.apk"))
        assertFalse(com.example.data.AppUpdateChecker.isSafeDownloadUrl("javascript:alert(1)"))
        assertFalse(com.example.data.AppUpdateChecker.isSafeDownloadUrl("file:///sdcard/app.apk"))
        assertFalse(com.example.data.AppUpdateChecker.isSafeDownloadUrl("   "))
    }

    @Test
    fun ratings_workAndTaskCreatorRatingsAreIndependent() {
        val profile = PublicProfile(
            ratingSum = 19.0,
            reviewCount = 4L,
            creatorRatingSum = 9.0,
            creatorReviewCount = 2L,
            trustScore = 92.0,
            creatorTrustScore = 84.0
        )
        assertEquals(4.75, profile.workerAverageRating, 0.001)
        assertEquals(4.75, profile.averageRating, 0.001)
        assertEquals(4.5, profile.creatorAverageRating, 0.001)

        // Legacy review without reviewRole defaults to WORKER
        val legacyReview = com.example.data.Review(id = "r1", reviewRole = "")
        assertEquals(com.example.data.ReviewRole.WORKER, legacyReview.reviewRoleEnum)

        // Creator review parses accurately
        val creatorReview = com.example.data.Review(id = "r2", reviewRole = "CREATOR")
        assertEquals(com.example.data.ReviewRole.CREATOR, creatorReview.reviewRoleEnum)
    }

    @Test
    fun githubReleaseUpdater_extractsVersionAndMergesWithFirestore() {
        assertEquals(
            114L,
            com.example.data.GitHubReleaseUpdater.extractVersionCode(
                tagName = "v1.0.14",
                body = "Fixed Google Sign-In and map view\n\n<!-- versionCode:114 -->"
            )
        )
        assertEquals(
            125L,
            com.example.data.GitHubReleaseUpdater.extractVersionCode(
                tagName = "v1.0.25",
                body = "Release without marker"
            )
        )

        val githubCfg = com.example.data.AppUpdateConfig(
            latestVersionCode = 114L,
            latestVersionName = "v1.0.14",
            minSupportedVersionCode = 1L,
            forceUpdate = false,
            downloadUrl = "https://github.com/user/Nearbid/releases/download/v1.0.14/NearBid-v1.0.14.apk"
        )
        assertEquals(
            com.example.data.UpdateStatus.OPTIONAL_UPDATE,
            com.example.data.AppUpdateChecker.evaluate(currentVersionCode = 113, config = githubCfg)
        )
        assertEquals(
            com.example.data.UpdateStatus.UP_TO_DATE,
            com.example.data.AppUpdateChecker.evaluate(currentVersionCode = 114, config = githubCfg)
        )

        // Merging prefers newer GitHub version while preserving Firestore forceUpdate flag
        val firestoreCfg = com.example.data.AppUpdateConfig(
            latestVersionCode = 110L,
            latestVersionName = "v1.0.10",
            minSupportedVersionCode = 105L,
            forceUpdate = true
        )
        val merged = com.example.data.GitHubReleaseUpdater.mergeUpdateConfigs(firestoreCfg, githubCfg)
        assertNotNull(merged)
        assertEquals(114L, merged!!.latestVersionCode)
        assertEquals(105L, merged.minSupportedVersionCode)
        assertTrue(merged.forceUpdate)
    }
}
